package com.squartor.reader.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.data.ChineseScriptConversionMode
import com.squartor.reader.data.TraditionalSimplifiedConverter
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.JapaneseTextDisplayMode
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.readerPalettes
import com.squartor.reader.model.resolveThemeReaderPalette
import com.squartor.reader.ui.glass.Ios27LiquidSegmentedPill
import com.squartor.reader.ui.glass.resolveAppleSolidAccentFill
import com.squartor.reader.ui.glass.squartorDirectoryExpandEnter
import com.squartor.reader.ui.glass.squartorDirectoryExpandExit
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.reader.MangaEnhancePreset
import com.squartor.reader.ui.reader.ReaderTypographyPreset
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.ui.theme.SquartorRadius
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorTypography.tabularNumbers
import com.squartor.reader.ui.theme.WithSystemDefaultFont
import com.squartor.reader.ui.theme.buildCustomUiFontFamilyOrNull
import java.util.Locale
import kotlin.math.roundToInt

internal enum class ReadingSettingsScopeTab(val label: String) {
    General("通用"),
    Novel("小说"),
    Manga("漫画"),
}

private fun paperSwatchColor(
    bgId: ReaderBackgroundId,
    accentColor: Color,
): Color = when (bgId) {
    ReaderBackgroundId.paper -> readerPalettes[ReaderBackgroundId.paper]?.background ?: Color(0xFFF2E5CF)
    ReaderBackgroundId.green -> readerPalettes[ReaderBackgroundId.green]?.background ?: Color.White
    ReaderBackgroundId.warm -> Color(0xFF3A281E)
    ReaderBackgroundId.black -> Color(0xFF000000)
    ReaderBackgroundId.theme -> accentColor
}

private fun resolveEffectivePreviewPaper(
    backgroundId: ReaderBackgroundId,
    autoNightPaper: Boolean,
    palette: AppPalette,
): ReaderPalette {
    if (backgroundId == ReaderBackgroundId.theme) {
        return resolveThemeReaderPalette(palette)
    }
    val effectiveId = if (autoNightPaper && !palette.isLight) {
        when (backgroundId) {
            ReaderBackgroundId.paper -> ReaderBackgroundId.warm
            ReaderBackgroundId.green -> ReaderBackgroundId.black
            else -> backgroundId
        }
    } else {
        backgroundId
    }
    return readerPalettes[effectiveId] ?: readerPalettes[ReaderBackgroundId.green]!!
}

private fun fontWeightDisplayLabel(weight: Int): String {
    val snapped = ((weight / 100f).roundToInt() * 100).coerceIn(100, 900)
    return when (snapped) {
        100 -> "极细 (100)"
        200 -> "特细 (200)"
        300 -> "细体 (300)"
        400 -> "常规 (400)"
        500 -> "中等 (500)"
        600 -> "半粗 (600)"
        700 -> "粗体 (700)"
        800 -> "特粗 (800)"
        900 -> "浓黑 (900)"
        else -> "$snapped"
    }
}

/**
 * 「阅读与排版」二级设置页（`SubPageScaffold` + `[ 通用 | 小说 | 漫画 ]` 分段胶囊 + 零边界线瓷釉分组卡片）：
 * - 通用：翻页操控（点击/音量键及反转）、常亮/阅读统计、日夜纸张联动、浮层背景不透明度与全局配置总览；
 * - 小说：顶部实时占位排版预览卡 + 翻页/纸张 + 字体库/排版预设/7 项排版滑块 + 首行缩进/竖排/繁简/双语日文；
 * - 漫画：顶部实时占位漫画分镜预览卡 + ArtCNN 2× 超分三档（关/性能/质量）+ 放大镜 + 独立漫画翻页/纸张/日漫右翻/横屏双页。
 */
@Composable
internal fun ReadingAndTypographySubPage(
    style: ReadingStyle,
    fonts: List<ImportedFont>,
    palette: AppPalette,
    onUpdateStyle: (ReadingStyle) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSetTrackReadingStats: (Boolean) -> Unit,
    onImportFontClick: () -> Unit,
    onDeleteFont: (ImportedFont) -> Unit,
    onBack: () -> Unit,
) {
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val currentStyle by rememberUpdatedState(style)
    var selectedTab by rememberSaveable { mutableStateOf(ReadingSettingsScopeTab.General) }
    var pendingDeleteFont by remember { mutableStateOf<ImportedFont?>(null) }

    val flowOptions = remember {
        listOf(
            ReadingFlowMode.cover to ReadingFlowMode.cover.label,
            ReadingFlowMode.slide to ReadingFlowMode.slide.label,
            ReadingFlowMode.curl to ReadingFlowMode.curl.label,
            ReadingFlowMode.scroll to ReadingFlowMode.scroll.label,
        )
    }
    val novelPaperOptions = remember {
        listOf(
            ReaderBackgroundId.paper to "米白",
            ReaderBackgroundId.green to "纯白",
            ReaderBackgroundId.warm to "暖棕",
            ReaderBackgroundId.black to "纯黑",
            ReaderBackgroundId.theme to "主题",
        )
    }
    val mangaPaperOptions = remember {
        listOf(
            ReaderBackgroundId.black to "纯黑",
            ReaderBackgroundId.theme to "主题",
            ReaderBackgroundId.warm to "暖棕",
            ReaderBackgroundId.paper to "米白",
            ReaderBackgroundId.green to "纯白",
        )
    }
    val scriptOptions = remember {
        listOf(
            ChineseScriptConversionMode.Original to "原文",
            ChineseScriptConversionMode.ToSimplified to "简体",
            ChineseScriptConversionMode.ToTraditional to "繁体",
        )
    }
    val jpOptions = remember {
        JapaneseTextDisplayMode.entries.map { it to it.label }
    }
    val scopeTabOptions = remember {
        ReadingSettingsScopeTab.entries.map { it to it.label }
    }

    SubPageScaffold(
        title = "阅读与排版",
        palette = palette,
        onBack = onBack,
        sectionSpacing = 16.dp,
        headerGap = 12.dp,
        bottomPadding = 24.dp,
        overlays = {
            val targetFont = pendingDeleteFont
            SettingsConfirmActionSheet(
                visible = targetFont != null,
                title = "删除已导入字体？",
                message = "将从全局字体库移除「${targetFont?.name.orEmpty()}」并清理本地副本。",
                detailNote = "若界面或阅读正文正在使用该字体，将自动恢复为默认字体。",
                confirmText = "确认删除",
                destructive = true,
                palette = palette,
                onDismiss = { pendingDeleteFont = null },
                onConfirm = {
                    val toDelete = pendingDeleteFont
                    pendingDeleteFont = null
                    if (toDelete != null) {
                        onDeleteFont(toDelete)
                    }
                },
            )
        },
    ) {
        Ios27LiquidSegmentedPill(
            options = scopeTabOptions,
            selected = selectedTab,
            onSelect = { tab -> selectedTab = tab },
            palette = palette,
            isDarkSurface = !palette.isLight,
            height = 40.dp,
            modifier = Modifier.fillMaxWidth(),
        )

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(120, easing = FastOutSlowInEasing))
            },
            label = "readingSettingsScopeTabSwitch",
            modifier = Modifier.fillMaxWidth(),
        ) { activeTab ->
            when (activeTab) {
                ReadingSettingsScopeTab.General -> GeneralReadingSettingsTab(
                    style = currentStyle,
                    palette = palette,
                    onUpdateStyle = onUpdateStyle,
                    onSetKeepScreenOn = onSetKeepScreenOn,
                    onSetTrackReadingStats = onSetTrackReadingStats,
                )

                ReadingSettingsScopeTab.Novel -> NovelReadingSettingsTab(
                    style = currentStyle,
                    fonts = fonts,
                    palette = palette,
                    flowOptions = flowOptions,
                    paperOptions = novelPaperOptions,
                    scriptOptions = scriptOptions,
                    jpOptions = jpOptions,
                    onUpdateStyle = onUpdateStyle,
                    onImportFontClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onImportFontClick()
                    },
                    onRequestDeleteFont = { font ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        pendingDeleteFont = font
                    },
                )

                ReadingSettingsScopeTab.Manga -> MangaReadingSettingsTab(
                    style = currentStyle,
                    palette = palette,
                    flowOptions = flowOptions,
                    paperOptions = mangaPaperOptions,
                    onUpdateStyle = onUpdateStyle,
                )
            }
        }
    }
}

@Composable
private fun GeneralReadingSettingsTab(
    style: ReadingStyle,
    palette: AppPalette,
    onUpdateStyle: (ReadingStyle) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSetTrackReadingStats: (Boolean) -> Unit,
) {
    val view = LocalView.current
    val currentStyle by rememberUpdatedState(style)
    var localOpacity by remember(style.readerOverlayOpacity) {
        mutableFloatStateOf(style.readerOverlayOpacity.coerceIn(0f, 1f))
    }
    val opacityPct = "${(localOpacity * 100f).roundToInt()}%"

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SettingsTonalSection(
            header = "翻页操控",
            palette = palette,
        ) {
            SettingsToggleRow(
                title = "点击翻页",
                checked = style.tapPageTurnEnabled,
                palette = palette,
                onCheckedChange = { checked ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateStyle(currentStyle.copy(tapPageTurnEnabled = checked))
                },
            )
            AnimatedVisibility(
                visible = style.tapPageTurnEnabled,
                enter = squartorDirectoryExpandEnter(),
                exit = squartorDirectoryExpandExit(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
                    SettingsToggleRow(
                        title = "反转点击翻页",
                        checked = style.reverseTapPageTurn,
                        palette = palette,
                        onCheckedChange = { checked ->
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onUpdateStyle(currentStyle.copy(reverseTapPageTurn = checked))
                        },
                    )
                }
            }
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsToggleRow(
                title = "音量键翻页",
                checked = style.volumeKeyPageTurn,
                palette = palette,
                onCheckedChange = { checked ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateStyle(currentStyle.copy(volumeKeyPageTurn = checked))
                },
            )
            AnimatedVisibility(
                visible = style.volumeKeyPageTurn,
                enter = squartorDirectoryExpandEnter(),
                exit = squartorDirectoryExpandExit(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
                    SettingsToggleRow(
                        title = "反转音量键翻页",
                        checked = style.reverseVolumeKeyPageTurn,
                        palette = palette,
                        onCheckedChange = { checked ->
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onUpdateStyle(currentStyle.copy(reverseVolumeKeyPageTurn = checked))
                        },
                    )
                }
            }
        }

        SettingsTonalSection(
            header = "显示与阅读记录",
            palette = palette,
        ) {
            SettingsToggleRow(
                title = "阅读时保持屏幕常亮",
                checked = style.keepScreenOn,
                palette = palette,
                onCheckedChange = { checked ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onSetKeepScreenOn(checked)
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsToggleRow(
                title = "记录阅读时长与统计",
                checked = style.trackReadingStats,
                palette = palette,
                onCheckedChange = { checked ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onSetTrackReadingStats(checked)
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsToggleRow(
                title = "日夜纸张自动联动",
                checked = style.autoNightPaper,
                palette = palette,
                onCheckedChange = { checked ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateStyle(currentStyle.copy(autoNightPaper = checked))
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPillSliderRow(
                title = "阅读浮层背景不透明度",
                value = localOpacity,
                valueRange = 0f..1f,
                valueLabel = opacityPct,
                palette = palette,
                onValueChange = { raw ->
                    localOpacity = ((raw * 20f).roundToInt() / 20f).coerceIn(0f, 1f)
                },
                onValueChangeFinished = {
                    val committed = ((localOpacity * 20f).roundToInt() / 20f).coerceIn(0f, 1f)
                    if (committed != currentStyle.readerOverlayOpacity) {
                        onUpdateStyle(currentStyle.copy(readerOverlayOpacity = committed))
                    }
                },
            )
        }
    }
}

@Composable
private fun NovelReadingSettingsTab(
    style: ReadingStyle,
    fonts: List<ImportedFont>,
    palette: AppPalette,
    flowOptions: List<Pair<ReadingFlowMode, String>>,
    paperOptions: List<Pair<ReaderBackgroundId, String>>,
    scriptOptions: List<Pair<ChineseScriptConversionMode, String>>,
    jpOptions: List<Pair<JapaneseTextDisplayMode, String>>,
    onUpdateStyle: (ReadingStyle) -> Unit,
    onImportFontClick: () -> Unit,
    onRequestDeleteFont: (ImportedFont) -> Unit,
) {
    val view = LocalView.current
    val currentStyle by rememberUpdatedState(style)

    var localFontSize by remember(style.fontSize) { mutableFloatStateOf(style.fontSize) }
    var localFontWeight by remember(style.fontWeightValue) { mutableFloatStateOf(style.fontWeightValue.toFloat()) }
    var localLineHeight by remember(style.lineHeight) { mutableFloatStateOf(style.lineHeight) }
    var localParagraphSpacing by remember(style.paragraphSpacing) { mutableFloatStateOf(style.paragraphSpacing) }
    var localLetterSpacing by remember(style.letterSpacing) { mutableFloatStateOf(style.letterSpacing) }
    var localPageMargin by remember(style.pageMargin) { mutableFloatStateOf(style.pageMargin) }
    var localVerticalMargin by remember(style.verticalMargin) { mutableFloatStateOf(style.verticalMargin) }

    val previewStyle = remember(
        style,
        localFontSize,
        localFontWeight,
        localLineHeight,
        localParagraphSpacing,
        localLetterSpacing,
        localPageMargin,
        localVerticalMargin,
    ) {
        style.copy(
            fontSize = localFontSize,
            fontWeightValue = ((localFontWeight / 100f).roundToInt() * 100).coerceIn(100, 900),
            lineHeight = localLineHeight,
            paragraphSpacing = localParagraphSpacing,
            letterSpacing = localLetterSpacing,
            pageMargin = localPageMargin,
            verticalMargin = localVerticalMargin,
        )
    }
    val accentFill = resolveAppleSolidAccentFill(palette, !palette.isLight)
    val novelPaperSwatch = remember(style.readerBackground, accentFill) {
        paperSwatchColor(style.readerBackground, accentFill)
    }
    val activeScriptMode = remember(style.chineseScriptMode) {
        ChineseScriptConversionMode.fromStorageKey(style.chineseScriptMode)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        NovelTypographyLivePreviewCard(
            previewStyle = previewStyle,
            palette = palette,
        )

        SettingsTonalSection(
            header = "翻页与纸张",
            palette = palette,
        ) {
            SettingsPickerRow(
                title = "小说默认翻页方式",
                options = flowOptions,
                selected = style.readingFlow,
                palette = palette,
                onSelect = { mode ->
                    if (mode != currentStyle.readingFlow) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onUpdateStyle(currentStyle.copy(readingFlow = mode))
                    }
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPickerRow(
                title = "小说默认阅读纸张",
                options = paperOptions,
                selected = style.readerBackground,
                leadingSwatchColor = novelPaperSwatch,
                optionSwatchProvider = { bg -> paperSwatchColor(bg, accentFill) },
                palette = palette,
                onSelect = { bgId ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    val turnOffAutoNight = !palette.isLight &&
                        currentStyle.autoNightPaper &&
                        (bgId == ReaderBackgroundId.paper || bgId == ReaderBackgroundId.green)
                    onUpdateStyle(
                        currentStyle.copy(
                            readerBackground = bgId,
                            autoNightPaper = if (turnOffAutoNight) false else currentStyle.autoNightPaper,
                        ),
                    )
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsToggleRow(
                title = "日夜纸张自动联动",
                checked = style.autoNightPaper,
                palette = palette,
                onCheckedChange = { checked ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateStyle(currentStyle.copy(autoNightPaper = checked))
                },
            )
        }

        SettingsTonalSection(
            header = "字体与排版",
            palette = palette,
        ) {
            ReaderFontLibraryPickerRow(
                fonts = fonts,
                activeFontPath = style.fontPath,
                palette = palette,
                onSelectDefault = {
                    if (!currentStyle.fontPath.isNullOrBlank()) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onUpdateStyle(currentStyle.copy(fontName = null, fontPath = null))
                    }
                },
                onSelectFont = { font ->
                    if (currentStyle.fontPath != font.path) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onUpdateStyle(currentStyle.copy(fontName = font.name, fontPath = font.path))
                    }
                },
                onRequestDeleteFont = onRequestDeleteFont,
                onImportFontClick = onImportFontClick,
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            NovelPresetSelectorRow(
                style = previewStyle,
                palette = palette,
                onSelectPreset = { preset ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateStyle(preset.applyTo(currentStyle))
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPillSliderRow(
                title = "字号",
                value = localFontSize,
                valueRange = 14f..32f,
                valueLabel = "${localFontSize.roundToInt()} pt",
                palette = palette,
                onValueChange = { raw -> localFontSize = raw.roundToInt().toFloat().coerceIn(14f, 32f) },
                onValueChangeFinished = {
                    val committed = localFontSize.roundToInt().toFloat().coerceIn(14f, 32f)
                    if (committed != currentStyle.fontSize) {
                        onUpdateStyle(currentStyle.copy(fontSize = committed))
                    }
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPillSliderRow(
                title = "字重",
                value = localFontWeight,
                valueRange = 100f..900f,
                valueLabel = fontWeightDisplayLabel(localFontWeight.roundToInt()),
                palette = palette,
                onValueChange = { raw ->
                    localFontWeight = ((raw / 100f).roundToInt() * 100).coerceIn(100, 900).toFloat()
                },
                onValueChangeFinished = {
                    val committed = ((localFontWeight / 100f).roundToInt() * 100).coerceIn(100, 900)
                    if (committed != currentStyle.fontWeightValue) {
                        onUpdateStyle(currentStyle.copy(fontWeightValue = committed))
                    }
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPillSliderRow(
                title = "行距",
                value = localLineHeight,
                valueRange = 1.2f..2.6f,
                valueLabel = String.format(Locale.US, "%.2f×", localLineHeight),
                palette = palette,
                onValueChange = { raw -> localLineHeight = ((raw * 20f).roundToInt() / 20f).coerceIn(1.2f, 2.6f) },
                onValueChangeFinished = {
                    val committed = ((localLineHeight * 20f).roundToInt() / 20f).coerceIn(1.2f, 2.6f)
                    if (committed != currentStyle.lineHeight) {
                        onUpdateStyle(currentStyle.copy(lineHeight = committed))
                    }
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPillSliderRow(
                title = "段距",
                value = localParagraphSpacing,
                valueRange = 0f..30f,
                valueLabel = "${localParagraphSpacing.roundToInt()} dp",
                palette = palette,
                onValueChange = { raw ->
                    localParagraphSpacing = ((raw / 2f).roundToInt() * 2).toFloat().coerceIn(0f, 30f)
                },
                onValueChangeFinished = {
                    val committed = ((localParagraphSpacing / 2f).roundToInt() * 2).toFloat().coerceIn(0f, 30f)
                    if (committed != currentStyle.paragraphSpacing) {
                        onUpdateStyle(currentStyle.copy(paragraphSpacing = committed))
                    }
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPillSliderRow(
                title = "字距",
                value = localLetterSpacing,
                valueRange = 0f..2f,
                valueLabel = String.format(Locale.US, "%.1f sp", localLetterSpacing),
                palette = palette,
                onValueChange = { raw ->
                    localLetterSpacing = ((raw * 10f).roundToInt() / 10f).coerceIn(0f, 2f)
                },
                onValueChangeFinished = {
                    val committed = ((localLetterSpacing * 10f).roundToInt() / 10f).coerceIn(0f, 2f)
                    if (committed != currentStyle.letterSpacing) {
                        onUpdateStyle(currentStyle.copy(letterSpacing = committed))
                    }
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPillSliderRow(
                title = "左右页边距",
                value = localPageMargin,
                valueRange = 0f..52f,
                valueLabel = "${localPageMargin.roundToInt()} dp",
                palette = palette,
                onValueChange = { raw ->
                    localPageMargin = ((raw / 2f).roundToInt() * 2).toFloat().coerceIn(0f, 52f)
                },
                onValueChangeFinished = {
                    val committed = ((localPageMargin / 2f).roundToInt() * 2).toFloat().coerceIn(0f, 52f)
                    if (committed != currentStyle.pageMargin) {
                        onUpdateStyle(currentStyle.copy(pageMargin = committed))
                    }
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPillSliderRow(
                title = "上下页边距",
                value = localVerticalMargin,
                valueRange = 4f..96f,
                valueLabel = "${localVerticalMargin.roundToInt()} dp",
                palette = palette,
                onValueChange = { raw ->
                    localVerticalMargin = ((raw / 4f).roundToInt() * 4).toFloat().coerceIn(4f, 96f)
                },
                onValueChangeFinished = {
                    val committed = ((localVerticalMargin / 4f).roundToInt() * 4).toFloat().coerceIn(4f, 96f)
                    if (committed != currentStyle.verticalMargin) {
                        onUpdateStyle(currentStyle.copy(verticalMargin = committed))
                    }
                },
            )
        }

        SettingsTonalSection(
            header = "语言与版式偏好",
            palette = palette,
        ) {
            SettingsToggleRow(
                title = "首行缩进",
                checked = style.firstLineIndent,
                palette = palette,
                onCheckedChange = { checked ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateStyle(currentStyle.copy(firstLineIndent = checked))
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsToggleRow(
                title = "文字竖排",
                checked = style.verticalWriting,
                palette = palette,
                onCheckedChange = { checked ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateStyle(currentStyle.copy(verticalWriting = checked))
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPickerRow(
                title = "正文繁简转换",
                options = scriptOptions,
                selected = activeScriptMode,
                palette = palette,
                onSelect = { mode ->
                    if (mode.storageKey != currentStyle.chineseScriptMode) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onUpdateStyle(currentStyle.copy(chineseScriptMode = mode.storageKey))
                    }
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPickerRow(
                title = "双语日文显示",
                options = jpOptions,
                selected = style.japaneseTextDisplayMode,
                palette = palette,
                onSelect = { mode ->
                    if (mode != currentStyle.japaneseTextDisplayMode) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onUpdateStyle(currentStyle.withJapaneseTextDisplayMode(mode))
                    }
                },
            )
        }
    }
}

@Composable
private fun NovelTypographyLivePreviewCard(
    previewStyle: ReadingStyle,
    palette: AppPalette,
) {
    val paper = remember(previewStyle.readerBackground, previewStyle.autoNightPaper, palette) {
        resolveEffectivePreviewPaper(
            backgroundId = previewStyle.readerBackground,
            autoNightPaper = previewStyle.autoNightPaper,
            palette = palette,
        )
    }
    val animatedBg by animateColorAsState(
        targetValue = paper.background,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "novelPreviewPaperBg",
    )
    val animatedInk by animateColorAsState(
        targetValue = paper.text,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "novelPreviewPaperInk",
    )
    val animatedMuted by animateColorAsState(
        targetValue = paper.muted,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "novelPreviewPaperMuted",
    )
    val scriptMode = remember(previewStyle.chineseScriptMode) {
        ChineseScriptConversionMode.fromStorageKey(previewStyle.chineseScriptMode)
    }
    val customFontFamily = remember(previewStyle.fontPath) {
        previewStyle.fontPath?.let { buildCustomUiFontFamilyOrNull(it) }
    }
    val indent = if (previewStyle.firstLineIndent) "\u3000\u3000" else ""
    val sampleP1 = remember(scriptMode, indent) {
        indent + TraditionalSimplifiedConverter.convert(
            "暮色沿着玻璃窗缓缓沉落，风从书页与茶杯之间轻轻掠过。",
            scriptMode,
        )
    }
    val sampleP2 = remember(scriptMode, indent) {
        indent + TraditionalSimplifiedConverter.convert(
            "翻开下一页，新的故事便在静谧的灯光下悄然展开。",
            scriptMode,
        )
    }
    val previewFontSp = (previewStyle.fontSize * 0.84f).coerceIn(13f, 23f)
    val previewLineHeightSp = previewFontSp * previewStyle.lineHeight
    val previewHorizPad = (12f + previewStyle.pageMargin * 0.42f).coerceIn(12f, 34.dp.value).dp
    val previewParaGap = (previewStyle.paragraphSpacing * 0.55f).coerceIn(2f, 16f).dp
    val cardShape = RoundedCornerShape(SquartorRadius.SettingsGroup)
    val badgeBg = animatedInk.copy(alpha = 0.08f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .settingsPorcelainCardShadow(palette = palette, cornerRadius = SquartorRadius.SettingsGroup)
            .clip(cardShape)
            .background(animatedBg)
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "小说排版占位预览",
                color = animatedMuted,
                style = SquartorTypography.Caption.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeBg, CircleShape)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "${previewStyle.readingFlow.label} · ${paper.label} · ${previewStyle.fontName ?: "系统字体"}",
                    color = animatedMuted,
                    style = SquartorTypography.Caption.tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (previewStyle.verticalWriting) {
            val cols = remember(scriptMode) {
                listOf(
                    TraditionalSimplifiedConverter.convert("暮色沿窗缓缓沉落", scriptMode),
                    TraditionalSimplifiedConverter.convert("风自书页轻轻掠过", scriptMode),
                    TraditionalSimplifiedConverter.convert("静谧灯下翻开新章", scriptMode),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp)
                    .padding(horizontal = previewHorizPad),
                horizontalArrangement = Arrangement.spacedBy(
                    (previewStyle.lineHeight * 8f).coerceIn(8f, 22f).dp,
                    Alignment.End,
                ),
                verticalAlignment = Alignment.Top,
            ) {
                cols.reversed().forEach { col ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy((previewStyle.letterSpacing * 1.4f).dp),
                    ) {
                        col.forEach { ch ->
                            Text(
                                text = ch.toString(),
                                color = animatedInk,
                                fontSize = (previewFontSp * 0.86f).coerceIn(11.5f, 15.5f).sp,
                                fontWeight = previewStyle.fontWeight,
                                fontFamily = customFontFamily,
                                lineHeight = (previewFontSp * 0.94f).sp,
                            )
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = previewHorizPad),
                verticalArrangement = Arrangement.spacedBy(previewParaGap),
            ) {
                Text(
                    text = sampleP1,
                    color = animatedInk,
                    fontSize = previewFontSp.sp,
                    fontWeight = previewStyle.fontWeight,
                    fontFamily = customFontFamily,
                    lineHeight = previewLineHeightSp.sp,
                    letterSpacing = previewStyle.letterSpacing.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (previewStyle.japaneseTextDisplayMode != JapaneseTextDisplayMode.hide) {
                    val jpAlpha = if (previewStyle.japaneseTextDisplayMode == JapaneseTextDisplayMode.dim) 0.42f else 0.92f
                    Text(
                        text = "「次のページをめくれば、新しい物語が始まる。」",
                        color = animatedInk.copy(alpha = jpAlpha),
                        fontSize = (previewFontSp * 0.90f).sp,
                        fontWeight = previewStyle.fontWeight,
                        fontFamily = customFontFamily,
                        lineHeight = (previewLineHeightSp * 0.92f).sp,
                        letterSpacing = (previewStyle.letterSpacing * 0.8f).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = sampleP2,
                    color = animatedInk,
                    fontSize = previewFontSp.sp,
                    fontWeight = previewStyle.fontWeight,
                    fontFamily = customFontFamily,
                    lineHeight = previewLineHeightSp.sp,
                    letterSpacing = previewStyle.letterSpacing.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun NovelPresetSelectorRow(
    style: ReadingStyle,
    palette: AppPalette,
    onSelectPreset: (ReaderTypographyPreset) -> Unit,
) {
    val pillBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
    val selectedBg = resolveAppleSolidAccentFill(palette, !palette.isLight)
    val selectedInk = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(selectedBg)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SquartorSpacing.Md, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "排版快捷预设",
                color = palette.text,
                style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
            )
            Text(
                text = ReaderTypographyPreset.entries.firstOrNull { it.matches(style) }?.label ?: "自定义",
                color = settingsSecondaryTextColor(palette),
                style = SquartorTypography.Caption,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReaderTypographyPreset.entries.forEach { preset ->
                val selected = preset.matches(style)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .settingsSolidRowPressFeedback(
                            enabled = true,
                            palette = palette,
                            onClick = { onSelectPreset(preset) },
                            pressedScale = 0.96f,
                            tintOnPress = false,
                            clipShape = CircleShape,
                            hapticType = null,
                        )
                        .clip(CircleShape)
                        .background(if (selected) selectedBg else pillBg, CircleShape),
                ) {
                    Text(
                        text = preset.label,
                        color = if (selected) selectedInk else palette.text.copy(alpha = 0.86f),
                        style = SquartorTypography.Subhead.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReaderFontLibraryPickerRow(
    fonts: List<ImportedFont>,
    activeFontPath: String?,
    palette: AppPalette,
    onSelectDefault: () -> Unit,
    onSelectFont: (ImportedFont) -> Unit,
    onRequestDeleteFont: (ImportedFont) -> Unit,
    onImportFontClick: () -> Unit,
) {
    val pillBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
    val selectedBg = resolveAppleSolidAccentFill(palette, !palette.isLight)
    val selectedInk = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(selectedBg)
    val actionInk = palette.text.copy(alpha = 0.88f)
    val listState = rememberLazyListState()
    val knownFontPaths = remember { fonts.mapTo(mutableSetOf()) { it.path } }
    var previousFontCount by remember { mutableIntStateOf(fonts.size) }
    LaunchedEffect(fonts) {
        val activePaths = fonts.mapTo(HashSet(fonts.size)) { it.path }
        knownFontPaths.retainAll(activePaths)
        if (fonts.size > previousFontCount) {
            listState.animateScrollToItem(fonts.size)
        }
        previousFontCount = fonts.size
    }
    val placementSpec = remember {
        spring<IntOffset>(
            dampingRatio = 0.86f,
            stiffness = 420f,
            visibilityThreshold = IntOffset.VisibilityThreshold,
        )
    }
    val fadeInSpec = remember {
        tween<Float>(SquartorMotion.CurtainFadeInMs, easing = FastOutSlowInEasing)
    }
    val fadeOutSpec = remember {
        tween<Float>(SquartorMotion.CurtainFadeOutMs, easing = FastOutSlowInEasing)
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
            .padding(horizontal = SquartorSpacing.Md, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "阅读正文字体",
                color = palette.text,
                style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            AnimatedContent(
                targetState = fonts.isNotEmpty(),
                transitionSpec = {
                    fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(120, easing = FastOutSlowInEasing))
                },
                label = "readerFontHintTransition",
            ) { hasFonts ->
                Text(
                    text = if (hasFonts) "长按可删除" else "跟随系统默认",
                    color = settingsSecondaryTextColor(palette),
                    style = SquartorTypography.Caption,
                    maxLines = 1,
                )
            }
        }
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(horizontal = 1.dp),
        ) {
            item(key = "reader_font_default") {
                val selected = activeFontPath.isNullOrBlank()
                ReadingFontChip(
                    label = "默认",
                    fontFamily = null,
                    selected = selected,
                    pillBg = pillBg,
                    selectedBg = selectedBg,
                    textColor = if (selected) selectedInk else palette.text.copy(alpha = 0.84f),
                    contentDescription = "使用默认阅读字体",
                    onClick = onSelectDefault,
                    onLongClick = null,
                    modifier = Modifier.animateItem(placementSpec = placementSpec),
                )
            }
            items(fonts, key = { it.path }) { font ->
                val selected = activeFontPath == font.path
                val previewFamily = remember(font.path) {
                    buildCustomUiFontFamilyOrNull(font.path) ?: FontFamily.Default
                }
                val isFreshlyAdded = remember(font.path) { font.path !in knownFontPaths }
                val appearProgress = remember(font.path) { Animatable(if (isFreshlyAdded) 0f else 1f) }
                LaunchedEffect(font.path) {
                    knownFontPaths.add(font.path)
                    if (appearProgress.value < 1f) {
                        appearProgress.animateTo(1f, animationSpec = SquartorMotion.ListReorder)
                    }
                }
                ReadingFontChip(
                    label = font.name,
                    fontFamily = previewFamily,
                    selected = selected,
                    pillBg = pillBg,
                    selectedBg = selectedBg,
                    textColor = if (selected) selectedInk else palette.text.copy(alpha = 0.88f),
                    contentDescription = "切换阅读字体 ${font.name}",
                    onClick = { onSelectFont(font) },
                    onLongClick = { onRequestDeleteFont(font) },
                    appearProgress = appearProgress.value,
                    modifier = Modifier.animateItem(
                        fadeInSpec = fadeInSpec,
                        placementSpec = placementSpec,
                        fadeOutSpec = fadeOutSpec,
                    ),
                )
            }
            item(key = "reader_font_import") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .animateItem(placementSpec = placementSpec)
                        .height(34.dp)
                        .semantics { contentDescription = "导入阅读字体" }
                        .settingsSolidRowPressFeedback(
                            enabled = true,
                            palette = palette,
                            onClick = onImportFontClick,
                            pressedScale = 0.94f,
                            tintOnPress = true,
                            clipShape = CircleShape,
                            hapticType = null,
                        )
                        .clip(CircleShape)
                        .background(pillBg, CircleShape)
                        .padding(horizontal = 12.dp),
                ) {
                    Icon(
                        imageVector = SquartorIcons.Add,
                        contentDescription = null,
                        tint = actionInk,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "导入",
                        color = actionInk,
                        style = SquartorTypography.Caption.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReadingFontChip(
    label: String,
    fontFamily: FontFamily?,
    selected: Boolean,
    pillBg: Color,
    selectedBg: Color,
    textColor: Color,
    contentDescription: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    appearProgress: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) SquartorMotion.SolidRowPressScale else 1f,
        animationSpec = SquartorMotion.SegmentedSwitch,
        label = "readingFontChipScale",
    )
    val animatedBg by animateColorAsState(
        targetValue = if (selected) selectedBg else pillBg,
        animationSpec = tween(SquartorMotion.CurtainFadeInMs, easing = FastOutSlowInEasing),
        label = "readingFontChipBg",
    )
    val animatedTextColor by animateColorAsState(
        targetValue = textColor,
        animationSpec = tween(SquartorMotion.CurtainFadeInMs, easing = FastOutSlowInEasing),
        label = "readingFontChipInk",
    )
    val clampedAppear = appearProgress.coerceIn(0f, 1f)
    val appearScale = 0.84f + 0.16f * clampedAppear
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(34.dp)
            .graphicsLayer {
                scaleX = scale * appearScale
                scaleY = scale * appearScale
                alpha = clampedAppear
            }
            .clip(CircleShape)
            .background(animatedBg, CircleShape)
            .semantics { this.contentDescription = contentDescription }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 14.dp),
    ) {
        val chipLabel: @Composable () -> Unit = {
            Text(
                text = label,
                color = animatedTextColor,
                fontFamily = fontFamily,
                style = SquartorTypography.Caption.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (fontFamily == null) {
            WithSystemDefaultFont { chipLabel() }
        } else {
            chipLabel()
        }
    }
}

@Composable
private fun MangaReadingSettingsTab(
    style: ReadingStyle,
    palette: AppPalette,
    flowOptions: List<Pair<ReadingFlowMode, String>>,
    paperOptions: List<Pair<ReaderBackgroundId, String>>,
    onUpdateStyle: (ReadingStyle) -> Unit,
) {
    val view = LocalView.current
    val currentStyle by rememberUpdatedState(style)
    val enhancePreset = remember(style.mangaEnhancePreset) {
        MangaEnhancePreset.fromStorageKey(style.mangaEnhancePreset)
    }
    val enhanceOptions = remember {
        listOf(
            MangaEnhancePreset.Off to "关",
            MangaEnhancePreset.Performance to "性能",
            MangaEnhancePreset.Quality to "质量",
        )
    }
    val accentFill = resolveAppleSolidAccentFill(palette, !palette.isLight)
    val mangaPaperSwatch = remember(style.mangaReaderBackground, accentFill) {
        paperSwatchColor(style.mangaReaderBackground, accentFill)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        MangaLayoutLivePreviewCard(
            style = style,
            enhancePreset = enhancePreset,
            palette = palette,
        )

        SettingsTonalSection(
            header = "画质超分与放大镜",
            palette = palette,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SquartorSpacing.Md, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "漫画超分",
                        color = palette.text,
                        style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                    )
                    Text(
                        text = "ArtCNN 2× 神经网络",
                        color = settingsSecondaryTextColor(palette),
                        style = SquartorTypography.Caption,
                    )
                }
                Ios27LiquidSegmentedPill(
                    options = enhanceOptions,
                    selected = enhancePreset,
                    onSelect = { preset ->
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onUpdateStyle(currentStyle.copy(mangaEnhancePreset = preset.storageKey))
                    },
                    palette = palette,
                    isDarkSurface = !palette.isLight,
                    height = 36.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsToggleRow(
                title = "液态玻璃放大镜",
                checked = style.mangaLoupeEnabled,
                palette = palette,
                onCheckedChange = { checked ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateStyle(currentStyle.copy(mangaLoupeEnabled = checked))
                },
            )
        }

        SettingsTonalSection(
            header = "漫画翻页与背景",
            palette = palette,
        ) {
            SettingsPickerRow(
                title = "漫画默认翻页方式",
                options = flowOptions,
                selected = style.mangaReadingFlow,
                palette = palette,
                onSelect = { mode ->
                    if (mode != currentStyle.mangaReadingFlow) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onUpdateStyle(currentStyle.copy(mangaReadingFlow = mode))
                    }
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPickerRow(
                title = "漫画默认背景纸张",
                options = paperOptions,
                selected = style.mangaReaderBackground,
                leadingSwatchColor = mangaPaperSwatch,
                optionSwatchProvider = { bg -> paperSwatchColor(bg, accentFill) },
                palette = palette,
                onSelect = { bgId ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    val turnOffAutoNight = !palette.isLight &&
                        currentStyle.autoNightPaper &&
                        (bgId == ReaderBackgroundId.paper || bgId == ReaderBackgroundId.green)
                    onUpdateStyle(
                        currentStyle.copy(
                            mangaReaderBackground = bgId,
                            autoNightPaper = if (turnOffAutoNight) false else currentStyle.autoNightPaper,
                        ),
                    )
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsToggleRow(
                title = "日漫右翻",
                checked = style.mangaRtlEnabled,
                palette = palette,
                onCheckedChange = { checked ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateStyle(currentStyle.copy(mangaRtlEnabled = checked))
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsToggleRow(
                title = "横屏双页",
                checked = style.mangaDoublePageLandscape,
                palette = palette,
                onCheckedChange = { checked ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateStyle(currentStyle.copy(mangaDoublePageLandscape = checked))
                },
            )
        }
    }
}

@Composable
private fun MangaLayoutLivePreviewCard(
    style: ReadingStyle,
    enhancePreset: MangaEnhancePreset,
    palette: AppPalette,
) {
    val paper = remember(style.mangaReaderBackground, style.autoNightPaper, palette) {
        resolveEffectivePreviewPaper(
            backgroundId = style.mangaReaderBackground,
            autoNightPaper = style.autoNightPaper,
            palette = palette,
        )
    }
    val animatedBg by animateColorAsState(
        targetValue = paper.background,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "mangaPreviewPaperBg",
    )
    val animatedInk by animateColorAsState(
        targetValue = paper.text,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "mangaPreviewPaperInk",
    )
    val animatedMuted by animateColorAsState(
        targetValue = paper.muted,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "mangaPreviewPaperMuted",
    )
    val accentColor = resolveAppleSolidAccentFill(palette, !palette.isLight)
    val cardShape = RoundedCornerShape(SquartorRadius.SettingsGroup)
    val badgeBg = animatedInk.copy(alpha = 0.08f)
    val isScrollFlow = style.mangaReadingFlow == ReadingFlowMode.scroll
    val isRtl = style.mangaRtlEnabled
    val pageSheetColor = Color(0xFFF6F6F8)
    val panelFillDark = Color(0xFF23252D)
    val panelFillTone = Color(0xFFDADDE5)
    val srTag = when (enhancePreset) {
        MangaEnhancePreset.Off -> "原图"
        MangaEnhancePreset.Performance -> "ArtCNN 2× 性能"
        MangaEnhancePreset.Quality -> "ArtCNN 2× 质量"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .settingsPorcelainCardShadow(palette = palette, cornerRadius = SquartorRadius.SettingsGroup)
            .clip(cardShape)
            .background(animatedBg)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "漫画版式占位预览",
                color = animatedMuted,
                style = SquartorTypography.Caption.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeBg, CircleShape)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "${style.mangaReadingFlow.label} · $srTag",
                    color = animatedMuted,
                    style = SquartorTypography.Caption.tabularNumbers(),
                    maxLines = 1,
                )
            }
        }

        // Geometric placeholder manga koma canvas (zero outer borders; crisp tonal sheet & ink panels)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val crispFactor = when (enhancePreset) {
                    MangaEnhancePreset.Off -> 0.58f
                    MangaEnhancePreset.Performance -> 0.84f
                    MangaEnhancePreset.Quality -> 1.0f
                }

                if (isScrollFlow) {
                    // Continuous vertical webtoon/manga strip placeholder
                    val stripW = (w * 0.56f).coerceAtMost(210.dp.toPx())
                    val left = (w - stripW) * 0.5f
                    drawRoundRect(
                        color = pageSheetColor,
                        topLeft = Offset(left, 0f),
                        size = Size(stripW, h),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    )
                    val pad = 8.dp.toPx()
                    val innerW = stripW - pad * 2f
                    // Top wide panel
                    drawRoundRect(
                        color = panelFillDark.copy(alpha = 0.14f + 0.10f * crispFactor),
                        topLeft = Offset(left + pad, pad),
                        size = Size(innerW, h * 0.42f),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    )
                    // Screentone dots inside top panel
                    val dotStep = 7.dp.toPx()
                    val dotR = (1.1f + 0.35f * crispFactor).dp.toPx()
                    var dx = left + pad + 6.dp.toPx()
                    while (dx < left + pad + innerW - 4.dp.toPx()) {
                        var dy = pad + 6.dp.toPx()
                        while (dy < pad + h * 0.40f) {
                            drawCircle(
                                color = panelFillDark.copy(alpha = 0.22f * crispFactor),
                                radius = dotR,
                                center = Offset(dx, dy),
                            )
                            dy += dotStep
                        }
                        dx += dotStep
                    }
                    // Lower stitched continuous panel
                    val secondTop = pad + h * 0.42f + 6.dp.toPx()
                    drawRoundRect(
                        color = panelFillTone,
                        topLeft = Offset(left + pad, secondTop),
                        size = Size(innerW, (h - secondTop - pad).coerceAtLeast(16.dp.toPx())),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    )
                    // Speech bubble silhouette
                    drawOval(
                        color = Color.White,
                        topLeft = Offset(left + pad + innerW * 0.55f, secondTop + 6.dp.toPx()),
                        size = Size(innerW * 0.36f, 24.dp.toPx()),
                    )
                } else {
                    // Paged single or double spread placeholder
                    val showSpread = style.mangaDoublePageLandscape
                    val pageW = if (showSpread) {
                        ((w - 28.dp.toPx()) * 0.44f).coerceAtMost(142.dp.toPx())
                    } else {
                        (w * 0.46f).coerceAtMost(148.dp.toPx())
                    }
                    val gap = 6.dp.toPx()
                    val totalW = if (showSpread) pageW * 2f + gap else pageW
                    val startX = (w - totalW) * 0.5f
                    val pageCount = if (showSpread) 2 else 1
                    for (p in 0 until pageCount) {
                        val px = startX + p * (pageW + gap)
                        drawRoundRect(
                            color = pageSheetColor,
                            topLeft = Offset(px, 2.dp.toPx()),
                            size = Size(pageW, h - 4.dp.toPx()),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                        )
                        val pad = 7.dp.toPx()
                        val iw = pageW - pad * 2f
                        val ih = h - 4.dp.toPx() - pad * 2f
                        // Upper koma
                        drawRoundRect(
                            color = panelFillDark.copy(alpha = 0.16f + 0.10f * crispFactor),
                            topLeft = Offset(px + pad, 2.dp.toPx() + pad),
                            size = Size(iw, ih * 0.46f),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                        )
                        // Lower split komas (flipped with RTL)
                        val lowY = 2.dp.toPx() + pad + ih * 0.51f
                        val lowH = ih * 0.49f
                        val splitGap = 4.dp.toPx()
                        val bigW = (iw - splitGap) * 0.58f
                        val smallW = (iw - splitGap) * 0.42f
                        val leftW = if (isRtl) smallW else bigW
                        val rightW = if (isRtl) bigW else smallW
                        drawRoundRect(
                            color = panelFillTone,
                            topLeft = Offset(px + pad, lowY),
                            size = Size(leftW, lowH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                        )
                        drawRoundRect(
                            color = panelFillDark.copy(alpha = 0.24f * crispFactor),
                            topLeft = Offset(px + pad + leftW + splitGap, lowY),
                            size = Size(rightW, lowH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                        )
                        // Speech bubble on primary panel
                        val bubbleX = if (isRtl) px + pad + iw * 0.54f else px + pad + iw * 0.08f
                        drawOval(
                            color = Color.White,
                            topLeft = Offset(bubbleX, 2.dp.toPx() + pad + 6.dp.toPx()),
                            size = Size(iw * 0.36f, 20.dp.toPx()),
                        )
                    }
                }

                // Subtle optical loupe preview indicator when enabled
                if (style.mangaLoupeEnabled) {
                    val loupeCenter = Offset(w * 0.67f, h * 0.36f)
                    val loupeR = 16.dp.toPx()
                    drawCircle(
                        color = accentColor.copy(alpha = 0.18f),
                        radius = loupeR,
                        center = loupeCenter,
                    )
                    drawCircle(
                        color = accentColor.copy(alpha = 0.72f),
                        radius = 3.5.dp.toPx(),
                        center = loupeCenter,
                    )
                }
            }
        }
    }
}
