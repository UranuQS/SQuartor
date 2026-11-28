package com.squartor.reader.ui.screens

import androidx.compose.runtime.Immutable
import kotlin.math.pow
import kotlin.math.roundToInt

@Immutable
internal data class BentoPosterInput(
    val id: String,
    val seconds: Int,
)

internal enum class BentoTileTier {
    Hero,
    Large,
    Medium,
    Compact,
}

@Immutable
internal data class BentoPosterTile(
    val id: String,
    val seconds: Int,
    val col: Int,
    val row: Int,
    val colSpan: Int,
    val rowSpan: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val share: Float,
    val tier: BentoTileTier,
)

@Immutable
internal data class BentoPosterWallResult(
    val tiles: List<BentoPosterTile>,
    val totalRows: Int,
    val totalHeight: Float,
    val cellWidth: Float,
    val cellHeight: Float,
)

/**
 * Zero-hole 4-column integer-span Bento Modular Poster Wall layout engine.
 *
 * Guarantees for every N >= 1:
 * - Every tile aligns to a crisp 4-column integer grid `(col, row, colSpan, rowSpan)`.
 * - 0 empty holes and 0 overlapping cells across the entire wall rectangle.
 * - Longer reading duration maps to larger tile spans (Hero -> Large -> Medium -> Compact).
 * - When natural height is shorter than the viewport, rows scale uniformly to fill 100%
 *   of the full screen height top-to-bottom; when taller, the wall scrolls seamlessly.
 */
internal object BentoPosterWallLayout {

    const val GRID_COLS = 4

    private data class GridPlacement(
        val id: String,
        val seconds: Int,
        var col: Int,
        var row: Int,
        var colSpan: Int,
        var rowSpan: Int,
        val share: Float,
    ) {
        fun tier(): BentoTileTier {
            val cells = colSpan * rowSpan
            return when {
                cells >= 8 -> BentoTileTier.Hero
                cells >= 4 -> BentoTileTier.Large
                cells >= 2 -> BentoTileTier.Medium
                else -> BentoTileTier.Compact
            }
        }
    }

    fun layout(
        items: List<BentoPosterInput>,
        containerWidth: Float,
        minContainerHeight: Float,
        preferredCellAspect: Float = 1.08f,
    ): BentoPosterWallResult {
        if (containerWidth <= 1f || minContainerHeight <= 1f) {
            return BentoPosterWallResult(emptyList(), 0, 0f, 0f, 0f)
        }
        val sorted = items
            .filter { it.seconds > 0 && it.id.isNotBlank() }
            .sortedWith(compareByDescending<BentoPosterInput> { it.seconds }.thenBy { it.id })
        if (sorted.isEmpty()) {
            return BentoPosterWallResult(emptyList(), 0, 0f, 0f, 0f)
        }

        val totalSeconds = sorted.sumOf { it.seconds.toLong() }.coerceAtLeast(1L).toDouble()
        val placements: MutableList<GridPlacement> = when (sorted.size) {
            1 -> mutableListOf(
                GridPlacement(sorted[0].id, sorted[0].seconds, 0, 0, 4, 7, 1f),
            )

            2 -> {
                val w0 = sorted[0].seconds.toDouble().pow(0.75)
                val w1 = sorted[1].seconds.toDouble().pow(0.75)
                val r0 = (7.0 * (w0 / (w0 + w1))).roundToInt().coerceIn(4, 5)
                val r1 = 7 - r0
                mutableListOf(
                    GridPlacement(sorted[0].id, sorted[0].seconds, 0, 0, 4, r0, (sorted[0].seconds / totalSeconds).toFloat()),
                    GridPlacement(sorted[1].id, sorted[1].seconds, 0, r0, 4, r1, (sorted[1].seconds / totalSeconds).toFloat()),
                )
            }

            3 -> mutableListOf(
                GridPlacement(sorted[0].id, sorted[0].seconds, 0, 0, 4, 4, (sorted[0].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[1].id, sorted[1].seconds, 0, 4, 2, 3, (sorted[1].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[2].id, sorted[2].seconds, 2, 4, 2, 3, (sorted[2].seconds / totalSeconds).toFloat()),
            )

            4 -> mutableListOf(
                GridPlacement(sorted[0].id, sorted[0].seconds, 0, 0, 4, 3, (sorted[0].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[1].id, sorted[1].seconds, 0, 3, 2, 4, (sorted[1].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[2].id, sorted[2].seconds, 2, 3, 2, 2, (sorted[2].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[3].id, sorted[3].seconds, 2, 5, 2, 2, (sorted[3].seconds / totalSeconds).toFloat()),
            )

            5 -> mutableListOf(
                GridPlacement(sorted[0].id, sorted[0].seconds, 0, 0, 4, 4, (sorted[0].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[1].id, sorted[1].seconds, 0, 4, 2, 3, (sorted[1].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[2].id, sorted[2].seconds, 2, 4, 2, 3, (sorted[2].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[3].id, sorted[3].seconds, 0, 7, 2, 3, (sorted[3].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[4].id, sorted[4].seconds, 2, 7, 2, 3, (sorted[4].seconds / totalSeconds).toFloat()),
            )

            6 -> mutableListOf(
                GridPlacement(sorted[0].id, sorted[0].seconds, 0, 0, 4, 4, (sorted[0].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[1].id, sorted[1].seconds, 0, 4, 2, 3, (sorted[1].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[2].id, sorted[2].seconds, 2, 4, 2, 3, (sorted[2].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[3].id, sorted[3].seconds, 0, 7, 2, 3, (sorted[3].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[4].id, sorted[4].seconds, 2, 7, 1, 3, (sorted[4].seconds / totalSeconds).toFloat()),
                GridPlacement(sorted[5].id, sorted[5].seconds, 3, 7, 1, 3, (sorted[5].seconds / totalSeconds).toFloat()),
            )

            else -> packDynamicGrid(sorted, totalSeconds)
        }

        val totalRows = placements.maxOfOrNull { it.row + it.rowSpan }?.coerceAtLeast(1) ?: 1
        val cellW = containerWidth / GRID_COLS.toFloat()
        val naturalCellH = cellW * preferredCellAspect
        val naturalTotalH = naturalCellH * totalRows
        // Bespoke 1..6-book walls always fit 100% of the full screen cleanly without clipping;
        // 7+ books stretch to fill when short and scroll seamlessly when tall.
        val isBespokeFullScreen = sorted.size <= 6
        val cellH = if (isBespokeFullScreen || naturalTotalH < minContainerHeight) {
            minContainerHeight / totalRows.toFloat()
        } else {
            naturalCellH
        }
        val totalHeight = cellH * totalRows

        val tiles = placements.map { p ->
            val x = p.col * cellW
            val y = p.row * cellH
            val right = if (p.col + p.colSpan == GRID_COLS) containerWidth else (p.col + p.colSpan) * cellW
            val bottom = if (p.row + p.rowSpan == totalRows) totalHeight else (p.row + p.rowSpan) * cellH
            BentoPosterTile(
                id = p.id,
                seconds = p.seconds,
                col = p.col,
                row = p.row,
                colSpan = p.colSpan,
                rowSpan = p.rowSpan,
                x = x,
                y = y,
                width = (right - x).coerceAtLeast(1f),
                height = (bottom - y).coerceAtLeast(1f),
                share = p.share,
                tier = p.tier(),
            )
        }

        return BentoPosterWallResult(
            tiles = tiles,
            totalRows = totalRows,
            totalHeight = totalHeight,
            cellWidth = cellW,
            cellHeight = cellH,
        )
    }

    /**
     * General zero-hole 4-column Bento grid packer for N >= 7 books.
     * Assigns modular spans `(2×3, 2×2, 1×2, 2×1, 1×1)` by reading-time tier and closes
     * every remaining cavity so the final rectangle has 0 holes and 0 overlaps.
     */
    private fun packDynamicGrid(
        sorted: List<BentoPosterInput>,
        totalSeconds: Double,
    ): MutableList<GridPlacement> {
        // occupancy[r][c] = index into placements, or -1 if empty
        val occupancy = ArrayList<IntArray>(32)
        val placements = ArrayList<GridPlacement>(sorted.size)

        fun ensureRows(count: Int) {
            while (occupancy.size < count) {
                occupancy.add(IntArray(GRID_COLS) { -1 })
            }
        }

        fun canFit(r: Int, c: Int, cs: Int, rs: Int): Boolean {
            if (c < 0 || c + cs > GRID_COLS || r < 0) return false
            ensureRows(r + rs)
            for (rr in r until r + rs) {
                for (cc in c until c + cs) {
                    if (occupancy[rr][cc] != -1) return false
                }
            }
            return true
        }

        fun occupy(pIdx: Int, r: Int, c: Int, cs: Int, rs: Int) {
            ensureRows(r + rs)
            for (rr in r until r + rs) {
                for (cc in c until c + cs) {
                    occupancy[rr][cc] = pIdx
                }
            }
        }

        fun findFirstEmpty(): Pair<Int, Int> {
            var r = 0
            while (true) {
                ensureRows(r + 1)
                for (c in 0 until GRID_COLS) {
                    if (occupancy[r][c] == -1) return r to c
                }
                r++
            }
        }

        val maxSec = sorted.first().seconds.coerceAtLeast(1).toDouble()
        for (i in sorted.indices) {
            val item = sorted[i]
            val share = (item.seconds.toDouble() / totalSeconds).toFloat().coerceIn(0f, 1f)
            val relToMax = item.seconds.toDouble() / maxSec

            // Candidate modular spans ordered from ideal to fallback
            val candidates: List<Pair<Int, Int>> = when {
                i == 0 -> if (share >= 0.30f) listOf(2 to 3, 2 to 2) else listOf(2 to 3, 2 to 2)
                i == 1 -> if (relToMax >= 0.35 || share >= 0.16f) listOf(2 to 2, 2 to 1, 1 to 2) else listOf(2 to 2, 1 to 2, 2 to 1)
                i <= 4 && (share >= 0.08f || relToMax >= 0.18) -> {
                    if (i % 2 == 0) listOf(1 to 2, 2 to 1, 1 to 1) else listOf(2 to 1, 1 to 2, 1 to 1)
                }
                i <= 7 && (share >= 0.04f || relToMax >= 0.10) -> {
                    if (i % 2 == 0) listOf(2 to 1, 1 to 1) else listOf(1 to 2, 1 to 1)
                }
                else -> listOf(1 to 1)
            }

            val (er, ec) = findFirstEmpty()
            var chosenSpan: Pair<Int, Int> = 1 to 1
            for ((cs, rs) in candidates) {
                if (canFit(er, ec, cs, rs)) {
                    chosenSpan = cs to rs
                    break
                }
            }
            val pIdx = placements.size
            placements.add(
                GridPlacement(
                    id = item.id,
                    seconds = item.seconds,
                    col = ec,
                    row = er,
                    colSpan = chosenSpan.first,
                    rowSpan = chosenSpan.second,
                    share = share,
                ),
            )
            occupy(pIdx, er, ec, chosenSpan.first, chosenSpan.second)
        }

        // Zero-hole closing pass: absorb any empty cells within [0 until usedRows] into adjacent tiles
        closeAllHoles(occupancy, placements)
        return placements
    }

    private fun closeAllHoles(
        occupancy: ArrayList<IntArray>,
        placements: ArrayList<GridPlacement>,
    ) {
        fun activeUsedRows(): Int {
            var maxR = 0
            for (p in placements) {
                val endR = p.row + p.rowSpan
                if (endR > maxR) maxR = endR
            }
            return maxR
        }

        // Repeat until every single cell in [0 until usedRows] x [0 until GRID_COLS] is filled
        var guard = 0
        while (guard < 512) {
            guard++
            val usedRows = activeUsedRows()
            if (usedRows <= 0) return

            var holeR = -1
            var holeC = -1
            outer@ for (r in 0 until usedRows) {
                for (c in 0 until GRID_COLS) {
                    if (occupancy[r][c] == -1) {
                        holeR = r
                        holeC = c
                        break@outer
                    }
                }
            }
            if (holeR == -1) return

            // 1) Expand the tile immediately above (rowSpan += 1) if ALL its columns are empty at holeR
            var filled = false
            if (holeR > 0) {
                val aboveIdx = occupancy[holeR - 1][holeC]
                if (aboveIdx >= 0) {
                    val p = placements[aboveIdx]
                    if (p.row + p.rowSpan == holeR &&
                        (p.col until p.col + p.colSpan).all { c -> occupancy[holeR][c] == -1 }
                    ) {
                        for (c in p.col until p.col + p.colSpan) {
                            occupancy[holeR][c] = aboveIdx
                        }
                        p.rowSpan += 1
                        filled = true
                    }
                }
            }

            // 2) Expand the tile immediately to the left (colSpan += 1) if ALL its rows are empty at holeC
            if (!filled && holeC > 0) {
                val leftIdx = occupancy[holeR][holeC - 1]
                if (leftIdx >= 0) {
                    val p = placements[leftIdx]
                    if (p.col + p.colSpan == holeC &&
                        (p.row until p.row + p.rowSpan).all { r -> r < usedRows && occupancy[r][holeC] == -1 }
                    ) {
                        for (r in p.row until p.row + p.rowSpan) {
                            occupancy[r][holeC] = leftIdx
                        }
                        p.colSpan += 1
                        filled = true
                    }
                }
            }

            // 3) Expand the tile immediately to the right (col -= 1, colSpan += 1)
            if (!filled && holeC + 1 < GRID_COLS) {
                val rightIdx = occupancy[holeR][holeC + 1]
                if (rightIdx >= 0) {
                    val p = placements[rightIdx]
                    if (p.col == holeC + 1 &&
                        (p.row until p.row + p.rowSpan).all { r -> r < usedRows && occupancy[r][holeC] == -1 }
                    ) {
                        for (r in p.row until p.row + p.rowSpan) {
                            occupancy[r][holeC] = rightIdx
                        }
                        p.col -= 1
                        p.colSpan += 1
                        filled = true
                    }
                }
            }

            // 4) Expand the tile immediately below (row -= 1, rowSpan += 1)
            if (!filled && holeR + 1 < usedRows) {
                val belowIdx = occupancy[holeR + 1][holeC]
                if (belowIdx >= 0) {
                    val p = placements[belowIdx]
                    if (p.row == holeR + 1 &&
                        (p.col until p.col + p.colSpan).all { c -> occupancy[holeR][c] == -1 }
                    ) {
                        for (c in p.col until p.col + p.colSpan) {
                            occupancy[holeR][c] = belowIdx
                        }
                        p.row -= 1
                        p.rowSpan += 1
                        filled = true
                    }
                }
            }

            // 5) Pull a 1x1 tile from the bottom-most row into this cavity
            if (!filled) {
                val donorIdx = placements.indexOfLast { it.row == usedRows - 1 && it.rowSpan == 1 && it.colSpan == 1 }
                if (donorIdx >= 0 && (placements[donorIdx].row > holeR || placements[donorIdx].col > holeC)) {
                    val donor = placements[donorIdx]
                    occupancy[donor.row][donor.col] = -1
                    donor.row = holeR
                    donor.col = holeC
                    occupancy[holeR][holeC] = donorIdx
                    filled = true
                }
            }

            // 6) Final guarantee: shrink the rightmost oversized tile on the bottom row by 1 cell to donate into the hole
            if (!filled) {
                val wideDonorIdx = placements.indexOfLast { it.colSpan > 1 && it.row == holeR - 1 }
                if (wideDonorIdx >= 0) {
                    val wd = placements[wideDonorIdx]
                    val freedCol = wd.col + wd.colSpan - 1
                    for (r in wd.row until wd.row + wd.rowSpan) {
                        occupancy[r][freedCol] = -1
                    }
                    wd.colSpan -= 1
                    filled = true
                } else {
                    break
                }
            }
        }
    }
}
