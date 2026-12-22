package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.glass.resolveAppleSolidAccentFill
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.floatingScrollEdgeBlurFade
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.state.FolderScanCandidate
import com.squartor.reader.ui.state.FolderScanPreviewState
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.LocalGlassSurfaceDark
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

internal enum class FolderCoverVisualState {
    Loading,
    Ready,
    NoCover,
}

internal fun resolveFolderCoverVisualState(
    isEpub: Boolean,
    hasBitmap: Boolean,
    hasAttemptedDecode: Boolean,
): FolderCoverVisualState = when {
    hasBitmap -> FolderCoverVisualState.Ready
    !isEpub -> FolderCoverVisualState.NoCover
    hasAttemptedDecode -> FolderCoverVisualState.NoCover
    else -> FolderCoverVisualState.Loading
}

/**
 * Bounded-concurrency + in-memory LRU cover thumbnail cache for [FolderImportSelectionModal].
 * Prevents 15+ simultaneous ZIP/SAF decodes from saturating CPU/IO during the spring morph and
 * makes revisiting the same folder or scrolling tiles back into view instantaneous (zero flicker).
 */
internal object FolderScanCoverCache {
    // Byte-budgeted 24 MB LRU (replaces unbounded 120-entry count cap) with graded trimMemory.
    private const val MAX_CACHE_KB = 24 * 1024
    private val bitmapCache = object : LruCache<String, ImageBitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt().coerceAtLeast(1)
    }
    private val missingCoverIds = HashSet<String>()
    val decodeSemaphore: Semaphore = Semaphore(permits = 3)

    @Synchronized
    fun get(id: String): ImageBitmap? = bitmapCache.get(id)

    @Synchronized
    fun isKnownMissing(id: String): Boolean = missingCoverIds.contains(id)

    @Synchronized
    fun cachedKb(): Int = bitmapCache.size()

    @Synchronized
    fun put(id: String, bitmap: ImageBitmap?) {
        if (bitmap != null) {
            missingCoverIds.remove(id)
            bitmapCache.put(id, bitmap)
        } else {
            missingCoverIds.add(id)
        }
    }

    @Synchronized
    fun trimMemory(level: Int) {
        if (level < 10) return
        when {
            level >= 40 -> {
                bitmapCache.evictAll()
                missingCoverIds.clear()
            }
            level >= 20 -> bitmapCache.trimToSize(8 * 1024)
            level >= 15 -> bitmapCache.trimToSize(6 * 1024)
            else -> bitmapCache.trimToSize(12 * 1024)
        }
    }
}

private class FolderModalGeometry {
    var layoutW: Float = 1f
    var layoutH: Float = 1f
    var startW: Float = 1f
    var startH: Float = 1f
    var startCenterX: Float = 0f
    var startCenterY: Float = 0f
    var startCornerPx: Float = 0f
    var endW: Float = 1f
    var endH: Float = 1f
    var endCenterX: Float = 0f
    var endCenterY: Float = 0f
    var endCornerPx: Float = 0f

    var curLeft: Float = 0f
    var curTop: Float = 0f
    var curW: Float = 1f
    var curH: Float = 1f
    var curCenterX: Float = 0f
    var curCenterY: Float = 0f
    var curCornerPx: Float = 0f
    var boundsT: Float = 0f
}

/**
 * Zero-allocation hardware outline clip shape for the constant-size `(endW, endH)` glass/content
 * layer: clips smoothly to the live centered `(curW, curH, curCornerPx)` morphing bubble without
 * ever re-measuring or reallocating the underlying `GraphicsLayer` FBO.
 */
private class FolderModalDynamicClipShape(
    private val geom: FolderModalGeometry,
    private val updateGeom: () -> Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        updateGeom()
        val effW = geom.curW.coerceIn(1f, size.width.coerceAtLeast(1f))
        val effH = geom.curH.coerceIn(1f, size.height.coerceAtLeast(1f))
        val left = (size.width - effW) * 0.5f
        val top = (size.height - effH) * 0.5f
        val maxR = (minOf(effW, effH) * 0.5f).coerceAtLeast(0f)
        val r = geom.curCornerPx.coerceIn(0f, maxR)
        return Outline.Rounded(
            RoundRect(
                left = left,
                top = top,
                right = left + effW,
                bottom = top + effH,
                cornerRadius = CornerRadius(r, r),
            ),
        )
    }
}

/**
 * Centered tall Liquid Glass folder-scan import selection sheet (#2).
 * Uses constant-size GPU clip/translation morphing (0 per-frame relayout, 0 FBO resize) +
 * shared pre-blurred backdrop + close-phase content freeze + bounded-concurrency smooth fade-in
 * cover loading for 144/185Hz smoothness with zero cover pop-in flash.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FolderImportSelectionModal(
    previewState: FolderScanPreviewState?,
    existingBooks: List<BookEntry>,
    anchorBoundsInRoot: Rect?,
    palette: AppPalette,
    style: ReadingStyle,
    backdrop: GlassSceneBackdrop?,
    onPresentingChanged: (Boolean) -> Unit,
    onOrbVisibilityChanged: (Float) -> Unit = {},
    onDismiss: () -> Unit,
    onConfirmImport: (List<FolderScanCandidate>) -> Unit,
) {
    val targetOpen = previewState != null
    val expandedState = remember { MutableTransitionState(false) }
    expandedState.targetState = targetOpen

    val transition = rememberTransition(expandedState, label = "folderImportModal")
    val rawWidthTState = transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.78f, stiffness = 380f, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = 0.92f, stiffness = 500f, visibilityThreshold = 0.001f)
            }
        },
        label = "folderImportWidthT",
    ) { expanded -> if (expanded) 1f else 0f }

    val rawHeightTState = transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.80f, stiffness = 300f, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = 0.94f, stiffness = 420f, visibilityThreshold = 0.001f)
            }
        },
        label = "folderImportHeightT",
    ) { expanded -> if (expanded) 1f else 0f }

    val centerTState = transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.78f, stiffness = 540f, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = 0.94f, stiffness = 480f, visibilityThreshold = 0.001f)
            }
        },
        label = "folderImportCenterT",
    ) { expanded -> if (expanded) 1f else 0f }

    fun readBoundsT(): Float =
        ((rawWidthTState.value.coerceIn(0f, 1f) + rawHeightTState.value.coerceIn(0f, 1f)) * 0.5f).coerceIn(0f, 1f)

    fun readCollapseMetric(): Float =
        maxOf(readBoundsT(), centerTState.value.coerceIn(0f, 1f))

    fun readOrbReveal(presenting: Boolean, openTarget: Boolean): Float = when {
        !presenting -> 1f
        openTarget -> 0f
        else -> {
            val raw = ((0.26f - readCollapseMetric()) / 0.24f).coerceIn(0f, 1f)
            raw * raw * (3f - 2f * raw)
        }
    }

    val isSettledClosed by remember(targetOpen, transition) {
        derivedStateOf {
            !targetOpen &&
                !transition.targetState &&
                !transition.currentState &&
                !transition.isRunning &&
                readCollapseMetric() <= 0.004f
        }
    }

    val lastPreviewRef = remember { arrayOfNulls<FolderScanPreviewState>(1) }
    if (previewState != null) {
        lastPreviewRef[0] = previewState
    } else if (isSettledClosed) {
        lastPreviewRef[0] = null
    }
    val activePreview = previewState ?: lastPreviewRef[0]

    val isPresenting = targetOpen || (!isSettledClosed && activePreview != null)
    LaunchedEffect(isPresenting) {
        onPresentingChanged(isPresenting)
        if (!isPresenting) {
            onOrbVisibilityChanged(1f)
        }
    }

    LaunchedEffect(isPresenting, targetOpen) {
        if (!isPresenting) return@LaunchedEffect
        snapshotFlow { readOrbReveal(presenting = true, openTarget = targetOpen) }
            .distinctUntilChanged()
            .collect { reveal ->
                onOrbVisibilityChanged(reveal)
            }
    }

    if (!isPresenting || activePreview == null) return

    BackHandler(enabled = targetOpen) {
        onDismiss()
    }

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isDark = !palette.isLight

    // Retain existing shelf titles to pre-check newly discovered books
    val existingTitlesLower = remember(existingBooks) {
        existingBooks.map { cleanBookTitle(it.title).lowercase() }.toHashSet()
    }
    val selectedIds = remember(activePreview.folderName) {
        mutableStateMapOf<String, Boolean>()
    }
    val initializedScanRef = remember(activePreview.folderName) { booleanArrayOf(false) }

    // Async cover thumbnail cache for scanned folder candidates (seeded from process LRU cache)
    val coverBitmaps = remember(activePreview.folderName) {
        mutableStateMapOf<String, ImageBitmap?>()
    }
    val coverAttempted = remember(activePreview.folderName) {
        mutableStateMapOf<String, Boolean>()
    }
    val preCachedCoverIds = remember(activePreview.folderName) {
        HashSet<String>()
    }

    LaunchedEffect(activePreview.folderName, activePreview.isScanning, activePreview.candidates.size) {
        if (!activePreview.isScanning && !initializedScanRef[0]) {
            initializedScanRef[0] = true
            selectedIds.clear()
            for (cand in activePreview.candidates) {
                val alreadyOnShelf = existingTitlesLower.contains(cand.displayTitle.lowercase())
                selectedIds[cand.id] = !alreadyOnShelf
                val cached = FolderScanCoverCache.get(cand.id)
                if (cached != null) {
                    preCachedCoverIds.add(cand.id)
                    coverBitmaps[cand.id] = cached
                    coverAttempted[cand.id] = true
                } else if (FolderScanCoverCache.isKnownMissing(cand.id)) {
                    coverAttempted[cand.id] = true
                }
            }
        }
    }

    // Stagger LazyVerticalGrid mount by 2 frames off Frame 0 while content alpha is still 0,
    // eliminating the Frame-0 composition/measure hitch on open (same 185Hz strategy as SeriesModal).
    var gridContentMounted by remember(activePreview.folderName) { mutableStateOf(false) }
    LaunchedEffect(activePreview.folderName, targetOpen) {
        if (targetOpen && !gridContentMounted) {
            withFrameNanos { }
            withFrameNanos { }
            gridContentMounted = true
        }
    }

    val selectedCount = activePreview.candidates.count { selectedIds[it.id] == true }
    val allSelected = activePreview.candidates.isNotEmpty() && selectedCount == activePreview.candidates.size

    val scrimAlphaState = animateFloatAsState(
        targetValue = if (targetOpen) (if (isDark) 0.42f else 0.18f) else 0f,
        animationSpec = tween(durationMillis = if (targetOpen) 220 else 180),
        label = "folderImportScrim",
    )

    val sheetTint = remember(palette.isLight, style.glassBlurLevel) {
        val blur = style.glassBlurLevel.coerceIn(0f, 1f)
        if (isDark) {
            Color(0xFF1A1B24).copy(alpha = (0.74f + blur * 0.16f).coerceIn(0.72f, 0.92f))
        } else {
            Color(0xFFF6F7FB).copy(alpha = (0.76f + blur * 0.16f).coerceIn(0.74f, 0.94f))
        }
    }

    val dockOrbTint = remember(palette.isLight, style.glassBlurLevel) {
        val blur = style.glassBlurLevel.coerceIn(0f, 1f)
        if (!isDark) {
            Color(0xFFECEDF3).copy(alpha = (0.64f + blur * 0.28f).coerceIn(0.62f, 0.94f))
        } else {
            Color(0xFF2B2D38).copy(alpha = (0.04f + blur * 0.42f).coerceIn(0.04f, 0.54f))
        }
    }

    fun readCollapseFadeAlpha(): Float = if (targetOpen) {
        (readBoundsT() / 0.12f).coerceIn(0f, 1f)
    } else {
        (1f - readOrbReveal(presenting = true, openTarget = false)).coerceIn(0f, 1f)
    }

    fun readContentAlpha(): Float {
        val b = readBoundsT()
        return if (targetOpen) {
            ((b - 0.14f) / 0.30f).coerceIn(0f, 1f)
        } else {
            ((b - 0.46f) / 0.34f).coerceIn(0f, 1f)
        }
    }

    fun readAnchorPlusAlpha(): Float {
        val b = readBoundsT()
        return if (targetOpen) {
            (1f - ((b - 0.04f).coerceAtLeast(0f) / 0.18f)).coerceIn(0f, 1f)
        } else {
            val fadeInRaw = ((0.48f - b) / 0.24f).coerceIn(0f, 1f)
            val fadeIn = fadeInRaw * fadeInRaw * (3f - 2f * fadeInRaw)
            fadeIn * readCollapseFadeAlpha()
        }
    }

    val isModalSettled by remember(targetOpen) {
        derivedStateOf { targetOpen && readBoundsT() >= 0.96f }
    }
    // Defer heavy EPUB ZIP/SAF cover decoding until the open spring has mostly expanded so
    // CPU/IO never contends with the 144/185Hz spring animation; immediately pause on dismiss.
    val allowCoverDecode by remember(targetOpen) {
        derivedStateOf { targetOpen && readBoundsT() >= 0.72f }
    }

    val textPrimary = if (isDark) Color(0xFFF5F5F7) else Color(0xFF1D1D1F)
    val textMuted = if (isDark) Color(0xFFAEAEB6) else Color(0xFF5C5C64)
    val accentColor = resolveAppleCrispAccentInk(palette, isDark)
    val solidAccentFill = resolveAppleSolidAccentFill(palette, isDark)
    val flatPillBg = if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)

    val sheetGeom = remember { FolderModalGeometry() }
    val ensureGeomUpdated: () -> Float = remember(sheetGeom, rawWidthTState, rawHeightTState, centerTState) {
        {
            val rawW = rawWidthTState.value
            val rawH = rawHeightTState.value
            val cT = centerTState.value
            val bT = ((rawW.coerceIn(0f, 1f) + rawH.coerceIn(0f, 1f)) * 0.5f).coerceIn(0f, 1f)
            val curW = (sheetGeom.startW + (sheetGeom.endW - sheetGeom.startW) * rawW).coerceAtLeast(16f)
            val curH = (sheetGeom.startH + (sheetGeom.endH - sheetGeom.startH) * rawH).coerceAtLeast(16f)
            val centerX = sheetGeom.startCenterX + (sheetGeom.endCenterX - sheetGeom.startCenterX) * cT
            val centerY = sheetGeom.startCenterY + (sheetGeom.endCenterY - sheetGeom.startCenterY) * cT
            val curCornerPx = sheetGeom.startCornerPx + (sheetGeom.endCornerPx - sheetGeom.startCornerPx) * bT
            sheetGeom.curW = curW
            sheetGeom.curH = curH
            sheetGeom.curCenterX = centerX
            sheetGeom.curCenterY = centerY
            sheetGeom.curLeft = centerX - curW * 0.5f
            sheetGeom.curTop = centerY - curH * 0.5f
            sheetGeom.curCornerPx = curCornerPx
            sheetGeom.boundsT = bT
            bT
        }
    }
    val stableSheetShape = remember { RoundedCornerShape(28.dp) }
    val dynamicClipShape = remember(sheetGeom, ensureGeomUpdated) {
        FolderModalDynamicClipShape(sheetGeom, ensureGeomUpdated)
    }
    val shadowMaxSpreadPx = with(density) { 26.dp.toPx() }
    val scrimInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }
    val safeTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val safeBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    val isolatedBackdrop = rememberIsolatedVitroBackdrop(backdrop)
    val overlayCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val backdropSampleRectProvider = remember(sheetGeom, ensureGeomUpdated, overlayCoordsRef) {
        { bCoords: LayoutCoordinates ->
            ensureGeomUpdated()
            val overlayCoords = overlayCoordsRef[0]
            val overlayInBackdrop = if (overlayCoords != null && overlayCoords.isAttached && bCoords.isAttached) {
                runCatching { bCoords.localPositionOf(overlayCoords, Offset.Zero) }.getOrNull() ?: Offset.Zero
            } else {
                Offset.Zero
            }
            val w = sheetGeom.endW.coerceAtLeast(1f)
            val h = sheetGeom.endH.coerceAtLeast(1f)
            val left = overlayInBackdrop.x + sheetGeom.curCenterX - w * 0.5f
            val top = overlayInBackdrop.y + sheetGeom.curCenterY - h * 0.5f
            Rect(left = left, top = top, right = left + w, bottom = top + h)
        }
    }

    // Freeze the sheet's full content (Header + 3-col Grid + Footer) into ONE Offscreen texture
    // on the first frame of dismissal so the shrink-to-orb spring never re-rasterizes 15+ covers/texts!
    val closeContentFreezeLayer = rememberGraphicsLayer()
    val closeContentFreezeState = remember {
        object {
            var recorded = false
            var size = IntSize.Zero
            fun release() {
                if (recorded) {
                    recorded = false
                    size = IntSize.Zero
                    closeContentFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }
            }
        }
    }
    DisposableEffect(closeContentFreezeLayer) {
        onDispose { closeContentFreezeState.release() }
    }
    if (targetOpen && closeContentFreezeState.recorded) {
        closeContentFreezeState.release()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(45f),
    ) {
        val targetWidthDp = minOf(372.dp, (maxWidth - 28.dp).coerceAtLeast(280.dp))
        val targetHeightDp = (maxHeight * 0.74f)
            .coerceIn(440.dp, 680.dp)
            .coerceAtMost((maxHeight - safeTop - safeBottom - 36.dp).coerceAtLeast(360.dp))

        // Fullscreen scrim (draw-phase read only -> zero recomposition)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val a = scrimAlphaState.value
                    if (a > 0.001f) {
                        drawRect(Color.Black.copy(alpha = a))
                    }
                }
                .clickable(
                    enabled = targetOpen,
                    interactionSource = scrimInteraction,
                    indication = null,
                ) { onDismiss() },
        )

        Layout(
            modifier = Modifier
                .fillMaxSize()
                .onPlaced { coords -> overlayCoordsRef[0] = coords },
            content = {
                // [0] Pre-baked hollow 9-patch GPU outer drop shadow (zero RenderThread SkShadowTessellator miss)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val b = ensureGeomUpdated()
                            val fade = readCollapseFadeAlpha()
                            val shadowAlpha = (if (isDark) 0.28f else 0.12f) * b * fade
                            if (shadowAlpha > 0.002f && sheetGeom.curW > 2f && sheetGeom.curH > 2f) {
                                PrebakedOuterShadow.draw(
                                    scope = this,
                                    left = sheetGeom.curLeft,
                                    top = sheetGeom.curTop,
                                    width = sheetGeom.curW,
                                    height = sheetGeom.curH,
                                    spreadPx = shadowMaxSpreadPx * b,
                                    tint = Color.Black,
                                    alpha = shadowAlpha,
                                    cornerRadiusPx = sheetGeom.curCornerPx,
                                )
                            }
                        },
                )

                // [1] Constant-size Liquid Glass sheet measured ONCE at (endW, endH) and morphed purely
                //     in GPU graphicsLayer (translation + hardware dynamic rounded-rect clip) with live
                //     `backdropSampleRectProvider` — ZERO relayouts & ZERO FBO reallocations across all frames!
                Box(
                    modifier = Modifier
                        .drawBehind {
                            syncVitroBackdropCoordinates(
                                from = backdrop,
                                to = isolatedBackdrop,
                            )
                        }
                        .graphicsLayer {
                            val b = ensureGeomUpdated()
                            alpha = readCollapseFadeAlpha()
                            translationX = sheetGeom.curCenterX - sheetGeom.endCenterX
                            translationY = sheetGeom.curCenterY - sheetGeom.endCenterY
                            clip = true
                            val isFull = b >= 0.995f &&
                                sheetGeom.curW >= sheetGeom.endW - 0.5f &&
                                sheetGeom.curH >= sheetGeom.endH - 0.5f
                            shape = if (isFull) stableSheetShape else dynamicClipShape
                        }
                        .ios27GlassSurface(
                            shape = stableSheetShape,
                            palette = palette,
                            style = style,
                            variant = Ios27GlassVariant.ReaderSheet,
                            backdrop = isolatedBackdrop,
                            tintOverride = sheetTint,
                            showContrastBorder = false,
                            darkPaperOverride = isDark,
                            shadowScale = 0f,
                            isHidden = false,
                            showFingerHighlight = false,
                            backdropSampleRectProvider = backdropSampleRectProvider,
                        )
                        .drawWithContent {
                            drawContent()
                            val b = ensureGeomUpdated()
                            val dockBlend = (1f - (b / 0.35f)).coerceIn(0f, 1f)
                            if (dockBlend > 0.004f) {
                                val effW = sheetGeom.curW.coerceIn(1f, size.width.coerceAtLeast(1f))
                                val effH = sheetGeom.curH.coerceIn(1f, size.height.coerceAtLeast(1f))
                                val left = (size.width - effW) * 0.5f
                                val top = (size.height - effH) * 0.5f
                                val r = sheetGeom.curCornerPx.coerceIn(0f, minOf(effW, effH) * 0.5f)
                                drawRoundRect(
                                    color = dockOrbTint.copy(alpha = (dockOrbTint.alpha * dockBlend * 0.45f).coerceIn(0f, 0.5f)),
                                    topLeft = Offset(left, top),
                                    size = Size(effW, effH),
                                    cornerRadius = CornerRadius(r, r),
                                )
                            }
                        }
                        .clickable(
                            enabled = targetOpen,
                            interactionSource = cardInteraction,
                            indication = null,
                        ) {},
                )

                // [2] Constant-size selection sheet content: hardware-clipped in graphicsLayer,
                //     automatically frozen into one Offscreen texture during shrink-to-orb dismissal.
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            val b = ensureGeomUpdated()
                            val nearOneScale = 0.86f + 0.14f * b
                            alpha = readContentAlpha()
                            translationX = sheetGeom.curCenterX - sheetGeom.endCenterX
                            translationY = sheetGeom.curCenterY - sheetGeom.endCenterY
                            scaleX = nearOneScale
                            scaleY = nearOneScale
                            transformOrigin = TransformOrigin.Center
                            clip = true
                            val isFull = b >= 0.995f &&
                                sheetGeom.curW >= sheetGeom.endW - 0.5f &&
                                sheetGeom.curH >= sheetGeom.endH - 0.5f
                            shape = if (isFull) stableSheetShape else dynamicClipShape
                        }
                        .drawWithContent {
                            val a = readContentAlpha()
                            if (a <= 0.004f) return@drawWithContent
                            if (!targetOpen) {
                                val wPx = size.width.roundToInt()
                                val hPx = size.height.roundToInt()
                                if (wPx > 1 && hPx > 1) {
                                    val sz = IntSize(wPx, hPx)
                                    if (!closeContentFreezeState.recorded || closeContentFreezeState.size != sz) {
                                        closeContentFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                        closeContentFreezeLayer.record(size = sz) {
                                            this@drawWithContent.drawContent()
                                        }
                                        closeContentFreezeState.recorded = true
                                        closeContentFreezeState.size = sz
                                    }
                                    drawLayer(closeContentFreezeLayer)
                                    return@drawWithContent
                                }
                            }
                            drawContent()
                        },
                ) {
                    CompositionLocalProvider(
                        LocalVitroBackdrop provides null,
                        LocalKyantBackdrop provides null,
                        LocalGlassSurfaceDark provides isDark,
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            // Layer 0: Full-bleed 3-column Cover Gallery Grid (#2) scrolling smoothly under header & bottom CTAs
                            when {
                                activePreview.isScanning -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp, vertical = 76.dp),
                                    ) {
                                        LiquidGlassActivityIndicator(
                                            color = accentColor,
                                            modifier = Modifier.size(30.dp),
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "正在扫描文件夹内电子书…",
                                            color = textMuted,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                                activePreview.candidates.isEmpty() -> {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp, vertical = 76.dp),
                                    ) {
                                        Text(
                                            text = "该文件夹下未找到可导入的 EPUB / PDF / CBZ / MOBI / TXT 书籍",
                                            color = textMuted,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                                gridContentMounted -> {
                                    val gridState = rememberLazyGridState()
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(3),
                                        state = gridState,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp),
                                        contentPadding = PaddingValues(
                                            start = 16.dp,
                                            end = 16.dp,
                                            top = 74.dp,
                                            bottom = 78.dp,
                                        ),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .floatingScrollEdgeBlurFade(
                                                enableTop = gridState.canScrollBackward,
                                                topFadeStart = 10.dp,
                                                topFadeEnd = 74.dp,
                                                enableBottom = gridState.canScrollForward,
                                                bottomFadeSpan = 78.dp,
                                                bottomFadeInset = 10.dp,
                                                maxBlur = 9.dp,
                                                enabled = isModalSettled,
                                            ),
                                    ) {
                                        items(
                                            items = activePreview.candidates,
                                            key = { it.id },
                                        ) { cand ->
                                            val isEpub = cand.format.equals("epub", ignoreCase = true)
                                            LaunchedEffect(cand.id, allowCoverDecode) {
                                                if (!isEpub || !allowCoverDecode) return@LaunchedEffect
                                                if (coverAttempted[cand.id] == true) return@LaunchedEffect
                                                val cached = FolderScanCoverCache.get(cand.id)
                                                if (cached != null) {
                                                    coverBitmaps[cand.id] = cached
                                                    coverAttempted[cand.id] = true
                                                    return@LaunchedEffect
                                                }
                                                if (FolderScanCoverCache.isKnownMissing(cand.id)) {
                                                    coverAttempted[cand.id] = true
                                                    return@LaunchedEffect
                                                }
                                                val decoded = FolderScanCoverCache.decodeSemaphore.withPermit {
                                                    withContext(Dispatchers.IO) {
                                                        decodeCandidateCoverBitmap(
                                                            context = context,
                                                            localPath = cand.localPath,
                                                            documentUri = cand.documentUri,
                                                        )
                                                    }
                                                }
                                                FolderScanCoverCache.put(cand.id, decoded)
                                                coverBitmaps[cand.id] = decoded
                                                coverAttempted[cand.id] = true
                                            }
                                            val bitmap = coverBitmaps[cand.id] ?: FolderScanCoverCache.get(cand.id)
                                            val visualState = resolveFolderCoverVisualState(
                                                isEpub = isEpub,
                                                hasBitmap = bitmap != null,
                                                hasAttemptedDecode = coverAttempted[cand.id] == true ||
                                                    FolderScanCoverCache.isKnownMissing(cand.id),
                                            )
                                            FolderImportCoverGridTile(
                                                cand = cand,
                                                coverBitmap = bitmap,
                                                coverVisualState = visualState,
                                                animateCoverReveal = !preCachedCoverIds.contains(cand.id),
                                                isChecked = selectedIds[cand.id] == true,
                                                alreadyOnShelf = existingTitlesLower.contains(cand.displayTitle.lowercase()),
                                                isDark = isDark,
                                                textPrimary = textPrimary,
                                                textMuted = textMuted,
                                                accentColor = solidAccentFill,
                                                onToggle = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedIds[cand.id] = !(selectedIds[cand.id] == true)
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            // Layer 1: Floating Plan A Header
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(flatPillBg),
                                ) {
                                    Icon(
                                        imageVector = SquartorIcons.CreateNewFolder,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activePreview.folderName,
                                        color = textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (activePreview.isScanning) {
                                            "正在扫描文件夹…"
                                        } else {
                                            "共 ${activePreview.candidates.size} 本 · 已选 $selectedCount 本"
                                        },
                                        color = textMuted,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        style = TextStyle(
                                            fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                            fontFeatureSettings = "tnum",
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        ),
                                    )
                                }
                                if (!activePreview.isScanning && activePreview.candidates.isNotEmpty()) {
                                    Text(
                                        text = if (allSelected) "取消全选" else "全选",
                                        color = accentColor,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val targetChecked = !allSelected
                                                for (cand in activePreview.candidates) {
                                                    selectedIds[cand.id] = targetChecked
                                                }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(flatPillBg)
                                        .clickable { onDismiss() },
                                ) {
                                    Icon(
                                        imageVector = SquartorIcons.Close,
                                        contentDescription = "关闭",
                                        tint = textPrimary.copy(alpha = 0.88f),
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }

                            // Layer 2: Floating Bottom Action Bar
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(CircleShape)
                                        .background(flatPillBg)
                                        .clickable { onDismiss() },
                                ) {
                                    Text(
                                        text = "取消",
                                        color = textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                val canConfirm = !activePreview.isScanning && selectedCount > 0
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1.45f)
                                        .height(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (canConfirm) solidAccentFill else flatPillBg,
                                        )
                                        .clickable(enabled = canConfirm) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            val chosen = activePreview.candidates.filter { selectedIds[it.id] == true }
                                            onConfirmImport(chosen)
                                        },
                                ) {
                                    Text(
                                        text = if (selectedCount > 0) "导入所选 ($selectedCount)" else "请选择书籍",
                                        color = if (canConfirm) Color.White else textPrimary.copy(alpha = 0.36f),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }

                // [3] Origin `+` glyph handing smoothly back to the Dock `+` orb on collapse
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.graphicsLayer {
                        ensureGeomUpdated()
                        translationX = sheetGeom.curCenterX - sheetGeom.startCenterX
                        translationY = sheetGeom.curCenterY - sheetGeom.startCenterY
                        val a = readAnchorPlusAlpha()
                        alpha = a
                        val s = if (targetOpen) 1f + 0.12f * (1f - a) else 0.92f + 0.08f * a
                        scaleX = s
                        scaleY = s
                    },
                ) {
                    Icon(
                        imageVector = SquartorIcons.Add,
                        contentDescription = null,
                        tint = textPrimary,
                        modifier = Modifier.size(23.dp),
                    )
                }
            },
        ) { measurables, constraints ->
            // Measure & place ALL 4 children at constant target dimensions ONCE — animation state is
            // read strictly in GPU graphicsLayer / draw phases (0 relayouts across all 144/185Hz frames!).
            val layoutW = constraints.maxWidth.coerceAtLeast(1)
            val layoutH = constraints.maxHeight.coerceAtLeast(1)
            val endW = with(density) { targetWidthDp.toPx() }.coerceAtMost(layoutW - 20f).coerceAtLeast(1f)
            val endH = with(density) { targetHeightDp.toPx() }.coerceAtMost(layoutH - 40f).coerceAtLeast(1f)
            val endCenterX = layoutW * 0.5f
            val endCenterY = layoutH * 0.5f

            val orbPx = with(density) { 58.dp.toPx() }
            val startW = anchorBoundsInRoot?.width?.coerceAtLeast(24f) ?: orbPx
            val startH = anchorBoundsInRoot?.height?.coerceAtLeast(24f) ?: orbPx
            val startCenterX = anchorBoundsInRoot?.center?.x ?: (layoutW - with(density) { 49.dp.toPx() })
            val startCenterY = anchorBoundsInRoot?.center?.y ?: (layoutH - with(density) { 58.dp.toPx() })

            sheetGeom.layoutW = layoutW.toFloat()
            sheetGeom.layoutH = layoutH.toFloat()
            sheetGeom.startW = startW
            sheetGeom.startH = startH
            sheetGeom.startCenterX = startCenterX
            sheetGeom.startCenterY = startCenterY
            sheetGeom.startCornerPx = minOf(startW, startH) * 0.5f
            sheetGeom.endW = endW
            sheetGeom.endH = endH
            sheetGeom.endCenterX = endCenterX
            sheetGeom.endCenterY = endCenterY
            sheetGeom.endCornerPx = with(density) { 28.dp.toPx() }

            val fixedEndW = endW.roundToInt().coerceAtLeast(1)
            val fixedEndH = endH.roundToInt().coerceAtLeast(1)
            val fixedStartW = startW.roundToInt().coerceAtLeast(1)
            val fixedStartH = startH.roundToInt().coerceAtLeast(1)

            val shadowPlaceable = measurables[0].measure(Constraints.fixed(layoutW, layoutH))
            val glassPlaceable = measurables[1].measure(Constraints.fixed(fixedEndW, fixedEndH))
            val contentPlaceable = measurables[2].measure(Constraints.fixed(fixedEndW, fixedEndH))
            val iconPlaceable = measurables.getOrNull(3)?.measure(Constraints.fixed(fixedStartW, fixedStartH))

            val centeredLeft = (endCenterX - endW * 0.5f).roundToInt()
            val centeredTop = (endCenterY - endH * 0.5f).roundToInt()
            val orbLeft = (startCenterX - startW * 0.5f).roundToInt()
            val orbTop = (startCenterY - startH * 0.5f).roundToInt()

            layout(layoutW, layoutH) {
                shadowPlaceable.placeRelative(0, 0)
                glassPlaceable.placeRelative(centeredLeft, centeredTop)
                contentPlaceable.placeRelative(centeredLeft, centeredTop)
                iconPlaceable?.placeRelative(orbLeft, orbTop)
            }
        }
    }
}

@Composable
private fun FolderImportCoverGridTile(
    cand: FolderScanCandidate,
    coverBitmap: ImageBitmap?,
    coverVisualState: FolderCoverVisualState,
    animateCoverReveal: Boolean,
    isChecked: Boolean,
    alreadyOnShelf: Boolean,
    isDark: Boolean,
    textPrimary: Color,
    textMuted: Color,
    accentColor: Color,
    onToggle: () -> Unit,
) {
    val coverShape = RoundedCornerShape(10.dp)
    val interaction = remember { MutableInteractionSource() }
    val rimColor by animateColorAsState(
        targetValue = when {
            isChecked -> accentColor.copy(alpha = 0.92f)
            isDark -> Color.White.copy(alpha = 0.14f)
            else -> Color.Black.copy(alpha = 0.09f)
        },
        animationSpec = tween(durationMillis = 160),
        label = "folderTileRim",
    )
    val badgeFill by animateColorAsState(
        targetValue = if (isChecked) accentColor else Color.Black.copy(alpha = 0.30f),
        animationSpec = tween(durationMillis = 160),
        label = "folderTileBadge",
    )
    val formatLabel = remember(cand.format) { cand.format.uppercase() }
    val sizeLabel = remember(cand.sizeBytes) { formatCandidateFileSize(cand.sizeBytes) }
    val skeletonBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(listOf(Color(0xFF282B36), Color(0xFF1E2029)))
        } else {
            Brush.verticalGradient(listOf(Color(0xFFF1F2F7), Color(0xFFE4E6F0)))
        }
    }

    // Smooth GPU-only crossfade (0f -> 1f) when an async EPUB cover finishes decoding,
    // avoiding the harsh 1-frame snap ("闪现") from placeholder to full-opacity artwork.
    val coverRevealAlpha = remember(cand.id) {
        Animatable(if (coverBitmap != null && !animateCoverReveal) 1f else 0f)
    }
    LaunchedEffect(cand.id, coverBitmap != null) {
        if (coverBitmap != null) {
            if (!animateCoverReveal || coverRevealAlpha.value >= 0.99f) {
                coverRevealAlpha.snapTo(1f)
            } else {
                coverRevealAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                )
            }
        }
    }

    // Gentle fade-in for coverless fallback if an EPUB completes decoding with no cover image
    val noCoverFallbackAlpha = remember(cand.id) {
        Animatable(if (coverVisualState == FolderCoverVisualState.NoCover && !cand.format.equals("epub", ignoreCase = true)) 1f else 0f)
    }
    LaunchedEffect(cand.id, coverVisualState) {
        if (coverVisualState == FolderCoverVisualState.NoCover) {
            if (noCoverFallbackAlpha.value >= 0.99f) {
                noCoverFallbackAlpha.snapTo(1f)
            } else {
                noCoverFallbackAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onToggle,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.71f)
                .clip(coverShape)
                .background(skeletonBrush)
                .border(
                    width = if (isChecked) 1.6.dp else 0.55.dp,
                    color = rimColor,
                    shape = coverShape,
                ),
        ) {
            // Calm placeholder base always sits underneath so cover crossfade never flashes blank.
            if (coverVisualState == FolderCoverVisualState.NoCover) {
                // Minimal typographic fallback strictly for TXT or confirmed coverless EPUBs
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = noCoverFallbackAlpha.value },
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width(4.dp)
                            .fillMaxHeight()
                            .background(accentColor.copy(alpha = 0.62f)),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 10.dp, end = 8.dp, top = 34.dp, bottom = 8.dp),
                    ) {
                        Text(
                            text = cand.displayTitle,
                            color = textPrimary,
                            fontSize = 11.5.sp,
                            lineHeight = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (coverBitmap != null) {
                Image(
                    bitmap = coverBitmap,
                    contentDescription = cand.displayTitle,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = coverRevealAlpha.value },
                )
            }

            // Subtle top-right circular selection badge
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(badgeFill)
                    .border(
                        width = if (isChecked) 0.dp else 1.2.dp,
                        color = if (isChecked) Color.Transparent else Color.White.copy(alpha = 0.78f),
                        shape = CircleShape,
                    ),
            ) {
                if (isChecked) {
                    Icon(
                        imageVector = SquartorIcons.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.5.dp),
                    )
                }
            }

            if (alreadyOnShelf) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.56f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "已在书架",
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = cand.displayTitle,
            color = textPrimary,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = "$formatLabel · $sizeLabel",
            color = textMuted,
            fontSize = 10.sp,
            maxLines = 1,
            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
        )
    }
}

private fun decodeCandidateCoverBitmap(
    context: android.content.Context,
    localPath: String?,
    documentUri: String?,
): ImageBitmap? {
    val raw = EpubStreamEngine.extractCoverThumbnailBytes(
        context = context,
        localPath = localPath,
        documentUri = documentUri,
    ) ?: return null
    return try {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, boundsOpts)
        val w = boundsOpts.outWidth
        val h = boundsOpts.outHeight
        if (w <= 0 || h <= 0) return null
        var sample = 1
        val targetW = 240
        while (w / (sample * 2) >= targetW) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
        }
        val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size, decodeOpts) ?: return null
        decoded.prepareToDraw()
        decoded.asImageBitmap()
    } catch (_: Throwable) {
        null
    }
}

private fun formatCandidateFileSize(bytes: Long): String {
    if (bytes <= 0L) return "未知大小"
    val kb = bytes / 1024.0
    if (kb < 1024.0) {
        return "${kb.roundToInt().coerceAtLeast(1)} KB"
    }
    val mb = kb / 1024.0
    return String.format("%.1f MB", mb)
}
