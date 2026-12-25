package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.squartor.reader.data.CloudBookBatchStatus
import com.squartor.reader.data.CloudConnectionTestResult
import com.squartor.reader.data.CloudSyncBackendFactory
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.CloudSyncProvider
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.S3ProviderPreset
import com.squartor.reader.model.StorageStats
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import com.squartor.reader.ui.glass.LiquidGlassSheet
import com.squartor.reader.ui.glass.LocalCloudBookActions
import com.squartor.reader.ui.glass.LocalCloudBookBatchStatusState
import com.squartor.reader.ui.glass.LocalCloudStorageBusyState
import com.squartor.reader.ui.glass.LocalCloudStorageReportState
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.glass.scrollEdgeVeil
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.ui.theme.SquartorRadius
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorZLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class CloudSyncFormDraft(
    val provider: CloudSyncProvider,
    val endpoint: String,
    val username: String,
    val password: String,
    val s3Preset: S3ProviderPreset,
    val s3Endpoint: String,
    val s3Bucket: String,
    val s3Region: String,
    val s3AccessKeyId: String,
    val s3SecretAccessKey: String,
    val s3PathPrefix: String,
    val s3ForcePathStyle: Boolean,
) {
    fun applyTo(base: CloudSyncSettings): CloudSyncSettings {
        val cleanEp = endpoint.trim()
        val cleanUser = username.trim()
        val cleanS3Ep = s3Endpoint.trim()
        val cleanBucket = s3Bucket.trim()
        val cleanRegion = s3Region.trim().ifBlank { s3Preset.defaultRegion }
        val cleanAk = s3AccessKeyId.trim()
        val cleanPrefix = s3PathPrefix.trim().trim('/')
        val isReady = when (provider) {
            CloudSyncProvider.WEBDAV -> cleanEp.isNotEmpty() && cleanUser.isNotEmpty() && password.isNotEmpty()
            CloudSyncProvider.S3 -> cleanS3Ep.isNotEmpty() && cleanBucket.isNotEmpty() && cleanAk.isNotEmpty() && s3SecretAccessKey.isNotEmpty()
        }
        return base.copy(
            enabled = isReady,
            provider = provider,
            endpoint = cleanEp,
            username = cleanUser,
            password = password,
            s3Preset = s3Preset,
            s3Endpoint = cleanS3Ep,
            s3Bucket = cleanBucket,
            s3Region = cleanRegion,
            s3AccessKeyId = cleanAk,
            s3SecretAccessKey = s3SecretAccessKey,
            s3PathPrefix = cleanPrefix.ifEmpty { "SQuartor" },
            s3ForcePathStyle = s3ForcePathStyle,
        )
    }

    val isConfigured: Boolean
        get() = when (provider) {
            CloudSyncProvider.WEBDAV -> endpoint.trim().isNotEmpty() && username.trim().isNotEmpty() && password.isNotEmpty()
            CloudSyncProvider.S3 -> s3Endpoint.trim().isNotEmpty() &&
                s3Bucket.trim().isNotEmpty() &&
                s3AccessKeyId.trim().isNotEmpty() &&
                s3SecretAccessKey.isNotEmpty()
        }

    companion object {
        fun from(settings: CloudSyncSettings): CloudSyncFormDraft = CloudSyncFormDraft(
            provider = settings.provider,
            endpoint = settings.endpoint,
            username = settings.username,
            password = settings.password,
            s3Preset = settings.s3Preset,
            s3Endpoint = settings.s3Endpoint,
            s3Bucket = settings.s3Bucket,
            s3Region = settings.s3Region.ifBlank { settings.s3Preset.defaultRegion },
            s3AccessKeyId = settings.s3AccessKeyId,
            s3SecretAccessKey = settings.s3SecretAccessKey,
            s3PathPrefix = settings.s3PathPrefix.ifBlank { "SQuartor" },
            s3ForcePathStyle = settings.s3ForcePathStyle,
        )
    }
}

@Composable
internal fun CloudSyncSubPage(
    cloudSync: CloudSyncSettings,
    palette: AppPalette,
    isSyncing: Boolean,
    syncFeedbackMessage: String?,
    onDismissSyncFeedback: () -> Unit,
    onSaveCloudSync: (CloudSyncSettings) -> Unit = {},
    onOpenWebDavConfig: () -> Unit,
    onSyncSmart: (() -> Unit)? = null,
    onSyncUpload: () -> Unit,
    onSyncDownload: () -> Unit,
    books: List<BookEntry> = emptyList(),
    cloudBookBatchStatus: CloudBookBatchStatus? = null,
    onUploadAllCloudBooks: (() -> Unit)? = null,
    onBack: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var pendingOverwriteAction by remember { mutableStateOf<String?>(null) }
    var draft by remember(
        cloudSync.provider,
        cloudSync.endpoint,
        cloudSync.username,
        cloudSync.password,
        cloudSync.s3Preset,
        cloudSync.s3Endpoint,
        cloudSync.s3Bucket,
        cloudSync.s3Region,
        cloudSync.s3AccessKeyId,
        cloudSync.s3SecretAccessKey,
        cloudSync.s3PathPrefix,
        cloudSync.s3ForcePathStyle,
    ) {
        mutableStateOf(CloudSyncFormDraft.from(cloudSync))
    }
    var showSecret by remember { mutableStateOf(false) }
    var isTestingConnection by remember { mutableStateOf(false) }
    var connectionTestResult by remember { mutableStateOf<CloudConnectionTestResult?>(null) }

    fun runConnectionTest(targetSettings: CloudSyncSettings) {
        if (isTestingConnection || isSyncing) return
        isTestingConnection = true
        connectionTestResult = null
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                CloudSyncBackendFactory.testConnection(targetSettings)
            }
            connectionTestResult = res
            isTestingConnection = false
        }
    }

    SubPageScaffold(
        title = "云同步",
        palette = palette,
        onBack = onBack,
        overlays = {
            val cloudActionsForSheet = LocalCloudBookActions.current
            val storageReportForSheet = LocalCloudStorageReportState.current?.value
            val isUploadConfirm = pendingOverwriteAction == "upload"
            val isCleanOrphansConfirm = pendingOverwriteAction == "clean_orphans"
            val confirmTitle = when {
                isCleanOrphansConfirm -> "确认清理云端冗余文件？"
                isUploadConfirm -> "确认上传覆盖云端？"
                else -> "确认下载覆盖本机？"
            }
            val confirmMessage = when {
                isCleanOrphansConfirm -> {
                    val count = storageReportForSheet?.orphanKeys?.size ?: 0
                    val bytesLabel = StorageStats.formatBytes(storageReportForSheet?.orphanBytes ?: 0L)
                    "将删除 $count 个未被书架与字体引用的云端文件，预计释放 $bytesLabel。"
                }
                isUploadConfirm -> "将使用当前设备的进度、统计、设置、字体、书源与 Cookie 覆盖云端备份。"
                else -> "将使用云端备份覆盖当前设备的进度、统计、设置、字体、书源与 Cookie。"
            }
            val confirmDetailNote = if (isCleanOrphansConfirm) {
                "不影响同步清单与在用书籍/字体；近 5 分钟上传文件自动跳过。"
            } else {
                "不含本地书籍文件与批注。"
            }
            SettingsConfirmActionSheet(
                visible = pendingOverwriteAction != null,
                title = confirmTitle,
                message = confirmMessage,
                detailNote = confirmDetailNote,
                confirmText = if (isCleanOrphansConfirm) "确认清理" else "确认覆盖",
                destructive = true,
                palette = palette,
                backdrop = LocalSettingsModalBackdrop.current ?: LocalVitroBackdrop.current,
                onDismiss = { pendingOverwriteAction = null },
                onConfirm = {
                    val action = pendingOverwriteAction
                    pendingOverwriteAction = null
                    when (action) {
                        "upload" -> onSyncUpload()
                        "clean_orphans" -> cloudActionsForSheet?.onCleanCloudOrphans?.invoke()
                        else -> onSyncDownload()
                    }
                },
            )
        },
    ) {
        if (!cloudSync.configured) {
            CloudSyncProviderSegmentedBar(
                selected = draft.provider,
                palette = palette,
                enabled = !isSyncing && !isTestingConnection,
                onSelect = { nextProvider ->
                    if (draft.provider != nextProvider) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draft = draft.copy(provider = nextProvider)
                        connectionTestResult = null
                    }
                },
            )

            AnimatedContent(
                targetState = draft.provider,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val enterOffset: (Int) -> Int = { fullW -> if (forward) fullW / 12 else -fullW / 12 }
                    val exitOffset: (Int) -> Int = { fullW -> if (forward) -fullW / 12 else fullW / 12 }
                    (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(tween(220, easing = FastOutSlowInEasing), initialOffsetX = enterOffset))
                        .togetherWith(
                            fadeOut(tween(130, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(tween(160, easing = FastOutSlowInEasing), targetOffsetX = exitOffset),
                        )
                        .using(
                            SizeTransform(clip = true) { _, _ ->
                                spring(dampingRatio = 0.86f, stiffness = 420f)
                            },
                        )
                },
                label = "cloudSyncInlineProviderForm",
            ) { activeProvider ->
                if (activeProvider == CloudSyncProvider.WEBDAV) {
                    SettingsTonalSection(
                        header = "WebDAV 服务器",
                        palette = palette,
                        contentPadding = PaddingValues(horizontal = SquartorSpacing.Md),
                    ) {
                        WebDavCredentialFields(
                            endpoint = draft.endpoint,
                            username = draft.username,
                            password = draft.password,
                            showPassword = showSecret,
                            enabled = !isSyncing && !isTestingConnection,
                            palette = palette,
                            onEndpointChange = { draft = draft.copy(endpoint = it) },
                            onUsernameChange = { draft = draft.copy(username = it) },
                            onPasswordChange = { draft = draft.copy(password = it) },
                            onToggleShowPassword = { showSecret = !showSecret },
                        )
                    }
                } else {
                    SettingsTonalSection(
                        header = "S3 对象存储",
                        palette = palette,
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        S3CredentialFields(
                            draft = draft,
                            showSecret = showSecret,
                            enabled = !isSyncing && !isTestingConnection,
                            palette = palette,
                            onDraftChange = { draft = it },
                            onToggleShowSecret = { showSecret = !showSecret },
                        )
                    }
                }
            }

            val canSaveInline = !isSyncing && !isTestingConnection && draft.isConfigured
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
            ) {
                Ios27GlassCapsuleButton(
                    text = if (isTestingConnection) "测试中…" else "测试连接",
                    icon = SquartorIcons.CloudSync,
                    palette = palette,
                    enabled = canSaveInline,
                    prominent = false,
                    isLoading = isTestingConnection,
                    modifier = Modifier.weight(1f),
                    onClick = { runConnectionTest(draft.applyTo(cloudSync)) },
                )
                Ios27GlassCapsuleButton(
                    text = if (isSyncing) "正在连接…" else "保存并连接",
                    icon = SquartorIcons.Save,
                    palette = palette,
                    enabled = canSaveInline,
                    prominent = true,
                    isLoading = isSyncing,
                    modifier = Modifier.weight(1.25f),
                    onClick = {
                        connectionTestResult = null
                        onSaveCloudSync(draft.applyTo(cloudSync))
                    },
                )
            }

            AnimatedVisibility(
                visible = connectionTestResult != null,
                enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
            ) {
                connectionTestResult?.let { result ->
                    CloudConnectionTestStatusPill(
                        result = result,
                        palette = palette,
                        onDismiss = { connectionTestResult = null },
                    )
                }
            }

            AnimatedVisibility(
                visible = !isSyncing && !syncFeedbackMessage.isNullOrBlank(),
                enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
            ) {
                SyncFeedbackStatusPill(
                    message = syncFeedbackMessage.orEmpty(),
                    palette = palette,
                    onDismiss = onDismissSyncFeedback,
                )
            }
        } else {
            val resolvedSmartSync = onSyncSmart ?: onSyncUpload
            val providerLabel = cloudSync.activeProviderDisplayName
            SettingsTonalSection(
                header = "连接状态",
                palette = palette,
            ) {
                SettingsActionRow(
                    title = "已连接 $providerLabel",
                    value = "编辑",
                    palette = palette,
                    enabled = !isSyncing && !isTestingConnection,
                    onClick = onOpenWebDavConfig,
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(SquartorSurfaces.success(palette.isLight)),
                        )
                    },
                )
                SettingsRowDivider(palette)
                val syncTitle = if (isSyncing) "正在双向同步…" else "立即双向同步"
                val syncSubtitle = when {
                    isSyncing -> "正在拉取并合并云端状态…"
                    !syncFeedbackMessage.isNullOrBlank() -> syncFeedbackMessage
                    else -> null
                }
                val crispSyncAccent = resolveAppleCrispAccentInk(palette, !palette.isLight)
                val syncTitleColor by animateColorAsState(
                    targetValue = if (isSyncing) palette.muted else crispSyncAccent,
                    animationSpec = tween(220),
                    label = "cloudSyncTitleColor",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
                        .settingsSolidRowPressFeedback(
                            enabled = !isSyncing && !isTestingConnection,
                            palette = palette,
                            onClick = resolvedSmartSync,
                        )
                        .padding(horizontal = SquartorSpacing.Md, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                ) {
                    AnimatedContent(
                        targetState = syncTitle to syncSubtitle,
                        transitionSpec = {
                            (fadeIn(tween(210, easing = FastOutSlowInEasing)) +
                                slideInVertically(tween(210, easing = FastOutSlowInEasing)) { it / 5 })
                                .togetherWith(
                                    fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                        slideOutVertically(tween(140, easing = FastOutSlowInEasing)) { -it / 5 },
                                )
                        },
                        label = "cloudSyncStatusCrossfade",
                        modifier = Modifier.weight(1f),
                    ) { (animatedTitle, animatedSub) ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = animatedTitle,
                                color = syncTitleColor,
                                style = SquartorTypography.Body.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!animatedSub.isNullOrBlank()) {
                                Text(
                                    text = animatedSub,
                                    color = palette.muted,
                                    style = SquartorTypography.Caption,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    AnimatedContent(
                        targetState = isSyncing,
                        transitionSpec = {
                            (fadeIn(tween(200)) + scaleIn(initialScale = 0.8f, animationSpec = tween(200)))
                                .togetherWith(
                                    fadeOut(tween(140)) + scaleOut(targetScale = 0.8f, animationSpec = tween(140)),
                                )
                        },
                        label = "cloudSyncTrailingIndicator",
                    ) { syncingNow ->
                        if (syncingNow) {
                            LiquidGlassActivityIndicator(
                                color = crispSyncAccent,
                                modifier = Modifier.size(SquartorIconSizes.Inline),
                            )
                        } else {
                            Icon(
                                imageVector = SquartorIcons.ChevronRight,
                                contentDescription = null,
                                tint = palette.text.copy(alpha = 0.34f),
                                modifier = Modifier.size(SquartorIconSizes.Menu),
                            )
                        }
                    }
                }
                SettingsRowDivider(palette)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(
                            minHeight = if (connectionTestResult == null) SquartorDimensions.RowStandard else 64.dp,
                        )
                        .settingsSolidRowPressFeedback(
                            enabled = !isSyncing && !isTestingConnection,
                            palette = palette,
                            onClick = { runConnectionTest(cloudSync) },
                        )
                        .padding(horizontal = SquartorSpacing.Md, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = if (isTestingConnection) "正在测试连接…" else "测试连接",
                            color = if (isSyncing || isTestingConnection) palette.muted else palette.text,
                            style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        connectionTestResult?.let { res ->
                            Text(
                                text = res.message,
                                color = if (res.ok) {
                                    SquartorSurfaces.success(palette.isLight)
                                } else {
                                    SquartorSurfaces.danger(palette.isLight)
                                },
                                style = SquartorTypography.Caption,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    when {
                        isTestingConnection -> LiquidGlassActivityIndicator(
                            color = crispSyncAccent,
                            modifier = Modifier.size(SquartorIconSizes.Inline),
                        )
                        connectionTestResult != null -> {
                            val ok = connectionTestResult!!.ok
                            Icon(
                                imageVector = if (ok) SquartorIcons.CheckCircle else SquartorIcons.Warning,
                                contentDescription = null,
                                tint = if (ok) {
                                    SquartorSurfaces.success(palette.isLight)
                                } else {
                                    SquartorSurfaces.danger(palette.isLight)
                                },
                                modifier = Modifier.size(SquartorIconSizes.Menu),
                            )
                        }
                        else -> Icon(
                            imageVector = SquartorIcons.ChevronRight,
                            contentDescription = null,
                            tint = palette.text.copy(alpha = 0.34f),
                            modifier = Modifier.size(SquartorIconSizes.Menu),
                        )
                    }
                }
                SettingsRowDivider(palette)
                SettingsToggleRow(
                    title = "冷启动自动下载",
                    checked = cloudSync.autoDownloadOnStartup,
                    palette = palette,
                    onCheckedChange = { enabled ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSaveCloudSync(cloudSync.copy(autoDownloadOnStartup = enabled))
                    },
                )
                SettingsRowDivider(palette)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SquartorSpacing.Md, vertical = SquartorSpacing.Sm),
                    verticalArrangement = Arrangement.spacedBy(SquartorSpacing.Xs),
                ) {
                    StorageMetricRow(
                        label = "上次上传",
                        value = formatSyncTimestamp(cloudSync.lastUploadAtMillis),
                        palette = palette,
                    )
                    StorageMetricRow(
                        label = "上次下载",
                        value = formatSyncTimestamp(cloudSync.lastDownloadAtMillis),
                        palette = palette,
                    )
                }
            }

            val cloudBookActions = LocalCloudBookActions.current
            val resolvedBatchStatus = cloudBookBatchStatus ?: LocalCloudBookBatchStatusState.current?.value
            val isUploadingBooks = resolvedBatchStatus?.isRunning == true
            val resolvedUploadAllBooks = onUploadAllCloudBooks ?: cloudBookActions?.onUploadAllPending
            val crispBookSyncAccent = resolveAppleCrispAccentInk(palette, !palette.isLight)
            val localBooksCount = remember(books) { books.count { it.isLocalFileFormat } }
            val syncedBooksCount = remember(books) {
                books.count { it.isLocalFileFormat && !it.cloudBlobKey.isNullOrBlank() }
            }
            val cloudOnlyCount = remember(books) { books.count { it.isCloudOnly } }
            val sizeCapOptions = remember {
                listOf(
                    50 to "50 MB",
                    100 to "100 MB",
                    150 to "150 MB",
                    300 to "300 MB",
                    500 to "500 MB",
                )
            }
            SettingsTonalSection(
                header = "书籍文件同步",
                palette = palette,
            ) {
                SettingsToggleRow(
                    title = "同步书籍文件",
                    checked = cloudSync.syncBookFiles,
                    palette = palette,
                    onCheckedChange = { enabled ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSaveCloudSync(cloudSync.copy(syncBookFiles = enabled))
                    },
                )
                AnimatedVisibility(
                    visible = cloudSync.syncBookFiles,
                    enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                    exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsRowDivider(palette)
                        SettingsToggleRow(
                            title = "仅在 Wi-Fi 下自动上传",
                            checked = cloudSync.syncBookFilesWifiOnly,
                            palette = palette,
                            onCheckedChange = { wifiOnly ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSaveCloudSync(cloudSync.copy(syncBookFilesWifiOnly = wifiOnly))
                            },
                        )
                        SettingsRowDivider(palette)
                        val selectedCapMb = remember(cloudSync.syncBookFilesMaxSizeMb, sizeCapOptions) {
                            sizeCapOptions.minByOrNull { kotlin.math.abs(it.first - cloudSync.syncBookFilesMaxSizeMb) }?.first
                                ?: 150
                        }
                        SettingsPickerRow(
                            title = "自动上传单本上限",
                            options = sizeCapOptions,
                            selected = selectedCapMb,
                            palette = palette,
                            popoverWidth = 144.dp,
                            onSelect = { nextMb ->
                                onSaveCloudSync(cloudSync.copy(syncBookFilesMaxSizeMb = nextMb))
                            },
                        )
                    }
                }
                SettingsRowDivider(palette)
                val uploadRowTitle = if (resolvedBatchStatus != null && resolvedBatchStatus.isRunning) {
                    "正在上传书籍（${resolvedBatchStatus.completed}/${resolvedBatchStatus.total}）…"
                } else {
                    "立即上传本地书籍"
                }
                val batchCurrentTitle = resolvedBatchStatus?.currentTitle.orEmpty()
                val batchSummaryMessage = resolvedBatchStatus?.summaryMessage.orEmpty()
                val uploadRowSubtitle = when {
                    isUploadingBooks && batchCurrentTitle.isNotBlank() ->
                        "当前：$batchCurrentTitle"
                    batchSummaryMessage.isNotBlank() ->
                        batchSummaryMessage
                    localBooksCount > 0 -> buildString {
                        append("已备份 $syncedBooksCount/$localBooksCount 本")
                        if (cloudOnlyCount > 0) append(" · $cloudOnlyCount 本仅云端")
                    }
                    else -> "暂无本地书籍可上传"
                }
                val canUploadNow = !isSyncing && !isTestingConnection && !isUploadingBooks && resolvedUploadAllBooks != null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
                        .settingsSolidRowPressFeedback(
                            enabled = canUploadNow,
                            palette = palette,
                            onClick = { resolvedUploadAllBooks?.invoke() },
                        )
                        .padding(horizontal = SquartorSpacing.Md, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = uploadRowTitle,
                            color = if (canUploadNow) crispBookSyncAccent else palette.muted,
                            style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!uploadRowSubtitle.isNullOrBlank()) {
                            Text(
                                text = uploadRowSubtitle,
                                color = palette.muted,
                                style = SquartorTypography.Caption,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (isUploadingBooks) {
                        LiquidGlassActivityIndicator(
                            color = crispBookSyncAccent,
                            modifier = Modifier.size(SquartorIconSizes.Inline),
                        )
                    } else {
                        Icon(
                            imageVector = SquartorIcons.ChevronRight,
                            contentDescription = null,
                            tint = palette.text.copy(alpha = 0.34f),
                            modifier = Modifier.size(SquartorIconSizes.Menu),
                        )
                    }
                }
            }

            val storageReport = LocalCloudStorageReportState.current?.value
            val isStorageBusy = LocalCloudStorageBusyState.current?.value == true
            val canInspectStorage = !isSyncing && !isTestingConnection && !isUploadingBooks && !isStorageBusy &&
                cloudBookActions != null
            SettingsTonalSection(
                header = "云端存储空间",
                palette = palette,
            ) {
                val inspectTitle = when {
                    isStorageBusy -> "正在统计云端空间…"
                    storageReport != null -> "刷新云端空间占用"
                    else -> "统计云端空间占用"
                }
                val inspectSubtitle = storageReport?.let { formatCloudStorageReportSubtitle(it) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
                        .settingsSolidRowPressFeedback(
                            enabled = canInspectStorage,
                            palette = palette,
                            onClick = { cloudBookActions?.onInspectCloudStorage?.invoke() },
                        )
                        .padding(horizontal = SquartorSpacing.Md, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = inspectTitle,
                            color = if (canInspectStorage) crispBookSyncAccent else palette.muted,
                            style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!inspectSubtitle.isNullOrBlank()) {
                            Text(
                                text = inspectSubtitle,
                                color = palette.muted,
                                style = SquartorTypography.Caption,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (isStorageBusy) {
                        LiquidGlassActivityIndicator(
                            color = crispBookSyncAccent,
                            modifier = Modifier.size(SquartorIconSizes.Inline),
                        )
                    } else {
                        Icon(
                            imageVector = SquartorIcons.ChevronRight,
                            contentDescription = null,
                            tint = palette.text.copy(alpha = 0.34f),
                            modifier = Modifier.size(SquartorIconSizes.Menu),
                        )
                    }
                }
                AnimatedVisibility(
                    visible = storageReport != null && storageReport.supportsListing,
                    enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                    exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
                ) {
                    val report = storageReport
                    if (report != null) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsRowDivider(palette)
                            if (report.orphanKeys.isNotEmpty()) {
                                val canClean = canInspectStorage
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
                                        .settingsSolidRowPressFeedback(
                                            enabled = canClean,
                                            palette = palette,
                                            onClick = { pendingOverwriteAction = "clean_orphans" },
                                        )
                                        .padding(horizontal = SquartorSpacing.Md, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = "清理冗余云端文件",
                                            color = if (canClean) {
                                                SquartorSurfaces.danger(palette.isLight)
                                            } else {
                                                palette.muted
                                            },
                                            style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${report.orphanKeys.size} 个未引用文件 · 可释放 ${StorageStats.formatBytes(report.orphanBytes)}",
                                            color = palette.muted,
                                            style = SquartorTypography.Caption,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        imageVector = SquartorIcons.ChevronRight,
                                        contentDescription = null,
                                        tint = palette.text.copy(alpha = 0.34f),
                                        modifier = Modifier.size(SquartorIconSizes.Menu),
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
                                        .padding(horizontal = SquartorSpacing.Md, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                                ) {
                                    Text(
                                        text = "云端无冗余文件",
                                        color = palette.muted,
                                        style = SquartorTypography.Body,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        imageVector = SquartorIcons.CheckCircle,
                                        contentDescription = null,
                                        tint = SquartorSurfaces.success(palette.isLight),
                                        modifier = Modifier.size(SquartorIconSizes.Menu),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SettingsTonalSection(
                header = "单向强制覆盖",
                palette = palette,
            ) {
                SettingsActionRow(
                    title = "仅上传覆盖云端",
                    palette = palette,
                    destructive = true,
                    enabled = !isSyncing && !isTestingConnection,
                    onClick = { pendingOverwriteAction = "upload" },
                )
                SettingsRowDivider(palette)
                SettingsActionRow(
                    title = "仅下载覆盖本机",
                    palette = palette,
                    destructive = true,
                    enabled = !isSyncing && !isTestingConnection,
                    onClick = { pendingOverwriteAction = "download" },
                )
            }
        }
    }
}

@Composable
private fun CloudSyncProviderSegmentedBar(
    selected: CloudSyncProvider,
    palette: AppPalette,
    enabled: Boolean,
    onSelect: (CloudSyncProvider) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = !palette.isLight
    val trackBg = if (isDark) Color(0xFF1F2027) else SquartorSurfaces.SegmentedTrackLight
    val thumbBg = if (isDark) Color(0xFF45464E) else Color.White
    val selectedInk = if (isDark) Color.White else Color(0xFF1C1C1E)
    val unselectedInk = if (isDark) Color(0xFFEBEBF5).copy(alpha = 0.56f) else Color(0xFF3C3C43).copy(alpha = 0.60f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(CircleShape)
            .background(trackBg)
            .padding(3.dp),
    ) {
        val halfWidth = maxWidth / 2
        val thumbOffset by animateDpAsState(
            targetValue = if (selected == CloudSyncProvider.WEBDAV) 0.dp else halfWidth,
            animationSpec = spring(
                dampingRatio = SquartorMotion.SegmentedSwitch.dampingRatio,
                stiffness = SquartorMotion.SegmentedSwitch.stiffness,
            ),
            label = "cloudSyncProviderSegThumb",
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(halfWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(thumbBg),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            CloudSyncProvider.entries.forEach { option ->
                val isSelected = option == selected
                val labelColor by animateColorAsState(
                    targetValue = if (isSelected) selectedInk else unselectedInk,
                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                    label = "cloudProviderSegmentText_${option.name}",
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(
                            enabled = enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (!isSelected) {
                                onSelect(option)
                            }
                        },
                ) {
                    Text(
                        text = option.label,
                        color = labelColor,
                        style = SquartorTypography.Subhead.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun WebDavCredentialFields(
    endpoint: String,
    username: String,
    password: String,
    showPassword: Boolean,
    enabled: Boolean,
    palette: AppPalette,
    onEndpointChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onToggleShowPassword: () -> Unit,
) {
    InsetGlassTextFieldRow(
        label = "服务器",
        value = endpoint,
        placeholder = "https://dav.example.com/dav/",
        palette = palette,
        enabled = enabled,
        onValueChange = onEndpointChange,
    )
    SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
    InsetGlassTextFieldRow(
        label = "账号",
        value = username,
        placeholder = "用户名或邮箱",
        palette = palette,
        enabled = enabled,
        onValueChange = onUsernameChange,
    )
    SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
    InsetGlassTextFieldRow(
        label = "授权码",
        value = password,
        placeholder = "应用专用密码",
        palette = palette,
        enabled = enabled,
        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
        onValueChange = onPasswordChange,
        trailingContent = {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(enabled = enabled) { onToggleShowPassword() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (showPassword) SquartorIcons.VisibilityOff else SquartorIcons.Visibility,
                    contentDescription = if (showPassword) "隐藏授权码" else "显示授权码",
                    tint = palette.muted,
                    modifier = Modifier.size(SquartorIconSizes.Menu),
                )
            }
        },
    )
}

@Composable
private fun S3CredentialFields(
    draft: CloudSyncFormDraft,
    showSecret: Boolean,
    enabled: Boolean,
    palette: AppPalette,
    onDraftChange: (CloudSyncFormDraft) -> Unit,
    onToggleShowSecret: () -> Unit,
) {
    val presetOptions = remember {
        S3ProviderPreset.entries.map { it to it.label }
    }
    SettingsPickerRow(
        title = "服务商预设",
        options = presetOptions,
        selected = draft.s3Preset,
        palette = palette,
        popoverWidth = 216.dp,
        onSelect = { nextPreset ->
            if (!enabled) return@SettingsPickerRow
            val prevDefaultRegion = draft.s3Preset.defaultRegion
            val nextRegion = if (draft.s3Region.isBlank() || draft.s3Region == prevDefaultRegion) {
                nextPreset.defaultRegion
            } else {
                draft.s3Region
            }
            onDraftChange(
                draft.copy(
                    s3Preset = nextPreset,
                    s3Region = nextRegion,
                    s3ForcePathStyle = nextPreset.defaultForcePathStyle,
                ),
            )
        },
    )
    SettingsRowDivider(palette)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SquartorSpacing.Md),
    ) {
        InsetGlassTextFieldRow(
            label = "Endpoint",
            value = draft.s3Endpoint,
            placeholder = draft.s3Preset.endpointPlaceholder,
            palette = palette,
            enabled = enabled,
            labelWidth = 82.dp,
            onValueChange = { onDraftChange(draft.copy(s3Endpoint = it)) },
        )
        SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
        InsetGlassTextFieldRow(
            label = "存储桶",
            value = draft.s3Bucket,
            placeholder = "bucket-name",
            palette = palette,
            enabled = enabled,
            labelWidth = 82.dp,
            onValueChange = { onDraftChange(draft.copy(s3Bucket = it)) },
        )
        SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
        InsetGlassTextFieldRow(
            label = "区域",
            value = draft.s3Region,
            placeholder = draft.s3Preset.regionPlaceholder,
            palette = palette,
            enabled = enabled,
            labelWidth = 82.dp,
            onValueChange = { onDraftChange(draft.copy(s3Region = it)) },
        )
        SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
        InsetGlassTextFieldRow(
            label = "Access Key",
            value = draft.s3AccessKeyId,
            placeholder = "Access Key ID",
            palette = palette,
            enabled = enabled,
            labelWidth = 82.dp,
            onValueChange = { onDraftChange(draft.copy(s3AccessKeyId = it)) },
        )
        SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
        InsetGlassTextFieldRow(
            label = "Secret Key",
            value = draft.s3SecretAccessKey,
            placeholder = "Secret Access Key",
            palette = palette,
            enabled = enabled,
            labelWidth = 82.dp,
            visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
            onValueChange = { onDraftChange(draft.copy(s3SecretAccessKey = it)) },
            trailingContent = {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(enabled = enabled) { onToggleShowSecret() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (showSecret) SquartorIcons.VisibilityOff else SquartorIcons.Visibility,
                        contentDescription = if (showSecret) "隐藏密钥" else "显示密钥",
                        tint = palette.muted,
                        modifier = Modifier.size(SquartorIconSizes.Menu),
                    )
                }
            },
        )
        SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
        InsetGlassTextFieldRow(
            label = "同步目录",
            value = draft.s3PathPrefix,
            placeholder = "SQuartor",
            palette = palette,
            enabled = enabled,
            labelWidth = 82.dp,
            onValueChange = { onDraftChange(draft.copy(s3PathPrefix = it)) },
        )
    }
    SettingsRowDivider(palette)
    SettingsToggleRow(
        title = "Path-Style 访问",
        subtitle = "Cloudflare R2 / MinIO 建议开启，阿里云 OSS / 腾讯云 COS 需关闭",
        checked = draft.s3ForcePathStyle,
        palette = palette,
        onCheckedChange = { checked ->
            if (enabled) onDraftChange(draft.copy(s3ForcePathStyle = checked))
        },
    )
}

@Composable
private fun CloudConnectionTestStatusPill(
    result: CloudConnectionTestResult,
    palette: AppPalette,
    onDismiss: () -> Unit,
) {
    val isLight = palette.isLight
    val accent = if (result.ok) {
        SquartorSurfaces.success(isLight)
    } else {
        SquartorSurfaces.danger(isLight)
    }
    val pillBg = accent.copy(alpha = if (isLight) 0.10f else 0.16f)
    val shape = RoundedCornerShape(SquartorRadius.InsetGroup)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pillBg, shape)
            .clickable { onDismiss() }
            .padding(horizontal = SquartorSpacing.Md, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
    ) {
        Icon(
            imageVector = if (result.ok) SquartorIcons.CheckCircle else SquartorIcons.Warning,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(SquartorIconSizes.Menu),
        )
        Text(
            text = result.message,
            color = palette.text,
            style = SquartorTypography.Caption.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun CloudSyncConfigBottomSheet(
    visible: Boolean,
    cloudSync: CloudSyncSettings,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    isSyncing: Boolean,
    onDismiss: () -> Unit,
    onSave: (CloudSyncSettings) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var draft by remember(cloudSync, visible) { mutableStateOf(CloudSyncFormDraft.from(cloudSync)) }
    var showSecret by remember(visible) { mutableStateOf(false) }
    var isTesting by remember(visible) { mutableStateOf(false) }
    var testResult by remember(visible) { mutableStateOf<CloudConnectionTestResult?>(null) }

    val canSave = !isSyncing && !isTesting && draft.isConfigured
    val insetShape = RoundedCornerShape(SquartorRadius.InsetGroup)

    LiquidGlassSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = SquartorZLayer.RootModal,
        horizontalPadding = SquartorSpacing.ScreenHorizontal,
        verticalPadding = SquartorSpacing.Md,
    ) {
        val isLight = palette.isLight
        val saveBtnBg by animateColorAsState(
            targetValue = if (canSave) {
                palette.primary
            } else {
                palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
            },
            animationSpec = tween(durationMillis = 220),
            label = "cloudSyncSaveBtnBg",
        )
        val saveBtnTextColor by animateColorAsState(
            targetValue = if (canSave) Color.White else palette.text.copy(alpha = SquartorSurfaces.DisabledAlpha),
            animationSpec = tween(durationMillis = 220),
            label = "cloudSyncSaveBtnText",
        )

        SettingsSheetHeaderBar(
            title = "配置云同步",
            palette = palette,
            onDismiss = onDismiss,
            trailingContent = {
                Box(
                    modifier = Modifier
                        .height(SquartorDimensions.SheetActionOrbSize)
                        .clip(CircleShape)
                        .background(saveBtnBg)
                        .settingsSolidRowPressFeedback(
                            enabled = canSave,
                            palette = palette,
                            tintOnPress = false,
                            onClick = { onSave(draft.applyTo(cloudSync)) },
                        )
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "保存",
                        color = saveBtnTextColor,
                        style = opticalCenteredButtonTextStyle(SquartorTypography.Subhead.fontSize, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            },
        )

        val scrollState = rememberScrollState()
        val sheetOverscroll = Modifier.shelfTanhVerticalOverscroll(maxPullDp = 44.dp)
        val density = LocalDensity.current
        val windowHeightDp = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
        // Expand sheet viewport generously so the full S3 form + "测试连接" button fits on standard
        // phones without requiring vertical scrolling, while applying DESIGN.md scrollEdgeVeil
        // whenever content does exceed the viewport (e.g. IME open or smaller screens).
        // Note: InWindowVitroBottomSheetCore already applies outer .imePadding(), so weight(1f, fill = false)
        // adapts cleanly when the keyboard appears without double-padding.
        val maxContentHeightDp = (windowHeightDp - 140.dp).coerceIn(580.dp, 740.dp)
        val canScrollAny = scrollState.canScrollBackward || scrollState.canScrollForward
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            Column(
                verticalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = maxContentHeightDp)
                    .scrollEdgeVeil(
                        spec = ScrollEdgeTokens.Footnote,
                        enableTop = scrollState.canScrollBackward,
                        enableBottom = scrollState.canScrollForward,
                        enabled = canScrollAny,
                    )
                    .verticalScroll(scrollState)
                    .then(sheetOverscroll),
            ) {
                CloudSyncProviderSegmentedBar(
                    selected = draft.provider,
                    palette = palette,
                    enabled = !isSyncing && !isTesting,
                    onSelect = { next ->
                        if (draft.provider != next) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            draft = draft.copy(provider = next)
                            testResult = null
                        }
                    },
                )

                // Zero-border solid L1-Inset form card inside LiquidGlassSheet (DESIGN.md §4.2)
                AnimatedContent(
                    targetState = draft.provider,
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        val enterOffset: (Int) -> Int = { fullW -> if (forward) fullW / 12 else -fullW / 12 }
                        val exitOffset: (Int) -> Int = { fullW -> if (forward) -fullW / 12 else fullW / 12 }
                        (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(220, easing = FastOutSlowInEasing), initialOffsetX = enterOffset))
                            .togetherWith(
                                fadeOut(tween(130, easing = FastOutSlowInEasing)) +
                                    slideOutHorizontally(tween(160, easing = FastOutSlowInEasing), targetOffsetX = exitOffset),
                            )
                            .using(
                                SizeTransform(clip = true) { _, _ ->
                                    spring(dampingRatio = 0.86f, stiffness = 420f)
                                },
                            )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(insetShape)
                        .background(SquartorSurfaces.insetCard(isLight), insetShape),
                    label = "cloudSyncSheetProviderForm",
                ) { activeProvider ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = if (activeProvider == CloudSyncProvider.WEBDAV) SquartorSpacing.Md else 0.dp,
                            ),
                    ) {
                        if (activeProvider == CloudSyncProvider.WEBDAV) {
                            WebDavCredentialFields(
                                endpoint = draft.endpoint,
                                username = draft.username,
                                password = draft.password,
                                showPassword = showSecret,
                                enabled = !isSyncing && !isTesting,
                                palette = palette,
                                onEndpointChange = { draft = draft.copy(endpoint = it) },
                                onUsernameChange = { draft = draft.copy(username = it) },
                                onPasswordChange = { draft = draft.copy(password = it) },
                                onToggleShowPassword = { showSecret = !showSecret },
                            )
                        } else {
                            S3CredentialFields(
                                draft = draft,
                                showSecret = showSecret,
                                enabled = !isSyncing && !isTesting,
                                palette = palette,
                                onDraftChange = { draft = it },
                                onToggleShowSecret = { showSecret = !showSecret },
                            )
                        }
                    }
                }

                Ios27GlassCapsuleButton(
                    text = if (isTesting) "正在测试连接…" else "测试连接",
                    icon = SquartorIcons.CloudSync,
                    palette = palette,
                    enabled = canSave,
                    prominent = false,
                    isLoading = isTesting,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (isTesting || isSyncing) return@Ios27GlassCapsuleButton
                        isTesting = true
                        testResult = null
                        val candidate = draft.applyTo(cloudSync)
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                CloudSyncBackendFactory.testConnection(candidate)
                            }
                            testResult = res
                            isTesting = false
                        }
                    },
                )

                AnimatedVisibility(
                    visible = testResult != null,
                    enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                    exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
                ) {
                    testResult?.let { res ->
                        CloudConnectionTestStatusPill(
                            result = res,
                            palette = palette,
                            onDismiss = { testResult = null },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

internal fun formatCloudStorageReportSubtitle(
    report: com.squartor.reader.data.CloudStorageUsageReport,
): String {
    if (!report.supportsListing) return "当前服务器不支持目录统计"
    fun fmtNbsp(bytes: Long): String = StorageStats.formatBytes(bytes).replace(' ', '\u00A0')
    val totalPart = "共\u00A0${fmtNbsp(report.totalBytes)}"
    val details = buildList {
        if (report.booksBytes > 0L) add("书\u2060籍\u00A0${fmtNbsp(report.booksBytes)}")
        if (report.coversBytes > 0L) add("封\u2060面\u00A0${fmtNbsp(report.coversBytes)}")
        if (report.fontsBytes > 0L) add("字\u2060体\u00A0${fmtNbsp(report.fontsBytes)}")
    }
    return when {
        details.isEmpty() -> totalPart
        details.size >= 3 -> "$totalPart\n${details.joinToString(" · ")}"
        else -> "$totalPart · ${details.joinToString(" · ")}"
    }
}
