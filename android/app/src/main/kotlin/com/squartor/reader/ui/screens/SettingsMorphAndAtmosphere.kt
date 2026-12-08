package com.squartor.reader.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.R
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.data.TtsVoiceOption
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.ui.glass.CoverAssetCache
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
internal data class SettingsHostBridge(
    val books: List<BookEntry> = emptyList(),
    val temporaryAppearanceOverride: AppearanceOverride = AppearanceOverride.none,
    val wallpaperSeedColor: Color? = null,
    val storageFeedbackMessage: String? = null,
    val isSystemDark: Boolean = false,
    val ttsSettings: TtsSettings = TtsSettings(),
    val availableTtsVoices: List<TtsVoiceOption> = emptyList(),
    val onUpdateTtsSettings: (TtsSettings) -> Unit = {},
    val onEnsureTtsVoicesLoaded: () -> Unit = {},
    val onClearStorageFeedback: () -> Unit = {},
    val onClearTemporaryOverride: () -> Unit = {},
    val onSetBrightnessPolicy: (AppBrightnessMode) -> Unit = {},
    val onSetThemeColorSource: (ThemeColorSource) -> Unit = {},
    val onSetCustomThemeColor: (Int) -> Unit = {},
    val onSetKeepScreenOn: (Boolean) -> Unit = {},
    val onSetTrackReadingStats: (Boolean) -> Unit = {},
    val onSetDefaultBookStorageMode: (BookStorageMode) -> Unit = {},
    val onReclaimRedundantCopies: () -> Unit = {},
    val onPickBookFiles: () -> Unit = {},
    val onPickBookFolder: () -> Unit = {},
    val onEnsureCustomShelves: (List<String>) -> Unit = {},
    val onUpdateBookCustomShelves: (String, Set<String>) -> Unit = { _, _ -> },
    val onUpsertWebComicBook: suspend (VeneraComicDetails, Set<String>) -> BookEntry = { _, _ ->
        error("onUpsertWebComicBook is not configured")
    },
)

// Use compositionLocalOf (NOT staticCompositionLocalOf!) because SettingsHostBridge holds `books`
// and updates on every book promotion/reorder — staticCompositionLocalOf at root forces a nuclear
// full-subtree recomposition of all 4 tabs (bypassing tab freezes) on every book exit!
internal val LocalSettingsHostBridge = compositionLocalOf<SettingsHostBridge?> { null }

internal enum class SettingsSubPage(val title: String) {
    Appearance("外观与材质"),
    RenderPerfLab("渲染与性能实验室"),
    Audiobook("听书与语音"),
    ComicSources("扩展与书源"),
    Storage("存储空间"),
    CloudSync("同步与备份"),
    About("关于 SQuartor"),
}

internal enum class SettingsCardSlot {
    TopHeroBanner,
    BentoAppearance,
    BentoStorage,
    UnifiedLowerSheet,
}

internal fun SettingsSubPage.originCardSlot(): SettingsCardSlot = when (this) {
    SettingsSubPage.Appearance -> SettingsCardSlot.BentoAppearance
    SettingsSubPage.Storage -> SettingsCardSlot.BentoStorage
    SettingsSubPage.About,
    SettingsSubPage.CloudSync,
    SettingsSubPage.Audiobook,
    SettingsSubPage.ComicSources,
    SettingsSubPage.RenderPerfLab -> SettingsCardSlot.UnifiedLowerSheet
}

internal fun settingsMorphSmooth01(v: Float): Float {
    val c = v.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

internal fun snapGlassLevel(raw: Float): Float {
    val clamped = raw.coerceIn(0f, 1f)
    return when {
        clamped <= 0.03f -> 0f
        abs(clamped - 0.5f) <= 0.03f -> 0.5f
        clamped >= 0.97f -> 1f
        else -> (clamped * 100f).roundToInt() / 100f
    }
}

internal class MorphRectOutlineShape(
    private val left: Float,
    private val top: Float,
    private val right: Float,
    private val bottom: Float,
    private val cornerPx: Float,
) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val r = right.coerceAtLeast(left + 1f)
        val b = bottom.coerceAtLeast(top + 1f)
        val c = cornerPx.coerceIn(0f, minOf(r - left, b - top) * 0.5f)
        return androidx.compose.ui.graphics.Outline.Rounded(
            RoundRect(
                left = left,
                top = top,
                right = r,
                bottom = b,
                cornerRadius = CornerRadius(c, c),
            ),
        )
    }
}

internal fun clampMorphBounds(
    origin: Rect,
    w: Float,
    h: Float,
): Rect {
    val safeW = w.coerceAtLeast(1f)
    val safeH = h.coerceAtLeast(1f)
    val maxLeft = (safeW - 1f).coerceAtLeast(0f)
    val maxTop = (safeH - 1f).coerceAtLeast(0f)
    val oLeft = origin.left.coerceIn(0f, maxLeft)
    val oTop = origin.top.coerceIn(0f, maxTop)
    val minRight = (oLeft + 8f).coerceAtMost(safeW)
    val minBottom = (oTop + 8f).coerceAtMost(safeH)
    val oRight = origin.right.coerceIn(minRight, safeW)
    val oBottom = origin.bottom.coerceIn(minBottom, safeH)
    return Rect(left = oLeft, top = oTop, right = oRight, bottom = oBottom)
}

@Composable
internal fun SettingsFastPropertyMorphOverlay(
    morphOrigin: Rect,
    pushPopAnim: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    isClosingProvider: () -> Boolean,
    hideForPrep: Boolean,
    forcePreRaster: Boolean,
    cardOriginCornerPx: Float,
    screenCornerRadiusPx: Float,
    isLightPalette: Boolean,
    originCardShellLayer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    isShellRecordedProvider: () -> Boolean,
    shellRecordedSizeProvider: () -> IntSize,
    subPageFrozenLayer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    isSubPageRecordedProvider: () -> Boolean,
    originCardContentLayer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    isContentRecordedProvider: () -> Boolean,
    contentRecordedSizeProvider: () -> IntSize,
    shellBackingColor: Color = if (isLightPalette) Color(0xFFF5F6FA) else Color(0xFF17151C),
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (size.width <= 1f || size.height <= 1f) {
                    alpha = 0f
                    clip = false
                    return@graphicsLayer
                }
                val w = size.width
                val h = size.height
                val t = pushPopAnim.value.coerceIn(0f, 1f)
                val o = clampMorphBounds(morphOrigin, w, h)
                val curLeft = o.left * (1f - t)
                val curTop = o.top * (1f - t)
                val curRight = o.right + (w - o.right) * t
                val curBottom = o.bottom + (h - o.bottom) * t
                val curW = (curRight - curLeft).coerceAtLeast(1f)
                val curH = (curBottom - curTop).coerceAtLeast(1f)
                val curCorner = (cardOriginCornerPx + (screenCornerRadiusPx - cardOriginCornerPx) * settingsMorphSmooth01(t))
                    .coerceIn(0f, minOf(curW, curH) * 0.5f)
                alpha = if (hideForPrep) 0f else 1f
                shape = MorphRectOutlineShape(curLeft, curTop, curRight, curBottom, curCorner)
                clip = true
            }
            // Guaranteed 100% opaque base strictly clipped to MorphRectOutlineShape so Z=0 cards/Hero
            // can NEVER bleed through the morphing card on open OR close (even if shell FBO is recapturing).
            .background(shellBackingColor),
    ) {
        // Child 1: Frozen one-shot glass shell (NEVER reads pushPopAnim in drawBehind!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (size.width <= 1f || size.height <= 1f) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val w = size.width
                    val h = size.height
                    val t = pushPopAnim.value.coerceIn(0f, 1f)
                    val isClosingNow = isClosingProvider()
                    val subAlpha = if (!isClosingNow) {
                        settingsMorphSmooth01(((t - 0.06f) / 0.18f).coerceIn(0f, 1f))
                    } else {
                        settingsMorphSmooth01(((t - 0.18f) / 0.42f).coerceIn(0f, 1f))
                    }
                    val o = clampMorphBounds(morphOrigin, w, h)
                    val curLeft = o.left * (1f - t)
                    val curTop = o.top * (1f - t)
                    val curW = ((o.right + (w - o.right) * t) - curLeft).coerceAtLeast(1f)
                    val curH = ((o.bottom + (h - o.bottom) * t) - curTop).coerceAtLeast(1f)
                    val recSize = shellRecordedSizeProvider()
                    val shellW = recSize.width.toFloat().coerceAtLeast(1f)
                    val shellH = recSize.height.toFloat().coerceAtLeast(1f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = curLeft
                    translationY = curTop
                    scaleX = (curW / shellW).coerceAtLeast(0.05f)
                    scaleY = (curH / shellH).coerceAtLeast(0.05f)
                    alpha = if (subAlpha < 0.996f && isShellRecordedProvider()) 1f else 0f
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                }
                .drawBehind {
                    drawLayer(originCardShellLayer)
                },
        )
        // Child 2: Frozen full-screen SubPage (NEVER reads pushPopAnim in drawBehind!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (size.width <= 1f || size.height <= 1f) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val w = size.width
                    val h = size.height
                    val t = pushPopAnim.value.coerceIn(0f, 1f)
                    val isClosingNow = isClosingProvider()
                    val subAlpha = if (!isClosingNow) {
                        settingsMorphSmooth01(((t - 0.06f) / 0.18f).coerceIn(0f, 1f))
                    } else {
                        settingsMorphSmooth01(((t - 0.18f) / 0.42f).coerceIn(0f, 1f))
                    }
                    val o = clampMorphBounds(morphOrigin, w, h)
                    val curLeft = o.left * (1f - t)
                    val curTop = o.top * (1f - t)
                    val curW = ((o.right + (w - o.right) * t) - curLeft).coerceAtLeast(1f)
                    val curH = ((o.bottom + (h - o.bottom) * t) - curTop).coerceAtLeast(1f)
                    val subScale = maxOf(curW / w, curH / h).coerceAtLeast(0.05f)
                    val subDx = curLeft + (curW - w * subScale) * 0.5f
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = subDx
                    translationY = curTop
                    scaleX = subScale
                    scaleY = subScale
                    alpha = if (forcePreRaster && subAlpha <= 0.004f) 0.004f else subAlpha
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                }
                .drawBehind {
                    drawLayer(subPageFrozenLayer)
                },
        )
        // Child 3: Frozen foreground-only card content (NEVER reads pushPopAnim in drawBehind!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (size.width <= 1f || size.height <= 1f) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val w = size.width
                    val h = size.height
                    val t = pushPopAnim.value.coerceIn(0f, 1f)
                    val isClosingNow = isClosingProvider()
                    val cardAlpha = if (!isClosingNow) {
                        1f - settingsMorphSmooth01(((t - 0.02f) / 0.16f).coerceIn(0f, 1f))
                    } else {
                        1f - settingsMorphSmooth01(((t - 0.22f) / 0.40f).coerceIn(0f, 1f))
                    }
                    val o = clampMorphBounds(morphOrigin, w, h)
                    val curLeft = o.left * (1f - t)
                    val curTop = o.top * (1f - t)
                    val curW = ((o.right + (w - o.right) * t) - curLeft).coerceAtLeast(1f)
                    val recW = contentRecordedSizeProvider().width.toFloat().coerceAtLeast(1f)
                    val cardScale = (curW / recW).coerceAtLeast(0.05f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = curLeft
                    translationY = curTop
                    scaleX = cardScale
                    scaleY = cardScale
                    alpha = if (isContentRecordedProvider()) cardAlpha else 0f
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                }
                .drawBehind {
                    drawLayer(originCardContentLayer)
                },
        )
    }
    // Crisp specular rim + subtle contrast hairline along morph outline (never stretches corners!)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                if (hideForPrep || size.width <= 1f || size.height <= 1f) return@drawBehind
                val t = pushPopAnim.value.coerceIn(0f, 1f)
                val isClosingNow = isClosingProvider()
                val subAlpha = if (!isClosingNow) {
                    settingsMorphSmooth01(((t - 0.06f) / 0.18f).coerceIn(0f, 1f))
                } else {
                    settingsMorphSmooth01(((t - 0.16f) / 0.48f).coerceIn(0f, 1f))
                }
                val midFlightFactor = settingsMorphSmooth01((t / 0.16f).coerceIn(0f, 1f))
                val edgeWeight = (1f - subAlpha) * midFlightFactor
                if (edgeWeight <= 0.005f) return@drawBehind
                val w = size.width
                val h = size.height
                val o = clampMorphBounds(morphOrigin, w, h)
                val curLeft = o.left * (1f - t)
                val curTop = o.top * (1f - t)
                val curW = ((o.right + (w - o.right) * t) - curLeft).coerceAtLeast(1f)
                val curH = ((o.bottom + (h - o.bottom) * t) - curTop).coerceAtLeast(1f)
                val curCorner = (cardOriginCornerPx + (screenCornerRadiusPx - cardOriginCornerPx) * settingsMorphSmooth01(t))
                    .coerceIn(0f, minOf(curW, curH) * 0.5f)
                if (isLightPalette) {
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.065f * edgeWeight),
                        topLeft = Offset(curLeft, curTop),
                        size = Size(curW, curH),
                        cornerRadius = CornerRadius(curCorner, curCorner),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                val rimAlpha = edgeWeight * (if (isLightPalette) 0.58f else 0.18f)
                drawRoundRect(
                    color = Color.White.copy(alpha = rimAlpha),
                    topLeft = Offset(curLeft, curTop),
                    size = Size(curW, curH),
                    cornerRadius = CornerRadius(curCorner, curCorner),
                    style = Stroke(width = 0.8.dp.toPx()),
                )
            },
    )
}


internal object SettingsHeroExtractedColorCache {
    private val cache = java.util.concurrent.ConcurrentHashMap<Int, Pair<Color, Color>>()
    fun get(resId: Int): Pair<Color, Color>? = cache[resId]
    fun put(resId: Int, pair: Pair<Color, Color>) {
        cache[resId] = pair
    }
}

internal object SettingsHeroBakedCache {
    private val cache = object : LinkedHashMap<Int, ImageBitmap>(6, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ImageBitmap>?): Boolean = size > 4
    }

    @Synchronized
    fun get(key: Int): ImageBitmap? = cache[key]

    @Synchronized
    fun put(key: Int, bitmap: ImageBitmap) {
        cache[key] = bitmap
    }
}

internal fun prewarmSettingsColdStartAssets(
    context: android.content.Context,
    palette: AppPalette,
) {
    val isLight = palette.isLight
    val heroRes = R.drawable.settings_hero
    // 1. Decode Settings Hero lossless PNG off the UI thread so Tab 3 Frame 0 never hits synchronous painterResource() decode.
    SettingsHeroBitmapCache.prewarm(context, heroRes)
    // 2. Populate extracted hero color cache off-thread before Tab 3 mounts so Frame 0 glow/backdrop never re-bakes.
    val colors = SettingsHeroExtractedColorCache.get(heroRes) ?: runCatching {
        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
        val bmp = BitmapFactory.decodeResource(context.resources, heroRes, opts)
        if (bmp != null) {
            try {
                CoverAssetCache.extractVibrantColorPair(bmp)?.let { SettingsHeroTheme.themed(it) }
            } finally {
                bmp.recycle()
            }
        } else {
            null
        }
    }.getOrNull()?.also { themed ->
        SettingsHeroExtractedColorCache.put(heroRes, themed)
        SettingsHeroTheme.update(themed)
    } ?: (SettingsHeroTheme.primary to SettingsHeroTheme.secondary)

    // 3. Pre-render the 1/4-res Settings skylight bitmap off the UI thread so Tab 3 first draw is 0.00ms CPU.
    val dm = context.resources.displayMetrics
    val fullW = dm.widthPixels.coerceAtLeast(360)
    val fullH = dm.heightPixels.coerceAtLeast(640)
    val baseCanvas = iosSettingsCanvasBackground(palette)
    fun systemDimenPx(name: String): Int = runCatching {
        val id = context.resources.getIdentifier(name, "dimen", "android")
        if (id > 0) context.resources.getDimensionPixelSize(id) else 0
    }.getOrDefault(0)
    val topGlowHeightPx = systemDimenPx("status_bar_height") + (166f * dm.density).roundToInt()
    SettingsAtmosphereGlowBitmapCache.getOrRender(
        fullW = fullW,
        fullH = fullH,
        baseCanvas = baseCanvas,
        accentColor = colors.first,
        isLight = isLight,
        topGlowHeightPx = topGlowHeightPx,
    )
}

internal fun settingsAtmosphereGlowSignature(
    isLight: Boolean,
    accentColor: Color,
    topGlowHeightPx: Int,
    surfaceMaterial: SurfaceMaterialMode,
    glassBlurLevel: Float,
): Long {
    var signature = if (isLight) 1L else 0L
    signature = 31L * signature + accentColor.toArgb().toLong()
    signature = 31L * signature + topGlowHeightPx.toLong()
    signature = 31L * signature + surfaceMaterial.ordinal.toLong()
    signature = 31L * signature + (glassBlurLevel * 100f).roundToInt().toLong()
    return signature
}

internal object SettingsAtmosphereGlowBitmapCache {
    private val cache = object : LinkedHashMap<Long, ImageBitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ImageBitmap>?): Boolean = size > 6
    }

    @Synchronized
    fun getOrRender(
        fullW: Int,
        fullH: Int,
        baseCanvas: Color,
        accentColor: Color,
        isLight: Boolean,
        topGlowHeightPx: Int,
        bottomGlowColor: Color = accentColor,
        bottomGlowHeightPx: Int = (fullH * 0.22f).roundToInt(),
    ): ImageBitmap {
        val dsW = (fullW / 4).coerceIn(64, 360)
        val dsH = (fullH / 4).coerceIn(64, 720)
        var key = dsW.toLong()
        key = 31L * key + dsH.toLong()
        key = 31L * key + baseCanvas.toArgb().toLong()
        key = 31L * key + accentColor.toArgb().toLong()
        key = 31L * key + bottomGlowColor.toArgb().toLong()
        key = 31L * key + if (isLight) 1L else 0L
        key = 31L * key + topGlowHeightPx.toLong()
        key = 31L * key + bottomGlowHeightPx.toLong()
        cache[key]?.let { return it }

        val bmp = android.graphics.Bitmap.createBitmap(dsW, dsH, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(baseCanvas.toArgb())

        val w = dsW.toFloat()
        val h = dsH.toFloat()
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.DITHER_FLAG)
        val verticalScale = dsH.toFloat() / fullH.coerceAtLeast(1).toFloat()
        val topHeight = (topGlowHeightPx * verticalScale).coerceIn(1f, h)
        val topPeakAlpha = if (isLight) 0.085f else 0.095f
        paint.shader = android.graphics.LinearGradient(
            0f,
            0f,
            0f,
            topHeight,
            intArrayOf(
                accentColor.copy(alpha = topPeakAlpha).toArgb(),
                accentColor.copy(alpha = topPeakAlpha * 0.36f).toArgb(),
                accentColor.copy(alpha = 0f).toArgb(),
            ),
            floatArrayOf(0f, 0.52f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, topHeight, paint)

        if (!isLight && bottomGlowHeightPx > 1) {
            val botHeight = (bottomGlowHeightPx * verticalScale).coerceIn(1f, h)
            val botTop = (h - botHeight).coerceAtLeast(0f)
            val botPeakAlpha = 0.085f
            paint.shader = android.graphics.LinearGradient(
                0f,
                botTop,
                0f,
                h,
                intArrayOf(
                    bottomGlowColor.copy(alpha = 0f).toArgb(),
                    bottomGlowColor.copy(alpha = botPeakAlpha * 0.34f).toArgb(),
                    bottomGlowColor.copy(alpha = botPeakAlpha).toArgb(),
                ),
                floatArrayOf(0f, 0.56f, 1f),
                android.graphics.Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, botTop, w, h, paint)
        }

        val imageBitmap = bmp.asImageBitmap()
        cache[key] = imageBitmap
        return imageBitmap
    }
}

/**
 * 设置页氛围光背景：与主舞台完全同参数的顶部线性天光 + 深色模式底部 Dock 氛围光。
 * 1/4 分辨率抖动烘焙后，可见背景、玻璃预模糊与 Hero 过渡共用同一张位图。
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun SettingsThemeAtmosphereGlow(
    palette: AppPalette,
    accentColor: Color,
    topGlowHeightPx: Int,
) {
    val isLight = palette.isLight
    val baseCanvas = iosSettingsCanvasBackground(palette)
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val dockBottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(navBottom)
    val density = LocalDensity.current
    val bottomGlowHeightPx = with(density) { (dockBottom + 160.dp).roundToPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val wPx = size.width.roundToInt()
                val hPx = size.height.roundToInt()
                if (wPx <= 1 || hPx <= 1) return@drawBehind
                val bmp = SettingsAtmosphereGlowBitmapCache.getOrRender(
                    fullW = wPx,
                    fullH = hPx,
                    baseCanvas = baseCanvas,
                    accentColor = accentColor,
                    isLight = isLight,
                    topGlowHeightPx = topGlowHeightPx,
                    bottomGlowColor = accentColor,
                    bottomGlowHeightPx = bottomGlowHeightPx,
                )
                drawImage(
                    image = bmp,
                    dstSize = IntSize(wPx, hPx),
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                )
            },
    )
}

