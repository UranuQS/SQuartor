package com.squartor.reader.ui.glass

import android.graphics.LinearGradient as AndroidLinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.Shader as AndroidShader
import androidx.compose.animation.core.DecayAnimation
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.getVelocityFromNanos
import androidx.compose.animation.core.tween
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import kotlin.math.abs
import kotlinx.coroutines.CancellationException

/**
 * Canonical edge-veil categories across Squartor:
 * - [StatusBar]: Top status-bar atmospheric veil shielding status icons from scrolled content.
 * - [SheetTop]: Floating sheet/modal top header fade (`8dp -> 74dp`, blur `9dp`).
 * - [SheetBottom]: Floating sheet/modal bottom edge fade (`span 30dp`, `inset 6dp`).
 * - [Footnote]: Compact footnote bubble scroll veil (`2dp -> 22dp`, blur `4dp`).
 */
enum class EdgeVeilKind {
    StatusBar,
    SheetTop,
    SheetBottom,
    Footnote,
}

@Immutable
data class ScrollEdgeSpec(
    val kind: EdgeVeilKind,
    val topFadeStart: Dp,
    val topFadeEnd: Dp,
    val bottomFadeSpan: Dp,
    val bottomFadeInset: Dp,
    val maxBlur: Dp,
)

/**
 * Single source of truth for scroll edge veil tokens across all modals, reader panels, and bubbles.
 */
object ScrollEdgeTokens {
    val StatusBar = ScrollEdgeSpec(
        kind = EdgeVeilKind.StatusBar,
        topFadeStart = 0.dp,
        topFadeEnd = 36.dp,
        bottomFadeSpan = 0.dp,
        bottomFadeInset = 0.dp,
        maxBlur = 0.dp,
    )

    val SheetTop = ScrollEdgeSpec(
        kind = EdgeVeilKind.SheetTop,
        topFadeStart = 8.dp,
        topFadeEnd = 74.dp,
        bottomFadeSpan = 30.dp,
        bottomFadeInset = 6.dp,
        maxBlur = 9.dp,
    )

    val TocSheet = ScrollEdgeSpec(
        kind = EdgeVeilKind.SheetTop,
        topFadeStart = 8.dp,
        topFadeEnd = 74.dp,
        bottomFadeSpan = 34.dp,
        bottomFadeInset = 6.dp,
        maxBlur = 8.dp,
    )

    val SettingsSheet = ScrollEdgeSpec(
        kind = EdgeVeilKind.SheetTop,
        topFadeStart = 8.dp,
        topFadeEnd = 104.dp,
        bottomFadeSpan = 30.dp,
        bottomFadeInset = 6.dp,
        maxBlur = 8.dp,
    )

    val SheetBottom = ScrollEdgeSpec(
        kind = EdgeVeilKind.SheetBottom,
        topFadeStart = 0.dp,
        topFadeEnd = 0.dp,
        bottomFadeSpan = 30.dp,
        bottomFadeInset = 6.dp,
        maxBlur = 8.dp,
    )

    val Footnote = ScrollEdgeSpec(
        kind = EdgeVeilKind.Footnote,
        topFadeStart = 2.dp,
        topFadeEnd = 22.dp,
        bottomFadeSpan = 22.dp,
        bottomFadeInset = 2.dp,
        maxBlur = 4.dp,
    )

    fun forKind(kind: EdgeVeilKind): ScrollEdgeSpec = when (kind) {
        EdgeVeilKind.StatusBar -> StatusBar
        EdgeVeilKind.SheetTop -> SheetTop
        EdgeVeilKind.SheetBottom -> SheetBottom
        EdgeVeilKind.Footnote -> Footnote
    }
}

/**
 * Canonical app-wide top status-bar atmospheric fade veil (Light & Dark calibrated).
 * Reuses the `Ios27UnifiedTopStatusScrim` 4-stop curve so all top-level screens
 * (`ShelfScreen`, `ReadingNowScreen`, `StatsScreen`, `SettingsScreen`) share one identical gradient.
 */
@Composable
fun StatusBarEdgeVeil(
    topInset: Dp,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    extraFadeDp: Dp = 10.dp,
    surfaceColor: Color = Color.Unspecified,
    peakAlphaOverride: Float? = null,
    useVitroLightEase: Boolean = false,
) {
    val clampedAlpha = alpha.coerceIn(0f, 1f)
    if (clampedAlpha <= 0.005f) return
    val density = LocalDensity.current
    val isLight = palette.isLight
    val baseColor = if (surfaceColor.isSpecified) surfaceColor else palette.background
    val totalHeight = topInset + extraFadeDp
    val scrimBrush = remember(baseColor, isLight, topInset, extraFadeDp, peakAlphaOverride, useVitroLightEase, density) {
        val peakScale = if (peakAlphaOverride != null) {
            val defaultPeak = if (isLight) 0.96f else 0.94f
            (peakAlphaOverride.coerceIn(0f, 1f) / defaultPeak).coerceIn(0f, 1.04f)
        } else {
            1f
        }
        val topA = ((if (isLight) 0.96f else 0.94f) * peakScale).coerceIn(0f, 1f)
        if (useVitroLightEase) {
            val stops = Array(VITRO_LIGHT_SCROLL_EDGE_POSITIONS.size) { i ->
                VITRO_LIGHT_SCROLL_EDGE_POSITIONS[i] to baseColor.copy(
                    alpha = (topA * VITRO_LIGHT_TOP_SCROLL_EDGE_EASE[i]).coerceIn(0f, 1f),
                )
            }
            Brush.verticalGradient(colorStops = stops)
        } else {
            Brush.verticalGradient(
                0.00f to baseColor.copy(alpha = topA),
                0.22f to baseColor.copy(alpha = topA * 0.86f),
                0.42f to baseColor.copy(alpha = topA * 0.62f),
                0.60f to baseColor.copy(alpha = topA * 0.36f),
                0.76f to baseColor.copy(alpha = topA * 0.16f),
                0.90f to baseColor.copy(alpha = topA * 0.045f),
                1.00f to Color.Transparent,
            )
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .graphicsLayer { this.alpha = clampedAlpha }
            .background(scrimBrush),
    )
}

/**
 * True when the root app shell (`MainAppShell`) mounts a unified cross-tab
 * `MainUnifiedStatusBarEdgeVeilHost`, so individual top-level tabs skip their
 * own duplicate status-bar scrims (subpages still render their own).
 */
val LocalRootHandlesStatusBarScrim = staticCompositionLocalOf { false }

/**
 * Draw-phase unified status-bar atmospheric fade veil that smoothly interpolates
 * color, peak alpha, and extra fade height across horizontal tab transitions and
 * 3D wall flips with zero per-frame recomposition.
 */
@Composable
fun UnifiedStatusBarEdgeVeil(
    topInset: Dp,
    maxExtraFadeDp: Dp = 28.dp,
    colorProvider: () -> Color,
    peakAlphaProvider: () -> Float,
    extraFadeDpProvider: () -> Dp,
    useVitroLightEaseProvider: () -> Boolean = { false },
    modifier: Modifier = Modifier,
) {
    val maxHeight = topInset + maxExtraFadeDp
    val ditherCache = remember {
        object {
            var color: Color = Color.Unspecified
            var peak: Float = -1f
            var totalPx: Float = -1f
            var usedVitroEase: Boolean? = null
            val paint: AndroidPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.DITHER_FLAG).apply {
                isDither = true
                style = AndroidPaint.Style.FILL
            }
            val defaultPositions: FloatArray = floatArrayOf(0.00f, 0.22f, 0.42f, 0.60f, 0.76f, 0.90f, 1.00f)
            val defaultWeights: FloatArray = floatArrayOf(1.00f, 0.86f, 0.62f, 0.36f, 0.16f, 0.045f, 0.00f)
            val defaultColors: IntArray = IntArray(7)
            val vitroColors: IntArray = IntArray(VITRO_LIGHT_TOP_SCROLL_EDGE_EASE.size)
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(maxHeight)
            .drawBehind {
                val peakAlpha = peakAlphaProvider().coerceIn(0f, 1f)
                if (peakAlpha <= 0.005f) return@drawBehind
                val baseColor = colorProvider()
                val useVitro = useVitroLightEaseProvider()
                val topInsetPx = topInset.toPx().coerceAtLeast(0f)
                val extraPx = extraFadeDpProvider().toPx().coerceAtLeast(0f)
                val totalPx = (topInsetPx + extraPx).coerceAtLeast(1f).coerceAtMost(size.height)
                if (ditherCache.paint.shader == null ||
                    ditherCache.color != baseColor ||
                    ditherCache.usedVitroEase != useVitro ||
                    kotlin.math.abs(ditherCache.peak - peakAlpha) >= 0.002f ||
                    kotlin.math.abs(ditherCache.totalPx - totalPx) >= 0.5f
                ) {
                    val positions = if (useVitro) VITRO_LIGHT_SCROLL_EDGE_POSITIONS else ditherCache.defaultPositions
                    val weights = if (useVitro) VITRO_LIGHT_TOP_SCROLL_EDGE_EASE else ditherCache.defaultWeights
                    val colors = if (useVitro) ditherCache.vitroColors else ditherCache.defaultColors
                    for (i in colors.indices) {
                        colors[i] = baseColor.copy(alpha = peakAlpha * weights[i]).toArgb()
                    }
                    ditherCache.paint.shader = AndroidLinearGradient(
                        0f,
                        0f,
                        0f,
                        totalPx,
                        colors,
                        positions,
                        AndroidShader.TileMode.CLAMP,
                    )
                    ditherCache.color = baseColor
                    ditherCache.peak = peakAlpha
                    ditherCache.totalPx = totalPx
                    ditherCache.usedVitroEase = useVitro
                }
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, 0f, size.width, totalPx, ditherCache.paint)
                }
            },
    )
}

/**
 * Applies the unified AGSL progressive radial blur + S-curve alpha edge veil to any
 * scrolling container using canonical [ScrollEdgeSpec] tokens, smoothly fading top/bottom
 * edge strength in and out so crossing the top/bottom scroll boundary never snaps in 1 frame.
 */
fun Modifier.scrollEdgeVeil(
    spec: ScrollEdgeSpec = ScrollEdgeTokens.SheetTop,
    enableTop: Boolean = spec.kind != EdgeVeilKind.SheetBottom,
    enableBottom: Boolean = spec.kind != EdgeVeilKind.StatusBar,
    topFadeEndOverride: Dp = Dp.Unspecified,
    bottomFadeSpanOverride: Dp = Dp.Unspecified,
    enabled: Boolean = true,
): Modifier = composed {
    val resolvedTopEnd = if (topFadeEndOverride != Dp.Unspecified) topFadeEndOverride else spec.topFadeEnd
    val resolvedBottomSpan = if (bottomFadeSpanOverride != Dp.Unspecified) bottomFadeSpanOverride else spec.bottomFadeSpan
    val topStrength by animateFloatAsState(
        targetValue = if (enabled && enableTop) 1f else 0f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "scrollEdgeVeilTopStrength",
    )
    val bottomStrength by animateFloatAsState(
        targetValue = if (enabled && enableBottom) 1f else 0f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "scrollEdgeVeilBottomStrength",
    )
    val shouldMount = enabled || topStrength > 0.01f || bottomStrength > 0.01f
    unifiedScrollEdgeBlurFade(
        enableTop = true,
        topFadeStart = spec.topFadeStart,
        topFadeEnd = resolvedTopEnd,
        enableBottom = true,
        bottomFadeSpan = resolvedBottomSpan,
        bottomFadeInset = spec.bottomFadeInset,
        maxBlur = spec.maxBlur,
        enabled = shouldMount,
        offsetYPx = 0f,
        strength = 1f,
        topStrengthProvider = { topStrength },
        bottomStrengthProvider = { bottomStrength },
        keepEffectMounted = false,
    )
}

/**
 * Convenience overload accepting an [EdgeVeilKind] directly.
 */
fun Modifier.scrollEdgeVeil(
    kind: EdgeVeilKind,
    enableTop: Boolean = kind != EdgeVeilKind.SheetBottom,
    enableBottom: Boolean = kind != EdgeVeilKind.StatusBar,
    enabled: Boolean = true,
): Modifier = scrollEdgeVeil(
    spec = ScrollEdgeTokens.forKind(kind),
    enableTop = enableTop,
    enableBottom = enableBottom,
    enabled = enabled,
)

/**
 * Hysteresis-gated vertical scroll observer for auto-hiding the Main Dock on continuous-scroll
 * feeds (Discovery & Shelf only; Stats excluded) while lowering the floating Mini-Dock into
 * the Main Dock's bottom slot. Zero per-frame recompositions: mutates state only on threshold crossings.
 */
internal fun createDockAutoHideNestedScrollConnection(
    hideThresholdPx: Float,
    showThresholdPx: Float,
    isEnabled: () -> Boolean,
    isAtTop: () -> Boolean,
    onScrollHiddenChanged: (Boolean) -> Unit,
    isHiddenProvider: (() -> Boolean?)? = null,
    onScrollHintChanged: ((progress: Float, isTracking: Boolean) -> Unit)? = null,
): androidx.compose.ui.input.nestedscroll.NestedScrollConnection =
    object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
        private var accumulatedDy = 0f
        private var hiddenNow = false
        private var lastHint = 0f
        private var lastTracking = false
        private var waitingForFreshUserDrag = false

        private fun emitHint(progress: Float, isTracking: Boolean) {
            val clamped = progress.coerceIn(0f, 1f)
            if (kotlin.math.abs(clamped - lastHint) > 0.001f || isTracking != lastTracking) {
                lastHint = clamped
                lastTracking = isTracking
                onScrollHintChanged?.invoke(clamped, isTracking)
            }
        }

        private fun syncExternalHidden() {
            val ext = isHiddenProvider?.invoke()
            if (ext != null && ext != hiddenNow) {
                // External expand (e.g. tapping the compact 44dp left orb mid-fling): ignore
                // residual SideEffect inertia until a fresh UserInput drag or post-fling settle.
                if (hiddenNow && !ext) {
                    waitingForFreshUserDrag = true
                }
                hiddenNow = ext
                accumulatedDy = 0f
                emitHint(0f, false)
            }
        }

        override fun onPreScroll(
            available: androidx.compose.ui.geometry.Offset,
            source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
        ): androidx.compose.ui.geometry.Offset {
            syncExternalHidden()
            if (!isEnabled()) {
                waitingForFreshUserDrag = false
                accumulatedDy = 0f
                emitHint(0f, false)
                if (hiddenNow) {
                    hiddenNow = false
                    onScrollHiddenChanged(false)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
            if (waitingForFreshUserDrag) {
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) {
                    waitingForFreshUserDrag = false
                } else {
                    accumulatedDy = 0f
                    emitHint(0f, false)
                    return androidx.compose.ui.geometry.Offset.Zero
                }
            }
            val dy = available.y
            if (kotlin.math.abs(dy) < 0.5f) return androidx.compose.ui.geometry.Offset.Zero
            if (isAtTop() && dy >= 0f) {
                accumulatedDy = 0f
                emitHint(0f, false)
                if (hiddenNow) {
                    hiddenNow = false
                    onScrollHiddenChanged(false)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
            if ((accumulatedDy > 0f && dy < 0f) || (accumulatedDy < 0f && dy > 0f)) {
                accumulatedDy = 0f
                if (dy > 0f) {
                    emitHint(0f, false)
                }
            }
            accumulatedDy += dy
            if (!hiddenNow && accumulatedDy <= -hideThresholdPx && !isAtTop()) {
                hiddenNow = true
                accumulatedDy = 0f
                emitHint(0f, false)
                onScrollHiddenChanged(true)
            } else if (hiddenNow && accumulatedDy >= showThresholdPx) {
                hiddenNow = false
                accumulatedDy = 0f
                emitHint(0f, false)
                onScrollHiddenChanged(false)
            } else if (!hiddenNow && accumulatedDy < 0f && !isAtTop()) {
                val isTracking = source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput
                emitHint((-accumulatedDy / hideThresholdPx).coerceIn(0f, 1f), isTracking)
            } else if (lastHint > 0f) {
                emitHint(0f, false)
            }
            return androidx.compose.ui.geometry.Offset.Zero
        }

        override fun onPostScroll(
            consumed: androidx.compose.ui.geometry.Offset,
            available: androidx.compose.ui.geometry.Offset,
            source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
        ): androidx.compose.ui.geometry.Offset {
            syncExternalHidden()
            if (hiddenNow && isAtTop()) {
                hiddenNow = false
                accumulatedDy = 0f
                emitHint(0f, false)
                onScrollHiddenChanged(false)
            } else if (!hiddenNow && isAtTop() && lastHint > 0f) {
                emitHint(0f, false)
            }
            return androidx.compose.ui.geometry.Offset.Zero
        }

        override suspend fun onPreFling(
            available: androidx.compose.ui.unit.Velocity,
        ): androidx.compose.ui.unit.Velocity {
            syncExternalHidden()
            if (!hiddenNow && lastHint > 0f) {
                if (kotlin.math.abs(available.y) > 1f) {
                    emitHint(lastHint, false)
                } else {
                    accumulatedDy = 0f
                    emitHint(0f, false)
                }
            }
            return androidx.compose.ui.unit.Velocity.Zero
        }

        override suspend fun onPostFling(
            consumed: androidx.compose.ui.unit.Velocity,
            available: androidx.compose.ui.unit.Velocity,
        ): androidx.compose.ui.unit.Velocity {
            waitingForFreshUserDrag = false
            accumulatedDy = 0f
            emitHint(0f, false)
            return androidx.compose.ui.unit.Velocity.Zero
        }
    }

@Composable
internal fun rememberDockAutoHideNestedScrollConnection(
    enabled: Boolean,
    isAtTopProvider: () -> Boolean,
    onScrollHiddenChanged: (Boolean) -> Unit,
    isHiddenProvider: (() -> Boolean?)? = null,
    onScrollHintChanged: ((progress: Float, isTracking: Boolean) -> Unit)? = null,
): androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
    val density = LocalDensity.current
    val latestEnabled = androidx.compose.runtime.rememberUpdatedState(enabled)
    val latestIsAtTop = androidx.compose.runtime.rememberUpdatedState(isAtTopProvider)
    val latestOnChanged = androidx.compose.runtime.rememberUpdatedState(onScrollHiddenChanged)
    val latestIsHidden = androidx.compose.runtime.rememberUpdatedState(isHiddenProvider)
    val latestOnScrollHintChanged = androidx.compose.runtime.rememberUpdatedState(onScrollHintChanged)
    val hideThresholdPx = with(density) { 56.dp.toPx() }
    val showThresholdPx = with(density) { 20.dp.toPx() }
    return remember(hideThresholdPx, showThresholdPx) {
        createDockAutoHideNestedScrollConnection(
            hideThresholdPx = hideThresholdPx,
            showThresholdPx = showThresholdPx,
            isEnabled = { latestEnabled.value },
            isAtTop = { latestIsAtTop.value() },
            onScrollHiddenChanged = { latestOnChanged.value(it) },
            isHiddenProvider = { latestIsHidden.value?.invoke() },
            onScrollHintChanged = { progress, isTracking ->
                latestOnScrollHintChanged.value?.invoke(progress, isTracking)
            },
        )
    }
}

/**
 * Canonical cool midnight black (#0C0C11) used at Dark Mode top & bottom screen edges behind
 * floating Liquid Glass chrome so glass refracts cool obsidian instead of flat #000000.
 */
val DarkCoolEdgeBlack = Color(0xFF0C0C11)

/**
 * Dark Mode top cool-black (#0C0C11) atmospheric header band matching
 * `MainSharedTopWaterfallAmbientProducer` and `OnlineBrowseFeedStageLayer` 1:1.
 * No-op in Light Mode.
 */
@Composable
fun DarkTopCoolBlackHeaderBand(
    topInset: Dp,
    isLight: Boolean,
    modifier: Modifier = Modifier,
) {
    if (isLight) return
    val brush = remember {
        Brush.verticalGradient(
            0.00f to DarkCoolEdgeBlack,
            0.42f to DarkCoolEdgeBlack.copy(alpha = 0.94f),
            0.72f to DarkCoolEdgeBlack.copy(alpha = 0.42f),
            1.00f to Color.Transparent,
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(topInset + 148.dp)
            .background(brush),
    )
}

/**
 * Symmetric Dark Mode bottom cool-black (#0C0C11) atmospheric footer band matching
 * [DarkTopCoolBlackHeaderBand] 1:1. Drawn beneath scrollable content so bottom floating
 * chrome refracts cool obsidian without obscuring trailing rows. No-op in Light Mode.
 */
@Composable
fun DarkBottomCoolBlackFooterBand(
    bottomInset: Dp,
    isLight: Boolean,
    modifier: Modifier = Modifier,
) {
    if (isLight) return
    val brush = remember {
        Brush.verticalGradient(
            0.00f to Color.Transparent,
            0.28f to DarkCoolEdgeBlack.copy(alpha = 0.42f),
            0.58f to DarkCoolEdgeBlack.copy(alpha = 0.94f),
            1.00f to DarkCoolEdgeBlack,
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(bottomInset + 148.dp)
            .background(brush),
    )
}

/**
 * 9-stop dithered bottom scroll edge fade for subpages with a single floating bottom Mini-Dock
 * (Recent Reading, Updates, etc.). Uses `AndroidPaint.DITHER_FLAG` (0 banding, 0 recomposition
 * per scroll frame) and dissolves scrolling covers/text into cool-black (#0C0C11) in Dark Mode
 * or `lightColor` (#FFFFFF) in Light Mode before passing beneath the floating Liquid Glass dock.
 */
/**
 * Vitro 0.1.0 (`ScrollEdgeNode.kt`) iOS 26 hardware-calibrated `.soft` Light Mode scroll-edge fade:
 * - `Strength = 0.855f` peak page-canvas veil at bottom screen edge;
 * - `Ease` = exact 11-stop Vitro curve `[0, 0.035, 0.105, 0.22, 0.40, 0.575, 0.73, 0.88, 0.96, 0.99, 1.0]`;
 * - `Reach = 46.dp` above the highest bottom floating chrome bar:
 *   - Main Dock only (`barTop ≈ bottomInset + 62.dp`) -> `116.dp` extra height;
 *   - Main Dock + Mini-Dock (`barTop ≈ bottomInset + 118.dp`) -> `164.dp` extra height;
 *   - Mini-Dock only subpages (`barTop ≈ bottomInset + 44.dp`) -> `96.dp` extra height.
 */
internal const val VITRO_LIGHT_SCROLL_EDGE_STRENGTH: Float = 0.855f
internal const val VITRO_LIGHT_TOP_BAR_EXTRA_DP: Float = 92f
internal const val VITRO_LIGHT_MAIN_DOCK_EXTRA_DP: Float = 116f
internal const val VITRO_LIGHT_WITH_MINI_DOCK_EXTRA_DP: Float = 164f
internal const val VITRO_LIGHT_MINI_DOCK_ONLY_EXTRA_DP: Float = 96f
internal val VITRO_LIGHT_SCROLL_EDGE_POSITIONS: FloatArray = floatArrayOf(
    0.00f, 0.10f, 0.20f, 0.30f, 0.40f, 0.50f, 0.60f, 0.70f, 0.80f, 0.90f, 1.00f,
)
internal val VITRO_LIGHT_SCROLL_EDGE_EASE: FloatArray = floatArrayOf(
    0.00f, 0.035f, 0.105f, 0.22f, 0.40f, 0.575f, 0.73f, 0.88f, 0.96f, 0.99f, 1.00f,
)
internal val VITRO_LIGHT_TOP_SCROLL_EDGE_EASE: FloatArray = floatArrayOf(
    1.00f, 0.99f, 0.96f, 0.88f, 0.73f, 0.575f, 0.40f, 0.22f, 0.105f, 0.035f, 0.00f,
)

@Composable
fun BottomMiniDockScrollEdgeFade(
    bottomInset: Dp,
    isLight: Boolean,
    lightColor: Color,
    visible: Boolean = true,
    heightExtraDp: Dp = 136.dp,
    modifier: Modifier = Modifier,
) {
    val visibilityAlphaState = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "bottomMiniDockScrollEdgeFadeAlpha",
    )
    val ditherCache = remember {
        object {
            var color: Color = Color.Unspecified
            var peak: Float = -1f
            var heightPx: Float = -1f
            var isLightMode: Boolean? = null
            val paint: AndroidPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.DITHER_FLAG).apply {
                isDither = true
                style = AndroidPaint.Style.FILL
            }
            val darkPositions: FloatArray = floatArrayOf(0.00f, 0.14f, 0.28f, 0.42f, 0.56f, 0.70f, 0.84f, 0.94f, 1.00f)
            val darkWeights: FloatArray = floatArrayOf(0.00f, 0.08f, 0.24f, 0.48f, 0.72f, 0.88f, 0.96f, 0.99f, 1.00f)
            val lightColors: IntArray = IntArray(VITRO_LIGHT_SCROLL_EDGE_EASE.size)
            val darkColors: IntArray = IntArray(9)
        }
    }
    val effectiveExtraDp = if (isLight) heightExtraDp.coerceAtMost(VITRO_LIGHT_MINI_DOCK_ONLY_EXTRA_DP.dp) else heightExtraDp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(bottomInset + effectiveExtraDp)
            .drawBehind {
                val vis = visibilityAlphaState.value.coerceIn(0f, 1f)
                if (vis <= 0.004f || size.height <= 1f) return@drawBehind
                val color = if (isLight) lightColor else DarkCoolEdgeBlack
                val peak = (if (isLight) VITRO_LIGHT_SCROLL_EDGE_STRENGTH else 0.96f) * vis
                if (ditherCache.paint.shader == null ||
                    ditherCache.color != color ||
                    ditherCache.isLightMode != isLight ||
                    kotlin.math.abs(ditherCache.peak - peak) >= 0.002f ||
                    kotlin.math.abs(ditherCache.heightPx - size.height) >= 0.5f
                ) {
                    val positions = if (isLight) VITRO_LIGHT_SCROLL_EDGE_POSITIONS else ditherCache.darkPositions
                    val weights = if (isLight) VITRO_LIGHT_SCROLL_EDGE_EASE else ditherCache.darkWeights
                    val colors = if (isLight) ditherCache.lightColors else ditherCache.darkColors
                    for (i in colors.indices) {
                        colors[i] = color.copy(alpha = peak * weights[i]).toArgb()
                    }
                    ditherCache.paint.shader = AndroidLinearGradient(
                        0f,
                        0f,
                        0f,
                        size.height,
                        colors,
                        positions,
                        AndroidShader.TileMode.CLAMP,
                    )
                    ditherCache.color = color
                    ditherCache.peak = peak
                    ditherCache.heightPx = size.height
                    ditherCache.isLightMode = isLight
                }
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, ditherCache.paint)
                }
            },
    )
}

@org.intellij.lang.annotations.Language("AGSL")
private const val AGSL_GLASS_SAFE_HORIZONTAL_EDGE_FADE_SHADER = """
uniform shader content;
uniform float width;
uniform float fadeLeftPx;
uniform float fadeRightPx;

half4 main(float2 coord) {
    half4 c = content.eval(coord);
    float leftMask = fadeLeftPx > 0.5 ? smoothstep(0.0, fadeLeftPx, coord.x) : 1.0;
    float rightMask = fadeRightPx > 0.5 ? smoothstep(0.0, fadeRightPx, width - coord.x) : 1.0;
    float mask = clamp(leftMask * rightMask, 0.0, 1.0);
    return c * half(mask);
}
"""

/**
 * Android 16 HWUI-safe horizontal alpha feathering for marquee text inside live Liquid Glass
 * capsules. Uses a premultiplied-alpha AGSL `RenderEffect` instead of `CompositingStrategy.Offscreen`
 * + `BlendMode.DstIn` so underlying live glass refraction is never punched white.
 */
@Composable
fun Modifier.glassSafeHorizontalEdgeFade(
    fadeWidth: Dp = 14.dp,
    enabled: Boolean = true,
): Modifier {
    if (!enabled || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
        return this
    }
    val shader = remember {
        android.graphics.RuntimeShader(AGSL_GLASS_SAFE_HORIZONTAL_EDGE_FADE_SHADER)
    }
    return this.graphicsLayer {
        val w = size.width
        if (w > 2f) {
            val fadePx = fadeWidth.toPx().coerceIn(0f, w * 0.30f)
            if (fadePx > 0.5f) {
                shader.setFloatUniform("width", w)
                shader.setFloatUniform("fadeLeftPx", fadePx)
                shader.setFloatUniform("fadeRightPx", fadePx)
                renderEffect = android.graphics.RenderEffect
                    .createRuntimeShaderEffect(shader, "content")
                    .asComposeRenderEffect()
            } else {
                renderEffect = null
            }
        } else {
            renderEffect = null
        }
    }
}

/**
 * Glasmio PR #25 first-frame spline fling behavior:
 * starts the decay clock at release so the very first display frame already advances along
 * the exact Android spline (`playTime = now - firstFrame + framePeriodNanos`), preserving total
 * fling distance and edge velocity handoff while eliminating Compose's 1-frame release stall
 * (adapting dynamically to live LTPO 60/90/120/144Hz refresh rates).
 */
@Composable
fun rememberGlasmioFlingBehavior(): FlingBehavior {
    val decay = rememberSplineBasedDecay<Float>()
    val view = LocalView.current
    return remember(decay, view) {
        GlasmioFirstFrameFlingBehavior(decay) {
            val hz = (view.display?.refreshRate ?: 60f)
                .takeIf { it.isFinite() && it >= 24f }
                ?.coerceIn(30f, 240f)
                ?: 60f
            (1_000_000_000.0 / hz).toLong().coerceAtLeast(1L)
        }
    }
}

private class GlasmioFirstFrameFlingBehavior(
    private val decay: DecayAnimationSpec<Float>,
    private val framePeriodNanosProvider: () -> Long,
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float =
        performGlasmioFirstFrameFling(decay, initialVelocity, framePeriodNanosProvider())
}

internal suspend fun ScrollScope.performGlasmioFirstFrameFling(
    decay: DecayAnimationSpec<Float>,
    initialVelocity: Float,
    framePeriodNanos: Long,
): Float {
    if (!initialVelocity.isFinite() || abs(initialVelocity) <= 1f) return initialVelocity
    val animation = DecayAnimation(decay, Float.VectorConverter, 0f, initialVelocity)
    var firstFrame = Long.MIN_VALUE
    var position = 0f
    var velocity = initialVelocity
    try {
        do {
            val finished = withFrameNanos { now ->
                if (firstFrame == Long.MIN_VALUE) firstFrame = now
                val playTime = (now - firstFrame).coerceAtLeast(0L) + framePeriodNanos
                val next = animation.getValueFromNanos(playTime)
                val delta = next - position
                position = next
                velocity = animation.getVelocityFromNanos(playTime)
                val consumed = scrollBy(delta)
                abs(delta - consumed) > 0.5f || animation.isFinishedFromNanos(playTime)
            }
        } while (!finished)
    } catch (_: CancellationException) {
        // Match Compose's velocity handoff when a scrollable detaches or is interrupted mid-fling.
    }
    return velocity
}
