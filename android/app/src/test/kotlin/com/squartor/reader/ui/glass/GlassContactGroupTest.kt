package com.squartor.reader.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassContactGroupTest {

    @Test
    fun topRightTwoBodyGroup_restsSeparated_andFusesOnPressOrDrag() {
        val blend = 10f
        // Reader Top-Right: [132x44dp FusedGlassCapsule] + 8dp + [44x44dp Bookmark Orb]
        val capsuleRest = ContactGroupBodySample(
            centerX = 66f,
            centerY = 22f,
            halfW = 66f,
            halfH = 22f,
            alpha = 1f,
        )
        val orbRest = ContactGroupBodySample(
            centerX = 162f,
            centerY = 22f,
            halfW = 22f,
            halfH = 22f,
            alpha = 1f,
        )

        // At rest (8dp gap, 10dp blend): gap midpoint at x=136 stays strictly positive (+1.5dp).
        val (restSd, restAlpha) = evalContactGroupSd(136f, 22f, listOf(capsuleRest, orbRest), blend)
        assertEquals(1.5f, restSd, 1e-4f)
        assertEquals(1f, restAlpha, 1e-4f)

        // Pressing Bookmark Orb (44x44dp -> 1.24x) bridges the gap with negative smin SDF.
        val orbScale = computeGlasmioControlPressScale(44f, 44f, 1f)
        val orbPressed = orbRest.copy(halfW = 22f * orbScale, halfH = 22f * orbScale)
        val orbNeckX = (132f + (orbPressed.centerX - orbPressed.halfW)) * 0.5f
        val (orbPressSd, _) = evalContactGroupSd(orbNeckX, 22f, listOf(capsuleRest, orbPressed), blend)
        assertTrue("Pressed Bookmark Orb must form negative smin bridge (got $orbPressSd)", orbPressSd < -0.5f)

        // Pressing FusedGlassCapsule (132x44dp -> ~1.121x) bridges the gap cleanly.
        val capScale = computeGlasmioControlPressScale(132f, 44f, 1f)
        val capPressed = capsuleRest.copy(halfW = 66f * capScale, halfH = 22f * capScale)
        val (capPressSd, _) = evalContactGroupSd(140f, 22f, listOf(capPressed, orbRest), blend)
        assertTrue("Pressed FusedGlassCapsule must form negative smin bridge (got $capPressSd)", capPressSd < -1.5f)

        // Dragging Bookmark Orb 6dp leftward toward capsule without puff also triggers smooth fusion.
        val orbDragged = orbRest.copy(centerX = orbRest.centerX - 6f, restCenterX = orbRest.centerX)
        val (dragSd, _) = evalContactGroupSd(133f, 22f, listOf(capsuleRest, orbDragged), blend)
        assertTrue("Dragging orb toward capsule must form negative smin bridge (got $dragSd)", dragSd < -1.0f)
    }

    @Test
    fun bottomRowThreeBodyGroup_restsSeparated_andFusesSymmetricOnPress() {
        val blend = 10f
        // Reader Bottom Row 1: [54x54dp TOC] + 8dp + [210x54dp Book Capsule] + 8dp + [54x54dp Aa]
        val tocRest = ContactGroupBodySample(centerX = 27f, centerY = 27f, halfW = 27f, halfH = 27f, alpha = 1f)
        val bookRest = ContactGroupBodySample(centerX = 167f, centerY = 27f, halfW = 105f, halfH = 27f, alpha = 1f)
        val aaRest = ContactGroupBodySample(centerX = 307f, centerY = 27f, halfW = 27f, halfH = 27f, alpha = 1f)
        val restBodies = listOf(tocRest, bookRest, aaRest)

        // Both 8dp gaps rest cleanly separated at +1.5dp.
        assertEquals(1.5f, evalContactGroupSd(58f, 27f, restBodies, blend).first, 1e-4f)
        assertEquals(1.5f, evalContactGroupSd(276f, 27f, restBodies, blend).first, 1e-4f)

        // Pressing TOC orb fuses only the left gap, keeping the right gap separated.
        val orbScale = computeGlasmioControlPressScale(54f, 54f, 1f)
        val tocPressed = tocRest.copy(halfW = 27f * orbScale, halfH = 27f * orbScale)
        val leftNeckX = ((tocPressed.centerX + tocPressed.halfW) + 62f) * 0.5f
        val (tocLeftSd, _) = evalContactGroupSd(leftNeckX, 27f, listOf(tocPressed, bookRest, aaRest), blend)
        val (tocRightSd, _) = evalContactGroupSd(276f, 27f, listOf(tocPressed, bookRest, aaRest), blend)
        assertTrue("Pressed TOC orb must fuse left gap (got $tocLeftSd)", tocLeftSd < -1.0f)
        assertEquals("Right gap must remain untouched when TOC is pressed", 1.5f, tocRightSd, 1e-4f)

        // Pressing center Book Capsule fuses BOTH left and right gaps symmetrically.
        val bookScale = computeGlasmioControlPressScale(210f, 54f, 1f)
        val bookPressed = bookRest.copy(halfW = 105f * bookScale, halfH = 27f * bookScale)
        val bookLeftNeckX = (54f + (bookPressed.centerX - bookPressed.halfW)) * 0.5f
        val bookRightNeckX = ((bookPressed.centerX + bookPressed.halfW) + 280f) * 0.5f
        val (bookLeftSd, _) = evalContactGroupSd(bookLeftNeckX, 27f, listOf(tocRest, bookPressed, aaRest), blend)
        val (bookRightSd, _) = evalContactGroupSd(bookRightNeckX, 27f, listOf(tocRest, bookPressed, aaRest), blend)
        assertTrue("Pressed Book Capsule must fuse left gap (got $bookLeftSd)", bookLeftSd < -1.5f)
        assertTrue("Pressed Book Capsule must fuse right gap (got $bookRightSd)", bookRightSd < -1.5f)
        assertEquals(bookLeftSd, bookRightSd, 1e-4f)
    }

    @Test
    fun hiddenMiddleOrOuterSibling_neverFormsPhantomBridge() {
        val blend = 10f
        // Place outer slots only 4dp apart while middle slot is hidden (alpha = 0f):
        // without the adjacent-only guard, smin(d0, d2) would fuse at 2 - 2.5 = -0.5dp!
        val left = ContactGroupBodySample(centerX = 27f, centerY = 27f, halfW = 27f, halfH = 27f, alpha = 1f)
        val hiddenMiddle = ContactGroupBodySample(centerX = 56f, centerY = 27f, halfW = 10f, halfH = 27f, alpha = 0f)
        val right = ContactGroupBodySample(centerX = 85f, centerY = 27f, halfW = 27f, halfH = 27f, alpha = 1f)

        val (midSd, _) = evalContactGroupSd(56f, 27f, listOf(left, hiddenMiddle, right), blend)
        assertEquals("Hidden middle slot must leave outer slots strictly hard-min separated", 2.0f, midSd, 1e-4f)

        // Hiding an outer orb restores exact standalone SDF for the remaining neighbor.
        val hiddenOrb = ContactGroupBodySample(centerX = 162f, centerY = 22f, halfW = 22f, halfH = 22f, alpha = 0f)
        val capsule = ContactGroupBodySample(centerX = 66f, centerY = 22f, halfW = 66f, halfH = 22f, alpha = 1f)
        val (standaloneSd, standaloneAlpha) = evalContactGroupSd(136f, 22f, listOf(capsule, hiddenOrb), blend)
        assertEquals(4.0f, standaloneSd, 1e-4f)
        assertEquals(1f, standaloneAlpha, 1e-4f)

        // Partially fading neighbor shrinks k01 linearly so the bridge dissolves cleanly.
        val fadingOrb = hiddenOrb.copy(alpha = 0.2f)
        val (fadingSd, _) = evalContactGroupSd(136f, 22f, listOf(capsule, fadingOrb), blend)
        assertEquals(3.5f, fadingSd, 1e-4f)
    }

    @Test
    fun sortContactGroupBodiesLeftToRight_ordersByRestingCenterAndCapsAtThree() {
        val b2 = ContactGroupBodySample(centerX = 307f, centerY = 27f, halfW = 27f, halfH = 27f, alpha = 1f, restCenterX = 307f)
        val b0 = ContactGroupBodySample(centerX = 40f, centerY = 27f, halfW = 27f, halfH = 27f, alpha = 1f, restCenterX = 27f)
        val b3 = ContactGroupBodySample(centerX = 420f, centerY = 27f, halfW = 27f, halfH = 27f, alpha = 1f, restCenterX = 420f)
        val b1 = ContactGroupBodySample(centerX = 167f, centerY = 27f, halfW = 105f, halfH = 27f, alpha = 1f, restCenterX = 167f)

        val sorted = sortContactGroupBodiesLeftToRight(listOf(b2, b0, b3, b1))
        assertEquals(3, sorted.size)
        assertEquals(27f, sorted[0].restCenterX, 1e-4f)
        assertEquals(167f, sorted[1].restCenterX, 1e-4f)
        assertEquals(307f, sorted[2].restCenterX, 1e-4f)
    }
}
