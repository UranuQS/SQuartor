package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassDraggableCircleButton
import com.squartor.reader.ui.glass.LocalAppBrightnessMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.appleOpticalTracking
import com.squartor.reader.ui.glass.computeLightColorWashPalette
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.washLegibleTextShadow
import com.squartor.reader.ui.glass.vitroInteractiveCard
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.glassSceneEffectContainer

@Composable
internal fun ReadingNowTopBarOverlay(
    scrollState: androidx.compose.foundation.ScrollState,
    collapseThresholdPx: Float,
    isCompactScroll: Boolean,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    accentColor: Color,
    heroBook: BookEntry?,
    readingCount: Int,
    buttonRevealProgress: Float,
    leftPillHidden: Boolean,
    leftPillVisibilityProvider: () -> Float,
    onLeftAnchorBounds: (Rect) -> Unit,
    onToggleStyleSheet: () -> Unit,
    onToggleBrightness: (Offset) -> Unit,
) {
    val isCollapsed by remember(scrollState, collapseThresholdPx, isCompactScroll) {
        androidx.compose.runtime.derivedStateOf {
            isCompactScroll || scrollState.value > collapseThresholdPx * 0.72f
        }
    }
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    if (sharedTopChromeHost != null) {
        val badgeText = heroBook?.let { it.shelfName?.takeIf { name -> name.isNotBlank() } ?: "默认书架" }
            ?: if (readingCount > 0) "$readingCount 本在读" else null
        androidx.compose.runtime.SideEffect {
            sharedTopChromeHost.tab0AccentColor = accentColor
            sharedTopChromeHost.tab0BadgeText = badgeText
            sharedTopChromeHost.tab0Collapsed = isCollapsed
            sharedTopChromeHost.tab0ButtonRevealProgress = buttonRevealProgress
            sharedTopChromeHost.tab0LeftPillHidden = leftPillHidden
            sharedTopChromeHost.tab0LeftPillVisibilityProvider = leftPillVisibilityProvider
            sharedTopChromeHost.tab0OnLeftAnchorBounds = onLeftAnchorBounds
            sharedTopChromeHost.tab0OnToggleStyleSheet = onToggleStyleSheet
            sharedTopChromeHost.tab0OnToggleBrightness = onToggleBrightness
        }
        DisposableEffect(sharedTopChromeHost) {
            onDispose {
                sharedTopChromeHost.tab0LeftPillHidden = false
                sharedTopChromeHost.tab0LeftPillVisibilityProvider = null
            }
        }
        return
    }
    ReadingNowTopBar(
        palette = palette,
        backdrop = backdrop,
        accentColor = accentColor,
        heroBook = heroBook,
        readingCount = readingCount,
        isCollapsed = isCollapsed,
        buttonRevealProgress = buttonRevealProgress,
        leftPillHidden = leftPillHidden,
        leftPillVisibilityProvider = leftPillVisibilityProvider,
        onLeftAnchorBounds = onLeftAnchorBounds,
        onToggleStyleSheet = onToggleStyleSheet,
        onToggleBrightness = onToggleBrightness,
    )
}

internal enum class ThemeOrbIconMode {
    System,
    Light,
    Dark,
}

@Composable
internal fun ReadingNowTopBar(
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    accentColor: Color = palette.accentText,
    heroBook: BookEntry?,
    readingCount: Int,
    isCollapsed: Boolean,
    buttonRevealProgress: Float,
    leftPillHidden: Boolean = false,
    leftPillVisibilityProvider: () -> Float = { 1f },
    onLeftAnchorBounds: (Rect) -> Unit = {},
    onToggleStyleSheet: () -> Unit = {},
    onToggleBrightness: (Offset) -> Unit,
) {
    val isLight = palette.isLight
    val readingStyle = LocalReadingStyle.current
    val badgeText = heroBook?.let { it.shelfName?.takeIf { name -> name.isNotBlank() } ?: "默认书架" }
        ?: if (readingCount > 0) "$readingCount 本在读" else null

    val topPillHeight = 44.dp
    val titleFontSp = 19.5.sp
    val pillStartPad = 15.5.dp
    val pillEndPad = 11.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // iOS 27 Vitro 悬浮标题胶囊：点击丝滑展开舞台风格液态玻璃面板，支持橡皮筋拖拽与落地回弹
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(topPillHeight)
                .onPlaced { coords ->
                    if (!leftPillHidden) {
                        onLeftAnchorBounds(coords.unclippedBoundsInRoot())
                    }
                }
                .graphicsLayer {
                    val v = leftPillVisibilityProvider().coerceIn(0f, 1f)
                    alpha = if (leftPillHidden && v <= 0.01f) 0f else v
                }
                .vitroInteractiveCard(
                    shape = CircleShape,
                    variant = Ios27GlassVariant.Chrome,
                    palette = palette,
                    style = readingStyle,
                    backdrop = backdrop,
                    verticalOnly = false,
                    maxPullDp = 16.dp,
                    useLayoutOffset = true,
                    pressScaleTarget = null,
                    showFingerHighlight = true,
                    onClick = onToggleStyleSheet,
                )
                .padding(start = pillStartPad, end = pillEndPad),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            )
            Spacer(modifier = Modifier.width(7.5.dp))
            Text(
                text = "在读",
                color = palette.text,
                fontSize = titleFontSp,
                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
            )
            AnimatedVisibility(
                visible = badgeText != null && !isCollapsed,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                if (badgeText != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(11.dp)
                                .background(palette.text.copy(alpha = if (isLight) 0.16f else 0.22f)),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = badgeText,
                            color = palette.text.copy(alpha = if (isLight) 0.66f else 0.72f),
                            fontSize = 12.sp,
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 136.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(3.dp))
            Icon(
                imageVector = SquartorIcons.ChevronDown,
                contentDescription = "舞台风格设置",
                tint = palette.text.copy(alpha = if (isLight) 0.68f else 0.72f),
                modifier = Modifier.size(16.dp),
            )
        }

        val resolvedBrightnessMode = LocalAppBrightnessMode.current ?: readingStyle.brightnessMode
        val orbIconMode = when (resolvedBrightnessMode) {
            AppBrightnessMode.system -> ThemeOrbIconMode.System
            AppBrightnessMode.light -> ThemeOrbIconMode.Light
            AppBrightnessMode.dark -> ThemeOrbIconMode.Dark
            AppBrightnessMode.scheduled -> if (isLight) ThemeOrbIconMode.Light else ThemeOrbIconMode.Dark
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .then(
                    if (backdrop != null) {
                        Modifier.glassSceneEffectContainer(spacing = 0.dp)
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.CenterEnd,
        ) {
            LiquidGlassDraggableCircleButton(
                palette = palette,
                size = topPillHeight,
                backdropBook = heroBook,
                revealProgress = buttonRevealProgress,
                backdrop = backdrop,
                pressScaleTarget = 1.13f,
                showFingerHighlight = true,
                onClickWithCenterInRoot = onToggleBrightness,
            ) {
                AnimatedContent(
                    targetState = orbIconMode,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(durationMillis = 0))
                            .togetherWith(fadeOut(animationSpec = tween(durationMillis = 0)))
                    },
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(20.dp),
                    label = "themeOrbIcon",
                ) { mode ->
                    when (mode) {
                        ThemeOrbIconMode.System -> {
                            val iconTint = palette.text
                            Canvas(
                                modifier = Modifier
                                    .size(20.dp)
                                    .semantics { contentDescription = "深浅色：跟随设备" },
                            ) {
                                val strokePx = 1.65.dp.toPx()
                                val insetPx = 1.75.dp.toPx()
                                val ringRadius = (size.minDimension * 0.5f - insetPx - strokePx * 0.5f)
                                    .coerceAtLeast(1f)
                                val arcTopLeft = Offset(
                                    x = center.x - ringRadius,
                                    y = center.y - ringRadius,
                                )
                                val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
                                drawArc(
                                    color = iconTint,
                                    startAngle = 90f,
                                    sweepAngle = 180f,
                                    useCenter = true,
                                    topLeft = arcTopLeft,
                                    size = arcSize,
                                )
                                drawCircle(
                                    color = iconTint,
                                    radius = ringRadius,
                                    center = center,
                                    style = Stroke(width = strokePx),
                                )
                            }
                        }

                        ThemeOrbIconMode.Light -> {
                            Icon(
                                imageVector = SquartorIcons.LightMode,
                                contentDescription = "深浅色：浅色",
                                tint = palette.text,
                                modifier = Modifier.size(19.5.dp),
                            )
                        }

                        ThemeOrbIconMode.Dark -> {
                            Icon(
                                imageVector = SquartorIcons.DarkMode,
                                contentDescription = "深浅色：深色",
                                tint = palette.text,
                                modifier = Modifier.size(19.5.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TopReadingFootprintCard(
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    accentColor: Color = if (palette.isLight) {
        lerpColor(palette.accentText, Color.Black, 0.20f)
    } else {
        lerpColor(palette.accentText, Color.White, 0.14f)
    },
    todaySeconds: Int,
    weekSeconds: Int,
    monthSeconds: Int,
    weekDailySeconds: List<Int>,
    todayWeekday: Int,
    finishedCount: Int,
    totalBooks: Int,
    cardHeight: Dp = Dp.Unspecified,
    scale: Float = 1f,
    contentAlpha: Float = 1f,
    suppressGlassShell: Boolean = false,
    isGlassHidden: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val isLight = palette.isLight
    val readingStyle = LocalReadingStyle.current
    val labWaterfallVisible = com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
        com.squartor.reader.ui.glass.LabWaterfallMode.Off
    val labHeroTinted = com.squartor.reader.ui.glass.RenderPerfLabState.heroCardMode ==
        com.squartor.reader.ui.glass.LabHeroCardRenderMode.TintedTranslucent
    val tab0HasWaterfallCovers = com.squartor.reader.LocalSharedTopChromeHost.current?.tab0HasWaterfallCovers ?: true
    val useWashGlassInk = isLight &&
        tab0HasWaterfallCovers &&
        readingStyle.activeWaterfallFilter(true).usesLightColorWashStage &&
        labWaterfallVisible &&
        !labHeroTinted
    // 浅色「水洗色（Color Wash）」舞台：液态玻璃/毛玻璃采用通透水洗白字；纯净质感瓷白卡改用深色高对比墨色。
    val wash = remember(palette.primary) { computeLightColorWashPalette(palette.primary) }
    val crispAccentInk = com.squartor.reader.ui.glass.resolveAppleCrispAccentInk(palette, !isLight)
    val solidAccentFill = com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(palette, !isLight)
    val primaryText = if (useWashGlassInk) wash.inkPrimary else palette.text
    val secondaryText = when {
        useWashGlassInk -> wash.inkSecondary
        isLight -> palette.text.copy(alpha = 0.62f)
        else -> palette.text.copy(alpha = 0.78f)
    }
    val tileBg = when {
        useWashGlassInk -> Color.White.copy(alpha = 0.14f)
        isLight -> Color.White.copy(alpha = 0.54f)
        else -> Color.White.copy(alpha = 0.085f)
    }
    val accentOnGlass = when {
        useWashGlassInk -> wash.accentHighlight
        else -> crispAccentInk
    }
    val glassTextHalo = remember(useWashGlassInk, isLight, wash) {
        when {
            useWashGlassInk -> washLegibleTextShadow(wash, subtle = false)
            isLight -> null
            else -> glassLegibleTextShadow(isLight = false)
        }
    }
    val subtleTextHalo = remember(useWashGlassInk, isLight, wash) {
        when {
            useWashGlassInk -> washLegibleTextShadow(wash, subtle = true)
            isLight -> null
            else -> glassLegibleTextShadow(isLight = false, subtle = true)
        }
    }
    val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")
    val maxDaySec = remember(weekDailySeconds) {
        (weekDailySeconds.maxOrNull() ?: 1800).coerceAtLeast(1800)
    }

    val compactScale = if (cardHeight != Dp.Unspecified && cardHeight < 132.dp) {
        minOf(scale, 0.90f)
    } else {
        scale
    }
    val vPad = (11f * compactScale).coerceIn(8f, 14f).dp
    val hPad = (15f * scale).coerceIn(12f, 16f).dp
    val barHeight = (28f * compactScale).coerceIn(22f, 32f).dp
    val barWidth = (6.5f * scale).coerceIn(5.5f, 7.5f).dp
    val cornerRadius = (22f * scale).coerceIn(18f, 22f).dp
    val todayBarBrush = remember(accentOnGlass, useWashGlassInk, isLight, palette.primary, palette.primarySoft) {
        Brush.verticalGradient(
            when {
                useWashGlassInk -> listOf(Color.White, accentOnGlass)
                isLight -> listOf(palette.primary, lerpColor(palette.primary, palette.primarySoft, 0.36f))
                else -> listOf(
                    lerpColor(accentOnGlass, Color.White, 0.28f),
                    accentOnGlass,
                )
            },
        )
    }
    val pastActiveBarBrush = remember(accentOnGlass, useWashGlassInk, isLight, palette.primary) {
        Brush.verticalGradient(
            when {
                useWashGlassInk -> listOf(
                    Color.White.copy(alpha = 0.76f),
                    Color.White.copy(alpha = 0.36f),
                )
                isLight -> listOf(
                    palette.primary.copy(alpha = 0.56f),
                    palette.primary.copy(alpha = 0.24f),
                )
                else -> listOf(
                    accentOnGlass.copy(alpha = 0.68f),
                    accentOnGlass.copy(alpha = 0.34f),
                )
            },
        )
    }

    val cardShape = RoundedCornerShape(cornerRadius)
    Column(
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .then(if (cardHeight != Dp.Unspecified) Modifier.heightIn(min = cardHeight) else Modifier.fillMaxHeight())
            .then(if (contentAlpha < 0.999f) Modifier.graphicsLayer { alpha = contentAlpha } else Modifier)
            .then(
                if (suppressGlassShell) {
                    Modifier
                } else {
                    Modifier.vitroInteractiveCard(
                        shape = cardShape,
                        variant = if (tab0HasWaterfallCovers) Ios27GlassVariant.Card else Ios27GlassVariant.Chrome,
                        palette = palette,
                        style = readingStyle,
                        backdrop = backdrop,
                        tintOverride = if (useWashGlassInk) wash.glassTintForBlur(readingStyle.glassBlurLevel, readingStyle.activeWaterfallFilter(isLight)) else Color.Unspecified,
                        saturationOverride = if (useWashGlassInk) 1.22f else Float.NaN,
                        verticalOnly = false,
                        maxPullDp = 20.dp,
                        pressScaleTarget = 1.028f,
                        showFingerHighlight = true,
                        isHidden = isGlassHidden,
                        onClick = null,
                    )
                },
            )
            .padding(horizontal = hPad, vertical = vPad),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val weekLabelText = "本周累计阅读"
                val weekLabelFontSp = (11.5f * scale).coerceIn(10f, 12.5f).sp
                val weekDurationText = compactDurationLabel(weekSeconds)
                val weekDurationFontSp = (22f * compactScale).coerceIn(18f, 24.5f).sp
                val cardDensity = LocalDensity.current
                val heroLeftOpticalShiftPx = remember(weekDurationText, weekDurationFontSp, weekLabelFontSp, cardDensity) {
                    val labelPaint = android.graphics.Paint().apply {
                        textSize = with(cardDensity) { weekLabelFontSp.toPx() }
                        typeface = android.graphics.Typeface.DEFAULT
                    }
                    val numPaint = android.graphics.Paint().apply {
                        textSize = with(cardDensity) { weekDurationFontSp.toPx() }
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                    }
                    val labelRect = android.graphics.Rect()
                    val numRect = android.graphics.Rect()
                    labelPaint.getTextBounds(weekLabelText, 0, 1, labelRect)
                    numPaint.getTextBounds(weekDurationText, 0, weekDurationText.length.coerceAtLeast(1), numRect)
                    // Compensate display digit left side-bearing so inked digits flush-align with "本周累计阅读" above.
                    (numRect.left - labelRect.left).coerceIn(0, with(cardDensity) { 8.dp.roundToPx() })
                }
                Text(
                    text = weekLabelText,
                    color = secondaryText,
                    fontSize = weekLabelFontSp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = (14f * scale).sp,
                    style = TextStyle(
                        fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        shadow = subtleTextHalo,
                    ),
                )
                Spacer(modifier = Modifier.height((2.5f * compactScale).dp))
                Text(
                    text = weekDurationText,
                    color = primaryText,
                    fontSize = weekDurationFontSp,
                    lineHeight = (24.5f * compactScale).sp,
                    style = TextStyle(
                        fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                        fontFeatureSettings = "tnum",
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        shadow = glassTextHalo,
                    ),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = appleOpticalTracking(weekDurationFontSp, isCjk = false),
                    modifier = Modifier.offset { IntOffset(-heroLeftOpticalShiftPx, 0) },
                )
                Spacer(modifier = Modifier.height((3.5f * compactScale).dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((5f * compactScale).dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            when {
                                useWashGlassInk -> Color.White.copy(alpha = if (todaySeconds > 0) 0.20f else 0.14f)
                                isLight -> Color.Black.copy(alpha = 0.055f)
                                else -> Color.White.copy(alpha = 0.095f)
                            },
                        )
                        .padding(
                            horizontal = (8f * compactScale).dp,
                            vertical = (2f * compactScale).dp,
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .size((5f * scale).dp)
                            .clip(CircleShape)
                            .background(
                                if (todaySeconds > 0) {
                                    if (useWashGlassInk) Color.White else accentOnGlass
                                } else {
                                    secondaryText.copy(alpha = 0.65f)
                                },
                            ),
                    )
                    Text(
                        text = if (todaySeconds > 0) {
                            "今日 ${compactDurationLabel(todaySeconds)}"
                        } else {
                            "今日尚未翻阅"
                        },
                        color = if (todaySeconds > 0) {
                            if (useWashGlassInk) primaryText else accentOnGlass
                        } else {
                            secondaryText
                        },
                        fontSize = (10.5f * scale).coerceIn(9f, 11.5f).sp,
                        lineHeight = (12.5f * scale).sp,
                        style = TextStyle(
                            fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width((12f * scale).dp))

            // 极简悬浮胶囊周趋势：去灰底条，保留基线刻度与今日微光高亮
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy((6.5f * scale).coerceIn(5.5f, 8f).dp),
                ) {
                    for (i in 0 until 7) {
                        val sec = weekDailySeconds.getOrElse(i) { 0 }
                        val hasRead = sec > 0
                        val isToday = (i + 1) == todayWeekday
                        val fillRatio = (sec.toFloat() / maxDaySec).coerceIn(0f, 1f)
                        val fillHeight = when {
                            hasRead && isToday -> (barHeight * fillRatio.coerceIn(0.32f, 1f))
                            hasRead -> (barHeight * fillRatio.coerceIn(0.26f, 0.96f))
                            isToday -> (6f * scale).coerceIn(5f, 7f).dp
                            else -> (4.5f * scale).coerceIn(3.5f, 5.5f).dp
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Box(
                                contentAlignment = Alignment.BottomCenter,
                                modifier = Modifier
                                    .width(barWidth)
                                    .height(barHeight),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(fillHeight)
                                        .clip(RoundedCornerShape(percent = 50))
                                        .then(
                                            when {
                                                isToday && hasRead -> Modifier.background(todayBarBrush)
                                                isToday -> Modifier.background(
                                                    when {
                                                        useWashGlassInk -> Color.White.copy(alpha = 0.58f)
                                                        isLight -> palette.primary.copy(alpha = 0.42f)
                                                        else -> accentOnGlass.copy(alpha = 0.45f)
                                                    },
                                                )
                                                hasRead -> Modifier.background(pastActiveBarBrush)
                                                else -> Modifier.background(
                                                    when {
                                                        useWashGlassInk -> Color.White.copy(alpha = 0.24f)
                                                        isLight -> palette.text.copy(alpha = 0.13f)
                                                        else -> Color.White.copy(alpha = 0.18f)
                                                    },
                                                )
                                            },
                                        ),
                                )
                            }
                            Spacer(modifier = Modifier.height((3.5f * scale).dp))
                            Box(
                                modifier = Modifier
                                    .size((15.5f * scale).coerceIn(13.5f, 17f).dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isToday) {
                                            if (useWashGlassInk) Color.White.copy(alpha = 0.24f) else solidAccentFill
                                        } else {
                                            Color.Transparent
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = weekLabels[i],
                                    color = if (isToday) {
                                        Color.White
                                    } else {
                                        secondaryText
                                    },
                                    fontSize = (9.5f * scale).coerceIn(8.5f, 10.5f).sp,
                                    lineHeight = (11f * scale).sp,
                                    style = TextStyle(
                                        fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        shadow = subtleTextHalo,
                                    ),
                                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = (8f * compactScale).dp),
            horizontalArrangement = Arrangement.spacedBy((8f * compactScale).dp),
        ) {
            FootprintSoftTile(
                label = "本月累计",
                value = compactDurationLabel(monthSeconds),
                palette = palette,
                backgroundColor = tileBg,
                scale = compactScale,
                valueColor = primaryText,
                labelColor = secondaryText,
                textShadow = subtleTextHalo,
                modifier = Modifier.weight(1f),
            )
            FootprintSoftTile(
                label = "已读完",
                value = "$finishedCount 本",
                palette = palette,
                backgroundColor = tileBg,
                scale = compactScale,
                valueColor = primaryText,
                labelColor = secondaryText,
                textShadow = subtleTextHalo,
                modifier = Modifier.weight(1f),
            )
            FootprintSoftTile(
                label = "书架藏书",
                value = "$totalBooks 本",
                palette = palette,
                backgroundColor = tileBg,
                scale = compactScale,
                valueColor = primaryText,
                labelColor = secondaryText,
                textShadow = subtleTextHalo,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun FootprintSoftTile(
    label: String,
    value: String,
    palette: AppPalette,
    backgroundColor: Color,
    scale: Float,
    valueColor: Color = palette.text,
    labelColor: Color = palette.text.copy(alpha = if (palette.isLight) 0.80f else 0.74f),
    textShadow: androidx.compose.ui.graphics.Shadow? = null,
    modifier: Modifier = Modifier,
) {
    val tileShape = RoundedCornerShape((13f * scale).coerceIn(11f, 14f).dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(tileShape)
            .background(backgroundColor)
            .padding(vertical = (6f * scale).coerceIn(4.5f, 8f).dp, horizontal = 6.dp),
    ) {
        Text(
            text = value,
            color = valueColor,
            fontSize = (13.5f * scale).coerceIn(11.5f, 14.5f).sp,
            lineHeight = (15.5f * scale).sp,
            style = TextStyle(
                fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                fontFeatureSettings = "tnum",
                shadow = textShadow,
            ),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height((2f * scale).dp))
        Text(
            text = label,
            color = labelColor,
            fontSize = (10.5f * scale).coerceIn(9f, 11.5f).sp,
            fontWeight = FontWeight.Medium,
            lineHeight = (12.5f * scale).sp,
            style = TextStyle(
                fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                shadow = textShadow,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
