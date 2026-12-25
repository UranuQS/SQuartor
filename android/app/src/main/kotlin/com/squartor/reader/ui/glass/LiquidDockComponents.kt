package com.squartor.reader.ui.glass

import com.kyant.backdrop.Backdrop
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import com.squartor.reader.PrebakedOuterShadow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassEffect
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun LiquidDockVectorTintIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    tintProvider: () -> Color,
    modifier: Modifier = Modifier,
) {
    val painter = rememberVectorPainter(image = imageVector)
    val latestTintProvider = rememberUpdatedState(tintProvider)
    val filterCache = remember {
        object {
            var lastColor: Color = Color.Unspecified
            var filter: ColorFilter? = null
        }
    }
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .then(semanticsModifier)
            .drawBehind {
                val c = latestTintProvider.value()
                var cf = filterCache.filter
                if (cf == null || filterCache.lastColor != c) {
                    cf = ColorFilter.tint(c)
                    filterCache.lastColor = c
                    filterCache.filter = cf
                }
                with(painter) {
                    draw(size = this@drawBehind.size, alpha = 1f, colorFilter = cf)
                }
            },
    )
}

internal fun resolveAdaptiveInkDarkFrac(darkFrac: Float): Float {
    val u = ((darkFrac.coerceIn(0f, 1f) - 0.34f) / 0.22f).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}

internal fun premulLerpColor(start: Color, stop: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    if (t <= 0f) return start
    if (t >= 1f) return stop
    val inv = 1f - t
    val a0 = start.alpha
    val a1 = stop.alpha
    val a = a0 * inv + a1 * t
    if (a <= 0.0005f) return Color.Transparent
    val w0 = a0 * inv
    val w1 = a1 * t
    return Color(
        red = ((start.red * w0 + stop.red * w1) / a).coerceIn(0f, 1f),
        green = ((start.green * w0 + stop.green * w1) / a).coerceIn(0f, 1f),
        blue = ((start.blue * w0 + stop.blue * w1) / a).coerceIn(0f, 1f),
        alpha = a.coerceIn(0f, 1f),
    )
}

internal fun resolveAdaptiveDockFallbackBg(darkFrac: Float): Color = lerpColor(
    Color(0xFFFAFBFD).copy(alpha = 0.96f),
    Color(0xFF1E2028).copy(alpha = 0.95f),
    darkFrac.coerceIn(0f, 1f),
)

internal fun resolveAdaptiveDockVeilColor(
    appIsLight: Boolean,
    blurLevel: Float,
    darkFrac: Float,
    luminance: Float = -1f,
    lightPhotoFrost: Boolean = false,
): Color {
    val df = darkFrac.coerceIn(0f, 1f)
    if (luminance >= 0f) {
        // Smooth C1 Hermite ramp across [0.28..0.66] in Dark Mode (eliminates the +28% single-frame
        // step cliff that previously fired when luminance crossed 0.48f on Stats PosterWall!).
        val rawBoost = if (!appIsLight) ((luminance - 0.28f) / 0.38f).coerceIn(0f, 1f) else 0f
        val smoothBoost = rawBoost * rawBoost * (3f - 2f * rawBoost)
        return com.squartor.reader.ui.screens.Ios26AdaptiveGlassPhysics.computeAdaptiveVeilColor(
            appIsLight = appIsLight,
            blurLevel = blurLevel,
            lightFrac = 1f - df,
            luminance = luminance,
            standaloneBoostFrac = smoothBoost,
            lightPhotoFrost = lightPhotoFrost,
        )
    }
    return if (appIsLight) {
        val maxA = (0.40f + blurLevel * 0.14f).coerceIn(0.38f, 0.56f)
        val a = maxA * df
        if (a > 0.005f) Color(0xFF191D2A).copy(alpha = a) else Color.Transparent
    } else {
        val maxA = (0.30f + blurLevel * 0.14f).coerceIn(0.28f, 0.46f)
        val a = maxA * (1f - df)
        if (a > 0.005f) Color(0xFFF6F7FB).copy(alpha = a) else Color.Transparent
    }
}

internal inline fun drawBlendedOpticalRim(
    darkFrac: Float,
    photoFrac: Float,
    lightBrush: Brush,
    darkBaseBrush: Brush,
    darkPhotoBrush: Brush,
    drawOne: (Brush, Float) -> Unit,
) {
    val df = darkFrac.coerceIn(0f, 1f)
    val pf = photoFrac.coerceIn(0f, 1f)
    when {
        df <= 0.005f -> drawOne(lightBrush, 1f)
        df >= 0.995f && pf <= 0.005f -> drawOne(darkBaseBrush, 1f)
        df >= 0.995f && pf >= 0.995f -> drawOne(darkPhotoBrush, 1f)
        else -> {
            val lightA = (1f - df).coerceIn(0f, 1f)
            if (lightA > 0.005f) drawOne(lightBrush, lightA)
            val darkBaseA = (df * (1f - pf)).coerceIn(0f, 1f)
            if (darkBaseA > 0.005f) drawOne(darkBaseBrush, darkBaseA)
            val darkPhotoA = (df * pf).coerceIn(0f, 1f)
            if (darkPhotoA > 0.005f) drawOne(darkPhotoBrush, darkPhotoA)
        }
    }
}

@Composable
internal fun LiquidDockPillBase(
    animatedPillWidthState: State<Dp>,
    fixedFullWidthState: State<Dp>? = null,
    stretch: DockSpring,
    swell: DockSpring,
    buoyancy: DockSpring,
    feedCompactShrinkState: State<Float>? = null,
    slideProgressState: State<Float>,
    vitroBackdrop: GlassBackdrop?,
    dockFusionGeo: DockBatchedGlassGeometry? = null,
    isBackgroundGlassSuspended: Boolean,
    isDockGlassSuspended: Boolean,
    appIsLight: Boolean,
    blurLevel: Float,
    darkSurfaceFracState: State<Float>,
    photoOverlayFracState: State<Float>,
    adaptiveLuminanceState: State<Float>? = null,
    adaptiveLumWeightState: State<Float>? = null,
    pillGlass: Glass,
    pillGlassState: io.github.itshedimisawi.vitro.GlassEffectState,
    pillShape: CornerBasedShape,
    fallbackBorderColor: Color,
    computeFusionContactProgress: Density.() -> Float,
    cachedPillRimPath: Path,
    cachedRimStroke: Stroke,
    lightOpticalRimBrush: Brush,
    darkBaseOpticalRimBrush: Brush,
    darkPhotoOpticalRimBrush: Brush,
    rimStrokeWidthPx: Float,
) {
    val useLiveVitroPill = vitroBackdrop != null && dockFusionGeo == null
    val useFusedAgslPill = vitroBackdrop != null && dockFusionGeo != null
    Box(
        modifier = Modifier.layout { measurable, _ ->
            // In zero-layout AGSL mode (`fixedFullWidthState != null`), keep the glass base width
            // strictly constant across ALL compactT in [0, 1] so SinglePassAgslLiquidGlass drives
            // width/height/offset purely in GPU draw phase with zero per-frame layout invalidation!
            val w = if (fixedFullWidthState != null) {
                fixedFullWidthState.value.roundToPx().coerceAtLeast(1)
            } else {
                animatedPillWidthState.value.roundToPx().coerceAtLeast(1)
            }
            val h = TOTAL_CONTAINER_HEIGHT_DP.dp.roundToPx().coerceAtLeast(1)
            val placeable = measurable.measure(Constraints.fixed(w, h))
            layout(w, h) {
                // 保持垂直 Y 轴零位移：iOS Dock 沉浮采用纯 Z 轴景深按压缩放 + 释放弹性浮起，绝不做上下跳动
                placeable.placeRelative(stretch.value.roundToInt(), 0)
            }
        },
    ) {

        // A. Vitro 0.1.0 实时玻璃底基座：
        //    - 仅在长按横拖 swell 活跃时走 layout 尺寸微调（保障与右侧圆球融合间距）；
        //    - 点按切页的纯 Z 轴景深沉浮（buoyancy 0.965x -> 1.022x -> 1.0x）在 drawWithContent 阶段施加
        //      Canvas 中心缩放：既不改变 LayoutCoordinates（零 Backdrop 偏移），又让 .glassEffect 尺寸恒定
        //      为 (baseW, baseH)（彻底根除 550ms buoyancy 回弹期每帧重分配 Vitro FBO / 200+ Skia Scratch RT！）。
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .layout { measurable, _ ->
                    val shrinkT = if (useFusedAgslPill) 0f else (feedCompactShrinkState?.value?.coerceIn(0f, 1f) ?: 0f)
                    val baseW = if (fixedFullWidthState != null) {
                        fixedFullWidthState.value.roundToPx().coerceAtLeast(1)
                    } else {
                        animatedPillWidthState.value.roundToPx().coerceAtLeast(1)
                    }
                    val fullBarH = BAR_HEIGHT_DP.dp.roundToPx().coerceAtLeast(1)
                    val baseH = if (shrinkT > 0.001f) {
                        androidx.compose.ui.unit.lerp(BAR_HEIGHT_DP.dp, MINI_DOCK_HEIGHT, shrinkT)
                            .roundToPx()
                            .coerceAtLeast(1)
                    } else {
                        fullBarH
                    }
                    val compactOffYPx = ((fullBarH - baseH) * 0.5f).roundToInt()
                    val placeable = measurable.measure(Constraints.fixed(baseW, baseH))
                    layout(baseW, fullBarH) {
                        placeable.placeRelative(
                            0,
                            (((fullBarH - baseH) * 0.5f) + compactOffYPx).roundToInt(),
                        )
                    }
                }
                .drawWithContent {
                    val b = buoyancy.value
                    val zScale = computeGlasmioPressScale(
                        widthDp = size.width / density,
                        heightDp = size.height / density,
                        puff = b,
                    )
                    if (abs(zScale - 1f) > 0.0005f) {
                        scale(scaleX = zScale, scaleY = zScale, pivot = center) {
                            this@drawWithContent.drawContent()
                        }
                    } else {
                        this@drawWithContent.drawContent()
                    }
                }
                .drawBehind {
                    val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
                    val lightFrac = 1f - darkFrac
                    if (!useFusedAgslPill && vitroBackdrop != null && isBackgroundGlassSuspended && size.width > 1f && size.height > 1f) {
                        val r = size.height * 0.5f
                        drawRoundRect(
                            color = resolveAdaptiveDockFallbackBg(darkFrac),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                        )
                        drawRoundRect(
                            color = fallbackBorderColor,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                            style = Stroke(width = 0.5.dp.toPx()),
                        )
                    }
                    val shadowSlideVis = (1f - (slideProgressState.value / 0.25f)).coerceIn(0f, 1f)
                    if (!useLiveVitroPill &&
                        !useFusedAgslPill &&
                        lightFrac > 0.01f &&
                        !isDockGlassSuspended &&
                        shadowSlideVis > 0.02f &&
                        size.width > 1f &&
                        size.height > 1f &&
                        drawContext.canvas.nativeCanvas.isHardwareAccelerated
                    ) {
                        val r = size.height * 0.5f
                        val swellBoost = swell.value.coerceIn(0f, 1f)
                        // 按下向外液态鼓胀时阴影同步舒展，释放回弹落稳；浅色模式保持轻盈通透柔影避免灰脏光晕
                        val depthShadowFactor = (1f + buoyancy.value * 0.22f).coerceIn(0.78f, 1.32f)
                        val lum = adaptiveLuminanceState?.value ?: -1f
                        val baseShadowAlpha = com.squartor.reader.ui.screens.Ios26AdaptiveGlassPhysics.computeLightPillShadowAlpha(
                            baseAlpha = 0.085f + 0.04f * swellBoost,
                            luminance = lum,
                        )
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            spreadPx = (12.dp.toPx() + 2.dp.toPx() * swellBoost) * depthShadowFactor,
                            tint = Color.Black,
                            alpha = baseShadowAlpha * depthShadowFactor * shadowSlideVis * lightFrac,
                            cornerRadiusPx = r,
                        )
                    }
                }
                .then(
                    if (useFusedAgslPill) {
                        Modifier.onGloballyPositioned { coords ->
                            dockFusionGeo.updatePillCoords(coords)
                        }
                    } else if (vitroBackdrop != null) {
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
                            .drawBehind {
                                val r = size.height * 0.5f
                                drawRoundRect(
                                    color = resolveAdaptiveDockFallbackBg(darkSurfaceFracState.value),
                                    cornerRadius = CornerRadius(r, r),
                                )
                            }
                            .border(width = 0.5.dp, color = fallbackBorderColor, shape = pillShape)
                    },
                ),
        ) {
            // Draw adaptive smoked contrast veil on Stats PosterWall in Live Vitro / Frosted modes;
            // skip when Fused True-Refraction AGSL renders its own unified adaptive veil & rim in one pass!
            if (vitroBackdrop != null && !useFusedAgslPill) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (size.width > 2f && size.height > 2f) {
                        val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
                        val photoFrac = photoOverlayFracState.value.coerceIn(0f, 1f)
                        val lum = adaptiveLuminanceState?.value ?: -1f
                        val lumWeight = adaptiveLumWeightState?.value?.coerceIn(0f, 1f)
                            ?: if (lum >= 0f) 1f else 0f
                        val photoVeilWeight = maxOf(lumWeight, photoFrac)
                        val photoVeil = if (!useLiveVitroPill || photoVeilWeight > 0.004f) {
                            val raw = resolveAdaptiveDockVeilColor(
                                appIsLight = appIsLight,
                                blurLevel = blurLevel,
                                darkFrac = darkFrac,
                                luminance = if (lumWeight > 0.004f && lum >= 0f) lum else -1f,
                            )
                            val weight = if (!useLiveVitroPill) 1f else photoVeilWeight
                            raw.copy(alpha = (raw.alpha * weight).coerceIn(0f, 0.92f))
                        } else {
                            Color.Transparent
                        }
                        val veilColor = photoVeil
                        if (veilColor.alpha > 0.005f) {
                            val fullR = (size.height * 0.5f).coerceAtLeast(0.5f)
                            drawRoundRect(
                                color = veilColor,
                                cornerRadius = CornerRadius(fullR, fullR),
                            )
                        }
                        if (useLiveVitroPill) return@Canvas
                        val fusionT = computeFusionContactProgress().coerceIn(0f, 1f)
                        val inset = rimStrokeWidthPx * 0.5f
                        val left = inset
                        val top = inset
                        val right = (size.width - inset).coerceAtLeast(left + 1f)
                        val bottom = (size.height - inset).coerceAtLeast(top + 1f)
                        val w = (right - left).coerceAtLeast(1f)
                        val h = (bottom - top).coerceAtLeast(1f)
                        val r = (h * 0.5f).coerceAtLeast(0.5f)
                        if (fusionT <= 0.005f) {
                            drawBlendedOpticalRim(
                                darkFrac = darkFrac,
                                photoFrac = photoFrac,
                                lightBrush = lightOpticalRimBrush,
                                darkBaseBrush = darkBaseOpticalRimBrush,
                                darkPhotoBrush = darkPhotoOpticalRimBrush,
                            ) { brush, rimAlpha ->
                                drawRoundRect(
                                    brush = brush,
                                    topLeft = Offset(left, top),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(r, r),
                                    alpha = rimAlpha,
                                    style = cachedRimStroke,
                                )
                            }
                        } else {
                            // 仅在右侧与 `+` 圆球融合桥接处局部平滑打开弧线，其余顶/底/左高光保持 100% 恒定无闪烁
                            val openHalfDeg = 48f * fusionT
                            val rightOval = Rect(right - h, top, right, bottom)
                            val leftOval = Rect(left, top, left + h, bottom)
                            cachedPillRimPath.reset()
                            cachedPillRimPath.arcTo(
                                rect = rightOval,
                                startAngleDegrees = openHalfDeg,
                                sweepAngleDegrees = (90f - openHalfDeg).coerceAtLeast(0f),
                                forceMoveTo = true,
                            )
                            cachedPillRimPath.lineTo(left + r, bottom)
                            cachedPillRimPath.arcTo(
                                rect = leftOval,
                                startAngleDegrees = 90f,
                                sweepAngleDegrees = 180f,
                                forceMoveTo = false,
                            )
                            cachedPillRimPath.lineTo(right - r, top)
                            cachedPillRimPath.arcTo(
                                rect = rightOval,
                                startAngleDegrees = 270f,
                                sweepAngleDegrees = (90f - openHalfDeg).coerceAtLeast(0f),
                                forceMoveTo = false,
                            )
                            drawBlendedOpticalRim(
                                darkFrac = darkFrac,
                                photoFrac = photoFrac,
                                lightBrush = lightOpticalRimBrush,
                                darkBaseBrush = darkBaseOpticalRimBrush,
                                darkPhotoBrush = darkPhotoOpticalRimBrush,
                            ) { brush, rimAlpha ->
                                drawPath(
                                    path = cachedPillRimPath,
                                    brush = brush,
                                    alpha = rimAlpha,
                                    style = cachedRimStroke,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Resting selected pill mounted strictly OUTSIDE `dockKyantBackdrop`.
 * During lift/landing, the lifted droplet shader itself composites the exact same resting tint via
 * Glasmio's `1 - liftProgress` formula so the transition is 100% monotonic with zero white flash hole.
 */
@Composable
internal fun LiquidDockRestingPillOverlay(
    animatedPillWidthState: State<Dp>,
    expandedPillWidthState: State<Dp>? = null,
    fixedFullWidthState: State<Dp>? = null,
    stretch: DockSpring,
    buoyancy: DockSpring,
    lift: DockSpring,
    glow: DockSpring,
    glowSpread: DockSpring,
    glowAtProvider: () -> Offset,
    batchMode: Boolean = false,
    batchProgressState: State<Float>,
    compactProgressState: State<Float>? = null,
    feedCompactShrinkState: State<Float>? = null,
    isDockGlassSuspended: Boolean,
    darkSurfaceFracState: State<Float>,
    useVitroDroplet: Boolean,
    restPillColorProvider: () -> Color,
    computeLensRectPx: (Float) -> Rect,
    cachedShadowClipPath: Path,
    cachedUnitGlowBrush: Brush,
) {
    val currentBatchModeState = rememberUpdatedState(batchMode)
    val latestRestPillColorProvider = rememberUpdatedState(restPillColorProvider)
    Box(
        modifier = Modifier.layout { measurable, _ ->
            val w = if (fixedFullWidthState != null) {
                fixedFullWidthState.value.roundToPx().coerceAtLeast(1)
            } else {
                animatedPillWidthState.value.roundToPx().coerceAtLeast(1)
            }
            val h = TOTAL_CONTAINER_HEIGHT_DP.dp.roundToPx().coerceAtLeast(1)
            val placeable = measurable.measure(Constraints.fixed(w, h))
            layout(w, h) {
                placeable.placeRelative(stretch.value.roundToInt(), 0)
            }
        },
    ) {
        // B. 滑动选区透镜壳体层（所有动画状态推迟至 Draw 阶段读取，零组合重建；同步施加 Z 轴等比缩放与底座严格锁定）
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val b = buoyancy.value
                    if (abs(b) > 0.0005f && size.width > 1f && size.height > 1f) {
                        val shrinkRaw = (feedCompactShrinkState?.value ?: 0f).coerceIn(-0.10f, 1.10f)
                        val livePillWDp = animatedPillWidthState.value.value
                        val livePillHDp = (BAR_HEIGHT_DP + (MINI_DOCK_HEIGHT.value - BAR_HEIGHT_DP) * shrinkRaw).coerceIn(38f, 68f)
                        val zScale = computeGlasmioPressScale(livePillWDp, livePillHDp, b)
                        val compactOffYPx = ((BAR_HEIGHT_DP - MINI_DOCK_HEIGHT.value) * 0.5f * shrinkRaw).dp.toPx()
                        val pivotX = ((livePillWDp.dp.toPx() * 0.5f) / size.width).coerceIn(0f, 1f)
                        val pivotY = ((size.height * 0.5f + compactOffYPx) / size.height).coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin(pivotX, pivotY)
                        scaleX = zScale
                        scaleY = zScale
                    } else {
                        transformOrigin = TransformOrigin.Center
                        scaleX = 1f
                        scaleY = 1f
                    }
                },
        ) {
            val rawCompactT = compactProgressState?.value ?: 0f
            val compactT = rawCompactT.coerceIn(0f, 1f)
            val compactU = ((compactT - 0.16f) / 0.58f).coerceIn(0f, 1f)
            val compactFade = 1f - compactU * compactU * (3f - 2f * compactU)
            val batchP = batchProgressState.value.coerceIn(0f, 1f)
            val rawBatchFade = if (currentBatchModeState.value) {
                (1f - batchP * 2.6f).coerceIn(0f, 1f)
            } else {
                ((0.58f - batchP) / 0.58f).coerceIn(0f, 1f)
            }
            val batchFade = rawBatchFade * compactFade
            if (batchFade <= 0.005f) return@Canvas
            val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
            val lifted = lift.value.coerceIn(0f, 1.08f)
            val pillSpanPx = if (rawCompactT < -0.0005f) {
                animatedPillWidthState.value.toPx()
            } else {
                (expandedPillWidthState?.value ?: animatedPillWidthState.value).toPx()
            }
            val rawLensRectPx = computeLensRectPx(pillSpanPx)
            val shrinkRaw = (feedCompactShrinkState?.value ?: 0f).coerceIn(-0.10f, 1.10f)
            val lensRectPx = if (compactT > 0.001f || abs(shrinkRaw) > 0.001f) {
                val livePillW = animatedPillWidthState.value.toPx()
                val orbW = (BAR_HEIGHT_DP + (MINI_DOCK_HEIGHT.value - BAR_HEIGHT_DP) * shrinkRaw).dp.toPx()
                val orbCenterX = minOf(orbW * 0.5f, livePillW * 0.5f)
                val targetH = (rawLensRectPx.height + (MINI_DOCK_HEIGHT.value - BAR_HEIGHT_DP).dp.toPx() * shrinkRaw)
                    .coerceAtLeast(24.dp.toPx())
                val targetW = rawLensRectPx.width + (targetH - rawLensRectPx.width) * compactT
                val curCx = rawLensRectPx.center.x * (1f - compactT) + orbCenterX * compactT
                val compactOffY = ((BAR_HEIGHT_DP - MINI_DOCK_HEIGHT.value) * 0.5f * shrinkRaw).dp.toPx()
                val curCy = rawLensRectPx.center.y + compactOffY
                Rect(
                    left = curCx - targetW * 0.5f,
                    top = curCy - targetH * 0.5f,
                    right = curCx + targetW * 0.5f,
                    bottom = curCy + targetH * 0.5f,
                )
            } else {
                rawLensRectPx
            }
            // 静止选区在 t ∈ [0..0.06] 保持 100% 承接水滴淡入/淡出，t ∈ [0.06..0.14] 水滴已 100% 不透明接管
            // 并由着色器内 (1 - lift) 连续线性淡化底色，彻底消除白闪空洞与自折射。
            val restPlatterAlpha = if (useVitroDroplet) {
                (1f - ((lifted - 0.06f) / 0.08f).coerceIn(0f, 1f)) * batchFade
            } else {
                (1f - lifted.coerceIn(0f, 1f)) * batchFade
            }
            val glowReachPx = GLOW_REACH_DP.dp.toPx() * (1f + GLOW_GROWTH * glowSpread.value)
            val glowStrength = GLOW_PEAK * glow.value * glow.value * batchFade
            val lensR = lensRectPx.height / 2f
            val lensCorner = CornerRadius(lensR, lensR)

            if (!isDockGlassSuspended &&
                lensRectPx.width > 1f &&
                lensRectPx.height > 1f &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                // Resting selected pill stays flat & theme-tinted (zero 3D white drop shadow at rest);
                // outer shadow renders ONLY while the liquid droplet actively lifts/drags.
                if (lifted > 0.01f && !useVitroDroplet) {
                    PrebakedOuterShadow.draw(
                        scope = this,
                        left = lensRectPx.left,
                        top = lensRectPx.top,
                        width = lensRectPx.width,
                        height = lensRectPx.height,
                        spreadPx = 18.dp.toPx() * lifted.coerceAtLeast(0.25f),
                        tint = Color.Black,
                        alpha = (0.19f + (0.46f - 0.19f) * darkFrac) * lifted * batchFade,
                        cornerRadiusPx = lensR,
                    )
                }
            }

            // 1) 静止选区：与统计小 Dock 100% 同源的无边框平贴主题淡色胶囊；抬升后由水滴着色器 (1 - lift) 无缝接管
            if (restPlatterAlpha > 0.005f && lensRectPx.width > 1f && lensRectPx.height > 1f) {
                val curRestFill = latestRestPillColorProvider.value()
                drawRoundRect(
                    color = curRestFill.copy(alpha = curRestFill.alpha * restPlatterAlpha),
                    topLeft = lensRectPx.topLeft,
                    size = lensRectPx.size,
                    cornerRadius = lensCorner,
                )
            }

            // 2) 抬升/拖拽态：非液态水滴回退分支（轻量高光描边与触控流光）
            if (!useVitroDroplet && lifted > 0.005f && lensRectPx.width > 1f && lensRectPx.height > 1f) {
                val specStrokePx = 1.dp.toPx()
                val insetHalf = specStrokePx * 0.5f
                val topRimAlpha = (0.88f + (0.56f - 0.88f) * darkFrac) * lifted * batchFade
                val botRimAlpha = (0.58f + (0.36f - 0.58f) * darkFrac) * lifted * batchFade
                drawRoundRect(
                    brush = Brush.linearGradient(
                        0f to Color.White.copy(alpha = topRimAlpha),
                        0.48f to Color.White.copy(alpha = 0.06f * lifted * batchFade),
                        1f to Color.White.copy(alpha = botRimAlpha),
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
