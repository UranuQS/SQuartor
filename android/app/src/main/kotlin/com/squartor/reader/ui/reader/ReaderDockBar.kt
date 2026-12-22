package com.squartor.reader.ui.reader

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassCapsule
import com.squartor.reader.ui.glass.LiquidGlassContactGroup
import com.squartor.reader.ui.glass.LiquidGlassOrb
import com.squartor.reader.ui.glass.GlassSceneBackdrop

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
        if (!isLight) {
            // Fall through to canonical ios27ChromeTint (smoked charcoal #1E1E28) for 1:1 optical
            // parity with Reader TopBar, Main App TopBar, and SinglePassAgslPopoverGlassLayer.
            Color.Unspecified
        } else {
            val ease = 0.25f * clampedBlur + 0.75f * clampedBlur * clampedBlur
            Color(0xFFFAFAFC).copy(alpha = (ease * 0.24f).coerceIn(0f, 0.26f))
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
    backdrop: GlassSceneBackdrop,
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
    tocSiblingAlphaProvider: () -> Float = DefaultDockOneProvider,
    aaDockRevealProvider: () -> Float = DefaultDockOneProvider,
    aaOrbIconRevealProvider: () -> Float = DefaultDockOneProvider,
    aaCollapseMetricProvider: () -> Float = DefaultDockZeroProvider,
    settingsSiblingAlphaProvider: () -> Float = DefaultDockOneProvider,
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
    audiobookEnabled: Boolean = com.squartor.reader.data.SQUARTOR_AUDIOBOOK_FEATURE_ENABLED,
) {
    val orbSize = 54.dp
    val barHeight = 54.dp
    val actionGap = 8.dp
    val overflowPad = 14.dp
    val bottomShadowSlack = 12.dp
    val row1OuterHeight = barHeight + overflowPad * 2
    val row2Height = 54.dp
    val rowGap = 9.dp
    val totalHeight = row2Height + rowGap + barHeight + overflowPad + bottomShadowSlack

    val isLight = !isPaperDark
    val activeTint = resolveReaderCrispAccent(effectiveGlassPalette, isPaperDark)
    val chapterTitleInk = if (isLight) Color(0xFF1E1D23) else Color(0xFFF2F4FA)
    val bookTitleText = remember(book.id, book.title, style.convertAppTraditionalToSimplified) {
        com.squartor.reader.ui.glass.displayAppZh(
            cleanBookTitle(book.title),
            style.convertAppTraditionalToSimplified,
        )
    }
    val percent = com.squartor.reader.model.formatReadingProgressPercent(progress.coerceIn(0f, 1f), book.isFinished && progress >= 0.9999f)

    val lightDockTintOverride = rememberReaderDockGlassTint(isLight = isLight, blurLevel = style.glassBlurLevel)

    val combinedTocRevealProvider = remember(
        tocDockRevealProvider,
        settingsSiblingAlphaProvider,
        bookInfoSiblingAlphaProvider,
        ttsSiblingAlphaProvider,
    ) {
        {
            (tocDockRevealProvider() *
                settingsSiblingAlphaProvider() *
                bookInfoSiblingAlphaProvider() *
                ttsSiblingAlphaProvider()).coerceIn(0f, 1f)
        }
    }
    val combinedCenterRevealProvider = remember(
        pageWheelDockRevealProvider,
        tocSiblingAlphaProvider,
        settingsSiblingAlphaProvider,
        ttsSiblingAlphaProvider,
    ) {
        {
            (pageWheelDockRevealProvider() *
                tocSiblingAlphaProvider() *
                settingsSiblingAlphaProvider() *
                ttsSiblingAlphaProvider()).coerceIn(0f, 1f)
        }
    }
    val combinedAaRevealProvider = remember(
        aaDockRevealProvider,
        tocSiblingAlphaProvider,
        bookInfoSiblingAlphaProvider,
        ttsSiblingAlphaProvider,
    ) {
        {
            (aaDockRevealProvider() *
                tocSiblingAlphaProvider() *
                bookInfoSiblingAlphaProvider() *
                ttsSiblingAlphaProvider()).coerceIn(0f, 1f)
        }
    }
    val combinedStripSiblingAlphaProvider = remember(
        tocSiblingAlphaProvider,
        settingsSiblingAlphaProvider,
        bookInfoSiblingAlphaProvider,
    ) {
        {
            (tocSiblingAlphaProvider() *
                settingsSiblingAlphaProvider() *
                bookInfoSiblingAlphaProvider()).coerceIn(0f, 1f)
        }
    }
    val combinedStripSourceAlphaProvider = remember(ttsDockRevealProvider, audiobookSourceCapsuleAlphaProvider) {
        { (ttsDockRevealProvider() * audiobookSourceCapsuleAlphaProvider()).coerceIn(0f, 1f) }
    }
    // Glasmio dual-lobe morph settles cleanly onto exact resting capsules without post-stop recoil twitch.
    val tocLandScaleProvider = DefaultDockOneProvider
    val aaLandScaleProvider = DefaultDockOneProvider
    val centerLandScaleProvider = DefaultDockOneProvider
    val stripLandScaleProvider = DefaultDockOneProvider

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
                dockInteractive = dockInteractive,
                siblingAlphaProvider = combinedStripSiblingAlphaProvider,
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
                audiobookEnabled = audiobookEnabled,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomShadowSlack)
                    .fillMaxWidth()
                    .height(row2Height),
            )

            // Row 1: shifted upward — [TOC Orb] + 8dp + [Apple-Music Book + Progress Capsule] + 8dp + [Aa Orb]
            // Unified single-pass AGSL contact-fusion host so adjacent orbs & capsule form glistening smin bridges on press/drag.
            LiquidGlassContactGroup(
                palette = effectiveGlassPalette,
                style = style,
                variant = READER_HUD_GLASS_VARIANT,
                backdrop = backdrop,
                darkPaperOverride = isPaperDark,
                tintOverride = lightDockTintOverride,
                fusionSpacing = 10.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = row2Height + rowGap - overflowPad + bottomShadowSlack)
                    .fillMaxWidth()
                    .height(row1OuterHeight),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(actionGap),
                    modifier = Modifier.fillMaxSize(),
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
                    ) { glyphScaleProvider ->
                        Icon(
                            imageVector = SquartorIcons.FormatListBulleted,
                            contentDescription = "目录与书签",
                            tint = tocIconColor,
                            modifier = Modifier
                                .size(21.dp)
                                .graphicsLayer {
                                    alpha = tocOrbIconRevealProvider().coerceIn(0f, 1f)
                                    val gs = glyphScaleProvider()
                                    scaleX = gs
                                    scaleY = gs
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
                    ) { glyphScaleProvider ->
                        Text(
                            text = "Aa",
                            color = aaLabelColor,
                            fontSize = 17.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.5).sp,
                            maxLines = 1,
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            modifier = Modifier.graphicsLayer {
                                alpha = aaOrbIconRevealProvider().coerceIn(0f, 1f)
                                val gs = glyphScaleProvider()
                                scaleX = gs
                                scaleY = gs
                            },
                        )
                    }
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
    @Suppress("UNUSED_PARAMETER") isLight: Boolean,
    backdrop: GlassSceneBackdrop,
    effectiveGlassPalette: AppPalette,
    lightDockTintOverride: Color,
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
    iconContent: @Composable BoxScope.(glyphScaleProvider: () -> Float) -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(orbSize)
            .height(outerHeight),
    ) {
        LiquidGlassOrb(
            onTap = onTap,
            palette = effectiveGlassPalette,
            size = orbSize,
            style = style,
            variant = READER_HUD_GLASS_VARIANT,
            backdrop = backdrop,
            darkPaperOverride = isPaperDark,
            tintOverride = lightDockTintOverride,
            enabled = dockInteractive,
            hidden = hideOrbGlass,
            allowDragProvider = { !sheetTargetOpen && dockRevealProvider() > 0.5f },
            allowPressLift = !sheetTargetOpen,
            visibilityProvider = dockRevealProvider,
            scaleProvider = landScaleProvider,
            maxPullX = 14.dp,
            maxPullY = 14.dp,
            commitRadius = 44.dp,
            spotlightAccentColor = effectiveGlassPalette.primarySoft,
            spotlightMaxRadiusDp = 52.dp,
            spotlightIntensity = 0.72f,
            interactionSource = interactionSource,
            externalPressed = isPressed,
            externalDragging = isDragging,
            onDraggingChanged = onDraggingChanged,
            onBoundsChanged = onBoundsChanged,
            contentDescription = semanticLabel,
            onClickActionLabel = actionLabel,
        ) {
            iconContent { glyphScale }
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
    backdrop: GlassSceneBackdrop,
    effectiveGlassPalette: AppPalette,
    activeTint: Color,
    chapterTitleInk: Color,
    lightDockTintOverride: Color,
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
    val pillShape = remember(barHeight) { RoundedCornerShape(barHeight * 0.5f) }
    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
        label = "readerBookCapsuleProgress",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.height(outerHeight),
    ) {
        LiquidGlassCapsule(
            palette = effectiveGlassPalette,
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight),
            shape = pillShape,
            style = style,
            variant = READER_HUD_GLASS_VARIANT,
            backdrop = backdrop,
            darkPaperOverride = isPaperDark,
            tintOverride = lightDockTintOverride,
            enabled = dockInteractive,
            hidden = hideCapsuleGlass,
            allowDragProvider = { !wheelTargetOpen && dockRevealProvider() > 0.5f },
            allowPressLift = !wheelTargetOpen,
            visibilityProvider = dockRevealProvider,
            scaleProvider = landScaleProvider,
            maxPullX = 10.dp,
            maxPullY = 12.dp,
            commitRadius = 46.dp,
            spotlightAccentColor = activeTint,
            spotlightMaxRadiusDp = 64.dp,
            spotlightIntensity = 0.80f,
            interactionSource = interactionSource,
            externalPressed = isPressed,
            externalDragging = isDragging,
            onDraggingChanged = onDraggingChanged,
            onBoundsChanged = onBoundsChanged,
            contentDescription = "$bookTitle，阅读进度 $percent%，点击打开书籍信息",
            onClickActionLabel = "打开书籍信息",
            onTap = onTap,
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
