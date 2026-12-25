package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Unified with Main Dock on clean Light Mode pages (`0f`): both Main Dock and Mini-Dock now rely
 * identically on Vitro's calibrated `brightness = 0.50f`, `saturation = 1.10f`, and the Vitro `.soft`
 * bottom scroll-edge fade instead of stacking an asymmetric extra milky veil only on Mini-Dock.
 */
internal const val MINI_DOCK_CLEAN_LIGHT_VEIL_ALPHA: Float = 0f

/**
 * Computes the exact resting glass tint of [UnifiedFloatingBottomMiniDock] on clean Light Mode pages
 * (composing base glass tint + [MINI_DOCK_CLEAN_LIGHT_VEIL_ALPHA] porcelain veil) so Glasmio `Grow`
 * popovers/panels expanding from & collapsing back into the Mini-Dock hand off with 0 brightness or
 * contrast jump. Dark Mode has zero clean-light veil and already matches bit-for-bit via `isDockAnchor`.
 */
internal fun resolveDiscoveryMiniDockAnchorTint(
    isDark: Boolean,
    blurLevel: Float,
): Color {
    val blur = blurLevel.coerceIn(0f, 1f)
    val ease = 0.25f * blur + 0.75f * blur * blur
    if (isDark) {
        return com.squartor.reader.ui.glass.resolveGlassOrbAnchorTint(
            Color(0xFF1F1E2A).copy(alpha = (0.34f + ease * 0.24f).coerceIn(0.32f, 0.56f)),
        )
    }
    val baseTintA = com.squartor.reader.ui.glass.resolveChromeAnchorTint(isDark = false, blurLevel = blur).alpha
    val combinedA = (1f - (1f - baseTintA) * (1f - MINI_DOCK_CLEAN_LIGHT_VEIL_ALPHA)).coerceIn(0f, 0.92f)
    return Color.White.copy(alpha = combinedA)
}

internal enum class UnifiedMiniDockMode {
    None,
    Discovery,
    Shelf,
    StatsPoster,
    StatsAnnotations,
}

/**
 * Resolves Tab 0's resting Mini-Dock mode strictly from live vertical flip progress (never the eager
 * boolean target `isSearchFaceState`), preventing a 1-frame Discovery Mini-Dock flash over ReadingNow
 * when switching from another tab into Tab 0 and immediately flipping to Discover.
 */
internal fun resolveTab0MiniDockMode(
    flipProgress: Float,
    discoveryVisible: Boolean,
): UnifiedMiniDockMode =
    if (flipProgress >= 0.5f && discoveryVisible) UnifiedMiniDockMode.Discovery else UnifiedMiniDockMode.None

/**
 * Only Tab 1 (Shelf) at rest may hide [UnifiedFloatingBottomMiniDock] for its straddle upward
 * handover. Scoping strictly to `selectedTab == 1 && !isTabTransitioning` guarantees background
 * cold-start shelf book loading (where Tab 1 flips `hasWaterfallHeader: false -> true` while the
 * user is still on Tab 0) can never suppress Tab 0 Discovery or Tab 2 Stats Mini-Dock.
 */
internal fun shouldHideMiniDockForShelfUpwardTakeover(
    selectedTab: Int,
    isTabTransitioning: Boolean,
    shelfHandoffHidden: Boolean,
    shelfFlightEpoch: Int,
    consumedShelfFlightEpoch: Int,
    shelfFlightToBottom: Boolean,
): Boolean = selectedTab == 1 &&
    !isTabTransitioning &&
    (shelfHandoffHidden || (shelfFlightEpoch > consumedShelfFlightEpoch && !shelfFlightToBottom))

internal val SHELF_MINI_LABELS = listOf("在读", "未读", "全部", "搁置")

internal val POSTER_MINI_LABELS = listOf("周", "月", "年", "全部")

internal val ANNOT_MINI_LABELS = listOf("书签", "划线", "想法")

internal val MINI_DOCK_MAX_WIDTH = 260.dp

internal val MINI_DOCK_SHELF_MAX_WIDTH = 304.dp

internal val MINI_DOCK_NEXT_ORB_SIZE = 44.dp

internal val MINI_DOCK_NEXT_ORB_GAP = 8.dp

internal val MINI_DOCK_NEXT_ORB_PITCH = MINI_DOCK_NEXT_ORB_SIZE + MINI_DOCK_NEXT_ORB_GAP

internal val MINI_DOCK_STAGE_WIDTH = MINI_DOCK_MAX_WIDTH + MINI_DOCK_NEXT_ORB_PITCH

internal data class MiniDockNextOrbLayout(
    val pillShiftXDp: Float,
    val orbCenterOffsetXDp: Float,
)

/**
 * Pure geometry solver keeping `[ Mini-Dock Pill ] + gap + [ Next-Page Orb ]` horizontally
 * centered at EVERY frame `orbReveal ∈ [0, 1]` (`(pillLeft + orbRight) / 2 == 0`).
 */
internal fun computeMiniDockNextOrbLayout(
    pillWidthDp: Float,
    orbReveal: Float,
    orbSizeDp: Float = MINI_DOCK_NEXT_ORB_SIZE.value,
    orbGapDp: Float = MINI_DOCK_NEXT_ORB_GAP.value,
    orbVisualReveal: Float = orbReveal,
): MiniDockNextOrbLayout {
    val rPill = orbReveal.coerceIn(0f, 1f)
    val rOrb = orbVisualReveal.coerceIn(0f, 1f)
    val orbRadius = orbSizeDp * 0.5f
    val pitch = orbSizeDp + orbGapDp
    val pillShiftX = -pitch * 0.5f * rPill
    val pillRight = pillShiftX + pillWidthDp * 0.5f
    // Starts concentric with the pill's right semicircular cap (`pillRight - orbRadius`) at rOrb=0 and
    // buds smoothly outward to `pillRight + orbGapDp + orbRadius` at rOrb=1; when rPill == rOrb, `(pillLeft + orbRight) / 2 == 0`!
    val orbCenterX = (pillRight - orbRadius) + pitch * rOrb
    return MiniDockNextOrbLayout(
        pillShiftXDp = pillShiftX,
        orbCenterOffsetXDp = orbCenterX,
    )
}

internal fun smoothStep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@Composable
internal fun MiniDockNextPageOrbButton(
    isLightApp: Boolean,
    enabled: Boolean,
    isLoading: Boolean,
    interactionSource: MutableInteractionSource,
    revealProvider: () -> Float,
    pillWidthDpProvider: () -> Float,
    pressScaleProvider: () -> Float,
    canInvokeProvider: () -> Boolean,
    onNextPage: () -> Unit,
    onPressDown: (Offset) -> Unit = {},
    onPressUp: () -> Unit = {},
) {
    val latestCanInvoke by rememberUpdatedState(canInvokeProvider)
    val latestOnNextPage by rememberUpdatedState(onNextPage)
    val latestOnPressDown by rememberUpdatedState(onPressDown)
    val latestOnPressUp by rememberUpdatedState(onPressUp)
    val orbIconTint = if (isLightApp) Color(0xFF1F232C) else Color(0xFFF2F4FA)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset {
                val r = revealProvider()
                val orbLayout = computeMiniDockNextOrbLayout(
                    pillWidthDp = pillWidthDpProvider(),
                    orbReveal = r,
                )
                IntOffset(orbLayout.orbCenterOffsetXDp.dp.toPx().roundToInt(), 0)
            }
            .size(MINI_DOCK_NEXT_ORB_SIZE)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    latestOnPressDown(down.position)
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                        }
                    } finally {
                        latestOnPressUp()
                    }
                }
            }
            .graphicsLayer {
                val r = revealProvider()
                val sc = (0.60f + 0.40f * smoothStep(((r - 0.18f) / 0.82f).coerceIn(0f, 1f))) * pressScaleProvider()
                scaleX = sc
                scaleY = sc
                alpha = smoothStep(((r - 0.28f) / 0.52f).coerceIn(0f, 1f))
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = "下一页",
                onClick = {
                    if (latestCanInvoke()) {
                        latestOnNextPage()
                    }
                },
            ),
    ) {
        if (isLoading) {
            LiquidGlassActivityIndicator(
                color = orbIconTint.copy(alpha = 0.82f),
                modifier = Modifier.size(16.dp),
            )
        } else {
            Icon(
                imageVector = SquartorIcons.ChevronRight,
                contentDescription = "下一页",
                tint = orbIconTint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
