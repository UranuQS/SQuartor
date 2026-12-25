package com.squartor.reader.model

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

enum class AppThemeId(val label: String, val seedColor: Color) {
    wallpaper("壁纸", Color(0xFF2F6FA8)),
    wine("酒红", Color(0xFFB00046)),
    blue("深蓝", Color(0xFF2F6FA8)),
    green("墨绿", Color(0xFF2E7D5F)),
    brown("暖棕", Color(0xFF9B522F)),
    purple("紫黑", Color(0xFF7D4CC2)),
    black("纯黑", Color(0xFF5B6472));

    companion object {
        fun fromName(name: String?): AppThemeId =
            entries.firstOrNull { it.name == name } ?: wine
    }
}

enum class ReaderBackgroundId(val label: String) {
    theme("主题"),
    warm("暖棕"),
    black("黑色"),
    paper("米白"),
    green("纯白");

    companion object {
        fun fromName(name: String?): ReaderBackgroundId =
            entries.firstOrNull { it.name == name } ?: green
    }
}

enum class AppBrightnessMode(val label: String) {
    system("跟随系统"),
    scheduled("定时切换"),
    light("浅色"),
    dark("深色");

    companion object {
        fun fromName(name: String?): AppBrightnessMode =
            entries.firstOrNull { it.name == name } ?: system
    }
}

enum class ReadingFlowMode(val label: String) {
    cover("覆盖"),
    slide("平移"),
    curl("仿真"),
    scroll("滚动");

    val isPaged: Boolean
        get() = this != scroll

    companion object {
        val paged: ReadingFlowMode get() = cover

        fun fromName(name: String?, legacyPageTurnAnimation: Boolean = false): ReadingFlowMode =
            when (name) {
                "cover" -> cover
                "slide" -> slide
                "curl" -> curl
                "scroll" -> scroll
                "paged" -> if (legacyPageTurnAnimation) curl else cover
                else -> entries.firstOrNull { it.name == name } ?: cover
            }
    }
}

enum class AmbientGlowSource(val label: String) {
    bookCover("在读封面取色"),
    appTheme("应用主题色");

    companion object {
        fun fromName(name: String?): AmbientGlowSource =
            entries.firstOrNull { it.name == name } ?: bookCover
    }
}

enum class ThemeColorSource(val label: String) {
    bookCover("在读封面"),
    wallpaper("系统壁纸"),
    custom("自定义");

    companion object {
        fun fromName(name: String?): ThemeColorSource =
            entries.firstOrNull { it.name == name } ?: bookCover
    }
}

enum class LightWaterfallFilter(
    val label: String,
    val description: String,
) {
    duotone(
        label = "双色调",
        description = "冷暗主题色 × 暖奶油金高光（iPad 锁屏双色调同源），冷暖电影层次分明。",
    ),
    tritone(
        label = "三色调极光",
        description = "深宝石暗部 → 鲜活高饱和中调 → 暖象牙高光三段过渡，彻底防发灰。",
    ),
    tinted(
        label = "柔彩滤光片",
        description = "保留约 42% 书封原本鲜活色彩，叠加主题色玻璃滤光片统一氛围。",
    ),
    split(
        label = "富士分离色调",
        description = "清澈日系胶片质感，保留通透自然书封原色与极轻暗部冷调分离，配无染色清澈玻璃。",
    ),
    obsidianSkylight(
        label = "黑曜天光",
        description = "纯锐中性黑曜石墨封面浮雕彻底解耦色彩，顶部铺洒丝绸主题天光，极端配色亦克制通透。",
    ),
    cinema(
        label = "原彩影院柔幕",
        description = "深色影院柔幕，保留书封鲜活原彩与克制暗调层次，搭配深色液态玻璃。",
    ),
    halftone(
        label = "漫画网点",
        description = "45° 日漫印刷网点，点径随封面明暗有大有小；浅色沿用主题水洗色调，深色融入黑曜天光。",
    );

    /**
     * Whether this Light Mode waterfall filter uses the Theme Color-Wash stage (`duotone` / `tritone` / `halftone`:
     * theme-tinted glass wash + white ink + pastel dissolve bridge).
     */
    val usesLightColorWashStage: Boolean
        get() = this == duotone || this == tritone || this == halftone

    companion object {
        val lightEntries: List<LightWaterfallFilter> = listOf(duotone, tritone, halftone)
        val darkEntries: List<LightWaterfallFilter> = listOf(cinema, obsidianSkylight, split, halftone)

        fun entriesFor(isLight: Boolean): List<LightWaterfallFilter> =
            if (isLight) lightEntries else darkEntries

        fun coerceForBrightness(filter: LightWaterfallFilter, isLight: Boolean): LightWaterfallFilter =
            if (isLight) {
                when (filter) {
                    duotone, tritone, halftone -> filter
                    else -> duotone
                }
            } else {
                when (filter) {
                    duotone, tritone -> cinema
                    tinted -> split
                    else -> filter
                }
            }

        fun fromName(
            name: String?,
            fallback: LightWaterfallFilter = duotone,
        ): LightWaterfallFilter =
            when (name) {
                "mistDecoupled", "galleryBeam" -> obsidianSkylight
                "tinted" -> split
                else -> entries.firstOrNull { it.name == name } ?: fallback
            }
    }
}

enum class LightWaterfallTransitionStyle(
    val label: String,
    val description: String,
) {
    auroraWave(
        label = "极光波浪",
        description = "宽幅舒缓的丝绸极光波浪持续横向漂移，柔润波峰轻垂、波谷自然溶入纯净底色。",
    ),
    prismCloud(
        label = "棱镜光云",
        description = "三团邻近色透明光云高低错落、差速横向交融，像柔光透过棱镜轻拂画布。",
    );

    companion object {
        fun fromName(name: String?): LightWaterfallTransitionStyle =
            entries.firstOrNull { it.name == name } ?: auroraWave
    }
}

enum class StatsEchoCoverFilter(
    val label: String,
    val badgeLabel: String,
    val description: String,
) {
    mangaBw(
        label = "漫画黑白",
        badgeLabel = "网点墨韵",
        description = "以高反差漫画黑白、轻度网点纸纹与分镜墨线呈现外围封面，令中央全彩阅读拼图如彩页扉页般跃出。",
    ),
    dimmed(
        label = "暗幕聚光",
        badgeLabel = "影院聚光",
        description = "保留原色并压低外围明度，令中央核心阅读记录如舞台追光般鲜明醒目。",
    );

    companion object {
        fun fromName(name: String?): StatsEchoCoverFilter =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: mangaBw
    }
}

enum class StatsPosterLayoutMode(
    val label: String,
    val description: String,
) {
    centerFocus(
        label = "中心聚焦",
        description = "阅读时长最长的主角封面位于画面正中央，其余封面按时长由内向外递减环绕。",
    ),
    topWaterfall(
        label = "顶部瀑布",
        description = "阅读时长最长的封面置于左上角，其余封面按时长自上而下依次铺排。",
    );

    companion object {
        fun fromName(name: String?): StatsPosterLayoutMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: centerFocus
    }
}

enum class AppearanceOverride { none, light, dark }

enum class JapaneseTextDisplayMode(val label: String) {
    normal("原样"),
    dim("淡化"),
    hide("仅译文");

    companion object {
        fun fromName(name: String?, legacyDim: Boolean = false, legacyHide: Boolean = false): JapaneseTextDisplayMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?: when {
                    legacyHide -> hide
                    legacyDim -> dim
                    else -> normal
                }
    }
}

@Immutable
data class BookReadingOverride(
    val fontSize: Float,
    val fontWeightValue: Int,
    val lineHeight: Float,
    val paragraphSpacing: Float,
    val letterSpacing: Float,
    val pageMargin: Float,
    val verticalMargin: Float,
    val firstLineIndent: Boolean,
    val dimJapaneseText: Boolean,
    val hideJapaneseText: Boolean = false,
    val verticalWriting: Boolean = false,
    val fontName: String,
    val fontPath: String?,
    val readingFlow: ReadingFlowMode,
    val readerBackground: ReaderBackgroundId,
    val autoNightPaper: Boolean,
    val scopeBannerDismissed: Boolean = false,
) {
    fun diffCountAgainst(global: ReadingStyle, isManga: Boolean = false): Int {
        val baseline = global.globalDefaultsForMedia(isManga)
        var count = 0
        if (abs(fontSize - baseline.fontSize) > 0.01f) count++
        if (fontWeightValue != baseline.fontWeightValue) count++
        if (abs(lineHeight - baseline.lineHeight) > 0.005f) count++
        if (abs(paragraphSpacing - baseline.paragraphSpacing) > 0.01f) count++
        if (abs(letterSpacing - baseline.letterSpacing) > 0.005f) count++
        if (abs(pageMargin - baseline.pageMargin) > 0.01f) count++
        if (abs(verticalMargin - baseline.verticalMargin) > 0.01f) count++
        if (firstLineIndent != baseline.firstLineIndent) count++
        if (dimJapaneseText != baseline.dimJapaneseText || hideJapaneseText != baseline.hideJapaneseText) count++
        if (verticalWriting != baseline.verticalWriting) count++
        val normFontName = fontName.trim()
        val globalFontName = baseline.fontName?.trim().orEmpty()
        val normFontPath = fontPath?.takeIf { it.isNotBlank() }
        val globalFontPath = baseline.fontPath?.takeIf { it.isNotBlank() }
        if (normFontName != globalFontName || normFontPath != globalFontPath) count++
        if (readingFlow != baseline.readingFlow) count++
        if (readerBackground != baseline.readerBackground) count++
        if (autoNightPaper != baseline.autoNightPaper) count++
        return count
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("fontSize", fontSize.toDouble())
        put("fontWeightValue", fontWeightValue)
        put("lineHeight", lineHeight.toDouble())
        put("paragraphSpacing", paragraphSpacing.toDouble())
        put("letterSpacing", letterSpacing.toDouble())
        put("pageMargin", pageMargin.toDouble())
        put("verticalMargin", verticalMargin.toDouble())
        put("firstLineIndent", firstLineIndent)
        put("dimJapaneseText", dimJapaneseText)
        put("hideJapaneseText", hideJapaneseText)
        put("verticalWriting", verticalWriting)
        put("fontName", fontName)
        put("fontPath", fontPath ?: JSONObject.NULL)
        put("readingFlow", readingFlow.name)
        put("readerBackground", readerBackground.name)
        put("autoNightPaper", autoNightPaper)
        put("scopeBannerDismissed", scopeBannerDismissed)
    }

    companion object {
        fun fromGlobal(global: ReadingStyle, isManga: Boolean = false): BookReadingOverride =
            global.globalDefaultsForMedia(isManga).toBookReadingOverride()

        fun fromJson(json: JSONObject?): BookReadingOverride? {
            if (json == null) return null
            val rawFontName = if (json.isNull("fontName")) "" else json.optString("fontName", "")
            val rawFontPath = json.optString("fontPath").takeIf { it.isNotEmpty() && !json.isNull("fontPath") }
            return BookReadingOverride(
                fontSize = json.optDouble("fontSize", 20.0).toFloat().coerceIn(14f, 32f),
                fontWeightValue = json.optInt("fontWeightValue", 400).coerceIn(100, 900),
                lineHeight = json.optDouble("lineHeight", 1.85).toFloat().coerceIn(1.2f, 2.6f),
                paragraphSpacing = json.optDouble("paragraphSpacing", 14.0).toFloat().coerceIn(0f, 30f),
                letterSpacing = json.optDouble("letterSpacing", 0.4).toFloat().coerceIn(0f, 2f),
                pageMargin = json.optDouble("pageMargin", 28.0).toFloat().coerceIn(0f, 52f),
                verticalMargin = json.optDouble("verticalMargin", 48.0).toFloat().coerceIn(4f, 96f),
                firstLineIndent = json.optBoolean("firstLineIndent", true),
                dimJapaneseText = json.optBoolean("dimJapaneseText", false),
                hideJapaneseText = json.optBoolean("hideJapaneseText", false),
                verticalWriting = json.optBoolean("verticalWriting", false),
                fontName = rawFontName,
                fontPath = rawFontPath,
                readingFlow = ReadingFlowMode.fromName(json.optString("readingFlow")),
                readerBackground = ReaderBackgroundId.fromName(json.optString("readerBackground")),
                autoNightPaper = json.optBoolean("autoNightPaper", true),
                scopeBannerDismissed = json.optBoolean("scopeBannerDismissed", false),
            )
        }
    }
}

@Immutable
data class AppPalette(
    val id: AppThemeId,
    val label: String,
    val background: Color,
    val surface: Color,
    val card: Color,
    val cardAlt: Color,
    val line: Color,
    val primary: Color,
    val primarySoft: Color,
    val text: Color,
    val muted: Color,
    val subtle: Color,
    val blueMuted: Color,
) {
    val isLight: Boolean get() = background.luminance() > 0.5f
    val accentText: Color
        get() = if (isLight) {
            if (text.luminance() > 0.5f) {
                // Light-on-wash glass polarity (e.g. white-ink popovers over Light Mode tinted
                // waterfalls): preserve luminous pure-white primary instead of white-canvas ink.
                primary
            } else if (primary.luminance() >= 0.42f) {
                // Preserve primary's actual hue when darkening for #FFFFFF canvas legibility so
                // bright non-yellow colors (cyan/mint/white) never collapse into amber/brown.
                val r = primary.red
                val g = primary.green
                val b = primary.blue
                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                val delta = maxC - minC
                val sat = if (maxC > 1e-4f) delta / maxC else 0f
                val hue = if (delta <= 1e-4f) {
                    0f
                } else {
                    val rawH = when (maxC) {
                        r -> 60f * (((g - b) / delta) % 6f)
                        g -> 60f * (((b - r) / delta) + 2f)
                        else -> 60f * (((r - g) / delta) + 4f)
                    }
                    if (rawH < 0f) rawH + 360f else rawH
                }
                if (sat >= 0.25f && hue in 34f..72f) {
                    Color(0xFFA76200)
                } else {
                    val scale = kotlin.math.sqrt(0.32f / primary.luminance().coerceAtLeast(0.42f))
                        .coerceIn(0.45f, 0.85f)
                    Color(
                        red = (r * scale).coerceIn(0f, 1f),
                        green = (g * scale).coerceIn(0f, 1f),
                        blue = (b * scale).coerceIn(0f, 1f),
                        alpha = primary.alpha,
                    )
                }
            } else {
                primary
            }
        } else {
            primarySoft
        }

    /**
     * Standard Apple OLED Black (#000000) and Apple White (#FFFFFF) canvas shared across Shelf,
     * ReadingNow lower stage, AnnotationsWall, Online Discover/Detail, Updates, and Recent Reading.
     */
    val unifiedDarkCanvas: Color
        get() = Color(0xFF000000)

    val unifiedCanvasBackground: Color
        get() = if (isLight) Color(0xFFFFFFFF) else unifiedDarkCanvas
}

@Immutable
data class ReaderPalette(
    val id: ReaderBackgroundId,
    val label: String,
    val background: Color,
    val text: Color,
    val muted: Color,
)

val darkAppPalettes: Map<AppThemeId, AppPalette> = mapOf(
    AppThemeId.wallpaper to AppPalette(
        id = AppThemeId.wallpaper,
        label = "壁纸",
        background = Color(0xFF000000),
        surface = Color(0xFF121214),
        card = Color(0xFF1C1C1E),
        cardAlt = Color(0xFF2C2C2E),
        line = Color(0xFF38383A),
        primary = Color(0xFF2F6FA8),
        primarySoft = Color(0xFFA9D5FF),
        text = Color(0xFFF5F5F7),
        muted = Color(0xFF98989D),
        subtle = Color(0xFF636366),
        blueMuted = Color(0xFFA9D5FF),
    ),
    AppThemeId.wine to AppPalette(
        id = AppThemeId.wine,
        label = "酒红",
        background = Color(0xFF000000),
        surface = Color(0xFF121214),
        card = Color(0xFF1C1C1E),
        cardAlt = Color(0xFF2C2C2E),
        line = Color(0xFF38383A),
        primary = Color(0xFFB00046),
        primarySoft = Color(0xFFFF9FBD),
        text = Color(0xFFF5F5F7),
        muted = Color(0xFF98989D),
        subtle = Color(0xFF636366),
        blueMuted = Color(0xFFA9D5FF),
    ),
    AppThemeId.blue to AppPalette(
        id = AppThemeId.blue,
        label = "深蓝",
        background = Color(0xFF000000),
        surface = Color(0xFF121214),
        card = Color(0xFF1C1C1E),
        cardAlt = Color(0xFF2C2C2E),
        line = Color(0xFF38383A),
        primary = Color(0xFF2F6FA8),
        primarySoft = Color(0xFFA9D5FF),
        text = Color(0xFFF5F5F7),
        muted = Color(0xFF98989D),
        subtle = Color(0xFF636366),
        blueMuted = Color(0xFFA9D5FF),
    ),
    AppThemeId.green to AppPalette(
        id = AppThemeId.green,
        label = "墨绿",
        background = Color(0xFF000000),
        surface = Color(0xFF121214),
        card = Color(0xFF1C1C1E),
        cardAlt = Color(0xFF2C2C2E),
        line = Color(0xFF38383A),
        primary = Color(0xFF2E7D5F),
        primarySoft = Color(0xFFA7E6CE),
        text = Color(0xFFF5F5F7),
        muted = Color(0xFF98989D),
        subtle = Color(0xFF636366),
        blueMuted = Color(0xFFB3D8FF),
    ),
    AppThemeId.brown to AppPalette(
        id = AppThemeId.brown,
        label = "暖棕",
        background = Color(0xFF000000),
        surface = Color(0xFF121214),
        card = Color(0xFF1C1C1E),
        cardAlt = Color(0xFF2C2C2E),
        line = Color(0xFF38383A),
        primary = Color(0xFF9B522F),
        primarySoft = Color(0xFFFFC49F),
        text = Color(0xFFF5F5F7),
        muted = Color(0xFF98989D),
        subtle = Color(0xFF636366),
        blueMuted = Color(0xFFC2DDFF),
    ),
    AppThemeId.purple to AppPalette(
        id = AppThemeId.purple,
        label = "紫黑",
        background = Color(0xFF000000),
        surface = Color(0xFF121214),
        card = Color(0xFF1C1C1E),
        cardAlt = Color(0xFF2C2C2E),
        line = Color(0xFF38383A),
        primary = Color(0xFF7D4CC2),
        primarySoft = Color(0xFFD1B2FF),
        text = Color(0xFFF5F5F7),
        muted = Color(0xFF98989D),
        subtle = Color(0xFF636366),
        blueMuted = Color(0xFFB9DCFF),
    ),
    AppThemeId.black to AppPalette(
        id = AppThemeId.black,
        label = "纯黑",
        background = Color(0xFF000000),
        surface = Color(0xFF121214),
        card = Color(0xFF1C1C1E),
        cardAlt = Color(0xFF2C2C2E),
        line = Color(0xFF38383A),
        primary = Color(0xFF5B6472),
        primarySoft = Color(0xFFD5DDE9),
        text = Color(0xFFF5F5F7),
        muted = Color(0xFF98989D),
        subtle = Color(0xFF636366),
        blueMuted = Color(0xFFA9D5FF),
    ),
)

val readerPalettes: Map<ReaderBackgroundId, ReaderPalette> = mapOf(
    ReaderBackgroundId.theme to ReaderPalette(
        id = ReaderBackgroundId.theme,
        label = "主题",
        background = Color(0xFF1A1B26),
        text = Color(0xFFECEEF6),
        muted = Color(0xFFA2A6B8),
    ),
    ReaderBackgroundId.warm to ReaderPalette(
        id = ReaderBackgroundId.warm,
        label = "暖棕",
        background = Color(0xFF17100D),
        text = Color(0xFFEADFD8),
        muted = Color(0xFFB7A8A0),
    ),
    ReaderBackgroundId.black to ReaderPalette(
        id = ReaderBackgroundId.black,
        label = "黑色",
        background = Color(0xFF000000),
        text = Color(0xFFDEDEDE),
        muted = Color(0xFF9A9A9A),
    ),
    ReaderBackgroundId.paper to ReaderPalette(
        id = ReaderBackgroundId.paper,
        label = "米白",
        background = Color(0xFFF2E5CF),
        text = Color(0xFF30241B),
        muted = Color(0xFF806B58),
    ),
    ReaderBackgroundId.green to ReaderPalette(
        id = ReaderBackgroundId.green,
        label = "纯白",
        background = Color(0xFFFFFFFF),
        text = Color(0xFF1A1A1E),
        muted = Color(0xFF6E6E76),
    ),
)

private fun mixColors(a: Color, b: Color, amount: Float): Color {
    val inv = 1f - amount
    return Color(
        red = (a.red * inv + b.red * amount).coerceIn(0f, 1f),
        green = (a.green * inv + b.green * amount).coerceIn(0f, 1f),
        blue = (a.blue * inv + b.blue * amount).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

/**
 * Resolves the `主题` reader paper preset from the current [AppPalette] so it always stays
 * visibly distinct from both pure black (`黑色`) and warm espresso (`暖棕`) in dark mode,
 * as well as warm parchment (`米白`) and eye-care green (`护眼`) in light mode.
 */
fun resolveThemeReaderPalette(palette: AppPalette): ReaderPalette {
    return if (palette.isLight) {
        ReaderPalette(
            id = ReaderBackgroundId.theme,
            label = "主题",
            background = mixColors(Color(0xFFEDF1F8), palette.primary, 0.09f),
            text = Color(0xFF1A1C26),
            muted = mixColors(Color(0xFF606474), palette.primary, 0.16f),
        )
    } else {
        ReaderPalette(
            id = ReaderBackgroundId.theme,
            label = "主题",
            background = mixColors(Color(0xFF151620), palette.primary, 0.12f),
            text = mixColors(Color(0xFFEEF0F7), palette.primarySoft, 0.08f),
            muted = mixColors(Color(0xFFA0A4B6), palette.primarySoft, 0.14f),
        )
    }
}

fun buildPaletteFromSeed(
    seed: Color,
    isLight: Boolean,
    label: String,
    id: AppThemeId,
): AppPalette {
    val hsl = FloatArray(3)
    android.graphics.Color.RGBToHSV(
        (seed.red * 255).roundToInt().coerceIn(0, 255),
        (seed.green * 255).roundToInt().coerceIn(0, 255),
        (seed.blue * 255).roundToInt().coerceIn(0, 255),
        hsl,
    )
    val origHue = hsl[0]
    val origSat = hsl[1]
    val origVal = hsl[2]
    val isSunlitYellowSeed = origHue in 38f..64f && origSat >= 0.42f && origVal >= 0.72f
    if (isSunlitYellowSeed) {
        hsl[0] = origHue.coerceIn(42f, 52f)
        hsl[1] = origSat.coerceIn(0.66f, 0.80f)
        hsl[2] = origVal.coerceIn(0.90f, 0.97f)
    } else {
        hsl[1] = (hsl[1] * 0.78f).coerceIn(0.18f, 0.44f)
        hsl[2] = hsl[2].coerceIn(0.46f, 0.68f)
    }
    val normalizedPrimary = Color(android.graphics.Color.HSVToColor(hsl))
    return if (isLight) {
        AppPalette(
            id = id,
            label = label,
            background = Color(0xFFFFFFFF),
            surface = Color(0xFFFFFFFF),
            card = Color(0xFFFFFFFF),
            cardAlt = Color(0xFFEEEEF0),
            line = Color(0xFFE5E5EA),
            primary = normalizedPrimary,
            primarySoft = mixColors(normalizedPrimary, Color.White, 0.38f),
            text = Color(0xFF0E0E12),
            muted = Color(0xFF282830),
            subtle = Color(0xFF50505A),
            blueMuted = Color(0xFF007AFF),
        )
    } else {
        AppPalette(
            id = id,
            label = label,
            background = Color(0xFF000000),
            surface = Color(0xFF121214),
            card = Color(0xFF1C1C1E),
            cardAlt = Color(0xFF2C2C2E),
            line = Color(0xFF38383A),
            primary = normalizedPrimary,
            primarySoft = mixColors(normalizedPrimary, Color.White, 0.46f),
            text = Color(0xFFF5F5F7),
            muted = Color(0xFFB4B4BC),
            subtle = Color(0xFF82828A),
            blueMuted = Color(0xFF64D2FF),
        )
    }
}

@Immutable
data class ReadingStyle(
    val brightnessMode: AppBrightnessMode = AppBrightnessMode.system,
    val dayStartHour: Int = 7,
    val nightStartHour: Int = 22,
    val autoNightPaper: Boolean = true,
    val appTheme: AppThemeId = AppThemeId.wine,
    val customThemeColorValue: Int? = null,
    val readerBackground: ReaderBackgroundId = ReaderBackgroundId.green,
    val fontSize: Float = 20f,
    val lineHeight: Float = 1.85f,
    val paragraphSpacing: Float = 14f,
    val letterSpacing: Float = 0.4f,
    val pageMargin: Float = 28f,
    val verticalMargin: Float = 48f,
    val readingFlow: ReadingFlowMode = ReadingFlowMode.paged,
    val tapPageTurnEnabled: Boolean = true,
    val reverseTapPageTurn: Boolean = false,
    val volumeKeyPageTurn: Boolean = false,
    val reverseVolumeKeyPageTurn: Boolean = false,
    val shelfViewMode: String = "Grid3",
    val shelfBrowseMode: String = "ContinuousScroll",
    val shelfSortMode: String = "Recent",
    val shelfSortAscending: Boolean = false,
    val shelfManualOrders: Map<String, List<String>> = emptyMap(),
    val firstLineIndent: Boolean = true,
    val dimJapaneseText: Boolean = false,
    val hideJapaneseText: Boolean = false,
    val verticalWriting: Boolean = false,
    val pageTurnAnimation: Boolean = false,
    val fontWeightValue: Int = 400,
    val fontName: String? = null,
    val fontPath: String? = null,
    val appFontName: String? = null,
    val appFontPath: String? = null,
    val glassBlurLevel: Float = 0.5f,
    val glassDistortionLevel: Float = 0.5f,
    val readerOverlayOpacity: Float = 0.50f,
    val lightWaterfallFilter: LightWaterfallFilter = LightWaterfallFilter.duotone,
    val lightWaterfallTransitionStyle: LightWaterfallTransitionStyle = LightWaterfallTransitionStyle.auroraWave,
    val darkWaterfallFilter: LightWaterfallFilter = LightWaterfallFilter.cinema,
    val darkWaterfallTransitionStyle: LightWaterfallTransitionStyle = LightWaterfallTransitionStyle.auroraWave,
    val statsEchoCoverFilter: StatsEchoCoverFilter = StatsEchoCoverFilter.mangaBw,
    val statsPosterLayoutMode: StatsPosterLayoutMode = StatsPosterLayoutMode.centerFocus,
    val ambientGlowSource: AmbientGlowSource = AmbientGlowSource.bookCover,
    val defaultBookStorageMode: BookStorageMode = BookStorageMode.LINKED_URI,
    val themeColorSource: ThemeColorSource = ThemeColorSource.bookCover,
    val recentCustomColors: List<Int> = emptyList(),
    val keepScreenOn: Boolean = true,
    val trackReadingStats: Boolean = true,
    val mangaReadingFlow: ReadingFlowMode = ReadingFlowMode.scroll,
    val mangaReaderBackground: ReaderBackgroundId = ReaderBackgroundId.black,
    val mangaEnhancePreset: String = "performance",
    val mangaLoupeEnabled: Boolean = true,
    val mangaRtlEnabled: Boolean = false,
    val mangaDoublePageLandscape: Boolean = true,
    val chineseScriptMode: String = "original",
    val convertAppTraditionalToSimplified: Boolean = false,
    val hideR18InWaterfall: Boolean = false,
    val shelfWaterfallFollowReadingNowColor: Boolean = false,
    val blockedTags: List<String> = emptyList(),
    val blockMatchTitle: Boolean = true,
    val autoCheckUpdatesOnStartup: Boolean = true,
    val seriesDrawerGridMode: Boolean = true,
    val statsGroupBySeries: Boolean = false,
    val recentReadingListView: Boolean = false,
    val onlineComicExtensionEnabled: Boolean = false,
    val onlineNovelExtensionEnabled: Boolean = false,
) {
    val anyOnlineExtensionEnabled: Boolean
        get() = onlineComicExtensionEnabled || onlineNovelExtensionEnabled

    val japaneseTextDisplayMode: JapaneseTextDisplayMode
        get() = when {
            hideJapaneseText -> JapaneseTextDisplayMode.hide
            dimJapaneseText -> JapaneseTextDisplayMode.dim
            else -> JapaneseTextDisplayMode.normal
        }

    fun withJapaneseTextDisplayMode(mode: JapaneseTextDisplayMode): ReadingStyle = when (mode) {
        JapaneseTextDisplayMode.normal -> copy(dimJapaneseText = false, hideJapaneseText = false)
        JapaneseTextDisplayMode.dim -> copy(dimJapaneseText = true, hideJapaneseText = false)
        JapaneseTextDisplayMode.hide -> copy(dimJapaneseText = false, hideJapaneseText = true)
    }

    val fontWeight: FontWeight
        get() = FontWeight(fontWeightValue.coerceIn(100, 900))

    val readerPalette: ReaderPalette
        get() = readerPalettes[readerBackground] ?: readerPalettes[ReaderBackgroundId.green]!!

    fun activeWaterfallFilter(isLight: Boolean): LightWaterfallFilter =
        LightWaterfallFilter.coerceForBrightness(
            if (isLight) lightWaterfallFilter else darkWaterfallFilter,
            isLight = isLight,
        )

    fun activeWaterfallTransitionStyle(isLight: Boolean): LightWaterfallTransitionStyle =
        if (isLight) lightWaterfallTransitionStyle else darkWaterfallTransitionStyle

    fun withActiveWaterfallFilter(isLight: Boolean, filter: LightWaterfallFilter): ReadingStyle {
        val coerced = LightWaterfallFilter.coerceForBrightness(filter, isLight = isLight)
        return if (isLight) copy(lightWaterfallFilter = coerced) else copy(darkWaterfallFilter = coerced)
    }

    fun withActiveWaterfallTransitionStyle(
        isLight: Boolean,
        transitionStyle: LightWaterfallTransitionStyle,
    ): ReadingStyle = if (isLight) {
        copy(lightWaterfallTransitionStyle = transitionStyle)
    } else {
        copy(darkWaterfallTransitionStyle = transitionStyle)
    }

    /**
     * Strips high-frequency reader-only session fields while preserving EVERY app-wide chrome,
     * waterfall filter/transition, glass blur/distortion, theme, stats, T2S, blocking, and font
     * field so toggling reader Aa settings (e.g. `mangaEnhancePreset`, `fontSize`, `readingFlow`)
     * keeps `LocalReadingStyle` structurally equal without dropping app chrome updates.
     */
    fun toChromeGlassStyle(): ReadingStyle = copy(
        brightnessMode = AppBrightnessMode.system,
        autoNightPaper = true,
        readerBackground = ReaderBackgroundId.green,
        fontSize = 20f,
        lineHeight = 1.85f,
        paragraphSpacing = 14f,
        letterSpacing = 0.4f,
        pageMargin = 28f,
        verticalMargin = 48f,
        readingFlow = ReadingFlowMode.paged,
        tapPageTurnEnabled = true,
        reverseTapPageTurn = false,
        volumeKeyPageTurn = false,
        reverseVolumeKeyPageTurn = false,
        firstLineIndent = true,
        dimJapaneseText = false,
        hideJapaneseText = false,
        verticalWriting = false,
        pageTurnAnimation = false,
        readerOverlayOpacity = 0.50f,
        keepScreenOn = true,
        mangaReadingFlow = ReadingFlowMode.scroll,
        mangaReaderBackground = ReaderBackgroundId.black,
        mangaEnhancePreset = "performance",
        mangaLoupeEnabled = true,
        mangaRtlEnabled = false,
        mangaDoublePageLandscape = true,
        chineseScriptMode = "original",
    )

    fun globalDefaultsForMedia(isManga: Boolean): ReadingStyle {
        if (!isManga) return this
        return copy(
            readingFlow = mangaReadingFlow,
            readerBackground = mangaReaderBackground,
        )
    }

    fun effectiveStyleForMedia(
        isManga: Boolean,
        override: BookReadingOverride? = null,
    ): ReadingStyle = globalDefaultsForMedia(isManga).applyOverride(override)

    fun applyOverrideForMedia(
        override: BookReadingOverride?,
        isManga: Boolean,
    ): ReadingStyle {
        if (override == null) return this
        if (!isManga) return applyOverride(override)
        return copy(
            mangaReadingFlow = override.readingFlow,
            mangaReaderBackground = override.readerBackground,
            autoNightPaper = override.autoNightPaper,
        )
    }

    fun updateGlobalForMedia(
        isManga: Boolean,
        transform: (ReadingStyle) -> ReadingStyle,
    ): ReadingStyle {
        if (!isManga) return transform(this)
        val mediaView = globalDefaultsForMedia(isManga = true)
        val nextMedia = transform(mediaView)
        return nextMedia.copy(
            readingFlow = this.readingFlow,
            readerBackground = this.readerBackground,
            mangaReadingFlow = nextMedia.readingFlow,
            mangaReaderBackground = nextMedia.readerBackground,
        )
    }

    fun applyOverride(override: BookReadingOverride?): ReadingStyle {
        if (override == null) return this
        return copy(
            fontSize = override.fontSize,
            fontWeightValue = override.fontWeightValue,
            lineHeight = override.lineHeight,
            paragraphSpacing = override.paragraphSpacing,
            letterSpacing = override.letterSpacing,
            pageMargin = override.pageMargin,
            verticalMargin = override.verticalMargin,
            firstLineIndent = override.firstLineIndent,
            dimJapaneseText = override.dimJapaneseText,
            hideJapaneseText = override.hideJapaneseText,
            verticalWriting = override.verticalWriting,
            fontName = override.fontName.takeIf { it.isNotBlank() },
            fontPath = override.fontPath?.takeIf { it.isNotBlank() },
            readingFlow = override.readingFlow,
            readerBackground = override.readerBackground,
            autoNightPaper = override.autoNightPaper,
        )
    }

    fun withBookOverrideApplied(override: BookReadingOverride): ReadingStyle = applyOverride(override)

    fun toBookReadingOverride(scopeBannerDismissed: Boolean = false): BookReadingOverride = BookReadingOverride(
        fontSize = fontSize,
        fontWeightValue = fontWeightValue,
        lineHeight = lineHeight,
        paragraphSpacing = paragraphSpacing,
        letterSpacing = letterSpacing,
        pageMargin = pageMargin,
        verticalMargin = verticalMargin,
        firstLineIndent = firstLineIndent,
        dimJapaneseText = dimJapaneseText,
        hideJapaneseText = hideJapaneseText,
        verticalWriting = verticalWriting,
        fontName = fontName.orEmpty(),
        fontPath = fontPath?.takeIf { it.isNotBlank() },
        readingFlow = readingFlow,
        readerBackground = readerBackground,
        autoNightPaper = autoNightPaper,
        scopeBannerDismissed = scopeBannerDismissed,
    )

    fun isScheduledLight(nowHour: Int = LocalTime.now().hour): Boolean {
        return if (dayStartHour < nightStartHour) {
            nowHour in dayStartHour until nightStartHour
        } else if (dayStartHour > nightStartHour) {
            nowHour >= dayStartHour || nowHour < nightStartHour
        } else {
            true
        }
    }

    /** Returns true when this style resolves to a light palette for the given device dark state. */
    fun isEffectiveLight(isSystemDark: Boolean): Boolean = when (brightnessMode) {
        AppBrightnessMode.light -> true
        AppBrightnessMode.dark -> false
        AppBrightnessMode.scheduled -> isScheduledLight()
        AppBrightnessMode.system -> !isSystemDark
    }

    /** Cycles cleanly across system, light, and dark with an immediate flip out of system/scheduled. */
    fun nextCycleBrightnessMode(isSystemDark: Boolean): AppBrightnessMode = when (brightnessMode) {
        AppBrightnessMode.system -> if (isSystemDark) AppBrightnessMode.light else AppBrightnessMode.dark
        AppBrightnessMode.light -> if (isSystemDark) AppBrightnessMode.dark else AppBrightnessMode.system
        AppBrightnessMode.dark -> if (isSystemDark) AppBrightnessMode.system else AppBrightnessMode.light
        AppBrightnessMode.scheduled -> if (isScheduledLight()) AppBrightnessMode.dark else AppBrightnessMode.light
    }

    fun resolvePalette(isLight: Boolean, dynamicSeedColor: Color? = null): AppPalette {
        val seed = when (themeColorSource) {
            ThemeColorSource.custom -> customThemeColorValue?.let { Color(it) } ?: appTheme.seedColor
            ThemeColorSource.bookCover, ThemeColorSource.wallpaper ->
                dynamicSeedColor ?: customThemeColorValue?.let { Color(it) } ?: appTheme.seedColor
        }
        if (!isLight && dynamicSeedColor == null && customThemeColorValue == null && appTheme != AppThemeId.wallpaper) {
            return darkAppPalettes[appTheme] ?: darkAppPalettes[AppThemeId.wine]!!
        }
        val label = when {
            themeColorSource == ThemeColorSource.custom && customThemeColorValue != null -> ThemeColorSource.custom.label
            dynamicSeedColor != null -> themeColorSource.label
            else -> appTheme.label
        }
        return buildPaletteFromSeed(
            seed = seed,
            isLight = isLight,
            label = label,
            id = appTheme,
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("brightnessMode", brightnessMode.name)
        put("dayStartHour", dayStartHour)
        put("nightStartHour", nightStartHour)
        put("autoNightPaper", autoNightPaper)
        put("appTheme", appTheme.name)
        put("customThemeColorValue", customThemeColorValue ?: JSONObject.NULL)
        put("readerBackground", readerBackground.name)
        put("fontSize", fontSize.toDouble())
        put("lineHeight", lineHeight.toDouble())
        put("paragraphSpacing", paragraphSpacing.toDouble())
        put("letterSpacing", letterSpacing.toDouble())
        put("pageMargin", pageMargin.toDouble())
        put("verticalMargin", verticalMargin.toDouble())
        put("readingFlow", readingFlow.name)
        put("tapPageTurnEnabled", tapPageTurnEnabled)
        put("reverseTapPageTurn", reverseTapPageTurn)
        put("volumeKeyPageTurn", volumeKeyPageTurn)
        put("reverseVolumeKeyPageTurn", reverseVolumeKeyPageTurn)
        put("shelfViewMode", shelfViewMode)
        put("shelfBrowseMode", shelfBrowseMode)
        put("shelfSortMode", shelfSortMode)
        put("shelfSortAscending", shelfSortAscending)
        put(
            "shelfManualOrders",
            JSONObject().apply {
                shelfManualOrders.forEach { (shelfKey, blockKeys) ->
                    put(shelfKey, JSONArray().apply { blockKeys.forEach { put(it) } })
                }
            },
        )
        put("firstLineIndent", firstLineIndent)
        put("dimJapaneseText", dimJapaneseText)
        put("hideJapaneseText", hideJapaneseText)
        put("verticalWriting", verticalWriting)
        put("pageTurnAnimation", pageTurnAnimation)
        put("fontWeightValue", fontWeightValue)
        put("fontName", fontName ?: JSONObject.NULL)
        put("fontPath", fontPath ?: JSONObject.NULL)
        put("appFontName", appFontName ?: JSONObject.NULL)
        put("appFontPath", appFontPath ?: JSONObject.NULL)
        put("glassBlurLevel", glassBlurLevel.toDouble())
        put("glassDistortionLevel", glassDistortionLevel.toDouble())
        put("readerOverlayOpacity", readerOverlayOpacity.toDouble())
        put("lightWaterfallFilter", lightWaterfallFilter.name)
        put("lightWaterfallTransitionStyle", lightWaterfallTransitionStyle.name)
        put("darkWaterfallFilter", darkWaterfallFilter.name)
        put("darkWaterfallTransitionStyle", darkWaterfallTransitionStyle.name)
        put("statsEchoCoverFilter", statsEchoCoverFilter.name)
        put("statsEchoCoverFilterSchemaVersion", 2)
        put("statsPosterLayoutMode", statsPosterLayoutMode.name)
        put("ambientGlowSource", ambientGlowSource.name)
        put("defaultBookStorageMode", defaultBookStorageMode.name)
        put("themeColorSource", themeColorSource.name)
        put("recentCustomColors", JSONArray().apply { recentCustomColors.forEach { put(it) } })
        put("keepScreenOn", keepScreenOn)
        put("trackReadingStats", trackReadingStats)
        put("mangaReadingFlow", mangaReadingFlow.name)
        put("mangaReaderBackground", mangaReaderBackground.name)
        put("mangaEnhancePreset", normalizeMangaEnhancePresetKey(mangaEnhancePreset))
        put("mangaLoupeEnabled", mangaLoupeEnabled)
        put("mangaRtlEnabled", mangaRtlEnabled)
        put("mangaDoublePageLandscape", mangaDoublePageLandscape)
        put("chineseScriptMode", normalizeChineseScriptModeKey(chineseScriptMode))
        put("convertAppTraditionalToSimplified", convertAppTraditionalToSimplified)
        put("autoCheckUpdatesOnStartup", autoCheckUpdatesOnStartup)
        put("hideR18InWaterfall", hideR18InWaterfall)
        put("shelfWaterfallFollowReadingNowColor", shelfWaterfallFollowReadingNowColor)
        put("blockedTags", JSONArray().apply { blockedTags.forEach { put(it) } })
        put("blockMatchTitle", blockMatchTitle)
        put("seriesDrawerGridMode", seriesDrawerGridMode)
        put("statsGroupBySeries", statsGroupBySeries)
        put("recentReadingListView", recentReadingListView)
        put("onlineComicExtensionEnabled", onlineComicExtensionEnabled)
        put("onlineNovelExtensionEnabled", onlineNovelExtensionEnabled)
    }

    companion object {
        fun fromJson(obj: JSONObject): ReadingStyle {
            val rawAppThemeStr = obj.optString("appTheme").takeIf { obj.has("appTheme") && !obj.isNull("appTheme") && it.isNotEmpty() }
            val appTheme = AppThemeId.fromName(rawAppThemeStr)
            val rawCustomColor = if (obj.isNull("customThemeColorValue") || !obj.has("customThemeColorValue")) {
                null
            } else {
                obj.optInt("customThemeColorValue")
            }
            val ambientGlowSource = AmbientGlowSource.fromName(obj.optString("ambientGlowSource"))
            val (resolvedColorSource, resolvedCustomColor) = if (obj.has("themeColorSource") && !obj.isNull("themeColorSource")) {
                ThemeColorSource.fromName(obj.optString("themeColorSource")) to rawCustomColor
            } else {
                when {
                    rawCustomColor != null -> ThemeColorSource.custom to rawCustomColor
                    rawAppThemeStr == null -> ThemeColorSource.bookCover to null
                    appTheme == AppThemeId.wallpaper -> {
                        val migratedSource = if (ambientGlowSource == AmbientGlowSource.appTheme) {
                            ThemeColorSource.wallpaper
                        } else {
                            ThemeColorSource.bookCover
                        }
                        migratedSource to null
                    }
                    else -> ThemeColorSource.custom to appTheme.seedColor.toArgb()
                }
            }
            val recentColors = buildList {
                val arr = obj.optJSONArray("recentCustomColors")
                if (arr != null) {
                    val seen = HashSet<Int>()
                    for (i in 0 until arr.length()) {
                        val color = arr.optInt(i)
                        if (seen.add(color)) {
                            add(color)
                            if (size >= 6) break
                        }
                    }
                }
            }
            val resolvedNovelBackground = ReaderBackgroundId.fromName(obj.optString("readerBackground"))
            val resolvedNovelFlow = ReadingFlowMode.fromName(
                name = obj.optString("readingFlow"),
                legacyPageTurnAnimation = obj.optBoolean("pageTurnAnimation", false),
            )
            val resolvedMangaFlow = if (obj.has("mangaReadingFlow") && !obj.isNull("mangaReadingFlow")) {
                ReadingFlowMode.fromName(obj.optString("mangaReadingFlow"))
            } else if (obj.has("readingFlow") && !obj.isNull("readingFlow")) {
                resolvedNovelFlow
            } else {
                ReadingFlowMode.scroll
            }
            val resolvedMangaBackground = if (obj.has("mangaReaderBackground") && !obj.isNull("mangaReaderBackground")) {
                ReaderBackgroundId.fromName(obj.optString("mangaReaderBackground"))
            } else if (obj.has("readerBackground") && !obj.isNull("readerBackground")) {
                resolvedNovelBackground
            } else {
                ReaderBackgroundId.black
            }
            return ReadingStyle(
                brightnessMode = AppBrightnessMode.fromName(obj.optString("brightnessMode")),
                dayStartHour = obj.optInt("dayStartHour", 7).coerceIn(0, 23),
                nightStartHour = obj.optInt("nightStartHour", 22).coerceIn(0, 23),
                autoNightPaper = obj.optBoolean("autoNightPaper", true),
                appTheme = appTheme,
                customThemeColorValue = resolvedCustomColor,
                readerBackground = resolvedNovelBackground,
                fontSize = obj.optDouble("fontSize", 20.0).toFloat().coerceIn(14f, 32f),
                lineHeight = obj.optDouble("lineHeight", 1.85).toFloat().coerceIn(1.2f, 2.6f),
                paragraphSpacing = obj.optDouble("paragraphSpacing", 14.0).toFloat().coerceIn(0f, 30f),
                letterSpacing = obj.optDouble("letterSpacing", 0.4).toFloat().coerceIn(0f, 2f),
                pageMargin = obj.optDouble("pageMargin", 28.0).toFloat().coerceIn(0f, 52f),
                verticalMargin = obj.optDouble("verticalMargin", 48.0).toFloat().coerceIn(4f, 96f),
                readingFlow = resolvedNovelFlow,
                tapPageTurnEnabled = obj.optBoolean("tapPageTurnEnabled", true),
                reverseTapPageTurn = obj.optBoolean("reverseTapPageTurn", false),
                volumeKeyPageTurn = obj.optBoolean("volumeKeyPageTurn", false),
                reverseVolumeKeyPageTurn = obj.optBoolean("reverseVolumeKeyPageTurn", false),
                shelfViewMode = obj.optString("shelfViewMode").ifBlank { "Grid3" },
                shelfBrowseMode = obj.optString("shelfBrowseMode").ifBlank { "ContinuousScroll" },
                shelfSortMode = obj.optString("shelfSortMode").ifBlank { "Recent" },
                shelfSortAscending = obj.optBoolean("shelfSortAscending", false),
                shelfManualOrders = obj.optJSONObject("shelfManualOrders")?.let { ordersObj ->
                    buildMap {
                        val keys = ordersObj.keys()
                        while (keys.hasNext()) {
                            val shelfKey = keys.next()
                            val arr = ordersObj.optJSONArray(shelfKey) ?: continue
                            val list = buildList(arr.length()) {
                                for (i in 0 until arr.length()) {
                                    val item = arr.optString(i).trim()
                                    if (item.isNotEmpty()) add(item)
                                }
                            }
                            if (list.isNotEmpty()) put(shelfKey, list)
                        }
                    }
                } ?: emptyMap(),
                firstLineIndent = obj.optBoolean("firstLineIndent", true),
                dimJapaneseText = obj.optBoolean("dimJapaneseText", false),
                hideJapaneseText = obj.optBoolean("hideJapaneseText", false),
                verticalWriting = obj.optBoolean("verticalWriting", false),
                pageTurnAnimation = obj.optBoolean("pageTurnAnimation", false),
                fontWeightValue = obj.optInt("fontWeightValue", 400).coerceIn(100, 900),
                fontName = obj.optString("fontName").takeIf { it.isNotEmpty() && !obj.isNull("fontName") },
                fontPath = obj.optString("fontPath").takeIf { it.isNotEmpty() && !obj.isNull("fontPath") },
                appFontName = obj.optString("appFontName").takeIf { it.isNotEmpty() && !obj.isNull("appFontName") },
                appFontPath = obj.optString("appFontPath").takeIf { it.isNotEmpty() && !obj.isNull("appFontPath") },
                glassBlurLevel = resolveGlassBlurFromJson(obj),
                glassDistortionLevel = obj.optDouble("glassDistortionLevel", 0.5).let {
                    if (it.isNaN()) 0.5f else it.toFloat().coerceIn(0f, 1f)
                },
                readerOverlayOpacity = obj.optDouble("readerOverlayOpacity", 0.50).let {
                    if (it.isNaN()) 0.50f else it.toFloat().coerceIn(0f, 1f)
                },
                lightWaterfallFilter = LightWaterfallFilter.coerceForBrightness(
                    LightWaterfallFilter.fromName(
                        obj.optString("lightWaterfallFilter").takeIf { it.isNotEmpty() && !obj.isNull("lightWaterfallFilter") },
                    ),
                    isLight = true,
                ),
                lightWaterfallTransitionStyle = LightWaterfallTransitionStyle.fromName(
                    obj.optString("lightWaterfallTransitionStyle")
                        .takeIf { it.isNotEmpty() && !obj.isNull("lightWaterfallTransitionStyle") },
                ),
                darkWaterfallFilter = LightWaterfallFilter.coerceForBrightness(
                    obj.optString("darkWaterfallFilter")
                        .takeIf { it.isNotEmpty() && !obj.isNull("darkWaterfallFilter") }
                        ?.let { LightWaterfallFilter.fromName(it, fallback = LightWaterfallFilter.cinema) }
                        ?: LightWaterfallFilter.cinema,
                    isLight = false,
                ),
                darkWaterfallTransitionStyle = LightWaterfallTransitionStyle.fromName(
                    obj.optString("darkWaterfallTransitionStyle")
                        .takeIf { it.isNotEmpty() && !obj.isNull("darkWaterfallTransitionStyle") },
                ),
                statsEchoCoverFilter = StatsEchoCoverFilter.fromName(
                    obj.optString("statsEchoCoverFilter")
                        .takeIf { it.isNotEmpty() && !obj.isNull("statsEchoCoverFilter") },
                ),
                statsPosterLayoutMode = StatsPosterLayoutMode.fromName(
                    obj.optString("statsPosterLayoutMode")
                        .takeIf { it.isNotEmpty() && !obj.isNull("statsPosterLayoutMode") },
                ),
                ambientGlowSource = ambientGlowSource,
                defaultBookStorageMode = obj.optString("defaultBookStorageMode")
                    .takeIf { it.isNotEmpty() && !obj.isNull("defaultBookStorageMode") }
                    ?.let { BookStorageMode.fromName(it) }
                    ?: BookStorageMode.LINKED_URI,
                themeColorSource = resolvedColorSource,
                recentCustomColors = recentColors,
                keepScreenOn = obj.optBoolean("keepScreenOn", true),
                trackReadingStats = obj.optBoolean("trackReadingStats", true),
                mangaReadingFlow = resolvedMangaFlow,
                mangaReaderBackground = resolvedMangaBackground,
                mangaEnhancePreset = normalizeMangaEnhancePresetKey(
                    obj.optString("mangaEnhancePreset").takeIf { it.isNotEmpty() && !obj.isNull("mangaEnhancePreset") },
                ),
                mangaLoupeEnabled = obj.optBoolean("mangaLoupeEnabled", true),
                mangaRtlEnabled = obj.optBoolean("mangaRtlEnabled", false),
                mangaDoublePageLandscape = obj.optBoolean("mangaDoublePageLandscape", true),
                chineseScriptMode = normalizeChineseScriptModeKey(
                    obj.optString("chineseScriptMode").takeIf { it.isNotEmpty() && !obj.isNull("chineseScriptMode") },
                ),
                convertAppTraditionalToSimplified = obj.optBoolean("convertAppTraditionalToSimplified", false),
                hideR18InWaterfall = obj.optBoolean("hideR18InWaterfall", false),
                shelfWaterfallFollowReadingNowColor = obj.optBoolean("shelfWaterfallFollowReadingNowColor", false),
                blockedTags = buildList {
                    val arr = obj.optJSONArray("blockedTags")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optString(i).trim()
                            if (item.isNotEmpty()) add(item)
                        }
                    }
                },
                blockMatchTitle = obj.optBoolean("blockMatchTitle", true),
                autoCheckUpdatesOnStartup = obj.optBoolean("autoCheckUpdatesOnStartup", true),
                seriesDrawerGridMode = obj.optBoolean("seriesDrawerGridMode", true),
                statsGroupBySeries = obj.optBoolean("statsGroupBySeries", false),
                recentReadingListView = obj.optBoolean("recentReadingListView", false),
                onlineComicExtensionEnabled = obj.optBoolean("onlineComicExtensionEnabled", false),
                onlineNovelExtensionEnabled = obj.optBoolean("onlineNovelExtensionEnabled", false),
            )
        }

        internal fun normalizeMangaEnhancePresetKey(raw: String?): String = when (raw?.trim()?.lowercase()) {
            "off" -> "off"
            "quality", "crisp" -> "quality"
            "performance", "subtle", "standard", null, "" -> "performance"
            else -> "performance"
        }

        internal fun normalizeChineseScriptModeKey(raw: String?): String = when (raw?.trim()?.lowercase()) {
            "simplified", "to_simplified", "tosimplified" -> "simplified"
            "traditional", "to_traditional", "totraditional" -> "traditional"
            "original", "none", null, "" -> "original"
            else -> "original"
        }

        private fun resolveGlassBlurFromJson(obj: JSONObject): Float {
            if (obj.has("glassBlurLevel") && !obj.isNull("glassBlurLevel")) {
                val raw = obj.optDouble("glassBlurLevel", 0.5)
                return if (raw.isNaN()) 0.5f else raw.toFloat().coerceIn(0f, 1f)
            }
            val hasLegacyMode = obj.has("glassClarityMode") && !obj.isNull("glassClarityMode")
            val hasLegacyOpacity = obj.has("glassOpacityLevel") && !obj.isNull("glassOpacityLevel")
            if (!hasLegacyMode && !hasLegacyOpacity) return 0.5f
            val legacyMode = obj.optString("glassClarityMode")
            val modeBase = when (legacyMode) {
                "clear" -> 0.25f
                "tinted" -> 0.78f
                else -> 0.50f
            }
            val legacyOpacity = obj.optDouble("glassOpacityLevel", 0.5).let {
                if (it.isNaN()) 0.5f else it.toFloat().coerceIn(0f, 1f)
            }
            return (modeBase * 0.6f + legacyOpacity * 0.4f).coerceIn(0f, 1f)
        }
    }
}

enum class CloudSyncProvider(val label: String) {
    WEBDAV("WebDAV"),
    S3("S3 对象存储");

    companion object {
        fun fromName(raw: String?): CloudSyncProvider = when (raw?.trim()?.uppercase()) {
            "S3" -> S3
            else -> WEBDAV
        }
    }
}

enum class S3ProviderPreset(
    val label: String,
    val defaultRegion: String,
    val defaultForcePathStyle: Boolean,
    val endpointPlaceholder: String,
    val regionPlaceholder: String,
) {
    CLOUDFLARE_R2(
        label = "Cloudflare R2",
        defaultRegion = "auto",
        defaultForcePathStyle = true,
        endpointPlaceholder = "https://<account_id>.r2.cloudflarestorage.com",
        regionPlaceholder = "auto",
    ),
    ALIYUN_OSS(
        label = "阿里云 OSS",
        defaultRegion = "oss-cn-hangzhou",
        defaultForcePathStyle = false,
        endpointPlaceholder = "https://oss-cn-hangzhou.aliyuncs.com",
        regionPlaceholder = "oss-cn-hangzhou",
    ),
    TENCENT_COS(
        label = "腾讯云 COS",
        defaultRegion = "ap-guangzhou",
        defaultForcePathStyle = false,
        endpointPlaceholder = "https://cos.ap-guangzhou.myqcloud.com",
        regionPlaceholder = "ap-guangzhou",
    ),
    CUSTOM(
        label = "自定义 S3 / MinIO",
        defaultRegion = "us-east-1",
        defaultForcePathStyle = true,
        endpointPlaceholder = "https://s3.example.com",
        regionPlaceholder = "us-east-1",
    );

    companion object {
        fun fromName(raw: String?): S3ProviderPreset = entries.firstOrNull {
            it.name.equals(raw?.trim(), ignoreCase = true)
        } ?: CLOUDFLARE_R2
    }
}

data class CloudSyncSettings(
    val enabled: Boolean = false,
    val provider: CloudSyncProvider = CloudSyncProvider.WEBDAV,
    val endpoint: String = "",
    val username: String = "",
    val password: String = "",
    val s3Preset: S3ProviderPreset = S3ProviderPreset.CLOUDFLARE_R2,
    val s3Endpoint: String = "",
    val s3Bucket: String = "",
    val s3Region: String = "auto",
    val s3AccessKeyId: String = "",
    val s3SecretAccessKey: String = "",
    val s3PathPrefix: String = "SQuartor",
    val s3ForcePathStyle: Boolean = true,
    val lastUploadAtMillis: Long? = null,
    val lastDownloadAtMillis: Long? = null,
    val autoDownloadOnStartup: Boolean = true,
    val syncBookFiles: Boolean = false,
    val syncBookFilesWifiOnly: Boolean = true,
    val syncBookFilesMaxSizeMb: Int = 150,
) {
    val webDavConfigured: Boolean
        get() = endpoint.trim().isNotEmpty() && username.trim().isNotEmpty() && password.isNotEmpty()

    val s3Configured: Boolean
        get() = s3Endpoint.trim().isNotEmpty() &&
            s3Bucket.trim().isNotEmpty() &&
            s3AccessKeyId.trim().isNotEmpty() &&
            s3SecretAccessKey.isNotEmpty()

    val configured: Boolean
        get() = when (provider) {
            CloudSyncProvider.WEBDAV -> webDavConfigured
            CloudSyncProvider.S3 -> s3Configured
        }

    val activeProviderDisplayName: String
        get() = when (provider) {
            CloudSyncProvider.WEBDAV -> "WebDAV"
            CloudSyncProvider.S3 -> s3Preset.label
        }

    val missingConfigHint: String
        get() = when (provider) {
            CloudSyncProvider.WEBDAV -> "请先填写 WebDAV 地址、账号和密码"
            CloudSyncProvider.S3 -> "请先填写 S3 Endpoint、存储桶、Access Key 和 Secret Key"
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("provider", provider.name)
        put("endpoint", endpoint)
        put("username", username)
        put("password", password)
        put("s3Preset", s3Preset.name)
        put("s3Endpoint", s3Endpoint)
        put("s3Bucket", s3Bucket)
        put("s3Region", s3Region)
        put("s3AccessKeyId", s3AccessKeyId)
        put("s3SecretAccessKey", s3SecretAccessKey)
        put("s3PathPrefix", s3PathPrefix)
        put("s3ForcePathStyle", s3ForcePathStyle)
        put("lastUploadAt", lastUploadAtMillis?.let { formatIso8601(it) } ?: JSONObject.NULL)
        put("lastDownloadAt", lastDownloadAtMillis?.let { formatIso8601(it) } ?: JSONObject.NULL)
        put("autoDownloadOnStartup", autoDownloadOnStartup)
        put("syncBookFiles", syncBookFiles)
        put("syncBookFilesWifiOnly", syncBookFilesWifiOnly)
        put("syncBookFilesMaxSizeMb", syncBookFilesMaxSizeMb)
    }

    companion object {
        fun fromJson(obj: JSONObject): CloudSyncSettings {
            val preset = S3ProviderPreset.fromName(obj.optString("s3Preset", ""))
            return CloudSyncSettings(
                enabled = obj.optBoolean("enabled", false),
                provider = CloudSyncProvider.fromName(obj.optString("provider", "")),
                endpoint = obj.optString("endpoint", ""),
                username = obj.optString("username", ""),
                password = obj.optString("password", ""),
                s3Preset = preset,
                s3Endpoint = obj.optString("s3Endpoint", ""),
                s3Bucket = obj.optString("s3Bucket", ""),
                s3Region = obj.optString("s3Region", preset.defaultRegion).ifBlank { preset.defaultRegion },
                s3AccessKeyId = obj.optString("s3AccessKeyId", ""),
                s3SecretAccessKey = obj.optString("s3SecretAccessKey", ""),
                s3PathPrefix = obj.optString("s3PathPrefix", "SQuartor"),
                s3ForcePathStyle = if (obj.has("s3ForcePathStyle")) {
                    obj.optBoolean("s3ForcePathStyle", preset.defaultForcePathStyle)
                } else {
                    preset.defaultForcePathStyle
                },
                lastUploadAtMillis = if (obj.isNull("lastUploadAt")) null else parseIso8601(obj.optString("lastUploadAt")),
                lastDownloadAtMillis = if (obj.isNull("lastDownloadAt")) null else parseIso8601(obj.optString("lastDownloadAt")),
                autoDownloadOnStartup = obj.optBoolean("autoDownloadOnStartup", true),
                syncBookFiles = obj.optBoolean("syncBookFiles", false),
                syncBookFilesWifiOnly = obj.optBoolean("syncBookFilesWifiOnly", true),
                syncBookFilesMaxSizeMb = obj.optInt("syncBookFilesMaxSizeMb", 150).coerceIn(10, 2048),
            )
        }
    }
}
