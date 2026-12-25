package com.squartor.reader.ui.screens

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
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
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.DockOrbLandingMotionHost
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import com.squartor.reader.ui.glass.LiquidGlassBackdropVignette
import com.squartor.reader.ui.glass.LiquidGlassContactGroup
import com.squartor.reader.ui.glass.LiquidGlassOrb
import com.squartor.reader.ui.glass.computeMainDockBottomDp
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.resolveAppleSolidAccentFill
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.state.FolderScanCandidate
import com.squartor.reader.ui.state.FolderScanPreviewState
import com.squartor.reader.ui.theme.LocalSquartorUiFontFamily
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.ui.theme.SquartorRadius
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorZLayer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
 */
internal object FolderScanCoverCache {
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

private fun folderImportSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private val FolderImportCoverShape = RoundedCornerShape(SquartorRadius.CoverGrid)

private class FolderModalGeometry {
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
 * Zero-allocation hardware outline clip shape for the constant-size `(endW, endH)` editorial card:
 * clips smoothly to the live centered `(curW, curH, curCornerPx)` morphing silhouette without ever
 * re-measuring or squashing child book covers during the `+` orb leap-out / return-to-orb flight.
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
 * Folder-scan import selection modal:
 * - Preserves the iconic 3-spring decoupled `+` orb leap-out-and-morph-into-window physics
 *   (`centerT` leaps fastest out of Main Dock's `+` orb, `widthT`/`heightT` unfold cleanly with
 *   `FolderModalDynamicClipShape`, origin `+` glyph rides inside the leaping orb and hands off
 *   seamlessly via `onOrbVisibilityChanged`, and content dissolves cleanly via `readContentAlpha`
 *   + close-phase `Offscreen` freeze with zero squashed mini-covers on close);
 * - Renders a pure opaque editorial book-box (`#FFFFFF` Light / `#1C1C1E` Dark, `28.dp` corners,
 *   0 internal top bar, 0 top scroll-blur veil, 0 resting cover hairline) with 100% solid L1
 *   floating bottom pills (`取消` / `导入所选 (N)`) over a soft card-surface bottom gradient veil;
 * - Emerges Dock-row Folder Title + count (left-aligned with card) and `LiquidGlassContactGroup`
 *   (`[全选]` + `[×]` right-aligned) into the vacated Dock row AFTER the `+` button leaps out,
 *   and retracts them FIRST on close so the returning `+` orb swoops cleanly back into Main Dock.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FolderImportSelectionModal(
    previewState: FolderScanPreviewState?,
    existingBooks: List<BookEntry>,
    anchorBoundsInRoot: Rect? = null,
    palette: AppPalette,
    style: ReadingStyle,
    backdrop: GlassSceneBackdrop?,
    onPresentingChanged: (Boolean) -> Unit,
    onOrbVisibilityChanged: (Float) -> Unit = {},
    onBindLiveOrbRevealProvider: ((() -> Float)?) -> Unit = {},
    onOrbLandingImpact: () -> Unit = {},
    orbLandingMotionHost: DockOrbLandingMotionHost? = null,
    onDepthChanged: ((Float) -> Unit)? = null,
    dockRetreatSlideProvider: () -> Float = { 0f },
    dockShouldRetreatProvider: () -> Boolean = { false },
    onDismiss: () -> Unit,
    onConfirmImport: (List<FolderScanCandidate>) -> Unit,
) {
    val targetOpen = previewState != null
    val expandedState = remember { MutableTransitionState(false) }
    expandedState.targetState = targetOpen

    val transition = rememberTransition(expandedState, label = "folderImportModal")
    // Unified with ReaderMorphingSheetHost `largeSheetMode` calm cadence (`open: 240/210/185`).
    // On close, height (`0.92/280`) & width (`0.88/225`) finish rounding into a 1:1 orb right as
    // center (`0.84/175`) arrives at the rising Main Dock with real downward momentum (~95 dp/s) —
    // eliminating the 150ms overdamped creep tail so arrival flows straight into the coupled cushion!
    val rawWidthTState = transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.86f, stiffness = 210f, visibilityThreshold = 0.0005f)
            } else {
                spring(dampingRatio = 0.88f, stiffness = 225f, visibilityThreshold = 0.0008f)
            }
        },
        label = "folderImportWidthT",
    ) { expanded -> if (expanded) 1f else 0f }

    val rawHeightTState = transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.86f, stiffness = 185f, visibilityThreshold = 0.0005f)
            } else {
                spring(dampingRatio = 0.92f, stiffness = 280f, visibilityThreshold = 0.0008f)
            }
        },
        label = "folderImportHeightT",
    ) { expanded -> if (expanded) 1f else 0f }

    val centerTState = transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.86f, stiffness = 240f, visibilityThreshold = 0.0005f)
            } else {
                spring(dampingRatio = 0.84f, stiffness = 175f, visibilityThreshold = 0.0008f)
            }
        },
        label = "folderImportCenterT",
    ) { expanded -> if (expanded) 1f else 0f }

    val pullOffsetY = remember { Animatable(0f) }
    val handoffMeltAnim = remember { Animatable(1f) }
    val handoffCoupledState = remember { mutableStateOf(false) }
    val realOrbRevealedState = remember { mutableStateOf(false) }
    val closeHandoffFinishedState = remember { mutableStateOf(!targetOpen) }
    var closingForImport by remember { mutableStateOf(false) }
    if (targetOpen) {
        if (handoffCoupledState.value) handoffCoupledState.value = false
        if (realOrbRevealedState.value) realOrbRevealedState.value = false
        if (closeHandoffFinishedState.value) closeHandoffFinishedState.value = false
        if (closingForImport) closingForImport = false
    }
    val pullScope = rememberCoroutineScope()
    val latestDockRetreatSlide by rememberUpdatedState(dockRetreatSlideProvider)
    val latestDockShouldRetreat by rememberUpdatedState(dockShouldRetreatProvider)
    val latestOnOrbLandingImpact by rememberUpdatedState(onOrbLandingImpact)
    val latestOnPresentingChanged by rememberUpdatedState(onPresentingChanged)

    fun readBoundsT(): Float =
        ((rawWidthTState.value.coerceIn(0f, 1f) + rawHeightTState.value.coerceIn(0f, 1f)) * 0.5f).coerceIn(0f, 1f)

    fun readCollapseMetric(): Float =
        maxOf(
            abs(rawWidthTState.value),
            abs(rawHeightTState.value),
            abs(centerTState.value),
        )

    fun readDockSettledForHandoff(): Boolean =
        latestDockShouldRetreat() || latestDockRetreatSlide() <= 0.014f

    fun readOrbReveal(presenting: Boolean, openTarget: Boolean): Float = when {
        !presenting -> 1f
        openTarget -> 0f
        else -> if (realOrbRevealedState.value) 1f else 0f
    }

    val isSettledClosed by remember(targetOpen) {
        derivedStateOf {
            !targetOpen && closeHandoffFinishedState.value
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

    val sheetGeom = remember { FolderModalGeometry() }
    val handoffDensity = LocalDensity.current

    LaunchedEffect(targetOpen) {
        if (targetOpen) {
            pullOffsetY.snapTo(0f)
            handoffCoupledState.value = false
            realOrbRevealedState.value = false
            closeHandoffFinishedState.value = false
            closingForImport = false
            handoffMeltAnim.snapTo(1f)
        }
    }
    LaunchedEffect(isSettledClosed) {
        if (isSettledClosed) {
            pullOffsetY.snapTo(0f)
        }
    }

    // Publish presenting state synchronously in SideEffect (after composition, BEFORE Frame 0 draw)
    // so MainReaderHeroTransitions freezes the underlying 99-book Bookshelf on Frame 0 instead of
    // paying a full Bookshelf live draw on Frame 0 and freezing 1 frame late.
    val lastReportedPresentingRef = remember { arrayOfNulls<Boolean>(1) }
    SideEffect {
        if (lastReportedPresentingRef[0] != isPresenting) {
            lastReportedPresentingRef[0] = isPresenting
            latestOnPresentingChanged(isPresenting)
        }
    }
    LaunchedEffect(isPresenting) {
        if (!isPresenting) {
            onOrbVisibilityChanged(1f)
            onDepthChanged?.invoke(0f)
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

    val latestOnBindLiveOrbReveal by rememberUpdatedState(onBindLiveOrbRevealProvider)
    SideEffect {
        if (isPresenting) {
            latestOnBindLiveOrbReveal { readOrbReveal(presenting = isPresenting, openTarget = targetOpen) }
        } else {
            latestOnBindLiveOrbReveal(null)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            latestOnBindLiveOrbReveal(null)
            if (lastReportedPresentingRef[0] == true) {
                lastReportedPresentingRef[0] = false
                latestOnPresentingChanged(false)
            }
        }
    }

    // 100% continuous single-take ("一气呵成"), zero-pause, zero-ghosting coupled lockstep handoff:
    // 1) Wait until Main Dock has risen within `<= 0.014f` (~2.4dp) AND the shrinking proxy circle
    //    reaches concentric contact with live arrival momentum (`dist <= 2.5dp`, `dW/dH <= 3.5dp`).
    // 2) Latch `handoffCoupledState = true` & `realOrbRevealedState = true` so proxy geometry locks
    //    1:1 to `(startCenterX, liveDockY + orbLandOffsetY, startW * orbLandScale)` and await 1 VSync
    //    (~7ms) so SinglePassAgslFusedDockGlass renders the real Liquid Glass orb directly underneath.
    // 3) Fire the velocity-matched C1 Dock orb cushion (`latestOnOrbLandingImpact()`) ON THE EXACT
    //    SAME VSYNC as the 90ms `handoffMeltAnim` (`1.0 -> 0.0`). Both circles share identical live
    //    `orbLandOffsetY` & `orbLandScale` at 0.000px relative drift -> zero double-circle ghosting,
    //    zero standstill pause, and zero brightness/material pop!
    LaunchedEffect(isPresenting, targetOpen) {
        if (!isPresenting || targetOpen) return@LaunchedEffect
        val handoffCenterTolPx = with(handoffDensity) { 2.5.dp.toPx() }
        val handoffSizeTolPx = with(handoffDensity) { 3.5.dp.toPx() }
        snapshotFlow {
            val cT = centerTState.value
            val wT = rawWidthTState.value
            val hT = rawHeightTState.value
            val distPx = if (cT <= 0f) {
                0f
            } else {
                hypot(
                    (sheetGeom.endCenterX - sheetGeom.startCenterX) * cT,
                    (sheetGeom.endCenterY - sheetGeom.startCenterY) * cT,
                )
            }
            val dW = abs((sheetGeom.endW - sheetGeom.startW) * wT)
            val dH = abs((sheetGeom.endH - sheetGeom.startH) * hT)
            readDockSettledForHandoff() && (
                (distPx <= handoffCenterTolPx && dW <= handoffSizeTolPx && dH <= handoffSizeTolPx) ||
                    readCollapseMetric() <= 0.004f
                )
        }.first { it }
        handoffCoupledState.value = true
        realOrbRevealedState.value = true
        onOrbVisibilityChanged(1f)
        androidx.compose.runtime.withFrameNanos { }
        latestOnOrbLandingImpact()
        handoffMeltAnim.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
        )
        closeHandoffFinishedState.value = true
    }

    LaunchedEffect(isPresenting, onDepthChanged) {
        if (!isPresenting || onDepthChanged == null) return@LaunchedEffect
        snapshotFlow { readCollapseMetric().coerceIn(0f, 1f) }
            .distinctUntilChanged()
            .collect { depth ->
                onDepthChanged(depth)
            }
    }

    if (!isPresenting || activePreview == null) return

    BackHandler(enabled = targetOpen) {
        onDismiss()
    }

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isLight = palette.isLight
    val isDark = !isLight
    val latestTargetOpen by rememberUpdatedState(targetOpen)
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    val existingTitlesLower = remember(existingBooks) {
        existingBooks.map { cleanBookTitle(it.title).lowercase() }.toHashSet()
    }
    val selectedIds = remember(activePreview.folderName) {
        mutableStateMapOf<String, Boolean>()
    }
    val initializedScanRef = remember(activePreview.folderName) { booleanArrayOf(false) }

    val coverBitmaps = remember(activePreview.folderName) {
        mutableStateMapOf<String, ImageBitmap?>()
    }
    val coverAttempted = remember(activePreview.folderName) {
        mutableStateMapOf<String, Boolean>()
    }
    val preCachedCoverIds = remember(activePreview.folderName) {
        HashSet<String>()
    }
    var selectionMutationTick by remember(activePreview.folderName) {
        mutableIntStateOf(0)
    }

    // Synchronously seed initial selection & in-memory LRU cached covers on Frame 0 (before first
    // grid read) so Frame 0 renders with 100% checked badges, solid blue confirm pill, and cached
    // covers — eliminating Frame-2 93-item recomposition + 12-tile animation storms during open!
    if (!activePreview.isScanning && !initializedScanRef[0]) {
        initializedScanRef[0] = true
        Snapshot.withoutReadObservation {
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
                    preCachedCoverIds.add(cand.id)
                    coverAttempted[cand.id] = true
                }
            }
        }
    }

    val selectedCount = activePreview.candidates.count { selectedIds[it.id] == true }
    val allSelected = activePreview.candidates.isNotEmpty() && selectedCount == activePreview.candidates.size
    val canConfirm = !activePreview.isScanning && selectedCount > 0

    // Pure editorial book-box surface & luminance-matched Dock `+` orb surface tint
    // (Dark `#1A1B21` matches real resting Liquid Glass Dock orb `#1A191F` within <1.5/255 luma;
    // Light `#F6F7FA` matches frosted light Dock orb over `#FFFFFF` Bookshelf — zero brightness jump!).
    val cardSurfaceColor = if (isLight) Color.White else Color(0xFF1C1C1E)
    val orbLaunchSurfaceColor = if (isLight) Color(0xFFF6F7FA) else Color(0xFF1A1B21)
    val cardHairlineColor = if (isLight) {
        Color(0xFF10131C).copy(alpha = 0.06f)
    } else {
        Color.White.copy(alpha = 0.08f)
    }
    val orbRimColor = if (isLight) {
        Color(0xFF10131C).copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    val cardShadowAlpha = if (isLight) 0.22f else 0.42f
    val baseDimmingScrimAlpha = if (isLight) {
        Ios26ZoomSpec.DIMMING_LIGHT_ALPHA
    } else {
        Ios26ZoomSpec.DIMMING_DARK_ALPHA
    }
    val bottomChromeVignetteSpec = remember(isLight) {
        LiquidGlassBackdropVignette(
            startFraction = 0.60f,
            midFraction = 0.78f,
            midAlpha = if (isLight) 0.20f else 0.14f,
            endAlpha = if (isLight) 0.42f else 0.30f,
        )
    }
    val bottomChromeVignetteBrush = remember(bottomChromeVignetteSpec) {
        Brush.verticalGradient(
            0.00f to Color.Transparent,
            bottomChromeVignetteSpec.startFraction to Color.Transparent,
            bottomChromeVignetteSpec.midFraction to Color.Black.copy(alpha = bottomChromeVignetteSpec.midAlpha),
            1.00f to Color.Black.copy(alpha = bottomChromeVignetteSpec.endAlpha),
        )
    }
    val bottomPillsFadeBrush = remember(cardSurfaceColor) {
        Brush.verticalGradient(
            0.00f to Color.Transparent,
            0.30f to cardSurfaceColor.copy(alpha = 0.92f),
            0.58f to cardSurfaceColor,
            1.00f to cardSurfaceColor,
        )
    }
    val isolatedBackdrop = rememberIsolatedVitroBackdrop(backdrop)
    syncVitroBackdropCoordinates(from = backdrop, to = isolatedBackdrop)

    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTop, cutoutTop)
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val dockBottomDp = computeMainDockBottomDp(navBottom)

    val gridState = rememberLazyGridState()
    val dismissPullThresholdPx = with(density) { 88.dp.toPx() }
    val dismissVelocityThresholdPx = with(density) { 640.dp.toPx() }
    val dismissRangePx = with(density) { 320.dp.toPx().coerceAtLeast(1f) }

    val resolveEffectivePullFraction: () -> Float = {
        (pullOffsetY.value.coerceAtLeast(0f) / dismissRangePx).coerceIn(0f, 0.55f)
    }

    val pullToDismissConnection = remember(gridState, dismissPullThresholdPx, dismissVelocityThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!latestTargetOpen || source != NestedScrollSource.UserInput) return Offset.Zero
                val currentPull = pullOffsetY.value
                if (currentPull > 0f && available.y < 0f) {
                    val consumedY = available.y.coerceAtLeast(-currentPull)
                    pullScope.launch {
                        pullOffsetY.snapTo((currentPull + consumedY).coerceAtLeast(0f))
                    }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!latestTargetOpen || source != NestedScrollSource.UserInput) return Offset.Zero
                val atTop = gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
                if (atTop && available.y > 0f) {
                    val nextPull = (pullOffsetY.value + available.y * 0.72f).coerceAtLeast(0f)
                    pullScope.launch {
                        pullOffsetY.snapTo(nextPull)
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val currentPull = pullOffsetY.value
                if (currentPull > 0.5f) {
                    if (currentPull >= dismissPullThresholdPx || available.y >= dismissVelocityThresholdPx) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnDismiss()
                    } else {
                        pullOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = Ios26ZoomSpec.returnSpringSpec(),
                        )
                    }
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
        }
    }

    // Guaranteed 75ms cross-melt alpha (stays strictly 1.0f until the real Liquid Glass Dock orb
    // is rendered behind the solid circle for 2 VSyncs, then melts 1.0 -> 0.0 cleanly!).
    fun readCollapseFadeAlpha(): Float {
        if (latestTargetOpen) return 1f
        if (isSettledClosed) return 0f
        return handoffMeltAnim.value.coerceIn(0f, 1f)
    }

    fun readContentAlpha(): Float {
        val b = readBoundsT()
        return if (latestTargetOpen) {
            folderImportSmoothstep(0.14f, 0.44f, b)
        } else {
            // Keep frozen book grid visible down into the calm Reader-style shrink phase.
            folderImportSmoothstep(0.22f, 0.60f, b)
        }
    }

    fun readAnchorPlusAlpha(): Float {
        val b = readBoundsT()
        return if (latestTargetOpen) {
            (1f - folderImportSmoothstep(0.04f, 0.22f, b)).coerceIn(0f, 1f)
        } else {
            val fadeInRaw = ((0.46f - b) / 0.24f).coerceIn(0f, 1f)
            val fadeIn = fadeInRaw * fadeInRaw * (3f - 2f * fadeInRaw)
            // Dissolve proxy icon cleanly in lockstep with concentric `handoffMeltAnim` (`1.0 -> 0.0`)
            // while both circles sit stationary at exact 0px offset (zero double-circle ghosting!).
            (fadeIn * readCollapseFadeAlpha()).coerceIn(0f, 1f)
        }
    }

    val dockRetreatTravelPx = with(density) { SquartorMotion.DockRetreatTravelDp.toPx() }
    val ensureGeomUpdated: () -> Float = remember(
        sheetGeom,
        rawWidthTState,
        rawHeightTState,
        centerTState,
        pullOffsetY,
        dismissRangePx,
        dockRetreatTravelPx,
        handoffCoupledState,
        orbLandingMotionHost,
    ) {
        {
            if (!latestTargetOpen && handoffCoupledState.value) {
                // Coupled 1:1 lockstep with the live Dock orb during the 38ms cross-melt:
                // proxy circle and real Liquid Glass orb read identical `dockRetreatPx`,
                // `orbLandOffsetY`, and `orbLandScale` -> 0.000px relative drift (0 ghosting!)
                // while carrying downward arrival velocity seamlessly into the orb cushion!
                val liveDockSlide = if (latestDockShouldRetreat()) 0f else latestDockRetreatSlide().coerceIn(0f, 1f)
                val liveDockY = sheetGeom.startCenterY + liveDockSlide * dockRetreatTravelPx
                val landY = orbLandingMotionHost?.offsetYPxProvider?.invoke() ?: 0f
                val landS = (orbLandingMotionHost?.scaleProvider?.invoke() ?: 1f).coerceIn(0.75f, 1.25f)
                val curW = (sheetGeom.startW * landS).coerceAtLeast(16f)
                val curH = (sheetGeom.startH * landS).coerceAtLeast(16f)
                sheetGeom.curW = curW
                sheetGeom.curH = curH
                sheetGeom.curCenterX = sheetGeom.startCenterX
                sheetGeom.curCenterY = liveDockY + landY
                sheetGeom.curLeft = sheetGeom.curCenterX - curW * 0.5f
                sheetGeom.curTop = sheetGeom.curCenterY - curH * 0.5f
                sheetGeom.curCornerPx = minOf(curW, curH) * 0.5f
                sheetGeom.boundsT = 0f
                0f
            } else {
                val rawW = rawWidthTState.value.coerceIn(0f, 1.06f)
                val rawH = rawHeightTState.value.coerceIn(0f, 1.06f)
                val cT = centerTState.value.coerceIn(0f, 1.05f)
                val bT = ((rawW.coerceIn(0f, 1f) + rawH.coerceIn(0f, 1f)) * 0.5f).coerceIn(0f, 1f)
                val pullPx = pullOffsetY.value.coerceAtLeast(0f)
                val pullFrac = (pullPx / dismissRangePx).coerceIn(0f, 0.55f)
                val pullScale = 1f - pullFrac * 0.14f
                val minOrbW = (sheetGeom.startW * 0.90f).coerceAtLeast(16f)
                val minOrbH = (sheetGeom.startH * 0.90f).coerceAtLeast(16f)
                val curW = ((sheetGeom.startW + (sheetGeom.endW - sheetGeom.startW) * rawW) * pullScale)
                    .coerceAtLeast(minOrbW)
                val curH = ((sheetGeom.startH + (sheetGeom.endH - sheetGeom.startH) * rawH) * pullScale)
                    .coerceAtLeast(minOrbH)
                val centerX = sheetGeom.startCenterX + (sheetGeom.endCenterX - sheetGeom.startCenterX) * cT
                // On final close approach (`bT < 0.35`), gently track the rising Main Dock's live Y
                // so the shrinking circle lands dead-center on the Dock orb with 0px vertical gap.
                val liveDockApproachY = if (!latestTargetOpen && !latestDockShouldRetreat()) {
                    val liveDockSlide = latestDockRetreatSlide().coerceIn(0f, 1f)
                    val trackWeight = 1f - folderImportSmoothstep(0.0f, 0.35f, bT)
                    liveDockSlide * dockRetreatTravelPx * trackWeight
                } else {
                    0f
                }
                val centerY = sheetGeom.startCenterY + liveDockApproachY +
                    (sheetGeom.endCenterY - sheetGeom.startCenterY) * cT + pullPx * bT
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
    }
    val cardCornerDp = 28.dp
    val cardCornerPx = with(density) { cardCornerDp.toPx() }
    val stableSheetShape = remember { RoundedCornerShape(28.dp) }
    val dynamicClipShape = remember(sheetGeom, ensureGeomUpdated) {
        FolderModalDynamicClipShape(sheetGeom, ensureGeomUpdated)
    }

    // Single-raster Offscreen layer for BOTH active open-flight scaling (`b in 0.01..0.985`,
    // eliminating Android 16 HWUI Skia Chinese glyph-atlas rebuilds on every 144Hz `nearOneScale`
    // frame!) and close-flight shrink. Drops back to crisp native Auto immediately once settled.
    val sheetContentFreezeLayer = rememberGraphicsLayer()
    val sheetContentFreezeState = remember {
        object {
            var recorded = false
            var recordedForOpen = false
            var version = Int.MIN_VALUE
            var size = IntSize.Zero
            fun release() {
                if (recorded) {
                    recorded = false
                    recordedForOpen = false
                    version = Int.MIN_VALUE
                    size = IntSize.Zero
                    sheetContentFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }
            }
        }
    }
    DisposableEffect(sheetContentFreezeLayer) {
        onDispose { sheetContentFreezeState.release() }
    }
    if (targetOpen && sheetContentFreezeState.recorded && !sheetContentFreezeState.recordedForOpen) {
        sheetContentFreezeState.release()
    }

    val scrimInteraction = remember { MutableInteractionSource() }
    val cardClickBlocker = remember { MutableInteractionSource() }
    val accentSolidFill = remember(palette.primary, isDark) {
        resolveAppleSolidAccentFill(palette, isDark)
    }
    val neutralSolidBg = if (isLight) SquartorSurfaces.InsetCardLight else SquartorSurfaces.InsetOrbDark
    val floatingPillShadowAlpha = if (isLight) 0.14f else 0.38f
    val confirmBtnBg by animateColorAsState(
        targetValue = if (canConfirm) accentSolidFill else neutralSolidBg,
        animationSpec = tween(durationMillis = 180),
        label = "folderImportConfirmBg",
    )
    val confirmBtnInk by animateColorAsState(
        targetValue = if (canConfirm) {
            com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(accentSolidFill)
        } else {
            palette.text.copy(alpha = SquartorSurfaces.DisabledAlpha)
        },
        animationSpec = tween(durationMillis = 180),
        label = "folderImportConfirmInk",
    )
    val tileSkeletonBrush = remember(isDark) {
        if (isDark) {
            Brush.linearGradient(listOf(Color(0xFF282B36), Color(0xFF1F222C)))
        } else {
            Brush.linearGradient(listOf(Color(0xFFECEEF3), Color(0xFFE2E5EC)))
        }
    }
    val openContentVersion = (
        (
            (
                (activePreview.candidates.size * 31 + selectedCount) * 31 +
                    selectionMutationTick
                ) * 31 + coverBitmaps.size
            ) * 31 + coverAttempted.size
        ) * 31 + (if (isLight) 1 else 0) + confirmBtnBg.hashCode() * 7 + confirmBtnInk.hashCode() * 13
    val latestOpenContentVersion by rememberUpdatedState(openContentVersion)
    val latestIsScanning by rememberUpdatedState(activePreview.isScanning)
    val originPlusInk = if (isDark) Color(0xFFF5F5F7) else Color(0xFF1D1D1F)

    val latchedRestingAnchorRef = remember { arrayOfNulls<Rect>(1) }
    val hMarginPx = with(density) { 16.dp.toPx() }
    val safeTopPx = with(density) { (topInset + 16.dp).toPx() }
    val dockBottomPx = with(density) { dockBottomDp.toPx() }
    val dockRowHeightPx = with(density) { SquartorDimensions.MainDockOrbSize.toPx() }
    val maxWidthPx = with(density) { 412.dp.roundToPx() }
    val maxCardHeightPx = with(density) { 610.dp.roundToPx() }
    val minCardHeightPx = with(density) { 280.dp.roundToPx() }
    val cardToDockGapPx = with(density) { 14.dp.toPx() }
    val shadowMaxSpreadPx = with(density) { 22.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(SquartorZLayer.FolderImport),
    ) {
        // Layer 0: Clean dimming scrim + bottom chrome vignette
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val b = readBoundsT()
                    val pullAtten = (1f - resolveEffectivePullFraction()).coerceIn(0.35f, 1f)
                    val effectiveP = (b * pullAtten).coerceIn(0f, 1f)
                    val scrimAlpha = baseDimmingScrimAlpha * effectiveP
                    if (scrimAlpha > 0.002f) {
                        drawRect(Color.Black.copy(alpha = scrimAlpha))
                        drawRect(brush = bottomChromeVignetteBrush, alpha = effectiveP)
                    }
                }
                .then(
                    if (targetOpen) {
                        Modifier.clickable(
                            interactionSource = scrimInteraction,
                            indication = null,
                            onClick = onDismiss,
                        )
                    } else {
                        Modifier
                    },
                ),
        )

        // Layer 1: Zero-relayout 5-child physical stage:
        // [0] PrebakedOuterShadow tracking live leaping morph silhouette
        // [1] Constant-size Solid Book-Box surface clipped via FolderModalDynamicClipShape
        // [2] Constant-size Book-Box content (nearOneScale + readContentAlpha + Offscreen close freeze)
        // [3] Origin `+` glyph riding inside the leaping orb and returning to Main Dock `+`
        // [4] Deferred Dock-Row Chrome (`Folder Title` + `[全选]`/`[×]`) emerging AFTER `+` jumps out
        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                // [0] Hollow 9-patch GPU outer drop shadow
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val b = ensureGeomUpdated()
                            val fade = readCollapseFadeAlpha()
                            val sAlpha = cardShadowAlpha * folderImportSmoothstep(0.10f, 0.62f, b) * fade
                            if (sAlpha > 0.004f && sheetGeom.curW > 2f && sheetGeom.curH > 2f) {
                                PrebakedOuterShadow.draw(
                                    scope = this,
                                    left = sheetGeom.curLeft,
                                    top = sheetGeom.curTop + 2.dp.toPx() * b,
                                    width = sheetGeom.curW,
                                    height = sheetGeom.curH,
                                    spreadPx = shadowMaxSpreadPx * b.coerceAtLeast(0.25f),
                                    tint = Color(0xFF0A0D18),
                                    alpha = sAlpha,
                                    cornerRadiusPx = sheetGeom.curCornerPx,
                                )
                            }
                        },
                )

                // [1] Pure Solid Editorial Book-Box Surface (`#FFFFFF` Light / `#1C1C1E` Dark)
                //     blending smoothly from the launching Dock `+` orb tone into the solid book-box.
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            val b = ensureGeomUpdated()
                            alpha = readCollapseFadeAlpha()
                            translationX = sheetGeom.curCenterX - sheetGeom.endCenterX
                            translationY = sheetGeom.curCenterY - sheetGeom.endCenterY
                            clip = true
                            val isFull = b >= 0.995f &&
                                pullOffsetY.value <= 0.5f &&
                                sheetGeom.curW >= sheetGeom.endW - 0.5f &&
                                sheetGeom.curH >= sheetGeom.endH - 0.5f
                            shape = if (isFull) stableSheetShape else dynamicClipShape
                        }
                        .drawBehind {
                            val b = ensureGeomUpdated()
                            val surfaceBlend = folderImportSmoothstep(0.0f, 0.34f, b)
                            drawRect(lerpColor(orbLaunchSurfaceColor, cardSurfaceColor, surfaceBlend))
                            val effW = sheetGeom.curW.coerceIn(1f, size.width.coerceAtLeast(1f))
                            val effH = sheetGeom.curH.coerceIn(1f, size.height.coerceAtLeast(1f))
                            val left = (size.width - effW) * 0.5f
                            val top = (size.height - effH) * 0.5f
                            val maxR = (minOf(effW, effH) * 0.5f).coerceAtLeast(0f)
                            val r = sheetGeom.curCornerPx.coerceIn(0f, maxR)
                            drawRoundRect(
                                color = lerpColor(orbRimColor, cardHairlineColor, surfaceBlend),
                                topLeft = Offset(left, top),
                                size = Size(effW, effH),
                                cornerRadius = CornerRadius(r, r),
                                style = Stroke(width = (0.65f - 0.15f * surfaceBlend).dp.toPx()),
                            )
                        }
                        .then(
                            if (targetOpen) {
                                Modifier.clickable(
                                    interactionSource = cardClickBlocker,
                                    indication = null,
                                    onClick = {},
                                )
                            } else {
                                Modifier
                            },
                        ),
                )

                // [2] Constant-size Book-Box Content clipped cleanly to live morphing silhouette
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
                                pullOffsetY.value <= 0.5f &&
                                sheetGeom.curW >= sheetGeom.endW - 0.5f &&
                                sheetGeom.curH >= sheetGeom.endH - 0.5f
                            shape = if (isFull) stableSheetShape else dynamicClipShape
                        }
                        .drawWithContent {
                            val a = readContentAlpha()
                            if (a <= 0.004f) return@drawWithContent
                            val wPx = size.width.roundToInt()
                            val hPx = size.height.roundToInt()
                            if (wPx > 1 && hPx > 1) {
                                val sz = IntSize(wPx, hPx)
                                if (!latestTargetOpen) {
                                    if (!sheetContentFreezeState.recorded || sheetContentFreezeState.size != sz) {
                                        sheetContentFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                        sheetContentFreezeLayer.record(size = sz) {
                                            this@drawWithContent.drawContent()
                                        }
                                        sheetContentFreezeState.recorded = true
                                        sheetContentFreezeState.recordedForOpen = false
                                        sheetContentFreezeState.version = latestOpenContentVersion
                                        sheetContentFreezeState.size = sz
                                    }
                                    drawLayer(sheetContentFreezeLayer)
                                    return@drawWithContent
                                }
                                val bNow = readBoundsT()
                                val shouldFreezeOpenFlight = !latestIsScanning &&
                                    bNow in 0.01f..0.985f &&
                                    !gridState.isScrollInProgress &&
                                    pullOffsetY.value <= 0.5f
                                if (shouldFreezeOpenFlight) {
                                    val curVer = latestOpenContentVersion
                                    val canReuse = sheetContentFreezeState.recorded &&
                                        sheetContentFreezeState.recordedForOpen &&
                                        sheetContentFreezeState.size == sz &&
                                        sheetContentFreezeState.version == curVer
                                    if (!canReuse) {
                                        sheetContentFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                        sheetContentFreezeLayer.record(size = sz) {
                                            this@drawWithContent.drawContent()
                                        }
                                        sheetContentFreezeState.recorded = true
                                        sheetContentFreezeState.recordedForOpen = true
                                        sheetContentFreezeState.version = curVer
                                        sheetContentFreezeState.size = sz
                                    }
                                    drawLayer(sheetContentFreezeLayer)
                                    return@drawWithContent
                                } else if (sheetContentFreezeState.recorded && sheetContentFreezeState.recordedForOpen) {
                                    sheetContentFreezeState.release()
                                }
                            }
                            drawContent()
                        }
                        .then(
                            if (targetOpen) {
                                Modifier.nestedScroll(pullToDismissConnection)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    if (activePreview.isScanning) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = 52.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            LiquidGlassActivityIndicator(
                                size = 28.dp,
                                color = accentSolidFill,
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "正在扫描文件夹中的书籍…",
                                color = palette.muted,
                                style = SquartorTypography.Subhead,
                            )
                        }
                    } else if (activePreview.candidates.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isLight) Color(0xFFF2F2F7) else Color(0xFF2C2C32)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = SquartorIcons.FolderOpen,
                                    contentDescription = null,
                                    tint = palette.muted,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "未发现可导入书籍",
                                color = palette.text,
                                style = SquartorTypography.SheetTitle,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "支持 EPUB、TXT、PDF、CBZ/CBR、MOBI 等格式",
                                color = palette.muted,
                                style = SquartorTypography.Caption,
                            )
                        }
                    } else {
                        CompositionLocalProvider(LocalOverscrollFactory provides null) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                state = gridState,
                                flingBehavior = rememberGlasmioFlingBehavior(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 16.dp,
                                    bottom = 84.dp,
                                ),
                                horizontalArrangement = Arrangement.spacedBy(10.5.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(
                                    items = activePreview.candidates,
                                    key = { it.id },
                                    contentType = { "folderImportCandidateTile" },
                                ) { cand ->
                                    val isChecked = selectedIds[cand.id] == true
                                    val alreadyOnShelf = existingTitlesLower.contains(cand.displayTitle.lowercase())
                                    val isEpub = cand.format.equals("epub", ignoreCase = true)
                                    val coverBitmap = coverBitmaps[cand.id]
                                    val hasAttemptedDecode = coverAttempted[cand.id] == true
                                    val wasPreCached = preCachedCoverIds.contains(cand.id)

                                    LaunchedEffect(cand.id, isEpub) {
                                        if (!isEpub || coverAttempted[cand.id] == true) return@LaunchedEffect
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
                                        // Pace cold disk/ZIP cover extraction until peak expand frames
                                        // (`b < 0.88`) pass so IO decompression & map writes never stall
                                        // the 144Hz open spring (memory-cached covers render at Frame 0!).
                                        snapshotFlow { readBoundsT() >= 0.88f || !latestTargetOpen }.first { it }
                                        if (!latestTargetOpen) return@LaunchedEffect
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

                                    FolderImportCoverGridTile(
                                        cand = cand,
                                        isChecked = isChecked,
                                        alreadyOnShelf = alreadyOnShelf,
                                        isEpub = isEpub,
                                        coverBitmap = coverBitmap,
                                        hasAttemptedDecode = hasAttemptedDecode,
                                        wasPreCached = wasPreCached,
                                        skeletonBrush = tileSkeletonBrush,
                                        palette = palette,
                                        accentSolidFill = accentSolidFill,
                                        enabled = targetOpen,
                                        onToggle = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedIds[cand.id] = !isChecked
                                            selectionMutationTick += 1
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // Thickened card-surface bottom gradient veil so scrolled Row 4 cover captions
                    // & file sizes never bleed visually behind the solid L1 bottom action pills.
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(84.dp)
                            .background(bottomPillsFadeBrush),
                    )

                    // 100% Solid L1 Floating Bottom Action Pills
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .glassPressable(
                                    onClick = { onDismiss() },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = targetOpen,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = isDark,
                                )
                                .drawBehind {
                                    PrebakedOuterShadow.draw(
                                        scope = this,
                                        left = 0f,
                                        top = 0f,
                                        width = size.width,
                                        height = size.height,
                                        spreadPx = 7.dp.toPx(),
                                        tint = Color(0xFF0A0D18),
                                        alpha = floatingPillShadowAlpha,
                                        cornerRadiusPx = size.height * 0.5f,
                                    )
                                }
                                .clip(CircleShape)
                                .background(neutralSolidBg),
                        ) {
                            Text(
                                text = "取消",
                                color = palette.text,
                                style = opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                                maxLines = 1,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .glassPressable(
                                    onClick = {
                                        if (!canConfirm) return@glassPressable
                                        val chosen = activePreview.candidates.filter { selectedIds[it.id] == true }
                                        if (chosen.isNotEmpty()) {
                                            closingForImport = true
                                            onConfirmImport(chosen)
                                        }
                                    },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = targetOpen && canConfirm,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = isDark,
                                )
                                .drawBehind {
                                    PrebakedOuterShadow.draw(
                                        scope = this,
                                        left = 0f,
                                        top = 0f,
                                        width = size.width,
                                        height = size.height,
                                        spreadPx = 7.dp.toPx(),
                                        tint = Color(0xFF0A0D18),
                                        alpha = floatingPillShadowAlpha,
                                        cornerRadiusPx = size.height * 0.5f,
                                    )
                                }
                                .clip(CircleShape)
                                .background(confirmBtnBg),
                        ) {
                            Text(
                                text = if (selectedCount > 0) "导入所选 ($selectedCount)" else "请选择书籍",
                                color = confirmBtnInk,
                                style = opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold).copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }

                // [3] Origin `+` (or rotating theme-colored `×` when closing into import) riding inside
                //     the leaping/returning orb so handoff onto the real Dock orb has 0 `*` icon overlap.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.graphicsLayer {
                        val b = ensureGeomUpdated()
                        translationX = sheetGeom.curCenterX - sheetGeom.startCenterX
                        translationY = sheetGeom.curCenterY - sheetGeom.startCenterY
                        val a = readAnchorPlusAlpha()
                        alpha = a
                        if (!latestTargetOpen && handoffCoupledState.value) {
                            val landS = (orbLandingMotionHost?.scaleProvider?.invoke() ?: 1f).coerceIn(0.75f, 1.25f)
                            scaleX = landS
                            scaleY = landS
                            rotationZ = 0f
                        } else {
                            val baseS = if (latestTargetOpen) 1f + 0.12f * (1f - a) else 0.92f + 0.08f * a
                            scaleX = baseS
                            scaleY = baseS
                            if (closingForImport && !latestTargetOpen) {
                                val spinT = folderImportSmoothstep(0.06f, 0.44f, b)
                                rotationZ = -45f * spinT
                            }
                        }
                    },
                ) {
                    if (closingForImport && !targetOpen) {
                        Icon(
                            imageVector = SquartorIcons.Close,
                            contentDescription = null,
                            tint = originPlusInk,
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        Icon(
                            imageVector = SquartorIcons.Add,
                            contentDescription = null,
                            tint = originPlusInk,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                }

                // [4] Deferred Dock-Row Chrome aligned strictly to Card left/right & Dock baseline:
                //     emerges AFTER `+` leaps out into the window, and retracts FIRST before `+` lands back!
                //     Per user design alignment: keep solid `取消` inside card and mount ONLY the single
                //     `全选` Liquid Glass orb on the right (zero redundant `×` button).
                FolderImportDockRowChrome(
                    folderName = activePreview.folderName,
                    isScanning = activePreview.isScanning,
                    totalCount = activePreview.candidates.size,
                    selectedCount = selectedCount,
                    allSelected = allSelected,
                    targetOpen = targetOpen,
                    boundsProgressProvider = { readBoundsT() },
                    pullFractionProvider = resolveEffectivePullFraction,
                    backdrop = isolatedBackdrop,
                    backdropScrimAlpha = baseDimmingScrimAlpha,
                    backdropVignette = bottomChromeVignetteSpec,
                    palette = palette,
                    style = style,
                    onToggleSelectAll = {
                        val nextChecked = !allSelected
                        for (cand in activePreview.candidates) {
                            selectedIds[cand.id] = nextChecked
                        }
                        selectionMutationTick += 1
                    },
                )
            },
        ) { measurables, constraints ->
            val overlayW = constraints.maxWidth.coerceAtLeast(1)
            val overlayH = constraints.maxHeight.coerceAtLeast(1)
            val targetW = min(
                maxWidthPx,
                (overlayW - (hMarginPx * 2f).roundToInt()).coerceAtLeast(180),
            ).coerceAtLeast(180)
            val blockLeft = ((overlayW - targetW) / 2).coerceAtLeast(0)

            val dockRowHInt = dockRowHeightPx.roundToInt().coerceAtLeast(48)
            val dockRowTopInt = (overlayH - dockBottomPx.roundToInt() - dockRowHInt)
                .coerceAtLeast(safeTopPx.roundToInt() + 180)
            val cardBottomInt = (dockRowTopInt - cardToDockGapPx.roundToInt())
                .coerceAtLeast(safeTopPx.roundToInt() + 140)
            val availCardH = (cardBottomInt - safeTopPx.roundToInt()).coerceAtLeast(min(minCardHeightPx, 220))

            val targetCardH = if (activePreview.isScanning || activePreview.candidates.isEmpty()) {
                min(minCardHeightPx + with(density) { 40.dp.roundToPx() }, availCardH)
            } else {
                val rows = ((activePreview.candidates.size + 2) / 3).coerceAtLeast(1)
                val estTileW = ((targetW - with(density) { 53.dp.toPx() }) / 3f).coerceAtLeast(60f)
                val estRowH = (estTileW / 0.71f) + with(density) { 64.dp.toPx() }
                val desiredH = (with(density) { 96.dp.toPx() } + rows * estRowH).roundToInt()
                desiredH.coerceIn(min(minCardHeightPx, availCardH), min(maxCardHeightPx, availCardH))
            }
            val cardTopInt = (cardBottomInt - targetCardH).coerceAtLeast(safeTopPx.roundToInt())

            val fallbackAnchor = Rect(
                left = (blockLeft + targetW - dockRowHInt).toFloat(),
                top = dockRowTopInt.toFloat(),
                right = (blockLeft + targetW).toFloat(),
                bottom = (dockRowTopInt + dockRowHInt).toFloat(),
            )
            val inScreenAnchor = anchorBoundsInRoot?.takeIf {
                it.width > 12f &&
                    it.height > 12f &&
                    it.left >= 0f &&
                    it.top >= 0f &&
                    it.right <= overlayW + 4f &&
                    it.bottom <= overlayH + 4f
            }
            if (targetOpen && inScreenAnchor != null) {
                latchedRestingAnchorRef[0] = inScreenAnchor
            }
            val validAnchor = latchedRestingAnchorRef[0] ?: inScreenAnchor ?: fallbackAnchor

            val startW = validAnchor.width.coerceAtLeast(24f)
            val startH = validAnchor.height.coerceAtLeast(24f)
            val startCenterX = validAnchor.center.x
            val startCenterY = validAnchor.center.y
            val endW = targetW.toFloat()
            val endH = targetCardH.toFloat()
            val endCenterX = blockLeft.toFloat() + endW * 0.5f
            val endCenterY = cardTopInt.toFloat() + endH * 0.5f

            sheetGeom.startW = startW
            sheetGeom.startH = startH
            sheetGeom.startCenterX = startCenterX
            sheetGeom.startCenterY = startCenterY
            sheetGeom.startCornerPx = minOf(startW, startH) * 0.5f
            sheetGeom.endW = endW
            sheetGeom.endH = endH
            sheetGeom.endCenterX = endCenterX
            sheetGeom.endCenterY = endCenterY
            sheetGeom.endCornerPx = cardCornerPx

            val fixedStartW = startW.roundToInt().coerceAtLeast(1)
            val fixedStartH = startH.roundToInt().coerceAtLeast(1)
            val orbLeft = (startCenterX - startW * 0.5f).roundToInt()
            val orbTop = (startCenterY - startH * 0.5f).roundToInt()

            val shadowPlaceable = measurables[0].measure(Constraints.fixed(overlayW, overlayH))
            val surfacePlaceable = measurables[1].measure(Constraints.fixed(targetW, targetCardH))
            val contentPlaceable = measurables[2].measure(Constraints.fixed(targetW, targetCardH))
            val plusIconPlaceable = measurables[3].measure(Constraints.fixed(fixedStartW, fixedStartH))
            val dockRowPlaceable = measurables[4].measure(Constraints.fixed(targetW, dockRowHInt))

            layout(overlayW, overlayH) {
                shadowPlaceable.placeRelative(0, 0)
                surfacePlaceable.placeRelative(x = blockLeft, y = cardTopInt)
                contentPlaceable.placeRelative(x = blockLeft, y = cardTopInt)
                plusIconPlaceable.placeRelative(x = orbLeft, y = orbTop)
                dockRowPlaceable.placeRelative(x = blockLeft, y = dockRowTopInt)
            }
        }
    }
}

@Composable
private fun FolderImportDockRowChrome(
    folderName: String,
    isScanning: Boolean,
    totalCount: Int,
    selectedCount: Int,
    allSelected: Boolean,
    targetOpen: Boolean,
    boundsProgressProvider: () -> Float,
    pullFractionProvider: () -> Float,
    backdrop: GlassSceneBackdrop?,
    backdropScrimAlpha: Float,
    backdropVignette: LiquidGlassBackdropVignette?,
    palette: AppPalette,
    style: ReadingStyle,
    onToggleSelectAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLight = palette.isLight
    val orbSizeDp = 50.dp
    val orbIconTint = Color.White.copy(alpha = 0.94f)
    val orbAccentTint = if (isLight) palette.primarySoft else lerpColor(palette.primarySoft, Color.White, 0.16f)
    val titleShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.54f),
            offset = Offset(0f, 1.5f),
            blurRadius = 10f,
        )
    }
    val subtitleText = if (isScanning) {
        "正在扫描文件夹…"
    } else {
        "共 $totalCount 本 · 已选 $selectedCount 本"
    }
    val selectAllEnabled = targetOpen && !isScanning && totalCount > 0
    val selectAllIconAlpha by animateFloatAsState(
        targetValue = if (selectAllEnabled) 1f else 0.34f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "folderImportSelectAllOrbAlpha",
    )
    val latestTargetOpen by rememberUpdatedState(targetOpen)

    // Strictly deferred emergence: stays hidden while the Dock `+` orb leaps out into the window
    // (`0.00..0.44`), then floats smoothly into the vacated Dock row (`0.44..0.94`). On close,
    // retracts FIRST (`0.94 -> 0.62`) so the bottom-right slot is cleanly empty before the
    // returning `+` orb swoops back into Main Dock's resting `+` button!
    val resolveTitleProgress: () -> Float = {
        val b = boundsProgressProvider().coerceIn(0f, 1f)
        val pullAtten = (1f - pullFractionProvider() * 1.6f).coerceIn(0f, 1f)
        val raw = if (latestTargetOpen) {
            folderImportSmoothstep(0.42f, 0.94f, b)
        } else {
            folderImportSmoothstep(0.60f, 0.94f, b)
        }
        (raw * pullAtten).coerceIn(0f, 1f)
    }
    val resolveDockOrbsProgress: () -> Float = {
        val b = boundsProgressProvider().coerceIn(0f, 1f)
        val pullAtten = (1f - pullFractionProvider() * 1.4f).coerceIn(0f, 1f)
        val raw = if (latestTargetOpen) {
            folderImportSmoothstep(0.46f, 0.94f, b)
        } else {
            folderImportSmoothstep(0.62f, 0.94f, b)
        }
        (raw * pullAtten).coerceIn(0f, 1f)
    }

    Row(
        modifier = modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left-aligned Folder Title + count on the Dock row (aligned with card left wall).
        // Promote blurred-shadow title text to Offscreen strictly during fractional scale emergence
        // (`t in 0.005..0.995`) so HWUI rasterizes the 10px text shadow ONCE instead of every frame.
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 2.dp)
                .graphicsLayer {
                    val t = resolveTitleProgress()
                    compositingStrategy = if (t in 0.005f..0.995f) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                    alpha = t
                    translationY = 12.dp.toPx() * (1f - t)
                    val s = 0.95f + 0.05f * t
                    scaleX = s
                    scaleY = s
                },
        ) {
            Text(
                text = folderName,
                color = Color.White,
                style = SquartorTypography.PageHero.copy(
                    fontSize = 23.sp,
                    lineHeight = 28.sp,
                    shadow = titleShadow,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(1.dp))
            AnimatedContent(
                targetState = subtitleText,
                transitionSpec = {
                    (fadeIn(tween(170)) + slideInVertically(tween(170)) { it / 4 }) togetherWith
                        fadeOut(tween(110))
                },
                label = "folderImportDockSubtitleSwitch",
            ) { textValue ->
                Text(
                    text = textValue,
                    color = Color.White.copy(alpha = 0.88f),
                    style = SquartorTypography.Subhead.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                        shadow = titleShadow,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        // Right-aligned dark-stage single Liquid Glass `全选` orb aligned flush with card right edge
        // (redundant `×` orb removed since solid `取消` sits directly inside the book box above).
        LiquidGlassContactGroup(
            palette = palette,
            style = style,
            variant = Ios27GlassVariant.Chrome,
            backdrop = backdrop,
            darkPaperOverride = true,
            tintOverride = Color.Unspecified,
            fusionSpacing = 10.dp,
            backdropScrimAlpha = backdropScrimAlpha,
            backdropVignette = backdropVignette,
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    val t = resolveDockOrbsProgress()
                    translationY = 10.dp.toPx() * (1f - t)
                    val s = 0.78f + 0.22f * t
                    scaleX = s
                    scaleY = s
                },
            ) {
                LiquidGlassOrb(
                    onTap = {
                        if (selectAllEnabled) {
                            onToggleSelectAll()
                        }
                    },
                    palette = palette,
                    style = style,
                    size = orbSizeDp,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = backdrop,
                    darkPaperOverride = true,
                    tintOverride = Color.Unspecified,
                    maxPullX = SquartorMotion.StandardGlassDragPull,
                    maxPullY = SquartorMotion.StandardGlassDragPull,
                    enabled = selectAllEnabled,
                    visibilityProvider = resolveDockOrbsProgress,
                    hapticFeedback = HapticFeedbackType.TextHandleMove,
                    contentDescription = if (allSelected) "取消全选" else "全选",
                ) {
                    AnimatedContent(
                        targetState = allSelected,
                        transitionSpec = {
                            (fadeIn(tween(150)) + scaleIn(initialScale = 0.84f, animationSpec = tween(150))) togetherWith
                                (fadeOut(tween(100)) + scaleOut(targetScale = 0.84f, animationSpec = tween(100)))
                        },
                        contentAlignment = Alignment.Center,
                        label = "folderImportSelectAllIcon",
                    ) { isAll ->
                        Icon(
                            imageVector = if (isAll) SquartorIcons.CheckCircle else SquartorIcons.SelectAll,
                            contentDescription = null,
                            tint = if (isAll) {
                                orbAccentTint
                            } else {
                                orbIconTint.copy(alpha = orbIconTint.alpha * selectAllIconAlpha)
                            },
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderImportCoverGridTile(
    cand: FolderScanCandidate,
    isChecked: Boolean,
    alreadyOnShelf: Boolean,
    isEpub: Boolean,
    coverBitmap: ImageBitmap?,
    hasAttemptedDecode: Boolean,
    wasPreCached: Boolean,
    skeletonBrush: Brush,
    palette: AppPalette,
    accentSolidFill: Color,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val isDark = !palette.isLight
    val coverCorner = SquartorRadius.CoverGrid
    val coverShape = FolderImportCoverShape
    val sizeLabel = remember(cand.sizeBytes) { formatCandidateFileSize(cand.sizeBytes) }
    val formatLabel = remember(cand.format) { cand.format.uppercase(Locale.ROOT) }
    val coverVisualState = resolveFolderCoverVisualState(
        isEpub = isEpub,
        hasBitmap = coverBitmap != null,
        hasAttemptedDecode = hasAttemptedDecode,
    )

    val isInstantCachedCover = wasPreCached && coverBitmap != null
    val coverRevealAlpha = if (isInstantCachedCover) {
        null
    } else {
        remember(cand.id) { Animatable(0f) }.also { anim ->
            LaunchedEffect(cand.id, coverBitmap != null) {
                if (coverBitmap != null && anim.value < 0.999f) {
                    anim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = SquartorMotion.ContentFadeInMs, easing = FastOutSlowInEasing),
                    )
                }
            }
        }
    }
    val isInstantNoCover = !isEpub || (wasPreCached && coverBitmap == null)
    val noCoverFallbackAlpha = if (isInstantNoCover) {
        null
    } else {
        remember(cand.id, isEpub) { Animatable(0f) }.also { anim ->
            LaunchedEffect(cand.id, coverVisualState) {
                if (coverVisualState == FolderCoverVisualState.NoCover && anim.value < 0.999f) {
                    anim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    )
                }
            }
        }
    }

    val selectedProgressState = animateFloatAsState(
        targetValue = if (isChecked) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "folderImportTileSelected",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassPressable(
                onClick = onToggle,
                shape = coverShape,
                tier = GlassPressTier.Row,
                enabled = enabled,
                haptic = null,
                isDarkSurface = isDark,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.71f)
                .clip(coverShape)
                .background(skeletonBrush)
                .drawWithContent {
                    drawContent()
                    val selP = selectedProgressState.value
                    if (selP > 0.01f) {
                        val strokePx = 1.8.dp.toPx()
                        val half = strokePx * 0.5f
                        val r = (coverCorner.toPx() - half).coerceAtLeast(0f)
                        drawRoundRect(
                            color = accentSolidFill.copy(alpha = selP),
                            topLeft = Offset(half, half),
                            size = Size(size.width - strokePx, size.height - strokePx),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = strokePx),
                        )
                    }
                },
        ) {
            if (coverVisualState == FolderCoverVisualState.NoCover) {
                UnifiedTypographicBookCover(
                    title = cand.displayTitle,
                    palette = palette,
                    isCompact = false,
                    fontSize = 11.5.sp,
                    lineHeight = 14.5.sp,
                    maxLines = 3,
                    contentPadding = 8.dp,
                    formatLabel = formatLabel,
                    bookId = cand.id,
                    contentAlphaProvider = { noCoverFallbackAlpha?.value ?: 1f },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (coverBitmap != null) {
                Image(
                    bitmap = coverBitmap,
                    contentDescription = cand.displayTitle,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Medium,
                    modifier = if (coverRevealAlpha != null) {
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = coverRevealAlpha.value }
                    } else {
                        Modifier.fillMaxSize()
                    },
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .drawBehind {
                        drawCircle(
                            color = lerpColor(
                                Color.Black.copy(alpha = 0.42f),
                                accentSolidFill,
                                selectedProgressState.value,
                            ),
                        )
                    }
                    .border(
                        width = 1.6.dp,
                        color = Color.White.copy(alpha = 0.94f),
                        shape = CircleShape,
                    ),
            ) {
                Icon(
                    imageVector = SquartorIcons.Check,
                    contentDescription = null,
                    tint = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(accentSolidFill),
                    modifier = Modifier
                        .size(13.dp)
                        .graphicsLayer {
                            val selP = selectedProgressState.value
                            alpha = selP
                            val cs = 0.65f + 0.35f * selP
                            scaleX = cs
                            scaleY = cs
                        },
                )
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
            color = palette.text,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = "$formatLabel · $sizeLabel",
            color = palette.muted,
            fontSize = 10.sp,
            maxLines = 1,
            style = TextStyle(
                fontFamily = LocalSquartorUiFontFamily.current,
                fontFeatureSettings = "tnum",
            ),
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
    return String.format(Locale.US, "%.1f MB", mb)
}
