package com.squartor.reader.ui.screens

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.Ios27EmbeddedIconButton
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import org.intellij.lang.annotations.Language

@Language("AGSL")
private const val AGSL_SERIES_TOP_PROGRESSIVE_BLUR = """
uniform shader uContent;
uniform float uFadeStart;
uniform float uFadeEnd;
uniform float uMaxBlurPx;

half4 sampleClamped(float2 pt) {
    return uContent.eval(float2(pt.x, max(pt.y, 0.0)));
}

half4 main(float2 fragCoord) {
    if (fragCoord.y >= uFadeEnd) {
        return uContent.eval(fragCoord);
    }
    if (fragCoord.y <= uFadeStart) {
        return half4(0.0);
    }
    float t = clamp((fragCoord.y - uFadeStart) / max(uFadeEnd - uFadeStart, 1.0), 0.0, 1.0);
    float blurFactor = (1.0 - t) * (1.0 - t);
    float r = blurFactor * uMaxBlurPx;

    half4 acc = sampleClamped(fragCoord) * half(0.20);
    float r1 = 0.5 * r;
    acc += (
        sampleClamped(fragCoord + float2(1.0, 0.0) * r1) +
        sampleClamped(fragCoord + float2(0.5, 0.8660254) * r1) +
        sampleClamped(fragCoord + float2(-0.5, 0.8660254) * r1) +
        sampleClamped(fragCoord + float2(-1.0, 0.0) * r1) +
        sampleClamped(fragCoord + float2(-0.5, -0.8660254) * r1) +
        sampleClamped(fragCoord + float2(0.5, -0.8660254) * r1)
    ) * half(0.08);
    acc += (
        sampleClamped(fragCoord + float2(0.8660254, 0.5) * r) +
        sampleClamped(fragCoord + float2(0.0, 1.0) * r) +
        sampleClamped(fragCoord + float2(-0.8660254, 0.5) * r) +
        sampleClamped(fragCoord + float2(-0.8660254, -0.5) * r) +
        sampleClamped(fragCoord + float2(0.0, -1.0) * r) +
        sampleClamped(fragCoord + float2(0.8660254, -0.5) * r)
    ) * half(0.053333);

    float s = t * t * (3.0 - 2.0 * t);
    float fadeAlpha = s * mix(0.65, 1.0, s);
    return acc * half(fadeAlpha);
}
"""

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfSeriesModalOverlay(
    activeSeriesBlockState: State<ShelfBookBlock?>,
    retainedSeriesBlockState: MutableState<ShelfBookBlock?>,
    activeSeriesBlockKeyState: MutableState<String?>,
    seriesOriginRect: Rect?,
    onClearSeriesOriginRect: () -> Unit,
    activeSeriesBoundsT: MutableFloatState,
    activeSeriesSlotAlpha: MutableFloatState,
    seriesLiveState: SeriesModalLiveHolder,
    seriesActionTargetBookState: MutableState<BookEntry?>,
    shelfBlockOriginCoords: Map<String, LayoutCoordinates>,
    seriesTileCoverCoords: MutableMap<String, LayoutCoordinates>,
    seriesModalViewportCoords: Array<LayoutCoordinates?>,
    preparedThumbCache: LruCache<String, ImageBitmap>,
    sortedBlocks: List<ShelfBookBlock>,
    resolvedAccelerateSeriesCloseState: State<Boolean>,
    resolvedIsReaderOverlayActiveState: State<Boolean>,
    activeScreenBackdrop: GlassBackdrop?,
    palette: AppPalette,
    accentOnGlass: Color,
    topInset: Dp,
    bottomInset: Dp,
    powerSave: Boolean,
    onReorderSeriesBooks: (List<String>) -> Unit,
    onRemoveFromSeries: (String) -> Unit,
    onGroupSeries: (Set<String>, String) -> Unit,
    onLaunchBook: (BookEntry, Rect?) -> Unit,
    onEditBook: (BookEntry) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
        val seriesReorderModeState = remember { mutableStateOf(false) }
        IsolatedRecomposeScope {
            val activeSeriesBlock = activeSeriesBlockState.value
            val retainedSeriesBlock = retainedSeriesBlockState.value
            var renamingSeriesBlock by remember { mutableStateOf<ShelfBookBlock?>(null) }
            var seriesDrawerGridMode by rememberSaveable { mutableStateOf(true) }
            val isSeriesOpen = activeSeriesBlock != null
            LaunchedEffect(isSeriesOpen, activeSeriesBlockKeyState.value) {
                if (!isSeriesOpen) {
                    seriesReorderModeState.value = false
                    if (retainedSeriesBlockState.value == null) {
                        seriesTileCoverCoords.clear()
                    }
                }
            }
            BackHandler(enabled = isSeriesOpen) {
                activeSeriesBlockKeyState.value = null
            }
            BackHandler(enabled = !isSeriesOpen && retainedSeriesBlock != null) {
                // Absorb extra rapid back presses while SeriesModal collapse animation completes.
            }

            // Clean untinted Liquid Glass Series modal with GPU-only spring pop-out morph from tapped stack card
            if (retainedSeriesBlock != null) {
                val drawerBlock = retainedSeriesBlock
            val configuration = LocalConfiguration.current
            val density = LocalDensity.current
            val readingStyle = LocalReadingStyle.current
            val maxCardHeight = (configuration.screenHeightDp * 0.62f).coerceIn(260f, 520f).dp
            var overlayOriginInRoot by remember(drawerBlock.key) { mutableStateOf(Offset.Zero) }
            var capturedOriginRect by remember(drawerBlock.key) { mutableStateOf(seriesOriginRect) }
            val scrimInteraction = remember { MutableInteractionSource() }
            val sheetInteraction = remember { MutableInteractionSource() }
            val panelGeometry = remember(drawerBlock.key) { SeriesModalPanelGeometry() }
            val stableGlassShape = remember { RoundedCornerShape(28.dp) }

            LaunchedEffect(drawerBlock.key) {
                val missingThumbs = drawerBlock.books.filter { CoverAssetCache.getThumb(it.id) == null }
                if (missingThumbs.isNotEmpty()) {
                    CoverAssetCache.preloadBooks(
                        books = missingThumbs,
                        includeExtendedAssets = false,
                        coalesceBatchUpdates = true,
                        isHomeRelevant = false,
                    )
                }
                val thumbsToWarm = drawerBlock.books.take(15)
                var preparedInBatch = 0
                for (book in thumbsToWarm) {
                    val thumb = CoverAssetCache.getThumb(book.id) ?: continue
                    if (preparedThumbCache.get(book.id) === thumb) continue
                    runCatching { thumb.prepareToDraw() }
                    preparedThumbCache.put(book.id, thumb)
                    preparedInBatch++
                    if (preparedInBatch >= 2) {
                        preparedInBatch = 0
                        withFrameNanos { }
                    }
                }
            }

            LaunchedEffect(isSeriesOpen, drawerBlock.key, seriesOriginRect, sortedBlocks) {
                val liveOrigin = shelfBlockOriginCoords[drawerBlock.key]
                    ?.takeIf { it.isAttached }
                    ?.unclippedBoundsInRoot()
                    ?: seriesOriginRect
                if (liveOrigin != null && liveOrigin.width >= 8f && liveOrigin.height >= 8f) {
                    capturedOriginRect = liveOrigin
                    seriesLiveState.lastStackRect = liveOrigin
                }
            }

            val accelerateClose = resolvedAccelerateSeriesCloseState.value
            val transitionState = remember(drawerBlock.key) { MutableTransitionState(initialState = false) }
            transitionState.targetState = isSeriesOpen
            val transition = rememberTransition(transitionState, label = "seriesModalPopTransition")

            val centerTState = transition.animateFloat(
                transitionSpec = {
                    if (targetState) {
                        spring(
                            dampingRatio = 0.80f,
                            stiffness = 680f,
                            visibilityThreshold = 0.004f,
                        )
                    } else {
                        spring(
                            dampingRatio = 0.88f,
                            stiffness = if (accelerateClose) 580f else 620f,
                            visibilityThreshold = 0.002f,
                        )
                    }
                },
                label = "seriesModalCenterT",
            ) { target -> if (target) 1f else 0f }

            val rawWidthTState = transition.animateFloat(
                transitionSpec = {
                    if (targetState) {
                        spring(
                            dampingRatio = 0.78f,
                            stiffness = 460f,
                            visibilityThreshold = 0.004f,
                        )
                    } else {
                        spring(
                            dampingRatio = 0.88f,
                            stiffness = if (accelerateClose) 450f else 480f,
                            visibilityThreshold = 0.002f,
                        )
                    }
                },
                label = "seriesModalWidthT",
            ) { target -> if (target) 1f else 0f }

            val rawHeightTState = transition.animateFloat(
                transitionSpec = {
                    if (targetState) {
                        spring(
                            dampingRatio = 0.80f,
                            stiffness = 400f,
                            visibilityThreshold = 0.004f,
                        )
                    } else {
                        spring(
                            dampingRatio = 0.88f,
                            stiffness = if (accelerateClose) 400f else 430f,
                            visibilityThreshold = 0.002f,
                        )
                    }
                },
                label = "seriesModalHeightT",
            ) { target -> if (target) 1f else 0f }

            LaunchedEffect(drawerBlock.key, transition, isSeriesOpen) {
                snapshotFlow {
                    maxOf(
                        rawWidthTState.value.coerceIn(0f, 1f),
                        rawHeightTState.value.coerceIn(0f, 1f),
                    )
                }.collect { boundsT ->
                    val slotAlpha = if (isSeriesOpen) {
                        if (boundsT > 0.001f || drawerBlock.books.isNotEmpty()) 0f else 1f
                    } else {
                        if (boundsT <= 0.04f) 1f else 0f
                    }
                    activeSeriesBoundsT.floatValue = boundsT
                    activeSeriesSlotAlpha.floatValue = slotAlpha
                }
            }

            DisposableEffect(drawerBlock.key) {
                onDispose {
                    activeSeriesBoundsT.floatValue = 0f
                    activeSeriesSlotAlpha.floatValue = 1f
                    seriesLiveState.boundsT = 0f
                    seriesLiveState.contentAlpha = 0f
                }
            }

            LaunchedEffect(isSeriesOpen, drawerBlock.key, transition) {
                if (isSeriesOpen) return@LaunchedEffect
                snapshotFlow {
                    val activeMag = maxOf(
                        abs(rawWidthTState.value),
                        abs(rawHeightTState.value),
                        abs(centerTState.value),
                    )
                    activeMag <= 0.003f || (
                        !transition.targetState &&
                            !transition.currentState &&
                            transitionState.isIdle &&
                            !transition.isRunning
                        )
                }.collectLatest { done ->
                    if (done) {
                        activeSeriesBoundsT.floatValue = 0f
                        activeSeriesSlotAlpha.floatValue = 1f
                        seriesLiveState.collapsedToGrid = true
                        seriesTileCoverCoords.clear()
                        onClearSeriesOriginRect()
                        retainedSeriesBlockState.value = null
                    }
                }
            }

            val scrimBaseAlpha = if (palette.isLight) 0.18f else 0.48f
            val originCornerDp = if ((capturedOriginRect?.width ?: 100f) < with(density) { 72.dp.toPx() }) 8f else 12f
            val originCornerPx = with(density) { originCornerDp.dp.toPx() }
            val targetCornerPx = with(density) { 28.dp.toPx() }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onPlaced { coords ->
                        val pos = coords.positionInRoot()
                        if (pos != overlayOriginInRoot) {
                            overlayOriginInRoot = pos
                        }
                    },
            ) {
                // Scrim behind Liquid Glass card (draw-phase alpha read: zero recomposition per frame)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val widthProgress = rawWidthTState.value.coerceIn(0f, 1f)
                            val heightProgress = rawHeightTState.value.coerceIn(0f, 1f)
                            val boundsT = maxOf(widthProgress, heightProgress)
                            val scrimProgress = if (isSeriesOpen) {
                                (boundsT * 1.15f).coerceIn(0f, 1f)
                            } else {
                                ((boundsT - 0.58f) / 0.42f).coerceIn(0f, 1f)
                            }
                            val alpha = scrimBaseAlpha * scrimProgress
                            if (alpha > 0.001f) {
                                drawRect(Color.Black.copy(alpha = alpha))
                            }
                        }
                        .clickable(
                            interactionSource = scrimInteraction,
                            indication = null,
                            onClick = { activeSeriesBlockKeyState.value = null },
                        ),
                )

                val hMarginPx = with(density) { 16.dp.toPx() }
                val safeTopPx = with(density) { (topInset + 14.dp).toPx() }
                val safeBottomInsetPx = with(density) { (bottomInset + 22.dp).toPx() }
                val maxWidthPx = with(density) { 412.dp.roundToPx() }
                val maxHeightPx = with(density) { maxCardHeight.roundToPx() }
                val minHeightPx = with(density) { 200.dp.roundToPx() }
                val fallbackCoverWPx = with(density) { 104.dp.toPx() }

                Layout(
                    modifier = Modifier.fillMaxSize(),
                    content = {
                        // Single fixed-size panel container measured ONCE at target (endW, endH);
                        // GPU graphicsLayer handles all spring morphing without relayout or GlassNode shader rebuilds.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp)
                                .graphicsLayer {
                                    val c = centerTState.value
                                    val rawW = rawWidthTState.value
                                    val rawH = rawHeightTState.value
                                    val widthMorphT = rawW
                                    val heightMorphT = rawH
                                    val boundsT = maxOf(rawW.coerceIn(0f, 1f), rawH.coerceIn(0f, 1f))
                                    seriesLiveState.boundsT = boundsT

                                    val endW = panelGeometry.endW.coerceAtLeast(1f)
                                    val endH = panelGeometry.endH.coerceAtLeast(1f)
                                    val overlayW = panelGeometry.overlayW.coerceAtLeast(1f)
                                    val overlayH = panelGeometry.overlayH.coerceAtLeast(1f)

                                    val curW = lerpSeriesFloat(panelGeometry.startW, endW, widthMorphT)
                                        .coerceIn(16f, (overlayW - 8f).coerceAtLeast(16f))
                                    val curH = lerpSeriesFloat(panelGeometry.startH, endH, heightMorphT)
                                        .coerceIn(16f, (overlayH - 8f).coerceAtLeast(16f))
                                    val sx = (curW / endW).coerceAtLeast(0.01f)
                                    val sy = (curH / endH).coerceAtLeast(0.01f)

                                    val rawCurCx = lerpSeriesFloat(panelGeometry.startCx, panelGeometry.endCx, c)
                                    val rawCurCy = lerpSeriesFloat(panelGeometry.startCy, panelGeometry.endCy, c)
                                    val curCx = rawCurCx.coerceIn(
                                        4f + curW * 0.5f,
                                        (overlayW - 4f - curW * 0.5f).coerceAtLeast(4f + curW * 0.5f),
                                    )
                                    val curCy = rawCurCy.coerceIn(
                                        4f + curH * 0.5f,
                                        (overlayH - 4f - curH * 0.5f).coerceAtLeast(4f + curH * 0.5f),
                                    )

                                    transformOrigin = TransformOrigin.Center
                                    scaleX = sx
                                    scaleY = sy
                                    translationX = curCx - panelGeometry.endCx
                                    translationY = curCy - panelGeometry.endCy

                                    val isMorphing = abs(rawW - 1f) > 0.002f ||
                                        abs(rawH - 1f) > 0.002f ||
                                        abs(c - 1f) > 0.002f
                                    if (isMorphing) {
                                        val desiredCornerPx = lerpSeriesFloat(
                                            originCornerPx,
                                            targetCornerPx,
                                            boundsT,
                                        ).coerceAtLeast(1f)
                                        // Equal rx == ry lets HWUI use native Outline.setRoundRect instead of Outline.setPath offscreen masking.
                                        val safeMinScale = minOf(sx, sy).coerceAtLeast(0.08f)
                                        val uniformRadius = ((((desiredCornerPx / safeMinScale) * 0.5f).roundToInt()) * 2f).coerceAtLeast(1f)
                                        shape = SeriesModalMorphCornerShape(uniformRadius)
                                        clip = true
                                    } else {
                                        shape = stableGlassShape
                                        clip = false
                                    }
                                },
                        ) {
                            // [0] Clean untinted Liquid Glass surface at fixed target size & shape
                            val modalGridState = remember(drawerBlock.key) {
                                LazyGridState(
                                    prefetchStrategy = TransitionGatedGridPrefetchStrategy(
                                        isBusy = {
                                            !isSeriesOpen || resolvedIsReaderOverlayActiveState.value
                                        },
                                    ),
                                )
                            }
                            val modalListState = remember(drawerBlock.key) {
                                LazyListState(
                                    prefetchStrategy = TransitionGatedListPrefetchStrategy(
                                        isBusy = {
                                            !isSeriesOpen || resolvedIsReaderOverlayActiveState.value
                                        },
                                    ),
                                )
                            }
                            val isSeriesSettled by remember(drawerBlock.key, isSeriesOpen) {
                                derivedStateOf {
                                    isSeriesOpen &&
                                        rawWidthTState.value >= 0.96f &&
                                        rawHeightTState.value >= 0.96f &&
                                        centerTState.value >= 0.96f
                                }
                            }
                            val modalGlassBackdrop: GlassBackdrop? = activeScreenBackdrop
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .drawWithContent {
                                        val boundsT = maxOf(
                                            rawWidthTState.value.coerceIn(0f, 1f),
                                            rawHeightTState.value.coerceIn(0f, 1f),
                                        )
                                        if (boundsT > 0.002f) {
                                            drawContent()
                                        }
                                    }
                                .graphicsLayer {
                                        val rawW = rawWidthTState.value
                                        val rawH = rawHeightTState.value
                                        val boundsT = maxOf(rawW.coerceIn(0f, 1f), rawH.coerceIn(0f, 1f))
                                        val cardAlpha = if (isSeriesOpen) {
                                            (boundsT / 0.14f).coerceIn(0f, 1f)
                                        } else {
                                            ((boundsT - 0.14f) / 0.18f).coerceIn(0f, 1f)
                                        }
                                        compositingStrategy = if (cardAlpha < 0.999f && cardAlpha > 0.001f) {
                                            CompositingStrategy.ModulateAlpha
                                        } else {
                                            CompositingStrategy.Auto
                                        }
                                        alpha = cardAlpha
                                    }
                                    .ios27GlassSurface(
                                        shape = stableGlassShape,
                                        palette = palette,
                                        style = readingStyle,
                                        variant = Ios27GlassVariant.ReaderSheet,
                                        backdrop = modalGlassBackdrop,
                                        isInteractive = false,
                                        state = null,
                                        showContrastBorder = true,
                                        shadowScale = 0f,
                                    )
                                    .clickable(
                                        interactionSource = sheetInteraction,
                                        indication = null,
                                        onClick = {},
                                    ),
                            )

                            // [1] Series header + volume grid/list clipped cleanly inside stableGlassShape
                            CompositionLocalProvider(
                                LocalVitroBackdrop provides null,
                                LocalGlassDarkTheme provides !palette.isLight,
                            ) {
                                val modalDensity = LocalDensity.current
                                val headerRowHeightPxState = remember(modalDensity) {
                                    mutableFloatStateOf(with(modalDensity) { 44.dp.toPx() })
                                }
                                val floatingTopClearanceDp = with(modalDensity) {
                                    // Top padding (14dp) + header Row + 18dp clears progressive blur + S-curve fade end cleanly below subtitle.
                                    (14.dp + headerRowHeightPxState.floatValue.toDp() + 18.dp).coerceAtLeast(74.dp)
                                }
                                val seriesTopBlurShader = remember(powerSave) {
                                    if (!powerSave && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        RuntimeShader(AGSL_SERIES_TOP_PROGRESSIVE_BLUR)
                                    } else {
                                        null
                                    }
                                }
                                val fadeCacheBounds = remember { floatArrayOf(-1f, -1f) }
                                val cachedDstInBrush = remember { arrayOfNulls<Brush>(1) }
                                    val isReorderMode = seriesReorderModeState.value
                                    var workingBooks by remember(drawerBlock.key) { mutableStateOf(drawerBlock.books) }
                                    var draggedBookId by remember(drawerBlock.key) { mutableStateOf<String?>(null) }
                                    var dragDelta by remember(drawerBlock.key) { mutableStateOf(Offset.Zero) }
                                    var dragStartCenter by remember(drawerBlock.key) { mutableStateOf(Offset.Zero) }
                                    LaunchedEffect(drawerBlock.books, draggedBookId) {
                                        if (draggedBookId == null) {
                                            workingBooks = drawerBlock.books
                                        }
                                    }
                                    LaunchedEffect(isReorderMode) {
                                        if (!isReorderMode && draggedBookId != null) {
                                            draggedBookId = null
                                            dragDelta = Offset.Zero
                                        }
                                    }
                                    LaunchedEffect(draggedBookId, seriesDrawerGridMode) {
                                        val activeId = draggedBookId ?: return@LaunchedEffect
                                        while (draggedBookId == activeId) {
                                            val curCenter = dragStartCenter + dragDelta
                                            val scrollDelta = if (seriesDrawerGridMode) {
                                                val info = modalGridState.layoutInfo
                                                val topBound = info.viewportStartOffset + with(modalDensity) { 80.dp.toPx() }
                                                val bottomBound = info.viewportEndOffset - with(modalDensity) { 42.dp.toPx() }
                                                when {
                                                    curCenter.y < topBound -> -12f
                                                    curCenter.y > bottomBound -> 12f
                                                    else -> 0f
                                                }
                                            } else {
                                                val info = modalListState.layoutInfo
                                                val topBound = info.viewportStartOffset + with(modalDensity) { 80.dp.toPx() }
                                                val bottomBound = info.viewportEndOffset - with(modalDensity) { 42.dp.toPx() }
                                                when {
                                                    curCenter.y < topBound -> -12f
                                                    curCenter.y > bottomBound -> 12f
                                                    else -> 0f
                                                }
                                            }
                                            if (scrollDelta != 0f) {
                                                val scrolled = if (seriesDrawerGridMode) {
                                                    modalGridState.scrollBy(scrollDelta)
                                                } else {
                                                    modalListState.scrollBy(scrollDelta)
                                                }
                                                if (scrolled != 0f) {
                                                    dragStartCenter = Offset(dragStartCenter.x, dragStartCenter.y - scrolled)
                                                    dragDelta = Offset(dragDelta.x, dragDelta.y + scrolled)
                                                }
                                            }
                                            withFrameNanos { }
                                        }
                                    }
                                    Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 200.dp)
                                        .onPlaced { seriesModalViewportCoords[0] = it }
                                        .drawWithContent {
                                            val minMorphProgress = minOf(
                                                rawWidthTState.value.coerceIn(0f, 1f),
                                                rawHeightTState.value.coerceIn(0f, 1f),
                                            )
                                            val visAlpha = if (isSeriesOpen) {
                                                ((minMorphProgress - 0.46f) / 0.24f).coerceIn(0f, 1f)
                                            } else {
                                                ((minMorphProgress - 0.76f) / 0.22f).coerceIn(0f, 1f)
                                            }
                                            if (visAlpha > 0.004f) {
                                                drawContent()
                                            }
                                        }
                                        .graphicsLayer {
                                            val rawW = rawWidthTState.value
                                            val rawH = rawHeightTState.value
                                            val c = centerTState.value
                                            val isMorphing = abs(rawW - 1f) > 0.002f ||
                                                abs(rawH - 1f) > 0.002f ||
                                                abs(c - 1f) > 0.002f
                                            shape = stableGlassShape
                                            clip = !isMorphing
                                            val widthProgress = rawW.coerceIn(0f, 1f)
                                            val heightProgress = rawH.coerceIn(0f, 1f)
                                            val minMorphProgress = minOf(widthProgress, heightProgress)
                                            val computedAlpha = if (isSeriesOpen) {
                                                ((minMorphProgress - 0.46f) / 0.24f).coerceIn(0f, 1f)
                                            } else {
                                                ((minMorphProgress - 0.76f) / 0.22f).coerceIn(0f, 1f)
                                            }
                                            seriesLiveState.contentAlpha = computedAlpha
                                            compositingStrategy = if (computedAlpha < 0.999f && computedAlpha > 0.001f) {
                                                CompositingStrategy.ModulateAlpha
                                            } else {
                                                CompositingStrategy.Auto
                                            }
                                            alpha = computedAlpha
                                        },
                                ) {
                                    AnimatedContent(
                                        targetState = seriesDrawerGridMode,
                                        transitionSpec = {
                                            (fadeIn(tween(180)) + scaleIn(initialScale = 0.98f, animationSpec = tween(180))) togetherWith
                                                fadeOut(tween(120))
                                        },
                                        label = "seriesDrawerViewSwitch",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .graphicsLayer {
                                                val fadeStartPx = 12.dp.toPx()
                                                val fadeEndPx = (14.dp.toPx() + headerRowHeightPxState.floatValue + 18.dp.toPx())
                                                    .coerceAtLeast(74.dp.toPx())
                                                    .coerceAtMost(size.height * 0.45f)
                                                if (
                                                    isSeriesSettled &&
                                                    seriesTopBlurShader != null &&
                                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                    size.height > 1f
                                                ) {
                                                    seriesTopBlurShader.setFloatUniform("uFadeStart", fadeStartPx)
                                                    seriesTopBlurShader.setFloatUniform("uFadeEnd", fadeEndPx)
                                                    seriesTopBlurShader.setFloatUniform("uMaxBlurPx", 9.dp.toPx())
                                                    renderEffect = AndroidRenderEffect.createRuntimeShaderEffect(
                                                        seriesTopBlurShader,
                                                        "uContent",
                                                    ).asComposeRenderEffect()
                                                    compositingStrategy = CompositingStrategy.Auto
                                                } else if (isSeriesSettled) {
                                                    renderEffect = null
                                                    compositingStrategy = CompositingStrategy.Offscreen
                                                } else {
                                                    renderEffect = null
                                                    compositingStrategy = CompositingStrategy.Auto
                                                }
                                            }
                                            .drawWithContent {
                                                drawContent()
                                                if (isSeriesSettled && seriesTopBlurShader == null && size.height > 1f) {
                                                    val fadeStartPx = 12.dp.toPx()
                                                    val fadeEndPx = (14.dp.toPx() + headerRowHeightPxState.floatValue + 18.dp.toPx())
                                                        .coerceAtLeast(74.dp.toPx())
                                                        .coerceAtMost(size.height * 0.45f)
                                                    if (fadeEndPx > fadeStartPx + 1f) {
                                                        val brush = if (
                                                            cachedDstInBrush[0] != null &&
                                                            abs(fadeStartPx - fadeCacheBounds[0]) <= 0.5f &&
                                                            abs(fadeEndPx - fadeCacheBounds[1]) <= 0.5f
                                                        ) {
                                                            cachedDstInBrush[0]!!
                                                        } else {
                                                            Brush.verticalGradient(
                                                                0.0f to Color.Transparent,
                                                                0.18f to Color.Black.copy(alpha = 0.05f),
                                                                0.35f to Color.Black.copy(alpha = 0.19f),
                                                                0.52f to Color.Black.copy(alpha = 0.44f),
                                                                0.70f to Color.Black.copy(alpha = 0.73f),
                                                                0.86f to Color.Black.copy(alpha = 0.92f),
                                                                1.0f to Color.Black,
                                                                startY = fadeStartPx,
                                                                endY = fadeEndPx,
                                                            ).also {
                                                                fadeCacheBounds[0] = fadeStartPx
                                                                fadeCacheBounds[1] = fadeEndPx
                                                                cachedDstInBrush[0] = it
                                                            }
                                                        }
                                                        drawRect(
                                                            brush = brush,
                                                            blendMode = BlendMode.DstIn,
                                                        )
                                                    }
                                                }
                                            },
                                    ) { useGrid ->
                                        if (useGrid) {
                                            LazyVerticalGrid(
                                                state = modalGridState,
                                                userScrollEnabled = draggedBookId == null,
                                                columns = GridCells.Fixed(3),
                                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                contentPadding = PaddingValues(
                                                    start = 16.dp,
                                                    end = 16.dp,
                                                    top = floatingTopClearanceDp,
                                                    bottom = 16.dp,
                                                ),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                items(workingBooks, key = { it.id }) { volume ->
                                                    val isDragged = draggedBookId == volume.id
                                                    val onCoverPlacedVolume = remember(volume.id) {
                                                        { coords: LayoutCoordinates ->
                                                            seriesTileCoverCoords[volume.id] = coords
                                                            if (activeSeriesBlockKeyState.value != null && seriesLiveState.boundsT >= 0.96f) {
                                                                val rect = coords.unclippedBoundsInRoot()
                                                                if (rect.width >= 8f && rect.height >= 8f) {
                                                                    seriesLiveState.openTileRects[volume.id] = rect
                                                                }
                                                            }
                                                        }
                                                    }
                                                    val onOpenVolume = remember(volume, isReorderMode) {
                                                        { bounds: Rect? ->
                                                            if (!isReorderMode) {
                                                                // Keep series card open so closing volume zooms back accurately into this slot
                                                                onLaunchBook(volume, bounds)
                                                            }
                                                        }
                                                    }
                                                    val onOpenVolumeActions = remember(volume, isReorderMode) {
                                                        {
                                                            if (!isReorderMode) {
                                                                seriesActionTargetBookState.value = volume
                                                            }
                                                        }
                                                    }
                                                    val gridHandleMod = if (isReorderMode) {
                                                        Modifier.pointerInput(volume.id, true) {
                                                            detectDragGestures(
                                                                onDragStart = {
                                                                    val info = modalGridState.layoutInfo.visibleItemsInfo
                                                                        .firstOrNull { it.key == volume.id }
                                                                        ?: return@detectDragGestures
                                                                    dragStartCenter = Offset(
                                                                        info.offset.x + info.size.width * 0.5f,
                                                                        info.offset.y + info.size.height * 0.5f,
                                                                    )
                                                                    dragDelta = Offset.Zero
                                                                    draggedBookId = volume.id
                                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                },
                                                                onDrag = { change, dragAmount ->
                                                                    if (draggedBookId != volume.id) return@detectDragGestures
                                                                    change.consume()
                                                                    dragDelta += dragAmount
                                                                    val curCenter = dragStartCenter + dragDelta
                                                                    val target = modalGridState.layoutInfo.visibleItemsInfo
                                                                        .firstOrNull { info ->
                                                                            info.key != volume.id &&
                                                                                curCenter.x >= info.offset.x &&
                                                                                curCenter.x <= info.offset.x + info.size.width &&
                                                                                curCenter.y >= info.offset.y &&
                                                                                curCenter.y <= info.offset.y + info.size.height
                                                                        }
                                                                    if (target != null) {
                                                                        val fromIdx = workingBooks.indexOfFirst { it.id == volume.id }
                                                                        val toIdx = workingBooks.indexOfFirst { it.id == target.key }
                                                                        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                                                                            val anchorIdx = modalGridState.firstVisibleItemIndex
                                                                            val anchorOff = modalGridState.firstVisibleItemScrollOffset
                                                                            val nextList = workingBooks.toMutableList()
                                                                            val moved = nextList.removeAt(fromIdx)
                                                                            nextList.add(toIdx, moved)
                                                                            workingBooks = nextList
                                                                            if (fromIdx == anchorIdx || toIdx == anchorIdx) {
                                                                                modalGridState.requestScrollToItem(anchorIdx, anchorOff)
                                                                            }
                                                                            val newCenter = Offset(
                                                                                target.offset.x + target.size.width * 0.5f,
                                                                                target.offset.y + target.size.height * 0.5f,
                                                                            )
                                                                            dragDelta -= (newCenter - dragStartCenter)
                                                                            dragStartCenter = newCenter
                                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                        }
                                                                    }
                                                                },
                                                                onDragEnd = {
                                                                    if (draggedBookId == volume.id) {
                                                                        val ordered = workingBooks.map { it.id }
                                                                        draggedBookId = null
                                                                        dragDelta = Offset.Zero
                                                                        onReorderSeriesBooks(ordered)
                                                                    }
                                                                },
                                                                onDragCancel = {
                                                                    if (draggedBookId == volume.id) {
                                                                        val ordered = workingBooks.map { it.id }
                                                                        draggedBookId = null
                                                                        dragDelta = Offset.Zero
                                                                        onReorderSeriesBooks(ordered)
                                                                    }
                                                                },
                                                            )
                                                        }
                                                    } else {
                                                        Modifier
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .then(
                                                                if (isDragged) {
                                                                    Modifier
                                                                        .zIndex(12f)
                                                                        .graphicsLayer {
                                                                            translationX = dragDelta.x
                                                                            translationY = dragDelta.y
                                                                            scaleX = 1.05f
                                                                            scaleY = 1.05f
                                                                        }
                                                                } else {
                                                                    Modifier.animateItem(
                                                                        placementSpec = spring(
                                                                            dampingRatio = 0.84f,
                                                                            stiffness = 460f,
                                                                        ),
                                                                    )
                                                                },
                                                            ),
                                                    ) {
                                                        SeriesVolumeGridTile(
                                                            book = volume,
                                                            palette = palette,
                                                            accentOnGlass = accentOnGlass,
                                                            coverAlpha = 1f,
                                                            isReorderMode = isReorderMode,
                                                            isDragged = isDragged,
                                                            dragHandleModifier = gridHandleMod,
                                                            onCoverPlaced = onCoverPlacedVolume,
                                                            onOpen = onOpenVolume,
                                                            onOpenActions = onOpenVolumeActions,
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            LazyColumn(
                                                state = modalListState,
                                                userScrollEnabled = draggedBookId == null,
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                                contentPadding = PaddingValues(
                                                    start = 16.dp,
                                                    end = 16.dp,
                                                    top = floatingTopClearanceDp,
                                                    bottom = 16.dp,
                                                ),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                itemsIndexed(workingBooks, key = { _, volume -> volume.id }) { _, volume ->
                                                    val isDragged = draggedBookId == volume.id
                                                    val dismissIfSmall = workingBooks.size <= 2
                                                    val onCoverPlacedVolume = remember(volume.id) {
                                                        { coords: LayoutCoordinates ->
                                                            seriesTileCoverCoords[volume.id] = coords
                                                            if (activeSeriesBlockKeyState.value != null && seriesLiveState.boundsT >= 0.96f) {
                                                                val rect = coords.unclippedBoundsInRoot()
                                                                if (rect.width >= 8f && rect.height >= 8f) {
                                                                    seriesLiveState.openTileRects[volume.id] = rect
                                                                }
                                                            }
                                                        }
                                                    }
                                                    val onOpenVolume = remember(volume, isReorderMode) {
                                                        { bounds: Rect? ->
                                                            if (!isReorderMode) {
                                                                // Keep series card open so closing volume zooms back accurately into this row
                                                                onLaunchBook(volume, bounds)
                                                            }
                                                        }
                                                    }
                                                    val onEditMetaVolume = remember(volume) {
                                                        { onEditBook(volume) }
                                                    }
                                                    val onRemoveVolume = remember(volume.id, dismissIfSmall) {
                                                        {
                                                            onRemoveFromSeries(volume.id)
                                                            if (dismissIfSmall) {
                                                                activeSeriesBlockKeyState.value = null
                                                            }
                                                        }
                                                    }
                                                    val listHandleMod = if (isReorderMode) {
                                                        Modifier.pointerInput(volume.id, true) {
                                                            detectDragGestures(
                                                                onDragStart = {
                                                                    val info = modalListState.layoutInfo.visibleItemsInfo
                                                                        .firstOrNull { it.key == volume.id }
                                                                        ?: return@detectDragGestures
                                                                    dragStartCenter = Offset(
                                                                        0f,
                                                                        info.offset + info.size * 0.5f,
                                                                    )
                                                                    dragDelta = Offset.Zero
                                                                    draggedBookId = volume.id
                                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                },
                                                                onDrag = { change, dragAmount ->
                                                                    if (draggedBookId != volume.id) return@detectDragGestures
                                                                    change.consume()
                                                                    dragDelta += dragAmount
                                                                    val curY = dragStartCenter.y + dragDelta.y
                                                                    val target = modalListState.layoutInfo.visibleItemsInfo
                                                                        .firstOrNull { info ->
                                                                            info.key != volume.id &&
                                                                                curY >= info.offset &&
                                                                                curY <= info.offset + info.size
                                                                        }
                                                                    if (target != null) {
                                                                        val fromIdx = workingBooks.indexOfFirst { it.id == volume.id }
                                                                        val toIdx = workingBooks.indexOfFirst { it.id == target.key }
                                                                        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                                                                            val anchorIdx = modalListState.firstVisibleItemIndex
                                                                            val anchorOff = modalListState.firstVisibleItemScrollOffset
                                                                            val nextList = workingBooks.toMutableList()
                                                                            val moved = nextList.removeAt(fromIdx)
                                                                            nextList.add(toIdx, moved)
                                                                            workingBooks = nextList
                                                                            if (fromIdx == anchorIdx || toIdx == anchorIdx) {
                                                                                modalListState.requestScrollToItem(anchorIdx, anchorOff)
                                                                            }
                                                                            val newCenterY = target.offset + target.size * 0.5f
                                                                            dragDelta = Offset(0f, dragDelta.y - (newCenterY - dragStartCenter.y))
                                                                            dragStartCenter = Offset(0f, newCenterY)
                                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                        }
                                                                    }
                                                                },
                                                                onDragEnd = {
                                                                    if (draggedBookId == volume.id) {
                                                                        val ordered = workingBooks.map { it.id }
                                                                        draggedBookId = null
                                                                        dragDelta = Offset.Zero
                                                                        onReorderSeriesBooks(ordered)
                                                                    }
                                                                },
                                                                onDragCancel = {
                                                                    if (draggedBookId == volume.id) {
                                                                        val ordered = workingBooks.map { it.id }
                                                                        draggedBookId = null
                                                                        dragDelta = Offset.Zero
                                                                        onReorderSeriesBooks(ordered)
                                                                    }
                                                                },
                                                            )
                                                        }
                                                    } else {
                                                        Modifier
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .then(
                                                                if (isDragged) {
                                                                    Modifier
                                                                        .zIndex(12f)
                                                                        .graphicsLayer {
                                                                            translationY = dragDelta.y
                                                                            scaleX = 1.02f
                                                                            scaleY = 1.02f
                                                                        }
                                                                } else {
                                                                    Modifier.animateItem(
                                                                        placementSpec = spring(
                                                                            dampingRatio = 0.84f,
                                                                            stiffness = 460f,
                                                                        ),
                                                                    )
                                                                },
                                                            ),
                                                    ) {
                                                        SeriesVolumeRow(
                                                            book = volume,
                                                            palette = palette,
                                                            accentOnGlass = accentOnGlass,
                                                            coverAlpha = 1f,
                                                            isReorderMode = isReorderMode,
                                                            isDragged = isDragged,
                                                            dragHandleModifier = listHandleMod,
                                                            onCoverPlaced = onCoverPlacedVolume,
                                                            onOpen = onOpenVolume,
                                                            onEditMeta = onEditMetaVolume,
                                                            onRemoveFromSeries = onRemoveVolume,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Floating Header without any dark scrim shadow box; scrolled items softly dissolve via DstIn above.
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .fillMaxWidth()
                                            .padding(top = 14.dp, start = 16.dp, end = 16.dp, bottom = 10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onSizeChanged { sz ->
                                                    if (sz.height > 0 && abs(headerRowHeightPxState.floatValue - sz.height.toFloat()) > 0.5f) {
                                                        headerRowHeightPxState.floatValue = sz.height.toFloat()
                                                    }
                                                },
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = drawerBlock.title,
                                                    color = palette.text,
                                                    fontSize = 17.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = if (isReorderMode) {
                                                        "${workingBooks.size} 卷 · 拖拽排序，点 ✓ 保存"
                                                    } else {
                                                        "${drawerBlock.author} · ${workingBooks.size} 卷 · 平均 ${(drawerBlock.progress * 100).roundToInt()}%"
                                                    },
                                                    color = if (isReorderMode) {
                                                        accentOnGlass
                                                    } else {
                                                        palette.text.copy(alpha = if (palette.isLight) 0.76f else 0.84f)
                                                    },
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            val capsuleShape = CircleShape
                                            val capsuleFill = if (palette.isLight) {
                                                Color.White.copy(alpha = 0.84f)
                                            } else {
                                                Color.White.copy(alpha = 0.13f)
                                            }
                                            val capsuleBorderBrush = remember(palette.isLight) {
                                                if (palette.isLight) {
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            Color.White.copy(alpha = 0.96f),
                                                            Color.Black.copy(alpha = 0.09f),
                                                        ),
                                                    )
                                                } else {
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            Color.White.copy(alpha = 0.28f),
                                                            Color.White.copy(alpha = 0.07f),
                                                        ),
                                                    )
                                                }
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .then(
                                                            if (palette.isLight) {
                                                                Modifier.drawBehind {
                                                                    drawRoundRect(
                                                                        color = Color.Black.copy(alpha = 0.065f),
                                                                        topLeft = Offset(0f, 1.5.dp.toPx()),
                                                                        size = size,
                                                                        cornerRadius = CornerRadius(size.height * 0.5f, size.height * 0.5f),
                                                                    )
                                                                }
                                                            } else {
                                                                Modifier
                                                            },
                                                        )
                                                        .clip(capsuleShape)
                                                        .background(capsuleFill)
                                                        .border(0.6.dp, capsuleBorderBrush, capsuleShape)
                                                        .padding(horizontal = 3.dp, vertical = 2.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Ios27EmbeddedIconButton(
                                                        icon = if (isReorderMode) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                                                        contentDescription = if (isReorderMode) "完成排序" else "调整分卷排序",
                                                        palette = palette,
                                                        size = 32.dp,
                                                        iconSize = 17.dp,
                                                        tint = if (isReorderMode) accentOnGlass else palette.text,
                                                        active = isReorderMode,
                                                        activeAccentColor = accentOnGlass,
                                                        animateIconChange = true,
                                                        bare = true,
                                                        onClick = {
                                                            seriesReorderModeState.value = !isReorderMode
                                                        },
                                                    )
                                                    Ios27EmbeddedIconButton(
                                                        icon = if (seriesDrawerGridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                                        contentDescription = if (seriesDrawerGridMode) "切换列表视图" else "切换网格视图",
                                                        palette = palette,
                                                        size = 32.dp,
                                                        iconSize = 17.dp,
                                                        animateIconChange = true,
                                                        bare = true,
                                                        onClick = {
                                                            seriesDrawerGridMode = !seriesDrawerGridMode
                                                        },
                                                    )
                                                    Ios27EmbeddedIconButton(
                                                        icon = Icons.Rounded.Edit,
                                                        contentDescription = "重命名系列",
                                                        palette = palette,
                                                        size = 32.dp,
                                                        iconSize = 16.dp,
                                                        tint = palette.text,
                                                        bare = true,
                                                        onClick = { renamingSeriesBlock = drawerBlock },
                                                    )
                                                }
                                                Ios27EmbeddedIconButton(
                                                    icon = Icons.Rounded.Close,
                                                    contentDescription = "关闭",
                                                    palette = palette,
                                                    size = 36.dp,
                                                    iconSize = 18.dp,
                                                    onClick = { activeSeriesBlockKeyState.value = null },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // [2] Lead series cover cross-fade preserving exact 0.71 shelf cover crop & fading smoothly onto tile
                            if (drawerBlock.books.isNotEmpty()) {
                                val leadBook = drawerBlock.books.first()
                                val leadTargetW = capturedOriginRect?.width?.takeIf { it >= 8f }
                                    ?: with(density) { 104.dp.toPx() }
                                val leadTargetH = capturedOriginRect?.height?.takeIf { it >= 8f }
                                    ?: (leadTargetW / 0.71f)
                                val leadWidthDp = with(density) { leadTargetW.toDp() }
                                val leadHeightDp = with(density) { leadTargetH.toDp() }
                                Box(
                                    modifier = Modifier.matchParentSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BookCover(
                                        book = leadBook,
                                        palette = palette,
                                        width = leadWidthDp,
                                        height = leadHeightDp,
                                        cornerRadius = 0.dp,
                                        modifier = Modifier
                                            .requiredSize(width = leadWidthDp, height = leadHeightDp)
                                            .graphicsLayer {
                                                val rawW = rawWidthTState.value
                                                val rawH = rawHeightTState.value
                                                val widthMorphT = rawW.coerceAtLeast(0f)
                                                val heightMorphT = rawH.coerceAtLeast(0f)
                                                val boundsT = maxOf(rawW.coerceIn(0f, 1f), rawH.coerceIn(0f, 1f))

                                                val endW = panelGeometry.endW.coerceAtLeast(1f)
                                                val endH = panelGeometry.endH.coerceAtLeast(1f)
                                                val overlayW = panelGeometry.overlayW.coerceAtLeast(1f)
                                                val overlayH = panelGeometry.overlayH.coerceAtLeast(1f)
                                                val startW = panelGeometry.startW.coerceAtLeast(1f)
                                                val startH = panelGeometry.startH.coerceAtLeast(1f)

                                                val curW = lerpSeriesFloat(startW, endW, widthMorphT)
                                                    .coerceIn(16f, (overlayW - 8f).coerceAtLeast(16f))
                                                val curH = lerpSeriesFloat(startH, endH, heightMorphT)
                                                    .coerceIn(16f, (overlayH - 8f).coerceAtLeast(16f))
                                                val sx = (curW / endW).coerceAtLeast(0.01f)
                                                val sy = (curH / endH).coerceAtLeast(0.01f)
                                                val uniformScreenScale = maxOf(
                                                    curW / leadTargetW.coerceAtLeast(1f),
                                                    curH / leadTargetH.coerceAtLeast(1f),
                                                )

                                                val leadAlpha = if (isSeriesOpen) {
                                                    (1f - ((boundsT - 0.28f) / 0.26f)).coerceIn(0f, 1f)
                                                } else {
                                                    ((0.88f - boundsT) / 0.18f).coerceIn(0f, 1f)
                                                }
                                                compositingStrategy = if (leadAlpha < 0.999f && leadAlpha > 0.001f) {
                                                    CompositingStrategy.ModulateAlpha
                                                } else {
                                                    CompositingStrategy.Auto
                                                }
                                                scaleX = (uniformScreenScale / sx).coerceAtLeast(0.01f)
                                                scaleY = (uniformScreenScale / sy).coerceAtLeast(0.01f)
                                                alpha = leadAlpha
                                            },
                                    )
                                }
                            }
                        }
                    },
                ) { measurables, constraints ->
                    val overlayW = constraints.maxWidth.coerceAtLeast(1)
                    val overlayH = constraints.maxHeight.coerceAtLeast(1)
                    val overlayWf = overlayW.toFloat()
                    val overlayHf = overlayH.toFloat()

                    val targetW = min(
                        (overlayWf * 0.92f).roundToInt(),
                        min(maxWidthPx, (overlayW - (hMarginPx * 2f).roundToInt()).coerceAtLeast(180)),
                    ).coerceAtLeast(180)
                    val availH = (overlayH - (safeTopPx + safeBottomInsetPx).roundToInt()).coerceAtLeast(180)
                    val cappedMaxH = min(maxHeightPx, availH).coerceAtLeast(min(minHeightPx, availH))

                    val panelPlaceable = measurables[0].measure(
                        Constraints(
                            minWidth = targetW,
                            maxWidth = targetW,
                            minHeight = 0,
                            maxHeight = cappedMaxH,
                        ),
                    )
                    val endW = panelPlaceable.width.toFloat().coerceAtLeast(1f)
                    val endH = panelPlaceable.height.toFloat().coerceAtLeast(1f)

                    val rawOrigin = capturedOriginRect?.takeIf { it.width >= 8f && it.height >= 8f }
                    val fallbackH = fallbackCoverWPx / 0.71f
                    val startRect = if (rawOrigin != null) {
                        rawOrigin.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
                    } else {
                        Rect(
                            left = (overlayWf - fallbackCoverWPx) * 0.5f,
                            top = (overlayHf - fallbackH) * 0.5f,
                            right = (overlayWf + fallbackCoverWPx) * 0.5f,
                            bottom = (overlayHf + fallbackH) * 0.5f,
                        )
                    }
                    val startW = startRect.width.coerceAtLeast(16f)
                    val startH = startRect.height.coerceAtLeast(16f)

                    val safeBottom = (overlayHf - safeBottomInsetPx).coerceAtLeast(safeTopPx + 1f)
                    val usableCenterY = (safeTopPx + safeBottom) * 0.5f
                    val endLeft = ((overlayWf - endW) * 0.5f).coerceIn(8f, (overlayWf - endW - 8f).coerceAtLeast(8f))
                    val endTop = (usableCenterY - endH * 0.5f).coerceIn(
                        safeTopPx.coerceAtMost((overlayHf - endH - 8f).coerceAtLeast(8f)),
                        (safeBottom - endH).coerceAtLeast(safeTopPx),
                    )
                    val placedEndLeft = endLeft.roundToInt()
                    val placedEndTop = endTop.roundToInt()

                    panelGeometry.overlayW = overlayWf
                    panelGeometry.overlayH = overlayHf
                    panelGeometry.startCx = startRect.center.x
                    panelGeometry.startCy = startRect.center.y
                    panelGeometry.startW = startW
                    panelGeometry.startH = startH
                    panelGeometry.endCx = placedEndLeft + endW * 0.5f
                    panelGeometry.endCy = placedEndTop + endH * 0.5f
                    panelGeometry.endW = endW
                    panelGeometry.endH = endH

                    layout(overlayW, overlayH) {
                        panelPlaceable.placeRelative(placedEndLeft, placedEndTop)
                    }
                }
            }
        }

            ShelfSeriesVolumeAndRenameDialogs(
                seriesActionTargetBookState = seriesActionTargetBookState,
                renamingSeriesBlock = renamingSeriesBlock,
                onDismissRename = { renamingSeriesBlock = null },
                parentBlock = retainedSeriesBlock ?: activeSeriesBlock,
                palette = palette,
                seriesTileCoverCoords = seriesTileCoverCoords,
                activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                seriesReorderModeState = seriesReorderModeState,
                onLaunchBook = onLaunchBook,
                onEditBook = onEditBook,
                onRemoveFromSeries = onRemoveFromSeries,
                onGroupSeries = onGroupSeries,
            )
        }
}

