package com.squartor.reader.ui.screens

import com.squartor.reader.ui.screens.UncroppedPosterCanvasLayout.WeightedEntry
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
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

/**
 * Center-Focused 2D Radial Cluster (`StatsPosterLayoutMode.centerFocus`):
 * Places the #1 longest-read book at dead center with width `heroTargetW`, then expands
 * outward symmetrically on ALL 4 sides (left/right columns alternating with top/bottom rows)
 * unconstrained by screen width so large collections (e.g. 26-volume series) pack into a
 * compact, balanced square/circular (~1:1) island instead of a narrow vertical ribbon.
 * Guarantees 0px internal gaps, 0 overlaps, uncropped portrait aspect ratios, Hero #0 strictly
 * largest, and even integer `(macroW, macroH)` for seamless infinite B&W echo tiling.
 */

internal fun UncroppedPosterCanvasLayout.buildCenterFocusedCore(
    weighted: List<WeightedEntry>,
    heroTargetW: Int,
): Triple<List<UncroppedPosterTile>, Int, Int> {
    val n = weighted.size
    if (n <= 2) {
        val heroShare = estimateHeroWidthShareInCore(weighted).coerceIn(0.35, 1.0)
        val fallbackW = (((heroTargetW.toDouble() / heroShare) / 2.0).roundToInt().coerceAtLeast(120)) * 2
        val (tiles, h) = buildUncroppedWeightedCore(weighted, fallbackW)
        return Triple(tiles, fallbackW, h)
    }

    val hero = weighted[0]
    val heroW = heroTargetW.coerceAtLeast(96)
    val heroH = (heroW.toDouble() / hero.naturalAspect.toDouble()).roundToInt().coerceAtLeast(64)
    val heroArea = heroW.toDouble() * heroH.toDouble()

    val placed = ArrayList<UncroppedPosterTile>(n)
    placed.add(
        UncroppedPosterTile(
            id = hero.input.id,
            sourceId = hero.input.id,
            seconds = hero.input.seconds,
            aspectRatio = hero.naturalAspect,
            x = 0f,
            y = 0f,
            width = heroW.toFloat(),
            height = heroH.toFloat(),
            share = hero.share,
            rank = hero.rank,
            isEcho = false,
        ),
    )

    var minX = 0
    var maxX = heroW
    var minY = 0
    var maxY = heroH

    fun emitRowBand(
        entries: List<WeightedEntry>,
        isTop: Boolean,
        areaCap: Double,
    ): Double {
        val c = entries.size
        val spanW = (maxX - minX).coerceAtLeast(c * 16)
        val aspects = DoubleArray(c) { entries[it].naturalAspect.toDouble() }
        val sumA = aspects.sum().coerceAtLeast(0.2)
        val naturalH = (spanW.toDouble() / sumA).roundToInt().coerceAtLeast(32)
        val maxAspect = aspects.maxOrNull()?.coerceAtLeast(0.2) ?: 0.72
        val maxTileW = (spanW.toDouble() * (maxAspect / sumA)).coerceAtLeast(16.0)
        val cappedH = if (areaCap.isFinite()) {
            (areaCap / maxTileW).toInt().coerceAtLeast(32)
        } else {
            naturalH
        }
        val rowH = min(naturalH, cappedH)
        val y = if (isTop) minY - rowH else maxY
        var curX = minX
        var areaSum = 0.0
        for (i in 0 until c) {
            val e = entries[i]
            val nextX = if (i == c - 1) {
                maxX
            } else {
                val rawW = (spanW.toDouble() * (aspects[i] / sumA)).roundToInt().coerceAtLeast(16)
                (curX + rawW).coerceAtMost(maxX - (c - 1 - i) * 16)
            }
            val tileW = (nextX - curX).coerceAtLeast(1)
            placed.add(
                UncroppedPosterTile(
                    id = e.input.id,
                    sourceId = e.input.id,
                    seconds = e.input.seconds,
                    aspectRatio = e.naturalAspect,
                    x = curX.toFloat(),
                    y = y.toFloat(),
                    width = tileW.toFloat(),
                    height = rowH.toFloat(),
                    share = e.share,
                    rank = e.rank,
                    isEcho = false,
                ),
            )
            areaSum += tileW.toDouble() * rowH.toDouble()
            curX = nextX
        }
        if (isTop) minY -= rowH else maxY += rowH
        return areaSum / c.coerceAtLeast(1)
    }

    fun emitColBand(
        entries: List<WeightedEntry>,
        isLeft: Boolean,
        areaCap: Double,
    ): Double {
        val c = entries.size
        val spanH = (maxY - minY).coerceAtLeast(c * 16)
        val invAspects = DoubleArray(c) { 1.0 / entries[it].naturalAspect.toDouble().coerceAtLeast(0.2) }
        val sumInvA = invAspects.sum().coerceAtLeast(0.2)
        val naturalW = (spanH.toDouble() / sumInvA).roundToInt().coerceAtLeast(28)
        val maxInvA = invAspects.maxOrNull()?.coerceAtLeast(0.2) ?: (1.0 / 0.72)
        val maxTileH = (spanH.toDouble() * (maxInvA / sumInvA)).coerceAtLeast(16.0)
        val cappedW = if (areaCap.isFinite()) {
            (areaCap / maxTileH).toInt().coerceAtLeast(28)
        } else {
            naturalW
        }
        val colW = min(naturalW, cappedW)
        val x = if (isLeft) minX - colW else maxX
        var curY = minY
        var areaSum = 0.0
        for (i in 0 until c) {
            val e = entries[i]
            val nextY = if (i == c - 1) {
                maxY
            } else {
                val rawH = (spanH.toDouble() * (invAspects[i] / sumInvA)).roundToInt().coerceAtLeast(16)
                (curY + rawH).coerceAtMost(maxY - (c - 1 - i) * 16)
            }
            val tileH = (nextY - curY).coerceAtLeast(1)
            placed.add(
                UncroppedPosterTile(
                    id = e.input.id,
                    sourceId = e.input.id,
                    seconds = e.input.seconds,
                    aspectRatio = e.naturalAspect,
                    x = x.toFloat(),
                    y = curY.toFloat(),
                    width = colW.toFloat(),
                    height = tileH.toFloat(),
                    share = e.share,
                    rank = e.rank,
                    isEcho = false,
                ),
            )
            areaSum += colW.toDouble() * tileH.toDouble()
            curY = nextY
        }
        if (isLeft) minX -= colW else maxX += colW
        return areaSum / c.coerceAtLeast(1)
    }

    val maxNonHeroArea = heroArea * 0.56
    val rem = weighted.subList(1, n)

    if (n == 3) {
        emitColBand(listOf(rem[0]), isLeft = true, areaCap = maxNonHeroArea)
        emitColBand(listOf(rem[1]), isLeft = false, areaCap = maxNonHeroArea)
    } else if (n == 4) {
        emitColBand(listOf(rem[0]), isLeft = true, areaCap = maxNonHeroArea)
        emitColBand(listOf(rem[1], rem[2]), isLeft = false, areaCap = maxNonHeroArea)
    } else if (n == 5) {
        emitColBand(listOf(rem[0], rem[2]), isLeft = true, areaCap = maxNonHeroArea)
        emitColBand(listOf(rem[1], rem[3]), isLeft = false, areaCap = maxNonHeroArea)
    } else {
        val avgA = rem.map { it.naturalAspect.toDouble() }.average().coerceIn(0.58, 0.90)
        var cursor = 0
        var ringTargetArea = heroArea * 0.42

        fun minCountForRow(spanW: Int, capArea: Double): Int {
            val safeCap = capArea.coerceAtLeast(heroArea * 0.04)
            return ceil(spanW.toDouble() / sqrt(safeCap * avgA)).toInt().coerceAtLeast(2)
        }

        fun minCountForCol(spanH: Int, capArea: Double): Int {
            val safeCap = capArea.coerceAtLeast(heroArea * 0.04)
            return ceil(spanH.toDouble() * sqrt(avgA / safeCap)).toInt().coerceAtLeast(2)
        }

        while (cursor < rem.size) {
            val leftCount = rem.size - cursor
            val curW = (maxX - minX).coerceAtLeast(1)
            val curH = (maxY - minY).coerceAtLeast(1)
            val curAspect = curW.toDouble() / curH.toDouble()
            val addCols = curAspect < 0.96

            val safeTarget = ringTargetArea.coerceIn(heroArea * 0.05, maxNonHeroArea)
            val bandCap = min(maxNonHeroArea, safeTarget * 1.45)

            val minK: Int
            val idealK: Int
            if (addCols) {
                minK = minCountForCol(curH, maxNonHeroArea)
                idealK = maxOf(
                    minK,
                    (curH.toDouble() * sqrt(avgA / safeTarget)).roundToInt().coerceAtLeast(2),
                )
            } else {
                minK = minCountForRow(curW, maxNonHeroArea)
                idealK = maxOf(
                    minK,
                    (curW.toDouble() / sqrt(safeTarget * avgA)).roundToInt().coerceAtLeast(2),
                )
            }

            // Estimate how many items a single perpendicular band would need next, so we absorb
            // tiny 1..nextMinK-1 remainders into the current symmetric ring rather than stranding them!
            val estSideThick = if (addCols) {
                (curH.toDouble() * avgA / idealK.coerceAtLeast(1)).roundToInt()
            } else {
                (curW.toDouble() / (idealK.coerceAtLeast(1) * avgA)).roundToInt()
            }
            val nextPerpMinK = if (addCols) {
                minCountForRow(curW + estSideThick * 2, maxNonHeroArea)
            } else {
                minCountForCol(curH + estSideThick * 2, maxNonHeroArea)
            }

            val usePair = leftCount >= 2 * minK
            if (usePair) {
                var k1 = idealK
                var k2 = idealK
                if (k1 + k2 > leftCount) {
                    k1 = leftCount / 2
                    k2 = leftCount - k1
                } else {
                    val afterPair = leftCount - (k1 + k2)
                    if (afterPair in 1 until nextPerpMinK) {
                        k1 = leftCount / 2
                        k2 = leftCount - k1
                    }
                }
                val totalTake = (k1 + k2).coerceAtMost(leftCount)
                val slice = rem.subList(cursor, cursor + totalTake)
                val sideA = ArrayList<WeightedEntry>(k1)
                val sideB = ArrayList<WeightedEntry>(k2)
                for (i in slice.indices) {
                    if (sideA.size < k1 && (i % 2 == 0 || sideB.size >= k2)) {
                        sideA.add(slice[i])
                    } else {
                        sideB.add(slice[i])
                    }
                }
                val avgEmitted = if (addCols) {
                    val a1 = emitColBand(sideA, isLeft = true, areaCap = bandCap)
                    val a2 = emitColBand(sideB, isLeft = false, areaCap = bandCap)
                    (a1 + a2) * 0.5
                } else {
                    val a1 = emitRowBand(sideA, isTop = true, areaCap = bandCap)
                    val a2 = emitRowBand(sideB, isTop = false, areaCap = bandCap)
                    (a1 + a2) * 0.5
                }
                cursor += totalTake
                ringTargetArea = min(ringTargetArea, avgEmitted * 0.88)
            } else {
                val slice = rem.subList(cursor, rem.size)
                // Pick the side closer to Hero #0 so Hero remains centered in the cluster
                val avgEmitted = if (addCols) {
                    val heroDistLeft = -minX
                    val heroDistRight = maxX - heroW
                    emitColBand(slice, isLeft = heroDistLeft <= heroDistRight, areaCap = maxNonHeroArea)
                } else {
                    val heroDistTop = -minY
                    val heroDistBottom = maxY - heroH
                    emitRowBand(slice, isTop = heroDistTop <= heroDistBottom, areaCap = maxNonHeroArea)
                }
                cursor = rem.size
                ringTargetArea = min(ringTargetArea, avgEmitted * 0.88)
            }
        }
    }

    // Shift all tiles so the cluster origin sits at (0, 0)
    val rawW = (maxX - minX).coerceAtLeast(48)
    val rawH = (maxY - minY).coerceAtLeast(48)
    val shiftX = -minX.toFloat()
    val shiftY = -minY.toFloat()
    for (i in placed.indices) {
        val t = placed[i]
        placed[i] = t.copy(x = t.x + shiftX, y = t.y + shiftY)
    }

    // Enforce even integer `(macroW, macroH)` for pixel-exact half-brick infinite tiling
    val finalW = if ((rawW and 1) != 0) {
        for (i in placed.indices) {
            val t = placed[i]
            if (t.x + t.width >= rawW - 0.5f) {
                placed[i] = t.copy(width = t.width + 1f)
            }
        }
        rawW + 1
    } else {
        rawW
    }
    val finalH = if ((rawH and 1) != 0) {
        for (i in placed.indices) {
            val t = placed[i]
            if (t.y + t.height >= rawH - 0.5f) {
                placed[i] = t.copy(height = t.height + 1f)
            }
        }
        rawH + 1
    } else {
        rawH
    }
    return Triple(placed, finalW, finalH)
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
