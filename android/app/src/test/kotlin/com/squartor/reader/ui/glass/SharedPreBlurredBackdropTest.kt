package com.squartor.reader.ui.glass

import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import com.squartor.reader.WATERFALL_MIN_BAKE_INTERVAL_MS
import com.squartor.reader.model.SurfaceMaterialMode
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
    fun resolvePreBlurDownsampleScale_bypassesLiquidGlassAndUsesQuarterResForFrosted() {
        assertEquals(0f, resolvePreBlurDownsampleScale(0f, SurfaceMaterialMode.liquidGlass), 0.0001f)
        assertEquals(0f, resolvePreBlurDownsampleScale(0.001f, SurfaceMaterialMode.liquidGlass), 0.0001f)
        for (blur in listOf(0.05f, 0.25f, 0.28f, 0.50f, 0.75f, 1.0f)) {
            assertEquals(
                "LiquidGlass must bypass shared pre-blur (0f) for crystal-clear full-res refraction at blur=$blur",
                0f,
                resolvePreBlurDownsampleScale(blur, SurfaceMaterialMode.liquidGlass),
                0.0001f,
            )
            assertEquals(
                "FrostedGlass must use 0.25f (driven by 2x cascade pyramid) for blur=$blur",
                0.25f,
                resolvePreBlurDownsampleScale(blur, SurfaceMaterialMode.frostedGlass),
                0.0001f,
            )
            assertEquals(
                "CleanMinimal must bypass shared pre-blur for blur=$blur",
                0f,
                resolvePreBlurDownsampleScale(blur, SurfaceMaterialMode.cleanMinimal),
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
        assertEquals(0f, computeSharedPreBlurFullResDp(0.50f, SurfaceMaterialMode.liquidGlass), 0.0001f)
        assertEquals(0f, computeSharedPreBlurFullResDp(1.0f, SurfaceMaterialMode.liquidGlass), 0.0001f)

        val frostedMinDp = computeSharedPreBlurFullResDp(0f, SurfaceMaterialMode.frostedGlass)
        val frostedMaxDp = computeSharedPreBlurFullResDp(1.0f, SurfaceMaterialMode.frostedGlass)
        assertTrue("FrostedGlass blur dp must stay positive and monotonic", frostedMaxDp > frostedMinDp && frostedMinDp >= 2.5f)
        assertEquals(0f, computeSharedPreBlurFullResDp(0.5f, SurfaceMaterialMode.cleanMinimal), 0.0001f)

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
