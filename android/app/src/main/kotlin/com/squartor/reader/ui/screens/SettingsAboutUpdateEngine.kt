package com.squartor.reader.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Immutable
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal const val SQUARTOR_GITHUB_REPO_URL = "https://github.com/UranuQS/SQuartor"
internal const val SQUARTOR_GITHUB_ISSUES_URL = "https://github.com/UranuQS/SQuartor/issues"
internal const val SQUARTOR_GITHUB_RELEASES_URL = "https://github.com/UranuQS/SQuartor/releases"
internal const val SQUARTOR_GITHUB_API_LATEST_RELEASE = "https://api.github.com/repos/UranuQS/SQuartor/releases/latest"
internal const val SQUARTOR_GITHUB_API_RELEASES = "https://api.github.com/repos/UranuQS/SQuartor/releases?per_page=8"

@Immutable
internal data class AboutReleaseEntry(
    val version: String,
    val title: String,
    val date: String,
    val notes: String,
    val htmlUrl: String = SQUARTOR_GITHUB_RELEASES_URL,
)

@Immutable
internal data class AboutUpdateCheckResult(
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

internal sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : UpdateDownloadState
    data class ReadyToInstall(val apkFile: File, val needsUnknownSourcesPermission: Boolean) : UpdateDownloadState
    data class Failed(val message: String) : UpdateDownloadState
}

internal enum class ApkInstallLaunchResult {
    Launched,
    NeedsPermission,
    Failed,
}

@Immutable
internal data class AboutOpenSourceLib(
    val name: String,
    val version: String,
    val license: String,
    val description: String,
    val url: String,
)

internal enum class UpdatePillState {
    Idle,
    Checking,
    UpToDate,
}

internal enum class AboutChildPage {
    Changelog,
    LogsAndConfig,
    RenderPerfLab,
    Licenses,
}

internal val BuiltInReleaseNotes = listOf(
    AboutReleaseEntry(
        version = "v1.2.0",
        title = "iOS 26 液态玻璃、S3/R2 书籍云同步与 144Hz 性能重构",
        date = "2026-12",
        notes = "### 全新特性与体验升级\n" +
            "- **S3 / Cloudflare R2 / OSS / COS 云同步**：支持流式内容寻址同步本地书籍、封面与自定义字体，新增删除墓碑、云端空间统计与孤儿对象清理\n" +
            "- **全站液态玻璃与纯色画布**：对齐 iOS 26 光学折射、双引擎预测性返回、设置页白瓷重设计、统计海报墙浅色自适应霜感玻璃与 OpenType 可变字体字重校准\n" +
            "- **书架与阅读体验**：新增各书架独立手动拖拽排序、竖排/横排零进度漂移切换、目录滑动删除过渡、在线追更已看水位与详情页内嵌原网页浏览\n" +
            "- **144Hz 性能大重构**：落地离主线程 GPU 硬件位图预烘焙管线、四级闲时模糊金字塔与分级内存治理，显著提升切页、瀑布流与详情进出流畅度\n" +
            "- **运行环境**：最低系统要求调整为 Android 13+（arm64-v8a）；Android 8–12 设备可继续使用 v1.1.2",
    ),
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

internal val OpenSourceLibraries = listOf(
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
        name = "Framework7 Icons",
        version = "5.0.5",
        license = "MIT",
        description = "iOS 风格原生光学线宽矢量图标体系",
        url = "https://framework7.io/icons/",
    ),
    AboutOpenSourceLib(
        name = "ArtCNN",
        version = "C4F16 / C4F32 DS",
        license = "MIT",
        description = "轻量级 2× 动漫/漫画卷积神经网络超分辨率模型权重",
        url = "https://github.com/Artoriuz/ArtCNN",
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

internal fun resolveAppVersionCode(context: Context): Long = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
}.getOrDefault(1L)

internal fun openExternalUrl(context: Context, url: String): Boolean = runCatching {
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

internal fun updatesCacheDir(context: Context): File = File(context.cacheDir, "updates")

internal fun cleanupStaleUpdateApks(context: Context, keepFileName: String? = null) {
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

internal suspend fun downloadUpdateApk(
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

internal fun launchApkInstaller(context: Context, apkFile: File): ApkInstallLaunchResult {
    if (!apkFile.isFile || apkFile.length() <= 0L) return ApkInstallLaunchResult.Failed
    if (!context.packageManager.canRequestPackageInstalls()) {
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

internal fun fetchLatestGithubRelease(
    currentVersion: String,
    forceShowLatestAsUpdate: Boolean = false,
): AboutUpdateCheckResult {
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
                    errorMessage = "GitHub 接口返回状态码 $code，请稍后重试。",
                )
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").ifBlank { json.optString("name") }
            val notes = json.optString("body").trim().ifBlank { "本次发布未附带详细说明。" }
            val published = json.optString("published_at").take(10)
            val htmlUrl = json.optString("html_url").ifBlank { SQUARTOR_GITHUB_RELEASES_URL }
            val apkAsset = selectReleaseApkAsset(json.optJSONArray("assets"))
            val hasNew = (tag.isNotBlank() && compareSemanticVersion(tag, currentVersion) > 0) ||
                (forceShowLatestAsUpdate && apkAsset != null)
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

internal fun fetchGithubReleaseHistory(currentVersion: String): List<AboutReleaseEntry>? {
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

internal fun buildDiagnosticReport(
    context: Context,
    versionName: String,
    versionCode: Long,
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
        appendLine("Appearance: ${if (isLight) "Light" else "Dark"} | Material=LiquidGlass")
        appendLine("Library Books: $bookCount")
        appendLine()
        appendLine("---------- Recent Process Logcat (PID ${Process.myPid()}) ----------")
        appendLine(logTail.ifBlank { "(无进程日志输出)" })
    }
}

