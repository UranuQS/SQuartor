package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient as AndroidLinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF as AndroidRectF
import android.graphics.Shader as AndroidShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.StageWaterfallBakeRequest
import com.squartor.reader.ui.glass.StageWaterfallGpuBakeSession
import com.squartor.reader.ui.glass.StageWaterfallStyleKey
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Wraps [ShelfTiltedCoverWaterfallCanvas] with a Reader-style `-20°` diagonal color-uncover sweep
 * whenever the active shelf's waterfall accent hue changes (e.g. changing sort mode or filter tab):
 * both OLD and NEW colored waterfalls keep flowing live on the exact same `flowTimeProvider` so the
 * covers never freeze while the new hue glides diagonally across from top-left to bottom-right.
 */
@Composable
internal fun ShelfTiltedCoverWaterfallWithDiagonalWipe(
    shelfKey: String,
    shelfScopedBooks: List<BookEntry>,
    coverBookIds: List<String>,
    palette: AppPalette,
    washSeedColor: Color,
    filterMode: LightWaterfallFilter,
    isGradientMapMode: Boolean,
    canvasBackgroundColor: Color,
    convertToSimplified: Boolean,
    isRobolectric: Boolean,
    flowTimeProvider: () -> Float,
    onWipeFrameBucket: ((Int) -> Unit)? = null,
) {
    var displayedSeedColor by remember(shelfKey) { mutableStateOf(washSeedColor) }
    var previousSeedColor by remember(shelfKey) { mutableStateOf<Color?>(null) }
    val wipeProgress = remember(shelfKey) { Animatable(1f) }
    val oldClipPath = remember { Path() }
    // Ping-pong off-thread GPU bake sessions: keeps BOTH the newly revealed waterfall AND the
    // receding old waterfall on HardwareRenderer-backed HardwareBitmaps throughout the 420ms
    // diagonal wipe (0 main-RenderThread AGSL RenderEffect fallback during post-reader reorder!).
    val bakeSessions = remember(shelfKey) {
        arrayOf(StageWaterfallGpuBakeSession(), StageWaterfallGpuBakeSession())
    }
    var activeBakeSlot by remember(shelfKey) { mutableIntStateOf(0) }
    DisposableEffect(shelfKey) {
        onDispose {
            bakeSessions[0].dispose()
            bakeSessions[1].dispose()
        }
    }

    LaunchedEffect(shelfKey, washSeedColor, isGradientMapMode, filterMode, palette.isLight) {
        if (washSeedColor == displayedSeedColor) return@LaunchedEffect
        if (isGradientMapMode && coverBookIds.isNotEmpty()) {
            CoverAssetCache.prewarmWaterfallGradientTiles(
                bookIds = coverBookIds,
                washSeedColor = washSeedColor,
                filterMode = filterMode,
                isLight = palette.isLight,
            )
        }
        if (isRobolectric) {
            previousSeedColor = null
            displayedSeedColor = washSeedColor
            wipeProgress.snapTo(1f)
            return@LaunchedEffect
        }
        val nextSlot = 1 - activeBakeSlot
        previousSeedColor = displayedSeedColor
        activeBakeSlot = nextSlot
        displayedSeedColor = washSeedColor
        wipeProgress.snapTo(0f)
        // Give the off-thread HardwareRenderer worker a tiny window (up to 36ms, typically ~6-10ms)
        // to produce the first HardwareBitmap for the new seed color BEFORE sweeping the wipe,
        // avoiding any Frame-0 main-RenderThread AGSL RenderEffect fallback during Shelf reorder!
        val targetSeedArgb = washSeedColor.toArgb()
        withTimeoutOrNull(36L) {
            snapshotFlow {
                bakeSessions[nextSlot].latestFrameState.value?.styleKey?.seedArgb == targetSeedArgb
            }.first { it }
        }
        try {
            wipeProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = SHELF_WATERFALL_DIAGONAL_WIPE_MS,
                    easing = ShelfWaterfallDiagonalWipeEasing,
                ),
            )
        } finally {
            if (wipeProgress.value >= 0.995f) {
                previousSeedColor = null
                bakeSessions[1 - activeBakeSlot].trimMemory()
            }
        }
    }

    LaunchedEffect(wipeProgress, previousSeedColor, onWipeFrameBucket) {
        if (previousSeedColor == null || onWipeFrameBucket == null) return@LaunchedEffect
        snapshotFlow { (wipeProgress.value * 12f).toInt() }
            .distinctUntilChanged()
            .collect { step ->
                onWipeFrameBucket(10_000 + step)
            }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val oldSeed = previousSeedColor
        // Live NEW colored waterfall revealed cleanly on the left/top-left side of the diagonal seam
        ShelfTiltedCoverWaterfallCanvas(
            shelfScopedBooks = shelfScopedBooks,
            coverBookIds = coverBookIds,
            palette = palette,
            washSeedColor = displayedSeedColor,
            filterMode = filterMode,
            isGradientMapMode = isGradientMapMode,
            canvasBackgroundColor = canvasBackgroundColor,
            convertToSimplified = convertToSimplified,
            isRobolectric = isRobolectric,
            flowTimeProvider = flowTimeProvider,
            enableOffThreadGpuBake = true,
            externalStageGpuSession = bakeSessions[activeBakeSlot],
        )

        // Live OLD colored waterfall clipped to the remaining right/bottom-right polygon during the 420ms sweep
        if (oldSeed != null && wipeProgress.value < 0.999f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val p = wipeProgress.value.coerceIn(0f, 1f)
                        if (p >= 0.999f) return@drawWithContent
                        if (p <= 0.001f) {
                            this@drawWithContent.drawContent()
                            return@drawWithContent
                        }
                        val (seamTopX, seamBottomX) = computeShelfDiagonalWipeTopAndBottomX(
                            progress = p,
                            widthPx = size.width,
                            heightPx = size.height,
                        )
                        val rightEdge = size.width + 2f
                        oldClipPath.rewind()
                        oldClipPath.moveTo(seamTopX, -2f)
                        oldClipPath.lineTo(rightEdge, -2f)
                        oldClipPath.lineTo(rightEdge, size.height + 2f)
                        oldClipPath.lineTo(seamBottomX, size.height + 2f)
                        oldClipPath.close()
                        clipPath(oldClipPath) {
                            this@drawWithContent.drawContent()
                        }
                    },
            ) {
                ShelfTiltedCoverWaterfallCanvas(
                    shelfScopedBooks = shelfScopedBooks,
                    coverBookIds = coverBookIds,
                    palette = palette,
                    washSeedColor = oldSeed,
                    filterMode = filterMode,
                    isGradientMapMode = isGradientMapMode,
                    canvasBackgroundColor = canvasBackgroundColor,
                    convertToSimplified = convertToSimplified,
                    isRobolectric = isRobolectric,
                    flowTimeProvider = flowTimeProvider,
                    enableOffThreadGpuBake = true,
                    externalStageGpuSession = bakeSessions[1 - activeBakeSlot],
                )
            }
        }
    }
}

/**
 * Flowing -20° tilted cover waterfall synchronized 1:1 with ReadingNow's active waterfall filter
 * (`duotone`, `tritone`, `tinted`, `split`, `cinema`, and Dark `obsidianSkylight` AGSL shader).
 */
@Composable
internal fun ShelfTiltedCoverWaterfallCanvas(
    shelfScopedBooks: List<BookEntry>,
    coverBookIds: List<String>,
    palette: AppPalette,
    washSeedColor: Color,
    filterMode: LightWaterfallFilter,
    isGradientMapMode: Boolean,
    canvasBackgroundColor: Color,
    convertToSimplified: Boolean,
    isRobolectric: Boolean,
    flowTimeProvider: () -> Float,
    enableOffThreadGpuBake: Boolean = true,
    externalStageGpuSession: StageWaterfallGpuBakeSession? = null,
) {
    val isLight = palette.isLight
    val waterfallTick = CoverAssetCache.waterfallVersionTick
    val useAgslObsidianSkylight = !isRobolectric &&
        !isLight &&
        filterMode == LightWaterfallFilter.obsidianSkylight
    val useAgslHalftone = !isRobolectric &&
        filterMode == LightWaterfallFilter.halftone
    val agslStageModeKey = when {
        useAgslObsidianSkylight -> WATERFALL_STAGE_AGSL_OBSIDIAN
        useAgslHalftone && !isLight -> WATERFALL_STAGE_AGSL_DARK_HALFTONE
        useAgslHalftone && isLight -> WATERFALL_STAGE_AGSL_LIGHT_HALFTONE
        else -> 0
    }
    val stageAgslCache = remember { WaterfallStageAgslEffectCache() }
    val obsidianFloorColor = palette.unifiedDarkCanvas
    val canUseOffThreadGpuStage = enableOffThreadGpuBake &&
        agslStageModeKey != 0 &&
        coverBookIds.size >= 4 &&
        !isRobolectric &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val ownedStageGpuSession = remember(externalStageGpuSession == null) {
        if (externalStageGpuSession == null) StageWaterfallGpuBakeSession() else null
    }
    val stageGpuSession = externalStageGpuSession ?: ownedStageGpuSession!!
    DisposableEffect(ownedStageGpuSession) {
        onDispose { ownedStageGpuSession?.dispose() }
    }
    var canvasSizePx by remember { mutableStateOf(IntSize.Zero) }
    val stageDensity = LocalDensity.current.density
    val stageStyleKey = remember(
        canUseOffThreadGpuStage,
        agslStageModeKey,
        canvasSizePx,
        isLight,
        washSeedColor,
        obsidianFloorColor,
        canvasBackgroundColor,
        filterMode,
        stageDensity,
    ) {
        if (!canUseOffThreadGpuStage || canvasSizePx.width <= 2 || canvasSizePx.height <= 2) {
            null
        } else {
            val logicalH = (canvasSizePx.height * 2.0f).roundToInt().coerceAtLeast(canvasSizePx.height)
            StageWaterfallStyleKey(
                modeKey = agslStageModeKey,
                width = canvasSizePx.width,
                layerHeight = canvasSizePx.height,
                logicalHeight = logicalH,
                isLight = isLight,
                seedArgb = washSeedColor.toArgb(),
                floorArgb = obsidianFloorColor.toArgb(),
                bgArgb = canvasBackgroundColor.toArgb(),
                filterOrd = filterMode.ordinal,
                densityKey = (stageDensity * 100f).roundToInt(),
            )
        }
    }
    val waterfallTickState = remember { mutableIntStateOf(waterfallTick) }
    waterfallTickState.intValue = waterfallTick
    val latestFlowTimeProvider by rememberUpdatedState(flowTimeProvider)
    val pagerTransitioningState = com.squartor.reader.ui.glass.LocalPagerTransitioningState.current
    LaunchedEffect(
        stageStyleKey,
        coverBookIds,
        isLight,
        washSeedColor,
        obsidianFloorColor,
        canvasBackgroundColor,
        filterMode,
        isGradientMapMode,
    ) {
        val key = stageStyleKey ?: return@LaunchedEffect
        snapshotFlow {
            val isTabSliding = pagerTransitioningState?.value == true
            val needsInit = stageGpuSession.latestFrameState.value?.styleKey != key
            if (isTabSliding && !needsInit) {
                null
            } else {
                Triple(
                    waterfallTickState.intValue,
                    latestFlowTimeProvider(),
                    needsInit,
                )
            }
        }.distinctUntilChanged().collect { triple ->
            if (triple == null) return@collect
            val (tick, flowSec, _) = triple
            if (tick < 0) return@collect
            stageGpuSession.submit(
                StageWaterfallBakeRequest(
                    styleKey = key,
                    bookIds = coverBookIds,
                    versionTick = tick,
                    flowSeconds = flowSec,
                    bgColor = canvasBackgroundColor,
                    washSeedColor = washSeedColor,
                    floorColor = obsidianFloorColor,
                    filterMode = filterMode,
                    isGradientMapMode = isGradientMapMode,
                    useAgslObsidianSkylight = useAgslObsidianSkylight,
                    useAgslHalftone = useAgslHalftone,
                    density = key.densityKey / 100f,
                ),
            )
        }
    }

    val paint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
    }
    val dstRect = remember { AndroidRectF() }
    val coverlessFallbackBooks = remember(shelfScopedBooks, coverBookIds) {
        if (coverBookIds.size >= 4) {
            emptyList()
        } else {
            val coveredSet = coverBookIds.toHashSet()
            shelfScopedBooks.filter { it.id !in coveredSet }.take(24)
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                if (sz != canvasSizePx) canvasSizePx = sz
            }
            .graphicsLayer {
                val curW = size.width.roundToInt().coerceAtLeast(1)
                val curH = size.height.roundToInt().coerceAtLeast(1)
                val bakedReady = stageStyleKey != null &&
                    stageStyleKey.width == curW &&
                    stageStyleKey.layerHeight == curH &&
                    stageGpuSession.latestFrameState.value?.styleKey == stageStyleKey
                if (agslStageModeKey == 0 || bakedReady) {
                    renderEffect = null
                    return@graphicsLayer
                }
                val curLogicalH = (size.height * 2.0f).roundToInt().coerceAtLeast(curH)
                renderEffect = stageAgslCache.resolveWaterfallStageAgslEffect(
                    modeKey = agslStageModeKey,
                    w = curW,
                    layerH = curH,
                    logicalH = curLogicalH,
                    density = this.density,
                    seedColor = washSeedColor,
                    floorColor = obsidianFloorColor,
                )
            },
    ) {
        if (waterfallTick < 0) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        val curW = w.roundToInt().coerceAtLeast(1)
        val curH = h.roundToInt().coerceAtLeast(1)
        val baked = if (stageStyleKey != null &&
            stageStyleKey.width == curW &&
            stageStyleKey.layerHeight == curH
        ) {
            stageGpuSession.latestFrameState.value?.takeIf { it.styleKey == stageStyleKey }
        } else {
            null
        }
        if (baked != null) {
            drawImage(
                image = baked.bitmap,
                dstSize = IntSize(curW, curH),
                filterQuality = FilterQuality.None,
            )
            return@Canvas
        }
        val flowSeconds = flowTimeProvider()

        if (coverBookIds.size >= 4) {
            // 1:1 ReadingNow flowing diagonal waterfall & active filter pipeline.
            // Pass logicalH = h * 2.0f so covers stay vivid down across the straddling capsule's
            // upper half while our 78dp AGSL progressive blur owns the seamless bottom dissolve.
            drawIntoCanvas { canvas ->
                CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                    canvas = canvas.nativeCanvas,
                    w = w,
                    h = h * 2.0f,
                    bookIds = coverBookIds,
                    flowTimeSeconds = flowSeconds,
                    isLight = isLight,
                    bgColor = canvasBackgroundColor,
                    skipFullClear = true,
                    washSeedColor = washSeedColor,
                    filterMode = filterMode,
                    useAgslGradientMap = isGradientMapMode,
                    skipScrimOverlay = true,
                    useAgslObsidianSkylight = useAgslObsidianSkylight,
                    useAgslHalftone = useAgslHalftone,
                )
            }
            return@Canvas
        }

        // Mixed shelf (>= 4 books total, 1–3 with real covers + rest TXT): flow covers + Bunko tiles together
        drawRect(
            color = when {
                isLight && useAgslHalftone -> Color(0xFF646464)
                isLight -> Color(0xFFFAF9F7)
                else -> Color(0xFF0A0A0E)
            },
        )
        val readyTiles = ArrayList<Bitmap>(coverBookIds.size + coverlessFallbackBooks.size)
        for (id in coverBookIds) {
            val tile = CoverAssetCache.getWaterfallSharpTile(id)
            if (tile != null && !tile.isRecycled) {
                readyTiles.add(tile)
            }
        }
        coverlessFallbackBooks.forEachIndexed { idx, book ->
            readyTiles.add(
                ShelfTypographicCoverCache.getOrCreateTile(
                    book = book,
                    toneSlot = idx % 3,
                    isLight = isLight,
                    convertToSimplified = convertToSimplified,
                ),
            )
        }
        if (readyTiles.isEmpty()) {
            drawEmptyHalftoneDots(isLight = isLight)
            return@Canvas
        }
        drawIntoCanvas { canvas ->
            paint.colorFilter = null
            paint.alpha = if (isLight) 246 else 235
            drawTiltedWaterfallGrid(
                canvas = canvas.nativeCanvas,
                w = w,
                h = h,
                tiles = readyTiles,
                flowTimeSeconds = flowSeconds,
                paint = paint,
                dstRect = dstRect,
            )
        }
    }
}

/**
 * All-local-TXT / coverless shelf flowing tilted waterfall: populates the exact -20° tilted grid
 * with 3-tone Bunko typographic covers flowing continuously in alternating column directions.
 */
@Composable
internal fun ShelfTiltedTypographicWaterfallCanvas(
    books: List<BookEntry>,
    isLight: Boolean,
    convertToSimplified: Boolean,
    flowTimeProvider: () -> Float,
) {
    val paint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
    }
    val dstRect = remember { AndroidRectF() }
    val sampleBooks = remember(books) { books.take(36) }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        val flowSeconds = flowTimeProvider()

        drawRect(color = if (isLight) Color(0xFFF6F5F2) else Color(0xFF0A0A0E))
        if (sampleBooks.isEmpty()) return@Canvas

        val tiles = ArrayList<Bitmap>(sampleBooks.size)
        for (i in sampleBooks.indices) {
            tiles.add(
                ShelfTypographicCoverCache.getOrCreateTile(
                    book = sampleBooks[i],
                    toneSlot = i % 3,
                    isLight = isLight,
                    convertToSimplified = convertToSimplified,
                ),
            )
        }
        drawIntoCanvas { canvas ->
            paint.colorFilter = null
            paint.alpha = if (isLight) 248 else 240
            drawTiltedWaterfallGrid(
                canvas = canvas.nativeCanvas,
                w = w,
                h = h,
                tiles = tiles,
                flowTimeSeconds = flowSeconds,
                paint = paint,
                dstRect = dstRect,
                enforceAlternatingBunkoRhythm = true,
                booksForRhythm = sampleBooks,
                isLightForRhythm = isLight,
                convertToSimplified = convertToSimplified,
            )
        }
    }
}

/**
 * Shared flowing -20° tilted 4-column staggered cover waterfall renderer matching ReadingNow's
 * exact angle, velocity (`pitchY * 0.14f`), and bidirectional alternating columns (`+1.0x / -0.85x`).
 */
private fun drawTiltedWaterfallGrid(
    canvas: AndroidCanvas,
    w: Float,
    h: Float,
    tiles: List<Bitmap>,
    flowTimeSeconds: Float,
    paint: AndroidPaint,
    dstRect: AndroidRectF,
    enforceAlternatingBunkoRhythm: Boolean = false,
    booksForRhythm: List<BookEntry> = emptyList(),
    isLightForRhythm: Boolean = true,
    convertToSimplified: Boolean = false,
) {
    if (tiles.isEmpty()) return
    val saveCount = canvas.save()
    canvas.clipRect(0f, 0f, w, h)

    val pivotX = w * 0.50f
    val pivotY = h * 0.50f
    canvas.rotate(-20f, pivotX, pivotY)

    val cols = 4
    val gap = w * 0.032f
    val tileW = (w * 1.24f - gap * (cols - 1)) / cols
    val tileH = tileW * 1.42f
    val startX = pivotX - (cols * tileW + (cols - 1) * gap) * 0.5f
    val pitchY = (tileH + gap).coerceAtLeast(10f)
    val baseSpeedPxPerSec = pitchY * 0.14f
    val minVisibleDy = -h * 1.15f
    val maxVisibleDy = h * 1.15f
    val halfBound = 0.5f * (tileW + tileH)

    val useParityPools = tiles.size >= 4
    val evenPool = if (useParityPools) IntArray((tiles.size + 1) / 2) { it * 2 } else IntArray(0)
    val oddPool = if (useParityPools) IntArray(tiles.size / 2) { it * 2 + 1 } else IntArray(0)

    val colStart = -1
    val colEnd = cols
    var totalEvenCols = 0
    var totalOddCols = 0
    for (c in colStart..colEnd) {
        if ((c and 1) == 0) totalEvenCols++ else totalOddCols++
    }
    var seenEvenCols = 0
    var seenOddCols = 0

    for (col in colStart..colEnd) {
        val colX = startX + col * (tileW + gap)
        val tileCenterOffsetX = (colX + tileW * 0.5f) - pivotX
        val evenCol = (col and 1) == 0
        val dir = if (evenCol) 1f else -1f
        val speedMult = if (evenCol) 1.0f else 0.85f
        val colOffsetPx = col * pitchY * 0.37f
        val scrollPx = flowTimeSeconds * baseSpeedPxPerSec * speedMult * dir + colOffsetPx
        val parityOrder = if (evenCol) seenEvenCols++ else seenOddCols++
        val parityTotal = (if (evenCol) totalEvenCols else totalOddCols).coerceAtLeast(1)

        val minRow = floor((minVisibleDy - scrollPx) / pitchY).toInt() - 1
        val maxRow = ceil((maxVisibleDy - scrollPx) / pitchY).toInt() + 1

        for (row in minRow..maxRow) {
            val y = pivotY + row * pitchY + scrollPx
            if (y + tileH < pivotY + minVisibleDy || y > pivotY + maxVisibleDy) continue

            val tileCenterOffsetY = (y + tileH * 0.5f) - pivotY
            val screenCenterX = pivotX + tileCenterOffsetX * 0.9396926f + tileCenterOffsetY * 0.34202015f
            if (screenCenterX + halfBound < -tileW * 0.25f || screenCenterX - halfBound > w + tileW * 0.25f) continue
            val screenCenterY = pivotY + tileCenterOffsetX * (-0.34202015f) + tileCenterOffsetY * 0.9396926f
            if (screenCenterY + halfBound < -tileH * 0.25f || screenCenterY - halfBound > h + tileH * 0.25f) continue

            val idx = if (useParityPools) {
                val pool = if (evenCol) evenPool else oddPool
                val stagger = (pool.size * parityOrder) / parityTotal
                pool[Math.floorMod(row + stagger, pool.size)]
            } else {
                Math.floorMod(col * 2 + row, tiles.size)
            }
            val bmp = if (enforceAlternatingBunkoRhythm && booksForRhythm.isNotEmpty()) {
                val book = booksForRhythm[idx % booksForRhythm.size]
                val toneSlot = Math.floorMod(col + row * 2, 3)
                ShelfTypographicCoverCache.getOrCreateTile(
                    book = book,
                    toneSlot = toneSlot,
                    isLight = isLightForRhythm,
                    convertToSimplified = convertToSimplified,
                )
            } else {
                tiles[idx]
            }
            dstRect.set(colX, y, colX + tileW, y + tileH)
            canvas.drawBitmap(bmp, null, dstRect, paint)
        }
    }
    canvas.restoreToCount(saveCount)
}

/**
 * 1–3 books unified waterfall-style breathing header:
 * - Shares the exact same color-wash filter (`duotone` / `tritone` / `tinted` / `split` / `cinema` /
 *   Dark `obsidianSkylight` AGSL), `-20°` editorial tilt, and 76dp bottom progressive feathering as the
 *   regular waterfall — 100% visually unified with zero jarring mode switch.
 * - Enlarges the 1–3 book cover(s) cleanly and lets them breathe/sway organically in place without
 *   repeating the same cover into a tiled grid.
 */
@Composable
internal fun ShelfFewBooksBreathingWaterfallCanvas(
    books: List<BookEntry>,
    palette: AppPalette,
    washSeedColor: Color,
    filterMode: LightWaterfallFilter,
    isGradientMapMode: Boolean,
    canvasBackgroundColor: Color,
    convertToSimplified: Boolean,
    isRobolectric: Boolean,
    flowTimeProvider: () -> Float,
) {
    val isLight = palette.isLight
    val waterfallTick = CoverAssetCache.waterfallVersionTick
    val useAgslObsidianSkylight = !isRobolectric &&
        !isLight &&
        filterMode == LightWaterfallFilter.obsidianSkylight
    val useAgslHalftone = !isRobolectric &&
        filterMode == LightWaterfallFilter.halftone
    val agslStageModeKey = when {
        useAgslObsidianSkylight -> WATERFALL_STAGE_AGSL_OBSIDIAN
        useAgslHalftone && !isLight -> WATERFALL_STAGE_AGSL_DARK_HALFTONE
        useAgslHalftone && isLight -> WATERFALL_STAGE_AGSL_LIGHT_HALFTONE
        else -> 0
    }
    val stageAgslCache = remember { WaterfallStageAgslEffectCache() }
    val obsidianFloorColor = palette.unifiedDarkCanvas
    val paint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
    }
    val dstRect = remember { AndroidRectF() }
    val washPalette = remember(washSeedColor, isLight) {
        com.squartor.reader.ui.glass.computeWaterfallColorWashPalette(washSeedColor, isLight)
    }
    val lutEntry = remember(washSeedColor, filterMode, isLight, isGradientMapMode) {
        if (isGradientMapMode) {
            com.squartor.reader.ui.glass.AmbientWaterfallRenderer.resolveWaterfallGradientLutEntry(washSeedColor, filterMode, isLight)
        } else {
            null
        }
    }
    val stageColorFilter = remember(washSeedColor, filterMode, isLight, isGradientMapMode, useAgslObsidianSkylight, useAgslHalftone) {
        if (!isGradientMapMode && !useAgslObsidianSkylight && !useAgslHalftone) {
            com.squartor.reader.ui.glass.AmbientWaterfallRenderer.resolveWaterfallColorFilter(washSeedColor, filterMode, isLight)
        } else {
            null
        }
    }
    val backdropColor = remember(lutEntry, washPalette, isLight, isGradientMapMode, useAgslHalftone, canvasBackgroundColor) {
        when {
            lutEntry != null && isLight -> Color(lutEntry.neutralBgArgb)
            isGradientMapMode -> washPalette.backdropMid
            isLight && useAgslHalftone -> Color(0xFF646464)
            isLight -> Color.White
            else -> canvasBackgroundColor
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (agslStageModeKey == 0) {
                    renderEffect = null
                    return@graphicsLayer
                }
                val curW = size.width.roundToInt().coerceAtLeast(1)
                val curH = size.height.roundToInt().coerceAtLeast(1)
                val curLogicalH = (size.height * 2.0f).roundToInt().coerceAtLeast(curH)
                renderEffect = stageAgslCache.resolveWaterfallStageAgslEffect(
                    modeKey = agslStageModeKey,
                    w = curW,
                    layerH = curH,
                    logicalH = curLogicalH,
                    density = this.density,
                    seedColor = washSeedColor,
                    floorColor = obsidianFloorColor,
                )
            },
    ) {
        if (waterfallTick < 0) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas

        drawRect(color = backdropColor)
        if (books.isEmpty()) return@Canvas

        val t = flowTimeProvider()
        val tiles = ArrayList<Bitmap>(books.size)
        books.forEachIndexed { idx, book ->
            val rawSharp = if (!book.coverPath.isNullOrBlank()) {
                CoverAssetCache.getWaterfallSharpTile(book.id)?.takeIf { !it.isRecycled }
            } else {
                null
            }
            val tile = when {
                rawSharp != null && lutEntry != null -> {
                    com.squartor.reader.ui.glass.AmbientWaterfallRenderer.getOrBakeWaterfallGradientTile(book.id, rawSharp, lutEntry)
                }
                rawSharp != null -> rawSharp
                else -> ShelfTypographicCoverCache.getOrCreateTile(
                    book = book,
                    toneSlot = idx % 3,
                    isLight = isLight,
                    convertToSimplified = convertToSimplified,
                )
            }
            tiles.add(tile)
        }

        val count = tiles.size
        // Enlarged waterfall-style cover slots (widthFrac, cxFrac, cyFrac, phaseRad)
        val specs: Array<FloatArray> = when (count) {
            1 -> arrayOf(
                floatArrayOf(0.58f, 0.50f, 0.46f, 0.0f),
            )
            2 -> arrayOf(
                floatArrayOf(0.46f, 0.29f, 0.43f, 0.0f),
                floatArrayOf(0.46f, 0.72f, 0.50f, 2.15f),
            )
            else -> arrayOf(
                floatArrayOf(0.41f, 0.16f, 0.49f, 1.05f),
                floatArrayOf(0.41f, 0.84f, 0.49f, 3.15f),
                floatArrayOf(0.44f, 0.50f, 0.43f, 0.0f),
            )
        }
        val driftXPx = 6.dp.toPx()
        val driftYPx = 9.dp.toPx()
        paint.colorFilter = stageColorFilter
        paint.alpha = if (isLight) 244 else 236

        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            for (i in 0 until minOf(count, specs.size)) {
                val bmp = tiles[i]
                if (bmp.isRecycled) continue
                val spec = specs[i]
                val phase = spec[3]
                val breathScale = 1.0f + 0.036f * kotlin.math.sin((t * 0.85f + phase).toDouble()).toFloat()
                val dx = driftXPx * kotlin.math.sin((t * 0.52f + phase).toDouble()).toFloat()
                val dy = driftYPx * kotlin.math.cos((t * 0.68f + phase * 0.7f).toDouble()).toFloat()
                val swayDeg = -20f + 1.55f * kotlin.math.sin((t * 0.46f + phase).toDouble()).toFloat()

                val tileW = w * spec[0] * breathScale
                val tileH = tileW * 1.42f
                val cx = w * spec[1] + dx
                val cy = h * spec[2] + dy

                val sc = native.save()
                native.rotate(swayDeg, cx, cy)
                dstRect.set(cx - tileW * 0.5f, cy - tileH * 0.5f, cx + tileW * 0.5f, cy + tileH * 0.5f)
                native.drawBitmap(bmp, null, dstRect, paint)
                native.restoreToCount(sc)
            }
        }
    }
}

/**
 * Empty shelf header (0 books): preserves identical header height to prevent any top-bar jump
 * across shelf switches, rendered with an ultra-subtle monochrome manga halftone dot paper grain.
 */
@Composable
internal fun ShelfEmptyHalftonePaperHeader(
    isLight: Boolean,
) {
    val baseFill = if (isLight) Color(0xFFF8F7F4) else Color(0xFF0C0C11)
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(color = baseFill)
        drawEmptyHalftoneDots(isLight = isLight)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawEmptyHalftoneDots(
    isLight: Boolean,
) {
    val w = size.width
    val h = size.height
    if (w <= 4f || h <= 4f) return
    val pitch = 10.dp.toPx().coerceAtLeast(12f)
    val radius = 1.05.dp.toPx().coerceAtLeast(1.4f)
    val dotBaseColor = if (isLight) Color.Black else Color.White
    val maxAlpha = if (isLight) 0.055f else 0.060f

    var row = 0
    var y = pitch * 0.5f
    while (y < h) {
        val vFrac = (y / h).coerceIn(0f, 1f)
        val rowAlpha = maxAlpha * (1f - vFrac * 0.72f).coerceIn(0f, 1f)
        if (rowAlpha > 0.004f) {
            val color = dotBaseColor.copy(alpha = rowAlpha)
            val xOffset = if ((row and 1) == 1) pitch * 0.5f else 0f
            var x = xOffset + pitch * 0.25f
            while (x < w) {
                drawCircle(color = color, radius = radius, center = Offset(x, y))
                x += pitch
            }
        }
        y += pitch
        row++
    }
}

/**
 * Dithered 8-stop S-curve fallback feathering for API < 33, power-save mode, or Robolectric.
 */
@Composable
internal fun ShelfHeaderFallbackBottomFeather(
    canvasBackgroundColor: Color,
    featherHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val paintCache = remember {
        object {
            var color: Color = Color.Unspecified
            var hPx: Float = -1f
            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.DITHER_FLAG).apply {
                isDither = true
                style = AndroidPaint.Style.FILL
            }
            val positions = floatArrayOf(0.00f, 0.16f, 0.32f, 0.48f, 0.64f, 0.78f, 0.90f, 1.00f)
            val weights = floatArrayOf(0.00f, 0.05f, 0.18f, 0.40f, 0.66f, 0.86f, 0.97f, 1.00f)
            val colors = IntArray(8)
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(featherHeight)
            .drawBehind {
                if (size.height <= 1f) return@drawBehind
                if (paintCache.paint.shader == null ||
                    paintCache.color != canvasBackgroundColor ||
                    abs(paintCache.hPx - size.height) >= 0.5f
                ) {
                    for (i in paintCache.colors.indices) {
                        paintCache.colors[i] = canvasBackgroundColor.copy(alpha = paintCache.weights[i]).toArgb()
                    }
                    paintCache.paint.shader = AndroidLinearGradient(
                        0f, 0f, 0f, size.height,
                        paintCache.colors,
                        paintCache.positions,
                        AndroidShader.TileMode.CLAMP,
                    )
                    paintCache.color = canvasBackgroundColor
                    paintCache.hPx = size.height
                }
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paintCache.paint)
                }
            },
    )
}
