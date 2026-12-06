package com.squartor.reader.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.data.AudiobookPlaybackState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.screens.TabularNumStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

internal const val AUDIOBOOK_SOURCE_HANDOFF_THRESHOLD = 0.025f

/**
 * Atomic source-capsule visibility handoff matching `VitroGlassMorphingPanelCore` &
 * `ReaderMorphingSheetHost`:
 * - Opening Frame 0 (`visible == true`): synchronously `0f` so source capsule vanishes cleanly
 *   with zero 1-frame double vision while the Apple Music player sheet takes over.
 * - Closing (`!visible && mounted`): stays `0f` while `collapseMetric > 0.025f`, then ramps
 *   monotonically `0f -> 1f` across the final 1~2 frames (`0.025f -> 0f`).
 * - Unmounted (`!mounted`): `1f`.
 */
internal fun computeAudiobookSourceCapsuleAlpha(
    visible: Boolean,
    mounted: Boolean,
    collapseMetric: Float,
): Float {
    if (!mounted) return 1f
    if (visible) return 0f
    val m = collapseMetric.coerceIn(0f, 1f)
    if (m > AUDIOBOOK_SOURCE_HANDOFF_THRESHOLD) return 0f
    return ((AUDIOBOOK_SOURCE_HANDOFF_THRESHOLD - m) / AUDIOBOOK_SOURCE_HANDOFF_THRESHOLD).coerceIn(0f, 1f)
}

@Immutable
internal data class AudiobookMorphVisualPhases(
    val originAlpha: Float,
    val ambientBgAlpha: Float,
    val playerContentAlpha: Float,
)

@Immutable
internal data class AppleMusicAudiobookPhases(
    val originAlpha: Float,
    val ambientBgAlpha: Float,
    val controlsAlpha: Float,
    val controlsOffsetYDp: Float,
)

private fun smoothStep01(edge0: Float, edge1: Float, x: Float): Float {
    if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Apple Music 4-layer transition phase curves driven by a single unified progress `p in [0, 1]`:
 * - `originAlpha`: mini-bar title/play controls fade out briskly across `0.00 -> 0.22` (and return
 *   in the final `0.22 -> 0.00` on close) while the independent flying cover carries the visual arc.
 * - `ambientBgAlpha`: opaque full-bleed dark cover ambient covers the mini-bar cleanly within the
 *   first `12%` (`0.00 -> 0.12`) with zero muddy translucent glass bubble phase.
 * - `controlsAlpha` & `controlsOffsetYDp`: 1:1 true-size player controls (ZERO `fitScale`) fade in
 *   elegantly across `0.42 -> 0.94` with a gentle `+26dp -> 0dp` rise on open so title/buttons never
 *   collide with the rising cover mid-flight; on close or live pull-down drag, they fade out early
 *   across `0.95 -> 0.50` so the flying cover commands focus.
 */
internal fun computeAppleMusicAudiobookPhases(
    progress: Float,
    isOpening: Boolean,
): AppleMusicAudiobookPhases {
    val p = progress.coerceIn(0f, 1f)
    val originAlpha = (1f - (p / 0.22f)).coerceIn(0f, 1f)
    val ambientBgAlpha = smoothStep01(0.00f, 0.12f, p)
    return if (isOpening) {
        val controlsAlpha = smoothStep01(0.42f, 0.94f, p)
        val controlsOffsetYDp = lerp(26f, 0f, controlsAlpha)
        AppleMusicAudiobookPhases(
            originAlpha = originAlpha,
            ambientBgAlpha = ambientBgAlpha,
            controlsAlpha = controlsAlpha,
            controlsOffsetYDp = controlsOffsetYDp,
        )
    } else {
        val controlsAlpha = smoothStep01(0.50f, 0.95f, p)
        val controlsOffsetYDp = lerp(18f, 0f, controlsAlpha)
        AppleMusicAudiobookPhases(
            originAlpha = originAlpha,
            ambientBgAlpha = ambientBgAlpha,
            controlsAlpha = controlsAlpha,
            controlsOffsetYDp = controlsOffsetYDp,
        )
    }
}

/**
 * Apple Music opaque rising sheet corner curve:
 * transitions smoothly from the mini-bar capsule radius into crisp iOS `28.dp` sheet corners,
 * then un-rounds cleanly to `0.dp` across the final `0.88 -> 1.00` edge-kissing stretch.
 */
internal fun computeAppleMusicSheetCornerPx(
    progress: Float,
    startCornerPx: Float,
    sheetTopCornerPx: Float,
): Float {
    val p = progress.coerceIn(0f, 1f)
    return when {
        p <= 0.20f -> lerp(startCornerPx, sheetTopCornerPx, smoothStep01(0f, 0.20f, p)).coerceAtLeast(0f)
        p <= 0.88f -> sheetTopCornerPx.coerceAtLeast(0f)
        else -> lerp(sheetTopCornerPx, 0f, smoothStep01(0.88f, 1.0f, p)).coerceAtLeast(0f)
    }
}

/**
 * Resolves the exact starting cover rect for the independent Apple Music flying cover layer:
 * uses measured `anchorCoverBoundsInRoot` when valid, or deterministically predicts the concentric
 * `26×36dp` left thumbnail inside `startSheetRect`.
 */
internal fun resolveAudiobookStartCoverRect(
    anchorCoverBoundsInRoot: Rect?,
    startSheetRect: Rect,
    density: Float,
): Rect {
    if (anchorCoverBoundsInRoot != null &&
        anchorCoverBoundsInRoot.width > 4f &&
        anchorCoverBoundsInRoot.height > 4f
    ) {
        return anchorCoverBoundsInRoot
    }
    val d = density.coerceAtLeast(0.5f)
    val coverW = 26f * d
    val coverH = 36f * d
    val left = startSheetRect.left + 14f * d
    val top = startSheetRect.center.y - coverH * 0.5f
    return Rect(
        left = left,
        top = top,
        right = left + coverW,
        bottom = top + coverH,
    )
}

/**
 * Pixel-accurate linear interpolation between start mini-bar thumbnail rect and target hero cover rect.
 */
internal fun interpolateAudiobookCoverRect(
    start: Rect,
    target: Rect,
    progress: Float,
): Rect {
    val p = progress.coerceIn(0f, 1f)
    return Rect(
        left = lerp(start.left, target.left, p),
        top = lerp(start.top, target.top, p),
        right = lerp(start.right, target.right, p),
        bottom = lerp(start.bottom, target.bottom, p),
    )
}

@Immutable
internal data class LiquidAudiobookMorphPhases(
    val originAlpha: Float,
    val glassShellAlpha: Float,
    val ambientBgAlpha: Float,
    val coverInsideAlpha: Float,
    val controlsAlpha: Float,
    val controlsOffsetYDp: Float,
    val opticalRimAlpha: Float,
)

/**
 * Only `HomeMiniBar` has a physical cover thumbnail in the source capsule (`26×36dp`);
 * `ReaderStrip` inside `ReaderScreen` has no cover thumbnail, so mounting an external flying cover
 * causes a phantom thumbnail to poke outside the morphing shell and collide with the ReaderDock cover.
 */
internal fun shouldShowAudiobookFlyingCover(originStyle: AudiobookMorphOriginStyle): Boolean =
    originStyle == AudiobookMorphOriginStyle.HomeMiniBar

/**
 * SQuartor iOS 27 Liquid Glass elastic morph phase curves driven by decoupled spring progress `p in [0, 1]`:
 * - Opening: launches as a translucent frosted Liquid Glass droplet with luminous specular rim,
 *   rapidly dissolves origin text (`0.00 -> 0.20`), blooms the rich cover-ambient interior smoothly
 *   across `0.18 -> 0.64`, and scales in the Hero cover (`0.16 -> 0.66`) + controls (`0.32 -> 0.86`).
 * - Closing / interactive pull-down: controls fade out early (`0.88 -> 0.44`), dark ambient retreats
 *   cleanly back to translucent crystal glass (`0.68 -> 0.16`) so the morphing capsule never looks
 *   like an opaque black brick crushing the ReaderDock, then settles back into the origin strip.
 */
internal fun computeLiquidAudiobookMorphPhases(
    progress: Float,
    isOpening: Boolean,
): LiquidAudiobookMorphPhases {
    val p = progress.coerceIn(0f, 1f)
    val opticalRimAlpha = 1f - smoothStep01(0.86f, 0.99f, p)
    return if (isOpening) {
        val originAlpha = (1f - (p / 0.20f)).coerceIn(0f, 1f)
        val ambientBgAlpha = smoothStep01(0.18f, 0.64f, p)
        val glassShellAlpha = (1f - smoothStep01(0.32f, 0.72f, p)).coerceIn(0f, 1f)
        val coverInsideAlpha = smoothStep01(0.16f, 0.66f, p)
        val controlsAlpha = smoothStep01(0.32f, 0.86f, p)
        val controlsOffsetYDp = lerp(24f, 0f, controlsAlpha)
        LiquidAudiobookMorphPhases(
            originAlpha = originAlpha,
            glassShellAlpha = glassShellAlpha,
            ambientBgAlpha = ambientBgAlpha,
            coverInsideAlpha = coverInsideAlpha,
            controlsAlpha = controlsAlpha,
            controlsOffsetYDp = controlsOffsetYDp,
            opticalRimAlpha = opticalRimAlpha,
        )
    } else {
        val originAlpha = (1f - (p / 0.22f)).coerceIn(0f, 1f)
        val ambientBgAlpha = smoothStep01(0.16f, 0.68f, p)
        val glassShellAlpha = (1f - smoothStep01(0.34f, 0.76f, p)).coerceIn(0f, 1f)
        val coverInsideAlpha = smoothStep01(0.28f, 0.74f, p)
        val controlsAlpha = smoothStep01(0.44f, 0.88f, p)
        val controlsOffsetYDp = lerp(18f, 0f, controlsAlpha)
        LiquidAudiobookMorphPhases(
            originAlpha = originAlpha,
            glassShellAlpha = glassShellAlpha,
            ambientBgAlpha = ambientBgAlpha,
            coverInsideAlpha = coverInsideAlpha,
            controlsAlpha = controlsAlpha,
            controlsOffsetYDp = controlsOffsetYDp,
            opticalRimAlpha = opticalRimAlpha,
        )
    }
}

/**
 * Legacy visual phase curve retained for source compatibility with earlier unit tests.
 */
internal fun computeAudiobookMorphVisualPhases(
    bT: Float,
    isOpening: Boolean,
): AudiobookMorphVisualPhases {
    val t = bT.coerceIn(0f, 1f)
    return if (isOpening) {
        val originAlpha = (1f - (t / 0.22f)).coerceIn(0f, 1f)
        val ambientBgAlpha = if (t <= 0.18f) 0f else smoothStep01(0.18f, 0.68f, t)
        val playerContentAlpha = smoothStep01(0.28f, 0.72f, t)
        AudiobookMorphVisualPhases(
            originAlpha = originAlpha,
            ambientBgAlpha = ambientBgAlpha,
            playerContentAlpha = playerContentAlpha,
        )
    } else {
        val playerContentAlpha = smoothStep01(0.44f, 0.88f, t)
        val ambientBgAlpha = smoothStep01(0.36f, 0.84f, t)
        val originAlpha = ((0.32f - t) / (0.32f - 0.06f)).coerceIn(0f, 1f)
        AudiobookMorphVisualPhases(
            originAlpha = originAlpha,
            ambientBgAlpha = ambientBgAlpha,
            playerContentAlpha = playerContentAlpha,
        )
    }
}

/**
 * Legacy corner curve retained for source compatibility with earlier unit tests.
 */
internal fun computeAudiobookMorphCornerPx(
    bT: Float,
    startCornerPx: Float,
    midCornerPx: Float,
    dragDismiss: Float,
    maxDragCornerPx: Float,
): Float {
    val t = bT.coerceIn(0f, 1f)
    val targetEdgePx = dragDismiss.coerceIn(0f, 1f) * maxDragCornerPx
    return if (t <= 0.78f) {
        lerp(startCornerPx, midCornerPx, t / 0.78f).coerceAtLeast(0f)
    } else {
        lerp(midCornerPx, targetEdgePx, smoothStep01(0.78f, 1.0f, t)).coerceAtLeast(0f)
    }
}

/**
 * Full-screen 120Hz 1:1 Apple Music Audiobook Player overlay:
 * - Single unified progress `p = (expandAnim.value - dragDismissFraction).coerceIn(0f, 1f)` with
 *   high-damping iOS springs (`open: 0.90/360`, `close: 0.94/420`), interruptible pull-down drag,
 *   and real-time reporting to `expandProgressState` for underlying app modal recession (`1.00 -> 0.94`).
 * - Zero per-frame Measure/Layout/Recomposition during flight:
 *   - Layer 1 rising sheet stays fixed `fillMaxSize()` and clips purely in draw phase via reusable `Path`;
 *   - Layer 2 flying cover stays fixed at `targetCoverRect` size and transforms purely in `graphicsLayer`
 *     + reusable `clipPath` + `0.05ms` `PrebakedOuterShadow` (0 `.shadow()` rebuilds, 0 recompositions);
 *   - Layer 3 heavy controls defer mount by 1 vsync (`withFrameNanos`) so Frame 0 lifts off in `<2ms`;
 *   - Internal `glassBackdrop(playerBackdrop)` attaches ONLY when an active tray popover is open (0 FBOs during flight/idle).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudiobookPlayerFullScreenOverlay(
    visible: Boolean,
    state: AudiobookPlaybackState,
    fallbackBook: BookEntry?,
    palette: AppPalette,
    anchorBoundsInRoot: Rect? = null,
    onCollapseMorphFinished: () -> Unit = {},
    onMinimize: () -> Unit,
    onStopAndClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipSentence: (Int) -> Unit,
    onSkipChapter: (Int) -> Unit,
    onSeekSentence: (Int) -> Unit,
    onSetSpeechRate: (Float) -> Unit,
    onSetSleepTimer: (Int?, Boolean) -> Unit,
    onSelectVoice: (String?) -> Unit,
    onSetFollowHighlight: (Boolean) -> Unit,
    sourceCapsuleAlphaState: MutableFloatState? = null,
    backdrop: GlassBackdrop? = null,
    originStyle: AudiobookMorphOriginStyle = AudiobookMorphOriginStyle.HomeMiniBar,
    originIsLight: Boolean = palette.isLight,
    modifier: Modifier = Modifier,
    anchorCoverBoundsInRoot: Rect? = null,
    expandProgressState: MutableFloatState? = null,
) {
    // Suppress unused parameter warning while preserving full signature compatibility
    @Suppress("UNUSED_VARIABLE")
    val legacyBackdropRef = backdrop

    // Decoupled elastic Liquid Glass springs (matching ReaderMorphingSheetHost DNA):
    // width expands slightly ahead of height with authentic underdamped inertial overshoot & rebound!
    val widthAnim = remember { Animatable(if (visible) 1f else 0f) }
    val heightAnim = remember { Animatable(if (visible) 1f else 0f) }
    val dragOffsetY = remember { Animatable(0f) }
    val dragSpanPxHolder = remember { floatArrayOf(360f) }
    val releaseVelocityYHolder = remember { floatArrayOf(0f) }

    var mounted by remember { mutableStateOf(visible) }
    var cachedState by remember { mutableStateOf(state) }
    var cachedFallbackBook by remember { mutableStateOf(fallbackBook) }
    var cachedAnchor by remember { mutableStateOf(anchorBoundsInRoot) }
    var cachedCoverAnchor by remember { mutableStateOf(anchorCoverBoundsInRoot) }
    var cachedOriginStyle by remember { mutableStateOf(originStyle) }
    var cachedOriginIsLight by remember { mutableStateOf(originIsLight) }
    var measuredHeroCoverRect by remember { mutableStateOf<Rect?>(null) }

    if (visible) {
        mounted = true
        cachedState = state
        if (fallbackBook != null) cachedFallbackBook = fallbackBook
        if (anchorBoundsInRoot != null) cachedAnchor = anchorBoundsInRoot
        if (anchorCoverBoundsInRoot != null) cachedCoverAnchor = anchorCoverBoundsInRoot
        cachedOriginStyle = originStyle
        cachedOriginIsLight = originIsLight
    } else {
        if (anchorBoundsInRoot != null) cachedAnchor = anchorBoundsInRoot
        if (anchorCoverBoundsInRoot != null) cachedCoverAnchor = anchorCoverBoundsInRoot
    }

    // Synchronous Frame-0 source-capsule hide so GlobalAudiobookMiniBar / ReaderChapterTitleStrip
    // vanishes on the exact same frame the elastic Liquid Glass shell takes over.
    if (visible && sourceCapsuleAlphaState != null && sourceCapsuleAlphaState.floatValue != 0f) {
        sourceCapsuleAlphaState.floatValue = 0f
    }
    if (!mounted && !visible) {
        if (sourceCapsuleAlphaState != null && sourceCapsuleAlphaState.floatValue != 1f) {
            sourceCapsuleAlphaState.floatValue = 1f
        }
        if (expandProgressState != null && expandProgressState.floatValue != 0f) {
            expandProgressState.floatValue = 0f
        }
    }

    fun currentDragDismissFraction(): Float {
        val span = dragSpanPxHolder[0].coerceAtLeast(180f)
        return (dragOffsetY.value / span).coerceIn(0f, 1f)
    }

    fun currentRawWidthP(): Float = widthAnim.value - currentDragDismissFraction() * 0.88f

    fun currentRawHeightP(): Float = heightAnim.value - currentDragDismissFraction()

    fun currentEffectiveP(): Float =
        ((currentRawWidthP().coerceIn(0f, 1f) + currentRawHeightP().coerceIn(0f, 1f)) * 0.5f).coerceIn(0f, 1f)

    fun currentCollapseMetric(): Float =
        maxOf(currentRawWidthP().coerceIn(0f, 1f), currentRawHeightP().coerceIn(0f, 1f))

    val latestVisible by rememberUpdatedState(visible)
    val latestMounted by rememberUpdatedState(mounted)
    LaunchedEffect(sourceCapsuleAlphaState, expandProgressState) {
        if (sourceCapsuleAlphaState == null && expandProgressState == null) return@LaunchedEffect
        snapshotFlow {
            val coveredP = minOf(currentRawWidthP(), currentRawHeightP()).coerceIn(0f, 1f)
            val handoffAlpha = computeAudiobookSourceCapsuleAlpha(
                visible = latestVisible,
                mounted = latestMounted,
                collapseMetric = currentCollapseMetric(),
            )
            coveredP to handoffAlpha
        }.collect { (coveredP, handoffAlpha) ->
            expandProgressState?.floatValue = if (latestMounted) coveredP else 0f
            sourceCapsuleAlphaState?.floatValue = handoffAlpha
        }
    }
    DisposableEffect(sourceCapsuleAlphaState, expandProgressState) {
        onDispose {
            sourceCapsuleAlphaState?.floatValue = 1f
            expandProgressState?.floatValue = 0f
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            mounted = true
            sourceCapsuleAlphaState?.floatValue = 0f
            releaseVelocityYHolder[0] = 0f
            if (dragOffsetY.value > 0.5f) {
                val resumeW = currentRawWidthP().coerceIn(0f, 1f)
                val resumeH = currentRawHeightP().coerceIn(0f, 1f)
                widthAnim.snapTo(resumeW)
                heightAnim.snapTo(resumeH)
                dragOffsetY.snapTo(0f)
            }
            kotlinx.coroutines.coroutineScope {
                val wJob = launch {
                    widthAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.72f,
                            stiffness = 420f,
                            visibilityThreshold = 0.0005f,
                        ),
                    )
                }
                val hJob = launch {
                    heightAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.75f,
                            stiffness = 290f,
                            visibilityThreshold = 0.0005f,
                        ),
                    )
                }
                wJob.join()
                hJob.join()
            }
        } else if (mounted) {
            // Seamlessly fold any active live pull-down offset & downward fling velocity into the
            // decoupled elastic close springs so exit carries authentic physical momentum & settle rebound!
            val span = dragSpanPxHolder[0].coerceAtLeast(180f)
            val initCloseVelH = -(releaseVelocityYHolder[0] / span).coerceIn(0f, 8f)
            releaseVelocityYHolder[0] = 0f
            if (dragOffsetY.value > 0.5f) {
                val startW = currentRawWidthP().coerceIn(0f, 1f)
                val startH = currentRawHeightP().coerceIn(0f, 1f)
                widthAnim.snapTo(startW)
                heightAnim.snapTo(startH)
                dragOffsetY.snapTo(0f)
            }
            kotlinx.coroutines.coroutineScope {
                val wJob = launch {
                    widthAnim.animateTo(
                        targetValue = 0f,
                        initialVelocity = initCloseVelH * 0.65f,
                        animationSpec = spring(
                            dampingRatio = 0.78f,
                            stiffness = 460f,
                            visibilityThreshold = 0.0005f,
                        ),
                    )
                }
                val hJob = launch {
                    heightAnim.animateTo(
                        targetValue = 0f,
                        initialVelocity = initCloseVelH,
                        animationSpec = spring(
                            dampingRatio = 0.76f,
                            stiffness = 380f,
                            visibilityThreshold = 0.0005f,
                        ),
                    )
                }
                wJob.join()
                hJob.join()
            }
            dragOffsetY.snapTo(0f)
            mounted = false
            expandProgressState?.floatValue = 0f
            sourceCapsuleAlphaState?.floatValue = 1f
            onCollapseMorphFinished()
        }
    }

    if (!mounted) return

    // 1-frame deferred body mount matching ReaderMorphingSheetHost: opening Frame 0 has
    // controlsAlpha == 0f (until p = 0.42f), so deferring heavy player composition by 1 vsync
    // ensures <2ms Frame-0 liftoff with zero visual delay.
    var bodyMounted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        bodyMounted = true
    }

    val activeState = if (visible) state else cachedState
    val activeFallbackBook = if (visible) fallbackBook else cachedFallbackBook
    val activeAnchor = anchorBoundsInRoot ?: cachedAnchor
    val activeCoverAnchor = anchorCoverBoundsInRoot ?: cachedCoverAnchor
    val activeOriginStyle = if (visible) originStyle else cachedOriginStyle
    val activeOriginIsLight = if (visible) originIsLight else cachedOriginIsLight

    BackHandler(enabled = visible) {
        onMinimize()
    }

    val book = activeState.book ?: activeFallbackBook
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current

    if (!powerSave) {
        remember { PrebakedOuterShadow.getBitmap() }
    }

    var lyricsMode by remember { mutableStateOf(false) }
    var activeTray by remember { mutableStateOf(AudiobookPlayerTray.None) }

    val isTransitioning by remember {
        derivedStateOf {
            val wP = currentRawWidthP()
            val hP = currentRawHeightP()
            (wP > 0.005f && wP < 0.995f) ||
                (hP > 0.005f && hP < 0.995f) ||
                kotlin.math.abs(hP - 1f) > 0.004f
        }
    }

    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    val coverAmbient = rememberAudiobookCoverAmbientState(
        book = book,
        isPlaying = activeState.isPlaying,
        palette = palette,
        surfaceMaterial = surfaceMaterial,
        powerSave = powerSave,
        isTransitioning = isTransitioning,
    )
    val thumbBitmap = coverAmbient.thumbBitmap
    val coverBitmap = coverAmbient.coverBitmap
    val ambientCoverBitmap = coverAmbient.ambientCoverBitmap
    val playerColors = coverAmbient.playerColors
    val breathPhase = coverAmbient.breathPhase

    // Internal Vitro backdrop attached ONLY when a tray popover is actively open (0 fullscreen FBOs during flight/idle!)
    val attachPlayerBackdrop = !powerSave &&
        surfaceMaterial.usesRealtimeBackdrop &&
        !isTransitioning &&
        activeTray != AudiobookPlayerTray.None
    val playerBackdrop = if (!powerSave && surfaceMaterial.usesRealtimeBackdrop) {
        rememberGlassBackdrop()
    } else {
        null
    }

    // Translucent Liquid Glass morph shell base tint (matches ReaderDock / HomeMiniBar crystal look
    // instead of a 97% solid dark brick crushing the underlying ReaderDock!)
    val liquidGlassShellTint = if (activeOriginIsLight) {
        Color(0xFFF4F6FB).copy(alpha = 0.64f)
    } else {
        Color(0xFF1A1D28).copy(alpha = 0.68f)
    }
    val liquidGlassRimBrush = remember(activeOriginIsLight) {
        if (activeOriginIsLight) {
            Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = 0.78f),
                0.35f to Color.White.copy(alpha = 0.22f),
                1.00f to Color.Black.copy(alpha = 0.10f),
            )
        } else {
            Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = 0.46f),
                0.36f to Color.White.copy(alpha = 0.12f),
                1.00f to Color.White.copy(alpha = 0.22f),
            )
        }
    }
    val liquidGlassSheenBrush = remember(activeOriginIsLight) {
        Brush.verticalGradient(
            0.00f to Color.White.copy(alpha = if (activeOriginIsLight) 0.26f else 0.13f),
            0.42f to Color.White.copy(alpha = 0.03f),
            1.00f to Color.Transparent,
        )
    }
    val hasRealOriginCover = shouldShowAudiobookFlyingCover(activeOriginStyle)

    val originDissolveVisible by remember {
        derivedStateOf {
            currentEffectiveP() < 0.26f
        }
    }
    val flyingCoverMounted by remember(hasRealOriginCover) {
        derivedStateOf {
            hasRealOriginCover && currentEffectiveP() < 0.995f
        }
    }

    val dismissThresholdPx = with(density) { 112.dp.toPx() }
    val swipeDownDismissModifier = Modifier.pointerInput(dismissThresholdPx) {
        val velocityTracker = VelocityTracker()
        detectVerticalDragGestures(
            onDragStart = { velocityTracker.resetTracking() },
            onDragEnd = {
                val vy = velocityTracker.calculateVelocity().y
                if (dragOffsetY.value > dismissThresholdPx || (dragOffsetY.value > dismissThresholdPx * 0.35f && vy > 880f)) {
                    releaseVelocityYHolder[0] = vy.coerceAtLeast(0f)
                    onMinimize()
                } else {
                    scope.launch {
                        dragOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.74f, stiffness = 380f),
                        )
                    }
                }
            },
            onDragCancel = {
                scope.launch {
                    dragOffsetY.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 380f),
                    )
                }
            },
            onVerticalDrag = { change, dragAmount ->
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                scope.launch { dragOffsetY.snapTo((dragOffsetY.value + dragAmount).coerceAtLeast(0f)) }
            },
        )
    }

    LaunchedEffect(visible) {
        if (!visible) activeTray = AudiobookPlayerTray.None
    }

    val reusableSheetClipPath = remember { Path() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val p = currentEffectiveP()
                // Subtle darkening scrim behind the receding underlying app card
                val scrimAlpha = (0.36f * smoothStep01(0.05f, 0.70f, p)).coerceIn(0f, 0.38f)
                if (scrimAlpha > 0.002f) {
                    drawRect(Color.Black.copy(alpha = scrimAlpha))
                }
            },
    ) {
        val fullRootW = constraints.maxWidth.coerceAtLeast(1)
        val fullRootH = constraints.maxHeight.coerceAtLeast(1)
        val rootWf = fullRootW.toFloat()
        val rootHf = fullRootH.toFloat()
        dragSpanPxHolder[0] = (rootHf * 0.45f).coerceAtLeast(dismissThresholdPx * 2.2f)

        val fallbackW = (rootWf - with(density) { 40.dp.toPx() }).coerceAtLeast(180f)
        val fallbackH = with(density) { 54.dp.toPx() }
        val startRect = activeAnchor?.takeIf { it.width > 12f && it.height > 12f } ?: Rect(
            left = (rootWf - fallbackW) * 0.5f,
            top = rootHf - fallbackH - with(density) { 36.dp.toPx() },
            right = (rootWf + fallbackW) * 0.5f,
            bottom = rootHf - with(density) { 36.dp.toPx() },
        )
        val startCornerPx = (minOf(startRect.width, startRect.height) * 0.5f)
            .coerceAtLeast(with(density) { 24.dp.toPx() })
        val sheetTopCornerPx = with(density) { 32.dp.toPx() }
        val opticalRimStroke = remember(density) { Stroke(width = with(density) { 1.15.dp.toPx() }) }

        // Deterministic Frame-0 fallback hero cover rect matching AudiobookSharedCoverLyricsStage
        val predictedHeroCoverRect = remember(fullRootW, fullRootH, topInset, bottomInset, activeState.isPlaying, density) {
            with(density) {
                val padH = 24.dp.toPx()
                val topUsed = topInset.toPx() + 10.dp.toPx() + 55.dp.toPx() + 10.dp.toPx()
                val bottomUsed = bottomInset.toPx() + 18.dp.toPx() + 236.dp.toPx() + 10.dp.toPx()
                val stageW = (rootWf - padH * 2f).coerceAtLeast(120f)
                val stageH = (rootHf - topUsed - bottomUsed).coerceAtLeast(180f)
                val maxHeroH = (stageH - 144.dp.toPx()).coerceIn(160.dp.toPx(), 322.dp.toPx())
                val maxHeroW = (stageW * 0.68f).coerceAtMost(maxHeroH * 0.70f)
                val heroW = maxHeroW.coerceAtLeast(116.dp.toPx())
                val heroH = (heroW / 0.70f).coerceAtMost(maxHeroH)
                val scale = if (activeState.isPlaying) 1.0f else 0.84f
                val scaledW = heroW * scale
                val scaledH = heroH * scale
                val heroCx = padH + stageW * 0.5f
                val heroTop = topUsed + ((stageH - heroH - 124.dp.toPx()) * 0.44f).coerceAtLeast(6.dp.toPx())
                val heroCy = heroTop + heroH * 0.5f
                Rect(
                    left = heroCx - scaledW * 0.5f,
                    top = heroCy - scaledH * 0.5f,
                    right = heroCx + scaledW * 0.5f,
                    bottom = heroCy + scaledH * 0.5f,
                )
            }
        }
        val startCoverRect = remember(activeCoverAnchor, startRect, density) {
            resolveAudiobookStartCoverRect(
                anchorCoverBoundsInRoot = activeCoverAnchor,
                startSheetRect = startRect,
                density = density.density,
            )
        }
        val targetCoverRect = measuredHeroCoverRect ?: predictedHeroCoverRect

        fun currentIsOpeningPhase(): Boolean = latestVisible && dragOffsetY.value <= 1f

        fun currentPhases(): LiquidAudiobookMorphPhases = computeLiquidAudiobookMorphPhases(
            progress = currentEffectiveP(),
            isOpening = currentIsOpeningPhase(),
        )

        fun currentSourceAlpha(): Float = computeAudiobookSourceCapsuleAlpha(
            visible = latestVisible,
            mounted = latestMounted,
            collapseMetric = currentCollapseMetric(),
        )

        fun computeMorphShellRect(maxW: Float, maxH: Float): Rect {
            // Decoupled width vs height springs with subtle negative-overshoot settle cushion on close
            val wP = currentRawWidthP().coerceIn(-0.025f, 1.04f)
            val hP = currentRawHeightP().coerceIn(-0.025f, 1.04f)
            val curW = lerp(startRect.width, maxW, wP).coerceIn(24f, maxW)
            val curH = lerp(startRect.height, maxH, hP).coerceIn(24f, maxH)
            val curCx = lerp(startRect.center.x, maxW * 0.5f, wP.coerceIn(0f, 1f))
            val curLeft = (curCx - curW * 0.5f).coerceIn(0f, (maxW - curW).coerceAtLeast(0f))
            val curBottom = lerp(startRect.bottom, maxH, hP.coerceIn(-0.02f, 1f)).coerceIn(curH, maxH)
            val curTop = (curBottom - curH).coerceIn(0f, (maxH - curH).coerceAtLeast(0f))
            return Rect(curLeft, curTop, curLeft + curW, curTop + curH)
        }

        val controlsAlphaProvider = remember { { currentPhases().controlsAlpha } }
        val controlsOffsetYPxProvider = remember(density) {
            { currentPhases().controlsOffsetYDp * density.density }
        }
        val heroCoverVisibilityProvider = remember(hasRealOriginCover) {
            {
                if (hasRealOriginCover) {
                    if (currentEffectiveP() < 0.995f) 0f else 1f
                } else {
                    currentPhases().coverInsideAlpha
                }
            }
        }

        // =========================================================================
        // Layer 1 & Layer 3: Zero-Relayout Elastic Liquid Glass Morph Sheet + 1:1 Controls
        // Decoupled width/height underdamped springs + translucent crystal shell + optical rim!
        // =========================================================================
        val stateNow = activeState
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    if (powerSave) return@drawBehind
                    val p = currentEffectiveP()
                    val shellAlpha = (1f - currentSourceAlpha()).coerceIn(0f, 1f)
                    val flightArc = sin(p * PI.toFloat()).coerceIn(0f, 1f)
                    val shadowWeight = maxOf(flightArc, if (p < 0.98f && p > 0.02f) 0.48f else 0f) * shellAlpha
                    if (shadowWeight > 0.01f) {
                        val rect = computeMorphShellRect(size.width, size.height)
                        val corner = computeAppleMusicSheetCornerPx(p, startCornerPx, sheetTopCornerPx)
                            .coerceIn(0f, minOf(rect.width, rect.height) * 0.5f)
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = rect.left,
                            top = rect.top,
                            width = rect.width,
                            height = rect.height,
                            spreadPx = lerp(10.dp.toPx(), 24.dp.toPx(), p),
                            tint = Color.Black,
                            alpha = 0.34f * shadowWeight,
                            cornerRadiusPx = corner,
                        )
                    }
                }
                .graphicsLayer {
                    alpha = (1f - currentSourceAlpha()).coerceIn(0f, 1f)
                }
                .drawWithContent {
                    val p = currentEffectiveP()
                    val hRaw = currentRawHeightP()
                    val wRaw = currentRawWidthP()
                    val isFullSettled = p >= 0.996f &&
                        kotlin.math.abs(hRaw - 1f) < 0.004f &&
                        kotlin.math.abs(wRaw - 1f) < 0.004f &&
                        dragOffsetY.value <= 0.5f
                    if (isFullSettled) {
                        drawContent()
                    } else {
                        val rect = computeMorphShellRect(size.width, size.height)
                        val corner = computeAppleMusicSheetCornerPx(p, startCornerPx, sheetTopCornerPx)
                            .coerceIn(0f, minOf(rect.width, rect.height) * 0.5f)
                        reusableSheetClipPath.rewind()
                        reusableSheetClipPath.addRoundRect(
                            RoundRect(
                                left = rect.left,
                                top = rect.top,
                                right = rect.right,
                                bottom = rect.bottom,
                                cornerRadius = CornerRadius(corner, corner),
                            ),
                        )
                        val phases = currentPhases()
                        clipPath(reusableSheetClipPath) {
                            this@drawWithContent.drawContent()
                            // Luminous top-inner Liquid Glass optical lens sheen while shell is translucent
                            if (phases.glassShellAlpha > 0.01f) {
                                drawRect(
                                    brush = liquidGlassSheenBrush,
                                    topLeft = rect.topLeft,
                                    size = rect.size,
                                    alpha = phases.glassShellAlpha,
                                )
                            }
                        }
                        // Crisp iOS 27 Liquid Glass specular rim stroke around the morphing droplet
                        if (phases.opticalRimAlpha > 0.01f) {
                            drawPath(
                                path = reusableSheetClipPath,
                                brush = liquidGlassRimBrush,
                                alpha = phases.opticalRimAlpha,
                                style = opticalRimStroke,
                            )
                        }
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (activeTray != AudiobookPlayerTray.None) activeTray = AudiobookPlayerTray.None
                    },
                ),
        ) {
            // Translucent frosted Liquid Glass shell base during elastic inflation/deflation
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = currentPhases().glassShellAlpha
                    }
                    .background(liquidGlassShellTint),
            )

            // Layer 1: Full-bleed cover ambient backdrop blooming smoothly INSIDE the Liquid Glass shell
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = currentPhases().ambientBgAlpha
                    }
                    .then(
                        if (attachPlayerBackdrop && playerBackdrop != null) {
                            Modifier.glassBackdrop(playerBackdrop)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                AudiobookBreathingAmbientCanvas(
                    colors = playerColors,
                    coverBitmap = ambientCoverBitmap,
                    phase = breathPhase,
                    surfaceMaterial = surfaceMaterial,
                    powerSave = powerSave,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Mini-bar / ReaderStrip quick dissolve at exact startRect
            if (originDissolveVisible) {
                val startWidthDp = with(density) { startRect.width.toDp() }
                val startHeightDp = with(density) { startRect.height.toDp() }
                AudiobookOriginCapsuleDissolveLayer(
                    book = book,
                    state = stateNow,
                    palette = palette,
                    originStyle = activeOriginStyle,
                    originIsLight = activeOriginIsLight,
                    modifier = Modifier
                        .offset { IntOffset(startRect.left.roundToInt(), startRect.top.roundToInt()) }
                        .size(width = startWidthDp, height = startHeightDp)
                        .graphicsLayer {
                            alpha = currentPhases().originAlpha
                        },
                )
            }

            // Layer 3: Full-screen player UI with subtle elastic spring scale-in & overshoot rebound!
            if (bodyMounted) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val hRaw = currentRawHeightP()
                            val p = currentEffectiveP()
                            // Elastic inflation during open/close + visible spring overshoot (> 1f) at top settle!
                            val baseScale = lerp(0.90f, 1.0f, smoothStep01(0.14f, 0.92f, p))
                            val overshoot = (hRaw - 1f).coerceIn(-0.02f, 0.05f)
                            val elasticScale = (baseScale + overshoot * 0.42f).coerceIn(0.86f, 1.035f)
                            scaleX = elasticScale
                            scaleY = elasticScale
                            translationY = -overshoot * 24.dp.toPx()
                            transformOrigin = TransformOrigin(0.5f, 0.72f)
                        }
                        .padding(
                            start = 24.dp,
                            end = 24.dp,
                            top = topInset + 10.dp,
                            bottom = bottomInset + 18.dp,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AudiobookPlayerContentBody(
                        book = book,
                        coverBitmap = coverBitmap,
                        state = stateNow,
                        palette = palette,
                        colors = playerColors,
                        backdrop = if (attachPlayerBackdrop) playerBackdrop else null,
                        lyricsMode = lyricsMode,
                        activeTray = activeTray,
                        swipeDownDismissModifier = swipeDownDismissModifier,
                        onMinimize = onMinimize,
                        onStopAndClose = onStopAndClose,
                        onLyricsModeChange = { lyricsMode = it },
                        onActiveTrayChange = { activeTray = it },
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipSentence = onSkipSentence,
                        onSkipChapter = onSkipChapter,
                        onSeekSentence = onSeekSentence,
                        onSetSpeechRate = onSetSpeechRate,
                        onSetSleepTimer = onSetSleepTimer,
                        onSelectVoice = onSelectVoice,
                        onSetFollowHighlight = onSetFollowHighlight,
                        controlsAlphaProvider = controlsAlphaProvider,
                        controlsOffsetYPxProvider = controlsOffsetYPxProvider,
                        coverVisibilityProvider = heroCoverVisibilityProvider,
                        onHeroCoverBoundsInRoot = { measuredRect ->
                            if (currentEffectiveP() >= 0.98f &&
                                !lyricsMode &&
                                measuredRect.width >= 80f &&
                                measuredRect.height >= 80f
                            ) {
                                measuredHeroCoverRect = measuredRect
                            }
                        },
                    )
                }
            }
        }

        // =========================================================================
        // Layer 2: Independent Zero-Recomposition Shared-Element Flying Cover
        // Fixed measure at targetCoverRect + pure graphicsLayer/clipPath + PrebakedOuterShadow!
        // =========================================================================
        if (flyingCoverMounted) {
            AudiobookFlyingCoverLayer(
                book = book,
                coverBitmap = coverBitmap ?: thumbBitmap,
                colors = playerColors,
                startCoverRect = startCoverRect,
                targetCoverRect = targetCoverRect,
                powerSave = powerSave,
                progressProvider = { currentEffectiveP() },
                sourceAlphaProvider = { currentSourceAlpha() },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun AudiobookFlyingCoverLayer(
    book: BookEntry?,
    coverBitmap: ImageBitmap?,
    colors: AudioPlayerThemeColors,
    startCoverRect: Rect,
    targetCoverRect: Rect,
    powerSave: Boolean,
    progressProvider: () -> Float,
    sourceAlphaProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val bookTitle = book?.title?.let(::cleanBookTitle) ?: "正在听书"
    val authorText = book?.author?.takeIf { it.isNotBlank() && it != "未知作者" }
    val showImage = coverBitmap != null && book?.format != BookFormat.txt

    val targetW = targetCoverRect.width.coerceAtLeast(16f)
    val targetH = targetCoverRect.height.coerceAtLeast(16f)
    val targetWDp = with(density) { targetW.toDp() }
    val targetHDp = with(density) { targetH.toDp() }
    val reusableCoverClipPath = remember { Path() }

    // Zero per-frame recomposition: progressProvider() is read EXCLUSIVELY in drawBehind / graphicsLayer / drawWithContent!
    Box(
        modifier = modifier
            .drawBehind {
                if (powerSave) return@drawBehind
                val p = progressProvider().coerceIn(0f, 1f)
                val shellVis = (1f - sourceAlphaProvider()).coerceIn(0f, 1f)
                if (p >= 0.995f || shellVis <= 0.004f) return@drawBehind
                val flyRect = interpolateAudiobookCoverRect(startCoverRect, targetCoverRect, p)
                if (flyRect.width > 2f && flyRect.height > 2f) {
                    val cornerPx = lerp(8.dp.toPx(), 14.dp.toPx(), p)
                    PrebakedOuterShadow.draw(
                        scope = this,
                        left = flyRect.left,
                        top = flyRect.top,
                        width = flyRect.width,
                        height = flyRect.height,
                        spreadPx = lerp(6.dp.toPx(), 24.dp.toPx(), p),
                        tint = Color.Black,
                        alpha = lerp(0.18f, 0.42f, p) * shellVis,
                        cornerRadiusPx = cornerPx,
                    )
                }
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = targetWDp, height = targetHDp)
                .graphicsLayer {
                    val p = progressProvider().coerceIn(0f, 1f)
                    val shellVis = (1f - sourceAlphaProvider()).coerceIn(0f, 1f)
                    val flyRect = interpolateAudiobookCoverRect(startCoverRect, targetCoverRect, p)
                    translationX = flyRect.left
                    translationY = flyRect.top
                    scaleX = (flyRect.width / targetW).coerceAtLeast(0.05f)
                    scaleY = (flyRect.height / targetH).coerceAtLeast(0.05f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    alpha = if (p >= 0.995f) 0f else shellVis
                }
                .drawWithContent {
                    val p = progressProvider().coerceIn(0f, 1f)
                    val flyRect = interpolateAudiobookCoverRect(startCoverRect, targetCoverRect, p)
                    val sx = (flyRect.width / targetW).coerceAtLeast(0.05f)
                    val sy = (flyRect.height / targetH).coerceAtLeast(0.05f)
                    val cornerPx = lerp(8.dp.toPx(), 14.dp.toPx(), p)
                    val rx = (cornerPx / sx).coerceIn(0f, size.width * 0.5f)
                    val ry = (cornerPx / sy).coerceIn(0f, size.height * 0.5f)
                    reusableCoverClipPath.rewind()
                    reusableCoverClipPath.addRoundRect(
                        RoundRect(
                            left = 0f,
                            top = 0f,
                            right = size.width,
                            bottom = size.height,
                            cornerRadius = CornerRadius(rx, ry),
                        ),
                    )
                    clipPath(reusableCoverClipPath) {
                        this@drawWithContent.drawContent()
                    }
                }
                .background(colors.coverPrimary.copy(alpha = 0.34f)),
        ) {
            if (showImage && coverBitmap != null) {
                Image(
                    bitmap = coverBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    colors.coverPrimary.copy(alpha = 0.90f),
                                    lerpColor(colors.coverSecondary, Color(0xFF141622), 0.60f),
                                ),
                            ),
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier
                            .size(48.dp)
                            .graphicsLayer {
                                val p = progressProvider().coerceIn(0f, 1f)
                                alpha = (1f - smoothStep01(0.35f, 0.60f, p)).coerceIn(0f, 1f)
                            },
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .padding(16.dp)
                            .graphicsLayer {
                                val p = progressProvider().coerceIn(0f, 1f)
                                alpha = smoothStep01(0.45f, 0.85f, p)
                            },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoStories,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(26.dp),
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                        Text(
                            text = bookTitle,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (authorText != null) {
                            Text(
                                text = authorText,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudiobookOriginCapsuleDissolveLayer(
    book: BookEntry?,
    state: AudiobookPlaybackState,
    palette: AppPalette,
    originStyle: AudiobookMorphOriginStyle,
    originIsLight: Boolean,
    modifier: Modifier = Modifier,
) {
    val textInk = when {
        originIsLight == palette.isLight -> palette.text
        originIsLight -> Color(0xFF1A1B20)
        else -> Color(0xFFF3F4F8)
    }
    val mutedInk = when {
        originIsLight == palette.isLight -> palette.muted
        originIsLight -> Color(0xFF5A5D68)
        else -> Color(0xFFA8ADBA)
    }
    val activeTint = if (originIsLight == palette.isLight) palette.accentText else palette.primary
    val chapterTitle = state.chapterTitle.ifBlank { "第 ${state.chapterIndex + 1} 章" }
    val noPadStyle = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
    val noPadTabularStyle = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false))

    when (originStyle) {
        AudiobookMorphOriginStyle.HomeMiniBar -> {
            BoxWithConstraints(modifier = modifier) {
                val showCloseGlyph = maxWidth >= 250.dp
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 14.dp, end = 10.dp),
                ) {
                    // Reserve exact 26x36dp space for the independent flying cover lifting directly out of this slot
                    Spacer(modifier = Modifier.size(width = 26.dp, height = 36.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.5.dp),
                    ) {
                        Text(
                            text = book?.title?.let(::cleanBookTitle) ?: "听书播放中",
                            color = textInk,
                            fontSize = 13.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = noPadStyle,
                        )
                        Text(
                            text = chapterTitle,
                            color = mutedInk.copy(alpha = if (originIsLight) 0.88f else 0.82f),
                            fontSize = 11.sp,
                            lineHeight = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = noPadStyle,
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    OriginGlyphBox(
                        boxSize = 36.dp,
                        icon = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        iconSize = 22.dp,
                        tint = textInk.copy(alpha = if (originIsLight) 0.90f else 0.94f),
                    )
                    if (showCloseGlyph) {
                        OriginGlyphBox(
                            boxSize = 30.dp,
                            icon = Icons.Rounded.Close,
                            iconSize = 16.dp,
                            tint = mutedInk,
                        )
                    }
                }
            }
        }
        AudiobookMorphOriginStyle.ReaderStrip -> {
            if (!state.isPlaying && !state.hasStartedPlayback) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = modifier.padding(horizontal = 12.dp),
                ) {
                    Spacer(modifier = Modifier.width(34.dp))
                    Text(
                        text = chapterTitle,
                        color = textInk.copy(alpha = 0.88f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        style = noPadStyle,
                        modifier = Modifier.weight(1f),
                    )
                    OriginGlyphBox(
                        boxSize = 34.dp,
                        icon = Icons.Rounded.Headphones,
                        iconSize = 18.dp,
                        tint = textInk.copy(alpha = if (originIsLight) 0.72f else 0.82f),
                    )
                }
            } else {
                val total = state.totalSentences.coerceAtLeast(1)
                val curIdx = state.sentenceIndex.coerceIn(0, total - 1)
                val speedText = String.format(Locale.US, "%.1f×", state.speechRate)
                val timerActive = state.sleepTimerMinutes != null || state.sleepAtChapterEnd
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = modifier.padding(horizontal = 12.dp),
                ) {
                    OriginGlyphBox(
                        boxSize = 36.dp,
                        icon = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        iconSize = 20.dp,
                        tint = activeTint,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                    ) {
                        Text(
                            text = chapterTitle,
                            color = textInk.copy(alpha = 0.90f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = noPadStyle,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = " · ${curIdx + 1}/$total 句",
                            color = activeTint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            style = noPadTabularStyle,
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = speedText,
                            color = textInk.copy(alpha = 0.90f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = noPadTabularStyle,
                        )
                    }
                    OriginGlyphBox(
                        boxSize = 28.dp,
                        icon = Icons.Rounded.Schedule,
                        iconSize = 16.dp,
                        tint = if (timerActive) activeTint else textInk.copy(alpha = 0.76f),
                    )
                    OriginGlyphBox(
                        boxSize = 28.dp,
                        icon = Icons.Rounded.Close,
                        iconSize = 16.dp,
                        tint = textInk.copy(alpha = 0.68f),
                    )
                }
            }
        }
    }
}

@Composable
private fun OriginGlyphBox(
    boxSize: Dp,
    icon: ImageVector,
    iconSize: Dp,
    tint: Color,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(boxSize),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}
