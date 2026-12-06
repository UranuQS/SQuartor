package com.squartor.reader.ui.reader

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.HapticFeedbackConstants
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27FeatheredCenterVeil
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.rememberSafeGlassEffectState
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import io.github.itshedimisawi.vitro.GlassBackdrop
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

internal fun Modifier.readerRightEdgeFadeMask(
    enabled: Boolean = true,
    fadeWidthDp: Dp = 20.dp,
): Modifier {
    if (!enabled) return this
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val w = size.width.coerceAtLeast(1f)
            val fadePx = minOf(fadeWidthDp.toPx(), w * 0.30f)
            val startX = (w - fadePx).coerceAtLeast(0f)
            val fadeBrush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Color.Black),
                startX = startX,
                endX = w,
            )
            val topLeft = Offset(startX, 0f)
            val rectSize = Size(fadePx, size.height)
            onDrawWithContent {
                drawContent()
                drawRect(
                    brush = fadeBrush,
                    topLeft = topLeft,
                    size = rectSize,
                    blendMode = BlendMode.DstOut,
                )
            }
        }
}

internal fun computeReaderFullDockWidth(hostMaxWidth: Dp): Dp {
    return minOf(364.dp, (hostMaxWidth - 20.dp).coerceAtLeast(280.dp))
}

internal fun computeReaderDockPillWidth(hostMaxWidth: Dp): Dp {
    return (computeReaderFullDockWidth(hostMaxWidth) - 54.dp * 2 - 9.dp * 2).coerceAtLeast(154.dp)
}

internal val READER_HUD_GLASS_VARIANT: Ios27GlassVariant = Ios27GlassVariant.Chrome

@Composable
internal fun rememberReaderHudLightTint(
    isLight: Boolean,
    blurLevel: Float,
): Color {
    val clampedBlur = blurLevel.coerceIn(0f, 1f)
    return remember(isLight, clampedBlur) {
        if (!isLight) {
            Color.Unspecified
        } else {
            val ease = 0.25f * clampedBlur + 0.75f * clampedBlur * clampedBlur
            Color(0xFFFAFAFC).copy(alpha = (ease * 0.24f).coerceIn(0f, 0.26f))
        }
    }
}

/**
 * Unified translucent Liquid Glass tint shared across both rows of the Reader Dock
 * (TOC / Book Capsule / Aa / bottom Chapter & Audiobook strip), matching LiquidNavigationDock
 * so Vitro's nonlinear tone curve & crisp specular rim shine cleanly without flat paint wash-out.
 */
@Composable
private fun rememberReaderDockGlassTint(
    isLight: Boolean,
    blurLevel: Float,
): Color {
    val clampedBlur = blurLevel.coerceIn(0f, 1f)
    return remember(isLight, clampedBlur) {
        val ease = 0.25f * clampedBlur + 0.75f * clampedBlur * clampedBlur
        if (!isLight) {
            Color.Black.copy(alpha = (ease * 0.26f).coerceIn(0f, 0.28f))
        } else {
            Color(0xFFFAFAFC).copy(alpha = (ease * 0.24f).coerceIn(0f, 0.26f))
        }
    }
}

/**
 * Crisp vertical specular optical rim matching LiquidDockPillBase for realtime Liquid/Frosted glass
 * capsules in the Reader Dock (0 per-frame allocations; skipped cleanly in CleanMinimal & PowerSave).
 */
@Composable
internal fun Modifier.readerDockOpticalSpecularRim(
    isLight: Boolean,
    enabled: Boolean,
): Modifier {
    if (!enabled) return this
    val rimBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.68f),
                0.38f to Color.Black.copy(alpha = 0.045f),
                1f to Color.Black.copy(alpha = 0.08f),
            )
        } else {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.32f),
                0.38f to Color.White.copy(alpha = 0.09f),
                1f to Color.White.copy(alpha = 0.18f),
            )
        }
    }
    return this.drawWithCache {
        val strokePx = 0.8.dp.toPx()
        val half = strokePx * 0.5f
        val stroke = Stroke(width = strokePx)
        onDrawWithContent {
            drawContent()
            if (size.width > 2f && size.height > 2f) {
                val drawW = (size.width - strokePx).coerceAtLeast(1f)
                val drawH = (size.height - strokePx).coerceAtLeast(1f)
                val r = drawH * 0.5f
                drawRoundRect(
                    brush = rimBrush,
                    topLeft = Offset(half, half),
                    size = Size(drawW, drawH),
                    cornerRadius = CornerRadius(r, r),
                    style = stroke,
                )
            }
        }
    }
}

internal val DefaultDockOneProvider: () -> Float = { 1f }
private val DefaultDockZeroProvider: () -> Float = { 0f }

/**
 * Apple Music-inspired 2-row Liquid Glass Reader Dock:
 * - Row 1 (shifted up): [TOC Orb]  [Book Mini-Cover + Title + Progress Capsule]  [Aa Font Orb]
 * - Row 2 (slim footer pill): [Current Chapter Title] (display-only)
 */
@Composable
internal fun ReaderBottomDockBar(
    book: BookEntry,
    style: ReadingStyle,
    isPaperDark: Boolean,
    backdrop: GlassBackdrop,
    effectiveGlassPalette: AppPalette,
    chapterTitle: String,
    progress: Float,
    dockInteractive: Boolean = true,
    tocTargetOpen: Boolean = false,
    settingsTargetOpen: Boolean = false,
    pageWheelTargetOpen: Boolean = false,
    hideTocOrbGlass: Boolean = false,
    hideAaOrbGlass: Boolean = false,
    hidePageWheelCapsuleGlass: Boolean = false,
    tocDockRevealProvider: () -> Float = DefaultDockOneProvider,
    tocOrbIconRevealProvider: () -> Float = DefaultDockOneProvider,
    tocCollapseMetricProvider: () -> Float = DefaultDockZeroProvider,
    aaDockRevealProvider: () -> Float = DefaultDockOneProvider,
    aaOrbIconRevealProvider: () -> Float = DefaultDockOneProvider,
    aaCollapseMetricProvider: () -> Float = DefaultDockZeroProvider,
    pageWheelDockRevealProvider: () -> Float = DefaultDockOneProvider,
    bookInfoCollapseMetricProvider: () -> Float = DefaultDockZeroProvider,
    bookInfoSiblingAlphaProvider: () -> Float = DefaultDockOneProvider,
    ttsTargetOpen: Boolean = false,
    ttsDockRevealProvider: () -> Float = DefaultDockOneProvider,
    ttsCollapseMetricProvider: () -> Float = DefaultDockZeroProvider,
    ttsSiblingAlphaProvider: () -> Float = DefaultDockOneProvider,
    tocIconColor: Color,
    aaLabelColor: Color,
    aaSubLabelColor: Color = aaLabelColor,
    hasBookOverride: Boolean = false,
    tocInteraction: MutableInteractionSource,
    tocPressed: Boolean,
    tocDragging: Boolean,
    onTocDraggingChanged: (Boolean) -> Unit,
    aaInteraction: MutableInteractionSource,
    aaPressed: Boolean,
    aaDragging: Boolean,
    onAaDraggingChanged: (Boolean) -> Unit,
    centerInteraction: MutableInteractionSource,
    centerPressed: Boolean,
    centerDragging: Boolean,
    onCenterDraggingChanged: (Boolean) -> Unit,
    onTocOrbBoundsChanged: (Rect) -> Unit = {},
    onAaPillBoundsChanged: (Rect) -> Unit = {},
    onChapterCapsuleBoundsChanged: (Rect) -> Unit = {},
    onTapToc: (Rect?) -> Unit,
    onTapChapterCapsule: (Rect?) -> Unit = {},
    onTapSettings: (Rect?) -> Unit,
    ttsState: TtsPlaybackState = TtsPlaybackState(),
    isMangaMode: Boolean = false,
    audiobookPlayerExpanded: Boolean = false,
    audiobookSourceCapsuleAlphaProvider: () -> Float = DefaultDockOneProvider,
    onStartOrToggleTts: () -> Unit = {},
    onOpenListenFromStrip: (Rect?) -> Unit = { onStartOrToggleTts() },
    onCycleTtsSpeed: () -> Unit = {},
    onOpenTtsSettings: (Rect?) -> Unit = {},
    onStopTts: () -> Unit = {},
    onChapterStripBoundsChanged: (Rect) -> Unit = {},
) {
    val orbSize = 54.dp
    val barHeight = 54.dp
    val actionGap = 9.dp
    val overflowPad = 14.dp
    val bottomShadowSlack = 12.dp
    val row1OuterHeight = barHeight + overflowPad * 2
    val row2Height = 54.dp
    val rowGap = 9.dp
    val totalHeight = row2Height + rowGap + barHeight + overflowPad + bottomShadowSlack

    val isLight = !isPaperDark
    val activeTint = if (isLight) {
        effectiveGlassPalette.accentText
    } else {
        lerpColor(effectiveGlassPalette.primarySoft, Color.White, 0.20f)
    }
    val chapterTitleInk = if (isLight) Color(0xFF1E1D23) else Color(0xFFF2F4FA)
    val bookTitleText = remember(book.id, book.title, style.convertAppTraditionalToSimplified) {
        com.squartor.reader.ui.glass.displayAppZh(
            cleanBookTitle(book.title),
            style.convertAppTraditionalToSimplified,
        )
    }
    val percent = com.squartor.reader.model.formatReadingProgressPercent(progress.coerceIn(0f, 1f), book.isFinished && progress >= 0.9999f)

    val dockPowerSave = LocalPowerSaveMode.current
    val lightDockTintOverride = rememberReaderDockGlassTint(isLight = isLight, blurLevel = style.glassBlurLevel)
    if (isLight && !dockPowerSave) {
        remember { PrebakedOuterShadow.getBitmap() }
    }

    // Close-landing elastic rebounds ("抖一下") observe collapseMetric <= 0.005f strictly via snapshotFlow
    // (zero composition reads, fires only AFTER morph slot [3] has zeroed out to prevent double-ghost overlap).
    val tocLandScale = remember { Animatable(1f) }
    val aaLandScale = remember { Animatable(1f) }
    val centerLandScale = remember { Animatable(1f) }
    val stripLandScale = remember { Animatable(1f) }
    val latestDockPowerSave = rememberUpdatedState(dockPowerSave)
    val latestTocTargetOpen = rememberUpdatedState(tocTargetOpen)
    val latestAaTargetOpen = rememberUpdatedState(settingsTargetOpen)
    val latestCenterTargetOpen = rememberUpdatedState(pageWheelTargetOpen)
    val latestTtsTargetOpen = rememberUpdatedState(ttsTargetOpen)
    val latestTocDockRevealProvider = rememberUpdatedState(tocDockRevealProvider)
    val latestTocCollapseMetricProvider = rememberUpdatedState(tocCollapseMetricProvider)
    val latestAaDockRevealProvider = rememberUpdatedState(aaDockRevealProvider)
    val latestAaCollapseMetricProvider = rememberUpdatedState(aaCollapseMetricProvider)
    val latestCenterDockRevealProvider = rememberUpdatedState(pageWheelDockRevealProvider)
    val latestCenterCollapseMetricProvider = rememberUpdatedState(bookInfoCollapseMetricProvider)
    val latestTtsDockRevealProvider = rememberUpdatedState(ttsDockRevealProvider)
    val latestTtsCollapseMetricProvider = rememberUpdatedState(ttsCollapseMetricProvider)

    // Inertial arrival recoil: fires on the exact handoff frame (collapseMetric <= 0.048f) while the
    // retracting sheet still carries inward velocity, using a single velocity-driven spring (zero post-stop pause).
    LaunchedEffect(Unit) {
        var armed = false
        snapshotFlow {
            !latestTocTargetOpen.value &&
                latestTocDockRevealProvider.value() >= 0.98f &&
                latestTocCollapseMetricProvider.value() <= 0.048f
        }.distinctUntilChanged().collect { landed ->
            if (landed && armed && !latestDockPowerSave.value) {
                armed = false
                tocLandScale.animateTo(
                    targetValue = 1f,
                    initialVelocity = -2.1f,
                    animationSpec = spring(
                        dampingRatio = 0.46f,
                        stiffness = 460f,
                        visibilityThreshold = 0.001f,
                    ),
                )
            } else if (!landed) {
                armed = true
            }
        }
    }
    LaunchedEffect(Unit) {
        var armed = false
        snapshotFlow {
            !latestAaTargetOpen.value &&
                latestAaDockRevealProvider.value() >= 0.98f &&
                latestAaCollapseMetricProvider.value() <= 0.048f
        }.distinctUntilChanged().collect { landed ->
            if (landed && armed && !latestDockPowerSave.value) {
                armed = false
                aaLandScale.animateTo(
                    targetValue = 1f,
                    initialVelocity = -2.1f,
                    animationSpec = spring(
                        dampingRatio = 0.46f,
                        stiffness = 460f,
                        visibilityThreshold = 0.001f,
                    ),
                )
            } else if (!landed) {
                armed = true
            }
        }
    }
    LaunchedEffect(Unit) {
        var armed = false
        snapshotFlow {
            !latestCenterTargetOpen.value &&
                latestCenterDockRevealProvider.value() >= 0.98f &&
                latestCenterCollapseMetricProvider.value() <= 0.048f
        }.distinctUntilChanged().collect { landed ->
            if (landed && armed && !latestDockPowerSave.value) {
                armed = false
                centerLandScale.animateTo(
                    targetValue = 1f,
                    initialVelocity = -1.85f,
                    animationSpec = spring(
                        dampingRatio = 0.46f,
                        stiffness = 460f,
                        visibilityThreshold = 0.001f,
                    ),
                )
            } else if (!landed) {
                armed = true
            }
        }
    }
    LaunchedEffect(Unit) {
        var armed = false
        snapshotFlow {
            !latestTtsTargetOpen.value &&
                latestTtsDockRevealProvider.value() >= 0.98f &&
                latestTtsCollapseMetricProvider.value() <= 0.048f
        }.distinctUntilChanged().collect { landed ->
            if (landed && armed && !latestDockPowerSave.value) {
                armed = false
                stripLandScale.animateTo(
                    targetValue = 1f,
                    initialVelocity = -1.85f,
                    animationSpec = spring(
                        dampingRatio = 0.46f,
                        stiffness = 460f,
                        visibilityThreshold = 0.001f,
                    ),
                )
            } else if (!landed) {
                armed = true
            }
        }
    }

    val combinedTocRevealProvider = remember(tocDockRevealProvider, bookInfoSiblingAlphaProvider, ttsSiblingAlphaProvider) {
        { (tocDockRevealProvider() * bookInfoSiblingAlphaProvider() * ttsSiblingAlphaProvider()).coerceIn(0f, 1f) }
    }
    val combinedCenterRevealProvider = remember(pageWheelDockRevealProvider, ttsSiblingAlphaProvider) {
        { (pageWheelDockRevealProvider() * ttsSiblingAlphaProvider()).coerceIn(0f, 1f) }
    }
    val combinedAaRevealProvider = remember(aaDockRevealProvider, bookInfoSiblingAlphaProvider, ttsSiblingAlphaProvider) {
        { (aaDockRevealProvider() * bookInfoSiblingAlphaProvider() * ttsSiblingAlphaProvider()).coerceIn(0f, 1f) }
    }
    val combinedStripSourceAlphaProvider = remember(ttsDockRevealProvider, audiobookSourceCapsuleAlphaProvider) {
        { (ttsDockRevealProvider() * audiobookSourceCapsuleAlphaProvider()).coerceIn(0f, 1f) }
    }
    val tocLandScaleProvider = remember(tocLandScale) { { tocLandScale.value } }
    val aaLandScaleProvider = remember(aaLandScale) { { aaLandScale.value } }
    val centerLandScaleProvider = remember(centerLandScale) { { centerLandScale.value } }
    val stripLandScaleProvider = remember(stripLandScale) { { stripLandScale.value } }

    BoxWithConstraints(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
    ) {
        val fullDockWidth = computeReaderFullDockWidth(maxWidth)

        Box(
            modifier = Modifier
                .width(fullDockWidth)
                .height(totalHeight),
        ) {
            // Row 2: slim chapter strip that crossfades in-place into the TTS mini-player
            ReaderChapterTitleStrip(
                chapterTitle = chapterTitle,
                chapterTitleInk = chapterTitleInk,
                activeTint = activeTint,
                isLight = isLight,
                isPaperDark = isPaperDark,
                style = style,
                backdrop = backdrop,
                effectiveGlassPalette = effectiveGlassPalette,
                lightDockTintOverride = lightDockTintOverride,
                dockPowerSave = dockPowerSave,
                dockInteractive = dockInteractive,
                siblingAlphaProvider = bookInfoSiblingAlphaProvider,
                landScaleProvider = stripLandScaleProvider,
                ttsState = ttsState,
                isMangaMode = isMangaMode,
                audiobookPlayerExpanded = audiobookPlayerExpanded || ttsTargetOpen,
                audiobookSourceCapsuleAlphaProvider = combinedStripSourceAlphaProvider,
                onStartOrToggleTts = onStartOrToggleTts,
                onOpenListenFromStrip = onOpenListenFromStrip,
                onCycleTtsSpeed = onCycleTtsSpeed,
                onOpenTtsSettings = onOpenTtsSettings,
                onStopTts = onStopTts,
                onStripBoundsChanged = onChapterStripBoundsChanged,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomShadowSlack)
                    .fillMaxWidth()
                    .height(row2Height),
            )

            // Row 1: shifted upward — [TOC Orb] [Apple-Music Book + Progress Capsule] [Aa Orb]
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(actionGap),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = row2Height + rowGap - overflowPad + bottomShadowSlack)
                    .fillMaxWidth()
                    .height(row1OuterHeight),
            ) {
                ReaderDockActionOrb(
                    orbSize = orbSize,
                    outerHeight = row1OuterHeight,
                    semanticLabel = "目录与书签",
                    actionLabel = "打开目录与书签",
                    style = style,
                    isPaperDark = isPaperDark,
                    isLight = isLight,
                    backdrop = backdrop,
                    effectiveGlassPalette = effectiveGlassPalette,
                    lightDockTintOverride = lightDockTintOverride,
                    dockPowerSave = dockPowerSave,
                    dockInteractive = dockInteractive,
                    sheetTargetOpen = tocTargetOpen,
                    hideOrbGlass = hideTocOrbGlass,
                    dockRevealProvider = combinedTocRevealProvider,
                    landScaleProvider = tocLandScaleProvider,
                    interactionSource = tocInteraction,
                    isPressed = tocPressed,
                    isDragging = tocDragging,
                    onDraggingChanged = onTocDraggingChanged,
                    onBoundsChanged = onTocOrbBoundsChanged,
                    onTap = onTapToc,
                ) { glyphScale ->
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = "目录与书签",
                        tint = tocIconColor,
                        modifier = Modifier
                            .size(21.dp)
                            .graphicsLayer {
                                alpha = tocOrbIconRevealProvider().coerceIn(0f, 1f)
                                scaleX = glyphScale
                                scaleY = glyphScale
                            },
                    )
                }

                ReaderAppleMusicBookCapsule(
                    book = book,
                    bookTitle = bookTitleText,
                    percent = percent,
                    progress = progress,
                    barHeight = barHeight,
                    outerHeight = row1OuterHeight,
                    style = style,
                    isPaperDark = isPaperDark,
                    isLight = isLight,
                    backdrop = backdrop,
                    effectiveGlassPalette = effectiveGlassPalette,
                    activeTint = activeTint,
                    chapterTitleInk = chapterTitleInk,
                    lightDockTintOverride = lightDockTintOverride,
                    dockPowerSave = dockPowerSave,
                    dockInteractive = dockInteractive,
                    wheelTargetOpen = pageWheelTargetOpen,
                    hideCapsuleGlass = hidePageWheelCapsuleGlass,
                    dockRevealProvider = combinedCenterRevealProvider,
                    landScaleProvider = centerLandScaleProvider,
                    interactionSource = centerInteraction,
                    isPressed = centerPressed,
                    isDragging = centerDragging,
                    onDraggingChanged = onCenterDraggingChanged,
                    onBoundsChanged = onChapterCapsuleBoundsChanged,
                    onTap = onTapChapterCapsule,
                    modifier = Modifier
                        .weight(1f)
                        .height(row1OuterHeight),
                )

                ReaderDockActionOrb(
                    orbSize = orbSize,
                    outerHeight = row1OuterHeight,
                    semanticLabel = "阅读排版与设置",
                    actionLabel = "打开阅读排版与设置",
                    style = style,
                    isPaperDark = isPaperDark,
                    isLight = isLight,
                    backdrop = backdrop,
                    effectiveGlassPalette = effectiveGlassPalette,
                    lightDockTintOverride = lightDockTintOverride,
                    dockPowerSave = dockPowerSave,
                    dockInteractive = dockInteractive,
                    sheetTargetOpen = settingsTargetOpen,
                    hideOrbGlass = hideAaOrbGlass,
                    dockRevealProvider = combinedAaRevealProvider,
                    landScaleProvider = aaLandScaleProvider,
                    interactionSource = aaInteraction,
                    isPressed = aaPressed,
                    isDragging = aaDragging,
                    onDraggingChanged = onAaDraggingChanged,
                    onBoundsChanged = onAaPillBoundsChanged,
                    onTap = onTapSettings,
                ) { glyphScale ->
                    Text(
                        text = "Aa",
                        color = aaLabelColor,
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.5).sp,
                        maxLines = 1,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = Modifier.graphicsLayer {
                            alpha = aaOrbIconRevealProvider().coerceIn(0f, 1f)
                            scaleX = glyphScale
                            scaleY = glyphScale
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderDockActionOrb(
    orbSize: Dp,
    outerHeight: Dp,
    semanticLabel: String,
    actionLabel: String,
    style: ReadingStyle,
    isPaperDark: Boolean,
    isLight: Boolean,
    backdrop: GlassBackdrop,
    effectiveGlassPalette: AppPalette,
    lightDockTintOverride: Color,
    dockPowerSave: Boolean,
    dockInteractive: Boolean,
    sheetTargetOpen: Boolean,
    hideOrbGlass: Boolean,
    dockRevealProvider: () -> Float,
    landScaleProvider: () -> Float,
    interactionSource: MutableInteractionSource,
    isPressed: Boolean,
    isDragging: Boolean,
    onDraggingChanged: (Boolean) -> Unit,
    onBoundsChanged: (Rect) -> Unit,
    onTap: (Rect?) -> Unit,
    iconContent: @Composable BoxScope.(glyphScale: Float) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val useLiveVitro = surfaceMaterial.usesOpticalRefraction && !dockPowerSave
    val glassState = rememberSafeGlassEffectState(
        interactionSource = interactionSource,
        active = useLiveVitro && dockInteractive && !hideOrbGlass,
    )
    var restingRect by remember { mutableStateOf<Rect?>(null) }
    val currentInteractive by rememberUpdatedState(dockInteractive)
    val currentAllowRubberProvider = rememberUpdatedState { !useLiveVitro && !sheetTargetOpen && dockRevealProvider() > 0.5f }
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDraggingChanged by rememberUpdatedState(onDraggingChanged)

    val lift by animateFloatAsState(
        targetValue = if (!useLiveVitro && (isPressed || isDragging) && dockInteractive && !sheetTargetOpen) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
        label = "readerOrbLift",
    )
    val glyphScale = 1f + 0.06f * lift
    val maxPullPx = with(density) { 14.dp.toPx() }
    val commitRadiusPx = with(density) { 44.dp.toPx() }
    val dragX = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }

    fun snapshotLiveBounds(): Rect? {
        val base = restingRect ?: return null
        val swellScale = 1f + 0.06f * lift
        val halfW = base.width * 0.5f * swellScale
        val halfH = base.height * 0.5f * swellScale
        val cx = base.center.x + dragX.value
        val cy = base.center.y + dragY.value
        return Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(orbSize)
            .height(outerHeight),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(orbSize)
                .onGloballyPositioned { coords ->
                    val r = coords.boundsInRoot()
                    restingRect = r
                    onBoundsChanged(r)
                }
                .offset {
                    IntOffset(
                        x = dragX.value.roundToInt(),
                        y = dragY.value.roundToInt(),
                    )
                }
                .drawBehind {
                    val effectiveReveal = if (hideOrbGlass) 0f else dockRevealProvider().coerceIn(0f, 1f)
                    if (!useLiveVitro && effectiveReveal > 0.004f && isLight && !dockPowerSave) {
                        val liftClamped = lift.coerceIn(0f, 1f)
                        val ls = landScaleProvider() * (1f + 0.06f * liftClamped)
                        val scaledW = size.width * ls
                        val scaledH = size.height * ls
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = (size.width - scaledW) * 0.5f,
                            top = (size.height - scaledH) * 0.5f,
                            width = scaledW,
                            height = scaledH,
                            spreadPx = (10.dp + 3.dp * liftClamped).toPx() * ls,
                            tint = Color.Black,
                            alpha = (0.085f + 0.03f * liftClamped) * effectiveReveal,
                            cornerRadiusPx = scaledH * 0.5f,
                        )
                    }
                }
                .graphicsLayer {
                    alpha = if (hideOrbGlass) 0f else dockRevealProvider().coerceIn(0f, 1f)
                    val ls = landScaleProvider() * (1f + 0.06f * lift.coerceIn(0f, 1f))
                    scaleX = ls
                    scaleY = ls
                }
                .semantics(mergeDescendants = true) {
                    contentDescription = semanticLabel
                    role = Role.Button
                    onClick(label = actionLabel) {
                        if (currentInteractive) {
                            currentOnTap(restingRect)
                            true
                        } else {
                            false
                        }
                    }
                }
                .ios27GlassSurface(
                    shape = CircleShape,
                    palette = effectiveGlassPalette,
                    style = style,
                    variant = READER_HUD_GLASS_VARIANT,
                    backdrop = backdrop,
                    tintOverride = lightDockTintOverride,
                    // Single-layer Vitro Liquid Glass: native SDF shadow + specular rim + iOS jelly stretch
                    // deform atomically as ONE unit (zero external shadow/veil/rim shell to ever detach).
                    isInteractive = useLiveVitro && dockInteractive && !hideOrbGlass,
                    state = if (useLiveVitro) glassState else null,
                    interactionSource = if (useLiveVitro) interactionSource else null,
                    showContrastBorder = false,
                    darkPaperOverride = isPaperDark,
                    shadowScale = if (useLiveVitro && !hideOrbGlass) 1f else 0f,
                    isHidden = hideOrbGlass,
                    showFingerHighlight = false,
                )
                .ios27FeatheredCenterVeil(
                    isLight = isLight,
                    peakAlpha = 0.30f,
                    enabled = !useLiveVitro && isLight && surfaceMaterial.usesRealtimeBackdrop,
                )
                .readerDockOpticalSpecularRim(
                    isLight = isLight,
                    enabled = !useLiveVitro && surfaceMaterial.usesRealtimeBackdrop && !dockPowerSave,
                )
                .then(
                    if (useLiveVitro) {
                        Modifier.clickable(
                            enabled = dockInteractive && !hideOrbGlass,
                            interactionSource = interactionSource,
                            indication = null,
                        ) {
                            currentOnTap(snapshotLiveBounds())
                        }
                    } else {
                        Modifier.pointerInput(maxPullPx, commitRadiusPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!currentInteractive) return@awaitEachGesture
                        val press = PressInteraction.Press(down.position)
                        if (!interactionSource.tryEmit(press)) {
                            scope.launch { interactionSource.emit(press) }
                        }
                        currentOnDraggingChanged(true)
                        var prevLocalX = down.position.x
                        var prevLocalY = down.position.y
                        var prevOffsetX = dragX.value
                        var prevOffsetY = dragY.value
                        var totalDx = 0f
                        var totalDy = 0f
                        var lifted = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    lifted = true
                                    change.consume()
                                    break
                                }
                                val curOffsetX = dragX.value
                                val curOffsetY = dragY.value
                                totalDx += (change.position.x + curOffsetX) - (prevLocalX + prevOffsetX)
                                totalDy += (change.position.y + curOffsetY) - (prevLocalY + prevOffsetY)
                                prevLocalX = change.position.x
                                prevLocalY = change.position.y
                                prevOffsetX = curOffsetX
                                prevOffsetY = curOffsetY
                                val allowRubber = currentAllowRubberProvider.value()
                                val pullX = if (allowRubber) dockRubberBand(totalDx, maxPullPx) else 0f
                                val pullY = if (allowRubber) dockRubberBand(totalDy, maxPullPx) else 0f
                                scope.launch {
                                    dragX.snapTo(pullX)
                                    dragY.snapTo(pullY)
                                }
                                change.consume()
                            }
                        } finally {
                            currentOnDraggingChanged(false)
                            val endInteraction = if (lifted) {
                                PressInteraction.Release(press)
                            } else {
                                PressInteraction.Cancel(press)
                            }
                            if (!interactionSource.tryEmit(endInteraction)) {
                                scope.launch { interactionSource.emit(endInteraction) }
                            }
                            scope.launch {
                                dragX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                                )
                            }
                            scope.launch {
                                dragY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                                )
                            }
                        }
                        if (lifted && hypot(totalDx, totalDy) <= commitRadiusPx) {
                            currentOnTap(snapshotLiveBounds())
                        }
                    }
                }
                    },
                ),
        ) {
            iconContent(glyphScale)
        }
    }
}

@Composable
private fun ReaderAppleMusicBookCapsule(
    book: BookEntry,
    bookTitle: String,
    percent: Int,
    progress: Float,
    barHeight: Dp,
    outerHeight: Dp,
    style: ReadingStyle,
    isPaperDark: Boolean,
    isLight: Boolean,
    backdrop: GlassBackdrop,
    effectiveGlassPalette: AppPalette,
    activeTint: Color,
    chapterTitleInk: Color,
    lightDockTintOverride: Color,
    dockPowerSave: Boolean,
    dockInteractive: Boolean,
    wheelTargetOpen: Boolean,
    hideCapsuleGlass: Boolean,
    dockRevealProvider: () -> Float,
    landScaleProvider: () -> Float,
    interactionSource: MutableInteractionSource,
    isPressed: Boolean,
    isDragging: Boolean,
    onDraggingChanged: (Boolean) -> Unit,
    onBoundsChanged: (Rect) -> Unit,
    onTap: (Rect?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val useLiveVitro = surfaceMaterial.usesOpticalRefraction && !dockPowerSave
    val pillShape = remember(barHeight) { RoundedCornerShape(barHeight * 0.5f) }
    val glassState = rememberSafeGlassEffectState(
        interactionSource = interactionSource,
        active = useLiveVitro && dockInteractive && !hideCapsuleGlass,
    )
    var restingRect by remember { mutableStateOf<Rect?>(null) }
    var pointerPos by remember { mutableStateOf<Offset?>(null) }

    val currentInteractive by rememberUpdatedState(dockInteractive)
    val currentAllowRubberProvider = rememberUpdatedState { !useLiveVitro && !wheelTargetOpen && dockRevealProvider() > 0.5f }
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDraggingChanged by rememberUpdatedState(onDraggingChanged)

    val lift by animateFloatAsState(
        targetValue = if (!useLiveVitro && (isPressed || isDragging) && dockInteractive && !wheelTargetOpen) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
        label = "readerCenterCapsuleLift",
    )
    val maxPullXPx = with(density) { 10.dp.toPx() }
    val maxPullYPx = with(density) { 12.dp.toPx() }
    val commitRadiusPx = with(density) { 46.dp.toPx() }
    val dragX = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }

    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
        label = "readerBookCapsuleProgress",
    )

    fun snapshotLiveBounds(): Rect? {
        val base = restingRect ?: return null
        val swellScale = 1f + 0.02f * lift
        val halfW = base.width * 0.5f * swellScale
        val halfH = base.height * 0.5f * swellScale
        val cx = base.center.x + dragX.value
        val cy = base.center.y + dragY.value
        return Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.height(outerHeight),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .onGloballyPositioned { coords ->
                    val r = coords.boundsInRoot()
                    restingRect = r
                    onBoundsChanged(r)
                }
                .offset {
                    IntOffset(
                        x = dragX.value.roundToInt(),
                        y = dragY.value.roundToInt(),
                    )
                }
                .drawBehind {
                    val effectiveReveal = if (hideCapsuleGlass) 0f else dockRevealProvider().coerceIn(0f, 1f)
                    if (!useLiveVitro && effectiveReveal > 0.004f && isLight && !dockPowerSave) {
                        val liftClamped = lift.coerceIn(0f, 1f)
                        val s = landScaleProvider() * (1f + 0.02f * lift)
                        val scaledW = size.width * s
                        val scaledH = size.height * s
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = (size.width - scaledW) * 0.5f,
                            top = (size.height - scaledH) * 0.5f,
                            width = scaledW,
                            height = scaledH,
                            spreadPx = (10.dp + 3.dp * liftClamped).toPx() * s,
                            tint = Color.Black,
                            alpha = (0.085f + 0.03f * liftClamped) * effectiveReveal,
                            cornerRadiusPx = scaledH * 0.5f,
                        )
                    }
                }
                .graphicsLayer {
                    alpha = if (hideCapsuleGlass) 0f else dockRevealProvider().coerceIn(0f, 1f)
                    val s = landScaleProvider() * (1f + 0.02f * lift)
                    scaleX = s
                    scaleY = s
                }
                .semantics(mergeDescendants = true) {
                    contentDescription = "$bookTitle，阅读进度 $percent%，点击打开书籍信息"
                    role = Role.Button
                    onClick(label = "打开书籍信息") {
                        if (currentInteractive) {
                            currentOnTap(restingRect)
                            true
                        } else {
                            false
                        }
                    }
                }
                .ios27GlassSurface(
                    shape = pillShape,
                    palette = effectiveGlassPalette,
                    style = style,
                    variant = READER_HUD_GLASS_VARIANT,
                    backdrop = backdrop,
                    tintOverride = lightDockTintOverride,
                    // Single-layer Vitro Liquid Glass: native SDF shadow + specular rim + iOS jelly stretch.
                    isInteractive = useLiveVitro && dockInteractive && !hideCapsuleGlass,
                    state = if (useLiveVitro) glassState else null,
                    interactionSource = if (useLiveVitro) interactionSource else null,
                    showContrastBorder = false,
                    darkPaperOverride = isPaperDark,
                    shadowScale = if (useLiveVitro && !hideCapsuleGlass) 1f else 0f,
                    isHidden = hideCapsuleGlass,
                    showFingerHighlight = false,
                )
                .ios27FeatheredCenterVeil(
                    isLight = isLight,
                    peakAlpha = 0.34f,
                    enabled = !useLiveVitro && isLight && surfaceMaterial.usesRealtimeBackdrop,
                )
                .readerDockOpticalSpecularRim(
                    isLight = isLight,
                    enabled = !useLiveVitro && surfaceMaterial.usesRealtimeBackdrop && !dockPowerSave,
                )
                .then(
                    if (useLiveVitro) {
                        Modifier.clickable(
                            enabled = dockInteractive && !hideCapsuleGlass,
                            interactionSource = interactionSource,
                            indication = null,
                        ) {
                            currentOnTap(snapshotLiveBounds())
                        }
                    } else {
                        Modifier.pointerInput(maxPullXPx, maxPullYPx, commitRadiusPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!currentInteractive) return@awaitEachGesture
                        val press = PressInteraction.Press(down.position)
                        if (!interactionSource.tryEmit(press)) {
                            scope.launch { interactionSource.emit(press) }
                        }
                        pointerPos = down.position
                        currentOnDraggingChanged(true)
                        var prevLocalX = down.position.x
                        var prevLocalY = down.position.y
                        var prevOffsetX = dragX.value
                        var prevOffsetY = dragY.value
                        var totalDx = 0f
                        var totalDy = 0f
                        var lifted = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    lifted = true
                                    change.consume()
                                    break
                                }
                                pointerPos = change.position
                                val curOffsetX = dragX.value
                                val curOffsetY = dragY.value
                                totalDx += (change.position.x + curOffsetX) - (prevLocalX + prevOffsetX)
                                totalDy += (change.position.y + curOffsetY) - (prevLocalY + prevOffsetY)
                                prevLocalX = change.position.x
                                prevLocalY = change.position.y
                                prevOffsetX = curOffsetX
                                prevOffsetY = curOffsetY
                                val allowRubber = currentAllowRubberProvider.value()
                                val pullX = if (allowRubber) dockRubberBand(totalDx, maxPullXPx) else 0f
                                val pullY = if (allowRubber) dockRubberBand(totalDy, maxPullYPx) else 0f
                                scope.launch {
                                    dragX.snapTo(pullX)
                                    dragY.snapTo(pullY)
                                }
                                change.consume()
                            }
                        } finally {
                            currentOnDraggingChanged(false)
                            val endInteraction = if (lifted) {
                                PressInteraction.Release(press)
                            } else {
                                PressInteraction.Cancel(press)
                            }
                            if (!interactionSource.tryEmit(endInteraction)) {
                                scope.launch { interactionSource.emit(endInteraction) }
                            }
                            scope.launch {
                                dragX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                                )
                            }
                            scope.launch {
                                dragY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                                )
                            }
                        }
                        if (lifted && hypot(totalDx, totalDy) <= commitRadiusPx) {
                            currentOnTap(snapshotLiveBounds())
                        }
                    }
                }
                    },
                )
                .vitroFingerSpotlight(
                    shape = pillShape,
                    accentColor = activeTint,
                    isDarkSurface = !isLight,
                    enabled = !useLiveVitro && dockInteractive,
                    pointerOverride = pointerPos,
                    pressedOverride = isPressed || isDragging,
                    externalPointer = true,
                    maxRadiusDp = 64.dp,
                    intensity = 0.80f,
                ),
        ) {
            val isRtlProgress = style.verticalWriting || (LocalReaderMangaMode.current && style.mangaRtlEnabled)
            ReaderBookCapsuleInterior(
                book = book,
                bookTitle = bookTitle,
                percent = percent,
                progress = smoothProgress,
                pillShape = pillShape,
                palette = effectiveGlassPalette,
                activeTint = activeTint,
                chapterTitleInk = chapterTitleInk,
                isLight = isLight,
                isMarqueeActive = dockInteractive && !hideCapsuleGlass,
                isRtlProgress = isRtlProgress,
            )
        }
    }
}

@Composable
internal fun ReaderBookCapsuleInterior(
    book: BookEntry,
    bookTitle: String,
    percent: Int,
    progress: Float,
    pillShape: Shape,
    palette: AppPalette,
    activeTint: Color,
    chapterTitleInk: Color,
    isLight: Boolean,
    isMarqueeActive: Boolean = true,
    isRtlProgress: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val fillStartColor = activeTint.copy(alpha = if (isLight) 0.13f else 0.22f)
    val fillEndColor = lerpColor(activeTint, palette.primary, 0.35f)
        .copy(alpha = if (isLight) 0.22f else 0.34f)
    val safeProg = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(pillShape)
            .drawWithCache {
                val fillW = size.width * safeProg
                if (fillW <= 1f) {
                    onDrawBehind {}
                } else if (safeProg >= 0.992f) {
                    val fullBrush = Brush.horizontalGradient(
                        colors = if (isRtlProgress) listOf(fillEndColor, fillStartColor) else listOf(fillStartColor, fillEndColor),
                        startX = 0f,
                        endX = size.width.coerceAtLeast(1f),
                    )
                    onDrawBehind {
                        drawRect(
                            brush = fullBrush,
                            topLeft = Offset.Zero,
                            size = size,
                        )
                    }
                } else if (isRtlProgress) {
                    val featherPx = minOf(22.dp.toPx(), size.width * 0.16f).coerceAtLeast(1f)
                    val featherSpan = (fillW + featherPx * 0.45f).coerceAtMost(size.width).coerceAtLeast(1f)
                    val rectLeft = (size.width - featherSpan).coerceAtLeast(0f)
                    val solidSpan = (fillW - featherPx * 0.55f).coerceAtLeast(0f)
                    val solidStop = (1f - solidSpan / featherSpan).coerceIn(0.03f, 1f)
                    val midStop = (1f - fillW / featherSpan).coerceIn(0.01f, (solidStop - 0.005f).coerceAtLeast(0.01f))
                    val partialBrush = Brush.horizontalGradient(
                        0f to Color.Transparent,
                        midStop to fillEndColor.copy(alpha = fillEndColor.alpha * 0.32f),
                        solidStop to fillEndColor,
                        1f to fillStartColor,
                        startX = rectLeft,
                        endX = size.width,
                    )
                    val rectSize = Size(featherSpan, size.height)
                    onDrawBehind {
                        drawRect(
                            brush = partialBrush,
                            topLeft = Offset(rectLeft, 0f),
                            size = rectSize,
                        )
                    }
                } else {
                    val featherPx = minOf(22.dp.toPx(), size.width * 0.16f).coerceAtLeast(1f)
                    val featherEnd = (fillW + featherPx * 0.45f).coerceAtMost(size.width).coerceAtLeast(1f)
                    val solidEnd = (fillW - featherPx * 0.55f).coerceAtLeast(0f)
                    val solidStop = (solidEnd / featherEnd).coerceIn(0f, 0.97f)
                    val midStop = (fillW / featherEnd).coerceIn(solidStop + 0.005f, 0.99f)
                    val partialBrush = Brush.horizontalGradient(
                        0f to fillStartColor,
                        solidStop to fillEndColor,
                        midStop to fillEndColor.copy(alpha = fillEndColor.alpha * 0.32f),
                        1f to Color.Transparent,
                        startX = 0f,
                        endX = featherEnd,
                    )
                    val rectSize = Size(featherEnd, size.height)
                    onDrawBehind {
                        drawRect(
                            brush = partialBrush,
                            topLeft = Offset.Zero,
                            size = rectSize,
                        )
                    }
                }
            },
    ) {
        val showCover = book.format != BookFormat.txt
        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                if (showCover) {
                    ReaderDockMiniCover(
                        book = book,
                        bookTitle = bookTitle,
                        palette = palette,
                        activeTint = activeTint,
                        isLight = isLight,
                    )
                }
                val titleHalo = remember(isLight) {
                    glassLegibleTextShadow(isLight = isLight, subtle = true)
                }
                ReaderDockAutoMarqueeTitle(
                    title = bookTitle,
                    color = chapterTitleInk.copy(alpha = 0.96f),
                    titleHalo = titleHalo,
                    active = isMarqueeActive,
                )
            },
        ) { measurables, constraints ->
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val coverStartPx = 14.dp.roundToPx()
            val coverGapPx = 8.dp.roundToPx()
            val edgePadPx = 16.dp.roundToPx()

            val coverPlaceable = if (showCover && measurables.size >= 2) {
                measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
            } else {
                null
            }
            val titleMeasurable = if (coverPlaceable != null) measurables[1] else measurables[0]

            val leftBound = if (coverPlaceable != null) {
                (coverStartPx + coverPlaceable.width + coverGapPx).coerceAtMost(w)
            } else {
                edgePadPx.coerceAtMost(w)
            }
            val rightBound = (w - edgePadPx).coerceAtLeast(leftBound)
            val maxTitleW = (rightBound - leftBound).coerceAtLeast(0)
            val titlePlaceable = titleMeasurable.measure(
                constraints.copy(
                    minWidth = 0,
                    maxWidth = maxTitleW,
                    minHeight = 0,
                ),
            )

            // Center title geometrically within the entire capsule width whenever it clears the pinned cover.
            val idealTitleX = (w - titlePlaceable.width) / 2
            val maxTitleX = (rightBound - titlePlaceable.width).coerceAtLeast(leftBound)
            val titleX = idealTitleX.coerceIn(leftBound, maxTitleX)
            val titleY = (h - titlePlaceable.height) / 2

            layout(w, h) {
                coverPlaceable?.placeRelative(
                    x = coverStartPx,
                    y = (h - coverPlaceable.height) / 2,
                )
                titlePlaceable.placeRelative(
                    x = titleX,
                    y = titleY,
                )
            }
        }
    }
}

/**
 * Apple Music-style smooth horizontal marquee for overflowing Reader Dock book titles:
 * - Short titles: static centered, zero animation / zero offscreen layer.
 * - Overflowing titles: 1.5s initial pause -> steady 30dp/s seamless loop (40dp gap) -> 2.2s pause at start.
 * - Dynamic feathering: right-edge fade at rest, dual left+right fade while scrolling.
 * - Automatically pauses & resets cleanly to 0 when the Dock is hidden.
 */
@Composable
private fun ReaderDockAutoMarqueeTitle(
    title: String,
    color: Color,
    titleHalo: Shadow,
    active: Boolean,
) {
    val density = LocalDensity.current
    val gapPx = with(density) { 40.dp.toPx() }
    val velocityPxPerSec = with(density) { 30.dp.toPx() }.coerceAtLeast(16f)
    val leftFadePx = with(density) { 14.dp.toPx() }
    val rightFadePx = with(density) { 18.dp.toPx() }

    var viewportW by remember { mutableIntStateOf(0) }
    var contentW by remember { mutableIntStateOf(0) }
    val scrollOffset = remember(title) { Animatable(0f) }
    val isOverflowing = contentW > viewportW + 1 && viewportW > 0

    LaunchedEffect(title, active, isOverflowing, contentW, viewportW) {
        scrollOffset.snapTo(0f)
        if (!active || !isOverflowing) return@LaunchedEffect
        val cycleDistancePx = contentW.toFloat() + gapPx
        val scrollDurationMs = ((cycleDistancePx / velocityPxPerSec) * 1000f)
            .roundToInt()
            .coerceIn(1800, 32000)
        delay(1500L)
        while (true) {
            scrollOffset.animateTo(
                targetValue = cycleDistancePx,
                animationSpec = tween(
                    durationMillis = scrollDurationMs,
                    easing = LinearEasing,
                ),
            )
            scrollOffset.snapTo(0f)
            delay(2200L)
        }
    }

    val textStyle = remember(titleHalo) {
        TextStyle(
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            shadow = titleHalo,
        )
    }

    Layout(
        modifier = Modifier
            .clipToBounds()
            .then(
                if (isOverflowing) {
                    Modifier
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            val w = size.width.coerceAtLeast(1f)
                            val curScroll = scrollOffset.value
                            val showLeftFade = curScroll > 1f
                            val lFade = if (showLeftFade) minOf(leftFadePx, w * 0.18f) else 0f
                            val rFade = minOf(rightFadePx, w * 0.22f)
                            val leftStop = (lFade / w).coerceIn(0f, 0.25f)
                            val rightStop = ((w - rFade) / w).coerceIn(0.65f, 1f)
                            val brush = if (showLeftFade) {
                                Brush.horizontalGradient(
                                    0f to Color.Transparent,
                                    leftStop to Color.Black,
                                    rightStop to Color.Black,
                                    1f to Color.Transparent,
                                )
                            } else {
                                Brush.horizontalGradient(
                                    0f to Color.Black,
                                    rightStop to Color.Black,
                                    1f to Color.Transparent,
                                )
                            }
                            drawRect(brush = brush, blendMode = BlendMode.DstIn)
                        }
                } else {
                    Modifier
                },
            ),
        content = {
            Text(
                text = title,
                color = color,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Start,
                overflow = TextOverflow.Visible,
                style = textStyle,
            )
            if (isOverflowing) {
                Text(
                    text = title,
                    color = color,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Start,
                    overflow = TextOverflow.Visible,
                    style = textStyle,
                )
            }
        },
    ) { measurables, constraints ->
        val unconstrained = constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0)
        val primary = measurables[0].measure(unconstrained)
        val secondary = measurables.getOrNull(1)?.measure(unconstrained)
        val maxW = constraints.maxWidth.coerceAtLeast(0)
        val measuredW = primary.width
        val layoutW = measuredW.coerceAtMost(maxW)
        if (viewportW != maxW) viewportW = maxW
        if (contentW != measuredW) contentW = measuredW

        layout(layoutW, primary.height) {
            if (measuredW <= maxW) {
                primary.placeRelative(0, 0)
            } else {
                val dx = -scrollOffset.value.roundToInt()
                val gapInt = gapPx.roundToInt()
                primary.placeRelative(dx, 0)
                secondary?.placeRelative(dx + measuredW + gapInt, 0)
            }
        }
    }
}

@Composable
private fun ReaderDockMiniCover(
    book: BookEntry,
    bookTitle: String,
    palette: AppPalette,
    activeTint: Color,
    isLight: Boolean,
) {
    val hasCoverPath = !book.coverPath.isNullOrBlank()
    val tick = CoverAssetCache.versionTick
    val thumb = if (hasCoverPath) {
        remember(book.id, book.coverPath, tick) {
            CoverAssetCache.getThumb(book.id)
        }
    } else {
        null
    }
    if (hasCoverPath) {
        LaunchedEffect(book.id, book.coverPath) {
            CoverAssetCache.ensureLoaded(book)
        }
    }

    val audiobookHost = LocalAudiobookHost.current
    val coverShape = RoundedCornerShape(6.dp)
    val rimColor = if (isLight) {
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
                    val r = coords.unclippedBoundsInRoot()
                    if (r.width >= 16f && r.height >= 20f) {
                        audiobookHost?.anchorCoverBoundsState?.value = r
                    }
                }
            }
            .clip(coverShape)
            .background(if (isLight) Color(0xFFE7E8EF) else Color(0xFF282B36))
            .border(width = 0.5.dp, color = rimColor, shape = coverShape),
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb,
                contentDescription = bookTitle,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val spineColor = CoverAssetCache.getAmbientColor(book, 0, palette).let {
                if (it.alpha <= 0.01f) activeTint else it
            }
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(spineColor.copy(alpha = 0.72f)),
                )
                Text(
                    text = bookTitle.take(1).ifEmpty { "书" },
                    color = if (isLight) Color(0xFF333743) else Color(0xFFE4E7F2),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(start = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ReaderChapterTitleStrip(
    chapterTitle: String,
    chapterTitleInk: Color,
    activeTint: Color,
    isLight: Boolean,
    isPaperDark: Boolean,
    style: ReadingStyle,
    backdrop: GlassBackdrop,
    effectiveGlassPalette: AppPalette,
    lightDockTintOverride: Color,
    dockPowerSave: Boolean,
    dockInteractive: Boolean,
    siblingAlphaProvider: () -> Float = DefaultDockOneProvider,
    landScaleProvider: () -> Float = DefaultDockOneProvider,
    ttsState: TtsPlaybackState,
    isMangaMode: Boolean = false,
    audiobookPlayerExpanded: Boolean = false,
    audiobookSourceCapsuleAlphaProvider: () -> Float = DefaultDockOneProvider,
    onStartOrToggleTts: () -> Unit,
    onOpenListenFromStrip: (Rect?) -> Unit,
    onCycleTtsSpeed: () -> Unit,
    onOpenTtsSettings: (Rect?) -> Unit,
    onStopTts: () -> Unit,
    onStripBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val stripShape = RoundedCornerShape(27.dp)
    val stripInteraction = remember { MutableInteractionSource() }
    val latestSourceCapsuleAlphaProvider = rememberUpdatedState(audiobookSourceCapsuleAlphaProvider)
    val handoffHidden by remember {
        derivedStateOf {
            latestSourceCapsuleAlphaProvider.value().coerceIn(0f, 1f) <= 0.01f
        }
    }
    val handoffAllowInput by remember {
        derivedStateOf {
            latestSourceCapsuleAlphaProvider.value().coerceIn(0f, 1f) >= 0.95f
        }
    }
    val useLiveVitro = surfaceMaterial.usesOpticalRefraction && !dockPowerSave
    val stripInteractiveNow = dockInteractive && !audiobookPlayerExpanded && handoffAllowInput
    val stripHiddenNow = audiobookPlayerExpanded || handoffHidden
    val stripGlassState = rememberSafeGlassEffectState(
        interactionSource = stripInteraction,
        active = useLiveVitro && stripInteractiveNow && !stripHiddenNow,
    )
    val isolatedStripBackdrop = rememberIsolatedVitroBackdrop(backdrop) ?: backdrop
    var stripBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var stripCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val dragOffsetXState = remember { mutableFloatStateOf(0f) }
    val dragOffsetYState = remember { mutableFloatStateOf(0f) }
    var snapBackJob by remember { mutableStateOf<Job?>(null) }
    var isDragging by remember { mutableStateOf(false) }
    val pointerPosState = remember { mutableStateOf(Offset.Unspecified) }
    val spotlightPressedState = remember { mutableStateOf(false) }
    val maxPullXPx = with(density) { 24.dp.toPx() }
    val maxPullYPx = with(density) { 18.dp.toPx() }
    val currentInteractive by rememberUpdatedState(stripInteractiveNow)

    val liftScale by animateFloatAsState(
        targetValue = if (isDragging) 1.035f else 1f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 500f),
        label = "chapterStripLiftScale",
    )

    fun snapshotLiveBounds(): Rect? {
        val c = stripCoords
        if (c != null && c.isAttached) {
            return c.boundsInRoot().also { stripBoundsInRoot = it }
        }
        return stripBoundsInRoot
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    stripCoords = coords
                    val r = coords.boundsInRoot()
                    stripBoundsInRoot = r
                    onStripBoundsChanged(r)
                }
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .offset {
                    IntOffset(
                        x = dragOffsetXState.floatValue.roundToInt(),
                        y = dragOffsetYState.floatValue.roundToInt(),
                    )
                }
                .drawBehind {
                    syncVitroBackdropCoordinates(
                        from = backdrop,
                        to = isolatedStripBackdrop,
                    )
                    val siblingClamped = siblingAlphaProvider().coerceIn(0f, 1f)
                    val handoffAlpha = audiobookSourceCapsuleAlphaProvider().coerceIn(0f, 1f)
                    val alphaClamped = siblingClamped * handoffAlpha
                    val landS = landScaleProvider()
                    if (!useLiveVitro && alphaClamped > 0.004f && isLight && !dockPowerSave) {
                        val s = (0.94f + 0.06f * siblingClamped) * liftScale * landS
                        val scaledW = size.width * s
                        val scaledH = size.height * s
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = (size.width - scaledW) * 0.5f,
                            top = (size.height - scaledH) * 0.5f,
                            width = scaledW,
                            height = scaledH,
                            spreadPx = 10.dp.toPx() * s,
                            tint = Color.Black,
                            alpha = 0.085f * alphaClamped,
                            cornerRadiusPx = scaledH * 0.5f,
                        )
                    }
                }
                .graphicsLayer {
                    val siblingClamped = siblingAlphaProvider().coerceIn(0f, 1f)
                    val handoffAlpha = audiobookSourceCapsuleAlphaProvider().coerceIn(0f, 1f)
                    val alphaClamped = siblingClamped * handoffAlpha
                    alpha = alphaClamped
                    val s = (0.94f + 0.06f * siblingClamped) * liftScale * landScaleProvider()
                    scaleX = s
                    scaleY = s
                }
                .ios27GlassSurface(
                    shape = stripShape,
                    palette = effectiveGlassPalette,
                    style = style,
                    variant = READER_HUD_GLASS_VARIANT,
                    backdrop = isolatedStripBackdrop,
                    tintOverride = lightDockTintOverride,
                    // Single-layer Vitro Liquid Glass: native SDF shadow + specular rim + iOS jelly stretch.
                    isInteractive = useLiveVitro && stripInteractiveNow && !stripHiddenNow,
                    state = if (useLiveVitro) stripGlassState else null,
                    interactionSource = if (useLiveVitro) stripInteraction else null,
                    showContrastBorder = false,
                    darkPaperOverride = isPaperDark,
                    shadowScale = if (useLiveVitro && !stripHiddenNow) 1f else 0f,
                    isHidden = stripHiddenNow,
                    showFingerHighlight = false,
                )
                .ios27FeatheredCenterVeil(
                    isLight = isLight,
                    peakAlpha = 0.24f,
                    enabled = !useLiveVitro && isLight && surfaceMaterial.usesRealtimeBackdrop,
                )
                .readerDockOpticalSpecularRim(
                    isLight = isLight,
                    enabled = !useLiveVitro && surfaceMaterial.usesRealtimeBackdrop && !dockPowerSave,
                )
                .then(
                    if (useLiveVitro) {
                        Modifier
                    } else {
                        Modifier.pointerInput(maxPullXPx, maxPullYPx) {
                    val dragSlopPx = viewConfiguration.touchSlop * 0.70f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (!currentInteractive) return@awaitEachGesture
                        val press = PressInteraction.Press(down.position)
                        if (!stripInteraction.tryEmit(press)) {
                            scope.launch { stripInteraction.emit(press) }
                        }
                        snapBackJob?.cancel()
                        pointerPosState.value = down.position
                        spotlightPressedState.value = true
                        var prevLocalX = down.position.x
                        var prevLocalY = down.position.y
                        var prevOffsetX = dragOffsetXState.floatValue
                        var prevOffsetY = dragOffsetYState.floatValue
                        var totalDx = 0f
                        var totalDy = 0f
                        var engagedDrag = false
                        var lifted = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    lifted = true
                                    if (engagedDrag) {
                                        change.consume()
                                    }
                                    break
                                }
                                pointerPosState.value = change.position
                                val curOffsetX = dragOffsetXState.floatValue
                                val curOffsetY = dragOffsetYState.floatValue
                                totalDx += (change.position.x + curOffsetX) - (prevLocalX + prevOffsetX)
                                totalDy += (change.position.y + curOffsetY) - (prevLocalY + prevOffsetY)
                                prevLocalX = change.position.x
                                prevLocalY = change.position.y
                                prevOffsetX = curOffsetX
                                prevOffsetY = curOffsetY
                                if (!engagedDrag && hypot(totalDx, totalDy) > dragSlopPx) {
                                    engagedDrag = true
                                    isDragging = true
                                }
                                if (engagedDrag) {
                                    dragOffsetXState.floatValue = dockRubberBand(totalDx, maxPullXPx)
                                    dragOffsetYState.floatValue = dockRubberBand(totalDy, maxPullYPx)
                                    change.consume()
                                }
                            }
                        } finally {
                            spotlightPressedState.value = false
                            val endInteraction = if (lifted) {
                                PressInteraction.Release(press)
                            } else {
                                PressInteraction.Cancel(press)
                            }
                            if (!stripInteraction.tryEmit(endInteraction)) {
                                scope.launch { stripInteraction.emit(endInteraction) }
                            }
                            if (engagedDrag) {
                                isDragging = false
                                val releaseX = dragOffsetXState.floatValue
                                val releaseY = dragOffsetYState.floatValue
                                snapBackJob?.cancel()
                                snapBackJob = scope.launch {
                                    launch {
                                        animate(
                                            initialValue = releaseX,
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                                        ) { v, _ -> dragOffsetXState.floatValue = v }
                                    }
                                    launch {
                                        animate(
                                            initialValue = releaseY,
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                                        ) { v, _ -> dragOffsetYState.floatValue = v }
                                    }
                                }
                            }
                        }
                    }
                }
                    },
                )
                .vitroFingerSpotlight(
                    shape = stripShape,
                    accentColor = activeTint,
                    isDarkSurface = !isLight,
                    enabled = stripInteractiveNow,
                    pointerProvider = { pointerPosState.value },
                    pressedState = spotlightPressedState,
                    externalPointer = true,
                    maxRadiusDp = 64.dp,
                    intensity = 0.78f,
                )
                .clickable(
                    enabled = stripInteractiveNow,
                    interactionSource = stripInteraction,
                    indication = null,
                ) {},
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(stripShape)
                    .padding(horizontal = 12.dp),
            ) {
            val chapterHalo = remember(isLight) {
                glassLegibleTextShadow(isLight = isLight, subtle = true)
            }
            AnimatedContent(
                targetState = ttsState.active && !isMangaMode,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(130))
                },
                label = "chapterStripTtsMorph",
            ) { ttsActive ->
                if (!ttsActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (!isMangaMode) {
                            // Symmetrical leading spacer keeps chapter title optically centered against the right headphones icon
                            Spacer(modifier = Modifier.width(34.dp))
                        }
                        var chapterTitleOverflow by remember(chapterTitle) { mutableStateOf(false) }
                        Text(
                            text = chapterTitle,
                            color = chapterTitleInk.copy(alpha = 0.88f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            onTextLayout = { chapterTitleOverflow = it.didOverflowWidth || it.hasVisualOverflow },
                            textAlign = if (chapterTitleOverflow) TextAlign.Start else TextAlign.Center,
                            style = TextStyle(
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                shadow = chapterHalo,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .readerRightEdgeFadeMask(enabled = chapterTitleOverflow, fadeWidthDp = 22.dp),
                        )
                        if (!isMangaMode) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .glassPressable(
                                        onClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onOpenListenFromStrip(snapshotLiveBounds())
                                        },
                                        shape = CircleShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        enabled = stripInteractiveNow,
                                        haptic = null,
                                        isDarkSurface = isPaperDark,
                                        contentDescription = "打开听书页",
                                    ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = null,
                                    tint = chapterTitleInk.copy(alpha = if (isLight) 0.72f else 0.82f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                } else {
                    val total = ttsState.totalSentences.coerceAtLeast(1)
                    val curIdx = ttsState.sentenceIndex.coerceIn(0, total - 1)
                    val speedText = String.format(Locale.US, "%.1f×", ttsState.speechRate)
                    val timerActive = ttsState.sleepTimerMinutes != null || ttsState.sleepAtChapterEnd

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // Frameless Play / Pause floating glyph (press halo provided by glassPressable)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .glassPressable(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onStartOrToggleTts()
                                    },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = stripInteractiveNow,
                                    haptic = null,
                                    isDarkSurface = isPaperDark,
                                    contentDescription = if (ttsState.isPlaying) "暂停听书" else "继续听书",
                                ),
                        ) {
                            Icon(
                                imageVector = if (ttsState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = activeTint,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        // Clean single-row chapter title + sentence counter (tap expands full Audiobook player)
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .glassPressable(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onOpenTtsSettings(snapshotLiveBounds())
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    tier = GlassPressTier.Row,
                                    enabled = stripInteractiveNow,
                                    haptic = null,
                                    isDarkSurface = isPaperDark,
                                    contentDescription = "展开听书页",
                                )
                                .padding(horizontal = 4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                var ttsTitleOverflow by remember(chapterTitle) { mutableStateOf(false) }
                                Text(
                                    text = chapterTitle,
                                    color = chapterTitleInk.copy(alpha = 0.90f),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip,
                                    onTextLayout = { ttsTitleOverflow = it.didOverflowWidth || it.hasVisualOverflow },
                                    style = TextStyle(
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        shadow = chapterHalo,
                                    ),
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .readerRightEdgeFadeMask(enabled = ttsTitleOverflow, fadeWidthDp = 16.dp),
                                )
                                Text(
                                    text = " · ${curIdx + 1}/$total 句",
                                    color = activeTint,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = TextStyle(
                                        fontFeatureSettings = "tnum",
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        shadow = chapterHalo,
                                    ),
                                )
                            }
                        }

                        // Frameless speed quick cycle text button (press halo provided by glassPressable)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(CircleShape)
                                .glassPressable(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onCycleTtsSpeed()
                                    },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = stripInteractiveNow,
                                    haptic = null,
                                    isDarkSurface = isPaperDark,
                                    contentDescription = "切换语速",
                                )
                                .padding(horizontal = 7.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = speedText,
                                color = chapterTitleInk.copy(alpha = 0.90f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(
                                    fontFeatureSettings = "tnum",
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    shadow = chapterHalo,
                                ),
                            )
                        }

                        // Sleep timer / settings button
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .glassPressable(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onOpenTtsSettings(snapshotLiveBounds())
                                    },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = stripInteractiveNow,
                                    haptic = null,
                                    isDarkSurface = isPaperDark,
                                    contentDescription = "定时与音色设置",
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = if (timerActive) activeTint else chapterTitleInk.copy(alpha = 0.76f),
                                modifier = Modifier.size(16.dp),
                            )
                        }

                        // Direct one-tap stop TTS button (returns cleanly to normal chapter strip)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .glassPressable(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onStopTts()
                                    },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = stripInteractiveNow,
                                    haptic = null,
                                    isDarkSurface = isPaperDark,
                                    contentDescription = "停止听书",
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = chapterTitleInk.copy(alpha = 0.68f),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

/**
 * Compact upward-morphing TTS Settings Panel (hosted inside ReaderMorphingSheetHost):
 * speech rate slider with tactile detent ticks at 1.0×/1.5×/2.0×, sleep timer pills,
 * voice selector, follow-highlight switch, and stop button.
 */
@Composable
internal fun ReaderTtsSettingsPanel(
    chapterTitle: String = "",
    ttsState: TtsPlaybackState,
    palette: AppPalette,
    glass: ReaderGlassColors,
    isInteractive: Boolean,
    onTogglePlayPause: () -> Unit = {},
    onSkipSentence: (Int) -> Unit = {},
    onOpenFullScreenPlayer: (() -> Unit)? = null,
    onSetSpeechRate: (Float) -> Unit,
    onSetSleepTimer: (minutes: Int?, atChapterEnd: Boolean) -> Unit,
    onSelectVoice: (String?) -> Unit,
    onSetFollowHighlight: (Boolean) -> Unit,
    onStopTts: () -> Unit,
    onPullDownDelta: ((Float) -> Unit)? = null,
    onPullDownRelease: ((Float) -> Unit)? = null,
    onClose: () -> Unit,
) {
    val view = LocalView.current
    val accent = remember(glass.dark, palette.primarySoft, palette.accentText) {
        if (glass.dark) lerpColor(palette.primarySoft, Color.White, 0.22f) else palette.accentText
    }
    var lastDetentKey by remember { mutableStateOf("") }
    val latestOnPullDownDelta by rememberUpdatedState(onPullDownDelta)
    val latestOnPullDownRelease by rememberUpdatedState(onPullDownRelease)
    val totalSentences = ttsState.totalSentences.coerceAtLeast(0)
    val currentSentenceNumber = if (totalSentences > 0) (ttsState.sentenceIndex + 1).coerceIn(1, totalSentences) else 0
    val headerSubtitle = remember(chapterTitle, currentSentenceNumber, totalSentences) {
        buildString {
            if (chapterTitle.isNotBlank()) append(chapterTitle)
            if (totalSentences > 0) {
                if (isNotEmpty()) append(" · ")
                append("$currentSentenceNumber/$totalSentences 句")
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(11.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        // Pull-down grabber + Header (pull down anywhere here to elastically dismiss back into bottom strip)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(isInteractive) {
                    if (!isInteractive) return@pointerInput
                    var tracker = VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = {
                            tracker = VelocityTracker()
                        },
                        onVerticalDrag = { change, dragAmount ->
                            tracker.addPosition(change.uptimeMillis, change.position)
                            latestOnPullDownDelta?.invoke(dragAmount)
                        },
                        onDragEnd = {
                            val vy = tracker.calculateVelocity().y
                            latestOnPullDownRelease?.invoke(vy)
                        },
                        onDragCancel = {
                            latestOnPullDownRelease?.invoke(0f)
                        },
                    )
                },
        ) {
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(glass.muted.copy(alpha = if (glass.dark) 0.42f else 0.30f)),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Headphones,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "听书",
                        color = glass.text,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    if (headerSubtitle.isNotEmpty()) {
                        Text(
                            text = headerSubtitle,
                            color = glass.muted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
                if (onOpenFullScreenPlayer != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(glass.pill)
                            .glassPressable(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onOpenFullScreenPlayer()
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.Orb,
                                enabled = isInteractive,
                                haptic = null,
                                isDarkSurface = glass.dark,
                                contentDescription = "展开全屏听书",
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = null,
                            tint = glass.muted,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(glass.pill)
                        .glassPressable(
                            onClick = onClose,
                            shape = CircleShape,
                            tier = GlassPressTier.Orb,
                            enabled = isInteractive,
                            haptic = HapticFeedbackType.TextHandleMove,
                            isDarkSurface = glass.dark,
                            contentDescription = "关闭听书面板",
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = glass.text,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        // Sleek in-Reader Transport Row: [Prev Sentence] [Play / Pause Primary Pill] [Next Sentence]
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 48.dp, height = 40.dp)
                    .clip(CircleShape)
                    .background(glass.pill)
                    .glassPressable(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSkipSentence(-1)
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = isInteractive && totalSentences > 1,
                        haptic = null,
                        isDarkSurface = glass.dark,
                        contentDescription = "上一句",
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = null,
                    tint = if (totalSentences > 1) glass.text else glass.muted.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(
                        accent.copy(alpha = if (ttsState.isPlaying) (if (glass.dark) 0.28f else 0.16f) else (if (glass.dark) 0.22f else 0.13f)),
                    )
                    .glassPressable(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onTogglePlayPause()
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = isInteractive,
                        haptic = null,
                        isDarkSurface = glass.dark,
                        contentDescription = if (ttsState.isPlaying) "暂停听书" else "开始听书",
                    ),
            ) {
                Icon(
                    imageVector = if (ttsState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        ttsState.isPlaying -> "暂停朗读"
                        ttsState.active && totalSentences > 0 -> "开始朗读"
                        else -> "开始听书"
                    },
                    color = accent,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 48.dp, height = 40.dp)
                    .clip(CircleShape)
                    .background(glass.pill)
                    .glassPressable(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSkipSentence(1)
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = isInteractive && totalSentences > 1,
                        haptic = null,
                        isDarkSurface = glass.dark,
                        contentDescription = "下一句",
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = null,
                    tint = if (totalSentences > 1) glass.text else glass.muted.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Speech Rate Slider (0.5x – 3.0x) with magnetic detent ticks at 1.0x / 1.5x / 2.0x
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "语速",
                    color = glass.muted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = String.format(Locale.US, "%.2f×", ttsState.speechRate),
                    color = accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            Slider(
                value = ttsState.speechRate.coerceIn(0.5f, 3.0f),
                onValueChange = { raw ->
                    val stepped = (raw * 20f).roundToInt() / 20f
                    val snapped = when {
                        abs(stepped - 1.0f) <= 0.06f -> 1.0f
                        abs(stepped - 1.5f) <= 0.06f -> 1.5f
                        abs(stepped - 2.0f) <= 0.06f -> 2.0f
                        else -> stepped
                    }
                    val detentTag = if (snapped == 1.0f || snapped == 1.5f || snapped == 2.0f) "$snapped" else ""
                    if (detentTag.isNotEmpty() && detentTag != lastDetentKey) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    lastDetentKey = detentTag
                    onSetSpeechRate(snapped)
                },
                valueRange = 0.5f..3.0f,
                enabled = isInteractive,
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = glass.pill,
                ),
                modifier = Modifier.fillMaxWidth().height(28.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                listOf(0.8f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { preset ->
                    val selected = abs(ttsState.speechRate - preset) < 0.04f
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) accent.copy(alpha = if (glass.dark) 0.24f else 0.14f) else glass.pill)
                            .glassPressable(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSetSpeechRate(preset)
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                enabled = isInteractive,
                                haptic = null,
                                isDarkSurface = glass.dark,
                            )
                            .padding(vertical = 5.dp),
                    ) {
                        Text(
                            text = if (preset == 1.25f) "1.25×" else String.format(Locale.US, "%.1f×", preset),
                            color = if (selected) accent else glass.muted,
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }

        // Sleep Timer
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "睡眠定时",
                color = glass.muted,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val options: List<Triple<String, Int?, Boolean>> = listOf(
                    Triple("关闭", null, false),
                    Triple("15分", 15, false),
                    Triple("30分", 30, false),
                    Triple("60分", 60, false),
                    Triple("本章完", null, true),
                )
                options.forEach { (label, mins, chEnd) ->
                    val active = (ttsState.sleepAtChapterEnd == chEnd) && (ttsState.sleepTimerMinutes == mins)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (active) accent.copy(alpha = if (glass.dark) 0.24f else 0.14f) else glass.pill)
                            .glassPressable(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSetSleepTimer(mins, chEnd)
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                enabled = isInteractive,
                                haptic = null,
                                isDarkSurface = glass.dark,
                            )
                            .padding(vertical = 6.dp),
                    ) {
                        Text(
                            text = label,
                            color = if (active) accent else glass.muted,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Voice Selection (horizontal borderless pill row)
        if (ttsState.availableVoices.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "朗读音色",
                    color = glass.muted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    val isDefault = ttsState.selectedVoiceName == null
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isDefault) accent.copy(alpha = if (glass.dark) 0.24f else 0.14f) else glass.pill)
                            .glassPressable(
                                onClick = { onSelectVoice(null) },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                enabled = isInteractive,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                            )
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "系统默认",
                            color = if (isDefault) accent else glass.text,
                            fontSize = 11.5.sp,
                            fontWeight = if (isDefault) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                    ttsState.availableVoices.take(8).forEach { voice ->
                        val active = ttsState.selectedVoiceName == voice.name
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) accent.copy(alpha = if (glass.dark) 0.24f else 0.14f) else glass.pill)
                                .glassPressable(
                                    onClick = { onSelectVoice(voice.name) },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = isInteractive,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = glass.dark,
                                )
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = voice.displayName,
                                color = if (active) accent else glass.text,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Follow-Highlight Switch + Stop TTS
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(glass.pill)
                    .glassPressable(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSetFollowHighlight(!ttsState.followHighlight)
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = isInteractive,
                        haptic = null,
                        isDarkSurface = glass.dark,
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "跟读高亮",
                    color = glass.text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(width = 32.dp, height = 18.dp)
                        .clip(CircleShape)
                        .background(
                            if (ttsState.followHighlight) accent else glass.subtle.copy(alpha = 0.35f),
                        )
                        .padding(2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .align(if (ttsState.followHighlight) Alignment.CenterEnd else Alignment.CenterStart)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFFE5484D).copy(alpha = if (glass.dark) 0.22f else 0.13f))
                    .glassPressable(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onStopTts()
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = isInteractive,
                        haptic = null,
                        isDarkSurface = glass.dark,
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "停止听书",
                    color = Color(0xFFE5484D),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Minimalist 88×28dp breathing liquid-glass soundwave capsule displayed at bottom-center
 * when TTS is actively playing and reader HUD chrome is hidden.
 * Tap: toggle play/pause; Long-press: wake HUD chrome.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReaderTtsMiniFloatingCapsule(
    ttsState: TtsPlaybackState,
    palette: AppPalette,
    style: ReadingStyle,
    isPaperDark: Boolean,
    backdrop: GlassBackdrop?,
    onTogglePlayPause: () -> Unit,
    onStopTts: () -> Unit,
    onRestoreHud: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val accent = remember(isPaperDark, palette.primarySoft, palette.accentText) {
        if (isPaperDark) lerpColor(palette.primarySoft, Color.White, 0.24f) else palette.accentText
    }
    val wavePhase = if (ttsState.isPlaying) {
        val t = rememberInfiniteTransition(label = "ttsMiniWave")
        val p by t.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(durationMillis = 1200, easing = LinearEasing), RepeatMode.Restart),
            label = "ttsWavePhase",
        )
        p
    } else {
        0f
    }
    val capsuleWidth by animateDpAsState(
        targetValue = if (ttsState.isPlaying) 88.dp else 112.dp,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "ttsMiniCapsuleWidth",
    )
    val inkColor = if (isPaperDark) Color.White.copy(alpha = 0.88f) else Color(0xFF1F1E24)
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val powerSave = LocalPowerSaveMode.current
    val miniGlassTint = rememberReaderDockGlassTint(isLight = !isPaperDark, blurLevel = style.glassBlurLevel)
    val useLiveVitroMini = backdrop != null && surfaceMaterial.usesOpticalRefraction && !powerSave

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = capsuleWidth, height = 28.dp)
            .ios27GlassSurface(
                shape = CircleShape,
                palette = palette,
                style = style,
                variant = READER_HUD_GLASS_VARIANT,
                backdrop = backdrop,
                tintOverride = miniGlassTint,
                isInteractive = useLiveVitroMini,
                showContrastBorder = false,
                darkPaperOverride = isPaperDark,
                shadowScale = if (useLiveVitroMini) 1f else 0f,
                showFingerHighlight = false,
            )
            .readerDockOpticalSpecularRim(
                isLight = !isPaperDark,
                enabled = !useLiveVitroMini && surfaceMaterial.usesRealtimeBackdrop && !powerSave,
            )
            .clip(CircleShape)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onTogglePlayPause()
                },
                onLongClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onRestoreHud()
                },
            )
            .padding(horizontal = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(modifier = Modifier.size(width = 24.dp, height = 13.dp)) {
                val barCount = 5
                val barW = 2.1.dp.toPx()
                val gap = (size.width - barCount * barW) / (barCount - 1).coerceAtLeast(1)
                for (i in 0 until barCount) {
                    val frac = if (ttsState.isPlaying) {
                        val s = sin(wavePhase + i * 0.95f) * 0.5f + 0.5f
                        (0.28f + 0.72f * s).coerceIn(0.24f, 1f)
                    } else {
                        0.32f
                    }
                    val bh = size.height * frac
                    val x = i * (barW + gap)
                    val top = (size.height - bh) * 0.5f
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(x, top),
                        size = androidx.compose.ui.geometry.Size(barW, bh),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW * 0.5f, barW * 0.5f),
                    )
                }
            }
            Text(
                text = if (ttsState.isPlaying) String.format(Locale.US, "%.1f×", ttsState.speechRate) else "已停",
                color = inkColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(
                    fontFeatureSettings = "tnum",
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
            )
            if (!ttsState.isPlaying) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPaperDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
                        )
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onStopTts()
                        },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "停止听书",
                        tint = inkColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}

/**
 * Legacy-compatible press feedback aligned with [com.squartor.reader.ui.glass.glassPressable]:
 * - Always uses inward compression (never scales > 1f so parent `.clip(rowShape)` never clips it);
 * - Enforces a ~90ms minimum visual hold for crisp quick taps;
 * - Reads animation state strictly inside `graphicsLayer` / `drawWithCache` with zero per-frame
 *   recomposition and zero per-frame `Path` allocations.
 */
@Composable
internal fun Modifier.readerSpringPress(
    interactionSource: MutableInteractionSource,
    shape: Shape,
    haloColor: Color,
    targetScale: Float = 0.94f,
): Modifier {
    val pressedScale = if (targetScale > 1f) 0.94f else targetScale.coerceIn(0.85f, 0.99f)
    val latestHaloColor by rememberUpdatedState(haloColor)
    val scaleAnim = remember { Animatable(1f) }
    val haloAnim = remember { Animatable(0f) }

    LaunchedEffect(interactionSource, pressedScale) {
        var pressStartMs = 0L
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    pressStartMs = SystemClock.uptimeMillis()
                    launch {
                        scaleAnim.animateTo(pressedScale, animationSpec = tween(durationMillis = 60))
                    }
                    launch {
                        haloAnim.animateTo(1f, animationSpec = tween(durationMillis = 40))
                    }
                }
                is PressInteraction.Release -> {
                    val remain = (90L - (SystemClock.uptimeMillis() - pressStartMs)).coerceAtLeast(0L)
                    launch {
                        if (remain > 0L) delay(remain)
                        launch {
                            scaleAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(dampingRatio = 0.56f, stiffness = 500f),
                            )
                        }
                        launch {
                            haloAnim.animateTo(0f, animationSpec = tween(durationMillis = 180))
                        }
                    }
                }
                is PressInteraction.Cancel -> {
                    launch {
                        scaleAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.76f, stiffness = 520f),
                        )
                    }
                    launch {
                        haloAnim.animateTo(0f, animationSpec = tween(durationMillis = 140))
                    }
                }
            }
        }
    }

    return this
        .graphicsLayer {
            val s = scaleAnim.value
            scaleX = s
            scaleY = s
        }
        .drawWithCache {
            val cachedOutline = shape.createOutline(size, layoutDirection, this)
            onDrawWithContent {
                drawContent()
                val h = haloAnim.value.coerceIn(0f, 1f)
                if (h > 0.004f) {
                    val c = latestHaloColor
                    drawOutline(outline = cachedOutline, color = c.copy(alpha = c.alpha * h))
                }
            }
        }
}
