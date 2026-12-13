package com.squartor.reader.ui.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.SurfaceMaterialMode
import kotlin.math.abs

@Composable
internal fun rememberSharedPreBlurredVitroBackdrop(
    enabled: Boolean,
): SharedPreBlurredVitroBackdrop {
    val halfResLayer = rememberGraphicsLayer()
    val downsampleLayer = rememberGraphicsLayer()
    val bakedLayer = rememberGraphicsLayer()
    val bottomHalfResLayer = rememberGraphicsLayer()
    val bottomDownsampleLayer = rememberGraphicsLayer()
    val bottomBakedLayer = rememberGraphicsLayer()
    val outputLayer = rememberGraphicsLayer()
    val holder = remember(
        halfResLayer,
        downsampleLayer,
        bakedLayer,
        bottomHalfResLayer,
        bottomDownsampleLayer,
        bottomBakedLayer,
        outputLayer,
        enabled,
    ) {
        val backdrop = if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { cachedGlassBackdropCtor?.newInstance(outputLayer) }.getOrNull()
        } else {
            null
        }
        SharedPreBlurredVitroBackdrop(
            halfResLayer = halfResLayer,
            downsampleLayer = downsampleLayer,
            bakedLayer = bakedLayer,
            bottomHalfResLayer = bottomHalfResLayer,
            bottomDownsampleLayer = bottomDownsampleLayer,
            bottomBakedLayer = bottomBakedLayer,
            outputLayer = outputLayer,
            backdrop = backdrop,
        )
    }
    LaunchedEffect(holder, enabled) {
        if (!enabled) {
            holder.releaseOffscreen()
        }
    }
    androidx.compose.runtime.DisposableEffect(holder) {
        onDispose { holder.releaseOffscreen() }
    }
    return holder
}

/**
 * Native hardware-blit frosted glass surface for [SurfaceMaterialMode.frostedGlass]:
 * clips to [shape], translates to the pane's exact coordinates inside [holder], blits the shared
 * pre-blurred [SharedPreBlurredVitroBackdrop.outputLayer] in a single GPU texture draw call, and
 * layers a calibrated frosted veil + luminous hairline rim.
 * Zero Vitro `GlassNode`, zero AGSL `RuntimeShader`, zero per-pane `RenderEffect` FBO.
 */
@Composable
internal fun Modifier.nativePreBlurredFrostedSurface(
    shape: Shape,
    holder: SharedPreBlurredVitroBackdrop,
    veilColor: Color,
    luminanceLiftColor: Color,
    rimBrush: Brush?,
    fallbackColor: Color,
    suspended: Boolean = false,
    hidden: Boolean = false,
    rimWidthDp: Dp = 0.65.dp,
    backdropSampleRectProvider: ((LayoutCoordinates) -> Rect)? = null,
): Modifier {
    val paneCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val posTracker = remember {
        object {
            var x = Float.NaN
            var y = Float.NaN
            var w = -1
            var h = -1
        }
    }
    var coordsVersion by remember { mutableIntStateOf(0) }
    val latestHolder by rememberUpdatedState(holder)
    val latestVeil by rememberUpdatedState(veilColor)
    val latestLift by rememberUpdatedState(luminanceLiftColor)
    val latestRimBrush by rememberUpdatedState(rimBrush)
    val latestFallback by rememberUpdatedState(fallbackColor)
    val latestSuspended by rememberUpdatedState(suspended)
    val latestHidden by rememberUpdatedState(hidden)
    val latestRimWidthDp by rememberUpdatedState(rimWidthDp)
    val latestSampleRectProvider by rememberUpdatedState(backdropSampleRectProvider)
    val flipCoordCtx = LocalDualFaceFlipCoordContext.current
    val outlineCache = remember(shape) {
        object {
            var size: Size = Size.Unspecified
            var layoutDirection: LayoutDirection? = null
            var density: Float = -1f
            var cornerPx: Float = -1f
            var outline: Outline? = null
            val path: Path = Path()
            var strokePx: Float = -1f
            var stroke: Stroke? = null
        }
    }
    return this
        .onGloballyPositioned { coords ->
            paneCoordsRef[0] = coords
            if (flipCoordCtx?.isRotated() == true) return@onGloballyPositioned
            val pos = coords.positionInRoot()
            val sz = coords.size
            if (posTracker.x.isNaN() ||
                abs(pos.x - posTracker.x) > 0.25f ||
                abs(pos.y - posTracker.y) > 0.25f ||
                sz.width != posTracker.w ||
                sz.height != posTracker.h
            ) {
                posTracker.x = pos.x
                posTracker.y = pos.y
                posTracker.w = sz.width
                posTracker.h = sz.height
                coordsVersion++
            }
        }
        .drawBehind {
            @Suppress("UNUSED_EXPRESSION")
            coordsVersion
            @Suppress("UNUSED_EXPRESSION")
            latestHolder.readyTickState.intValue
            if (latestHidden || size.width <= 1f || size.height <= 1f) return@drawBehind
            val cornerProbe = if (shape is CornerBasedShape) shape.topStart.toPx(size, this) else -1f
            if (outlineCache.outline == null ||
                outlineCache.size != size ||
                outlineCache.layoutDirection != layoutDirection ||
                outlineCache.density != density ||
                abs(outlineCache.cornerPx - cornerProbe) > 0.25f
            ) {
                val created = shape.createOutline(size, layoutDirection, this)
                outlineCache.outline = created
                outlineCache.path.rewind()
                outlineCache.path.addOutline(created)
                outlineCache.size = size
                outlineCache.layoutDirection = layoutDirection
                outlineCache.density = density
                outlineCache.cornerPx = cornerProbe
            }
            val clipOutlinePath = outlineCache.path
            val outline = outlineCache.outline ?: return@drawBehind
            val h = latestHolder
            val bCoords = h.sourceCoords
            val pCoords = paneCoordsRef[0]
            val customRectProvider = latestSampleRectProvider
            val canSample = !latestSuspended &&
                h.hasBaked &&
                bCoords != null &&
                bCoords.isAttached &&
                (customRectProvider != null || (pCoords != null && pCoords.isAttached))
            if (canSample) {
                val sampleRect = if (customRectProvider != null) {
                    runCatching { customRectProvider(bCoords) }.getOrNull()
                        ?.takeIf {
                            it.left.isFinite() &&
                                it.top.isFinite() &&
                                it.width > 1f &&
                                it.height > 1f
                        }
                } else if (pCoords != null) {
                    val flatFlipRecording = flipCoordCtx?.isRotated() == true || activeDualFaceFlipFaceCoords != null
                    val p0 = resolveBackdropSampleOrigin(bCoords, pCoords, flipCoordCtx)
                    if (p0 != null && p0.x.isFinite() && p0.y.isFinite()) {
                        val p1 = if (flatFlipRecording) {
                            null
                        } else {
                            runCatching {
                                bCoords.localPositionOf(pCoords, Offset(size.width, size.height))
                            }.getOrNull()
                        }
                        val spanW = if (p1 != null && p1.x.isFinite()) (p1.x - p0.x) else size.width
                        val spanH = if (p1 != null && p1.y.isFinite()) (p1.y - p0.y) else size.height
                        Rect(
                            left = p0.x,
                            top = p0.y,
                            right = p0.x + if (spanW > 1f) spanW else size.width,
                            bottom = p0.y + if (spanH > 1f) spanH else size.height,
                        )
                    } else {
                        null
                    }
                } else {
                    null
                }
                if (sampleRect != null) {
                    val invSx = (size.width / sampleRect.width.coerceAtLeast(1f)).coerceIn(0.25f, 4f)
                    val invSy = (size.height / sampleRect.height.coerceAtLeast(1f)).coerceIn(0.25f, 4f)
                    clipPath(clipOutlinePath) {
                        withTransform({
                            if (abs(invSx - 1f) > 0.001f || abs(invSy - 1f) > 0.001f) {
                                scale(scaleX = invSx, scaleY = invSy, pivot = Offset.Zero)
                            }
                            translate(left = -sampleRect.left, top = -sampleRect.top)
                        }) {
                            val directBmp = h.directImageBitmap
                            val directSz = h.directImageSize
                            if (directBmp != null && directSz.width > 0 && directSz.height > 0) {
                                drawImage(
                                    image = directBmp,
                                    dstSize = directSz,
                                    filterQuality = FilterQuality.Low,
                                )
                            } else {
                                drawLayer(h.outputLayer)
                            }
                        }
                        val veil = latestVeil
                        if (veil.alpha > 0.002f) {
                            drawPath(path = clipOutlinePath, color = veil)
                        }
                        val lift = latestLift
                        if (lift.alpha > 0.002f) {
                            drawPath(path = clipOutlinePath, color = lift)
                        }
                    }
                } else {
                    drawOutline(outline = outline, color = latestFallback)
                }
            } else {
                drawOutline(outline = outline, color = latestFallback)
            }
            val brush = latestRimBrush
            if (brush != null) {
                val wPx = latestRimWidthDp.toPx().coerceAtLeast(1f)
                val stroke = outlineCache.stroke?.takeIf { abs(outlineCache.strokePx - wPx) < 0.05f }
                    ?: Stroke(width = wPx).also {
                        outlineCache.stroke = it
                        outlineCache.strokePx = wPx
                    }
                drawOutline(outline = outline, brush = brush, style = stroke)
            }
        }
}

private const val WATERFALL_GRADIENT_MAP_AGSL = """
uniform shader content;
uniform half3 cShadow;
uniform half3 cMid;
uniform half3 cHigh;
uniform half midPos;
half4 main(float2 coord) {
    half4 src = content.eval(coord);
    if (src.a <= 0.001) return src;
    half3 rgb = src.rgb / max(src.a, 0.001);
    half luma = clamp(dot(rgb, half3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
    luma = clamp((luma - 0.5) * 1.04 + 0.5, 0.0, 1.0);
    half3 mapped = (luma < midPos)
        ? mix(cShadow, cMid, luma / max(midPos, 0.01))
        : mix(cMid, cHigh, (luma - midPos) / max(1.0 - midPos, 0.01));
    return half4(mapped * src.a, src.a);
}
"""

/**
 * Hardware AGSL 3-anchor gradient map (`Duotone` / `Tritone`) on API 33+, avoiding muddy grey midtones
 * between cool shadows and warm cream-gold highlights. Returns null on API < 33 or non-gradient-map modes.
 */
@Composable
fun rememberWaterfallAgslRenderEffect(
    filter: com.squartor.reader.model.LightWaterfallFilter,
    wash: LightColorWashPalette,
    enabled: Boolean,
): RenderEffect? {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    if (filter != com.squartor.reader.model.LightWaterfallFilter.duotone &&
        filter != com.squartor.reader.model.LightWaterfallFilter.tritone
    ) {
        return null
    }
    val (cS, cM, cH, midPos) = when (filter) {
        com.squartor.reader.model.LightWaterfallFilter.duotone ->
            arrayOf(wash.duotoneShadow, wash.duotoneMid, wash.duotoneHighlight, 0.54f)
        else ->
            arrayOf(wash.tritoneShadow, wash.tritoneMid, wash.tritoneHighlight, 0.46f)
    }
    val sCol = cS as Color
    val mCol = cM as Color
    val hCol = cH as Color
    val mPos = midPos as Float
    return remember(filter, sCol, mCol, hCol, mPos) {
        runCatching {
            val shader = RuntimeShader(WATERFALL_GRADIENT_MAP_AGSL).apply {
                setFloatUniform("cShadow", sCol.red, sCol.green, sCol.blue)
                setFloatUniform("cMid", mCol.red, mCol.green, mCol.blue)
                setFloatUniform("cHigh", hCol.red, hCol.green, hCol.blue)
                setFloatUniform("midPos", mPos)
            }
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }.getOrNull()
    }
}

private const val WATERFALL_AURORA_WAVE_DISSOLVE_AGSL = """
uniform float2 iRes;
uniform float uTime;
uniform half3 cBridge;
uniform half3 cWarm;
uniform half3 cFloor;
uniform float uIsDark;
half4 main(float2 coord) {
    float u = coord.x / max(iRes.x, 1.0);
    float v = coord.y / max(iRes.y, 1.0);
    // Broad, lazy, ocean-silk rolling wave (~1.05 cycles across width, ~5.5:1 aspect — zero pointy spikes)
    float w1 = sin(u * 6.60 - uTime * 0.34);
    float w2 = sin(u * 10.40 - uTime * 0.19 + 1.8);
    float wave = 0.028 * w1 + 0.011 * w2;
    float yEnd = 0.625 + wave;
    float yStart = yEnd - 0.210;
    if (v <= yStart) return half4(0.0);
    if (v >= yEnd) return half4(cFloor, 1.0);
    float t = clamp((v - yStart) / max(yEnd - yStart, 0.001), 0.0, 1.0);
    float uPow = pow(t, 1.12);
    float q = uPow * uPow * uPow * (10.0 + uPow * (-15.0 + 6.0 * uPow));
    float a;
    if (uIsDark < 0.5) {
        // Light mode: OKLAB perceptual lightness compensation so mist glides cleanly into pure #FFFFFF
        float lBg = 0.704;
        float lT = lBg + (1.0 - lBg) * q;
        float cOut = pow(lT, 1.3636);
        a = clamp((cOut - 0.62) / 0.38, 0.0, 1.0);
    } else {
        // Dark mode: smooth C2 quintic veil carrying deep-jewel aurora sheen into pure OLED #000000
        a = q;
    }
    float sheen = 0.5 + 0.5 * sin(u * 6.28318 - uTime * 0.28 + 0.9);
    half3 veil = mix(cBridge, cWarm, half(sheen * (uIsDark < 0.5 ? 0.36 : 0.48)));
    float wm = clamp((t - (uIsDark < 0.5 ? 0.26 : 0.36)) / (uIsDark < 0.5 ? 0.58 : 0.50), 0.0, 1.0);
    float swm = wm * wm * (3.0 - 2.0 * wm);
    half3 col = mix(veil, cFloor, half(swm));
    return half4(col * half(a), half(a));
}
"""

class OrganicDissolveShaderState(
    val shader: RuntimeShader,
    val brush: androidx.compose.ui.graphics.ShaderBrush,
)

/**
 * Zero-FBO hardware AGSL 2D organic dissolve curtain (`auroraWave`) on API 33+ for both Light (#FFFFFF)
 * and Dark (#000000) modes. Drawn directly via [ShaderBrush] on Layer 2 Canvas (~0.15ms GPU, zero FBOs).
 */
@Composable
fun rememberWaterfallTransitionShader(
    transitionStyle: com.squartor.reader.model.LightWaterfallTransitionStyle,
    wash: LightColorWashPalette,
    isLight: Boolean,
    enabled: Boolean,
    darkFloorColor: Color = Color(0xFF0A0B0F),
): OrganicDissolveShaderState? {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    if (transitionStyle != com.squartor.reader.model.LightWaterfallTransitionStyle.auroraWave) return null
    val cBridge = wash.dissolveBridge
    val cFloor = if (isLight) Color.White else darkFloorColor
    val cWarm = remember(wash.auroraOrb2, isLight, darkFloorColor) {
        if (isLight) lerpColor(Color.White, wash.auroraOrb2, 0.36f)
        else lerpColor(darkFloorColor, wash.auroraOrb2, 0.72f)
    }
    val state = remember {
        runCatching {
            val rs = RuntimeShader(WATERFALL_AURORA_WAVE_DISSOLVE_AGSL)
            OrganicDissolveShaderState(rs, androidx.compose.ui.graphics.ShaderBrush(rs))
        }.getOrNull()
    }
    if (state != null) {
        state.shader.setFloatUniform("cBridge", cBridge.red, cBridge.green, cBridge.blue)
        state.shader.setFloatUniform("cWarm", cWarm.red, cWarm.green, cWarm.blue)
        state.shader.setFloatUniform("cFloor", cFloor.red, cFloor.green, cFloor.blue)
        state.shader.setFloatUniform("uIsDark", if (isLight) 0f else 1f)
    }
    return state
}
