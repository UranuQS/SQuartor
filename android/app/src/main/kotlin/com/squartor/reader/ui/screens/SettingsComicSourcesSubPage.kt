package com.squartor.reader.ui.screens

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraBackupImporter
import com.squartor.reader.comic.VeneraImportOptions
import com.squartor.reader.comic.VeneraImportProgress
import com.squartor.reader.comic.VeneraImportResult
import com.squartor.reader.comic.VeneraImportSession
import com.squartor.reader.comic.VeneraRepoIndexEntry
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.novel.LegadoSourceRepository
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
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComicSourcesSubPage(
    style: ReadingStyle,
    onUpdateStyle: (ReadingStyle) -> Unit,
    palette: AppPalette,
    onBack: () -> Unit,
) {
    val anyExtensionEnabled = style.onlineComicExtensionEnabled || style.onlineNovelExtensionEnabled
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val readingStyle = LocalReadingStyle.current
    val isDark = !palette.isLight
    val comicRepo = remember(context, style.onlineComicExtensionEnabled) {
        if (style.onlineComicExtensionEnabled) VeneraSourceRepository.getInstance(context) else null
    }
    val novelRepo = remember(context, style.onlineNovelExtensionEnabled) {
        if (style.onlineNovelExtensionEnabled) LegadoSourceRepository.getInstance(context) else null
    }
    val settingsHostBridge = LocalSettingsHostBridge.current
    val veneraImporter = remember(context, comicRepo) {
        comicRepo?.let { VeneraBackupImporter(context, it) }
    }
    val emptyComicSourcesFlow = remember { MutableStateFlow<List<VeneraSourceRecord>>(emptyList()) }
    val emptyStringListFlow = remember { MutableStateFlow<List<String>>(emptyList()) }
    val emptyRepoEntriesFlow = remember { MutableStateFlow<List<VeneraRepoIndexEntry>>(emptyList()) }
    val emptyNullableStringFlow = remember { MutableStateFlow<String?>(null) }
    val emptyNovelSourcesFlow = remember { MutableStateFlow<List<LegadoBookSource>>(emptyList()) }

    val sources by (comicRepo?.sources ?: emptyComicSourcesFlow).collectAsState()
    val repoUrls by (comicRepo?.repoUrls ?: emptyStringListFlow).collectAsState()
    val cachedRepoEntries by (comicRepo?.cachedRepoEntries ?: emptyRepoEntriesFlow).collectAsState()
    val uiMsg by (comicRepo?.uiMessages ?: emptyNullableStringFlow).collectAsState()

    val novelSources by (novelRepo?.sources ?: emptyNovelSourcesFlow).collectAsState()
    val novelRepoUrls by (novelRepo?.repoUrls ?: emptyStringListFlow).collectAsState()
    var novelUrlOrJsonInput by remember { mutableStateOf("") }
    var novelLoginTargetSource by remember { mutableStateOf<LegadoBookSource?>(null) }
    var novelEditUrlTargetSource by remember { mutableStateOf<LegadoBookSource?>(null) }
    var novelLoginStateVersion by remember { mutableIntStateOf(0) }
    var selectedSourceTab by remember(style.onlineComicExtensionEnabled, style.onlineNovelExtensionEnabled) {
        mutableStateOf(
            if (style.onlineComicExtensionEnabled) SettingsSourceKindTab.Comic
            else SettingsSourceKindTab.LightNovel,
        )
    }

    val defaultRepoUrl = remember(repoUrls) {
        repoUrls.firstOrNull()?.takeIf { it.isNotBlank() }.orEmpty()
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
    var importVeneraHistory by remember { mutableStateOf(true) }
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
        importVeneraHistory = true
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
        val importer = veneraImporter ?: return
        val options = VeneraImportOptions(
            importSources = importVeneraSources,
            importFavorites = importVeneraFavorites,
            importHistory = importVeneraHistory,
            importLoginData = importVeneraLoginData,
        )
        if (!options.importSources && !options.importFavorites && !options.importHistory && !options.importLoginData) return

        veneraImportJob?.cancel()
        veneraImporting = true
        veneraCancelRequested = false
        veneraImportError = null
        veneraImportResult = null
        veneraImportProgress = null
        veneraImportJob = scope.launch {
            try {
                val imported = importer.import(
                    session = session,
                    options = options,
                    existingBooks = bridge.books,
                    onEnsureShelves = bridge.onEnsureCustomShelves,
                    onUpdateBookShelves = bridge.onUpdateBookCustomShelves,
                    onUpsertComic = bridge.onUpsertWebComicBook,
                    onProgress = { progress -> veneraImportProgress = progress },
                    onApplyHistoryProgress = bridge.onApplyImportedComicProgress,
                    onRecordTransientHistory = bridge.onRecordImportedTransientComicHistory,
                )
                veneraImportResult = imported
                session.close()
                if (veneraImportSession === session) veneraImportSession = null
                statusIsError = false
                statusMessage = "漫画备份数据导入完成"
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
        val importer = veneraImporter ?: return@rememberLauncherForActivityResult
        scope.launch {
            busyMessage = "正在读取漫画备份…"
            statusMessage = null
            runCatching { importer.inspect(uri) }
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
                    statusMessage = "无法读取漫画备份：${err.message ?: "未知错误"}"
                }
            busyMessage = null
        }
    }

    // Only auto-refresh a user-configured repository index; never contact any hardcoded third-party URL.
    LaunchedEffect(comicRepo) {
        val activeComicRepo = comicRepo ?: return@LaunchedEffect
        if (activeComicRepo.cachedRepoEntries.value.isEmpty()) {
            val targetUrl = activeComicRepo.repoUrls.value.firstOrNull()?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
            busyMessage = "正在拉取书源仓库列表…"
            runCatching { activeComicRepo.fetchRepoIndex(targetUrl) }
                .onSuccess { entries ->
                    fetchedRepoEntries = entries
                    fetchedRepoTitle = targetUrl
                }
                .onFailure { err ->
                    statusIsError = true
                    statusMessage = "拉取书源仓库失败：${err.message}"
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
        val activeComicRepo = comicRepo ?: return@rememberLauncherForActivityResult
        scope.launch {
            busyMessage = "正在导入本地书源脚本…"
            statusMessage = null
            runCatching {
                val script = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException("无法读取所选文件")
                }
                activeComicRepo.installFromScript(script)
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

    val novelJsonFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val activeNovelRepo = novelRepo ?: return@rememberLauncherForActivityResult
        scope.launch {
            busyMessage = "正在导入本地轻小说书源…"
            statusMessage = null
            runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException("无法读取所选文件")
                }
                activeNovelRepo.importSourcesFromJsonText(text)
            }.onSuccess { count ->
                statusIsError = false
                statusMessage = "已成功导入 $count 个轻小说书源"
            }.onFailure { err ->
                statusIsError = true
                statusMessage = "导入失败：${err.message ?: "JSON 格式错误"}"
            }
            busyMessage = null
        }
    }

    // Smart hub picker accepting both Comic `.js` scripts and Light Novel Legado `.json` files
    val localUnifiedSourcePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busyMessage = "正在识别并导入本地书源…"
            statusMessage = null
            runCatching {
                val rawText = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException("无法读取所选文件")
                }
                val trimmed = rawText.trim().removePrefix("\uFEFF")
                if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                    if (!style.onlineNovelExtensionEnabled) {
                        onUpdateStyle(style.copy(onlineNovelExtensionEnabled = true))
                    }
                    val targetNovelRepo = novelRepo ?: LegadoSourceRepository.getInstance(context)
                    val count = targetNovelRepo.importSourcesFromJsonText(trimmed)
                    "已成功导入 $count 个轻小说书源"
                } else {
                    if (!style.onlineComicExtensionEnabled) {
                        onUpdateStyle(style.copy(onlineComicExtensionEnabled = true))
                    }
                    val targetComicRepo = comicRepo ?: VeneraSourceRepository.getInstance(context)
                    val rec = targetComicRepo.installFromScript(rawText)
                    "已导入漫画书源「${rec.name}」v${rec.version}"
                }
            }.onSuccess { msg ->
                statusIsError = false
                statusMessage = msg
            }.onFailure { err ->
                statusIsError = true
                statusMessage = "导入失败：${err.message ?: "文件格式无法识别"}"
            }
            busyMessage = null
        }
    }

    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val fieldBg = if (palette.isLight) Color(0xFF141C2E).copy(alpha = 0.055f) else Color.White.copy(alpha = 0.08f)
    val rimCol = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.07f)

    fun handleFetchOrInstallUrl(rawUrl: String) {
        val activeComicRepo = comicRepo ?: return
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            statusMessage = null
            if (trimmed.endsWith(".js", ignoreCase = true)) {
                busyMessage = "正在下载并安装书源…"
                runCatching {
                    activeComicRepo.installFromUrl(trimmed)
                }.onSuccess { rec ->
                    inputUrl = ""
                    statusIsError = false
                    statusMessage = "已安装「${rec.name}」v${rec.version}"
                }.onFailure { err ->
                    statusIsError = true
                    statusMessage = "安装失败：${err.message}"
                }
            } else {
                busyMessage = "正在拉取书源仓库索引…"
                runCatching {
                    val entries = activeComicRepo.fetchRepoIndex(trimmed)
                    activeComicRepo.addRepoUrl(trimmed)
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

    fun handleSubmitNovelUrlOrJson(raw: String) {
        val activeNovelRepo = novelRepo ?: return
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            statusMessage = null
            if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                busyMessage = "正在解析轻小说书源 JSON…"
                runCatching { activeNovelRepo.importSourcesFromJsonText(trimmed) }
                    .onSuccess { count ->
                        novelUrlOrJsonInput = ""
                        statusIsError = false
                        statusMessage = "已成功导入 $count 个轻小说书源"
                    }
                    .onFailure { err ->
                        statusIsError = true
                        statusMessage = "解析失败：${err.message ?: "格式错误"}"
                    }
            } else {
                busyMessage = "正在订阅轻小说书源链接…"
                runCatching { activeNovelRepo.importSourcesFromUrl(trimmed) }
                    .onSuccess { count ->
                        novelUrlOrJsonInput = ""
                        statusIsError = false
                        statusMessage = "已同步 $count 个轻小说书源"
                    }
                    .onFailure { err ->
                        statusIsError = true
                        statusMessage = "订阅失败：${err.message ?: "网络或格式错误"}"
                    }
            }
            busyMessage = null
        }
    }

    val density = LocalDensity.current
    val sinkCornerShapesPool = remember { Array(49) { cornerDp -> RoundedCornerShape(cornerDp.dp) } }
    val hubGlassEnv = remember { SettingsCatalogGlassEnv() }
    val childMorph = rememberSettingsNestedChildMorphController<ComicSourcesChildPage, ComicSourcesOriginCard>(
        slotForChild = { it.originCard() },
        cardOriginCornerDp = 22.dp,
        fallbackScreenCornerDp = 36.dp,
    )
    var batchUpdateSummary by remember { mutableStateOf<String?>(null) }

    BackHandler(
        enabled = childMorph.activeChild != null &&
            activeSettingsSource == null &&
            activeAuthSource == null &&
            activeWebviewAuthSource == null &&
            novelLoginTargetSource == null &&
            novelEditUrlTargetSource == null,
    ) {
        childMorph.close()
    }

    val comicEnabledCount = remember(sources) { sources.count { it.enabled } }
    val comicLoggedInCount = remember(sources) { sources.count { it.hasAccount && it.isLoggedIn } }
    val novelEnabledCount = remember(novelSources) { novelSources.count { it.enabled } }
    val novelLoggedInCount = remember(novelSources, novelLoginStateVersion, novelRepo) {
        novelRepo?.let { r -> novelSources.count { r.hasSavedLoginState(it.bookSourceUrl) } } ?: 0
    }
    val totalInstalledCount = sources.size + novelSources.size
    val totalEnabledCount = comicEnabledCount + novelEnabledCount
    val totalLoggedInCount = comicLoggedInCount + novelLoggedInCount
    val totalRepoCount = repoUrls.size + novelRepoUrls.size

    fun handleBatchCheckUpdates() {
        if (busyMessage != null) return
        val updatableComics = if (comicRepo != null) sources.filter { it.updateUrl.isNotBlank() } else emptyList()
        val syncableNovelUrls = if (novelRepo != null) novelRepoUrls else emptyList()
        if (updatableComics.isEmpty() && syncableNovelUrls.isEmpty()) {
            batchUpdateSummary = "暂无可更新源"
            return
        }
        scope.launch {
            busyMessage = "正在检查全部书源更新…"
            batchUpdateSummary = "检查中…"
            statusMessage = null
            var updated = 0
            var failed = 0
            if (comicRepo != null) {
                for (src in updatableComics) {
                    val prevVer = src.version
                    runCatching { comicRepo.installFromUrl(src.updateUrl, src.repoUrl, src.description) }
                        .onSuccess { rec -> if (rec.version != prevVer) updated++ }
                        .onFailure { failed++ }
                }
            }
            if (novelRepo != null) {
                for (savedUrl in syncableNovelUrls) {
                    runCatching { novelRepo.syncSourcesFromUrl(savedUrl) }
                        .onSuccess { changed -> if (changed > 0) updated += changed }
                        .onFailure { failed++ }
                }
            }
            busyMessage = null
            batchUpdateSummary = when {
                updated > 0 -> "已同步 $updated 项"
                failed > 0 -> "$failed 项检查失败"
                else -> "均为最新"
            }
            statusIsError = failed > 0 && updated == 0
            statusMessage = when {
                updated > 0 -> "已更新 / 同步 $updated 项书源"
                failed > 0 -> "有 $failed 项书源更新检查失败"
                else -> "全部书源均为最新版本"
            }
        }
    }

    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val powerSave = LocalPowerSaveMode.current
    val useRealtimeBackdrop = surfaceMaterial.usesRealtimeBackdrop && !powerSave
    val sheetPageBackdrop = rememberGlassBackdrop()
    val resolvedSheetBackdrop = if (useRealtimeBackdrop) sheetPageBackdrop else null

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
                    val scale = childMorph.sinkScale()
                    scaleX = scale
                    scaleY = scale
                    val sinkCornerPx = childMorph.sinkCornerRadiusPx()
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
                    .then(childMorph.originHostModifier()),
            ) {
                // ── Plan A: Single-Screen Zero-Scroll Overview Hub ──
                SubPageScaffold(
                    title = "扩展与书源",
                    palette = palette,
                    onBack = onBack,
                    sectionSpacing = 10.dp,
                    headerGap = 8.dp,
                    bottomPadding = 12.dp,
                    catalogGlassEnv = hubGlassEnv,
                ) {
                    OnlineExtensionsToggleSection(
                        style = style,
                        onUpdateStyle = onUpdateStyle,
                        palette = palette,
                    )

                    AnimatedContent(
                        targetState = anyExtensionEnabled,
                        transitionSpec = {
                            fadeIn(tween(200, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(140, easing = FastOutSlowInEasing))
                        },
                        label = "extensionsHubContentSwitch",
                    ) { extensionsActive ->
                        if (!extensionsActive) {
                            IosSettingsSection(
                                header = "说明",
                                palette = palette,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                showFingerHighlight = false,
                            ) {
                                Text(
                                    text = "应用不内置任何第三方书源与默认仓库链接。开启对应扩展后，可在「书源管理」中订阅书源仓库或导入本地书源；关闭扩展不会删除已加入书架的记录与阅读统计。",
                                    color = palette.muted,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // 1. Compact Liquid Glass Status Overview Card (Comic + Light Novel aggregated)
                            val emeraldCol = if (isDark) Color(0xFF7AD4A6) else Color(0xFF1E9B63)
                            IosSettingsSection(
                                palette = palette,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
                                showFingerHighlight = false,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    ComicSourceHubStatCell(
                                        value = totalInstalledCount.toString(),
                                        label = "已装书源",
                                        valueColor = palette.text,
                                        mutedColor = palette.muted,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(0.6.dp)
                                            .height(30.dp)
                                            .background(palette.text.copy(alpha = if (isDark) 0.10f else 0.08f)),
                                    )
                                    ComicSourceHubStatCell(
                                        value = totalEnabledCount.toString(),
                                        label = "当前启用",
                                        valueColor = accent,
                                        mutedColor = palette.muted,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(0.6.dp)
                                            .height(30.dp)
                                            .background(palette.text.copy(alpha = if (isDark) 0.10f else 0.08f)),
                                    )
                                    ComicSourceHubStatCell(
                                        value = totalLoggedInCount.toString(),
                                        label = "已登录账号",
                                        valueColor = emeraldCol,
                                        mutedColor = palette.muted,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                // Only animate explicit in-page hub progress/status messages (never flash
                                // stale global `comicRepo.uiMessages` left over from earlier browse/JS toasts!).
                                val hubFooterMessage = busyMessage ?: statusMessage?.takeIf { it.isNotBlank() }
                                AnimatedVisibility(
                                    visible = hubFooterMessage != null,
                                    enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                                    exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
                                    label = "hubOverviewFooterAnim",
                                ) {
                                    Column {
                                        Spacer(modifier = Modifier.height(8.dp))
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
                                                text = hubFooterMessage.orEmpty(),
                                                color = if (statusIsError && busyMessage == null && statusMessage != null) Color(0xFFE5484D) else palette.muted,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }

                            // 2. Section 1: 书源管理 (unified Comic + Light Novel secondary subpages)
                            IosSettingsSection(
                                header = "书源管理",
                                palette = palette,
                                showFingerHighlight = false,
                                sheetModifier = childMorph.originCardSheetModifier(ComicSourcesOriginCard.SourceManagement),
                                sheetContentDrawModifier = childMorph.originCardContentCaptureModifier(
                                    ComicSourcesOriginCard.SourceManagement,
                                ),
                            ) {
                                ComicSourcesHubNavRow(
                                    title = "已安装书源",
                                    trailingText = "$totalInstalledCount 个",
                                    icon = Icons.Rounded.Extension,
                                    iconTint = accent,
                                    palette = palette,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        childMorph.open(ComicSourcesChildPage.Installed)
                                    },
                                )
                                SettingsRowDivider(palette)
                                ComicSourcesHubNavRow(
                                    title = "书源仓库与获取",
                                    trailingText = if (totalRepoCount == 0) "未订阅" else "$totalRepoCount 个仓库",
                                    icon = Icons.Rounded.Language,
                                    iconTint = Color(0xFF7DA8F0),
                                    palette = palette,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        childMorph.open(ComicSourcesChildPage.Repositories)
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
                                    title = "导入兼容漫画备份",
                                    trailingText = ".venera",
                                    icon = Icons.Rounded.FolderOpen,
                                    iconTint = accent,
                                    palette = palette,
                                    enabled = style.onlineComicExtensionEnabled && busyMessage == null && settingsHostBridge != null,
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
                                    title = "导入本地书源",
                                    trailingText = ".js / .json",
                                    icon = Icons.Rounded.Add,
                                    iconTint = Color(0xFFE6B27A),
                                    palette = palette,
                                    enabled = busyMessage == null,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        localUnifiedSourcePicker.launch(
                                            arrayOf(
                                                "application/json",
                                                "text/javascript",
                                                "application/javascript",
                                                "text/plain",
                                                "*/*",
                                            ),
                                        )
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
                }
            }
        }

        SettingsNestedChildDimScrim(
            controller = childMorph,
            isLight = palette.isLight,
        )

        val childPageContent: @Composable (ComicSourcesChildPage) -> Unit = { childPage ->
            when (childPage) {
            ComicSourcesChildPage.Installed -> {
                val emeraldCol = if (isDark) Color(0xFF7AD4A6) else Color(0xFF1E9B63)
                var menuTargetSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
                var menuLastSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
                if (menuTargetSource != null) menuLastSource = menuTargetSource
                var menuAnchorRect by remember { mutableStateOf(Rect.Zero) }
                var menuOrbVisibility by remember { mutableFloatStateOf(1f) }
                var reorderMode by remember { mutableStateOf(false) }
                var removingComicKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
                val activeMenuOwnerKey = (menuTargetSource ?: menuLastSource)?.key
                val activeBackdrop = resolvedSheetBackdrop ?: LocalVitroBackdrop.current
                val canReorderCurrentTab = when (selectedSourceTab) {
                    SettingsSourceKindTab.Comic -> style.onlineComicExtensionEnabled && sources.size >= 2
                    SettingsSourceKindTab.LightNovel -> style.onlineNovelExtensionEnabled && novelSources.size >= 2
                }

                LaunchedEffect(selectedSourceTab, canReorderCurrentTab) {
                    menuTargetSource = null
                    if (!canReorderCurrentTab && reorderMode) {
                        reorderMode = false
                    }
                }

                SubPageScaffold(
                    title = "已安装书源",
                    palette = palette,
                    onBack = { childMorph.close() },
                    sectionSpacing = 14.dp,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            SettingsSourceTypeSegmentedPill(
                                selectedTab = selectedSourceTab,
                                comicLabel = "漫画（${sources.size}）",
                                novelLabel = "轻小说（${novelSources.size}）",
                                onSelectTab = { selectedSourceTab = it },
                                palette = palette,
                                accent = accent,
                            )
                        }
                        if (canReorderCurrentTab) {
                            SourceMiniActionPill(
                                icon = Icons.Rounded.SwapVert,
                                label = if (reorderMode) "完成" else "排序",
                                tint = if (reorderMode) Color.White else accent,
                                bg = if (reorderMode) accent else accent.copy(alpha = if (isDark) 0.18f else 0.11f),
                                isDark = isDark,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    reorderMode = !reorderMode
                                },
                            )
                        }
                    }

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

                    AnimatedContent(
                        targetState = selectedSourceTab,
                        transitionSpec = {
                            val dir = if (targetState == SettingsSourceKindTab.LightNovel) 1 else -1
                            (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 8 * dir })
                                .togetherWith(
                                    fadeOut(tween(120, easing = FastOutSlowInEasing)) +
                                        slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 10 * dir },
                                )
                        },
                        label = "installedSourcesTypeSwitch",
                    ) { activeTab ->
                        when (activeTab) {
                            SettingsSourceKindTab.Comic -> {
                                val activeComicRepo = comicRepo
                                if (!style.onlineComicExtensionEnabled || activeComicRepo == null) {
                                    DisabledExtensionInlinePrompt(
                                        title = "在线漫画扩展已关闭",
                                        description = "开启后即可管理漫画书源、登录账号与追更。",
                                        accent = accent,
                                        palette = palette,
                                        onEnable = {
                                            onUpdateStyle(style.copy(onlineComicExtensionEnabled = true))
                                        },
                                    )
                                } else {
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
                                                androidx.compose.runtime.key(src.key) {
                                                var rowHeightPx by remember { mutableFloatStateOf(0f) }
                                                var prevRowIndex by remember { mutableIntStateOf(idx) }
                                                val swapOffsetY = remember { Animatable(0f) }
                                                LaunchedEffect(idx) {
                                                    val delta = prevRowIndex - idx
                                                    prevRowIndex = idx
                                                    if (delta != 0 && rowHeightPx > 1f && !powerSave) {
                                                        swapOffsetY.snapTo(delta * rowHeightPx)
                                                        swapOffsetY.animateTo(
                                                            targetValue = 0f,
                                                            animationSpec = spring(
                                                                dampingRatio = 0.78f,
                                                                stiffness = 460f,
                                                                visibilityThreshold = 0.5f,
                                                            ),
                                                        )
                                                    } else {
                                                        swapOffsetY.snapTo(0f)
                                                    }
                                                }
                                                androidx.compose.animation.AnimatedVisibility(
                                                    visible = src.key !in removingComicKeys,
                                                    enter = androidx.compose.animation.EnterTransition.None,
                                                    exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
                                                    modifier = Modifier
                                                        .zIndex(if (kotlin.math.abs(swapOffsetY.value) > 1f) 2f else 0f)
                                                        .graphicsLayer { translationY = swapOffsetY.value }
                                                        .onSizeChanged { sz ->
                                                            if (sz.height > 0) rowHeightPx = sz.height.toFloat()
                                                        },
                                                ) {
                                                Column(modifier = Modifier.fillMaxWidth()) {
                                                if (idx > 0) SettingsRowDivider(palette)
                                                var rowMoreAnchor by remember(src.key) { mutableStateOf(Rect.Zero) }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .defaultMinSize(minHeight = 60.dp)
                                                        .glassPressable(
                                                            enabled = !reorderMode,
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
                                                    AnimatedContent(
                                                        targetState = reorderMode,
                                                        transitionSpec = {
                                                            (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                                                slideInHorizontally(tween(180, easing = FastOutSlowInEasing)) { if (targetState) it / 4 else -it / 4 })
                                                                .togetherWith(
                                                                    fadeOut(tween(120, easing = FastOutSlowInEasing)) +
                                                                        slideOutHorizontally(tween(120, easing = FastOutSlowInEasing)) { if (targetState) -it / 4 else it / 4 },
                                                                )
                                                        },
                                                        label = "comicSourceReorderTrailing",
                                                    ) { inReorder ->
                                                    if (inReorder) {
                                                        val canMoveUp = idx > 0
                                                        val canMoveDown = idx < sources.lastIndex
                                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                            Box(
                                                                contentAlignment = Alignment.Center,
                                                                modifier = Modifier
                                                                    .size(30.dp)
                                                                    .glassPressable(
                                                                        enabled = canMoveUp,
                                                                        onClick = {
                                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                            activeComicRepo.moveSource(src.key, -1)
                                                                        },
                                                                        shape = CircleShape,
                                                                        tier = GlassPressTier.Orb,
                                                                        isDarkSurface = isDark,
                                                                    )
                                                                    .clip(CircleShape)
                                                                    .background(palette.text.copy(alpha = if (canMoveUp) (if (isDark) 0.10f else 0.07f) else 0.03f)),
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                                                    contentDescription = "上移",
                                                                    tint = if (canMoveUp) palette.text else palette.muted.copy(alpha = 0.35f),
                                                                    modifier = Modifier.size(18.dp),
                                                                )
                                                            }
                                                            Box(
                                                                contentAlignment = Alignment.Center,
                                                                modifier = Modifier
                                                                    .size(30.dp)
                                                                    .glassPressable(
                                                                        enabled = canMoveDown,
                                                                        onClick = {
                                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                            activeComicRepo.moveSource(src.key, 1)
                                                                        },
                                                                        shape = CircleShape,
                                                                        tier = GlassPressTier.Orb,
                                                                        isDarkSurface = isDark,
                                                                    )
                                                                    .clip(CircleShape)
                                                                    .background(palette.text.copy(alpha = if (canMoveDown) (if (isDark) 0.10f else 0.07f) else 0.03f)),
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                                                    contentDescription = "下移",
                                                                    tint = if (canMoveDown) palette.text else palette.muted.copy(alpha = 0.35f),
                                                                    modifier = Modifier.size(18.dp),
                                                                )
                                                            }
                                                        }
                                                    } else {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                        ) {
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
                                                                    activeComicRepo.setSourceEnabled(src.key, enabled)
                                                                },
                                                                palette = rememberSettingsAccentPalette(palette),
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
                                    }
                                }
                            }

                            SettingsSourceKindTab.LightNovel -> {
                                val activeNovelRepo = novelRepo
                                if (!style.onlineNovelExtensionEnabled || activeNovelRepo == null) {
                                    DisabledExtensionInlinePrompt(
                                        title = "在线轻小说扩展已关闭",
                                        description = "开启后即可管理兼容 Legado JSON 的轻小说书源与账号登录态。",
                                        accent = accent,
                                        palette = palette,
                                        onEnable = {
                                            onUpdateStyle(style.copy(onlineNovelExtensionEnabled = true))
                                        },
                                    )
                                } else {
                                    SettingsNovelInstalledSourcesContent(
                                        repo = activeNovelRepo,
                                        sources = novelSources,
                                        loginStateVersion = novelLoginStateVersion,
                                        reorderMode = reorderMode,
                                        palette = palette,
                                        backdrop = activeBackdrop,
                                        onOpenLogin = { novelLoginTargetSource = it },
                                        onEditUrl = { novelEditUrlTargetSource = it },
                                        onRemoveSource = { s ->
                                            activeNovelRepo.removeSource(s.bookSourceUrl)
                                            statusIsError = false
                                            statusMessage = "已移除「${s.bookSourceName}」"
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                val popoverSrc = menuTargetSource ?: menuLastSource
                val popoverItems = remember(popoverSrc, busyMessage, comicRepo, sources) {
                    val s = popoverSrc ?: return@remember emptyList()
                    val activeComicRepo = comicRepo ?: return@remember emptyList()
                    val sIdx = sources.indexOfFirst { it.key == s.key }
                    buildList {
                        if (sIdx > 0) {
                            add(
                                VitroGlassPopoverItem(
                                    label = "上移",
                                    icon = Icons.Rounded.KeyboardArrowUp,
                                    onClick = { activeComicRepo.moveSource(s.key, -1) },
                                ),
                            )
                        }
                        if (sIdx in 0 until sources.lastIndex) {
                            add(
                                VitroGlassPopoverItem(
                                    label = "下移",
                                    icon = Icons.Rounded.KeyboardArrowDown,
                                    onClick = { activeComicRepo.moveSource(s.key, 1) },
                                ),
                            )
                        }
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
                                            runCatching { activeComicRepo.installFromUrl(s.updateUrl, s.repoUrl, s.description) }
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
                                        removingComicKeys = removingComicKeys + s.key
                                        kotlinx.coroutines.delay(240L)
                                        activeComicRepo.removeSource(s.key)
                                        removingComicKeys = removingComicKeys - s.key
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
                    onBack = { childMorph.close() },
                    sectionSpacing = 14.dp,
                ) {
                    SettingsSourceTypeSegmentedPill(
                        selectedTab = selectedSourceTab,
                        comicLabel = "漫画（${repoUrls.size}）",
                        novelLabel = "轻小说（${novelRepoUrls.size}）",
                        onSelectTab = { selectedSourceTab = it },
                        palette = palette,
                        accent = accent,
                    )

                    AnimatedContent(
                        targetState = selectedSourceTab,
                        transitionSpec = {
                            val dir = if (targetState == SettingsSourceKindTab.LightNovel) 1 else -1
                            (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 8 * dir })
                                .togetherWith(
                                    fadeOut(tween(120, easing = FastOutSlowInEasing)) +
                                        slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 10 * dir },
                                )
                        },
                        label = "repoSourcesTypeSwitch",
                    ) { activeTab ->
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            when (activeTab) {
                                SettingsSourceKindTab.Comic -> {
                                    val activeComicRepo = comicRepo
                                    if (!style.onlineComicExtensionEnabled || activeComicRepo == null) {
                                        DisabledExtensionInlinePrompt(
                                            title = "在线漫画扩展已关闭",
                                            description = "开启后即可订阅漫画书源仓库或导入本地 .js 脚本。",
                                            accent = accent,
                                            palette = palette,
                                            onEnable = {
                                                onUpdateStyle(style.copy(onlineComicExtensionEnabled = true))
                                            },
                                        )
                                    } else {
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
                                                val displayHost = savedUrl.substringAfter("://").substringBefore('/').ifBlank { savedUrl }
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
                                                            text = displayHost,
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
                                                            .clickable { activeComicRepo.removeRepoUrl(savedUrl) },
                                                    )
                                                }
                                            }
                                            if (repoUrls.isEmpty()) {
                                                Text(
                                                    text = "暂未添加书源仓库，可在上方粘贴 index.json 仓库链接或直接导入本地 .js 脚本。",
                                                    color = palette.muted,
                                                    fontSize = 13.sp,
                                                    lineHeight = 18.sp,
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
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
                                                                                activeComicRepo.installFromUrl(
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

                                SettingsSourceKindTab.LightNovel -> {
                                    val activeNovelRepo = novelRepo
                                    if (!style.onlineNovelExtensionEnabled || activeNovelRepo == null) {
                                        DisabledExtensionInlinePrompt(
                                            title = "在线轻小说扩展已关闭",
                                            description = "开启后即可粘贴 Legado .json 链接、JSON 文本或导入本地 .json 书源。",
                                            accent = accent,
                                            palette = palette,
                                            onEnable = {
                                                onUpdateStyle(style.copy(onlineNovelExtensionEnabled = true))
                                            },
                                        )
                                    } else {
                                        SettingsNovelReposAndImportContent(
                                            repoUrls = novelRepoUrls,
                                            sourcesCount = novelSources.size,
                                            enabledCount = novelEnabledCount,
                                            urlOrJsonInput = novelUrlOrJsonInput,
                                            onUrlOrJsonInputChange = { novelUrlOrJsonInput = it },
                                            busyMessage = busyMessage,
                                            statusMessage = statusMessage,
                                            statusIsError = statusIsError,
                                            palette = palette,
                                            onSubmitUrlOrJson = ::handleSubmitNovelUrlOrJson,
                                            onRemoveRepoUrl = { savedUrl -> activeNovelRepo.removeRepoUrl(savedUrl) },
                                            onPickLocalJson = {
                                                novelJsonFilePicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                                            },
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

        SettingsNestedChildMorphOverlayHost(
            controller = childMorph,
            palette = palette,
            style = readingStyle,
            heroAccentColor = SettingsHeroTheme.primary,
            catalogGlassEnv = hubGlassEnv,
            childContent = childPageContent,
        )
    }

    // Apple iOS 26 Live Liquid Glass InWindowVitroBottomSheet: Per-source Settings / Account / WebView
    if (comicRepo != null) {
        VeneraSourceSettingsSheet(
            visible = activeSettingsSource != null,
            source = activeSettingsSource ?: lastSettingsSource,
            repo = comicRepo,
            palette = palette,
            backdrop = resolvedSheetBackdrop,
            onDismiss = { activeSettingsSource = null },
        )

        val liveAuthSource = (activeAuthSource ?: lastAuthSource)?.let { src ->
            sources.firstOrNull { it.key == src.key } ?: src
        }
        VeneraSourceAccountSheet(
            visible = activeAuthSource != null,
            source = liveAuthSource,
            repo = comicRepo,
            palette = palette,
            backdrop = resolvedSheetBackdrop,
            onOpenWebviewLogin = {
                val target = liveAuthSource
                activeAuthSource = null
                if (target != null) activeWebviewAuthSource = target
            },
            onDismiss = { activeAuthSource = null },
        )

        VeneraWebviewLoginSheet(
            visible = activeWebviewAuthSource != null,
            source = activeWebviewAuthSource ?: lastWebviewAuthSource,
            repo = comicRepo,
            palette = palette,
            backdrop = resolvedSheetBackdrop,
            onSuccess = { srcName ->
                activeWebviewAuthSource = null
                statusIsError = false
                statusMessage = "「$srcName」WebView 登录成功"
            },
            onDismiss = { activeWebviewAuthSource = null },
        )
    }

    if (novelRepo != null) {
        SettingsNovelSourceModalsHost(
            repo = novelRepo,
            loginTargetSource = novelLoginTargetSource,
            editUrlTargetSource = novelEditUrlTargetSource,
            palette = palette,
            backdrop = resolvedSheetBackdrop,
            onSourceUrlUpdated = { updatedSrc ->
                novelLoginTargetSource = updatedSrc
                novelLoginStateVersion++
                statusIsError = false
                statusMessage = "已切换「${updatedSrc.bookSourceName}」源地址为 ${updatedSrc.bookSourceUrl}"
            },
            onLoginSuccess = { msg ->
                novelLoginStateVersion++
                statusIsError = false
                statusMessage = msg
                novelLoginTargetSource = null
            },
            onLoginStateCleared = {
                novelLoginStateVersion++
                statusIsError = false
                statusMessage = "已清除登录态"
            },
            onDismissLogin = { novelLoginTargetSource = null },
            onSaveEditedUrl = { targetSrc, newUrl ->
                novelRepo.updateSourceUrl(targetSrc.bookSourceUrl, newUrl)
                    .onSuccess { updated ->
                        novelLoginStateVersion++
                        statusIsError = false
                        statusMessage = "已将「${updated.bookSourceName}」源地址更新为 ${updated.bookSourceUrl}"
                        novelEditUrlTargetSource = null
                    }
                    .onFailure { err ->
                        statusIsError = true
                        statusMessage = err.message ?: "修改源地址失败"
                    }
            },
            onDismissEditUrl = { novelEditUrlTargetSource = null },
        )
    }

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
        importHistory = importVeneraHistory,
        importLoginData = importVeneraLoginData,
        loginConsentPending = veneraLoginConsentPending,
        onImportSourcesChange = { importVeneraSources = it },
        onImportFavoritesChange = { importVeneraFavorites = it },
        onImportHistoryChange = { importVeneraHistory = it },
        onImportLoginDataChange = { importVeneraLoginData = it },
        onLoginConsentPendingChange = { veneraLoginConsentPending = it },
        onStartImport = ::startVeneraImport,
        onDismiss = ::closeVeneraImportSheet,
        palette = palette,
        backdrop = resolvedSheetBackdrop,
    )
    }
}

