package com.squartor.reader.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.core.content.FileProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntSize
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
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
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
    val apkDownloadUrl: String? = null,
    val apkFileName: String? = null,
    val apkSizeBytes: Long = 0L,
    val errorMessage: String? = null,
)

@Immutable
internal data class ReleaseApkAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
)

private sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : UpdateDownloadState
    data class ReadyToInstall(val apkFile: File, val needsUnknownSourcesPermission: Boolean) : UpdateDownloadState
    data class Failed(val message: String) : UpdateDownloadState
}

private enum class ApkInstallLaunchResult {
    Launched,
    NeedsPermission,
    Failed,
}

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
    RenderPerfLab,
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

internal fun selectReleaseApkAsset(assets: JSONArray?): ReleaseApkAsset? {
    if (assets == null || assets.length() == 0) return null
    var fallbackApk: ReleaseApkAsset? = null
    for (i in 0 until assets.length()) {
        val obj = assets.optJSONObject(i) ?: continue
        val name = obj.optString("name").trim()
        val url = obj.optString("browser_download_url").trim()
        if (!name.endsWith(".apk", ignoreCase = true) || url.isBlank()) continue
        val asset = ReleaseApkAsset(
            name = name,
            downloadUrl = url,
            sizeBytes = obj.optLong("size", 0L).coerceAtLeast(0L),
        )
        if (name.startsWith("SQuartor", ignoreCase = true)) return asset
        if (fallbackApk == null) fallbackApk = asset
    }
    return fallbackApk
}

internal fun formatUpdateTransferSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        val kb = (bytes / 1024.0).coerceAtLeast(1.0)
        String.format(Locale.US, "%.0f KB", kb)
    }
}

private fun updatesCacheDir(context: Context): File = File(context.cacheDir, "updates")

private fun cleanupStaleUpdateApks(context: Context, keepFileName: String? = null) {
    runCatching {
        val dir = updatesCacheDir(context)
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name != keepFileName) {
                file.delete()
            }
        }
    }
}

private suspend fun downloadUpdateApk(
    context: Context,
    downloadUrl: String,
    fileName: String,
    expectedBytes: Long,
    currentVersion: String,
    onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
): File = withContext(Dispatchers.IO) {
    val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "SQuartor-update.apk" }
    val dir = updatesCacheDir(context).apply { mkdirs() }
    cleanupStaleUpdateApks(context, keepFileName = safeName)
    val finalFile = File(dir, safeName)
    if (finalFile.isFile && finalFile.length() > 1024L && (expectedBytes <= 0L || finalFile.length() == expectedBytes)) {
        onProgress(finalFile.length(), finalFile.length())
        return@withContext finalFile
    }
    val partFile = File(dir, "$safeName.part")
    if (partFile.exists()) partFile.delete()

    var currentUrl = downloadUrl
    var conn: HttpURLConnection? = null
    try {
        var redirects = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 25_000
                setRequestProperty("User-Agent", "SQuartor-Android/$currentVersion")
                setRequestProperty("Accept", "application/octet-stream")
            }
            val code = c.responseCode
            if (code in 300..399 && redirects < 6) {
                val location = c.getHeaderField("Location")
                c.disconnect()
                if (location.isNullOrBlank()) {
                    error("下载重定向地址为空（HTTP $code）")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                redirects++
                continue
            }
            if (code !in 200..299) {
                c.disconnect()
                error("服务器返回 HTTP $code")
            }
            conn = c
            break
        }
        val activeConn = requireNotNull(conn)
        val contentLen = activeConn.contentLengthLong.takeIf { it > 0L } ?: expectedBytes.coerceAtLeast(0L)
        var downloaded = 0L
        var lastEmitMs = 0L
        onProgress(0L, contentLen)
        activeConn.inputStream.use { input ->
            FileOutputStream(partFile).use { output ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buf)
                    if (n < 0) break
                    if (n > 0) {
                        output.write(buf, 0, n)
                        downloaded += n
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 80L || (contentLen > 0L && downloaded >= contentLen)) {
                            lastEmitMs = now
                            onProgress(downloaded, contentLen)
                        }
                    }
                }
                output.flush()
            }
        }
        if (downloaded < 1024L) {
            error("下载的安装包不完整")
        }
        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
        }
        onProgress(downloaded, if (contentLen > 0L) contentLen else downloaded)
        finalFile
    } catch (e: CancellationException) {
        partFile.delete()
        throw e
    } catch (e: Throwable) {
        partFile.delete()
        throw e
    } finally {
        conn?.disconnect()
    }
}

private fun launchApkInstaller(context: Context, apkFile: File): ApkInstallLaunchResult {
    if (!apkFile.isFile || apkFile.length() <= 0L) return ApkInstallLaunchResult.Failed
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        val permIntent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            context.startActivity(permIntent)
            true
        }.getOrDefault(false)
        return if (opened) ApkInstallLaunchResult.NeedsPermission else ApkInstallLaunchResult.Failed
    }
    return runCatching {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        ApkInstallLaunchResult.Launched
    }.getOrDefault(ApkInstallLaunchResult.Failed)
}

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
            val apkAsset = selectReleaseApkAsset(json.optJSONArray("assets"))
            val hasNew = tag.isNotBlank() && compareSemanticVersion(tag, currentVersion) > 0
            AboutUpdateCheckResult(
                latestVersion = tag.ifBlank { "v$currentVersion" },
                hasUpdate = hasNew,
                publishedDate = published,
                releaseNotes = notes,
                releaseUrl = htmlUrl,
                apkDownloadUrl = apkAsset?.downloadUrl,
                apkFileName = apkAsset?.name,
                apkSizeBytes = apkAsset?.sizeBytes ?: 0L,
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

    // Auto-clean stale cached update APKs on About entry so updates never bloat app storage
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            cleanupStaleUpdateApks(context)
        }
    }

    // Inline Check-Update pill state (up-to-date morphs in-place; new release/error opens Sheet ①)
    var updatePillState by remember { mutableStateOf(UpdatePillState.Idle) }
    var updateDownloadState by remember { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }
    var updateDownloadJob by remember { mutableStateOf<Job?>(null) }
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
    val originChildCardState = remember { SettingsRecordedLayerState() }
    val originChildShellLayer = rememberGraphicsLayer()
    val originChildShellState = remember { SettingsRecordedLayerState() }
    val childFrozenLayer = rememberGraphicsLayer()
    val childLayerState = remember { SettingsRecordedLayerState() }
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
            childLayerState.recorded &&
            childLayerState.recordedKey == target &&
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
                childLayerState.reset(childFrozenLayer)
                originChildShellState.reset(originChildShellLayer)
            }
            return
        }
        isChildClosingCapturing = false
        childLayerState.reset(childFrozenLayer)
        originChildShellState.reset(originChildShellLayer)
        originChildCardState.reset(originChildCardLayer)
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
            var prepFrames = 0
            while (prepFrames < 4) {
                withFrameNanos { }
                prepFrames++
                val contentReady = originChildCardState.recorded &&
                    originChildCardState.recordedKey == target
                val shellReady = originChildShellState.recorded &&
                    originChildShellState.recordedKey == target
                val childReady = childLayerState.recorded &&
                    childLayerState.recordedKey == target
                if (contentReady && shellReady && childReady) break
            }
            captureChildCardSlot = null
            withFrameNanos { }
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
            childLayerState.reset(childFrozenLayer)
            originChildShellState.reset(originChildShellLayer)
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
            childLayerState.reset(childFrozenLayer)
            originChildShellState.reset(originChildShellLayer)
            originChildCardState.reset(originChildCardLayer)
            childMorphJob = scope.launch { childMorphAnim.snapTo(0f) }
            return
        }
        isChildClosingCapturing = !childLayerState.recorded ||
            childLayerState.recordedKey != closing
        originChildCardState.reset(originChildCardLayer)
        originChildShellState.reset(originChildShellLayer)
        captureChildCardSlot = closing
        activeChildPage = null
        childMorphJob = scope.launch {
            var captureFrames = 0
            while (captureFrames < 4) {
                withFrameNanos { }
                captureFrames++
                val contentReady = originChildCardState.recorded &&
                    originChildCardState.recordedKey == closing
                val shellReady = originChildShellState.recorded &&
                    originChildShellState.recordedKey == closing
                val childReady = !isChildClosingCapturing ||
                    (childLayerState.recorded && childLayerState.recordedKey == closing)
                if (contentReady && shellReady && childReady) break
            }
            withFrameNanos { }
            captureChildCardSlot = null
            isChildClosingCapturing = false
            val startVel = minOf(childMorphAnim.velocity, HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY)
            childMorphAnim.animateTo(
                targetValue = 0f,
                initialVelocity = startVel,
                animationSpec = spring(
                    dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                    stiffness = HeroMotionSpec.CLOSE_X_STIFFNESS,
                    visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                ),
            )
            if (activeChildPage == null) {
                isChildClosingCapturing = false
                retainedChildPage = null
                activeChildOriginRect = null
                captureChildCardSlot = null
                childLayerState.reset(childFrozenLayer)
                originChildShellState.reset(originChildShellLayer)
                originChildCardState.reset(originChildCardLayer)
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

    // Full-page opaque backdrop ONLY while the update modal sheet is actually open; keeping
    // Modifier.glassBackdrop attached unconditionally breaks Android 16 HWUI Offscreen capture
    // when SettingsScreen records subPageFrozenLayer on close (producing a solid black frame).
    val sheetPageBackdrop = rememberGlassBackdrop()
    val useUpdateSheetBackdrop = useRealtimeBackdrop && updateSheetResult != null
    val resolvedSheetBackdrop = if (useUpdateSheetBackdrop) sheetPageBackdrop else null

    val hiddenChildCardForMorph by remember {
        derivedStateOf {
            if (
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
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                if (retainedChildPage != null && childMorphAnim.value > 0.002f) {
                    drawRect(morphBackdropFill)
                }
            },
    ) {
        SettingsUnifiedGlassBackdropHost(
            palette = palette,
            heroPrimaryColor = heroPrimary,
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
                .then(if (useUpdateSheetBackdrop) Modifier.glassBackdrop(sheetPageBackdrop) else Modifier)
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
            // Full-bleed crisp sakura hero header (~37% height) dissolving smoothly into canvasBg
            val canopyHeight = (maxHeight * 0.37f).coerceIn(256.dp, 340.dp)
            val aboutScrollState = rememberScrollState()
            val badgeContainerColor = accentColor.copy(alpha = if (isLight) 0.12f else 0.18f)
            val badgeIconTint = if (isLight) accentColor else Color(0xFFFFB7C5)
            val heroFadeMask = remember {
                Brush.verticalGradient(
                    0.00f to Color.Black,
                    0.56f to Color.Black,
                    0.82f to Color.Black.copy(alpha = 0.38f),
                    1.00f to Color.Transparent,
                )
            }

            // ===== LAYER 0 + 1: SCROLLABLE EDITORIAL ABOUT LAYOUT WITH FULL-BLEED CRISP HERO =====
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(aboutScrollState),
            ) {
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
                                        brush = heroFadeMask,
                                        blendMode = BlendMode.DstIn,
                                    )
                                },
                        ) {
                            Image(
                                painter = heroPainter,
                                contentDescription = "SQuartor 樱花景深光幕",
                                contentScale = ContentScale.Crop,
                                alignment = BiasAlignment(horizontalBias = 0.24f, verticalBias = -0.25f),
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (!isLight) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0xFF0C0A12).copy(alpha = 0.32f)),
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 18.dp,
                            end = 18.dp,
                            top = (canopyHeight - 40.dp).coerceAtLeast(topInset + 72.dp),
                            bottom = bottomInset + 24.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Horizontal Brand Identity Row (App Icon Left + Wordmark & Subtitle Right)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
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
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    width = 1.dp,
                                    color = if (isLight) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.20f),
                                    shape = RoundedCornerShape(16.dp),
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
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = brandTitle,
                                fontSize = 27.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.6).sp,
                                maxLines = 1,
                            )
                            Text(
                                text = "v$aboutVersionName (Build $aboutVersionCode) · 本地轻阅读器",
                                color = palette.muted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                style = TabularNumStyle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Dual Equal-Width Liquid Glass Action Pills: [ 检查更新 ] | [ 更新日志 ]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Left Pill: Check Update
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .vitroInteractiveCard(
                                    shape = CircleShape,
                                    variant = Ios27GlassVariant.Chrome,
                                    palette = palette,
                                    style = style,
                                    backdrop = sharedBackdrop,
                                    disableVitroBackdrop = sharedBackdrop == null,
                                    tintOverride = accentColor.copy(alpha = if (isLight) 0.16f else 0.22f),
                                    showFloatingCapsuleChrome = true,
                                    verticalOnly = false,
                                    maxPullDp = 10.dp,
                                    pressScaleTarget = 1.03f,
                                    onClick = {
                                        if (updatePillState == UpdatePillState.Checking) return@vitroInteractiveCard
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
                                ),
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
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SystemUpdateAlt,
                                                contentDescription = null,
                                                tint = badgeIconTint,
                                                modifier = Modifier.size(17.dp),
                                            )
                                            Text(
                                                text = "检查更新",
                                                color = badgeIconTint,
                                                style = opticalCenteredButtonTextStyle(14.5.sp, FontWeight.SemiBold),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                    UpdatePillState.Checking -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 1.8.dp,
                                                color = badgeIconTint,
                                            )
                                            Text(
                                                text = "正在检查...",
                                                color = badgeIconTint,
                                                style = opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                    UpdatePillState.UpToDate -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = badgeIconTint,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = "已是最新",
                                                color = badgeIconTint,
                                                style = opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Right Pill: Changelog (also container-transform origin for AboutChildPage.Changelog)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .onGloballyPositioned { coords ->
                                    if (coords.isAttached) cardCoordsMap[AboutChildPage.Changelog] = coords
                                }
                                .then(
                                    if (captureChildCardSlot == AboutChildPage.Changelog) {
                                        Modifier.drawWithContent {
                                            val sz = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                            if (sz.width > 0 && sz.height > 0) {
                                                originChildCardLayer.alpha = 1f
                                                originChildCardLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                                originChildCardLayer.record(size = sz) {
                                                    this@drawWithContent.drawContent()
                                                }
                                                originChildCardState.recorded = true
                                                originChildCardState.recordedKey = AboutChildPage.Changelog
                                                originChildCardState.recordedSize = sz
                                            }
                                            drawContent()
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .graphicsLayer {
                                    alpha = if (hiddenChildCardForMorph == AboutChildPage.Changelog) 0f else 1f
                                }
                                .vitroInteractiveCard(
                                    shape = CircleShape,
                                    variant = Ios27GlassVariant.Chrome,
                                    palette = palette,
                                    style = style,
                                    backdrop = sharedBackdrop,
                                    disableVitroBackdrop = sharedBackdrop == null,
                                    tintOverride = if (isLight) {
                                        Color.White.copy(alpha = 0.62f)
                                    } else {
                                        Color.White.copy(alpha = 0.08f)
                                    },
                                    showFloatingCapsuleChrome = true,
                                    verticalOnly = false,
                                    maxPullDp = 10.dp,
                                    pressScaleTarget = 1.03f,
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
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = palette.text,
                                    modifier = Modifier.size(17.dp),
                                )
                                Text(
                                    text = "更新日志",
                                    color = palette.text,
                                    style = opticalCenteredButtonTextStyle(14.5.sp, FontWeight.SemiBold),
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // Group 1: 项目源码 / 问题反馈
                    HyperOsUnifiedGlassSheet(
                        palette = palette,
                        heroAccentColor = heroPrimary,
                        cornerRadius = 22.dp,
                        interactiveDrag = true,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AboutIconDetailRow(
                                icon = Icons.Rounded.Code,
                                title = "项目源码",
                                subtitle = "github.com/UranuQS/SQuartor",
                                badgeContainerColor = badgeContainerColor,
                                badgeIconTint = badgeIconTint,
                                palette = palette,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!openExternalUrl(context, SQUARTOR_GITHUB_REPO_URL)) {
                                        feedbackBanner = "无法打开浏览器"
                                    }
                                },
                            )
                            SettingsRowDivider(palette, startIndent = 68.dp, endIndent = 18.dp)
                            AboutIconDetailRow(
                                icon = Icons.Rounded.BugReport,
                                title = "问题反馈",
                                subtitle = "GitHub Issues · 缺陷汇报与功能建议",
                                badgeContainerColor = badgeContainerColor,
                                badgeIconTint = badgeIconTint,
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

                    // Group 2: 进入应用自动检测更新 / 渲染与性能实验室 / 日志与配置（收进二级子页）
                    val isGroup2ChildCapture = captureChildCardSlot == AboutChildPage.LogsAndConfig ||
                        captureChildCardSlot == AboutChildPage.RenderPerfLab
                    val isGroup2ChildHidden = hiddenChildCardForMorph == AboutChildPage.LogsAndConfig ||
                        hiddenChildCardForMorph == AboutChildPage.RenderPerfLab
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    cardCoordsMap[AboutChildPage.LogsAndConfig] = coords
                                    cardCoordsMap[AboutChildPage.RenderPerfLab] = coords
                                }
                            },
                    ) {
                        HyperOsUnifiedGlassSheet(
                            palette = palette,
                            heroAccentColor = heroPrimary,
                            cornerRadius = 22.dp,
                            interactiveDrag = true,
                            contentDrawModifier = if (isGroup2ChildCapture) {
                                Modifier.drawWithContent {
                                    val sz = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                    if (sz.width > 0 && sz.height > 0) {
                                        originChildCardLayer.alpha = 1f
                                        originChildCardLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                        originChildCardLayer.record(size = sz) {
                                            this@drawWithContent.drawContent()
                                        }
                                        originChildCardState.recorded = true
                                        originChildCardState.recordedKey = captureChildCardSlot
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
                                    alpha = if (isGroup2ChildHidden) 0f else 1f
                                },
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SettingsToggleRow(
                                    title = "进入应用自动检测更新",
                                    checked = style.autoCheckUpdatesOnStartup,
                                    palette = palette.copy(primary = accentColor),
                                    onCheckedChange = { enabled ->
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onApplyImportedStyle?.invoke(style.copy(autoCheckUpdatesOnStartup = enabled))
                                    },
                                )
                                SettingsRowDivider(palette, startIndent = 68.dp, endIndent = 18.dp)
                                AboutIconDetailRow(
                                    icon = Icons.Rounded.Tune,
                                    title = "渲染与性能实验室",
                                    subtitle = "当前材质：$materialPipelineLabel",
                                    badgeContainerColor = badgeContainerColor,
                                    badgeIconTint = badgeIconTint,
                                    palette = palette,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        openChildPage(AboutChildPage.RenderPerfLab)
                                    },
                                )
                                SettingsRowDivider(palette, startIndent = 68.dp, endIndent = 18.dp)
                                AboutIconDetailRow(
                                    icon = Icons.Rounded.Description,
                                    title = "日志与配置",
                                    subtitle = "导出诊断日志 · 导入 / 导出设置 JSON",
                                    badgeContainerColor = badgeContainerColor,
                                    badgeIconTint = badgeIconTint,
                                    palette = palette,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        openChildPage(AboutChildPage.LogsAndConfig)
                                    },
                                )
                            }
                        }
                    }

                    // Group 3: 引用库与开源许可
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) cardCoordsMap[AboutChildPage.Licenses] = coords
                            },
                    ) {
                        HyperOsUnifiedGlassSheet(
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
                                        originChildCardState.recordedKey = AboutChildPage.Licenses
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
                            AboutIconDetailRow(
                                icon = Icons.Rounded.MenuBook,
                                title = "引用库与开源许可",
                                subtitle = "Jetpack Compose · Vitro · Backdrop · …",
                                badgeContainerColor = badgeContainerColor,
                                badgeIconTint = badgeIconTint,
                                palette = palette,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    openChildPage(AboutChildPage.Licenses)
                                },
                            )
                        }
                    }
                }
            }

            // ===== LAYER 2: TOP-LEFT FLOATING INTERACTIVE LIQUID GLASS BACK ORB & TOAST =====
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 20.dp, top = topInset + 10.dp)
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
        val childPageContent: @Composable (AboutChildPage) -> Unit = { childPage ->
            when (childPage) {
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

                        AboutChildPage.RenderPerfLab -> {
                            RenderPerfLabSubPage(
                                style = style,
                                palette = palette,
                                onBack = { closeChildPage() },
                            )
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

        if (overlayChild != null) {
            val originRect = activeChildOriginRect
            if (originRect != null) {
                SettingsNestedCardTransformOverlay(
                    targetKey = overlayChild,
                    originRect = originRect,
                    progress = childMorphAnim,
                    isActive = activeChildPage == overlayChild,
                    isClosing = activeChildPage == null,
                    isOpeningPreparing = isChildOpeningPreparing,
                    isClosingCapturing = isChildClosingCapturing,
                    isOriginCapturePending = captureChildCardSlot != null,
                    isRobolectric = isRobolectric,
                    palette = palette,
                    style = style,
                    heroAccentColor = heroPrimary,
                    backdrop = aboutCatalogGlassEnv.backdrop,
                    preBlurredBackdrops = aboutCatalogGlassEnv.preBlurredBackdrops,
                    preBlurredLayers = aboutCatalogGlassEnv.preBlurredLayers,
                    originShellLayer = originChildShellLayer,
                    originContentLayer = originChildCardLayer,
                    childFrozenLayer = childFrozenLayer,
                    shellState = originChildShellState,
                    contentState = originChildCardState,
                    childState = childLayerState,
                    cardOriginCornerPx = cardOriginCornerPx,
                    screenCornerRadiusPx = screenCornerRadiusPx,
                    childContent = { childPageContent(overlayChild) },
                )
            } else if (activeChildPage == overlayChild || isRobolectric) {
                childPageContent(overlayChild)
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
        fun dismissUpdateSheet() {
            updateDownloadJob?.cancel()
            updateDownloadJob = null
            updateDownloadState = UpdateDownloadState.Idle
            updateSheetResult = null
        }
        fun triggerInAppApkDownload(result: AboutUpdateCheckResult) {
            val apkUrl = result.apkDownloadUrl
            if (apkUrl.isNullOrBlank()) {
                dismissUpdateSheet()
                openExternalUrl(context, result.releaseUrl)
                return
            }
            val fileName = result.apkFileName ?: "SQuartor-${result.latestVersion ?: "latest"}.apk"
            updateDownloadJob?.cancel()
            updateDownloadState = UpdateDownloadState.Downloading(0L, result.apkSizeBytes)
            updateDownloadJob = scope.launch {
                try {
                    val apkFile = downloadUpdateApk(
                        context = context,
                        downloadUrl = apkUrl,
                        fileName = fileName,
                        expectedBytes = result.apkSizeBytes,
                        currentVersion = aboutVersionName,
                        onProgress = { dl, total ->
                            updateDownloadState = UpdateDownloadState.Downloading(dl, total)
                        },
                    )
                    when (launchApkInstaller(context, apkFile)) {
                        ApkInstallLaunchResult.Launched -> {
                            updateDownloadState = UpdateDownloadState.ReadyToInstall(
                                apkFile = apkFile,
                                needsUnknownSourcesPermission = false,
                            )
                        }
                        ApkInstallLaunchResult.NeedsPermission -> {
                            updateDownloadState = UpdateDownloadState.ReadyToInstall(
                                apkFile = apkFile,
                                needsUnknownSourcesPermission = true,
                            )
                        }
                        ApkInstallLaunchResult.Failed -> {
                            updateDownloadState = UpdateDownloadState.Failed("无法拉起系统安装器，请尝试在浏览器下载。")
                        }
                    }
                } catch (_: CancellationException) {
                    updateDownloadState = UpdateDownloadState.Idle
                } catch (err: Throwable) {
                    updateDownloadState = UpdateDownloadState.Failed(
                        "下载失败（${err.message ?: err.javaClass.simpleName}），可重试或改用浏览器下载。",
                    )
                }
            }
        }
        InWindowVitroBottomSheet(
            visible = updateResult != null,
            onDismissRequest = { dismissUpdateSheet() },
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
                val dlState = updateDownloadState
                val headerActionLabel = when {
                    !updateResult.hasUpdate -> "Releases"
                    dlState is UpdateDownloadState.Downloading -> "取消"
                    dlState is UpdateDownloadState.ReadyToInstall -> "安装"
                    dlState is UpdateDownloadState.Failed -> "重试"
                    else -> "下载"
                }
                AboutIos26SheetHeader(
                    title = if (updateResult.errorMessage != null) "检查更新" else "发现新版本",
                    palette = palette,
                    accentColor = accentColor,
                    onClose = { dismissUpdateSheet() },
                    trailingLabel = headerActionLabel,
                    trailingIsPrimary = updateResult.hasUpdate && dlState !is UpdateDownloadState.Downloading,
                    onTrailingClick = {
                        when {
                            !updateResult.hasUpdate -> {
                                dismissUpdateSheet()
                                openExternalUrl(context, updateResult.releaseUrl)
                            }
                            dlState is UpdateDownloadState.Downloading -> {
                                updateDownloadJob?.cancel()
                                updateDownloadJob = null
                                updateDownloadState = UpdateDownloadState.Idle
                            }
                            dlState is UpdateDownloadState.ReadyToInstall -> {
                                when (launchApkInstaller(context, dlState.apkFile)) {
                                    ApkInstallLaunchResult.Launched -> {
                                        updateDownloadState = dlState.copy(needsUnknownSourcesPermission = false)
                                    }
                                    ApkInstallLaunchResult.NeedsPermission -> {
                                        updateDownloadState = dlState.copy(needsUnknownSourcesPermission = true)
                                    }
                                    ApkInstallLaunchResult.Failed -> {
                                        updateDownloadState = UpdateDownloadState.Failed("无法拉起系统安装器，请尝试在浏览器下载。")
                                    }
                                }
                            }
                            else -> triggerInAppApkDownload(updateResult)
                        }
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
                        val sizeSuffix = if (updateResult.apkSizeBytes > 0L) {
                            " · ${formatUpdateTransferSize(updateResult.apkSizeBytes)}"
                        } else {
                            ""
                        }
                        Text(
                            text = "发布于 ${updateResult.publishedDate}$sizeSuffix · GitHub Release",
                            color = palette.muted,
                            fontSize = 11.5.sp,
                            style = TabularNumStyle,
                        )
                    }
                }

                if (dlState !is UpdateDownloadState.Idle) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val statusCardBg = if (isLight) {
                        Color.Black.copy(alpha = 0.045f)
                    } else {
                        Color.White.copy(alpha = 0.065f)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(statusCardBg)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        when (dlState) {
                            is UpdateDownloadState.Downloading -> {
                                val fraction = if (dlState.totalBytes > 0L) {
                                    (dlState.downloadedBytes.toFloat() / dlState.totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                val pctText = if (dlState.totalBytes > 0L) "${(fraction * 100f).roundToInt()}%" else "下载中…"
                                val bytesText = if (dlState.totalBytes > 0L) {
                                    "${formatUpdateTransferSize(dlState.downloadedBytes)} / ${formatUpdateTransferSize(dlState.totalBytes)}"
                                } else {
                                    formatUpdateTransferSize(dlState.downloadedBytes)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "正在下载安装包 · $bytesText",
                                        color = palette.text,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        style = TabularNumStyle,
                                    )
                                    Text(
                                        text = pctText,
                                        color = accentColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        style = TabularNumStyle,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(CircleShape)
                                        .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction = fraction.coerceAtLeast(0.02f))
                                            .height(5.dp)
                                            .clip(CircleShape)
                                            .background(accentColor),
                                    )
                                }
                            }
                            is UpdateDownloadState.ReadyToInstall -> {
                                Text(
                                    text = if (dlState.needsUnknownSourcesPermission) {
                                        "安装包已就绪，请在系统设置开启「允许安装未知来源应用」后返回点击「安装」。"
                                    } else {
                                        "安装包已下载完成，如未自动弹出安装界面请点击右上角「安装」。"
                                    },
                                    color = palette.text,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                            is UpdateDownloadState.Failed -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = dlState.message,
                                        color = palette.muted,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "浏览器打开",
                                        color = accentColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                openExternalUrl(context, updateResult.releaseUrl)
                                            }
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            UpdateDownloadState.Idle -> Unit
                        }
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
private fun AboutIconDetailRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeContainerColor: Color,
    badgeIconTint: Color,
    palette: AppPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(badgeContainerColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = badgeIconTint,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = palette.muted,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.muted.copy(alpha = 0.62f),
            modifier = Modifier.size(19.dp),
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
