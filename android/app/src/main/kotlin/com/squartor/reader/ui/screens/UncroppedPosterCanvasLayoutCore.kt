package com.squartor.reader.ui.screens

import com.squartor.reader.ui.screens.UncroppedPosterCanvasLayout.WeightedEntry
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal fun UncroppedPosterCanvasLayout.leafAspectCost(ar: Double, nat: Double, rank: Int): Double {
    val target = nat.coerceIn(0.58, 0.90)
    val prefMin = max(0.58, target * 0.88)
    val prefMax = min(0.90, target * 1.12)
    return when {
        ar < MIN_SAFE_TILE_ASPECT -> {
            val viol = (MIN_SAFE_TILE_ASPECT - ar) / MIN_SAFE_TILE_ASPECT
            // Steep quadratic barrier forbidding overly skinny vertical strips (e.g. 26-vol series!)
            12.0 + 72.0 * viol * viol
        }
        ar > MAX_SAFE_TILE_ASPECT -> {
            val viol = (ar - MAX_SAFE_TILE_ASPECT) / MAX_SAFE_TILE_ASPECT
            // Steep quadratic barrier forbidding horizontal head-slicing cuts!
            12.0 + 72.0 * viol * viol
        }
        ar < prefMin -> 1.15 + (prefMin - ar) * 4.2
        ar > prefMax -> 1.15 + (ar - prefMax) * 4.5
        else -> 0.72 + abs(ar - target) * 2.10
    }
}

/**
 * Smooth strictly-monotonic perceptual weight in `[0.22, 1.0]`.
 * Preserves unmistakable 4.5× reading-time hierarchy while ensuring 9/16/26-volume series
 * pack every single book cleanly inside the strict portrait band across all 4 tiers.
 */

internal fun UncroppedPosterCanvasLayout.estimateHeroWidthShareInCore(weighted: List<WeightedEntry>): Double {
    val n = weighted.size
    if (n <= 1) return 1.0
    val a0 = weighted[0].naturalAspect.toDouble()
    val a1 = weighted[1].naturalAspect.toDouble()
    return when (n) {
        2 -> if (weighted[0].input.seconds > weighted[1].input.seconds) {
            (weighted[0].weight / (weighted[0].weight + weighted[1].weight)).coerceIn(0.545, 0.575)
        } else {
            a0 / (a0 + a1)
        }
        3 -> {
            val a2 = weighted[2].naturalAspect.toDouble()
            val arRight = (a1 * a2) / (a1 + a2)
            a0 / (a0 + arRight)
        }
        4 -> {
            val a2 = weighted[2].naturalAspect.toDouble()
            val a3 = weighted[3].naturalAspect.toDouble()
            if (weighted[0].input.seconds > weighted[2].input.seconds) {
                val ar23 = a2 + a3
                val arRight = (a1 * ar23) / (a1 + ar23)
                a0 / (a0 + arRight)
            } else {
                a0 / (a0 + a1)
            }
        }
        5 -> if (weighted[0].input.seconds > weighted[1].input.seconds) {
            (weighted[0].weight / (weighted[0].weight + weighted[1].weight)).coerceIn(0.545, 0.575)
        } else {
            a0 / (a0 + a1)
        }
        else -> {
            val a2 = weighted[2].naturalAspect.toDouble()
            val arRight = (a1 * a2) / (a1 + a2)
            a0 / (a0 + arRight)
        }
    }
}

/**
 * Builds a 0px-gap, 100%-width uncropped reading-time weighted core collage for `Week / Month / Year`:
 * - `N = 1`: single full-width exact-native-aspect cover.
 * - `N = 2`: side-by-side full-width pair with reading-time area hierarchy.
 * - `N = 3`: exact uncropped `H(#0, V(#1, #2))` hero spread (`0%` crop!).
 * - `N = 4`: exact uncropped `H(#0, V(#1, H(#2, #3)))` editorial spread (or `2 + 2` when equal).
 * - `N = 5`: full-width weighted pair `[#0, #1]` over uncropped 3-book row `[#2, #3, #4]`.
 * - `N >= 6`: exact uncropped `H(#0, V(#1, #2))` hero spread over non-decreasing full-width
 *   uncropped editorial rows (`3 -> 4 -> 5` books/row) with monotonic reading-time area guard.
 * Always returns an even integer `macroH` so half-brick infinite tiling is pixel-exact.
 */

internal fun UncroppedPosterCanvasLayout.buildUncroppedWeightedCore(
    weighted: List<WeightedEntry>,
    macroW: Int,
): Pair<List<UncroppedPosterTile>, Int> {
    val n = weighted.size
    val out = ArrayList<UncroppedPosterTile>(n)
    if (n == 0) return out to 48

    fun emitTile(e: WeightedEntry, x0: Int, y0: Int, x1: Int, y1: Int) {
        out.add(
            UncroppedPosterTile(
                id = e.input.id,
                sourceId = e.input.id,
                seconds = e.input.seconds,
                aspectRatio = e.naturalAspect,
                x = x0.toFloat(),
                y = y0.toFloat(),
                width = (x1 - x0).coerceAtLeast(1).toFloat(),
                height = (y1 - y0).coerceAtLeast(1).toFloat(),
                share = e.share,
                rank = e.rank,
                isEcho = false,
            ),
        )
    }

    fun emitWeightedPairBand(e0: WeightedEntry, e1: WeightedEntry, startY: Int): Pair<Int, Double> {
        val a0 = e0.naturalAspect.toDouble()
        val a1 = e1.naturalAspect.toDouble()
        val cutX: Int
        val h: Int
        if (e0.input.seconds > e1.input.seconds) {
            val share0 = (e0.weight / (e0.weight + e1.weight)).coerceIn(0.545, 0.575)
            cutX = (macroW * share0).roundToInt().coerceIn(16, macroW - 16)
            val w0 = cutX.toDouble()
            val w1 = (macroW - cutX).toDouble()
            val hGeo = sqrt((w0 / a0) * (w1 / a1))
            // Keep both tiles cleanly inside [0.58, 0.90] safe portrait band
            val hMin = max(w0 / 0.89, w1 / 0.89)
            val hMax = min(w0 / 0.58, w1 / 0.58)
            h = (if (hMin <= hMax) hGeo.coerceIn(hMin, hMax) else hGeo).roundToInt().coerceAtLeast(48)
        } else {
            cutX = (macroW * a0 / (a0 + a1)).roundToInt().coerceIn(16, macroW - 16)
            h = (cutX.toDouble() / a0).roundToInt().coerceAtLeast(48)
        }
        emitTile(e0, 0, startY, cutX, startY + h)
        emitTile(e1, cutX, startY, macroW, startY + h)
        val minArea = (macroW - cutX).toDouble() * h.toDouble()
        return (startY + h) to minArea
    }

    fun emitHeroTripleBand(
        e0: WeightedEntry,
        e1: WeightedEntry,
        e2: WeightedEntry,
        startY: Int,
        minRequiredTailArea: Double = 0.0,
    ): Pair<Int, Double> {
        val a0 = e0.naturalAspect.toDouble()
        val a1 = e1.naturalAspect.toDouble()
        val a2 = e2.naturalAspect.toDouble()
        val arRight = (a1 * a2) / (a1 + a2)
        var cutX = (macroW * a0 / (a0 + arRight)).roundToInt().coerceIn(24, macroW - 24)
        var bandH = (cutX.toDouble() / a0).roundToInt().coerceAtLeast(48)
        if (minRequiredTailArea > 0.0) {
            // If an aspect-skewed 3-book row right below would slightly exceed #2's area,
            // widen the right stack gently (capped within safe portrait bounds) so Area(#2) >= Area(#3).
            var tries = 0
            while (tries < 12) {
                val rw = (macroW - cutX).toDouble()
                val h1Nat = (rw / a1).roundToInt().coerceIn(16, bandH - 16)
                val h2Nat = bandH - h1Nat
                val tailArea = min(rw * h1Nat, rw * h2Nat)
                if (tailArea * 1.005 >= minRequiredTailArea) break
                val nextCutX = (cutX - max(4, (macroW * 0.012).roundToInt())).coerceAtLeast((macroW * 0.56).roundToInt())
                if (nextCutX == cutX) break
                cutX = nextCutX
                val nextRw = (macroW - cutX).toDouble()
                val hTarget = ((cutX.toDouble() / a0) * 0.55 + (nextRw / arRight) * 0.45)
                bandH = hTarget.coerceIn(cutX.toDouble() / 0.88, cutX.toDouble() / 0.59).roundToInt().coerceAtLeast(48)
                tries++
            }
        }
        val rightW = (macroW - cutX).toDouble()
        val h1Nat = (rightW / a1).roundToInt().coerceIn(16, bandH - 16)
        val cutY = if (e1.input.seconds > e2.input.seconds && h1Nat < (bandH - h1Nat)) {
            (bandH * 0.505).roundToInt().coerceIn(h1Nat, bandH - 16)
        } else {
            h1Nat
        }
        emitTile(e0, 0, startY, cutX, startY + bandH)
        emitTile(e1, cutX, startY, macroW, startY + cutY)
        emitTile(e2, cutX, startY + cutY, macroW, startY + bandH)
        val tailMinArea = min(rightW * cutY.toDouble(), rightW * (bandH - cutY).toDouble())
        return (startY + bandH) to tailMinArea
    }

    fun emitUncroppedEditorialRow(
        rowEntries: List<WeightedEntry>,
        startY: Int,
        prevBandMinArea: Double,
        prevBandLastSeconds: Int,
    ): Pair<Int, Double> {
        val c = rowEntries.size
        val aspects = DoubleArray(c) { rowEntries[it].naturalAspect.toDouble() }
        val sumA = aspects.sum().coerceAtLeast(0.2)
        val natRowH = macroW.toDouble() / sumA
        val rawW = DoubleArray(c) { natRowH * aspects[it] }

        // Exact Pool-Adjacent-Violators (PAV) block merging across strictly descending
        // reading-time pairs within this row so a narrower cover with MORE reading time
        // is guaranteed to have width >= any subsequent cover with LESS reading time.
        val blockStart = IntArray(c)
        val blockEnd = IntArray(c)
        val blockSum = DoubleArray(c)
        var blockCount = 0
        for (i in 0 until c) {
            blockStart[blockCount] = i
            blockEnd[blockCount] = i
            blockSum[blockCount] = rawW[i]
            blockCount++
            while (blockCount >= 2) {
                val bPrev = blockCount - 2
                val bCur = blockCount - 1
                val prevSec = rowEntries[blockEnd[bPrev]].input.seconds
                val curSec = rowEntries[blockStart[bCur]].input.seconds
                val prevAvg = blockSum[bPrev] / (blockEnd[bPrev] - blockStart[bPrev] + 1)
                val curAvg = blockSum[bCur] / (blockEnd[bCur] - blockStart[bCur] + 1)
                if (prevSec > curSec && prevAvg < curAvg) {
                    blockEnd[bPrev] = blockEnd[bCur]
                    blockSum[bPrev] += blockSum[bCur]
                    blockCount--
                } else {
                    break
                }
            }
        }
        for (b in 0 until blockCount) {
            val len = blockEnd[b] - blockStart[b] + 1
            val avg = blockSum[b] / len
            for (k in blockStart[b]..blockEnd[b]) {
                rawW[k] = avg
            }
        }
        val sumRawW = rawW.sum().coerceAtLeast(1.0)
        val scaleW = macroW.toDouble() / sumRawW
        for (i in 0 until c) rawW[i] *= scaleW

        var effRowH = natRowH
        if (prevBandMinArea > 0.0 && prevBandLastSeconds > rowEntries.first().input.seconds) {
            val maxAllowedH = (prevBandMinArea * 1.005) / rawW[0].coerceAtLeast(1.0)
            if (effRowH > maxAllowedH) {
                val safeMinH = (rawW.maxOrNull() ?: 1.0) / 0.94
                if (maxAllowedH >= safeMinH) {
                    effRowH = maxAllowedH
                } else {
                    // When a wide cover sits at the start of a later row after a narrow cover in the
                    // previous row, gently relax rawW toward equal widths so BOTH aspect ratio and
                    // strict reading-time area monotonicity hold simultaneously.
                    val avgW = macroW.toDouble() / c.toDouble()
                    val targetW0 = sqrt(prevBandMinArea * 1.005 * 0.92).coerceIn(avgW, rawW[0])
                    val blend = if (rawW[0] > avgW + 0.5) {
                        ((rawW[0] - targetW0) / (rawW[0] - avgW)).coerceIn(0.0, 1.0)
                    } else {
                        0.0
                    }
                    if (blend > 0.0) {
                        for (i in 0 until c) {
                            rawW[i] = rawW[i] * (1.0 - blend) + avgW * blend
                        }
                    }
                    val nextMaxH = (prevBandMinArea * 1.005) / rawW[0].coerceAtLeast(1.0)
                    val nextSafeMinH = (rawW.maxOrNull() ?: 1.0) / 0.98
                    effRowH = max(nextSafeMinH, nextMaxH)
                }
            }
        }
        val rowH = effRowH.roundToInt().coerceAtLeast(24)

        var curX = 0
        var accumW = 0.0
        var lastArea = Double.POSITIVE_INFINITY
        for (i in 0 until c) {
            accumW += rawW[i]
            val nextX = if (i == c - 1) {
                macroW
            } else {
                accumW.roundToInt().coerceIn(curX + 8, macroW - (c - 1 - i) * 8)
            }
            emitTile(rowEntries[i], curX, startY, nextX, startY + rowH)
            val area = (nextX - curX).toDouble() * rowH.toDouble()
            if (area < lastArea) lastArea = area
            curX = nextX
        }
        return (startY + rowH) to lastArea
    }

    fun planNonDecreasingRowCounts(remEntries: List<WeightedEntry>, minCols: Int): List<Int> {
        val rem = remEntries.size
        if (rem <= 0) return emptyList()
        val result = ArrayList<Int>()
        var idx = 0
        var curC = minCols.coerceIn(3, 5)
        val leadW = remEntries.first().weight.coerceAtLeast(1e-6)
        while (idx < rem) {
            val left = rem - idx
            // Step up column density smoothly as reading weight tapers down, without stranding a short last row
            if (curC == 3 && left >= 8) {
                val ratio = remEntries[idx].weight / leadW
                if (ratio < 0.72 || rem >= 14) curC = 4
            }
            if (curC == 4 && left >= 10) {
                val ratio = remEntries[idx].weight / leadW
                if (ratio < 0.52 || left >= 15) curC = 5
            }
            if (left <= curC) {
                result.add(left)
                break
            }
            if (left < curC * 2) {
                if (left <= 5) {
                    result.add(left)
                } else if (curC == 3 && left == 6) {
                    result.add(3); result.add(3)
                } else if (curC == 3 && left == 7) {
                    result.add(3); result.add(4)
                } else if (curC == 4 && left <= 7) {
                    result.add(left)
                } else if (curC == 5 && left <= 9) {
                    val a = left / 2
                    val b = left - a
                    if (a >= curC) {
                        result.add(a); result.add(b)
                    } else {
                        result.add(left)
                    }
                } else {
                    result.add(left)
                }
                break
            }
            result.add(curC)
            idx += curC
        }
        return result
    }

    var curY = 0
    when (n) {
        1 -> {
            val e0 = weighted[0]
            val h0 = ((macroW.toDouble() / e0.naturalAspect.toDouble()) / 2.0).roundToInt().coerceAtLeast(24) * 2
            emitTile(e0, 0, 0, macroW, h0)
            curY = h0
        }
        2 -> {
            curY = emitWeightedPairBand(weighted[0], weighted[1], 0).first
        }
        3 -> {
            curY = emitHeroTripleBand(weighted[0], weighted[1], weighted[2], 0).first
        }
        4 -> {
            if (weighted[0].input.seconds > weighted[2].input.seconds) {
                val e0 = weighted[0]
                val e1 = weighted[1]
                val e2 = weighted[2]
                val e3 = weighted[3]
                val a0 = e0.naturalAspect.toDouble()
                val a1 = e1.naturalAspect.toDouble()
                val a2 = e2.naturalAspect.toDouble()
                val a3 = e3.naturalAspect.toDouble()
                val ar23 = a2 + a3
                val arRight = (a1 * ar23) / (a1 + ar23)
                val cutX = (macroW * a0 / (a0 + arRight)).roundToInt().coerceIn(24, macroW - 24)
                val bandH = (cutX.toDouble() / a0).roundToInt().coerceAtLeast(48)
                val rightW = macroW - cutX
                val h1 = (rightW.toDouble() / a1).roundToInt().coerceIn(16, bandH - 16)
                val w2Nat = (rightW * a2 / ar23).roundToInt().coerceIn(12, rightW - 12)
                val cutX23 = if (e2.input.seconds > e3.input.seconds && w2Nat < (rightW - w2Nat)) {
                    (rightW * 0.505).roundToInt().coerceIn(w2Nat, rightW - 12)
                } else {
                    w2Nat
                }
                emitTile(e0, 0, 0, cutX, bandH)
                emitTile(e1, cutX, 0, macroW, h1)
                emitTile(e2, cutX, h1, cutX + cutX23, bandH)
                emitTile(e3, cutX + cutX23, h1, macroW, bandH)
                curY = bandH
            } else {
                val (y1, minA1) = emitWeightedPairBand(weighted[0], weighted[1], 0)
                curY = emitUncroppedEditorialRow(weighted.subList(2, 4), y1, minA1, weighted[1].input.seconds).first
            }
        }
        5 -> {
            val (y1, minA1) = emitWeightedPairBand(weighted[0], weighted[1], 0)
            curY = emitUncroppedEditorialRow(weighted.subList(2, 5), y1, minA1, weighted[1].input.seconds).first
        }
        else -> {
            val remEntries = weighted.subList(3, n)
            // Check whether a 3-book first row can sit smoothly beneath Hero #2 without exceeding its area
            val a0 = weighted[0].naturalAspect.toDouble()
            val a1 = weighted[1].naturalAspect.toDouble()
            val a2 = weighted[2].naturalAspect.toDouble()
            val arRight = (a1 * a2) / (a1 + a2)
            val estCutX = macroW * a0 / (a0 + arRight)
            val estRw = macroW - estCutX
            val estTailArea = min(estRw * (estRw / a1), estRw * (estRw / a2))

            val row3SumA = (0 until min(3, remEntries.size)).sumOf { remEntries[it].naturalAspect.toDouble() }
            val row3MaxA = (0 until min(3, remEntries.size)).maxOf { remEntries[it].naturalAspect.toDouble() }
            val row3MaxArea = (macroW / row3SumA) * (macroW / row3SumA) * row3MaxA

            val startMinC = if (remEntries.size >= 4 && remEntries.size != 6 && remEntries.size != 7 && row3MaxArea > estTailArea * 1.005) {
                4
            } else {
                3
            }
            val rowCounts = planNonDecreasingRowCounts(remEntries, minCols = startMinC)
            val firstRowCount = rowCounts.firstOrNull() ?: 3
            val firstRowSumA = (0 until firstRowCount).sumOf { remEntries[it].naturalAspect.toDouble() }
            val firstRowMaxA = (0 until firstRowCount).maxOf { remEntries[it].naturalAspect.toDouble() }
            val firstRowEstMaxArea = (macroW / firstRowSumA) * (macroW / firstRowSumA) * firstRowMaxA

            val (heroBottomY, heroTailArea) = emitHeroTripleBand(
                e0 = weighted[0],
                e1 = weighted[1],
                e2 = weighted[2],
                startY = 0,
                minRequiredTailArea = if (weighted[2].input.seconds > remEntries[0].input.seconds) firstRowEstMaxArea else 0.0,
            )
            curY = heroBottomY
            var prevMinArea = heroTailArea
            var prevLastSec = weighted[2].input.seconds
            var cursor = 0
            for (c in rowCounts) {
                val slice = remEntries.subList(cursor, (cursor + c).coerceAtMost(remEntries.size))
                val (nextY, rowMinArea) = emitUncroppedEditorialRow(
                    rowEntries = slice,
                    startY = curY,
                    prevBandMinArea = prevMinArea,
                    prevBandLastSeconds = prevLastSec,
                )
                curY = nextY
                prevMinArea = rowMinArea
                prevLastSec = slice.last().input.seconds
                cursor += slice.size
            }
        }
    }

    // Enforce even integer `macroH` by expanding the top hero band (+1px) and shifting lower
    // rows down (+1px), keeping half-brick stagger pixel-exact without growing the smallest row.
    val finalH = if ((curY and 1) != 0) {
        val targetH = curY + 1
        for (i in out.indices) {
            val t = out[i]
            if (t.y <= 0.5f) {
                out[i] = t.copy(height = t.height + 1f)
            } else {
                out[i] = t.copy(y = t.y + 1f)
            }
        }
        targetH
    } else {
        curY.coerceAtLeast(48)
    }
    return out to finalH
}

internal data class CenterFocusCoreResult(
    val coloredTiles: List<UncroppedPosterTile>,
    val notchEchoTiles: List<UncroppedPosterTile>,
    val macroW: Int,
    val macroH: Int,
)

/**
 * Center-Focused Portrait Screen-Width Cluster (`StatsPosterLayoutMode.centerFocus`):
 * Locks cluster width strictly to the phone screen width (`targetMacroW`, even integer) so Hero #0
 * and top runners-up remain large and legible instead of being squeezed into a cramped 1:1 square
 * by endless micro side-columns. Expands organically UPWARD and DOWNWARD from the center Hero spread
 * to utilize vertical phone screen real estate, and allows outer tail rows (e.g. 1..5 small-read
 * books) to terminate as natural uneven/stepped edges with B&W manga echo tiles seamlessly filling
 * the open notches (0px gaps, 0 overlaps, 100% uncropped portrait aspect ratios).
 */
internal fun UncroppedPosterCanvasLayout.buildCenterFocusedCore(
    weighted: List<WeightedEntry>,
    targetMacroW: Int,
    maxRowCols: Int = 6,
): CenterFocusCoreResult {
    val n = weighted.size
    val macroW = ((targetMacroW.coerceAtLeast(240) + 1) / 2) * 2
    if (n <= 2) {
        val (tiles, h) = buildUncroppedWeightedCore(weighted, macroW)
        return CenterFocusCoreResult(
            coloredTiles = tiles,
            notchEchoTiles = emptyList(),
            macroW = macroW,
            macroH = h,
        )
    }

    val placed = ArrayList<UncroppedPosterTile>(n)
    val notchEchoes = ArrayList<UncroppedPosterTile>(8)
    var notchCounter = 0

    fun emitTile(e: WeightedEntry, x0: Int, y0: Int, x1: Int, y1: Int) {
        placed.add(
            UncroppedPosterTile(
                id = e.input.id,
                sourceId = e.input.id,
                seconds = e.input.seconds,
                aspectRatio = e.naturalAspect,
                x = x0.toFloat(),
                y = y0.toFloat(),
                width = (x1 - x0).coerceAtLeast(1).toFloat(),
                height = (y1 - y0).coerceAtLeast(1).toFloat(),
                share = e.share,
                rank = e.rank,
                isEcho = false,
            ),
        )
    }

    fun emitNotchEchoStrip(x0: Int, y0: Int, x1: Int, y1: Int) {
        val spanW = x1 - x0
        val spanH = y1 - y0
        if (spanW < 4 || spanH < 4) return
        val count = ((spanW.toDouble() / (spanH.toDouble() * 0.82)).roundToInt()).coerceIn(1, 4)
        var curX = x0
        for (i in 0 until count) {
            val nextX = if (i == count - 1) {
                x1
            } else {
                val frac = (i + 1).toDouble() / count.toDouble()
                (x0 + (spanW * frac).roundToInt()).coerceIn(curX + 16, x1 - (count - 1 - i) * 16)
            }
            val w = (nextX - curX).coerceAtLeast(1)
            notchEchoes.add(
                UncroppedPosterTile(
                    id = "core_notch_pat_${notchCounter++}",
                    sourceId = "",
                    seconds = 0,
                    aspectRatio = (w.toFloat() / spanH.toFloat()).coerceIn(0.45f, 1.8f),
                    x = curX.toFloat(),
                    y = y0.toFloat(),
                    width = w.toFloat(),
                    height = spanH.toFloat(),
                    share = 0f,
                    rank = -1,
                    isEcho = true,
                ),
            )
            curX = nextX
        }
    }

    val hero = weighted[0]
    val second = weighted[1]
    val heroSec = hero.input.seconds.coerceAtLeast(1).toDouble()
    val secRatio1 = second.input.seconds.coerceAtLeast(0).toDouble() / heroSec

    val heroW: Int
    val hCore: Int
    var cursor: Int

    // Center Core Band spanning exact screen width [0, macroW], y in [0, hCore]:
    if (secRatio1 >= 0.42) {
        // Close runner-up (e.g. 42m vs 51m or 30m vs 51m): bold 2-up magazine center spread!
        val r1 = (0.06 + 0.94 * secRatio1.pow(0.82)).coerceIn(0.45, 0.94)
        val heroShare = (1.0 / (1.0 + r1)).coerceIn(0.515, 0.615)
        heroW = (macroW * heroShare).roundToInt().coerceIn(48, macroW - 48)
        val w1 = macroW - heroW
        val a0 = hero.naturalAspect.toDouble()
        val a1 = second.naturalAspect.toDouble()
        val hGeo = sqrt((heroW.toDouble() / a0) * (w1.toDouble() / a1))
        val hMin = max(heroW.toDouble() / 0.96, w1.toDouble() / 0.96)
        val hMax = min(heroW.toDouble() / 0.55, w1.toDouble() / 0.55)
        hCore = (if (hMin <= hMax) hGeo.coerceIn(hMin, hMax) else hGeo).roundToInt().coerceAtLeast(64)
        emitTile(second, 0, 0, w1, hCore)
        emitTile(hero, w1, 0, macroW, hCore)
        cursor = 2
    } else if (n >= 5 && secRatio1 < 0.34) {
        // Dominant Hero + 4 smaller runners-up: symmetric 3-column center spread with Hero dead center!
        val a0 = hero.naturalAspect.toDouble()
        heroW = (macroW * 0.50).roundToInt().coerceIn(64, macroW - 96)
        hCore = (heroW.toDouble() / a0).roundToInt().coerceAtLeast(64)
        val leftW = (macroW - heroW) / 2
        val rightX = leftW + heroW
        val e1 = weighted[1]
        val e2 = weighted[2]
        val e3 = weighted[3]
        val e4 = weighted[4]
        val leftSplitFrac = (sqrt(e1.weight) / (sqrt(e1.weight) + sqrt(e3.weight))).coerceIn(0.46, 0.56)
        val leftMidY = (hCore * leftSplitFrac).roundToInt().coerceIn(24, hCore - 24)
        val rightSplitFrac = (sqrt(e2.weight) / (sqrt(e2.weight) + sqrt(e4.weight))).coerceIn(0.46, 0.56)
        val rightMidY = (hCore * rightSplitFrac).roundToInt().coerceIn(24, hCore - 24)
        emitTile(e1, 0, 0, leftW, leftMidY)
        emitTile(e3, 0, leftMidY, leftW, hCore)
        emitTile(hero, leftW, 0, rightX, hCore)
        emitTile(e2, rightX, 0, macroW, rightMidY)
        emitTile(e4, rightX, rightMidY, macroW, hCore)
        cursor = 5
    } else {
        // Dominant Hero + 2 runners-up stacked vertically beside it (clean portrait on all 3!)
        val a0 = hero.naturalAspect.toDouble()
        val idealHeroShare = (1.0 / (1.0 + 0.40 / a0)).coerceIn(0.58, 0.66)
        heroW = (macroW * idealHeroShare).roundToInt().coerceIn(64, macroW - 48)
        hCore = (heroW.toDouble() / a0).roundToInt().coerceAtLeast(64)
        val e1 = weighted[1]
        val e2 = weighted[2]
        val splitFrac = (sqrt(e1.weight) / (sqrt(e1.weight) + sqrt(e2.weight))).coerceIn(0.47, 0.57)
        val midY = (hCore * splitFrac).roundToInt().coerceIn(24, hCore - 24)
        emitTile(hero, 0, 0, heroW, hCore)
        emitTile(e1, heroW, 0, macroW, midY)
        emitTile(e2, heroW, midY, macroW, hCore)
        cursor = 3
    }

    val heroArea = heroW.toDouble() * hCore.toDouble()
    var minY = 0
    var maxY = hCore

    fun targetAreaFor(entry: WeightedEntry): Double {
        val sec = entry.input.seconds.coerceAtLeast(0).toDouble()
        if (sec <= 0.0) return heroArea * 0.075
        val ratio = (sec / heroSec).coerceIn(0.0, 1.0)
        val scaled = 0.055 + 0.945 * ratio.pow(0.82)
        val cap = if (entry.input.seconds < hero.input.seconds) 0.92 else 0.96
        return heroArea * scaled.coerceIn(0.075, cap)
    }

    val safeMaxCols = maxRowCols.coerceIn(4, 8)
    var prevRowMaxArea = heroArea * 0.88
    var prevRowH = hCore

    fun emitFullRow(
        entries: List<WeightedEntry>,
        isTop: Boolean,
        areaCap: Double,
    ): Pair<Double, Int> {
        val c = entries.size
        val targetAreas = DoubleArray(c) { targetAreaFor(entries[it]) }
        val baseAspects = DoubleArray(c) { entries[it].naturalAspect.toDouble() }
        val maxTA = targetAreas.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        val effAspects = DoubleArray(c) { i ->
            val rel = sqrt((targetAreas[i] / maxTA).coerceIn(0.36, 1.0)).coerceIn(0.76, 1.0)
            (baseAspects[i] * rel).coerceIn(0.52, 1.02)
        }
        val sumA = effAspects.sum().coerceAtLeast(0.2)
        val naturalH = (macroW.toDouble() / sumA).roundToInt().coerceAtLeast(36)
        val maxEffA = effAspects.maxOrNull()?.coerceAtLeast(0.2) ?: 0.72
        val maxTileW = (macroW.toDouble() * (maxEffA / sumA)).coerceAtLeast(16.0)
        val cappedH = if (areaCap.isFinite()) {
            (areaCap / maxTileW).toInt().coerceAtLeast(36)
        } else {
            naturalH
        }
        val maxHeroSafeH = ((heroArea * 0.88) / maxTileW).toInt().coerceAtLeast(36)
        val minAspectSafeH = min((maxTileW / 1.02).roundToInt(), maxHeroSafeH).coerceAtLeast(36)
        val rowH = min(naturalH, max(cappedH, minAspectSafeH))
        val y = if (isTop) minY - rowH else maxY
        var curX = 0
        var areaSum = 0.0
        for (i in 0 until c) {
            val nextX = if (i == c - 1) {
                macroW
            } else {
                val rawW = (macroW.toDouble() * (effAspects[i] / sumA)).roundToInt().coerceAtLeast(16)
                (curX + rawW).coerceAtMost(macroW - (c - 1 - i) * 16)
            }
            emitTile(entries[i], curX, y, nextX, y + rowH)
            areaSum += (nextX - curX).toDouble() * rowH.toDouble()
            curX = nextX
        }
        if (isTop) minY -= rowH else maxY += rowH
        return (areaSum / c.coerceAtLeast(1)) to rowH
    }

    fun tryEmitSteppedPartialRow(
        entries: List<WeightedEntry>,
        isTop: Boolean,
        areaCap: Double,
    ): Boolean {
        val c = entries.size
        if (c <= 0 || c > safeMaxCols) return false
        val minCellW = (macroW.toDouble() / (safeMaxCols.toDouble() + 0.35)).coerceAtLeast(44.0)
        val baseAspects = DoubleArray(c) { entries[it].naturalAspect.toDouble() }
        val desiredWidths = DoubleArray(c) { i ->
            val minAreaForLegibility = (minCellW * minCellW) / baseAspects[i]
            val targetA = targetAreaFor(entries[i])
            val desiredA = min(
                min(areaCap, heroArea * 0.66),
                max(targetA, minAreaForLegibility),
            )
            sqrt(desiredA * baseAspects[i]).coerceAtLeast(minCellW * 0.88)
        }
        val sumDesiredW = desiredWidths.sum()
        // If these remaining books already naturally span >= 84% of screen width, a full flush row is cleaner.
        if (sumDesiredW >= macroW * 0.84) return false

        val sumA = baseAspects.sum().coerceAtLeast(0.2)
        val naturalH = (sumDesiredW / sumA).roundToInt().coerceAtLeast(44)
        val minLegibleH = (minCellW / 0.92).roundToInt().coerceAtLeast(44)
        val maxAllowedH = min(
            prevRowH,
            sqrt((min(areaCap, heroArea * 0.66)) / (baseAspects.maxOrNull() ?: 0.72)).roundToInt(),
        ).coerceAtLeast(minLegibleH)
        val rowH = naturalH.coerceIn(minLegibleH, maxAllowedH)

        val tileWidths = IntArray(c) { i ->
            (rowH.toDouble() * baseAspects[i]).roundToInt().coerceAtLeast(36)
        }
        val coloredSpanW = tileWidths.sum()
        // Require at least 72px for the B&W echo filler notch so we never emit a hairline sliver
        if (coloredSpanW > macroW - 72) return false

        val y = if (isTop) minY - rowH else maxY
        // Alternate flush-right on top and flush-left on bottom for an organic asymmetric silhouette
        val flushRight = isTop
        val startX = if (flushRight) macroW - coloredSpanW else 0
        var curX = startX
        for (i in 0 until c) {
            val nextX = curX + tileWidths[i]
            emitTile(entries[i], curX, y, nextX, y + rowH)
            curX = nextX
        }
        if (flushRight) {
            emitNotchEchoStrip(0, y, startX, y + rowH)
        } else {
            emitNotchEchoStrip(startX + coloredSpanW, y, macroW, y + rowH)
        }
        if (isTop) minY -= rowH else maxY += rowH
        return true
    }

    while (cursor < n) {
        val left = n - cursor
        val heroDistTop = -minY
        val heroDistBottom = maxY - hCore
        val isTop = heroDistTop <= heroDistBottom
        val leadEntry = weighted[cursor]
        val leadTarget = targetAreaFor(leadEntry)
        val strictHeroCeiling = if (leadEntry.input.seconds < hero.input.seconds) heroArea * 0.88 else heroArea * 0.94
        val rowAreaCap = min(strictHeroCeiling, min(prevRowMaxArea * 1.06, leadTarget * 1.28))

        // On the final outer edge, let remaining small-read books sit at their natural portrait size
        // (stepped uneven edge + B&W manga echo filling the open side) instead of stretching or squashing!
        if (left <= safeMaxCols && tryEmitSteppedPartialRow(weighted.subList(cursor, n), isTop, rowAreaCap)) {
            cursor = n
            break
        }

        val minK = if (left == 1) 1 else 2
        val maxK = min(left, safeMaxCols)
        var bestK = maxK
        var bestScore = Double.POSITIVE_INFINITY

        for (k in minK..maxK) {
            val slice = weighted.subList(cursor, cursor + k)
            val targetAreas = DoubleArray(k) { targetAreaFor(slice[it]) }
            val maxTA = targetAreas.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
            val effA = DoubleArray(k) { i ->
                val base = slice[i].naturalAspect.toDouble()
                val rel = sqrt((targetAreas[i] / maxTA).coerceIn(0.36, 1.0)).coerceIn(0.76, 1.0)
                (base * rel).coerceIn(0.52, 1.02)
            }
            val sumA = effA.sum().coerceAtLeast(0.2)
            val natH = macroW.toDouble() / sumA
            val maxW = macroW.toDouble() * ((effA.maxOrNull() ?: 0.72) / sumA)
            val capH = rowAreaCap / maxW.coerceAtLeast(16.0)
            val maxHeroSafeH = ((heroArea * 0.88) / maxW.coerceAtLeast(16.0)).coerceAtLeast(36.0)
            val minSafeH = min(maxW / 1.02, maxHeroSafeH).coerceAtLeast(36.0)
            val rowH = min(natH, max(capH, minSafeH)).coerceAtLeast(36.0)

            var areaErr = 0.0
            var aspectPen = 0.0
            for (i in 0 until k) {
                val w = macroW.toDouble() * (effA[i] / sumA)
                val area = w * rowH
                val ratioErr = ln((area / targetAreas[i].coerceAtLeast(1.0)).coerceIn(0.05, 20.0))
                areaErr += ratioErr * ratioErr
                val actualA = w / rowH
                val aErr = ln((actualA / slice[i].naturalAspect.toDouble()).coerceIn(0.2, 5.0))
                aspectPen += aErr * aErr
                if (actualA < 0.50 || actualA > 1.04) aspectPen += 3.0
                if (area > heroArea * 0.90) areaErr += 8.0
            }
            // Gently discourage leaving a single lonely 1-book tail when 2..4 stepped tail or full row is cleaner
            val remAfter = left - k
            val lonelyPenalty = if (remAfter == 1 && left >= 5) 0.55 else 0.0
            val score = (areaErr / k) + (aspectPen / k) * 1.15 + lonelyPenalty
            if (score < bestScore) {
                bestScore = score
                bestK = k
            }
        }

        val slice = weighted.subList(cursor, cursor + bestK)
        val (emittedAvg, emittedH) = emitFullRow(slice, isTop = isTop, areaCap = rowAreaCap)
        cursor += bestK
        prevRowMaxArea = min(prevRowMaxArea, max(emittedAvg * 1.04, leadTarget))
        prevRowH = min(prevRowH, emittedH).coerceAtLeast(64)
    }

    // Shift all tiles so the cluster origin sits at (0, 0)
    val rawH = (maxY - minY).coerceAtLeast(48)
    val shiftY = -minY.toFloat()
    for (i in placed.indices) {
        val t = placed[i]
        placed[i] = t.copy(y = t.y + shiftY)
    }
    for (i in notchEchoes.indices) {
        val t = notchEchoes[i]
        notchEchoes[i] = t.copy(y = t.y + shiftY)
    }

    // Enforce even integer `macroH` for pixel-exact half-brick infinite tiling
    val finalH = if ((rawH and 1) != 0) {
        for (i in placed.indices) {
            val t = placed[i]
            if (t.y + t.height >= rawH - 0.5f) {
                placed[i] = t.copy(height = t.height + 1f)
            }
        }
        for (i in notchEchoes.indices) {
            val t = notchEchoes[i]
            if (t.y + t.height >= rawH - 0.5f) {
                notchEchoes[i] = t.copy(height = t.height + 1f)
            }
        }
        rawH + 1
    } else {
        rawH
    }

    return CenterFocusCoreResult(
        coloredTiles = placed,
        notchEchoTiles = notchEchoes,
        macroW = macroW,
        macroH = finalH,
    )
}

/**
 * Center-Focused `All` mode full-viewport mosaic: places Hero #0 in the geometric center
 * of `(0, 0, vwInt, vhInt)` and partitions remaining books across the 4 surrounding bands
 * (top, bottom, left, right) with 0px gaps and 0 overlaps.
 */

internal fun UncroppedPosterCanvasLayout.partitionCenterFocusedAllWall(
    entries: List<WeightedEntry>,
    vwInt: Int,
    vhInt: Int,
    out: MutableList<UncroppedPosterTile>,
) {
    val hero = entries[0]
    val heroW = (vwInt * 0.48).roundToInt().coerceIn(48, vwInt - 48)
    val heroH = (heroW.toDouble() / hero.naturalAspect.toDouble())
        .roundToInt()
        .coerceIn((vhInt * 0.28).roundToInt(), (vhInt * 0.52).roundToInt())
    val hx0 = (vwInt - heroW) / 2
    val hx1 = hx0 + heroW
    val hy0 = (vhInt - heroH) / 2
    val hy1 = hy0 + heroH

    out.add(
        UncroppedPosterTile(
            id = hero.input.id,
            sourceId = hero.input.id,
            seconds = hero.input.seconds,
            aspectRatio = hero.naturalAspect,
            x = hx0.toFloat(),
            y = hy0.toFloat(),
            width = heroW.toFloat(),
            height = heroH.toFloat(),
            share = hero.share,
            rank = hero.rank,
            isEcho = false,
        ),
    )

    val rem = entries.subList(1, entries.size)
    val topArea = vwInt.toDouble() * hy0.toDouble()
    val bottomArea = vwInt.toDouble() * (vhInt - hy1).toDouble()
    val leftArea = hx0.toDouble() * heroH.toDouble()
    val rightArea = (vwInt - hx1).toDouble() * heroH.toDouble()
    val totalRemArea = (topArea + bottomArea + leftArea + rightArea).coerceAtLeast(1.0)

    val leftList = ArrayList<WeightedEntry>()
    val rightList = ArrayList<WeightedEntry>()
    val topList = ArrayList<WeightedEntry>()
    val bottomList = ArrayList<WeightedEntry>()

    // Reserve at least 1 entry per side band so zero region is ever empty
    val targetLeft = ((rem.size * (leftArea / totalRemArea)).roundToInt()).coerceIn(1, (rem.size - 3).coerceAtLeast(1))
    val targetRight = ((rem.size * (rightArea / totalRemArea)).roundToInt()).coerceIn(1, (rem.size - targetLeft - 2).coerceAtLeast(1))
    val remainingTopBottom = (rem.size - targetLeft - targetRight).coerceAtLeast(2)
    val targetTop = (remainingTopBottom / 2).coerceAtLeast(1)

    var cursor = 0
    // Distribute top-ranked remaining books into top/left/right/bottom proportionally
    while (cursor < rem.size) {
        if (topList.size < targetTop && cursor < rem.size) topList.add(rem[cursor++])
        if (leftList.size < targetLeft && cursor < rem.size) leftList.add(rem[cursor++])
        if (rightList.size < targetRight && cursor < rem.size) rightList.add(rem[cursor++])
        if (cursor < rem.size) bottomList.add(rem[cursor++])
    }

    fun emitRegion(regionEntries: List<WeightedEntry>, x0: Int, y0: Int, x1: Int, y1: Int) {
        if (regionEntries.isEmpty() || x1 <= x0 || y1 <= y0) return
        val pref = DoubleArray(regionEntries.size + 1)
        for (i in regionEntries.indices) pref[i + 1] = pref[i] + regionEntries[i].weight
        partitionWeightedRect(
            entries = regionEntries,
            prefixWeights = pref,
            start = 0,
            end = regionEntries.lastIndex,
            x0 = x0,
            y0 = y0,
            x1 = x1,
            y1 = y1,
            out = out,
        )
    }

    emitRegion(topList, 0, 0, vwInt, hy0)
    emitRegion(leftList, 0, hy0, hx0, hy1)
    emitRegion(rightList, hx1, hy0, vwInt, hy1)
    emitRegion(bottomList, 0, hy1, vwInt, vhInt)
}

/**
 * Generates a varied-aspect Japanese manga-page panel grid covering `[0..macroW] × [0..macroH]`
 * with 0px gaps & 0 overlaps for surrounding ambient echo cells (`(tx, ty) != (0, 0)`):
 * deliberately mixes tall vertical strips (~0.48), classic portraits (~0.70), squares (~0.95),
 * and dramatic wide horizontal manga frames (~1.35–1.60) so surrounding covers break free from
 * uniform carbon-copy repetition.
 */

internal fun UncroppedPosterCanvasLayout.buildMangaEchoPatternTiles(
    macroW: Int,
    macroH: Int,
    poolIds: List<String>,
): List<UncroppedPosterTile> {
    if (macroW < 32 || macroH < 32 || poolIds.isEmpty()) return emptyList()
    val aspect = macroH.toDouble() / macroW.toDouble()
    val tierCount = when {
        aspect >= 2.2 -> 5
        aspect >= 1.45 -> 4
        aspect >= 0.85 -> 3
        else -> 2
    }
    val rawTierWeights = when (tierCount) {
        2 -> doubleArrayOf(0.56, 0.44)
        3 -> doubleArrayOf(0.30, 0.42, 0.28)
        4 -> doubleArrayOf(0.22, 0.31, 0.26, 0.21)
        else -> doubleArrayOf(0.18, 0.24, 0.21, 0.20, 0.17)
    }
    val out = ArrayList<UncroppedPosterTile>(tierCount * 3)
    var curY = 0
    var accumWeight = 0.0
    var panelIdx = 0

    fun addPanel(x0: Int, y0: Int, x1: Int, y1: Int) {
        val w = (x1 - x0).coerceAtLeast(1)
        val h = (y1 - y0).coerceAtLeast(1)
        val srcId = poolIds[panelIdx % poolIds.size]
        out.add(
            UncroppedPosterTile(
                id = "echo_pat_$panelIdx",
                sourceId = srcId,
                seconds = 0,
                aspectRatio = (w.toFloat() / h.toFloat()).coerceIn(0.42f, 1.85f),
                x = x0.toFloat(),
                y = y0.toFloat(),
                width = w.toFloat(),
                height = h.toFloat(),
                share = 0f,
                rank = panelIdx,
                isEcho = true,
            ),
        )
        panelIdx++
    }

    for (t in 0 until tierCount) {
        accumWeight += rawTierWeights[t]
        val nextY = if (t == tierCount - 1) {
            macroH
        } else {
            (macroH * accumWeight).roundToInt().coerceIn(curY + 24, macroH - (tierCount - 1 - t) * 24)
        }
        val tierH = nextY - curY
        // Cycle through 4 expressive manga-page panel archetypes (varied aspect ratios!)
        when (t % 4) {
            0 -> {
                // Wide cinematic frame + tall narrow reaction strip (`~1.45` + `~0.55`)
                val cutX = (macroW * 0.63).roundToInt().coerceIn(24, macroW - 24)
                addPanel(0, curY, cutX, nextY)
                addPanel(cutX, curY, macroW, nextY)
            }
            1 -> {
                // Tall dramatic character portrait on left + two wide stacked manga strips on right
                val cutX = (macroW * 0.43).roundToInt().coerceIn(24, macroW - 24)
                val midY = (curY + tierH * 0.54).roundToInt().coerceIn(curY + 16, nextY - 16)
                addPanel(0, curY, cutX, nextY)
                addPanel(cutX, curY, macroW, midY)
                addPanel(cutX, midY, macroW, nextY)
            }
            2 -> {
                // Asymmetric 3-panel manga strip: slim vertical + square centerpiece + portrait
                val cut1 = (macroW * 0.27).roundToInt().coerceIn(16, macroW - 32)
                val cut2 = (macroW * 0.67).roundToInt().coerceIn(cut1 + 16, macroW - 16)
                addPanel(0, curY, cut1, nextY)
                addPanel(cut1, curY, cut2, nextY)
                addPanel(cut2, curY, macroW, nextY)
            }
            else -> {
                // Two stacked narrow strips on left + bold wide feature panel on right
                val cutX = (macroW * 0.46).roundToInt().coerceIn(24, macroW - 24)
                val midY = (curY + tierH * 0.46).roundToInt().coerceIn(curY + 16, nextY - 16)
                addPanel(0, curY, cutX, midY)
                addPanel(0, midY, cutX, nextY)
                addPanel(cutX, curY, macroW, nextY)
            }
        }
        curY = nextY
    }
    return out
}

/**
 * Computes which integer macro-tile cells `(tx, ty)` intersect the viewport + overscan margin
 * for ANY live `(panX, panY) ∈ (-∞, +∞) × (-∞, +∞)`.
 */

internal fun UncroppedPosterCanvasLayout.partitionWeightedRect(
    entries: List<WeightedEntry>,
    prefixWeights: DoubleArray,
    start: Int,
    end: Int,
    x0: Int,
    y0: Int,
    x1: Int,
    y1: Int,
    out: MutableList<UncroppedPosterTile>,
) {
    if (start > end) return
    if (start == end) {
        val e = entries[start]
        val w = (x1 - x0).coerceAtLeast(1)
        val h = (y1 - y0).coerceAtLeast(1)
        out.add(
            UncroppedPosterTile(
                id = e.input.id,
                sourceId = e.input.id,
                seconds = e.input.seconds,
                aspectRatio = e.naturalAspect,
                x = x0.toFloat(),
                y = y0.toFloat(),
                width = w.toFloat(),
                height = h.toFloat(),
                share = e.share,
                rank = e.rank,
                isEcho = false,
            ),
        )
        return
    }

    val wPx = (x1 - x0).coerceAtLeast(1).toDouble()
    val hPx = (y1 - y0).coerceAtLeast(1).toDouble()
    val totalW = (prefixWeights[end + 1] - prefixWeights[start]).coerceAtLeast(1e-6)
    val count = end - start + 1

    // Fast-path Optimal Portrait Grid for uniform/near-uniform sub-blocks (e.g. 8/15/25 unread sibling volumes!):
    // Eliminates greedy skinny vertical strips completely by choosing exact integer rows × cols closest to 0.70!
    if (count >= 4) {
        val maxW = entries[start].weight
        val minW = entries[end].weight.coerceAtLeast(1e-6)
        if (maxW / minW <= 1.28) {
            partitionUniformPortraitGrid(entries, start, end, x0, y0, x1, y1, out)
            return
        }
    }

    var bestSplit = start
    var bestVertical = wPx >= hPx
    var bestCost = Double.POSITIVE_INFINITY

    // Deep lookahead catches skewed weight distributions (e.g. 1 hero + 25 small volumes) cleanly
    val lookaheadDepth = when {
        count <= 10 -> 4
        count <= 18 -> 3
        else -> 2
    }

    for (split in start until end) {
        val leftW = prefixWeights[split + 1] - prefixWeights[start]
        val frac = (leftW / totalW).coerceIn(0.05, 0.95)

        // Candidate 1: Vertical cut (side-by-side: A on Left, B on Right)
        val vW1 = wPx * frac
        val vW2 = wPx - vW1
        val vCost = combineChildCost(
            costA = estimateSubtreeCost(entries, prefixWeights, start, split, vW1, hPx, lookaheadDepth - 1),
            costB = estimateSubtreeCost(entries, prefixWeights, split + 1, end, vW2, hPx, lookaheadDepth - 1),
        )
        if (vCost < bestCost) {
            bestCost = vCost
            bestSplit = split
            bestVertical = true
        }

        // Candidate 2: Horizontal cut (stacked: A on Top, B on Bottom)
        val hH1 = hPx * frac
        val hH2 = hPx - hH1
        val hCost = combineChildCost(
            costA = estimateSubtreeCost(entries, prefixWeights, start, split, wPx, hH1, lookaheadDepth - 1),
            costB = estimateSubtreeCost(entries, prefixWeights, split + 1, end, wPx, hH2, lookaheadDepth - 1),
        )
        if (hCost < bestCost) {
            bestCost = hCost
            bestSplit = split
            bestVertical = false
        }
    }

    val leftWeight = prefixWeights[bestSplit + 1] - prefixWeights[start]
    val frac = (leftWeight / totalW).coerceIn(0.02, 0.98)

    if (bestVertical) {
        val cutX = (x0 + ((x1 - x0) * frac).roundToInt()).coerceIn(x0 + 1, (x1 - 1).coerceAtLeast(x0 + 1))
        partitionWeightedRect(entries, prefixWeights, start, bestSplit, x0, y0, cutX, y1, out)
        partitionWeightedRect(entries, prefixWeights, bestSplit + 1, end, cutX, y0, x1, y1, out)
    } else {
        val cutY = (y0 + ((y1 - y0) * frac).roundToInt()).coerceIn(y0 + 1, (y1 - 1).coerceAtLeast(y0 + 1))
        partitionWeightedRect(entries, prefixWeights, start, bestSplit, x0, y0, x1, cutY, out)
        partitionWeightedRect(entries, prefixWeights, bestSplit + 1, end, x0, cutY, x1, y1, out)
    }
}

internal fun UncroppedPosterCanvasLayout.combineChildCost(costA: Double, costB: Double): Double =
    max(costA, costB) * 0.72 + (costA + costB) * 0.14

internal fun UncroppedPosterCanvasLayout.estimateSubtreeCost(
    entries: List<WeightedEntry>,
    prefixWeights: DoubleArray,
    start: Int,
    end: Int,
    w: Double,
    h: Double,
    depth: Int,
): Double {
    val safeW = w.coerceAtLeast(1.0)
    val safeH = h.coerceAtLeast(1.0)
    val ar = safeW / safeH

    if (start == end) {
        val e = entries[start]
        return leafAspectCost(ar, e.naturalAspect.toDouble(), e.rank)
    }

    val count = end - start + 1
    if (count >= 4) {
        val maxW = entries[start].weight
        val minW = entries[end].weight.coerceAtLeast(1e-6)
        if (maxW / minW <= 1.28) {
            return evaluateUniformPortraitGridCost(count, ar, entries[end].rank)
        }
    }
    if (depth <= 0 || count > 14) {
        // Heuristic balanced-gallery packability cost: accounts for both grid packability AND
        // whether the heaviest lead item in `[start..end]` can fit cleanly inside the safe portrait band.
        val totalSubW = (prefixWeights[end + 1] - prefixWeights[start]).coerceAtLeast(1e-6)
        val leadFrac = (entries[start].weight / totalSubW).coerceIn(0.05, 0.95)
        val leadBestCost = min(
            leafAspectCost(ar * leadFrac, entries[start].naturalAspect.toDouble(), entries[start].rank),
            leafAspectCost(ar / leadFrac, entries[start].naturalAspect.toDouble(), entries[start].rank),
        )
        val gridCost = evaluateUniformPortraitGridCost(count, ar, entries[end].rank)
        return max(gridCost, leadBestCost * 0.85)
    }

    val totalW = (prefixWeights[end + 1] - prefixWeights[start]).coerceAtLeast(1e-6)
    var best = Double.POSITIVE_INFINITY
    // Sample evenly when count > 6 to stay O(1) fast during lookahead
    val step = if (count <= 6) 1 else max(1, count / 4)
    var split = start
    while (split < end) {
        val leftW = prefixWeights[split + 1] - prefixWeights[start]
        val frac = (leftW / totalW).coerceIn(0.05, 0.95)

        val vCost = combineChildCost(
            estimateSubtreeCost(entries, prefixWeights, start, split, safeW * frac, safeH, depth - 1),
            estimateSubtreeCost(entries, prefixWeights, split + 1, end, safeW * (1.0 - frac), safeH, depth - 1),
        )
        if (vCost < best) best = vCost

        val hCost = combineChildCost(
            estimateSubtreeCost(entries, prefixWeights, start, split, safeW, safeH * frac, depth - 1),
            estimateSubtreeCost(entries, prefixWeights, split + 1, end, safeW, safeH * (1.0 - frac), depth - 1),
        )
        if (hCost < best) best = hCost

        split += step
    }
    return best
}

/**
 * Evaluates the exact worst/average portrait aspect cost of packing `count` uniform items
 * into `rows` horizontal rows (each row split into `cols` or `cols + 1` equal tiles, proportional
 * row heights so EVERY tile has identical area & near-ideal ~0.70 book cover proportions!).
 */

internal fun UncroppedPosterCanvasLayout.evaluateUniformPortraitGridCost(count: Int, rectAr: Double, rank: Int): Double {
    var bestCost = Double.POSITIVE_INFINITY
    val maxRows = min(count, 12)
    for (rows in 1..maxRows) {
        val baseCols = count / rows
        val extraRows = count % rows
        if (baseCols <= 0) continue
        // Each row's height is proportional to its item count so EVERY tile gets equal area!
        var worstTileCost = 0.0
        var sumTileCost = 0.0
        if (extraRows > 0) {
            val cHigh = baseCols + 1
            val rowHFrac = cHigh.toDouble() / count.toDouble()
            val tileArHigh = (rectAr / cHigh.toDouble()) / rowHFrac
            val costHigh = leafAspectCost(tileArHigh, 0.71, rank)
            if (costHigh > worstTileCost) worstTileCost = costHigh
            sumTileCost += costHigh * (extraRows * cHigh)
        }
        val normalRows = rows - extraRows
        if (normalRows > 0) {
            val rowHFrac = baseCols.toDouble() / count.toDouble()
            val tileArNorm = (rectAr / baseCols.toDouble()) / rowHFrac
            val costNorm = leafAspectCost(tileArNorm, 0.71, rank)
            if (costNorm > worstTileCost) worstTileCost = costNorm
            sumTileCost += costNorm * (normalRows * baseCols)
        }
        val score = worstTileCost * 0.74 + (sumTileCost / count.toDouble()) * 0.26
        if (score < bestCost) bestCost = score
    }
    return bestCost
}

/**
 * Materializes the exact optimal equal-area portrait row-grid for uniform sub-blocks (`count >= 4`).
 * Every cut line snaps cleanly to integer pixels with 0.00px gaps and 0 overlaps.
 */

internal fun UncroppedPosterCanvasLayout.partitionUniformPortraitGrid(
    entries: List<WeightedEntry>,
    start: Int,
    end: Int,
    x0: Int,
    y0: Int,
    x1: Int,
    y1: Int,
    out: MutableList<UncroppedPosterTile>,
) {
    val count = end - start + 1
    val wPx = (x1 - x0).coerceAtLeast(1)
    val hPx = (y1 - y0).coerceAtLeast(1)
    val rectAr = wPx.toDouble() / hPx.toDouble()
    val refRank = entries[end].rank

    var bestRows = 1
    var bestCost = Double.POSITIVE_INFINITY
    val maxRows = min(count, 12)
    for (rows in 1..maxRows) {
        val baseCols = count / rows
        val extraRows = count % rows
        if (baseCols <= 0) continue
        var worstTileCost = 0.0
        var sumTileCost = 0.0
        if (extraRows > 0) {
            val cHigh = baseCols + 1
            val rowHFrac = cHigh.toDouble() / count.toDouble()
            val tileArHigh = (rectAr / cHigh.toDouble()) / rowHFrac
            val costHigh = leafAspectCost(tileArHigh, 0.71, refRank)
            if (costHigh > worstTileCost) worstTileCost = costHigh
            sumTileCost += costHigh * (extraRows * cHigh)
        }
        val normalRows = rows - extraRows
        if (normalRows > 0) {
            val rowHFrac = baseCols.toDouble() / count.toDouble()
            val tileArNorm = (rectAr / baseCols.toDouble()) / rowHFrac
            val costNorm = leafAspectCost(tileArNorm, 0.71, refRank)
            if (costNorm > worstTileCost) worstTileCost = costNorm
            sumTileCost += costNorm * (normalRows * baseCols)
        }
        val score = worstTileCost * 0.74 + (sumTileCost / count.toDouble()) * 0.26
        if (score < bestCost) {
            bestCost = score
            bestRows = rows
        }
    }

    val baseCols = count / bestRows
    val extraRows = count % bestRows
    var cursorIdx = start
    var curY = y0
    var assignedSoFar = 0
    for (r in 0 until bestRows) {
        val colsInRow = baseCols + if (r < extraRows) 1 else 0
        assignedSoFar += colsInRow
        val nextY = if (r == bestRows - 1) {
            y1
        } else {
            (y0 + (hPx.toDouble() * assignedSoFar.toDouble() / count.toDouble()).roundToInt())
                .coerceIn(curY + 1, (y1 - (bestRows - 1 - r)).coerceAtLeast(curY + 1))
        }
        var curX = x0
        for (c in 0 until colsInRow) {
            val nextX = if (c == colsInRow - 1) {
                x1
            } else {
                (x0 + (wPx.toDouble() * (c + 1).toDouble() / colsInRow.toDouble()).roundToInt())
                    .coerceIn(curX + 1, (x1 - (colsInRow - 1 - c)).coerceAtLeast(curX + 1))
            }
            val e = entries[cursorIdx++]
            out.add(
                UncroppedPosterTile(
                    id = e.input.id,
                    sourceId = e.input.id,
                    seconds = e.input.seconds,
                    aspectRatio = e.naturalAspect,
                    x = curX.toFloat(),
                    y = curY.toFloat(),
                    width = (nextX - curX).coerceAtLeast(1).toFloat(),
                    height = (nextY - curY).coerceAtLeast(1).toFloat(),
                    share = e.share,
                    rank = e.rank,
                    isEcho = false,
                ),
            )
            curX = nextX
        }
        curY = nextY
    }
}

/**
 * Computes the exact area-weighted perceptual luminance (0..1) inside a screen rectangle
 * (`zoneLeft..zoneRight`, `zoneTop..zoneBottom`), given live `(panX, panY)` canvas translation.
 */

internal fun UncroppedPosterCanvasLayout.emptyResult(isAll: Boolean): UncroppedPosterCanvasResult = UncroppedPosterCanvasResult(
    tiles = emptyList(),
    macroTiles = emptyList(),
    macroOriginX = 0f,
    macroOriginY = 0f,
    macroWidth = 0f,
    macroHeight = 0f,
    contentMinX = 0f,
    contentMinY = 0f,
    contentMaxX = 0f,
    contentMaxY = 0f,
    minPanX = 0f,
    maxPanX = 0f,
    minPanY = 0f,
    maxPanY = 0f,
    isInfiniteMode = !isAll,
    isPanoramicAllMode = isAll,
    frameLeft = 0f,
    frameTop = 0f,
    frameRight = 0f,
    frameBottom = 0f,
)
