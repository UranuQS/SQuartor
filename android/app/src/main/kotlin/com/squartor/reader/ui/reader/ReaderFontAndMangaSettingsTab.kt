package com.squartor.reader.ui.reader

import com.squartor.reader.ui.icons.SquartorIcons
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.data.ChineseScriptConversionMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.readerPalettes
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.glassPressable
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun ReaderSettingsBookOverrideBanner(
    hasBookOverride: Boolean,
    scopeBannerDismissed: Boolean,
    diffCount: Int,
    cleanTitle: String,
    accentTint: Color,
    glass: ReaderGlassColors,
    isInteractive: Boolean,
    onDismissBanner: () -> Unit,
    onResetBookOverride: (() -> Unit)?,
    onPromoteBookOverrideToGlobal: (() -> Unit)?,
) {
    val view = LocalView.current
    AnimatedVisibility(
        visible = hasBookOverride && !scopeBannerDismissed,
        enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
        exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
    ) {
        val stripBg = glass.solidCard
        val actionNeutralFill = if (glass.dark) {
            Color.White.copy(alpha = 0.09f)
        } else {
            Color.Black.copy(alpha = 0.055f)
        }
        val actionAccentFill = glass.solidSelectedFill
        val bannerCloseFill = glass.solidOrb
        val stripShape = RoundedCornerShape(16.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(stripShape)
                .background(stripBg)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val statusText = if (diffCount > 0) {
                "仅对《$cleanTitle》生效 · $diffCount 项与通用不同"
            } else {
                "仅对《$cleanTitle》生效 · 与通用一致"
            }
            var statusOverflow by remember(statusText) { mutableStateOf(false) }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = statusText,
                    color = if (diffCount > 0) glass.text else glass.muted,
                    fontSize = 11.sp,
                    fontWeight = if (diffCount > 0) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    onTextLayout = { statusOverflow = it.didOverflowWidth || it.hasVisualOverflow },
                    modifier = Modifier
                        .weight(1f)
                        .readerRightEdgeFadeMask(enabled = statusOverflow, fadeWidthDp = 18.dp),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(22.dp)
                        .glassPressable(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onDismissBanner()
                            },
                            shape = CircleShape,
                            tier = GlassPressTier.Orb,
                            enabled = isInteractive,
                            haptic = null,
                            isDarkSurface = glass.dark,
                            contentDescription = "收起提示",
                        )
                        .clip(CircleShape)
                        .background(bannerCloseFill),
                ) {
                    Icon(
                        imageVector = SquartorIcons.Close,
                        contentDescription = null,
                        tint = glass.muted,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .glassPressable(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onResetBookOverride?.invoke()
                            },
                            shape = RoundedCornerShape(10.dp),
                            tier = GlassPressTier.CapsuleItem,
                            enabled = isInteractive && onResetBookOverride != null,
                            haptic = null,
                            isDarkSurface = glass.dark,
                            contentDescription = "恢复为通用版式",
                        )
                        .clip(RoundedCornerShape(10.dp))
                        .background(actionNeutralFill),
                ) {
                    Text(
                        text = "恢复为通用版式",
                        color = glass.text.copy(alpha = 0.88f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .glassPressable(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onPromoteBookOverrideToGlobal?.invoke()
                            },
                            shape = RoundedCornerShape(10.dp),
                            tier = GlassPressTier.CapsuleItem,
                            enabled = isInteractive && onPromoteBookOverrideToGlobal != null,
                            haptic = null,
                            isDarkSurface = glass.dark,
                            contentDescription = "设为通用版式",
                        )
                        .clip(RoundedCornerShape(10.dp))
                        .background(actionAccentFill),
                ) {
                    Text(
                        text = "设为通用版式",
                        color = glass.solidSelectedInk,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReaderSettingsHomePage(
    isMangaMode: Boolean,
    isFixedPageMode: Boolean = false,
    globalStyle: ReadingStyle,
    effectiveStyle: ReadingStyle,
    displayStyle: ReadingStyle,
    importedFonts: List<ImportedFont>,
    palette: AppPalette,
    themeSwatchColor: Color,
    accentTint: Color,
    glass: ReaderGlassColors,
    isInteractive: Boolean,
    activeDraggingControl: ReaderLensControlId?,
    ghostOthersAlpha: Float,
    onImportFontClick: (() -> Unit)?,
    onNavigate: (ReaderSettingsRoute) -> Unit,
    updateOverridableStyle: ((ReadingStyle) -> ReadingStyle) -> Unit,
    updateTypographyDraft: ((ReaderTypographyDragDraft) -> ReaderTypographyDragDraft) -> Unit,
    setDraggingControl: (ReaderLensControlId, Boolean) -> Unit,
    updateGlobalOnlyStyle: ((ReadingStyle) -> ReadingStyle) -> Unit,
) {
    val view = LocalView.current
    val liveOpacityState = LocalLiveReaderOverlayOpacityState.current
    val liveOverride = liveOpacityState?.floatValue?.takeIf { !it.isNaN() }
    val opacityPct = "${((liveOverride ?: globalStyle.readerOverlayOpacity).coerceIn(0f, 1f) * 100f).roundToInt()}%"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 1.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isMangaMode) {
            // Manga Home: Anime4K Enhance + Loupe + Dual RTL/Spread + Flow Cards + Paper & Controls subpage
            val enhancePreset = MangaEnhancePreset.fromStorageKey(globalStyle.mangaEnhancePreset)
            val cardShape = RoundedCornerShape(18.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(glass.solidCard)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "画质增强",
                        color = glass.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                    Text(
                        text = "ArtCNN 2× 神经网络超分",
                        color = glass.muted,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                }
                ReaderLiquidSegmentedPill(
                    options = listOf(
                        MangaEnhancePreset.Off to "关",
                        MangaEnhancePreset.Performance to "性能",
                        MangaEnhancePreset.Quality to "质量",
                    ),
                    selected = enhancePreset,
                    onSelect = { preset ->
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        updateGlobalOnlyStyle { it.copy(mangaEnhancePreset = preset.storageKey) }
                    },
                    palette = palette,
                    glass = glass,
                    enabled = isInteractive,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            ReaderCompactSwitchPill(
                title = "液态玻璃放大镜",
                subtitle = "长按画面唤起 2.2× 圆形光学放大镜",
                checked = globalStyle.mangaLoupeEnabled,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                onCheckedChange = { checked ->
                    updateGlobalOnlyStyle { it.copy(mangaLoupeEnabled = checked) }
                },
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ReaderMiniToggleChip(
                    title = "日漫右翻",
                    checked = globalStyle.mangaRtlEnabled,
                    palette = palette,
                    glass = glass,
                    enabled = isInteractive,
                    onCheckedChange = { checked ->
                        updateGlobalOnlyStyle { it.copy(mangaRtlEnabled = checked) }
                    },
                    modifier = Modifier.weight(1f),
                )
                ReaderMiniToggleChip(
                    title = "横屏双页",
                    checked = globalStyle.mangaDoublePageLandscape,
                    palette = palette,
                    glass = glass,
                    enabled = isInteractive,
                    onCheckedChange = { checked ->
                        updateGlobalOnlyStyle { it.copy(mangaDoublePageLandscape = checked) }
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            ReaderPageTurnFlowStrip(
                selectedFlow = effectiveStyle.readingFlow,
                accentTint = accentTint,
                glass = glass,
                enabled = isInteractive,
                cardHeight = 72.dp,
                onSelectFlow = { mode ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    updateOverridableStyle { it.copy(readingFlow = mode) }
                },
            )

            val paperLabel = readerBackgroundLabel(effectiveStyle.readerBackground)
            val turnLabel = if (globalStyle.tapPageTurnEnabled) "点击翻页" else "手势翻页"
            ReaderSubpageNavRow(
                icon = SquartorIcons.Tune,
                title = "纸张与操控偏好",
                summary = "$paperLabel · $turnLabel · $opacityPct",
                accentTint = accentTint,
                glass = glass,
                enabled = isInteractive,
                onClick = { onNavigate(ReaderSettingsRoute.Prefs) },
            )
        } else if (isFixedPageMode) {
            // Fixed-Layout EPUB Home: Paper/Night sync + 4-mode Page Flow + Controls & Screen subpage
            // (hides non-applicable reflowable typography controls like font size/face/line-height).
            ReaderPaperAndAutoNightCard(
                effectiveStyle = effectiveStyle,
                palette = palette,
                themeSwatchColor = themeSwatchColor,
                accentTint = accentTint,
                glass = glass,
                isInteractive = isInteractive,
                updateOverridableStyle = updateOverridableStyle,
                modifier = Modifier.fillMaxWidth(),
            )

            ReaderPageTurnFlowStrip(
                selectedFlow = effectiveStyle.readingFlow,
                accentTint = accentTint,
                glass = glass,
                enabled = isInteractive,
                cardHeight = 72.dp,
                onSelectFlow = { mode ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    updateOverridableStyle { it.copy(readingFlow = mode) }
                },
            )

            val turnLabel = if (globalStyle.tapPageTurnEnabled) "点击翻页" else "手势翻页"
            ReaderSubpageNavRow(
                icon = SquartorIcons.Tune,
                title = "操控与环境",
                summary = "$turnLabel · $opacityPct",
                accentTint = accentTint,
                glass = glass,
                enabled = isInteractive,
                onClick = { onNavigate(ReaderSettingsRoute.Prefs) },
            )
        } else {
            // Novel Home: Unified Paper Picker + Auto-Night grouped card + FontSize slider + Font strip + Flow cards + 2 drill-down rows
            ReaderPaperAndAutoNightCard(
                effectiveStyle = effectiveStyle,
                palette = palette,
                themeSwatchColor = themeSwatchColor,
                accentTint = accentTint,
                glass = glass,
                isInteractive = isInteractive,
                updateOverridableStyle = updateOverridableStyle,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = ghostOthersAlpha },
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        if (ghostOthersAlpha > 0.005f) {
                            val r = 18.dp.toPx()
                            drawRoundRect(
                                color = glass.solidCard.copy(alpha = glass.solidCard.alpha * ghostOthersAlpha),
                                cornerRadius = CornerRadius(r, r),
                            )
                        }
                    }
                    .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 2.dp),
            ) {
                ReaderSheetSliderRow(
                    label = "字号",
                    valueLabel = "${displayStyle.fontSize.roundToInt()}",
                    value = displayStyle.fontSize,
                    min = 14f,
                    max = 32f,
                    step = 1f,
                    palette = palette,
                    glass = glass,
                    enabled = isInteractive,
                    isActivelyDragging = activeDraggingControl == ReaderLensControlId.FontSize,
                    ghostOthersAlpha = ghostOthersAlpha,
                    continuousWhileDragging = true,
                    onDragActiveChanged = { dragging -> setDraggingControl(ReaderLensControlId.FontSize, dragging) },
                    onDragValueChange = { raw ->
                        val clamped = raw.coerceIn(14f, 32f)
                        updateTypographyDraft { it.copy(fontSize = clamped) }
                    },
                    onValueChange = { next ->
                        val stepped = next.roundToInt().toFloat().coerceIn(14f, 32f)
                        updateOverridableStyle { it.copy(fontSize = stepped) }
                    },
                    modifier = Modifier.graphicsLayer {
                        alpha = if (activeDraggingControl == ReaderLensControlId.FontSize) 1f else ghostOthersAlpha
                    },
                )
            }

            ReaderFontHorizontalStrip(
                activeFontPath = effectiveStyle.fontPath,
                importedFonts = importedFonts,
                accentTint = accentTint,
                glass = glass,
                enabled = isInteractive,
                onSelectSystemDefault = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    updateOverridableStyle { it.copy(fontName = null, fontPath = null) }
                },
                onSelectFont = { font ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    updateOverridableStyle { it.copy(fontName = font.name, fontPath = font.path) }
                },
                onImportFontClick = onImportFontClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = ghostOthersAlpha },
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = ghostOthersAlpha },
            ) {
                ReaderPageTurnFlowStrip(
                    selectedFlow = effectiveStyle.readingFlow,
                    accentTint = accentTint,
                    glass = glass,
                    enabled = isInteractive,
                    cardHeight = 72.dp,
                    onSelectFlow = { mode ->
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        updateOverridableStyle { it.copy(readingFlow = mode) }
                    },
                )
            }

            val presetLabel = ReaderTypographyPreset.entries.firstOrNull { it.matches(effectiveStyle) }?.label ?: "自定义"
            val lineHeightSummary = String.format(Locale.US, "%.2f×", effectiveStyle.lineHeight)
            val directionLabel = if (effectiveStyle.verticalWriting) "竖排" else "横排"
            val activeScriptLabel = when (ChineseScriptConversionMode.fromStorageKey(globalStyle.chineseScriptMode)) {
                ChineseScriptConversionMode.Original -> "原文"
                ChineseScriptConversionMode.ToSimplified -> "简体"
                ChineseScriptConversionMode.ToTraditional -> "繁体"
            }

            val navGroupShape = RoundedCornerShape(18.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = ghostOthersAlpha }
                    .clip(navGroupShape)
                    .background(glass.solidCard),
            ) {
                ReaderSubpageNavRow(
                    icon = SquartorIcons.FormatAlignLeft,
                    title = "版式精调",
                    summary = "$presetLabel · $lineHeightSummary · $directionLabel",
                    accentTint = accentTint,
                    glass = glass,
                    enabled = isInteractive,
                    insideGroupedCard = true,
                    onClick = { onNavigate(ReaderSettingsRoute.Layout) },
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 48.dp, end = 14.dp)
                        .height(0.5.dp)
                        .background(glass.solidHairline),
                )
                ReaderSubpageNavRow(
                    icon = SquartorIcons.Tune,
                    title = "文本与交互",
                    summary = "$activeScriptLabel · ${effectiveStyle.japaneseTextDisplayMode.label} · $opacityPct",
                    accentTint = accentTint,
                    glass = glass,
                    enabled = isInteractive,
                    insideGroupedCard = true,
                    onClick = { onNavigate(ReaderSettingsRoute.Prefs) },
                )
            }
        }
    }
}

internal fun readerBackgroundLabel(bgId: ReaderBackgroundId): String = when (bgId) {
    ReaderBackgroundId.paper -> "米白"
    ReaderBackgroundId.green -> "纯白"
    ReaderBackgroundId.warm -> "暖棕"
    ReaderBackgroundId.black -> "纯黑"
    ReaderBackgroundId.theme -> "主题"
}

@Composable
internal fun ReaderPaperAndAutoNightCard(
    effectiveStyle: ReadingStyle,
    palette: AppPalette,
    themeSwatchColor: Color,
    accentTint: Color,
    glass: ReaderGlassColors,
    isInteractive: Boolean,
    updateOverridableStyle: ((ReadingStyle) -> ReadingStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    @Suppress("UNUSED_EXPRESSION")
    themeSwatchColor
    val latestEffectiveStyle by rememberUpdatedState(effectiveStyle)
    val paperOptions = remember {
        listOf(
            ReaderBackgroundId.paper to "米白",
            ReaderBackgroundId.green to "纯白",
            ReaderBackgroundId.warm to "暖棕",
            ReaderBackgroundId.black to "纯黑",
            ReaderBackgroundId.theme to "主题",
        )
    }
    val paperSwatches = remember(glass.solidSelectedFill) {
        mapOf(
            ReaderBackgroundId.paper to (readerPalettes[ReaderBackgroundId.paper]?.background ?: Color(0xFFF2E5CF)),
            ReaderBackgroundId.green to (readerPalettes[ReaderBackgroundId.green]?.background ?: Color.White),
            ReaderBackgroundId.warm to Color(0xFF3A281E),
            ReaderBackgroundId.black to Color(0xFF000000),
            ReaderBackgroundId.theme to glass.solidSelectedFill,
        )
    }
    val cardShape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(glass.solidCard),
    ) {
        ReaderInlinePickerRow(
            title = "阅读纸张",
            options = paperOptions,
            selected = effectiveStyle.readerBackground,
            palette = palette,
            accentTint = accentTint,
            glass = glass,
            enabled = isInteractive,
            insideGroupedCard = true,
            optionSwatches = paperSwatches,
            deferSelectUntilClosed = true,
            onSelect = { bgId ->
                val turnOffAutoNight = (glass.dark || !palette.isLight) &&
                    latestEffectiveStyle.autoNightPaper &&
                    (bgId == ReaderBackgroundId.paper || bgId == ReaderBackgroundId.green)
                updateOverridableStyle { cur ->
                    cur.copy(
                        readerBackground = bgId,
                        autoNightPaper = if (turnOffAutoNight) false else cur.autoNightPaper,
                    )
                }
            },
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .height(0.5.dp)
                .background(glass.solidHairline),
        )
        ReaderMiniToggleChip(
            title = "日夜纸张自动联动",
            checked = effectiveStyle.autoNightPaper,
            palette = palette,
            glass = glass,
            enabled = isInteractive,
            insideGroupedCard = true,
            onCheckedChange = { checked ->
                updateOverridableStyle { it.copy(autoNightPaper = checked) }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun ReaderSubpageNavRow(
    icon: ImageVector,
    title: String,
    summary: String,
    accentTint: Color,
    glass: ReaderGlassColors,
    enabled: Boolean,
    onClick: () -> Unit,
    insideGroupedCard: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(18.dp)
    var summaryOverflow by remember(summary) { mutableStateOf(false) }
    val iconTint = glass.text.copy(alpha = 0.86f)
    @Suppress("UNUSED_EXPRESSION")
    accentTint

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .then(
                if (insideGroupedCard) {
                    Modifier.glassPressable(
                        onClick = onClick,
                        shape = RoundedCornerShape(0.dp),
                        tier = GlassPressTier.Row,
                        enabled = enabled,
                        haptic = null,
                        isDarkSurface = glass.dark,
                        scaleOnPress = false,
                        contentDescription = title,
                    )
                } else {
                    Modifier
                        .glassPressable(
                            onClick = onClick,
                            shape = cardShape,
                            tier = GlassPressTier.Row,
                            enabled = enabled,
                            haptic = null,
                            isDarkSurface = glass.dark,
                            contentDescription = title,
                        )
                        .clip(cardShape)
                        .background(glass.solidCard)
                },
            )
            .padding(start = 14.dp, end = 10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(22.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = title,
            color = glass.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = summary,
                color = glass.muted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                onTextLayout = { summaryOverflow = it.didOverflowWidth || it.hasVisualOverflow },
                modifier = Modifier.readerRightEdgeFadeMask(enabled = summaryOverflow, fadeWidthDp = 14.dp),
            )
        }
        Icon(
            imageVector = SquartorIcons.ChevronRight,
            contentDescription = null,
            tint = glass.muted.copy(alpha = 0.78f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ReaderFontHorizontalStrip(
    activeFontPath: String?,
    importedFonts: List<ImportedFont>,
    accentTint: Color,
    glass: ReaderGlassColors,
    enabled: Boolean,
    onSelectSystemDefault: () -> Unit,
    onSelectFont: (ImportedFont) -> Unit,
    onImportFontClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val pillBg = glass.solidCard
    val selectedBg = glass.solidSelectedFill
    val selectedInk = glass.solidSelectedInk
    val importBg = glass.solidCard
    val importInk = glass.text.copy(alpha = 0.88f)
    val chipShape = CircleShape
    val listState = rememberLazyListState()
    val knownFontPaths = remember { importedFonts.mapTo(mutableSetOf()) { it.path } }
    var previousFontCount by remember { mutableIntStateOf(importedFonts.size) }
    LaunchedEffect(importedFonts) {
        val activePaths = importedFonts.mapTo(HashSet(importedFonts.size)) { it.path }
        knownFontPaths.retainAll(activePaths)
        if (importedFonts.size > previousFontCount) {
            listState.animateScrollToItem(importedFonts.size)
        }
        previousFontCount = importedFonts.size
    }
    val placementSpec = remember {
        spring<IntOffset>(
            dampingRatio = 0.86f,
            stiffness = 420f,
            visibilityThreshold = IntOffset.VisibilityThreshold,
        )
    }
    val fadeInSpec = remember {
        tween<Float>(com.squartor.reader.ui.theme.SquartorMotion.CurtainFadeInMs, easing = FastOutSlowInEasing)
    }
    val fadeOutSpec = remember {
        tween<Float>(com.squartor.reader.ui.theme.SquartorMotion.CurtainFadeOutMs, easing = FastOutSlowInEasing)
    }
    @Suppress("UNUSED_EXPRESSION")
    accentTint

    LazyRow(
        state = listState,
        modifier = modifier.height(38.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 1.dp),
    ) {
        item(key = "font_system_default") {
            val selected = activeFontPath.isNullOrBlank()
            val animatedBg by animateColorAsState(
                targetValue = if (selected) selectedBg else pillBg,
                animationSpec = tween(com.squartor.reader.ui.theme.SquartorMotion.CurtainFadeInMs, easing = FastOutSlowInEasing),
                label = "readerStripDefaultBg",
            )
            val animatedInk by animateColorAsState(
                targetValue = if (selected) selectedInk else glass.text.copy(alpha = 0.86f),
                animationSpec = tween(com.squartor.reader.ui.theme.SquartorMotion.CurtainFadeInMs, easing = FastOutSlowInEasing),
                label = "readerStripDefaultInk",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .animateItem(placementSpec = placementSpec)
                    .height(34.dp)
                    .glassPressable(
                        onClick = onSelectSystemDefault,
                        shape = chipShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = enabled,
                        haptic = null,
                        isDarkSurface = glass.dark,
                        contentDescription = "系统默认字体",
                    )
                    .clip(chipShape)
                    .background(animatedBg)
                    .padding(horizontal = 14.dp),
            ) {
                com.squartor.reader.ui.theme.WithSystemDefaultFont {
                    Text(
                        text = "系统默认",
                        color = animatedInk,
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }

        items(importedFonts, key = { it.path }) { font ->
            val selected = activeFontPath == font.path
            val previewFamily = remember(font.path) {
                com.squartor.reader.ui.theme.buildCustomUiFontFamilyOrNull(font.path)
                    ?: FontFamily.Default
            }
            val isFreshlyAdded = remember(font.path) { font.path !in knownFontPaths }
            val appearProgress = remember(font.path) { Animatable(if (isFreshlyAdded) 0f else 1f) }
            LaunchedEffect(font.path) {
                knownFontPaths.add(font.path)
                if (appearProgress.value < 1f) {
                    appearProgress.animateTo(1f, animationSpec = com.squartor.reader.ui.theme.SquartorMotion.ListReorder)
                }
            }
            val animatedBg by animateColorAsState(
                targetValue = if (selected) selectedBg else pillBg,
                animationSpec = tween(com.squartor.reader.ui.theme.SquartorMotion.CurtainFadeInMs, easing = FastOutSlowInEasing),
                label = "readerStripFontBg",
            )
            val animatedInk by animateColorAsState(
                targetValue = if (selected) selectedInk else glass.text.copy(alpha = 0.88f),
                animationSpec = tween(com.squartor.reader.ui.theme.SquartorMotion.CurtainFadeInMs, easing = FastOutSlowInEasing),
                label = "readerStripFontInk",
            )
            val clampedAppear = appearProgress.value.coerceIn(0f, 1f)
            val appearScale = 0.84f + 0.16f * clampedAppear
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .animateItem(
                        fadeInSpec = fadeInSpec,
                        placementSpec = placementSpec,
                        fadeOutSpec = fadeOutSpec,
                    )
                    .height(34.dp)
                    .graphicsLayer {
                        scaleX = appearScale
                        scaleY = appearScale
                        alpha = clampedAppear
                    }
                    .glassPressable(
                        onClick = { onSelectFont(font) },
                        shape = chipShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = enabled,
                        haptic = null,
                        isDarkSurface = glass.dark,
                        contentDescription = font.name,
                    )
                    .clip(chipShape)
                    .background(animatedBg)
                    .padding(horizontal = 14.dp),
            ) {
                Text(
                    text = font.name,
                    color = animatedInk,
                    fontFamily = previewFamily,
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (onImportFontClick != null) {
            item(key = "font_import_action") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .animateItem(placementSpec = placementSpec)
                        .height(34.dp)
                        .glassPressable(
                            onClick = onImportFontClick,
                            shape = chipShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = enabled,
                            haptic = HapticFeedbackType.TextHandleMove,
                            isDarkSurface = glass.dark,
                            contentDescription = "导入字体",
                        )
                        .clip(chipShape)
                        .background(importBg)
                        .padding(horizontal = 12.dp),
                ) {
                    Icon(
                        imageVector = SquartorIcons.Add,
                        contentDescription = null,
                        tint = importInk,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "导入",
                        color = importInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
