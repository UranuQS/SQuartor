package com.squartor.reader.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first

// Reopening the same book reverses the existing animation. The reader can forward a second
// Back through this slot before it unmounts. Always close the latest launch in that case.
@Composable
internal fun BindOnlineDetailDismiss(
    host: HomeSearchFlipHost?,
    summaryKey: String,
    onDismiss: () -> Unit,
) {
    if (host == null) return
    val latestDismiss = rememberUpdatedState(onDismiss)
    DisposableEffect(host, summaryKey) {
        val requestClose = { latestDismiss.value() }
        host.detailPageDismissRequestState.value = requestClose
        host.detailPageBackEnabledState.value = true
        onDispose {
            if (host.detailPageDismissRequestState.value === requestClose) {
                host.detailPageDismissRequestState.value = null
                host.detailPageBackEnabledState.value = true
            }
        }
    }
}

// An interrupted opening may resume without a new book-scoped LaunchedEffect. Stay suspended
// during close. Leaving composition cancels the wait, reopening resumes the same request once.
internal suspend fun awaitOnlineDetailOpen(progress: () -> Float, closing: () -> Boolean) {
    snapshotFlow { !closing() && progress() >= 0.985f }.first { it }
}
