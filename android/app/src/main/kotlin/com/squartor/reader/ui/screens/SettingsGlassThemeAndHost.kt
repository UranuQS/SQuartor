package com.squartor.reader.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import android.view.RoundedCorner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.HeroMotionSpec
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop
import com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

@Composable
internal fun rememberSettingsScreenCornerRadiusPx(
    fallbackDp: Dp = 36.dp,
): Float {
    val hostView = LocalView.current
    val density = LocalDensity.current
    return remember(hostView, density, fallbackDp) {
        val fallbackPx = with(density) { fallbackDp.toPx() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hostView.rootWindowInsets
                ?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)
                ?.radius
                ?.toFloat()
                ?.takeIf { it > 4f }
                ?: fallbackPx
        } else {
            fallbackPx
        }
    }
}

/**
 * Shared state machine and GraphicsLayer recorder host for nested Settings sub-pages
 * (`AboutSubPage`, `ComicSourcesSubPage`) that launch full-screen child pages via
 * [SettingsNestedCardTransformOverlay].
 */
internal class SettingsNestedChildMorphController<Child : Any, Slot : Any>(
    private val scope: CoroutineScope,
    private val slotForChild: (Child) -> Slot,
    val isRobolectric: Boolean,
    val cardOriginCornerPx: Float,
    val screenCornerRadiusPx: Float,
    val originShellLayer: GraphicsLayer,
    val originContentLayer: GraphicsLayer,
    val childFrozenLayer: GraphicsLayer,
) {
    private val originHostCoordsHolder = arrayOfNulls<LayoutCoordinates>(1)
    private val originCardCoordsMap = HashMap<Slot, LayoutCoordinates>(4)
    private var morphJob: Job? = null

    var activeChild by mutableStateOf<Child?>(null)
        private set
    var retainedChild by mutableStateOf<Child?>(null)
        private set
    var activeOriginRect by mutableStateOf<Rect?>(null)
        private set
    val progressAnim = Animatable(0f)
    var isOpeningPreparing by mutableStateOf(false)
        private set
    var isClosingCapturing by mutableStateOf(false)
        private set
    var captureOriginSlot by mutableStateOf<Slot?>(null)
        private set

    val originShellState = SettingsRecordedLayerState()
    val originContentState = SettingsRecordedLayerState()
    val childLayerState = SettingsRecordedLayerState()

    val hiddenOriginSlot: Slot? by derivedStateOf {
        if (
            !isRobolectric &&
            retainedChild != null &&
            activeOriginRect != null &&
            captureOriginSlot == null &&
            !isOpeningPreparing &&
            (progressAnim.value > 0.002f || activeChild != null)
        ) {
            retainedChild?.let(slotForChild)
        } else {
            null
        }
    }

    fun setOriginHostCoords(coords: LayoutCoordinates) {
        if (coords.isAttached) originHostCoordsHolder[0] = coords
    }

    fun setOriginCardCoords(slot: Slot, coords: LayoutCoordinates) {
        if (coords.isAttached) originCardCoordsMap[slot] = coords
    }

    fun originHostModifier(): Modifier = Modifier.onGloballyPositioned { coords ->
        setOriginHostCoords(coords)
    }

    fun originCardBoundsModifier(slot: Slot): Modifier = Modifier.onGloballyPositioned { coords ->
        setOriginCardCoords(slot, coords)
    }

    fun originCardHiddenAlphaModifier(slot: Slot): Modifier = Modifier.graphicsLayer {
        alpha = if (hiddenOriginSlot == slot) 0f else 1f
    }

    fun originCardSheetModifier(slot: Slot): Modifier = Modifier
        .onGloballyPositioned { coords -> setOriginCardCoords(slot, coords) }
        .graphicsLayer { alpha = if (hiddenOriginSlot == slot) 0f else 1f }

    fun originCardContentCaptureModifier(slot: Slot): Modifier {
        val target = retainedChild ?: return Modifier
        if (captureOriginSlot != slot) return Modifier
        return Modifier.drawWithContent {
            val sizeInt = IntSize(size.width.roundToInt(), size.height.roundToInt())
            if (sizeInt.width > 0 && sizeInt.height > 0 &&
                (!originContentState.recorded ||
                    originContentState.recordedKey != target ||
                    originContentState.recordedSize != sizeInt)
            ) {
                originContentLayer.alpha = 1f
                originContentLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                originContentLayer.record(size = sizeInt) {
                    this@drawWithContent.drawContent()
                }
                originContentState.recorded = true
                originContentState.recordedKey = target
                originContentState.recordedSize = sizeInt
            }
            drawContent()
        }
    }

    fun sinkScale(): Float {
        val t = progressAnim.value.coerceIn(0f, 1f)
        return if (retainedChild != null && t > 0.002f) {
            1f - 0.055f * settingsMorphSmooth01(t)
        } else {
            1f
        }
    }

    fun sinkCornerRadiusPx(): Float {
        val t = progressAnim.value.coerceIn(0f, 1f)
        return if (retainedChild != null && t > 0.002f) {
            screenCornerRadiusPx * settingsMorphSmooth01((t / 0.30f).coerceIn(0f, 1f))
        } else {
            0f
        }
    }

    private fun resolveOriginRect(target: Child?): Rect? {
        val child = target ?: return null
        val cardCoords = originCardCoordsMap[slotForChild(child)]?.takeIf { it.isAttached } ?: return null
        val hostCoords = originHostCoordsHolder[0]?.takeIf { it.isAttached } ?: return null
        return hostCoords.localBoundingBoxOf(cardCoords, clipBounds = false)
            .takeIf { it.width >= 8f && it.height >= 8f }
    }

    fun open(target: Child) {
        morphJob?.cancel()
        val canReverseMidFlight = !isRobolectric &&
            retainedChild == target &&
            activeChild == null &&
            progressAnim.value > 0.01f &&
            childLayerState.recorded &&
            childLayerState.recordedKey == target &&
            activeOriginRect != null
        if (canReverseMidFlight) {
            isClosingCapturing = false
            isOpeningPreparing = false
            captureOriginSlot = null
            activeChild = target
            morphJob = scope.launch {
                val startVel = maxOf(progressAnim.velocity, HeroMotionSpec.OPEN_X_INITIAL_VELOCITY)
                progressAnim.animateTo(
                    targetValue = 1f,
                    initialVelocity = startVel,
                    animationSpec = spring(
                        dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                        stiffness = HeroMotionSpec.OPEN_X_STIFFNESS,
                        visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                    ),
                )
                childLayerState.reset(childFrozenLayer)
                originShellState.reset(originShellLayer)
            }
            return
        }

        isClosingCapturing = false
        childLayerState.reset(childFrozenLayer)
        originShellState.reset(originShellLayer)
        originContentState.reset(originContentLayer)
        activeOriginRect = resolveOriginRect(target)
        retainedChild = target
        activeChild = target
        isOpeningPreparing = !isRobolectric && activeOriginRect != null
        captureOriginSlot = if (isOpeningPreparing) slotForChild(target) else null
        morphJob = scope.launch {
            if (isRobolectric || activeOriginRect == null) {
                isOpeningPreparing = false
                captureOriginSlot = null
                progressAnim.snapTo(1f)
                return@launch
            }
            progressAnim.snapTo(0f)
            var prepFrames = 0
            while (prepFrames < 4) {
                withFrameNanos { }
                prepFrames++
                val contentReady = originContentState.recorded &&
                    originContentState.recordedKey == target
                val shellReady = originShellState.recorded &&
                    originShellState.recordedKey == target
                val childReady = childLayerState.recorded &&
                    childLayerState.recordedKey == target
                if (contentReady && shellReady && childReady) break
            }
            captureOriginSlot = null
            withFrameNanos { }
            isOpeningPreparing = false
            progressAnim.animateTo(
                targetValue = 1f,
                initialVelocity = HeroMotionSpec.OPEN_X_INITIAL_VELOCITY,
                animationSpec = spring(
                    dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                    stiffness = HeroMotionSpec.OPEN_X_STIFFNESS,
                    visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                ),
            )
            childLayerState.reset(childFrozenLayer)
            originShellState.reset(originShellLayer)
        }
    }

    fun close() {
        val closingTarget = activeChild ?: return
        morphJob?.cancel()
        isOpeningPreparing = false
        resolveOriginRect(closingTarget)?.let { activeOriginRect = it }
        if (isRobolectric || activeOriginRect == null) {
            isClosingCapturing = false
            captureOriginSlot = null
            activeChild = null
            retainedChild = null
            activeOriginRect = null
            childLayerState.reset(childFrozenLayer)
            originShellState.reset(originShellLayer)
            originContentState.reset(originContentLayer)
            morphJob = scope.launch { progressAnim.snapTo(0f) }
            return
        }

        isClosingCapturing = !childLayerState.recorded ||
            childLayerState.recordedKey != closingTarget
        originContentState.reset(originContentLayer)
        originShellState.reset(originShellLayer)
        captureOriginSlot = slotForChild(closingTarget)
        activeChild = null
        morphJob = scope.launch {
            var captureFrames = 0
            while (captureFrames < 4) {
                withFrameNanos { }
                captureFrames++
                val contentReady = originContentState.recorded &&
                    originContentState.recordedKey == closingTarget
                val shellReady = originShellState.recorded &&
                    originShellState.recordedKey == closingTarget
                val childReady = !isClosingCapturing ||
                    (childLayerState.recorded && childLayerState.recordedKey == closingTarget)
                if (contentReady && shellReady && childReady) break
            }
            withFrameNanos { }
            captureOriginSlot = null
            isClosingCapturing = false
            val startVel = minOf(progressAnim.velocity, HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY)
            progressAnim.animateTo(
                targetValue = 0f,
                initialVelocity = startVel,
                animationSpec = spring(
                    dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                    stiffness = HeroMotionSpec.CLOSE_X_STIFFNESS,
                    visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                ),
            )
            if (activeChild == null) {
                isClosingCapturing = false
                retainedChild = null
                activeOriginRect = null
                captureOriginSlot = null
                childLayerState.reset(childFrozenLayer)
                originShellState.reset(originShellLayer)
                originContentState.reset(originContentLayer)
            }
        }
    }

    fun releaseAll() {
        morphJob?.cancel()
        morphJob = null
        childLayerState.reset(childFrozenLayer)
        originShellState.reset(originShellLayer)
        originContentState.reset(originContentLayer)
    }
}

@Composable
internal fun <Child : Any, Slot : Any> rememberSettingsNestedChildMorphController(
    slotForChild: (Child) -> Slot,
    cardOriginCornerDp: Dp = 22.dp,
    fallbackScreenCornerDp: Dp = 32.dp,
): SettingsNestedChildMorphController<Child, Slot> {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isRobolectric = remember { Build.FINGERPRINT.equals("robolectric", ignoreCase = true) }
    val cardOriginCornerPx = with(density) { cardOriginCornerDp.toPx() }
    val screenCornerRadiusPx = rememberSettingsScreenCornerRadiusPx(fallbackDp = fallbackScreenCornerDp)
    val originShellLayer = rememberGraphicsLayer()
    val originContentLayer = rememberGraphicsLayer()
    val childFrozenLayer = rememberGraphicsLayer()
    val controller = remember(
        scope,
        isRobolectric,
        cardOriginCornerPx,
        screenCornerRadiusPx,
        originShellLayer,
        originContentLayer,
        childFrozenLayer,
    ) {
        SettingsNestedChildMorphController(
            scope = scope,
            slotForChild = slotForChild,
            isRobolectric = isRobolectric,
            cardOriginCornerPx = cardOriginCornerPx,
            screenCornerRadiusPx = screenCornerRadiusPx,
            originShellLayer = originShellLayer,
            originContentLayer = originContentLayer,
            childFrozenLayer = childFrozenLayer,
        )
    }
    DisposableEffect(controller) {
        onDispose { controller.releaseAll() }
    }
    return controller
}

@Composable
internal fun <Child : Any, Slot : Any> SettingsNestedChildDimScrim(
    controller: SettingsNestedChildMorphController<Child, Slot>,
    isLight: Boolean,
) {
    if (controller.retainedChild != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val base = if (isLight) 0.14f else 0.42f
                    val scrimAlpha = base * settingsMorphSmooth01(controller.progressAnim.value.coerceIn(0f, 1f))
                    if (scrimAlpha > 0.002f) {
                        drawRect(Color.Black.copy(alpha = scrimAlpha))
                    }
                },
        )
    }
}

@Composable
internal fun <Child : Any, Slot : Any> SettingsNestedChildMorphOverlayHost(
    controller: SettingsNestedChildMorphController<Child, Slot>,
    palette: AppPalette,
    style: ReadingStyle,
    heroAccentColor: Color,
    catalogGlassEnv: SettingsCatalogGlassEnv,
    shellBackingColor: Color = iosSettingsCanvasBackground(palette),
    childContent: @Composable (Child) -> Unit,
) {
    val overlayChild = controller.retainedChild ?: return
    val originRect = controller.activeOriginRect
    if (originRect != null) {
        SettingsNestedCardTransformOverlay(
            targetKey = overlayChild,
            originRect = originRect,
            progress = controller.progressAnim,
            isActive = controller.activeChild == overlayChild,
            isClosing = controller.activeChild == null,
            isOpeningPreparing = controller.isOpeningPreparing,
            isClosingCapturing = controller.isClosingCapturing,
            isOriginCapturePending = controller.captureOriginSlot != null,
            isRobolectric = controller.isRobolectric,
            palette = palette,
            style = style,
            heroAccentColor = heroAccentColor,
            backdrop = catalogGlassEnv.backdrop,
            preBlurredBackdrops = catalogGlassEnv.preBlurredBackdrops,
            preBlurredLayers = catalogGlassEnv.preBlurredLayers,
            originShellLayer = controller.originShellLayer,
            originContentLayer = controller.originContentLayer,
            childFrozenLayer = controller.childFrozenLayer,
            shellState = controller.originShellState,
            contentState = controller.originContentState,
            childState = controller.childLayerState,
            cardOriginCornerPx = controller.cardOriginCornerPx,
            screenCornerRadiusPx = controller.screenCornerRadiusPx,
            shellBackingColor = shellBackingColor,
            childContent = { childContent(overlayChild) },
        )
    } else if (controller.activeChild == overlayChild || controller.isRobolectric) {
        childContent(overlayChild)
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

