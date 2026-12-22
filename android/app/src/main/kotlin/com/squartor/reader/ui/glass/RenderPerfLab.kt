package com.squartor.reader.ui.glass

import android.content.Context
import android.view.Choreographer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.roundToInt

/**
 * 临时「渲染与性能实验室」实验配置：
 * 集中管理性能与视觉 A/B 开关，支持持久化（方便冷启动对比），待最终定稿后迁入正式设置或移除。
 */
enum class LabWaterfallMode(val label: String, val desc: String) {
    Dynamic("动态", "现有流动封面瀑布流（静止时持续重绘）"),
    Static("静态", "保留氛围封面瀑布流但不漂移，静止 0 重绘"),
    Off("关闭", "纯色极简底色，彻底零瀑布流开销"),
}

enum class LabHeroCardRenderMode(val label: String, val desc: String) {
    FullLiquidRefraction("完整折射", "两张在读大卡保持完整 Vitro 实时折射"),
    FastFrostedBlit("极速毛玻璃", "大卡用单次硬件毛玻璃贴图（0 AGSL 着色器），Dock/顶栏保持液态折射"),
    TintedTranslucent("轻透主题卡", "大卡用 0 模糊柔和半透主题卡，极限流畅"),
}

enum class LabPreBlurResolution(val scale: Float, val label: String, val desc: String) {
    Half("0.5x 锐利", 0.5f, "1/2 分辨率硬件预模糊，细节更锐利"),
    Third("0.35x 极速", 0.35f, "1/3 分辨率单趟图集模糊，像素量再砍半（冲 185Hz 推荐）"),
    ;
    constructor(label: String, scale: Float, desc: String) : this(scale, label, desc)
}

object RenderPerfLabState {
    private const val PREFS_NAME = "squartor_render_perf_lab_v1"
    private var initialized = false

    var showFpsHud by mutableStateOf(false)
        private set

    /** P1a: 共享预模糊分辨率档位（0.5x 锐利 / 0.35x 185Hz 极速） */
    var preBlurResolution by mutableStateOf(LabPreBlurResolution.Third)
        private set

    /** P1d: 液态玻璃/毛玻璃模式下点击切 Tab 是否抬起底部折射放大液泡（纯净质感与省电模式始终关闭） */
    var tapLiftsDockDroplet by mutableStateOf(true)
        private set

    /** P2: 在读页背景瀑布流模式（动态 / 静态 / 关闭） */
    var waterfallMode by mutableStateOf(LabWaterfallMode.Dynamic)
        private set

    /** P3: 在读页两张大卡片的液态玻璃分级渲染策略 */
    var heroCardMode by mutableStateOf(LabHeroCardRenderMode.FullLiquidRefraction)
        private set

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        showFpsHud = prefs.getBoolean("show_fps_hud", false)
        preBlurResolution = LabPreBlurResolution.entries.getOrElse(
            prefs.getInt("pre_blur_resolution", LabPreBlurResolution.Third.ordinal),
        ) { LabPreBlurResolution.Third }
        tapLiftsDockDroplet = prefs.getBoolean("tap_lifts_dock_droplet_v2", true)
        waterfallMode = LabWaterfallMode.entries.getOrElse(
            prefs.getInt("waterfall_mode", LabWaterfallMode.Dynamic.ordinal),
        ) { LabWaterfallMode.Dynamic }
        heroCardMode = LabHeroCardRenderMode.entries.getOrElse(
            prefs.getInt("hero_card_mode", LabHeroCardRenderMode.FullLiquidRefraction.ordinal),
        ) { LabHeroCardRenderMode.FullLiquidRefraction }
    }

    /** Off-main-thread startup initializer: reads SharedPreferences on Dispatchers.IO, updates Compose states on Main. */
    suspend fun initOffMainThread(context: Context) {
        if (initialized) return
        val appCtx = context.applicationContext
        val loaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val fps = prefs.getBoolean("show_fps_hud", false)
            val res = LabPreBlurResolution.entries.getOrElse(
                prefs.getInt("pre_blur_resolution", LabPreBlurResolution.Third.ordinal),
            ) { LabPreBlurResolution.Third }
            val tap = prefs.getBoolean("tap_lifts_dock_droplet_v2", true)
            val wf = LabWaterfallMode.entries.getOrElse(
                prefs.getInt("waterfall_mode", LabWaterfallMode.Dynamic.ordinal),
            ) { LabWaterfallMode.Dynamic }
            val hc = LabHeroCardRenderMode.entries.getOrElse(
                prefs.getInt("hero_card_mode", LabHeroCardRenderMode.FullLiquidRefraction.ordinal),
            ) { LabHeroCardRenderMode.FullLiquidRefraction }
            arrayOf<Any>(fps, res, tap, wf, hc)
        }
        if (initialized) return
        initialized = true
        showFpsHud = loaded[0] as Boolean
        preBlurResolution = loaded[1] as LabPreBlurResolution
        tapLiftsDockDroplet = loaded[2] as Boolean
        waterfallMode = loaded[3] as LabWaterfallMode
        heroCardMode = loaded[4] as LabHeroCardRenderMode
    }

    private fun save(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("show_fps_hud", showFpsHud)
            .putInt("pre_blur_resolution", preBlurResolution.ordinal)
            .putBoolean("tap_lifts_dock_droplet_v2", tapLiftsDockDroplet)
            .putInt("waterfall_mode", waterfallMode.ordinal)
            .putInt("hero_card_mode", heroCardMode.ordinal)
            .apply()
    }

    fun updateShowFpsHud(context: Context, enabled: Boolean) {
        showFpsHud = enabled
        save(context)
    }

    fun updatePreBlurResolution(context: Context, res: LabPreBlurResolution) {
        preBlurResolution = res
        save(context)
    }

    fun updateTapLiftsDockDroplet(context: Context, enabled: Boolean) {
        tapLiftsDockDroplet = enabled
        save(context)
    }

    fun updateWaterfallMode(context: Context, mode: LabWaterfallMode) {
        waterfallMode = mode
        save(context)
    }

    fun updateHeroCardMode(context: Context, mode: LabHeroCardRenderMode) {
        heroCardMode = mode
        save(context)
    }

    fun applyRecommendedSmoothPreset(context: Context) {
        preBlurResolution = LabPreBlurResolution.Third
        tapLiftsDockDroplet = true
        waterfallMode = LabWaterfallMode.Static
        heroCardMode = LabHeroCardRenderMode.FastFrostedBlit
        save(context)
    }

    fun resetToBaseline(context: Context) {
        preBlurResolution = LabPreBlurResolution.Half
        tapLiftsDockDroplet = true
        waterfallMode = LabWaterfallMode.Dynamic
        heroCardMode = LabHeroCardRenderMode.FullLiquidRefraction
        save(context)
    }
}

/**
 * 轻量级实时 FPS / 帧间隔悬浮条（基于 Choreographer，每 350ms 刷新一次文本，不拦截触摸）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RenderPerfFpsHudOverlay(
    modifier: Modifier = Modifier,
) {
    if (!RenderPerfLabState.showFpsHud) return
    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    var displayFps by remember { mutableIntStateOf(0) }
    var displayMaxMs by remember { mutableDoubleStateOf(0.0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val choreographer = Choreographer.getInstance()
        var lastFrameNs = 0L
        var windowStartNs = 0L
        var frameCount = 0
        var maxDeltaNs = 0L
        var active = false
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!active) return
                if (lastFrameNs != 0L) {
                    val delta = frameTimeNanos - lastFrameNs
                    if (delta in 1L..500_000_000L) {
                        frameCount++
                        if (delta > maxDeltaNs) maxDeltaNs = delta
                    }
                } else {
                    windowStartNs = frameTimeNanos
                }
                lastFrameNs = frameTimeNanos
                val elapsed = frameTimeNanos - windowStartNs
                if (elapsed >= 350_000_000L && frameCount > 0) {
                    val fps = (frameCount * 1_000_000_000.0 / elapsed).roundToInt().coerceAtMost(240)
                    displayFps = fps
                    displayMaxMs = maxDeltaNs / 1_000_000.0
                    frameCount = 0
                    maxDeltaNs = 0L
                    windowStartNs = frameTimeNanos
                }
                choreographer.postFrameCallback(this)
            }
        }
        fun startLoop() {
            if (active) return
            active = true
            lastFrameNs = 0L
            windowStartNs = 0L
            frameCount = 0
            maxDeltaNs = 0L
            choreographer.postFrameCallback(callback)
        }
        fun stopLoop() {
            if (!active) return
            active = false
            choreographer.removeFrameCallback(callback)
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> startLoop()
                Lifecycle.Event.ON_PAUSE -> stopLoop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            startLoop()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stopLoop()
        }
    }

    val statusColor = when {
        displayFps >= 130 -> Color(0xFF34D399)
        displayFps >= 85 -> Color(0xFFFBBF24)
        else -> Color(0xFFF87171)
    }
    val maxMsText = String.format(java.util.Locale.US, "%.1fms", displayMaxMs)

    Box(
        modifier = modifier
            .clearAndSetSemantics {}
            .padding(top = topInset + 52.dp)
            .background(Color.Black.copy(alpha = 0.72f), CircleShape)
            .border(0.6.dp, statusColor.copy(alpha = 0.65f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 2.5.dp),
    ) {
        Text(
            text = "${displayFps} FPS · max $maxMsText",
            color = statusColor,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
        )
    }
}
