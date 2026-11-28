package com.squartor.reader

import android.view.Choreographer
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.util.lerp
import com.squartor.reader.ui.glass.computeLightColorWashPalette
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.washLegibleTextShadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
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
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlinx.coroutines.Job
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalAmbientFlowSeconds
import com.squartor.reader.ui.glass.LocalAppBrightnessMode
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSharedWaterfallVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.rememberIos27Glass
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.GlassBackdrop
import com.squartor.reader.ui.screens.ShelfActionPillItem
import com.squartor.reader.ui.screens.ShelfUnifiedActionPillButton
import com.squartor.reader.ui.screens.StatsGranularity

/**
 * 纯 GPU 零重组、零重排、零 FBO 重分配的顶部大卡片 ↔ 书架筛选胶囊一镜到底形变壳：
 * - Vitro 液态玻璃壳固定按 startHeightDp 一次性测量并锁定静态 Glass 参数，杜绝 120Hz 逐帧重建 RenderEffect 与 FBO；
 * - 高度收缩/展开、圆角裁切、Card→FilterTrack 熏色渐变与底边高光全部在 Draw 阶段完成；
 * - 两端内容仅在 graphicsLayer 阶段更新透明度、缩放与垂直对齐，实现真 120Hz 零卡顿。
 */
@Composable
internal fun HomeShelfMorphTopCapsule(
    morphState: HomeShelfMorphState,
    isActive: Boolean,
    host: SharedTopChromeHost,
    palette: AppPalette,
    readingStyle: com.squartor.reader.model.ReadingStyle,
    isLight: Boolean,
    powerSave: Boolean,
    suspended: Boolean,
    fallbackBackdrop: GlassBackdrop?,
) {
    val density = LocalDensity.current
    val startHeightPx = morphState.capturedTab0FootprintHeightPx.takeIf { it > 1f }
        ?: morphState.tab0FootprintHeightPx.takeIf { it > 1f }
        ?: with(density) { 142.dp.toPx() }
    val endHeightPx = with(density) { 44.dp.toPx() }
    val startHeightDp = with(density) { startHeightPx.toDp() }
    val cornerPx = with(density) { 22.dp.toPx() }
    val morphShape = remember { RoundedCornerShape(22.dp) }
    val sharedWaterfallBackdrop = LocalSharedWaterfallVitroBackdrop.current
    val morphBackdrop = if (powerSave || suspended) null else (sharedWaterfallBackdrop ?: fallbackBackdrop)

    val startGlass = rememberIos27Glass(
        style = readingStyle,
        palette = palette,
        variant = Ios27GlassVariant.Card,
    )
    val dockBlurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
    val filterEndTint = remember(isLight, dockBlurLevel) {
        if (!isLight) {
            Color.White.copy(alpha = (0.06f + 0.06f * dockBlurLevel).coerceIn(0.05f, 0.14f))
        } else {
            Color.White.copy(alpha = (0.72f + 0.14f * dockBlurLevel).coerceIn(0.68f, 0.88f))
        }
    }
    val isolatedCardBackdrop = com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop(morphBackdrop)
    val isolatedTrackBackdrop = com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop(morphBackdrop)
    val shadowPadIntPx = with(density) { 20.dp.roundToPx() }
    val shadowPadPx = shadowPadIntPx.toFloat()
    val clipPathObj = remember { Path() }
    val cardGlassLayer = rememberGraphicsLayer()
    val cardGlassCacheState = remember {
        object {
            var valid = false
            var w = 0
            var h = 0
            var light = false
        }
    }
    val trackGlassLayer = rememberGraphicsLayer()
    val trackGlassCacheState = remember {
        object {
            var valid = false
            var w = 0
            var h = 0
            var light = false
        }
    }
    val tab0ContentLayer = rememberGraphicsLayer()
    val tab0CacheState = remember {
        object {
            var valid = false
            var w = 0
            var h = 0
            var light = false
            var sig = 0
        }
    }
    val tab1ContentLayer = rememberGraphicsLayer()
    val tab1CacheState = remember {
        object {
            var valid = false
            var w = 0
            var h = 0
            var light = false
            var sig = 0
        }
    }
    LaunchedEffect(isActive) {
        val strategy = if (isActive) {
            LayerCompositingStrategy.Offscreen
        } else {
            LayerCompositingStrategy.Auto
        }
        cardGlassLayer.compositingStrategy = strategy
        trackGlassLayer.compositingStrategy = strategy
        tab0ContentLayer.compositingStrategy = strategy
        tab1ContentLayer.compositingStrategy = strategy
        if (!isActive) {
            cardGlassCacheState.valid = false
            trackGlassCacheState.valid = false
            tab0CacheState.valid = false
            tab1CacheState.valid = false
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            cardGlassCacheState.valid = false
            trackGlassCacheState.valid = false
            tab0CacheState.valid = false
            tab1CacheState.valid = false
            cardGlassLayer.compositingStrategy = LayerCompositingStrategy.Auto
            trackGlassLayer.compositingStrategy = LayerCompositingStrategy.Auto
            tab0ContentLayer.compositingStrategy = LayerCompositingStrategy.Auto
            tab1ContentLayer.compositingStrategy = LayerCompositingStrategy.Auto
        }
    }

    fun DrawScope.drawThreeSliceGlassLayer(
        layer: GraphicsLayer,
        layerLogicalH: Float,
        targetH: Float,
        alpha: Float,
    ) {
        if (alpha <= 0.003f) return
        layer.alpha = alpha
        val w = size.width
        val dh = targetH - layerLogicalH
        if (kotlin.math.abs(dh) <= 0.75f) {
            translate(left = -shadowPadPx, top = -shadowPadPx) {
                drawLayer(layer)
            }
            return
        }
        val midY = layerLogicalH * 0.5f
        if (dh < 0f) {
            val splitY = targetH * 0.5f
            clipRect(left = -shadowPadPx, top = -shadowPadPx, right = w + shadowPadPx, bottom = splitY) {
                translate(left = -shadowPadPx, top = -shadowPadPx) {
                    drawLayer(layer)
                }
            }
            clipRect(left = -shadowPadPx, top = splitY, right = w + shadowPadPx, bottom = targetH + shadowPadPx) {
                translate(left = -shadowPadPx, top = dh - shadowPadPx) {
                    drawLayer(layer)
                }
            }
        } else {
            val capH = (midY - 1f).coerceAtLeast(1f)
            val botCapTop = (targetH - capH).coerceAtLeast(capH)
            clipRect(left = -shadowPadPx, top = -shadowPadPx, right = w + shadowPadPx, bottom = capH) {
                translate(left = -shadowPadPx, top = -shadowPadPx) {
                    drawLayer(layer)
                }
            }
            if (botCapTop > capH + 0.5f) {
                val midBandSrc = 2f
                val sy = ((botCapTop - capH) / midBandSrc).coerceAtLeast(1f)
                clipRect(left = -shadowPadPx, top = capH, right = w + shadowPadPx, bottom = botCapTop) {
                    withTransform({
                        translate(left = 0f, top = (capH + botCapTop) * 0.5f)
                        scale(scaleX = 1f, scaleY = sy, pivot = Offset.Zero)
                        translate(left = -shadowPadPx, top = -(midY + shadowPadPx))
                    }) {
                        drawLayer(layer)
                    }
                }
            }
            clipRect(left = -shadowPadPx, top = botCapTop, right = w + shadowPadPx, bottom = targetH + shadowPadPx) {
                translate(left = -shadowPadPx, top = dh - shadowPadPx) {
                    drawLayer(layer)
                }
            }
        }
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, start = 20.dp, end = 20.dp)
            .height(startHeightDp)
            .drawWithContent {
                if (!morphState.isActiveState.value) {
                    return@drawWithContent
                }
                this@drawWithContent.drawContent()
            },
    ) {
        // 1a. 在读大卡片真实 Vitro 玻璃底壳（Offscreen 纹理一次烘焙 + 20.dp 阴影留白，3-slice 纯 GPU 贴图零重复着色器）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val clampedT = morphState.morphTState.value.coerceIn(0f, 1f)
                    val trackRaw = ((clampedT - 0.26f) / 0.72f).coerceIn(0f, 1f)
                    val trackAlpha = trackRaw * trackRaw * (3f - 2f * trackRaw)
                    val cardAlpha = (1f - ((clampedT - 0.42f) / 0.56f).coerceIn(0f, 1f)).let {
                        it * it * (3f - 2f * it)
                    }
                    if (cardAlpha <= 0.003f && clampedT > 0.96f) return@drawWithContent
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    val curH = lerp(startHeightPx, endHeightPx, clampedT).coerceIn(endHeightPx, size.height.coerceAtLeast(endHeightPx))
                    if (wPx > 0 && hPx > 0) {
                        val needRecord = !cardGlassCacheState.valid ||
                            cardGlassCacheState.w != wPx ||
                            cardGlassCacheState.h != hPx ||
                            cardGlassCacheState.light != isLight
                        if (needRecord) {
                            com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                                from = morphBackdrop,
                                to = isolatedCardBackdrop,
                            )
                            cardGlassLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            cardGlassLayer.record(
                                size = IntSize(wPx + shadowPadIntPx * 2, hPx + shadowPadIntPx * 2),
                            ) {
                                translate(left = shadowPadPx, top = shadowPadPx) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                            cardGlassCacheState.valid = true
                            cardGlassCacheState.w = wPx
                            cardGlassCacheState.h = hPx
                            cardGlassCacheState.light = isLight
                        }
                        drawThreeSliceGlassLayer(
                            layer = cardGlassLayer,
                            layerLogicalH = size.height,
                            targetH = curH,
                            alpha = if (trackAlpha >= 0.997f) 0f else cardAlpha,
                        )
                    }
                }
                .ios27GlassSurface(
                    shape = morphShape,
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.Card,
                    backdrop = isolatedCardBackdrop,
                    tintOverride = startGlass.tint,
                    isInteractive = false,
                    showContrastBorder = false,
                    isHidden = false,
                    suspendVitroBlur = isolatedCardBackdrop == null,
                    showFingerHighlight = false,
                    glassOverride = startGlass,
                ),
        )
        // 1b. 书架筛选胶囊真实 44.dp Vitro 玻璃底壳：
        // 深色模式严禁在 t=0.26 冻结采样在读页彩色瀑布流的 Offscreen 快照（否则在 t=1.0 交接给纯黑书架背景时必然亮度闪变），
        // 改为在深色模式直接走实时单胶囊 Vitro 玻璃渲染，确保 0 <-> 1 交接零亮度/高光台阶。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .drawWithContent {
                    val clampedT = morphState.morphTState.value.coerceIn(0f, 1f)
                    val trackRaw = ((clampedT - 0.26f) / 0.72f).coerceIn(0f, 1f)
                    val trackAlpha = trackRaw * trackRaw * (3f - 2f * trackRaw)
                    if (trackAlpha <= 0.003f) return@drawWithContent
                    if (!isLight) {
                        com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                            from = morphBackdrop,
                            to = isolatedTrackBackdrop,
                        )
                        this@drawWithContent.drawContent()
                        return@drawWithContent
                    }
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    val curH = lerp(startHeightPx, endHeightPx, clampedT).coerceIn(endHeightPx, startHeightPx.coerceAtLeast(endHeightPx))
                    if (wPx > 0 && hPx > 0) {
                        val needRecord = !trackGlassCacheState.valid ||
                            trackGlassCacheState.w != wPx ||
                            trackGlassCacheState.h != hPx ||
                            trackGlassCacheState.light != isLight
                        if (needRecord) {
                            com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                                from = morphBackdrop,
                                to = isolatedTrackBackdrop,
                            )
                            trackGlassLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            trackGlassLayer.record(
                                size = IntSize(wPx + shadowPadIntPx * 2, hPx + shadowPadIntPx * 2),
                            ) {
                                translate(left = shadowPadPx, top = shadowPadPx) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                            trackGlassCacheState.valid = true
                            trackGlassCacheState.w = wPx
                            trackGlassCacheState.h = hPx
                            trackGlassCacheState.light = isLight
                        }
                        drawThreeSliceGlassLayer(
                            layer = trackGlassLayer,
                            layerLogicalH = size.height,
                            targetH = curH,
                            alpha = trackAlpha,
                        )
                    }
                }
                .graphicsLayer {
                    if (!isLight) {
                        val clampedT = morphState.morphTState.value.coerceIn(0f, 1f)
                        val trackRaw = ((clampedT - 0.26f) / 0.72f).coerceIn(0f, 1f)
                        alpha = trackRaw * trackRaw * (3f - 2f * trackRaw)
                    }
                }
                .ios27GlassSurface(
                    shape = CircleShape,
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = isolatedTrackBackdrop,
                    tintOverride = filterEndTint,
                    isInteractive = false,
                    showContrastBorder = false,
                    isHidden = false,
                    suspendVitroBlur = isolatedTrackBackdrop == null,
                    showFingerHighlight = false,
                ),
        )
        // 2. 内部内容裁切层（仅裁切卡片内部文字与胶囊，绝不裁切外层 Vitro 玻璃阴影与折射边）
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val clampedT = morphState.morphTState.value.coerceIn(0f, 1f)
                    val curH = lerp(startHeightPx, endHeightPx, clampedT).coerceIn(endHeightPx, size.height.coerceAtLeast(endHeightPx))
                    val r = cornerPx.coerceAtMost(minOf(size.width, curH) * 0.5f)
                    clipPathObj.reset()
                    clipPathObj.addRoundRect(
                        RoundRect(
                            left = 0f,
                            top = 0f,
                            right = size.width,
                            bottom = curH,
                            cornerRadius = CornerRadius(r, r),
                        ),
                    )
                    clipPath(clipPathObj) {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            // 在读页足迹内容层（按内容签名缓存 Offscreen GPU 纹理，三次 Hermite 平滑曲线缩放淡出）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .requiredHeight(startHeightDp)
                    .graphicsLayer {
                        val clampedT = morphState.morphTState.value.coerceIn(0f, 1f)
                        val curH = lerp(startHeightPx, endHeightPx, clampedT).coerceAtLeast(endHeightPx)
                        val rawA = (1f - clampedT / 0.45f).coerceIn(0f, 1f)
                        alpha = rawA * rawA * (3f - 2f * rawA)
                        val s = lerp(1f, 0.91f, (clampedT / 0.46f).coerceIn(0f, 1f))
                        scaleX = s
                        scaleY = s
                        translationY = (curH - startHeightPx) * 0.35f
                    }
                    .drawWithContent {
                        val clampedT = morphState.morphTState.value.coerceIn(0f, 1f)
                        if (clampedT >= 0.45f) return@drawWithContent
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        val sig = host.tab0FootprintContentSignature
                        if (wPx > 0 && hPx > 0) {
                            if (!tab0CacheState.valid ||
                                tab0CacheState.w != wPx ||
                                tab0CacheState.h != hPx ||
                                tab0CacheState.light != isLight ||
                                tab0CacheState.sig != sig
                            ) {
                                tab0ContentLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                tab0ContentLayer.record(size = IntSize(wPx, hPx)) {
                                    this@drawWithContent.drawContent()
                                }
                                tab0CacheState.valid = true
                                tab0CacheState.w = wPx
                                tab0CacheState.h = hPx
                                tab0CacheState.light = isLight
                                tab0CacheState.sig = sig
                            }
                            drawLayer(tab0ContentLayer)
                        } else {
                            this@drawWithContent.drawContent()
                        }
                    },
            ) {
                host.tab0FootprintMorphContent?.invoke()
            }
            // 书架页筛选胶囊轻量内容层（按内容签名缓存 Offscreen GPU 纹理，t=1 无死区即时响应）
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .graphicsLayer {
                        val clampedT = morphState.morphTState.value.coerceIn(0f, 1f)
                        val curH = lerp(startHeightPx, endHeightPx, clampedT).coerceAtLeast(endHeightPx)
                        val rawA = ((clampedT - 0.38f) / 0.62f).coerceIn(0f, 1f)
                        val smoothA = rawA * rawA * (3f - 2f * rawA)
                        alpha = smoothA
                        val s = lerp(0.93f, 1f, smoothA)
                        scaleX = s
                        scaleY = s
                        translationY = (curH - endHeightPx) * 0.5f
                    }
                    .drawWithContent {
                        val clampedT = morphState.morphTState.value.coerceIn(0f, 1f)
                        if (clampedT <= 0.38f) return@drawWithContent
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        val sig = host.tab1FilterContentSignature
                        if (wPx > 0 && hPx > 0) {
                            if (!tab1CacheState.valid ||
                                tab1CacheState.w != wPx ||
                                tab1CacheState.h != hPx ||
                                tab1CacheState.light != isLight ||
                                tab1CacheState.sig != sig
                            ) {
                                tab1ContentLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                tab1ContentLayer.record(size = IntSize(wPx, hPx)) {
                                    this@drawWithContent.drawContent()
                                }
                                tab1CacheState.valid = true
                                tab1CacheState.w = wPx
                                tab1CacheState.h = hPx
                                tab1CacheState.light = isLight
                                tab1CacheState.sig = sig
                            }
                            drawLayer(tab1ContentLayer)
                        } else {
                            this@drawWithContent.drawContent()
                        }
                    },
            ) {
                host.tab1FilterTrackMorphContent?.invoke(palette)
            }
        }
    }
}

