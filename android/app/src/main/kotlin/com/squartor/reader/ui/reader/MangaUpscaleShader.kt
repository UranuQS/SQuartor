package com.squartor.reader.ui.reader

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.Paint as AndroidPaint
import android.graphics.PixelFormat
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.HardwareBuffer
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Manga super-resolution presets:
 * - [Off]: original decoded manga bitmap with zero extra GPU work.
 * - [Performance]: 2x neural super-resolution via MIT-licensed ArtCNN `C4F16_DS` (GLES 3.1 compute).
 * - [Quality]: 2x high-detail neural super-resolution via MIT-licensed ArtCNN `C4F32_DS`.
 */
enum class MangaEnhancePreset(
    val label: String,
    val strength: Float,
    val storageKey: String,
) {
    Off("关", 0f, "off"),
    Performance("性能", 0.72f, "performance"),
    Quality("质量", 1.0f, "quality"),
    ;

    companion object {
        fun fromStorageKey(key: String?): MangaEnhancePreset {
            val norm = key?.trim()?.lowercase() ?: return Performance
            return when (norm) {
                "off" -> Off
                "performance", "subtle", "standard" -> Performance
                "quality", "crisp" -> Quality
                else -> Performance
            }
        }
    }
}

/**
 * Resolved GPU uniform parameters for the AGSL Anime4K-lite manga enhancement pass.
 */
data class MangaUpscaleParams(
    val active: Boolean,
    val strength: Float,
    val edgeThinning: Float,
    val antiAlias: Float,
    val stepPx: Float,
)

/**
 * Checks whether the current runtime can safely run the Android 13+ AGSL manga enhancement shader.
 */
internal fun supportsMangaRealtimeShader(
    sdkInt: Int = Build.VERSION.SDK_INT,
    isRobolectric: Boolean = false,
): Boolean = sdkInt >= Build.VERSION_CODES.TIRAMISU && !isRobolectric

/**
 * Pure JVM-testable resolver mapping user toggle + strength into clamped AGSL shader uniforms.
 * Gracefully disables enhancement below API 33 or at near-zero strength.
 */
internal fun resolveMangaUpscaleParams(
    enabled: Boolean,
    strength: Float,
    density: Float = 3f,
    sdkInt: Int = Build.VERSION_CODES.TIRAMISU,
    isRobolectric: Boolean = false,
): MangaUpscaleParams {
    val safeStrength = if (strength.isFinite()) strength.coerceIn(0f, 1f) else 0f
    val canRun = enabled &&
        safeStrength > 0.01f &&
        supportsMangaRealtimeShader(
            sdkInt = sdkInt,
            isRobolectric = isRobolectric,
        )
    if (!canRun) {
        return MangaUpscaleParams(
            active = false,
            strength = 0f,
            edgeThinning = 0f,
            antiAlias = 0f,
            stepPx = 1f,
        )
    }
    val safeDensity = if (density.isFinite()) density.coerceIn(1f, 5f) else 3f
    // Slightly wider sampling stride on ultra-high-DPI displays keeps 3x3 neighborhood aligned with
    // scanned ink stroke edges without overshooting thin speech-bubble kanji.
    val stepPx = (0.85f + (safeDensity - 1f) * 0.12f).coerceIn(0.85f, 1.30f)
    val edgeThinning = (0.18f + safeStrength * 0.34f).coerceIn(0f, 0.55f)
    val antiAlias = (0.20f + safeStrength * 0.35f).coerceIn(0f, 0.58f)
    return MangaUpscaleParams(
        active = true,
        strength = safeStrength,
        edgeThinning = edgeThinning,
        antiAlias = antiAlias,
        stepPx = stepPx,
    )
}

/**
 * Lightweight single-pass (9-tap 3x3) AGSL shader inspired by Anime4K + Contrast-Adaptive Sharpening:
 * - Sobel gradient coherence gate distinguishes continuous ink strokes / dialogue kanji from 1px
 *   halftone screentone dots, avoiding moiré noise amplification.
 * - Dark-line crispness push sharpens blurry low-resolution scanned line edges.
 * - Anti-ringing neighborhood clamping strictly bounds output within local 3x3 RGB extrema so
 *   high-contrast black-on-white speech bubbles never develop bright halos.
 * - Edge-directed tangent smoothing softens jagged diagonal stair-stepping.
 */
internal const val AGSL_MANGA_ANIME4K_ENHANCE_SHADER: String = """
uniform shader uContent;
uniform float uStrength;
uniform float uEdgeThinning;
uniform float uAntiAlias;
uniform float uStepPx;

half calcLuma(half3 rgb) {
    return dot(rgb, half3(0.2126, 0.7152, 0.0722));
}

half4 main(float2 fragCoord) {
    half4 mc4 = uContent.eval(fragCoord);
    if (uStrength <= 0.005 || mc4.a <= 0.001) {
        return mc4;
    }

    float s = max(uStepPx, 0.5);
    half3 mc = mc4.rgb;
    half3 tl = uContent.eval(fragCoord + float2(-s, -s)).rgb;
    half3 tc = uContent.eval(fragCoord + float2(0.0, -s)).rgb;
    half3 tr = uContent.eval(fragCoord + float2(s, -s)).rgb;
    half3 ml = uContent.eval(fragCoord + float2(-s, 0.0)).rgb;
    half3 mr = uContent.eval(fragCoord + float2(s, 0.0)).rgb;
    half3 bl = uContent.eval(fragCoord + float2(-s, s)).rgb;
    half3 bc = uContent.eval(fragCoord + float2(0.0, s)).rgb;
    half3 br = uContent.eval(fragCoord + float2(s, s)).rgb;

    half lTL = calcLuma(tl);
    half lTC = calcLuma(tc);
    half lTR = calcLuma(tr);
    half lML = calcLuma(ml);
    half lMC = calcLuma(mc);
    half lMR = calcLuma(mr);
    half lBL = calcLuma(bl);
    half lBC = calcLuma(bc);
    half lBR = calcLuma(br);

    // Local 3x3 bounds for zero-halo CAS clamping
    half3 minC = min(mc, min(min(min(tl, tr), min(bl, br)), min(min(tc, bc), min(ml, mr))));
    half3 maxC = max(mc, max(max(max(tl, tr), max(bl, br)), max(max(tc, bc), max(ml, mr))));
    half minL = min(lMC, min(min(min(lTL, lTR), min(lBL, lBR)), min(min(lTC, lBC), min(lML, lMR))));
    half maxL = max(lMC, max(max(max(lTL, lTR), max(lBL, lBR)), max(max(lTC, lBC), max(lML, lMR))));
    half localContrast = maxL - minL;

    // Flat paper or pure ink fill: early exit keeps GPU work minimal
    if (localContrast < 0.025) {
        return mc4;
    }

    // Sobel edge gradient + coherence gate to protect manga halftone screentone from moire
    float gx = float((-lTL - 2.0 * lML - lBL) + (lTR + 2.0 * lMR + lBR));
    float gy = float((-lTL - 2.0 * lTC - lTR) + (lBL + 2.0 * lBC + lBR));
    float gradMag = sqrt(gx * gx + gy * gy);
    float coherence = smoothstep(0.18, 0.62, gradMag / (float(localContrast) * 2.4 + 0.02));
    float edgeMask = coherence * smoothstep(0.03, 0.16, float(localContrast));

    // 3x3 Gaussian blur and contrast-adaptive high-frequency sharpening
    half3 gauss = (mc * 4.0 + (tc + bc + ml + mr) * 2.0 + (tl + tr + bl + br)) * 0.0625;
    half3 sharpened = mc + (mc - gauss) * half((0.65 + uStrength * 0.95) * edgeMask);

    // Anime4K-inspired dark-line refinement: pull soft gray fringes cleanly toward ink or paper
    half darkSpan = max(lMC - minL, 0.0);
    half brightSpan = max(maxL - lMC, 0.0);
    half darkWeight = smoothstep(0.04, 0.35, darkSpan) * smoothstep(0.04, 0.45, brightSpan);
    half3 lineRefined = (darkSpan < brightSpan)
        ? mix(sharpened, minC, half(uEdgeThinning * edgeMask * float(darkWeight)))
        : mix(sharpened, maxC, half(uEdgeThinning * 0.55 * edgeMask * float(darkWeight)));

    // Edge-directed anti-aliasing along dominant tangent direction (smooths diagonal jaggies)
    float absX = abs(gx);
    float absY = abs(gy);
    half3 tangentAvg;
    if (absX > absY * 1.45) {
        tangentAvg = (tc + bc) * 0.5;
    } else if (absY > absX * 1.45) {
        tangentAvg = (ml + mr) * 0.5;
    } else if (gx * gy > 0.0) {
        tangentAvg = (tr + bl) * 0.5;
    } else {
        tangentAvg = (tl + br) * 0.5;
    }
    float diagRatio = min(absX, absY) / (max(absX, absY) + 0.001);
    float aaFactor = uAntiAlias * edgeMask * smoothstep(0.25, 0.85, diagRatio) * 0.42;
    half3 aaBlended = mix(lineRefined, tangentAvg, half(aaFactor));

    // Strict anti-ringing clamp to 3x3 neighborhood extrema
    half3 clamped = clamp(aaBlended, minC, maxC);
    half3 finalRgb = mix(mc, clamped, half(uStrength));
    return half4(finalRgb, mc4.a);
}
"""

/**
 * Pure JVM-testable VRAM safety gate for caching the post-AGSL enhanced manga page into an
 * offscreen GPU [androidx.compose.ui.graphics.layer.GraphicsLayer]:
 * - Standard single/double manga pages (including 1080x2400 full-screen panels) are cached once
 *   so 144Hz scroll / swipe / fade frames blit ONE GPU texture (~0.2ms) instead of re-executing
 *   the 9-tap AGSL convolution across millions of pixels every single frame.
 * - Ultra-tall stitched webtoon strips (>3200px tall or >4.2M px) bypass full-strip FBO caching
 *   so GPU max-texture limits and VRAM budgets are never exceeded.
 */
internal fun shouldCacheEnhancedMangaLayer(
    widthPx: Int,
    heightPx: Int,
): Boolean = widthPx in 1..2400 &&
    heightPx in 1..3200 &&
    widthPx.toLong() * heightPx.toLong() <= 4_200_000L

internal fun buildEnhancedMangaCacheKey(
    sourceKey: String,
    preset: MangaEnhancePreset,
    widthPx: Int,
    heightPx: Int,
): String = "$sourceKey#${preset.storageKey}#${widthPx}x${heightPx}"

/**
 * Off-main-thread, zero-copy GPU manga line-art enhancer (API 33+).
 *
 * Runs [AGSL_MANGA_ANIME4K_ENHANCE_SHADER] ONCE per decoded manga page on a dedicated background
 * [HardwareRenderer] targeting a GPU-only [ImageReader] (`USAGE_GPU_COLOR_OUTPUT |
 * USAGE_GPU_SAMPLED_IMAGE`) and wraps the result zero-copy via [Bitmap.wrapHardwareBuffer].
 *
 * At display time, the reader draws a plain `Bitmap.Config.HARDWARE` [ImageBitmap] with ZERO live
 * `RenderEffect`, ZERO offscreen compositing FBO churn, and identical 144Hz framerate to `Off`.
 */
internal object MangaHardwareEnhancer {
    private val isRobolectricRuntime: Boolean = "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)
    private val cacheMaxKb: Int = minOf(
        96 * 1024,
        (Runtime.getRuntime().maxMemory() / 1024L / 5L).toInt().coerceAtLeast(32 * 1024),
    )
    private val enhancedCache = object : LruCache<String, ImageBitmap>(cacheMaxKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt().coerceAtLeast(1)
        }
    }
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()
    private val failedKeys = ConcurrentHashMap.newKeySet<String>()
    private val gpuDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "SquartorMangaGpuEnhance").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
    }.asCoroutineDispatcher()

    @Volatile
    private var appAssets: AssetManager? = null
    private val activeSessionGen = AtomicLong(0L)
    private val interactionPaused = AtomicBoolean(false)
    private val touchActive = AtomicBoolean(false)
    private val quietUntilUptimeMs = AtomicLong(0L)

    // Owned strictly by `gpuDispatcher`'s single worker thread (reused to avoid per-page EGL init).
    private var workerRenderer: HardwareRenderer? = null
    private val artCnnUpscaler = ArtCnnGles31Upscaler()

    fun initAssets(context: Context) {
        if (appAssets == null) {
            appAssets = context.applicationContext.assets
        }
    }

    suspend fun prewarmShadersOnIdle(
        context: Context,
        preset: MangaEnhancePreset,
    ) {
        if (preset == MangaEnhancePreset.Off || isRobolectricRuntime) return
        initAssets(context)
        val assets = appAssets ?: return
        if (isGpuYieldRequested()) return
        runCatching {
            withContext(gpuDispatcher) {
                if (isGpuYieldRequested()) return@withContext
                artCnnUpscaler.prewarmModel(
                    preset = preset,
                    assets = assets,
                    isPaused = { isGpuYieldRequested() },
                )
            }
        }
    }

    fun isGpuYieldRequested(): Boolean {
        if (interactionPaused.get() || touchActive.get()) return true
        return android.os.SystemClock.uptimeMillis() < quietUntilUptimeMs.get()
    }

    fun extendQuietWindowMs(durationMs: Long) {
        val target = android.os.SystemClock.uptimeMillis() + durationMs
        while (true) {
            val cur = quietUntilUptimeMs.get()
            if (cur >= target) break
            if (quietUntilUptimeMs.compareAndSet(cur, target)) break
        }
    }

    /**
     * Pauses new ArtCNN micro-strip submissions during active scroll/fling gestures so 144Hz
     * HWUI rendering owns 100% of the Adreno GPU, then seamlessly resumes when scroll settles.
     */
    fun setInteractionPaused(paused: Boolean) {
        interactionPaused.set(paused)
        if (!paused) {
            extendQuietWindowMs(140L)
        }
    }

    /**
     * Zero-latency touch guard: pauses ArtCNN at ACTION_DOWN (microsecond 0, before touch slop or
     * HUD click dispatch) and holds a 900ms animation quiet window on ACTION_UP so HUD capsules,
     * Aa/TOC/BookInfo/Gallery sheets, and SR segmented-pill springs settle completely at 144Hz
     * without mid-flight Adreno GPU contention.
     */
    fun notifyUserTouchState(anyPointerDown: Boolean) {
        touchActive.set(anyPointerDown)
        if (!anyPointerDown) {
            extendQuietWindowMs(900L)
        }
    }

    /**
     * Immediately aborts any in-flight ArtCNN micro-strips and clears queued bake completions so
     * exiting the reader or switching presets never leaks background GPU work into lists/menus.
     */
    fun cancelAllPending(quietWindowMs: Long = 0L) {
        interactionPaused.set(false)
        touchActive.set(false)
        if (quietWindowMs > 0L) {
            extendQuietWindowMs(quietWindowMs)
        }
        activeSessionGen.incrementAndGet()
        inFlight.values.forEach { it.complete(null) }
        inFlight.clear()
    }

    fun isRobolectric(): Boolean = isRobolectricRuntime

    fun peek(cacheKey: String): ImageBitmap? = enhancedCache.get(cacheKey)

    fun isCachedOrFailed(cacheKey: String): Boolean =
        enhancedCache.get(cacheKey) != null || failedKeys.contains(cacheKey)

    fun evictForSource(sourceKey: String) {
        if (sourceKey.isBlank()) return
        val prefix = "$sourceKey#"
        val snapshot = enhancedCache.snapshot()
        for (k in snapshot.keys) {
            if (k.startsWith(prefix)) {
                enhancedCache.remove(k)
            }
        }
        failedKeys.removeIf { it.startsWith(prefix) }
    }

    fun cachedKb(): Int = enhancedCache.size()

    internal fun putForCache(cacheKey: String, bmp: ImageBitmap) {
        enhancedCache.put(cacheKey, bmp)
    }

    fun trimMemory(level: Int) {
        if (level < 10) return
        if (level >= 20) {
            artCnnUpscaler.requestReleaseScratchTextures()
        }
        when {
            level >= 40 -> {
                enhancedCache.evictAll()
                failedKeys.clear()
            }
            level >= 20 -> enhancedCache.trimToSize((cacheMaxKb / 3).coerceAtLeast(12 * 1024))
            level >= 15 -> enhancedCache.trimToSize((cacheMaxKb / 4).coerceAtLeast(8 * 1024))
            else -> enhancedCache.trimToSize(cacheMaxKb / 2)
        }
    }

    suspend fun prebakeIfEnabled(
        sourceKey: String,
        sourceBitmap: ImageBitmap?,
        presetStorageKey: String?,
        density: Float,
    ) {
        if (sourceBitmap == null || sourceKey.isBlank() || isRobolectricRuntime) return
        val preset = MangaEnhancePreset.fromStorageKey(presetStorageKey)
        if (preset == MangaEnhancePreset.Off) return
        val params = resolveMangaUpscaleParams(
            enabled = true,
            strength = preset.strength,
            density = density,
            sdkInt = Build.VERSION.SDK_INT,
            isRobolectric = isRobolectricRuntime,
        )
        if (!params.active) return
        val cacheKey = buildEnhancedMangaCacheKey(
            sourceKey = sourceKey,
            preset = preset,
            widthPx = sourceBitmap.width,
            heightPx = sourceBitmap.height,
        )
        if (enhancedCache.get(cacheKey) != null) return
        getOrBake(
            cacheKey = cacheKey,
            sourceBitmap = sourceBitmap,
            preset = preset,
            params = params,
        )
    }

    suspend fun getOrBake(
        cacheKey: String,
        sourceBitmap: ImageBitmap,
        preset: MangaEnhancePreset = MangaEnhancePreset.Performance,
        params: MangaUpscaleParams,
    ): ImageBitmap? {
        if (!params.active || preset == MangaEnhancePreset.Off || isRobolectricRuntime) return null
        enhancedCache.get(cacheKey)?.let { return it }
        if (failedKeys.contains(cacheKey)) return null
        val owned = CompletableDeferred<ImageBitmap?>()
        val existing = inFlight.putIfAbsent(cacheKey, owned)
        if (existing != null) {
            return existing.await() ?: enhancedCache.get(cacheKey)
        }
        var baked: ImageBitmap? = null
        val startGen = activeSessionGen.get()
        return try {
            baked = withContext(gpuDispatcher) {
                artCnnUpscaler.releaseScratchOnWorkerIfNeeded()
                if (activeSessionGen.get() != startGen) return@withContext null
                enhancedCache.get(cacheKey)?.let { return@withContext it }
                val androidBmp = runCatching { sourceBitmap.asAndroidBitmap() }.getOrNull()
                    ?: return@withContext null
                val assets = appAssets
                val artCnnOut = if (assets != null) {
                    artCnnUpscaler.upscale2x(
                        sourceBitmap = androidBmp,
                        preset = preset,
                        assets = assets,
                        shouldCancel = { activeSessionGen.get() != startGen },
                        isPaused = { isGpuYieldRequested() },
                    )?.asImageBitmap()
                } else {
                    null
                }
                if (activeSessionGen.get() != startGen) return@withContext null
                val out = artCnnOut ?: bakeSinglePageOnGpuWorker(androidBmp, params)
                if (out != null) {
                    enhancedCache.put(cacheKey, out)
                } else {
                    if (failedKeys.size >= 128) failedKeys.clear()
                    failedKeys.add(cacheKey)
                }
                out
            }
            baked
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        } finally {
            inFlight.remove(cacheKey, owned)
            if (!owned.isCompleted) {
                owned.complete(baked)
            }
        }
    }

    private fun getOrCreateWorkerRenderer(): HardwareRenderer {
        val current = workerRenderer
        if (current != null) return current
        return HardwareRenderer().also { workerRenderer = it }
    }

    private fun bakeSinglePageOnGpuWorker(
        sourceBitmap: Bitmap,
        params: MangaUpscaleParams,
    ): ImageBitmap? {
        if (sourceBitmap.isRecycled) return null
        val w = sourceBitmap.width
        val h = sourceBitmap.height
        if (w <= 0 || h <= 0 || w > 4096 || h > 4096) return null
        val reader = ImageReader.newInstance(
            w,
            h,
            PixelFormat.RGBA_8888,
            2,
            HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE,
        )
        val renderer = getOrCreateWorkerRenderer()
        val node = RenderNode("SquartorMangaEnhance")
        var image: Image? = null
        var hwBuf: HardwareBuffer? = null
        return try {
            val runtimeShader = RuntimeShader(AGSL_MANGA_ANIME4K_ENHANCE_SHADER)
            val inputShader = BitmapShader(
                sourceBitmap,
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP,
            )
            runtimeShader.setInputShader("uContent", inputShader)
            runtimeShader.setFloatUniform("uStrength", params.strength)
            runtimeShader.setFloatUniform("uEdgeThinning", params.edgeThinning)
            runtimeShader.setFloatUniform("uAntiAlias", params.antiAlias)
            // Native bitmap pixel space: 1.0 texel maps directly to adjacent scanned pixels.
            runtimeShader.setFloatUniform("uStepPx", params.stepPx.coerceIn(0.85f, 1.15f))
            val paint = AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG).apply {
                shader = runtimeShader
                blendMode = BlendMode.SRC
                isDither = false
            }
            node.setPosition(0, 0, w, h)
            node.setHasOverlappingRendering(false)
            val canvas = node.beginRecording(w, h)
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            node.endRecording()

            renderer.setOpaque(false)
            renderer.setSurface(reader.surface)
            renderer.setContentRoot(node)
            val syncRes = renderer.createRenderRequest()
                .setWaitForPresent(true)
                .syncAndDraw()
            if (syncRes != HardwareRenderer.SYNC_OK && syncRes != HardwareRenderer.SYNC_REDRAW_REQUESTED) {
                return null
            }
            image = reader.acquireNextImage() ?: return null
            hwBuf = image.hardwareBuffer ?: return null
            val targetColorSpace = sourceBitmap.colorSpace?.takeIf { !it.isWideGamut }
                ?: ColorSpace.get(ColorSpace.Named.SRGB)
            val wrapped = Bitmap.wrapHardwareBuffer(hwBuf, targetColorSpace) ?: return null
            wrapped.asImageBitmap()
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { renderer.setSurface(null) }
            runCatching { hwBuf?.close() }
            runCatching { image?.close() }
            runCatching { reader.close() }
            runCatching { node.discardDisplayList() }
        }
    }
}

/**
 * Resolves a pre-baked GPU-enhanced [ImageBitmap] for [sourceBitmap] when [preset] != [MangaEnhancePreset.Off].
 * Shows [sourceBitmap] immediately with 0 blank frames while off-thread baking runs (~2–5ms),
 * hits synchronously on Frame 0 when pre-baked during prefetch, and renders as a plain hardware
 * bitmap with ZERO live `RenderEffect` per-frame GPU overhead during 144Hz swipes/scrolls.
 */
@Composable
internal fun rememberEnhancedMangaBitmap(
    sourceKey: String?,
    sourceBitmap: ImageBitmap?,
    preset: MangaEnhancePreset,
): ImageBitmap? {
    val context = LocalContext.current
    remember(context) {
        MangaHardwareEnhancer.initAssets(context)
        true
    }
    val density = LocalDensity.current.density
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val params = remember(preset, density, isRobolectric) {
        resolveMangaUpscaleParams(
            enabled = preset != MangaEnhancePreset.Off,
            strength = preset.strength,
            density = density,
            sdkInt = Build.VERSION.SDK_INT,
            isRobolectric = isRobolectric,
        )
    }
    if (sourceBitmap == null || sourceKey.isNullOrBlank() || !params.active) {
        return sourceBitmap
    }
    val cacheKey = remember(sourceKey, preset, sourceBitmap.width, sourceBitmap.height) {
        buildEnhancedMangaCacheKey(
            sourceKey = sourceKey,
            preset = preset,
            widthPx = sourceBitmap.width,
            heightPx = sourceBitmap.height,
        )
    }
    val suspendForTransition = LocalSuspendMangaEnhanceShader.current
    val syncCached = remember(cacheKey) {
        MangaHardwareEnhancer.peek(cacheKey)
    }
    if (suspendForTransition) {
        return syncCached ?: sourceBitmap
    }
    var bakedState by remember(cacheKey) { mutableStateOf<ImageBitmap?>(syncCached) }
    LaunchedEffect(cacheKey, sourceBitmap, preset, params) {
        val hit = MangaHardwareEnhancer.peek(cacheKey)
        if (hit != null) {
            bakedState = hit
            return@LaunchedEffect
        }
        val result = MangaHardwareEnhancer.getOrBake(
            cacheKey = cacheKey,
            sourceBitmap = sourceBitmap,
            preset = preset,
            params = params,
        )
        if (result != null) {
            bakedState = result
        }
    }
    return bakedState ?: sourceBitmap
}

private object SharedMangaUpscaleEffectPool {
    private val cache = ConcurrentHashMap<Long, RenderEffect>()

    fun getOrCreate(params: MangaUpscaleParams): RenderEffect? {
        val sQ = (params.strength * 100f).roundToInt().toLong() and 0xFFFFL
        val tQ = (params.edgeThinning * 100f).roundToInt().toLong() and 0xFFFFL
        val aQ = (params.antiAlias * 100f).roundToInt().toLong() and 0xFFFFL
        val pQ = (params.stepPx * 100f).roundToInt().toLong() and 0xFFFFL
        val key = (sQ shl 48) or (tQ shl 32) or (aQ shl 16) or pQ
        cache[key]?.let { return it }
        if (cache.size >= 16) {
            cache.clear()
        }
        val created = runCatching {
            val shader = RuntimeShader(AGSL_MANGA_ANIME4K_ENHANCE_SHADER)
            shader.setFloatUniform("uStrength", params.strength)
            shader.setFloatUniform("uEdgeThinning", params.edgeThinning)
            shader.setFloatUniform("uAntiAlias", params.antiAlias)
            shader.setFloatUniform("uStepPx", params.stepPx)
            AndroidRenderEffect.createRuntimeShaderEffect(
                shader,
                "uContent",
            ).asComposeRenderEffect()
        }.getOrNull() ?: return null
        return cache.putIfAbsent(key, created) ?: created
    }
}

private class MangaEnhanceLayerCacheState {
    var recorded = false
    var size = IntSize.Zero
    var cacheKey: Any? = null
    var effect: RenderEffect? = null

    fun reset() {
        recorded = false
        size = IntSize.Zero
        cacheKey = null
        effect = null
    }
}

/**
 * Suspends the real-time AGSL Anime4K manga sharpen shader during Hero open/close flight
 * (`!immersiveReady || isClosing`) so full-screen multi-tap convolution never stalls 144Hz
 * Hero transition frames; restores immediately once the reader settles for stationary reading.
 */
internal val LocalSuspendMangaEnhanceShader = compositionLocalOf { false }

/**
 * Applies real-time AGSL Anime4K-inspired manga line sharpening & edge-directed anti-aliasing on
 * Android 13+ (API 33+).
 *
 * When [cacheKey] is supplied (e.g. the decoded `ImageBitmap`), standard-sized manga pages record
 * their post-shader output ONCE into an offscreen GPU layer (`LayerCompositingStrategy.Offscreen`)
 * so subsequent 144Hz scroll/swipe/fade frames perform a single 1-tap texture blit with 100%
 * pixel-identical quality. Gracefully degrades to a zero-overhead no-op below API 33, in
 * Robolectric tests, during Hero transitions, or when [enabled] is false.
 */
fun Modifier.mangaRealtimeEnhance(
    enabled: Boolean,
    strength: Float = MangaEnhancePreset.Performance.strength,
    cacheKey: Any? = null,
    alphaProvider: (() -> Float)? = null,
): Modifier = composed {
    val suspendForTransition = LocalSuspendMangaEnhanceShader.current
    val density = LocalDensity.current.density
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val effectiveEnabled = enabled && !suspendForTransition
    val params = remember(effectiveEnabled, strength, density, isRobolectric) {
        resolveMangaUpscaleParams(
            enabled = effectiveEnabled,
            strength = strength,
            density = density,
            sdkInt = Build.VERSION.SDK_INT,
            isRobolectric = isRobolectric,
        )
    }

    val activeEffect = remember(params) {
        if (params.active) SharedMangaUpscaleEffectPool.getOrCreate(params) else null
    }
    if (!params.active || activeEffect == null) {
        if (alphaProvider != null) {
            this.graphicsLayer {
                alpha = alphaProvider().coerceIn(0f, 1f)
            }
        } else {
            this
        }
    } else if (cacheKey != null) {
        val cachedLayer = rememberGraphicsLayer()
        val cacheState = remember { MangaEnhanceLayerCacheState() }
        DisposableEffect(cachedLayer) {
            onDispose {
                cachedLayer.compositingStrategy = LayerCompositingStrategy.Auto
                cacheState.reset()
            }
        }
        this
            .drawWithContent {
                val drawAlpha = (alphaProvider?.invoke() ?: 1f).coerceIn(0f, 1f)
                if (drawAlpha <= 0.002f) return@drawWithContent
                val wPx = size.width.roundToInt()
                val hPx = size.height.roundToInt()
                if (!shouldCacheEnhancedMangaLayer(wPx, hPx)) {
                    if (cacheState.recorded) {
                        cachedLayer.compositingStrategy = LayerCompositingStrategy.Auto
                        cacheState.reset()
                    }
                    drawContent()
                    return@drawWithContent
                }
                val targetSize = IntSize(wPx, hPx)
                if (
                    !cacheState.recorded ||
                    cacheState.size != targetSize ||
                    cacheState.cacheKey !== cacheKey ||
                    cacheState.effect !== activeEffect
                ) {
                    cachedLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                    cachedLayer.alpha = 1f
                    cachedLayer.record(size = targetSize) {
                        this@drawWithContent.drawContent()
                    }
                    cacheState.recorded = true
                    cacheState.size = targetSize
                    cacheState.cacheKey = cacheKey
                    cacheState.effect = activeEffect
                }
                cachedLayer.alpha = drawAlpha
                drawLayer(cachedLayer)
            }
            .graphicsLayer {
                val canCache = shouldCacheEnhancedMangaLayer(
                    widthPx = size.width.roundToInt(),
                    heightPx = size.height.roundToInt(),
                )
                alpha = if (canCache || alphaProvider == null) 1f else alphaProvider().coerceIn(0f, 1f)
                renderEffect = activeEffect
                compositingStrategy = CompositingStrategy.Auto
            }
    } else {
        this.graphicsLayer {
            if (alphaProvider != null) {
                alpha = alphaProvider().coerceIn(0f, 1f)
            }
            renderEffect = activeEffect
            compositingStrategy = CompositingStrategy.Auto
        }
    }
}
