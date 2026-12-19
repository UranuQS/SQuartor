package com.squartor.reader.ui.glass

import androidx.compose.ui.unit.dp
import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassDockPressPuffAndFusionTest {

    @Test
    fun computeGlasmioPressScale_restAndDirectionality() {
        assertEquals(1f, computeGlasmioPressScale(272f, 62f, 0f), 1e-6f)
        assertEquals(1f, computeGlasmioPressScale(272f, 62f, 0.0004f), 1e-6f)

        val puffed = computeGlasmioPressScale(272f, 62f, 1f)
        assertTrue("Positive puff must scale outward > 1f, got $puffed", puffed > 1.05f)

        val rebound = computeGlasmioPressScale(272f, 62f, -0.25f)
        assertTrue("Negative rebound undershoot must scale < 1f, got $rebound", rebound < 1f && rebound > 0.92f)
    }

    @Test
    fun computeGlasmioPressScale_expandedMainDockMatchesGlasmioFormula() {
        val scale = computeGlasmioPressScale(widthDp = 272f, heightDp = 62f, puff = 1f)
        val expectedLiftDp = 16f - 12f * ((62f - 44f) / 116f)
        val expectedPerSideDp = expectedLiftDp * 0.5f
        val expectedScale = 1f + expectedLiftDp / 272f

        assertEquals(14.137931f, expectedLiftDp, 0.001f)
        assertEquals(7.068965f, expectedPerSideDp, 0.001f)
        assertEquals(expectedScale, scale, 1e-5f)
        assertEquals(1.05198f, scale, 0.001f)
    }

    @Test
    fun computeGlasmioPressScale_shortOrbAndMiniDockUseFull16dpLift() {
        // Short controls (< 120dp) get fixed 16dp total lift (+8dp per side)
        val orb58 = computeGlasmioPressScale(widthDp = 58f, heightDp = 58f, puff = 1f)
        assertEquals(1f + 16f / 58f, orb58, 1e-5f)

        val orb44 = computeGlasmioPressScale(widthDp = 44f, heightDp = 44f, puff = 1f)
        assertEquals(1f + 16f / 44f, orb44, 1e-5f)

        // 44dp Mini-Dock (shortDim = 44dp) also yields 16dp total lift
        val mini212 = computeGlasmioPressScale(widthDp = 212f, heightDp = 44f, puff = 1f)
        assertEquals(1f + 16f / 212f, mini212, 1e-5f)

        // Clamps protect extreme values
        assertEquals(1.38f, computeGlasmioPressScale(20f, 20f, 2f), 1e-6f)
        assertEquals(0.92f, computeGlasmioPressScale(20f, 20f, -2f), 1e-6f)
    }

    @Test
    fun glasmioPuffSprings_matchLengthAdaptiveResponses() {
        val shortPress = glasmioPuffPressSpring(58f)
        assertEquals(0.625, shortPress.dampingRatio, 1e-5)
        assertEquals((4.0 * PI * PI) / (0.262 * 0.262), shortPress.stiffness, 0.1)

        val shortRelease = glasmioPuffReleaseSpring(58f)
        assertEquals(0.375, shortRelease.dampingRatio, 1e-5)
        assertEquals((4.0 * PI * PI) / (0.40 * 0.40), shortRelease.stiffness, 0.1)

        val barPress = glasmioPuffPressSpring(272f)
        assertEquals(0.625, barPress.dampingRatio, 1e-5)
        assertEquals((4.0 * PI * PI) / (0.314 * 0.314), barPress.stiffness, 0.1)

        val barRelease = glasmioPuffReleaseSpring(272f)
        assertTrue("Expanded bar release damping should be crisp <= 0.52", barRelease.dampingRatio <= 0.52001)
        assertEquals((4.0 * PI * PI) / (0.36 * 0.36), barRelease.stiffness, 0.1)
    }

    @Test
    fun agslFusedDualSmin_restSeparatedAt8dpAndFusedOnPressAt10dpSpacing() {
        val fusionSpacingDp = 10f

        // At rest: 8.0dp edge-to-edge gap -> midpoint d0 = d1 = 4.0dp -> sd_mid = +1.5dp (separated!)
        val restMidSd = agslFusedDualSmin(d0 = 4f, d1 = 4f, blend = fusionSpacingDp)
        assertEquals(1.5f, restMidSd, 1e-4f)
        assertTrue("Resting 8dp gap must stay cleanly separated (sd > 0)", restMidSd > 0f)

        // At pill edge at rest (d0 = 0, d1 = 8dp): sd = -0.10dp (zero neck)
        val restEdgeSd = agslFusedDualSmin(d0 = 0f, d1 = 8f, blend = fusionSpacingDp)
        assertEquals(-0.10f, restEdgeSd, 1e-4f)

        // On Main Dock press (272dp x 62dp puffed -> +7.069dp per side -> remaining gap = 0.931dp):
        val puffedScale = computeGlasmioPressScale(272f, 62f, 1f)
        val expandPerSideDp = (puffedScale - 1f) * (272f * 0.5f)
        val pressedGapDp = 8f - expandPerSideDp
        assertEquals(0.931f, pressedGapDp, 0.01f)
        val pressedMidSd = agslFusedDualSmin(d0 = pressedGapDp * 0.5f, d1 = pressedGapDp * 0.5f, blend = fusionSpacingDp)
        assertEquals(-2.0345f, pressedMidSd, 0.01f)
        assertTrue("Pressed Main Dock must form metaball fusion bridge (sd < -1.5dp)", pressedMidSd < -1.5f)

        // On Right Orb press (58dp orb at 1.20x -> +5.8dp toward Main Dock -> remaining gap = 2.2dp):
        val orbPressedGapDp = 8f - (58f * 0.5f * 0.20f)
        val orbPressedMidSd = agslFusedDualSmin(d0 = orbPressedGapDp * 0.5f, d1 = orbPressedGapDp * 0.5f, blend = fusionSpacingDp)
        assertEquals(-1.4f, orbPressedMidSd, 1e-4f)
        assertTrue("Pressed Right Orb must pull smooth metaball bridge (sd < -1.0dp)", orbPressedMidSd < -1.0f)
    }

    @Test
    fun computeGlasmioDragParallaxPx_zeroSymmetricAndEaseOutConcave() {
        val barW = 280f
        val maxP = 12f // 4dp at 3x density

        assertEquals(0f, computeGlasmioDragParallaxPx(0f, barW, maxP), 1e-6f)
        assertEquals(0f, computeGlasmioDragParallaxPx(0.005f, barW, maxP), 1e-6f)
        assertEquals(0f, computeGlasmioDragParallaxPx(50f, 0f, maxP), 1e-6f)

        val fullRight = computeGlasmioDragParallaxPx(barW, barW, maxP)
        val fullLeft = computeGlasmioDragParallaxPx(-barW, barW, maxP)
        assertEquals(maxP, fullRight, 1e-4f)
        assertEquals(-maxP, fullLeft, 1e-4f)

        // Clamped beyond full width
        assertEquals(maxP, computeGlasmioDragParallaxPx(barW * 2f, barW, maxP), 1e-4f)

        // EaseOut concavity: at 50% displacement, eased parallax strictly exceeds linear 50%
        val halfRight = computeGlasmioDragParallaxPx(barW * 0.5f, barW, maxP)
        val halfLeft = computeGlasmioDragParallaxPx(-barW * 0.5f, barW, maxP)
        assertEquals(-halfRight, halfLeft, 1e-5f)
        assertTrue("EaseOut at 0.5 must be > linear 0.5*maxP ($halfRight vs ${maxP * 0.5f})", halfRight > maxP * 0.5f)
        assertTrue("EaseOut at 0.5 must stay < maxP", halfRight < maxP)
    }

    @Test
    fun computeGlasmioPressGlowParams_lightDarkGainRadiusExpansionAndSizeClasses() {
        // Light vs Dark dodgeGain (1/(1-0.40) = 1.667 -> 1/(1-0.75) = 4.0) & radiusScale (1x -> 4x)
        val barLightStart = computeGlasmioPressGlowParams(272f, 62f, glow = 1f, dissipation = 0f, darkFrac = 0f)
        val barDarkEnd = computeGlasmioPressGlowParams(272f, 62f, glow = 1f, dissipation = 1f, darkFrac = 1f)
        assertEquals(1.667f, barLightStart.dodgeGain, 1e-3f)
        assertEquals(4.0f, barDarkEnd.dodgeGain, 1e-3f)
        assertEquals(1.0f, barLightStart.radiusScale, 1e-5f)
        assertEquals(4.0f, barDarkEnd.radiusScale, 1e-5f)

        // 62dp Main Dock: t = (62 - 44)/116 = 0.15517 -> bigOpacity = 0.8448, littleOpacity = 0.2845
        val t62 = (62f - 44f) / 116f
        assertEquals(1f - t62, barLightStart.bigOpacity, 1e-4f)
        assertEquals(0.30f - 0.10f * t62, barLightStart.littleOpacity, 1e-4f)

        // 44dp Mini-Dock: t = 0 -> bigOpacity = 1.0, littleOpacity = 0.30
        val mini44 = computeGlasmioPressGlowParams(212f, 44f, glow = 1f, dissipation = 0.5f, darkFrac = 0f)
        assertEquals(1.0f, mini44.bigOpacity, 1e-5f)
        assertEquals(0.30f, mini44.littleOpacity, 1e-5f)
        assertEquals(2.5f, mini44.radiusScale, 1e-5f)

        // Compact orb (<120dp): bigOpacity = 1.0, littleOpacity = 0.55
        val orb58 = computeGlasmioPressGlowParams(58f, 58f, glow = 1f, dissipation = 0f, darkFrac = 0.5f)
        assertEquals(1.0f, orb58.bigOpacity, 1e-5f)
        assertEquals(0.55f, orb58.littleOpacity, 1e-5f)
        assertEquals((1.667f + 4.0f) * 0.5f, orb58.dodgeGain, 1e-3f)

        // Rest glow = 0 -> zero opacities
        val rest = computeGlasmioPressGlowParams(272f, 62f, glow = 0f, dissipation = 0f, darkFrac = 0f)
        assertEquals(0f, rest.bigOpacity, 1e-6f)
        assertEquals(0f, rest.littleOpacity, 1e-6f)
    }

    @Test
    fun glasmioLoupeSoftClamp_identityInsideAndSmoothAsymptoticBoundsOutside() {
        val lo = 0.75f
        val hi = 1.15f
        val margin = (hi - lo) / 3f

        // Exact identity inside [lo, hi]
        assertEquals(1.0f, glasmioLoupeSoftClamp(1.0f, lo, hi), 1e-6f)
        assertEquals(lo, glasmioLoupeSoftClamp(lo, lo, hi), 1e-6f)
        assertEquals(hi, glasmioLoupeSoftClamp(hi, lo, hi), 1e-6f)

        // Smooth monotonic asymptotic ceiling above hi (never exceeds hi + margin)
        val above1 = glasmioLoupeSoftClamp(1.30f, lo, hi)
        val aboveExtreme = glasmioLoupeSoftClamp(100f, lo, hi)
        assertTrue("Above hi must softly exceed hi: $above1", above1 > hi && above1 < hi + margin)
        assertTrue("Extreme positive must stay bounded below hi+margin: $aboveExtreme", aboveExtreme > above1 && aboveExtreme <= hi + margin)

        // Smooth monotonic asymptotic floor below lo (never collapses below lo - margin)
        val below1 = glasmioLoupeSoftClamp(0.60f, lo, hi)
        val belowExtreme = glasmioLoupeSoftClamp(-100f, lo, hi)
        assertTrue("Below lo must softly dip under lo: $below1", below1 < lo && below1 > lo - margin)
        assertTrue("Extreme negative must stay bounded above lo-margin: $belowExtreme", belowExtreme < below1 && belowExtreme >= lo - margin)
    }

    @Test
    fun dropletOverflowConstants_andSplitLiftSprings_matchRound1Spec() {
        assertEquals(9.5f, LENS_GROWTH_DP, 1e-6f)
        assertEquals(9.5f, LENS_GROWTH_X_DP, 1e-6f)
        assertEquals(8.0.dp, MINI_DOCK_LENS_GROWTH_DP)
        assertEquals(18.dp, MINI_DOCK_OVERFLOW_PAD)

        // Lifted Main Dock (54 + 19 = 73dp) overflows 62dp bar by +5.5dp top & bottom
        val mainLiftedH = (BAR_HEIGHT_DP - BAR_PADDING_DP * 2f) + LENS_GROWTH_DP * 2f
        assertEquals(73.0f, mainLiftedH, 1e-4f)
        // Lifted Mini-Dock (36 + 16 = 52dp) overflows 44dp bar by +4.0dp top & bottom
        val miniLiftedH = (MINI_DOCK_HEIGHT.value - MINI_DOCK_PAD.value * 2f) + MINI_DOCK_LENS_GROWTH_DP.value * 2f
        assertEquals(52.0f, miniLiftedH, 1e-4f)

        // Split lift springs: snappy takeoff (> down stiffness) vs exact Glasmio 0.25s critical landing
        assertEquals(1350.0, GLASMIO_LENS_LIFT_UP_SPRING.stiffness, 1e-4)
        assertEquals(0.88, GLASMIO_LENS_LIFT_UP_SPRING.dampingRatio, 1e-4)
        assertEquals(631.6547, GLASMIO_LENS_LIFT_DOWN_SPRING.stiffness, 1e-4)
        assertEquals(1.0, GLASMIO_LENS_LIFT_DOWN_SPRING.dampingRatio, 1e-4)

        // Verify lift takeoff crosses the 0.22 fast optical handoff quickly and outpaces critical landing
        val upSpring = DockSpring(0f).apply { springTo(1f, GLASMIO_LENS_LIFT_UP_SPRING) }
        val downRef = DockSpring(0f).apply { springTo(1f, GLASMIO_LENS_LIFT_DOWN_SPRING) }
        for (i in 1..3) { // 50ms at 60Hz
            upSpring.step(1f / 60f)
            downRef.step(1f / 60f)
        }
        assertTrue("Takeoff spring at 50ms must exceed 0.55 (got ${upSpring.value})", upSpring.value > 0.55f)
        assertTrue(
            "Takeoff spring must launch substantially faster than landing spring (${upSpring.value} vs ${downRef.value})",
            upSpring.value > downRef.value + 0.18f,
        )
    }

    @Test
    fun computeGlasmioLoupeFlex_accelStretchBrakeSqueezeDriftSignAndHeightProtection() {
        // Main Dock lifted droplet (91dp x 73dp -> sizeFraction = 1.0)
        val accelRight = computeGlasmioLoupeFlex(
            accelDpPerSec2 = 1500f,
            velocityDpPerSec = 400f,
            liveWidthDp = 91f,
            liveHeightDp = 73f,
        )
        assertTrue("Positive accel stretches X > 1.08 (${accelRight.scaleX})", accelRight.scaleX > 1.08f)
        assertTrue(
            "Positive accel gently trims Y < 1 while protecting height >= 0.94 (${accelRight.scaleY})",
            accelRight.scaleY < 0.99f && accelRight.scaleY >= 0.94f,
        )
        assertTrue("Moving right while stretching drifts trailing left (< 0): ${accelRight.driftDp}", accelRight.driftDp < 0f)

        val accelLeft = computeGlasmioLoupeFlex(
            accelDpPerSec2 = 1500f,
            velocityDpPerSec = -400f,
            liveWidthDp = 91f,
            liveHeightDp = 73f,
        )
        assertEquals(accelRight.scaleX, accelLeft.scaleX, 1e-6f)
        assertEquals(accelRight.scaleY, accelLeft.scaleY, 1e-6f)
        assertEquals(-accelRight.driftDp, accelLeft.driftDp, 1e-5f)

        // Extreme acceleration MUST still protect vertical droplet height >= 0.91f on both Main & Mini Dock
        val extremeMain = computeGlasmioLoupeFlex(
            accelDpPerSec2 = 50000f,
            velocityDpPerSec = 1200f,
            liveWidthDp = 91f,
            liveHeightDp = 73f,
        )
        assertTrue("Extreme Main accel stretches X > 1.08 (${extremeMain.scaleX})", extremeMain.scaleX > 1.08f)
        assertTrue("Extreme Main accel must protect scaleY >= 0.91 (${extremeMain.scaleY})", extremeMain.scaleY >= 0.91f)
        assertTrue(
            "Main droplet height under extreme accel must remain taller than 62dp bar (${73f * extremeMain.scaleY})",
            73f * extremeMain.scaleY > BAR_HEIGHT_DP,
        )

        val extremeMini = computeGlasmioLoupeFlex(
            accelDpPerSec2 = 50000f,
            velocityDpPerSec = 1200f,
            liveWidthDp = 66f,
            liveHeightDp = 52f,
        )
        assertTrue("Extreme Mini accel stretches X > 1.08 (${extremeMini.scaleX})", extremeMini.scaleX > 1.08f)
        assertTrue("Extreme Mini accel must protect scaleY >= 0.91 (${extremeMini.scaleY})", extremeMini.scaleY >= 0.91f)
        assertTrue(
            "Mini droplet height under extreme accel must remain taller than 44dp bar (${52f * extremeMini.scaleY})",
            52f * extremeMini.scaleY > MINI_DOCK_HEIGHT.value,
        )

        // Negative braking acceleration narrows X < 1, puffs Y > 1, and drifts forward (+ for right)
        val brakeRight = computeGlasmioLoupeFlex(
            accelDpPerSec2 = -1500f,
            velocityDpPerSec = 400f,
            liveWidthDp = 91f,
            liveHeightDp = 73f,
        )
        assertTrue("Braking narrows X < 0.95 (${brakeRight.scaleX})", brakeRight.scaleX < 0.95f)
        assertTrue("Braking puffs Y > 1.0 (${brakeRight.scaleY})", brakeRight.scaleY > 1.0f)
        assertTrue("Moving right while braking drifts forward (> 0): ${brakeRight.driftDp}", brakeRight.driftDp > 0f)

        // Mini-Dock smaller sizeFraction (66dp x 52dp -> sizeFraction ~ 0.45) has tighter horizontal stretch than Main Dock
        val miniAccel = computeGlasmioLoupeFlex(
            accelDpPerSec2 = 2500f,
            velocityDpPerSec = 300f,
            liveWidthDp = 66f,
            liveHeightDp = 52f,
        )
        val mainMaxAccel = computeGlasmioLoupeFlex(
            accelDpPerSec2 = 2500f,
            velocityDpPerSec = 300f,
            liveWidthDp = 91f,
            liveHeightDp = 73f,
        )
        assertTrue("Main Dock full sizeFraction stretches further than Mini-Dock (${mainMaxAccel.scaleX} vs ${miniAccel.scaleX})", mainMaxAccel.scaleX > miniAccel.scaleX)
    }

    @Test
    fun glasmioDropletFlexController_reactsToMotionAndSettlesCleanlyToRest() {
        val ctrl = GlasmioDropletFlexController()
        // Initialize at slot 0 (0dp)
        ctrl.step(dt = 1f / 60f, centerDp = 0f, liveWidthDp = 91f, liveHeightDp = 73f, isMoving = false, isTracking = false)
        assertEquals(1f, ctrl.scaleX, 1e-4f)
        assertEquals(1f, ctrl.scaleY, 1e-4f)
        assertEquals(0f, ctrl.driftDp, 1e-4f)

        // Simulate rapid rightward scrub from 0dp -> 140dp over 12 frames (200ms)
        var peakScaleX = 1f
        var minScaleY = 1f
        for (i in 1..12) {
            val pos = (i / 12f) * (i / 12f) * 140f
            ctrl.step(dt = 1f / 60f, centerDp = pos, liveWidthDp = 91f, liveHeightDp = 73f, isMoving = true, isTracking = true)
            if (ctrl.scaleX > peakScaleX) peakScaleX = ctrl.scaleX
            if (ctrl.scaleY < minScaleY) minScaleY = ctrl.scaleY
        }
        assertTrue("Controller should stretch horizontally during acceleration (peak=$peakScaleX)", peakScaleX > 1.04f)
        assertTrue(
            "Controller should gently trim vertically while protecting height >= 0.91 (min=$minScaleY)",
            minScaleY < 0.985f && minScaleY >= 0.91f,
        )
        assertTrue("Controller must report active during motion", ctrl.isActive)

        // Stop at 140dp and step up to 3 seconds at 60Hz -> must settle cleanly to (1, 1, 0) and isActive == false
        for (i in 1..180) {
            ctrl.step(dt = 1f / 60f, centerDp = 140f, liveWidthDp = 91f, liveHeightDp = 73f, isMoving = false, isTracking = false)
        }
        assertEquals(1f, ctrl.scaleX, 1e-4f)
        assertEquals(1f, ctrl.scaleY, 1e-4f)
        assertEquals(0f, ctrl.driftDp, 1e-4f)
        assertTrue("Controller must settle to isActive == false after rest", !ctrl.isActive)
    }
}
