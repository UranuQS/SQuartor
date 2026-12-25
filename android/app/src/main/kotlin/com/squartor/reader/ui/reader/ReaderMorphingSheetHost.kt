package com.squartor.reader.ui.reader

import com.squartor.reader.ui.icons.SquartorIcons
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.animate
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.invalidateSemantics
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.hideFromAccessibility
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
import com.squartor.reader.model.formatReadingProgressPercent
import com.squartor.reader.ui.glass.FusedGlassCapsuleDefaults
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassPopupDriver
import com.squartor.reader.ui.glass.LiquidGlassPopupOpening
import com.squartor.reader.ui.glass.LiquidPopupFrameSnapshot
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.PopoverBlurEffectCache
import com.squartor.reader.ui.glass.SinglePassAgslPopoverGlassLayer
import com.squartor.reader.ui.glass.findPreBlurredBackdrop
import com.squartor.reader.ui.glass.ios27BaseTintAlpha
import com.squartor.reader.ui.glass.ios27ChromeTint
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.rememberLiquidGlassPopupDriver
import com.squartor.reader.ui.glass.resolveGlassOrbAnchorTint
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal const val VITRO_TINT_ALPHA_MULTIPLIER = 0.85f

/**
 * Strictly monotonic C¹-continuous effective opacity curve for Reader overlays across `0%..100%`
 * (eliminating the abrupt 95% -> 100% cliff previously caused by Vitro's 0.85x tint alpha cap).
 */
internal fun resolveReaderSheetGlassBaseColor(opacity: Float, isDark: Boolean): Color {
    val op = opacity.coerceIn(0f, 1f)
    return if (isDark) {
        lerpColor(Color(0xFF13141B), Color(0xFF16171E), ((op - 0.5f) / 0.5f).coerceIn(0f, 1f))
    } else {
        // Cool-silver translucent Liquid Glass (#E3E5ED) over bright paper, converging seamlessly to
        // Apple's systemGroupedBackground (#F2F2F7) at 100% solid so borderless #FFFFFF cards pop at every opacity.
        lerpColor(Color(0xFFE3E5ED), Color(0xFFF2F2F7), ((op - 0.5f) / 0.5f).coerceIn(0f, 1f))
    }
}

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
    val driver: LiquidGlassPopupDriver,
    val anchorRectRef: Array<Rect?>,
    val targetRectRef: Array<Rect?>,
    val panelCornerPxRef: FloatArray,
) {
    val rawWidthT: Float get() = boundsT
    val rawHeightT: Float get() = boundsT
    val centerT: Float get() = boundsT
    val boundsT: Float
        get() {
            @Suppress("UNUSED_EXPRESSION")
            driver.frameTickState.intValue
            return driver.openProgress
        }
    val collapseMetric: Float
        get() {
            @Suppress("UNUSED_EXPRESSION")
            driver.frameTickState.intValue
            return driver.collapseMetric
        }
    val isSettledClosed: Boolean get() = driver.isSettledClosed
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

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun rememberMorphSheetHandle(
    targetOpen: Boolean,
    labelPrefix: String,
    usePageWheelSpring: Boolean = false,
): MorphSheetHandle {
    val density = LocalDensity.current
    val anchorRectRef = remember { arrayOfNulls<Rect>(1) }
    val targetRectRef = remember { arrayOfNulls<Rect>(1) }
    val panelCornerPxRef = remember(density) { floatArrayOf(with(density) { 28.dp.toPx() }) }
    val driver = rememberLiquidGlassPopupDriver(
        visible = targetOpen,
        opening = LiquidGlassPopupOpening.Grow,
        animateOnEnter = true,
        instant = false,
        itemCount = 1,
        anchorRectProvider = { anchorRectRef[0] },
        targetRectProvider = { targetRectRef[0] },
        densityVal = density.density,
        panelRadiusPx = panelCornerPxRef[0],
        largeSheetMode = !usePageWheelSpring,
        useNativeGlasmioOptics = true,
    )
    val morph = remember(driver) {
        ReaderSheetMorphValues(
            driver = driver,
            anchorRectRef = anchorRectRef,
            targetRectRef = targetRectRef,
            panelCornerPxRef = panelCornerPxRef,
        )
    }
    var sheetVisible by remember { mutableStateOf(targetOpen) }
    if (targetOpen && !sheetVisible) {
        sheetVisible = true
    }
    LaunchedEffect(targetOpen, driver.isSettledClosed) {
        if (!targetOpen && driver.isSettledClosed) {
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
                morph.driver.opening == LiquidGlassPopupOpening.DetachedPop -> 1f
                latestTargetOpen.value -> 0f
                !latestSheetVisible.value || morph.isSettledClosed -> 1f
                else -> 0f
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
                val raw = ((0.55f - morph.boundsT) / (0.55f - 0.05f)).coerceIn(0f, 1f)
                raw * raw * (3f - 2f * raw)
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

private fun computeSheetSurfaceAlpha(
    morph: ReaderSheetMorphValues,
    targetOpen: Boolean,
    isSettledClosed: Boolean,
): Float = when {
    !targetOpen && isSettledClosed -> 0f
    morph.driver.opening == LiquidGlassPopupOpening.DetachedPop -> {
        @Suppress("UNUSED_EXPRESSION")
        morph.driver.frameTickState.intValue
        morph.driver.detachedSurfaceAlpha
    }
    else -> 1f
}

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
    isSheetVisible: Boolean = true,
    sheetGeom: ReaderSheetPanelGeometry,
    style: ReadingStyle,
    isPaperDark: Boolean,
    readerBackdrop: GlassSceneBackdrop,
    isolatedSheetBackdrop: GlassSceneBackdrop,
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
                if (!isSheetVisible) {
                    alpha = 0f
                    clip = false
                    return@graphicsLayer
                }
                val fadeAlpha = computeSheetSurfaceAlpha(
                    morph = morph,
                    targetOpen = targetOpen,
                    isSettledClosed = morph.isSettledClosed,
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
                                if (isSheetVisible) {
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
                                variant = READER_HUD_GLASS_VARIANT,
                                backdrop = isolatedSheetBackdrop,
                                tintOverride = readerHudLightTint,
                                showContrastBorder = false,
                                darkPaperOverride = isPaperDark,
                                isHidden = !isSheetVisible,
                                disableAcrossBlur = isMorphingBounds,
                                showFingerHighlight = false,
                            )
                            .drawWithContent {
                                if (!isSheetVisible) return@drawWithContent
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
                        val skipVitroGlass = !isSheetVisible || skipVitroAtRestSolid || isGhostedInvisible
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
                                if (!isSheetVisible) return@drawWithContent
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
                enabled = isSheetVisible && targetOpen,
                interactionSource = sheetConsumeInteraction,
                indication = null,
            ) {},
    )
}

@Stable
internal class MorphSheetHostEnv(
    val safeTopDp: Dp,
    val rootCoordsHolder: Array<LayoutCoordinates?>,
    val dockBottomDp: Dp,
    val style: ReadingStyle,
    val isPaperDark: Boolean,
    val readerBackdrop: GlassSceneBackdrop,
    val effectiveGlassPalette: AppPalette,
    val sheetBaseTint: Color,
    val dockOrbChromeTint: Color,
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
    isSheetVisible: Boolean = true,
    morph: ReaderSheetMorphValues,
    restingOriginBoundsInRoot: Rect?,
    tapOriginBoundsInRoot: Rect?,
    originIconColor: Color,
    originSubLabelColor: Color,
    originInactiveIconColor: Color = originIconColor,
    hasActiveSearchSession: Boolean = false,
    showTopSearchAction: Boolean = true,
    showTopGalleryAction: Boolean = true,
    sheetGhostAlphaProvider: () -> Float = MorphSheetDefaultGhostAlphaProvider,
    externalDragOffsetYProvider: () -> Float = MorphSheetDefaultDragOffsetProvider,
    bookInfoPreviewBook: BookEntry? = null,
    bookInfoPreviewProgress: Float = 0f,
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
            isSheetVisible = isSheetVisible,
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
            showTopSearchAction = showTopSearchAction,
            showTopGalleryAction = showTopGalleryAction,
            sheetGhostAlphaProvider = sheetGhostAlphaProvider,
            externalDragOffsetYProvider = externalDragOffsetYProvider,
            bookInfoPreviewBook = bookInfoPreviewBook,
            bookInfoPreviewProgress = bookInfoPreviewProgress,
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
    isSheetVisible: Boolean = true,
    morph: ReaderSheetMorphValues,
    restingOriginBoundsInRoot: Rect?,
    tapOriginBoundsInRoot: Rect?,
    rootCoordsHolder: Array<LayoutCoordinates?>,
    dockBottomDp: Dp,
    style: ReadingStyle,
    isPaperDark: Boolean,
    readerBackdrop: GlassSceneBackdrop,
    effectiveGlassPalette: AppPalette,
    sheetBaseTint: Color,
    dockOrbChromeTint: Color,
    originIconColor: Color,
    originSubLabelColor: Color,
    originInactiveIconColor: Color = originIconColor,
    hasActiveSearchSession: Boolean = false,
    showTopSearchAction: Boolean = true,
    showTopGalleryAction: Boolean = true,
    sheetGhostAlphaProvider: () -> Float = MorphSheetDefaultGhostAlphaProvider,
    externalDragOffsetYProvider: () -> Float = MorphSheetDefaultDragOffsetProvider,
    bookInfoPreviewBook: BookEntry? = null,
    bookInfoPreviewProgress: Float = 0f,
    panelContent: @Composable () -> Unit,
) {
    val composeDensity = LocalDensity.current
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val agslHolder = remember(readerBackdrop, preBlurredBackdrops) {
        findPreBlurredBackdrop(readerBackdrop, preBlurredBackdrops)
    }
    val useSinglePassAgsl = agslHolder != null
    val sheetGeom = remember { ReaderSheetPanelGeometry() }
    val contentClipPath = remember { Path() }
    val contentBlurCache = remember { PopoverBlurEffectCache() }
    val halfContentBlurCache = remember { PopoverBlurEffectCache() }
    val originBlurCache = remember { PopoverBlurEffectCache() }
    val originUnionClipPath = remember { Path() }
    remember { PrebakedOuterShadow.getBitmap() }
    val shadowMaxSpreadPx = remember(composeDensity) { with(composeDensity) { 26.dp.toPx() } }
    // Isolated Vitro backdrop shares readerBackdrop's GraphicsLayer with zero extra FBO cost while keeping
    // its own _panes list so mounting/unmounting fallback morph sheets never pollutes resting top-bar/dock glass.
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
    val startCornerPx = with(composeDensity) { startCornerDp.toPx() }
    val endCornerPx = with(composeDensity) { resolvedEndCornerDp.toPx() }
    morph.panelCornerPxRef[0] = endCornerPx

    val isSolidReaderSheet = style.readerOverlayOpacity >= 0.995f
    val liveOpacityState = LocalLiveReaderOverlayOpacityState.current
    val hostOpacityMix = remember(isPaperDark, style.readerOverlayOpacity) {
        resolveReaderSheetOpacityMix(style.readerOverlayOpacity, isPaperDark)
    }
    val agslPanelTint = run {
        val liveOp = liveOpacityState?.floatValue?.takeIf { !it.isNaN() }
        val op = liveOp ?: style.readerOverlayOpacity
        val targetAlpha = if (op >= 0.995f) 1f else computeReaderOverlayTargetOpacity(op, isPaperDark)
        val baseColor = if (liveOp != null) {
            resolveReaderSheetGlassBaseColor(op, isPaperDark)
        } else {
            sheetBaseTint
        }
        baseColor.copy(alpha = targetAlpha)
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

    fun evaluateSheetSnapshot(): LiquidPopupFrameSnapshot? {
        val a = morph.anchorRectRef[0] ?: return null
        val t = morph.targetRectRef[0] ?: return null
        return morph.driver.evaluateSnapshot(
            anchorRect = a,
            targetRect = t,
            anchorCornerPx = startCornerPx,
            panelRadiusPx = endCornerPx,
            density = composeDensity.density,
            sourceHasGlassBackground = true,
        )
    }

    fun resolveEffectiveDragY(): Float {
        val rawDrag = externalDragOffsetYProvider().coerceAtLeast(0f)
        return if (targetOpen) rawDrag else rawDrag * morph.boundsT
    }

    val sheetConsumeInteraction = remember { MutableInteractionSource() }
    val sheetContentFreezeLayer = rememberGraphicsLayer()
    val sheetContentHalfLayer = rememberGraphicsLayer()
    val sheetContentHalfBlurLayer = rememberGraphicsLayer()
    val sheetContentFreezeState = remember {
        object {
            var recorded = false
            var size = IntSize.Zero
            var targetOpen = false
            var freezeGeneration = 0
            var halfGeneration = -1
            var halfSize = IntSize.Zero
            var halfBlurRecordedGen = -1
        }
    }
    SideEffect {
        // Mark freeze snapshot dirty on close so any mid-close reopen or warm-retained reopen
        // captures fresh live sheet state on Frame 0 instead of reusing a stale frame.
        if (!targetOpen) {
            sheetContentFreezeState.targetOpen = false
        }
    }
    LaunchedEffect(isSheetVisible) {
        if (!isSheetVisible) {
            sheetContentFreezeState.recorded = false
            sheetContentFreezeState.targetOpen = false
            sheetContentFreezeState.size = IntSize.Zero
            sheetContentFreezeState.halfGeneration = -1
            sheetContentFreezeState.halfSize = IntSize.Zero
            sheetContentFreezeState.halfBlurRecordedGen = -1
            sheetContentFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
            sheetContentHalfLayer.compositingStrategy = LayerCompositingStrategy.Auto
            sheetContentHalfBlurLayer.renderEffect = null
        }
    }
    DisposableEffect(sheetContentFreezeLayer, sheetContentHalfLayer, sheetContentHalfBlurLayer) {
        onDispose {
            sheetContentFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
            sheetContentHalfLayer.compositingStrategy = LayerCompositingStrategy.Auto
            sheetContentHalfBlurLayer.renderEffect = null
        }
    }

    Layout(
        content = {
            // [0] Pre-baked outer shadow strictly for legacy fallback path (Single-Pass AGSL renders shadow inline!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        if (!isSheetVisible || useSinglePassAgsl) return@drawBehind
                        val curBoundsT = morph.boundsT
                        val curSurfaceA = computeSheetSurfaceAlpha(
                            morph = morph,
                            targetOpen = targetOpen,
                            isSettledClosed = morph.isSettledClosed,
                        )
                        val shadowAlpha = (if (isPaperDark) 0.28f else 0.12f) *
                            curBoundsT *
                            curSurfaceA *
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

            // [1] Unified Single-Pass AGSL Dual-Lobe Glasmio Glass (API 33+) or legacy Vitro fallback shell
            if (agslHolder != null) {
                SinglePassAgslPopoverGlassLayer(
                    holder = agslHolder,
                    snapshotProvider = { evaluateSheetSnapshot() },
                    dragPullProvider = { Offset(0f, resolveEffectiveDragY() * 0.85f) },
                    surfaceAlphaProvider = {
                        if (!isSheetVisible) {
                            0f
                        } else {
                            computeSheetSurfaceAlpha(
                                morph = morph,
                                targetOpen = targetOpen,
                                isSettledClosed = morph.isSettledClosed,
                            ) * sheetGhostAlphaProvider().coerceIn(0f, 1f)
                        }
                    },
                    isDark = isPaperDark,
                    blurLevel = style.glassBlurLevel,
                    isDockOrbAnchor = false,
                    panelTintOverride = agslPanelTint,
                    anchorTintOverride = resolveGlassOrbAnchorTint(readerHudLightTint),
                    reserveRectProvider = { morph.targetRectRef[0] },
                )
            } else {
                ReaderMorphGlassShell(
                    morph = morph,
                    startCornerDp = startCornerDp,
                    resolvedEndCornerDp = resolvedEndCornerDp,
                    isTopCapsuleOrigin = isTopCapsuleOrigin,
                    isSolidReaderSheet = isSolidReaderSheet,
                    topCapsuleExtraWashAlpha = topCapsuleExtraWashAlpha,
                    postVitroVeilAlpha = hostOpacityMix.postVitroVeilAlpha,
                    targetOpen = targetOpen,
                    isSheetVisible = isSheetVisible,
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
            }

            // [2] Sheet content pinned at targetRect, live-clipped & scaled to Glasmio glass bounds.
            // During close (`!targetOpen`), Sibling A displays the frozen `sheetContentFreezeLayer` with
            // ZERO clickable/scrollable children while Sibling B parks live `panelContent` offscreen at
            // `-100_000f`, so rapid taps on Aa / TOC / BookInfo / TopBar pass 100% straight through to
            // interrupt & reopen smoothly mid-flight!
            // Separate outer clip Box from inner graphicsLayer Box: in Compose, `drawWithContent` chained
            // directly before `graphicsLayer` executes INSIDE the layer's translated/scaled RenderNode,
            // double-shifting `clipL`/`clipT` and chopping off the left/top of right-anchored sheets.
            Box(
                modifier = Modifier
                    .drawWithContent {
                        if (!isSheetVisible) return@drawWithContent
                        val snap = evaluateSheetSnapshot()
                        val target = morph.targetRectRef[0]
                        // Do NOT multiply slot [2] by sheetGhostAlphaProvider: settings typography drag
                        // ghosts the outer shadow/glass/scrim/dock while ReaderSettingsFloatingPanel
                        // selectively fades non-active controls and keeps the active slider crisp at 1f.
                        val curContentAlpha = snap?.contentAlpha ?: morph.boundsT
                        if (curContentAlpha <= 0.004f) return@drawWithContent
                        val dragShiftY = resolveEffectiveDragY() * 0.85f
                        val clipL: Float
                        val clipT: Float
                        val clipR: Float
                        val clipB: Float
                        val clipRadX: Float
                        val clipRadY: Float
                        if (snap != null && target != null) {
                            clipL = snap.panelRect.left - target.left
                            clipT = snap.panelRect.top - target.top + dragShiftY
                            clipR = snap.panelRect.right - target.left
                            clipB = snap.panelRect.bottom - target.top + dragShiftY
                            clipRadX = snap.panelRadiusXPx.coerceIn(0f, (snap.panelRect.width * 0.5f).coerceAtLeast(0f))
                            clipRadY = snap.panelRadiusYPx.coerceIn(0f, (snap.panelRect.height * 0.5f).coerceAtLeast(0f))
                        } else {
                            clipL = 0f
                            clipT = dragShiftY
                            clipR = size.width.coerceAtLeast(1f)
                            clipB = size.height.coerceAtLeast(1f) + dragShiftY
                            val fallbackR = endCornerPx.coerceAtMost(minOf(clipR, size.height.coerceAtLeast(1f)) * 0.5f)
                            clipRadX = fallbackR
                            clipRadY = fallbackR
                        }
                        if (clipR <= clipL + 1f || clipB <= clipT + 1f) return@drawWithContent
                        contentClipPath.rewind()
                        contentClipPath.addRoundRect(
                            RoundRect(
                                left = clipL,
                                top = clipT,
                                right = clipR,
                                bottom = clipB,
                                cornerRadius = CornerRadius(clipRadX, clipRadY),
                            ),
                        )
                        clipPath(contentClipPath) {
                            this@drawWithContent.drawContent()
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (!isSheetVisible) {
                                alpha = 0f
                                renderEffect = null
                                return@graphicsLayer
                            }
                            val snap = evaluateSheetSnapshot()
                            val target = morph.targetRectRef[0]
                            val dragShiftY = resolveEffectiveDragY() * 0.85f
                            if (snap != null && target != null) {
                                val localL = snap.panelRect.left - target.left
                                val localT = snap.panelRect.top - target.top
                                val curW = snap.panelRect.width.coerceAtLeast(1f)
                                val curH = snap.panelRect.height.coerceAtLeast(1f)
                                val fullW = size.width.coerceAtLeast(1f)
                                val fullH = size.height.coerceAtLeast(1f)
                                transformOrigin = TransformOrigin(0f, 0f)
                                // Aspect-preserving cover-fit scale keeps tall 2.1:1 Reader sheets
                                // proportional inside the shrinking 1:1 round glass orb (zero pancake
                                // squash, zero empty edge bands) with Glasmio CLAMP optical defocus blur.
                                val zoom = if (isPageWheel) (1f + (snap.contentZoom - 1f) * 0.45f) else snap.contentZoom
                                val fitScale = if (isPageWheel) {
                                    0f
                                } else {
                                    maxOf(curW / fullW, curH / fullH)
                                }
                                val liveScaleX = (if (isPageWheel) curW / fullW else fitScale) * zoom
                                val liveScaleY = (if (isPageWheel) curH / fullH else fitScale) * zoom
                                scaleX = liveScaleX
                                scaleY = liveScaleY
                                translationX = localL + (curW - fullW * liveScaleX) * 0.5f
                                translationY = localT + (curH - fullH * liveScaleY) * 0.5f + dragShiftY
                                alpha = snap.contentAlpha.coerceIn(0f, 1f)
                                val useHalfResBlur = !isPageWheel &&
                                    snap.contentBlurDp > 1.2f &&
                                    sheetContentFreezeState.recorded &&
                                    (if (targetOpen) snap.openProgress in 0.01f..0.985f else true)
                                renderEffect = if (useHalfResBlur) {
                                    null
                                } else {
                                    contentBlurCache.resolveBlurEffect(
                                        blurDp = snap.contentBlurDp,
                                        densityVal = this.density,
                                        enabled = true,
                                        clampEdges = true,
                                    )
                                }
                            } else {
                                transformOrigin = TransformOrigin.Center
                                translationY = dragShiftY
                                alpha = morph.boundsT.coerceIn(0f, 1f)
                                renderEffect = null
                            }
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                if (!isSheetVisible) return@drawBehind
                                if (!targetOpen && sheetContentFreezeState.recorded) {
                                    // Promote frozen sheet content to a single-raster Offscreen
                                    // texture strictly during close flight so full-res illustrations
                                    // & lists rasterize ONCE instead of replaying every blurred frame.
                                    if (sheetContentFreezeLayer.compositingStrategy != LayerCompositingStrategy.Offscreen) {
                                        sheetContentFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                    }
                                    val snap = evaluateSheetSnapshot()
                                    val blurDp = snap?.contentBlurDp ?: 0f
                                    val fullSz = sheetContentFreezeState.size
                                    if (!isPageWheel && blurDp > 1.2f && fullSz.width > 2 && fullSz.height > 2) {
                                        val halfW = (fullSz.width / 2).coerceAtLeast(1)
                                        val halfH = (fullSz.height / 2).coerceAtLeast(1)
                                        val halfSz = IntSize(halfW, halfH)
                                        if (sheetContentFreezeState.halfGeneration != sheetContentFreezeState.freezeGeneration ||
                                            sheetContentFreezeState.halfSize != halfSz
                                        ) {
                                            sheetContentHalfLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                            sheetContentHalfLayer.clip = true
                                            sheetContentHalfLayer.renderEffect = null
                                            sheetContentHalfLayer.record(size = halfSz) {
                                                scale(
                                                    scaleX = halfW.toFloat() / fullSz.width.toFloat(),
                                                    scaleY = halfH.toFloat() / fullSz.height.toFloat(),
                                                    pivot = Offset.Zero,
                                                ) {
                                                    drawLayer(sheetContentFreezeLayer)
                                                }
                                            }
                                            sheetContentFreezeState.halfGeneration = sheetContentFreezeState.freezeGeneration
                                            sheetContentFreezeState.halfSize = halfSz
                                            sheetContentFreezeState.halfBlurRecordedGen = -1
                                        }
                                        sheetContentHalfBlurLayer.renderEffect = halfContentBlurCache.resolveBlurEffect(
                                            blurDp = blurDp * 0.5f,
                                            densityVal = this.density,
                                            enabled = true,
                                            clampEdges = true,
                                        )
                                        if (sheetContentFreezeState.halfBlurRecordedGen != sheetContentFreezeState.halfGeneration) {
                                            sheetContentHalfBlurLayer.compositingStrategy = LayerCompositingStrategy.Auto
                                            sheetContentHalfBlurLayer.clip = true
                                            sheetContentHalfBlurLayer.record(size = halfSz) {
                                                drawLayer(sheetContentHalfLayer)
                                            }
                                            sheetContentFreezeState.halfBlurRecordedGen = sheetContentFreezeState.halfGeneration
                                        }
                                        scale(
                                            scaleX = fullSz.width.toFloat() / halfW.toFloat(),
                                            scaleY = fullSz.height.toFloat() / halfH.toFloat(),
                                            pivot = Offset.Zero,
                                        ) {
                                            drawLayer(sheetContentHalfBlurLayer)
                                        }
                                    } else {
                                        drawLayer(sheetContentFreezeLayer)
                                    }
                                }
                            },
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                ClearInactiveSheetSemanticsElement(
                                    cleared = !isSheetVisible || !targetOpen,
                                ),
                            )
                            .graphicsLayer {
                                if (!isSheetVisible || (!targetOpen && sheetContentFreezeState.recorded)) {
                                    translationX = -100_000f
                                    alpha = 0f
                                }
                            }
                            .then(
                                if (isSheetVisible && targetOpen) {
                                    Modifier.clickable(
                                        interactionSource = sheetConsumeInteraction,
                                        indication = null,
                                    ) {}
                                } else {
                                    Modifier
                                },
                            )
                            .drawWithContent {
                                if (!isSheetVisible) return@drawWithContent
                                val snap = evaluateSheetSnapshot()
                                val openP = snap?.openProgress ?: morph.boundsT
                                val wPx = size.width.roundToInt()
                                val hPx = size.height.roundToInt()
                                if (wPx > 0 && hPx > 0) {
                                    val sizeInt = IntSize(wPx, hPx)
                                    if (!targetOpen) {
                                        if (sheetContentFreezeState.recorded && sheetContentFreezeState.size == sizeInt) {
                                            drawLayer(sheetContentFreezeLayer)
                                            return@drawWithContent
                                        }
                                        this@drawWithContent.drawContent()
                                        return@drawWithContent
                                    }
                                    val shouldFreezeOpenFlight = !isPageWheel && openP in 0.01f..0.985f
                                    val reuseDuringOpenFlight = shouldFreezeOpenFlight &&
                                        sheetContentFreezeState.recorded &&
                                        sheetContentFreezeState.size == sizeInt &&
                                        sheetContentFreezeState.targetOpen
                                    if (!reuseDuringOpenFlight) {
                                        sheetContentFreezeLayer.alpha = 1f
                                        if (sheetContentFreezeLayer.compositingStrategy != LayerCompositingStrategy.Auto) {
                                            sheetContentFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                                        }
                                        sheetContentFreezeLayer.record(size = sizeInt) {
                                            this@drawWithContent.drawContent()
                                        }
                                        sheetContentFreezeState.recorded = true
                                        sheetContentFreezeState.size = sizeInt
                                        sheetContentFreezeState.targetOpen = true
                                        sheetContentFreezeState.freezeGeneration++
                                    }
                                    // Promote recorded sheet content to a single-raster Offscreen GPU texture
                                    // strictly during the opening scale/blur spring (0.01..0.985), restoring
                                    // crisp native Auto compositing immediately once settled open.
                                    val desiredOpenStrategy = if (shouldFreezeOpenFlight) {
                                        LayerCompositingStrategy.Offscreen
                                    } else {
                                        LayerCompositingStrategy.Auto
                                    }
                                    if (sheetContentFreezeLayer.compositingStrategy != desiredOpenStrategy) {
                                        sheetContentFreezeLayer.compositingStrategy = desiredOpenStrategy
                                    }
                                    val blurDp = snap?.contentBlurDp ?: 0f
                                    if (shouldFreezeOpenFlight && blurDp > 1.2f && wPx > 2 && hPx > 2) {
                                        val halfW = (wPx / 2).coerceAtLeast(1)
                                        val halfH = (hPx / 2).coerceAtLeast(1)
                                        val halfSz = IntSize(halfW, halfH)
                                        if (sheetContentFreezeState.halfGeneration != sheetContentFreezeState.freezeGeneration ||
                                            sheetContentFreezeState.halfSize != halfSz
                                        ) {
                                            sheetContentHalfLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                            sheetContentHalfLayer.clip = true
                                            sheetContentHalfLayer.renderEffect = null
                                            sheetContentHalfLayer.record(size = halfSz) {
                                                scale(
                                                    scaleX = halfW.toFloat() / wPx.toFloat(),
                                                    scaleY = halfH.toFloat() / hPx.toFloat(),
                                                    pivot = Offset.Zero,
                                                ) {
                                                    drawLayer(sheetContentFreezeLayer)
                                                }
                                            }
                                            sheetContentFreezeState.halfGeneration = sheetContentFreezeState.freezeGeneration
                                            sheetContentFreezeState.halfSize = halfSz
                                            sheetContentFreezeState.halfBlurRecordedGen = -1
                                        }
                                        sheetContentHalfBlurLayer.renderEffect = halfContentBlurCache.resolveBlurEffect(
                                            blurDp = blurDp * 0.5f,
                                            densityVal = this.density,
                                            enabled = true,
                                            clampEdges = true,
                                        )
                                        if (sheetContentFreezeState.halfBlurRecordedGen != sheetContentFreezeState.halfGeneration) {
                                            sheetContentHalfBlurLayer.compositingStrategy = LayerCompositingStrategy.Auto
                                            sheetContentHalfBlurLayer.clip = true
                                            sheetContentHalfBlurLayer.record(size = halfSz) {
                                                drawLayer(sheetContentHalfLayer)
                                            }
                                            sheetContentFreezeState.halfBlurRecordedGen = sheetContentFreezeState.halfGeneration
                                        }
                                        scale(
                                            scaleX = wPx.toFloat() / halfW.toFloat(),
                                            scaleY = hPx.toFloat() / halfH.toFloat(),
                                            pivot = Offset.Zero,
                                        ) {
                                            drawLayer(sheetContentHalfBlurLayer)
                                        }
                                    } else {
                                        drawLayer(sheetContentFreezeLayer)
                                    }
                                    return@drawWithContent
                                }
                                this@drawWithContent.drawContent()
                            },
                    ) {
                        CompositionLocalProvider(
                            LocalVitroBackdrop provides null,
                            LocalKyantBackdrop provides null,
                        ) {
                            panelContent()
                        }
                    }
                }
            }

            // [3] Origin glyph / capsule interior tracking Glasmio sourceLobe 1:1 with zero-seam handoff.
            // Outer clip Box executes in untransformed anchor space so translated sourceLobe icons never clip out.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .drawWithContent {
                        if (!isSheetVisible) return@drawWithContent
                        val snap = evaluateSheetSnapshot()
                        val baseAnchor = morph.anchorRectRef[0]
                        if (snap != null && baseAnchor != null && snap.anchorLabelAlpha > 0.002f) {
                            val placeL = baseAnchor.center.x - size.width * 0.5f
                            val placeT = baseAnchor.center.y - size.height * 0.5f
                            val localPanel = snap.panelRect.translate(-placeL, -placeT)
                            val localSource = snap.anchorBodyRect.translate(-placeL, -placeT)
                            originUnionClipPath.rewind()
                            if (localPanel.width > 1f && localPanel.height > 1f) {
                                originUnionClipPath.addRoundRect(
                                    RoundRect(
                                        rect = localPanel,
                                        cornerRadius = CornerRadius(snap.panelRadiusXPx, snap.panelRadiusYPx),
                                    ),
                                )
                            }
                            if (snap.hasAnchorBody && localSource.width > 1f && localSource.height > 1f) {
                                originUnionClipPath.addRoundRect(
                                    RoundRect(
                                        rect = localSource,
                                        cornerRadius = CornerRadius(snap.anchorRadiusXPx, snap.anchorRadiusYPx),
                                    ),
                                )
                            }
                            clipPath(originUnionClipPath) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            drawContent()
                        }
                    },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (!isSheetVisible) {
                                alpha = 0f
                                renderEffect = null
                                return@graphicsLayer
                            }
                            val snap = evaluateSheetSnapshot()
                            val baseAnchor = morph.anchorRectRef[0]
                            val surfaceA = computeSheetSurfaceAlpha(
                                morph = morph,
                                targetOpen = targetOpen,
                                isSettledClosed = morph.isSettledClosed,
                            )
                            if (!hasOriginGlyph ||
                                morph.driver.opening == LiquidGlassPopupOpening.DetachedPop ||
                                snap == null ||
                                surfaceA <= 0.002f
                            ) {
                                alpha = 0f
                                renderEffect = null
                            } else {
                                val sourceLobe = snap.anchorBodyRect
                                transformOrigin = TransformOrigin.Center
                                if (baseAnchor != null && baseAnchor.width > 1f && baseAnchor.height > 1f) {
                                    val sx = (sourceLobe.width / baseAnchor.width) * snap.anchorLabelZoom
                                    val sy = (sourceLobe.height / baseAnchor.height) * snap.anchorLabelZoom
                                    val dx = sourceLobe.center.x - baseAnchor.center.x
                                    val dy = sourceLobe.center.y - baseAnchor.center.y
                                    translationX = if (abs(dx) < 0.15f) 0f else dx
                                    translationY = if (abs(dy) < 0.15f) 0f else dy
                                    if (abs(sx - 1f) < 0.004f && abs(sy - 1f) < 0.004f) {
                                        scaleX = 1f
                                        scaleY = 1f
                                    } else {
                                        scaleX = sx
                                        scaleY = sy
                                    }
                                } else {
                                    translationX = 0f
                                    translationY = 0f
                                    scaleX = snap.anchorLabelZoom
                                    scaleY = snap.anchorLabelZoom
                                }
                                alpha = (snap.anchorLabelAlpha * surfaceA).coerceIn(0f, 1f)
                                renderEffect = originBlurCache.resolveBlurEffect(
                                    blurDp = snap.anchorLabelBlurDp,
                                    densityVal = this.density,
                                    enabled = true,
                                )
                            }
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
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                    }
                    ReaderMorphOrigin.Toc -> {
                        Icon(
                            imageVector = SquartorIcons.FormatListBulleted,
                            contentDescription = null,
                            tint = originIconColor,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    ReaderMorphOrigin.Search,
                    ReaderMorphOrigin.ImagesGallery,
                    ReaderMorphOrigin.PageWheel,
                    -> {
                        val topActionCount = (if (showTopSearchAction) 1 else 0) +
                            (if (showTopGalleryAction) 1 else 0) + 1
                        val capsuleHorizPad = if (topActionCount <= 1) {
                            FusedGlassCapsuleDefaults.SingleItemHorizontalPadding
                        } else {
                            FusedGlassCapsuleDefaults.HorizontalPadding
                        }
                        // Exact 1:1 geometry parity with resting FusedGlassCapsule (4dp/2dp horiz pad, 40x38dp cells, 2dp gap)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(
                                width = FusedGlassCapsuleDefaults.capsuleWidth(topActionCount),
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
                                    .padding(horizontal = capsuleHorizPad),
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
                                val originIcons = buildList(topActionCount) {
                                    if (showTopSearchAction) {
                                        add(SquartorIcons.Search to searchTint)
                                    }
                                    if (showTopGalleryAction) {
                                        add(SquartorIcons.Collections to galleryTint)
                                    }
                                    add(SquartorIcons.AutoAwesomeMotion to pageWheelTint)
                                }
                                originIcons.forEach { (icon, tint) ->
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
                            val previewTitle = remember(
                                previewBook.id,
                                previewBook.title,
                                style.convertAppTraditionalToSimplified,
                            ) {
                                com.squartor.reader.ui.glass.displayAppZh(
                                    cleanBookTitle(previewBook.title),
                                    style.convertAppTraditionalToSimplified,
                                )
                            }
                            val clampedPreviewProg = bookInfoPreviewProgress.coerceIn(0f, 1f)
                            val previewPercent = formatReadingProgressPercent(
                                clampedPreviewProg,
                                previewBook.isFinished && clampedPreviewProg >= 0.9999f,
                            )
                            val previewIsLight = !isPaperDark
                            val previewInk = if (previewIsLight) Color(0xFF1E1D23) else Color(0xFFF2F4FA)
                            val previewActiveTint = resolveReaderCrispAccent(effectiveGlassPalette, isPaperDark)
                            ReaderBookCapsuleInterior(
                                book = previewBook,
                                bookTitle = previewTitle,
                                percent = previewPercent,
                                progress = clampedPreviewProg,
                                pillShape = RoundedCornerShape(27.dp),
                                palette = effectiveGlassPalette,
                                activeTint = previewActiveTint,
                                chapterTitleInk = previewInk,
                                isLight = previewIsLight,
                                isMarqueeActive = false,
                                isRtlProgress = style.verticalWriting || (LocalReaderMangaMode.current && style.mangaRtlEnabled),
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    ReaderMorphOrigin.TtsSettings -> Unit
                }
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
        val fallbackTopActionCount = (if (showTopSearchAction) 1 else 0) +
            (if (showTopGalleryAction) 1 else 0) + 1
        val fallbackStartW = with(composeDensity) {
            (if (isTopCapsuleOrigin) FusedGlassCapsuleDefaults.capsuleWidth(fallbackTopActionCount) else 54.dp).toPx()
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

        val anchorRect = Rect(
            left = startCenterX - startW * 0.5f,
            top = startCenterY - startH * 0.5f,
            right = startCenterX + startW * 0.5f,
            bottom = startCenterY + startH * 0.5f,
        )
        val targetRect = Rect(
            left = endLeft,
            top = endTop,
            right = endLeft + endW,
            bottom = endTop + endH,
        )
        morph.anchorRectRef[0] = anchorRect
        morph.targetRectRef[0] = targetRect

        val liveSnap = if (!useSinglePassAgsl) evaluateSheetSnapshot() else null
        val effectiveDragY = resolveEffectiveDragY()
        val activeFallbackRect = if (liveSnap != null && liveSnap.hasAnchorBody && liveSnap.openProgress < 0.08f) {
            liveSnap.anchorBodyRect
        } else {
            liveSnap?.panelRect ?: targetRect
        }
        val curW = activeFallbackRect.width.coerceAtLeast(16f)
        val curH = activeFallbackRect.height.coerceAtLeast(16f)
        val glassLeft = activeFallbackRect.left
        val glassTop = activeFallbackRect.top + effectiveDragY * 0.85f
        val curCornerPx = liveSnap?.panelRadiusPx ?: endCornerPx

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
        val glassPlaceable = if (useSinglePassAgsl) {
            measurables[1].measure(Constraints.fixed(layoutW, layoutH))
        } else {
            measurables[1].measure(
                Constraints.fixed(curW.roundToInt().coerceAtLeast(1), curH.roundToInt().coerceAtLeast(1)),
            )
        }
        val contentPlaceable = measurables[2].measure(
            Constraints.fixed(endW.roundToInt().coerceAtLeast(1), endH.roundToInt().coerceAtLeast(1)),
        )
        val iconPlaceable = measurables.getOrNull(3)?.measure(
            Constraints.fixed(startW.roundToInt().coerceAtLeast(1), startH.roundToInt().coerceAtLeast(1)),
        )

        layout(layoutW, layoutH) {
            shadowPlaceable.placeRelative(0, 0)

            if (useSinglePassAgsl) {
                glassPlaceable.placeRelative(0, 0)
            } else if (isSheetVisible) {
                glassPlaceable.placeRelative(glassLeft.roundToInt(), glassTop.roundToInt())
            } else {
                glassPlaceable.placeRelative(-100_000, 0)
            }

            if (isSheetVisible) {
                contentPlaceable.placeRelative(endLeft.roundToInt(), endTop.roundToInt())
            } else {
                // Keep warm-retained sheet measured at target bounds while parked offscreen so it
                // can never intercept touches or hit-tests while closed.
                contentPlaceable.placeRelative(-100_000, 0)
            }

            iconPlaceable?.let {
                if (isSheetVisible) {
                    val iconX = (anchorRect.center.x - startW * 0.5f).roundToInt()
                    val iconY = (anchorRect.center.y - startH * 0.5f).roundToInt()
                    it.placeRelative(iconX, iconY)
                } else {
                    it.placeRelative(-100_000, 0)
                }
            }
        }
    }
}

private data class ClearInactiveSheetSemanticsElement(
    val cleared: Boolean,
) : ModifierNodeElement<ClearInactiveSheetSemanticsNode>() {
    override fun create() = ClearInactiveSheetSemanticsNode(cleared)
    override fun update(node: ClearInactiveSheetSemanticsNode) {
        if (node.cleared != cleared) {
            node.cleared = cleared
            node.invalidateSemantics()
        }
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "clearInactiveSheetSemantics"
        properties["cleared"] = cleared
    }
}

private class ClearInactiveSheetSemanticsNode(
    var cleared: Boolean,
) : Modifier.Node(), SemanticsModifierNode {
    override val shouldClearDescendantSemantics: Boolean get() = cleared
    override fun SemanticsPropertyReceiver.applySemantics() {
        if (cleared) hideFromAccessibility()
    }
}
