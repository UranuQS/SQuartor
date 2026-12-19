package com.squartor.reader.ui.glass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockAutoHideFlingGuardTest {

    @Test
    fun externalExpandIgnoresResidualSideEffectFlingUntilFreshUserDrag() = runBlocking {
        var hidden = false
        var hint = 0f
        var tracking = false
        val connection = createDockAutoHideNestedScrollConnection(
            hideThresholdPx = 100f,
            showThresholdPx = 40f,
            isEnabled = { true },
            isAtTop = { false },
            onScrollHiddenChanged = { hidden = it },
            isHiddenProvider = { hidden },
            onScrollHintChanged = { p, trk ->
                hint = p
                tracking = trk
            },
        )

        // 1. User drags downward past threshold -> dock hides cleanly.
        connection.onPreScroll(Offset(0f, -60f), NestedScrollSource.UserInput)
        assertFalse(hidden)
        assertEquals(0.6f, hint, 0.001f)
        assertTrue(tracking)

        connection.onPreScroll(Offset(0f, -50f), NestedScrollSource.UserInput)
        assertTrue(hidden)
        assertEquals(0f, hint, 0.001f)

        // 2. External expand (e.g. tapping compact 44dp left orb mid-fling) while residual
        //    SideEffect fling inertia keeps pushing -300px downward -> must NOT re-collapse or hint!
        hidden = false
        connection.onPreScroll(Offset(0f, -150f), NestedScrollSource.SideEffect)
        connection.onPreScroll(Offset(0f, -150f), NestedScrollSource.SideEffect)
        assertFalse(hidden)
        assertEquals(0f, hint, 0.001f)
        assertFalse(tracking)

        // 3. Fresh downward UserInput drag cleanly resumes hint (0 -> 1) and collapses again.
        connection.onPreScroll(Offset(0f, -50f), NestedScrollSource.UserInput)
        assertFalse(hidden)
        assertEquals(0.5f, hint, 0.001f)
        assertTrue(tracking)

        connection.onPreScroll(Offset(0f, -60f), NestedScrollSource.UserInput)
        assertTrue(hidden)
        assertEquals(0f, hint, 0.001f)
    }

    @Test
    fun postFlingClearsGuardAndAllowsNormalQuickFlickCollapse() = runBlocking {
        var hidden = false
        var hint = 0f
        val connection = createDockAutoHideNestedScrollConnection(
            hideThresholdPx = 100f,
            showThresholdPx = 40f,
            isEnabled = { true },
            isAtTop = { false },
            onScrollHiddenChanged = { hidden = it },
            isHiddenProvider = { hidden },
            onScrollHintChanged = { p, _ -> hint = p },
        )

        // Hide -> external expand -> post-fling settles without any UserInput.
        connection.onPreScroll(Offset(0f, -110f), NestedScrollSource.UserInput)
        assertTrue(hidden)
        hidden = false
        connection.onPreScroll(Offset(0f, -200f), NestedScrollSource.SideEffect)
        assertFalse(hidden)
        connection.onPostFling(Velocity.Zero, Velocity.Zero)
        assertEquals(0f, hint, 0.001f)

        // Normal quick flick (UserInput partial + SideEffect remainder) still collapses cleanly.
        connection.onPreScroll(Offset(0f, -60f), NestedScrollSource.UserInput)
        assertFalse(hidden)
        assertEquals(0.6f, hint, 0.001f)
        connection.onPreScroll(Offset(0f, -60f), NestedScrollSource.SideEffect)
        assertTrue(hidden)
        assertEquals(0f, hint, 0.001f)
    }
}
