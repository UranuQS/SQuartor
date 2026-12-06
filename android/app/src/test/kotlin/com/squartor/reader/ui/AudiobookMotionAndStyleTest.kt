package com.squartor.reader.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.reader.AudiobookMorphOriginStyle
import com.squartor.reader.ui.reader.AUDIOBOOK_SOURCE_HANDOFF_THRESHOLD
import com.squartor.reader.ui.reader.buildAudioPlayerThemeColors
import com.squartor.reader.ui.reader.computeAppleMusicAudiobookPhases
import com.squartor.reader.ui.reader.computeAppleMusicSheetCornerPx
import com.squartor.reader.ui.reader.computeAudiobookMorphCornerPx
import com.squartor.reader.ui.reader.computeAudiobookMorphVisualPhases
import com.squartor.reader.ui.reader.computeAudiobookSourceCapsuleAlpha
import com.squartor.reader.ui.reader.computeLiquidAudiobookMorphPhases
import com.squartor.reader.ui.reader.interpolateAudiobookCoverRect
import com.squartor.reader.ui.reader.resolveAudiobookStartCoverRect
import com.squartor.reader.ui.reader.shouldMiniBarPullUpExpand
import com.squartor.reader.ui.reader.shouldShowAudiobookFlyingCover
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiobookMotionAndStyleTest {

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = maxOf(foreground.luminance(), background.luminance()).toDouble()
        val l2 = minOf(foreground.luminance(), background.luminance()).toDouble()
        return (l1 + 0.05) / (l2 + 0.05)
    }

    @Test
    fun sourceCapsuleAlpha_hidesSynchronouslyOnOpenAndLocksHandoffToFinal025Window() {
        assertEquals(0.025f, AUDIOBOOK_SOURCE_HANDOFF_THRESHOLD, 0.0001f)

        // Resting unmounted state always leaves source capsule 100% visible
        assertEquals(1f, computeAudiobookSourceCapsuleAlpha(visible = false, mounted = false, collapseMetric = 0f), 0.0001f)
        assertEquals(1f, computeAudiobookSourceCapsuleAlpha(visible = false, mounted = false, collapseMetric = 0.5f), 0.0001f)
        assertEquals(1f, computeAudiobookSourceCapsuleAlpha(visible = true, mounted = false, collapseMetric = 1f), 0.0001f)

        // Opening Frame 0 and full-screen open always keep source capsule at exact 0f (zero double vision)
        assertEquals(0f, computeAudiobookSourceCapsuleAlpha(visible = true, mounted = true, collapseMetric = 0f), 0.0001f)
        assertEquals(0f, computeAudiobookSourceCapsuleAlpha(visible = true, mounted = true, collapseMetric = 0.01f), 0.0001f)
        assertEquals(0f, computeAudiobookSourceCapsuleAlpha(visible = true, mounted = true, collapseMetric = 0.5f), 0.0001f)
        assertEquals(0f, computeAudiobookSourceCapsuleAlpha(visible = true, mounted = true, collapseMetric = 1f), 0.0001f)

        // Closing MUST stay strictly 0f while collapseMetric > 0.025f (eliminates 50px vertical double-bar collision)
        assertEquals(0f, computeAudiobookSourceCapsuleAlpha(visible = false, mounted = true, collapseMetric = 1.0f), 0.0001f)
        assertEquals(0f, computeAudiobookSourceCapsuleAlpha(visible = false, mounted = true, collapseMetric = 0.12f), 0.0001f)
        assertEquals(0f, computeAudiobookSourceCapsuleAlpha(visible = false, mounted = true, collapseMetric = 0.08f), 0.0001f)
        assertEquals(0f, computeAudiobookSourceCapsuleAlpha(visible = false, mounted = true, collapseMetric = 0.03f), 0.0001f)
        assertEquals(0f, computeAudiobookSourceCapsuleAlpha(visible = false, mounted = true, collapseMetric = 0.025f), 0.0001f)

        // Closing ramps monotonically 0f -> 1f across the final lockstep 0.025f -> 0f window
        val samples = listOf(0.025f, 0.01875f, 0.0125f, 0.00625f, 0.0f)
        val alphas = samples.map { metric ->
            computeAudiobookSourceCapsuleAlpha(visible = false, mounted = true, collapseMetric = metric)
        }
        assertEquals(0f, alphas[0], 0.0001f)
        assertEquals(0.25f, alphas[1], 0.001f)
        assertEquals(0.50f, alphas[2], 0.001f)
        assertEquals(0.75f, alphas[3], 0.001f)
        assertEquals(1.0f, alphas[4], 0.0001f)
        for (i in 0 until alphas.lastIndex) {
            assertTrue(
                "Expected strictly monotonic ramp from ${samples[i]} (${alphas[i]}) to ${samples[i + 1]} (${alphas[i + 1]})",
                alphas[i] < alphas[i + 1],
            )
        }

        // Out-of-range collapseMetric values clamp cleanly
        assertEquals(1f, computeAudiobookSourceCapsuleAlpha(visible = false, mounted = true, collapseMetric = -0.25f), 0.0001f)
        assertEquals(0f, computeAudiobookSourceCapsuleAlpha(visible = false, mounted = true, collapseMetric = 1.4f), 0.0001f)
    }

    @Test
    fun morphVisualPhases_separatesPureLiquidGlassFromDarkFluidAndNeverOverlapsOriginWithPlayer() {
        // Opening: pure crystal Liquid Glass through bT <= 0.18f
        val openStart = computeAudiobookMorphVisualPhases(bT = 0.0f, isOpening = true)
        assertEquals(1f, openStart.originAlpha, 0.0001f)
        assertEquals(0f, openStart.ambientBgAlpha, 0.0001f)
        assertEquals(0f, openStart.playerContentAlpha, 0.0001f)

        val openGlassHold = computeAudiobookMorphVisualPhases(bT = 0.18f, isOpening = true)
        assertEquals(0f, openGlassHold.ambientBgAlpha, 0.0001f)
        assertEquals(0f, openGlassHold.playerContentAlpha, 0.0001f)

        val openOriginGone = computeAudiobookMorphVisualPhases(bT = 0.22f, isOpening = true)
        assertEquals(0f, openOriginGone.originAlpha, 0.0001f)
        assertEquals(0f, openOriginGone.playerContentAlpha, 0.0001f)

        val openSettled = computeAudiobookMorphVisualPhases(bT = 0.72f, isOpening = true)
        assertEquals(0f, openSettled.originAlpha, 0.0001f)
        assertEquals(1f, openSettled.ambientBgAlpha, 0.0001f)
        assertEquals(1f, openSettled.playerContentAlpha, 0.0001f)

        // Closing: full-screen content exits by 0.44f, dark fluid fully retreats to pure crystal glass by 0.36f
        val closeStart = computeAudiobookMorphVisualPhases(bT = 1.0f, isOpening = false)
        assertEquals(0f, closeStart.originAlpha, 0.0001f)
        assertEquals(1f, closeStart.ambientBgAlpha, 0.0001f)
        assertEquals(1f, closeStart.playerContentAlpha, 0.0001f)

        val closeContentGone = computeAudiobookMorphVisualPhases(bT = 0.44f, isOpening = false)
        assertEquals(0f, closeContentGone.playerContentAlpha, 0.0001f)
        assertEquals(0f, closeContentGone.originAlpha, 0.0001f)

        val closePureGlass = computeAudiobookMorphVisualPhases(bT = 0.36f, isOpening = false)
        assertEquals(0f, closePureGlass.ambientBgAlpha, 0.0001f)
        assertEquals(0f, closePureGlass.playerContentAlpha, 0.0001f)
        assertEquals(0f, closePureGlass.originAlpha, 0.0001f)

        val closeLanding = computeAudiobookMorphVisualPhases(bT = 0.06f, isOpening = false)
        assertEquals(1f, closeLanding.originAlpha, 0.0001f)
        assertEquals(0f, closeLanding.ambientBgAlpha, 0.0001f)
        assertEquals(0f, closeLanding.playerContentAlpha, 0.0001f)

        // Strict non-overlap invariant across the entire [0, 1] spectrum in BOTH directions
        for (step in 0..100) {
            val bT = step / 100f
            val open = computeAudiobookMorphVisualPhases(bT = bT, isOpening = true)
            assertFalse(
                "Opening bT=$bT must never overlap origin (${open.originAlpha}) and player (${open.playerContentAlpha})",
                open.originAlpha > 0.001f && open.playerContentAlpha > 0.001f,
            )
            val close = computeAudiobookMorphVisualPhases(bT = bT, isOpening = false)
            assertFalse(
                "Closing bT=$bT must never overlap origin (${close.originAlpha}) and player (${close.playerContentAlpha})",
                close.originAlpha > 0.001f && close.playerContentAlpha > 0.001f,
            )
            assertFalse(
                "Closing bT=$bT must never overlap origin (${close.originAlpha}) and dark fluid (${close.ambientBgAlpha})",
                close.originAlpha > 0.001f && close.ambientBgAlpha > 0.001f,
            )
        }
    }

    @Test
    fun morphCornerCurve_preservesOrganicRoundedCornersMidFlightAndSettlesCleanlyAtEdge() {
        val startPx = 81f // 27dp @ 3x
        val midPx = 102f // 34dp @ 3x
        val dragMaxPx = 108f // 36dp @ 3x
        assertEquals(startPx, computeAudiobookMorphCornerPx(0.0f, startPx, midPx, 0f, dragMaxPx), 0.01f)
        val midFlight = computeAudiobookMorphCornerPx(0.50f, startPx, midPx, 0f, dragMaxPx)
        assertTrue("Mid-flight corner should stay organically rounded (>= $startPx), got $midFlight", midFlight >= startPx)
        assertEquals(midPx, computeAudiobookMorphCornerPx(0.78f, startPx, midPx, 0f, dragMaxPx), 0.01f)
        assertEquals(0f, computeAudiobookMorphCornerPx(1.0f, startPx, midPx, 0f, dragMaxPx), 0.01f)
        assertEquals(dragMaxPx, computeAudiobookMorphCornerPx(1.0f, startPx, midPx, 1f, dragMaxPx), 0.01f)
    }

    @Test
    fun appleMusicPhases_coversMiniBarInFirst12PercentAndSeparatesControlsFromOrigin() {
        // Opening: opaque dark ambient blooms completely by p = 0.12f; mini-bar origin gone by 0.22f;
        // 1:1 controls start rising/fading at 0.42f and reach full alpha at 0.94f
        val open0 = computeAppleMusicAudiobookPhases(progress = 0f, isOpening = true)
        assertEquals(1f, open0.originAlpha, 0.0001f)
        assertEquals(0f, open0.ambientBgAlpha, 0.0001f)
        assertEquals(0f, open0.controlsAlpha, 0.0001f)
        assertEquals(26f, open0.controlsOffsetYDp, 0.01f)

        val open12 = computeAppleMusicAudiobookPhases(progress = 0.12f, isOpening = true)
        assertEquals(1f, open12.ambientBgAlpha, 0.0001f)
        assertEquals(0f, open12.controlsAlpha, 0.0001f)

        val open22 = computeAppleMusicAudiobookPhases(progress = 0.22f, isOpening = true)
        assertEquals(0f, open22.originAlpha, 0.0001f)
        assertEquals(0f, open22.controlsAlpha, 0.0001f)

        val open42 = computeAppleMusicAudiobookPhases(progress = 0.42f, isOpening = true)
        assertEquals(0f, open42.controlsAlpha, 0.0001f)
        assertEquals(26f, open42.controlsOffsetYDp, 0.01f)

        val openMid = computeAppleMusicAudiobookPhases(progress = 0.68f, isOpening = true)
        assertTrue("Expected controls mid-fade in (0, 1), got ${openMid.controlsAlpha}", openMid.controlsAlpha in 0.1f..0.9f)
        assertTrue("Expected controls offset mid-rise in (0, 26), got ${openMid.controlsOffsetYDp}", openMid.controlsOffsetYDp in 1f..25f)

        val open94 = computeAppleMusicAudiobookPhases(progress = 0.94f, isOpening = true)
        assertEquals(1f, open94.ambientBgAlpha, 0.0001f)
        assertEquals(1f, open94.controlsAlpha, 0.0001f)
        assertEquals(0f, open94.controlsOffsetYDp, 0.01f)

        // Closing / pull-down: controls fade out early by p = 0.50f so flying cover commands focus,
        // while dark ambient sheet stays 100% opaque down to p = 0.12f
        val close95 = computeAppleMusicAudiobookPhases(progress = 0.95f, isOpening = false)
        assertEquals(1f, close95.controlsAlpha, 0.0001f)
        val close50 = computeAppleMusicAudiobookPhases(progress = 0.50f, isOpening = false)
        assertEquals(0f, close50.controlsAlpha, 0.0001f)
        assertEquals(1f, close50.ambientBgAlpha, 0.0001f)
        assertEquals(0f, close50.originAlpha, 0.0001f)

        // Strict non-overlap between mini-bar origin and full-screen controls across all progress values
        for (step in 0..100) {
            val p = step / 100f
            val open = computeAppleMusicAudiobookPhases(progress = p, isOpening = true)
            assertFalse(
                "Opening p=$p must never overlap origin (${open.originAlpha}) and controls (${open.controlsAlpha})",
                open.originAlpha > 0.001f && open.controlsAlpha > 0.001f,
            )
            val close = computeAppleMusicAudiobookPhases(progress = p, isOpening = false)
            assertFalse(
                "Closing p=$p must never overlap origin (${close.originAlpha}) and controls (${close.controlsAlpha})",
                close.originAlpha > 0.001f && close.controlsAlpha > 0.001f,
            )
        }
    }

    @Test
    fun appleMusicSheetCornerAndCoverInterpolation_matchesExactEndpointsAndFallbackGeometry() {
        val startCorner = 81f // 27dp @ 3x
        val sheetCorner = 84f // 28dp @ 3x
        assertEquals(startCorner, computeAppleMusicSheetCornerPx(0f, startCorner, sheetCorner), 0.01f)
        assertEquals(sheetCorner, computeAppleMusicSheetCornerPx(0.50f, startCorner, sheetCorner), 0.01f)
        assertEquals(sheetCorner, computeAppleMusicSheetCornerPx(0.88f, startCorner, sheetCorner), 0.01f)
        assertEquals(0f, computeAppleMusicSheetCornerPx(1.0f, startCorner, sheetCorner), 0.01f)

        val sheetRect = Rect(left = 60f, top = 2000f, right = 1020f, bottom = 2162f)
        val measuredCover = Rect(left = 102f, top = 2027f, right = 180f, bottom = 2135f)
        assertEquals(measuredCover, resolveAudiobookStartCoverRect(measuredCover, sheetRect, density = 3f))

        val predictedCover = resolveAudiobookStartCoverRect(null, sheetRect, density = 3f)
        assertEquals(60f + 42f, predictedCover.left, 0.01f)
        assertEquals(78f, predictedCover.width, 0.01f)
        assertEquals(108f, predictedCover.height, 0.01f)
        assertEquals(sheetRect.center.y, predictedCover.center.y, 0.01f)

        val targetCover = Rect(left = 200f, top = 360f, right = 880f, bottom = 1330f)
        assertEquals(measuredCover, interpolateAudiobookCoverRect(measuredCover, targetCover, 0f))
        assertEquals(targetCover, interpolateAudiobookCoverRect(measuredCover, targetCover, 1f))
        assertEquals(measuredCover, interpolateAudiobookCoverRect(measuredCover, targetCover, -0.5f))
        assertEquals(targetCover, interpolateAudiobookCoverRect(measuredCover, targetCover, 1.5f))

        val mid = interpolateAudiobookCoverRect(measuredCover, targetCover, 0.5f)
        assertEquals((measuredCover.left + targetCover.left) * 0.5f, mid.left, 0.01f)
        assertEquals((measuredCover.top + targetCover.top) * 0.5f, mid.top, 0.01f)
        assertEquals((measuredCover.right + targetCover.right) * 0.5f, mid.right, 0.01f)
        assertEquals((measuredCover.bottom + targetCover.bottom) * 0.5f, mid.bottom, 0.01f)
    }

    @Test
    fun miniBarPullUpExpand_triggersPast44dpOrFastUpwardFlingAndRejectsSmallOrDownwardDrags() {
        val thresholdPx = 132f // 44dp @ 3x
        // Past -44dp always expands even at zero release velocity
        assertTrue(shouldMiniBarPullUpExpand(rawDeltaYPx = -132f, velocityYPxPerSec = 0f, thresholdPx = thresholdPx))
        assertTrue(shouldMiniBarPullUpExpand(rawDeltaYPx = -165f, velocityYPxPerSec = 100f, thresholdPx = thresholdPx))
        // Fast upward fling past 32% travel expands cleanly
        assertTrue(shouldMiniBarPullUpExpand(rawDeltaYPx = -48f, velocityYPxPerSec = -1100f, thresholdPx = thresholdPx))
        // Small upward wiggle or slow sub-threshold drag rebounds instead of expanding
        assertFalse(shouldMiniBarPullUpExpand(rawDeltaYPx = -30f, velocityYPxPerSec = -200f, thresholdPx = thresholdPx))
        assertFalse(shouldMiniBarPullUpExpand(rawDeltaYPx = -90f, velocityYPxPerSec = -400f, thresholdPx = thresholdPx))
        // Downward or zero drag never expands
        assertFalse(shouldMiniBarPullUpExpand(rawDeltaYPx = 0f, velocityYPxPerSec = 0f, thresholdPx = thresholdPx))
        assertFalse(shouldMiniBarPullUpExpand(rawDeltaYPx = 60f, velocityYPxPerSec = -1500f, thresholdPx = thresholdPx))
    }

    @Test
    fun liquidAudiobookMorph_hidesPhantomCoverFromReaderStripAndPreservesTranslucentGlassTransition() {
        // ReaderStrip has no thumbnail cover -> MUST NOT spawn external flying cover that collides with ReaderDock!
        assertFalse(shouldShowAudiobookFlyingCover(AudiobookMorphOriginStyle.ReaderStrip))
        assertTrue(shouldShowAudiobookFlyingCover(AudiobookMorphOriginStyle.HomeMiniBar))

        // Opening starts as translucent Liquid Glass with specular rim (zero opaque black slab at p=0.12)
        val openEarly = computeLiquidAudiobookMorphPhases(progress = 0.12f, isOpening = true)
        assertEquals(0f, openEarly.ambientBgAlpha, 0.0001f)
        assertEquals(1f, openEarly.glassShellAlpha, 0.0001f)
        assertEquals(1f, openEarly.opticalRimAlpha, 0.0001f)

        val openMid = computeLiquidAudiobookMorphPhases(progress = 0.45f, isOpening = true)
        assertTrue("Ambient should bloom mid-flight", openMid.ambientBgAlpha in 0.2f..0.85f)
        assertTrue("Hero cover inside shell should bloom mid-flight", openMid.coverInsideAlpha in 0.2f..0.85f)

        val openFull = computeLiquidAudiobookMorphPhases(progress = 1f, isOpening = true)
        assertEquals(1f, openFull.ambientBgAlpha, 0.0001f)
        assertEquals(1f, openFull.coverInsideAlpha, 0.0001f)
        assertEquals(1f, openFull.controlsAlpha, 0.0001f)
        assertEquals(0f, openFull.opticalRimAlpha, 0.0001f)

        // Closing retreats dark ambient back into translucent crystal glass before landing in strip
        val closeLanding = computeLiquidAudiobookMorphPhases(progress = 0.14f, isOpening = false)
        assertEquals(0f, closeLanding.ambientBgAlpha, 0.0001f)
        assertEquals(1f, closeLanding.glassShellAlpha, 0.0001f)
        assertEquals(0f, closeLanding.controlsAlpha, 0.0001f)
        assertEquals(1f, closeLanding.opticalRimAlpha, 0.0001f)
    }

    @Test
    fun playerThemeColors_enforcesAlwaysWhiteHighContrastTypographyAcrossCoversAndMaterialTiers() {
        val testCovers = listOf(
            Color.White to Color(0xFFFFF8DC), // blinding white / cream cover
            Color(0xFFF6E7B4) to Color(0xFFFFD8E4), // bright pastel light-novel cover
            Color(0xFF8C2D3B) to Color(0xFF2F4B7C), // rich wine / indigo cover
            Color.Black to Color(0xFF0A0A0E), // pitch black cover
        )
        for (material in SurfaceMaterialMode.entries) {
            for ((primary, secondary) in testCovers) {
                val colors = buildAudioPlayerThemeColors(
                    coverPrimary = primary,
                    coverSecondary = secondary,
                    surfaceMaterial = material,
                )
                // Always-white Apple Music typography regardless of system Light/Dark mode
                assertEquals(Color.White, colors.inkPrimary)
                assertTrue("Secondary alpha must stay in 0.62..0.68", colors.inkSecondary.alpha in 0.62f..0.68f)
                assertTrue("Muted alpha must stay in 0.34..0.42", colors.inkMuted.alpha in 0.34f..0.42f)
                assertTrue("Active track alpha must stay >= 0.90", colors.trackActive.alpha >= 0.90f)
                assertTrue("Inactive track alpha must stay in 0.18..0.25", colors.trackInactive.alpha in 0.18f..0.25f)

                // Always deep dark fluid base backdrop with >= 10:1 white text contrast
                assertTrue(
                    "Expected dark fluid baseBg luminance < 0.10 for $primary in $material, got ${colors.baseBg.luminance()}",
                    colors.baseBg.luminance() < 0.10f,
                )
                val primaryContrast = contrastRatio(colors.inkPrimary, colors.baseBg)
                assertTrue(
                    "Expected WCAG contrast >= 10.0 for white text over baseBg, got $primaryContrast",
                    primaryContrast >= 10.0,
                )

                // Strict Apple Music white square active pill + deep inverted dark icon tint
                assertTrue("Active square bg must be pure white >= 0.92 alpha", colors.activeSquareBg.alpha >= 0.92f)
                assertTrue("Active square bg must be bright white", colors.activeSquareBg.luminance() >= 0.95f)
                val activeSquareContrast = contrastRatio(colors.activeSquareIconTint, Color.White)
                assertTrue(
                    "Expected deep inverted icon contrast >= 9.0 on white square, got $activeSquareContrast",
                    activeSquareContrast >= 9.0,
                )

                // Popovers stay dark translucent glass on the dark fluid canvas
                assertTrue("Popover tint must stay dark", colors.popoverTint.luminance() < 0.10f)
                if (material.usesRealtimeBackdrop) {
                    assertTrue("Realtime glass popover should stay translucent", colors.popoverTint.alpha in 0.40f..0.70f)
                } else {
                    assertTrue("CleanMinimal popover should stay crisp opaque", colors.popoverTint.alpha >= 0.90f)
                }
            }
        }
    }
}
