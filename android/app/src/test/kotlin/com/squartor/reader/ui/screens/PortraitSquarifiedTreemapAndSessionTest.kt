package com.squartor.reader.ui.screens

import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReadingSession
import com.squartor.reader.model.ReadingSessionSource
import com.squartor.reader.model.ReadingTimerPolicy
import com.squartor.reader.ui.state.ActiveReadingSessionTracker
import java.time.LocalDateTime
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortraitSquarifiedTreemapAndSessionTest {

    @Test
    fun treemap_handlesZeroOneTwoItemsCleanly() {
        assertTrue(PortraitSquarifiedTreemap.layout(emptyList(), 360f, 480f).isEmpty())

        val single = PortraitSquarifiedTreemap.layout(
            items = listOf(CoverTreemapInput("b1", 3600)),
            width = 360f,
            height = 480f,
        )
        assertEquals(1, single.size)
        assertEquals(0f, single[0].x, 0.01f)
        assertEquals(0f, single[0].y, 0.01f)
        assertEquals(360f, single[0].width, 0.01f)
        assertEquals(480f, single[0].height, 0.01f)
        assertEquals(1f, single[0].share, 0.001f)

        val pair = PortraitSquarifiedTreemap.layout(
            items = listOf(
                CoverTreemapInput("b1", 7200),
                CoverTreemapInput("b2", 1800),
            ),
            width = 360f,
            height = 480f,
        )
        assertEquals(2, pair.size)
        val area1 = pair[0].width * pair[0].height
        val area2 = pair[1].width * pair[1].height
        assertTrue("Longer read book must have strictly larger area", area1 > area2)
        assertEquals(360f * 480f, area1 + area2, 2.0f)
    }

    @Test
    fun treemap_fillsFrameWithoutOverlapAndMonotonicArea() {
        val inputs = listOf(
            CoverTreemapInput("book_a", 14_400),
            CoverTreemapInput("book_b", 7_200),
            CoverTreemapInput("book_c", 3_600),
            CoverTreemapInput("book_d", 1_800),
            CoverTreemapInput("book_e", 900),
            CoverTreemapInput("book_f", 450),
        )
        val width = 376f
        val height = 490f
        val tiles = PortraitSquarifiedTreemap.layout(inputs, width, height, minTilePx = 40f)
        assertEquals(inputs.size, tiles.size)

        var totalArea = 0f
        for (i in tiles.indices) {
            val a = tiles[i]
            assertTrue(a.x >= -0.01f && a.y >= -0.01f)
            assertTrue(a.x + a.width <= width + 0.5f)
            assertTrue(a.y + a.height <= height + 0.5f)
            assertTrue(a.width > 0f && a.height > 0f)
            totalArea += a.width * a.height

            for (j in i + 1 until tiles.size) {
                val b = tiles[j]
                val overlapX = minOf(a.x + a.width, b.x + b.width) - maxOf(a.x, b.x)
                val overlapY = minOf(a.y + a.height, b.y + b.height) - maxOf(a.y, b.y)
                assertTrue(
                    "Tiles ${a.id} and ${b.id} must not overlap",
                    overlapX <= 0.5f || overlapY <= 0.5f,
                )
            }
        }
        assertEquals(width * height, totalArea, width * height * 0.01f)

        // Monotonicity: tile areas follow reading time descending order
        val areaById = tiles.associate { it.id to (it.width * it.height) }
        assertTrue(areaById["book_a"]!! > areaById["book_b"]!!)
        assertTrue(areaById["book_b"]!! > areaById["book_c"]!!)
        assertTrue(areaById["book_c"]!! > areaById["book_d"]!!)
    }

    @Test
    fun treemap_foldsOverflowBeyondMaxVisibleOrMinTileSize() {
        val inputs = (1..18).map { i ->
            CoverTreemapInput("b$i", (20 - i) * 300)
        }
        val tiles = PortraitSquarifiedTreemap.layout(
            items = inputs,
            width = 360f,
            height = 460f,
            maxVisibleTiles = 12,
            minTilePx = 46f,
        )
        assertTrue(tiles.size <= 12)
        val overflow = tiles.firstOrNull { it.isOverflow }
        assertNotNull("Expected +N overflow tile for 18 books", overflow)
        assertTrue(overflow!!.overflowIds.size >= 6)
        assertEquals(TREEMAP_OVERFLOW_TILE_ID, overflow.id)
    }

    @Test
    fun readingSession_jsonlRoundTripAndIdlePolicy() {
        val session = ReadingSession(
            bookId = "book-42",
            startEpochMs = 1_763_000_000_000L,
            endEpochMs = 1_763_000_010_000L,
            durationSec = 10,
            source = ReadingSessionSource.LISTEN,
        )
        val parsed = ReadingSession.fromJsonLine(session.toJsonLine())
        assertEquals(session, parsed)
        assertNull(ReadingSession.fromJsonLine("   "))
        assertNull(ReadingSession.fromJsonLine("{not valid json"))

        assertTrue(ReadingTimerPolicy.isActiveAt(nowElapsedMs = 100_000L, lastActivityElapsedMs = 50_000L))
        assertFalse(ReadingTimerPolicy.isActiveAt(nowElapsedMs = 200_000L, lastActivityElapsedMs = 100_000L))
    }

    @Test
    fun bookEntry_startedAndFinishedTimestampsRoundTripAndLegacyFallback() {
        val book = BookEntry(
            id = "b-time",
            title = "魔女之旅",
            author = "白石定规",
            format = BookFormat.epub,
            bookDir = "/tmp/b-time",
            sourcePath = "/tmp/b-time.epub",
            importedAtMillis = 1_700_000_000_000L,
            chapters = emptyList(),
            startedAtMillis = 1_700_000_100_000L,
            finishedAtMillis = 1_700_000_900_000L,
        )
        val json = book.toJson()
        val decoded = BookEntry.fromJson(json)
        assertNotNull(decoded.startedAtMillis)
        assertNotNull(decoded.finishedAtMillis)

        val legacyJson = JSONObject(json.toString()).apply {
            remove("startedAt")
            remove("finishedAt")
        }
        val legacyDecoded = BookEntry.fromJson(legacyJson)
        assertNull(legacyDecoded.startedAtMillis)
        assertNull(legacyDecoded.finishedAtMillis)
    }

    @Test
    fun bentoPosterWall_hasZeroHolesZeroOverlapsAndFullHeightAcrossOneToFortyBooks() {
        val width = 360f
        val minHeight = 800f
        for (n in 1..40) {
            val inputs = (1..n).map { i ->
                BentoPosterInput("book_$i", ((n + 2 - i) * (n + 2 - i)) * 30)
            }
            val result = BentoPosterWallLayout.layout(
                items = inputs,
                containerWidth = width,
                minContainerHeight = minHeight,
            )
            assertEquals("All $n books must be placed on the poster wall", n, result.tiles.size)
            assertTrue("Wall height must fill at least full screen for n=$n", result.totalHeight >= minHeight - 0.5f)
            assertTrue(result.totalRows >= 1)

            // Verify every cell in [0 until totalRows] x [0 until 4] is covered EXACTLY once (0 holes, 0 overlaps)
            val grid = Array(result.totalRows) { IntArray(BentoPosterWallLayout.GRID_COLS) }
            for (tile in result.tiles) {
                assertTrue(tile.col >= 0 && tile.col + tile.colSpan <= BentoPosterWallLayout.GRID_COLS)
                assertTrue(tile.row >= 0 && tile.row + tile.rowSpan <= result.totalRows)
                for (r in tile.row until tile.row + tile.rowSpan) {
                    for (c in tile.col until tile.col + tile.colSpan) {
                        grid[r][c]++
                        assertEquals("Overlap at n=$n ($r,$c)", 1, grid[r][c])
                    }
                }
            }
            for (r in 0 until result.totalRows) {
                for (c in 0 until BentoPosterWallLayout.GRID_COLS) {
                    assertEquals("Hole found at n=$n ($r,$c)", 1, grid[r][c])
                }
            }
            // Top-read book must have the largest (or tied-largest) area
            val topArea = result.tiles.first { it.id == "book_1" }.let { it.colSpan * it.rowSpan }
            val maxArea = result.tiles.maxOf { it.colSpan * it.rowSpan }
            assertEquals("Top-read book must own max span area for n=$n", maxArea, topArea)
        }
    }

    @Test
    fun midnightRollover_computesExactMillisUntilNextLocalMidnight() {
        assertEquals(
            500L,
            computeMillisUntilNextMidnight(LocalDateTime.of(2026, 11, 25, 23, 59, 59, 500_000_000)),
        )
        assertEquals(
            60_000L,
            computeMillisUntilNextMidnight(LocalDateTime.of(2026, 11, 25, 23, 59, 0, 0)),
        )
        assertEquals(
            12L * 3600L * 1000L,
            computeMillisUntilNextMidnight(LocalDateTime.of(2026, 11, 25, 12, 0, 0, 0)),
        )
        assertEquals(
            24L * 3600L * 1000L,
            computeMillisUntilNextMidnight(LocalDateTime.of(2026, 11, 25, 0, 0, 0, 0)),
        )
        assertEquals(
            1_750L,
            computeMillisUntilNextMidnight(LocalDateTime.of(2026, 12, 31, 23, 59, 58, 250_000_000)),
        )
    }

    @Test
    fun activeReadingTracker_flushesShortUnderTenSecondSessionWithoutDoubleCounting() {
        val tracker = ActiveReadingSessionTracker(flushIntervalSec = ReadingTimerPolicy.FLUSH_INTERVAL_SEC)
        val baseEpoch = 1_700_000_000_000L
        assertNull(tracker.beginOrResume("book_short", nowElapsedMs = 10_000L, nowEpochMs = baseEpoch))

        assertNull(tracker.advance(nowElapsedMs = 11_000L, nowEpochMs = baseEpoch + 1_000L, isUserActive = true))
        assertNull(tracker.advance(nowElapsedMs = 12_000L, nowEpochMs = baseEpoch + 2_000L, isUserActive = true))
        assertNull(tracker.advance(nowElapsedMs = 13_400L, nowEpochMs = baseEpoch + 3_400L, isUserActive = true))

        // Pause flush emits 3 whole seconds and retains 400ms remainder
        val pauseSlice = tracker.flush(
            nowElapsedMs = 13_400L,
            nowEpochMs = baseEpoch + 3_400L,
            isUserActive = true,
            endSession = false,
        )
        assertNotNull(pauseSlice)
        assertEquals("book_short", pauseSlice!!.bookId)
        assertEquals(3, pauseSlice.durationSec)
        assertEquals(ReadingSessionSource.READ, pauseSlice.source)

        // Immediate second flush at the same timestamp must not double-count
        assertNull(
            tracker.flush(
                nowElapsedMs = 13_400L,
                nowEpochMs = baseEpoch + 3_400L,
                isUserActive = false,
                endSession = false,
            ),
        )

        // Additional 700ms active reading combines with retained 400ms = 1.1s -> emits 1s on endSession
        val closeSlice = tracker.flush(
            nowElapsedMs = 14_100L,
            nowEpochMs = baseEpoch + 4_100L,
            isUserActive = true,
            endSession = true,
        )
        assertNotNull(closeSlice)
        assertEquals(1, closeSlice!!.durationSec)

        // After endSession, further flushes return null
        assertNull(
            tracker.flush(
                nowElapsedMs = 16_000L,
                nowEpochMs = baseEpoch + 6_000L,
                isUserActive = true,
                endSession = true,
            ),
        )
    }

    @Test
    fun activeReadingTracker_periodicFlushRetainsRemainderAndHandlesIdleAndBookSwitch() {
        val tracker = ActiveReadingSessionTracker(flushIntervalSec = 10)
        val baseEpoch = 1_700_000_100_000L
        assertNull(tracker.beginOrResume("book_a", nowElapsedMs = 0L, nowEpochMs = baseEpoch))

        // Accumulate 10.6s in 2s/2.6s chunks -> triggers 10s periodic flush, keeps 600ms remainder
        assertNull(tracker.advance(3_000L, baseEpoch + 3_000L, isUserActive = true))
        assertNull(tracker.advance(6_000L, baseEpoch + 6_000L, isUserActive = true))
        assertNull(tracker.advance(9_000L, baseEpoch + 9_000L, isUserActive = true))
        val firstPeriodic = tracker.advance(10_600L, baseEpoch + 10_600L, isUserActive = true)
        assertNotNull(firstPeriodic)
        assertEquals(10, firstPeriodic!!.durationSec)

        // Next 9.5s + 600ms remainder = 10.1s -> triggers second 10s periodic flush
        assertNull(tracker.advance(15_600L, baseEpoch + 15_600L, isUserActive = true))
        val secondPeriodic = tracker.advance(20_100L, baseEpoch + 20_100L, isUserActive = true)
        assertNotNull(secondPeriodic)
        assertEquals(10, secondPeriodic!!.durationSec)

        // Accumulate 4.2s then go idle -> emits 4s immediately
        assertNull(tracker.advance(24_300L, baseEpoch + 24_300L, isUserActive = true))
        val idleSlice = tracker.advance(25_300L, baseEpoch + 25_300L, isUserActive = false)
        assertNotNull(idleSlice)
        assertEquals(4, idleSlice!!.durationSec)

        // Resume 3.5s on book_a, then switch to book_b -> book_a's 3s is flushed cleanly
        assertNull(tracker.advance(28_800L, baseEpoch + 28_800L, isUserActive = true))
        val switchFlush = tracker.beginOrResume("book_b", nowElapsedMs = 28_800L, nowEpochMs = baseEpoch + 28_800L)
        assertNotNull(switchFlush)
        assertEquals("book_a", switchFlush!!.bookId)
        assertEquals(3, switchFlush.durationSec)
    }

    @Test
    fun activeReadingTracker_clampsClockJumpAndRemainsThreadSafe() {
        val tracker = ActiveReadingSessionTracker(flushIntervalSec = 10)
        val baseEpoch = 1_700_000_200_000L
        tracker.beginOrResume("book_jump", nowElapsedMs = 1_000L, nowEpochMs = baseEpoch)
        // A 60s single gap (e.g. device sleep) is clamped to MAX_SINGLE_DELTA_MS (10s)
        val jumped = tracker.advance(61_000L, baseEpoch + 60_000L, isUserActive = true)
        assertNotNull(jumped)
        assertEquals(10, jumped!!.durationSec)

        // Out-of-order earlier timestamp must NEVER roll back lastTickElapsedMs or double-count
        assertNull(tracker.advance(55_000L, baseEpoch + 54_000L, isUserActive = true))
        val afterOutOfOrder = tracker.flush(63_000L, baseEpoch + 62_000L, isUserActive = true, endSession = true)
        assertNotNull(afterOutOfOrder)
        assertEquals(2, afterOutOfOrder!!.durationSec)

        val concurrentTracker = ActiveReadingSessionTracker(flushIntervalSec = 10)
        concurrentTracker.beginOrResume("book_sync", nowElapsedMs = 0L, nowEpochMs = baseEpoch)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val workerA = Callable {
                var sum = 0
                for (i in 1..100) {
                    val t = i * 500L
                    concurrentTracker.advance(t, baseEpoch + t, isUserActive = true)?.let { sum += it.durationSec }
                }
                sum
            }
            val workerB = Callable {
                var sum = 0
                for (i in 1..100) {
                    val t = i * 500L
                    concurrentTracker.flush(t, baseEpoch + t, isUserActive = true, endSession = false)?.let {
                        sum += it.durationSec
                    }
                }
                sum
            }
            val fA = pool.submit(workerA)
            val fB = pool.submit(workerB)
            val sumA = fA.get()
            val sumB = fB.get()
            val finalFlush = concurrentTracker.flush(50_000L, baseEpoch + 50_000L, isUserActive = true, endSession = true)
            val totalSec = sumA + sumB + (finalFlush?.durationSec ?: 0)
            assertEquals("Concurrent advance/flush with out-of-order timestamps must total exactly 50s", 50, totalSec)
        } finally {
            pool.shutdownNow()
        }
    }
}
