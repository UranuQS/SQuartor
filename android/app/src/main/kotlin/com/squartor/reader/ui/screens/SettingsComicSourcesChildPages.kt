package com.squartor.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.squartor.reader.comic.VeneraRepoIndexEntry
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorTypography.tabularNumbers

private data class RepoRowMenuTarget(
    val url: String,
    val isComic: Boolean,
)

@Composable
internal fun RepositoriesChildPageContent(
    style: ReadingStyle,
    palette: AppPalette,
    comicRepo: VeneraSourceRepository?,
    novelRepo: LegadoSourceRepository?,
    sources: List<VeneraSourceRecord>,
    repoUrls: List<String>,
    fetchedRepoEntries: List<VeneraRepoIndexEntry>,
    novelRepoUrls: List<String>,
    subscriptionInput: String,
    onSubscriptionInputChange: (String) -> Unit,
    busyMessage: String?,
    statusMessage: String?,
    statusIsError: Boolean,
    uiMsg: String?,
    backdrop: GlassSceneBackdrop?,
    onSubmitUnifiedSubscription: (String) -> Unit,
    onResyncComicRepoUrl: (String) -> Unit,
    onResyncNovelRepoUrl: (String) -> Unit,
    onCollapseFetchedEntries: () -> Unit,
    onInstallFetchedEntry: (VeneraRepoIndexEntry) -> Unit,
    onBack: () -> Unit,
) {
    val isDark = !palette.isLight
    val accent = resolveAppleCrispAccentInk(palette, isDark)
    val dangerCol = SquartorSurfaces.danger(palette.isLight)

    var activeMenuTarget by remember { mutableStateOf<RepoRowMenuTarget?>(null) }
    var lastMenuTarget by remember { mutableStateOf<RepoRowMenuTarget?>(null) }
    if (activeMenuTarget != null) lastMenuTarget = activeMenuTarget
    var menuAnchor by remember { mutableStateOf(Rect.Zero) }
    var menuOrbVisibility by remember { mutableFloatStateOf(1f) }
    val resolvedMenuTarget = activeMenuTarget ?: lastMenuTarget

    val visibleComicRepos = if (style.onlineComicExtensionEnabled && comicRepo != null) repoUrls else emptyList()
    val visibleNovelRepos = if (style.onlineNovelExtensionEnabled && novelRepo != null) novelRepoUrls else emptyList()
    val popoverItems = remember(resolvedMenuTarget, comicRepo, novelRepo, dangerCol) {
        val target = resolvedMenuTarget ?: return@remember emptyList()
        listOf(
            VitroGlassPopoverItem(
                label = "重新同步",
                icon = SquartorIcons.Refresh,
                onClick = {
                    if (target.isComic) onResyncComicRepoUrl(target.url)
                    else onResyncNovelRepoUrl(target.url)
                },
            ),
            VitroGlassPopoverItem(
                label = "移除订阅",
                icon = SquartorIcons.DeleteOutline,
                tint = dangerCol,
                onClick = {
                    if (target.isComic) comicRepo?.removeRepoUrl(target.url)
                    else novelRepo?.removeRepoUrl(target.url)
                },
            ),
        )
    }

    SubPageScaffold(
        title = "书源仓库",
        palette = palette,
        onBack = onBack,
        sectionSpacing = 14.dp,
        overlays = {
            VitroGlassPopoverMenu(
                visible = activeMenuTarget != null,
                anchorBoundsInRoot = menuAnchor,
                items = popoverItems,
                palette = palette,
                onDismiss = { activeMenuTarget = null },
                backdrop = LocalSettingsModalBackdrop.current ?: backdrop,
                width = 164.dp,
                anchorCornerDp = 15.dp,
                anchorContent = { RepoRowMoreCircleContent(palette = palette) },
                tintOverride = Color.Unspecified,
                onOrbVisibilityChanged = { menuOrbVisibility = it },
            )
        },
    ) {
        val trimmedInput = subscriptionInput.trim()
        val isJsLink = trimmedInput.substringBefore('?').substringBefore('#').endsWith(".js", ignoreCase = true)

        SettingsTonalSection(
            header = "添加订阅",
            palette = palette,
        ) {
            SettingsCardInlineUrlInputRow(
                value = subscriptionInput,
                onValueChange = onSubscriptionInputChange,
                placeholder = "粘贴仓库 index.json、.js 或 Legado .json",
                submitLabel = if (isJsLink) "安装" else "添加",
                enabled = busyMessage == null,
                palette = palette,
                onSubmit = { onSubmitUnifiedSubscription(subscriptionInput) },
            )
        }

        val bannerMsg = busyMessage ?: statusMessage?.takeIf { it.isNotBlank() } ?: uiMsg?.takeIf { it.isNotBlank() }
        if (bannerMsg != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Xs),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SquartorSpacing.Md),
            ) {
                if (busyMessage != null) {
                    LiquidGlassActivityIndicator(
                        color = accent,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = bannerMsg,
                    color = if (statusIsError && busyMessage == null && statusMessage != null) dangerCol else settingsSecondaryTextColor(palette),
                    style = SquartorTypography.Caption.copy(fontWeight = FontWeight.Medium),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (visibleComicRepos.isEmpty() && visibleNovelRepos.isEmpty()) {
            SettingsTonalSection(
                header = "已订阅仓库",
                palette = palette,
            ) {
                Text(
                    text = "暂未订阅任何书源仓库，可在上方粘贴漫画 index.json / .js 或轻小说 Legado .json 链接。",
                    color = settingsSecondaryTextColor(palette),
                    style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Normal),
                    modifier = Modifier.padding(horizontal = SquartorSpacing.Md, vertical = 14.dp),
                )
            }
        } else {
            if (visibleComicRepos.isNotEmpty()) {
                SettingsTonalSection(
                    header = "漫画仓库",
                    palette = palette,
                ) {
                    visibleComicRepos.forEachIndexed { idx, savedUrl ->
                        if (idx > 0) SettingsRowDivider(palette)
                        SubscribedRepoRow(
                            savedUrl = savedUrl,
                            isMenuOwner = resolvedMenuTarget?.isComic == true && resolvedMenuTarget.url == savedUrl,
                            menuOrbVisibility = menuOrbVisibility,
                            enabled = busyMessage == null,
                            palette = palette,
                            onRowClick = { onResyncComicRepoUrl(savedUrl) },
                            onMoreClick = { anchor ->
                                menuAnchor = anchor
                                activeMenuTarget = RepoRowMenuTarget(url = savedUrl, isComic = true)
                            },
                        )
                    }
                }
            }

            if (style.onlineComicExtensionEnabled && comicRepo != null && fetchedRepoEntries.isNotEmpty()) {
                SettingsTonalSection(
                    header = "可安装漫画书源（${fetchedRepoEntries.size}）",
                    headerAction = {
                        SectionHeaderTextAction(
                            label = "收起",
                            active = true,
                            palette = palette,
                            onClick = onCollapseFetchedEntries,
                        )
                    },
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
                            horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
                                .settingsSolidRowPressFeedback(
                                    enabled = busyMessage == null,
                                    palette = palette,
                                    onClick = { onInstallFetchedEntry(entry) },
                                )
                                .padding(horizontal = SquartorSpacing.Md, vertical = 10.dp),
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
                                        style = SquartorTypography.Body.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "v${entry.version}",
                                        color = settingsSecondaryTextColor(palette),
                                        style = SquartorTypography.MicroBadge.tabularNumbers(),
                                        maxLines = 1,
                                    )
                                }
                                if (entry.description.isNotBlank()) {
                                    Text(
                                        text = entry.description,
                                        color = settingsSecondaryTextColor(palette),
                                        style = SquartorTypography.Caption,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Text(
                                text = btnLabel,
                                color = if (isLatest) settingsSecondaryTextColor(palette) else accent,
                                style = SquartorTypography.Subhead.copy(
                                    fontWeight = if (isLatest) FontWeight.Normal else FontWeight.SemiBold,
                                ),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            if (visibleNovelRepos.isNotEmpty()) {
                SettingsTonalSection(
                    header = "轻小说仓库",
                    palette = palette,
                ) {
                    visibleNovelRepos.forEachIndexed { idx, savedUrl ->
                        if (idx > 0) SettingsRowDivider(palette)
                        SubscribedRepoRow(
                            savedUrl = savedUrl,
                            isMenuOwner = resolvedMenuTarget?.isComic == false && resolvedMenuTarget.url == savedUrl,
                            menuOrbVisibility = menuOrbVisibility,
                            enabled = busyMessage == null,
                            palette = palette,
                            onRowClick = { onResyncNovelRepoUrl(savedUrl) },
                            onMoreClick = { anchor ->
                                menuAnchor = anchor
                                activeMenuTarget = RepoRowMenuTarget(url = savedUrl, isComic = false)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RepoRowMoreCircleContent(palette: AppPalette) {
    val isDark = !palette.isLight
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(palette.text.copy(alpha = if (isDark) 0.08f else 0.055f)),
    ) {
        Icon(
            imageVector = SquartorIcons.MoreHoriz,
            contentDescription = "仓库操作",
            tint = palette.muted,
            modifier = Modifier.size(SquartorIconSizes.Inline),
        )
    }
}

@Composable
private fun SubscribedRepoRow(
    savedUrl: String,
    isMenuOwner: Boolean,
    menuOrbVisibility: Float,
    enabled: Boolean,
    palette: AppPalette,
    onRowClick: () -> Unit,
    onMoreClick: (Rect) -> Unit,
) {
    val (repoTitle, repoHost) = remember(savedUrl) { formatSourceRepoDisplay(savedUrl) }
    var rowMoreAnchor by remember(savedUrl) { mutableStateOf(Rect.Zero) }
    val rowOrbVisibility = if (isMenuOwner) menuOrbVisibility else 1f
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
            .settingsSolidRowPressFeedback(
                enabled = enabled,
                palette = palette,
                onClick = onRowClick,
            )
            .padding(horizontal = SquartorSpacing.Md, vertical = 10.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = repoTitle,
                color = palette.text,
                style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = repoHost,
                color = settingsSecondaryTextColor(palette),
                style = SquartorTypography.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) rowMoreAnchor = coords.unclippedBoundsInRoot()
                }
                .graphicsLayer {
                    alpha = rowOrbVisibility.coerceIn(0f, 1f)
                }
                .clip(CircleShape)
                .settingsSolidRowPressFeedback(
                    enabled = enabled,
                    palette = palette,
                    tintOnPress = false,
                    onClick = { onMoreClick(rowMoreAnchor) },
                ),
        ) {
            RepoRowMoreCircleContent(palette = palette)
        }
    }
}
