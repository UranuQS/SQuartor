package com.squartor.reader.ui

import androidx.compose.ui.geometry.Rect
import com.squartor.reader.ui.glass.LiquidGlassPopupDriver
import com.squartor.reader.ui.glass.LiquidGlassPopupOpening
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LiquidGlassPopupPhysicsTest {
    private val density = 2.625f
    private val topRightAnchor = Rect(
        left = 880f,
        top = 120f,
        right = 1044f,
        bottom = 236f,
    )
    private val topRightMenuTarget = Rect(
        left = 510f,
        top = 120f,
        right = 1044f,
        bottom = 780f,
    )
    private val bottomMiniDockAnchor = Rect(
        left = 252f,
        top = 2010f,
        right = 828f,
        bottom = 2126f,
    )
    private val bottomStretchTarget = Rect(
        left = 309f,
        top = 1320f,
        right = 771f,
        bottom = 1984f,
    )

    @Test
    fun growOpening_matchesGlasmioDualLobeMorph_andSettlesAtTargetAndAnchor() {
        val driver = LiquidGlassPopupDriver(opening = LiquidGlassPopupOpening.Grow, initiallyOpen = false)
        val anchorCornerPx = 22f * density
        val panelCornerPx = 24f * density

        // Frame 0: sourceLobe matches resting anchor 1:1, incoming droplet tucked inside anchor
        val f0 = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
        assertTrue("Glasmio Grow must expose dual-lobe sourceLobe on Frame 0", f0.hasAnchorBody)
        assertTrue("Glasmio Grow must enable opposing-gradient SDF union", f0.useOpposingGradientUnion)
        assertTrue("Glasmio Grow must scale content with live bounds", f0.contentUsesLiveBoundsScale)
        assertEquals(topRightAnchor.left, f0.anchorBodyRect.left, 0.5f)
        assertEquals(topRightAnchor.top, f0.anchorBodyRect.top, 0.5f)
        assertEquals(topRightAnchor.right, f0.anchorBodyRect.right, 0.5f)
        assertEquals(topRightAnchor.bottom, f0.anchorBodyRect.bottom, 0.5f)
        assertEquals(0f, f0.contentAlpha, 0.001f)
        assertEquals(1f, f0.anchorLabelAlpha, 0.001f)
        assertEquals("Frame 0 transitionOptics must gate morph lens to 0", 0f, f0.morphLensHeightPx, 0.001f)

        driver.requestGoal(goalOpen = true)
        var sawDualLobeSmoothing = false
        var sawOverRoundedDroplet = false
        var sawPortalZoom = false
        var sawDynamicLensPulse = false
        var sawOutgoingBuriedAtEnd = false
        var elapsedSec = 0f
        val dt = 1f / 120f
        var steps = 0
        while (driver.isMoving && steps < 400) {
            driver.step(
                rawDtSec = dt,
                goalOpen = true,
                instant = false,
                itemCount = 5,
                anchorRect = topRightAnchor,
                targetRect = topRightMenuTarget,
                density = density,
                panelRadiusPx = panelCornerPx,
            )
            elapsedSec += dt
            steps++
            val snap = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
            assertTrue("Panel width must stay positive", snap.panelRect.width >= 1f)
            assertTrue("Panel height must stay positive", snap.panelRect.height >= 1f)
            assertEquals("Pure crystal glass must emit zero milky fog bloom", 0f, snap.openGlow, 0.001f)
            if (snap.hasAnchorBody && snap.neckBlendPx > 12f) {
                sawDualLobeSmoothing = true
            }
            if (snap.openProgress in 0.15f..0.60f && snap.panelRadiusXPx > panelCornerPx * 1.1f) {
                sawOverRoundedDroplet = true
            }
            if (snap.contentAlpha > 0.05f && snap.contentZoom > 1.05f) {
                sawPortalZoom = true
            }
            if (snap.morphLensHeightPx > 5f) {
                sawDynamicLensPulse = true
            }
            if (!snap.hasAnchorBody) {
                sawOutgoingBuriedAtEnd = true
            }
        }

        assertFalse("Glasmio Grow open should settle cleanly (elapsed=${elapsedSec}s)", driver.isMoving)
        assertTrue("Glasmio Grow must join sourceLobe + bounds via smoothing", sawDualLobeSmoothing)
        assertTrue("Glasmio Grow must over-round corners during ejection before CorrectionDelay", sawOverRoundedDroplet)
        assertTrue("Glasmio Grow must apply portal zoom while focusing content in", sawPortalZoom)
        assertTrue("Glasmio Grow must pulse real refraction lens depth mid-flight", sawDynamicLensPulse)
        assertTrue("Glasmio Grow must cull buried sourceLobe once menu expands over it", sawOutgoingBuriedAtEnd)

        val settled = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
        assertEquals(topRightMenuTarget.left, settled.panelRect.left, 0.5f)
        assertEquals(topRightMenuTarget.top, settled.panelRect.top, 0.5f)
        assertEquals(topRightMenuTarget.right, settled.panelRect.right, 0.5f)
        assertEquals(topRightMenuTarget.bottom, settled.panelRect.bottom, 0.5f)
        assertEquals(panelCornerPx, settled.panelRadiusXPx, 0.5f)
        assertEquals(panelCornerPx, settled.panelRadiusYPx, 0.5f)
        assertEquals(1f, settled.contentAlpha, 0.005f)
        assertEquals(0f, settled.contentBlurDp, 0.05f)
        assertEquals(1f, settled.contentZoom, 0.01f)
        assertEquals(0f, settled.openGlow, 0.005f)
        assertEquals(0f, settled.anchorLabelAlpha, 0.005f)
        assertFalse("Buried sourceLobe must be hidden at rest", settled.hasAnchorBody)

        // Closing should re-emerge sourceLobe, absorb back into anchor, and settle cleanly
        driver.requestGoal(goalOpen = false)
        var closeSec = 0f
        var closeSteps = 0
        var sawAnchorLabelReturn = false
        var sawCloseLensPulse = false
        while (driver.isMoving && closeSteps < 400) {
            driver.step(
                rawDtSec = dt,
                goalOpen = false,
                instant = false,
                itemCount = 5,
                anchorRect = topRightAnchor,
                targetRect = topRightMenuTarget,
                density = density,
                panelRadiusPx = panelCornerPx,
            )
            closeSec += dt
            closeSteps++
            val snap = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
            assertEquals("Close must never emit opening bloom glow", 0f, snap.openGlow, 0.001f)
            if (snap.anchorLabelAlpha > 0.25f) sawAnchorLabelReturn = true
            if (snap.morphLensHeightPx > 5f) sawCloseLensPulse = true
        }
        assertTrue("Glasmio Grow close must mark isSettledClosed (closeSec=$closeSec)", driver.isSettledClosed)
        assertTrue("Resting anchor label/icons should return cleanly before landing", sawAnchorLabelReturn)
        assertTrue("Closing absorption should pulse dynamic lens refraction", sawCloseLensPulse)
        val closed = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
        assertTrue("Landed closed frame must show exact resting sourceLobe", closed.hasAnchorBody)
        assertEquals(topRightAnchor.left, closed.anchorBodyRect.left, 0.5f)
        assertEquals(topRightAnchor.top, closed.anchorBodyRect.top, 0.5f)
        assertEquals(topRightAnchor.right, closed.anchorBodyRect.right, 0.5f)
        assertEquals(topRightAnchor.bottom, closed.anchorBodyRect.bottom, 0.5f)
        assertEquals(0f, closed.contentAlpha, 0.001f)
        assertEquals(1f, closed.anchorLabelAlpha, 0.005f)
    }

    @Test
    fun growBorderlessAnchor_omitsSecondaryGlassLobe() {
        val driver = LiquidGlassPopupDriver(opening = LiquidGlassPopupOpening.Grow, initiallyOpen = false)
        val anchorCornerPx = 10f * density
        val panelCornerPx = 24f * density

        val f0 = driver.evaluateSnapshot(
            anchorRect = topRightAnchor,
            targetRect = topRightMenuTarget,
            anchorCornerPx = anchorCornerPx,
            panelRadiusPx = panelCornerPx,
            density = density,
            sourceHasGlassBackground = false,
        )
        assertFalse("Plain borderless anchor must not emit a secondary glass lobe", f0.hasAnchorBody)
        assertEquals(0f, f0.neckBlendPx, 0.001f)
        assertEquals(1f, f0.anchorLabelAlpha, 0.001f)
    }

    @Test
    fun growInterruptibleReopenMidClose_recoversSmoothlyToTarget() {
        val driver = LiquidGlassPopupDriver(opening = LiquidGlassPopupOpening.Grow, initiallyOpen = true)
        val anchorCornerPx = 22f * density
        val panelCornerPx = 24f * density
        val dt = 1f / 120f

        // Seed initialized open state before mid-flight close interruption
        driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
        driver.requestGoal(goalOpen = false)
        repeat(14) {
            driver.step(
                rawDtSec = dt,
                goalOpen = false,
                instant = false,
                itemCount = 4,
                anchorRect = topRightAnchor,
                targetRect = topRightMenuTarget,
                density = density,
                panelRadiusPx = panelCornerPx,
            )
        }
        assertFalse(driver.isSettledClosed)

        driver.requestGoal(goalOpen = true)
        var steps = 0
        while (driver.isMoving && steps < 400) {
            driver.step(
                rawDtSec = dt,
                goalOpen = true,
                instant = false,
                itemCount = 4,
                anchorRect = topRightAnchor,
                targetRect = topRightMenuTarget,
                density = density,
                panelRadiusPx = panelCornerPx,
            )
            steps++
        }
        assertFalse(driver.isMoving)
        val reopened = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
        assertEquals(topRightMenuTarget.left, reopened.panelRect.left, 0.5f)
        assertEquals(topRightMenuTarget.bottom, reopened.panelRect.bottom, 0.5f)
        assertEquals(1f, reopened.contentAlpha, 0.01f)
    }

    @Test
    fun stretchOpening_formsLiquidNeck_snapsWithRecoil_staggersItems_andRewindsFasterOnClose() {
        val driver = LiquidGlassPopupDriver(opening = LiquidGlassPopupOpening.Stretch, initiallyOpen = false)
        val anchorCornerPx = 22f * density
        val panelCornerPx = 24f * density
        val dt = 1f / 120f

        // Frame 0: zero neck bulge, anchor matches resting Mini-Dock exactly
        val f0 = driver.evaluateSnapshot(bottomMiniDockAnchor, bottomStretchTarget, anchorCornerPx, panelCornerPx, density)
        assertTrue(f0.hasAnchorBody)
        assertEquals(0f, f0.neckBlendPx, 0.001f)
        assertEquals(bottomMiniDockAnchor.left, f0.anchorBodyRect.left, 0.5f)
        assertEquals(bottomMiniDockAnchor.top, f0.anchorBodyRect.top, 0.5f)
        assertEquals(0f, f0.contentAlpha, 0.001f)

        driver.requestGoal(goalOpen = true)
        var peakNeckBlendPx = 0f
        var sawJoinedNeck = false
        var sawAnchorUpwardSag = false
        var sawPostSnapDetached = false
        var sawStaggerOrder = false
        var openSec = 0f
        var steps = 0
        while (driver.isMoving && steps < 400) {
            driver.step(dt, goalOpen = true, instant = false, itemCount = 6, anchorRect = bottomMiniDockAnchor, targetRect = bottomStretchTarget, density = density)
            openSec += dt
            steps++
            val snap = driver.evaluateSnapshot(bottomMiniDockAnchor, bottomStretchTarget, anchorCornerPx, panelCornerPx, density)
            if (snap.neckBlendPx > peakNeckBlendPx) peakNeckBlendPx = snap.neckBlendPx
            if (snap.joined && snap.neckBlendPx > 12f) sawJoinedNeck = true
            if (snap.anchorSwayY < -0.5f) sawAnchorUpwardSag = true
            if (sawJoinedNeck && !snap.joined) sawPostSnapDetached = true
            val rNear = snap.stretchItemReveal(5, 6).first
            val rFar = snap.stretchItemReveal(0, 6).first
            if (rNear > 0.15f && rNear > rFar + 0.10f) sawStaggerOrder = true
        }

        assertFalse("Stretch open should settle (openSec=$openSec)", driver.isMoving)
        assertTrue("Stretch must form a visible smooth-min liquid neck (peak=$peakNeckBlendPx)", sawJoinedNeck && peakNeckBlendPx > 25f)
        assertTrue("Mini-Dock anchor must sag subtly toward rising panel", sawAnchorUpwardSag)
        assertTrue("Liquid neck must snap/detach cleanly as panel rises", sawPostSnapDetached)
        assertTrue("Upward Stretch list rows should stagger bottom-up from the liquid neck", sawStaggerOrder)

        val settled = driver.evaluateSnapshot(bottomMiniDockAnchor, bottomStretchTarget, anchorCornerPx, panelCornerPx, density)
        assertFalse("Settled Stretch panel must be detached from anchor", settled.joined)
        assertTrue("Settled neck blend must vanish (${settled.neckBlendPx})", settled.neckBlendPx < 0.25f)
        assertEquals(bottomStretchTarget.left, settled.panelRect.left, 1.0f)
        assertEquals(bottomStretchTarget.top, settled.panelRect.top, 1.0f)
        assertEquals(bottomStretchTarget.bottom, settled.panelRect.bottom, 1.0f)
        assertEquals(1f, settled.stretchItemReveal(0, 6).first, 0.01f)

        // Close: frame-recorded rewind runs ~2.36x faster than opening
        driver.requestGoal(goalOpen = false)
        var closeSec = 0f
        var sawRewindRejoin = false
        var closeSteps = 0
        while (driver.isMoving && closeSteps < 300) {
            driver.step(dt, goalOpen = false, instant = false, itemCount = 6, anchorRect = bottomMiniDockAnchor, targetRect = bottomStretchTarget, density = density)
            closeSec += dt
            closeSteps++
            val snap = driver.evaluateSnapshot(bottomMiniDockAnchor, bottomStretchTarget, anchorCornerPx, panelCornerPx, density)
            if (snap.joined && snap.neckBlendPx > 10f) sawRewindRejoin = true
        }
        assertTrue("Stretch close must mark isSettledClosed (closeSec=$closeSec)", driver.isSettledClosed)
        assertTrue("Rewind close should reform the liquid neck smoothly on suction back into anchor", sawRewindRejoin)
        assertTrue("Rewind close (${closeSec}s) should be significantly faster than open (${openSec}s)", closeSec < openSec * 0.72f)
    }

    @Test
    fun stretchInterruptibleReopenMidRewind_recoversCleanly() {
        val driver = LiquidGlassPopupDriver(opening = LiquidGlassPopupOpening.Stretch, initiallyOpen = false)
        val anchorCornerPx = 22f * density
        val panelCornerPx = 24f * density
        val dt = 1f / 120f

        driver.requestGoal(goalOpen = true)
        var steps = 0
        while (driver.isMoving && steps < 400) {
            driver.step(dt, goalOpen = true, instant = false, itemCount = 4, anchorRect = bottomMiniDockAnchor, targetRect = bottomStretchTarget, density = density)
            steps++
        }
        assertFalse(driver.isMoving)

        // Begin rewind close for ~10 frames then interrupt back to open
        driver.requestGoal(goalOpen = false)
        repeat(10) {
            driver.step(dt, goalOpen = false, instant = false, itemCount = 4, anchorRect = bottomMiniDockAnchor, targetRect = bottomStretchTarget, density = density)
        }
        assertFalse(driver.isSettledClosed)

        driver.requestGoal(goalOpen = true)
        var reopenSteps = 0
        while (driver.isMoving && reopenSteps < 400) {
            driver.step(dt, goalOpen = true, instant = false, itemCount = 4, anchorRect = bottomMiniDockAnchor, targetRect = bottomStretchTarget, density = density)
            reopenSteps++
        }
        assertFalse(driver.isMoving)
        val reopened = driver.evaluateSnapshot(bottomMiniDockAnchor, bottomStretchTarget, anchorCornerPx, panelCornerPx, density)
        assertTrue(abs(reopened.panelRect.top - bottomStretchTarget.top) <= 1.0f)
        assertEquals(1f, reopened.contentAlpha, 0.01f)
    }
}
