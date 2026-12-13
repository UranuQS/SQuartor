package com.squartor.reader.ui.glass

import android.graphics.Paint as AndroidPaint
import android.graphics.RuntimeShader
import android.os.Build
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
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
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import com.squartor.reader.PrebakedOuterShadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassEffect
import io.github.itshedimisawi.vitro.glassEffectContainer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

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

private inline fun drawBlendedOpticalRim(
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

@Composable
internal fun LiquidDockActionOrb(
    palette: AppPalette,
    hidden: Boolean,
    isSlideVisible: Boolean,
    orbVisibleState: State<Boolean>,
    batchMode: Boolean,
    batchDeleteArmed: Boolean = false,
    activeAction: DockContextualAction?,
    unmountWhenOffscreen: Boolean,
    orbRevealState: State<Float>,
    actionGapDpState: State<Dp>,
    slideProgressState: State<Float>,
    orbDragX: Animatable<Float, AnimationVector1D>,
    orbDragY: Animatable<Float, AnimationVector1D>,
    vitroBackdrop: GlassBackdrop?,
    nativeFrostedHolder: SharedPreBlurredVitroBackdrop? = null,
    dockFusionGeo: DockBatchedGlassGeometry? = null,
    nativeFrostedBaseTint: Color = Color.Transparent,
    appIsLight: Boolean,
    blurLevel: Float,
    darkSurfaceFracState: State<Float>,
    photoOverlayFracState: State<Float>,
    adaptiveLuminanceState: State<Float>? = null,
    adaptiveLumWeightState: State<Float>? = null,
    powerSave: Boolean,
    isDockGlassSuspended: Boolean,
    isBackgroundGlassSuspended: Boolean,
    actionInteractionSource: MutableInteractionSource,
    actionPressed: Boolean,
    actionGlass: Glass,
    staticActionGlass: Glass,
    fallbackBorderColor: Color,
    computeFusionContactProgress: Density.() -> Float,
    cachedRimStroke: Stroke,
    lightOpticalRimBrush: Brush,
    darkBaseOpticalRimBrush: Brush,
    darkPhotoOpticalRimBrush: Brush,
    rimStrokeWidthPx: Float,
    orbRingAlphaAnim: Animatable<Float, AnimationVector1D>,
    orbRingProgressAnim: Animatable<Float, AnimationVector1D>,
    progressRingStrokePx: Float,
    cachedProgressArcStroke: Stroke,
    cachedProgressGlowStroke: Stroke,
    showImportCompletedCheck: Boolean,
    importSpinScale: Float,
    importSpinActive: Boolean,
    importSpinAngle: Animatable<Float, AnimationVector1D>,
    lastReportedOrbBoundsState: MutableState<Rect?>,
    performConfirmHaptic: () -> Unit,
    onBatchExit: () -> Unit,
    statsDualWallModeState: State<Boolean>? = null,
    statsAnnotationsFaceState: State<Boolean>? = null,
    statsWallFlipTickState: State<Int>? = null,
    onStatsToggleWallFace: (() -> Unit)? = null,
    homeSearchModeState: State<Boolean>? = null,
    homeSearchActiveFaceState: State<Boolean>? = null,
    homeSearchFlipTickState: State<Int>? = null,
    onHomeToggleSearchFace: (() -> Unit)? = null,
    zeroLayoutMode: Boolean = false,
) {
    val latestImportSpinActive = rememberUpdatedState(importSpinActive)
    val currentBatchMode by rememberUpdatedState(batchMode)
    val currentBatchExit by rememberUpdatedState(onBatchExit)
    val latestStatsToggleWallFace = rememberUpdatedState(onStatsToggleWallFace)
    val isStatsDualWallActive by remember(statsDualWallModeState, batchMode) {
        derivedStateOf { !batchMode && statsDualWallModeState?.value == true }
    }
    val latestStatsDualWallActive = rememberUpdatedState(isStatsDualWallActive)
    val isStatsAnnotationsFace by remember(statsAnnotationsFaceState, isStatsDualWallActive) {
        derivedStateOf { isStatsDualWallActive && statsAnnotationsFaceState?.value == true }
    }
    val latestHomeToggleSearchFace = rememberUpdatedState(onHomeToggleSearchFace)
    val isHomeSearchModeActive by remember(homeSearchModeState, batchMode) {
        derivedStateOf { !batchMode && homeSearchModeState?.value == true }
    }
    val latestHomeSearchModeActive = rememberUpdatedState(isHomeSearchModeActive)
    val isHomeSearchFaceActive by remember(homeSearchActiveFaceState, isHomeSearchModeActive) {
        derivedStateOf { isHomeSearchModeActive && homeSearchActiveFaceState?.value == true }
    }
    val statsFlipMorphAnim = remember {
        Animatable(if (Snapshot.withoutReadObservation { statsDualWallModeState?.value == true } && !batchMode) 1f else 0f)
    }
    LaunchedEffect(statsDualWallModeState, batchMode, powerSave) {
        snapshotFlow { !batchMode && statsDualWallModeState?.value == true }
            .collectLatest { isDualWall ->
                val target = if (isDualWall) 1f else 0f
                if (powerSave) {
                    statsFlipMorphAnim.snapTo(target)
                } else if (abs(statsFlipMorphAnim.value - target) > 0.001f) {
                    statsFlipMorphAnim.animateTo(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f),
                    )
                }
            }
    }
    val statsFlipImpulseRotation = remember { Animatable(0f) }
    val statsFlipImpulseScale = remember { Animatable(1f) }
    LaunchedEffect(statsWallFlipTickState, powerSave) {
        if (statsWallFlipTickState == null) return@LaunchedEffect
        var lastTick = Snapshot.withoutReadObservation { statsWallFlipTickState.value }
        snapshotFlow { statsWallFlipTickState.value }.collect { tick ->
            if (tick != lastTick) {
                lastTick = tick
                if (!powerSave) {
                    launch {
                        val nextAngle = statsFlipImpulseRotation.targetValue + 180f
                        statsFlipImpulseRotation.animateTo(
                            targetValue = nextAngle,
                            animationSpec = spring(dampingRatio = 0.64f, stiffness = 340f),
                        )
                    }
                    launch {
                        statsFlipImpulseScale.snapTo(0.84f)
                        statsFlipImpulseScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
                            initialVelocity = 1.4f,
                        )
                    }
                }
            }
        }
    }
    val homeSearchMorphAnim = remember {
        Animatable(if (Snapshot.withoutReadObservation { homeSearchModeState?.value == true } && !batchMode) 1f else 0f)
    }
    LaunchedEffect(homeSearchModeState, batchMode, powerSave) {
        snapshotFlow { !batchMode && homeSearchModeState?.value == true }
            .collectLatest { isHomeSearch ->
                val target = if (isHomeSearch) 1f else 0f
                if (powerSave) {
                    homeSearchMorphAnim.snapTo(target)
                } else if (abs(homeSearchMorphAnim.value - target) > 0.001f) {
                    homeSearchMorphAnim.animateTo(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f),
                    )
                }
            }
    }
    val homeSearchFaceBackMorphAnim = remember {
        Animatable(if (Snapshot.withoutReadObservation { homeSearchActiveFaceState?.value == true } && !batchMode) 1f else 0f)
    }
    LaunchedEffect(homeSearchActiveFaceState, isHomeSearchModeActive, powerSave) {
        snapshotFlow { isHomeSearchModeActive && homeSearchActiveFaceState?.value == true }
            .collectLatest { isBackFace ->
                val target = if (isBackFace) 1f else 0f
                if (powerSave) {
                    homeSearchFaceBackMorphAnim.snapTo(target)
                } else if (abs(homeSearchFaceBackMorphAnim.value - target) > 0.001f) {
                    homeSearchFaceBackMorphAnim.animateTo(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
                    )
                }
            }
    }
    val homeSearchFlipImpulseRotation = remember { Animatable(0f) }
    val homeSearchFlipImpulseScale = remember { Animatable(1f) }
    LaunchedEffect(homeSearchFlipTickState, powerSave) {
        if (homeSearchFlipTickState == null) return@LaunchedEffect
        var lastTick = Snapshot.withoutReadObservation { homeSearchFlipTickState.value }
        snapshotFlow { homeSearchFlipTickState.value }.collect { tick ->
            if (tick != lastTick) {
                lastTick = tick
                if (!powerSave) {
                    launch {
                        homeSearchFlipImpulseRotation.snapTo(-24f)
                        homeSearchFlipImpulseRotation.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.52f, stiffness = 380f),
                        )
                    }
                    launch {
                        homeSearchFlipImpulseScale.snapTo(0.82f)
                        homeSearchFlipImpulseScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
                            initialVelocity = 1.5f,
                        )
                    }
                }
            }
        }
    }
    val batchCloseMorphAnim = remember {
        Animatable(if (batchMode) 1f else 0f)
    }
    LaunchedEffect(batchMode, powerSave) {
        val target = if (batchMode) 1f else 0f
        if (powerSave) {
            batchCloseMorphAnim.snapTo(target)
        } else if (abs(batchCloseMorphAnim.value - target) > 0.001f) {
            batchCloseMorphAnim.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
            )
        }
    }
    val showAddOrbIcon by remember {
        derivedStateOf {
            statsFlipMorphAnim.value < 0.99f &&
                homeSearchMorphAnim.value < 0.99f &&
                batchCloseMorphAnim.value < 0.99f
        }
    }
    val showBatchCloseOrbIcon by remember {
        derivedStateOf { batchCloseMorphAnim.value > 0.01f }
    }
    val showSwapOrbIcon by remember { derivedStateOf { statsFlipMorphAnim.value > 0.01f } }
    val showSearchOrbIcon by remember { derivedStateOf { homeSearchMorphAnim.value > 0.01f } }
    val actionGlassVisibleState = remember {
        derivedStateOf { orbRevealState.value.coerceIn(0f, 1f) * ORB_SIZE_DP >= 18f }
    }
    val actionGlassAttachedState = remember(unmountWhenOffscreen, hidden) {
        derivedStateOf {
            if (unmountWhenOffscreen) {
                !hidden && actionGlassVisibleState.value
            } else {
                actionGlassVisibleState.value
            }
        }
    }
    val showOrbIconState = remember {
        derivedStateOf { orbRevealState.value.coerceIn(0f, 1f) * ORB_SIZE_DP >= 28f }
    }
    val orbCoroutineScope = rememberCoroutineScope()
    val latestActionOnClick by rememberUpdatedState(activeAction?.onClick)
    val latestOrbVisibilityProvider by rememberUpdatedState(activeAction?.orbVisibilityProvider)
    val latestHideOrbProvider by rememberUpdatedState(activeAction?.hideOrbProvider)
    val staticHideOrb = activeAction?.hideOrb == true
    val orbHiddenFlagState = remember(batchMode, staticHideOrb) {
        derivedStateOf {
            !batchMode && (staticHideOrb || latestHideOrbProvider?.invoke() == true)
        }
    }
    // Effective orb presence = reveal fade * popover handoff visibility. While the `+` popover is
    // presenting (hideOrb / orbVisibilityProvider -> 0f), the orb's Vitro glassEffect node must be
    // fully DETACHED so its pane (with the stale rasterized `+` icon) is dropped from the shared
    // rootBackdrop and can never be sampled/blurred into the opened popover's corner. On close, the
    // popover ramps orbVisibility 0f -> 1f across collapse 0.12f -> 0.01f, so the glass re-attaches at
    // <= 2% alpha (invisible) and the tail stays seamless.
    val effectiveOrbPresenceState = remember(batchMode, staticHideOrb) {
        derivedStateOf {
            val clamped = orbRevealState.value.coerceIn(0f, 1f)
            val revealAlpha = ((clamped - 0.08f) / 0.35f).coerceIn(0f, 1f)
            val hiddenNow = orbHiddenFlagState.value
            val presence = if (batchMode) {
                1f
            } else {
                (latestOrbVisibilityProvider?.invoke() ?: if (hiddenNow) 0f else 1f).coerceIn(0f, 1f)
            }
            (revealAlpha * presence).coerceIn(0f, 1f)
        }
    }
    val orbGlassHiddenState = remember(effectiveOrbPresenceState) {
        derivedStateOf { effectiveOrbPresenceState.value <= 0.01f }
    }
    val orbSlotActiveState = remember(hidden, isSlideVisible, batchMode, activeAction, orbVisibleState) {
        derivedStateOf {
            !hidden && isSlideVisible && orbVisibleState.value &&
                (batchMode || activeAction != null)
        }
    }
    val actionEnabledState = remember(orbSlotActiveState) {
        derivedStateOf {
            orbSlotActiveState.value
        }
    }

    val useLiveVitroOrb = vitroBackdrop != null && nativeFrostedHolder == null && dockFusionGeo == null && !powerSave
    val useFusedAgslOrb = vitroBackdrop != null && dockFusionGeo != null && !powerSave
    val actionGlassState = rememberSafeGlassEffectState(
        interactionSource = actionInteractionSource,
        active = useLiveVitroOrb && actionGlassAttachedState.value && !orbGlassHiddenState.value,
    )
    val orbLandScale = remember { Animatable(1f) }
    val actionPressScaleState = animateFloatAsState(
        targetValue = if (actionPressed) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 540f),
        label = "dockOrbPressScale",
    )
    if (dockFusionGeo != null) {
        SideEffect {
            dockFusionGeo.orbScaleProvider = {
                (orbLandScale.value * actionPressScaleState.value).coerceIn(0.6f, 1.35f)
            }
            dockFusionGeo.orbVisibleProvider = {
                actionGlassAttachedState.value &&
                    actionGlassVisibleState.value &&
                    !orbGlassHiddenState.value &&
                    effectiveOrbPresenceState.value > 0.02f
            }
        }
        DisposableEffect(dockFusionGeo) {
            onDispose {
                dockFusionGeo.clearOrb()
            }
        }
    }
    val isOrbDragging by remember {
        derivedStateOf { abs(orbDragX.value) >= 1.5f || abs(orbDragY.value) >= 1.5f }
    }
    val isOrbLandBouncing by remember {
        derivedStateOf { kotlin.math.abs(orbLandScale.value - 1f) > 0.002f }
    }
    val popoverOrbHidden by remember(batchMode, staticHideOrb) {
        derivedStateOf {
            !batchMode &&
                (latestOrbVisibilityProvider?.invoke() ?: if (orbHiddenFlagState.value) 0f else 1f) < 0.15f
        }
    }
    val popoverOrbLanded by remember(orbSlotActiveState) {
        derivedStateOf { orbSlotActiveState.value && !popoverOrbHidden }
    }
    var popoverOrbArmed by remember { mutableStateOf(false) }

    LaunchedEffect(popoverOrbLanded, orbSlotActiveState) {
        if (!orbSlotActiveState.value) {
            popoverOrbArmed = false
            orbLandScale.snapTo(1f)
        } else if (popoverOrbLanded) {
            if (popoverOrbArmed && orbLandScale.value != 1f) {
                orbLandScale.snapTo(1f)
            }
            popoverOrbArmed = false
        } else {
            popoverOrbArmed = true
        }
    }

    LaunchedEffect(actionEnabledState) {
        snapshotFlow { actionEnabledState.value }.collect { enabled ->
            if (!enabled) {
                orbDragX.snapTo(0f)
                orbDragY.snapTo(0f)
            }
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!zeroLayoutMode) {
            Spacer(
                modifier = Modifier.layout { measurable, _ ->
                    val clamped = orbRevealState.value.coerceIn(0f, 1f)
                    val gapPx = (actionGapDpState.value.toPx() * clamped).roundToInt().coerceAtLeast(0)
                    val placeable = measurable.measure(Constraints.fixed(gapPx, 0))
                    layout(gapPx, 0) {
                        placeable.placeRelative(0, 0)
                    }
                },
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .layout { measurable, _ ->
                    val orbPx = if (zeroLayoutMode) {
                        val settledHidden = !orbVisibleState.value && orbRevealState.value <= 0.01f
                        if (settledHidden) 0 else ORB_SIZE_DP.dp.roundToPx().coerceAtLeast(1)
                    } else {
                        val clamped = orbRevealState.value.coerceIn(0f, 1f)
                        (ORB_SIZE_DP.dp.toPx() * clamped).roundToInt().coerceAtLeast(0)
                    }
                    val placeable = measurable.measure(Constraints.fixed(orbPx, orbPx))
                    layout(orbPx, orbPx) {
                        placeable.placeRelative(0, 0)
                    }
                }
                .graphicsLayer {
                    if (zeroLayoutMode) {
                        val clamped = orbRevealState.value.coerceIn(0f, 1f)
                        translationX = (ORB_SIZE_DP * 0.5f).dp.toPx() * (1f - clamped)
                    } else {
                        translationX = 0f
                    }
                }
                .onGloballyPositioned { coords ->
                    if (!currentBatchMode && orbVisibleState.value && orbRevealState.value > 0.85f) {
                        val rect = coords.boundsInRoot()
                        if (rect != lastReportedOrbBoundsState.value) {
                            lastReportedOrbBoundsState.value = rect
                            activeAction?.onAnchorBoundsChanged?.invoke(rect)
                        }
                    }
                }
                .offset {
                    IntOffset(orbDragX.value.roundToInt(), orbDragY.value.roundToInt())
                }
                .pointerInput(activeAction, actionInteractionSource) {
                    val maxPullPx = 14.dp.toPx()
                    val commitRadiusPx = 42.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!actionEnabledState.value) return@awaitEachGesture
                        val pointerId = down.id
                        val isHiddenClosingTap = !currentBatchMode && orbGlassHiddenState.value
                        val startScreenX = down.position.x + orbDragX.value
                        val startScreenY = down.position.y + orbDragY.value
                        val press = PressInteraction.Press(down.position)
                        if (!isHiddenClosingTap) {
                            actionInteractionSource.tryEmit(press)
                        }
                        var totalDx = 0f
                        var totalDy = 0f

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val active = event.changes.firstOrNull { it.id == pointerId }
                                ?: event.changes.firstOrNull()
                            if (active == null || !active.pressed) {
                                active?.consume()
                                val lifted = active != null
                                if (!isHiddenClosingTap) {
                                    actionInteractionSource.tryEmit(
                                        if (lifted) PressInteraction.Release(press) else PressInteraction.Cancel(press),
                                    )
                                    orbCoroutineScope.launch {
                                        orbDragX.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = 460f))
                                    }
                                    orbCoroutineScope.launch {
                                        orbDragY.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = 460f))
                                    }
                                }
                                if (lifted && hypot(totalDx, totalDy) <= commitRadiusPx) {
                                    performConfirmHaptic()
                                    if (currentBatchMode) {
                                        currentBatchExit()
                                    } else if (latestStatsDualWallActive.value && latestStatsToggleWallFace.value != null) {
                                        latestStatsToggleWallFace.value?.invoke()
                                    } else if (latestHomeSearchModeActive.value && latestHomeToggleSearchFace.value != null) {
                                        latestHomeToggleSearchFace.value?.invoke()
                                    } else {
                                        latestActionOnClick?.invoke()
                                    }
                                }
                                break
                            }
                            active.consume()
                            val curScreenX = active.position.x + orbDragX.value
                            val curScreenY = active.position.y + orbDragY.value
                            totalDx = curScreenX - startScreenX
                            totalDy = curScreenY - startScreenY
                            if (!isHiddenClosingTap) {
                                val pullX = maxPullPx * tanh(totalDx * 0.34f / maxPullPx.coerceAtLeast(1f))
                                val pullY = maxPullPx * tanh(totalDy * 0.34f / maxPullPx.coerceAtLeast(1f))
                                orbCoroutineScope.launch {
                                    orbDragX.snapTo(pullX)
                                    orbDragY.snapTo(pullY)
                                }
                            }
                        }
                    }
                },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    // Keep .glassEffect measured at constant (basePx, basePx) and apply press/land bounce via
                    // drawWithContent Canvas center scale (zero LayoutCoordinates offset, zero measureAndLayout
                    // storm, and zero Vitro glassEffectContainer FBO reallocations on every `+` / `⇄` tap!).
                    .layout { measurable, constraints ->
                        val basePx = minOf(constraints.maxWidth, constraints.maxHeight).coerceAtLeast(0)
                        val placeable = measurable.measure(Constraints.fixed(basePx, basePx))
                        layout(basePx, basePx) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .drawWithContent {
                        val landScale = (orbLandScale.value * actionPressScaleState.value).coerceIn(0.6f, 1.35f)
                        if (abs(landScale - 1f) > 0.001f) {
                            scale(scaleX = landScale, scaleY = landScale, pivot = center) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            this@drawWithContent.drawContent()
                        }
                    }
                    .graphicsLayer {
                        // Keep alpha = 1f when live Vitro orb is hidden so GlassNode.draw() executes
                        // arrange() -> clear(pane) via Glass.Identity instead of skipping draw() and
                        // leaving a frozen orb/plus pixel ghost in the backdrop.
                        alpha = if (orbGlassHiddenState.value && vitroBackdrop != null) 1f else effectiveOrbPresenceState.value
                    }
                    .drawBehind {
                        val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
                        val lightFrac = 1f - darkFrac
                        if (!useFusedAgslOrb &&
                            vitroBackdrop != null &&
                            isBackgroundGlassSuspended &&
                            actionGlassVisibleState.value &&
                            !orbGlassHiddenState.value &&
                            effectiveOrbPresenceState.value > 0.02f &&
                            size.width > 1f &&
                            size.height > 1f
                        ) {
                            val radius = size.minDimension * 0.5f
                            drawCircle(
                                color = resolveAdaptiveDockFallbackBg(darkFrac),
                                radius = radius,
                            )
                            drawCircle(
                                color = fallbackBorderColor,
                                radius = radius,
                                style = Stroke(width = 0.5.dp.toPx()),
                            )
                        }
                        val shadowSlideVis = (1f - (slideProgressState.value / 0.25f)).coerceIn(0f, 1f)
                        if (!useLiveVitroOrb &&
                            !useFusedAgslOrb &&
                            lightFrac > 0.01f &&
                            !powerSave &&
                            !isDockGlassSuspended &&
                            shadowSlideVis > 0.02f &&
                            actionGlassVisibleState.value &&
                            !orbGlassHiddenState.value &&
                            effectiveOrbPresenceState.value > 0.02f &&
                            size.width > 1f &&
                            size.height > 1f &&
                            drawContext.canvas.nativeCanvas.isHardwareAccelerated
                        ) {
                            val radius = size.minDimension * 0.5f
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val pressBoost = if (actionPressed) 1f else 0f
                            val lum = adaptiveLuminanceState?.value ?: -1f
                            val orbShadowAlpha = com.squartor.reader.ui.screens.Ios26AdaptiveGlassPhysics.computeLightPillShadowAlpha(
                                baseAlpha = 0.085f + 0.04f * pressBoost,
                                luminance = lum,
                            )
                            PrebakedOuterShadow.draw(
                                scope = this,
                                left = cx - radius,
                                top = cy - radius,
                                width = radius * 2f,
                                height = radius * 2f,
                                spreadPx = 12.dp.toPx() + 2.dp.toPx() * pressBoost,
                                tint = Color.Black,
                                alpha = orbShadowAlpha * shadowSlideVis * lightFrac,
                                cornerRadiusPx = radius,
                            )
                        }
                    }
                    .then(
                        if (useFusedAgslOrb) {
                            Modifier.onGloballyPositioned { coords ->
                                dockFusionGeo.updateOrbCoords(coords)
                            }
                        } else if (actionGlassAttachedState.value) {
                            if (vitroBackdrop != null && nativeFrostedHolder != null) {
                                Modifier.nativePreBlurredFrostedSurface(
                                    shape = CircleShape,
                                    holder = nativeFrostedHolder,
                                    veilColor = nativeFrostedBaseTint,
                                    luminanceLiftColor = Color.Transparent,
                                    rimBrush = null,
                                    fallbackColor = if (appIsLight) Color(0xFFFDFDFF).copy(alpha = 0.86f) else Color(0xFF1D1F26).copy(alpha = 0.86f),
                                    suspended = isBackgroundGlassSuspended,
                                    hidden = orbGlassHiddenState.value,
                                )
                            } else if (vitroBackdrop != null) {
                                // Use staticActionGlass (isInteractive = false) so tapping `+` / `⇄` never
                                // triggers Vitro's internal pane-bbox expansion & full Dock FBO reallocation;
                                // tactile press bounce is rendered via zero-allocation drawWithContent scale above.
                                Modifier.glassEffect(
                                    backdrop = vitroBackdrop,
                                    glass = when {
                                        orbGlassHiddenState.value || isBackgroundGlassSuspended -> Glass.Identity
                                        else -> staticActionGlass
                                    },
                                    shape = CircleShape,
                                    state = if (isOrbLandBouncing || orbGlassHiddenState.value) null else actionGlassState,
                                    interactionSource = null,
                                )
                            } else {
                                Modifier
                                    .clip(CircleShape)
                                    .drawBehind {
                                        drawCircle(
                                            color = resolveAdaptiveDockFallbackBg(darkSurfaceFracState.value),
                                            radius = size.minDimension * 0.5f,
                                        )
                                    }
                                    .border(width = 0.5.dp, color = fallbackBorderColor, shape = CircleShape)
                            }
                        } else {
                            Modifier
                        },
                    )
                    .vitroFingerSpotlight(
                        shape = CircleShape,
                        accentColor = palette.primary,
                        isDarkSurface = !appIsLight,
                        enabled = if (useFusedAgslOrb) (!hidden && (batchMode || activeAction != null)) else (!orbGlassHiddenState.value && actionEnabledState.value),
                        maxRadiusDp = 56.dp,
                        intensity = 1.15f,
                    ),
            ) {
                if ((!useFusedAgslOrb && actionGlassAttachedState.value && !orbGlassHiddenState.value && vitroBackdrop != null) ||
                    (!batchMode && orbRingAlphaAnim.value > 0.005f)
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
                        val photoFrac = photoOverlayFracState.value.coerceIn(0f, 1f)
                        val lum = adaptiveLuminanceState?.value ?: -1f
                        val fusionT = computeFusionContactProgress().coerceIn(0f, 1f)
                        if (!useFusedAgslOrb &&
                            actionGlassAttachedState.value &&
                            !orbGlassHiddenState.value &&
                            vitroBackdrop != null &&
                            effectiveOrbPresenceState.value > 0.02f &&
                            size.minDimension > 2f
                        ) {
                            val lumWeight = adaptiveLumWeightState?.value?.coerceIn(0f, 1f)
                                ?: if (lum >= 0f) 1f else 0f
                            val photoVeilWeight = maxOf(lumWeight, photoFrac)
                            val needsAdaptiveVeil = !useLiveVitroOrb || photoVeilWeight > 0.004f
                            if (needsAdaptiveVeil) {
                                val raw = resolveAdaptiveDockVeilColor(
                                    appIsLight = appIsLight,
                                    blurLevel = blurLevel,
                                    darkFrac = darkFrac,
                                    luminance = if (lumWeight > 0.004f && lum >= 0f) lum else -1f,
                                )
                                val weight = if (!useLiveVitroOrb) 1f else photoVeilWeight
                                val veilColor = raw.copy(alpha = (raw.alpha * weight).coerceIn(0f, 0.92f))
                                if (veilColor.alpha > 0.005f) {
                                    drawCircle(
                                        color = veilColor,
                                        radius = size.minDimension * 0.5f,
                                    )
                                }
                            }
                            if (!useLiveVitroOrb) {
                                val inset = rimStrokeWidthPx * 0.5f
                                val diameter = (size.minDimension - rimStrokeWidthPx).coerceAtLeast(1f)
                                val openHalfDeg = 48f * fusionT
                                val startDeg = 180f + openHalfDeg
                                val sweepDeg = (360f - openHalfDeg * 2f).coerceAtLeast(0f)
                                if (sweepDeg > 1f) {
                                    val arcTopLeft = Offset(
                                        (size.width - size.minDimension) * 0.5f + inset,
                                        (size.height - size.minDimension) * 0.5f + inset,
                                    )
                                    val arcSize = Size(diameter, diameter)
                                    drawBlendedOpticalRim(
                                        darkFrac = darkFrac,
                                        photoFrac = photoFrac,
                                        lightBrush = lightOpticalRimBrush,
                                        darkBaseBrush = darkBaseOpticalRimBrush,
                                        darkPhotoBrush = darkPhotoOpticalRimBrush,
                                    ) { brush, rimAlpha ->
                                        drawArc(
                                            brush = brush,
                                            startAngle = startDeg,
                                            sweepAngle = sweepDeg,
                                            useCenter = false,
                                            topLeft = arcTopLeft,
                                            size = arcSize,
                                            alpha = rimAlpha,
                                            style = cachedRimStroke,
                                        )
                                    }
                                }
                            }
                        }
                        val ringAlpha = orbRingAlphaAnim.value.coerceIn(0f, 1f)
                        if (!batchMode && ringAlpha > 0.005f && size.minDimension > 8f) {
                            val ringInset = 2.4.dp.toPx() + progressRingStrokePx * 0.5f
                            val ringDiameter = (size.minDimension - ringInset * 2f).coerceAtLeast(1f)
                            val arcTopLeft = Offset(
                                (size.width - ringDiameter) * 0.5f,
                                (size.height - ringDiameter) * 0.5f,
                            )
                            val arcSize = Size(ringDiameter, ringDiameter)
                            val sweepAngle = orbRingProgressAnim.value.coerceIn(0f, 1f) * 360f
                            val trackAlpha = (0.16f + (0.22f - 0.16f) * darkFrac) * ringAlpha
                            drawArc(
                                color = palette.primary.copy(alpha = trackAlpha),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = cachedProgressArcStroke,
                            )
                            if (sweepAngle > 1f && !powerSave) {
                                drawArc(
                                    color = palette.primary.copy(alpha = 0.24f * ringAlpha),
                                    startAngle = -90f,
                                    sweepAngle = sweepAngle,
                                    useCenter = false,
                                    topLeft = arcTopLeft,
                                    size = arcSize,
                                    style = cachedProgressGlowStroke,
                                )
                            }
                            if (sweepAngle > 0.5f) {
                                drawArc(
                                    color = palette.primary.copy(alpha = 0.94f * ringAlpha),
                                    startAngle = -90f,
                                    sweepAngle = sweepAngle,
                                    useCenter = false,
                                    topLeft = arcTopLeft,
                                    size = arcSize,
                                    style = cachedProgressArcStroke,
                                )
                            }
                        }
                    }
                }
                if (useFusedAgslOrb || showOrbIconState.value) {
                    val orbIconMode = when {
                        !batchMode && showImportCompletedCheck -> DockOrbIconMode.IMPORT_COMPLETE
                        else -> DockOrbIconMode.ACTION
                    }
                    AnimatedContent(
                        targetState = orbIconMode,
                        // Hide icon pixels when orbGlassHiddenState == true, AND smoothly scale + fade out
                        // across orbRevealState 0.92 -> 0.45 so the `+` arms never touch or poke onto
                        // the shrinking orb's circular rim as 4 cardinal white dots!
                        modifier = Modifier
                            .clip(CircleShape)
                            .graphicsLayer {
                                val revealT = ((orbRevealState.value.coerceIn(0f, 1f) - 0.56f) / 0.36f).coerceIn(0f, 1f)
                                alpha = if (orbGlassHiddenState.value) 0f else revealT
                                val baseScale = if (orbIconMode == DockOrbIconMode.ACTION) importSpinScale else 1f
                                val activeScale = baseScale * (0.48f + 0.52f * revealT)
                                scaleX = activeScale
                                scaleY = activeScale
                            },
                        transitionSpec = {
                            if (targetState == DockOrbIconMode.IMPORT_COMPLETE) {
                                (fadeIn(tween(durationMillis = 200, easing = FastOutSlowInEasing)) + scaleIn(
                                    initialScale = 0.62f,
                                    animationSpec = spring(dampingRatio = 0.64f, stiffness = 440f),
                                )) togetherWith (fadeOut(tween(durationMillis = 150)) + scaleOut(
                                    targetScale = 0.70f,
                                    animationSpec = tween(durationMillis = 150),
                                ))
                            } else {
                                (fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)) + scaleIn(
                                    initialScale = 0.72f,
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                                )) togetherWith (fadeOut(tween(durationMillis = 160)) + scaleOut(
                                    targetScale = 0.72f,
                                    animationSpec = tween(durationMillis = 160),
                                ))
                            }
                        },
                        label = "dockOrbIconMorph",
                    ) { mode ->
                        when (mode) {
                            DockOrbIconMode.BATCH_CLOSE -> {
                                val closeTint by animateColorAsState(
                                    targetValue = if (batchDeleteArmed) palette.primary else palette.text,
                                    animationSpec = tween(durationMillis = 200),
                                    label = "dockBatchCloseOrbTint",
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = if (batchDeleteArmed) "取消删除" else "退出批量选择",
                                    tint = closeTint,
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                            DockOrbIconMode.IMPORT_COMPLETE -> {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "导入完成",
                                    tint = palette.primary,
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                            DockOrbIconMode.ACTION -> {
                                val displayAction = activeAction
                                if (displayAction != null || batchMode || showBatchCloseOrbIcon) {
                                    val batchCloseTint by animateColorAsState(
                                        targetValue = if (batchDeleteArmed) palette.primary else palette.text,
                                        animationSpec = tween(durationMillis = 200),
                                        label = "dockBatchCloseOrbTint",
                                    )
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(23.dp),
                                    ) {
                                        if (displayAction != null && showAddOrbIcon) {
                                            LiquidDockVectorTintIcon(
                                                imageVector = displayAction.icon,
                                                contentDescription = if (isStatsDualWallActive || isHomeSearchModeActive || batchMode) null else displayAction.contentDescription,
                                                tintProvider = {
                                                    if (latestImportSpinActive.value) {
                                                        palette.primary
                                                    } else {
                                                        val df = darkSurfaceFracState.value.coerceIn(0f, 1f)
                                                        if (appIsLight) {
                                                            lerpColor(palette.text, Color(0xFFF5F7FC), df)
                                                        } else {
                                                            lerpColor(Color(0xFF1A1C24), Color(0xFF9EA2B0), df)
                                                        }
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(23.dp)
                                                    .graphicsLayer {
                                                        val bt = batchCloseMorphAnim.value.coerceIn(0f, 1f)
                                                        val mt = maxOf(statsFlipMorphAnim.value, homeSearchMorphAnim.value).coerceIn(0f, 1f)
                                                        val addAlpha = ((1f - mt * 1.45f) * (1f - bt)).coerceIn(0f, 1f)
                                                        alpha = addAlpha
                                                        rotationZ = importSpinAngle.value + mt * 180f + bt * 45f
                                                        val dip = 1f - 0.14f * kotlin.math.sin(bt * kotlin.math.PI).toFloat()
                                                        val s = (1f - 0.26f * mt).coerceAtLeast(0.70f) * dip
                                                        scaleX = s
                                                        scaleY = s
                                                    },
                                            )
                                        }
                                        if (showBatchCloseOrbIcon) {
                                            val closeDesc = if (batchDeleteArmed) "取消删除" else "退出批量选择"
                                            LiquidDockVectorTintIcon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = if (batchMode) closeDesc else null,
                                                tintProvider = {
                                                    if (batchDeleteArmed) {
                                                        batchCloseTint
                                                    } else {
                                                        val df = darkSurfaceFracState.value.coerceIn(0f, 1f)
                                                        if (appIsLight) {
                                                            lerpColor(palette.text, Color(0xFFF5F7FC), df)
                                                        } else {
                                                            lerpColor(Color(0xFF1A1C24), Color(0xFF9EA2B0), df)
                                                        }
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(23.dp)
                                                    .then(
                                                        if (batchMode) {
                                                            Modifier.semantics {
                                                                role = Role.Button
                                                                onClick {
                                                                    if (actionEnabledState.value) {
                                                                        performConfirmHaptic()
                                                                        currentBatchExit()
                                                                        true
                                                                    } else {
                                                                        false
                                                                    }
                                                                }
                                                            }
                                                        } else {
                                                            Modifier
                                                        },
                                                    )
                                                    .graphicsLayer {
                                                        val bt = batchCloseMorphAnim.value.coerceIn(0f, 1f)
                                                        alpha = bt
                                                        rotationZ = (bt - 1f) * 45f
                                                        val dip = 1f - 0.14f * kotlin.math.sin(bt * kotlin.math.PI).toFloat()
                                                        scaleX = dip
                                                        scaleY = dip
                                                    },
                                            )
                                        }
                                        if (showSearchOrbIcon) {
                                            val searchDesc = if (isHomeSearchFaceActive) "返回在读" else "搜索漫画"
                                            val orbTintProvider: () -> Color = {
                                                val df = darkSurfaceFracState.value.coerceIn(0f, 1f)
                                                if (isHomeSearchFaceActive) {
                                                    lerpColor(
                                                        palette.accentText,
                                                        lerpColor(palette.primarySoft, Color.White, 0.28f),
                                                        df,
                                                    )
                                                } else if (appIsLight) {
                                                    lerpColor(palette.text, Color(0xFFF5F7FC), df)
                                                } else {
                                                    lerpColor(Color(0xFF1A1C24), palette.text, df)
                                                }
                                            }
                                            val orbSemanticsModifier = if (isHomeSearchModeActive) {
                                                Modifier.semantics {
                                                    role = Role.Button
                                                    onClick {
                                                        if (actionEnabledState.value) {
                                                            performConfirmHaptic()
                                                            latestHomeToggleSearchFace.value?.invoke()
                                                            true
                                                        } else {
                                                            false
                                                        }
                                                    }
                                                }
                                            } else {
                                                Modifier
                                            }
                                            // Front face icon: Search (🔍)
                                            LiquidDockVectorTintIcon(
                                                imageVector = Icons.Rounded.Search,
                                                contentDescription = if (isHomeSearchModeActive && !isHomeSearchFaceActive) searchDesc else null,
                                                tintProvider = orbTintProvider,
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .then(if (!isHomeSearchFaceActive) orbSemanticsModifier else Modifier)
                                                    .graphicsLayer {
                                                        val t = homeSearchMorphAnim.value.coerceIn(0f, 1f)
                                                        val backT = homeSearchFaceBackMorphAnim.value.coerceIn(0f, 1f)
                                                        val frontVis = ((1f - backT * 1.45f)).coerceIn(0f, 1f)
                                                        alpha = (((t - 0.30f) / 0.70f).coerceIn(0f, 1f)) * frontVis
                                                        rotationZ = -90f * (1f - t) + 75f * backT + homeSearchFlipImpulseRotation.value
                                                        val s = (0.72f + 0.28f * t) * (1f - 0.24f * backT) * homeSearchFlipImpulseScale.value
                                                        scaleX = s
                                                        scaleY = s
                                                    },
                                            )
                                            // Back face icon: Book (📖 返回在读)
                                            LiquidDockVectorTintIcon(
                                                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                                contentDescription = if (isHomeSearchModeActive && isHomeSearchFaceActive) searchDesc else null,
                                                tintProvider = orbTintProvider,
                                                modifier = Modifier
                                                    .size(21.dp)
                                                    .then(if (isHomeSearchFaceActive) orbSemanticsModifier else Modifier)
                                                    .graphicsLayer {
                                                        val t = homeSearchMorphAnim.value.coerceIn(0f, 1f)
                                                        val backT = homeSearchFaceBackMorphAnim.value.coerceIn(0f, 1f)
                                                        val backVis = ((backT - 0.22f) / 0.78f).coerceIn(0f, 1f)
                                                        alpha = (((t - 0.30f) / 0.70f).coerceIn(0f, 1f)) * backVis
                                                        rotationZ = -75f * (1f - backT) + homeSearchFlipImpulseRotation.value
                                                        val s = (0.72f + 0.28f * t) * (0.76f + 0.24f * backT) * homeSearchFlipImpulseScale.value
                                                        scaleX = s
                                                        scaleY = s
                                                    },
                                            )
                                        }
                                        if (showSwapOrbIcon) {
                                            val flipDesc = if (isStatsAnnotationsFace) "切换至海报墙" else "切换至标注墙"
                                            LiquidDockVectorTintIcon(
                                                imageVector = Icons.Rounded.SwapHoriz,
                                                contentDescription = if (isStatsDualWallActive) flipDesc else null,
                                                tintProvider = {
                                                    val df = darkSurfaceFracState.value.coerceIn(0f, 1f)
                                                    if (isStatsAnnotationsFace) {
                                                        lerpColor(
                                                            palette.accentText,
                                                            lerpColor(palette.primarySoft, Color.White, 0.28f),
                                                            df,
                                                        )
                                                    } else if (appIsLight) {
                                                        lerpColor(palette.text, Color(0xFFF5F7FC), df)
                                                    } else {
                                                        lerpColor(Color(0xFF1A1C24), palette.text, df)
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(23.dp)
                                                    .then(
                                                        if (isStatsDualWallActive) {
                                                            Modifier.semantics {
                                                                role = Role.Button
                                                                onClick {
                                                                    if (actionEnabledState.value) {
                                                                        performConfirmHaptic()
                                                                        latestStatsToggleWallFace.value?.invoke()
                                                                        true
                                                                    } else {
                                                                        false
                                                                    }
                                                                }
                                                            }
                                                        } else {
                                                            Modifier
                                                        },
                                                    )
                                                    .graphicsLayer {
                                                        val t = statsFlipMorphAnim.value.coerceIn(0f, 1f)
                                                        alpha = ((t - 0.30f) / 0.70f).coerceIn(0f, 1f)
                                                        rotationZ = -180f * (1f - t) + statsFlipImpulseRotation.value
                                                        val s = (0.72f + 0.28f * t) * statsFlipImpulseScale.value
                                                        scaleX = s
                                                        scaleY = s
                                                    },
                                            )
                                        }
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "退出批量选择",
                                        tint = palette.text,
                                        modifier = Modifier.size(23.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal class DockActiveIconsBackdrop(
    private val layer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    private val layerCoordsState: State<LayoutCoordinates?>,
) : Backdrop {
    override val isCoordinatesDependent: Boolean = true
    private val inverseScope: GraphicsLayerScope = GraphicsLayerScope()

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val targetCoords = coordinates ?: return
        val srcCoords = layerCoordsState.value?.takeIf { it.isAttached } ?: return
        if (!targetCoords.isAttached) return
        if (layer.size.width <= 0 || layer.size.height <= 0) return
        val offset = try {
            srcCoords.localPositionOf(targetCoords, Offset.Zero)
        } catch (_: Exception) {
            targetCoords.positionInWindow() - srcCoords.positionInWindow()
        }
        withTransform({
            if (layerBlock != null) {
                inverseScope.scaleX = 1f
                inverseScope.scaleY = 1f
                inverseScope.translationX = 0f
                inverseScope.translationY = 0f
                inverseScope.transformOrigin = TransformOrigin(0f, 0f)
                inverseScope.layerBlock()
                val sx = inverseScope.scaleX
                val sy = inverseScope.scaleY
                // Match Kyant0 InverseLayerScope.inverseTransformAtTopLeft:
                // `localPositionOf(targetCoords, Offset.Zero)` already includes `layerBlock`'s
                // translationX/Y, so ONLY undo scale around TopLeft (Offset.Zero)!
                if (sx != 1f || sy != 1f) {
                    scale(
                        scaleX = if (sx != 0f) 1f / sx else 1f,
                        scaleY = if (sy != 0f) 1f / sy else 1f,
                        pivot = Offset.Zero,
                    )
                }
            }
            translate(left = -offset.x, top = -offset.y)
        }) {
            drawLayer(layer)
        }
    }
}

@Composable
internal fun BoxScope.LiquidDockDropletOverlay(
    useVitroDroplet: Boolean,
    dockSceneBackdrop: GlassBackdrop?,
    dockKyantBackdrop: Backdrop? = null,
    dockActiveIconsBackdrop: Backdrop? = null,
    activeIconsLayer: androidx.compose.ui.graphics.layer.GraphicsLayer? = null,
    activeIconsCoordsState: State<LayoutCoordinates?>? = null,
    activeIconsRecordedProvider: () -> Boolean = { false },
    dockPreBlurredHolder: SharedPreBlurredVitroBackdrop? = null,
    batchProgressState: State<Float>,
    isDockGlassSuspended: Boolean,
    isLensLiftedState: State<Boolean>,
    lift: DockSpring,
    stretch: DockSpring,
    glow: DockSpring,
    glowSpread: DockSpring,
    glowAtProvider: () -> Offset,
    animatedPillWidthState: State<Dp>,
    targetPillWidthDp: Dp = 300.dp,
    computeLensRectPx: (Float) -> Rect,
    appIsLight: Boolean,
    darkSurfaceFracState: State<Float>,
    powerSave: Boolean,
    blurLevel: Float,
    distortionLevel: Float,
    dockAppearance: GlassAppearance,
    lensShellShader: RuntimeShader?,
    cachedLensShellPaint: AndroidPaint,
) {
    val rootKyantBackdrop = LocalKyantBackdrop.current
    val useKyantDroplet = dockKyantBackdrop != null &&
        !powerSave &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    if (useVitroDroplet && dockSceneBackdrop != null) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(if (useKyantDroplet) Modifier else Modifier.glassEffectContainer(spacing = 0.dp)),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val batchFade = (1f - batchProgressState.value.coerceIn(0f, 1f))
                if (batchFade <= 0.005f || isDockGlassSuspended) return@Canvas
                val lifted = lift.value.coerceIn(0f, 1.08f)
                if (lifted <= 0.01f) return@Canvas
                val pillWidthPx = animatedPillWidthState.value.toPx()
                val rawLens = computeLensRectPx(pillWidthPx)
                val stretchPx = stretch.value
                val lensRectPx = Rect(
                    left = rawLens.left + stretchPx,
                    top = rawLens.top,
                    right = rawLens.right + stretchPx,
                    bottom = rawLens.bottom,
                )
                if (lensRectPx.width <= 1f || lensRectPx.height <= 1f) return@Canvas
                if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@Canvas
                val lensR = lensRectPx.height * 0.5f
                val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
                PrebakedOuterShadow.draw(
                    scope = this,
                    left = lensRectPx.left,
                    top = lensRectPx.top,
                    width = lensRectPx.width,
                    height = lensRectPx.height,
                    spreadPx = 12.dp.toPx() * lifted.coerceAtLeast(0.30f),
                    tint = Color.Black,
                    alpha = (0.09f + 0.13f * darkFrac) * lifted * batchFade,
                    cornerRadiusPx = lensR,
                )
            }
            DockLiftedGlassDroplet(
                dockSceneBackdrop = dockSceneBackdrop,
                dockKyantBackdrop = if (useKyantDroplet) dockKyantBackdrop else null,
                dockActiveIconsBackdrop = if (useKyantDroplet) dockActiveIconsBackdrop else null,
                rootKyantBackdrop = if (useKyantDroplet) rootKyantBackdrop else null,
                rootPreBlurredHolder = if (useKyantDroplet) dockPreBlurredHolder else null,
                isLensLiftedState = isLensLiftedState,
                isDockGlassSuspended = isDockGlassSuspended,
                liftState = lift,
                stretchState = stretch,
                pillWidthDpProvider = { animatedPillWidthState.value },
                targetPillWidthDp = targetPillWidthDp,
                computeLensRectPx = computeLensRectPx,
                appIsLight = appIsLight,
                darkSurfaceFracState = darkSurfaceFracState,
                blurLevel = blurLevel,
                distortionLevel = distortionLevel,
                appearance = dockAppearance,
            )
        }
    }
    if (!useKyantDroplet &&
        useVitroDroplet &&
        lensShellShader != null &&
        !powerSave &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val batchFade = (1f - batchProgressState.value.coerceIn(0f, 1f))
            if (batchFade <= 0.005f || isDockGlassSuspended) return@Canvas
            val lifted = lift.value.coerceIn(0f, 1.08f)
            if (lifted <= 0.005f) return@Canvas
            if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@Canvas
            val pillWidthPx = animatedPillWidthState.value.toPx()
            val rawLens = computeLensRectPx(pillWidthPx)
            val stretchPx = stretch.value
            val lensRectPx = Rect(
                left = rawLens.left + stretchPx,
                top = rawLens.top,
                right = rawLens.right + stretchPx,
                bottom = rawLens.bottom,
            )
            if (lensRectPx.width <= 1f || lensRectPx.height <= 1f) return@Canvas
            val glowReachPx = GLOW_REACH_DP.dp.toPx() * (1f + GLOW_GROWTH * glowSpread.value)
            val glowStrength = (GLOW_PEAK * glow.value * glow.value * batchFade).coerceIn(0f, 1f)
            val shellScale = 0.88f + distortionLevel * 0.34f
            drawLiftedDropletShell(
                shader = lensShellShader,
                paint = cachedLensShellPaint,
                lensRectPx = lensRectPx,
                cornerRadiusPx = lensRectPx.height * 0.5f,
                lift = lifted,
                batchFade = batchFade,
                darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f),
                glowAt = glowAtProvider().let { Offset(it.x + stretchPx, it.y) },
                glowStrength = glowStrength,
                glowReachPx = glowReachPx,
                shellScale = shellScale,
            )
        }
    }
}

@Composable
internal fun LiquidDockBatchRow(
    batchInteractive: Boolean,
    batchAllSelected: Boolean,
    batchHasSelection: Boolean,
    batchSingleSelected: Boolean = false,
    batchDeleteArmed: Boolean = false,
    activeTint: Color,
    inactiveColor: Color,
    dangerTint: Color,
    onBatchSelectAll: () -> Unit,
    onBatchMoveToShelf: () -> Unit,
    onBatchEditSingleBook: () -> Unit = {},
    onBatchMergeSeries: () -> Unit,
    onBatchDelete: () -> Unit,
    performTickHaptic: () -> Unit,
    performConfirmHaptic: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = (BAR_PADDING_DP * 2f).dp,
                vertical = (LENS_OVERFLOW_PAD_DP + BAR_PADDING_DP).dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockBatchActionSlot(
            icon = if (batchAllSelected) Icons.Rounded.CheckCircle else Icons.Rounded.SelectAll,
            label = if (batchAllSelected) "取消全选" else "全选",
            tint = if (batchAllSelected) activeTint else inactiveColor,
            enabled = batchInteractive,
            isHighlighted = batchAllSelected,
            highlightTint = activeTint,
            onClick = {
                performTickHaptic()
                onBatchSelectAll()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        DockBatchActionSlot(
            icon = Icons.AutoMirrored.Rounded.DriveFileMove,
            label = "移至书架",
            tint = inactiveColor,
            enabled = batchInteractive && batchHasSelection,
            onClick = {
                performConfirmHaptic()
                onBatchMoveToShelf()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        DockBatchActionSlot(
            icon = if (batchSingleSelected) Icons.Rounded.Edit else Icons.Rounded.AutoAwesomeMotion,
            label = if (batchSingleSelected) "编辑信息" else "合并系列",
            tint = inactiveColor,
            enabled = batchInteractive && batchHasSelection,
            onClick = {
                performConfirmHaptic()
                if (batchSingleSelected) {
                    onBatchEditSingleBook()
                } else {
                    onBatchMergeSeries()
                }
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        DockBatchActionSlot(
            icon = if (batchDeleteArmed) Icons.Rounded.Check else Icons.Rounded.DeleteOutline,
            label = if (batchDeleteArmed) "确认删除" else "删除",
            tint = dangerTint,
            enabled = batchInteractive && batchHasSelection,
            isHighlighted = batchDeleteArmed,
            highlightTint = dangerTint,
            mutedAlpha = 0.34f,
            onClick = {
                performConfirmHaptic()
                onBatchDelete()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
    }
}

@Composable
internal fun DockLiftedGlassDroplet(
    dockSceneBackdrop: GlassBackdrop,
    dockKyantBackdrop: Backdrop? = null,
    dockActiveIconsBackdrop: Backdrop? = null,
    rootKyantBackdrop: Backdrop? = null,
    rootPreBlurredHolder: SharedPreBlurredVitroBackdrop? = null,
    isLensLiftedState: State<Boolean>,
    isDockGlassSuspended: Boolean = false,
    liftState: DockSpring,
    stretchState: DockSpring,
    pillWidthDpProvider: () -> androidx.compose.ui.unit.Dp,
    targetPillWidthDp: Dp = 300.dp,
    computeLensRectPx: (Float) -> Rect,
    appIsLight: Boolean,
    darkSurfaceFracState: State<Float>,
    blurLevel: Float,
    distortionLevel: Float,
    appearance: GlassAppearance,
) {
    if (dockKyantBackdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val latestSuspended = rememberUpdatedState(isDockGlassSuspended)
        val latestPillWidthDpProvider = rememberUpdatedState(pillWidthDpProvider)
        val latestComputeLensRectPx = rememberUpdatedState(computeLensRectPx)
        // Composite BOTH the outer Dock capsule (`dockKyantBackdrop`) AND the vibrant active-colored
        // icons/labels (`dockActiveIconsBackdrop`) into a SINGLE Kyant0 7-band chromatic prism pass:
        // - Dock capsule gets subtle vertical compression (0.87x) so its bright top/bottom specular rims
        //   sit squarely at y_rim ≈ 8.7dp inside the 72dp droplet, producing Fig 1's iconic twin
        //   closed-oval rainbow caustics with zero fake rings in uniform interiors;
        // - Active-colored icons & labels keep 1:1 coordinate continuity across the grey<->colored split
        //   boundary so edge characters like `统` are never eaten while smoothly refracting along the rim.
        val effectiveKyantBackdrop = remember(
            dockKyantBackdrop,
            dockActiveIconsBackdrop,
            liftState,
            isLensLiftedState,
        ) {
            object : Backdrop {
                override val isCoordinatesDependent: Boolean = true
                override fun DrawScope.drawBackdrop(
                    density: Density,
                    coordinates: LayoutCoordinates?,
                    layerBlock: (GraphicsLayerScope.() -> Unit)?,
                ) {
                    val t = liftState.value.coerceIn(0f, 1f)
                    if (latestSuspended.value || !isLensLiftedState.value || t <= 0.005f) return
                    scale(scaleX = 1f - 0.04f * t, scaleY = 1f - 0.13f * t) {
                        with(dockKyantBackdrop) {
                            drawBackdrop(density, coordinates, layerBlock)
                        }
                    }
                    if (dockActiveIconsBackdrop != null) {
                        with(dockActiveIconsBackdrop) {
                            drawBackdrop(density, coordinates, layerBlock)
                        }
                    }
                }
            }
        }
        val staticDropletHighlight = remember(appIsLight) {
            Highlight.Default.copy(alpha = if (appIsLight) 0.56f else 0.72f)
        }
        // Lock DrawBackdropNode + HighlightNode to a SINGLE screen-width-constant size across ALL 4 tabs
        // (NEVER resizing on Tab 0/1/2 <-> Tab 3 `+` orb visibility changes!). Resizing DrawBackdropNode
        // + updating BlockGraphicsLayerModifier/DrawBackdropElement mid-tap caused Compose/HWUI to freeze
        // a stale transform/alpha snapshot on DrawBackdropNode (producing blank or dim-shrunken droplets).
        val staticBaseW = remember(density, targetPillWidthDp) {
            with(density) {
                val targetPillPx = targetPillWidthDp.toPx().coerceAtLeast(1f)
                val padPx = BAR_PADDING_DP.dp.toPx()
                val growthPx = LENS_GROWTH_DP.dp.toPx()
                (((targetPillPx - padPx * 4f).coerceAtLeast(1f) / 4f) + padPx * 2f + growthPx * 2f)
                    .roundToInt()
                    .coerceAtLeast(1)
            }
        }
        val staticBaseH = remember(density) {
            with(density) {
                val padPx = BAR_PADDING_DP.dp.toPx()
                val growthPx = LENS_GROWTH_DP.dp.toPx()
                (BAR_HEIGHT_DP.dp.toPx() - padPx * 2f + growthPx * 2f)
                    .roundToInt()
                    .coerceAtLeast(1)
            }
        }
        // Keep EVERY lambda passed to `drawBackdrop(...)` remember-stable so `BlockGraphicsLayerElement`
        // and `DrawBackdropElement` NEVER churn (`update()` / `invalidateDrawCache()`) on tab switches!
        val dropletShape: () -> androidx.compose.ui.graphics.Shape = remember { { CircleShape } }
        val dropletHighlight: () -> Highlight = remember(staticDropletHighlight) { { staticDropletHighlight } }
        val dropletEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(appIsLight) {
            {
                // Guard against DrawBackdropNode.onAttach() invoking effects before first draw when
                // `size == Size.Unspecified` (`Float.NaN`), preventing NaN uniforms in RuntimeShader.
                if (size.width.isFinite() && size.height.isFinite() && size.width > 1f && size.height > 1f) {
                    vibrancy()
                    val refractionHeightPx = 10.5.dp.toPx().coerceAtMost(size.minDimension * 0.42f)
                    val refractionAmountPx = (if (appIsLight) 15.dp else 14.5.dp).toPx()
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
                        setFloatUniform("depthEffect", if (appIsLight) 0.96f else 0.94f)
                        setFloatUniform("chromaticAberration", if (appIsLight) 1.38f else 1.48f)
                    }
                }
            }
        }
        val dropletLayerBlock: GraphicsLayerScope.() -> Unit = remember(
            density,
            staticBaseW,
            staticBaseH,
            liftState,
            stretchState,
            isLensLiftedState,
        ) {
            {
                val t = liftState.value.coerceIn(0f, 1f)
                // Enforce CircleShape clip directly on the outer RenderNode so HWUI never drops
                // the inner Offscreen clip into a rectangular bounding box while alpha < 1f.
                clip = true
                shape = CircleShape
                if (latestSuspended.value || !isLensLiftedState.value || t <= 0.005f) {
                    alpha = 0f
                } else {
                    // Use captured Compose `density` (NOT `this.toPx()`), since `inverseScope`
                    // has density == 1f during backdrop inverse-transform evaluation.
                    val pillW = with(density) { latestPillWidthDpProvider.value().toPx() }
                    val r = latestComputeLensRectPx.value(pillW)
                    val sx = (r.width / staticBaseW.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.22f)
                    val sy = (r.height / staticBaseH.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.16f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = stretchState.value + r.left
                    translationY = r.top
                    scaleX = sx
                    scaleY = sy
                    alpha = t
                }
            }
        }
        val dropletOnDrawBackdrop: DrawScope.(DrawScope.() -> Unit) -> Unit = remember {
            { drawBackdrop -> drawBackdrop() }
        }
        val dropletOnDrawSurface: DrawScope.() -> Unit = remember(liftState, darkSurfaceFracState, isLensLiftedState) {
            {
                val t = liftState.value.coerceIn(0f, 1f)
                if (!latestSuspended.value && isLensLiftedState.value && t > 0.005f) {
                    val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
                    val surfAlpha = (0.028f + (0.018f - 0.028f) * darkFrac) * t
                    val r = size.minDimension * 0.5f
                    drawRoundRect(
                        color = Color.White.copy(alpha = surfAlpha),
                        cornerRadius = CornerRadius(r, r),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .layout { measurable, _ ->
                    val placeable = measurable.measure(Constraints.fixed(staticBaseW, staticBaseH))
                    layout(staticBaseW, staticBaseH) {
                        placeable.placeRelative(0, 0)
                    }
                }
                .drawWithContent {
                    val t = liftState.value.coerceIn(0f, 1f)
                    if (!latestSuspended.value && isLensLiftedState.value && t > 0.005f) {
                        drawContent()
                    }
                }
                .drawBackdrop(
                    backdrop = effectiveKyantBackdrop,
                    shape = dropletShape,
                    effects = dropletEffects,
                    highlight = dropletHighlight,
                    // Shadow is already painted by LiquidDockDropletOverlay's PrebakedOuterShadow;
                    // disabling Kyant0's default shadow & innerShadow removes a 543x501 FBO, a 275x221 FBO,
                    // and a per-frame 329x329 CPU blur-mask Texture upload on every Dock travel frame.
                    shadow = null,
                    innerShadow = null,
                    layerBlock = dropletLayerBlock,
                    onDrawBackdrop = dropletOnDrawBackdrop,
                    onDrawSurface = dropletOnDrawSurface,
                ),
        )
        return
    }
    val liftedGlass = if (isDockGlassSuspended || !isLensLiftedState.value) {
        Glass.Identity
    } else {
        val t = liftState.value.coerceIn(0f, 1f)
        if (t <= 0.005f) {
            Glass.Identity
        } else {
            val tSmooth = t * t
            val clampedBlur = blurLevel.coerceIn(0f, 1f)
            val clampedDistortion = distortionLevel.coerceIn(0f, 1f)
            // Skip per-resize BlurTaps acrossEffect FBO pyramid on the fast-moving droplet so
            // optical magnification, edge refraction, brightness, and specular rim stay crisp at zero FBO churn.
            val blurVal = 0.dp
            val refractionHeightVal = (8.5f + clampedDistortion * 10.5f) * t
            val refractionAmountVal = (6.0f + clampedDistortion * 13.0f) * t
            val dispersionVal = (1.8f + clampedDistortion * 2.4f) * t
            val magnificationVal = 1f + (0.09f + clampedDistortion * 0.14f) * t
            val brightnessVal = (if (appIsLight) 0.008f + clampedBlur * 0.032f else 0.014f + clampedBlur * 0.056f) * tSmooth
            val highlightVal = (0.95f + clampedDistortion * 0.55f) * t
            val saturationVal = 1f + (0.06f + clampedDistortion * 0.14f) * t
            val tintAlpha = if (appIsLight) (clampedBlur * 0.08f) * tSmooth else (clampedBlur * 0.05f) * tSmooth
            val tintVal = when {
                tintAlpha <= 0.001f -> Color.Unspecified
                appIsLight -> Color.White.copy(alpha = tintAlpha)
                else -> Color(0xFFE8EEF8).copy(alpha = tintAlpha)
            }
            Glass.Clear.copy(
                blurRadius = blurVal,
                refractionHeight = refractionHeightVal.dp,
                refractionAmount = refractionAmountVal.dp,
                dispersion = dispersionVal,
                magnification = magnificationVal,
                saturation = saturationVal,
                brightness = brightnessVal,
                appearance = appearance,
                tint = tintVal,
                dimming = 0f,
                highlightIntensity = highlightVal,
                shadowRadius = 0.dp,
                shadowOffset = 0.dp,
                shadowOpacity = 0f,
                isInteractive = false,
            )
        }
    }
    Box(
        modifier = Modifier
            .layout { measurable, _ ->
                val pillW = pillWidthDpProvider().toPx()
                val r = computeLensRectPx(pillW)
                val w = r.width.roundToInt().coerceAtLeast(1)
                val h = r.height.roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) {
                    placeable.placeRelative(
                        stretchState.value.roundToInt() + r.left.roundToInt(),
                        r.top.roundToInt(),
                    )
                }
            }
            .glassEffect(
                backdrop = dockSceneBackdrop,
                glass = liftedGlass,
                shape = CircleShape,
            ),
    )
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLiftedDropletShell(
    shader: RuntimeShader,
    paint: AndroidPaint,
    lensRectPx: Rect,
    cornerRadiusPx: Float,
    lift: Float,
    batchFade: Float,
    darkFrac: Float,
    glowAt: Offset,
    glowStrength: Float,
    glowReachPx: Float,
    shellScale: Float,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    shader.setFloatUniform("uLensOrigin", lensRectPx.left, lensRectPx.top)
    shader.setFloatUniform("uLensSize", lensRectPx.width, lensRectPx.height)
    shader.setFloatUniform("uLift", lift)
    shader.setFloatUniform("uBatchFade", batchFade)
    shader.setFloatUniform("uIsDark", darkFrac.coerceIn(0f, 1f))
    shader.setFloatUniform("uGlowAt", glowAt.x, glowAt.y)
    shader.setFloatUniform("uGlowStrength", glowStrength)
    shader.setFloatUniform("uGlowReach", glowReachPx)
    shader.setFloatUniform("uDensity", this.density)
    shader.setFloatUniform("uShellScale", shellScale)
    paint.shader = shader
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawRoundRect(
            lensRectPx.left,
            lensRectPx.top,
            lensRectPx.right,
            lensRectPx.bottom,
            cornerRadiusPx,
            cornerRadiusPx,
            paint,
        )
    }
}

@Composable
internal fun DockBatchActionSlot(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isHighlighted: Boolean = false,
    highlightTint: Color = tint,
    mutedAlpha: Float = 0.34f,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.89f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 480f),
        label = "batchSlotScale",
    )
    // Elastic confirmation pulse when toggling 全选 <-> 取消全选 or 删除 <-> 确认删除
    val togglePulse = remember { androidx.compose.animation.core.Animatable(1f) }
    var lastHighlightKey by remember { mutableStateOf(Pair(isHighlighted, label)) }
    LaunchedEffect(isHighlighted, label) {
        val nextKey = Pair(isHighlighted, label)
        if (nextKey != lastHighlightKey) {
            lastHighlightKey = nextKey
            togglePulse.snapTo(0.92f)
            togglePulse.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.50f, stiffness = 460f),
            )
        }
    }
    val contentAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else mutedAlpha,
        animationSpec = tween(durationMillis = 170),
        label = "batchSlotAlpha",
    )
    val targetTint = if (isHighlighted && enabled) highlightTint else tint
    val animatedTint by androidx.compose.animation.animateColorAsState(
        targetValue = targetTint,
        animationSpec = tween(durationMillis = 180),
        label = "batchSlotTint",
    )
    val targetBg = when {
        pressed && enabled -> targetTint.copy(alpha = 0.13f)
        isHighlighted && enabled -> highlightTint.copy(alpha = 0.14f)
        else -> Color.Transparent
    }
    val animatedBg by androidx.compose.animation.animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 180),
        label = "batchSlotBg",
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(animatedBg)
            .graphicsLayer {
                val combinedScale = scale * togglePulse.value
                scaleX = combinedScale
                scaleY = combinedScale
                alpha = contentAlpha
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = Pair(icon, label),
            transitionSpec = {
                (androidx.compose.animation.fadeIn(tween(160)) +
                    androidx.compose.animation.scaleIn(
                        initialScale = 0.80f,
                        animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
                    )) togetherWith
                    (androidx.compose.animation.fadeOut(tween(100)) +
                        androidx.compose.animation.scaleOut(targetScale = 0.84f, animationSpec = tween(100)))
            },
            contentKey = { it.second },
            label = "batchSlotContent",
        ) { (curIcon, curLabel) ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = curIcon,
                    contentDescription = curLabel,
                    tint = animatedTint,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = curLabel,
                    color = animatedTint,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = if (isHighlighted && enabled) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
