package com.squartor.reader.ui.reader

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal const val DEFAULT_MANGA_LOUPE_ZOOM = 2.2f
internal val DEFAULT_MANGA_LOUPE_DIAMETER = 136.dp

/**
 * Pure JVM-testable geometry describing the circular loupe placement and exact bitmap blit slice.
 */
internal data class MangaLoupeBlitPlan(
    val srcOffsetX: Int,
    val srcOffsetY: Int,
    val srcWidth: Int,
    val srcHeight: Int,
    val dstOffsetX: Int,
    val dstOffsetY: Int,
    val dstWidth: Int,
    val dstHeight: Int,
)

/**
 * State holder for the long-press Liquid Glass manga magnifier loupe.
 * Retains the last bitmap & coordinates after [dismiss] so the spring exit animation stays smooth.
 */
@Stable
class MangaLoupeState {
    var isActive: Boolean by mutableStateOf(false)
        private set
    var imageBitmap: ImageBitmap? by mutableStateOf(null)
        private set
    var imageBoundsInOverlay: Rect by mutableStateOf(Rect.Zero)
        private set
    var touchInOverlay: Offset by mutableStateOf(Offset.Zero)
        private set
    var zoomFactor: Float by mutableFloatStateOf(DEFAULT_MANGA_LOUPE_ZOOM)
        private set

    fun show(
        bitmap: ImageBitmap,
        imageBounds: Rect,
        touchPosition: Offset,
        zoom: Float = DEFAULT_MANGA_LOUPE_ZOOM,
    ) {
        imageBitmap = bitmap
        imageBoundsInOverlay = imageBounds
        touchInOverlay = touchPosition
        zoomFactor = zoom.coerceIn(1.5f, 4.0f)
        isActive = true
    }

    fun move(touchPosition: Offset) {
        if (isActive) {
            touchInOverlay = touchPosition
        }
    }

    fun dismiss() {
        isActive = false
    }
}

@Composable
fun rememberMangaLoupeState(): MangaLoupeState = remember { MangaLoupeState() }

/**
 * Computes the on-screen center of the circular loupe above the user's finger with strict screen-edge
 * clamping and automatic horizontal sidestep near the top edge so the thumb never covers the lens.
 */
internal fun computeMangaLoupeCenter(
    touch: Offset,
    containerWidthPx: Float,
    containerHeightPx: Float,
    lensRadiusPx: Float,
    fingerClearancePx: Float,
    edgeMarginPx: Float,
    topSafeInsetPx: Float = 0f,
): Offset {
    val safeW = containerWidthPx.coerceAtLeast(lensRadiusPx * 2f + 2f)
    val safeH = containerHeightPx.coerceAtLeast(lensRadiusPx * 2f + 2f)
    val minX = (edgeMarginPx + lensRadiusPx).coerceAtMost(safeW * 0.5f)
    val maxX = (safeW - edgeMarginPx - lensRadiusPx).coerceAtLeast(minX)
    val minY = (topSafeInsetPx + edgeMarginPx + lensRadiusPx).coerceAtMost(safeH * 0.5f)
    val maxY = (safeH - edgeMarginPx - lensRadiusPx).coerceAtLeast(minY)

    val preferredY = touch.y - lensRadiusPx - fingerClearancePx
    val clampedY = preferredY.coerceIn(minY, maxY)
    val preferredX = if (preferredY < minY && (touch.y - clampedY) < lensRadiusPx * 0.85f) {
        // Near the very top edge: sidestep laterally toward the wider side of the screen
        val shift = lensRadiusPx * 1.18f
        if (touch.x < safeW * 0.5f) touch.x + shift else touch.x - shift
    } else {
        touch.x
    }
    return Offset(
        x = preferredX.coerceIn(minX, maxX),
        y = clampedY,
    )
}

/**
 * Computes the exact undistorted source/destination bitmap rectangles inside lens-local coordinates
 * (`0..lensDiameterPx`) for magnifying [touch] by [zoomFactor]. Returns null if the bitmap lies
 * completely outside the loupe aperture.
 */
internal fun computeMangaLoupeBlitPlan(
    bitmapWidth: Int,
    bitmapHeight: Int,
    imageBounds: Rect,
    touch: Offset,
    lensDiameterPx: Float,
    zoomFactor: Float,
): MangaLoupeBlitPlan? {
    if (bitmapWidth <= 0 || bitmapHeight <= 0 ||
        imageBounds.width <= 1f || imageBounds.height <= 1f ||
        lensDiameterPx <= 1f
    ) {
        return null
    }
    val safeZoom = zoomFactor.coerceIn(1.25f, 4.5f)
    val lensRadius = lensDiameterPx * 0.5f
    val u = ((touch.x - imageBounds.left) / imageBounds.width).coerceIn(0f, 1f)
    val v = ((touch.y - imageBounds.top) / imageBounds.height).coerceIn(0f, 1f)

    val zoomedImgW = imageBounds.width * safeZoom
    val zoomedImgH = imageBounds.height * safeZoom
    val fullDstLeft = lensRadius - u * zoomedImgW
    val fullDstTop = lensRadius - v * zoomedImgH
    val fullDstRight = fullDstLeft + zoomedImgW
    val fullDstBottom = fullDstTop + zoomedImgH

    // Intersect zoomed image rect with visible lens aperture [0..lensDiameterPx]
    val visLeft = max(0f, fullDstLeft)
    val visTop = max(0f, fullDstTop)
    val visRight = min(lensDiameterPx, fullDstRight)
    val visBottom = min(lensDiameterPx, fullDstBottom)
    if (visRight <= visLeft + 0.5f || visBottom <= visTop + 0.5f) return null

    val invZoomedW = bitmapWidth.toFloat() / zoomedImgW
    val invZoomedH = bitmapHeight.toFloat() / zoomedImgH

    val rawSrcLeft = ((visLeft - fullDstLeft) * invZoomedW).coerceIn(0f, bitmapWidth.toFloat())
    val rawSrcTop = ((visTop - fullDstTop) * invZoomedH).coerceIn(0f, bitmapHeight.toFloat())
    val rawSrcRight = ((visRight - fullDstLeft) * invZoomedW).coerceIn(rawSrcLeft, bitmapWidth.toFloat())
    val rawSrcBottom = ((visBottom - fullDstTop) * invZoomedH).coerceIn(rawSrcTop, bitmapHeight.toFloat())

    val srcL = floor(rawSrcLeft).toInt().coerceIn(0, (bitmapWidth - 1).coerceAtLeast(0))
    val srcT = floor(rawSrcTop).toInt().coerceIn(0, (bitmapHeight - 1).coerceAtLeast(0))
    val srcR = ceil(rawSrcRight).toInt().coerceIn((srcL + 1).coerceAtMost(bitmapWidth), bitmapWidth)
    val srcB = ceil(rawSrcBottom).toInt().coerceIn((srcT + 1).coerceAtMost(bitmapHeight), bitmapHeight)
    val srcW = (srcR - srcL).coerceAtLeast(1)
    val srcH = (srcB - srcT).coerceAtLeast(1)

    // Align destination rect precisely to the integer-snapped source pixel grid to prevent subpixel jitter
    val pxToDstX = zoomedImgW / bitmapWidth.toFloat()
    val pxToDstY = zoomedImgH / bitmapHeight.toFloat()
    val dstL = (fullDstLeft + srcL * pxToDstX).roundToInt()
    val dstT = (fullDstTop + srcT * pxToDstY).roundToInt()
    val dstR = (fullDstLeft + srcR * pxToDstX).roundToInt().coerceAtLeast(dstL + 1)
    val dstB = (fullDstTop + srcB * pxToDstY).roundToInt().coerceAtLeast(dstT + 1)

    return MangaLoupeBlitPlan(
        srcOffsetX = srcL,
        srcOffsetY = srcT,
        srcWidth = srcW,
        srcHeight = srcH,
        dstOffsetX = dstL,
        dstOffsetY = dstT,
        dstWidth = dstR - dstL,
        dstHeight = dstB - dstT,
    )
}

/**
 * Subtle peripheral Fresnel optical bevel shader for [SurfaceMaterialMode.liquidGlass] on API 33+.
 * Keeps the central 78% of the lens optically flat (zero text distortion on small kanji/furigana)
 * while adding delicate spherical rim refraction & micro-dispersion along the outer glass bevel.
 */
internal const val AGSL_MANGA_LOUPE_BEVEL_SHADER: String = """
uniform shader uContent;
uniform float2 uCenter;
uniform float uRadius;

half4 main(float2 fragCoord) {
    float2 delta = fragCoord - uCenter;
    float dist = length(delta);
    float rNorm = dist / max(uRadius, 1.0);
    if (rNorm <= 0.78 || rNorm >= 1.0) {
        return uContent.eval(fragCoord);
    }
    float edgeT = smoothstep(0.78, 1.0, rNorm);
    float2 dir = delta / max(dist, 0.001);
    float bendPx = edgeT * edgeT * uRadius * 0.095;
    float dispPx = edgeT * 1.15;
    float2 baseCoord = fragCoord - dir * bendPx;
    half4 cG = uContent.eval(baseCoord);
    half rCh = uContent.eval(baseCoord + dir * dispPx).r;
    half bCh = uContent.eval(baseCoord - dir * dispPx).b;
    return half4(rCh, cG.g, bCh, cG.a);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class MangaLoupeBevelEffectCache {
    var lastRadiusPx = -1f
    var effect: RenderEffect? = null

    fun getOrCreate(shader: RuntimeShader, radiusPx: Float): RenderEffect {
        val existing = effect
        if (existing != null && kotlin.math.abs(lastRadiusPx - radiusPx) <= 0.5f) {
            return existing
        }
        shader.setFloatUniform("uCenter", radiusPx, radiusPx)
        shader.setFloatUniform("uRadius", radiusPx)
        val created = AndroidRenderEffect.createRuntimeShaderEffect(
            shader,
            "uContent",
        ).asComposeRenderEffect()
        lastRadiusPx = radiusPx
        effect = created
        return created
    }
}

/**
 * Renders the circular optical Liquid Glass magnifier loupe tracking the active manga long-press.
 *
 * Adapts cleanly across Dark/Light paper themes and all 3 [SurfaceMaterialMode] tiers:
 * - [SurfaceMaterialMode.liquidGlass]: peripheral Fresnel edge refraction + micro-dispersion + glass rim
 * - [SurfaceMaterialMode.frostedGlass]: crisp optical zoom + frosted specular glass bezel (no AGSL shader)
 * - [SurfaceMaterialMode.cleanMinimal]: crisp optical zoom + minimalist ceramic hairline bezel + elevation shadow
 */
@Composable
fun MangaLoupeLensOverlay(
    state: MangaLoupeState,
    paperBackground: Color,
    isDarkSurface: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    lensDiameter: Dp = DEFAULT_MANGA_LOUPE_DIAMETER,
    fingerClearance: Dp = 44.dp,
    topSafeInset: Dp = 0.dp,
) {
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val density = LocalDensity.current
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }

    val scale by animateFloatAsState(
        targetValue = if (state.isActive) 1f else 0f,
        animationSpec = when {
            powerSave -> tween(durationMillis = 90, easing = FastOutSlowInEasing)
            state.isActive -> spring(dampingRatio = 0.64f, stiffness = 460f)
            else -> spring(dampingRatio = 0.92f, stiffness = 560f)
        },
        label = "mangaLoupeScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (state.isActive) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (state.isActive) 110 else 120,
            easing = FastOutSlowInEasing,
        ),
        label = "mangaLoupeAlpha",
    )

    val bitmap = state.imageBitmap
    if ((!state.isActive && scale <= 0.01f && alpha <= 0.01f) || bitmap == null) {
        return
    }

    val useLiquidBevelShader = surfaceMaterial.usesOpticalRefraction &&
        !powerSave &&
        !isRobolectric &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val bevelShader = remember(useLiquidBevelShader) {
        if (useLiquidBevelShader && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(AGSL_MANGA_LOUPE_BEVEL_SHADER) }.getOrNull()
        } else {
            null
        }
    }
    val bevelCache = remember(useLiquidBevelShader) {
        if (useLiquidBevelShader && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            MangaLoupeBevelEffectCache()
        } else {
            null
        }
    }

    val lensDiameterPx = with(density) { lensDiameter.toPx() }
    val lensRadiusPx = lensDiameterPx * 0.5f
    val fingerClearancePx = with(density) { fingerClearance.toPx() }
    val edgeMarginPx = with(density) { 14.dp.toPx() }
    val topSafeInsetPx = with(density) { topSafeInset.toPx() }
    val shadowPadDp = 18.dp
    val shadowPadPx = with(density) { shadowPadDp.toPx() }
    val clipCirclePath = remember { Path() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerWPx = with(density) { maxWidth.toPx() }
        val containerHPx = with(density) { maxHeight.toPx() }
        val lensCenter = computeMangaLoupeCenter(
            touch = state.touchInOverlay,
            containerWidthPx = containerWPx,
            containerHeightPx = containerHPx,
            lensRadiusPx = lensRadiusPx,
            fingerClearancePx = fingerClearancePx,
            edgeMarginPx = edgeMarginPx,
            topSafeInsetPx = topSafeInsetPx,
        )
        val blitPlan = computeMangaLoupeBlitPlan(
            bitmapWidth = bitmap.width,
            bitmapHeight = bitmap.height,
            imageBounds = state.imageBoundsInOverlay,
            touch = state.touchInOverlay,
            lensDiameterPx = lensDiameterPx,
            zoomFactor = state.zoomFactor,
        )

        val bevelEffect = if (
            useLiquidBevelShader &&
            bevelShader != null &&
            bevelCache != null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            bevelCache.getOrCreate(bevelShader, lensRadiusPx)
        } else {
            null
        }

        // Outer host includes soft drop-shadow margin without clipping the shadow
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (lensCenter.x - lensRadiusPx - shadowPadPx).roundToInt(),
                        y = (lensCenter.y - lensRadiusPx - shadowPadPx).roundToInt(),
                    )
                }
                .size(lensDiameter + shadowPadDp * 2)
                .graphicsLayer {
                    val s = (0.35f + 0.65f * scale).coerceIn(0.01f, 1.15f)
                    scaleX = s
                    scaleY = s
                    this.alpha = alpha.coerceIn(0f, 1f)
                },
        ) {
            // Layer 0: Soft elevation ambient & directional shadow
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width * 0.5f, size.height * 0.5f + 4.dp.toPx())
                val shadowRadius = lensRadiusPx + shadowPadPx * 0.92f
                val shadowCoreAlpha = if (isDarkSurface) 0.52f else 0.24f
                val shadowMidAlpha = if (isDarkSurface) 0.22f else 0.10f
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color.Black.copy(alpha = shadowCoreAlpha),
                        0.68f to Color.Black.copy(alpha = shadowMidAlpha),
                        1.0f to Color.Transparent,
                        center = center,
                        radius = shadowRadius,
                    ),
                    radius = shadowRadius,
                    center = center,
                )
            }

            // Layer 1: Magnified bitmap aperture (optionally wrapped with Liquid Glass Fresnel edge bevel)
            Canvas(
                modifier = Modifier
                    .offset { IntOffset(shadowPadPx.roundToInt(), shadowPadPx.roundToInt()) }
                    .size(lensDiameter)
                    .graphicsLayer {
                        renderEffect = bevelEffect
                    },
            ) {
                val r = size.minDimension * 0.5f
                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                clipCirclePath.rewind()
                clipCirclePath.addOval(Rect(c.x - r, c.y - r, c.x + r, c.y + r))
                clipPath(clipCirclePath) {
                    drawRect(color = paperBackground)
                    if (blitPlan != null) {
                        drawImage(
                            image = bitmap,
                            srcOffset = IntOffset(blitPlan.srcOffsetX, blitPlan.srcOffsetY),
                            srcSize = IntSize(blitPlan.srcWidth, blitPlan.srcHeight),
                            dstOffset = IntOffset(blitPlan.dstOffsetX, blitPlan.dstOffsetY),
                            dstSize = IntSize(blitPlan.dstWidth, blitPlan.dstHeight),
                            filterQuality = FilterQuality.High,
                        )
                    }
                }
            }

            // Layer 2: Optical Fresnel glass rim, subtle top specular dome & contrast hairline bezel
            Canvas(
                modifier = Modifier
                    .offset { IntOffset(shadowPadPx.roundToInt(), shadowPadPx.roundToInt()) }
                    .size(lensDiameter),
            ) {
                val r = size.minDimension * 0.5f
                val c = Offset(size.width * 0.5f, size.height * 0.5f)

                if (surfaceMaterial != SurfaceMaterialMode.cleanMinimal) {
                    // Subtle inner Fresnel glass rim sheen (100% transparent across central 74% for sharp text)
                    val rimSheenTint = if (isDarkSurface) {
                        Color.White.copy(alpha = 0.14f)
                    } else {
                        Color.White.copy(alpha = 0.28f)
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to Color.Transparent,
                            0.74f to Color.Transparent,
                            0.92f to rimSheenTint.copy(alpha = rimSheenTint.alpha * 0.45f),
                            1.0f to rimSheenTint,
                            center = c,
                            radius = r,
                        ),
                        radius = r,
                        center = c,
                    )

                    // Delicate top specular highlight arc simulating convex optical glass curvature
                    val arcInset = 2.4.dp.toPx()
                    drawArc(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDarkSurface) 0.56f else 0.78f),
                                Color.Transparent,
                            ),
                            startY = arcInset,
                            endY = r * 0.65f,
                        ),
                        startAngle = 212f,
                        sweepAngle = 116f,
                        useCenter = false,
                        topLeft = Offset(arcInset, arcInset),
                        size = androidx.compose.ui.geometry.Size(
                            (size.width - arcInset * 2f).coerceAtLeast(1f),
                            (size.height - arcInset * 2f).coerceAtLeast(1f),
                        ),
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
                    )
                }

                // Dual-tone contrast rim: stays crisp on both white comic pages and pure-black night backgrounds
                val outerStrokePx = if (surfaceMaterial == SurfaceMaterialMode.cleanMinimal) 1.5.dp.toPx() else 1.25.dp.toPx()
                val rimBrush = when {
                    surfaceMaterial == SurfaceMaterialMode.cleanMinimal && isDarkSurface -> Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.14f)),
                    )
                    surfaceMaterial == SurfaceMaterialMode.cleanMinimal -> Brush.verticalGradient(
                        listOf(Color(0xFF1C1C1E).copy(alpha = 0.22f), Color(0xFF1C1C1E).copy(alpha = 0.12f)),
                    )
                    isDarkSurface -> Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.62f),
                            accentColor.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.22f),
                        ),
                    )
                    else -> Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.92f),
                            Color(0xFF1C1C1E).copy(alpha = 0.18f),
                            Color(0xFF1C1C1E).copy(alpha = 0.26f),
                        ),
                    )
                }
                drawCircle(
                    brush = rimBrush,
                    radius = r - outerStrokePx * 0.5f,
                    center = c,
                    style = Stroke(width = outerStrokePx),
                )

                // Ultra-thin outer contrast anchor ring on light paper so glass edge never blends into white margins
                if (!isDarkSurface && surfaceMaterial != SurfaceMaterialMode.cleanMinimal) {
                    val hairlinePx = 0.6.dp.toPx()
                    drawCircle(
                        color = Color(0xFF1C1C1E).copy(alpha = 0.13f),
                        radius = r - hairlinePx * 0.5f,
                        center = c,
                        style = Stroke(width = hairlinePx),
                    )
                }
            }
        }
    }
}
