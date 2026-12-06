package com.squartor.reader.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.squartor.reader.AmbientSubpageBackground
import com.squartor.reader.SharedLayerKyantBackdrop
import com.squartor.reader.extractVitroBackdropLayer
import com.squartor.reader.data.TtsEngineKind
import com.squartor.reader.data.TtsEngineRegistry
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.data.TtsVoiceOption
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.FusedCapsuleAction
import com.squartor.reader.ui.glass.FusedGlassCapsule
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.ios27FeatheredCenterVeil
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.InWindowVitroModal
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.Ios27PrecisionSlider
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27ElevatedDockSurface
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.ios27LiftedInnerPillSurface
import com.squartor.reader.ui.glass.readAttachedVitroBackdropCoordinates
import com.squartor.reader.ui.glass.rememberIos27Glass
import com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import com.squartor.reader.ui.glass.vitroInteractiveCard
import com.squartor.reader.ui.state.AppViewModel
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val IOS_BADGE_APPEARANCE = Color(0xFF5856D6)
internal val IOS_BADGE_APPEARANCE_DARK_ICON = Color(0xFF7C8CFF)
internal val IOS_BADGE_STORAGE = Color(0xFFAF52DE)
internal val IOS_BADGE_STORAGE_DARK_ICON = Color(0xFFE5E7EB)
internal val IOS_BADGE_WEBDAV = Color(0xFF32ADE6)
internal val IOS_BADGE_WEBDAV_DARK_ICON = Color(0xFF38BDF8)
internal val IOS_BADGE_AUDIOBOOK = Color(0xFFFF9500)
internal val IOS_BADGE_AUDIOBOOK_DARK_ICON = Color(0xFFFF9F43)
internal val IOS_BADGE_SCREEN_ON = Color(0xFFF59E0B)
internal val IOS_BADGE_SCREEN_ON_DARK_ICON = Color(0xFFFBBF24)
internal val IOS_BADGE_STATS = Color(0xFF10B981)
internal val IOS_BADGE_STATS_DARK_ICON = Color(0xFF34D399)
internal val IOS_BADGE_ABOUT = Color(0xFF8E8E93)
internal val IOS_BADGE_ABOUT_DARK_ICON = Color(0xFFD1D5DB)

internal fun iosSettingsCanvasBackground(palette: AppPalette): Color =
    if (palette.isLight) Color(0xFFF2F4F9) else Color(0xFF07080D)

internal fun settingsMonochromeIconTint(palette: AppPalette): Color =
    if (palette.isLight) Color(0xFF161E30).copy(alpha = 0.84f)
    else Color(0xFFF2F6FF).copy(alpha = 0.88f)

/**
 * 设置页主题色的唯一来源：Hero 封面图（settings_hero_*）提取出的主/辅色。
 * 强调色、二级页光晕、底部导航选中色、顶部小圆点全部从这里取，换封面图后无需再改任何写死的颜色。
 * 初值是当前封面图的预置近似色，真实取色完成前不会闪出旧占位图的蓝色。
 */
internal object SettingsHeroTheme {
    // 当前封面图的粉色系种子色（开衫珊瑚粉 #DE667B + 柔樱紫辅色）。自动取色常被大面积灰紫雾抢走主色，
    // 所以主题色以它为兜底，并在 themed() 里把取色结果向清透珊瑚粉收敛，确保 Hero 标题与全页控件完全同色。
    private val fallbackPrimary = Color(0xFFDE667B)
    private val fallbackSecondary = Color(0xFFCDA9C6)
    private const val PINK_CENTER_HUE = 350f

    var primary by mutableStateOf(fallbackPrimary)
        private set
    var secondary by mutableStateOf(fallbackSecondary)
        private set

    fun update(pair: Pair<Color, Color>) {
        if (primary != pair.first) primary = pair.first
        if (secondary != pair.second) secondary = pair.second
    }

    /** 0 = 完全不粉；越接近 1 越是饱和的粉/珊瑚色。 */
    private fun pinkScore(c: Color): Float {
        val h = hsv(c)
        val raw = kotlin.math.abs(h[0] - PINK_CENTER_HUE)
        val dist = if (raw > 180f) 360f - raw else raw
        if (dist > 42f || h[1] < 0.12f) return 0f
        return (1f - dist / 42f) * (0.4f + h[1])
    }

    /**
     * 把自动取色结果修正成清透粉色系主题：优先取偏粉的那一个当主色（向珊瑚粉收敛），
     * 另一个当辅色；两个都不粉时直接用珊瑚粉兜底，原主色降为辅色。
     */
    fun themed(raw: Pair<Color, Color>): Pair<Color, Color> {
        val a = pinkScore(raw.first)
        val b = pinkScore(raw.second)
        if (maxOf(a, b) < 0.18f) return fallbackPrimary to raw.first
        val (pink, other) = if (a >= b) raw.first to raw.second else raw.second to raw.first
        return lerpColor(pink, fallbackPrimary, 0.50f) to other
    }

    private fun hsv(c: Color): FloatArray {
        val out = FloatArray(3)
        android.graphics.Color.RGBToHSV(
            (c.red * 255f + 0.5f).toInt(),
            (c.green * 255f + 0.5f).toInt(),
            (c.blue * 255f + 0.5f).toInt(),
            out,
        )
        return out
    }

    /** 开关/存储条/底部导航/顶部圆点与 Hero "SQ" 共用的清透强调色，保证整页完全同色不发灰。 */
    fun accent(isLight: Boolean, base: Color = primary): Color {
        val h = hsv(base)
        val s = if (isLight) h[1].coerceIn(0.48f, 0.70f) else h[1].coerceIn(0.32f, 0.58f)
        val v = if (isLight) h[2].coerceIn(0.82f, 0.90f) else h[2].coerceIn(0.90f, 1f)
        return Color.hsv(h[0], s, v)
    }

    /** 方案 1A Hero 标题「uartor」深暖墨色：严格继承封面主色相，零阴影直印在浅底插画上。 */
    fun heroBrandInk(base: Color = primary): Color {
        val h = hsv(base)
        return Color.hsv(h[0], 0.24f, 0.17f)
    }

    /** 方案 1A Hero 版本号「Version 1.0.0」柔和次级墨色：与主标题同色相低明度。 */
    fun heroVersionInk(base: Color = primary): Color {
        val h = hsv(base)
        return Color.hsv(h[0], 0.20f, 0.34f)
    }

    /** 强调色的辅助色（原先写死的深/浅蓝）。 */
    fun accentSoft(isLight: Boolean, base: Color = primary): Color {
        val h = hsv(base)
        return if (isLight) {
            Color.hsv(h[0], h[1].coerceIn(0.40f, 0.80f), (h[2] * 0.82f).coerceIn(0.55f, 0.74f))
        } else {
            Color.hsv(h[0], (h[1] * 0.55f).coerceIn(0.16f, 0.40f), 1f)
        }
    }

    /** 底部导航在设置页的选中底色（原先写死的浅蓝）。 */
    fun dockSoft(isLight: Boolean, base: Color = primary): Color =
        lerpColor(base, Color.White, if (isLight) 0.82f else 0.70f)
}

internal fun settingsGlassSurfaceTint(
    palette: AppPalette,
    heroAccentColor: Color = SettingsHeroTheme.primary,
    activeTint: Color? = null,
): Color = when {
    activeTint != null -> activeTint.copy(alpha = if (palette.isLight) 0.16f else 0.20f)
    !palette.isLight -> lerpColor(Color(0xFF1B1719), heroAccentColor, 0.16f).copy(alpha = 0.36f)
    else -> Color.Unspecified
}

internal fun settingsAccentColor(
    palette: AppPalette,
    heroAccentColor: Color = SettingsHeroTheme.primary,
): Color = SettingsHeroTheme.accent(palette.isLight, heroAccentColor)

@Composable
internal fun rememberSettingsAccentPalette(
    palette: AppPalette,
    heroAccentColor: Color = SettingsHeroTheme.primary,
): AppPalette {
    val accent = settingsAccentColor(palette, heroAccentColor)
    val accentSoft = SettingsHeroTheme.accentSoft(palette.isLight, heroAccentColor)
    return remember(palette, accent, accentSoft) {
        palette.copy(
            primary = accent,
            primarySoft = accentSoft,
        )
    }
}

internal fun settingsHairlineDividerColor(palette: AppPalette): Color =
    if (palette.isLight) Color(0xFF131826).copy(alpha = 0.075f)
    else Color.White.copy(alpha = 0.075f)

@Composable
internal fun SettingsRowDivider(
    palette: AppPalette,
    startIndent: Dp = 16.dp,
    endIndent: Dp = 16.dp,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startIndent, end = endIndent)
            .height(0.5.dp)
            .background(settingsHairlineDividerColor(palette)),
    )
}

internal object SettingsHeroBitmapCache {
    private val cache = java.util.concurrent.ConcurrentHashMap<Int, ImageBitmap>()

    fun get(resId: Int): ImageBitmap? = cache[resId]

    fun prewarm(context: Context, resId: Int): ImageBitmap? {
        cache[resId]?.let { return it }
        val bmp = runCatching {
            BitmapFactory.decodeResource(context.resources, resId)?.asImageBitmap()
        }.getOrNull() ?: return null
        cache.putIfAbsent(resId, bmp)
        return cache[resId] ?: bmp
    }
}

@Composable
internal fun rememberSettingsHeroPainter(resId: Int): Painter {
    val context = LocalContext.current
    val cached = SettingsHeroBitmapCache.get(resId)
    var asyncBitmap by remember(resId) { mutableStateOf(cached) }
    LaunchedEffect(context, resId) {
        if (asyncBitmap == null) {
            asyncBitmap = withContext(Dispatchers.Default) {
                SettingsHeroBitmapCache.prewarm(context, resId)
            }
        }
    }
    val bmp = cached ?: asyncBitmap
    return if (bmp != null) {
        remember(bmp) { BitmapPainter(bmp, filterQuality = FilterQuality.High) }
    } else {
        painterResource(id = resId)
    }
}

internal val LocalSettingsModalBackdrop = androidx.compose.runtime.staticCompositionLocalOf<GlassBackdrop?> { null }

/**
 * 设置页全统一单趟真实液态玻璃 / 磨砂玻璃 / 纯净模式背景宿主：
 * - 与主舞台（在读 / 书架 / 统计 / 顶栏 / Dock）100% 共享同一套 `SharedPreBlurredVitroBackdrop` +
 *   `ios27GlassSurface` / `vitroInteractiveCard` 单趟 AGSL 液态玻璃与原生磨砂管线，全应用视觉与材质 100% 统一；
 * - 背景光晕（`SettingsThemeAtmosphereGlow`）与内容层严格兄弟隔离，零 RenderNode 环路风险；
 * - 静态背景仅在主题/模糊参数变化时一次性烘焙（`minBakeIntervalMs = 60_000L`），滚屏、开关二级页与预测性返回期间
 *   0.00ms 重复高斯模糊，稳定 120FPS。
 */
internal class SettingsSharedSubPagePreBlurHost(
    val preBlur: com.squartor.reader.ui.glass.SharedPreBlurredVitroBackdrop,
    val signatureState: androidx.compose.runtime.MutableLongState,
)

internal class SettingsCatalogGlassEnv {
    var backdrop by mutableStateOf<GlassBackdrop?>(null)
    var preBlurredBackdrops by mutableStateOf<List<com.squartor.reader.ui.glass.SharedPreBlurredVitroBackdrop>>(emptyList())
    var preBlurredLayers by mutableStateOf<List<androidx.compose.ui.graphics.layer.GraphicsLayer>>(emptyList())
    var heroPrimaryColor by mutableStateOf(SettingsHeroTheme.primary)
}

/**
 * One-shot GraphicsLayer recorder bookkeeping shared by nested Settings card transforms.
 * Plain fields are intentional: these values are read/mutated only from draw/capture phases and
 * must not schedule recompositions while a container-transform is running.
 */
internal class SettingsRecordedLayerState {
    var recorded: Boolean = false
    var recordedKey: Any? = null
    var recordedSize: IntSize = IntSize.Zero

    fun reset(layer: GraphicsLayer? = null) {
        recorded = false
        recordedKey = null
        recordedSize = IntSize.Zero
        layer?.alpha = 1f
        layer?.compositingStrategy = LayerCompositingStrategy.Auto
    }
}

/**
 * Reusable Settings container-transform overlay.
 *
 * This is the same three-layer pipeline used by SettingsScreen:
 * 1. a one-shot standard ios27 glass shell recorded at the origin card bounds;
 * 2. a frozen full-screen child page;
 * 3. transparent foreground-only origin card content.
 *
 * The actual motion/crossfade is delegated to [SettingsFastPropertyMorphOverlay], so nested
 * settings pages share the exact spring, corner, rim and alpha choreography of the main catalog.
 */
@Composable
internal fun SettingsNestedCardTransformOverlay(
    targetKey: Any,
    originRect: Rect,
    progress: Animatable<Float, AnimationVector1D>,
    isActive: Boolean,
    isClosing: Boolean,
    isOpeningPreparing: Boolean,
    isClosingCapturing: Boolean,
    isOriginCapturePending: Boolean,
    isRobolectric: Boolean,
    palette: AppPalette,
    style: ReadingStyle,
    heroAccentColor: Color,
    backdrop: GlassBackdrop?,
    preBlurredBackdrops: List<com.squartor.reader.ui.glass.SharedPreBlurredVitroBackdrop>,
    preBlurredLayers: List<GraphicsLayer>,
    originShellLayer: GraphicsLayer,
    originContentLayer: GraphicsLayer,
    childFrozenLayer: GraphicsLayer,
    shellState: SettingsRecordedLayerState,
    contentState: SettingsRecordedLayerState,
    childState: SettingsRecordedLayerState,
    cardOriginCornerPx: Float,
    screenCornerRadiusPx: Float,
    shellBackingColor: Color = iosSettingsCanvasBackground(palette),
    childContent: @Composable () -> Unit,
) {
    val freezeForMorph by remember(
        progress,
        isClosing,
        isOpeningPreparing,
        isRobolectric,
    ) {
        derivedStateOf {
            !isRobolectric && (
                isClosing ||
                    isOpeningPreparing ||
                    progress.isRunning ||
                    progress.value < 0.996f
                )
        }
    }
    val fixedOriginWidth = originRect.width.roundToInt().coerceAtLeast(8)
    val fixedOriginHeight = originRect.height.roundToInt().coerceAtLeast(8)
    val fixedSampleRect = remember(originRect) { originRect }
    val shellReady = shellState.recorded && shellState.recordedKey == targetKey
    val contentReady = contentState.recorded && contentState.recordedKey == targetKey
    val childReady = childState.recorded && childState.recordedKey == targetKey
    val showMorph = freezeForMorph &&
        !isOriginCapturePending &&
        !isClosingCapturing &&
        shellReady &&
        contentReady &&
        childReady
    val mountChild = isActive || isClosingCapturing || isRobolectric

    if (freezeForMorph) {
        CompositionLocalProvider(
            LocalVitroBackdrop provides backdrop,
            LocalPreBlurredVitroBackdrops provides preBlurredBackdrops,
            LocalPreBlurredVitroLayers provides preBlurredLayers,
        ) {
            Box(
                modifier = Modifier
                    .layout { measurable, _ ->
                        val placeable = measurable.measure(
                            Constraints.fixed(fixedOriginWidth, fixedOriginHeight),
                        )
                        layout(fixedOriginWidth, fixedOriginHeight) {
                            placeable.place(0, 0)
                        }
                    }
                    .drawWithContent {
                        val sizeInt = IntSize(fixedOriginWidth, fixedOriginHeight)
                        if (!shellState.recorded ||
                            shellState.recordedKey != targetKey ||
                            shellState.recordedSize != sizeInt
                        ) {
                            originShellLayer.alpha = 1f
                            originShellLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            originShellLayer.record(size = sizeInt) {
                                drawRect(shellBackingColor)
                                this@drawWithContent.drawContent()
                            }
                            shellState.recorded = true
                            shellState.recordedKey = targetKey
                            shellState.recordedSize = sizeInt
                        }
                    }
                    .ios27GlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        palette = palette,
                        style = style,
                        variant = Ios27GlassVariant.Card,
                        backdrop = backdrop,
                        tintOverride = Color.Transparent,
                        isInteractive = false,
                        isHidden = false,
                        showRim = false,
                        showFingerHighlight = false,
                        backdropSampleRectProvider = { fixedSampleRect },
                    ),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                if (freezeForMorph) {
                    val sizeInt = IntSize(size.width.roundToInt(), size.height.roundToInt())
                    if (sizeInt.width > 0 && sizeInt.height > 0) {
                        if (!childState.recorded ||
                            childState.recordedKey != targetKey ||
                            childState.recordedSize != sizeInt
                        ) {
                            childFrozenLayer.alpha = 1f
                            childFrozenLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            childFrozenLayer.record(size = sizeInt) {
                                drawRect(shellBackingColor)
                                this@drawWithContent.drawContent()
                            }
                            childState.recorded = true
                            childState.recordedKey = targetKey
                            childState.recordedSize = sizeInt
                        }
                        // Keep the latest child visible while close-time recapture is still in flight.
                        // This prevents the live hub from flashing through before the morph player mounts.
                        if (isClosing && !showMorph) {
                            childFrozenLayer.alpha = 1f
                            drawLayer(childFrozenLayer)
                        }
                    }
                    return@drawWithContent
                }
                if (childState.recorded ||
                    childFrozenLayer.compositingStrategy != LayerCompositingStrategy.Auto
                ) {
                    childState.reset(childFrozenLayer)
                }
                drawContent()
            },
    ) {
        if (mountChild) {
            childContent()
        }
    }

    if (showMorph) {
        SettingsFastPropertyMorphOverlay(
            morphOrigin = originRect,
            pushPopAnim = progress,
            isClosingProvider = { isClosing },
            hideForPrep = false,
            forcePreRaster = isOpeningPreparing && childReady,
            cardOriginCornerPx = cardOriginCornerPx,
            screenCornerRadiusPx = screenCornerRadiusPx,
            isLightPalette = palette.isLight,
            originCardShellLayer = originShellLayer,
            isShellRecordedProvider = { shellReady },
            shellRecordedSizeProvider = { shellState.recordedSize },
            subPageFrozenLayer = childFrozenLayer,
            isSubPageRecordedProvider = { childReady },
            originCardContentLayer = originContentLayer,
            isContentRecordedProvider = { contentReady },
            contentRecordedSizeProvider = { contentState.recordedSize },
            shellBackingColor = shellBackingColor,
        )
    }
}

internal val LocalSettingsSharedSubPagePreBlur =
    androidx.compose.runtime.compositionLocalOf<SettingsSharedSubPagePreBlurHost?> { null }

internal val LocalSettingsSubPageTransitionSettled =
    androidx.compose.runtime.compositionLocalOf { true }

internal val LocalSubPageCanScroll =
    androidx.compose.runtime.compositionLocalOf { false }

internal val LocalSuppressAboutHeroCanopy =
    androidx.compose.runtime.compositionLocalOf { false }

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun SettingsUnifiedGlassBackdropHost(
    palette: AppPalette,
    heroPrimaryColor: Color,
    modifier: Modifier = Modifier,
    useSharedSubPagePreBlur: Boolean = false,
    drawAtmosphereBackground: Boolean = true,
    catalogGlassEnv: SettingsCatalogGlassEnv? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val style = LocalReadingStyle.current
    val density = LocalDensity.current
    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)
    // 与书架页完全同构：顶部线性天光覆盖 topInset + 166.dp。
    val topGlowHeightPx = with(density) { (topInset + 166.dp).toPx().roundToInt() }
    val useRealtimeBackdrop = !powerSave && surfaceMaterial.usesRealtimeBackdrop
    val useSharedPreBlur = useRealtimeBackdrop && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val parentModalBackdrop = LocalVitroBackdrop.current
    val existingPreBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val existingPreBlurredLayers = LocalPreBlurredVitroLayers.current
    val sharedSubPageHost = if (useSharedSubPagePreBlur) LocalSettingsSharedSubPagePreBlur.current else null

    val glowSig = remember(
        palette.isLight,
        heroPrimaryColor.toArgb(),
        topGlowHeightPx,
        surfaceMaterial.ordinal,
        (style.glassBlurLevel * 100f).roundToInt(),
    ) {
        settingsAtmosphereGlowSignature(
            isLight = palette.isLight,
            accentColor = heroPrimaryColor,
            topGlowHeightPx = topGlowHeightPx,
            surfaceMaterial = surfaceMaterial,
            glassBlurLevel = style.glassBlurLevel,
        )
    }
    val reuseResidentPreBlur = useSharedPreBlur &&
        sharedSubPageHost != null &&
        sharedSubPageHost.preBlur.backdrop != null &&
        sharedSubPageHost.preBlur.hasBaked &&
        sharedSubPageHost.signatureState.longValue == glowSig

    val bgBackdrop = if (useRealtimeBackdrop && !useSharedPreBlur && !reuseResidentPreBlur) {
        rememberGlassBackdrop()
    } else {
        null
    }
    val bgCoordsState = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val bgPreBlur = if (useSharedPreBlur && !reuseResidentPreBlur) {
        rememberSharedPreBlurredVitroBackdrop(enabled = true)
    } else {
        null
    }
    DisposableEffect(bgPreBlur) {
        onDispose { bgPreBlur?.releaseOffscreen() }
    }
    LaunchedEffect(useSharedPreBlur, reuseResidentPreBlur, bgCoordsState.value != null, palette.isLight, surfaceMaterial, style.glassBlurLevel) {
        val localPreBlur = bgPreBlur
        if (localPreBlur != null && useSharedPreBlur && !reuseResidentPreBlur && bgCoordsState.value != null) {
            // Wait 1 frame so Layer 0 completes its initial bakeFrom() with valid sourceCoords,
            // then wake Layer 1's AGSL Liquid Glass panes immediately (never stuck on fallbackColor!).
            androidx.compose.runtime.withFrameNanos { }
            localPreBlur.notifyReadyIfBaked()
        }
    }

    val fullBlurDp = remember(style.glassBlurLevel, surfaceMaterial) {
        computeSharedPreBlurFullResDp(
            blurLevel = style.glassBlurLevel,
            material = surfaceMaterial,
            enableLiquidPreBlur = true,
        ).coerceAtLeast(if (surfaceMaterial == SurfaceMaterialMode.frostedGlass) 2.6f else 0.75f)
    }
    val dsScale = remember(style.glassBlurLevel, surfaceMaterial) {
        resolvePreBlurDownsampleScale(
            blurLevel = style.glassBlurLevel.coerceAtLeast(0.05f),
            material = surfaceMaterial,
            enableLiquidPreBlur = true,
            liquidPreBlurScale = 0.5f,
        )
    }

    val resolvedPreBlur = if (reuseResidentPreBlur) requireNotNull(sharedSubPageHost).preBlur else bgPreBlur
    val activeGlassBackdrop = when {
        !useRealtimeBackdrop -> null
        useSharedPreBlur && resolvedPreBlur?.backdrop != null -> resolvedPreBlur.backdrop
        else -> bgBackdrop
    }
    val mergedPreBlurredBackdrops = remember(existingPreBlurredBackdrops, resolvedPreBlur, useSharedPreBlur) {
        if (useSharedPreBlur && resolvedPreBlur?.backdrop != null) {
            existingPreBlurredBackdrops + resolvedPreBlur
        } else {
            existingPreBlurredBackdrops
        }
    }
    val mergedPreBlurredLayers = remember(existingPreBlurredLayers, resolvedPreBlur, useSharedPreBlur) {
        if (useSharedPreBlur && resolvedPreBlur?.backdrop != null) {
            existingPreBlurredLayers + resolvedPreBlur.outputLayer
        } else {
            existingPreBlurredLayers
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (reuseResidentPreBlur) {
            // 零 FBO 分配、零 Frame-0 模糊烘焙：直接复用 SettingsScreen 常驻预烘焙的 SubPage 光晕 Backdrop！
            if (drawAtmosphereBackground) {
                SettingsThemeAtmosphereGlow(
                    palette = palette,
                    accentColor = heroPrimaryColor,
                    topGlowHeightPx = topGlowHeightPx,
                )
            }
        } else {
            // Sibling Layer 0: Self-contained ImageBitmap pre-blur (API 31+) — NEVER relies on a
            // Modifier.glassBackdrop(bgBackdrop) srcLayer that can sample unrasterized black (0,0,0)
            // when captured offscreen on Frame 0 inside subPageFrozenLayer, eliminating intermittent
            // muddy dark-gray Light-Mode glass cards & Back orb 100%!
            val localBgBackdrop = bgBackdrop
            val localBgPreBlur = bgPreBlur
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        if (bgCoordsState.value !== coords) {
                            bgCoordsState.value = coords
                        }
                        if (useSharedPreBlur && localBgPreBlur != null && coords.isAttached) {
                            localBgPreBlur.attachSourceCoords(coords = coords)
                        }
                    }
                    .drawWithContent {
                        this@drawWithContent.drawContent()
                        if (useSharedPreBlur && dsScale > 0.01f && localBgPreBlur != null) {
                            val resolvedCoords = bgCoordsState.value?.takeIf { it.isAttached }
                            val wPx = size.width.roundToInt()
                            val hPx = size.height.roundToInt()
                            if (resolvedCoords != null && wPx > 4 && hPx > 4) {
                                val glowBmp = SettingsAtmosphereGlowBitmapCache.getOrRender(
                                    fullW = wPx,
                                    fullH = hPx,
                                    baseCanvas = iosSettingsCanvasBackground(palette),
                                    accentColor = heroPrimaryColor,
                                    isLight = palette.isLight,
                                    topGlowHeightPx = topGlowHeightPx,
                                )
                                localBgPreBlur.bakeImageBitmap(
                                    drawScope = this,
                                    bitmap = glowBmp,
                                    fullResBlurPx = fullBlurDp.dp.toPx(),
                                    downsampleScale = dsScale,
                                    sourceCoords = resolvedCoords,
                                    contentSignature = glowSig,
                                )
                            }
                        }
                    },
            ) {
                if (drawAtmosphereBackground) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (useRealtimeBackdrop && !useSharedPreBlur && localBgBackdrop != null) Modifier.glassBackdrop(localBgBackdrop) else Modifier),
                    ) {
                        SettingsThemeAtmosphereGlow(
                            palette = palette,
                            accentColor = heroPrimaryColor,
                            topGlowHeightPx = topGlowHeightPx,
                        )
                    }
                }
            }
        }

        // Sibling Layer 1: Unified LiquidGlass / FrostedGlass / CleanMinimal foreground (strictly isolated from ancestor rootKyantBackdrop!)
        if (catalogGlassEnv != null) {
            androidx.compose.runtime.SideEffect {
                if (catalogGlassEnv.backdrop !== activeGlassBackdrop) {
                    catalogGlassEnv.backdrop = activeGlassBackdrop
                }
                if (catalogGlassEnv.preBlurredBackdrops != mergedPreBlurredBackdrops) {
                    catalogGlassEnv.preBlurredBackdrops = mergedPreBlurredBackdrops
                }
                if (catalogGlassEnv.preBlurredLayers != mergedPreBlurredLayers) {
                    catalogGlassEnv.preBlurredLayers = mergedPreBlurredLayers
                }
                if (catalogGlassEnv.heroPrimaryColor != heroPrimaryColor) {
                    catalogGlassEnv.heroPrimaryColor = heroPrimaryColor
                }
            }
        }
        CompositionLocalProvider(
            LocalVitroBackdrop provides activeGlassBackdrop,
            LocalPreBlurredVitroBackdrops provides mergedPreBlurredBackdrops,
            LocalPreBlurredVitroLayers provides mergedPreBlurredLayers,
            LocalSettingsModalBackdrop provides parentModalBackdrop,
            LocalKyantBackdrop provides null,
        ) {
            content()
        }
    }
}

internal fun hyperOsBentoCardColor(
    palette: AppPalette,
    surfaceMaterial: SurfaceMaterialMode = SurfaceMaterialMode.liquidGlass,
    glassBlurLevel: Float = 0.5f,
): Color {
    if (surfaceMaterial == SurfaceMaterialMode.cleanMinimal) {
        return if (palette.isLight) Color(0xFFFFFFFF) else Color(0xFF141824)
    }
    val blur = glassBlurLevel.coerceIn(0f, 1f)
    return if (palette.isLight) {
        Color.White.copy(alpha = 0.64f + blur * 0.14f)
    } else {
        Color(0xFF151C2E).copy(alpha = 0.56f + blur * 0.16f)
    }
}

@Composable
internal fun HyperOsBentoTile(
    palette: AppPalette,
    modifier: Modifier = Modifier,
    height: Dp = Dp.Unspecified,
    cornerRadius: Dp = 22.dp,
    heroAccentColor: Color = SettingsHeroTheme.primary,
    activeTint: Color? = null,
    isGlassHidden: Boolean = false,
    showRim: Boolean = false,
    useHeroSurfaceTint: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.SpaceBetween,
    contentDrawModifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tileShape = RoundedCornerShape(cornerRadius)
    val isLight = palette.isLight
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val style = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val backdrop = LocalVitroBackdrop.current
    val useInteractiveLiquidCard = surfaceMaterial.usesRealtimeBackdrop && !powerSave
    val glassTint = if (useHeroSurfaceTint) {
        settingsGlassSurfaceTint(palette, heroAccentColor, activeTint)
    } else {
        Color.Transparent
    }
    val surfaceModifier = if (useInteractiveLiquidCard) {
        // 全应用统一真实单趟 AGSL 液态玻璃 / 原生磨砂材质 + 2D 弹性拖拽 + 1.032x 按压放大 + 实时手指光斑
        Modifier.vitroInteractiveCard(
            shape = tileShape,
            variant = Ios27GlassVariant.Card,
            palette = palette,
            style = style,
            backdrop = backdrop,
            disableVitroBackdrop = false,
            tintOverride = glassTint,
            verticalOnly = false,
            maxPullDp = 12.dp,
            pressScaleTarget = 1.032f,
            showFingerHighlight = true,
            fingerHighlightIntensity = if (isLight) 0.50f else 0.36f,
            showRim = showRim,
            isHidden = isGlassHidden,
            onClick = onClick,
        )
    } else {
        Modifier
            .ios27GlassSurface(
                shape = tileShape,
                palette = palette,
                style = style,
                variant = Ios27GlassVariant.Card,
                backdrop = null,
                tintOverride = glassTint,
                isInteractive = false,
                showRim = showRim,
                showFingerHighlight = false,
            )
            .glassPressable(
                onClick = onClick,
                shape = tileShape,
                tier = GlassPressTier.Row,
                isDarkSurface = !isLight,
            )
    }

    Column(
        modifier = modifier
            .then(if (height != Dp.Unspecified) Modifier.height(height) else Modifier)
            .then(surfaceModifier)
            .then(contentDrawModifier)
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

@Composable
internal fun HyperOsUnifiedGlassSheet(
    palette: AppPalette,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    heroAccentColor: Color = SettingsHeroTheme.primary,
    isGlassHidden: Boolean = false,
    showRim: Boolean = false,
    showFingerHighlight: Boolean = true,
    useHeroSurfaceTint: Boolean = false,
    interactiveDrag: Boolean = false,
    maxPullDp: Dp = 10.dp,
    pressScaleTarget: Float = 1.018f,
    contentDrawModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetShape = RoundedCornerShape(cornerRadius)
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val style = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val scope = rememberCoroutineScope()

    val maxPullPx = with(density) { maxPullDp.toPx().coerceAtLeast(0f) }
    var sheetSizePx by remember { mutableStateOf(IntSize.Zero) }
    var rawFingerPos by remember { mutableStateOf(Offset.Unspecified) }
    var fingerPressed by remember { mutableStateOf(false) }
    val dragOffsetX = remember { mutableFloatStateOf(0f) }
    val dragOffsetY = remember { mutableFloatStateOf(0f) }
    var snapBackJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(isGlassHidden, powerSave) {
        if (isGlassHidden || powerSave) {
            snapBackJob?.cancel()
            fingerPressed = false
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
        }
    }

    val pressScaleState = animateFloatAsState(
        targetValue = if (fingerPressed && interactiveDrag && !powerSave) pressScaleTarget else 1f,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 460f),
        label = "unifiedSheetPressScale",
    )
    val fingerPressedState = remember { derivedStateOf { fingerPressed } }
    val fingerPointerProvider = remember {
        {
            val p = rawFingerPos
            if (p == Offset.Unspecified) {
                Offset.Unspecified
            } else {
                val s = pressScaleState.value.coerceAtLeast(0.5f)
                val cx = sheetSizePx.width * 0.5f
                val cy = sheetSizePx.height * 0.5f
                Offset(
                    x = cx + (p.x - dragOffsetX.floatValue - cx) / s,
                    y = cy + (p.y - dragOffsetY.floatValue - cy) / s,
                )
            }
        }
    }

    fun triggerSheetSnapBack(vx: Float = 0f, vy: Float = 0f) {
        val sx = dragOffsetX.floatValue
        val sy = dragOffsetY.floatValue
        if (abs(sx) < 0.25f && abs(sy) < 0.25f && abs(vx) < 20f && abs(vy) < 20f) {
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
            return
        }
        snapBackJob?.cancel()
        snapBackJob = scope.launch {
            val spec = spring<Float>(dampingRatio = 0.62f, stiffness = 400f, visibilityThreshold = 0.25f)
            val jx = launch {
                Animatable(sx).animateTo(0f, spec, initialVelocity = vx) {
                    dragOffsetX.floatValue = value
                }
            }
            val jy = launch {
                Animatable(sy).animateTo(0f, spec, initialVelocity = vy) {
                    dragOffsetY.floatValue = value
                }
            }
            jx.join()
            jy.join()
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
        }
    }

    // Passive spotlight tracker in Initial pass: gives ONE seamless sheet-wide finger spotlight
    // across the entire glass card with ZERO clipping at internal hairline dividers!
    val spotlightTrackModifier = if (showFingerHighlight && !powerSave && !isGlassHidden) {
        Modifier.pointerInput(Unit) {
            val marginPx = 28.dp.toPx()
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val active = event.changes.firstOrNull { it.pressed }
                    if (active != null && event.changes.count { it.pressed } == 1) {
                        val p = active.position
                        val inside = p.x >= -marginPx && p.x <= size.width + marginPx &&
                            p.y >= -marginPx && p.y <= size.height + marginPx
                        if (inside || fingerPressed) {
                            rawFingerPos = p
                            fingerPressed = inside
                        }
                    } else if (fingerPressed) {
                        fingerPressed = false
                    }
                }
            }
        }
    } else {
        Modifier
    }

    // Optional 2D rubber-band sheet drag (for Settings Home unified card):
    // Before dragLocked, inspect Main AFTER child toggles get first dibs (so horizontal toggle drags
    // work untouched). Once dragLocked == true, consume ALL subsequent moves AND the final UP in
    // PointerEventPass.Initial (top-down BEFORE child clickable's Main pass), guaranteeing 0 false clicks!
    val sheetDragModifier = if (interactiveDrag && !powerSave && !isGlassHidden) {
        Modifier.pointerInput(maxPullPx, touchSlop) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                snapBackJob?.cancel()
                val startPos = down.position
                var pointerId = down.id
                var dragLocked = false
                var handedOff = false
                var slopX = 0f
                var slopY = 0f
                val velocityTracker = VelocityTracker().apply {
                    addPosition(down.uptimeMillis, down.position)
                }
                try {
                    while (true) {
                        val initEvent = awaitPointerEvent(PointerEventPass.Initial)
                        val initChange = initEvent.changes.firstOrNull { it.id == pointerId }
                            ?: initEvent.changes.firstOrNull()
                        if (dragLocked) {
                            if (initChange == null) break
                            initChange.consume()
                            if (!initChange.pressed) break
                            if (initEvent.changes.count { it.pressed } > 1) {
                                handedOff = true
                                break
                            }
                            pointerId = initChange.id
                            velocityTracker.addPosition(initChange.uptimeMillis, initChange.position)
                            val effDx = initChange.position.x - startPos.x - slopX
                            val effDy = initChange.position.y - startPos.y - slopY
                            dragOffsetX.floatValue = maxPullPx * tanh(effDx * 0.36f / maxPullPx.coerceAtLeast(1f))
                            dragOffsetY.floatValue = maxPullPx * tanh(effDy * 0.36f / maxPullPx.coerceAtLeast(1f))
                            continue
                        }
                        if (initChange == null || !initChange.pressed) break
                        if (initEvent.changes.count { it.pressed } > 1) {
                            handedOff = true
                            break
                        }
                        val mainEvent = awaitPointerEvent(PointerEventPass.Main)
                        val change = mainEvent.changes.firstOrNull { it.id == pointerId }
                            ?: mainEvent.changes.firstOrNull()
                        if (change == null || !change.pressed) break
                        pointerId = change.id
                        if (change.isConsumed) {
                            handedOff = true
                            break
                        }
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        val dist = hypot(dx, dy)
                        if (maxPullPx > 0f && dist > touchSlop) {
                            dragLocked = true
                            val s = (minOf(dist, touchSlop) / dist).coerceIn(0f, 1f)
                            slopX = dx * s
                            slopY = dy * s
                            val effDx = dx - slopX
                            val effDy = dy - slopY
                            dragOffsetX.floatValue = maxPullPx * tanh(effDx * 0.36f / maxPullPx.coerceAtLeast(1f))
                            dragOffsetY.floatValue = maxPullPx * tanh(effDy * 0.36f / maxPullPx.coerceAtLeast(1f))
                            change.consume()
                        }
                    }
                } finally {
                    val vel = if (!handedOff && dragLocked) velocityTracker.calculateVelocity() else androidx.compose.ui.unit.Velocity.Zero
                    triggerSheetSnapBack(
                        vx = (vel.x * 0.30f).coerceIn(-1200f, 1200f),
                        vy = (vel.y * 0.30f).coerceIn(-1200f, 1200f),
                    )
                }
            }
        }
    } else {
        Modifier
    }

    val motionModifier = if (interactiveDrag && !powerSave) {
        Modifier.graphicsLayer {
            val s = pressScaleState.value
            scaleX = s
            scaleY = s
            translationX = dragOffsetX.floatValue
            translationY = dragOffsetY.floatValue
        }
    } else {
        Modifier
    }

    val backdrop = LocalVitroBackdrop.current
    val surfaceModifier = Modifier.ios27GlassSurface(
        shape = sheetShape,
        palette = palette,
        style = style,
        variant = Ios27GlassVariant.Card,
        backdrop = backdrop,
        tintOverride = if (useHeroSurfaceTint) {
            settingsGlassSurfaceTint(palette, heroAccentColor)
        } else {
            Color.Transparent
        },
        isInteractive = false,
        isHidden = isGlassHidden,
        showRim = showRim,
        showFingerHighlight = false,
    )

    Column(
        modifier = modifier
            .onSizeChanged { sheetSizePx = it }
            .then(spotlightTrackModifier)
            .then(sheetDragModifier)
            .then(motionModifier)
            .then(surfaceModifier)
            .clip(sheetShape)
            .then(
                if (showFingerHighlight && !powerSave) {
                    Modifier.vitroFingerSpotlight(
                        shape = sheetShape,
                        accentColor = heroAccentColor,
                        isDarkSurface = !palette.isLight,
                        enabled = !isGlassHidden,
                        externalPointer = true,
                        pointerProvider = fingerPointerProvider,
                        pressedState = fingerPressedState,
                        maxRadiusDp = 84.dp,
                        intensity = if (palette.isLight) 0.50f else 0.36f,
                    )
                } else {
                    Modifier
                },
            )
            .then(contentDrawModifier),
        content = content,
    )
}

@Composable
internal fun HyperOsUnifiedSheetRow(
    icon: ImageVector,
    title: String,
    palette: AppPalette,
    showTopDivider: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") rowShape: Shape = RectangleShape,
    @Suppress("UNUSED_PARAMETER") heroAccentColor: Color = SettingsHeroTheme.primary,
    @Suppress("UNUSED_PARAMETER") isGlassHidden: Boolean = false,
    trailingOwnsTouch: Boolean = false,
    trailing: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val powerSave = LocalPowerSaveMode.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fallbackPressBg by animateColorAsState(
        targetValue = if (pressed && powerSave) {
            if (palette.isLight) Color(0xFF131826).copy(alpha = 0.045f)
            else Color.White.copy(alpha = 0.065f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 120),
        label = "unifiedSheetRowFallbackPress",
    )
    val dividerColor = if (palette.isLight) {
        Color(0xFF131826).copy(alpha = 0.075f)
    } else {
        Color.White.copy(alpha = 0.075f)
    }
    val clickModifier = Modifier.clickable(
        interactionSource = interactionSource,
        indication = null,
    ) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(fallbackPressBg)
            .then(if (!trailingOwnsTouch) clickModifier else Modifier),
    ) {
        if (showTopDivider) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(start = 50.dp, end = 16.dp)
                    .height(0.5.dp)
                    .background(dividerColor),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (trailingOwnsTouch) clickModifier else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = settingsMonochromeIconTint(palette),
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = title,
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            trailing()
        }
    }
}

@Composable
internal fun HyperOsTileIconBadge(
    icon: ImageVector,
    palette: AppPalette,
    accentColor: Color,
    darkIconTint: Color = accentColor,
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp,
) {
    val badgeShape = RoundedCornerShape(11.dp)
    val isLight = palette.isLight
    val containerColor = if (isLight) {
        accentColor.copy(alpha = 0.12f)
    } else {
        accentColor.copy(alpha = 0.17f)
    }
    val tint = if (isLight) accentColor else darkIconTint
    Box(
        modifier = Modifier
            .size(size)
            .clip(badgeShape)
            .background(containerColor, badgeShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

internal fun iosSettingsCardSurfaceColor(
    palette: AppPalette,
    surfaceMaterial: SurfaceMaterialMode,
): Color = when {
    palette.isLight && surfaceMaterial == SurfaceMaterialMode.cleanMinimal -> Color(0xFFFFFFFF)
    palette.isLight -> Color.White.copy(alpha = 0.94f)
    surfaceMaterial == SurfaceMaterialMode.cleanMinimal -> Color(0xFF1C1C1E)
    else -> Color(0xFF1C1C1E).copy(alpha = 0.94f)
}

internal fun iosSettingsCardBorderColor(
    palette: AppPalette,
    surfaceMaterial: SurfaceMaterialMode,
): Color = when {
    palette.isLight && surfaceMaterial == SurfaceMaterialMode.cleanMinimal -> Color.Black.copy(alpha = 0.045f)
    palette.isLight -> Color.Black.copy(alpha = 0.065f)
    surfaceMaterial == SurfaceMaterialMode.cleanMinimal -> Color.White.copy(alpha = 0.07f)
    else -> Color.White.copy(alpha = 0.10f)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubPageScaffold(
    title: String,
    palette: AppPalette,
    onBack: () -> Unit,
    sectionSpacing: Dp = 18.dp,
    headerGap: Dp = 14.dp,
    bottomPadding: Dp = 24.dp,
    catalogGlassEnv: SettingsCatalogGlassEnv? = null,
    content: @Composable () -> Unit,
) {
    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    val style = LocalReadingStyle.current
    val canvasBg = iosSettingsCanvasBackground(palette)
    val scrollState = rememberScrollState()
    val headerScrollThresholdPx = with(density) { 42.dp.toPx().roundToInt() }
    val scrimRampPx = with(density) { 28.dp.toPx() }.coerceAtLeast(1f)
    val isScrolled by remember {
        derivedStateOf {
            scrollState.value >= headerScrollThresholdPx
        }
    }
    val topScrimAlphaState = remember {
        derivedStateOf {
            (scrollState.value / scrimRampPx).coerceIn(0f, 1f)
        }
    }
    val largeTitleAlphaState = animateFloatAsState(
        targetValue = if (isScrolled) 0f else 1f,
        animationSpec = tween(150),
        label = "subPageLargeTitleAlpha",
    )

    val isRobolectric = remember { Build.FINGERPRINT.equals("robolectric", ignoreCase = true) }
    val canScroll by remember {
        derivedStateOf {
            scrollState.maxValue > 0
        }
    }
    val existingPopoverHost = LocalVitroPopoverHost.current
    val localPopoverHost = rememberVitroPopoverHostState()
    val effectivePopoverHost = existingPopoverHost ?: localPopoverHost
    val subPageGlowPrimary = SettingsHeroTheme.primary

    // 二级页接入与全应用 100% 同源的 SettingsUnifiedGlassBackdropHost：单次预烘静态背景 + 真实单趟 AGSL 液态玻璃 /
    // 原生磨砂 / 纯净模式，同时阻断祖先 rootKyantBackdrop 环路，保留根级 VitroPopoverOverlayHost 实时折射弹出菜单。
    CompositionLocalProvider(
        LocalVitroPopoverHost provides effectivePopoverHost,
        LocalSubPageCanScroll provides canScroll,
    ) {
        SettingsUnifiedGlassBackdropHost(
            palette = palette,
            heroPrimaryColor = subPageGlowPrimary,
            useSharedSubPagePreBlur = true,
            catalogGlassEnv = catalogGlassEnv,
            modifier = Modifier.background(canvasBg),
        ) {
            // Plain verticalScroll Column instead of 2-item LazyColumn: eliminates SubcomposeLayout
            // dispatchDraw overhead on Frame 0 while keeping identical scroll lock & performScrollTo semantics!
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState, enabled = canScroll || isRobolectric)
                    .padding(
                        start = 20.dp,
                        top = topInset + 66.dp,
                        end = 20.dp,
                        bottom = bottomInset + bottomPadding,
                    ),
                verticalArrangement = Arrangement.spacedBy(headerGap),
            ) {
                Text(
                    text = title,
                    color = palette.text,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    modifier = Modifier
                        .padding(start = 4.dp, top = 2.dp, bottom = 0.dp)
                        .graphicsLayer { alpha = largeTitleAlphaState.value },
                )

                Column(verticalArrangement = Arrangement.spacedBy(sectionSpacing)) {
                    content()
                }
            }

            // Draw-phase-only feathered top veil: ZERO recompositions during scroll!
            val topVeilBrush = remember(canvasBg) {
                Brush.verticalGradient(
                    0.00f to canvasBg.copy(alpha = 0.97f),
                    0.58f to canvasBg.copy(alpha = 0.88f),
                    0.82f to canvasBg.copy(alpha = 0.42f),
                    1.00f to Color.Transparent,
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topInset + 78.dp)
                    .drawBehind {
                        val a = topScrimAlphaState.value
                        if (a > 0.004f) {
                            drawRect(brush = topVeilBrush, alpha = a)
                        }
                    },
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(start = 20.dp, top = topInset + 10.dp, end = 20.dp)
                    .height(44.dp),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(44.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = "返回"
                        }
                        .vitroInteractiveCard(
                            shape = CircleShape,
                            variant = Ios27GlassVariant.Chrome,
                            palette = palette,
                            style = style,
                            backdrop = LocalVitroBackdrop.current,
                            disableVitroBackdrop = LocalVitroBackdrop.current == null,
                            showFloatingCapsuleChrome = true,
                            verticalOnly = false,
                            maxPullDp = 14.dp,
                            pressScaleTarget = 1.12f,
                            showFingerHighlight = true,
                            onClick = onBack,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = palette.text,
                        modifier = Modifier.size(20.dp),
                    )
                }

                AnimatedVisibility(
                    visible = isScrolled,
                    enter = fadeIn(tween(170)),
                    exit = fadeOut(tween(130)),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Text(
                        text = title,
                        color = palette.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (existingPopoverHost == null) {
                VitroPopoverOverlayHost(
                    hostState = localPopoverHost,
                    fallbackBackdrop = LocalVitroBackdrop.current,
                )
            }
        }
    }
}

@Composable
internal fun IosSettingsSection(
    palette: AppPalette,
    header: String? = null,
    footer: String? = null,
    contentPadding: PaddingValues = PaddingValues(vertical = 0.dp),
    interactiveDrag: Boolean = !LocalSubPageCanScroll.current,
    showFingerHighlight: Boolean = true,
    sheetModifier: Modifier = Modifier,
    sheetContentDrawModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (!header.isNullOrBlank()) {
            Text(
                text = header,
                color = palette.muted,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.15.sp,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 7.dp),
            )
        }
        HyperOsUnifiedGlassSheet(
            palette = palette,
            cornerRadius = 22.dp,
            interactiveDrag = interactiveDrag,
            showFingerHighlight = showFingerHighlight,
            modifier = sheetModifier.fillMaxWidth(),
            contentDrawModifier = sheetContentDrawModifier,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content,
            )
        }
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                color = palette.muted.copy(alpha = 0.84f),
                fontSize = 12.sp,
                lineHeight = 16.5.sp,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 7.dp),
            )
        }
    }
}

/**
 * 统一设置子页行内单选下拉项（参考图 2/3「当前值 ⇅」样式）：
 * - 常规选项（≤7 项）点击后从行右侧原地展开实时液态玻璃 `VitroGlassPopoverMenu`；
 * - 超长列表（如系统 TTS 音色）自动切换为可滚动的 `InWindowVitroModal` 玻璃选择器，避免页面臃肿。
 */
@Composable
internal fun <T> SettingsPickerRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    palette: AppPalette,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    valueOverride: String? = null,
    leadingSwatchColor: Color? = null,
    @Suppress("UNUSED_PARAMETER") rowShape: Shape = RectangleShape,
    popoverWidth: Dp = 204.dp,
    useScrollableModalThreshold: Int = 7,
) {
    val haptics = LocalHapticFeedback.current
    val powerSave = LocalPowerSaveMode.current
    val accentPalette = rememberSettingsAccentPalette(palette)
    val selectedLabel = valueOverride
        ?: options.firstOrNull { it.first == selected }?.second
        ?: ""
    var expanded by remember { mutableStateOf(false) }
    var anchorBounds by remember { mutableStateOf<Rect?>(null) }
    var anchorVisibility by remember { mutableFloatStateOf(1f) }
    // C1-continuous kinetic momentum settle (zero snapTo teleport!):
    // Trigger immediately on handoff (`>= 0.15f`) while the closing popover still carries real velocity;
    // spring launches smoothly from resting `(scale = 1f, offset = 0dp)` via initial velocity impulse
    // along the popover's collapse vector, avoiding any sudden frame-0 jump or subpixel stutter.
    val windowSizePx = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val anchorLandScale = remember { Animatable(1f) }
    val anchorLandOffsetX = remember { Animatable(0f) }
    val anchorLandOffsetY = remember { Animatable(0f) }
    var anchorWasHidden by remember { mutableStateOf(false) }
    val anchorLanded = anchorVisibility >= 0.15f

    LaunchedEffect(anchorLanded, powerSave) {
        if (anchorLanded) {
            if (anchorWasHidden && !powerSave) {
                val rect = anchorBounds
                val screenW = windowSizePx.width.toFloat().coerceAtLeast(1f)
                val screenH = windowSizePx.height.toFloat().coerceAtLeast(1f)
                // Right-side anchor collapses rightward (+X); left-side collapses leftward (-X).
                val impulseX = if (rect != null && rect.center.x > screenW * 0.5f) 72f else -72f
                // Lower-screen anchor collapses downward (+Y); upper-screen collapses upward (-Y).
                val impulseY = if (rect != null && rect.center.y > screenH * 0.62f) 72f else -80f
                kotlinx.coroutines.coroutineScope {
                    launch {
                        anchorLandScale.snapTo(1f)
                        anchorLandScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.56f, stiffness = 460f),
                            initialVelocity = -1.35f,
                        )
                    }
                    launch {
                        anchorLandOffsetX.snapTo(0f)
                        anchorLandOffsetX.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                            initialVelocity = impulseX,
                        )
                    }
                    launch {
                        anchorLandOffsetY.snapTo(0f)
                        anchorLandOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                            initialVelocity = impulseY,
                        )
                    }
                }
            } else {
                anchorLandScale.snapTo(1f)
                anchorLandOffsetX.snapTo(0f)
                anchorLandOffsetY.snapTo(0f)
            }
            anchorWasHidden = false
        } else {
            anchorWasHidden = true
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fallbackPressBg by animateColorAsState(
        targetValue = if (pressed && powerSave) {
            if (palette.isLight) Color(0xFF131826).copy(alpha = 0.045f)
            else Color.White.copy(alpha = 0.065f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(120),
        label = "settingsPickerFallbackPress",
    )

    val anchorPillContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            if (leadingSwatchColor != null) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(leadingSwatchColor)
                        .border(0.6.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                )
            }
            Text(
                text = selectedLabel,
                color = palette.muted,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Rounded.UnfoldMore,
                contentDescription = "选择$title",
                tint = palette.text.copy(alpha = 0.36f),
                modifier = Modifier.size(17.dp),
            )
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (subtitle.isNullOrBlank()) 54.dp else 64.dp)
            .background(fallbackPressBg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                expanded = true
            }
            .padding(start = 16.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        }
        Box(
            modifier = Modifier
                .onGloballyPositioned { coords ->
                    anchorBounds = coords.boundsInRoot()
                }
                .graphicsLayer {
                    alpha = if (options.size <= useScrollableModalThreshold) anchorVisibility else 1f
                    val s = anchorLandScale.value
                    scaleX = s
                    scaleY = s
                    translationX = anchorLandOffsetX.value * density
                    translationY = anchorLandOffsetY.value * density
                },
        ) {
            anchorPillContent()
        }
    }

    if (options.size <= useScrollableModalThreshold) {
        val menuItems = remember(options, selected, accentPalette) {
            options.map { (optValue, optLabel) ->
                VitroGlassPopoverItem(
                    label = optLabel,
                    selected = optValue == selected,
                    tint = if (optValue == selected) accentPalette.accentText else Color.Unspecified,
                    onClick = {
                        expanded = false
                        if (optValue != selected) {
                            onSelect(optValue)
                        }
                    },
                )
            }
        }
        VitroGlassPopoverMenu(
            visible = expanded,
            anchorBoundsInRoot = anchorBounds,
            items = menuItems,
            palette = palette,
            onDismiss = { expanded = false },
            backdrop = LocalSettingsModalBackdrop.current ?: LocalVitroBackdrop.current,
            width = popoverWidth,
            anchorCornerDp = 16.dp,
            anchorContent = anchorPillContent,
            tintOverride = Color.Transparent,
            onOrbVisibilityChanged = { anchorVisibility = it },
        )
    } else {
        InWindowVitroModal(
            visible = expanded,
            onDismissRequest = { expanded = false },
            palette = palette,
            backdrop = LocalSettingsModalBackdrop.current ?: LocalVitroBackdrop.current,
            cornerRadius = 24.dp,
        ) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 16.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                options.forEachIndexed { idx, (optValue, optLabel) ->
                    if (idx > 0) {
                        SettingsRowDivider(palette, startIndent = 4.dp, endIndent = 4.dp)
                    }
                    val isSel = optValue == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                expanded = false
                                if (!isSel) onSelect(optValue)
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = optLabel,
                            color = if (isSel) accentPalette.accentText else palette.text,
                            fontSize = 14.5.sp,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSel) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = accentPalette.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 统一设置子页开关行（与设置主页冰蓝 `Ios27GlassToggle` 及手指按压高光 100% 同源）。
 */
@Composable
internal fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    palette: AppPalette,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    @Suppress("UNUSED_PARAMETER") rowShape: Shape = RectangleShape,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val powerSave = LocalPowerSaveMode.current
    val accentPalette = rememberSettingsAccentPalette(palette)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fallbackPressBg by animateColorAsState(
        targetValue = if (pressed && powerSave && enabled) {
            if (palette.isLight) Color(0xFF131826).copy(alpha = 0.045f)
            else Color.White.copy(alpha = 0.065f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(120),
        label = "settingsToggleFallbackPress",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (subtitle.isNullOrBlank()) 54.dp else 64.dp)
            .background(fallbackPressBg)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                },
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = if (enabled) palette.text else palette.muted,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        }
        Ios27GlassToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = accentPalette,
            enabled = enabled,
        )
    }
}

/**
 * 统一设置子页动作/跳转行（支持右侧辅助值、图标/箭头与手指按压高光）。
 */
@Composable
internal fun SettingsActionRow(
    title: String,
    palette: AppPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    accentTitle: Boolean = false,
    showChevron: Boolean = true,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") rowShape: Shape = RectangleShape,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val powerSave = LocalPowerSaveMode.current
    val accentPalette = rememberSettingsAccentPalette(palette)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fallbackPressBg by animateColorAsState(
        targetValue = if (pressed && powerSave && enabled) {
            if (palette.isLight) Color(0xFF131826).copy(alpha = 0.045f)
            else Color.White.copy(alpha = 0.065f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(120),
        label = "settingsActionFallbackPress",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (subtitle.isNullOrBlank()) 54.dp else 64.dp)
            .background(fallbackPressBg)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leadingContent != null) {
            leadingContent()
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = when {
                    !enabled -> palette.muted
                    accentTitle -> accentPalette.accentText
                    else -> palette.text
                },
                fontSize = 15.sp,
                fontWeight = if (accentTitle) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Text(
                text = value,
                color = palette.muted,
                fontSize = 13.5.sp,
                style = TabularNumStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.text.copy(alpha = 0.34f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * 参考图 3 同款全宽厚胶囊滑块行：
 * - 上行左标题 + 右等宽数值；
 * - 下行 28dp 高全宽圆润冰蓝胶囊滑轨 + 内嵌圆点指示器，支持点按直达与跟手顺滑拖动。
 */
@Composable
internal fun SettingsPillSliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    palette: AppPalette,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: () -> Unit = {},
    subtitle: String? = null,
    sliderContentDescription: String = title,
) {
    val accent = settingsAccentColor(palette)
    val isLight = palette.isLight
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val currentRange by rememberUpdatedState(valueRange)
    val span = (valueRange.endInclusive - valueRange.start).takeIf { abs(it) > 1e-6f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = if (isDragging) {
            spring(dampingRatio = 0.96f, stiffness = 1600f)
        } else {
            spring(dampingRatio = 0.80f, stiffness = 460f)
        },
        label = "settingsPillSliderFraction",
    )
    val thumbDotScale by animateFloatAsState(
        targetValue = if (isDragging) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
        label = "settingsPillSliderDotScale",
    )
    val trackBg = if (isLight) {
        Color(0xFF131826).copy(alpha = 0.085f)
    } else {
        Color.White.copy(alpha = 0.11f)
    }
    val fillBrush = remember(accent, isLight) {
        if (isLight) {
            Brush.horizontalGradient(listOf(accent.copy(alpha = 0.86f), accent))
        } else {
            Brush.horizontalGradient(
                listOf(
                    lerpColor(accent, Color.White, 0.10f).copy(alpha = 0.88f),
                    lerpColor(accent, Color.White, 0.24f),
                ),
            )
        }
    }
    val dotColor = Color.White
    val dotShadowColor = if (isLight) Color.Black.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.28f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = palette.muted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = valueLabel,
                color = palette.muted,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                style = TabularNumStyle,
                maxLines = 1,
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .clip(CircleShape)
                .semantics {
                    contentDescription = sliderContentDescription
                    stateDescription = valueLabel
                }
                .pointerInput(Unit) {
                    fun updateAtX(x: Float) {
                        val trackH = size.height.toFloat()
                        val usable = (size.width.toFloat() - trackH).coerceAtLeast(1f)
                        val f = ((x - trackH * 0.5f) / usable).coerceIn(0f, 1f)
                        val r = currentRange
                        currentOnValueChange(r.start + (r.endInclusive - r.start) * f)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isDragging = true
                        updateAtX(down.position.x)
                        down.consume()
                        var pointerId = down.id
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                    ?: event.changes.firstOrNull()
                                if (change == null || !change.pressed) break
                                pointerId = change.id
                                updateAtX(change.position.x)
                                change.consume()
                            }
                        } finally {
                            isDragging = false
                            currentOnFinished()
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val radius = CornerRadius(h * 0.5f, h * 0.5f)
            drawRoundRect(
                color = trackBg,
                size = size,
                cornerRadius = radius,
            )
            val fillWidth = (h + (w - h) * animatedFraction).coerceIn(h, w)
            drawRoundRect(
                brush = fillBrush,
                size = Size(fillWidth, h),
                cornerRadius = radius,
            )
            val dotRadius = (h * 0.275f) * thumbDotScale
            val dotCenterX = (fillWidth - h * 0.5f).coerceIn(h * 0.5f, w - h * 0.5f)
            drawCircle(
                color = dotShadowColor,
                radius = dotRadius * 1.08f,
                center = Offset(dotCenterX, h * 0.5f + 1.dp.toPx()),
            )
            drawCircle(
                color = dotColor,
                radius = dotRadius,
                center = Offset(dotCenterX, h * 0.5f),
            )
        }
    }
}

internal tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}

internal val TelegramEaseOutQuint = CubicBezierEasing(0.23f, 1.0f, 0.32f, 1.0f)

@Composable
internal fun SettingsGroupCard(
    title: String,
    palette: AppPalette,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    IosSettingsSection(
        palette = palette,
        header = title,
        footer = footer,
        content = content,
    )
}

@Composable
internal fun FrostedSectionCard(
    palette: AppPalette,
    header: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    IosSettingsSection(
        palette = palette,
        header = header,
        footer = footer,
        contentPadding = PaddingValues(16.dp),
        content = content,
    )
}

@Composable
internal fun SettingsIconBadge(
    icon: ImageVector,
    palette: AppPalette,
    badgeColor: Color? = null,
    darkIconTint: Color? = badgeColor,
) {
    val badgeShape = RoundedCornerShape(7.dp)
    val isLight = palette.isLight
    val darkContainerBrush = remember {
        Brush.verticalGradient(listOf(Color(0xFF34353C), Color(0xFF202127)))
    }
    val darkBorderBrush = remember {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.18f),
                Color.White.copy(alpha = 0.05f),
            ),
        )
    }
    val iconTint = when {
        isLight && badgeColor != null -> Color.White
        !isLight -> darkIconTint ?: badgeColor ?: palette.accentText
        else -> palette.accentText
    }
    Box(
        modifier = Modifier
            .size(29.dp)
            .clip(badgeShape)
            .then(
                if (isLight) {
                    val lightBg = badgeColor ?: palette.accentText.copy(alpha = 0.12f)
                    Modifier.background(lightBg)
                } else {
                    Modifier
                        .background(darkContainerBrush, badgeShape)
                        .border(width = 0.6.dp, brush = darkBorderBrush, shape = badgeShape)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
internal fun SettingsEntryRow(
    icon: ImageVector,
    title: String,
    value: String,
    palette: AppPalette,
    badgeColor: Color? = null,
    darkIconTint: Color? = badgeColor,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .glassPressable(
                onClick = onClick,
                shape = RectangleShape,
                tier = GlassPressTier.Row,
                isDarkSurface = !palette.isLight,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconBadge(
            icon = icon,
            palette = palette,
            badgeColor = badgeColor,
            darkIconTint = darkIconTint,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            color = palette.text,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            color = palette.muted,
            fontSize = 14.sp,
            fontWeight = FontWeight.Normal,
            style = TabularNumStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.subtle,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun <T> SettingsDockSegmentedPill(
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T) -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    style: ReadingStyle = LocalReadingStyle.current,
) {
    if (options.isEmpty()) return

    val haptics = LocalHapticFeedback.current
    val isLight = palette.isLight
    val selectedIndex = if (selected == null) -1 else options.indexOfFirst { it.first == selected }
    val hasSelection = selectedIndex >= 0
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.coerceAtLeast(0).toFloat(),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "dockSegmentThumb",
    )
    val blurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    val trackBg = if (isLight) {
        Color(0xFF14161D).copy(alpha = 0.055f + blurLevel * 0.025f)
    } else {
        Color.White.copy(alpha = 0.08f + blurLevel * 0.03f)
    }

    BoxWithConstraints(
        modifier = modifier
            .height(46.dp)
            .clip(CircleShape)
            .background(trackBg, CircleShape)
            .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / options.size

        if (hasSelection) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = size.width * animatedIndex
                    }
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .ios27LiftedInnerPillSurface(
                        shape = CircleShape,
                        palette = palette,
                        style = style,
                        lifted = true,
                        shadowScale = 0.85f,
                    ),
            )
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { (item, label) ->
                val isSelected = selected != null && item == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(item)
                        }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = when {
                            isSelected -> if (isLight) Color(0xFF11131B) else Color.White
                            else -> if (isLight) Color(0xFF4A4E5A) else Color.White.copy(alpha = 0.66f)
                        },
                        fontSize = 12.5.sp,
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
internal fun CircularColorSwatchItem(
    label: String,
    swatchColor: Color,
    selected: Boolean,
    palette: AppPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    circleSize: Dp = 36.dp,
    minWidth: Dp = 44.dp,
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
        label = "circularSwatchScale",
    )
    val checkTint = if (swatchColor.luminance() > 0.62f) Color(0xFF1F2937) else Color.White
    val ringPadding = 2.5.dp
    Column(
        modifier = modifier
            .defaultMinSize(minWidth = minWidth, minHeight = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .glassPressable(
                onClick = onClick,
                shape = RoundedCornerShape(12.dp),
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = !palette.isLight,
            )
            .padding(vertical = 4.dp, horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(circleSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .then(
                    if (selected) Modifier.border(width = 2.dp, color = palette.primary, shape = CircleShape)
                    else Modifier,
                )
                .padding(ringPadding)
                .clip(CircleShape)
                .background(swatchColor),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = label,
                    tint = checkTint,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
        Text(
            text = label,
            color = if (selected) palette.accentText else palette.muted,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
internal fun SyncFeedbackStatusPill(
    message: String,
    palette: AppPalette,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .ios27LiftedInnerPillSurface(
                shape = RoundedCornerShape(14.dp),
                palette = palette,
                lifted = true,
                shadowScale = 0.7f,
            )
            .clickable(onClick = onDismiss)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = palette.accentText,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = message,
            color = palette.text,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "关闭提示",
            tint = palette.muted,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
internal fun InsetGlassTextFieldRow(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    palette: AppPalette,
    enabled: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(64.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            visualTransformation = visualTransformation,
            textStyle = TextStyle(
                color = if (enabled) palette.text else palette.muted,
                fontSize = 15.sp,
            ),
            cursorBrush = SolidColor(settingsAccentColor(palette)),
            modifier = Modifier.weight(1f),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = palette.muted.copy(alpha = 0.68f),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(6.dp))
            trailingContent()
        }
    }
}

@Composable
internal fun Ios27GlassCapsuleButton(
    text: String,
    palette: AppPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    prominent: Boolean = false,
    compact: Boolean = false,
    isLoading: Boolean = false,
) {
    val capsuleShape = CircleShape
    val style = LocalReadingStyle.current
    val tintOverride = when {
        prominent -> palette.primary.copy(alpha = if (palette.isLight) 0.15f else 0.28f)
        else -> Color.Unspecified
    }
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 42.dp else 46.dp)
            .glassPressable(
                onClick = onClick,
                shape = capsuleShape,
                tier = GlassPressTier.CapsuleItem,
                enabled = enabled && !isLoading,
                isDarkSurface = !palette.isLight,
            )
            .ios27LiftedInnerPillSurface(
                shape = capsuleShape,
                palette = palette,
                style = style,
                lifted = true,
                shadowScale = if (enabled) 0.85f else 0.35f,
                tintOverride = if (enabled || !prominent) tintOverride else tintOverride.copy(alpha = 0.08f),
            )
            .padding(
                horizontal = if (compact) 14.dp else 16.dp,
                vertical = if (compact) 6.dp else 10.dp,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = palette.accentText,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) palette.accentText else palette.muted,
                modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = when {
                !enabled -> palette.muted
                prominent -> palette.accentText
                else -> palette.text
            },
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    palette: AppPalette,
    icon: ImageVector? = null,
    badgeColor: Color? = null,
    darkIconTint: Color? = badgeColor,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .glassPressable(
                onClick = { onCheckedChange(!checked) },
                shape = RectangleShape,
                tier = GlassPressTier.Row,
                isDarkSurface = !palette.isLight,
            )
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            SettingsIconBadge(
                icon = icon,
                palette = palette,
                badgeColor = badgeColor,
                darkIconTint = darkIconTint,
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Text(
            text = title,
            color = palette.text,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Ios27GlassToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = palette,
        )
    }
}

@Composable
internal fun StorageMetricRow(
    label: String,
    value: String,
    palette: AppPalette,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = palette.muted,
            fontSize = 13.5.sp,
        )
        Text(
            text = value,
            color = palette.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            style = TabularNumStyle,
        )
    }
}

