package com.squartor.reader.ui

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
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

    @Test
    fun systemPredictiveBack_runsLivePushAnimationWithoutActivityFallback() {
        var visible by mutableStateOf(true)
        var dismissedCount by mutableIntStateOf(0)
        var activityFallbackCount by mutableIntStateOf(0)
        var minObservedPresence by mutableFloatStateOf(1f)
        val dispatcher = OnBackPressedDispatcher { activityFallbackCount++ }

        composeRule.setContent {
            val lifecycleOwner = LocalLifecycleOwner.current
            val owner = remember(lifecycleOwner, dispatcher) {
                object : OnBackPressedDispatcherOwner {
                    override val lifecycle: Lifecycle get() = lifecycleOwner.lifecycle
                    override val onBackPressedDispatcher: OnBackPressedDispatcher get() = dispatcher
                }
            }
            CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides owner) {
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
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertTrue("Dispatcher must have enabled callback while subpage is visible", dispatcher.hasEnabledCallbacks())

        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread {
            dispatcher.dispatchOnBackStarted(
                BackEventCompat(0f, 300f, 0.05f, BackEventCompat.EDGE_LEFT),
            )
            dispatcher.dispatchOnBackProgressed(
                BackEventCompat(220f, 300f, 0.55f, BackEventCompat.EDGE_LEFT),
            )
        }
        composeRule.mainClock.advanceTimeBy(120L)
        assertTrue(
            "PredictiveBackHandler (not fallback BackHandler) must win LIFO priority and animate presence (min=$minObservedPresence)",
            minObservedPresence < 0.85f,
        )

        composeRule.runOnUiThread {
            dispatcher.onBackPressed()
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        assertEquals("Committed predictive back should dismiss subpage once", 1, dismissedCount)
        assertFalse("Subpage should become hidden", visible)
        assertEquals("Activity fallback finish must never fire on L2 back", 0, activityFallbackCount)
        assertFalse(
            "Once L2 exit settles completely, dispatcher must release callback so L1 back works",
            dispatcher.hasEnabledCallbacks(),
        )
    }

    @Test
    fun rapidBackDuringL2ExitFlight_isAbsorbedAndNeverExitsActivity() {
        var visible by mutableStateOf(true)
        var dismissedCount by mutableIntStateOf(0)
        var activityFallbackCount by mutableIntStateOf(0)
        var lastPresence by mutableFloatStateOf(1f)
        val dispatcher = OnBackPressedDispatcher { activityFallbackCount++ }

        composeRule.setContent {
            val lifecycleOwner = LocalLifecycleOwner.current
            val owner = remember(lifecycleOwner, dispatcher) {
                object : OnBackPressedDispatcherOwner {
                    override val lifecycle: Lifecycle get() = lifecycleOwner.lifecycle
                    override val onBackPressedDispatcher: OnBackPressedDispatcher get() = dispatcher
                }
            }
            CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides owner) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PredictiveBackSubpageHost(
                        visible = visible,
                        isLight = true,
                        onDismiss = {
                            dismissedCount++
                            visible = false
                        },
                        onPresenceChanged = { lastPresence = it },
                    ) {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.mainClock.autoAdvance = false
        composeRule.runOnIdle {
            dispatcher.onBackPressed()
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(48L)

        assertFalse("First back must begin closing L2", visible)
        assertTrue("L2 should still be visibly sliding out (presence=$lastPresence)", lastPresence > 0.10f)
        assertTrue(
            "Dispatcher must remain armed during visible L2 exit flight so a rapid second swipe cannot exit app",
            dispatcher.hasEnabledCallbacks(),
        )

        composeRule.runOnUiThread {
            dispatcher.onBackPressed()
        }
        assertEquals("Rapid second back during exit flight must never fall through to Activity exit", 0, activityFallbackCount)
        assertEquals("Exit-flight guard must absorb back without double-dismissing", 1, dismissedCount)

        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertFalse("After exit settles, dispatcher must release callback cleanly", dispatcher.hasEnabledCallbacks())
    }

    @Test
    fun nestedL3PopDuringExitTail_keepsDispatcherArmedAndImmediatelyPopsL2WithoutExitingActivity() {
        var l2Visible by mutableStateOf(true)
        var l3Active by mutableStateOf(true)
        var l3Retained by mutableStateOf(true)
        var nestedChildOpen by mutableStateOf(true)
        var l2DismissCount by mutableIntStateOf(0)
        var l3DismissCount by mutableIntStateOf(0)
        var activityFallbackCount by mutableIntStateOf(0)
        val dispatcher = OnBackPressedDispatcher { activityFallbackCount++ }

        composeRule.setContent {
            val lifecycleOwner = LocalLifecycleOwner.current
            val owner = remember(lifecycleOwner, dispatcher) {
                object : OnBackPressedDispatcherOwner {
                    override val lifecycle: Lifecycle get() = lifecycleOwner.lifecycle
                    override val onBackPressedDispatcher: OnBackPressedDispatcher get() = dispatcher
                }
            }
            CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides owner) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PredictiveBackSubpageHost(
                        visible = l2Visible,
                        backEnabled = l2Visible && !nestedChildOpen,
                        isLight = true,
                        onDismiss = {
                            l2DismissCount++
                            l2Visible = false
                        },
                        onPresenceChanged = {},
                    ) {
                        SideEffect {
                            nestedChildOpen = l3Active
                        }
                        PredictiveBackSubpageHost(
                            visible = l3Active,
                            backEnabled = l3Active,
                            isLight = true,
                            onDismiss = {
                                l3DismissCount++
                                l3Active = false
                            },
                            onPresenceChanged = { p ->
                                if (p <= 0.001f && !l3Active && l3Retained) {
                                    l3Retained = false
                                }
                            },
                            absorbBackDuringExit = false,
                        ) {
                            Box(modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Pause clock to simulate back-to-back L3 -> L2 swipes while L3 retainedChild is still exiting
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnIdle {
            dispatcher.onBackPressed()
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(48L)

        assertFalse("First back must pop L3", l3Active)
        assertTrue("L3 retained overlay should still be finishing its exit tail", l3Retained)
        assertTrue("L2 must stay open after popping L3", l2Visible)
        assertTrue(
            "Back dispatcher must stay continuously armed across L3 -> L2 handoff (zero dead zone)",
            dispatcher.hasEnabledCallbacks(),
        )

        // Second swipe right during L3 exit tail must pop L2 cleanly, never fall through to Activity exit!
        composeRule.runOnUiThread {
            dispatcher.onBackPressed()
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        assertEquals("L3 should dismiss once", 1, l3DismissCount)
        assertEquals("L2 should dismiss once on second swipe", 1, l2DismissCount)
        assertFalse("L2 should now be closed", l2Visible)
        assertEquals("Activity fallback finish must never fire on L3 -> L2 back sequence", 0, activityFallbackCount)
    }
}
