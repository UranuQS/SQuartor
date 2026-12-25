package com.squartor.reader.ui.glass

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient as AndroidLinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader as AndroidShader
import android.util.LruCache
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Thread-private scratch buffers for [AmbientWaterfallRenderer.drawDiagonalCoverWaterfallToCanvas]
 * so off-main-thread GPU bakers can draw diagonal cover waterfalls with zero shared-state races.
 */
internal class WaterfallDrawScratch {
    val clearPaint = AndroidPaint()
    val bitmapPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
    val dstRectF = android.graphics.RectF()
    var slotBmpsScratch: Array<Bitmap?> = emptyArray()
    var evenIdxPoolScratch: IntArray = IntArray(0)
    var oddIdxPoolScratch: IntArray = IntArray(0)
    var washBgBottomPx: Int = -1
    var washBgArgb: Int = 0
    var washBgSeedArgb: Int = 0
    var washBgModeOrd: Int = -1
    var washBgIsLight: Boolean = false
    var washBgShader: AndroidLinearGradient? = null
}

/**
 * 56 槽位预烘焙双色/三色 LUT 瀑布流瓷砖缓存与斜向动态封面瀑布 / 离屏背景渲染引擎。
 * 由 [CoverAssetCache] 对外门面直接委托调用，严格保留零逐帧 CPU 模糊与 56 槽位冷暖双主题命中策略。
 */
internal object AmbientWaterfallRenderer {
    // Holds 48 Light + 48 Dark tiles simultaneously with headroom so opposite-mode prewarm NEVER
    // evicts active-mode tiles or forces UI-thread synchronous LUT bakes!
    private val waterfallGradientTileCache = LruCache<String, Bitmap>(112)
    private val waterfallGradientLutCache = ConcurrentHashMap<String, WaterfallGradientLutEntry>()
    @Volatile
    private var activeWaterfallGradientLut: WaterfallGradientLutEntry? = null
    private val gradientLutScratchPixels = ThreadLocal<IntArray?>()

    // 硬件主屏画布与离屏折射缓冲各自独立拥有专用 Paint 与渐变缓存，彻底杜绝跨尺寸覆写导致的每帧重建与状态竞争
    private val hwBitmapPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
    private val swBitmapPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
    private val hwClearPaint = AndroidPaint()
    private val swClearPaint = AndroidPaint()
    private val hwScrimPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    private val swScrimPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    private val hwDstRectF = android.graphics.RectF()
    private val swDstRectF = android.graphics.RectF()
    private var hwSlotBmpsScratch: Array<Bitmap?> = emptyArray()
    private var swSlotBmpsScratch: Array<Bitmap?> = emptyArray()
    private var hwEvenIdxPoolScratch: IntArray = IntArray(0)
    private var swEvenIdxPoolScratch: IntArray = IntArray(0)
    private var hwOddIdxPoolScratch: IntArray = IntArray(0)
    private var swOddIdxPoolScratch: IntArray = IntArray(0)
    private val waterfallScrimStops = floatArrayOf(0.0f, 0.16f, 0.48f, 0.72f, 0.90f, 1.0f)
    private val waterfallWashBackdropStops = floatArrayOf(0.0f, 0.36f, 0.72f, 1.0f)
    private var cachedHwScrimIsLight: Boolean = false
    private var cachedHwScrimBottomPx: Int = -1
    private var cachedHwScrimBgArgb: Int = 0
    private var cachedHwScrimWashArgb: Int = 0
    private var cachedHwScrimShader: AndroidLinearGradient? = null
    private var cachedSwScrimIsLight: Boolean = false
    private var cachedSwScrimBottomPx: Int = -1
    private var cachedSwScrimBgArgb: Int = 0
    private var cachedSwScrimWashArgb: Int = 0
    private var cachedSwScrimShader: AndroidLinearGradient? = null
    private var cachedWashFilterSeedArgb: Int = 0
    private var cachedWashFilterModeOrd: Int = -1
    private var cachedWashFilterIsLight: Boolean = true
    private var cachedWashColorFilter: ColorMatrixColorFilter? = null
    private var cachedHwWashBgBottomPx: Int = -1
    private var cachedHwWashBgArgb: Int = 0
    private var cachedHwWashBgSeedArgb: Int = 0
    private var cachedHwWashBgModeOrd: Int = -1
    private var cachedHwWashBgIsLight: Boolean = true
    private var cachedHwWashBgShader: AndroidLinearGradient? = null
    private var cachedSwWashBgBottomPx: Int = -1
    private var cachedSwWashBgArgb: Int = 0
    private var cachedSwWashBgSeedArgb: Int = 0
    private var cachedSwWashBgModeOrd: Int = -1
    private var cachedSwWashBgIsLight: Boolean = true
    private var cachedSwWashBgShader: AndroidLinearGradient? = null

    internal class WaterfallGradientLutEntry(
        val paletteKey: String,
        val neutralBgArgb: Int,
        val lutRgb: IntArray,
    )

    internal fun buildWaterfallGradientMapLut(
        cShadow: Color,
        cMid: Color,
        cHigh: Color,
        midPos: Float,
        gamma: Float = 1f,
    ): IntArray {
        val lut = IntArray(256)
        val safeMid = midPos.coerceAtLeast(0.01f)
        val safeUpperSpan = (1f - midPos).coerceAtLeast(0.01f)
        val useGamma = abs(gamma - 1f) > 0.001f
        for (i in 0..255) {
            val rawLuma = i / 255f
            val shaped = if (useGamma) rawLuma.pow(gamma) else rawLuma
            val luma = ((shaped - 0.5f) * 1.04f + 0.5f).coerceIn(0f, 1f)
            // Exact sRGB component-wise mix() matching WATERFALL_GRADIENT_MAP_AGSL (not OKLab lerpColor)
            val rf: Float
            val gf: Float
            val bf: Float
            if (luma < midPos) {
                val t = (luma / safeMid).coerceIn(0f, 1f)
                rf = cShadow.red + (cMid.red - cShadow.red) * t
                gf = cShadow.green + (cMid.green - cShadow.green) * t
                bf = cShadow.blue + (cMid.blue - cShadow.blue) * t
            } else {
                val t = ((luma - midPos) / safeUpperSpan).coerceIn(0f, 1f)
                rf = cMid.red + (cHigh.red - cMid.red) * t
                gf = cMid.green + (cHigh.green - cMid.green) * t
                bf = cMid.blue + (cHigh.blue - cMid.blue) * t
            }
            val r = (rf * 255f + 0.5f).toInt().coerceIn(0, 255)
            val g = (gf * 255f + 0.5f).toInt().coerceIn(0, 255)
            val b = (bf * 255f + 0.5f).toInt().coerceIn(0, 255)
            lut[i] = (r shl 16) or (g shl 8) or b
        }
        return lut
    }

    internal fun applyWaterfallGradientMapLutToBitmap(
        src: Bitmap,
        lutRgb: IntArray,
    ): Bitmap {
        val w = src.width
        val h = src.height
        val count = w * h
        val pixels = if (count <= 131_072) {
            val existing = gradientLutScratchPixels.get()
            if (existing != null && existing.size >= count) {
                existing
            } else {
                IntArray(count).also { gradientLutScratchPixels.set(it) }
            }
        } else {
            IntArray(count)
        }
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in 0 until count) {
            val px = pixels[i]
            val a = px and 0xFF000000.toInt()
            if (a == 0) {
                pixels[i] = 0
                continue
            }
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val lumaIdx = ((2126 * r + 7152 * g + 722 * b + 5000) / 10000).coerceIn(0, 255)
            pixels[i] = a or lutRgb[lumaIdx]
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        out.setHasMipMap(true)
        return out
    }

    internal fun resolveWaterfallGradientLutEntry(
        seedColor: Color,
        filterMode: com.squartor.reader.model.LightWaterfallFilter,
        isLight: Boolean,
    ): WaterfallGradientLutEntry {
        val key = "${filterMode.ordinal}:$isLight:${seedColor.toArgb()}"
        waterfallGradientLutCache[key]?.let { return it }
        val wash = computeWaterfallColorWashPalette(seedColor, isLight)
        val (cS, cM, cH, midPos) = if (filterMode == com.squartor.reader.model.LightWaterfallFilter.duotone) {
            arrayOf(wash.duotoneShadow, wash.duotoneMid, wash.duotoneHighlight, 0.54f)
        } else {
            arrayOf(wash.tritoneShadow, wash.tritoneMid, wash.tritoneHighlight, 0.46f)
        }
        val lut = buildWaterfallGradientMapLut(
            cShadow = cS as Color,
            cMid = cM as Color,
            cHigh = cH as Color,
            midPos = midPos as Float,
            gamma = 1f,
        )
        // Exact match to neutral 0xFF808080 grey in Light Mode; smooth dark-velvet backdrop in Dark Mode
        // (matches the low-contrast dark watermark tiles so zero black zebra gaps appear behind glass cards).
        val neutralBgArgb = if (isLight) {
            0xFF000000.toInt() or lut[128]
        } else {
            wash.backdropTop.toArgb()
        }
        val entry = WaterfallGradientLutEntry(
            paletteKey = key,
            neutralBgArgb = neutralBgArgb,
            lutRgb = lut,
        )
        if (waterfallGradientLutCache.size >= 16) {
            waterfallGradientLutCache.clear()
        }
        waterfallGradientLutCache[key] = entry
        return entry
    }

    fun setActiveWaterfallGradientTarget(
        washSeedColor: Color,
        filterMode: com.squartor.reader.model.LightWaterfallFilter,
        isLight: Boolean,
    ) {
        if (washSeedColor == Color.Unspecified ||
            (filterMode != com.squartor.reader.model.LightWaterfallFilter.duotone &&
                filterMode != com.squartor.reader.model.LightWaterfallFilter.tritone)
        ) {
            activeWaterfallGradientLut = null
            return
        }
        activeWaterfallGradientLut = resolveWaterfallGradientLutEntry(washSeedColor, filterMode, isLight)
    }

    private fun waterfallGradientTileKey(
        entry: WaterfallGradientLutEntry,
        bookId: String,
        src: Bitmap,
    ): String = "${entry.paletteKey}|$bookId|${System.identityHashCode(src)}"

    internal fun getOrBakeWaterfallGradientTile(
        bookId: String,
        src: Bitmap,
        entry: WaterfallGradientLutEntry,
    ): Bitmap {
        val cacheKey = waterfallGradientTileKey(entry, bookId, src)
        waterfallGradientTileCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled && cached.width == src.width && cached.height == src.height) {
                return cached
            }
        }
        val baked = applyWaterfallGradientMapLutToBitmap(src, entry.lutRgb)
        waterfallGradientTileCache.put(cacheKey, baked)
        return baked
    }

    suspend fun prewarmWaterfallGradientTiles(
        bookIds: List<String>,
        washSeedColor: Color,
        filterMode: com.squartor.reader.model.LightWaterfallFilter,
        isLight: Boolean,
    ) {
        if (bookIds.isEmpty() || washSeedColor == Color.Unspecified) return
        if (filterMode != com.squartor.reader.model.LightWaterfallFilter.duotone &&
            filterMode != com.squartor.reader.model.LightWaterfallFilter.tritone
        ) {
            return
        }
        withContext(Dispatchers.Default) {
            val entry = resolveWaterfallGradientLutEntry(washSeedColor, filterMode, isLight)
            val missing = ArrayList<Pair<String, Bitmap>>(bookIds.size)
            for (id in bookIds) {
                currentCoroutineContext().ensureActive()
                val sharp = CoverAssetCache.getWaterfallSharpTile(id) ?: continue
                if (sharp.isRecycled) continue
                val cacheKey = waterfallGradientTileKey(entry, id, sharp)
                val existing = waterfallGradientTileCache.get(cacheKey)
                if (existing != null && !existing.isRecycled) continue
                missing.add(id to sharp)
            }
            if (missing.isEmpty()) return@withContext
            if (missing.size <= 4) {
                for ((id, sharp) in missing) {
                    currentCoroutineContext().ensureActive()
                    val cacheKey = waterfallGradientTileKey(entry, id, sharp)
                    val baked = applyWaterfallGradientMapLutToBitmap(sharp, entry.lutRgb)
                    waterfallGradientTileCache.put(cacheKey, baked)
                }
            } else {
                val gate = Semaphore(4)
                coroutineScope {
                    missing.map { (id, sharp) ->
                        async(Dispatchers.Default) {
                            currentCoroutineContext().ensureActive()
                            gate.withPermit {
                                currentCoroutineContext().ensureActive()
                                val cacheKey = waterfallGradientTileKey(entry, id, sharp)
                                val existing = waterfallGradientTileCache.get(cacheKey)
                                if (existing == null || existing.isRecycled) {
                                    val baked = applyWaterfallGradientMapLutToBitmap(sharp, entry.lutRgb)
                                    waterfallGradientTileCache.put(cacheKey, baked)
                                }
                            }
                        }
                    }.awaitAll()
                }
            }
        }
    }

    internal fun resolveWaterfallColorFilter(
        seedColor: Color,
        filterMode: com.squartor.reader.model.LightWaterfallFilter,
        isLight: Boolean,
    ): ColorMatrixColorFilter? {
        val seedArgb = seedColor.toArgb()
        val modeOrd = filterMode.ordinal
        cachedWashColorFilter?.let {
            if (cachedWashFilterSeedArgb == seedArgb &&
                cachedWashFilterModeOrd == modeOrd &&
                cachedWashFilterIsLight == isLight
            ) {
                return it
            }
        }
        val wash = computeWaterfallColorWashPalette(seedColor, isLight)
        val matrix = when (filterMode) {
            com.squartor.reader.model.LightWaterfallFilter.duotone,
            com.squartor.reader.model.LightWaterfallFilter.tritone,
            -> {
                // Fallback 2-stop linear gradient map for API < 33 (API 33+ uses AGSL 3-stop RenderEffect)
                val s = if (filterMode == com.squartor.reader.model.LightWaterfallFilter.duotone) wash.duotoneShadow else wash.tritoneShadow
                val h = if (filterMode == com.squartor.reader.model.LightWaterfallFilter.duotone) wash.duotoneHighlight else wash.tritoneHighlight
                val dr = h.red - s.red
                val dg = h.green - s.green
                val db = h.blue - s.blue
                val contrast = 1.08f
                val bias = (1f - contrast) * 0.5f
                val lr = 0.2126f * contrast
                val lg = 0.7152f * contrast
                val lb = 0.0722f * contrast
                ColorMatrix(
                    floatArrayOf(
                        dr * lr, dr * lg, dr * lb, 0f, (s.red + dr * bias) * 255f,
                        dg * lr, dg * lg, dg * lb, 0f, (s.green + dg * bias) * 255f,
                        db * lr, db * lg, db * lb, 0f, (s.blue + db * bias) * 255f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                )
            }

            com.squartor.reader.model.LightWaterfallFilter.tinted -> {
                // 42%~45% original vivid anime color + theme Color-Wash filter glass
                val orig = if (isLight) 0.42f else 0.46f
                val w = 1f - orig
                val s = wash.shadow
                val h = wash.highlight
                val dr = h.red - s.red
                val dg = h.green - s.green
                val db = h.blue - s.blue
                val lr = 0.2126f * w
                val lg = 0.7152f * w
                val lb = 0.0722f * w
                ColorMatrix(
                    floatArrayOf(
                        orig + dr * lr, dr * lg, dr * lb, 0f, w * s.red * 255f,
                        dg * lr, orig + dg * lg, dg * lb, 0f, w * s.green * 255f,
                        db * lr, db * lg, orig + db * lb, 0f, w * s.blue * 255f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                )
            }

            com.squartor.reader.model.LightWaterfallFilter.split -> {
                if (isLight) {
                    // Light Fuji Classic Chrome clear film: subtly dimmed neutral gallery tone with
                    // whisper-light cool film shadow separation (zero theme veil) so pure zero-fog
                    // Liquid Glass & theme-accent ink read cleanly over vivid covers.
                    val satMatrix = ColorMatrix().apply { setSaturation(0.84f) }
                    val slope = 0.78f
                    val lift = 0.045f
                    val coolFilmShadow = Color(0xFFC8D8EA)
                    val toneMatrix = ColorMatrix(
                        floatArrayOf(
                            slope, 0f, 0f, 0f, coolFilmShadow.red * lift * 255f,
                            0f, slope, 0f, 0f, coolFilmShadow.green * lift * 255f,
                            0f, 0f, slope, 0f, coolFilmShadow.blue * lift * 255f,
                            0f, 0f, 0f, 1f, 0f,
                        ),
                    )
                    toneMatrix.preConcat(satMatrix)
                    toneMatrix
                } else {
                    // Dark Fuji film Split Toning: gentle natural saturation + theme-tinted lifted shadow floor
                    val satMatrix = ColorMatrix().apply { setSaturation(0.78f) }
                    val slope = 0.76f
                    val lift = 0.16f
                    val t = wash.backdropMid
                    val toneMatrix = ColorMatrix(
                        floatArrayOf(
                            slope, 0f, 0f, 0f, t.red * lift * 255f,
                            0f, slope, 0f, 0f, t.green * lift * 255f,
                            0f, 0f, slope, 0f, t.blue * lift * 255f,
                            0f, 0f, 0f, 1f, 0f,
                        ),
                    )
                    toneMatrix.preConcat(satMatrix)
                    toneMatrix
                }
            }

            com.squartor.reader.model.LightWaterfallFilter.obsidianSkylight -> {
                // Fallback ColorMatrix for API < 33 / Robolectric matching neutral obsidian-charcoal relief
                val s = Color(0xFF070709)
                val h = Color(0xFF32343A)
                val dr = h.red - s.red
                val dg = h.green - s.green
                val db = h.blue - s.blue
                val lr = 0.2126f
                val lg = 0.7152f
                val lb = 0.0722f
                ColorMatrix(
                    floatArrayOf(
                        dr * lr, dr * lg, dr * lb, 0f, s.red * 255f,
                        dg * lr, dg * lg, dg * lb, 0f, s.green * 255f,
                        db * lr, db * lg, db * lb, 0f, s.blue * 255f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                )
            }

            com.squartor.reader.model.LightWaterfallFilter.cinema -> {
                if (isLight) {
                    ColorMatrix().apply { setSaturation(1.06f) }
                } else {
                    // Dark True-Color Cinema: vivid covers gently toned for crisp dark floating glass cards
                    val satMatrix = ColorMatrix().apply { setSaturation(1.14f) }
                    val slope = 0.86f
                    val liftWeight = 0.04f
                    val c = wash.cinemaVeil
                    val dimMatrix = ColorMatrix(
                        floatArrayOf(
                            slope, 0f, 0f, 0f, c.red * liftWeight * 255f,
                            0f, slope, 0f, 0f, c.green * liftWeight * 255f,
                            0f, 0f, slope, 0f, c.blue * liftWeight * 255f,
                            0f, 0f, 0f, 1f, 0f,
                        ),
                    )
                    dimMatrix.preConcat(satMatrix)
                    dimMatrix
                }
            }

            com.squartor.reader.model.LightWaterfallFilter.halftone -> {
                // Fallback ColorMatrix for API < 33 / Robolectric (API 33+ runs GPU AGSL 45° halftone shader)
                val s = if (isLight) wash.duotoneShadow else Color(0xFF070709)
                val h = if (isLight) wash.duotoneHighlight else Color(0xFF32343A)
                val dr = h.red - s.red
                val dg = h.green - s.green
                val db = h.blue - s.blue
                val lr = 0.2126f
                val lg = 0.7152f
                val lb = 0.0722f
                ColorMatrix(
                    floatArrayOf(
                        dr * lr, dr * lg, dr * lb, 0f, s.red * 255f,
                        dg * lr, dg * lg, dg * lb, 0f, s.green * 255f,
                        db * lr, db * lg, db * lb, 0f, s.blue * 255f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                )
            }
        }
        return ColorMatrixColorFilter(matrix).also {
            cachedWashFilterSeedArgb = seedArgb
            cachedWashFilterModeOrd = modeOrd
            cachedWashFilterIsLight = isLight
            cachedWashColorFilter = it
        }
    }

    /**
     * 在任意原生 AndroidCanvas 上绘制「左上到右下 -20° 斜向 4 列交错无限流动的半屏高清书封瀑布」：
     * - 严格覆盖屏幕上半部分（0% ~ 56% 高度），在浅色/深色主题下分别调优透明与明暗过渡曲线，
     *   让 GPU 图层清晰顺滑渲染并为上方 Vitro GlassBackdrop 供给饱满的真实折射色彩；
     * - 每块封面砖块按真实屏幕 Y 坐标做五次平滑淡出，杜绝底部封面切入切出时的亮度跳变。
     */
    fun drawDiagonalCoverWaterfallToCanvas(
        canvas: AndroidCanvas,
        w: Float,
        h: Float,
        bookIds: List<String>,
        flowTimeSeconds: Float,
        isLight: Boolean,
        bgColor: Color,
        useCompactTiles: Boolean = false,
        skipFullClear: Boolean = false,
        washSeedColor: Color = Color.Unspecified,
        filterMode: com.squartor.reader.model.LightWaterfallFilter = com.squartor.reader.model.LightWaterfallFilter.duotone,
        useAgslGradientMap: Boolean = false,
        skipScrimOverlay: Boolean = false,
        useAgslObsidianSkylight: Boolean = false,
        useAgslHalftone: Boolean = false,
        scratch: WaterfallDrawScratch? = null,
    ) {
        val bgArgb = bgColor.toArgb()
        val useStyledStage = washSeedColor != Color.Unspecified
        val washSeedArgb = if (useStyledStage) washSeedColor.toArgb() else 0
        val modeOrd = filterMode.ordinal
        val isGradientMapMode = filterMode == com.squartor.reader.model.LightWaterfallFilter.duotone ||
            filterMode == com.squartor.reader.model.LightWaterfallFilter.tritone
        // Unified Light + Dark organic 2D light curtains: cover waterfall spans 0..67.5% so undulating
        // auroraWave (max 0.664) crests NEVER expose Layer 1's bottom edge while minimizing pixel fill.
        val waterfallBottomY = h * if (useStyledStage) 0.675f else 0.56f
        val bottomPx = waterfallBottomY.roundToInt()
        val clearPaint = when {
            scratch != null -> scratch.clearPaint
            useCompactTiles -> swClearPaint
            else -> hwClearPaint
        }
        val gradientLutEntry = if (useStyledStage && isGradientMapMode && useAgslGradientMap) {
            resolveWaterfallGradientLutEntry(washSeedColor, filterMode, isLight)
        } else {
            null
        }
        if (useStyledStage) {
            if (gradientLutEntry != null && isLight) {
                // Pre-baked 3-anchor Duotone/Tritone LUT background (bit-identical to 0xFF808080 through
                // WATERFALL_GRADIENT_MAP_AGSL, with ZERO offscreen RenderEffect FBOs or 7x/frame shader replays).
                if (!skipFullClear && waterfallBottomY < h) {
                    clearPaint.shader = null
                    clearPaint.color = bgArgb
                    canvas.drawRect(0f, waterfallBottomY, w, h, clearPaint)
                }
                clearPaint.shader = null
                clearPaint.color = gradientLutEntry.neutralBgArgb
                canvas.drawRect(0f, 0f, w, waterfallBottomY + 2f, clearPaint)
            } else if (isGradientMapMode) {
                var washBgShader = when {
                    scratch != null -> scratch.washBgShader
                    useCompactTiles -> cachedSwWashBgShader
                    else -> cachedHwWashBgShader
                }
                val washBgHit = when {
                    scratch != null -> washBgShader != null &&
                        scratch.washBgBottomPx == bottomPx &&
                        scratch.washBgArgb == bgArgb &&
                        scratch.washBgSeedArgb == washSeedArgb &&
                        scratch.washBgModeOrd == modeOrd &&
                        scratch.washBgIsLight == isLight
                    useCompactTiles -> washBgShader != null &&
                        cachedSwWashBgBottomPx == bottomPx &&
                        cachedSwWashBgArgb == bgArgb &&
                        cachedSwWashBgSeedArgb == washSeedArgb &&
                        cachedSwWashBgModeOrd == modeOrd &&
                        cachedSwWashBgIsLight == isLight
                    else -> washBgShader != null &&
                        cachedHwWashBgBottomPx == bottomPx &&
                        cachedHwWashBgArgb == bgArgb &&
                        cachedHwWashBgSeedArgb == washSeedArgb &&
                        cachedHwWashBgModeOrd == modeOrd &&
                        cachedHwWashBgIsLight == isLight
                }
                if (!washBgHit) {
                    val wash = computeWaterfallColorWashPalette(washSeedColor, isLight)
                    washBgShader = AndroidLinearGradient(
                        0f,
                        0f,
                        0f,
                        waterfallBottomY,
                        intArrayOf(
                            wash.backdropTop.toArgb(),
                            wash.backdropMid.toArgb(),
                            wash.backdropBottom.toArgb(),
                            wash.backdropBottom.toArgb(),
                        ),
                        waterfallWashBackdropStops,
                        AndroidShader.TileMode.CLAMP,
                    )
                    if (scratch != null) {
                        scratch.washBgBottomPx = bottomPx
                        scratch.washBgArgb = bgArgb
                        scratch.washBgSeedArgb = washSeedArgb
                        scratch.washBgModeOrd = modeOrd
                        scratch.washBgIsLight = isLight
                        scratch.washBgShader = washBgShader
                    } else if (useCompactTiles) {
                        cachedSwWashBgBottomPx = bottomPx
                        cachedSwWashBgArgb = bgArgb
                        cachedSwWashBgSeedArgb = washSeedArgb
                        cachedSwWashBgModeOrd = modeOrd
                        cachedSwWashBgIsLight = isLight
                        cachedSwWashBgShader = washBgShader
                    } else {
                        cachedHwWashBgBottomPx = bottomPx
                        cachedHwWashBgArgb = bgArgb
                        cachedHwWashBgSeedArgb = washSeedArgb
                        cachedHwWashBgModeOrd = modeOrd
                        cachedHwWashBgIsLight = isLight
                        cachedHwWashBgShader = washBgShader
                    }
                }
                if (!skipFullClear && waterfallBottomY < h) {
                    clearPaint.shader = null
                    clearPaint.color = bgArgb
                    canvas.drawRect(0f, waterfallBottomY, w, h, clearPaint)
                }
                clearPaint.shader = washBgShader
                canvas.drawRect(0f, 0f, w, waterfallBottomY + 2f, clearPaint)
                clearPaint.shader = null
            } else {
                // Non-duotone/tritone filters (`split`, `cinema`, `obsidianSkylight`, `halftone`):
                // For Light AGSL `halftone`, mid-deep neutral `#646464` cover gutters clearly frame every
                // tilted manga cover without merging bright cover skies into white blobs (matching Stats Wall).
                if (!skipFullClear && waterfallBottomY < h) {
                    clearPaint.shader = null
                    clearPaint.color = bgArgb
                    canvas.drawRect(0f, waterfallBottomY, w, h, clearPaint)
                }
                clearPaint.shader = null
                clearPaint.color = when {
                    isLight && useAgslHalftone -> 0xFF646464.toInt()
                    isLight -> 0xFFFFFFFF.toInt()
                    else -> 0xFF000000.toInt()
                }
                canvas.drawRect(0f, 0f, w, waterfallBottomY + 2f, clearPaint)
            }
        } else {
            clearPaint.shader = null
            clearPaint.color = bgArgb
            canvas.drawRect(0f, 0f, w, if (skipFullClear) waterfallBottomY + 2f else h, clearPaint)
        }
        if (w <= 2f || h <= 2f) return

        if (bookIds.isEmpty()) return

        val bitmapPaint = when {
            scratch != null -> scratch.bitmapPaint
            useCompactTiles -> swBitmapPaint
            else -> hwBitmapPaint
        }
        val dstRectF = when {
            scratch != null -> scratch.dstRectF
            useCompactTiles -> swDstRectF
            else -> hwDstRectF
        }
        bitmapPaint.colorFilter = if (useStyledStage && !useAgslGradientMap && !useAgslObsidianSkylight && !useAgslHalftone) {
            resolveWaterfallColorFilter(washSeedColor, filterMode, isLight)
        } else {
            null
        }

        val saveCount = canvas.save()
        canvas.clipRect(0f, 0f, w, waterfallBottomY)

        // 围绕上半屏视觉中心旋转 -20°（左上到右下斜向排列）
        val pivotX = w * 0.50f
        val pivotY = h * 0.24f
        canvas.rotate(-20f, pivotX, pivotY)

        val cols = 4
        val gap = w * 0.032f
        val tileW = (w * 1.24f - gap * (cols - 1)) / cols
        val tileH = tileW * 1.42f
        val startX = pivotX - (cols * tileW + (cols - 1) * gap) * 0.5f
        val pitchY = (tileH + gap).coerceAtLeast(10f)
        val baseSpeedPxPerSec = pitchY * 0.14f
        val minVisibleDy = if (useStyledStage) -h * 0.48f else -h * 0.64f
        val maxVisibleDy = if (useStyledStage) h * 0.68f else h * 0.64f
        val halfBound = 0.5f * (tileW + tileH)

        val slotCount = bookIds.size
        // Feather tall rotated cover tiles smoothly over 0.36h..0.585h using a quintic C2 curve in both Light & Dark
        val fadeStartScreenY = h * if (useStyledStage) 0.36f else 0.34f
        val fadeEndScreenY = h * if (useStyledStage) 0.585f else 0.55f
        val fadeSpan = (fadeEndScreenY - fadeStartScreenY).coerceAtLeast(1f)
        val maxTileAlpha = if (useStyledStage) {
            if (isLight) 0.96f else 0.94f
        } else if (isLight) {
            0.98f
        } else {
            0.92f
        }
        // Keep cover-to-slot mapping 100% invariant to transient tile cache misses/loads:
        // index parity pools over the STABLE full `bookIds` list so adding or evicting 1 cover
        // NEVER changes `pool.size` / `stagger` and NEVER reshuffles the other 47 covers on Tab 0!
        // Reuse per-path scratch arrays to avoid per-frame array allocations at 37fps.
        val bookCount = bookIds.size
        val slotBmps: Array<Bitmap?> = when {
            scratch != null -> {
                if (scratch.slotBmpsScratch.size < bookCount) {
                    arrayOfNulls<Bitmap>(bookCount).also { scratch.slotBmpsScratch = it }
                } else {
                    scratch.slotBmpsScratch
                }
            }
            useCompactTiles -> {
                if (swSlotBmpsScratch.size < bookCount) {
                    arrayOfNulls<Bitmap>(bookCount).also { swSlotBmpsScratch = it }
                } else {
                    swSlotBmpsScratch
                }
            }
            else -> {
                if (hwSlotBmpsScratch.size < bookCount) {
                    arrayOfNulls<Bitmap>(bookCount).also { hwSlotBmpsScratch = it }
                } else {
                    hwSlotBmpsScratch
                }
            }
        }
        var anyLoaded = false
        for (i in 0 until bookCount) {
            val loaded = CoverAssetCache.getWaterfallSharpTile(bookIds[i])
            if (loaded != null && !loaded.isRecycled) {
                slotBmps[i] = loaded
                anyLoaded = true
            } else {
                slotBmps[i] = null
            }
        }
        if (!anyLoaded) {
            bitmapPaint.colorFilter = null
            canvas.restoreToCount(saveCount)
            return
        }
        val useParityPools = bookCount >= 4
        val evenPoolCount = if (useParityPools) (bookCount + 1) / 2 else 0
        val oddPoolCount = if (useParityPools) bookCount / 2 else 0
        val evenIdxPool: IntArray = when {
            !useParityPools -> IntArray(0)
            scratch != null -> {
                if (scratch.evenIdxPoolScratch.size < evenPoolCount) {
                    IntArray(evenPoolCount) { it * 2 }.also { scratch.evenIdxPoolScratch = it }
                } else {
                    scratch.evenIdxPoolScratch
                }
            }
            useCompactTiles -> {
                if (swEvenIdxPoolScratch.size < evenPoolCount) {
                    IntArray(evenPoolCount) { it * 2 }.also { swEvenIdxPoolScratch = it }
                } else {
                    swEvenIdxPoolScratch
                }
            }
            else -> {
                if (hwEvenIdxPoolScratch.size < evenPoolCount) {
                    IntArray(evenPoolCount) { it * 2 }.also { hwEvenIdxPoolScratch = it }
                } else {
                    hwEvenIdxPoolScratch
                }
            }
        }
        val oddIdxPool: IntArray = when {
            !useParityPools -> IntArray(0)
            scratch != null -> {
                if (scratch.oddIdxPoolScratch.size < oddPoolCount) {
                    IntArray(oddPoolCount) { it * 2 + 1 }.also { scratch.oddIdxPoolScratch = it }
                } else {
                    scratch.oddIdxPoolScratch
                }
            }
            useCompactTiles -> {
                if (swOddIdxPoolScratch.size < oddPoolCount) {
                    IntArray(oddPoolCount) { it * 2 + 1 }.also { swOddIdxPoolScratch = it }
                } else {
                    swOddIdxPoolScratch
                }
            }
            else -> {
                if (hwOddIdxPoolScratch.size < oddPoolCount) {
                    IntArray(oddPoolCount) { it * 2 + 1 }.also { hwOddIdxPoolScratch = it }
                } else {
                    hwOddIdxPoolScratch
                }
            }
        }

        // Include 1 extra left/right column for -20° tilt coverage down to 0.705h without empty corner gaps.
        val colStart = if (useStyledStage) -1 else 0
        val colEnd = if (useStyledStage) cols else (cols - 1)
        var totalEvenCols = 0
        var totalOddCols = 0
        for (c in colStart..colEnd) {
            if ((c and 1) == 0) totalEvenCols++ else totalOddCols++
        }
        var seenEvenCols = 0
        var seenOddCols = 0

        for (col in colStart..colEnd) {
            val colX = startX + col * (tileW + gap)
            val tileCenterOffsetX = (colX + tileW * 0.5f) - pivotX
            val evenCol = (col and 1) == 0
            val dir = if (evenCol) 1f else -1f
            val speedMult = if (evenCol) 1.0f else 0.85f
            val colOffsetPx = col * pitchY * 0.37f
            val scrollPx = flowTimeSeconds * baseSpeedPxPerSec * speedMult * dir + colOffsetPx
            val parityOrder = if (evenCol) seenEvenCols++ else seenOddCols++
            val parityTotal = (if (evenCol) totalEvenCols else totalOddCols).coerceAtLeast(1)

            val minRow = kotlin.math.floor((minVisibleDy - scrollPx) / pitchY).toInt() - 1
            val maxRow = kotlin.math.ceil((maxVisibleDy - scrollPx) / pitchY).toInt() + 1

            for (row in minRow..maxRow) {
                val y = pivotY + row * pitchY + scrollPx
                if (y + tileH < pivotY + minVisibleDy || y > pivotY + maxVisibleDy) continue

                val tileCenterOffsetY = (y + tileH * 0.5f) - pivotY
                val screenCenterX = pivotX + tileCenterOffsetX * 0.9396926f + tileCenterOffsetY * 0.34202015f
                if (screenCenterX + halfBound < 0f || screenCenterX - halfBound > w) continue
                val screenCenterY = pivotY + tileCenterOffsetX * (-0.34202015f) + tileCenterOffsetY * 0.9396926f
                if (screenCenterY + halfBound < 0f || screenCenterY >= fadeEndScreenY) continue

                val t = ((screenCenterY - fadeStartScreenY) / fadeSpan).coerceIn(0f, 1f)
                val smoothFade = if (useStyledStage) {
                    1f - t * t * t * (10f + t * (-15f + 6f * t))
                } else {
                    1f - t * t * (3f - 2f * t)
                }
                val tileAlpha = (smoothFade * maxTileAlpha * 255f).roundToInt().coerceIn(0, 255)
                if (tileAlpha <= 2) continue

                var resolvedSlot = -1
                if (useParityPools) {
                    val pool = if (evenCol) evenIdxPool else oddIdxPool
                    val poolSize = if (evenCol) evenPoolCount else oddPoolCount
                    val stagger = (poolSize * parityOrder) / parityTotal
                    val basePos = Math.floorMod(row + stagger, poolSize)
                    val primarySlot = pool[basePos]
                    if (slotBmps[primarySlot] != null) {
                        resolvedSlot = primarySlot
                    } else {
                        for (step in 1 until poolSize) {
                            val cand = pool[(basePos + step) % poolSize]
                            if (slotBmps[cand] != null) {
                                resolvedSlot = cand
                                break
                            }
                        }
                    }
                }
                if (resolvedSlot < 0) {
                    val baseIdx = Math.floorMod(col * 2 + row, bookIds.size)
                    for (step in bookIds.indices) {
                        val cand = (baseIdx + step) % bookIds.size
                        if (slotBmps[cand] != null) {
                            resolvedSlot = cand
                            break
                        }
                    }
                }
                if (resolvedSlot < 0) continue
                val resolvedBookId = bookIds[resolvedSlot]
                val bmp = slotBmps[resolvedSlot] ?: continue
                val drawBmp = if (gradientLutEntry != null) {
                    getOrBakeWaterfallGradientTile(resolvedBookId, bmp, gradientLutEntry)
                } else {
                    bmp
                }

                bitmapPaint.alpha = tileAlpha
                dstRectF.set(colX, y, colX + tileW, y + tileH)
                canvas.drawBitmap(drawBmp, null, dstRectF, bitmapPaint)
            }
        }
        bitmapPaint.colorFilter = null
        canvas.restoreToCount(saveCount)

        if (skipScrimOverlay || useStyledStage) return

        // 浅色/深色主题调优纵向对比度曲线（底部 S 型丝滑溶入背景色，彻底消除生硬色带）
        val scrimPaint = if (useCompactTiles) swScrimPaint else hwScrimPaint
        var gradient = if (useCompactTiles) cachedSwScrimShader else cachedHwScrimShader
        val cacheHit = if (useCompactTiles) {
            gradient != null &&
                cachedSwScrimIsLight == isLight &&
                cachedSwScrimBottomPx == bottomPx &&
                cachedSwScrimBgArgb == bgArgb &&
                cachedSwScrimWashArgb == washSeedArgb
        } else {
            gradient != null &&
                cachedHwScrimIsLight == isLight &&
                cachedHwScrimBottomPx == bottomPx &&
                cachedHwScrimBgArgb == bgArgb &&
                cachedHwScrimWashArgb == washSeedArgb
        }
        if (!cacheHit) {
            val colors = if (isLight) {
                val dimBase = Color(0xFF0E121B)
                intArrayOf(
                    dimBase.copy(alpha = 0.03f).toArgb(),
                    dimBase.copy(alpha = 0.05f).toArgb(),
                    dimBase.copy(alpha = 0.05f).toArgb(),
                    dimBase.copy(alpha = 0.04f).toArgb(),
                    bgColor.copy(alpha = 0.72f).toArgb(),
                    bgArgb,
                )
            } else {
                intArrayOf(
                    bgColor.copy(alpha = 0.28f).toArgb(),
                    0x00000000,
                    bgColor.copy(alpha = 0.20f).toArgb(),
                    bgColor.copy(alpha = 0.64f).toArgb(),
                    bgColor.copy(alpha = 0.93f).toArgb(),
                    bgArgb,
                )
            }
            gradient = AndroidLinearGradient(
                0f,
                0f,
                0f,
                waterfallBottomY,
                colors,
                waterfallScrimStops,
                AndroidShader.TileMode.CLAMP,
            )
            if (useCompactTiles) {
                cachedSwScrimIsLight = isLight
                cachedSwScrimBottomPx = bottomPx
                cachedSwScrimBgArgb = bgArgb
                cachedSwScrimWashArgb = washSeedArgb
                cachedSwScrimShader = gradient
            } else {
                cachedHwScrimIsLight = isLight
                cachedHwScrimBottomPx = bottomPx
                cachedHwScrimBgArgb = bgArgb
                cachedHwScrimWashArgb = washSeedArgb
                cachedHwScrimShader = gradient
            }
        }
        scrimPaint.shader = gradient
        canvas.drawRect(0f, 0f, w, waterfallBottomY + 2f, scrimPaint)
    }

    internal fun evictWaterfallGradientCaches() {
        waterfallGradientTileCache.evictAll()
        waterfallGradientLutCache.clear()
    }

    internal fun invalidateWaterfallGradientTilesForBook(bookId: String) {
        val bookToken = "|$bookId|"
        for (k in waterfallGradientTileCache.snapshot().keys) {
            if (k.contains(bookToken)) {
                waterfallGradientTileCache.remove(k)
            }
        }
    }

    internal fun prebakeActiveGradientTile(bookId: String, sharpTile: Bitmap) {
        activeWaterfallGradientLut?.let { activeLut ->
            getOrBakeWaterfallGradientTile(bookId, sharpTile, activeLut)
        }
    }
}

private val AMBIENT_LAMP_OUTER_STOPS = floatArrayOf(0.15f, 0.85f)
private val AMBIENT_LAMP_INNER_STOPS = floatArrayOf(0.1f, 0.9f)
private val AMBIENT_LAMP_SCREEN_XFERMODE = PorterDuffXfermode(PorterDuff.Mode.SCREEN)

/**
 * 环绕式圆角矩形双色温氛围灯修饰符（360° Perimeter Ambilight）：
 * 采用 GPU 加速的圆角矩形高斯模糊光场（BlurMaskFilter + LinearGradient），
 * 使用 `ModifierNodeElement` 缓存 Paint / BlurMaskFilter / LinearGradient，零逐帧对象分配，
 * 让组件的左、右、上、下四周边缘以及四个圆角均匀散发氛围光，并支持向下延展柔光照亮底部 Dock 栏。
 */
fun Modifier.ambientLamp(
    color: Color,
    isLight: Boolean,
    radiusDp: Dp,
    centerOffsetFraction: Offset = Offset.Zero,
    secondaryColor: Color = color,
    verticalReachMultiplier: Float = 1.0f,
): Modifier = this then AmbientLampElement(
    color = color,
    isLight = isLight,
    radiusDp = radiusDp,
    centerOffsetFraction = centerOffsetFraction,
    secondaryColor = secondaryColor,
    verticalReachMultiplier = verticalReachMultiplier,
)

private data class AmbientLampElement(
    val color: Color,
    val isLight: Boolean,
    val radiusDp: Dp,
    val centerOffsetFraction: Offset,
    val secondaryColor: Color,
    val verticalReachMultiplier: Float,
) : ModifierNodeElement<AmbientLampNode>() {
    override fun create(): AmbientLampNode = AmbientLampNode(
        color = color,
        isLight = isLight,
        radiusDp = radiusDp,
        centerOffsetFraction = centerOffsetFraction,
        secondaryColor = secondaryColor,
        verticalReachMultiplier = verticalReachMultiplier,
    )

    override fun update(node: AmbientLampNode) {
        node.updateParams(
            color = color,
            isLight = isLight,
            radiusDp = radiusDp,
            centerOffsetFraction = centerOffsetFraction,
            secondaryColor = secondaryColor,
            verticalReachMultiplier = verticalReachMultiplier,
        )
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "ambientLamp"
        properties["color"] = color
        properties["isLight"] = isLight
        properties["radiusDp"] = radiusDp
        properties["verticalReachMultiplier"] = verticalReachMultiplier
    }
}

private class AmbientLampNode(
    private var color: Color,
    private var isLight: Boolean,
    private var radiusDp: Dp,
    private var centerOffsetFraction: Offset,
    private var secondaryColor: Color,
    private var verticalReachMultiplier: Float,
) : Modifier.Node(), DrawModifierNode {

    private val outerPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.FILL
    }
    private val innerPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.FILL
    }
    private val outerColors = IntArray(2)
    private val innerColors = IntArray(2)

    private var cachedDensity = -1f
    private var cachedWidth = -1f
    private var cachedHeight = -1f
    private var cachedIsLight = false
    private var cachedColorArgb = 0
    private var cachedSecondaryArgb = 0
    private var cachedReach = -1f
    private var glowLayer: GraphicsLayer? = null
    private var layerRecorded = false

    override fun onDetach() {
        glowLayer?.let { layer ->
            layer.compositingStrategy = LayerCompositingStrategy.Auto
            requireGraphicsContext().releaseGraphicsLayer(layer)
        }
        glowLayer = null
        layerRecorded = false
        super.onDetach()
    }

    fun updateParams(
        color: Color,
        isLight: Boolean,
        radiusDp: Dp,
        centerOffsetFraction: Offset,
        secondaryColor: Color,
        verticalReachMultiplier: Float,
    ) {
        if (this.color != color ||
            this.isLight != isLight ||
            this.radiusDp != radiusDp ||
            this.centerOffsetFraction != centerOffsetFraction ||
            this.secondaryColor != secondaryColor ||
            this.verticalReachMultiplier != verticalReachMultiplier
        ) {
            this.color = color
            this.isLight = isLight
            this.radiusDp = radiusDp
            this.centerOffsetFraction = centerOffsetFraction
            this.secondaryColor = secondaryColor
            this.verticalReachMultiplier = verticalReachMultiplier
            layerRecorded = false
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        val w = size.width
        val h = size.height
        val wPx = w.roundToInt()
        val hPx = h.roundToInt()
        // 在日夜切换截屏的软件画布（!isHardwareAccelerated）上跳过昂贵的 CPU BlurMaskFilter，使截屏耗时从 ~100ms 降至 <1ms
        if (wPx > 1 && hPx > 1 && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            val densityVal = density
            val cornerPx = 24.dp.toPx()
            val extraBottomPx = ((verticalReachMultiplier - 1f).coerceAtLeast(0f) * 68.dp.toPx())
            val extraBottomIntPx = extraBottomPx.roundToInt().coerceAtLeast(0)
            val spreadInner = 3.dp.toPx()
            val spreadOuter = 10.dp.toPx()
            val padIntPx = 64.dp.roundToPx().coerceAtLeast(1)
            val padPx = padIntPx.toFloat()

            val c1Argb = color.toArgb()
            val c2Argb = secondaryColor.toArgb()
            val needsRecord = !layerRecorded ||
                glowLayer == null ||
                cachedDensity != densityVal ||
                cachedWidth != w ||
                cachedHeight != h ||
                cachedIsLight != isLight ||
                cachedColorArgb != c1Argb ||
                cachedSecondaryArgb != c2Argb ||
                cachedReach != verticalReachMultiplier

            val layer = glowLayer ?: requireGraphicsContext().createGraphicsLayer().also {
                glowLayer = it
            }
            if (needsRecord) {
                if (cachedDensity != densityVal) {
                    cachedDensity = densityVal
                    outerPaint.maskFilter = BlurMaskFilter(50.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                    innerPaint.maskFilter = BlurMaskFilter(28.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                }
                cachedWidth = w
                cachedHeight = h
                cachedIsLight = isLight
                cachedColorArgb = c1Argb
                cachedSecondaryArgb = c2Argb
                cachedReach = verticalReachMultiplier

                val innerAlpha = if (isLight) 0.28f else 0.36f
                val outerAlpha = if (isLight) 0.16f else 0.24f
                outerColors[0] = color.copy(alpha = outerAlpha).toArgb()
                outerColors[1] = secondaryColor.copy(alpha = outerAlpha).toArgb()
                innerColors[0] = color.copy(alpha = innerAlpha).toArgb()
                innerColors[1] = secondaryColor.copy(alpha = innerAlpha).toArgb()

                outerPaint.shader = AndroidLinearGradient(
                    -spreadOuter,
                    0f,
                    w + spreadOuter,
                    h + extraBottomPx,
                    outerColors,
                    AMBIENT_LAMP_OUTER_STOPS,
                    AndroidShader.TileMode.CLAMP,
                )
                innerPaint.shader = AndroidLinearGradient(
                    0f,
                    0f,
                    w,
                    h,
                    innerColors,
                    AMBIENT_LAMP_INNER_STOPS,
                    AndroidShader.TileMode.CLAMP,
                )
                val xfermode = if (!isLight) AMBIENT_LAMP_SCREEN_XFERMODE else null
                outerPaint.xfermode = xfermode
                innerPaint.xfermode = xfermode

                layer.compositingStrategy = LayerCompositingStrategy.Offscreen
                layer.blendMode = if (!isLight) BlendMode.Screen else BlendMode.SrcOver
                val layerSize = IntSize(
                    width = (wPx + padIntPx * 2).coerceAtLeast(1),
                    height = (hPx + padIntPx * 2 + extraBottomIntPx).coerceAtLeast(1),
                )
                layer.record(size = layerSize) {
                    translate(left = padPx, top = padPx) {
                        drawIntoCanvas { canvas ->
                            val nc = canvas.nativeCanvas
                            // 1) 外层远场漫射光环
                            nc.drawRoundRect(
                                -spreadOuter,
                                -spreadOuter * 0.85f,
                                w + spreadOuter,
                                h + spreadOuter + extraBottomPx,
                                cornerPx + spreadOuter,
                                cornerPx + spreadOuter,
                                outerPaint,
                            )

                            // 2) 内层贴边环绕氛围光
                            nc.drawRoundRect(
                                -spreadInner,
                                -spreadInner * 0.8f,
                                w + spreadInner,
                                h + spreadInner + extraBottomPx * 0.35f,
                                cornerPx + spreadInner,
                                cornerPx + spreadInner,
                                innerPaint,
                            )
                        }
                    }
                }
                layerRecorded = true
            }
            translate(left = -padPx, top = -padPx) {
                drawLayer(layer)
            }
        }
        drawContent()
    }
}
