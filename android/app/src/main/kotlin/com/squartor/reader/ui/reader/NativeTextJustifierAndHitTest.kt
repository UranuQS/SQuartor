package com.squartor.reader.ui.reader

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.geometry.Rect as ComposeRect
import com.squartor.reader.data.InlineStyleSpan
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.FULLWIDTH_INDENT
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.applyAlpha
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.buildStaticLayout
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.footnoteSpanHiddenCenterLocal
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.isBlankOrFullwidthSpace
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.measureFootnoteBadgeWidth
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.normalizeAndExpandBlocks
import com.squartor.reader.ui.reader.NativeLayoutPaintAndCache.resolveLayoutAlignment
import com.squartor.reader.ui.reader.NativeStaticLayoutPager.Companion.DEFAULT_FOOTNOTE_ACCENT_ARGB
import com.squartor.reader.ui.reader.NativeStaticLayoutPager.Companion.WORD_JOINER
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object NativeTextJustifierAndHitTest {

    private val quoteBarPaintLocal = ThreadLocal.withInitial {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
    }

    private val quoteBarRectLocal = ThreadLocal.withInitial { RectF() }

    internal val justifiedScratchPaintLocal = ThreadLocal.withInitial {
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    }

    internal val justifiedDecoPaintLocal = ThreadLocal.withInitial {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.BUTT
        }
    }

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
    ) {
        if (slice.text.isEmpty() || contentWidthPx <= 0) return
        val vData = slice.verticalData
        if (vData != null) {
            VerticalTextLayoutEngine.drawVerticalSlice(
                canvas = canvas,
                data = vData,
                xOffset = xOffset,
                yShift = yShift + slice.yOffset,
                bodyPaint = bodyPaint,
                titlePaint = titlePaint,
            )
            return
        }
        val paint = if (slice.isTitle) titlePaint else bodyPaint
        val insetPx = if (slice.isQuote) slice.quoteInsetPx else 0f
        val effectiveWidth = (contentWidthPx - insetPx.roundToInt()).coerceAtLeast(64)
        val alignment = resolveLayoutAlignment(slice.align)
        val sliceTop = slice.yOffset + yShift

        if (slice.isQuote && insetPx > 2f) {
            val barPaint = quoteBarPaintLocal.get()!!.apply {
                color = applyAlpha(paint.color, 0.24f)
            }
            val barWidth = (insetPx * 0.20f).coerceIn(2f, 5f)
            val barLeft = xOffset + 1f
            val barRect = quoteBarRectLocal.get()!!.apply {
                set(
                    barLeft,
                    sliceTop + 2f,
                    barLeft + barWidth,
                    (sliceTop + slice.height - 2f).coerceAtLeast(sliceTop + 4f),
                )
            }
            canvas.drawRoundRect(barRect, barWidth * 0.5f, barWidth * 0.5f, barPaint)
        }

        val textX = xOffset + insetPx
        val master = slice.masterLayout
        if (master != null && slice.cachedWidthPx == effectiveWidth) {
            val justifiedData = slice.justifiedData
            if (justifiedData != null && justifiedData.lines.size == (slice.endLine - slice.startLine + 1)) {
                drawSliceWithJustification(
                    canvas = canvas,
                    master = master,
                    slice = slice,
                    justifiedData = justifiedData,
                    paint = paint,
                    effectiveWidth = effectiveWidth,
                    textX = textX,
                    sliceTop = sliceTop,
                    footnoteAccentArgb = footnoteAccentArgb,
                    hiddenFootnoteCenterX = hiddenFootnoteCenterX,
                    hiddenFootnoteCenterY = hiddenFootnoteCenterY,
                )
            } else {
                master.paint.color = paint.color
                val topClip = if (slice.startLine <= 0) sliceTop - 4f else sliceTop
                val bottomClip = if (slice.endLine >= master.lineCount - 1) {
                    sliceTop + slice.height + 4f
                } else {
                    sliceTop + slice.height
                }
                val hiddenSpanArr = footnoteSpanHiddenCenterLocal.get()!!
                hiddenSpanArr[0] = if (!hiddenFootnoteCenterX.isNaN()) hiddenFootnoteCenterX - textX else Float.NaN
                hiddenSpanArr[1] = if (!hiddenFootnoteCenterY.isNaN()) hiddenFootnoteCenterY - sliceTop + slice.lineTopPx.toFloat() else Float.NaN
                canvas.save()
                canvas.clipRect(
                    textX - 8f,
                    topClip,
                    textX + effectiveWidth + 8f,
                    bottomClip,
                )
                canvas.translate(textX, sliceTop - slice.lineTopPx.toFloat())
                try {
                    master.draw(canvas)
                } finally {
                    hiddenSpanArr[0] = Float.NaN
                    hiddenSpanArr[1] = Float.NaN
                    canvas.restore()
                }
            }
        } else {
            val fallbackLayout = buildStaticLayout(
                text = slice.text,
                paint = paint,
                widthPx = effectiveWidth,
                lineHeightMultiplier = style.lineHeight,
                isTitle = slice.isTitle,
                alignment = alignment,
            )
            canvas.save()
            canvas.translate(textX, sliceTop)
            fallbackLayout.draw(canvas)
            canvas.restore()
        }
    }

    fun findPageIndexForCharOffset(
        pages: List<ComposedPage>,
        charOffset: Int,
    ): Int {
        if (pages.isEmpty() || charOffset <= 0) return 0
        val idx = pages.indexOfLast { it.startCharOffset <= charOffset }
        return if (idx >= 0) idx.coerceIn(0, pages.lastIndex) else 0
    }

    private val hitTestScratchPaintLocal = ThreadLocal.withInitial {
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    }

    internal fun buildMasterKinsokuToLogicalMap(
        masterText: CharSequence,
        hasLeadingIndent: Boolean,
    ): IntArray {
        val indentLen = if (hasLeadingIndent) FULLWIDTH_INDENT.length else 0
        val map = IntArray(masterText.length + 1)
        var logicalCount = 0
        var nonJoinerCount = 0
        for (k in 0 until masterText.length) {
            map[k] = logicalCount
            val ch = masterText[k]
            if (ch != WORD_JOINER) {
                if (nonJoinerCount >= indentLen) {
                    logicalCount++
                }
                nonJoinerCount++
            }
        }
        map[masterText.length] = logicalCount
        return map
    }

    fun hitTestLogicalCharOffset(
        page: ComposedPage,
        touchX: Float,
        touchY: Float,
        horizontalMarginPx: Float = 0f,
        topMarginPx: Float = 0f,
        bodyPaint: TextPaint? = null,
        titlePaint: TextPaint? = null,
    ): CharHitResult? {
        if (page.elements.isEmpty()) return null
        val verticalSlopPx = 24f
        var bestSliceIdx = -1
        var bestSlice: PageElement.TextSlice? = null
        var bestDist = Float.MAX_VALUE

        for (idx in page.elements.indices) {
            val el = page.elements[idx]
            if (el !is PageElement.TextSlice) continue
            val sTop = topMarginPx + el.yOffset
            val sBottom = sTop + el.height
            val dist = when {
                touchY < sTop -> sTop - touchY
                touchY > sBottom -> touchY - sBottom
                else -> 0f
            }
            if (dist <= verticalSlopPx && dist < bestDist) {
                bestDist = dist
                bestSliceIdx = idx
                bestSlice = el
                if (dist == 0f) break
            }
        }
        val slice = bestSlice ?: return null
        val vData = slice.verticalData
        if (vData != null) {
            return VerticalTextLayoutEngine.hitTestVerticalSlice(
                sliceIndex = bestSliceIdx,
                data = vData,
                touchX = touchX,
                touchY = touchY,
                horizontalMarginPx = horizontalMarginPx,
                topMarginPx = topMarginPx + slice.yOffset,
            )
        }
        val sliceTop = topMarginPx + slice.yOffset
        val textX = horizontalMarginPx + (if (slice.isQuote) slice.quoteInsetPx else 0f)
        val relX = touchX - textX
        val master = slice.masterLayout
        val paint = resolveSlicePaint(slice, bodyPaint, titlePaint)

        if (master == null || master.lineCount <= 0) {
            val clean = extractCleanSliceText(slice)
            if (clean.isEmpty()) return null
            val widthApprox = slice.cachedWidthPx.coerceAtLeast(1).toFloat()
            val frac = (relX / widthApprox).coerceIn(0f, 0.999f)
            val charIdx = (frac * clean.length).toInt().coerceIn(0, clean.lastIndex)
            val rect = ComposeRect(
                left = textX,
                top = sliceTop,
                right = textX + widthApprox,
                bottom = sliceTop + slice.height,
            )
            return CharHitResult(
                sliceIndex = bestSliceIdx,
                logicalCharOffset = slice.startCharOffset + charIdx,
                lineRect = rect,
            )
        }

        val safeStartLine = slice.startLine.coerceIn(0, master.lineCount - 1)
        val safeEndLine = slice.endLine.coerceIn(safeStartLine, master.lineCount - 1)
        val relYInMaster = ((touchY - sliceTop) + slice.lineTopPx).roundToInt()
        val lineIdx = master.getLineForVertical(relYInMaster).coerceIn(safeStartLine, safeEndLine)
        val (glyphTop, glyphBottom) = computeLineGlyphVerticalBounds(master, slice, lineIdx, sliceTop, paint)

        val justifiedData = slice.justifiedData
        val relLineIdx = lineIdx - slice.startLine
        val lineData = justifiedData?.lines?.getOrNull(relLineIdx)
        if (lineData != null && lineData.runs.isNotEmpty() && paint != null) {
            val runs = lineData.runs
            val scratch = hitTestScratchPaintLocal.get()!!
            var firstLeft = Float.MAX_VALUE
            var lastRight = Float.NEGATIVE_INFINITY
            var hitRun: JustifiedDrawRun? = null
            var hitRunWidth = 0f
            var minRunDist = Float.MAX_VALUE

            for (r in runs.indices) {
                val run = runs[r]
                val w = resolveRunWidth(run, scratch, paint, justifiedData.boldTypeface)
                val rLeft = run.x
                val rRight = run.x + w
                if (rLeft < firstLeft) firstLeft = rLeft
                if (rRight > lastRight) lastRight = rRight
                if (run.startLogicalOffset < 0) continue
                val dist = when {
                    relX < rLeft -> rLeft - relX
                    relX > rRight -> relX - rRight
                    else -> 0f
                }
                if (dist < minRunDist) {
                    minRunDist = dist
                    hitRun = run
                    hitRunWidth = w
                }
            }
            if (hitRun != null) {
                val runStartLog = hitRun.startLogicalOffset
                val runEndLog = hitRun.endLogicalOffset.coerceAtLeast(runStartLog + 1)
                val chosenOffset = if (hitRun.isFootnote || hitRun.text.length <= 1 || hitRunWidth <= 0f) {
                    runStartLog
                } else {
                    prepareRunPaint(scratch, paint, hitRun.styleBits, justifiedData.boldTypeface)
                    val localX = (relX - hitRun.x).coerceIn(0f, hitRunWidth)
                    val runText = hitRun.text
                    var bestCharIdx = 0
                    var cursorPx = 0f
                    var cIdx = 0
                    while (cIdx < runText.length) {
                        val step = Character.charCount(Character.codePointAt(runText, cIdx))
                        val nextIdx = (cIdx + step).coerceAtMost(runText.length)
                        val chW = scratch.measureText(runText, cIdx, nextIdx)
                        val mid = cursorPx + chW * 0.5f
                        if (localX <= mid) {
                            bestCharIdx = cIdx
                            break
                        }
                        cursorPx += chW
                        bestCharIdx = cIdx
                        cIdx = nextIdx
                    }
                    (runStartLog + bestCharIdx).coerceIn(runStartLog, runEndLog - 1)
                }
                val lineLeftPx = textX + if (firstLeft < Float.MAX_VALUE) firstLeft else 0f
                val lineRightPx = textX + if (lastRight > Float.NEGATIVE_INFINITY) lastRight else slice.cachedWidthPx.toFloat()
                return CharHitResult(
                    sliceIndex = bestSliceIdx,
                    logicalCharOffset = chosenOffset,
                    lineRect = ComposeRect(
                        left = lineLeftPx,
                        top = glyphTop,
                        right = max(lineLeftPx + 1f, lineRightPx),
                        bottom = glyphBottom,
                    ),
                )
            }
        }

        // Fallback: non-justified StaticLayout line
        val masterText = master.text
        val logMap = buildMasterKinsokuToLogicalMap(masterText, slice.hasLeadingIndent)
        val sliceStartChar = master.getLineStart(safeStartLine).coerceIn(0, masterText.length)
        val effectiveParaBase = slice.startCharOffset - logMap[sliceStartChar]

        val lnStart = master.getLineStart(lineIdx).coerceIn(0, masterText.length)
        val lnVisEnd = master.getLineVisibleEnd(lineIdx).coerceIn(lnStart, masterText.length)
        var firstLogicalK = lnStart
        if (lineIdx == 0 && slice.hasLeadingIndent) {
            var indentLeft = FULLWIDTH_INDENT.length
            while (firstLogicalK < lnVisEnd && indentLeft > 0) {
                val ch = masterText[firstLogicalK]
                if (ch == WORD_JOINER) {
                    firstLogicalK++
                } else if (ch == '\u3000') {
                    indentLeft--
                    firstLogicalK++
                } else {
                    break
                }
            }
        }
        while (firstLogicalK < lnVisEnd && masterText[firstLogicalK] == WORD_JOINER) {
            firstLogicalK++
        }
        val rawK = master.getOffsetForHorizontal(lineIdx, relX.coerceAtLeast(0f))
            .coerceIn(firstLogicalK, lnVisEnd)
        var hitK = if (rawK >= lnVisEnd && lnVisEnd > firstLogicalK) lnVisEnd - 1 else rawK
        while (hitK > firstLogicalK && masterText[hitK] == WORD_JOINER) {
            hitK--
        }
        if (hitK < lnVisEnd && masterText[hitK] == WORD_JOINER) {
            while (hitK < lnVisEnd && masterText[hitK] == WORD_JOINER) hitK++
        }
        val safeHitK = hitK.coerceIn(firstLogicalK, (lnVisEnd - 1).coerceAtLeast(firstLogicalK))
        val maxLogInSlice = (slice.endCharOffset - 1).coerceAtLeast(slice.startCharOffset)
        val logicalOffset = (effectiveParaBase + logMap[safeHitK]).coerceIn(slice.startCharOffset, maxLogInSlice)
        val lineLeftPx = textX + master.getLineLeft(lineIdx)
        val lineRightPx = textX + master.getLineRight(lineIdx)
        return CharHitResult(
            sliceIndex = bestSliceIdx,
            logicalCharOffset = logicalOffset,
            lineRect = ComposeRect(
                left = lineLeftPx,
                top = glyphTop,
                right = max(lineLeftPx + 1f, lineRightPx),
                bottom = glyphBottom,
            ),
        )
    }

    fun expandSelectionToClause(
        page: ComposedPage,
        anchorOffset: Int,
    ): IntRange {
        val targetSlice = page.elements.filterIsInstance<PageElement.TextSlice>().firstOrNull { slice ->
            val end = slice.endCharOffset.coerceAtLeast(slice.startCharOffset + 1)
            anchorOffset in slice.startCharOffset until end
        } ?: page.elements.filterIsInstance<PageElement.TextSlice>().minByOrNull { slice ->
            when {
                anchorOffset < slice.startCharOffset -> slice.startCharOffset - anchorOffset
                anchorOffset >= slice.endCharOffset -> anchorOffset - slice.endCharOffset + 1
                else -> 0
            }
        } ?: return anchorOffset..anchorOffset

        val clean = extractCleanSliceText(targetSlice)
        if (clean.isEmpty()) return anchorOffset..anchorOffset
        val baseOffset = targetSlice.startCharOffset
        var rel = (anchorOffset - baseOffset).coerceIn(0, clean.lastIndex)

        // If anchor landed on punctuation/whitespace, nudge to nearest non-delimiter char within 2 chars
        if (isSelectionClauseDelimiter(clean[rel])) {
            if (rel + 1 < clean.length && !isSelectionClauseDelimiter(clean[rel + 1])) {
                rel += 1
            } else if (rel - 1 >= 0 && !isSelectionClauseDelimiter(clean[rel - 1])) {
                rel -= 1
            } else {
                return (baseOffset + rel)..(baseOffset + rel)
            }
        }

        // Latin/digit word expansion
        if (isLatinWordCoreChar(clean[rel])) {
            var s = rel
            var e = rel + 1
            while (s > 0 && (isLatinWordCoreChar(clean[s - 1]) || clean[s - 1] == '\'' || clean[s - 1] == '’' || clean[s - 1] == '-')) {
                s--
            }
            while (e < clean.length && (isLatinWordCoreChar(clean[e]) || clean[e] == '\'' || clean[e] == '’' || clean[e] == '-')) {
                e++
            }
            return (baseOffset + s)..(baseOffset + (e - 1).coerceAtLeast(s))
        }

        // CJK / natural phrase expansion bounded by punctuation
        var clauseStart = rel
        while (clauseStart > 0 && !isSelectionClauseDelimiter(clean[clauseStart - 1])) {
            clauseStart--
        }
        var clauseEnd = rel + 1
        while (clauseEnd < clean.length && !isSelectionClauseDelimiter(clean[clauseEnd])) {
            clauseEnd++
        }
        val clauseLen = clauseEnd - clauseStart
        if (clauseLen in 1..12) {
            return (baseOffset + clauseStart)..(baseOffset + clauseEnd - 1)
        }

        // Long unpunctuated clause: pick a crisp 4~8 char window centered on anchor
        val winStart = max(clauseStart, rel - 2)
        val winEnd = min(clauseEnd, max(winStart + 6, rel + 4))
        val adjustedStart = if (winEnd - winStart < 4 && winStart > clauseStart) {
            max(clauseStart, winEnd - 4)
        } else {
            winStart
        }
        return (baseOffset + adjustedStart)..(baseOffset + (winEnd - 1).coerceAtLeast(adjustedStart))
    }

    /**
     * Resolves the exact slice-relative `[leftPx, rightPx]` horizontal span of logical character
     * range `[startLogicalOffset, endLogicalOffset)` on a CJK-justified line using the same
     * [JustifiedDrawRun] coordinates emitted during rendering.
     */

    internal fun resolveJustifiedLineRangeX(
        lineData: JustifiedLineData,
        startLogicalOffset: Int,
        endLogicalOffset: Int,
        measureRunPrefix: ((run: JustifiedDrawRun, endIndex: Int) -> Float)? = null,
    ): Pair<Float, Float>? {
        if (endLogicalOffset <= startLogicalOffset || lineData.runs.isEmpty()) return null
        var leftPx = Float.MAX_VALUE
        var rightPx = Float.NEGATIVE_INFINITY
        val runs = lineData.runs
        for (r in runs.indices) {
            val run = runs[r]
            val rStart = run.startLogicalOffset
            val rEnd = run.endLogicalOffset
            if (rStart < 0 || rEnd <= rStart) continue
            val overlapStart = max(startLogicalOffset, rStart)
            val overlapEnd = min(endLogicalOffset, rEnd)
            if (overlapEnd <= overlapStart) continue

            val runW = when {
                run.advanceWidth > 0f -> run.advanceWidth
                measureRunPrefix != null -> measureRunPrefix(run, run.text.length)
                else -> 0f
            }
            if (runW <= 0f) continue
            val subStartPx: Float
            val subEndPx: Float
            if (run.isFootnote || (overlapStart == rStart && overlapEnd == rEnd)) {
                subStartPx = 0f
                subEndPx = runW
            } else {
                val runLen = run.text.length.coerceAtLeast(1)
                val localS = (overlapStart - rStart).coerceIn(0, run.text.length)
                val localE = (overlapEnd - rStart).coerceIn(localS, run.text.length)
                if (measureRunPrefix != null) {
                    subStartPx = if (localS <= 0) 0f else measureRunPrefix(run, localS)
                    subEndPx = if (localE >= run.text.length) runW else measureRunPrefix(run, localE)
                } else {
                    subStartPx = runW * (localS.toFloat() / runLen.toFloat())
                    subEndPx = runW * (localE.toFloat() / runLen.toFloat())
                }
            }
            val x0 = run.x + min(subStartPx, subEndPx)
            val x1 = run.x + max(subStartPx, subEndPx)
            if (x0 < leftPx) leftPx = x0
            if (x1 > rightPx) rightPx = x1
        }
        return if (leftPx < Float.MAX_VALUE && rightPx > leftPx + 0.5f) {
            leftPx to rightPx
        } else {
            null
        }
    }

    fun resolveCharRangeRects(
        page: ComposedPage,
        startOffset: Int,
        endOffset: Int,
        horizontalMarginPx: Float = 0f,
        topMarginPx: Float = 0f,
        bodyPaint: TextPaint? = null,
        titlePaint: TextPaint? = null,
    ): List<ComposeRect> {
        if (endOffset <= startOffset || page.elements.isEmpty()) return emptyList()
        val out = ArrayList<ComposeRect>(4)
        var scratchPaint: TextPaint? = null
        fun getScratchPaint(): TextPaint = scratchPaint ?: hitTestScratchPaintLocal.get()!!.also { scratchPaint = it }

        for (el in page.elements) {
            if (el !is PageElement.TextSlice) continue
            val sliceStart = el.startCharOffset
            val sliceEnd = el.endCharOffset.coerceAtLeast(sliceStart)
            val segStart = max(startOffset, sliceStart)
            val segEnd = min(endOffset, sliceEnd)
            if (segEnd <= segStart) continue

            val sliceTop = topMarginPx + el.yOffset
            val vData = el.verticalData
            if (vData != null) {
                out.addAll(
                    VerticalTextLayoutEngine.resolveVerticalRangeRects(
                        data = vData,
                        startOffset = segStart,
                        endOffset = segEnd,
                        horizontalMarginPx = horizontalMarginPx,
                        topMarginPx = sliceTop,
                    ),
                )
                continue
            }
            val textX = horizontalMarginPx + (if (el.isQuote) el.quoteInsetPx else 0f)
            val master = el.masterLayout
            val paint = resolveSlicePaint(el, bodyPaint, titlePaint)
            val justifiedData = el.justifiedData

            if (master == null || master.lineCount <= 0) {
                if (justifiedData != null && justifiedData.lines.isNotEmpty()) {
                    val lineCount = justifiedData.lines.size.coerceAtLeast(1)
                    val lineH = (el.height / lineCount.toFloat()).coerceAtLeast(1f)
                    val prefixMeasurer: ((JustifiedDrawRun, Int) -> Float)? = if (paint != null) {
                        val scratch = getScratchPaint()
                        val measurer: (JustifiedDrawRun, Int) -> Float = { run, endIdx ->
                            if (run.isFootnote) {
                                measureFootnoteBadgeWidth(run.text, paint)
                            } else {
                                prepareRunPaint(scratch, paint, run.styleBits, justifiedData.boldTypeface)
                                scratch.measureText(run.text, 0, endIdx.coerceIn(0, run.text.length))
                            }
                        }
                        measurer
                    } else {
                        null
                    }
                    var addedJustified = false
                    for (relIdx in justifiedData.lines.indices) {
                        val lineData = justifiedData.lines[relIdx] ?: continue
                        val xRange = resolveJustifiedLineRangeX(
                            lineData = lineData,
                            startLogicalOffset = segStart,
                            endLogicalOffset = segEnd,
                            measureRunPrefix = prefixMeasurer,
                        ) ?: continue
                        val topY = sliceTop + relIdx * lineH
                        val bottomY = (topY + lineH).coerceAtMost(sliceTop + el.height)
                        out.add(ComposeRect(textX + xRange.first, topY, textX + xRange.second, max(topY + 2f, bottomY)))
                        addedJustified = true
                    }
                    if (addedJustified) continue
                }
                val widthApprox = el.cachedWidthPx.coerceAtLeast(1).toFloat()
                out.add(ComposeRect(textX, sliceTop, textX + widthApprox, sliceTop + el.height))
                continue
            }

            val safeStartLine = el.startLine.coerceIn(0, master.lineCount - 1)
            val safeEndLine = el.endLine.coerceIn(safeStartLine, master.lineCount - 1)
            val masterText = master.text
            val logMap = buildMasterKinsokuToLogicalMap(masterText, el.hasLeadingIndent)
            val sliceStartChar = master.getLineStart(safeStartLine).coerceIn(0, masterText.length)
            val effectiveParaBase = el.startCharOffset - logMap[sliceStartChar]

            for (ln in safeStartLine..safeEndLine) {
                val lnCharStart = master.getLineStart(ln).coerceIn(0, masterText.length)
                val lnCharEnd = master.getLineEnd(ln).coerceIn(lnCharStart, masterText.length)
                val lnVisEnd = master.getLineVisibleEnd(ln).coerceIn(lnCharStart, masterText.length)
                val lnLogStart = effectiveParaBase + logMap[lnCharStart]
                val lnLogEnd = effectiveParaBase + logMap[lnCharEnd]
                val lineSegStart = max(segStart, lnLogStart)
                val lineSegEnd = min(segEnd, lnLogEnd)
                if (lineSegEnd <= lineSegStart) continue

                val (glyphTop, glyphBottom) = computeLineGlyphVerticalBounds(master, el, ln, sliceTop, paint)
                val relLineIdx = ln - el.startLine
                val lineData = justifiedData?.lines?.getOrNull(relLineIdx)

                if (lineData != null && lineData.runs.isNotEmpty() && paint != null) {
                    val scratch = getScratchPaint()
                    val xRange = resolveJustifiedLineRangeX(
                        lineData = lineData,
                        startLogicalOffset = lineSegStart,
                        endLogicalOffset = lineSegEnd,
                        measureRunPrefix = { run, endIdx ->
                            if (run.isFootnote) {
                                measureFootnoteBadgeWidth(run.text, paint)
                            } else {
                                prepareRunPaint(scratch, paint, run.styleBits, justifiedData.boldTypeface)
                                scratch.measureText(run.text, 0, endIdx.coerceIn(0, run.text.length))
                            }
                        },
                    )
                    if (xRange != null) {
                        out.add(ComposeRect(textX + xRange.first, glyphTop, textX + xRange.second, glyphBottom))
                        continue
                    }
                }

                // Non-justified line exact horizontal mapping
                var kStart = lnCharStart
                if (ln == 0 && el.hasLeadingIndent) {
                    var indentLeft = FULLWIDTH_INDENT.length
                    while (kStart < lnVisEnd && indentLeft > 0) {
                        val ch = masterText[kStart]
                        if (ch == WORD_JOINER) {
                            kStart++
                        } else if (ch == '\u3000') {
                            indentLeft--
                            kStart++
                        } else {
                            break
                        }
                    }
                }
                while (kStart < lnVisEnd && (effectiveParaBase + logMap[kStart] < lineSegStart || masterText[kStart] == WORD_JOINER)) {
                    kStart++
                }
                var kEnd = kStart
                while (kEnd < lnVisEnd && effectiveParaBase + logMap[kEnd] < lineSegEnd) {
                    kEnd++
                }
                if (kEnd <= kStart && lnVisEnd > lnCharStart) {
                    kEnd = (kStart + 1).coerceAtMost(lnVisEnd)
                }
                val rawLeft = if (kStart <= lnCharStart) {
                    master.getLineLeft(ln)
                } else {
                    master.getPrimaryHorizontal(kStart)
                }
                val rawRight = if (kEnd >= lnVisEnd) {
                    master.getLineRight(ln)
                } else {
                    master.getPrimaryHorizontal(kEnd)
                }
                val x0 = textX + min(rawLeft, rawRight)
                val x1 = textX + max(rawLeft, rawRight)
                if (x1 > x0 + 0.5f) {
                    out.add(ComposeRect(x0, glyphTop, x1, glyphBottom))
                }
            }
        }
        return out
    }

    fun extractTextForLogicalRange(
        page: ComposedPage,
        startOffset: Int,
        endOffset: Int,
    ): String {
        if (endOffset <= startOffset) return ""
        val sb = StringBuilder((endOffset - startOffset).coerceAtMost(1024))
        for (el in page.elements) {
            if (el !is PageElement.TextSlice) continue
            val clean = extractCleanSliceText(el)
            if (clean.isEmpty()) continue
            val sliceStart = el.startCharOffset
            val sliceEnd = sliceStart + clean.length
            val segStart = max(startOffset, sliceStart)
            val segEnd = min(endOffset, sliceEnd)
            if (segEnd <= segStart) continue
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(clean, segStart - sliceStart, segEnd - sliceStart)
        }
        return sb.toString()
    }

    fun extractPagePlainTextWithOffsets(
        page: ComposedPage,
    ): Pair<String, Int> {
        val textSlices = page.elements.filterIsInstance<PageElement.TextSlice>()
        if (textSlices.isEmpty()) return "" to page.startCharOffset
        val firstOffset = textSlices.first().startCharOffset
        val sb = StringBuilder(512)
        var cursorOffset = firstOffset
        for (slice in textSlices) {
            val clean = extractCleanSliceText(slice)
            if (clean.isEmpty()) continue
            val gap = slice.startCharOffset - cursorOffset
            if (gap > 0) {
                repeat(gap) { sb.append('\n') }
                cursorOffset = slice.startCharOffset
            } else if (gap < 0) {
                val trimStart = (-gap).coerceAtMost(clean.length)
                if (trimStart < clean.length) {
                    sb.append(clean, trimStart, clean.length)
                    cursorOffset += (clean.length - trimStart)
                }
                continue
            }
            sb.append(clean)
            cursorOffset += clean.length
        }
        return sb.toString() to firstOffset
    }

    /**
     * Single-source-of-truth logical text extraction matching [paginateChapter] character offsets 1:1,
     * allowing background Audiobook / TTS playback to extract chapters and advance across chapters
     * even when the screen is off and no Compose pagination exists.
     */

    fun extractChapterLogicalText(
        chapterIndex: Int,
        chapterTitle: String,
        blocks: List<ReaderBlockItem>,
    ): String {
        val cleanChapterTitle = chapterTitle.trim().ifEmpty { "第 ${chapterIndex + 1} 章" }
        val expandedBlocks = normalizeAndExpandBlocks(chapterIndex, cleanChapterTitle, blocks)
        if (expandedBlocks.isEmpty()) return cleanChapterTitle

        val sb = StringBuilder(4096)
        for (block in expandedBlocks) {
            val kindLower = block.kind.trim().lowercase()
            val isImageBlock = kindLower == "image" ||
                (!block.imageSrc.isNullOrBlank() && block.text.isBlank())
            if (isImageBlock) {
                val src = (block.imageSrc ?: block.text).trim()
                if (src.isEmpty()) continue
                // Matches paginateChapter's 1-char logical placeholder for each image slice
                sb.append('\n')
                continue
            }

            val normalizedBlockText = block.text
                .replace("\r\n", "\n")
                .replace('\r', '\n')
            val rawParagraphs = if (!normalizedBlockText.contains('\n')) {
                listOf(normalizedBlockText)
            } else {
                normalizedBlockText.split('\n')
            }
            for (rawPara in rawParagraphs) {
                var leadTrim = 0
                while (leadTrim < rawPara.length && isBlankOrFullwidthSpace(rawPara[leadTrim])) {
                    leadTrim++
                }
                var endTrim = rawPara.length
                while (endTrim > leadTrim && isBlankOrFullwidthSpace(rawPara[endTrim - 1])) {
                    endTrim--
                }
                if (endTrim <= leadTrim) continue
                sb.append(rawPara, leadTrim, endTrim)
                sb.append('\n')
            }
        }
        return sb.toString()
    }

    internal class JustifyToken(
        val text: String,
        val advanceWidth: Float,
        val drawShiftPx: Float,
        val styleBits: Int,
        val isSpace: Boolean,
        val isLatinWord: Boolean,
        val hasKern: Boolean,
        val firstCodePoint: Int,
        val lastCodePoint: Int,
        val isFootnote: Boolean = false,
        val footnoteLabel: String? = null,
        val footnoteContent: String? = null,
        val colorArgb: Int? = null,
        val startLogicalOffset: Int = -1,
        val endLogicalOffset: Int = -1,
    )

    internal fun buildJustifiedSliceData(
        kinsokuText: String,
        layout: StaticLayout,
        startLine: Int,
        endLine: Int,
        lineTopPx: Int,
        effectiveWidth: Int,
        basePaint: TextPaint,
        boldBodyTypeface: Typeface,
        kinsokuSpans: List<InlineStyleSpan>,
        kernByIndex: Map<Int, CjkKernAdjustment>?,
        alphaFactor: Float,
        hasLeadingIndent: Boolean,
        isPaperDark: Boolean,
        paraBaseOffset: Int,
        logicalOffsetAtKinsokuIdx: IntArray,
        scratch: NativeLayoutPaginationScratch,
    ): JustifiedSliceData? {
        val lineCount = endLine - startLine + 1
        if (lineCount <= 0) return null
        var anyJustified = false
        val resultLines = ArrayList<JustifiedLineData?>(lineCount)
        for (lineIdx in startLine..endLine) {
            val lineData = buildJustifiedLineData(
                kinsokuText = kinsokuText,
                layout = layout,
                lineIdx = lineIdx,
                lineTopPx = lineTopPx,
                effectiveWidth = effectiveWidth,
                basePaint = basePaint,
                kinsokuSpans = kinsokuSpans,
                kernByIndex = kernByIndex,
                alphaFactor = alphaFactor,
                hasLeadingIndent = hasLeadingIndent,
                isPaperDark = isPaperDark,
                paraBaseOffset = paraBaseOffset,
                logicalOffsetAtKinsokuIdx = logicalOffsetAtKinsokuIdx,
                scratch = scratch,
            )
            if (lineData != null) anyJustified = true
            resultLines.add(lineData)
        }
        return if (anyJustified) {
            JustifiedSliceData(
                lines = resultLines,
                boldTypeface = boldBodyTypeface,
            )
        } else {
            null
        }
    }

    internal fun containsCjkOrFullwidth(
        seq: CharSequence,
        start: Int = 0,
        end: Int = seq.length,
    ): Boolean {
        var i = start.coerceAtLeast(0)
        val limit = end.coerceAtMost(seq.length)
        while (i < limit) {
            val cp = Character.codePointAt(seq, i)
            if (isCjkOrFullwidthCodePoint(cp)) return true
            i += Character.charCount(cp)
        }
        return false
    }
}
