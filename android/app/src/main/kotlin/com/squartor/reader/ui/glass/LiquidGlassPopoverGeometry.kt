package com.squartor.reader.ui.glass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.GlassEffectState
import io.github.itshedimisawi.vitro.rememberGlassEffectState
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Stable
internal class VitroPopoverPanelGeometry {
    var startW by mutableFloatStateOf(1f)
    var startH by mutableFloatStateOf(1f)
    var endW by mutableFloatStateOf(1f)
    var endH by mutableFloatStateOf(1f)
    var curW by mutableFloatStateOf(1f)
    var curH by mutableFloatStateOf(1f)
    var anchoredBottom by mutableStateOf(false)
}

internal data class PopoverRenderRow(
    val key: String,
    val item: VitroGlassPopoverItem,
    val parentIndex: Int,
    val isSubItem: Boolean,
)

internal class PopoverHighlightBrushCache {
    var top: Float = Float.NaN
    var bottom: Float = Float.NaN
    var brush: Brush? = null
}

internal data class MorphRectClipShape(
    val widthPx: Int,
    val heightPx: Int,
    val cornerPx: Int,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline =
        Outline.Rounded(
            RoundRect(
                left = 0f,
                top = 0f,
                right = widthPx.toFloat(),
                bottom = heightPx.toFloat(),
                cornerRadius = CornerRadius(cornerPx.toFloat(), cornerPx.toFloat()),
            ),
        )
}

/**
 * Shared iOS Liquid Glass Popover dual-spring decoupling choreography:
 * - Opening: center leaps decisively out of the anchor orb while width/height balloon behind it.
 * - Closing: accelerates briskly back into the anchor orb to drive the kinetic landing recoil.
 */
@Stable
internal class VitroPopoverMorphSprings(
    val transition: Transition<Boolean>,
    val centerTState: State<Float>,
    val rawWidthTState: State<Float>,
    val rawHeightTState: State<Float>,
    private val visibleState: State<Boolean>,
    val isSettledClosedState: State<Boolean>,
    val arrivedAtStartState: State<Boolean>,
) {
    val isSettledClosed: Boolean
        get() = isSettledClosedState.value

    val arrivedAtStart: Boolean
        get() = arrivedAtStartState.value

    fun widthMorphT(): Float = rawWidthTState.value.coerceAtLeast(0f)
    fun heightMorphT(): Float = rawHeightTState.value.coerceAtLeast(0f)
    fun widthProgress(): Float = rawWidthTState.value.coerceIn(0f, 1f)
    fun heightProgress(): Float = rawHeightTState.value.coerceIn(0f, 1f)
    fun centerProgress(): Float = centerTState.value.coerceIn(0f, 1f)
    fun boundsT(): Float = maxOf(widthProgress(), heightProgress())
    fun collapseMetric(): Float = maxOf(boundsT(), centerProgress())

    fun iconAlignT(): Float = if (visibleState.value) {
        0f
    } else {
        // Keep the returning anchor copy gliding smoothly right into handoff (collapseMetric = 0.08f)
        // instead of stalling dead at 0.13f during the closing spring's exponential tail.
        val rawAlign = ((0.26f - collapseMetric()) / 0.18f).coerceIn(0f, 1f)
        rawAlign * rawAlign * (3f - 2f * rawAlign)
    }

    fun popoverIconAlpha(
        hasBorderlessAnchor: Boolean = false,
        isFromLargeOrb: Boolean = false,
    ): Float = if (visibleState.value) {
        (1f - boundsT() / 0.28f).coerceIn(0f, 1f)
    } else {
        val bT = boundsT()
        val cM = collapseMetric()
        when {
            hasBorderlessAnchor -> {
                val fadeIn = (1f - ((bT - 0.24f).coerceAtLeast(0f) / 0.26f)).coerceIn(0f, 1f)
                val fadeOutRaw = ((cM - 0.075f) / 0.055f).coerceIn(0f, 1f)
                val fadeOut = fadeOutRaw * fadeOutRaw * (3f - 2f * fadeOutRaw)
                fadeIn * fadeOut
            }
            isFromLargeOrb -> {
                // Keep `+` icon crisp inside the closing popover glass orb all the way until atomic
                // handoff at cM <= 0.015f (underlying Dock orb stays 0f until that exact frame, so
                // addMenuCompositeBackdrop never contains `+` -> zero 4-dot border refraction!).
                if (arrivedAtStart || cM <= 0.015f) {
                    0f
                } else {
                    (1f - ((bT - 0.38f).coerceAtLeast(0f) / 0.26f)).coerceIn(0f, 1f)
                }
            }
            else -> {
                val fadeIn = (1f - ((bT - 0.42f).coerceAtLeast(0f) / 0.24f)).coerceIn(0f, 1f)
                val fadeOutRaw = ((cM - 0.04f) / 0.08f).coerceIn(0f, 1f)
                val fadeOut = fadeOutRaw * fadeOutRaw * (3f - 2f * fadeOutRaw)
                fadeIn * fadeOut
            }
        }
    }

    fun contentFade(openStart: Float, closeStart: Float): Float {
        val minMorphProgress = minOf(widthProgress(), heightProgress())
        return if (visibleState.value) {
            ((minMorphProgress - openStart) / 0.42f).coerceIn(0f, 1f)
        } else {
            ((minMorphProgress - closeStart) / 0.34f).coerceIn(0f, 1f)
        }
    }

    fun resolveOrbVisibilityFraction(
        hasItems: Boolean = true,
        hasBorderlessAnchor: Boolean = false,
        isFromLargeOrb: Boolean = false,
    ): Float = when {
        !hasItems -> 1f
        visibleState.value -> 0f
        arrivedAtStart -> 1f
        isFromLargeOrb -> if (collapseMetric() <= 0.015f) 1f else 0f
        hasBorderlessAnchor -> {
            // Hand off while the closing spring still carries real kinetic velocity (0.13 -> 0.075),
            // strictly matching `popoverIconAlpha` fade-out so resting text receives momentum without
            // an ~80ms dead-stop stall.
            val dockRampRaw = ((0.13f - collapseMetric()) / 0.055f).coerceIn(0f, 1f)
            dockRampRaw * dockRampRaw * (3f - 2f * dockRampRaw)
        }
        else -> {
            val dockRampRaw = ((0.12f - collapseMetric()) / 0.11f).coerceIn(0f, 1f)
            dockRampRaw * dockRampRaw * (3f - 2f * dockRampRaw)
        }
    }

    fun resolveSurfaceAlpha(
        hasItems: Boolean = true,
        hasBorderlessAnchor: Boolean = false,
        isFromLargeOrb: Boolean = false,
    ): Float = when {
        !hasItems -> 0f
        visibleState.value -> 1f
        arrivedAtStart -> 0f
        isFromLargeOrb -> if (collapseMetric() <= 0.015f) 0f else 1f
        hasBorderlessAnchor -> {
            // Borderless text anchors (e.g. Settings dropdowns): melt the outer glass frame + specular rim
            // smoothly over `0.72 -> 0.04` in sync with the collapsing box so the border NEVER lingers bright
            // and snaps off at the last frame!
            val fadeRaw = ((collapseMetric() - 0.04f) / 0.68f).coerceIn(0f, 1f)
            fadeRaw * fadeRaw * (3f - 2f * fadeRaw)
        }
        else -> {
            val dockRampRaw = ((0.12f - collapseMetric()) / 0.11f).coerceIn(0f, 1f)
            val dockTakeover = dockRampRaw * dockRampRaw * (3f - 2f * dockRampRaw)
            (1f - dockTakeover).coerceIn(0f, 1f)
        }
    }

    /**
     * Morphing panel (e.g., shelf switcher dropdown & create/rename card) atomic 1-frame handoff:
     * - While morphing (`collapseMetric > 0.018f`): morph glass pane stays solid 1f and resting anchor pill stays 0f
     *   (zero overlap, zero double-border, zero ghost box).
     * - Extra optical rim and tinted overlay wash dissolve cleanly to 0f as `boundsT` shrinks toward 0 so the glass
     *   matches the resting Chrome anchor pill identically before the atomic swap at `collapseMetric <= 0.018f`.
     */
    fun resolveMorphPanelOrbVisibility(): Float = when {
        visibleState.value -> 0f
        arrivedAtStart -> 1f
        else -> if (collapseMetric() <= 0.018f) 1f else 0f
    }

    fun resolveMorphPanelSurfaceAlpha(): Float = when {
        visibleState.value -> 1f
        arrivedAtStart -> 0f
        else -> if (collapseMetric() <= 0.018f) 0f else 1f
    }

    fun resolveMorphPanelRimAlpha(): Float {
        val surface = resolveMorphPanelSurfaceAlpha()
        if (surface <= 0.001f) return 0f
        val raw = ((boundsT() - 0.12f) / 0.36f).coerceIn(0f, 1f)
        return (raw * raw * (3f - 2f * raw)) * surface
    }

    fun resolveMorphPanelExtraTintAlpha(): Float {
        val surface = resolveMorphPanelSurfaceAlpha()
        if (surface <= 0.001f) return 0f
        val raw = ((boundsT() - 0.06f) / 0.40f).coerceIn(0f, 1f)
        return (raw * raw * (3f - 2f * raw)) * surface
    }

    fun resolveMorphPanelAnchorContentAlpha(): Float = if (visibleState.value) {
        val raw = (1f - (boundsT() / 0.36f)).coerceIn(0f, 1f)
        raw * raw * (3f - 2f * raw)
    } else if (arrivedAtStart || collapseMetric() <= 0.028f) {
        0f
    } else {
        val raw = (1f - ((boundsT() - 0.04f).coerceAtLeast(0f) / 0.28f)).coerceIn(0f, 1f)
        raw * raw * (3f - 2f * raw)
    }

    fun resolveElevationFactor(
        hasItems: Boolean = true,
        hasBorderlessAnchor: Boolean = false,
        isFromLargeOrb: Boolean = false,
    ): Float = when {
        !hasItems -> 0f
        visibleState.value -> 1f
        isFromLargeOrb -> resolveSurfaceAlpha(hasItems = true, hasBorderlessAnchor = false, isFromLargeOrb = true)
        hasBorderlessAnchor -> resolveSurfaceAlpha(hasItems = true, hasBorderlessAnchor = true, isFromLargeOrb = false)
        else -> (1f - resolveOrbVisibilityFraction(hasItems = true, hasBorderlessAnchor = false, isFromLargeOrb = false)).coerceIn(0f, 1f)
    }
}

@Composable
internal fun rememberVitroPopoverMorphSprings(
    visible: Boolean,
    animateOnEnter: Boolean,
    labelPrefix: String,
    criticallyDampedClose: Boolean = false,
): VitroPopoverMorphSprings {
    val visibleState = rememberUpdatedState(visible)
    val transitionState = remember { MutableTransitionState(initialState = !animateOnEnter && visible) }
    transitionState.targetState = visible
    val transition = rememberTransition(transitionState, label = "${labelPrefix}Transition")
    val closeDamping = if (criticallyDampedClose) 0.98f else 0.84f
    val closeWidthStiff = if (criticallyDampedClose) 560f else 450f
    val closeHeightStiff = if (criticallyDampedClose) 560f else 420f
    val closeCenterStiff = if (criticallyDampedClose) 560f else 480f

    val centerTState = transition.animateFloat(
        transitionSpec = {
            spring(
                dampingRatio = if (targetState) 0.76f else closeDamping,
                stiffness = if (targetState) 620f else closeCenterStiff,
                visibilityThreshold = 0.001f,
            )
        },
        label = "${labelPrefix}CenterT",
    ) { target -> if (target) 1f else 0f }

    val rawWidthTState = transition.animateFloat(
        transitionSpec = {
            spring(
                dampingRatio = if (targetState) 0.75f else closeDamping,
                stiffness = if (targetState) 360f else closeWidthStiff,
                visibilityThreshold = 0.001f,
            )
        },
        label = "${labelPrefix}WidthT",
    ) { target -> if (target) 1f else 0f }

    val rawHeightTState = transition.animateFloat(
        transitionSpec = {
            spring(
                dampingRatio = if (targetState) 0.78f else closeDamping,
                stiffness = if (targetState) 275f else closeHeightStiff,
                visibilityThreshold = 0.001f,
            )
        },
        label = "${labelPrefix}HeightT",
    ) { target -> if (target) 1f else 0f }

    val isSettledClosedState = remember(transition) {
        derivedStateOf {
            val wP = rawWidthTState.value.coerceIn(0f, 1f)
            val hP = rawHeightTState.value.coerceIn(0f, 1f)
            val cP = centerTState.value.coerceIn(0f, 1f)
            !visibleState.value &&
                !transition.targetState &&
                !transition.currentState &&
                !transition.isRunning &&
                maxOf(maxOf(wP, hP), cP) <= 0.004f
        }
    }

    val arrivedAtStartState = remember(transition) {
        derivedStateOf {
            !visibleState.value && (
                isSettledClosedState.value || (
                    centerTState.value.coerceIn(0f, 1f) <= 0.004f &&
                        rawWidthTState.value.coerceIn(0f, 1f) <= 0.004f &&
                        rawHeightTState.value.coerceIn(0f, 1f) <= 0.004f
                    )
                )
        }
    }

    return remember(transition, centerTState, rawWidthTState, rawHeightTState, isSettledClosedState, arrivedAtStartState) {
        VitroPopoverMorphSprings(
            transition = transition,
            centerTState = centerTState,
            rawWidthTState = rawWidthTState,
            rawHeightTState = rawHeightTState,
            visibleState = visibleState,
            isSettledClosedState = isSettledClosedState,
            arrivedAtStartState = arrivedAtStartState,
        )
    }
}

@Composable
internal fun rememberDynamicPopoverGlassShape(
    anchorCornerDp: Dp,
    targetCornerDp: Dp,
    boundsTProvider: () -> Float,
): CornerBasedShape {
    val latestBoundsTProvider by rememberUpdatedState(boundsTProvider)
    return remember(anchorCornerDp, targetCornerDp) {
        RoundedCornerShape(
            corner = object : CornerSize {
                override fun toPx(shapeSize: Size, density: Density): Float = with(density) {
                    lerpFloat(anchorCornerDp.value, targetCornerDp.value, latestBoundsTProvider())
                        .coerceAtLeast(4f)
                        .dp
                        .toPx()
                }
            },
        )
    }
}

internal fun resolvePopoverStableTint(
    usingFallback: Boolean,
    isDark: Boolean,
    blurLevel: Float,
    baseTintAlpha: Float,
    tintOverride: Color,
): Color = if (tintOverride.isSpecified) {
    if (usingFallback) {
        tintOverride.copy(alpha = (tintOverride.alpha + 0.36f).coerceIn(0.62f, 0.94f))
    } else {
        tintOverride
    }
} else if (usingFallback) {
    val restingFallbackAlpha = (0.52f + blurLevel * 0.42f).coerceIn(0.45f, 0.96f)
    if (isDark) {
        Color(0xFF23252E).copy(alpha = (restingFallbackAlpha + 0.10f).coerceAtMost(0.95f))
    } else {
        Color(0xFFF8F9FC).copy(alpha = (restingFallbackAlpha + 0.08f).coerceAtMost(0.97f))
    }
} else if (isDark) {
    ios27ChromeTint((baseTintAlpha + 0.08f).coerceAtMost(0.62f), isDark = true)
} else {
    ios27ChromeTint(baseTintAlpha, isDark = false)
}

internal fun resolveChildSubmenuStableTint(
    stablePopoverTint: Color,
    isDark: Boolean,
    tintOverride: Color,
    usingFallback: Boolean,
): Color = when {
    usingFallback -> stablePopoverTint
    tintOverride.isSpecified ->
        stablePopoverTint.copy(alpha = (stablePopoverTint.alpha + 0.10f).coerceAtMost(0.58f))
    isDark ->
        lerpColor(stablePopoverTint, Color(0xFF343846), 0.24f)
            .copy(alpha = (stablePopoverTint.alpha + 0.10f).coerceAtMost(0.76f))
    else ->
        stablePopoverTint.copy(alpha = (stablePopoverTint.alpha + 0.06f).coerceAtMost(0.64f))
}

internal fun resolveMorphPanelStableTint(
    usingFallback: Boolean,
    isDark: Boolean,
    blurLevel: Float,
    baseTintAlpha: Float,
    tintOverride: Color,
): Color = if (tintOverride.isSpecified) {
    tintOverride
} else if (usingFallback) {
    val restingFallbackAlpha = (0.52f + blurLevel * 0.42f).coerceIn(0.45f, 0.96f)
    if (isDark) {
        Color(0xFF202330).copy(alpha = (restingFallbackAlpha + 0.14f).coerceAtMost(0.95f))
    } else {
        Color(0xFFF8F9FC).copy(alpha = (restingFallbackAlpha + 0.10f).coerceAtMost(0.97f))
    }
} else {
    ios27ReaderSheetTint(baseTintAlpha, isDark)
}

internal fun createPopoverChildOpticalRimBrush(isDark: Boolean, hasLightInk: Boolean): Brush =
    if (isDark || hasLightInk) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.30f),
            0.35f to Color.White.copy(alpha = 0.10f),
            1f to Color.White.copy(alpha = 0.16f),
        )
    } else {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.82f),
            0.38f to Color.Black.copy(alpha = 0.06f),
            1f to Color.Black.copy(alpha = 0.10f),
        )
    }

internal fun createMorphPanelOpticalRimBrush(isLight: Boolean): Brush =
    if (isLight) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.76f),
            0.35f to Color.Black.copy(alpha = 0.05f),
            1f to Color.Black.copy(alpha = 0.08f),
        )
    } else {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.30f),
            0.38f to Color.White.copy(alpha = 0.10f),
            1f to Color.White.copy(alpha = 0.18f),
        )
    }

internal fun DrawScope.drawPopoverHoverHighlightPill(
    highlightPath: Path,
    brushCache: PopoverHighlightBrushCache,
    isLight: Boolean,
    hasLightInk: Boolean,
    hlAlpha: Float,
    hlTop: Float,
    hlHeight: Float,
) {
    if (hlAlpha <= 0.01f || hlHeight <= 2f) return
    val hInset = 6.dp.toPx()
    val vInset = 1.dp.toPx()
    val pillRect = Rect(
        left = hInset,
        top = hlTop + vInset,
        right = (size.width - hInset).coerceAtLeast(hInset + 4f),
        bottom = hlTop + hlHeight - vInset,
    )
    val pillRadius = minOf(
        18.dp.toPx(),
        (pillRect.height * 0.44f).coerceAtLeast(10f),
    )
    highlightPath.reset()
    highlightPath.addRoundRect(RoundRect(pillRect, CornerRadius(pillRadius, pillRadius)))
    val fillBrush = if (brushCache.brush != null &&
        abs(brushCache.top - pillRect.top) <= 0.5f &&
        abs(brushCache.bottom - pillRect.bottom) <= 0.5f
    ) {
        brushCache.brush!!
    } else {
        (if (isLight && !hasLightInk) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.065f),
                    Color.Black.copy(alpha = 0.085f),
                ),
                startY = pillRect.top,
                endY = pillRect.bottom,
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.16f),
                    Color.White.copy(alpha = 0.11f),
                ),
                startY = pillRect.top,
                endY = pillRect.bottom,
            )
        }).also {
            brushCache.top = pillRect.top
            brushCache.bottom = pillRect.bottom
            brushCache.brush = it
        }
    }
    drawPath(path = highlightPath, brush = fillBrush, alpha = hlAlpha.coerceIn(0f, 1f))
}

enum class VitroPopoverPlacement {
    CoverAnchor,
    AdjacentVertical,
}

internal data class PopoverParentFrameLayout(
    val startRect: Rect,
    val startW: Float,
    val startH: Float,
    val endW: Float,
    val endH: Float,
    val anchoredBottom: Boolean,
    val baseLeft: Float,
    val baseTop: Float,
    val curW: Float,
    val curH: Float,
    val curLeft: Float,
    val curTop: Float,
    val curCx: Float,
    val curCy: Float,
)

internal fun computePopoverParentFrameLayout(
    overlayWf: Float,
    overlayHf: Float,
    marginPx: Float,
    fallbackAnchorPx: Float,
    effectiveWidthPx: Int,
    contentHeightPx: Int,
    directStartRect: Rect?,
    rawAnchor: Rect?,
    overlayOriginInRoot: Offset,
    widthMorphT: Float,
    heightMorphT: Float,
    centerT: Float,
    parentInsetPx: Float,
    parentRisePx: Float,
    pParentLayout: Float,
    placement: VitroPopoverPlacement = VitroPopoverPlacement.CoverAnchor,
    anchorGapPx: Float = 0f,
    bottomClearancePx: Float = 0f,
): PopoverParentFrameLayout {
    val endW = (directStartRect?.width ?: effectiveWidthPx.toFloat()).coerceAtLeast(1f)
    val endH = (directStartRect?.height ?: contentHeightPx.toFloat()).coerceAtLeast(1f)

    val anchorRect = if (rawAnchor != null && rawAnchor != Rect.Zero) {
        rawAnchor.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
    } else {
        Rect(
            left = overlayWf - marginPx - fallbackAnchorPx,
            top = marginPx + fallbackAnchorPx,
            right = overlayWf - marginPx,
            bottom = marginPx + fallbackAnchorPx * 2f,
        )
    }

    val maxEndLeft = (overlayWf - marginPx - endW).coerceAtLeast(marginPx)
    val maxEndTop = (overlayHf - marginPx - endH).coerceAtLeast(marginPx)
    val anchoredCentered = kotlin.math.abs(anchorRect.center.x - overlayWf * 0.5f) <= overlayWf * 0.14f
    val anchoredRight = !anchoredCentered && anchorRect.center.x >= overlayWf * 0.5f
    val anchoredBottom: Boolean
    val endLeft: Float
    val endTop: Float
    val startRect: Rect

    if (placement == VitroPopoverPlacement.AdjacentVertical && directStartRect == null) {
        val effectiveBottomLimit = (overlayHf - maxOf(marginPx, bottomClearancePx))
            .coerceAtLeast(marginPx + endH)
        val belowTop = anchorRect.bottom + anchorGapPx
        val aboveTop = anchorRect.top - anchorGapPx - endH
        val fitsBelow = belowTop + endH <= effectiveBottomLimit
        val fitsAbove = aboveTop >= marginPx
        val openAbove = !fitsBelow && (
            fitsAbove || (anchorRect.top - marginPx) > (effectiveBottomLimit - anchorRect.bottom)
            )
        anchoredBottom = openAbove
        endLeft = when {
            anchoredCentered -> (anchorRect.center.x - endW * 0.5f).coerceIn(marginPx, maxEndLeft)
            anchoredRight -> (anchorRect.right - endW).coerceIn(marginPx, maxEndLeft)
            else -> anchorRect.left.coerceIn(marginPx, maxEndLeft)
        }
        val maxBelowTop = (effectiveBottomLimit - endH).coerceAtLeast(marginPx)
        endTop = if (openAbove) {
            aboveTop.coerceIn(marginPx, maxEndTop)
        } else {
            belowTop.coerceIn(marginPx, maxBelowTop)
        }
        val seedW = minOf(anchorRect.width * 0.72f, endW).coerceAtLeast(48f)
        val seedH = minOf(endH * 0.34f, 44f).coerceAtLeast(24f)
        val seedLeft = when {
            anchoredCentered -> (anchorRect.center.x - seedW * 0.5f).coerceIn(marginPx, (overlayWf - marginPx - seedW).coerceAtLeast(marginPx))
            anchoredRight -> (endLeft + endW - seedW).coerceIn(marginPx, (overlayWf - marginPx - seedW).coerceAtLeast(marginPx))
            else -> endLeft
        }
        val seedTop = if (openAbove) (endTop + endH - seedH) else endTop
        startRect = Rect(seedLeft, seedTop, seedLeft + seedW, seedTop + seedH)
    } else {
        anchoredBottom = anchorRect.center.y >= overlayHf * 0.55f
        endLeft = when {
            directStartRect != null -> directStartRect.left.coerceIn(4f, (overlayWf - endW - 4f).coerceAtLeast(4f))
            anchoredCentered -> (anchorRect.center.x - endW * 0.5f).coerceIn(marginPx, maxEndLeft)
            anchoredRight -> (anchorRect.right - endW).coerceIn(marginPx, maxEndLeft)
            else -> anchorRect.left.coerceIn(marginPx, maxEndLeft)
        }
        endTop = if (directStartRect != null) {
            directStartRect.top.coerceIn(4f, (overlayHf - endH - 4f).coerceAtLeast(4f))
        } else if (anchoredBottom) {
            (anchorRect.bottom - endH).coerceIn(marginPx, maxEndTop)
        } else {
            anchorRect.top.coerceIn(marginPx, maxEndTop)
        }
        startRect = anchorRect
    }

    val startW = startRect.width.coerceAtLeast(16f)
    val startH = startRect.height.coerceAtLeast(16f)

    val baseCurW = lerpFloat(startW, endW, widthMorphT)
        .coerceIn(16f, (overlayWf - 8f).coerceAtLeast(16f))
    val curW = (baseCurW - parentInsetPx * 2f * pParentLayout).coerceAtLeast(16f)
    val curH = lerpFloat(startH, endH, heightMorphT)
        .coerceIn(16f, (overlayHf - 8f).coerceAtLeast(16f))
    val endCx = endLeft + endW * 0.5f
    val endCy = endTop + endH * 0.5f
    val rawCurCx = lerpFloat(startRect.center.x, endCx, centerT)
    val rawCurCy = lerpFloat(startRect.center.y, endCy, centerT)

    val baseLeft = (rawCurCx - baseCurW * 0.5f).coerceIn(4f, (overlayWf - baseCurW - 4f).coerceAtLeast(4f))
    val baseTop = (rawCurCy - curH * 0.5f).coerceIn(4f, (overlayHf - curH - 4f).coerceAtLeast(4f))
    val curLeft = (baseLeft + parentInsetPx * pParentLayout).coerceIn(4f, (overlayWf - curW - 4f).coerceAtLeast(4f))
    val curTop = (baseTop - parentRisePx * pParentLayout).coerceIn(4f, (overlayHf - curH - 4f).coerceAtLeast(4f))

    return PopoverParentFrameLayout(
        startRect = startRect,
        startW = startW,
        startH = startH,
        endW = endW,
        endH = endH,
        anchoredBottom = anchoredBottom,
        baseLeft = baseLeft,
        baseTop = baseTop,
        curW = curW,
        curH = curH,
        curLeft = curLeft,
        curTop = curTop,
        curCx = curLeft + curW * 0.5f,
        curCy = curTop + curH * 0.5f,
    )
}

internal data class PopoverChildCascadeLayout(
    val curLeft: Float,
    val curTop: Float,
    val curW: Float,
    val curH: Float,
)

internal fun computePopoverChildCascadeLayout(
    overlayWf: Float,
    overlayHf: Float,
    marginPx: Float,
    density: Density,
    childWInt: Int,
    childContentHeightPx: Int,
    lastExpandedParentIndex: Int,
    tappedLocalBounds: Pair<Float, Float>?,
    parentFrame: PopoverParentFrameLayout,
    cascadeProgress: Float,
    isDirectExitingFromChild: Boolean,
    visible: Boolean,
    directExitStartRect: Rect? = null,
): PopoverChildCascadeLayout {
    val childEndH = childContentHeightPx.toFloat().coerceAtLeast(44f)
    val defaultRowH = with(density) { 46.dp.toPx() }
    val defaultRowTop = with(density) { 5.dp.toPx() } + lastExpandedParentIndex * defaultRowH
    val rowLocalTop = tappedLocalBounds?.first ?: defaultRowTop
    val rowH = tappedLocalBounds?.second ?: defaultRowH

    // Compensate for the child Column's top `Spacer(5.dp)` so at cascadeProgress == 0
    // the L2 back-header text sits at the exact 0px vertical coordinate of the L1 parent row!
    val topLipPx = with(density) { 5.dp.toPx() }
    val childStartTop = (parentFrame.baseTop + rowLocalTop - topLipPx).coerceAtLeast(marginPx)
    val childStartH = (rowH + topLipPx * 2f).coerceAtLeast(with(density) { 54.dp.toPx() })
    val desiredChildTop = if (!parentFrame.anchoredBottom) {
        if (lastExpandedParentIndex == 0) {
            parentFrame.baseTop + topLipPx
        } else {
            childStartTop + with(density) { 2.dp.toPx() }
        }
    } else {
        (parentFrame.baseTop + rowLocalTop + rowH - childEndH).coerceAtLeast(marginPx)
    }
    val maxChildTop = (overlayHf - marginPx - childEndH).coerceAtLeast(marginPx)
    val childEndTop = desiredChildTop.coerceIn(marginPx, maxChildTop)

    return if (isDirectExitingFromChild || !visible) {
        // Tuck Level 2 briskly into the shrinking Level 1 frame during the first ~75% of cascadeProgress
        // so it NEVER balloons wider/taller than the anchor orb or overflows the bottom-right screen edge.
        val rawT = cascadeProgress.coerceIn(0f, 1f)
        val tuckLinear = ((rawT - 0.16f) / 0.84f).coerceIn(0f, 1f)
        val t = tuckLinear * tuckLinear * (3f - 2f * tuckLinear)

        val openW = (directExitStartRect?.width ?: childWInt.toFloat()).coerceAtLeast(16f)
        val openH = (directExitStartRect?.height ?: childEndH).coerceAtLeast(16f)
        val openLeft = (directExitStartRect?.left ?: parentFrame.baseLeft)
            .coerceIn(marginPx, (overlayWf - marginPx - openW).coerceAtLeast(marginPx))
        val openTop = (directExitStartRect?.top ?: childEndTop)
            .coerceIn(marginPx, (overlayHf - marginPx - openH).coerceAtLeast(marginPx))

        val childCurW = lerpFloat(parentFrame.curW, openW, t)
            .coerceIn(16f, (overlayWf - marginPx * 2f).coerceAtLeast(16f))
        val childCurH = lerpFloat(parentFrame.curH, openH, t)
            .coerceIn(16f, (overlayHf - marginPx * 2f).coerceAtLeast(16f))
        val curLeft = lerpFloat(parentFrame.curLeft, openLeft, t)
            .coerceIn(4f, (overlayWf - marginPx - childCurW).coerceAtLeast(4f))
        val curTop = lerpFloat(parentFrame.curTop, openTop, t)
            .coerceIn(4f, (overlayHf - marginPx - childCurH).coerceAtLeast(4f))
        PopoverChildCascadeLayout(
            curLeft = curLeft,
            curTop = curTop,
            curW = childCurW,
            curH = childCurH,
        )
    } else {
        val childCurW = childWInt.toFloat()
        PopoverChildCascadeLayout(
            curLeft = parentFrame.baseLeft.coerceIn(4f, (overlayWf - childCurW - 4f).coerceAtLeast(4f)),
            curTop = lerpFloat(childStartTop, childEndTop, cascadeProgress),
            curW = childCurW,
            curH = lerpFloat(childStartH, childEndH, cascadeProgress)
                .coerceIn(16f, (overlayHf - 8f).coerceAtLeast(16f)),
        )
    }
}

internal data class MorphPanelFrameLayout(
    val startRect: Rect,
    val startW: Float,
    val startH: Float,
    val endW: Float,
    val endH: Float,
    val anchoredBottom: Boolean,
    val curW: Float,
    val curH: Float,
    val curLeft: Float,
    val curTop: Float,
)

internal fun resolveMorphPanelStartRect(
    rawAnchor: Rect?,
    overlayOriginInRoot: Offset,
    marginPx: Float,
    fallbackAnchorPx: Float,
): Rect = if (rawAnchor != null && rawAnchor != Rect.Zero) {
    rawAnchor.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
} else {
    Rect(
        left = marginPx,
        top = marginPx + fallbackAnchorPx,
        right = marginPx + fallbackAnchorPx * 3f,
        bottom = marginPx + fallbackAnchorPx * 2f,
    )
}

internal fun computeMorphPanelFrameLayout(
    overlayWf: Float,
    overlayHf: Float,
    marginPx: Float,
    bottomClearancePx: Float,
    hasExplicitWidth: Boolean,
    hasBottomClearance: Boolean,
    startRect: Rect,
    contentWidthPx: Int,
    contentHeightPx: Int,
    widthMorphT: Float,
    heightMorphT: Float,
    centerT: Float,
): MorphPanelFrameLayout {
    val startW = startRect.width.coerceAtLeast(24f)
    val startH = startRect.height.coerceAtLeast(24f)
    val endW = contentWidthPx.toFloat().coerceAtLeast(1f)
    val endH = contentHeightPx.toFloat().coerceAtLeast(1f)

    val maxEndLeft = (overlayWf - marginPx - endW).coerceAtLeast(marginPx)
    val maxEndTop = (overlayHf - bottomClearancePx - endH).coerceAtLeast(marginPx)
    val anchoredRight = startRect.center.x >= overlayWf * 0.55f
    val anchoredBottom = !hasBottomClearance && startRect.center.y >= overlayHf * 0.55f
    val endLeft = if (!hasExplicitWidth) {
        marginPx
    } else if (anchoredRight) {
        (startRect.right - endW).coerceIn(marginPx, maxEndLeft)
    } else {
        startRect.left.coerceIn(marginPx, maxEndLeft)
    }
    val endTop = if (anchoredBottom) {
        (startRect.bottom - endH).coerceIn(marginPx, maxEndTop)
    } else {
        startRect.top.coerceIn(marginPx, maxEndTop)
    }

    val curW = lerpFloat(startW, endW, widthMorphT)
        .coerceIn(16f, (overlayWf - 8f).coerceAtLeast(16f))
    val curH = lerpFloat(startH, endH, heightMorphT)
        .coerceIn(16f, (overlayHf - 8f).coerceAtLeast(16f))
    // Match top-right VitroGlassPopoverMenu (`computePopoverParentFrameLayout`) 1:1:
    // dual-spring center + size decoupling gives the identical elastic droplet suck-in feel!
    val endCx = endLeft + endW * 0.5f
    val endCy = endTop + endH * 0.5f
    val rawCurCx = lerpFloat(startRect.center.x, endCx, centerT)
    val rawCurCy = lerpFloat(startRect.center.y, endCy, centerT)

    return MorphPanelFrameLayout(
        startRect = startRect,
        startW = startW,
        startH = startH,
        endW = endW,
        endH = endH,
        anchoredBottom = anchoredBottom,
        curW = curW,
        curH = curH,
        curLeft = (rawCurCx - curW * 0.5f).coerceIn(4f, (overlayWf - curW - 4f).coerceAtLeast(4f)),
        curTop = (rawCurCy - curH * 0.5f).coerceIn(4f, (overlayHf - curH - 4f).coerceAtLeast(4f)),
    )
}

@Stable
internal class VitroPopoverEntry(
    val token: Any,
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    items: List<VitroGlassPopoverItem>,
    palette: AppPalette,
    style: ReadingStyle,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop?,
    width: Dp,
    anchorCornerDp: Dp,
    anchorIcon: ImageVector?,
    anchorIconSize: Dp,
    anchorContent: (@Composable () -> Unit)? = null,
    tintOverride: Color = Color.Unspecified,
    saturationOverride: Float = Float.NaN,
    textShadow: Shadow? = null,
    placement: VitroPopoverPlacement = VitroPopoverPlacement.CoverAnchor,
    anchorGapDp: Dp = 8.dp,
    bottomClearanceDp: Dp = 0.dp,
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
    preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop> = emptyList(),
    preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer> = emptyList(),
) {
    var visible by mutableStateOf(visible)
    var anchorBoundsInRoot by mutableStateOf(anchorBoundsInRoot)
    var items by mutableStateOf(items)
    var palette by mutableStateOf(palette)
    var style by mutableStateOf(style)
    var onDismiss by mutableStateOf(onDismiss)
    var backdrop by mutableStateOf(backdrop)
    var width by mutableStateOf(width)
    var anchorCornerDp by mutableStateOf(anchorCornerDp)
    var anchorIcon by mutableStateOf(anchorIcon)
    var anchorIconSize by mutableStateOf(anchorIconSize)
    var anchorContent by mutableStateOf(anchorContent)
    var tintOverride by mutableStateOf(tintOverride)
    var saturationOverride by mutableFloatStateOf(saturationOverride)
    var textShadow by mutableStateOf(textShadow)
    var placement by mutableStateOf(placement)
    var anchorGapDp by mutableStateOf(anchorGapDp)
    var bottomClearanceDp by mutableStateOf(bottomClearanceDp)
    var onPresentingChanged by mutableStateOf(onPresentingChanged)
    internal var onOrbVisibilityChanged by mutableStateOf(onOrbVisibilityChanged)
    var preBlurredBackdrops by mutableStateOf(preBlurredBackdrops)
    var preBlurredLayers by mutableStateOf(preBlurredLayers)
}

@Stable
internal class VitroMorphingPanelEntry(
    val token: Any,
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    palette: AppPalette,
    style: ReadingStyle,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop?,
    width: Dp,
    horizontalMarginDp: Dp,
    bottomClearanceDp: Dp,
    anchorCornerDp: Dp,
    panelCornerDp: Dp,
    anchorContent: (@Composable () -> Unit)? = null,
    tintOverride: Color,
    scrimAlpha: Float = 0f,
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var visible by mutableStateOf(visible)
    var anchorBoundsInRoot by mutableStateOf(anchorBoundsInRoot)
    var palette by mutableStateOf(palette)
    var style by mutableStateOf(style)
    var onDismiss by mutableStateOf(onDismiss)
    var backdrop by mutableStateOf(backdrop)
    var width by mutableStateOf(width)
    var horizontalMarginDp by mutableStateOf(horizontalMarginDp)
    var bottomClearanceDp by mutableStateOf(bottomClearanceDp)
    var anchorCornerDp by mutableStateOf(anchorCornerDp)
    var panelCornerDp by mutableStateOf(panelCornerDp)
    var anchorContent by mutableStateOf(anchorContent)
    var tintOverride by mutableStateOf(tintOverride)
    var scrimAlpha by mutableFloatStateOf(scrimAlpha)
    var onPresentingChanged by mutableStateOf(onPresentingChanged)
    var onOrbVisibilityChanged by mutableStateOf(onOrbVisibilityChanged)
    var content by mutableStateOf(content)
}

@Composable
internal fun VitroPopoverGlassPane(
    modifier: Modifier = Modifier,
    glassShape: CornerBasedShape,
    surfaceAlphaProvider: () -> Float,
    elevationFactorProvider: () -> Float,
    boundsTProvider: () -> Float = { 1f },
    isMorphingBoundsState: State<Boolean>,
    isPaneHiddenState: State<Boolean>,
    isDark: Boolean,
    powerSave: Boolean,
    isFromLargeOrb: Boolean,
    alwaysRenderGlass: Boolean = false,
    usingFallback: Boolean,
    dockShadowCache: Ios27DockElevationRenderCache,
    dockRimCache: Ios27DockElevationRenderCache,
    dockLightRimBrush: Brush,
    palette: AppPalette,
    readingStyle: ReadingStyle,
    backdrop: GlassBackdrop?,
    stableTint: Color,
    saturationOverride: Float = Float.NaN,
    disableLightCenterVeil: Boolean = false,
    glassState: GlassEffectState?,
    fingerPointerProvider: () -> Offset,
    fingerPressed: Boolean,
    showFingerHighlight: Boolean = true,
) {
    val isMorphingBounds = isMorphingBoundsState.value
    val isPaneHidden = isPaneHiddenState.value
    Box(
        modifier = modifier
            .then(
                if (isFromLargeOrb) {
                    Modifier
                } else {
                    Modifier.graphicsLayer {
                        val a = surfaceAlphaProvider()
                        alpha = a
                        compositingStrategy = if (a in 0.004f..0.996f) {
                            CompositingStrategy.Offscreen
                        } else {
                            CompositingStrategy.Auto
                        }
                    }
                },
            )
            .drawBehind {
                val elev = elevationFactorProvider()
                val bT = boundsTProvider().coerceIn(0f, 1f)
                if (isFromLargeOrb && !alwaysRenderGlass && !usingFallback && isMorphingBounds && !isPaneHidden && size.width > 1f && size.height > 1f) {
                    dockShadowCache.updateGeometry(glassShape, size, layoutDirection, this, 0f)
                    dockShadowCache.outline?.let { drawOutline(outline = it, color = stableTint) }
                }
                val smoothShadowFade = ((bT - 0.55f) / 0.45f).coerceIn(0f, 1f)
                val effectiveShadowScale = elev * smoothShadowFade
                if (!powerSave && !isDark && isFromLargeOrb && effectiveShadowScale > 0.004f) {
                    drawIos27DockOuterShadows(
                        cache = dockShadowCache,
                        shape = glassShape,
                        isDark = false,
                        shadowScale = effectiveShadowScale,
                    )
                }
            }
            .ios27GlassSurface(
                shape = glassShape,
                palette = palette,
                style = readingStyle,
                variant = Ios27GlassVariant.Chrome,
                backdrop = backdrop,
                tintOverride = stableTint,
                saturationOverride = saturationOverride,
                isInteractive = false,
                state = glassState,
                showContrastBorder = usingFallback,
                shadowScale = 0f,
                isHidden = isPaneHidden || (isFromLargeOrb && !alwaysRenderGlass && isMorphingBounds),
                disableAcrossBlur = isMorphingBounds,
                showFingerHighlight = showFingerHighlight,
                fingerPressedOverride = fingerPressed,
                externalFingerControlled = true,
                fingerPointerProvider = fingerPointerProvider,
            )
            .ios27FeatheredCenterVeil(
                isLight = !isDark,
                peakAlpha = 0.08f,
                enabled = !usingFallback && !isDark && !isPaneHidden && !disableLightCenterVeil,
            )
            .drawBehind {
                if (!usingFallback && !isDark && isFromLargeOrb) {
                    drawIos27DockOpticalRim(
                        cache = dockRimCache,
                        shape = glassShape,
                        rimBrush = dockLightRimBrush,
                        rimAlpha = elevationFactorProvider(),
                    )
                }
            },
    )
}

@Composable
internal fun VitroGlassMorphingPanelCore(
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    palette: AppPalette,
    readingStyle: ReadingStyle,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop?,
    width: Dp,
    horizontalMarginDp: Dp,
    bottomClearanceDp: Dp,
    anchorCornerDp: Dp,
    panelCornerDp: Dp,
    anchorContent: (@Composable () -> Unit)? = null,
    tintOverride: Color,
    scrimAlpha: Float = 0f,
    animateOnEnter: Boolean,
    onPresentingChanged: ((Boolean) -> Unit)?,
    onOrbVisibilityChanged: ((Float) -> Unit)?,
    onSettled: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnPresentingChanged by rememberUpdatedState(onPresentingChanged)
    val currentOnOrbVisibilityChanged by rememberUpdatedState(onOrbVisibilityChanged)

    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var lastValidAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    if (anchorBoundsInRoot != null && anchorBoundsInRoot != Rect.Zero) {
        lastValidAnchorBounds = anchorBoundsInRoot
    }

    val springs = rememberVitroPopoverMorphSprings(
        visible = visible,
        animateOnEnter = animateOnEnter,
        labelPrefix = "vitroMorphPanel",
        criticallyDampedClose = false,
    )
    var closingSettledOut by remember { mutableStateOf(false) }
    // Monotonic closing progress guard: preserves the exact top-right elastic spring curve
    // while guaranteeing spring rebound can NEVER decrease orbVisibility or blink the pill!
    val minCloseMetricRef = remember { floatArrayOf(1f) }
    if (visible) {
        closingSettledOut = false
        minCloseMetricRef[0] = 1f
    }
    val arrivedAtStart = springs.arrivedAtStart
    val isSettledClosed = springs.isSettledClosed
    val active = !closingSettledOut

    fun monotonicCloseMetric(): Float {
        if (visible) return 1f
        val cur = springs.collapseMetric()
        if (cur < minCloseMetricRef[0]) {
            minCloseMetricRef[0] = cur
        }
        return minCloseMetricRef[0]
    }

    val hasBorderlessAnchor = anchorContent != null
    fun resolveSmoothOrbVisibility(): Float = if (hasBorderlessAnchor) {
        springs.resolveOrbVisibilityFraction(
            hasItems = true,
            hasBorderlessAnchor = true,
            isFromLargeOrb = false,
        )
    } else {
        when {
            visible -> 0f
            arrivedAtStart -> 1f
            else -> {
                val dockRampRaw = ((0.12f - monotonicCloseMetric()) / 0.11f).coerceIn(0f, 1f)
                dockRampRaw * dockRampRaw * (3f - 2f * dockRampRaw)
            }
        }
    }

    fun resolveSmoothSurfaceAlpha(): Float = if (hasBorderlessAnchor) {
        springs.resolveSurfaceAlpha(
            hasItems = true,
            hasBorderlessAnchor = true,
            isFromLargeOrb = false,
        )
    } else {
        when {
            visible -> 1f
            arrivedAtStart -> 0f
            else -> (1f - resolveSmoothOrbVisibility()).coerceIn(0f, 1f)
        }
    }

    if (active) {
        SideEffect {
            if (visible) {
                currentOnPresentingChanged?.invoke(true)
                currentOnOrbVisibilityChanged?.invoke(0f)
            } else if (arrivedAtStart) {
                currentOnOrbVisibilityChanged?.invoke(1f)
                currentOnPresentingChanged?.invoke(false)
            }
        }
        LaunchedEffect(visible, arrivedAtStart) {
            snapshotFlow { resolveSmoothOrbVisibility() }
                .distinctUntilChanged()
                .collect { frac ->
                    currentOnOrbVisibilityChanged?.invoke(frac)
                }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            currentOnOrbVisibilityChanged?.invoke(1f)
            currentOnPresentingChanged?.invoke(false)
        }
    }

    LaunchedEffect(visible, arrivedAtStart, isSettledClosed) {
        if (visible) {
            currentOnPresentingChanged?.invoke(true)
            currentOnOrbVisibilityChanged?.invoke(0f)
        } else if (arrivedAtStart) {
            currentOnOrbVisibilityChanged?.invoke(1f)
            currentOnPresentingChanged?.invoke(false)
            closingSettledOut = true
            onSettled?.invoke()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                if (pos != overlayOriginInRoot) {
                    overlayOriginInRoot = pos
                }
            },
    ) {
        if (!active) return@Box

        BackHandler(enabled = visible) {
            currentOnDismiss()
        }

        val panelGeometry = remember { VitroPopoverPanelGeometry() }
        val glassState = if (backdrop != null) rememberGlassEffectState() else null
        val isLight = palette.isLight
        val isDark = !isLight
        val blurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
        val baseTintAlpha = ios27BaseTintAlpha(blurLevel, isDark)
        val powerSave = LocalPowerSaveMode.current
        val usingFallback = backdrop == null || powerSave
        val dockShadowCache = remember { Ios27DockElevationRenderCache() }
        val dockRimCache = remember { Ios27DockElevationRenderCache() }
        val dockLightRimBrush = rememberDockOpticalRimBrush(isDark = false)

        // Match top-right VitroGlassPopoverMenu base glass 1:1 (pure transparent Liquid Glass with zero extra haze);
        // only add a smooth extra wash when an explicit `tintOverride` (e.g. Create/Rename editor card) is requested.
        val basePopoverTint = remember(usingFallback, isDark, blurLevel, baseTintAlpha) {
            resolvePopoverStableTint(
                usingFallback = usingFallback,
                isDark = isDark,
                blurLevel = blurLevel,
                baseTintAlpha = baseTintAlpha,
                tintOverride = Color.Unspecified,
            )
        }
        val extraTintWashColor = remember(usingFallback, basePopoverTint, tintOverride) {
            if (usingFallback || !tintOverride.isSpecified) {
                Color.Transparent
            } else {
                val baseEff = basePopoverTint.alpha * 0.85f
                val targetEff = tintOverride.alpha.coerceIn(0f, 0.95f)
                val washA = ((targetEff - baseEff) / (1f - baseEff).coerceAtLeast(0.1f)).coerceIn(0f, 0.92f)
                tintOverride.copy(alpha = washA)
            }
        }

        val coroutineScope = rememberCoroutineScope()
        val dragPullX = remember { Animatable(0f) }
        val dragPullY = remember { Animatable(0f) }
        var isTouching by remember { mutableStateOf(false) }
        var localPointer by remember { mutableStateOf(Offset.Unspecified) }

        LaunchedEffect(visible) {
            if (!visible) {
                isTouching = false
                localPointer = Offset.Unspecified
                launch { dragPullX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 520f)) }
                launch { dragPullY.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 520f)) }
            }
        }

        val marginPx = with(density) { horizontalMarginDp.toPx() }
        val hasExplicitWidth = width != Dp.Unspecified
        val targetWidthPx = if (hasExplicitWidth) with(density) { width.roundToPx().coerceAtLeast(160) } else 0
        val hasBottomClearance = bottomClearanceDp != Dp.Unspecified
        val bottomClearancePx = if (hasBottomClearance) with(density) { bottomClearanceDp.toPx() } else marginPx
        val fallbackAnchorPx = with(density) { 44.dp.toPx() }

        val dynamicGlassShape = rememberDynamicPopoverGlassShape(
            anchorCornerDp = anchorCornerDp,
            targetCornerDp = panelCornerDp,
            boundsTProvider = { springs.boundsT() },
        )
        val opticalRimBrush = remember(isLight) { createMorphPanelOpticalRimBrush(isLight) }

        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                // [0] Fullscreen outside-tap scrim catching dismiss gestures outside the morphing glass panel
                val animatedScrimAlpha by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (visible) scrimAlpha.coerceIn(0f, 0.65f) else 0f,
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = if (visible) 180 else 140),
                    label = "morphPanelScrimAlpha",
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val a = animatedScrimAlpha * springs.boundsT().coerceIn(0f, 1f)
                            if (a > 0.002f) {
                                drawRect(Color.Black.copy(alpha = a))
                            }
                        }
                        .then(
                            if (visible) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { currentOnDismiss() },
                                )
                            } else {
                                Modifier
                            },
                        ),
                )

                // [1] Live Vitro Liquid Glass morphing surface matching top-right VitroGlassPopoverMenu 1:1
                val morphingBoundsState = remember { mutableStateOf(false) }
                val paneHiddenState = remember(springs, visible, arrivedAtStart) {
                    derivedStateOf { resolveSmoothSurfaceAlpha() <= 0.004f }
                }
                VitroPopoverGlassPane(
                    modifier = Modifier.drawWithContent {
                        drawContent()
                        if (extraTintWashColor.alpha > 0.003f && size.width > 1f && size.height > 1f) {
                            val surfaceA = resolveSmoothSurfaceAlpha()
                            val raw = ((springs.boundsT() - 0.08f) / 0.38f).coerceIn(0f, 1f)
                            val washAlpha = extraTintWashColor.alpha * (raw * raw * (3f - 2f * raw)) * surfaceA
                            if (washAlpha > 0.003f) {
                                val rPx = lerpFloat(anchorCornerDp.value, panelCornerDp.value, springs.boundsT())
                                    .coerceAtLeast(4f)
                                    .dp
                                    .toPx()
                                    .coerceAtMost(minOf(size.width, size.height) * 0.5f)
                                drawRoundRect(
                                    color = extraTintWashColor.copy(alpha = washAlpha),
                                    cornerRadius = CornerRadius(rPx, rPx),
                                )
                            }
                        }
                    },
                    glassShape = dynamicGlassShape,
                    surfaceAlphaProvider = { resolveSmoothSurfaceAlpha() },
                    elevationFactorProvider = { resolveSmoothSurfaceAlpha() },
                    isMorphingBoundsState = morphingBoundsState,
                    isPaneHiddenState = paneHiddenState,
                    isDark = isDark,
                    powerSave = powerSave,
                    isFromLargeOrb = false,
                    usingFallback = usingFallback,
                    dockShadowCache = dockShadowCache,
                    dockRimCache = dockRimCache,
                    dockLightRimBrush = dockLightRimBrush,
                    palette = palette,
                    readingStyle = readingStyle,
                    backdrop = backdrop,
                    stableTint = basePopoverTint,
                    glassState = glassState,
                    fingerPointerProvider = { localPointer },
                    fingerPressed = isTouching,
                    showFingerHighlight = true,
                )

                // [2] Interactive custom panel content with elastic pull on non-child-consumed drags
                Box(
                    modifier = Modifier
                        .clip(dynamicGlassShape)
                        .graphicsLayer {
                            val fade = springs.contentFade(openStart = 0.24f, closeStart = 0.30f)
                            transformOrigin = TransformOrigin(
                                pivotFractionX = 0f,
                                pivotFractionY = if (panelGeometry.anchoredBottom) 1f else 0f,
                            )
                            val scale = lerpFloat(0.88f, 1.0f, fade)
                            scaleX = scale
                            scaleY = scale
                            alpha = fade
                        }
                        .pointerInput(visible) {
                            if (!visible) return@pointerInput
                            val maxPullXPx = with(density) { 14.dp.toPx() }
                            val maxPullYPx = with(density) { 14.dp.toPx() }
                            val dismissPullUpPx = with(density) { 54.dp.toPx() }
                            awaitEachGesture {
                                val firstEvent = awaitPointerEvent(PointerEventPass.Main)
                                val down = firstEvent.changes.firstOrNull { it.pressed } ?: return@awaitEachGesture
                                val startPos = down.position
                                val pointerId = down.id
                                isTouching = true
                                localPointer = startPos
                                var maxUpPull = 0f
                                var draggingPanel = false

                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!change.pressed) {
                                        isTouching = false
                                        localPointer = Offset.Unspecified
                                        if (draggingPanel && maxUpPull >= dismissPullUpPx) {
                                            currentOnDismiss()
                                        }
                                        coroutineScope.launch {
                                            dragPullX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                        }
                                        coroutineScope.launch {
                                            dragPullY.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                        }
                                        break
                                    }
                                    localPointer = change.position
                                    if (!change.isConsumed) {
                                        val dx = change.position.x - startPos.x
                                        val dy = change.position.y - startPos.y
                                        if (!draggingPanel && hypot(dx, dy) > viewConfiguration.touchSlop) {
                                            draggingPanel = true
                                        }
                                        if (draggingPanel) {
                                            change.consume()
                                            if (-dy > maxUpPull) maxUpPull = -dy
                                            val rx = maxPullXPx * tanh(dx * 0.24f / maxPullXPx.coerceAtLeast(1f))
                                            val ry = maxPullYPx * tanh(dy * 0.24f / maxPullYPx.coerceAtLeast(1f))
                                            coroutineScope.launch {
                                                dragPullX.snapTo(rx)
                                                dragPullY.snapTo(ry)
                                            }
                                        }
                                    }
                                }
                            }
                        },
                ) {
                    content()
                }

                // [3] Keep slot index stable; pure Liquid Glass shader already renders its own optical rim
                // (no extra 0.85dp Compose border, matching top-right VitroGlassPopoverMenu 1:1!)
                Box(modifier = Modifier)

                // [4] Optional borderless anchor text/icon overlay matching VitroGlassPopoverMenu 1:1
                if (anchorContent != null) {
                    VitroPopoverAnchorContentOverlay(
                        panelGeometry = panelGeometry,
                        boundsTProvider = { springs.boundsT() },
                        iconAlignTProvider = { springs.iconAlignT() },
                        popoverIconAlphaProvider = {
                            springs.popoverIconAlpha(
                                hasBorderlessAnchor = true,
                                isFromLargeOrb = false,
                            )
                        },
                        content = anchorContent,
                    )
                } else {
                    Box(modifier = Modifier)
                }
            },
        ) { measurables, constraints ->
            val overlayW = constraints.maxWidth.coerceAtLeast(1)
            val overlayH = constraints.maxHeight.coerceAtLeast(1)
            val overlayWf = overlayW.toFloat()
            val overlayHf = overlayH.toFloat()

            val scrimPlaceable = measurables[0].measure(Constraints.fixed(overlayW, overlayH))
            val startRect = resolveMorphPanelStartRect(
                rawAnchor = anchorBoundsInRoot ?: lastValidAnchorBounds,
                overlayOriginInRoot = overlayOriginInRoot,
                marginPx = marginPx,
                fallbackAnchorPx = fallbackAnchorPx,
            )

            val maxAvailWidthPx = (overlayW - (marginPx * 2f).roundToInt()).coerceAtLeast(160)
            val effectiveWidthPx = if (hasExplicitWidth) {
                targetWidthPx.coerceAtMost(maxAvailWidthPx)
            } else {
                maxAvailWidthPx
            }
            val maxPanelHeightPx = if (hasBottomClearance) {
                (overlayHf - startRect.top - bottomClearancePx).roundToInt().coerceAtLeast(180)
            } else {
                (overlayH - (marginPx * 2f).roundToInt()).coerceAtLeast(120)
            }
            val contentPlaceable = measurables[2].measure(
                if (hasBottomClearance) {
                    Constraints.fixed(effectiveWidthPx, maxPanelHeightPx)
                } else {
                    Constraints(
                        minWidth = effectiveWidthPx,
                        maxWidth = effectiveWidthPx,
                        minHeight = 0,
                        maxHeight = maxPanelHeightPx,
                    )
                },
            )
            val frame = computeMorphPanelFrameLayout(
                overlayWf = overlayWf,
                overlayHf = overlayHf,
                marginPx = marginPx,
                bottomClearancePx = bottomClearancePx,
                hasExplicitWidth = hasExplicitWidth,
                hasBottomClearance = hasBottomClearance,
                startRect = startRect,
                contentWidthPx = contentPlaceable.width,
                contentHeightPx = contentPlaceable.height,
                widthMorphT = springs.widthMorphT(),
                heightMorphT = springs.heightMorphT(),
                centerT = springs.centerTState.value,
            )

            panelGeometry.startW = frame.startW
            panelGeometry.startH = frame.startH
            panelGeometry.endW = frame.endW
            panelGeometry.endH = frame.endH
            panelGeometry.curW = frame.curW
            panelGeometry.curH = frame.curH
            panelGeometry.anchoredBottom = frame.anchoredBottom

            val glassConstraints = Constraints.fixed(
                frame.curW.roundToInt().coerceAtLeast(1),
                frame.curH.roundToInt().coerceAtLeast(1),
            )
            val glassPlaceable = measurables[1].measure(glassConstraints)
            val rimPlaceable = measurables[3].measure(glassConstraints)
            val anchorPlaceable = if (anchorContent != null) {
                measurables[4].measure(Constraints())
            } else {
                measurables[4].measure(Constraints.fixed(0, 0))
            }

            layout(overlayW, overlayH) {
                scrimPlaceable.placeRelative(0, 0)
                val x = (frame.curLeft + dragPullX.value).roundToInt()
                val y = (frame.curTop + dragPullY.value).roundToInt()
                glassPlaceable.placeRelative(x, y)
                contentPlaceable.placeRelativeWithLayer(x, y) {
                    val clipW = frame.curW.coerceAtLeast(1f)
                    val clipH = frame.curH.coerceAtLeast(1f)
                    if (clipW < frame.endW - 1f || clipH < frame.endH - 1f) {
                        val rPx = with(density) {
                            lerpFloat(anchorCornerDp.value, panelCornerDp.value, springs.boundsT())
                                .coerceAtLeast(4f)
                                .dp
                                .toPx()
                        }
                        clip = true
                        shape = MorphRectClipShape(
                            widthPx = clipW.roundToInt().coerceAtLeast(1),
                            heightPx = clipH.roundToInt().coerceAtLeast(1),
                            cornerPx = rPx.roundToInt().coerceAtLeast(1),
                        )
                    }
                }
                if (anchorContent != null) {
                    val alignT = springs.iconAlignT()
                    val curCx = frame.curLeft + frame.curW * 0.5f
                    val curCy = frame.curTop + frame.curH * 0.5f
                    val iconCx = lerpFloat(curCx, frame.startRect.center.x, alignT)
                    val iconCy = lerpFloat(curCy, frame.startRect.center.y, alignT)
                    anchorPlaceable.placeRelative(
                        (iconCx + dragPullX.value - anchorPlaceable.width * 0.5f).roundToInt(),
                        (iconCy + dragPullY.value - anchorPlaceable.height * 0.5f).roundToInt(),
                    )
                }
                rimPlaceable.placeRelative(x, y)
            }
        }
    }
}
