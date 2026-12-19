package com.squartor.reader.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntSize
import com.squartor.reader.R
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.data.TtsVoiceOption
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookStorageMode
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
    val onApplyImportedComicProgress: suspend (String, Int, Int, Int, Long) -> Unit = { _, _, _, _, _ -> },
    val onRecordImportedTransientComicHistory: suspend (String, String, String, String, String, String, Int, Int, Int, Long) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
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

internal fun snapGlassLevel(raw: Float): Float {
    val clamped = raw.coerceIn(0f, 1f)
    return when {
        clamped <= 0.03f -> 0f
        abs(clamped - 0.5f) <= 0.03f -> 0.5f
        clamped >= 0.97f -> 1f
        else -> (clamped * 100f).roundToInt() / 100f
    }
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
    SettingsHeroBitmapCache.prewarm(context, heroRes)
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
    glassBlurLevel: Float,
): Long {
    var signature = if (isLight) 1L else 0L
    signature = 31L * signature + accentColor.toArgb().toLong()
    signature = 31L * signature + topGlowHeightPx.toLong()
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
        @Suppress("UNUSED_PARAMETER") accentColor: Color,
        @Suppress("UNUSED_PARAMETER") isLight: Boolean,
        @Suppress("UNUSED_PARAMETER") topGlowHeightPx: Int,
        @Suppress("UNUSED_PARAMETER") bottomGlowColor: Color = accentColor,
        @Suppress("UNUSED_PARAMETER") bottomGlowHeightPx: Int = 0,
    ): ImageBitmap {
        val dsW = (fullW / 4).coerceIn(64, 360)
        val dsH = (fullH / 4).coerceIn(64, 720)
        var key = dsW.toLong()
        key = 31L * key + dsH.toLong()
        key = 31L * key + baseCanvas.toArgb().toLong()
        cache[key]?.let { return it }

        val bmp = android.graphics.Bitmap.createBitmap(dsW, dsH, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(baseCanvas.toArgb())

        val imageBitmap = bmp.asImageBitmap()
        cache[key] = imageBitmap
        return imageBitmap
    }
}

/**
 * 设置页氛围光背景：顶部线性天光（无底部 Dock 氛围光，保持设置页底部干净纯色）。
 * 1/4 分辨率抖动烘焙后，可见背景与玻璃预模糊共用同一张位图。
 */
@Composable
internal fun SettingsThemeAtmosphereGlow(
    palette: AppPalette,
    accentColor: Color,
    topGlowHeightPx: Int,
) {
    val isLight = palette.isLight
    val baseCanvas = iosSettingsCanvasBackground(palette)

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
                    bottomGlowHeightPx = 0,
                )
                drawImage(
                    image = bmp,
                    dstSize = IntSize(wPx, hPx),
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                )
            },
    )
}
