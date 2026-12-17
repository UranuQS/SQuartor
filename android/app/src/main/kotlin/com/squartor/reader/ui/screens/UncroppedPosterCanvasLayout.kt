package com.squartor.reader.ui.screens

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dual-canvas face for the Stats tab (`统计页双画布`):
 * - [PosterWall]: Reading-time weighted cover poster wall.
 * - [AnnotationsWall]: Full-library bookmarks & highlights masonry wall.
 */
enum class StatsWallFace { PosterWall, AnnotationsWall }

/**
 * Pure-JVM 3D glossy Y-axis card-flip summary transform derived from [flipProgress] (`0f` = PosterWall, `1f` = AnnotationsWall).
 * Delegates directly to [computeStatsSlabEdgeGeometry] so transform and thick-slab geometry stay 100% locked.
 */
@Immutable
internal data class StatsWallFlipTransform(
    val showBackFace: Boolean,
    val rotationYDeg: Float,
    val scale: Float,
    val specularAlpha: Float,
    val specularSweepFraction: Float,
    val edgeShadeAlpha: Float,
)

/**
 * Complete pure-JVM 3D projective geometry for the tangible skeuomorphic thick-slab dual-wall flip:
 * - Physical detach & rounded monolith lift (`scale: 1.0f -> 0.86f`, `cornerRadiusDp: 0.dp -> 28.dp`, strictly `0` at rest).
 * - True centered-pivot extruded 3D side-wall bezel (`~13.5.dp` peak thickness at `90°`, `0.dp` at rest) with exact
 *   perspective-foreshortened trapezoid coordinates matching Compose `graphicsLayer { cameraDistance = 16f * density }`.
 * - Monotonic studio cast shadow & stage depth vignette shifting cleanly opposite the top-left key light.
 * - Zero idle overhead (`isFlipping == false` whenever `flipProgress <= 0.004f || flipProgress >= 0.996f`).
 */
@Immutable
internal data class StatsSlabEdgeGeometry(
    val isFlipping: Boolean,
    val showBackFace: Boolean,
    val liftFraction: Float,
    val rotationYDeg: Float,
    val scale: Float,
    val cornerRadiusDp: Float,
    val slabThicknessDp: Float,
    val visibleEdgeWidthPx: Float,
    val frontFaceTranslationXPx: Float,
    val backPlateTranslationXPx: Float,
    val edgeOuterX: Float,
    val edgeInnerX: Float,
    val edgeOuterTopY: Float,
    val edgeOuterBottomY: Float,
    val edgeInnerTopY: Float,
    val edgeInnerBottomY: Float,
    val stageVignetteAlpha: Float,
    val shadowShiftXPx: Float,
    val shadowShiftYPx: Float,
    val shadowWidthPx: Float,
    val shadowHeightPx: Float,
    val shadowAlpha: Float,
    val tiltShadeAlpha: Float,
    val specularAlpha: Float,
    val specularSweepFraction: Float,
    val chamferRimAlpha: Float,
)

internal fun computeStatsSlabEdgeGeometry(
    widthPx: Float,
    heightPx: Float,
    density: Float,
    flipProgress: Float,
    isDark: Boolean = true,
    cameraDistanceMul: Float = 16f,
    maxThicknessDp: Float = 13.5f,
    maxCornerRadiusDp: Float = 28f,
): StatsSlabEdgeGeometry {
    val safeFlip = if (flipProgress.isFinite()) flipProgress else 0f
    val clamped = safeFlip.coerceIn(0f, 1f)
    val showBackFace = safeFlip >= 0.5f
    val safeW = if (widthPx.isFinite()) widthPx.coerceAtLeast(1f) else 1080f
    val safeH = if (heightPx.isFinite()) heightPx.coerceAtLeast(1f) else 2400f
    val safeDensity = if (density.isFinite()) density.coerceAtLeast(0.5f) else 1f

    if (clamped <= 0.004f || clamped >= 0.996f) {
        return StatsSlabEdgeGeometry(
            isFlipping = false,
            showBackFace = showBackFace,
            liftFraction = 0f,
            rotationYDeg = 0f,
            scale = 1f,
            cornerRadiusDp = 0f,
            slabThicknessDp = 0f,
            visibleEdgeWidthPx = 0f,
            frontFaceTranslationXPx = 0f,
            backPlateTranslationXPx = 0f,
            edgeOuterX = 0f,
            edgeInnerX = 0f,
            edgeOuterTopY = 0f,
            edgeOuterBottomY = 0f,
            edgeInnerTopY = 0f,
            edgeInnerBottomY = 0f,
            stageVignetteAlpha = 0f,
            shadowShiftXPx = 0f,
            shadowShiftYPx = 0f,
            shadowWidthPx = safeW,
            shadowHeightPx = safeH,
            shadowAlpha = 0f,
            tiltShadeAlpha = 0f,
            specularAlpha = 0f,
            specularSweepFraction = clamped,
            chamferRimAlpha = 0f,
        )
    }

    val theta = clamped * PI.toFloat()
    val c = cos(theta)
    val s = sin(theta).coerceIn(0f, 1f)
    val liftT = s
    val rawAngleDeg = safeFlip * 180f
    val rotationYDeg = if (showBackFace) rawAngleDeg - 180f else rawAngleDeg
    val scale = 1f - 0.14f * liftT
    val cornerRadiusDp = maxCornerRadiusDp * liftT.pow(0.55f)
    val slabThicknessDp = maxThicknessDp * liftT.pow(0.42f)
    val thicknessPx = slabThicknessDp * safeDensity

    // True centered-slab pivot (`front` at +T/2, `back` at -T/2) for C∞ zero-jump continuity across 90°
    val halfShiftPx = thicknessPx * 0.5f * s
    val frontFaceTranslationXPx = if (showBackFace) -halfShiftPx else halfShiftPx
    val backPlateTranslationXPx = -frontFaceTranslationXPx

    val cx = safeW * 0.5f
    val cy = safeH * 0.5f
    val halfW = (safeW * scale) * 0.5f
    val halfH = (safeH * scale) * 0.5f
    val focalPx = (cameraDistanceMul * safeDensity * 72f).coerceAtLeast(safeW * 1.2f)

    // Exposed vertical side-wall (`x = -halfW`, `z in [-T/2, +T/2]`) rotated by R_y(theta)
    val rxF = -halfW * c + (thicknessPx * 0.5f) * s
    val rzF = halfW * s + (thicknessPx * 0.5f) * c
    val pF = focalPx / (focalPx - rzF).coerceAtLeast(focalPx * 0.30f)
    val xF = cx + rxF * pF
    val hhF = halfH * pF

    val rxB = -halfW * c - (thicknessPx * 0.5f) * s
    val rzB = halfW * s - (thicknessPx * 0.5f) * c
    val pB = focalPx / (focalPx - rzB).coerceAtLeast(focalPx * 0.30f)
    val xB = cx + rxB * pB
    val hhB = halfH * pB

    val cornerPx = cornerRadiusDp * safeDensity
    val insetF = (cornerPx * pF * 0.42f).coerceAtMost(hhF * 0.35f)
    val insetB = (cornerPx * pB * 0.42f).coerceAtMost(hhB * 0.35f)

    val edgeOuterX: Float
    val edgeInnerX: Float
    val edgeOuterTopY: Float
    val edgeOuterBottomY: Float
    val edgeInnerTopY: Float
    val edgeInnerBottomY: Float
    if (!showBackFace) {
        edgeOuterX = xB
        edgeOuterTopY = cy - (hhB - insetB)
        edgeOuterBottomY = cy + (hhB - insetB)
        edgeInnerX = xF
        edgeInnerTopY = cy - (hhF - insetF)
        edgeInnerBottomY = cy + (hhF - insetF)
    } else {
        edgeOuterX = xF
        edgeOuterTopY = cy - (hhF - insetF)
        edgeOuterBottomY = cy + (hhF - insetF)
        edgeInnerX = xB
        edgeInnerTopY = cy - (hhB - insetB)
        edgeInnerBottomY = cy + (hhB - insetB)
    }
    val visibleEdgeWidthPx = abs(xF - xB)

    // Monotonic studio stage depth & grounded cast shadow opposite the top-left key light
    val stageVignetteAlpha = (if (isDark) 0.48f else 0.16f) * liftT
    val shadowShiftXPx = (22f * safeDensity) * liftT
    val shadowShiftYPx = (28f * safeDensity) * liftT
    val shadowWidthPx = max(
        safeW * scale * max(0.24f, abs(c)) + visibleEdgeWidthPx * 1.45f,
        visibleEdgeWidthPx * 1.8f,
    )
    val shadowHeightPx = safeH * scale * 0.96f
    val shadowAlpha = (if (isDark) 0.56f else 0.24f) * liftT

    // Cosine Lambertian directional tilt shading + anisotropic glass glare + chamfer rim highlight
    val tiltShadeAlpha = ((1f - abs(c)).pow(1.35f) * (if (isDark) 0.34f else 0.20f)).coerceIn(0f, 0.34f)
    val specularAlpha = s.pow(1.35f)
    val chamferRimAlpha = liftT.pow(0.50f)

    return StatsSlabEdgeGeometry(
        isFlipping = true,
        showBackFace = showBackFace,
        liftFraction = liftT,
        rotationYDeg = rotationYDeg,
        scale = scale,
        cornerRadiusDp = cornerRadiusDp,
        slabThicknessDp = slabThicknessDp,
        visibleEdgeWidthPx = visibleEdgeWidthPx,
        frontFaceTranslationXPx = frontFaceTranslationXPx,
        backPlateTranslationXPx = backPlateTranslationXPx,
        edgeOuterX = edgeOuterX,
        edgeInnerX = edgeInnerX,
        edgeOuterTopY = edgeOuterTopY,
        edgeOuterBottomY = edgeOuterBottomY,
        edgeInnerTopY = edgeInnerTopY,
        edgeInnerBottomY = edgeInnerBottomY,
        stageVignetteAlpha = stageVignetteAlpha,
        shadowShiftXPx = shadowShiftXPx,
        shadowShiftYPx = shadowShiftYPx,
        shadowWidthPx = shadowWidthPx,
        shadowHeightPx = shadowHeightPx,
        shadowAlpha = shadowAlpha,
        tiltShadeAlpha = tiltShadeAlpha,
        specularAlpha = specularAlpha,
        specularSweepFraction = clamped,
        chamferRimAlpha = chamferRimAlpha,
    )
}

internal fun computeStatsWallFlipTransform(flipProgress: Float): StatsWallFlipTransform {
    val g = computeStatsSlabEdgeGeometry(
        widthPx = 1080f,
        heightPx = 2400f,
        density = 3f,
        flipProgress = flipProgress,
    )
    return StatsWallFlipTransform(
        showBackFace = g.showBackFace,
        rotationYDeg = g.rotationYDeg,
        scale = g.scale,
        specularAlpha = g.specularAlpha,
        specularSweepFraction = g.specularSweepFraction,
        edgeShadeAlpha = g.tiltShadeAlpha,
    )
}

/**
 * Real-time iOS 27 adaptive chrome luminance host driven by full-bleed pages (Stats Poster Canvas).
 * - `null`: use app default Light/Dark theme.
 * - `true`: bright backdrop underneath -> Light crystal glass + dark system icons/ink.
 * - `false`: vivid/dark covers underneath -> iOS 27 softly brightened dark glass + pure white icons/ink.
 */
@Stable
class StatsAdaptiveChromeHost {
    val statusBarIsLightOverrideState = mutableStateOf<Boolean?>(null)
    val dockIsLightOverrideState = mutableStateOf<Boolean?>(null)
    /** Continuous sampled luminance `[0f..1f]` directly under Main Dock (`< 0f` = inactive / use app default). */
    val dockZoneLuminanceState = mutableFloatStateOf(-1f)
    /** True while StatsScreen is visible in `StatsGranularity.All` pure full-bleed showcase mode (PosterWall ONLY; never on AnnotationsWall). */
    val pureAllShowcaseModeState: MutableState<Boolean> = mutableStateOf(false)
    /** Active face of StatsScreen's dual canvas (`PosterWall` ↔ `AnnotationsWall`). */
    val wallFaceState: MutableState<StatsWallFace> = mutableStateOf(StatsWallFace.PosterWall)
    /** True only while PosterWall actually displays book covers (false on empty Stats canvas so Top Chrome & Mini-Dock match Shelf/Main Dock 1:1). */
    val hasPosterWallContentState: MutableState<Boolean> = mutableStateOf(false)
    /** Continuous 3D wall flip progress (`0f` = PosterWall, `1f` = AnnotationsWall, `0.5f` = 90° edge-on). */
    val wallFlipProgressState = mutableFloatStateOf(0f)
    /** Monotonic impulse counter incremented on every wall flip so Dock `+ ↔ ⇄` orb plays a 180° flip impulse. */
    val wallFlipTickState: MutableIntState = mutableIntStateOf(0)
    /** Concise badge summary published for TopLeft pill while viewing `AnnotationsWall` (e.g. `"12 条标注"` / `"全部标注"`). */
    val annotationsSummaryBadgeState: MutableState<String> = mutableStateOf("")
    /** TopRight export action published by `StatsScreen` while viewing `AnnotationsWall`. */
    var onExportAnnotationsMarkdown: (() -> Unit)? = null
    /** Latest full-res Front/Back face GPU layers (`flipCache.front/back.layer`) for zero-bleed T1 top bar AGSL glass. */
    internal var frontFaceSnapshotLayer: androidx.compose.ui.graphics.layer.GraphicsLayer? = null
    internal var backFaceSnapshotLayer: androidx.compose.ui.graphics.layer.GraphicsLayer? = null
    internal var backFaceSnapshotRevision: Int = 0

    fun toggleWallFace() {
        wallFaceState.value = if (wallFaceState.value == StatsWallFace.PosterWall) {
            StatsWallFace.AnnotationsWall
        } else {
            StatsWallFace.PosterWall
        }
        wallFlipTickState.intValue++
    }
}

/**
 * Shared iOS 26 Liquid Glass adaptive legibility physics across Top Bar, Stats Mini-Dock, and Main Dock:
 * - Glass tone follows background luminance smoothly while ink flips with comfortable perceptual hysteresis (`0.60 / 0.48`);
 * - Respects user `glassBlurLevel` in safe dark/light zones while decoupling mid-tone contrast protection so low blur (`0%`)
 *   never causes white-on-white or dark-on-dark washout;
 * - Deepens soft outer shadow on bright white backgrounds so light glass pills stay crisply lifted.
 */
internal object Ios26AdaptiveGlassPhysics {
    fun computeAdaptiveVeilColor(
        appIsLight: Boolean,
        blurLevel: Float,
        lightFrac: Float,
        luminance: Float,
        standaloneNeutralVitro: Boolean = false,
        standaloneBoostFrac: Float = if (standaloneNeutralVitro) 1f else 0f,
    ): Color {
        val lf = lightFrac.coerceIn(0f, 1f)
        val b = blurLevel.coerceIn(0f, 1f)
        val bEase = 0.12f * b + 0.28f * b * b + 0.60f * b * b * b
        val lum = if (luminance >= 0f) luminance.coerceIn(0f, 1f) else (if (lf >= 0.5f) 0.84f else 0.28f)

        // Unified Dark Glass: sleek translucent smoked glass over colorful covers; if a single bar sits
        // directly over a bright white patch (e.g. white shirt), smoothly deepen smoked contrast locally
        // with continuous interpolation (zero binary step cliff!) so white ink stays razor-sharp.
        val darkLumPressure = ((lum - 0.34f) / 0.48f).coerceIn(0f, 1f)
        val darkBrightGuard = darkLumPressure * (0.20f + (1f - b) * 0.12f)
        val baseDarkAlpha = (0.04f + darkBrightGuard * 0.90f).coerceIn(0f, 0.50f)
        val standaloneDarkAlpha = (0.26f + bEase * 0.24f + darkBrightGuard).coerceIn(0.24f, 0.68f)
        val effectiveBoost = if (appIsLight) 1f else standaloneBoostFrac.coerceIn(0f, 1f)
        val darkAlpha = baseDarkAlpha + (standaloneDarkAlpha - baseDarkAlpha) * effectiveBoost

        // Unified Light Glass (predominantly bright white canvas): stay crystal clear with zero chalky milk.
        val lightLumPressure = ((0.68f - lum) / 0.36f).coerceIn(0f, 1f)
        val lightLowBlurGuard = lightLumPressure * (0.10f + (1f - b) * 0.08f)
        val baseLightAlpha = (0.005f + lightLowBlurGuard * 0.72f).coerceIn(0f, 0.34f)
        val standaloneLightAlpha = (0.14f + bEase * 0.38f + lightLowBlurGuard).coerceIn(0.12f, 0.64f)
        val effectiveLightBoost = if (!appIsLight) 1f else standaloneBoostFrac.coerceIn(0f, 1f)
        val lightAlpha = baseLightAlpha + (standaloneLightAlpha - baseLightAlpha) * effectiveLightBoost

        val darkVeil = Color(0xFF191D2A).copy(alpha = darkAlpha)
        val lightVeil = Color(0xFFF8F9FD).copy(alpha = lightAlpha)
        return lerpColor(darkVeil, lightVeil, lf)
    }

    fun computeLightPillShadowAlpha(
        baseAlpha: Float,
        luminance: Float,
    ): Float {
        if (luminance < 0f) return baseAlpha
        val brightBoost = ((luminance.coerceIn(0f, 1f) - 0.58f) / 0.38f).coerceIn(0f, 1f)
        return (baseAlpha + brightBoost * 0.085f).coerceIn(baseAlpha, 0.24f)
    }
}

val LocalStatsAdaptiveChromeHost = staticCompositionLocalOf<StatsAdaptiveChromeHost?> { null }

@Immutable
internal data class UncroppedPosterInput(
    val id: String,
    val seconds: Int,
    val aspectRatio: Float = 0.706f,
)

@Immutable
internal data class UncroppedPosterTile(
    val id: String,
    val sourceId: String,
    val seconds: Int,
    val aspectRatio: Float,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val share: Float,
    val rank: Int,
    val isEcho: Boolean = false,
)

@Immutable
internal data class InfiniteMacroCellRange(
    val txMin: Int,
    val txMax: Int,
    val tyMin: Int,
    val tyMax: Int,
)

@Immutable
internal data class RestingWallCamera(
    val panX: Float,
    val panY: Float,
    val zoom: Float,
)

@Immutable
internal data class UncroppedPosterCanvasResult(
    val tiles: List<UncroppedPosterTile>,
    val macroTiles: List<UncroppedPosterTile>,
    val macroOriginX: Float,
    val macroOriginY: Float,
    val macroWidth: Float,
    val macroHeight: Float,
    val contentMinX: Float,
    val contentMinY: Float,
    val contentMaxX: Float,
    val contentMaxY: Float,
    val minPanX: Float,
    val maxPanX: Float,
    val minPanY: Float,
    val maxPanY: Float,
    val isInfiniteMode: Boolean,
    val isPanoramicAllMode: Boolean,
    val frameLeft: Float,
    val frameTop: Float,
    val frameRight: Float,
    val frameBottom: Float,
    val echoPatternTiles: List<UncroppedPosterTile> = emptyList(),
    val coreNotchEchoTiles: List<UncroppedPosterTile> = emptyList(),
    val ambientPoolIds: List<String> = emptyList(),
    val isCenterFocused: Boolean = false,
)

/**
 * 0px Zero-Gap Reading-Time Weighted Poster Wall & Infinite 2D Seamless Canvas Engine.
 *
 * Mathematical guarantees across all N >= 1 and all 4 semantic tiers (`Week / Month / Year / All`):
 * - **Strict Reading-Time Area Ranking**: Every book's visual area is proportional to its strictly
 *   monotonic perceptual reading-time weight `w(r) = 0.14 + 0.86 * r^0.46`. Longer-read books are
 *   unmistakably larger (`Area(i) > Area(j)` whenever `seconds(i) > seconds(j)`), while small or
 *   0-second sibling volumes remain crisp and legible.
 * - **0.00px Gaps & 0 Overlaps**: Optimal aspect-balanced binary space partitioning snaps every
 *   shared cut line to exact integer pixels, guaranteeing 100.00% area coverage everywhere.
 * - **`Week / Month / Year` (Truly Infinite 2D Seamless Tiling)**:
 *   Constructs a reading-time-weighted canonical Macro-Tile `(macroWidth × macroHeight)` with
 *   auto-tuned outer aspect ratio. Cell `(0, 0)` sits centered on the viewport as the **Unique Inner
 *   Core (`isEcho = false`, zero duplicates)**; outer cells `(tx, ty) != (0, 0)` extend infinitely
 *   across `(-∞, +∞) × (-∞, +∞)` using exact half-brick vertical stagger (`+macroHeight / 2` on odd
 *   columns) so no tile repeats against itself across horizontal or vertical macro-tile seams, while
 *   virtualizing rendering strictly to the visible viewport cells.
 * - **`All` (Full-Screen Frameless Unique Wall)**:
 *   Omits outer frames and echo duplicates, partitioning ONLY the `N` unique books directly across
 *   100% of `(0, 0, viewportWidth, viewportHeight)` with 0px gaps and strict reading-time sizing.
 */
internal object UncroppedPosterCanvasLayout {

    internal data class WeightedEntry(
        val input: UncroppedPosterInput,
        val rank: Int,
        val weight: Double,
        val share: Float,
        val naturalAspect: Float,
    )


    internal const val MIN_SAFE_TILE_ASPECT = 0.58

    internal const val MAX_SAFE_TILE_ASPECT = 0.90

    internal fun computeReadingWeight(seconds: Int, maxSeconds: Int): Double {
        if (maxSeconds <= 0 || seconds <= 0) return 0.22
        val ratio = (seconds.toDouble() / maxSeconds.toDouble()).coerceIn(0.0, 1.0)
        return 0.22 + 0.78 * ratio.pow(0.45)
    }

    fun layout(
        items: List<UncroppedPosterInput>,
        granularity: StatsGranularity,
        viewportWidth: Float,
        viewportHeight: Float,
        @Suppress("UNUSED_PARAMETER") topSafePx: Float = 0f,
        @Suppress("UNUSED_PARAMETER") bottomDockReservePx: Float = 0f,
        @Suppress("UNUSED_PARAMETER") frameMarginHorizontalPx: Float = 0f,
        @Suppress("UNUSED_PARAMETER") frameBottomMarginPx: Float = 0f,
        @Suppress("UNUSED_PARAMETER") gutterPx: Float = 0f,
        includeZeroSecondItems: Boolean = false,
        ambientPoolIds: List<String> = emptyList(),
        layoutMode: com.squartor.reader.model.StatsPosterLayoutMode = com.squartor.reader.model.StatsPosterLayoutMode.topWaterfall,
    ): UncroppedPosterCanvasResult {
        if (viewportWidth <= 1f || viewportHeight <= 1f) {
            return emptyResult(granularity == StatsGranularity.All)
        }
        val filtered = items.filter { it.id.isNotBlank() && (includeZeroSecondItems || it.seconds > 0) }
        val sorted = filtered.sortedWith(compareByDescending<UncroppedPosterInput> { it.seconds }.thenBy { it.id })
        if (sorted.isEmpty()) {
            return emptyResult(granularity == StatsGranularity.All)
        }

        val totalSeconds = sorted.sumOf { it.seconds.coerceAtLeast(0).toLong() }.coerceAtLeast(1L).toDouble()
        val maxSeconds = sorted.first().seconds.coerceAtLeast(0)
        val weighted = sorted.mapIndexed { idx, item ->
            WeightedEntry(
                input = item,
                rank = idx,
                weight = computeReadingWeight(item.seconds, maxSeconds),
                share = (item.seconds.coerceAtLeast(0).toDouble() / totalSeconds).toFloat(),
                naturalAspect = item.aspectRatio.coerceIn(0.56f, 0.92f),
            )
        }
        val prefixWeights = DoubleArray(weighted.size + 1)
        for (i in weighted.indices) {
            prefixWeights[i + 1] = prefixWeights[i] + weighted[i].weight
        }
        val totalWeight = prefixWeights[weighted.size].coerceAtLeast(1e-6)

        // =========================================================================
        // Mode A: `All` -> Frameless Full-Screen Unique Wall (0 duplicates, 100% viewport fill)
        // =========================================================================
        if (granularity == StatsGranularity.All) {
            val vwInt = viewportWidth.roundToInt().coerceAtLeast(1)
            val vhInt = viewportHeight.roundToInt().coerceAtLeast(1)
            val outTiles = ArrayList<UncroppedPosterTile>(weighted.size)
            if (layoutMode == com.squartor.reader.model.StatsPosterLayoutMode.centerFocus && weighted.size >= 5) {
                partitionCenterFocusedAllWall(
                    entries = weighted,
                    vwInt = vwInt,
                    vhInt = vhInt,
                    out = outTiles,
                )
            } else {
                partitionWeightedRect(
                    entries = weighted,
                    prefixWeights = prefixWeights,
                    start = 0,
                    end = weighted.lastIndex,
                    x0 = 0,
                    y0 = 0,
                    x1 = vwInt,
                    y1 = vhInt,
                    out = outTiles,
                )
            }
            return UncroppedPosterCanvasResult(
                tiles = outTiles,
                macroTiles = outTiles,
                macroOriginX = 0f,
                macroOriginY = 0f,
                macroWidth = vwInt.toFloat(),
                macroHeight = vhInt.toFloat(),
                contentMinX = 0f,
                contentMinY = 0f,
                contentMaxX = vwInt.toFloat(),
                contentMaxY = vhInt.toFloat(),
                minPanX = 0f,
                maxPanX = 0f,
                minPanY = 0f,
                maxPanY = 0f,
                isInfiniteMode = false,
                isPanoramicAllMode = true,
                frameLeft = 0f,
                frameTop = 0f,
                frameRight = vwInt.toFloat(),
                frameBottom = vhInt.toFloat(),
                isCenterFocused = layoutMode == com.squartor.reader.model.StatsPosterLayoutMode.centerFocus,
            )
        }

        // =========================================================================
        // Mode B: `Week / Month / Year` -> Uncropped Reading-Time Weighted Core
        // (100% screen-width flush, native aspect ratios preserved!) framed by a
        // Varied-Aspect Manga Panel Infinite 2D Canvas!
        // =========================================================================
        val heroWidthFrac = when (granularity) {
            StatsGranularity.Week -> 0.72f
            StatsGranularity.Month -> 0.56f
            StatsGranularity.Year -> 0.42f
            StatsGranularity.All -> 0.42f
        }
        val isCenterFocus = layoutMode == com.squartor.reader.model.StatsPosterLayoutMode.centerFocus
        val bestMacroTiles: List<UncroppedPosterTile>
        val bestCoreNotchEchoTiles: List<UncroppedPosterTile>
        val bestMacroW: Int
        val bestMacroH: Int
        if (isCenterFocus) {
            val screenMacroW = (((viewportWidth.toDouble() / 2.0).roundToInt().coerceAtLeast(120)) * 2)
            val maxRowCols = when (granularity) {
                StatsGranularity.Week -> 5
                StatsGranularity.Month -> 6
                StatsGranularity.Year -> 7
                StatsGranularity.All -> 6
            }
            val cfResult = buildCenterFocusedCore(
                weighted = weighted,
                targetMacroW = screenMacroW,
                maxRowCols = maxRowCols,
            )
            bestMacroTiles = cfResult.coloredTiles
            bestCoreNotchEchoTiles = cfResult.notchEchoTiles
            bestMacroW = cfResult.macroW
            bestMacroH = cfResult.macroH
        } else {
            val heroShareOfMacroW = estimateHeroWidthShareInCore(weighted).coerceIn(0.35, 1.0)
            val rawMacroW = (viewportWidth.toDouble() * heroWidthFrac.toDouble()) / heroShareOfMacroW
            val resolvedMacroW = ((rawMacroW / 2.0).roundToInt().coerceAtLeast(120)) * 2
            val (coreTiles, coreH) = buildUncroppedWeightedCore(
                weighted = weighted,
                macroW = resolvedMacroW,
            )
            bestMacroTiles = coreTiles
            bestCoreNotchEchoTiles = emptyList()
            bestMacroW = resolvedMacroW
            bestMacroH = coreH
        }

        val resolvedAmbientPool = if (ambientPoolIds.isNotEmpty()) {
            ambientPoolIds.distinct()
        } else {
            weighted.map { it.input.id }
        }
        val echoPatternTiles = buildMangaEchoPatternTiles(
            macroW = bestMacroW,
            macroH = bestMacroH,
            poolIds = resolvedAmbientPool,
        )

        // Position the unique Inner Core (cell 0, 0) cleanly on screen at rest pan=(0, 0):
        val heroInMacro = bestMacroTiles.firstOrNull { it.rank == 0 } ?: bestMacroTiles.firstOrNull()
        val originX = if (isCenterFocus && heroInMacro != null) {
            (viewportWidth * 0.5f - (heroInMacro.x + heroInMacro.width * 0.5f)).roundToInt().toFloat()
        } else if (bestMacroW <= viewportWidth) {
            ((viewportWidth - bestMacroW) * 0.5f).roundToInt().toFloat()
        } else {
            val heroLeft = heroInMacro?.x ?: 0f
            (-heroLeft).roundToInt().toFloat()
        }
        val macroCenterY = if (isCenterFocus && heroInMacro != null) {
            heroInMacro.y + heroInMacro.height * 0.5f
        } else if (heroInMacro != null && bestMacroH > viewportHeight * 0.95f) {
            bestMacroH * 0.38f + (heroInMacro.y + heroInMacro.height * 0.5f) * 0.62f
        } else {
            bestMacroH * 0.5f
        }
        val originY = (viewportHeight * 0.48f - macroCenterY).roundToInt().toFloat()

        // Default initial visible slice around pan=(0, 0) for immediate rendering & luminance queries
        val initialRange = computeVisibleCellRange(
            macroOriginX = originX,
            macroOriginY = originY,
            macroWidth = bestMacroW.toFloat(),
            macroHeight = bestMacroH.toFloat(),
            panX = 0f,
            panY = 0f,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            marginPx = max(viewportWidth * 0.12f, 96f),
        )
        val initialTiles = materializeCells(
            macroTiles = bestMacroTiles,
            macroOriginX = originX,
            macroOriginY = originY,
            macroWidth = bestMacroW.toFloat(),
            macroHeight = bestMacroH.toFloat(),
            range = initialRange,
            echoPatternTiles = echoPatternTiles,
            coreNotchEchoTiles = bestCoreNotchEchoTiles,
            ambientPoolIds = resolvedAmbientPool,
        )

        return UncroppedPosterCanvasResult(
            tiles = initialTiles,
            macroTiles = bestMacroTiles,
            macroOriginX = originX,
            macroOriginY = originY,
            macroWidth = bestMacroW.toFloat(),
            macroHeight = bestMacroH.toFloat(),
            contentMinX = Float.NEGATIVE_INFINITY,
            contentMinY = Float.NEGATIVE_INFINITY,
            contentMaxX = Float.POSITIVE_INFINITY,
            contentMaxY = Float.POSITIVE_INFINITY,
            minPanX = Float.NEGATIVE_INFINITY,
            maxPanX = Float.POSITIVE_INFINITY,
            minPanY = Float.NEGATIVE_INFINITY,
            maxPanY = Float.POSITIVE_INFINITY,
            isInfiniteMode = true,
            isPanoramicAllMode = false,
            frameLeft = 0f,
            frameTop = 0f,
            frameRight = viewportWidth,
            frameBottom = viewportHeight,
            echoPatternTiles = echoPatternTiles,
            coreNotchEchoTiles = bestCoreNotchEchoTiles,
            ambientPoolIds = resolvedAmbientPool,
            isCenterFocused = isCenterFocus,
        )
    }

    fun computeVisibleCellRange(
        macroOriginX: Float,
        macroOriginY: Float,
        macroWidth: Float,
        macroHeight: Float,
        panX: Float,
        panY: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        marginPx: Float = 120f,
    ): InfiniteMacroCellRange {
        val mw = macroWidth.coerceAtLeast(16f)
        val mh = macroHeight.coerceAtLeast(16f)
        val txMin = floor(((-marginPx - panX - macroOriginX) / mw).toDouble()).toInt()
        val txMax = floor(((viewportWidth + marginPx - panX - macroOriginX) / mw).toDouble()).toInt()
        // Include -1/+1 extra vertical cell margin to cover half-brick stagger (+mh / 2) on odd columns
        val tyMin = floor(((-marginPx - panY - macroOriginY) / mh).toDouble()).toInt() - 1
        val tyMax = floor(((viewportHeight + marginPx - panY - macroOriginY) / mh).toDouble()).toInt()
        return InfiniteMacroCellRange(txMin, txMax, tyMin, tyMax)
    }

    /**
     * Materializes visible world-space tiles for the requested macro-tile cell range.
     * - Cell `(0, 0)` emits the Unique Inner Core (`isEcho = false`, tile `id == sourceId`).
     * - Outer cells `(tx, ty) != (0, 0)` emit seamless infinite echoes (`isEcho = true`) with
     *   exact integer-snapped half-brick stagger on odd columns (`brickY = macroH / 2`).
     */

    fun materializeCells(
        macroTiles: List<UncroppedPosterTile>,
        macroOriginX: Float,
        macroOriginY: Float,
        macroWidth: Float,
        macroHeight: Float,
        range: InfiniteMacroCellRange,
        echoPatternTiles: List<UncroppedPosterTile> = emptyList(),
        coreNotchEchoTiles: List<UncroppedPosterTile> = emptyList(),
        ambientPoolIds: List<String> = emptyList(),
    ): List<UncroppedPosterTile> {
        if (macroTiles.isEmpty()) return emptyList()
        val originXInt = macroOriginX.roundToInt()
        val originYInt = macroOriginY.roundToInt()
        val mwInt = macroWidth.roundToInt().coerceAtLeast(16)
        val mhInt = macroHeight.roundToInt().coerceAtLeast(16)
        val halfBrickY = mhInt / 2
        val activeEchoPattern = echoPatternTiles.ifEmpty { macroTiles }
        val poolSize = ambientPoolIds.size

        val cellCount = (range.txMax - range.txMin + 1).coerceAtLeast(0) *
            (range.tyMax - range.tyMin + 1).coerceAtLeast(0)
        val perCellEst = max(macroTiles.size + coreNotchEchoTiles.size, activeEchoPattern.size)
        val out = ArrayList<UncroppedPosterTile>(cellCount * perCellEst)

        for (tx in range.txMin..range.txMax) {
            val brickY = if ((tx and 1) != 0) halfBrickY else 0
            val cellLeft = (originXInt + tx * mwInt).toFloat()
            for (ty in range.tyMin..range.tyMax) {
                val cellTop = (originYInt + ty * mhInt + brickY).toFloat()
                val isCore = tx == 0 && ty == 0
                if (isCore) {
                    for (t in macroTiles) {
                        out.add(
                            t.copy(
                                id = t.sourceId,
                                x = cellLeft + t.x,
                                y = cellTop + t.y,
                                isEcho = false,
                            ),
                        )
                    }
                    if (coreNotchEchoTiles.isNotEmpty()) {
                        val patternCount = activeEchoPattern.size.coerceAtLeast(1)
                        val notchBase = if (poolSize > 0) (patternCount * 3) % poolSize else 0
                        for (idx in coreNotchEchoTiles.indices) {
                            val t = coreNotchEchoTiles[idx]
                            val resolvedSourceId = if (poolSize > 0) {
                                ambientPoolIds[(notchBase + idx) % poolSize]
                            } else {
                                t.sourceId
                            }
                            out.add(
                                t.copy(
                                    id = "core_notch_${idx}_$resolvedSourceId",
                                    sourceId = resolvedSourceId,
                                    x = cellLeft + t.x,
                                    y = cellTop + t.y,
                                    isEcho = true,
                                ),
                            )
                        }
                    }
                } else {
                    val mirrorX = ((tx + ty) and 1) != 0 && echoPatternTiles.isNotEmpty()
                    val mirrorY = (ty and 1) != 0 && echoPatternTiles.isNotEmpty()
                    // Bijective zigzag index on `ty` guarantees `(0, -1)` and `(0, +1)` differ by
                    // exactly `1 * patternCount`, making adjacent echo cells above & below the color
                    // core 100% disjoint for EVERY `poolSize >= 2 * patternCount`.
                    val patternCount = activeEchoPattern.size.coerceAtLeast(1)
                    val tyZigzag = if (ty < 0) (-2 * ty - 1) else (2 * ty)
                    val cellLinearIndex = tyZigzag + tx * 7
                    val baseOffset = if (poolSize > 0) {
                        val raw = (cellLinearIndex * patternCount) % poolSize
                        if (raw < 0) raw + poolSize else raw
                    } else {
                        0
                    }
                    for (idx in activeEchoPattern.indices) {
                        val t = activeEchoPattern[idx]
                        val localX = if (mirrorX) (mwInt.toFloat() - (t.x + t.width)) else t.x
                        val localY = if (mirrorY) (mhInt.toFloat() - (t.y + t.height)) else t.y
                        val resolvedSourceId = if (poolSize > 0) {
                            ambientPoolIds[(baseOffset + idx) % poolSize]
                        } else {
                            t.sourceId
                        }
                        out.add(
                            t.copy(
                                id = "inf_${tx}_${ty}_${idx}_$resolvedSourceId",
                                sourceId = resolvedSourceId,
                                x = cellLeft + localX,
                                y = cellTop + localY,
                                isEcho = true,
                            ),
                        )
                    }
                }
            }
        }
        return out
    }

    /**
     * Computes the default resting camera `(panX, panY, zoom)` so the core timed cluster
     * (macro cell `(0, 0)`) spans strictly `1.00 * viewportWidth` flush with the left (`x = 0`)
     * and right (`x = viewportWidth`) screen edges — zero horizontal cropping and zero manual
     * pinch-to-fit needed across Week / Month / Year (By-Book, By-Series, & Series drill-down):
     * - `All` panoramic mode returns identity `(0f, 0f, 1f)` (already fills `100% × 100%` of viewport).
     * - Infinite modes return `zoom = viewportWidth / macroWidth`, `panX = -macroOriginX * zoom`,
     *   and `panY` centering the core cluster vertically around `opticalCenterY` (clamped cleanly
     *   so vertical edges stay inside the viewport whenever `coreScreenH <= viewportHeight`).
     */

    fun computeFitWidthRestingCamera(
        layout: UncroppedPosterCanvasResult,
        viewportWidth: Float,
        viewportHeight: Float,
        opticalCenterY: Float = viewportHeight * 0.48f,
        topSafePx: Float = 0f,
    ): RestingWallCamera {
        if (!layout.isInfiniteMode ||
            viewportWidth <= 1f ||
            viewportHeight <= 1f ||
            layout.macroWidth <= 1f ||
            layout.macroHeight <= 1f
        ) {
            return RestingWallCamera(panX = 0f, panY = 0f, zoom = 1f)
        }
        val fitZoom = (viewportWidth / layout.macroWidth).coerceIn(0.12f, 4.0f)
        val panX = -layout.macroOriginX * fitZoom
        if (layout.isCenterFocused) {
            val hero = layout.macroTiles.firstOrNull { it.rank == 0 } ?: layout.macroTiles.firstOrNull()
            if (hero != null) {
                val heroWorldCenterY = layout.macroOriginY + hero.y + hero.height * 0.5f
                val panY = opticalCenterY - heroWorldCenterY * fitZoom
                return RestingWallCamera(panX = panX, panY = panY, zoom = fitZoom)
            }
        }
        val coreScreenH = layout.macroHeight * fitZoom
        val centeredTop = opticalCenterY - coreScreenH * 0.5f
        val desiredCoreTop = if (coreScreenH <= viewportHeight) {
            centeredTop.coerceIn(0f, (viewportHeight - coreScreenH).coerceAtLeast(0f))
        } else {
            val maxTop = topSafePx.coerceIn(0f, viewportHeight * 0.14f)
            centeredTop.coerceIn(viewportHeight - coreScreenH, maxTop)
        }
        val panY = desiredCoreTop - layout.macroOriginY * fitZoom
        return RestingWallCamera(panX = panX, panY = panY, zoom = fitZoom)
    }

    /**
     * Convenience helper for rendering / testing: returns the exact visible tiles at `(panX, panY)`.
     */

    fun visibleTilesAt(
        result: UncroppedPosterCanvasResult,
        panX: Float,
        panY: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        marginPx: Float = 120f,
    ): List<UncroppedPosterTile> {
        if (!result.isInfiniteMode) return result.tiles
        val range = computeVisibleCellRange(
            macroOriginX = result.macroOriginX,
            macroOriginY = result.macroOriginY,
            macroWidth = result.macroWidth,
            macroHeight = result.macroHeight,
            panX = panX,
            panY = panY,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            marginPx = marginPx,
        )
        return materializeCells(
            macroTiles = result.macroTiles,
            macroOriginX = result.macroOriginX,
            macroOriginY = result.macroOriginY,
            macroWidth = result.macroWidth,
            macroHeight = result.macroHeight,
            range = range,
            echoPatternTiles = result.echoPatternTiles,
            coreNotchEchoTiles = result.coreNotchEchoTiles,
            ambientPoolIds = result.ambientPoolIds,
        )
    }

    /**
     * Optimal Aspect-Balanced Weighted Binary Partitioning.
     * Splits integer rect `[x0..x1] × [y0..y1]` recursively with exact shared integer cut lines
     * so 0.00px gaps, 0 overlaps, 100.00% area coverage, and strict weight-proportional areas hold.
     */

    fun computeViewportZoneLuminance(
        tiles: List<UncroppedPosterTile>,
        panX: Float,
        panY: Float,
        zoneLeft: Float,
        zoneTop: Float,
        zoneRight: Float,
        zoneBottom: Float,
        canvasBaseLuminance: Float,
        tileLuminanceLookup: (sourceId: String, u0: Float, v0: Float, u1: Float, v1: Float) -> Float,
        zoom: Float = 1f,
    ): Float {
        val zoneW = (zoneRight - zoneLeft).coerceAtLeast(1f)
        val zoneH = (zoneBottom - zoneTop).coerceAtLeast(1f)
        val zoneArea = zoneW * zoneH
        val safeZ = zoom.coerceAtLeast(0.1f)
        var coveredArea = 0f
        var lumSum = 0f

        for (tile in tiles) {
            val tx0 = tile.x * safeZ + panX
            val ty0 = tile.y * safeZ + panY
            val tw = (tile.width * safeZ).coerceAtLeast(1f)
            val th = (tile.height * safeZ).coerceAtLeast(1f)
            val tx1 = tx0 + tw
            val ty1 = ty0 + th

            val ix0 = max(tx0, zoneLeft)
            val iy0 = max(ty0, zoneTop)
            val ix1 = min(tx1, zoneRight)
            val iy1 = min(ty1, zoneBottom)
            val iw = ix1 - ix0
            val ih = iy1 - iy0
            if (iw <= 0.5f || ih <= 0.5f) continue

            val area = iw * ih
            val u0 = ((ix0 - tx0) / tw).coerceIn(0f, 1f)
            val v0 = ((iy0 - ty0) / th).coerceIn(0f, 1f)
            val u1 = ((ix1 - tx0) / tw).coerceIn(u0, 1f)
            val v1 = ((iy1 - ty0) / th).coerceIn(v0, 1f)

            val tileLum = tileLuminanceLookup(tile.sourceId, u0, v0, u1, v1).coerceIn(0f, 1f)
            coveredArea += area
            lumSum += area * tileLum
        }

        val uncovered = (zoneArea - coveredArea).coerceAtLeast(0f)
        val totalArea = max(zoneArea, coveredArea)
        return ((lumSum + uncovered * canvasBaseLuminance) / totalArea).coerceIn(0f, 1f)
    }
}
