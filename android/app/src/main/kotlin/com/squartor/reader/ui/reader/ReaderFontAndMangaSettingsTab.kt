package com.squartor.reader.ui.reader

import android.graphics.Typeface
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import java.io.File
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
        enter = expandVertically(
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            expandFrom = Alignment.Top,
        ) + fadeIn(tween(durationMillis = 160, easing = FastOutSlowInEasing)),
        exit = shrinkVertically(
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            shrinkTowards = Alignment.Top,
        ) + fadeOut(tween(durationMillis = 130, easing = FastOutSlowInEasing)),
    ) {
        val stripBg = if (glass.dark) {
            accentTint.copy(alpha = 0.11f)
        } else {
            accentTint.copy(alpha = 0.08f)
        }
        val actionNeutralFill = if (glass.dark) {
            Color.White.copy(alpha = 0.09f)
        } else {
            Color.White.copy(alpha = 0.72f)
        }
        val actionAccentFill = if (glass.dark) {
            accentTint.copy(alpha = 0.22f)
        } else {
            accentTint.copy(alpha = 0.14f)
        }
        val bannerCloseFill = if (glass.dark) {
            Color.White.copy(alpha = 0.08f)
        } else {
            Color.Black.copy(alpha = 0.05f)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(14.dp))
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
                    color = if (diffCount > 0) accentTint else glass.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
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
                        imageVector = Icons.Rounded.Close,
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
                        color = accentTint,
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
internal fun ReaderSettingsFontAndMangaTab(
    isMangaMode: Boolean,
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
    updateOverridableStyle: ((ReadingStyle) -> ReadingStyle) -> Unit,
    updateTypographyDraft: ((ReaderTypographyDragDraft) -> ReaderTypographyDragDraft) -> Unit,
    setDraggingControl: (ReaderLensControlId, Boolean) -> Unit,
    updateGlobalOnlyStyle: ((ReadingStyle) -> ReadingStyle) -> Unit,
) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val latestEffectiveStyle by rememberUpdatedState(effectiveStyle)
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
            .padding(top = 1.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (isMangaMode) {
            // Manga P2-1/2/3 Controls: AGSL Anime4K Enhance + Liquid Glass Loupe + RTL + Dual-Page Spread
            val enhancePreset = MangaEnhancePreset.fromStorageKey(globalStyle.mangaEnhancePreset)
            val cardBg = if (glass.dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.04f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(cardBg)
                    .padding(horizontal = 11.dp, vertical = 8.dp),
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
                        text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            "Anime4K 实时线条锐化"
                        } else {
                            "仅 Android 13+ 支持"
                        },
                        color = glass.muted,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                }
                ReaderLiquidSegmentedPill(
                    options = listOf(
                        MangaEnhancePreset.Off to "关",
                        MangaEnhancePreset.Subtle to "轻柔",
                        MangaEnhancePreset.Standard to "标准",
                        MangaEnhancePreset.Crisp to "锐利",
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

            ReaderCompactSwitchPill(
                title = "日漫右翻 (RTL)",
                subtitle = "左侧点击与右滑进入下一页，贴合日漫习惯",
                checked = globalStyle.mangaRtlEnabled,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                onCheckedChange = { checked ->
                    updateGlobalOnlyStyle { it.copy(mangaRtlEnabled = checked) }
                },
            )

            ReaderCompactSwitchPill(
                title = "横屏智能双页",
                subtitle = "横屏自动拼接双页，跨页大图与封面保持单页",
                checked = globalStyle.mangaDoublePageLandscape,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                onCheckedChange = { checked ->
                    updateGlobalOnlyStyle { it.copy(mangaDoublePageLandscape = checked) }
                },
            )
        } else {
            // 0.1 Horizontal scrollable font strip (each font renders in its own typeface + [+导入])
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

            // 0.2 Font Size slider (Fixed-page snapshot preview during drag, zero re-pagination until lift)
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

            // 0.3 Font Weight slider (Fixed-page snapshot preview during drag, zero re-pagination until lift)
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
        }

        // 0.4 Paper Swatches + Auto Night Paper Linkage
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = ghostOthersAlpha },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val paperOptions = listOf(
                    ReaderBackgroundId.paper to "米白",
                    ReaderBackgroundId.green to "纯白",
                    ReaderBackgroundId.warm to "暖棕",
                    ReaderBackgroundId.black to "纯黑",
                    ReaderBackgroundId.theme to "主题",
                )
                paperOptions.forEach { (bgId, bgLabel) ->
                    val swatchColor = if (bgId == ReaderBackgroundId.theme) {
                        themeSwatchColor
                    } else {
                        readerPalettes[bgId]?.background ?: glass.innerCard
                    }
                    val selected = effectiveStyle.readerBackground == bgId
                    val swatchShape = RoundedCornerShape(12.dp)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .glassPressable(
                                onClick = {
                                    val turnOffAutoNight = (glass.dark || !palette.isLight) &&
                                        latestEffectiveStyle.autoNightPaper &&
                                        (bgId == ReaderBackgroundId.paper || bgId == ReaderBackgroundId.green)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    updateOverridableStyle { cur ->
                                        cur.copy(
                                            readerBackground = bgId,
                                            autoNightPaper = if (turnOffAutoNight) false else cur.autoNightPaper,
                                        )
                                    }
                                },
                                shape = swatchShape,
                                tier = GlassPressTier.CapsuleItem,
                                enabled = isInteractive,
                                haptic = null,
                                isDarkSurface = glass.dark,
                                contentDescription = bgLabel,
                            )
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .then(
                                    if (selected) {
                                        Modifier.border(
                                            width = 2.2.dp,
                                            color = accentTint,
                                            shape = CircleShape,
                                        )
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            if (selected) {
                                val checkTint = if (swatchColor.luminance() < 0.5f) Color.White else Color(0xFF1D1D1F)
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = checkTint,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                        Text(
                            text = bgLabel,
                            color = if (selected) glass.text else glass.muted,
                            fontSize = 10.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }

            ReaderCompactSwitchPill(
                title = "日夜纸张自动联动",
                subtitle = "夜间自动切换为暖棕或纯黑纸张",
                checked = effectiveStyle.autoNightPaper,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                onCheckedChange = { checked ->
                    updateOverridableStyle { it.copy(autoNightPaper = checked) }
                },
            )

            // Novel-only P2-4: Offline Lossless TC <-> SC Script Converter
            if (!isMangaMode) {
                val activeScriptMode = ChineseScriptConversionMode.fromStorageKey(globalStyle.chineseScriptMode)
                val scriptCardBg = if (glass.dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.04f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(scriptCardBg)
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "繁简转换",
                            color = glass.text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                        Text(
                            text = "词级无损互转 · 保留标注位置",
                            color = glass.muted,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                        )
                    }
                    ReaderLiquidSegmentedPill(
                        options = listOf(
                            ChineseScriptConversionMode.Original to "原文",
                            ChineseScriptConversionMode.ToSimplified to "简体",
                            ChineseScriptConversionMode.ToTraditional to "繁体",
                        ),
                        selected = activeScriptMode,
                        onSelect = { mode ->
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            updateGlobalOnlyStyle { it.copy(chineseScriptMode = mode.storageKey) }
                        },
                        palette = palette,
                        glass = glass,
                        enabled = isInteractive,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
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
    val pillBg = if (glass.dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.045f)
    val selectedBg = if (glass.dark) accentTint.copy(alpha = 0.22f) else accentTint.copy(alpha = 0.14f)
    val importBg = if (glass.dark) Color.White.copy(alpha = 0.11f) else Color.White.copy(alpha = 0.70f)
    val chipShape = RoundedCornerShape(12.dp)

    LazyRow(
        modifier = modifier.height(38.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 1.dp),
    ) {
        item(key = "font_system_default") {
            val selected = activeFontPath.isNullOrBlank()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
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
                    .background(if (selected) selectedBg else pillBg)
                    .padding(horizontal = 13.dp),
            ) {
                Text(
                    text = "系统默认",
                    color = if (selected) accentTint else glass.text.copy(alpha = 0.86f),
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }

        items(importedFonts, key = { it.path }) { font ->
            val selected = activeFontPath == font.path
            val previewFamily = remember(font.path) {
                runCatching {
                    val file = File(font.path)
                    if (file.exists() && file.canRead()) {
                        FontFamily(Typeface.createFromFile(file))
                    } else {
                        FontFamily.Default
                    }
                }.getOrDefault(FontFamily.Default)
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(34.dp)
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
                    .background(if (selected) selectedBg else pillBg)
                    .padding(horizontal = 13.dp),
            ) {
                Text(
                    text = font.name,
                    color = if (selected) accentTint else glass.text.copy(alpha = 0.88f),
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
                        .padding(horizontal = 11.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = accentTint,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "导入",
                        color = accentTint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
