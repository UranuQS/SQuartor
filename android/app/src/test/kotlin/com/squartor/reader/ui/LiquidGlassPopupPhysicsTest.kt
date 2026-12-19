package com.squartor.reader.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.darkAppPalettes
import com.squartor.reader.ui.glass.LiquidGlassPopupDriver
import com.squartor.reader.ui.glass.LiquidGlassPopupOpening
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroPopoverHostState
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

    @Test
    fun growRapidConsecutiveCloseReopenCycles_preserveLiveGeometryAndNeverStall() {
        val driver = LiquidGlassPopupDriver(opening = LiquidGlassPopupOpening.Grow, initiallyOpen = true)
        val anchorCornerPx = 22f * density
        val panelCornerPx = 24f * density
        val dt = 1f / 120f

        driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)

        val interruptFrames = listOf(5, 14, 28, 34) // ~42ms, ~117ms, ~233ms, ~283ms mid-close
        for (closeFrames in interruptFrames) {
            driver.requestGoal(goalOpen = false)
            repeat(closeFrames) {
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
            val beforeReopen = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
            assertFalse("Driver must not be settled closed at $closeFrames close frames", driver.isSettledClosed)

            // Reopen immediately mid-close: must preserve live geometry (no jump back to 0) and keep moving!
            driver.requestGoal(goalOpen = true)
            assertFalse("requestGoal(true) must clear isSettledClosed synchronously", driver.isSettledClosed)
            assertTrue("requestGoal(true) must keep driver moving", driver.isMoving)
            val immediateAfterReopen = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
            assertEquals(
                "Retargeting mid-close must preserve live bounds without snapping back to start",
                beforeReopen.panelRect.center.y,
                immediateAfterReopen.panelRect.center.y,
                1.0f,
            )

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
            assertFalse("Cycle($closeFrames) reopen must settle cleanly", driver.isMoving)
            val settled = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
            assertEquals(topRightMenuTarget.bottom, settled.panelRect.bottom, 0.5f)
            assertEquals(1f, settled.contentAlpha, 0.01f)
        }
    }

    @Test
    fun growCloseSettle_completesPortalZoomAndSourceBlurBeforeHandoff() {
        val driver = LiquidGlassPopupDriver(opening = LiquidGlassPopupOpening.Grow, initiallyOpen = true)
        val anchorCornerPx = 22f * density
        val panelCornerPx = 24f * density
        val dt = 1f / 120f

        driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
        driver.requestGoal(goalOpen = false)

        var lastPreSettleSnap = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
        var steps = 0
        while (driver.isMoving && steps < 400) {
            val prevSnap = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
            val stillMoving = driver.step(
                rawDtSec = dt,
                goalOpen = false,
                instant = false,
                itemCount = 4,
                anchorRect = topRightAnchor,
                targetRect = topRightMenuTarget,
                density = density,
                panelRadiusPx = panelCornerPx,
            )
            if (stillMoving) {
                lastPreSettleSnap = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
            } else {
                lastPreSettleSnap = prevSnap
            }
            steps++
        }

        assertTrue("Grow close must settle cleanly", driver.isSettledClosed)
        assertTrue(
            "Pre-handoff anchorLabelZoom (${lastPreSettleSnap.anchorLabelZoom}) must be settled near 1f to avoid text pop",
            abs(lastPreSettleSnap.anchorLabelZoom - 1f) < 0.02f,
        )
        assertTrue(
            "Pre-handoff anchorLabelBlurDp (${lastPreSettleSnap.anchorLabelBlurDp}) must be near 0dp before handoff",
            lastPreSettleSnap.anchorLabelBlurDp < 0.15f,
        )
        assertTrue(
            "Pre-handoff anchorLabelAlpha (${lastPreSettleSnap.anchorLabelAlpha}) must be near 1f before handoff",
            lastPreSettleSnap.anchorLabelAlpha > 0.955f,
        )
        assertEquals(topRightAnchor.left, lastPreSettleSnap.anchorBodyRect.left, 1.6f)
        assertEquals(topRightAnchor.top, lastPreSettleSnap.anchorBodyRect.top, 1.6f)
        assertEquals(topRightAnchor.width, lastPreSettleSnap.anchorBodyRect.width, 3.2f)
        assertEquals(topRightAnchor.height, lastPreSettleSnap.anchorBodyRect.height, 3.2f)
    }

    @Test
    fun popoverHostState_evictsOverlappingClosingEntryWithoutTouchingOppositeSide() {
        val host = VitroPopoverHostState()
        val palette = darkAppPalettes.values.first()
        val style = ReadingStyle()
        val items = listOf(VitroGlassPopoverItem(label = "项"))
        val tokenSort = Any()
        val tokenMore = Any()
        val tokenLeft = Any()

        var sortPresenting = false
        var sortOrbVis = 1f
        var morePresenting = false
        var moreOrbVis = 1f
        var leftPresenting = false
        var leftOrbVis = 1f

        val topLeftAnchor = Rect(left = 36f, top = 120f, right = 360f, bottom = 236f)

        // Open both Sort (top-right) and Left (top-left), then start closing both.
        host.upsert(
            token = tokenSort,
            visible = true,
            anchorBoundsInRoot = topRightAnchor,
            items = items,
            palette = palette,
            style = style,
            onDismiss = {},
            backdrop = null,
            width = 188.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            anchorIconSize = 20.dp,
            onPresentingChanged = { sortPresenting = it },
            onOrbVisibilityChanged = { sortOrbVis = it },
        )
        host.upsert(
            token = tokenLeft,
            visible = true,
            anchorBoundsInRoot = topLeftAnchor,
            items = items,
            palette = palette,
            style = style,
            onDismiss = {},
            backdrop = null,
            width = 218.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            anchorIconSize = 20.dp,
            onPresentingChanged = { leftPresenting = it },
            onOrbVisibilityChanged = { leftOrbVis = it },
        )
        // Mark both closing (visible = false, still animating in host.entries)
        host.upsert(
            token = tokenSort,
            visible = false,
            anchorBoundsInRoot = topRightAnchor,
            items = items,
            palette = palette,
            style = style,
            onDismiss = {},
            backdrop = null,
            width = 188.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            anchorIconSize = 20.dp,
            onPresentingChanged = { sortPresenting = it },
            onOrbVisibilityChanged = { sortOrbVis = it },
        )
        host.upsert(
            token = tokenLeft,
            visible = false,
            anchorBoundsInRoot = topLeftAnchor,
            items = items,
            palette = palette,
            style = style,
            onDismiss = {},
            backdrop = null,
            width = 218.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            anchorIconSize = 20.dp,
            onPresentingChanged = { leftPresenting = it },
            onOrbVisibilityChanged = { leftOrbVis = it },
        )
        assertEquals(2, host.entries.size)

        // Immediately open sibling More menu on the SAME top-right capsule while Sort is closing!
        host.upsert(
            token = tokenMore,
            visible = true,
            anchorBoundsInRoot = topRightAnchor,
            items = items,
            palette = palette,
            style = style,
            onDismiss = {},
            backdrop = null,
            width = 204.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            anchorIconSize = 20.dp,
            onPresentingChanged = { morePresenting = it },
            onOrbVisibilityChanged = { moreOrbVis = it },
        )

        // Closing Sort at the overlapping right anchor must be evicted & reset cleanly;
        // closing Left on the opposite side must keep finishing its close smoothly!
        assertFalse("Overlapping closing Sort entry must be evicted", host.entries.any { it.token === tokenSort })
        assertFalse("Evicted Sort entry must reset presenting=false", sortPresenting)
        assertEquals("Evicted Sort entry must restore orbVis=1f", 1f, sortOrbVis, 0.001f)
        assertTrue("Opposite-side closing Left entry should stay alive to finish closing", host.entries.any { it.token === tokenLeft })
        assertTrue("Left entry remains presenting while closing", leftPresenting)
        assertEquals(0f, leftOrbVis, 0.001f)
        assertTrue("Newly opening More entry must be active", host.entries.any { it.token === tokenMore && it.visible })
        assertTrue("More entry must be presenting", morePresenting)
        assertEquals("More entry must hide real right capsule", 0f, moreOrbVis, 0.001f)
    }

    @Test
    fun growPolishGuardrails_capMorphLensAndBlur_clearSourceBlurEarly_andTuckTrailingStub() {
        val driver = LiquidGlassPopupDriver(opening = LiquidGlassPopupOpening.Grow, initiallyOpen = false)
        val anchorCornerPx = 22f * density
        val panelCornerPx = 24f * density
        val dt = 1f / 120f

        driver.requestGoal(goalOpen = true)
        var maxLensAmountDp = 0f
        var maxContentBlurDp = 0f
        var maxSourceBlurDp = 0f
        var steps = 0
        while (driver.isMoving && steps < 400) {
            driver.step(dt, goalOpen = true, instant = false, itemCount = 5, anchorRect = topRightAnchor, targetRect = topRightMenuTarget, density = density, panelRadiusPx = panelCornerPx)
            val snap = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
            maxLensAmountDp = maxOf(maxLensAmountDp, snap.morphLensAmountPx / density)
            maxContentBlurDp = maxOf(maxContentBlurDp, snap.contentBlurDp)
            maxSourceBlurDp = maxOf(maxSourceBlurDp, snap.anchorLabelBlurDp)
            steps++
        }
        assertTrue("Morph lens displacement must stay <= 9dp (got $maxLensAmountDp)", maxLensAmountDp <= 9.05f)
        assertTrue("Native Glasmio additive content blur must reach >= 4.5dp and stay <= 8.0dp (got $maxContentBlurDp)", maxContentBlurDp in 4.5f..8.05f)
        assertTrue("Source blur must stay <= 2.6dp (got $maxSourceBlurDp)", maxSourceBlurDp <= 2.65f)

        driver.requestGoal(goalOpen = false)
        var closeSec = 0f
        var sawEarlyZeroBlur = false
        var closeSteps = 0
        while (driver.isMoving && closeSteps < 400) {
            driver.step(dt, goalOpen = false, instant = false, itemCount = 5, anchorRect = topRightAnchor, targetRect = topRightMenuTarget, density = density, panelRadiusPx = panelCornerPx)
            closeSec += dt
            closeSteps++
            val snap = driver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
            maxLensAmountDp = maxOf(maxLensAmountDp, snap.morphLensAmountPx / density)
            if (snap.anchorLabelAlpha >= 0.90f && driver.isMoving) {
                assertEquals("Source blur must clear to 0dp before resting settle to prevent late HWUI snap", 0f, snap.anchorLabelBlurDp, 0.001f)
                sawEarlyZeroBlur = true
            }
            if (snap.hasAnchorBody && snap.contentAlpha <= 0.03f) {
                assertTrue(
                    "Trailing panelRect bottom (${snap.panelRect.bottom}) must tuck cleanly inside anchorBodyRect (${snap.anchorBodyRect.bottom})",
                    snap.panelRect.bottom <= snap.anchorBodyRect.bottom + 0.5f,
                )
                assertEquals(
                    "Dual-lobe union smoothing must taper to 0 before single-lobe resting handoff",
                    0f,
                    snap.neckBlendPx,
                    0.001f,
                )
            }
        }
        assertTrue("Grow close must settle promptly without a long motionless tail (closeSec=$closeSec)", driver.isSettledClosed && closeSec < 0.72f)
        assertTrue("Close must pass through >= 0.90 sourceOpacity with 0dp blur while still gliding", sawEarlyZeroBlur)
        assertTrue("Close morph lens displacement must stay <= 9dp (got $maxLensAmountDp)", maxLensAmountDp <= 9.05f)
    }

    @Test
    fun growCloseRepeatedRequestGoal_doesNotRestartPortalZoomOrSpikeWidePillScale() {
        val driver = LiquidGlassPopupDriver(opening = LiquidGlassPopupOpening.Grow, initiallyOpen = true)
        val widePillAnchor = Rect(48f, 144f, 528f, 276f) // ~160x44dp top-left pill
        val compactMenuTarget = Rect(48f, 294f, 672f, 639f) // ~208x115dp 2-row filter menu
        val anchorCornerPx = 22f * density
        val panelCornerPx = 24f * density
        val dt = 1f / 120f

        driver.evaluateSnapshot(widePillAnchor, compactMenuTarget, anchorCornerPx, panelCornerPx, density)
        driver.requestGoal(goalOpen = false)

        var maxZoom = 1f
        var closeSteps = 0
        while (driver.isMoving && closeSteps < 400) {
            // Simulate L2 cascadeProgress recomposing the popover on every single closing frame (SideEffect calls requestGoal(false))!
            driver.requestGoal(goalOpen = false)
            driver.step(dt, goalOpen = false, instant = false, itemCount = 2, anchorRect = widePillAnchor, targetRect = compactMenuTarget, density = density, panelRadiusPx = panelCornerPx)
            val snap = driver.evaluateSnapshot(widePillAnchor, compactMenuTarget, anchorCornerPx, panelCornerPx, density)
            if (snap.anchorLabelZoom > maxZoom) maxZoom = snap.anchorLabelZoom
            if (snap.anchorLabelAlpha >= 0.88f && driver.isMoving) {
                assertEquals("Wide pill zoom must settle to 1.000x before landing handoff", 1f, snap.anchorLabelZoom, 0.005f)
            }
            closeSteps++
        }
        assertTrue("Repeated requestGoal(false) mid-close must still settle cleanly (steps=$closeSteps)", driver.isSettledClosed && closeSteps < 180)
        assertTrue("Wide pill anchorLabelZoom must stay restrained <= 1.15x (got $maxZoom)", maxZoom <= 1.15f)
    }

    @Test
    fun largeSheetClose_preservesLiquidDropletRounding_restrainedOvershoot_andCleanSettle() {
        val driver = LiquidGlassPopupDriver(
            opening = LiquidGlassPopupOpening.Grow,
            initiallyOpen = true,
            largeSheetMode = true,
        )
        val tocOrbAnchor = Rect(39f, 2019f, 201f, 2181f) // 54x54dp bottom-left TOC orb
        val tocSheetTarget = Rect(38f, 156f, 1042f, 2004f) // 335x616dp tall Reader TOC sheet
        val anchorCornerPx = 27f * density
        val panelCornerPx = 28f * density
        val dt = 1f / 120f

        driver.evaluateSnapshot(tocOrbAnchor, tocSheetTarget, anchorCornerPx, panelCornerPx, density)
        driver.requestGoal(goalOpen = false)

        var minPanelLeft = Float.POSITIVE_INFINITY
        var maxAnchorCenterY = Float.NEGATIVE_INFINITY
        var minPanelWidthAfterArrive = Float.POSITIVE_INFINITY
        var maxMidFlightRoundness = 0f
        var arrivedAtAnchor = false
        var steps = 0
        while (driver.isMoving && steps < 400) {
            driver.step(dt, goalOpen = false, instant = false, itemCount = 1, anchorRect = tocOrbAnchor, targetRect = tocSheetTarget, density = density, panelRadiusPx = panelCornerPx)
            val snap = driver.evaluateSnapshot(tocOrbAnchor, tocSheetTarget, anchorCornerPx, panelCornerPx, density)
            if (snap.panelRect.left < minPanelLeft) minPanelLeft = snap.panelRect.left
            if (snap.anchorBodyRect.center.y > maxAnchorCenterY) maxAnchorCenterY = snap.anchorBodyRect.center.y
            val minDim = minOf(snap.panelRect.width, snap.panelRect.height).coerceAtLeast(1f)
            val roundness = minOf(snap.panelRadiusXPx, snap.panelRadiusYPx) / (minDim * 0.5f)
            if (!arrivedAtAnchor && steps >= 5 && roundness > maxMidFlightRoundness) {
                maxMidFlightRoundness = roundness
            }
            if (!arrivedAtAnchor && kotlin.math.abs(snap.panelRect.center.y - tocOrbAnchor.center.y) <= 12f) {
                arrivedAtAnchor = true
            }
            if (arrivedAtAnchor && snap.panelRect.width < minPanelWidthAfterArrive) {
                minPanelWidthAfterArrive = snap.panelRect.width
            }
            steps++
        }
        assertTrue(
            "Large Reader sheet close must follow graceful iOS tempo without snapping too fast or hanging (steps=$steps)",
            driver.isSettledClosed && steps in 30..179,
        )
        assertTrue(
            "Large sheet close must engage mid-flight liquid droplet rounding (maxRoundness=$maxMidFlightRoundness)",
            maxMidFlightRoundness >= 0.85f,
        )
        assertTrue(
            "Large sheet close lateral stagger must stay restrained (minLeft=$minPanelLeft)",
            minPanelLeft >= -10f,
        )
        assertTrue(
            "Large sheet close dock cushion overshoot must stay calm <= 14px (maxCenterY=$maxAnchorCenterY vs anchorCenterY=${tocOrbAnchor.center.y})",
            maxAnchorCenterY <= tocOrbAnchor.center.y + 14f,
        )
        assertTrue(
            "Large sheet close must hold near collapsedDiameter=0.92x without pinhole collapse (minW=$minPanelWidthAfterArrive vs orbW=${tocOrbAnchor.width})",
            minPanelWidthAfterArrive >= tocOrbAnchor.width * 0.88f,
        )
    }

    @Test
    fun largeSheetClose_wideCapsuleAnchor_contractsIntoLiquidOrbAndFusesIntoHorizontalCapsule() {
        val anchors = listOf(
            "BookInfo" to Rect(240f, 2019f, 840f, 2161f), // ~228x54dp bottom book capsule
            "TopRightCapsule" to Rect(586f, 130f, 932f, 246f), // ~132x44dp top-right 3-action capsule
        )
        val fullSheet = Rect(21f, 162f, 1059f, 2320f) // tall 2.1:1 full-height Reader sheet
        val panelCornerPx = 28f * density
        val dt = 1f / 120f

        for ((label, anchor) in anchors) {
            val driver = LiquidGlassPopupDriver(
                opening = LiquidGlassPopupOpening.Grow,
                initiallyOpen = true,
                largeSheetMode = true,
                useNativeGlasmioOptics = true,
            )
            val anchorCornerPx = anchor.height * 0.5f
            driver.evaluateSnapshot(anchor, fullSheet, anchorCornerPx, panelCornerPx, density)
            driver.requestGoal(goalOpen = false)

            var maxMidFlightRoundness = 0f
            var minOrbAspectDeviation = Float.POSITIVE_INFINITY
            var maxNeckBlendDp = 0f
            var maxLensHeightDp = 0f
            var maxContentBlurDp = 0f
            var maxOvershootY = 0f
            var finalPanelRect = Rect.Zero
            var finalAnchorRect = Rect.Zero
            var steps = 0
            val closingDownward = anchor.center.y > fullSheet.center.y
            while (driver.isMoving && steps < 400) {
                driver.step(dt, goalOpen = false, instant = false, itemCount = 1, anchorRect = anchor, targetRect = fullSheet, density = density, panelRadiusPx = panelCornerPx)
                val snap = driver.evaluateSnapshot(anchor, fullSheet, anchorCornerPx, panelCornerPx, density)
                val minDim = minOf(snap.panelRect.width, snap.panelRect.height).coerceAtLeast(1f)
                val roundness = minOf(snap.panelRadiusXPx, snap.panelRadiusYPx) / (minDim * 0.5f)
                if (steps in 5..55) {
                    if (roundness > maxMidFlightRoundness) maxMidFlightRoundness = roundness
                    val aspectDev = abs(snap.panelRect.width / snap.panelRect.height.coerceAtLeast(1f) - 1f)
                    if (aspectDev < minOrbAspectDeviation) minOrbAspectDeviation = aspectDev
                }
                if (snap.joined) {
                    val neckDp = snap.neckBlendPx / density
                    if (neckDp > maxNeckBlendDp) maxNeckBlendDp = neckDp
                }
                val lensDp = snap.morphLensHeightPx / density
                if (lensDp > maxLensHeightDp) maxLensHeightDp = lensDp
                if (snap.contentBlurDp > maxContentBlurDp) maxContentBlurDp = snap.contentBlurDp
                val overshootY = if (closingDownward) {
                    (snap.anchorBodyRect.center.y - anchor.center.y).coerceAtLeast(0f)
                } else {
                    (anchor.center.y - snap.anchorBodyRect.center.y).coerceAtLeast(0f)
                }
                if (overshootY > maxOvershootY) maxOvershootY = overshootY
                finalPanelRect = snap.panelRect
                finalAnchorRect = snap.anchorBodyRect
                steps++
            }
            assertTrue("$label wide-capsule close must settle cleanly (steps=$steps)", driver.isSettledClosed && steps in 25..179)
            assertTrue("$label wide-capsule close must first contract into a 1:1 round droplet orb (roundness=$maxMidFlightRoundness, aspectDev=$minOrbAspectDeviation)", maxMidFlightRoundness >= 0.88f && minOrbAspectDeviation <= 0.16f)
            assertTrue("$label orb-into-capsule close must engage dual-lobe smin liquid neck (maxNeckDp=$maxNeckBlendDp)", maxNeckBlendDp >= 10f)
            assertTrue("$label large sheet close must enable native Glasmio thick-droplet optics (lensDp=$maxLensHeightDp, blurDp=$maxContentBlurDp)", maxLensHeightDp >= 20f && maxContentBlurDp >= 3.5f)
            assertTrue("$label landing capsule overshoot must stay calm <= 14px (overshootY=$maxOvershootY)", maxOvershootY <= 14f)
            assertTrue("$label settled anchorBodyRect must match horizontal capsule 1:1 (finalAnchor=$finalAnchorRect vs anchor=$anchor)", abs(finalAnchorRect.width - anchor.width) <= 3f && abs(finalAnchorRect.height - anchor.height) <= 3f)
            assertTrue("$label settled round orb must nest cleanly inside horizontal capsule without pinhole collapse (finalPanel=$finalPanelRect vs anchor=$anchor)", finalPanelRect.left >= anchor.left - 3f && finalPanelRect.right <= anchor.right + 3f && finalPanelRect.width >= anchor.height * 0.84f)
        }
    }

    @Test
    fun detachedPop_discoveryAndLargeSheet_smoothUniformScaleAndZeroEarlyWipeout() {
        for (isLargeSheet in listOf(false, true)) {
            val driver = LiquidGlassPopupDriver(
                opening = LiquidGlassPopupOpening.DetachedPop,
                initiallyOpen = false,
                largeSheetMode = isLargeSheet,
            )
            val anchor = if (isLargeSheet) Rect(39f, 2019f, 201f, 2181f) else Rect(520f, 1980f, 640f, 2112f)
            val target = if (isLargeSheet) Rect(38f, 156f, 1042f, 2004f) else Rect(380f, 1340f, 908f, 1950f)
            val panelCornerPx = (if (isLargeSheet) 28f else 24f) * density
            val targetAspect = target.width / target.height
            val dt = 1f / 120f

            driver.requestGoal(goalOpen = true)
            var openSteps = 0
            var sawEarlyContent = false
            while (driver.isMoving && openSteps < 240) {
                driver.step(dt, goalOpen = true, instant = false, itemCount = 5, anchorRect = anchor, targetRect = target, density = density, panelRadiusPx = panelCornerPx)
                val snap = driver.evaluateSnapshot(anchor, target, 22f * density, panelCornerPx, density)
                assertFalse("DetachedPop must keep source anchor intact (hasAnchorBody=false)", snap.hasAnchorBody)
                val aspect = snap.panelRect.width / snap.panelRect.height
                assertEquals("DetachedPop must preserve exact uniform aspect ratio", targetAspect, aspect, 0.02f)
                if (openSteps in 8..22 && snap.contentAlpha > 0.25f) sawEarlyContent = true
                openSteps++
            }
            assertTrue("DetachedPop open must settle smoothly (largeSheet=$isLargeSheet, steps=$openSteps)", !driver.isMoving && openSteps in 24..140)
            assertTrue("DetachedPop open must reveal content early without blank dark box (largeSheet=$isLargeSheet)", sawEarlyContent)

            driver.requestGoal(goalOpen = false)
            var closeSteps = 0
            var sawMidCloseContent = false
            var lastNonZeroScale = 1f
            while (driver.isMoving && closeSteps < 240) {
                driver.step(dt, goalOpen = false, instant = false, itemCount = 5, anchorRect = anchor, targetRect = target, density = density, panelRadiusPx = panelCornerPx)
                val snap = driver.evaluateSnapshot(anchor, target, 22f * density, panelCornerPx, density)
                val scale = snap.panelRect.width / target.width
                if (driver.detachedSurfaceAlpha > 0.01f) lastNonZeroScale = scale
                if (scale in 0.45f..0.75f && snap.contentAlpha > 0.20f) sawMidCloseContent = true
                closeSteps++
            }
            assertTrue("DetachedPop close must settle smoothly (largeSheet=$isLargeSheet, steps=$closeSteps)", driver.isSettledClosed && closeSteps in 24..140)
            assertTrue("DetachedPop close must keep content alive mid-shrink instead of 1-frame wipeout (largeSheet=$isLargeSheet)", sawMidCloseContent)
            assertTrue("DetachedPop close must shrink down near 0.20x before vanishing (lastScale=$lastNonZeroScale)", lastNonZeroScale <= 0.35f)
        }
    }

    @Test
    fun largeSheetGrowClose_hasZeroMidAirTuckVelocitySpikeAcrossContentThreshold() {
        val driver = LiquidGlassPopupDriver(
            opening = LiquidGlassPopupOpening.Grow,
            initiallyOpen = true,
            largeSheetMode = true,
        )
        val tocOrbAnchor = Rect(39f, 2019f, 201f, 2181f)
        val tocSheetTarget = Rect(38f, 156f, 1042f, 2004f)
        val anchorCornerPx = 27f * density
        val panelCornerPx = 28f * density
        val dt = 1f / 120f

        var prev = driver.evaluateSnapshot(tocOrbAnchor, tocSheetTarget, anchorCornerPx, panelCornerPx, density)
        driver.requestGoal(goalOpen = false)

        var prevDh = Float.POSITIVE_INFINITY
        var maxUpwardAccelJumpUnderLowContent = 0f
        var steps = 0
        while (driver.isMoving && steps < 400) {
            driver.step(dt, goalOpen = false, instant = false, itemCount = 1, anchorRect = tocOrbAnchor, targetRect = tocSheetTarget, density = density, panelRadiusPx = panelCornerPx)
            val snap = driver.evaluateSnapshot(tocOrbAnchor, tocSheetTarget, anchorCornerPx, panelCornerPx, density)
            val dh = abs(prev.panelRect.height - snap.panelRect.height)
            if (snap.contentAlpha < 0.14f && prevDh.isFinite()) {
                val accelSpike = (dh - prevDh).coerceAtLeast(0f)
                if (accelSpike > maxUpwardAccelJumpUnderLowContent) {
                    maxUpwardAccelJumpUnderLowContent = accelSpike
                }
            }
            prevDh = dh
            prev = snap
            steps++
        }
        assertTrue("Large sheet Grow close must settle cleanly (steps=$steps)", driver.isSettledClosed && steps in 30..179)
        assertTrue(
            "Large sheet Grow close must decelerate smoothly with zero mid-air tuck acceleration spike below 0.14 contentAlpha (spike=$maxUpwardAccelJumpUnderLowContent)",
            maxUpwardAccelJumpUnderLowContent < 1.5f,
        )
    }

    @Test
    fun stretchSubAnchorAlignment_preservesDeliveryTempoAndAlignsLiquidNeckToSubButton() {
        val driver = LiquidGlassPopupDriver(opening = LiquidGlassPopupOpening.Stretch, initiallyOpen = false)
        val anchorCornerPx = 22f * density
        val panelCornerPx = 24f * density
        val subButtonCenterX = bottomMiniDockAnchor.left + 95f // left `分类` sub-zone inside full Mini-Dock
        val dt = 1f / 120f

        driver.requestGoal(goalOpen = true)
        var openSec = 0f
        var visualArriveSec = -1f
        var sawAlignedNeck = false
        var steps = 0
        while (driver.isMoving && steps < 400) {
            driver.step(dt, goalOpen = true, instant = false, itemCount = 6, anchorRect = bottomMiniDockAnchor, targetRect = bottomStretchTarget, density = density)
            openSec += dt
            steps++
            val snap = driver.evaluateSnapshot(
                anchorRect = bottomMiniDockAnchor,
                targetRect = bottomStretchTarget,
                anchorCornerPx = anchorCornerPx,
                panelRadiusPx = panelCornerPx,
                density = density,
                neckAnchorCenterX = subButtonCenterX,
            )
            if (snap.joined && snap.neckBlendPx > 20f && snap.neckCenterX < bottomMiniDockAnchor.center.x - 40f) {
                sawAlignedNeck = true
            }
            if (visualArriveSec < 0f && snap.openProgress >= 0.96f && !snap.joined && snap.contentAlpha >= 0.95f) {
                visualArriveSec = openSec
            }
        }
        assertTrue(
            "Delivery-tempo Stretch visual open should arrive in ~0.28-0.60s (got visualArriveSec=${visualArriveSec}s, fullSettle=${openSec}s)",
            !driver.isMoving && visualArriveSec in 0.25f..0.62f && openSec <= 1.20f,
        )
        assertTrue("Liquid neck must pull directly from clicked sub-button side rather than pill center", sawAlignedNeck)

        driver.requestGoal(goalOpen = false)
        var closeSec = 0f
        var closeSteps = 0
        var openAfter75ms = 1f
        while (driver.isMoving && closeSteps < 300) {
            driver.step(dt, goalOpen = false, instant = false, itemCount = 6, anchorRect = bottomMiniDockAnchor, targetRect = bottomStretchTarget, density = density)
            closeSec += dt
            closeSteps++
            if (closeSteps == 9) { // ~75ms into close
                openAfter75ms = driver.openProgress
            }
        }
        assertTrue(
            "Stretch close must start visibly contracting within 75ms instead of hovering as a frozen empty box (openAfter75ms=$openAfter75ms)",
            openAfter75ms < 0.82f,
        )
        assertTrue("Stretch rewind close must finish in ~0.16-0.45s (got ${closeSec}s)", driver.isSettledClosed && closeSec in 0.14f..0.50f)
    }

    @Test
    fun largeSheetGrowOpen_buriesSourceLobeInsideDestinationWithZeroDanglingOrb() {
        val dt = 1f / 120f
        val panelCornerPx = 28f * density
        val cases = listOf(
            // Bottom-right Aa orb -> 阅读版式 large sheet sitting above Dock
            Triple(Rect(879f, 2019f, 1041f, 2181f), Rect(38f, 180f, 1042f, 1940f), 27f * density),
            // Top-right 132x44dp FusedGlassCapsule -> 搜索 large sheet sitting below TopBar
            Triple(Rect(520f, 136f, 916f, 268f), Rect(38f, 300f, 1042f, 1820f), 22f * density),
        )
        for ((anchor, target, anchorCornerPx) in cases) {
            val driver = LiquidGlassPopupDriver(
                opening = LiquidGlassPopupOpening.Grow,
                initiallyOpen = false,
                largeSheetMode = true,
            )
            driver.evaluateSnapshot(anchor, target, anchorCornerPx, panelCornerPx, density)
            driver.requestGoal(goalOpen = true)
            var steps = 0
            while (driver.isMoving && steps < 400) {
                driver.step(dt, goalOpen = true, instant = false, itemCount = 1, anchorRect = anchor, targetRect = target, density = density, panelRadiusPx = panelCornerPx)
                steps++
            }
            assertFalse("Large sheet open must settle cleanly (steps=$steps)", driver.isMoving)
            val openSnap = driver.evaluateSnapshot(anchor, target, anchorCornerPx, panelCornerPx, density)
            assertFalse(
                "Settled large sheet must completely bury sourceLobe inside destination (anchorBody=${openSnap.anchorBodyRect}, target=$target)",
                openSnap.hasAnchorBody,
            )
            // Dynamic resize while settled open (e.g. collapsing a section) must keep sourceLobe buried too.
            val shorterTarget = Rect(target.left, target.top + 120f, target.right, target.bottom - 180f)
            val resizedSnap = driver.evaluateSnapshot(anchor, shorterTarget, anchorCornerPx, panelCornerPx, density)
            assertFalse(
                "Resized settled large sheet must keep sourceLobe buried (anchorBody=${resizedSnap.anchorBodyRect}, target=$shorterTarget)",
                resizedSnap.hasAnchorBody,
            )
        }
    }

    @Test
    fun discoveryMiniDockP2SegmentWidths_staySymmetricAndWithinMaxWidth() {
        val cases = listOf(
            Triple("分类", "第 1 页", false),
            Triple("最新更新", "第 1 页", false),
            Triple("最新更新", "第 12 页", false),
            Triple("最新更新", "1/20 页", true),
            Triple("最新更新", "12/120 页", true),
        )
        for ((cat, pageLabel, hasMax) in cases) {
            val (leftW, rightW) = com.squartor.reader.ui.glass.resolveDiscoveryMiniDockSegmentWidths(
                categoryLabel = cat,
                pageText = pageLabel,
                hasMaxPage = hasMax,
            )
            val total = leftW.value + rightW.value + 1f
            assertTrue("Total Mini-Dock width ($total) must fit inside 248dp for ($cat, $pageLabel)", total <= 248f)
            assertTrue("Left & right P2 segments should stay visually balanced (left=${leftW.value}, right=${rightW.value})", abs(leftW.value - rightW.value) <= 26f)
        }
    }

    @Test
    fun formatSingleSearchFilterSummary_schemeA_handlesZeroSingleAndMultiFiltersCleanly() {
        assertEquals("筛选", com.squartor.reader.ui.screens.formatSingleSearchFilterSummary(emptyList()))
        assertEquals("连载中", com.squartor.reader.ui.screens.formatSingleSearchFilterSummary(listOf("连载中")))
        assertEquals("按点击", com.squartor.reader.ui.screens.formatSingleSearchFilterSummary(listOf("按点击")))
        assertEquals("kakuyomu", com.squartor.reader.ui.screens.formatSingleSearchFilterSummary(listOf("kakuyomu")))
        assertEquals(
            "连载中 +3",
            com.squartor.reader.ui.screens.formatSingleSearchFilterSummary(listOf("kakuyomu", "连载中", "一般向", "按点击")),
        )
        assertEquals(
            "日轻 +1",
            com.squartor.reader.ui.screens.formatSingleSearchFilterSummary(listOf("日轻", "最多收藏")),
        )
    }

    @Test
    fun growCompactOpen_emitsOutwardPressPuffImpulse_andLargeSheetModeStaysUntouched() {
        val dt = 1f / 120f
        val anchorCornerPx = 22f * density
        val panelCornerPx = 24f * density

        // Compact anchor open must visibly swell sourceLobe outward (> 1.04x) on takeoff
        val compactDriver = LiquidGlassPopupDriver(opening = LiquidGlassPopupOpening.Grow, initiallyOpen = false)
        compactDriver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
        compactDriver.requestGoal(goalOpen = true)
        var peakCompactScale = 1f
        repeat(10) {
            compactDriver.step(dt, goalOpen = true, instant = false, itemCount = 4, anchorRect = topRightAnchor, targetRect = topRightMenuTarget, density = density, panelRadiusPx = panelCornerPx)
            val snap = compactDriver.evaluateSnapshot(topRightAnchor, topRightMenuTarget, anchorCornerPx, panelCornerPx, density)
            if (snap.hasAnchorBody) {
                val sx = snap.anchorBodyRect.width / topRightAnchor.width
                if (sx > peakCompactScale) peakCompactScale = sx
            }
        }
        assertTrue(
            "Compact menu open must carry outward Glasmio press-puff impulse > 1.04x (got $peakCompactScale)",
            peakCompactScale > 1.04f && peakCompactScale <= 1.18f,
        )

        // Large Reader sheet mode must stay restrained (<= 1.01x) and never disturb largeSheetMode springs
        val tocOrb = Rect(39f, 2019f, 201f, 2181f)
        val tocSheet = Rect(38f, 156f, 1042f, 2004f)
        val sheetDriver = LiquidGlassPopupDriver(
            opening = LiquidGlassPopupOpening.Grow,
            initiallyOpen = false,
            largeSheetMode = true,
        )
        sheetDriver.evaluateSnapshot(tocOrb, tocSheet, 27f * density, 28f * density, density)
        sheetDriver.requestGoal(goalOpen = true)
        var peakSheetScale = 1f
        repeat(10) {
            sheetDriver.step(dt, goalOpen = true, instant = false, itemCount = 1, anchorRect = tocOrb, targetRect = tocSheet, density = density, panelRadiusPx = 28f * density)
            val snap = sheetDriver.evaluateSnapshot(tocOrb, tocSheet, 27f * density, 28f * density, density)
            if (snap.hasAnchorBody) {
                val sx = snap.anchorBodyRect.width / tocOrb.width
                if (sx > peakSheetScale) peakSheetScale = sx
            }
        }
        assertTrue("largeSheetMode open must not apply compact puff impulse (got $peakSheetScale)", peakSheetScale <= 1.01f)
    }

    @Test
    fun popoverHostState_evictSettlingClosingAt_onlyEvictsNearRestAnchorUnderTap() {
        val host = VitroPopoverHostState()
        val palette = darkAppPalettes.values.first()
        val style = ReadingStyle()
        val items = listOf(VitroGlassPopoverItem(label = "项"))
        val token = Any()
        var presenting = false
        var orbVis = 1f

        host.upsert(
            token = token,
            visible = true,
            anchorBoundsInRoot = topRightAnchor,
            items = items,
            palette = palette,
            style = style,
            onDismiss = {},
            backdrop = null,
            width = 188.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            anchorIconSize = 20.dp,
            onPresentingChanged = { presenting = it },
            onOrbVisibilityChanged = { orbVis = it },
        )
        host.upsert(
            token = token,
            visible = false,
            anchorBoundsInRoot = topRightAnchor,
            items = items,
            palette = palette,
            style = style,
            onDismiss = {},
            backdrop = null,
            width = 188.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            anchorIconSize = 20.dp,
            onPresentingChanged = { presenting = it },
            onOrbVisibilityChanged = { orbVis = it },
        )
        val entry = host.entries.single()

        // Mid-air closing (nearRestForEviction == false): must NOT evict
        assertFalse(host.evictSettlingClosingAt(topRightAnchor.center, density))
        assertEquals(1, host.entries.size)
        assertEquals(0f, orbVis, 0.001f)

        // Near-rest closing: tap on opposite side must NOT evict
        entry.nearRestForEviction = true
        assertFalse(host.evictSettlingClosingAt(Offset(80f, 160f), density))
        assertEquals(1, host.entries.size)

        // Near-rest closing: tap inside anchor (or 6dp margin) synchronously evicts & restores anchor
        assertTrue(host.evictSettlingClosingAt(topRightAnchor.center, density))
        assertTrue(host.entries.isEmpty())
        assertFalse(presenting)
        assertEquals(1f, orbVis, 0.001f)

        // Trigger tap recording stores valid root points
        val tapPos = Offset(940f, 180f)
        host.recordTriggerTap(tapPos)
        assertEquals(tapPos, host.lastTriggerTapRoot)
    }
}
