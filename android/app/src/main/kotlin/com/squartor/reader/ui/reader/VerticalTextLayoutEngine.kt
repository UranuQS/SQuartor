package com.squartor.reader.ui.reader

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import androidx.compose.ui.geometry.Rect as ComposeRect
import com.squartor.reader.data.InlineStyleKind
import com.squartor.reader.data.InlineStyleSpan
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.applyAlpha
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.buildPageSnippet
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.computeJapaneseParagraphDimFlags
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.computeJapaneseParagraphHideFlags
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.isBlankOrFullwidthSpace
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.resolveImageAspectRatio
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class VerticalRunKind {
    UPRIGHT,
    PUNCT_TOP_RIGHT,
    SMALL_KANA,
    ROTATED_90,
    TATE_CHU_YOKO,
}

data class VerticalGlyphRun(
    val text: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val kind: VerticalRunKind,
    val alphaFactor: Float = 1f,
    val styleBits: Int = 0,
    val colorArgb: Int? = null,
    val isTitle: Boolean = false,
    val startLogicalOffset: Int = 0,
    val endLogicalOffset: Int = 0,
)

data class VerticalColumnData(
    val columnIndex: Int,
    val x: Float,
    val width: Float,
    val topY: Float,
    val bottomY: Float,
    val isTitle: Boolean,
    val runs: List<VerticalGlyphRun>,
)

data class VerticalPageSliceData(
    val columns: List<VerticalColumnData>,
    val contentWidthPx: Float,
    val contentHeightPx: Float,
    val boldTypeface: Typeface?,
)

/**
 * Native Japanese Bunkobon & Traditional Chinese Vertical Typesetting Engine (Tategaki / 竖排):
 * - Columns flow Right -> Left, glyphs flow Top -> Bottom.
 * - Authentic Unicode vertical presentation forms (`「」『』（）《》【】…`) with automatic +90° fallback
 *   when a custom font lacks vertical presentation glyphs.
 * - Optical top-right positioning for `。`, `、`, `，` and subtle optical nudge for small kana.
 * - Tate-chū-yoko (纵中横) for standalone 1–2 digit numbers & paired `!?`/`!!` combos; +90° rotated
 *   runs for longer Latin words/numbers/URLs.
 * - Kinsoku line-start / line-end rules, bilingual Japanese dimming, inline styles, illustrations,
 *   per-column hit-testing, and exact vertical range rectangles for selection/search/annotations/TTS.
 */
internal object VerticalTextLayoutEngine {

    private const val STYLE_BOLD = 1
    private const val STYLE_ITALIC = 2
    private const val STYLE_UNDERLINE = 4
    private const val STYLE_STRIKE = 8

    private val VERTICAL_PRESENTATION_MAP: Map<Char, Char> = hashMapOf(
        '「' to '﹁',
        '」' to '﹂',
        '『' to '﹃',
        '』' to '﹄',
        '（' to '︵',
        '）' to '︶',
        '(' to '︵',
        ')' to '︶',
        '《' to '︽',
        '》' to '︾',
        '〈' to '︿',
        '〉' to '﹀',
        '【' to '︻',
        '】' to '︼',
        '〔' to '︹',
        '〕' to '︺',
        '［' to '﹇',
        '］' to '﹈',
        '[' to '﹇',
        ']' to '﹈',
        '｛' to '︷',
        '｝' to '︸',
        '{' to '︷',
        '}' to '︸',
        '…' to '︙',
        '⋮' to '︙',
        '：' to '︰',
        '；' to '︔',
        '“' to '﹁',
        '”' to '﹂',
        '‘' to '﹃',
        '’' to '﹄',
    )

    private val ROTATE_90_SINGLE_CHARS: Set<Char> = hashSetOf(
        'ー', '—', '―', '─', '━', '–', '−', '～', '〜', '~', '=', '＝', '→', '←', '↔',
    )

    private val TOP_RIGHT_PUNCT: Set<Char> = hashSetOf('。', '、', '，', '．')

    private val SMALL_KANA: Set<Char> = hashSetOf(
        'ぁ', 'ぃ', 'ぅ', 'ぇ', 'ぉ', 'っ', 'ゃ', 'ゅ', 'ょ', 'ゎ', 'ゕ', 'ゖ',
        'ァ', 'ィ', 'ゥ', 'ェ', 'ォ', 'ッ', 'ャ', 'ュ', 'ョ', 'ヮ', 'ヵ', 'ヶ',
    )

    // Kinsoku: never put these at the very top of a new vertical column.
    private val LINE_START_PROHIBITED: Set<Char> = hashSetOf(
        '。', '、', '，', '．', '！', '？', '!', '?', '：', '；',
        '」', '』', '）', ')', '》', '〉', '】', '〕', '］', ']', '｝', '}', '”', '’',
        'ー', '…', '—', '―', '～', '〜',
        'ぁ', 'ぃ', 'ぅ', 'ぇ', 'ぉ', 'っ', 'ゃ', 'ゅ', 'ょ', 'ゎ',
        'ァ', 'ィ', 'ゥ', 'ェ', 'ォ', 'ッ', 'ャ', 'ュ', 'ョ', 'ヮ', 'ヵ', 'ヶ',
    )

    // Kinsoku: never leave an opening bracket alone at the very bottom of a column.
    private val LINE_END_PROHIBITED: Set<Char> = hashSetOf(
        '「', '『', '（', '(', '《', '〈', '【', '〔', '［', '[', '｛', '{', '“', '‘',
    )

    private val drawPaintLocal = ThreadLocal.withInitial { TextPaint(Paint.ANTI_ALIAS_FLAG) }
    private val decorPaintLocal = ThreadLocal.withInitial {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
    }

    private fun isLatinWordChar(ch: Char): Boolean {
        return ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '_' || ch == '.' || ch == '-' || ch == '/' || ch == ':'
    }

    private fun isAsciiDigit(ch: Char): Boolean = ch in '0'..'9'

    private fun styleBitsAt(spans: List<InlineStyleSpan>, offset: Int): Pair<Int, Int?> {
        if (spans.isEmpty()) return 0 to null
        var bits = 0
        var colorArgb: Int? = null
        for (sp in spans) {
            if (offset in sp.start until sp.end) {
                when (sp.kind) {
                    InlineStyleKind.BOLD -> bits = bits or STYLE_BOLD
                    InlineStyleKind.ITALIC -> bits = bits or STYLE_ITALIC
                    InlineStyleKind.UNDERLINE -> bits = bits or STYLE_UNDERLINE
                    InlineStyleKind.STRIKETHROUGH -> bits = bits or STYLE_STRIKE
                    InlineStyleKind.COLOR -> if (sp.colorArgb != null) colorArgb = sp.colorArgb
                    else -> {}
                }
            }
        }
        return bits to colorArgb
    }

    private data class TokenizedUnit(
        val text: String,
        val kind: VerticalRunKind,
        val advancePx: Float,
        val logicalStart: Int,
        val logicalEnd: Int,
        val styleBits: Int,
        val colorArgb: Int?,
        val sourceChar: Char,
    )

    private fun tokenizeParagraph(
        trimmed: String,
        paraBaseOffset: Int,
        localSpans: List<InlineStyleSpan>,
        paint: TextPaint,
        emPx: Float,
        charStepPx: Float,
        isPaperDark: Boolean,
    ): List<TokenizedUnit> {
        val out = ArrayList<TokenizedUnit>(trimmed.length)
        var i = 0
        val n = trimmed.length
        while (i < n) {
            val ch = trimmed[i]
            val (bits, rawColor) = styleBitsAt(localSpans, i)
            val colorArgb = rawColor?.let { NativeLayoutPaintAndCache.adaptEpubColorForPaper(it, isPaperDark) }

            // 1. Standalone 1–2 digit ASCII numbers -> Tate-chū-yoko (纵中横)
            if (isAsciiDigit(ch)) {
                var end = i + 1
                while (end < n && isAsciiDigit(trimmed[end])) end++
                val digitLen = end - i
                val nextIsLatin = end < n && (trimmed[end] in 'A'..'Z' || trimmed[end] in 'a'..'z' || trimmed[end] == '.')
                if (digitLen in 1..2 && !nextIsLatin) {
                    val token = trimmed.substring(i, end)
                    out.add(
                        TokenizedUnit(
                            text = token,
                            kind = VerticalRunKind.TATE_CHU_YOKO,
                            advancePx = charStepPx,
                            logicalStart = paraBaseOffset + i,
                            logicalEnd = paraBaseOffset + end,
                            styleBits = bits,
                            colorArgb = colorArgb,
                            sourceChar = ch,
                        ),
                    )
                    i = end
                    continue
                }
            }

            // 2. Paired exclamation/question marks (`!?`, `!!`, `?!`, `！？`, `！！`, `？！`) -> Tate-chū-yoko
            if ((ch == '!' || ch == '?' || ch == '！' || ch == '？') && i + 1 < n) {
                val next = trimmed[i + 1]
                if (next == '!' || next == '?' || next == '！' || next == '？') {
                    val half1 = if (ch == '！') '!' else if (ch == '？') '?' else ch
                    val half2 = if (next == '！') '!' else if (next == '？') '?' else next
                    out.add(
                        TokenizedUnit(
                            text = "$half1$half2",
                            kind = VerticalRunKind.TATE_CHU_YOKO,
                            advancePx = charStepPx,
                            logicalStart = paraBaseOffset + i,
                            logicalEnd = paraBaseOffset + i + 2,
                            styleBits = bits,
                            colorArgb = colorArgb,
                            sourceChar = ch,
                        ),
                    )
                    i += 2
                    continue
                }
            }

            // 3. Contiguous ASCII Latin/digit run (words, numbers >= 3 digits, URLs) -> Rotated +90°
            if (isLatinWordChar(ch)) {
                var end = i + 1
                while (end < n && (isLatinWordChar(trimmed[end]) || (trimmed[end] == ' ' && end + 1 < n && isLatinWordChar(trimmed[end + 1])))) {
                    // Break long Latin phrases at spaces so columns wrap naturally
                    if (trimmed[end] == ' ' && (end - i) >= 10) break
                    end++
                }
                val token = trimmed.substring(i, end)
                val measuredW = paint.measureText(token).coerceAtLeast(emPx * 0.55f)
                out.add(
                    TokenizedUnit(
                        text = token,
                        kind = VerticalRunKind.ROTATED_90,
                        advancePx = measuredW + emPx * 0.14f,
                        logicalStart = paraBaseOffset + i,
                        logicalEnd = paraBaseOffset + end,
                        styleBits = bits,
                        colorArgb = colorArgb,
                        sourceChar = ch,
                    ),
                )
                i = end
                continue
            }

            // 4. Single CJK / Kana / Punctuation glyph
            val mapped = VERTICAL_PRESENTATION_MAP[ch]
            val (glyphText, kind, adv) = when {
                mapped != null -> {
                    val mappedStr = mapped.toString()
                    val hasMapped = runCatching { paint.hasGlyph(mappedStr) }.getOrDefault(true)
                    if (hasMapped) {
                        Triple(mappedStr, VerticalRunKind.UPRIGHT, charStepPx)
                    } else {
                        Triple(ch.toString(), VerticalRunKind.ROTATED_90, charStepPx)
                    }
                }
                ch in ROTATE_90_SINGLE_CHARS -> Triple(ch.toString(), VerticalRunKind.ROTATED_90, charStepPx)
                ch in TOP_RIGHT_PUNCT -> Triple(ch.toString(), VerticalRunKind.PUNCT_TOP_RIGHT, charStepPx)
                ch in SMALL_KANA -> Triple(ch.toString(), VerticalRunKind.SMALL_KANA, charStepPx)
                ch == ' ' -> Triple(" ", VerticalRunKind.UPRIGHT, charStepPx * 0.48f)
                else -> Triple(ch.toString(), VerticalRunKind.UPRIGHT, charStepPx)
            }
            out.add(
                TokenizedUnit(
                    text = glyphText,
                    kind = kind,
                    advancePx = adv,
                    logicalStart = paraBaseOffset + i,
                    logicalEnd = paraBaseOffset + i + 1,
                    styleBits = bits,
                    colorArgb = colorArgb,
                    sourceChar = ch,
                ),
            )
            i++
        }
        return out
    }

    fun paginateVerticalChapter(
        chapterIndex: Int,
        cleanChapterTitle: String,
        expandedBlocks: List<ReaderBlockItem>,
        style: ReadingStyle,
        density: Float,
        safeWidth: Int,
        safeHeight: Int,
        textColorArgb: Int,
        isPaperDark: Boolean,
        bodyPaint: TextPaint,
        titlePaint: TextPaint,
        boldBodyTypeface: Typeface?,
        imageAspectRatios: Map<String, Float>,
    ): List<ComposedPage> {
        val bodyEmPx = bodyPaint.textSize.coerceAtLeast(12f * density)
        val titleEmPx = titlePaint.textSize.coerceAtLeast(bodyEmPx * 1.15f)
        val letterFactor = (style.letterSpacing.coerceIn(0f, 2f) * 0.08f)
        val bodyCharStepPx = bodyEmPx * (1.06f + letterFactor)
        val titleCharStepPx = titleEmPx * (1.08f + letterFactor)
        val lineMult = style.lineHeight.coerceIn(1.25f, 2.6f)
        val bodyColAdvancePx = (bodyEmPx * lineMult).coerceAtLeast(bodyEmPx * 1.24f)
        val titleColAdvancePx = (titleEmPx * lineMult.coerceAtMost(1.85f)).coerceAtLeast(titleEmPx * 1.28f)
        val paraGapPx = (style.paragraphSpacing.coerceIn(0f, 30f) * density * 0.45f).coerceAtLeast(0f)
        val contentWf = safeWidth.toFloat().coerceAtLeast(bodyColAdvancePx)
        val contentHf = safeHeight.toFloat().coerceAtLeast(bodyCharStepPx * 3f)

        // Pre-scan chapter paragraphs once for bilingual Japanese dimming or hiding
        var chapterJapaneseDimFlags: BooleanArray? = null
        var chapterJapaneseHideFlags: BooleanArray? = null
        if (style.hideJapaneseText || style.dimJapaneseText) {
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

        val rawPages = ArrayList<Triple<List<PageElement>, Int, Int>>(16)
        var currentColumns = ArrayList<VerticalColumnData>(16)
        var currentRightCursorX = contentWf // starts at the right edge and walks leftward toward 0
        var pageMinOffset = Int.MAX_VALUE
        var pageMaxOffset = 0
        var chapterLogicalOffset = 0
        val pagePlainBuilder = StringBuilder(256)

        fun recordSpan(startOffset: Int, endOffset: Int) {
            if (startOffset < pageMinOffset) pageMinOffset = startOffset
            if (endOffset > pageMaxOffset) pageMaxOffset = endOffset
        }

        fun flushVerticalTextPage() {
            if (currentColumns.isEmpty()) return
            val safeStart = if (pageMinOffset == Int.MAX_VALUE) 0 else pageMinOffset
            val safeEnd = max(safeStart, pageMaxOffset)
            val sliceText = pagePlainBuilder.toString().ifBlank { " " }
            val verticalSlice = PageElement.TextSlice(
                text = sliceText,
                isTitle = false,
                yOffset = 0f,
                height = contentHf,
                cachedWidthPx = safeWidth,
                cachedColorArgb = textColorArgb,
                startCharOffset = safeStart,
                endCharOffset = safeEnd,
                paraBaseOffset = safeStart,
                verticalData = VerticalPageSliceData(
                    columns = currentColumns.toList(),
                    contentWidthPx = contentWf,
                    contentHeightPx = contentHf,
                    boldTypeface = boldBodyTypeface,
                ),
            )
            rawPages.add(Triple(listOf(verticalSlice), safeStart, safeEnd))
            currentColumns = ArrayList(16)
            currentRightCursorX = contentWf
            pageMinOffset = Int.MAX_VALUE
            pageMaxOffset = 0
            pagePlainBuilder.setLength(0)
        }

        fun allocateColumnX(colAdvancePx: Float, emWidthPx: Float): Float {
            if (currentColumns.isNotEmpty() && currentRightCursorX - emWidthPx < -1f) {
                flushVerticalTextPage()
            }
            val colLeft = (currentRightCursorX - emWidthPx).coerceAtLeast(0f)
            currentRightCursorX -= colAdvancePx
            return colLeft
        }

        for (block in expandedBlocks) {
            val kindLower = block.kind.trim().lowercase()
            val isImageBlock = kindLower == "image" ||
                (!block.imageSrc.isNullOrBlank() && block.text.isBlank())

            if (isImageBlock) {
                val src = (block.imageSrc ?: block.text).trim()
                if (src.isEmpty()) continue
                flushVerticalTextPage()

                val imgStartOffset = chapterLogicalOffset
                val imgEndOffset = imgStartOffset + 1
                chapterLogicalOffset = imgEndOffset

                val aspect = resolveImageAspectRatio(src, imageAspectRatios)
                val intrinsicDims = NativeStaticLayoutPager.getCachedImageDimensions(src)
                val imageBox = NativeStaticLayoutPager.computeImageLayoutBox(
                    aspectRatio = aspect,
                    intrinsicSizePx = intrinsicDims,
                    sizeHint = block.imageSizeHint,
                    safeWidthPx = safeWidth,
                    safeHeightPx = safeHeight,
                    density = density,
                    bodyTextSizePx = bodyPaint.textSize,
                    isImageOnlyChapter = expandedBlocks.all { b ->
                        val kl = b.kind.trim().lowercase()
                        kl == "image" || (!b.imageSrc.isNullOrBlank() && b.text.isBlank())
                    },
                    maxHeightFraction = 0.96f,
                )
                val desiredHeight = imageBox.heightPx
                val sliceMaxWidth = if (imageBox.widthPx < safeWidth - 1f) imageBox.widthPx else 0f
                val centeredY = ((contentHf - desiredHeight) * 0.5f).coerceAtLeast(0f)
                rawPages.add(
                    Triple(
                        listOf(
                            PageElement.ImageSlice(
                                imageSrc = src,
                                yOffset = centeredY,
                                height = desiredHeight,
                                startCharOffset = imgStartOffset,
                                endCharOffset = imgEndOffset,
                                maxWidthPx = sliceMaxWidth,
                                align = block.align,
                                isSmallOrnament = imageBox.isSmallOrnament,
                            ),
                        ),
                        imgStartOffset,
                        imgEndOffset,
                    ),
                )
                continue
            }

            val isTitle = kindLower == "title" ||
                kindLower == "heading" ||
                kindLower == "h1" ||
                kindLower == "h2" ||
                kindLower == "h3" ||
                kindLower == "subtitle"
            val isQuote = kindLower == "quote"

            val normalizedBlockText = block.text
                .replace("\r\n", "\n")
                .replace('\r', '\n')
            val rawParagraphs = if (!normalizedBlockText.contains('\n')) {
                listOf(normalizedBlockText)
            } else {
                normalizedBlockText.split('\n')
            }

            var paraOffsetInBlock = 0
            for (rawPara in rawParagraphs) {
                val paraStartInBlock = paraOffsetInBlock
                val paraEndInBlock = paraOffsetInBlock + rawPara.length
                paraOffsetInBlock = paraEndInBlock + 1

                var leadTrim = 0
                while (leadTrim < rawPara.length && isBlankOrFullwidthSpace(rawPara[leadTrim])) leadTrim++
                var endTrim = rawPara.length
                while (endTrim > leadTrim && isBlankOrFullwidthSpace(rawPara[endTrim - 1])) endTrim--
                if (endTrim <= leadTrim) continue

                val trimmed = rawPara.substring(leadTrim, endTrim)
                val paraBaseOffset = chapterLogicalOffset
                chapterLogicalOffset += trimmed.length + 1
                val paraIdxInChapter = chapterParaScanIndex++

                if (!isTitle && style.hideJapaneseText && (chapterJapaneseHideFlags?.getOrNull(paraIdxInChapter) == true)) {
                    continue
                }

                val dimJapanese = !isTitle && !style.hideJapaneseText && style.dimJapaneseText &&
                    (chapterJapaneseDimFlags?.getOrNull(paraIdxInChapter) == true)
                val alphaFactor = when {
                    dimJapanese -> 0.38f
                    isQuote -> 0.88f
                    else -> 1f
                }

                val localSpans = if (block.inlineSpans.isEmpty()) {
                    emptyList()
                } else {
                    val tLen = trimmed.length
                    block.inlineSpans.mapNotNull { sp ->
                        val relStart = (sp.start - paraStartInBlock - leadTrim).coerceIn(0, tLen)
                        val relEnd = (sp.end - paraStartInBlock - leadTrim).coerceIn(0, tLen)
                        if (relEnd > relStart) sp.copy(start = relStart, end = relEnd) else null
                    }
                }

                val paint = if (isTitle) titlePaint else bodyPaint
                val emPx = if (isTitle) titleEmPx else bodyEmPx
                val charStepPx = if (isTitle) titleCharStepPx else bodyCharStepPx
                val colAdvancePx = if (isTitle) titleColAdvancePx else bodyColAdvancePx

                val tokens = tokenizeParagraph(
                    trimmed = trimmed,
                    paraBaseOffset = paraBaseOffset,
                    localSpans = localSpans,
                    paint = paint,
                    emPx = emPx,
                    charStepPx = charStepPx,
                    isPaperDark = isPaperDark,
                )
                if (tokens.isEmpty()) continue

                // Breathing space before a title if already mid-page
                if (isTitle && currentColumns.isNotEmpty()) {
                    currentRightCursorX -= colAdvancePx * 0.45f
                }

                val shouldIndent = !isTitle && !block.noIndent && style.firstLineIndent
                val firstColTopY = when {
                    isTitle -> (emPx * 1.4f).coerceAtMost(contentHf * 0.16f)
                    isQuote -> (emPx * 1.2f)
                    shouldIndent -> charStepPx * 2f
                    else -> 0f
                }
                val contColTopY = if (isQuote) emPx * 1.2f else 0f

                var tokenIdx = 0
                var isFirstColOfPara = true
                while (tokenIdx < tokens.size) {
                    val colX = allocateColumnX(colAdvancePx = colAdvancePx, emWidthPx = emPx)
                    val startY = if (isFirstColOfPara) firstColTopY else contColTopY
                    var curY = startY
                    val colRuns = ArrayList<VerticalGlyphRun>(32)

                    while (tokenIdx < tokens.size) {
                        val tok = tokens[tokenIdx]
                        val nextY = curY + tok.advancePx
                        val fits = nextY <= contentHf + 1f
                        if (!fits && colRuns.isNotEmpty()) {
                            // Kinsoku squeeze: allow a single trailing punctuation mark (e.g. `。`, `」`)
                            // to squeeze softly into the bottom margin instead of starting the next column.
                            val allowSqueeze = tok.sourceChar in LINE_START_PROHIBITED &&
                                nextY <= contentHf + charStepPx * 0.65f
                            if (!allowSqueeze) break
                        }

                        // Kinsoku line-end prohibition: avoid stranding an opening bracket at the very bottom
                        if (tok.sourceChar in LINE_END_PROHIBITED &&
                            colRuns.isNotEmpty() &&
                            tokenIdx + 1 < tokens.size &&
                            nextY + tokens[tokenIdx + 1].advancePx > contentHf + 1f
                        ) {
                            break
                        }

                        colRuns.add(
                            VerticalGlyphRun(
                                text = tok.text,
                                x = colX,
                                y = curY,
                                width = emPx,
                                height = tok.advancePx,
                                kind = tok.kind,
                                alphaFactor = alphaFactor,
                                styleBits = tok.styleBits,
                                colorArgb = tok.colorArgb,
                                isTitle = isTitle,
                                startLogicalOffset = tok.logicalStart,
                                endLogicalOffset = tok.logicalEnd,
                            ),
                        )
                        recordSpan(tok.logicalStart, tok.logicalEnd)
                        if (pagePlainBuilder.length < 4096) {
                            pagePlainBuilder.append(
                                trimmed.substring(
                                    (tok.logicalStart - paraBaseOffset).coerceIn(0, trimmed.length),
                                    (tok.logicalEnd - paraBaseOffset).coerceIn(0, trimmed.length),
                                ),
                            )
                        }
                        curY = nextY
                        tokenIdx++
                    }

                    if (colRuns.isNotEmpty()) {
                        currentColumns.add(
                            VerticalColumnData(
                                columnIndex = currentColumns.size,
                                x = colX,
                                width = emPx,
                                topY = startY,
                                bottomY = curY,
                                isTitle = isTitle,
                                runs = colRuns,
                            ),
                        )
                    }
                    isFirstColOfPara = false
                }

                // Subtle paragraph / title column separation
                val extraGap = if (isTitle) colAdvancePx * 0.55f else paraGapPx * 0.45f
                if (extraGap > 0.5f && currentColumns.isNotEmpty()) {
                    currentRightCursorX -= extraGap
                }
                if (pagePlainBuilder.isNotEmpty() && pagePlainBuilder.length < 4096) {
                    pagePlainBuilder.append('\n')
                }
            }
        }

        flushVerticalTextPage()

        if (rawPages.isEmpty()) {
            return listOf(
                ComposedPage(
                    chapterIndex = chapterIndex,
                    chapterTitle = cleanChapterTitle,
                    pageIndex = 0,
                    totalPagesInChapter = 1,
                    elements = emptyList(),
                    plainSnippet = cleanChapterTitle,
                ),
            )
        }

        val total = rawPages.size
        return rawPages.mapIndexed { idx, (elements, startOff, endOff) ->
            ComposedPage(
                chapterIndex = chapterIndex,
                chapterTitle = cleanChapterTitle,
                pageIndex = idx,
                totalPagesInChapter = total,
                elements = elements,
                plainSnippet = buildPageSnippet(elements, cleanChapterTitle),
                startCharOffset = startOff,
                endCharOffset = endOff,
            )
        }
    }

    fun drawVerticalSlice(
        canvas: Canvas,
        data: VerticalPageSliceData,
        xOffset: Float,
        yShift: Float,
        bodyPaint: TextPaint,
        titlePaint: TextPaint,
    ) {
        val paint = drawPaintLocal.get()!!
        val decorPaint = decorPaintLocal.get()!!

        for (col in data.columns) {
            val basePaint = if (col.isTitle) titlePaint else bodyPaint
            val fm = basePaint.fontMetrics
            val glyphBoxCenterOffset = -(fm.ascent + fm.descent) * 0.5f

            for (run in col.runs) {
                paint.set(basePaint)
                if ((run.styleBits and STYLE_BOLD) != 0 && data.boldTypeface != null) {
                    paint.typeface = data.boldTypeface
                }
                if ((run.styleBits and STYLE_ITALIC) != 0) {
                    paint.textSkewX = -0.18f
                }
                val baseColor = run.colorArgb ?: basePaint.color
                paint.color = if (run.alphaFactor < 0.999f) {
                    applyAlpha(baseColor, run.alphaFactor)
                } else {
                    baseColor
                }

                val cx = xOffset + run.x + run.width * 0.5f
                val cy = yShift + run.y + run.height * 0.5f

                when (run.kind) {
                    VerticalRunKind.UPRIGHT -> {
                        val tw = paint.measureText(run.text)
                        canvas.drawText(run.text, cx - tw * 0.5f, cy + glyphBoxCenterOffset, paint)
                    }

                    VerticalRunKind.PUNCT_TOP_RIGHT -> {
                        val tw = paint.measureText(run.text)
                        val dx = run.width * 0.24f
                        val dy = -run.height * 0.24f
                        canvas.drawText(run.text, cx - tw * 0.5f + dx, cy + glyphBoxCenterOffset + dy, paint)
                    }

                    VerticalRunKind.SMALL_KANA -> {
                        val tw = paint.measureText(run.text)
                        val dx = run.width * 0.08f
                        val dy = -run.height * 0.07f
                        canvas.drawText(run.text, cx - tw * 0.5f + dx, cy + glyphBoxCenterOffset + dy, paint)
                    }

                    VerticalRunKind.TATE_CHU_YOKO -> {
                        if (run.text.length >= 2) {
                            paint.textSize = basePaint.textSize * 0.84f
                        }
                        val subFm = paint.fontMetrics
                        val subCenterOffset = -(subFm.ascent + subFm.descent) * 0.5f
                        val tw = paint.measureText(run.text)
                        canvas.drawText(run.text, cx - tw * 0.5f, cy + subCenterOffset, paint)
                    }

                    VerticalRunKind.ROTATED_90 -> {
                        val tw = paint.measureText(run.text)
                        canvas.save()
                        canvas.translate(cx, cy)
                        canvas.rotate(90f)
                        canvas.drawText(run.text, -tw * 0.5f, glyphBoxCenterOffset, paint)
                        canvas.restore()
                    }
                }

                // Inline underline (bōsen along right edge of column) & strikethrough (center vertical line)
                if ((run.styleBits and STYLE_UNDERLINE) != 0) {
                    decorPaint.color = paint.color
                    decorPaint.strokeWidth = max(1.4f, run.width * 0.06f)
                    val lineX = xOffset + run.x + run.width + decorPaint.strokeWidth * 0.8f
                    canvas.drawLine(lineX, yShift + run.y, lineX, yShift + run.y + run.height, decorPaint)
                }
                if ((run.styleBits and STYLE_STRIKE) != 0) {
                    decorPaint.color = paint.color
                    decorPaint.strokeWidth = max(1.3f, run.width * 0.055f)
                    canvas.drawLine(cx, yShift + run.y, cx, yShift + run.y + run.height, decorPaint)
                }
            }
        }
    }

    fun hitTestVerticalSlice(
        sliceIndex: Int,
        data: VerticalPageSliceData,
        touchX: Float,
        touchY: Float,
        horizontalMarginPx: Float,
        topMarginPx: Float,
    ): CharHitResult? {
        if (data.columns.isEmpty()) return null
        val localX = touchX - horizontalMarginPx
        val localY = touchY - topMarginPx

        var bestCol: VerticalColumnData? = null
        var bestColDist = Float.MAX_VALUE
        for (col in data.columns) {
            if (col.runs.isEmpty()) continue
            val colCx = col.x + col.width * 0.5f
            val dist = abs(localX - colCx)
            if (dist < bestColDist) {
                bestColDist = dist
                bestCol = col
            }
        }
        val col = bestCol ?: return null

        var bestRun: VerticalGlyphRun? = null
        var bestRunDist = Float.MAX_VALUE
        for (run in col.runs) {
            val runCy = run.y + run.height * 0.5f
            val dist = abs(localY - runCy)
            if (dist < bestRunDist) {
                bestRunDist = dist
                bestRun = run
            }
        }
        val run = bestRun ?: return null
        val rect = ComposeRect(
            left = horizontalMarginPx + run.x,
            top = topMarginPx + run.y,
            right = horizontalMarginPx + run.x + run.width,
            bottom = topMarginPx + run.y + run.height,
        )
        return CharHitResult(
            sliceIndex = sliceIndex,
            logicalCharOffset = run.startLogicalOffset,
            lineRect = rect,
        )
    }

    fun resolveVerticalRangeRects(
        data: VerticalPageSliceData,
        startOffset: Int,
        endOffset: Int,
        horizontalMarginPx: Float,
        topMarginPx: Float,
    ): List<ComposeRect> {
        if (endOffset <= startOffset || data.columns.isEmpty()) return emptyList()
        val out = ArrayList<ComposeRect>(4)
        for (col in data.columns) {
            var minY = Float.MAX_VALUE
            var maxY = Float.NEGATIVE_INFINITY
            for (run in col.runs) {
                if (run.endLogicalOffset <= startOffset || run.startLogicalOffset >= endOffset) continue
                if (run.y < minY) minY = run.y
                if (run.y + run.height > maxY) maxY = run.y + run.height
            }
            if (minY < Float.MAX_VALUE && maxY > minY + 1f) {
                out.add(
                    ComposeRect(
                        left = horizontalMarginPx + col.x,
                        top = topMarginPx + minY,
                        right = horizontalMarginPx + col.x + col.width,
                        bottom = topMarginPx + maxY,
                    ),
                )
            }
        }
        return out
    }
}
