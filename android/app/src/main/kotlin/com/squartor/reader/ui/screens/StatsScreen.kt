package com.squartor.reader.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReaderAnnotation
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
import com.squartor.reader.ui.glass.DarkCoolEdgeBlack
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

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
    sharedBackdrop: GlassSceneBackdrop? = null,
    @Suppress("UNUSED_PARAMETER") requireDockBackdrop: Boolean = false,
    isVisible: Boolean = true,
    isVisibleState: State<Boolean>? = null,
    onOpenAnnotation: ((BookEntry, Int, Int, Rect?) -> Unit)? = null,
    onDeleteBookmark: ((bookId: String, bookmarkId: String) -> Unit)? = null,
    onDeleteAnnotation: ((bookId: String, annotationId: String) -> Unit)? = null,
    onRenameBookmark: ((bookId: String, bookmarkId: String, customTitle: String?) -> Unit)? = null,
    onUpdateAnnotation: ((ReaderAnnotation) -> Unit)? = null,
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
    val launchTracker = LocalBookLaunchTracker.current
    val adaptiveChromeHost = LocalStatsAdaptiveChromeHost.current
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    val context = LocalContext.current
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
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
    var showAnnotFilterMenu by remember { mutableStateOf(false) }
    var annotFilterKind by rememberSaveable { mutableStateOf(StatsAnnotationFilterKind.All) }
    LaunchedEffect(isAnnotationsWall) {
        showAnnotFilterMenu = false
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
    var unifiedChromeIsLight by remember(palette.isLight) { mutableStateOf(palette.isLight) }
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
    val librarySeriesResolution = remember(books) { resolveLibrarySeriesBuckets(books) }
    val periodSnapshotCache = remember(today, books, dailyTotals, bookStats, palette, librarySeriesResolution) {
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
                precomputedSeriesResolution = librarySeriesResolution,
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
                // While hidden on Tab 0 cold start, NEVER fight Home Stage 1/2 or the user's
                // immediate first tap; prewarm top 12 weekly thumbs only after quiet settles.
                delay(2_200L)
                com.squartor.reader.AppInteractionQuietGate.awaitQuiet()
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
    var localRenamedBookmarks by remember { mutableStateOf<Map<String, String?>>(emptyMap()) }
    var localUpdatedAnnotations by remember { mutableStateOf<Map<String, ReaderAnnotation>>(emptyMap()) }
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

    val effectiveBooksForAnnotations = remember(books, localDeletedBookmarkKeys, localRenamedBookmarks) {
        if (localDeletedBookmarkKeys.isEmpty() && localRenamedBookmarks.isEmpty()) {
            books
        } else {
            books.map { b ->
                val hasDel = localDeletedBookmarkKeys.isNotEmpty() &&
                    b.bookmarks.any { "${b.id}:${it.id}" in localDeletedBookmarkKeys }
                val hasRen = localRenamedBookmarks.isNotEmpty() &&
                    b.bookmarks.any { "${b.id}:${it.id}" in localRenamedBookmarks }
                if (!hasDel && !hasRen) {
                    b
                } else {
                    b.copy(
                        bookmarks = b.bookmarks
                            .filterNot { "${b.id}:${it.id}" in localDeletedBookmarkKeys }
                            .map { bm ->
                                val key = "${b.id}:${bm.id}"
                                if (key in localRenamedBookmarks) {
                                    bm.copy(customTitle = localRenamedBookmarks[key])
                                } else {
                                    bm
                                }
                            },
                    )
                }
            }
        }
    }
    val effectiveAnnotationsByBook = remember(
        annotationsByBook,
        loadedAnnotationsByBook,
        localDeletedAnnotationKeys,
        localUpdatedAnnotations,
    ) {
        val base = annotationsByBook ?: loadedAnnotationsByBook
        if (localDeletedAnnotationKeys.isEmpty() && localUpdatedAnnotations.isEmpty()) {
            base
        } else {
            base.mapValues { (bookId, list) ->
                list.filterNot { "$bookId:${it.id}" in localDeletedAnnotationKeys }
                    .map { ann -> localUpdatedAnnotations["$bookId:${ann.id}"] ?: ann }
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
            clipboardManager?.setPrimaryClip(ClipData.newPlainText("plain text", md))
            Unit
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

    // Pure full-bleed showcase mode in `All` granularity (unified 1:1 across BOTH PosterWall and AnnotationsWall:
    // hides Top Chrome & Main Bottom Dock, leaving only the floating `[ 周 | 月 | 年 | 全部 ]` Mini-Dock!)
    val annotHasAnyItems = remember(effectiveAnnotationsByBook, effectiveBooksForAnnotations) {
        effectiveAnnotationsByBook.values.any { it.isNotEmpty() } ||
            effectiveBooksForAnnotations.any { it.bookmarks.isNotEmpty() }
    }
    val annotSelectionActive = sharedTopChromeHost?.tab2AnnotIsSelectionMode == true
    val isPureAllShowcase = granularity == StatsGranularity.All &&
        if (isAnnotationsWall) {
            annotHasAnyItems && !annotSelectionActive
        } else {
            activeUnits.isNotEmpty() && activeSeriesDrillDownId == null
        }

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

    // Plan B (Light Mode unified milky-frosted Liquid Glass without edge white-fog):
    // - Light Mode keeps Top Chrome, Mini-Dock, Main Dock & Export popover strictly Light Liquid Glass
    //   (zero jarring dark-polarity inversion when swiping Shelf/Home/Settings <-> Stats), while
    //   publishing live per-zone luminance to drive adaptive milky-frosted backing and status-bar ink.
    // - Dark Mode retains sleek Dark Smoked Liquid Glass over full-bleed covers.
    // - Empty PosterWall & AnnotationsWall follow system Light/Dark polarity cleanly.
    LaunchedEffect(adaptiveChromeHost, palette.isLight, activeUnits.isEmpty(), isCameraFocused, style.statsEchoCoverFilter) {
        val defaultWallLum = if (style.statsEchoCoverFilter == com.squartor.reader.model.StatsEchoCoverFilter.mangaBw) 0.46f else 0.34f
        var latchedLightStatusBar: Boolean? = null
        snapshotFlow {
            val vis = resolvedIsVisibleState.value
            val fp = adaptiveChromeHost?.wallFlipProgressState?.floatValue
            val statusBackFace = fp?.let { it >= 0.92f } ?: isAnnotationsWall
            val dockBackFace = fp?.let { it >= 0.15f } ?: isAnnotationsWall
            val topLumNow = if (palette.isLight && vis && activeUnits.isNotEmpty() && !statusBackFace) {
                topZoneLumState.floatValue
            } else {
                -1f
            }
            val nextStatusLight = if (topLumNow >= 0f) {
                when {
                    topLumNow < 0.40f -> false
                    topLumNow > 0.48f -> true
                    else -> latchedLightStatusBar ?: (topLumNow >= 0.44f)
                }.also { latchedLightStatusBar = it }
            } else {
                latchedLightStatusBar = null
                null
            }
            Triple(vis to nextStatusLight, statusBackFace, dockBackFace)
        }.distinctUntilChanged().collect { (visAndStatus, statusBackFace, dockBackFace) ->
            val (vis, adaptiveLightStatus) = visAndStatus
            if (adaptiveChromeHost != null) {
                val posterWallActive = vis && activeUnits.isNotEmpty()
                adaptiveChromeHost.statusBarIsLightOverrideState.value = if (posterWallActive && !statusBackFace) {
                    if (palette.isLight) adaptiveLightStatus else false
                } else {
                    null
                }
                if (posterWallActive && !dockBackFace) {
                    adaptiveChromeHost.dockIsLightOverrideState.value = if (palette.isLight) null else false
                    if (adaptiveChromeHost.dockZoneLuminanceState.floatValue < 0f) {
                        adaptiveChromeHost.dockZoneLuminanceState.floatValue = defaultWallLum
                    }
                } else {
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
            adaptiveChromeHost?.focusTransitionActiveState?.value = false
            adaptiveChromeHost?.annotationsSummaryBadgeState?.value = ""
            adaptiveChromeHost?.onExportAnnotationsMarkdown = null
        }
    }

    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTop, cutoutTop)
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    // Exact 1:1 rhythmic vertical geometry matching Main Navigation Dock <-> Mini-Dock <-> Expanded Stats Sheet!
    val mainDockBottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(bottomInset)
    val mainDockTopFromBottom = mainDockBottom + 62.dp
    val dockGapDp = 12.dp
    val miniDockHeightDp = 44.dp
    val miniDockOverflowPadDp = 18.dp
    val miniDockOuterBottomPad = (mainDockTopFromBottom + dockGapDp - miniDockOverflowPadDp).coerceAtLeast(0.dp)
    val miniDockVisibleTopFromBottom = mainDockTopFromBottom + dockGapDp + miniDockHeightDp
    val pureAllMiniDockBottom = mainDockBottom
    val activeMiniDockBottomDp = if (isPureAllShowcase) pureAllMiniDockBottom else (mainDockTopFromBottom + dockGapDp)
    val activeMiniDockTopClearanceDp = activeMiniDockBottomDp + miniDockHeightDp + dockGapDp

    val rootVitroBackdrop = LocalVitroBackdrop.current
    val vitroBackdrop = sharedBackdrop ?: rememberGlassSceneBackdrop()
    val effectiveBackdrop = vitroBackdrop
    val popoverBackdrop = rootVitroBackdrop ?: effectiveBackdrop
    val statsBackdropLayer = remember(effectiveBackdrop) {
        com.squartor.reader.extractVitroBackdropLayer(effectiveBackdrop)
    }
    val statsOverlayBackdropActive = showActivitySheet ||
        showAnnotFilterMenu ||
        leftSheetRawPresentingState.value ||
        showExportMenu ||
        exportRawPresentingState.value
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
            showAnnotFilterMenu = false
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
    LaunchedEffect(wallFlipProgressState, isAnnotationsWall) {
        val target = if (isAnnotationsWall) 1f else 0f
        if (abs(wallFlipAnim.value - target) <= 0.0005f) {
            wallFlipAnim.snapTo(target)
            if (wallFlipProgressState.floatValue != target) {
                wallFlipProgressState.floatValue = target
            }
            return@LaunchedEffect
        }
        wallFlipAnim.animateTo(
            targetValue = target,
            animationSpec = dualFace3DFlipAnimationSpec(),
        ) {
            wallFlipProgressState.floatValue = value
        }
        wallFlipProgressState.floatValue = target
    }
    val isStatsBackVisualActive by remember(wallFlipProgressState) {
        derivedStateOf {
            com.squartor.reader.ui.glass.isDualFaceBackChromeActive(wallFlipProgressState.floatValue)
        }
    }

    val effectiveTopIsLight = palette.isLight
    // Keep Mini-Dock polarity aligned with app Light/Dark theme across both PosterWall & AnnotationsWall.
    val effectiveMiniDockIsLight = palette.isLight
    val isLightPosterWallNow = palette.isLight && !isStatsBackVisualActive && activeUnits.isNotEmpty()
    val topGlassPalette = remember(palette, effectiveTopIsLight) {
        buildAdaptiveGlassPalette(palette, effectiveTopIsLight)
    }
    val miniDockGlassPalette = topGlassPalette
    val blurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    val liveTopLum = sharedTopChromeHost?.tab2TopLumState?.floatValue ?: topZoneLumState.floatValue
    val restingStatsVeil = when {
        !effectiveTopIsLight -> {
            val rawBoost = if (!palette.isLight) ((liveTopLum - 0.28f) / 0.38f).coerceIn(0f, 1f) else 0f
            val smoothBoost = rawBoost * rawBoost * (3f - 2f * rawBoost)
            Ios26AdaptiveGlassPhysics.computeAdaptiveVeilColor(
                appIsLight = palette.isLight,
                blurLevel = blurLevel,
                lightFrac = 0f,
                luminance = liveTopLum,
                standaloneBoostFrac = smoothBoost,
            )
        }
        isLightPosterWallNow -> Ios26AdaptiveGlassPhysics.computeLightPhotoWallFrostedVeilColor(
            blurLevel = blurLevel,
            luminance = liveTopLum,
        )
        else -> Color.Transparent
    }
    val restingStatsCapsuleTint = if (restingStatsVeil.alpha > 0.005f) {
        com.squartor.reader.ui.glass.composeChromeVeilAnchorTint(
            appIsLight = effectiveTopIsLight,
            blurLevel = blurLevel,
            veilColor = restingStatsVeil,
        )
    } else {
        Color.Unspecified
    }
    val exportPopoverPalette = remember(topGlassPalette, effectiveTopIsLight) {
        if (!effectiveTopIsLight) {
            topGlassPalette.copy(
                text = Color.White,
                muted = Color.White.copy(alpha = 0.78f),
            )
        } else {
            topGlassPalette
        }
    }
    val exportPopoverGlassTint = when {
        !effectiveTopIsLight -> com.squartor.reader.ui.glass.composeChromeVeilAnchorTint(
            appIsLight = effectiveTopIsLight,
            blurLevel = blurLevel,
            veilColor = Color(0xFF191D2A).copy(alpha = (restingStatsVeil.alpha + 0.18f).coerceIn(0.48f, 0.72f)),
        )
        isLightPosterWallNow -> com.squartor.reader.ui.glass.composeChromeVeilAnchorTint(
            appIsLight = true,
            blurLevel = blurLevel,
            veilColor = Color(0xFFF8FAFE).copy(alpha = (restingStatsVeil.alpha + 0.14f).coerceIn(0.64f, 0.84f)),
        )
        else -> Color.Unspecified
    }
    // Panel glass tint animation is scoped strictly inside Layer 2b when the Dashboard sheet is active,
    // preventing 240ms (160+ frames) of full 1,556-line StatsScreen recompositions on every wall flip.
    val showMiniDockState = remember(resolvedIsVisibleState) {
        derivedStateOf { resolvedIsVisibleState.value && !isCameraFocused }
    }

    val toggleActivitySheetAction = {
        if (isAnnotationsWall) {
            showAnnotFilterMenu = !showAnnotFilterMenu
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
        val activityExpandedNow = if (isAnnotationsWall) showAnnotFilterMenu else showActivitySheet
        val annotFilterLabelNow = annotFilterKind.label
        val cameraFocusedNow = isCameraFocused
        SideEffect {
            if (sharedTopChromeHost.tab2PeriodLabel != snapshot.periodLabel) {
                sharedTopChromeHost.tab2PeriodLabel = snapshot.periodLabel
            }
            if (sharedTopChromeHost.tab2AnnotFilterLabel != annotFilterLabelNow) {
                sharedTopChromeHost.tab2AnnotFilterLabel = annotFilterLabelNow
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
    val stableOnFocusTransitionActiveChanged = remember(adaptiveChromeHost) {
        { active: Boolean ->
            if (adaptiveChromeHost != null && adaptiveChromeHost.focusTransitionActiveState.value != active) {
                adaptiveChromeHost.focusTransitionActiveState.value = active
            }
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
    val statsVisualRevInitRef = remember { booleanArrayOf(false) }
    LaunchedEffect(
        granularity,
        periodOffset,
        annotFilterKind,
        groupBySeries,
        activeSeriesDrillDownId,
        effectiveAnnotationsByBook,
        effectiveBooksForAnnotations,
        loadedColorSemantics,
        isAnnotationsWall,
    ) {
        if (!statsVisualRevInitRef[0]) {
            statsVisualRevInitRef[0] = true
            return@LaunchedEffect
        }
        adaptiveChromeHost?.bumpVisualRevision()
    }
    LaunchedEffect(resolvedIsVisibleState) {
        snapshotFlow { resolvedIsVisibleState.value }.collect { vis ->
            if (!vis) flipCache.releaseAll()
        }
    }
    val frontFaceInLayoutState = remember(wallFlipProgressState) { derivedStateOf { wallFlipProgressState.floatValue < DUAL_FACE_FLIP_REST_HIGH } }
    val backFaceInLayoutState = remember(wallFlipProgressState) { derivedStateOf { wallFlipProgressState.floatValue > DUAL_FACE_FLIP_REST_LOW } }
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
    val annotationsDarkTopCoolBlackHeightPx = (topInset.value + 148f) * density
    val annotationsDarkTopCoolBlackBrush = remember(isDark, annotationsDarkTopCoolBlackHeightPx) {
        if (!isDark || annotationsDarkTopCoolBlackHeightPx <= 1f) {
            null
        } else {
            Brush.verticalGradient(
                0.00f to DarkCoolEdgeBlack,
                0.42f to DarkCoolEdgeBlack.copy(alpha = 0.94f),
                0.72f to DarkCoolEdgeBlack.copy(alpha = 0.42f),
                1.00f to Color.Transparent,
                startY = 0f,
                endY = annotationsDarkTopCoolBlackHeightPx,
            )
        }
    }

    val latestOnOpenBookCb by rememberUpdatedState(onOpenBook)
    val latestOnOpenAnnotationCb by rememberUpdatedState(onOpenAnnotation)
    val latestOnDeleteBookmarkCb by rememberUpdatedState(onDeleteBookmark)
    val latestOnDeleteAnnotationCb by rememberUpdatedState(onDeleteAnnotation)
    val latestOnRenameBookmarkCb by rememberUpdatedState(onRenameBookmark)
    val latestOnUpdateAnnotationCb by rememberUpdatedState(onUpdateAnnotation)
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
                if (unifiedChromeIsLight != palette.isLight) {
                    unifiedChromeIsLight = palette.isLight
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
    val stableOnCopySnippet = remember { { _: StatsAnnotationWallItem -> Unit } }
    val stableOnExportItemMarkdown = remember(clipboardManager) {
        { item: StatsAnnotationWallItem ->
            val singleMd = buildAnnotationsMarkdownExport(
                items = listOf(item),
                periodLabel = latestSnapshotPeriodLabel,
                colorSemantics = latestColorSemantics,
            )
            clipboardManager?.setPrimaryClip(ClipData.newPlainText("plain text", singleMd))
            Unit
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
                Unit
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
                Unit
            }
        }
    }
    val hasRenameBookmark = onRenameBookmark != null
    val stableOnRenameBookmark = remember(hasRenameBookmark) {
        if (!hasRenameBookmark) {
            null
        } else {
            { bookId: String, bookmarkId: String, customTitle: String? ->
                val clean = customTitle?.trim()?.takeIf { it.isNotEmpty() }
                localRenamedBookmarks = localRenamedBookmarks + ("$bookId:$bookmarkId" to clean)
                latestOnRenameBookmarkCb?.invoke(bookId, bookmarkId, clean)
                Unit
            }
        }
    }
    val hasUpdateAnnotation = onUpdateAnnotation != null
    val stableOnUpdateAnnotation = remember(hasUpdateAnnotation) {
        if (!hasUpdateAnnotation) {
            null
        } else {
            { annotation: ReaderAnnotation ->
                localUpdatedAnnotations = localUpdatedAnnotations + ("${annotation.bookId}:${annotation.id}" to annotation)
                latestOnUpdateAnnotationCb?.invoke(annotation)
                Unit
            }
        }
    }
    val stableOnExportAllMarkdown = remember(clipboardManager) {
        { md: String, _: String ->
            clipboardManager?.setPrimaryClip(ClipData.newPlainText("plain text", md))
            Unit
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
        // Layer 1: Dual-Canvas T1 Vertical Sheet Deck Stage (Front = 144Hz Poster Wall, Back = Annotations Wall)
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
                    // Front face (PosterWall): T1 Vertical Sheet Deck receding layer (scale 1.0 -> 0.95)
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
                                    if (flipCache.front.recorded) {
                                        adaptiveChromeHost?.frontFaceSnapshotLayer = flipCache.front.layer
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
                                        periodOffset = periodOffset,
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
                                        isVisibleState = resolvedIsVisibleState,
                                        onWallTransitionRunningChanged = stableOnWallTransitionRunningChanged,
                                        onFocusTransitionActiveChanged = stableOnFocusTransitionActiveChanged,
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
                                        isDark = !palette.isLight,
                                    )
                                },
                        )
                        }
                    }

                    // Back face (AnnotationsWall): T1 Vertical Sheet Deck rising layer (glides up from bottom edge)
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
                                            if (annotationsDarkTopCoolBlackBrush != null) {
                                                drawRect(
                                                    brush = annotationsDarkTopCoolBlackBrush,
                                                    size = Size(size.width, annotationsDarkTopCoolBlackHeightPx),
                                                )
                                            }
                                            drawDualFaceFlipTopSkylight(flipVisuals)
                                            drawDualFaceFlipBottomGlow(flipVisuals)
                                        }
                                        val backThemeSig = (if (!palette.isLight) 1 else 0) * 31 + palette.primary.toArgb()
                                        val wasDirtyOrUnrecorded = !flipCache.back.recorded ||
                                            flipCache.back.dirty ||
                                            flipCache.back.signature != backThemeSig
                                        drawDualFaceFlipCachedFace(
                                            progress = wallFlipProgressState.value,
                                            isFrontFace = false,
                                            slot = flipCache.back,
                                            expectedSignature = backThemeSig,
                                            densityVal = density,
                                            visuals = flipVisuals,
                                        ) {
                                            drawRect(statsCanvasBg)
                                            if (annotationsDarkTopCoolBlackBrush != null) {
                                                drawRect(
                                                    brush = annotationsDarkTopCoolBlackBrush,
                                                    size = Size(size.width, annotationsDarkTopCoolBlackHeightPx),
                                                )
                                            }
                                            drawDualFaceFlipTopSkylight(flipVisuals)
                                            drawDualFaceFlipBottomGlow(flipVisuals)
                                        }
                                        if (flipCache.back.recorded && adaptiveChromeHost != null) {
                                            adaptiveChromeHost.backFaceSnapshotLayer = flipCache.back.layer
                                            if (wasDirtyOrUnrecorded) {
                                                adaptiveChromeHost.backFaceSnapshotRevision++
                                            }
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
                                    popoverBackdrop
                                } else {
                                    null
                                }
                                val annotTopBarPadDpState = animateDpAsState(
                                    targetValue = if (isAnnotationsWall && isPureAllShowcase) topInset + 10.dp else topInset + 58.dp,
                                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f),
                                    label = "statsAnnotPureAllTopPad",
                                )
                                val annotBottomDockPadDpState = animateDpAsState(
                                    targetValue = if (isAnnotationsWall && isPureAllShowcase) {
                                        activeMiniDockTopClearanceDp
                                    } else {
                                        miniDockVisibleTopFromBottom + dockGapDp
                                    },
                                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f),
                                    label = "statsAnnotPureAllBottomPad",
                                )
                                val sharedPeriodAgg = if (isAnnotationsWall &&
                                    backFaceCache.granularity == granularity &&
                                    backFaceCache.periodOffset == periodOffset &&
                                    backFaceCache.nowMillis == annotationsNowMillis
                                ) {
                                    periodAnnotationsAgg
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
                                    statusBarTopInset = topInset,
                                    bottomDockPadding = miniDockVisibleTopFromBottom + dockGapDp,
                                    isPureAllShowcase = isAnnotationsWall && isPureAllShowcase,
                                    backdrop = annotationsPopoverBackdrop,
                                    colorSemantics = loadedColorSemantics,
                                    resolveMangaBookmarkThumb = stableResolveMangaThumb,
                                    onCopySnippet = stableOnCopySnippet,
                                    onExportItemMarkdown = stableOnExportItemMarkdown,
                                    onDeleteBookmark = stableOnDeleteBookmark,
                                    onDeleteAnnotation = stableOnDeleteAnnotation,
                                    onRenameBookmark = stableOnRenameBookmark,
                                    onUpdateAnnotation = stableOnUpdateAnnotation,
                                    onExportAllMarkdown = stableOnExportAllMarkdown,
                                    onExportCurrentMarkdown = stableExportAnnotationsAction,
                                    onFilteredItemsChanged = stableOnFilteredItemsChanged,
                                    onSwitchToAllGranularity = stableOnSwitchToAll,
                                    isAnnotationsWallActive = isAnnotationsWall,
                                    externalFilterKind = annotFilterKind,
                                    onExternalFilterKindChange = { annotFilterKind = it },
                                    precomputedPeriodAggregation = sharedPeriodAgg,
                                    topBarPaddingState = annotTopBarPadDpState,
                                    bottomDockPaddingState = annotBottomDockPadDpState,
                                )
                            }
                            Spacer(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawBehind {
                                        drawDualFaceFlipSubtleBevelLighting(
                                            progress = wallFlipProgressState.value,
                                            isFrontFace = false,
                                            isDark = !palette.isLight,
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
            targetValue = if (!rootHandlesStatusBarScrim && !palette.isLight && !isAnnotationsWall && activeUnits.isNotEmpty()) 1f else 0f,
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

        StatsScreenOverlays(
            sharedTopChromeHost = sharedTopChromeHost,
            isPureAllShowcase = isPureAllShowcase,
            topInset = topInset,
            snapshot = snapshot,
            groupBySeries = groupBySeries,
            activeSeriesTitle = activeSeriesTitle,
            activeUnits = activeUnits,
            canExportPoster = activeUnits.isNotEmpty() && onSavePosterImage != null,
            leftSheetCommittedPresenting = leftSheetCommittedPresenting,
            leftSheetCommittedOrbVisState = leftSheetCommittedOrbVisState,
            exportCommittedPresenting = exportCommittedPresenting,
            exportCommittedOrbVisState = exportCommittedOrbVisState,
            effectiveTopIsLight = effectiveTopIsLight,
            topGlassPalette = topGlassPalette,
            palette = palette,
            style = style,
            effectiveBackdrop = effectiveBackdrop,
            popoverBackdrop = popoverBackdrop,
            leftAnchorBounds = leftAnchorBounds,
            onLeftAnchorBounds = { leftAnchorBounds = it },
            toggleActivitySheetAction = toggleActivitySheetAction,
            exitSeriesDrillDownAction = exitSeriesDrillDownAction,
            toggleSeriesAction = toggleSeriesAction,
            exportAnchorBounds = exportAnchorBounds,
            onExportAnchorBounds = { exportAnchorBounds = it },
            clickExportAction = clickExportAction,
            isAnnotationsWall = isAnnotationsWall,
            annotationsSummaryBadgeNow = annotationsSummaryBadgeNow,
            toggleWallFaceLocal = toggleWallFaceLocal,
            stableExportAnnotationsAction = stableExportAnnotationsAction,
            restingStatsCapsuleTint = restingStatsCapsuleTint,
            exportPopoverPalette = exportPopoverPalette,
            exportPopoverGlassTint = exportPopoverGlassTint,
            publishLeftSheetPresenting = publishLeftSheetPresenting,
            publishLeftSheetOrbVis = publishLeftSheetOrbVis,
            granularity = granularity,
            showAnnotFilterMenu = showAnnotFilterMenu,
            onDismissAnnotFilterMenu = { showAnnotFilterMenu = false },
            annotFilterKind = annotFilterKind,
            onSelectAnnotFilterKind = { next ->
                annotFilterKind = next
                showAnnotFilterMenu = false
            },
            selectGranularity = selectGranularity,
            showMiniDockState = showMiniDockState,
            miniDockGlassPalette = miniDockGlassPalette,
            miniDockOuterBottomPad = miniDockOuterBottomPad,
            posterFeedbackToast = posterFeedbackToast,
            isDark = isDark,
            showExportMenu = showExportMenu,
            onDismissExportMenu = { showExportMenu = false },
            triggerPosterExport = triggerPosterExport,
            publishExportPresenting = publishExportPresenting,
            publishExportOrbVis = publishExportOrbVis,
        )
    }
}
