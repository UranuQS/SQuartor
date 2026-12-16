package com.squartor.reader.ui.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.Build
import android.view.HapticFeedbackConstants
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.RenderPerfLabState
import com.squartor.reader.ui.glass.findPreBlurredBackdrop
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
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
internal fun ReaderDockAutoMarqueeTitle(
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
internal fun ReaderDockMiniCover(
    book: BookEntry,
    bookTitle: String,
    palette: AppPalette,
    @Suppress("UNUSED_PARAMETER") activeTint: Color,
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
            com.squartor.reader.ui.screens.UnifiedTypographicBookThumb(
                palette = palette,
                isDarkOverride = !isLight,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun ReaderChapterTitleStrip(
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
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val useAgslLiquid = surfaceMaterial == SurfaceMaterialMode.liquidGlass &&
        RenderPerfLabState.singlePassAgslGlass &&
        !dockPowerSave &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        findPreBlurredBackdrop(backdrop, preBlurredBackdrops) != null
    val useLiveVitro = surfaceMaterial.usesOpticalRefraction && !dockPowerSave && !useAgslLiquid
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
                    if (!useAgslLiquid) {
                        syncVitroBackdropCoordinates(
                            from = backdrop,
                            to = isolatedStripBackdrop,
                        )
                    }
                    val siblingClamped = siblingAlphaProvider().coerceIn(0f, 1f)
                    val handoffAlpha = audiobookSourceCapsuleAlphaProvider().coerceIn(0f, 1f)
                    val alphaClamped = siblingClamped * handoffAlpha
                    val landS = landScaleProvider()
                    if (!useLiveVitro && !useAgslLiquid && alphaClamped > 0.004f && isLight && !dockPowerSave) {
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
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .ios27GlassSurface(
                    shape = stripShape,
                    palette = effectiveGlassPalette,
                    style = style,
                    variant = READER_HUD_GLASS_VARIANT,
                    backdrop = if (useAgslLiquid) backdrop else isolatedStripBackdrop,
                    tintOverride = lightDockTintOverride,
                    // Unified with SinglePassAgslLiquidGlass on API 33+ for 1:1 parity across both Dock rows.
                    isInteractive = useLiveVitro && stripInteractiveNow && !stripHiddenNow,
                    state = if (useLiveVitro) stripGlassState else null,
                    interactionSource = if (useLiveVitro) stripInteraction else null,
                    showContrastBorder = false,
                    darkPaperOverride = isPaperDark,
                    shadowScale = if ((useLiveVitro || useAgslLiquid) && !stripHiddenNow) 1f else 0f,
                    isHidden = stripHiddenNow,
                    showFingerHighlight = false,
                )
                .ios27FeatheredCenterVeil(
                    isLight = isLight,
                    peakAlpha = 0.24f,
                    enabled = !useLiveVitro && !useAgslLiquid && isLight && surfaceMaterial.usesRealtimeBackdrop,
                )
                .readerDockOpticalSpecularRim(
                    isLight = isLight,
                    enabled = !useLiveVitro && !useAgslLiquid && surfaceMaterial.usesRealtimeBackdrop && !dockPowerSave,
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

