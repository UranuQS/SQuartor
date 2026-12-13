package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.InWindowVitroModal
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.glassPressable
import io.github.itshedimisawi.vitro.GlassBackdrop

@Composable
internal fun HyperOsStorageLegendItem(
    dotColor: Color,
    label: String,
    value: String,
    percentLabel: String?,
    selected: Boolean,
    dimmed: Boolean,
    palette: AppPalette,
    onClick: () -> Unit,
) {
    val itemShape = RoundedCornerShape(14.dp)
    val bg = if (selected) {
        dotColor.copy(alpha = if (palette.isLight) 0.10f else 0.16f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(itemShape)
            .background(bg, itemShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .graphicsLayer { alpha = if (dimmed) 0.42f else 1f }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(if (selected) 9.dp else 8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = label,
                    color = if (selected) palette.text else palette.muted,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = value,
                    color = palette.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    style = TabularNumStyle,
                    maxLines = 1,
                )
                if (!percentLabel.isNullOrBlank()) {
                    Text(
                        text = percentLabel,
                        color = if (selected) dotColor else palette.subtle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        style = TabularNumStyle,
                        maxLines = 1,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = if (selected) dotColor else palette.subtle.copy(alpha = 0.65f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
internal fun StorageCategoryLegendRow(
    dotColor: Color,
    label: String,
    value: String,
    palette: AppPalette,
    percentLabel: String? = null,
    selected: Boolean = false,
    dimmed: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val rowShape = RoundedCornerShape(12.dp)
    val rowBg = if (selected) {
        dotColor.copy(alpha = if (palette.isLight) 0.10f else 0.16f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(rowBg, rowShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .graphicsLayer { alpha = if (dimmed) 0.46f else 1f }
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(if (selected) 10.dp else 9.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            color = if (selected) palette.text else palette.muted,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        if (!percentLabel.isNullOrBlank()) {
            Text(
                text = percentLabel,
                color = if (selected) dotColor else palette.subtle,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                style = TabularNumStyle,
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = value,
            color = palette.text,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            style = TabularNumStyle,
        )
    }
}

private const val WEBDAV_SYNC_SCOPE_FOOTER =
    "同步内容：阅读进度、书签、书架分类、阅读统计、应用设置、在线藏书、书源与 Cookie（不含本地书籍文件与批注）。"

/**
 * 「WebDAV 同步」子页：
 * - 未配置首次进入时直接内嵌标准 iOS Inset Grouped 配置表单 + 「保存并连接」，一步完成配置无需二次弹窗；
 * - 已配置时以统一 `IosSettingsSection` 分组展示连接状态、立即同步、编辑配置与二次确认覆盖操作。
 */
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
    val accentPalette = rememberSettingsAccentPalette(palette)
    var pendingOverwriteAction by remember { mutableStateOf<String?>(null) }
    var endpoint by remember(cloudSync.endpoint) { mutableStateOf(cloudSync.endpoint) }
    var username by remember(cloudSync.username) { mutableStateOf(cloudSync.username) }
    var password by remember(cloudSync.password) { mutableStateOf(cloudSync.password) }
    var showPassword by remember { mutableStateOf(false) }

    SubPageScaffold(
        title = "WebDAV 同步",
        palette = palette,
        onBack = onBack,
    ) {
        if (!cloudSync.configured) {
            val canSaveInline = !isSyncing &&
                endpoint.trim().isNotEmpty() &&
                username.trim().isNotEmpty() &&
                password.isNotEmpty()

            IosSettingsSection(
                header = "WebDAV 服务器",
                footer = WEBDAV_SYNC_SCOPE_FOOTER,
                palette = palette,
                contentPadding = PaddingValues(horizontal = 16.dp),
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
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "隐藏授权码" else "显示授权码",
                                tint = palette.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                )
            }

            Ios27GlassCapsuleButton(
                text = if (isSyncing) "正在连接…" else "保存并连接",
                icon = Icons.Rounded.Save,
                palette = accentPalette,
                enabled = canSaveInline,
                prominent = true,
                isLoading = isSyncing,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                    palette = accentPalette,
                    onDismiss = onDismissSyncFeedback,
                )
            }
        } else {
            val topRowShape = remember { RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp) }
            val bottomRowShape = remember { RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp) }
            val resolvedSmartSync = onSyncSmart ?: onSyncUpload
            IosSettingsSection(
                header = "连接状态",
                footer = WEBDAV_SYNC_SCOPE_FOOTER,
                palette = palette,
            ) {
                SettingsActionRow(
                    title = "已连接 WebDAV",
                    subtitle = cloudSync.endpoint,
                    value = "编辑",
                    palette = palette,
                    enabled = !isSyncing,
                    rowShape = topRowShape,
                    onClick = onOpenWebDavConfig,
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981)),
                        )
                    },
                )
                SettingsRowDivider(palette)
                val syncTitle = if (isSyncing) "正在双向同步…" else "立即同步"
                val syncSubtitle = when {
                    isSyncing -> "正在拉取合并云端并推送最新状态…"
                    !syncFeedbackMessage.isNullOrBlank() -> syncFeedbackMessage
                    else -> "自动合并云端与本机最新数据"
                }
                val syncTitleColor by androidx.compose.animation.animateColorAsState(
                    targetValue = if (isSyncing) palette.muted else accentPalette.accentText,
                    animationSpec = androidx.compose.animation.core.tween(220),
                    label = "webDavSyncTitleColor",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .clickable(
                            enabled = !isSyncing,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            resolvedSmartSync()
                        }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    androidx.compose.animation.AnimatedContent(
                        targetState = syncTitle to syncSubtitle,
                        transitionSpec = {
                            (androidx.compose.animation.fadeIn(
                                androidx.compose.animation.core.tween(210, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                            ) + androidx.compose.animation.slideInVertically(
                                androidx.compose.animation.core.tween(210, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                            ) { it / 5 })
                                .togetherWith(
                                    androidx.compose.animation.fadeOut(
                                        androidx.compose.animation.core.tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                    ) + androidx.compose.animation.slideOutVertically(
                                        androidx.compose.animation.core.tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                    ) { -it / 5 },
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
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = animatedSub,
                                color = palette.muted,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    androidx.compose.animation.AnimatedContent(
                        targetState = isSyncing,
                        transitionSpec = {
                            (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)) +
                                androidx.compose.animation.scaleIn(initialScale = 0.8f, animationSpec = androidx.compose.animation.core.tween(200)))
                                .togetherWith(
                                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)) +
                                        androidx.compose.animation.scaleOut(targetScale = 0.8f, animationSpec = androidx.compose.animation.core.tween(140)),
                                )
                        },
                        label = "webDavSyncTrailingIndicator",
                    ) { syncingNow ->
                        if (syncingNow) {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = accentPalette.accentText,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = palette.muted.copy(alpha = 0.55f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                SettingsRowDivider(palette)
                SettingsToggleRow(
                    title = "冷启动自动下载",
                    subtitle = "每次冷启动静默拉取并合并云端进度与配置",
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
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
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

            // Dangerous one-way overwrite controls with two-step confirmation
            IosSettingsSection(
                header = "单向强制覆盖",
                footer = "「立即同步」会自动双向合并；仅当需要用单端数据彻底覆盖另一端时再使用以下操作。",
                palette = palette,
            ) {
                SettingsActionRow(
                    title = "仅上传覆盖云端",
                    palette = palette,
                    enabled = !isSyncing,
                    rowShape = topRowShape,
                    onClick = { pendingOverwriteAction = "upload" },
                )
                SettingsRowDivider(palette)
                SettingsActionRow(
                    title = "仅下载覆盖本机",
                    palette = palette,
                    enabled = !isSyncing,
                    rowShape = bottomRowShape,
                    onClick = { pendingOverwriteAction = "download" },
                )
            }
        }
    }

    val isUploadConfirm = pendingOverwriteAction == "upload"
    InWindowVitroModal(
        visible = pendingOverwriteAction != null,
        onDismissRequest = { pendingOverwriteAction = null },
        palette = accentPalette,
        backdrop = LocalVitroBackdrop.current ?: LocalSettingsModalBackdrop.current,
    ) {
        Text(
            text = if (isUploadConfirm) "确认上传覆盖云端？" else "确认下载覆盖本机？",
            color = palette.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = if (isUploadConfirm) {
                "将使用当前设备的进度、统计、设置、书源与 Cookie 覆盖云端备份（不含本地书籍文件与批注）。"
            } else {
                "将使用云端备份同步当前设备的进度、统计、设置、书源与 Cookie（不含本地书籍文件与批注）。"
            },
            color = palette.muted,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Ios27GlassCapsuleButton(
                text = "取消",
                palette = accentPalette,
                compact = true,
                modifier = Modifier.weight(1f),
                onClick = { pendingOverwriteAction = null },
            )
            Ios27GlassCapsuleButton(
                text = "确认覆盖",
                palette = accentPalette,
                compact = true,
                prominent = true,
                modifier = Modifier.weight(1f),
                onClick = {
                    val action = pendingOverwriteAction
                    pendingOverwriteAction = null
                    if (action == "upload") onSyncUpload() else onSyncDownload()
                },
            )
        }
    }
}

@Composable
internal fun WebDavConfigBottomSheet(
    visible: Boolean,
    cloudSync: CloudSyncSettings,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    isSyncing: Boolean,
    onDismiss: () -> Unit,
    onSave: (CloudSyncSettings) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var endpoint by remember(cloudSync.endpoint, visible) { mutableStateOf(cloudSync.endpoint) }
    var username by remember(cloudSync.username, visible) { mutableStateOf(cloudSync.username) }
    var password by remember(cloudSync.password, visible) { mutableStateOf(cloudSync.password) }
    var showPassword by remember(visible) { mutableStateOf(false) }

    val accentPalette = rememberSettingsAccentPalette(palette)
    val canSave = !isSyncing && endpoint.trim().isNotEmpty() && username.trim().isNotEmpty() && password.isNotEmpty()
    val formCardShape = RoundedCornerShape(18.dp)
    val formCardBg = if (palette.isLight) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.08f)
    val formCardBorder = if (palette.isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.10f)

    InWindowVitroBottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        horizontalPadding = 16.dp,
        verticalPadding = 14.dp,
        preferOpaqueIosSheet = false,
    ) {
        val isLight = palette.isLight
        val neutralOrbBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
        // Apple iOS 26 3-segment Sheet Navigation Header: [×]   配置 WebDAV   [保存]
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
                        onClick = onDismiss,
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
                    contentDescription = "取消",
                    tint = palette.text.copy(alpha = 0.78f),
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = "配置 WebDAV",
                color = palette.text,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center),
            )
            val saveBtnBg by androidx.compose.animation.animateColorAsState(
                targetValue = if (canSave) {
                    palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
                } else {
                    palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
                },
                animationSpec = tween(durationMillis = 260),
                label = "webDavSaveBtnBg",
            )
            val saveBtnTextColor by androidx.compose.animation.animateColorAsState(
                targetValue = if (canSave) Color.White else palette.text.copy(alpha = 0.36f),
                animationSpec = tween(durationMillis = 260),
                label = "webDavSaveBtnText",
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(34.dp)
                    .then(
                        if (canSave) {
                            Modifier.glassPressable(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = !isLight,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .clip(CircleShape)
                    .background(saveBtnBg)
                    .padding(horizontal = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "保存",
                    color = saveBtnTextColor,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }

        // Standard iOS Inset Grouped Form Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(formCardShape)
                .background(formCardBg, formCardShape)
                .border(width = 0.5.dp, color = formCardBorder, shape = formCardShape)
                .padding(horizontal = 16.dp),
        ) {
            InsetGlassTextFieldRow(
                label = "服务器",
                value = endpoint,
                placeholder = "https://dav.jianguoyun.com/dav/",
                onValueChange = { endpoint = it },
                enabled = !isSyncing,
                palette = palette,
            )
            Ios27GroupedDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
            InsetGlassTextFieldRow(
                label = "账号",
                value = username,
                placeholder = "用户名",
                onValueChange = { username = it },
                enabled = !isSyncing,
                palette = palette,
            )
            Ios27GroupedDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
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
                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showPassword) "隐藏授权码" else "显示授权码",
                            tint = palette.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}
