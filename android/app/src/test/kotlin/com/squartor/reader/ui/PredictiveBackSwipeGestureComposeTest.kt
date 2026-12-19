package com.squartor.reader.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.squartor.reader.ui.components.PredictiveBackSubpageHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h900dp")
class PredictiveBackSwipeGestureComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun swipeRight_onClickableItemInsideLazyColumn_dismissesWithoutFiringChildClick() {
        var visible by mutableStateOf(true)
        var dismissedCount by mutableIntStateOf(0)
        var itemClickCount by mutableIntStateOf(0)
        var minObservedPresence by mutableFloatStateOf(1f)

        composeRule.setContent {
            Box(modifier = Modifier.fillMaxSize()) {
                PredictiveBackSubpageHost(
                    visible = visible,
                    isLight = true,
                    onDismiss = {
                        dismissedCount++
                        visible = false
                    },
                    onPresenceChanged = { p ->
                        if (p < minObservedPresence) minObservedPresence = p
                    },
                    modifier = Modifier.testTag("subpage_host"),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("subpage_list"),
                    ) {
                        items(20) { idx ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(90.dp)
                                    .testTag("row_$idx")
                                    .clickable { itemClickCount++ },
                            ) {
                                Text("Row $idx")
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("row_2").performTouchInput {
            swipeRight(
                startX = width * 0.25f,
                endX = width * 0.85f,
                durationMillis = 220L,
            )
        }
        composeRule.waitForIdle()

        assertTrue("minObservedPresence ($minObservedPresence) should drop during drag", minObservedPresence < 0.7f)
        assertEquals("swipe right on clickable row inside LazyColumn should dismiss subpage", 1, dismissedCount)
        assertFalse("subpage visible should become false", visible)
        assertEquals("child clickable row must NOT fire click on swipe-back release", 0, itemClickCount)
    }

    @Test
    fun verticalScroll_onLazyColumn_scrollsNormallyWithoutTriggeringSwipeBack() {
        var visible by mutableStateOf(true)
        var dismissedCount by mutableIntStateOf(0)
        var minObservedPresence by mutableFloatStateOf(1f)
        var firstVisibleIndex = 0

        composeRule.setContent {
            val listState = rememberLazyListState()
            firstVisibleIndex = listState.firstVisibleItemIndex
            Box(modifier = Modifier.fillMaxSize()) {
                PredictiveBackSubpageHost(
                    visible = visible,
                    isLight = true,
                    onDismiss = {
                        dismissedCount++
                        visible = false
                    },
                    onPresenceChanged = { p ->
                        if (p < minObservedPresence) minObservedPresence = p
                    },
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("subpage_list"),
                    ) {
                        items(40) { idx ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(90.dp)
                                    .clickable {},
                            ) {
                                Text("Row $idx")
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("subpage_list").performTouchInput {
            swipeUp(
                startY = height * 0.75f,
                endY = height * 0.15f,
                durationMillis = 180L,
            )
        }
        composeRule.waitForIdle()

        assertEquals("vertical scroll must never dismiss subpage", 0, dismissedCount)
        assertTrue("presence must stay 1f during vertical scroll", minObservedPresence >= 0.99f)
        assertTrue("LazyColumn should have scrolled vertically (idx=$firstVisibleIndex)", firstVisibleIndex > 0)
    }

    @Test
    fun horizontalSliderChild_winsOverSwipeBack() {
        var visible by mutableStateOf(true)
        var dismissedCount by mutableIntStateOf(0)
        var sliderDeltaSum by mutableFloatStateOf(0f)

        composeRule.setContent {
            Box(modifier = Modifier.fillMaxSize()) {
                PredictiveBackSubpageHost(
                    visible = visible,
                    isLight = true,
                    onDismiss = {
                        dismissedCount++
                        visible = false
                    },
                    onPresenceChanged = {},
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .testTag("slider_box")
                            .draggable(
                                orientation = Orientation.Horizontal,
                                state = rememberDraggableState { delta -> sliderDeltaSum += delta },
                            ),
                    ) {
                        Text("Slider")
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("slider_box").performTouchInput {
            swipeRight(
                startX = width * 0.2f,
                endX = width * 0.8f,
                durationMillis = 200L,
            )
        }
        composeRule.waitForIdle()

        assertEquals("child horizontal draggable slider must prevent swipe-back", 0, dismissedCount)
        assertTrue("child slider should receive drag delta (sum=$sliderDeltaSum)", sliderDeltaSum > 50f)
    }

    @Test
    fun partialSwipeRightAndReturnLeft_cancelsCleanlyAndStaysOpen() {
        var visible by mutableStateOf(true)
        var dismissedCount by mutableIntStateOf(0)
        var minObservedPresence by mutableFloatStateOf(1f)
        var lastPresence by mutableFloatStateOf(1f)

        composeRule.setContent {
            Box(modifier = Modifier.fillMaxSize()) {
                PredictiveBackSubpageHost(
                    visible = visible,
                    isLight = true,
                    onDismiss = {
                        dismissedCount++
                        visible = false
                    },
                    onPresenceChanged = { p ->
                        lastPresence = p
                        if (p < minObservedPresence) minObservedPresence = p
                    },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("drag_surface")
                            .clickable {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("drag_surface").performTouchInput {
            down(Offset(width * 0.25f, height * 0.5f))
            moveBy(Offset(width * 0.12f, 0f), delayMillis = 30L)
            moveBy(Offset(width * 0.16f, 0f), delayMillis = 40L)
            moveBy(Offset(-width * 0.18f, 0f), delayMillis = 40L)
            up()
        }
        composeRule.waitForIdle()

        assertTrue("drag should have visibly moved presence ($minObservedPresence < 0.95f)", minObservedPresence < 0.95f)
        assertEquals("cancelled swipe must NOT dismiss subpage", 0, dismissedCount)
        assertTrue("subpage must stay visible", visible)
        assertTrue("presence should spring back to 1f (was $lastPresence)", lastPresence >= 0.99f)
    }
}
