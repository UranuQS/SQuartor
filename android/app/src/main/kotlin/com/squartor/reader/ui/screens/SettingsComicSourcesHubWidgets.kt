package com.squartor.reader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.glassPressable

internal enum class ComicSourcesChildPage {
    Installed,
    Repositories,
}

internal enum class SettingsSourceKindTab {
    Comic,
    LightNovel,
}

internal enum class ComicSourcesOriginCard {
    SourceManagement,
}

internal fun ComicSourcesChildPage.originCard(): ComicSourcesOriginCard =
    ComicSourcesOriginCard.SourceManagement

@Composable
internal fun OnlineExtensionsToggleSection(
    style: ReadingStyle,
    onUpdateStyle: (ReadingStyle) -> Unit,
    palette: AppPalette,
) {
    IosSettingsSection(
        header = "在线扩展",
        footer = "开启后在「在读」解锁在线入口；全关时零后台运行",
        palette = palette,
        showFingerHighlight = false,
    ) {
        CompactExtensionToggleRow(
            title = "在线漫画扩展",
            subtitle = "漫画探索、搜索、书源订阅与追更",
            checked = style.onlineComicExtensionEnabled,
            palette = palette,
            onCheckedChange = { enabled ->
                onUpdateStyle(style.copy(onlineComicExtensionEnabled = enabled))
            },
        )
        SettingsRowDivider(palette)
        CompactExtensionToggleRow(
            title = "在线轻小说扩展",
            subtitle = "兼容 Legado JSON、分卷目录与插图流式阅读",
            checked = style.onlineNovelExtensionEnabled,
            palette = palette,
            onCheckedChange = { enabled ->
                onUpdateStyle(style.copy(onlineNovelExtensionEnabled = enabled))
            },
        )
    }
}

@Composable
internal fun CompactExtensionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    palette: AppPalette,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val accentPalette = rememberSettingsAccentPalette(palette)
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = 16.dp, vertical = 7.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier
                .weight(1f)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                },
        ) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = palette.muted,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Ios27GlassToggle(
            checked = checked,
            onCheckedChange = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(it)
            },
            palette = accentPalette,
        )
    }
}

@Composable
internal fun ExtensionsDisabledSubPage(
    style: ReadingStyle,
    onUpdateStyle: (ReadingStyle) -> Unit,
    palette: AppPalette,
    onBack: () -> Unit,
) {
    SubPageScaffold(
        title = "扩展与书源",
        palette = palette,
        onBack = onBack,
        sectionSpacing = 10.dp,
        headerGap = 8.dp,
        bottomPadding = 12.dp,
    ) {
        OnlineExtensionsToggleSection(
            style = style,
            onUpdateStyle = onUpdateStyle,
            palette = palette,
        )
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
    }
}

@Composable
internal fun SettingsSourceTypeSegmentedPill(
    selectedTab: SettingsSourceKindTab,
    comicLabel: String,
    novelLabel: String,
    onSelectTab: (SettingsSourceKindTab) -> Unit,
    palette: AppPalette,
    accent: Color,
) {
    val haptics = LocalHapticFeedback.current
    val isDark = !palette.isLight
    val trackBg = if (isDark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.055f)
    val thumbBg = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.92f)
    val thumbBorder = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.06f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(CircleShape)
            .background(trackBg)
            .padding(3.dp),
    ) {
        val halfWidth = maxWidth / 2
        val thumbOffset by animateDpAsState(
            targetValue = if (selectedTab == SettingsSourceKindTab.Comic) 0.dp else halfWidth,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f),
            label = "settingsSourceKindSegThumb",
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(halfWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(thumbBg)
                .border(0.6.dp, thumbBorder, CircleShape),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            val comicSelected = selectedTab == SettingsSourceKindTab.Comic
            val comicColor by animateColorAsState(
                targetValue = if (comicSelected) (if (isDark) palette.text else accent) else palette.muted,
                animationSpec = tween(180),
                label = "settingsSourceKindComicText",
            )
            val novelColor by animateColorAsState(
                targetValue = if (!comicSelected) (if (isDark) palette.text else accent) else palette.muted,
                animationSpec = tween(180),
                label = "settingsSourceKindNovelText",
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
                        if (!comicSelected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(SettingsSourceKindTab.Comic)
                        }
                    },
            ) {
                Text(
                    text = comicLabel,
                    color = comicColor,
                    fontSize = 13.sp,
                    fontWeight = if (comicSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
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
                        if (comicSelected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(SettingsSourceKindTab.LightNovel)
                        }
                    },
            ) {
                Text(
                    text = novelLabel,
                    color = novelColor,
                    fontSize = 13.sp,
                    fontWeight = if (!comicSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun DisabledExtensionInlinePrompt(
    title: String,
    description: String,
    accent: Color,
    palette: AppPalette,
    onEnable: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val isDark = !palette.isLight
    IosSettingsSection(
        palette = palette,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        showFingerHighlight = false,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = description,
                color = palette.muted,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(34.dp)
                    .glassPressable(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEnable()
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (isDark) 0.22f else 0.14f))
                    .border(0.6.dp, accent.copy(alpha = 0.36f), CircleShape)
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = "立即开启",
                    color = accent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}


@Composable
internal fun ComicSourceHubStatCell(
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
internal fun ComicSourcesHubNavRow(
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
            .defaultMinSize(minHeight = 46.dp)
            .background(pressBackground)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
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
internal fun SourceMiniActionPill(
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

