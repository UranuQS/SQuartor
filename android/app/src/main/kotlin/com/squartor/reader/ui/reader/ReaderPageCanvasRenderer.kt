package com.squartor.reader.ui.reader

import android.graphics.Paint as AndroidPaint
import android.graphics.RectF
import android.os.Build
import android.text.TextPaint
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Zero-repagination live fixed-page snapshot preview shown while dragging Aa typography sliders.
 * Reflows ONLY the frozen current page's elements (~300-500 chars) on a lightweight native Canvas
 * at full 144Hz stepless precision, allowing enlarged text to overflow cleanly past the screen bottom
 * without re-paginating the underlying chapter until the user lifts their finger.
 */
@Composable
internal fun ReaderFixedPageTypographyPreviewCanvas(
    snapshotPage: ComposedPage,
    draft: ReaderTypographyDragDraft,
    baseStyle: ReadingStyle,
    readerPaper: ReaderPalette,
    footnoteAccentArgb: Int,
    topMarginPx: Int,
    density: Float,
    modifier: Modifier = Modifier,
    contentHeightPx: Int = 0,
    baseContentWidthPx: Int = 0,
    isPaperDark: Boolean = readerPaper.background.luminance() < 0.5f,
    isInteractiveDrag: Boolean = false,
) {
    val context = LocalContext.current
    val layoutStyle = remember(draft, baseStyle, isInteractiveDrag) {
        if (isInteractiveDrag) draft.toQuantizedLayoutStyle(baseStyle) else draft.toPreviewStyle(baseStyle)
    }
    // Strip paragraphSpacing from Stage-A layout key so continuous paragraphSpacing drags run the
    // 0.01ms pure yOffset Stage-B fast path with zero StaticLayout rebuilds.
    val layoutStyleNoPara = remember(layoutStyle, baseStyle.paragraphSpacing) {
        layoutStyle.copy(paragraphSpacing = baseStyle.paragraphSpacing)
    }
    val fontSizeVisualScale = if (isInteractiveDrag) draft.fontSizeVisualScale() else 1f
    val textArgb = readerPaper.text.toArgb()
    val bodyPaint = remember(layoutStyleNoPara, density, textArgb) {
        NativeStaticLayoutPager.createBodyPaint(context, layoutStyleNoPara, density, textArgb)
    }
    val titlePaint = remember(layoutStyleNoPara, density, textArgb) {
        NativeStaticLayoutPager.createTitlePaint(context, layoutStyleNoPara, density, textArgb)
    }
    val imagePaint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG) }
    val scratchRect = remember { RectF() }
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }

    val hMarginPx = (layoutStyle.pageMargin.coerceIn(0f, 52f) * density)
    val previewContentWidthPx = if (viewportWidthPx > 1) {
        (viewportWidthPx - hMarginPx * 2f).roundToInt().coerceAtLeast(120)
    } else {
        baseContentWidthPx.coerceAtLeast(120)
    }
    val effectiveContentHeightPx = contentHeightPx.coerceAtLeast(
        (viewportHeightPx - topMarginPx - (48f * density).roundToInt()).coerceAtLeast(180),
    )

    val stageAPage = remember(
        snapshotPage,
        layoutStyleNoPara,
        baseStyle,
        previewContentWidthPx,
        baseContentWidthPx,
        effectiveContentHeightPx,
        textArgb,
        footnoteAccentArgb,
        isPaperDark,
        isInteractiveDrag,
        density,
        bodyPaint,
        titlePaint,
    ) {
        if (layoutStyleNoPara == baseStyle && previewContentWidthPx == baseContentWidthPx) {
            snapshotPage
        } else {
            NativeStaticLayoutPager.composeFixedPagePreview(
                context = context,
                snapshotPage = snapshotPage,
                previewStyle = layoutStyleNoPara,
                density = density,
                contentWidthPx = previewContentWidthPx,
                contentHeightPx = effectiveContentHeightPx,
                textColorArgb = textArgb,
                footnoteAccentArgb = footnoteAccentArgb,
                isPaperDark = isPaperDark,
                bodyPaint = bodyPaint,
                titlePaint = titlePaint,
                isInteractiveDrag = isInteractiveDrag,
            )
        }
    }
    val previewPage = remember(stageAPage, layoutStyle.paragraphSpacing, baseStyle.paragraphSpacing, density, effectiveContentHeightPx) {
        if (abs(layoutStyle.paragraphSpacing - baseStyle.paragraphSpacing) < 0.01f) {
            stageAPage
        } else {
            NativeStaticLayoutPager.repositionFixedPageParagraphSpacing(
                page = stageAPage,
                paragraphSpacingDp = layoutStyle.paragraphSpacing,
                density = density,
                contentHeightPx = effectiveContentHeightPx,
            )
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(readerPaper.background)
            .onSizeChanged { sz ->
                if (sz.width > 0 && viewportWidthPx != sz.width) viewportWidthPx = sz.width
                if (sz.height > 0 && viewportHeightPx != sz.height) viewportHeightPx = sz.height
            },
    ) {
        val wPx = size.width
        val hPx = size.height
        if (wPx <= 1f || hPx <= 1f) return@Canvas

        val maxDrawY = hPx + 96f
        val applyMicroScale = abs(fontSizeVisualScale - 1f) > 0.0005f
        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            for (el in previewPage.elements) {
                val drawTop = topMarginPx.toFloat() + el.yOffset
                if (drawTop > maxDrawY) break
                when (el) {
                    is PageElement.TextSlice -> {
                        if (applyMicroScale) {
                            nc.save()
                            nc.scale(fontSizeVisualScale, fontSizeVisualScale, hMarginPx, topMarginPx.toFloat())
                        }
                        NativeStaticLayoutPager.drawTextSlice(
                            canvas = nc,
                            slice = el,
                            contentWidthPx = previewContentWidthPx,
                            xOffset = hMarginPx,
                            bodyPaint = bodyPaint,
                            titlePaint = titlePaint,
                            style = layoutStyle,
                            yShift = topMarginPx.toFloat(),
                            footnoteAccentArgb = footnoteAccentArgb,
                        )
                        if (applyMicroScale) {
                            nc.restore()
                        }
                    }

                    is PageElement.ImageSlice -> {
                        val bmp = ReaderImageCache.getBitmap(el.imageSrc)
                            ?.asAndroidBitmap()
                            ?.takeIf { !it.isRecycled }
                            ?: continue
                        val intrinsicDims = NativeStaticLayoutPager.getCachedImageDimensions(el.imageSrc)
                        val aspect = if (el.isSmallOrnament && intrinsicDims != null && intrinsicDims.first > 0 && intrinsicDims.second > 0) {
                            (intrinsicDims.first.toFloat() / intrinsicDims.second.toFloat()).coerceIn(0.05f, 40f)
                        } else {
                            NativeStaticLayoutPager.getCachedAspectRatio(el.imageSrc)
                                ?: if (bmp.height > 0) {
                                    (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.25f, 4.0f)
                                } else {
                                    (previewContentWidthPx.toFloat() / el.height.coerceAtLeast(64f)).coerceIn(0.25f, 4.0f)
                                }
                        }
                        val sliceBoxWidthPx = if (el.maxWidthPx > 0f) {
                            el.maxWidthPx.coerceAtMost(previewContentWidthPx.toFloat())
                        } else {
                            previewContentWidthPx.toFloat()
                        }
                        val sliceBoxLeft = when {
                            el.maxWidthPx > 0f && el.align == "left" -> hMarginPx
                            el.maxWidthPx > 0f && el.align == "right" -> hMarginPx + (previewContentWidthPx.toFloat() - sliceBoxWidthPx)
                            else -> hMarginPx + (previewContentWidthPx.toFloat() - sliceBoxWidthPx) * 0.5f
                        }
                        val fitted = com.squartor.reader.computeFittedCoverRectInBox(
                            boxLeft = sliceBoxLeft,
                            boxTop = drawTop,
                            boxWidth = sliceBoxWidthPx,
                            boxHeight = el.height,
                            imageAspect = aspect,
                        )
                        scratchRect.set(fitted.left, fitted.top, fitted.right, fitted.bottom)
                        if (!nc.isHardwareAccelerated &&
                            bmp.config == android.graphics.Bitmap.Config.HARDWARE
                        ) {
                            val swCopy = runCatching { bmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false) }.getOrNull()
                            if (swCopy != null) {
                                try {
                                    nc.drawBitmap(swCopy, null, scratchRect, imagePaint)
                                } finally {
                                    if (!swCopy.isRecycled) swCopy.recycle()
                                }
                            }
                        } else {
                            nc.drawBitmap(bmp, null, scratchRect, imagePaint)
                        }
                    }
                }
            }
        }
    }
}

private class StaticTextLayerCacheKey {
    var page: ComposedPage? = null
    var style: ReadingStyle? = null
    var bodyTypeface: Any? = null
    var titleTypeface: Any? = null
    var bodyColor: Int = 0
    var titleColor: Int = 0
    var footnoteAccentArgb: Int = 0
    var bodySize: Float = 0f
    var titleSize: Float = 0f
    var horizontalMarginPx: Int = -1
    var topMarginPx: Int = -1
    var contentWidthPx: Int = -1
    var widthPx: Int = -1
    var heightPx: Int = -1
    var hiddenFnXBits: Int = Float.NaN.toRawBits()
    var hiddenFnYBits: Int = Float.NaN.toRawBits()

    fun matchesAndUpdate(
        page: ComposedPage,
        style: ReadingStyle,
        bodyPaint: TextPaint,
        titlePaint: TextPaint,
        footnoteAccentArgb: Int,
        horizontalMarginPx: Int,
        topMarginPx: Int,
        contentWidthPx: Int,
        widthPx: Int,
        heightPx: Int,
        hiddenFootnoteCenterX: Float,
        hiddenFootnoteCenterY: Float,
    ): Boolean {
        val bTf = bodyPaint.typeface
        val tTf = titlePaint.typeface
        val bCol = bodyPaint.color
        val tCol = titlePaint.color
        val bSz = bodyPaint.textSize
        val tSz = titlePaint.textSize
        val fnXBits = hiddenFootnoteCenterX.toRawBits()
        val fnYBits = hiddenFootnoteCenterY.toRawBits()
        if (this.page === page &&
            this.style == style &&
            this.bodyTypeface === bTf &&
            this.titleTypeface === tTf &&
            this.bodyColor == bCol &&
            this.titleColor == tCol &&
            this.footnoteAccentArgb == footnoteAccentArgb &&
            this.bodySize == bSz &&
            this.titleSize == tSz &&
            this.horizontalMarginPx == horizontalMarginPx &&
            this.topMarginPx == topMarginPx &&
            this.contentWidthPx == contentWidthPx &&
            this.widthPx == widthPx &&
            this.heightPx == heightPx &&
            this.hiddenFnXBits == fnXBits &&
            this.hiddenFnYBits == fnYBits
        ) {
            return true
        }
        this.page = page
        this.style = style
        this.bodyTypeface = bTf
        this.titleTypeface = tTf
        this.bodyColor = bCol
        this.titleColor = tCol
        this.footnoteAccentArgb = footnoteAccentArgb
        this.bodySize = bSz
        this.titleSize = tSz
        this.horizontalMarginPx = horizontalMarginPx
        this.topMarginPx = topMarginPx
        this.contentWidthPx = contentWidthPx
        this.widthPx = widthPx
        this.heightPx = heightPx
        this.hiddenFnXBits = fnXBits
        this.hiddenFnYBits = fnYBits
        return false
    }
}

internal fun computeSearchHighlightRects(
    page: ComposedPage,
    highlight: ReaderSearchHighlightState,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    contentWidthPx: Int,
    densityPx: Float,
    bodyPaint: TextPaint? = null,
    titlePaint: TextPaint? = null,
): List<Rect> {
    if (highlight.chapterIndex != page.chapterIndex) return emptyList()
    val textSlices = page.elements.filterIsInstance<PageElement.TextSlice>()
    if (textSlices.isEmpty()) return emptyList()

    val targetOffset = highlight.charOffset
    val matchLen = highlight.matchLength.coerceAtLeast(1)
    val needle = highlight.matchText

    // Anchor search match in the page's logical plain text (stripped of leading fullwidth indents
    // and kinsoku WORD_JOINERs) so justified glyph runs map 1:1 with zero leftward drift.
    var resolvedStart = -1
    var resolvedEnd = -1
    if (needle.isNotBlank()) {
        val (plainText, baseOffset) = NativeStaticLayoutPager.extractPagePlainTextWithOffsets(page)
        if (plainText.isNotEmpty()) {
            var bestIdx = -1
            var bestDist = Int.MAX_VALUE
            var searchFrom = 0
            while (searchFrom < plainText.length) {
                val idx = plainText.indexOf(needle, startIndex = searchFrom, ignoreCase = true)
                if (idx < 0) break
                val dist = abs((baseOffset + idx) - targetOffset)
                if (dist < bestDist) {
                    bestDist = dist
                    bestIdx = idx
                }
                searchFrom = idx + 1
            }
            if (bestIdx >= 0) {
                resolvedStart = baseOffset + bestIdx
                resolvedEnd = resolvedStart + needle.length
            }
        }
    }

    if (resolvedStart < 0 || resolvedEnd <= resolvedStart) {
        val candidateEnd = targetOffset + matchLen
        val overlapsPage = textSlices.any { slice ->
            val sEnd = slice.endCharOffset.coerceAtLeast(slice.startCharOffset + 1)
            targetOffset < sEnd && candidateEnd > slice.startCharOffset
        }
        if (!overlapsPage) return emptyList()
        resolvedStart = targetOffset
        resolvedEnd = candidateEnd
    }

    val padX = 3.5f * densityPx
    val padY = 1.5f * densityPx
    val rawRects = NativeStaticLayoutPager.resolveCharRangeRects(
        page = page,
        startOffset = resolvedStart,
        endOffset = resolvedEnd,
        horizontalMarginPx = horizontalMarginPx.toFloat(),
        topMarginPx = topMarginPx.toFloat(),
        bodyPaint = bodyPaint,
        titlePaint = titlePaint,
    )
    if (rawRects.isNotEmpty()) {
        val maxRightBound = horizontalMarginPx.toFloat() + contentWidthPx.toFloat() + padX
        val padded = ArrayList<Rect>(rawRects.size)
        for (r in rawRects) {
            val leftPx = (r.left - padX).coerceAtLeast(0f)
            val topPx = (r.top - padY).coerceAtLeast(0f)
            val rightPx = (r.right + padX).coerceAtMost(maxRightBound)
            val bottomPx = r.bottom + padY
            if (rightPx > leftPx + 2f && bottomPx > topPx + 2f) {
                padded.add(
                    Rect(
                        left = leftPx,
                        top = topPx,
                        right = rightPx,
                        bottom = bottomPx,
                    ),
                )
            }
        }
        if (padded.isNotEmpty()) return padded
    }

    val matchedSlice = textSlices.firstOrNull { slice ->
        val sEnd = slice.endCharOffset.coerceAtLeast(slice.startCharOffset + 1)
        resolvedStart < sEnd && resolvedEnd > slice.startCharOffset
    } ?: return emptyList()
    val sliceLeft = horizontalMarginPx.toFloat() + if (matchedSlice.isQuote) matchedSlice.quoteInsetPx else 0f
    val sliceTop = topMarginPx.toFloat() + matchedSlice.yOffset
    val bandH = matchedSlice.height.coerceIn(20f * densityPx, 36f * densityPx)
    return listOf(
        Rect(
            left = (sliceLeft - padX).coerceAtLeast(0f),
            top = (sliceTop - padY).coerceAtLeast(0f),
            right = sliceLeft + contentWidthPx.toFloat() + padX,
            bottom = sliceTop + bandH + padY,
        ),
    )
}

private data class ResolvedAnnotationPaint(
    val annotation: ReaderAnnotation,
    val rects: List<Rect>,
    val unionRect: Rect,
    val color: Color,
    val hasNote: Boolean,
)

private data class ResolvedCharacterNotePaint(
    val note: CharacterNote,
    val rects: List<Rect>,
    val unionRect: Rect,
    val color: Color,
)

private fun unionRectOf(rects: List<Rect>): Rect {
    var l = Float.MAX_VALUE
    var t = Float.MAX_VALUE
    var r = Float.NEGATIVE_INFINITY
    var b = Float.NEGATIVE_INFINITY
    for (rc in rects) {
        if (rc.left < l) l = rc.left
        if (rc.top < t) t = rc.top
        if (rc.right > r) r = rc.right
        if (rc.bottom > b) b = rc.bottom
    }
    return if (l < Float.MAX_VALUE && r > l) Rect(l, t, r, b) else Rect.Zero
}

private fun adaptAnnotationColor(argb: Int, isPaperDark: Boolean): Color {
    val raw = Color(argb)
    return if (isPaperDark) lerpColor(raw, Color.White, 0.14f) else raw
}

private fun isPointOverFootnoteBadge(
    page: ComposedPage,
    pos: Offset,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    padPx: Float,
): Boolean {
    for (el in page.elements) {
        if (el !is PageElement.TextSlice || el.footnotes.isEmpty()) continue
        val sliceX = horizontalMarginPx.toFloat() + (if (el.isQuote) el.quoteInsetPx else 0f)
        val sliceY = topMarginPx.toFloat() + el.yOffset
        for (hit in el.footnotes) {
            if (pos.x >= sliceX + hit.left - padPx &&
                pos.x <= sliceX + hit.right + padPx &&
                pos.y >= sliceY + hit.top - padPx &&
                pos.y <= sliceY + hit.bottom + padPx
            ) {
                return true
            }
        }
    }
    return false
}

@Composable
internal fun StaticLayoutPageCanvas(
    page: ComposedPage,
    style: ReadingStyle,
    bodyPaint: TextPaint,
    titlePaint: TextPaint,
    mutedColor: Color,
    footnoteAccentArgb: Int = NativeStaticLayoutPager.DEFAULT_FOOTNOTE_ACCENT_ARGB,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    contentWidthPx: Int,
    loadImageBytes: suspend (String) -> ByteArray?,
    onImageDecoded: (String) -> Unit = {},
    hiddenImageSrc: String? = null,
    hiddenFootnoteCenter: Offset? = null,
    onImageTapRootX: (Float) -> Unit,
    onImageLongPress: (String, Rect?) -> Unit,
    cacheTextLayer: Boolean = false,
    searchHighlight: ReaderSearchHighlightState? = null,
    imagePulse: ReaderImagePulseState? = null,
    highlightAccentColor: Color = Color(0xFF4C8BF5),
    isPaperDark: Boolean = false,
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
    interactionsEnabledProvider: (() -> Boolean)? = null,
    isMangaMode: Boolean = LocalReaderMangaMode.current,
    isScrollPage: Boolean = false,
    mangaLoupeState: MangaLoupeState? = null,
    readerRootCoordsHolder: Array<LayoutCoordinates?>? = null,
    isLoupeAllowed: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val latestOnTapAnnotation by rememberUpdatedState(onTapAnnotation)
    val latestOnTapCharacterNote by rememberUpdatedState(onTapCharacterNote)
    val latestOnLongPressText by rememberUpdatedState(onLongPressText)
    val latestOnDragSelectionHandle by rememberUpdatedState(onDragSelectionHandle)
    val latestOnDragSelectionHandleEnd by rememberUpdatedState(onDragSelectionHandleEnd)
    val latestInteractionsEnabled by rememberUpdatedState(interactionsEnabledProvider)
    val latestActiveSelectionRange by rememberUpdatedState(activeSelectionRange)
    val hiddenFnX = hiddenFootnoteCenter?.x ?: Float.NaN
    val hiddenFnY = hiddenFootnoteCenter?.y ?: Float.NaN
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val hasTextSlices = remember(page) {
        page.elements.any { it is PageElement.TextSlice }
    }
    val useTextLayer = cacheTextLayer && hasTextSlices
    val textLayer = if (useTextLayer) {
        rememberGraphicsLayer()
    } else {
        null
    }
    DisposableEffect(textLayer) {
        onDispose {
            textLayer?.compositingStrategy = LayerCompositingStrategy.Auto
        }
    }
    val layerCacheKey = remember(useTextLayer) {
        if (useTextLayer) StaticTextLayerCacheKey() else null
    }

    val resolvedAnnotations = remember(
        page,
        pageAnnotations,
        horizontalMarginPx,
        topMarginPx,
        bodyPaint,
        titlePaint,
        isPaperDark,
    ) {
        if (pageAnnotations.isEmpty()) {
            emptyList()
        } else {
            val out = ArrayList<ResolvedAnnotationPaint>(4)
            val pageStart = page.startCharOffset
            val pageEnd = page.endCharOffset.coerceAtLeast(pageStart + 1)
            for (ann in pageAnnotations) {
                if (ann.chapterIndex != page.chapterIndex) continue
                if (ann.endCharOffset <= pageStart || ann.startCharOffset >= pageEnd) continue
                val rects = NativeStaticLayoutPager.resolveCharRangeRects(
                    page = page,
                    startOffset = ann.startCharOffset,
                    endOffset = ann.endCharOffset,
                    horizontalMarginPx = horizontalMarginPx.toFloat(),
                    topMarginPx = topMarginPx.toFloat(),
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                )
                if (rects.isNotEmpty()) {
                    out.add(
                        ResolvedAnnotationPaint(
                            annotation = ann,
                            rects = rects,
                            unionRect = unionRectOf(rects),
                            color = adaptAnnotationColor(ann.colorArgb, isPaperDark),
                            hasNote = !ann.noteText.isNullOrBlank(),
                        ),
                    )
                }
            }
            out
        }
    }

    val resolvedCharacterNotes = remember(
        page,
        pageCharacterNotes,
        horizontalMarginPx,
        topMarginPx,
        bodyPaint,
        titlePaint,
        isPaperDark,
    ) {
        if (pageCharacterNotes.isEmpty()) {
            emptyList()
        } else {
            val (plainText, baseOffset) = NativeStaticLayoutPager.extractPagePlainTextWithOffsets(page)
            if (plainText.isEmpty()) {
                emptyList()
            } else {
                val out = ArrayList<ResolvedCharacterNotePaint>(4)
                var totalHits = 0
                for (note in pageCharacterNotes) {
                    val needle = note.name.trim()
                    if (needle.isEmpty()) continue
                    var searchFrom = 0
                    while (searchFrom < plainText.length && totalHits < 28) {
                        val idx = plainText.indexOf(needle, startIndex = searchFrom)
                        if (idx < 0) break
                        val hitStart = baseOffset + idx
                        val hitEnd = hitStart + needle.length
                        val rects = NativeStaticLayoutPager.resolveCharRangeRects(
                            page = page,
                            startOffset = hitStart,
                            endOffset = hitEnd,
                            horizontalMarginPx = horizontalMarginPx.toFloat(),
                            topMarginPx = topMarginPx.toFloat(),
                            bodyPaint = bodyPaint,
                            titlePaint = titlePaint,
                        )
                        if (rects.isNotEmpty()) {
                            out.add(
                                ResolvedCharacterNotePaint(
                                    note = note,
                                    rects = rects,
                                    unionRect = unionRectOf(rects),
                                    color = adaptAnnotationColor(note.colorArgb, isPaperDark),
                                ),
                            )
                            totalHits++
                        }
                        searchFrom = idx + needle.length
                    }
                }
                out
            }
        }
    }

    val activeSelectionRects = remember(
        page,
        activeSelectionRange,
        activeSelectionChapterIndex,
        horizontalMarginPx,
        topMarginPx,
        bodyPaint,
        titlePaint,
    ) {
        val sel = activeSelectionRange
        if (sel != null && !sel.isEmpty() && (activeSelectionChapterIndex < 0 || activeSelectionChapterIndex == page.chapterIndex)) {
            NativeStaticLayoutPager.resolveCharRangeRects(
                page = page,
                startOffset = sel.first,
                endOffset = sel.last + 1,
                horizontalMarginPx = horizontalMarginPx.toFloat(),
                topMarginPx = topMarginPx.toFloat(),
                bodyPaint = bodyPaint,
                titlePaint = titlePaint,
            )
        } else {
            emptyList()
        }
    }
    val selectionOverlayAlpha = remember(page.chapterIndex, page.pageIndex) {
        Animatable(if (activeSelectionRects.isNotEmpty() && !isSelectionDismissing) 1f else 0f)
    }
    LaunchedEffect(activeSelectionRects.isNotEmpty(), isSelectionDismissing, selectionBloomOrigin) {
        if (activeSelectionRects.isEmpty()) {
            selectionOverlayAlpha.snapTo(0f)
        } else if (isSelectionDismissing) {
            selectionOverlayAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
            )
        } else if (selectionBloomOrigin != null) {
            selectionOverlayAlpha.snapTo(1f)
        } else if (selectionOverlayAlpha.value < 0.999f) {
            selectionOverlayAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
            )
        }
    }

    val ttsHighlightRects = remember(
        page,
        ttsHighlightRange,
        ttsHighlightChapterIndex,
        horizontalMarginPx,
        topMarginPx,
        bodyPaint,
        titlePaint,
    ) {
        val range = ttsHighlightRange
        if (range != null && !range.isEmpty() && (ttsHighlightChapterIndex < 0 || ttsHighlightChapterIndex == page.chapterIndex)) {
            NativeStaticLayoutPager.resolveCharRangeRects(
                page = page,
                startOffset = range.first,
                endOffset = range.last + 1,
                horizontalMarginPx = horizontalMarginPx.toFloat(),
                topMarginPx = topMarginPx.toFloat(),
                bodyPaint = bodyPaint,
                titlePaint = titlePaint,
            )
        } else {
            emptyList()
        }
    }
    val ttsGlideProgress = remember(page.chapterIndex, page.pageIndex) { Animatable(0f) }
    LaunchedEffect(ttsHighlightRange, ttsHighlightRects.isNotEmpty()) {
        if (ttsHighlightRects.isNotEmpty()) {
            ttsGlideProgress.snapTo(0.18f)
            ttsGlideProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            )
        } else if (ttsGlideProgress.value > 0f) {
            ttsGlideProgress.snapTo(0f)
        }
    }

    val latestResolvedAnnotations by rememberUpdatedState(resolvedAnnotations)
    val latestResolvedCharNotes by rememberUpdatedState(resolvedCharacterNotes)
    val latestSelectionRects by rememberUpdatedState(activeSelectionRects)

    val activeHighlightRects = remember(
        page,
        searchHighlight,
        horizontalMarginPx,
        topMarginPx,
        contentWidthPx,
        density.density,
        bodyPaint,
        titlePaint,
    ) {
        if (searchHighlight != null &&
            searchHighlight.triggerSeq > 0 &&
            searchHighlight.chapterIndex == page.chapterIndex
        ) {
            computeSearchHighlightRects(
                page = page,
                highlight = searchHighlight,
                horizontalMarginPx = horizontalMarginPx,
                topMarginPx = topMarginPx,
                contentWidthPx = contentWidthPx,
                densityPx = density.density,
                bodyPaint = bodyPaint,
                titlePaint = titlePaint,
            )
        } else {
            emptyList()
        }
    }
    val searchHighlightAlpha = remember(page.chapterIndex, page.pageIndex) { Animatable(0f) }
    LaunchedEffect(searchHighlight?.triggerSeq, activeHighlightRects.isNotEmpty()) {
        if (searchHighlight != null && searchHighlight.triggerSeq > 0 && activeHighlightRects.isNotEmpty()) {
            // 1.2s soft breathing accent highlight (0 -> 1 -> 0.56 -> 0.92 -> 0)
            searchHighlightAlpha.snapTo(0f)
            searchHighlightAlpha.animateTo(1f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
            searchHighlightAlpha.animateTo(0.56f, tween(durationMillis = 300, easing = FastOutSlowInEasing))
            searchHighlightAlpha.animateTo(0.92f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
            searchHighlightAlpha.animateTo(0f, tween(durationMillis = 400, easing = FastOutSlowInEasing))
        } else if (searchHighlightAlpha.value > 0f) {
            searchHighlightAlpha.snapTo(0f)
        }
    }

    val bloomClipPath = remember { Path() }
    val wavyStrokePath = remember { Path() }
    val teardropHandlePath = remember { Path() }
    val charNoteDashEffect = remember(density.density) {
        PathEffect.dashPathEffect(
            intervals = floatArrayOf(2.2f * density.density, 3.2f * density.density),
            phase = 0f,
        )
    }

    val hasAnyInteractiveTextHooks = hasTextSlices && (
        onLongPressText != null ||
            onTapAnnotation != null ||
            onTapCharacterNote != null
        )
    val hasSelectionHandleDragHooks = hasTextSlices && activeSelectionRange != null &&
        (onDragSelectionHandle != null || onDragSelectionHandleEnd != null)

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (hasSelectionHandleDragHooks) {
                    Modifier.pointerInput(page, density.density) {
                        val knobRadiusPx = 5.5.dp.toPx()
                        val hitRadiusPx = 38.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (latestInteractionsEnabled?.invoke() == false) return@awaitEachGesture
                            val selRects = latestSelectionRects
                            if (selRects.isEmpty()) return@awaitEachGesture
                            val firstRect = selRects.first()
                            val lastRect = selRects.last()
                            val startCenter = Offset(firstRect.left, firstRect.top - knobRadiusPx)
                            val endCenter = Offset(lastRect.right, lastRect.bottom + knobRadiusPx)
                            val distStart = hypot(down.position.x - startCenter.x, down.position.y - startCenter.y)
                            val distEnd = hypot(down.position.x - endCenter.x, down.position.y - endCenter.y)
                            val grabbedStart = distStart <= hitRadiusPx && distStart <= distEnd
                            val grabbedEnd = !grabbedStart && distEnd <= hitRadiusPx
                            if (!grabbedStart && !grabbedEnd) return@awaitEachGesture

                            down.consume()
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            val isStart = grabbedStart
                            val yAdjust = if (isStart) knobRadiusPx * 1.15f else -knobRadiusPx * 1.15f
                            val pointerId = down.id
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                                if (change == null) {
                                    latestOnDragSelectionHandleEnd?.invoke()
                                    break
                                }
                                change.consume()
                                if (!change.pressed) {
                                    latestOnDragSelectionHandleEnd?.invoke()
                                    break
                                }
                                val targetPos = Offset(
                                    x = change.position.x,
                                    y = change.position.y + yAdjust,
                                )
                                latestOnDragSelectionHandle?.invoke(isStart, targetPos)
                            }
                        }
                    }
                } else {
                    Modifier
                },
            )
            .then(
                if (hasAnyInteractiveTextHooks) {
                    Modifier.pointerInput(page, horizontalMarginPx, topMarginPx, contentWidthPx, bodyPaint, titlePaint) {
                        val touchSlop = viewConfiguration.touchSlop
                        val footnotePadPx = 10.dp.toPx()
                        val hitPadPx = 4.dp.toPx()
                        val dotHitRadiusPx = 14.dp.toPx()
                        val dotMarginOffsetPx = 8.dp.toPx()
                        val dotEdgeClampPx = 5.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
                            if (latestInteractionsEnabled?.invoke() == false) return@awaitEachGesture
                            val startPos = down.position
                            val pointerId = down.id
                            var liftedEarly = false
                            var aborted = false
                            var upChange: androidx.compose.ui.input.pointer.PointerInputChange? = null

                            val finishedBeforeTimeout = withTimeoutOrNull(380L) {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    if (event.changes.count { it.pressed } > 1) {
                                        aborted = true
                                        return@withTimeoutOrNull true
                                    }
                                    val change = event.changes.firstOrNull { it.id == pointerId }
                                    if (change == null || change.isConsumed) {
                                        aborted = true
                                        return@withTimeoutOrNull true
                                    }
                                    if (!change.pressed) {
                                        liftedEarly = true
                                        upChange = change
                                        return@withTimeoutOrNull true
                                    }
                                    if (hypot(change.position.x - startPos.x, change.position.y - startPos.y) > touchSlop) {
                                        aborted = true
                                        return@withTimeoutOrNull true
                                    }
                                }
                            }

                            if (aborted) return@awaitEachGesture

                            if (finishedBeforeTimeout == true && liftedEarly) {
                                // Short tap: keep EPUB footnote badge #1 priority; otherwise check annotation / character note
                                if (latestInteractionsEnabled?.invoke() == false) return@awaitEachGesture
                                if (latestActiveSelectionRange != null) return@awaitEachGesture
                                if (isPointOverFootnoteBadge(page, startPos, horizontalMarginPx, topMarginPx, footnotePadPx)) {
                                    return@awaitEachGesture
                                }
                                val onAnnTap = latestOnTapAnnotation
                                if (onAnnTap != null) {
                                    val dotX = (horizontalMarginPx + contentWidthPx + dotMarginOffsetPx)
                                        .coerceAtMost(size.width.toFloat() - dotEdgeClampPx)
                                    val tappedAnn = latestResolvedAnnotations.firstOrNull { resolved ->
                                        val hitMarginDot = resolved.hasNote &&
                                            resolved.rects.isNotEmpty() &&
                                            hypot(startPos.x - dotX, startPos.y - resolved.rects.first().center.y) <= dotHitRadiusPx
                                        hitMarginDot || resolved.rects.any { r ->
                                            startPos.x >= r.left - hitPadPx &&
                                                startPos.x <= r.right + hitPadPx &&
                                                startPos.y >= r.top - hitPadPx &&
                                                startPos.y <= r.bottom + hitPadPx
                                        }
                                    }
                                    if (tappedAnn != null) {
                                        upChange?.consume()
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onAnnTap(tappedAnn.annotation, tappedAnn.unionRect)
                                        return@awaitEachGesture
                                    }
                                }
                                val onCharTap = latestOnTapCharacterNote
                                if (onCharTap != null) {
                                    val tappedNote = latestResolvedCharNotes.firstOrNull { resolved ->
                                        resolved.rects.any { r ->
                                            startPos.x >= r.left - hitPadPx &&
                                                startPos.x <= r.right + hitPadPx &&
                                                startPos.y >= r.top - hitPadPx &&
                                                startPos.y <= r.bottom + hitPadPx
                                        }
                                    }
                                    if (tappedNote != null) {
                                        upChange?.consume()
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onCharTap(tappedNote.note, tappedNote.unionRect)
                                        return@awaitEachGesture
                                    }
                                }
                                return@awaitEachGesture
                            }

                            // 380ms long-press elapsed cleanly within touchSlop
                            if (finishedBeforeTimeout == null &&
                                latestInteractionsEnabled?.invoke() != false &&
                                !isPointOverFootnoteBadge(page, startPos, horizontalMarginPx, topMarginPx, footnotePadPx)
                            ) {
                                val onLongText = latestOnLongPressText ?: return@awaitEachGesture
                                val hit = NativeStaticLayoutPager.hitTestLogicalCharOffset(
                                    page = page,
                                    touchX = startPos.x,
                                    touchY = startPos.y,
                                    horizontalMarginPx = horizontalMarginPx.toFloat(),
                                    topMarginPx = topMarginPx.toFloat(),
                                    bodyPaint = bodyPaint,
                                    titlePaint = titlePaint,
                                ) ?: return@awaitEachGesture
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                onLongText(hit, startPos)
                                // Drain remaining pointer events of this long-press so lift never triggers a page-turn tap
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    change.consume()
                                    if (!change.pressed) break
                                }
                            }
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        // Layer 0 (strictly beneath cached textLayer): highlight bands, selection ink bloom, TTS wash & search hit
        val hasUnderTextOverlays = resolvedAnnotations.any { it.annotation.style == AnnotationStyle.highlight } ||
            activeSelectionRects.isNotEmpty() ||
            (ttsHighlightRects.isNotEmpty() && ttsGlideProgress.value > 0.004f) ||
            (activeHighlightRects.isNotEmpty() && searchHighlightAlpha.value > 0.004f)
        if (hasUnderTextOverlays) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val hlCornerPx = 4.dp.toPx()
                val hlBleedX = 2.dp.toPx()
                val hlAlpha = if (isPaperDark) 0.24f else 0.32f
                for (resolved in resolvedAnnotations) {
                    if (resolved.annotation.style != AnnotationStyle.highlight) continue
                    val fill = resolved.color.copy(alpha = hlAlpha)
                    for (r in resolved.rects) {
                        drawRoundRect(
                            color = fill,
                            topLeft = Offset((r.left - hlBleedX).coerceAtLeast(0f), r.top),
                            size = Size(r.width + hlBleedX * 2f, r.height),
                            cornerRadius = CornerRadius(hlCornerPx, hlCornerPx),
                        )
                    }
                }

                // Soft under-text TTS sentence wash
                val ttsP = ttsGlideProgress.value.coerceIn(0f, 1f)
                if (ttsHighlightRects.isNotEmpty() && ttsP > 0.004f) {
                    val ttsWash = highlightAccentColor.copy(alpha = (if (isPaperDark) 0.13f else 0.08f) * ttsP)
                    for (r in ttsHighlightRects) {
                        drawRoundRect(
                            color = ttsWash,
                            topLeft = Offset((r.left - hlBleedX).coerceAtLeast(0f), r.top),
                            size = Size(r.width + hlBleedX * 2f, r.height),
                            cornerRadius = CornerRadius(hlCornerPx, hlCornerPx),
                        )
                    }
                }

                // Active selection ink-bloom wash (expanding radially from touch origin, fading smoothly on dismiss)
                val selOverlayAlpha = selectionOverlayAlpha.value.coerceIn(0f, 1f)
                if (activeSelectionRects.isNotEmpty() && selOverlayAlpha > 0.004f) {
                    val bloomP = selectionBloomProgress.coerceIn(0f, 1f)
                    val selFill = highlightAccentColor.copy(alpha = (if (isPaperDark) 0.30f else 0.22f) * selOverlayAlpha)
                    val drawSelRects = {
                        for (r in activeSelectionRects) {
                            drawRoundRect(
                                color = selFill,
                                topLeft = Offset((r.left - hlBleedX).coerceAtLeast(0f), r.top),
                                size = Size(r.width + hlBleedX * 2f, r.height),
                                cornerRadius = CornerRadius(hlCornerPx, hlCornerPx),
                            )
                        }
                    }
                    val origin = selectionBloomOrigin
                    if (bloomP < 0.999f && origin != null) {
                        val union = unionRectOf(activeSelectionRects)
                        val maxRadius = max(
                            max(
                                hypot(origin.x - union.left, origin.y - union.top),
                                hypot(origin.x - union.right, origin.y - union.top),
                            ),
                            max(
                                hypot(origin.x - union.left, origin.y - union.bottom),
                                hypot(origin.x - union.right, origin.y - union.bottom),
                            ),
                        ).coerceAtLeast(16.dp.toPx()) + 8.dp.toPx()
                        val curR = (maxRadius * bloomP).coerceAtLeast(2f)
                        bloomClipPath.rewind()
                        bloomClipPath.addOval(
                            Rect(
                                left = origin.x - curR,
                                top = origin.y - curR,
                                right = origin.x + curR,
                                bottom = origin.y + curR,
                            ),
                        )
                        clipPath(bloomClipPath) {
                            drawSelRects()
                        }
                    } else {
                        drawSelRects()
                    }
                }

                // Soft breathing search-hit highlight
                if (activeHighlightRects.isNotEmpty() && searchHighlightAlpha.value > 0.004f) {
                    val a = searchHighlightAlpha.value.coerceIn(0f, 1f)
                    val fillColor = highlightAccentColor.copy(alpha = (if (isPaperDark) 0.34f else 0.24f) * a)
                    val underlineColor = highlightAccentColor.copy(alpha = (if (isPaperDark) 0.68f else 0.56f) * a)
                    val cornerPx = 6.dp.toPx()
                    val underlineH = 1.6.dp.toPx()
                    for (r in activeHighlightRects) {
                        drawRoundRect(
                            color = fillColor,
                            topLeft = Offset(r.left, r.top),
                            size = Size(r.width, r.height),
                            cornerRadius = CornerRadius(cornerPx, cornerPx),
                        )
                        drawRoundRect(
                            color = underlineColor,
                            topLeft = Offset(r.left + 2.dp.toPx(), (r.bottom - underlineH).coerceAtLeast(r.top)),
                            size = Size((r.width - 4.dp.toPx()).coerceAtLeast(2f), underlineH),
                            cornerRadius = CornerRadius(underlineH * 0.5f, underlineH * 0.5f),
                        )
                    }
                }
            }
        }

        // Skip allocating/blitting a 1080x2400 Offscreen text FBO on image-only pages (manga / cover / illustrations)
        if (hasTextSlices) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val wPx = size.width.roundToInt()
                val hPx = size.height.roundToInt()
                if (wPx <= 0 || hPx <= 0) return@Canvas

                if (textLayer != null && layerCacheKey != null) {
                    val targetSize = IntSize(wPx, hPx)
                    val upToDate = layerCacheKey.matchesAndUpdate(
                        page = page,
                        style = style,
                        bodyPaint = bodyPaint,
                        titlePaint = titlePaint,
                        footnoteAccentArgb = footnoteAccentArgb,
                        horizontalMarginPx = horizontalMarginPx,
                        topMarginPx = topMarginPx,
                        contentWidthPx = contentWidthPx,
                        widthPx = wPx,
                        heightPx = hPx,
                        hiddenFootnoteCenterX = hiddenFnX,
                        hiddenFootnoteCenterY = hiddenFnY,
                    ) && textLayer.size == targetSize
                    if (!upToDate) {
                        textLayer.compositingStrategy = if (!isRobolectric && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                            LayerCompositingStrategy.Offscreen
                        } else {
                            LayerCompositingStrategy.Auto
                        }
                        textLayer.record(size = targetSize) {
                            drawIntoCanvas { canvas ->
                                val nativeCanvas = canvas.nativeCanvas
                                for (el in page.elements) {
                                    if (el is PageElement.TextSlice) {
                                        NativeStaticLayoutPager.drawTextSlice(
                                            canvas = nativeCanvas,
                                            slice = el,
                                            contentWidthPx = contentWidthPx,
                                            xOffset = horizontalMarginPx.toFloat(),
                                            bodyPaint = bodyPaint,
                                            titlePaint = titlePaint,
                                            style = style,
                                            yShift = topMarginPx.toFloat(),
                                            footnoteAccentArgb = footnoteAccentArgb,
                                            hiddenFootnoteCenterX = hiddenFnX,
                                            hiddenFootnoteCenterY = hiddenFnY,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    drawLayer(textLayer)
                } else {
                    drawIntoCanvas { canvas ->
                        val nativeCanvas = canvas.nativeCanvas
                        for (el in page.elements) {
                            if (el is PageElement.TextSlice) {
                                NativeStaticLayoutPager.drawTextSlice(
                                    canvas = nativeCanvas,
                                    slice = el,
                                    contentWidthPx = contentWidthPx,
                                    xOffset = horizontalMarginPx.toFloat(),
                                    bodyPaint = bodyPaint,
                                    titlePaint = titlePaint,
                                    style = style,
                                    yShift = topMarginPx.toFloat(),
                                    footnoteAccentArgb = footnoteAccentArgb,
                                    hiddenFootnoteCenterX = hiddenFnX,
                                    hiddenFootnoteCenterY = hiddenFnY,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Layer 2 (strictly above cached textLayer): underline, wavy, character-note dotted underline,
        // margin idea dots, gliding TTS sentence underline, and liquid-drop selection handles
        val hasOverTextOverlays = resolvedAnnotations.any {
            it.annotation.style == AnnotationStyle.underline ||
                it.annotation.style == AnnotationStyle.wavy ||
                it.hasNote
        } ||
            resolvedCharacterNotes.isNotEmpty() ||
            (ttsHighlightRects.isNotEmpty() && ttsGlideProgress.value > 0.004f) ||
            activeSelectionRects.isNotEmpty()
        if (hasOverTextOverlays) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val underlineStrokePx = 1.8.dp.toPx()
                val underlineDropPx = 0.5.dp.toPx()
                val wavyStrokePx = 1.35.dp.toPx()
                val wavyAmpPx = 1.5.dp.toPx()
                val wavyWaveLenPx = 6.5.dp.toPx()
                val wavyStepPx = 2.0.dp.toPx()
                val wavyDropPx = 1.2.dp.toPx()
                val charNoteStrokePx = 1.2.dp.toPx()
                val charNoteDropPx = 1.0.dp.toPx()
                val dotRadiusPx = 2.dp.toPx() // 4dp diameter soft margin idea dot
                val dotHaloRadiusPx = 4.dp.toPx()
                val dotX = (horizontalMarginPx + contentWidthPx + 8.dp.toPx())
                    .coerceAtMost(size.width - 5.dp.toPx())

                val isVerticalWriting = style.verticalWriting

                // 1. Character note subtle dotted underlines (right side bōsen in vertical mode)
                if (resolvedCharacterNotes.isNotEmpty()) {
                    val charAlpha = if (isPaperDark) 0.58f else 0.48f
                    for (resolved in resolvedCharacterNotes) {
                        val c = resolved.color.copy(alpha = charAlpha)
                        for (r in resolved.rects) {
                            if (isVerticalWriting) {
                                val x = r.right + charNoteDropPx
                                drawLine(
                                    color = c,
                                    start = Offset(x, r.top),
                                    end = Offset(x, r.bottom),
                                    strokeWidth = charNoteStrokePx,
                                    cap = StrokeCap.Round,
                                    pathEffect = charNoteDashEffect,
                                )
                            } else {
                                val y = r.bottom + charNoteDropPx
                                drawLine(
                                    color = c,
                                    start = Offset(r.left, y),
                                    end = Offset(r.right, y),
                                    strokeWidth = charNoteStrokePx,
                                    cap = StrokeCap.Round,
                                    pathEffect = charNoteDashEffect,
                                )
                            }
                        }
                    }
                }

                // 2. Annotation underlines, smooth sine waves, and margin idea dots
                val lineAlpha = if (isPaperDark) 0.88f else 0.82f
                for (resolved in resolvedAnnotations) {
                    val c = resolved.color.copy(alpha = lineAlpha)
                    when (resolved.annotation.style) {
                        AnnotationStyle.underline -> {
                            for (r in resolved.rects) {
                                if (isVerticalWriting) {
                                    val x = r.right + underlineDropPx
                                    drawLine(
                                        color = c,
                                        start = Offset(x, r.top),
                                        end = Offset(x, r.bottom),
                                        strokeWidth = underlineStrokePx,
                                        cap = StrokeCap.Round,
                                    )
                                } else {
                                    val y = r.bottom + underlineDropPx
                                    drawLine(
                                        color = c,
                                        start = Offset(r.left, y),
                                        end = Offset(r.right, y),
                                        strokeWidth = underlineStrokePx,
                                        cap = StrokeCap.Round,
                                    )
                                }
                            }
                        }
                        AnnotationStyle.wavy -> {
                            val twoPiOverLambda = (2.0 * PI / wavyWaveLenPx.toDouble()).toFloat()
                            for (r in resolved.rects) {
                                if (isVerticalWriting) {
                                    if (r.height <= 2f) continue
                                    val baseX = r.right + wavyDropPx
                                    wavyStrokePath.rewind()
                                    var y = r.top
                                    wavyStrokePath.moveTo(baseX, y)
                                    while (y < r.bottom) {
                                        y = min(y + wavyStepPx, r.bottom)
                                        val phase = (y - r.top) * twoPiOverLambda
                                        val x = baseX + sin(phase.toDouble()).toFloat() * wavyAmpPx
                                        wavyStrokePath.lineTo(x, y)
                                    }
                                    drawPath(
                                        path = wavyStrokePath,
                                        color = c,
                                        style = Stroke(
                                            width = wavyStrokePx,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round,
                                        ),
                                    )
                                } else {
                                    if (r.width <= 2f) continue
                                    val baseY = r.bottom + wavyDropPx
                                    wavyStrokePath.rewind()
                                    var x = r.left
                                    wavyStrokePath.moveTo(x, baseY)
                                    while (x < r.right) {
                                        x = min(x + wavyStepPx, r.right)
                                        val phase = (x - r.left) * twoPiOverLambda
                                        val y = baseY + sin(phase.toDouble()).toFloat() * wavyAmpPx
                                        wavyStrokePath.lineTo(x, y)
                                    }
                                    drawPath(
                                        path = wavyStrokePath,
                                        color = c,
                                        style = Stroke(
                                            width = wavyStrokePx,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round,
                                        ),
                                    )
                                }
                            }
                        }
                        AnnotationStyle.highlight -> Unit
                    }

                    if (resolved.hasNote && resolved.rects.isNotEmpty()) {
                        val dotCenter = Offset(dotX, resolved.rects.first().center.y)
                        drawCircle(
                            color = resolved.color.copy(alpha = 0.22f),
                            radius = dotHaloRadiusPx,
                            center = dotCenter,
                        )
                        drawCircle(
                            color = resolved.color.copy(alpha = 0.90f),
                            radius = dotRadiusPx,
                            center = dotCenter,
                        )
                    }
                }

                // 3. TTS gliding active sentence underline glow
                val ttsP = ttsGlideProgress.value.coerceIn(0f, 1f)
                if (ttsHighlightRects.isNotEmpty() && ttsP > 0.004f) {
                    var totalLen = 0f
                    for (r in ttsHighlightRects) totalLen += r.width.coerceAtLeast(1f)
                    var remainingLen = totalLen * ttsP
                    val haloStrokePx = 4.2.dp.toPx()
                    val coreStrokePx = 1.9.dp.toPx()
                    val ttsYDrop = 1.0.dp.toPx()
                    val haloColor = highlightAccentColor.copy(alpha = if (isPaperDark) 0.24f else 0.18f)
                    val coreColor = highlightAccentColor.copy(alpha = if (isPaperDark) 0.86f else 0.78f)
                    for (r in ttsHighlightRects) {
                        if (remainingLen <= 0.5f) break
                        val segW = min(r.width, remainingLen)
                        remainingLen -= r.width.coerceAtLeast(1f)
                        val y = r.bottom + ttsYDrop
                        val endX = r.left + segW
                        drawLine(
                            color = haloColor,
                            start = Offset(r.left, y),
                            end = Offset(endX, y),
                            strokeWidth = haloStrokePx,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = coreColor,
                            start = Offset(r.left, y),
                            end = Offset(endX, y),
                            strokeWidth = coreStrokePx,
                            cap = StrokeCap.Round,
                        )
                    }
                }

                // 4. Liquid-drop selection start & end handles (fade & scale softly in lockstep with toolbar dismiss)
                val handleOverlayAlpha = selectionOverlayAlpha.value.coerceIn(0f, 1f)
                if (activeSelectionRects.isNotEmpty() && handleOverlayAlpha > 0.004f) {
                    val handleScale = 0.72f + 0.28f * handleOverlayAlpha
                    val stemW = 1.8.dp.toPx()
                    val knobR = 5.5.dp.toPx() * handleScale
                    val specR = 1.6.dp.toPx() * handleScale
                    val firstRect = activeSelectionRects.first()
                    val lastRect = activeSelectionRects.last()
                    val handleColor = highlightAccentColor.copy(alpha = highlightAccentColor.alpha * handleOverlayAlpha)
                    val specularColor = Color.White.copy(alpha = (if (isPaperDark) 0.42f else 0.55f) * handleOverlayAlpha)

                    // Start handle: stem on left edge + teardrop perched above top-left
                    drawLine(
                        color = handleColor,
                        start = Offset(firstRect.left, firstRect.top),
                        end = Offset(firstRect.left, firstRect.bottom),
                        strokeWidth = stemW,
                        cap = StrokeCap.Round,
                    )
                    val startKnobCenter = Offset(firstRect.left, firstRect.top - knobR)
                    teardropHandlePath.rewind()
                    teardropHandlePath.moveTo(firstRect.left, firstRect.top + 0.5f)
                    teardropHandlePath.lineTo(firstRect.left - knobR * 0.78f, startKnobCenter.y + knobR * 0.35f)
                    teardropHandlePath.lineTo(firstRect.left + knobR * 0.78f, startKnobCenter.y + knobR * 0.35f)
                    teardropHandlePath.close()
                    drawPath(path = teardropHandlePath, color = handleColor)
                    drawCircle(color = handleColor, radius = knobR, center = startKnobCenter)
                    drawCircle(
                        color = specularColor,
                        radius = specR,
                        center = Offset(startKnobCenter.x - knobR * 0.28f, startKnobCenter.y - knobR * 0.28f),
                    )

                    // End handle: stem on right edge + teardrop suspended below bottom-right
                    drawLine(
                        color = handleColor,
                        start = Offset(lastRect.right, lastRect.top),
                        end = Offset(lastRect.right, lastRect.bottom),
                        strokeWidth = stemW,
                        cap = StrokeCap.Round,
                    )
                    val endKnobCenter = Offset(lastRect.right, lastRect.bottom + knobR)
                    teardropHandlePath.rewind()
                    teardropHandlePath.moveTo(lastRect.right, lastRect.bottom - 0.5f)
                    teardropHandlePath.lineTo(lastRect.right - knobR * 0.78f, endKnobCenter.y - knobR * 0.35f)
                    teardropHandlePath.lineTo(lastRect.right + knobR * 0.78f, endKnobCenter.y - knobR * 0.35f)
                    teardropHandlePath.close()
                    drawPath(path = teardropHandlePath, color = handleColor)
                    drawCircle(color = handleColor, radius = knobR, center = endKnobCenter)
                    drawCircle(
                        color = specularColor,
                        radius = specR,
                        center = Offset(endKnobCenter.x - knobR * 0.28f, endKnobCenter.y - knobR * 0.28f),
                    )
                }
            }
        }

        // Inline EPUB / local images laid out proportionally on the page
        MangaImagePageSlicesLayer(
            page = page,
            style = style,
            mutedColor = mutedColor,
            horizontalMarginPx = horizontalMarginPx,
            topMarginPx = topMarginPx,
            contentWidthPx = contentWidthPx,
            loadImageBytes = loadImageBytes,
            onImageDecoded = onImageDecoded,
            hiddenImageSrc = hiddenImageSrc,
            imagePulse = imagePulse,
            highlightAccentColor = highlightAccentColor,
            isMangaMode = isMangaMode,
            isScrollPage = isScrollPage,
            hasTextSlices = hasTextSlices,
            mangaLoupeState = mangaLoupeState,
            readerRootCoordsHolder = readerRootCoordsHolder,
            isLoupeAllowed = isLoupeAllowed,
            interactionsEnabledProvider = interactionsEnabledProvider,
            onImageTapRootX = onImageTapRootX,
            onImageLongPress = onImageLongPress,
        )
    }
}
