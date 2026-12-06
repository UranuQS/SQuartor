package com.squartor.reader.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.squartor.reader.data.TraditionalSimplifiedConverter

/**
 * In-app Traditional -> Simplified display helper bound to Settings → 外观与材质「繁体转简体」.
 * Never mutates underlying source keys, comic IDs, or stored book metadata.
 */
@Composable
@ReadOnlyComposable
fun String.displayAppZh(): String {
    val enabled = LocalReadingStyle.current.convertAppTraditionalToSimplified
    return if (enabled && isNotEmpty()) {
        TraditionalSimplifiedConverter.toSimplified(this)
    } else {
        this
    }
}

@JvmName("displayAppZhExt")
fun String.displayAppZh(enabled: Boolean): String =
    if (enabled && isNotEmpty()) TraditionalSimplifiedConverter.toSimplified(this) else this

fun displayAppZh(text: String, enabled: Boolean): String =
    if (enabled && text.isNotEmpty()) TraditionalSimplifiedConverter.toSimplified(text) else text
