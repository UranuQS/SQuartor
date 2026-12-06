package com.squartor.reader.ui.screens

import android.annotation.SuppressLint
import android.os.Build
import android.view.RoundedCorner
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.squartor.reader.comic.VeneraBuiltinSources
import com.squartor.reader.comic.VeneraBackupImporter
import com.squartor.reader.comic.VeneraImportOptions
import com.squartor.reader.comic.VeneraImportProgress
import com.squartor.reader.comic.VeneraImportResult
import com.squartor.reader.comic.VeneraImportSession
import com.squartor.reader.comic.VeneraRepoIndexEntry
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.HeroMotionSpec
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.glassPressable
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class ComicSourcesChildPage {
    Installed,
    Repositories,
}

private enum class ComicSourcesOriginCard {
    SourceManagement,
}

private fun ComicSourcesChildPage.originCard(): ComicSourcesOriginCard =
    ComicSourcesOriginCard.SourceManagement

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComicSourcesSubPage(
    palette: AppPalette,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val readingStyle = LocalReadingStyle.current
    val isDark = !palette.isLight
    val repo = remember(context) { VeneraSourceRepository.getInstance(context) }
    val settingsHostBridge = LocalSettingsHostBridge.current
    val veneraImporter = remember(context, repo) { VeneraBackupImporter(context, repo) }
    val sources by repo.sources.collectAsState()
    val repoUrls by repo.repoUrls.collectAsState()
    val cachedRepoEntries by repo.cachedRepoEntries.collectAsState()
    val uiMsg by repo.uiMessages.collectAsState()

    val defaultRepoUrl = remember(repoUrls) {
        repoUrls.firstOrNull()?.takeIf { it.isNotBlank() } ?: VeneraBuiltinSources.VENERA_OFFICIAL_REPO_URL
    }
    var inputUrl by remember { mutableStateOf(defaultRepoUrl) }
    var busyMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var fetchedRepoEntries by remember(cachedRepoEntries) { mutableStateOf(cachedRepoEntries) }
    var fetchedRepoTitle by remember { mutableStateOf(defaultRepoUrl) }

    var veneraImportSession by remember { mutableStateOf<VeneraImportSession?>(null) }
    var showVeneraImportSheet by remember { mutableStateOf(false) }
    var veneraImporting by remember { mutableStateOf(false) }
    var veneraCancelRequested by remember { mutableStateOf(false) }
    var veneraImportProgress by remember { mutableStateOf<VeneraImportProgress?>(null) }
    var veneraImportResult by remember { mutableStateOf<VeneraImportResult?>(null) }
    var veneraImportError by remember { mutableStateOf<String?>(null) }
    var importVeneraSources by remember { mutableStateOf(true) }
    var importVeneraFavorites by remember { mutableStateOf(true) }
    var importVeneraLoginData by remember { mutableStateOf(false) }
    var veneraLoginConsentPending by remember { mutableStateOf(false) }
    var veneraImportJob by remember { mutableStateOf<Job?>(null) }
    val latestVeneraSession by rememberUpdatedState(veneraImportSession)
    val latestVeneraImportJob by rememberUpdatedState(veneraImportJob)

    DisposableEffect(Unit) {
        onDispose {
            latestVeneraImportJob?.cancel()
            latestVeneraSession?.close()
        }
    }

    fun resetVeneraImportOptions() {
        importVeneraSources = true
        importVeneraFavorites = true
        importVeneraLoginData = false
        veneraLoginConsentPending = false
    }

    fun closeVeneraImportSheet() {
        if (veneraImporting) {
            veneraCancelRequested = true
            veneraImportJob?.cancel()
            return
        }
        veneraImportSession?.close()
        veneraImportSession = null
        showVeneraImportSheet = false
        veneraImportProgress = null
        veneraImportResult = null
        veneraImportError = null
        veneraCancelRequested = false
        resetVeneraImportOptions()
    }

    fun startVeneraImport() {
        val session = veneraImportSession ?: return
        val bridge = settingsHostBridge ?: return
        val options = VeneraImportOptions(
            importSources = importVeneraSources,
            importFavorites = importVeneraFavorites,
            importLoginData = importVeneraLoginData,
        )
        if (!options.importSources && !options.importFavorites && !options.importLoginData) return

        veneraImportJob?.cancel()
        veneraImporting = true
        veneraCancelRequested = false
        veneraImportError = null
        veneraImportResult = null
        veneraImportProgress = null
        veneraImportJob = scope.launch {
            try {
                val imported = veneraImporter.import(
                    session = session,
                    options = options,
                    existingBooks = bridge.books,
                    onEnsureShelves = bridge.onEnsureCustomShelves,
                    onUpdateBookShelves = bridge.onUpdateBookCustomShelves,
                    onUpsertComic = bridge.onUpsertWebComicBook,
                    onProgress = { progress -> veneraImportProgress = progress },
                )
                veneraImportResult = imported
                session.close()
                if (veneraImportSession === session) veneraImportSession = null
                statusIsError = false
                statusMessage = "Venera 数据导入完成"
            } catch (cancelled: CancellationException) {
                if (!veneraCancelRequested) {
                    throw cancelled
                }
            } catch (t: Throwable) {
                veneraImportError = "导入失败：${t.message ?: "未知错误"}"
            } finally {
                veneraImporting = false
                veneraImportProgress = null
                veneraImportJob = null
                if (veneraCancelRequested) {
                    session.close()
                    if (veneraImportSession === session) veneraImportSession = null
                    showVeneraImportSheet = false
                    veneraCancelRequested = false
                    veneraImportError = null
                    resetVeneraImportOptions()
                }
            }
        }
    }

    val veneraBackupPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busyMessage = "正在读取 Venera 备份…"
            statusMessage = null
            runCatching { veneraImporter.inspect(uri) }
                .onSuccess { session ->
                    veneraImportSession?.close()
                    veneraImportSession = session
                    veneraImportResult = null
                    veneraImportError = null
                    veneraImportProgress = null
                    resetVeneraImportOptions()
                    showVeneraImportSheet = true
                }
                .onFailure { err ->
                    statusIsError = true
                    statusMessage = "无法读取 Venera 备份：${err.message ?: "未知错误"}"
                }
            busyMessage = null
        }
    }

    // Open-and-ready: seed built-ins + auto-fetch Venera official index on enter (1:1 like Venera)
    LaunchedEffect(repo) {
        repo.seedBuiltinSourcesIfNeeded()
        if (repo.cachedRepoEntries.value.isEmpty()) {
            val targetUrl = repo.repoUrls.value.firstOrNull()?.takeIf { it.isNotBlank() }
                ?: VeneraBuiltinSources.VENERA_OFFICIAL_REPO_URL
            busyMessage = "正在拉取 Venera 书源列表…"
            runCatching { repo.fetchRepoIndex(targetUrl) }
                .onSuccess { entries ->
                    fetchedRepoEntries = entries
                    fetchedRepoTitle = targetUrl
                    if (repo.repoUrls.value.isEmpty()) repo.addRepoUrl(targetUrl)
                }
                .onFailure { err ->
                    statusIsError = true
                    statusMessage = "拉取官方源列表失败：${err.message}"
                }
            busyMessage = null
        }
    }

    var activeSettingsSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
    var lastSettingsSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
    if (activeSettingsSource != null) lastSettingsSource = activeSettingsSource

    var activeAuthSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
    var lastAuthSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
    if (activeAuthSource != null) lastAuthSource = activeAuthSource

    var activeWebviewAuthSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
    var lastWebviewAuthSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
    if (activeWebviewAuthSource != null) lastWebviewAuthSource = activeWebviewAuthSource

    val jsFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busyMessage = "正在导入本地书源脚本…"
            statusMessage = null
            runCatching {
                val script = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException("无法读取所选文件")
                }
                repo.installFromScript(script)
            }.onSuccess { rec ->
                statusIsError = false
                statusMessage = "已导入书源「${rec.name}」v${rec.version}"
            }.onFailure { err ->
                statusIsError = true
                statusMessage = "导入失败：${err.message}"
            }
            busyMessage = null
        }
    }

    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val fieldBg = if (palette.isLight) Color(0xFF141C2E).copy(alpha = 0.055f) else Color.White.copy(alpha = 0.08f)
    val rimCol = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.07f)

    fun handleFetchOrInstallUrl(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            statusMessage = null
            if (trimmed.endsWith(".js", ignoreCase = true)) {
                busyMessage = "正在下载并安装书源…"
                runCatching {
                    repo.installFromUrl(trimmed)
                }.onSuccess { rec ->
                    inputUrl = ""
                    statusIsError = false
                    statusMessage = "已安装「${rec.name}」v${rec.version}"
                }.onFailure { err ->
                    statusIsError = true
                    statusMessage = "安装失败：${err.message}"
                }
            } else {
                busyMessage = "正在拉取 Venera 书源索引…"
                runCatching {
                    val entries = repo.fetchRepoIndex(trimmed)
                    repo.addRepoUrl(trimmed)
                    entries
                }.onSuccess { entries ->
                    fetchedRepoEntries = entries
                    fetchedRepoTitle = trimmed
                    statusIsError = false
                    statusMessage = "已同步 ${entries.size} 个可用漫画书源"
                }.onFailure { err ->
                    statusIsError = true
                    statusMessage = "拉取失败：${err.message}"
                }
            }
            busyMessage = null
        }
    }

    val density = LocalDensity.current
    val hostView = LocalView.current
    val isRobolectric = remember { Build.FINGERPRINT.equals("robolectric", ignoreCase = true) }
    val cardOriginCornerPx = with(density) { 22.dp.toPx() }
    val screenCornerRadiusPx = remember(hostView, density) {
        val fallback = with(density) { 36.dp.toPx() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hostView.rootWindowInsets
                ?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)
                ?.radius
                ?.toFloat()
                ?.takeIf { it > 4f }
                ?: fallback
        } else {
            fallback
        }
    }
    val sinkCornerShapesPool = remember { Array(49) { cornerDp -> RoundedCornerShape(cornerDp.dp) } }
    val hubGlassEnv = remember { SettingsCatalogGlassEnv() }
    val hubContentCoordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val originCardCoordsMap = remember { HashMap<ComicSourcesOriginCard, LayoutCoordinates>(2) }

    var activeChildPage by remember { mutableStateOf<ComicSourcesChildPage?>(null) }
    var retainedChildPage by remember { mutableStateOf<ComicSourcesChildPage?>(null) }
    var activeChildOriginRect by remember { mutableStateOf<Rect?>(null) }
    val childMorphAnim = remember { Animatable(0f) }
    var childMorphJob by remember { mutableStateOf<Job?>(null) }
    var isChildOpeningPreparing by remember { mutableStateOf(false) }
    var isChildClosingCapturing by remember { mutableStateOf(false) }
    var captureOriginCard by remember { mutableStateOf<ComicSourcesOriginCard?>(null) }
    val originCardShellLayer = rememberGraphicsLayer()
    val originCardContentLayer = rememberGraphicsLayer()
    val childFrozenLayer = rememberGraphicsLayer()
    val originCardShellState = remember { SettingsRecordedLayerState() }
    val originCardContentState = remember { SettingsRecordedLayerState() }
    val childLayerState = remember { SettingsRecordedLayerState() }
    var batchUpdateSummary by remember { mutableStateOf<String?>(null) }

    fun smoothMorph01(value: Float): Float {
        val clamped = value.coerceIn(0f, 1f)
        return clamped * clamped * (3f - 2f * clamped)
    }

    fun resolveChildOriginRect(target: ComicSourcesChildPage?): Rect? {
        val child = target ?: return null
        val cardCoords = originCardCoordsMap[child.originCard()]?.takeIf { it.isAttached } ?: return null
        val hubCoords = hubContentCoordsHolder[0]?.takeIf { it.isAttached } ?: return null
        return hubCoords.localBoundingBoxOf(cardCoords, clipBounds = false)
            .takeIf { it.width >= 8f && it.height >= 8f }
    }

    fun openChildPage(target: ComicSourcesChildPage) {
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
            captureOriginCard = null
            activeChildPage = target
            childMorphJob = scope.launch {
                childMorphAnim.animateTo(
                    targetValue = 1f,
                    initialVelocity = maxOf(childMorphAnim.velocity, HeroMotionSpec.OPEN_X_INITIAL_VELOCITY),
                    animationSpec = spring(
                        dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                        stiffness = HeroMotionSpec.OPEN_X_STIFFNESS,
                        visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                    ),
                )
                childLayerState.reset(childFrozenLayer)
                originCardShellState.reset(originCardShellLayer)
            }
            return
        }

        isChildClosingCapturing = false
        childLayerState.reset(childFrozenLayer)
        originCardShellState.reset(originCardShellLayer)
        originCardContentState.reset(originCardContentLayer)
        activeChildOriginRect = resolveChildOriginRect(target)
        retainedChildPage = target
        activeChildPage = target
        isChildOpeningPreparing = !isRobolectric && activeChildOriginRect != null
        captureOriginCard = if (isChildOpeningPreparing) target.originCard() else null
        childMorphJob = scope.launch {
            if (isRobolectric || activeChildOriginRect == null) {
                isChildOpeningPreparing = false
                captureOriginCard = null
                childMorphAnim.snapTo(1f)
                return@launch
            }
            childMorphAnim.snapTo(0f)
            var prepFrames = 0
            while (prepFrames < 4) {
                withFrameNanos { }
                prepFrames++
                val contentReady = originCardContentState.recorded &&
                    originCardContentState.recordedKey == target
                val shellReady = originCardShellState.recorded &&
                    originCardShellState.recordedKey == target
                val childReady = childLayerState.recorded &&
                    childLayerState.recordedKey == target
                if (contentReady && shellReady && childReady) break
            }
            captureOriginCard = null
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
            originCardShellState.reset(originCardShellLayer)
        }
    }

    fun closeChildPage() {
        val closingTarget = activeChildPage ?: retainedChildPage ?: return
        if (activeChildPage == null) return
        childMorphJob?.cancel()
        isChildOpeningPreparing = false
        resolveChildOriginRect(closingTarget)?.let { activeChildOriginRect = it }
        if (isRobolectric || activeChildOriginRect == null) {
            isChildClosingCapturing = false
            captureOriginCard = null
            activeChildPage = null
            retainedChildPage = null
            activeChildOriginRect = null
            childLayerState.reset(childFrozenLayer)
            originCardShellState.reset(originCardShellLayer)
            originCardContentState.reset(originCardContentLayer)
            childMorphJob = scope.launch { childMorphAnim.snapTo(0f) }
            return
        }

        isChildClosingCapturing = !childLayerState.recorded ||
            childLayerState.recordedKey != closingTarget
        captureOriginCard = closingTarget.originCard()
        activeChildPage = null
        childMorphJob = scope.launch {
            var captureFrames = 0
            while (captureFrames < 4) {
                withFrameNanos { }
                captureFrames++
                val contentReady = originCardContentState.recorded &&
                    originCardContentState.recordedKey == closingTarget
                val shellReady = originCardShellState.recorded &&
                    originCardShellState.recordedKey == closingTarget
                val childReady = !isChildClosingCapturing ||
                    (childLayerState.recorded && childLayerState.recordedKey == closingTarget)
                if (contentReady && shellReady && childReady) break
            }
            withFrameNanos { }
            captureOriginCard = null
            isChildClosingCapturing = false
            childMorphAnim.animateTo(
                targetValue = 0f,
                initialVelocity = minOf(childMorphAnim.velocity, HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY),
                animationSpec = spring(
                    dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                    stiffness = HeroMotionSpec.CLOSE_X_STIFFNESS,
                    visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                ),
            )
            if (activeChildPage == null) {
                retainedChildPage = null
                activeChildOriginRect = null
                captureOriginCard = null
                childLayerState.reset(childFrozenLayer)
                originCardShellState.reset(originCardShellLayer)
                originCardContentState.reset(originCardContentLayer)
            }
        }
    }

    BackHandler(
        enabled = activeChildPage != null &&
            activeSettingsSource == null &&
            activeAuthSource == null &&
            activeWebviewAuthSource == null,
    ) {
        closeChildPage()
    }

    val enabledCount = remember(sources) { sources.count { it.enabled } }
    val loggedInCount = remember(sources) { sources.count { it.hasAccount && it.isLoggedIn } }

    fun handleBatchCheckUpdates() {
        if (busyMessage != null) return
        val updatable = sources.filter { it.updateUrl.isNotBlank() }
        if (updatable.isEmpty()) {
            batchUpdateSummary = "暂无可更新源"
            return
        }
        scope.launch {
            busyMessage = "正在检查全部书源更新…"
            batchUpdateSummary = "检查中…"
            statusMessage = null
            var updated = 0
            var failed = 0
            for (src in updatable) {
                val prevVer = src.version
                runCatching { repo.installFromUrl(src.updateUrl, src.repoUrl, src.description) }
                    .onSuccess { rec -> if (rec.version != prevVer) updated++ }
                    .onFailure { failed++ }
            }
            busyMessage = null
            batchUpdateSummary = when {
                updated > 0 -> "已更新 $updated 个"
                failed > 0 -> "$failed 个检查失败"
                else -> "均为最新"
            }
            statusIsError = failed > 0 && updated == 0
            statusMessage = when {
                updated > 0 -> "已更新 $updated 个书源"
                failed > 0 -> "有 $failed 个书源更新检查失败"
                else -> "全部 ${updatable.size} 个书源均为最新版本"
            }
        }
    }

    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val powerSave = LocalPowerSaveMode.current
    val useRealtimeBackdrop = surfaceMaterial.usesRealtimeBackdrop && !powerSave
    val sheetPageBackdrop = rememberGlassBackdrop()
    val resolvedSheetBackdrop = if (useRealtimeBackdrop) sheetPageBackdrop else null

    val hiddenOriginCard by remember {
        derivedStateOf {
            if (
                !isRobolectric &&
                retainedChildPage != null &&
                activeChildOriginRect != null &&
                captureOriginCard == null &&
                !isChildOpeningPreparing &&
                (childMorphAnim.value > 0.002f || activeChildPage != null)
            ) {
                retainedChildPage?.originCard()
            } else {
                null
            }
        }
    }

    fun originCardSheetModifier(slot: ComicSourcesOriginCard): Modifier = Modifier
        .onGloballyPositioned { coords ->
            if (coords.isAttached) originCardCoordsMap[slot] = coords
        }
        .graphicsLayer {
            alpha = if (hiddenOriginCard == slot) 0f else 1f
        }

    fun originCardContentCaptureModifier(slot: ComicSourcesOriginCard): Modifier {
        val target = retainedChildPage ?: return Modifier
        if (captureOriginCard != slot) return Modifier
        return Modifier.drawWithContent {
            val sizeInt = IntSize(size.width.roundToInt(), size.height.roundToInt())
            if (sizeInt.width > 0 && sizeInt.height > 0 &&
                (!originCardContentState.recorded ||
                    originCardContentState.recordedKey != target ||
                    originCardContentState.recordedSize != sizeInt)
            ) {
                originCardContentLayer.alpha = 1f
                originCardContentLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                originCardContentLayer.record(size = sizeInt) {
                    this@drawWithContent.drawContent()
                }
                originCardContentState.recorded = true
                originCardContentState.recordedKey = target
                originCardContentState.recordedSize = sizeInt
            }
            drawContent()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (useRealtimeBackdrop) Modifier.glassBackdrop(sheetPageBackdrop) else Modifier),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = childMorphAnim.value.coerceIn(0f, 1f)
                    val depth = if (retainedChildPage != null && progress > 0.002f) {
                        smoothMorph01(progress)
                    } else {
                        0f
                    }
                    val scale = 1f - 0.055f * depth
                    scaleX = scale
                    scaleY = scale
                    val sinkCornerPx = if (retainedChildPage != null && progress > 0.002f) {
                        screenCornerRadiusPx * smoothMorph01((progress / 0.30f).coerceIn(0f, 1f))
                    } else {
                        0f
                    }
                    val cornerDpInt = with(density) {
                        sinkCornerPx.toDp().value.roundToInt().coerceIn(0, 48)
                    }
                    shape = sinkCornerShapesPool[cornerDpInt]
                    clip = cornerDpInt > 0
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) hubContentCoordsHolder[0] = coords
                    },
            ) {
                // ── Plan A: Single-Screen Zero-Scroll Overview Hub ──
                SubPageScaffold(
                    title = "书源与账号",
                    palette = palette,
                    onBack = onBack,
                    sectionSpacing = 12.dp,
                    headerGap = 10.dp,
                    bottomPadding = 16.dp,
                    catalogGlassEnv = hubGlassEnv,
                ) {
                    // 1. Compact Liquid Glass Status Overview Card
                    val emeraldCol = if (isDark) Color(0xFF7AD4A6) else Color(0xFF1E9B63)
                    IosSettingsSection(
                        palette = palette,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        showFingerHighlight = false,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            ComicSourceHubStatCell(
                                value = sources.size.toString(),
                                label = "已装书源",
                                valueColor = palette.text,
                                mutedColor = palette.muted,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .width(0.6.dp)
                                    .height(34.dp)
                                    .background(palette.text.copy(alpha = if (isDark) 0.10f else 0.08f)),
                            )
                            ComicSourceHubStatCell(
                                value = enabledCount.toString(),
                                label = "当前启用",
                                valueColor = accent,
                                mutedColor = palette.muted,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .width(0.6.dp)
                                    .height(34.dp)
                                    .background(palette.text.copy(alpha = if (isDark) 0.10f else 0.08f)),
                            )
                            ComicSourceHubStatCell(
                                value = loggedInCount.toString(),
                                label = "已登录账号",
                                valueColor = emeraldCol,
                                mutedColor = palette.muted,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (busyMessage != null || !statusMessage.isNullOrBlank() || !uiMsg.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (busyMessage != null) {
                                    CircularProgressIndicator(
                                        color = accent,
                                        strokeWidth = 1.8.dp,
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .size(12.dp),
                                    )
                                }
                                Text(
                                    text = busyMessage ?: statusMessage ?: uiMsg.orEmpty(),
                                    color = if (statusIsError && busyMessage == null && statusMessage != null) Color(0xFFE5484D) else palette.muted,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // 2. Section 1: 书源管理
                    IosSettingsSection(
                        header = "书源管理",
                        footer = "管理书源开关、源设置、版本更新，或订阅新仓库",
                        palette = palette,
                        showFingerHighlight = false,
                        sheetModifier = originCardSheetModifier(ComicSourcesOriginCard.SourceManagement),
                        sheetContentDrawModifier = originCardContentCaptureModifier(
                            ComicSourcesOriginCard.SourceManagement,
                        ),
                    ) {
                        ComicSourcesHubNavRow(
                            title = "已安装书源",
                            trailingText = "${sources.size} 个",
                            icon = Icons.Rounded.Extension,
                            iconTint = accent,
                            palette = palette,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                openChildPage(ComicSourcesChildPage.Installed)
                            },
                        )
                        SettingsRowDivider(palette)
                        ComicSourcesHubNavRow(
                            title = "书源仓库与获取",
                            trailingText = if (repoUrls.size > 1) "${repoUrls.size} 个仓库" else "Venera 官方",
                            icon = Icons.Rounded.Language,
                            iconTint = Color(0xFF7DA8F0),
                            palette = palette,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                openChildPage(ComicSourcesChildPage.Repositories)
                            },
                        )
                    }

                    // 3. Section 2: 快捷操作
                    IosSettingsSection(
                        header = "快捷操作",
                        palette = palette,
                        showFingerHighlight = false,
                    ) {
                        ComicSourcesHubNavRow(
                            title = "导入 Venera 数据",
                            trailingText = ".venera",
                            icon = Icons.Rounded.FolderOpen,
                            iconTint = accent,
                            palette = palette,
                            enabled = busyMessage == null && settingsHostBridge != null,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                veneraBackupPicker.launch(
                                    arrayOf(
                                        "application/octet-stream",
                                        "application/zip",
                                        "application/x-venera",
                                        "*/*",
                                    ),
                                )
                            },
                        )
                        SettingsRowDivider(palette)
                        ComicSourcesHubNavRow(
                            title = "导入本地 .js 书源",
                            trailingText = "",
                            icon = Icons.Rounded.Add,
                            iconTint = Color(0xFFE6B27A),
                            palette = palette,
                            enabled = busyMessage == null,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                jsFilePicker.launch(arrayOf("text/javascript", "application/javascript", "text/plain", "*/*"))
                            },
                        )
                        SettingsRowDivider(palette)
                        ComicSourcesHubNavRow(
                            title = "检查全部书源更新",
                            trailingText = batchUpdateSummary ?: "",
                            icon = Icons.Rounded.Refresh,
                            iconTint = Color(0xFFB593F0),
                            palette = palette,
                            showChevron = false,
                            enabled = busyMessage == null,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                handleBatchCheckUpdates()
                            },
                        )
                    }
                }
            }
        }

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

        val overlayChild = retainedChildPage
        val childPageContent: @Composable (ComicSourcesChildPage) -> Unit = { childPage ->
            when (childPage) {
            ComicSourcesChildPage.Installed -> {
                val emeraldCol = if (isDark) Color(0xFF7AD4A6) else Color(0xFF1E9B63)
                var menuTargetSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
                var menuLastSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
                if (menuTargetSource != null) menuLastSource = menuTargetSource
                var menuAnchorRect by remember { mutableStateOf(Rect.Zero) }
                var menuOrbVisibility by remember { mutableFloatStateOf(1f) }
                val activeMenuOwnerKey = (menuTargetSource ?: menuLastSource)?.key
                val activeBackdrop = resolvedSheetBackdrop ?: LocalVitroBackdrop.current

                SubPageScaffold(
                    title = "已安装书源",
                    palette = palette,
                    onBack = { closeChildPage() },
                ) {
                    if (busyMessage != null || !statusMessage.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                        ) {
                            if (busyMessage != null) {
                                CircularProgressIndicator(
                                    color = accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = busyMessage ?: statusMessage.orEmpty(),
                                color = if (statusIsError && busyMessage == null) Color(0xFFE5484D) else accent,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    IosSettingsSection(
                        header = "已安装（${sources.size}）",
                        footer = if (sources.isNotEmpty()) "点击书源行或「···」展开源设置、账号、更新与移除" else null,
                        palette = palette,
                    ) {
                        if (sources.isEmpty()) {
                            Text(
                                text = "尚未安装漫画书源。请前往「书源仓库与获取」一键安装，或直接导入本地 .js 脚本。",
                                color = palette.muted,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            )
                        } else {
                            sources.forEachIndexed { idx, src ->
                                if (idx > 0) SettingsRowDivider(palette)
                                var rowMoreAnchor by remember(src.key) { mutableStateOf(Rect.Zero) }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 60.dp)
                                        .glassPressable(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                menuAnchorRect = rowMoreAnchor
                                                menuTargetSource = src
                                            },
                                            shape = RoundedCornerShape(0.dp),
                                            tier = GlassPressTier.Row,
                                            isDarkSurface = isDark,
                                        )
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = src.name,
                                            color = palette.text,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Text(
                                                text = "v${src.version} · ${src.key}",
                                                color = palette.muted,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (src.hasAccount) {
                                                if (src.isLoggedIn) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(6.dp)
                                                            .clip(CircleShape)
                                                            .background(emeraldCol),
                                                    )
                                                    Text(
                                                        text = "已登录",
                                                        color = emeraldCol,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                    )
                                                } else {
                                                    Text(
                                                        text = "· 未登录",
                                                        color = palette.muted.copy(alpha = 0.8f),
                                                        fontSize = 11.5.sp,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    val isMenuOwner = activeMenuOwnerKey == src.key
                                    val rowOrbVisibility by rememberUpdatedState(if (isMenuOwner) menuOrbVisibility else 1f)
                                    val rowOrbLandScale = remember(src.key) { Animatable(1f) }
                                    LaunchedEffect(src.key, powerSave) {
                                        var armed = false
                                        snapshotFlow { rowOrbVisibility < 0.15f }
                                            .distinctUntilChanged()
                                            .collect { hidden ->
                                                if (hidden) {
                                                    armed = true
                                                } else if (armed) {
                                                    armed = false
                                                    if (!powerSave) {
                                                        rowOrbLandScale.snapTo(0.84f)
                                                        rowOrbLandScale.animateTo(
                                                            targetValue = 1f,
                                                            animationSpec = spring(dampingRatio = 0.36f, stiffness = 460f),
                                                            initialVelocity = 1.6f,
                                                        )
                                                    }
                                                }
                                            }
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(30.dp)
                                            .onGloballyPositioned { coords ->
                                                if (coords.isAttached) rowMoreAnchor = coords.boundsInRoot()
                                            }
                                            .graphicsLayer {
                                                alpha = rowOrbVisibility.coerceIn(0f, 1f)
                                                val s = rowOrbLandScale.value
                                                scaleX = s
                                                scaleY = s
                                            }
                                            .glassPressable(
                                                onClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    menuAnchorRect = rowMoreAnchor
                                                    menuTargetSource = src
                                                },
                                                shape = CircleShape,
                                                tier = GlassPressTier.Orb,
                                                isDarkSurface = isDark,
                                            )
                                            .clip(CircleShape)
                                            .background(palette.text.copy(alpha = if (isDark) 0.07f else 0.055f)),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreHoriz,
                                            contentDescription = "书源操作",
                                            tint = palette.muted,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                    Ios27GlassToggle(
                                        checked = src.enabled,
                                        onCheckedChange = { enabled ->
                                            repo.setSourceEnabled(src.key, enabled)
                                        },
                                        palette = palette,
                                    )
                                }
                            }
                        }
                    }
                }

                val popoverSrc = menuTargetSource ?: menuLastSource
                val popoverItems = remember(popoverSrc, busyMessage) {
                    val s = popoverSrc ?: return@remember emptyList()
                    buildList {
                        if (s.settingsSchema.isNotEmpty()) {
                            add(
                                VitroGlassPopoverItem(
                                    label = "源设置",
                                    icon = Icons.Rounded.Tune,
                                    onClick = { activeSettingsSource = s },
                                ),
                            )
                        }
                        if (s.hasAccount) {
                            add(
                                VitroGlassPopoverItem(
                                    label = if (s.isLoggedIn) "账号管理" else "登录账号",
                                    icon = if (s.isLoggedIn) Icons.Rounded.Person else Icons.AutoMirrored.Rounded.Login,
                                    onClick = { activeAuthSource = s },
                                ),
                            )
                        }
                        if (s.updateUrl.isNotBlank()) {
                            add(
                                VitroGlassPopoverItem(
                                    label = "检查更新",
                                    icon = Icons.Rounded.Refresh,
                                    onClick = {
                                        scope.launch {
                                            busyMessage = "正在更新「${s.name}」…"
                                            runCatching { repo.installFromUrl(s.updateUrl, s.repoUrl, s.description) }
                                                .onSuccess {
                                                    statusIsError = false
                                                    statusMessage = "「${it.name}」已更新到 v${it.version}"
                                                }
                                                .onFailure {
                                                    statusIsError = true
                                                    statusMessage = "更新失败：${it.message}"
                                                }
                                            busyMessage = null
                                        }
                                    },
                                ),
                            )
                        }
                        add(
                            VitroGlassPopoverItem(
                                label = "移除书源",
                                icon = Icons.Rounded.DeleteOutline,
                                tint = Color(0xFFE5484D),
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch {
                                        repo.removeSource(s.key)
                                        statusIsError = false
                                        statusMessage = "已移除「${s.name}」"
                                    }
                                },
                            ),
                        )
                    }
                }
                VitroGlassPopoverMenu(
                    visible = menuTargetSource != null,
                    anchorBoundsInRoot = menuAnchorRect,
                    items = popoverItems,
                    palette = palette,
                    onDismiss = { menuTargetSource = null },
                    backdrop = activeBackdrop,
                    width = 176.dp,
                    anchorCornerDp = 15.dp,
                    anchorIcon = Icons.Rounded.MoreHoriz,
                    anchorIconSize = 17.dp,
                    onOrbVisibilityChanged = { menuOrbVisibility = it },
                )
            }

            ComicSourcesChildPage.Repositories -> {
                SubPageScaffold(
                    title = "书源仓库与获取",
                    palette = palette,
                    onBack = { closeChildPage() },
                    sectionSpacing = 14.dp,
                ) {
                    // Floating borderless URL input capsule directly on page canvas (ZERO outer card nesting!)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(CircleShape)
                                .background(if (isDark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.05f))
                                .border(0.6.dp, rimCol, CircleShape)
                                .padding(horizontal = 15.dp),
                        ) {
                            if (inputUrl.isEmpty()) {
                                Text(
                                    text = "粘贴 index.json 或 .js 书源链接",
                                    color = palette.muted.copy(alpha = 0.65f),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = inputUrl,
                                onValueChange = { inputUrl = it },
                                singleLine = true,
                                textStyle = TextStyle(color = palette.text, fontSize = 13.sp),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        val canSubmit = inputUrl.isNotBlank() && busyMessage == null
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(42.dp)
                                .glassPressable(
                                    onClick = { handleFetchOrInstallUrl(inputUrl) },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = canSubmit,
                                    isDarkSurface = isDark,
                                )
                                .clip(CircleShape)
                                .background(
                                    if (canSubmit) accent.copy(alpha = if (isDark) 0.22f else 0.14f)
                                    else palette.text.copy(alpha = if (isDark) 0.06f else 0.04f),
                                )
                                .border(
                                    0.6.dp,
                                    if (canSubmit) accent.copy(alpha = 0.36f) else rimCol,
                                    CircleShape,
                                )
                                .padding(horizontal = 16.dp),
                        ) {
                            Text(
                                text = if (inputUrl.trim().endsWith(".js", ignoreCase = true)) "安装" else "刷新",
                                color = if (canSubmit) accent else palette.muted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    val bannerMsg = busyMessage ?: statusMessage ?: uiMsg
                    if (!bannerMsg.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                        ) {
                            if (busyMessage != null) {
                                CircularProgressIndicator(
                                    color = accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = bannerMsg,
                                color = if (statusIsError && busyMessage == null && statusMessage != null) Color(0xFFE5484D) else accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    // Flat single-layer IosSettingsSection for saved repos & quick shortcuts (ZERO inner cards!)
                    IosSettingsSection(
                        header = "书源仓库（${repoUrls.size}）",
                        palette = palette,
                    ) {
                        repoUrls.forEachIndexed { idx, savedUrl ->
                            if (idx > 0) SettingsRowDivider(palette)
                            val isOfficial = savedUrl.contains("venera-configs", ignoreCase = true)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 54.dp)
                                    .glassPressable(
                                        onClick = { handleFetchOrInstallUrl(savedUrl) },
                                        shape = RoundedCornerShape(0.dp),
                                        tier = GlassPressTier.Row,
                                        enabled = busyMessage == null,
                                        isDarkSurface = isDark,
                                    )
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = if (isOfficial) "Venera 官方源库" else savedUrl.substringAfter("://").substringBefore('/'),
                                        color = palette.text,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = savedUrl,
                                        color = palette.muted,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "刷新仓库",
                                    tint = palette.muted,
                                    modifier = Modifier.size(16.dp),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "移除仓库",
                                    tint = palette.muted.copy(alpha = 0.78f),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { repo.removeRepoUrl(savedUrl) },
                                )
                            }
                        }
                        if (repoUrls.isNotEmpty()) SettingsRowDivider(palette)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .glassPressable(
                                    onClick = {
                                        handleFetchOrInstallUrl(VeneraBuiltinSources.VENERA_OFFICIAL_REPO_URL)
                                    },
                                    shape = RoundedCornerShape(0.dp),
                                    tier = GlassPressTier.Row,
                                    enabled = busyMessage == null,
                                    isDarkSurface = isDark,
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = "同步 Venera 官方源库",
                                color = accent,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = palette.muted.copy(alpha = 0.62f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        SettingsRowDivider(palette)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .glassPressable(
                                    onClick = {
                                        jsFilePicker.launch(arrayOf("text/javascript", "application/javascript", "text/plain", "*/*"))
                                    },
                                    shape = RoundedCornerShape(0.dp),
                                    tier = GlassPressTier.Row,
                                    enabled = busyMessage == null,
                                    isDarkSurface = isDark,
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = "从本地导入 .js 脚本",
                                color = palette.text,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = palette.muted.copy(alpha = 0.62f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    // Flat single-layer IosSettingsSection for fetched catalog entries (ZERO inner gray boxes!)
                    if (fetchedRepoEntries.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                            ) {
                                Text(
                                    text = "可安装书源（${fetchedRepoEntries.size}）",
                                    color = palette.muted,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "收起",
                                    color = accent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.clickable { fetchedRepoEntries = emptyList() },
                                )
                            }
                            IosSettingsSection(
                                palette = palette,
                            ) {
                                fetchedRepoEntries.forEachIndexed { idx, entry ->
                                    if (idx > 0) SettingsRowDivider(palette)
                                    val installed = sources.firstOrNull {
                                        it.updateUrl == entry.resolvedScriptUrl || it.name == entry.name
                                    }
                                    val isLatest = installed != null && installed.version == entry.version
                                    val btnLabel = when {
                                        installed == null -> "安装"
                                        installed.version != entry.version -> "更新"
                                        else -> "已安装"
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 52.dp)
                                            .glassPressable(
                                                onClick = {
                                                    scope.launch {
                                                        busyMessage = "正在安装「${entry.name}」…"
                                                        statusMessage = null
                                                        runCatching {
                                                            repo.installFromUrl(
                                                                scriptUrl = entry.resolvedScriptUrl,
                                                                repoUrl = fetchedRepoTitle,
                                                                description = entry.description,
                                                            )
                                                        }.onSuccess { rec ->
                                                            statusIsError = false
                                                            statusMessage = "已安装「${rec.name}」v${rec.version}"
                                                        }.onFailure { err ->
                                                            statusIsError = true
                                                            statusMessage = "安装「${entry.name}」失败：${err.message}"
                                                        }
                                                        busyMessage = null
                                                    }
                                                },
                                                shape = RoundedCornerShape(0.dp),
                                                tier = GlassPressTier.Row,
                                                enabled = busyMessage == null,
                                                isDarkSurface = isDark,
                                            )
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = entry.name,
                                                    color = palette.text,
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "v${entry.version}",
                                                    color = palette.muted,
                                                    fontSize = 11.5.sp,
                                                    maxLines = 1,
                                                )
                                            }
                                            if (entry.description.isNotBlank()) {
                                                Text(
                                                    text = entry.description,
                                                    color = palette.muted,
                                                    fontSize = 11.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        Text(
                                            text = btnLabel,
                                            color = if (isLatest) palette.muted.copy(alpha = 0.72f) else accent,
                                            fontSize = 13.sp,
                                            fontWeight = if (isLatest) FontWeight.Normal else FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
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
                    isOriginCapturePending = captureOriginCard != null,
                    isRobolectric = isRobolectric,
                    palette = palette,
                    style = readingStyle,
                    heroAccentColor = SettingsHeroTheme.primary,
                    backdrop = hubGlassEnv.backdrop,
                    preBlurredBackdrops = hubGlassEnv.preBlurredBackdrops,
                    preBlurredLayers = hubGlassEnv.preBlurredLayers,
                    originShellLayer = originCardShellLayer,
                    originContentLayer = originCardContentLayer,
                    childFrozenLayer = childFrozenLayer,
                    shellState = originCardShellState,
                    contentState = originCardContentState,
                    childState = childLayerState,
                    cardOriginCornerPx = cardOriginCornerPx,
                    screenCornerRadiusPx = screenCornerRadiusPx,
                    childContent = { childPageContent(overlayChild) },
                )
            } else if (activeChildPage == overlayChild || isRobolectric) {
                childPageContent(overlayChild)
            }
        }
    }

    // Apple iOS 26 Live Liquid Glass InWindowVitroBottomSheet: Per-source Settings
    VeneraSourceSettingsSheet(
        visible = activeSettingsSource != null,
        source = activeSettingsSource ?: lastSettingsSource,
        repo = repo,
        palette = palette,
        backdrop = resolvedSheetBackdrop,
        onDismiss = { activeSettingsSource = null },
    )

    // Apple iOS 26 Live Liquid Glass InWindowVitroBottomSheet: Per-source Account Login / Cookie / Logout
    val liveAuthSource = (activeAuthSource ?: lastAuthSource)?.let { src ->
        sources.firstOrNull { it.key == src.key } ?: src
    }
    VeneraSourceAccountSheet(
        visible = activeAuthSource != null,
        source = liveAuthSource,
        repo = repo,
        palette = palette,
        backdrop = resolvedSheetBackdrop,
        onOpenWebviewLogin = {
            val target = liveAuthSource
            activeAuthSource = null
            if (target != null) activeWebviewAuthSource = target
        },
        onDismiss = { activeAuthSource = null },
    )

    // Apple iOS 26 Live Liquid Glass InWindowVitroBottomSheet: In-app WebView Login
    VeneraWebviewLoginSheet(
        visible = activeWebviewAuthSource != null,
        source = activeWebviewAuthSource ?: lastWebviewAuthSource,
        repo = repo,
        palette = palette,
        backdrop = resolvedSheetBackdrop,
        onSuccess = { srcName ->
            activeWebviewAuthSource = null
            statusIsError = false
            statusMessage = "「$srcName」WebView 登录成功"
        },
        onDismiss = { activeWebviewAuthSource = null },
    )

    VeneraImportSheet(
        visible = showVeneraImportSheet,
        session = veneraImportSession,
        importing = veneraImporting,
        cancelRequested = veneraCancelRequested,
        progress = veneraImportProgress,
        result = veneraImportResult,
        errorMessage = veneraImportError,
        importSources = importVeneraSources,
        importFavorites = importVeneraFavorites,
        importLoginData = importVeneraLoginData,
        loginConsentPending = veneraLoginConsentPending,
        onImportSourcesChange = { importVeneraSources = it },
        onImportFavoritesChange = { importVeneraFavorites = it },
        onImportLoginDataChange = { importVeneraLoginData = it },
        onLoginConsentPendingChange = { veneraLoginConsentPending = it },
        onStartImport = ::startVeneraImport,
        onDismiss = ::closeVeneraImportSheet,
        palette = palette,
        backdrop = resolvedSheetBackdrop,
    )
    }
}

@Composable
private fun ComicSourceHubStatCell(
    value: String,
    label: String,
    valueColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier,
    ) {
        Text(
            text = value,
            color = valueColor,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            style = TabularNumStyle,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Text(
            text = label,
            color = mutedColor,
            fontSize = 11.5.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun ComicSourcesHubNavRow(
    title: String,
    trailingText: String,
    icon: ImageVector,
    iconTint: Color,
    palette: AppPalette,
    showChevron: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val isDark = !palette.isLight
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressBackground by animateColorAsState(
        targetValue = if (pressed && enabled) {
            Color.Black.copy(alpha = if (isDark) 0.14f else 0.055f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 120),
        label = "comicSourcesHubRowPress",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .background(pressBackground)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconTint.copy(alpha = if (isDark) 0.18f else 0.14f)),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = title,
            color = palette.text.copy(alpha = if (enabled) 1f else 0.45f),
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailingText.isNotEmpty()) {
            Text(
                text = trailingText,
                color = palette.muted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = palette.muted.copy(alpha = 0.62f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SourceMiniActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .glassPressable(
                onClick = onClick,
                shape = CircleShape,
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = isDark,
            )
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 5.5.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun VeneraImportSheet(
    visible: Boolean,
    session: VeneraImportSession?,
    importing: Boolean,
    cancelRequested: Boolean,
    progress: VeneraImportProgress?,
    result: VeneraImportResult?,
    errorMessage: String?,
    importSources: Boolean,
    importFavorites: Boolean,
    importLoginData: Boolean,
    loginConsentPending: Boolean,
    onImportSourcesChange: (Boolean) -> Unit,
    onImportFavoritesChange: (Boolean) -> Unit,
    onImportLoginDataChange: (Boolean) -> Unit,
    onLoginConsentPendingChange: (Boolean) -> Unit,
    onStartImport: () -> Unit,
    onDismiss: () -> Unit,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
) {
    val isDark = !palette.isLight
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val neutralOrbBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
    val danger = Color(0xFFE5484D)
    val preview = session?.preview
    val canStart = preview != null &&
        !importing &&
        result == null &&
        !loginConsentPending &&
        (importSources || importFavorites || importLoginData)
    val headerActionLabel = when {
        result != null -> "完成"
        importing -> "取消"
        else -> "导入"
    }
    val headerActionEnabled = result != null || importing || canStart
    val headerActionColor = when {
        result != null || canStart -> palette.primary
        importing -> danger
        else -> palette.text.copy(alpha = if (palette.isLight) 0.08f else 0.12f)
    }
    val animatedHeaderActionColor by animateColorAsState(
        targetValue = headerActionColor.copy(
            alpha = when {
                result != null || canStart -> if (palette.isLight) 0.94f else 0.90f
                importing -> if (palette.isLight) 0.14f else 0.20f
                else -> headerActionColor.alpha
            },
        ),
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "veneraImportHeaderActionBg",
    )
    val headerActionTextColor by animateColorAsState(
        targetValue = when {
            result != null || canStart -> Color.White
            importing -> danger
            else -> palette.text.copy(alpha = 0.36f)
        },
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "veneraImportHeaderActionText",
    )

    InWindowVitroBottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = 75f,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 18.dp,
        verticalPadding = 14.dp,
        preferOpaqueIosSheet = false,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(34.dp)
                    .glassPressable(
                        onClick = onDismiss,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .clip(CircleShape)
                    .background(neutralOrbBg),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = if (importing) "取消导入" else "关闭",
                    tint = palette.text.copy(alpha = 0.78f),
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = "导入 Venera 数据",
                color = palette.text,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center),
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(34.dp)
                    .glassPressable(
                        onClick = {
                            if (result != null || importing) onDismiss() else onStartImport()
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = headerActionEnabled,
                        isDarkSurface = isDark,
                        contentDescription = headerActionLabel,
                    )
                    .clip(CircleShape)
                    .background(animatedHeaderActionColor)
                    .padding(horizontal = 15.dp),
            ) {
                Text(
                    text = headerActionLabel,
                    color = headerActionTextColor,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val powerSave = LocalPowerSaveMode.current
        val scrollState = rememberScrollState()
        val overscrollModifier = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 600.dp)
                    .then(overscrollModifier)
                    .verticalScroll(scrollState)
                    .padding(top = 2.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    result != null -> {
                        VeneraImportResultSummary(
                            result = result,
                            palette = palette,
                            accent = accent,
                        )
                    }

                    preview != null -> {
                        VeneraImportPreviewStats(
                            preview = preview,
                            palette = palette,
                            accent = accent,
                        )

                        Text(
                            text = "仅补充缺失项，不覆盖已有阅读进度、Cookie 与登录状态。",
                            color = palette.muted,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        if (preview.historyCount > 0) {
                            Text(
                                text = "历史记录 ${preview.historyCount} 条仅供预览，本次不会导入。",
                                color = palette.muted,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                        if (preview.localComicCount > 0) {
                            Text(
                                text = "本地漫画 ${preview.localComicCount} 本不在导入范围。",
                                color = palette.muted,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                        if (preview.unresolvedComicCount > 0) {
                            Text(
                                text = "${preview.unresolvedComicCount} 本收藏缺少对应书源，导入时会跳过。",
                                color = danger,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }

                        SettingsRowDivider(palette)
                        VeneraImportOptionRow(
                            title = "书源脚本",
                            detail = "导入备份中的漫画书源",
                            checked = importSources,
                            enabled = !importing,
                            palette = palette,
                            onCheckedChange = onImportSourcesChange,
                        )
                        SettingsRowDivider(palette)
                        VeneraImportOptionRow(
                            title = "书架与收藏",
                            detail = "文件夹转为自定义书架，收藏漫画加入书架",
                            checked = importFavorites,
                            enabled = !importing,
                            palette = palette,
                            onCheckedChange = onImportFavoritesChange,
                        )
                        SettingsRowDivider(palette)
                        VeneraImportOptionRow(
                            title = "登录数据与 Cookie",
                            detail = "包含账号、密码、Cookie 与书源数据",
                            checked = importLoginData || loginConsentPending,
                            enabled = !importing,
                            palette = palette,
                            onCheckedChange = { requested ->
                                if (requested) {
                                    onLoginConsentPendingChange(true)
                                } else {
                                    onLoginConsentPendingChange(false)
                                    onImportLoginDataChange(false)
                                }
                            },
                        )

                        if (loginConsentPending && !importLoginData) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 4.dp),
                            ) {
                                Text(
                                    text = "登录数据属于敏感信息。确认后才会读取并合并账号、密码、Cookie 与每源数据；已有值不会被覆盖。",
                                    color = danger,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    SourceMiniActionPill(
                                        icon = Icons.Rounded.Close,
                                        label = "取消",
                                        tint = palette.text.copy(alpha = 0.72f),
                                        bg = neutralOrbBg,
                                        isDark = isDark,
                                        onClick = { onLoginConsentPendingChange(false) },
                                    )
                                    SourceMiniActionPill(
                                        icon = Icons.Rounded.CheckCircle,
                                        label = "确认导入",
                                        tint = danger,
                                        bg = danger.copy(alpha = if (palette.isLight) 0.10f else 0.16f),
                                        isDark = isDark,
                                        onClick = {
                                            onLoginConsentPendingChange(false)
                                            onImportLoginDataChange(true)
                                        },
                                    )
                                }
                            }
                        } else if (importLoginData) {
                            Text(
                                text = "已确认导入登录数据；已有 Cookie、账号与登录状态保持不变。",
                                color = danger,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }

                        if (importing) {
                            VeneraImportProgressRow(
                                progress = progress,
                                cancelRequested = cancelRequested,
                                palette = palette,
                                accent = accent,
                            )
                            Text(
                                text = "取消后，已完成的导入项会保留；再次导入只会补充缺失项。",
                                color = palette.muted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = danger,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun VeneraImportPreviewStats(
    preview: com.squartor.reader.comic.VeneraImportPreview,
    palette: AppPalette,
    accent: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            ComicSourceHubStatCell(
                value = preview.sourceCount.toString(),
                label = "书源脚本",
                valueColor = accent,
                mutedColor = palette.muted,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .width(0.6.dp)
                    .height(34.dp)
                    .background(palette.text.copy(alpha = if (palette.isLight) 0.08f else 0.10f)),
            )
            ComicSourceHubStatCell(
                value = preview.sourceDataCount.toString(),
                label = "书源数据",
                valueColor = palette.text,
                mutedColor = palette.muted,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .width(0.6.dp)
                    .height(34.dp)
                    .background(palette.text.copy(alpha = if (palette.isLight) 0.08f else 0.10f)),
            )
            ComicSourceHubStatCell(
                value = preview.folderCount.toString(),
                label = "书架",
                valueColor = palette.text,
                mutedColor = palette.muted,
                modifier = Modifier.weight(1f),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.6.dp)
                .background(palette.text.copy(alpha = if (palette.isLight) 0.06f else 0.08f)),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            ComicSourceHubStatCell(
                value = preview.comicCount.toString(),
                label = "收藏漫画",
                valueColor = palette.text,
                mutedColor = palette.muted,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .width(0.6.dp)
                    .height(34.dp)
                    .background(palette.text.copy(alpha = if (palette.isLight) 0.08f else 0.10f)),
            )
            ComicSourceHubStatCell(
                value = preview.cookieCount.toString(),
                label = "Cookie",
                valueColor = palette.text,
                mutedColor = palette.muted,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .width(0.6.dp)
                    .height(34.dp)
                    .background(palette.text.copy(alpha = if (palette.isLight) 0.08f else 0.10f)),
            )
            ComicSourceHubStatCell(
                value = preview.historyCount.toString(),
                label = "历史·不导入",
                valueColor = palette.muted,
                mutedColor = palette.muted,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun VeneraImportOptionRow(
    title: String,
    detail: String,
    checked: Boolean,
    enabled: Boolean,
    palette: AppPalette,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = title,
                color = palette.text.copy(alpha = if (enabled) 1f else 0.45f),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = detail,
                color = palette.muted.copy(alpha = if (enabled) 1f else 0.55f),
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
        }
        Ios27GlassToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = palette,
            enabled = enabled,
        )
    }
}

@Composable
private fun VeneraImportProgressRow(
    progress: VeneraImportProgress?,
    cancelRequested: Boolean,
    palette: AppPalette,
    accent: Color,
) {
    val fraction = progress?.let {
        if (it.total > 0) it.current.toFloat() / it.total.toFloat() else 0f
    }?.coerceIn(0f, 1f) ?: 0f
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
        label = "veneraImportProgress",
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            CircularProgressIndicator(
                color = accent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = if (cancelRequested) "正在取消…" else progress?.message ?: "正在准备…",
                color = if (cancelRequested) Color(0xFFE5484D) else palette.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (progress != null && progress.total > 0) {
                Text(
                    text = "${progress.current}/${progress.total}",
                    color = palette.muted,
                    fontSize = 12.sp,
                    style = TabularNumStyle,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(palette.text.copy(alpha = if (palette.isLight) 0.08f else 0.12f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction.coerceIn(0f, 1f))
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
    }
}

@Composable
private fun VeneraImportResultSummary(
    result: VeneraImportResult,
    palette: AppPalette,
    accent: Color,
) {
    val success = result.sourcesImported +
        result.sourceDataImported +
        result.cookiesImported +
        result.loginValidated +
        result.favoritesImported
    val existing = result.sourcesSkipped + result.cookiesSkipped + result.favoritesExisting
    val skipped = result.sourceDataSkipped + result.favoritesSkipped + result.cookiesExpired
    val failed = result.sourcesFailed +
        result.sourceDataFailed +
        result.loginFailed +
        result.favoritesFailed

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 4.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = "导入完成",
            color = palette.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        ComicSourceHubStatCell(
            value = success.toString(),
            label = "成功",
            valueColor = accent,
            mutedColor = palette.muted,
            modifier = Modifier.weight(1f),
        )
        ComicSourceHubStatCell(
            value = existing.toString(),
            label = "已有",
            valueColor = palette.text,
            mutedColor = palette.muted,
            modifier = Modifier.weight(1f),
        )
        ComicSourceHubStatCell(
            value = skipped.toString(),
            label = "跳过",
            valueColor = palette.text,
            mutedColor = palette.muted,
            modifier = Modifier.weight(1f),
        )
        ComicSourceHubStatCell(
            value = failed.toString(),
            label = "失败",
            valueColor = if (failed > 0) Color(0xFFE5484D) else palette.text,
            mutedColor = palette.muted,
            modifier = Modifier.weight(1f),
        )
    }

    SettingsRowDivider(palette)
    VeneraImportSummaryLine(
        title = "书源脚本",
        detail = "新增 ${result.sourcesImported} · 已有 ${result.sourcesSkipped} · 失败 ${result.sourcesFailed}",
        palette = palette,
    )
    VeneraImportSummaryLine(
        title = "书架与收藏",
        detail = buildString {
            append("新增 ${result.favoritesImported} · 已有 ${result.favoritesExisting}")
            append(" · 跳过 ${result.favoritesSkipped} · 失败 ${result.favoritesFailed}")
            if (result.favoritesFallback > 0) append(" · 元数据兜底 ${result.favoritesFallback}")
        },
        palette = palette,
    )
    VeneraImportSummaryLine(
        title = "登录数据",
        detail = buildString {
            append("Cookie ${result.cookiesImported} · 书源数据 ${result.sourceDataImported}")
            append(" · 登录验证 ${result.loginValidated}")
            append(" · 失败 ${result.sourceDataFailed + result.loginFailed}")
            if (result.cookiesExpired > 0) append(" · 过期 ${result.cookiesExpired}")
        },
        palette = palette,
    )
    Text(
        text = "历史记录未导入；已有阅读进度、Cookie 与登录状态均未覆盖。",
        color = palette.muted,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun VeneraImportSummaryLine(
    title: String,
    detail: String,
    palette: AppPalette,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Text(
            text = title,
            color = palette.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = detail,
            color = palette.muted,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
        )
    }
}

@Composable
private fun VeneraSourceSettingsSheet(
    visible: Boolean,
    source: VeneraSourceRecord?,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val isDark = !palette.isLight
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val fieldBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.09f)
    val neutralOrbBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)

    InWindowVitroBottomSheet(
        visible = visible && source != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = 70f,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 18.dp,
        verticalPadding = 14.dp,
        preferOpaqueIosSheet = false,
    ) {
        val target = source ?: return@InWindowVitroBottomSheet
        val savedValues = remember(target.key) {
            mutableStateMapOf<String, Any?>().apply {
                putAll(repo.loadSourceSettings(target.key))
            }
        }
        var callbackStatus by remember(target.key) { mutableStateOf<String?>(null) }

        // Apple iOS 26 3-segment Sheet Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(34.dp)
                    .glassPressable(
                        onClick = onDismiss,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .clip(CircleShape)
                    .background(neutralOrbBg),
            ) {
                Icon(Icons.Rounded.Close, "关闭", tint = palette.text, modifier = Modifier.size(16.dp))
            }
            Text(
                text = "${target.name} · 源设置",
                color = palette.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        val settingsPowerSave = LocalPowerSaveMode.current
        val settingsScrollState = rememberScrollState()
        val settingsOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = settingsPowerSave)
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .then(settingsOverscrollMod)
                .verticalScroll(settingsScrollState)
                .padding(top = 2.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            target.settingsSchema.forEach { item ->
                when (item.type) {
                    "switch" -> {
                        val cur = (savedValues[item.key] as? Boolean)
                            ?: (savedValues[item.key]?.toString()?.equals("true", ignoreCase = true))
                            ?: item.defaultValue.equals("true", ignoreCase = true)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = item.title,
                                color = palette.text,
                                fontSize = 13.5.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Ios27GlassToggle(
                                checked = cur,
                                onCheckedChange = { next ->
                                    savedValues[item.key] = next
                                    repo.saveSourceSetting(target.key, item.key, next)
                                },
                                palette = palette,
                            )
                        }
                    }

                    "select" -> {
                        val cur = savedValues[item.key]?.toString() ?: item.defaultValue
                        val visibleOpts = item.options.take(5)
                        val selectedIdx = visibleOpts.indexOfFirst { it.value == cur }.coerceAtLeast(0)
                        val thumbFrac by animateFloatAsState(
                            targetValue = selectedIdx.toFloat(),
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                            label = "srcSettingSegSlide_${item.key}",
                        )
                        val segThumbBg = if (isDark) accent.copy(alpha = 0.24f) else accent.copy(alpha = 0.16f)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(text = item.title, color = palette.muted, fontSize = 12.5.sp)
                            if (visibleOpts.isNotEmpty()) {
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(36.dp)
                                        .clip(CircleShape)
                                        .background(fieldBg)
                                        .padding(3.dp),
                                ) {
                                    val cellW = maxWidth / visibleOpts.size.toFloat()
                                    Box(
                                        modifier = Modifier
                                            .width(cellW)
                                            .fillMaxHeight()
                                            .graphicsLayer {
                                                translationX = cellW.toPx() * thumbFrac
                                            }
                                            .clip(CircleShape)
                                            .background(segThumbBg),
                                    )
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        visibleOpts.forEach { opt ->
                                            val selected = cur == opt.value
                                            val labelColor by animateColorAsState(
                                                targetValue = if (selected) accent else palette.text,
                                                animationSpec = tween(durationMillis = 160),
                                                label = "srcSettingSegText_${item.key}_${opt.value}",
                                            )
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .clip(CircleShape)
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                    ) {
                                                        if (cur != opt.value) {
                                                            savedValues[item.key] = opt.value
                                                            repo.saveSourceSetting(target.key, item.key, opt.value)
                                                        }
                                                    }
                                                    .padding(horizontal = 6.dp),
                                            ) {
                                                Text(
                                                    text = opt.text,
                                                    color = labelColor,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "callback" -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = item.title,
                                color = palette.text,
                                fontSize = 13.5.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .glassPressable(
                                        onClick = {
                                            scope.launch {
                                                callbackStatus = "执行中…"
                                                runCatching { repo.runSettingCallback(target.key, item.key) }
                                                    .onSuccess { callbackStatus = "已执行「${item.title}」" }
                                                    .onFailure { callbackStatus = "执行失败：${it.message}" }
                                            }
                                        },
                                        shape = CircleShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        isDarkSurface = isDark,
                                    )
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.18f))
                                    .padding(horizontal = 13.dp, vertical = 6.5.dp),
                            ) {
                                Text(
                                    text = item.buttonText.ifBlank { "执行" },
                                    color = accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    else -> {
                        val cur = savedValues[item.key]?.toString() ?: item.defaultValue
                        SheetInputField(
                            label = item.title,
                            value = cur,
                            onValueChange = { next ->
                                savedValues[item.key] = next
                                repo.saveSourceSetting(target.key, item.key, next)
                            },
                            palette = palette,
                            fieldBg = fieldBg,
                            accent = accent,
                        )
                    }
                }
            }

            if (!callbackStatus.isNullOrBlank()) {
                Text(text = callbackStatus.orEmpty(), color = accent, fontSize = 12.sp)
            }
        }
        }
    }
}

@Composable
private fun VeneraSourceAccountSheet(
    visible: Boolean,
    source: VeneraSourceRecord?,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    onOpenWebviewLogin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val readingStyle = LocalReadingStyle.current
    val isDark = !palette.isLight
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val fieldBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.09f)
    val neutralOrbBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)

    InWindowVitroBottomSheet(
        visible = visible && source != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = 70f,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 18.dp,
        verticalPadding = 14.dp,
        preferOpaqueIosSheet = false,
    ) {
        val target = source ?: return@InWindowVitroBottomSheet
        val isLight = palette.isLight
        var username by remember(target.key) { mutableStateOf("") }
        var password by remember(target.key) { mutableStateOf("") }
        val cookieFieldValues = remember(target.key) {
            mutableStateMapOf<String, String>().apply {
                target.cookieLoginFields.forEach { put(it, "") }
            }
        }
        var loading by remember(target.key) { mutableStateOf(false) }
        var feedback by remember(target.key) { mutableStateOf<String?>(null) }

        val canPasswordLogin = !target.isLoggedIn && target.hasPasswordLogin && !loading && username.isNotBlank()
        val canCookieLogin = !target.isLoggedIn && !target.hasPasswordLogin &&
            target.hasCookieLogin && target.cookieLoginFields.isNotEmpty() &&
            !loading && target.cookieLoginFields.any { cookieFieldValues[it].orEmpty().isNotBlank() }
        val showHeaderPrimaryAction = !target.isLoggedIn &&
            (target.hasPasswordLogin || (target.hasCookieLogin && target.cookieLoginFields.isNotEmpty()))
        val headerActionEnabled = if (target.hasPasswordLogin) canPasswordLogin else canCookieLogin
        val headerActionLabel = when {
            loading && target.hasPasswordLogin -> "登录中"
            loading -> "校验中"
            target.hasPasswordLogin -> "登录"
            else -> "校验"
        }
        val submitAccountAction: () -> Unit = {
            if (target.hasPasswordLogin) {
                scope.launch {
                    loading = true
                    feedback = null
                    runCatching { repo.loginWithPassword(target.key, username.trim(), password) }
                        .onSuccess { onDismiss() }
                        .onFailure { feedback = "登录失败：${it.message}" }
                    loading = false
                }
            } else if (target.hasCookieLogin && target.cookieLoginFields.isNotEmpty()) {
                scope.launch {
                    loading = true
                    feedback = null
                    val vals = target.cookieLoginFields.map { cookieFieldValues[it].orEmpty().trim() }
                    runCatching { repo.loginWithCookies(target.key, vals) }
                        .onSuccess { ok ->
                            if (ok) onDismiss() else feedback = "Cookie 校验未通过，请检查填写内容"
                        }
                        .onFailure { feedback = "校验失败：${it.message}" }
                    loading = false
                }
            }
        }

        // Apple iOS 26 3-segment Sheet Navigation Header: [×]   <书源> · 账号   [登录/校验]
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(34.dp)
                    .glassPressable(
                        onClick = onDismiss,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .clip(CircleShape)
                    .background(neutralOrbBg),
            ) {
                Icon(Icons.Rounded.Close, "关闭", tint = palette.text.copy(alpha = 0.78f), modifier = Modifier.size(16.dp))
            }
            Text(
                text = "${target.name} · 账号",
                color = palette.text,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center),
            )
            if (showHeaderPrimaryAction) {
                val headerBtnBg by animateColorAsState(
                    targetValue = if (headerActionEnabled) {
                        palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
                    } else {
                        palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
                    },
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                    label = "accountHeaderBtnBg",
                )
                val headerBtnTextColor by animateColorAsState(
                    targetValue = if (headerActionEnabled) Color.White else palette.text.copy(alpha = 0.36f),
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                    label = "accountHeaderBtnText",
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .height(34.dp)
                        .glassPressable(
                            onClick = submitAccountAction,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = headerActionEnabled,
                            isDarkSurface = isDark,
                            contentDescription = headerActionLabel,
                        )
                        .clip(CircleShape)
                        .background(headerBtnBg)
                        .padding(horizontal = 15.dp),
                ) {
                    Text(
                        text = headerActionLabel,
                        color = headerBtnTextColor,
                        style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val accountPowerSave = LocalPowerSaveMode.current
        val accountScrollState = rememberScrollState()
        val accountOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = accountPowerSave)
        val secondaryStripBg = if (isLight) Color.Black.copy(alpha = 0.045f) else Color.White.copy(alpha = 0.075f)
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .then(accountOverscrollMod)
                .verticalScroll(accountScrollState)
                .padding(top = 2.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (target.isLoggedIn) {
                Text(
                    text = "当前已登录${if (target.loggedInUsername.isNotBlank()) " · ${target.loggedInUsername}" else ""}",
                    color = accent,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFE5484D).copy(alpha = if (isLight) 0.10f else 0.16f))
                        .glassPressable(
                            onClick = {
                                scope.launch {
                                    loading = true
                                    runCatching { repo.logout(target.key) }
                                        .onSuccess { feedback = "已退出登录" }
                                        .onFailure { feedback = "退出失败：${it.message}" }
                                    loading = false
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            tier = GlassPressTier.CapsuleItem,
                            enabled = !loading,
                            isDarkSurface = isDark,
                        ),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = Color(0xFFE5484D), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("退出登录", color = Color(0xFFE5484D), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                if (target.hasPasswordLogin) {
                    SheetInputField(
                        label = "账号",
                        placeholder = "输入账号或邮箱",
                        value = username,
                        onValueChange = { username = it },
                        palette = palette,
                        fieldBg = fieldBg,
                        accent = accent,
                    )
                    SheetInputField(
                        label = "密码",
                        placeholder = "输入密码",
                        value = password,
                        onValueChange = { password = it },
                        palette = palette,
                        fieldBg = fieldBg,
                        accent = accent,
                        isPassword = true,
                    )
                } else if (target.hasCookieLogin && target.cookieLoginFields.isNotEmpty()) {
                    target.cookieLoginFields.forEach { field ->
                        SheetInputField(
                            label = field,
                            placeholder = "输入 $field",
                            value = cookieFieldValues[field].orEmpty(),
                            onValueChange = { cookieFieldValues[field] = it },
                            palette = palette,
                            fieldBg = fieldBg,
                            accent = accent,
                        )
                    }
                }

                if (target.hasWebviewLogin && target.webviewLoginUrl.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(secondaryStripBg)
                            .glassPressable(
                                onClick = onOpenWebviewLogin,
                                shape = RoundedCornerShape(16.dp),
                                tier = GlassPressTier.CapsuleItem,
                                enabled = !loading,
                                isDarkSurface = isDark,
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "打开网页登录",
                            color = accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            if (!feedback.isNullOrBlank()) {
                Text(
                    text = feedback.orEmpty(),
                    color = Color(0xFFE5484D),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        }
    }
}

@Composable
private fun SheetInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    palette: AppPalette,
    fieldBg: Color,
    accent: Color,
    placeholder: String = "输入$label",
    isPassword: Boolean = false,
) {
    val isLight = palette.isLight
    var focused by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(fieldBg)
            .then(
                if (focused) {
                    Modifier.border(
                        width = 1.dp,
                        color = accent.copy(alpha = if (isLight) 0.45f else 0.58f),
                        shape = RoundedCornerShape(16.dp),
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 15.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            color = palette.muted.copy(alpha = 0.82f),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(end = 12.dp),
        )
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .clipToBounds(),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = palette.muted.copy(alpha = 0.58f),
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                visualTransformation = if (isPassword && !passwordVisible) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                textStyle = TextStyle(
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
                cursorBrush = SolidColor(accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            )
        }
        if (value.isNotEmpty()) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onValueChange("") },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "清空$label",
                    tint = palette.text.copy(alpha = 0.58f),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun VeneraWebviewLoginSheet(
    visible: Boolean,
    source: VeneraSourceRecord?,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    onSuccess: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val isDark = !palette.isLight
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val neutralOrbBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)

    InWindowVitroBottomSheet(
        visible = visible && source != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = 72f,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 14.dp,
        verticalPadding = 12.dp,
        preferOpaqueIosSheet = false,
    ) {
        val target = source ?: return@InWindowVitroBottomSheet
        var currentUrl by remember(target.key) { mutableStateOf(target.webviewLoginUrl) }
        var currentTitle by remember(target.key) { mutableStateOf("") }

        // Apple iOS 26 3-segment Sheet Header: [×]   网页登录   [完成]
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(34.dp)
                    .glassPressable(
                        onClick = onDismiss,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .clip(CircleShape)
                    .background(neutralOrbBg),
            ) {
                Icon(Icons.Rounded.Close, "关闭", tint = palette.text, modifier = Modifier.size(16.dp))
            }

            Text(
                text = "${target.name} · 网页登录",
                color = palette.text,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center),
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(34.dp)
                    .glassPressable(
                        onClick = {
                            val cookieHeader = CookieManager.getInstance().getCookie(currentUrl)
                            scope.launch {
                                val ok = runCatching {
                                    repo.checkWebviewLogin(target.key, currentUrl, currentTitle, cookieHeader)
                                }.getOrDefault(false)
                                if (ok) onSuccess(target.name)
                            }
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.18f))
                    .padding(horizontal = 13.dp),
            ) {
                Text("完成", color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(480.dp)
                .clip(RoundedCornerShape(18.dp)),
        ) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        CookieManager.getInstance().setAcceptCookie(true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                val u = url ?: return
                                currentUrl = u
                                currentTitle = view?.title.orEmpty()
                                val cookieHeader = CookieManager.getInstance().getCookie(u)
                                scope.launch {
                                    val ok = runCatching {
                                        repo.checkWebviewLogin(target.key, u, currentTitle, cookieHeader)
                                    }.getOrDefault(false)
                                    if (ok) onSuccess(target.name)
                                }
                            }
                        }
                        loadUrl(target.webviewLoginUrl)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
