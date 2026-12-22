package com.squartor.reader.ui.screens

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalWindowInfo
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.model.LightWaterfallTransitionStyle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.computeWaterfallColorWashPalette
import com.squartor.reader.ui.glass.rememberWaterfallTransitionShader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val PURE_R18_SOURCE_KEYS = setOf(
    "nhentai", "ehentai", "exhentai", "hitomi", "wnacg", "hentai", "hanime", "18comic_r18",
    "picacg", "pica", "哔咔", "嗶咔",
)

private val JM_SAFE_CATEGORY_TAGS = setOf(
    "青年漫", "少年漫", "少女漫", "全年龄", "全年齡", "一般向", "表番",
)

private val R18_TITLE_KEYWORDS = listOf(
    "[r18]", "(r18)", "[18+]", "(18+)", "无修正", "無修正", "雷普", "成年",
    "做爱", "做愛", "性爱", "性愛", "肉便器", "痴汉", "痴漢", "强暴", "強暴",
    "强奸", "強姦", "轮奸", "輪姦", "凌辱", "调教", "調教", "催眠", "中出",
    "口交", "肛交", "群交", "出轨", "出軌", "援交", "发情", "發情", "高潮",
    "喷水", "噴水", "母狗", "肉棒", "淫", "变态老头", "變態老頭",
)

private val R18_TAG_KEYWORDS = listOf(
    "r18", "r-18", "18+", "nsfw", "hentai", "doujinshi", "成人", "成年", "里番", "裡番",
    "无修正", "無修正", "步兵", "ntr", "出轨", "出軌", "催眠", "调教", "調教",
    "触手", "觸手", "巨乳", "贫乳", "貧乳", "肛交", "口交", "群交", "轮奸", "輪姦",
    "强奸", "強姦", "雷普", "本子", "同人誌", "同人志", "全彩同人", "单本", "單本", "短篇同人",
    "中出", "中出し", "エロ", "性转换", "性轉換", "anal", "ahegao",
    "blowjob", "nakadashi", "rape", "bondage", "yuri_r18", "yaoi_r18", "sex", "porn",
    "强暴", "強暴", "凌辱", "痴汉", "痴漢", "禁漫汉化", "禁漫漢化",
    "做爱", "做愛", "性爱", "性愛", "肉便器", "足交", "乳交", "潮吹", "露出", "援交",
    "人妻", "熟女", "痴女", "母狗", "发情", "發情", "高潮", "喷水", "噴水", "肉棒",
)

private val R18_SHELF_KEYWORDS = listOf(
    "r18", "r-18", "18+", "nsfw", "hentai", "本子", "里番", "裡番", "成人", "色", "涩", "同人",
)

/**
 * Smart R18 classifier for background waterfall filtering:
 * - Pure R18 sources (e.g. nhentai, ehentai, hitomi, wnacg) are always filtered.
 * - Mixed sources (e.g. JM / CopyManga / Komiic) inspect tags & title keywords so non-R18
 *   seinen/story manga (such as 青年漫 / 剧情向) remain visible while explicit R18 entries are hidden.
 */
internal fun isLikelyR18Book(book: BookEntry): Boolean {
    val meta = book.remoteComicMeta
    if (meta != null) {
        val srcKey = meta.sourceKey.trim().lowercase()
        val srcName = meta.sourceName.trim().lowercase()
        if (PURE_R18_SOURCE_KEYS.any { srcKey.contains(it) || srcName.contains(it) }) {
            return true
        }
    }
    val allTags = buildList {
        addAll(book.tags)
        meta?.tags?.let { addAll(it) }
    }
    if (allTags.any { raw ->
            val low = raw.trim().lowercase()
            low.isNotEmpty() && R18_TAG_KEYWORDS.any { kw -> low == kw || low.contains(kw) }
        }
    ) {
        return true
    }
    val shelfNames = buildList {
        book.shelfName?.let { add(it) }
        addAll(book.extraShelfNames)
    }
    if (shelfNames.any { s ->
            val low = s.trim().lowercase()
            low.isNotEmpty() && R18_SHELF_KEYWORDS.any { kw -> low.contains(kw) }
        }
    ) {
        return true
    }
    val titleLow = book.title.lowercase()
    if (R18_TITLE_KEYWORDS.any { kw -> titleLow.contains(kw) }) {
        return true
    }
    if (meta != null) {
        val srcKey = meta.sourceKey.trim().lowercase()
        val srcName = meta.sourceName.trim().lowercase()
        val isJm = srcKey == "jm" || srcKey.contains("jmcomic") || srcName.contains("禁漫")
        if (isJm) {
            val hasSafeCategory = allTags.any { raw ->
                val clean = raw.trim()
                JM_SAFE_CATEGORY_TAGS.any { safe -> clean.contains(safe) }
            }
            if (!hasSafeCategory) return true
        }
    }
    return false
}

internal fun selectWaterfallBookIds(
    books: List<BookEntry>,
    maxCount: Int = 48,
    hideR18: Boolean = false,
): List<String> {
    if (books.isEmpty() || maxCount <= 0) return emptyList()
    val covered = books.filter { !it.coverPath.isNullOrBlank() && (!hideR18 || !isLikelyR18Book(it)) }
    if (covered.isEmpty()) return emptyList()

    val seriesGroups = linkedMapOf<String, MutableList<BookEntry>>()
    for (book in covered) {
        val rawOverride = book.seriesOverride?.trim()?.takeIf { it.isNotEmpty() && it != "__ungrouped__" }
        val baseTitle = if (rawOverride != null) {
            normalizeSeriesBaseTitle(rawOverride)
        } else {
            normalizeSeriesBaseTitle(book.title)
        }
        val normKey = normalizeSeriesKey(baseTitle)
        val key = if (normKey.isNotEmpty()) normKey else "book::${book.id}"
        seriesGroups.getOrPut(key) { mutableListOf() }.add(book)
    }

    val preparedGroups = seriesGroups.values.map { group ->
        val sortedVols = group.sortedWith(
            Comparator { a, b ->
                val aActive = a.lastReadAtMillis != null || a.progress > 0.0
                val bActive = b.lastReadAtMillis != null || b.progress > 0.0
                if (aActive != bActive) return@Comparator if (aActive) -1 else 1
                val aT = a.lastReadAtMillis ?: a.importedAtMillis
                val bT = b.lastReadAtMillis ?: b.importedAtMillis
                if (aActive && aT != bT) return@Comparator bT.compareTo(aT)
                val av = extractVolumeOrderKey(a.title)
                val bv = extractVolumeOrderKey(b.title)
                if (av != null && bv != null && av != bv) return@Comparator av.compareTo(bv)
                if (av != null || bv != null) return@Comparator if (av != null) -1 else 1
                bT.compareTo(aT)
            },
        )
        val isReadingGroup = sortedVols.any { it.lastReadAtMillis != null || it.progress > 0.0 }
        val latestTimestamp = sortedVols.maxOf { it.lastReadAtMillis ?: it.importedAtMillis }
        Triple(isReadingGroup, latestTimestamp, sortedVols)
    }

    val readingGroups = preparedGroups.filter { it.first }.sortedByDescending { it.second }.map { it.third }
    val unreadGroups = preparedGroups.filter { !it.first }.sortedByDescending { it.second }.map { it.third }

    val interleavedGroups = ArrayList<List<BookEntry>>(preparedGroups.size)
    val maxGroupList = maxOf(readingGroups.size, unreadGroups.size)
    for (i in 0 until maxGroupList) {
        if (i < readingGroups.size) interleavedGroups.add(readingGroups[i])
        if (i < unreadGroups.size) interleavedGroups.add(unreadGroups[i])
    }

    val selected = ArrayList<String>(minOf(maxCount, covered.size))
    val seenIds = HashSet<String>(minOf(maxCount, covered.size) * 2)
    val seenCoverPaths = HashSet<String>(minOf(maxCount, covered.size) * 2)
    var pass = 0
    while (selected.size < maxCount) {
        var addedInPass = false
        for (group in interleavedGroups) {
            if (pass < group.size) {
                val entry = group[pass]
                val coverKey = entry.coverPath?.trim().orEmpty()
                if (seenIds.add(entry.id) && (coverKey.isEmpty() || seenCoverPaths.add(coverKey))) {
                    selected.add(entry.id)
                    addedInPass = true
                    if (selected.size >= maxCount) break
                }
            }
        }
        if (!addedInPass) break
        pass++
    }
    return selected
}


internal class WaterfallAmbientBrushCache(
    val isLight: Boolean,
    val bg: Color,
    initialHeroGlow: Color,
    initialSecondaryGlow: Color,
) {
    private var lastSize: Size = Size.Unspecified
    private var lastHeroGlow: Color = initialHeroGlow
    private var lastSecondaryGlow: Color = initialSecondaryGlow
    var vignetteBrush: Brush? = null
        private set
    var centerGlowBrush: Brush? = null
        private set
    var centerGlowRadius: Float = 0f
        private set

    fun ensureForSize(
        size: Size,
        heroGlow: Color = lastHeroGlow,
        secondaryGlow: Color = lastSecondaryGlow,
    ) {
        val sizeChanged = size != lastSize || centerGlowBrush == null
        val colorsChanged = heroGlow != lastHeroGlow || secondaryGlow != lastSecondaryGlow
        if (!sizeChanged && !colorsChanged) return
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)

        if (sizeChanged) {
            lastSize = size
            vignetteBrush = if (isLight) {
                // Plan 2 (Light Mode): continuous full-bleed watercolor veil in ReadingNowTopWaterfallAmbient Layer 2
                null
            } else {
                Brush.verticalGradient(
                    0.00f to bg.copy(alpha = 0.44f),
                    0.20f to bg.copy(alpha = 0.18f),
                    0.42f to bg.copy(alpha = 0.14f),
                    0.68f to bg.copy(alpha = 0.44f),
                    0.86f to bg.copy(alpha = 0.82f),
                    1.00f to bg,
                    startY = 0f,
                    endY = h * 0.56f,
                )
            }
            centerGlowRadius = w * 0.86f
        }

        lastHeroGlow = heroGlow
        lastSecondaryGlow = secondaryGlow
        centerGlowBrush = Brush.radialGradient(
            colors = listOf(
                heroGlow.copy(alpha = if (isLight) 0.068f else 0.056f),
                secondaryGlow.copy(alpha = if (isLight) 0.032f else 0.024f),
                Color.Transparent,
            ),
            center = Offset.Zero,
            radius = centerGlowRadius,
        )
    }
}

internal const val WATERFALL_OBSIDIAN_SKYLIGHT_AGSL = """
uniform shader img;
uniform float2 iRes;
uniform float3 uSkyLight;
uniform float3 uSkyVeil;
uniform float3 uFloor;

half4 main(float2 fragCoord) {
    float w = max(iRes.x, 1.0);
    float h = max(iRes.y, 1.0);
    float u = fragCoord.x / w;
    float v = fragCoord.y / h;

    // 1. Crisp, unblurred neutral obsidian-charcoal cover relief (completely decoupled from extreme hues)
    half4 s = img.eval(fragCoord);
    float3 rgb = float3(s.rgb);
    float maxC = max(rgb.r, max(rgb.g, rgb.b));
    float coverPresence = smoothstep(0.014, 0.068, maxC);
    float t = 0.0;
    float3 neutralRelief = float3(0.0);
    if (maxC > 0.014) {
        float lum = dot(rgb, float3(0.299, 0.587, 0.114));
        t = pow(smoothstep(0.02, 0.96, lum), 1.08);
        // Matte obsidian dark floor (#060708) -> restrained silver-graphite relief (#303238), 0 horror glare
        float3 reliefDark = float3(0.026, 0.027, 0.032);
        float3 reliefLight = float3(0.195, 0.200, 0.218);
        neutralRelief = mix(reliefDark, reliefLight, t) * coverPresence;
    }

    // 2. Silky diffused theme skylight grazing gently down from top edge (center-arched + subtle silk fold)
    float3 lit = neutralRelief;
    if (v < 0.47) {
        float vSky = exp(-v * v * 14.5) * smoothstep(0.47, 0.0, v);
        float hArch = 0.72 + 0.28 * exp(-pow((u - 0.50) * 1.65, 2.0));
        float silkFold = 0.92 + 0.08 * sin((u * 2.8 - v * 2.1) * 3.14159);
        float sky = clamp(vSky * hArch * silkFold, 0.0, 1.0);

        // Covers catch luminous theme silk cleanly on raised ridges; tile gaps keep crisp architectural depth
        float3 coverSkylight = (maxC > 0.014)
            ? (uSkyLight * (0.075 + 0.34 * pow(t, 1.15)) * coverPresence * sky)
            : float3(0.0);
        float3 gapAirVeil = uSkyVeil * (0.145 * sky * sky);
        lit = neutralRelief + coverSkylight + gapAirVeil * (1.0 - neutralRelief * 1.4);
    }

    // 3. Soft safety edge only near the 0.675h Layer 1 clip boundary; Layer 2's active
    // transition veil (`auroraWave` / `prismCloud`) owns the animated 0.37h..0.66h dissolve to #000000.
    float edgeGuard = 1.0 - smoothstep(0.585, 0.672, v);
    float vMask = edgeGuard * edgeGuard * (3.0 - 2.0 * edgeGuard);
    float3 outCol = mix(uFloor, lit, clamp(vMask, 0.0, 1.0));

    // 1-LSB dither strictly on non-black pixels so pure OLED #000000 never lifts
    float nonBlack = step(0.002, max(outCol.r, max(outCol.g, outCol.b)));
    float dither = (fract(52.9829189 * fract(dot(fragCoord, float2(0.06711056, 0.00583715)))) - 0.5) / 255.0;
    outCol = clamp(outCol + float3(dither * nonBlack), 0.0, 1.0);

    return half4(half3(outCol), 1.0);
}
"""

internal const val WATERFALL_LIGHT_HALFTONE_AGSL = """
uniform shader img;
uniform float2 uSrcSize;
uniform float uDensity;
uniform float3 cShadow;
uniform float3 cMid;
uniform float3 cHigh;

float sampleLum(float2 pt, float2 maxC) {
    half4 p = img.eval(clamp(pt, float2(0.5), maxC));
    float3 prgb = float3(p.rgb);
    return clamp(dot(prgb, float3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float2 maxC = max(uSrcSize - 0.5, float2(0.5));
    float2 fc = clamp(fragCoord, float2(0.5), maxC);

    // 1. Pixel-exact luminance + 4-tap local DoG G-pen ink contour (unified 1:1 with Stats Poster Wall)
    float origLum = sampleLum(fc, maxC);
    float rDog = max(1.45 * uDensity, 1.8);
    float localAvg = 0.25 * (
        sampleLum(fc + float2(rDog, 0.0), maxC) +
        sampleLum(fc + float2(-rDog, 0.0), maxC) +
        sampleLum(fc + float2(0.0, rDog), maxC) +
        sampleLum(fc + float2(0.0, -rDog), maxC)
    );
    float baseLuma = clamp((origLum - 0.46) * 1.20 + 0.48, 0.0, 1.0);
    float dog = clamp((localAvg - origLum - 0.016) * 4.5, 0.0, 1.0);

    // 2. Fine Japanese tankobon 45° AM manga screentone (~2.7dp pitch):
    //    Variable dot diameter ("有大有小") while keeping faces, eyes & lineart razor-sharp!
    float cellPx = max(2.7 * uDensity, 3.2);
    float2 rot = float2(fc.x + fc.y, -fc.x + fc.y) * (0.70710678 / cellPx);
    float2 cellUv = fract(rot) - 0.5;
    float dist = length(cellUv);
    float dotR = sqrt(clamp(1.0 - baseLuma, 0.0, 1.0)) * 0.52;
    float aa = 0.76 / cellPx;
    float dotCover = 1.0 - smoothstep(dotR - aa, dotR + aa, dist);

    float grain = (fract(52.9829189 * fract(dot(floor(fc * 0.65), float2(0.06711056, 0.00583715)))) - 0.5) * 0.018;
    float finalLuma = clamp(baseLuma * 0.56 + (1.0 - dotCover) * 0.44 - dog * 0.18 + grain, 0.0, 1.0);

    // 3. Theme Duotone/Tritone Color-Wash print mapping with restrained highlight ceiling (zero whiteout blob!)
    float3 cPaperHigh = mix(cMid, cHigh, 0.74);
    float3 outCol;
    if (finalLuma < 0.52) {
        outCol = mix(cShadow, cMid, clamp(finalLuma / 0.52, 0.0, 1.0));
    } else {
        outCol = mix(cMid, cPaperHigh, clamp((finalLuma - 0.52) / 0.48, 0.0, 1.0));
    }

    float dither = (fract(52.9829189 * fract(dot(fc, float2(0.06711056, 0.00583715)))) - 0.5) / 255.0;
    return half4(half3(clamp(outCol + float3(dither), 0.0, 1.0)), 1.0);
}
"""

internal const val WATERFALL_DARK_HALFTONE_SKYLIGHT_AGSL = """
uniform shader img;
uniform float2 iRes;
uniform float2 uSrcSize;
uniform float uDensity;
uniform float3 uSkyLight;
uniform float3 uSkyVeil;
uniform float3 uFloor;

float sampleLum(float2 pt, float2 maxC) {
    half4 p = img.eval(clamp(pt, float2(0.5), maxC));
    float3 prgb = float3(p.rgb);
    return dot(prgb, float3(0.299, 0.587, 0.114));
}

half4 main(float2 fragCoord) {
    float w = max(iRes.x, 1.0);
    float h = max(iRes.y, 1.0);
    float2 maxC = max(uSrcSize - 0.5, float2(0.5));
    float2 fc = clamp(fragCoord, float2(0.5), maxC);
    float u = fc.x / w;
    float v = fc.y / h;

    // 1. Unified Stats tankobon 45° AM manga screentone + G-pen DoG ink contour on raw covers
    half4 s = img.eval(fc);
    float3 rgb = float3(s.rgb);
    float maxCVal = max(rgb.r, max(rgb.g, rgb.b));
    float coverPresence = smoothstep(0.014, 0.068, maxCVal);

    // 100% pixel-identical early-out: when maxCVal <= 0.014 (cover gutters & lower fade zone),
    // coverPresence == 0.0 so neutralRelief & coverSkylight are identically 0.0; skip all 4 DoG
    // texture fetches, screentone math, and pow()!
    float t = 0.0;
    float3 neutralRelief = float3(0.0);
    if (maxCVal > 0.014) {
        float origLum = dot(rgb, float3(0.299, 0.587, 0.114));
        float rDog = max(1.45 * uDensity, 1.8);
        float localAvg = 0.25 * (
            sampleLum(fc + float2(rDog, 0.0), maxC) +
            sampleLum(fc + float2(-rDog, 0.0), maxC) +
            sampleLum(fc + float2(0.0, rDog), maxC) +
            sampleLum(fc + float2(0.0, -rDog), maxC)
        );
        float baseLuma = clamp((origLum - 0.46) * 1.18 + 0.49, 0.0, 1.0);
        float dog = clamp((localAvg - origLum - 0.016) * 4.5, 0.0, 1.0);

        float cellPx = max(2.7 * uDensity, 3.2);
        float2 rot = float2(fc.x + fc.y, -fc.x + fc.y) * (0.70710678 / cellPx);
        float2 cellUv = fract(rot) - 0.5;
        float dist = length(cellUv);
        float dotR = sqrt(clamp(1.0 - baseLuma, 0.0, 1.0)) * 0.52;
        float aa = 0.76 / cellPx;
        float dotCover = 1.0 - smoothstep(dotR - aa, dotR + aa, dist);

        float grain = (fract(52.9829189 * fract(dot(floor(fc * 0.65), float2(0.06711056, 0.00583715)))) - 0.5) * 0.016;
        float finalLuma = clamp(baseLuma * 0.56 + (1.0 - dotCover) * 0.44 - dog * 0.18 + grain, 0.0, 1.0);

        t = pow(smoothstep(0.02, 0.96, finalLuma), 1.08);
        float3 reliefDark = float3(0.024, 0.025, 0.030);
        float3 reliefLight = float3(0.220, 0.226, 0.248);
        neutralRelief = mix(reliefDark, reliefLight, t) * coverPresence;
    }

    // 2. Exact `obsidianSkylight` silky diffused theme skylight grazing gently down from top edge
    // (smoothstep(0.47, 0.0, v) == 0.0 for v >= 0.47; guard skips 2x exp/sin/pow on lower 30%)
    float3 lit = neutralRelief;
    if (v < 0.47) {
        float vSky = exp(-v * v * 14.5) * smoothstep(0.47, 0.0, v);
        float hArch = 0.72 + 0.28 * exp(-pow((u - 0.50) * 1.65, 2.0));
        float silkFold = 0.92 + 0.08 * sin((u * 2.8 - v * 2.1) * 3.14159);
        float sky = clamp(vSky * hArch * silkFold, 0.0, 1.0);

        float3 coverSkylight = (maxCVal > 0.014)
            ? (uSkyLight * (0.075 + 0.36 * pow(t, 1.15)) * coverPresence * sky)
            : float3(0.0);
        float3 gapAirVeil = uSkyVeil * (0.145 * sky * sky);
        lit = neutralRelief + coverSkylight + gapAirVeil * (1.0 - neutralRelief * 1.4);
    }

    // 3. Soft safety edge near Layer 1 clip boundary (Layer 2 auroraWave/prismCloud owns the main dissolve)
    float edgeGuard = 1.0 - smoothstep(0.585, 0.672, v);
    float vMask = edgeGuard * edgeGuard * (3.0 - 2.0 * edgeGuard);
    float3 outCol = mix(uFloor, lit, clamp(vMask, 0.0, 1.0));

    float nonBlack = step(0.002, max(outCol.r, max(outCol.g, outCol.b)));
    float dither = (fract(52.9829189 * fract(dot(fc, float2(0.06711056, 0.00583715)))) - 0.5) / 255.0;
    outCol = clamp(outCol + float3(dither * nonBlack), 0.0, 1.0);
    return half4(half3(outCol), 1.0);
}
"""

internal const val WATERFALL_STAGE_AGSL_OBSIDIAN = 1
internal const val WATERFALL_STAGE_AGSL_DARK_HALFTONE = 2
internal const val WATERFALL_STAGE_AGSL_LIGHT_HALFTONE = 3

internal class WaterfallStageAgslEffectCache {
    var modeKey: Int = 0
    var shader: RuntimeShader? = null
    var effect: RenderEffect? = null
    var w: Int = -1
    var layerH: Int = -1
    var logicalH: Int = -1
    var seedArgb: Int = 0
    var floorArgb: Int = 0
    var densityKey: Int = -1
}

internal fun WaterfallStageAgslEffectCache.resolveWaterfallStageAgslEffect(
    modeKey: Int,
    w: Int,
    layerH: Int,
    logicalH: Int,
    density: Float,
    seedColor: Color,
    floorColor: Color,
): RenderEffect? {
    if (modeKey == 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    val curW = w.coerceAtLeast(1)
    val curLayerH = layerH.coerceAtLeast(1)
    val curLogicalH = logicalH.coerceAtLeast(curLayerH)
    val curSeed = seedColor.toArgb()
    val curFloor = floorColor.toArgb()
    val curDensityKey = (density * 100f).roundToInt()
    val hit = effect != null &&
        this.modeKey == modeKey &&
        this.w == curW &&
        this.layerH == curLayerH &&
        this.logicalH == curLogicalH &&
        this.seedArgb == curSeed &&
        this.floorArgb == curFloor &&
        this.densityKey == curDensityKey
    if (hit) return effect

    val rt = if (shader != null && this.modeKey == modeKey) {
        shader!!
    } else {
        val src = when (modeKey) {
            WATERFALL_STAGE_AGSL_DARK_HALFTONE -> WATERFALL_DARK_HALFTONE_SKYLIGHT_AGSL
            WATERFALL_STAGE_AGSL_LIGHT_HALFTONE -> WATERFALL_LIGHT_HALFTONE_AGSL
            else -> WATERFALL_OBSIDIAN_SKYLIGHT_AGSL
        }
        RuntimeShader(src).also { shader = it }
    }

    if (modeKey == WATERFALL_STAGE_AGSL_LIGHT_HALFTONE) {
        val wash = computeWaterfallColorWashPalette(seedColor, isLight = true)
        rt.setFloatUniform("uSrcSize", curW.toFloat(), curLayerH.toFloat())
        rt.setFloatUniform("uDensity", density.coerceAtLeast(1f))
        rt.setFloatUniform("cShadow", wash.tritoneShadow.red, wash.tritoneShadow.green, wash.tritoneShadow.blue)
        rt.setFloatUniform("cMid", wash.duotoneMid.red, wash.duotoneMid.green, wash.duotoneMid.blue)
        rt.setFloatUniform("cHigh", wash.duotoneHighlight.red, wash.duotoneHighlight.green, wash.duotoneHighlight.blue)
    } else {
        val (l0, c0, h0) = com.squartor.reader.ui.glass.OklabSpace.colorToOklch(seedColor)
        val isAchromatic = c0 < 0.025
        val refinedHue = when {
            isAchromatic -> 250.0
            h0 in 82.0..118.0 && l0 >= 0.70 -> 72.0
            h0 in 118.0..132.0 && l0 >= 0.80 -> (h0 + 12.0).coerceAtLeast(134.0)
            l0 >= 0.76 && h0 in 315.0..352.0 -> 352.0
            else -> h0
        }
        val cScale = if (isAchromatic) 0.0 else 1.0
        val cSkyLight = com.squartor.reader.ui.glass.OklabSpace.oklchToColor(
            0.80,
            (c0 * 0.72).coerceIn(0.042, 0.098) * cScale,
            refinedHue,
        )
        val cSkyVeil = com.squartor.reader.ui.glass.OklabSpace.oklchToColor(
            0.68,
            (c0 * 0.66).coerceIn(0.036, 0.086) * cScale,
            refinedHue,
        )
        rt.setFloatUniform("iRes", curW.toFloat(), curLogicalH.toFloat())
        if (modeKey == WATERFALL_STAGE_AGSL_DARK_HALFTONE) {
            rt.setFloatUniform("uSrcSize", curW.toFloat(), curLayerH.toFloat())
            rt.setFloatUniform("uDensity", density.coerceAtLeast(1f))
        }
        rt.setFloatUniform("uSkyLight", cSkyLight.red, cSkyLight.green, cSkyLight.blue)
        rt.setFloatUniform("uSkyVeil", cSkyVeil.red, cSkyVeil.green, cSkyVeil.blue)
        rt.setFloatUniform("uFloor", floorColor.red, floorColor.green, floorColor.blue)
    }

    val built = AndroidRenderEffect
        .createRuntimeShaderEffect(rt, "img")
        .asComposeRenderEffect()
    this.modeKey = modeKey
    this.effect = built
    this.w = curW
    this.layerH = curLayerH
    this.logicalH = curLogicalH
    this.seedArgb = curSeed
    this.floorArgb = curFloor
    this.densityKey = curDensityKey
    return built
}

@Composable
internal fun ReadingNowTopWaterfallAmbient(
    bookIds: List<String>,
    palette: AppPalette,
    versionTick: Int,
    heroGlow: Color,
    secondaryGlow: Color,
    flowTimeProvider: () -> Float,
    surfaceBgColor: Color = palette.background,
    logicalHeightPx: Float? = null,
    pauseFlowProvider: () -> Boolean = { false },
    glowColorsState: State<Pair<Color, Color>>? = null,
) {
    val isLight = palette.isLight
    val readingStyle = LocalReadingStyle.current
    val filterMode = readingStyle.activeWaterfallFilter(isLight)
    val transitionStyle = readingStyle.activeWaterfallTransitionStyle(isLight)
    val wash = remember(palette.primary, isLight) { computeWaterfallColorWashPalette(palette.primary, isLight) }
    val isGradientMapMode = isLight && (
        filterMode == LightWaterfallFilter.duotone ||
            filterMode == LightWaterfallFilter.tritone
        )
    val oppositeFilterMode = readingStyle.activeWaterfallFilter(!isLight)
    val oppositeIsGradientMapMode = !isLight && (
        oppositeFilterMode == LightWaterfallFilter.duotone ||
            oppositeFilterMode == LightWaterfallFilter.tritone
        )
    // Register active LUT for streaming IO bakes + prewarm Light LUT tiles
    // on Dispatchers.Default so cold start, cover streaming, and Light<->Dark toggles hit 100% cache on Frame 1.
    LaunchedEffect(bookIds, filterMode, oppositeFilterMode, palette.primary, isLight, versionTick) {
        CoverAssetCache.setActiveWaterfallGradientTarget(
            washSeedColor = palette.primary,
            filterMode = filterMode,
            isLight = isLight,
        )
        if (isGradientMapMode && bookIds.isNotEmpty()) {
            CoverAssetCache.prewarmWaterfallGradientTiles(
                bookIds = bookIds,
                washSeedColor = palette.primary,
                filterMode = filterMode,
                isLight = isLight,
            )
        }
        if (oppositeIsGradientMapMode && bookIds.isNotEmpty()) {
            kotlinx.coroutines.yield()
            CoverAssetCache.prewarmWaterfallGradientTiles(
                bookIds = bookIds,
                washSeedColor = palette.primary,
                filterMode = oppositeFilterMode,
                isLight = !isLight,
            )
        }
    }
    val isLightClearNoWash = isLight && !filterMode.usesLightColorWashStage
    val transitionShader = rememberWaterfallTransitionShader(
        transitionStyle = transitionStyle,
        wash = wash,
        isLight = isLight,
        enabled = true,
        darkFloorColor = palette.unifiedDarkCanvas,
        neutralClearLight = isLightClearNoWash,
    )
    val brushCache = remember(
        isLight,
        surfaceBgColor,
    ) {
        WaterfallAmbientBrushCache(
            isLight = isLight,
            bg = surfaceBgColor,
            initialHeroGlow = heroGlow,
            initialSecondaryGlow = secondaryGlow,
        )
    }
    // 17-stop C2 floor dissolve (used as base floor for `prismCloud` and clean API < 33 fallback for `auroraWave`)
    // Works identically for Light Mode (OKLAB-compensated into pure #FFFFFF) and Dark Mode (deep jewel into pure #000000).
    val floorDissolveBrush = remember(isLight, wash, transitionStyle, palette.unifiedDarkCanvas, isLightClearNoWash) {
        val floorColor = if (isLight) Color.White else palette.unifiedDarkCanvas
        val bridge = if (isLightClearNoWash) Color.White else wash.dissolveBridge
        val isPrismBase = transitionStyle == LightWaterfallTransitionStyle.prismCloud
        val yStart = if (isPrismBase) 0.40f else 0.43f
        val yEnd = if (isPrismBase) 0.59f else 0.635f
        val steps = 16
        val stops = ArrayList<Pair<Float, Color>>(steps + 3)
        stops.add(0.00f to Color.Transparent)
        val bgSrgb = 0.62f
        val lBg = Math.pow(bgSrgb.toDouble(), 2.2 / 3.0)
        for (i in 0..steps) {
            val t = i.toFloat() / steps.toFloat()
            val y = yStart + (yEnd - yStart) * t
            val u = Math.pow(t.toDouble(), 1.16).toFloat()
            val quintic = u * u * u * (10f + u * (-15f + 6f * u))
            val alpha = if (isLight) {
                val lTarget = lBg + (1.0 - lBg) * quintic.toDouble()
                val cOut = Math.pow(lTarget, 3.0 / 2.2).toFloat()
                ((cOut - bgSrgb) / (1f - bgSrgb)).coerceIn(0f, 1f)
            } else {
                quintic.coerceIn(0f, 1f)
            }
            val floorMix = ((t - if (isLight) 0.35f else 0.24f) / 0.56f).coerceIn(0f, 1f)
            val smoothFloorMix = floorMix * floorMix * (3f - 2f * floorMix)
            val mistColor = lerpColor(bridge, floorColor, smoothFloorMix)
            stops.add(y to mistColor.copy(alpha = alpha))
        }
        stops.add(1.00f to floorColor)
        Brush.verticalGradient(colorStops = stops.toTypedArray())
    }
    // `prismCloud`: 3 seam prism clouds + 2 subtle lower-stage ambient prism clouds (between recent covers & around Dock)
    // drifting continuously across X over pure #FFFFFF (Light) or #000000 (Dark). Only active when `prismCloud` is chosen!
    val prismCloudBrushes = remember(isLight, wash, transitionStyle, isLightClearNoWash) {
        if (transitionStyle != LightWaterfallTransitionStyle.prismCloud || isLightClearNoWash) {
            null
        } else if (isLight) {
            val c1 = lerpColor(wash.dissolveBridge, wash.backdropMid, 0.34f)
            val c2 = lerpColor(Color.White, wash.auroraOrb2, 0.46f)
            val c3 = lerpColor(Color.White, wash.auroraOrb3, 0.44f)
            // Single dedicated prism cloud glowing clearly right between the 3 Recent Reading covers
            // (avoid double-diluting with white so the luminous pastel glow is unmistakably visible in cover gaps!)
            val lowCovers = lerpColor(wash.auroraOrb1, wash.auroraOrb2, 0.48f)
            val lowDock = lerpColor(wash.auroraOrb3, wash.dissolveBridge, 0.28f)
            listOf(
                Brush.radialGradient(
                    colors = listOf(c1.copy(alpha = 0.72f), c1.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colors = listOf(c2.copy(alpha = 0.68f), c2.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colors = listOf(c3.copy(alpha = 0.62f), c3.copy(alpha = 0.20f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to lowCovers.copy(alpha = 0.56f),
                        0.48f to lowCovers.copy(alpha = 0.26f),
                        1.00f to Color.Transparent,
                    ),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to lowDock.copy(alpha = 0.42f),
                        0.50f to lowDock.copy(alpha = 0.17f),
                        1.00f to Color.Transparent,
                    ),
                    center = Offset.Zero,
                    radius = 1f,
                ),
            )
        } else {
            val c1 = wash.backdropMid
            val c2 = wash.auroraOrb2
            val c3 = wash.auroraOrb3
            // Lift dark-mode lower clouds slightly toward primarySoft so jewel glow clearly emerges between covers
            // over pure OLED #000000 without muddying or lifting outer black margins
            val lowCoversDark = lerpColor(c2, palette.primarySoft, 0.42f)
            val lowDockDark = lerpColor(c3, palette.primarySoft, 0.38f)
            listOf(
                Brush.radialGradient(
                    colors = listOf(c1.copy(alpha = 0.44f), c1.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colors = listOf(c2.copy(alpha = 0.38f), c2.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colors = listOf(c3.copy(alpha = 0.34f), c3.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to lowCoversDark.copy(alpha = 0.52f),
                        0.48f to lowCoversDark.copy(alpha = 0.22f),
                        1.00f to Color.Transparent,
                    ),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to lowDockDark.copy(alpha = 0.44f),
                        0.50f to lowDockDark.copy(alpha = 0.17f),
                        1.00f to Color.Transparent,
                    ),
                    center = Offset.Zero,
                    radius = 1f,
                ),
            )
        }
    }
    val windowHeightPx = LocalWindowInfo.current.containerSize.height.toFloat().coerceAtLeast(1f)
    // Non-state monotonic flow accumulator (index 0 = accumulated flow seconds,
    // index 1 = last source seconds, index 2 = 1f when paused on previous draw):
    // avoids mutating Compose MutableState inside Canvas.onDraw and guarantees 0.00px
    // leap on rapid Tab 0 <-> 1/2/3 round-trips (< 250ms) by re-anchoring on resume.
    val flowTracker = remember {
        val init = flowTimeProvider()
        floatArrayOf(init, init, 0f)
    }
    fun resolveWaterfallFlowSeconds(): Float {
        if (pauseFlowProvider()) {
            flowTracker[2] = 1f
            return flowTracker[0]
        }
        val srcFlow = flowTimeProvider()
        if (flowTracker[2] != 0f) {
            flowTracker[1] = srcFlow
            flowTracker[2] = 0f
            return flowTracker[0]
        }
        val rawDelta = srcFlow - flowTracker[1]
        if (rawDelta != 0f) {
            flowTracker[1] = srcFlow
            if (rawDelta in 0f..0.06f) {
                flowTracker[0] += rawDelta
            }
        }
        return flowTracker[0]
    }

    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val useAgslObsidianSkylight = !isRobolectric &&
        !isLight &&
        filterMode == LightWaterfallFilter.obsidianSkylight
    val useAgslHalftone = !isRobolectric &&
        filterMode == LightWaterfallFilter.halftone
    val agslStageModeKey = when {
        useAgslObsidianSkylight -> WATERFALL_STAGE_AGSL_OBSIDIAN
        useAgslHalftone && !isLight -> WATERFALL_STAGE_AGSL_DARK_HALFTONE
        useAgslHalftone && isLight -> WATERFALL_STAGE_AGSL_LIGHT_HALFTONE
        else -> 0
    }
    val stageAgslCache = remember { WaterfallStageAgslEffectCache() }
    val obsidianFloorColor = palette.unifiedDarkCanvas

    Box(modifier = Modifier.fillMaxSize()) {
        // Layer 1: Tilted HD book-cover waterfall — shades top 67.5% in BOTH Light & Dark.
        // For Dark `obsidianSkylight` and Light/Dark `halftone` on Android 13+, runs a cached
        // single-pass GPU AGSL RenderEffect directly over the flowing cover waterfall at 144Hz.
        val layer1HeightFrac = if (logicalHeightPx != null) 1f else 0.675f
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(layer1HeightFrac)
                .graphicsLayer {
                    if (agslStageModeKey == 0) {
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
                        renderEffect = null
                        return@graphicsLayer
                    }
                    // Keep Auto compositing strategy so non-bake idle frames avoid allocating an extra
                    // 7MB 1080x1620 Offscreen FBO + 14MB DRAM resolve/blit every 27ms waterfall tick.
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
                    val curW = size.width.roundToInt().coerceAtLeast(1)
                    val curLayerH = size.height.roundToInt().coerceAtLeast(1)
                    val curLogicalH = (logicalHeightPx?.coerceAtLeast(size.height)
                        ?: windowHeightPx.coerceAtLeast(size.height / layer1HeightFrac))
                        .roundToInt()
                        .coerceAtLeast(curLayerH)
                    renderEffect = stageAgslCache.resolveWaterfallStageAgslEffect(
                        modeKey = agslStageModeKey,
                        w = curW,
                        layerH = curLayerH,
                        logicalH = curLogicalH,
                        density = this.density,
                        seedColor = palette.primary,
                        floorColor = obsidianFloorColor,
                    )
                },
        ) {
            val currentFlowSeconds = resolveWaterfallFlowSeconds()
            val logicalH = logicalHeightPx?.coerceAtLeast(size.height)
                ?: windowHeightPx.coerceAtLeast(size.height / layer1HeightFrac)
            if (versionTick >= 0) {
                drawIntoCanvas { canvas ->
                    CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                        canvas = canvas.nativeCanvas,
                        w = size.width,
                        h = logicalH,
                        bookIds = bookIds,
                        flowTimeSeconds = currentFlowSeconds,
                        isLight = isLight,
                        bgColor = surfaceBgColor,
                        skipFullClear = true,
                        washSeedColor = palette.primary,
                        filterMode = filterMode,
                        useAgslGradientMap = isGradientMapMode,
                        skipScrimOverlay = true,
                        useAgslObsidianSkylight = useAgslObsidianSkylight,
                        useAgslHalftone = useAgslHalftone,
                    )
                }
            }
        }

        // Layer 2: Unfiltered scatter glow + 2-mode flowing organic light curtain (`auroraWave` / `prismCloud`),
        // active across ALL waterfall filters including `obsidianSkylight` (exact backup/pre-apple-pure-canvas parity).
        Canvas(modifier = Modifier.fillMaxSize()) {
            val logicalH = logicalHeightPx?.coerceAtLeast(size.height) ?: size.height
            val upperStageBottom = (logicalH * 0.71f).coerceAtMost(size.height)
            val (liveHeroGlow, liveSecondaryGlow) = glowColorsState?.value ?: (heroGlow to secondaryGlow)
            brushCache.ensureForSize(Size(size.width, logicalH), liveHeroGlow, liveSecondaryGlow)
            val currentFlowSeconds = resolveWaterfallFlowSeconds()
            val phase = currentFlowSeconds * 0.48f
            val driftX1 = sin(phase) * size.width * 0.08f
            val driftY1 = cos(phase * 0.72f) * logicalH * 0.032f
            val pulse = 0.88f + 0.12f * ((sin(phase * 0.90f) + 1f) * 0.5f)

            // Draw scatter glow BEFORE dissolve curtain so upper highlights melt seamlessly into pure #FFFFFF / #000000
            // Skip theme-tinted scatter glow on Light clear filters (`split` / `cinema`) to keep pure colorless clarity.
            if (!isLightClearNoWash) {
                brushCache.centerGlowBrush?.let { brush ->
                    val r = brushCache.centerGlowRadius
                    if (r > 1f) {
                        val cx = size.width * 0.68f + driftX1
                        val cy = logicalH * 0.48f + driftY1
                        clipRect(bottom = upperStageBottom) {
                            withTransform({ translate(left = cx, top = cy) }) {
                                drawCircle(brush = brush, radius = r, center = Offset.Zero, alpha = pulse)
                            }
                        }
                    }
                }
            }

            if (transitionShader != null) {
                val resW = size.width.coerceAtLeast(1f)
                val resH = size.height.coerceAtLeast(1f)
                if (abs(transitionShader.lastResW - resW) > 0.25f ||
                    abs(transitionShader.lastResH - resH) > 0.25f
                ) {
                    transitionShader.shader.setFloatUniform("iRes", resW, resH)
                    transitionShader.lastResW = resW
                    transitionShader.lastResH = resH
                }
                transitionShader.shader.setFloatUniform("uTime", currentFlowSeconds)
                // Shader math guarantees alpha == 0 for v <= 0.376 and solid cFloor for v >= 0.664.
                // Restricting AGSL shader fill to [0.37h .. 0.67h] + flat solid floor below cuts fragment
                // shading by ~70% with bit-identical output (Canvas coordinates are unshifted).
                val waveTop = (size.height * 0.37f).coerceIn(0f, size.height)
                val waveBottom = (size.height * 0.67f).coerceIn(waveTop, size.height)
                if (waveBottom > waveTop) {
                    drawRect(
                        brush = transitionShader.brush,
                        topLeft = Offset(0f, waveTop),
                        size = Size(size.width, waveBottom - waveTop),
                    )
                }
                if (size.height > waveBottom) {
                    drawRect(
                        color = if (isLight) Color.White else palette.unifiedDarkCanvas,
                        topLeft = Offset(0f, waveBottom),
                        size = Size(size.width, size.height - waveBottom),
                    )
                }
            } else {
                drawRect(brush = floorDissolveBrush, size = size)
                prismCloudBrushes?.let { clouds ->
                    // Continuous wrap-around horizontal drift across [-0.35w .. 1.35w] so prism clouds glide
                    // endlessly left/right without stiff reversal or seams, anchored by the centered lower-cover cloud.
                    val span = 1.70f
                    val x1Frac = (((0.22f + currentFlowSeconds * 0.042f) % span) + span) % span - 0.35f
                    val x2Frac = (((0.74f - currentFlowSeconds * 0.031f) % span) + span) % span - 0.35f
                    val x3Frac = (((0.48f + currentFlowSeconds * 0.024f) % span) + span) % span - 0.35f
                    val xLowCoversFrac = 0.50f + 0.18f * kotlin.math.sin((currentFlowSeconds * 0.26f).toDouble()).toFloat()
                    val w = size.width
                    val h = size.height
                    withTransform({
                        translate(left = w * x1Frac, top = h * 0.562f + driftY1 * 0.35f)
                        scale(scaleX = w * 0.48f, scaleY = h * 0.095f, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = clouds[0], radius = 1f, center = Offset.Zero)
                    }
                    withTransform({
                        translate(left = w * x2Frac, top = h * 0.602f - driftY1 * 0.30f)
                        scale(scaleX = w * 0.44f, scaleY = h * 0.092f, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = clouds[1], radius = 1f, center = Offset.Zero)
                    }
                    withTransform({
                        translate(left = w * x3Frac, top = h * 0.576f + driftY1 * 0.25f)
                        scale(scaleX = w * 0.40f, scaleY = h * 0.084f, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = clouds[2], radius = 1f, center = Offset.Zero)
                    }
                    withTransform({
                        translate(left = w * xLowCoversFrac, top = h * 0.715f - driftY1 * 0.14f)
                        scale(scaleX = w * 0.54f, scaleY = h * 0.125f, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = clouds[3], radius = 1f, center = Offset.Zero)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReadingNowBottomCornerAmbient(
    palette: AppPalette,
    @Suppress("UNUSED_PARAMETER") lowerPrimary: Color,
    @Suppress("UNUSED_PARAMETER") flowTimeProvider: () -> Float,
    @Suppress("UNUSED_PARAMETER") topLimitFraction: Float,
    shouldDrawProvider: () -> Boolean = { true },
) {
    val isLight = palette.isLight

    Canvas(modifier = Modifier.fillMaxSize()) {
        if (!shouldDrawProvider()) return@Canvas
        if (isLight) {
            drawRect(color = Color.White)
        } else {
            drawRect(
                color = palette.unifiedDarkCanvas,
                topLeft = Offset(0f, size.height * 0.55f),
            )
        }
    }
}

internal class UpperArchGeometryCache {
    private var lastW = -1f
    private var lastY = -1f
    private var lastR = -1f
    var plateauPx: Float = 2f
        private set
    var cornerRPx: Float = 1f
        private set
    val archPath = Path()
    val leftEarPath = Path()
    val rightEarPath = Path()
    val contourPath = Path()

    fun ensureUpdated(width: Float, plateauY: Float, cornerR: Float) {
        if (abs(width - lastW) <= 0.25f &&
            abs(plateauY - lastY) <= 0.25f &&
            abs(cornerR - lastR) <= 0.25f
        ) {
            return
        }
        lastW = width
        lastY = plateauY
        lastR = cornerR
        val safeW = width.coerceAtLeast(2f)
        val safeY = plateauY.coerceAtLeast(2f).roundToInt().toFloat()
        val safeR = cornerR.coerceIn(1f, minOf(safeW * 0.45f, safeY * 0.45f).coerceAtLeast(1f))
        plateauPx = safeY
        cornerRPx = safeR
        val earBottomY = safeY + safeR

        archPath.reset()
        archPath.moveTo(0f, 0f)
        archPath.lineTo(safeW, 0f)
        archPath.lineTo(safeW, earBottomY)
        archPath.arcTo(
            rect = Rect(safeW - 2f * safeR, safeY, safeW, safeY + 2f * safeR),
            startAngleDegrees = 0f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false,
        )
        archPath.lineTo(safeR, safeY)
        archPath.arcTo(
            rect = Rect(0f, safeY, 2f * safeR, safeY + 2f * safeR),
            startAngleDegrees = 270f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false,
        )
        archPath.close()

        leftEarPath.reset()
        leftEarPath.moveTo(0f, safeY)
        leftEarPath.lineTo(safeR, safeY)
        leftEarPath.arcTo(
            rect = Rect(0f, safeY, 2f * safeR, safeY + 2f * safeR),
            startAngleDegrees = 270f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false,
        )
        leftEarPath.close()

        rightEarPath.reset()
        rightEarPath.moveTo(safeW - safeR, safeY)
        rightEarPath.lineTo(safeW, safeY)
        rightEarPath.lineTo(safeW, earBottomY)
        rightEarPath.arcTo(
            rect = Rect(safeW - 2f * safeR, safeY, safeW, safeY + 2f * safeR),
            startAngleDegrees = 0f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false,
        )
        rightEarPath.close()

        contourPath.reset()
        contourPath.moveTo(0f, earBottomY)
        contourPath.arcTo(
            rect = Rect(0f, safeY, 2f * safeR, safeY + 2f * safeR),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false,
        )
        contourPath.lineTo(safeW - safeR, safeY)
        contourPath.arcTo(
            rect = Rect(safeW - 2f * safeR, safeY, safeW, safeY + 2f * safeR),
            startAngleDegrees = 270f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false,
        )
    }
}

internal fun buildHorizontalEdgeFadedBrush(
    width: Float,
    color: Color,
    edgeFadePx: Float,
    edgeZeroPx: Float,
): Brush {
    val safeW = width.coerceAtLeast(4f)
    val zeroFrac = (edgeZeroPx / safeW).coerceIn(0.001f, 0.10f)
    val fadeFrac = (edgeFadePx / safeW).coerceIn(zeroFrac + 0.01f, 0.45f)
    val midFrac = ((zeroFrac + fadeFrac) * 0.5f).coerceIn(zeroFrac + 0.002f, fadeFrac - 0.002f)
    val cSoft = color.copy(alpha = color.alpha * 0.42f)
    return Brush.horizontalGradient(
        0.0f to Color.Transparent,
        zeroFrac to Color.Transparent,
        midFrac to cSoft,
        fadeFrac to color,
        (1f - fadeFrac) to color,
        (1f - midFrac) to cSoft,
        (1f - zeroFrac) to Color.Transparent,
        1.0f to Color.Transparent,
        startX = 0f,
        endX = safeW,
    )
}

internal class StageContourStrokeBrushCache(
    private val darkColor: Color,
    private val lightColor: Color,
    private val edgeFadePx: Float,
    private val edgeZeroPx: Float,
) {
    private var lastW = -1f
    var darkBrush: Brush? = null
        private set
    var lightBrush: Brush? = null
        private set

    fun ensureForWidth(width: Float) {
        val safeW = width.coerceAtLeast(4f)
        if (abs(safeW - lastW) <= 0.25f && darkBrush != null && lightBrush != null) return
        lastW = safeW
        darkBrush = buildHorizontalEdgeFadedBrush(safeW, darkColor, edgeFadePx, edgeZeroPx)
        lightBrush = buildHorizontalEdgeFadedBrush(safeW, lightColor, edgeFadePx, edgeZeroPx)
    }
}

internal class StageContourShadowCache(
    private val color: Color,
    private val depthPx: Float,
    private val edgeFadePx: Float,
    private val edgeZeroPx: Float,
) {
    private var lastW = -1f
    private var strokeBrush: Brush? = null

    fun drawTo(
        scope: androidx.compose.ui.graphics.drawscope.DrawScope,
        width: Float,
        contourPath: Path,
    ) {
        val safeW = width.coerceAtLeast(4f)
        if (abs(safeW - lastW) > 0.25f || strokeBrush == null) {
            lastW = safeW
            strokeBrush = buildHorizontalEdgeFadedBrush(safeW, color, edgeFadePx, edgeZeroPx)
        }
        val b = strokeBrush ?: return
        // Opaque Layer 3 sits directly above Layer 2 and covers the upper half of each stroke,
        // leaving only a smooth horizontal-edge-faded downward skirt with zero cut-off seam.
        scope.drawPath(
            path = contourPath,
            brush = b,
            alpha = 0.20f,
            style = Stroke(width = depthPx * 2.0f, cap = StrokeCap.Butt),
        )
        scope.drawPath(
            path = contourPath,
            brush = b,
            alpha = 0.34f,
            style = Stroke(width = depthPx * 1.15f, cap = StrokeCap.Butt),
        )
        scope.drawPath(
            path = contourPath,
            brush = b,
            alpha = 0.46f,
            style = Stroke(width = depthPx * 0.48f, cap = StrokeCap.Butt),
        )
    }
}
