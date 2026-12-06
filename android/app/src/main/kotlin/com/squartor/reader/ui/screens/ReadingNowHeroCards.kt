package com.squartor.reader.ui.screens

import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.RoundedCorner
import androidx.compose.animation.Animatable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable as FloatAnimatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.squartor.reader.LocalHomeShelfMorphState
import com.squartor.reader.MorphCoverAnchor
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.drawHeroSlotPrebakedShadow
import com.squartor.reader.resolveHeroSlotShadowConfig
import com.squartor.reader.model.AmbientGlowSource
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.model.LightWaterfallTransitionStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.BookCoverView
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GeminiCornerGlowBrushCache
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LiquidGlassDraggableCircleButton
import com.squartor.reader.ui.glass.LocalAmbientFlowSeconds
import com.squartor.reader.ui.glass.LocalAmbientGlowColors
import com.squartor.reader.ui.glass.LocalAmbientGlowColorsState
import com.squartor.reader.ui.glass.LocalAppBrightnessMode
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalDockCenterIconCenterXPxState
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalPagerTransitioning
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalReadingNowRecentCoverBoundsPxState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalRootHandlesTopWaterfall
import com.squartor.reader.ui.glass.LocalSharedWaterfallVitroBackdrop
import com.squartor.reader.ui.glass.LocalTabOvershootFractionState
import com.squartor.reader.ui.glass.OklabSpace
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.computeLightColorWashPalette
import com.squartor.reader.ui.glass.computeWaterfallColorWashPalette
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.ios27ContrastBorderColor
import com.squartor.reader.ui.glass.ios27FeatheredCenterVeil
import com.squartor.reader.ui.glass.rememberWaterfallTransitionShader
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.washLegibleTextShadow
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.drawGeminiCornerAmbientGlow
import com.squartor.reader.ui.glass.rememberAmbientFlowSeconds
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.glassEffectContainer
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin


@Composable
internal fun ReadingNowTopBarOverlay(
    scrollState: androidx.compose.foundation.ScrollState,
    collapseThresholdPx: Float,
    isCompactScroll: Boolean,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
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
    backdrop: GlassBackdrop?,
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
                    maxPullDp = 24.dp,
                    useLayoutOffset = true,
                    pressScaleTarget = 1.06f,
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
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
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
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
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
                imageVector = Icons.Rounded.KeyboardArrowDown,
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
        val isPowerSave = LocalPowerSaveMode.current
        Box(
            modifier = Modifier
                .size(44.dp)
                .then(
                    if (backdrop != null && !isPowerSave) {
                        Modifier.glassEffectContainer(spacing = 0.dp)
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
                                imageVector = Icons.Outlined.LightMode,
                                contentDescription = "深浅色：浅色",
                                tint = palette.text,
                                modifier = Modifier.size(19.5.dp),
                            )
                        }

                        ThemeOrbIconMode.Dark -> {
                            Icon(
                                imageVector = Icons.Outlined.DarkMode,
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
    backdrop: GlassBackdrop?,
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
        com.squartor.reader.ui.glass.LabHeroCardRenderMode.TintedTranslucent &&
        LocalSurfaceMaterialMode.current == com.squartor.reader.model.SurfaceMaterialMode.liquidGlass
    val useWashGlassInk = isLight &&
        labWaterfallVisible &&
        !labHeroTinted &&
        LocalSurfaceMaterialMode.current.usesRealtimeBackdrop &&
        !LocalPowerSaveMode.current
    // 浅色「水洗色（Color Wash）」舞台：液态玻璃/毛玻璃采用通透水洗白字；纯净质感瓷白卡改用深色高对比墨色。
    val wash = remember(palette.primary) { computeLightColorWashPalette(palette.primary) }
    val primaryText = if (useWashGlassInk) wash.inkPrimary else palette.text
    val secondaryText = when {
        useWashGlassInk -> wash.inkSecondary
        isLight -> palette.text.copy(alpha = 0.62f)
        else -> palette.text.copy(alpha = 0.78f)
    }
    val tileBg = when {
        useWashGlassInk -> Color.White.copy(alpha = 0.14f)
        isLight -> lerpColor(Color(0xFFF2F3F7), palette.primary, 0.06f).copy(alpha = 0.92f)
        else -> Color.White.copy(alpha = 0.085f)
    }
    val accentOnGlass = when {
        useWashGlassInk -> wash.accentHighlight
        isLight -> palette.accentText
        else -> accentColor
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
                        variant = Ios27GlassVariant.Card,
                        palette = palette,
                        style = readingStyle,
                        backdrop = backdrop,
                        tintOverride = if (useWashGlassInk) wash.glassTintForBlur(readingStyle.glassBlurLevel, readingStyle.activeWaterfallFilter(isLight)) else Color.Unspecified,
                        saturationOverride = if (useWashGlassInk) 1.03f else Float.NaN,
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
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        shadow = glassTextHalo,
                    ),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    modifier = Modifier.offset { IntOffset(-heroLeftOpticalShiftPx, 0) },
                )
                Spacer(modifier = Modifier.height((3.5f * compactScale).dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((5f * compactScale).dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (todaySeconds > 0) {
                                when {
                                    useWashGlassInk -> Color.White.copy(alpha = 0.20f)
                                    isLight -> palette.primary.copy(alpha = 0.14f)
                                    else -> accentOnGlass.copy(alpha = 0.13f)
                                }
                            } else {
                                when {
                                    useWashGlassInk -> Color.White.copy(alpha = 0.14f)
                                    isLight -> palette.text.copy(alpha = 0.065f)
                                    else -> Color.White.copy(alpha = 0.09f)
                                }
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
                                            when {
                                                useWashGlassInk -> Color.White.copy(alpha = 0.24f)
                                                isLight -> palette.primary.copy(alpha = 0.16f)
                                                else -> accentOnGlass.copy(alpha = 0.24f)
                                            }
                                        } else {
                                            Color.Transparent
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = weekLabels[i],
                                    color = if (isToday) {
                                        if (useWashGlassInk) Color.White else accentOnGlass
                                    } else {
                                        secondaryText
                                    },
                                    fontSize = (9.5f * scale).coerceIn(8.5f, 10.5f).sp,
                                    lineHeight = (11f * scale).sp,
                                    style = TextStyle(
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
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                shadow = textShadow,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun ContinueHeroCard(
    book: BookEntry,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    actionPalette: HeroActionPalette,
    cardHeight: Dp = Dp.Unspecified,
    scale: Float = 1f,
    modifier: Modifier = Modifier,
    coverVersionTick: Int = CoverAssetCache.observeBookVersion(book.id),
    bookStats: Map<String, Map<String, Int>> = emptyMap(),
    isGlassHidden: Boolean = false,
    suppressBookSwitchAnimation: Boolean = false,
    onLaunchBook: (BookEntry, Rect?) -> Unit,
) {
    val isLight = palette.isLight
    val readingStyle = LocalReadingStyle.current
    val labWaterfallVisible = com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
        com.squartor.reader.ui.glass.LabWaterfallMode.Off
    val labHeroTinted = com.squartor.reader.ui.glass.RenderPerfLabState.heroCardMode ==
        com.squartor.reader.ui.glass.LabHeroCardRenderMode.TintedTranslucent &&
        LocalSurfaceMaterialMode.current == com.squartor.reader.model.SurfaceMaterialMode.liquidGlass
    val useWashGlassInk = isLight &&
        labWaterfallVisible &&
        !labHeroTinted &&
        LocalSurfaceMaterialMode.current.usesRealtimeBackdrop &&
        !LocalPowerSaveMode.current
    val tick = coverVersionTick
    val wash = remember(palette.primary) { computeLightColorWashPalette(palette.primary) }
    val primaryText = if (useWashGlassInk) wash.inkPrimary else palette.text
    val secondaryText = when {
        useWashGlassInk -> wash.inkSecondary
        isLight -> palette.text.copy(alpha = 0.62f)
        else -> palette.text.copy(alpha = 0.78f)
    }
    val heroTextHalo = remember(useWashGlassInk, isLight, wash) {
        when {
            useWashGlassInk -> washLegibleTextShadow(wash, subtle = false)
            isLight -> null
            else -> glassLegibleTextShadow(isLight = false)
        }
    }
    val heroSubtleHalo = remember(useWashGlassInk, isLight, wash) {
        when {
            useWashGlassInk -> washLegibleTextShadow(wash, subtle = true)
            isLight -> null
            else -> glassLegibleTextShadow(isLight = false, subtle = true)
        }
    }
    val labCleanPolish = com.squartor.reader.ui.glass.RenderPerfLabState.cleanMinimalCardPolish
    val effectiveActionPalette = remember(useWashGlassInk, isLight, wash, actionPalette, palette, labCleanPolish) {
        when {
            useWashGlassInk -> HeroActionPalette(
                accent = wash.accentHighlight,
                ringProgress = Color.White.copy(alpha = 0.96f),
                ringUnreached = Color.White.copy(alpha = 0.24f),
                ctaContainer = Color.White.copy(alpha = 0.94f),
                ctaContainerEnd = wash.inkPrimary.copy(alpha = 0.86f),
                ctaContent = wash.ctaInk,
            )
            isLight && labCleanPolish -> HeroActionPalette(
                accent = palette.primary,
                ringProgress = lerpColor(palette.primarySoft, Color.White, 0.35f),
                ringUnreached = palette.primary.copy(alpha = 0.22f),
                ctaContainer = palette.primary,
                ctaContainerEnd = lerpColor(palette.primary, palette.accentText, 0.24f),
                ctaContent = Color.White,
            )
            isLight -> HeroActionPalette(
                accent = palette.primary,
                ringProgress = palette.primary,
                ringUnreached = palette.primary.copy(alpha = 0.16f),
                ctaContainer = lerpColor(Color(0xFFF3F4F8), palette.primary, 0.14f),
                ctaContainerEnd = lerpColor(Color(0xFFF7F7FA), palette.primary, 0.08f),
                ctaContent = palette.accentText,
            )
            else -> actionPalette
        }
    }

    val pad = (13f * scale).coerceIn(11f, 14f).dp
    val heroCorner = (22f * scale).coerceIn(18f, 22f).dp
    val coverCorner = (13f * scale).coerceIn(10f, 14f).dp

    val coverCoordsMap = remember { mutableMapOf<String, LayoutCoordinates>() }
    val restingCardCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val heroCardDensity = LocalDensity.current
    val latestBook by rememberUpdatedState(book)
    val heroCardShape = RoundedCornerShape(heroCorner)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (cardHeight != Dp.Unspecified) Modifier.height(cardHeight) else Modifier.fillMaxHeight())
            // 在 .vitroInteractiveCard 的 1.028x 按压缩放与拖拽位移之前记录真实静止坐标，避免退出阅读缩回时目标框偏大/偏移导致末帧位置突变
            .onPlaced { coords -> restingCardCoords[0] = coords }
            .vitroInteractiveCard(
                shape = heroCardShape,
                variant = Ios27GlassVariant.Card,
                palette = palette,
                style = readingStyle,
                backdrop = backdrop,
                tintOverride = if (useWashGlassInk) wash.glassTintForBlur(readingStyle.glassBlurLevel, readingStyle.activeWaterfallFilter(isLight)) else Color.Unspecified,
                saturationOverride = if (useWashGlassInk) 1.03f else Float.NaN,
                verticalOnly = false,
                maxPullDp = 16.dp,
                pressScaleTarget = 1.028f,
                showFingerHighlight = true,
                isHidden = isGlassHidden,
                onClick = {
                    val target = latestBook
                    val restingCardRect = restingCardCoords[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                    val bounds = if (restingCardRect != null && restingCardRect.width > 1f && restingCardRect.height > 1f) {
                        val padPx = with(heroCardDensity) { pad.toPx() }
                        val effH = if (cardHeight != Dp.Unspecified) {
                            cardHeight
                        } else {
                            with(heroCardDensity) { restingCardRect.height.toDp() }
                        }
                        val covH = (effH - pad * 2).coerceAtLeast(84.dp)
                        val covW = (covH.value * 0.66f).dp
                        val covWPx = with(heroCardDensity) { covW.toPx() }
                        val covHPx = with(heroCardDensity) { covH.toPx() }
                        val left = restingCardRect.left + padPx
                        val top = restingCardRect.top + (restingCardRect.height - covHPx) * 0.5f
                        Rect(left, top, left + covWPx, top + covHPx)
                    } else {
                        coverCoordsMap[target.id]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                    }
                    onLaunchBook(target, bounds)
                },
            ),
    ) {
        AnimatedContent(
            targetState = book,
            contentKey = { it.id },
            transitionSpec = {
                if (suppressBookSwitchAnimation) {
                    androidx.compose.animation.EnterTransition.None
                        .togetherWith(androidx.compose.animation.ExitTransition.None)
                } else {
                    fadeIn(animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing))
                        .togetherWith(
                            fadeOut(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)),
                        )
                }
            },
            modifier = Modifier.fillMaxSize(),
            label = "heroBookCrossfade",
        ) { displayBook ->
            val ambientColor = remember(displayBook.id, displayBook.coverPath, tick, palette) {
                CoverAssetCache.getAmbientColor(displayBook, 0, palette)
            }
            val authorClean = remember(displayBook.author) {
                displayBook.author.trim().takeIf { it.isNotEmpty() && it != "未知" && it != "未知作者" }
            }
            val eyebrowText = remember(authorClean, displayBook.lastReadAtMillis) {
                val timeText = relativeTimeAgoLabel(displayBook.lastReadAtMillis)
                if (authorClean != null) "$authorClean · $timeText" else timeText
            }
            val animatedProgress by animateFloatAsState(
                targetValue = displayBook.progress.toFloat().coerceIn(0f, 1f),
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
                label = "heroProgress",
            )
            val progressPercent = com.squartor.reader.model.formatReadingProgressPercent(animatedProgress, displayBook.isFinished)
            val heroCoverShadowConfig = remember(isLight, ambientColor) {
                resolveHeroSlotShadowConfig(
                    slotKind = HeroLandingSlotKind.ReadingNowHero,
                    isLight = isLight,
                    readingNowAmbientColor = ambientColor,
                )
            }
            val heroCoverPowerSave = LocalPowerSaveMode.current
            if (!heroCoverPowerSave) {
                remember { PrebakedOuterShadow.getBitmap() }
            }

            DisposableEffect(displayBook.id) {
                onDispose {
                    coverCoordsMap.remove(displayBook.id)
                }
            }

            val cardDensity = LocalDensity.current
            val cardFallbackHeightPx = LocalWindowInfo.current.containerSize.height.coerceAtLeast(1)
            var cardBoxHeightPx by remember(cardHeight) {
                mutableIntStateOf(
                    if (cardHeight != Dp.Unspecified) {
                        with(cardDensity) { cardHeight.roundToPx().coerceAtLeast(1) }
                    } else {
                        cardFallbackHeightPx
                    },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (cardHeight == Dp.Unspecified) {
                            Modifier.onSizeChanged { sz ->
                                if (sz.height > 0 && cardBoxHeightPx != sz.height) {
                                    cardBoxHeightPx = sz.height
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                val effectiveHeight = if (cardHeight != Dp.Unspecified) {
                    cardHeight
                } else {
                    with(cardDensity) { cardBoxHeightPx.toDp() }
                }
                val coverHeight = (effectiveHeight - pad * 2).coerceAtLeast(84.dp)
                val coverWidth = (coverHeight.value * 0.66f).dp
                val heroSlotAlpha = LocalHeroBookSlotAlpha.current
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(pad),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val heroMorphState = LocalHomeShelfMorphState.current
                    val heroPagerTransState = LocalPagerTransitioningState.current
                    Box(
                        modifier = Modifier
                            .size(width = coverWidth, height = coverHeight)
                            .graphicsLayer {
                                val morphHidden = heroMorphState?.isActiveState?.value == true &&
                                    displayBook.id in heroMorphState.flyingTab0BookIds
                                alpha = if (morphHidden) 0f else heroSlotAlpha(displayBook.id)
                            }
                            .drawBehind {
                                if (!heroCoverPowerSave) {
                                    drawHeroSlotPrebakedShadow(
                                        scope = this,
                                        left = 0f,
                                        top = 0f,
                                        width = size.width,
                                        height = size.height,
                                        elevationPx = heroCoverShadowConfig.elevationDp.dp.toPx(),
                                        tint = heroCoverShadowConfig.tint,
                                        alpha = 1f,
                                        cornerRadiusPx = coverCorner.toPx(),
                                    )
                                }
                            }
                            .onPlaced { coords ->
                                coverCoordsMap[displayBook.id] = coords
                                if (heroMorphState != null && coords.isAttached) {
                                    val isSettled = !heroMorphState.isActiveState.value &&
                                        heroPagerTransState?.value != true
                                    val existing = heroMorphState.tab0HeroCover
                                    val rect = if (isSettled) {
                                        coords.unclippedBoundsInRoot()
                                    } else {
                                        existing?.boundsInRoot ?: coords.unclippedBoundsInRoot()
                                    }
                                    if (!rect.isEmpty && rect.left >= -4f && rect.top >= -4f) {
                                        heroMorphState.tab0HeroCover = MorphCoverAnchor(
                                            book = displayBook,
                                            boundsInRoot = rect,
                                            cornerRadiusDp = coverCorner.value,
                                            isHero = true,
                                            coords = coords,
                                        )
                                    }
                                }
                            },
                    ) {
                        BookCoverView(
                            book = displayBook,
                            palette = palette,
                            width = coverWidth,
                            height = coverHeight,
                            cornerRadius = coverCorner,
                            coverVersionTick = tick,
                        )
                    }
                    Spacer(modifier = Modifier.width((14f * scale).dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val chapterMaxLines = if (effectiveHeight < 178.dp) 1 else 2
                        val chapterTextColor = when {
                            useWashGlassInk -> wash.inkPrimary.copy(alpha = 0.88f)
                            isLight -> palette.text.copy(alpha = 0.76f)
                            else -> palette.text.copy(alpha = 0.82f)
                        }
                        // 顶部文案区占据剩余高度并裁切，底部「时长 + 胶囊」固定高度锚定在底边，文案再长也不会挤没按钮
                        Column(modifier = Modifier.weight(1f).clipToBounds()) {
                            AnimatedContent(
                                targetState = eyebrowText,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
                                        .togetherWith(
                                            fadeOut(animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)),
                                        )
                                },
                                label = "heroEyebrowTransition",
                            ) { labelText ->
                                Text(
                                    text = labelText,
                                    color = secondaryText,
                                    fontSize = (11f * scale).coerceIn(10f, 12f).sp,
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = (13.5f * scale).sp,
                                    style = TextStyle(
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        shadow = heroSubtleHalo,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.height((2.5f * scale).dp))
                            Text(
                                text = with(com.squartor.reader.ui.glass.LocalReadingStyle.current) {
                                    com.squartor.reader.ui.glass.displayAppZh(cleanBookTitle(displayBook.title), convertAppTraditionalToSimplified)
                                },
                                color = primaryText,
                                fontSize = (17f * scale).coerceIn(14.5f, 18.5f).sp,
                                lineHeight = (20.5f * scale).sp,
                                style = TextStyle(
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    shadow = heroTextHalo,
                                ),
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.35).sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val chapterTitle = remember(displayBook.safeCurrentChapter.title) {
                                displayBook.safeCurrentChapter.title.trim()
                            }
                            if (chapterTitle.isNotEmpty()) {
                                Spacer(modifier = Modifier.height((2.5f * scale).dp))
                                AnimatedContent(
                                    targetState = chapterTitle,
                                    transitionSpec = {
                                        fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
                                            .togetherWith(
                                                fadeOut(animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)),
                                            )
                                    },
                                    label = "heroChapterTransition",
                                ) { chapterLabel ->
                                    Text(
                                        text = chapterLabel,
                                        color = chapterTextColor,
                                        fontSize = (12f * scale).coerceIn(10.5f, 13f).sp,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = (15.5f * scale).sp,
                                        style = TextStyle(
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                            shadow = heroSubtleHalo,
                                        ),
                                        maxLines = chapterMaxLines,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height((6f * scale).dp))
                        val compactScale = if (effectiveHeight < 176.dp) {
                            (effectiveHeight.value / 178f).coerceIn(0.84f, 1f) * scale
                        } else {
                            scale
                        }
                        val bookReadingSeconds = remember(bookStats, displayBook.id) {
                            totalReadingSecondsForBook(bookStats, displayBook.id)
                        }
                        val readingDurationLabel = remember(bookReadingSeconds) {
                            "已阅读 ${compactDurationLabel(bookReadingSeconds)}"
                        }
                        val outerHeight = (40f * compactScale).coerceIn(36f, 42f).dp
                        val ringStroke = (3.6f * compactScale).coerceIn(3.2f, 4f).dp

                        Column(modifier = Modifier.fillMaxWidth()) {
                            AnimatedContent(
                                targetState = readingDurationLabel,
                                transitionSpec = {
                                    (fadeIn(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)) +
                                        slideInVertically(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)) {
                                            (it * 0.25f).roundToInt()
                                        })
                                        .togetherWith(
                                            fadeOut(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)) +
                                                slideOutVertically(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)) {
                                                    -(it * 0.25f).roundToInt()
                                                },
                                        )
                                },
                                label = "heroDurationTransition",
                            ) { durationText ->
                                Text(
                                    text = durationText,
                                    color = secondaryText,
                                    fontSize = (11.5f * compactScale).coerceIn(10f, 12.5f).sp,
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = (14f * compactScale).sp,
                                    style = TextStyle(
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        shadow = heroSubtleHalo,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.height((4.5f * compactScale).dp))
                            CapsulePerimeterProgressButton(
                                progress = animatedProgress,
                                progressPercent = progressPercent,
                                actionPalette = effectiveActionPalette,
                                outerHeight = outerHeight,
                                ringStroke = ringStroke,
                                compactScale = compactScale,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EmptyStageCard(
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    title: String,
    subtitle: String,
    scale: Float = 1f,
    onColorWash: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val readingStyle = LocalReadingStyle.current
    val effectiveOnColorWash = onColorWash &&
        com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
        com.squartor.reader.ui.glass.LabWaterfallMode.Off &&
        LocalSurfaceMaterialMode.current.usesRealtimeBackdrop &&
        !LocalPowerSaveMode.current
    val wash = remember(palette.primary) { computeLightColorWashPalette(palette.primary) }
    val emptyCardShape = RoundedCornerShape((20f * scale).dp)
    val titleColor = if (effectiveOnColorWash) wash.inkPrimary else palette.text
    val subColor = if (effectiveOnColorWash) wash.inkSecondary else palette.text.copy(alpha = if (palette.isLight) 0.66f else 0.72f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .vitroInteractiveCard(
                shape = emptyCardShape,
                variant = Ios27GlassVariant.Card,
                palette = palette,
                style = readingStyle,
                backdrop = backdrop,
                tintOverride = if (effectiveOnColorWash) wash.glassTintForBlur(readingStyle.glassBlurLevel, readingStyle.activeWaterfallFilter(true)) else Color.Unspecified,
                saturationOverride = if (effectiveOnColorWash) 1.03f else Float.NaN,
                verticalOnly = false,
                maxPullDp = 16.dp,
                pressScaleTarget = 1.028f,
                showFingerHighlight = true,
                onClick = null,
            )
            .padding((18f * scale).dp),
    ) {
        Text(
            text = title,
            color = titleColor,
            fontSize = (16.5f * scale).sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height((6f * scale).dp))
        Text(
            text = subtitle,
            color = subColor,
            fontSize = (12.5f * scale).sp,
            lineHeight = (19f * scale).sp,
        )
    }
}

fun compactDurationLabel(seconds: Int): String {
    if (seconds <= 0) return "0 分钟"
    val minutes = if (seconds < 60) 1 else (seconds / 60.0).roundToInt()
    if (minutes < 60) return "$minutes 分钟"
    val hours = minutes / 60
    val rest = minutes % 60
    return if (rest == 0) "${hours}小时" else "${hours}小时${rest}分"
}

internal fun totalReadingSecondsForBook(
    bookStats: Map<String, Map<String, Int>>,
    bookId: String,
): Int {
    val direct = bookStats[bookId]
    if (direct != null) return direct.values.sum()
    var sum = 0
    for ((_, inner) in bookStats) {
        sum += inner[bookId] ?: 0
    }
    return sum
}

fun relativeTimeAgoLabel(timeMillis: Long?): String {
    if (timeMillis == null || timeMillis <= 0L) return "尚未翻阅"
    val diffSec = ((System.currentTimeMillis() - timeMillis) / 1000L).coerceAtLeast(0L)
    val diffMin = diffSec / 60L
    if (diffMin < 1L) return "刚刚读过"
    if (diffMin < 60L) return "$diffMin 分钟前读过"
    val diffHours = diffMin / 60L
    if (diffHours < 24L) return "$diffHours 小时前读过"
    val diffDays = diffHours / 24L
    if (diffDays < 7L) return "$diffDays 天前读过"
    val dt = Instant.ofEpochMilli(timeMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    return "${dt.monthValue}月${dt.dayOfMonth}日读过"
}

internal fun contrastRatio(foreground: Color, background: Color): Float {
    val l1 = maxOf(foreground.luminance(), background.luminance())
    val l2 = minOf(foreground.luminance(), background.luminance())
    return (l1 + 0.05f) / (l2 + 0.05f)
}

/**
 * 在 OKLCH 感知空间统一精炼封面色相与彩度：
 * - 极浅粉彩（如樱花粉）提升质感彩度并收敛至温柔山茶玫瑰色相，避免压暗后变成灰浊暗紫；
 * - 高明度柠檬黄系收敛至温润蜜金琥珀，避免压暗变成泥褐色；
 * - 其余绿/青/蓝/红等色相完整保留真实色感。
 */
internal fun refineHeroOklchSeed(rawColor: Color): Triple<Double, Double, Double> {
    val (l0, c0, h0) = OklabSpace.colorToOklch(rawColor)
    val isYellowLime = h0 in 82.0..118.0 && l0 >= 0.72
    val isPaleLimeGreen = h0 in 118.0..132.0 && l0 >= 0.82
    val isPastelPink = l0 >= 0.76 && (h0 >= 315.0 || h0 <= 20.0)
    return when {
        isYellowLime -> Triple(0.58, 0.135, 72.0)
        isPaleLimeGreen -> Triple(
            0.54,
            (c0 * 1.15).coerceIn(0.115, 0.145),
            (h0 + 12.0).coerceAtLeast(134.0),
        )
        isPastelPink -> Triple(
            0.56,
            (c0 * 1.65).coerceIn(0.125, 0.150),
            if (h0 in 315.0..352.0) 352.0 else h0,
        )
        else -> Triple(
            (l0 * 0.88).coerceIn(0.42, 0.57),
            (c0 * 1.12).coerceIn(0.080, 0.155),
            h0,
        )
    }
}

/**
 * 从书籍封面主色推导适合直接贴于日间亮面/夜间暗面玻璃上的清新可读强调色：
 * 与 [deriveHeroActionPalette] 共享同一套 OKLCH 色彩精炼规则，确保最近阅读进度条与主卡胶囊视觉完全统一。
 */
internal fun deriveHeroAccentColor(rawColor: Color, isLight: Boolean): Color {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(rawColor.toArgb(), hsv)
    if (hsv[1] < 0.08f) {
        return if (isLight) Color(0xFF4C5261) else Color(0xFFB5BBC9)
    }
    val (baseL, baseC, hueDeg) = refineHeroOklchSeed(rawColor)
    var targetL = if (isLight) baseL.coerceIn(0.40, 0.56) else (baseL + 0.16).coerceIn(0.68, 0.82)
    val targetC = if (isLight) baseC.coerceIn(0.080, 0.145) else (baseC * 0.86).coerceIn(0.070, 0.125)
    var candidate = OklabSpace.oklchToColor(targetL, targetC, hueDeg)
    val referenceSurface = if (isLight) Color(0xFFEAECEF) else Color(0xFF1D1F26)
    val minContrast = if (isLight) 3.4f else 4.5f
    var step = 0
    while (contrastRatio(candidate, referenceSurface) < minContrast && step < 10) {
        targetL = if (isLight) (targetL - 0.025).coerceAtLeast(0.28) else (targetL + 0.025).coerceAtMost(0.92)
        candidate = OklabSpace.oklchToColor(targetL, targetC, hueDeg)
        step++
    }
    return candidate
}

/**
 * 胶囊主操作按钮 + 外围同心进度环：
 * 进度环紧贴胶囊外缘，从左侧（9 点钟）起沿逆时针绕行，已读弧线使用浅一层高亮度主题色，
 * 未读底轨采用同色系柔雾槽（日间轻浅雾灰、夜间半透明暗调磨砂槽），内部实心胶囊使用更深一层纯正主题色居中显示「继续阅读 · 百分比」。
 */
@Composable
internal fun CapsulePerimeterProgressButton(
    progress: Float,
    progressPercent: Int,
    actionPalette: HeroActionPalette,
    outerHeight: Dp,
    ringStroke: Dp,
    compactScale: Float,
    modifier: Modifier = Modifier,
) {
    val trackPath = remember { Path() }
    val segmentPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }
    // 紧贴外环内缘且微压 0.25dp，防止高分屏抗锯齿产生细微缝隙
    val capsuleInset = (ringStroke - 0.25.dp).coerceAtLeast(1.dp)
    val capsuleShape = RoundedCornerShape(percent = 50)

    Box(
        modifier = modifier
            .height(outerHeight),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = ringStroke.toPx()
            val inset = strokePx / 2f
            val left = inset
            val top = inset
            val right = (size.width - inset).coerceAtLeast(left + 2f)
            val bottom = (size.height - inset).coerceAtLeast(top + 2f)
            val trackHeight = (bottom - top).coerceAtLeast(2f)
            val r = trackHeight / 2f
            val xL = left + r
            val xR = (right - r).coerceAtLeast(xL)
            val cy = (top + bottom) * 0.5f
            val leftOval = Rect(left, top, left + 2f * r, bottom)
            val rightOval = Rect(right - 2f * r, top, right, bottom)

            trackPath.reset()
            trackPath.moveTo(left, cy)
            trackPath.arcTo(leftOval, startAngleDegrees = 180f, sweepAngleDegrees = -90f, forceMoveTo = false)
            trackPath.lineTo(xR, bottom)
            trackPath.arcTo(rightOval, startAngleDegrees = 90f, sweepAngleDegrees = -180f, forceMoveTo = false)
            trackPath.lineTo(xL, top)
            trackPath.arcTo(leftOval, startAngleDegrees = -90f, sweepAngleDegrees = -90f, forceMoveTo = false)
            trackPath.close()

            drawPath(
                path = trackPath,
                color = actionPalette.ringUnreached,
                style = Stroke(width = strokePx),
            )

            val fraction = progress.coerceIn(0f, 1f)
            if (fraction >= 0.996f) {
                drawPath(
                    path = trackPath,
                    color = actionPalette.ringProgress,
                    style = Stroke(width = strokePx),
                )
            } else if (fraction > 0.004f) {
                pathMeasure.setPath(trackPath, forceClosed = true)
                val totalLen = pathMeasure.length
                if (totalLen > 0f) {
                    segmentPath.reset()
                    pathMeasure.getSegment(
                        startDistance = 0f,
                        stopDistance = totalLen * fraction,
                        destination = segmentPath,
                        startWithMoveTo = true,
                    )
                    drawPath(
                        path = segmentPath,
                        color = actionPalette.ringProgress,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(capsuleInset)
                .clip(capsuleShape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(actionPalette.ctaContainer, actionPalette.ctaContainerEnd),
                    ),
                ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = actionPalette.ctaContent,
                modifier = Modifier.size((15f * compactScale).dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "继续阅读 · $progressPercent%",
                color = actionPalette.ctaContent,
                fontSize = (12.4f * compactScale).coerceIn(11f, 13.5f).sp,
                lineHeight = (15f * compactScale).sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }
    }
}

internal data class HeroActionPalette(
    val accent: Color,
    val ringProgress: Color,
    val ringUnreached: Color,
    val ctaContainer: Color,
    val ctaContainerEnd: Color,
    val ctaContent: Color,
)

@Composable
internal fun rememberAnimatedHeroColor(
    target: Color,
    isLight: Boolean,
    isVisibleState: State<Boolean>,
): Color {
    // 切换深浅色时按 isLight 重置插值起点，保证日夜切换首帧对比度准确；换书封面时 340ms 平滑过渡
    val anim = remember(isLight) { Animatable(target) }
    LaunchedEffect(target, isLight, isVisibleState) {
        if (anim.value != target) {
            if (!isVisibleState.value) {
                anim.snapTo(target)
            } else {
                anim.animateTo(target, animationSpec = tween(durationMillis = 340))
            }
        }
    }
    return anim.value
}

@Composable
internal fun rememberAnimatedHeroActionPalette(
    target: HeroActionPalette,
    isLight: Boolean,
    isVisibleState: State<Boolean>,
): HeroActionPalette = HeroActionPalette(
    accent = rememberAnimatedHeroColor(target.accent, isLight, isVisibleState),
    ringProgress = rememberAnimatedHeroColor(target.ringProgress, isLight, isVisibleState),
    ringUnreached = rememberAnimatedHeroColor(target.ringUnreached, isLight, isVisibleState),
    ctaContainer = rememberAnimatedHeroColor(target.ctaContainer, isLight, isVisibleState),
    ctaContainerEnd = rememberAnimatedHeroColor(target.ctaContainerEnd, isLight, isVisibleState),
    ctaContent = rememberAnimatedHeroColor(target.ctaContent, isLight, isVisibleState),
)

/**
 * 推导主卡片胶囊与外围进度环的日夜分治配色（方案 1：全站统一纯白文字 + 内深外浅层次）：
 * - 内部实心胶囊：OKLCH 宝石质感纯正主题色，全程保证纯白文字与图标的高对比可读性；
 * - 外围进度环：浅一阶同色系清透光弧，日间强制保证相对玻璃卡片 >= 1.85 对比度，杜绝外环隐形或比未读槽更淡。
 */
internal fun deriveHeroActionPalette(
    rawColor: Color,
    fallbackPrimary: Color = Color(0xFF6B7B93),
    isLight: Boolean,
): HeroActionPalette {
    val rawHsv = FloatArray(3)
    AndroidColor.colorToHSV(rawColor.toArgb(), rawHsv)
    val baseColor = if (rawHsv[1] < 0.08f) fallbackPrimary else rawColor

    val baseHsv = FloatArray(3)
    AndroidColor.colorToHSV(baseColor.toArgb(), baseHsv)
    val isNeutral = baseHsv[1] < 0.08f
    val accent = deriveHeroAccentColor(baseColor, isLight)

    if (isNeutral) {
        return if (isLight) {
            HeroActionPalette(
                accent = accent,
                ringProgress = Color(0xFF98A1B5),
                ringUnreached = Color(0xFFDCDEE5).copy(alpha = 0.92f),
                ctaContainer = Color(0xFF4C5261),
                ctaContainerEnd = Color(0xFF3F4452),
                ctaContent = Color.White,
            )
        } else {
            HeroActionPalette(
                accent = accent,
                ringProgress = Color(0xFFB5BBC9),
                ringUnreached = Color(0xFF3E414C).copy(alpha = 0.56f),
                ctaContainer = Color(0xFF3E424E),
                ctaContainerEnd = Color(0xFF323640),
                ctaContent = Color.White,
            )
        }
    }

    val (seedL, seedC, hueDeg) = refineHeroOklchSeed(baseColor)

    if (isLight) {
        var capL = seedL
        val capC = seedC
        var ctaContainer = OklabSpace.oklchToColor(capL, capC, hueDeg)
        var step = 0
        while (contrastRatio(Color.White, ctaContainer) < 4.15f && step < 12) {
            capL = (capL - 0.02).coerceAtLeast(0.32)
            ctaContainer = OklabSpace.oklchToColor(capL, capC, hueDeg)
            step++
        }
        val ctaContainerEnd = OklabSpace.oklchToColor(
            l = (capL - 0.045).coerceAtLeast(0.28),
            c = (capC + 0.008).coerceAtMost(0.165),
            hueDeg = hueDeg,
        )

        var ringL = (capL + 0.19).coerceAtMost(0.76)
        val ringC = (capC * 0.78).coerceIn(0.070, 0.125)
        var ringProgress = OklabSpace.oklchToColor(ringL, ringC, hueDeg)
        val lightCardSurface = Color(0xFFF5F6F8)
        var ringStep = 0
        while (contrastRatio(lightCardSurface, ringProgress) < 1.85f && ringL > capL + 0.08 && ringStep < 8) {
            ringL = (ringL - 0.02).coerceAtLeast(capL + 0.08)
            ringProgress = OklabSpace.oklchToColor(ringL, ringC, hueDeg)
            ringStep++
        }
        val ringUnreached = lerpColor(Color(0xFFDDDFE6), ringProgress, 0.14f).copy(alpha = 0.94f)

        return HeroActionPalette(
            accent = accent,
            ringProgress = ringProgress,
            ringUnreached = ringUnreached,
            ctaContainer = ctaContainer,
            ctaContainerEnd = ctaContainerEnd,
            ctaContent = Color.White,
        )
    }

    // 深色模式：统一纯白文字 + 低眩光宝石质感内胶囊 + 柔和亮色外环
    var capL = seedL.coerceAtMost(0.55)
    val capC = (seedC * 0.90).coerceIn(0.070, 0.130)
    var ctaContainer = OklabSpace.oklchToColor(capL, capC, hueDeg)
    var step = 0
    while (contrastRatio(Color.White, ctaContainer) < 4.55f && step < 12) {
        capL = (capL - 0.02).coerceAtLeast(0.30)
        ctaContainer = OklabSpace.oklchToColor(capL, capC, hueDeg)
        step++
    }
    val ctaContainerEnd = OklabSpace.oklchToColor(
        l = (capL - 0.04).coerceAtLeast(0.25),
        c = (capC + 0.006).coerceAtMost(0.135),
        hueDeg = hueDeg,
    )

    val ringProgress = OklabSpace.oklchToColor(
        l = 0.78,
        c = (capC * 0.92).coerceIn(0.075, 0.130),
        hueDeg = hueDeg,
    )
    val ringUnreached = lerpColor(Color(0xFF363842), ringProgress, 0.18f).copy(alpha = 0.56f)

    return HeroActionPalette(
        accent = accent,
        ringProgress = ringProgress,
        ringUnreached = ringUnreached,
        ctaContainer = ctaContainer,
        ctaContainerEnd = ctaContainerEnd,
        ctaContent = Color.White,
    )
}

