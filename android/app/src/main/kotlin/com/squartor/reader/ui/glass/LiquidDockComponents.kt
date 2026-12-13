package com.squartor.reader.ui.glass

import android.graphics.Paint as AndroidPaint
import android.graphics.RuntimeShader
import android.os.Build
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
    lift: DockSpring,
    glow: DockSpring,
    glowSpread: DockSpring,
    glowAtProvider: () -> Offset,
    batchProgressState: State<Float>,
    compactProgressState: State<Float>? = null,
    slideProgressState: State<Float>,
    vitroBackdrop: GlassBackdrop?,
    nativeFrostedHolder: SharedPreBlurredVitroBackdrop? = null,
    dockFusionGeo: DockBatchedGlassGeometry? = null,
    nativeFrostedBaseTint: Color = Color.Transparent,
    isBackgroundGlassSuspended: Boolean,
    isDockGlassSuspended: Boolean,
    appIsLight: Boolean,
    blurLevel: Float,
    darkSurfaceFracState: State<Float>,
    photoOverlayFracState: State<Float>,
    adaptiveLuminanceState: State<Float>? = null,
    adaptiveLumWeightState: State<Float>? = null,
    powerSave: Boolean,
    useVitroDroplet: Boolean,
    pillGlass: Glass,
    pillGlassState: io.github.itshedimisawi.vitro.GlassEffectState,
    pillShape: CornerBasedShape,
    fallbackBorderColor: Color,
    lightRestCapsuleFill: Color,
    settingsLightRestCapsuleFill: Color = lightRestCapsuleFill,
    darkBaseRestCapsuleFill: Color,
    settingsDarkBaseRestCapsuleFill: Color = darkBaseRestCapsuleFill,
    darkPhotoRestCapsuleFill: Color,
    settingsAccentFracState: State<Float>? = null,
    lightRestCapsuleStroke: Color,
    darkBaseRestCapsuleStroke: Color,
    darkPhotoRestCapsuleStroke: Color,
    computeLensRectPx: (Float) -> Rect,
    computeFusionContactProgress: Density.() -> Float,
    lensShellShader: RuntimeShader?,
    cachedLensShellPaint: AndroidPaint,
    cachedShadowClipPath: Path,
    cachedPillRimPath: Path,
    cachedRimStroke: Stroke,
    lightOpticalRimBrush: Brush,
    darkBaseOpticalRimBrush: Brush,
    darkPhotoOpticalRimBrush: Brush,
    cachedUnitGlowBrush: Brush,
    rimStrokeWidthPx: Float,
) {
    val useLiveVitroPill = vitroBackdrop != null && nativeFrostedHolder == null && dockFusionGeo == null && !powerSave
    val useFusedAgslPill = vitroBackdrop != null && dockFusionGeo != null && !powerSave
    Box(
        modifier = Modifier.layout { measurable, _ ->
            val compactT = compactProgressState?.value?.coerceIn(0f, 1f) ?: 0f
            val w = if (fixedFullWidthState != null && compactT <= 0.0005f) {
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
                    val compactT = compactProgressState?.value?.coerceIn(0f, 1f) ?: 0f
                    val baseW = if (fixedFullWidthState != null && compactT <= 0.0005f) {
                        fixedFullWidthState.value.roundToPx().coerceAtLeast(1)
                    } else {
                        animatedPillWidthState.value.roundToPx().coerceAtLeast(1)
                    }
                    val baseH = BAR_HEIGHT_DP.dp.roundToPx().coerceAtLeast(1)
                    val s = swell.value
                    val hasSwell = abs(s) > 0.005f
                    val scaledW = if (hasSwell) {
                        (baseW + s * 3.0f.dp.toPx()).roundToInt().coerceAtLeast(1)
                    } else {
                        baseW
                    }
                    val scaledH = if (hasSwell) {
                        (baseH + s * 2.2f.dp.toPx()).roundToInt().coerceAtLeast(1)
                    } else {
                        baseH
                    }
                    val placeable = measurable.measure(Constraints.fixed(scaledW, scaledH))
                    layout(baseW, baseH) {
                        placeable.placeRelative(
                            ((baseW - scaledW) * 0.5f).roundToInt(),
                            ((baseH - scaledH) * 0.5f).roundToInt(),
                        )
                    }
                }
                .drawWithContent {
                    val b = buoyancy.value
                    val zScale = if (abs(b) > 0.002f) (1f - b * 0.035f).coerceIn(0.94f, 1.045f) else 1f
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
                        !powerSave &&
                        !isDockGlassSuspended &&
                        shadowSlideVis > 0.02f &&
                        size.width > 1f &&
                        size.height > 1f &&
                        drawContext.canvas.nativeCanvas.isHardwareAccelerated
                    ) {
                        val r = size.height * 0.5f
                        val swellBoost = swell.value.coerceIn(0f, 1f)
                        // 按下压入景深时阴影收紧，松手浮起时阴影略微舒展；浅色模式保持轻盈通透柔影避免灰脏光晕
                        val depthShadowFactor = (1f - buoyancy.value * 0.30f).coerceIn(0.65f, 1.25f)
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
                    } else if (vitroBackdrop != null && nativeFrostedHolder != null) {
                        Modifier.nativePreBlurredFrostedSurface(
                            shape = pillShape,
                            holder = nativeFrostedHolder,
                            veilColor = nativeFrostedBaseTint,
                            luminanceLiftColor = Color.Transparent,
                            rimBrush = null,
                            fallbackColor = if (appIsLight) Color(0xFFFDFDFF).copy(alpha = 0.86f) else Color(0xFF1D1F26).copy(alpha = 0.86f),
                            suspended = isBackgroundGlassSuspended,
                        )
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

        // B. 滑动选区透镜壳体层（所有动画状态推迟至 Draw 阶段读取，零组合重建；同步施加 Z 轴等比缩放与底座严格锁定）
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val b = buoyancy.value
                    if (abs(b) > 0.0005f) {
                        val zScale = (1f - b * 0.035f).coerceIn(0.94f, 1.045f)
                        scaleX = zScale
                        scaleY = zScale
                    } else {
                        scaleX = 1f
                        scaleY = 1f
                    }
                },
        ) {
            val compactFade = (1f - (compactProgressState?.value ?: 0f).coerceIn(0f, 1f) * 2.2f).coerceIn(0f, 1f)
            val batchFade = (1f - batchProgressState.value.coerceIn(0f, 1f)) * compactFade
            if (batchFade <= 0.005f) return@Canvas
            val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
            val lightFrac = 1f - darkFrac
            val photoFrac = photoOverlayFracState.value.coerceIn(0f, 1f)
            val lifted = lift.value.coerceIn(0f, 1.08f)
            val lensRectPx = computeLensRectPx(animatedPillWidthState.value.toPx())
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

            // 1) 静止选区：与统计小 Dock 100% 同源的无边框平贴主题淡色胶囊；抬升时自动淡出露出澄澈透明液体内部
            if (restPlatterAlpha > 0.005f && lensRectPx.width > 1f && lensRectPx.height > 1f) {
                val sFrac = settingsAccentFracState?.value?.coerceIn(0f, 1f) ?: 0f
                val effLightRestFill = if (sFrac <= 0.001f) {
                    lightRestCapsuleFill
                } else if (sFrac >= 0.999f) {
                    settingsLightRestCapsuleFill
                } else {
                    lerpColor(lightRestCapsuleFill, settingsLightRestCapsuleFill, sFrac)
                }
                val effDarkBaseRestFill = if (sFrac <= 0.001f) {
                    darkBaseRestCapsuleFill
                } else if (sFrac >= 0.999f) {
                    settingsDarkBaseRestCapsuleFill
                } else {
                    lerpColor(darkBaseRestCapsuleFill, settingsDarkBaseRestCapsuleFill, sFrac)
                }
                val darkRestFill = lerpColor(effDarkBaseRestFill, darkPhotoRestCapsuleFill, photoFrac)
                val curRestFill = lerpColor(effLightRestFill, darkRestFill, darkFrac)
                drawRoundRect(
                    color = curRestFill.copy(alpha = curRestFill.alpha * restPlatterAlpha),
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
                        darkFrac = darkFrac,
                        glowAt = glowAtProvider(),
                        glowStrength = glowStrength.coerceIn(0f, 1f),
                        glowReachPx = glowReachPx,
                        shellScale = 1f,
                    )
                } else {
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
}
