package com.squartor.reader.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiquidGlassPrimitivesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun liquidGlassRubberBand_isSymmetricMonotonicAndBounded() {
        assertEquals(0f, liquidGlassRubberBand(0f, 20f), 0.0001f)
        assertEquals(0f, liquidGlassRubberBand(50f, 0f), 0.0001f)
        assertEquals(0f, liquidGlassRubberBand(50f, -10f), 0.0001f)

        val limit = 24f
        val p1 = liquidGlassRubberBand(10f, limit)
        val p2 = liquidGlassRubberBand(40f, limit)
        val p3 = liquidGlassRubberBand(400f, limit)
        assertTrue(p1 > 0f && p1 < p2 && p2 < p3 && p3 < limit)
        assertEquals(-p2, liquidGlassRubberBand(-40f, limit), 0.0001f)
        assertTrue(abs(liquidGlassRubberBand(10_000f, limit)) < limit)
    }

    @Test
    fun liquidGlassOrb_commitsTapWithLiveBoundsAndCancelsOversizedDrag() {
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var tapCount = 0
        var lastBounds: Rect? = null
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                LiquidGlassOrb(
                    onTap = { rect ->
                        tapCount++
                        lastBounds = rect
                    },
                    palette = palette,
                    size = 44.dp,
                    backdrop = backdrop,
                    contentDescription = "退出阅读",
                ) {
                    Text("X")
                }
            }
        }
        composeRule.waitForIdle()

        // Semantics click commits cleanly with resting bounds
        composeRule.onNodeWithContentDescription("退出阅读").performClick()
        composeRule.waitForIdle()
        assertEquals(1, tapCount)
        assertNotNull(lastBounds)
        assertTrue(lastBounds!!.width > 0f && lastBounds!!.height > 0f)

        // Large drag well beyond 44dp commitRadius rebounds without firing tap
        composeRule.onNodeWithContentDescription("退出阅读").performTouchInput {
            down(center)
            moveBy(Offset(260f, 180f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, tapCount)
    }

    @Test
    fun liquidGlassCapsule_multiChildAllowsChildTapAndInterceptsCapsuleDrag() {
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var searchClicks = 0
        var galleryClicks = 0
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                FusedGlassCapsule(
                    actions = listOf(
                        FusedCapsuleAction(
                            key = "search",
                            icon = Icons.Rounded.Search,
                            contentDescription = "全书搜索",
                            onClick = { searchClicks++ },
                        ),
                        FusedCapsuleAction(
                            key = "gallery",
                            icon = Icons.Rounded.Collections,
                            contentDescription = "书内插图",
                            onClick = { galleryClicks++ },
                        ),
                    ),
                    palette = palette,
                    backdrop = backdrop,
                )
            }
        }
        composeRule.waitForIdle()

        // Tap child button directly
        composeRule.onNodeWithContentDescription("全书搜索").performClick()
        composeRule.waitForIdle()
        assertEquals(1, searchClicks)
        assertEquals(0, galleryClicks)

        // Dragging on top of the child icon past dragSlop engages whole-capsule drag & cancels child click
        composeRule.onNodeWithContentDescription("书内插图").performTouchInput {
            down(center)
            moveBy(Offset(140f, 80f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(0, galleryClicks)
        assertEquals(1, searchClicks)
    }

    @Test
    fun liquidGlassCapsule_singleActionAndZeroBlurDirectAgslComposeCleanly() {
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var taps = 0
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(glassBlurLevel = 0f),
                LocalVitroBackdrop provides backdrop,
            ) {
                LiquidGlassCapsule(
                    palette = palette,
                    modifier = Modifier
                        .width(200.dp)
                        .height(54.dp),
                    shape = CircleShape,
                    style = ReadingStyle(glassBlurLevel = 0f),
                    backdrop = backdrop,
                    contentDescription = "书籍进度条",
                    onTap = { taps++ },
                ) {
                    Row {
                        Box(modifier = Modifier.size(20.dp))
                        Text("序章")
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("书籍进度条").performClick()
        composeRule.waitForIdle()
        assertEquals(1, taps)
    }
}
