package com.squartor.reader.ui.reader

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.data.ChineseScriptConversionMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.JapaneseTextDisplayMode
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.Ios27PrecisionSlider
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.glassPressable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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

        // 2. Font Weight slider (moved here so all 5 precision typography sliders sit cleanly together)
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 1.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (isMangaMode) {
            ReaderSettingsSectionHeader(title = "背景与外观", glass = glass)
            ReaderPaperSwatchesRow(
                effectiveStyle = effectiveStyle,
                palette = palette,
                themeSwatchColor = themeSwatchColor,
                accentTint = accentTint,
                glass = glass,
                isInteractive = isInteractive,
                updateOverridableStyle = updateOverridableStyle,
            )
            ReaderMiniToggleChip(
                title = "日夜纸张自动联动",
                checked = effectiveStyle.autoNightPaper,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                onCheckedChange = { checked ->
                    updateOverridableStyle { it.copy(autoNightPaper = checked) }
                },
                modifier = Modifier.fillMaxWidth(),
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
        } else {
            ReaderSettingsSectionHeader(title = "文本与语言", glass = glass)
            val activeScriptMode = ChineseScriptConversionMode.fromStorageKey(globalStyle.chineseScriptMode)
            ReaderInlineSegmentedRow(
                title = "繁简转换",
                options = listOf(
                    ChineseScriptConversionMode.Original to "原文",
                    ChineseScriptConversionMode.ToSimplified to "简体",
                    ChineseScriptConversionMode.ToTraditional to "繁体",
                ),
                selected = activeScriptMode,
                accentTint = accentTint,
                glass = glass,
                enabled = isInteractive,
                onSelect = { mode ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    updateGlobalOnlyStyle { it.copy(chineseScriptMode = mode.storageKey) }
                },
            )
            ReaderInlineSegmentedRow(
                title = "双语日文",
                options = JapaneseTextDisplayMode.entries.map { it to it.label },
                selected = effectiveStyle.japaneseTextDisplayMode,
                accentTint = accentTint,
                glass = glass,
                enabled = isInteractive,
                onSelect = { mode ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    updateOverridableStyle { it.withJapaneseTextDisplayMode(mode) }
                },
            )

            Spacer(modifier = Modifier.height(2.dp))
            ReaderSettingsSectionHeader(title = "翻页操控", glass = glass)
        }

        // Tap page turn + spring-collapsed reverse tap
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ReaderCompactSwitchPill(
                title = "点击翻页",
                subtitle = "轻点屏幕左右两侧快速翻页",
                checked = globalStyle.tapPageTurnEnabled,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                onCheckedChange = { checked ->
                    updateGlobalOnlyStyle { it.copy(tapPageTurnEnabled = checked) }
                },
            )

            AnimatedVisibility(
                visible = globalStyle.tapPageTurnEnabled,
                enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
            ) {
                ReaderCompactSwitchPill(
                    title = "反转点击翻页",
                    subtitle = if (effectiveStyle.verticalWriting || (isMangaMode && globalStyle.mangaRtlEnabled)) {
                        "当前已启用右起左翻，开启此项将再次互换左右区"
                    } else {
                        "左右翻页区域互换，方便单手握持"
                    },
                    checked = globalStyle.reverseTapPageTurn,
                    palette = palette,
                    glass = glass,
                    enabled = isInteractive,
                    indented = false,
                    onCheckedChange = { checked ->
                        updateGlobalOnlyStyle { it.copy(reverseTapPageTurn = checked) }
                    },
                )
            }
        }

        // Volume key page turn + spring-collapsed reverse volume key
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ReaderCompactSwitchPill(
                title = "音量键翻页",
                subtitle = "使用手机音量加/减键翻页",
                checked = globalStyle.volumeKeyPageTurn,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                onCheckedChange = { checked ->
                    updateGlobalOnlyStyle { it.copy(volumeKeyPageTurn = checked) }
                },
            )

            AnimatedVisibility(
                visible = globalStyle.volumeKeyPageTurn,
                enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
            ) {
                ReaderCompactSwitchPill(
                    title = "反转音量键方向",
                    subtitle = "音量+设为下一页、音量-设为上一页",
                    checked = globalStyle.reverseVolumeKeyPageTurn,
                    palette = palette,
                    glass = glass,
                    enabled = isInteractive,
                    indented = false,
                    onCheckedChange = { checked ->
                        updateGlobalOnlyStyle { it.copy(reverseVolumeKeyPageTurn = checked) }
                    },
                )
            }
        }

        if (!isMangaMode) {
            Spacer(modifier = Modifier.height(2.dp))
            ReaderSettingsSectionHeader(title = "阅读环境", glass = glass)
        }

        ReaderMiniToggleChip(
            title = "阅读时屏幕常亮",
            checked = globalStyle.keepScreenOn,
            palette = palette,
            glass = glass,
            enabled = isInteractive,
            onCheckedChange = { checked ->
                updateGlobalOnlyStyle { it.copy(keepScreenOn = checked) }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (!isMangaMode) {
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
    powerSave: Boolean,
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
                powerSave = powerSave,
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
    val cardShape = RoundedCornerShape(14.dp)
    val fill = when {
        selected && glass.dark -> accentTint.copy(alpha = 0.22f)
        selected -> accentTint.copy(alpha = 0.14f)
        glass.dark -> Color.White.copy(alpha = 0.075f)
        else -> Color.Black.copy(alpha = 0.045f)
    }
    val lineColor = if (selected) accentTint else glass.muted.copy(alpha = 0.72f)
    val labelColor = if (selected) accentTint else glass.text.copy(alpha = 0.86f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(42.dp)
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
    powerSave: Boolean,
    onClick: () -> Unit,
    cardHeight: Dp = 80.dp,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(16.dp)
    val fill = when {
        selected && glass.dark -> accentTint.copy(alpha = 0.22f)
        selected -> accentTint.copy(alpha = 0.14f)
        glass.dark -> Color.White.copy(alpha = 0.075f)
        else -> Color.Black.copy(alpha = 0.045f)
    }
    val strokeColor = if (selected) accentTint else glass.muted.copy(alpha = 0.72f)
    val pageFill = if (glass.dark) Color.White.copy(alpha = if (selected) 0.14f else 0.07f) else Color.White.copy(alpha = if (selected) 0.88f else 0.65f)
    val backPageFill = if (glass.dark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.05f)

    // One-shot micro-demonstration animation triggered once when this mode becomes selected
    val demoProgress = remember { Animatable(0f) }
    var wasSelected by remember { mutableStateOf(selected) }
    LaunchedEffect(selected, powerSave) {
        if (selected && !wasSelected && !powerSave) {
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
                    drawPath(foldPath, color = accentTint.copy(alpha = if (selected) 0.34f else 0.16f))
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
            color = if (selected) accentTint else glass.text.copy(alpha = 0.86f),
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
internal fun <T> ReaderInlineSegmentedRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    accentTint: Color,
    glass: ReaderGlassColors,
    enabled: Boolean,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (glass.dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.04f)
    val trackBg = if (glass.dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.055f)
    val selectedFill = if (glass.dark) accentTint.copy(alpha = 0.24f) else accentTint.copy(alpha = 0.14f)
    val shape = RoundedCornerShape(14.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(bg)
            .padding(start = 11.dp, end = 6.dp),
    ) {
        Text(
            text = title,
            color = glass.text.copy(alpha = 0.90f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(trackBg)
                .padding(2.dp),
        ) {
            options.forEach { (value, label) ->
                val isSelected = selected == value
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) selectedFill else Color.Transparent)
                        .glassPressable(
                            onClick = { onSelect(value) },
                            shape = RoundedCornerShape(8.dp),
                            tier = GlassPressTier.CapsuleItem,
                            enabled = enabled,
                            haptic = null,
                            isDarkSurface = glass.dark,
                            contentDescription = "$title：$label",
                        )
                        .padding(horizontal = 10.dp),
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) accentTint else glass.text.copy(alpha = 0.72f),
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReaderMiniToggleChip(
    title: String,
    checked: Boolean,
    palette: AppPalette,
    glass: ReaderGlassColors,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (glass.dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.04f)
    val shape = RoundedCornerShape(14.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .height(42.dp)
            .clip(shape)
            .background(bg)
            .padding(start = 11.dp, end = 8.dp),
    ) {
        Text(
            text = title,
            color = glass.text.copy(alpha = 0.90f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .glassPressable(
                    onClick = { onCheckedChange(!checked) },
                    shape = RoundedCornerShape(8.dp),
                    tier = GlassPressTier.Row,
                    enabled = enabled,
                    haptic = HapticFeedbackType.TextHandleMove,
                    isDarkSurface = glass.dark,
                    contentDescription = title,
                )
                .padding(vertical = 4.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Ios27GlassToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = palette,
            enabled = enabled,
            isDarkOverride = glass.dark,
        )
    }
}

@Composable
internal fun ReaderCompactSwitchPill(
    title: String,
    subtitle: String,
    checked: Boolean,
    palette: AppPalette,
    glass: ReaderGlassColors,
    enabled: Boolean = true,
    indented: Boolean = false,
    onCheckedChange: (Boolean) -> Unit,
) {
    val bg = if (indented) {
        if (glass.dark) Color.White.copy(alpha = 0.045f) else Color.Black.copy(alpha = 0.025f)
    } else {
        if (glass.dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.04f)
    }
    val shape = RoundedCornerShape(14.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (indented) 10.dp else 0.dp)
            .clip(shape)
            .background(bg)
            .padding(horizontal = 11.dp, vertical = 7.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .glassPressable(
                    onClick = { onCheckedChange(!checked) },
                    shape = RoundedCornerShape(10.dp),
                    tier = GlassPressTier.Row,
                    enabled = enabled,
                    haptic = HapticFeedbackType.TextHandleMove,
                    isDarkSurface = glass.dark,
                    contentDescription = title,
                )
                .padding(vertical = 1.dp),
        ) {
            Text(
                text = title,
                color = glass.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                color = glass.muted,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Ios27GlassToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = palette,
            enabled = enabled,
            isDarkOverride = glass.dark,
        )
    }
}

@Composable
internal fun ReaderSheetSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    min: Float,
    max: Float,
    step: Float,
    palette: AppPalette,
    glass: ReaderGlassColors,
    enabled: Boolean = true,
    isActivelyDragging: Boolean = false,
    continuousWhileDragging: Boolean = false,
    onDragActiveChanged: ((Boolean) -> Unit)? = null,
    onDragValueChange: ((Float) -> Unit)? = null,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnDragValueChange by rememberUpdatedState(onDragValueChange)
    val latestOnDragActiveChanged by rememberUpdatedState(onDragActiveChanged)
    var dragInProgress by remember { mutableStateOf(false) }
    LaunchedEffect(isActivelyDragging, enabled) {
        if ((!isActivelyDragging || !enabled) && dragInProgress) {
            dragInProgress = false
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (dragInProgress) {
                dragInProgress = false
                latestOnDragActiveChanged?.invoke(false)
            }
        }
    }

    var sliderPulseToken by remember { mutableIntStateOf(0) }
    var endpointBounceToken by remember { mutableIntStateOf(0) }
    var endpointBounceDirection by remember { mutableIntStateOf(0) }
    var repeatHitEndpoint by remember { mutableStateOf(false) }

    val safeStep = step.coerceAtLeast(0.0001f)
    val totalSteps = ((max - min) / safeStep).roundToInt().coerceAtLeast(1)

    fun triggerDoubleEndpointHaptic() {
        scope.launch {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            delay(65L)
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    fun stepDelta(delta: Int, isRepeat: Boolean) {
        val currentStepIdx = ((latestValue - min) / safeStep).roundToInt().coerceIn(0, totalSteps)
        val nextStepIdx = (currentStepIdx + delta).coerceIn(0, totalSteps)
        val next = (min + nextStepIdx * safeStep).coerceIn(min, max)
        if (abs(next - latestValue) > safeStep * 0.1f) {
            repeatHitEndpoint = false
            if (isRepeat && Build.VERSION.SDK_INT >= 34) {
                view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
            } else {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            sliderPulseToken++
            latestOnValueChange(next)
        } else {
            // Hit min or max boundary: 4.dp slider thumb rubber-band squeeze + double short haptic
            if (!isRepeat || !repeatHitEndpoint) {
                repeatHitEndpoint = true
                endpointBounceDirection = if (delta < 0) -1 else 1
                endpointBounceToken++
                triggerDoubleEndpointHaptic()
            }
        }
    }

    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val beadFill = when {
        glass.dark -> Color.White.copy(alpha = 0.11f)
        !surfaceMaterial.usesRealtimeBackdrop -> Color.Black.copy(alpha = 0.06f)
        else -> Color.White.copy(alpha = 0.72f)
    }
    // During live drag preview, hide flanking -/+ stepper buttons cleanly and leave zero backdrop box
    // behind the slider so the reading text underneath stays 100% crisp and unobstructed.
    val stepperAlpha by animateFloatAsState(
        targetValue = if (isActivelyDragging) 0f else 1f,
        animationSpec = tween(durationMillis = if (isActivelyDragging) 90 else 150, easing = FastOutSlowInEasing),
        label = "readerSliderStepperAlpha",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
                .graphicsLayer { alpha = stepperAlpha },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = glass.text.copy(alpha = 0.90f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
            // tnum directional odometer numeric readout (140ms)
            AnimatedContent(
                targetState = Pair(value, valueLabel),
                transitionSpec = {
                    val increasing = targetState.first >= initialState.first
                    val enterOffset: (Int) -> Int = { h ->
                        if (increasing) (h * 0.65f).roundToInt() else -(h * 0.65f).roundToInt()
                    }
                    val exitOffset: (Int) -> Int = { h ->
                        if (increasing) -(h * 0.65f).roundToInt() else (h * 0.65f).roundToInt()
                    }
                    (slideInVertically(
                        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                        initialOffsetY = enterOffset,
                    ) + fadeIn(animationSpec = tween(durationMillis = 110)))
                        .togetherWith(
                            slideOutVertically(
                                animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                                targetOffsetY = exitOffset,
                            ) + fadeOut(animationSpec = tween(durationMillis = 90)),
                        ) using SizeTransform(clip = true)
                },
                contentKey = { it.second },
                label = "readerSliderOdometer",
            ) { (_, displayLabel) ->
                Text(
                    text = displayLabel,
                    color = glass.muted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .zIndex(if (isActivelyDragging) 0f else 1f)
                    .graphicsLayer { alpha = stepperAlpha },
            ) {
                ReaderStepperGlassBead(
                    icon = Icons.Rounded.Remove,
                    contentDescription = "减少$label",
                    beadFill = beadFill,
                    iconTint = glass.text.copy(alpha = 0.78f),
                    isDark = glass.dark,
                    enabled = enabled && !isActivelyDragging,
                    onTap = {
                        repeatHitEndpoint = false
                        stepDelta(-1, isRepeat = false)
                    },
                    onRepeatStart = { repeatHitEndpoint = false },
                    onRepeatStep = { stepDelta(-1, isRepeat = true) },
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .zIndex(if (isActivelyDragging) 1f else 0f),
            ) {
                ReaderLiquidGlassSlider(
                    value = value.coerceIn(min, max),
                    min = min,
                    max = max,
                    step = safeStep,
                    continuousWhileDragging = continuousWhileDragging,
                    onDragStart = {
                        if (enabled) {
                            dragInProgress = true
                            latestOnDragActiveChanged?.invoke(true)
                        }
                    },
                    pulseToken = sliderPulseToken,
                    endpointBounceToken = endpointBounceToken,
                    endpointBounceDirection = endpointBounceDirection,
                    palette = palette,
                    glass = glass,
                    onValueChange = { next ->
                        val clamped = next.coerceIn(min, max)
                        if (dragInProgress && latestOnDragValueChange != null) {
                            latestOnDragValueChange?.invoke(clamped)
                        } else {
                            latestOnValueChange(clamped)
                        }
                    },
                    onValueChangeFinished = {
                        if (dragInProgress) {
                            dragInProgress = false
                            latestOnDragActiveChanged?.invoke(false)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            // Reclaim 6.dp per side from Ios27PrecisionSlider's internal thumb padding so
                            // the effective track widens by +36.dp while keeping 5.dp clearance from the beads.
                            val extraSidePx = 6.dp.roundToPx()
                            val extraTotalPx = extraSidePx * 2
                            val expandedMinW = if (constraints.hasBoundedWidth) {
                                (constraints.minWidth + extraTotalPx).coerceAtLeast(0)
                            } else {
                                constraints.minWidth
                            }
                            val expandedMaxW = if (constraints.hasBoundedWidth) {
                                (constraints.maxWidth + extraTotalPx).coerceAtLeast(expandedMinW)
                            } else {
                                constraints.maxWidth
                            }
                            val placeable = measurable.measure(
                                constraints.copy(minWidth = expandedMinW, maxWidth = expandedMaxW),
                            )
                            val reportedW = if (constraints.hasBoundedWidth) {
                                constraints.maxWidth
                            } else {
                                (placeable.width - extraTotalPx).coerceAtLeast(0)
                            }
                            layout(reportedW, placeable.height) {
                                placeable.placeRelative(x = -extraSidePx, y = 0)
                            }
                        },
                )
            }

            Box(
                modifier = Modifier
                    .zIndex(if (isActivelyDragging) 0f else 1f)
                    .graphicsLayer { alpha = stepperAlpha },
            ) {
                ReaderStepperGlassBead(
                    icon = Icons.Rounded.Add,
                    contentDescription = "增加$label",
                    beadFill = beadFill,
                    iconTint = glass.text.copy(alpha = 0.78f),
                    isDark = glass.dark,
                    enabled = enabled && !isActivelyDragging,
                    onTap = {
                        repeatHitEndpoint = false
                        stepDelta(1, isRepeat = false)
                    },
                    onRepeatStart = { repeatHitEndpoint = false },
                    onRepeatStep = { stepDelta(1, isRepeat = true) },
                )
            }
        }
    }
}

/**
 * Compact 30.dp visual glass bead inside a 34×38.dp hit container with crisp bookmark-style
 * `1.0f -> 1.20f -> 1.0f` spring pop bounce on tap (`dampingRatio = 0.52f, stiffness = 520f`)
 * and 400ms accelerating long-press repeat (`90ms -> 45ms`).
 */

@Composable
private fun ReaderStepperGlassBead(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    beadFill: Color,
    iconTint: Color,
    isDark: Boolean,
    enabled: Boolean,
    onTap: () -> Unit,
    onPressChanged: (Boolean) -> Unit = {},
    onRepeatStart: () -> Unit,
    onRepeatStep: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val powerSave = LocalPowerSaveMode.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnPressChanged by rememberUpdatedState(onPressChanged)
    val latestOnRepeatStart by rememberUpdatedState(onRepeatStart)
    val latestOnRepeatStep by rememberUpdatedState(onRepeatStep)

    var isPressed by remember { mutableStateOf(false) }
    var popPulseSeq by remember { mutableIntStateOf(0) }
    var popActive by remember { mutableStateOf(false) }
    val haloAlpha = remember { Animatable(0f) }

    LaunchedEffect(enabled) {
        if (!enabled) {
            isPressed = false
            popActive = false
            latestOnPressChanged(false)
            haloAlpha.snapTo(0f)
        }
    }

    LaunchedEffect(popPulseSeq, powerSave) {
        if (popPulseSeq > 0 && !powerSave) {
            popActive = true
            delay(110L)
            popActive = false
        } else {
            popActive = false
        }
    }

    val targetBeadScale = when {
        popActive -> 1.20f
        isPressed -> 0.92f
        else -> 1f
    }
    val beadScale by animateFloatAsState(
        targetValue = targetBeadScale,
        animationSpec = if (isPressed && !popActive) {
            tween(durationMillis = 55)
        } else {
            spring(dampingRatio = 0.52f, stiffness = 520f)
        },
        label = "readerStepperPopBounce",
    )
    val haloColor = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = 34.dp, height = 38.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                this.contentDescription = contentDescription
                onClick(label = contentDescription) {
                    if (!latestEnabled) return@onClick false
                    popPulseSeq++
                    latestOnTap()
                    true
                }
            }
            .pointerInput(enabled, touchSlop, powerSave) {
                if (!enabled) return@pointerInput
                val cancelSlop = maxOf(touchSlop * 1.15f, 12.dp.toPx())
                var repeatJob: Job? = null
                var haloJob: Job? = null

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    if (!latestEnabled) return@awaitEachGesture
                    val startPos = down.position
                    var pointerId = down.id
                    var committed = false
                    var cancelled = false
                    var didLongPressRepeat = false

                    isPressed = true
                    latestOnPressChanged(true)
                    haloJob?.cancel()
                    haloJob = scope.launch {
                        if (powerSave) {
                            haloAlpha.snapTo(1f)
                        } else {
                            haloAlpha.animateTo(1f, tween(durationMillis = 40))
                        }
                    }

                    repeatJob?.cancel()
                    repeatJob = scope.launch {
                        delay(400L)
                        if (!isActive || !latestEnabled) return@launch
                        didLongPressRepeat = true
                        latestOnRepeatStart()
                        var stepIdx = 0
                        while (isActive && latestEnabled) {
                            latestOnRepeatStep()
                            val frac = (stepIdx / 8f).coerceIn(0f, 1f)
                            val waitMs = (90f - 45f * frac).roundToInt().toLong().coerceAtLeast(45L)
                            stepIdx++
                            delay(waitMs)
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                            if (change == null) {
                                cancelled = true
                                break
                            }
                            pointerId = change.id
                            if (change.isConsumed) {
                                cancelled = true
                                break
                            }
                            if (!change.pressed) {
                                committed = true
                                break
                            }
                            if (hypot(change.position.x - startPos.x, change.position.y - startPos.y) > cancelSlop) {
                                cancelled = true
                                break
                            }
                        }
                    } finally {
                        repeatJob?.cancel()
                        repeatJob = null
                        isPressed = false
                        latestOnPressChanged(false)
                        haloJob?.cancel()
                        haloJob = scope.launch {
                            if (powerSave) {
                                haloAlpha.snapTo(0f)
                            } else {
                                haloAlpha.animateTo(0f, tween(durationMillis = 160))
                            }
                        }
                    }

                    if (committed && !cancelled && latestEnabled) {
                        popPulseSeq++
                        if (!didLongPressRepeat) {
                            latestOnTap()
                        }
                    }
                }
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .graphicsLayer {
                    scaleX = beadScale
                    scaleY = beadScale
                }
                .clip(CircleShape)
                .background(beadFill, CircleShape)
                .drawBehind {
                    val ha = haloAlpha.value
                    if (ha > 0.005f) {
                        drawCircle(color = haloColor.copy(alpha = haloColor.alpha * ha))
                    }
                },
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun ReaderLiquidGlassSlider(
    value: Float,
    min: Float,
    max: Float,
    step: Float,
    continuousWhileDragging: Boolean = false,
    onDragStart: (() -> Unit)? = null,
    pulseToken: Int = 0,
    endpointBounceToken: Int = 0,
    endpointBounceDirection: Int = 0,
    palette: AppPalette,
    glass: ReaderGlassColors,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Ios27PrecisionSlider(
        value = value.coerceIn(min, max),
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        palette = palette,
        valueRange = min..max,
        accentColor = if (glass.dark) lerpColor(palette.primary, Color.White, 0.16f) else palette.accentText,
        step = step,
        hapticOnStep = true,
        continuousWhileDragging = continuousWhileDragging,
        onDragStart = onDragStart,
        isDarkOverride = glass.dark,
        pulseToken = pulseToken,
        endpointBounceToken = endpointBounceToken,
        endpointBounceDirection = endpointBounceDirection,
        modifier = modifier,
    )
}
