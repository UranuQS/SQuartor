package com.squartor.reader.ui.glass

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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

    private const val KEY_SHOW_FPS_HUD = "show_fps_hud"
    private const val KEY_PRE_BLUR_RESOLUTION = "pre_blur_resolution"
    private const val KEY_TAP_LIFTS_DOCK_DROPLET = "tap_lifts_dock_droplet_v2"
    private const val KEY_WATERFALL_MODE = "waterfall_mode"
    private const val KEY_HERO_CARD_MODE = "hero_card_mode"

    private fun save(context: Context, touchedKeys: Set<String> = emptySet(), nowMillis: Long = System.currentTimeMillis()) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .putBoolean(KEY_SHOW_FPS_HUD, showFpsHud)
            .putInt(KEY_PRE_BLUR_RESOLUTION, preBlurResolution.ordinal)
            .putBoolean(KEY_TAP_LIFTS_DOCK_DROPLET, tapLiftsDockDroplet)
            .putInt(KEY_WATERFALL_MODE, waterfallMode.ordinal)
            .putInt(KEY_HERO_CARD_MODE, heroCardMode.ordinal)
        for (k in touchedKeys) {
            editor.putLong("ts_$k", nowMillis.coerceAtLeast(1L))
        }
        editor.apply()
    }

    fun exportCloudSyncJson(context: Context): org.json.JSONObject {
        init(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val tsObj = org.json.JSONObject()
        listOf(
            KEY_SHOW_FPS_HUD,
            KEY_PRE_BLUR_RESOLUTION,
            KEY_TAP_LIFTS_DOCK_DROPLET,
            KEY_WATERFALL_MODE,
            KEY_HERO_CARD_MODE,
        ).forEach { key ->
            val ts = prefs.getLong("ts_$key", 0L)
            if (ts > 0L) tsObj.put(key, ts)
        }
        return org.json.JSONObject().apply {
            put(KEY_SHOW_FPS_HUD, showFpsHud)
            put(KEY_PRE_BLUR_RESOLUTION, preBlurResolution.name)
            put(KEY_TAP_LIFTS_DOCK_DROPLET, tapLiftsDockDroplet)
            put(KEY_WATERFALL_MODE, waterfallMode.name)
            put(KEY_HERO_CARD_MODE, heroCardMode.name)
            if (tsObj.length() > 0) put("fieldTimestamps", tsObj)
        }
    }

    fun importCloudSyncJson(
        context: Context,
        obj: org.json.JSONObject?,
        overwriteAll: Boolean = false,
    ): Boolean {
        if (obj == null || obj.length() == 0) return false
        init(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val remoteTsObj = obj.optJSONObject("fieldTimestamps")
        val editor = prefs.edit()
        var changed = false

        fun shouldTake(key: String): Boolean {
            if (overwriteAll) return true
            val localTs = prefs.getLong("ts_$key", 0L)
            val remoteTs = remoteTsObj?.optLong(key, 0L) ?: 0L
            return localTs <= 0L || (remoteTs > 0L && remoteTs > localTs)
        }

        fun recordTs(key: String) {
            val remoteTs = remoteTsObj?.optLong(key, 0L) ?: 0L
            if (remoteTs > 0L) editor.putLong("ts_$key", remoteTs)
        }

        if (obj.has(KEY_SHOW_FPS_HUD) && !obj.isNull(KEY_SHOW_FPS_HUD) && shouldTake(KEY_SHOW_FPS_HUD)) {
            val next = obj.optBoolean(KEY_SHOW_FPS_HUD, showFpsHud)
            if (next != showFpsHud) {
                showFpsHud = next
                changed = true
            }
            editor.putBoolean(KEY_SHOW_FPS_HUD, next)
            recordTs(KEY_SHOW_FPS_HUD)
        }
        if (obj.has(KEY_PRE_BLUR_RESOLUTION) && !obj.isNull(KEY_PRE_BLUR_RESOLUTION) && shouldTake(KEY_PRE_BLUR_RESOLUTION)) {
            val name = obj.optString(KEY_PRE_BLUR_RESOLUTION, "")
            val next = LabPreBlurResolution.entries.firstOrNull { it.name == name } ?: preBlurResolution
            if (next != preBlurResolution) {
                preBlurResolution = next
                changed = true
            }
            editor.putInt(KEY_PRE_BLUR_RESOLUTION, next.ordinal)
            recordTs(KEY_PRE_BLUR_RESOLUTION)
        }
        if (obj.has(KEY_TAP_LIFTS_DOCK_DROPLET) && !obj.isNull(KEY_TAP_LIFTS_DOCK_DROPLET) && shouldTake(KEY_TAP_LIFTS_DOCK_DROPLET)) {
            val next = obj.optBoolean(KEY_TAP_LIFTS_DOCK_DROPLET, tapLiftsDockDroplet)
            if (next != tapLiftsDockDroplet) {
                tapLiftsDockDroplet = next
                changed = true
            }
            editor.putBoolean(KEY_TAP_LIFTS_DOCK_DROPLET, next)
            recordTs(KEY_TAP_LIFTS_DOCK_DROPLET)
        }
        if (obj.has(KEY_WATERFALL_MODE) && !obj.isNull(KEY_WATERFALL_MODE) && shouldTake(KEY_WATERFALL_MODE)) {
            val name = obj.optString(KEY_WATERFALL_MODE, "")
            val next = LabWaterfallMode.entries.firstOrNull { it.name == name } ?: waterfallMode
            if (next != waterfallMode) {
                waterfallMode = next
                changed = true
            }
            editor.putInt(KEY_WATERFALL_MODE, next.ordinal)
            recordTs(KEY_WATERFALL_MODE)
        }
        if (obj.has(KEY_HERO_CARD_MODE) && !obj.isNull(KEY_HERO_CARD_MODE) && shouldTake(KEY_HERO_CARD_MODE)) {
            val name = obj.optString(KEY_HERO_CARD_MODE, "")
            val next = LabHeroCardRenderMode.entries.firstOrNull { it.name == name } ?: heroCardMode
            if (next != heroCardMode) {
                heroCardMode = next
                changed = true
            }
            editor.putInt(KEY_HERO_CARD_MODE, next.ordinal)
            recordTs(KEY_HERO_CARD_MODE)
        }
        editor.apply()
        return changed
    }

    fun updateShowFpsHud(context: Context, enabled: Boolean) {
        showFpsHud = enabled
        save(context, setOf(KEY_SHOW_FPS_HUD))
    }

    fun updatePreBlurResolution(context: Context, res: LabPreBlurResolution) {
        preBlurResolution = res
        save(context, setOf(KEY_PRE_BLUR_RESOLUTION))
    }

    fun updateTapLiftsDockDroplet(context: Context, enabled: Boolean) {
        tapLiftsDockDroplet = enabled
        save(context, setOf(KEY_TAP_LIFTS_DOCK_DROPLET))
    }

    fun updateWaterfallMode(context: Context, mode: LabWaterfallMode) {
        waterfallMode = mode
        save(context, setOf(KEY_WATERFALL_MODE))
    }

    fun updateHeroCardMode(context: Context, mode: LabHeroCardRenderMode) {
        heroCardMode = mode
        save(context, setOf(KEY_HERO_CARD_MODE))
    }

    fun applyRecommendedSmoothPreset(context: Context) {
        preBlurResolution = LabPreBlurResolution.Third
        tapLiftsDockDroplet = true
        waterfallMode = LabWaterfallMode.Static
        heroCardMode = LabHeroCardRenderMode.FastFrostedBlit
        save(
            context,
            setOf(KEY_PRE_BLUR_RESOLUTION, KEY_TAP_LIFTS_DOCK_DROPLET, KEY_WATERFALL_MODE, KEY_HERO_CARD_MODE),
        )
    }

    fun resetToBaseline(context: Context) {
        preBlurResolution = LabPreBlurResolution.Half
        tapLiftsDockDroplet = true
        waterfallMode = LabWaterfallMode.Dynamic
        heroCardMode = LabHeroCardRenderMode.FullLiquidRefraction
        save(
            context,
            setOf(KEY_PRE_BLUR_RESOLUTION, KEY_TAP_LIFTS_DOCK_DROPLET, KEY_WATERFALL_MODE, KEY_HERO_CARD_MODE),
        )
    }
}

/**
 * Normalizes `BatteryManager.BATTERY_PROPERTY_CURRENT_NOW` across Android OEM kernels:
 * Qualcomm/Snapdragon devices report µA (e.g. -480000), while some kernels report mA (-480).
 * Returns absolute microamps, or `0L` when the reading is unavailable / invalid.
 */
internal fun normalizeBatteryCurrentMicroAmps(rawCurrent: Int): Long {
    if (rawCurrent == Int.MIN_VALUE || rawCurrent == 0) return 0L
    val mag = abs(rawCurrent.toLong())
    return if (mag < 10_000L) mag * 1_000L else mag
}

/**
 * Computes instantaneous battery rail power draw in watts (`|I| * V`) from normalized microamps
 * and raw voltage (auto-normalizing V, mV from `EXTRA_VOLTAGE`, or µV from sysfs `voltage_now`).
 * Returns `null` if out of realistic handset range (`0.05W..65W`).
 */
internal fun computeBatteryPowerWatts(currentMicroAmps: Long, rawVoltage: Int): Double? {
    if (currentMicroAmps <= 0L) return null
    val voltageMv = when {
        rawVoltage in 1..99 -> rawVoltage * 1_000
        rawVoltage in 2_000..15_000 -> rawVoltage
        rawVoltage in 2_000_000..15_000_000 -> rawVoltage / 1_000
        else -> 3_850
    }
    val watts = (currentMicroAmps.toDouble() / 1_000_000.0) * (voltageMv.toDouble() / 1_000.0)
    return watts.takeIf { it in 0.05..65.0 }
}

internal fun formatPowerHudBadge(watts: Double, isCharging: Boolean): String {
    val num = if (watts < 10.0) {
        String.format(java.util.Locale.US, "%.2fW", watts)
    } else {
        String.format(java.util.Locale.US, "%.1fW", watts)
    }
    return if (isCharging) "⚡$num" else num
}

internal data class RootTelemetrySample(
    val currentMicroAmps: Long,
    val voltageRaw: Int,
    val isCharging: Boolean,
    val gpuBusyPercent: Int?,
    val gpuClockMhz: Int?,
)

internal fun parseRootTelemetryLine(line: String): RootTelemetrySample? {
    if (!line.startsWith("SQ ")) return null
    val parts = line.substring(3).split('|')
    if (parts.size < 5) return null
    val rawCurrent = parts[0].trim().toIntOrNull() ?: 0
    val microAmps = normalizeBatteryCurrentMicroAmps(rawCurrent)
    val rawVolt = parts[1].trim().toIntOrNull() ?: -1
    val statusText = parts[2].trim()
    val isCharging = statusText.equals("Charging", ignoreCase = true) ||
        statusText.equals("Full", ignoreCase = true)
    val gpuBusyField = parts[3].trim()
    val gpuBusyPct = if (gpuBusyField.isNotEmpty()) {
        val tokens = gpuBusyField.split(' ', '\t').filter { it.isNotEmpty() }
        val busy = tokens.getOrNull(0)?.trimEnd('%')?.toLongOrNull()
        val total = tokens.getOrNull(1)?.toLongOrNull()
        when {
            busy != null && total != null && total > 0L ->
                ((busy * 100.0) / total).roundToInt().coerceIn(0, 100)
            busy != null ->
                busy.toInt().coerceIn(0, 100)
            else -> null
        }
    } else {
        null
    }
    val gpuClockMhz = parts[4].trim().toIntOrNull()?.takeIf { it > 0 }
    return RootTelemetrySample(
        currentMicroAmps = microAmps,
        voltageRaw = rawVolt,
        isCharging = isCharging,
        gpuBusyPercent = gpuBusyPct,
        gpuClockMhz = gpuClockMhz,
    )
}

internal fun parseProcSelfStatCpuTicks(statContent: String): Long? {
    val closeParen = statContent.lastIndexOf(')')
    if (closeParen < 0 || closeParen + 2 >= statContent.length) return null
    val fields = statContent.substring(closeParen + 2).trim().split(' ')
    if (fields.size <= 12) return null
    val utime = fields[11].toLongOrNull() ?: return null
    val stime = fields[12].toLongOrNull() ?: return null
    return (utime + stime).coerceAtLeast(0L)
}

internal fun computeProcessCpuPercent(
    prevTicks: Long,
    curTicks: Long,
    deltaWallMs: Long,
    ticksPerSec: Long = 100L,
): Int? {
    if (deltaWallMs < 50L || curTicks < prevTicks || ticksPerSec <= 0L) return null
    val cpuSec = (curTicks - prevTicks).toDouble() / ticksPerSec.toDouble()
    val wallSec = deltaWallMs.toDouble() / 1000.0
    return ((cpuSec / wallSec) * 100.0).roundToInt().coerceIn(0, 999)
}

internal fun formatPerfHudSummary(
    fps: Int,
    maxMs: Double,
    powerBadge: String?,
    gpuBusyPct: Int?,
    gpuClockMhz: Int?,
    cpuPct: Int?,
): String {
    val maxMsText = String.format(java.util.Locale.US, "%.1fms", maxMs)
    return buildString(64) {
        append(fps)
        append(" FPS · max ")
        append(maxMsText)
        if (powerBadge != null) {
            append(" · ")
            append(powerBadge)
        }
        if (gpuBusyPct != null) {
            append(" · GPU ")
            append(gpuBusyPct)
            append('%')
            if (gpuClockMhz != null) {
                append('@')
                append(gpuClockMhz)
                append('M')
            }
        }
        if (cpuPct != null) {
            append(" · CPU ")
            append(cpuPct)
            append('%')
        }
    }
}

/**
 * Single persistent `su` shell session for zero-fork sysfs power & Adreno GPU telemetry:
 * uses shell built-in `read`/`printf` (0 child forks per tick) and tears down immediately
 * on pause or HUD disable. Fails silently on non-root or ungranted KernelSU installs.
 */
private class PersistentRootTelemetrySession private constructor(
    private val process: Process,
    private val writer: BufferedWriter,
    private val reader: BufferedReader,
) {
    suspend fun sampleOnce(timeoutMs: Long = 700L): RootTelemetrySample? {
        if (!process.isAlive) return null
        return runCatching {
            writer.write(ROOT_PROBE_SCRIPT)
            writer.newLine()
            writer.flush()
            val deadlineMs = SystemClock.elapsedRealtime() + timeoutMs
            while (!reader.ready()) {
                if (!process.isAlive || SystemClock.elapsedRealtime() >= deadlineMs) {
                    return@runCatching null
                }
                delay(15L)
            }
            var guard = 0
            while (guard++ < 8) {
                if (!reader.ready()) {
                    val waitDeadline = minOf(deadlineMs, SystemClock.elapsedRealtime() + 120L)
                    while (!reader.ready() && process.isAlive && SystemClock.elapsedRealtime() < waitDeadline) {
                        delay(10L)
                    }
                    if (!reader.ready()) break
                }
                val line = reader.readLine() ?: return@runCatching null
                if (line.startsWith("SQ ")) {
                    return@runCatching parseRootTelemetryLine(line)
                }
            }
            null
        }.getOrNull()
    }

    fun close() {
        runCatching {
            writer.write("exit\n")
            writer.flush()
        }
        runCatching { writer.close() }
        runCatching { reader.close() }
        runCatching { process.destroy() }
    }

    companion object {
        private const val ROOT_PROBE_SCRIPT =
            "read -r c </sys/class/power_supply/battery/current_now 2>/dev/null || c=0; " +
                "read -r v </sys/class/power_supply/battery/voltage_now 2>/dev/null || v=0; " +
                "read -r s </sys/class/power_supply/battery/status 2>/dev/null || s=; " +
                "read -r g </sys/class/kgsl/kgsl-3d0/gpubusy 2>/dev/null || read -r g </sys/class/kgsl/kgsl-3d0/gpu_busy_percentage 2>/dev/null || g=; " +
                "read -r f </sys/class/kgsl/kgsl-3d0/clock_mhz 2>/dev/null || f=0; " +
                "printf 'SQ %s|%s|%s|%s|%s\\n' \"\$c\" \"\$v\" \"\$s\" \"\$g\" \"\$f\""

        suspend fun tryOpen(): PersistentRootTelemetrySession? = runCatching {
            val proc = ProcessBuilder("su")
                .redirectErrorStream(false)
                .start()
            val w = BufferedWriter(OutputStreamWriter(proc.outputStream))
            val r = BufferedReader(InputStreamReader(proc.inputStream))
            val session = PersistentRootTelemetrySession(proc, w, r)
            // Verify root shell responds within timeout without blocking an IO thread indefinitely.
            val probe = session.sampleOnce(timeoutMs = 700L)
            if (probe != null) {
                session
            } else {
                session.close()
                null
            }
        }.getOrNull()
    }
}

/**
 * 轻量级实时 FPS / 帧间隔 / 整机电池实时功耗（Root 下自动升级常驻 `su` 零 fork 硬件轨 + Adreno GPU 负载/频率 + 本进程 CPU 占比）
 * 悬浮条：基于 Choreographer 每 350ms 刷新帧率，后台线程每 500ms 采样一次，零主线程阻塞、不拦截触摸。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RenderPerfFpsHudOverlay(
    modifier: Modifier = Modifier,
) {
    if (!RenderPerfLabState.showFpsHud) return
    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val appContext = LocalContext.current.applicationContext
    var displayFps by remember { mutableIntStateOf(0) }
    var displayMaxMs by remember { mutableDoubleStateOf(0.0) }
    var displayPowerBadge by remember { mutableStateOf<String?>(null) }
    var displayGpuBusyPct by remember { mutableStateOf<Int?>(null) }
    var displayGpuClockMhz by remember { mutableStateOf<Int?>(null) }
    var displayCpuPct by remember { mutableStateOf<Int?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, appContext) {
        if (isRobolectricRuntime()) return@LaunchedEffect
        val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val batteryIntentFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val clkTck = runCatching { Os.sysconf(OsConstants._SC_CLK_TCK) }.getOrDefault(100L).coerceAtLeast(1L)
        val procStatFile = File("/proc/self/stat")
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            withContext(Dispatchers.IO) {
                val recentWatts = DoubleArray(3)
                var sampleIdx = 0
                var sampleCount = 0
                var prevCpuTicks = -1L
                var prevCpuWallMs = 0L
                var rootSession: PersistentRootTelemetrySession? = withTimeoutOrNull(900L) {
                    PersistentRootTelemetrySession.tryOpen()
                }
                try {
                    while (isActive) {
                        val activeRoot = rootSession
                        val rootSample = if (activeRoot != null) {
                            val s = withTimeoutOrNull(700L) { activeRoot.sampleOnce() }
                            if (s == null) {
                                activeRoot.close()
                                rootSession = null
                            }
                            s
                        } else {
                            null
                        }

                        var watts: Double? = null
                        var isCharging = false
                        if (rootSample != null) {
                            watts = computeBatteryPowerWatts(rootSample.currentMicroAmps, rootSample.voltageRaw)
                            isCharging = rootSample.isCharging
                        }
                        if (watts == null && batteryManager != null) {
                            runCatching {
                                val rawCurrent = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
                                val microAmps = normalizeBatteryCurrentMicroAmps(rawCurrent)
                                val sticky = appContext.registerReceiver(null, batteryIntentFilter)
                                val rawVolt = sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
                                val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                                val plugged = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
                                isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                    status == BatteryManager.BATTERY_STATUS_FULL ||
                                    plugged != 0
                                watts = computeBatteryPowerWatts(microAmps, rawVolt)
                            }
                        }

                        val nextBadge = watts?.let { w ->
                            recentWatts[sampleIdx] = w
                            sampleIdx = (sampleIdx + 1) % recentWatts.size
                            if (sampleCount < recentWatts.size) sampleCount++
                            var sum = 0.0
                            for (i in 0 until sampleCount) sum += recentWatts[i]
                            formatPowerHudBadge(sum / sampleCount, isCharging)
                        }

                        val nowWallMs = SystemClock.elapsedRealtime()
                        val curTicks = runCatching { parseProcSelfStatCpuTicks(procStatFile.readText()) }.getOrNull()
                        val nextCpuPct = if (curTicks != null && prevCpuTicks >= 0L) {
                            computeProcessCpuPercent(
                                prevTicks = prevCpuTicks,
                                curTicks = curTicks,
                                deltaWallMs = nowWallMs - prevCpuWallMs,
                                ticksPerSec = clkTck,
                            )
                        } else {
                            null
                        }
                        if (curTicks != null) {
                            prevCpuTicks = curTicks
                            prevCpuWallMs = nowWallMs
                        }

                        val nextGpuBusy = rootSample?.gpuBusyPercent
                        val nextGpuClk = rootSample?.gpuClockMhz
                        withContext(Dispatchers.Main.immediate) {
                            if (nextBadge != null) displayPowerBadge = nextBadge
                            displayGpuBusyPct = nextGpuBusy
                            displayGpuClockMhz = nextGpuClk
                            if (nextCpuPct != null) displayCpuPct = nextCpuPct
                        }
                        delay(500L)
                    }
                } finally {
                    rootSession?.close()
                }
            }
        }
    }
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
    val hudText = formatPerfHudSummary(
        fps = displayFps,
        maxMs = displayMaxMs,
        powerBadge = displayPowerBadge,
        gpuBusyPct = displayGpuBusyPct,
        gpuClockMhz = displayGpuClockMhz,
        cpuPct = displayCpuPct,
    )
    val hasRichTelemetry = displayGpuBusyPct != null || displayCpuPct != null

    Box(
        modifier = modifier
            .clearAndSetSemantics {}
            .padding(top = topInset + 52.dp)
            .background(Color.Black.copy(alpha = 0.72f), CircleShape)
            .border(0.6.dp, statusColor.copy(alpha = 0.65f), CircleShape)
            .padding(horizontal = if (hasRichTelemetry) 8.dp else 9.dp, vertical = 2.5.dp),
    ) {
        Text(
            text = hudText,
            color = statusColor,
            fontSize = if (hasRichTelemetry) 9.5.sp else 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
        )
    }
}
