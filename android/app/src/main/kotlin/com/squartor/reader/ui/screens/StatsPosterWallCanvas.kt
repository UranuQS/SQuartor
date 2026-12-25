package com.squartor.reader.ui.screens

import android.graphics.Camera as AndroidCamera3D
import android.graphics.Matrix as AndroidMatrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalReadingStyle
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * High-performance 144Hz Single-Canvas GPU Poster Wall Engine:
 * - Zero per-tile Compose subtrees during panning/pinching/flipping (renders all visible covers,
 *   hairline borders, pre-measured labels, specular 3D card-flips, and `单本 ↔ 系列` cross-morphs
 *   in ONE hardware Skia `Canvas` pass with lightweight `getThumb` bitmaps and zero per-frame allocations).
 * - True Uncropping In-Place Camera Focus: tapping a single book smoothly pans & zooms the wall while
 *   unfolding that cover IN PLACE to its 100% uncropped native original cover aspect ratio (~80% screen
 *   width, centered), dimming neighbors softly around it and handing off 1:1 to Reader Hero with zero pop!
 * - Pure Continuous Focal-Point-Locked Two-Finger Pinch Zoom without jumping between `周 / 月 / 年 / 全部`.
 *
 * Modular architecture:
 * - [StatsPosterWallPhysicsState] + [statsPosterWallGestures] (`StatsPosterWallPhysics.kt`): camera state,
 *   100%-width resting calibration, inertia fling, continuous pinch zoom, focus transitions, luminance sampler.
 * - [drawSinglePosterTile] / [drawLayerVisiblePosterTiles] / [drawPosterWallTransitionFrame] /
 *   [drawAllModeBlurredEdgeExtension] (`StatsPosterWallRenderer.kt`): pure `DrawScope` GPU render pipeline.
 * - [StatsPosterWallFocusedHudHost] / [FocusedTileOnCoverHud] / [EmptyPosterWallState] (`StatsPosterWallHud.kt`):
 *   isolated HUD recomposition scope & empty state.
 */
@Composable
internal fun FullUncroppedPinchCanvas(
    units: List<PosterWallBookUnit>,
    unitById: Map<String, PosterWallBookUnit>,
    granularity: StatsGranularity,
    periodOffset: Int = 0,
    groupBySeries: Boolean,
    isInsideSeriesDrillDown: Boolean,
    seriesSubUnitsBySeriesId: Map<String, List<PosterWallBookUnit>>,
    scrubbedBookIds: Set<String>?,
    pendingTransitionRequest: WallTransitionRequest?,
    onConsumeTransitionRequest: () -> Unit,
    pendingFocusUnitId: String?,
    onConsumePendingFocusUnitId: () -> Unit,
    dismissFocusNonce: Int,
    onCameraFocusedChanged: (Boolean) -> Unit,
    topInset: Dp,
    bottomInset: Dp,
    mainDockBottomDp: Dp,
    miniDockBottomDp: Dp,
    miniDockTopClearanceDp: Dp,
    palette: AppPalette,
    coverTick: Int = CoverAssetCache.versionTick,
    onRequestSeriesFlip: (String?, Offset) -> Unit,
    onOpenBookFromFocusedTile: (BookEntry, Rect?) -> Unit,
    onZoneLuminanceEvaluated: (topLum: Float, miniDockLum: Float, mainDockLum: Float) -> Unit,
    isTopBarHidden: Boolean = false,
    ambientLibraryBooks: List<BookEntry> = emptyList(),
    isVisibleState: androidx.compose.runtime.State<Boolean>? = null,
    onWallTransitionRunningChanged: (Boolean) -> Unit = {},
    onFocusTransitionActiveChanged: (Boolean) -> Unit = {},
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val style = LocalReadingStyle.current
    val echoFilterSpec = remember(style.statsEchoCoverFilter, palette.primary, palette.isLight) {
        buildStatsEchoFilterSpec(
            filter = style.statsEchoCoverFilter,
            themePrimary = palette.primary,
            isDark = !palette.isLight,
        )
    }

    // Pre-allocated 3D camera, matrix & sheen scratch (zero GC allocation during 144Hz 3D card flip!)
    val camera3d = remember { AndroidCamera3D() }
    val matrix3d = remember { AndroidMatrix() }
    val flipRenderScratch = remember { SeriesFlipRenderScratch() }
    val latestOnWallTransitionRunningState = rememberUpdatedState(onWallTransitionRunningChanged)
    val latestOnFocusTransitionActiveState = rememberUpdatedState(onFocusTransitionActiveChanged)

    // Build ambient library pool for surrounding manga-panel echo tiles so outer monochrome frames
    // showcase diverse covers across the user's library — except when drilled inside a series,
    // where surrounding frames strictly display volumes belonging to the opened series itself!
    val hideR18Waterfall = com.squartor.reader.ui.glass.LocalReadingStyle.current.hideR18InWaterfall
    val ambientEchoBooks = remember(ambientLibraryBooks, units, isInsideSeriesDrillDown, hideR18Waterfall) {
        if (isInsideSeriesDrillDown || ambientLibraryBooks.isEmpty()) {
            emptyList()
        } else {
            val coreLeadIds = units.mapTo(HashSet(units.size * 2)) { it.leadBook.id }
            val pickedIds = selectWaterfallBookIds(ambientLibraryBooks, maxCount = 32, hideR18 = hideR18Waterfall)
            val byBookId = ambientLibraryBooks.associateBy { it.id }
            val result = ArrayList<BookEntry>(32)
            val addedIds = HashSet<String>(32)
            // 优先使用有真实封面的非 TXT 书填充外围陪衬画格
            for (id in pickedIds) {
                val b = byBookId[id] ?: continue
                if (b.id !in coreLeadIds && b.format != BookFormat.txt && !b.coverPath.isNullOrBlank()) {
                    result.add(b)
                    addedIds.add(b.id)
                }
            }
            // 纯 TXT / 极少封面用户的兜底：用无封面/TXT 排版书封补足外围画格，避免统计墙四周留白
            if (result.size < 12) {
                for (b in ambientLibraryBooks) {
                    if (result.size >= 24) break
                    if (b.id in coreLeadIds || b.id in addedIds) continue
                    if (hideR18Waterfall && isLikelyR18Book(b)) continue
                    result.add(b)
                    addedIds.add(b.id)
                }
            }
            result
        }
    }
    val isWallVisibleNow = isVisibleState?.value ?: true
    LaunchedEffect(ambientEchoBooks, isWallVisibleNow) {
        if (ambientEchoBooks.isNotEmpty()) {
            val missing = ambientEchoBooks.filter { CoverAssetCache.getThumb(it.id) == null }
            if (missing.isNotEmpty()) {
                if (isWallVisibleNow) {
                    kotlinx.coroutines.delay(140L)
                } else {
                    // Defer off-screen echo cover disk decodes past cold-start first interactions
                    // so Tab 2 coldSplashPrebake never sparks 40ms decodeFileDescriptor bursts!
                    kotlinx.coroutines.delay(2_600L)
                    com.squartor.reader.AppInteractionQuietGate.awaitQuiet()
                }
                val stillMissing = missing.filter { CoverAssetCache.getThumb(it.id) == null }
                if (stillMissing.isNotEmpty()) {
                    CoverAssetCache.preloadBooks(
                        books = stillMissing,
                        includeExtendedAssets = false,
                        coalesceBatchUpdates = true,
                        isHomeRelevant = false,
                    )
                }
            }
        }
    }
    val wallUnitById = remember(unitById, ambientEchoBooks, palette.primary, palette.isLight) {
        if (ambientEchoBooks.isEmpty()) {
            unitById
        } else {
            HashMap<String, PosterWallBookUnit>(unitById.size + ambientEchoBooks.size).apply {
                putAll(unitById)
                for (book in ambientEchoBooks) {
                    val key = "echo_lib_${book.id}"
                    if (!containsKey(key)) {
                        val rawColor = CoverAssetCache.getAmbientColor(book, palette.primary)
                        put(
                            key,
                            PosterWallBookUnit(
                                id = key,
                                displayTitle = cleanBookTitle(book.title),
                                author = book.author,
                                leadBook = book,
                                memberBooks = listOf(book),
                                memberBookIds = setOf(book.id),
                                seconds = 0,
                                share = 0f,
                                spineColor = normalizeMatteSpineColor(rawColor, !palette.isLight),
                            ),
                        )
                    }
                }
            }
        }
    }
    val ambientPoolIds = remember(units, ambientEchoBooks, isInsideSeriesDrillDown) {
        if (isInsideSeriesDrillDown) {
            val withCovers = units.filter { it.leadBook.format != BookFormat.txt && !it.leadBook.coverPath.isNullOrBlank() }
            (withCovers.ifEmpty { units }).map { it.id }
        } else if (ambientEchoBooks.size >= 8) {
            ambientEchoBooks.map { "echo_lib_${it.id}" }
        } else {
            buildList(ambientEchoBooks.size + units.size) {
                for (b in ambientEchoBooks) add("echo_lib_${b.id}")
                for (u in units) add(u.id)
            }
        }
    }

    val latestUnitByIdState = rememberUpdatedState(wallUnitById)
    val latestGroupBySeriesState = rememberUpdatedState(groupBySeries)
    val latestInsideSeriesState = rememberUpdatedState(isInsideSeriesDrillDown)
    val latestSeriesSubsState = rememberUpdatedState(seriesSubUnitsBySeriesId)
    val latestOnLuminanceState = rememberUpdatedState(onZoneLuminanceEvaluated)
    val latestOnSeriesFlipState = rememberUpdatedState(onRequestSeriesFlip)
    val latestOnCameraFocusedChangedState = rememberUpdatedState(onCameraFocusedChanged)

    // Lightweight thumbnail map for 144Hz wall rendering (10x lower GPU bandwidth than full-res raw covers!)
    // 无封面与 TXT 书籍走缓存直读 + 后台 Dispatchers.Default 异步批量光栅化，彻底杜绝主线程
    // 420×592 StaticLayout 合成卡顿；真实封面与排版封面未就绪帧均走零开销哑光底色占位。
    val t2sEnabled = com.squartor.reader.ui.glass.LocalReadingStyle.current.convertAppTraditionalToSimplified
    val typoCoverTick = StatsTypographicCoverCache.versionTick
    val thumbsByUnitId = remember(wallUnitById, coverTick, typoCoverTick, palette.primary, t2sEnabled) {
        HashMap<String, ImageBitmap?>(wallUnitById.size).apply {
            for ((uid, u) in wallUnitById) {
                val hasRealCover = !StatsTypographicCoverCache.isCoverlessForStatsPoster(u.leadBook)
                if (hasRealCover) {
                    put(uid, CoverAssetCache.getThumb(u.leadBook.id))
                } else {
                    put(
                        uid,
                        StatsTypographicCoverCache.getCached(
                            book = u.leadBook,
                            palette = palette,
                            convertToSimplified = t2sEnabled,
                        ),
                    )
                }
            }
        }
    }
    LaunchedEffect(wallUnitById, palette.primary, t2sEnabled) {
        val missingTypoBooks = buildList {
            val seen = HashSet<String>(16)
            for (u in wallUnitById.values) {
                val hasRealCover = !StatsTypographicCoverCache.isCoverlessForStatsPoster(u.leadBook)
                if (!hasRealCover && seen.add(u.leadBook.id)) {
                    if (StatsTypographicCoverCache.getCached(u.leadBook, palette, t2sEnabled) == null) {
                        add(u.leadBook)
                    }
                }
            }
        }
        if (missingTypoBooks.isNotEmpty()) {
            val added = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                StatsTypographicCoverCache.prewarmBatch(
                    books = missingTypoBooks,
                    palette = palette,
                    convertToSimplified = t2sEnabled,
                )
            }
            if (added) {
                StatsTypographicCoverCache.notifyCacheUpdated()
            }
        }
    }
    LaunchedEffect(thumbsByUnitId, ambientPoolIds, echoFilterSpec.isMangaInkStyle, isWallVisibleNow) {
        if (echoFilterSpec.isMangaInkStyle && thumbsByUnitId.isNotEmpty()) {
            if (!isWallVisibleNow) {
                // Never fire 24-book halftone baking during cold-start off-screen Tab 2 prebake;
                // wait until idle & quiet (and prefer disk software decode -> 0 RenderThread readbacks!).
                kotlinx.coroutines.delay(2_800L)
                com.squartor.reader.AppInteractionQuietGate.awaitQuiet()
            }
            // Prioritize visible outer echo pool covers first so switching tiers immediately hits cache!
            val prioritized = buildList<Pair<ImageBitmap, String?>>(thumbsByUnitId.size) {
                val seen = HashSet<String>(ambientPoolIds.size)
                for (id in ambientPoolIds) {
                    if (seen.add(id)) {
                        thumbsByUnitId[id]?.let { bmp ->
                            add(bmp to wallUnitById[id]?.leadBook?.coverPath)
                        }
                    }
                }
                for ((id, bmp) in thumbsByUnitId) {
                    if (bmp != null && seen.add(id)) {
                        add(bmp to wallUnitById[id]?.leadBook?.coverPath)
                    }
                }
            }
            StatsMangaHalftoneCache.prewarmWithPaths(
                entries = prioritized,
                urgent = isWallVisibleNow,
            )
        }
    }

    var stageOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0F))
            .clipToBounds()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    stageOriginInRoot = coords.boundsInRoot().topLeft
                }
            },
    ) {
        val screenW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val screenH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val screenDiag = hypot(screenW, screenH).coerceAtLeast(1f)
        val topInsetPx = with(density) { topInset.toPx() }
        val topSafePx = with(density) { (topInset + if (isTopBarHidden) 12.dp else 64.dp).toPx() }
        val bottomSafePx = with(density) { miniDockTopClearanceDp.toPx() }
        val opticalCenterY = topSafePx + (screenH - topSafePx - bottomSafePx) * 0.5f

        val drawMetrics = remember(density, topInsetPx) {
            StatsPosterTileDrawMetrics.from(density = density, topInsetPx = topInsetPx)
        }

        val inputs = remember(units, coverTick) {
            units.map { u ->
                val aspect = if (u.leadBook.format == BookFormat.txt) {
                    0.706f
                } else {
                    CoverAssetCache.resolveCoverAspectCachedOnly(u.leadBook, CoverAssetCache.getThumb(u.leadBook.id))
                }
                UncroppedPosterInput(u.id, u.seconds, aspect)
            }
        }

        val posterLayoutMode = style.statsPosterLayoutMode
        val canvasLayout = remember(inputs, granularity, isInsideSeriesDrillDown, screenW, screenH, ambientPoolIds, posterLayoutMode) {
            UncroppedPosterCanvasLayout.layout(
                items = inputs,
                granularity = granularity,
                viewportWidth = screenW,
                viewportHeight = screenH,
                includeZeroSecondItems = isInsideSeriesDrillDown,
                ambientPoolIds = ambientPoolIds,
                layoutMode = posterLayoutMode,
            )
        }

        // Exact 100% screen-width resting camera for core timed cluster across Week / Month / Year
        // (By-Book, By-Series, AND Series volume drill-down) & identity 1.0x full-bleed in `All` mode!
        val restingCamera = remember(canvasLayout, screenW, screenH, opticalCenterY, topSafePx) {
            UncroppedPosterCanvasLayout.computeFitWidthRestingCamera(
                layout = canvasLayout,
                viewportWidth = screenW,
                viewportHeight = screenH,
                opticalCenterY = opticalCenterY,
                topSafePx = topSafePx,
            )
        }
        val latestLayoutState = rememberUpdatedState(canvasLayout)
        val latestRestingCameraState = rememberUpdatedState(restingCamera)

        val layoutContextKey = remember(granularity, groupBySeries, isInsideSeriesDrillDown, units, posterLayoutMode) {
            buildString {
                append(granularity.ordinal)
                append(':')
                append(posterLayoutMode.ordinal)
                append(':')
                append(if (groupBySeries) 'S' else 'B')
                append(':')
                append(if (isInsideSeriesDrillDown) 'D' else 'T')
                append(':')
                append(units.size)
                units.take(6).forEach {
                    append('|')
                    append(it.id)
                    append('=')
                    append(it.seconds)
                }
            }
        }

        val convertAppT2S = com.squartor.reader.ui.glass.LocalReadingStyle.current.convertAppTraditionalToSimplified
        val tileLabelMemoCache = remember(density, convertAppT2S) { HashMap<String, PremeasuredTileLabels>(96) }
        val tileLabelsBySourceId = remember(units, canvasLayout.macroTiles, restingCamera.zoom, density, convertAppT2S) {
            premeasurePosterTileLabels(
                unitById = unitById,
                macroTiles = canvasLayout.macroTiles,
                restingZoom = restingCamera.zoom,
                density = density,
                textMeasurer = textMeasurer,
                memoCache = tileLabelMemoCache,
                convertAppTraditionalToSimplified = convertAppT2S,
            )
        }

        val wallStructuralViewKey = remember(granularity, posterLayoutMode, groupBySeries, isInsideSeriesDrillDown, periodOffset) {
            "${granularity.ordinal}:${posterLayoutMode.ordinal}:${if (groupBySeries) 'S' else 'B'}:${if (isInsideSeriesDrillDown) 'D' else 'T'}:$periodOffset"
        }

        val physics = remember {
            StatsPosterWallPhysicsState(
                initialLayout = canvasLayout,
                initialUnitMap = wallUnitById,
                initialThumbs = thumbsByUnitId,
                initialLabels = tileLabelsBySourceId,
                initialContextKey = layoutContextKey,
                initialStructuralViewKey = wallStructuralViewKey,
            )
        }

        // Freeze wall layout geometry while a book is focused (including when opening Reader from
        // the focused card and returning back to it!) so reading-duration changes never swap tiles
        // underneath the open focus card or push the focused cover off-screen. Metadata (`wallUnitById`)
        // stays live so duration/progress update on the card, and once the focus card is dismissed,
        // the wall smoothly cross-morphs into the new ranking!
        val structuralViewKey = Triple(granularity, groupBySeries, isInsideSeriesDrillDown)
        val focusLayoutFreezeHolder = remember {
            object {
                var active = false
                var structuralKey: Triple<StatsGranularity, Boolean, Boolean>? = null
                var frozenLayout: UncroppedPosterCanvasResult? = null
                var frozenLabels: Map<String, PremeasuredTileLabels>? = null
                var frozenUnitMap: Map<String, PosterWallBookUnit>? = null
                var frozenThumbs: Map<String, ImageBitmap?>? = null
                var frozenRestingCamera: RestingWallCamera? = null
                var frozenContextKey: String? = null
                fun clear() {
                    active = false
                    structuralKey = null
                    frozenLayout = null
                    frozenLabels = null
                    frozenUnitMap = null
                    frozenThumbs = null
                    frozenRestingCamera = null
                    frozenContextKey = null
                }
            }
        }
        val hasActiveFocusNow = physics.activeFocus != null
        if (focusLayoutFreezeHolder.active && focusLayoutFreezeHolder.structuralKey != structuralViewKey) {
            focusLayoutFreezeHolder.clear()
        }
        if (hasActiveFocusNow) {
            if (!focusLayoutFreezeHolder.active) {
                focusLayoutFreezeHolder.active = true
                focusLayoutFreezeHolder.structuralKey = structuralViewKey
                focusLayoutFreezeHolder.frozenLayout = canvasLayout
                focusLayoutFreezeHolder.frozenLabels = tileLabelsBySourceId
                focusLayoutFreezeHolder.frozenUnitMap = wallUnitById
                focusLayoutFreezeHolder.frozenThumbs = thumbsByUnitId
                focusLayoutFreezeHolder.frozenRestingCamera = restingCamera
                focusLayoutFreezeHolder.frozenContextKey = layoutContextKey
            }
        } else if (focusLayoutFreezeHolder.active) {
            val prevFrozenLayout = focusLayoutFreezeHolder.frozenLayout
            val prevFrozenLabels = focusLayoutFreezeHolder.frozenLabels
            val prevFrozenUnitMap = focusLayoutFreezeHolder.frozenUnitMap
            val prevFrozenThumbs = focusLayoutFreezeHolder.frozenThumbs
            focusLayoutFreezeHolder.clear()
            if (prevFrozenLayout != null && prevFrozenLabels != null &&
                (prevFrozenLayout.macroWidth != canvasLayout.macroWidth ||
                    prevFrozenLayout.macroHeight != canvasLayout.macroHeight ||
                    prevFrozenLayout.macroTiles != canvasLayout.macroTiles)
            ) {
                val mergedPrevUnits = if (prevFrozenUnitMap != null) {
                    HashMap<String, PosterWallBookUnit>(prevFrozenUnitMap.size + wallUnitById.size).apply {
                        putAll(prevFrozenUnitMap)
                        putAll(wallUnitById)
                    }
                } else {
                    wallUnitById
                }
                val mergedPrevThumbs = if (prevFrozenThumbs != null) {
                    HashMap<String, ImageBitmap?>(prevFrozenThumbs.size + thumbsByUnitId.size).apply {
                        putAll(prevFrozenThumbs)
                        putAll(thumbsByUnitId)
                    }
                } else {
                    thumbsByUnitId
                }
                physics.triggerDeferredReflowMorph(
                    fromLayout = prevFrozenLayout,
                    fromUnitMap = mergedPrevUnits,
                    fromThumbs = mergedPrevThumbs,
                    fromLabels = prevFrozenLabels,
                    newContextKey = layoutContextKey,
                    restingCamera = restingCamera,
                )
            }
        }
        val effectiveCanvasLayout = if (focusLayoutFreezeHolder.active) {
            focusLayoutFreezeHolder.frozenLayout ?: canvasLayout
        } else {
            canvasLayout
        }
        val effectiveTileLabels = if (focusLayoutFreezeHolder.active) {
            focusLayoutFreezeHolder.frozenLabels ?: tileLabelsBySourceId
        } else {
            tileLabelsBySourceId
        }
        // Keep every surrounding echo tile from the frozen layout present while overlaying fresh live
        // duration/progress metadata for core units (prevents black holes when ambientEchoBooks changes!).
        val effectiveWallUnitById = if (focusLayoutFreezeHolder.active) {
            val frozenMap = focusLayoutFreezeHolder.frozenUnitMap
            if (frozenMap == null || frozenMap === wallUnitById) {
                wallUnitById
            } else {
                HashMap<String, PosterWallBookUnit>(frozenMap.size + wallUnitById.size).apply {
                    putAll(frozenMap)
                    putAll(wallUnitById)
                }
            }
        } else {
            wallUnitById
        }
        val effectiveThumbsByUnitId = if (focusLayoutFreezeHolder.active) {
            val frozenT = focusLayoutFreezeHolder.frozenThumbs
            if (frozenT == null || frozenT === thumbsByUnitId) {
                thumbsByUnitId
            } else {
                HashMap<String, ImageBitmap?>(frozenT.size + thumbsByUnitId.size).apply {
                    putAll(frozenT)
                    for ((k, v) in thumbsByUnitId) {
                        if (v != null || !containsKey(k)) put(k, v)
                    }
                }
            }
        } else {
            thumbsByUnitId
        }
        val effectiveRestingCamera = if (focusLayoutFreezeHolder.active) {
            focusLayoutFreezeHolder.frozenRestingCamera ?: restingCamera
        } else {
            restingCamera
        }
        val effectiveLayoutContextKey = if (focusLayoutFreezeHolder.active) {
            focusLayoutFreezeHolder.frozenContextKey ?: layoutContextKey
        } else {
            layoutContextKey
        }
        val latestEffectiveLayoutState = rememberUpdatedState(effectiveCanvasLayout)
        val latestEffectiveRestingCameraState = rememberUpdatedState(effectiveRestingCamera)
        val latestEffectiveUnitByIdState = rememberUpdatedState(effectiveWallUnitById)

        // Full-HD cover ONLY for the single camera-zoomed book (loads crisp raw HD on IO when focused!)
        val focusedLeadBook = physics.activeFocus?.unit?.leadBook
        LaunchedEffect(focusedLeadBook?.id, focusedLeadBook?.coverPath) {
            val fBook = focusedLeadBook ?: return@LaunchedEffect
            if (fBook.format != BookFormat.txt &&
                !fBook.coverPath.isNullOrBlank() &&
                CoverAssetCache.getRawCoverBitmap(fBook.id)?.takeIf { !it.isRecycled } == null
            ) {
                CoverAssetCache.ensureLoaded(fBook)
            }
        }
        val focusedRawCover = remember(physics.activeFocus?.unit?.id, coverTick, palette.primary, t2sEnabled) {
            val fBook = physics.activeFocus?.unit?.leadBook
            if (fBook != null && fBook.format != BookFormat.txt && !fBook.coverPath.isNullOrBlank()) {
                CoverAssetCache.getRawCoverBitmap(fBook.id)?.takeIf { !it.isRecycled }?.asImageBitmap()
                    ?: CoverAssetCache.getThumb(fBook.id)
                    ?: StatsTypographicCoverCache.getOrCreate(fBook, palette, t2sEnabled)
            } else if (fBook != null) {
                StatsTypographicCoverCache.getOrCreate(fBook, palette, t2sEnabled)
            } else {
                null
            }
        }

        // Frame-0 synchronous fit-width camera & zero-flash transition latches (run BEFORE Canvas draws!)
        val hasNewPendingTransition = pendingTransitionRequest != null &&
            pendingTransitionRequest.nonce != physics.handledTransitionNonce
        physics.syncFrame0CameraIfNeeded(
            screenW = screenW,
            screenH = screenH,
            layoutContextKey = effectiveLayoutContextKey,
            restingCamera = effectiveRestingCamera,
            structuralViewKey = wallStructuralViewKey,
            hasPendingTransition = hasNewPendingTransition,
        )
        physics.latchTransitionIfNeeded(
            pendingTransitionRequest = pendingTransitionRequest,
            layoutContextKey = effectiveLayoutContextKey,
            restingCamera = effectiveRestingCamera,
            incomingLayout = effectiveCanvasLayout,
            incomingUnitMap = effectiveWallUnitById,
            incomingThumbs = effectiveThumbsByUnitId,
            incomingLabels = effectiveTileLabels,
            structuralViewKey = wallStructuralViewKey,
        )

        LaunchedEffect(physics.handledTransitionNonce) {
            physics.runTransitionAnimation(
                scope = scope,
                onConsumeTransitionRequest = onConsumeTransitionRequest,
                onCameraFocusedChanged = latestOnCameraFocusedChangedState.value,
            )
        }
        val isWallTransitionRunning = physics.frozenTransitionLayer != null
        LaunchedEffect(isWallTransitionRunning) {
            latestOnWallTransitionRunningState.value(isWallTransitionRunning)
        }
        val isFocusTransitionActive = physics.focusProgressAnim.isRunning ||
            (physics.activeFocus != null && physics.isReleasingFocus)
        LaunchedEffect(isFocusTransitionActive) {
            latestOnFocusTransitionActiveState.value(isFocusTransitionActive)
        }
        DisposableEffect(Unit) {
            onDispose {
                latestOnWallTransitionRunningState.value(false)
                latestOnFocusTransitionActiveState.value(false)
            }
        }

        LaunchedEffect(effectiveCanvasLayout, wallUnitById, thumbsByUnitId, effectiveTileLabels, physics.frozenTransitionLayer == null) {
            physics.updateStableSnapshotIfIdle(
                canvasLayout = effectiveCanvasLayout,
                unitById = wallUnitById,
                thumbsByUnitId = thumbsByUnitId,
                tileLabelsBySourceId = effectiveTileLabels,
            )
        }

        // External dismiss request (BackHandler / top controls / tier switch)
        LaunchedEffect(dismissFocusNonce) {
            if (dismissFocusNonce > 0 && physics.activeFocus != null && !physics.isReleasingFocus) {
                physics.releaseCameraFocus(scope, latestOnCameraFocusedChangedState.value)
            }
        }

        // External focus request from the expanded Stats Dashboard leaderboard
        LaunchedEffect(pendingFocusUnitId, effectiveCanvasLayout) {
            val targetId = pendingFocusUnitId ?: return@LaunchedEffect
            onConsumePendingFocusUnitId()
            physics.focusCoreUnitById(
                targetId = targetId,
                canvasLayout = effectiveCanvasLayout,
                unitById = unitById,
                restingCamera = effectiveRestingCamera,
                isInsideSeriesDrillDown = latestInsideSeriesState.value,
                screenW = screenW,
                screenH = screenH,
                topSafePx = topSafePx,
                bottomSafePx = bottomSafePx,
                opticalCenterY = opticalCenterY,
                scope = scope,
                view = view,
                onCameraFocusedChanged = latestOnCameraFocusedChangedState.value,
            )
        }

        // Re-calibrate camera to exact 100% screen-width fit on context change or untouched layout refinement
        LaunchedEffect(effectiveLayoutContextKey, effectiveRestingCamera, wallStructuralViewKey) {
            physics.recalibrateRestingCamera(
                scope = this,
                layoutContextKey = effectiveLayoutContextKey,
                restingCamera = effectiveRestingCamera,
                onCameraFocusedChanged = latestOnCameraFocusedChangedState.value,
                structuralViewKey = wallStructuralViewKey,
            )
        }

        // Isolated 110ms-throttled 3-zone adaptive luminance sampler
        StatsPosterWallZoneLuminanceEffect(
            physics = physics,
            canvasLayout = canvasLayout,
            unitById = unitById,
            coverTick = coverTick,
            density = density,
            screenW = screenW,
            screenH = screenH,
            topInset = topInset,
            mainDockBottomDp = mainDockBottomDp,
            miniDockBottomDp = miniDockBottomDp,
            latestOnLuminanceState = latestOnLuminanceState,
        )

        // Derived gate keeps pan/zoom strictly draw-phase in infinite modes (0 recompositions while panning!)
        val showAllModeEdgeBlur by remember(effectiveCanvasLayout, screenW, screenH) {
            derivedStateOf { physics.shouldShowAllModeEdgeBlur(effectiveCanvasLayout, screenW, screenH) }
        }

        // Unified 144Hz Gesture + Single-Canvas GPU Stage + Isolated Focused HUD Layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statsPosterWallGestures(
                    physics = physics,
                    screenW = screenW,
                    screenH = screenH,
                    topSafePx = topSafePx,
                    bottomSafePx = bottomSafePx,
                    opticalCenterY = opticalCenterY,
                    scope = scope,
                    view = view,
                    latestLayoutState = latestEffectiveLayoutState,
                    latestRestingCameraState = latestEffectiveRestingCameraState,
                    latestUnitByIdState = latestEffectiveUnitByIdState,
                    latestGroupBySeriesState = latestGroupBySeriesState,
                    latestInsideSeriesState = latestInsideSeriesState,
                    latestSeriesSubsState = latestSeriesSubsState,
                    latestOnSeriesFlipState = latestOnSeriesFlipState,
                    latestOnCameraFocusedChangedState = latestOnCameraFocusedChangedState,
                ),
        ) {
            // Optional per-zone blurred edge extension layer (`全部` mode perimeter focus / overscroll)
            if (showAllModeEdgeBlur) {
                val edgeBlurRadiusPx = with(density) { 28.dp.toPx() }
                val edgeBlurEffect = remember(edgeBlurRadiusPx) {
                    BlurEffect(
                        radiusX = edgeBlurRadiusPx,
                        radiusY = edgeBlurRadiusPx,
                        edgeTreatment = TileMode.Clamp,
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { renderEffect = edgeBlurEffect },
                ) {
                    val (curPX, curPY, curZ) = physics.currentCameraTransform()
                    val foc = physics.activeFocus
                    val focT = if (foc != null) physics.focusProgressAnim.value.coerceIn(0f, 1f) else 0f
                    drawAllModeBlurredEdgeExtension(
                        canvasLayout = effectiveCanvasLayout,
                        units = units,
                        unitById = effectiveWallUnitById,
                        thumbsByUnitId = effectiveThumbsByUnitId,
                        curPX = curPX,
                        curPY = curPY,
                        curZ = curZ,
                        foc = foc,
                        focT = focT,
                        edgeBlurRadiusPx = edgeBlurRadiusPx,
                        palettePrimary = palette.primary,
                    )
                }
            }

            // Single-shot Offscreen GraphicsLayers for `SeriesCardFlip`, `TierZoomMorph`, & `GroupingMorph`:
            // Records old & new walls ONCE on Frame 0 and composites GPU textured quads per frame instead of
            // redrawing ~50-100 live tiles + ColorMatrix + manga screentone + 50-75 perspective drawText calls!
            val morphOutLayer = rememberGraphicsLayer()
            val morphInLayer = rememberGraphicsLayer()
            val morphCacheState = remember {
                object {
                    var recorded = false
                    var nonce = -1
                    var w = 0
                    var h = 0
                    var inCoverTick = -1
                    var outFlipTiles: List<SeriesFlipTileEntry> = emptyList()
                    var inFlipTiles: List<SeriesFlipTileEntry> = emptyList()
                    fun release() {
                        if (recorded) {
                            recorded = false
                            nonce = -1
                            w = 0
                            h = 0
                            inCoverTick = -1
                            outFlipTiles = emptyList()
                            inFlipTiles = emptyList()
                            morphOutLayer.alpha = 1f
                            morphInLayer.alpha = 1f
                            morphOutLayer.compositingStrategy = LayerCompositingStrategy.Auto
                            morphInLayer.compositingStrategy = LayerCompositingStrategy.Auto
                        }
                    }
                }
            }
            DisposableEffect(morphOutLayer, morphInLayer) {
                onDispose { morphCacheState.release() }
            }

            // Primary 144Hz GPU Poster Wall Canvas (resting wall, elastic in-grid focus, & GPU transitions)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val halftoneTick = if (echoFilterSpec.isMangaInkStyle) {
                    StatsMangaHalftoneCache.versionTick
                } else {
                    0
                }
                val effectiveCoverTick = coverTick * 31 + halftoneTick
                val frozen = physics.frozenTransitionLayer
                val transP = if (physics.transitionFreshStart) {
                    0f
                } else {
                    physics.transitionProgressAnim.value.coerceIn(0f, 1f)
                }

                if (frozen != null && transP < 0.998f) {
                    val isMorph = frozen.kind == WallTransitionKind.TierZoomMorph ||
                        frozen.kind == WallTransitionKind.GroupingMorph
                    val isSeriesFlip = frozen.kind == WallTransitionKind.SeriesCardFlip
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if ((isMorph || isSeriesFlip) && wPx > 0 && hPx > 0) {
                        val curNonce = physics.handledTransitionNonce
                        val needFullRecord = !morphCacheState.recorded ||
                            morphCacheState.nonce != curNonce ||
                            morphCacheState.w != wPx ||
                            morphCacheState.h != hPx
                        val needRefreshInLayer = !needFullRecord && morphCacheState.inCoverTick != effectiveCoverTick
                        val layerSize = IntSize(wPx, hPx)
                        if (needFullRecord) {
                            morphOutLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            morphOutLayer.alpha = 1f
                            morphOutLayer.record(size = layerSize) {
                                drawRect(Color(0xFF0A0B0F))
                                drawLayerVisiblePosterTiles(
                                    layerLayout = frozen.layout,
                                    layerUnitMap = frozen.unitById,
                                    layerThumbs = frozen.thumbsByUnitId,
                                    layerLabels = frozen.labelsBySourceId,
                                    camPanX = frozen.panX,
                                    camPanY = frozen.panY,
                                    camZoom = frozen.zoom.coerceAtLeast(0.08f),
                                    layerAlpha = 1f,
                                    focusedTile = null,
                                    focusT = 0f,
                                    focusedRawCover = null,
                                    scrubbedBookIds = scrubbedBookIds,
                                    heroSlotAlpha = heroSlotAlpha,
                                    echoFilterSpec = echoFilterSpec,
                                    palette = palette,
                                    metrics = drawMetrics,
                                )
                            }
                            if (isSeriesFlip) {
                                morphCacheState.outFlipTiles = buildSeriesFlipTileEntries(
                                    layout = frozen.layout,
                                    panX = frozen.panX,
                                    panY = frozen.panY,
                                    zoom = frozen.zoom,
                                    viewportW = size.width,
                                    viewportH = size.height,
                                    originPx = frozen.originPx,
                                    screenDiag = screenDiag,
                                )
                            } else {
                                morphCacheState.outFlipTiles = emptyList()
                            }
                        }
                        if (needFullRecord || needRefreshInLayer) {
                            morphInLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            morphInLayer.alpha = 1f
                            morphInLayer.record(size = layerSize) {
                                drawRect(Color(0xFF0A0B0F))
                                drawLayerVisiblePosterTiles(
                                    layerLayout = canvasLayout,
                                    layerUnitMap = wallUnitById,
                                    layerThumbs = thumbsByUnitId,
                                    layerLabels = tileLabelsBySourceId,
                                    camPanX = physics.panX,
                                    camPanY = physics.panY,
                                    camZoom = physics.userZoom.coerceAtLeast(0.08f),
                                    layerAlpha = 1f,
                                    focusedTile = null,
                                    focusT = 0f,
                                    focusedRawCover = null,
                                    scrubbedBookIds = scrubbedBookIds,
                                    heroSlotAlpha = heroSlotAlpha,
                                    echoFilterSpec = echoFilterSpec,
                                    palette = palette,
                                    metrics = drawMetrics,
                                )
                            }
                            if (isSeriesFlip) {
                                morphCacheState.inFlipTiles = buildSeriesFlipTileEntries(
                                    layout = canvasLayout,
                                    panX = physics.panX,
                                    panY = physics.panY,
                                    zoom = physics.userZoom,
                                    viewportW = size.width,
                                    viewportH = size.height,
                                    originPx = frozen.originPx,
                                    screenDiag = screenDiag,
                                )
                            } else {
                                morphCacheState.inFlipTiles = emptyList()
                            }
                            morphCacheState.recorded = true
                            morphCacheState.nonce = curNonce
                            morphCacheState.w = wPx
                            morphCacheState.h = hPx
                            morphCacheState.inCoverTick = effectiveCoverTick
                        }
                        if (isSeriesFlip) {
                            drawCachedSeriesCardFlipFrame(
                                outLayer = morphOutLayer,
                                inLayer = morphInLayer,
                                outTiles = morphCacheState.outFlipTiles,
                                inTiles = morphCacheState.inFlipTiles,
                                direction = frozen.direction,
                                transP = transP,
                                camera3d = camera3d,
                                matrix3d = matrix3d,
                                scratch = flipRenderScratch,
                            )
                        } else {
                            val isTier = frozen.kind == WallTransitionKind.TierZoomMorph
                            val widening = frozen.direction > 0f
                            val outDelta = if (isTier) (if (widening) -0.12f else 0.14f) else (if (widening) -0.08f else 0.08f)
                            val inStart = if (isTier) (if (widening) 1.12f else 0.88f) else (if (widening) 1.07f else 0.92f)
                            val outScale = 1f + outDelta * transP
                            val inScale = inStart + (1f - inStart) * transP
                            val outAlpha = (1f - transP * 1.16f).coerceIn(0f, 1f)
                            val inAlpha = ((transP - 0.05f) / 0.95f).coerceIn(0f, 1f)
                            val pivot = Offset(size.width * 0.5f, size.height * 0.5f)
                            if (outAlpha > 0.01f) {
                                morphOutLayer.alpha = outAlpha
                                withTransform({ scale(outScale, outScale, pivot = pivot) }) {
                                    drawLayer(morphOutLayer)
                                }
                            }
                            if (inAlpha > 0.01f) {
                                morphInLayer.alpha = inAlpha
                                withTransform({ scale(inScale, inScale, pivot = pivot) }) {
                                    drawLayer(morphInLayer)
                                }
                            }
                        }
                    } else {
                        drawPosterWallTransitionFrame(
                            frozen = frozen,
                            transP = transP,
                            screenDiag = screenDiag,
                            canvasLayout = canvasLayout,
                            unitById = wallUnitById,
                            thumbsByUnitId = thumbsByUnitId,
                            tileLabelsBySourceId = tileLabelsBySourceId,
                            panX = physics.panX,
                            panY = physics.panY,
                            userZoom = physics.userZoom,
                            scrubbedBookIds = scrubbedBookIds,
                            heroSlotAlpha = heroSlotAlpha,
                            camera3d = camera3d,
                            matrix3d = matrix3d,
                            echoFilterSpec = echoFilterSpec,
                            palette = palette,
                            metrics = drawMetrics,
                        )
                    }
                } else {
                    morphCacheState.release()
                    val (curPX, curPY, curZ) = physics.currentCameraTransform()
                    val foc = physics.activeFocus
                    val focT = if (foc != null) physics.focusProgressAnim.value.coerceIn(0f, 1f) else 0f
                    val allowBakeNow = isVisibleState?.value ?: true
                    drawLayerVisiblePosterTiles(
                        layerLayout = effectiveCanvasLayout,
                        layerUnitMap = effectiveWallUnitById,
                        layerThumbs = effectiveThumbsByUnitId,
                        layerLabels = effectiveTileLabels,
                        camPanX = curPX,
                        camPanY = curPY,
                        camZoom = curZ,
                        layerAlpha = 1f,
                        focusedTile = foc,
                        focusT = focT,
                        focusedRawCover = focusedRawCover,
                        scrubbedBookIds = scrubbedBookIds,
                        heroSlotAlpha = heroSlotAlpha,
                        echoFilterSpec = echoFilterSpec,
                        palette = palette,
                        metrics = drawMetrics,
                        allowHalftoneBake = allowBakeNow,
                    )
                }
            }

            // Isolated focused-tile HUD scope (HUD fade/Hero animations never recompose the Canvas!)
            StatsPosterWallFocusedHudHost(
                physics = physics,
                unitById = effectiveWallUnitById,
                tileLabelsBySourceId = effectiveTileLabels,
                drawMetrics = drawMetrics,
                stageOriginInRoot = stageOriginInRoot,
                heroSlotAlpha = heroSlotAlpha,
                palette = palette,
                onDismiss = { physics.releaseCameraFocus(scope, latestOnCameraFocusedChangedState.value) },
                onOpenBookFromFocusedTile = onOpenBookFromFocusedTile,
            )
        }
    }
}
