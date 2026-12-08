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

    fun removeBook(bookId: String) {
        synchronized(lock) {
            blocksCache.snapshot().keys.filter { it.bookId == bookId }.forEach { blocksCache.remove(it) }
            pagesCache.snapshot().keys.filter { it.bookId == bookId }.forEach { pagesCache.remove(it) }
        }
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
            style.hideJapaneseText,
            style.verticalWriting,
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
    private val intrinsicSizeCache = object : LruCache<String, Long>(256) {}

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
            val packed = (width.toLong() shl 32) or (height.toLong() and 0xFFFFFFFFL)
            synchronized(aspectRatioCache) {
                aspectRatioCache.put(imageSrc, ratio)
                intrinsicSizeCache.put(imageSrc, packed)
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

    fun getCachedImageDimensions(imageSrc: String): Pair<Int, Int>? {
        if (imageSrc.isBlank()) return null
        val packed = synchronized(aspectRatioCache) {
            intrinsicSizeCache.get(imageSrc)
        } ?: return null
        val w = (packed ushr 32).toInt()
        val h = (packed and 0xFFFFFFFFL).toInt()
        return if (w > 0 && h > 0) w to h else null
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
        val cachedRatio = getCachedAspectRatio(imageSrc)
        val cachedDims = getCachedImageDimensions(imageSrc)
        if (cachedRatio != null && cachedDims != null) {
            return cachedRatio.coerceIn(0.25f, 4.0f)
        }

        val decodedBounds: Pair<Int, Int>? = try {
            when {
                imageSrc.startsWith("sq-epub://", ignoreCase = true) -> {
                    com.squartor.reader.data.EpubStreamEngine.readEpubImageBounds(imageSrc)
                }
                imageSrc.startsWith("sq-cbz://", ignoreCase = true) -> {
                    com.squartor.reader.data.CbzStreamEngine.readCbzImageBounds(imageSrc)
                }
                imageSrc.startsWith("sq-webcomic://", ignoreCase = true) -> {
                    com.squartor.reader.comic.WebComicStreamEngine.readWebComicImageBounds(imageSrc)
                }
                imageSrc.startsWith("sq-mobi://", ignoreCase = true) -> {
                    com.squartor.reader.data.MobiStreamEngine.readMobiImageBounds(imageSrc)
                }
                imageSrc.startsWith("file://", ignoreCase = true) -> {
                    val path = UriOrFilePath(imageSrc.removePrefix("file://"))
                    decodeBoundsFromFile(path)
                }
                imageSrc.startsWith("/") -> {
                    decodeBoundsFromFile(imageSrc)
                }
                imageSrc.startsWith("data:image/", ignoreCase = true) -> {
                    val commaIdx = imageSrc.indexOf(',')
                    if (commaIdx > 0) {
                        val base64Part = imageSrc.substring(commaIdx + 1)
                        val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        if (opts.outWidth > 0 && opts.outHeight > 0) {
                            opts.outWidth to opts.outHeight
                        } else null
                    } else null
                }
                else -> null
            }
        } catch (_: Throwable) {
            null
        }

        if (decodedBounds != null && decodedBounds.first > 0 && decodedBounds.second > 0) {
            recordImageDimensions(imageSrc, decodedBounds.first, decodedBounds.second)
            return (decodedBounds.first.toFloat() / decodedBounds.second.toFloat()).coerceIn(0.25f, 4.0f)
        }
        if (cachedRatio != null) {
            return cachedRatio.coerceIn(0.25f, 4.0f)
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

    private fun decodeBoundsFromFile(path: String): Pair<Int, Int>? {
        val file = File(path)
        if (!file.exists() || !file.canRead()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return if (opts.outWidth > 0 && opts.outHeight > 0) {
            opts.outWidth to opts.outHeight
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

    // Strictly verified Japanese-only Shinjitai & Kokuji (ZERO overlap with Simplified Chinese or Traditional Chinese).
    private val JP_EXCLUSIVE_KANJI: Set<Char> = hashSetOf(
        '応', '駅', '図', '広', '転', '読', '売', '訳', '沢', '黒', '剣', '桜', '変', '戻', '込',
        '働', '畑', '辻', '枠', '払', '抜', '拝', '択', '拡', '拠', '挙', '挟', '掲', '揺', '摂', '撃',
        '絵', '続', '総', '練', '縦', '繊', '繰', '聴', '脳', '臓', '芸', '薬', '蔵', '処', '蛍', '観',
        '証', '賛', '跡', '軽', '輝', '輪', '遅', '違', '辺', '酔', '釈', '鉄', '鉱', '銭', '鋭', '鋳',
        '録', '鎮', '関', '閲', '闘', '嬢', '悪', '悩', '戦', '戯', '暁', '栄', '楽', '様', '権', '歓',
        '歯', '歴', '気', '浄', '満', '滝', '漢', '済', '渋', '渓', '焼', '営', '猟', '獣', '畳', '発',
        '県', '砕', '稲', '穂', '穏', '竜', '経', '継', '絶', '縄', '仮', '価', '仏', '併', '伝', '偽',
        '倹', '児', '円', '労', '勧', '勲', '単', '厳', '収', '団', '圧', '塁', '増', '壊', '壌', '奨',
        '対', '専', '層', '巣', '帯', '帰', '庁', '廃', '弾', '従', '恵', '徳', '徴', '懐', '懲', '捜',
        '暦', '桟', '検', '殺', '毎', '浜', '殻', '歩', '為', '煙', '穀', '舗', '豊', '践', '躍', '陥',
        '険', '隠', '雑', '霊', '響', '類', '駆', '騒', '験', '髄', '髪', '鶏', '麺', '齢', '禍',
    )

    // High-frequency Simplified-Chinese-only characters (never written this way in Japanese).
    private val SIMPLIFIED_CHINESE_ONLY: Set<Char> = hashSetOf(
        '这', '为', '说', '时', '们', '个', '对', '会', '里', '后', '过', '还', '发', '经', '头', '动',
        '关', '现', '问', '学', '开', '长', '进', '电', '从', '实', '产', '义', '体', '机', '业', '国',
        '着', '点', '种', '当', '与', '样', '没', '么', '那', '吗', '呢', '吧', '呀', '啊', '哦', '嗯',
        '啥', '咋', '咱', '您', '话', '门', '辈', '编', '见', '书', '无', '爱', '风', '飞', '马', '鸟',
        '鱼', '车', '边', '迟', '违', '铁', '钱', '录', '汉', '气', '满', '乐', '欢', '历', '战', '恶',
        '脑', '脏', '药', '艺', '绘', '续', '总', '练', '纵', '纤', '听', '观', '证', '赞', '轻', '辉',
        '轮', '释', '让', '给', '请', '谢', '语', '谁', '调', '谈', '论', '读', '卖', '买', '译', '转',
        '广', '图', '应', '变', '举', '据', '击', '觉', '龙', '稳', '岁', '号', '处', '帮', '装', '复',
        '杂', '响', '类', '验', '离', '难', '鸡', '须', '须', '两', '东', '严', '临', '丽', '习', '乡',
        '买', '乱', '争', '于', '亏', '云', '亚', '亲', '亿', '仅', '仓', '仪', '优', '伤', '伦', '伪',
        '传', '伟', '侧', '侦', '备', '储', '儿', '党', '兰', '兴', '养', '兽', '内', '军', '农', '冲',
        '决', '况', '净', '准', '凉', '减', '凤', '凭', '凯', '划', '刘', '则', '刚', '创', '删', '别',
        '剂', '剑', '剧', '劝', '办', '务', '劳', '势', '勋', '匀', '区', '医', '华', '协', '单', '卖',
        '卢', '卫', '却', '厂', '厅', '历', '压', '厌', '厕', '厢', '参', '双', '叠', '叶', '叹', '吓',
        '吕', '吴', '员', '呜', '员', '哑', '唤', '响', '哟', '团', '园', '围', '图', '圆', '圣', '场',
        '坏', '块', '坚', '坛', '坝', '坞', '坟', '坠', '垒', '垦', '垫', '报', '墙', '声', '壳', '壶',
        '处', '备', '复', '够', '夹', '夺', '奋', '奖', '奥', '妆', '妇', '妈', '妩', '娇', '娱', '婴',
        '孙', '宁', '宝', '宠', '审', '宪', '宫', '宽', '宾', '寝', '对', '寻', '导', '寿', '将', '尔',
        '尘', '尝', '尧', '尽', '层', '屈', '届', '属', '岁', '岂', '岗', '岛', '岭', '岳', '峡', '崭',
        '币', '帅', '师', '帐', '帜', '带', '帮', '广', '庄', '庆', '庐', '库', '应', '庙', '庞', '废',
        '异', '弃', '张', '弥', '弯', '弹', '归', '当', '录', '彻', '径', '御', '忆', '忧', '怀', '态',
        '怂', '怜', '总', '恋', '恳', '恶', '恼', '惊', '惧', '惨', '惩', '惫', '惭', '惯', '懒', '戏',
        '户', '扑', '托', '执', '扩', '扫', '扬', '扰', '抚', '抠', '抢', '护', '报', '担', '拟', '拥',
        '拦', '拧', '拨', '择', '挂', '挚', '挛', '挝', '挠', '挡', '挣', '挤', '挥', '捞', '损', '捡',
        '换', '捣', '据', '捷', '扫', '排', '挣', '挂', '掠', '探', '接', '控', '推', '掩', '掷', '掸',
        '掺', '揉', '描', '提', '插', '揖', '握', '揣', '搁', '搂', '搅', '搏', '搓', '搜', '搞', '搬',
        '搭', '携', '摄', '摆', '摇', '摊', '摔', '摘', '摩', '摸', '撑', '撒', '撕', '撞', '撤', '撩',
        '撬', '播', '撮', '撰', '扑', '撵', '撼', '擂', '擅', '操', '擎', '擦', '攀', '攒', '攘', '敌',
        '敛', '数', '斋', '断', '无', '旧', '时', '旷', '显', '晋', '晒', '晓', '晕', '暂', '暖', '书',
        '会', '胧', '术', '机', '杀', '杂', '权', '条', '来', '杨', '极', '构', '枣', '枪', '枫', '柜',
        '标', '栈', '栏', '树', '栖', '样', '档', '桥', '桩', '梦', '检', '椭', '楼', '概', '榄', '榆',
        '欢', '欧', '歼', '残', '毁', '毕', '毙', '毡', '气', '氢', '氧', '汇', '汉', '污', '汤', '汹',
        '沟', '没', '沥', '沦', '沧', '沪', '泞', '泪', '泽', '洁', '洒', '洼', '浇', '浊', '测', '济',
        '浑', '浓', '涂', '涌', '涛', '涝', '涟', '涡', '涣', '涤', '润', '涧', '涨', '涩', '渊', '渐',
        '渔', '渗', '渠', '温', '湾', '湿', '溃', '溅', '滚', '滞', '满', '滤', '滥', '滨', '滩', '灭',
        '灯', '灵', '灶', '灾', '灿', '炉', '炖', '点', '炼', '烂', '烃', '烈', '烘', '烤', '烦', '烧',
        '热', '焕', '焖', '焘', '爱', '爷', '牵', '牺', '犊', '状', '犹', '狂', '狈', '狐', '狗', '狙',
        '独', '狭', '狮', '狱', '猎', '猪', '猫', '献', '玛', '环', '现', '玲', '玺', '玻', '珊', '珍',
        '珠', '班', '球', '理', '琉', '琐', '瑶', '电', '画', '畅', '疗', '疟', '疡', '疯', '疲', '疹',
        '症', '痛', '痴', '痒', '瘫', '发', '皑', '皱', '盐', '监', '盖', '盗', '盘', '盟', '睁', '瞒',
        '瞩', '矫', '矿', '码', '砖', '砚', '砜', '破', '砸', '础', '硕', '确', '碍', '碎', '碗', '碟',
        '碧', '碰', '碱', '碳', '礼', '祷', '祸', '禄', '离', '秃', '秆', '种', '积', '称', '移', '秽',
        '税', '稳', '究', '穷', '窃', '窍', '窑', '窜', '窝', '窥', '竖', '竞', '笋', '笔', '笺', '笼',
        '筑', '筛', '筹', '签', '简', '算', '管', '箭', '箱', '篇', '篮', '篱', '类', '粉', '粒', '粗',
        '粘', '粮', '粹', '精', '糊', '糕', '糖', '粪', '糟', '系', '紧', '累', '繁', '纠', '红', '纤',
        '约', '级', '纪', '纫', '纬', '纯', '纱', '纲', '纳', '纵', '纷', '纸', '纹', '纺', '纽', '线',
        '练', '组', '绅', '细', '织', '终', '绊', '绍', '经', '绑', '绒', '结', '绕', '绘', '给', '绚',
        '络', '绝', '绞', '统', '绢', '绣', '继', '绩', '绪', '续', '绮', '绯', '绰', '绳', '维', '绵',
        '绷', '综', '绿', '缀', '缅', '缆', '缓', '编', '缘', '缝', '缠', '缩', '缴', '网', '罗', '罚',
        '罢', '骂', '羡', '翘', '耸', '耻', '聂', '聋', '职', '联', '聘', '聚', '聪', '肃', '肠', '肤',
        '肾', '肿', '胀', '胁', '胆', '胜', '胡', '胶', '脉', '脏', '脑', '脓', '脚', '脱', '脸', '腊',
        '腻', '腾', '舆', '舰', '舱', '艰', '艳', '艺', '节', '芦', '芬', '苍', '苏', '苹', '范', '茎',
        '茧', '荐', '草', '荒', '荣', '药', '荷', '获', '莹', '莲', '萝', '营', '萧', '萨', '落', '著',
        '葱', '蒋', '蒙', '蓝', '藏', '藐', '蕴', '虑', '虚', '虫', '虽', '虾', '蚁', '蚂', '蚕', '蛋',
        '蛙', '蛮', '蛰', '蝶', '融', '补', '表', '衬', '衰', '衷', '袋', '袍', '袖', '袜', '袭', '装',
        '裤', '西', '要', '覆', '见', '观', '规', '觅', '视', '览', '觉', '触', '誉', '誊', '计', '订',
        '认', '讨', '让', '训', '议', '讯', '记', '讲', '讳', '讶', '许', '讹', '论', '讼', '讽', '设',
        '访', '诀', '证', '评', '诅', '识', '诈', '诉', '诊', '词', '译', '试', '诗', '诚', '话', '诞',
        '询', '该', '详', '语', '误', '诱', '诲', '说', '请', '诸', '诺', '读', '课', '谁', '调', '谅',
        '谈', '谊', '谋', '谍', '谎', '谐', '谓', '谜', '谢', '谨', '谦', '谱', '谷', '豆', '象', '豪',
        '貌', '贝', '贞', '负', '贡', '财', '责', '贤', '败', '账', '货', '质', '贩', '贪', '贫', '贬',
        '购', '贮', '贯', '贱', '贴', '贵', '贷', '贸', '费', '贺', '贼', '贾', '贿', '资', '赏', '赐',
        '赔', '赖', '赚', '赛', '赞', '赠', '赢', '赵', '赶', '趋', '跃', '践', '踊', '踪', '躯', '车',
        '轧', '轨', '轩', '转', '轮', '软', '轰', '轴', '轻', '载', '较', '辅', '辆', '辈', '辉', '辑',
        '输', '辞', '辩', '辫', '边', '辽', '达', '迁', '过', '迈', '迎', '运', '近', '返', '还', '这',
        '进', '远', '违', '连', '迟', '迹', '适', '选', '逊', '递', '逻', '遗', '遥', '邓', '邮', '邻',
        '郑', '酱', '酿', '释', '里', '鉴', '针', '钉', '钓', '钙', '钝', '钞', '钟', '钠', '钢', '钥',
        '钦', '钩', '钮', '钱', '钳', '钻', '钾', '铁', '铃', '铅', '铆', '铜', '铝', '铭', '铲', '银',
        '铸', '铺', '链', '销', '锁', '锅', '锈', '锋', '锌', '锐', '错', '锚', '锡', '锦', '键', '锯',
        '锰', '镇', '镜', '长', '门', '闪', '闭', '问', '闯', '闰', '闲', '间', '闷', '闸', '闹', '闺',
        '闻', '阀', '阁', '阅', '阉', '阎', '阐', '阔', '队', '阳', '阴', '阵', '阶', '际', '陆', '陈',
        '险', '随', '隐', '隶', '难', '雏', '雾', '霁', '静', '面', '鞋', '韧', '韩', '音', '韵', '页',
        '顶', '顷', '项', '顺', '须', '顽', '顾', '顿', '颁', '颂', '预', '颅', '领', '颇', '颈', '颊',
        '频', '颗', '题', '颜', '额', '颠', '颤', '风', '飘', '飞', '食', '饥', '饭', '饮', '饰', '饱',
        '饲', '饶', '饺', '饼', '饿', '馆', '馋', '马', '驭', '驯', '驰', '驱', '驳', '驴', '驶', '驻',
        '驼', '驾', '骂', '骄', '骆', '骇', '验', '骏', '骑', '骗', '骚', '骤', '骨', '体', '高', '鬓',
        '闹', '郁', '鬼', '魅', '魔', '鱼', '鲁', '鲜', '鲤', '鲸', '鸟', '鸡', '鸣', '鸥', '鸦', '鸭',
        '鸽', '鸿', '鹅', '鹤', '鹰', '麦', '麻', '黄', '黑', '默', '齐', '齿', '龄', '龙', '龟',
    )

    // Traditional/Kyujitai forms commonly appearing in Japanese titles/kanji compounds alongside Simplified Chinese translations.
    private val JP_OR_TRAD_CONTRAST_KANJI: Set<Char> = hashSetOf(
        '話', '編', '門', '輩', '時', '書', '見', '長', '東', '車', '電', '機', '無', '愛', '頭', '顔',
        '風', '飛', '馬', '鳥', '魚', '開', '閉', '間', '語', '説', '誰', '調', '談', '論', '謝', '學',
        '國', '會', '來', '點', '體', '實', '進', '動', '現', '問', '後', '過', '還', '裏', '對', '個',
        '為', '這', '們', '歲', '當', '與', '樣', '沒', '麼', '讓', '給', '請', '買', '離', '難', '兩',
        '優', '傷', '備', '兒', '黨', '興', '養', '軍', '農', '決', '準', '減', '劃', '剛', '創', '別',
        '劇', '勸', '辦', '務', '勢', '區', '醫', '華', '協', '單', '衛', '廠', '廳', '壓', '厭', '參',
        '雙', '葉', '嘆', '嚇', '員', '團', '園', '圍', '圓', '聖', '場', '壞', '塊', '堅', '壇', '報',
        '牆', '聲', '殼', '壺', '複', '夠', '奪', '奮', '獎', '婦', '媽', '嬌', '娛', '嬰', '孫', '寧',
        '寶', '寵', '審', '憲', '宮', '寬', '賓', '尋', '導', '壽', '將', '爾', '塵', '嘗', '盡', '層',
        '屆', '屬', '島', '嶺', '峽', '幣', '帥', '師', '帳', '帶', '幫', '廣', '莊', '慶', '庫', '應',
        '廟', '龐', '廢', '異', '棄', '張', '彎', '彈', '歸', '錄', '徹', '徑', '憶', '憂', '懷', '態',
        '憐', '總', '戀', '懇', '惡', '惱', '驚', '懼', '慘', '懲', '慣', '懶', '戲', '戶', '執', '擴',
        '掃', '揚', '擾', '撫', '搶', '護', '擔', '擬', '擁', '攔', '撥', '擇', '掛', '摯', '擋', '掙',
        '擠', '揮', '損', '撿', '換', '據', '攝', '擺', '搖', '攤', '撐', '撤', '擊', '敵', '數', '斷',
        '舊', '顯', '曉', '暫', '術', '殺', '雜', '權', '條', '楊', '極', '構', '槍', '標', '欄', '樹',
        '樣', '檔', '橋', '夢', '檢', '樓', '概', '歡', '歐', '殘', '毀', '畢', '氣', '匯', '漢', '湯',
        '溝', '淚', '澤', '潔', '灑', '測', '濟', '渾', '濃', '塗', '湧', '濤', '潤', '漲', '澀', '漸',
        '漁', '滲', '溫', '灣', '濕', '滾', '滯', '滿', '濾', '濫', '濱', '灘', '滅', '燈', '靈', '災',
        '爐', '點', '煉', '爛', '煩', '燒', '熱', '爺', '牽', '犧', '狀', '猶', '獨', '狹', '獅', '獄',
        '獵', '豬', '貓', '獻', '環', '瑪', '畫', '暢', '療', '瘋', '癢', '癱', '發', '鹽', '監', '蓋',
        '盜', '盤', '睜', '瞞', '礦', '碼', '磚', '礎', '碩', '確', '礙', '碎', '禮', '禍', '離', '種',
        '積', '稱', '稅', '穩', '窮', '竊', '竅', '窯', '竄', '窩', '窺', '豎', '競', '筆', '籠', '築',
        '籌', '簽', '簡', '籃', '類', '糧', '糞', '係', '緊', '糾', '紅', '纖', '約', '級', '紀', '純',
        '紗', '綱', '納', '縱', '紛', '紙', '紋', '紡', '線', '練', '組', '細', '織', '終', '紹', '經',
        '綁', '結', '繞', '繪', '給', '絡', '絕', '絞', '統', '繡', '繼', '績', '緒', '續', '繩', '維',
        '綿', '綜', '綠', '綴', '緩', '緣', '縫', '纏', '縮', '繳', '網', '羅', '罰', '罷', '罵', '聳',
        '恥', '聾', '職', '聯', '聰', '肅', '腸', '膚', '腎', '腫', '脹', '膽', '勝', '膠', '脈', '臟',
        '腦', '腳', '脫', '臉', '蠟', '膩', '騰', '艦', '艙', '艱', '豔', '藝', '節', '蘆', '蒼', '蘇',
        '蘋', '範', '繭', '薦', '榮', '藥', '獲', '瑩', '蓮', '蘿', '營', '蕭', '薩', '蔥', '藍', '藏',
        '蘊', '慮', '虛', '雖', '蝦', '蟻', '蠶', '蠻', '補', '襯', '裝', '褲', '觀', '規', '視', '覽',
        '覺', '觸', '譽', '計', '訂', '認', '討', '訓', '議', '訊', '記', '講', '許', '設', '訪', '訣',
        '證', '評', '識', '訴', '診', '詞', '譯', '試', '詩', '誠', '誕', '詢', '該', '詳', '誤', '誘',
        '說', '諸', '諾', '讀', '課', '諒', '誼', '謀', '謊', '諧', '謂', '謎', '謹', '謙', '譜', '貝',
        '負', '財', '責', '賢', '敗', '賬', '貨', '質', '貪', '貧', '購', '貫', '賤', '貼', '貴', '貸',
        '貿', '費', '賀', '賊', '資', '賞', '賜', '賠', '賴', '賺', '賽', '贊', '贈', '贏', '趕', '趨',
        '躍', '踐', '蹤', '軀', '軌', '轉', '輪', '軟', '轟', '軸', '輕', '載', '較', '輔', '輛', '輝',
        '輯', '輸', '辭', '辯', '邊', '達', '遷', '邁', '運', '還', '遠', '違', '連', '遲', '跡', '適',
        '選', '遞', '邏', '遺', '遙', '郵', '鄰', '醬', '釀', '釋', '鑑', '針', '釣', '鈔', '鐘', '鋼',
        '鑰', '鉤', '錢', '鑽', '鐵', '鈴', '鉛', '銅', '鋁', '銘', '銀', '鑄', '鋪', '鏈', '銷', '鎖',
        '鍋', '鏽', '鋒', '銳', '錯', '錫', '錦', '鍵', '鋸', '鎮', '鏡', '閃', '闖', '聞', '閣', '閱',
        '闊', '隊', '陽', '陰', '陣', '階', '際', '陸', '陳', '險', '隨', '隱', '霧', '靜', '韌', '韻',
        '頁', '頂', '項', '順', '須', '頑', '顧', '頓', '預', '領', '頗', '頸', '頻', '顆', '題', '額',
        '顛', '顫', '飄', '飢', '飯', '飲', '飾', '飽', '餅', '餓', '館', '驅', '駛', '駐', '駕', '驕',
        '駭', '驗', '騎', '騙', '騷', '驟', '體', '鬱', '鮮', '鳴', '鴉', '鴨', '鴿', '鴻', '鵝', '鶴',
        '鷹', '麥', '齊', '齒', '齡', '龍', '龜',
    )

    private val CHAPTER_HEAD_PREFIX_REGEX = Regex("^(?:第\\s*[0-9０-９一二三四五六七八九十百千万〇○]+\\s*[话話章回节節部卷幕篇編]|Prologue|Epilogue|Interlude|Chapter\\s*\\d+)", RegexOption.IGNORE_CASE)

    private data class ParagraphLangStats(
        val visible: Int,
        val kana: Int,
        val jpSymbols: Int,
        val cjk: Int,
        val jpExclusive: Int,
        val scOnly: Int,
        val tradContrast: Int,
    )

    private fun analyzeParagraphLang(text: String): ParagraphLangStats {
        var visible = 0
        var kana = 0
        var jpSymbols = 0
        var cjk = 0
        var jpExclusive = 0
        var scOnly = 0
        var tradContrast = 0
        for (i in 0 until text.length) {
            val ch = text[i]
            val code = ch.code
            if (ch.isWhitespace() || code == 0x3000) continue
            visible++
            when {
                code in 0x3041..0x3096 || code in 0x30A1..0x30FA || code in 0xFF66..0xFF9D -> kana++
                ch == 'ー' || ch == '々' || ch == 'ヶ' || ch == 'ヵ' -> jpSymbols++
                code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF -> {
                    cjk++
                    if (ch in JP_EXCLUSIVE_KANJI) jpExclusive++
                    if (ch in SIMPLIFIED_CHINESE_ONLY) scOnly++
                    if (ch in JP_OR_TRAD_CONTRAST_KANJI) tradContrast++
                }
            }
        }
        return ParagraphLangStats(
            visible = visible,
            kana = kana,
            jpSymbols = jpSymbols,
            cjk = cjk,
            jpExclusive = jpExclusive,
            scOnly = scOnly,
            tradContrast = tradContrast,
        )
    }

    private fun isStrongJapanese(stats: ParagraphLangStats): Boolean {
        if (stats.visible == 0) return false
        val kanaTotal = stats.kana
        val ratio = kanaTotal.toFloat() / stats.visible.toFloat()
        // Rule 1: Kana-bearing lines — short lines like 「え、先輩も？」, 第8話 左手の行方, 第9話 門限破り, 第11話 蹴りたい背中
        if (kanaTotal >= 1) {
            // Protect Chinese prose that merely quotes 1-3 kana characters (e.g. a single Japanese term inside a long Chinese sentence)
            val looksChineseWithLoanword = stats.scOnly >= 2 && kanaTotal <= 3 && ratio < 0.14f
            if (!looksChineseWithLoanword) return true
        }
        // Rule 2: Zero-kana lines containing unmistakably Japanese-only Shinjitai/Kokuji (e.g. 第12話 応用編) and no Simplified Chinese
        if (stats.jpExclusive >= 1 && stats.scOnly == 0) {
            return true
        }
        // Rule 3: Japanese-specific symbols (ー / 々 / ヶ) with zero Simplified Chinese and CJK context
        if (stats.jpSymbols >= 1 && stats.scOnly == 0 && stats.cjk >= 1) {
            return true
        }
        return false
    }

    private fun hasLeadingTranslatorModifier(text: String): Boolean {
        for (i in 0 until text.length) {
            val ch = text[i]
            if (ch.isWhitespace() || ch.code == 0x3000) continue
            return Character.getType(ch) == Character.MODIFIER_LETTER.toInt()
        }
        return false
    }

    internal fun isLikelyJapaneseParagraph(text: String): Boolean {
        return isStrongJapanese(analyzeParagraphLang(text))
    }

    /**
     * Chapter-level bilingual Japanese paragraph detector:
     * 1. Strong single-line signals (any non-loanword kana, Japanese-exclusive Shinjitai/Kokuji, JP symbols).
     * 2. Bilingual alternating pairing inference: when the chapter clearly exhibits CN/JP alternating pairs,
     *    pure-kanji Japanese lines (e.g. `第12話 応用編`, `第1話 序章`, or T2S-converted pure-kanji lines
     *    paired with translator-prefixed Chinese lines) are accurately paired without touching pure-Chinese books.
     */
    internal fun computeJapaneseParagraphDimFlags(paragraphs: List<String>): BooleanArray {
        val n = paragraphs.size
        val result = BooleanArray(n)
        if (n == 0) return result

        val statsList = Array(n) { analyzeParagraphLang(paragraphs[it]) }
        val hasLeadingMarker = BooleanArray(n) { hasLeadingTranslatorModifier(paragraphs[it]) }
        var strongJpCount = 0
        var nonJpCjkCount = 0
        var jpAfterNonJpCount = 0
        var nonJpAfterJpCount = 0
        var markedNonJpCount = 0

        for (i in 0 until n) {
            val st = statsList[i]
            val strong = isStrongJapanese(st)
            result[i] = strong
            if (strong) {
                strongJpCount++
                if (i > 0 && !result[i - 1] && statsList[i - 1].cjk >= 1) {
                    jpAfterNonJpCount++
                }
            } else if (st.cjk >= 1) {
                nonJpCjkCount++
                if (hasLeadingMarker[i]) markedNonJpCount++
                if (i > 0 && result[i - 1]) {
                    nonJpAfterJpCount++
                }
            }
        }

        val adjacentPairs = maxOf(jpAfterNonJpCount, nonJpAfterJpCount)
        val isBilingualAlternating = strongJpCount >= 2 &&
            nonJpCjkCount >= 2 &&
            adjacentPairs * 10 >= strongJpCount * 4
        if (!isBilingualAlternating) return result

        val chapterUsesTranslatorMarkers = markedNonJpCount >= 2 && markedNonJpCount * 2 >= nonJpCjkCount

        for (i in 1 until n) {
            if (result[i]) continue
            val cur = statsList[i]
            val prev = statsList[i - 1]
            if (result[i - 1] || prev.cjk == 0 || cur.visible == 0) continue

            // Unmarked short pure-kanji line sandwiched between translator-marked Chinese lines
            // (handles pure-kanji JP originals even after Traditional->Simplified conversion, e.g. 放課後 -> 放课后).
            val sandwichedUnmarkedAfterMarked = chapterUsesTranslatorMarkers &&
                hasLeadingMarker[i - 1] &&
                !hasLeadingMarker[i] &&
                cur.cjk in 1..20 &&
                (
                    (i + 1 < n && !result[i + 1] && hasLeadingMarker[i + 1]) ||
                        (i + 1 == n && cur.cjk <= 12)
                    )
            if (sandwichedUnmarkedAfterMarked) {
                result[i] = true
                continue
            }

            // Only infer remaining pure-kanji JP lines when containing no Simplified-only chars
            if (cur.scOnly > 0) continue

            val curText = paragraphs[i]
            val prevText = paragraphs[i - 1]
            val surroundedByAlternating = (i + 1 < n && !result[i + 1] && statsList[i + 1].cjk >= 1) &&
                (i + 2 < n && result[i + 2])
            val parallelChapterHeading = CHAPTER_HEAD_PREFIX_REGEX.containsMatchIn(prevText) &&
                CHAPTER_HEAD_PREFIX_REGEX.containsMatchIn(curText)
            val tradFollowsSimplified = prev.scOnly >= 1 && cur.tradContrast >= 1
            val parallelQuote = (prevText.startsWith('「') || prevText.startsWith('“') || prevText.startsWith('『')) &&
                (curText.startsWith('「') || curText.startsWith('『')) &&
                cur.cjk <= 6

            if (parallelChapterHeading || tradFollowsSimplified || parallelQuote || (surroundedByAlternating && cur.cjk <= 16)) {
                result[i] = true
            }
        }

        return result
    }

    /**
     * Chapter-level bilingual Japanese paragraph HIDE detector (`仅译文` mode):
     * Reuses [computeJapaneseParagraphDimFlags] and adds strict chapter-level safety guards so:
     * - Pure Japanese novels are NEVER blanked out (requires substantial non-title Chinese body lines).
     * - Pure Chinese novels that occasionally quote 1-2 Japanese phrases NEVER lose dialogue.
     * - Title paragraphs are never hidden.
     */
    internal fun computeJapaneseParagraphHideFlags(
        paragraphs: List<String>,
        isTitleFlags: BooleanArray? = null,
    ): BooleanArray {
        val n = paragraphs.size
        val empty = BooleanArray(n)
        if (n == 0) return empty

        val dimFlags = computeJapaneseParagraphDimFlags(paragraphs)
        val statsList = Array(n) { analyzeParagraphLang(paragraphs[it]) }
        var jpBodyCount = 0
        var keepCjkBodyCount = 0
        var jpAfterNonJpBody = 0
        var nonJpAfterJpBody = 0
        var prevBodyWasJp: Boolean? = null
        var prevBodyHadCjk = false

        for (i in 0 until n) {
            if (isTitleFlags?.getOrNull(i) == true) continue
            val isJp = dimFlags[i]
            val hasCjk = statsList[i].cjk >= 1
            if (isJp) {
                jpBodyCount++
                if (prevBodyWasJp == false && prevBodyHadCjk) {
                    jpAfterNonJpBody++
                }
                prevBodyWasJp = true
                prevBodyHadCjk = hasCjk
            } else if (hasCjk) {
                keepCjkBodyCount++
                if (prevBodyWasJp == true) {
                    nonJpAfterJpBody++
                }
                prevBodyWasJp = false
                prevBodyHadCjk = true
            }
        }

        if (jpBodyCount == 0 || keepCjkBodyCount == 0) return empty
        // Safety guard 1: Never strip a pure-Japanese chapter (must retain meaningful Chinese translation lines)
        if (keepCjkBodyCount * 4 < jpBodyCount) return empty
        // Safety guard 2: Never strip scattered Japanese quotes in a pure-Chinese chapter
        if (jpBodyCount * 5 < keepCjkBodyCount) return empty

        val adjacentPairs = maxOf(jpAfterNonJpBody, nonJpAfterJpBody)
        val isShortBilingual = (jpBodyCount + keepCjkBodyCount) <= 4 && (jpAfterNonJpBody + nonJpAfterJpBody) >= 1
        val isAlternatingBilingual = jpBodyCount >= 2 &&
            keepCjkBodyCount >= 2 &&
            adjacentPairs * 10 >= jpBodyCount * 4
        if (!isAlternatingBilingual && !isShortBilingual) return empty

        return BooleanArray(n) { idx ->
            dimFlags[idx] && isTitleFlags?.getOrNull(idx) != true
        }
    }
}
