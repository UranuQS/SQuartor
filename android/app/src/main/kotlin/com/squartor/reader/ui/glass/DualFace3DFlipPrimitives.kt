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
import androidx.compose.ui.graphics.drawscope.clipRect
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
import kotlin.math.roundToInt

internal const val DUAL_FACE_FLIP_REST_LOW = 0.0004f
internal const val DUAL_FACE_FLIP_REST_HIGH = 0.9996f

/**
 * Under the T1 vertical Sheet Deck, the Back face sheet (`Discovery` / `AnnotationsWall`) sits
 * physically above the Front face across the entire flight (`t > DUAL_FACE_FLIP_REST_LOW`).
 * SharedTopChromeBar switches to Back capsules for `t > DUAL_FACE_FLIP_REST_LOW` and rides
 * vertically inside the rising/descending sheet, while Front keeps its own top-bar snapshot.
 */
internal fun isDualFaceBackChromeActive(progress: Float): Boolean =
    progress.coerceIn(0f, 1f) > DUAL_FACE_FLIP_REST_LOW

internal fun computeDualFaceBackSheetTranslationYPx(
    progress: Float,
    rootHeightPx: Float,
): Float {
    val t = progress.coerceIn(0f, 1f)
    if (t <= DUAL_FACE_FLIP_REST_LOW || t >= DUAL_FACE_FLIP_REST_HIGH || rootHeightPx <= 1f) {
        return 0f
    }
    return (1f - t) * rootHeightPx
}

/**
 * Tucks the rising/descending Back-sheet top capsules smoothly as they enter behind the top edge
 * of the floating Bottom Dock (`t in 0.16..0.22`) so no icon ever peeks through the Dock-orb gap
 * or below the Dock inside the system gesture bar strip.
 */
internal fun computeDualFaceBackSheetChromeAlpha(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    if (t <= DUAL_FACE_FLIP_REST_LOW || t >= DUAL_FACE_FLIP_REST_HIGH) return 1f
    return dualFaceSmoothstep(0.16f, 0.22f, t)
}

internal fun computeDualFaceTopBarThemeKey(
    isLight: Boolean,
    primaryArgb: Int,
    surfaceMaterialOrdinal: Int,
    glassBlurLevel: Float,
): Int {
    var h = if (isLight) 1 else 0
    h = 31 * h + primaryArgb
    h = 31 * h + surfaceMaterialOrdinal
    h = 31 * h + (glassBlurLevel * 100f).roundToInt()
    return h
}

private const val DUAL_FACE_FLIP_OFFSCREEN_PARK_PX = -10000
private const val DUAL_FACE_DECK_RECEDE_SCALE_DROP = 0.05f
private const val DUAL_FACE_DECK_RECEDE_LIFT_DP = 12f
private const val DUAL_FACE_DECK_SHEET_CORNER_DP = 32f
private const val DUAL_FACE_DECK_RECEDE_CORNER_DP = 24f
private const val DUAL_FACE_FLIP_BOTTOM_GLOW_ALPHA = 0.085f

private fun dualFaceSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val u = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}

/**
 * Shared T1 vertical iOS Sheet Deck spring spec for dual-face root tabs
 * (`ReadingNowScreen <-> Discovery` & `StatsPoster <-> AnnotationsWall`, ~350ms critical-damped glide).
 */
internal fun dualFace3DFlipAnimationSpec(powerSave: Boolean): AnimationSpec<Float> =
    if (powerSave) {
        tween(durationMillis = 180, easing = FastOutSlowInEasing)
    } else {
        spring(dampingRatio = 0.92f, stiffness = 340f, visibilityThreshold = DUAL_FACE_FLIP_REST_LOW)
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
 * Dynamic sheet-deck rounded top corner shape for T1 vertical transitions:
 * `32.dp` top corners while gliding up/down, opening seamlessly to `0.dp` flush with screen corners on settle.
 */
@Composable
internal fun rememberDualFaceFlipCardShape(
    progressState: State<Float>,
    densityVal: Float,
): RoundedCornerShape = remember(progressState, densityVal) {
    val topCorner = object : CornerSize {
        override fun toPx(shapeSize: Size, density: Density): Float {
            val t = progressState.value.coerceIn(0f, 1f)
            if (t <= DUAL_FACE_FLIP_REST_LOW || t >= DUAL_FACE_FLIP_REST_HIGH) {
                return 0f
            }
            val openT = 1f - dualFaceSmoothstep(0.84f, 0.995f, t)
            return DUAL_FACE_DECK_SHEET_CORNER_DP * densityVal * openT
        }
    }
    RoundedCornerShape(
        topStart = topCorner,
        topEnd = topCorner,
        bottomEnd = CornerSize(0.dp),
        bottomStart = CornerSize(0.dp),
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
 * Applies T1 Vertical Physical Sheet Deck transform (iOS Sheet Deck, 0% double exposure):
 * - Back face (`Discovery` / `AnnotationsWall`): 100% opaque sheet gliding vertically from bottom (`height -> 0`).
 * - Front face (`ReadingNow` / `PosterWall`): stays 100% opaque while receding smoothly (`1.0 -> 0.95` scale,
 *   subtle `12dp` upward recess) behind the rising sheet.
 */
internal fun GraphicsLayerScope.applyDualFace3DFlipTransform(
    progress: Float,
    isFrontFace: Boolean,
    densityVal: Float,
) {
    val t = progress.coerceIn(0f, 1f)
    rotationY = 0f
    rotationX = 0f
    translationX = 0f
    compositingStrategy = ScopeCompositingStrategy.Auto
    if (isFrontFace) {
        if (t >= DUAL_FACE_FLIP_REST_HIGH) {
            alpha = 0f
            translationY = -DUAL_FACE_DECK_RECEDE_LIFT_DP * densityVal
            scaleX = 1f - DUAL_FACE_DECK_RECEDE_SCALE_DROP
            scaleY = 1f - DUAL_FACE_DECK_RECEDE_SCALE_DROP
            clip = false
            shape = RectangleShape
        } else if (t <= DUAL_FACE_FLIP_REST_LOW) {
            alpha = 1f
            translationY = 0f
            scaleX = 1f
            scaleY = 1f
            clip = false
            shape = RectangleShape
        } else {
            val s = 1f - DUAL_FACE_DECK_RECEDE_SCALE_DROP * t
            alpha = 1f
            translationY = -DUAL_FACE_DECK_RECEDE_LIFT_DP * densityVal * t
            scaleX = s
            scaleY = s
            clip = false
            shape = RectangleShape
        }
    } else {
        if (t <= DUAL_FACE_FLIP_REST_LOW) {
            alpha = 0f
            translationY = size.height
            scaleX = 1f
            scaleY = 1f
            clip = false
            shape = RectangleShape
        } else if (t >= DUAL_FACE_FLIP_REST_HIGH) {
            alpha = 1f
            translationY = 0f
            scaleX = 1f
            scaleY = 1f
            clip = false
            shape = RectangleShape
        } else {
            alpha = 1f
            translationY = (1f - t) * size.height
            scaleX = 1f
            scaleY = 1f
            clip = false
            shape = RectangleShape
        }
    }
}

private val DUAL_FACE_RECEDE_FRONT_SHAPE = RoundedCornerShape(DUAL_FACE_DECK_RECEDE_CORNER_DP.dp)

/**
 * Applies rounded hardware outline clipping during T1 vertical Sheet Deck motion:
 * - Rising Back sheet uses dynamic [flipCardShape] (`32dp -> 0dp` top corners).
 * - Receding Front face clips cleanly to `24dp` rounded corners while scaled down (`1.0 -> 0.95`).
 */
internal fun GraphicsLayerScope.applyDualFace3DFlipFlatClip(
    progress: Float,
    isFrontFace: Boolean,
    flipCardShape: Shape,
) {
    val t = progress.coerceIn(0f, 1f)
    if (t <= DUAL_FACE_FLIP_REST_LOW || t >= DUAL_FACE_FLIP_REST_HIGH) {
        clip = false
        shape = RectangleShape
    } else if (isFrontFace) {
        clip = t > 0.01f
        shape = if (clip) DUAL_FACE_RECEDE_FRONT_SHAPE else RectangleShape
    } else {
        clip = true
        shape = flipCardShape
    }
}

/**
 * Stage backdrop behind the receding Front face during T1 vertical Sheet Deck motion:
 * subtly deepens as the Front face scales back (`1.0 -> 0.95`, `24dp` corners) so the physical
 * depth separation reads crisply in both light and dark themes with zero pop at `t = 0` or `t = 1`.
 */
@Suppress("UNUSED_PARAMETER")
internal fun DrawScope.drawDualFaceFlipStageBackdrop(
    progress: Float,
    canvasBg: Color,
    isDark: Boolean,
    densityVal: Float,
    stageShadowBrush: Brush,
) {
    drawRect(canvasBg)
    val t = progress.coerceIn(0f, 1f)
    if (t > DUAL_FACE_FLIP_REST_LOW && t < DUAL_FACE_FLIP_REST_HIGH) {
        val depthAlpha = (if (isDark) 0.42f else 0.14f) * t
        if (depthAlpha > 0.002f) {
            drawRect(Color.Black.copy(alpha = depthAlpha))
        }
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
    val liveOffsetInvalidationProvider: (() -> Float)? = null,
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
@Suppress("UNUSED_PARAMETER")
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
        if (t >= DUAL_FACE_FLIP_REST_HIGH) return
    } else {
        if (t <= DUAL_FACE_FLIP_REST_LOW) return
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
                drawImage(
                    image = frozenBmp,
                    dstSize = sz,
                    filterQuality = FilterQuality.Low,
                )
                return
            }
            if (!slot.recorded || slot.dirty || slot.size != sz || slot.signature != expectedSignature) {
                slot.clearFrozenBitmap()
                slot.layer.compositingStrategy = CompositingStrategy.Offscreen
                val prevFaceCoords = activeDualFaceFlipFaceCoords
                activeDualFaceFlipFaceCoords = slot.faceCoords
                try {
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
            drawLayer(slot.layer)
            return
        }
    }
    drawContent()
}

/**
 * T1 vertical Sheet Deck depth dim scrim on the receding Front face (`12%` light / `22%` dark)
 * and crisp hairline top-edge highlight on the rising Back sheet (`ReadingNowScreen`).
 */
@Suppress("UNUSED_PARAMETER")
internal fun DrawScope.drawDualFaceFlipThickSpecularLighting(
    progress: Float,
    isFrontFace: Boolean,
    isDark: Boolean,
    densityVal: Float,
    visuals: DualFaceFlipVisuals,
) {
    val t = progress.coerceIn(0f, 1f)
    if (t <= DUAL_FACE_FLIP_REST_LOW || t >= DUAL_FACE_FLIP_REST_HIGH) return
    if (isFrontFace) {
        val peakDim = if (isDark) 0.22f else 0.12f
        val dimAlpha = (peakDim * t).coerceIn(0f, 0.30f)
        if (dimAlpha > 0.002f) {
            drawRect(color = Color.Black.copy(alpha = dimAlpha))
        }
    } else {
        val rimFade = (1f - dualFaceSmoothstep(0.84f, 0.995f, t)).coerceIn(0f, 1f)
        if (rimFade > 0.005f) {
            val radiusPx = DUAL_FACE_DECK_SHEET_CORNER_DP * densityVal * rimFade
            val strokePx = (1.0f * densityVal).coerceAtLeast(1f)
            val rimColor = if (isDark) {
                Color.White.copy(alpha = 0.20f * rimFade)
            } else {
                Color.Black.copy(alpha = 0.08f * rimFade)
            }
            clipRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = (radiusPx + strokePx * 2f).coerceAtMost(size.height),
            ) {
                drawRoundRect(
                    color = rimColor,
                    topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                    size = Size(
                        (size.width - strokePx).coerceAtLeast(1f),
                        (size.height + radiusPx).coerceAtLeast(1f),
                    ),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = strokePx),
                )
            }
        }
    }
}

/**
 * T1 vertical Sheet Deck depth dim scrim on the receding Front PosterWall face (`StatsScreen`)
 * and subtle top separation rim on the rising AnnotationsWall sheet.
 */
internal fun DrawScope.drawDualFaceFlipSubtleBevelLighting(
    progress: Float,
    isFrontFace: Boolean,
) {
    val t = progress.coerceIn(0f, 1f)
    if (t <= DUAL_FACE_FLIP_REST_LOW || t >= DUAL_FACE_FLIP_REST_HIGH) return
    if (isFrontFace) {
        val dimAlpha = (0.16f * t).coerceIn(0f, 0.24f)
        if (dimAlpha > 0.002f) {
            drawRect(color = Color.Black.copy(alpha = dimAlpha))
        }
    } else {
        val rimFade = (1f - dualFaceSmoothstep(0.84f, 0.995f, t)).coerceIn(0f, 1f)
        if (rimFade > 0.005f) {
            val radiusPx = DUAL_FACE_DECK_SHEET_CORNER_DP * density * rimFade
            val strokePx = (1.0f * density).coerceAtLeast(1f)
            clipRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = (radiusPx + strokePx * 2f).coerceAtMost(size.height),
            ) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.16f * rimFade),
                    topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                    size = Size(
                        (size.width - strokePx).coerceAtLeast(1f),
                        (size.height + radiusPx).coerceAtLeast(1f),
                    ),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = strokePx),
                )
            }
        }
    }
}
