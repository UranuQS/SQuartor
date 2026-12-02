package com.squartor.reader.ui.screens

import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.R
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StatsEchoCoverFilter
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27PrecisionSlider
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27ElevatedDockSurface
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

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
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val powerSave = LocalPowerSaveMode.current
    val accentPalette = rememberSettingsAccentPalette(palette)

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

    val topRowShape = remember { RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp) }
    val bottomRowShape = remember { RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp) }
    val singleRowShape = remember { RoundedCornerShape(22.dp) }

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
    val materialOptions = remember {
        SurfaceMaterialMode.entries.map { it to it.displayName }
    }

    val activeSeedPreview = when (style.themeColorSource) {
        ThemeColorSource.bookCover -> palette.primary
        ThemeColorSource.wallpaper -> wallpaperSeedColor ?: AppThemeId.wallpaper.seedColor
        ThemeColorSource.custom -> style.customThemeColorValue?.let { Color(it) } ?: AppThemeId.wine.seedColor
    }

    val selectedMaterial = style.surfaceMaterialMode
    val resolvedRuntimeMaterial = selectedMaterial.resolvedForRuntime(
        sdkInt = Build.VERSION.SDK_INT,
        systemPowerSave = powerSave,
    )
    val showCompatNotice = !selectedMaterial.isSupportedOnApi(Build.VERSION.SDK_INT) ||
        (powerSave && selectedMaterial != SurfaceMaterialMode.cleanMinimal)
    val materialFooter = when {
        !showCompatNotice -> "调节全局光学玻璃材质与实时背景模糊强度"
        powerSave -> "省电模式已自动切换为「${resolvedRuntimeMaterial.displayName}」。"
        else -> "当前系统版本已自动回退为「${resolvedRuntimeMaterial.displayName}」。"
    }
    val showBlurSlider = selectedMaterial != SurfaceMaterialMode.cleanMinimal
    val sliderTitle = if (selectedMaterial == SurfaceMaterialMode.frostedGlass) "模糊度" else "模糊与通透"
    val sliderPct = (localBlur.coerceIn(0f, 1f) * 100f).roundToInt()
    val sliderTierText = when {
        sliderPct <= 10 -> "通透"
        sliderPct >= 85 -> if (selectedMaterial == SurfaceMaterialMode.frostedGlass) "浓郁" else "柔和"
        else -> "标准"
    }

    SubPageScaffold(
        title = "外观与材质",
        palette = palette,
        onBack = onBack,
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

        // 分组 1：显示与配色
        IosSettingsSection(
            header = "显示与配色",
            footer = "设置深浅模式、全局强调色来源与统计海报墙外围风格",
            palette = palette,
        ) {
            SettingsPickerRow(
                title = "深浅模式",
                options = brightnessOptions,
                selected = style.brightnessMode,
                palette = palette,
                rowShape = topRowShape,
                onSelect = { nextMode ->
                    if (nextMode != currentStyle.brightnessMode) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onUpdateStyle(currentStyle.copy(brightnessMode = nextMode))
                    }
                },
            )
            AnimatedVisibility(
                visible = style.brightnessMode == AppBrightnessMode.scheduled,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
                    expandFrom = Alignment.Top,
                ) + fadeIn(tween(160)),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(tween(120)),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsRowDivider(palette)
                    ScheduledHourStepperRow(
                        label = "白天开始",
                        hour = style.dayStartHour,
                        palette = palette,
                        onHourChange = { nextHour ->
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onUpdateStyle(currentStyle.copy(dayStartHour = nextHour))
                        },
                    )
                    SettingsRowDivider(palette)
                    ScheduledHourStepperRow(
                        label = "夜间开始",
                        hour = style.nightStartHour,
                        palette = palette,
                        onHourChange = { nextHour ->
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onUpdateStyle(currentStyle.copy(nightStartHour = nextHour))
                        },
                    )
                }
            }

            SettingsRowDivider(palette)
            SettingsPickerRow(
                title = "全局主题色",
                options = sourceOptions,
                selected = style.themeColorSource,
                leadingSwatchColor = activeSeedPreview,
                palette = palette,
                onSelect = { src ->
                    if (src != currentStyle.themeColorSource) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onSetThemeColorSource(src)
                },
            )
            AnimatedVisibility(
                visible = style.themeColorSource == ThemeColorSource.custom,
                enter = fadeIn(tween(200)) + expandVertically(),
                exit = fadeOut(tween(150)) + shrinkVertically(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsRowDivider(palette)
                    Box(modifier = Modifier.padding(16.dp)) {
                        InlineHsvColorWheelPicker(
                            currentArgb = style.customThemeColorValue ?: AppThemeId.wine.seedColor.toArgb(),
                            recentColors = style.recentCustomColors,
                            palette = accentPalette,
                            onColorPicked = onSetCustomThemeColor,
                        )
                    }
                }
            }

            SettingsRowDivider(palette)
            SettingsPickerRow(
                title = "海报墙外围滤镜",
                options = echoFilterOptions,
                selected = style.statsEchoCoverFilter,
                palette = palette,
                rowShape = bottomRowShape,
                onSelect = { nextFilter ->
                    if (nextFilter != currentStyle.statsEchoCoverFilter) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onUpdateStyle(currentStyle.copy(statsEchoCoverFilter = nextFilter))
                    }
                },
            )
        }

        // 分组 2：材质与光学
        IosSettingsSection(
            header = "材质与光学",
            footer = materialFooter,
            palette = palette,
        ) {
            SettingsPickerRow(
                title = "界面材质",
                options = materialOptions,
                selected = selectedMaterial,
                palette = palette,
                rowShape = if (showBlurSlider) topRowShape else singleRowShape,
                onSelect = { nextMode ->
                    if (nextMode != currentStyle.surfaceMaterialMode) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onUpdateStyle(currentStyle.copy(surfaceMaterialMode = nextMode))
                    }
                },
            )
            AnimatedVisibility(
                visible = showBlurSlider,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
                    expandFrom = Alignment.Top,
                ) + fadeIn(tween(160)),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(tween(120)),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsRowDivider(palette)
                    SettingsPillSliderRow(
                        title = sliderTitle,
                        value = localBlur,
                        valueRange = 0f..1f,
                        valueLabel = "$sliderTierText · $sliderPct%",
                        palette = palette,
                        sliderContentDescription = sliderTitle,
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
                                onUpdateStyle(currentStyle.copy(glassBlurLevel = committed))
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ScheduledHourStepperRow(
    label: String,
    hour: Int,
    palette: AppPalette,
    onHourChange: (Int) -> Unit,
) {
    val safeHour = hour.coerceIn(0, 23)
    val pillBg = if (palette.isLight) Color(0xFF131826).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.09f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 50.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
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
                    imageVector = Icons.Rounded.Remove,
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
                    imageVector = Icons.Rounded.Add,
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
 * - 直接复用设置主页日/夜占位图（`settings_hero_day` ↔ `settings_hero_night` 480ms 平滑交叉淡变），视觉语境 100% 统一；
 * - 右上浮置日/夜液态玻璃切换圆钮，底部浮置真实实时液态玻璃 `[≡]` 菜单圆钮与 `[🔍 搜索]` 胶囊栏。
 */
private object AppearancePreviewBakedCache {
    private val cache = object : LinkedHashMap<Int, ImageBitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ImageBitmap>?): Boolean = size > 6
    }

    @Synchronized
    fun get(key: Int): ImageBitmap? = cache[key]

    @Synchronized
    fun put(key: Int, bitmap: ImageBitmap) {
        cache[key] = bitmap
    }
}

@Composable
internal fun HonestLiquidGlassLivePreview(
    previewStyle: ReadingStyle,
    previewPalette: AppPalette,
    previewIsDark: Boolean,
    isLiveEditing: Boolean = false,
    onTogglePreviewTheme: () -> Unit,
) {
    val powerSave = LocalPowerSaveMode.current
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val previewEffectiveMaterial = previewStyle.surfaceMaterialMode.resolvedForRuntime(
        sdkInt = Build.VERSION.SDK_INT,
        systemPowerSave = powerSave,
    )
    val artworkBackdrop = rememberGlassBackdrop()
    val effectiveBackdrop = if (powerSave || !previewEffectiveMaterial.usesRealtimeBackdrop) null else artworkBackdrop
    val subPageSettled = LocalSettingsSubPageTransitionSettled.current
    val previewPreBlurScale = com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(
        blurLevel = previewStyle.glassBlurLevel,
        material = previewEffectiveMaterial,
        enableLiquidPreBlur = com.squartor.reader.ui.glass.RenderPerfLabState.liquidSharedPreBlur,
        liquidPreBlurScale = com.squartor.reader.ui.glass.RenderPerfLabState.preBlurResolution.scale,
    )
    val previewPreBlurDp = com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(
        blurLevel = previewStyle.glassBlurLevel,
        material = previewEffectiveMaterial,
        enableLiquidPreBlur = com.squartor.reader.ui.glass.RenderPerfLabState.liquidSharedPreBlur,
    )
    val usePreviewPreBlur = effectiveBackdrop != null &&
        !isRobolectric &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        previewPreBlurScale > 0f &&
        previewPreBlurDp > 0.01f
    val previewPreBlur = com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop(
        enabled = usePreviewPreBlur,
    )
    val previewControlBackdrop = if (usePreviewPreBlur && previewPreBlur.backdrop != null) {
        previewPreBlur.backdrop
    } else {
        effectiveBackdrop
    }
    val previewPreBlurredHolders = remember(usePreviewPreBlur, previewPreBlur) {
        if (usePreviewPreBlur && previewPreBlur.backdrop != null) listOf(previewPreBlur) else emptyList()
    }
    val previewPreBlurredLayers = remember(usePreviewPreBlur, previewPreBlur) {
        if (usePreviewPreBlur && previewPreBlur.backdrop != null) listOf(previewPreBlur.outputLayer) else emptyList()
    }
    val artworkCoordsRef = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val cardShape = RoundedCornerShape(22.dp)
    val previewLight = !previewIsDark
    val previewHalo = remember(previewLight, previewEffectiveMaterial) {
        if (previewEffectiveMaterial.usesRealtimeBackdrop) {
            glassLegibleTextShadow(isLight = previewLight, subtle = true)
        } else {
            null
        }
    }
    val nightBlendState = animateFloatAsState(
        targetValue = if (previewIsDark) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (powerSave) 0 else 480,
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

    // 实时滑块拖拽或日/夜切换动画期间 100% 实时跑 Vitro 模糊折射；静置后自动烘焙为静态 ImageBitmap 并入全局 LRU 缓存，
    // 让「外观与材质」打开首帧 (Frame 0)、预测性返回与上下滚动全程仅需 0.03ms 单次贴图，彻底消除 4 组多 Pass 模糊 FBO 卡顿！
    val previewBakeLayer = rememberGraphicsLayer()
    var previewBoxSize by remember { mutableStateOf(IntSize.Zero) }
    val blurBucket = (previewStyle.glassBlurLevel * 100f).roundToInt()
    val targetBakeKey = remember(
        previewEffectiveMaterial,
        blurBucket,
        previewIsDark,
        previewPalette.primary.toArgb(),
        previewBoxSize,
    ) {
        var k = previewEffectiveMaterial.ordinal
        k = 31 * k + blurBucket
        k = 31 * k + if (previewIsDark) 1 else 0
        k = 31 * k + previewPalette.primary.toArgb()
        k = 31 * k + previewBoxSize.width
        k = 31 * k + previewBoxSize.height
        k
    }
    var bakedPreviewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var bakedPreviewKey by remember { mutableIntStateOf(0) }
    val recordedPreviewKeyRef = remember { IntArray(1) }
    val cachedBitmap = remember(targetBakeKey, previewBoxSize) {
        if (previewBoxSize.width > 0 && previewBoxSize.height > 0) {
            AppearancePreviewBakedCache.get(targetBakeKey)
        } else {
            null
        }
    }
    val effectiveBakedBitmap = if (bakedPreviewKey == targetBakeKey && bakedPreviewBitmap != null) {
        bakedPreviewBitmap
    } else {
        cachedBitmap
    }
    val canUseBakedPreview = !isRobolectric &&
        !isLiveEditing &&
        isNightBlendSettled &&
        effectiveBackdrop != null &&
        effectiveBakedBitmap != null

    LaunchedEffect(
        targetBakeKey,
        isLiveEditing,
        isNightBlendSettled,
        effectiveBackdrop != null,
        cachedBitmap != null,
        subPageSettled,
    ) {
        if (isRobolectric || isLiveEditing || !isNightBlendSettled || !subPageSettled || effectiveBackdrop == null) {
            return@LaunchedEffect
        }
        if (previewBoxSize.width <= 0 || previewBoxSize.height <= 0) return@LaunchedEffect
        if (cachedBitmap != null || (bakedPreviewBitmap != null && bakedPreviewKey == targetBakeKey)) return@LaunchedEffect
        kotlinx.coroutines.delay(120L)
        withFrameNanos { }
        if (recordedPreviewKeyRef[0] == targetBakeKey && !isLiveEditing && isNightBlendSettled && subPageSettled) {
            val bmp = runCatching { previewBakeLayer.toImageBitmap() }.getOrNull()
            if (bmp != null) {
                AppearancePreviewBakedCache.put(targetBakeKey, bmp)
                bakedPreviewBitmap = bmp
                bakedPreviewKey = targetBakeKey
            }
        }
    }

    CompositionLocalProvider(
        LocalGlassDarkTheme provides previewIsDark,
        LocalReadingStyle provides previewStyle,
        LocalSurfaceMaterialMode provides previewEffectiveMaterial,
        LocalVitroBackdrop provides null,
        LocalKyantBackdrop provides null,
        com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops provides previewPreBlurredHolders,
        com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers provides previewPreBlurredLayers,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
                .onSizeChanged { sz ->
                    if (sz != previewBoxSize) {
                        previewBoxSize = sz
                        bakedPreviewBitmap = null
                    }
                }
                .clip(cardShape)
                .border(0.7.dp, previewRimBrush, cardShape),
        ) {
            val baked = effectiveBakedBitmap
            if (canUseBakedPreview) {
                Image(
                    bitmap = baked,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
                // Keep top-right theme toggle orb instantly interactive over the baked snapshot
                val previewHaptics = LocalHapticFeedback.current
                val bakedToggleInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 10.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = bakedToggleInteraction,
                            indication = null,
                        ) {
                            previewHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            bakedPreviewBitmap = null
                            onTogglePreviewTheme()
                        },
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            val sizeInt = IntSize(size.width.roundToInt(), size.height.roundToInt())
                            if (!isRobolectric && subPageSettled && effectiveBackdrop != null && !isLiveEditing && isNightBlendSettled &&
                                sizeInt.width > 0 && sizeInt.height > 0
                            ) {
                                previewBakeLayer.record(size = sizeInt) {
                                    this@drawWithContent.drawContent()
                                }
                                recordedPreviewKeyRef[0] = targetBakeKey
                                drawLayer(previewBakeLayer)
                            } else {
                                drawContent()
                            }
                        },
                ) {
                    // Layer 1: Settings Hero artwork (shared pre-decoded lossless PNG cache, 0-recomposition)
                    val heroPainter = rememberSettingsHeroPainter(R.drawable.settings_hero)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (effectiveBackdrop != null) {
                                    Modifier
                                        .onGloballyPositioned { coords -> artworkCoordsRef[0] = coords }
                                        .drawWithContent {
                                            drawContent()
                                            if (usePreviewPreBlur) {
                                                val pSig = ((if (previewIsDark) 1L else 0L) * 31L +
                                                    (previewPreBlurDp * 100f).roundToInt().toLong()) * 31L +
                                                    (nightBlendState.value * 200f).roundToInt().toLong()
                                                previewPreBlur.bakeFrom(
                                                    drawScope = this,
                                                    sourceBackdrop = effectiveBackdrop,
                                                    fullResBlurPx = previewPreBlurDp.dp.toPx(),
                                                    downsampleScale = previewPreBlurScale,
                                                    sourceCoords = artworkCoordsRef[0],
                                                    minBakeIntervalMs = if (!isNightBlendSettled) 16L else 0L,
                                                    contentSignature = pSig,
                                                )
                                            }
                                        }
                                        .glassBackdrop(effectiveBackdrop)
                                } else {
                                    Modifier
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
                    val useLiveVitroPreview = effectiveBackdrop != null &&
                        LocalSurfaceMaterialMode.current.usesOpticalRefraction &&
                        !LocalPowerSaveMode.current
                    val previewToggleInteraction = remember { MutableInteractionSource() }
                    val previewHaptics = LocalHapticFeedback.current
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 10.dp, end = 10.dp)
                            .size(34.dp)
                            .then(
                                if (!useLiveVitroPreview) {
                                    Modifier.glassPressable(
                                        onClick = onTogglePreviewTheme,
                                        shape = CircleShape,
                                        tier = GlassPressTier.Orb,
                                        isDarkSurface = previewIsDark,
                                        contentDescription = if (previewIsDark) "预览切换浅色" else "预览切换深色",
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .ios27ElevatedDockSurface(
                                shape = CircleShape,
                                palette = previewPalette,
                                style = previewStyle,
                                backdrop = previewControlBackdrop,
                                shadowScale = 0.55f,
                                isInteractive = useLiveVitroPreview,
                                showFingerHighlight = false,
                                interactionSource = previewToggleInteraction,
                            )
                            .then(
                                if (useLiveVitroPreview) {
                                    Modifier.clickable(
                                        interactionSource = previewToggleInteraction,
                                        indication = null,
                                    ) {
                                        previewHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onTogglePreviewTheme()
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (previewIsDark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                            contentDescription = if (useLiveVitroPreview) {
                                if (previewIsDark) "预览切换浅色" else "预览切换深色"
                            } else {
                                null
                            },
                            tint = previewPalette.text.copy(alpha = 0.88f),
                            modifier = Modifier.size(16.5.dp),
                        )
                    }

                    // Layer 2B: Floating bottom live Liquid Glass controls ([≡] Menu Orb + [🔍 搜索] Search Pill)
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .ios27ElevatedDockSurface(
                                    shape = CircleShape,
                                    palette = previewPalette,
                                    style = previewStyle,
                                    backdrop = previewControlBackdrop,
                                    shadowScale = 0.66f,
                                    isInteractive = useLiveVitroPreview,
                                    showFingerHighlight = false,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            val iconTint = previewPalette.text.copy(alpha = 0.88f)
                            Canvas(modifier = Modifier.size(16.dp)) {
                                val strokeW = 1.75.dp.toPx()
                                val cx = size.width * 0.5f
                                val widths = floatArrayOf(13.5.dp.toPx(), 9.5.dp.toPx(), 5.5.dp.toPx())
                                val ys = floatArrayOf(size.height * 0.24f, size.height * 0.50f, size.height * 0.76f)
                                for (i in 0..2) {
                                    val half = widths[i] * 0.5f
                                    drawLine(
                                        color = iconTint,
                                        start = Offset(cx - half, ys[i]),
                                        end = Offset(cx + half, ys[i]),
                                        strokeWidth = strokeW,
                                        cap = StrokeCap.Round,
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .ios27ElevatedDockSurface(
                                    shape = CircleShape,
                                    palette = previewPalette,
                                    style = previewStyle,
                                    backdrop = previewControlBackdrop,
                                    shadowScale = 0.66f,
                                    isInteractive = useLiveVitroPreview,
                                    showFingerHighlight = false,
                                )
                                .padding(horizontal = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = previewPalette.text.copy(alpha = 0.82f),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "搜索",
                                color = previewPalette.text.copy(alpha = 0.82f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(shadow = previewHalo),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 原位交互式 HSV 色轮 + 亮度条 + 精选 6 预设色 + 最近使用历史色。
 */
@Composable
internal fun InlineHsvColorWheelPicker(
    currentArgb: Int,
    recentColors: List<Int>,
    palette: AppPalette,
    onColorPicked: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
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
                    Column {
                        Text(
                            text = "自定义色值",
                            color = palette.text,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = String.format(Locale.US, "#%06X", 0xFFFFFF and liveColor.toArgb()),
                            color = palette.muted,
                            fontSize = 12.sp,
                            style = TabularNumStyle,
                        )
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
