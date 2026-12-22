package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.LiquidGlassSheet
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorRadius
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorZLayer

private const val WEBDAV_SYNC_SCOPE_FOOTER =
    "同步进度、书签、书架、统计、设置与书源（不含本地书籍与批注）。"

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
    onBack: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var pendingOverwriteAction by remember { mutableStateOf<String?>(null) }
    var endpoint by remember(cloudSync.endpoint) { mutableStateOf(cloudSync.endpoint) }
    var username by remember(cloudSync.username) { mutableStateOf(cloudSync.username) }
    var password by remember(cloudSync.password) { mutableStateOf(cloudSync.password) }
    var showPassword by remember { mutableStateOf(false) }

    SubPageScaffold(
        title = "WebDAV 同步",
        palette = palette,
        onBack = onBack,
        overlays = {
            val isUploadConfirm = pendingOverwriteAction == "upload"
            SettingsConfirmActionSheet(
                visible = pendingOverwriteAction != null,
                title = if (isUploadConfirm) "确认上传覆盖云端？" else "确认下载覆盖本机？",
                message = if (isUploadConfirm) {
                    "将使用当前设备的进度、统计、设置、书源与 Cookie 覆盖云端备份。"
                } else {
                    "将使用云端备份覆盖当前设备的进度、统计、设置、书源与 Cookie。"
                },
                detailNote = "不含本地书籍文件与批注。",
                confirmText = "确认覆盖",
                destructive = true,
                palette = palette,
                backdrop = LocalSettingsModalBackdrop.current ?: LocalVitroBackdrop.current,
                onDismiss = { pendingOverwriteAction = null },
                onConfirm = {
                    val action = pendingOverwriteAction
                    pendingOverwriteAction = null
                    if (action == "upload") onSyncUpload() else onSyncDownload()
                },
            )
        },
    ) {
        if (!cloudSync.configured) {
            val canSaveInline = !isSyncing &&
                endpoint.trim().isNotEmpty() &&
                username.trim().isNotEmpty() &&
                password.isNotEmpty()

            SettingsTonalSection(
                header = "WebDAV 服务器",
                footer = WEBDAV_SYNC_SCOPE_FOOTER,
                palette = palette,
                contentPadding = PaddingValues(horizontal = SquartorSpacing.Md),
            ) {
                InsetGlassTextFieldRow(
                    label = "服务器",
                    value = endpoint,
                    placeholder = "https://dav.example.com/squartor",
                    palette = palette,
                    enabled = !isSyncing,
                    onValueChange = { endpoint = it },
                )
                SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
                InsetGlassTextFieldRow(
                    label = "账号",
                    value = username,
                    placeholder = "用户名或邮箱",
                    palette = palette,
                    enabled = !isSyncing,
                    onValueChange = { username = it },
                )
                SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
                InsetGlassTextFieldRow(
                    label = "授权码",
                    value = password,
                    placeholder = "应用专用密码",
                    palette = palette,
                    enabled = !isSyncing,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    onValueChange = { password = it },
                    trailingContent = {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable { showPassword = !showPassword },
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

            Ios27GlassCapsuleButton(
                text = if (isSyncing) "正在连接…" else "保存并连接",
                icon = SquartorIcons.Save,
                palette = palette,
                enabled = canSaveInline,
                prominent = true,
                isLoading = isSyncing,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val ep = endpoint.trim()
                    val un = username.trim()
                    onSaveCloudSync(
                        cloudSync.copy(
                            enabled = ep.isNotEmpty() && un.isNotEmpty() && password.isNotEmpty(),
                            endpoint = ep,
                            username = un,
                            password = password,
                        ),
                    )
                },
            )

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
            SettingsTonalSection(
                header = "连接状态",
                footer = WEBDAV_SYNC_SCOPE_FOOTER,
                palette = palette,
            ) {
                SettingsActionRow(
                    title = "已连接 WebDAV",
                    value = "编辑",
                    palette = palette,
                    enabled = !isSyncing,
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
                val syncTitle = if (isSyncing) "正在双向同步…" else "立即同步"
                val syncSubtitle = when {
                    isSyncing -> "正在拉取并合并云端状态…"
                    !syncFeedbackMessage.isNullOrBlank() -> syncFeedbackMessage
                    else -> null
                }
                val crispSyncAccent = resolveAppleCrispAccentInk(palette, !palette.isLight)
                val syncTitleColor by animateColorAsState(
                    targetValue = if (isSyncing) palette.muted else crispSyncAccent,
                    animationSpec = tween(220),
                    label = "webDavSyncTitleColor",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
                        .settingsSolidRowPressFeedback(
                            enabled = !isSyncing,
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
                        label = "webDavSyncStatusCrossfade",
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
                        label = "webDavSyncTrailingIndicator",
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

            SettingsTonalSection(
                header = "单向强制覆盖",
                palette = palette,
            ) {
                SettingsActionRow(
                    title = "仅上传覆盖云端",
                    palette = palette,
                    destructive = true,
                    enabled = !isSyncing,
                    onClick = { pendingOverwriteAction = "upload" },
                )
                SettingsRowDivider(palette)
                SettingsActionRow(
                    title = "仅下载覆盖本机",
                    palette = palette,
                    destructive = true,
                    enabled = !isSyncing,
                    onClick = { pendingOverwriteAction = "download" },
                )
            }
        }
    }
}

@Composable
internal fun WebDavConfigBottomSheet(
    visible: Boolean,
    cloudSync: CloudSyncSettings,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    isSyncing: Boolean,
    onDismiss: () -> Unit,
    onSave: (CloudSyncSettings) -> Unit,
) {
    var endpoint by remember(cloudSync.endpoint, visible) { mutableStateOf(cloudSync.endpoint) }
    var username by remember(cloudSync.username, visible) { mutableStateOf(cloudSync.username) }
    var password by remember(cloudSync.password, visible) { mutableStateOf(cloudSync.password) }
    var showPassword by remember(visible) { mutableStateOf(false) }

    val canSave = !isSyncing && endpoint.trim().isNotEmpty() && username.trim().isNotEmpty() && password.isNotEmpty()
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
            label = "webDavSaveBtnBg",
        )
        val saveBtnTextColor by animateColorAsState(
            targetValue = if (canSave) Color.White else palette.text.copy(alpha = SquartorSurfaces.DisabledAlpha),
            animationSpec = tween(durationMillis = 220),
            label = "webDavSaveBtnText",
        )

        SettingsSheetHeaderBar(
            title = "配置 WebDAV",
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
                            onClick = {
                                val ep = endpoint.trim()
                                val un = username.trim()
                                onSave(
                                    cloudSync.copy(
                                        enabled = ep.isNotEmpty() && un.isNotEmpty() && password.isNotEmpty(),
                                        endpoint = ep,
                                        username = un,
                                        password = password,
                                    ),
                                )
                            },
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

        // Zero-border solid L1-Inset form card inside LiquidGlassSheet (DESIGN.md §4.2)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(insetShape)
                .background(SquartorSurfaces.insetCard(isLight), insetShape)
                .padding(horizontal = SquartorSpacing.Md),
        ) {
            InsetGlassTextFieldRow(
                label = "服务器",
                value = endpoint,
                placeholder = "https://dav.example.com/dav/",
                onValueChange = { endpoint = it },
                enabled = !isSyncing,
                palette = palette,
            )
            SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
            InsetGlassTextFieldRow(
                label = "账号",
                value = username,
                placeholder = "用户名",
                onValueChange = { username = it },
                enabled = !isSyncing,
                palette = palette,
            )
            SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
            InsetGlassTextFieldRow(
                label = "授权码",
                value = password,
                placeholder = "应用密码",
                onValueChange = { password = it },
                enabled = !isSyncing,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                palette = palette,
                trailingContent = {
                    IconButton(
                        onClick = { showPassword = !showPassword },
                        modifier = Modifier.size(32.dp),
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
        Spacer(modifier = Modifier.height(6.dp))
    }
}
