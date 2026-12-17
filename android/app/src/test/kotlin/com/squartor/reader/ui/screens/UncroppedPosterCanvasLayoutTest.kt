package com.squartor.reader.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class UncroppedPosterCanvasLayoutTest {

    @Test
    fun readingTimeHierarchyAndZeroGapCoverage_acrossOneToFortyBooksAndAllFourTiers() {
        val aspects = floatArrayOf(0.66f, 0.70f, 0.72f, 0.75f, 0.68f, 0.80f)
        val vw = 1080f
        val vh = 2400f

        for (n in 1..40) {
            val inputs = (1..n).map { i ->
                UncroppedPosterInput(
                    id = "book_$i",
                    seconds = (7200 / i).coerceAtLeast(10),
                    aspectRatio = aspects[i % aspects.size],
                )
            }

            for (tier in StatsGranularity.entries) {
                val res = UncroppedPosterCanvasLayout.layout(
                    items = inputs,
                    granularity = tier,
                    viewportWidth = vw,
                    viewportHeight = vh,
                )

                val coreTiles = res.macroTiles
                assertEquals("Canonical core must contain all $n unique books once in $tier", n, coreTiles.size)
                assertEquals(
                    "Canonical core must have zero duplicate sourceIds in $tier",
                    n,
                    coreTiles.map { it.sourceId }.toSet().size,
                )

                // 1. Strict reading-time area hierarchy inside the core block:
                // Whenever book A has strictly more reading seconds than book B, Area(A) >= Area(B) (within 2% integer snap)!
                val sortedCore = coreTiles.sortedBy { it.rank }
                for (i in 0 until sortedCore.size - 1) {
                    val higher = sortedCore[i]
                    val lower = sortedCore[i + 1]
                    if (higher.seconds > lower.seconds) {
                        val areaHigher = higher.width.toDouble() * higher.height.toDouble()
                        val areaLower = lower.width.toDouble() * lower.height.toDouble()
                        assertTrue(
                            "Reading-time size order broken in $tier for n=$n: #${higher.rank}(${higher.seconds}s, area=$areaHigher) vs #${lower.rank}(${lower.seconds}s, area=$areaLower)",
                            areaHigher * 1.02 >= areaLower,
                        )
                    }
                }
                if (n >= 2 && sortedCore.first().seconds > sortedCore.last().seconds) {
                    val topArea = sortedCore.first().width.toDouble() * sortedCore.first().height.toDouble()
                    val lastArea = sortedCore.last().width.toDouble() * sortedCore.last().height.toDouble()
                    assertTrue(
                        "Hero #1 must be strictly larger than smallest book in $tier for n=$n ($topArea vs $lastArea)",
                        topArea > lastArea * 1.15,
                    )
                }

                // 2. Zero overlapping tiles & 100.00% solid macro block area (0.00px internal gaps)
                for (i in coreTiles.indices) {
                    val a = coreTiles[i]
                    for (j in i + 1 until coreTiles.size) {
                        val b = coreTiles[j]
                        val ox = minOf(a.x + a.width, b.x + b.width) - maxOf(a.x, b.x)
                        val oy = minOf(a.y + a.height, b.y + b.height) - maxOf(a.y, b.y)
                        assertTrue(
                            "Overlap detected for n=$n tier=$tier between ${a.id} and ${b.id} (ox=$ox, oy=$oy)",
                            ox <= 0.5f || oy <= 0.5f,
                        )
                    }
                }
                val sumMacroArea = coreTiles.sumOf { it.width.toDouble() * it.height.toDouble() }
                val expectedMacroArea = res.macroWidth.toDouble() * res.macroHeight.toDouble()
                assertTrue(
                    "Macro block must have 0px internal gaps in $tier for n=$n ($sumMacroArea vs $expectedMacroArea)",
                    abs(sumMacroArea - expectedMacroArea) / expectedMacroArea.coerceAtLeast(1.0) < 0.005,
                )

                if (tier == StatsGranularity.All) {
                    // `All` mode: frameless 100% full-screen unique coverage, ZERO echoes, ZERO duplicates!
                    assertTrue(res.isPanoramicAllMode)
                    assertFalse(res.isInfiniteMode)
                    assertEquals("All mode must emit ONLY unique books (zero echoes)", n, res.tiles.size)
                    assertTrue("All mode must fill from left=0", abs(res.contentMinX) < 1f)
                    assertTrue("All mode must fill from top=0", abs(res.contentMinY) < 1f)
                    assertTrue("All mode must fill to right=vw", abs(res.contentMaxX - vw) < 1f)
                    assertTrue("All mode must fill to bottom=vh", abs(res.contentMaxY - vh) < 1f)
                } else {
                    // `Week / Month / Year`: truly infinite 2D tiling covering 100% of viewport with 0px gaps!
                    assertTrue(res.isInfiniteMode)
                    val uniqueCoreVisible = res.tiles.filter { !it.isEcho }
                    assertEquals("Unique inner core (0,0) must contain every book exactly once", n, uniqueCoreVisible.size)
                    assertViewportFullyPavedZeroOverlap(res.tiles, 0f, 0f, vw, vh, "tier=$tier n=$n pan=(0,0)")
                }
            }
        }
    }

    @Test
    fun infinite2DPanning_coversFullViewportZeroGapsAtExtremeCoordinates() {
        val inputs = listOf(
            UncroppedPosterInput("b1", 2100, 0.70f),
            UncroppedPosterInput("b2", 780, 0.70f),
            UncroppedPosterInput("b3", 60, 0.72f),
            UncroppedPosterInput("b4", 60, 0.68f),
            UncroppedPosterInput("b5", 20, 0.71f),
            UncroppedPosterInput("b6", 10, 0.69f),
        )
        val vw = 1080f
        val vh = 2400f
        val testPans = listOf(
            0f to 0f,
            -50_000f to 37_000f,
            123_456f to -98_765f,
            -842f to -1999f,
        )

        for (tier in listOf(StatsGranularity.Week, StatsGranularity.Month, StatsGranularity.Year)) {
            val res = UncroppedPosterCanvasLayout.layout(inputs, tier, vw, vh)
            assertTrue(res.isInfiniteMode)
            assertEquals(Float.NEGATIVE_INFINITY, res.minPanX)
            assertEquals(Float.POSITIVE_INFINITY, res.maxPanX)
            assertEquals(Float.NEGATIVE_INFINITY, res.minPanY)
            assertEquals(Float.POSITIVE_INFINITY, res.maxPanY)

            for ((px, py) in testPans) {
                val visible = UncroppedPosterCanvasLayout.visibleTilesAt(res, px, py, vw, vh, marginPx = 96f)
                assertTrue("Visible tile set should stay bounded & virtualized (${visible.size})", visible.size in 6..180)
                assertViewportFullyPavedZeroOverlap(visible, px, py, vw, vh, "tier=$tier pan=($px,$py)")
            }
        }
    }

    @Test
    fun discreteZoomTiers_stepMonotonicallyDownFromWeekToYear() {
        val inputs = (1..6).map { i ->
            UncroppedPosterInput(id = "b$i", seconds = 3600 / i, aspectRatio = 0.70f)
        }
        val weekHero = UncroppedPosterCanvasLayout.layout(inputs, StatsGranularity.Week, 1080f, 2400f).macroTiles.first()
        val monthHero = UncroppedPosterCanvasLayout.layout(inputs, StatsGranularity.Month, 1080f, 2400f).macroTiles.first()
        val yearHero = UncroppedPosterCanvasLayout.layout(inputs, StatsGranularity.Year, 1080f, 2400f).macroTiles.first()

        val weekArea = weekHero.width * weekHero.height
        val monthArea = monthHero.width * monthHero.height
        val yearArea = yearHero.width * yearHero.height

        assertTrue("Week hero area ($weekArea) should exceed Month hero area ($monthArea)", weekArea > monthArea * 1.25f)
        assertTrue("Month hero area ($monthArea) should exceed Year hero area ($yearArea)", monthArea > yearArea * 1.25f)
    }

    @Test
    fun seriesDrillDown_supportsZeroSecondSiblingVolumesWhileRankingReadVolumesLargest() {
        val inputs = listOf(
            UncroppedPosterInput("vol1", 900, 0.70f),
            UncroppedPosterInput("vol2", 180, 0.70f),
            UncroppedPosterInput("vol3", 0, 0.70f),
            UncroppedPosterInput("vol4", 0, 0.70f),
        )
        val res = UncroppedPosterCanvasLayout.layout(
            items = inputs,
            granularity = StatsGranularity.Month,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            includeZeroSecondItems = true,
        )
        assertEquals(4, res.macroTiles.size)
        val byId = res.macroTiles.associateBy { it.sourceId }
        val a1 = byId["vol1"]!!.let { it.width * it.height }
        val a2 = byId["vol2"]!!.let { it.width * it.height }
        val a3 = byId["vol3"]!!.let { it.width * it.height }
        assertTrue("Most-read volume must exceed 2nd volume ($a1 > $a2)", a1 > a2)
        assertTrue("Read volume must exceed unread sibling ($a2 > $a3)", a2 > a3)
    }

    @Test
    fun safePortraitAspectBand_forbidsSkinnySliversAndHorizontalHeadCuts() {
        // Reproduces 9-volume, 16-volume, and 26-volume series:
        // every single tile must remain clean portrait (never skinny vertical strips AND never wide horizontal cuts)!
        for (seriesCount in listOf(9, 16, 26)) {
            val vols = listOf(UncroppedPosterInput("vol_1", 2100, 0.70f)) +
                (2..seriesCount).map { UncroppedPosterInput("vol_$it", 0, 0.70f) }

            for (tier in StatsGranularity.entries) {
                val res = UncroppedPosterCanvasLayout.layout(
                    items = vols,
                    granularity = tier,
                    viewportWidth = 1080f,
                    viewportHeight = 2400f,
                    includeZeroSecondItems = true,
                )
                val aspects = res.macroTiles.map { it.width / it.height }
                val minAr = aspects.min()
                val maxAr = aspects.max()
                val minAllowed = if (tier == StatsGranularity.All) 0.46f else 0.56f
                assertTrue(
                    "No tile may be sliced into a skinny vertical sliver for ${seriesCount}v in $tier (minAr=$minAr, all=$aspects)",
                    minAr >= minAllowed,
                )
                assertTrue(
                    "No tile may be cut horizontally wide (chopping portrait heads) for ${seriesCount}v in $tier (maxAr=$maxAr, all=$aspects)",
                    maxAr <= 1.05f,
                )
            }
        }
    }

    @Test
    fun zoneLuminance_accuratelyTracksDarkVsLightSubRectsUnderPanning() {
        val tile = UncroppedPosterTile(
            id = "split",
            sourceId = "split",
            seconds = 600,
            aspectRatio = 0.7f,
            x = 0f,
            y = 0f,
            width = 1000f,
            height = 1000f,
            share = 1f,
            rank = 0,
            isEcho = false,
        )
        val lookup: (String, Float, Float, Float, Float) -> Float = { _, _, v0, _, v1 ->
            val midV = (v0 + v1) * 0.5f
            if (midV < 0.5f) 0.15f else 0.95f
        }

        val topLum = UncroppedPosterCanvasLayout.computeViewportZoneLuminance(
            tiles = listOf(tile),
            panX = 0f,
            panY = 0f,
            zoneLeft = 0f,
            zoneTop = 0f,
            zoneRight = 1000f,
            zoneBottom = 200f,
            canvasBaseLuminance = 0.95f,
            tileLuminanceLookup = lookup,
        )
        val botLum = UncroppedPosterCanvasLayout.computeViewportZoneLuminance(
            tiles = listOf(tile),
            panX = 0f,
            panY = 0f,
            zoneLeft = 0f,
            zoneTop = 800f,
            zoneRight = 1000f,
            zoneBottom = 1000f,
            canvasBaseLuminance = 0.05f,
            tileLuminanceLookup = lookup,
        )
        assertTrue("Top dark half should sample dark luminance ($topLum)", topLum < 0.25f)
        assertTrue("Bottom bright half should sample bright luminance ($botLum)", botLum > 0.85f)
    }

    @Test
    fun timedCenterCore_preservesUncroppedAspectsWhileEchoWallUsesVariedMangaPanels() {
        val inputs = listOf(
            UncroppedPosterInput("b1", 3600, 0.70f),
            UncroppedPosterInput("b2", 1800, 0.68f),
            UncroppedPosterInput("b3", 600, 0.72f),
        )
        val res = UncroppedPosterCanvasLayout.layout(
            items = inputs,
            granularity = StatsGranularity.Week,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            ambientPoolIds = listOf("b1", "b2", "b3", "lib1", "lib2", "lib3", "lib4"),
        )
        // 1. Center timed books remain virtually uncropped (exact native aspect ratio within 4%)
        for (tile in res.macroTiles) {
            val actualAr = tile.width / tile.height
            val relErr = abs(actualAr - tile.aspectRatio) / tile.aspectRatio
            assertTrue(
                "Core timed book ${tile.id} should stay uncropped (actual=$actualAr, nat=${tile.aspectRatio}, err=$relErr)",
                relErr <= 0.04f,
            )
        }
        // 2. Surrounding manga echo pattern uses varied aspect ratios (not uniform identical crops)
        assertTrue("Expected varied manga echo pattern tiles", res.echoPatternTiles.size >= 4)
        val echoAspects = res.echoPatternTiles.map { it.width / it.height }
        val spread = (echoAspects.max() / echoAspects.min().coerceAtLeast(0.01f))
        assertTrue("Surrounding manga panels should vary aspect ratios (spread=$spread, aspects=$echoAspects)", spread >= 1.5f)
    }

    @Test
    fun centerFocusCore_heroIsAlwaysLargestAndNeverEmitsGiantSingletonTail_acrossOneToFortyBooks() {
        val aspects = floatArrayOf(0.66f, 0.70f, 0.72f, 0.75f, 0.68f, 0.80f)
        val vw = 1080f
        val vh = 2400f
        for (n in 1..40) {
            val inputs = (1..n).map { i ->
                UncroppedPosterInput(
                    id = "cf_book_$i",
                    seconds = if (i == 1) 480 else (240 / i).coerceAtLeast(8),
                    aspectRatio = aspects[i % aspects.size],
                )
            }
            for (tier in listOf(StatsGranularity.Week, StatsGranularity.Month, StatsGranularity.Year)) {
                val res = UncroppedPosterCanvasLayout.layout(
                    items = inputs,
                    granularity = tier,
                    viewportWidth = vw,
                    viewportHeight = vh,
                    layoutMode = com.squartor.reader.model.StatsPosterLayoutMode.centerFocus,
                )
                val coreTiles = res.macroTiles
                assertEquals("centerFocus core must contain all $n books once in $tier", n, coreTiles.size)
                val hero = coreTiles.first { it.rank == 0 }
                val heroArea = hero.width.toDouble() * hero.height.toDouble()
                for (t in coreTiles) {
                    val actualAspect = t.width / t.height.coerceAtLeast(1f)
                    val minAspect = if (n == 3) 0.42f else 0.48f
                    assertTrue(
                        "centerFocus tile #${t.rank} must keep portrait aspect (got $actualAspect, ${t.width}x${t.height}) for n=$n tier=$tier",
                        actualAspect in minAspect..1.12f,
                    )
                    if (t.rank > 0) {
                        val area = t.width.toDouble() * t.height.toDouble()
                        assertTrue(
                            "centerFocus hero #0 ($heroArea) must be strictly larger than #${t.rank} ($area) for n=$n tier=$tier",
                            heroArea > area * 1.04,
                        )
                    }
                }
                if (n >= 3) {
                    val last = coreTiles.maxBy { it.rank }
                    val lastArea = last.width.toDouble() * last.height.toDouble()
                    assertTrue(
                        "Smallest-read book #${last.rank} must never exceed 70% of Hero #0 in centerFocus (n=$n, $lastArea vs $heroArea)",
                        lastArea < heroArea * 0.70,
                    )
                }
                val allCellTiles = coreTiles + res.coreNotchEchoTiles
                val sumMacroArea = allCellTiles.sumOf { it.width.toDouble() * it.height.toDouble() }
                val expectedMacroArea = res.macroWidth.toDouble() * res.macroHeight.toDouble()
                assertTrue(
                    "centerFocus macro block (colored + notch echo fillers) must have 0px gaps (n=$n tier=$tier: $sumMacroArea vs $expectedMacroArea)",
                    abs(sumMacroArea - expectedMacroArea) / expectedMacroArea.coerceAtLeast(1.0) < 0.005,
                )
                for (i in allCellTiles.indices) {
                    val a = allCellTiles[i]
                    for (j in i + 1 until allCellTiles.size) {
                        val b = allCellTiles[j]
                        val ox = minOf(a.x + a.width, b.x + b.width) - maxOf(a.x, b.x)
                        val oy = minOf(a.y + a.height, b.y + b.height) - maxOf(a.y, b.y)
                        assertTrue(
                            "centerFocus overlap for n=$n tier=$tier between ${a.id} and ${b.id} (ox=$ox, oy=$oy)",
                            ox <= 0.5f || oy <= 0.5f,
                        )
                    }
                }
                assertEquals(
                    "centerFocus width must stay locked to screen width (even int) without horizontal micro-column cramping (n=$n tier=$tier)",
                    vw,
                    res.macroWidth,
                    2f,
                )
                if (n >= 16) {
                    val clusterAspect = res.macroWidth / res.macroHeight.coerceAtLeast(1f)
                    assertTrue(
                        "Large centerFocus cluster (n=$n tier=$tier) should grow vertically into a phone-friendly portrait rectangle (W/H=$clusterAspect, ${res.macroWidth}x${res.macroHeight})",
                        clusterAspect < 0.92f,
                    )
                }
            }
        }
    }

    @Test
    fun centerFocusCore_proportionalSizingGivesCloseRunnerUpRealAreaShare() {
        // Real scenario: #1 = 51 min (3060s), #2 = 42 min (2520s, 82% of #1), #3 = 30 min, #4..#12 tail
        val inputs = listOf(
            UncroppedPosterInput("b1", 51 * 60, 0.92f),
            UncroppedPosterInput("b2", 42 * 60, 0.72f),
            UncroppedPosterInput("b3", 30 * 60, 0.70f),
            UncroppedPosterInput("b4", 15 * 60, 0.72f),
            UncroppedPosterInput("b5", 9 * 60, 0.71f),
            UncroppedPosterInput("b6", 8 * 60, 0.70f),
            UncroppedPosterInput("b7", 6 * 60, 0.69f),
            UncroppedPosterInput("b8", 5 * 60, 0.72f),
            UncroppedPosterInput("b9", 4 * 60, 0.70f),
            UncroppedPosterInput("b10", 3 * 60, 0.72f),
            UncroppedPosterInput("b11", 2 * 60, 0.70f),
            UncroppedPosterInput("b12", 1 * 60, 0.72f),
        )
        val res = UncroppedPosterCanvasLayout.layout(
            items = inputs,
            granularity = StatsGranularity.Month,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            layoutMode = com.squartor.reader.model.StatsPosterLayoutMode.centerFocus,
        )
        val byId = res.macroTiles.associateBy { it.id }
        val a1 = byId.getValue("b1").let { it.width * it.height }
        val a2 = byId.getValue("b2").let { it.width * it.height }
        val a8 = byId.getValue("b8").let { it.width * it.height }
        val ratio2 = a2 / a1
        assertTrue(
            "42-min runner-up #2 must stay genuinely proportional to 51-min #1 (got ${(ratio2 * 100).toInt()}%, expected 65%..94%)",
            ratio2 in 0.65f..0.94f,
        )
        assertTrue(
            "5-min tail book #8 ($a8) must be clearly smaller than 42-min #2 ($a2)",
            a8 < a2 * 0.55f,
        )
    }

    @Test
    fun centerFocusCore_extremeLongTailSecondsNeverProducesSquashedStrips() {
        // Reproduces real Week screenshot: 51 min hero, 30 min runner-up, medium books, and 4s/3s/1s tail
        val tailDurations = listOf(
            51 * 60, 30 * 60, 12 * 60, 9 * 60, 7 * 60, 6 * 60, 5 * 60, 4 * 60,
            3 * 60, 2 * 60, 95, 70, 55, 42, 35, 28, 22, 18, 15, 12, 9, 7, 5, 4, 3, 2, 1,
        )
        for (n in 6..tailDurations.size) {
            val inputs = (0 until n).map { i ->
                UncroppedPosterInput(
                    id = "tail_$i",
                    seconds = tailDurations[i],
                    aspectRatio = if (i % 3 == 0) 0.72f else 0.70f,
                )
            }
            for (tier in listOf(StatsGranularity.Week, StatsGranularity.Month, StatsGranularity.Year)) {
                val res = UncroppedPosterCanvasLayout.layout(
                    items = inputs,
                    granularity = tier,
                    viewportWidth = 1080f,
                    viewportHeight = 2400f,
                    layoutMode = com.squartor.reader.model.StatsPosterLayoutMode.centerFocus,
                )
                val hero = res.macroTiles.first { it.rank == 0 }
                val heroArea = hero.width * hero.height
                for (t in res.macroTiles) {
                    val aspect = t.width / t.height.coerceAtLeast(1f)
                    assertTrue(
                        "Tail tile #${t.rank} (${t.seconds}s) must never be squashed (aspect=$aspect, ${t.width}x${t.height}, n=$n, tier=$tier)",
                        aspect in 0.48f..1.10f,
                    )
                    if (t.rank > 0) {
                        assertTrue(
                            "Hero must remain largest for n=$n tier=$tier (#${t.rank} area=${t.width * t.height} vs hero=$heroArea)",
                            heroArea > t.width * t.height * 1.03f,
                        )
                    }
                }
            }
        }
    }

    private fun assertViewportFullyPavedZeroOverlap(
        tiles: List<UncroppedPosterTile>,
        panX: Float,
        panY: Float,
        vw: Float,
        vh: Float,
        label: String,
    ) {
        // Check zero overlaps among materialized tiles
        for (i in tiles.indices) {
            val a = tiles[i]
            for (j in i + 1 until tiles.size) {
                val b = tiles[j]
                val ox = minOf(a.x + a.width, b.x + b.width) - maxOf(a.x, b.x)
                val oy = minOf(a.y + a.height, b.y + b.height) - maxOf(a.y, b.y)
                assertTrue(
                    "Overlap in $label between ${a.id} and ${b.id} (ox=$ox, oy=$oy)",
                    ox <= 0.5f || oy <= 0.5f,
                )
            }
        }
        // Check 100.00% viewport area coverage (0px gaps!)
        var covered = 0.0
        for (t in tiles) {
            val sx0 = t.x + panX
            val sy0 = t.y + panY
            val ix = (minOf(sx0 + t.width, vw) - maxOf(sx0, 0f)).coerceAtLeast(0f)
            val iy = (minOf(sy0 + t.height, vh) - maxOf(sy0, 0f)).coerceAtLeast(0f)
            covered += ix.toDouble() * iy.toDouble()
        }
        val total = vw.toDouble() * vh.toDouble()
        assertTrue(
            "Viewport must be 100% paved with 0px gaps ($label, ratio=${covered / total})",
            abs(covered - total) / total < 0.005,
        )
    }
}
