package com.squartor.reader.ui.glass

import androidx.compose.ui.graphics.Color
import com.squartor.reader.model.LightWaterfallFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterfallCoverBackdropEffectTest {

    @Test
    fun buildWaterfallCoverDissolveStops_isMonotonicAndFinishesSolidCanvasAcrossAllFilters() {
        val seeds = listOf(Color(0xFF3E8E95), Color(0xFF7B61FF), Color(0xFFD65D4E), Color(0xFF888888))
        for (isLight in listOf(true, false)) {
            val canvasBg = if (isLight) Color.White else Color.Black
            for (filter in LightWaterfallFilter.entriesFor(isLight)) {
                for (seed in seeds) {
                    val wash = computeWaterfallColorWashPalette(seed, isLight)
                    val stops = buildWaterfallCoverDissolveStops(
                        wash = wash,
                        canvasBg = canvasBg,
                        isLight = isLight,
                        filterMode = filter,
                    )
                    assertTrue("Expected >= 18 stops for $filter/$isLight", stops.size >= 18)
                    assertEquals(0f, stops.first().first, 0.0001f)
                    assertEquals(1f, stops.last().first, 0.0001f)
                    assertEquals(canvasBg, stops.last().second)

                    // Second-to-last stop (at yEnd = 0.94f) must already be 100% solid canvasBg
                    val endStop = stops[stops.size - 2]
                    assertTrue("yEnd should finish above bottom edge: ${endStop.first}", endStop.first in 0.90f..0.98f)
                    assertEquals(1f, endStop.second.alpha, 0.0001f)
                    assertEquals(canvasBg.red, endStop.second.red, 0.002f)
                    assertEquals(canvasBg.green, endStop.second.green, 0.002f)
                    assertEquals(canvasBg.blue, endStop.second.blue, 0.002f)

                    // Stop positions must be strictly non-decreasing and alphas finite in [0, 1]
                    for (i in stops.indices) {
                        val (pos, col) = stops[i]
                        assertTrue("Position out of range: $pos", pos in 0f..1f)
                        assertTrue("Alpha out of range: ${col.alpha}", col.alpha in 0f..1f)
                        if (i > 0) {
                            assertTrue(
                                "Stops must be non-decreasing at $i: ${stops[i - 1].first} -> $pos",
                                pos >= stops[i - 1].first,
                            )
                        }
                    }
                }
            }
        }
    }
}
