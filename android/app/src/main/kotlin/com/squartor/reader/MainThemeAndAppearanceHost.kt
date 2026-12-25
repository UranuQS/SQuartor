package com.squartor.reader

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect as AndroidRect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.animation.Animatable as ColorAnimatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.refineCoverOklchSeedColor
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.screens.SettingsHostBridge
import com.squartor.reader.ui.screens.rememberCurrentLocalDateState
import com.squartor.reader.ui.screens.selectWaterfallBookIds
import com.squartor.reader.ui.state.AppViewModel
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Frozen background-tab data snapshot & aggregated reading totals so Reader / SeriesModal
 * open-close transitions never jump Hero slots on `lastReadAtMillis` re-sorting.
 */
@Stable
internal data class MainFrozenTabSnapshot(
    val displayTabBooks: List<BookEntry>,
    val displayTabStats: Map<String, Map<String, Int>>,
    val displayTabDailyTotals: Map<String, Int>,
    val todaySeconds: Int,
    val weekDailySeconds: List<Int>,
    val weekSeconds: Int,
    val monthSeconds: Int,
)

@Composable
internal fun rememberMainFrozenTabSnapshot(
    books: List<BookEntry>,
    readingStats: Map<String, Map<String, Int>>,
    dailyTotals: Map<String, Int>,
    shouldFreezeBackgroundTabs: Boolean,
    shouldFreezeBackgroundTabsState: State<Boolean>? = null,
    deferRemovalWhileFrozenState: State<Boolean>? = null,
): MainFrozenTabSnapshot {
    val frozenTabHolder = remember {
        object {
            var booksSnapshot = books
            var statsSnapshot = readingStats
            var dailySnapshot = dailyTotals
        }
    }
    val snapBooks = frozenTabHolder.booksSnapshot
    val inputsIdentical = books === snapBooks &&
        readingStats === frozenTabHolder.statsSnapshot &&
        dailyTotals === frozenTabHolder.dailySnapshot
    // Short-circuit BEFORE reading shouldFreezeBackgroundTabsState.value when backing data hasn't changed,
    // so opening/closing SeriesSheet or Book Hero triggers ZERO root SQuartorRootApp recompositions!
    val freezeNow = if (inputsIdentical) {
        false
    } else {
        shouldFreezeBackgroundTabsState?.value ?: shouldFreezeBackgroundTabs
    }
    val deferRemovalNow = if (freezeNow && books.size < snapBooks.size) {
        deferRemovalWhileFrozenState?.value == true
    } else {
        false
    }
    // Order-independent structural/meta check while frozen so `lastReadAtMillis` re-sorting when opening
    // another book (or flushing pending patches) NEVER unfreezes `displayTabBooks` or jumps Hero mid-flight.
    // When removing a book from inside Online Detail over Shelf (`deferRemovalNow`), keep the old
    // Shelf order frozen until Detail finishes its clean fade & unfreezes so the removed book visibly
    // fades out in place and neighbors spring-glide left to fill the gap (zero flash!).
    val structuralOrMetaChanged = if (books === snapBooks) {
        false
    } else if (books.size != snapBooks.size) {
        !deferRemovalNow
    } else if (!freezeNow) {
        books.indices.any { idx ->
            val a = books[idx]
            val b = snapBooks[idx]
            a.id != b.id ||
                a.title != b.title ||
                a.author != b.author ||
                a.seriesOverride != b.seriesOverride ||
                a.seriesOrder != b.seriesOrder ||
                a.shelfName != b.shelfName ||
                a.extraShelfNames != b.extraShelfNames
        }
    } else {
        var orderMismatch = false
        var metaMismatch = false
        for (idx in books.indices) {
            val a = books[idx]
            val b = snapBooks[idx]
            if (a.id != b.id) {
                orderMismatch = true
                break
            }
            if (a.title != b.title ||
                a.author != b.author ||
                a.seriesOverride != b.seriesOverride ||
                a.seriesOrder != b.seriesOrder ||
                a.shelfName != b.shelfName ||
                a.extraShelfNames != b.extraShelfNames
            ) {
                metaMismatch = true
                break
            }
        }
        if (metaMismatch) {
            true
        } else if (!orderMismatch) {
            false
        } else {
            val snapById = HashMap<String, BookEntry>(snapBooks.size * 2)
            for (b in snapBooks) snapById[b.id] = b
            books.any { a ->
                val b = snapById[a.id]
                b == null ||
                    a.title != b.title ||
                    a.author != b.author ||
                    a.seriesOverride != b.seriesOverride ||
                    a.seriesOrder != b.seriesOrder ||
                    a.shelfName != b.shelfName ||
                    a.extraShelfNames != b.extraShelfNames
            }
        }
    }
    if (!inputsIdentical && (!freezeNow || (snapBooks.isEmpty() && books.isNotEmpty()) || structuralOrMetaChanged)) {
        frozenTabHolder.booksSnapshot = books
        frozenTabHolder.statsSnapshot = readingStats
        frozenTabHolder.dailySnapshot = dailyTotals
    }
    val displayTabBooks = frozenTabHolder.booksSnapshot
    val displayTabStats = frozenTabHolder.statsSnapshot
    val displayTabDailyTotals = frozenTabHolder.dailySnapshot

    val today by rememberCurrentLocalDateState()
    val todaySeconds = remember(displayTabDailyTotals, displayTabStats, displayTabBooks, today) {
        com.squartor.reader.ui.screens.effectiveDayReadingSeconds(
            dateKey = AppViewModel.formatDateKey(today),
            dailyTotals = displayTabDailyTotals,
            bookStats = displayTabStats,
            books = displayTabBooks,
        )
    }
    val weekDailySeconds = remember(displayTabDailyTotals, displayTabStats, displayTabBooks, today) {
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        (0 until 7).map { i ->
            com.squartor.reader.ui.screens.effectiveDayReadingSeconds(
                dateKey = AppViewModel.formatDateKey(monday.plusDays(i.toLong())),
                dailyTotals = displayTabDailyTotals,
                bookStats = displayTabStats,
                books = displayTabBooks,
            )
        }
    }
    val weekSeconds = remember(weekDailySeconds) { weekDailySeconds.sum() }
    val monthSeconds = remember(displayTabDailyTotals, displayTabStats, displayTabBooks, today) {
        val firstOfMonth = today.withDayOfMonth(1)
        var sum = 0
        var d = firstOfMonth
        while (!d.isAfter(today)) {
            sum += com.squartor.reader.ui.screens.effectiveDayReadingSeconds(
                dateKey = AppViewModel.formatDateKey(d),
                dailyTotals = displayTabDailyTotals,
                bookStats = displayTabStats,
                books = displayTabBooks,
            )
            d = d.plusDays(1)
        }
        sum
    }

    return MainFrozenTabSnapshot(
        displayTabBooks = displayTabBooks,
        displayTabStats = displayTabStats,
        displayTabDailyTotals = displayTabDailyTotals,
        todaySeconds = todaySeconds,
        weekDailySeconds = weekDailySeconds,
        weekSeconds = weekSeconds,
        monthSeconds = monthSeconds,
    )
}

@Stable
internal data class MainStartupPreloadBundle(
    val homeCoverBurstGen: Int,
    val homeCoverRefreshGen: Int,
    val shelfCoverBurstGen: Int,
    val readyForInitialPrewarm: Boolean,
    val hasLoadedBooks: Boolean,
)

@Composable
internal fun rememberMainStartupPreload(
    style: ReadingStyle,
    displayTabBooks: List<BookEntry>,
    isBooksLoading: Boolean,
    isStartupPrewarmReady: Boolean,
    isRobolectric: Boolean,
    onStartupFirstFrameReady: () -> Unit,
    isTabPagerTransitioningState: State<Boolean>? = null,
    isAnyInteractionBusyState: State<Boolean>? = null,
): MainStartupPreloadBundle {
    val context = LocalContext.current
    // 异步预热阅读器正文/标题可变字体 + 设置页氛围资源（延迟至首屏稳定后，避免抢占冷启动首次点击 CPU）
    LaunchedEffect(context, style.fontPath, style.fontWeightValue, style.brightnessMode, isRobolectric) {
        if (!isRobolectric) delay(650L)
        withContext(Dispatchers.IO) {
            runCatching {
                NativeStaticLayoutPager.resolveTypeface(context, style.fontPath, style.fontWeightValue)
                NativeStaticLayoutPager.resolveTypeface(
                    context,
                    style.fontPath,
                    (style.fontWeightValue + 200).coerceIn(600, 900),
                )
            }
            if (!isRobolectric) {
                runCatching {
                    val sysNight = (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                        android.content.res.Configuration.UI_MODE_NIGHT_YES
                    val isLightMode = when (style.brightnessMode) {
                        com.squartor.reader.model.AppBrightnessMode.light -> true
                        com.squartor.reader.model.AppBrightnessMode.dark -> false
                        else -> !sysNight
                    }
                    val preloadPalette = style.resolvePalette(isLight = isLightMode)
                    com.squartor.reader.ui.screens.prewarmSettingsColdStartAssets(
                        context = context,
                        palette = preloadPalette,
                    )
                }
            }
        }
    }

    // 仅当 Compose 已用真实书目、真实深浅色与封面缓存完成完整树重组后再通知 MainActivity 放行 SplashScreen onPreDraw
    val latestOnStartupFirstFrameReady by rememberUpdatedState(onStartupFirstFrameReady)
    var startupFirstFrameNotified by remember { mutableStateOf(false) }
    val startupFirstFrameComposed = !isBooksLoading && isStartupPrewarmReady
    SideEffect {
        if (startupFirstFrameComposed && !startupFirstFrameNotified) {
            startupFirstFrameNotified = true
            latestOnStartupFirstFrameReady()
        }
    }

    // 预热首页与书架全量高频书籍封面至全局 CoverAssetCache：
    // 冷启动阶段优先一次合并解码瀑布流所需的 24 张封面，待首屏稳定后再延迟解码其余书架缩略图，避免抢占瀑布流首帧
    var homeCoverBurstGen by remember { mutableIntStateOf(0) }
    var homeCoverRefreshGen by remember { mutableIntStateOf(0) }
    var shelfCoverBurstGen by remember { mutableIntStateOf(0) }
    val displayBooksCoverKey = remember(displayTabBooks, style.hideR18InWaterfall) {
        val waterfallIds = selectWaterfallBookIds(displayTabBooks, maxCount = 48, hideR18 = style.hideR18InWaterfall).toSet()
        val waterfallKeyEntries = displayTabBooks
            .asSequence()
            .filter { it.id in waterfallIds && !it.coverPath.isNullOrBlank() }
        val recentKeyEntries = displayTabBooks
            .asSequence()
            .filter { !it.coverPath.isNullOrBlank() && it.id !in waterfallIds }
            .sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }
        (waterfallKeyEntries + recentKeyEntries)
            .take(160)
            .map { "${it.id}:${it.coverPath}" }
            .toList()
    }
    LaunchedEffect(isStartupPrewarmReady, displayBooksCoverKey, style.hideR18InWaterfall) {
        // Wait until cold-start Stage 1 finishes so background extended/shelf preloads NEVER compete
        // with Splash's parallel 48-tile waterfall decode over disk I/O and CPU cores!
        if (!isStartupPrewarmReady) return@LaunchedEffect
        val waterfallIds = selectWaterfallBookIds(displayTabBooks, maxCount = 48, hideR18 = style.hideR18InWaterfall).toSet()
        val byRecency = displayTabBooks
            .asSequence()
            .filter { !it.coverPath.isNullOrBlank() }
            .sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }
            .take(160)
            .toList()
        val waterfallBooks = displayTabBooks.filter { it.id in waterfallIds && !it.coverPath.isNullOrBlank() }
        // 1) Top up any waterfall tiles missing after live hideR18 toggle or new book import as ONE
        //    atomic batch (zero 1-by-1 or 6-by-6 wave flashing!).
        val missingWaterfallTiles = waterfallBooks.filter { book ->
            CoverAssetCache.getWaterfallSharpTile(book.id) == null
        }
        if (missingWaterfallTiles.isNotEmpty()) {
            CoverAssetCache.preloadWaterfallTiles(missingWaterfallTiles)
        }
        // 2) Top 6 Home books get sharp thumbs + extracted colors immediately; books #7..#12
        //    get fast thumb-only preload off-thread so the ENTIRE first screen of Shelf (`在读`)
        //    is already cache-warm on an immediate cold-start tap (zero mid-slide texture upload stalls!).
        val homePriorityTargets = byRecency.take(6)
        val firstScreenShelfExtraTargets = byRecency.drop(6).take(6)
        val priorityIds = (homePriorityTargets + firstScreenShelfExtraTargets).mapTo(HashSet(24)) { it.id }
        val thumbOnlyTargets = byRecency.filter { it.id !in priorityIds }
        val missingHomeExtended = homePriorityTargets.filter { book ->
            CoverAssetCache.getThumb(book.id) == null ||
                CoverAssetCache.getExtractedCoverColor(book) == null
        }
        val missingFirstScreenShelfThumbs = firstScreenShelfExtraTargets.filter { book ->
            CoverAssetCache.getThumb(book.id) == null
        }
        if (missingHomeExtended.isNotEmpty()) {
            CoverAssetCache.preloadBooks(
                missingHomeExtended,
                includeExtendedAssets = true,
                coalesceBatchUpdates = true,
                isHomeRelevant = true,
            )
            homeCoverBurstGen++
            homeCoverRefreshGen++
        } else if (missingWaterfallTiles.isNotEmpty()) {
            homeCoverBurstGen = maxOf(homeCoverBurstGen + 1, 1)
            homeCoverRefreshGen++
        } else if (homeCoverBurstGen == 0) {
            homeCoverBurstGen = 1
        }
        if (missingFirstScreenShelfThumbs.isNotEmpty()) {
            CoverAssetCache.preloadBooks(
                missingFirstScreenShelfThumbs,
                includeExtendedAssets = false,
                coalesceBatchUpdates = true,
                isHomeRelevant = false,
            )
        }
        if (thumbOnlyTargets.isNotEmpty()) {
            delay(1_800L)
            val missingThumbs = thumbOnlyTargets.filter { book ->
                CoverAssetCache.getThumb(book.id) == null
            }
            if (missingThumbs.isNotEmpty()) {
                // Decode off-screen shelf thumbnails in small idle-only chunks, yielding immediately
                // to ANY active tab slide, Detail open, Reader open, or Home flip!
                var decodedAny = false
                for (chunk in missingThumbs.chunked(4)) {
                    if (isTabPagerTransitioningState?.value == true ||
                        isAnyInteractionBusyState?.value == true ||
                        AppInteractionQuietGate.isInteractionBusy()
                    ) {
                        snapshotFlow {
                            isTabPagerTransitioningState?.value != true && isAnyInteractionBusyState?.value != true
                        }.first { it }
                        AppInteractionQuietGate.awaitQuiet()
                        delay(260L)
                    }
                    CoverAssetCache.preloadBooks(
                        chunk,
                        includeExtendedAssets = false,
                        coalesceBatchUpdates = true,
                        isHomeRelevant = false,
                    )
                    decodedAny = true
                    delay(260L)
                }
                if (decodedAny) {
                    if (isTabPagerTransitioningState?.value == true ||
                        isAnyInteractionBusyState?.value == true ||
                        AppInteractionQuietGate.isInteractionBusy()
                    ) {
                        snapshotFlow {
                            isTabPagerTransitioningState?.value != true && isAnyInteractionBusyState?.value != true
                        }.first { it }
                        AppInteractionQuietGate.awaitQuiet()
                        delay(220L)
                    }
                    shelfCoverBurstGen++
                }
            }
        }
    }

    val hasLoadedBooks = displayTabBooks.isNotEmpty()
    val hasCoverPaths = remember(displayTabBooks) { displayTabBooks.any { !it.coverPath.isNullOrBlank() } }
    val readyForInitialPrewarm = !isBooksLoading && (!hasCoverPaths || homeCoverBurstGen > 0)

    return MainStartupPreloadBundle(
        homeCoverBurstGen = homeCoverBurstGen,
        homeCoverRefreshGen = homeCoverRefreshGen,
        shelfCoverBurstGen = shelfCoverBurstGen,
        readyForInitialPrewarm = readyForInitialPrewarm,
        hasLoadedBooks = hasLoadedBooks,
    )
}

internal fun resolveSystemWallpaperSeedColor(
    context: android.content.Context,
    isLight: Boolean,
): Color? {
    val dynamic = runCatching {
        if (isLight) dynamicLightColorScheme(context).primary else dynamicDarkColorScheme(context).primary
    }.getOrNull()
    if (dynamic != null) return dynamic
    val wpPrimary = runCatching {
        android.app.WallpaperManager.getInstance(context)
            .getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM)
            ?.primaryColor
            ?.toArgb()
            ?.let { Color(it) }
    }.getOrNull()
    if (wpPrimary != null) return wpPrimary
    return null
}

@Stable
internal class MainThemeAppearanceBundle(
    val isSystemDark: Boolean,
    val isLight: Boolean,
    val dynamicSeed: Color?,
    val palette: AppPalette,
    val colorScheme: ColorScheme,
    val glassReadingStyle: ReadingStyle,
    val ambientHeroBook: BookEntry?,
    val ambientGlowColorsState: State<Pair<Color, Color>>,
    val revealState: ThemeCircularRevealState,
    val isThemeRevealingState: State<Boolean>,
    val stableToggleBrightness: (Offset) -> Unit,
    val settingsHostBridge: SettingsHostBridge,
)

/**
 * Isolated Theme, Cover-Extracted Seed Transition, Ambient Glow, Circular Appearance Reveal, and
 * SettingsHostBridge coordinator for `SQuartorRootApp`.
 */
@Composable
internal fun rememberMainThemeAndAppearance(
    viewModel: AppViewModel,
    view: View,
    books: List<BookEntry>,
    displayTabBooks: List<BookEntry>,
    style: ReadingStyle,
    ttsSettings: TtsSettings,
    storageFeedbackMessage: String?,
    isRobolectric: Boolean,
    activeReaderBookIdState: State<String?>,
    retainedReaderBookIdState: State<String?>,
    selectedTabState: MutableIntState,
    shelfSeriesSheetOpenState: State<Boolean>,
    shelfSeriesSheetRenderedState: State<Boolean>,
    overlayCoveringRootState: State<Boolean>,
    hideAmbientColorTransitionState: State<Boolean>,
    onPickBookFiles: () -> Unit,
    onPickBookFolder: () -> Unit,
): MainThemeAppearanceBundle {
    val isSystemDark = isSystemInDarkTheme()
    val isLight = style.isEffectiveLight(isSystemDark)
    val context = LocalContext.current

    // 启动即预热深浅两套 Monet 动态取色种子，切换深浅主题帧零阻塞读取，避免再跑一遍 dynamic*ColorScheme；
    // 若冷启动加载完真实 style 后需要动态种子，则在首次真实帧同步解析，避免开屏淡出 80ms 后整屏色温跳闪。
    var cachedDynamicLightSeed by remember(context) {
        mutableStateOf(resolveSystemWallpaperSeedColor(context, isLight = true))
    }
    var cachedDynamicDarkSeed by remember(context) {
        mutableStateOf(resolveSystemWallpaperSeedColor(context, isLight = false))
    }
    if (style.themeColorSource == ThemeColorSource.wallpaper || style.themeColorSource == ThemeColorSource.bookCover) {
        if (isLight && cachedDynamicLightSeed == null) {
            cachedDynamicLightSeed = resolveSystemWallpaperSeedColor(context, isLight = true)
        } else if (!isLight && cachedDynamicDarkSeed == null) {
            cachedDynamicDarkSeed = resolveSystemWallpaperSeedColor(context, isLight = false)
        }
    }
    LaunchedEffect(context) {
        if (cachedDynamicLightSeed == null) {
            cachedDynamicLightSeed = withContext(Dispatchers.Default) {
                resolveSystemWallpaperSeedColor(context, isLight = true)
            }
        }
        if (cachedDynamicDarkSeed == null) {
            cachedDynamicDarkSeed = withContext(Dispatchers.Default) {
                resolveSystemWallpaperSeedColor(context, isLight = false)
            }
        }
    }

    // Observe overlay / hero / series busy flags strictly inside snapshotFlow (NEVER in SQuartorRootApp
    // composition body!) so opening/closing SeriesSheet or Book Hero triggers ZERO root recompositions.
    val isAnyOverlayActiveState = remember {
        derivedStateOf {
            activeReaderBookIdState.value != null ||
                retainedReaderBookIdState.value != null ||
                (selectedTabState.intValue == 1 && (shelfSeriesSheetOpenState.value || shelfSeriesSheetRenderedState.value))
        }
    }
    val postOverlayBlurSuspendState = remember {
        mutableStateOf(
            androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { isAnyOverlayActiveState.value },
        )
    }
    LaunchedEffect(isAnyOverlayActiveState) {
        snapshotFlow { isAnyOverlayActiveState.value }.distinctUntilChanged().collectLatest { active ->
            if (active) {
                postOverlayBlurSuspendState.value = true
            } else if (postOverlayBlurSuspendState.value) {
                // Brief settle pause after overlay exit before refreshing root chrome/palette seed.
                delay(180L)
                postOverlayBlurSuspendState.value = false
            }
        }
    }

    val dynamicSeed = if (isLight) cachedDynamicLightSeed else cachedDynamicDarkSeed
    val seedHeroBook = remember(displayTabBooks) { AppViewModel.selectHeroBook(displayTabBooks) }
    val isSeedTransitionBusyState = remember {
        derivedStateOf {
            activeReaderBookIdState.value != null ||
                retainedReaderBookIdState.value != null ||
                shelfSeriesSheetOpenState.value ||
                shelfSeriesSheetRenderedState.value ||
                postOverlayBlurSuspendState.value
        }
    }

    val latestBooksForCoverExtract by rememberUpdatedState(books)
    // Extract the opened book's cover palette immediately on click so Reader uses its true theme color
    // on entry rather than waiting until exit.
    LaunchedEffect(activeReaderBookIdState, style.themeColorSource) {
        if (style.themeColorSource != ThemeColorSource.bookCover) {
            return@LaunchedEffect
        }
        snapshotFlow { activeReaderBookIdState.value }.distinctUntilChanged().collectLatest { bookId ->
            if (bookId == null) return@collectLatest
            val opened = latestBooksForCoverExtract.firstOrNull { it.id == bookId } ?: return@collectLatest
            if (!opened.coverPath.isNullOrBlank() && CoverAssetCache.getExtractedCoverColor(opened) == null) {
                CoverAssetCache.ensureLoaded(opened)
            }
        }
    }
    LaunchedEffect(
        seedHeroBook?.id,
        seedHeroBook?.coverPath,
        style.themeColorSource,
    ) {
        if (style.themeColorSource != ThemeColorSource.bookCover) {
            return@LaunchedEffect
        }
        val target = seedHeroBook ?: return@LaunchedEffect
        snapshotFlow { isSeedTransitionBusyState.value }.distinctUntilChanged().collectLatest { busy ->
            if (busy) return@collectLatest
            delay(220L)
            CoverAssetCache.ensureLoaded(target)
        }
    }

    val latestSeedHeroBook by rememberUpdatedState(seedHeroBook)
    val latestThemeColorSourceForSeed by rememberUpdatedState(style.themeColorSource)
    val liveHeroCoverColor by remember {
        derivedStateOf {
            if (latestThemeColorSourceForSeed == ThemeColorSource.bookCover) {
                CoverAssetCache.versionTick
                CoverAssetCache.getExtractedCoverColor(latestSeedHeroBook)
            } else {
                null
            }
        }
    }
    // Hold the last valid extracted book-cover seed while a newly switched hero book's cover is still
    // being decoded on IO so theme seed & card glow NEVER bounce `Book A -> Wallpaper -> Book B`.
    var lastValidBookCoverSeed by remember(style.themeColorSource, isLight) {
        mutableStateOf<Color?>(null)
    }
    if (style.themeColorSource == ThemeColorSource.bookCover && liveHeroCoverColor != null) {
        lastValidBookCoverSeed = liveHeroCoverColor
    }
    // Single-source theme color resolution: strictly 3 sources (bookCover / wallpaper / custom),
    // never leaking stale customThemeColorValue into bookCover/wallpaper and never double-normalizing.
    val targetThemeSeed = when (style.themeColorSource) {
        ThemeColorSource.bookCover -> {
            val heroHasUsableCover = seedHeroBook != null && !CoverAssetCache.isCoverMissingOrFailed(seedHeroBook)
            val waitingForCoverExtract = liveHeroCoverColor == null &&
                heroHasUsableCover &&
                lastValidBookCoverSeed != null
            when {
                liveHeroCoverColor != null -> liveHeroCoverColor!!
                waitingForCoverExtract -> lastValidBookCoverSeed!!
                else -> dynamicSeed ?: AppThemeId.wallpaper.seedColor
            }
        }
        ThemeColorSource.wallpaper -> dynamicSeed ?: AppThemeId.wallpaper.seedColor
        ThemeColorSource.custom -> style.customThemeColorValue?.let { Color(it) } ?: AppThemeId.wine.seedColor
    }
    // Keep root palette stable across Reader / SeriesModal open-close animations and commit ONCE
    // atomically without mutating Compose MutableState during composition (which caused a 2nd
    // back-to-back full-root recomposition on the next frame!).
    // Smooth 560ms color gliding runs strictly in GPU draw-phase via `ambientGlowColorsState`.
    val seedHolder = remember(style.themeColorSource, style.customThemeColorValue, isLight) {
        object {
            var seed: Color = targetThemeSeed
        }
    }
    var seedBusyReleaseTick by remember(style.themeColorSource, style.customThemeColorValue, isLight) {
        mutableIntStateOf(0)
    }
    @Suppress("UNUSED_EXPRESSION")
    seedBusyReleaseTick
    val isSeedNotBusyNow = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
        !isSeedTransitionBusyState.value
    }
    if (isSeedNotBusyNow && seedHolder.seed != targetThemeSeed) {
        seedHolder.seed = targetThemeSeed
    }
    val settledThemeSeed = seedHolder.seed
    val latestTargetSeedForEffect by rememberUpdatedState(targetThemeSeed)
    LaunchedEffect(style.themeColorSource, style.customThemeColorValue, isLight) {
        snapshotFlow { isSeedTransitionBusyState.value }.distinctUntilChanged().collectLatest { busy ->
            if (!busy && seedHolder.seed != latestTargetSeedForEffect) {
                seedHolder.seed = latestTargetSeedForEffect
                seedBusyReleaseTick++
            }
        }
    }

    val palette = remember(style.themeColorSource, settledThemeSeed, isLight) {
        val effectiveSeed = if (style.themeColorSource == ThemeColorSource.bookCover) {
            refineCoverOklchSeedColor(settledThemeSeed)
        } else {
            settledThemeSeed
        }
        buildPaletteFromSeed(
            seed = effectiveSeed,
            isLight = isLight,
            label = style.themeColorSource.label,
            id = when (style.themeColorSource) {
                ThemeColorSource.custom -> AppThemeId.wine
                ThemeColorSource.wallpaper,
                ThemeColorSource.bookCover -> AppThemeId.wallpaper
            },
        )
    }

    // Material3's `MaterialTheme` provides `LocalColorScheme` via `staticCompositionLocalOf`:
    // keying it on `palette.primary` nukes & recomposes ALL 4 tabs (bypassing tab freezes, ~75-95ms!)
    // on every book promotion/reorder even though Squartor reads `AppPalette` directly everywhere.
    // Key `colorScheme` strictly on `isLight` so book-cover seed switches never trigger a root static nuke.
    val colorScheme = remember(isLight) {
        if (isLight) {
            lightColorScheme(
                background = Color(0xFFF6F6F8),
                surface = Color(0xFFFFFFFF),
                onBackground = Color(0xFF14161A),
                onSurface = Color(0xFF14161A),
            )
        } else {
            darkColorScheme(
                background = Color(0xFF000000),
                surface = Color(0xFF121418),
                onBackground = Color(0xFFF5F6FA),
                onSurface = Color(0xFFF5F6FA),
            )
        }
    }

    val scope = rememberCoroutineScope()
    val revealState = rememberThemeCircularRevealState(
        isRobolectric = isRobolectric,
    )
    val isThemeRevealingState = remember(revealState) {
        derivedStateOf { revealState.isThemeRevealing }
    }

    fun triggerCircularAppearanceChange(
        originInRoot: Offset,
        willFlipBrightness: Boolean,
        applyChange: () -> Unit,
    ) {
        val myToken = ++revealState.revealTokenRef[0]
        revealState.revealJob?.cancel()
        revealState.pendingCaptureSignal?.let { if (!it.isCompleted) it.cancel() }
        revealState.pendingCaptureSignal = null
        revealState.isThemeRevealing = false
        revealState.frozenOldSnapshotBitmap = null
        revealState.frozenOldRevealAndroidBitmap = null
        revealState.revealFraction = 1f

        if (!willFlipBrightness) {
            applyChange()
            return
        }

        val w = view.width
        val h = view.height
        val effectiveOrigin = if (originInRoot.x > 0f && originInRoot.y > 0f) {
            originInRoot
        } else {
            Offset(w * 0.90f, h * 0.08f)
        }
        revealState.revealOrigin = effectiveOrigin
        revealState.revealFraction = 0f

        revealState.revealJob = scope.launch {
            var capturedBitmap: ImageBitmap? = null
            var capturedAndroidBitmap: Bitmap? = null
            val window = (view.context as? Activity)?.window
            if (!isRobolectric &&
                window != null &&
                view.isAttachedToWindow &&
                w > 1 &&
                h > 1
            ) {
                capturedBitmap = withTimeoutOrNull(120L) {
                    suspendCancellableCoroutine { cont ->
                        val bmp = revealState.reusableRevealBitmap?.takeIf {
                            !it.isRecycled && it.width == w && it.height == h
                        } ?: runCatching {
                            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        }.getOrNull()?.also { created ->
                            if (w.toLong() * h.toLong() * 4L <= 32L * 1024L * 1024L) {
                                revealState.reusableRevealBitmap = created
                            }
                        }
                        if (bmp == null) {
                            if (cont.isActive) cont.resume(null)
                            return@suspendCancellableCoroutine
                        }
                        val loc = IntArray(2)
                        view.getLocationInWindow(loc)
                        val srcRect = AndroidRect(loc[0], loc[1], loc[0] + w, loc[1] + h)
                        try {
                            PixelCopy.request(
                                window,
                                srcRect,
                                bmp,
                                { copyResult ->
                                    if (!cont.isActive) return@request
                                    if (copyResult == PixelCopy.SUCCESS) {
                                        bmp.prepareToDraw()
                                        capturedAndroidBitmap = bmp
                                        cont.resume(bmp.asImageBitmap())
                                    } else {
                                        cont.resume(null)
                                    }
                                },
                                Handler(Looper.getMainLooper()),
                            )
                        } catch (_: Throwable) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
                if (revealState.revealTokenRef[0] != myToken) return@launch
            }

            if (capturedBitmap == null) {
                val captureSignal = CompletableDeferred<Unit>()
                revealState.pendingCaptureSignal = captureSignal
                withTimeoutOrNull(80L) {
                    captureSignal.await()
                }
                if (revealState.revealTokenRef[0] != myToken) return@launch
                revealState.pendingCaptureSignal = null
                capturedBitmap = runCatching { revealState.oldSnapshotLayer.toImageBitmap() }.getOrNull()
                if (revealState.revealTokenRef[0] != myToken) return@launch
            }

            revealState.frozenOldSnapshotBitmap = capturedBitmap
            revealState.frozenOldRevealAndroidBitmap = capturedAndroidBitmap
            revealState.isThemeRevealing = capturedBitmap != null
            applyChange()

            if (capturedBitmap == null) {
                revealState.revealFraction = 1f
                revealState.isThemeRevealing = false
                return@launch
            }
            try {
                if (!isRobolectric) {
                    withFrameNanos { }
                    if (revealState.revealTokenRef[0] != myToken) return@launch
                    withFrameNanos { }
                    if (revealState.revealTokenRef[0] != myToken) return@launch
                }
                animate(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                ) { value, _ -> revealState.revealFraction = value }
            } finally {
                if (revealState.revealTokenRef[0] == myToken) {
                    revealState.isThemeRevealing = false
                    revealState.frozenOldSnapshotBitmap = null
                    revealState.frozenOldRevealAndroidBitmap = null
                    revealState.revealFraction = 1f
                }
            }
        }
    }

    fun triggerCircularThemeToggle(originInRoot: Offset) {
        // 顶栏圆球单击：恢复三态单击循环（跟随系统 ↔ 浅色 ↔ 深色）并持久化，仅在明暗实际翻转时触发圆形扩散波
        val nextMode = style.nextCycleBrightnessMode(isSystemDark)
        val nextIsLight = style.copy(brightnessMode = nextMode).isEffectiveLight(isSystemDark)
        triggerCircularAppearanceChange(
            originInRoot = originInRoot,
            willFlipBrightness = nextIsLight != isLight,
        ) {
            viewModel.toggleDayNight(isSystemDark)
        }
    }

    fun triggerCircularBrightnessPolicy(mode: AppBrightnessMode, originInRoot: Offset) {
        val nextIsLight = style.copy(brightnessMode = mode).isEffectiveLight(isSystemDark)
        triggerCircularAppearanceChange(
            originInRoot = originInRoot,
            willFlipBrightness = nextIsLight != isLight,
        ) {
            viewModel.setBrightnessPolicy(mode)
        }
    }

    fun triggerCircularClearTemporaryOverride(originInRoot: Offset) {
        triggerCircularAppearanceChange(
            originInRoot = originInRoot,
            willFlipBrightness = false,
        ) {
            viewModel.clearTemporaryAppearanceOverride()
        }
    }

    val ambientHeroBook = remember(displayTabBooks) {
        AppViewModel.selectHeroBook(displayTabBooks)
    }
    val ambientSecondaryBook = remember(displayTabBooks, ambientHeroBook) {
        if (ambientHeroBook == null) {
            null
        } else if (!ambientHeroBook.coverPath.isNullOrBlank()) {
            ambientHeroBook
        } else {
            AppViewModel.sortRecentBooks(displayTabBooks)
                .firstOrNull { (it.lastReadAtMillis != null || it.progress > 0.0) && !it.coverPath.isNullOrBlank() }
                ?: ambientHeroBook
        }
    }
    LaunchedEffect(
        ambientHeroBook?.id,
        ambientHeroBook?.coverPath,
        ambientSecondaryBook?.id,
        ambientSecondaryBook?.coverPath,
    ) {
        snapshotFlow { isSeedTransitionBusyState.value || overlayCoveringRootState.value }
            .distinctUntilChanged()
            .collectLatest { busyOrCovering ->
                if (busyOrCovering) return@collectLatest
                delay(if (selectedTabState.intValue == 0) 80L else 300L)
                ambientHeroBook?.let { CoverAssetCache.ensureLoaded(it) }
                if (ambientSecondaryBook != null && ambientSecondaryBook.id != ambientHeroBook?.id) {
                    CoverAssetCache.ensureLoaded(ambientSecondaryBook)
                }
            }
    }
    val currentAmbientHero by rememberUpdatedState(ambientHeroBook)
    val currentAmbientSecondary by rememberUpdatedState(ambientSecondaryBook)
    val currentAmbientPalette by rememberUpdatedState(palette)
    val currentThemeColorSource by rememberUpdatedState(style.themeColorSource)
    // Read CoverAssetCache.versionTick inside derivedStateOf + snapshotFlow so background cover preloads
    // never trigger full-root SQuartorRootApp recompositions.
    // Unified single-source ambient glow: strictly driven by style.themeColorSource, holding the last
    // extracted book glow while a newly promoted hero cover is still decoding (zero fallback flash!).
    val lastValidBookGlowRef = remember(isLight) { arrayOfNulls<Pair<Color, Color>>(1) }
    val targetGlowColorsState = remember(isLight) {
        derivedStateOf {
            CoverAssetCache.versionTick
            val activePalette = currentAmbientPalette
            if (currentThemeColorSource == ThemeColorSource.bookCover) {
                val hero = currentAmbientHero
                val heroWaitingForExtract = hero != null &&
                    !CoverAssetCache.isCoverMissingOrFailed(hero) &&
                    CoverAssetCache.getExtractedCoverColor(hero) == null
                if (heroWaitingForExtract && lastValidBookGlowRef[0] != null) {
                    lastValidBookGlowRef[0]!!
                } else {
                    val primaryGlow = hero?.let {
                        CoverAssetCache.getAmbientColor(it, 0, activePalette)
                    } ?: activePalette.primary
                    val secondaryGlow = currentAmbientSecondary?.let {
                        CoverAssetCache.getSecondaryAmbientColor(it, 1, activePalette)
                    } ?: activePalette.primarySoft
                    (primaryGlow to secondaryGlow).also { pair ->
                        if (hero == null || CoverAssetCache.isCoverMissingOrFailed(hero) || CoverAssetCache.getExtractedCoverColor(hero) != null) {
                            lastValidBookGlowRef[0] = pair
                        }
                    }
                }
            } else {
                activePalette.primary to activePalette.primarySoft
            }
        }
    }
    val initialGlowTargets = targetGlowColorsState.value
    val primaryGlowAnim = remember(isLight) { ColorAnimatable(initialGlowTargets.first) }
    val secondaryGlowAnim = remember(isLight) { ColorAnimatable(initialGlowTargets.second) }
    var snappedInitialBookGlow by remember(isLight) {
        mutableStateOf(
            style.themeColorSource != ThemeColorSource.bookCover ||
                (ambientHeroBook != null && CoverAssetCache.getExtractedCoverColor(ambientHeroBook) != null),
        )
    }
    LaunchedEffect(isLight) {
        snapshotFlow {
            Triple(
                hideAmbientColorTransitionState.value,
                targetGlowColorsState.value,
                currentAmbientHero?.let { CoverAssetCache.getExtractedCoverColor(it) != null } == true,
            )
        }.collectLatest { (hiddenNow, nextTargets, heroColorReady) ->
            if (hiddenNow) return@collectLatest
            if (!snappedInitialBookGlow && heroColorReady) {
                snappedInitialBookGlow = true
                if (primaryGlowAnim.value != nextTargets.first) {
                    primaryGlowAnim.snapTo(nextTargets.first)
                }
                if (secondaryGlowAnim.value != nextTargets.second) {
                    secondaryGlowAnim.snapTo(nextTargets.second)
                }
                return@collectLatest
            }
            if (primaryGlowAnim.value != nextTargets.first) {
                launch {
                    primaryGlowAnim.animateTo(
                        targetValue = nextTargets.first,
                        animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
                    )
                }
            }
            if (secondaryGlowAnim.value != nextTargets.second) {
                launch {
                    secondaryGlowAnim.animateTo(
                        targetValue = nextTargets.second,
                        animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
                    )
                }
            }
        }
    }
    val ambientGlowColorsState = remember(primaryGlowAnim, secondaryGlowAnim) {
        derivedStateOf { primaryGlowAnim.value to secondaryGlowAnim.value }
    }

    val currentToggleBrightness by rememberUpdatedState { origin: Offset -> triggerCircularThemeToggle(origin) }
    val stableToggleBrightness = remember {
        { origin: Offset -> currentToggleBrightness(origin) }
    }
    val currentSelectBrightnessPolicy by rememberUpdatedState { mode: AppBrightnessMode, origin: Offset ->
        triggerCircularBrightnessPolicy(mode, origin)
    }
    val stableSelectBrightnessPolicy = remember {
        { mode: AppBrightnessMode, origin: Offset -> currentSelectBrightnessPolicy(mode, origin) }
    }
    val currentClearTempOverride by rememberUpdatedState { origin: Offset ->
        triggerCircularClearTemporaryOverride(origin)
    }
    val stableClearTempOverride = remember {
        { origin: Offset -> currentClearTempOverride(origin) }
    }

    val glassReadingStyle = remember(style) {
        if (style.brightnessMode == AppBrightnessMode.system) {
            style
        } else {
            style.copy(brightnessMode = AppBrightnessMode.system)
        }
    }
    // Observe ONLY availableVoices (changes once after TTS engine init), isolating SQuartorRootApp
    // completely from per-sentence audiobook playback ticks!
    val availableTtsVoices by remember(viewModel) {
        viewModel.audiobookState.map { it.availableVoices }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.audiobookState.value.availableVoices)

    val settingsHostBridge = remember(
        displayTabBooks,
        dynamicSeed,
        storageFeedbackMessage,
        isSystemDark,
        ttsSettings,
        availableTtsVoices,
    ) {
        SettingsHostBridge(
            books = displayTabBooks,
            temporaryAppearanceOverride = AppearanceOverride.none,
            wallpaperSeedColor = dynamicSeed,
            storageFeedbackMessage = storageFeedbackMessage,
            isSystemDark = isSystemDark,
            ttsSettings = ttsSettings,
            availableTtsVoices = availableTtsVoices,
            onUpdateTtsSettings = viewModel::updateTtsSettings,
            onEnsureTtsVoicesLoaded = { viewModel.audiobookManager.ensureVoicesLoaded() },
            onClearStorageFeedback = viewModel::clearStorageFeedback,
            onClearTemporaryOverride = { stableClearTempOverride(Offset.Zero) },
            onSetBrightnessPolicy = { mode -> stableSelectBrightnessPolicy(mode, Offset.Zero) },
            onSetThemeColorSource = viewModel::setThemeColorSource,
            onSetCustomThemeColor = viewModel::setCustomThemeColor,
            onSetKeepScreenOn = viewModel::setKeepScreenOn,
            onSetTrackReadingStats = viewModel::setTrackReadingStats,
            onSetDefaultBookStorageMode = viewModel::setDefaultBookStorageMode,
            onReclaimRedundantCopies = viewModel::reclaimRedundantManagedCopies,
            onPickBookFiles = onPickBookFiles,
            onPickBookFolder = onPickBookFolder,
            onRegisterImportedFont = viewModel::registerImportedFont,
            onEnsureCustomShelves = viewModel::ensureCustomShelves,
            onUpdateBookCustomShelves = viewModel::updateBookCustomShelves,
            onUpsertWebComicBook = { details, shelfNames ->
                viewModel.upsertWebComicBook(
                    details,
                    customShelfNames = shelfNames,
                    mergeWithExistingCustomShelves = true,
                )
            },
            onApplyImportedComicProgress = { bookId, chIdx, page, pageCount, lastReadMs ->
                viewModel.applyImportedComicReadingProgress(bookId, chIdx, page, pageCount, lastReadMs)
            },
            onRecordImportedTransientComicHistory = { sourceKey, sourceName, comicId, title, subtitle, cover, chIdx, page, pageCount, lastReadMs ->
                viewModel.recordImportedTransientComicHistory(
                    sourceKey = sourceKey,
                    sourceName = sourceName,
                    comicId = comicId,
                    title = title,
                    subtitle = subtitle,
                    cover = cover,
                    chapterIndex = chIdx,
                    page = page,
                    pageCount = pageCount,
                    lastReadAtMillis = lastReadMs,
                )
            },
        )
    }

    return MainThemeAppearanceBundle(
        isSystemDark = isSystemDark,
        isLight = isLight,
        dynamicSeed = dynamicSeed,
        palette = palette,
        colorScheme = colorScheme,
        glassReadingStyle = glassReadingStyle,
        ambientHeroBook = ambientHeroBook,
        ambientGlowColorsState = ambientGlowColorsState,
        revealState = revealState,
        isThemeRevealingState = isThemeRevealingState,
        stableToggleBrightness = stableToggleBrightness,
        settingsHostBridge = settingsHostBridge,
    )
}
