package com.squartor.reader.ui.screens

import androidx.compose.runtime.Immutable
import kotlin.math.min
import kotlin.math.pow

internal const val TREEMAP_OVERFLOW_TILE_ID = "__treemap_overflow__"

@Immutable
internal data class CoverTreemapInput(
    val id: String,
    val seconds: Int,
)

@Immutable
internal data class CoverTreemapTile(
    val id: String,
    val seconds: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val share: Float,
    val isOverflow: Boolean = false,
    val overflowIds: List<String> = emptyList(),
)

/**
 * Portrait-biased Squarified Treemap layout tailored for book covers (~0.72 aspect ratio).
 *
 * By stretching the layout container width by `1 / targetAspect` before running standard
 * Bruls-Huizing-van Wijk squarification, and scaling `x` and `width` back by `targetAspect`,
 * near-square virtual tiles become authentic portrait book-cover proportions on screen while
 * preserving exact proportional area (`seconds^0.75`).
 */
internal object PortraitSquarifiedTreemap {

    private data class WeightedItem(
        val id: String,
        val seconds: Int,
        val weight: Double,
        val isOverflow: Boolean = false,
        val overflowIds: List<String> = emptyList(),
    )

    fun layout(
        items: List<CoverTreemapInput>,
        width: Float,
        height: Float,
        targetAspect: Float = 0.72f,
        weightExponent: Double = 0.75,
        maxVisibleTiles: Int = 12,
        minTilePx: Float = 44f,
    ): List<CoverTreemapTile> {
        if (width <= 1f || height <= 1f) return emptyList()
        val sorted = items
            .filter { it.seconds > 0 && it.id.isNotBlank() }
            .sortedWith(compareByDescending<CoverTreemapInput> { it.seconds }.thenBy { it.id })
        if (sorted.isEmpty()) return emptyList()

        val totalSeconds = sorted.sumOf { it.seconds.toLong() }.coerceAtLeast(1L).toDouble()
        if (sorted.size == 1) {
            val only = sorted[0]
            return listOf(
                CoverTreemapTile(
                    id = only.id,
                    seconds = only.seconds,
                    x = 0f,
                    y = 0f,
                    width = width,
                    height = height,
                    share = 1f,
                ),
            )
        }

        val safeAspect = targetAspect.coerceIn(0.45f, 1.25f)
        val safeMaxVisible = maxVisibleTiles.coerceAtLeast(3)

        var visibleCount = if (sorted.size > safeMaxVisible) {
            safeMaxVisible - 1
        } else {
            sorted.size
        }

        // Never aggressively fold small collections (<= 6 books) into "+N 本", and never fold
        // a major book (>= 6% of total reading time) into an overflow bucket.
        val allowOverflowFolding = sorted.size > 6
        val protectedLeadingCount = sorted.count { (it.seconds.toDouble() / totalSeconds) >= 0.06 }.coerceAtLeast(4)

        var bestTiles: List<CoverTreemapTile> = emptyList()
        while (true) {
            val bucketed = buildBuckets(
                sorted = sorted,
                visibleCount = visibleCount,
                weightExponent = weightExponent,
                applyVisualFloor = !allowOverflowFolding,
            )
            val tiles = squarifyPortrait(
                items = bucketed,
                totalSeconds = totalSeconds,
                width = width,
                height = height,
                targetAspect = safeAspect,
            )
            bestTiles = tiles

            if (!allowOverflowFolding) break
            val hasTooSmall = tiles.any { t ->
                !t.isOverflow && (t.width < minTilePx || t.height < minTilePx)
            }
            if (!hasTooSmall || visibleCount <= protectedLeadingCount.coerceAtMost(sorted.size)) {
                break
            }
            val nextVisible = if (visibleCount == sorted.size) {
                (sorted.size - 2).coerceAtLeast(protectedLeadingCount.coerceAtMost(sorted.size))
            } else {
                (visibleCount - 1).coerceAtLeast(protectedLeadingCount.coerceAtMost(sorted.size))
            }
            if (nextVisible >= visibleCount) break
            visibleCount = nextVisible
        }

        return bestTiles
    }

    private fun buildBuckets(
        sorted: List<CoverTreemapInput>,
        visibleCount: Int,
        weightExponent: Double,
        applyVisualFloor: Boolean = false,
    ): List<WeightedItem> {
        val rawMaxWeight = sorted.firstOrNull()?.seconds?.toDouble()?.coerceAtLeast(1.0)?.pow(weightExponent) ?: 1.0
        val minVisualWeight = if (applyVisualFloor) rawMaxWeight * 0.085 else 0.0
        fun itemWeight(sec: Int): Double {
            val raw = sec.toDouble().coerceAtLeast(1.0).pow(weightExponent)
            return if (applyVisualFloor) maxOf(raw, minVisualWeight) else raw
        }

        if (visibleCount >= sorted.size || sorted.size - visibleCount < 2) {
            return sorted.map { item ->
                WeightedItem(
                    id = item.id,
                    seconds = item.seconds,
                    weight = itemWeight(item.seconds),
                )
            }
        }
        val head = sorted.take(visibleCount)
        val tail = sorted.drop(visibleCount)
        val out = ArrayList<WeightedItem>(head.size + 1)
        for (item in head) {
            out.add(
                WeightedItem(
                    id = item.id,
                    seconds = item.seconds,
                    weight = itemWeight(item.seconds),
                ),
            )
        }
        val tailSec = tail.sumOf { it.seconds }
        out.add(
            WeightedItem(
                id = TREEMAP_OVERFLOW_TILE_ID,
                seconds = tailSec,
                weight = itemWeight(tailSec),
                isOverflow = true,
                overflowIds = tail.map { it.id },
            ),
        )
        return out
    }

    private fun squarifyPortrait(
        items: List<WeightedItem>,
        totalSeconds: Double,
        width: Float,
        height: Float,
        targetAspect: Float,
    ): List<CoverTreemapTile> {
        val vWidth = width.toDouble() / targetAspect.toDouble()
        val vHeight = height.toDouble()
        val totalVirtualArea = vWidth * vHeight
        val weightSum = items.sumOf { it.weight }.coerceAtLeast(1e-9)

        val areas = items.map { it to (it.weight / weightSum * totalVirtualArea) }
        val result = ArrayList<CoverTreemapTile>(items.size)

        var rx = 0.0
        var ry = 0.0
        var rw = vWidth
        var rh = vHeight

        var idx = 0
        while (idx < areas.size && rw > 1e-4 && rh > 1e-4) {
            val shortSide = min(rw, rh)
            val row = ArrayList<Pair<WeightedItem, Double>>()
            row.add(areas[idx])
            var rowSum = areas[idx].second
            var currentWorst = worstAspect(row, rowSum, shortSide)
            idx++

            while (idx < areas.size) {
                val candidate = areas[idx]
                val nextSum = rowSum + candidate.second
                val nextWorst = worstAspectWithCandidate(row, candidate.second, nextSum, shortSide)
                if (nextWorst <= currentWorst) {
                    row.add(candidate)
                    rowSum = nextSum
                    currentWorst = nextWorst
                    idx++
                } else {
                    break
                }
            }

            if (rw >= rh) {
                // Lay out a vertical column on the left edge of the remaining box
                val colW = (rowSum / rh).coerceIn(0.0, rw)
                var curY = ry
                for (rIdx in row.indices) {
                    val (item, area) = row[rIdx]
                    val tileH = if (rIdx == row.lastIndex) {
                        (ry + rh - curY).coerceAtLeast(0.0)
                    } else {
                        if (colW > 1e-6) (area / colW).coerceAtLeast(0.0) else 0.0
                    }
                    val sx = (rx * targetAspect).toFloat().coerceIn(0f, width)
                    val sy = curY.toFloat().coerceIn(0f, height)
                    val sRight = ((rx + colW) * targetAspect).toFloat().coerceIn(sx, width)
                    val sBottom = (curY + tileH).toFloat().coerceIn(sy, height)
                    result.add(
                        CoverTreemapTile(
                            id = item.id,
                            seconds = item.seconds,
                            x = sx,
                            y = sy,
                            width = (sRight - sx).coerceAtLeast(0f),
                            height = (sBottom - sy).coerceAtLeast(0f),
                            share = (item.seconds.toDouble() / totalSeconds).toFloat().coerceIn(0f, 1f),
                            isOverflow = item.isOverflow,
                            overflowIds = item.overflowIds,
                        ),
                    )
                    curY += tileH
                }
                rx += colW
                rw = (rw - colW).coerceAtLeast(0.0)
            } else {
                // Lay out a horizontal strip along the top edge of the remaining box
                val rowH = (rowSum / rw).coerceIn(0.0, rh)
                var curX = rx
                for (rIdx in row.indices) {
                    val (item, area) = row[rIdx]
                    val tileW = if (rIdx == row.lastIndex) {
                        (rx + rw - curX).coerceAtLeast(0.0)
                    } else {
                        if (rowH > 1e-6) (area / rowH).coerceAtLeast(0.0) else 0.0
                    }
                    val sx = (curX * targetAspect).toFloat().coerceIn(0f, width)
                    val sy = ry.toFloat().coerceIn(0f, height)
                    val sRight = ((curX + tileW) * targetAspect).toFloat().coerceIn(sx, width)
                    val sBottom = (ry + rowH).toFloat().coerceIn(sy, height)
                    result.add(
                        CoverTreemapTile(
                            id = item.id,
                            seconds = item.seconds,
                            x = sx,
                            y = sy,
                            width = (sRight - sx).coerceAtLeast(0f),
                            height = (sBottom - sy).coerceAtLeast(0f),
                            share = (item.seconds.toDouble() / totalSeconds).toFloat().coerceIn(0f, 1f),
                            isOverflow = item.isOverflow,
                            overflowIds = item.overflowIds,
                        ),
                    )
                    curX += tileW
                }
                ry += rowH
                rh = (rh - rowH).coerceAtLeast(0.0)
            }
        }
        return result
    }

    private fun worstAspect(
        row: List<Pair<WeightedItem, Double>>,
        rowSum: Double,
        shortSide: Double,
    ): Double {
        if (row.isEmpty() || rowSum <= 1e-9 || shortSide <= 1e-9) return Double.POSITIVE_INFINITY
        var minA = Double.POSITIVE_INFINITY
        var maxA = 0.0
        for ((_, a) in row) {
            if (a < minA) minA = a
            if (a > maxA) maxA = a
        }
        if (minA <= 1e-9) return Double.POSITIVE_INFINITY
        val s2 = shortSide * shortSide
        val sum2 = rowSum * rowSum
        return maxOf((s2 * maxA) / sum2, sum2 / (s2 * minA))
    }

    private fun worstAspectWithCandidate(
        row: List<Pair<WeightedItem, Double>>,
        candidateArea: Double,
        nextSum: Double,
        shortSide: Double,
    ): Double {
        if (nextSum <= 1e-9 || shortSide <= 1e-9 || candidateArea <= 1e-9) return Double.POSITIVE_INFINITY
        var minA = candidateArea
        var maxA = candidateArea
        for ((_, a) in row) {
            if (a < minA) minA = a
            if (a > maxA) maxA = a
        }
        val s2 = shortSide * shortSide
        val sum2 = nextSum * nextSum
        return maxOf((s2 * maxA) / sum2, sum2 / (s2 * minA))
    }
}
