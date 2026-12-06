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
    val transitionShader = rememberWaterfallTransitionShader(
        transitionStyle = transitionStyle,
        wash = wash,
        isLight = isLight,
        enabled = true,
        darkFloorColor = palette.unifiedDarkCanvas,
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
    val floorDissolveBrush = remember(isLight, wash, transitionStyle, palette.unifiedDarkCanvas) {
        val floorColor = if (isLight) Color.White else palette.unifiedDarkCanvas
        val bridge = wash.dissolveBridge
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
    val prismCloudBrushes = remember(isLight, wash, transitionStyle) {
        if (transitionStyle != LightWaterfallTransitionStyle.prismCloud) {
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
    // Non-state monotonic flow accumulator (index 0 = accumulated flow seconds, index 1 = last source seconds):
    // avoids mutating Compose MutableState inside Canvas.onDraw (which caused double draw invalidation every tick).
    val flowTracker = remember {
        val init = flowTimeProvider()
        floatArrayOf(init, init)
    }
    fun resolveWaterfallFlowSeconds(): Float {
        val srcFlow = flowTimeProvider()
        val paused = pauseFlowProvider()
        val rawDelta = srcFlow - flowTracker[1]
        if (rawDelta != 0f) {
            flowTracker[1] = srcFlow
            if (!paused && rawDelta in 0f..0.25f) {
                flowTracker[0] += rawDelta
            }
        }
        return flowTracker[0]
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Layer 1: Tilted HD book-cover waterfall — shades top 67.5% in BOTH Light & Dark
        // with ZERO RenderEffect FBOs (Duotone/Tritone use pre-baked 3-anchor LUT tiles so every
        // Vitro backdrop replay draws flat textured quads instead of spawning 7x/frame offscreen FBOs).
        val layer1HeightFrac = if (logicalHeightPx != null) 1f else 0.675f
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(layer1HeightFrac),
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
                    )
                }
            }
        }

        // Layer 2: Unfiltered scatter glow + 2-mode flowing organic light curtain (`auroraWave` / `prismCloud`)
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

            if (transitionShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                transitionShader.shader.setFloatUniform(
                    "iRes",
                    size.width.coerceAtLeast(1f),
                    size.height.coerceAtLeast(1f),
                )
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
                    // endlessly left/right without stiff reversal or seams.
                    val span = 1.70f
                    val x1Frac = (((0.22f + currentFlowSeconds * 0.042f) % span) + span) % span - 0.35f
                    val x2Frac = (((0.74f - currentFlowSeconds * 0.031f) % span) + span) % span - 0.35f
                    val x3Frac = (((0.48f + currentFlowSeconds * 0.024f) % span) + span) % span - 0.35f
                    // Lower clouds stay gently anchored inside the visible horizontal stage (never drift off-screen!)
                    val xLowCoversFrac = 0.50f + 0.18f * kotlin.math.sin((currentFlowSeconds * 0.26f).toDouble()).toFloat()
                    val xLowDockFrac = 0.48f + 0.22f * kotlin.math.cos((currentFlowSeconds * 0.21f).toDouble()).toFloat()
                    val w = size.width
                    val h = size.height
                    // Upper seam prism clouds (3 drifting clouds melting the waterfall edge)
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
                    // Single dedicated prism cloud nestled right behind & between the 3 Recent Reading covers
                    withTransform({
                        translate(left = w * xLowCoversFrac, top = h * 0.725f - driftY1 * 0.18f)
                        scale(scaleX = w * 0.56f, scaleY = h * 0.155f, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = clouds[3], radius = 1f, center = Offset.Zero)
                    }
                    // Soft bottom Dock prism cloud
                    withTransform({
                        translate(left = w * xLowDockFrac, top = h * 0.925f + driftY1 * 0.18f)
                        scale(scaleX = w * 0.58f, scaleY = h * 0.105f, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = clouds[4], radius = 1f, center = Offset.Zero)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReadingNowBottomCornerAmbient(
    palette: AppPalette,
    lowerPrimary: Color,
    flowTimeProvider: () -> Float,
    topLimitFraction: Float,
    shouldDrawProvider: () -> Boolean = { true },
) {
    val isLight = palette.isLight
    val geminiBrushCache = remember(isLight, lowerPrimary) {
        GeminiCornerGlowBrushCache(
            isLight = isLight,
            primaryColor = lowerPrimary,
        )
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        if (!shouldDrawProvider()) return@Canvas
        if (isLight) {
            drawRect(color = Color.White)
        } else {
            drawRect(
                color = palette.unifiedDarkCanvas,
                topLeft = Offset(0f, size.height * 0.55f),
            )
            drawGeminiCornerAmbientGlow(
                brushCache = geminiBrushCache,
                flowSeconds = flowTimeProvider(),
                topLimitFraction = topLimitFraction,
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
