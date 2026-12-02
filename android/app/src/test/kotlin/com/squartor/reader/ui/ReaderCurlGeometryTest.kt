package com.squartor.reader.ui

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.test.junit4.createComposeRule
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.reader.CurlPageGeometry
import com.squartor.reader.ui.reader.ReaderCurlController
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReaderCurlGeometryTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun compute_bottomRightAndTopRightDiagonalDragsRespectSpineBoundWhenLocked() {
        val width = 1080f
        val height = 2400f

        val bottomRight = CurlPageGeometry.compute(
            width = width,
            height = height,
            touchX = -200f,
            touchY = 1850f,
            cornerY = height,
            spineReleaseFraction = 0f,
        )
        assertNotNull(bottomRight)
        bottomRight!!
        assertTrue("Expected bottomRight c.x >= 0f, got ${bottomRight.c.x}", bottomRight.c.x >= -0.05f)
        assertFinite(listOf(bottomRight.a, bottomRight.b, bottomRight.c, bottomRight.e, bottomRight.h, bottomRight.j, bottomRight.k))

        val topRight = CurlPageGeometry.compute(
            width = width,
            height = height,
            touchX = -200f,
            touchY = 520f,
            cornerY = 0f,
            spineReleaseFraction = 0f,
        )
        assertNotNull(topRight)
        topRight!!
        assertTrue("Expected topRight c.x >= 0f, got ${topRight.c.x}", topRight.c.x >= -0.05f)
        assertFinite(listOf(topRight.a, topRight.b, topRight.c, topRight.e, topRight.h, topRight.j, topRight.k))
    }

    @Test
    fun compute_degenerateHorizontalTouchYProducesFinitePoints() {
        val width = 1080f
        val height = 2400f

        val nearBottomCorner = CurlPageGeometry.compute(
            width = width,
            height = height,
            touchX = 620f,
            touchY = height,
            cornerY = height,
            spineReleaseFraction = 0f,
        )
        assertNotNull(nearBottomCorner)
        nearBottomCorner!!
        assertFinite(
            listOf(
                nearBottomCorner.a,
                nearBottomCorner.b,
                nearBottomCorner.c,
                nearBottomCorner.d,
                nearBottomCorner.e,
                nearBottomCorner.f,
                nearBottomCorner.g,
                nearBottomCorner.h,
                nearBottomCorner.i,
                nearBottomCorner.j,
                nearBottomCorner.k,
                nearBottomCorner.eHalf,
                nearBottomCorner.hHalf,
            ),
        )

        val nearTopCorner = CurlPageGeometry.compute(
            width = width,
            height = height,
            touchX = 620f,
            touchY = 0f,
            cornerY = 0f,
            spineReleaseFraction = 0f,
        )
        assertNotNull(nearTopCorner)
        nearTopCorner!!
        assertFinite(
            listOf(
                nearTopCorner.a,
                nearTopCorner.b,
                nearTopCorner.c,
                nearTopCorner.d,
                nearTopCorner.e,
                nearTopCorner.f,
                nearTopCorner.g,
                nearTopCorner.h,
                nearTopCorner.i,
                nearTopCorner.j,
                nearTopCorner.k,
                nearTopCorner.eHalf,
                nearTopCorner.hHalf,
            ),
        )
    }

    @Test
    fun reflectionMatrix_mapsCornerFToAAndFixesFoldLine() {
        val pts = CurlPageGeometry.compute(
            width = 1080f,
            height = 2400f,
            touchX = 560f,
            touchY = 1780f,
            cornerY = 2400f,
            spineReleaseFraction = 0f,
        )
        assertNotNull(pts)
        pts!!

        val matrix = Matrix()
        pts.writeReflectionMatrix(matrix.values)

        val mappedF = matrix.map(pts.f)
        val errFToA = dist(mappedF, pts.a)
        assertTrue("Expected F -> A distance < 0.05f, got $errFToA", errFToA < 0.05f)

        val mappedG = matrix.map(pts.g)
        val errG = dist(mappedG, pts.g)
        assertTrue("Expected G -> G distance < 0.05f, got $errG", errG < 0.05f)

        val mappedE = matrix.map(pts.e)
        val errE = dist(mappedE, pts.e)
        assertTrue("Expected E -> E distance < 0.1f, got $errE", errE < 0.1f)

        val mappedH = matrix.map(pts.h)
        val errH = dist(mappedH, pts.h)
        assertTrue("Expected H -> H distance < 0.1f, got $errH", errH < 0.1f)
    }

    @Test
    fun readingStyle_roundTripsShelfViewBrowseAndTapPageTurn() {
        val legacyRestored = ReadingStyle.fromJson(JSONObject("{}"))
        assertTrue(legacyRestored.tapPageTurnEnabled)
        assertEquals("Grid3", legacyRestored.shelfViewMode)
        assertEquals("PagedFlip", legacyRestored.shelfBrowseMode)
        assertFalse(legacyRestored.statsGroupBySeries)

        val custom = ReadingStyle(
            tapPageTurnEnabled = false,
            shelfViewMode = "ListView",
            shelfBrowseMode = "ContinuousScroll",
            statsGroupBySeries = true,
        )
        val restored = ReadingStyle.fromJson(custom.toJson())
        assertFalse(restored.tapPageTurnEnabled)
        assertEquals("ListView", restored.shelfViewMode)
        assertEquals("ContinuousScroll", restored.shelfBrowseMode)
        assertTrue(restored.statsGroupBySeries)
    }

    @Test
    fun curlController_rapidDragCancelsPreviousSettleWithoutClearingActiveCurl() {
        lateinit var controller: ReaderCurlController
        composeRule.setContent {
            val scope = rememberCoroutineScope()
            val pagerState = remember { PagerState(currentPage = 0, currentPageOffsetFraction = 0f) { 5 } }
            controller = remember(scope, pagerState) {
                ReaderCurlController(scope = scope, pagerState = pagerState).apply {
                    viewportWidth = 1080f
                    viewportHeight = 2400f
                    totalSlots = 5
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.runOnUiThread {
                assertTrue(controller.startInteractiveDrag(forward = true, startOffset = Offset(980f, 1800f), initialTouch = Offset(940f, 1800f)))
                controller.updateInteractiveDrag(Offset(520f, 1720f))
                controller.finishInteractiveDrag(-1200f)
            }
            composeRule.mainClock.advanceTimeBy(64L)

            composeRule.runOnUiThread {
                assertTrue(controller.startInteractiveDrag(forward = true, startOffset = Offset(980f, 1800f), initialTouch = Offset(940f, 1800f)))
                assertEquals(1, controller.curlBaseSlot)
                assertTrue(controller.isCurling)
            }
            composeRule.mainClock.advanceTimeBy(64L)
            composeRule.runOnUiThread {
                assertTrue("Cancelled settle job finally must not clear active second curl", controller.isCurling)
                controller.cancelImmediate()
                assertFalse(controller.isCurling)
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun compute_diagonalSweepTracksFingerXAcrossFullScreenWithoutPushback() {
        val width = 1080f
        val height = 2400f
        val matrix = Matrix()

        for (tx in listOf(800f, 500f, 250f, 50f)) {
            val pts = CurlPageGeometry.compute(
                width = width,
                height = height,
                touchX = tx,
                touchY = 1400f,
                cornerY = height,
                spineReleaseFraction = 0f,
            )
            assertNotNull("Expected non-null curl at touchX=$tx", pts)
            pts!!
            assertTrue("Expected pts.a.x ($tx) without invisible-wall pushback, got ${pts.a.x}", abs(pts.a.x - tx) < 0.05f)
            assertTrue("Expected pts.c.x >= -0.05f at touchX=$tx, got ${pts.c.x}", pts.c.x >= -0.05f)
            assertFinite(listOf(pts.a, pts.b, pts.c, pts.d, pts.e, pts.h, pts.i, pts.j, pts.k))
            pts.writeReflectionMatrix(matrix.values)
            val errFToA = dist(matrix.map(pts.f), pts.a)
            assertTrue("Expected F -> A < 0.05f at touchX=$tx, got $errFToA", errFToA < 0.05f)
        }
    }

    @Test
    fun curlController_midScreenHorizontalSwipeProducesTallFullHeightRoll() {
        lateinit var controller: ReaderCurlController
        composeRule.setContent {
            val scope = rememberCoroutineScope()
            val pagerState = remember { PagerState(currentPage = 1, currentPageOffsetFraction = 0f) { 5 } }
            controller = remember(scope, pagerState) {
                ReaderCurlController(scope = scope, pagerState = pagerState).apply {
                    viewportWidth = 1080f
                    viewportHeight = 2400f
                    totalSlots = 5
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.runOnUiThread {
            assertTrue(
                controller.startInteractiveDrag(
                    forward = true,
                    startOffset = Offset(920f, 1200f),
                    initialTouch = Offset(890f, 1200f),
                ),
            )
            controller.updateInteractiveDrag(Offset(420f, 1200f))
            assertTrue(controller.isCurling)
            assertEquals(420f, controller.touchX, 0.5f)
            val pts = CurlPageGeometry.compute(
                width = 1080f,
                height = 2400f,
                touchX = controller.touchX,
                touchY = controller.touchY,
                cornerY = controller.activeCornerY,
                spineReleaseFraction = controller.spineReleaseFraction,
            )
            assertNotNull(pts)
            pts!!
            assertFinite(listOf(pts.a, pts.b, pts.c, pts.d, pts.e, pts.h, pts.i, pts.j, pts.k))
            assertTrue("Expected tall full-height roll with fold intersection near/above top, got h.y=${pts.h.y}", pts.h.y < 2400f * 0.2f)
            controller.cancelImmediate()
        }
    }

    @Test
    fun curlController_leftToRightPullBackEntersSmoothlyFromLeftEdge() {
        lateinit var controller: ReaderCurlController
        composeRule.setContent {
            val scope = rememberCoroutineScope()
            val pagerState = remember { PagerState(currentPage = 2, currentPageOffsetFraction = 0f) { 5 } }
            controller = remember(scope, pagerState) {
                ReaderCurlController(scope = scope, pagerState = pagerState).apply {
                    viewportWidth = 1080f
                    viewportHeight = 2400f
                    totalSlots = 5
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.runOnUiThread {
            assertTrue(
                controller.startInteractiveDrag(
                    forward = false,
                    startOffset = Offset(90f, 1250f),
                    initialTouch = Offset(130f, 1250f),
                ),
            )
            val startTouchX = controller.touchX
            val startRelease = controller.spineReleaseFraction
            assertTrue("Expected left-edge entry touchX < 0, got $startTouchX", startTouchX < 0f)
            assertTrue("Expected smooth spine release near left edge, got $startRelease", startRelease > 0.7f)

            controller.updateInteractiveDrag(Offset(580f, 1250f))
            assertTrue("Expected touchX to progress right from $startTouchX, got ${controller.touchX}", controller.touchX > 0f)
            assertTrue("Expected spineReleaseFraction to relax smoothly, got ${controller.spineReleaseFraction}", controller.spineReleaseFraction < startRelease)
            controller.cancelImmediate()
        }
    }

    @Test
    fun curlController_tapHeightSelectsTopOrBottomCorner() {
        lateinit var controller: ReaderCurlController
        composeRule.setContent {
            val scope = rememberCoroutineScope()
            val pagerState = remember { PagerState(currentPage = 1, currentPageOffsetFraction = 0f) { 5 } }
            controller = remember(scope, pagerState) {
                ReaderCurlController(scope = scope, pagerState = pagerState).apply {
                    viewportWidth = 1080f
                    viewportHeight = 2400f
                    totalSlots = 5
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.runOnUiThread {
                controller.animateTurn(forward = true, tapYRatio = 0.2f)
                assertEquals(0f, controller.activeCornerY, 0.01f)
                controller.cancelImmediate()

                controller.animateTurn(forward = true, tapYRatio = 0.85f)
                assertEquals(2400f, controller.activeCornerY, 0.01f)
                controller.cancelImmediate()
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun curlController_bookStartAndEndBoundaryRubberBandResistance() {
        lateinit var controller: ReaderCurlController
        composeRule.setContent {
            val scope = rememberCoroutineScope()
            val pagerState = remember { PagerState(currentPage = 0, currentPageOffsetFraction = 0f) { 3 } }
            controller = remember(scope, pagerState) {
                ReaderCurlController(scope = scope, pagerState = pagerState).apply {
                    viewportWidth = 1080f
                    viewportHeight = 2400f
                    totalSlots = 3
                    isAtBookStart = true
                    isAtBookEnd = true
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.runOnUiThread {
                assertTrue(
                    controller.startInteractiveDrag(
                        forward = false,
                        startOffset = Offset(140f, 1200f),
                        initialTouch = Offset(190f, 1200f),
                    ),
                )
                assertTrue(controller.isBoundaryBounce)
                controller.updateInteractiveDrag(Offset(540f, 1200f))
                assertTrue("Expected positive overscroll at book start, got ${controller.boundaryOverscrollX}", controller.boundaryOverscrollX > 0f)
                controller.finishInteractiveDrag(400f)
            }
            composeRule.mainClock.advanceTimeBy(320L)
            composeRule.runOnUiThread {
                assertFalse(controller.isBoundaryBounce)
                assertEquals(0f, controller.boundaryOverscrollX, 0.05f)
                assertEquals(0, controller.currentSlot)

                controller.snapToSlot(2)
                assertTrue(
                    controller.startInteractiveDrag(
                        forward = true,
                        startOffset = Offset(940f, 1600f),
                        initialTouch = Offset(890f, 1600f),
                    ),
                )
                assertTrue(controller.isBoundaryBounce)
                assertTrue(controller.isCurling)
                controller.updateInteractiveDrag(Offset(320f, 1600f))
                assertTrue("Expected damped rubber-band tip > 0.80w, got ${controller.touchX}", controller.touchX > 1080f * 0.80f)
                controller.finishInteractiveDrag(-600f)
            }
            composeRule.mainClock.advanceTimeBy(420L)
            composeRule.runOnUiThread {
                assertFalse(controller.isCurling)
                assertFalse(controller.isBoundaryBounce)
                assertEquals(2, controller.currentSlot)
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun curlController_releaseGlidesCalmlyWithoutInstantFlyOut() {
        lateinit var controller: ReaderCurlController
        composeRule.setContent {
            val scope = rememberCoroutineScope()
            val pagerState = remember { PagerState(currentPage = 0, currentPageOffsetFraction = 0f) { 4 } }
            controller = remember(scope, pagerState) {
                ReaderCurlController(scope = scope, pagerState = pagerState).apply {
                    viewportWidth = 1080f
                    viewportHeight = 2400f
                    totalSlots = 4
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.runOnUiThread {
                assertTrue(
                    controller.startInteractiveDrag(
                        forward = true,
                        startOffset = Offset(940f, 1350f),
                        initialTouch = Offset(900f, 1350f),
                    ),
                )
                controller.updateInteractiveDrag(Offset(540f, 1350f))
                controller.finishInteractiveDrag(-1200f)
            }
            composeRule.mainClock.advanceTimeBy(100L)
            composeRule.runOnUiThread {
                assertTrue("Expected curl still visibly gliding 100ms after release", controller.isCurling)
                assertTrue(
                    "Expected touchX > -0.35w (calm glide, no instant fly-out), got ${controller.touchX}",
                    controller.touchX > -1080f * 0.35f,
                )
            }
            composeRule.mainClock.advanceTimeBy(460L)
            composeRule.runOnUiThread {
                assertFalse("Expected curl finished settling after 560ms", controller.isCurling)
                assertEquals(1, controller.currentSlot)
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    private fun dist(p: Offset, q: Offset): Float = hypot(p.x - q.x, p.y - q.y)

    private fun assertFinite(offsets: List<Offset>) {
        offsets.forEach { pt ->
            assertTrue("Non-finite point $pt", pt.x.isFinite() && pt.y.isFinite())
        }
    }
}
