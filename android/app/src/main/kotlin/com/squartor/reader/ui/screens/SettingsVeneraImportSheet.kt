package com.squartor.reader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraImportProgress
import com.squartor.reader.comic.VeneraImportResult
import com.squartor.reader.comic.VeneraImportSession
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.glassPressable
import io.github.itshedimisawi.vitro.GlassBackdrop

@Composable
internal fun VeneraImportSheet(
    visible: Boolean,
    session: VeneraImportSession?,
    importing: Boolean,
    cancelRequested: Boolean,
    progress: VeneraImportProgress?,
    result: VeneraImportResult?,
    errorMessage: String?,
    importSources: Boolean,
    importFavorites: Boolean,
    importHistory: Boolean = true,
    importLoginData: Boolean,
    loginConsentPending: Boolean,
    onImportSourcesChange: (Boolean) -> Unit,
    onImportFavoritesChange: (Boolean) -> Unit,
    onImportHistoryChange: (Boolean) -> Unit = {},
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
        (importSources || importFavorites || importHistory || importLoginData)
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
                text = "导入兼容漫画备份",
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
                            title = "阅读历史与进度",
                            detail = "同步备份中的章节进度与最近阅读记录（不覆盖本机更新的进度）",
                            checked = importHistory,
                            enabled = !importing && preview.historyCount > 0,
                            palette = palette,
                            onCheckedChange = onImportHistoryChange,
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
                label = "阅读历史",
                valueColor = palette.text,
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
            palette = rememberSettingsAccentPalette(palette),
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
        result.favoritesImported +
        result.historyImported
    val existing = result.sourcesSkipped + result.cookiesSkipped + result.favoritesExisting
    val skipped = result.sourceDataSkipped + result.favoritesSkipped + result.cookiesExpired + result.historySkipped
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
        title = "阅读历史与进度",
        detail = "已同步 ${result.historyImported} · 跳过 ${result.historySkipped}",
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
        text = "本机更新的阅读进度、已有 Cookie 与登录状态均已保留未覆盖。",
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

