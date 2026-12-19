package com.squartor.reader.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.squartor.reader.ui.components.LocalSubpagePresenceProvider
import com.squartor.reader.ui.components.computeForegroundPushTranslationX

/**
 * Registered subpage bottom Mini-Dock portal entry hoisted to the root `z=66f`
 * `dockHeroTransitLayer` (strictly outside `heroUnifiedSharpLayer`), matching
 * Discovery / Shelf / Stats Mini-Dock Hero retreat 1:1.
 */
internal class SubpageBottomMiniDockEntry(
    val key: String,
    presenceProvider: () -> Float,
    content: @Composable BoxScope.() -> Unit,
) {
    val presenceProviderState = mutableStateOf(presenceProvider)
    val contentState = mutableStateOf(content)
}

@Stable
internal class SubpageBottomMiniDockHost {
    val entries = mutableStateListOf<SubpageBottomMiniDockEntry>()

    fun register(entry: SubpageBottomMiniDockEntry) {
        val existingIdx = entries.indexOfFirst { it.key == entry.key }
        if (existingIdx >= 0) {
            if (entries[existingIdx] !== entry) {
                entries[existingIdx] = entry
            }
        } else {
            entries.add(entry)
        }
    }

    fun unregister(entry: SubpageBottomMiniDockEntry) {
        val idx = entries.indexOfFirst { it === entry }
        if (idx >= 0) {
            entries.removeAt(idx)
        }
    }
}

@Composable
internal fun rememberSubpageBottomMiniDockHost(): SubpageBottomMiniDockHost =
    remember { SubpageBottomMiniDockHost() }

internal val LocalSubpageBottomMiniDockHost =
    staticCompositionLocalOf<SubpageBottomMiniDockHost?> { null }

/**
 * Hoists a subpage's Layer 2.5 bottom Mini-Dock out of `PredictiveBackSubpageHost` (which lives
 * inside `heroUnifiedSharpLayer`) into the root `z=66f` `dockHeroTransitLayer` while tracking
 * [LocalSubpagePresenceProvider] in 0-frame, 0.00px lockstep during push/exit/predictive-back.
 * Falls back to inline rendering when [LocalSubpageBottomMiniDockHost] is absent (tests/previews).
 */
@Composable
internal fun BoxScope.SubpageBottomMiniDockPortal(
    slotKey: String,
    content: @Composable BoxScope.() -> Unit,
) {
    val host = LocalSubpageBottomMiniDockHost.current
    if (host == null) {
        content()
        return
    }
    val presenceProvider = LocalSubpagePresenceProvider.current
    val entry = remember(slotKey) {
        SubpageBottomMiniDockEntry(
            key = slotKey,
            presenceProvider = presenceProvider,
            content = content,
        )
    }
    SideEffect {
        entry.presenceProviderState.value = presenceProvider
        entry.contentState.value = content
    }
    DisposableEffect(host, entry) {
        host.register(entry)
        onDispose { host.unregister(entry) }
    }
}

@Composable
internal fun SubpageBottomMiniDockHostOverlay(
    host: SubpageBottomMiniDockHost,
) {
    host.entries.forEach { entry ->
        key(entry.key) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = entry.presenceProviderState.value().coerceIn(0f, 1f)
                        translationX = computeForegroundPushTranslationX(size.width, p)
                    },
            ) {
                entry.contentState.value.invoke(this)
            }
        }
    }
}
