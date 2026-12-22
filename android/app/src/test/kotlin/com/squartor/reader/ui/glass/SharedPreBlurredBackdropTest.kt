package com.squartor.reader.ui.glass

import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import com.squartor.reader.WATERFALL_MIN_BAKE_INTERVAL_MS
import io.github.itshedimisawi.vitro.GlassBackdrop
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedPreBlurredBackdropTest {

    @Test
    fun resolvePreBlurDownsampleScale_bypassesAtZeroAndHonorsScaleAboveZero() {
        assertEquals(0f, resolvePreBlurDownsampleScale(0f), 0.0001f)
        assertEquals(0f, resolvePreBlurDownsampleScale(0.001f), 0.0001f)
        for (blur in listOf(0.05f, 0.25f, 0.28f, 0.50f, 0.75f, 1.0f)) {
            assertEquals(
                "LiquidGlass must default to 0.5f shared pre-blur scale at blur=$blur",
                0.5f,
                resolvePreBlurDownsampleScale(blur),
                0.0001f,
            )
            assertEquals(
                "LiquidGlass must honor custom 0.35f scale at blur=$blur",
                0.35f,
                resolvePreBlurDownsampleScale(blur, liquidPreBlurScale = 0.35f),
                0.0001f,
            )
            assertEquals(
                "LiquidGlass must clamp scale into [0.25f, 0.5f] at blur=$blur",
                0.25f,
                resolvePreBlurDownsampleScale(blur, liquidPreBlurScale = 0.10f),
                0.0001f,
            )
        }
    }

    @Test
    fun requiresTwoStageCascadePyramid_enablesCascadeStrictlyForQuarterResAndBelow() {
        assertFalse(requiresTwoStageCascadePyramid(0f))
        assertFalse(requiresTwoStageCascadePyramid(0.5f))
        assertFalse(requiresTwoStageCascadePyramid(0.35f))
        assertTrue(requiresTwoStageCascadePyramid(0.25f))
        assertTrue(requiresTwoStageCascadePyramid(0.167f))
        assertTrue(requiresTwoStageCascadePyramid(0.125f))
    }

    @Test
    fun blurRadiusScaling_preservesOpticalDensityAcrossHalfAndQuarterRes() {
        val density = 3.0f
        assertEquals(0f, computeSharedPreBlurFullResDp(0f), 0.0001f)
        assertEquals(0f, computeSharedPreBlurFullResDp(0.001f), 0.0001f)

        val midDp = computeSharedPreBlurFullResDp(0.50f)
        val maxDp = computeSharedPreBlurFullResDp(1.0f)
        assertTrue("Shared pre-blur dp must stay positive and monotonic: mid=$midDp max=$maxDp", maxDp > midDp && midDp > 2.0f)
        assertEquals(5.6f, maxDp, 0.01f)

        // Proportional optical blur radius across 0.5f and 0.25f downsampling tiers
        val fullResPx = 16.0f * density
        val radiusAtHalf = computePreBlurDownsampledRadiusPx(fullResPx, 0.5f)
        val radiusAtQuarter = computePreBlurDownsampledRadiusPx(fullResPx, 0.25f)
        assertEquals(fullResPx, radiusAtHalf / 0.5f, 0.01f)
        assertEquals(fullResPx, radiusAtQuarter / 0.25f, 0.01f)
        assertEquals(radiusAtHalf, radiusAtQuarter * 2f, 0.01f)

        // Clamp bounds [0.5f, 48f]
        assertEquals(0.5f, computePreBlurDownsampledRadiusPx(0.1f, 0.25f), 0.0001f)
        assertEquals(48f, computePreBlurDownsampledRadiusPx(500f, 0.5f), 0.0001f)
    }

    @Test
    fun waterfallMinBakeInterval_isPacedToAvoidIdleGaussianThrashing() {
        assertTrue(
            "WATERFALL_MIN_BAKE_INTERVAL_MS should stay paced in [64, 120]ms to avoid 48Hz idle Gaussian jank, was $WATERFALL_MIN_BAKE_INTERVAL_MS",
            WATERFALL_MIN_BAKE_INTERVAL_MS in 64L..120L,
        )
    }

    @Test
    fun syncVitroBackdropCoordinates_repairsNullSourceFromAttachedFallbackAndNeverClobbers() {
        val layer = allocateStubGraphicsLayer()
        val source = newGlassBackdrop(layer)
        val target = newGlassBackdrop(layer)
        val attachedCoords = fakeLayoutCoordinates(attached = true)
        val detachedCoords = fakeLayoutCoordinates(attached = false)

        // Initially both backdrops have null coordinates
        assertNull(readAttachedVitroBackdropCoordinates(source))
        assertNull(readAttachedVitroBackdropCoordinates(target))

        // Detached fallback must not be written
        syncVitroBackdropCoordinates(from = source, to = target, fallbackCoords = detachedCoords)
        assertNull(readAttachedVitroBackdropCoordinates(source))
        assertNull(readAttachedVitroBackdropCoordinates(target))

        // Attached fallback repairs BOTH null source AND target
        syncVitroBackdropCoordinates(from = source, to = target, fallbackCoords = attachedCoords)
        assertSame(attachedCoords, readAttachedVitroBackdropCoordinates(source))
        assertSame(attachedCoords, readAttachedVitroBackdropCoordinates(target))

        // Subsequent sync from a null/detached backdrop must NEVER clobber target's attached coords
        val emptySource = newGlassBackdrop(layer)
        syncVitroBackdropCoordinates(from = emptySource, to = target, fallbackCoords = null)
        assertSame(attachedCoords, readAttachedVitroBackdropCoordinates(target))
        syncVitroBackdropCoordinates(from = emptySource, to = target, fallbackCoords = detachedCoords)
        assertSame(attachedCoords, readAttachedVitroBackdropCoordinates(target))
    }

    @Test
    fun findPreBlurredBackdrop_matchesIsolatedCopiesSharingOutputLayer() {
        val outputLayer = allocateStubGraphicsLayer()
        val otherLayer = allocateStubGraphicsLayer()
        val primaryBackdrop = newGlassBackdrop(outputLayer)
        val isolatedCopy = newGlassBackdrop(outputLayer)
        val unrelatedBackdrop = newGlassBackdrop(otherLayer)

        val holder = SharedPreBlurredVitroBackdrop(
            halfResLayer = allocateStubGraphicsLayer(),
            downsampleLayer = allocateStubGraphicsLayer(),
            bakedLayer = allocateStubGraphicsLayer(),
            bottomHalfResLayer = allocateStubGraphicsLayer(),
            bottomDownsampleLayer = allocateStubGraphicsLayer(),
            bottomBakedLayer = allocateStubGraphicsLayer(),
            outputLayer = outputLayer,
            backdrop = primaryBackdrop,
        )
        val holders = listOf(holder)

        assertSame(holder, findPreBlurredBackdrop(primaryBackdrop, holders))
        assertSame(holder, findPreBlurredBackdrop(isolatedCopy, holders))
        assertNull(findPreBlurredBackdrop(unrelatedBackdrop, holders))
        assertNull(findPreBlurredBackdrop(null, holders))
        assertFalse(holder.isFullFrameBaked)
    }

    @Test
    fun shouldRunRootSharedPreBlurBake_upgradesDualBandToFullFrameDuringHeroFreezeOnce() {
        // Resting Tab 1 dual-band bake (top+bottom only) + Series modal opens under hero freeze:
        // MUST trigger one immediate full-frame bake so middle-screen Liquid Glass orbs never
        // sample unbaked (0, 0, 0, 0) black void.
        assertTrue(
            shouldRunRootSharedPreBlurBake(
                useSharedPreBlur = true,
                needRootBackdrop = true,
                heroFreezeCapturing = true,
                hasBaked = true,
                isFullFrameBaked = false,
                matchesBlurConfig = true,
                heroPatchDirty = false,
                anyMiddleOverlayOpen = true,
            ),
        )
        // Once full-frame is baked with matching blur config, stay frozen (0 redundant bakes).
        assertFalse(
            shouldRunRootSharedPreBlurBake(
                useSharedPreBlur = true,
                needRootBackdrop = true,
                heroFreezeCapturing = true,
                hasBaked = true,
                isFullFrameBaked = true,
                matchesBlurConfig = true,
                heroPatchDirty = false,
                anyMiddleOverlayOpen = true,
            ),
        )
        // Normal book Hero launch (no middle overlay) preserves zero-rebake freeze.
        assertFalse(
            shouldRunRootSharedPreBlurBake(
                useSharedPreBlur = true,
                needRootBackdrop = true,
                heroFreezeCapturing = true,
                hasBaked = true,
                isFullFrameBaked = false,
                matchesBlurConfig = true,
                heroPatchDirty = false,
                anyMiddleOverlayOpen = false,
            ),
        )
        // Blur config change while middle overlay is open re-bakes full-frame cleanly.
        assertTrue(
            shouldRunRootSharedPreBlurBake(
                useSharedPreBlur = true,
                needRootBackdrop = true,
                heroFreezeCapturing = true,
                hasBaked = true,
                isFullFrameBaked = true,
                matchesBlurConfig = false,
                heroPatchDirty = false,
                anyMiddleOverlayOpen = true,
            ),
        )
    }

    private fun allocateStubGraphicsLayer(): GraphicsLayer {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafeField = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = theUnsafeField.get(null)
        val allocateInstance = unsafeClass.getMethod("allocateInstance", Class::class.java)
        return allocateInstance.invoke(unsafe, GraphicsLayer::class.java) as GraphicsLayer
    }

    private fun newGlassBackdrop(layer: GraphicsLayer): GlassBackdrop {
        val ctor = GlassBackdrop::class.java.getDeclaredConstructor(GraphicsLayer::class.java)
            .apply { isAccessible = true }
        return ctor.newInstance(layer)
    }

    private fun fakeLayoutCoordinates(attached: Boolean): LayoutCoordinates =
        Proxy.newProxyInstance(
            LayoutCoordinates::class.java.classLoader,
            arrayOf(LayoutCoordinates::class.java),
        ) { proxy, method, args ->
            when (method.name) {
                "isAttached" -> attached
                "equals" -> proxy === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "FakeLayoutCoordinates(attached=$attached)"
                else -> throw UnsupportedOperationException("Unexpected call: ${method.name}")
            }
        } as LayoutCoordinates
}
