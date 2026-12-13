package com.squartor.reader.ui.reader

import com.squartor.reader.ui.reader.NativeTextJustifierAndHitTest.JustifyToken
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.data.InlineStyleKind
import com.squartor.reader.data.InlineStyleSpan
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.FULLWIDTH_INDENT
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.STYLE_BOLD
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.STYLE_CODE
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.STYLE_FOOTNOTE
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.STYLE_ITALIC
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.STYLE_STRIKETHROUGH
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.STYLE_UNDERLINE
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.adaptEpubColorForPaper
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.applyAlpha
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.computeFootnoteBadgeRect
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.drawFootnoteBadgeCanvas
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.footnoteRectLocal
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.leftSparseCjkPunctuation
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.lineEndProhibitedChars
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.lineStartProhibitedChars
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.measureFootnoteBadgeWidth
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.monospaceBoldTypeface
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.rightSparseCjkPunctuation
import com.squartor.reader.ui.reader.NativeStaticLayoutPager.Companion.DEFAULT_FOOTNOTE_ACCENT_ARGB
import com.squartor.reader.ui.reader.NativeStaticLayoutPager.Companion.WORD_JOINER
import kotlin.math.min
import kotlin.math.roundToInt

internal fun NativeTextJustifierAndHitTest.drawSliceWithJustification(
    canvas: Canvas,
    master: StaticLayout,
    slice: PageElement.TextSlice,
    justifiedData: JustifiedSliceData,
    paint: TextPaint,
    effectiveWidth: Int,
    textX: Float,
    sliceTop: Float,
    footnoteAccentArgb: Int = DEFAULT_FOOTNOTE_ACCENT_ARGB,
    hiddenFootnoteCenterX: Float = Float.NaN,
    hiddenFootnoteCenterY: Float = Float.NaN,
) {
    val scratchPaint = justifiedScratchPaintLocal.get()!!
    scratchPaint.set(paint)
    scratchPaint.isUnderlineText = false
    scratchPaint.isStrikeThruText = false
    var activeStyleBits = -1
    var activeAlpha = -1f
    var activeColorOverride: Int? = null
    var colorInitialized = false

    val lines = justifiedData.lines
    val count = lines.size
    var i = 0
    while (i < count) {
        val lineData = lines[i]
        if (lineData != null) {
            val baselineY = sliceTop + lineData.baselineOffsetPx
            val runs = lineData.runs
            for (r in 0 until runs.size) {
                val run = runs[r]
                if (run.isFootnote) {
                    drawFootnoteBadgeCanvas(
                        canvas = canvas,
                        label = run.text,
                        x = textX + run.x,
                        baselineY = baselineY,
                        basePaint = paint,
                        accentColorArgb = footnoteAccentArgb,
                        hiddenCenterX = hiddenFootnoteCenterX,
                        hiddenCenterY = hiddenFootnoteCenterY,
                    )
                    continue
                }
                if (run.styleBits != activeStyleBits) {
                    activeStyleBits = run.styleBits
                    scratchPaint.typeface = when {
                        (activeStyleBits and STYLE_CODE) != 0 -> {
                            if ((activeStyleBits and STYLE_BOLD) != 0) {
                                monospaceBoldTypeface
                            } else {
                                Typeface.MONOSPACE
                            }
                        }
                        (activeStyleBits and STYLE_BOLD) != 0 ->
                            justifiedData.boldTypeface ?: paint.typeface
                        else -> paint.typeface
                    }
                    scratchPaint.textSize = if ((activeStyleBits and STYLE_CODE) != 0) {
                        paint.textSize * 0.92f
                    } else {
                        paint.textSize
                    }
                    scratchPaint.textSkewX = if ((activeStyleBits and STYLE_ITALIC) != 0) {
                        -0.18f
                    } else {
                        paint.textSkewX
                    }
                }
                if (run.alphaFactor != activeAlpha || run.colorArgb != activeColorOverride || !colorInitialized) {
                    activeAlpha = run.alphaFactor
                    activeColorOverride = run.colorArgb
                    colorInitialized = true
                    val baseColor = run.colorArgb ?: paint.color
                    scratchPaint.color = if (activeAlpha < 0.999f) {
                        applyAlpha(baseColor, activeAlpha)
                    } else {
                        baseColor
                    }
                }
                canvas.drawText(run.text, textX + run.x, baselineY, scratchPaint)
            }

            val decos = lineData.decorations
            if (decos != null && decos.isNotEmpty()) {
                val decoPaint = justifiedDecoPaintLocal.get()!!
                decoPaint.strokeWidth = (paint.textSize * 0.055f).coerceAtLeast(1.2f)
                val underlineY = baselineY + paint.textSize * 0.13f
                val strikeY = baselineY - paint.textSize * 0.29f
                for (d in 0 until decos.size) {
                    val seg = decos[d]
                    decoPaint.color = if (seg.alphaFactor < 0.999f) {
                        applyAlpha(paint.color, seg.alphaFactor)
                    } else {
                        paint.color
                    }
                    if (seg.isUnderline) {
                        canvas.drawLine(
                            textX + seg.startX,
                            underlineY,
                            textX + seg.endX,
                            underlineY,
                            decoPaint,
                        )
                    }
                    if (seg.isStrikethrough) {
                        canvas.drawLine(
                            textX + seg.startX,
                            strikeY,
                            textX + seg.endX,
                            strikeY,
                            decoPaint,
                        )
                    }
                }
            }
            i++
        } else {
            val runStartOffset = i
            var runEndOffset = i
            while (runEndOffset + 1 < count && lines[runEndOffset + 1] == null) {
                runEndOffset++
            }
            val rStart = slice.startLine + runStartOffset
            val rEnd = slice.startLine + runEndOffset
            val topClip = if (rStart <= 0) {
                sliceTop - 4f
            } else {
                sliceTop + (master.getLineTop(rStart) - slice.lineTopPx).toFloat()
            }
            val bottomClip = if (rEnd >= master.lineCount - 1) {
                sliceTop + slice.height + 4f
            } else {
                sliceTop + (master.getLineBottom(rEnd) - slice.lineTopPx).toFloat()
            }
            master.paint.color = paint.color
            canvas.save()
            canvas.clipRect(
                textX - 8f,
                topClip,
                textX + effectiveWidth + 8f,
                bottomClip,
            )
            canvas.translate(textX, sliceTop - slice.lineTopPx.toFloat())
            master.draw(canvas)
            canvas.restore()
            i = runEndOffset + 1
        }
    }
}

internal fun NativeTextJustifierAndHitTest.prepareRunPaint(
    scratch: TextPaint,
    basePaint: TextPaint,
    styleBits: Int,
    boldTypeface: Typeface?,
) {
    scratch.set(basePaint)
    scratch.typeface = when {
        (styleBits and STYLE_CODE) != 0 -> {
            if ((styleBits and STYLE_BOLD) != 0) monospaceBoldTypeface else Typeface.MONOSPACE
        }
        (styleBits and STYLE_BOLD) != 0 -> boldTypeface ?: basePaint.typeface
        else -> basePaint.typeface
    }
    scratch.textSize = if ((styleBits and STYLE_CODE) != 0) basePaint.textSize * 0.92f else basePaint.textSize
    scratch.textSkewX = if ((styleBits and STYLE_ITALIC) != 0) -0.18f else basePaint.textSkewX
}

internal fun NativeTextJustifierAndHitTest.resolveSlicePaint(
    slice: PageElement.TextSlice,
    bodyPaint: TextPaint?,
    titlePaint: TextPaint?,
): TextPaint? {
    val explicit = if (slice.isTitle) titlePaint else bodyPaint
    return explicit ?: slice.masterLayout?.paint
}

internal fun NativeTextJustifierAndHitTest.extractCleanSliceText(slice: PageElement.TextSlice): String {
    val raw = slice.text
    if (raw.isEmpty()) return ""
    val sb = StringBuilder(raw.length)
    var skipIndent = if (slice.startLine == 0 && slice.hasLeadingIndent) FULLWIDTH_INDENT.length else 0
    for (i in 0 until raw.length) {
        val ch = raw[i]
        if (ch == WORD_JOINER) continue
        if (skipIndent > 0 && ch == '\u3000') {
            skipIndent--
            continue
        }
        skipIndent = 0
        sb.append(ch)
    }
    return sb.toString()
}

internal fun NativeTextJustifierAndHitTest.computeLineGlyphVerticalBounds(
    master: StaticLayout,
    slice: PageElement.TextSlice,
    lineIdx: Int,
    sliceTop: Float,
    paint: TextPaint?,
): Pair<Float, Float> {
    val lineTopY = sliceTop + (master.getLineTop(lineIdx) - slice.lineTopPx).toFloat()
    val lineBottomY = sliceTop + (master.getLineBottom(lineIdx) - slice.lineTopPx).toFloat()
    val activePaint = paint ?: master.paint
    val baselineY = sliceTop + (master.getLineBaseline(lineIdx) - slice.lineTopPx).toFloat()
    val fm = activePaint.fontMetrics
    val glyphTop = (baselineY + fm.ascent - 1.5f).coerceIn(lineTopY - 2f, lineBottomY)
    val glyphBottom = (baselineY + fm.descent + 1.5f).coerceIn(glyphTop + 2f, lineBottomY + 2f)
    return glyphTop to glyphBottom
}

internal fun NativeTextJustifierAndHitTest.resolveRunWidth(
    run: JustifiedDrawRun,
    scratchPaint: TextPaint,
    basePaint: TextPaint,
    boldTypeface: Typeface?,
): Float {
    if (run.advanceWidth > 0f) return run.advanceWidth
    if (run.isFootnote) return measureFootnoteBadgeWidth(run.text, basePaint)
    prepareRunPaint(scratchPaint, basePaint, run.styleBits, boldTypeface)
    return scratchPaint.measureText(run.text)
}

internal fun NativeTextJustifierAndHitTest.isSelectionClauseDelimiter(ch: Char): Boolean {
    return ch == '\n' || ch == '\r' || ch == '\t' || ch == ' ' || ch == '\u3000' ||
        ch == '。' || ch == '！' || ch == '？' || ch == '；' || ch == '，' ||
        ch == '、' || ch == '：' || ch == '…' || ch == '—' ||
        ch == '「' || ch == '」' || ch == '『' || ch == '』' ||
        ch == '“' || ch == '”' || ch == '‘' || ch == '’' ||
        ch == '（' || ch == '）' || ch == '《' || ch == '》' ||
        ch == '【' || ch == '】' || ch == '(' || ch == ')' ||
        ch == ',' || ch == '.' || ch == '!' || ch == '?' || ch == ';' || ch == ':'
}

internal fun NativeTextJustifierAndHitTest.buildJustifiedLineData(
    kinsokuText: String,
    layout: StaticLayout,
    lineIdx: Int,
    lineTopPx: Int,
    effectiveWidth: Int,
    basePaint: TextPaint,
    kinsokuSpans: List<InlineStyleSpan>,
    kernByIndex: Map<Int, CjkKernAdjustment>?,
    alphaFactor: Float,
    hasLeadingIndent: Boolean,
    isPaperDark: Boolean,
    paraBaseOffset: Int,
    logicalOffsetAtKinsokuIdx: IntArray,
    scratch: NativeLayoutPaginationScratch,
): JustifiedLineData? {
    if (lineIdx >= layout.lineCount - 1) return null
    val lineStart = layout.getLineStart(lineIdx)
    val lineEnd = layout.getLineEnd(lineIdx)
    if (lineEnd <= lineStart || lineEnd > kinsokuText.length) return null
    if (kinsokuText[lineEnd - 1] == '\n') return null

    var effectiveEnd = lineEnd
    while (effectiveEnd > lineStart) {
        val ch = kinsokuText[effectiveEnd - 1]
        if (ch == ' ' || ch == '\t' || ch == '\n' || ch == '\r' || ch == WORD_JOINER) {
            effectiveEnd--
        } else {
            break
        }
    }
    if (effectiveEnd <= lineStart) return null
    if (!containsCjkOrFullwidth(kinsokuText, lineStart, effectiveEnd)) return null

    var cursor = lineStart
    var indentPx = 0f
    if (lineIdx == 0 && hasLeadingIndent) {
        var consumedIndent = 0
        while (cursor < effectiveEnd && consumedIndent < FULLWIDTH_INDENT.length) {
            val ch = kinsokuText[cursor]
            if (ch == WORD_JOINER) {
                cursor++
            } else if (ch == '\u3000') {
                consumedIndent++
                cursor++
            } else {
                break
            }
        }
        if (consumedIndent > 0) {
            indentPx = basePaint.measureText(kinsokuText, lineStart, cursor)
        }
    }
    while (cursor < effectiveEnd && kinsokuText[cursor] == WORD_JOINER) {
        cursor++
    }
    if (cursor >= effectiveEnd) return null

    val tokens = ArrayList<JustifyToken>(effectiveEnd - cursor)
    var totalAdvance = 0f
    var anyUnderline = false
    var anyStrikethrough = false
    val fnByStart = if (kinsokuSpans.any { it.kind == InlineStyleKind.FOOTNOTE_REF }) {
        HashMap<Int, InlineStyleSpan>().apply {
            for (sp in kinsokuSpans) {
                if (sp.kind == InlineStyleKind.FOOTNOTE_REF) {
                    put(sp.start, sp)
                }
            }
        }
    } else {
        null
    }

    var i = cursor
    while (i < effectiveEnd) {
        val ch = kinsokuText[i]
        if (ch == WORD_JOINER) {
            i++
            continue
        }

        val fnSpan = fnByStart?.get(i)
        if (fnSpan != null && fnSpan.end > i) {
            val fnEnd = min(fnSpan.end, effectiveEnd)
            val label = EpubStreamEngine.normalizeFootnoteBadgeLabel(
                fnSpan.noteLabel ?: kinsokuText.substring(i, fnEnd)
            )
            val adv = measureFootnoteBadgeWidth(label, basePaint)
            totalAdvance += adv
            tokens.add(
                JustifyToken(
                    text = label,
                    advanceWidth = adv,
                    drawShiftPx = 0f,
                    styleBits = STYLE_FOOTNOTE,
                    isSpace = false,
                    isLatinWord = false,
                    hasKern = false,
                    firstCodePoint = '1'.code,
                    lastCodePoint = '1'.code,
                    isFootnote = true,
                    footnoteLabel = label,
                    footnoteContent = fnSpan.noteContent,
                    startLogicalOffset = paraBaseOffset + logicalOffsetAtKinsokuIdx[i],
                    endLogicalOffset = paraBaseOffset + logicalOffsetAtKinsokuIdx[fnEnd],
                )
            )
            i = fnEnd
            continue
        }

        var styleBits = 0
        var tokenColorArgb: Int? = null
        var nextBoundary = effectiveEnd
        if (kinsokuSpans.isNotEmpty()) {
            for (sIdx in 0 until kinsokuSpans.size) {
                val sp = kinsokuSpans[sIdx]
                if (i in sp.start until sp.end) {
                    when (sp.kind) {
                        InlineStyleKind.BOLD -> styleBits = styleBits or STYLE_BOLD
                        InlineStyleKind.ITALIC -> styleBits = styleBits or STYLE_ITALIC
                        InlineStyleKind.UNDERLINE -> styleBits = styleBits or STYLE_UNDERLINE
                        InlineStyleKind.STRIKETHROUGH -> styleBits = styleBits or STYLE_STRIKETHROUGH
                        InlineStyleKind.CODE -> styleBits = styleBits or STYLE_CODE
                        InlineStyleKind.COLOR -> {
                            sp.colorArgb?.let { rawC ->
                                adaptEpubColorForPaper(rawC, isPaperDark)?.let { tokenColorArgb = it }
                            }
                        }
                        InlineStyleKind.FONT_SCALE -> Unit
                        InlineStyleKind.FOOTNOTE_REF -> styleBits = styleBits or STYLE_FOOTNOTE
                    }
                    if (sp.end < nextBoundary) nextBoundary = sp.end
                } else if (sp.start in (i + 1) until nextBoundary) {
                    nextBoundary = sp.start
                }
            }
        }
        if ((styleBits and STYLE_UNDERLINE) != 0) anyUnderline = true
        if ((styleBits and STYLE_STRIKETHROUGH) != 0) anyStrikethrough = true
        scratch.prepareStyledPaint(styleBits)

        if (ch == ' ' || ch == '\t') {
            val adv = scratch.styledPaint.measureText(" ")
            totalAdvance += adv
            tokens.add(
                JustifyToken(
                    text = " ",
                    advanceWidth = adv,
                    drawShiftPx = 0f,
                    styleBits = styleBits,
                    isSpace = true,
                    isLatinWord = false,
                    hasKern = false,
                    firstCodePoint = ' '.code,
                    lastCodePoint = ' '.code,
                    startLogicalOffset = paraBaseOffset + logicalOffsetAtKinsokuIdx[i],
                    endLogicalOffset = paraBaseOffset + logicalOffsetAtKinsokuIdx[i + 1],
                )
            )
            i++
            continue
        }

        val kernAdj = kernByIndex?.get(i)
        if (kernAdj != null) {
            val clusterEnd = advanceGraphemeCluster(kinsokuText, i, nextBoundary)
            val tokText = kinsokuText.substring(i, clusterEnd)
            val adv = (scratch.styledPaint.textSize * kernAdj.advanceEm).roundToInt().coerceAtLeast(1).toFloat()
            val shiftPx = scratch.styledPaint.textSize * kernAdj.drawShiftEm
            totalAdvance += adv
            tokens.add(
                JustifyToken(
                    text = tokText,
                    advanceWidth = adv,
                    drawShiftPx = shiftPx,
                    styleBits = styleBits,
                    isSpace = false,
                    isLatinWord = false,
                    hasKern = true,
                    firstCodePoint = Character.codePointAt(tokText, 0),
                    lastCodePoint = Character.codePointBefore(tokText, tokText.length),
                    colorArgb = tokenColorArgb,
                    startLogicalOffset = paraBaseOffset + logicalOffsetAtKinsokuIdx[i],
                    endLogicalOffset = paraBaseOffset + logicalOffsetAtKinsokuIdx[clusterEnd],
                )
            )
            i = clusterEnd
            continue
        }

        if (isLatinWordCoreChar(ch)) {
            var wordEnd = i + 1
            while (wordEnd < nextBoundary && kernByIndex?.get(wordEnd) == null) {
                val wch = kinsokuText[wordEnd]
                if (wch == WORD_JOINER) break
                if (isLatinWordCoreChar(wch)) {
                    wordEnd++
                } else if (
                    (wch == '-' || wch == '\'' || wch == '’' || wch == '.' || wch == '/') &&
                    wordEnd + 1 < nextBoundary &&
                    isLatinWordCoreChar(kinsokuText[wordEnd + 1])
                ) {
                    wordEnd++
                } else {
                    break
                }
            }
            val tokText = kinsokuText.substring(i, wordEnd)
            val adv = scratch.styledPaint.measureText(tokText)
            totalAdvance += adv
            tokens.add(
                JustifyToken(
                    text = tokText,
                    advanceWidth = adv,
                    drawShiftPx = 0f,
                    styleBits = styleBits,
                    isSpace = false,
                    isLatinWord = true,
                    hasKern = false,
                    firstCodePoint = Character.codePointAt(tokText, 0),
                    lastCodePoint = Character.codePointBefore(tokText, tokText.length),
                    colorArgb = tokenColorArgb,
                    startLogicalOffset = paraBaseOffset + logicalOffsetAtKinsokuIdx[i],
                    endLogicalOffset = paraBaseOffset + logicalOffsetAtKinsokuIdx[wordEnd],
                )
            )
            i = wordEnd
            continue
        }

        val clusterEnd = advanceGraphemeCluster(kinsokuText, i, nextBoundary)
        val tokText = kinsokuText.substring(i, clusterEnd)
        val adv = scratch.styledPaint.measureText(tokText)
        totalAdvance += adv
        tokens.add(
            JustifyToken(
                text = tokText,
                advanceWidth = adv,
                drawShiftPx = 0f,
                styleBits = styleBits,
                isSpace = false,
                isLatinWord = false,
                hasKern = false,
                firstCodePoint = Character.codePointAt(tokText, 0),
                lastCodePoint = Character.codePointBefore(tokText, tokText.length),
                colorArgb = tokenColorArgb,
                startLogicalOffset = paraBaseOffset + logicalOffsetAtKinsokuIdx[i],
                endLogicalOffset = paraBaseOffset + logicalOffsetAtKinsokuIdx[clusterEnd],
            )
        )
        i = clusterEnd
    }

    if (tokens.size < 2) return null

    var excessLeft = 0f
    val firstTok = tokens[0]
    if (!(lineIdx == 0 && indentPx > 0f) &&
        firstTok.drawShiftPx == 0f &&
        !firstTok.isSpace &&
        firstTok.text.length == 1 &&
        leftSparseCjkPunctuation.contains(firstTok.text[0])
    ) {
        scratch.prepareNoLsPaint(firstTok.styleBits)
        val rawAdv = scratch.noLsPaint.measureText(firstTok.text)
        scratch.noLsPaint.getTextBounds(firstTok.text, 0, firstTok.text.length, scratch.bounds)
        excessLeft = (scratch.bounds.left - scratch.noLsPaint.textSize * 0.06f)
            .coerceIn(0f, rawAdv * 0.42f)
    }

    var excessRight = 0f
    val lastTok = tokens[tokens.lastIndex]
    if (lastTok.drawShiftPx == 0f &&
        !lastTok.hasKern &&
        !lastTok.isSpace &&
        lastTok.text.length == 1 &&
        rightSparseCjkPunctuation.contains(lastTok.text[0])
    ) {
        scratch.prepareNoLsPaint(lastTok.styleBits)
        val rawAdv = scratch.noLsPaint.measureText(lastTok.text)
        scratch.noLsPaint.getTextBounds(lastTok.text, 0, lastTok.text.length, scratch.bounds)
        if (scratch.bounds.right > 0) {
            excessRight = (rawAdv - scratch.bounds.right - scratch.noLsPaint.textSize * 0.06f)
                .coerceIn(0f, rawAdv * 0.42f)
        }
    }

    val naturalSpan = indentPx - excessLeft + totalAdvance
    val targetSpan = effectiveWidth.toFloat() + excessRight
    val slack = targetSpan - naturalSpan
    if (slack <= 0.5f || slack > effectiveWidth * 0.42f) return null

    val weights = FloatArray(tokens.size)
    var totalWeight = 0f
    for (k in 0 until tokens.size) {
        val curr = tokens[k]
        val w = when {
            k == tokens.lastIndex -> 0f
            curr.isSpace -> 1.5f
            tokens[k + 1].isSpace -> 0f
            curr.isLatinWord && tokens[k + 1].isLatinWord -> 0f
            (curr.lastCodePoint == '—'.code && tokens[k + 1].firstCodePoint == '—'.code) ||
                (curr.lastCodePoint == '…'.code && tokens[k + 1].firstCodePoint == '…'.code) -> 0f
            curr.hasKern -> 0f
            isTrailingAttachedCodePoint(tokens[k + 1].firstCodePoint) -> 0f
            isLeadingAttachedCodePoint(curr.lastCodePoint) -> 0f
            else -> 1.0f
        }
        weights[k] = w
        totalWeight += w
    }

    if (totalWeight <= 0.001f) {
        for (k in 0 until tokens.lastIndex) {
            val curr = tokens[k]
            if (curr.isSpace || tokens[k + 1].isSpace) continue
            if (curr.isLatinWord && tokens[k + 1].isLatinWord) continue
            if ((curr.lastCodePoint == '—'.code && tokens[k + 1].firstCodePoint == '—'.code) ||
                (curr.lastCodePoint == '…'.code && tokens[k + 1].firstCodePoint == '…'.code)
            ) {
                continue
            }
            if (curr.hasKern) continue
            weights[k] = 0.5f
            totalWeight += 0.5f
        }
        if (totalWeight <= 0.001f) return null
    }

    val unitExtra = slack / totalWeight
    if (unitExtra > basePaint.textSize * 0.65f) return null

    val runs = ArrayList<JustifiedDrawRun>(tokens.size)
    var lineFootnotes: MutableList<PageFootnoteHit>? = null
    val baselineRel = (layout.getLineBaseline(lineIdx) - lineTopPx).toFloat()
    var accText: StringBuilder? = null
    var accStartX = 0f
    var accStyleBits = 0
    var accColorArgb: Int? = null
    var accStartLogical = -1
    var accEndLogical = -1
    var accAdvanceWidth = 0f
    var prevGap = 0f
    var prevHasKern = false

    fun flushAcc() {
        val sb = accText ?: return
        if (sb.isNotEmpty()) {
            runs.add(
                JustifiedDrawRun(
                    text = sb.toString(),
                    x = accStartX,
                    styleBits = accStyleBits,
                    alphaFactor = alphaFactor,
                    colorArgb = accColorArgb,
                    startLogicalOffset = accStartLogical,
                    endLogicalOffset = accEndLogical,
                    advanceWidth = accAdvanceWidth,
                )
            )
        }
        accText = null
    }

    var cursorX = indentPx - excessLeft
    for (k in 0 until tokens.size) {
        val tok = tokens[k]
        val gapAfter = weights[k] * unitExtra
        if (tok.isFootnote) {
            flushAcc()
            val fnLabel = tok.footnoteLabel ?: tok.text
            runs.add(
                JustifiedDrawRun(
                    text = fnLabel,
                    x = cursorX,
                    styleBits = tok.styleBits,
                    alphaFactor = alphaFactor,
                    isFootnote = true,
                    startLogicalOffset = tok.startLogicalOffset,
                    endLogicalOffset = tok.endLogicalOffset,
                    advanceWidth = tok.advanceWidth,
                )
            )
            if (!tok.footnoteContent.isNullOrBlank()) {
                val badgeRect = footnoteRectLocal.get()!!
                val normalizedLabel = computeFootnoteBadgeRect(
                    x = cursorX,
                    baselineY = baselineRel,
                    label = fnLabel,
                    basePaint = basePaint,
                    outRect = badgeRect,
                )
                val list = lineFootnotes ?: ArrayList<PageFootnoteHit>(2).also { lineFootnotes = it }
                list.add(
                    PageFootnoteHit(
                        left = badgeRect.left,
                        top = badgeRect.top,
                        right = badgeRect.right,
                        bottom = badgeRect.bottom,
                        label = normalizedLabel,
                        content = tok.footnoteContent,
                    )
                )
            }
        } else if (!tok.isSpace) {
            val tokenX = cursorX + tok.drawShiftPx
            val canMerge = accText != null &&
                prevGap == 0f &&
                !prevHasKern &&
                !tok.hasKern &&
                tok.drawShiftPx == 0f &&
                tok.styleBits == accStyleBits &&
                tok.colorArgb == accColorArgb &&
                !(k == 1 && excessLeft > 0f) &&
                k < tokens.lastIndex
            if (canMerge) {
                accText!!.append(tok.text)
                if (tok.endLogicalOffset > accEndLogical) accEndLogical = tok.endLogicalOffset
                accAdvanceWidth += tok.advanceWidth
            } else {
                flushAcc()
                if (tok.hasKern || tok.drawShiftPx != 0f) {
                    runs.add(
                        JustifiedDrawRun(
                            text = tok.text,
                            x = tokenX,
                            styleBits = tok.styleBits,
                            alphaFactor = alphaFactor,
                            colorArgb = tok.colorArgb,
                            startLogicalOffset = tok.startLogicalOffset,
                            endLogicalOffset = tok.endLogicalOffset,
                            advanceWidth = tok.advanceWidth,
                        )
                    )
                } else {
                    accText = StringBuilder(tok.text)
                    accStartX = tokenX
                    accStyleBits = tok.styleBits
                    accColorArgb = tok.colorArgb
                    accStartLogical = tok.startLogicalOffset
                    accEndLogical = tok.endLogicalOffset
                    accAdvanceWidth = tok.advanceWidth
                }
            }
        } else {
            flushAcc()
        }
        prevGap = gapAfter
        prevHasKern = tok.hasKern
        cursorX += tok.advanceWidth + gapAfter
    }
    flushAcc()

    val decos = if (anyUnderline || anyStrikethrough) {
        buildLineDecorations(tokens, weights, unitExtra, indentPx - excessLeft, alphaFactor, anyUnderline, anyStrikethrough)
    } else {
        null
    }

    return JustifiedLineData(
        lineIndex = lineIdx,
        baselineOffsetPx = (layout.getLineBaseline(lineIdx) - lineTopPx).toFloat(),
        runs = runs,
        decorations = decos,
        footnotes = lineFootnotes,
    )
}

internal fun NativeTextJustifierAndHitTest.buildLineDecorations(
    tokens: List<JustifyToken>,
    weights: FloatArray,
    unitExtra: Float,
    startCursorX: Float,
    alphaFactor: Float,
    anyUnderline: Boolean,
    anyStrikethrough: Boolean,
): List<JustifiedLineDecoration>? {
    val out = ArrayList<JustifiedLineDecoration>(4)
    if (anyUnderline) {
        collectDecorationSegments(tokens, weights, unitExtra, startCursorX, alphaFactor, STYLE_UNDERLINE, true, out)
    }
    if (anyStrikethrough) {
        collectDecorationSegments(tokens, weights, unitExtra, startCursorX, alphaFactor, STYLE_STRIKETHROUGH, false, out)
    }
    return out.takeIf { it.isNotEmpty() }
}

internal fun NativeTextJustifierAndHitTest.collectDecorationSegments(
    tokens: List<JustifyToken>,
    weights: FloatArray,
    unitExtra: Float,
    startCursorX: Float,
    alphaFactor: Float,
    styleFlag: Int,
    isUnderline: Boolean,
    out: MutableList<JustifiedLineDecoration>,
) {
    var cx = startCursorX
    var inSpan = false
    var segStart = 0f
    var segEnd = 0f
    for (k in 0 until tokens.size) {
        val tok = tokens[k]
        val active = (tok.styleBits and styleFlag) != 0
        if (active) {
            if (!inSpan) {
                inSpan = true
                segStart = cx
            }
            segEnd = cx + tok.advanceWidth
        } else if (inSpan) {
            out.add(
                JustifiedLineDecoration(
                    startX = segStart,
                    endX = segEnd,
                    isUnderline = isUnderline,
                    isStrikethrough = !isUnderline,
                    alphaFactor = alphaFactor,
                )
            )
            inSpan = false
        }
        cx += tok.advanceWidth + weights[k] * unitExtra
    }
    if (inSpan) {
        out.add(
            JustifiedLineDecoration(
                startX = segStart,
                endX = segEnd,
                isUnderline = isUnderline,
                isStrikethrough = !isUnderline,
                alphaFactor = alphaFactor,
            )
        )
    }
}

internal fun NativeTextJustifierAndHitTest.advanceGraphemeCluster(
    text: String,
    start: Int,
    limit: Int,
): Int {
    var end = start + Character.charCount(Character.codePointAt(text, start))
    while (end < limit) {
        if (text[end] == WORD_JOINER) break
        val nextCp = Character.codePointAt(text, end)
        val type = Character.getType(nextCp)
        if (
            type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt() ||
            nextCp in 0xFE00..0xFE0F ||
            nextCp in 0xE0100..0xE01EF
        ) {
            end += Character.charCount(nextCp)
        } else if (nextCp == 0x200D) {
            end += Character.charCount(nextCp)
            if (end < limit && text[end] != WORD_JOINER) {
                end += Character.charCount(Character.codePointAt(text, end))
            }
        } else {
            break
        }
    }
    return end
}

internal fun NativeTextJustifierAndHitTest.isLatinWordCoreChar(ch: Char): Boolean {
    return ch.code < 0x2E80 && (Character.isLetterOrDigit(ch) || ch == '_')
}

internal fun NativeTextJustifierAndHitTest.isTrailingAttachedCodePoint(cp: Int): Boolean {
    if (cp <= 0xFFFF) {
        val ch = cp.toChar()
        if (lineStartProhibitedChars.contains(ch)) return true
        return ch == ',' || ch == '.' || ch == '!' || ch == '?' ||
            ch == ':' || ch == ';' || ch == ')' || ch == ']' || ch == '}' || ch == '%'
    }
    return false
}

internal fun NativeTextJustifierAndHitTest.isLeadingAttachedCodePoint(cp: Int): Boolean {
    if (cp <= 0xFFFF) {
        val ch = cp.toChar()
        if (lineEndProhibitedChars.contains(ch)) return true
        return ch == '(' || ch == '[' || ch == '{'
    }
    return false
}

internal fun NativeTextJustifierAndHitTest.isCjkOrFullwidthCodePoint(cp: Int): Boolean {
    return (cp in 0x2E80..0x9FFF) ||
        (cp in 0xAC00..0xD7AF) ||
        (cp in 0xF900..0xFAFF) ||
        (cp in 0xFE10..0xFE6F) ||
        (cp in 0xFF00..0xFFEF) ||
        (cp in 0x20000..0x2FA1F)
}
