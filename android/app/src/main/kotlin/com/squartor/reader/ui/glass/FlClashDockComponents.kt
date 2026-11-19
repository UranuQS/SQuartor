package com.squartor.reader.ui.glass

import android.graphics.Paint as AndroidPaint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassEffect
import io.github.itshedimisawi.vitro.glassEffectContainer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.launch

@Composable
internal fun FlClashDockPillBase(
    animatedPillWidthState: State<Dp>,
    stretch: DockSpring,
    swell: DockSpring,
    lift: DockSpring,
    glow: DockSpring,
    glowSpread: DockSpring,
    glowAtProvider: () -> Offset,
    batchProgressState: State<Float>,
    slideProgressState: State<Float>,
    vitroBackdrop: GlassBackdrop?,
    isBackgroundGlassSuspended: Boolean,
    isDockGlassSuspended: Boolean,
    isLight: Boolean,
    powerSave: Boolean,
    useVitroDroplet: Boolean,
    pillGlass: Glass,
    pillGlassState: io.github.itshedimisawi.vitro.GlassEffectState,
    pillShape: CornerBasedShape,
    fallbackDockBg: Color,
    fallbackBorderColor: Color,
    atRestCapsuleFill: Color,
    computeLensRectPx: (Float) -> Rect,
    computeFusionRimAlpha: Density.() -> Float,
    lensShellShader: RuntimeShader?,
    cachedLensShellPaint: AndroidPaint,
    cachedShadowClipPath: Path,
    cachedPillShadowClipPath: Path,
    cachedDockAmbientShadowPaint: AndroidPaint,
    cachedDockSpotShadowPaint: AndroidPaint,
    cachedRestingLensShadowPaint: AndroidPaint,
    cachedLensShadowPaint: AndroidPaint,
    cachedRimStroke: Stroke,
    opticalRimBrush: Brush,
    cachedUnitGlowBrush: Brush,
    rimStrokeWidthPx: Float,
) {
    Box(
        modifier = Modifier.layout { measurable, _ ->
            val w = animatedPillWidthState.value.roundToPx().coerceAtLeast(1)
            val h = TOTAL_CONTAINER_HEIGHT_DP.dp.roundToPx().coerceAtLeast(1)
            val placeable = measurable.measure(Constraints.fixed(w, h))
            layout(w, h) {
                placeable.placeRelative(stretch.value.roundToInt(), 0)
            }
        },
    ) {

        // A. Vitro 0.1.0 实时玻璃底基座（swell 仅触发 Measure/Layout，不在组合阶段读取动画值）
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .layout { measurable, _ ->
                    val swPx = (swell.value * 3.0f.dp.toPx()).roundToInt()
                    val shPx = (swell.value * 2.2f.dp.toPx()).roundToInt()
                    val w = (animatedPillWidthState.value.roundToPx() + swPx).coerceAtLeast(1)
                    val h = (BAR_HEIGHT_DP.dp.roundToPx() + shPx).coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(w, h) {
                        placeable.placeRelative(0, 0)
                    }
                }
                .drawBehind {
                    if (vitroBackdrop != null && isBackgroundGlassSuspended && size.width > 1f && size.height > 1f) {
                        val r = size.height * 0.5f
                        drawRoundRect(
                            color = fallbackDockBg,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                        )
                        drawRoundRect(
                            color = fallbackBorderColor,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                            style = Stroke(width = 0.5.dp.toPx()),
                        )
                    }
                    val shadowSlideVis = (1f - (slideProgressState.value / 0.25f)).coerceIn(0f, 1f)
                    val fusionFade = computeFusionRimAlpha()
                    if (isLight &&
                        !powerSave &&
                        !isDockGlassSuspended &&
                        shadowSlideVis > 0.02f &&
                        fusionFade > 0.01f &&
                        size.width > 1f &&
                        size.height > 1f &&
                        drawContext.canvas.nativeCanvas.isHardwareAccelerated
                    ) {
                        val r = size.height * 0.5f
                        val swellBoost = swell.value.coerceIn(0f, 1f)
                        cachedPillShadowClipPath.reset()
                        cachedPillShadowClipPath.addRoundRect(
                            RoundRect(0f, 0f, size.width, size.height, r, r),
                        )
                        clipPath(cachedPillShadowClipPath, clipOp = ClipOp.Difference) {
                            drawIntoCanvas { canvas ->
                                val ambientAlpha = (0.065f + 0.025f * swellBoost) * shadowSlideVis * fusionFade
                                cachedDockAmbientShadowPaint.color = android.graphics.Color.argb(
                                    (ambientAlpha * 255).toInt().coerceIn(0, 255),
                                    0,
                                    0,
                                    0,
                                )
                                val ambientDy = 4.dp.toPx() + 2.dp.toPx() * swellBoost
                                canvas.nativeCanvas.drawRoundRect(
                                    -1.dp.toPx(),
                                    ambientDy,
                                    size.width + 1.dp.toPx(),
                                    size.height + ambientDy,
                                    r,
                                    r,
                                    cachedDockAmbientShadowPaint,
                                )

                                val spotAlpha = (0.045f + 0.02f * swellBoost) * shadowSlideVis * fusionFade
                                cachedDockSpotShadowPaint.color = android.graphics.Color.argb(
                                    (spotAlpha * 255).toInt().coerceIn(0, 255),
                                    0,
                                    0,
                                    0,
                                )
                                val spotDy = 1.5.dp.toPx() + 0.5.dp.toPx() * swellBoost
                                canvas.nativeCanvas.drawRoundRect(
                                    0f,
                                    spotDy,
                                    size.width,
                                    size.height + spotDy,
                                    r,
                                    r,
                                    cachedDockSpotShadowPaint,
                                )
                            }
                        }
                    }
                }
                .then(
                    if (vitroBackdrop != null) {
                        // Keep pillGlass bound continuously so GlassContainerNode never tears down
                        // and reallocates the dock GlassGroup / ShaderRenderer across modal/reader exits.
                        Modifier.glassEffect(
                            backdrop = vitroBackdrop,
                            glass = if (isBackgroundGlassSuspended) Glass.Identity else pillGlass,
                            shape = pillShape,
                            state = pillGlassState,
                        )
                    } else {
                        Modifier
                            .clip(pillShape)
                            .background(fallbackDockBg)
                            .border(width = 0.5.dp, color = fallbackBorderColor, shape = pillShape)
                    },
                ),
        ) {
            if (vitroBackdrop != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val rimAlpha = computeFusionRimAlpha()
                    if (rimAlpha > 0.01f && size.width > 2f && size.height > 2f) {
                        val inset = rimStrokeWidthPx * 0.5f
                        val r = (size.height - rimStrokeWidthPx).coerceAtLeast(1f) * 0.5f
                        drawRoundRect(
                            brush = opticalRimBrush,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - rimStrokeWidthPx, size.height - rimStrokeWidthPx),
                            cornerRadius = CornerRadius(r, r),
                            alpha = rimAlpha,
                            style = cachedRimStroke,
                        )
                    }
                }
            }
        }

        // B. 滑动选区透镜壳体层（所有动画状态推迟至 Draw 阶段读取，零组合重建）
        Canvas(modifier = Modifier.fillMaxSize()) {
            val batchFade = (1f - batchProgressState.value.coerceIn(0f, 1f))
            if (batchFade <= 0.005f) return@Canvas
            val lifted = lift.value.coerceIn(0f, 1.08f)
            val lensRectPx = computeLensRectPx(size.width)
            // 静止态保留纯正无边框柔和熏色/浅霜滑块；一旦按下/拖动抬升，旧实心底色迅速褪成完全透明清澈水滴
            val restPlatterAlpha = ((1f - lifted) * (1f - lifted)).coerceIn(0f, 1f) * batchFade
            val glowReachPx = GLOW_REACH_DP.dp.toPx() * (1f + GLOW_GROWTH * glowSpread.value)
            val glowStrength = GLOW_PEAK * glow.value * glow.value * batchFade
            val lensR = lensRectPx.height / 2f
            val lensCorner = CornerRadius(lensR, lensR)

            if (!isDockGlassSuspended &&
                !powerSave &&
                lensRectPx.width > 1f &&
                lensRectPx.height > 1f &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                if (isLight && restPlatterAlpha > 0.01f) {
                    cachedShadowClipPath.reset()
                    cachedShadowClipPath.addRoundRect(RoundRect(lensRectPx, lensCorner))
                    clipPath(cachedShadowClipPath, clipOp = ClipOp.Difference) {
                        drawIntoCanvas { canvas ->
                            val restAlpha = 0.055f * restPlatterAlpha
                            cachedRestingLensShadowPaint.color = android.graphics.Color.argb(
                                (restAlpha * 255).toInt().coerceIn(0, 255),
                                0,
                                0,
                                0,
                            )
                            val restDy = 1.dp.toPx()
                            canvas.nativeCanvas.drawRoundRect(
                                lensRectPx.left,
                                lensRectPx.top + restDy,
                                lensRectPx.right,
                                lensRectPx.bottom + restDy,
                                lensR,
                                lensR,
                                cachedRestingLensShadowPaint,
                            )
                        }
                    }
                }
                if (lifted > 0.01f && !useVitroDroplet) {
                    cachedShadowClipPath.reset()
                    cachedShadowClipPath.addRoundRect(RoundRect(lensRectPx, lensCorner))
                    clipPath(cachedShadowClipPath, clipOp = ClipOp.Difference) {
                        drawIntoCanvas { canvas ->
                            val lensShadowAlpha = (if (isLight) 0.08f else 0.24f) * lifted * batchFade
                            cachedLensShadowPaint.color = android.graphics.Color.argb(
                                (lensShadowAlpha * 255).toInt().coerceIn(0, 255),
                                0,
                                0,
                                0,
                            )
                            val dy = 5.5.dp.toPx() * lifted
                            canvas.nativeCanvas.drawRoundRect(
                                lensRectPx.left,
                                lensRectPx.top + dy,
                                lensRectPx.right,
                                lensRectPx.bottom + dy,
                                lensR,
                                lensR,
                                cachedLensShadowPaint,
                            )
                        }
                    }
                }
            }

            // 1) 静止选区：完全保留原有纯净无边框磨砂/熏色胶囊；抬升时自动淡出露出澄澈透明液体内部
            if (restPlatterAlpha > 0.005f && lensRectPx.width > 1f && lensRectPx.height > 1f) {
                drawRoundRect(
                    color = atRestCapsuleFill.copy(alpha = atRestCapsuleFill.alpha * restPlatterAlpha),
                    topLeft = lensRectPx.topLeft,
                    size = lensRectPx.size,
                    cornerRadius = lensCorner,
                )
            }

            // 2) 抬升/拖拽态：非 Vitro 回退分支（API 33+ Vitro 路径由外层 DockLiftedGlassDroplet 直接对 dockSceneBackdrop 做真实玻璃折射放大）
            if (!useVitroDroplet && lifted > 0.005f && lensRectPx.width > 1f && lensRectPx.height > 1f) {
                val hwAccel = drawContext.canvas.nativeCanvas.isHardwareAccelerated
                if (lensShellShader != null &&
                    hwAccel &&
                    !isDockGlassSuspended &&
                    !powerSave &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ) {
                    drawLiftedDropletShell(
                        shader = lensShellShader,
                        paint = cachedLensShellPaint,
                        lensRectPx = lensRectPx,
                        cornerRadiusPx = lensR,
                        lift = lifted,
                        batchFade = batchFade,
                        isLight = isLight,
                        glowAt = glowAtProvider(),
                        glowStrength = glowStrength.coerceIn(0f, 1f),
                        glowReachPx = glowReachPx,
                        shellScale = 1f,
                    )
                } else {
                    val specStrokePx = 1.dp.toPx()
                    val insetHalf = specStrokePx * 0.5f
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            0f to Color.White.copy(alpha = (if (isLight) 0.88f else 0.56f) * lifted * batchFade),
                            0.48f to Color.White.copy(alpha = 0.06f * lifted * batchFade),
                            1f to Color.White.copy(alpha = (if (isLight) 0.58f else 0.36f) * lifted * batchFade),
                            start = lensRectPx.topLeft,
                            end = lensRectPx.bottomRight,
                        ),
                        topLeft = Offset(lensRectPx.left + insetHalf, lensRectPx.top + insetHalf),
                        size = Size(
                            (lensRectPx.width - specStrokePx).coerceAtLeast(1f),
                            (lensRectPx.height - specStrokePx).coerceAtLeast(1f),
                        ),
                        cornerRadius = CornerRadius(
                            (lensR - insetHalf).coerceAtLeast(1f),
                            (lensR - insetHalf).coerceAtLeast(1f),
                        ),
                        style = Stroke(width = specStrokePx),
                    )
                    if (glowStrength > 0.002f && glowReachPx > 1f) {
                        cachedShadowClipPath.reset()
                        cachedShadowClipPath.addRoundRect(RoundRect(lensRectPx, lensCorner))
                        clipPath(cachedShadowClipPath) {
                            withTransform({
                                val glowCenter = glowAtProvider()
                                translate(left = glowCenter.x, top = glowCenter.y)
                                scale(scaleX = glowReachPx, scaleY = glowReachPx, pivot = Offset.Zero)
                            }) {
                                drawCircle(
                                    brush = cachedUnitGlowBrush,
                                    radius = 1f,
                                    center = Offset.Zero,
                                    alpha = glowStrength.coerceIn(0f, 1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FlClashDockActionOrb(
    palette: AppPalette,
    hidden: Boolean,
    isSlideVisible: Boolean,
    orbVisible: Boolean,
    batchMode: Boolean,
    activeAction: DockContextualAction?,
    unmountWhenOffscreen: Boolean,
    orbRevealState: State<Float>,
    actionGapDpState: State<Dp>,
    slideProgressState: State<Float>,
    orbDragX: Animatable<Float, AnimationVector1D>,
    orbDragY: Animatable<Float, AnimationVector1D>,
    vitroBackdrop: GlassBackdrop?,
    isLight: Boolean,
    powerSave: Boolean,
    isDockGlassSuspended: Boolean,
    isBackgroundGlassSuspended: Boolean,
    actionInteractionSource: MutableInteractionSource,
    actionPressed: Boolean,
    actionGlass: Glass,
    staticActionGlass: Glass,
    fallbackDockBg: Color,
    fallbackBorderColor: Color,
    computeFusionRimAlpha: Density.() -> Float,
    cachedOrbShadowClipPath: Path,
    cachedDockAmbientShadowPaint: AndroidPaint,
    cachedDockSpotShadowPaint: AndroidPaint,
    cachedRimStroke: Stroke,
    opticalRimBrush: Brush,
    rimStrokeWidthPx: Float,
    orbRingAlphaAnim: Animatable<Float, AnimationVector1D>,
    orbRingProgressAnim: Animatable<Float, AnimationVector1D>,
    progressRingStrokePx: Float,
    cachedProgressArcStroke: Stroke,
    cachedProgressGlowStroke: Stroke,
    showImportCompletedCheck: Boolean,
    importSpinScale: Float,
    importSpinTint: Color,
    importSpinAngle: Animatable<Float, AnimationVector1D>,
    lastReportedOrbBoundsState: MutableState<Rect?>,
    performConfirmHaptic: () -> Unit,
    onBatchExit: () -> Unit,
) {
    val currentBatchMode by rememberUpdatedState(batchMode)
    val currentBatchExit by rememberUpdatedState(onBatchExit)
    val actionGlassVisible by remember {
        derivedStateOf { orbRevealState.value.coerceIn(0f, 1f) * ORB_SIZE_DP >= 4f }
    }
    val actionGlassAttached = if (unmountWhenOffscreen) {
        !hidden && actionGlassVisible
    } else {
        actionGlassVisible
    }
    val showOrbIcon by remember {
        derivedStateOf { orbRevealState.value.coerceIn(0f, 1f) * ORB_SIZE_DP >= 24f }
    }
    val orbCoroutineScope = rememberCoroutineScope()
    val latestActionOnClick by rememberUpdatedState(activeAction?.onClick)
    val latestOrbVisibilityProvider by rememberUpdatedState(activeAction?.orbVisibilityProvider)
    val latestHideOrbProvider by rememberUpdatedState(activeAction?.hideOrbProvider)
    val staticHideOrb = activeAction?.hideOrb == true
    val orbHiddenFlagState = remember(batchMode, staticHideOrb) {
        derivedStateOf {
            !batchMode && (staticHideOrb || latestHideOrbProvider?.invoke() == true)
        }
    }
    // Effective orb presence = reveal fade * popover handoff visibility. While the `+` popover is
    // presenting (hideOrb / orbVisibilityProvider -> 0f), the orb's Vitro glassEffect node must be
    // fully DETACHED so its pane (with the stale rasterized `+` icon) is dropped from the shared
    // rootBackdrop and can never be sampled/blurred into the opened popover's corner. On close, the
    // popover ramps orbVisibility 0f -> 1f across collapse 0.12f -> 0.01f, so the glass re-attaches at
    // <= 2% alpha (invisible) and the tail stays seamless.
    val effectiveOrbPresenceState = remember(batchMode, staticHideOrb) {
        derivedStateOf {
            val clamped = orbRevealState.value.coerceIn(0f, 1f)
            val revealAlpha = ((clamped - 0.08f) / 0.35f).coerceIn(0f, 1f)
            val hiddenNow = orbHiddenFlagState.value
            val presence = if (batchMode) {
                1f
            } else {
                (latestOrbVisibilityProvider?.invoke() ?: if (hiddenNow) 0f else 1f).coerceIn(0f, 1f)
            }
            (revealAlpha * presence).coerceIn(0f, 1f)
        }
    }
    val orbGlassHidden by remember(effectiveOrbPresenceState) {
        derivedStateOf { effectiveOrbPresenceState.value <= 0.01f }
    }
    val orbSlotActive = !hidden && isSlideVisible && orbVisible &&
        (batchMode || activeAction != null)
    val actionEnabledState = remember(orbSlotActive, batchMode, staticHideOrb) {
        derivedStateOf {
            orbSlotActive && (batchMode || !orbHiddenFlagState.value)
        }
    }

    val orbLandScale = remember { Animatable(1f) }
    val actionPressScale by animateFloatAsState(
        targetValue = if (actionPressed) 1.045f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f),
        label = "dockOrbPressScale",
    )
    val isOrbDragging by remember {
        derivedStateOf { abs(orbDragX.value) >= 1.5f || abs(orbDragY.value) >= 1.5f }
    }
    val isOrbLandBouncing by remember {
        derivedStateOf { kotlin.math.abs(orbLandScale.value - 1f) > 0.002f }
    }
    val popoverOrbHidden by remember(batchMode, staticHideOrb) {
        derivedStateOf {
            !batchMode &&
                (latestOrbVisibilityProvider?.invoke() ?: if (orbHiddenFlagState.value) 0f else 1f) < 0.15f
        }
    }
    val popoverOrbLanded = orbSlotActive && !popoverOrbHidden
    var popoverOrbArmed by remember { mutableStateOf(false) }

    LaunchedEffect(popoverOrbLanded, orbSlotActive) {
        if (!orbSlotActive) {
            popoverOrbArmed = false
            orbLandScale.snapTo(1f)
        } else if (popoverOrbLanded) {
            if (popoverOrbArmed) {
                orbLandScale.snapTo(0.86f)
                orbLandScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.36f, stiffness = 460f),
                    initialVelocity = 1.6f,
                )
            }
            popoverOrbArmed = false
        } else {
            popoverOrbArmed = true
        }
    }

    LaunchedEffect(actionEnabledState) {
        snapshotFlow { actionEnabledState.value }.collect { enabled ->
            if (!enabled) {
                orbDragX.snapTo(0f)
                orbDragY.snapTo(0f)
            }
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(
            modifier = Modifier.layout { measurable, _ ->
                val clamped = orbRevealState.value.coerceIn(0f, 1f)
                val gapPx = (actionGapDpState.value.toPx() * clamped).roundToInt().coerceAtLeast(0)
                val placeable = measurable.measure(Constraints.fixed(gapPx, 0))
                layout(gapPx, 0) {
                    placeable.placeRelative(0, 0)
                }
            },
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .layout { measurable, _ ->
                    val clamped = orbRevealState.value.coerceIn(0f, 1f)
                    val orbPx = (ORB_SIZE_DP.dp.toPx() * clamped).roundToInt().coerceAtLeast(0)
                    val placeable = measurable.measure(Constraints.fixed(orbPx, orbPx))
                    layout(orbPx, orbPx) {
                        placeable.placeRelative(0, 0)
                    }
                }
                .onGloballyPositioned { coords ->
                    if (!currentBatchMode && orbVisible && orbRevealState.value > 0.85f) {
                        val rect = coords.boundsInRoot()
                        if (rect != lastReportedOrbBoundsState.value) {
                            lastReportedOrbBoundsState.value = rect
                            activeAction?.onAnchorBoundsChanged?.invoke(rect)
                        }
                    }
                }
                .offset {
                    IntOffset(orbDragX.value.roundToInt(), orbDragY.value.roundToInt())
                }
                .pointerInput(orbSlotActive, actionInteractionSource) {
                    if (!orbSlotActive) return@pointerInput
                    val maxPullPx = 14.dp.toPx()
                    val commitRadiusPx = 42.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!actionEnabledState.value) return@awaitEachGesture
                        val pointerId = down.id
                        val startScreenX = down.position.x + orbDragX.value
                        val startScreenY = down.position.y + orbDragY.value
                        val press = PressInteraction.Press(down.position)
                        actionInteractionSource.tryEmit(press)
                        var totalDx = 0f
                        var totalDy = 0f

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val active = event.changes.firstOrNull { it.id == pointerId }
                                ?: event.changes.firstOrNull()
                            if (active == null || !active.pressed) {
                                active?.consume()
                                val lifted = active != null
                                actionInteractionSource.tryEmit(
                                    if (lifted) PressInteraction.Release(press) else PressInteraction.Cancel(press),
                                )
                                orbCoroutineScope.launch {
                                    orbDragX.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = 460f))
                                }
                                orbCoroutineScope.launch {
                                    orbDragY.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = 460f))
                                }
                                if (lifted && hypot(totalDx, totalDy) <= commitRadiusPx) {
                                    performConfirmHaptic()
                                    if (currentBatchMode) {
                                        currentBatchExit()
                                    } else {
                                        latestActionOnClick?.invoke()
                                    }
                                }
                                break
                            }
                            active.consume()
                            val curScreenX = active.position.x + orbDragX.value
                            val curScreenY = active.position.y + orbDragY.value
                            totalDx = curScreenX - startScreenX
                            totalDy = curScreenY - startScreenY
                            val pullX = maxPullPx * tanh(totalDx * 0.34f / maxPullPx.coerceAtLeast(1f))
                            val pullY = maxPullPx * tanh(totalDy * 0.34f / maxPullPx.coerceAtLeast(1f))
                            orbCoroutineScope.launch {
                                orbDragX.snapTo(pullX)
                                orbDragY.snapTo(pullY)
                            }
                        }
                    }
                },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    // 通过 Layout 尺寸居中驱动玻璃圆球与内层光学描边同步回弹，严禁对 .glassEffect 节点施加 graphicsLayer 缩放，
                    // 否则 glassEffectContainer 下 Backdrop 坐标偏移但 measured 未缩，导致外圈玻璃边框位移而内部 `+` 仅原地缩放。
                    .layout { measurable, constraints ->
                        val basePx = minOf(constraints.maxWidth, constraints.maxHeight).coerceAtLeast(0)
                        val landScale = (orbLandScale.value * actionPressScale).coerceIn(0.6f, 1.35f)
                        val scaledPx = (basePx * landScale).roundToInt().coerceAtLeast(if (basePx > 0) 1 else 0)
                        val placeable = measurable.measure(Constraints.fixed(scaledPx, scaledPx))
                        layout(basePx, basePx) {
                            placeable.placeRelative(
                                ((basePx - scaledPx) * 0.5f).roundToInt(),
                                ((basePx - scaledPx) * 0.5f).roundToInt(),
                            )
                        }
                    }
                    .graphicsLayer {
                        // Keep alpha = 1f when live Vitro orb is hidden so GlassNode.draw() executes
                        // arrange() -> clear(pane) via Glass.Identity instead of skipping draw() and
                        // leaving a frozen orb/plus pixel ghost in the backdrop.
                        alpha = if (orbGlassHidden && vitroBackdrop != null) 1f else effectiveOrbPresenceState.value
                    }
                    .drawBehind {
                        if (vitroBackdrop != null &&
                            isBackgroundGlassSuspended &&
                            actionGlassVisible &&
                            !orbGlassHidden &&
                            effectiveOrbPresenceState.value > 0.02f &&
                            size.width > 1f &&
                            size.height > 1f
                        ) {
                            val radius = size.minDimension * 0.5f
                            drawCircle(
                                color = fallbackDockBg,
                                radius = radius,
                            )
                            drawCircle(
                                color = fallbackBorderColor,
                                radius = radius,
                                style = Stroke(width = 0.5.dp.toPx()),
                            )
                        }
                        val shadowSlideVis = (1f - (slideProgressState.value / 0.25f)).coerceIn(0f, 1f)
                        val fusionFade = computeFusionRimAlpha()
                        if (isLight &&
                            !powerSave &&
                            !isDockGlassSuspended &&
                            shadowSlideVis > 0.02f &&
                            fusionFade > 0.01f &&
                            actionGlassVisible &&
                            !orbGlassHidden &&
                            effectiveOrbPresenceState.value > 0.02f &&
                            size.width > 1f &&
                            size.height > 1f &&
                            drawContext.canvas.nativeCanvas.isHardwareAccelerated
                        ) {
                            val radius = size.minDimension * 0.5f
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            cachedOrbShadowClipPath.reset()
                            cachedOrbShadowClipPath.addRoundRect(
                                RoundRect(
                                    cx - radius,
                                    cy - radius,
                                    cx + radius,
                                    cy + radius,
                                    radius,
                                    radius,
                                ),
                            )
                            clipPath(cachedOrbShadowClipPath, clipOp = ClipOp.Difference) {
                                drawIntoCanvas { canvas ->
                                    val pressBoost = if (actionPressed) 1f else 0f
                                    val ambientAlpha = (0.065f + 0.025f * pressBoost) * shadowSlideVis * fusionFade
                                    cachedDockAmbientShadowPaint.color = android.graphics.Color.argb(
                                        (ambientAlpha * 255).toInt().coerceIn(0, 255),
                                        0,
                                        0,
                                        0,
                                    )
                                    val ambientDy = 4.dp.toPx() + 1.5.dp.toPx() * pressBoost
                                    canvas.nativeCanvas.drawCircle(
                                        cx,
                                        cy + ambientDy,
                                        radius + 0.5.dp.toPx(),
                                        cachedDockAmbientShadowPaint,
                                    )

                                    val spotAlpha = (0.045f + 0.02f * pressBoost) * shadowSlideVis * fusionFade
                                    cachedDockSpotShadowPaint.color = android.graphics.Color.argb(
                                        (spotAlpha * 255).toInt().coerceIn(0, 255),
                                        0,
                                        0,
                                        0,
                                    )
                                    val spotDy = 1.5.dp.toPx() + 0.5.dp.toPx() * pressBoost
                                    canvas.nativeCanvas.drawCircle(
                                        cx,
                                        cy + spotDy,
                                        radius,
                                        cachedDockSpotShadowPaint,
                                    )
                                }
                            }
                        }
                    }
                    .then(
                        if (actionGlassAttached) {
                            if (vitroBackdrop != null) {
                                Modifier.glassEffect(
                                    backdrop = vitroBackdrop,
                                    glass = when {
                                        orbGlassHidden || isBackgroundGlassSuspended -> Glass.Identity
                                        isOrbLandBouncing -> staticActionGlass
                                        else -> actionGlass
                                    },
                                    shape = CircleShape,
                                    state = null,
                                )
                            } else {
                                Modifier
                                    .clip(CircleShape)
                                    .background(fallbackDockBg)
                                    .border(width = 0.5.dp, color = fallbackBorderColor, shape = CircleShape)
                            }
                        } else {
                            Modifier
                        },
                    )
                    .vitroFingerSpotlight(
                        shape = CircleShape,
                        accentColor = palette.primary,
                        isDarkSurface = !isLight,
                        enabled = !orbGlassHidden && actionEnabledState.value && !isOrbDragging,
                        maxRadiusDp = 56.dp,
                        intensity = 1.15f,
                    ),
            ) {
                if ((actionGlassAttached && !orbGlassHidden && vitroBackdrop != null) ||
                    (!batchMode && orbRingAlphaAnim.value > 0.005f)
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val rimAlpha = computeFusionRimAlpha()
                        if (rimAlpha > 0.01f &&
                            actionGlassAttached &&
                            !orbGlassHidden &&
                            vitroBackdrop != null &&
                            effectiveOrbPresenceState.value > 0.02f &&
                            size.minDimension > 2f
                        ) {
                            val inset = rimStrokeWidthPx * 0.5f
                            val diameter = (size.minDimension - rimStrokeWidthPx).coerceAtLeast(1f)
                            drawArc(
                                brush = opticalRimBrush,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(
                                    (size.width - size.minDimension) * 0.5f + inset,
                                    (size.height - size.minDimension) * 0.5f + inset,
                                ),
                                size = Size(diameter, diameter),
                                alpha = rimAlpha,
                                style = cachedRimStroke,
                            )
                        }
                        val ringAlpha = orbRingAlphaAnim.value.coerceIn(0f, 1f)
                        if (!batchMode && ringAlpha > 0.005f && size.minDimension > 8f) {
                            val ringInset = 2.4.dp.toPx() + progressRingStrokePx * 0.5f
                            val ringDiameter = (size.minDimension - ringInset * 2f).coerceAtLeast(1f)
                            val arcTopLeft = Offset(
                                (size.width - ringDiameter) * 0.5f,
                                (size.height - ringDiameter) * 0.5f,
                            )
                            val arcSize = Size(ringDiameter, ringDiameter)
                            val sweepAngle = orbRingProgressAnim.value.coerceIn(0f, 1f) * 360f
                            drawArc(
                                color = palette.primary.copy(alpha = (if (isLight) 0.16f else 0.22f) * ringAlpha),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = cachedProgressArcStroke,
                            )
                            if (sweepAngle > 1f && !powerSave) {
                                drawArc(
                                    color = palette.primary.copy(alpha = 0.24f * ringAlpha),
                                    startAngle = -90f,
                                    sweepAngle = sweepAngle,
                                    useCenter = false,
                                    topLeft = arcTopLeft,
                                    size = arcSize,
                                    style = cachedProgressGlowStroke,
                                )
                            }
                            if (sweepAngle > 0.5f) {
                                drawArc(
                                    color = palette.primary.copy(alpha = 0.94f * ringAlpha),
                                    startAngle = -90f,
                                    sweepAngle = sweepAngle,
                                    useCenter = false,
                                    topLeft = arcTopLeft,
                                    size = arcSize,
                                    style = cachedProgressArcStroke,
                                )
                            }
                        }
                    }
                }
                if (showOrbIcon) {
                    val orbIconMode = when {
                        batchMode -> DockOrbIconMode.BATCH_CLOSE
                        showImportCompletedCheck -> DockOrbIconMode.IMPORT_COMPLETE
                        else -> DockOrbIconMode.ACTION
                    }
                    AnimatedContent(
                        targetState = orbIconMode,
                        // Hide icon pixels when orbGlassHidden == true (while outer alpha stays 1f so Vitro
                        // executes clear(pane)); otherwise scale `+` concentrically with orbLandScale.
                        modifier = Modifier.graphicsLayer {
                            alpha = if (orbGlassHidden) 0f else 1f
                            val landScale = (orbLandScale.value * actionPressScale).coerceIn(0.6f, 1.35f)
                            val activeScale = if (orbIconMode == DockOrbIconMode.ACTION) importSpinScale else 1f
                            scaleX = landScale * activeScale
                            scaleY = landScale * activeScale
                        },
                        transitionSpec = {
                            if (targetState == DockOrbIconMode.IMPORT_COMPLETE) {
                                (fadeIn(tween(durationMillis = 200, easing = FastOutSlowInEasing)) + scaleIn(
                                    initialScale = 0.62f,
                                    animationSpec = spring(dampingRatio = 0.64f, stiffness = 440f),
                                )) togetherWith (fadeOut(tween(durationMillis = 150)) + scaleOut(
                                    targetScale = 0.70f,
                                    animationSpec = tween(durationMillis = 150),
                                ))
                            } else {
                                (fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)) + scaleIn(
                                    initialScale = 0.72f,
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                                )) togetherWith (fadeOut(tween(durationMillis = 160)) + scaleOut(
                                    targetScale = 0.72f,
                                    animationSpec = tween(durationMillis = 160),
                                ))
                            }
                        },
                        label = "dockOrbIconMorph",
                    ) { mode ->
                        when (mode) {
                            DockOrbIconMode.BATCH_CLOSE -> {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "退出批量选择",
                                    tint = palette.text,
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                            DockOrbIconMode.IMPORT_COMPLETE -> {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "导入完成",
                                    tint = palette.primary,
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                            DockOrbIconMode.ACTION -> {
                                val displayAction = activeAction
                                if (displayAction != null) {
                                    Icon(
                                        imageVector = displayAction.icon,
                                        contentDescription = displayAction.contentDescription,
                                        tint = importSpinTint,
                                        modifier = Modifier
                                            .size(23.dp)
                                            .graphicsLayer {
                                                rotationZ = importSpinAngle.value
                                            },
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "退出批量选择",
                                        tint = palette.text,
                                        modifier = Modifier.size(23.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BoxScope.FlClashDockDropletOverlay(
    useVitroDroplet: Boolean,
    dockSceneBackdrop: GlassBackdrop?,
    batchProgressState: State<Float>,
    isDockGlassSuspended: Boolean,
    isLensLifted: Boolean,
    lift: DockSpring,
    stretch: DockSpring,
    glow: DockSpring,
    glowSpread: DockSpring,
    glowAtProvider: () -> Offset,
    animatedPillWidthState: State<Dp>,
    computeLensRectPx: (Float) -> Rect,
    isLight: Boolean,
    powerSave: Boolean,
    blurLevel: Float,
    distortionLevel: Float,
    dockAppearance: GlassAppearance,
    cachedShadowClipPath: Path,
    cachedLensShadowPaint: AndroidPaint,
    lensShellShader: RuntimeShader?,
    cachedLensShellPaint: AndroidPaint,
) {
    if (useVitroDroplet && dockSceneBackdrop != null) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .glassEffectContainer(spacing = 0.dp),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val batchFade = (1f - batchProgressState.value.coerceIn(0f, 1f))
                if (batchFade <= 0.005f || isDockGlassSuspended) return@Canvas
                val lifted = lift.value.coerceIn(0f, 1.08f)
                if (lifted <= 0.01f) return@Canvas
                val pillWidthPx = animatedPillWidthState.value.toPx()
                val rawLens = computeLensRectPx(pillWidthPx)
                val stretchPx = stretch.value
                val lensRectPx = Rect(
                    left = rawLens.left + stretchPx,
                    top = rawLens.top,
                    right = rawLens.right + stretchPx,
                    bottom = rawLens.bottom,
                )
                if (lensRectPx.width <= 1f || lensRectPx.height <= 1f) return@Canvas
                if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@Canvas
                val lensR = lensRectPx.height * 0.5f
                val lensCorner = CornerRadius(lensR, lensR)
                cachedShadowClipPath.reset()
                cachedShadowClipPath.addRoundRect(RoundRect(lensRectPx, lensCorner))
                clipPath(cachedShadowClipPath, clipOp = ClipOp.Difference) {
                    drawIntoCanvas { canvas ->
                        val lensShadowAlpha = (if (isLight) 0.08f else 0.18f) * lifted * batchFade
                        cachedLensShadowPaint.color = android.graphics.Color.argb(
                            (lensShadowAlpha * 255).toInt().coerceIn(0, 255),
                            0,
                            0,
                            0,
                        )
                        val dy = 5.5.dp.toPx() * lifted
                        canvas.nativeCanvas.drawRoundRect(
                            lensRectPx.left,
                            lensRectPx.top + dy,
                            lensRectPx.right,
                            lensRectPx.bottom + dy,
                            lensR,
                            lensR,
                            cachedLensShadowPaint,
                        )
                    }
                }
            }
            DockLiftedGlassDroplet(
                dockSceneBackdrop = dockSceneBackdrop,
                isLensLifted = isLensLifted && !isDockGlassSuspended,
                liftState = lift,
                stretchState = stretch,
                pillWidthDpProvider = { animatedPillWidthState.value },
                computeLensRectPx = computeLensRectPx,
                isLight = isLight,
                blurLevel = blurLevel,
                distortionLevel = distortionLevel,
                appearance = dockAppearance,
            )
        }
    }
    if (useVitroDroplet &&
        lensShellShader != null &&
        !powerSave &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val batchFade = (1f - batchProgressState.value.coerceIn(0f, 1f))
            if (batchFade <= 0.005f || isDockGlassSuspended) return@Canvas
            val lifted = lift.value.coerceIn(0f, 1.08f)
            if (lifted <= 0.005f) return@Canvas
            if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@Canvas
            val pillWidthPx = animatedPillWidthState.value.toPx()
            val rawLens = computeLensRectPx(pillWidthPx)
            val stretchPx = stretch.value
            val lensRectPx = Rect(
                left = rawLens.left + stretchPx,
                top = rawLens.top,
                right = rawLens.right + stretchPx,
                bottom = rawLens.bottom,
            )
            if (lensRectPx.width <= 1f || lensRectPx.height <= 1f) return@Canvas
            val glowReachPx = GLOW_REACH_DP.dp.toPx() * (1f + GLOW_GROWTH * glowSpread.value)
            val glowStrength = (GLOW_PEAK * glow.value * glow.value * batchFade).coerceIn(0f, 1f)
            val shellScale = 0.88f + distortionLevel * 0.34f
            drawLiftedDropletShell(
                shader = lensShellShader,
                paint = cachedLensShellPaint,
                lensRectPx = lensRectPx,
                cornerRadiusPx = lensRectPx.height * 0.5f,
                lift = lifted,
                batchFade = batchFade,
                isLight = isLight,
                glowAt = glowAtProvider().let { Offset(it.x + stretchPx, it.y) },
                glowStrength = glowStrength,
                glowReachPx = glowReachPx,
                shellScale = shellScale,
            )
        }
    }
}

@Composable
internal fun FlClashDockBatchRow(
    batchInteractive: Boolean,
    batchAllSelected: Boolean,
    batchHasSelection: Boolean,
    activeTint: Color,
    inactiveColor: Color,
    dangerTint: Color,
    onBatchSelectAll: () -> Unit,
    onBatchMoveToShelf: () -> Unit,
    onBatchMergeSeries: () -> Unit,
    onBatchDelete: () -> Unit,
    performTickHaptic: () -> Unit,
    performConfirmHaptic: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = (BAR_PADDING_DP * 2f).dp,
                vertical = (LENS_OVERFLOW_PAD_DP + BAR_PADDING_DP).dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockBatchActionSlot(
            icon = if (batchAllSelected) Icons.Rounded.CheckCircle else Icons.Rounded.SelectAll,
            label = if (batchAllSelected) "取消全选" else "全选",
            tint = if (batchAllSelected) activeTint else inactiveColor,
            enabled = batchInteractive,
            isHighlighted = batchAllSelected,
            highlightTint = activeTint,
            onClick = {
                performTickHaptic()
                onBatchSelectAll()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        DockBatchActionSlot(
            icon = Icons.AutoMirrored.Rounded.DriveFileMove,
            label = "移至书架",
            tint = inactiveColor,
            enabled = batchInteractive && batchHasSelection,
            onClick = {
                performConfirmHaptic()
                onBatchMoveToShelf()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        DockBatchActionSlot(
            icon = Icons.Rounded.AutoAwesomeMotion,
            label = "合并系列",
            tint = inactiveColor,
            enabled = batchInteractive && batchHasSelection,
            onClick = {
                performConfirmHaptic()
                onBatchMergeSeries()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        DockBatchActionSlot(
            icon = Icons.Rounded.DeleteOutline,
            label = "删除",
            tint = dangerTint,
            enabled = batchInteractive && batchHasSelection,
            mutedAlpha = 0.34f,
            onClick = {
                performConfirmHaptic()
                onBatchDelete()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
    }
}

@Composable
internal fun DockLiftedGlassDroplet(
    dockSceneBackdrop: GlassBackdrop,
    isLensLifted: Boolean,
    liftState: DockSpring,
    stretchState: DockSpring,
    pillWidthDpProvider: () -> androidx.compose.ui.unit.Dp,
    computeLensRectPx: (Float) -> Rect,
    isLight: Boolean,
    blurLevel: Float,
    distortionLevel: Float,
    appearance: GlassAppearance,
) {
    val liftedGlass = if (!isLensLifted) {
        Glass.Identity
    } else {
        val t = liftState.value.coerceIn(0f, 1f)
        if (t <= 0.005f) {
            Glass.Identity
        } else {
            val tSmooth = t * t
            val clampedBlur = blurLevel.coerceIn(0f, 1f)
            val clampedDistortion = distortionLevel.coerceIn(0f, 1f)
            // Skip per-resize BlurTaps acrossEffect FBO pyramid on the fast-moving droplet so
            // optical magnification, edge refraction, brightness, and specular rim stay crisp at zero FBO churn.
            val blurVal = 0.dp
            val refractionHeightVal = (8.5f + clampedDistortion * 10.5f) * t
            val refractionAmountVal = (6.0f + clampedDistortion * 13.0f) * t
            val dispersionVal = 0f
            val magnificationVal = 1f + (0.09f + clampedDistortion * 0.14f) * t
            val brightnessVal = (if (isLight) 0.008f + clampedBlur * 0.032f else 0.014f + clampedBlur * 0.056f) * tSmooth
            val highlightVal = (0.95f + clampedDistortion * 0.55f) * t
            val saturationVal = 1f + (0.06f + clampedDistortion * 0.14f) * t
            val tintAlpha = if (isLight) (clampedBlur * 0.08f) * tSmooth else (clampedBlur * 0.05f) * tSmooth
            val tintVal = when {
                tintAlpha <= 0.001f -> Color.Unspecified
                isLight -> Color.White.copy(alpha = tintAlpha)
                else -> Color(0xFFE8EEF8).copy(alpha = tintAlpha)
            }
            Glass.Clear.copy(
                blurRadius = blurVal,
                refractionHeight = refractionHeightVal.dp,
                refractionAmount = refractionAmountVal.dp,
                dispersion = dispersionVal,
                magnification = magnificationVal,
                saturation = saturationVal,
                brightness = brightnessVal,
                appearance = appearance,
                tint = tintVal,
                dimming = 0f,
                highlightIntensity = highlightVal,
                shadowRadius = 0.dp,
                shadowOffset = 0.dp,
                shadowOpacity = 0f,
                isInteractive = false,
            )
        }
    }
    Box(
        modifier = Modifier
            .layout { measurable, _ ->
                val pillW = pillWidthDpProvider().toPx()
                val r = computeLensRectPx(pillW)
                val w = r.width.roundToInt().coerceAtLeast(1)
                val h = r.height.roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) {
                    placeable.placeRelative(
                        stretchState.value.roundToInt() + r.left.roundToInt(),
                        r.top.roundToInt(),
                    )
                }
            }
            .glassEffect(
                backdrop = dockSceneBackdrop,
                glass = liftedGlass,
                shape = CircleShape,
            ),
    )
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLiftedDropletShell(
    shader: RuntimeShader,
    paint: AndroidPaint,
    lensRectPx: Rect,
    cornerRadiusPx: Float,
    lift: Float,
    batchFade: Float,
    isLight: Boolean,
    glowAt: Offset,
    glowStrength: Float,
    glowReachPx: Float,
    shellScale: Float,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    shader.setFloatUniform("uLensOrigin", lensRectPx.left, lensRectPx.top)
    shader.setFloatUniform("uLensSize", lensRectPx.width, lensRectPx.height)
    shader.setFloatUniform("uLift", lift)
    shader.setFloatUniform("uBatchFade", batchFade)
    shader.setFloatUniform("uIsDark", if (isLight) 0f else 1f)
    shader.setFloatUniform("uGlowAt", glowAt.x, glowAt.y)
    shader.setFloatUniform("uGlowStrength", glowStrength)
    shader.setFloatUniform("uGlowReach", glowReachPx)
    shader.setFloatUniform("uDensity", this.density)
    shader.setFloatUniform("uShellScale", shellScale)
    paint.shader = shader
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawRoundRect(
            lensRectPx.left,
            lensRectPx.top,
            lensRectPx.right,
            lensRectPx.bottom,
            cornerRadiusPx,
            cornerRadiusPx,
            paint,
        )
    }
}

@Composable
internal fun DockBatchActionSlot(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isHighlighted: Boolean = false,
    highlightTint: Color = tint,
    mutedAlpha: Float = 0.34f,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "batchSlotScale",
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else mutedAlpha,
        animationSpec = tween(durationMillis = 160),
        label = "batchSlotAlpha",
    )
    val resolvedTint = if (isHighlighted && enabled) highlightTint else tint
    val slotFillAlpha = when {
        pressed && enabled -> 0.10f
        isHighlighted && enabled -> 0.12f
        else -> 0f
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(
                if (slotFillAlpha > 0f) {
                    (if (isHighlighted && enabled) highlightTint else tint).copy(alpha = slotFillAlpha)
                } else {
                    Color.Transparent
                },
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = contentAlpha
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = resolvedTint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = resolvedTint,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = if (isHighlighted && enabled) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
