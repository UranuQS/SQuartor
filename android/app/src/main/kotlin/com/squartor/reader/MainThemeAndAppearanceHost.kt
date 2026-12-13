package com.squartor.reader

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.LinearGradient as AndroidLinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.Rect as AndroidRect
import android.graphics.Shader as AndroidShader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.animation.Animatable as ColorAnimatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
import com.squartor.reader.ui.glass.UnifiedStatusBarEdgeVeil
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.screens.SettingsHostBridge
import com.squartor.reader.ui.screens.StatsAdaptiveChromeHost
import com.squartor.reader.ui.screens.StatsWallFace
import com.squartor.reader.ui.screens.iosSettingsCanvasBackground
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
    // Order-independent structural/meta check while frozen so `lastReadAtMillis` re-sorting when opening
    // another book (or flushing pending patches) NEVER unfreezes `displayTabBooks` or jumps Hero mid-flight.
    val structuralOrMetaChanged = if (books === snapBooks) {
        false
    } else if (books.size != snapBooks.size) {
        true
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
    val todaySeconds = remember(displayTabDailyTotals, today) {
        displayTabDailyTotals[AppViewModel.formatDateKey(today)] ?: 0
    }
    val weekDailySeconds = remember(displayTabDailyTotals, today) {
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        (0 until 7).map { i ->
            displayTabDailyTotals[AppViewModel.formatDateKey(monday.plusDays(i.toLong()))] ?: 0
        }
    }
    val weekSeconds = remember(weekDailySeconds) { weekDailySeconds.sum() }
    val monthSeconds = remember(displayTabDailyTotals, today) {
        val firstOfMonth = today.withDayOfMonth(1)
        var sum = 0
        var d = firstOfMonth
        while (!d.isAfter(today)) {
            sum += displayTabDailyTotals[AppViewModel.formatDateKey(d)] ?: 0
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
    val coldStartSplashDismissedState: State<Boolean>,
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
    useNativeSplashOnly: Boolean,
    onStartupFirstFrameReady: () -> Unit,
    isTabPagerTransitioningState: State<Boolean>? = null,
    isAnyInteractionBusyState: State<Boolean>? = null,
): MainStartupPreloadBundle {
    val context = LocalContext.current
    // 异步预热阅读器正文/标题可变字体 + 设置页氛围资源（延迟至首屏稳定后，避免抢占冷启动首次点击 CPU）
    LaunchedEffect(context, style.fontPath, style.fontWeightValue, style.brightnessMode, style.surfaceMaterialMode, isRobolectric) {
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
                    if (isTabPagerTransitioningState?.value == true || isAnyInteractionBusyState?.value == true) {
                        snapshotFlow {
                            isTabPagerTransitioningState?.value != true && isAnyInteractionBusyState?.value != true
                        }.first { it }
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
                    if (isTabPagerTransitioningState?.value == true || isAnyInteractionBusyState?.value == true) {
                        snapshotFlow {
                            isTabPagerTransitioningState?.value != true && isAnyInteractionBusyState?.value != true
                        }.first { it }
                        delay(220L)
                    }
                    shelfCoverBurstGen++
                }
            }
        }
    }

    val coldStartSplashDismissedState = rememberSaveable { mutableStateOf(isRobolectric || useNativeSplashOnly) }
    var coldStartSplashDismissed by coldStartSplashDismissedState
    var coldStartMinBreathDone by rememberSaveable { mutableStateOf(isRobolectric || useNativeSplashOnly) }
    LaunchedEffect(Unit) {
        if (!coldStartMinBreathDone) {
            delay(460L)
            coldStartMinBreathDone = true
        }
        if (!coldStartSplashDismissed) {
            delay(690L)
            coldStartSplashDismissed = true
        }
    }
    LaunchedEffect(isBooksLoading, displayBooksCoverKey, homeCoverBurstGen, coldStartMinBreathDone) {
        if (coldStartSplashDismissed || isBooksLoading || !coldStartMinBreathDone) return@LaunchedEffect
        val hasCovers = displayBooksCoverKey.isNotEmpty()
        if (!hasCovers || homeCoverBurstGen > 0) {
            withFrameNanos { }
            withFrameNanos { }
            coldStartSplashDismissed = true
        }
    }

    val hasLoadedBooks = displayTabBooks.isNotEmpty()
    val hasCoverPaths = remember(displayTabBooks) { displayTabBooks.any { !it.coverPath.isNullOrBlank() } }
    val readyForInitialPrewarm = !isBooksLoading && (!hasCoverPaths || homeCoverBurstGen > 0)

    return MainStartupPreloadBundle(
        homeCoverBurstGen = homeCoverBurstGen,
        homeCoverRefreshGen = homeCoverRefreshGen,
        shelfCoverBurstGen = shelfCoverBurstGen,
        coldStartSplashDismissedState = coldStartSplashDismissedState,
        readyForInitialPrewarm = readyForInitialPrewarm,
        hasLoadedBooks = hasLoadedBooks,
    )
}

internal fun resolveSystemWallpaperSeedColor(
    context: android.content.Context,
    isLight: Boolean,
): Color? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynamic = runCatching {
            if (isLight) dynamicLightColorScheme(context).primary else dynamicDarkColorScheme(context).primary
        }.getOrNull()
        if (dynamic != null) return dynamic
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        val wpPrimary = runCatching {
            android.app.WallpaperManager.getInstance(context)
                .getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM)
                ?.primaryColor
                ?.toArgb()
                ?.let { Color(it) }
        }.getOrNull()
        if (wpPrimary != null) return wpPrimary
    }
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
    isPowerSave: Boolean,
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
        buildPaletteFromSeed(
            seed = settledThemeSeed,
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
        isPowerSave = isPowerSave,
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !isRobolectric &&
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

private data class TabStatusScrimSpec(
    val color: Color,
    val peakAlpha: Float,
    val extraFadeDp: Float,
)

/**
 * Root-mounted unified status-bar atmospheric edge veil that smoothly cross-fades
 * color, peak alpha, and fade height in draw phase across horizontal tab transitions
 * and Stats 3D wall flips — eliminating hard vertical black/white seams at the status bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainUnifiedStatusBarEdgeVeilHost(
    palette: AppPalette,
    isLight: Boolean,
    tabCoord: TabTransitionCoordinator,
    statsAdaptiveChromeHost: StatsAdaptiveChromeHost,
    readerFullyOpaqueState: State<Boolean>,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    settingsSubPageOpenState: State<Boolean>,
    modifier: Modifier = Modifier,
) {
    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val shelfBg = palette.unifiedCanvasBackground
    val settingsBg = iosSettingsCanvasBackground(palette)

    fun specForTab(tab: Int): TabStatusScrimSpec = when (tab) {
        0 -> TabStatusScrimSpec(
            color = if (isLight) Color.White else palette.background,
            peakAlpha = 0f,
            extraFadeDp = 14f,
        )
        1 -> TabStatusScrimSpec(
            color = if (isLight) Color.Black else shelfBg,
            peakAlpha = if (isLight) 0.22f else 0.38f,
            extraFadeDp = 36f,
        )
        2 -> {
            val flipP = statsAdaptiveChromeHost.wallFlipProgressState.floatValue.coerceIn(0f, 1f)
            val annAlpha = if (isLight) 0.24f else 0.72f
            val annBg = if (isLight) Color.Black else palette.unifiedDarkCanvas
            val posterActive = statsAdaptiveChromeHost.statusBarIsLightOverrideState.value == false ||
                statsAdaptiveChromeHost.dockZoneLuminanceState.floatValue >= 0f
            val posterColor = if (posterActive) Color.Black else annBg
            val posterAlpha = if (posterActive) 0.45f else annAlpha
            TabStatusScrimSpec(
                color = lerpColor(posterColor, annBg, flipP),
                peakAlpha = lerp(posterAlpha, annAlpha, flipP),
                extraFadeDp = lerp(24f, 22f, flipP),
            )
        }
        3 -> TabStatusScrimSpec(
            color = iosSettingsCanvasBackground(palette),
            peakAlpha = 0f,
            extraFadeDp = 12f,
        )
        else -> TabStatusScrimSpec(
            color = palette.background,
            peakAlpha = 0f,
            extraFadeDp = 12f,
        )
    }

    fun resolveCurrentSpec(): TabStatusScrimSpec {
        if (readerFullyOpaqueState.value ||
            showStatsDetailState.value ||
            showImportPageState.value ||
            settingsSubPageOpenState.value
        ) {
            return TabStatusScrimSpec(palette.background, 0f, 12f)
        }
        val isTrans = tabCoord.isTransitioningState.value
        val fromTab = tabCoord.fromTabState.intValue
        val toTab = tabCoord.toTabState.intValue
        if (isTrans && fromTab in 0..3 && toTab in 0..3 && fromTab != toTab) {
            val t = if (tabCoord.preparingState.value) 0f else tabCoord.progress.value.coerceIn(0f, 1f)
            val fromSpec = specForTab(fromTab)
            val toSpec = specForTab(toTab)
            val blendedColor = when {
                fromSpec.peakAlpha <= 0.005f -> toSpec.color
                toSpec.peakAlpha <= 0.005f -> fromSpec.color
                else -> lerpColor(fromSpec.color, toSpec.color, t)
            }
            return TabStatusScrimSpec(
                color = blendedColor,
                peakAlpha = lerp(fromSpec.peakAlpha, toSpec.peakAlpha, t),
                extraFadeDp = lerp(fromSpec.extraFadeDp, toSpec.extraFadeDp, t),
            )
        }
        return specForTab(tabCoord.settledTabState.intValue)
    }

    UnifiedStatusBarEdgeVeil(
        topInset = topInset,
        maxExtraFadeDp = 48.dp,
        colorProvider = { resolveCurrentSpec().color },
        peakAlphaProvider = { resolveCurrentSpec().peakAlpha },
        extraFadeDpProvider = { resolveCurrentSpec().extraFadeDp.dp },
        modifier = modifier,
    )
}

/**
 * Apple iOS 26 `scrollEdgeEffectStyle.soft` list-only bottom content dissolve hosted inside
 * `rootBackdrop` beneath `LiquidNavigationDock`:
 * - Softly dissolves scrolling list/grid content (Tab 0 Reading, Tab 1 Shelf, Tab 3 Settings,
 *   and Tab 2 flipped AnnotationsWall) into each tab's exact canvas color so high-contrast book
 *   covers never clash harshly behind Dock icons while keeping vivid color warmth.
 * - Automatically fades to `0f` over Tab 2's full-bleed photo wall (and when Dock is hidden),
 *   drawn strictly in draw phase with a cached gradient brush (0 recompositions, 0 GPU->CPU readbacks).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainListBottomScrollEdgeFadeHost(
    palette: AppPalette,
    isLight: Boolean,
    tabCoord: TabTransitionCoordinator,
    statsAdaptiveChromeHost: StatsAdaptiveChromeHost,
    hideDockState: State<Boolean>,
    readerFullyOpaqueState: State<Boolean>,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    settingsSubPageOpenState: State<Boolean>,
    modifier: Modifier = Modifier,
) {
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val shelfBg = palette.unifiedCanvasBackground
    val settingsBg = iosSettingsCanvasBackground(palette)

    fun specForTab(tab: Int): Pair<Color, Float> = when (tab) {
        // Tab 0, Tab 1, and Tab 2 AnnotationsWall apply a smooth dithered bottom dissolve
        // (`DITHER_FLAG` + 9-stop S-curve, 0 banding) covering behind the Bottom Floating Mini-Dock
        // + Main Navigation Dock so bright row-4 covers melt calmly beneath double floating glass.
        0 -> (if (isLight) Color.White else shelfBg) to (if (isLight) 0.74f else 0.92f)
        1 -> shelfBg to (if (isLight) 0.80f else 0.95f)
        2 -> {
            val flipP = statsAdaptiveChromeHost.wallFlipProgressState.floatValue.coerceIn(0f, 1f)
            val landT = ((flipP - 0.72f) / 0.28f).coerceIn(0f, 1f)
            val smoothLand = landT * landT * (3f - 2f * landT)
            (if (isLight) palette.background else shelfBg) to lerp(0f, if (isLight) 0.74f else 0.93f, smoothLand)
        }
        // Tab 3 Settings is a static single-screen Bento layout with theme atmosphere glow;
        // keep bottom unobstructed so the floating liquid glass Dock refracts the ambient glow cleanly.
        3 -> settingsBg to 0f
        else -> palette.background to 0f
    }

    val ditherPaintCache = remember {
        object {
            var color: Color = Color.Unspecified
            var peak: Float = -1f
            var heightPx: Float = -1f
            var isLightMode: Boolean? = null
            val paint: AndroidPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.DITHER_FLAG).apply {
                isDither = true
                style = AndroidPaint.Style.FILL
            }
            val positions: FloatArray = floatArrayOf(0.00f, 0.14f, 0.28f, 0.42f, 0.56f, 0.70f, 0.84f, 0.94f, 1.00f)
            val lightWeights: FloatArray = floatArrayOf(0.00f, 0.045f, 0.135f, 0.275f, 0.455f, 0.655f, 0.835f, 0.955f, 1.00f)
            val darkWeights: FloatArray = floatArrayOf(0.00f, 0.08f, 0.24f, 0.48f, 0.72f, 0.88f, 0.96f, 0.99f, 1.00f)
            val colors: IntArray = IntArray(9)
        }
    }

    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(bottomInset + if (isLight) 146.dp else 188.dp)
            .drawBehind {
                if (!com.squartor.reader.ui.glass.RenderPerfLabState.listBottomScrollFade ||
                    hideDockState.value ||
                    readerFullyOpaqueState.value ||
                    showStatsDetailState.value ||
                    showImportPageState.value ||
                    settingsSubPageOpenState.value
                ) {
                    return@drawBehind
                }
                val isTrans = tabCoord.isTransitioningState.value
                val fromTab = tabCoord.fromTabState.intValue
                val toTab = tabCoord.toTabState.intValue
                val (color, peak) = if (isTrans && fromTab in 0..3 && toTab in 0..3 && fromTab != toTab) {
                    val t = if (tabCoord.preparingState.value) 0f else tabCoord.progress.value.coerceIn(0f, 1f)
                    val (c0, a0) = specForTab(fromTab)
                    val (c1, a1) = specForTab(toTab)
                    val blended = when {
                        a0 <= 0.005f -> c1
                        a1 <= 0.005f -> c0
                        else -> lerpColor(c0, c1, t)
                    }
                    blended to lerp(a0, a1, t)
                } else {
                    specForTab(tabCoord.settledTabState.intValue)
                }
                if (peak <= 0.004f || size.height <= 1f) return@drawBehind
                if (ditherPaintCache.paint.shader == null ||
                    ditherPaintCache.color != color ||
                    ditherPaintCache.isLightMode != isLight ||
                    kotlin.math.abs(ditherPaintCache.peak - peak) >= 0.002f ||
                    kotlin.math.abs(ditherPaintCache.heightPx - size.height) >= 0.5f
                ) {
                    val activeWeights = if (isLight) ditherPaintCache.lightWeights else ditherPaintCache.darkWeights
                    for (i in ditherPaintCache.colors.indices) {
                        ditherPaintCache.colors[i] = color.copy(alpha = peak * activeWeights[i]).toArgb()
                    }
                    ditherPaintCache.paint.shader = AndroidLinearGradient(
                        0f,
                        0f,
                        0f,
                        size.height,
                        ditherPaintCache.colors,
                        ditherPaintCache.positions,
                        AndroidShader.TileMode.CLAMP,
                    )
                    ditherPaintCache.color = color
                    ditherPaintCache.peak = peak
                    ditherPaintCache.heightPx = size.height
                    ditherPaintCache.isLightMode = isLight
                }
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, ditherPaintCache.paint)
                }
            },
    )
}

/**
 * Pure-JVM deterministic status-bar & navigation-bar light/dark icon polarity resolver:
 * - During horizontal tab slides, switches cleanly ONCE at `transitionProgress >= 0.48f`
 *   (zero Frame-0 IPC spike, zero delayed post-slide flash).
 * - On Tab 2 during 3D PosterWall ↔ AnnotationsWall flips, switches cleanly at the exact
 *   90° edge-on zero-crossing (`wallFlipProgress >= 0.5f`).
 */
internal fun resolveEffectiveStatusBarPolarity(
    settledTab: Int,
    selectedTab: Int,
    isTransitioning: Boolean,
    fromTab: Int,
    toTab: Int,
    transitionProgress: Float,
    isLight: Boolean,
    wallFace: StatsWallFace,
    wallFlipProgress: Float,
    statsStatusBarOverride: Boolean?,
    statsDockOverride: Boolean?,
    isMainOverlayClear: Boolean,
    settingsSubPageOpen: Boolean = false,
    homeSearchFaceActive: Boolean = false,
): Pair<Boolean, Boolean> {
    if (!isMainOverlayClear) {
        return isLight to isLight
    }
    val effectiveTab = if (isTransitioning && fromTab in 0..3 && toTab in 0..3 && fromTab != toTab) {
        if (transitionProgress >= 0.48f) toTab else fromTab
    } else if (settledTab in 0..3) {
        settledTab
    } else {
        selectedTab
    }
    val homeActive = effectiveTab == 0
    val statsActive = effectiveTab == 2
    val statsAnnotationsActive = statsActive &&
        (wallFlipProgress >= 0.5f || (wallFace == StatsWallFace.AnnotationsWall && wallFlipProgress >= 0.5f))
    val topLight = when {
        statsAnnotationsActive -> isLight
        statsActive -> statsStatusBarOverride ?: isLight
        // Tab 0 Online Search face sits on pure unified canvas (dark icons in light mode);
        // Tab 0 Color-Wash waterfall keeps crisp white status icons.
        homeActive && homeSearchFaceActive -> isLight
        homeActive -> false
        else -> isLight
    }
    val botLight = when {
        statsAnnotationsActive -> isLight
        statsActive -> statsDockOverride ?: isLight
        else -> isLight
    }
    return topLight to botLight
}

/**
 * Coordinates Android system status-bar / navigation-bar light/dark icon polarity (switching
 * cleanly once at the 0.48f horizontal-slide midpoint and 0.50f 3D wall-flip midpoint) and
 * Reader immersive status-bar hide/restore lifecycle.
 */
@Composable
internal fun MainSystemBarsSyncEffects(
    view: View,
    isLight: Boolean,
    statsAdaptiveChromeHost: StatsAdaptiveChromeHost,
    homeSearchFlipHost: com.squartor.reader.ui.screens.HomeSearchFlipHost? = null,
    tabTransitionCoordinator: TabTransitionCoordinator,
    selectedTabState: MutableIntState,
    activeReaderBookIdState: State<String?>,
    retainedReaderBookIdState: State<String?>,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    settingsSubPageOpenState: State<Boolean>,
    shelfSeriesSheetOpenState: State<Boolean>,
    shelfSeriesSheetRenderedState: State<Boolean>,
    hideDockState: State<Boolean>,
    readerExpandSettledState: State<Boolean>,
    readerContentReveal: androidx.compose.animation.core.Animatable<Float, *>,
) {
    val isTabPagerTransitioningState = tabTransitionCoordinator.isTransitioningState
    // Switch WindowInsetsController light/dark bar polarity cleanly ONCE at the 0.48f slide midpoint
    // (and 0.50f Stats / Home 3D flip crossing), avoiding both Frame-0 IPC spikes and post-slide flashes.
    LaunchedEffect(view, isLight, statsAdaptiveChromeHost, homeSearchFlipHost, tabTransitionCoordinator) {
        var appliedTop: Boolean? = null
        var appliedBot: Boolean? = null
        snapshotFlow {
            val isTrans = isTabPagerTransitioningState.value
            // 最近阅读 / 追更更新全屏页位于纯画布之上（无封面瀑布墙），状态栏图标必须跟随主题极性（浅色模式深色图标）
            val isMainOverlayClear = activeReaderBookIdState.value == null &&
                !showStatsDetailState.value &&
                !showImportPageState.value &&
                homeSearchFlipHost?.showRecentReadingPageState?.value != true &&
                homeSearchFlipHost?.showComicUpdatesPageState?.value != true
            val transProgress = if (tabTransitionCoordinator.preparingState.value) {
                0f
            } else {
                tabTransitionCoordinator.progress.value
            }
            val homeFlipT = homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
            val homeSearchActive = homeSearchFlipHost != null &&
                (homeFlipT >= 0.5f || (homeSearchFlipHost.isSearchFaceState.value && homeFlipT >= 0.5f))
            resolveEffectiveStatusBarPolarity(
                settledTab = tabTransitionCoordinator.settledTabState.intValue,
                selectedTab = selectedTabState.intValue,
                isTransitioning = isTrans,
                fromTab = tabTransitionCoordinator.fromTabState.intValue,
                toTab = tabTransitionCoordinator.toTabState.intValue,
                transitionProgress = transProgress,
                isLight = isLight,
                wallFace = statsAdaptiveChromeHost.wallFaceState.value,
                wallFlipProgress = statsAdaptiveChromeHost.wallFlipProgressState.floatValue,
                statsStatusBarOverride = statsAdaptiveChromeHost.statusBarIsLightOverrideState.value,
                statsDockOverride = statsAdaptiveChromeHost.dockIsLightOverrideState.value,
                isMainOverlayClear = isMainOverlayClear,
                settingsSubPageOpen = settingsSubPageOpenState.value,
                homeSearchFaceActive = homeSearchActive,
            )
        }.distinctUntilChanged().collectLatest { (topLight, botLight) ->
            if (appliedTop == topLight && appliedBot == botLight) return@collectLatest
            // Wait cleanly until active tab slide or 3D wall flip settles before invoking
            // WindowInsetsController IPC (prevents mid-flight relayoutWindow + dispatchApplyInsets
            // stalls AND guarantees the final settled polarity is NEVER dropped!).
            val isAnimBusyNow = {
                isTabPagerTransitioningState.value ||
                    (statsAdaptiveChromeHost.wallFlipProgressState.floatValue in 0.005f..0.995f) ||
                    ((homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f) in 0.005f..0.995f)
            }
            if (isAnimBusyNow()) {
                snapshotFlow { isAnimBusyNow() }.first { !it }
            }
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = topLight
                controller.isAppearanceLightNavigationBars = botLight
                appliedTop = topLight
                appliedBot = botLight
            }
        }
    }

    val wantImmersiveStatusBarsState = remember {
        derivedStateOf {
            activeReaderBookIdState.value != null &&
                readerExpandSettledState.value &&
                readerContentReveal.value >= 0.99f
        }
    }
    val isUiSettledForStatusBarRestoreState = remember {
        derivedStateOf {
            activeReaderBookIdState.value == null &&
                retainedReaderBookIdState.value == null &&
                !(selectedTabState.intValue == 1 && (shelfSeriesSheetOpenState.value || shelfSeriesSheetRenderedState.value)) &&
                !hideDockState.value
        }
    }
    var didHideStatusBars by remember(view) { mutableStateOf(false) }
    LaunchedEffect(view) {
        snapshotFlow {
            wantImmersiveStatusBarsState.value to isUiSettledForStatusBarRestoreState.value
        }.collectLatest { (wantImmersive, uiSettledForRestore) ->
            val window = (view.context as? Activity)?.window ?: return@collectLatest
            val controller = WindowCompat.getInsetsController(window, view)
            if (wantImmersive && !didHideStatusBars) {
                delay(550L)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.statusBars())
                didHideStatusBars = true
            } else if (!wantImmersive && didHideStatusBars && uiSettledForRestore) {
                delay(340L)
                controller.show(WindowInsetsCompat.Type.statusBars())
                didHideStatusBars = false
            }
        }
    }
    DisposableEffect(view) {
        onDispose {
            if (didHideStatusBars) {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.statusBars())
                }
                didHideStatusBars = false
            }
        }
    }
}
