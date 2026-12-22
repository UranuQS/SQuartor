package com.squartor.reader.ui.glass

import android.graphics.LinearGradient as AndroidLinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.RuntimeShader
import android.graphics.Shader as AndroidShader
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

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
        val backdrop = if (enabled) {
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
 * Native hardware-blit frosted glass surface (used for fast frosted hero cards & modal sheet blits):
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
            @Suppress("UNUSED_EXPRESSION")
            flipCoordCtx?.liveOffsetInvalidationProvider?.invoke()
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
) {
    internal var lastBridgeArgb: Int = 0
    internal var lastWarmArgb: Int = 0
    internal var lastFloorArgb: Int = 0
    internal var lastIsDark: Int = -1
    internal var lastResW: Float = -1f
    internal var lastResH: Float = -1f
}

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
    neutralClearLight: Boolean = false,
): OrganicDissolveShaderState? {
    if (!enabled) return null
    if (transitionStyle != com.squartor.reader.model.LightWaterfallTransitionStyle.auroraWave) return null
    val cFloor = if (isLight) Color.White else darkFloorColor
    val cBridge = if (isLight && neutralClearLight) Color.White else wash.dissolveBridge
    val cWarm = remember(wash.auroraOrb2, isLight, darkFloorColor, neutralClearLight) {
        when {
            isLight && neutralClearLight -> Color.White
            isLight -> lerpColor(Color.White, wash.auroraOrb2, 0.36f)
            else -> lerpColor(darkFloorColor, wash.auroraOrb2, 0.72f)
        }
    }
    val state = remember {
        runCatching {
            val rs = RuntimeShader(WATERFALL_AURORA_WAVE_DISSOLVE_AGSL)
            OrganicDissolveShaderState(rs, androidx.compose.ui.graphics.ShaderBrush(rs))
        }.getOrNull()
    }
    if (state != null) {
        val bridgeArgb = cBridge.toArgb()
        val warmArgb = cWarm.toArgb()
        val floorArgb = cFloor.toArgb()
        val isDarkInt = if (isLight) 0 else 1
        if (state.lastIsDark != isDarkInt || state.lastBridgeArgb != bridgeArgb) {
            state.shader.setFloatUniform("cBridge", cBridge.red, cBridge.green, cBridge.blue)
            state.lastBridgeArgb = bridgeArgb
        }
        if (state.lastIsDark != isDarkInt || state.lastWarmArgb != warmArgb) {
            state.shader.setFloatUniform("cWarm", cWarm.red, cWarm.green, cWarm.blue)
            state.lastWarmArgb = warmArgb
        }
        if (state.lastIsDark != isDarkInt || state.lastFloorArgb != floorArgb) {
            state.shader.setFloatUniform("cFloor", cFloor.red, cFloor.green, cFloor.blue)
            state.lastFloorArgb = floorArgb
        }
        if (state.lastIsDark != isDarkInt) {
            state.shader.setFloatUniform("uIsDark", isDarkInt.toFloat())
            state.lastIsDark = isDarkInt
        }
    }
    return state
}

/**
 * Self-contained resting cover patch repainted inside `rootPreBlur` (and 0%-blur `rootBackdrop`)
 * over the exact [rectInRoot] of a book/comic whose resting slot is hidden during Hero flight.
 * Because Android HWUI propagates child `RenderNode` invalidations up through `srcLayer` into
 * `Offscreen` `bakedLayer`, repainting the leaf bitmap + resting alpha + bottom scroll-edge fade
 * directly inside the blur/backdrop DisplayList keeps elevated Bottom Dock glass 100% immune to
 * black-hole drops on Open Frame 0 and bright flashes on Close unmount (`0.0 RGB` delta!).
 */
internal data class HeroBackdropCoverPatch(
    val key: String,
    val launchId: Long = 0L,
    val rectInRoot: Rect,
    val imageBitmap: ImageBitmap,
    val cornerRadiusPx: Float,
    val restingAlpha: Float = 1f,
    val isOnlineCard: Boolean = false,
)

internal fun computeHeroBackdropPatchSignature(patches: List<HeroBackdropCoverPatch>): Long {
    if (patches.isEmpty()) return 0L
    var h = 1125899906842597L
    for (i in patches.indices) {
        val p = patches[i]
        h = h * 31L + p.key.hashCode().toLong()
        h = h * 31L + p.launchId
        h = h * 31L + (p.rectInRoot.left * 2f).roundToInt().toLong()
        h = h * 31L + (p.rectInRoot.top * 2f).roundToInt().toLong()
        h = h * 31L + (p.rectInRoot.right * 2f).roundToInt().toLong()
        h = h * 31L + (p.rectInRoot.bottom * 2f).roundToInt().toLong()
        h = h * 31L + (p.cornerRadiusPx * 4f).roundToInt().toLong()
        h = h * 31L + (p.restingAlpha * 1000f).roundToInt().toLong()
        h = h * 31L + System.identityHashCode(p.imageBitmap).toLong()
        h = h * 31L + if (p.isOnlineCard) 1L else 0L
    }
    return if (h == 0L) 1L else h
}

internal class HeroBackdropPatchDrawCache {
    val clipPath: Path = Path()
    var fadeColor: Color = Color.Unspecified
    var fadePeak: Float = -1f
    var fadeTopY: Float = Float.NaN
    var fadeBottomY: Float = Float.NaN
    var fadeIsLight: Boolean? = null
    val fadePaint: AndroidPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.DITHER_FLAG).apply {
        isDither = true
        style = AndroidPaint.Style.FILL
    }
    val darkPositions: FloatArray = floatArrayOf(0.00f, 0.14f, 0.28f, 0.42f, 0.56f, 0.70f, 0.84f, 0.94f, 1.00f)
    val darkWeights: FloatArray = floatArrayOf(0.00f, 0.08f, 0.24f, 0.48f, 0.72f, 0.88f, 0.96f, 0.99f, 1.00f)
    val lightColors: IntArray = IntArray(VITRO_LIGHT_SCROLL_EDGE_EASE.size)
    val darkColors: IntArray = IntArray(9)
    var rimStrokeWidthPx: Float = -1f
    var rimStroke: Stroke? = null
}

internal fun DrawScope.drawHeroBackdropCoverPatches(
    patches: List<HeroBackdropCoverPatch>,
    cache: HeroBackdropPatchDrawCache,
    rootOriginOffset: Offset,
    rootHeightPx: Float,
    canvasBgColor: Color,
    isLight: Boolean,
    bottomFadeColor: Color,
    bottomFadePeakAlpha: Float,
    bottomFadeHeightPx: Float,
    rimWidthPx: Float,
) {
    if (patches.isEmpty() || rootHeightPx <= 1f) return
    val placeholderBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.06f)
    val rimBaseColor = if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.17f)
    val safeRimWidthPx = rimWidthPx.coerceAtLeast(1f)
    val rimStroke = cache.rimStroke?.takeIf { abs(cache.rimStrokeWidthPx - safeRimWidthPx) < 0.05f }
        ?: Stroke(width = safeRimWidthPx).also {
            cache.rimStroke = it
            cache.rimStrokeWidthPx = safeRimWidthPx
        }
    val hasBottomFade = bottomFadePeakAlpha > 0.004f && bottomFadeHeightPx > 1f
    val fadeTopY = (rootHeightPx - bottomFadeHeightPx).coerceAtLeast(0f)
    if (hasBottomFade) {
        if (cache.fadePaint.shader == null ||
            cache.fadeColor != bottomFadeColor ||
            cache.fadeIsLight != isLight ||
            abs(cache.fadePeak - bottomFadePeakAlpha) >= 0.002f ||
            cache.fadeTopY.isNaN() ||
            abs(cache.fadeTopY - fadeTopY) >= 0.5f ||
            abs(cache.fadeBottomY - rootHeightPx) >= 0.5f
        ) {
            val positions = if (isLight) VITRO_LIGHT_SCROLL_EDGE_POSITIONS else cache.darkPositions
            val weights = if (isLight) VITRO_LIGHT_SCROLL_EDGE_EASE else cache.darkWeights
            val colors = if (isLight) cache.lightColors else cache.darkColors
            for (i in colors.indices) {
                colors[i] = bottomFadeColor.copy(alpha = bottomFadePeakAlpha * weights[i]).toArgb()
            }
            cache.fadePaint.shader = AndroidLinearGradient(
                0f,
                fadeTopY,
                0f,
                rootHeightPx,
                colors,
                positions,
                AndroidShader.TileMode.CLAMP,
            )
            cache.fadeColor = bottomFadeColor
            cache.fadePeak = bottomFadePeakAlpha
            cache.fadeTopY = fadeTopY
            cache.fadeBottomY = rootHeightPx
            cache.fadeIsLight = isLight
        }
    }

    for (i in patches.indices) {
        val patch = patches[i]
        val img = patch.imageBitmap
        val imgW = img.width
        val imgH = img.height
        if (imgW <= 0 || imgH <= 0) continue
        val left = patch.rectInRoot.left - rootOriginOffset.x
        val top = patch.rectInRoot.top - rootOriginOffset.y
        val width = patch.rectInRoot.width
        val height = patch.rectInRoot.height
        if (width < 4f || height < 4f) continue
        val right = left + width
        val bottom = top + height
        val cornerPx = patch.cornerRadiusPx.coerceIn(0f, minOf(width, height) * 0.5f)
        val restingAlpha = patch.restingAlpha.coerceIn(0f, 1f)
        if (restingAlpha <= 0.002f) continue

        cache.clipPath.rewind()
        cache.clipPath.addRoundRect(
            RoundRect(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                cornerRadius = CornerRadius(cornerPx, cornerPx),
            ),
        )
        clipPath(cache.clipPath) {
            // 1. Restore exact clean canvas backing inside the hidden slot before painting the cover
            drawRect(
                color = canvasBgColor,
                topLeft = Offset(left, top),
                size = Size(width, height),
            )
            if (patch.isOnlineCard) {
                drawRect(
                    color = placeholderBg.copy(alpha = placeholderBg.alpha * restingAlpha),
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                )
            }
            // 2. Center-cropped (`ContentScale.Crop`) cover bitmap matching OnlineComicCoverImage & BookCover 1:1
            val imgAspect = imgW.toFloat() / imgH.toFloat()
            val dstAspect = width / height
            val srcX: Int
            val srcY: Int
            val srcW: Int
            val srcH: Int
            if (imgAspect > dstAspect) {
                srcH = imgH
                srcW = (imgH * dstAspect).roundToInt().coerceIn(1, imgW)
                srcX = ((imgW - srcW) / 2).coerceAtLeast(0)
                srcY = 0
            } else {
                srcW = imgW
                srcH = (imgW / dstAspect).roundToInt().coerceIn(1, imgH)
                srcX = 0
                srcY = ((imgH - srcH) / 2).coerceAtLeast(0)
            }
            drawImage(
                image = img,
                srcOffset = IntOffset(srcX, srcY),
                srcSize = IntSize(srcW, srcH),
                dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                dstSize = IntSize(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1)),
                alpha = restingAlpha,
                filterQuality = FilterQuality.Low,
            )
            // 3. Hairline cover rim border matching OnlineComicGridCard / ShelfBookGridTile
            drawRoundRect(
                color = rimBaseColor.copy(alpha = rimBaseColor.alpha * restingAlpha),
                topLeft = Offset(left, top),
                size = Size(width, height),
                cornerRadius = CornerRadius(cornerPx, cornerPx),
                style = rimStroke,
            )
            // 4. Re-apply MainListBottomScrollEdgeFadeHost's exact 9-stop dithered gradient strictly inside the slot
            if (hasBottomFade && bottom > fadeTopY) {
                val fadeDrawTop = maxOf(top, fadeTopY)
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(
                        left,
                        fadeDrawTop,
                        right,
                        bottom,
                        cache.fadePaint,
                    )
                }
            }
        }
    }
}
