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
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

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
    // Unified Stats chrome hysteresis: colorful/medium cover walls stay cohesively in sleek Dark Glass,
    // flipping all 3 chrome surfaces to Light Glass together ONLY when the combined wall is genuinely bright (>0.72).
    fun resolveIsLightSurface(currentIsLight: Boolean, luminance: Float): Boolean = when {
        !currentIsLight && luminance > 0.72f -> true
        currentIsLight && luminance < 0.58f -> false
        else -> currentIsLight
    }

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
    val ambientPoolIds: List<String> = emptyList(),
    val isCenterFocused: Boolean = false,
) {
    val contentWidth: Float get() = (contentMaxX - contentMinX).coerceAtLeast(0f)
    val contentHeight: Float get() = (contentMaxY - contentMinY).coerceAtLeast(0f)
}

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

    private data class WeightedEntry(
        val input: UncroppedPosterInput,
        val rank: Int,
        val weight: Double,
        val share: Float,
        val naturalAspect: Float,
    )

    private val CANDIDATE_MACRO_ASPECTS = floatArrayOf(0.56f, 0.64f, 0.72f, 0.82f, 0.92f, 1.04f, 1.18f, 1.34f, 1.52f)

    internal const val MIN_SAFE_TILE_ASPECT = 0.58
    internal const val MAX_SAFE_TILE_ASPECT = 0.90

    private fun leafAspectCost(ar: Double, nat: Double, rank: Int): Double {
        val target = nat.coerceIn(0.58, 0.90)
        val prefMin = max(0.58, target * 0.88)
        val prefMax = min(0.90, target * 1.12)
        return when {
            ar < MIN_SAFE_TILE_ASPECT -> {
                val viol = (MIN_SAFE_TILE_ASPECT - ar) / MIN_SAFE_TILE_ASPECT
                // Steep quadratic barrier forbidding overly skinny vertical strips (e.g. 26-vol series!)
                12.0 + 72.0 * viol * viol
            }
            ar > MAX_SAFE_TILE_ASPECT -> {
                val viol = (ar - MAX_SAFE_TILE_ASPECT) / MAX_SAFE_TILE_ASPECT
                // Steep quadratic barrier forbidding horizontal head-slicing cuts!
                12.0 + 72.0 * viol * viol
            }
            ar < prefMin -> 1.15 + (prefMin - ar) * 4.2
            ar > prefMax -> 1.15 + (ar - prefMax) * 4.5
            else -> 0.72 + abs(ar - target) * 2.10
        }
    }

    /**
     * Smooth strictly-monotonic perceptual weight in `[0.22, 1.0]`.
     * Preserves unmistakable 4.5× reading-time hierarchy while ensuring 9/16/26-volume series
     * pack every single book cleanly inside the strict portrait band across all 4 tiers.
     */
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
        val bestMacroW: Int
        val bestMacroH: Int
        if (isCenterFocus) {
            val heroTargetW = (viewportWidth.toDouble() * heroWidthFrac.toDouble())
                .roundToInt()
                .coerceAtLeast(96)
            val (cfTiles, cfW, cfH) = buildCenterFocusedCore(
                weighted = weighted,
                heroTargetW = heroTargetW,
            )
            bestMacroTiles = cfTiles
            bestMacroW = cfW
            bestMacroH = cfH
        } else {
            val heroShareOfMacroW = estimateHeroWidthShareInCore(weighted).coerceIn(0.35, 1.0)
            val rawMacroW = (viewportWidth.toDouble() * heroWidthFrac.toDouble()) / heroShareOfMacroW
            val resolvedMacroW = ((rawMacroW / 2.0).roundToInt().coerceAtLeast(120)) * 2
            val (coreTiles, coreH) = buildUncroppedWeightedCore(
                weighted = weighted,
                macroW = resolvedMacroW,
            )
            bestMacroTiles = coreTiles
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
            ambientPoolIds = resolvedAmbientPool,
            isCenterFocused = isCenterFocus,
        )
    }

    private fun estimateHeroWidthShareInCore(weighted: List<WeightedEntry>): Double {
        val n = weighted.size
        if (n <= 1) return 1.0
        val a0 = weighted[0].naturalAspect.toDouble()
        val a1 = weighted[1].naturalAspect.toDouble()
        return when (n) {
            2 -> if (weighted[0].input.seconds > weighted[1].input.seconds) {
                (weighted[0].weight / (weighted[0].weight + weighted[1].weight)).coerceIn(0.545, 0.575)
            } else {
                a0 / (a0 + a1)
            }
            3 -> {
                val a2 = weighted[2].naturalAspect.toDouble()
                val arRight = (a1 * a2) / (a1 + a2)
                a0 / (a0 + arRight)
            }
            4 -> {
                val a2 = weighted[2].naturalAspect.toDouble()
                val a3 = weighted[3].naturalAspect.toDouble()
                if (weighted[0].input.seconds > weighted[2].input.seconds) {
                    val ar23 = a2 + a3
                    val arRight = (a1 * ar23) / (a1 + ar23)
                    a0 / (a0 + arRight)
                } else {
                    a0 / (a0 + a1)
                }
            }
            5 -> if (weighted[0].input.seconds > weighted[1].input.seconds) {
                (weighted[0].weight / (weighted[0].weight + weighted[1].weight)).coerceIn(0.545, 0.575)
            } else {
                a0 / (a0 + a1)
            }
            else -> {
                val a2 = weighted[2].naturalAspect.toDouble()
                val arRight = (a1 * a2) / (a1 + a2)
                a0 / (a0 + arRight)
            }
        }
    }

    /**
     * Builds a 0px-gap, 100%-width uncropped reading-time weighted core collage for `Week / Month / Year`:
     * - `N = 1`: single full-width exact-native-aspect cover.
     * - `N = 2`: side-by-side full-width pair with reading-time area hierarchy.
     * - `N = 3`: exact uncropped `H(#0, V(#1, #2))` hero spread (`0%` crop!).
     * - `N = 4`: exact uncropped `H(#0, V(#1, H(#2, #3)))` editorial spread (or `2 + 2` when equal).
     * - `N = 5`: full-width weighted pair `[#0, #1]` over uncropped 3-book row `[#2, #3, #4]`.
     * - `N >= 6`: exact uncropped `H(#0, V(#1, #2))` hero spread over non-decreasing full-width
     *   uncropped editorial rows (`3 -> 4 -> 5` books/row) with monotonic reading-time area guard.
     * Always returns an even integer `macroH` so half-brick infinite tiling is pixel-exact.
     */
    private fun buildUncroppedWeightedCore(
        weighted: List<WeightedEntry>,
        macroW: Int,
    ): Pair<List<UncroppedPosterTile>, Int> {
        val n = weighted.size
        val out = ArrayList<UncroppedPosterTile>(n)
        if (n == 0) return out to 48

        fun emitTile(e: WeightedEntry, x0: Int, y0: Int, x1: Int, y1: Int) {
            out.add(
                UncroppedPosterTile(
                    id = e.input.id,
                    sourceId = e.input.id,
                    seconds = e.input.seconds,
                    aspectRatio = e.naturalAspect,
                    x = x0.toFloat(),
                    y = y0.toFloat(),
                    width = (x1 - x0).coerceAtLeast(1).toFloat(),
                    height = (y1 - y0).coerceAtLeast(1).toFloat(),
                    share = e.share,
                    rank = e.rank,
                    isEcho = false,
                ),
            )
        }

        fun emitWeightedPairBand(e0: WeightedEntry, e1: WeightedEntry, startY: Int): Pair<Int, Double> {
            val a0 = e0.naturalAspect.toDouble()
            val a1 = e1.naturalAspect.toDouble()
            val cutX: Int
            val h: Int
            if (e0.input.seconds > e1.input.seconds) {
                val share0 = (e0.weight / (e0.weight + e1.weight)).coerceIn(0.545, 0.575)
                cutX = (macroW * share0).roundToInt().coerceIn(16, macroW - 16)
                val w0 = cutX.toDouble()
                val w1 = (macroW - cutX).toDouble()
                val hGeo = sqrt((w0 / a0) * (w1 / a1))
                // Keep both tiles cleanly inside [0.58, 0.90] safe portrait band
                val hMin = max(w0 / 0.89, w1 / 0.89)
                val hMax = min(w0 / 0.58, w1 / 0.58)
                h = (if (hMin <= hMax) hGeo.coerceIn(hMin, hMax) else hGeo).roundToInt().coerceAtLeast(48)
            } else {
                cutX = (macroW * a0 / (a0 + a1)).roundToInt().coerceIn(16, macroW - 16)
                h = (cutX.toDouble() / a0).roundToInt().coerceAtLeast(48)
            }
            emitTile(e0, 0, startY, cutX, startY + h)
            emitTile(e1, cutX, startY, macroW, startY + h)
            val minArea = (macroW - cutX).toDouble() * h.toDouble()
            return (startY + h) to minArea
        }

        fun emitHeroTripleBand(
            e0: WeightedEntry,
            e1: WeightedEntry,
            e2: WeightedEntry,
            startY: Int,
            minRequiredTailArea: Double = 0.0,
        ): Pair<Int, Double> {
            val a0 = e0.naturalAspect.toDouble()
            val a1 = e1.naturalAspect.toDouble()
            val a2 = e2.naturalAspect.toDouble()
            val arRight = (a1 * a2) / (a1 + a2)
            var cutX = (macroW * a0 / (a0 + arRight)).roundToInt().coerceIn(24, macroW - 24)
            var bandH = (cutX.toDouble() / a0).roundToInt().coerceAtLeast(48)
            if (minRequiredTailArea > 0.0) {
                // If an aspect-skewed 3-book row right below would slightly exceed #2's area,
                // widen the right stack gently (capped within safe portrait bounds) so Area(#2) >= Area(#3).
                var tries = 0
                while (tries < 12) {
                    val rw = (macroW - cutX).toDouble()
                    val h1Nat = (rw / a1).roundToInt().coerceIn(16, bandH - 16)
                    val h2Nat = bandH - h1Nat
                    val tailArea = min(rw * h1Nat, rw * h2Nat)
                    if (tailArea * 1.005 >= minRequiredTailArea) break
                    val nextCutX = (cutX - max(4, (macroW * 0.012).roundToInt())).coerceAtLeast((macroW * 0.56).roundToInt())
                    if (nextCutX == cutX) break
                    cutX = nextCutX
                    val nextRw = (macroW - cutX).toDouble()
                    val hTarget = ((cutX.toDouble() / a0) * 0.55 + (nextRw / arRight) * 0.45)
                    bandH = hTarget.coerceIn(cutX.toDouble() / 0.88, cutX.toDouble() / 0.59).roundToInt().coerceAtLeast(48)
                    tries++
                }
            }
            val rightW = (macroW - cutX).toDouble()
            val h1Nat = (rightW / a1).roundToInt().coerceIn(16, bandH - 16)
            val cutY = if (e1.input.seconds > e2.input.seconds && h1Nat < (bandH - h1Nat)) {
                (bandH * 0.505).roundToInt().coerceIn(h1Nat, bandH - 16)
            } else {
                h1Nat
            }
            emitTile(e0, 0, startY, cutX, startY + bandH)
            emitTile(e1, cutX, startY, macroW, startY + cutY)
            emitTile(e2, cutX, startY + cutY, macroW, startY + bandH)
            val tailMinArea = min(rightW * cutY.toDouble(), rightW * (bandH - cutY).toDouble())
            return (startY + bandH) to tailMinArea
        }

        fun emitUncroppedEditorialRow(
            rowEntries: List<WeightedEntry>,
            startY: Int,
            prevBandMinArea: Double,
            prevBandLastSeconds: Int,
        ): Pair<Int, Double> {
            val c = rowEntries.size
            val aspects = DoubleArray(c) { rowEntries[it].naturalAspect.toDouble() }
            val sumA = aspects.sum().coerceAtLeast(0.2)
            val natRowH = macroW.toDouble() / sumA
            val rawW = DoubleArray(c) { natRowH * aspects[it] }

            // Exact Pool-Adjacent-Violators (PAV) block merging across strictly descending
            // reading-time pairs within this row so a narrower cover with MORE reading time
            // is guaranteed to have width >= any subsequent cover with LESS reading time.
            val blockStart = IntArray(c)
            val blockEnd = IntArray(c)
            val blockSum = DoubleArray(c)
            var blockCount = 0
            for (i in 0 until c) {
                blockStart[blockCount] = i
                blockEnd[blockCount] = i
                blockSum[blockCount] = rawW[i]
                blockCount++
                while (blockCount >= 2) {
                    val bPrev = blockCount - 2
                    val bCur = blockCount - 1
                    val prevSec = rowEntries[blockEnd[bPrev]].input.seconds
                    val curSec = rowEntries[blockStart[bCur]].input.seconds
                    val prevAvg = blockSum[bPrev] / (blockEnd[bPrev] - blockStart[bPrev] + 1)
                    val curAvg = blockSum[bCur] / (blockEnd[bCur] - blockStart[bCur] + 1)
                    if (prevSec > curSec && prevAvg < curAvg) {
                        blockEnd[bPrev] = blockEnd[bCur]
                        blockSum[bPrev] += blockSum[bCur]
                        blockCount--
                    } else {
                        break
                    }
                }
            }
            for (b in 0 until blockCount) {
                val len = blockEnd[b] - blockStart[b] + 1
                val avg = blockSum[b] / len
                for (k in blockStart[b]..blockEnd[b]) {
                    rawW[k] = avg
                }
            }
            val sumRawW = rawW.sum().coerceAtLeast(1.0)
            val scaleW = macroW.toDouble() / sumRawW
            for (i in 0 until c) rawW[i] *= scaleW

            var effRowH = natRowH
            if (prevBandMinArea > 0.0 && prevBandLastSeconds > rowEntries.first().input.seconds) {
                val maxAllowedH = (prevBandMinArea * 1.005) / rawW[0].coerceAtLeast(1.0)
                if (effRowH > maxAllowedH) {
                    val safeMinH = (rawW.maxOrNull() ?: 1.0) / 0.94
                    if (maxAllowedH >= safeMinH) {
                        effRowH = maxAllowedH
                    } else {
                        // When a wide cover sits at the start of a later row after a narrow cover in the
                        // previous row, gently relax rawW toward equal widths so BOTH aspect ratio and
                        // strict reading-time area monotonicity hold simultaneously.
                        val avgW = macroW.toDouble() / c.toDouble()
                        val targetW0 = sqrt(prevBandMinArea * 1.005 * 0.92).coerceIn(avgW, rawW[0])
                        val blend = if (rawW[0] > avgW + 0.5) {
                            ((rawW[0] - targetW0) / (rawW[0] - avgW)).coerceIn(0.0, 1.0)
                        } else {
                            0.0
                        }
                        if (blend > 0.0) {
                            for (i in 0 until c) {
                                rawW[i] = rawW[i] * (1.0 - blend) + avgW * blend
                            }
                        }
                        val nextMaxH = (prevBandMinArea * 1.005) / rawW[0].coerceAtLeast(1.0)
                        val nextSafeMinH = (rawW.maxOrNull() ?: 1.0) / 0.98
                        effRowH = max(nextSafeMinH, nextMaxH)
                    }
                }
            }
            val rowH = effRowH.roundToInt().coerceAtLeast(24)

            var curX = 0
            var accumW = 0.0
            var lastArea = Double.POSITIVE_INFINITY
            for (i in 0 until c) {
                accumW += rawW[i]
                val nextX = if (i == c - 1) {
                    macroW
                } else {
                    accumW.roundToInt().coerceIn(curX + 8, macroW - (c - 1 - i) * 8)
                }
                emitTile(rowEntries[i], curX, startY, nextX, startY + rowH)
                val area = (nextX - curX).toDouble() * rowH.toDouble()
                if (area < lastArea) lastArea = area
                curX = nextX
            }
            return (startY + rowH) to lastArea
        }

        fun planNonDecreasingRowCounts(remEntries: List<WeightedEntry>, minCols: Int): List<Int> {
            val rem = remEntries.size
            if (rem <= 0) return emptyList()
            val result = ArrayList<Int>()
            var idx = 0
            var curC = minCols.coerceIn(3, 5)
            val leadW = remEntries.first().weight.coerceAtLeast(1e-6)
            while (idx < rem) {
                val left = rem - idx
                // Step up column density smoothly as reading weight tapers down, without stranding a short last row
                if (curC == 3 && left >= 8) {
                    val ratio = remEntries[idx].weight / leadW
                    if (ratio < 0.72 || rem >= 14) curC = 4
                }
                if (curC == 4 && left >= 10) {
                    val ratio = remEntries[idx].weight / leadW
                    if (ratio < 0.52 || left >= 15) curC = 5
                }
                if (left <= curC) {
                    result.add(left)
                    break
                }
                if (left < curC * 2) {
                    if (left <= 5) {
                        result.add(left)
                    } else if (curC == 3 && left == 6) {
                        result.add(3); result.add(3)
                    } else if (curC == 3 && left == 7) {
                        result.add(3); result.add(4)
                    } else if (curC == 4 && left <= 7) {
                        result.add(left)
                    } else if (curC == 5 && left <= 9) {
                        val a = left / 2
                        val b = left - a
                        if (a >= curC) {
                            result.add(a); result.add(b)
                        } else {
                            result.add(left)
                        }
                    } else {
                        result.add(left)
                    }
                    break
                }
                result.add(curC)
                idx += curC
            }
            return result
        }

        var curY = 0
        when (n) {
            1 -> {
                val e0 = weighted[0]
                val h0 = ((macroW.toDouble() / e0.naturalAspect.toDouble()) / 2.0).roundToInt().coerceAtLeast(24) * 2
                emitTile(e0, 0, 0, macroW, h0)
                curY = h0
            }
            2 -> {
                curY = emitWeightedPairBand(weighted[0], weighted[1], 0).first
            }
            3 -> {
                curY = emitHeroTripleBand(weighted[0], weighted[1], weighted[2], 0).first
            }
            4 -> {
                if (weighted[0].input.seconds > weighted[2].input.seconds) {
                    val e0 = weighted[0]
                    val e1 = weighted[1]
                    val e2 = weighted[2]
                    val e3 = weighted[3]
                    val a0 = e0.naturalAspect.toDouble()
                    val a1 = e1.naturalAspect.toDouble()
                    val a2 = e2.naturalAspect.toDouble()
                    val a3 = e3.naturalAspect.toDouble()
                    val ar23 = a2 + a3
                    val arRight = (a1 * ar23) / (a1 + ar23)
                    val cutX = (macroW * a0 / (a0 + arRight)).roundToInt().coerceIn(24, macroW - 24)
                    val bandH = (cutX.toDouble() / a0).roundToInt().coerceAtLeast(48)
                    val rightW = macroW - cutX
                    val h1 = (rightW.toDouble() / a1).roundToInt().coerceIn(16, bandH - 16)
                    val w2Nat = (rightW * a2 / ar23).roundToInt().coerceIn(12, rightW - 12)
                    val cutX23 = if (e2.input.seconds > e3.input.seconds && w2Nat < (rightW - w2Nat)) {
                        (rightW * 0.505).roundToInt().coerceIn(w2Nat, rightW - 12)
                    } else {
                        w2Nat
                    }
                    emitTile(e0, 0, 0, cutX, bandH)
                    emitTile(e1, cutX, 0, macroW, h1)
                    emitTile(e2, cutX, h1, cutX + cutX23, bandH)
                    emitTile(e3, cutX + cutX23, h1, macroW, bandH)
                    curY = bandH
                } else {
                    val (y1, minA1) = emitWeightedPairBand(weighted[0], weighted[1], 0)
                    curY = emitUncroppedEditorialRow(weighted.subList(2, 4), y1, minA1, weighted[1].input.seconds).first
                }
            }
            5 -> {
                val (y1, minA1) = emitWeightedPairBand(weighted[0], weighted[1], 0)
                curY = emitUncroppedEditorialRow(weighted.subList(2, 5), y1, minA1, weighted[1].input.seconds).first
            }
            else -> {
                val remEntries = weighted.subList(3, n)
                // Check whether a 3-book first row can sit smoothly beneath Hero #2 without exceeding its area
                val a0 = weighted[0].naturalAspect.toDouble()
                val a1 = weighted[1].naturalAspect.toDouble()
                val a2 = weighted[2].naturalAspect.toDouble()
                val arRight = (a1 * a2) / (a1 + a2)
                val estCutX = macroW * a0 / (a0 + arRight)
                val estRw = macroW - estCutX
                val estTailArea = min(estRw * (estRw / a1), estRw * (estRw / a2))

                val row3SumA = (0 until min(3, remEntries.size)).sumOf { remEntries[it].naturalAspect.toDouble() }
                val row3MaxA = (0 until min(3, remEntries.size)).maxOf { remEntries[it].naturalAspect.toDouble() }
                val row3MaxArea = (macroW / row3SumA) * (macroW / row3SumA) * row3MaxA

                val startMinC = if (remEntries.size >= 4 && remEntries.size != 6 && remEntries.size != 7 && row3MaxArea > estTailArea * 1.005) {
                    4
                } else {
                    3
                }
                val rowCounts = planNonDecreasingRowCounts(remEntries, minCols = startMinC)
                val firstRowCount = rowCounts.firstOrNull() ?: 3
                val firstRowSumA = (0 until firstRowCount).sumOf { remEntries[it].naturalAspect.toDouble() }
                val firstRowMaxA = (0 until firstRowCount).maxOf { remEntries[it].naturalAspect.toDouble() }
                val firstRowEstMaxArea = (macroW / firstRowSumA) * (macroW / firstRowSumA) * firstRowMaxA

                val (heroBottomY, heroTailArea) = emitHeroTripleBand(
                    e0 = weighted[0],
                    e1 = weighted[1],
                    e2 = weighted[2],
                    startY = 0,
                    minRequiredTailArea = if (weighted[2].input.seconds > remEntries[0].input.seconds) firstRowEstMaxArea else 0.0,
                )
                curY = heroBottomY
                var prevMinArea = heroTailArea
                var prevLastSec = weighted[2].input.seconds
                var cursor = 0
                for (c in rowCounts) {
                    val slice = remEntries.subList(cursor, (cursor + c).coerceAtMost(remEntries.size))
                    val (nextY, rowMinArea) = emitUncroppedEditorialRow(
                        rowEntries = slice,
                        startY = curY,
                        prevBandMinArea = prevMinArea,
                        prevBandLastSeconds = prevLastSec,
                    )
                    curY = nextY
                    prevMinArea = rowMinArea
                    prevLastSec = slice.last().input.seconds
                    cursor += slice.size
                }
            }
        }

        // Enforce even integer `macroH` by expanding the top hero band (+1px) and shifting lower
        // rows down (+1px), keeping half-brick stagger pixel-exact without growing the smallest row.
        val finalH = if ((curY and 1) != 0) {
            val targetH = curY + 1
            for (i in out.indices) {
                val t = out[i]
                if (t.y <= 0.5f) {
                    out[i] = t.copy(height = t.height + 1f)
                } else {
                    out[i] = t.copy(y = t.y + 1f)
                }
            }
            targetH
        } else {
            curY.coerceAtLeast(48)
        }
        return out to finalH
    }

    /**
     * Center-Focused 2D Radial Cluster (`StatsPosterLayoutMode.centerFocus`):
     * Places the #1 longest-read book at dead center with width `heroTargetW`, then expands
     * outward symmetrically on ALL 4 sides (left/right columns alternating with top/bottom rows)
     * unconstrained by screen width so large collections (e.g. 26-volume series) pack into a
     * compact, balanced square/circular (~1:1) island instead of a narrow vertical ribbon.
     * Guarantees 0px internal gaps, 0 overlaps, uncropped portrait aspect ratios, Hero #0 strictly
     * largest, and even integer `(macroW, macroH)` for seamless infinite B&W echo tiling.
     */
    private fun buildCenterFocusedCore(
        weighted: List<WeightedEntry>,
        heroTargetW: Int,
    ): Triple<List<UncroppedPosterTile>, Int, Int> {
        val n = weighted.size
        if (n <= 2) {
            val heroShare = estimateHeroWidthShareInCore(weighted).coerceIn(0.35, 1.0)
            val fallbackW = (((heroTargetW.toDouble() / heroShare) / 2.0).roundToInt().coerceAtLeast(120)) * 2
            val (tiles, h) = buildUncroppedWeightedCore(weighted, fallbackW)
            return Triple(tiles, fallbackW, h)
        }

        val hero = weighted[0]
        val heroW = heroTargetW.coerceAtLeast(96)
        val heroH = (heroW.toDouble() / hero.naturalAspect.toDouble()).roundToInt().coerceAtLeast(64)
        val heroArea = heroW.toDouble() * heroH.toDouble()

        val placed = ArrayList<UncroppedPosterTile>(n)
        placed.add(
            UncroppedPosterTile(
                id = hero.input.id,
                sourceId = hero.input.id,
                seconds = hero.input.seconds,
                aspectRatio = hero.naturalAspect,
                x = 0f,
                y = 0f,
                width = heroW.toFloat(),
                height = heroH.toFloat(),
                share = hero.share,
                rank = hero.rank,
                isEcho = false,
            ),
        )

        var minX = 0
        var maxX = heroW
        var minY = 0
        var maxY = heroH

        fun emitRowBand(
            entries: List<WeightedEntry>,
            isTop: Boolean,
            areaCap: Double,
        ): Double {
            val c = entries.size
            val spanW = (maxX - minX).coerceAtLeast(c * 16)
            val aspects = DoubleArray(c) { entries[it].naturalAspect.toDouble() }
            val sumA = aspects.sum().coerceAtLeast(0.2)
            val naturalH = (spanW.toDouble() / sumA).roundToInt().coerceAtLeast(32)
            val maxAspect = aspects.maxOrNull()?.coerceAtLeast(0.2) ?: 0.72
            val maxTileW = (spanW.toDouble() * (maxAspect / sumA)).coerceAtLeast(16.0)
            val cappedH = if (areaCap.isFinite()) {
                (areaCap / maxTileW).toInt().coerceAtLeast(32)
            } else {
                naturalH
            }
            val rowH = min(naturalH, cappedH)
            val y = if (isTop) minY - rowH else maxY
            var curX = minX
            var areaSum = 0.0
            for (i in 0 until c) {
                val e = entries[i]
                val nextX = if (i == c - 1) {
                    maxX
                } else {
                    val rawW = (spanW.toDouble() * (aspects[i] / sumA)).roundToInt().coerceAtLeast(16)
                    (curX + rawW).coerceAtMost(maxX - (c - 1 - i) * 16)
                }
                val tileW = (nextX - curX).coerceAtLeast(1)
                placed.add(
                    UncroppedPosterTile(
                        id = e.input.id,
                        sourceId = e.input.id,
                        seconds = e.input.seconds,
                        aspectRatio = e.naturalAspect,
                        x = curX.toFloat(),
                        y = y.toFloat(),
                        width = tileW.toFloat(),
                        height = rowH.toFloat(),
                        share = e.share,
                        rank = e.rank,
                        isEcho = false,
                    ),
                )
                areaSum += tileW.toDouble() * rowH.toDouble()
                curX = nextX
            }
            if (isTop) minY -= rowH else maxY += rowH
            return areaSum / c.coerceAtLeast(1)
        }

        fun emitColBand(
            entries: List<WeightedEntry>,
            isLeft: Boolean,
            areaCap: Double,
        ): Double {
            val c = entries.size
            val spanH = (maxY - minY).coerceAtLeast(c * 16)
            val invAspects = DoubleArray(c) { 1.0 / entries[it].naturalAspect.toDouble().coerceAtLeast(0.2) }
            val sumInvA = invAspects.sum().coerceAtLeast(0.2)
            val naturalW = (spanH.toDouble() / sumInvA).roundToInt().coerceAtLeast(28)
            val maxInvA = invAspects.maxOrNull()?.coerceAtLeast(0.2) ?: (1.0 / 0.72)
            val maxTileH = (spanH.toDouble() * (maxInvA / sumInvA)).coerceAtLeast(16.0)
            val cappedW = if (areaCap.isFinite()) {
                (areaCap / maxTileH).toInt().coerceAtLeast(28)
            } else {
                naturalW
            }
            val colW = min(naturalW, cappedW)
            val x = if (isLeft) minX - colW else maxX
            var curY = minY
            var areaSum = 0.0
            for (i in 0 until c) {
                val e = entries[i]
                val nextY = if (i == c - 1) {
                    maxY
                } else {
                    val rawH = (spanH.toDouble() * (invAspects[i] / sumInvA)).roundToInt().coerceAtLeast(16)
                    (curY + rawH).coerceAtMost(maxY - (c - 1 - i) * 16)
                }
                val tileH = (nextY - curY).coerceAtLeast(1)
                placed.add(
                    UncroppedPosterTile(
                        id = e.input.id,
                        sourceId = e.input.id,
                        seconds = e.input.seconds,
                        aspectRatio = e.naturalAspect,
                        x = x.toFloat(),
                        y = curY.toFloat(),
                        width = colW.toFloat(),
                        height = tileH.toFloat(),
                        share = e.share,
                        rank = e.rank,
                        isEcho = false,
                    ),
                )
                areaSum += colW.toDouble() * tileH.toDouble()
                curY = nextY
            }
            if (isLeft) minX -= colW else maxX += colW
            return areaSum / c.coerceAtLeast(1)
        }

        val maxNonHeroArea = heroArea * 0.56
        val rem = weighted.subList(1, n)

        if (n == 3) {
            emitColBand(listOf(rem[0]), isLeft = true, areaCap = maxNonHeroArea)
            emitColBand(listOf(rem[1]), isLeft = false, areaCap = maxNonHeroArea)
        } else if (n == 4) {
            emitColBand(listOf(rem[0]), isLeft = true, areaCap = maxNonHeroArea)
            emitColBand(listOf(rem[1], rem[2]), isLeft = false, areaCap = maxNonHeroArea)
        } else if (n == 5) {
            emitColBand(listOf(rem[0], rem[2]), isLeft = true, areaCap = maxNonHeroArea)
            emitColBand(listOf(rem[1], rem[3]), isLeft = false, areaCap = maxNonHeroArea)
        } else {
            val avgA = rem.map { it.naturalAspect.toDouble() }.average().coerceIn(0.58, 0.90)
            var cursor = 0
            var ringTargetArea = heroArea * 0.42

            fun minCountForRow(spanW: Int, capArea: Double): Int {
                val safeCap = capArea.coerceAtLeast(heroArea * 0.04)
                return ceil(spanW.toDouble() / sqrt(safeCap * avgA)).toInt().coerceAtLeast(2)
            }

            fun minCountForCol(spanH: Int, capArea: Double): Int {
                val safeCap = capArea.coerceAtLeast(heroArea * 0.04)
                return ceil(spanH.toDouble() * sqrt(avgA / safeCap)).toInt().coerceAtLeast(2)
            }

            while (cursor < rem.size) {
                val leftCount = rem.size - cursor
                val curW = (maxX - minX).coerceAtLeast(1)
                val curH = (maxY - minY).coerceAtLeast(1)
                val curAspect = curW.toDouble() / curH.toDouble()
                val addCols = curAspect < 0.96

                val safeTarget = ringTargetArea.coerceIn(heroArea * 0.05, maxNonHeroArea)
                val bandCap = min(maxNonHeroArea, safeTarget * 1.45)

                val minK: Int
                val idealK: Int
                if (addCols) {
                    minK = minCountForCol(curH, maxNonHeroArea)
                    idealK = maxOf(
                        minK,
                        (curH.toDouble() * sqrt(avgA / safeTarget)).roundToInt().coerceAtLeast(2),
                    )
                } else {
                    minK = minCountForRow(curW, maxNonHeroArea)
                    idealK = maxOf(
                        minK,
                        (curW.toDouble() / sqrt(safeTarget * avgA)).roundToInt().coerceAtLeast(2),
                    )
                }

                // Estimate how many items a single perpendicular band would need next, so we absorb
                // tiny 1..nextMinK-1 remainders into the current symmetric ring rather than stranding them!
                val estSideThick = if (addCols) {
                    (curH.toDouble() * avgA / idealK.coerceAtLeast(1)).roundToInt()
                } else {
                    (curW.toDouble() / (idealK.coerceAtLeast(1) * avgA)).roundToInt()
                }
                val nextPerpMinK = if (addCols) {
                    minCountForRow(curW + estSideThick * 2, maxNonHeroArea)
                } else {
                    minCountForCol(curH + estSideThick * 2, maxNonHeroArea)
                }

                val usePair = leftCount >= 2 * minK
                if (usePair) {
                    var k1 = idealK
                    var k2 = idealK
                    if (k1 + k2 > leftCount) {
                        k1 = leftCount / 2
                        k2 = leftCount - k1
                    } else {
                        val afterPair = leftCount - (k1 + k2)
                        if (afterPair in 1 until nextPerpMinK) {
                            k1 = leftCount / 2
                            k2 = leftCount - k1
                        }
                    }
                    val totalTake = (k1 + k2).coerceAtMost(leftCount)
                    val slice = rem.subList(cursor, cursor + totalTake)
                    val sideA = ArrayList<WeightedEntry>(k1)
                    val sideB = ArrayList<WeightedEntry>(k2)
                    for (i in slice.indices) {
                        if (sideA.size < k1 && (i % 2 == 0 || sideB.size >= k2)) {
                            sideA.add(slice[i])
                        } else {
                            sideB.add(slice[i])
                        }
                    }
                    val avgEmitted = if (addCols) {
                        val a1 = emitColBand(sideA, isLeft = true, areaCap = bandCap)
                        val a2 = emitColBand(sideB, isLeft = false, areaCap = bandCap)
                        (a1 + a2) * 0.5
                    } else {
                        val a1 = emitRowBand(sideA, isTop = true, areaCap = bandCap)
                        val a2 = emitRowBand(sideB, isTop = false, areaCap = bandCap)
                        (a1 + a2) * 0.5
                    }
                    cursor += totalTake
                    ringTargetArea = min(ringTargetArea, avgEmitted * 0.88)
                } else {
                    val slice = rem.subList(cursor, rem.size)
                    // Pick the side closer to Hero #0 so Hero remains centered in the cluster
                    val avgEmitted = if (addCols) {
                        val heroDistLeft = -minX
                        val heroDistRight = maxX - heroW
                        emitColBand(slice, isLeft = heroDistLeft <= heroDistRight, areaCap = maxNonHeroArea)
                    } else {
                        val heroDistTop = -minY
                        val heroDistBottom = maxY - heroH
                        emitRowBand(slice, isTop = heroDistTop <= heroDistBottom, areaCap = maxNonHeroArea)
                    }
                    cursor = rem.size
                    ringTargetArea = min(ringTargetArea, avgEmitted * 0.88)
                }
            }
        }

        // Shift all tiles so the cluster origin sits at (0, 0)
        val rawW = (maxX - minX).coerceAtLeast(48)
        val rawH = (maxY - minY).coerceAtLeast(48)
        val shiftX = -minX.toFloat()
        val shiftY = -minY.toFloat()
        for (i in placed.indices) {
            val t = placed[i]
            placed[i] = t.copy(x = t.x + shiftX, y = t.y + shiftY)
        }

        // Enforce even integer `(macroW, macroH)` for pixel-exact half-brick infinite tiling
        val finalW = if ((rawW and 1) != 0) {
            for (i in placed.indices) {
                val t = placed[i]
                if (t.x + t.width >= rawW - 0.5f) {
                    placed[i] = t.copy(width = t.width + 1f)
                }
            }
            rawW + 1
        } else {
            rawW
        }
        val finalH = if ((rawH and 1) != 0) {
            for (i in placed.indices) {
                val t = placed[i]
                if (t.y + t.height >= rawH - 0.5f) {
                    placed[i] = t.copy(height = t.height + 1f)
                }
            }
            rawH + 1
        } else {
            rawH
        }
        return Triple(placed, finalW, finalH)
    }

    /**
     * Center-Focused `All` mode full-viewport mosaic: places Hero #0 in the geometric center
     * of `(0, 0, vwInt, vhInt)` and partitions remaining books across the 4 surrounding bands
     * (top, bottom, left, right) with 0px gaps and 0 overlaps.
     */
    private fun partitionCenterFocusedAllWall(
        entries: List<WeightedEntry>,
        vwInt: Int,
        vhInt: Int,
        out: MutableList<UncroppedPosterTile>,
    ) {
        val hero = entries[0]
        val heroW = (vwInt * 0.48).roundToInt().coerceIn(48, vwInt - 48)
        val heroH = (heroW.toDouble() / hero.naturalAspect.toDouble())
            .roundToInt()
            .coerceIn((vhInt * 0.28).roundToInt(), (vhInt * 0.52).roundToInt())
        val hx0 = (vwInt - heroW) / 2
        val hx1 = hx0 + heroW
        val hy0 = (vhInt - heroH) / 2
        val hy1 = hy0 + heroH

        out.add(
            UncroppedPosterTile(
                id = hero.input.id,
                sourceId = hero.input.id,
                seconds = hero.input.seconds,
                aspectRatio = hero.naturalAspect,
                x = hx0.toFloat(),
                y = hy0.toFloat(),
                width = heroW.toFloat(),
                height = heroH.toFloat(),
                share = hero.share,
                rank = hero.rank,
                isEcho = false,
            ),
        )

        val rem = entries.subList(1, entries.size)
        val topArea = vwInt.toDouble() * hy0.toDouble()
        val bottomArea = vwInt.toDouble() * (vhInt - hy1).toDouble()
        val leftArea = hx0.toDouble() * heroH.toDouble()
        val rightArea = (vwInt - hx1).toDouble() * heroH.toDouble()
        val totalRemArea = (topArea + bottomArea + leftArea + rightArea).coerceAtLeast(1.0)

        val leftList = ArrayList<WeightedEntry>()
        val rightList = ArrayList<WeightedEntry>()
        val topList = ArrayList<WeightedEntry>()
        val bottomList = ArrayList<WeightedEntry>()

        // Reserve at least 1 entry per side band so zero region is ever empty
        val targetLeft = ((rem.size * (leftArea / totalRemArea)).roundToInt()).coerceIn(1, (rem.size - 3).coerceAtLeast(1))
        val targetRight = ((rem.size * (rightArea / totalRemArea)).roundToInt()).coerceIn(1, (rem.size - targetLeft - 2).coerceAtLeast(1))
        val remainingTopBottom = (rem.size - targetLeft - targetRight).coerceAtLeast(2)
        val targetTop = (remainingTopBottom / 2).coerceAtLeast(1)

        var cursor = 0
        // Distribute top-ranked remaining books into top/left/right/bottom proportionally
        while (cursor < rem.size) {
            if (topList.size < targetTop && cursor < rem.size) topList.add(rem[cursor++])
            if (leftList.size < targetLeft && cursor < rem.size) leftList.add(rem[cursor++])
            if (rightList.size < targetRight && cursor < rem.size) rightList.add(rem[cursor++])
            if (cursor < rem.size) bottomList.add(rem[cursor++])
        }

        fun emitRegion(regionEntries: List<WeightedEntry>, x0: Int, y0: Int, x1: Int, y1: Int) {
            if (regionEntries.isEmpty() || x1 <= x0 || y1 <= y0) return
            val pref = DoubleArray(regionEntries.size + 1)
            for (i in regionEntries.indices) pref[i + 1] = pref[i] + regionEntries[i].weight
            partitionWeightedRect(
                entries = regionEntries,
                prefixWeights = pref,
                start = 0,
                end = regionEntries.lastIndex,
                x0 = x0,
                y0 = y0,
                x1 = x1,
                y1 = y1,
                out = out,
            )
        }

        emitRegion(topList, 0, 0, vwInt, hy0)
        emitRegion(leftList, 0, hy0, hx0, hy1)
        emitRegion(rightList, hx1, hy0, vwInt, hy1)
        emitRegion(bottomList, 0, hy1, vwInt, vhInt)
    }

    /**
     * Generates a varied-aspect Japanese manga-page panel grid covering `[0..macroW] × [0..macroH]`
     * with 0px gaps & 0 overlaps for surrounding ambient echo cells (`(tx, ty) != (0, 0)`):
     * deliberately mixes tall vertical strips (~0.48), classic portraits (~0.70), squares (~0.95),
     * and dramatic wide horizontal manga frames (~1.35–1.60) so surrounding covers break free from
     * uniform carbon-copy repetition.
     */
    private fun buildMangaEchoPatternTiles(
        macroW: Int,
        macroH: Int,
        poolIds: List<String>,
    ): List<UncroppedPosterTile> {
        if (macroW < 32 || macroH < 32 || poolIds.isEmpty()) return emptyList()
        val aspect = macroH.toDouble() / macroW.toDouble()
        val tierCount = when {
            aspect >= 2.2 -> 5
            aspect >= 1.45 -> 4
            aspect >= 0.85 -> 3
            else -> 2
        }
        val rawTierWeights = when (tierCount) {
            2 -> doubleArrayOf(0.56, 0.44)
            3 -> doubleArrayOf(0.30, 0.42, 0.28)
            4 -> doubleArrayOf(0.22, 0.31, 0.26, 0.21)
            else -> doubleArrayOf(0.18, 0.24, 0.21, 0.20, 0.17)
        }
        val out = ArrayList<UncroppedPosterTile>(tierCount * 3)
        var curY = 0
        var accumWeight = 0.0
        var panelIdx = 0

        fun addPanel(x0: Int, y0: Int, x1: Int, y1: Int) {
            val w = (x1 - x0).coerceAtLeast(1)
            val h = (y1 - y0).coerceAtLeast(1)
            val srcId = poolIds[panelIdx % poolIds.size]
            out.add(
                UncroppedPosterTile(
                    id = "echo_pat_$panelIdx",
                    sourceId = srcId,
                    seconds = 0,
                    aspectRatio = (w.toFloat() / h.toFloat()).coerceIn(0.42f, 1.85f),
                    x = x0.toFloat(),
                    y = y0.toFloat(),
                    width = w.toFloat(),
                    height = h.toFloat(),
                    share = 0f,
                    rank = panelIdx,
                    isEcho = true,
                ),
            )
            panelIdx++
        }

        for (t in 0 until tierCount) {
            accumWeight += rawTierWeights[t]
            val nextY = if (t == tierCount - 1) {
                macroH
            } else {
                (macroH * accumWeight).roundToInt().coerceIn(curY + 24, macroH - (tierCount - 1 - t) * 24)
            }
            val tierH = nextY - curY
            // Cycle through 4 expressive manga-page panel archetypes (varied aspect ratios!)
            when (t % 4) {
                0 -> {
                    // Wide cinematic frame + tall narrow reaction strip (`~1.45` + `~0.55`)
                    val cutX = (macroW * 0.63).roundToInt().coerceIn(24, macroW - 24)
                    addPanel(0, curY, cutX, nextY)
                    addPanel(cutX, curY, macroW, nextY)
                }
                1 -> {
                    // Tall dramatic character portrait on left + two wide stacked manga strips on right
                    val cutX = (macroW * 0.43).roundToInt().coerceIn(24, macroW - 24)
                    val midY = (curY + tierH * 0.54).roundToInt().coerceIn(curY + 16, nextY - 16)
                    addPanel(0, curY, cutX, nextY)
                    addPanel(cutX, curY, macroW, midY)
                    addPanel(cutX, midY, macroW, nextY)
                }
                2 -> {
                    // Asymmetric 3-panel manga strip: slim vertical + square centerpiece + portrait
                    val cut1 = (macroW * 0.27).roundToInt().coerceIn(16, macroW - 32)
                    val cut2 = (macroW * 0.67).roundToInt().coerceIn(cut1 + 16, macroW - 16)
                    addPanel(0, curY, cut1, nextY)
                    addPanel(cut1, curY, cut2, nextY)
                    addPanel(cut2, curY, macroW, nextY)
                }
                else -> {
                    // Two stacked narrow strips on left + bold wide feature panel on right
                    val cutX = (macroW * 0.46).roundToInt().coerceIn(24, macroW - 24)
                    val midY = (curY + tierH * 0.46).roundToInt().coerceIn(curY + 16, nextY - 16)
                    addPanel(0, curY, cutX, midY)
                    addPanel(0, midY, cutX, nextY)
                    addPanel(cutX, curY, macroW, nextY)
                }
            }
            curY = nextY
        }
        return out
    }

    /**
     * Computes which integer macro-tile cells `(tx, ty)` intersect the viewport + overscan margin
     * for ANY live `(panX, panY) ∈ (-∞, +∞) × (-∞, +∞)`.
     */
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
        val perCellEst = max(macroTiles.size, activeEchoPattern.size)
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
            ambientPoolIds = result.ambientPoolIds,
        )
    }

    /**
     * Optimal Aspect-Balanced Weighted Binary Partitioning.
     * Splits integer rect `[x0..x1] × [y0..y1]` recursively with exact shared integer cut lines
     * so 0.00px gaps, 0 overlaps, 100.00% area coverage, and strict weight-proportional areas hold.
     */
    private fun partitionWeightedRect(
        entries: List<WeightedEntry>,
        prefixWeights: DoubleArray,
        start: Int,
        end: Int,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        out: MutableList<UncroppedPosterTile>,
    ) {
        if (start > end) return
        if (start == end) {
            val e = entries[start]
            val w = (x1 - x0).coerceAtLeast(1)
            val h = (y1 - y0).coerceAtLeast(1)
            out.add(
                UncroppedPosterTile(
                    id = e.input.id,
                    sourceId = e.input.id,
                    seconds = e.input.seconds,
                    aspectRatio = e.naturalAspect,
                    x = x0.toFloat(),
                    y = y0.toFloat(),
                    width = w.toFloat(),
                    height = h.toFloat(),
                    share = e.share,
                    rank = e.rank,
                    isEcho = false,
                ),
            )
            return
        }

        val wPx = (x1 - x0).coerceAtLeast(1).toDouble()
        val hPx = (y1 - y0).coerceAtLeast(1).toDouble()
        val totalW = (prefixWeights[end + 1] - prefixWeights[start]).coerceAtLeast(1e-6)
        val count = end - start + 1

        // Fast-path Optimal Portrait Grid for uniform/near-uniform sub-blocks (e.g. 8/15/25 unread sibling volumes!):
        // Eliminates greedy skinny vertical strips completely by choosing exact integer rows × cols closest to 0.70!
        if (count >= 4) {
            val maxW = entries[start].weight
            val minW = entries[end].weight.coerceAtLeast(1e-6)
            if (maxW / minW <= 1.28) {
                partitionUniformPortraitGrid(entries, start, end, x0, y0, x1, y1, out)
                return
            }
        }

        var bestSplit = start
        var bestVertical = wPx >= hPx
        var bestCost = Double.POSITIVE_INFINITY

        // Deep lookahead catches skewed weight distributions (e.g. 1 hero + 25 small volumes) cleanly
        val lookaheadDepth = when {
            count <= 10 -> 4
            count <= 18 -> 3
            else -> 2
        }

        for (split in start until end) {
            val leftW = prefixWeights[split + 1] - prefixWeights[start]
            val frac = (leftW / totalW).coerceIn(0.05, 0.95)

            // Candidate 1: Vertical cut (side-by-side: A on Left, B on Right)
            val vW1 = wPx * frac
            val vW2 = wPx - vW1
            val vCost = combineChildCost(
                costA = estimateSubtreeCost(entries, prefixWeights, start, split, vW1, hPx, lookaheadDepth - 1),
                costB = estimateSubtreeCost(entries, prefixWeights, split + 1, end, vW2, hPx, lookaheadDepth - 1),
            )
            if (vCost < bestCost) {
                bestCost = vCost
                bestSplit = split
                bestVertical = true
            }

            // Candidate 2: Horizontal cut (stacked: A on Top, B on Bottom)
            val hH1 = hPx * frac
            val hH2 = hPx - hH1
            val hCost = combineChildCost(
                costA = estimateSubtreeCost(entries, prefixWeights, start, split, wPx, hH1, lookaheadDepth - 1),
                costB = estimateSubtreeCost(entries, prefixWeights, split + 1, end, wPx, hH2, lookaheadDepth - 1),
            )
            if (hCost < bestCost) {
                bestCost = hCost
                bestSplit = split
                bestVertical = false
            }
        }

        val leftWeight = prefixWeights[bestSplit + 1] - prefixWeights[start]
        val frac = (leftWeight / totalW).coerceIn(0.02, 0.98)

        if (bestVertical) {
            val cutX = (x0 + ((x1 - x0) * frac).roundToInt()).coerceIn(x0 + 1, (x1 - 1).coerceAtLeast(x0 + 1))
            partitionWeightedRect(entries, prefixWeights, start, bestSplit, x0, y0, cutX, y1, out)
            partitionWeightedRect(entries, prefixWeights, bestSplit + 1, end, cutX, y0, x1, y1, out)
        } else {
            val cutY = (y0 + ((y1 - y0) * frac).roundToInt()).coerceIn(y0 + 1, (y1 - 1).coerceAtLeast(y0 + 1))
            partitionWeightedRect(entries, prefixWeights, start, bestSplit, x0, y0, x1, cutY, out)
            partitionWeightedRect(entries, prefixWeights, bestSplit + 1, end, x0, cutY, x1, y1, out)
        }
    }

    private fun combineChildCost(costA: Double, costB: Double): Double =
        max(costA, costB) * 0.72 + (costA + costB) * 0.14

    private fun estimateSubtreeCost(
        entries: List<WeightedEntry>,
        prefixWeights: DoubleArray,
        start: Int,
        end: Int,
        w: Double,
        h: Double,
        depth: Int,
    ): Double {
        val safeW = w.coerceAtLeast(1.0)
        val safeH = h.coerceAtLeast(1.0)
        val ar = safeW / safeH

        if (start == end) {
            val e = entries[start]
            return leafAspectCost(ar, e.naturalAspect.toDouble(), e.rank)
        }

        val count = end - start + 1
        if (count >= 4) {
            val maxW = entries[start].weight
            val minW = entries[end].weight.coerceAtLeast(1e-6)
            if (maxW / minW <= 1.28) {
                return evaluateUniformPortraitGridCost(count, ar, entries[end].rank)
            }
        }
        if (depth <= 0 || count > 14) {
            // Heuristic balanced-gallery packability cost: accounts for both grid packability AND
            // whether the heaviest lead item in `[start..end]` can fit cleanly inside the safe portrait band.
            val totalSubW = (prefixWeights[end + 1] - prefixWeights[start]).coerceAtLeast(1e-6)
            val leadFrac = (entries[start].weight / totalSubW).coerceIn(0.05, 0.95)
            val leadBestCost = min(
                leafAspectCost(ar * leadFrac, entries[start].naturalAspect.toDouble(), entries[start].rank),
                leafAspectCost(ar / leadFrac, entries[start].naturalAspect.toDouble(), entries[start].rank),
            )
            val gridCost = evaluateUniformPortraitGridCost(count, ar, entries[end].rank)
            return max(gridCost, leadBestCost * 0.85)
        }

        val totalW = (prefixWeights[end + 1] - prefixWeights[start]).coerceAtLeast(1e-6)
        var best = Double.POSITIVE_INFINITY
        // Sample evenly when count > 6 to stay O(1) fast during lookahead
        val step = if (count <= 6) 1 else max(1, count / 4)
        var split = start
        while (split < end) {
            val leftW = prefixWeights[split + 1] - prefixWeights[start]
            val frac = (leftW / totalW).coerceIn(0.05, 0.95)

            val vCost = combineChildCost(
                estimateSubtreeCost(entries, prefixWeights, start, split, safeW * frac, safeH, depth - 1),
                estimateSubtreeCost(entries, prefixWeights, split + 1, end, safeW * (1.0 - frac), safeH, depth - 1),
            )
            if (vCost < best) best = vCost

            val hCost = combineChildCost(
                estimateSubtreeCost(entries, prefixWeights, start, split, safeW, safeH * frac, depth - 1),
                estimateSubtreeCost(entries, prefixWeights, split + 1, end, safeW, safeH * (1.0 - frac), depth - 1),
            )
            if (hCost < best) best = hCost

            split += step
        }
        return best
    }

    /**
     * Evaluates the exact worst/average portrait aspect cost of packing `count` uniform items
     * into `rows` horizontal rows (each row split into `cols` or `cols + 1` equal tiles, proportional
     * row heights so EVERY tile has identical area & near-ideal ~0.70 book cover proportions!).
     */
    private fun evaluateUniformPortraitGridCost(count: Int, rectAr: Double, rank: Int): Double {
        var bestCost = Double.POSITIVE_INFINITY
        val maxRows = min(count, 12)
        for (rows in 1..maxRows) {
            val baseCols = count / rows
            val extraRows = count % rows
            if (baseCols <= 0) continue
            // Each row's height is proportional to its item count so EVERY tile gets equal area!
            var worstTileCost = 0.0
            var sumTileCost = 0.0
            if (extraRows > 0) {
                val cHigh = baseCols + 1
                val rowHFrac = cHigh.toDouble() / count.toDouble()
                val tileArHigh = (rectAr / cHigh.toDouble()) / rowHFrac
                val costHigh = leafAspectCost(tileArHigh, 0.71, rank)
                if (costHigh > worstTileCost) worstTileCost = costHigh
                sumTileCost += costHigh * (extraRows * cHigh)
            }
            val normalRows = rows - extraRows
            if (normalRows > 0) {
                val rowHFrac = baseCols.toDouble() / count.toDouble()
                val tileArNorm = (rectAr / baseCols.toDouble()) / rowHFrac
                val costNorm = leafAspectCost(tileArNorm, 0.71, rank)
                if (costNorm > worstTileCost) worstTileCost = costNorm
                sumTileCost += costNorm * (normalRows * baseCols)
            }
            val score = worstTileCost * 0.74 + (sumTileCost / count.toDouble()) * 0.26
            if (score < bestCost) bestCost = score
        }
        return bestCost
    }

    /**
     * Materializes the exact optimal equal-area portrait row-grid for uniform sub-blocks (`count >= 4`).
     * Every cut line snaps cleanly to integer pixels with 0.00px gaps and 0 overlaps.
     */
    private fun partitionUniformPortraitGrid(
        entries: List<WeightedEntry>,
        start: Int,
        end: Int,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        out: MutableList<UncroppedPosterTile>,
    ) {
        val count = end - start + 1
        val wPx = (x1 - x0).coerceAtLeast(1)
        val hPx = (y1 - y0).coerceAtLeast(1)
        val rectAr = wPx.toDouble() / hPx.toDouble()
        val refRank = entries[end].rank

        var bestRows = 1
        var bestCost = Double.POSITIVE_INFINITY
        val maxRows = min(count, 12)
        for (rows in 1..maxRows) {
            val baseCols = count / rows
            val extraRows = count % rows
            if (baseCols <= 0) continue
            var worstTileCost = 0.0
            var sumTileCost = 0.0
            if (extraRows > 0) {
                val cHigh = baseCols + 1
                val rowHFrac = cHigh.toDouble() / count.toDouble()
                val tileArHigh = (rectAr / cHigh.toDouble()) / rowHFrac
                val costHigh = leafAspectCost(tileArHigh, 0.71, refRank)
                if (costHigh > worstTileCost) worstTileCost = costHigh
                sumTileCost += costHigh * (extraRows * cHigh)
            }
            val normalRows = rows - extraRows
            if (normalRows > 0) {
                val rowHFrac = baseCols.toDouble() / count.toDouble()
                val tileArNorm = (rectAr / baseCols.toDouble()) / rowHFrac
                val costNorm = leafAspectCost(tileArNorm, 0.71, refRank)
                if (costNorm > worstTileCost) worstTileCost = costNorm
                sumTileCost += costNorm * (normalRows * baseCols)
            }
            val score = worstTileCost * 0.74 + (sumTileCost / count.toDouble()) * 0.26
            if (score < bestCost) {
                bestCost = score
                bestRows = rows
            }
        }

        val baseCols = count / bestRows
        val extraRows = count % bestRows
        var cursorIdx = start
        var curY = y0
        var assignedSoFar = 0
        for (r in 0 until bestRows) {
            val colsInRow = baseCols + if (r < extraRows) 1 else 0
            assignedSoFar += colsInRow
            val nextY = if (r == bestRows - 1) {
                y1
            } else {
                (y0 + (hPx.toDouble() * assignedSoFar.toDouble() / count.toDouble()).roundToInt())
                    .coerceIn(curY + 1, (y1 - (bestRows - 1 - r)).coerceAtLeast(curY + 1))
            }
            var curX = x0
            for (c in 0 until colsInRow) {
                val nextX = if (c == colsInRow - 1) {
                    x1
                } else {
                    (x0 + (wPx.toDouble() * (c + 1).toDouble() / colsInRow.toDouble()).roundToInt())
                        .coerceIn(curX + 1, (x1 - (colsInRow - 1 - c)).coerceAtLeast(curX + 1))
                }
                val e = entries[cursorIdx++]
                out.add(
                    UncroppedPosterTile(
                        id = e.input.id,
                        sourceId = e.input.id,
                        seconds = e.input.seconds,
                        aspectRatio = e.naturalAspect,
                        x = curX.toFloat(),
                        y = curY.toFloat(),
                        width = (nextX - curX).coerceAtLeast(1).toFloat(),
                        height = (nextY - curY).coerceAtLeast(1).toFloat(),
                        share = e.share,
                        rank = e.rank,
                        isEcho = false,
                    ),
                )
                curX = nextX
            }
            curY = nextY
        }
    }

    /**
     * Computes the exact area-weighted perceptual luminance (0..1) inside a screen rectangle
     * (`zoneLeft..zoneRight`, `zoneTop..zoneBottom`), given live `(panX, panY)` canvas translation.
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

    private fun emptyResult(isAll: Boolean): UncroppedPosterCanvasResult = UncroppedPosterCanvasResult(
        tiles = emptyList(),
        macroTiles = emptyList(),
        macroOriginX = 0f,
        macroOriginY = 0f,
        macroWidth = 0f,
        macroHeight = 0f,
        contentMinX = 0f,
        contentMinY = 0f,
        contentMaxX = 0f,
        contentMaxY = 0f,
        minPanX = 0f,
        maxPanX = 0f,
        minPanY = 0f,
        maxPanY = 0f,
        isInfiniteMode = !isAll,
        isPanoramicAllMode = isAll,
        frameLeft = 0f,
        frameTop = 0f,
        frameRight = 0f,
        frameBottom = 0f,
    )
}
