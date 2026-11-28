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

    /** P1: 液态玻璃滑块 > 0% 时启用硬件共享预模糊（Vitro 内降为 1 次采样/像素） */
    var liquidSharedPreBlur by mutableStateOf(true)
        private set

    /** P1a: 共享预模糊分辨率档位（0.5x 锐利 / 0.35x 185Hz 极速） */
    var preBlurResolution by mutableStateOf(LabPreBlurResolution.Third)
        private set

    /** P1b: 书架 / 统计 / 设置等静止页仅用单图集烘焙顶/底窄带，跳过中间 ~70% 内容区 */
    var dualBandPreBlurOnLists by mutableStateOf(true)
        private set

    /** P1c: 展开大弹窗（系列/阅读器信息卡/目录/Aa）与书架筛选条使用零 FBO 重建极速玻璃贴图 + 静态背景一次冻结 */
    var fastModalSheetBlit by mutableStateOf(true)
        private set

    /** P1d: 液态玻璃/毛玻璃模式下点击切 Tab 是否抬起底部折射放大液泡（纯净质感与省电模式始终关闭） */
    var tapLiftsDockDroplet by mutableStateOf(true)
        private set

    /** P1e: 二阶段真折射 + 真融桥合批 AGSL 液态玻璃（Vitro 光学同源，单 Pass 含曲面像素折射/融桥/高光/投影，可随时切回原版 Vitro 做 A/B 对照） */
    var singlePassAgslGlass by mutableStateOf(true)
        private set

    /** P2: 在读页背景瀑布流模式（动态 / 静态 / 关闭） */
    var waterfallMode by mutableStateOf(LabWaterfallMode.Dynamic)
        private set

    /** P3: 在读页两张大卡片的液态玻璃分级渲染策略 */
    var heroCardMode by mutableStateOf(LabHeroCardRenderMode.FullLiquidRefraction)
        private set

    /** 纯净质感（普通材质）优化：大卡 84% 柔透融主题淡彩 + 继续阅读主题强调色按钮 */
    var cleanMinimalCardPolish by mutableStateOf(true)
        private set

    /** 列表页（在读/书架/设置）底部 iOS 26 内容渐隐开关 */
    var listBottomScrollFade by mutableStateOf(true)
        private set

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        showFpsHud = prefs.getBoolean("show_fps_hud", false)
        liquidSharedPreBlur = prefs.getBoolean("liquid_shared_pre_blur", true)
        preBlurResolution = LabPreBlurResolution.entries.getOrElse(
            prefs.getInt("pre_blur_resolution", LabPreBlurResolution.Third.ordinal),
        ) { LabPreBlurResolution.Third }
        dualBandPreBlurOnLists = prefs.getBoolean("dual_band_pre_blur", true)
        fastModalSheetBlit = prefs.getBoolean("fast_modal_sheet_blit", true)
        tapLiftsDockDroplet = prefs.getBoolean("tap_lifts_dock_droplet_v2", true)
        singlePassAgslGlass = prefs.getBoolean("true_refraction_agsl_glass_v3", true)
        waterfallMode = LabWaterfallMode.entries.getOrElse(
            prefs.getInt("waterfall_mode", LabWaterfallMode.Dynamic.ordinal),
        ) { LabWaterfallMode.Dynamic }
        heroCardMode = LabHeroCardRenderMode.entries.getOrElse(
            prefs.getInt("hero_card_mode", LabHeroCardRenderMode.FullLiquidRefraction.ordinal),
        ) { LabHeroCardRenderMode.FullLiquidRefraction }
        cleanMinimalCardPolish = prefs.getBoolean("clean_minimal_card_polish", true)
        listBottomScrollFade = prefs.getBoolean("list_bottom_scroll_fade", true)
    }

    private fun save(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("show_fps_hud", showFpsHud)
            .putBoolean("liquid_shared_pre_blur", liquidSharedPreBlur)
            .putInt("pre_blur_resolution", preBlurResolution.ordinal)
            .putBoolean("dual_band_pre_blur", dualBandPreBlurOnLists)
            .putBoolean("fast_modal_sheet_blit", fastModalSheetBlit)
            .putBoolean("tap_lifts_dock_droplet_v2", tapLiftsDockDroplet)
            .putBoolean("true_refraction_agsl_glass_v3", singlePassAgslGlass)
            .putInt("waterfall_mode", waterfallMode.ordinal)
            .putInt("hero_card_mode", heroCardMode.ordinal)
            .putBoolean("clean_minimal_card_polish", cleanMinimalCardPolish)
            .putBoolean("list_bottom_scroll_fade", listBottomScrollFade)
            .apply()
    }

    fun updateShowFpsHud(context: Context, enabled: Boolean) {
        showFpsHud = enabled
        save(context)
    }

    fun updateLiquidSharedPreBlur(context: Context, enabled: Boolean) {
        liquidSharedPreBlur = enabled
        save(context)
    }

    fun updatePreBlurResolution(context: Context, res: LabPreBlurResolution) {
        preBlurResolution = res
        save(context)
    }

    fun updateDualBandPreBlurOnLists(context: Context, enabled: Boolean) {
        dualBandPreBlurOnLists = enabled
        save(context)
    }

    fun updateFastModalSheetBlit(context: Context, enabled: Boolean) {
        fastModalSheetBlit = enabled
        save(context)
    }

    fun updateTapLiftsDockDroplet(context: Context, enabled: Boolean) {
        tapLiftsDockDroplet = enabled
        save(context)
    }

    fun updateSinglePassAgslGlass(context: Context, enabled: Boolean) {
        singlePassAgslGlass = enabled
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

    fun updateCleanMinimalCardPolish(context: Context, enabled: Boolean) {
        cleanMinimalCardPolish = enabled
        save(context)
    }

    fun updateListBottomScrollFade(context: Context, enabled: Boolean) {
        listBottomScrollFade = enabled
        save(context)
    }

    fun applyRecommendedSmoothPreset(context: Context) {
        liquidSharedPreBlur = true
        preBlurResolution = LabPreBlurResolution.Third
        dualBandPreBlurOnLists = true
        fastModalSheetBlit = true
        tapLiftsDockDroplet = true
        singlePassAgslGlass = true
        waterfallMode = LabWaterfallMode.Static
        heroCardMode = LabHeroCardRenderMode.FastFrostedBlit
        cleanMinimalCardPolish = true
        listBottomScrollFade = true
        save(context)
    }

    fun resetToBaseline(context: Context) {
        liquidSharedPreBlur = false
        preBlurResolution = LabPreBlurResolution.Half
        dualBandPreBlurOnLists = false
        fastModalSheetBlit = false
        tapLiftsDockDroplet = true
        singlePassAgslGlass = false
        waterfallMode = LabWaterfallMode.Dynamic
        heroCardMode = LabHeroCardRenderMode.FullLiquidRefraction
        cleanMinimalCardPolish = false
        listBottomScrollFade = true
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

    DisposableEffect(Unit) {
        val choreographer = Choreographer.getInstance()
        var lastFrameNs = 0L
        var windowStartNs = 0L
        var frameCount = 0
        var maxDeltaNs = 0L
        var active = true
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
        choreographer.postFrameCallback(callback)
        onDispose {
            active = false
            choreographer.removeFrameCallback(callback)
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
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}
