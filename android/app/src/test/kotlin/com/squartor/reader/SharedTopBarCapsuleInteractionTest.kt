package com.squartor.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.rememberGlasmioPressGlowDriver
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SharedTopBarCapsuleInteractionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sharedTopRightCapsuleInteractive_preservesChildClickBlocksDoubleParentClickAndInterceptsDrag() {
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var parentClicks = 0
        var childSearchClicks = 0
        var childMoreClicks = 0

        composeRule.setContent {
            val density = LocalDensity.current
            val widthPx = with(density) { 132.dp.toPx() }
            val glowDriver = rememberGlasmioPressGlowDriver()
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .width(132.dp)
                    .height(44.dp)
                    .sharedTopRightCapsuleInteractive(
                        maxPullDp = 24.dp,
                        palette = palette,
                        visibleWidthPxProvider = { widthPx },
                        isDarkSurfaceProvider = { false },
                        alignRight = true,
                        enabled = true,
                        clickEnabled = true,
                        glowDriver = glowDriver,
                        onClick = { parentClicks++ },
                    ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .semantics { contentDescription = "顶部搜索" }
                            .clickable { childSearchClicks++ },
                    ) {
                        Text("S")
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .semantics { contentDescription = "顶部更多" }
                            .clickable { childMoreClicks++ },
                    ) {
                        Text("M")
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Tapping inner child button invokes child ONLY (no duplicate parent click)
        composeRule.onNodeWithContentDescription("顶部搜索").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, childSearchClicks)
        assertEquals(0, childMoreClicks)
        assertEquals(0, parentClicks)

        // Dragging on top of inner child button past touchSlop engages whole-capsule drag & cancels child click
        composeRule.onNodeWithContentDescription("顶部更多").performTouchInput {
            down(center)
            moveBy(Offset(140f, 80f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, childSearchClicks)
        assertEquals(0, childMoreClicks)
        assertEquals(0, parentClicks)
    }

    @Test
    fun sharedTopRightCapsuleInteractive_commitsParentClickOnBareOrb() {
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var orbClicks = 0

        composeRule.setContent {
            val density = LocalDensity.current
            val orbPx = with(density) { 44.dp.toPx() }
            val glowDriver = rememberGlasmioPressGlowDriver()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .semantics { contentDescription = "主题圆球" }
                    .sharedTopRightCapsuleInteractive(
                        maxPullDp = 24.dp,
                        palette = palette,
                        visibleWidthPxProvider = { orbPx },
                        isDarkSurfaceProvider = { false },
                        alignRight = true,
                        enabled = true,
                        clickEnabled = true,
                        glowDriver = glowDriver,
                        onClick = { orbClicks++ },
                    ),
            ) {
                Text("☀")
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("主题圆球").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, orbClicks)
    }
}
