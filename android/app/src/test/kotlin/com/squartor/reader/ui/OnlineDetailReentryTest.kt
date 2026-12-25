package com.squartor.reader.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.squartor.reader.ui.screens.BindOnlineDetailDismiss
import com.squartor.reader.ui.screens.HomeSearchFlipHost
import com.squartor.reader.ui.screens.awaitOnlineDetailOpen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnlineDetailReentryTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun readerDoubleBackAfterReopenClosesLatestLaunchOfSameBook() {
        val host = HomeSearchFlipHost()
        var launchId by mutableLongStateOf(1L)
        var dismissed = 0L
        compose.setContent {
            val current = launchId
            if (current != 0L) {
                BindOnlineDetailDismiss(host, "book") { dismissed = current }
            }
        }
        val forwardBack = compose.runOnIdle { checkNotNull(host.detailPageDismissRequestState.value) }
        compose.runOnIdle { launchId = 2L }
        compose.runOnIdle {
            forwardBack()
            assertEquals(2L, dismissed)
            launchId = 0L
        }
        compose.runOnIdle { assertNull(host.detailPageDismissRequestState.value) }
    }

    @Test
    fun disposingOldPageLeavesNextPagesBackHandlerAndClosingStateIntact() {
        val host = HomeSearchFlipHost()
        var present by mutableStateOf(true)
        val next: () -> Unit = {}
        compose.setContent {
            if (present) BindOnlineDetailDismiss(host, "book") {}
        }
        compose.runOnIdle {
            host.detailPageDismissRequestState.value = next
            host.detailPageBackEnabledState.value = false
            present = false
        }
        compose.runOnIdle {
            assertSame(next, host.detailPageDismissRequestState.value)
            assertFalse(host.detailPageBackEnabledState.value)
        }
    }

    @Test
    fun interruptedOpenWaitsForReentryAndLoadsOnce() {
        var progress by mutableFloatStateOf(0.2f)
        var closing by mutableStateOf(false)
        var loads = 0
        compose.setContent {
            androidx.compose.runtime.LaunchedEffect("book") {
                awaitOnlineDetailOpen({ progress }, { closing })
                loads++
            }
        }
        compose.runOnIdle {
            closing = true
            progress = 0.99f
        }
        compose.runOnIdle {
            assertEquals(0, loads)
            progress = 0.7f
            closing = false
        }
        compose.runOnIdle {
            assertEquals(0, loads)
            progress = 0.985f
        }
        compose.runOnIdle {
            assertEquals(1, loads)
            closing = true
        }
        compose.runOnIdle { closing = false }
        compose.runOnIdle { assertEquals(1, loads) }
    }
}
