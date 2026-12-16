package com.squartor.reader.ui.screens

import androidx.compose.ui.semantics.clearAndSetSemantics
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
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
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.AGSL_KYANT_DOCK_PRISM_DISPERSION_SHADER
import com.squartor.reader.ui.glass.DockActiveIconsBackdrop
import com.squartor.reader.ui.glass.DockSpring
import com.squartor.reader.ui.glass.DockSpringLoopState
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.JELLY_BRAKE
import com.squartor.reader.ui.glass.JELLY_SPEED
import com.squartor.reader.ui.glass.JELLY_SQUASH
import com.squartor.reader.ui.glass.JELLY_STRETCH
import com.squartor.reader.ui.glass.LIFT_RELEASE
import com.squartor.reader.ui.glass.LIFT_SNAP
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.PULL_LIMIT
import com.squartor.reader.ui.glass.followSpring
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27DockMilkyTintColor
import com.squartor.reader.ui.glass.ios27DockRestingPillColorFor
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.jellySpring
import com.squartor.reader.ui.glass.liftDownSpring
import com.squartor.reader.ui.glass.liftUpSpring
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.pressSpring
import com.squartor.reader.ui.glass.rubberBand
import com.squartor.reader.ui.glass.saturate
import com.squartor.reader.ui.glass.trackSpring
import com.squartor.reader.ui.glass.travelSpring
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

internal class MiniDockBubblePhysics(
    val liftSpring: DockSpring = DockSpring(0f),
    val swellSpring: DockSpring = DockSpring(0f),
    val buoyancySpring: DockSpring = DockSpring(0f),
    val stretchSpring: DockSpring = DockSpring(0f),
    val jellySpring: DockSpring = DockSpring(0f),
) {
    var pointerActive: Boolean = false
    var dropping: Boolean = false

    fun resetAll() {
        pointerActive = false
        dropping = false
        liftSpring.jumpTo(0f)
        swellSpring.jumpTo(0f)
        buoyancySpring.jumpTo(0f)
        stretchSpring.jumpTo(0f)
        jellySpring.jumpTo(0f)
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
            } else {
                onStartTravel()
                dropping = true
                liftSpring.springTo(1f, liftUpSpring)
                lens.springTo(targetIdx.toFloat(), travelSpring)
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

                val drivingLens = latestResolveDriving.value()
                if (drivingLens != null && (drivingLens.isActive || physics.jellySpring.isActive)) {
                    val v = drivingLens.velocity
                    val braking = max(0f, -drivingLens.acceleration * sign(v))
                    val jellyTarget = JELLY_STRETCH * saturate(abs(v) / JELLY_SPEED) -
                        JELLY_SQUASH * saturate(braking / JELLY_BRAKE)
                    if (abs(jellyTarget - physics.jellySpring.target) > 0.001f) {
                        physics.jellySpring.springTo(jellyTarget, jellySpring)
                    }
                } else if (abs(physics.jellySpring.target) > 0.001f) {
                    physics.jellySpring.springTo(0f, jellySpring)
                }

                if (physics.dropping && !physics.pointerActive && physics.liftSpring.value >= LIFT_SNAP) {
                    val arrived = drivingLens == null || abs(drivingLens.target - drivingLens.value) <= LIFT_RELEASE
                    if (arrived) {
                        physics.dropping = false
                        physics.liftSpring.springTo(0f, liftDownSpring)
                    }
                }

                val anyActive = anyLensActive ||
                    physics.liftSpring.isActive ||
                    physics.swellSpring.isActive ||
                    physics.buoyancySpring.isActive ||
                    physics.stretchSpring.isActive ||
                    physics.jellySpring.isActive ||
                    (physics.dropping && physics.liftSpring.value > 0.001f)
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
        }
    }
    return physics
}

internal class MiniDockDropletScratch(
    val kyantBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop,
    val activeLabelsLayer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    val activeLabelsCoordsState: MutableState<LayoutCoordinates?>,
    val activeLabelsBackdrop: Backdrop,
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
) {
    val density = LocalDensity.current
    val slotWidthPx = with(density) { slotWidthDp.toPx() }
    val padPx = with(density) { MINI_DOCK_PAD.toPx() }
    val barHeightPx = with(density) { MINI_DOCK_HEIGHT.toPx() }
    val overflowPadPx = with(density) { MINI_DOCK_OVERFLOW_PAD.toPx() }
    val growthPx = with(density) { 6.5.dp.toPx() }
    val baseInnerH = (barHeightPx - padPx * 2f).coerceAtLeast(1f)
    val staticBaseW = remember(density, slotWidthDp, growthPx) {
        (slotWidthPx + growthPx * 2f).roundToInt().coerceAtLeast(1)
    }
    val staticBaseH = remember(density, baseInnerH, growthPx) {
        (baseInnerH + growthPx * 2f).roundToInt().coerceAtLeast(1)
    }
    val staticDropletHighlight = remember(isLightApp) {
        Highlight.Default.copy(alpha = if (isLightApp) 0.56f else 0.72f)
    }
    val latestIsLight by rememberUpdatedState(isLightApp)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clearAndSetSemantics {}
            .width(activeRowWidthDp)
            .height(MINI_DOCK_HEIGHT)
            .onGloballyPositioned { coords -> scratch.activeLabelsCoordsState.value = coords }
            .graphicsLayer {
                val s = physics.swellSpring.value
                val b = physics.buoyancySpring.value
                val zScale = 1f - b * 0.028f + s * 0.018f
                scaleX = zScale
                scaleY = zScale
                translationX = physics.stretchSpring.value
            }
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
                    // Seamless in-place unrefracted bridge while droplet alpha ramps 0->1 / 1->0 (0 blink!)
                    if (t < 0.985f) {
                        val bridgeAlpha = ((1f - t) / 0.28f).coerceIn(0f, 1f)
                        if (bridgeAlpha > 0.005f) {
                            val j = physics.jellySpring.value.coerceIn(-0.18f, 0.22f)
                            val curW = (slotWidthPx + growthPx * 2f * t) * (1f + j)
                            val jellyVert = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                            val curH = (baseInnerH + growthPx * 2f * t) * jellyVert
                            val cx = padPx + (lensSpring.value + 0.5f) * slotWidthPx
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
        val j = physics.jellySpring.value.coerceIn(-0.18f, 0.22f)
        val curW = (slotWidthPx + growthPx * 2f * t) * (1f + j)
        val jellyVert = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
        val curH = (baseInnerH + growthPx * 2f * t) * jellyVert
        val cx = leftOriginPx + padPx + (lensSpring.value + 0.5f) * slotWidthPx + physics.stretchSpring.value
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

    val effectiveKyantBackdrop = remember(scratch.kyantBackdrop, scratch.activeLabelsBackdrop, physics) {
        object : Backdrop {
            override val isCoordinatesDependent: Boolean = true
            override fun DrawScope.drawBackdrop(
                density: Density,
                coordinates: LayoutCoordinates?,
                layerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)?,
            ) {
                val t = physics.liftSpring.value.coerceIn(0f, 1f)
                if (t <= 0.008f) return
                // Proportionally calibrated for Mini-Dock's 44dp height (vs Main Dock's 62dp)
                // so the capsule's specular rims sit crisply along the outer bevel without bloated quadrant blobs.
                scale(scaleX = 1f - 0.025f * t, scaleY = 1f - 0.055f * t) {
                    with(scratch.kyantBackdrop) {
                        drawBackdrop(density, coordinates, layerBlock)
                    }
                }
                with(scratch.activeLabelsBackdrop) {
                    drawBackdrop(density, coordinates, layerBlock)
                }
            }
        }
    }
    val dropletEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(latestIsLight) {
        {
            if (size.width.isFinite() && size.height.isFinite() && size.width > 1f && size.height > 1f) {
                vibrancy()
                val refractionHeightPx = 6.5.dp.toPx().coerceAtMost(size.minDimension * 0.28f)
                val refractionAmountPx = (if (latestIsLight) 9.5.dp else 9.dp).toPx()
                if (padding > 0f) {
                    padding = (padding - refractionHeightPx).coerceAtLeast(0f)
                }
                runtimeShaderEffect(
                    key = "SQuartorDockPrismLensV5",
                    shaderString = AGSL_KYANT_DOCK_PRISM_DISPERSION_SHADER,
                    uniformShaderName = "content",
                ) {
                    setFloatUniform("size", size.width, size.height)
                    setFloatUniform("offset", -padding, -padding)
                    setFloatUniform("refractionHeight", refractionHeightPx)
                    setFloatUniform("refractionAmount", -refractionAmountPx)
                    setFloatUniform("depthEffect", if (latestIsLight) 0.72f else 0.70f)
                    setFloatUniform("chromaticAberration", if (latestIsLight) 0.86f else 0.92f)
                }
            }
        }
    }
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
                backdrop = effectiveKyantBackdrop,
                shape = { CircleShape },
                effects = dropletEffects,
                highlight = { staticDropletHighlight },
                shadow = null,
                innerShadow = null,
                layerBlock = {
                    val t = physics.liftSpring.value.coerceIn(0f, 1f)
                    clip = true
                    shape = CircleShape
                    if (t <= 0.008f) {
                        alpha = 0f
                    } else {
                        val j = physics.jellySpring.value.coerceIn(-0.18f, 0.22f)
                        val curW = (slotWidthPx + growthPx * 2f * t) * (1f + j)
                        val jellyVert = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                        val curH = (baseInnerH + growthPx * 2f * t) * jellyVert
                        val cx = leftOriginPx + padPx + (lensSpring.value + 0.5f) * slotWidthPx + physics.stretchSpring.value
                        val cy = overflowPadPx + barHeightPx * 0.5f
                        transformOrigin = TransformOrigin(0f, 0f)
                        translationX = cx - curW * 0.5f
                        translationY = cy - curH * 0.5f
                        scaleX = (curW / staticBaseW.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.24f)
                        scaleY = (curH / staticBaseH.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.18f)
                        alpha = t
                    }
                },
                onDrawBackdrop = { drawBg -> drawBg() },
                onDrawSurface = {
                    val t = physics.liftSpring.value.coerceIn(0f, 1f)
                    if (t > 0.008f) {
                        val darkFrac = darkFracProvider()
                        val surfAlpha = (0.028f + (0.018f - 0.028f) * darkFrac) * t
                        val r = size.minDimension * 0.5f
                        drawRoundRect(
                            color = Color.White.copy(alpha = surfAlpha),
                            cornerRadius = CornerRadius(r, r),
                        )
                    }
                },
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
    fun posToIndex(px: Float): Float {
        val raw = ((px - padPx) / slotWidthPx) - 0.5f
        return if (allowIndexOverdrag) {
            when {
                raw < 0f -> miniDockRubberBandOverdrag(raw, 0.36f)
                raw > lastIdx -> lastIdx + miniDockRubberBandOverdrag(raw - lastIdx, 0.36f)
                else -> raw
            }
        } else {
            raw.coerceIn(0f, lastIdx.toFloat())
        }
    }
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (!canStartProvider()) return@awaitEachGesture
        val session = resolveSessionOnDown() ?: return@awaitEachGesture
        val activeLens = session.lens

        val startX = down.position.x
        val startY = down.position.y
        val pressedAtDown = posToIndex(startX).roundToInt().coerceIn(0, lastIdx)
        val initialIdx = if (swellOnDown) selectedIndexProvider() else pressedAtDown
        val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
        physics.pointerActive = true
        physics.dropping = false
        physics.liftSpring.springTo(1f, liftUpSpring)
        if (swellOnDown) {
            physics.swellSpring.springTo(1f, pressSpring)
        }
        physics.buoyancySpring.springTo(1f, pressSpring)
        activeLens.springTo(
            pressedAtDown.toFloat(),
            if (swellOnDown) pressSpring else travelSpring,
        )

        var lastX = startX
        var lastHapticIdx = pressedAtDown
        var dragged = false
        var yieldedVertical = false
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id }
                ?: event.changes.firstOrNull()
                ?: break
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
                        physics.buoyancySpring.springTo(0f, pressSpring)
                    }
                }
            }
            if (dragged) {
                change.consume()
                tracker.addPosition(change.uptimeMillis, change.position)
                lastX = curX
                val livePos = posToIndex(lastX)
                activeLens.springTo(livePos, followSpring)
                val hoveredIdx = livePos.roundToInt().coerceIn(0, lastIdx)
                if (hoveredIdx != lastHapticIdx) {
                    lastHapticIdx = hoveredIdx
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    if (commitOnHover) {
                        session.onSelect(hoveredIdx)
                    }
                }
                val overshoot = curX - curX.coerceIn(0f, trackWidthPx)
                val pullTarget = if (overshoot == 0f) 0f else rubberBand(overshoot, maxPullPx)
                physics.stretchSpring.springTo(pullTarget, trackSpring)
            } else if (!swellOnDown) {
                lastX = curX
                tracker.addPosition(change.uptimeMillis, change.position)
            }
        }

        physics.pointerActive = false
        physics.stretchSpring.springTo(0f, pressSpring)
        physics.swellSpring.springTo(0f, pressSpring)
        physics.buoyancySpring.springTo(0f, pressSpring)

        if (yieldedVertical) {
            physics.dropping = true
            activeLens.springTo(selectedIndexProvider().toFloat(), travelSpring)
            physics.liftSpring.springTo(0f, liftDownSpring)
            return@awaitEachGesture
        }

        var releaseVelocityOverride: Float? = null
        val finalIdx = if (dragged) {
            val vx = tracker.calculateVelocity().x
            val velSlots = (vx / slotWidthPx).coerceIn(-12f, 12f)
            val endPos = posToIndex(lastX)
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
            posToIndex(lastX).roundToInt().coerceIn(0, lastIdx)
        }

        if (finalIdx != selectedIndexProvider()) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            session.onSelect(finalIdx)
        } else if (!dragged) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }

        physics.dropping = true
        activeLens.springTo(finalIdx.toFloat(), travelSpring, velocityOverride = releaseVelocityOverride)
        if (physics.liftSpring.value >= LIFT_SNAP && abs(activeLens.target - activeLens.value) <= LIFT_RELEASE) {
            physics.dropping = false
            physics.liftSpring.springTo(0f, liftDownSpring)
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
) {
    val density = LocalDensity.current
    val slotWidthPx = with(density) { slotWidth.toPx() }
    val trackWidth = if (includeOuterPadding) slotWidth * labels.size + MINI_DOCK_PAD * 2 else slotWidth * labels.size
    val safeSelectedIdx = selectedIndex.coerceIn(0, labels.lastIndex.coerceAtLeast(0))
    val baseLabelPunchPath = remember { Path() }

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
        // Resting translucent selection capsule (1:1 Main Dock resting pill + real jelly squash/stretch)
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val t = liftSpring?.value?.coerceIn(0f, 1f) ?: 0f
                    val j = jellySpring?.value?.coerceIn(-0.18f, 0.22f) ?: 0f
                    translationX = lensSpring.value * slotWidthPx
                    scaleX = 1f + j
                    scaleY = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                    alpha = if (useKyantDroplet) (1f - t * 1.25f).coerceIn(0f, 1f) else 1f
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
                        val j = jellySpring?.value?.coerceIn(-0.18f, 0.22f) ?: 0f
                        val curW = (slotWidthPx + growthPx * 2f * t) * (1f + j)
                        val jellyVert = 1f - max(0f, j) * 0.24f - min(0f, j) * 0.85f
                        val curH = ((barHeightPx - padPx * 2f).coerceAtLeast(1f) + growthPx * 2f * t) * jellyVert
                        val cx = (lensSpring.value + 0.5f) * slotWidthPx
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
            labels.forEachIndexed { idx, label ->
                val selected = idx == safeSelectedIdx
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
                            if (selected) selectedInkProvider() else inactiveInkProvider()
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
    val isDarkGlass = !appPalette.isLight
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
                .glassPressable(
                    onClick = onCategoryClick,
                    enabled = interactive,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = isDarkGlass,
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
        val powerSave = LocalPowerSaveMode.current
        val latestCanGoPrev by rememberUpdatedState(canGoPrev)
        val latestCanGoNext by rememberUpdatedState(canGoNext)
        val latestOnPrevPage by rememberUpdatedState(onPrevPage)
        val latestOnNextPage by rememberUpdatedState(onNextPage)
        val loadingMorph by animateFloatAsState(
            targetValue = if (isLoading) 1f else 0f,
            animationSpec = if (powerSave) {
                spring(stiffness = 10_000f)
            } else {
                spring(dampingRatio = 0.86f, stiffness = 460f)
            },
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
                .glassPressable(
                    onClick = onPageJumpClick,
                    enabled = interactive && canJumpPage,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = isDarkGlass,
                    contentDescription = "页码切换，$pageText",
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
internal fun StandaloneFloatingSegmentedMiniDock(
    labels: List<String>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    modifier: Modifier = Modifier,
    dotIndices: Set<Int> = emptySet(),
    slotWidth: Dp = 68.dp,
    style: ReadingStyle = com.squartor.reader.ui.glass.LocalReadingStyle.current,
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
) {
    if (labels.isEmpty()) return
    val density = LocalDensity.current
    val view = LocalView.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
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
    LaunchedEffect(safeSelectedIdx, powerSave) {
        physics.syncSelectionToLens(
            lens = lensSpring,
            targetIdx = safeSelectedIdx,
            instant = powerSave,
        )
    }

    val selectedInk = remember(palette, isLight, selectedInkOverride) {
        if (selectedInkOverride != Color.Unspecified) {
            selectedInkOverride
        } else if (isLight) {
            buildAdaptiveGlassPalette(palette, isLightSurface = true).accentText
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
    val selectedLabelStyle = remember {
        TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, platformStyle = PlatformTextStyle(includeFontPadding = false))
    }
    val unselectedLabelStyle = remember {
        TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, platformStyle = PlatformTextStyle(includeFontPadding = false))
    }
    val trailingLabelStyle = remember {
        TextStyle(
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum",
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
    val growthPx = with(density) { 6.5.dp.toPx() }

    val useKyantDroplet = !powerSave &&
        surfaceMaterial.usesDynamicDropletShaders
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
                .then(
                    if (useKyantDroplet) {
                        Modifier
                            .drawBehind {
                                if (physics.liftSpring.value > 0.008f) {
                                    lensSpring.value
                                }
                            }
                            .layerBackdrop(dropletScratch.kyantBackdrop)
                    } else {
                        Modifier
                    },
                ),
        ) {
            Box(
                modifier = Modifier
                    .width(pillWidthDp)
                    .height(MINI_DOCK_HEIGHT)
                    .graphicsLayer {
                        val s = physics.swellSpring.value
                        val b = physics.buoyancySpring.value
                        val zScale = 1f - b * 0.028f + s * 0.018f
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
                        shadowScale = if (!powerSave && surfaceMaterial.usesOpticalRefraction) 1f else 0f,
                        showFingerHighlight = false,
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
                        useKyantDroplet = useKyantDroplet,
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
                            BasicText(
                                text = trailingLabel.orEmpty(),
                                style = trailingLabelStyle,
                                color = ColorProducer { trailingInk },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                            )
                        }
                    }
                }
            }
        }

        // Layer B: Calibrated 44dp Kyant0 7-band chromatic prism dispersion droplet
        if (useKyantDroplet) {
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
                shadowSpreadDp = 10.dp,
            )
        }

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
