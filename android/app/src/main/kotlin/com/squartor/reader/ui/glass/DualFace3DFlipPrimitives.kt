package com.squartor.reader.ui.glass

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy as ScopeCompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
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
internal const val DUAL_FACE_FLIP_CAMERA_DISTANCE_DP = 15f
private const val DUAL_FACE_FLIP_MAX_CORNER_DP = 32f
internal const val DUAL_FACE_FLIP_MIN_SCALE_DROP = 0.125f
internal const val DUAL_FACE_FLIP_TILT_X_DEG = 2.5f
private const val DUAL_FACE_FLIP_BOTTOM_GLOW_ALPHA = 0.085f

/**
 * Shared 3D card-flip animation spec for dual-face root tabs (`ReadingNowScreen` & `StatsScreen`).
 * Preserves full spring dynamics (damping 0.84, stiffness 360) unless power-save mode is active.
 */
internal fun dualFace3DFlipAnimationSpec(powerSave: Boolean): AnimationSpec<Float> =
    if (powerSave) {
        tween(durationMillis = 160, easing = FastOutSlowInEasing)
    } else {
        spring(dampingRatio = 0.84f, stiffness = 360f, visibilityThreshold = DUAL_FACE_FLIP_REST_LOW)
    }

@Stable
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
    var signature: Int = 0
    var faceCoords: LayoutCoordinates? = null
    /**
     * Optional GPU-resident flat snapshot captured asynchronously strictly at rest (never during
     * flip flight). When present, blitting this flat bitmap inside `drawDualFaceFlipCachedFace`
     * severs nested `RenderEffect` (`Blur` / AGSL `RuntimeShader`) dirty propagation in Android
     * HWUI so the 144Hz 3D flip executes a single textured quad instead of re-running every child
     * glass shader and full-screen Offscreen pass per frame.
     */
    var frozenBitmap: ImageBitmap? = null
    var frozenBitmapSize: IntSize = IntSize.Zero
    var frozenBitmapSignature: Int = 0

    fun clearFrozenBitmap() {
        if (frozenBitmap != null) {
            frozenBitmap = null
            frozenBitmapSize = IntSize.Zero
            frozenBitmapSignature = 0
        }
    }

    fun release() {
        if (recorded) {
            recorded = false
            size = IntSize.Zero
            layer.compositingStrategy = CompositingStrategy.Auto
        }
        clearFrozenBitmap()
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
 *
 * Uses `CompositingStrategy.Offscreen` with `clip = false` strictly while rotating so the child
 * flat-2D `applyDualFace3DFlipFlatClip` executes its rounded-corner clip in identity 2D space
 * (hardware analytic RRect SDF on GPU) instead of triggering Skia Ganesh CPU `SWMaskHelper`
 * software mask rasterization and full-screen texture uploads under a 3D perspective matrix.
 */
internal fun GraphicsLayerScope.applyDualFace3DFlipTransform(
    progress: Float,
    isFrontFace: Boolean,
    densityVal: Float,
) {
    val t = progress.coerceIn(0f, 1f)
    if (isFrontFace) {
        if (t >= 0.5f) {
            alpha = 0f
            rotationY = -90f
            rotationX = 0f
            scaleX = 1f - DUAL_FACE_FLIP_MIN_SCALE_DROP
            scaleY = 1f - DUAL_FACE_FLIP_MIN_SCALE_DROP
            compositingStrategy = ScopeCompositingStrategy.Auto
            clip = false
            shape = RectangleShape
        } else if (t <= DUAL_FACE_FLIP_REST_LOW) {
            alpha = 1f
            rotationY = 0f
            rotationX = 0f
            scaleX = 1f
            scaleY = 1f
            cameraDistance = DUAL_FACE_FLIP_CAMERA_DISTANCE_DP * densityVal
            compositingStrategy = ScopeCompositingStrategy.Auto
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
            compositingStrategy = ScopeCompositingStrategy.Offscreen
            clip = false
            shape = RectangleShape
        }
    } else {
        if (t < 0.5f) {
            alpha = 0f
            rotationY = 90f
            rotationX = 0f
            scaleX = 1f - DUAL_FACE_FLIP_MIN_SCALE_DROP
            scaleY = 1f - DUAL_FACE_FLIP_MIN_SCALE_DROP
            compositingStrategy = ScopeCompositingStrategy.Auto
            clip = false
            shape = RectangleShape
        } else if (t >= DUAL_FACE_FLIP_REST_HIGH) {
            alpha = 1f
            rotationY = 0f
            rotationX = 0f
            scaleX = 1f
            scaleY = 1f
            cameraDistance = DUAL_FACE_FLIP_CAMERA_DISTANCE_DP * densityVal
            compositingStrategy = ScopeCompositingStrategy.Auto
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
            compositingStrategy = ScopeCompositingStrategy.Offscreen
            clip = false
            shape = RectangleShape
        }
    }
}

/**
 * Applies the dynamic lift-responsive rounded-corner clip in flat 2D space (inside the parent
 * `Offscreen` 3D-transform layer) so Skia Ganesh clips via hardware analytic RRect SDF.
 */
internal fun GraphicsLayerScope.applyDualFace3DFlipFlatClip(
    progress: Float,
    isFrontFace: Boolean,
    flipCardShape: Shape,
) {
    val t = progress.coerceIn(0f, 1f)
    val active = if (isFrontFace) {
        t > DUAL_FACE_FLIP_REST_LOW && t < 0.5f
    } else {
        t >= 0.5f && t < DUAL_FACE_FLIP_REST_HIGH
    }
    if (active) {
        clip = true
        shape = flipCardShape
    } else {
        clip = false
        shape = RectangleShape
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
 * Persistent per-face coordinate bridge provided to the entire subtree inside a 3D-rotated
 * (`rotationY`) dual-face container (`ReadingNowScreen` / `StatsScreen`).
 *
 * Child glass surfaces (such as `vitroInteractiveCard` cards that own their own nested
 * `graphicsLayer` RenderNodes) can invalidate and redraw on any frame of the 3D flip—outside
 * `drawDualFaceFlipCachedFace`'s synchronous `slot.layer.record` lambda. Reading this context
 * ensures backdrop coordinate resolution ALWAYS stays in the face's flat unrotated 2D space
 * (`faceCoords.localPositionOf(pCoords)`) whenever `rotationY != 0f`, preventing 3D-projected
 * horizontal shifts and right-edge dark charcoal clipping.
 */
@Stable
internal class DualFaceFlipCoordContext(
    private val isRotatedProvider: () -> Boolean,
    private val faceKeyProvider: (() -> Int)? = null,
    val hasDualFaces: Boolean = false,
) {
    var faceCoords: LayoutCoordinates? = null
    var flatTargetCoords: LayoutCoordinates? = null
    fun isRotated(): Boolean = isRotatedProvider()
    fun faceKey(): Int = faceKeyProvider?.invoke() ?: 0
}

internal val LocalDualFaceFlipCoordContext =
    staticCompositionLocalOf<DualFaceFlipCoordContext?> { null }

@Composable
internal fun rememberDualFaceFlipCoordContext(
    progressState: State<Float>,
    isFrontFace: Boolean,
): DualFaceFlipCoordContext {
    // Wrap in derivedStateOf so child glass surfaces inside `slot.layer` ONLY observe the
    // 2 boolean transitions (takeoff & landing) instead of invalidating and forcing a full
    // 1080x2400 Offscreen `slot.layer` re-rasterization on every single 144Hz progress tick!
    val isRotatedState = remember(progressState, isFrontFace) {
        derivedStateOf {
            val t = progressState.value.coerceIn(0f, 1f)
            if (isFrontFace) t > DUAL_FACE_FLIP_REST_LOW else t < DUAL_FACE_FLIP_REST_HIGH
        }
    }
    return remember(isRotatedState) {
        DualFaceFlipCoordContext(
            isRotatedProvider = { isRotatedState.value },
        )
    }
}

/**
 * Non-null strictly on the UI thread while [drawDualFaceFlipCachedFace] is synchronously recording
 * a flat 2D offscreen snapshot inside a 3D-rotated (`rotationY`) face container.
 */
internal var activeDualFaceFlipFaceCoords: LayoutCoordinates? = null

internal fun resolveBackdropSampleOrigin(
    bCoords: LayoutCoordinates,
    pCoords: LayoutCoordinates,
    flipCoordCtx: DualFaceFlipCoordContext? = null,
): Offset? {
    if (flipCoordCtx != null && flipCoordCtx.isRotated()) {
        val flatTarget = flipCoordCtx.flatTargetCoords?.takeIf { it.isAttached }
        if (flatTarget != null) {
            val basePos = runCatching { bCoords.localPositionOf(flatTarget, Offset.Zero) }.getOrNull()
            if (basePos != null) {
                val innerFace = flipCoordCtx.faceCoords?.takeIf { it.isAttached }
                if (innerFace != null) {
                    val rel = runCatching { innerFace.localPositionOf(pCoords, Offset.Zero) }.getOrNull()
                    if (rel != null && rel.x.isFinite() && rel.y.isFinite()) {
                        return basePos + rel
                    }
                }
                return basePos
            }
        }
    }
    val faceCoords = when {
        flipCoordCtx != null && flipCoordCtx.isRotated() ->
            flipCoordCtx.faceCoords?.takeIf { it.isAttached }
                ?: activeDualFaceFlipFaceCoords?.takeIf { it.isAttached }
        else -> activeDualFaceFlipFaceCoords?.takeIf { it.isAttached }
    }
    if (faceCoords != null) {
        var bInsideFace = false
        var cursor: LayoutCoordinates? = bCoords
        while (cursor != null) {
            if (cursor === faceCoords) {
                bInsideFace = true
                break
            }
            cursor = cursor.parentLayoutCoordinates
        }
        if (!bInsideFace) {
            return runCatching { faceCoords.localPositionOf(pCoords, Offset.Zero) }.getOrNull()
        }
    }
    return runCatching { bCoords.localPositionOf(pCoords, Offset.Zero) }.getOrNull()
}

/**
 * Records a full-resolution 1.0x Offscreen snapshot of the face during active 3D flip flight,
 * compositing the caller-supplied card backdrop underneath and the hairline specular rim on top.
 * Must stay 1.0x (never downscaled via canvas `scale(0.75f)` into a smaller RenderNode) because
 * child AGSL `RuntimeShader` `RenderEffect` surfaces (`SinglePassAgslLiquidGlass`) sample backdrop
 * pixels in unscaled local coordinates and HWUI clips their input at the parent RenderNode width.
 */
internal inline fun ContentDrawScope.drawDualFaceFlipCachedFace(
    progress: Float,
    isFrontFace: Boolean,
    slot: DualFaceFlipFaceCacheSlot,
    expectedSignature: Int,
    densityVal: Float,
    visuals: DualFaceFlipVisuals,
    crossinline drawCardBackdrop: DrawScope.() -> Unit,
) {
    val t = progress.coerceIn(0f, 1f)
    if (isFrontFace) {
        if (t >= 0.5f) return
    } else {
        if (t < 0.5f) return
    }
    if (t in DUAL_FACE_FLIP_REST_LOW..DUAL_FACE_FLIP_REST_HIGH) {
        val wPx = size.width.roundToInt()
        val hPx = size.height.roundToInt()
        if (wPx > 0 && hPx > 0) {
            val sz = IntSize(wPx, hPx)
            val frozenBmp = slot.frozenBitmap
            if (frozenBmp != null &&
                !slot.dirty &&
                slot.frozenBitmapSize == sz &&
                slot.frozenBitmapSignature == expectedSignature
            ) {
                val lift = sin(t * PI).toFloat().coerceIn(0f, 1f)
                drawImage(
                    image = frozenBmp,
                    dstSize = sz,
                    filterQuality = FilterQuality.Low,
                )
                drawDualFaceFlipCardRim(lift = lift, densityVal = densityVal, visuals = visuals)
                return
            }
            if (!slot.recorded || slot.dirty || slot.size != sz || slot.signature != expectedSignature) {
                slot.clearFrozenBitmap()
                slot.layer.compositingStrategy = CompositingStrategy.Offscreen
                val prevFaceCoords = activeDualFaceFlipFaceCoords
                activeDualFaceFlipFaceCoords = slot.faceCoords
                try {
                    // Record the static card backdrop (canvasBg + frozen waterfall + bottom glow)
                    // INSIDE `slot.layer` so every 144Hz flip frame blits ONE single opaque GPU quad
                    // instead of 2x full-screen overdraw + per-frame waterfall DisplayList replay!
                    slot.layer.record(size = sz) {
                        drawCardBackdrop()
                        this@drawDualFaceFlipCachedFace.drawContent()
                    }
                } finally {
                    activeDualFaceFlipFaceCoords = prevFaceCoords
                }
                slot.recorded = true
                slot.dirty = false
                slot.size = sz
                slot.signature = expectedSignature
            }
            val lift = sin(t * PI).toFloat().coerceIn(0f, 1f)
            drawLayer(slot.layer)
            drawDualFaceFlipCardRim(lift = lift, densityVal = densityVal, visuals = visuals)
            return
        }
    }
    drawContent()
}

/**
 * Thick-card 3D lighting overlay (bevel shading + sweeping specular sheen + 4.5dp rotating glass edge).
 */
internal fun DrawScope.drawDualFaceFlipThickSpecularLighting(
    progress: Float,
    isFrontFace: Boolean,
    isDark: Boolean,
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
    val bevelDark = (if (isDark) 0.22f else 0.11f) * angleFrac * angleFrac
    if (bevelDark > 0.002f) {
        drawRect(Color.Black.copy(alpha = bevelDark))
    }
    val sheenCenterX = size.width * if (isFrontFace) (1.15f - angleFrac * 1.30f) else (angleFrac * 1.30f - 0.15f)
    val sheenBrush = visuals.resolveSheenBrush(size)
    withTransform({
        translate(left = sheenCenterX)
    }) {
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
            translate(left = size.width - edgeBandW)
            scale(scaleX = edgeBandW, scaleY = 1f, pivot = Offset.Zero)
        }) {
            drawRect(
                brush = visuals.rightThickEdgeBrush,
                topLeft = Offset.Zero,
                size = Size(1f, size.height),
                alpha = lift,
            )
        }
    } else {
        withTransform({
            scale(scaleX = edgeBandW, scaleY = 1f, pivot = Offset.Zero)
        }) {
            drawRect(
                brush = visuals.leftThickEdgeBrush,
                topLeft = Offset.Zero,
                size = Size(1f, size.height),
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
