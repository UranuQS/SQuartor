package com.squartor.reader.ui.reader

import android.text.TextPaint
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
internal fun ReaderCurlPageStage(
    curlController: ReaderCurlController,
    overlayActive: Boolean,
    isRtl: Boolean = false,
    pagerState: PagerState,
    pagerWindowState: PagerWindowState,
    liveChapterPageLookup: ((Int) -> ComposedPage?)? = null,
    chapterCount: Int,
    style: ReadingStyle,
    readerPaper: ReaderPalette,
    bodyPaint: TextPaint,
    titlePaint: TextPaint,
    footnoteAccentArgb: Int,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    contentWidthPx: Int,
    loadImageBytes: suspend (String) -> ByteArray?,
    onImageDecoded: (String) -> Unit,
    hiddenImageSrc: String?,
    hiddenFootnoteRect: Rect?,
    onImageTapRootX: (Float) -> Unit,
    onImageLongPress: (String, Rect?) -> Unit,
    footerConfig: CurlFooterConfig? = null,
    bookmarkAnimateToken: Int = 0,
    searchHighlight: ReaderSearchHighlightState? = null,
    imagePulse: ReaderImagePulseState? = null,
    highlightAccentColor: Color = footerConfig?.accentColor ?: Color(0xFF4C8BF5),
    pageAnnotations: List<ReaderAnnotation> = emptyList(),
    pageCharacterNotes: List<CharacterNote> = emptyList(),
    activeSelectionRange: IntRange? = null,
    activeSelectionChapterIndex: Int = -1,
    selectionBloomProgress: Float = 1f,
    selectionBloomOrigin: Offset? = null,
    isSelectionDismissing: Boolean = false,
    ttsHighlightRange: IntRange? = null,
    ttsHighlightChapterIndex: Int = -1,
    onTapAnnotation: ((ReaderAnnotation, Rect) -> Unit)? = null,
    onTapCharacterNote: ((CharacterNote, Rect) -> Unit)? = null,
    onLongPressText: ((CharHitResult, Offset) -> Unit)? = null,
    onDragSelectionHandle: ((isStartHandle: Boolean, dragOffsetInPage: Offset) -> Unit)? = null,
    onDragSelectionHandleEnd: (() -> Unit)? = null,
) {
    val currentOverlayActive by rememberUpdatedState(overlayActive)
    val currentIsRtl by rememberUpdatedState(isRtl)
    val slots = pagerWindowState.slots
    curlController.totalSlots = slots.size.coerceAtLeast(1)
    curlController.isAtBookStart = slots.firstOrNull()?.let {
        it.chapterIndex <= 0 && it.pageIndexInChapter <= 0
    } ?: true
    curlController.isAtBookEnd = slots.lastOrNull()?.let {
        it.chapterIndex >= chapterCount - 1 && it.pageIndexInChapter >= (it.pageCountInChapter - 1).coerceAtLeast(0)
    } ?: true

    val currentSlotIdx = curlController.currentSlot.coerceIn(0, (slots.size - 1).coerceAtLeast(0))
    val activeFrontSlotIdx: Int
    val activeUnderSlotIdx: Int?
    if (curlController.isCurling) {
        val base = curlController.curlBaseSlot.coerceIn(0, (slots.size - 1).coerceAtLeast(0))
        if (curlController.isForwardCurl) {
            activeFrontSlotIdx = base
            activeUnderSlotIdx = (base + 1).takeIf { it in slots.indices }
        } else {
            activeFrontSlotIdx = (base - 1).coerceAtLeast(0)
            activeUnderSlotIdx = base
        }
    } else {
        activeFrontSlotIdx = currentSlotIdx
        activeUnderSlotIdx = null
    }

    val frontLayer = rememberGraphicsLayer()
    val underLayer = rememberGraphicsLayer()
    val layerCache = remember {
        object {
            var frontSlot = -1
            var underSlot = -1
            var frontSize = IntSize.Zero
            var underSize = IntSize.Zero
            var frontPage: ComposedPage? = null
            var underPage: ComposedPage? = null
            var frontBgValue = 0UL
            var underBgValue = 0UL
            var frontClockText = ""
            var underClockText = ""
            var frontFooterVisible = true
            var underFooterVisible = true
            var frontChapterCount = -1
            var underChapterCount = -1
            var frontBookmarked = false
            var underBookmarked = false
        }
    }
    val stableFrontInteractionsEnabled: () -> Boolean = remember(curlController) {
        { !curlController.isCurling }
    }
    val latestOnTapAnnotation by rememberUpdatedState(onTapAnnotation)
    val latestOnTapCharacterNote by rememberUpdatedState(onTapCharacterNote)
    val latestOnLongPressText by rememberUpdatedState(onLongPressText)
    val latestOnDragSelectionHandle by rememberUpdatedState(onDragSelectionHandle)
    val latestOnDragSelectionHandleEnd by rememberUpdatedState(onDragSelectionHandleEnd)
    val hasTapAnn = onTapAnnotation != null
    val hasTapChar = onTapCharacterNote != null
    val hasLongText = onLongPressText != null
    val hasDragSel = onDragSelectionHandle != null
    val hasDragSelEnd = onDragSelectionHandleEnd != null
    // Stable curl-gated wrappers keep StaticLayoutPageCanvas's PointerInputModifierNode mounted across
    // curls instead of tearing down & re-launching pointer coroutines twice on every page turn.
    val stableFrontTapAnnotation = remember(hasTapAnn, curlController) {
        if (!hasTapAnn) null else { ann: ReaderAnnotation, rect: Rect ->
            if (!curlController.isCurling) latestOnTapAnnotation?.invoke(ann, rect)
        }
    }
    val stableFrontTapCharacterNote = remember(hasTapChar, curlController) {
        if (!hasTapChar) null else { note: CharacterNote, rect: Rect ->
            if (!curlController.isCurling) latestOnTapCharacterNote?.invoke(note, rect)
        }
    }
    val stableFrontLongPressText = remember(hasLongText, curlController) {
        if (!hasLongText) null else { hit: CharHitResult, off: Offset ->
            if (!curlController.isCurling) latestOnLongPressText?.invoke(hit, off)
        }
    }
    val stableFrontDragSelectionHandle = remember(hasDragSel, curlController) {
        if (!hasDragSel) null else { isStart: Boolean, off: Offset ->
            if (!curlController.isCurling) latestOnDragSelectionHandle?.invoke(isStart, off)
        }
    }
    val stableFrontDragSelectionHandleEnd: (() -> Unit)? = remember(hasDragSelEnd, curlController) {
        if (!hasDragSelEnd) null else ({
            if (!curlController.isCurling) latestOnDragSelectionHandleEnd?.invoke()
        })
    }

    LaunchedEffect(curlController.isCurling) {
        if (!curlController.isCurling) {
            layerCache.frontSlot = -1
            layerCache.underSlot = -1
            layerCache.frontPage = null
            layerCache.underPage = null
            // Keep Offscreen FBOs warm across rapid consecutive page curls, releasing VRAM cleanly after 1.5s idle.
            delay(1500L)
            frontLayer.compositingStrategy = LayerCompositingStrategy.Auto
            underLayer.compositingStrategy = LayerCompositingStrategy.Auto
        }
    }
    DisposableEffect(frontLayer, underLayer) {
        onDispose {
            frontLayer.compositingStrategy = LayerCompositingStrategy.Auto
            underLayer.compositingStrategy = LayerCompositingStrategy.Auto
        }
    }

    val isDarkPaper = readerPaper.background.luminance() < 0.5f
    val curlRegionPath = remember { Path() }
    val backfacePath = remember { Path() }
    val reflectionMatrix = remember { Matrix() }
    val backfaceTint = remember(readerPaper.background, isDarkPaper) {
        if (isDarkPaper) {
            lerp(readerPaper.background, Color(0xFF23252C), 0.62f)
        } else {
            lerp(readerPaper.background, Color(0xFFE6E1D6), 0.30f)
        }
    }
    val bookEdgeBackdropColor = remember(readerPaper.background, isDarkPaper) {
        lerp(
            readerPaper.background,
            if (isDarkPaper) Color(0xFF0A0B0D) else Color(0xFFDAD5CB),
            0.65f,
        )
    }
    val underCastShadowBrush = remember(isDarkPaper) {
        if (isDarkPaper) {
            Brush.horizontalGradient(
                0.0f to Color.Black.copy(alpha = 0.55f),
                0.30f to Color.Black.copy(alpha = 0.24f),
                0.70f to Color.Black.copy(alpha = 0.06f),
                1.0f to Color.Transparent,
                startX = 0f,
                endX = 1f,
            )
        } else {
            Brush.horizontalGradient(
                0.0f to Color.Black.copy(alpha = 0.32f),
                0.30f to Color.Black.copy(alpha = 0.14f),
                0.70f to Color.Black.copy(alpha = 0.03f),
                1.0f to Color.Transparent,
                startX = 0f,
                endX = 1f,
            )
        }
    }
    val backfaceRollBrush = remember(isDarkPaper) {
        if (isDarkPaper) {
            Brush.horizontalGradient(
                0.0f to Color.Black.copy(alpha = 0.14f),
                0.38f to Color.Transparent,
                0.72f to Color.White.copy(alpha = 0.035f),
                0.90f to Color.Black.copy(alpha = 0.16f),
                1.0f to Color.Black.copy(alpha = 0.42f),
                startX = 0f,
                endX = 1f,
            )
        } else {
            Brush.horizontalGradient(
                0.0f to Color.Black.copy(alpha = 0.08f),
                0.42f to Color.Transparent,
                0.74f to Color.White.copy(alpha = 0.22f),
                0.90f to Color.Black.copy(alpha = 0.10f),
                1.0f to Color.Black.copy(alpha = 0.28f),
                startX = 0f,
                endX = 1f,
            )
        }
    }
    val foldEdgeShadowBrush = remember(isDarkPaper) {
        Brush.horizontalGradient(
            0.0f to Color.Transparent,
            1.0f to Color.Black.copy(alpha = if (isDarkPaper) 0.16f else 0.12f),
            startX = 0f,
            endX = 1f,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                curlController.viewportWidth = sz.width.toFloat()
                curlController.viewportHeight = sz.height.toFloat()
            }
            .drawBehind {
                val overscroll = curlController.boundaryOverscrollX
                if (!curlController.isCurling && overscroll > 0.5f) {
                    if (isRtl) {
                        val edgeLeft = (size.width - overscroll - 4f).coerceAtLeast(0f)
                        drawRect(
                            color = bookEdgeBackdropColor,
                            topLeft = Offset(edgeLeft, 0f),
                            size = Size(overscroll + 4f, size.height),
                        )
                    } else {
                        drawRect(
                            color = bookEdgeBackdropColor,
                            topLeft = Offset.Zero,
                            size = Size(overscroll + 4f, size.height),
                        )
                        drawRect(
                            brush = foldEdgeShadowBrush,
                            topLeft = Offset((overscroll - 14.dp.toPx()).coerceAtLeast(0f), 0f),
                            size = Size(14.dp.toPx().coerceAtMost(overscroll), size.height),
                        )
                    }
                }
            }
            .pointerInput(curlController) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (currentOverlayActive) return@awaitEachGesture
                    val startPos = down.position
                    val rtlOnDown = currentIsRtl
                    fun mapPoint(p: Offset): Offset =
                        if (rtlOnDown) Offset(size.width.toFloat() - p.x, p.y) else p
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, startPos)
                    var dragging = false
                    var boundaryDragging = false
                    var boundaryForward = true
                    var lastDx = 0f
                    var pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                        if (change == null) {
                            if (dragging) curlController.finishInteractiveDrag(0f)
                            break
                        }
                        if (!dragging && !boundaryDragging && change.isConsumed) break
                        pointerId = change.id
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        lastDx = dx
                        if (!change.pressed) {
                            if (dragging) {
                                change.consume()
                                val rawVel = tracker.calculateVelocity().x
                                curlController.finishInteractiveDrag(if (rtlOnDown) -rawVel else rawVel)
                            } else if (boundaryDragging) {
                                change.consume()
                                if (abs(lastDx) > size.width * 0.16f) {
                                    curlController.onNeedChapterJump?.invoke(boundaryForward)
                                }
                            }
                            break
                        }
                        if (!dragging && !boundaryDragging) {
                            val dist = hypot(dx, dy)
                            if (dist > touchSlop * 0.75f) {
                                if (abs(dx) >= abs(dy) * 0.35f) {
                                    val forward = if (abs(dx) >= 4f) {
                                        if (rtlOnDown) dx > 0f else dx < 0f
                                    } else {
                                        if (rtlOnDown) startPos.x < size.width * 0.5f else startPos.x >= size.width * 0.5f
                                    }
                                    val started = curlController.startInteractiveDrag(
                                        forward = forward,
                                        startOffset = mapPoint(startPos),
                                        initialTouch = mapPoint(change.position),
                                    )
                                    if (started) {
                                        dragging = true
                                        change.consume()
                                    } else {
                                        boundaryDragging = true
                                        boundaryForward = forward
                                        change.consume()
                                    }
                                } else if (abs(dy) > touchSlop * 1.8f && abs(dy) > abs(dx) * 3f) {
                                    break
                                }
                            }
                        } else if (dragging) {
                            change.consume()
                            curlController.updateInteractiveDrag(mapPoint(change.position))
                        } else {
                            change.consume()
                        }
                    }
                }
            },
    ) {
        val currentClockText = footerConfig?.clockText ?: ""
        val currentFooterVisible = footerConfig?.footerVisible ?: false
        val currentChapterTotal = footerConfig?.chapterCount ?: chapterCount

        // 1. Under / Next page slot (records into underLayer only while curling)
        val underSlot = activeUnderSlotIdx?.let { slots.getOrNull(it) }
        if (underSlot != null && curlController.isCurling) {
            val resolvedUnderPage = underSlot.page ?: if (pagerWindowState.isDirectChapterStream) {
                liveChapterPageLookup?.invoke(underSlot.chapterIndex)
            } else {
                null
            }
            val underBookmarked = footerConfig?.isBookmarked(underSlot.chapterIndex, underSlot.pageIndexInChapter) ?: false
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(0f)
                    .drawWithContent {
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (wPx > 0 && hPx > 0) {
                            val sz = IntSize(wPx, hPx)
                            val bgVal = readerPaper.background.value
                            if (
                                layerCache.underSlot != activeUnderSlotIdx ||
                                layerCache.underSize != sz ||
                                layerCache.underPage !== resolvedUnderPage ||
                                layerCache.underBgValue != bgVal ||
                                layerCache.underClockText != currentClockText ||
                                layerCache.underFooterVisible != currentFooterVisible ||
                                layerCache.underChapterCount != currentChapterTotal ||
                                layerCache.underBookmarked != underBookmarked
                            ) {
                                underLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                underLayer.record(size = sz) {
                                    drawRect(color = readerPaper.background)
                                    this@drawWithContent.drawContent()
                                }
                                layerCache.underSlot = activeUnderSlotIdx
                                layerCache.underSize = sz
                                layerCache.underPage = resolvedUnderPage
                                layerCache.underBgValue = bgVal
                                layerCache.underClockText = currentClockText
                                layerCache.underFooterVisible = currentFooterVisible
                                layerCache.underChapterCount = currentChapterTotal
                                layerCache.underBookmarked = underBookmarked
                            }
                        }
                    },
            ) {
                CurlSlotPageContent(
                    slot = underSlot,
                    pageOverride = resolvedUnderPage,
                    style = style,
                    readerPaper = readerPaper,
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                    footnoteAccentArgb = footnoteAccentArgb,
                    horizontalMarginPx = horizontalMarginPx,
                    topMarginPx = topMarginPx,
                    contentWidthPx = contentWidthPx,
                    loadImageBytes = loadImageBytes,
                    onImageDecoded = onImageDecoded,
                    hiddenImageSrc = hiddenImageSrc,
                    hiddenFootnoteCenter = null,
                    onImageTapRootX = onImageTapRootX,
                    onImageLongPress = onImageLongPress,
                    footerConfig = footerConfig,
                    isPaperDark = isDarkPaper,
                    bookmarkAnimateToken = bookmarkAnimateToken,
                    isActiveSlot = false,
                    searchHighlight = null,
                    imagePulse = null,
                    highlightAccentColor = highlightAccentColor,
                    pageAnnotations = pageAnnotations,
                    pageCharacterNotes = pageCharacterNotes,
                    activeSelectionRange = null,
                    activeSelectionChapterIndex = -1,
                    selectionBloomProgress = 1f,
                    selectionBloomOrigin = null,
                    ttsHighlightRange = ttsHighlightRange,
                    ttsHighlightChapterIndex = ttsHighlightChapterIndex,
                    onTapAnnotation = null,
                    onTapCharacterNote = null,
                    onLongPressText = null,
                    onDragSelectionHandle = null,
                    onDragSelectionHandleEnd = null,
                    cacheTextLayer = false,
                )
            }
        }

        // 2. Front / Active page slot (live interactive when at rest; records into frontLayer during curl)
        val frontSlot = slots.getOrNull(activeFrontSlotIdx)
        if (frontSlot != null) {
            val resolvedFrontPage = frontSlot.page ?: if (pagerWindowState.isDirectChapterStream) {
                liveChapterPageLookup?.invoke(frontSlot.chapterIndex)
            } else {
                null
            }
            val frontBookmarked = footerConfig?.isBookmarked(frontSlot.chapterIndex, frontSlot.pageIndexInChapter) ?: false
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(1f)
                    .graphicsLayer {
                        translationX = if (!curlController.isCurling) {
                            if (isRtl) -curlController.boundaryOverscrollX else curlController.boundaryOverscrollX
                        } else {
                            0f
                        }
                    }
                    .drawWithContent {
                        if (!curlController.isCurling) {
                            layerCache.frontSlot = -1
                            layerCache.underSlot = -1
                            layerCache.frontPage = null
                            layerCache.underPage = null
                            drawRect(color = readerPaper.background)
                            this@drawWithContent.drawContent()
                            return@drawWithContent
                        }
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (wPx > 0 && hPx > 0) {
                            val sz = IntSize(wPx, hPx)
                            val bgVal = readerPaper.background.value
                            if (
                                layerCache.frontSlot != activeFrontSlotIdx ||
                                layerCache.frontSize != sz ||
                                layerCache.frontPage !== resolvedFrontPage ||
                                layerCache.frontBgValue != bgVal ||
                                layerCache.frontClockText != currentClockText ||
                                layerCache.frontFooterVisible != currentFooterVisible ||
                                layerCache.frontChapterCount != currentChapterTotal ||
                                layerCache.frontBookmarked != frontBookmarked
                            ) {
                                frontLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                frontLayer.record(size = sz) {
                                    drawRect(color = readerPaper.background)
                                    this@drawWithContent.drawContent()
                                }
                                layerCache.frontSlot = activeFrontSlotIdx
                                layerCache.frontSize = sz
                                layerCache.frontPage = resolvedFrontPage
                                layerCache.frontBgValue = bgVal
                                layerCache.frontClockText = currentClockText
                                layerCache.frontFooterVisible = currentFooterVisible
                                layerCache.frontChapterCount = currentChapterTotal
                                layerCache.frontBookmarked = frontBookmarked
                            }
                        }
                    },
            ) {
                CurlSlotPageContent(
                    slot = frontSlot,
                    pageOverride = resolvedFrontPage,
                    style = style,
                    readerPaper = readerPaper,
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                    footnoteAccentArgb = footnoteAccentArgb,
                    horizontalMarginPx = horizontalMarginPx,
                    topMarginPx = topMarginPx,
                    contentWidthPx = contentWidthPx,
                    loadImageBytes = loadImageBytes,
                    onImageDecoded = onImageDecoded,
                    hiddenImageSrc = hiddenImageSrc,
                    hiddenFootnoteCenter = if (!curlController.isCurling && activeFrontSlotIdx == currentSlotIdx) {
                        hiddenFootnoteRect?.center
                    } else {
                        null
                    },
                    onImageTapRootX = onImageTapRootX,
                    onImageLongPress = onImageLongPress,
                    footerConfig = footerConfig,
                    isPaperDark = isDarkPaper,
                    bookmarkAnimateToken = bookmarkAnimateToken,
                    isActiveSlot = !curlController.isCurling && activeFrontSlotIdx == currentSlotIdx,
                    searchHighlight = if (!curlController.isCurling) searchHighlight else null,
                    imagePulse = if (!curlController.isCurling) imagePulse else null,
                    highlightAccentColor = highlightAccentColor,
                    pageAnnotations = pageAnnotations,
                    pageCharacterNotes = pageCharacterNotes,
                    activeSelectionRange = if (!curlController.isCurling) activeSelectionRange else null,
                    activeSelectionChapterIndex = activeSelectionChapterIndex,
                    selectionBloomProgress = selectionBloomProgress,
                    selectionBloomOrigin = selectionBloomOrigin,
                    isSelectionDismissing = isSelectionDismissing,
                    ttsHighlightRange = ttsHighlightRange,
                    ttsHighlightChapterIndex = ttsHighlightChapterIndex,
                    onTapAnnotation = stableFrontTapAnnotation,
                    onTapCharacterNote = stableFrontTapCharacterNote,
                    onLongPressText = stableFrontLongPressText,
                    onDragSelectionHandle = stableFrontDragSelectionHandle,
                    onDragSelectionHandleEnd = stableFrontDragSelectionHandleEnd,
                    interactionsEnabledProvider = stableFrontInteractionsEnabled,
                    cacheTextLayer = true,
                )
            }
        }

        // 3. 2D Bezier Curl Composite Layer
        if (curlController.isCurling) {
            val densityVal = androidx.compose.ui.platform.LocalDensity.current.density
            val rimColor = if (isDarkPaper) Color.White else Color.Black
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(2f)
                    .drawBehind {
                        val pts = CurlPageGeometry.compute(
                            width = size.width,
                            height = size.height,
                            touchX = curlController.touchX,
                            touchY = curlController.touchY,
                            cornerY = curlController.activeCornerY,
                            spineReleaseFraction = curlController.spineReleaseFraction,
                        )
                        if (pts == null) {
                            drawLayer(frontLayer)
                            return@drawBehind
                        }

                        CurlPageGeometry.writePaths(
                            pts = pts,
                            curlRegionPath = curlRegionPath,
                            backfacePath = backfacePath,
                        )

                        // Fold normal direction vector pointing from fold crest toward original corner F
                        val vecFx = pts.f.x - pts.a.x
                        val vecFy = pts.f.y - pts.a.y
                        val distAF = hypot(vecFx, vecFy).coerceAtLeast(1f)
                        val ux = vecFx / distAF
                        val uy = vecFy / distAF
                        val centerX = size.width * 0.5f
                        val centerY = size.height * 0.5f
                        val distCenterToCrease = (pts.d.x - centerX) * ux + (pts.d.y - centerY) * uy
                        val creaseAnchorX = centerX + distCenterToCrease * ux
                        val creaseAnchorY = centerY + distCenterToCrease * uy
                        val backfaceDepth = ((pts.d.x - pts.a.x) * ux + (pts.d.y - pts.a.y) * uy)
                            .coerceAtLeast(16f * densityVal)
                        val foldAngleDeg = Math.toDegrees(
                            atan2(vecFy.toDouble(), vecFx.toDouble()),
                        ).toFloat()
                        val pullStrength = (distAF / (size.width * 0.35f)).coerceIn(0f, 1f)
                        val spanH = hypot(size.width, size.height) * 2.2f

                        val mirrorPivot = Offset(size.width * 0.5f, 0f)
                        fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPageLayerCorrectly(layer: GraphicsLayer) {
                            if (isRtl) {
                                withTransform({
                                    scale(scaleX = -1f, scaleY = 1f, pivot = mirrorPivot)
                                }) {
                                    drawLayer(layer)
                                }
                            } else {
                                drawLayer(layer)
                            }
                        }

                        fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCompositeInternal() {
                            // A. Unrolled Front Page outside curlRegionPath
                            clipPath(curlRegionPath, clipOp = ClipOp.Difference) {
                                drawPageLayerCorrectly(frontLayer)

                                val frontShadowW = (14f * densityVal * pullStrength).coerceAtLeast(3f * densityVal)
                                withTransform({
                                    translate(left = creaseAnchorX, top = creaseAnchorY)
                                    rotate(degrees = foldAngleDeg, pivot = Offset.Zero)
                                    translate(left = -frontShadowW, top = -spanH * 0.5f)
                                    scale(scaleX = frontShadowW, scaleY = spanH, pivot = Offset.Zero)
                                }) {
                                    drawRect(
                                        brush = foldEdgeShadowBrush,
                                        topLeft = Offset.Zero,
                                        size = Size(1f, 1f),
                                        alpha = pullStrength,
                                    )
                                }
                            }

                            // B. Revealed Under / Next Page inside curlRegionPath + directional cast shadow
                            clipPath(curlRegionPath) {
                                if (activeUnderSlotIdx != null) {
                                    drawPageLayerCorrectly(underLayer)
                                } else {
                                    drawRect(color = bookEdgeBackdropColor)
                                }

                                val underShadowW = (36f * densityVal * pullStrength).coerceAtLeast(8f * densityVal)
                                withTransform({
                                    translate(left = creaseAnchorX, top = creaseAnchorY)
                                    rotate(degrees = foldAngleDeg, pivot = Offset.Zero)
                                    translate(left = -2f * densityVal, top = -spanH * 0.5f)
                                    scale(scaleX = underShadowW, scaleY = spanH, pivot = Offset.Zero)
                                }) {
                                    drawRect(
                                        brush = underCastShadowBrush,
                                        topLeft = Offset.Zero,
                                        size = Size(1f, 1f),
                                        alpha = pullStrength,
                                    )
                                }
                            }

                            // C. Curled Backface: matte charcoal/paper base + mirrored page + cylindrical shading
                            clipPath(backfacePath) {
                                drawRect(color = backfaceTint)
                                pts.writeReflectionMatrix(reflectionMatrix.values)
                                withTransform({
                                    transform(reflectionMatrix)
                                }) {
                                    drawPageLayerCorrectly(frontLayer)
                                }
                                drawRect(
                                    color = backfaceTint.copy(alpha = if (isDarkPaper) 0.68f else 0.72f),
                                )

                                withTransform({
                                    translate(left = creaseAnchorX, top = creaseAnchorY)
                                    rotate(degrees = foldAngleDeg, pivot = Offset.Zero)
                                    translate(left = -backfaceDepth, top = -spanH * 0.5f)
                                    scale(scaleX = backfaceDepth, scaleY = spanH, pivot = Offset.Zero)
                                }) {
                                    drawRect(
                                        brush = backfaceRollBrush,
                                        topLeft = Offset.Zero,
                                        size = Size(1f, 1f),
                                        alpha = pullStrength,
                                    )
                                }
                            }

                            // Subtle lifted matte paper edge rim so curled contour reads cleanly on dark/light paper
                            val rimAlpha = 0.09f * pullStrength
                            if (rimAlpha > 0.005f) {
                                val rimStroke = 1f * densityVal
                                drawLine(
                                    color = rimColor.copy(alpha = rimAlpha),
                                    start = pts.b,
                                    end = pts.a,
                                    strokeWidth = rimStroke,
                                )
                                drawLine(
                                    color = rimColor.copy(alpha = rimAlpha),
                                    start = pts.a,
                                    end = pts.k,
                                    strokeWidth = rimStroke,
                                )
                            }
                        }

                        if (isRtl) {
                            withTransform({
                                scale(scaleX = -1f, scaleY = 1f, pivot = mirrorPivot)
                            }) {
                                drawCompositeInternal()
                            }
                        } else {
                            drawCompositeInternal()
                        }
                    },
            )
        }
    }
}

@Composable
private fun CurlSlotPageContent(
    slot: PagerWindowSlot,
    pageOverride: ComposedPage? = null,
    style: ReadingStyle,
    readerPaper: ReaderPalette,
    bodyPaint: TextPaint,
    titlePaint: TextPaint,
    footnoteAccentArgb: Int,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    contentWidthPx: Int,
    loadImageBytes: suspend (String) -> ByteArray?,
    onImageDecoded: (String) -> Unit,
    hiddenImageSrc: String?,
    hiddenFootnoteCenter: Offset?,
    onImageTapRootX: (Float) -> Unit,
    onImageLongPress: (String, Rect?) -> Unit,
    footerConfig: CurlFooterConfig?,
    isPaperDark: Boolean,
    bookmarkAnimateToken: Int,
    isActiveSlot: Boolean,
    searchHighlight: ReaderSearchHighlightState?,
    imagePulse: ReaderImagePulseState?,
    highlightAccentColor: Color,
    pageAnnotations: List<ReaderAnnotation>,
    pageCharacterNotes: List<CharacterNote>,
    activeSelectionRange: IntRange?,
    activeSelectionChapterIndex: Int,
    selectionBloomProgress: Float,
    selectionBloomOrigin: Offset?,
    isSelectionDismissing: Boolean = false,
    ttsHighlightRange: IntRange?,
    ttsHighlightChapterIndex: Int,
    onTapAnnotation: ((ReaderAnnotation, Rect) -> Unit)?,
    onTapCharacterNote: ((CharacterNote, Rect) -> Unit)?,
    onLongPressText: ((CharHitResult, Offset) -> Unit)?,
    onDragSelectionHandle: ((isStartHandle: Boolean, dragOffsetInPage: Offset) -> Unit)?,
    onDragSelectionHandleEnd: (() -> Unit)?,
    interactionsEnabledProvider: (() -> Boolean)? = null,
    cacheTextLayer: Boolean = true,
) {
    val page = pageOverride ?: slot.page
    val slotBookmarked = footerConfig?.isBookmarked(slot.chapterIndex, slot.pageIndexInChapter) ?: false
    val ribbonEndPadding = maxOf(style.pageMargin.dp, 20.dp)
    Box(modifier = Modifier.fillMaxSize()) {
        if (page != null) {
            StaticLayoutPageCanvas(
                page = page,
                style = style,
                bodyPaint = bodyPaint,
                titlePaint = titlePaint,
                mutedColor = readerPaper.muted,
                footnoteAccentArgb = footnoteAccentArgb,
                horizontalMarginPx = horizontalMarginPx,
                topMarginPx = topMarginPx,
                contentWidthPx = contentWidthPx,
                loadImageBytes = loadImageBytes,
                onImageDecoded = onImageDecoded,
                hiddenImageSrc = hiddenImageSrc,
                hiddenFootnoteCenter = hiddenFootnoteCenter,
                onImageTapRootX = onImageTapRootX,
                onImageLongPress = onImageLongPress,
                cacheTextLayer = cacheTextLayer,
                searchHighlight = searchHighlight,
                imagePulse = imagePulse,
                highlightAccentColor = highlightAccentColor,
                isPaperDark = isPaperDark,
                pageAnnotations = pageAnnotations,
                pageCharacterNotes = pageCharacterNotes,
                activeSelectionRange = activeSelectionRange,
                activeSelectionChapterIndex = activeSelectionChapterIndex,
                selectionBloomProgress = selectionBloomProgress,
                selectionBloomOrigin = selectionBloomOrigin,
                isSelectionDismissing = isSelectionDismissing,
                ttsHighlightRange = ttsHighlightRange,
                ttsHighlightChapterIndex = ttsHighlightChapterIndex,
                onTapAnnotation = onTapAnnotation,
                onTapCharacterNote = onTapCharacterNote,
                onLongPressText = onLongPressText,
                onDragSelectionHandle = onDragSelectionHandle,
                onDragSelectionHandleEnd = onDragSelectionHandleEnd,
                interactionsEnabledProvider = interactionsEnabledProvider,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                CircularProgressIndicator(
                    color = readerPaper.muted.copy(alpha = 0.45f),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        if (!slot.isPlaceholder) {
            PaperRibbonBookmark(
                isBookmarked = slotBookmarked,
                accentColor = footerConfig?.accentColor ?: highlightAccentColor,
                isPaperDark = isPaperDark,
                animateToken = bookmarkAnimateToken,
                isActiveSlot = isActiveSlot,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = ribbonEndPadding),
            )
        }
        if (footerConfig != null && footerConfig.footerVisible) {
            ReaderPaperFooter(
                clockText = footerConfig.clockText,
                isPaperDark = footerConfig.isPaperDark,
                currentPage = slot.pageIndexInChapter + 1,
                pageCount = slot.pageCountInChapter.coerceAtLeast(1),
                currentChapter = slot.chapterIndex + 1,
                chapterCount = footerConfig.chapterCount.coerceAtLeast(1),
                isBookmarked = slotBookmarked,
                readerPaper = readerPaper,
                accentColor = footerConfig.accentColor,
                horizontalPadding = footerConfig.horizontalPadding,
                bottomPadding = footerConfig.bottomPadding,
                topFadePadding = 0.dp,
                scrollFadeBrush = null,
                isMangaPageMode = footerConfig.isMangaPageMode,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = footerConfig.footerAlphaProvider() },
            )
        }
    }
}
