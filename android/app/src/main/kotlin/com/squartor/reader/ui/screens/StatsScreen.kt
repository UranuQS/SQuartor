package com.squartor.reader.ui.screens

import android.graphics.Camera as AndroidCamera3D
import android.graphics.Matrix as AndroidMatrix
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.util.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.invalidateSemantics
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.squartor.reader.AmbientSubpageBackground
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
import com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW
import com.squartor.reader.ui.glass.applyDualFace3DFlipFlatClip
import com.squartor.reader.ui.glass.applyDualFace3DFlipTransform
import com.squartor.reader.ui.glass.drawDualFaceFlipBottomGlow
import com.squartor.reader.ui.glass.drawDualFaceFlipCachedFace
import com.squartor.reader.ui.glass.drawDualFaceFlipStageBackdrop
import com.squartor.reader.ui.glass.drawDualFaceFlipSubtleBevelLighting
import com.squartor.reader.ui.glass.drawDualFaceFlipTopSkylight
import com.squartor.reader.ui.glass.dualFace3DFlipAnimationSpec
import com.squartor.reader.ui.glass.dualFaceFlipParkWhenHidden
import com.squartor.reader.ui.glass.rememberDualFaceFlipCacheController
import com.squartor.reader.ui.glass.rememberDualFaceFlipCardShape
import com.squartor.reader.ui.glass.rememberDualFaceFlipVisuals
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.Ios27LiquidSegmentedPill
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27DockRestingPillColorFor
import com.squartor.reader.ui.glass.ios27DockRestingPillStrokeColorFor
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsScreen(
    books: List<BookEntry>,
    dailyTotals: Map<String, Int>,
    bookStats: Map<String, Map<String, Int>>,
    palette: AppPalette,
    onOpenBook: (BookEntry) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenDetail: () -> Unit,
    onSavePosterImage: ((ByteArray, String) -> Unit)? = null,
    sharedBackdrop: GlassBackdrop? = null,
    @Suppress("UNUSED_PARAMETER") requireDockBackdrop: Boolean = false,
    isVisible: Boolean = true,
    isVisibleState: State<Boolean>? = null,
    onOpenAnnotation: ((BookEntry, Int, Int, Rect?) -> Unit)? = null,
    onDeleteBookmark: ((bookId: String, bookmarkId: String) -> Unit)? = null,
    onDeleteAnnotation: ((bookId: String, annotationId: String) -> Unit)? = null,
    onUpdateGroupBySeries: ((Boolean) -> Unit)? = null,
    annotationsByBook: Map<String, List<ReaderAnnotation>>? = null,
    onTransitionRunningChanged: (Boolean) -> Unit = {},
) {
    val latestIsVisibleParam = rememberUpdatedState(isVisible)
    val resolvedIsVisibleState = remember(isVisibleState) {
        isVisibleState ?: latestIsVisibleParam
    }
    val isDark = !palette.isLight
    val style = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val launchTracker = LocalBookLaunchTracker.current
    val adaptiveChromeHost = LocalStatsAdaptiveChromeHost.current
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current.density
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val today by rememberCurrentLocalDateState()

    // Dual-canvas face state (`PosterWall` ↔ `AnnotationsWall`) synced with `StatsAdaptiveChromeHost`
    val fallbackWallFaceState = remember { mutableStateOf(StatsWallFace.PosterWall) }
    val wallFace = adaptiveChromeHost?.wallFaceState?.value ?: fallbackWallFaceState.value
    val isAnnotationsWall = wallFace == StatsWallFace.AnnotationsWall
    val toggleWallFaceLocal: () -> Unit = {
        if (adaptiveChromeHost != null) {
            adaptiveChromeHost.toggleWallFace()
        } else {
            fallbackWallFaceState.value = if (isAnnotationsWall) {
                StatsWallFace.PosterWall
            } else {
                StatsWallFace.AnnotationsWall
            }
        }
    }

    var granularityOrdinal by rememberSaveable { mutableIntStateOf(0) }
    val granularity = StatsGranularity.entries[granularityOrdinal.coerceIn(0, StatsGranularity.entries.lastIndex)]
    var lastNonAllGranularityOrdinal by rememberSaveable { mutableIntStateOf(0) }
    var periodOffset by rememberSaveable(granularityOrdinal) { mutableIntStateOf(0) }
    var groupBySeries by rememberSaveable { mutableStateOf(style.statsGroupBySeries) }
    LaunchedEffect(style.statsGroupBySeries) {
        if (groupBySeries != style.statsGroupBySeries) {
            groupBySeries = style.statsGroupBySeries
        }
    }

    var selectedSpineIndex by remember(granularity, periodOffset) { mutableStateOf<Int?>(null) }
    var isScrubbing by remember { mutableStateOf(false) }

    // Series drill-down & single-pass GPU transition state (zero 1-frame flash!)
    var activeSeriesDrillDownId by remember(granularity, periodOffset, groupBySeries) {
        mutableStateOf<String?>(null)
    }
    var transitionRequestNonce by remember { mutableIntStateOf(0) }
    var pendingTransitionRequest by remember { mutableStateOf<WallTransitionRequest?>(null) }
    var pendingFocusUnitId by remember { mutableStateOf<String?>(null) }
    var isCameraFocused by remember { mutableStateOf(false) }
    var dismissCameraFocusNonce by remember { mutableIntStateOf(0) }

    // Left morphing Liquid Glass Stats Dashboard with 1-frame atomic handoff (zero blink!)
    var showActivitySheet by remember { mutableStateOf(false) }
    var showAnnotPeriodMenu by remember { mutableStateOf(false) }
    LaunchedEffect(isAnnotationsWall) {
        showAnnotPeriodMenu = false
    }
    var leftAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    val leftSheetRawPresentingState = remember { mutableStateOf(false) }
    val leftSheetRawOrbVisState = remember { mutableFloatStateOf(1f) }
    var leftSheetCommittedPresenting by remember { mutableStateOf(false) }
    val leftSheetCommittedOrbVisState = remember { mutableFloatStateOf(1f) }

    LaunchedEffect(sharedTopChromeHost) {
        snapshotFlow { leftSheetRawPresentingState.value to leftSheetRawOrbVisState.floatValue }
            .collect { (rawPres, rawVis) ->
                if (rawPres && !leftSheetCommittedPresenting) {
                    // Defer hiding left capsule by 1 frame so VitroPopoverOverlayHost paints its first glass frame atomically!
                    androidx.compose.runtime.withFrameNanos { }
                }
                leftSheetCommittedPresenting = rawPres
                leftSheetCommittedOrbVisState.floatValue = rawVis
                if (sharedTopChromeHost != null && sharedTopChromeHost.tab2LeftPillHidden != rawPres) {
                    sharedTopChromeHost.tab2LeftPillHidden = rawPres
                }
            }
    }

    // Right export Liquid Glass Popover with 1-frame atomic handoff (zero blink!)
    var showExportMenu by remember { mutableStateOf(false) }
    var exportAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    val exportRawPresentingState = remember { mutableStateOf(false) }
    val exportRawOrbVisState = remember { mutableFloatStateOf(1f) }
    var exportCommittedPresenting by remember { mutableStateOf(false) }
    val exportCommittedOrbVisState = remember { mutableFloatStateOf(1f) }

    LaunchedEffect(sharedTopChromeHost) {
        snapshotFlow { exportRawPresentingState.value to exportRawOrbVisState.floatValue }
            .collect { (rawPres, rawVis) ->
                if (rawPres && !exportCommittedPresenting) {
                    androidx.compose.runtime.withFrameNanos { }
                }
                exportCommittedPresenting = rawPres
                exportCommittedOrbVisState.floatValue = rawVis
                if (sharedTopChromeHost != null && sharedTopChromeHost.tab2ExportMenuHidden != rawPres) {
                    sharedTopChromeHost.tab2ExportMenuHidden = rawPres
                }
            }
    }

    val publishLeftSheetPresenting: (Boolean) -> Unit = { presenting ->
        leftSheetRawPresentingState.value = presenting
        if (!presenting) {
            leftSheetCommittedPresenting = false
            leftSheetCommittedOrbVisState.floatValue = 1f
            if (sharedTopChromeHost != null && sharedTopChromeHost.tab2LeftPillHidden) {
                sharedTopChromeHost.tab2LeftPillHidden = false
            }
        }
    }
    val publishLeftSheetOrbVis: (Float) -> Unit = { vis ->
        leftSheetRawOrbVisState.floatValue = vis
        if (vis >= 0.99f) {
            leftSheetCommittedOrbVisState.floatValue = 1f
            leftSheetCommittedPresenting = false
            if (sharedTopChromeHost != null && sharedTopChromeHost.tab2LeftPillHidden) {
                sharedTopChromeHost.tab2LeftPillHidden = false
            }
        } else if (leftSheetCommittedPresenting) {
            leftSheetCommittedOrbVisState.floatValue = vis
        }
    }
    val publishExportPresenting: (Boolean) -> Unit = { presenting ->
        exportRawPresentingState.value = presenting
        if (!presenting) {
            exportCommittedPresenting = false
            exportCommittedOrbVisState.floatValue = 1f
            if (sharedTopChromeHost != null && sharedTopChromeHost.tab2ExportMenuHidden) {
                sharedTopChromeHost.tab2ExportMenuHidden = false
            }
        }
    }
    val publishExportOrbVis: (Float) -> Unit = { vis ->
        exportRawOrbVisState.floatValue = vis
        if (vis >= 0.99f) {
            exportCommittedOrbVisState.floatValue = 1f
            exportCommittedPresenting = false
            if (sharedTopChromeHost != null && sharedTopChromeHost.tab2ExportMenuHidden) {
                sharedTopChromeHost.tab2ExportMenuHidden = false
            }
        } else if (exportCommittedPresenting) {
            exportCommittedOrbVisState.floatValue = vis
        }
    }

    var posterFeedbackToast by remember { mutableStateOf<String?>(null) }

    // Single unified light/dark chrome polarity across ALL 3 Stats chrome bars
    // (Top Bar + Status Bar, Bottom Mini-Dock, Bottom Main Dock & opened Dashboard/Export popovers)
    // so the top, middle, and bottom chrome NEVER split into jarring mixed light/dark states!
    var unifiedChromeIsLight by remember(palette.isLight) { mutableStateOf(false) }
    val topZoneLumState = remember { mutableFloatStateOf(0.25f) }
    val miniDockZoneLumState = remember { mutableFloatStateOf(0.25f) }
    val mainDockZoneLumState = remember { mutableFloatStateOf(0.25f) }
    val targetTopZoneLumState = remember { mutableFloatStateOf(0.25f) }
    val targetMiniDockZoneLumState = remember { mutableFloatStateOf(0.25f) }
    val targetMainDockZoneLumState = remember { mutableFloatStateOf(0.25f) }

    LaunchedEffect(posterFeedbackToast) {
        if (posterFeedbackToast != null) {
            delay(2200L)
            posterFeedbackToast = null
        }
    }

    // Keep heavy 165-book period snapshot bucketing & top-level StatsScreen completely decoupled from
    // global `CoverAssetCache.versionTick` so cold-start Home/Shelf thumbnail completions NEVER
    // recompose the 1,700-line StatsScreen or rebuild snapshots on the UI thread!
    val periodSnapshotCache = remember(today, books, dailyTotals, bookStats, palette) {
        HashMap<Long, PosterWallPeriodSnapshot>(8)
    }
    val snapshot = remember(granularity, periodOffset, periodSnapshotCache) {
        val cacheKey = (granularity.ordinal.toLong() shl 32) or (periodOffset.toLong() and 0xFFFFFFFFL)
        periodSnapshotCache.getOrPut(cacheKey) {
            buildPosterWallSnapshot(
                granularity = granularity,
                periodOffset = periodOffset,
                today = today,
                books = books,
                dailyTotals = dailyTotals,
                bookStats = bookStats,
                palette = palette,
            )
        }
    }

    val topLevelUnits = remember(snapshot, groupBySeries) { snapshot.unitsFor(groupBySeries) }
    val drilledSeriesUnits = remember(snapshot, activeSeriesDrillDownId) {
        activeSeriesDrillDownId?.let { snapshot.seriesSubUnitsBySeriesId[it] }
    }
    val activeUnits = drilledSeriesUnits ?: topLevelUnits
    val activeSeriesTitle = remember(snapshot, activeSeriesDrillDownId) {
        activeSeriesDrillDownId?.let { snapshot.seriesTitleBySeriesId[it] }
    }
    val unitById = remember(activeUnits) { activeUnits.associateBy { it.id } }

    // Warm lightweight thumbs & 3x3 luminance grids for visible books AND series members BEFORE tap
    // (prioritizing top visible series with up to 36 volumes so tapping a 26-volume series hits 100%
    // memory cache with ZERO mid-flip disk decode / coverTick recomposition storms!).
    val wallWarmBooks = remember(snapshot, activeUnits, topLevelUnits, groupBySeries) {
        buildList {
            activeUnits.take(40).forEach { add(it.leadBook) }
            if (groupBySeries) {
                topLevelUnits.take(8).forEach { unit ->
                    snapshot.seriesSubUnitsBySeriesId[unit.id]?.take(36)?.forEach { add(it.leadBook) }
                }
                snapshot.seriesSubUnitsBySeriesId.values.forEach { subs ->
                    subs.take(12).forEach { add(it.leadBook) }
                }
            }
            snapshot.rankedSingleBooks.take(24).forEach { add(it.leadBook) }
        }.filter { !it.coverPath.isNullOrBlank() }.distinctBy { it.id }
    }
    val primaryVisibleWarmBooks = remember(activeUnits) {
        activeUnits.take(18)
            .map { it.leadBook }
            .filter { !it.coverPath.isNullOrBlank() }
            .distinctBy { it.id }
    }
    LaunchedEffect(wallWarmBooks, primaryVisibleWarmBooks, resolvedIsVisibleState) {
        if (wallWarmBooks.isEmpty()) return@LaunchedEffect
        snapshotFlow { resolvedIsVisibleState.value }.distinctUntilChanged().collectLatest { visible ->
            if (visible) {
                // Phase 1 (immediate): decode ONLY missing visible wall thumbs without extended assets
                // so the first frame of tapping Stats avoids fighting heavy raw-cover/luma decodes!
                val missingFast = primaryVisibleWarmBooks.filter { CoverAssetCache.getThumb(it.id) == null }
                if (missingFast.isNotEmpty()) {
                    CoverAssetCache.preloadBooks(
                        books = missingFast,
                        includeExtendedAssets = false,
                        coalesceBatchUpdates = true,
                        isHomeRelevant = false,
                    )
                }
                // Phase 2 (after tab-slide settles): upgrade extended luminance/series assets quietly.
                delay(380L)
                if (!resolvedIsVisibleState.value) return@collectLatest
                CoverAssetCache.preloadBooks(
                    books = wallWarmBooks,
                    includeExtendedAssets = true,
                    coalesceBatchUpdates = true,
                    isHomeRelevant = false,
                )
            } else {
                // While hidden on Tab 0 cold start, NEVER fight Home Stage 1/2 at t=0;
                // gently prewarm top 12 weekly thumbs only after Home settles.
                delay(480L)
                val missingIdle = primaryVisibleWarmBooks.take(12).filter { CoverAssetCache.getThumb(it.id) == null }
                if (missingIdle.isNotEmpty()) {
                    CoverAssetCache.preloadBooks(
                        books = missingIdle,
                        includeExtendedAssets = false,
                        coalesceBatchUpdates = true,
                        isHomeRelevant = false,
                    )
                }
            }
        }
    }

    val latestOnTransitionRunningChangedState = rememberUpdatedState(onTransitionRunningChanged)
    var isPosterWallTransitionRunning by remember { mutableStateOf(false) }
    fun performSeriesFlip(
        targetSeriesId: String?,
        originPx: Offset,
        playHaptic: Boolean,
    ) {
        showActivitySheet = false
        selectedSpineIndex = null
        isScrubbing = false
        dismissCameraFocusNonce++
        if (playHaptic) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        transitionRequestNonce++
        pendingTransitionRequest = WallTransitionRequest(
            kind = WallTransitionKind.SeriesCardFlip,
            direction = if (targetSeriesId != null) 1f else -1f,
            originPx = originPx,
            nonce = transitionRequestNonce,
        )
        activeSeriesDrillDownId = targetSeriesId
    }
    val requestSeriesFlip: (String?, Offset) -> Unit = { targetSeriesId, originPx ->
        performSeriesFlip(targetSeriesId, originPx, playHaptic = true)
    }

    // System BackHandlers are isolated in `StatsBackHandlersHost` below so toggling
    // `resolvedIsVisibleState` on Frame 0 of tapping Tab 2 NEVER recomposes the 1,700-line StatsScreen!

    // Dismiss poster-wall transient sheets whenever flipping into AnnotationsWall
    LaunchedEffect(isAnnotationsWall) {
        if (isAnnotationsWall) {
            showActivitySheet = false
            showExportMenu = false
            selectedSpineIndex = null
            isScrubbing = false
            isCameraFocused = false
            dismissCameraFocusNonce++
        }
    }

    // Library-wide highlights/notes loader & optimistic delete tracking for AnnotationsWall
    var loadedAnnotationsByBook by remember { mutableStateOf<Map<String, List<ReaderAnnotation>>>(emptyMap()) }
    var loadedColorSemantics by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var localDeletedBookmarkKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var localDeletedAnnotationKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var annotationsNowMillis by remember { mutableStateOf((System.currentTimeMillis() / 60_000L) * 60_000L) }
    val diskLoadTracker = remember {
        object {
            var lastBooks: List<BookEntry>? = null
            var lastUptimeMs: Long = -60_000L
        }
    }

    LaunchedEffect(books, annotationsByBook) {
        snapshotFlow { resolvedIsVisibleState.value }.distinctUntilChanged().collectLatest { vis ->
            if (!vis) return@collectLatest
            val nowUptime = SystemClock.uptimeMillis()
            val bucketNow = (System.currentTimeMillis() / 60_000L) * 60_000L
            if (annotationsNowMillis != bucketNow) {
                annotationsNowMillis = bucketNow
            }
            val alreadyFresh = diskLoadTracker.lastBooks === books &&
                (nowUptime - diskLoadTracker.lastUptimeMs) in 0L until 15_000L
            if (alreadyFresh) return@collectLatest
            // Wait until tab-slide settles so rapid Tab 0/1 <-> Tab 2 switching never triggers
            // 73-book disk scans or synchronous library aggregation mid-animation.
            delay(280L)
            if (!resolvedIsVisibleState.value) return@collectLatest
            diskLoadTracker.lastBooks = books
            diskLoadTracker.lastUptimeMs = SystemClock.uptimeMillis()
            if (annotationsByBook == null) {
                val freshAnns = loadLibraryAnnotationsFromDisk(books)
                if (freshAnns != loadedAnnotationsByBook) {
                    loadedAnnotationsByBook = freshAnns
                }
            }
            val freshSemantics = loadStatsColorSemanticsFromDisk(context, books)
            if (freshSemantics != loadedColorSemantics) {
                loadedColorSemantics = freshSemantics
            }
        }
    }

    val effectiveBooksForAnnotations = remember(books, localDeletedBookmarkKeys) {
        if (localDeletedBookmarkKeys.isEmpty()) {
            books
        } else {
            books.map { b ->
                if (b.bookmarks.none { "${b.id}:${it.id}" in localDeletedBookmarkKeys }) {
                    b
                } else {
                    b.copy(bookmarks = b.bookmarks.filterNot { "${b.id}:${it.id}" in localDeletedBookmarkKeys })
                }
            }
        }
    }
    val effectiveAnnotationsByBook = remember(annotationsByBook, loadedAnnotationsByBook, localDeletedAnnotationKeys) {
        val base = annotationsByBook ?: loadedAnnotationsByBook
        if (localDeletedAnnotationKeys.isEmpty()) {
            base
        } else {
            base.mapValues { (bookId, list) ->
                list.filterNot { "$bookId:${it.id}" in localDeletedAnnotationKeys }
            }
        }
    }

    // Defer synchronous library-wide annotation scanning while viewing the PosterWall so switching
    // `周 / 月 / 年 / 全部` on PosterWall incurs ZERO annotation aggregation overhead on the UI thread.
    val periodAnnotationsAgg = remember(
        isAnnotationsWall,
        effectiveBooksForAnnotations,
        effectiveAnnotationsByBook,
        granularity,
        periodOffset,
        annotationsNowMillis,
    ) {
        if (!isAnnotationsWall) {
            StatsAnnotationsAggregation(
                items = emptyList(),
                summary = StatsAnnotationsSummary(0, 0, 0, 0),
                availableBooks = emptyList(),
            )
        } else {
            aggregateLibraryAnnotations(
                books = effectiveBooksForAnnotations,
                granularity = granularity,
                nowMillis = annotationsNowMillis,
                annotationsByBook = effectiveAnnotationsByBook,
                periodOffset = periodOffset,
            )
        }
    }
    var activeWallExportItems by remember(granularity, periodOffset) {
        mutableStateOf<List<StatsAnnotationWallItem>?>(null)
    }
    val annotationsSummaryBadgeNow = remember(periodAnnotationsAgg.summary) {
        val summary = periodAnnotationsAgg.summary
        if (summary.totalItemCount > 0) {
            "${summary.totalItemCount} 条 · ${summary.bookCount} 本书"
        } else {
            ""
        }
    }
    val exportAnnotationsMarkdownAction = {
        val itemsToExport = activeWallExportItems ?: periodAnnotationsAgg.items
        if (itemsToExport.isEmpty()) {
            posterFeedbackToast = "当前筛选下暂无标注可导出"
        } else {
            val md = buildAnnotationsMarkdownExport(
                items = itemsToExport,
                periodLabel = snapshot.periodLabel,
                colorSemantics = loadedColorSemantics,
            )
            clipboard.setText(AnnotatedString(md))
            posterFeedbackToast = "已复制 ${itemsToExport.size} 条 Markdown 标注到剪贴板"
        }
    }
    val latestExportAnnotationsAction by rememberUpdatedState(exportAnnotationsMarkdownAction)
    val stableExportAnnotationsAction = remember { { latestExportAnnotationsAction() } }

    // Dismiss transient dashboard/export overlays cleanly whenever user navigates away from Stats tab
    LaunchedEffect(resolvedIsVisibleState) {
        snapshotFlow { resolvedIsVisibleState.value }.distinctUntilChanged().collect { vis ->
            if (!vis) {
                showActivitySheet = false
                showExportMenu = false
                selectedSpineIndex = null
                isScrubbing = false
            }
        }
    }

    // Pure full-bleed showcase mode in `All` granularity (PosterWall ONLY — NEVER on AnnotationsWall so
    // Top Chrome + Dock `+ ↔ ⇄` Switch Orb stay visible and accessible across every period including `全部`!)
    val isPureAllShowcase = !isAnnotationsWall &&
        granularity == StatsGranularity.All &&
        activeUnits.isNotEmpty() &&
        activeSeriesDrillDownId == null

    LaunchedEffect(adaptiveChromeHost, isPureAllShowcase) {
        snapshotFlow { resolvedIsVisibleState.value }.distinctUntilChanged().collect { vis ->
            if (adaptiveChromeHost != null) {
                adaptiveChromeHost.pureAllShowcaseModeState.value = vis && isPureAllShowcase
            }
        }
    }
    LaunchedEffect(isPureAllShowcase) {
        if (isPureAllShowcase) {
            showActivitySheet = false
            showExportMenu = false
            selectedSpineIndex = null
            isScrubbing = false
        }
    }

    if (adaptiveChromeHost != null) {
        val hasPosterCovers = activeUnits.isNotEmpty()
        SideEffect {
            if (adaptiveChromeHost.hasPosterWallContentState.value != hasPosterCovers) {
                adaptiveChromeHost.hasPosterWallContentState.value = hasPosterCovers
            }
            if (adaptiveChromeHost.annotationsSummaryBadgeState.value != annotationsSummaryBadgeNow) {
                adaptiveChromeHost.annotationsSummaryBadgeState.value = annotationsSummaryBadgeNow
            }
            if (adaptiveChromeHost.onExportAnnotationsMarkdown !== stableExportAnnotationsAction) {
                adaptiveChromeHost.onExportAnnotationsMarkdown = stableExportAnnotationsAction
            }
        }
    }

    // Plan 5B (Apple Photos full-bleed poster wall rule):
    // Whenever full-bleed PosterWall covers are displayed, lock Top Chrome, Mini-Dock, Main Dock, Status Bar &
    // Dashboard sheet to refined Dark Smoked Liquid Glass (100% legible over bright anime artwork).
    // Empty PosterWall AND AnnotationsWall follow system Light/Dark polarity cleanly across all 3 material tiers.
    LaunchedEffect(adaptiveChromeHost, activeUnits.isEmpty(), isCameraFocused, surfaceMaterial.usesRealtimeBackdrop, style.statsEchoCoverFilter) {
        val defaultWallLum = if (style.statsEchoCoverFilter == com.squartor.reader.model.StatsEchoCoverFilter.mangaBw) 0.46f else 0.34f
        snapshotFlow {
            val vis = resolvedIsVisibleState.value
            val backFace = adaptiveChromeHost?.wallFlipProgressState?.floatValue?.let { it >= 0.5f } ?: isAnnotationsWall
            vis to backFace
        }.distinctUntilChanged().collect { (vis, backFace) ->
            if (adaptiveChromeHost != null) {
                if (vis && !backFace && activeUnits.isNotEmpty() && surfaceMaterial.usesRealtimeBackdrop) {
                    adaptiveChromeHost.statusBarIsLightOverrideState.value = false
                    adaptiveChromeHost.dockIsLightOverrideState.value = false
                    if (adaptiveChromeHost.dockZoneLuminanceState.floatValue < 0f) {
                        adaptiveChromeHost.dockZoneLuminanceState.floatValue = defaultWallLum
                    }
                } else {
                    adaptiveChromeHost.statusBarIsLightOverrideState.value = null
                    adaptiveChromeHost.dockIsLightOverrideState.value = null
                    adaptiveChromeHost.dockZoneLuminanceState.floatValue = -1f
                }
            }
        }
    }
    DisposableEffect(adaptiveChromeHost) {
        onDispose {
            adaptiveChromeHost?.statusBarIsLightOverrideState?.value = null
            adaptiveChromeHost?.dockIsLightOverrideState?.value = null
            adaptiveChromeHost?.dockZoneLuminanceState?.floatValue = -1f
            adaptiveChromeHost?.pureAllShowcaseModeState?.value = false
            adaptiveChromeHost?.wallFlipProgressState?.floatValue = 0f
            adaptiveChromeHost?.annotationsSummaryBadgeState?.value = ""
            adaptiveChromeHost?.onExportAnnotationsMarkdown = null
        }
    }

    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    // Exact 1:1 rhythmic vertical geometry matching Main Navigation Dock <-> Mini-Dock <-> Expanded Stats Sheet!
    val mainDockBottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(bottomInset)
    val mainDockTopFromBottom = mainDockBottom + 62.dp
    val dockGapDp = 12.dp
    val miniDockHeightDp = 44.dp
    val miniDockOverflowPadDp = 18.dp
    val miniDockOuterBottomPad = (mainDockTopFromBottom + dockGapDp - miniDockOverflowPadDp).coerceAtLeast(0.dp)
    val miniDockVisibleTopFromBottom = mainDockTopFromBottom + dockGapDp + miniDockHeightDp
    val expandedStatsSheetBottomClearance = miniDockVisibleTopFromBottom + dockGapDp
    val pureAllMiniDockBottom = mainDockBottom
    val activeMiniDockBottomDp = if (isPureAllShowcase) pureAllMiniDockBottom else (mainDockTopFromBottom + dockGapDp)
    val activeMiniDockTopClearanceDp = activeMiniDockBottomDp + miniDockHeightDp + dockGapDp

    val vitroBackdrop = sharedBackdrop ?: rememberGlassBackdrop()
    val effectiveBackdrop = if (powerSave || !surfaceMaterial.usesRealtimeBackdrop) null else vitroBackdrop
    val statsBackdropLayer = remember(effectiveBackdrop) {
        effectiveBackdrop?.let { com.squartor.reader.extractVitroBackdropLayer(it) }
    }
    val statsOverlayBackdropActive = (
        showActivitySheet ||
            showAnnotPeriodMenu ||
            leftSheetRawPresentingState.value ||
            showExportMenu ||
            exportRawPresentingState.value
        ) && effectiveBackdrop != null && !powerSave
    // Promote Stats poster-wall backdrop to Offscreen strictly while the full-height Dashboard or Export
    // Vitro overlay is open/animating so 144Hz morph frames sample ONE cached GPU texture instead of
    // replaying 30-50 book covers per Vitro pass; reset immediately to Auto on dismiss/dispose.
    SideEffect {
        val layer = statsBackdropLayer ?: return@SideEffect
        val targetStrategy = if (statsOverlayBackdropActive) {
            androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        } else {
            androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
        }
        if (layer.compositingStrategy != targetStrategy) {
            layer.compositingStrategy = targetStrategy
        }
    }
    DisposableEffect(statsBackdropLayer) {
        onDispose {
            statsBackdropLayer?.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
        }
    }
    val rootHandlesBottomAmbient = LocalRootHandlesBottomAmbient.current
    val needStatsBackdrop = if (rootHandlesBottomAmbient || sharedBackdrop != null) {
        true
    } else {
        resolvedIsVisibleState.value
    }

    val activeSpine = selectedSpineIndex?.let { snapshot.spines.getOrNull(it) }
    val scrubbedBookIds = activeSpine?.bookIds?.takeIf { it.isNotEmpty() }
    val displayHeroSeconds = activeSpine?.totalSeconds ?: snapshot.totalSeconds

    val navigatePeriod: (Int) -> Unit = { delta ->
        if (granularity != StatsGranularity.All) {
            val next = (periodOffset + delta).coerceAtMost(0)
            if (next != periodOffset) {
                selectedSpineIndex = null
                dismissCameraFocusNonce++
                activeSeriesDrillDownId = null
                periodOffset = next
            }
        }
    }

    val selectGranularity: (StatsGranularity) -> Unit = { next ->
        if (next != granularity) {
            if (next != StatsGranularity.All) {
                lastNonAllGranularityOrdinal = next.ordinal
            }
            selectedSpineIndex = null
            isScrubbing = false
            dismissCameraFocusNonce++
            showActivitySheet = false
            showAnnotPeriodMenu = false
            showExportMenu = false
            if (!isAnnotationsWall) {
                transitionRequestNonce++
                pendingTransitionRequest = WallTransitionRequest(
                    kind = WallTransitionKind.TierZoomMorph,
                    direction = if (next.ordinal > granularity.ordinal) 1f else -1f,
                    originPx = Offset(view.width * 0.5f, view.height * 0.5f),
                    nonce = transitionRequestNonce,
                )
            }
            granularityOrdinal = next.ordinal
            periodOffset = 0
        }
    }

    // Isolated BackHandlers scope (reads `resolvedIsVisibleState.value` without recomposing StatsScreen on Frame 0!)
    StatsBackHandlersHost(
        resolvedIsVisibleState = resolvedIsVisibleState,
        isCameraFocused = isCameraFocused,
        isAnnotationsWall = isAnnotationsWall,
        hasActiveSeriesDrillDown = activeSeriesDrillDownId != null,
        isPureAllShowcase = isPureAllShowcase,
        onDismissCameraFocus = { dismissCameraFocusNonce++ },
        onExitSeriesDrillDown = {
            performSeriesFlip(null, Offset(view.width * 0.5f, view.height * 0.45f), playHaptic = false)
        },
        onToggleWallFace = toggleWallFaceLocal,
        onExitPureAllShowcase = { selectGranularity(StatsGranularity.entries[lastNonAllGranularityOrdinal]) },
    )

    val triggerPosterExport: (Boolean) -> Unit = { hideTitles ->
        showExportMenu = false
        val saveHandler = onSavePosterImage
        if (saveHandler == null || activeUnits.isEmpty()) {
            posterFeedbackToast = if (activeUnits.isEmpty()) "当前时间段暂无封面可导出" else "当前页面暂不支持导出"
        } else {
            posterFeedbackToast = "正在生成完整封面海报墙…"
            val inputs = activeUnits.map { u ->
                val aspect = CoverAssetCache.resolveCoverAspect(u.leadBook, CoverAssetCache.getThumb(u.leadBook.id))
                UncroppedPosterInput(u.id, u.seconds.coerceAtLeast(1), aspect)
            }
            val specs = HashMap<String, PosterTileSpec>(activeUnits.size)
            for (u in activeUnits) {
                specs[u.id] = PosterTileSpec(
                    id = u.id,
                    title = u.displayTitle,
                    author = u.author,
                    coverPath = u.leadBook.coverPath,
                    seconds = u.seconds,
                    fallbackArgb = u.spineColor.toArgb(),
                    volumeCount = u.volumeCount,
                )
            }
            val periodHeadline = activeSeriesTitle ?: snapshot.periodLabel
            val durationLine = formatPlainDuration(snapshot.totalSeconds)
            val subLine = if (activeSeriesTitle != null) {
                "系列共 ${activeUnits.size} 卷"
            } else {
                "${activeUnits.size} ${if (groupBySeries) "个系列" else "本书"} · 连续 ${snapshot.currentStreakDays} 天"
            }
            val accentColorArgb = snapshot.leadBookColor.toArgb()
            scope.launch {
                val pngBytes = withContext(Dispatchers.Default) {
                    runCatching {
                        StatsPosterExportRenderer.renderPng(
                            periodTitle = periodHeadline,
                            durationHeadline = durationLine,
                            subtitleText = subLine,
                            inputs = inputs,
                            tileSpecs = specs,
                            isDark = isDark,
                            accentArgb = accentColorArgb,
                            hideTitles = hideTitles,
                        )
                    }.getOrNull()
                }
                if (pngBytes != null) {
                    val fileName = "squartor_poster_wall_${granularity.name.lowercase()}_${System.currentTimeMillis()}.png"
                    saveHandler(pngBytes, fileName)
                    posterFeedbackToast = "已保存完整封面海报到相册"
                } else {
                    posterFeedbackToast = "生成海报失败"
                }
            }
        }
    }

    // Share ONE MutableFloatState (`adaptiveChromeHost.wallFlipProgressState`) synchronously across
    // StatsScreen's 3D card and MainSharedTopBar's floating capsules (matching ReadingNowScreen 1:1!)
    // so both rotate with the exact same angle on every single 144Hz frame — ZERO 1-2 frame lag,
    // ZERO detached "floating wing" capsules, and ZERO vanished frames at the 90deg midpoint!
    val fallbackWallFlipProgressState = remember {
        mutableFloatStateOf(
            androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
                if (isAnnotationsWall) 1f else 0f
            },
        )
    }
    val wallFlipProgressState = adaptiveChromeHost?.wallFlipProgressState ?: fallbackWallFlipProgressState
    val wallFlipAnim = remember(wallFlipProgressState) {
        Animatable(
            androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
                wallFlipProgressState.floatValue
            },
        )
    }
    LaunchedEffect(wallFlipProgressState, isAnnotationsWall, powerSave) {
        val target = if (isAnnotationsWall) 1f else 0f
        if (powerSave || abs(wallFlipAnim.value - target) <= 0.0005f) {
            wallFlipAnim.snapTo(target)
            if (wallFlipProgressState.floatValue != target) {
                wallFlipProgressState.floatValue = target
            }
            return@LaunchedEffect
        }
        wallFlipAnim.animateTo(
            targetValue = target,
            animationSpec = dualFace3DFlipAnimationSpec(powerSave = false),
        ) {
            wallFlipProgressState.floatValue = value
        }
        wallFlipProgressState.floatValue = target
    }
    val isStatsBackVisualActive by remember(wallFlipProgressState) {
        derivedStateOf { wallFlipProgressState.floatValue >= 0.50f }
    }

    val effectiveTopIsLight = if (isStatsBackVisualActive || activeUnits.isEmpty() || !surfaceMaterial.usesRealtimeBackdrop) {
        palette.isLight
    } else {
        false
    }
    val effectiveMiniDockIsLight = effectiveTopIsLight
    val topGlassPalette = remember(palette, effectiveTopIsLight) {
        buildAdaptiveGlassPalette(palette, effectiveTopIsLight)
    }
    val miniDockGlassPalette = topGlassPalette
    val blurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    val targetPanelGlassTint = if (!surfaceMaterial.usesRealtimeBackdrop) {
        if (effectiveTopIsLight) {
            Color(0xFFF7F8FC).copy(alpha = 0.96f)
        } else {
            Color(0xFF1A1C24).copy(alpha = 0.96f)
        }
    } else if (!effectiveTopIsLight) {
        Color(0xFF141722).copy(alpha = (0.56f + blurLevel * 0.24f).coerceIn(0.56f, 0.80f))
    } else {
        val lightEase = 0.12f * blurLevel + 0.28f * blurLevel * blurLevel + 0.60f * blurLevel * blurLevel * blurLevel
        Color(0xFFF9FAFD).copy(alpha = (0.44f + lightEase * 0.36f).coerceIn(0.44f, 0.80f))
    }
    // Panel glass tint animation is scoped strictly inside Layer 2b when the Dashboard sheet is active,
    // preventing 240ms (160+ frames) of full 1,556-line StatsScreen recompositions on every wall flip.
    val showMiniDockState = remember(resolvedIsVisibleState) {
        derivedStateOf { resolvedIsVisibleState.value && !isCameraFocused }
    }

    val toggleActivitySheetAction = {
        if (isAnnotationsWall) {
            showAnnotPeriodMenu = !showAnnotPeriodMenu
        } else {
            dismissCameraFocusNonce++
            val nextOpen = !showActivitySheet
            if (!nextOpen) {
                selectedSpineIndex = null
                isScrubbing = false
            }
            showActivitySheet = nextOpen
        }
    }
    val exitSeriesDrillDownAction = {
        val origin = leftAnchorBounds?.center ?: Offset(view.width * 0.25f, view.height * 0.10f)
        requestSeriesFlip(null, origin)
    }
    val toggleSeriesAction: () -> Unit = {
        dismissCameraFocusNonce++
        showActivitySheet = false
        selectedSpineIndex = null
        isScrubbing = false
        val nextSeries = !groupBySeries
        transitionRequestNonce++
        pendingTransitionRequest = WallTransitionRequest(
            kind = WallTransitionKind.GroupingMorph,
            direction = if (nextSeries) 1f else -1f,
            originPx = Offset(view.width * 0.5f, view.height * 0.5f),
            nonce = transitionRequestNonce,
        )
        if (activeSeriesDrillDownId != null) {
            activeSeriesDrillDownId = null
        }
        groupBySeries = nextSeries
        onUpdateGroupBySeries?.invoke(nextSeries)
    }
    val clickExportAction = {
        dismissCameraFocusNonce++
        showActivitySheet = false
        selectedSpineIndex = null
        isScrubbing = false
        showExportMenu = true
    }

    // Referent-stable callbacks published to SharedTopChromeHost (0 unnecessary root invalidations!)
    val latestToggleActivityAction by rememberUpdatedState(toggleActivitySheetAction)
    val latestExitSeriesAction by rememberUpdatedState(exitSeriesDrillDownAction)
    val latestToggleSeriesAction by rememberUpdatedState(toggleSeriesAction)
    val latestClickExportAction by rememberUpdatedState(clickExportAction)
    val latestSelectGranularity by rememberUpdatedState(selectGranularity)
    val stableHostToggleActivity = remember { { latestToggleActivityAction() } }
    val stableHostExitSeries = remember { { latestExitSeriesAction() } }
    val stableHostToggleSeries = remember { { latestToggleSeriesAction() } }
    val stableHostClickExport = remember { { latestClickExportAction() } }
    val stableHostLeftAnchorBounds = remember { { rect: Rect -> leftAnchorBounds = rect } }
    val stableHostExportAnchorBounds = remember { { rect: Rect -> exportAnchorBounds = rect } }
    val stableHostLeftVisProvider = remember { { leftSheetCommittedOrbVisState.floatValue } }
    val stableHostExportVisProvider = remember { { exportCommittedOrbVisState.floatValue } }
    val stableHostSelectGranularity = remember { { next: StatsGranularity -> latestSelectGranularity(next) } }

    if (sharedTopChromeHost != null) {
        // Read ALL mutable state values in the composition body BEFORE SideEffect so Compose
        // subscribes StatsScreen to every change (reads solely inside SideEffect do NOT trigger recomposition!).
        val durationShortNow = formatCapsuleDuration(snapshot.totalSeconds)
        val seriesVolCountNow = if (activeSeriesTitle != null) activeUnits.size else 0
        val canExportNow = activeUnits.isNotEmpty() && onSavePosterImage != null
        val accentNow = if (effectiveTopIsLight) {
            com.squartor.reader.ui.glass.ios27TopBarIndicatorDotColor(palette)
        } else {
            palette.primarySoft
        }
        val leftPillHiddenNow = leftSheetCommittedPresenting
        val exportMenuHiddenNow = exportCommittedPresenting
        val activityExpandedNow = if (isAnnotationsWall) showAnnotPeriodMenu else showActivitySheet
        val cameraFocusedNow = isCameraFocused
        SideEffect {
            if (sharedTopChromeHost.tab2PeriodLabel != snapshot.periodLabel) {
                sharedTopChromeHost.tab2PeriodLabel = snapshot.periodLabel
            }
            if (sharedTopChromeHost.tab2DurationShort != durationShortNow) {
                sharedTopChromeHost.tab2DurationShort = durationShortNow
            }
            if (sharedTopChromeHost.tab2ActiveSeriesTitle != activeSeriesTitle) {
                sharedTopChromeHost.tab2ActiveSeriesTitle = activeSeriesTitle
            }
            if (sharedTopChromeHost.tab2ActiveSeriesVolumeCount != seriesVolCountNow) {
                sharedTopChromeHost.tab2ActiveSeriesVolumeCount = seriesVolCountNow
            }
            if (sharedTopChromeHost.tab2ActivityExpanded != activityExpandedNow) {
                sharedTopChromeHost.tab2ActivityExpanded = activityExpandedNow
            }
            if (sharedTopChromeHost.tab2GroupBySeries != groupBySeries) {
                sharedTopChromeHost.tab2GroupBySeries = groupBySeries
            }
            if (sharedTopChromeHost.tab2CanExport != canExportNow) {
                sharedTopChromeHost.tab2CanExport = canExportNow
            }
            if (sharedTopChromeHost.tab2TopIsLight != effectiveTopIsLight) {
                sharedTopChromeHost.tab2TopIsLight = effectiveTopIsLight
            }
            if (sharedTopChromeHost.tab2TopGlassPalette != topGlassPalette) {
                sharedTopChromeHost.tab2TopGlassPalette = topGlassPalette
            }
            if (sharedTopChromeHost.tab2AccentColor != accentNow) {
                sharedTopChromeHost.tab2AccentColor = accentNow
            }
            if (sharedTopChromeHost.tab2LeftPillHidden != leftPillHiddenNow) {
                sharedTopChromeHost.tab2LeftPillHidden = leftPillHiddenNow
            }
            if (sharedTopChromeHost.tab2LeftPillVisibilityProvider !== stableHostLeftVisProvider) {
                sharedTopChromeHost.tab2LeftPillVisibilityProvider = stableHostLeftVisProvider
            }
            if (sharedTopChromeHost.tab2ExportMenuHidden != exportMenuHiddenNow) {
                sharedTopChromeHost.tab2ExportMenuHidden = exportMenuHiddenNow
            }
            if (sharedTopChromeHost.tab2ExportVisibilityProvider !== stableHostExportVisProvider) {
                sharedTopChromeHost.tab2ExportVisibilityProvider = stableHostExportVisProvider
            }
            if (sharedTopChromeHost.tab2OnToggleActivitySheet !== stableHostToggleActivity) {
                sharedTopChromeHost.tab2OnToggleActivitySheet = stableHostToggleActivity
            }
            if (sharedTopChromeHost.tab2OnExitSeriesDrillDown !== stableHostExitSeries) {
                sharedTopChromeHost.tab2OnExitSeriesDrillDown = stableHostExitSeries
            }
            if (sharedTopChromeHost.tab2OnLeftAnchorBounds !== stableHostLeftAnchorBounds) {
                sharedTopChromeHost.tab2OnLeftAnchorBounds = stableHostLeftAnchorBounds
            }
            if (sharedTopChromeHost.tab2OnToggleSeries !== stableHostToggleSeries) {
                sharedTopChromeHost.tab2OnToggleSeries = stableHostToggleSeries
            }
            if (sharedTopChromeHost.tab2OnClickExport !== stableHostClickExport) {
                sharedTopChromeHost.tab2OnClickExport = stableHostClickExport
            }
            if (sharedTopChromeHost.tab2OnExportAnchorBounds !== stableHostExportAnchorBounds) {
                sharedTopChromeHost.tab2OnExportAnchorBounds = stableHostExportAnchorBounds
            }
            if (sharedTopChromeHost.tab2Granularity != granularity) {
                sharedTopChromeHost.tab2Granularity = granularity
            }
            if (sharedTopChromeHost.tab2CameraFocused != cameraFocusedNow) {
                sharedTopChromeHost.tab2CameraFocused = cameraFocusedNow
            }
            if (sharedTopChromeHost.tab2BotIsLight != effectiveMiniDockIsLight) {
                sharedTopChromeHost.tab2BotIsLight = effectiveMiniDockIsLight
            }
            if (sharedTopChromeHost.tab2BotGlassPalette != miniDockGlassPalette) {
                sharedTopChromeHost.tab2BotGlassPalette = miniDockGlassPalette
            }
            val useAppSurfaceLum = isStatsBackVisualActive || activeUnits.isEmpty()
            val topLumToPublish = if (useAppSurfaceLum) (if (palette.isLight) 0.94f else 0.08f) else topZoneLumState.floatValue
            if (abs(sharedTopChromeHost.tab2TopLumState.floatValue - topLumToPublish) > 0.005f) {
                sharedTopChromeHost.tab2TopLumState.floatValue = topLumToPublish
            }
            val miniLumToPublish = if (useAppSurfaceLum) (if (palette.isLight) 0.94f else 0.08f) else miniDockZoneLumState.floatValue
            if (abs(sharedTopChromeHost.tab2BotLumState.floatValue - miniLumToPublish) > 0.005f) {
                sharedTopChromeHost.tab2BotLumState.floatValue = miniLumToPublish
            }
            if (sharedTopChromeHost.tab2OnSelectGranularity !== stableHostSelectGranularity) {
                sharedTopChromeHost.tab2OnSelectGranularity = stableHostSelectGranularity
            }
        }
    }

    // Pre-warm AnnotationsWall lazily after 420ms idle on Tab 2 so even the very first tap of `⇄`
    // incurs ZERO mount/recomposition/measureAndLayout spike!
    var hasEverMountedBackFace by remember { mutableStateOf(isAnnotationsWall) }
    if (!hasEverMountedBackFace && isAnnotationsWall) {
        hasEverMountedBackFace = true
    }
    LaunchedEffect(resolvedIsVisibleState) {
        if (hasEverMountedBackFace) return@LaunchedEffect
        snapshotFlow { resolvedIsVisibleState.value }.collect { vis ->
            if (vis && !hasEverMountedBackFace) {
                kotlinx.coroutines.delay(850L)
                if (resolvedIsVisibleState.value) {
                    hasEverMountedBackFace = true
                }
            }
        }
    }
    val latestOnTransitionRunningChanged by rememberUpdatedState(onTransitionRunningChanged)
    val isDualFaceFlipRunning by remember(wallFlipProgressState) {
        derivedStateOf { wallFlipProgressState.floatValue in 0.0015f..0.9985f }
    }
    LaunchedEffect(isDualFaceFlipRunning) {
        latestOnTransitionRunningChanged(isPosterWallTransitionRunning || isDualFaceFlipRunning)
    }
    DisposableEffect(Unit) {
        onDispose { latestOnTransitionRunningChanged(false) }
    }
    val stableOnWallTransitionRunningChanged = remember {
        { running: Boolean ->
            isPosterWallTransitionRunning = running
            latestOnTransitionRunningChangedState.value(running || isDualFaceFlipRunning)
        }
    }
    val flipVisuals = rememberDualFaceFlipVisuals(
        palette = palette,
        isDark = isDark,
        bottomGlowHeightPx = (mainDockBottom.value + 160f) * density,
        topSkylightHeightPx = (topInset.value + 166f) * density,
        densityVal = density,
    )
    val flipCardShape = rememberDualFaceFlipCardShape(
        progressState = wallFlipProgressState,
        densityVal = density,
    )
    val flipCache = rememberDualFaceFlipCacheController()
    LaunchedEffect(activeUnits, granularity, periodOffset, isDark, palette.primary) {
        flipCache.front.dirty = true
        flipCache.back.dirty = true
    }
    LaunchedEffect(resolvedIsVisibleState) {
        snapshotFlow { resolvedIsVisibleState.value }.collect { vis ->
            if (!vis) flipCache.releaseAll()
        }
    }
    val frontFaceInLayoutState = remember(wallFlipProgressState) { derivedStateOf { wallFlipProgressState.floatValue < 0.9985f } }
    val backFaceInLayoutState = remember(wallFlipProgressState) { derivedStateOf { wallFlipProgressState.floatValue > 0.0015f } }
    val frontFaceSemanticsClearedState = remember(wallFlipProgressState) {
        derivedStateOf {
            val t = wallFlipProgressState.floatValue
            (t > 0.005f && t < 0.995f) || t >= 0.5f
        }
    }
    val backFaceSemanticsClearedState = remember(wallFlipProgressState) {
        derivedStateOf {
            val t = wallFlipProgressState.floatValue
            (t > 0.005f && t < 0.995f) || t < 0.5f
        }
    }
    val annotationsCanvasBg = if (isDark) palette.unifiedDarkCanvas else palette.background
    val stageBackdropBaseColor = annotationsCanvasBg

    val latestOnOpenBookCb by rememberUpdatedState(onOpenBook)
    val latestOnOpenAnnotationCb by rememberUpdatedState(onOpenAnnotation)
    val latestOnDeleteBookmarkCb by rememberUpdatedState(onDeleteBookmark)
    val latestOnDeleteAnnotationCb by rememberUpdatedState(onDeleteAnnotation)
    val latestLaunchTrackerCb by rememberUpdatedState(launchTracker)
    val latestRequestSeriesFlipCb by rememberUpdatedState(requestSeriesFlip)
    val latestSelectGranularityCb by rememberUpdatedState(selectGranularity)
    val latestSnapshotPeriodLabel by rememberUpdatedState(snapshot.periodLabel)
    val latestColorSemantics by rememberUpdatedState(loadedColorSemantics)
    val latestIsAnnotationsWall by rememberUpdatedState(isAnnotationsWall)
    val latestHasActiveUnits by rememberUpdatedState(activeUnits.isNotEmpty())
    val latestEchoCoverFilter by rememberUpdatedState(style.statsEchoCoverFilter)

    val stableOnConsumeTransition = remember { { pendingTransitionRequest = null } }
    val stableOnConsumeFocusUnit = remember { { pendingFocusUnitId = null } }
    val stableOnCameraFocusedChanged = remember { { focused: Boolean -> isCameraFocused = focused } }
    val stableOnRequestSeriesFlip = remember {
        { targetSeriesId: String?, originPx: Offset -> latestRequestSeriesFlipCb(targetSeriesId, originPx) }
    }
    val stableOnOpenBookFromFocusedTile = remember {
        { book: BookEntry, liveRectInRoot: Rect? ->
            val tracker = latestLaunchTrackerCb
            if (tracker != null) {
                // Online comics must always enter Detail first, even during a transient frame where
                // the poster tile has no resolved root bounds. Detail can fall back to a centered
                // Hero launch, while routing through onOpenBook here would incorrectly open Reader.
                tracker(book, liveRectInRoot, HeroLandingSlotKind.StatsPosterTile)
            } else {
                latestOnOpenBookCb(book)
            }
        }
    }
    val zoneLumInitializedRef = remember { booleanArrayOf(false) }
    val smoothTopLumAnim = remember { Animatable(0.42f) }
    val smoothMiniLumAnim = remember { Animatable(0.42f) }
    val smoothDockLumAnim = remember { Animatable(0.42f) }
    val lumSmoothSpec = remember {
        spring<Float>(dampingRatio = 1f, stiffness = 130f)
    }
    LaunchedEffect(sharedTopChromeHost, adaptiveChromeHost) {
        snapshotFlow {
            Triple(
                targetTopZoneLumState.floatValue,
                targetMiniDockZoneLumState.floatValue,
                targetMainDockZoneLumState.floatValue,
            )
        }.collectLatest { (tgtTop, tgtMini, tgtDock) ->
            fun publishLums(t: Float, m: Float, d: Float) {
                topZoneLumState.floatValue = t
                miniDockZoneLumState.floatValue = m
                mainDockZoneLumState.floatValue = d
                if (!latestIsAnnotationsWall) {
                    if (sharedTopChromeHost != null) {
                        sharedTopChromeHost.tab2TopLumState.floatValue = t
                        sharedTopChromeHost.tab2BotLumState.floatValue = maxOf(m, d)
                    }
                    if (adaptiveChromeHost != null && latestHasActiveUnits) {
                        adaptiveChromeHost.dockZoneLuminanceState.floatValue = d
                    }
                }
            }
            if (!zoneLumInitializedRef[0] && !resolvedIsVisibleState.value) {
                zoneLumInitializedRef[0] = true
                smoothTopLumAnim.snapTo(tgtTop)
                smoothMiniLumAnim.snapTo(tgtMini)
                smoothDockLumAnim.snapTo(tgtDock)
                publishLums(tgtTop, tgtMini, tgtDock)
            } else {
                zoneLumInitializedRef[0] = true
                kotlinx.coroutines.coroutineScope {
                    val j1 = launch {
                        smoothTopLumAnim.animateTo(tgtTop, animationSpec = lumSmoothSpec) {
                            publishLums(value, smoothMiniLumAnim.value, smoothDockLumAnim.value)
                        }
                    }
                    val j2 = launch {
                        smoothMiniLumAnim.animateTo(tgtMini, animationSpec = lumSmoothSpec) {
                            publishLums(smoothTopLumAnim.value, value, smoothDockLumAnim.value)
                        }
                    }
                    val j3 = launch {
                        smoothDockLumAnim.animateTo(tgtDock, animationSpec = lumSmoothSpec) {
                            publishLums(smoothTopLumAnim.value, smoothMiniLumAnim.value, value)
                        }
                    }
                    j1.join(); j2.join(); j3.join()
                    publishLums(smoothTopLumAnim.value, smoothMiniLumAnim.value, smoothDockLumAnim.value)
                }
            }
        }
    }
    val stableOnZoneLuminanceEvaluated = remember(sharedTopChromeHost, adaptiveChromeHost) {
        { rawTopLum: Float, rawMiniDockLum: Float, rawMainDockLum: Float ->
            if (!latestIsAnnotationsWall) {
                // Feed real sampled per-zone luminance into Top Capsules, Mini-Dock, and Main Dock
                // through smooth critically-damped Animatable targets so adaptive glass veil glides
                // continuously with the 3D flip / pan rather than snapping abruptly in 1 frame!
                val mangaPaperBoost = if (latestEchoCoverFilter == com.squartor.reader.model.StatsEchoCoverFilter.mangaBw) 0.24f else 0f
                val topLum = (rawTopLum.coerceIn(0f, 1f) + mangaPaperBoost).coerceIn(0.08f, 0.94f)
                val miniLum = (rawMiniDockLum.coerceIn(0f, 1f) + mangaPaperBoost).coerceIn(0.08f, 0.94f)
                val dockLum = (rawMainDockLum.coerceIn(0f, 1f) + mangaPaperBoost).coerceIn(0.08f, 0.94f)
                targetTopZoneLumState.floatValue = topLum
                targetMiniDockZoneLumState.floatValue = miniLum
                targetMainDockZoneLumState.floatValue = dockLum
                if (unifiedChromeIsLight) {
                    unifiedChromeIsLight = false
                }
            }
        }
    }
    val stableOnOpenAnnotation = remember {
        { book: BookEntry, chapterIndex: Int, charOffset: Int, sourceRect: Rect? ->
            val cb = latestOnOpenAnnotationCb
            if (cb != null) cb(book, chapterIndex, charOffset, sourceRect) else latestOnOpenBookCb(book)
        }
    }
    val stableResolveMangaThumb = remember { ::resolveStatsMangaBookmarkThumb }
    val stableOnCopySnippet = remember { { _: StatsAnnotationWallItem -> posterFeedbackToast = "已复制摘录到剪贴板" } }
    val stableOnExportItemMarkdown = remember(clipboard) {
        { item: StatsAnnotationWallItem ->
            val singleMd = buildAnnotationsMarkdownExport(
                items = listOf(item),
                periodLabel = latestSnapshotPeriodLabel,
                colorSemantics = latestColorSemantics,
            )
            clipboard.setText(AnnotatedString(singleMd))
            posterFeedbackToast = "已复制 Markdown 卡片到剪贴板"
        }
    }
    val hasDeleteBookmark = onDeleteBookmark != null
    val stableOnDeleteBookmark = remember(hasDeleteBookmark) {
        if (!hasDeleteBookmark) {
            null
        } else {
            { bookId: String, bookmarkId: String ->
                localDeletedBookmarkKeys = localDeletedBookmarkKeys + "$bookId:$bookmarkId"
                latestOnDeleteBookmarkCb?.invoke(bookId, bookmarkId)
                posterFeedbackToast = "已删除书签"
            }
        }
    }
    val hasDeleteAnnotation = onDeleteAnnotation != null
    val stableOnDeleteAnnotation = remember(hasDeleteAnnotation) {
        if (!hasDeleteAnnotation) {
            null
        } else {
            { bookId: String, annotationId: String ->
                localDeletedAnnotationKeys = localDeletedAnnotationKeys + "$bookId:$annotationId"
                latestOnDeleteAnnotationCb?.invoke(bookId, annotationId)
                posterFeedbackToast = "已删除标注"
            }
        }
    }
    val stableOnExportAllMarkdown = remember(clipboard) {
        { md: String, _: String ->
            clipboard.setText(AnnotatedString(md))
            posterFeedbackToast = "已复制 Markdown 标注到剪贴板"
        }
    }
    val stableOnFilteredItemsChanged = remember {
        { filtered: List<StatsAnnotationWallItem> -> activeWallExportItems = filtered }
    }
    val stableOnSwitchToAll = remember { { latestSelectGranularityCb(StatsGranularity.All) } }
    val stableOnOpenEmptyBook = remember {
        { book: BookEntry, rect: Rect? ->
            val tracker = latestLaunchTrackerCb
            if (tracker != null) {
                tracker(book, rect, HeroLandingSlotKind.Other)
            } else {
                latestOnOpenBookCb(book)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Layer 1: Dual-Canvas Sleek 3D Card Flip Stage (Front = 144Hz Poster Wall, Back = Annotations Wall)
        val statsCanvasBg = palette.unifiedCanvasBackground
        IsolatedAmbientGlassContainer(
            backdrop = if (needStatsBackdrop) effectiveBackdrop else null,
            paletteBackgroundColor = statsCanvasBg,
            isolateBottomGlow = false,
            skipCornerGlowAndIsolation = false,
            skipTopBackgroundFill = true,
            renderAmbientBackground = true,
            ambientBackground = {},
        ) {
            CompositionLocalProvider(
                LocalVitroBackdrop provides null,
                LocalKyantBackdrop provides null,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val t = wallFlipProgressState.value.coerceIn(0f, 1f)
                            if (t in DUAL_FACE_FLIP_REST_LOW..DUAL_FACE_FLIP_REST_HIGH) {
                                drawDualFaceFlipStageBackdrop(
                                    progress = t,
                                    canvasBg = statsCanvasBg,
                                    isDark = isDark,
                                    densityVal = density,
                                    stageShadowBrush = flipVisuals.stageShadowBrush,
                                )
                            } else {
                                flipCache.releaseAll()
                            }
                        },
                ) {
                    // Front face (PosterWall): 2A Specular 3D Card Flip 0° -> -90°
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                ClearHiddenStatsFlipFaceSemanticsElement(
                                    clearedState = frontFaceSemanticsClearedState,
                                ),
                            )
                            .dualFaceFlipParkWhenHidden(frontFaceInLayoutState)
                            .graphicsLayer {
                                applyDualFace3DFlipTransform(
                                    progress = wallFlipProgressState.value,
                                    isFrontFace = true,
                                    densityVal = density,
                                )
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    applyDualFace3DFlipFlatClip(
                                        progress = wallFlipProgressState.value,
                                        isFrontFace = true,
                                        flipCardShape = flipCardShape,
                                    )
                                },
                        ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .onPlaced { flipCache.front.faceCoords = it }
                                .drawWithContent {
                                    drawDualFaceFlipCachedFace(
                                        progress = wallFlipProgressState.value,
                                        isFrontFace = true,
                                        slot = flipCache.front,
                                        expectedSignature = 0,
                                        densityVal = density,
                                        visuals = flipVisuals,
                                    ) {
                                        drawRect(statsCanvasBg)
                                        if (activeUnits.isEmpty()) {
                                            drawDualFaceFlipTopSkylight(flipVisuals)
                                            drawDualFaceFlipBottomGlow(flipVisuals)
                                        }
                                    }
                                },
                        ) {
                            AnimatedContent(
                                targetState = activeUnits.isEmpty(),
                                transitionSpec = {
                                    fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
                                        fadeOut(tween(180, easing = FastOutSlowInEasing))
                                },
                                label = "statsEmptyVsWallCrossfade",
                            ) { isEmptyWall ->
                                if (isEmptyWall) {
                                    EmptyPosterWallState(
                                        allTimeSeconds = snapshot.allTimeSeconds,
                                        isAllGranularity = granularity == StatsGranularity.All,
                                        hidePlaceholder = showActivitySheet,
                                        fallbackResumeBook = remember(books) {
                                            books.maxByOrNull { it.lastReadAtMillis ?: it.importedAtMillis }
                                        },
                                        palette = palette,
                                        isDark = isDark,
                                        topInset = topInset,
                                        bottomGlowHeightDp = mainDockBottom + 146.dp,
                                        onSwitchToAll = stableOnSwitchToAll,
                                        onOpenBookWithBounds = stableOnOpenEmptyBook,
                                    )
                                } else {
                                    FullUncroppedPinchCanvas(
                                        units = activeUnits,
                                        unitById = unitById,
                                        granularity = granularity,
                                        groupBySeries = groupBySeries,
                                        isInsideSeriesDrillDown = activeSeriesDrillDownId != null,
                                        seriesSubUnitsBySeriesId = snapshot.seriesSubUnitsBySeriesId,
                                        scrubbedBookIds = scrubbedBookIds,
                                        pendingTransitionRequest = pendingTransitionRequest,
                                        onConsumeTransitionRequest = stableOnConsumeTransition,
                                        pendingFocusUnitId = pendingFocusUnitId,
                                        onConsumePendingFocusUnitId = stableOnConsumeFocusUnit,
                                        dismissFocusNonce = dismissCameraFocusNonce,
                                        onCameraFocusedChanged = stableOnCameraFocusedChanged,
                                        topInset = topInset,
                                        bottomInset = bottomInset,
                                        mainDockBottomDp = mainDockBottom,
                                        miniDockBottomDp = activeMiniDockBottomDp,
                                        miniDockTopClearanceDp = activeMiniDockTopClearanceDp,
                                        isTopBarHidden = isPureAllShowcase,
                                        palette = palette,
                                        onRequestSeriesFlip = stableOnRequestSeriesFlip,
                                        onOpenBookFromFocusedTile = stableOnOpenBookFromFocusedTile,
                                        onZoneLuminanceEvaluated = stableOnZoneLuminanceEvaluated,
                                        ambientLibraryBooks = books,
                                        onWallTransitionRunningChanged = stableOnWallTransitionRunningChanged,
                                    )
                                }
                            }
                        }
                        // Crisp whisper-subtle bevel shading + hairline rim (zero muddy fade-out / milky wash!)
                        Spacer(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    drawDualFaceFlipSubtleBevelLighting(
                                        progress = wallFlipProgressState.value,
                                        isFrontFace = true,
                                    )
                                },
                        )
                        }
                    }

                    // Back face (AnnotationsWall): 2A Specular 3D Card Flip +90° -> 0°
                    if (hasEverMountedBackFace) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    ClearHiddenStatsFlipFaceSemanticsElement(
                                        clearedState = backFaceSemanticsClearedState,
                                    ),
                                )
                                .dualFaceFlipParkWhenHidden(backFaceInLayoutState)
                                .graphicsLayer {
                                    applyDualFace3DFlipTransform(
                                        progress = wallFlipProgressState.value,
                                        isFrontFace = false,
                                        densityVal = density,
                                    )
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        applyDualFace3DFlipFlatClip(
                                            progress = wallFlipProgressState.value,
                                            isFrontFace = false,
                                            flipCardShape = flipCardShape,
                                        )
                                    },
                            ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onPlaced { flipCache.back.faceCoords = it }
                                    .drawWithContent {
                                        // At rest on Annotations Wall (progress > DUAL_FACE_FLIP_REST_HIGH), fill
                                        // opaque canvas + skylight inside statsTabBackdrop so light-mode top popovers
                                        // never sample transparent (0,0,0,0) pixels that blur to a black upper half!
                                        val restFlipT = wallFlipProgressState.value.coerceIn(0f, 1f)
                                        if (restFlipT > DUAL_FACE_FLIP_REST_HIGH) {
                                            drawRect(statsCanvasBg)
                                            drawDualFaceFlipTopSkylight(flipVisuals)
                                            drawDualFaceFlipBottomGlow(flipVisuals)
                                        }
                                        drawDualFaceFlipCachedFace(
                                            progress = wallFlipProgressState.value,
                                            isFrontFace = false,
                                            slot = flipCache.back,
                                            expectedSignature = 0,
                                            densityVal = density,
                                            visuals = flipVisuals,
                                        ) {
                                            drawRect(statsCanvasBg)
                                            drawDualFaceFlipTopSkylight(flipVisuals)
                                            drawDualFaceFlipBottomGlow(flipVisuals)
                                        }
                                    },
                            ) {
                                // Freeze hidden back-face period props while viewing PosterWall so switching
                                // `周/月/年/全部` on PosterWall NEVER recomposes or re-aggregates the offscreen
                                // `StatsAnnotationsWallContent` LazyVerticalStaggeredGrid on the UI thread!
                                val backFaceCache = remember {
                                    object {
                                        var granularity = granularity
                                        var periodLabel = snapshot.periodLabel
                                        var periodOffset = periodOffset
                                        var nowMillis = annotationsNowMillis
                                    }
                                }
                                if (isAnnotationsWall) {
                                    backFaceCache.granularity = granularity
                                    backFaceCache.periodLabel = snapshot.periodLabel
                                    backFaceCache.periodOffset = periodOffset
                                    backFaceCache.nowMillis = annotationsNowMillis
                                }
                                val annotationsPopoverBackdrop = if (com.squartor.reader.ui.glass.LocalVitroPopoverHost.current != null) {
                                    effectiveBackdrop
                                } else {
                                    null
                                }
                                StatsAnnotationsWallContent(
                                    books = effectiveBooksForAnnotations,
                                    annotationsByBook = effectiveAnnotationsByBook,
                                    granularity = backFaceCache.granularity,
                                    periodLabel = backFaceCache.periodLabel,
                                    palette = palette,
                                    onOpenAnnotation = stableOnOpenAnnotation,
                                    modifier = Modifier.fillMaxSize(),
                                    periodOffset = backFaceCache.periodOffset,
                                    nowMillis = backFaceCache.nowMillis,
                                    topBarPadding = topInset + 58.dp,
                                    bottomDockPadding = miniDockVisibleTopFromBottom + dockGapDp,
                                    backdrop = annotationsPopoverBackdrop,
                                    colorSemantics = loadedColorSemantics,
                                    resolveMangaBookmarkThumb = stableResolveMangaThumb,
                                    onCopySnippet = stableOnCopySnippet,
                                    onExportItemMarkdown = stableOnExportItemMarkdown,
                                    onDeleteBookmark = stableOnDeleteBookmark,
                                    onDeleteAnnotation = stableOnDeleteAnnotation,
                                    onExportAllMarkdown = stableOnExportAllMarkdown,
                                    onExportCurrentMarkdown = stableExportAnnotationsAction,
                                    onFilteredItemsChanged = stableOnFilteredItemsChanged,
                                    onSwitchToAllGranularity = stableOnSwitchToAll,
                                    isAnnotationsWallActive = isAnnotationsWall,
                                )
                            }
                            Spacer(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawBehind {
                                        drawDualFaceFlipSubtleBevelLighting(
                                            progress = wallFlipProgressState.value,
                                            isFrontFace = false,
                                        )
                                    },
                            )
                            }
                        }
                    }
                }
            }
        }

        // Protective top status-bar gradient mask strictly while full-bleed PosterWall covers occupy the wall
        // (hidden cleanly on AnnotationsWall and when root MainUnifiedStatusBarEdgeVeilHost owns the status scrim)
        val rootHandlesStatusBarScrim = com.squartor.reader.ui.glass.LocalRootHandlesStatusBarScrim.current
        val topStatusCushionAlpha by animateFloatAsState(
            targetValue = if (!rootHandlesStatusBarScrim && !isAnnotationsWall && activeUnits.isNotEmpty()) 1f else 0f,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            label = "statsTopStatusCushion",
        )
        if (!rootHandlesStatusBarScrim && topStatusCushionAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topInset + 24.dp)
                    .graphicsLayer { alpha = topStatusCushionAlpha }
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color.Black.copy(alpha = 0.45f),
                            0.52f to Color.Black.copy(alpha = 0.22f),
                            1.00f to Color.Transparent,
                        ),
                    ),
            )
        }

        // Layer 2: Standalone fallback Top Capsules (when hosted in MainAppShell, SharedTopChromeBar morphs in place!)
        if (sharedTopChromeHost == null) {
            AnimatedVisibility(
                visible = !isPureAllShowcase,
                enter = fadeIn(tween(durationMillis = 180, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.94f, animationSpec = spring(dampingRatio = 0.86f, stiffness = 520f)),
                exit = fadeOut(tween(durationMillis = 130, easing = FastOutSlowInEasing)) +
                    scaleOut(targetScale = 0.94f, animationSpec = spring(dampingRatio = 0.90f, stiffness = 520f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = topInset + 10.dp),
            ) {
                StatsIos27TopHeader(
                    periodLabel = snapshot.periodLabel,
                    displaySeconds = snapshot.totalSeconds,
                    groupBySeries = groupBySeries,
                    activeSeriesTitle = activeSeriesTitle,
                    activeSeriesVolumeCount = if (activeSeriesTitle != null) activeUnits.size else 0,
                    canExport = activeUnits.isNotEmpty() && onSavePosterImage != null,
                    activityExpanded = showActivitySheet,
                    leftPillPresenting = leftSheetCommittedPresenting,
                    leftPillVisibilityProvider = { leftSheetCommittedOrbVisState.floatValue },
                    exportMenuPresenting = exportCommittedPresenting,
                    exportOrbVisibilityProvider = { exportCommittedOrbVisState.floatValue },
                    topIsLight = effectiveTopIsLight,
                    topGlassPalette = topGlassPalette,
                    basePalette = palette,
                    style = style,
                    backdrop = effectiveBackdrop,
                    onLeftAnchorBounds = { leftAnchorBounds = it },
                    onToggleActivitySheet = toggleActivitySheetAction,
                    onExitSeriesDrillDown = exitSeriesDrillDownAction,
                    onToggleSeries = toggleSeriesAction,
                    onExportAnchorBounds = { exportAnchorBounds = it },
                    onClickExport = clickExportAction,
                    modifier = Modifier.fillMaxWidth(),
                    isAnnotationsWall = isAnnotationsWall,
                    annotationsBadgeText = annotationsSummaryBadgeNow,
                    onToggleWallFace = toggleWallFaceLocal,
                    onExportAnnotations = stableExportAnnotationsAction,
                )
            }
        }

        // Layer 2b: Full-Height Liquid Glass Reading Dashboard morphing out of the Left Top Capsule
        // Bottom stops at `expandedStatsSheetBottomClearance` — exact same `12.dp` gap as Main Dock <-> Mini-Dock!
        IsolatedRecomposeScope {
            val panelActiveNow = !isAnnotationsWall &&
                (showActivitySheet || leftSheetRawPresentingState.value) &&
                activeSeriesDrillDownId == null
            val scopedPanelGlassTint = if (panelActiveNow) {
                animateColorAsState(
                    targetValue = targetPanelGlassTint,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                    label = "statsPanelGlassTint",
                ).value
            } else {
                targetPanelGlassTint
            }
            VitroGlassMorphingPanel(
                visible = !isAnnotationsWall && showActivitySheet && activeSeriesDrillDownId == null,
                anchorBoundsInRoot = leftAnchorBounds,
                palette = topGlassPalette,
                onDismiss = {
                    showActivitySheet = false
                    selectedSpineIndex = null
                    isScrubbing = false
                },
                backdrop = effectiveBackdrop,
                width = Dp.Unspecified,
                horizontalMarginDp = 20.dp,
                anchorCornerDp = 22.dp,
                panelCornerDp = 26.dp,
                anchorPortal = sharedTopChromeHost?.leftForegroundPortal,
                tintOverride = scopedPanelGlassTint,
                onPresentingChanged = publishLeftSheetPresenting,
                onOrbVisibilityChanged = publishLeftSheetOrbVis,
            ) {
            DailyActivityTrendOverlay(
                granularity = granularity,
                periodLabel = snapshot.periodLabel,
                periodOffset = periodOffset,
                today = today,
                totalSeconds = snapshot.totalSeconds,
                allTimeSeconds = snapshot.allTimeSeconds,
                spines = snapshot.spines,
                maxSpineSeconds = snapshot.maxSpineSeconds,
                currentStreakDays = snapshot.currentStreakDays,
                rankedUnits = activeUnits,
                groupBySeries = groupBySeries,
                selectedSpineIndex = selectedSpineIndex,
                isScrubbing = isScrubbing,
                palette = topGlassPalette,
                accentColor = palette.primary,
                onNavigatePeriod = navigatePeriod,
                onSelectPeriodOffset = { off ->
                    if (off != periodOffset) {
                        selectedSpineIndex = null
                        isScrubbing = false
                        dismissCameraFocusNonce++
                        periodOffset = off
                    }
                },
                onSpineSelectionChanged = { idx, scrubbing ->
                    selectedSpineIndex = idx
                    isScrubbing = scrubbing
                },
                onAutoStepPreviousPeriod = { navigatePeriod(-1) },
                onSelectBookUnit = { unit ->
                    showActivitySheet = false
                    selectedSpineIndex = null
                    isScrubbing = false
                    val seriesSubs = if (groupBySeries) snapshot.seriesSubUnitsBySeriesId[unit.id] else null
                    if (seriesSubs != null && seriesSubs.size > 1) {
                        requestSeriesFlip(unit.id, Offset(view.width * 0.5f, view.height * 0.48f))
                    } else {
                        pendingFocusUnitId = unit.id
                    }
                },
                onDismiss = {
                    showActivitySheet = false
                    selectedSpineIndex = null
                    isScrubbing = false
                },
            )
            }
        }

        // Layer 2c: Annotations Wall top-left `标注 | 本周 ⌄` period selector popover
        val annotPeriodItems = remember(granularity, palette) {
            val accent = if (palette.isLight) palette.accentText else palette.primarySoft
            StatsGranularity.entries.map { g ->
                val lbl = when (g) {
                    StatsGranularity.Week -> "本周"
                    StatsGranularity.Month -> "本月"
                    StatsGranularity.Year -> "今年"
                    StatsGranularity.All -> "全部时间"
                }
                VitroGlassPopoverItem(
                    label = lbl,
                    selected = g == granularity,
                    tint = if (g == granularity) accent else Color.Unspecified,
                    onClick = {
                        showAnnotPeriodMenu = false
                        selectGranularity(g)
                    },
                )
            }
        }
        VitroGlassPopoverMenu(
            visible = isAnnotationsWall && showAnnotPeriodMenu,
            anchorBoundsInRoot = leftAnchorBounds,
            items = annotPeriodItems,
            palette = palette,
            onDismiss = { showAnnotPeriodMenu = false },
            backdrop = effectiveBackdrop,
            width = 166.dp,
            anchorCornerDp = 22.dp,
            anchorPortal = sharedTopChromeHost?.leftForegroundPortal,
            onPresentingChanged = publishLeftSheetPresenting,
            onOrbVisibilityChanged = publishLeftSheetOrbVis,
        )

        // Layer 3: Standalone fallback Mini-Dock (when hosted in MainAppShell, MainStatsMiniDockSlot hosts it strictly BEHIND Main Navigation Dock!)
        if (sharedTopChromeHost == null) {
            StatsBottomPeriodCapsule(
                granularity = granularity,
                visibleState = showMiniDockState,
                botIsLight = effectiveMiniDockIsLight,
                glassPalette = miniDockGlassPalette,
                style = style,
                backdrop = effectiveBackdrop,
                onSelectGranularity = { next -> selectGranularity(next) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = miniDockOuterBottomPad),
                botLuminanceState = miniDockZoneLumState,
                appPalette = palette,
                pureAllShowcaseMode = isPureAllShowcase,
            )
        }

        // Subtle high-contrast notice when reading time tracking is disabled in Settings
        AnimatedVisibility(
            visible = !style.trackReadingStats && !isAnnotationsWall && !showActivitySheet && posterFeedbackToast == null,
            enter = fadeIn(tween(180)) + slideInVertically { -it / 2 },
            exit = fadeOut(tween(160)) + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topInset + if (isPureAllShowcase) 16.dp else 72.dp),
        ) {
            val noticeIsLight = effectiveTopIsLight && !surfaceMaterial.usesRealtimeBackdrop
            val noticeBg = if (noticeIsLight) Color(0xF5FFFFFF) else Color(0xE6161822)
            val noticeBorder = if (noticeIsLight) palette.primary.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.16f)
            val noticeInk = if (noticeIsLight) palette.text.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.92f)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(noticeBg)
                    .border(0.6.dp, noticeBorder, CircleShape)
                    .padding(horizontal = 13.dp, vertical = 6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VisibilityOff,
                    contentDescription = null,
                    tint = noticeInk.copy(alpha = 0.78f),
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "已关闭阅读时长统计",
                    color = noticeInk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // Poster export feedback toast
        AnimatedVisibility(
            visible = posterFeedbackToast != null,
            enter = fadeIn(tween(180)) + slideInVertically { -it / 2 },
            exit = fadeOut(tween(160)) + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topInset + 76.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xE816171E))
                    .border(0.6.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = posterFeedbackToast.orEmpty(),
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // Right-capsule morphing Export Liquid Glass Popover with exact anchor icon handoff & landing recoil!
        val exportMenuItems = remember(activeUnits, snapshot, isDark) {
            listOf(
                VitroGlassPopoverItem(
                    label = "导出完整封面海报墙",
                    selected = false,
                    icon = Icons.Rounded.Image,
                    onClick = { triggerPosterExport(false) },
                ),
                VitroGlassPopoverItem(
                    label = "无书名隐私版",
                    selected = false,
                    icon = Icons.Rounded.VisibilityOff,
                    onClick = { triggerPosterExport(true) },
                ),
            )
        }
        VitroGlassPopoverMenu(
            visible = !isAnnotationsWall && showExportMenu,
            anchorBoundsInRoot = exportAnchorBounds,
            items = exportMenuItems,
            palette = topGlassPalette,
            onDismiss = { showExportMenu = false },
            backdrop = effectiveBackdrop,
            width = 196.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = null,
            anchorPortal = sharedTopChromeHost?.rightForegroundPortal,
            onPresentingChanged = publishExportPresenting,
            onOrbVisibilityChanged = publishExportOrbVis,
        )
    }
}

internal fun computeMillisUntilNextMidnight(now: LocalDateTime): Long {
    val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay()
    return Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1L)
}

@Composable
internal fun rememberCurrentLocalDateState(
    nowProvider: () -> LocalDateTime = { LocalDateTime.now() },
): State<LocalDate> {
    val currentDateState = remember { mutableStateOf(nowProvider().toLocalDate()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestNowProvider by rememberUpdatedState(nowProvider)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val fresh = latestNowProvider().toLocalDate()
                if (currentDateState.value != fresh) {
                    currentDateState.value = fresh
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    LaunchedEffect(currentDateState.value) {
        val now = latestNowProvider()
        val freshToday = now.toLocalDate()
        if (currentDateState.value != freshToday) {
            currentDateState.value = freshToday
            return@LaunchedEffect
        }
        val waitMs = computeMillisUntilNextMidnight(now)
        delay(waitMs + 250L)
        currentDateState.value = latestNowProvider().toLocalDate()
    }
    return currentDateState
}

/**
 * Backward-compatible host for MainModalsAndHelpers.kt.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsDetailScreen(
    books: List<BookEntry>,
    dailyTotals: Map<String, Int>,
    bookStats: Map<String, Map<String, Int>>,
    palette: AppPalette,
    onBack: () -> Unit,
    onOpenBook: (BookEntry) -> Unit,
) {
    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    Box(modifier = Modifier.fillMaxSize()) {
        StatsScreen(
            books = books,
            dailyTotals = dailyTotals,
            bookStats = bookStats,
            palette = palette,
            onOpenBook = onOpenBook,
            onOpenDetail = {},
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 18.dp, top = topInset + 10.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(if (palette.isLight) Color.White.copy(alpha = 0.88f) else Color(0xFF22242D).copy(alpha = 0.88f))
                .glassPressable(
                    onClick = onBack,
                    shape = CircleShape,
                    tier = GlassPressTier.Orb,
                    haptic = HapticFeedbackType.TextHandleMove,
                    isDarkSurface = !palette.isLight,
                    contentDescription = "返回",
                ),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                tint = palette.text,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun StatsBackHandlersHost(
    resolvedIsVisibleState: State<Boolean>,
    isCameraFocused: Boolean,
    isAnnotationsWall: Boolean,
    hasActiveSeriesDrillDown: Boolean,
    isPureAllShowcase: Boolean,
    onDismissCameraFocus: () -> Unit,
    onExitSeriesDrillDown: () -> Unit,
    onToggleWallFace: () -> Unit,
    onExitPureAllShowcase: () -> Unit,
) {
    val visible = resolvedIsVisibleState.value
    BackHandler(enabled = visible && isCameraFocused && !isAnnotationsWall, onBack = onDismissCameraFocus)
    BackHandler(enabled = visible && !isCameraFocused && hasActiveSeriesDrillDown && !isAnnotationsWall, onBack = onExitSeriesDrillDown)
    BackHandler(enabled = visible && isAnnotationsWall, onBack = onToggleWallFace)
    BackHandler(enabled = visible && isPureAllShowcase && !isCameraFocused, onBack = onExitPureAllShowcase)
}

/**
 * Zero-recomposition Semantics pruner for Stats dual-face 3D flip:
 * clears descendant semantics on the hidden rear face AND on both faces while the 3D card is mid-flip
 * so Accessibility services (TalkBack / GKD / Mika) skip walking hidden poster tiles & annotation cards
 * during 144Hz flips, restoring full semantics cleanly once settled.
 */
private data class ClearHiddenStatsFlipFaceSemanticsElement(
    val clearedState: State<Boolean>,
) : ModifierNodeElement<ClearHiddenStatsFlipFaceSemanticsNode>() {
    override fun create() = ClearHiddenStatsFlipFaceSemanticsNode(clearedState)
    override fun update(node: ClearHiddenStatsFlipFaceSemanticsNode) {
        val changed = node.clearedState !== clearedState
        node.clearedState = clearedState
        if (changed) node.refreshObservation()
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "clearHiddenStatsFlipFaceSemantics"
    }
}

private class ClearHiddenStatsFlipFaceSemanticsNode(
    var clearedState: State<Boolean>,
) : Modifier.Node(),
    SemanticsModifierNode,
    ObserverModifierNode {
    private var cleared: Boolean = true
    override val shouldClearDescendantSemantics: Boolean get() = cleared
    override fun onAttach() {
        refreshObservation()
    }
    override fun onObservedReadsChanged() {
        refreshObservation()
    }
    fun refreshObservation() {
        var nextCleared = true
        observeReads {
            nextCleared = clearedState.value
        }
        if (nextCleared != cleared) {
            cleared = nextCleared
            invalidateSemantics()
        }
    }
    override fun SemanticsPropertyReceiver.applySemantics() {
        if (cleared) hideFromAccessibility()
    }
}
