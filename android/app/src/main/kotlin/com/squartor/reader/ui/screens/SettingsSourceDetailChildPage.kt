package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.squartor.reader.comic.VeneraHttpClient
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.glass.squartorDirectoryExpandEnter
import com.squartor.reader.ui.glass.squartorDirectoryExpandExit
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorTypography.tabularNumbers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Native iOS grouped-list single-source configuration page pushed horizontally from the flat
 * Extensions & Sources list (Option 1B). Exposes every per-source schema setting (`select` with
 * one-tap latency probe, `switch`, `callback`, `input`), account login, domain latency check,
 * update check, and destructive removal without nested bottom sheets or cramped popovers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComicSourceDetailChildPageContent(
    source: VeneraSourceRecord,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    busyMessage: String?,
    reLoginBusy: Boolean,
    statusMessage: String?,
    statusIsError: Boolean,
    onOpenAuth: (VeneraSourceRecord) -> Unit,
    onReLoginSource: (VeneraSourceRecord) -> Unit,
    onLogoutSource: (VeneraSourceRecord) -> Unit,
    onUpdateSource: (VeneraSourceRecord) -> Unit,
    onRemoveSource: (VeneraSourceRecord) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val isDark = !palette.isLight
    val accent = resolveAppleCrispAccentInk(palette, isDark)
    val emeraldCol = SquartorSurfaces.success(palette.isLight)
    val dangerCol = SquartorSurfaces.danger(palette.isLight)
    val chipBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.09f)

    val savedValues = remember(source.key) {
        mutableStateMapOf<String, Any?>().apply {
            putAll(repo.loadSourceSettings(source.key))
        }
    }
    var localStatus by remember(source.key) { mutableStateOf<String?>(null) }
    var localStatusIsError by remember(source.key) { mutableStateOf(false) }
    val optionProbeRttMs = remember(source.key) { mutableStateMapOf<String, Long?>() }
    val optionProbingKeys = remember(source.key) { mutableStateMapOf<String, Boolean>() }
    val domainProbeRttMs = remember(source.key) { mutableStateMapOf<String, Long?>() }
    var domainProbing by remember(source.key) { mutableStateOf(false) }
    var confirmRemove by remember(source.key) { mutableStateOf(false) }

    val activeBanner = busyMessage
        ?: localStatus
        ?: statusMessage?.takeIf { statusIsError && it.isNotBlank() }
    val activeBannerIsError = when {
        busyMessage != null -> false
        localStatus != null -> localStatusIsError
        else -> statusIsError
    }

    val uniqueDomains = remember(source.linkDomains) {
        source.linkDomains.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(6)
    }

    SubPageScaffold(
        title = source.name,
        palette = palette,
        onBack = onBack,
        sectionSpacing = SquartorSpacing.SectionGap,
        overlays = {
            SettingsConfirmActionSheet(
                visible = confirmRemove,
                title = "移除「${source.name}」？",
                message = "移除后将清除该书源脚本与本地配置，已加入书架的漫画记录不会丢失。",
                confirmText = "移除",
                destructive = true,
                palette = palette,
                onDismiss = { confirmRemove = false },
                onConfirm = {
                    confirmRemove = false
                    onRemoveSource(source)
                    onBack()
                },
            )
        },
    ) {
        val meaningfulDescription = remember(source.description) {
            val trimmed = source.description.trim()
            if (trimmed.isBlank() || trimmed == "从外部漫画备份导入") null else trimmed
        }
        if (meaningfulDescription != null) {
            Text(
                text = meaningfulDescription,
                color = settingsSecondaryTextColor(palette),
                style = SquartorTypography.Caption,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = SquartorSpacing.Md),
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            AnimatedVisibility(
                visible = !activeBanner.isNullOrBlank(),
                enter = squartorDirectoryExpandEnter(),
                exit = squartorDirectoryExpandExit(),
                label = "comicSourceDetailStatusAnim",
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsTonalGroupCard(
                        palette = palette,
                        contentPadding = PaddingValues(horizontal = SquartorSpacing.Md, vertical = 11.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Xs),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (busyMessage != null) {
                                LiquidGlassActivityIndicator(
                                    color = accent,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = activeBanner.orEmpty(),
                                color = if (activeBannerIsError) dangerCol else settingsSecondaryTextColor(palette),
                                style = SquartorTypography.Caption.copy(fontWeight = FontWeight.Medium),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(SquartorSpacing.SectionGap))
                }
            }

            if (source.settingsSchema.isNotEmpty()) {
            SettingsTonalSection(
                header = "源设置",
                palette = palette,
            ) {
                source.settingsSchema.forEachIndexed { idx, item ->
                    if (idx > 0) SettingsRowDivider(palette)
                    when (item.type) {
                        "switch" -> {
                            val cur = (savedValues[item.key] as? Boolean)
                                ?: savedValues[item.key]?.toString()?.equals("true", ignoreCase = true)
                                ?: item.defaultValue.equals("true", ignoreCase = true)
                            SettingsToggleRow(
                                title = item.title,
                                checked = cur,
                                palette = palette,
                                onCheckedChange = { next ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    savedValues[item.key] = next
                                    repo.saveSourceSetting(source.key, item.key, next)
                                },
                            )
                        }

                        "select" -> {
                            val cur = savedValues[item.key]?.toString() ?: item.defaultValue
                            val probeTargets = remember(item.options) {
                                item.options.mapNotNull { opt ->
                                    val probeUrl = VeneraHttpClient.extractProbeUrl(opt.value)
                                        ?: VeneraHttpClient.extractProbeUrl(opt.text)
                                    probeUrl?.let { opt.value to it }
                                }
                            }
                            val isProbingThis = optionProbingKeys[item.key] == true
                            val pickerOptions = item.options.map { opt ->
                                val probeKey = "${item.key}::${opt.value}"
                                val label = if (optionProbeRttMs.containsKey(probeKey)) {
                                    val ms = optionProbeRttMs[probeKey]
                                    if (ms != null) "${opt.text} (${ms}ms)" else "${opt.text} (超时)"
                                } else {
                                    opt.text
                                }
                                opt.value to label
                            }
                            val selectedLabel = pickerOptions.firstOrNull { it.first == cur }?.second ?: cur
                            SettingsPickerRow(
                                title = item.title,
                                options = pickerOptions,
                                selected = cur,
                                valueOverride = selectedLabel,
                                palette = palette,
                                onSelect = { next ->
                                    savedValues[item.key] = next
                                    repo.saveSourceSetting(source.key, item.key, next)
                                },
                            )
                            if (probeTargets.size >= 2) {
                                SettingsRowDivider(palette)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = SquartorDimensions.RowCompact)
                                        .settingsSolidRowPressFeedback(
                                            enabled = !isProbingThis,
                                            palette = palette,
                                            scaleOnPress = false,
                                            tintOnPress = true,
                                            onClick = {
                                                optionProbingKeys[item.key] = true
                                                localStatusIsError = false
                                                localStatus = "正在测试「${item.title}」节点延迟…"
                                                scope.launch {
                                                    try {
                                                        val results = coroutineScope {
                                                            probeTargets.map { (optVal, probeUrl) ->
                                                                async {
                                                                    optVal to repo.probeEndpointLatencyMs(probeUrl)
                                                                }
                                                            }.awaitAll()
                                                        }
                                                        results.forEach { (optVal, ms) ->
                                                            optionProbeRttMs["${item.key}::$optVal"] = ms
                                                        }
                                                        val best = results
                                                            .filter { it.second != null }
                                                            .minByOrNull { it.second!! }
                                                        if (best != null) {
                                                            if (best.first != cur) {
                                                                savedValues[item.key] = best.first
                                                                repo.saveSourceSetting(source.key, item.key, best.first)
                                                            }
                                                            val bestName = item.options.firstOrNull { it.value == best.first }?.text ?: best.first
                                                            localStatusIsError = false
                                                            localStatus = "已选最快线路：$bestName (${best.second}ms)"
                                                        } else {
                                                            localStatusIsError = true
                                                            localStatus = "全部节点测速超时"
                                                        }
                                                    } finally {
                                                        optionProbingKeys[item.key] = false
                                                    }
                                                }
                                            },
                                        )
                                        .padding(horizontal = SquartorSpacing.Md, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = if (isProbingThis) "正在测速选优…" else "一键测速选优",
                                        color = if (isProbingThis) palette.muted else accent,
                                        style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Medium),
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isProbingThis) {
                                        LiquidGlassActivityIndicator(
                                            color = accent,
                                            modifier = Modifier.size(SquartorIconSizes.Inline),
                                        )
                                    } else {
                                        Text(
                                            text = "${probeTargets.size} 个节点",
                                            color = settingsSecondaryTextColor(palette),
                                            style = SquartorTypography.Caption.tabularNumbers(),
                                        )
                                    }
                                }
                            }
                        }

                        "callback" -> {
                            SettingsActionRow(
                                title = item.title,
                                value = item.buttonText.ifBlank { "执行" },
                                accentTitle = true,
                                showChevron = false,
                                palette = palette,
                                onClick = {
                                    scope.launch {
                                        localStatusIsError = false
                                        localStatus = "正在执行「${item.title}」…"
                                        runCatching { repo.runSettingCallback(source.key, item.key) }
                                            .onSuccess {
                                                localStatusIsError = false
                                                localStatus = "已执行「${item.title}」"
                                            }
                                            .onFailure { err ->
                                                localStatusIsError = true
                                                localStatus = "执行失败：${err.message ?: "未知错误"}"
                                            }
                                    }
                                },
                            )
                        }

                        else -> {
                            val cur = savedValues[item.key]?.toString() ?: item.defaultValue
                            SourceDetailTextInputRow(
                                label = item.title,
                                value = cur,
                                placeholder = item.defaultValue.ifBlank { "请输入${item.title}" },
                                palette = palette,
                                accent = accent,
                                onValueChange = { next ->
                                    savedValues[item.key] = next
                                    repo.saveSourceSetting(source.key, item.key, next)
                                },
                            )
                        }
                    }
                }
            }
        }

            if (source.settingsSchema.isNotEmpty()) {
                Spacer(modifier = Modifier.height(SquartorSpacing.SectionGap))
            }

            SettingsTonalSection(
                header = "账号与维护",
                palette = palette,
            ) {
            SettingsToggleRow(
                title = "启用此书源",
                checked = source.enabled,
                palette = palette,
                onCheckedChange = { enabled ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    repo.setSourceEnabled(source.key, enabled)
                },
            )
            if (source.hasAccount) {
                SettingsRowDivider(palette)
                SettingsActionRow(
                    title = "账号与登录",
                    value = if (source.isLoggedIn) {
                        source.loggedInUsername.ifBlank { "已登录" }
                    } else {
                        "未登录"
                    },
                    palette = palette,
                    onClick = { onOpenAuth(source) },
                    leadingContent = if (source.isLoggedIn) {
                        {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(emeraldCol),
                            )
                        }
                    } else {
                        null
                    },
                )
                if (source.isLoggedIn) {
                    SettingsRowDivider(palette)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
                            .settingsSolidRowPressFeedback(
                                enabled = busyMessage == null && !reLoginBusy,
                                palette = palette,
                                scaleOnPress = false,
                                tintOnPress = true,
                                onClick = { onReLoginSource(source) },
                            )
                            .padding(horizontal = SquartorSpacing.Md, vertical = 11.dp),
                    ) {
                        Text(
                            text = if (reLoginBusy) "正在重新登录…" else "重新登录",
                            color = accent,
                            style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                            modifier = Modifier.weight(1f),
                        )
                        if (reLoginBusy) {
                            LiquidGlassActivityIndicator(
                                color = accent,
                                modifier = Modifier.size(SquartorIconSizes.Inline),
                            )
                        }
                    }
                    SettingsRowDivider(palette)
                    SettingsActionRow(
                        title = "清除登录态",
                        destructive = true,
                        showChevron = false,
                        enabled = busyMessage == null && !reLoginBusy,
                        palette = palette,
                        onClick = { onLogoutSource(source) },
                    )
                }
            }
            if (uniqueDomains.isNotEmpty()) {
                SettingsRowDivider(palette)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
                        .settingsSolidRowPressFeedback(
                            enabled = !domainProbing,
                            palette = palette,
                            scaleOnPress = false,
                            tintOnPress = true,
                            onClick = {
                                domainProbing = true
                                scope.launch {
                                    try {
                                        val res = coroutineScope {
                                            uniqueDomains.map { dom ->
                                                async { dom to repo.probeEndpointLatencyMs(dom) }
                                            }.awaitAll()
                                        }
                                        res.forEach { (dom, ms) -> domainProbeRttMs[dom] = ms }
                                    } finally {
                                        domainProbing = false
                                    }
                                }
                            },
                        )
                        .padding(horizontal = SquartorSpacing.Md, vertical = 11.dp),
                ) {
                    Text(
                        text = "源域名连通性",
                        color = palette.text,
                        style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                        modifier = Modifier.weight(1f),
                    )
                    if (domainProbing) {
                        LiquidGlassActivityIndicator(
                            color = accent,
                            modifier = Modifier.size(SquartorIconSizes.Inline),
                        )
                    } else {
                        Text(
                            text = "检测延迟",
                            color = accent,
                            style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Medium),
                        )
                    }
                }
                if (domainProbeRttMs.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = SquartorSpacing.Md, end = SquartorSpacing.Md, bottom = 12.dp),
                    ) {
                        uniqueDomains.forEach { dom ->
                            if (domainProbeRttMs.containsKey(dom)) {
                                val ms = domainProbeRttMs[dom]
                                val badgeColor = when {
                                    ms == null -> dangerCol
                                    ms < 300L -> emeraldCol
                                    ms < 900L -> if (palette.isLight) Color(0xFFD9822B) else Color(0xFFFFB340)
                                    else -> dangerCol
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(chipBg)
                                        .padding(horizontal = SquartorSpacing.Xs, vertical = SquartorSpacing.Xxs),
                                ) {
                                    Text(
                                        text = if (ms != null) "$dom · ${ms}ms" else "$dom · 超时",
                                        color = badgeColor,
                                        style = SquartorTypography.MicroBadge.tabularNumbers(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (source.updateUrl.isNotBlank()) {
                SettingsRowDivider(palette)
                SettingsActionRow(
                    title = "检查书源更新",
                    value = "v${source.version}",
                    showChevron = false,
                    enabled = busyMessage == null,
                    palette = palette,
                    onClick = { onUpdateSource(source) },
                )
            }
        }
        }

        SettingsTonalSection(palette = palette) {
            SettingsActionRow(
                title = "移除此书源",
                destructive = true,
                showChevron = false,
                palette = palette,
                onClick = { confirmRemove = true },
            )
        }
    }
}

/**
 * Native iOS grouped-list single-source configuration page for a Light Novel (Legado JSON) source.
 */
@Composable
internal fun NovelSourceDetailChildPageContent(
    source: LegadoBookSource,
    repo: LegadoSourceRepository,
    loginStateVersion: Int,
    palette: AppPalette,
    busyMessage: String?,
    reLoginBusy: Boolean,
    statusMessage: String?,
    statusIsError: Boolean,
    onOpenLogin: (LegadoBookSource) -> Unit,
    onReLoginSource: (LegadoBookSource) -> Unit,
    onClearLoginState: (LegadoBookSource) -> Unit,
    onEditUrl: (LegadoBookSource) -> Unit,
    onRemoveSource: (LegadoBookSource) -> Unit,
    onBack: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val accent = resolveAppleCrispAccentInk(palette, !palette.isLight)
    val emeraldCol = SquartorSurfaces.success(palette.isLight)
    val dangerCol = SquartorSurfaces.danger(palette.isLight)
    var confirmRemove by remember(source.bookSourceUrl) { mutableStateOf(false) }
    val activeBanner = busyMessage ?: statusMessage?.takeIf { statusIsError && it.isNotBlank() }
    val activeBannerIsError = busyMessage == null && statusIsError

    val isLoggedIn = remember(source.bookSourceUrl, loginStateVersion) {
        repo.hasSavedLoginState(source.bookSourceUrl)
    }

    SubPageScaffold(
        title = source.bookSourceName,
        palette = palette,
        onBack = onBack,
        sectionSpacing = SquartorSpacing.SectionGap,
        overlays = {
            SettingsConfirmActionSheet(
                visible = confirmRemove,
                title = "移除「${source.bookSourceName}」？",
                message = "移除后将清除该轻小说书源规则，已加入书架的书籍记录不会丢失。",
                confirmText = "移除",
                destructive = true,
                palette = palette,
                onDismiss = { confirmRemove = false },
                onConfirm = {
                    confirmRemove = false
                    onRemoveSource(source)
                    onBack()
                },
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AnimatedVisibility(
                visible = !activeBanner.isNullOrBlank(),
                enter = squartorDirectoryExpandEnter(),
                exit = squartorDirectoryExpandExit(),
                label = "novelSourceDetailStatusAnim",
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsTonalGroupCard(
                        palette = palette,
                        contentPadding = PaddingValues(horizontal = SquartorSpacing.Md, vertical = 11.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                        ) {
                            if (busyMessage != null) {
                                LiquidGlassActivityIndicator(
                                    color = accent,
                                    modifier = Modifier.size(SquartorIconSizes.Inline),
                                )
                            }
                            Text(
                                text = activeBanner.orEmpty(),
                                color = if (activeBannerIsError) dangerCol else settingsSecondaryTextColor(palette),
                                style = SquartorTypography.Caption.copy(fontWeight = FontWeight.Medium),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(SquartorSpacing.SectionGap))
                }
            }

            SettingsTonalSection(
                header = "书源与账号",
                palette = palette,
            ) {
            SettingsToggleRow(
                title = "启用此书源",
                checked = source.enabled,
                palette = palette,
                onCheckedChange = { checked ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    repo.toggleSourceEnabled(source.bookSourceUrl, checked)
                },
            )
            SettingsRowDivider(palette)
            SettingsActionRow(
                title = "账号与登录",
                value = if (isLoggedIn) "已登录" else "未登录",
                palette = palette,
                onClick = { onOpenLogin(source) },
                leadingContent = if (isLoggedIn) {
                    {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(emeraldCol),
                        )
                    }
                } else {
                    null
                },
            )
            if (isLoggedIn) {
                SettingsRowDivider(palette)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
                        .settingsSolidRowPressFeedback(
                            enabled = busyMessage == null && !reLoginBusy,
                            palette = palette,
                            scaleOnPress = false,
                            tintOnPress = true,
                            onClick = { onReLoginSource(source) },
                        )
                        .padding(horizontal = SquartorSpacing.Md, vertical = 11.dp),
                ) {
                    Text(
                        text = if (reLoginBusy) "正在重新登录…" else "重新登录",
                        color = accent,
                        style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                        modifier = Modifier.weight(1f),
                    )
                    if (reLoginBusy) {
                        LiquidGlassActivityIndicator(
                            color = accent,
                            modifier = Modifier.size(SquartorIconSizes.Inline),
                        )
                    }
                }
                SettingsRowDivider(palette)
                SettingsActionRow(
                    title = "清除登录态",
                    destructive = true,
                    showChevron = false,
                    enabled = busyMessage == null && !reLoginBusy,
                    palette = palette,
                    onClick = { onClearLoginState(source) },
                )
            }
            SettingsRowDivider(palette)
            SettingsActionRow(
                title = "源地址",
                subtitle = source.bookSourceUrl,
                value = "编辑",
                palette = palette,
                onClick = { onEditUrl(source) },
            )
        }
        }

        SettingsTonalSection(palette = palette) {
            SettingsActionRow(
                title = "移除此书源",
                destructive = true,
                showChevron = false,
                palette = palette,
                onClick = { confirmRemove = true },
            )
        }
    }
}

@Composable
private fun SourceDetailTextInputRow(
    label: String,
    value: String,
    placeholder: String,
    palette: AppPalette,
    accent: Color,
    onValueChange: (String) -> Unit,
) {
    val clearBg = if (palette.isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f)
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SquartorSpacing.Md, vertical = 10.dp),
    ) {
        Text(
            text = label,
            color = palette.text,
            style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = SquartorTypography.Subhead.copy(
                    color = settingsSecondaryTextColor(palette),
                    fontWeight = FontWeight.Normal,
                ),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.weight(1f),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                color = palette.muted.copy(alpha = 0.62f),
                                style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Normal),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            if (value.isNotEmpty()) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(clearBg)
                        .clickable { onValueChange("") },
                ) {
                    Icon(
                        imageVector = SquartorIcons.Close,
                        contentDescription = "清空$label",
                        tint = palette.muted,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}
