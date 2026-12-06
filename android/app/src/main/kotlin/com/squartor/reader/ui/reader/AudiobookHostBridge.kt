package com.squartor.reader.ui.reader

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.data.AudiobookPlaybackState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.findPreBlurredBackdrop
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27ContrastBorderColor
import com.squartor.reader.ui.glass.isBackdropLayerPreBlurred
import com.squartor.reader.ui.glass.nativePreBlurredFrostedSurface
import com.squartor.reader.ui.glass.rememberIos27Glass
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.rememberSafeGlassEffectState
import com.squartor.reader.ui.glass.rubberBand2D
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import com.squartor.reader.ui.glass.withCleanDockFrostedLook
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassEffect
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class AudiobookMorphOriginStyle {
    HomeMiniBar,
    ReaderStrip,
}

@Immutable
data class AudiobookHostBridge(
    val stateFlow: StateFlow<AudiobookPlaybackState>,
    val expandedFlow: StateFlow<Boolean>? = null,
    val onStartAndOpenPlayer: (book: BookEntry, chapterIndex: Int, startCharOffset: Int, preloadedLogicalText: String?) -> Unit,
    val onOpenPlayerWithoutAutoPlay: (book: BookEntry, chapterIndex: Int, startCharOffset: Int, preloadedLogicalText: String?, anchorBoundsInRoot: Rect?) -> Unit = { b, ch, off, txt, _ ->
        onStartAndOpenPlayer(b, ch, off, txt)
    },
    val onPrepareSessionInPlace: (book: BookEntry, chapterIndex: Int, startCharOffset: Int, preloadedLogicalText: String?, autoPlay: Boolean) -> Unit = { b, ch, off, txt, auto ->
        if (auto) onStartAndOpenPlayer(b, ch, off, txt) else onOpenPlayerWithoutAutoPlay(b, ch, off, txt, null)
    },
    val onOpenPlayer: () -> Unit,
    val onOpenPlayerFromAnchor: (anchorBoundsInRoot: Rect?) -> Unit = { onOpenPlayer() },
    val onTogglePlayPause: () -> Unit,
    val onSkipSentence: (delta: Int) -> Unit = {},
    val onCycleSpeed: () -> Unit,
    val onSetSpeechRate: (Float) -> Unit,
    val onSetSleepTimer: (Int?, Boolean) -> Unit,
    val onSelectVoice: (String?) -> Unit,
    val onSetFollowHighlight: (Boolean) -> Unit,
    val onStop: () -> Unit,
    val onIdleSheetClosed: () -> Unit = {},
    val sourceCapsuleAlphaState: State<Float>? = null,
    val activeReaderBackdropState: MutableState<GlassBackdrop?>? = null,
    val activeReaderPaperDarkState: MutableState<Boolean>? = null,
    val expandProgressState: MutableFloatState? = null,
    val anchorCoverBoundsState: MutableState<Rect?>? = null,
)

val LocalAudiobookHost = staticCompositionLocalOf<AudiobookHostBridge?> { null }

/**
 * Shared frame-synchronized state bridging MainAppShell scroll observation, LiquidNavigationDock's
 * iOS 26 compact orb mode (`[CurrentTabOrb] [AudiobookMiniCapsule] [+]`), and GlobalAudiobookMiniBar.
 */
@Stable
class AudiobookDockCompactState {
    /** True while GlobalAudiobookMiniBar is eligible to appear on the main tabs. */
    val isAudiobookMiniVisibleState: MutableState<Boolean> = mutableStateOf(false)

    /** True when user scrolled down while audiobook mini-bar is active (requesting single-row compact dock). */
    val isCompactRequestedState: MutableState<Boolean> = mutableStateOf(false)

    /**
     * Animated compaction progress (`0f` = expanded 4-Tab Dock + stacked mini-bar above;
     * `1f` = single-row `[CurrentTabOrb] [AudiobookMiniCapsule] [+]`), driven by LiquidNavigationDock
     * so Dock compaction and Mini-Bar glide move in 1:1 lockstep.
     */
    val compactProgressState: MutableFloatState = mutableFloatStateOf(0f)

    /** Invoked when the user taps the compacted left `[CurrentTabOrb]` to expand the Dock back. */
    var onExpandFromCompactOrb: (() -> Unit)? = null
}

val LocalAudiobookDockCompactState = staticCompositionLocalOf<AudiobookDockCompactState?> { null }

/**
 * Pure JVM-testable pull-up expand trigger for [GlobalAudiobookMiniBar]:
 * triggers full-screen Apple Music expand when dragged up past `-thresholdPx` (`-44.dp`)
 * OR flung sharply upward (`velocityY <= -900px/s` with at least `32%` upward travel).
 */
internal fun shouldMiniBarPullUpExpand(
    rawDeltaYPx: Float,
    velocityYPxPerSec: Float,
    thresholdPx: Float,
): Boolean {
    if (thresholdPx <= 0f) return false
    return rawDeltaYPx <= -thresholdPx ||
        (rawDeltaYPx <= -thresholdPx * 0.32f && velocityYPxPerSec <= -900f)
}

/**
 * iOS 26 Apple Music Liquid Glass floating mini-player capsule shown on Home/Shelf/Settings when
 * background audiobook playback is active. Supports:
 * - Concentric `26×36dp` rounded cover alignment matching ReaderDockBar's book capsule;
 * - Live Liquid Glass, Frosted Glass, and Clean Minimal across Light & Dark themes;
 * - Seamless dual-state compaction (`compactProgress` `0f` stacked above Dock <-> `1f` tucked
 *   between `[CurrentTabOrb]` and `[+]` in one horizontal floating row).
 */
@Composable
fun GlobalAudiobookMiniBar(
    visible: Boolean,
    state: AudiobookPlaybackState,
    palette: AppPalette,
    onExpandPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    onExpandPlayerWithBounds: ((Rect?) -> Unit)? = null,
    onCoverBoundsChanged: ((Rect) -> Unit)? = null,
    backdrop: GlassBackdrop? = null,
    compactProgress: Float = 0f,
    compactProgressProvider: (() -> Float)? = null,
    handoffAlphaProvider: (() -> Float)? = null,
    dockBottom: Dp = 28.dp,
    hasRightContextualOrb: Boolean = true,
    extraBottomClearance: Dp = 0.dp,
) {
    val view = LocalView.current
    val powerSave = LocalPowerSaveMode.current
    val readingStyle = LocalReadingStyle.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val isLight = palette.isLight
    val isDark = !isLight
    val book = state.book
    var barCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var coverCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val latestOnCoverBoundsChanged by rememberUpdatedState(onCoverBoundsChanged)

    val coverTick = CoverAssetCache.versionTick
    val thumb = remember(book?.id, book?.coverPath, coverTick) {
        if (book != null && !book.coverPath.isNullOrBlank()) {
            CoverAssetCache.getThumb(book.id)
        } else {
            null
        }
    }
    if (book != null && !book.coverPath.isNullOrBlank()) {
        LaunchedEffect(book.id, book.coverPath) {
            CoverAssetCache.ensureLoaded(book)
        }
    }

    val latestCompactFloat = rememberUpdatedState(compactProgress)
    val latestCompactProvider = rememberUpdatedState(compactProgressProvider)
    val resolveCompactT: () -> Float = remember {
        { (latestCompactProvider.value?.invoke() ?: latestCompactFloat.value).coerceIn(0f, 1f) }
    }
    val latestHandoffProvider = rememberUpdatedState(handoffAlphaProvider)
    val resolveHandoffAlpha: () -> Float = remember {
        { (latestHandoffProvider.value?.invoke() ?: 1f).coerceIn(0f, 1f) }
    }
    val handoffHidden by remember {
        derivedStateOf { resolveHandoffAlpha() <= 0.01f }
    }

    val effectiveBackdrop = if (powerSave || !surfaceMaterial.usesRealtimeBackdrop) {
        null
    } else {
        backdrop ?: LocalVitroBackdrop.current
    }
    val preBlurredLayers = LocalPreBlurredVitroLayers.current
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val preBlurredHolder = remember(effectiveBackdrop, preBlurredBackdrops) {
        findPreBlurredBackdrop(effectiveBackdrop, preBlurredBackdrops)
    }
    val useNativeFrosted = surfaceMaterial == SurfaceMaterialMode.frostedGlass &&
        preBlurredHolder != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val isolatedBackdrop = rememberIsolatedVitroBackdrop(
        if (useNativeFrosted) null else effectiveBackdrop,
    )
    val capsuleGlassState = rememberSafeGlassEffectState(active = !useNativeFrosted && isolatedBackdrop != null)

    // 100% identical glass tint & optical rim formula to LiquidNavigationDock (Main Dock)
    val dockAppearance = if (isLight) GlassAppearance.Light else GlassAppearance.Dark
    val blurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
    val miniBarDockTint = remember(isLight, blurLevel) {
        val ease = 0.25f * blurLevel + 0.75f * blurLevel * blurLevel
        if (!isLight) {
            Color.Black.copy(alpha = (ease * 0.26f).coerceIn(0f, 0.28f))
        } else {
            Color(0xFFFAFAFC).copy(alpha = (ease * 0.24f).coerceIn(0f, 0.26f))
        }
    }
    val rawMiniBarGlass = rememberIos27Glass(
        style = readingStyle,
        palette = palette,
        variant = Ios27GlassVariant.Chrome,
        isInteractive = false,
        appearanceOverride = dockAppearance,
        tintOverride = miniBarDockTint,
    )
    val backdropPreBlurred = remember(effectiveBackdrop, preBlurredLayers, preBlurredHolder) {
        preBlurredHolder != null || isBackdropLayerPreBlurred(effectiveBackdrop, preBlurredLayers)
    }
    val miniBarGlass = remember(rawMiniBarGlass, isLight, blurLevel, backdropPreBlurred) {
        val base = rawMiniBarGlass.withCleanDockFrostedLook(isLight = isLight, blurLevel = blurLevel)
        if (backdropPreBlurred) base.copy(blurRadius = 0.dp) else base
    }
    val opticalRimBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.62f),
                0.36f to Color.Black.copy(alpha = 0.045f),
                1f to Color.Black.copy(alpha = 0.075f),
            )
        } else {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.34f),
                0.38f to Color.White.copy(alpha = 0.10f),
                1f to Color.White.copy(alpha = 0.20f),
            )
        }
    }
    val fallbackBg = if (isLight) Color(0xFFFAFBFD).copy(alpha = 0.96f) else Color(0xFF1E2028).copy(alpha = 0.95f)
    val fallbackBorder = ios27ContrastBorderColor(palette = palette)
    val titleHalo = remember(isLight) {
        glassLegibleTextShadow(isLight = isLight, subtle = true)
    }

    // 2D rubber-band jelly drag + inverse-anchor volume-conserving droplet stretch + upward pull-to-expand
    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val maxPullPx = with(density) { 22.dp.toPx() }
    val maxPullUpPx = with(density) { 54.dp.toPx() }
    val pullExpandThresholdPx = with(density) { 44.dp.toPx() }
    val clickThresholdPx = maxOf(touchSlop * 1.25f, with(density) { 18.dp.toPx() })
    val scope = rememberCoroutineScope()
    val dragOffsetX = remember { mutableFloatStateOf(0f) }
    val dragOffsetY = remember { mutableFloatStateOf(0f) }
    var fingerPressed by remember { mutableStateOf(false) }
    var snapBackJob by remember { mutableStateOf<Job?>(null) }

    val latestOnExpandPlayer by rememberUpdatedState(onExpandPlayer)
    val latestOnExpandPlayerWithBounds by rememberUpdatedState(onExpandPlayerWithBounds)
    val latestHandoffHidden by rememberUpdatedState(handoffHidden)

    val pressScale by animateFloatAsState(
        targetValue = if (fingerPressed) 1.035f else 1f,
        animationSpec = spring(dampingRatio = 0.46f, stiffness = 480f),
        label = "audiobookMiniBarPressScale",
    )

    LaunchedEffect(handoffHidden) {
        if (handoffHidden) {
            snapBackJob?.cancel()
            fingerPressed = false
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
        }
    }

    fun triggerSnapBack(initialVx: Float = 0f, initialVy: Float = 0f) {
        val startX = dragOffsetX.floatValue
        val startY = dragOffsetY.floatValue
        if (abs(startX) < 0.25f && abs(startY) < 0.25f && abs(initialVx) < 20f && abs(initialVy) < 20f) {
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
            return
        }
        snapBackJob?.cancel()
        snapBackJob = scope.launch {
            val jellySpec = spring<Float>(
                dampingRatio = 0.34f,
                stiffness = 360f,
                visibilityThreshold = 0.25f,
            )
            val jx = launch {
                Animatable(startX).animateTo(0f, animationSpec = jellySpec, initialVelocity = initialVx) {
                    dragOffsetX.floatValue = value
                }
            }
            val jy = launch {
                Animatable(startY).animateTo(0f, animationSpec = jellySpec, initialVelocity = initialVy) {
                    dragOffsetY.floatValue = value
                }
            }
            jx.join()
            jy.join()
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
        }
    }

    fun triggerExpandPlayerFromCurrentBounds() {
        val liveRect = barCoords?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
        coverCoords?.takeIf { it.isAttached }?.unclippedBoundsInRoot()?.let { coverRect ->
            if (coverRect.width >= 16f && coverRect.height >= 20f) {
                latestOnCoverBoundsChanged?.invoke(coverRect)
            }
        }
        val expandWithBounds = latestOnExpandPlayerWithBounds
        if (expandWithBounds != null) {
            expandWithBounds(liveRect)
        } else {
            latestOnExpandPlayer()
        }
    }

    val miniBarDragModifier = Modifier.pointerInput(powerSave, maxPullPx, touchSlop) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
            if (latestHandoffHidden) return@awaitEachGesture
            snapBackJob?.cancel()
            val velocityTracker = VelocityTracker().apply {
                addPosition(down.uptimeMillis, down.position)
            }
            val startPos = down.position
            val pointerId = down.id
            var maxMoved = 0f
            var dragLocked = false
            var latestRawDy = 0f
            var upConsumedByChild = false
            var committed = false
            var multiTouchAborted = false
            if (!powerSave) {
                fingerPressed = true
            }

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (event.changes.count { it.pressed } > 1) {
                        multiTouchAborted = true
                        break
                    }
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                    if (!change.pressed) {
                        upConsumedByChild = change.isConsumed
                        committed = true
                        break
                    }
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    val dx = change.position.x - startPos.x
                    val dy = change.position.y - startPos.y
                    latestRawDy = dy
                    val dist = hypot(dx, dy)
                    if (dist > maxMoved) maxMoved = dist

                    if (!powerSave && (dragLocked || dist > touchSlop)) {
                        dragLocked = true
                        change.consume()
                        dragOffsetX.floatValue = rubberBand2D(dx, maxPullPx)
                        dragOffsetY.floatValue = if (dy < 0f) {
                            rubberBand2D(dy, maxPullUpPx)
                        } else {
                            rubberBand2D(dy, maxPullPx)
                        }
                    }
                }
            } finally {
                fingerPressed = false
            }

            if (multiTouchAborted || latestHandoffHidden) {
                triggerSnapBack()
                return@awaitEachGesture
            }

            val releaseVelocity = if (committed && dragLocked) {
                runCatching { velocityTracker.calculateVelocity() }.getOrDefault(Velocity.Zero)
            } else {
                Velocity.Zero
            }

            if (committed && dragLocked && shouldMiniBarPullUpExpand(latestRawDy, releaseVelocity.y, pullExpandThresholdPx)) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                triggerExpandPlayerFromCurrentBounds()
                snapBackJob?.cancel()
                dragOffsetX.floatValue = 0f
                dragOffsetY.floatValue = 0f
            } else if (committed && !dragLocked && !upConsumedByChild && maxMoved < clickThresholdPx) {
                triggerSnapBack()
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                triggerExpandPlayerFromCurrentBounds()
            } else {
                val snapVx = (releaseVelocity.x * 0.28f).coerceIn(-1400f, 1400f)
                val snapVy = (releaseVelocity.y * 0.28f).coerceIn(-1400f, 1400f)
                triggerSnapBack(initialVx = snapVx, initialVy = snapVy)
            }
        }
    }

    AnimatedVisibility(
        visible = visible && book != null,
        enter = fadeIn(tween(190)) + slideInVertically { it / 2 },
        exit = fadeOut(tween(160)) + slideOutVertically { it / 2 },
        modifier = modifier,
    ) {
        val barShape = CircleShape
        val expandedBottom = dockBottom + 62.dp + 10.dp + extraBottomClearance
        val compactBottom = dockBottom + 2.dp
        val compactEndPad = if (hasRightContextualOrb) 86.dp else 20.dp

        // Frame-locked layout positioning: interpolates start/end/bottom/height in the layout phase
        // with zero MainAppShell recompositions so the mini-bar glides smoothly into the Dock row.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val t = resolveCompactT()
                    val startPx = lerp(20.dp, 90.dp, t).roundToPx()
                    val endPx = lerp(20.dp, compactEndPad, t).roundToPx()
                    val bottomPx = lerp(expandedBottom, compactBottom, t).roundToPx()
                    val heightPx = lerp(54.dp, 58.dp, t).roundToPx()
                    val maxW = if (constraints.hasBoundedWidth) constraints.maxWidth else 412.dp.roundToPx()
                    val childW = (maxW - startPx - endPx).coerceAtLeast(120.dp.roundToPx().coerceAtMost(maxW))
                    val placeable = measurable.measure(Constraints.fixed(childW, heightPx))
                    layout(maxW, heightPx + bottomPx) {
                        placeable.placeRelative(x = startPx, y = 0)
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics(mergeDescendants = false) {
                        role = Role.Button
                        onClick(label = "展开听书播放器") {
                            if (!latestHandoffHidden) {
                                triggerExpandPlayerFromCurrentBounds()
                                true
                            } else {
                                false
                            }
                        }
                    }
                    .then(miniBarDragModifier)
                    .drawBehind {
                        val handoffA = resolveHandoffAlpha()
                        val useLiveVitroBar = !useNativeFrosted && isolatedBackdrop != null && !powerSave
                        // Live Vitro renders native single-layer SDF shadow; only draw PrebakedOuterShadow on fallback.
                        if (!useLiveVitroBar &&
                            isLight &&
                            !powerSave &&
                            handoffA > 0.01f &&
                            size.width > 1f &&
                            size.height > 1f &&
                            drawContext.canvas.nativeCanvas.isHardwareAccelerated
                        ) {
                            val r = size.height * 0.5f
                            PrebakedOuterShadow.draw(
                                scope = this,
                                left = dragOffsetX.floatValue,
                                top = dragOffsetY.floatValue,
                                width = size.width,
                                height = size.height,
                                spreadPx = 12.dp.toPx(),
                                tint = Color.Black,
                                alpha = 0.085f * handoffA,
                                cornerRadiusPx = r,
                            )
                        }
                    }
                    .graphicsLayer {
                        alpha = resolveHandoffAlpha()
                        val tx = dragOffsetX.floatValue
                        val ty = dragOffsetY.floatValue
                        translationX = tx
                        translationY = ty
                        val normX = (tx / maxPullPx.coerceAtLeast(1f)).coerceIn(-1f, 1f)
                        val normY = (ty / maxPullPx.coerceAtLeast(1f)).coerceIn(-1.4f, 1f)
                        val stretchX = abs(normX) * 0.048f
                        val stretchY = abs(normY) * 0.055f
                        val s = pressScale
                        scaleX = s * (1f + stretchX - stretchY * 0.45f)
                        scaleY = s * (1f + stretchY - stretchX * 0.45f)
                        transformOrigin = TransformOrigin(
                            pivotFractionX = (0.5f - normX * 0.32f).coerceIn(0.18f, 0.82f),
                            pivotFractionY = (0.5f - normY * 0.32f).coerceIn(0.18f, 0.82f),
                        )
                    }
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) barCoords = coords
                    }
                    .drawBehind {
                        if (!useNativeFrosted && isolatedBackdrop != null) {
                            syncVitroBackdropCoordinates(
                                from = effectiveBackdrop,
                                to = isolatedBackdrop,
                            )
                        }
                    }
                    .then(
                        when {
                            useNativeFrosted && preBlurredHolder != null -> {
                                Modifier.nativePreBlurredFrostedSurface(
                                    shape = barShape,
                                    holder = preBlurredHolder,
                                    veilColor = miniBarDockTint,
                                    luminanceLiftColor = Color.Transparent,
                                    rimBrush = null,
                                    fallbackColor = if (isLight) {
                                        Color(0xFFFDFDFF).copy(alpha = 0.86f)
                                    } else {
                                        Color(0xFF1D1F26).copy(alpha = 0.86f)
                                    },
                                    suspended = false,
                                    hidden = handoffHidden,
                                )
                            }
                            isolatedBackdrop != null -> {
                                Modifier.glassEffect(
                                    backdrop = isolatedBackdrop,
                                    glass = if (handoffHidden) Glass.Identity else miniBarGlass,
                                    shape = barShape,
                                    state = capsuleGlassState,
                                )
                            }
                            else -> {
                                Modifier
                                    .clip(barShape)
                                    .background(fallbackBg)
                                    .border(width = 0.5.dp, color = fallbackBorder, shape = barShape)
                            }
                        },
                    )
                    .then(
                        if (useNativeFrosted) {
                            Modifier.drawWithCache {
                                val strokePx = 0.8.dp.toPx()
                                val half = strokePx * 0.5f
                                val stroke = Stroke(width = strokePx)
                                onDrawWithContent {
                                    drawContent()
                                    if (!handoffHidden && size.width > 2f && size.height > 2f) {
                                        val drawW = (size.width - strokePx).coerceAtLeast(1f)
                                        val drawH = (size.height - strokePx).coerceAtLeast(1f)
                                        val r = drawH * 0.5f
                                        drawRoundRect(
                                            brush = opticalRimBrush,
                                            topLeft = Offset(half, half),
                                            size = Size(drawW, drawH),
                                            cornerRadius = CornerRadius(r, r),
                                            style = stroke,
                                        )
                                    }
                                }
                            }
                        } else {
                            Modifier
                        },
                    )
                    .vitroFingerSpotlight(
                        shape = barShape,
                        accentColor = palette.primary,
                        isDarkSurface = isDark,
                        enabled = !powerSave && !handoffHidden,
                        maxRadiusDp = 76.dp,
                        intensity = 1.05f,
                    ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(barShape)
                        .padding(start = 14.dp, end = 10.dp),
                ) {
                    // Concentric 26x36dp cover thumbnail matching ReaderDockBar's ReaderDockMiniCover
                    // (clears CircleShape left arc by ~7dp with zero corner pinching).
                    val coverShape = RoundedCornerShape(6.dp)
                    val coverRimColor = if (isLight) {
                        Color.Black.copy(alpha = 0.11f)
                    } else {
                        Color.White.copy(alpha = 0.20f)
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(width = 26.dp, height = 36.dp)
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    coverCoords = coords
                                    val r = coords.unclippedBoundsInRoot()
                                    if (r.width >= 16f && r.height >= 20f) {
                                        latestOnCoverBoundsChanged?.invoke(r)
                                    }
                                }
                            }
                            .clip(coverShape)
                            .background(
                                if (thumb != null && book?.format != BookFormat.txt) {
                                    if (isLight) Color(0xFFE7E8EF) else Color(0xFF282B36)
                                } else {
                                    palette.primary.copy(alpha = if (isDark) 0.32f else 0.16f)
                                },
                            )
                            .border(0.5.dp, coverRimColor, coverShape),
                    ) {
                        if (thumb != null && book?.format != BookFormat.txt) {
                            Image(
                                bitmap = thumb,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter,
                                filterQuality = FilterQuality.High,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            val spineColor = book?.let {
                                CoverAssetCache.getAmbientColor(it, 0, palette).takeIf { c -> c.alpha > 0.01f }
                            } ?: palette.primary
                            Box(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .background(spineColor.copy(alpha = 0.72f)),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = null,
                                    tint = palette.accentText,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(14.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.5.dp),
                    ) {
                        Text(
                            text = book?.title?.let(::cleanBookTitle) ?: "听书播放中",
                            color = palette.text,
                            fontSize = 13.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                shadow = titleHalo,
                            ),
                        )
                        Text(
                            text = state.chapterTitle.ifBlank { "第 ${state.chapterIndex + 1} 章" },
                            color = palette.muted.copy(alpha = if (isLight) 0.88f else 0.82f),
                            fontSize = 11.sp,
                            lineHeight = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Pure frameless Play / Pause icon (zero background disc; crisp glassPressable glow on tap)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .glassPressable(
                                onClick = {
                                    if (!handoffHidden) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onTogglePlayPause()
                                    }
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = isDark,
                                contentDescription = if (state.isPlaying) "暂停听书" else "继续听书",
                            ),
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = palette.text.copy(alpha = if (isLight) 0.90f else 0.94f),
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    // Close `×` button smoothly collapses away in compact single-row mode so
                    // [Cover · Title/Chapter · ▶/⏸] stays spacious between [CurrentTabOrb] and [+].
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .layout { measurable, _ ->
                                val t = resolveCompactT()
                                val reveal = (1f - t * 1.6f).coerceIn(0f, 1f)
                                val totalSlotPx = (34.dp.toPx() * reveal).roundToInt().coerceAtLeast(0)
                                val btnPx = 30.dp.roundToPx()
                                val placeable = measurable.measure(Constraints.fixed(btnPx, btnPx))
                                layout(totalSlotPx, btnPx) {
                                    if (totalSlotPx > 0) {
                                        placeable.placeRelative(x = totalSlotPx - btnPx, y = 0)
                                    }
                                }
                            }
                            .graphicsLayer {
                                val t = resolveCompactT()
                                val fade = (1f - t * 2.1f).coerceIn(0f, 1f)
                                alpha = fade
                                scaleX = 0.72f + 0.28f * fade
                                scaleY = 0.72f + 0.28f * fade
                            },
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .glassPressable(
                                    onClick = {
                                        if (!handoffHidden && resolveCompactT() <= 0.45f) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onStop()
                                        }
                                    },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    isDarkSurface = isDark,
                                    contentDescription = "停止听书",
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = palette.muted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
