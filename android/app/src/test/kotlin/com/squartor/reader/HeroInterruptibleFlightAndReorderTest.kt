package com.squartor.reader

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeroInterruptibleFlightAndReorderTest {

    @Test
    fun newDetailCoversClosingReaderButStaysUnderDock() {
        val newDetail = detailOverlayZIndex(readerClosing = true, parentLaunchId = 0L, launchId = 22L)
        assertTrue(newDetail > 65.5f && newDetail < 66f)
        assertEquals(newDetail, detailOverlayZIndex(true, 21L, 22L), 0f)
    }

    @Test
    fun readerStaysAboveItsOwnDetailDuringOpenAndReturn() {
        assertTrue(detailOverlayZIndex(false, 0L, 22L) < 65.5f)
        assertTrue(detailOverlayZIndex(true, 22L, 22L) < 65.5f)
        assertTrue(detailOverlayZIndex(true, 22L, 0L) < 65.5f)
    }

    @Test
    fun heroMotionSpec_preservesImperceptibleLandingThresholdsAndStiffnesses() {
        assertEquals(0.002f, HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD, 0.0001f)
        assertEquals(0.002f, HeroMotionSpec.BACKDROP_VISIBILITY_THRESHOLD, 0.0001f)
        assertEquals(0.998f, HeroMotionSpec.FULLY_EXPANDED_THRESHOLD, 0.0001f)
        assertEquals(0.008f, HeroMotionSpec.LOGICAL_UNFREEZE_THRESHOLD, 0.0001f)
        assertEquals(230f, HeroMotionSpec.OPEN_X_STIFFNESS, 0.001f)
        assertEquals(280f, HeroMotionSpec.CLOSE_X_STIFFNESS, 0.001f)
        assertEquals(680f, HeroMotionSpec.SERIES_ACCEL_CLOSE_STIFFNESS, 0.001f)
        assertEquals(3_000L, HeroMotionSpec.MISCLICK_DWELL_THRESHOLD_MS)
        assertEquals(400L, HeroMotionSpec.DEFERRED_REORDER_IDLE_MS)
        assertEquals(2, HeroMotionSpec.MAX_RETIRING_HERO_FLIGHTS)
    }

    @Test
    fun misclickGuard_requiresThreeSecondDwellOrRealPageTurn() {
        assertFalse(HeroMotionSpec.shouldCommitLastReadTimestamp(dwellMs = 0L, pageTurns = 0))
        assertFalse(HeroMotionSpec.shouldCommitLastReadTimestamp(dwellMs = 2_999L, pageTurns = 0))
        assertTrue(HeroMotionSpec.shouldCommitLastReadTimestamp(dwellMs = 3_000L, pageTurns = 0))
        assertTrue(HeroMotionSpec.shouldCommitLastReadTimestamp(dwellMs = 5_000L, pageTurns = 0))
        assertTrue(HeroMotionSpec.shouldCommitLastReadTimestamp(dwellMs = 400L, pageTurns = 1))
        assertTrue(HeroMotionSpec.shouldCommitLastReadTimestamp(dwellMs = 0L, pageTurns = 2))
    }

    @Test
    fun computeRetiringTabSlideOffsetPx_glidesOneToOneWithOriginTabForwardAndBackward() {
        val w = 1080f

        // Resting (not transitioning) -> zero horizontal offset
        assertEquals(0f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(0, false, 0, 1, 0.5f, w), 0.01f)

        // Forward slide Tab 0 -> Tab 1 (dir = +1):
        // originTab = 0 (fromTab) slides left from 0 -> -540 -> -1080
        assertEquals(0f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(0, true, 0, 1, 0f, w), 0.01f)
        assertEquals(-540f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(0, true, 0, 1, 0.5f, w), 0.01f)
        assertEquals(-1080f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(0, true, 0, 1, 1f, w), 0.01f)
        // originTab = 1 (toTab) slides in from right +1080 -> +540 -> 0
        assertEquals(1080f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(1, true, 0, 1, 0f, w), 0.01f)
        assertEquals(540f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(1, true, 0, 1, 0.5f, w), 0.01f)
        assertEquals(0f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(1, true, 0, 1, 1f, w), 0.01f)

        // Backward slide Tab 2 -> Tab 1 (dir = -1):
        // originTab = 2 (fromTab) slides right from 0 -> +540 -> +1080
        assertEquals(0f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(2, true, 2, 1, 0f, w), 0.01f)
        assertEquals(540f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(2, true, 2, 1, 0.5f, w), 0.01f)
        assertEquals(1080f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(2, true, 2, 1, 1f, w), 0.01f)
        // originTab = 1 (toTab) slides in from left -1080 -> -540 -> 0
        assertEquals(-1080f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(1, true, 2, 1, 0f, w), 0.01f)
        assertEquals(-540f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(1, true, 2, 1, 0.5f, w), 0.01f)
        assertEquals(0f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(1, true, 2, 1, 1f, w), 0.01f)

        // Unrelated origin tab stays offscreen
        assertEquals(-1080f, HeroMotionSpec.computeRetiringTabSlideOffsetPx(0, true, 1, 2, 0.5f, w), 0.01f)
    }

    @Test
    fun retiringFlightPoolCap_evictsOldestBeyondMaxCapTwo() {
        val pool = mutableListOf<String>()
        assertTrue(HeroMotionSpec.addWithMaxCap(pool, "flight_1").isEmpty())
        assertTrue(HeroMotionSpec.addWithMaxCap(pool, "flight_2").isEmpty())
        assertEquals(listOf("flight_1", "flight_2"), pool)

        val evicted = HeroMotionSpec.addWithMaxCap(pool, "flight_3")
        assertEquals(listOf("flight_1"), evicted)
        assertEquals(listOf("flight_2", "flight_3"), pool)
        assertEquals(HeroMotionSpec.MAX_RETIRING_HERO_FLIGHTS, pool.size)
    }

    @Test
    fun resolveHeroStartCornerPx_matchesCanonicalSlotRadii() {
        val density = Density(density = 3f, fontScale = 1f)
        val rect = Rect(0f, 0f, 300f, 420f)
        assertEquals(30f, HeroMotionSpec.resolveHeroStartCornerPx(HeroLandingSlotKind.ShelfGrid3, rect, density), 0.01f)
        assertEquals(39f, HeroMotionSpec.resolveHeroStartCornerPx(HeroLandingSlotKind.ReadingNowHero, rect, density), 0.01f)
        assertEquals(0f, HeroMotionSpec.resolveHeroStartCornerPx(HeroLandingSlotKind.StatsPosterTile, rect, density), 0.01f)
        assertEquals(54f, HeroMotionSpec.resolveHeroStartCornerPx(HeroLandingSlotKind.AnnotationCard, rect, density), 0.01f)
    }
}
