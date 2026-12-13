package com.squartor.reader.ui.reader

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.FusedGlassCapsuleDefaults
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ios27BaseTintAlpha
import com.squartor.reader.ui.glass.ios27ChromeTint
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal const val VITRO_TINT_ALPHA_MULTIPLIER = 0.85f

/**
 * Strictly monotonic C¹-continuous effective opacity curve for Reader overlays across `0%..100%`
 * (eliminating the abrupt 95% -> 100% cliff previously caused by Vitro's 0.85x tint alpha cap).
 */
internal fun computeReaderOverlayTargetOpacity(opacity: Float, isDark: Boolean): Float {
    val op = opacity.coerceIn(0f, 1f)
    val opEase = 0.35f * op + 0.65f * op * op
    return if (isDark) {
        (0.16f + opEase * 0.84f).coerceIn(0.16f, 1f)
    } else {
        (0.12f + opEase * 0.88f).coerceIn(0.12f, 1f)
    }
}

internal data class ReaderSheetOpacityMix(
    val targetOpacity: Float,
    val vitroTintAlpha: Float,
    val postVitroVeilAlpha: Float,
)

/**
 * Splits [computeReaderOverlayTargetOpacity] into Vitro's tint alpha (which Vitro internally scales
 * by 0.85) plus the exact Porter-Duff SrcOver post-Vitro veil alpha needed above ~85% so that
 * `0%..95%..100%` transitions smoothly with zero step discontinuity.
 */
internal fun resolveReaderSheetOpacityMix(opacity: Float, isDark: Boolean): ReaderSheetOpacityMix {
    val target = computeReaderOverlayTargetOpacity(opacity, isDark)
    val vitroAlpha = (target / VITRO_TINT_ALPHA_MULTIPLIER).coerceIn(0f, 1f)
    val vitroEffective = vitroAlpha * VITRO_TINT_ALPHA_MULTIPLIER
    val postVeil = if (target > vitroEffective + 0.001f) {
        ((target - vitroEffective) / (1f - vitroEffective).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
    } else {
        0f
    }
    return ReaderSheetOpacityMix(
        targetOpacity = target,
        vitroTintAlpha = vitroAlpha,
        postVitroVeilAlpha = postVeil,
    )
}

private class ReaderSheetPanelGeometry {
    var startW by mutableFloatStateOf(0f)
    var startH by mutableFloatStateOf(0f)
    var endW by mutableFloatStateOf(0f)
    var endH by mutableFloatStateOf(0f)
    var curLeft by mutableFloatStateOf(0f)
    var curTop by mutableFloatStateOf(0f)
    var curW by mutableFloatStateOf(0f)
    var curH by mutableFloatStateOf(0f)
    var curCornerPx by mutableFloatStateOf(0f)
}

internal val MorphSheetDefaultGhostAlphaProvider: () -> Float = { 1f }
internal val MorphSheetDefaultDragOffsetProvider: () -> Float = { 0f }

/**
 * 局部实时浮层不透明度覆写通道（Float.NaN 表示未在拖动滑块）：
 * 拖动「浮层背景不透明度」滑块时仅局部刷新 ReaderMorphGlassShell 与滑块标签，
 * 避免每滑动 5% 触发全局 AppViewModel.readingStyle 更新导致整棵应用树（57ms UI）与底图（19ms GPU）重绘；
 * 松手时一次性落盘提交到 ReadingStyle。
 */
internal val LocalLiveReaderOverlayOpacityState =
    androidx.compose.runtime.compositionLocalOf<androidx.compose.runtime.MutableFloatState?> { null }

internal class ReaderSheetMorphValues(
    val rawWidthTState: State<Float>,
    val rawHeightTState: State<Float>,
    val centerTState: State<Float>,
    val boundsTState: State<Float>,
    val collapseMetricState: State<Float>,
    val isSettledClosedState: State<Boolean>,
) {
    val rawWidthT: Float get() = rawWidthTState.value
    val rawHeightT: Float get() = rawHeightTState.value
    val centerT: Float get() = centerTState.value
    val boundsT: Float get() = boundsTState.value
    val collapseMetric: Float get() = collapseMetricState.value
    val isSettledClosed: Boolean get() = isSettledClosedState.value
}

internal enum class ReaderMorphOrigin {
    Toc,
    Settings,
    PageWheel,
    Search,
    ImagesGallery,
    BookInfo,
    TtsSettings,
}

internal class MorphSheetHandle(
    val morph: ReaderSheetMorphValues,
    val visible: Boolean,
)

@Composable
internal fun rememberMorphSheetHandle(
    targetOpen: Boolean,
    labelPrefix: String,
    usePageWheelSpring: Boolean = false,
): MorphSheetHandle {
    val expandedState = remember { MutableTransitionState(false) }
    expandedState.targetState = targetOpen
    val morph = if (usePageWheelSpring) {
        rememberPageWheelMorphValues(expandedState, labelPrefix = labelPrefix)
    } else {
        rememberReaderSheetMorphValues(expandedState, labelPrefix = labelPrefix)
    }
    var sheetVisible by remember { mutableStateOf(targetOpen) }
    if (targetOpen && !sheetVisible) {
        sheetVisible = true
    }
    LaunchedEffect(targetOpen, morph.isSettledClosed) {
        if (!targetOpen && morph.isSettledClosed) {
            sheetVisible = false
        }
    }
    return remember(morph, sheetVisible) {
        MorphSheetHandle(morph = morph, visible = sheetVisible)
    }
}

@Composable
internal fun rememberMorphSheetDockRevealProvider(
    targetOpen: Boolean,
    sheetVisible: Boolean,
    morph: ReaderSheetMorphValues,
): () -> Float {
    val latestTargetOpen = rememberUpdatedState(targetOpen)
    val latestSheetVisible = rememberUpdatedState(sheetVisible)
    return remember(morph) {
        {
            when {
                latestTargetOpen.value -> 0f
                !latestSheetVisible.value || morph.isSettledClosed -> 1f
                else -> {
                    val raw = ((0.068f - morph.collapseMetric) / 0.032f).coerceIn(0f, 1f)
                    raw * raw * (3f - 2f * raw)
                }
            }
        }
    }
}

@Composable
internal fun rememberMorphSheetCollapseMetricProvider(
    sheetVisible: Boolean,
    morph: ReaderSheetMorphValues,
): () -> Float {
    val latestSheetVisible = rememberUpdatedState(sheetVisible)
    return remember(morph) {
        {
            if (latestSheetVisible.value && !morph.isSettledClosed) morph.collapseMetric else 0f
        }
    }
}

@Composable
internal fun rememberMorphSheetSiblingAlphaProvider(
    sheetVisible: Boolean,
    morph: ReaderSheetMorphValues,
): () -> Float {
    val latestSheetVisible = rememberUpdatedState(sheetVisible)
    return remember(morph) {
        {
            if (!latestSheetVisible.value || morph.isSettledClosed) {
                1f
            } else {
                (1f - (morph.boundsT / 0.35f).coerceIn(0f, 1f))
            }
        }
    }
}

internal class MorphSheetPullDismissController(
    val offsetYProvider: () -> Float,
    val onPullDownDelta: (Float) -> Unit,
    val onPullDownRelease: (Float) -> Unit,
)

/**
 * Interactive pull-down-to-dismiss controller for morph sheets (e.g. BookInfo): zero-latency
 * synchronous finger tracking during drag, handing off seamlessly into the morph collapse with
 * zero upward snap-back.
 */
@Composable
internal fun rememberMorphSheetPullDismissController(
    targetOpen: Boolean,
    view: View,
    onDismiss: () -> Unit,
): MorphSheetPullDismissController {
    val density = LocalDensity.current
    val pullDismissDistPx = remember(density) { with(density) { 76.dp.toPx() } }
    val pullDismissVelPx = remember(density) { with(density) { 580.dp.toPx() } }
    val pullRubberKneePx = remember(density) { with(density) { 140.dp.toPx() } }

    val pullScope = rememberCoroutineScope()
    val pullOffsetYState = remember { mutableFloatStateOf(0f) }
    val pullAnimJobHolder = remember { arrayOfNulls<Job>(1) }
    val latestTargetOpen = rememberUpdatedState(targetOpen)
    val latestOnDismiss = rememberUpdatedState(onDismiss)

    LaunchedEffect(targetOpen) {
        pullAnimJobHolder[0]?.cancel()
        pullAnimJobHolder[0] = null
        if (targetOpen) {
            pullOffsetYState.floatValue = 0f
        }
        // When dismissing via pull-down (`targetOpen == false`), keep `pullOffsetYState` anchored
        // at release offset so `centerY` folds it monotonically via `* effectiveCenterT` into a
        // single continuous C¹ trajectory instead of fighting a competing upward spring.
    }

    return remember(pullScope, view, pullDismissDistPx, pullDismissVelPx, pullRubberKneePx) {
        MorphSheetPullDismissController(
            offsetYProvider = { pullOffsetYState.floatValue },
            onPullDownDelta = { dy ->
                if (latestTargetOpen.value) {
                    pullAnimJobHolder[0]?.cancel()
                    pullAnimJobHolder[0] = null
                    val cur = pullOffsetYState.floatValue
                    val scaledDy = if (dy > 0f && cur > pullRubberKneePx) {
                        dy * 0.42f
                    } else {
                        dy
                    }
                    pullOffsetYState.floatValue = (cur + scaledDy)
                        .coerceIn(0f, pullRubberKneePx * 2.2f)
                }
            },
            onPullDownRelease = { velocityY ->
                val cur = pullOffsetYState.floatValue
                val shouldDismiss = latestTargetOpen.value && (
                    cur >= pullDismissDistPx ||
                        (cur >= pullDismissDistPx * 0.28f && velocityY >= pullDismissVelPx)
                    )
                if (shouldDismiss) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    latestOnDismiss.value()
                } else if (cur > 0.5f) {
                    pullAnimJobHolder[0]?.cancel()
                    pullAnimJobHolder[0] = pullScope.launch {
                        animate(
                            initialValue = cur,
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = 0.72f,
                                stiffness = 460f,
                                visibilityThreshold = 0.5f,
                            ),
                        ) { v, _ ->
                            pullOffsetYState.floatValue = v
                        }
                    }
                }
            },
        )
    }
}

/**
 * Zero-dip Porter-Duff overlap handoff synchronized with inertial impact recoil:
 * - While resting control ramps 0 -> 1 over collapseMetric [0.130 -> 0.075], morph glass holds 1.0f.
 * - Then morph glass dissolves smoothly 1 -> 0 over [0.080 -> 0.042], hitting exact 0.0f at 0.042f
 *   while the retracting sheet still carries inward velocity so slot [3] icon handoff and velocity-driven
 *   impact recoil fire cleanly on contact with zero post-stop pause or double-ghost flash.
 */
private fun computeCollapseFadeAlpha(
    targetOpen: Boolean,
    collapseMetric: Float,
    atomicDarkTopCapsuleSwap: Boolean = false,
): Float {
    if (targetOpen) return 1f
    if (atomicDarkTopCapsuleSwap) {
        return if (collapseMetric <= 0.035f) 0f else 1f
    }
    val dockTakeoverRaw = ((0.046f - collapseMetric) / 0.024f).coerceIn(0f, 1f)
    val dockTakeover = dockTakeoverRaw * dockTakeoverRaw * (3f - 2f * dockTakeoverRaw)
    return (1f - dockTakeover).coerceIn(0f, 1f)
}

/**
 * Closing slot [3] icon NEVER multiplies by [collapseFadeAlpha] while [collapseFadeAlpha] > 0.005f:
 * keeping 100% opaque icon ink stacked above dissolving slot [1] frosted glass prevents Porter-Duff
 * white-bleaching (100% black -> 82% grey -> 100% black flash), then snaps to 0f on the exact frame
 * slot [1] reaches 0% to reveal the pixel-aligned resting icon underneath.
 */
private fun computeAnchorIconAlpha(
    hasOriginGlyph: Boolean,
    isBookInfoOrigin: Boolean,
    targetOpen: Boolean,
    boundsT: Float,
    collapseFadeAlpha: Float,
): Float = when {
    !hasOriginGlyph -> 0f
    isBookInfoOrigin && targetOpen -> (1f - ((boundsT - 0.03f).coerceAtLeast(0f) / 0.15f)).coerceIn(0f, 1f)
    isBookInfoOrigin -> {
        if (collapseFadeAlpha <= 0.005f) {
            0f
        } else {
            val fadeInRaw = ((0.45f - boundsT) / 0.25f).coerceIn(0f, 1f)
            fadeInRaw * fadeInRaw * (3f - 2f * fadeInRaw)
        }
    }
    targetOpen -> (1f - ((boundsT - 0.05f).coerceAtLeast(0f) / 0.19f)).coerceIn(0f, 1f)
    else -> {
        if (collapseFadeAlpha <= 0.005f) {
            0f
        } else {
            val fadeInRaw = ((0.46f - boundsT) / 0.22f).coerceIn(0f, 1f)
            fadeInRaw * fadeInRaw * (3f - 2f * fadeInRaw)
        }
    }
}

@Composable
private fun rememberMorphSheetSpringValues(
    expandedState: MutableTransitionState<Boolean>,
    labelPrefix: String,
    openWidthDamping: Float,
    openWidthStiffness: Float,
    closeWidthDamping: Float,
    closeWidthStiffness: Float,
    openHeightDamping: Float,
    openHeightStiffness: Float,
    closeHeightDamping: Float,
    closeHeightStiffness: Float,
    openCenterDamping: Float,
    openCenterStiffness: Float,
    closeCenterDamping: Float,
    closeCenterStiffness: Float,
): ReaderSheetMorphValues {
    val transition = rememberTransition(expandedState, label = labelPrefix)
    val rawWidthTState = transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = openWidthDamping, stiffness = openWidthStiffness, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = closeWidthDamping, stiffness = closeWidthStiffness, visibilityThreshold = 0.001f)
            }
        },
        label = "${labelPrefix}WidthT",
    ) { expanded -> if (expanded) 1f else 0f }

    val rawHeightTState = transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = openHeightDamping, stiffness = openHeightStiffness, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = closeHeightDamping, stiffness = closeHeightStiffness, visibilityThreshold = 0.001f)
            }
        },
        label = "${labelPrefix}HeightT",
    ) { expanded -> if (expanded) 1f else 0f }

    val centerTState = transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = openCenterDamping, stiffness = openCenterStiffness, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = closeCenterDamping, stiffness = closeCenterStiffness, visibilityThreshold = 0.001f)
            }
        },
        label = "${labelPrefix}CenterT",
    ) { expanded -> if (expanded) 1f else 0f }

    val boundsTState = remember(rawWidthTState, rawHeightTState) {
        derivedStateOf {
            ((rawWidthTState.value.coerceIn(0f, 1f) + rawHeightTState.value.coerceIn(0f, 1f)) * 0.5f)
                .coerceIn(0f, 1f)
        }
    }
    val collapseMetricState = remember(boundsTState, centerTState) {
        derivedStateOf {
            maxOf(boundsTState.value, centerTState.value.coerceIn(0f, 1f))
        }
    }
    val isSettledClosedState = remember(expandedState, transition, collapseMetricState) {
        derivedStateOf {
            !expandedState.targetState &&
                !transition.targetState &&
                !transition.currentState &&
                !transition.isRunning &&
                collapseMetricState.value <= 0.004f
        }
    }
    return remember(
        rawWidthTState,
        rawHeightTState,
        centerTState,
        boundsTState,
        collapseMetricState,
        isSettledClosedState,
    ) {
        ReaderSheetMorphValues(
            rawWidthTState = rawWidthTState,
            rawHeightTState = rawHeightTState,
            centerTState = centerTState,
            boundsTState = boundsTState,
            collapseMetricState = collapseMetricState,
            isSettledClosedState = isSettledClosedState,
        )
    }
}

@Composable
internal fun rememberReaderSheetMorphValues(
    expandedState: MutableTransitionState<Boolean>,
    labelPrefix: String,
): ReaderSheetMorphValues = rememberMorphSheetSpringValues(
    expandedState = expandedState,
    labelPrefix = labelPrefix,
    openWidthDamping = 0.75f,
    openWidthStiffness = 360f,
    closeWidthDamping = 0.96f,
    closeWidthStiffness = 500f,
    openHeightDamping = 0.78f,
    openHeightStiffness = 275f,
    closeHeightDamping = 0.96f,
    closeHeightStiffness = 480f,
    openCenterDamping = 0.76f,
    openCenterStiffness = 620f,
    closeCenterDamping = 0.96f,
    closeCenterStiffness = 520f,
)

@Composable
internal fun rememberPageWheelMorphValues(
    expandedState: MutableTransitionState<Boolean>,
    labelPrefix: String,
): ReaderSheetMorphValues = rememberMorphSheetSpringValues(
    expandedState = expandedState,
    labelPrefix = labelPrefix,
    openWidthDamping = 0.74f,
    openWidthStiffness = 430f,
    closeWidthDamping = 0.94f,
    closeWidthStiffness = 460f,
    openHeightDamping = 0.78f,
    openHeightStiffness = 340f,
    closeHeightDamping = 0.94f,
    closeHeightStiffness = 450f,
    openCenterDamping = 0.76f,
    openCenterStiffness = 520f,
    closeCenterDamping = 0.94f,
    closeCenterStiffness = 540f,
)

/**
 * Isolated ultra-thin leaf hosting Vitro glass + 1dp-quantized RoundedCornerShape for slot [1]
 * so corner-radius updates never trigger recomposition of ReaderMorphingSheetHost, TopBar, DockBar, or panelContent.
 */
@Composable
private fun ReaderMorphGlassShell(
    morph: ReaderSheetMorphValues,
    startCornerDp: Dp,
    resolvedEndCornerDp: Dp,
    isTopCapsuleOrigin: Boolean,
    isSolidReaderSheet: Boolean,
    topCapsuleExtraWashAlpha: Float,
    postVitroVeilAlpha: Float,
    targetOpen: Boolean,
    sheetGeom: ReaderSheetPanelGeometry,
    style: ReadingStyle,
    isPaperDark: Boolean,
    readerBackdrop: GlassBackdrop,
    isolatedSheetBackdrop: GlassBackdrop,
    effectiveGlassPalette: AppPalette,
    sheetBaseTint: Color,
    dockOrbChromeTint: Color,
    readerHudLightTint: Color,
    sheetGhostAlphaProvider: () -> Float,
    sheetConsumeInteraction: MutableInteractionSource,
) {
    val isMorphingBounds by remember(morph) {
        derivedStateOf { morph.boundsT < 0.96f }
    }
    val isGhostedInvisible by remember(sheetGhostAlphaProvider) {
        derivedStateOf { sheetGhostAlphaProvider() <= 0.01f }
    }
    val liveOpacityOverride = LocalLiveReaderOverlayOpacityState.current?.floatValue?.takeIf { !it.isNaN() }
    val effectiveIsSolid = if (liveOpacityOverride != null) liveOpacityOverride >= 0.995f else isSolidReaderSheet
    val liveOpacityMix = if (liveOpacityOverride != null) {
        resolveReaderSheetOpacityMix(liveOpacityOverride, isPaperDark)
    } else {
        null
    }
    val effectiveSheetBaseTint = if (liveOpacityMix != null) {
        sheetBaseTint.copy(alpha = liveOpacityMix.vitroTintAlpha)
    } else {
        sheetBaseTint
    }
    val effectivePostVitroVeilAlpha = liveOpacityMix?.postVitroVeilAlpha ?: postVitroVeilAlpha
    val stableEndShape = remember(resolvedEndCornerDp) {
        RoundedCornerShape(resolvedEndCornerDp)
    }
    val cornerShapesPool = remember {
        Array(49) { dp -> RoundedCornerShape(dp.dp) }
    }

    Box(
        modifier = Modifier
            .graphicsLayer {
                val fadeAlpha = computeCollapseFadeAlpha(
                    targetOpen = targetOpen,
                    collapseMetric = morph.collapseMetric,
                    atomicDarkTopCapsuleSwap = isPaperDark && isTopCapsuleOrigin,
                )
                alpha = fadeAlpha * sheetGhostAlphaProvider().coerceIn(0f, 1f)
                val cornerDpInt = lerpDp(startCornerDp, resolvedEndCornerDp, morph.boundsT).value.roundToInt().coerceIn(0, 48)
                shape = cornerShapesPool[cornerDpInt]
                clip = true
            }
            .then(
                when {
                    isTopCapsuleOrigin -> {
                        Modifier
                            .drawBehind {
                                syncVitroBackdropCoordinates(
                                    from = readerBackdrop,
                                    to = isolatedSheetBackdrop,
                                )
                            }
                            .ios27GlassSurface(
                                shape = stableEndShape,
                                palette = effectiveGlassPalette,
                                style = style,
                                variant = READER_HUD_GLASS_VARIANT,
                                backdrop = isolatedSheetBackdrop,
                                tintOverride = readerHudLightTint,
                                showContrastBorder = false,
                                darkPaperOverride = isPaperDark,
                                isHidden = false,
                                disableAcrossBlur = isMorphingBounds,
                                showFingerHighlight = false,
                            )
                            .drawWithContent {
                                drawContent()
                                val curBoundsT = morph.boundsT
                                // On close, finish clearing extra sheet wash by boundsT=0.14 so the shrinking
                                // capsule is 100% pure Chrome glass matching FusedGlassCapsule before handoff.
                                val washStart = if (targetOpen) 0.05f else 0.14f
                                val washSpan = if (targetOpen) 0.30f else 0.28f
                                val washRaw = ((curBoundsT - washStart) / washSpan).coerceIn(0f, 1f)
                                val washSmooth = washRaw * washRaw * (3f - 2f * washRaw)
                                val overlayAlpha = topCapsuleExtraWashAlpha * washSmooth
                                if (overlayAlpha > 0.003f) {
                                    val r = sheetGeom.curCornerPx.coerceIn(0f, minOf(size.width, size.height) * 0.5f)
                                    drawRoundRect(
                                        color = sheetBaseTint.copy(alpha = overlayAlpha),
                                        cornerRadius = CornerRadius(r, r),
                                    )
                                }
                            }
                    }
                    else -> {
                        val skipVitroAtRestSolid = effectiveIsSolid && !isMorphingBounds
                        val skipVitroGlass = skipVitroAtRestSolid || isGhostedInvisible
                        Modifier
                            .drawBehind {
                                if (!skipVitroGlass) {
                                    syncVitroBackdropCoordinates(
                                        from = readerBackdrop,
                                        to = isolatedSheetBackdrop,
                                    )
                                }
                            }
                            .ios27GlassSurface(
                                shape = stableEndShape,
                                palette = effectiveGlassPalette,
                                style = style,
                                variant = Ios27GlassVariant.ReaderSheet,
                                backdrop = isolatedSheetBackdrop,
                                tintOverride = effectiveSheetBaseTint,
                                showContrastBorder = false,
                                darkPaperOverride = isPaperDark,
                                isHidden = skipVitroGlass,
                                disableAcrossBlur = isMorphingBounds,
                                showFingerHighlight = false,
                            )
                            .drawWithContent {
                                drawContent()
                                val r = sheetGeom.curCornerPx.coerceIn(0f, minOf(size.width, size.height) * 0.5f)
                                // Smoothly bridge Vitro's 0.85x tint alpha ceiling up to 1.00 so 90%->95%->100% is C¹-continuous
                                // with a single stable modifier chain (zero GlassNode detach/recreate across 95% <-> 100%).
                                val effectivePostVeil = if (effectiveIsSolid) 1f else effectivePostVitroVeilAlpha
                                if (effectivePostVeil > 0.003f) {
                                    val veilRamp = if (skipVitroAtRestSolid) {
                                        1f
                                    } else {
                                        ((morph.boundsT - 0.10f) / 0.28f).coerceIn(0f, 1f)
                                    }
                                    val smoothRamp = veilRamp * veilRamp * (3f - 2f * veilRamp)
                                    val veilA = (effectivePostVeil * smoothRamp).coerceIn(0f, 1f)
                                    if (veilA > 0.003f) {
                                        drawRoundRect(
                                            color = effectiveSheetBaseTint.copy(alpha = veilA),
                                            cornerRadius = CornerRadius(r, r),
                                        )
                                    }
                                }
                                if (!effectiveIsSolid) {
                                    val alphaDeficit = (dockOrbChromeTint.alpha - effectiveSheetBaseTint.alpha).coerceAtLeast(0f)
                                    if (alphaDeficit > 0.004f) {
                                        val dockBlend = (1f - (morph.boundsT / 0.35f)).coerceIn(0f, 1f)
                                        val overlayAlpha = (alphaDeficit * dockBlend * 0.45f).coerceIn(0f, 0.38f)
                                        if (overlayAlpha > 0.003f) {
                                            drawRoundRect(
                                                color = dockOrbChromeTint.copy(alpha = overlayAlpha),
                                                cornerRadius = CornerRadius(r, r),
                                            )
                                        }
                                    }
                                }
                            }
                    }
                },
            )
            .clickable(
                enabled = targetOpen,
                interactionSource = sheetConsumeInteraction,
                indication = null,
            ) {},
    )
}

internal class MorphSheetHostEnv(
    val safeTopDp: Dp,
    val rootCoordsHolder: Array<LayoutCoordinates?>,
    val dockBottomDp: Dp,
    val style: ReadingStyle,
    val isPaperDark: Boolean,
    val readerBackdrop: GlassBackdrop,
    val effectiveGlassPalette: AppPalette,
    val sheetBaseTint: Color,
    val dockOrbChromeTint: Color,
    val isWebComic: Boolean = false,
)

@Composable
internal fun MorphSheetZLayeredHost(
    zIndex: Float,
    env: MorphSheetHostEnv,
    morphOrigin: ReaderMorphOrigin,
    sheetWidthDp: Dp,
    sheetHeightDp: Dp,
    sheetBottomOffsetDp: Dp = Dp.Unspecified,
    sheetTopOffsetDp: Dp = Dp.Unspecified,
    endCornerDp: Dp = Dp.Unspecified,
    hasBookOverride: Boolean = false,
    targetOpen: Boolean,
    morph: ReaderSheetMorphValues,
    restingOriginBoundsInRoot: Rect?,
    tapOriginBoundsInRoot: Rect?,
    originIconColor: Color,
    originSubLabelColor: Color,
    originInactiveIconColor: Color = originIconColor,
    hasActiveSearchSession: Boolean = false,
    sheetGhostAlphaProvider: () -> Float = MorphSheetDefaultGhostAlphaProvider,
    externalDragOffsetYProvider: () -> Float = MorphSheetDefaultDragOffsetProvider,
    bookInfoPreviewBook: BookEntry? = null,
    bookInfoPreviewProgress: Float = 0f,
    isWebComic: Boolean = false,
    panelContent: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(zIndex),
    ) {
        ReaderMorphingSheetHost(
            morphOrigin = morphOrigin,
            sheetWidthDp = sheetWidthDp,
            sheetHeightDp = sheetHeightDp,
            sheetBottomOffsetDp = sheetBottomOffsetDp,
            sheetTopOffsetDp = sheetTopOffsetDp,
            endCornerDp = endCornerDp,
            safeTopDp = env.safeTopDp,
            hasBookOverride = hasBookOverride,
            targetOpen = targetOpen,
            morph = morph,
            restingOriginBoundsInRoot = restingOriginBoundsInRoot,
            tapOriginBoundsInRoot = tapOriginBoundsInRoot,
            rootCoordsHolder = env.rootCoordsHolder,
            dockBottomDp = env.dockBottomDp,
            style = env.style,
            isPaperDark = env.isPaperDark,
            readerBackdrop = env.readerBackdrop,
            effectiveGlassPalette = env.effectiveGlassPalette,
            sheetBaseTint = env.sheetBaseTint,
            dockOrbChromeTint = env.dockOrbChromeTint,
            originIconColor = originIconColor,
            originSubLabelColor = originSubLabelColor,
            originInactiveIconColor = originInactiveIconColor,
            hasActiveSearchSession = hasActiveSearchSession,
            sheetGhostAlphaProvider = sheetGhostAlphaProvider,
            externalDragOffsetYProvider = externalDragOffsetYProvider,
            bookInfoPreviewBook = bookInfoPreviewBook,
            bookInfoPreviewProgress = bookInfoPreviewProgress,
            isWebComic = env.isWebComic,
            panelContent = panelContent,
        )
    }
}

@Composable
internal fun ReaderMorphingSheetHost(
    morphOrigin: ReaderMorphOrigin,
    sheetWidthDp: Dp,
    sheetHeightDp: Dp,
    sheetBottomOffsetDp: Dp = Dp.Unspecified,
    sheetTopOffsetDp: Dp = Dp.Unspecified,
    endCornerDp: Dp = Dp.Unspecified,
    safeTopDp: Dp = 0.dp,
    hasBookOverride: Boolean = false,
    targetOpen: Boolean,
    morph: ReaderSheetMorphValues,
    restingOriginBoundsInRoot: Rect?,
    tapOriginBoundsInRoot: Rect?,
    rootCoordsHolder: Array<LayoutCoordinates?>,
    dockBottomDp: Dp,
    style: ReadingStyle,
    isPaperDark: Boolean,
    readerBackdrop: GlassBackdrop,
    effectiveGlassPalette: AppPalette,
    sheetBaseTint: Color,
    dockOrbChromeTint: Color,
    originIconColor: Color,
    originSubLabelColor: Color,
    originInactiveIconColor: Color = originIconColor,
    hasActiveSearchSession: Boolean = false,
    sheetGhostAlphaProvider: () -> Float = MorphSheetDefaultGhostAlphaProvider,
    externalDragOffsetYProvider: () -> Float = MorphSheetDefaultDragOffsetProvider,
    bookInfoPreviewBook: BookEntry? = null,
    bookInfoPreviewProgress: Float = 0f,
    isWebComic: Boolean = false,
    panelContent: @Composable () -> Unit,
) {
    val composeDensity = LocalDensity.current
    val powerSave = LocalPowerSaveMode.current
    val sheetGeom = remember { ReaderSheetPanelGeometry() }
    val contentClipPath = remember { Path() }
    remember { PrebakedOuterShadow.getBitmap() }
    val shadowMaxSpreadPx = remember(composeDensity) { with(composeDensity) { 26.dp.toPx() } }
    // Isolated Vitro backdrop shares readerBackdrop's GraphicsLayer with zero extra FBO cost while keeping
    // its own _panes list so mounting/unmounting morph sheets never pollutes resting top-bar/dock glass.
    val isolatedSheetBackdrop = rememberIsolatedVitroBackdrop(readerBackdrop) ?: readerBackdrop
    val readerHudLightTint = rememberReaderHudLightTint(isLight = !isPaperDark, blurLevel = style.glassBlurLevel)
    val isPageWheel = morphOrigin == ReaderMorphOrigin.PageWheel
    val isTopCapsuleOrigin = morphOrigin == ReaderMorphOrigin.Search ||
        morphOrigin == ReaderMorphOrigin.ImagesGallery ||
        morphOrigin == ReaderMorphOrigin.PageWheel
    val isBookInfoOrigin = morphOrigin == ReaderMorphOrigin.BookInfo
    val hasOriginGlyph = morphOrigin == ReaderMorphOrigin.Toc ||
        morphOrigin == ReaderMorphOrigin.Settings ||
        isTopCapsuleOrigin ||
        (isBookInfoOrigin && bookInfoPreviewBook != null)

    val rawOriginForShape = if (!targetOpen) {
        restingOriginBoundsInRoot ?: tapOriginBoundsInRoot
    } else {
        tapOriginBoundsInRoot ?: restingOriginBoundsInRoot
    }
    val startCornerDp = if (rawOriginForShape != null) {
        with(composeDensity) { (minOf(rawOriginForShape.width, rawOriginForShape.height) * 0.5f).toDp() }
            .coerceAtLeast(12.dp)
    } else if (isTopCapsuleOrigin) {
        FusedGlassCapsuleDefaults.Height * 0.5f
    } else {
        27.dp
    }
    val resolvedEndCornerDp = if (endCornerDp != Dp.Unspecified) {
        endCornerDp
    } else if (isPageWheel) {
        24.dp
    } else {
        28.dp
    }

    val isSolidReaderSheet = style.readerOverlayOpacity >= 0.995f
    val hostOpacityMix = remember(isPaperDark, style.readerOverlayOpacity) {
        resolveReaderSheetOpacityMix(style.readerOverlayOpacity, isPaperDark)
    }
    val topCapsuleExtraWashAlpha = remember(
        style.glassBlurLevel,
        isPaperDark,
        hostOpacityMix.targetOpacity,
        isSolidReaderSheet,
        readerHudLightTint,
    ) {
        if (isSolidReaderSheet) {
            1f
        } else {
            val baseAlpha = if (!isPaperDark) {
                readerHudLightTint.alpha
            } else {
                ios27ChromeTint(
                    baseTintAlpha = ios27BaseTintAlpha(
                        blur = style.glassBlurLevel.coerceIn(0f, 1f),
                        isDark = true,
                    ),
                    isDark = true,
                ).alpha
            }
            val baseEffective = baseAlpha * VITRO_TINT_ALPHA_MULTIPLIER
            ((hostOpacityMix.targetOpacity - baseEffective) / (1f - baseEffective).coerceAtLeast(0.05f))
                .coerceIn(0f, 1f)
        }
    }

    // 1-frame deferred panelContent mount: opening Frames 0..4 have contentAlpha == 0f (invisible),
    // so deferring heavy TOC/Aa/BookInfo composition by 1 vsync (~7ms) guarantees <2ms Frame-0 liftoff.
    var contentMounted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        contentMounted = true
    }

    val sheetConsumeInteraction = remember { MutableInteractionSource() }
    val sheetContentFreezeLayer = rememberGraphicsLayer()
    val sheetContentFreezeState = remember {
        object {
            var recorded = false
            var size = IntSize.Zero
            var targetOpen = false
        }
    }

    Layout(
        content = {
            // [0] Pre-baked hollow 9-patch GPU outer drop shadow matched to exact live rounded corner radius
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        if (powerSave) return@drawBehind
                        val curBoundsT = morph.boundsT
                        val curCollapseFade = computeCollapseFadeAlpha(
                            targetOpen = targetOpen,
                            collapseMetric = morph.collapseMetric,
                            atomicDarkTopCapsuleSwap = isPaperDark && isTopCapsuleOrigin,
                        )
                        val shadowAlpha = (if (isPaperDark) 0.28f else 0.12f) *
                            curBoundsT *
                            curCollapseFade *
                            sheetGhostAlphaProvider().coerceIn(0f, 1f)
                        if (shadowAlpha > 0.002f && sheetGeom.curW > 2f && sheetGeom.curH > 2f) {
                            PrebakedOuterShadow.draw(
                                scope = this,
                                left = sheetGeom.curLeft,
                                top = sheetGeom.curTop,
                                width = sheetGeom.curW,
                                height = sheetGeom.curH,
                                spreadPx = shadowMaxSpreadPx * curBoundsT,
                                tint = Color.Black,
                                alpha = shadowAlpha,
                                cornerRadiusPx = sheetGeom.curCornerPx,
                            )
                        }
                    },
            )

            // [1] Isolated Vitro glass shell leaf (1dp quantized RoundedCornerShape, zero host/content recomposition)
            ReaderMorphGlassShell(
                morph = morph,
                startCornerDp = startCornerDp,
                resolvedEndCornerDp = resolvedEndCornerDp,
                isTopCapsuleOrigin = isTopCapsuleOrigin,
                isSolidReaderSheet = isSolidReaderSheet,
                topCapsuleExtraWashAlpha = topCapsuleExtraWashAlpha,
                postVitroVeilAlpha = hostOpacityMix.postVitroVeilAlpha,
                targetOpen = targetOpen,
                sheetGeom = sheetGeom,
                style = style,
                isPaperDark = isPaperDark,
                readerBackdrop = readerBackdrop,
                isolatedSheetBackdrop = isolatedSheetBackdrop,
                effectiveGlassPalette = effectiveGlassPalette,
                sheetBaseTint = sheetBaseTint,
                dockOrbChromeTint = dockOrbChromeTint,
                readerHudLightTint = readerHudLightTint,
                sheetGhostAlphaProvider = sheetGhostAlphaProvider,
                sheetConsumeInteraction = sheetConsumeInteraction,
            )

            // [2] Sheet content: PageWheel overflows cleanly horizontally along capsule edge without shrinking,
            // while tall panels scale fit inside morphing glass bubble.
            // 变形中（boundsT < 0.985f）将面板内容录制为单张离屏贴图一次复用，消除 40 帧分数缩放下的文本/开关重绘与双层裁切！
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val curBoundsT = morph.boundsT
                        val curContentAlpha = if (isPageWheel) {
                            if (targetOpen) {
                                ((curBoundsT - 0.16f) / 0.28f).coerceIn(0f, 1f)
                            } else {
                                ((curBoundsT - 0.44f) / 0.36f).coerceIn(0f, 1f)
                            }
                        } else if (targetOpen) {
                            ((curBoundsT - 0.08f) / 0.30f).coerceIn(0f, 1f)
                        } else {
                            ((curBoundsT - 0.50f) / 0.36f).coerceIn(0f, 1f)
                        }
                        val contentScale = if (isPageWheel) {
                            0.95f + 0.05f * curBoundsT
                        } else {
                            val targetW = sheetGeom.endW.coerceAtLeast(1f)
                            val targetH = sheetGeom.endH.coerceAtLeast(1f)
                            minOf(sheetGeom.curW / targetW, sheetGeom.curH / targetH).coerceIn(0.16f, 1.0f)
                        }
                        val useFreezeNow = !isPageWheel && contentMounted && curBoundsT in 0.01f..0.985f && curContentAlpha > 0.004f
                        alpha = if (useFreezeNow) 1f else curContentAlpha
                        scaleX = contentScale
                        scaleY = contentScale
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        shape = RoundedCornerShape(resolvedEndCornerDp)
                        clip = !isPageWheel
                    }
                    .drawWithContent {
                        val curBoundsT = morph.boundsT
                        val curContentAlpha = if (isPageWheel) {
                            if (targetOpen) {
                                ((curBoundsT - 0.16f) / 0.28f).coerceIn(0f, 1f)
                            } else {
                                ((curBoundsT - 0.44f) / 0.36f).coerceIn(0f, 1f)
                            }
                        } else if (targetOpen) {
                            ((curBoundsT - 0.08f) / 0.30f).coerceIn(0f, 1f)
                        } else {
                            ((curBoundsT - 0.50f) / 0.36f).coerceIn(0f, 1f)
                        }
                        if (curContentAlpha <= 0.004f) {
                            if (sheetContentFreezeState.recorded) {
                                sheetContentFreezeState.recorded = false
                                sheetContentFreezeLayer.alpha = 1f
                                sheetContentFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                            }
                            return@drawWithContent
                        }
                        if (isPageWheel) {
                            val insetPx = 1.dp.toPx()
                            val effW = (sheetGeom.curW - insetPx * 2f).coerceAtLeast(1f)
                            val effH = (sheetGeom.curH - insetPx * 2f).coerceAtLeast(1f)
                            val effCorner = (sheetGeom.curCornerPx - insetPx).coerceAtLeast(0f)
                            val left = (size.width - effW) * 0.5f
                            val top = (size.height - effH) * 0.5f
                            contentClipPath.rewind()
                            contentClipPath.addRoundRect(
                                RoundRect(
                                    left = left,
                                    top = top,
                                    right = left + effW,
                                    bottom = top + effH,
                                    cornerRadius = CornerRadius(effCorner, effCorner),
                                ),
                            )
                            clipPath(contentClipPath) {
                                this@drawWithContent.drawContent()
                            }
                            return@drawWithContent
                        }
                        val useFreezeNow = contentMounted && curBoundsT in 0.01f..0.985f
                        if (useFreezeNow) {
                            val wPx = size.width.roundToInt()
                            val hPx = size.height.roundToInt()
                            if (wPx > 0 && hPx > 0) {
                                val sizeInt = IntSize(wPx, hPx)
                                val canReuse = sheetContentFreezeState.recorded &&
                                    sheetContentFreezeState.size == sizeInt &&
                                    sheetContentFreezeState.targetOpen == targetOpen
                                if (!canReuse) {
                                    sheetContentFreezeLayer.alpha = 1f
                                    sheetContentFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                    sheetContentFreezeLayer.record(size = sizeInt) {
                                        this@drawWithContent.drawContent()
                                    }
                                    sheetContentFreezeState.recorded = true
                                    sheetContentFreezeState.size = sizeInt
                                    sheetContentFreezeState.targetOpen = targetOpen
                                }
                                sheetContentFreezeLayer.alpha = curContentAlpha
                                drawLayer(sheetContentFreezeLayer)
                                return@drawWithContent
                            }
                        }
                        if (sheetContentFreezeState.recorded) {
                            sheetContentFreezeState.recorded = false
                            sheetContentFreezeLayer.alpha = 1f
                            sheetContentFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                        }
                        this@drawWithContent.drawContent()
                    },
            ) {
                if (contentMounted) {
                    CompositionLocalProvider(
                        LocalVitroBackdrop provides null,
                        LocalKyantBackdrop provides null,
                    ) {
                        panelContent()
                    }
                }
            }

            // [3] Origin glyph transitioning seamlessly out of / back into the orb, Aa pill, Book capsule, or 3-icon top fused capsule
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.graphicsLayer {
                    val curBoundsT = morph.boundsT
                    val curCollapseFade = computeCollapseFadeAlpha(
                        targetOpen = targetOpen,
                        collapseMetric = morph.collapseMetric,
                        atomicDarkTopCapsuleSwap = isPaperDark && isTopCapsuleOrigin,
                    )
                    val curAnchorAlpha = computeAnchorIconAlpha(
                        hasOriginGlyph = hasOriginGlyph,
                        isBookInfoOrigin = isBookInfoOrigin,
                        targetOpen = targetOpen,
                        boundsT = curBoundsT,
                        collapseFadeAlpha = curCollapseFade,
                    )
                    alpha = curAnchorAlpha
                    val glyphScale = if (isTopCapsuleOrigin || isBookInfoOrigin) {
                        1f
                    } else if (targetOpen) {
                        1f + 0.12f * (1f - curAnchorAlpha)
                    } else {
                        0.92f + 0.08f * curAnchorAlpha
                    }
                    scaleX = glyphScale
                    scaleY = glyphScale
                },
            ) {
                when (morphOrigin) {
                    ReaderMorphOrigin.Settings -> {
                        Text(
                            text = "Aa",
                            color = originIconColor,
                            fontSize = 17.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.5).sp,
                            maxLines = 1,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                    }
                    ReaderMorphOrigin.Toc -> {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                            contentDescription = null,
                            tint = originIconColor,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    ReaderMorphOrigin.Search,
                    ReaderMorphOrigin.ImagesGallery,
                    ReaderMorphOrigin.PageWheel,
                    -> {
                        // Exact 1:1 geometry parity with resting FusedGlassCapsule (132x44dp, 4dp horiz pad, 40x38dp cells, 2dp gap)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(
                                width = FusedGlassCapsuleDefaults.capsuleWidth(3),
                                height = FusedGlassCapsuleDefaults.Height,
                            ),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(
                                    FusedGlassCapsuleDefaults.ItemSpacing,
                                    Alignment.End,
                                ),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = FusedGlassCapsuleDefaults.HorizontalPadding),
                            ) {
                                // On collapse (!targetOpen), match resting ink so Gallery/PageWheel never flash accent->black
                                val searchTint = if ((targetOpen && morphOrigin == ReaderMorphOrigin.Search) || hasActiveSearchSession) {
                                    originIconColor
                                } else {
                                    originInactiveIconColor
                                }
                                val galleryTint = if (targetOpen && morphOrigin == ReaderMorphOrigin.ImagesGallery) {
                                    originIconColor
                                } else {
                                    originInactiveIconColor
                                }
                                val pageWheelTint = if (targetOpen && morphOrigin == ReaderMorphOrigin.PageWheel) {
                                    originIconColor
                                } else {
                                    originInactiveIconColor
                                }
                                listOf(
                                    Icons.Rounded.Search to searchTint,
                                    (if (isWebComic) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.Collections) to galleryTint,
                                    Icons.Rounded.AutoAwesomeMotion to pageWheelTint,
                                ).forEach { (icon, tint) ->
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(
                                            width = FusedGlassCapsuleDefaults.CellWidth,
                                            height = FusedGlassCapsuleDefaults.CellHeight,
                                        ),
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier.size(FusedGlassCapsuleDefaults.IconSize),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    ReaderMorphOrigin.BookInfo -> {
                        bookInfoPreviewBook?.let { previewBook ->
                            val previewTitle = remember(previewBook.id, previewBook.title) {
                                cleanBookTitle(previewBook.title)
                            }
                            val previewPercent = (bookInfoPreviewProgress.coerceIn(0f, 1f) * 100f)
                                .roundToInt()
                                .coerceIn(0, 100)
                            val previewIsLight = !isPaperDark
                            val previewInk = if (previewIsLight) Color(0xFF1E1D23) else Color(0xFFF2F4FA)
                            ReaderBookCapsuleInterior(
                                book = previewBook,
                                bookTitle = previewTitle,
                                percent = previewPercent,
                                progress = bookInfoPreviewProgress.coerceIn(0f, 1f),
                                pillShape = RoundedCornerShape(27.dp),
                                palette = effectiveGlassPalette,
                                activeTint = originIconColor,
                                chapterTitleInk = previewInk,
                                isLight = previewIsLight,
                                isRtlProgress = style.verticalWriting || (LocalReaderMangaMode.current && style.mangaRtlEnabled),
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    ReaderMorphOrigin.TtsSettings -> Unit
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val layoutW = constraints.maxWidth.coerceAtLeast(1)
        val layoutH = constraints.maxHeight.coerceAtLeast(1)
        val rootTopLeft = rootCoordsHolder[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero

        val endW = with(composeDensity) { sheetWidthDp.toPx() }.coerceAtMost(layoutW - 12f).coerceAtLeast(1f)
        val endH = with(composeDensity) { sheetHeightDp.toPx() }.coerceAtMost(layoutH - 32f).coerceAtLeast(1f)
        val endLeft = (layoutW - endW) * 0.5f
        val endTop = if (sheetTopOffsetDp != Dp.Unspecified) {
            with(composeDensity) { sheetTopOffsetDp.toPx() }
                .coerceIn(12f, (layoutH - endH - 12f).coerceAtLeast(12f))
        } else {
            val resolvedBottomOffsetDp = if (sheetBottomOffsetDp != Dp.Unspecified) {
                sheetBottomOffsetDp
            } else {
                dockBottomDp + 124.dp
            }
            val endBottom = (layoutH - with(composeDensity) { resolvedBottomOffsetDp.toPx() })
                .coerceAtLeast(endH + 16f)
            (endBottom - endH).coerceAtLeast(12f)
        }
        val endCenterX = endLeft + endW * 0.5f
        val endCenterY = endTop + endH * 0.5f

        val rawOrigin = if (!targetOpen) {
            restingOriginBoundsInRoot ?: tapOriginBoundsInRoot
        } else {
            tapOriginBoundsInRoot ?: restingOriginBoundsInRoot
        }
        val fallbackStartW = with(composeDensity) {
            (if (isTopCapsuleOrigin) FusedGlassCapsuleDefaults.capsuleWidth(3) else 54.dp).toPx()
        }
        val fallbackStartH = with(composeDensity) {
            (if (isTopCapsuleOrigin) FusedGlassCapsuleDefaults.Height else 54.dp).toPx()
        }
        val startW = rawOrigin?.width?.coerceAtLeast(24f) ?: fallbackStartW
        val startH = rawOrigin?.height?.coerceAtLeast(24f) ?: fallbackStartH
        val startCenterX = when {
            rawOrigin != null -> rawOrigin.center.x - rootTopLeft.x
            morphOrigin == ReaderMorphOrigin.Settings -> endLeft + endW - fallbackStartW * 0.5f
            morphOrigin == ReaderMorphOrigin.BookInfo || morphOrigin == ReaderMorphOrigin.TtsSettings -> endLeft + endW * 0.5f
            isTopCapsuleOrigin -> (layoutW - with(composeDensity) { 134.dp.toPx() }).coerceAtLeast(fallbackStartW * 0.5f)
            else -> endLeft + fallbackStartW * 0.5f
        }
        val startCenterY = when {
            rawOrigin != null -> rawOrigin.center.y - rootTopLeft.y
            isTopCapsuleOrigin -> with(composeDensity) { (safeTopDp + 26.dp).toPx() }
            else -> layoutH - with(composeDensity) { (dockBottomDp + 86.dp).toPx() }
        }

        // Converge ALL THREE closing spring tails (width, height, center) symmetrically onto exact
        // 0.0px resting capsule dimensions BEFORE handoff dissolves at 0.046f -> 0.022f so tall
        // sheets (e.g. BookInfo 680dp -> 44dp) never accelerate/cliff-drop in the final segment.
        val effectiveCenterT = if (!targetOpen) {
            ((morph.centerT - 0.032f) / 0.968f).coerceIn(0f, 1f)
        } else {
            morph.centerT
        }
        val effectiveWidthT = if (!targetOpen) {
            ((morph.rawWidthT - 0.032f) / 0.968f).coerceIn(0f, 1f)
        } else {
            morph.rawWidthT
        }
        val effectiveHeightT = if (!targetOpen) {
            ((morph.rawHeightT - 0.032f) / 0.968f).coerceIn(0f, 1f)
        } else {
            morph.rawHeightT
        }
        val curBoundsT = morph.boundsT
        val dragY = externalDragOffsetYProvider().coerceAtLeast(0f)
        val effectiveDragY = if (targetOpen) dragY else dragY * effectiveCenterT
        val dragFrac = if (effectiveDragY > 0.5f) {
            (effectiveDragY / with(composeDensity) { 320.dp.toPx() }).coerceIn(0f, 1f)
        } else {
            0f
        }
        val dragScale = 1f - dragFrac * 0.055f
        val curW = ((startW + (endW - startW) * effectiveWidthT) * dragScale).coerceAtLeast(16f)
        val curH = ((startH + (endH - startH) * effectiveHeightT) * dragScale).coerceAtLeast(16f)
        val centerX = startCenterX + (endCenterX - startCenterX) * effectiveCenterT
        val centerY = startCenterY + (endCenterY - startCenterY) * effectiveCenterT + effectiveDragY * 0.85f

        val startCornerPx = minOf(startW, startH) * 0.5f
        val endCornerPx = with(composeDensity) { resolvedEndCornerDp.toPx() }
        val curCornerPx = startCornerPx + (endCornerPx - startCornerPx) * curBoundsT

        val glassLeft = centerX - curW * 0.5f
        val glassTop = centerY - curH * 0.5f

        sheetGeom.startW = startW
        sheetGeom.startH = startH
        sheetGeom.endW = endW
        sheetGeom.endH = endH
        sheetGeom.curLeft = glassLeft
        sheetGeom.curTop = glassTop
        sheetGeom.curW = curW
        sheetGeom.curH = curH
        sheetGeom.curCornerPx = curCornerPx

        val shadowPlaceable = measurables[0].measure(
            Constraints.fixed(layoutW, layoutH),
        )
        val glassPlaceable = measurables[1].measure(
            Constraints.fixed(curW.roundToInt().coerceAtLeast(1), curH.roundToInt().coerceAtLeast(1)),
        )
        val contentPlaceable = measurables[2].measure(
            Constraints.fixed(endW.roundToInt().coerceAtLeast(1), endH.roundToInt().coerceAtLeast(1)),
        )
        val iconPlaceable = measurables.getOrNull(3)?.measure(
            Constraints.fixed(startW.roundToInt().coerceAtLeast(1), startH.roundToInt().coerceAtLeast(1)),
        )

        layout(layoutW, layoutH) {
            shadowPlaceable.placeRelative(0, 0)

            val glassX = glassLeft.roundToInt()
            val glassY = glassTop.roundToInt()
            glassPlaceable.placeRelative(glassX, glassY)

            val contentX = (centerX - endW * 0.5f).roundToInt()
            val contentY = (centerY - endH * 0.5f).roundToInt()
            contentPlaceable.placeRelative(contentX, contentY)

            iconPlaceable?.let {
                val iconX = (centerX - startW * 0.5f).roundToInt()
                val iconY = (centerY - startH * 0.5f).roundToInt()
                it.placeRelative(iconX, iconY)
            }
        }
    }
}
