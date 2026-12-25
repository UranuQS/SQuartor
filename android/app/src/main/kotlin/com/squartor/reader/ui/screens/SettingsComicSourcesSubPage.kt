package com.squartor.reader.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import com.squartor.reader.novel.LegadoRuleEngine
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.ui.components.PredictiveBackSubpageHost
import com.squartor.reader.ui.components.computeUnderlyingParallaxScrimAlpha
import com.squartor.reader.ui.components.computeUnderlyingParallaxTranslationX
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import com.squartor.reader.ui.glass.LiquidGlassOrb
import com.squartor.reader.ui.glass.LiquidGlassToggle
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.glassSceneBackdrop
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.glass.resolveAppleSolidAccentFill
import com.squartor.reader.ui.glass.resolveGlassOrbAnchorTint
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorTypography.tabularNumbers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComicSourcesSubPage(
    style: ReadingStyle,
    onUpdateStyle: (ReadingStyle) -> Unit,
    palette: AppPalette,
    onBack: () -> Unit,
    onNestedChildActiveChanged: (Boolean) -> Unit = {},
) {
    val anyExtensionEnabled = style.onlineComicExtensionEnabled || style.onlineNovelExtensionEnabled
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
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
    LaunchedEffect(novelRepo, novelSources) {
        val activeNovelRepo = novelRepo ?: return@LaunchedEffect
        if (novelSources.isNotEmpty()) {
            val loggedOutUrls = novelSources
                .filter { !activeNovelRepo.hasSavedLoginState(it.bookSourceUrl) }
                .map { it.bookSourceUrl }
            scheduleWipeForLoggedOutSourcesOnce(context, loggedOutUrls)
        }
    }
    var subscriptionInput by remember { mutableStateOf("") }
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
    var busyMessage by remember { mutableStateOf<String?>(null) }
    var reLoginBusy by remember { mutableStateOf(false) }
    var isCheckingUpdates by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var fetchedRepoEntries by remember(cachedRepoEntries) { mutableStateOf(cachedRepoEntries) }
    var fetchedRepoTitle by remember { mutableStateOf(defaultRepoUrl) }
    var reorderMode by remember { mutableStateOf(false) }
    var isDraggingSource by remember { mutableStateOf(false) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    var moreMenuAnchor by remember { mutableStateOf(Rect.Zero) }
    var moreOrbVisibility by remember { mutableFloatStateOf(1f) }
    val moreOrbCoordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }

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
                if (!veneraCancelRequested) throw cancelled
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

    var activeAuthSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
    var lastAuthSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
    if (activeAuthSource != null) lastAuthSource = activeAuthSource

    var activeWebviewAuthSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
    var lastWebviewAuthSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
    if (activeWebviewAuthSource != null) lastWebviewAuthSource = activeWebviewAuthSource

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
                statusMessage = null
                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                statusIsError = true
                statusMessage = null
                android.widget.Toast.makeText(
                    context,
                    "导入失败：${err.message ?: "文件格式无法识别"}",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
            busyMessage = null
        }
    }

    val accent = resolveAppleCrispAccentInk(palette, isDark)
    val solidAccentFill = resolveAppleSolidAccentFill(palette, isDark)
    val emeraldCol = SquartorSurfaces.success(palette.isLight)

    var activeChild by remember { mutableStateOf<ComicSourcesChildPage?>(null) }
    var retainedChild by remember { mutableStateOf<ComicSourcesChildPage?>(null) }
    var lastComicDetailSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
    var lastNovelDetailSource by remember { mutableStateOf<LegadoBookSource?>(null) }
    val childPresenceState = remember { mutableFloatStateOf(0f) }
    val monoIconTint = settingsMonochromeIconTint(palette)
    val canvasBg = iosSettingsCanvasBackground(palette)

    fun openChildPage(child: ComicSourcesChildPage) {
        retainedChild = child
        activeChild = child
    }

    fun handleResyncComicRepoUrl(rawUrl: String) {
        val activeComicRepo = comicRepo ?: return
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            statusMessage = null
            busyMessage = "正在同步漫画书源仓库…"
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
            busyMessage = null
        }
    }

    fun handleResyncNovelRepoUrl(rawUrl: String) {
        val activeNovelRepo = novelRepo ?: return
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            statusMessage = null
            busyMessage = "正在同步轻小说书源仓库…"
            runCatching { activeNovelRepo.importSourcesFromUrl(trimmed) }
                .onSuccess { count ->
                    statusIsError = false
                    statusMessage = "已同步 $count 个轻小说书源"
                }
                .onFailure { err ->
                    statusIsError = true
                    statusMessage = "同步失败：${err.message ?: "网络或格式错误"}"
                }
            busyMessage = null
        }
    }

    fun handleUnifiedSubscriptionSubmit(rawInput: String) {
        val trimmed = rawInput.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty() || busyMessage != null) return
        scope.launch {
            statusMessage = null
            val isHttpUrl = trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            if (!isHttpUrl) {
                when (classifySourceSubscriptionPayload(trimmed)) {
                    SourceSubscriptionKind.LegadoNovelJson -> {
                        busyMessage = "正在解析轻小说书源 JSON…"
                        runCatching {
                            if (!style.onlineNovelExtensionEnabled) {
                                onUpdateStyle(style.copy(onlineNovelExtensionEnabled = true))
                            }
                            val targetNovelRepo = novelRepo ?: LegadoSourceRepository.getInstance(context)
                            targetNovelRepo.importSourcesFromJsonText(trimmed)
                        }.onSuccess { count ->
                            subscriptionInput = ""
                            statusIsError = false
                            statusMessage = "已成功导入 $count 个轻小说书源"
                        }.onFailure { err ->
                            statusIsError = true
                            statusMessage = "解析失败：${err.message ?: "格式错误"}"
                        }
                    }

                    SourceSubscriptionKind.VeneraComicScript -> {
                        busyMessage = "正在安装漫画书源脚本…"
                        runCatching {
                            if (!style.onlineComicExtensionEnabled) {
                                onUpdateStyle(style.copy(onlineComicExtensionEnabled = true))
                            }
                            val targetComicRepo = comicRepo ?: VeneraSourceRepository.getInstance(context)
                            targetComicRepo.installFromScript(trimmed)
                        }.onSuccess { rec ->
                            subscriptionInput = ""
                            statusIsError = false
                            statusMessage = "已安装漫画书源「${rec.name}」v${rec.version}"
                        }.onFailure { err ->
                            statusIsError = true
                            statusMessage = "安装失败：${err.message ?: "脚本格式错误"}"
                        }
                    }

                    SourceSubscriptionKind.VeneraComicRepoIndex -> {
                        statusIsError = true
                        statusMessage = "请粘贴漫画书源仓库的完整 URL 链接（用于解析脚本地址）"
                    }

                    SourceSubscriptionKind.Unknown -> {
                        statusIsError = true
                        statusMessage = "请输入有效的 http/https 链接或书源 JSON 内容"
                    }
                }
                busyMessage = null
                return@launch
            }

            busyMessage = "正在识别并获取书源…"
            runCatching {
                val cleanPath = trimmed.substringBefore('?').substringBefore('#')
                if (cleanPath.endsWith(".js", ignoreCase = true)) {
                    if (!style.onlineComicExtensionEnabled) {
                        onUpdateStyle(style.copy(onlineComicExtensionEnabled = true))
                    }
                    val targetComicRepo = comicRepo ?: VeneraSourceRepository.getInstance(context)
                    val rec = targetComicRepo.installFromUrl(trimmed)
                    "已安装漫画书源「${rec.name}」v${rec.version}"
                } else {
                    val fetchClient = novelRepo?.httpClient
                        ?: comicRepo?.httpClient
                        ?: VeneraSourceRepository.getInstance(context).httpClient
                    val headers = mapOf(
                        "Accept" to "application/json, text/javascript, text/plain, */*",
                        "User-Agent" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36",
                    )
                    val resp = withContext(Dispatchers.IO) {
                        fetchClient.execute("GET", trimmed, headers, null)
                    }
                    if (resp.status !in 200..299 || resp.bodyBytes.isEmpty()) {
                        throw IllegalStateException("请求失败 (HTTP ${resp.status})")
                    }
                    val body = LegadoRuleEngine.decodeResponseText(resp.bodyBytes, resp.headers)
                    when (classifySourceSubscriptionPayload(body, trimmed)) {
                        SourceSubscriptionKind.LegadoNovelJson -> {
                            if (!style.onlineNovelExtensionEnabled) {
                                onUpdateStyle(style.copy(onlineNovelExtensionEnabled = true))
                            }
                            val targetNovelRepo = novelRepo ?: LegadoSourceRepository.getInstance(context)
                            val count = targetNovelRepo.importSourcesFromJsonText(body)
                            targetNovelRepo.addRepoUrl(trimmed)
                            "已同步 $count 个轻小说书源"
                        }

                        SourceSubscriptionKind.VeneraComicRepoIndex -> {
                            if (!style.onlineComicExtensionEnabled) {
                                onUpdateStyle(style.copy(onlineComicExtensionEnabled = true))
                            }
                            val targetComicRepo = comicRepo ?: VeneraSourceRepository.getInstance(context)
                            val entries = targetComicRepo.parseAndCacheRepoIndex(trimmed, body)
                            targetComicRepo.addRepoUrl(trimmed)
                            fetchedRepoEntries = entries
                            fetchedRepoTitle = trimmed
                            "已同步 ${entries.size} 个可用漫画书源"
                        }

                        SourceSubscriptionKind.VeneraComicScript -> {
                            if (!style.onlineComicExtensionEnabled) {
                                onUpdateStyle(style.copy(onlineComicExtensionEnabled = true))
                            }
                            val targetComicRepo = comicRepo ?: VeneraSourceRepository.getInstance(context)
                            val rec = targetComicRepo.installFromScript(
                                scriptText = body,
                                fallbackUpdateUrl = trimmed,
                            )
                            "已安装漫画书源「${rec.name}」v${rec.version}"
                        }

                        SourceSubscriptionKind.Unknown -> {
                            throw IllegalStateException("无法识别链接内容，请确认是漫画 index.json / .js 或轻小说 Legado .json")
                        }
                    }
                }
            }.onSuccess { msg ->
                subscriptionInput = ""
                statusIsError = false
                statusMessage = msg
            }.onFailure { err ->
                statusIsError = true
                statusMessage = "订阅失败：${err.message ?: "网络或格式错误"}"
            }
            busyMessage = null
        }
    }

    val canReorderComics = style.onlineComicExtensionEnabled && sources.size >= 2
    val canReorderNovels = style.onlineNovelExtensionEnabled && novelSources.size >= 2
    val canReorderAny = canReorderComics || canReorderNovels
    val canReorderCurrentTab = when (selectedSourceTab) {
        SettingsSourceKindTab.Comic -> canReorderComics
        SettingsSourceKindTab.LightNovel -> canReorderNovels
    }
    LaunchedEffect(canReorderCurrentTab) {
        if (!canReorderCurrentTab && reorderMode) reorderMode = false
    }

    val hasAnyModalSheet = activeAuthSource != null ||
        activeWebviewAuthSource != null ||
        novelLoginTargetSource != null ||
        novelEditUrlTargetSource != null ||
        showVeneraImportSheet
    // Only active L3 children or open modal sheets own Back above L2; never disable L2's
    // predictive back during L3's exit tail (retainedChild != null), and publish synchronously
    // via SideEffect to eliminate any frame gap between child dismiss and L2 back re-enable.
    val hasNestedChild = activeChild != null || hasAnyModalSheet
    val latestOnNestedChildActiveChanged by rememberUpdatedState(onNestedChildActiveChanged)
    SideEffect {
        latestOnNestedChildActiveChanged(hasNestedChild)
    }
    DisposableEffect(Unit) {
        onDispose { latestOnNestedChildActiveChanged(false) }
    }

    fun handleBatchCheckUpdates() {
        if (busyMessage != null) return
        val updatableComics = if (comicRepo != null) sources.filter { it.updateUrl.isNotBlank() } else emptyList()
        val syncableNovelUrls = if (novelRepo != null) novelRepoUrls else emptyList()
        if (updatableComics.isEmpty() && syncableNovelUrls.isEmpty()) {
            android.widget.Toast.makeText(context, "暂无可检查更新的书源", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        // Flip synchronously on tap frame so the collapsing popover morphs directly into the spinning orb.
        isCheckingUpdates = true
        busyMessage = "正在检查全部书源更新…"
        statusMessage = null
        scope.launch {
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
            isCheckingUpdates = false
            busyMessage = null
            statusIsError = failed > 0 && updated == 0
            val toastText = when {
                updated > 0 -> "已更新 / 同步 $updated 项书源"
                failed > 0 -> "有 $failed 项书源更新检查失败"
                else -> "全部书源均为最新版本"
            }
            android.widget.Toast.makeText(context, toastText, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    val sheetPageBackdrop = rememberGlassSceneBackdrop()
    val resolvedSheetBackdrop = sheetPageBackdrop

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassSceneBackdrop(sheetPageBackdrop),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (activeChild != null) Modifier.clearAndSetSemantics {} else Modifier)
                    .drawWithContent {
                        val cp = childPresenceState.floatValue.coerceIn(0f, 1f)
                        if (cp < 0.999f) {
                            drawContent()
                            if (cp > 0.001f) {
                                val scrimA = computeUnderlyingParallaxScrimAlpha(
                                    foregroundPresence = cp,
                                    isLight = palette.isLight,
                                )
                                if (scrimA > 0.001f) {
                                    drawRect(Color.Black.copy(alpha = scrimA))
                                }
                            }
                        }
                    }
                    .graphicsLayer {
                        val cp = childPresenceState.floatValue.coerceIn(0f, 1f)
                        translationX = if (cp > 0.001f) {
                            computeUnderlyingParallaxTranslationX(
                                widthPx = size.width,
                                foregroundPresence = cp,
                            )
                        } else {
                            0f
                        }
                    },
            ) {
                val moreMenuItems = remember(
                    anyExtensionEnabled,
                    canReorderAny,
                    canReorderComics,
                    canReorderNovels,
                    selectedSourceTab,
                    style.onlineComicExtensionEnabled,
                    style.onlineNovelExtensionEnabled,
                ) {
                    listOf(
                        VitroGlassPopoverItem(
                            label = "检查全部更新",
                            icon = SquartorIcons.Refresh,
                            enabled = anyExtensionEnabled,
                            dismissOnClick = true,
                            onClick = { handleBatchCheckUpdates() },
                        ),
                        VitroGlassPopoverItem(
                            label = "书源排序",
                            icon = SquartorIcons.SwapVert,
                            enabled = canReorderAny,
                            dismissOnClick = true,
                            onClick = {
                                if (selectedSourceTab == SettingsSourceKindTab.Comic && !canReorderComics && canReorderNovels) {
                                    selectedSourceTab = SettingsSourceKindTab.LightNovel
                                } else if (selectedSourceTab == SettingsSourceKindTab.LightNovel && !canReorderNovels && canReorderComics) {
                                    selectedSourceTab = SettingsSourceKindTab.Comic
                                }
                                reorderMode = true
                            },
                        ),
                        VitroGlassPopoverItem(
                            label = "在线漫画扩展",
                            selected = style.onlineComicExtensionEnabled,
                            sectionBreakBefore = true,
                            dismissOnClick = false,
                            onClick = {
                                onUpdateStyle(style.copy(onlineComicExtensionEnabled = !style.onlineComicExtensionEnabled))
                            },
                        ),
                        VitroGlassPopoverItem(
                            label = "在线轻小说扩展",
                            selected = style.onlineNovelExtensionEnabled,
                            dismissOnClick = false,
                            onClick = {
                                onUpdateStyle(style.copy(onlineNovelExtensionEnabled = !style.onlineNovelExtensionEnabled))
                            },
                        ),
                    )
                }

                val topRightOrbContent: @Composable () -> Unit = {
                    val orbVisualState = when {
                        reorderMode -> 2
                        isCheckingUpdates -> 1
                        else -> 0
                    }
                    AnimatedContent(
                        targetState = orbVisualState,
                        transitionSpec = {
                            (fadeIn(tween(170, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.78f, animationSpec = tween(170, easing = FastOutSlowInEasing)))
                                .togetherWith(
                                    fadeOut(tween(120, easing = FastOutSlowInEasing)) +
                                        scaleOut(targetScale = 0.78f, animationSpec = tween(120, easing = FastOutSlowInEasing)),
                                )
                        },
                        contentAlignment = Alignment.Center,
                        label = "extensionsTopRightOrbIcon",
                    ) { mode ->
                        when (mode) {
                            2 -> Icon(
                                imageVector = SquartorIcons.Check,
                                contentDescription = null,
                                tint = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(solidAccentFill),
                                modifier = Modifier.size(SquartorIconSizes.Bar),
                            )

                            1 -> LiquidGlassActivityIndicator(
                                color = accent,
                                modifier = Modifier.size(18.dp),
                            )

                            else -> Icon(
                                imageVector = SquartorIcons.MoreHoriz,
                                contentDescription = null,
                                tint = palette.text,
                                modifier = Modifier.size(SquartorIconSizes.Bar),
                            )
                        }
                    }
                }

                SubPageScaffold(
                    title = "扩展与书源",
                    palette = palette,
                    onBack = {
                        if (reorderMode) {
                            reorderMode = false
                        } else {
                            onBack()
                        }
                    },
                    sectionSpacing = 14.dp,
                    headerGap = SquartorSpacing.Xs,
                    bottomPadding = SquartorSpacing.Lg,
                    scrollEnabled = !isDraggingSource,
                    topBarTrailing = { topBackdrop ->
                        LiquidGlassOrb(
                            onTap = { rect ->
                                when {
                                    reorderMode -> reorderMode = false
                                    isCheckingUpdates -> Unit
                                    else -> {
                                        val resolved = rect
                                            ?: moreOrbCoordsHolder[0]
                                                ?.takeIf { it.isAttached }
                                                ?.unclippedBoundsInRoot()
                                        if (resolved != null) {
                                            moreMenuAnchor = resolved
                                        }
                                        moreMenuOpen = true
                                    }
                                }
                            },
                            palette = palette,
                            size = SquartorDimensions.TopBarHeight,
                            style = style,
                            variant = Ios27GlassVariant.Chrome,
                            backdrop = topBackdrop,
                            tintOverride = if (reorderMode) solidAccentFill else Color.Unspecified,
                            allowDragProvider = { !isCheckingUpdates },
                            allowPressLift = !isCheckingUpdates,
                            showSpotlight = !isCheckingUpdates,
                            visibilityProvider = { moreOrbVisibility.coerceIn(0f, 1f) },
                            maxPullX = SquartorMotion.StandardGlassDragPull,
                            maxPullY = SquartorMotion.StandardGlassDragPull,
                            hapticFeedback = if (isCheckingUpdates) null else HapticFeedbackType.TextHandleMove,
                            contentDescription = when {
                                reorderMode -> "完成排序"
                                isCheckingUpdates -> "正在检查更新"
                                else -> "更多选项"
                            },
                            onPlaced = { coords ->
                                if (coords.isAttached) {
                                    moreOrbCoordsHolder[0] = coords
                                    if (!moreMenuOpen) {
                                        moreMenuAnchor = coords.unclippedBoundsInRoot()
                                    }
                                }
                            },
                        ) {
                            topRightOrbContent()
                        }
                    },
                    overlays = {
                        VitroGlassPopoverMenu(
                            visible = moreMenuOpen && !reorderMode && !isCheckingUpdates,
                            anchorBoundsInRoot = moreMenuAnchor,
                            items = moreMenuItems,
                            palette = palette,
                            onDismiss = { moreMenuOpen = false },
                            backdrop = LocalSettingsModalBackdrop.current,
                            width = 204.dp,
                            anchorCornerDp = SquartorDimensions.TopBarHeight / 2f,
                            anchorContent = topRightOrbContent,
                            tintOverride = Color.Unspecified,
                            anchorTintOverride = if (reorderMode) {
                                resolveGlassOrbAnchorTint(solidAccentFill)
                            } else {
                                Color.Unspecified
                            },
                            onOrbVisibilityChanged = { moreOrbVisibility = it },
                        )
                    },
                ) {
                    val crossfadeLiftPx = with(LocalDensity.current) { 8.dp.roundToPx() }
                    AnimatedContent(
                        targetState = anyExtensionEnabled,
                        transitionSpec = {
                            (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                slideInVertically(tween(240, easing = FastOutSlowInEasing)) { crossfadeLiftPx })
                                .togetherWith(
                                    fadeOut(tween(160, easing = FastOutSlowInEasing)),
                                ) using SizeTransform(clip = false)
                        },
                        label = "extensionsHubContentSwitch",
                    ) { extensionsActive ->
                        if (!extensionsActive) {
                            AppleEmptyStateView(
                                icon = SquartorIcons.Extension,
                                headline = "尚未开启在线扩展",
                                subtitle = "点击右上角「···」开启在线漫画或轻小说扩展。\n应用不内置任何第三方书源，关闭扩展不会删除书架记录与阅读统计。",
                                palette = palette,
                                modifier = Modifier.padding(top = 72.dp, bottom = 24.dp),
                            )
                        } else {
                            val totalRepoCount = (if (style.onlineComicExtensionEnabled) repoUrls.size else 0) +
                                (if (style.onlineNovelExtensionEnabled) novelRepoUrls.size else 0)
                            val localImportTrailing = when {
                                style.onlineComicExtensionEnabled && style.onlineNovelExtensionEnabled -> ".js / .json"
                                style.onlineComicExtensionEnabled -> ".js"
                                else -> ".json"
                            }
                            val bothExtensionsEnabled = style.onlineComicExtensionEnabled && style.onlineNovelExtensionEnabled
                            val effectiveTab = when {
                                bothExtensionsEnabled -> selectedSourceTab
                                style.onlineComicExtensionEnabled -> SettingsSourceKindTab.Comic
                                else -> SettingsSourceKindTab.LightNovel
                            }
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SettingsTonalSection(
                                    header = "获取",
                                    palette = palette,
                                ) {
                                    ComicSourcesHubNavRow(
                                        title = "书源仓库",
                                        trailingText = if (totalRepoCount == 0) "未订阅" else "$totalRepoCount 个",
                                        icon = SquartorIcons.Language,
                                        iconTint = monoIconTint,
                                        palette = palette,
                                        enabled = !reorderMode,
                                        onClick = { openChildPage(ComicSourcesChildPage.Repositories) },
                                    )
                                    SettingsRowDivider(palette, startIndent = 52.dp, endIndent = SquartorSpacing.Md)
                                    ComicSourcesHubNavRow(
                                        title = "导入本地书源",
                                        trailingText = localImportTrailing,
                                        icon = SquartorIcons.Add,
                                        iconTint = monoIconTint,
                                        palette = palette,
                                        enabled = !reorderMode && busyMessage == null,
                                        onClick = {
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
                                    AnimatedVisibility(
                                        visible = style.onlineComicExtensionEnabled && settingsHostBridge != null,
                                        enter = expandVertically(
                                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                            expandFrom = Alignment.Top,
                                        ) + fadeIn(tween(220, easing = FastOutSlowInEasing)),
                                        exit = shrinkVertically(
                                            animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
                                            shrinkTowards = Alignment.Top,
                                        ) + fadeOut(tween(150, easing = FastOutSlowInEasing)),
                                        label = "veneraBackupRowVisibility",
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            SettingsRowDivider(palette, startIndent = 52.dp, endIndent = SquartorSpacing.Md)
                                            ComicSourcesHubNavRow(
                                                title = "导入兼容漫画备份",
                                                trailingText = ".venera",
                                                icon = SquartorIcons.FolderOpen,
                                                iconTint = monoIconTint,
                                                palette = palette,
                                                enabled = !reorderMode && busyMessage == null,
                                                onClick = {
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
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                AnimatedVisibility(
                                    visible = bothExtensionsEnabled,
                                    enter = expandVertically(
                                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                        expandFrom = Alignment.Top,
                                    ) + fadeIn(tween(220, easing = FastOutSlowInEasing)),
                                    exit = shrinkVertically(
                                        animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
                                        shrinkTowards = Alignment.Top,
                                    ) + fadeOut(tween(150, easing = FastOutSlowInEasing)),
                                    label = "sourceTypeSegmentedPillVisibility",
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        SettingsSourceTypeSegmentedPill(
                                            selectedTab = effectiveTab,
                                            comicLabel = "漫画（${sources.size}）",
                                            novelLabel = "轻小说（${novelSources.size}）",
                                            onSelectTab = { selectedSourceTab = it },
                                            palette = palette,
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                    }
                                }

                                val hasActiveRepoForTab = when (effectiveTab) {
                                    SettingsSourceKindTab.Comic -> comicRepo != null
                                    SettingsSourceKindTab.LightNovel -> novelRepo != null
                                }
                                if (hasActiveRepoForTab) {
                                    // Keep one persistent SettingsTonalSection card outside AnimatedContent so
                                    // switching Comic <-> LightNovel smoothly springs card height with zero
                                    // PrebakedOuterShadow clipping or double-shadow flicker.
                                    AnimatedVisibility(
                                        visible = !bothExtensionsEnabled,
                                        enter = expandVertically(
                                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                            expandFrom = Alignment.Top,
                                        ) + fadeIn(tween(220, easing = FastOutSlowInEasing)),
                                        exit = shrinkVertically(
                                            animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
                                            shrinkTowards = Alignment.Top,
                                        ) + fadeOut(tween(150, easing = FastOutSlowInEasing)),
                                        label = "singleSourceSectionHeaderVisibility",
                                    ) {
                                        Text(
                                            text = if (effectiveTab == SettingsSourceKindTab.Comic) "漫画书源" else "轻小说书源",
                                            color = settingsSecondaryTextColor(palette),
                                            style = SquartorTypography.Caption.copy(
                                                fontWeight = FontWeight.Medium,
                                                letterSpacing = 0.2.sp,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    start = SquartorSpacing.Md,
                                                    end = SquartorSpacing.Md,
                                                    bottom = SquartorSpacing.Xs,
                                                ),
                                        )
                                    }
                                    SettingsTonalSection(
                                        header = null,
                                        palette = palette,
                                    ) {
                                        AnimatedContent(
                                            targetState = effectiveTab,
                                            transitionSpec = {
                                                val dir = if (targetState == SettingsSourceKindTab.LightNovel) 1 else -1
                                                (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                                    slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 8 * dir })
                                                    .togetherWith(
                                                        fadeOut(tween(120, easing = FastOutSlowInEasing)) +
                                                            slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 10 * dir },
                                                    ) using SizeTransform(
                                                    clip = false,
                                                    sizeAnimationSpec = { _, _ ->
                                                        spring(
                                                            dampingRatio = 0.90f,
                                                            stiffness = 380f,
                                                        )
                                                    },
                                                )
                                            },
                                            label = "sourcesSingleListSwitch",
                                        ) { activeTab ->
                                            // AnimatedContent uses a Box container; wrap rows in a vertical Column
                                            // so DraggableSourceListContent lays out rows sequentially instead of overlapping.
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                            when (activeTab) {
                                                SettingsSourceKindTab.Comic -> {
                                                    val activeComicRepo = comicRepo
                                                    if (activeComicRepo != null) {
                                                        if (sources.isEmpty()) {
                                                        Text(
                                                            text = "暂未安装漫画书源，可前往「书源仓库」订阅或导入本地 .js 脚本。",
                                                            color = settingsSecondaryTextColor(palette),
                                                            style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Normal),
                                                            modifier = Modifier.padding(horizontal = SquartorSpacing.Md, vertical = 14.dp),
                                                        )
                                                    } else {
                                                        DraggableSourceListContent(
                                                            items = sources,
                                                            itemKey = { it.key },
                                                            reorderMode = reorderMode,
                                                            palette = palette,
                                                            onMoveItem = { key, delta -> activeComicRepo.moveSource(key, delta) },
                                                            onDraggingChanged = { isDraggingSource = it },
                                                        ) { src, isDragged, _ ->
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .defaultMinSize(minHeight = SquartorDimensions.RowSource)
                                                                    .settingsSolidRowPressFeedback(
                                                                        enabled = !reorderMode,
                                                                        palette = palette,
                                                                        scaleOnPress = false,
                                                                        tintOnPress = true,
                                                                        onClick = {
                                                                            lastComicDetailSource = src
                                                                            openChildPage(ComicSourcesChildPage.ComicSourceDetail(src.key))
                                                                        },
                                                                    )
                                                                    .padding(horizontal = SquartorSpacing.Md, vertical = 10.dp),
                                                            ) {
                                                                Column(
                                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                                    modifier = Modifier.weight(1f),
                                                                ) {
                                                                    Text(
                                                                        text = src.name,
                                                                        color = palette.text,
                                                                        style = SquartorTypography.Body.copy(fontWeight = FontWeight.SemiBold),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                    )
                                                                    Row(
                                                                        verticalAlignment = Alignment.CenterVertically,
                                                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                                    ) {
                                                                        Text(
                                                                            text = "v${src.version}",
                                                                            color = settingsSecondaryTextColor(palette),
                                                                            style = SquartorTypography.Caption.tabularNumbers(),
                                                                            maxLines = 1,
                                                                        )
                                                                        if (src.hasAccount) {
                                                                            if (src.isLoggedIn) {
                                                                                Box(
                                                                                    modifier = Modifier
                                                                                        .size(5.dp)
                                                                                        .clip(CircleShape)
                                                                                        .background(emeraldCol),
                                                                                )
                                                                                Text(
                                                                                    text = "已登录",
                                                                                    color = settingsSecondaryTextColor(palette),
                                                                                    style = SquartorTypography.Caption,
                                                                                    maxLines = 1,
                                                                                )
                                                                            } else {
                                                                                Text(
                                                                                    text = "· 未登录",
                                                                                    color = settingsSecondaryTextColor(palette).copy(alpha = 0.85f),
                                                                                    style = SquartorTypography.Caption,
                                                                                    maxLines = 1,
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
                                                                                    slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { if (targetState) -it / 4 else it / 4 },
                                                                            )
                                                                    },
                                                                    label = "comicSourceReorderTrailing",
                                                                ) { inReorder ->
                                                                    if (inReorder) {
                                                                        Box(
                                                                            contentAlignment = Alignment.Center,
                                                                            modifier = Modifier.size(36.dp),
                                                                        ) {
                                                                            Icon(
                                                                                imageVector = SquartorIcons.DragHandle,
                                                                                contentDescription = "拖动调整顺序",
                                                                                tint = if (isDragged) palette.text else palette.muted.copy(alpha = 0.72f),
                                                                                modifier = Modifier.size(20.dp),
                                                                            )
                                                                        }
                                                                    } else {
                                                                        Row(
                                                                            verticalAlignment = Alignment.CenterVertically,
                                                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                                        ) {
                                                                            Icon(
                                                                                imageVector = SquartorIcons.ChevronRight,
                                                                                contentDescription = null,
                                                                                tint = settingsChevronTint(palette),
                                                                                modifier = Modifier.size(SquartorIconSizes.Menu),
                                                                            )
                                                                            LiquidGlassToggle(
                                                                                checked = src.enabled,
                                                                                onCheckedChange = { enabled ->
                                                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                                    activeComicRepo.setSourceEnabled(src.key, enabled)
                                                                                },
                                                                                palette = palette,
                                                                            )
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
                                            if (activeNovelRepo != null) {
                                                if (novelSources.isEmpty()) {
                                                        Text(
                                                            text = "暂未安装轻小说书源，可前往「书源仓库」订阅或导入本地 .json 文件。",
                                                            color = settingsSecondaryTextColor(palette),
                                                            style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Normal),
                                                            modifier = Modifier.padding(horizontal = SquartorSpacing.Md, vertical = 14.dp),
                                                        )
                                                    } else {
                                                        DraggableSourceListContent(
                                                            items = novelSources,
                                                            itemKey = { it.bookSourceUrl },
                                                            reorderMode = reorderMode,
                                                            palette = palette,
                                                            onMoveItem = { key, delta -> activeNovelRepo.moveSource(key, delta) },
                                                            onDraggingChanged = { isDraggingSource = it },
                                                        ) { src, isDragged, _ ->
                                                            val isLoggedIn = remember(src.bookSourceUrl, novelLoginStateVersion, novelSources) {
                                                                activeNovelRepo.hasSavedLoginState(src.bookSourceUrl)
                                                            }
                                                            val caps = remember(src) {
                                                                buildList {
                                                                    if (src.bookSourceGroup.isNotBlank()) add(src.bookSourceGroup)
                                                                    if (src.hasExplore) add("发现")
                                                                    if (src.hasSearch) add("搜索")
                                                                }.joinToString(" · ")
                                                                    .ifBlank { src.bookSourceUrl.substringAfter("://").trimEnd('/') }
                                                            }
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .defaultMinSize(minHeight = SquartorDimensions.RowSource)
                                                                    .settingsSolidRowPressFeedback(
                                                                        enabled = !reorderMode,
                                                                        palette = palette,
                                                                        scaleOnPress = false,
                                                                        tintOnPress = true,
                                                                        onClick = {
                                                                            lastNovelDetailSource = src
                                                                            openChildPage(ComicSourcesChildPage.NovelSourceDetail(src.bookSourceUrl))
                                                                        },
                                                                    )
                                                                    .padding(horizontal = SquartorSpacing.Md, vertical = 10.dp),
                                                            ) {
                                                                Column(
                                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                                    modifier = Modifier.weight(1f),
                                                                ) {
                                                                    Text(
                                                                        text = src.bookSourceName,
                                                                        color = palette.text,
                                                                        style = SquartorTypography.Body.copy(fontWeight = FontWeight.SemiBold),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                    )
                                                                    Row(
                                                                        verticalAlignment = Alignment.CenterVertically,
                                                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                                    ) {
                                                                        Text(
                                                                            text = caps,
                                                                            color = settingsSecondaryTextColor(palette),
                                                                            style = SquartorTypography.Caption,
                                                                            maxLines = 1,
                                                                            overflow = TextOverflow.Ellipsis,
                                                                            modifier = Modifier.weight(1f, fill = false),
                                                                        )
                                                                        if (isLoggedIn) {
                                                                            Box(
                                                                                modifier = Modifier
                                                                                    .size(5.dp)
                                                                                    .clip(CircleShape)
                                                                                    .background(emeraldCol),
                                                                            )
                                                                            Text(
                                                                                text = "已登录",
                                                                                color = settingsSecondaryTextColor(palette),
                                                                                style = SquartorTypography.Caption,
                                                                                maxLines = 1,
                                                                            )
                                                                        } else if (src.hasLoginConfig) {
                                                                            Text(
                                                                                text = "· 未登录",
                                                                                color = settingsSecondaryTextColor(palette).copy(alpha = 0.85f),
                                                                                style = SquartorTypography.Caption,
                                                                                maxLines = 1,
                                                                            )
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
                                                                                    slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { if (targetState) -it / 4 else it / 4 },
                                                                            )
                                                                    },
                                                                    label = "novelSourceReorderTrailing",
                                                                ) { inReorder ->
                                                                    if (inReorder) {
                                                                        Box(
                                                                            contentAlignment = Alignment.Center,
                                                                            modifier = Modifier.size(36.dp),
                                                                        ) {
                                                                            Icon(
                                                                                imageVector = SquartorIcons.DragHandle,
                                                                                contentDescription = "拖动调整顺序",
                                                                                tint = if (isDragged) palette.text else palette.muted.copy(alpha = 0.72f),
                                                                                modifier = Modifier.size(20.dp),
                                                                            )
                                                                        }
                                                                    } else {
                                                                        Row(
                                                                            verticalAlignment = Alignment.CenterVertically,
                                                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                                        ) {
                                                                            Icon(
                                                                                imageVector = SquartorIcons.ChevronRight,
                                                                                contentDescription = null,
                                                                                tint = settingsChevronTint(palette),
                                                                                modifier = Modifier.size(SquartorIconSizes.Menu),
                                                                            )
                                                                            LiquidGlassToggle(
                                                                                checked = src.enabled,
                                                                                onCheckedChange = { checked ->
                                                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                                    activeNovelRepo.toggleSourceEnabled(src.bookSourceUrl, checked)
                                                                                },
                                                                                palette = palette,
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
                            }
                            }
                        }
                    }
                }
            }

            val overlayChild = activeChild ?: retainedChild
            PredictiveBackSubpageHost(
                visible = activeChild != null,
                backEnabled = activeChild != null && !hasAnyModalSheet,
                isLight = palette.isLight,
                onDismiss = { activeChild = null },
                onPresenceChanged = { p ->
                    childPresenceState.floatValue = p
                    if (p <= 0.001f && activeChild == null && retainedChild != null) {
                        retainedChild = null
                    }
                },
                absorbBackDuringExit = false,
                modifier = Modifier.fillMaxSize(),
            ) {
                val child = overlayChild ?: return@PredictiveBackSubpageHost
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(canvasBg),
                ) {
                    when (child) {
                        ComicSourcesChildPage.Repositories -> RepositoriesChildPageContent(
                            style = style,
                            palette = palette,
                            comicRepo = comicRepo,
                            novelRepo = novelRepo,
                            sources = sources,
                            repoUrls = repoUrls,
                            fetchedRepoEntries = fetchedRepoEntries,
                            novelRepoUrls = novelRepoUrls,
                            subscriptionInput = subscriptionInput,
                            onSubscriptionInputChange = { subscriptionInput = it },
                            busyMessage = busyMessage,
                            statusMessage = statusMessage,
                            statusIsError = statusIsError,
                            uiMsg = uiMsg,
                            backdrop = resolvedSheetBackdrop,
                            onSubmitUnifiedSubscription = ::handleUnifiedSubscriptionSubmit,
                            onResyncComicRepoUrl = ::handleResyncComicRepoUrl,
                            onResyncNovelRepoUrl = ::handleResyncNovelRepoUrl,
                            onCollapseFetchedEntries = { fetchedRepoEntries = emptyList() },
                            onInstallFetchedEntry = { entry ->
                                val activeComicRepo = comicRepo ?: return@RepositoriesChildPageContent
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
                            onBack = { activeChild = null },
                        )

                        is ComicSourcesChildPage.ComicSourceDetail -> {
                            val activeComicRepo = comicRepo
                            val liveSource = sources.firstOrNull { it.key == child.sourceKey }
                            if (liveSource != null) lastComicDetailSource = liveSource
                            val targetSource = liveSource ?: lastComicDetailSource
                            if (activeComicRepo != null && targetSource != null) {
                                ComicSourceDetailChildPageContent(
                                    source = targetSource,
                                    repo = activeComicRepo,
                                    palette = palette,
                                    busyMessage = busyMessage,
                                    reLoginBusy = reLoginBusy,
                                    statusMessage = statusMessage,
                                    statusIsError = statusIsError,
                                    onOpenAuth = { s ->
                                        if (s.hasWebviewLogin && s.webviewLoginUrl.isNotBlank()) {
                                            activeWebviewAuthSource = s
                                        } else {
                                            activeAuthSource = s
                                        }
                                    },
                                    onReLoginSource = { s ->
                                        scope.launch {
                                            reLoginBusy = true
                                            statusIsError = false
                                            statusMessage = null
                                            val res = runCatching { activeComicRepo.reLogin(s.key) }
                                            reLoginBusy = false
                                            res.onSuccess { ok ->
                                                if (ok) {
                                                    android.widget.Toast.makeText(
                                                        context,
                                                        "「${s.name}」已重新登录",
                                                        android.widget.Toast.LENGTH_SHORT,
                                                    ).show()
                                                } else {
                                                    if (s.hasWebviewLogin && s.webviewLoginUrl.isNotBlank()) {
                                                        activeWebviewAuthSource = s
                                                    } else {
                                                        activeAuthSource = s
                                                    }
                                                }
                                            }.onFailure { err ->
                                                statusIsError = true
                                                statusMessage = "重新登录失败：${err.message ?: "未知错误"}"
                                            }
                                        }
                                    },
                                    onLogoutSource = { s ->
                                        scope.launch {
                                            busyMessage = "正在清除「${s.name}」登录态…"
                                            runCatching {
                                                activeComicRepo.logout(s.key)
                                                wipeWebViewSessionNow(
                                                    context = context,
                                                    sourceKey = "comic::${s.key}",
                                                    s.webviewLoginUrl,
                                                    *s.linkDomains.toTypedArray(),
                                                )
                                            }.onSuccess {
                                                statusIsError = false
                                                statusMessage = null
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "已清除「${s.name}」登录态",
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            }.onFailure { err ->
                                                statusIsError = true
                                                statusMessage = "清除登录态失败：${err.message ?: "未知错误"}"
                                            }
                                            busyMessage = null
                                        }
                                    },
                                    onUpdateSource = { s ->
                                        scope.launch {
                                            busyMessage = "正在更新「${s.name}」…"
                                            runCatching {
                                                activeComicRepo.installFromUrl(s.updateUrl, s.repoUrl, s.description)
                                            }.onSuccess { rec ->
                                                statusIsError = false
                                                statusMessage = "「${rec.name}」已更新到 v${rec.version}"
                                            }.onFailure { err ->
                                                statusIsError = true
                                                statusMessage = "更新失败：${err.message}"
                                            }
                                            busyMessage = null
                                        }
                                    },
                                    onRemoveSource = { s ->
                                        scope.launch {
                                            activeComicRepo.removeSource(s.key)
                                            statusIsError = false
                                            statusMessage = "已移除「${s.name}」"
                                        }
                                    },
                                    onBack = { activeChild = null },
                                )
                            }
                        }

                        is ComicSourcesChildPage.NovelSourceDetail -> {
                            val activeNovelRepo = novelRepo
                            val liveSource = novelSources.firstOrNull { it.bookSourceUrl == child.sourceUrl }
                            if (liveSource != null) lastNovelDetailSource = liveSource
                            val targetSource = liveSource ?: lastNovelDetailSource
                            if (activeNovelRepo != null && targetSource != null) {
                                NovelSourceDetailChildPageContent(
                                    source = targetSource,
                                    repo = activeNovelRepo,
                                    loginStateVersion = novelLoginStateVersion,
                                    palette = palette,
                                    busyMessage = busyMessage,
                                    reLoginBusy = reLoginBusy,
                                    statusMessage = statusMessage,
                                    statusIsError = statusIsError,
                                    onOpenLogin = { novelLoginTargetSource = it },
                                    onReLoginSource = { s ->
                                        scope.launch {
                                            reLoginBusy = true
                                            statusIsError = false
                                            statusMessage = null
                                            val res = activeNovelRepo.reLoginSource(s.bookSourceUrl)
                                            reLoginBusy = false
                                            res.onSuccess { ok ->
                                                if (ok) {
                                                    novelLoginStateVersion++
                                                    android.widget.Toast.makeText(
                                                        context,
                                                        "「${s.bookSourceName}」已重新登录",
                                                        android.widget.Toast.LENGTH_SHORT,
                                                    ).show()
                                                } else {
                                                    novelLoginTargetSource = s
                                                }
                                            }.onFailure { err ->
                                                statusIsError = true
                                                statusMessage = "重新登录失败：${err.message ?: "未知错误"}"
                                            }
                                        }
                                    },
                                    onClearLoginState = { s ->
                                        activeNovelRepo.clearSourceLoginState(s.bookSourceUrl)
                                        novelLoginStateVersion++
                                        statusIsError = false
                                        statusMessage = null
                                        scope.launch {
                                            wipeWebViewSessionNow(
                                                context = context,
                                                sourceKey = "legado::${s.bookSourceUrl}",
                                                s.bookSourceUrl,
                                                s.loginUrl,
                                            )
                                            android.widget.Toast.makeText(
                                                context,
                                                "已清除「${s.bookSourceName}」登录态",
                                                android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                    onEditUrl = { novelEditUrlTargetSource = it },
                                    onRemoveSource = { s ->
                                        activeNovelRepo.removeSource(s.bookSourceUrl)
                                        statusIsError = false
                                        statusMessage = "已移除「${s.bookSourceName}」"
                                    },
                                    onBack = { activeChild = null },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (comicRepo != null) {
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
                    if (activeChild is ComicSourcesChildPage.NovelSourceDetail) {
                        lastNovelDetailSource = updatedSrc
                        openChildPage(ComicSourcesChildPage.NovelSourceDetail(updatedSrc.bookSourceUrl))
                    }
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
                            val currentChild = activeChild
                            if (currentChild is ComicSourcesChildPage.NovelSourceDetail &&
                                currentChild.sourceUrl == targetSrc.bookSourceUrl
                            ) {
                                lastNovelDetailSource = updated
                                openChildPage(ComicSourcesChildPage.NovelSourceDetail(updated.bookSourceUrl))
                            }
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
