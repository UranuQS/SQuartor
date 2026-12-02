package com.squartor.reader.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.HeroMotionSpec
import com.squartor.reader.R
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val SQUARTOR_GITHUB_REPO_URL = "https://github.com/UranuQS/SQuartor"
private const val SQUARTOR_GITHUB_ISSUES_URL = "https://github.com/UranuQS/SQuartor/issues"
private const val SQUARTOR_GITHUB_RELEASES_URL = "https://github.com/UranuQS/SQuartor/releases"
private const val SQUARTOR_GITHUB_API_LATEST_RELEASE = "https://api.github.com/repos/UranuQS/SQuartor/releases/latest"
private const val SQUARTOR_GITHUB_API_RELEASES = "https://api.github.com/repos/UranuQS/SQuartor/releases?per_page=8"

@Immutable
internal data class AboutReleaseEntry(
    val version: String,
    val title: String,
    val date: String,
    val notes: String,
    val htmlUrl: String = SQUARTOR_GITHUB_RELEASES_URL,
)

@Immutable
private data class AboutUpdateCheckResult(
    val latestVersion: String?,
    val hasUpdate: Boolean,
    val publishedDate: String,
    val releaseNotes: String,
    val releaseUrl: String,
    val errorMessage: String? = null,
)

@Immutable
private data class AboutOpenSourceLib(
    val name: String,
    val version: String,
    val license: String,
    val description: String,
    val url: String,
)

private enum class UpdatePillState {
    Idle,
    Checking,
    UpToDate,
}

private enum class AboutChildPage {
    Changelog,
    LogsAndConfig,
    Licenses,
}

private val BuiltInReleaseNotes = listOf(
    AboutReleaseEntry(
        version = "v1.1.2",
        title = "液态玻璃体验与交互精修",
        date = "2026-12",
        notes = "### 体验升级\n" +
            "- **关于页焕新**：轻景深樱花光幕搭配居中品牌抬头与极简分组液态玻璃卡，修复入场暗角闪现\n" +
            "- **容器动画可打断**：设置页卡片切换支持中途秒速打断与无缝重入\n" +
            "- **阅读器体验精修**：恢复全部阅读器 HUD 悬浮键原生果冻拖拽与弹性回弹，新增纸页擦除过渡\n" +
            "- **细节与稳定性**：修复已读进度持久化、书架统计及多处渲染边界问题",
    ),
    AboutReleaseEntry(
        version = "v1.1.1",
        title = "源文件自愈与漫画目录定位",
        date = "2026-11",
        notes = "- 支持已移动/重命名外链书籍按 SHA-256 自动重定位与缺失恢复页\n" +
            "- 漫画/PDF 缩略图目录新增右侧可拖拽快速滚动条与实时页码胶囊\n" +
            "- 首次启动增加所有文件访问权限引导，统一书架在读/未读计数口径",
    ),
    AboutReleaseEntry(
        version = "v1.1.0",
        title = "多格式藏书与漫画阅读增强",
        date = "2026-11",
        notes = "- 支持 EPUB / FXL 固定版式 / CBZ / PDF / MOBI / TXT 本地解析\n" +
            "- 新增漫画 AGSL 实时超分着色器与系列合集书架分组\n" +
            "- 完善 WebDAV 云同步、离线听书语音引擎与阅读统计模块",
    ),
    AboutReleaseEntry(
        version = "v1.0.0",
        title = "SQuartor 首个正式版本",
        date = "2026-11",
        notes = "- 基于 Jetpack Compose + Vitro 构建原生本地阅读器\n" +
            "- 首发液态光学、磨砂玻璃与纯净极简三种材质体系\n" +
            "- 支持自定义字体导入、书签批注与多主题日夜配色",
    ),
)

private val OpenSourceLibraries = listOf(
    AboutOpenSourceLib(
        name = "Jetpack Compose",
        version = "BOM 2026.09.00",
        license = "Apache-2.0",
        description = "Material 3 现代声明式 UI 与动画框架",
        url = "https://developer.android.com/jetpack/compose",
    ),
    AboutOpenSourceLib(
        name = "Vitro",
        version = "0.1.0",
        license = "Apache-2.0",
        description = "实时折射与弹性交互液态玻璃组件引擎",
        url = "https://github.com/itshedimisawi/vitro",
    ),
    AboutOpenSourceLib(
        name = "Backdrop",
        version = "2.0.1",
        license = "Apache-2.0",
        description = "高效离屏图层捕获与动态背景采样管线",
        url = "https://github.com/Kyant0/AndroidLiquidGlass",
    ),
    AboutOpenSourceLib(
        name = "Kotlinx Coroutines",
        version = "1.10.1",
        license = "Apache-2.0",
        description = "结构化并发、异步解码与后台同步调度",
        url = "https://github.com/Kotlin/kotlinx.coroutines",
    ),
    AboutOpenSourceLib(
        name = "jsoup",
        version = "1.18.3",
        license = "MIT",
        description = "EPUB XHTML 章节解析与富文本清洗",
        url = "https://jsoup.org/",
    ),
    AboutOpenSourceLib(
        name = "AndroidX Core & Activity",
        version = "1.15.0",
        license = "Apache-2.0",
        description = "SAF 文档树授权、系统窗口适配与生命周期管理",
        url = "https://developer.android.com/jetpack/androidx",
    ),
    AboutOpenSourceLib(
        name = "Noto Sans SC",
        version = "Variable Font",
        license = "OFL-1.1",
        description = "默认内嵌可变字重无衬线中文字体",
        url = "https://fonts.google.com/noto/specimen/Noto+Sans+SC",
    ),
)

internal fun compareSemanticVersion(remote: String, local: String): Int {
    val rParts = remote.trim().removePrefix("v").removePrefix("V")
        .substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
    val lParts = local.trim().removePrefix("v").removePrefix("V")
        .substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
    val len = maxOf(rParts.size, lParts.size)
    for (i in 0 until len) {
        val rv = rParts.getOrElse(i) { 0 }
        val lv = lParts.getOrElse(i) { 0 }
        if (rv != lv) return rv.compareTo(lv)
    }
    return 0
}

private fun resolveAppVersionCode(context: Context): Long = runCatching {
    val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pkgInfo.longVersionCode
    } else {
        @Suppress("DEPRECATION")
        pkgInfo.versionCode.toLong()
    }
}.getOrDefault(1L)

private fun openExternalUrl(context: Context, url: String): Boolean = runCatching {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
    true
}.getOrDefault(false)

private fun fetchLatestGithubRelease(currentVersion: String): AboutUpdateCheckResult {
    return runCatching {
        val conn = (URL(SQUARTOR_GITHUB_API_LATEST_RELEASE).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "SQuartor-Android/$currentVersion")
        }
        try {
            val code = conn.responseCode
            if (code == 404) {
                return AboutUpdateCheckResult(
                    latestVersion = "v$currentVersion",
                    hasUpdate = false,
                    publishedDate = "",
                    releaseNotes = "仓库暂未发布公开 Release，当前已是最新开发版本。",
                    releaseUrl = SQUARTOR_GITHUB_RELEASES_URL,
                )
            }
            if (code !in 200..299) {
                return AboutUpdateCheckResult(
                    latestVersion = null,
                    hasUpdate = false,
                    publishedDate = "",
                    releaseNotes = "",
                    releaseUrl = SQUARTOR_GITHUB_RELEASES_URL,
                    errorMessage = "GitHub 接口返回状态码 $code，请稍后重试或直接在浏览器查看。",
                )
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").ifBlank { json.optString("name") }
            val notes = json.optString("body").trim().ifBlank { "本次发布未附带详细说明。" }
            val published = json.optString("published_at").take(10)
            val htmlUrl = json.optString("html_url").ifBlank { SQUARTOR_GITHUB_RELEASES_URL }
            val hasNew = tag.isNotBlank() && compareSemanticVersion(tag, currentVersion) > 0
            AboutUpdateCheckResult(
                latestVersion = tag.ifBlank { "v$currentVersion" },
                hasUpdate = hasNew,
                publishedDate = published,
                releaseNotes = notes,
                releaseUrl = htmlUrl,
            )
        } finally {
            conn.disconnect()
        }
    }.getOrElse { err ->
        AboutUpdateCheckResult(
            latestVersion = null,
            hasUpdate = false,
            publishedDate = "",
            releaseNotes = "",
            releaseUrl = SQUARTOR_GITHUB_RELEASES_URL,
            errorMessage = "无法连接 GitHub（${err.javaClass.simpleName}），请检查网络后重试。",
        )
    }
}

private fun fetchGithubReleaseHistory(currentVersion: String): List<AboutReleaseEntry>? {
    return runCatching {
        val conn = (URL(SQUARTOR_GITHUB_API_RELEASES).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6_000
            readTimeout = 6_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "SQuartor-Android/$currentVersion")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val tag = obj.optString("tag_name").ifBlank { continue }
                    val title = obj.optString("name").ifBlank { tag }
                    val date = obj.optString("published_at").take(10)
                    val notes = obj.optString("body").trim().ifBlank { "常规改进与问题修复。" }
                    val url = obj.optString("html_url").ifBlank { SQUARTOR_GITHUB_RELEASES_URL }
                    add(AboutReleaseEntry(version = tag, title = title, date = date, notes = notes, htmlUrl = url))
                }
            }.takeIf { it.isNotEmpty() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}

private fun buildDiagnosticReport(
    context: Context,
    versionName: String,
    versionCode: Long,
    surfaceMaterial: SurfaceMaterialMode,
    powerSave: Boolean,
    isLight: Boolean,
    bookCount: Int,
): String {
    val nowText = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        .withZone(ZoneId.systemDefault())
        .format(Instant.now())
    val dm = context.resources.displayMetrics
    val logTail = runCatching {
        val proc = ProcessBuilder("logcat", "-d", "-t", "220", "--pid=${Process.myPid()}")
            .redirectErrorStream(true)
            .start()
        val text = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readText() }
        proc.destroy()
        text.trim()
    }.getOrElse { "(logcat 不可用: ${it.message})" }

    return buildString {
        appendLine("========== SQuartor Diagnostic Report ==========")
        appendLine("Generated: $nowText")
        appendLine("App Version: $versionName (Build $versionCode)")
        appendLine("Package: ${context.packageName}")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
        appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Screen: ${dm.widthPixels}x${dm.heightPixels} @ density=${dm.density} (${dm.densityDpi}dpi)")
        appendLine("Appearance: ${if (isLight) "Light" else "Dark"} | Material=${surfaceMaterial.name} | PowerSave=$powerSave")
        appendLine("Library Books: $bookCount")
        appendLine()
        appendLine("---------- Recent Process Logcat (PID ${Process.myPid()}) ----------")
        appendLine(logTail.ifBlank { "(无进程日志输出)" })
    }
}

/**
 * 「关于 SQuartor」严格对齐 V2 方案 2 SVG：
 * - 上半 ~42% 呈现轻景深虚化（10.dp DoF）樱花插画光幕，C2 平滑渐隐融入设置页统一净底；
 * - 居中大图标（72.dp）+ SQuartor + 版本串 + 检查新版本胶囊；
 * - 下方 3 组 YumeBox 风格极简无图标分组玻璃卡（复用 HyperOsUnifiedGlassSheet，克制中性微光边，无紫红霓虹描边）；
 * - 全部内容严格收束在一屏内不可上下滑动，无底部版权行；
 * - 弹窗全部走无界 InWindowVitroBottomSheet + iOS 26 三段式顶栏。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AboutSubPage(
    palette: AppPalette,
    bookCount: Int = 0,
    onApplyImportedStyle: ((ReadingStyle) -> Unit)? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val style = LocalReadingStyle.current
    val useRealtimeBackdrop = !powerSave && surfaceMaterial.usesRealtimeBackdrop
    val canvasBg = iosSettingsCanvasBackground(palette)
    val heroPrimary = SettingsHeroTheme.primary
    val heroSecondary = SettingsHeroTheme.secondary
    val accentColor = SettingsHeroTheme.accent(palette.isLight, heroPrimary)
    val isLight = palette.isLight

    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    val aboutVersionName = remember(context) {
        com.squartor.reader.resolveAppVersionName(context)
    }
    val aboutVersionCode = remember(context) {
        resolveAppVersionCode(context)
    }
    val heroPainter = rememberSettingsHeroPainter(R.drawable.settings_hero)
    val materialPipelineLabel = when (surfaceMaterial) {
        SurfaceMaterialMode.liquidGlass -> "单趟 AGSL 液态光学"
        SurfaceMaterialMode.frostedGlass -> "原生预模糊磨砂"
        SurfaceMaterialMode.cleanMinimal -> "纯净极简渲染"
    }
    val materialShortLabel = when (surfaceMaterial) {
        SurfaceMaterialMode.liquidGlass -> "液态光学"
        SurfaceMaterialMode.frostedGlass -> "磨砂玻璃"
        SurfaceMaterialMode.cleanMinimal -> "纯净极简"
    }
    val brandTitle = remember(accentColor, palette.text) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = accentColor)) {
                append("SQ")
            }
            withStyle(SpanStyle(color = palette.text)) {
                append("uartor")
            }
        }
    }

    // Transient floating feedback capsule
    var feedbackBanner by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(feedbackBanner) {
        if (feedbackBanner != null) {
            delay(2500L)
            feedbackBanner = null
        }
    }

    // Inline Check-Update pill state (up-to-date morphs in-place; new release/error opens Sheet ①)
    var updatePillState by remember { mutableStateOf(UpdatePillState.Idle) }
    LaunchedEffect(updatePillState) {
        if (updatePillState == UpdatePillState.UpToDate) {
            delay(2400L)
            updatePillState = UpdatePillState.Idle
        }
    }

    // Child sub-pages driven by 100% BIT-FOR-BIT IDENTICAL Apple Card Container-Transform Hero
    // (Layer A live ios27GlassSurface shell + Layer B dual crossfade with originCardContentLayer & hidden origin card)
    val density = LocalDensity.current
    val hostView = LocalView.current
    val isRobolectric = remember { Build.FINGERPRINT.equals("robolectric", ignoreCase = true) }
    val suppressHeroCanopy = LocalSuppressAboutHeroCanopy.current
    val cardOriginCornerPx = with(density) { 22.dp.toPx() }
    val morphCardOriginShape = remember { RoundedCornerShape(22.dp) }
    val morphCornerShapesPool = remember { Array(49) { dp -> RoundedCornerShape(dp.dp) } }
    val screenCornerRadiusPx = remember(hostView, density) {
        val fallback = with(density) { 32.dp.toPx() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val insets = hostView.rootWindowInsets
            val r = insets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat()
            if (r != null && r > 4f) r else fallback
        } else {
            fallback
        }
    }
    val aboutCatalogGlassEnv = remember { SettingsCatalogGlassEnv() }
    val morphBackdropFill = remember(palette.isLight, palette.background) {
        if (palette.isLight) lerpColor(palette.background, Color(0xFF141820), 0.12f) else Color.Black
    }
    var aboutBoxWidthPx by remember { mutableIntStateOf(1) }
    var aboutBoxHeightPx by remember { mutableIntStateOf(1) }
    val aboutContentCoordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val cardCoordsMap = remember { HashMap<AboutChildPage, LayoutCoordinates>(3) }
    var activeChildPage by remember { mutableStateOf<AboutChildPage?>(null) }
    var retainedChildPage by remember { mutableStateOf<AboutChildPage?>(null) }
    var activeChildOriginRect by remember { mutableStateOf<Rect?>(null) }
    val childMorphAnim = remember { Animatable(0f) }
    var childMorphJob by remember { mutableStateOf<Job?>(null) }
    var isChildOpeningPreparing by remember { mutableStateOf(false) }
    var isChildClosingCapturing by remember { mutableStateOf(false) }
    var captureChildCardSlot by remember { mutableStateOf<AboutChildPage?>(null) }
    val originChildCardLayer = rememberGraphicsLayer()
    val originChildCardState = remember {
        object {
            var recorded = false
            var recordedSlot: AboutChildPage? = null
            var recordedSize = IntSize.Zero
        }
    }
    val childFrozenLayer = rememberGraphicsLayer()
    val childRecordedRef = remember { arrayOf<Any?>(null, IntSize.Zero) }
    val childMorphClipPath = remember { Path() }
    val aboutSinkClipPath = remember { Path() }

    fun resolveChildOriginRect(target: AboutChildPage?): Rect? {
        val slot = target ?: return null
        val cardCoords = cardCoordsMap[slot]?.takeIf { it.isAttached } ?: return null
        val contentCoords = aboutContentCoordsHolder[0]?.takeIf { it.isAttached } ?: return null
        // Measure strictly inside Z=0's unscaled local space (identical to SettingsScreen.resolveOriginRectInSettingsBox)
        // so Z=0's 0.945x shrink AND HyperOsUnifiedGlassSheet's jelly drag/press scale NEVER corrupt originRect!
        val rect = contentCoords.localBoundingBoxOf(cardCoords, clipBounds = false)
        return rect.takeIf { it.width >= 8f && it.height >= 8f }
    }

    fun smoothMorph01(v: Float): Float {
        val x = v.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    fun openChildPage(target: AboutChildPage) {
        childMorphJob?.cancel()
        val canReverseMidFlight = !isRobolectric &&
            retainedChildPage == target &&
            activeChildPage == null &&
            childMorphAnim.value > 0.01f &&
            childRecordedRef[0] == target &&
            activeChildOriginRect != null
        if (canReverseMidFlight) {
            isChildClosingCapturing = false
            isChildOpeningPreparing = false
            captureChildCardSlot = null
            activeChildPage = target
            childMorphJob = scope.launch {
                val startVel = maxOf(childMorphAnim.velocity, HeroMotionSpec.OPEN_X_INITIAL_VELOCITY)
                childMorphAnim.animateTo(
                    targetValue = 1f,
                    initialVelocity = startVel,
                    animationSpec = spring(
                        dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                        stiffness = HeroMotionSpec.OPEN_X_STIFFNESS,
                        visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                    ),
                )
                childRecordedRef[0] = null
            }
            return
        }
        isChildClosingCapturing = false
        childRecordedRef[0] = null
        originChildCardState.recorded = false
        originChildCardState.recordedSlot = target
        activeChildOriginRect = resolveChildOriginRect(target)
        retainedChildPage = target
        activeChildPage = target
        isChildOpeningPreparing = !isRobolectric && activeChildOriginRect != null
        captureChildCardSlot = if (!isRobolectric && activeChildOriginRect != null) target else null
        childMorphJob = scope.launch {
            if (isRobolectric || activeChildOriginRect == null) {
                isChildOpeningPreparing = false
                captureChildCardSlot = null
                childMorphAnim.snapTo(1f)
                return@launch
            }
            childMorphAnim.snapTo(0f)
            withFrameNanos { }
            if (!originChildCardState.recorded) {
                withFrameNanos { }
            }
            captureChildCardSlot = null
            isChildOpeningPreparing = false
            childMorphAnim.animateTo(
                targetValue = 1f,
                initialVelocity = HeroMotionSpec.OPEN_X_INITIAL_VELOCITY,
                animationSpec = spring(
                    dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                    stiffness = HeroMotionSpec.OPEN_X_STIFFNESS,
                    visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                ),
            )
            childRecordedRef[0] = null
        }
    }

    fun closeChildPage() {
        val closing = activeChildPage ?: retainedChildPage ?: return
        childMorphJob?.cancel()
        isChildOpeningPreparing = false
        resolveChildOriginRect(closing)?.let { activeChildOriginRect = it }
        if (isRobolectric || activeChildOriginRect == null) {
            isChildClosingCapturing = false
            activeChildPage = null
            retainedChildPage = null
            activeChildOriginRect = null
            captureChildCardSlot = null
            childRecordedRef[0] = null
            childMorphJob = scope.launch { childMorphAnim.snapTo(0f) }
            return
        }
        isChildClosingCapturing = childRecordedRef[0] != closing
        activeChildPage = null
        childMorphJob = scope.launch {
            val needRecaptureCard = !originChildCardState.recorded || originChildCardState.recordedSlot != closing
            if (needRecaptureCard || isChildClosingCapturing) {
                if (needRecaptureCard) {
                    captureChildCardSlot = closing
                }
                withFrameNanos { }
                if ((needRecaptureCard && !originChildCardState.recorded) ||
                    (isChildClosingCapturing && childRecordedRef[0] != closing)
                ) {
                    withFrameNanos { }
                }
                captureChildCardSlot = null
                isChildClosingCapturing = false
            }
            val startVel = minOf(childMorphAnim.velocity, HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY)
            childMorphAnim.animateTo(
                targetValue = 0f,
                initialVelocity = startVel,
                animationSpec = spring(
                    dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                    stiffness = 360f,
                    visibilityThreshold = 0.004f,
                ),
            )
            if (activeChildPage == null) {
                isChildClosingCapturing = false
                retainedChildPage = null
                activeChildOriginRect = null
                captureChildCardSlot = null
                childRecordedRef[0] = null
                originChildCardState.recorded = false
                originChildCardLayer.compositingStrategy = LayerCompositingStrategy.Auto
            }
        }
    }

    var updateSheetResult by remember { mutableStateOf<AboutUpdateCheckResult?>(null) }
    var changelogEntries by remember { mutableStateOf(BuiltInReleaseNotes) }
    var isFetchingChangelog by remember { mutableStateOf(false) }

    val hasNestedOverlay = activeChildPage != null || retainedChildPage != null || updateSheetResult != null
    BackHandler(enabled = hasNestedOverlay) {
        if (updateSheetResult != null) {
            updateSheetResult = null
        } else {
            closeChildPage()
        }
    }

    // SAF Launchers for Diagnostic Log Export & Settings JSON Export/Import
    val exportDiagnosticLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val report = buildDiagnosticReport(
                            context = context,
                            versionName = aboutVersionName,
                            versionCode = aboutVersionCode,
                            surfaceMaterial = surfaceMaterial,
                            powerSave = powerSave,
                            isLight = isLight,
                            bookCount = bookCount,
                        )
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(report.toByteArray(Charsets.UTF_8))
                        } ?: error("无法打开输出流")
                        true
                    }.getOrDefault(false)
                }
                feedbackBanner = if (ok) "诊断日志已导出" else "导出诊断日志失败"
            }
        }
    }

    val exportSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val payload = JSONObject().apply {
                            put("app", "SQuartor")
                            put("version", aboutVersionName)
                            put("exportedAt", Instant.now().toString())
                            put("style", style.toJson())
                        }.toString(2)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(payload.toByteArray(Charsets.UTF_8))
                        } ?: error("无法打开输出流")
                        true
                    }.getOrDefault(false)
                }
                feedbackBanner = if (ok) "设置配置已导出为 JSON" else "导出设置配置失败"
            }
        }
    }

    val importSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: return@runCatching null
                        val root = JSONObject(raw)
                        val styleJson = root.optJSONObject("style") ?: root
                        ReadingStyle.fromJson(styleJson)
                    }.getOrNull()
                }
                if (imported != null && onApplyImportedStyle != null) {
                    onApplyImportedStyle(imported)
                    feedbackBanner = "已导入并应用阅读与外观设置"
                } else {
                    feedbackBanner = "文件格式无效，请选择 SQuartor 导出的设置 JSON"
                }
            }
        }
    }

    // C2-continuous smootherstep dissolve mask so the 10.dp DoF sakura canopy melts seamlessly into canvasBg
    val dofDissolveMask = remember {
        val startFrac = 0.25f
        val endFrac = 0.99f
        val steps = 16
        val stops = Array(steps + 2) { idx ->
            when (idx) {
                0 -> 0f to Color.Black
                steps + 1 -> 1f to Color.Transparent
                else -> {
                    val u = (idx - 1).toFloat() / (steps - 1).toFloat()
                    val s = u * u * u * (u * (u * 6f - 15f) + 10f)
                    val pos = startFrac + (endFrac - startFrac) * u
                    pos to Color.Black.copy(alpha = (1f - s).coerceIn(0f, 1f))
                }
            }
        }
        Brush.verticalGradient(colorStops = stops)
    }

    // Single-bake GPU cache for the top 10.dp DoF sakura canopy (records ONCE, replays in ~0.04ms)
    val dofCacheLayer = rememberGraphicsLayer()
    val dofCacheKeyRef = remember { arrayOf<Any?>(null) }

    // Full-page opaque backdrop so InWindowVitroBottomSheet blurs & refracts the actual About cards cleanly
    val sheetPageBackdrop = rememberGlassBackdrop()
    val resolvedSheetBackdrop = if (useRealtimeBackdrop) sheetPageBackdrop else null

    val hiddenChildCardForMorph: AboutChildPage? = if (
        !isRobolectric &&
        retainedChildPage != null &&
        activeChildOriginRect != null &&
        captureChildCardSlot == null &&
        !isChildOpeningPreparing &&
        (childMorphAnim.value > 0.002f || activeChildPage != null)
    ) {
        retainedChildPage
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                if (sz.width > 0) aboutBoxWidthPx = sz.width
                if (sz.height > 0) aboutBoxHeightPx = sz.height
            }
            .drawBehind {
                if (retainedChildPage != null && childMorphAnim.value > 0.002f) {
                    drawRect(morphBackdropFill)
                }
            },
    ) {
        SettingsUnifiedGlassBackdropHost(
            palette = palette,
            heroPrimaryColor = heroPrimary,
            heroSecondaryColor = heroSecondary,
            intensityScale = if (useRealtimeBackdrop) 0.68f else 0.36f,
            useSharedSubPagePreBlur = true,
            drawAtmosphereBackground = !suppressHeroCanopy,
            catalogGlassEnv = aboutCatalogGlassEnv,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val t = childMorphAnim.value.coerceIn(0f, 1f)
                    if (retainedChildPage != null && t > 0.002f) {
                        val s = 1f - 0.055f * smoothMorph01(t)
                        scaleX = s
                        scaleY = s
                    } else {
                        scaleX = 1f
                        scaleY = 1f
                    }
                }
                .drawWithContent {
                    val t = childMorphAnim.value.coerceIn(0f, 1f)
                    val sinkCorner = if (retainedChildPage != null && t > 0.002f) {
                        (screenCornerRadiusPx * smoothMorph01((t / 0.30f).coerceIn(0f, 1f)))
                            .coerceIn(0f, minOf(size.width, size.height) * 0.25f)
                    } else {
                        0f
                    }
                    if (sinkCorner > 0.5f) {
                        aboutSinkClipPath.rewind()
                        aboutSinkClipPath.addRoundRect(
                            RoundRect(
                                left = 0f,
                                top = 0f,
                                right = size.width,
                                bottom = size.height,
                                cornerRadius = CornerRadius(sinkCorner, sinkCorner),
                            ),
                        )
                        clipPath(aboutSinkClipPath) {
                            this@drawWithContent.drawContent()
                        }
                    } else {
                        drawContent()
                    }
                }
                .then(if (useRealtimeBackdrop) Modifier.glassBackdrop(sheetPageBackdrop) else Modifier)
                .then(if (suppressHeroCanopy) Modifier else Modifier.background(canvasBg)),
        ) {
            val sharedBackdrop = LocalVitroBackdrop.current

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) aboutContentCoordsHolder[0] = coords
                    },
            ) {
            // Exact V2 Proposal 2 SVG top canopy ratio (~41% height, recognizable 10.dp DoF sakura artwork!)
            val canopyHeight = (maxHeight * 0.41f).coerceIn(270.dp, 360.dp)

            // ===== LAYER 0: TOP SOFT DEPTH-OF-FIELD SAKURA CANOPY (suppressed only during SettingsScreen one-shot capture!) =====
            if (!suppressHeroCanopy) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(canopyHeight)
                    .drawWithContent {
                        val w = size.width.toInt().coerceAtLeast(1)
                        val h = size.height.toInt().coerceAtLeast(1)
                        val key = Triple(w, h, isLight)
                        if (dofCacheKeyRef[0] != key) {
                            dofCacheLayer.record(size = IntSize(w, h)) {
                                this@drawWithContent.drawContent()
                            }
                            dofCacheKeyRef[0] = key
                        }
                        drawLayer(dofCacheLayer)
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            clip = true
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = dofDissolveMask,
                                blendMode = BlendMode.DstIn,
                            )
                        },
                ) {
                    Image(
                        painter = heroPainter,
                        contentDescription = "SQuartor 樱花景深光幕",
                        contentScale = ContentScale.Crop,
                        alignment = BiasAlignment(horizontalBias = 0.26f, verticalBias = -0.22f),
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(radius = 10.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle),
                    )
                    // Subtle atmospheric veil matching SVG feather2 (keeps white text crisp in Dark, airy in Light)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                if (isLight) {
                                    Color(0xFFFFF8FA).copy(alpha = 0.34f)
                                } else {
                                    Color(0xFF150E1B).copy(alpha = 0.54f)
                                },
                            ),
                    )
                }
            }
            }

            // ===== LAYER 1: SINGLE-SCREEN FIXED NON-SCROLLABLE CONTENT (EXACT V2 PROPOSAL 2 SVG) =====
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 18.dp,
                        end = 18.dp,
                        top = topInset + 38.dp,
                        bottom = bottomInset + 18.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.weight(0.28f))

                // Centered Ceremonial Hero Emblem + Wordmark + Version + Check-Update Pill
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .border(
                                width = 1.dp,
                                color = if (isLight) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.24f),
                                shape = RoundedCornerShape(20.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_squartor_about_icon),
                            contentDescription = "SQuartor 应用图标",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText(
                                        "SQuartor Version",
                                        "SQuartor v$aboutVersionName (Build $aboutVersionCode)",
                                    ),
                                )
                                feedbackBanner = "已复制版本信息 v$aboutVersionName (Build $aboutVersionCode)"
                            }
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = brandTitle,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.6).sp,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "$aboutVersionName · Build $aboutVersionCode · Vitro AGSL",
                            color = palette.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            style = TabularNumStyle,
                            maxLines = 1,
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Calm matte translucent Check-Update Pill (no flashy liquid-glass rim, matches V2 Proposal 2)
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .glassPressable(
                                onClick = {
                                    if (updatePillState == UpdatePillState.Checking) return@glassPressable
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    updatePillState = UpdatePillState.Checking
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            fetchLatestGithubRelease(aboutVersionName)
                                        }
                                        if (result.errorMessage == null && !result.hasUpdate) {
                                            updatePillState = UpdatePillState.UpToDate
                                        } else {
                                            updatePillState = UpdatePillState.Idle
                                            updateSheetResult = result
                                        }
                                    }
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = !isLight,
                            )
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = if (isLight) 0.14f else 0.22f))
                            .border(
                                width = 0.8.dp,
                                color = accentColor.copy(alpha = if (isLight) 0.30f else 0.42f),
                                shape = CircleShape,
                            )
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = updatePillState,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "aboutV2UpdatePill",
                        ) { state ->
                            when (state) {
                                UpdatePillState.Idle -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            tint = if (isLight) accentColor else Color(0xFFFFC2CD),
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "检查新版本",
                                            color = if (isLight) accentColor else Color(0xFFFFC2CD),
                                            style = opticalCenteredButtonTextStyle(12.5.sp, FontWeight.SemiBold),
                                            maxLines = 1,
                                        )
                                    }
                                }
                                UpdatePillState.Checking -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 1.8.dp,
                                            color = accentColor,
                                        )
                                        Text(
                                            text = "正在检查...",
                                            color = if (isLight) accentColor else Color(0xFFFFC2CD),
                                            style = opticalCenteredButtonTextStyle(12.sp, FontWeight.SemiBold),
                                            maxLines = 1,
                                        )
                                    }
                                }
                                UpdatePillState.UpToDate -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = if (isLight) accentColor else Color(0xFFFFC2CD),
                                            modifier = Modifier.size(13.5.dp),
                                        )
                                        Text(
                                            text = "已是最新",
                                            color = if (isLight) accentColor else Color(0xFFFFC2CD),
                                            style = opticalCenteredButtonTextStyle(12.sp, FontWeight.SemiBold),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(0.55f).heightIn(min = 18.dp))

                // ---- 3 Clean YumeBox-Style Grouped Glass Cards (HyperOsUnifiedGlassSheet -> calm neutral rim!) ----
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    // Group 1: 项目源码 / 版本更新日志 (calm matte YumeBox card + smooth 2D rubber-band drag)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) cardCoordsMap[AboutChildPage.Changelog] = coords
                            },
                    ) {
                    AboutMatteCard(
                        palette = palette,
                        heroAccentColor = heroPrimary,
                        cornerRadius = 22.dp,
                        interactiveDrag = true,
                        contentDrawModifier = if (captureChildCardSlot == AboutChildPage.Changelog) {
                            Modifier.drawWithContent {
                                val sz = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                if (sz.width > 0 && sz.height > 0) {
                                    originChildCardLayer.alpha = 1f
                                    originChildCardLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                    originChildCardLayer.record(size = sz) {
                                        this@drawWithContent.drawContent()
                                    }
                                    originChildCardState.recorded = true
                                    originChildCardState.recordedSlot = AboutChildPage.Changelog
                                    originChildCardState.recordedSize = sz
                                }
                                drawContent()
                            }
                        } else {
                            Modifier
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = if (hiddenChildCardForMorph == AboutChildPage.Changelog) 0f else 1f
                            },
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AboutCleanTextRow(
                                title = "项目源码",
                                palette = palette,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!openExternalUrl(context, SQUARTOR_GITHUB_REPO_URL)) {
                                        feedbackBanner = "无法打开浏览器"
                                    }
                                },
                            )
                            SettingsRowDivider(palette, startIndent = 18.dp, endIndent = 18.dp)
                            AboutCleanTextRow(
                                title = "版本更新日志",
                                palette = palette,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    openChildPage(AboutChildPage.Changelog)
                                    if (!isFetchingChangelog) {
                                        isFetchingChangelog = true
                                        scope.launch {
                                            val remote = withContext(Dispatchers.IO) {
                                                fetchGithubReleaseHistory(aboutVersionName)
                                            }
                                            if (!remote.isNullOrEmpty()) {
                                                changelogEntries = remote
                                            }
                                            isFetchingChangelog = false
                                        }
                                    }
                                },
                            )
                        }
                    }
                    }

                    // Group 2: 日志与配置 / 报告问题
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) cardCoordsMap[AboutChildPage.LogsAndConfig] = coords
                            },
                    ) {
                    AboutMatteCard(
                        palette = palette,
                        heroAccentColor = heroPrimary,
                        cornerRadius = 22.dp,
                        interactiveDrag = true,
                        contentDrawModifier = if (captureChildCardSlot == AboutChildPage.LogsAndConfig) {
                            Modifier.drawWithContent {
                                val sz = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                if (sz.width > 0 && sz.height > 0) {
                                    originChildCardLayer.alpha = 1f
                                    originChildCardLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                    originChildCardLayer.record(size = sz) {
                                        this@drawWithContent.drawContent()
                                    }
                                    originChildCardState.recorded = true
                                    originChildCardState.recordedSlot = AboutChildPage.LogsAndConfig
                                    originChildCardState.recordedSize = sz
                                }
                                drawContent()
                            }
                        } else {
                            Modifier
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = if (hiddenChildCardForMorph == AboutChildPage.LogsAndConfig) 0f else 1f
                            },
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AboutCleanTextRow(
                                title = "日志与配置",
                                palette = palette,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    openChildPage(AboutChildPage.LogsAndConfig)
                                },
                            )
                            SettingsRowDivider(palette, startIndent = 18.dp, endIndent = 18.dp)
                            AboutCleanTextRow(
                                title = "报告问题",
                                palette = palette,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!openExternalUrl(context, SQUARTOR_GITHUB_ISSUES_URL)) {
                                        feedbackBanner = "无法打开浏览器"
                                    }
                                },
                            )
                        }
                    }
                    }

                    // Group 3: 引用库 + Editorial About Block (exact V2 Proposal 2 SVG bottom card, NO © 2025 – 至今!)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) cardCoordsMap[AboutChildPage.Licenses] = coords
                            },
                    ) {
                    AboutMatteCard(
                        palette = palette,
                        heroAccentColor = heroPrimary,
                        cornerRadius = 22.dp,
                        interactiveDrag = true,
                        contentDrawModifier = if (captureChildCardSlot == AboutChildPage.Licenses) {
                            Modifier.drawWithContent {
                                val sz = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                if (sz.width > 0 && sz.height > 0) {
                                    originChildCardLayer.alpha = 1f
                                    originChildCardLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                    originChildCardLayer.record(size = sz) {
                                        this@drawWithContent.drawContent()
                                    }
                                    originChildCardState.recorded = true
                                    originChildCardState.recordedSlot = AboutChildPage.Licenses
                                    originChildCardState.recordedSize = sz
                                }
                                drawContent()
                            }
                        } else {
                            Modifier
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = if (hiddenChildCardForMorph == AboutChildPage.Licenses) 0f else 1f
                            },
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        openChildPage(AboutChildPage.Licenses)
                                    }
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "引用库",
                                        color = palette.text,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "查看本应用使用的所有第三方开源库",
                                        color = palette.muted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = palette.muted.copy(alpha = 0.65f),
                                    modifier = Modifier.size(19.dp),
                                )
                            }

                            SettingsRowDivider(palette, startIndent = 18.dp, endIndent = 18.dp)

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = "SQuartor",
                                    color = palette.text,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "基于 Jetpack Compose 与 Vitro 液态光学构建，专注本地 EPUB / PDF / 漫画的静谧阅读体验。",
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "字体 NotoSansSC-VF · $materialPipelineLabel",
                                    color = palette.muted.copy(alpha = 0.78f),
                                    fontSize = 11.sp,
                                    style = TabularNumStyle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    }
                }

                Spacer(modifier = Modifier.weight(0.25f))
            }

            // ===== LAYER 2: TOP-LEFT FLOATING INTERACTIVE LIQUID GLASS BACK ORB & TOAST =====
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 18.dp, top = topInset + 10.dp)
                    .size(44.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "返回"
                    }
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = palette,
                        style = style,
                        backdrop = sharedBackdrop,
                        disableVitroBackdrop = sharedBackdrop == null,
                        tintOverride = if (isLight) {
                            Color.White.copy(alpha = 0.56f)
                        } else {
                            Color(0xFF1A1420).copy(alpha = 0.52f)
                        },
                        showFloatingCapsuleChrome = true,
                        verticalOnly = false,
                        maxPullDp = 14.dp,
                        pressScaleTarget = 1.12f,
                        onClick = onBack,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = if (isLight) Color(0xFF1D1721) else Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        }

        // Soft dim scrim over Z=0 while Z=1 is expanding/collapsing (identical to SettingsScreen!)
        if (retainedChildPage != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val base = if (palette.isLight) 0.14f else 0.42f
                        val scrimAlpha = base * smoothMorph01(childMorphAnim.value.coerceIn(0f, 1f))
                        if (scrimAlpha > 0.002f) {
                            drawRect(Color.Black.copy(alpha = scrimAlpha))
                        }
                    },
            )
        }

        // =========================================================================
        // FULL-SCREEN SETTINGS-STYLE CHILD SUB-PAGES WITH 100% SETTINGS CARD CONTAINER-TRANSFORM PARITY
        // =========================================================================
        val accentPalette = rememberSettingsAccentPalette(palette)
        val badgeBg = accentColor.copy(alpha = if (isLight) 0.12f else 0.19f)
        val neutralTagBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.095f)

        val overlayChild = retainedChildPage
        if (overlayChild != null) {
            val freezeChildForMorph = !isRobolectric && (
                activeChildPage == null ||
                    isChildOpeningPreparing ||
                    childMorphAnim.isRunning ||
                    childMorphAnim.value < 0.996f
                )
            val originRect = activeChildOriginRect
            Box(modifier = Modifier.fillMaxSize()) {
                // Layer A: 100% opaque calm matte morph shell matching AboutMatteCard (ZERO bleed-through, ZERO AGSL glare!)
                if (freezeChildForMorph && originRect != null) {
                    val opaqueCardRgb = remember(isLight, heroPrimary, canvasBg) {
                        if (isLight) {
                            lerpColor(canvasBg, Color.White, 0.88f)
                        } else {
                            lerpColor(canvasBg, lerpColor(Color(0xFF1D181E), heroPrimary, 0.10f), 0.72f)
                        }
                    }
                    val cardRimColor = remember(isLight) {
                        if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.065f)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .layout { measurable, constraints ->
                                val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                                val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                                val t = childMorphAnim.value.coerceIn(0f, 1f)
                                val oLeft = originRect.left.coerceIn(0f, w)
                                val oTop = originRect.top.coerceIn(0f, h)
                                val oRight = originRect.right.coerceIn(oLeft + 8f, w)
                                val oBottom = originRect.bottom.coerceIn(oTop + 8f, h)
                                val curLeft = oLeft * (1f - t)
                                val curTop = oTop * (1f - t)
                                val curRight = oRight + (w - oRight) * t
                                val curBottom = oBottom + (h - oBottom) * t
                                val curW = (curRight - curLeft).roundToInt().coerceAtLeast(2)
                                val curH = (curBottom - curTop).roundToInt().coerceAtLeast(2)
                                val placeable = measurable.measure(Constraints.fixed(curW, curH))
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.place(curLeft.roundToInt(), curTop.roundToInt())
                                }
                            }
                            .graphicsLayer {
                                val hideForPrep = isChildOpeningPreparing && (captureChildCardSlot != null || !originChildCardState.recorded)
                                val t = childMorphAnim.value.coerceIn(0f, 1f)
                                val isClosingNow = activeChildPage == null
                                val subAlphaNow = if (!isClosingNow) {
                                    smoothMorph01(((t - 0.10f) / 0.30f).coerceIn(0f, 1f))
                                } else {
                                    smoothMorph01(((t - 0.30f) / 0.46f).coerceIn(0f, 1f))
                                }
                                alpha = if (hideForPrep || subAlphaNow >= 0.996f) 0f else 1f
                                val cornerDpInt = with(density) {
                                    (cardOriginCornerPx + (screenCornerRadiusPx - cardOriginCornerPx) * smoothMorph01(t))
                                        .toDp().value.roundToInt().coerceIn(0, 48)
                                }
                                shape = morphCornerShapesPool[cornerDpInt]
                                clip = true
                            }
                            .drawBehind {
                                val t = childMorphAnim.value.coerceIn(0f, 1f)
                                val smoothT = smoothMorph01(t)
                                drawRect(color = lerpColor(opaqueCardRgb, canvasBg, smoothT))
                            }
                            .border(
                                width = 0.6.dp,
                                color = cardRimColor,
                                shape = morphCardOriginShape,
                            ),
                    )
                }

                // Layer B: Overlapping dual crossfade (frozen SubPage + originCardContentLayer on top of Layer A!)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            if (freezeChildForMorph && originRect != null) {
                                val sizeInt = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                if (sizeInt.width > 0 && sizeInt.height > 0) {
                                    if (childRecordedRef[0] != overlayChild || childRecordedRef[1] != sizeInt) {
                                        childFrozenLayer.alpha = 1f
                                        childFrozenLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                        childFrozenLayer.record(size = sizeInt) {
                                            drawRect(canvasBg)
                                            this@drawWithContent.drawContent()
                                        }
                                        childRecordedRef[0] = overlayChild
                                        childRecordedRef[1] = sizeInt
                                    }
                                    if (isChildOpeningPreparing && (captureChildCardSlot != null || !originChildCardState.recorded)) {
                                        return@drawWithContent
                                    }
                                    val w = size.width.coerceAtLeast(1f)
                                    val h = size.height.coerceAtLeast(1f)
                                    val t = childMorphAnim.value.coerceIn(0f, 1f)
                                    val isClosingNow = activeChildPage == null
                                    val oLeft = originRect.left.coerceIn(0f, w)
                                    val oTop = originRect.top.coerceIn(0f, h)
                                    val oRight = originRect.right.coerceIn(oLeft + 8f, w)
                                    val oBottom = originRect.bottom.coerceIn(oTop + 8f, h)

                                    val curLeft = oLeft * (1f - t)
                                    val curTop = oTop * (1f - t)
                                    val curRight = oRight + (w - oRight) * t
                                    val curBottom = oBottom + (h - oBottom) * t
                                    val curW = (curRight - curLeft).coerceAtLeast(1f)
                                    val curH = (curBottom - curTop).coerceAtLeast(1f)
                                    val curCorner = (cardOriginCornerPx + (screenCornerRadiusPx - cardOriginCornerPx) * smoothMorph01(t))
                                        .coerceIn(0f, minOf(curW, curH) * 0.5f)

                                    val subAlpha = if (!isClosingNow) {
                                        smoothMorph01(((t - 0.10f) / 0.30f).coerceIn(0f, 1f))
                                    } else {
                                        smoothMorph01(((t - 0.30f) / 0.46f).coerceIn(0f, 1f))
                                    }
                                    val cardAlpha = if (!isClosingNow) {
                                        1f - smoothMorph01(((t - 0.04f) / 0.28f).coerceIn(0f, 1f))
                                    } else {
                                        1f - smoothMorph01(((t - 0.12f) / 0.44f).coerceIn(0f, 1f))
                                    }

                                    childMorphClipPath.rewind()
                                    childMorphClipPath.addRoundRect(
                                        RoundRect(
                                            left = curLeft,
                                            top = curTop,
                                            right = curRight,
                                            bottom = curBottom,
                                            cornerRadius = CornerRadius(curCorner, curCorner),
                                        ),
                                    )
                                    clipPath(childMorphClipPath) {
                                        if (subAlpha > 0.004f) {
                                            val subScale = maxOf(curW / w, curH / h).coerceAtLeast(0.05f)
                                            val subDx = curLeft + (curW - w * subScale) * 0.5f
                                            childFrozenLayer.alpha = subAlpha
                                            translate(left = subDx, top = curTop) {
                                                scale(scaleX = subScale, scaleY = subScale, pivot = Offset.Zero) {
                                                    drawLayer(childFrozenLayer)
                                                }
                                            }
                                        }
                                        if (cardAlpha > 0.004f && originChildCardState.recorded && originChildCardState.recordedSlot == overlayChild) {
                                            val recW = originChildCardState.recordedSize.width.toFloat().coerceAtLeast(1f)
                                            val cardScale = (curW / recW).coerceAtLeast(0.05f)
                                            originChildCardLayer.alpha = cardAlpha
                                            translate(left = curLeft, top = curTop) {
                                                scale(scaleX = cardScale, scaleY = cardScale, pivot = Offset.Zero) {
                                                    drawLayer(originChildCardLayer)
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    drawContent()
                                }
                            } else {
                                if (childRecordedRef[0] != null) {
                                    childRecordedRef[0] = null
                                    childFrozenLayer.alpha = 1f
                                    childFrozenLayer.compositingStrategy = LayerCompositingStrategy.Auto
                                }
                                drawContent()
                            }
                        },
                ) {
                if (activeChildPage != null || isChildClosingCapturing || isRobolectric) {
                    when (overlayChild) {
                        AboutChildPage.Changelog -> {
                            SubPageScaffold(
                                title = "版本更新日志",
                                palette = palette,
                                onBack = { closeChildPage() },
                            ) {
                                changelogEntries.forEachIndexed { idx, entry ->
                                    IosSettingsSection(
                                        header = if (entry.date.isNotBlank()) "${entry.version} · ${entry.date}" else entry.version,
                                        palette = palette,
                                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 15.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .background(if (idx == 0) badgeBg else neutralTagBg)
                                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                                ) {
                                                    Text(
                                                        text = if (idx == 0) "${entry.version} · 最新" else entry.version,
                                                        color = if (idx == 0) accentColor else palette.text,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        style = TabularNumStyle,
                                                    )
                                                }
                                                if (entry.title.isNotBlank() &&
                                                    !entry.title.equals(entry.version, ignoreCase = true) &&
                                                    !entry.title.removePrefix("v").equals(entry.version.removePrefix("v"), ignoreCase = true)
                                                ) {
                                                    Text(
                                                        text = entry.title,
                                                        color = palette.text,
                                                        fontSize = 14.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                        val formattedNotes = remember(entry.notes, palette.text, accentColor) {
                                            formatReleaseMarkdown(
                                                raw = entry.notes,
                                                textColor = palette.text,
                                                accentColor = accentColor,
                                            )
                                        }
                                        Text(
                                            text = formattedNotes,
                                            fontSize = 13.5.sp,
                                            lineHeight = 21.sp,
                                        )
                                    }
                                }

                                Ios27GlassCapsuleButton(
                                    text = "在 GitHub 查看全部版本",
                                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                    palette = accentPalette,
                                    prominent = false,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        openExternalUrl(context, SQUARTOR_GITHUB_RELEASES_URL)
                                    },
                                )
                            }
                        }

                        AboutChildPage.LogsAndConfig -> {
                            SubPageScaffold(
                                title = "日志与配置",
                                palette = palette,
                                onBack = { closeChildPage() },
                            ) {
                                IosSettingsSection(
                                    header = "诊断日志",
                                    footer = "导出设备型号、系统版本、渲染材质状态与近期进程日志，不包含任何个人书籍正文内容。",
                                    palette = palette,
                                ) {
                                    AboutSubPageActionRow(
                                        icon = Icons.Rounded.Description,
                                        title = "导出诊断日志 (.txt)",
                                        subtitle = "保存设备参数、渲染状态与近期运行日志",
                                        palette = palette,
                                        accentColor = accentColor,
                                        badgeBg = badgeBg,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")
                                                .withZone(ZoneId.systemDefault())
                                                .format(Instant.now())
                                            exportDiagnosticLauncher.launch("squartor_diag_v${aboutVersionName}_$stamp.txt")
                                        },
                                    )
                                    SettingsRowDivider(palette, startIndent = 64.dp, endIndent = 18.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 13.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "当前运行环境",
                                            color = palette.muted,
                                            fontSize = 13.sp,
                                        )
                                        Text(
                                            text = "v$aboutVersionName · $materialShortLabel · $bookCount 本",
                                            color = palette.text.copy(alpha = 0.85f),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            style = TabularNumStyle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(start = 12.dp),
                                        )
                                    }
                                }

                                IosSettingsSection(
                                    header = "配置备份与恢复",
                                    footer = "导入后将立即应用字体大小、行距、主题配色、液态玻璃模糊度与排版偏好。",
                                    palette = palette,
                                ) {
                                    AboutSubPageActionRow(
                                        icon = Icons.Rounded.Upload,
                                        title = "导出当前设置 (.json)",
                                        subtitle = "备份字号、行距、主题配色与液态玻璃偏好",
                                        palette = palette,
                                        accentColor = accentColor,
                                        badgeBg = badgeBg,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")
                                                .withZone(ZoneId.systemDefault())
                                                .format(Instant.now())
                                            exportSettingsLauncher.launch("squartor_settings_$stamp.json")
                                        },
                                    )
                                    SettingsRowDivider(palette, startIndent = 64.dp, endIndent = 18.dp)
                                    AboutSubPageActionRow(
                                        icon = Icons.Rounded.Download,
                                        title = "导入设置配置 (.json)",
                                        subtitle = "选择之前导出的 SQuartor 配置并立即生效",
                                        palette = palette,
                                        accentColor = accentColor,
                                        badgeBg = badgeBg,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            importSettingsLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                        },
                                    )
                                }
                            }
                        }

                        AboutChildPage.Licenses -> {
                            SubPageScaffold(
                                title = "引用库",
                                palette = palette,
                                onBack = { closeChildPage() },
                            ) {
                                IosSettingsSection(
                                    header = "第三方开源项目与字体",
                                    footer = "点击任意条目可在浏览器中查看对应的开源仓库与许可证详情。",
                                    palette = palette,
                                ) {
                            OpenSourceLibraries.forEachIndexed { idx, lib ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            openExternalUrl(context, lib.url)
                                        }
                                        .padding(horizontal = 18.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = lib.name,
                                                color = palette.text,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(badgeBg)
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = lib.license,
                                                    color = accentColor,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${lib.version} · ${lib.description}",
                                            color = palette.muted,
                                            fontSize = 12.5.sp,
                                            lineHeight = 18.sp,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = palette.muted.copy(alpha = 0.65f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                if (idx < OpenSourceLibraries.lastIndex) {
                                    SettingsRowDivider(palette, startIndent = 18.dp, endIndent = 18.dp)
                                }
                            }
                        }
                    }
                }
            }
                }
            }
            }
        }

        // Floating toast overlay above both AboutSubPage and child sub-pages
        AnimatedVisibility(
            visible = feedbackBanner != null,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topInset + 15.dp),
        ) {
            feedbackBanner?.let { msg ->
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (isLight) Color.White.copy(alpha = 0.92f) else Color(0xFF211B28).copy(alpha = 0.94f),
                        )
                        .border(
                            width = 0.7.dp,
                            color = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f),
                            shape = CircleShape,
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = msg,
                        color = palette.text,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }

        // =========================================================================
        // LIGHTWEIGHT UPDATE MODAL (ONLY SHOWN ON NEW RELEASE OR NETWORK ERROR)
        // Uses opaque full-page sheetPageBackdrop for authentic frosted glass like 图2
        // =========================================================================
        val sheetHairline = if (isLight) Color.Black.copy(alpha = 0.075f) else Color.White.copy(alpha = 0.095f)
        val updateNotesFadeMask = remember {
            Brush.verticalGradient(
                0.00f to Color.Transparent,
                0.06f to Color.Black,
                0.92f to Color.Black,
                1.00f to Color.Transparent,
            )
        }
        val updateResult = updateSheetResult
        InWindowVitroBottomSheet(
            visible = updateResult != null,
            onDismissRequest = { updateSheetResult = null },
            palette = palette,
            backdrop = resolvedSheetBackdrop,
            zIndex = 62f,
            bottomPadding = 12.dp,
            showGrabber = true,
            horizontalPadding = 18.dp,
            verticalPadding = 14.dp,
            preferOpaqueIosSheet = false,
        ) {
            if (updateResult != null) {
                AboutIos26SheetHeader(
                    title = if (updateResult.errorMessage != null) "检查更新" else "发现新版本",
                    palette = palette,
                    accentColor = accentColor,
                    onClose = { updateSheetResult = null },
                    trailingLabel = if (updateResult.hasUpdate) "下载" else "Releases",
                    trailingIsPrimary = updateResult.hasUpdate,
                    onTrailingClick = {
                        updateSheetResult = null
                        openExternalUrl(context, updateResult.releaseUrl)
                    },
                )

                Spacer(modifier = Modifier.height(14.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .drawBehind {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        0f to accentColor.copy(alpha = if (isLight) 0.26f else 0.34f),
                                        1f to Color.Transparent,
                                    ),
                                    radius = size.minDimension * 0.72f,
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_squartor_about_icon),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = if (updateResult.errorMessage != null) {
                                "当前 v$aboutVersionName"
                            } else {
                                "v$aboutVersionName  →  ${updateResult.latestVersion}"
                            },
                            color = accentColor,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            style = TabularNumStyle,
                        )
                    }
                    if (updateResult.publishedDate.isNotBlank()) {
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = "发布于 ${updateResult.publishedDate} · GitHub Release",
                            color = palette.muted,
                            fontSize = 11.5.sp,
                            style = TabularNumStyle,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(sheetHairline),
                )

                val formattedUpdateNotes = remember(updateResult.errorMessage, updateResult.releaseNotes, palette.text, accentColor) {
                    formatReleaseMarkdown(
                        raw = updateResult.errorMessage ?: updateResult.releaseNotes,
                        textColor = palette.text,
                        accentColor = accentColor,
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(brush = updateNotesFadeMask, blendMode = BlendMode.DstIn)
                        }
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp),
                ) {
                    Text(
                        text = formattedUpdateNotes,
                        fontSize = 13.5.sp,
                        lineHeight = 20.5.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutMatteCard(
    palette: AppPalette,
    heroAccentColor: Color,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    interactiveDrag: Boolean = true,
    maxPullDp: Dp = 9.dp,
    pressScaleTarget: Float = 1.015f,
    contentDrawModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val powerSave = LocalPowerSaveMode.current
    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val scope = rememberCoroutineScope()
    val maxPullPx = with(density) { maxPullDp.toPx().coerceAtLeast(0f) }

    var fingerPressed by remember { mutableStateOf(false) }
    val dragOffsetX = remember { mutableFloatStateOf(0f) }
    val dragOffsetY = remember { mutableFloatStateOf(0f) }
    var snapBackJob by remember { mutableStateOf<Job?>(null) }

    val pressScaleState = animateFloatAsState(
        targetValue = if (fingerPressed && interactiveDrag && !powerSave) pressScaleTarget else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 460f),
        label = "aboutMatteCardPressScale",
    )

    fun triggerSnapBack(vx: Float = 0f, vy: Float = 0f) {
        val sx = dragOffsetX.floatValue
        val sy = dragOffsetY.floatValue
        if (abs(sx) < 0.25f && abs(sy) < 0.25f && abs(vx) < 20f && abs(vy) < 20f) {
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
            return
        }
        snapBackJob?.cancel()
        snapBackJob = scope.launch {
            launch {
                animate(
                    initialValue = sx,
                    targetValue = 0f,
                    initialVelocity = vx,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
                ) { v, _ -> dragOffsetX.floatValue = v }
            }
            launch {
                animate(
                    initialValue = sy,
                    targetValue = 0f,
                    initialVelocity = vy,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
                ) { v, _ -> dragOffsetY.floatValue = v }
            }
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    val fillColor = remember(palette.isLight, heroAccentColor) {
        if (palette.isLight) {
            Color.White.copy(alpha = 0.84f)
        } else {
            lerpColor(Color(0xFF1A161C), heroAccentColor, 0.10f).copy(alpha = 0.66f)
        }
    }
    val rimColor = remember(palette.isLight) {
        if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.065f)
    }

    val dragModifier = if (interactiveDrag && !powerSave) {
        Modifier.pointerInput(maxPullPx, touchSlop) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                snapBackJob?.cancel()
                fingerPressed = true
                val startPos = down.position
                var pointerId = down.id
                var dragLocked = false
                var handedOff = false
                var slopX = 0f
                var slopY = 0f
                val velocityTracker = VelocityTracker().apply {
                    addPosition(down.uptimeMillis, down.position)
                }
                try {
                    while (true) {
                        val initEvent = awaitPointerEvent(PointerEventPass.Initial)
                        val initChange = initEvent.changes.firstOrNull { it.id == pointerId }
                            ?: initEvent.changes.firstOrNull()
                        if (dragLocked) {
                            if (initChange == null) break
                            initChange.consume()
                            if (!initChange.pressed) break
                            if (initEvent.changes.count { it.pressed } > 1) {
                                handedOff = true
                                break
                            }
                            pointerId = initChange.id
                            velocityTracker.addPosition(initChange.uptimeMillis, initChange.position)
                            val effDx = initChange.position.x - startPos.x - slopX
                            val effDy = initChange.position.y - startPos.y - slopY
                            dragOffsetX.floatValue = maxPullPx * tanh(effDx * 0.36f / maxPullPx.coerceAtLeast(1f))
                            dragOffsetY.floatValue = maxPullPx * tanh(effDy * 0.36f / maxPullPx.coerceAtLeast(1f))
                            continue
                        }
                        if (initChange == null || !initChange.pressed) break
                        if (initEvent.changes.count { it.pressed } > 1) {
                            handedOff = true
                            break
                        }
                        val mainEvent = awaitPointerEvent(PointerEventPass.Main)
                        val change = mainEvent.changes.firstOrNull { it.id == pointerId }
                            ?: mainEvent.changes.firstOrNull()
                        if (change == null || !change.pressed) break
                        pointerId = change.id
                        if (change.isConsumed) {
                            handedOff = true
                            break
                        }
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        val dist = hypot(dx, dy)
                        if (maxPullPx > 0f && dist > touchSlop) {
                            dragLocked = true
                            val s = (minOf(dist, touchSlop) / dist).coerceIn(0f, 1f)
                            slopX = dx * s
                            slopY = dy * s
                            val effDx = dx - slopX
                            val effDy = dy - slopY
                            dragOffsetX.floatValue = maxPullPx * tanh(effDx * 0.36f / maxPullPx.coerceAtLeast(1f))
                            dragOffsetY.floatValue = maxPullPx * tanh(effDy * 0.36f / maxPullPx.coerceAtLeast(1f))
                            change.consume()
                        }
                    }
                } finally {
                    fingerPressed = false
                    val vel = if (!handedOff && dragLocked) velocityTracker.calculateVelocity() else Velocity.Zero
                    triggerSnapBack(
                        vx = (vel.x * 0.30f).coerceIn(-1200f, 1200f),
                        vy = (vel.y * 0.30f).coerceIn(-1200f, 1200f),
                    )
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(
                if (interactiveDrag && !powerSave) {
                    Modifier.graphicsLayer {
                        val s = pressScaleState.value
                        scaleX = s
                        scaleY = s
                        translationX = dragOffsetX.floatValue
                        translationY = dragOffsetY.floatValue
                    }
                } else {
                    Modifier
                },
            )
            .then(dragModifier)
            .clip(shape)
            .background(fillColor, shape)
            .border(width = 0.6.dp, color = rimColor, shape = shape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(contentDrawModifier),
            content = content,
        )
    }
}

@Composable
private fun AboutCleanTextRow(
    title: String,
    palette: AppPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = palette.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.muted.copy(alpha = 0.65f),
            modifier = Modifier.size(19.dp),
        )
    }
}

/**
 * Apple iOS 26 Three-Part Bottom Sheet Header (strictly matching docs/UI_DESIGN_SPEC.md §1):
 * Left: 34.dp circular neutral glass [×] | Center: 17.sp Bold title | Right: optional 34.dp pill.
 */
@Composable
private fun AboutIos26SheetHeader(
    title: String,
    palette: AppPalette,
    accentColor: Color,
    onClose: () -> Unit,
    trailingLabel: String? = null,
    trailingIsPrimary: Boolean = false,
    onTrailingClick: (() -> Unit)? = null,
) {
    val isLight = palette.isLight
    val neutralOrbBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(34.dp)
                .glassPressable(
                    onClick = onClose,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = !isLight,
                )
                .clip(CircleShape)
                .background(neutralOrbBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "关闭",
                tint = palette.text.copy(alpha = 0.78f),
                modifier = Modifier.size(16.dp),
            )
        }

        Text(
            text = title,
            color = palette.text,
            style = opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center),
        )

        if (trailingLabel != null && onTrailingClick != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(34.dp)
                    .glassPressable(
                        onClick = onTrailingClick,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = !isLight,
                    )
                    .clip(CircleShape)
                    .background(
                        if (trailingIsPrimary) {
                            accentColor.copy(alpha = if (isLight) 0.94f else 0.90f)
                        } else {
                            accentColor.copy(alpha = if (isLight) 0.12f else 0.18f)
                        },
                    )
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = trailingLabel,
                    color = if (trailingIsPrimary) Color.White else accentColor,
                    style = opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AboutSubPageActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    palette: AppPalette,
    accentColor: Color,
    badgeBg: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(badgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.muted.copy(alpha = 0.65f),
            modifier = Modifier.size(19.dp),
        )
    }
}

private fun formatReleaseMarkdown(
    raw: String,
    textColor: Color,
    accentColor: Color,
) = buildAnnotatedString {
    val bodyColor = textColor.copy(alpha = 0.84f)
    val lines = raw.replace("\r\n", "\n").lines()
    lines.forEachIndexed { index, rawLine ->
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) {
            if (index > 0 && index < lines.lastIndex) append("\n")
            return@forEachIndexed
        }
        if (length > 0 && !toString().endsWith("\n")) {
            append("\n")
        }
        when {
            trimmed.startsWith("#") -> {
                val heading = trimmed.trimStart('#').trim()
                if (length > 0 && !toString().endsWith("\n\n")) {
                    append("\n")
                }
                withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold)) {
                    append(heading)
                }
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold)) {
                    append("• ")
                }
                appendInlineBold(trimmed.drop(2).trim(), textColor, bodyColor)
            }
            else -> {
                appendInlineBold(trimmed, textColor, bodyColor)
            }
        }
    }
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendInlineBold(
    line: String,
    boldColor: Color,
    bodyColor: Color,
) {
    var cursor = 0
    while (cursor < line.length) {
        val start = line.indexOf("**", cursor)
        if (start < 0) {
            withStyle(SpanStyle(color = bodyColor)) {
                append(line.substring(cursor).replace("`", ""))
            }
            break
        }
        if (start > cursor) {
            withStyle(SpanStyle(color = bodyColor)) {
                append(line.substring(cursor, start).replace("`", ""))
            }
        }
        val end = line.indexOf("**", start + 2)
        if (end < 0) {
            withStyle(SpanStyle(color = bodyColor)) {
                append(line.substring(start + 2).replace("`", ""))
            }
            break
        }
        withStyle(SpanStyle(color = boldColor, fontWeight = FontWeight.SemiBold)) {
            append(line.substring(start + 2, end).replace("`", ""))
        }
        cursor = end + 2
    }
}
