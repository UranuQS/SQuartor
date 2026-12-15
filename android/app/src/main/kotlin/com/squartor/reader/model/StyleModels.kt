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
        description = "保留书封淡雅自然本色，仅将暗部黑线染为主题色，日系胶片最耐看。",
    ),
    obsidianSkylight(
        label = "黑曜天光",
        description = "纯锐中性黑曜石墨封面浮雕彻底解耦色彩，顶部铺洒丝绸主题天光，极端配色亦克制通透。",
    ),
    cinema(
        label = "原彩影院柔幕",
        description = "保留 100% 饱满动漫原彩不染色，叠加克制主题微光暗幕托起纯透玻璃。",
    );

    companion object {
        val lightEntries: List<LightWaterfallFilter> = listOf(duotone, tritone, tinted, split, cinema)
        val darkEntries: List<LightWaterfallFilter> = listOf(cinema, obsidianSkylight, split, tinted)

        fun entriesFor(isLight: Boolean): List<LightWaterfallFilter> =
            if (isLight) lightEntries else darkEntries

        fun coerceForBrightness(filter: LightWaterfallFilter, isLight: Boolean): LightWaterfallFilter =
            if (isLight) {
                if (filter == obsidianSkylight) duotone else filter
            } else {
                if (filter == duotone || filter == tritone) cinema else filter
            }

        fun fromName(
            name: String?,
            fallback: LightWaterfallFilter = duotone,
        ): LightWaterfallFilter =
            when (name) {
                "mistDecoupled", "galleryBeam" -> obsidianSkylight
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
    fun diffCountAgainst(global: ReadingStyle): Int {
        var count = 0
        if (abs(fontSize - global.fontSize) > 0.01f) count++
        if (fontWeightValue != global.fontWeightValue) count++
        if (abs(lineHeight - global.lineHeight) > 0.005f) count++
        if (abs(paragraphSpacing - global.paragraphSpacing) > 0.01f) count++
        if (abs(letterSpacing - global.letterSpacing) > 0.005f) count++
        if (abs(pageMargin - global.pageMargin) > 0.01f) count++
        if (abs(verticalMargin - global.verticalMargin) > 0.01f) count++
        if (firstLineIndent != global.firstLineIndent) count++
        if (dimJapaneseText != global.dimJapaneseText || hideJapaneseText != global.hideJapaneseText) count++
        if (verticalWriting != global.verticalWriting) count++
        val normFontName = fontName.trim()
        val globalFontName = global.fontName?.trim().orEmpty()
        val normFontPath = fontPath?.takeIf { it.isNotBlank() }
        val globalFontPath = global.fontPath?.takeIf { it.isNotBlank() }
        if (normFontName != globalFontName || normFontPath != globalFontPath) count++
        if (readingFlow != global.readingFlow) count++
        if (readerBackground != global.readerBackground) count++
        if (autoNightPaper != global.autoNightPaper) count++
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
        fun fromGlobal(global: ReadingStyle): BookReadingOverride = global.toBookReadingOverride()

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
    val accentText: Color get() = if (isLight) primary else primarySoft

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
    hsl[1] = (hsl[1] * 0.78f).coerceIn(0.18f, 0.44f)
    hsl[2] = hsl[2].coerceIn(0.46f, 0.68f)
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

enum class SurfaceMaterialMode(
    val displayName: String,
    val badgeLabel: String,
    val subtitle: String,
) {
    liquidGlass(
        displayName = "液态玻璃",
        badgeLabel = "旗舰推荐",
        subtitle = "完整 iOS 实时折射、边缘光学曲率与动态液滴 Dock",
    ),
    frostedGlass(
        displayName = "磨砂毛玻璃",
        badgeLabel = "均衡流畅",
        subtitle = "保留通透毛玻璃磨砂与全部弹簧动效，关闭高开销实时折射与水滴重录，GPU 负载减半",
    ),
    cleanMinimal(
        displayName = "纯净质感",
        badgeLabel = "极速省电",
        subtitle = "零实时模糊与底图录制，高定瓷白 / 丝绒深灰微质感平面 + 精致阴影与完整形变动效",
    );

    val usesRealtimeBackdrop: Boolean
        get() = this != cleanMinimal

    val usesOpticalRefraction: Boolean
        get() = this == liquidGlass

    val usesDynamicDropletShaders: Boolean
        get() = this == liquidGlass

    fun isSupportedOnApi(sdkInt: Int): Boolean = when (this) {
        liquidGlass -> sdkInt >= 33
        frostedGlass -> sdkInt >= 31
        cleanMinimal -> true
    }

    fun resolvedForRuntime(sdkInt: Int, systemPowerSave: Boolean): SurfaceMaterialMode {
        if (systemPowerSave) return cleanMinimal
        return when (this) {
            liquidGlass -> when {
                sdkInt >= 33 -> liquidGlass
                sdkInt >= 31 -> frostedGlass
                else -> cleanMinimal
            }
            frostedGlass -> if (sdkInt >= 31) frostedGlass else cleanMinimal
            cleanMinimal -> cleanMinimal
        }
    }

    companion object {
        fun fromName(value: String?): SurfaceMaterialMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: liquidGlass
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
    val surfaceMaterialMode: SurfaceMaterialMode = SurfaceMaterialMode.liquidGlass,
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
    val mangaEnhancePreset: String = "standard",
    val mangaLoupeEnabled: Boolean = true,
    val mangaRtlEnabled: Boolean = false,
    val mangaDoublePageLandscape: Boolean = true,
    val chineseScriptMode: String = "original",
    val convertAppTraditionalToSimplified: Boolean = false,
    val hideR18InWaterfall: Boolean = false,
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
        put("surfaceMaterialMode", surfaceMaterialMode.name)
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
        put("mangaEnhancePreset", normalizeMangaEnhancePresetKey(mangaEnhancePreset))
        put("mangaLoupeEnabled", mangaLoupeEnabled)
        put("mangaRtlEnabled", mangaRtlEnabled)
        put("mangaDoublePageLandscape", mangaDoublePageLandscape)
        put("chineseScriptMode", normalizeChineseScriptModeKey(chineseScriptMode))
        put("convertAppTraditionalToSimplified", convertAppTraditionalToSimplified)
        put("autoCheckUpdatesOnStartup", autoCheckUpdatesOnStartup)
        put("hideR18InWaterfall", hideR18InWaterfall)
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
            return ReadingStyle(
                brightnessMode = AppBrightnessMode.fromName(obj.optString("brightnessMode")),
                dayStartHour = obj.optInt("dayStartHour", 7).coerceIn(0, 23),
                nightStartHour = obj.optInt("nightStartHour", 22).coerceIn(0, 23),
                autoNightPaper = obj.optBoolean("autoNightPaper", true),
                appTheme = appTheme,
                customThemeColorValue = resolvedCustomColor,
                readerBackground = ReaderBackgroundId.fromName(obj.optString("readerBackground")),
                fontSize = obj.optDouble("fontSize", 20.0).toFloat().coerceIn(14f, 32f),
                lineHeight = obj.optDouble("lineHeight", 1.85).toFloat().coerceIn(1.2f, 2.6f),
                paragraphSpacing = obj.optDouble("paragraphSpacing", 14.0).toFloat().coerceIn(0f, 30f),
                letterSpacing = obj.optDouble("letterSpacing", 0.4).toFloat().coerceIn(0f, 2f),
                pageMargin = obj.optDouble("pageMargin", 28.0).toFloat().coerceIn(0f, 52f),
                verticalMargin = obj.optDouble("verticalMargin", 48.0).toFloat().coerceIn(4f, 96f),
                readingFlow = ReadingFlowMode.fromName(
                    name = obj.optString("readingFlow"),
                    legacyPageTurnAnimation = obj.optBoolean("pageTurnAnimation", false),
                ),
                tapPageTurnEnabled = obj.optBoolean("tapPageTurnEnabled", true),
                reverseTapPageTurn = obj.optBoolean("reverseTapPageTurn", false),
                volumeKeyPageTurn = obj.optBoolean("volumeKeyPageTurn", false),
                reverseVolumeKeyPageTurn = obj.optBoolean("reverseVolumeKeyPageTurn", false),
                shelfViewMode = obj.optString("shelfViewMode").ifBlank { "Grid3" },
                shelfBrowseMode = obj.optString("shelfBrowseMode").ifBlank { "ContinuousScroll" },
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
                surfaceMaterialMode = SurfaceMaterialMode.fromName(
                    obj.optString("surfaceMaterialMode").takeIf { it.isNotEmpty() && !obj.isNull("surfaceMaterialMode") },
                ),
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
            "subtle" -> "subtle"
            "crisp" -> "crisp"
            "standard", null, "" -> "standard"
            else -> "standard"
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

data class CloudSyncSettings(
    val enabled: Boolean = false,
    val endpoint: String = "",
    val username: String = "",
    val password: String = "",
    val lastUploadAtMillis: Long? = null,
    val lastDownloadAtMillis: Long? = null,
    val autoDownloadOnStartup: Boolean = true,
) {
    val configured: Boolean
        get() = endpoint.trim().isNotEmpty() && username.trim().isNotEmpty() && password.isNotEmpty()

    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("endpoint", endpoint)
        put("username", username)
        put("password", password)
        put("lastUploadAt", lastUploadAtMillis?.let { formatIso8601(it) } ?: JSONObject.NULL)
        put("lastDownloadAt", lastDownloadAtMillis?.let { formatIso8601(it) } ?: JSONObject.NULL)
        put("autoDownloadOnStartup", autoDownloadOnStartup)
    }

    companion object {
        fun fromJson(obj: JSONObject): CloudSyncSettings = CloudSyncSettings(
            enabled = obj.optBoolean("enabled", false),
            endpoint = obj.optString("endpoint", ""),
            username = obj.optString("username", ""),
            password = obj.optString("password", ""),
            lastUploadAtMillis = if (obj.isNull("lastUploadAt")) null else parseIso8601(obj.optString("lastUploadAt")),
            lastDownloadAtMillis = if (obj.isNull("lastDownloadAt")) null else parseIso8601(obj.optString("lastDownloadAt")),
            autoDownloadOnStartup = obj.optBoolean("autoDownloadOnStartup", true),
        )
    }
}
