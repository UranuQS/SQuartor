package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.R
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StatsEchoCoverFilter
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27PrecisionSlider
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27ElevatedDockSurface
import com.squartor.reader.ui.glass.LocalGlassSurfaceDark
import com.squartor.reader.ui.glass.glassSceneBackdrop
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

internal val CURATED_CUSTOM_PRESETS: List<Pair<String, Int>> = listOf(
    "酒红" to 0xFF9E3A4A.toInt(),
    "晴海" to 0xFF2F6DB8.toInt(),
    "苍翠" to 0xFF2D7D5E.toInt(),
    "琥珀" to 0xFFB8742A.toInt(),
    "暮紫" to 0xFF6B53A8.toInt(),
    "石墨" to 0xFF566270.toInt(),
)

/**
 * 「外观与材质」子页：
 * - 统一 `SubPageScaffold` 大标题吸顶折叠 + 顶部同源日/夜占位图实景液态玻璃预览窗；
 * - 按参考分组规范精简为 2 张午夜蓝/玉瓷玻璃分组卡：
 *   1. 「显示与配色」：深浅模式（含定时步进器展开）、全局主题色（含自定义色轮展开）、海报墙外围滤镜；
 *   2. 「材质与光学」：界面材质 + 全宽胶囊「模糊与通透」滑块。
 */
@Composable
internal fun AppearanceAndGlassSubPage(
    style: ReadingStyle,
    palette: AppPalette,
    @Suppress("UNUSED_PARAMETER") books: List<BookEntry>,
    wallpaperSeedColor: Color?,
    onUpdateStyle: (ReadingStyle) -> Unit,
    onSetThemeColorSource: (ThemeColorSource) -> Unit,
    onSetCustomThemeColor: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val currentStyle by rememberUpdatedState(style)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val accentPalette = rememberSettingsAccentPalette(palette)
    var uiFontStatusHint by remember { mutableStateOf<String?>(null) }
    val uiFontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val imported = com.squartor.reader.ui.theme.importCustomUiFontFromUri(context, uri)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (imported != null) {
                    val prevPath = currentStyle.appFontPath
                    onUpdateStyle(
                        currentStyle.copy(
                            appFontName = imported.displayName,
                            appFontPath = imported.filePath,
                        ),
                    )
                    if (prevPath != null && prevPath != imported.filePath) {
                        com.squartor.reader.ui.theme.deleteManagedUiFontFileIfOwned(context, prevPath)
                    }
                    uiFontStatusHint = null
                } else {
                    uiFontStatusHint = "无法解析所选文件，请选择有效的 .ttf 或 .otf 字体"
                }
            }
        }
    }

    var isScrubbingBlur by remember { mutableStateOf(false) }
    var localBlur by remember { mutableFloatStateOf(style.glassBlurLevel) }
    var previewDarkOverride by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(style.glassBlurLevel) {
        if (!isScrubbingBlur) localBlur = style.glassBlurLevel
    }
    LaunchedEffect(style.brightnessMode) {
        previewDarkOverride = null
    }

    val previewStyle = remember(style, localBlur) {
        style.copy(glassBlurLevel = localBlur)
    }
    val previewIsDark = previewDarkOverride ?: !palette.isLight
    val previewPalette = remember(palette, previewIsDark) {
        if (previewIsDark == !palette.isLight) {
            palette
        } else {
            buildPaletteFromSeed(
                seed = palette.primary,
                isLight = !previewIsDark,
                label = palette.label,
                id = palette.id,
            )
        }
    }

    val brightnessOptions = remember {
        listOf(
            AppBrightnessMode.system to "跟随系统",
            AppBrightnessMode.light to "浅色",
            AppBrightnessMode.dark to "深色",
            AppBrightnessMode.scheduled to "定时切换",
        )
    }
    val sourceOptions = remember {
        listOf(
            ThemeColorSource.bookCover to ThemeColorSource.bookCover.label,
            ThemeColorSource.wallpaper to ThemeColorSource.wallpaper.label,
            ThemeColorSource.custom to ThemeColorSource.custom.label,
        )
    }
    val echoFilterOptions = remember {
        StatsEchoCoverFilter.entries.map { it to it.label }
    }
    val posterLayoutOptions = remember {
        com.squartor.reader.model.StatsPosterLayoutMode.entries.map { it to it.label }
    }

    val activeSeedPreview = when (style.themeColorSource) {
        ThemeColorSource.bookCover -> palette.primary
        ThemeColorSource.wallpaper -> wallpaperSeedColor ?: AppThemeId.wallpaper.seedColor
        ThemeColorSource.custom -> style.customThemeColorValue?.let { Color(it) } ?: AppThemeId.wine.seedColor
    }

    val sliderTitle = "模糊与通透"
    val sliderPct = (localBlur.coerceIn(0f, 1f) * 100f).roundToInt()
    val sliderTierText = when {
        sliderPct <= 10 -> "通透"
        sliderPct >= 85 -> "柔和"
        else -> "标准"
    }

    SubPageScaffold(
        title = "外观与材质",
        palette = palette,
        onBack = onBack,
        sectionSpacing = 20.dp,
        headerGap = 14.dp,
        bottomPadding = 20.dp,
    ) {
        // 顶部实景预览窗（使用与设置主页同源的日/夜占位图，实时呈现材质与模糊度变化；静置/滚动时自动烘焙为静态位图）
        HonestLiquidGlassLivePreview(
            previewStyle = previewStyle,
            previewPalette = previewPalette,
            previewIsDark = previewIsDark,
            isLiveEditing = isScrubbingBlur,
            onTogglePreviewTheme = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                previewDarkOverride = !previewIsDark
            },
        )

        // 分组 1：材质与光学（L1 Tonal 分组容器）
        SettingsTonalSection(
            header = "材质与光学",
            palette = palette,
        ) {
            SettingsPillSliderRow(
                title = sliderTitle,
                value = localBlur,
                valueRange = 0f..1f,
                valueLabel = "$sliderTierText · $sliderPct%",
                palette = palette,
                sliderContentDescription = sliderTitle,
                openCanvas = false,
                onValueChange = { raw ->
                    isScrubbingBlur = true
                    val next = snapGlassLevel(raw)
                    val prev = snapGlassLevel(localBlur)
                    if (next != prev && (next == 0f || next == 0.5f || next == 1f)) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    localBlur = next
                },
                onValueChangeFinished = {
                    isScrubbingBlur = false
                    val committed = snapGlassLevel(localBlur)
                    if (committed != currentStyle.glassBlurLevel) {
                        onUpdateStyle(
                            currentStyle.copy(
                                glassBlurLevel = committed,
                            ),
                        )
                    }
                },
            )
        }

        // 分组 2：显示与配色（L1 Tonal 分组容器，行内边距 16.dp，零嵌套小框）
        SettingsTonalSection(
            header = "显示与配色",
            palette = palette,
        ) {
            SettingsPickerRow(
                title = "深浅模式",
                options = brightnessOptions,
                selected = style.brightnessMode,
                palette = palette,
                openCanvas = false,
                optionIconProvider = { mode ->
                    when (mode) {
                        AppBrightnessMode.system -> SquartorIcons.SettingsBrightness
                        AppBrightnessMode.light -> SquartorIcons.LightMode
                        AppBrightnessMode.dark -> SquartorIcons.DarkMode
                        AppBrightnessMode.scheduled -> SquartorIcons.Schedule
                    }
                },
                onSelect = { nextMode ->
                    if (nextMode != currentStyle.brightnessMode) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onUpdateStyle(currentStyle.copy(brightnessMode = nextMode))
                    }
                },
            )
            AnimatedVisibility(
                visible = style.brightnessMode == AppBrightnessMode.scheduled,
                enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
                    ScheduledHourStepperRow(
                        label = "白天开始",
                        hour = style.dayStartHour,
                        palette = palette,
                        openCanvas = false,
                        onHourChange = { nextHour ->
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onUpdateStyle(currentStyle.copy(dayStartHour = nextHour))
                        },
                    )
                    SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
                    ScheduledHourStepperRow(
                        label = "夜间开始",
                        hour = style.nightStartHour,
                        palette = palette,
                        openCanvas = false,
                        onHourChange = { nextHour ->
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onUpdateStyle(currentStyle.copy(nightStartHour = nextHour))
                        },
                    )
                }
            }

            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPickerRow(
                title = "全局主题色",
                options = sourceOptions,
                selected = style.themeColorSource,
                leadingSwatchColor = activeSeedPreview,
                palette = palette,
                openCanvas = false,
                optionIconProvider = { src ->
                    when (src) {
                        ThemeColorSource.bookCover -> SquartorIcons.AutoStories
                        ThemeColorSource.wallpaper -> SquartorIcons.Wallpaper
                        ThemeColorSource.custom -> SquartorIcons.Palette
                    }
                },
                onSelect = { src ->
                    if (src != currentStyle.themeColorSource) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onSetThemeColorSource(src)
                },
            )
            AnimatedVisibility(
                visible = style.themeColorSource == ThemeColorSource.custom,
                enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        InlineHsvColorWheelPicker(
                            currentArgb = style.customThemeColorValue ?: AppThemeId.wine.seedColor.toArgb(),
                            recentColors = style.recentCustomColors,
                            palette = accentPalette,
                            onColorPicked = onSetCustomThemeColor,
                        )
                    }
                }
            }

            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPickerRow(
                title = "海报墙外围滤镜",
                options = echoFilterOptions,
                selected = style.statsEchoCoverFilter,
                palette = palette,
                openCanvas = false,
                onSelect = { nextFilter ->
                    if (nextFilter != currentStyle.statsEchoCoverFilter) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onUpdateStyle(currentStyle.copy(statsEchoCoverFilter = nextFilter))
                    }
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsPickerRow(
                title = "海报墙排布方式",
                options = posterLayoutOptions,
                selected = style.statsPosterLayoutMode,
                palette = palette,
                openCanvas = false,
                onSelect = { nextLayout ->
                    if (nextLayout != currentStyle.statsPosterLayoutMode) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onUpdateStyle(currentStyle.copy(statsPosterLayoutMode = nextLayout))
                    }
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            UiFontImportRow(
                customFontName = style.appFontName,
                hasCustomFont = !style.appFontPath.isNullOrBlank(),
                errorHint = uiFontStatusHint,
                palette = palette,
                accentColor = accentPalette.accentText,
                onPickFont = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    uiFontPickerLauncher.launch(
                        arrayOf(
                            "font/ttf",
                            "font/otf",
                            "application/x-font-ttf",
                            "application/x-font-opentype",
                            "application/octet-stream",
                            "*/*",
                        ),
                    )
                },
                onResetDefault = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    val prevPath = currentStyle.appFontPath
                    onUpdateStyle(currentStyle.copy(appFontName = null, appFontPath = null))
                    com.squartor.reader.ui.theme.deleteManagedUiFontFileIfOwned(context, prevPath)
                    uiFontStatusHint = null
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsToggleRow(
                title = "应用内繁体转简体",
                checked = style.convertAppTraditionalToSimplified,
                palette = palette,
                openCanvas = false,
                onCheckedChange = { enabled ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateStyle(currentStyle.copy(convertAppTraditionalToSimplified = enabled))
                },
            )
            SettingsRowDivider(palette, startIndent = 16.dp, endIndent = 16.dp)
            SettingsToggleRow(
                title = "瀑布流隐藏 R18 封面",
                checked = style.hideR18InWaterfall,
                palette = palette,
                openCanvas = false,
                onCheckedChange = { enabled ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateStyle(currentStyle.copy(hideR18InWaterfall = enabled))
                },
            )
        }
    }
}

@Composable
private fun UiFontImportRow(
    customFontName: String?,
    hasCustomFont: Boolean,
    errorHint: String?,
    palette: AppPalette,
    accentColor: Color,
    onPickFont: () -> Unit,
    onResetDefault: () -> Unit,
) {
    val pillBg = if (palette.isLight) Color(0xFF131826).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.09f)
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "应用界面字体",
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                Text(
                    text = if (hasCustomFont && !customFontName.isNullOrBlank()) {
                        customFontName
                    } else {
                        "默认 · Inter + 系统中文"
                    },
                    color = palette.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            if (hasCustomFont) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(pillBg, CircleShape)
                        .glassPressable(
                            onClick = onResetDefault,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = !palette.isLight,
                            contentDescription = "恢复默认界面字体",
                        )
                        .padding(horizontal = 11.dp),
                ) {
                    Text(
                        text = "恢复默认",
                        color = palette.text.copy(alpha = 0.82f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = if (palette.isLight) 0.12f else 0.18f), CircleShape)
                    .glassPressable(
                        onClick = onPickFont,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = !palette.isLight,
                        contentDescription = "导入本地界面字体",
                    )
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = if (hasCustomFont) "更换" else "导入字体",
                    color = accentColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        if (!errorHint.isNullOrBlank()) {
            Text(
                text = errorHint,
                color = com.squartor.reader.ui.theme.SquartorSurfaces.danger(palette.isLight),
                fontSize = 12.sp,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun ScheduledHourStepperRow(
    label: String,
    hour: Int,
    palette: AppPalette,
    openCanvas: Boolean = false,
    onHourChange: (Int) -> Unit,
) {
    val safeHour = hour.coerceIn(0, 23)
    val pillBg = if (palette.isLight) Color(0xFF131826).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.09f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 50.dp)
            .padding(horizontal = if (openCanvas) 0.dp else 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(pillBg, CircleShape)
                    .glassPressable(
                        onClick = { onHourChange((safeHour + 23) % 24) },
                        shape = CircleShape,
                        tier = GlassPressTier.Orb,
                        isDarkSurface = !palette.isLight,
                        contentDescription = "减少$label",
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SquartorIcons.Remove,
                    contentDescription = "减少$label",
                    tint = palette.text,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = String.format(Locale.US, "%02d:00", safeHour),
                color = palette.text,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                style = TabularNumStyle,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(48.dp),
            )
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(pillBg, CircleShape)
                    .glassPressable(
                        onClick = { onHourChange((safeHour + 1) % 24) },
                        shape = CircleShape,
                        tier = GlassPressTier.Orb,
                        isDarkSurface = !palette.isLight,
                        contentDescription = "增加$label",
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SquartorIcons.Add,
                    contentDescription = "增加$label",
                    tint = palette.text,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * 同源日/夜占位图实时材质预览窗（高 152dp，圆角 22dp 匹配下方所有玻璃卡片）：
 * - 直接复用设置主页占位图，实时呈现材质与模糊度变化；
 * - 始终保持实时预览子树挂载，依赖 `previewPreBlur` 的 `contentSignature` 跳过静置期重复烘焙，
 *   彻底消除按下/拖动模糊度滑块时卸载重建预览子树导致的 1~2 帧闪烁。
 */
@Composable
internal fun HonestLiquidGlassLivePreview(
    previewStyle: ReadingStyle,
    previewPalette: AppPalette,
    previewIsDark: Boolean,
    isLiveEditing: Boolean = false,
    onTogglePreviewTheme: () -> Unit,
) {
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val artworkBackdrop = rememberGlassSceneBackdrop()
    val previewPreBlurScale = com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(
        blurLevel = previewStyle.glassBlurLevel.coerceAtLeast(0.05f),
        liquidPreBlurScale = com.squartor.reader.ui.glass.RenderPerfLabState.preBlurResolution.scale,
    )
    val previewPreBlurDp = com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(
        blurLevel = previewStyle.glassBlurLevel,
    ).coerceAtLeast(0.75f)
    val usePreviewPreBlur = !isRobolectric &&
        previewPreBlurScale > 0f &&
        previewPreBlurDp > 0.01f
    val previewPreBlur = com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop(
        enabled = usePreviewPreBlur,
    )
    val previewControlBackdrop = if (usePreviewPreBlur && previewPreBlur.backdrop != null) {
        previewPreBlur.backdrop
    } else {
        artworkBackdrop
    }
    val previewPreBlurredHolders = remember(usePreviewPreBlur, previewPreBlur) {
        if (usePreviewPreBlur && previewPreBlur.backdrop != null) listOf(previewPreBlur) else emptyList()
    }
    val previewPreBlurredLayers = remember(usePreviewPreBlur, previewPreBlur) {
        if (usePreviewPreBlur && previewPreBlur.backdrop != null) listOf(previewPreBlur.outputLayer) else emptyList()
    }
    val artworkCoordsRef = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    LaunchedEffect(usePreviewPreBlur, previewPreBlur, previewIsDark) {
        if (usePreviewPreBlur) {
            withFrameNanos { }
            previewPreBlur.notifyReadyIfBaked()
        }
    }
    val cardShape = RoundedCornerShape(22.dp)
    val previewLight = !previewIsDark
    val previewHalo = remember(previewLight) {
        glassLegibleTextShadow(isLight = previewLight, subtle = true)
    }
    val nightBlendState = animateFloatAsState(
        targetValue = if (previewIsDark) 1f else 0f,
        animationSpec = tween(
            durationMillis = 480,
            easing = FastOutSlowInEasing,
        ),
        label = "previewHeroNightBlend",
    )
    val isNightBlendSettled by remember(previewIsDark) {
        derivedStateOf {
            (previewIsDark && nightBlendState.value >= 0.995f) ||
                (!previewIsDark && nightBlendState.value <= 0.005f)
        }
    }
    val previewRimHeroTint = SettingsHeroTheme.primary
    val previewRimBrush = remember(previewIsDark, previewRimHeroTint) {
        if (!previewIsDark) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.84f),
                    androidx.compose.ui.graphics.lerp(Color(0xFF8AA0C8), previewRimHeroTint, 0.75f).copy(alpha = 0.22f),
                ),
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.26f),
                    Color.White.copy(alpha = 0.08f),
                ),
            )
        }
    }

    CompositionLocalProvider(
        LocalGlassSurfaceDark provides previewIsDark,
        LocalReadingStyle provides previewStyle,
        LocalVitroBackdrop provides null,
        LocalKyantBackdrop provides null,
        com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops provides previewPreBlurredHolders,
        com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers provides previewPreBlurredLayers,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .clip(cardShape)
                .border(0.7.dp, previewRimBrush, cardShape),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                    // Layer 1: Settings Hero artwork (shared pre-decoded lossless PNG cache, 0-recomposition)
                    val heroPainter = rememberSettingsHeroPainter(R.drawable.settings_hero)
                    val staticHeroSourceLayer = if (usePreviewPreBlur) rememberGraphicsLayer() else null
                    val staticHeroCache = remember {
                        object {
                            var recorded: Boolean = false
                            var w: Int = -1
                            var h: Int = -1
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { coords -> artworkCoordsRef[0] = coords }
                            .drawWithContent {
                                drawContent()
                                if (usePreviewPreBlur && staticHeroSourceLayer != null) {
                                    val wPx = size.width.roundToInt()
                                    val hPx = size.height.roundToInt()
                                    if (wPx > 4 && hPx > 4) {
                                        if (!staticHeroCache.recorded ||
                                            staticHeroCache.w != wPx ||
                                            staticHeroCache.h != hPx
                                        ) {
                                            staticHeroSourceLayer.record(
                                                size = androidx.compose.ui.unit.IntSize(wPx, hPx),
                                            ) {
                                                this@drawWithContent.drawContent()
                                            }
                                            staticHeroCache.recorded = true
                                            staticHeroCache.w = wPx
                                            staticHeroCache.h = hPx
                                        }
                                        val pSig = ((if (previewIsDark) 1L else 0L) * 31L +
                                            (previewPreBlurDp * 100f).roundToInt().toLong()) * 31L +
                                            (nightBlendState.value * 200f).roundToInt().toLong()
                                        previewPreBlur.bakeFromLayer(
                                            drawScope = this,
                                            sourceLayer = staticHeroSourceLayer,
                                            fullResBlurPx = previewPreBlurDp.dp.toPx(),
                                            downsampleScale = previewPreBlurScale,
                                            sourceCoords = artworkCoordsRef[0],
                                            minBakeIntervalMs = if (!isNightBlendSettled) 16L else 60_000L,
                                            contentSignature = pSig,
                                        )
                                    }
                                }
                            }
                            .then(
                                if (usePreviewPreBlur) {
                                    Modifier
                                } else {
                                    Modifier.glassSceneBackdrop(artworkBackdrop)
                                },
                            ),
                    ) {
                        Image(
                            painter = heroPainter,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = BiasAlignment(horizontalBias = 0.26f, verticalBias = -0.22f),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Layer 2A: Floating top-right Light/Dark preview toggle orb
                    // Route all 3 preview glass surfaces through the already-warm single-pass AGSL
                    // pipeline (`isInteractive = false`) instead of spawning 3 heavy Vitro GlassNodes.
                    val previewToggleInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 10.dp, end = 10.dp)
                            .size(34.dp)
                            .glassPressable(
                                onClick = onTogglePreviewTheme,
                                shape = CircleShape,
                                tier = GlassPressTier.Orb,
                                isDarkSurface = previewIsDark,
                                contentDescription = if (previewIsDark) "预览切换浅色" else "预览切换深色",
                            )
                            .ios27ElevatedDockSurface(
                                shape = CircleShape,
                                palette = previewPalette,
                                style = previewStyle,
                                backdrop = previewControlBackdrop,
                                shadowScale = 0.55f,
                                isInteractive = false,
                                showFingerHighlight = false,
                                interactionSource = previewToggleInteraction,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (previewIsDark) SquartorIcons.DarkMode else SquartorIcons.LightMode,
                            contentDescription = null,
                            tint = previewPalette.text.copy(alpha = 0.88f),
                            modifier = Modifier.size(16.5.dp),
                        )
                    }

                    // Layer 2B: Floating bottom live SQuartor Liquid Glass Dock (在读 / 书架 / 统计 / 设置) + Side Orb ([🔍])
                    val previewDockItems = remember {
                        listOf(
                            SquartorIcons.MenuBook to "在读",
                            SquartorIcons.CollectionsBookmark to "书架",
                            SquartorIcons.BarChart to "统计",
                            SquartorIcons.Settings to "设置",
                        )
                    }
                    val activePillBg = if (previewIsDark) {
                        Color.White.copy(alpha = 0.16f)
                    } else {
                        Color.Black.copy(alpha = 0.085f)
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .ios27ElevatedDockSurface(
                                    shape = CircleShape,
                                    palette = previewPalette,
                                    style = previewStyle,
                                    backdrop = previewControlBackdrop,
                                    shadowScale = 0.70f,
                                    isInteractive = false,
                                    showFingerHighlight = false,
                                )
                                .padding(horizontal = 5.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            previewDockItems.forEachIndexed { idx, (icon, label) ->
                                val selected = idx == 0
                                val itemTint = if (selected) {
                                    if (previewIsDark) Color.White else previewPalette.primary
                                } else {
                                    previewPalette.text.copy(alpha = 0.72f)
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .then(if (selected) Modifier.background(activePillBg, CircleShape) else Modifier),
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = itemTint,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.height(1.dp))
                                    Text(
                                        text = label,
                                        color = itemTint,
                                        fontSize = 9.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        style = TextStyle(shadow = previewHalo),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .ios27ElevatedDockSurface(
                                    shape = CircleShape,
                                    palette = previewPalette,
                                    style = previewStyle,
                                    backdrop = previewControlBackdrop,
                                    shadowScale = 0.70f,
                                    isInteractive = false,
                                    showFingerHighlight = false,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = SquartorIcons.Search,
                                contentDescription = null,
                                tint = previewPalette.text.copy(alpha = 0.88f),
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                }
        }
    }
}

internal fun parseHexColorInput(raw: String): Int? {
    val cleaned = raw.trim().removePrefix("#").trim()
    val hex6 = when (cleaned.length) {
        3 -> buildString(6) {
            for (ch in cleaned) {
                append(ch)
                append(ch)
            }
        }
        6 -> cleaned
        else -> return null
    }
    if (!hex6.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    val rgb = hex6.toIntOrNull(16) ?: return null
    return (0xFF000000.toInt()) or rgb
}

/**
 * 原位交互式 HSV 色轮 + 亮度条 + 手动色号输入 + 精选 6 预设色 + 最近使用历史色。
 */
@Composable
internal fun InlineHsvColorWheelPicker(
    currentArgb: Int,
    recentColors: List<Int>,
    palette: AppPalette,
    onColorPicked: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val initialHsv = remember(currentArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(currentArgb, it) }
    }
    var hue by remember(currentArgb) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(currentArgb) { mutableFloatStateOf(initialHsv[1]) }
    var brightness by remember(currentArgb) { mutableFloatStateOf(initialHsv[2].coerceIn(0.25f, 1f)) }

    fun emitColor(h: Float, s: Float, v: Float) {
        val argb = AndroidColor.HSVToColor(floatArrayOf(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0.25f, 1f)))
        onColorPicked(argb)
    }

    val liveColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, brightness)))
    val formattedHex = remember(liveColor) {
        String.format(Locale.US, "%06X", 0xFFFFFF and liveColor.toArgb())
    }
    var hexInput by remember { mutableStateOf(formattedHex) }
    var hexFocused by remember { mutableStateOf(false) }
    LaunchedEffect(formattedHex, hexFocused) {
        if (!hexFocused && hexInput != formattedHex) {
            hexInput = formattedHex
        }
    }
    val wheelSweepBrush = remember {
        Brush.sweepGradient(
            listOf(
                Color.Red,
                Color.Yellow,
                Color.Green,
                Color.Cyan,
                Color.Blue,
                Color.Magenta,
                Color.Red,
            ),
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(136.dp)
                    .pointerInput(brightness) {
                        fun updateFromOffset(pos: Offset) {
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val r = (minOf(size.width, size.height) * 0.5f).coerceAtLeast(1f)
                            val dx = pos.x - cx
                            val dy = pos.y - cy
                            val dist = hypot(dx, dy)
                            val nextSat = (dist / r).coerceIn(0f, 1f)
                            val angleDeg = ((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat() + 360f) % 360f
                            hue = angleDeg
                            sat = nextSat
                            emitColor(hue, sat, brightness)
                        }
                        detectTapGestures { pos ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            updateFromOffset(pos)
                        }
                    }
                    .pointerInput(brightness) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val r = (minOf(size.width, size.height) * 0.5f).coerceAtLeast(1f)
                            val dx = change.position.x - cx
                            val dy = change.position.y - cy
                            val dist = hypot(dx, dy)
                            val nextSat = (dist / r).coerceIn(0f, 1f)
                            val angleDeg = ((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat() + 360f) % 360f
                            hue = angleDeg
                            sat = nextSat
                            emitColor(hue, sat, brightness)
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = size.minDimension * 0.5f
                    drawCircle(brush = wheelSweepBrush, radius = radius)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White, Color.Transparent),
                            center = center,
                            radius = radius,
                        ),
                        radius = radius,
                    )
                    if (brightness < 0.99f) {
                        drawCircle(
                            color = Color.Black.copy(alpha = (1f - brightness).coerceIn(0f, 0.72f)),
                            radius = radius,
                        )
                    }
                    val rad = Math.toRadians(hue.toDouble())
                    val handleCenter = Offset(
                        x = center.x + (cos(rad) * radius * sat).toFloat(),
                        y = center.y + (sin(rad) * radius * sat).toFloat(),
                    )
                    drawCircle(color = Color.White, radius = 9.dp.toPx(), center = handleCenter)
                    drawCircle(color = liveColor, radius = 6.5.dp.toPx(), center = handleCenter)
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.25f),
                        radius = 9.dp.toPx(),
                        center = handleCenter,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(liveColor),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "自定义色值",
                            color = palette.text,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val hexBg = if (palette.isLight) {
                            Color(0xFF131826).copy(alpha = if (hexFocused) 0.08f else 0.05f)
                        } else {
                            Color.White.copy(alpha = if (hexFocused) 0.12f else 0.07f)
                        }
                        val hexBorder = if (hexFocused) {
                            palette.primary.copy(alpha = 0.72f)
                        } else if (palette.isLight) {
                            Color(0xFF131826).copy(alpha = 0.12f)
                        } else {
                            Color.White.copy(alpha = 0.14f)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(hexBg)
                                .border(0.8.dp, hexBorder, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "#",
                                color = palette.muted,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TabularNumStyle,
                            )
                            BasicTextField(
                                value = hexInput,
                                onValueChange = { raw ->
                                    val filtered = raw
                                        .removePrefix("#")
                                        .filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
                                        .take(6)
                                        .uppercase(Locale.US)
                                    hexInput = filtered
                                    if (filtered.length == 6) {
                                        parseHexColorInput(filtered)?.let { parsed ->
                                            val hsv = FloatArray(3).also { AndroidColor.colorToHSV(parsed, it) }
                                            hue = hsv[0]
                                            sat = hsv[1]
                                            brightness = hsv[2].coerceIn(0.25f, 1f)
                                            onColorPicked(parsed)
                                        }
                                    }
                                },
                                singleLine = true,
                                textStyle = TabularNumStyle.copy(
                                    color = palette.text,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                cursorBrush = SolidColor(palette.primary),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Characters,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        parseHexColorInput(hexInput)?.let { parsed ->
                                            val hsv = FloatArray(3).also { AndroidColor.colorToHSV(parsed, it) }
                                            hue = hsv[0]
                                            sat = hsv[1]
                                            brightness = hsv[2].coerceIn(0.25f, 1f)
                                            onColorPicked(parsed)
                                        } ?: run {
                                            hexInput = formattedHex
                                        }
                                        focusManager.clearFocus()
                                    },
                                ),
                                modifier = Modifier
                                    .width(66.dp)
                                    .semantics { contentDescription = "输入十六进制色号" }
                                    .onFocusChanged { state ->
                                        hexFocused = state.isFocused
                                        if (!state.isFocused) {
                                            parseHexColorInput(hexInput)?.let { parsed ->
                                                val hsv = FloatArray(3).also { AndroidColor.colorToHSV(parsed, it) }
                                                hue = hsv[0]
                                                sat = hsv[1]
                                                brightness = hsv[2].coerceIn(0.25f, 1f)
                                                onColorPicked(parsed)
                                            } ?: run {
                                                hexInput = formattedHex
                                            }
                                        }
                                    },
                            )
                        }
                    }
                }
                Text(
                    text = "明度",
                    color = palette.muted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Ios27PrecisionSlider(
                    value = brightness,
                    valueRange = 0.28f..1f,
                    palette = palette,
                    onValueChange = { v ->
                        brightness = v.coerceIn(0.28f, 1f)
                        emitColor(hue, sat, brightness)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CURATED_CUSTOM_PRESETS.forEach { (label, argb) ->
                val isSelected = currentArgb == argb
                CircularColorSwatchItem(
                    label = label,
                    swatchColor = Color(argb),
                    selected = isSelected,
                    palette = palette,
                    circleSize = 34.dp,
                    minWidth = 44.dp,
                    onClick = { onColorPicked(argb) },
                )
            }
        }

        if (recentColors.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "最近使用",
                    color = palette.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    recentColors.take(6).forEach { argb ->
                        val selected = argb == currentArgb
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .then(
                                    if (selected) Modifier.border(2.dp, palette.primary, CircleShape)
                                    else Modifier,
                                )
                                .padding(if (selected) 3.dp else 0.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .glassPressable(
                                    onClick = { onColorPicked(argb) },
                                    shape = CircleShape,
                                    tier = GlassPressTier.Orb,
                                    isDarkSurface = !palette.isLight,
                                ),
                        )
                    }
                }
            }
        }
    }
}
