package com.squartor.reader.ui.reader

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27FeatheredCenterVeil
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberSafeGlassEffectState
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.hypot
import kotlin.math.roundToInt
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
internal fun rememberReaderDockGlassTint(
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
internal val DefaultDockZeroProvider: () -> Float = { 0f }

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
internal fun ReaderDockActionOrb(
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
internal fun ReaderAppleMusicBookCapsule(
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
