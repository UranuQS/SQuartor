package com.squartor.reader.ui.reader

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.data.ChineseScriptConversionMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.JapaneseTextDisplayMode
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.glassPressable
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun ReaderSettingsLayoutSubpage(
    effectiveStyle: ReadingStyle,
    displayStyle: ReadingStyle,
    palette: AppPalette,
    accentTint: Color,
    glass: ReaderGlassColors,
    isInteractive: Boolean,
    activeDraggingControl: ReaderLensControlId?,
    ghostOthersAlpha: Float,
    updateOverridableStyle: ((ReadingStyle) -> ReadingStyle) -> Unit,
    updateTypographyDraft: ((ReaderTypographyDragDraft) -> ReaderTypographyDragDraft) -> Unit,
    setDraggingControl: (ReaderLensControlId, Boolean) -> Unit,
) {
    val view = LocalView.current
    val fontWeightLabel = remember(displayStyle.fontWeightValue) {
        val snapped = ((displayStyle.fontWeightValue / 100f).roundToInt() * 100).coerceIn(100, 900)
        when (snapped) {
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 1.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // 1. One-tap typography presets [紧凑] [标准] [舒展]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = ghostOthersAlpha },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReaderTypographyPreset.entries.forEach { preset ->
                val isSelected = preset.matches(effectiveStyle)
                ReaderPresetGlyphCard(
                    preset = preset,
                    selected = isSelected,
                    accentTint = accentTint,
                    glass = glass,
                    enabled = isInteractive,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        updateOverridableStyle { preset.applyTo(it) }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 2-6. All 5 precision typography sliders grouped inside one L1-Inset solid card
        // (drawn via drawBehind without clip so lifted droplets & endpoint stretch never clip,
        // and fading cleanly with ghostOthersAlpha during live drag preview over book text).
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 3.dp)
                .drawBehind {
                    if (ghostOthersAlpha > 0.005f) {
                        val r = 18.dp.toPx()
                        drawRoundRect(
                            color = glass.solidCard.copy(alpha = glass.solidCard.alpha * ghostOthersAlpha),
                            cornerRadius = CornerRadius(r, r),
                        )
                    }
                }
                .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 4.dp),
        ) {
            // 2. Font Weight slider
            ReaderSheetSliderRow(
                label = "字重",
                valueLabel = fontWeightLabel,
                value = displayStyle.fontWeightValue.toFloat(),
                min = 100f,
                max = 900f,
                step = 100f,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                isActivelyDragging = activeDraggingControl == ReaderLensControlId.FontWeight,
                ghostOthersAlpha = ghostOthersAlpha,
                compactSliderHeight = true,
                continuousWhileDragging = true,
                onDragActiveChanged = { dragging -> setDraggingControl(ReaderLensControlId.FontWeight, dragging) },
                onDragValueChange = { raw ->
                    val quant = ReaderTypographyDragDraft.quantizeDragWeight(raw.roundToInt())
                    updateTypographyDraft { it.copy(fontWeightValue = quant) }
                },
                onValueChange = { next ->
                    val stepped = ((next / 100f).roundToInt() * 100).coerceIn(100, 900)
                    updateOverridableStyle { it.copy(fontWeightValue = stepped) }
                },
                modifier = Modifier.graphicsLayer {
                    alpha = if (activeDraggingControl == ReaderLensControlId.FontWeight) 1f else ghostOthersAlpha
                },
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 5.dp)
                    .height(0.5.dp)
                    .graphicsLayer { alpha = ghostOthersAlpha }
                    .background(glass.solidHairline),
            )

            // 3. Line Height slider
            ReaderSheetSliderRow(
                label = "行距",
                valueLabel = String.format(Locale.US, "%.2f", displayStyle.lineHeight),
                value = displayStyle.lineHeight,
                min = 1.2f,
                max = 2.6f,
                step = 0.05f,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                isActivelyDragging = activeDraggingControl == ReaderLensControlId.LineHeight,
                ghostOthersAlpha = ghostOthersAlpha,
                compactSliderHeight = true,
                continuousWhileDragging = true,
                onDragActiveChanged = { dragging -> setDraggingControl(ReaderLensControlId.LineHeight, dragging) },
                onDragValueChange = { raw ->
                    val clamped = raw.coerceIn(1.2f, 2.6f)
                    updateTypographyDraft { it.copy(lineHeight = clamped) }
                },
                onValueChange = { next ->
                    val stepped = ((next * 20f).roundToInt() / 20f).coerceIn(1.2f, 2.6f)
                    updateOverridableStyle { it.copy(lineHeight = stepped) }
                },
                modifier = Modifier.graphicsLayer {
                    alpha = if (activeDraggingControl == ReaderLensControlId.LineHeight) 1f else ghostOthersAlpha
                },
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 5.dp)
                    .height(0.5.dp)
                    .graphicsLayer { alpha = ghostOthersAlpha }
                    .background(glass.solidHairline),
            )

            // 4. Paragraph Spacing slider
            ReaderSheetSliderRow(
                label = "段距",
                valueLabel = "${displayStyle.paragraphSpacing.roundToInt()}",
                value = displayStyle.paragraphSpacing,
                min = 0f,
                max = 30f,
                step = 2f,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                isActivelyDragging = activeDraggingControl == ReaderLensControlId.ParagraphSpacing,
                ghostOthersAlpha = ghostOthersAlpha,
                compactSliderHeight = true,
                continuousWhileDragging = true,
                onDragActiveChanged = { dragging -> setDraggingControl(ReaderLensControlId.ParagraphSpacing, dragging) },
                onDragValueChange = { raw ->
                    val clamped = raw.coerceIn(0f, 30f)
                    updateTypographyDraft { it.copy(paragraphSpacing = clamped) }
                },
                onValueChange = { next ->
                    val stepped = ((next / 2f).roundToInt() * 2).toFloat().coerceIn(0f, 30f)
                    updateOverridableStyle { it.copy(paragraphSpacing = stepped) }
                },
                modifier = Modifier.graphicsLayer {
                    alpha = if (activeDraggingControl == ReaderLensControlId.ParagraphSpacing) 1f else ghostOthersAlpha
                },
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 5.dp)
                    .height(0.5.dp)
                    .graphicsLayer { alpha = ghostOthersAlpha }
                    .background(glass.solidHairline),
            )

            // 5. Letter Spacing slider
            ReaderSheetSliderRow(
                label = "字距",
                valueLabel = String.format(Locale.US, "%.1f", displayStyle.letterSpacing),
                value = displayStyle.letterSpacing,
                min = 0f,
                max = 2f,
                step = 0.1f,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                isActivelyDragging = activeDraggingControl == ReaderLensControlId.LetterSpacing,
                ghostOthersAlpha = ghostOthersAlpha,
                compactSliderHeight = true,
                continuousWhileDragging = true,
                onDragActiveChanged = { dragging -> setDraggingControl(ReaderLensControlId.LetterSpacing, dragging) },
                onDragValueChange = { raw ->
                    val clamped = raw.coerceIn(0f, 2f)
                    updateTypographyDraft { it.copy(letterSpacing = clamped) }
                },
                onValueChange = { next ->
                    val stepped = ((next * 10f).roundToInt() / 10f).coerceIn(0f, 2f)
                    updateOverridableStyle { it.copy(letterSpacing = stepped) }
                },
                modifier = Modifier.graphicsLayer {
                    alpha = if (activeDraggingControl == ReaderLensControlId.LetterSpacing) 1f else ghostOthersAlpha
                },
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 5.dp)
                    .height(0.5.dp)
                    .graphicsLayer { alpha = ghostOthersAlpha }
                    .background(glass.solidHairline),
            )

            // 6. Page Margin slider
            ReaderSheetSliderRow(
                label = "页边距",
                valueLabel = "${displayStyle.pageMargin.roundToInt()}",
                value = displayStyle.pageMargin,
                min = 0f,
                max = 52f,
                step = 2f,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                isActivelyDragging = activeDraggingControl == ReaderLensControlId.PageMargin,
                ghostOthersAlpha = ghostOthersAlpha,
                compactSliderHeight = true,
                continuousWhileDragging = true,
                onDragActiveChanged = { dragging -> setDraggingControl(ReaderLensControlId.PageMargin, dragging) },
                onDragValueChange = { raw ->
                    val clamped = raw.coerceIn(0f, 52f)
                    updateTypographyDraft { it.copy(pageMargin = clamped) }
                },
                onValueChange = { next ->
                    val stepped = ((next / 2f).roundToInt() * 2).toFloat().coerceIn(0f, 52f)
                    updateOverridableStyle { it.copy(pageMargin = stepped) }
                },
                modifier = Modifier.graphicsLayer {
                    alpha = if (activeDraggingControl == ReaderLensControlId.PageMargin) 1f else ghostOthersAlpha
                },
            )
        }

        // 7. Paired toggles: [首行缩进] + [文字竖排]
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
                .graphicsLayer { alpha = ghostOthersAlpha },
        ) {
            ReaderMiniToggleChip(
                title = "首行缩进",
                checked = effectiveStyle.firstLineIndent,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                onCheckedChange = { checked ->
                    updateOverridableStyle { it.copy(firstLineIndent = checked) }
                },
                modifier = Modifier.weight(1f),
            )
            ReaderMiniToggleChip(
                title = "文字竖排",
                checked = effectiveStyle.verticalWriting,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                onCheckedChange = { checked ->
                    updateOverridableStyle { it.copy(verticalWriting = checked) }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun ReaderSettingsPrefsSubpage(
    isMangaMode: Boolean,
    isFixedPageMode: Boolean = false,
    globalStyle: ReadingStyle,
    effectiveStyle: ReadingStyle,
    palette: AppPalette,
    themeSwatchColor: Color,
    accentTint: Color,
    glass: ReaderGlassColors,
    isInteractive: Boolean,
    updateOverridableStyle: ((ReadingStyle) -> ReadingStyle) -> Unit,
    updateGlobalOnlyStyle: ((ReadingStyle) -> ReadingStyle) -> Unit,
) {
    val view = LocalView.current
    val groupCardShape = remember { RoundedCornerShape(18.dp) }
    val groupExpandEnter = remember {
        expandVertically(
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
            expandFrom = Alignment.Top,
        )
    }
    val groupExpandExit = remember {
        shrinkVertically(
            animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
            shrinkTowards = Alignment.Top,
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 1.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (isMangaMode) {
            ReaderSettingsSectionHeader(title = "背景与外观", glass = glass)
            ReaderPaperAndAutoNightCard(
                effectiveStyle = effectiveStyle,
                palette = palette,
                themeSwatchColor = themeSwatchColor,
                accentTint = accentTint,
                glass = glass,
                isInteractive = isInteractive,
                updateOverridableStyle = updateOverridableStyle,
            )
            ReaderOverlayOpacitySliderRow(
                globalStyle = globalStyle,
                palette = palette,
                glass = glass,
                isInteractive = isInteractive,
                updateGlobalOnlyStyle = updateGlobalOnlyStyle,
            )

            Spacer(modifier = Modifier.height(2.dp))
            ReaderSettingsSectionHeader(title = "翻页操控与屏幕", glass = glass)
        } else if (isFixedPageMode) {
            ReaderSettingsSectionHeader(title = "翻页操控", glass = glass)
        } else {
            ReaderSettingsSectionHeader(title = "文本与语言", glass = glass)
            val activeScriptMode = ChineseScriptConversionMode.fromStorageKey(globalStyle.chineseScriptMode)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(groupCardShape)
                    .background(glass.solidCard),
            ) {
                ReaderInlinePickerRow(
                    title = "繁简转换",
                    options = listOf(
                        ChineseScriptConversionMode.Original to "原文",
                        ChineseScriptConversionMode.ToSimplified to "简体",
                        ChineseScriptConversionMode.ToTraditional to "繁体",
                    ),
                    selected = activeScriptMode,
                    palette = palette,
                    accentTint = accentTint,
                    glass = glass,
                    enabled = isInteractive,
                    insideGroupedCard = true,
                    onSelect = { mode ->
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        updateGlobalOnlyStyle { it.copy(chineseScriptMode = mode.storageKey) }
                    },
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .height(0.5.dp)
                        .background(glass.solidHairline),
                )
                ReaderInlinePickerRow(
                    title = "双语日文",
                    options = JapaneseTextDisplayMode.entries.map { it to it.label },
                    selected = effectiveStyle.japaneseTextDisplayMode,
                    palette = palette,
                    accentTint = accentTint,
                    glass = glass,
                    enabled = isInteractive,
                    insideGroupedCard = true,
                    onSelect = { mode ->
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        updateOverridableStyle { it.withJapaneseTextDisplayMode(mode) }
                    },
                )
            }

            ReaderSettingsSectionHeader(title = "翻页操控", glass = glass)
        }

        // Apple iOS 26 Inset Grouped card for page-turn controls (with opaque solid-card expand/collapse)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(groupCardShape)
                .background(glass.solidCard),
        ) {
            ReaderCompactSwitchPill(
                title = "点击翻页",
                subtitle = "",
                checked = globalStyle.tapPageTurnEnabled,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                insideGroupedCard = true,
                onCheckedChange = { checked ->
                    updateGlobalOnlyStyle { it.copy(tapPageTurnEnabled = checked) }
                },
            )

            AnimatedVisibility(
                visible = globalStyle.tapPageTurnEnabled,
                enter = groupExpandEnter,
                exit = groupExpandExit,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .height(0.5.dp)
                            .background(glass.solidHairline),
                    )
                    ReaderCompactSwitchPill(
                        title = "反转点击翻页",
                        subtitle = "",
                        checked = globalStyle.reverseTapPageTurn,
                        palette = palette,
                        glass = glass,
                        enabled = isInteractive,
                        indented = false,
                        insideGroupedCard = true,
                        onCheckedChange = { checked ->
                            updateGlobalOnlyStyle { it.copy(reverseTapPageTurn = checked) }
                        },
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .height(0.5.dp)
                    .background(glass.solidHairline),
            )

            ReaderCompactSwitchPill(
                title = "音量键翻页",
                subtitle = "",
                checked = globalStyle.volumeKeyPageTurn,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                insideGroupedCard = true,
                onCheckedChange = { checked ->
                    updateGlobalOnlyStyle { it.copy(volumeKeyPageTurn = checked) }
                },
            )

            AnimatedVisibility(
                visible = globalStyle.volumeKeyPageTurn,
                enter = groupExpandEnter,
                exit = groupExpandExit,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .height(0.5.dp)
                            .background(glass.solidHairline),
                    )
                    ReaderCompactSwitchPill(
                        title = "反转音量键方向",
                        subtitle = "",
                        checked = globalStyle.reverseVolumeKeyPageTurn,
                        palette = palette,
                        glass = glass,
                        enabled = isInteractive,
                        indented = false,
                        insideGroupedCard = true,
                        onCheckedChange = { checked ->
                            updateGlobalOnlyStyle { it.copy(reverseVolumeKeyPageTurn = checked) }
                        },
                    )
                }
            }

            if (isMangaMode) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .height(0.5.dp)
                        .background(glass.solidHairline),
                )
                ReaderMiniToggleChip(
                    title = "阅读时屏幕常亮",
                    checked = globalStyle.keepScreenOn,
                    palette = palette,
                    glass = glass,
                    enabled = isInteractive,
                    insideGroupedCard = true,
                    onCheckedChange = { checked ->
                        updateGlobalOnlyStyle { it.copy(keepScreenOn = checked) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (!isMangaMode) {
            ReaderSettingsSectionHeader(title = "阅读环境", glass = glass)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val r = 18.dp.toPx()
                        drawRoundRect(
                            color = glass.solidCard,
                            cornerRadius = CornerRadius(r, r),
                        )
                    },
            ) {
                ReaderMiniToggleChip(
                    title = "阅读时屏幕常亮",
                    checked = globalStyle.keepScreenOn,
                    palette = palette,
                    glass = glass,
                    enabled = isInteractive,
                    insideGroupedCard = true,
                    onCheckedChange = { checked ->
                        updateGlobalOnlyStyle { it.copy(keepScreenOn = checked) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .height(0.5.dp)
                        .background(glass.solidHairline),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 2.dp),
                ) {
                    ReaderOverlayOpacitySliderRow(
                        globalStyle = globalStyle,
                        palette = palette,
                        glass = glass,
                        isInteractive = isInteractive,
                        updateGlobalOnlyStyle = updateGlobalOnlyStyle,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReaderSettingsSectionHeader(
    title: String,
    glass: ReaderGlassColors,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        color = glass.muted,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = modifier.padding(start = 4.dp, top = 2.dp),
    )
}

@Composable
internal fun ReaderOverlayOpacitySliderRow(
    globalStyle: ReadingStyle,
    palette: AppPalette,
    glass: ReaderGlassColors,
    isInteractive: Boolean,
    updateGlobalOnlyStyle: ((ReadingStyle) -> ReadingStyle) -> Unit,
) {
    val liveOpacityState = LocalLiveReaderOverlayOpacityState.current
    val liveOverride = liveOpacityState?.floatValue?.takeIf { !it.isNaN() }
    val opacityVal = (liveOverride ?: globalStyle.readerOverlayOpacity).coerceIn(0f, 1f)
    ReaderSheetSliderRow(
        label = "浮层背景不透明度",
        valueLabel = if (opacityVal >= 0.995f) "100%（实心）" else "${(opacityVal * 100f).roundToInt()}%",
        value = opacityVal,
        min = 0f,
        max = 1f,
        step = 0.05f,
        palette = palette,
        glass = glass,
        enabled = isInteractive,
        compactSliderHeight = true,
        onValueChange = { next ->
            val stepped = ((next * 20f).roundToInt() / 20f).coerceIn(0f, 1f)
            liveOpacityState?.floatValue = Float.NaN
            updateGlobalOnlyStyle { it.copy(readerOverlayOpacity = stepped) }
        },
        onDragValueChange = { next ->
            val stepped = ((next * 20f).roundToInt() / 20f).coerceIn(0f, 1f)
            if (liveOpacityState != null) {
                liveOpacityState.floatValue = stepped
            } else {
                updateGlobalOnlyStyle { it.copy(readerOverlayOpacity = stepped) }
            }
        },
        onDragActiveChanged = { active ->
            if (!active && liveOpacityState != null) {
                val finalVal = liveOpacityState.floatValue.takeIf { !it.isNaN() }
                liveOpacityState.floatValue = Float.NaN
                if (finalVal != null) {
                    updateGlobalOnlyStyle { it.copy(readerOverlayOpacity = finalVal) }
                }
            }
        },
    )
}

@Composable
internal fun ReaderPageTurnFlowStrip(
    selectedFlow: ReadingFlowMode,
    accentTint: Color,
    glass: ReaderGlassColors,
    enabled: Boolean,
    onSelectFlow: (ReadingFlowMode) -> Unit,
    cardHeight: Dp = 80.dp,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val flowCards = listOf(
            ReadingFlowMode.cover to "覆盖",
            ReadingFlowMode.slide to "平移",
            ReadingFlowMode.curl to "仿真",
            ReadingFlowMode.scroll to "滚动",
        )
        flowCards.forEach { (mode, label) ->
            ReaderPageTurnIllustrationCard(
                mode = mode,
                label = label,
                selected = selectedFlow == mode,
                accentTint = accentTint,
                glass = glass,
                enabled = enabled,
                cardHeight = cardHeight,
                onClick = { onSelectFlow(mode) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ReaderPresetGlyphCard(
    preset: ReaderTypographyPreset,
    selected: Boolean,
    accentTint: Color,
    glass: ReaderGlassColors,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(16.dp)
    val fill = if (selected) glass.solidSelectedFill else glass.solidCard
    val lineColor = if (selected) glass.solidSelectedInk else glass.muted.copy(alpha = 0.72f)
    val labelColor = if (selected) glass.solidSelectedInk else glass.text.copy(alpha = 0.86f)
    @Suppress("UNUSED_EXPRESSION")
    accentTint

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(44.dp)
            .glassPressable(
                onClick = onClick,
                shape = cardShape,
                tier = GlassPressTier.CapsuleItem,
                enabled = enabled,
                haptic = null,
                isDarkSurface = glass.dark,
                contentDescription = "${preset.label}排版预设",
            )
            .clip(cardShape)
            .background(fill)
            .padding(horizontal = 10.dp),
    ) {
        Canvas(modifier = Modifier.size(width = 18.dp, height = 16.dp)) {
            val strokeW = 1.6.dp.toPx()
            val insetX = when (preset) {
                ReaderTypographyPreset.Compact -> 0.5.dp.toPx()
                ReaderTypographyPreset.Standard -> 1.8.dp.toPx()
                ReaderTypographyPreset.Airy -> 3.0.dp.toPx()
            }
            val gapY = when (preset) {
                ReaderTypographyPreset.Compact -> 3.2.dp.toPx()
                ReaderTypographyPreset.Standard -> 4.6.dp.toPx()
                ReaderTypographyPreset.Airy -> 6.0.dp.toPx()
            }
            val midY = size.height * 0.5f
            val ys = floatArrayOf(midY - gapY, midY, midY + gapY)
            ys.forEachIndexed { idx, y ->
                val endX = if (idx == 2) size.width - insetX - 3.5.dp.toPx() else size.width - insetX
                drawLine(
                    color = lineColor,
                    start = Offset(insetX, y),
                    end = Offset(endX.coerceAtLeast(insetX + 3f), y),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = preset.label,
            color = labelColor,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun ReaderPageTurnIllustrationCard(
    mode: ReadingFlowMode,
    label: String,
    selected: Boolean,
    accentTint: Color,
    glass: ReaderGlassColors,
    enabled: Boolean,
    onClick: () -> Unit,
    cardHeight: Dp = 80.dp,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(16.dp)
    val fill = if (selected) glass.solidSelectedFill else glass.solidCard
    val strokeColor = if (selected) glass.solidSelectedInk else glass.muted.copy(alpha = 0.76f)
    val pageFill = if (selected) {
        Color.White.copy(alpha = 0.16f)
    } else {
        if (glass.dark) Color(0xFF2F2F36) else Color(0xFFF6F6F9)
    }
    val backPageFill = if (selected) {
        Color.Black.copy(alpha = 0.18f)
    } else {
        if (glass.dark) Color(0xFF1D1D22) else Color(0xFFEBEBF0)
    }
    val curlFoldColor = if (selected) {
        Color.White.copy(alpha = 0.34f)
    } else {
        if (glass.dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)
    }
    @Suppress("UNUSED_EXPRESSION")
    accentTint

    // One-shot micro-demonstration animation triggered once when this mode becomes selected
    val demoProgress = remember { Animatable(0f) }
    var wasSelected by remember { mutableStateOf(selected) }
    LaunchedEffect(selected) {
        if (selected && !wasSelected) {
            demoProgress.snapTo(0f)
            demoProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            )
            demoProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
            )
        } else if (!selected) {
            demoProgress.snapTo(0f)
        }
        wasSelected = selected
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .height(cardHeight)
            .glassPressable(
                onClick = onClick,
                shape = cardShape,
                tier = GlassPressTier.CapsuleItem,
                enabled = enabled,
                haptic = null,
                isDarkSurface = glass.dark,
                contentDescription = "${label}翻页",
            )
            .clip(cardShape)
            .background(fill)
            .padding(horizontal = 6.dp, vertical = 7.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val t = demoProgress.value
            val strokePx = 1.3.dp.toPx()
            val frameW = (size.width * 0.62f).coerceAtMost(36.dp.toPx())
            val frameH = size.height * 0.86f
            val left = (size.width - frameW) * 0.5f
            val top = (size.height - frameH) * 0.5f
            val r = 4.dp.toPx()

            when (mode) {
                ReadingFlowMode.cover -> {
                    // Underlying stationary page
                    drawRoundRect(
                        color = backPageFill,
                        topLeft = Offset(left + 3.dp.toPx(), top),
                        size = Size(frameW, frameH),
                        cornerRadius = CornerRadius(r, r),
                    )
                    // Top sliding covering sheet
                    val slideX = -t * frameW * 0.42f
                    drawRoundRect(
                        color = pageFill,
                        topLeft = Offset(left + slideX, top),
                        size = Size(frameW * 0.88f, frameH),
                        cornerRadius = CornerRadius(r, r),
                    )
                    drawRoundRect(
                        color = strokeColor,
                        topLeft = Offset(left + slideX, top),
                        size = Size(frameW * 0.88f, frameH),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = strokePx),
                    )
                    // Subtle text lines on top sheet
                    val lx = left + slideX + 4.dp.toPx()
                    drawLine(strokeColor.copy(alpha = 0.55f), Offset(lx, top + frameH * 0.36f), Offset(lx + frameW * 0.52f, top + frameH * 0.36f), strokePx, StrokeCap.Round)
                    drawLine(strokeColor.copy(alpha = 0.40f), Offset(lx, top + frameH * 0.56f), Offset(lx + frameW * 0.38f, top + frameH * 0.56f), strokePx, StrokeCap.Round)
                }

                ReadingFlowMode.slide -> {
                    val gap = 3.dp.toPx()
                    val halfW = frameW * 0.58f
                    val shift = -t * (halfW * 0.48f)
                    val p1Left = left - 3.dp.toPx() + shift
                    val p2Left = p1Left + halfW + gap
                    drawRoundRect(
                        color = pageFill,
                        topLeft = Offset(p1Left, top),
                        size = Size(halfW, frameH),
                        cornerRadius = CornerRadius(r, r),
                    )
                    drawRoundRect(
                        color = strokeColor,
                        topLeft = Offset(p1Left, top),
                        size = Size(halfW, frameH),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = strokePx),
                    )
                    drawRoundRect(
                        color = backPageFill,
                        topLeft = Offset(p2Left, top),
                        size = Size(halfW, frameH),
                        cornerRadius = CornerRadius(r, r),
                    )
                    drawRoundRect(
                        color = strokeColor.copy(alpha = 0.55f),
                        topLeft = Offset(p2Left, top),
                        size = Size(halfW, frameH),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = strokePx),
                    )
                }

                ReadingFlowMode.curl -> {
                    // Page frame with animated curled bottom-right corner
                    drawRoundRect(
                        color = pageFill,
                        topLeft = Offset(left, top),
                        size = Size(frameW, frameH),
                        cornerRadius = CornerRadius(r, r),
                    )
                    drawRoundRect(
                        color = strokeColor,
                        topLeft = Offset(left, top),
                        size = Size(frameW, frameH),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = strokePx),
                    )
                    val curlAmt = (0.30f + 0.28f * t) * minOf(frameW, frameH)
                    val brX = left + frameW
                    val brY = top + frameH
                    val foldPath = Path().apply {
                        moveTo(brX - curlAmt, brY)
                        quadraticTo(brX - curlAmt * 0.85f, brY - curlAmt * 0.85f, brX, brY - curlAmt)
                        lineTo(brX, brY)
                        close()
                    }
                    drawPath(foldPath, color = curlFoldColor)
                    val curlLip = Path().apply {
                        moveTo(brX - curlAmt, brY)
                        quadraticTo(brX - curlAmt * 0.72f, brY - curlAmt * 0.72f, brX, brY - curlAmt)
                    }
                    drawPath(curlLip, color = strokeColor, style = Stroke(width = strokePx, cap = StrokeCap.Round))
                }

                ReadingFlowMode.scroll -> {
                    drawRoundRect(
                        color = pageFill,
                        topLeft = Offset(left, top),
                        size = Size(frameW, frameH),
                        cornerRadius = CornerRadius(r, r),
                    )
                    drawRoundRect(
                        color = strokeColor,
                        topLeft = Offset(left, top),
                        size = Size(frameW, frameH),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = strokePx),
                    )
                    // Vertically scrolling lines inside frame
                    val scrollShift = -t * 7.dp.toPx()
                    val padX = 5.dp.toPx()
                    for (lineIdx in 0..3) {
                        val baseY = top + 8.dp.toPx() + lineIdx * 7.dp.toPx() + scrollShift
                        if (baseY > top + 3.dp.toPx() && baseY < top + frameH - 3.dp.toPx()) {
                            val lineW = if (lineIdx == 3) (frameW - padX * 2f) * 0.65f else (frameW - padX * 2f)
                            drawLine(
                                color = strokeColor.copy(alpha = 0.65f),
                                start = Offset(left + padX, baseY),
                                end = Offset(left + padX + lineW, baseY),
                                strokeWidth = strokePx,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = label,
            color = if (selected) glass.solidSelectedInk else glass.text.copy(alpha = 0.86f),
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}
