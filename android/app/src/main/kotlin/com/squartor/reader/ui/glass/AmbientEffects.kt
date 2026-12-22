package com.squartor.reader.ui.glass

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.RadialGradient as AndroidRadialGradient
import android.graphics.Shader as AndroidShader
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive as coroutineIsActive

/**
 * 统一的书籍封面组件（支持异步磁盘加载、圆角裁切与无封面 TXT 精致占位）。
 */
@Composable
fun BookCoverView(
    book: BookEntry,
    palette: AppPalette,
    width: Dp,
    height: Dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier,
    coverVersionTick: Int? = null,
) {
    val hasCoverPath = !book.coverPath.isNullOrBlank()
    val tick = coverVersionTick ?: CoverAssetCache.versionTick
    val thumb = if (hasCoverPath) {
        remember(book.id, book.coverPath, tick) {
            CoverAssetCache.getThumb(book.id)
        }
    } else {
        null
    }
    if (hasCoverPath) {
        LaunchedEffect(book.id, book.coverPath) {
            CoverAssetCache.ensureLoaded(book)
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(width, height)
            .clip(shape)
            .background(if (palette.isLight) Color(0xFFE8E6E1) else Color(0xFF232528)),
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb,
                contentDescription = book.title,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            com.squartor.reader.ui.screens.TypographicCoverPlaceholder(
                book = book,
                palette = palette,
                isCompact = width < 72.dp || height < 96.dp,
            )
        }
    }
}

/**
 * 共享帧驱动时钟：用于底部 Gemini 边角动态氛围光；若根节点已注入 LocalAmbientFlowSeconds，则直接复用同一相位，
 * 自动在非激活/省电/检查模式/测试时钟下暂停。
 */
internal fun LayoutCoordinates.unclippedBoundsInRoot(): Rect {
    val w = size.width.toFloat()
    val h = size.height.toFloat()
    if (w <= 0f || h <= 0f) return Rect.Zero
    val topLeft = localToRoot(Offset.Zero)
    val bottomRight = localToRoot(Offset(w, h))
    return Rect(
        left = minOf(topLeft.x, bottomRight.x),
        top = minOf(topLeft.y, bottomRight.y),
        right = maxOf(topLeft.x, bottomRight.x),
        bottom = maxOf(topLeft.y, bottomRight.y),
    )
}

@Composable
internal fun rememberAmbientFlowSeconds(
    isActive: Boolean = true,
    isActiveState: State<Boolean>? = null,
    minFrameIntervalNanos: Long = 0L,
    ignoreShared: Boolean = false,
): FloatState {
    val shared = if (ignoreShared) null else LocalAmbientFlowSeconds.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isInspectionMode = LocalInspectionMode.current
    val view = LocalView.current
    val isRobolectric = remember { isRobolectricRuntime() }
    val localState = remember { mutableFloatStateOf(0f) }
    val latestIsActiveParam = rememberUpdatedState(isActive)
    val resolvedIsActiveState = remember(isActiveState) {
        isActiveState ?: latestIsActiveParam
    }
    val strideState = remember {
        object {
            var stride = 1
            var refreshHz = 0f
        }
    }
    LaunchedEffect(lifecycleOwner, resolvedIsActiveState, shared, isInspectionMode, minFrameIntervalNanos) {
        val isTestClock = coroutineContext[MonotonicFrameClock]?.let { clock ->
            clock::class.java.name.contains("Test", ignoreCase = true)
        } == true
        if (isTestClock) return@LaunchedEffect
        snapshotFlow {
            resolvedIsActiveState.value && shared == null && !isInspectionMode && !isRobolectric
        }.collectLatest { shouldDrive ->
            if (!shouldDrive) return@collectLatest
            val cycleSec = 8000.0
            val refreshHz = (view.display?.refreshRate ?: 60f).coerceIn(30f, 240f)
            if (abs(refreshHz - strideState.refreshHz) > 2f) {
                strideState.refreshHz = refreshHz
                strideState.stride = 1
            }
            val displayPeriodNanos = (1_000_000_000.0 / refreshHz).toLong()
            val overrunThresholdNanos = (displayPeriodNanos * 1.40).toLong()
            val throttleSleepMs = computeAmbientFlowThrottleSleepMs(
                minFrameIntervalNanos = minFrameIntervalNanos,
                displayPeriodNanos = displayPeriodNanos,
            )
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var lastNanos = 0L
                var lastPublishNanos = 0L
                var lastPublishBucket = Long.MIN_VALUE
                var frameIndex = 0
                var sampleCount = 0
                var overrunCount = 0
                var activeElapsedSec = 0.0
                var accSeconds = localState.floatValue.toDouble()
                while (coroutineIsActive) {
                    var publishedThisTick = false
                    withFrameNanos { frameNanos ->
                        if (lastNanos != 0L) {
                            val stepNanos = frameNanos - lastNanos
                            val rawDtSec = (stepNanos.coerceIn(0L, 100_000_000L)) / 1_000_000_000.0
                            activeElapsedSec += rawDtSec
                            val rampT = (activeElapsedSec / 0.22).coerceIn(0.0, 1.0)
                            val velocityScale = 0.25 + 0.75 * (rampT * rampT * (3.0 - 2.0 * rampT))
                            accSeconds = (accSeconds + rawDtSec * velocityScale) % cycleSec
                            if (minFrameIntervalNanos > 0L) {
                                val curBucket = frameNanos / minFrameIntervalNanos
                                if (curBucket != lastPublishBucket &&
                                    frameNanos - lastPublishNanos >= (minFrameIntervalNanos / 2L)
                                ) {
                                    localState.floatValue = accSeconds.toFloat()
                                    lastPublishNanos = frameNanos
                                    lastPublishBucket = curBucket
                                    publishedThisTick = true
                                }
                            } else {
                                if (strideState.stride == 1 && sampleCount < 10) {
                                    sampleCount++
                                    if (stepNanos > overrunThresholdNanos) {
                                        overrunCount++
                                    }
                                    if (sampleCount >= 10 && overrunCount >= 4) {
                                        strideState.stride = 2
                                    }
                                }
                                frameIndex++
                                val activeStride = strideState.stride
                                if (activeStride <= 1 || (frameIndex % activeStride) == 0) {
                                    localState.floatValue = accSeconds.toFloat()
                                    lastPublishNanos = frameNanos
                                }
                            }
                        } else {
                            lastPublishNanos = frameNanos
                        }
                        lastNanos = frameNanos
                    }
                    // Avoid 120-144Hz Choreographer wakeups on frames that would be discarded by
                    // `minFrameIntervalNanos`: sleep until ~1 VSync period before the next due publish.
                    if (publishedThisTick && throttleSleepMs >= 2L) {
                        delay(throttleSleepMs)
                    }
                }
            }
        }
    }
    return shared ?: localState
}

internal fun computeAmbientFlowThrottleSleepMs(
    minFrameIntervalNanos: Long,
    displayPeriodNanos: Long,
): Long {
    if (minFrameIntervalNanos <= 0L) return 0L
    val safeDisplayPeriod = displayPeriodNanos.coerceAtLeast(1_000_000L)
    return ((minFrameIntervalNanos - safeDisplayPeriod).coerceAtLeast(0L)) / 1_000_000L
}

private const val GEMINI_GAUSSIAN_MASK_PX = 160

private val GEMINI_GAUSSIAN_MASK_BITMAP: ImageBitmap by lazy {
    val bmp = Bitmap.createBitmap(
        GEMINI_GAUSSIAN_MASK_PX,
        GEMINI_GAUSSIAN_MASK_PX,
        Bitmap.Config.ARGB_8888,
    )
    val canvas = AndroidCanvas(bmp)
    val center = GEMINI_GAUSSIAN_MASK_PX * 0.5f
    val colors = intArrayOf(
        android.graphics.Color.argb(255, 255, 255, 255),
        android.graphics.Color.argb((255f * 0.90f).roundToInt(), 255, 255, 255),
        android.graphics.Color.argb((255f * 0.72f).roundToInt(), 255, 255, 255),
        android.graphics.Color.argb((255f * 0.46f).roundToInt(), 255, 255, 255),
        android.graphics.Color.argb((255f * 0.22f).roundToInt(), 255, 255, 255),
        android.graphics.Color.argb((255f * 0.075f).roundToInt(), 255, 255, 255),
        android.graphics.Color.argb((255f * 0.015f).roundToInt(), 255, 255, 255),
        android.graphics.Color.TRANSPARENT,
    )
    val positions = floatArrayOf(0.00f, 0.15f, 0.30f, 0.48f, 0.66f, 0.82f, 0.94f, 1.00f)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = AndroidRadialGradient(
            center,
            center,
            center,
            colors,
            positions,
            AndroidShader.TileMode.CLAMP,
        )
    }
    canvas.drawCircle(center, center, center, paint)
    bmp.asImageBitmap()
}

private fun deriveGeminiCornerTone(
    source: Color,
    isLight: Boolean,
    isEdgeBridge: Boolean,
    hsvScratch: FloatArray = FloatArray(3),
): Color {
    android.graphics.Color.RGBToHSV(
        (source.red * 255f).roundToInt().coerceIn(0, 255),
        (source.green * 255f).roundToInt().coerceIn(0, 255),
        (source.blue * 255f).roundToInt().coerceIn(0, 255),
        hsvScratch,
    )
    val origSat = hsvScratch[1]
    val isChromatic = origSat >= 0.08f
    if (isLight) {
        // Light mode: calm airy pastel tint so bottom corners stay soft and luminous on white canvas
        val baseSat = if (isChromatic) (origSat * 0.85f).coerceIn(0.28f, 0.48f) else 0.14f
        hsvScratch[1] = if (isEdgeBridge) (baseSat * 0.82f).coerceAtLeast(0.10f) else baseSat
        hsvScratch[2] = 1.00f
    } else {
        // Dark mode: rich deep midnight tone matching Gemini dark corner glow visibility on OLED/black
        // (compensated for calmed seed saturation <= 0.48 so corners read deep chromatic, not black/grey)
        val baseSat = if (isChromatic) {
            maxOf(origSat * 1.28f, 0.56f).coerceIn(0.56f, 0.78f)
        } else {
            0.20f
        }
        val baseVal = if (isChromatic) 0.62f else 0.42f
        hsvScratch[1] = baseSat
        hsvScratch[2] = if (isEdgeBridge) (baseVal * 0.84f).coerceAtLeast(0.32f) else baseVal
    }
    return Color(android.graphics.Color.HSVToColor(hsvScratch))
}

/**
 * 预构建 Gemini 风格底边/边角单主色动态氛围光画笔缓存：
 * - 浅色模式自动生成明亮通透的天空浅色调（如天蓝色）；
 * - 深色模式自动生成饱满沉稳的深邃明度（如深蓝色）；
 * 避免渲染循环内逐帧分配。
 */
internal class GeminiCornerGlowBrushCache(
    val isLight: Boolean,
    primaryColor: Color,
) {
    private val cornerColor = deriveGeminiCornerTone(primaryColor, isLight = isLight, isEdgeBridge = false)
    private val bottomBridgeColor = deriveGeminiCornerTone(primaryColor, isLight = isLight, isEdgeBridge = true)

    internal val cornerColorFilter: ColorFilter = ColorFilter.tint(cornerColor, BlendMode.SrcIn)
    internal val bottomBridgeColorFilter: ColorFilter = ColorFilter.tint(bottomBridgeColor, BlendMode.SrcIn)

    val cornerLeftBrush: Brush by lazy {
        createGaussianCornerBrush(
            color = cornerColor,
            peakAlpha = if (isLight) 0.36f else 0.52f,
        )
    }
    val cornerRightBrush: Brush by lazy {
        createGaussianCornerBrush(
            color = cornerColor,
            peakAlpha = if (isLight) 0.31f else 0.44f,
        )
    }
    val bottomTideBrush: Brush by lazy {
        createGaussianCornerBrush(
            color = bottomBridgeColor,
            peakAlpha = if (isLight) 0.19f else 0.30f,
        )
    }

    private fun createGaussianCornerBrush(color: Color, peakAlpha: Float): Brush {
        return Brush.radialGradient(
            0.00f to color.copy(alpha = peakAlpha),
            0.15f to color.copy(alpha = peakAlpha * 0.90f),
            0.30f to color.copy(alpha = peakAlpha * 0.72f),
            0.48f to color.copy(alpha = peakAlpha * 0.46f),
            0.66f to color.copy(alpha = peakAlpha * 0.22f),
            0.82f to color.copy(alpha = peakAlpha * 0.075f),
            0.94f to color.copy(alpha = peakAlpha * 0.015f),
            1.00f to Color.Transparent,
            center = Offset.Zero,
            radius = 1f,
        )
    }
}

/**
 * 共享纯底角 Gemini 氛围光画布（常驻于 HorizontalPager 底层及子页 Backdrop）。
 */
/**
 * Renders foreground [content] cleanly over [ambientBackground] on screen while feeding only
 * [paletteBackgroundColor] + [content] (excluding the bottom ambient corner glow) into [backdrop].
 * Keeps floating Liquid Glass surfaces (Dock, Chrome) pure neutral glass without bottom corner glow
 * staining their interior, while continuously refracting scrolling cards and covers.
 */
@Composable
internal fun IsolatedAmbientGlassContainer(
    backdrop: GlassBackdrop?,
    paletteBackgroundColor: Color,
    isolateBottomGlow: Boolean = true,
    renderAmbientBackground: Boolean = true,
    transparentBottomOnPagerTransition: Boolean = true,
    skipCornerGlowAndIsolation: Boolean = LocalRootHandlesBottomAmbient.current,
    skipTopBackgroundFill: Boolean = false,
    fillFullHeightBackdropAlpha: () -> Float = { 0f },
    recordBackdropProvider: () -> Boolean = { true },
    freezeDirectBackdropOffscreenProvider: () -> Boolean = { false },
    freezeDirectBackdropPatchSigProvider: () -> Long = { 0L },
    onDrawFrozenDirectBackdropOverlay: (androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit)? = null,
    onFrozenDirectBackdropRecorded: (() -> Unit)? = null,
    ambientBackground: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val pagerTransitioningState = LocalPagerTransitioningState.current
    val staticPagerTransitioning = LocalPagerTransitioning.current
    val dockHiddenState = LocalDockOffscreenHiddenState.current
    val isDockHidden = dockHiddenState?.value == true
    val captureToLayer = backdrop != null && isolateBottomGlow && !skipCornerGlowAndIsolation
    val contentLayer = if (captureToLayer) rememberGraphicsLayer() else null
    val sharedDirectBackdropLayer = remember(backdrop, isolateBottomGlow) {
        if (backdrop != null && !isolateBottomGlow) com.squartor.reader.extractVitroBackdropLayer(backdrop) else null
    }
    val heroDirectFreezeState = remember(sharedDirectBackdropLayer) {
        object {
            var recorded = false
            var size = IntSize.Zero
            var patchSig = Long.MIN_VALUE
            fun release() {
                if (recorded) {
                    recorded = false
                    size = IntSize.Zero
                    patchSig = Long.MIN_VALUE
                    sharedDirectBackdropLayer?.compositingStrategy = LayerCompositingStrategy.Auto
                }
            }
        }
    }
    DisposableEffect(sharedDirectBackdropLayer) {
        onDispose { heroDirectFreezeState.release() }
    }
    val topFadeHeightCache = remember { floatArrayOf(-1f) }
    val topFadeBrushCache = remember(paletteBackgroundColor) { arrayOfNulls<Brush>(1) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (backdrop != null && !isolateBottomGlow) {
                    val captureMod = if (sharedDirectBackdropLayer != null) {
                        Modifier
                            .onGloballyPositioned { coords ->
                                writeAttachedVitroBackdropCoordinates(backdrop, coords)
                            }
                            .drawWithContent {
                                if (freezeDirectBackdropOffscreenProvider()) {
                                    // 0%-blur Liquid Glass Hero freeze: rasterize ONE Offscreen snapshot of
                                    // `sharedDirectBackdropLayer` + Hero cover patch overlay so elevated
                                    // Bottom Docks NEVER refract an empty black hole on Open Frame 0 or
                                    // flash `+15 RGB` on Close unmount; immediately release to Auto at rest!
                                    val w = size.width.toInt().coerceAtLeast(1)
                                    val h = size.height.toInt().coerceAtLeast(1)
                                    val sz = IntSize(w, h)
                                    val curPatchSig = freezeDirectBackdropPatchSigProvider()
                                    if (!heroDirectFreezeState.recorded ||
                                        heroDirectFreezeState.size != sz ||
                                        heroDirectFreezeState.patchSig != curPatchSig
                                    ) {
                                        sharedDirectBackdropLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                        sharedDirectBackdropLayer.record(size = sz) {
                                            this@drawWithContent.drawContent()
                                            onDrawFrozenDirectBackdropOverlay?.invoke(this)
                                        }
                                        heroDirectFreezeState.recorded = true
                                        heroDirectFreezeState.size = sz
                                        heroDirectFreezeState.patchSig = curPatchSig
                                        onFrozenDirectBackdropRecorded?.invoke()
                                    }
                                    this@drawWithContent.drawContent()
                                } else {
                                    heroDirectFreezeState.release()
                                    if (recordBackdropProvider()) {
                                        val w = size.width.toInt().coerceAtLeast(1)
                                        val h = size.height.toInt().coerceAtLeast(1)
                                        sharedDirectBackdropLayer.record(
                                            size = IntSize(w, h),
                                        ) {
                                            this@drawWithContent.drawContent()
                                        }
                                        drawLayer(sharedDirectBackdropLayer)
                                    } else {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                            }
                    } else {
                        Modifier.glassBackdrop(backdrop)
                    }
                    captureMod
                        .layout { measurable, constraints ->
                            val p = measurable.measure(constraints)
                            layout(p.width, p.height) { p.place(0, 0) }
                        }
                        .drawBehind {
                            if (!renderAmbientBackground) {
                                drawRect(color = paletteBackgroundColor)
                            }
                        }
                } else {
                    Modifier
                },
            ),
    ) {
        // 0. When NOT isolating into `backdrop` (`backdrop == null` or `!isolateBottomGlow`), draw ambient
        //    directly beneath `content()` so visual output matches identically with zero extra GraphicsLayer.
        if (renderAmbientBackground && !captureToLayer && !skipCornerGlowAndIsolation) {
            ambientBackground()
        }
        // 1. PERMANENT UNCONDITIONAL SLOT for `content()` — NEVER moves or unmounts across `backdrop` or
        //    `dockHidden` toggles (prevents full Shelf/Pager subtree rebuilds & bitmap re-uploads).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (backdrop != null && isolateBottomGlow && skipCornerGlowAndIsolation) {
                        Modifier
                            .glassBackdrop(backdrop)
                            .layout { measurable, constraints ->
                                val p = measurable.measure(constraints)
                                layout(p.width, p.height) { p.place(0, 0) }
                            }
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (skipCornerGlowAndIsolation && renderAmbientBackground) {
                        Modifier.drawBehind {
                            val h = size.height
                            if (h > 1f && size.width > 1f) {
                                if (!skipTopBackgroundFill) {
                                    val fadeEndY = (h * 0.56f).coerceAtLeast(1f)
                                    val brush = if (topFadeBrushCache[0] != null && kotlin.math.abs(fadeEndY - topFadeHeightCache[0]) <= 0.5f) {
                                        topFadeBrushCache[0]!!
                                    } else {
                                        Brush.verticalGradient(
                                            0.00f to paletteBackgroundColor,
                                            0.84f to paletteBackgroundColor,
                                            1.00f to paletteBackgroundColor.copy(alpha = 0f),
                                            startY = 0f,
                                            endY = fadeEndY,
                                        ).also {
                                            topFadeHeightCache[0] = fadeEndY
                                            topFadeBrushCache[0] = it
                                        }
                                    }
                                    drawRect(
                                        brush = brush,
                                        size = Size(size.width, fadeEndY),
                                    )
                                }
                                val fullAlpha = fillFullHeightBackdropAlpha().coerceIn(0f, 1f)
                                if (fullAlpha > 0.004f) {
                                    drawRect(
                                        color = paletteBackgroundColor.copy(alpha = fullAlpha),
                                        size = size,
                                    )
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                )
                .drawWithContent {
                    if (captureToLayer && contentLayer != null) {
                        contentLayer.record {
                            this@drawWithContent.drawContent()
                        }
                    } else {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            content()
        }
        // 2. Capture clean [neutral background + foreground content] into Vitro `backdrop`.
        if (captureToLayer && contentLayer != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassBackdrop(backdrop)
                    .drawBehind {
                        val transitioningNow = transparentBottomOnPagerTransition &&
                            (pagerTransitioningState?.value ?: staticPagerTransitioning)
                        val bgHeight = if (transitioningNow) size.height * 0.56f else size.height
                        drawRect(
                            color = paletteBackgroundColor,
                            size = Size(size.width, bgHeight),
                        )
                        drawLayer(contentLayer)
                    },
            )
        }
        // 3. Lower ambient glow + foreground re-composite (skipped at draw-time during pager
        //    transitions without removing/re-adding slots, avoiding recomposition spikes).
        if (captureToLayer && contentLayer != null && renderAmbientBackground && !isDockHidden) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val transitioningNow = transparentBottomOnPagerTransition &&
                            (pagerTransitioningState?.value ?: staticPagerTransitioning)
                        if (!transitioningNow) {
                            clipRect(top = size.height * 0.57f) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    },
            ) {
                ambientBackground()
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val transitioningNow = transparentBottomOnPagerTransition &&
                            (pagerTransitioningState?.value ?: staticPagerTransitioning)
                        if (!transitioningNow) {
                            clipRect(top = size.height * 0.57f) {
                                drawLayer(contentLayer)
                            }
                        }
                    },
            )
        }
    }
}

/**
 * Gemini 风格底角上漫动态氛围光：单主色调光源分别锚定左下角、右下角与底边线下沿，
 * 沿左右两侧边角柔顺上漫形成 U 形弧碗光晕，同时保持屏幕中部通透，严格止步于 topLimitFraction 之上。
 */
internal fun DrawScope.drawGeminiCornerAmbientGlow(
    brushCache: GeminiCornerGlowBrushCache,
    flowSeconds: Float,
    topLimitFraction: Float,
    alphaMultiplier: Float = 1f,
) {
    drawGeminiCornerAmbientGlowTextures(
        isLight = brushCache.isLight,
        cornerColorFilter = brushCache.cornerColorFilter,
        bottomBridgeColorFilter = brushCache.bottomBridgeColorFilter,
        flowSeconds = flowSeconds,
        topLimitFraction = topLimitFraction,
        alphaMultiplier = alphaMultiplier,
    )
}

internal fun DrawScope.drawGeminiCornerAmbientGlowTextures(
    isLight: Boolean,
    cornerColorFilter: ColorFilter,
    bottomBridgeColorFilter: ColorFilter,
    flowSeconds: Float,
    topLimitFraction: Float,
    alphaMultiplier: Float = 1f,
) {
    val w = size.width
    val h = size.height
    if (w <= 1f || h <= 1f) return
    val clampedAlpha = alphaMultiplier.coerceIn(0f, 1f)
    if (clampedAlpha <= 0.002f) return

    val maskBitmap = GEMINI_GAUSSIAN_MASK_BITMAP
    val invMaskSize = 1f / GEMINI_GAUSSIAN_MASK_PX.toFloat()

    val leftPeakAlpha = (if (isLight) 0.20f else 0.28f) * clampedAlpha
    val rightPeakAlpha = (if (isLight) 0.17f else 0.24f) * clampedAlpha
    val bridgePeakAlpha = (if (isLight) 0.11f else 0.16f) * clampedAlpha

    val safeTopY = h * topLimitFraction.coerceIn(0.50f, 0.74f)
    val p1 = flowSeconds * 0.42f
    val p2 = flowSeconds * 0.33f
    val p3 = flowSeconds * 0.27f

    val breathe1 = 0.95f + 0.05f * sin(p1 * 1.15f)
    val breathe2 = 0.95f + 0.05f * cos(p2 * 1.07f)
    val breathe3 = 0.94f + 0.06f * sin(p3 * 1.23f)

    // Plume 1: Bottom-left corner rising smoothly up the left edge & flanking Dock left
    val cy1 = h * (1.015f + 0.012f * cos(p1 * 0.83f))
    val reach1 = (cy1 - safeTopY).coerceAtLeast(h * 0.16f)
    val ry1 = (reach1 * (0.94f + 0.06f * ((sin(p1 * 1.13f) + 1f) * 0.5f))).coerceAtLeast(1f)
    val rx1 = (w * (0.74f + 0.07f * sin(p1 * 0.65f)) * breathe1).coerceAtLeast(1f)
    val cx1 = w * (0.04f + 0.14f * ((sin(p1) + 1f) * 0.5f))
    withTransform({
        translate(left = cx1 - rx1, top = cy1 - ry1)
        scale(scaleX = rx1 * 2f * invMaskSize, scaleY = ry1 * 2f * invMaskSize, pivot = Offset.Zero)
    }) {
        drawImage(
            image = maskBitmap,
            alpha = (leftPeakAlpha * (0.90f + 0.10f * sin(p1 * 0.95f))).coerceIn(0f, 1f),
            colorFilter = cornerColorFilter,
            filterQuality = FilterQuality.Low,
        )
    }

    // Plume 2: Bottom-right corner rising counter-phase up the right edge & flanking Dock right
    val cy2 = h * (1.015f + 0.012f * sin(p2 * 0.91f))
    val reach2 = (cy2 - safeTopY).coerceAtLeast(h * 0.16f)
    val ry2 = (reach2 * (0.92f + 0.07f * ((cos(p2 * 1.07f) + 1f) * 0.5f))).coerceAtLeast(1f)
    val rx2 = (w * (0.72f + 0.07f * cos(p2 * 0.61f)) * breathe2).coerceAtLeast(1f)
    val cx2 = w * (0.96f - 0.14f * ((cos(p2) + 1f) * 0.5f))
    withTransform({
        translate(left = cx2 - rx2, top = cy2 - ry2)
        scale(scaleX = rx2 * 2f * invMaskSize, scaleY = ry2 * 2f * invMaskSize, pivot = Offset.Zero)
    }) {
        drawImage(
            image = maskBitmap,
            alpha = (rightPeakAlpha * (0.88f + 0.12f * cos(p2 * 0.88f))).coerceIn(0f, 1f),
            colorFilter = cornerColorFilter,
            filterQuality = FilterQuality.Low,
        )
    }

    // Plume 3: Bottom-horizon flowing tide bridging both corners and softly cradling around Dock
    val cy3 = h * (1.045f + 0.010f * cos(p3 * 0.79f))
    val reach3 = (cy3 - safeTopY).coerceAtLeast(h * 0.16f)
    val ry3 = (reach3 * (0.70f + 0.08f * ((cos(p3 * 1.19f) + 1f) * 0.5f))).coerceAtLeast(1f)
    val rx3 = (w * (0.90f + 0.06f * sin(p3 * 0.71f)) * breathe3).coerceAtLeast(1f)
    val cx3 = w * (0.50f + 0.24f * sin(p3 + 1.25f))
    withTransform({
        translate(left = cx3 - rx3, top = cy3 - ry3)
        scale(scaleX = rx3 * 2f * invMaskSize, scaleY = ry3 * 2f * invMaskSize, pivot = Offset.Zero)
    }) {
        drawImage(
            image = maskBitmap,
            alpha = (bridgePeakAlpha * (0.88f + 0.12f * sin(p3 * 1.05f))).coerceIn(0f, 1f),
            colorFilter = bottomBridgeColorFilter,
            filterQuality = FilterQuality.Low,
        )
    }
}
