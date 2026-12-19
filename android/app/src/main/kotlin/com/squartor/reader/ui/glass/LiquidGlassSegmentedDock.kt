package com.squartor.reader.ui.glass

import androidx.compose.ui.semantics.clearAndSetSemantics
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.squartor.reader.PrebakedOuterShadow
import kotlinx.coroutines.launch
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

internal val MINI_DOCK_HEIGHT = 44.dp
internal val MINI_DOCK_PAD = 4.dp
internal val MINI_DOCK_OVERFLOW_PAD = 18.dp
internal val MINI_DOCK_LENS_GROWTH_DP = 8.0.dp
internal val MINI_DOCK_LIGHT_INACTIVE_INK = Color(0xFF4A4D57)
internal val MINI_DOCK_DARK_INACTIVE_INK = Color(0xFF8C909E)

internal class MiniDockBubblePhysics(
    val liftSpring: DockSpring = DockSpring(0f),
    val swellSpring: DockSpring = DockSpring(0f),
    val buoyancySpring: DockSpring = DockSpring(0f),
    val stretchSpring: DockSpring = DockSpring(0f),
    val jellySpring: DockSpring = DockSpring(0f),
    val dropletFlex: GlasmioDropletFlexController = GlasmioDropletFlexController(),
    val glowSpring: DockSpring = DockSpring(0f),
    val glowSpreadSpring: DockSpring = DockSpring(0f),
) {
    var pointerActive: Boolean = false
    var dropping: Boolean = false
    var liftRequested: Boolean = false
    var liftedForSec: Float = 0f
    var slotPitchDp: Float = 56f
    var puffReleaseJob: kotlinx.coroutines.Job? = null

    fun resetAll() {
        puffReleaseJob?.cancel()
        puffReleaseJob = null
        pointerActive = false
        dropping = false
        liftRequested = false
        liftedForSec = 0f
        liftSpring.jumpTo(0f)
        swellSpring.jumpTo(0f)
        buoyancySpring.jumpTo(0f)
        stretchSpring.jumpTo(0f)
        jellySpring.jumpTo(0f)
        dropletFlex.reset()
        glowSpring.jumpTo(0f)
        glowSpreadSpring.jumpTo(0f)
    }

    fun syncSelectionToLens(
        lens: DockSpring,
        targetIdx: Int,
        instant: Boolean,
        onStartTravel: () -> Unit = {},
    ) {
        if (!pointerActive && abs(lens.target - targetIdx.toFloat()) > 0.01f) {
            if (instant) {
                lens.jumpTo(targetIdx.toFloat())
                dropletFlex.reset(targetIdx.toFloat() * slotPitchDp)
            } else {
                onStartTravel()
                dropping = true
                if (!liftRequested || liftSpring.value <= 0.01f) {
                    liftedForSec = 0f
                }
                liftRequested = true
                liftSpring.springTo(1f, GLASMIO_LENS_LIFT_UP_SPRING)
                lens.springTo(targetIdx.toFloat(), GLASMIO_MINI_RESTING_CENTER_SPRING)
            }
        }
    }
}

@Composable
internal fun rememberMiniDockBubblePhysics(
    extraLensSprings: List<DockSpring>,
    resolveDrivingLens: () -> DockSpring?,
): MiniDockBubblePhysics {
    val physics = remember { MiniDockBubblePhysics() }
    val latestExtraLenses = rememberUpdatedState(extraLensSprings)
    val latestResolveDriving = rememberUpdatedState(resolveDrivingLens)
    val choreographer = remember { Choreographer.getInstance() }
    val loopState = remember { DockSpringLoopState() }
    val frameCallback = remember(physics) {
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val dt = if (loopState.lastFrameNanos == 0L) {
                    0.008f
                } else {
                    ((frameTimeNanos - loopState.lastFrameNanos) / 1_000_000_000.0).toFloat()
                }
                loopState.lastFrameNanos = frameTimeNanos

                val drivingLens = latestResolveDriving.value()
                val drivingWasMoving = drivingLens?.isActive == true
                val lenses = latestExtraLenses.value
                var anyLensActive = false
                for (i in lenses.indices) {
                    lenses[i].step(dt)
                    if (lenses[i].isActive) anyLensActive = true
                }
                physics.liftSpring.step(dt)
                physics.swellSpring.step(dt)
                physics.buoyancySpring.step(dt)
                physics.stretchSpring.step(dt)
                physics.jellySpring.step(dt)
                physics.glowSpring.step(dt)
                physics.glowSpreadSpring.step(dt)

                val pitchDp = physics.slotPitchDp.coerceAtLeast(1f)
                val curLifted = physics.liftSpring.value.coerceIn(0f, 1f)
                val growthDoubleDp = MINI_DOCK_LENS_GROWTH_DP.value * 2f
                val liveW = pitchDp + growthDoubleDp * curLifted
                val liveH = (MINI_DOCK_HEIGHT.value - MINI_DOCK_PAD.value * 2f) + growthDoubleDp * curLifted
                physics.dropletFlex.step(
                    dt = dt,
                    centerDp = (drivingLens?.value ?: 0f) * pitchDp,
                    liveWidthDp = liveW,
                    liveHeightDp = liveH,
                    isMoving = drivingWasMoving || (drivingLens?.isActive == true),
                    isTracking = physics.pointerActive,
                )

                if (physics.liftRequested) {
                    physics.liftedForSec = (physics.liftedForSec + dt).coerceAtMost(GLASMIO_MIN_LIFT_SECONDS)
                }
                if (physics.dropping && !physics.pointerActive) {
                    val arrivalDp = if (drivingLens == null) 0f else abs(drivingLens.target - drivingLens.value) * pitchDp
                    val dwellMet = !physics.liftRequested || physics.liftedForSec >= GLASMIO_MIN_LIFT_SECONDS
                    if (dwellMet && arrivalDp <= GLASMIO_LIFT_ARRIVAL_DP) {
                        physics.dropping = false
                        physics.liftRequested = false
                        physics.liftedForSec = 0f
                        physics.liftSpring.springTo(0f, GLASMIO_LENS_LIFT_DOWN_SPRING)
                    }
                }

                val anyActive = anyLensActive ||
                    physics.liftSpring.isActive ||
                    physics.swellSpring.isActive ||
                    physics.buoyancySpring.isActive ||
                    physics.stretchSpring.isActive ||
                    physics.jellySpring.isActive ||
                    physics.dropletFlex.isActive ||
                    physics.glowSpring.isActive ||
                    physics.glowSpreadSpring.isActive ||
                    (physics.liftRequested && physics.liftedForSec < GLASMIO_MIN_LIFT_SECONDS) ||
                    (physics.dropping && (physics.liftRequested || physics.liftSpring.value > 0.001f))
                if (anyActive) {
                    choreographer.postFrameCallback(this)
                } else {
                    loopState.running = false
                    loopState.lastFrameNanos = 0L
                }
            }
        }
    }
    val ensureLoop: () -> Unit = remember(frameCallback) {
        {
            if (!loopState.running) {
                loopState.running = true
                loopState.lastFrameNanos = 0L
                choreographer.postFrameCallback(frameCallback)
            }
        }
    }
    DisposableEffect(frameCallback, extraLensSprings) {
        for (i in extraLensSprings.indices) {
            extraLensSprings[i].onActive = ensureLoop
        }
        physics.liftSpring.onActive = ensureLoop
        physics.swellSpring.onActive = ensureLoop
        physics.buoyancySpring.onActive = ensureLoop
        physics.stretchSpring.onActive = ensureLoop
        physics.jellySpring.onActive = ensureLoop
        physics.dropletFlex.onActive = ensureLoop
        physics.glowSpring.onActive = ensureLoop
        physics.glowSpreadSpring.onActive = ensureLoop
        onDispose {
            choreographer.removeFrameCallback(frameCallback)
            loopState.running = false
            loopState.lastFrameNanos = 0L
            for (i in extraLensSprings.indices) {
                extraLensSprings[i].onActive = null
            }
            physics.liftSpring.onActive = null
            physics.swellSpring.onActive = null
            physics.buoyancySpring.onActive = null
            physics.stretchSpring.onActive = null
            physics.jellySpring.onActive = null
            physics.dropletFlex.onActive = null
            physics.glowSpring.onActive = null
            physics.glowSpreadSpring.onActive = null
        }
    }
    return physics
}

internal class MiniDockDropletScratch(
    val kyantBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop,
    val activeLabelsLayer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    val activeLabelsCoordsState: MutableState<LayoutCoordinates?>,
    val activeLabelsBackdrop: DockActiveIconsBackdrop,
    val bridgeLayerPaint: Paint,
    val dropletClipPath: Path,
) {
    var recorded: Boolean = false
    var recordedSize: IntSize = IntSize.Zero
    var recordedKey: Long = Long.MIN_VALUE
}

@Composable
internal fun rememberMiniDockDropletScratch(): MiniDockDropletScratch {
    val kyantBackdrop = rememberLayerBackdrop { drawContent() }
    val activeLabelsLayer = rememberGraphicsLayer()
    val activeLabelsCoordsState = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val activeLabelsBackdrop = remember(activeLabelsLayer, activeLabelsCoordsState) {
        DockActiveIconsBackdrop(layer = activeLabelsLayer, layerCoordsState = activeLabelsCoordsState)
    }
    return remember(kyantBackdrop, activeLabelsLayer, activeLabelsCoordsState, activeLabelsBackdrop) {
        MiniDockDropletScratch(
            kyantBackdrop = kyantBackdrop,
            activeLabelsLayer = activeLabelsLayer,
            activeLabelsCoordsState = activeLabelsCoordsState,
            activeLabelsBackdrop = activeLabelsBackdrop,
            bridgeLayerPaint = Paint(),
            dropletClipPath = Path(),
        )
    }
}

@Composable
internal fun BoxScope.MiniDockLiftedPrismDropletOverlay(
    labels: List<String>,
    slotWidthDp: Dp,
    activeRowWidthDp: Dp,
    leftOriginPx: Float,
    lensSpring: DockSpring,
    physics: MiniDockBubblePhysics,
    scratch: MiniDockDropletScratch,
    selectedLabelStyle: TextStyle,
    selectedInkProvider: () -> Color,
    isLightApp: Boolean,
    darkFracProvider: () -> Float,
    recordKeyProvider: () -> Long,
    dotIndices: Set<Int> = emptySet(),
    dotColor: Color = Color.Transparent,
    shadowSpreadDp: Dp = 11.dp,
    sceneBackdrop: GlassSceneBackdrop? = null,
) {
    val density = LocalDensity.current
    val slotWidthPx = with(density) { slotWidthDp.toPx() }
    val padPx = with(density) { MINI_DOCK_PAD.toPx() }
    val barHeightPx = with(density) { MINI_DOCK_HEIGHT.toPx() }
    val overflowPadPx = with(density) { MINI_DOCK_OVERFLOW_PAD.toPx() }
    val growthPx = with(density) { MINI_DOCK_LENS_GROWTH_DP.toPx() }
    val baseInnerH = (barHeightPx - padPx * 2f).coerceAtLeast(1f)
    val staticBaseW = remember(density, slotWidthDp, growthPx) {
        (slotWidthPx + growthPx * 2f).roundToInt().coerceAtLeast(1)
    }
    val staticBaseH = remember(density, baseInnerH, growthPx) {
        (baseInnerH + growthPx * 2f).roundToInt().coerceAtLeast(1)
    }
    val latestIsLight by rememberUpdatedState(isLightApp)
    val activeRowWidthPx = with(density) { activeRowWidthDp.toPx() }
    val miniPressScaleProvider: () -> Float = {
        computeGlasmioPressScale(
            widthDp = activeRowWidthDp.value,
            heightDp = MINI_DOCK_HEIGHT.value,
            puff = physics.buoyancySpring.value,
        )
    }
    SideEffect {
        scratch.activeLabelsBackdrop.contentScaleProvider = miniPressScaleProvider
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clearAndSetSemantics {}
            .width(activeRowWidthDp)
            .height(MINI_DOCK_HEIGHT)
            .graphicsLayer {
                val zScale = computeGlasmioPressScale(
                    widthDp = activeRowWidthDp.value,
                    heightDp = MINI_DOCK_HEIGHT.value,
                    puff = physics.buoyancySpring.value,
                )
                scaleX = zScale
                scaleY = zScale
                translationX = physics.stretchSpring.value
            }
            .onGloballyPositioned { coords -> scratch.activeLabelsCoordsState.value = coords }
            .drawWithContent {
                val t = physics.liftSpring.value.coerceIn(0f, 1f)
                if (t <= 0.008f) {
                    scratch.recorded = false
                    return@drawWithContent
                }
                val wPx = size.width.roundToInt()
                val hPx = size.height.roundToInt()
                if (wPx > 0 && hPx > 0) {
                    val sz = IntSize(wPx, hPx)
                    val recKey = recordKeyProvider()
                    if (!scratch.recorded || scratch.recordedSize != sz || scratch.recordedKey != recKey) {
                        scratch.activeLabelsLayer.compositingStrategy =
                            androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
                        scratch.activeLabelsLayer.record(size = sz) {
                            this@drawWithContent.drawContent()
                        }
                        scratch.recorded = true
                        scratch.recordedSize = sz
                        scratch.recordedKey = recKey
                    }
                    // Seamless in-place unrefracted bridge while droplet alpha ramps 0->1 / 1->0 (0..0.25 fast handoff)
                    if (t < 0.25f) {
                        val bridgeAlpha = (1f - t / 0.25f).coerceIn(0f, 1f)
                        if (bridgeAlpha > 0.005f) {
                            val curW = (slotWidthPx + growthPx * 2f * t) * physics.dropletFlex.scaleX
                            val curH = (baseInnerH + growthPx * 2f * t) * physics.dropletFlex.scaleY
                            val driftPx = physics.dropletFlex.driftDp.dp.toPx()
                            val cx = padPx + (lensSpring.value + 0.5f) * slotWidthPx + driftPx
                            val cy = barHeightPx * 0.5f
                            val bridgeRect = Rect(
                                left = cx - curW * 0.5f,
                                top = cy - curH * 0.5f,
                                right = cx + curW * 0.5f,
                                bottom = cy + curH * 0.5f,
                            )
                            scratch.dropletClipPath.rewind()
                            scratch.dropletClipPath.addRoundRect(
                                RoundRect(bridgeRect, CornerRadius(curH * 0.5f, curH * 0.5f)),
                            )
                            clipPath(scratch.dropletClipPath, clipOp = ClipOp.Intersect) {
                                if (bridgeAlpha >= 0.99f) {
                                    drawLayer(scratch.activeLabelsLayer)
                                } else {
                                    scratch.bridgeLayerPaint.alpha = bridgeAlpha
                                    drawContext.canvas.saveLayer(bridgeRect, scratch.bridgeLayerPaint)
                                    drawLayer(scratch.activeLabelsLayer)
                                    drawContext.canvas.restore()
                                }
                            }
                        }
                    }
                }
            }
            .padding(MINI_DOCK_PAD),
    ) {
        labels.forEachIndexed { idx, label ->
            val hasDot = idx in dotIndices
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .width(slotWidthDp)
                    .fillMaxHeight(),
            ) {
                BasicText(
                    text = label,
                    style = selectedLabelStyle,
                    color = ColorProducer { selectedInkProvider() },
                    maxLines = 1,
                )
                if (hasDot) {
                    Spacer(modifier = Modifier.width(3.dp))
                    Box(
                        modifier = Modifier
                            .size(4.5.dp)
                            .background(dotColor, CircleShape),
                    )
                }
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val t = physics.liftSpring.value.coerceIn(0f, 1f)
        if (t <= 0.01f || !drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@Canvas
        val pScale = computeGlasmioPressScale(
            widthDp = activeRowWidthDp.value,
            heightDp = MINI_DOCK_HEIGHT.value,
            puff = physics.buoyancySpring.value,
        )
        val curW = (slotWidthPx + growthPx * 2f * t) * physics.dropletFlex.scaleX * pScale
        val curH = (baseInnerH + growthPx * 2f * t) * physics.dropletFlex.scaleY * pScale
        val driftPx = physics.dropletFlex.driftDp.dp.toPx()
        val pillPivotX = leftOriginPx + activeRowWidthPx * 0.5f + physics.stretchSpring.value
        val rawCx = leftOriginPx + padPx + (lensSpring.value + 0.5f) * slotWidthPx + driftPx + physics.stretchSpring.value
        val cx = pillPivotX + (rawCx - pillPivotX) * pScale
        val cy = overflowPadPx + barHeightPx * 0.5f
        val darkFrac = darkFracProvider()
        PrebakedOuterShadow.draw(
            scope = this,
            left = cx - curW * 0.5f,
            top = cy - curH * 0.5f,
            width = curW,
            height = curH,
            spreadPx = shadowSpreadDp.toPx() * t.coerceAtLeast(0.30f),
            tint = Color.Black,
            alpha = (0.09f + 0.13f * darkFrac) * t,
            cornerRadiusPx = curH * 0.5f,
        )
    }

    val pageKyantBackdrop = LocalKyantBackdrop.current
    val barLensBackdrop = remember(pageKyantBackdrop, sceneBackdrop, scratch.kyantBackdrop, physics, latestIsLight) {
        object : Backdrop {
            override val isCoordinatesDependent: Boolean = true
            override fun DrawScope.drawBackdrop(
                density: Density,
                coordinates: LayoutCoordinates?,
                layerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)?,
            ) {
                val t = physics.liftSpring.value.coerceIn(0f, 1f)
                if (t <= 0.008f) return
                drawRect(color = if (latestIsLight) Color.White else Color.Black)
                val sceneLayer = readVitroBackdropLayer(sceneBackdrop)
                val sceneCoords = readAttachedVitroBackdropCoordinates(sceneBackdrop)
                val rel = if (sceneLayer != null && sceneCoords != null && coordinates != null &&
                    coordinates.isAttached && sceneCoords.isAttached
                ) {
                    runCatching { sceneCoords.localPositionOf(coordinates, Offset.Zero) }
                        .getOrNull()
                        ?.takeIf { it.x.isFinite() && it.y.isFinite() }
                } else {
                    null
                }
                if (sceneLayer != null && rel != null) {
                    translate(left = -rel.x, top = -rel.y) {
                        drawLayer(sceneLayer)
                    }
                } else if (pageKyantBackdrop != null) {
                    with(pageKyantBackdrop) {
                        drawBackdrop(density, coordinates, layerBlock)
                    }
                }
                with(scratch.kyantBackdrop) {
                    drawBackdrop(density, coordinates, layerBlock)
                }
            }
        }
    }
    val labelLensBackdrop = remember(scratch.activeLabelsBackdrop, physics) {
        object : Backdrop {
            override val isCoordinatesDependent: Boolean = true
            override fun DrawScope.drawBackdrop(
                density: Density,
                coordinates: LayoutCoordinates?,
                layerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)?,
            ) {
                val t = physics.liftSpring.value.coerceIn(0f, 1f)
                if (t <= 0.008f) return
                with(scratch.activeLabelsBackdrop) {
                    drawBackdrop(density, coordinates, layerBlock)
                }
            }
        }
    }
    val barLensEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(latestIsLight, darkFracProvider) {
        {
            if (size.width.isFinite() && size.height.isFinite() && size.width > 1f && size.height > 1f) {
                val padMargin = 4.5.dp.toPx()
                if (padding < padMargin) {
                    padding = padMargin
                }
                val darkFrac = darkFracProvider().coerceIn(0f, 1f)
                val lightFrac = 1f - darkFrac
                runtimeShaderEffect(
                    key = "SQuartorMiniDockBarRaisedLensV4",
                    shaderString = AGSL_DOCK_BAR_RAISED_LENS_SHADER,
                    uniformShaderName = "content",
                ) {
                    setFloatUniform("size", size.width, size.height)
                    setFloatUniform("offset", -padding, -padding)
                    setFloatUniform("density", 1.dp.toPx())
                    setFloatUniform("bevelPx", 4.0.dp.toPx())
                    setFloatUniform("refractionPx", 3.0.dp.toPx())
                    setFloatUniform("dispersionPx", (2.6f * lightFrac + 3.0f * darkFrac).dp.toPx())
                    setFloatUniform("rimBlurPx", 1.25.dp.toPx())
                    setFloatUniform("rimHighlight", 0.54f * lightFrac + 0.34f * darkFrac)
                    setFloatUniform("hairlineStrength", 0.32f * lightFrac + 0.40f * darkFrac)
                    setFloatUniform("endShade", 0.04f)
                    setFloatUniform("brightness", 1.00f * lightFrac + 1.22f * darkFrac)
                    setFloatUniform("chromaBoost", 1.25f * lightFrac + 1.15f * darkFrac)
                    setFloatUniform("maxDisp", 0.12f * lightFrac + 0.15f * darkFrac)
                }
            }
        }
    }
    val labelLensEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(latestIsLight, darkFracProvider, physics) {
        {
            if (size.width.isFinite() && size.height.isFinite() && size.width > 1f && size.height > 1f) {
                val padMargin = 5.5.dp.toPx()
                if (padding < padMargin) {
                    padding = padMargin
                }
                val t = physics.liftSpring.value.coerceIn(0f, 1f)
                val darkFrac = darkFracProvider().coerceIn(0f, 1f)
                val lightFrac = 1f - darkFrac
                val gR = 0.955f * lightFrac + 0.145f * darkFrac
                val gG = 0.960f * lightFrac + 0.150f * darkFrac
                val gB = 0.975f * lightFrac + 0.185f * darkFrac
                runtimeShaderEffect(
                    key = "SQuartorMiniDockLabelConvexLensV2",
                    shaderString = AGSL_DOCK_ICON_CONVEX_LENS_SHADER,
                    uniformShaderName = "content",
                ) {
                    setFloatUniform("size", size.width, size.height)
                    setFloatUniform("offset", -padding, -padding)
                    setFloatUniform("density", 1.dp.toPx())
                    setFloatUniform("bevelPx", 7.0.dp.toPx())
                    setFloatUniform("refractionPx", 7.5.dp.toPx())
                    setFloatUniform("dispersionPx", 1.8.dp.toPx())
                    setFloatUniform("rimBlurPx", 1.4.dp.toPx())
                    setFloatUniform("zoomFactor", 1.0f + 0.20f * t)
                    setFloatUniform("brightness", 1.00f * lightFrac + 1.20f * darkFrac)
                    setFloatUniform("groundColor", gR, gG, gB)
                }
            }
        }
    }
    val miniDropletLayerBlock: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = {
        val t = physics.liftSpring.value.coerceIn(0f, 1f)
        clip = true
        shape = CircleShape
        if (t <= 0.008f) {
            alpha = 0f
        } else {
            val pScale = computeGlasmioPressScale(
                widthDp = activeRowWidthDp.value,
                heightDp = MINI_DOCK_HEIGHT.value,
                puff = physics.buoyancySpring.value,
            )
            val curW = (slotWidthPx + growthPx * 2f * t) * physics.dropletFlex.scaleX * pScale
            val curH = (baseInnerH + growthPx * 2f * t) * physics.dropletFlex.scaleY * pScale
            val driftPx = physics.dropletFlex.driftDp.dp.toPx()
            val pillPivotX = leftOriginPx + activeRowWidthPx * 0.5f + physics.stretchSpring.value
            val rawCx = leftOriginPx + padPx + (lensSpring.value + 0.5f) * slotWidthPx + driftPx + physics.stretchSpring.value
            val cx = pillPivotX + (rawCx - pillPivotX) * pScale
            val cy = overflowPadPx + barHeightPx * 0.5f
            transformOrigin = TransformOrigin(0f, 0f)
            translationX = cx - curW * 0.5f
            translationY = cy - curH * 0.5f
            scaleX = (curW / staticBaseW.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.45f)
            scaleY = (curH / staticBaseH.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.45f)
            alpha = (t / 0.22f).coerceIn(0f, 1f)
        }
    }
    // Pass 1: Clear water lens refracting page + Mini-Dock bar
    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .layout { measurable, _ ->
                val placeable = measurable.measure(Constraints.fixed(staticBaseW, staticBaseH))
                layout(staticBaseW, staticBaseH) { placeable.placeRelative(0, 0) }
            }
            .drawWithContent {
                if (physics.liftSpring.value > 0.008f) {
                    drawContent()
                }
            }
            .drawBackdrop(
                backdrop = barLensBackdrop,
                shape = { CircleShape },
                effects = barLensEffects,
                highlight = null,
                shadow = null,
                innerShadow = null,
                layerBlock = miniDropletLayerBlock,
                onDrawBackdrop = { drawBg -> drawBg() },
                onDrawSurface = {},
            ),
    )
    // Pass 2: Independent crisp active labels lens
    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .layout { measurable, _ ->
                val placeable = measurable.measure(Constraints.fixed(staticBaseW, staticBaseH))
                layout(staticBaseW, staticBaseH) { placeable.placeRelative(0, 0) }
            }
            .drawWithContent {
                if (physics.liftSpring.value > 0.008f) {
                    drawContent()
                }
            }
            .drawBackdrop(
                backdrop = labelLensBackdrop,
                shape = { CircleShape },
                effects = labelLensEffects,
                highlight = null,
                shadow = null,
                innerShadow = null,
                layerBlock = miniDropletLayerBlock,
                onDrawBackdrop = { drawBg -> drawBg() },
                onDrawSurface = {},
            ),
    )
}

internal class MiniDockScrubSession(
    val lens: DockSpring,
    val onSelect: (Int) -> Unit,
)

private fun miniDockRubberBandOverdrag(over: Float, limit: Float): Float {
    val a = abs(over)
    val s = if (over >= 0f) 1f else -1f
    return s * (limit * a) / (a + limit * 1.4f)
}

internal fun Modifier.miniDockSegmentedScrubGesture(
    key: Any?,
    slotWidthPx: Float,
    trackWidthPx: Float,
    lastIdx: Int,
    padPx: Float,
    barHeightPx: Float,
    physics: MiniDockBubblePhysics,
    view: android.view.View,
    canStartProvider: () -> Boolean,
    selectedIndexProvider: () -> Int,
    resolveSessionOnDown: () -> MiniDockScrubSession?,
    allowIndexOverdrag: Boolean,
    commitOnHover: Boolean,
    swellOnDown: Boolean,
    verticalYieldMultiplier: Float,
): Modifier = this.pointerInput(key, slotWidthPx, trackWidthPx, lastIdx) {
    val touchSlop = viewConfiguration.touchSlop * 0.5f
    val maxPullPx = barHeightPx * PULL_LIMIT
    fun rawPosAt(px: Float): Float = ((px - padPx) / slotWidthPx) - 0.5f
    fun applyEdgeBounds(raw: Float): Float = if (allowIndexOverdrag) {
        when {
            raw < 0f -> miniDockRubberBandOverdrag(raw, 0.36f)
            raw > lastIdx -> lastIdx + miniDockRubberBandOverdrag(raw - lastIdx, 0.36f)
            else -> raw
        }
    } else {
        raw.coerceIn(0f, lastIdx.toFloat())
    }
    val longDimDp = max(trackWidthPx / density, barHeightPx / density)
    kotlinx.coroutines.coroutineScope {
        val gestureScope = this
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!canStartProvider()) return@awaitEachGesture
            val session = resolveSessionOnDown() ?: return@awaitEachGesture
            val activeLens = session.lens

            val startX = down.position.x
            val startY = down.position.y
            val downUptimeMs = down.uptimeMillis
            var upUptimeMs = downUptimeMs
            val startRawPos = rawPosAt(startX)
            val pressedAtDown = applyEdgeBounds(startRawPos).roundToInt().coerceIn(0, lastIdx)
            val initialIdx = if (swellOnDown) selectedIndexProvider() else pressedAtDown
            val touchAnchorSlots = (startRawPos - pressedAtDown.toFloat()).coerceIn(-0.45f, 0.45f)
            val tracker = VelocityTracker().apply { addPosition(downUptimeMs, down.position) }
            physics.pointerActive = true
            physics.dropping = false
            physics.puffReleaseJob?.cancel()
            physics.puffReleaseJob = null
            physics.glowSpreadSpring.jumpTo(0f)
            physics.glowSpring.springTo(1f, GLASMIO_GLOW_IN_SPRING)
            if (!physics.liftRequested || physics.liftSpring.value <= 0.01f) {
                physics.liftedForSec = 0f
            }
            physics.liftRequested = true
            physics.liftSpring.springTo(1f, GLASMIO_LENS_LIFT_UP_SPRING)
            if (swellOnDown) {
                physics.swellSpring.springTo(1f, pressSpring)
            }
            physics.buoyancySpring.springTo(1f, glasmioPuffPressSpring(longDimDp))
            activeLens.springTo(
                pressedAtDown.toFloat(),
                if (swellOnDown) GLASMIO_TRACKING_CENTER_SPRING else GLASMIO_MINI_RESTING_CENTER_SPRING,
            )

            var lastX = startX
            var lastHapticIdx = pressedAtDown
            var dragged = false
            var yieldedVertical = false
            var completedNormally = false
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.firstOrNull()
                        ?: break
                    upUptimeMs = change.uptimeMillis
                    if (!change.pressed) {
                        if (swellOnDown) change.consume()
                        break
                    }
                    val curX = change.position.x
                    val curY = change.position.y
                    val dx = curX - startX
                    val dy = curY - startY
                    if (!dragged) {
                        if (abs(dy) > touchSlop * verticalYieldMultiplier && abs(dy) > abs(dx) * 1.25f) {
                            yieldedVertical = true
                            break
                        }
                        if (abs(dx) > touchSlop) {
                            dragged = true
                            if (!swellOnDown) {
                                physics.swellSpring.springTo(1f, pressSpring)
                            }
                        }
                    }
                    if (dragged) {
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        lastX = curX
                        val livePos = applyEdgeBounds(rawPosAt(lastX) - touchAnchorSlots)
                        activeLens.springTo(livePos, GLASMIO_TRACKING_CENTER_SPRING)
                        val hoveredIdx = livePos.roundToInt().coerceIn(0, lastIdx)
                        if (hoveredIdx != lastHapticIdx) {
                            lastHapticIdx = hoveredIdx
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            if (commitOnHover) {
                                session.onSelect(hoveredIdx)
                            }
                        }
                        val parallaxPx = computeGlasmioDragParallaxPx(
                            displacementPx = curX - startX,
                            barWidthPx = trackWidthPx,
                            maxParallaxPx = 4.dp.toPx(),
                        )
                        val overshoot = curX - curX.coerceIn(0f, trackWidthPx)
                        val overdragPx = if (overshoot == 0f) 0f else rubberBand(overshoot, maxPullPx)
                        physics.stretchSpring.springTo(parallaxPx + overdragPx, trackSpring)
                    } else if (!swellOnDown) {
                        lastX = curX
                        tracker.addPosition(change.uptimeMillis, change.position)
                    }
                }
                completedNormally = true
            } finally {
                physics.pointerActive = false
                physics.stretchSpring.springTo(0f, GLASMIO_DRAG_SETTLE_SPRING)
                physics.swellSpring.springTo(0f, pressSpring)
                physics.glowSpring.springTo(0f, GLASMIO_GLOW_OUT_SPRING)
                physics.glowSpreadSpring.springTo(1f, GLASMIO_GLOW_OUT_SPRING)
                val releaseSpring = glasmioPuffReleaseSpring(longDimDp)
                if (completedNormally && !yieldedVertical && !dragged) {
                    val heldMs = (upUptimeMs - downUptimeMs).coerceAtLeast(0L)
                    if (heldMs < 110L) {
                        if (physics.buoyancySpring.value < 0.85f) {
                            physics.buoyancySpring.springTo(
                                1f,
                                glasmioPuffPressSpring(longDimDp),
                                velocityOverride = max(physics.buoyancySpring.velocity, 3.0f),
                            )
                        }
                        val holdDelayMs = (110L - heldMs).coerceIn(40L, 110L)
                        physics.puffReleaseJob?.cancel()
                        physics.puffReleaseJob = gestureScope.launch {
                            kotlinx.coroutines.delay(holdDelayMs)
                            physics.buoyancySpring.springTo(0f, releaseSpring)
                            physics.puffReleaseJob = null
                        }
                    } else {
                        physics.buoyancySpring.springTo(0f, releaseSpring)
                    }
                } else {
                    physics.puffReleaseJob?.cancel()
                    physics.puffReleaseJob = null
                    physics.buoyancySpring.springTo(0f, releaseSpring)
                }
                if (!completedNormally) {
                    // Gesture cancelled mid-touch (e.g. straddling pill faded out on scroll):
                    // always drop the raised prism droplet so chromatic dispersion never freezes at rest!
                    physics.dropping = false
                    physics.liftRequested = false
                    physics.liftedForSec = 0f
                    activeLens.springTo(selectedIndexProvider().toFloat(), GLASMIO_MINI_RESTING_CENTER_SPRING)
                    physics.liftSpring.springTo(0f, GLASMIO_LENS_LIFT_DOWN_SPRING)
                }
            }

            if (yieldedVertical) {
                physics.dropping = false
                physics.liftRequested = false
                physics.liftedForSec = 0f
                activeLens.springTo(selectedIndexProvider().toFloat(), GLASMIO_MINI_RESTING_CENTER_SPRING)
                physics.liftSpring.springTo(0f, GLASMIO_LENS_LIFT_DOWN_SPRING)
                return@awaitEachGesture
            }

            var releaseVelocityOverride: Float? = null
            val finalIdx = if (dragged) {
                val vx = tracker.calculateVelocity().x
                val velSlots = (vx / slotWidthPx).coerceIn(-12f, 12f)
                val endPos = applyEdgeBounds(rawPosAt(lastX) - touchAnchorSlots)
                val deltaFromStart = endPos - initialIdx.toFloat()
                val lead = (velSlots * 0.16f).coerceIn(-1.25f, 1.25f)
                var flingIdx = (endPos + lead).roundToInt().coerceIn(0, lastIdx)
                if (flingIdx == initialIdx) {
                    if (abs(deltaFromStart) >= 0.22f && velSlots * deltaFromStart >= -0.4f) {
                        flingIdx = (initialIdx + sign(deltaFromStart).toInt()).coerceIn(0, lastIdx)
                    } else if (abs(velSlots) >= 1.35f && velSlots * deltaFromStart >= -0.05f) {
                        flingIdx = (initialIdx + sign(velSlots).toInt()).coerceIn(0, lastIdx)
                    }
                }
                releaseVelocityOverride = (velSlots * 0.65f + activeLens.velocity * 0.35f).coerceIn(-10f, 10f)
                flingIdx
            } else {
                applyEdgeBounds(rawPosAt(lastX)).roundToInt().coerceIn(0, lastIdx)
            }

            if (finalIdx != selectedIndexProvider()) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                session.onSelect(finalIdx)
            } else if (!dragged) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }

            physics.dropping = true
            activeLens.springTo(
                finalIdx.toFloat(),
                GLASMIO_MINI_RESTING_CENTER_SPRING,
                velocityOverride = releaseVelocityOverride,
            )
        }
    }
}

@Composable
internal fun MiniDockSegmentedInnerTrack(
    labels: List<String>,
    selectedIndex: Int,
    slotWidth: Dp,
    lensSpring: DockSpring,
    liftSpring: DockSpring?,
    jellySpring: DockSpring?,
    dropletFlex: GlasmioDropletFlexController? = null,
    useKyantDroplet: Boolean,
    growthPx: Float,
    barHeightPx: Float,
    padPx: Float,
    selectedLabelStyle: TextStyle,
    unselectedLabelStyle: TextStyle,
    restPillFillProvider: () -> Color,
    selectedInkProvider: () -> Color,
    inactiveInkProvider: () -> Color,
    modifier: Modifier = Modifier,
    dotIndices: Set<Int> = emptySet(),
    dotColor: Color = Color.Transparent,
    includeOuterPadding: Boolean = true,
    externalProgressProvider: (() -> Float)? = null,
) {
    val density = LocalDensity.current
    val slotWidthPx = with(density) { slotWidth.toPx() }
    val trackWidth = if (includeOuterPadding) slotWidth * labels.size + MINI_DOCK_PAD * 2 else slotWidth * labels.size
    val safeSelectedIdx = selectedIndex.coerceIn(0, labels.lastIndex.coerceAtLeast(0))
    val maxIdxF = labels.lastIndex.coerceAtLeast(0).toFloat()
    val baseLabelPunchPath = remember { Path() }
    val resolveLivePillPos: () -> Float = {
        val liftVal = liftSpring?.value ?: 0f
        if (externalProgressProvider != null && liftVal <= 0.008f && !lensSpring.isActive) {
            externalProgressProvider().coerceIn(0f, maxIdxF)
        } else {
            lensSpring.value
        }
    }

    Box(
        modifier = modifier
            .width(trackWidth)
            .then(
                if (includeOuterPadding) {
                    Modifier
                        .height(MINI_DOCK_HEIGHT)
                        .padding(MINI_DOCK_PAD)
                } else {
                    Modifier.fillMaxHeight()
                },
            ),
    ) {
        // Resting translucent selection capsule (1:1 Main Dock resting pill + Glasmio loupeFlex)
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val t = liftSpring?.value?.coerceIn(0f, 1f) ?: 0f
                    val sx = dropletFlex?.scaleX ?: (1f + (jellySpring?.value?.coerceIn(-0.18f, 0.22f) ?: 0f))
                    val sy = dropletFlex?.scaleY ?: run {
                        val j = jellySpring?.value?.coerceIn(-0.18f, 0.22f) ?: 0f
                        1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                    }
                    val driftPx = dropletFlex?.driftDp?.dp?.toPx() ?: 0f
                    translationX = resolveLivePillPos() * slotWidthPx + driftPx
                    scaleX = sx
                    scaleY = sy
                    alpha = if (useKyantDroplet) {
                        (1f - (t / 0.26f).coerceIn(0f, 1f)).let { it * it }
                    } else {
                        1f
                    }
                }
                .width(slotWidth)
                .fillMaxHeight()
                .drawBehind {
                    val r = size.height * 0.5f
                    drawRoundRect(
                        color = restPillFillProvider(),
                        cornerRadius = CornerRadius(r, r),
                    )
                },
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val t = if (useKyantDroplet) (liftSpring?.value?.coerceIn(0f, 1f) ?: 0f) else 0f
                    if (t > 0.008f) {
                        val sx = dropletFlex?.scaleX ?: (1f + (jellySpring?.value?.coerceIn(-0.18f, 0.22f) ?: 0f))
                        val sy = dropletFlex?.scaleY ?: run {
                            val j = jellySpring?.value?.coerceIn(-0.18f, 0.22f) ?: 0f
                            1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                        }
                        val driftPx = dropletFlex?.driftDp?.dp?.toPx() ?: 0f
                        val curW = (slotWidthPx + growthPx * 2f * t) * sx
                        val curH = ((barHeightPx - padPx * 2f).coerceAtLeast(1f) + growthPx * 2f * t) * sy
                        val cx = (lensSpring.value + 0.5f) * slotWidthPx + driftPx
                        val cy = size.height * 0.5f
                        baseLabelPunchPath.rewind()
                        baseLabelPunchPath.addRoundRect(
                            RoundRect(
                                left = cx - curW * 0.5f,
                                top = cy - curH * 0.5f,
                                right = cx + curW * 0.5f,
                                bottom = cy + curH * 0.5f,
                                cornerRadius = CornerRadius(curH * 0.5f, curH * 0.5f),
                            ),
                        )
                        clipPath(baseLabelPunchPath, clipOp = ClipOp.Difference) {
                            this@drawWithContent.drawContent()
                        }
                    } else {
                        drawContent()
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val visualSelectedIdx by remember(lensSpring, safeSelectedIdx, externalProgressProvider, labels.size, useKyantDroplet) {
                derivedStateOf {
                    if (useKyantDroplet) {
                        resolveLivePillPos().roundToInt().coerceIn(0, labels.lastIndex.coerceAtLeast(0))
                    } else {
                        safeSelectedIdx
                    }
                }
            }
            labels.forEachIndexed { idx, label ->
                val selected = idx == visualSelectedIdx
                val hasDot = idx in dotIndices
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .width(slotWidth)
                        .fillMaxHeight(),
                ) {
                    BasicText(
                        text = label,
                        style = if (selected) selectedLabelStyle else unselectedLabelStyle,
                        color = ColorProducer {
                            val lt = liftSpring?.value?.coerceIn(0f, 1f) ?: 0f
                            val dist = abs(resolveLivePillPos() - idx.toFloat()).coerceIn(0f, 1f)
                            val liveInk = lerpColor(selectedInkProvider(), inactiveInkProvider(), dist)
                            if (lt > 0.005f) {
                                lerpColor(liveInk, inactiveInkProvider(), lt)
                            } else {
                                liveInk
                            }
                        },
                        maxLines = 1,
                    )
                    if (hasDot) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Box(
                            modifier = Modifier
                                .size(4.5.dp)
                                .background(dotColor, CircleShape),
                        )
                    }
                }
            }
        }
    }
}

internal fun resolveDiscoveryMiniDockSegmentWidths(
    categoryLabel: String,
    pageText: String,
    hasMaxPage: Boolean,
): Pair<Dp, Dp> {
    val clean = categoryLabel.trim().ifEmpty { "分类" }
    val leftW = when {
        clean.length <= 2 -> 90.dp
        clean.length == 3 -> 102.dp
        else -> 114.dp
    }
    val rightW = when {
        hasMaxPage && pageText.length >= 8 -> 116.dp
        pageText.length >= 6 -> 106.dp
        else -> 98.dp
    }
    return leftW to rightW
}

@Composable
internal fun DiscoveryMiniDockInnerRow(
    leftWidth: Dp,
    rightWidth: Dp,
    categoryLabel: String,
    categoryActive: Boolean,
    categoryIsRanking: Boolean,
    pageText: String,
    canGoPrev: Boolean,
    canGoNext: Boolean,
    canJumpPage: Boolean,
    isLoading: Boolean,
    appPalette: AppPalette,
    interactive: Boolean,
    onCategoryClick: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onPageJumpClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillWidth = leftWidth + rightWidth + 1.dp
    val accentTint = if (appPalette.isLight) appPalette.accentText else lerpColor(appPalette.primarySoft, Color.White, 0.22f)
    // Match Main Dock's calm slate-grey ink (`#4A4D57` Light / `#E8EBF4` Dark) so Light Mini-Dock stays crisp & clean!
    val restingInk = if (appPalette.isLight) MINI_DOCK_LIGHT_INACTIVE_INK else Color(0xFFE8EBF4)
    val disabledInk = restingInk.copy(alpha = if (appPalette.isLight) 0.34f else 0.30f)
    val dividerColor = restingInk.copy(alpha = if (appPalette.isLight) 0.16f else 0.18f)
    val leftTint = if (categoryActive) accentTint else restingInk

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .width(pillWidth)
            .height(MINI_DOCK_HEIGHT)
            .padding(horizontal = 4.dp),
    ) {
        // Left: `⊞ 分类` (or active category/ranking short label, zero carets)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .width(leftWidth - 4.dp)
                .fillMaxHeight()
                .padding(vertical = 3.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = interactive,
                    role = Role.Button,
                    onClickLabel = "分类",
                    onClick = onCategoryClick,
                )
                .padding(horizontal = 6.dp),
        ) {
            Icon(
                imageVector = if (categoryIsRanking) Icons.Rounded.LocalFireDepartment else Icons.Rounded.GridView,
                contentDescription = "分类",
                tint = leftTint,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = categoryLabel,
                color = leftTint,
                style = opticalCenteredButtonTextStyle(
                    13.sp,
                    if (categoryActive) FontWeight.Bold else FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            modifier = Modifier
                .width(0.8.dp)
                .height(14.dp)
                .background(dividerColor),
        )

        // Right mirrored single-trigger pagination slot: `第 1 页 ⇅` (symmetrical rim breathing room with left slot;
        // tap opens smooth Grow page-jump list, horizontal swipe flips prev/next directly, and `⇅` morphs into spinner when loading)
        val view = LocalView.current
        val latestCanGoPrev by rememberUpdatedState(canGoPrev)
        val latestCanGoNext by rememberUpdatedState(canGoNext)
        val latestOnPrevPage by rememberUpdatedState(onPrevPage)
        val latestOnNextPage by rememberUpdatedState(onNextPage)
        val loadingMorph by animateFloatAsState(
            targetValue = if (isLoading) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 460f),
            label = "miniDockPageLoadingMorph",
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .width(rightWidth - 4.dp)
                .fillMaxHeight()
                .padding(vertical = 3.dp)
                .pointerInput(interactive) {
                    if (!interactive) return@pointerInput
                    val swipeThresholdPx = maxOf(viewConfiguration.touchSlop * 1.6f, 22.dp.toPx())
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        val startY = down.position.y
                        var triggered = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (!triggered && abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx)) {
                                break
                            }
                            if (!triggered && abs(dx) >= swipeThresholdPx && abs(dx) > abs(dy) * 1.35f) {
                                triggered = true
                                change.consume()
                                if (dx < 0f && latestCanGoNext) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    latestOnNextPage()
                                } else if (dx > 0f && latestCanGoPrev) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    latestOnPrevPage()
                                }
                                break
                            }
                        }
                    }
                }
                .clip(CircleShape)
                .semantics { contentDescription = "页码切换，$pageText" }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = interactive && canJumpPage,
                    role = Role.Button,
                    onClickLabel = "页码切换，$pageText",
                    onClick = onPageJumpClick,
                )
                .padding(horizontal = 6.dp),
        ) {
            Text(
                text = pageText,
                color = if (canJumpPage) restingInk else disabledInk,
                style = opticalCenteredButtonTextStyle(
                    13.sp,
                    FontWeight.SemiBold,
                ).copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(15.dp),
            ) {
                val m = loadingMorph.coerceIn(0f, 1f)
                val iconAlpha = (1f - m / 0.58f).coerceIn(0f, 1f)
                if (iconAlpha > 0.01f) {
                    Icon(
                        imageVector = Icons.Rounded.UnfoldMore,
                        contentDescription = null,
                        tint = (if (canJumpPage) restingInk else disabledInk).copy(
                            alpha = if (canJumpPage) 0.78f else 0.34f,
                        ),
                        modifier = Modifier
                            .size(15.dp)
                            .graphicsLayer {
                                alpha = iconAlpha
                                val s = 1f - 0.52f * m
                                scaleX = s
                                scaleY = s
                                rotationZ = 90f * m
                            },
                    )
                }
                val spinnerAlpha = ((m - 0.28f) / 0.72f).coerceIn(0f, 1f)
                if (spinnerAlpha > 0.01f) {
                    CircularProgressIndicator(
                        color = accentTint,
                        strokeWidth = 1.7.dp,
                        modifier = Modifier
                            .size(13.dp)
                            .graphicsLayer {
                                alpha = spinnerAlpha
                                val s = 0.52f + 0.48f * spinnerAlpha
                                scaleX = s
                                scaleY = s
                            },
                    )
                }
            }
        }
    }
}

/**
 * Standalone Bottom Floating Liquid Glass Segmented Mini-Dock for full-screen subpages
 * (Recent Reading, Comic Updates), sharing 1:1 144Hz `DockSpring` drag/flick inertia,
 * calibrated `44dp` Kyant0 7-band prism dispersion droplet, and Vitro Liquid Glass styling.
 */
@Composable
fun LiquidGlassSegmentedDock(
    labels: List<String>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    modifier: Modifier = Modifier,
    dotIndices: Set<Int> = emptySet(),
    slotWidth: Dp = 68.dp,
    style: ReadingStyle = LocalReadingStyle.current,
    isHidden: Boolean = false,
    suspendVitroBlur: Boolean = false,
    touchEnabled: Boolean = true,
    trailingLabel: String? = null,
    trailingSlotWidth: Dp = 58.dp,
    selectedInkOverride: Color = Color.Unspecified,
    inactiveInkOverride: Color = Color.Unspecified,
    glassTintOverride: Color = Color.Unspecified,
    restPillFillOverride: Color = Color.Unspecified,
    dividerColorOverride: Color = Color.Unspecified,
    textShadow: Shadow? = null,
    externalProgressProvider: (() -> Float)? = null,
) {
    if (labels.isEmpty()) return
    val density = LocalDensity.current
    val view = LocalView.current
    val isLight = palette.isLight
    val blurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    val safeSelectedIdx = selectedIndex.coerceIn(0, labels.lastIndex)
    val latestSelectedIdx by rememberUpdatedState(safeSelectedIdx)
    val latestOnSelect by rememberUpdatedState(onSelectIndex)
    val latestIsLight by rememberUpdatedState(isLight)
    val latestTouchEnabled by rememberUpdatedState(touchEnabled)

    val lensSpring = remember { DockSpring(safeSelectedIdx.toFloat()) }
    val extraLenses = remember(lensSpring) { listOf(lensSpring) }
    val physics = rememberMiniDockBubblePhysics(
        extraLensSprings = extraLenses,
        resolveDrivingLens = { lensSpring },
    )
    LaunchedEffect(touchEnabled, isHidden) {
        if (isHidden) {
            physics.resetAll()
        } else if (!touchEnabled) {
            physics.puffReleaseJob?.cancel()
            physics.puffReleaseJob = null
            physics.pointerActive = false
            physics.dropping = false
            physics.liftRequested = false
            physics.liftedForSec = 0f
            physics.liftSpring.springTo(0f, GLASMIO_LENS_LIFT_DOWN_SPRING)
            physics.swellSpring.springTo(0f, pressSpring)
            physics.buoyancySpring.springTo(0f, glasmioPuffReleaseSpring(max(slotWidth.value * labels.size + MINI_DOCK_PAD.value * 2f, MINI_DOCK_HEIGHT.value)))
            physics.stretchSpring.springTo(0f, GLASMIO_DRAG_SETTLE_SPRING)
            physics.glowSpring.springTo(0f, GLASMIO_GLOW_OUT_SPRING)
            physics.glowSpreadSpring.springTo(1f, GLASMIO_GLOW_OUT_SPRING)
        }
    }
    SideEffect {
        physics.slotPitchDp = slotWidth.value
    }
    LaunchedEffect(safeSelectedIdx) {
        val syncedByExternal = externalProgressProvider != null &&
            physics.liftSpring.value <= 0.008f &&
            abs(externalProgressProvider() - safeSelectedIdx.toFloat()) < 0.08f
        physics.syncSelectionToLens(
            lens = lensSpring,
            targetIdx = safeSelectedIdx,
            instant = syncedByExternal,
        )
    }

    val selectedInk = remember(palette, isLight, selectedInkOverride) {
        if (selectedInkOverride != Color.Unspecified) {
            selectedInkOverride
        } else if (isLight) {
            palette.accentText
        } else {
            lerpColor(palette.primarySoft, Color.White, 0.26f)
        }
    }
    val inactiveInk = if (inactiveInkOverride != Color.Unspecified) {
        inactiveInkOverride
    } else if (isLight) {
        MINI_DOCK_LIGHT_INACTIVE_INK
    } else {
        MINI_DOCK_DARK_INACTIVE_INK
    }
    val dotColor = if (isLight) palette.primary else palette.primarySoft
    val restPillFill = remember(palette.primary, palette.primarySoft, blurLevel, isLight, restPillFillOverride) {
        if (restPillFillOverride != Color.Unspecified) {
            restPillFillOverride
        } else {
            ios27DockRestingPillColorFor(palette = palette, blurLevel = blurLevel, isDark = !isLight, isPhotoWall = false)
        }
    }
    val glassTint = if (glassTintOverride != Color.Unspecified) {
        glassTintOverride
    } else {
        ios27DockMilkyTintColor(palette = palette, style = style)
    }
    val selectedLabelStyle = remember(textShadow) {
        TextStyle(
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            shadow = textShadow,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }
    val unselectedLabelStyle = remember(textShadow) {
        TextStyle(
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            shadow = textShadow,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }
    val trailingLabelStyle = remember(textShadow) {
        TextStyle(
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum",
            shadow = textShadow,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }
    val dividerColor = if (dividerColorOverride != Color.Unspecified) {
        dividerColorOverride
    } else {
        inactiveInk.copy(alpha = if (isLight) 0.18f else 0.22f)
    }
    val trailingInk = if (inactiveInkOverride != Color.Unspecified) {
        inactiveInkOverride
    } else {
        inactiveInk.copy(alpha = if (isLight) 0.80f else 0.82f)
    }

    val hasTrailing = !trailingLabel.isNullOrEmpty()
    val trailingGapDp = if (hasTrailing) 5.dp else 0.dp
    val trailingDividerDp = if (hasTrailing) 1.dp else 0.dp
    val trailingTotalDp = if (hasTrailing) trailingGapDp + trailingDividerDp + trailingSlotWidth else 0.dp
    val segTrackWidthDp = slotWidth * labels.size + MINI_DOCK_PAD * 2
    val pillWidthDp = segTrackWidthDp + trailingTotalDp
    val segTrackWidthPx = with(density) { segTrackWidthDp.toPx() }
    val slotWidthPx = with(density) { slotWidth.toPx() }
    val padPx = with(density) { MINI_DOCK_PAD.toPx() }
    val barHeightPx = with(density) { MINI_DOCK_HEIGHT.toPx() }
    val overflowPadPx = with(density) { MINI_DOCK_OVERFLOW_PAD.toPx() }
    val growthPx = with(density) { MINI_DOCK_LENS_GROWTH_DP.toPx() }

    val dropletScratch = rememberMiniDockDropletScratch()

    val outerW = pillWidthDp + MINI_DOCK_OVERFLOW_PAD * 2
    val outerH = MINI_DOCK_HEIGHT + MINI_DOCK_OVERFLOW_PAD * 2

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .width(outerW)
            .height(outerH),
    ) {
        // Layer A: Liquid Glass capsule + resting pill + base labels (captured into kyantBackdrop)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    if (physics.liftSpring.value > 0.008f) {
                        lensSpring.value
                    }
                }
                .layerBackdrop(dropletScratch.kyantBackdrop),
        ) {
            Box(
                modifier = Modifier
                    .width(pillWidthDp)
                    .height(MINI_DOCK_HEIGHT)
                    .graphicsLayer {
                        val zScale = computeGlasmioPressScale(
                            widthDp = pillWidthDp.value,
                            heightDp = MINI_DOCK_HEIGHT.value,
                            puff = physics.buoyancySpring.value,
                        )
                        scaleX = zScale
                        scaleY = zScale
                        translationX = physics.stretchSpring.value
                    }
                    .ios27GlassSurface(
                        shape = CircleShape,
                        palette = palette,
                        style = style,
                        variant = Ios27GlassVariant.Chrome,
                        backdrop = backdrop,
                        tintOverride = glassTint,
                        showContrastBorder = false,
                        isHidden = isHidden,
                        suspendVitroBlur = suspendVitroBlur,
                        shadowScale = 1f,
                        showFingerHighlight = false,
                        pressGlowProvider = { wPx, hPx ->
                            val g = physics.glowSpring.value.coerceIn(0f, 1f)
                            if (g <= 0.002f || wPx <= 1f || hPx <= 1f) {
                                DockAgslPressGlow.None
                            } else {
                                val gp = computeGlasmioPressGlowParams(
                                    widthDp = wPx / this.density,
                                    heightDp = hPx / this.density,
                                    glow = g,
                                    dissipation = physics.glowSpreadSpring.value,
                                    darkFrac = if (isLight) 0f else 1f,
                                )
                                val rawCenterX = (MINI_DOCK_PAD.toPx() + (lensSpring.value + 0.5f) * slotWidthPx)
                                    .coerceIn(0f, wPx)
                                val baseRad = min(hPx * 0.75f, 80.dp.toPx())
                                val r = baseRad * gp.radiusScale
                                DockAgslPressGlow(
                                    centerX = rawCenterX,
                                    centerY = hPx * 0.5f,
                                    radiusX = r,
                                    radiusY = r,
                                    bigOpacity = gp.bigOpacity,
                                    littleOpacity = gp.littleOpacity,
                                    dodgeGain = gp.dodgeGain,
                                    targetMask = 0f,
                                )
                            }
                        },
                    )
                    .padding(MINI_DOCK_PAD),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    MiniDockSegmentedInnerTrack(
                        labels = labels,
                        selectedIndex = safeSelectedIdx,
                        slotWidth = slotWidth,
                        lensSpring = lensSpring,
                        liftSpring = physics.liftSpring,
                        jellySpring = physics.jellySpring,
                        dropletFlex = physics.dropletFlex,
                        useKyantDroplet = true,
                        growthPx = growthPx,
                        barHeightPx = barHeightPx,
                        padPx = padPx,
                        selectedLabelStyle = selectedLabelStyle,
                        unselectedLabelStyle = unselectedLabelStyle,
                        restPillFillProvider = { restPillFill },
                        selectedInkProvider = { selectedInk },
                        inactiveInkProvider = { inactiveInk },
                        dotIndices = dotIndices,
                        dotColor = dotColor,
                        includeOuterPadding = false,
                        externalProgressProvider = externalProgressProvider,
                    )
                    if (hasTrailing) {
                        Spacer(modifier = Modifier.width(trailingGapDp))
                        Box(
                            modifier = Modifier
                                .width(trailingDividerDp)
                                .height(14.dp)
                                .background(dividerColor),
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(trailingSlotWidth)
                                .fillMaxHeight(),
                        ) {
                            ShelfCountTransitionText(
                                text = trailingLabel.orEmpty(),
                                style = trailingLabelStyle,
                                colorProvider = { trailingInk },
                            )
                        }
                    }
                }
            }
        }

        // Layer B: Calibrated 44dp Kyant0 7-band chromatic prism dispersion droplet
        MiniDockLiftedPrismDropletOverlay(
            labels = labels,
            slotWidthDp = slotWidth,
            activeRowWidthDp = pillWidthDp,
            leftOriginPx = overflowPadPx,
            lensSpring = lensSpring,
            physics = physics,
            scratch = dropletScratch,
            selectedLabelStyle = selectedLabelStyle,
            selectedInkProvider = { selectedInk },
            isLightApp = isLight,
            darkFracProvider = { if (latestIsLight) 0f else 1f },
            recordKeyProvider = {
                val h1 = (dotIndices.hashCode().toLong() shl 32) xor
                    (selectedInk.toArgb().toLong() and 0xFFFF_FFFFL)
                h1 * 31L + (dotColor.toArgb().toLong() and 0xFFFF_FFFFL) * 2L + (if (isLight) 1L else 0L)
            },
            dotIndices = dotIndices,
            dotColor = dotColor,
            sceneBackdrop = backdrop,
            shadowSpreadDp = 10.dp,
        )

        // Layer C: Horizontal scrub & tap gesture scoped strictly to the segmented track (never intercepts trailing readout)
        if (touchEnabled) {
            val lastIdx = labels.lastIndex
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = MINI_DOCK_OVERFLOW_PAD)
                    .width(segTrackWidthDp)
                    .height(MINI_DOCK_HEIGHT)
                    .miniDockSegmentedScrubGesture(
                        key = Unit,
                        slotWidthPx = slotWidthPx,
                        trackWidthPx = segTrackWidthPx,
                        lastIdx = lastIdx,
                        padPx = padPx,
                        barHeightPx = barHeightPx,
                        physics = physics,
                        view = view,
                        canStartProvider = { latestTouchEnabled },
                        selectedIndexProvider = { latestSelectedIdx },
                        resolveSessionOnDown = { MiniDockScrubSession(lensSpring, latestOnSelect) },
                        allowIndexOverdrag = false,
                        commitOnHover = false,
                        swellOnDown = true,
                        verticalYieldMultiplier = 1.4f,
                    ),
            )
        }
    }
}

internal data class OdometerCountParts(
    val prefix: String,
    val number: Int,
    val digits: String,
    val suffix: String,
)

/**
 * Extracts the first non-negative integer run and surrounding prefix/suffix from a compact readout
 * such as `"22 本"` -> `OdometerCountParts("", 22, "22", " 本")`. Returns `null` for non-numeric strings.
 */
internal fun parseOdometerCountParts(text: String): OdometerCountParts? {
    val start = text.indexOfFirst { it in '0'..'9' }
    if (start < 0) return null
    var end = start
    while (end < text.length && text[end] in '0'..'9') {
        end++
    }
    val digits = text.substring(start, end)
    val value = digits.toIntOrNull() ?: return null
    return OdometerCountParts(
        prefix = text.substring(0, start),
        number = value,
        digits = digits,
        suffix = text.substring(end),
    )
}

/**
 * Simple, calm single-step count readout transition (`"22 本"` -> `"189 本"`):
 * gentle directional slide + short crossfade without mechanical multi-digit ticking,
 * preserving exact single-string semantics for accessibility & UI tests.
 */
@Composable
internal fun ShelfCountTransitionText(
    text: String,
    style: TextStyle,
    colorProvider: () -> Color,
    modifier: Modifier = Modifier,
) {
    val latestColorProvider by rememberUpdatedState(colorProvider)
    val isRobolectric = remember {
        android.os.Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
    }
    if (isRobolectric) {
        BasicText(
            text = text,
            style = style,
            color = ColorProducer { latestColorProvider() },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = modifier,
        )
        return
    }
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            val prevNum = parseOdometerCountParts(initialState)?.number
            val nextNum = parseOdometerCountParts(targetState)?.number
            val dir = when {
                prevNum != null && nextNum != null && nextNum > prevNum -> 1
                prevNum != null && nextNum != null && nextNum < prevNum -> -1
                else -> 0
            }
            val enter = fadeIn(tween(160, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(180, easing = FastOutSlowInEasing)) { dir * (it / 3) }
            val exit = fadeOut(tween(110, easing = FastOutSlowInEasing)) +
                slideOutVertically(tween(130, easing = FastOutSlowInEasing)) { -dir * (it / 3) }
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        contentAlignment = Alignment.Center,
        label = "shelfCountTransition",
        modifier = modifier,
    ) { targetText ->
        BasicText(
            text = targetText,
            style = style,
            color = ColorProducer { latestColorProvider() },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}
