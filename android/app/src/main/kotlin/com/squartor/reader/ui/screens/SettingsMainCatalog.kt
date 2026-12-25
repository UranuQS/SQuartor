package com.squartor.reader.ui.screens

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.squartor.reader.LocalSharedTopChromeHost
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
import com.squartor.reader.ui.glass.DarkBottomCoolBlackFooterBand
import com.squartor.reader.ui.glass.DarkTopCoolBlackHeaderBand
import com.squartor.reader.ui.glass.computeMainDockBottomDp
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorTypography.tabularNumbers

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainSettingsCatalog(
    style: ReadingStyle,
    @Suppress("UNUSED_PARAMETER") cloudSync: CloudSyncSettings,
    @Suppress("UNUSED_PARAMETER") storageStats: StorageStats,
    @Suppress("UNUSED_PARAMETER") bookCount: Int = 0,
    @Suppress("UNUSED_PARAMETER") ttsSettings: TtsSettings = TtsSettings(),
    palette: AppPalette,
    @Suppress("UNUSED_PARAMETER") isSyncing: Boolean,
    scrollState: ScrollState,
    showFloatingChrome: Boolean,
    @Suppress("UNUSED_PARAMETER") isVisible: Boolean,
    @Suppress("UNUSED_PARAMETER") isVisibleState: State<Boolean>? = null,
    onOpenSubPage: (SettingsSubPage) -> Unit,
) {
    val subtleChevronTint = settingsChevronTint(palette)
    val secondaryInk = settingsSecondaryTextColor(palette)
    val monoIconTint = settingsMonochromeIconTint(palette)

    val context = LocalContext.current
    val appVersionName = remember(context) {
        com.squartor.reader.resolveAppVersionName(context)
    }

    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val dockBottom = computeMainDockBottomDp(bottomInset)

    val topContentPad = topInset + SquartorDimensions.TopBarOffset + SquartorDimensions.TopBarHeight + SquartorSpacing.Md
    val bottomContentPad = dockBottom + SquartorDimensions.MainDockHeight + SquartorSpacing.Lg

    val canvasBg = iosSettingsCanvasBackground(palette)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg),
    ) {
        DarkTopCoolBlackHeaderBand(
            topInset = topInset,
            isLight = palette.isLight,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        DarkBottomCoolBlackFooterBand(
            bottomInset = bottomInset,
            isLight = palette.isLight,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .shelfTanhVerticalOverscroll(SquartorMotion.OverscrollMaxPull)
                    .verticalScroll(
                        state = scrollState,
                        flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                    )
                    .padding(
                        start = SquartorSpacing.ScreenHorizontal,
                        top = topContentPad,
                        end = SquartorSpacing.ScreenHorizontal,
                        bottom = bottomContentPad,
                    ),
                verticalArrangement = Arrangement.spacedBy(SquartorSpacing.SectionGap),
            ) {
                SettingsTonalSection(
                    header = "常规",
                    palette = palette,
                ) {
                    SettingsIosGroupedNavRow(
                        title = "外观与材质",
                        icon = SquartorIcons.FormatPaint,
                        iconTint = monoIconTint,
                        secondaryInk = secondaryInk,
                        chevronTint = subtleChevronTint,
                        palette = palette,
                        onClick = { onOpenSubPage(SettingsSubPage.Appearance) },
                    )
                    SettingsRowDivider(palette, startIndent = 52.dp, endIndent = SquartorSpacing.Md)
                    SettingsIosGroupedNavRow(
                        title = "阅读与排版",
                        icon = SquartorIcons.FormatAlignLeft,
                        iconTint = monoIconTint,
                        secondaryInk = secondaryInk,
                        chevronTint = subtleChevronTint,
                        palette = palette,
                        onClick = { onOpenSubPage(SettingsSubPage.Reading) },
                    )
                    SettingsRowDivider(palette, startIndent = 52.dp, endIndent = SquartorSpacing.Md)
                    SettingsIosGroupedNavRow(
                        title = "扩展与书源",
                        icon = SquartorIcons.Extension,
                        iconTint = monoIconTint,
                        secondaryInk = secondaryInk,
                        chevronTint = subtleChevronTint,
                        palette = palette,
                        onClick = { onOpenSubPage(SettingsSubPage.ComicSources) },
                    )
                    SettingsRowDivider(palette, startIndent = 52.dp, endIndent = SquartorSpacing.Md)
                    SettingsIosGroupedNavRow(
                        title = "内容屏蔽",
                        icon = SquartorIcons.VisibilityOff,
                        trailingValue = style.blockedTags.size.takeIf { it > 0 }?.let { "$it 项" },
                        iconTint = monoIconTint,
                        secondaryInk = secondaryInk,
                        chevronTint = subtleChevronTint,
                        palette = palette,
                        onClick = { onOpenSubPage(SettingsSubPage.ContentBlocking) },
                    )
                    if (com.squartor.reader.data.SQUARTOR_AUDIOBOOK_FEATURE_ENABLED) {
                        SettingsRowDivider(palette, startIndent = 52.dp, endIndent = SquartorSpacing.Md)
                        SettingsIosGroupedNavRow(
                            title = "听书与语音",
                            icon = SquartorIcons.Headphones,
                            iconTint = monoIconTint,
                            secondaryInk = secondaryInk,
                            chevronTint = subtleChevronTint,
                            palette = palette,
                            onClick = { onOpenSubPage(SettingsSubPage.Audiobook) },
                        )
                    }
                }

                SettingsTonalSection(
                    header = "数据与云端",
                    palette = palette,
                ) {
                    SettingsIosGroupedNavRow(
                        title = "存储空间",
                        icon = SquartorIcons.Storage,
                        iconTint = monoIconTint,
                        secondaryInk = secondaryInk,
                        chevronTint = subtleChevronTint,
                        palette = palette,
                        onClick = { onOpenSubPage(SettingsSubPage.Storage) },
                    )
                    SettingsRowDivider(palette, startIndent = 52.dp, endIndent = SquartorSpacing.Md)
                    SettingsIosGroupedNavRow(
                        title = "云同步",
                        icon = SquartorIcons.CloudSync,
                        iconTint = monoIconTint,
                        secondaryInk = secondaryInk,
                        chevronTint = subtleChevronTint,
                        palette = palette,
                        trailingValue = if (cloudSync.configured) cloudSync.activeProviderDisplayName else null,
                        onClick = { onOpenSubPage(SettingsSubPage.CloudSync) },
                    )
                }

                SettingsTonalSection(
                    header = "应用",
                    palette = palette,
                ) {
                    SettingsIosGroupedNavRow(
                        title = "关于 SQuartor",
                        icon = SquartorIcons.MenuBook,
                        iconTint = monoIconTint,
                        secondaryInk = secondaryInk,
                        chevronTint = subtleChevronTint,
                        palette = palette,
                        onClick = { onOpenSubPage(SettingsSubPage.About) },
                    )
                }
            }
        }

        // Standalone fallback top capsule when rendered outside MainAppShell (isolated Compose tests).
        if (showFloatingChrome && LocalSharedTopChromeHost.current == null) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(
                        start = SquartorSpacing.ScreenHorizontal,
                        top = topInset + SquartorDimensions.TopBarOffset,
                    )
                    .height(SquartorDimensions.TopBarHeight)
                    .clip(CircleShape)
                    .background(
                        if (palette.isLight) SquartorSurfaces.TonalCardLight.copy(alpha = 0.88f)
                        else SquartorSurfaces.InsetCardDark.copy(alpha = 0.88f),
                        CircleShape,
                    )
                    .padding(horizontal = SquartorSpacing.Md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(palette.primary),
                )
                Text(
                    text = "设置",
                    color = palette.text,
                    style = SquartorTypography.TopBarTitle,
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(14.dp)
                        .background(palette.text.copy(alpha = 0.22f)),
                )
                Text(
                    text = "v$appVersionName",
                    color = palette.text.copy(alpha = 0.76f),
                    style = SquartorTypography.Subhead.tabularNumbers(),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SettingsIosGroupedNavRow(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    secondaryInk: Color,
    chevronTint: Color,
    palette: AppPalette,
    trailingValue: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
            .settingsSolidRowPressFeedback(
                enabled = true,
                palette = palette,
                scaleOnPress = false,
                tintOnPress = true,
                onClick = onClick,
            )
            .padding(horizontal = SquartorSpacing.Md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
    ) {
        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(21.dp),
            )
        }
        Text(
            text = title,
            color = palette.text,
            style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!trailingValue.isNullOrBlank()) {
            Text(
                text = trailingValue,
                color = secondaryInk,
                style = SquartorTypography.Subhead.tabularNumbers().copy(fontWeight = FontWeight.Normal),
                maxLines = 1,
            )
        }
        Icon(
            imageVector = SquartorIcons.ChevronRight,
            contentDescription = null,
            tint = chevronTint,
            modifier = Modifier.size(SquartorIconSizes.Menu),
        )
    }
}
