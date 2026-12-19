package com.squartor.reader.ui.glass

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassControlPhysicsTest {

    @Test
    fun computeGlasmioControlPressScale_matchesRestOrbCapAndCapsuleSizes() {
        // Rest deadband -> exact 1.0x
        assertEquals(1f, computeGlasmioControlPressScale(44f, 44f, 0f), 1e-6f)
        assertEquals(1f, computeGlasmioControlPressScale(132f, 44f, 0.0004f), 1e-6f)

        // 44x44dp orb: 16/44 = 0.3636 -> capped cleanly at 1.24x
        assertEquals(1.24f, computeGlasmioControlPressScale(44f, 44f, 1f), 1e-5f)

        // 132x44dp 3-icon capsule: 1 + 16/132 = 1.12121x
        assertEquals(1f + 16f / 132f, computeGlasmioControlPressScale(132f, 44f, 1f), 1e-4f)
        assertEquals(1.1212f, computeGlasmioControlPressScale(132f, 44f, 1f), 0.001f)

        // 180x44dp top-left capsule: 1 + 16/180 = 1.08889x
        assertEquals(1.0889f, computeGlasmioControlPressScale(180f, 44f, 1f), 0.001f)

        // 210x52dp reader book capsule: liftPoints = 16 - 12*(8/116) = 15.1724 -> 1.07225x
        val bookCapsule = computeGlasmioControlPressScale(210f, 52f, 1f)
        assertEquals(1.0722f, bookCapsule, 0.0015f)

        // 340x52dp bottom strip: 1 + 15.1724/340 = 1.0446x
        assertEquals(1.0446f, computeGlasmioControlPressScale(340f, 52f, 1f), 0.001f)

        // Underdamped overshoot and release undershoot remain smoothly bounded
        val overshoot = computeGlasmioControlPressScale(44f, 44f, 1.15f)
        assertTrue("Overshoot must stay > 1.24f and <= 1.30f (got $overshoot)", overshoot > 1.24f && overshoot <= 1.30f)
        assertEquals(1.30f, computeGlasmioControlPressScale(44f, 44f, 5f), 1e-6f)
        val rebound = computeGlasmioControlPressScale(44f, 44f, -0.25f)
        assertTrue("Release undershoot must dip < 1f and >= 0.92f (got $rebound)", rebound < 1f && rebound >= 0.92f)
        assertEquals(0.92f, computeGlasmioControlPressScale(44f, 44f, -5f), 1e-6f)
    }

    @Test
    fun computeGlasmioDragDeformExtra_zeroDirectionalAndBounded() {
        val density = 3f
        assertEquals(Offset.Zero, computeGlasmioDragDeformExtra(132f, 132f, 0f, 0f, density))
        assertEquals(Offset.Zero, computeGlasmioDragDeformExtra(132f, 132f, 0.05f, -0.05f, density))

        // Horizontal pull on 132x44dp capsule (396x132px) stretches X > Y
        val horiz = computeGlasmioDragDeformExtra(396f, 132f, 60f, 0f, density)
        assertTrue("Horizontal drag must stretch X > 0 (got $horiz)", horiz.x > 0.005f)
        assertEquals(0f, horiz.y, 1e-5f)
        assertTrue("Horizontal drag must satisfy X > Y", horiz.x > horiz.y)
        assertTrue("Horizontal drag must stay <= 0.075f", horiz.x <= 0.075f)

        // Vertical pull stretches Y > X
        val vert = computeGlasmioDragDeformExtra(396f, 132f, 0f, 60f, density)
        assertTrue("Vertical drag must stretch Y > 0 (got $vert)", vert.y > 0.001f)
        assertTrue("Vertical drag must satisfy Y > X (got $vert)", vert.y > vert.x)
        assertTrue("Vertical drag must stay <= 0.075f", vert.y <= 0.075f)

        // Extreme drag stays strictly capped at <= 0.075f
        val extreme = computeGlasmioDragDeformExtra(132f, 132f, 10_000f, 10_000f, density)
        assertTrue("Extreme X must be <= 0.075f (got ${extreme.x})", extreme.x <= 0.075f)
        assertTrue("Extreme Y must be <= 0.075f (got ${extreme.y})", extreme.y <= 0.075f)
    }

    @Test
    fun glasmioControlSprings_matchLengthAdaptiveResponsesAndDamping() {
        val shortPress = glasmioControlPressSpring(44f)
        assertEquals(0.625f, shortPress.dampingRatio, 1e-5f)
        assertEquals((4.0 * PI * PI / (0.262 * 0.262)).toFloat(), shortPress.stiffness, 0.5f)
        assertEquals(0.001f, shortPress.visibilityThreshold ?: 0f, 1e-6f)

        val shortRelease = glasmioControlReleaseSpring(44f)
        assertEquals(0.375f, shortRelease.dampingRatio, 1e-5f)
        assertEquals((4.0 * PI * PI / (0.40 * 0.40)).toFloat(), shortRelease.stiffness, 0.5f)
        assertEquals(0.001f, shortRelease.visibilityThreshold ?: 0f, 1e-6f)

        val longPress = glasmioControlPressSpring(210f)
        assertEquals(0.625f, longPress.dampingRatio, 1e-5f)
        assertEquals((4.0 * PI * PI / (0.314 * 0.314)).toFloat(), longPress.stiffness, 0.5f)

        val longRelease = glasmioControlReleaseSpring(210f)
        assertEquals(0.56f, longRelease.dampingRatio, 1e-5f)
        assertEquals((4.0 * PI * PI / (0.36 * 0.36)).toFloat(), longRelease.stiffness, 0.5f)
    }

    @Test
    fun glasmioPressGlowDriver_buildsAlignedSinglePassGlowAndRespectsPointerShift() = runBlocking {
        val driver = GlasmioPressGlowDriver()
        // At rest -> None
        val rest = driver.buildPressGlow(density = 3f, wPx = 396f, hPx = 132f, isDark = false)
        assertFalse("Resting glow must be inactive", rest.isActive)

        // Snap active glow at right-aligned capsule finger pos (x = 340px inside 396px outer box, visW = 270px)
        driver.glowAnim.snapTo(1f)
        driver.dissipationAnim.snapTo(0f)
        driver.pointerPosState.value = Offset(340f, 66f)
        val rightGlow = driver.buildPressGlow(
            density = 3f,
            wPx = 396f,
            hPx = 132f,
            isDark = true,
            visibleWidthPx = 270f,
            alignRight = true,
        )
        assertTrue("Active glow must be active", rightGlow.isActive)
        assertEquals(340f, rightGlow.centerX, 1e-3f)
        assertEquals(66f, rightGlow.centerY, 1e-3f)
        assertEquals(4.0f, rightGlow.dodgeGain, 1e-3f)

        // Unspecified pointer on right-aligned capsule defaults to visible right-aligned center
        driver.pointerPosState.value = Offset.Unspecified
        val rightCenterGlow = driver.buildPressGlow(
            density = 3f,
            wPx = 396f,
            hPx = 132f,
            isDark = false,
            visibleWidthPx = 270f,
            alignRight = true,
        )
        assertEquals((396f - 270f) + 270f * 0.5f, rightCenterGlow.centerX, 1e-3f)
        assertEquals(1.667f, rightCenterGlow.dodgeGain, 1e-3f)

        // Pointer shift maps outer 396px Box coordinates cleanly into 132px right-anchored Shell 2 Orb
        driver.pointerPosState.value = Offset(330f, 66f)
        val orbShellGlow = driver.buildPressGlow(
            density = 3f,
            wPx = 132f,
            hPx = 132f,
            isDark = false,
            visibleWidthPx = 132f,
            alignRight = false,
            pointerShiftX = -(396f - 132f),
        )
        assertEquals(66f, orbShellGlow.centerX, 1e-3f)
    }
}
