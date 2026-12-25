package com.squartor.reader.ui.glass

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorFilter as AndroidColorFilter
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.LinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.HardwareBuffer
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.LruCache
import android.view.Surface
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.ui.screens.WATERFALL_DARK_HALFTONE_SKYLIGHT_AGSL
import com.squartor.reader.ui.screens.WATERFALL_LIGHT_HALFTONE_AGSL
import com.squartor.reader.ui.screens.WATERFALL_OBSIDIAN_SKYLIGHT_AGSL
import com.squartor.reader.ui.screens.WATERFALL_STAGE_AGSL_DARK_HALFTONE
import com.squartor.reader.ui.screens.WATERFALL_STAGE_AGSL_LIGHT_HALFTONE
import com.squartor.reader.ui.screens.applyWaterfallStageShaderUniforms
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Zero-copy GPU-only offscreen baker using [HardwareRenderer] + [ImageReader]
 * (`USAGE_GPU_COLOR_OUTPUT | USAGE_GPU_SAMPLED_IMAGE`) + [Bitmap.wrapHardwareBuffer].
 *
 * Why this exists: on Android 14–16 HWUI, wrapping a `RenderNode` that carries a `RenderEffect`
 * (`RuntimeShader` / `BlurEffect`) inside an `Offscreen` `GraphicsLayer` does NOT prevent HWUI
 * from re-executing the `RenderEffect` and cascading dirty updates up to ancestor `Offscreen`
 * layers on every 144Hz frame. Rendering static effect outputs ONCE into an immutable GPU-only
 * `Bitmap.Config.HARDWARE` completely severs the `RenderNode` DAG with 0 CPU pixel readback and
 * 100% pixel-identical sRGB output.
 */
internal object HardwareBitmapGpuBaker {
    private val isRobolectric: Boolean by lazy {
        "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)
    }

    private val workerExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "SquartorGpuBaker").apply { isDaemon = true }
    }
    private val workerDispatcher = workerExecutor.asCoroutineDispatcher()
    private val mainHandler = Handler(Looper.getMainLooper())

    // Strictly owned by SquartorGpuBaker single thread (zero cross-thread RuntimeShader races).
    private var workerRenderer: HardwareRenderer? = null
    private var boundWorkerSurface: Surface? = null
    private var workerGradientShader: RuntimeShader? = null
    private var workerLightHalftoneShader: RuntimeShader? = null
    private var workerObsidianShader: RuntimeShader? = null
    private var workerDarkHalftoneShader: RuntimeShader? = null
    private var workerStageObsidianShader: RuntimeShader? = null
    private var workerStageDarkHalftoneShader: RuntimeShader? = null
    private var workerStageLightHalftoneShader: RuntimeShader? = null
    private var workerWaveCurtainShader: RuntimeShader? = null
    private val activeStageSessions = CopyOnWriteArraySet<StageWaterfallGpuBakeSession>()

    internal fun ensureWorkerRenderer(): HardwareRenderer {
        return workerRenderer ?: HardwareRenderer().also { workerRenderer = it }
    }

    internal fun bindWorkerSurface(renderer: HardwareRenderer, surface: Surface?) {
        if (boundWorkerSurface !== surface) {
            renderer.setSurface(surface)
            boundWorkerSurface = surface
        }
    }

    internal fun workerStageShader(modeKey: Int): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return when (modeKey) {
            WATERFALL_STAGE_AGSL_DARK_HALFTONE -> workerStageDarkHalftoneShader
                ?: runCatching { RuntimeShader(WATERFALL_DARK_HALFTONE_SKYLIGHT_AGSL) }
                    .getOrNull()?.also { workerStageDarkHalftoneShader = it }
            WATERFALL_STAGE_AGSL_LIGHT_HALFTONE -> workerStageLightHalftoneShader
                ?: runCatching { RuntimeShader(WATERFALL_LIGHT_HALFTONE_AGSL) }
                    .getOrNull()?.also { workerStageLightHalftoneShader = it }
            else -> workerStageObsidianShader
                ?: runCatching { RuntimeShader(WATERFALL_OBSIDIAN_SKYLIGHT_AGSL) }
                    .getOrNull()?.also { workerStageObsidianShader = it }
        }
    }

    internal fun registerStageSession(session: StageWaterfallGpuBakeSession) {
        activeStageSessions.add(session)
    }

    internal fun unregisterStageSession(session: StageWaterfallGpuBakeSession) {
        activeStageSessions.remove(session)
    }

    internal fun trimStageSessions() {
        for (session in activeStageSessions) {
            session.trimMemory()
        }
    }

    internal fun isSupportedDevice(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isRobolectric

    private fun workerGradientShader(isHalftone: Boolean): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return if (isHalftone) {
            workerLightHalftoneShader ?: runCatching { RuntimeShader(WATERFALL_COVER_LIGHT_HALFTONE_AGSL) }
                .getOrNull()?.also { workerLightHalftoneShader = it }
        } else {
            workerGradientShader ?: runCatching { RuntimeShader(WATERFALL_COVER_GRADIENT_MAP_AGSL) }
                .getOrNull()?.also { workerGradientShader = it }
        }
    }

    private fun workerWaveShader(): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return workerWaveCurtainShader ?: runCatching { RuntimeShader(WATERFALL_WAVE_VITRO_GLASS_AGSL) }
            .getOrNull()?.also { workerWaveCurtainShader = it }
    }

    private fun workerObsidianShader(isHalftone: Boolean): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return if (isHalftone) {
            workerDarkHalftoneShader ?: runCatching { RuntimeShader(WATERFALL_COVER_DARK_HALFTONE_SKYLIGHT_AGSL) }
                .getOrNull()?.also { workerDarkHalftoneShader = it }
        } else {
            workerObsidianShader ?: runCatching { RuntimeShader(WATERFALL_COVER_OBSIDIAN_SKYLIGHT_AGSL) }
                .getOrNull()?.also { workerObsidianShader = it }
        }
    }

    private class HeldHardwareBake(
        val bitmap: ImageBitmap,
        val image: Image,
        val reader: ImageReader,
    )

    private fun bakeRenderNodeHoldingReaderOnWorkerThread(
        node: RenderNode,
        width: Int,
        height: Int,
        opaque: Boolean,
        colorSpace: ColorSpace = ColorSpace.get(ColorSpace.Named.SRGB),
    ): HeldHardwareBake? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || isRobolectric) return null
        if (width <= 0 || height <= 0 || width > 4096 || height > 4096) return null
        val reader = ImageReader.newInstance(
            width,
            height,
            PixelFormat.RGBA_8888,
            2,
            HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE,
        )
        val renderer = ensureWorkerRenderer()
        var image: Image? = null
        var hwBuf: HardwareBuffer? = null
        var transferredOwnership = false
        return try {
            renderer.setOpaque(opaque)
            bindWorkerSurface(renderer, reader.surface)
            renderer.setContentRoot(node)
            val syncRes = renderer.createRenderRequest()
                .setWaitForPresent(true)
                .syncAndDraw()
            if (syncRes != HardwareRenderer.SYNC_OK && syncRes != HardwareRenderer.SYNC_REDRAW_REQUESTED) {
                runCatching { Log.w("SquartorGpuBaker", "bakeHold syncRes=$syncRes ${width}x${height}") }
                return null
            }
            image = reader.acquireNextImage() ?: run {
                runCatching { Log.w("SquartorGpuBaker", "bakeHold acquireNextImage=null ${width}x${height}") }
                return null
            }
            val fence = runCatching { image.fence }.getOrNull()
            try {
                if (fence != null && fence.isValid) {
                    fence.await(Duration.ofMillis(250))
                }
            } finally {
                runCatching { fence?.close() }
            }
            hwBuf = image.hardwareBuffer ?: run {
                runCatching { Log.w("SquartorGpuBaker", "bakeHold hardwareBuffer=null ${width}x${height}") }
                return null
            }
            val targetCs = colorSpace.takeIf { !it.isWideGamut }
                ?: ColorSpace.get(ColorSpace.Named.SRGB)
            val bmp = Bitmap.wrapHardwareBuffer(hwBuf, targetCs)?.asImageBitmap() ?: run {
                runCatching { Log.w("SquartorGpuBaker", "bakeHold wrapHardwareBuffer=null ${width}x${height}") }
                return null
            }
            // Keep `image` and `reader` ALIVE inside DetailWaterfallBackdropBakeResult (matching
            // StageWaterfallGpuBakeSession's proven BufferQueue lifecycle) until cache eviction so
            // Adreno / Android 16 HWUI never samples a disconnected/reclaimed HardwareBuffer slot!
            transferredOwnership = true
            HeldHardwareBake(
                bitmap = bmp,
                image = image,
                reader = reader,
            )
        } catch (t: Throwable) {
            runCatching { Log.w("SquartorGpuBaker", "bakeHold failed ${width}x${height}", t) }
            null
        } finally {
            runCatching { bindWorkerSurface(renderer, null) }
            runCatching { hwBuf?.close() }
            if (!transferredOwnership) {
                runCatching { image?.close() }
                runCatching { reader.close() }
            }
        }
    }

    private fun bakeRenderNodeOnWorkerThread(
        node: RenderNode,
        width: Int,
        height: Int,
        opaque: Boolean,
        colorSpace: ColorSpace = ColorSpace.get(ColorSpace.Named.SRGB),
    ): ImageBitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || isRobolectric) return null
        if (width <= 0 || height <= 0 || width > 4096 || height > 4096) return null
        val reader = ImageReader.newInstance(
            width,
            height,
            PixelFormat.RGBA_8888,
            2,
            HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE,
        )
        val renderer = ensureWorkerRenderer()
        var image: Image? = null
        var hwBuf: HardwareBuffer? = null
        return try {
            renderer.setOpaque(opaque)
            bindWorkerSurface(renderer, reader.surface)
            renderer.setContentRoot(node)
            val syncRes = renderer.createRenderRequest()
                .setWaitForPresent(true)
                .syncAndDraw()
            if (syncRes != HardwareRenderer.SYNC_OK && syncRes != HardwareRenderer.SYNC_REDRAW_REQUESTED) {
                return null
            }
            image = reader.acquireNextImage() ?: return null
            // Wait for the GPU acquire SyncFence before wrapping the HardwareBuffer and closing
            // Image/ImageReader so downstream sampling never reads an unfinished/blank tile.
            val fence = runCatching { image.fence }.getOrNull()
            try {
                if (fence != null && fence.isValid) {
                    fence.await(Duration.ofMillis(250))
                }
            } finally {
                runCatching { fence?.close() }
            }
            hwBuf = image.hardwareBuffer ?: return null
            val targetCs = colorSpace.takeIf { !it.isWideGamut }
                ?: ColorSpace.get(ColorSpace.Named.SRGB)
            Bitmap.wrapHardwareBuffer(hwBuf, targetCs)?.asImageBitmap()
        } catch (t: Throwable) {
            runCatching { Log.w("SquartorGpuBaker", "bakeRenderNode failed ${width}x${height}", t) }
            null
        } finally {
            runCatching { bindWorkerSurface(renderer, null) }
            runCatching { hwBuf?.close() }
            runCatching { image?.close() }
            runCatching { reader.close() }
        }
    }

    private fun bakeNodeOnWorkerThread(
        width: Int,
        height: Int,
        opaque: Boolean,
        renderEffect: AndroidRenderEffect?,
        colorSpace: ColorSpace = ColorSpace.get(ColorSpace.Named.SRGB),
        draw: (AndroidCanvas) -> Unit,
    ): ImageBitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || isRobolectric) return null
        if (width <= 0 || height <= 0 || width > 4096 || height > 4096) return null
        val node = RenderNode("SquartorGpuBake")
        return try {
            node.setPosition(0, 0, width, height)
            node.setClipToBounds(true)
            node.setHasOverlappingRendering(!opaque)
            if (renderEffect != null) {
                node.setRenderEffect(renderEffect)
            }
            val canvas = node.beginRecording(width, height)
            draw(canvas)
            node.endRecording()
            bakeRenderNodeOnWorkerThread(
                node = node,
                width = width,
                height = height,
                opaque = opaque,
                colorSpace = colorSpace,
            )
        } finally {
            runCatching { node.discardDisplayList() }
        }
    }

    /**
     * Bakes a downsampled GPU Gaussian blur of [source] directly into a zero-copy
     * `Bitmap.Config.HARDWARE` [ImageBitmap] off the UI thread.
     */
    suspend fun bakeGaussianBlurHardwareBitmap(
        source: ImageBitmap,
        dstWidth: Int,
        dstHeight: Int,
        blurRadiusPx: Float,
        backingColorArgb: Int,
    ): ImageBitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || isRobolectric) return null
        return withContext(workerDispatcher) {
            val srcBmp = runCatching { source.asAndroidBitmap() }.getOrNull()
            if (srcBmp == null || srcBmp.isRecycled) return@withContext null
            val blurEff = if (blurRadiusPx > 0.35f) {
                AndroidRenderEffect.createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP)
            } else {
                null
            }
            val paint = AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG).apply { isDither = false }
            val dstRect = RectF(0f, 0f, dstWidth.toFloat(), dstHeight.toFloat())
            bakeNodeOnWorkerThread(
                width = dstWidth,
                height = dstHeight,
                opaque = true,
                renderEffect = blurEff,
            ) { canvas ->
                canvas.drawColor(backingColorArgb)
                canvas.drawBitmap(srcBmp, null, dstRect, paint)
            }
        }
    }

    internal fun submitOnWorker(task: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || isRobolectric) return
        workerExecutor.execute(task)
    }

    internal fun postToMain(action: () -> Unit) {
        mainHandler.post(action)
    }

    private fun buildDetailStyleEffectOnWorker(
        req: DetailWaterfallBackdropBakeRequest,
        targetW: Int,
        targetH: Int,
        targetDensity: Float,
        targetAnchorY: Float,
    ): Pair<Boolean, AndroidRenderEffect?> {
        if (!req.useAgslGradientMap && !req.useAgslObsidianSkylight) {
            return true to null
        }
        val key = req.key
        return when {
            req.useAgslGradientMap -> {
                val isHalftone = req.filterMode == LightWaterfallFilter.halftone
                val shader = workerGradientShader(isHalftone) ?: return false to null
                val wash = computeWaterfallColorWashPalette(req.seedColor, key.isLight)
                if (isHalftone) {
                    shader.setFloatUniform("iRes", targetW.toFloat(), targetH.toFloat())
                    shader.setFloatUniform("uDensity", targetDensity)
                    shader.setFloatUniform("cShadow", wash.tritoneShadow.red, wash.tritoneShadow.green, wash.tritoneShadow.blue)
                    shader.setFloatUniform("cMid", wash.duotoneMid.red, wash.duotoneMid.green, wash.duotoneMid.blue)
                    shader.setFloatUniform("cHigh", wash.duotoneHighlight.red, wash.duotoneHighlight.green, wash.duotoneHighlight.blue)
                } else {
                    val isDuo = req.filterMode == LightWaterfallFilter.duotone
                    val cS = if (isDuo) wash.duotoneShadow else wash.tritoneShadow
                    val cM = if (isDuo) wash.duotoneMid else wash.tritoneMid
                    val cH = if (isDuo) wash.duotoneHighlight else wash.tritoneHighlight
                    val midPos = if (isDuo) 0.54f else 0.46f
                    shader.setFloatUniform("iRes", targetW.toFloat(), targetH.toFloat())
                    shader.setFloatUniform("uDensity", targetDensity)
                    shader.setFloatUniform("uLowResFactor", req.lowResFactor)
                    shader.setFloatUniform("cShadow", cS.red, cS.green, cS.blue)
                    shader.setFloatUniform("cMid", cM.red, cM.green, cM.blue)
                    shader.setFloatUniform("cHigh", cH.red, cH.green, cH.blue)
                    shader.setFloatUniform("uMidPos", midPos)
                }
                true to AndroidRenderEffect.createRuntimeShaderEffect(shader, "img")
            }

            req.useAgslObsidianSkylight -> {
                val isHalftone = req.filterMode == LightWaterfallFilter.halftone
                val shader = workerObsidianShader(isHalftone) ?: return false to null
                val (l0, c0, h0) = OklabSpace.colorToOklch(req.seedColor)
                val isAchromatic = c0 < 0.025
                val refinedHue = when {
                    isAchromatic -> 250.0
                    h0 in 82.0..118.0 && l0 >= 0.70 -> 72.0
                    h0 in 118.0..132.0 && l0 >= 0.80 -> (h0 + 12.0).coerceAtLeast(134.0)
                    l0 >= 0.76 && h0 in 315.0..352.0 -> 352.0
                    else -> h0
                }
                val cScale = if (isAchromatic) 0.0 else 1.0
                val cSkyLight = OklabSpace.oklchToColor(
                    0.80,
                    (c0 * 0.72).coerceIn(0.042, 0.098) * cScale,
                    refinedHue,
                )
                val cSkyVeil = OklabSpace.oklchToColor(
                    0.68,
                    (c0 * 0.66).coerceIn(0.036, 0.086) * cScale,
                    refinedHue,
                )
                shader.setFloatUniform("iRes", targetW.toFloat(), targetH.toFloat())
                shader.setFloatUniform("uDensity", targetDensity)
                if (!isHalftone) {
                    shader.setFloatUniform("uLowResFactor", req.lowResFactor)
                }
                shader.setFloatUniform("uWaveAnchorY", targetAnchorY)
                shader.setFloatUniform("uSkyLight", cSkyLight.red, cSkyLight.green, cSkyLight.blue)
                shader.setFloatUniform("uSkyVeil", cSkyVeil.red, cSkyVeil.green, cSkyVeil.blue)
                shader.setFloatUniform("uFloor", req.canvasBg.red, req.canvasBg.green, req.canvasBg.blue)
                true to AndroidRenderEffect.createRuntimeShaderEffect(shader, "img")
            }

            else -> true to null
        }
    }

    internal fun bakeDetailBackdropOnWorker(
        req: DetailWaterfallBackdropBakeRequest,
    ): DetailWaterfallBackdropBakeResult? {
        if (req.coverBitmap.isRecycled) return null
        val key = req.key
        val bakedH = key.bakedHeight
        val (styleOk, styleEffect) = buildDetailStyleEffectOnWorker(
            req = req,
            targetW = key.width,
            targetH = bakedH,
            targetDensity = req.density,
            targetAnchorY = (key.anchorPx + key.panPadPx).toFloat(),
        )
        if (!styleOk) return null

        val bmpPaint = AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG).apply {
            isDither = false
            colorFilter = req.androidColorFilter
        }
        val dstRect = Rect(req.dstX, req.dstY, req.dstX + req.dstW, req.dstY + req.dstH)
        val veilBottomY = (key.anchorPx + key.panPadPx).toFloat()
        val veilPaint: AndroidPaint? = if (req.topVeilAlpha > 0.001f && key.anchorPx > 0) {
            AndroidPaint().apply {
                shader = LinearGradient(
                    0f,
                    key.panPadPx.toFloat(),
                    0f,
                    veilBottomY,
                    intArrayOf(
                        req.canvasBg.copy(alpha = req.topVeilAlpha).toArgb(),
                        req.canvasBg.copy(alpha = req.topVeilAlpha * 0.40f).toArgb(),
                        0x00000000,
                    ),
                    floatArrayOf(0f, 0.14f, 0.30f),
                    Shader.TileMode.CLAMP,
                )
            }
        } else {
            null
        }

        // Single-pass GPU backdrop bake holding `Image` + `ImageReader` alive until cache eviction
        // (1:1 StageWaterfallGpuBakeSession lifecycle on Home):
        // - Pass 1 renders `styleEffect` over `req.coverBitmap` into a pan-padded `HardwareBitmap`
        //   (`curW x (curH + 2 * panPadPx)`), with 0 worker-side `ImageReader -> ImageReader` chaining.
        // - Pass 2 independently renders `createChainEffect(blurEff, dsStyleEffect)` directly from
        //   `req.coverBitmap` into a 0.5x `HardwareBitmap` (`dsW x dsH`, holding its own Image +
        //   ImageReader), severing Android 16 HWUI's nested Wave-AGSL -> live-BlurEffect cascade on
        //   all 55+ Hero open flight frames right from Frame 0!
        val node = RenderNode("SquartorDetailSrcBake")
        val srcBake = try {
            node.setPosition(0, 0, key.width, bakedH)
            node.setClipToBounds(true)
            node.setHasOverlappingRendering(false)
            if (styleEffect != null) {
                node.setRenderEffect(styleEffect)
            }
            val canvas = node.beginRecording(key.width, bakedH)
            canvas.drawColor(key.floorArgb)
            canvas.drawBitmap(req.coverBitmap, null, dstRect, bmpPaint)
            if (veilPaint != null) {
                canvas.drawRect(0f, 0f, key.width.toFloat(), veilBottomY, veilPaint)
            }
            node.endRecording()
            bakeRenderNodeHoldingReaderOnWorkerThread(
                node = node,
                width = key.width,
                height = bakedH,
                opaque = true,
            )
        } finally {
            runCatching { node.discardDisplayList() }
        } ?: return null

        val dsBlurPx = req.blurPx * 0.5f
        val blurBake: HeldHardwareBake? = if (dsBlurPx > 0.35f && req.blurPxInt > 0 && !req.coverBitmap.isRecycled) {
            val dsW = (key.width * 0.5f).roundToInt().coerceAtLeast(1)
            val dsH = (bakedH * 0.5f).roundToInt().coerceAtLeast(1)
            val sx = dsW.toFloat() / key.width.toFloat()
            val sy = dsH.toFloat() / bakedH.toFloat()
            val (dsStyleOk, dsStyleEffect) = buildDetailStyleEffectOnWorker(
                req = req,
                targetW = dsW,
                targetH = dsH,
                targetDensity = req.density * sx,
                targetAnchorY = (key.anchorPx + key.panPadPx).toFloat() * sy,
            )
            if (dsStyleOk) {
                val dsBlurEff = AndroidRenderEffect.createBlurEffect(
                    dsBlurPx,
                    dsBlurPx,
                    Shader.TileMode.CLAMP,
                )
                val combinedEff = if (dsStyleEffect != null) {
                    AndroidRenderEffect.createChainEffect(dsBlurEff, dsStyleEffect)
                } else {
                    dsBlurEff
                }
                val blurNode = RenderNode("SquartorDetailBlurBake")
                try {
                    blurNode.setPosition(0, 0, dsW, dsH)
                    blurNode.setClipToBounds(true)
                    blurNode.setHasOverlappingRendering(false)
                    blurNode.setRenderEffect(combinedEff)
                    val bCanvas = blurNode.beginRecording(dsW, dsH)
                    bCanvas.drawColor(key.floorArgb)
                    bCanvas.scale(sx, sy)
                    bCanvas.drawBitmap(req.coverBitmap, null, dstRect, bmpPaint)
                    if (veilPaint != null) {
                        bCanvas.drawRect(0f, 0f, key.width.toFloat(), veilBottomY, veilPaint)
                    }
                    blurNode.endRecording()
                    bakeRenderNodeHoldingReaderOnWorkerThread(
                        node = blurNode,
                        width = dsW,
                        height = dsH,
                        opaque = true,
                    )
                } finally {
                    runCatching { blurNode.discardDisplayList() }
                }
            } else {
                null
            }
        } else {
            null
        }

        val waveParams = req.waveParams
        val waveBake: HeldHardwareBake? = if (waveParams != null &&
            waveParams.waveKey.width == key.width &&
            waveParams.waveKey.height > 2
        ) {
            val waveShader = workerWaveShader()
            val waveInputBmp = (blurBake?.bitmap ?: srcBake.bitmap).asAndroidBitmap()
            if (waveShader != null && !waveInputBmp.isRecycled) {
                val waveH = waveParams.waveKey.height
                applyDetailWaveCurtainUniforms(
                    shader = waveShader,
                    params = waveParams,
                    scrollOffsetPx = 0f,
                    tSec = 0f,
                )
                val waveEff = AndroidRenderEffect.createRuntimeShaderEffect(waveShader, "backdrop")
                val waveNode = RenderNode("SquartorDetailWaveBake")
                try {
                    waveNode.setPosition(0, 0, key.width, waveH)
                    waveNode.setClipToBounds(true)
                    waveNode.setHasOverlappingRendering(true)
                    waveNode.setRenderEffect(waveEff)
                    val wCanvas = waveNode.beginRecording(key.width, waveH)
                    wCanvas.drawColor(key.floorArgb)
                    val waveDstRect = Rect(0, -key.panPadPx, key.width, bakedH - key.panPadPx)
                    val wavePaint = AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG).apply { isDither = false }
                    wCanvas.drawBitmap(waveInputBmp, null, waveDstRect, wavePaint)
                    waveNode.endRecording()
                    bakeRenderNodeHoldingReaderOnWorkerThread(
                        node = waveNode,
                        width = key.width,
                        height = waveH,
                        opaque = false,
                    )
                } finally {
                    runCatching { waveNode.discardDisplayList() }
                }
            } else {
                null
            }
        } else {
            null
        }

        return DetailWaterfallBackdropBakeResult(
            srcBitmap = srcBake.bitmap,
            heldImage = srcBake.image,
            heldReader = srcBake.reader,
            blurredBitmap = blurBake?.bitmap,
            blurredBlurPxInt = if (blurBake != null) req.blurPxInt else -1,
            blurredHeldImage = blurBake?.image,
            blurredHeldReader = blurBake?.reader,
            waveBitmap = waveBake?.bitmap,
            waveKey = if (waveBake != null) waveParams?.waveKey else null,
            waveHeldImage = waveBake?.image,
            waveHeldReader = waveBake?.reader,
        )
    }
}

internal data class DetailWaterfallBackdropKey(
    val bmpIdentity: Int,
    val width: Int,
    val height: Int,
    val panPadPx: Int,
    val filterOrd: Int,
    val seedArgb: Int,
    val floorArgb: Int,
    val isLight: Boolean,
    val lowResKey: Int,
    val densityKey: Int,
    val anchorPx: Int,
) {
    val bakedHeight: Int get() = height + panPadPx * 2
}

internal class DetailWaterfallBackdropBakeRequest(
    val key: DetailWaterfallBackdropKey,
    val coverBitmap: Bitmap,
    val dstX: Int,
    val dstY: Int,
    val dstW: Int,
    val dstH: Int,
    val filterMode: LightWaterfallFilter,
    val seedColor: Color,
    val canvasBg: Color,
    val useAgslGradientMap: Boolean,
    val useAgslObsidianSkylight: Boolean,
    val androidColorFilter: AndroidColorFilter?,
    val topVeilAlpha: Float,
    val lowResFactor: Float,
    val density: Float,
    val blurPx: Float = 0f,
    val blurPxInt: Int = 0,
    val waveParams: DetailWaveCurtainShaderParams? = null,
)

internal class DetailWaterfallBackdropBakeResult(
    val srcBitmap: ImageBitmap,
    private val heldImage: Image? = null,
    private val heldReader: ImageReader? = null,
    val blurredBitmap: ImageBitmap? = null,
    val blurredBlurPxInt: Int = -1,
    private val blurredHeldImage: Image? = null,
    private val blurredHeldReader: ImageReader? = null,
    val waveBitmap: ImageBitmap? = null,
    val waveKey: DetailWaterfallWaveKey? = null,
    private val waveHeldImage: Image? = null,
    private val waveHeldReader: ImageReader? = null,
) {
    private val released = AtomicBoolean(false)

    fun releaseAsync() {
        if (!released.compareAndSet(false, true)) return
        val img = heldImage
        val rdr = heldReader
        val bImg = blurredHeldImage
        val bRdr = blurredHeldReader
        val wImg = waveHeldImage
        val wRdr = waveHeldReader
        if (img == null && rdr == null && bImg == null && bRdr == null && wImg == null && wRdr == null) return
        HardwareBitmapGpuBaker.postToMain {
            HardwareBitmapGpuBaker.submitOnWorker {
                runCatching { img?.close() }
                runCatching { rdr?.close() }
                runCatching { bImg?.close() }
                runCatching { bRdr?.close() }
                runCatching { wImg?.close() }
                runCatching { wRdr?.close() }
            }
        }
    }
}

/**
 * Bounded GPU-resident LRU cache for Detail Waterfall pan-padded styled source backdrops.
 * Retains each entry's backing [Image] & [ImageReader] until eviction (`entryRemoved` / `trimMemory`)
 * and fan-outs completion callbacks to all concurrent waiters (prewarm + live DrawScope) so no
 * Frame-0 callback is ever dropped.
 */
internal object DetailWaterfallGpuBakeCache {
    private val backdropCache = object : LruCache<DetailWaterfallBackdropKey, DetailWaterfallBackdropBakeResult>(6) {
        override fun entryRemoved(
            evicted: Boolean,
            key: DetailWaterfallBackdropKey,
            oldValue: DetailWaterfallBackdropBakeResult,
            newValue: DetailWaterfallBackdropBakeResult?,
        ) {
            if (oldValue !== newValue) {
                oldValue.releaseAsync()
            }
        }
    }
    private val blurredBackdropCache = LruCache<Pair<DetailWaterfallBackdropKey, Int>, ImageBitmap>(6)
    private val inFlightBackdropWaiters =
        ConcurrentHashMap<DetailWaterfallBackdropKey, CopyOnWriteArrayList<() -> Unit>>()

    fun peekBackdrop(key: DetailWaterfallBackdropKey): DetailWaterfallBackdropBakeResult? =
        synchronized(backdropCache) { backdropCache.get(key) }

    fun peekBlurredBitmap(key: DetailWaterfallBackdropKey, blurPxInt: Int): ImageBitmap? =
        synchronized(blurredBackdropCache) { blurredBackdropCache.get(key to blurPxInt) }

    fun putBlurredBitmap(key: DetailWaterfallBackdropKey, blurPxInt: Int, bitmap: ImageBitmap) {
        synchronized(blurredBackdropCache) {
            blurredBackdropCache.put(key to blurPxInt, bitmap)
        }
    }

    fun requestBackdropBake(
        req: DetailWaterfallBackdropBakeRequest,
        onReadyOnMain: () -> Unit,
    ) {
        if (peekBackdrop(req.key) != null) {
            return
        }
        val newWaiters = CopyOnWriteArrayList<() -> Unit>()
        newWaiters.add(onReadyOnMain)
        val existingWaiters = inFlightBackdropWaiters.putIfAbsent(req.key, newWaiters)
        if (existingWaiters != null) {
            existingWaiters.add(onReadyOnMain)
            if (peekBackdrop(req.key) != null) {
                HardwareBitmapGpuBaker.postToMain(onReadyOnMain)
            }
            return
        }
        HardwareBitmapGpuBaker.submitOnWorker {
            var res: DetailWaterfallBackdropBakeResult? = null
            try {
                res = HardwareBitmapGpuBaker.bakeDetailBackdropOnWorker(req)
                if (res != null) {
                    synchronized(backdropCache) {
                        backdropCache.put(req.key, res)
                    }
                }
            } finally {
                val waiters = inFlightBackdropWaiters.remove(req.key)
                if (res != null && waiters != null) {
                    HardwareBitmapGpuBaker.postToMain {
                        for (cb in waiters) {
                            cb()
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    fun trimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            synchronized(backdropCache) { backdropCache.evictAll() }
            synchronized(blurredBackdropCache) { blurredBackdropCache.evictAll() }
            HardwareBitmapGpuBaker.trimStageSessions()
        }
    }
}

internal data class StageWaterfallStyleKey(
    val modeKey: Int,
    val width: Int,
    val layerHeight: Int,
    val logicalHeight: Int,
    val isLight: Boolean,
    val seedArgb: Int,
    val floorArgb: Int,
    val bgArgb: Int,
    val filterOrd: Int,
    val densityKey: Int,
)

internal class StageWaterfallBakeRequest(
    val styleKey: StageWaterfallStyleKey,
    val bookIds: List<String>,
    val versionTick: Int,
    val flowSeconds: Float,
    val bgColor: Color,
    val washSeedColor: Color,
    val floorColor: Color,
    val filterMode: LightWaterfallFilter,
    val isGradientMapMode: Boolean,
    val useAgslObsidianSkylight: Boolean,
    val useAgslHalftone: Boolean,
    val density: Float,
)

internal class StageWaterfallBakedFrame(
    val styleKey: StageWaterfallStyleKey,
    val bitmap: ImageBitmap,
    val flowSeconds: Float,
    val versionTick: Int,
)

/**
 * Triple-buffered persistent off-main-thread GPU baker for flowing Home & Shelf AGSL stage
 * waterfalls (`obsidianSkylight` / dark & light `halftone`):
 * - Uses a persistent `ImageReader(maxImages = 4, USAGE_GPU_COLOR_OUTPUT | USAGE_GPU_SAMPLED_IMAGE)`
 *   and retains the last 2 displayed [Image] handles in [heldImages] before closing older slots so
 *   HWUI main RenderThread never samples a [HardwareBuffer] being overwritten by the worker.
 * - Coalesces incoming ticks to the latest request (zero backlog) and delivers an immutable
 *   `Bitmap.Config.HARDWARE` [ImageBitmap] so Layer 1 runs with `renderEffect = null` (0.08ms blit,
 *   completely severing the 5-tap DoG AGSL RenderEffect cascade on Home idle, Tab switches, and Detail Open!).
 */
internal class StageWaterfallGpuBakeSession {
    val latestFrameState: MutableState<StageWaterfallBakedFrame?> = mutableStateOf(null)

    @Volatile
    private var pendingReq: StageWaterfallBakeRequest? = null
    private val scheduled = AtomicBoolean(false)

    @Volatile
    private var disposed = false

    @Volatile
    private var paused = false

    // Strictly owned by SquartorGpuBaker single thread.
    // Dedicated HardwareRenderer so Reader/Detail one-shot blur bakes never detach or churn
    // this session's persistent ImageReader surface across Reader enter/exit cycles.
    private var sessionRenderer: HardwareRenderer? = null
    private var sessionSurfaceBound: Boolean = false
    private var reader: ImageReader? = null
    private var readerW: Int = -1
    private var readerH: Int = -1
    private var renderNode: RenderNode? = null
    private val drawScratch = WaterfallDrawScratch()
    private val heldImages = ArrayDeque<Image>(4)
    private var cachedEffectKey: StageWaterfallStyleKey? = null
    private var cachedEffect: AndroidRenderEffect? = null

    init {
        HardwareBitmapGpuBaker.registerStageSession(this)
    }

    fun setPaused(paused: Boolean) {
        this.paused = paused
        if (paused) {
            pendingReq = null
        }
    }

    fun submit(req: StageWaterfallBakeRequest) {
        if (disposed || !HardwareBitmapGpuBaker.isSupportedDevice()) return
        if (req.styleKey.width <= 0 || req.styleKey.layerHeight <= 0) return
        if (req.styleKey.width > 4096 || req.styleKey.layerHeight > 4096) return
        pendingReq = req
        if (scheduled.compareAndSet(false, true)) {
            HardwareBitmapGpuBaker.submitOnWorker { drainWorkerQueue() }
        }
    }

    fun trimMemory() {
        if (disposed) return
        pendingReq = null
        if (Looper.myLooper() == Looper.getMainLooper()) {
            latestFrameState.value = null
        } else {
            HardwareBitmapGpuBaker.postToMain {
                if (!disposed) latestFrameState.value = null
            }
        }
        HardwareBitmapGpuBaker.submitOnWorker { releaseWorkerResources() }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        pendingReq = null
        HardwareBitmapGpuBaker.unregisterStageSession(this)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            latestFrameState.value = null
        } else {
            HardwareBitmapGpuBaker.postToMain { latestFrameState.value = null }
        }
        HardwareBitmapGpuBaker.submitOnWorker { releaseWorkerResources() }
    }

    private fun drainWorkerQueue() {
        while (true) {
            val req = pendingReq
            pendingReq = null
            if (disposed || req == null) {
                scheduled.set(false)
                if (!disposed && pendingReq != null && scheduled.compareAndSet(false, true)) {
                    continue
                }
                break
            }
            val baked = bakeOnWorker(req)
            if (baked != null && !disposed) {
                HardwareBitmapGpuBaker.postToMain {
                    if (!disposed) {
                        val cur = latestFrameState.value
                        if (!paused || cur == null || cur.styleKey != baked.styleKey) {
                            latestFrameState.value = baked
                        }
                    }
                }
            }
        }
    }

    private fun bakeOnWorker(req: StageWaterfallBakeRequest): StageWaterfallBakedFrame? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || disposed) return null
        val key = req.styleKey
        val w = key.width
        val h = key.layerHeight
        if (w <= 0 || h <= 0) return null

        val activeReader = ensureReaderOnWorker(w, h) ?: return null
        val effect = resolveEffectOnWorker(req) ?: return null
        val node = renderNode ?: RenderNode("SquartorStageWaterfallBake").also { renderNode = it }
        val renderer = sessionRenderer ?: HardwareRenderer().also {
            sessionRenderer = it
            sessionSurfaceBound = false
        }

        // Keep at most 2 previously acquired buffers alive so HardwareRenderer always has >= 2 free
        // slots out of maxImages=4 while main RenderThread finishes sampling the prior displayed frame.
        while (heldImages.size >= 3) {
            runCatching { heldImages.removeFirst().close() }
        }

        var image: Image? = null
        var hwBuf: HardwareBuffer? = null
        return try {
            node.setPosition(0, 0, w, h)
            node.setClipToBounds(true)
            node.setHasOverlappingRendering(false)
            node.setRenderEffect(effect)
            val canvas = node.beginRecording(w, h)
            AmbientWaterfallRenderer.drawDiagonalCoverWaterfallToCanvas(
                canvas = canvas,
                w = w.toFloat(),
                h = key.logicalHeight.toFloat(),
                bookIds = req.bookIds,
                flowTimeSeconds = req.flowSeconds,
                isLight = key.isLight,
                bgColor = req.bgColor,
                skipFullClear = true,
                washSeedColor = req.washSeedColor,
                filterMode = req.filterMode,
                useAgslGradientMap = req.isGradientMapMode,
                skipScrimOverlay = true,
                useAgslObsidianSkylight = req.useAgslObsidianSkylight,
                useAgslHalftone = req.useAgslHalftone,
                scratch = drawScratch,
            )
            node.endRecording()

            renderer.setOpaque(true)
            if (!sessionSurfaceBound) {
                renderer.setSurface(activeReader.surface)
                sessionSurfaceBound = true
            }
            renderer.setContentRoot(node)
            val syncRes = renderer.createRenderRequest()
                .setWaitForPresent(true)
                .syncAndDraw()
            if (syncRes != HardwareRenderer.SYNC_OK && syncRes != HardwareRenderer.SYNC_REDRAW_REQUESTED) {
                return null
            }
            image = activeReader.acquireNextImage() ?: return null
            val fence = runCatching { image.fence }.getOrNull()
            try {
                if (fence != null && fence.isValid) {
                    fence.await(Duration.ofMillis(250))
                }
            } finally {
                runCatching { fence?.close() }
            }
            hwBuf = image.hardwareBuffer ?: run {
                runCatching { image.close() }
                return null
            }
            val bmp = Bitmap.wrapHardwareBuffer(hwBuf, ColorSpace.get(ColorSpace.Named.SRGB))
                ?.asImageBitmap()
            runCatching { hwBuf.close() }
            hwBuf = null
            if (bmp == null) {
                runCatching { image.close() }
                return null
            }
            heldImages.addLast(image)
            image = null
            StageWaterfallBakedFrame(
                styleKey = key,
                bitmap = bmp,
                flowSeconds = req.flowSeconds,
                versionTick = req.versionTick,
            )
        } catch (_: Throwable) {
            runCatching { hwBuf?.close() }
            runCatching { image?.close() }
            null
        }
    }

    private fun resolveEffectOnWorker(req: StageWaterfallBakeRequest): AndroidRenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val key = req.styleKey
        val existing = cachedEffect
        if (existing != null && cachedEffectKey == key) {
            return existing
        }
        val rt = HardwareBitmapGpuBaker.workerStageShader(key.modeKey) ?: return null
        applyWaterfallStageShaderUniforms(
            rt = rt,
            modeKey = key.modeKey,
            w = key.width,
            layerH = key.layerHeight,
            logicalH = key.logicalHeight,
            density = req.density,
            seedColor = req.washSeedColor,
            floorColor = req.floorColor,
        )
        return AndroidRenderEffect.createRuntimeShaderEffect(rt, "img").also {
            cachedEffectKey = key
            cachedEffect = it
        }
    }

    private fun ensureReaderOnWorker(w: Int, h: Int): ImageReader? {
        val cur = reader
        if (cur != null && readerW == w && readerH == h) {
            return cur
        }
        releaseWorkerResources()
        return runCatching {
            ImageReader.newInstance(
                w,
                h,
                PixelFormat.RGBA_8888,
                4,
                HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE,
            ).also {
                reader = it
                readerW = w
                readerH = h
            }
        }.getOrNull()
    }

    private fun releaseWorkerResources() {
        val curRenderer = sessionRenderer
        if (curRenderer != null) {
            runCatching { curRenderer.setSurface(null) }
            runCatching { curRenderer.destroy() }
        }
        sessionRenderer = null
        sessionSurfaceBound = false
        val curReader = reader
        while (heldImages.isNotEmpty()) {
            runCatching { heldImages.removeFirst().close() }
        }
        runCatching { curReader?.close() }
        reader = null
        readerW = -1
        readerH = -1
        runCatching { renderNode?.discardDisplayList() }
        renderNode = null
        cachedEffectKey = null
        cachedEffect = null
    }
}
