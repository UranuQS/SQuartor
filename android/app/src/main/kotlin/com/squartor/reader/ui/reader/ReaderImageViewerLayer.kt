package com.squartor.reader.ui.reader

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookImageItem
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberSafeGlassEffectState
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.glassEffectContainer
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MangaSpreadHalfCell(
    imageSrc: String?,
    bitmap: ImageBitmap?,
    widthDp: Dp,
    heightDp: Dp,
    style: ReadingStyle,
    enhancePreset: MangaEnhancePreset,
    mutedColor: Color,
    hiddenImageSrc: String?,
    onImageTapRootX: (Float) -> Unit,
    onImageLongPress: (String, Rect?) -> Unit,
    mangaLoupeState: MangaLoupeState?,
    readerRootCoordsHolder: Array<LayoutCoordinates?>?,
    isLoupeAllowed: Boolean,
) {
    val view = LocalView.current
    val coordsHolder = remember(imageSrc) { arrayOfNulls<LayoutCoordinates>(1) }
    val latestBmp by rememberUpdatedState(bitmap)
    val latestAllowed by rememberUpdatedState(isLoupeAllowed)
    val latestOnTap by rememberUpdatedState(onImageTapRootX)
    val latestOnLongPress by rememberUpdatedState(onImageLongPress)
    val isHidden = imageSrc != null && hiddenImageSrc == imageSrc
    val enhanceEnabled = enhancePreset != MangaEnhancePreset.Off

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = widthDp, height = heightDp)
            .onGloballyPositioned { coordsHolder[0] = it }
            .graphicsLayer { alpha = if (isHidden) 0f else 1f }
            .then(
                if (imageSrc != null) {
                    Modifier.mangaLoupeOrViewerPointer(
                        imageSrc = imageSrc,
                        useLoupe = style.mangaLoupeEnabled && mangaLoupeState != null,
                        view = view,
                        outerCoordsHolder = coordsHolder,
                        imageContentCoordsHolder = coordsHolder,
                        readerRootCoordsHolder = readerRootCoordsHolder,
                        mangaLoupeState = mangaLoupeState,
                        bitmapProvider = { latestBmp },
                        loupeAllowedProvider = { latestAllowed },
                        onTapRootXProvider = { latestOnTap },
                        onLongPressViewerProvider = { latestOnLongPress },
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .mangaRealtimeEnhance(
                        enabled = enhanceEnabled,
                        strength = enhancePreset.strength,
                    ),
            )
        } else {
            CircularProgressIndicator(
                color = mutedColor.copy(alpha = 0.45f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

private fun computeFitRect(bounds: Rect, imageWidth: Float, imageHeight: Float): Rect {
    if (bounds.width <= 0f || bounds.height <= 0f || imageWidth <= 0f || imageHeight <= 0f) {
        return bounds
    }
    val containerAspect = bounds.width / bounds.height
    val imageAspect = imageWidth / imageHeight
    val fitWidth: Float
    val fitHeight: Float
    if (imageAspect > containerAspect) {
        fitWidth = bounds.width
        fitHeight = bounds.width / imageAspect
    } else {
        fitHeight = bounds.height
        fitWidth = bounds.height * imageAspect
    }
    val left = bounds.left + (bounds.width - fitWidth) * 0.5f
    val top = bounds.top + (bounds.height - fitHeight) * 0.5f
    return Rect(left = left, top = top, right = left + fitWidth, bottom = top + fitHeight)
}

@Composable
internal fun FullscreenReaderImageViewer(
    viewerState: ReaderImageViewerState,
    isClosing: Boolean,
    containerRootCoordsHolder: Array<LayoutCoordinates?>,
    safeTop: Dp,
    safeBottom: Dp,
    style: ReadingStyle,
    palette: AppPalette,
    loadImageBytes: suspend (String) -> ByteArray?,
    onSaveToGallery: (ByteArray, String) -> Unit,
    onRequestClose: () -> Unit,
    onDismissed: () -> Unit,
    galleryImages: List<BookImageItem> = viewerState.galleryImages,
    initialGalleryIndex: Int = viewerState.initialGalleryIndex,
    onLocateInText: ((BookImageItem) -> Unit)? = null,
) {
    val isGalleryMode = galleryImages.size > 1
    val safeInitialGalleryIdx = if (galleryImages.isNotEmpty()) {
        initialGalleryIndex.coerceIn(0, galleryImages.lastIndex)
    } else {
        0
    }
    val galleryPagerState = rememberPagerState(
        initialPage = safeInitialGalleryIdx,
        pageCount = { galleryImages.size.coerceAtLeast(1) },
    )
    val currentGalleryItem: BookImageItem? = when {
        galleryImages.size > 1 -> galleryImages.getOrNull(galleryPagerState.currentPage)
        galleryImages.size == 1 -> galleryImages.firstOrNull()
        else -> null
    }
    val activeImageSrc = currentGalleryItem?.imageSrc ?: viewerState.src
    val viewerSessionKey = viewerState.src
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val latestOnRequestClose by rememberUpdatedState(onRequestClose)
    val latestOnDismissed by rememberUpdatedState(onDismissed)
    val latestOnLocateInText by rememberUpdatedState(onLocateInText)

    val expandProgress = remember(viewerSessionKey) { Animatable(0f) }
    var scale by remember(viewerSessionKey) { mutableFloatStateOf(1f) }
    var offset by remember(viewerSessionKey) { mutableStateOf(Offset.Zero) }
    var dragDismissY by remember(viewerSessionKey) { mutableFloatStateOf(0f) }
    var closeStartProgress by remember(viewerSessionKey) { mutableFloatStateOf(1f) }
    var closeStartScale by remember(viewerSessionKey) { mutableFloatStateOf(1f) }
    var closeStartOffset by remember(viewerSessionKey) { mutableStateOf(Offset.Zero) }
    var closeStartDismissY by remember(viewerSessionKey) { mutableFloatStateOf(0f) }
    var closeSnapshotCaptured by remember(viewerSessionKey) { mutableStateOf(false) }
    var zoomAnimJob by remember(viewerSessionKey) { mutableStateOf<Job?>(null) }
    var dismissSnapJob by remember(viewerSessionKey) { mutableStateOf<Job?>(null) }

    // Reset zoom/pan cleanly whenever user swipes to another gallery image
    LaunchedEffect(galleryPagerState.currentPage, isGalleryMode) {
        if (isGalleryMode) {
            zoomAnimJob?.cancel()
            scale = 1f
            offset = Offset.Zero
        }
    }

    fun captureCloseSnapshotIfNeeded() {
        if (!closeSnapshotCaptured) {
            closeStartProgress = expandProgress.value.coerceAtLeast(0.01f)
            closeStartScale = scale
            closeStartOffset = offset
            closeStartDismissY = dragDismissY
            closeSnapshotCaptured = true
        }
    }
    if (isClosing && !closeSnapshotCaptured) {
        captureCloseSnapshotIfNeeded()
    } else if (!isClosing && closeSnapshotCaptured) {
        closeSnapshotCaptured = false
    }

    var loadDone by remember(activeImageSrc) {
        mutableStateOf(ReaderImageCache.getBitmap(activeImageSrc) != null)
    }

    val bmp by produceState<ImageBitmap?>(
        initialValue = ReaderImageCache.getBitmap(activeImageSrc),
        activeImageSrc,
    ) {
        val cached = ReaderImageCache.getBitmap(activeImageSrc)
        if (cached != null) {
            value = cached
            loadDone = true
            return@produceState
        }
        val decoded = withContext(Dispatchers.IO) { decodeReaderImageBitmap(activeImageSrc, loadImageBytes) }
        value = decoded
        loadDone = true
    }

    LaunchedEffect(viewerSessionKey, isClosing) {
        if (!isClosing) {
            expandProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = 360f,
                ),
            )
        } else {
            zoomAnimJob?.cancel()
            dismissSnapJob?.cancel()
            captureCloseSnapshotIfNeeded()
            expandProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 1f,
                    stiffness = 420f,
                    visibilityThreshold = 0.002f,
                ),
            )
            latestOnDismissed()
        }
    }

    val powerSaveViewer = LocalPowerSaveMode.current
    val surfaceMaterialViewer = LocalSurfaceMaterialMode.current
    val rawViewerBackdrop = rememberGlassBackdrop()
    val viewerBackdrop = if (powerSaveViewer || !surfaceMaterialViewer.usesRealtimeBackdrop) null else rawViewerBackdrop

    CompositionLocalProvider(
        LocalGlassDarkTheme provides true,
        LocalVitroBackdrop provides viewerBackdrop,
        LocalKyantBackdrop provides null,
        LocalReadingStyle provides style,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val containerWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val containerHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
            val fullBounds = Rect(0f, 0f, containerWidthPx, containerHeightPx)
            val rootOrigin = containerRootCoordsHolder[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
            val onInitialSharedImage = !isGalleryMode || galleryPagerState.currentPage == safeInitialGalleryIdx
            val localSourceBox = if (onInitialSharedImage) {
                viewerState.sourceBounds?.let {
                    Rect(
                        left = it.left - rootOrigin.x,
                        top = it.top - rootOrigin.y,
                        right = it.right - rootOrigin.x,
                        bottom = it.bottom - rootOrigin.y,
                    )
                }
            } else {
                null
            }

            val loadedBmp = bmp
            val targetRect = if (loadedBmp != null) {
                computeFitRect(fullBounds, loadedBmp.width.toFloat(), loadedBmp.height.toFloat())
            } else {
                val w = containerWidthPx * 0.72f
                val h = containerHeightPx * 0.45f
                Rect(
                    left = (containerWidthPx - w) * 0.5f,
                    top = (containerHeightPx - h) * 0.5f,
                    right = (containerWidthPx + w) * 0.5f,
                    bottom = (containerHeightPx + h) * 0.5f,
                )
            }
            val sourceRect = when {
                localSourceBox != null && loadedBmp != null ->
                    computeFitRect(localSourceBox, loadedBmp.width.toFloat(), loadedBmp.height.toFloat())
                localSourceBox != null -> localSourceBox
                else -> Rect(
                    left = targetRect.left + targetRect.width * 0.14f,
                    top = targetRect.top + targetRect.height * 0.14f,
                    right = targetRect.right - targetRect.width * 0.14f,
                    bottom = targetRect.bottom - targetRect.height * 0.14f,
                )
            }

            val dismissRangePx = with(density) { 260.dp.toPx() }.coerceAtLeast(1f)
            val cornerBasePx = with(density) { resolveReaderImageCornerRadiusDp(LocalReaderMangaMode.current).toPx() }
            val isGalleryOrigin = galleryImages.isNotEmpty() && onInitialSharedImage && localSourceBox != null
            val galleryTopCornerPx = with(density) { 18.dp.toPx() }
            val computeControlsAlpha = {
                val rawP = expandProgress.value
                val clampedP = rawP.coerceIn(0f, 1f)
                val tClose = if (isClosing) {
                    (clampedP / closeStartProgress.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val activeDismissY = if (isClosing) closeStartDismissY * tClose else dragDismissY
                val pullRatio = (abs(activeDismissY) / dismissRangePx).coerceIn(0f, 1f)
                ((clampedP - 0.45f) / 0.55f).coerceIn(0f, 1f) *
                    (1f - pullRatio * 1.4f).coerceIn(0f, 1f)
            }
            val controlsVisible by remember(isClosing, dismissRangePx) {
                derivedStateOf { computeControlsAlpha() > 0.01f }
            }
            val controlsInteractive by remember(isClosing, dismissRangePx) {
                derivedStateOf { !isClosing && computeControlsAlpha() > 0.1f }
            }
            val dynamicViewerShape = remember(activeImageSrc, sourceRect, targetRect, isClosing, isGalleryOrigin) {
                object : Shape {
                    override fun createOutline(
                        size: Size,
                        layoutDirection: LayoutDirection,
                        density: Density,
                    ): Outline {
                        val rawP = expandProgress.value
                        val clampedP = rawP.coerceIn(0f, 1f)
                        val curW = (sourceRect.width + (targetRect.width - sourceRect.width) * rawP).coerceAtLeast(1f)
                        val morphScale = (curW / targetRect.width.coerceAtLeast(1f)).coerceAtLeast(0.15f)
                        if (isGalleryOrigin) {
                            val topRPx = (galleryTopCornerPx * (1f - clampedP)) / morphScale
                            return if (topRPx <= 0.5f) {
                                Outline.Rectangle(size.toRect())
                            } else {
                                Outline.Rounded(
                                    RoundRect(
                                        rect = size.toRect(),
                                        topLeft = CornerRadius(topRPx, topRPx),
                                        topRight = CornerRadius(topRPx, topRPx),
                                        bottomRight = CornerRadius.Zero,
                                        bottomLeft = CornerRadius.Zero,
                                    ),
                                )
                            }
                        }
                        val rPx = (cornerBasePx * (1f - clampedP)) / morphScale
                        return if (rPx <= 0.5f) {
                            Outline.Rectangle(size.toRect())
                        } else {
                            Outline.Rounded(RoundRect(size.toRect(), CornerRadius(rPx, rPx)))
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (viewerBackdrop != null) {
                            Modifier.glassBackdrop(viewerBackdrop)
                        } else {
                            Modifier
                        },
                    )
                    .drawBehind {
                        val rawP = expandProgress.value
                        val clampedP = rawP.coerceIn(0f, 1f)
                        val tClose = if (isClosing) {
                            (clampedP / closeStartProgress.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                        val activeDismissY = if (isClosing) closeStartDismissY * tClose else dragDismissY
                        val pullRatio = (abs(activeDismissY) / dismissRangePx).coerceIn(0f, 1f)
                        val easedScrim = clampedP * clampedP * (3f - 2f * clampedP)
                        val scrimAlpha = (0.94f * easedScrim * (1f - 0.52f * pullRatio)).coerceIn(0f, 0.94f)
                        drawRect(Color.Black.copy(alpha = scrimAlpha))
                    }
                    .pointerInput(viewerSessionKey, isClosing, isGalleryMode) {
                        if (isClosing) return@pointerInput
                        val dismissThresholdPx = 120.dp.toPx()
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            zoomAnimJob?.cancel()
                            dismissSnapJob?.cancel()
                            var pastSlop = false
                            var modePullDismiss = false
                            var accumPan = Offset.Zero
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.any { it.isConsumed }) break
                                val pressedCount = event.changes.count { it.pressed }
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (!pastSlop) {
                                    accumPan += panChange
                                    val pinchTriggered = pressedCount >= 2 &&
                                        (abs(1f - zoomChange) > 0.015f || accumPan.getDistance() > touchSlop)
                                    if (pinchTriggered || accumPan.getDistance() > touchSlop) {
                                        pastSlop = true
                                        modePullDismiss = pressedCount == 1 &&
                                            scale <= 1.02f &&
                                            abs(accumPan.y) > abs(accumPan.x) * 1.1f &&
                                            accumPan.y > 0f
                                    }
                                }
                                if (pastSlop) {
                                    if (pressedCount >= 2) {
                                        modePullDismiss = false
                                        dragDismissY = 0f
                                    }
                                    if (modePullDismiss && scale <= 1.02f) {
                                        dragDismissY = (dragDismissY + panChange.y).coerceAtLeast(-24f)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    } else if (pressedCount >= 2 || scale > 1.02f) {
                                        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                                        scale = nextScale
                                        if (nextScale > 1.02f) {
                                            val maxPanX = (size.width * (nextScale - 1f) * 0.55f).coerceAtLeast(0f)
                                            val maxPanY = (size.height * (nextScale - 1f) * 0.55f).coerceAtLeast(0f)
                                            val nextOffset = offset + panChange
                                            offset = Offset(
                                                x = nextOffset.x.coerceIn(-maxPanX, maxPanX),
                                                y = nextOffset.y.coerceIn(-maxPanY, maxPanY),
                                            )
                                        } else {
                                            offset = Offset.Zero
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })

                            if (modePullDismiss) {
                                if (dragDismissY >= dismissThresholdPx) {
                                    captureCloseSnapshotIfNeeded()
                                    latestOnRequestClose()
                                } else if (dragDismissY != 0f) {
                                    val startY = dragDismissY
                                    dismissSnapJob?.cancel()
                                    dismissSnapJob = scope.launch {
                                        animate(
                                            initialValue = startY,
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.85f, stiffness = 450f),
                                        ) { value, _ ->
                                            dragDismissY = value
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(viewerSessionKey, isClosing) {
                        if (isClosing) return@pointerInput
                        detectTapGestures(
                            onDoubleTap = { tapOffset ->
                                val startScale = scale
                                val startOffset = offset
                                val endScale = if (startScale > 1.05f) 1f else 2.2f
                                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                                val endOffset = if (endScale <= 1.05f) {
                                    Offset.Zero
                                } else {
                                    val raw = (center - tapOffset) * 0.7f
                                    val maxPanX = (size.width * (endScale - 1f) * 0.55f).coerceAtLeast(0f)
                                    val maxPanY = (size.height * (endScale - 1f) * 0.55f).coerceAtLeast(0f)
                                    Offset(
                                        x = raw.x.coerceIn(-maxPanX, maxPanX),
                                        y = raw.y.coerceIn(-maxPanY, maxPanY),
                                    )
                                }
                                zoomAnimJob?.cancel()
                                zoomAnimJob = scope.launch {
                                    animate(
                                        initialValue = 0f,
                                        targetValue = 1f,
                                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                                    ) { p, _ ->
                                        scale = startScale + (endScale - startScale) * p
                                        offset = startOffset + (endOffset - startOffset) * p
                                    }
                                }
                            },
                            onTap = {
                                captureCloseSnapshotIfNeeded()
                                latestOnRequestClose()
                            },
                        )
                    },
            ) {
                if (isGalleryMode) {
                    HorizontalPager(
                        state = galleryPagerState,
                        beyondViewportPageCount = 1,
                        userScrollEnabled = !isClosing && scale <= 1.02f && abs(dragDismissY) < 4f,
                        modifier = Modifier.fillMaxSize(),
                    ) { pageIdx ->
                        val pageItem = galleryImages[pageIdx]
                        val isCurrentGalleryPage = pageIdx == galleryPagerState.currentPage
                        val pageBmp by produceState<ImageBitmap?>(
                            initialValue = ReaderImageCache.getBitmap(pageItem.imageSrc),
                            pageItem.imageSrc,
                        ) {
                            val cached = ReaderImageCache.getBitmap(pageItem.imageSrc)
                            if (cached != null) {
                                value = cached
                                return@produceState
                            }
                            value = withContext(Dispatchers.IO) {
                                decodeReaderImageBitmap(pageItem.imageSrc, loadImageBytes)
                            }
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            val resolvedBmp = pageBmp
                            if (resolvedBmp != null) {
                                val pageTargetRect = computeFitRect(
                                    fullBounds,
                                    resolvedBmp.width.toFloat(),
                                    resolvedBmp.height.toFloat(),
                                )
                                val pageSourceRect = if (pageIdx == safeInitialGalleryIdx && localSourceBox != null) {
                                    computeFitRect(
                                        localSourceBox,
                                        resolvedBmp.width.toFloat(),
                                        resolvedBmp.height.toFloat(),
                                    )
                                } else {
                                    Rect(
                                        left = pageTargetRect.left + pageTargetRect.width * 0.12f,
                                        top = pageTargetRect.top + pageTargetRect.height * 0.12f,
                                        right = pageTargetRect.right - pageTargetRect.width * 0.12f,
                                        bottom = pageTargetRect.bottom - pageTargetRect.height * 0.12f,
                                    )
                                }
                                val targetW = pageTargetRect.width.coerceAtLeast(1f)
                                val targetH = pageTargetRect.height.coerceAtLeast(1f)
                                val targetCenterX = pageTargetRect.left + targetW * 0.5f
                                val targetCenterY = pageTargetRect.top + targetH * 0.5f
                                Box(
                                    modifier = Modifier
                                        .offset {
                                            IntOffset(
                                                x = pageTargetRect.left.roundToInt(),
                                                y = pageTargetRect.top.roundToInt(),
                                            )
                                        }
                                        .size(
                                            width = with(density) { targetW.toDp() },
                                            height = with(density) { targetH.toDp() },
                                        )
                                        .graphicsLayer {
                                            val rawP = expandProgress.value
                                            val clampedP = rawP.coerceIn(0f, 1f)
                                            val tClose = if (isClosing) {
                                                (clampedP / closeStartProgress.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                                            } else {
                                                1f
                                            }
                                            val activeScale = if (isCurrentGalleryPage) {
                                                if (isClosing) 1f + (closeStartScale - 1f) * tClose else scale
                                            } else {
                                                1f
                                            }
                                            val activeOffset = if (isCurrentGalleryPage) {
                                                if (isClosing) closeStartOffset * tClose else offset
                                            } else {
                                                Offset.Zero
                                            }
                                            val activeDismissY = if (isCurrentGalleryPage) {
                                                if (isClosing) closeStartDismissY * tClose else dragDismissY
                                            } else {
                                                0f
                                            }
                                            val pullRatio = (abs(activeDismissY) / dismissRangePx).coerceIn(0f, 1f)
                                            val pullScale = if (activeDismissY != 0f) 1f - 0.14f * pullRatio else 1f
                                            val totalScale = activeScale * pullScale

                                            val curLeft = pageSourceRect.left + (pageTargetRect.left - pageSourceRect.left) * rawP
                                            val curTop = pageSourceRect.top + (pageTargetRect.top - pageSourceRect.top) * rawP
                                            val curRight = pageSourceRect.right + (pageTargetRect.right - pageSourceRect.right) * rawP
                                            val curBottom = pageSourceRect.bottom + (pageTargetRect.bottom - pageSourceRect.bottom) * rawP
                                            val curWidthPx = (curRight - curLeft).coerceAtLeast(1f)
                                            val curHeightPx = (curBottom - curTop).coerceAtLeast(1f)
                                            val curCenterX = (curLeft + curRight) * 0.5f
                                            val curCenterY = (curTop + curBottom) * 0.5f

                                            scaleX = (curWidthPx / targetW) * totalScale
                                            scaleY = (curHeightPx / targetH) * totalScale
                                            translationX = (curCenterX - targetCenterX) + activeOffset.x
                                            translationY = (curCenterY - targetCenterY) + activeOffset.y + activeDismissY
                                            if (pageIdx != safeInitialGalleryIdx) {
                                                alpha = clampedP
                                            }
                                            if (clampedP < 0.995f && pageIdx == safeInitialGalleryIdx) {
                                                clip = true
                                                shape = dynamicViewerShape
                                            } else {
                                                clip = false
                                            }
                                        },
                                ) {
                                    Image(
                                        bitmap = resolvedBmp,
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            } else {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .graphicsLayer { alpha = expandProgress.value.coerceIn(0f, 1f) },
                                )
                            }
                        }
                    }
                } else {
                    when {
                        loadedBmp != null -> {
                            val targetW = targetRect.width.coerceAtLeast(1f)
                            val targetH = targetRect.height.coerceAtLeast(1f)
                            val targetCenterX = targetRect.left + targetW * 0.5f
                            val targetCenterY = targetRect.top + targetH * 0.5f
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            x = targetRect.left.roundToInt(),
                                            y = targetRect.top.roundToInt(),
                                        )
                                    }
                                    .size(
                                        width = with(density) { targetW.toDp() },
                                        height = with(density) { targetH.toDp() },
                                    )
                                    .graphicsLayer {
                                        val rawP = expandProgress.value
                                        val clampedP = rawP.coerceIn(0f, 1f)
                                        val tClose = if (isClosing) {
                                            (clampedP / closeStartProgress.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                                        } else {
                                            1f
                                        }
                                        val activeScale = if (isClosing) 1f + (closeStartScale - 1f) * tClose else scale
                                        val activeOffset = if (isClosing) closeStartOffset * tClose else offset
                                        val activeDismissY = if (isClosing) closeStartDismissY * tClose else dragDismissY
                                        val pullRatio = (abs(activeDismissY) / dismissRangePx).coerceIn(0f, 1f)
                                        val pullScale = if (activeDismissY != 0f) 1f - 0.14f * pullRatio else 1f
                                        val totalScale = activeScale * pullScale

                                        val curLeft = sourceRect.left + (targetRect.left - sourceRect.left) * rawP
                                        val curTop = sourceRect.top + (targetRect.top - sourceRect.top) * rawP
                                        val curRight = sourceRect.right + (targetRect.right - sourceRect.right) * rawP
                                        val curBottom = sourceRect.bottom + (targetRect.bottom - sourceRect.bottom) * rawP
                                        val curWidthPx = (curRight - curLeft).coerceAtLeast(1f)
                                        val curHeightPx = (curBottom - curTop).coerceAtLeast(1f)
                                        val curCenterX = (curLeft + curRight) * 0.5f
                                        val curCenterY = (curTop + curBottom) * 0.5f

                                        scaleX = (curWidthPx / targetW) * totalScale
                                        scaleY = (curHeightPx / targetH) * totalScale
                                        translationX = (curCenterX - targetCenterX) + activeOffset.x
                                        translationY = (curCenterY - targetCenterY) + activeOffset.y + activeDismissY
                                        if (clampedP < 0.995f) {
                                            clip = true
                                            shape = dynamicViewerShape
                                        } else {
                                            clip = false
                                        }
                                    },
                            ) {
                                Image(
                                    bitmap = loadedBmp,
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        !loadDone -> {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .graphicsLayer { alpha = expandProgress.value.coerceIn(0f, 1f) },
                            )
                        }
                        else -> {
                            Text(
                                text = "无法加载原图",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .graphicsLayer { alpha = expandProgress.value.coerceIn(0f, 1f) },
                            )
                        }
                    }
                }

                // Synchronized unscaled gallery card chrome overlay (`彩页` pill + 32dp bottom shadow):
                // smoothly dissolves out on Open and fades back in to 100% on Close so landing back into
                // GalleryWaterfallCard has ZERO badge flash, ZERO bottom-shadow pop, and ZERO corner snap!
                val initialGalleryItem = galleryImages.getOrNull(safeInitialGalleryIdx)
                if (isGalleryOrigin && loadedBmp != null && initialGalleryItem != null) {
                    val galleryCardShadowBrush = remember {
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.34f)),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .layout { measurable, _ ->
                                val rawP = expandProgress.value
                                val clampedP = rawP.coerceIn(0f, 1f)
                                val tClose = if (isClosing) {
                                    (clampedP / closeStartProgress.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                                } else {
                                    1f
                                }
                                val activeScale = if (isClosing) 1f + (closeStartScale - 1f) * tClose else scale
                                val activeOffset = if (isClosing) closeStartOffset * tClose else offset
                                val activeDismissY = if (isClosing) closeStartDismissY * tClose else dragDismissY
                                val pullRatio = (abs(activeDismissY) / dismissRangePx).coerceIn(0f, 1f)
                                val pullScale = if (activeDismissY != 0f) 1f - 0.14f * pullRatio else 1f
                                val totalScale = activeScale * pullScale

                                val curLeft = localSourceBox.left + (targetRect.left - localSourceBox.left) * rawP
                                val curTop = localSourceBox.top + (targetRect.top - localSourceBox.top) * rawP
                                val curRight = localSourceBox.right + (targetRect.right - localSourceBox.right) * rawP
                                val curBottom = localSourceBox.bottom + (targetRect.bottom - localSourceBox.bottom) * rawP
                                val curW = ((curRight - curLeft) * totalScale).roundToInt().coerceAtLeast(1)
                                val curH = ((curBottom - curTop) * totalScale).roundToInt().coerceAtLeast(1)
                                val centerX = (curLeft + curRight) * 0.5f + activeOffset.x
                                val centerY = (curTop + curBottom) * 0.5f + activeOffset.y + activeDismissY
                                val placeX = (centerX - curW * 0.5f).roundToInt()
                                val placeY = (centerY - curH * 0.5f).roundToInt()
                                val placeable = measurable.measure(Constraints.fixed(curW, curH))
                                layout(curW, curH) {
                                    placeable.place(placeX, placeY)
                                }
                            }
                            .graphicsLayer {
                                val clampedP = expandProgress.value.coerceIn(0f, 1f)
                                val rawT = (1f - (clampedP / 0.48f).coerceIn(0f, 1f))
                                val chromeAlpha = rawT * rawT * (3f - 2f * rawT)
                                alpha = chromeAlpha
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                val topCornerDp = 18.dp * (1f - clampedP)
                                clip = topCornerDp > 0.5.dp
                                shape = RoundedCornerShape(
                                    topStart = topCornerDp,
                                    topEnd = topCornerDp,
                                    bottomStart = 0.dp,
                                    bottomEnd = 0.dp,
                                )
                            },
                    ) {
                        if (initialGalleryItem.isColorPage) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.46f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = "彩页",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(32.dp)
                                .background(galleryCardShadowBrush),
                        )
                    }
                }
            }

            // Top gallery index + chapter pill (when browsing multi-image book gallery)
            if (isGalleryMode && controlsVisible) {
                val itemTitle = currentGalleryItem?.chapterTitle?.takeIf { it.isNotBlank() }
                val headerLabel = if (itemTitle != null) {
                    "${galleryPagerState.currentPage + 1} / ${galleryImages.size}  ·  $itemTitle"
                } else {
                    "${galleryPagerState.currentPage + 1} / ${galleryImages.size}"
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = safeTop + 10.dp, start = 24.dp, end = 24.dp)
                        .graphicsLayer { alpha = computeControlsAlpha() }
                        .ios27GlassSurface(
                            shape = CircleShape,
                            palette = palette,
                            style = style,
                            variant = Ios27GlassVariant.ReaderControl,
                            backdrop = viewerBackdrop,
                            isInteractive = false,
                            showContrastBorder = false,
                            darkPaperOverride = true,
                            showFingerHighlight = false,
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = headerLabel,
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }
            }

            if (controlsVisible && (loadedBmp != null || isGalleryMode)) {
                val useLiveVitroViewer = LocalSurfaceMaterialMode.current.usesOpticalRefraction && !LocalPowerSaveMode.current
                val saveInteraction = remember { MutableInteractionSource() }
                val saveGlassState = rememberSafeGlassEffectState(
                    interactionSource = saveInteraction,
                    active = useLiveVitroViewer && controlsInteractive,
                )
                val locateInteraction = remember { MutableInteractionSource() }
                val locateGlassState = rememberSafeGlassEffectState(
                    interactionSource = locateInteraction,
                    active = useLiveVitroViewer && controlsInteractive,
                )
                val canLocateInText = latestOnLocateInText != null && currentGalleryItem != null
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = (safeBottom - 6.dp).coerceAtLeast(0.dp))
                        .graphicsLayer { alpha = computeControlsAlpha() }
                        .then(
                            if (!LocalPowerSaveMode.current) {
                                Modifier.glassEffectContainer(spacing = 8.dp)
                            } else {
                                Modifier
                            },
                        )
                        .padding(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .then(
                                    if (!useLiveVitroViewer) {
                                        Modifier.glassPressable(
                                            onClick = {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                scopeSaveImage(scope, activeImageSrc, loadImageBytes, onSaveToGallery)
                                            },
                                            shape = RoundedCornerShape(24.dp),
                                            tier = GlassPressTier.CapsuleItem,
                                            enabled = controlsInteractive,
                                            haptic = null,
                                            isDarkSurface = true,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .ios27GlassSurface(
                                    shape = RoundedCornerShape(24.dp),
                                    palette = palette,
                                    style = style,
                                    variant = Ios27GlassVariant.ReaderControl,
                                    backdrop = viewerBackdrop,
                                    isInteractive = useLiveVitroViewer && controlsInteractive,
                                    state = if (useLiveVitroViewer) saveGlassState else null,
                                    interactionSource = if (useLiveVitroViewer) saveInteraction else null,
                                    showContrastBorder = false,
                                    darkPaperOverride = true,
                                    showFingerHighlight = false,
                                )
                                .then(
                                    if (useLiveVitroViewer) {
                                        Modifier.clickable(
                                            interactionSource = saveInteraction,
                                            indication = null,
                                            enabled = controlsInteractive,
                                        ) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            scopeSaveImage(scope, activeImageSrc, loadImageBytes, onSaveToGallery)
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SaveAlt,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = "保存原图到相册",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        if (canLocateInText && currentGalleryItem != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .then(
                                        if (!useLiveVitroViewer) {
                                            Modifier.glassPressable(
                                                onClick = {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                    latestOnLocateInText?.invoke(currentGalleryItem)
                                                },
                                                shape = RoundedCornerShape(24.dp),
                                                tier = GlassPressTier.CapsuleItem,
                                                enabled = controlsInteractive,
                                                haptic = null,
                                                isDarkSurface = true,
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .ios27GlassSurface(
                                        shape = RoundedCornerShape(24.dp),
                                        palette = palette,
                                        style = style,
                                        variant = Ios27GlassVariant.ReaderControl,
                                        backdrop = viewerBackdrop,
                                        isInteractive = useLiveVitroViewer && controlsInteractive,
                                        state = if (useLiveVitroViewer) locateGlassState else null,
                                        interactionSource = if (useLiveVitroViewer) locateInteraction else null,
                                        showContrastBorder = false,
                                        darkPaperOverride = true,
                                        showFingerHighlight = false,
                                    )
                                    .then(
                                        if (useLiveVitroViewer) {
                                            Modifier.clickable(
                                                interactionSource = locateInteraction,
                                                indication = null,
                                                enabled = controlsInteractive,
                                            ) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                latestOnLocateInText?.invoke(currentGalleryItem)
                                            }
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .padding(horizontal = 18.dp, vertical = 12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoStories,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(7.dp))
                                Text(
                                    text = "定位到原文",
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun scopeSaveImage(
    scope: CoroutineScope,
    imageSrc: String,
    loadImageBytes: suspend (String) -> ByteArray?,
    onSaveToGallery: (ByteArray, String) -> Unit,
) {
    val cleanSrc = imageSrc.substringBefore('?').substringBefore('#')
    val ext = cleanSrc.substringAfterLast('.', "jpg").lowercase().take(4).ifBlank { "jpg" }
    val cached = ReaderImageCache.getBytes(imageSrc)
    if (cached != null) {
        onSaveToGallery(cached, ext)
        return
    }
    scope.launch(Dispatchers.IO) {
        val loaded = loadImageBytes(imageSrc)
        if (loaded != null && loaded.isNotEmpty()) {
            ReaderImageCache.putBytes(imageSrc, loaded)
            withContext(Dispatchers.Main) {
                onSaveToGallery(loaded, ext)
            }
        }
    }
}
