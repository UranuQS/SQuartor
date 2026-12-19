package com.squartor.reader.ui

import com.squartor.reader.ui.components.IOS_PUSH_PARALLAX_RATIO
import com.squartor.reader.ui.components.PredictiveBackSpringTracker
import com.squartor.reader.ui.components.SYSTEM_EDGE_RESERVE_DP
import com.squartor.reader.ui.components.computeForegroundPushTranslationX
import com.squartor.reader.ui.components.computePredictiveBackVisualProgress
import com.squartor.reader.ui.components.computeSwipeBackCommitDecision
import com.squartor.reader.ui.components.computeUnderlyingParallaxScrimAlpha
import com.squartor.reader.ui.components.computeUnderlyingParallaxTranslationX
import com.squartor.reader.ui.components.shouldLockInSwipeBack
import com.squartor.reader.ui.components.stepCriticallyDampedSpring
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PredictiveBackSubpageHostTest {

    @Test
    fun `predictive back visual progress is monotonic clamped and responsive`() {
        assertEquals(0f, computePredictiveBackVisualProgress(-0.4f), 1e-6f)
        assertEquals(0f, computePredictiveBackVisualProgress(0f), 1e-6f)
        assertEquals(1f, computePredictiveBackVisualProgress(1f), 1e-6f)
        assertEquals(1f, computePredictiveBackVisualProgress(1.8f), 1e-6f)

        var prev = -1f
        for (i in 0..100) {
            val raw = i / 100f
            val mapped = computePredictiveBackVisualProgress(raw)
            assertTrue("mapped($raw)=$mapped should be >= prev=$prev", mapped >= prev)
            assertTrue("mapped($raw)=$mapped should stay in [0,1]", mapped in 0f..1f)
            prev = mapped
        }
        val mid = computePredictiveBackVisualProgress(0.5f)
        assertTrue("mid-drag visual progress ($mid) should gently lead raw 0.5f without overshoot", mid in 0.51f..0.60f)
    }

    @Test
    fun `underlying parallax matches exact iOS -33 percent shift`() {
        assertEquals(0.33f, IOS_PUSH_PARALLAX_RATIO, 1e-6f)
        assertEquals(0f, computeUnderlyingParallaxTranslationX(1080f, 0f), 1e-4f)
        assertEquals(0f, computeUnderlyingParallaxTranslationX(0f, 1f), 1e-4f)
        assertEquals(-1080f * 0.33f, computeUnderlyingParallaxTranslationX(1080f, 1f), 1e-3f)
        assertEquals(-1080f * 0.33f * 0.5f, computeUnderlyingParallaxTranslationX(1080f, 0.5f), 1e-3f)
    }

    @Test
    fun `foreground push translation glides smoothly from 0 to full width`() {
        assertEquals(0f, computeForegroundPushTranslationX(1080f, 1f), 1e-4f)
        assertEquals(1080f, computeForegroundPushTranslationX(1080f, 0f), 1e-3f)
        assertEquals(540f, computeForegroundPushTranslationX(1080f, 0.5f), 1e-3f)
        assertEquals(0f, computeForegroundPushTranslationX(-10f, 0.4f), 1e-4f)
    }

    @Test
    fun `underlying parallax scrim scales cleanly for light and dark themes`() {
        assertEquals(0f, computeUnderlyingParallaxScrimAlpha(0f, isLight = true), 1e-6f)
        assertEquals(0f, computeUnderlyingParallaxScrimAlpha(0f, isLight = false), 1e-6f)
        assertEquals(0.12f, computeUnderlyingParallaxScrimAlpha(1f, isLight = true), 1e-5f)
        assertEquals(0.28f, computeUnderlyingParallaxScrimAlpha(1f, isLight = false), 1e-5f)
        assertTrue(
            computeUnderlyingParallaxScrimAlpha(0.5f, isLight = false) >
                computeUnderlyingParallaxScrimAlpha(0.5f, isLight = true),
        )
    }

    @Test
    fun `manifest explicitly enables Android 16 predictive back callbacks`() {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
            File("android/app/src/main/AndroidManifest.xml"),
        )
        val manifest = candidates.firstOrNull { it.isFile }
        assertTrue("AndroidManifest.xml should be discoverable from unit test cwd", manifest != null)
        val text = manifest!!.readText()
        assertTrue(
            "AndroidManifest.xml must declare android:enableOnBackInvokedCallback=\"true\"",
            text.contains("""android:enableOnBackInvokedCallback="true""""),
        )
    }

    @Test
    fun `telegram swipe-back lock-in reserves both system edges and protects vertical scroll`() {
        val w = 1080f
        val d = 2.625f
        assertEquals(36f, SYSTEM_EDGE_RESERVE_DP, 1e-4f)
        // Left & right system edge bands (36dp each) must NEVER be intercepted
        assertFalse(shouldLockInSwipeBack(downX = 20f * d, dx = 30f * d, absDy = 0f, widthPx = w, density = d))
        assertFalse(shouldLockInSwipeBack(downX = w - 20f * d, dx = 30f * d, absDy = 0f, widthPx = w, density = d))
        // Mid-screen requires strong horizontal dominance (2.5x) & travel (22dp)
        assertFalse(shouldLockInSwipeBack(downX = 180f * d, dx = 16f * d, absDy = 2f * d, widthPx = w, density = d))
        assertTrue(shouldLockInSwipeBack(downX = 180f * d, dx = 25f * d, absDy = 8f * d, widthPx = w, density = d))
        assertFalse(shouldLockInSwipeBack(downX = 180f * d, dx = 25f * d, absDy = 15f * d, widthPx = w, density = d))
    }

    @Test
    fun `telegram swipe-back commit decision handles distance, right fling, and left cancel`() {
        val d = 2.625f
        // Past 32% drag with neutral velocity commits
        assertTrue(computeSwipeBackCommitDecision(dragProgress = 0.35f, velocityXPxPerSec = 0f, density = d))
        // Below 32% drag with slow velocity cancels
        assertFalse(computeSwipeBackCommitDecision(dragProgress = 0.25f, velocityXPxPerSec = 200f * d, density = d))
        // Fast rightward fling past 6% commits immediately
        assertTrue(computeSwipeBackCommitDecision(dragProgress = 0.12f, velocityXPxPerSec = 1100f * d, density = d))
        // Active leftward fling cancels even past 50% drag
        assertFalse(computeSwipeBackCommitDecision(dragProgress = 0.55f, velocityXPxPerSec = -500f * d, density = d))
    }

    @Test
    fun `critically damped predictive back smoother eliminates binder bursts with zero overshoot`() {
        val tracker = PredictiveBackSpringTracker(initialPosition = 1f)
        // Simulate 60Hz quantized SystemUI Binder bursts (jump every 3rd 144Hz VSync frame)
        val dt144 = 1f / 144f
        var prev = tracker.position
        var maxFrameJump = 0f
        var movedFrames = 0
        val binderTargets = floatArrayOf(0.92f, 0.80f, 0.68f, 0.56f, 0.44f, 0.44f, 0.44f, 0.44f)
        for (frame in 0 until 24) {
            if (frame % 3 == 0) {
                tracker.target = binderTargets[frame / 3]
            }
            val pos = tracker.step(dt144)
            assertTrue("pos ($pos) must stay strictly <= prev ($prev) with zero overshoot", pos <= prev + 1e-5f)
            assertTrue("pos ($pos) must never overshoot final target 0.44f", pos >= 0.44f - 1e-5f)
            val step = prev - pos
            if (step > 0.0005f) movedFrames++
            if (step > maxFrameJump) maxFrameJump = step
            prev = pos
        }
        // Raw binder step was 0.12 (12% screen width in 1 frame); smoothed 144Hz max step must be far smaller & continuous
        assertTrue("Expected smooth continuous motion across 144Hz frames, moved=$movedFrames", movedFrames >= 20)
        assertTrue("Expected max 144Hz frame step < 0.045f (raw burst was 0.12f), got=$maxFrameJump", maxFrameJump < 0.045f)

        // Direct step convergence & zero overshoot at 60Hz
        var st = stepCriticallyDampedSpring(1f, 0f, 0.5f, 1f / 60f)
        repeat(40) {
            st = stepCriticallyDampedSpring(st.position, st.velocity, 0.5f, 1f / 60f)
            assertTrue("Never overshoots 0.5f", st.position >= 0.5f - 1e-5f)
        }
        assertEquals(0.5f, st.position, 1e-4f)
    }
}
