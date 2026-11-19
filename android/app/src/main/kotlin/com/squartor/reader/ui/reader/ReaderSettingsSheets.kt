package com.squartor.reader.ui.reader

import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import android.os.SystemClock
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.readerPalettes
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.ios27ContrastBorderColor
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
internal fun ReaderSettingsFloatingPanel(
    style: ReadingStyle,
    palette: AppPalette,
    themeSwatchColor: Color,
    glass: ReaderGlassColors,
    isInteractive: Boolean = true,
    onClosePanel: () -> Unit,
    onUpdateStyle: (ReadingStyle) -> Unit,
) {
    val scrollState = rememberScrollState()
    val latestStyle by rememberUpdatedState(style)
    val latestOnUpdateStyle by rememberUpdatedState(onUpdateStyle)
    val haptic = LocalHapticFeedback.current
    val cardShape = RoundedCornerShape(18.dp)
    val cardBorderColor = ios27ContrastBorderColor(palette = palette)
    val pressHalo = if (glass.dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)

    val fontWeightLabel = remember(style.fontWeightValue) {
        when (style.fontWeightValue) {
            100 -> "极细 (100)"
            200 -> "特细 (200)"
            300 -> "细体 (300)"
            400 -> "常规 (400)"
            500 -> "中等 (500)"
            600 -> "半粗 (600)"
            700 -> "粗体 (700)"
            800 -> "特粗 (800)"
            900 -> "浓黑 (900)"
            else -> "${style.fontWeightValue}"
        }
    }

    val settingsFadeHeightCache = remember { floatArrayOf(-1f) }
    val settingsFadeBrushCache = remember { arrayOfNulls<Brush>(1) }
    val scrollFadeMaskModifier = Modifier
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val h = size.height.coerceAtLeast(1f)
            val topClearPx = 46.dp.toPx()
            val topOpaquePx = 62.dp.toPx()
            val bottomOpaquePx = (h - 14.dp.toPx()).coerceAtLeast(topOpaquePx + 1f)
            val brush = if (
                settingsFadeBrushCache[0] != null &&
                abs(h - settingsFadeHeightCache[0]) <= 0.5f
            ) {
                settingsFadeBrushCache[0]!!
            } else {
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    (topClearPx / h).coerceIn(0f, 1f) to Color.Transparent,
                    (topOpaquePx / h).coerceIn(0f, 1f) to Color.Black,
                    (bottomOpaquePx / h).coerceIn(0f, 1f) to Color.Black,
                    1.0f to Color.Transparent,
                    startY = 0f,
                    endY = h,
                ).also {
                    settingsFadeHeightCache[0] = h
                    settingsFadeBrushCache[0] = it
                }
            }
            drawRect(
                brush = brush,
                blendMode = BlendMode.DstIn,
            )
        }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(28.dp)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(scrollFadeMaskModifier)
                .verticalScroll(scrollState, enabled = isInteractive)
                .padding(start = 14.dp, end = 14.dp, top = 56.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "阅读纸张与日夜主题",
                color = glass.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(glass.innerCard)
                    .border(0.55.dp, cardBorderColor, cardShape)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val paperOptions = listOf(
                        ReaderBackgroundId.paper to "米白",
                        ReaderBackgroundId.green to "护眼",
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
                        val selected = style.readerBackground == bgId
                        val swatchInteraction = remember { MutableInteractionSource() }
                        val swatchShape = RoundedCornerShape(12.dp)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .readerSpringPress(
                                    interactionSource = swatchInteraction,
                                    shape = swatchShape,
                                    haloColor = pressHalo,
                                    targetScale = 1.07f,
                                )
                                .clip(swatchShape)
                                .clickable(
                                    interactionSource = swatchInteraction,
                                    indication = null,
                                ) {
                                    val current = latestStyle
                                    val turnOffAutoNight = glass.dark &&
                                        current.autoNightPaper &&
                                        (bgId == ReaderBackgroundId.paper || bgId == ReaderBackgroundId.green)
                                    val nextStyle = current.copy(
                                        readerBackground = bgId,
                                        autoNightPaper = if (turnOffAutoNight) false else current.autoNightPaper,
                                    )
                                    if (nextStyle != current) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnUpdateStyle(nextStyle)
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (selected) 2.2.dp else 0.8.dp,
                                        color = if (selected) palette.accentText else glass.line,
                                        shape = CircleShape,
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
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }

                ReaderInlineSwitchRow(
                    title = "日夜纸张自动联动",
                    subtitle = "夜间自动将浅色米白纸张切换为静谧暖棕暗底",
                    checked = style.autoNightPaper,
                    palette = palette,
                    glass = glass,
                    onCheckedChange = { checked ->
                        val current = latestStyle
                        if (current.autoNightPaper != checked) {
                            latestOnUpdateStyle(current.copy(autoNightPaper = checked))
                        }
                    },
                )
            }

            Text(
                text = "排版与翻页",
                color = glass.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(glass.innerCard)
                    .border(0.55.dp, cardBorderColor, cardShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "翻页方式",
                        color = glass.muted,
                        fontSize = 13.sp,
                    )
                    ReaderLiquidSegmentedPill(
                        options = listOf(
                            ReadingFlowMode.cover to "覆盖",
                            ReadingFlowMode.slide to "平移",
                            ReadingFlowMode.curl to "仿真",
                            ReadingFlowMode.scroll to "滚动",
                        ),
                        selected = style.readingFlow,
                        onSelect = { mode ->
                            val current = latestStyle
                            if (current.readingFlow != mode) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnUpdateStyle(current.copy(readingFlow = mode))
                            }
                        },
                        palette = palette,
                        glass = glass,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                ReaderSheetSliderRow(
                    label = "字号",
                    valueLabel = "${style.fontSize.roundToInt()}",
                    value = style.fontSize,
                    min = 14f,
                    max = 32f,
                    step = 1f,
                    palette = palette,
                    glass = glass,
                    onValueChange = { next ->
                        val stepped = next.roundToInt().toFloat().coerceIn(14f, 32f)
                        val current = latestStyle
                        if (current.fontSize != stepped) {
                            latestOnUpdateStyle(current.copy(fontSize = stepped))
                        }
                    },
                )

                ReaderSheetSliderRow(
                    label = "字重",
                    valueLabel = fontWeightLabel,
                    value = style.fontWeightValue.toFloat(),
                    min = 100f,
                    max = 900f,
                    step = 100f,
                    palette = palette,
                    glass = glass,
                    onValueChange = { next ->
                        val stepped = ((next / 100f).roundToInt() * 100).coerceIn(100, 900)
                        val current = latestStyle
                        if (current.fontWeightValue != stepped) {
                            latestOnUpdateStyle(current.copy(fontWeightValue = stepped))
                        }
                    },
                )

                ReaderSheetSliderRow(
                    label = "行高",
                    valueLabel = String.format(Locale.US, "%.2f", style.lineHeight),
                    value = style.lineHeight,
                    min = 1.2f,
                    max = 2.6f,
                    step = 0.05f,
                    palette = palette,
                    glass = glass,
                    onValueChange = { next ->
                        val stepped = ((next * 20f).roundToInt() / 20f).coerceIn(1.2f, 2.6f)
                        val current = latestStyle
                        if (abs(current.lineHeight - stepped) > 0.001f) {
                            latestOnUpdateStyle(current.copy(lineHeight = stepped))
                        }
                    },
                )

                ReaderSheetSliderRow(
                    label = "左右边距",
                    valueLabel = "${style.pageMargin.roundToInt()}",
                    value = style.pageMargin,
                    min = 0f,
                    max = 52f,
                    step = 2f,
                    palette = palette,
                    glass = glass,
                    onValueChange = { next ->
                        val stepped = ((next / 2f).roundToInt() * 2).toFloat().coerceIn(0f, 52f)
                        val current = latestStyle
                        if (current.pageMargin != stepped) {
                            latestOnUpdateStyle(current.copy(pageMargin = stepped))
                        }
                    },
                )

                ReaderSheetSliderRow(
                    label = "上下边距",
                    valueLabel = "${style.verticalMargin.roundToInt()}",
                    value = style.verticalMargin,
                    min = 4f,
                    max = 96f,
                    step = 4f,
                    palette = palette,
                    glass = glass,
                    onValueChange = { next ->
                        val stepped = ((next / 4f).roundToInt() * 4).toFloat().coerceIn(4f, 96f)
                        val current = latestStyle
                        if (current.verticalMargin != stepped) {
                            latestOnUpdateStyle(current.copy(verticalMargin = stepped))
                        }
                    },
                )
            }

            Text(
                text = "iOS 27 Liquid Glass 玻璃风格",
                color = glass.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(glass.innerCard)
                    .border(0.55.dp, cardBorderColor, cardShape)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val blurVal = style.glassBlurLevel.coerceIn(0f, 1f)
                ReaderSheetSliderRow(
                    label = "玻璃模糊度",
                    valueLabel = "${(blurVal * 100f).roundToInt()}%",
                    value = blurVal,
                    min = 0f,
                    max = 1f,
                    step = 0.05f,
                    palette = palette,
                    glass = glass,
                    onValueChange = { next ->
                        val stepped = ((next * 20f).roundToInt() / 20f).coerceIn(0f, 1f)
                        val current = latestStyle
                        if (abs(current.glassBlurLevel - stepped) > 0.001f) {
                            latestOnUpdateStyle(current.copy(glassBlurLevel = stepped))
                        }
                    },
                )

                val distortionVal = style.glassDistortionLevel.coerceIn(0f, 1f)
                ReaderSheetSliderRow(
                    label = "玻璃扭曲度",
                    valueLabel = "${(distortionVal * 100f).roundToInt()}%",
                    value = distortionVal,
                    min = 0f,
                    max = 1f,
                    step = 0.05f,
                    palette = palette,
                    glass = glass,
                    onValueChange = { next ->
                        val stepped = ((next * 20f).roundToInt() / 20f).coerceIn(0f, 1f)
                        val current = latestStyle
                        if (abs(current.glassDistortionLevel - stepped) > 0.001f) {
                            latestOnUpdateStyle(current.copy(glassDistortionLevel = stepped))
                        }
                    },
                )
            }

            Text(
                text = "更多细调",
                color = glass.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(glass.innerCard)
                    .border(0.55.dp, cardBorderColor, cardShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                ReaderSheetSliderRow(
                    label = "段距",
                    valueLabel = "${style.paragraphSpacing.roundToInt()}",
                    value = style.paragraphSpacing,
                    min = 0f,
                    max = 30f,
                    step = 2f,
                    palette = palette,
                    glass = glass,
                    onValueChange = { next ->
                        val stepped = ((next / 2f).roundToInt() * 2).toFloat().coerceIn(0f, 30f)
                        val current = latestStyle
                        if (current.paragraphSpacing != stepped) {
                            latestOnUpdateStyle(current.copy(paragraphSpacing = stepped))
                        }
                    },
                )

                ReaderSheetSliderRow(
                    label = "字距",
                    valueLabel = String.format(Locale.US, "%.1f", style.letterSpacing),
                    value = style.letterSpacing,
                    min = 0f,
                    max = 2f,
                    step = 0.1f,
                    palette = palette,
                    glass = glass,
                    onValueChange = { next ->
                        val stepped = ((next * 10f).roundToInt() / 10f).coerceIn(0f, 2f)
                        val current = latestStyle
                        if (abs(current.letterSpacing - stepped) > 0.001f) {
                            latestOnUpdateStyle(current.copy(letterSpacing = stepped))
                        }
                    },
                )

                ReaderInlineSwitchRow(
                    title = "首行缩进",
                    subtitle = "正文段落开头自动缩进两个汉字",
                    checked = style.firstLineIndent,
                    palette = palette,
                    glass = glass,
                    onCheckedChange = { checked ->
                        val current = latestStyle
                        if (current.firstLineIndent != checked) {
                            latestOnUpdateStyle(current.copy(firstLineIndent = checked))
                        }
                    },
                )

                ReaderInlineSwitchRow(
                    title = "反转点击翻页",
                    subtitle = "左右点击翻页区域互换，方便单手握持",
                    checked = style.reverseTapPageTurn,
                    palette = palette,
                    glass = glass,
                    onCheckedChange = { checked ->
                        val current = latestStyle
                        if (current.reverseTapPageTurn != checked) {
                            latestOnUpdateStyle(current.copy(reverseTapPageTurn = checked))
                        }
                    },
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }

        val headerScrimColor = glass.panelSurface
        val headerScrimBrush = remember(glass.dark, headerScrimColor) {
            Brush.verticalGradient(
                0.0f to headerScrimColor.copy(alpha = if (glass.dark) 0.34f else 0.42f),
                0.62f to headerScrimColor.copy(alpha = if (glass.dark) 0.14f else 0.18f),
                1.0f to Color.Transparent,
            )
        }
        val softGlowPaint = remember { AndroidPaint().apply { isAntiAlias = true } }
        val softGlowColor = Color.Black.copy(alpha = if (glass.dark) 0.28f else 0.10f)

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(headerScrimBrush)
                .padding(start = 14.dp, end = 14.dp, top = 11.dp, bottom = 18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
            ) {
                Text(
                    text = "版式与玻璃质感",
                    color = glass.text,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 2.dp),
                )

                val closeInteraction = remember { MutableInteractionSource() }
                val closeFill = if (glass.dark) {
                    Color.White.copy(alpha = 0.16f)
                } else {
                    Color.White.copy(alpha = 0.88f)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .drawBehind {
                            val blurPx = 5.dp.toPx().coerceAtLeast(1f)
                            val r = size.width * 0.5f
                            softGlowPaint.color = softGlowColor.toArgb()
                            softGlowPaint.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                            drawIntoCanvas { canvas ->
                                canvas.nativeCanvas.drawRoundRect(
                                    0f,
                                    1.5.dp.toPx(),
                                    size.width,
                                    size.height + 1.5.dp.toPx(),
                                    r,
                                    r,
                                    softGlowPaint,
                                )
                            }
                        }
                        .readerSpringPress(
                            interactionSource = closeInteraction,
                            shape = CircleShape,
                            haloColor = pressHalo,
                            targetScale = 1.10f,
                        )
                        .vitroFingerSpotlight(
                            shape = CircleShape,
                            accentColor = palette.accentText,
                            isDarkSurface = glass.dark,
                            maxRadiusDp = 38.dp,
                            intensity = 0.95f,
                        )
                        .clip(CircleShape)
                        .background(closeFill)
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = null,
                            onClick = onClosePanel,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = glass.text,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun <T> ReaderLiquidSegmentedPill(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    palette: AppPalette,
    glass: ReaderGlassColors,
    modifier: Modifier = Modifier,
) {
    val count = options.size.coerceAtLeast(1)
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val trackBg = if (glass.dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.055f)
    val pressHalo = if (glass.dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.07f)
    val activePillFill = if (glass.dark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.92f)
    val softGlowPaint = remember { AndroidPaint().apply { isAntiAlias = true } }
    val softGlowColor = Color.Black.copy(alpha = if (glass.dark) 0.24f else 0.09f)

    BoxWithConstraints(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(trackBg)
            .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.76f, stiffness = 460f),
            label = "readerSegmentedIndicatorOffset",
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .drawBehind {
                    val blurPx = 4.5.dp.toPx().coerceAtLeast(1f)
                    val r = size.height * 0.5f
                    softGlowPaint.color = softGlowColor.toArgb()
                    softGlowPaint.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawRoundRect(
                            0f,
                            1.5.dp.toPx(),
                            size.width,
                            size.height + 1.5.dp.toPx(),
                            r,
                            r,
                            softGlowPaint,
                        )
                    }
                }
                .clip(CircleShape)
                .background(activePillFill)
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (glass.dark) 0.14f else 0.45f),
                            0.55f to Color.Transparent,
                            1f to Color.Transparent,
                        ),
                    )
                },
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { (option, label) ->
                val isSelected = option == selected
                val optionInteraction = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .readerSpringPress(
                            interactionSource = optionInteraction,
                            shape = CircleShape,
                            haloColor = pressHalo,
                            targetScale = 1.05f,
                        )
                        .vitroFingerSpotlight(
                            shape = CircleShape,
                            accentColor = palette.accentText,
                            isDarkSurface = glass.dark,
                            maxRadiusDp = 50.dp,
                            intensity = 0.85f,
                        )
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = optionInteraction,
                            indication = null,
                        ) { onSelect(option) },
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) glass.text else glass.muted,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderSheetSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    min: Float,
    max: Float,
    step: Float,
    palette: AppPalette,
    glass: ReaderGlassColors,
    onValueChange: (Float) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val buttonBg = if (glass.dark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.06f)
    val pressHalo = if (glass.dark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.10f)
    val btnShape = RoundedCornerShape(11.dp)
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val decInteraction = remember { MutableInteractionSource() }
    val incInteraction = remember { MutableInteractionSource() }
    val safeStep = step.coerceAtLeast(0.0001f)

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = glass.muted,
                fontSize = 13.sp,
            )
            Text(
                text = valueLabel,
                color = glass.text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .readerSpringPress(
                        interactionSource = decInteraction,
                        shape = btnShape,
                        haloColor = pressHalo,
                        targetScale = 1.08f,
                    )
                    .clip(btnShape)
                    .background(buttonBg)
                    .clickable(
                        interactionSource = decInteraction,
                        indication = null,
                    ) {
                        val stepCount = (((latestValue - min) / safeStep).roundToInt() - 1).coerceAtLeast(0)
                        val next = (min + stepCount * safeStep).coerceIn(min, max)
                        if (abs(next - latestValue) > safeStep * 0.1f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnValueChange(next)
                        }
                    },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "减少",
                    tint = glass.text.copy(alpha = 0.88f),
                    modifier = Modifier.size(17.dp),
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                ReaderLiquidGlassSlider(
                    value = value.coerceIn(min, max),
                    min = min,
                    max = max,
                    step = safeStep,
                    palette = palette,
                    glass = glass,
                    onValueChange = { next ->
                        latestOnValueChange(next.coerceIn(min, max))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .readerSpringPress(
                        interactionSource = incInteraction,
                        shape = btnShape,
                        haloColor = pressHalo,
                        targetScale = 1.08f,
                    )
                    .clip(btnShape)
                    .background(buttonBg)
                    .clickable(
                        interactionSource = incInteraction,
                        indication = null,
                    ) {
                        val totalSteps = ((max - min) / safeStep).roundToInt().coerceAtLeast(1)
                        val stepCount = (((latestValue - min) / safeStep).roundToInt() + 1).coerceIn(0, totalSteps)
                        val next = (min + stepCount * safeStep).coerceIn(min, max)
                        if (abs(next - latestValue) > safeStep * 0.1f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnValueChange(next)
                        }
                    },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "增加",
                    tint = glass.text.copy(alpha = 0.88f),
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun ReaderLiquidGlassSlider(
    value: Float,
    min: Float,
    max: Float,
    step: Float,
    palette: AppPalette,
    glass: ReaderGlassColors,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val safeRange = (max - min).coerceAtLeast(0.0001f)
    val safeStep = step.coerceAtLeast(0.0001f)
    val totalSteps = (safeRange / safeStep).roundToInt().coerceAtLeast(1)
    val currentStep = (((value.coerceIn(min, max) - min) / safeStep).roundToInt()).coerceIn(0, totalSteps)
    val normalizedProgress = ((value.coerceIn(min, max) - min) / safeRange).coerceIn(0f, 1f)

    var sliderWidthPx by remember { mutableFloatStateOf(1f) }
    var isPressed by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var lastHapticMs by remember { mutableLongStateOf(0L) }
    var lastEmittedStep by remember { mutableIntStateOf(currentStep) }
    SideEffect {
        if (!isDragging) {
            lastEmittedStep = currentStep
        }
    }

    val latestWidthPx by rememberUpdatedState(sliderWidthPx)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val trackInsetPx = with(density) { 14.dp.toPx() }
    val rimStroke = remember(density) { Stroke(width = with(density) { 1.dp.toPx() }) }

    val bubbleProgress by animateFloatAsState(
        targetValue = if (isPressed || isDragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 460f),
        label = "sliderLiquidBubble",
    )

    val trackBgColor = if (glass.dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.11f)
    val accentStart = palette.accentText
    val accentEnd = lerpColor(palette.primary, Color.White, if (glass.dark) 0.16f else 0.08f)

    fun emitAtPointerX(pointerX: Float) {
        val usableW = (latestWidthPx - trackInsetPx * 2f).coerceAtLeast(1f)
        val fraction = ((pointerX - trackInsetPx) / usableW).coerceIn(0f, 1f)
        val nextStep = (fraction * totalSteps).roundToInt().coerceIn(0, totalSteps)
        if (nextStep != lastEmittedStep) {
            lastEmittedStep = nextStep
            val quantized = (min + nextStep * safeStep).coerceIn(min, max)
            val now = SystemClock.uptimeMillis()
            if (now - lastHapticMs >= 90L) {
                lastHapticMs = now
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            latestOnValueChange(quantized)
        }
    }

    Box(
        modifier = modifier
            .height(34.dp)
            .onSizeChanged { sliderWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(min, max, safeStep, totalSteps) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dragMode = 0 // 0 = undecided, 1 = slider drag, -1 = yielded to verticalScroll
                    var totalDx = 0f
                    var totalDy = 0f
                    isPressed = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) {
                                val distSq = totalDx * totalDx + totalDy * totalDy
                                if (
                                    dragMode == 0 &&
                                    !change.isConsumed &&
                                    distSq <= touchSlop * touchSlop &&
                                    abs(totalDy) <= touchSlop * 0.85f
                                ) {
                                    change.consume()
                                    emitAtPointerX(change.position.x)
                                } else if (dragMode == 1) {
                                    change.consume()
                                }
                                break
                            }
                            if (change.isConsumed) {
                                dragMode = -1
                                isPressed = false
                                isDragging = false
                                break
                            }
                            val delta = change.positionChange()
                            if (dragMode == 0) {
                                totalDx += delta.x
                                totalDy += delta.y
                                val ax = abs(totalDx)
                                val ay = abs(totalDy)
                                // Strictly yield to verticalScroll when vertical motion exceeds 0.85x horizontal
                                if (ay > touchSlop * 0.65f && ay > ax * 0.85f) {
                                    dragMode = -1
                                    isPressed = false
                                    isDragging = false
                                    break
                                } else if (ax > touchSlop && ax > ay * 1.2f) {
                                    dragMode = 1
                                    isDragging = true
                                    change.consume()
                                    emitAtPointerX(change.position.x)
                                }
                            } else if (dragMode == 1) {
                                change.consume()
                                emitAtPointerX(change.position.x)
                            }
                        }
                    } finally {
                        isPressed = false
                        isDragging = false
                    }
                }
            }
            .drawBehind {
                val barH = 4.dp.toPx()
                val centerY = size.height * 0.5f
                val barTop = centerY - barH * 0.5f
                val usableW = (size.width - trackInsetPx * 2f).coerceAtLeast(1f)
                val barCorner = CornerRadius(barH * 0.5f, barH * 0.5f)

                drawRoundRect(
                    color = trackBgColor,
                    topLeft = Offset(trackInsetPx, barTop),
                    size = Size(usableW, barH),
                    cornerRadius = barCorner,
                )

                val thumbCenterX = trackInsetPx + usableW * normalizedProgress
                val activeW = (thumbCenterX - trackInsetPx).coerceAtLeast(0f)
                if (activeW > 0.5f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(accentStart.copy(alpha = 0.88f), accentEnd),
                            startX = trackInsetPx,
                            endX = (trackInsetPx + activeW).coerceAtLeast(trackInsetPx + 1f),
                        ),
                        topLeft = Offset(trackInsetPx, barTop),
                        size = Size(activeW, barH),
                        cornerRadius = barCorner,
                    )
                }

                val restRadius = 8.dp.toPx()
                val dragRadius = 13.dp.toPx()
                val thumbRadius = restRadius + (dragRadius - restRadius) * bubbleProgress

                if (bubbleProgress > 0.02f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentStart.copy(alpha = 0.25f * bubbleProgress),
                                Color.Transparent,
                            ),
                            center = Offset(thumbCenterX, centerY),
                            radius = thumbRadius * 1.65f,
                        ),
                        radius = thumbRadius * 1.65f,
                        center = Offset(thumbCenterX, centerY),
                    )
                }

                val shadowDy = (1.dp.toPx()) + (1.2.dp.toPx() * bubbleProgress)
                drawCircle(
                    color = Color.Black.copy(alpha = 0.16f + 0.10f * bubbleProgress),
                    radius = thumbRadius,
                    center = Offset(thumbCenterX, centerY + shadowDy),
                )

                val topDroplet = Color.White.copy(alpha = if (glass.dark) 0.96f else 0.99f)
                val bottomDroplet = lerpColor(
                    Color.White.copy(alpha = if (glass.dark) 0.80f else 0.92f),
                    accentStart.copy(alpha = 0.34f),
                    0.50f * bubbleProgress,
                )
                drawCircle(
                    brush = Brush.verticalGradient(
                        colors = listOf(topDroplet, bottomDroplet),
                        startY = centerY - thumbRadius,
                        endY = centerY + thumbRadius,
                    ),
                    radius = thumbRadius,
                    center = Offset(thumbCenterX, centerY),
                )

                val rimAlpha = (0.45f + 0.48f * bubbleProgress).coerceIn(0f, 1f)
                drawCircle(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = rimAlpha),
                            Color.White.copy(alpha = rimAlpha * 0.25f),
                        ),
                        startY = centerY - thumbRadius,
                        endY = centerY + thumbRadius,
                    ),
                    radius = (thumbRadius - rimStroke.width * 0.5f).coerceAtLeast(0.5f),
                    center = Offset(thumbCenterX, centerY),
                    style = rimStroke,
                )
            },
    )
}

@Composable
private fun ReaderInlineSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    palette: AppPalette,
    glass: ReaderGlassColors,
    onCheckedChange: (Boolean) -> Unit,
) {
    val labelInteraction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        // Keep clickable scoped strictly to label text so it never races/double-fires with Ios27GlassToggle
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = labelInteraction,
                    indication = null,
                ) {
                    onCheckedChange(!checked)
                }
                .padding(vertical = 2.dp),
        ) {
            Text(
                text = title,
                color = glass.text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = glass.muted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Ios27GlassToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = palette,
        )
    }
}
