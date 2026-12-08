package com.squartor.reader.ui.screens

import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfVerticalPageFlipPhysicsTest {

    @Test
    fun resolveTarget_quickFlickAdvancesOnePageAndRespectsBounds() {
        assertEquals(
            1,
            resolveVerticalPageFlipTarget(
                dragStartPos = 0f,
                curPos = 0.08f,
                vPages = 2.2f,
                maxPageIndex = 4,
            ),
        )
        assertEquals(
            0,
            resolveVerticalPageFlipTarget(
                dragStartPos = 0f,
                curPos = -0.06f,
                vPages = -3.0f,
                maxPageIndex = 4,
            ),
        )
        assertEquals(
            4,
            resolveVerticalPageFlipTarget(
                dragStartPos = 4f,
                curPos = 4.06f,
                vPages = 3.0f,
                maxPageIndex = 4,
            ),
        )
    }

    @Test
    fun resolveTarget_dragPastThresholdThenFlickBackCancelsCleanly() {
        // Dragged 25% toward page 1, then reversed and flicked back down -> stay on page 0.
        assertEquals(
            0,
            resolveVerticalPageFlipTarget(
                dragStartPos = 0f,
                curPos = 0.25f,
                vPages = -1.6f,
                maxPageIndex = 4,
            ),
        )
        // Starting on page 1, dragged up to 1.25 then pulled back to 1.10 with downward flick -> cancel to page 1 (not 0).
        assertEquals(
            1,
            resolveVerticalPageFlipTarget(
                dragStartPos = 1f,
                curPos = 1.10f,
                vPages = -1.8f,
                maxPageIndex = 4,
            ),
        )
        // Starting on page 2, dragged down to 1.75 then reversed upward -> cancel back to page 2.
        assertEquals(
            2,
            resolveVerticalPageFlipTarget(
                dragStartPos = 2f,
                curPos = 1.75f,
                vPages = 1.6f,
                maxPageIndex = 4,
            ),
        )
    }

    @Test
    fun resolveTarget_midFlightInterruptionNeverReversesUnexpectedly() {
        // Interrupted 0 -> 1 flight at 0.60, gently nudged up to 0.72 -> lands on page 1 (not back to 0).
        assertEquals(
            1,
            resolveVerticalPageFlipTarget(
                dragStartPos = 0.60f,
                curPos = 0.72f,
                vPages = 0.2f,
                maxPageIndex = 4,
            ),
        )
        // Interrupted 0 -> 1 flight at 0.60, flicked up again -> rapid chains smoothly to page 2.
        assertEquals(
            2,
            resolveVerticalPageFlipTarget(
                dragStartPos = 0.60f,
                curPos = 0.68f,
                vPages = 2.4f,
                maxPageIndex = 4,
            ),
        )
    }

    @Test
    fun resolveTarget_longDragBeyondHalfPageLandsNaturally() {
        // Dragged 0.65 pages and released gently -> lands on page 1.
        assertEquals(
            1,
            resolveVerticalPageFlipTarget(
                dragStartPos = 0f,
                curPos = 0.65f,
                vPages = 0.1f,
                maxPageIndex = 4,
            ),
        )
        // Dragged 0.65 pages and flicked back down -> returns to page 0.
        assertEquals(
            0,
            resolveVerticalPageFlipTarget(
                dragStartPos = 0f,
                curPos = 0.65f,
                vPages = -1.4f,
                maxPageIndex = 4,
            ),
        )
        // Dragged 1.35 pages and flicked up -> lands on page 2.
        assertEquals(
            2,
            resolveVerticalPageFlipTarget(
                dragStartPos = 0f,
                curPos = 1.35f,
                vPages = 1.4f,
                maxPageIndex = 4,
            ),
        )
    }

    @Test
    fun launchVelocity_neverExceedsCriticallyDampedZeroOvershootCeiling() {
        val stiffness = VERTICAL_PAGE_FLIP_SPRING_STIFFNESS
        val omegaN = sqrt(stiffness)
        // Dragged 88% of page (remaining = 0.12) with a fast flick (v = 5.5 pages/s).
        val curPos = 0.88f
        val target = 1
        val v = computeVerticalPageFlipLaunchVelocity(
            rawPos = curPos,
            curPos = curPos,
            targetPage = target,
            maxPageIndex = 4,
            vPages = 5.5f,
            useTanhOverscroll = true,
            stiffness = stiffness,
        )
        val remaining = target - curPos
        assertTrue("Expected positive inward velocity, got $v", v > 0f)
        assertTrue(
            "Launch velocity $v must not exceed zero-overshoot ceiling ${omegaN * remaining}",
            v <= omegaN * remaining + 1e-4f,
        )
    }

    @Test
    fun launchVelocity_boundaryWallReleasePreventsSlingshot() {
        // At top edge (page 0), user pulled down past boundary with a hard -5 pages/s flick.
        val v = computeVerticalPageFlipLaunchVelocity(
            rawPos = -0.30f,
            curPos = -0.12f,
            targetPage = 0,
            maxPageIndex = 4,
            vPages = -5.0f,
            useTanhOverscroll = true,
        )
        assertTrue("Boundary outward velocity must be heavily damped, got $v", abs(v) <= 0.35f + 1e-4f)
    }

    @Test
    fun liftIdleDecay_zerosStaleVelocityAfterFingerPause() {
        assertEquals(2.5f, applyVerticalPageFlipLiftIdleDecay(2.5f, 12L), 1e-4f)
        val mid = applyVerticalPageFlipLiftIdleDecay(2.5f, 58L)
        assertTrue("Mid-pause velocity $mid should taper smoothly between 0 and 2.5", mid in 0.5f..2.0f)
        assertEquals(0f, applyVerticalPageFlipLiftIdleDecay(2.5f, 95L), 1e-4f)
    }
}
