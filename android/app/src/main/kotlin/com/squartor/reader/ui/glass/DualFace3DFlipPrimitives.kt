package com.squartor.reader.ui.glass

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val DUAL_FACE_FLIP_REST_LOW = 0.0015f
internal const val DUAL_FACE_FLIP_REST_HIGH = 0.9985f

private const val DUAL_FACE_FLIP_OFFSCREEN_PARK_PX = -10000
private const val DUAL_FACE_FLIP_CAMERA_DISTANCE_DP = 15f
private const val DUAL_FACE_FLIP_MAX_CORNER_DP = 32f
private const val DUAL_FACE_FLIP_MIN_SCALE_DROP = 0.125f
private const val DUAL_FACE_FLIP_TILT_X_DEG = 2.5f
private const val DUAL_FACE_FLIP_BOTTOM_GLOW_ALPHA = 0.085f

private val DualFaceFlipGracefulEasing = CubicBezierEasing(0.32f, 0.0f, 0.16f, 1.0f)

internal enum class DualFaceFlipLightingMode {
    None,
    ThickSpecular,
    SubtleBevel,
}

/**
 * Shared 3D card-flip animation spec for dual-face root tabs (`ReadingNowScreen` & `StatsScreen`).
 * Uses a brisk, graceful S-curve (420ms) that lifts cleanly off the deck, sweeps smoothly through 90°,
 * and settles crisply without a long spring tail.
 */
internal fun dualFace3DFlipAnimationSpec(powerSave: Boolean): AnimationSpec<Float> =
    if (powerSave) {
        tween(durationMillis = 160, easing = FastOutSlowInEasing)
    } else {
        tween(durationMillis = 420, easing = DualFaceFlipGracefulEasing)
    }

internal class DualFaceFlipVisuals(
    val stageShadowBrush: Brush,
    val bottomGlowBrush: Brush?,
    val topSkylightBrush: Brush,
    val rimStroke: Stroke,
    val rimBrush: Brush,
    val rightThickEdgeBrush: Brush,
    val leftThickEdgeBrush: Brush,
    val isDark: Boolean,
    val bottomGlowHeightPx: Float,
    val topSkylightHeightPx: Float,
) {
    private var cachedSheenSize: Size = Size.Zero
    private var cachedSheenBrush: Brush? = null

    fun resolveSheenBrush(size: Size): Brush {
        val existing = cachedSheenBrush
        if (existing != null && cachedSheenSize == size) return existing
        val sheenHalfW = (size.width * 0.38f).coerceAtLeast(1f)
        val sheenPeak = if (isDark) 0.11f else 0.18f
        val built = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = sheenPeak),
                Color.Transparent,
            ),
            start = Offset(-sheenHalfW, 0f),
            end = Offset(sheenHalfW, size.height * 0.35f),
        )
        cachedSheenSize = size
        cachedSheenBrush = built
        return built
    }
}

@Composable
internal fun rememberDualFaceFlipVisuals(
    palette: AppPalette,
    isDark: Boolean,
    bottomGlowHeightPx: Float,
    topSkylightHeightPx: Float,
    densityVal: Float,
): DualFaceFlipVisuals {
    val safeBottomPx = bottomGlowHeightPx.coerceAtLeast(1f)
    val safeTopPx = topSkylightHeightPx.coerceAtLeast(1f)
    val stageShadowBrush = remember(isDark) {
        Brush.radialGradient(
            0.00f to Color.Black.copy(alpha = if (isDark) 0.56f else 0.22f),
            0.55f to Color.Black.copy(alpha = if (isDark) 0.24f else 0.09f),
            1.00f to Color.Transparent,
            center = Offset.Zero,
            radius = 1f,
        )
    }
    val bottomGlowColor = remember(palette.primary, palette.primarySoft) {
        lerpColor(palette.primary, palette.primarySoft, 0.35f)
    }
    val bottomGlowBrush = remember(bottomGlowColor, isDark, safeBottomPx) {
        if (!isDark) {
            null
        } else {
            Brush.verticalGradient(
                0.00f to Color.Transparent,
                0.56f to bottomGlowColor.copy(alpha = DUAL_FACE_FLIP_BOTTOM_GLOW_ALPHA * 0.34f),
                1.00f to bottomGlowColor.copy(alpha = DUAL_FACE_FLIP_BOTTOM_GLOW_ALPHA),
                startY = 0f,
                endY = safeBottomPx,
            )
        }
    }
    val topSkylightBrush = remember(palette.primary, isDark, safeTopPx) {
        val peak = if (!isDark) 0.085f else 0.095f
        Brush.verticalGradient(
            0.00f to palette.primary.copy(alpha = peak),
            0.52f to palette.primary.copy(alpha = peak * 0.36f),
            1.00f to Color.Transparent,
            startY = 0f,
            endY = safeTopPx,
        )
    }
    val rimStroke = remember(densityVal) { Stroke(width = 1.0f * densityVal) }
    val rimBrush = remember(isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = if (!isDark) 0.65f else 0.32f),
                Color.White.copy(alpha = if (!isDark) 0.18f else 0.08f),
                Color.White.copy(alpha = if (!isDark) 0.45f else 0.22f),
            ),
        )
    }
    val edgePeak = if (isDark) 0.24f else 0.42f
    val rightThickEdgeBrush = remember(isDark) {
        Brush.horizontalGradient(
            colors = listOf(Color.Transparent, Color.White.copy(alpha = edgePeak)),
            startX = 0f,
            endX = 1f,
        )
    }
    val leftThickEdgeBrush = remember(isDark) {
        Brush.horizontalGradient(
            colors = listOf(Color.White.copy(alpha = edgePeak), Color.Transparent),
            startX = 0f,
            endX = 1f,
        )
    }
    return remember(
        stageShadowBrush,
        bottomGlowBrush,
        topSkylightBrush,
        rimStroke,
        rimBrush,
        rightThickEdgeBrush,
        leftThickEdgeBrush,
        isDark,
        safeBottomPx,
        safeTopPx,
    ) {
        DualFaceFlipVisuals(
            stageShadowBrush = stageShadowBrush,
            bottomGlowBrush = bottomGlowBrush,
            topSkylightBrush = topSkylightBrush,
            rimStroke = rimStroke,
            rimBrush = rimBrush,
            rightThickEdgeBrush = rightThickEdgeBrush,
            leftThickEdgeBrush = leftThickEdgeBrush,
            isDark = isDark,
            bottomGlowHeightPx = safeBottomPx,
            topSkylightHeightPx = safeTopPx,
        )
    }
}

/**
 * Dynamic lift-responsive rounded card shape (`0.dp` at rest, expanding smoothly up to `32.dp` at peak lift).
 */
@Composable
internal fun rememberDualFaceFlipCardShape(
    progressState: State<Float>,
    densityVal: Float,
): RoundedCornerShape = remember(progressState, densityVal) {
    RoundedCornerShape(
        corner = object : CornerSize {
            override fun toPx(shapeSize: Size, density: Density): Float {
                val t = progressState.value.coerceIn(0f, 1f)
                if (t <= DUAL_FACE_FLIP_REST_LOW || t >= DUAL_FACE_FLIP_REST_HIGH) return 0f
                val lift = sin(t * PI).toFloat().coerceIn(0f, 1f)
                return with(density) { (DUAL_FACE_FLIP_MAX_CORNER_DP * lift).dp.toPx() }
            }
        },
    )
}

internal class DualFaceFlipFaceCacheSlot(
    val layer: GraphicsLayer,
) {
    var recorded: Boolean = false
    var dirty: Boolean = true
    var size: IntSize = IntSize.Zero
    var recSize: IntSize = IntSize.Zero
    var signature: Int = 0

    fun release() {
        if (recorded) {
            recorded = false
            size = IntSize.Zero
            recSize = IntSize.Zero
            layer.compositingStrategy = CompositingStrategy.Auto
        }
        dirty = true
    }
}

internal class DualFaceFlipCacheController(
    frontLayer: GraphicsLayer,
    backLayer: GraphicsLayer,
) {
    val front: DualFaceFlipFaceCacheSlot = DualFaceFlipFaceCacheSlot(frontLayer)
    val back: DualFaceFlipFaceCacheSlot = DualFaceFlipFaceCacheSlot(backLayer)

    fun releaseAll() {
        front.release()
        back.release()
    }
}

@Composable
internal fun rememberDualFaceFlipCacheController(): DualFaceFlipCacheController {
    val frontLayer = rememberGraphicsLayer()
    val backLayer = rememberGraphicsLayer()
    val controller = remember(frontLayer, backLayer) {
        DualFaceFlipCacheController(frontLayer = frontLayer, backLayer = backLayer)
    }
    DisposableEffect(controller) {
        onDispose { controller.releaseAll() }
    }
    return controller
}

/**
 * Parks the inactive face off-screen strictly during Placement so toggling faces never triggers
 * a mid-flight full-tree re-measure.
 */
internal fun Modifier.dualFaceFlipParkWhenHidden(
    inLayoutState: State<Boolean>,
): Modifier = this.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) {
        if (inLayoutState.value) {
            placeable.place(0, 0)
        } else {
            placeable.place(DUAL_FACE_FLIP_OFFSCREEN_PARK_PX, DUAL_FACE_FLIP_OFFSCREEN_PARK_PX)
        }
    }
}

/**
 * Applies the 3D perspective card-flip transform (`0° <-> -90°` for front, `+90° <-> 0°` for back).
 */
internal fun GraphicsLayerScope.applyDualFace3DFlipTransform(
    progress: Float,
    isFrontFace: Boolean,
    densityVal: Float,
    flipCardShape: Shape,
) {
    val t = progress.coerceIn(0f, 1f)
    if (isFrontFace) {
        if (t >= 0.5f) {
            alpha = 0f
            rotationY = -90f
            rotationX = 0f
            scaleX = 1f - DUAL_FACE_FLIP_MIN_SCALE_DROP
            scaleY = 1f - DUAL_FACE_FLIP_MIN_SCALE_DROP
            clip = false
            shape = RectangleShape
        } else if (t <= DUAL_FACE_FLIP_REST_LOW) {
            alpha = 1f
            rotationY = 0f
            rotationX = 0f
            scaleX = 1f
            scaleY = 1f
            cameraDistance = DUAL_FACE_FLIP_CAMERA_DISTANCE_DP * densityVal
            clip = false
            shape = RectangleShape
        } else {
            val lift = sin(t * PI).toFloat().coerceIn(0f, 1f)
            val s = 1f - DUAL_FACE_FLIP_MIN_SCALE_DROP * lift
            alpha = 1f
            rotationY = -180f * t
            rotationX = DUAL_FACE_FLIP_TILT_X_DEG * lift
            scaleX = s
            scaleY = s
            cameraDistance = DUAL_FACE_FLIP_CAMERA_DISTANCE_DP * densityVal
            clip = true
            shape = flipCardShape
        }
    } else {
        if (t < 0.5f) {
            alpha = 0f
            rotationY = 90f
            rotationX = 0f
            scaleX = 1f - DUAL_FACE_FLIP_MIN_SCALE_DROP
            scaleY = 1f - DUAL_FACE_FLIP_MIN_SCALE_DROP
            clip = false
            shape = RectangleShape
        } else if (t >= DUAL_FACE_FLIP_REST_HIGH) {
            alpha = 1f
            rotationY = 0f
            rotationX = 0f
            scaleX = 1f
            scaleY = 1f
            cameraDistance = DUAL_FACE_FLIP_CAMERA_DISTANCE_DP * densityVal
            clip = false
            shape = RectangleShape
        } else {
            val lift = sin(t * PI).toFloat().coerceIn(0f, 1f)
            val s = 1f - DUAL_FACE_FLIP_MIN_SCALE_DROP * lift
            alpha = 1f
            rotationY = 180f * (1f - t)
            rotationX = -DUAL_FACE_FLIP_TILT_X_DEG * lift
            scaleX = s
            scaleY = s
            cameraDistance = DUAL_FACE_FLIP_CAMERA_DISTANCE_DP * densityVal
            clip = true
            shape = flipCardShape
        }
    }
}

/**
 * Renders the recessed stage backdrop, dimming scrim, and elliptical drop shadow behind the spinning card.
 */
internal fun DrawScope.drawDualFaceFlipStageBackdrop(
    progress: Float,
    canvasBg: Color,
    isDark: Boolean,
    densityVal: Float,
    stageShadowBrush: Brush,
) {
    val t = progress.coerceIn(0f, 1f)
    val theta = t * PI
    val lift = sin(theta).toFloat().coerceIn(0f, 1f)
    drawRect(canvasBg)
    drawRect(color = Color.Black.copy(alpha = (if (isDark) 0.55f else 0.055f) * lift))
    val cosAbs = abs(cos(theta)).toFloat().coerceIn(0.16f, 1f)
    val cardScale = 1f - DUAL_FACE_FLIP_MIN_SCALE_DROP * lift
    val shW = (size.width * cardScale * (0.20f + 0.44f * cosAbs)).coerceAtLeast(32f)
    val shH = (size.height * cardScale * 0.48f).coerceAtLeast(32f)
    val shiftX = (if (t < 0.5f) 1f else -1f) * (14f * densityVal) * lift
    val shiftY = (20f * densityVal) * lift
    withTransform({
        translate(left = size.width * 0.5f + shiftX, top = size.height * 0.5f + shiftY)
        scale(scaleX = shW, scaleY = shH, pivot = Offset.Zero)
    }) {
        drawCircle(
            brush = stageShadowBrush,
            radius = 1f,
            center = Offset.Zero,
            alpha = lift,
        )
    }
}

internal fun DrawScope.drawDualFaceFlipTopSkylight(visuals: DualFaceFlipVisuals) {
    drawRect(
        brush = visuals.topSkylightBrush,
        topLeft = Offset.Zero,
        size = Size(size.width, visuals.topSkylightHeightPx),
    )
}

internal fun DrawScope.drawDualFaceFlipBottomGlow(visuals: DualFaceFlipVisuals) {
    val glowBrush = visuals.bottomGlowBrush ?: return
    val glowH = visuals.bottomGlowHeightPx
    val glowTop = (size.height - glowH).coerceAtLeast(0f)
    withTransform({ translate(top = glowTop) }) {
        drawRect(brush = glowBrush, size = Size(size.width, glowH))
    }
}

internal fun DrawScope.drawDualFaceFlipCardRim(
    lift: Float,
    densityVal: Float,
    visuals: DualFaceFlipVisuals,
) {
    val cornerPx = (DUAL_FACE_FLIP_MAX_CORNER_DP * lift) * densityVal
    val strokePx = visuals.rimStroke.width
    drawRoundRect(
        brush = visuals.rimBrush,
        topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
        size = Size(size.width - strokePx, size.height - strokePx),
        cornerRadius = CornerRadius(cornerPx, cornerPx),
        alpha = lift,
        style = visuals.rimStroke,
    )
}

/**
 * Records a 0.75x Offscreen snapshot of the face during active 3D flip flight (or during the
 * pre-takeoff `t=0` warm-record frame when [preRecordWhenHidden] is true so the 90° crossing
 * incurs 0ms recording hitch), compositing the caller-supplied card backdrop underneath and
 * the hairline specular rim + 3D lighting on top.
 */
internal inline fun ContentDrawScope.drawDualFaceFlipCachedFace(
    progress: Float,
    isFrontFace: Boolean,
    slot: DualFaceFlipFaceCacheSlot,
    expectedSignature: Int,
    densityVal: Float,
    visuals: DualFaceFlipVisuals,
    lightingMode: DualFaceFlipLightingMode = DualFaceFlipLightingMode.None,
    preRecordWhenHidden: Boolean = false,
    drawCardBackdrop: DrawScope.() -> Unit,
) {
    val t = progress.coerceIn(0f, 1f)
    val isHiddenHalf = if (isFrontFace) t >= 0.5f else t < 0.5f
    if (isHiddenHalf) {
        if (preRecordWhenHidden) {
            val wPx = size.width.roundToInt()
            val hPx = size.height.roundToInt()
            if (wPx > 0 && hPx > 0) {
                val sz = IntSize(wPx, hPx)
                if (!slot.recorded || slot.dirty || slot.size != sz || slot.signature != expectedSignature) {
                    val recW = ((wPx * 3) / 4).coerceAtLeast(1)
                    val recH = ((hPx * 3) / 4).coerceAtLeast(1)
                    val recSz = IntSize(recW, recH)
                    val sx = recW.toFloat() / wPx.toFloat()
                    val sy = recH.toFloat() / hPx.toFloat()
                    slot.layer.compositingStrategy = CompositingStrategy.Offscreen
                    slot.layer.record(size = recSz) {
                        scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                            this@drawDualFaceFlipCachedFace.drawContent()
                        }
                    }
                    slot.recorded = true
                    slot.dirty = false
                    slot.size = sz
                    slot.recSize = recSz
                    slot.signature = expectedSignature
                }
            }
        }
        return
    }
    if (t in DUAL_FACE_FLIP_REST_LOW..DUAL_FACE_FLIP_REST_HIGH) {
        val wPx = size.width.roundToInt()
        val hPx = size.height.roundToInt()
        if (wPx > 0 && hPx > 0) {
            val sz = IntSize(wPx, hPx)
            if (!slot.recorded || slot.dirty || slot.size != sz || slot.signature != expectedSignature) {
                val recW = ((wPx * 3) / 4).coerceAtLeast(1)
                val recH = ((hPx * 3) / 4).coerceAtLeast(1)
                val recSz = IntSize(recW, recH)
                val sx = recW.toFloat() / wPx.toFloat()
                val sy = recH.toFloat() / hPx.toFloat()
                slot.layer.compositingStrategy = CompositingStrategy.Offscreen
                slot.layer.record(size = recSz) {
                    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                        this@drawDualFaceFlipCachedFace.drawContent()
                    }
                }
                slot.recorded = true
                slot.dirty = false
                slot.size = sz
                slot.recSize = recSz
                slot.signature = expectedSignature
            }
            val lift = sin(t * PI).toFloat().coerceIn(0f, 1f)
            drawCardBackdrop()
            val recSz = slot.recSize
            if (recSz.width > 0 && recSz.height > 0 && recSz != sz) {
                scale(
                    scaleX = wPx.toFloat() / recSz.width.toFloat(),
                    scaleY = hPx.toFloat() / recSz.height.toFloat(),
                    pivot = Offset.Zero,
                ) {
                    drawLayer(slot.layer)
                }
            } else {
                drawLayer(slot.layer)
            }
            drawDualFaceFlipCardRim(lift = lift, densityVal = densityVal, visuals = visuals)
            when (lightingMode) {
                DualFaceFlipLightingMode.ThickSpecular -> drawDualFaceFlipThickSpecularLighting(
                    progress = t,
                    isFrontFace = isFrontFace,
                    densityVal = densityVal,
                    visuals = visuals,
                )
                DualFaceFlipLightingMode.SubtleBevel -> drawDualFaceFlipSubtleBevelLighting(
                    progress = t,
                    isFrontFace = isFrontFace,
                )
                DualFaceFlipLightingMode.None -> Unit
            }
            return
        }
    }
    drawContent()
}

/**
 * Thick-card 3D lighting overlay (bevel shading + sweeping specular sheen + 4.5dp rotating glass edge)
 * using pre-allocated brushes (zero per-frame Shader allocations at 144Hz).
 */
internal fun DrawScope.drawDualFaceFlipThickSpecularLighting(
    progress: Float,
    isFrontFace: Boolean,
    densityVal: Float,
    visuals: DualFaceFlipVisuals,
) {
    val t = progress.coerceIn(0f, 1f)
    if (isFrontFace) {
        if (t <= DUAL_FACE_FLIP_REST_LOW || t >= 0.5f) return
    } else {
        if (t < 0.5f || t >= DUAL_FACE_FLIP_REST_HIGH) return
    }
    val lift = sin(t * PI).toFloat().coerceIn(0f, 1f)
    val angleFrac = (if (isFrontFace) t * 2f else (1f - t) * 2f).coerceIn(0f, 1f)
    val bevelDark = (if (visuals.isDark) 0.22f else 0.11f) * angleFrac * angleFrac
    if (bevelDark > 0.002f) {
        drawRect(Color.Black.copy(alpha = bevelDark))
    }
    val sheenCenterX = size.width * if (isFrontFace) (1.15f - angleFrac * 1.30f) else (angleFrac * 1.30f - 0.15f)
    val sheenBrush = visuals.resolveSheenBrush(size)
    withTransform({ translate(left = sheenCenterX) }) {
        drawRect(
            brush = sheenBrush,
            topLeft = Offset(-sheenCenterX, 0f),
            size = size,
            alpha = lift,
        )
    }
    val edgeW = (4.5f * densityVal * angleFrac).coerceAtLeast(1f)
    val edgeBandW = edgeW * 2.2f
    if (isFrontFace) {
        withTransform({
            translate(left = size.width - edgeBandW, top = 0f)
            scale(scaleX = edgeBandW, scaleY = size.height, pivot = Offset.Zero)
        }) {
            drawRect(
                brush = visuals.rightThickEdgeBrush,
                topLeft = Offset.Zero,
                size = Size(1f, 1f),
                alpha = lift,
            )
        }
    } else {
        withTransform({
            scale(scaleX = edgeBandW, scaleY = size.height, pivot = Offset.Zero)
        }) {
            drawRect(
                brush = visuals.leftThickEdgeBrush,
                topLeft = Offset.Zero,
                size = Size(1f, 1f),
                alpha = lift,
            )
        }
    }
}

/**
 * Whisper-subtle cosine bevel shading overlay used by `StatsScreen` dual-wall 3D flip.
 */
internal fun DrawScope.drawDualFaceFlipSubtleBevelLighting(
    progress: Float,
    isFrontFace: Boolean,
) {
    val t = progress.coerceIn(0f, 1f)
    if (isFrontFace) {
        if (t <= DUAL_FACE_FLIP_REST_LOW || t >= 0.5f) return
    } else {
        if (t < 0.5f || t >= DUAL_FACE_FLIP_REST_HIGH) return
    }
    val angleFrac = (if (isFrontFace) t * 2f else (1f - t) * 2f).coerceIn(0f, 1f)
    val bevelDark = 0.08f * angleFrac * angleFrac
    if (bevelDark > 0.002f) {
        drawRect(Color.Black.copy(alpha = bevelDark))
    }
}
