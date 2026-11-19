package com.squartor.reader

import android.app.Activity
import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.Animatable as ColorAnimatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.squartor.reader.model.AmbientGlowSource
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GeminiCornerAmbientCanvas
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LocalAmbientFlowSeconds
import com.squartor.reader.ui.glass.LocalAmbientGlowColorsState
import com.squartor.reader.ui.glass.LocalAppBrightnessMode
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalDockCenterIconCenterXPxState
import com.squartor.reader.ui.glass.LocalDockOffscreenHiddenState
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingNowRecentCoverBoundsPxState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.rememberAmbientFlowSeconds
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.screens.ShelfBatchActions
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.state.AppViewModel
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun SQuartorRootApp(
    viewModel: AppViewModel,
    isPowerSave: Boolean,
    onPickBookFiles: () -> Unit,
    onPickBookFolder: () -> Unit,
    onPickFontFile: () -> Unit,
    onSaveImageToGallery: (ByteArray, String) -> Unit,
) {
    val books by viewModel.books.collectAsState()
    val shelves by viewModel.shelves.collectAsState()
    val style by viewModel.style.collectAsState()
    val fonts by viewModel.fonts.collectAsState()
    val readingStats by viewModel.readingStats.collectAsState()
    val dailyTotals by viewModel.dailyReadingTotals.collectAsState()
    val cloudSync by viewModel.cloudSyncSettings.collectAsState()
    val storageStats by viewModel.storageStats.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val importActivity by viewModel.importActivity.collectAsState()
    val importInProgress by viewModel.importInProgress.collectAsState()
    val importProgress by viewModel.importProgress.collectAsState()
    val importJustCompleted by viewModel.importJustCompleted.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val syncFeedbackMessage by viewModel.syncFeedbackMessage.collectAsState()
    val isBooksLoading by viewModel.loading.collectAsState()

    val isSystemDark = isSystemInDarkTheme()
    val isLight = style.isEffectiveLight(isSystemDark)

    val context = LocalContext.current
    // 启动即预热深浅两套 Monet 动态取色种子，切换深浅主题帧零阻塞读取，避免再跑一遍 dynamic*ColorScheme
    var cachedDynamicLightSeed by remember(context) {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                style.appTheme == AppThemeId.wallpaper &&
                isLight
            ) {
                runCatching { dynamicLightColorScheme(context).primary }.getOrNull()
            } else null,
        )
    }
    var cachedDynamicDarkSeed by remember(context) {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                style.appTheme == AppThemeId.wallpaper &&
                !isLight
            ) {
                runCatching { dynamicDarkColorScheme(context).primary }.getOrNull()
            } else null,
        )
    }
    LaunchedEffect(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (cachedDynamicLightSeed == null) {
                cachedDynamicLightSeed = withContext(Dispatchers.Default) {
                    runCatching { dynamicLightColorScheme(context).primary }.getOrNull()
                }
            }
            if (cachedDynamicDarkSeed == null) {
                cachedDynamicDarkSeed = withContext(Dispatchers.Default) {
                    runCatching { dynamicDarkColorScheme(context).primary }.getOrNull()
                }
            }
        }
    }
    // 异步预热阅读器正文/标题可变字体，防止点击开书时在主线程同步解析 NotoSansSC-VF.ttf 引起掉帧
    LaunchedEffect(context, style.fontPath, style.fontWeightValue) {
        withContext(Dispatchers.IO) {
            runCatching {
                NativeStaticLayoutPager.resolveTypeface(context, style.fontPath, style.fontWeightValue)
                NativeStaticLayoutPager.resolveTypeface(
                    context,
                    style.fontPath,
                    (style.fontWeightValue + 200).coerceIn(600, 900),
                )
            }
        }
    }
    val selectedTabState = rememberSaveable { mutableIntStateOf(0) }
    val showStatsDetailState = rememberSaveable { mutableStateOf(false) }
    var showStatsDetail by showStatsDetailState
    val showImportPageState = rememberSaveable { mutableStateOf(false) }
    var showImportPage by showImportPageState
    val shelfSelectionModeState = remember { mutableStateOf(false) }
    var shelfSelectionMode by shelfSelectionModeState
    val shelfBatchAllSelectedState = remember { mutableStateOf(false) }
    var shelfBatchAllSelected by shelfBatchAllSelectedState
    val shelfBatchHasSelectionState = remember { mutableStateOf(false) }
    var shelfBatchHasSelection by shelfBatchHasSelectionState
    val shelfBatchActionsState = remember { mutableStateOf<ShelfBatchActions?>(null) }
    var shelfBatchActions by shelfBatchActionsState
    val shelfEnterBatchTokenState = remember { mutableIntStateOf(0) }
    var shelfEnterBatchToken by shelfEnterBatchTokenState
    val shelfSeriesSheetOpenState = remember { mutableStateOf(false) }
    var shelfSeriesSheetOpen by shelfSeriesSheetOpenState
    val shelfSeriesSheetRenderedState = remember { mutableStateOf(false) }
    var shelfSeriesSheetRendered by shelfSeriesSheetRenderedState
    val shelfDismissSeriesRef = remember { arrayOfNulls<(() -> Unit)?>(1) }
    val settingsSubPageOpenState = remember { mutableStateOf(false) }
    var settingsSubPageOpen by settingsSubPageOpenState
    val activeReaderBookIdState = rememberSaveable { mutableStateOf<String?>(null) }
    var activeReaderBookId by activeReaderBookIdState
    val retainedReaderBookIdState = rememberSaveable { mutableStateOf<String?>(null) }
    var retainedReaderBookId by retainedReaderBookIdState
    // 阅读器开启与退场（及系列弹窗收起）全周期保持后台 Tab 与 Hero 快照稳定，
    // 直至 Hero 封面与系列弹窗双双落地并卸载后再恢复刷新，彻底消除“按最近阅读”重排引发的错位与掉帧。
    val shouldFreezeBackgroundTabs by remember {
        derivedStateOf {
            retainedReaderBookId != null || (selectedTabState.intValue == 1 && shelfSeriesSheetRendered)
        }
    }
    val isAnyOverlayActive by remember {
        derivedStateOf {
            activeReaderBookId != null ||
                retainedReaderBookId != null ||
                (selectedTabState.intValue == 1 && (shelfSeriesSheetOpen || shelfSeriesSheetRendered))
        }
    }
    var postOverlayBlurSuspend by remember { mutableStateOf(isAnyOverlayActive) }
    LaunchedEffect(isAnyOverlayActive) {
        if (isAnyOverlayActive) {
            postOverlayBlurSuspend = true
        } else if (postOverlayBlurSuspend) {
            // Brief settle pause after overlay exit before refreshing root chrome/palette seed.
            delay(180L)
            postOverlayBlurSuspend = false
        }
    }
    val frozenTabHolder = remember {
        object {
            var booksSnapshot = books
            var statsSnapshot = readingStats
            var dailySnapshot = dailyTotals
        }
    }
    val snapBooks = frozenTabHolder.booksSnapshot
    val structuralOrMetaChanged = books.size != snapBooks.size ||
        books.indices.any { idx ->
            val a = books[idx]
            val b = snapBooks[idx]
            a.id != b.id ||
                a.title != b.title ||
                a.author != b.author ||
                a.seriesOverride != b.seriesOverride ||
                a.seriesOrder != b.seriesOrder ||
                a.shelfName != b.shelfName
        }
    if (!shouldFreezeBackgroundTabs || (snapBooks.isEmpty() && books.isNotEmpty()) || structuralOrMetaChanged) {
        frozenTabHolder.booksSnapshot = books
        frozenTabHolder.statsSnapshot = readingStats
        frozenTabHolder.dailySnapshot = dailyTotals
    }
    val displayTabBooks = frozenTabHolder.booksSnapshot
    val displayTabStats = frozenTabHolder.statsSnapshot
    val displayTabDailyTotals = frozenTabHolder.dailySnapshot

    val dynamicSeed = if (isLight) cachedDynamicLightSeed else cachedDynamicDarkSeed
    val seedHeroBook = remember(displayTabBooks) { AppViewModel.selectHeroBook(displayTabBooks) }
    val isSeedTransitionBusy = activeReaderBookId != null ||
        retainedReaderBookId != null ||
        shelfSeriesSheetOpen ||
        shelfSeriesSheetRendered ||
        postOverlayBlurSuspend
    // Extract the opened book's cover palette immediately on click so Reader uses its true theme color
    // on entry rather than waiting until exit.
    LaunchedEffect(
        activeReaderBookId,
        style.appTheme,
        style.ambientGlowSource,
        style.customThemeColorValue,
    ) {
        val bookId = activeReaderBookId ?: return@LaunchedEffect
        if (style.customThemeColorValue != null ||
            style.appTheme != AppThemeId.wallpaper ||
            style.ambientGlowSource != AmbientGlowSource.bookCover
        ) {
            return@LaunchedEffect
        }
        val opened = books.firstOrNull { it.id == bookId } ?: return@LaunchedEffect
        if (!opened.coverPath.isNullOrBlank() && CoverAssetCache.getExtractedCoverColor(opened) == null) {
            CoverAssetCache.ensureLoaded(opened)
        }
    }
    LaunchedEffect(
        seedHeroBook?.id,
        seedHeroBook?.coverPath,
        isSeedTransitionBusy,
        style.appTheme,
        style.ambientGlowSource,
    ) {
        if (
            isSeedTransitionBusy ||
            style.appTheme != AppThemeId.wallpaper ||
            style.ambientGlowSource != AmbientGlowSource.bookCover
        ) {
            return@LaunchedEffect
        }
        val target = seedHeroBook ?: return@LaunchedEffect
        delay(220L)
        CoverAssetCache.ensureLoaded(target)
    }
    val liveHeroCoverColor = if (
        style.appTheme == AppThemeId.wallpaper &&
        style.ambientGlowSource == AmbientGlowSource.bookCover
    ) {
        CoverAssetCache.getExtractedCoverColor(seedHeroBook)
    } else {
        null
    }
    val rawEffectiveSeed = liveHeroCoverColor ?: dynamicSeed
    val usesWallpaperDynamicSeed =
        style.customThemeColorValue == null && style.appTheme == AppThemeId.wallpaper
    val targetDynamicSeed = if (usesWallpaperDynamicSeed) {
        rawEffectiveSeed ?: AppThemeId.wallpaper.seedColor
    } else {
        null
    }
    // Keep root palette stable across Reader / SeriesModal open-close animations and commit once after settle
    // instead of running a per-frame animateColorAsState that recomposes the entire 4-tab tree.
    var settledDynamicSeed by remember(style.appTheme, isLight) {
        mutableStateOf(targetDynamicSeed)
    }
    LaunchedEffect(usesWallpaperDynamicSeed, targetDynamicSeed, isSeedTransitionBusy) {
        if (!usesWallpaperDynamicSeed || isSeedTransitionBusy) return@LaunchedEffect
        if (settledDynamicSeed != targetDynamicSeed) {
            delay(80L)
            settledDynamicSeed = targetDynamicSeed
        }
    }
    val effectiveSeed = if (usesWallpaperDynamicSeed) settledDynamicSeed else null

    val palette = remember(style, isLight, effectiveSeed) {
        style.resolvePalette(isLight = isLight, dynamicSeedColor = effectiveSeed)
    }

    val view = LocalView.current
    // edge-to-edge 已在 MainActivity.onCreate 初始化，深浅切换时只更新状态栏/导航栏图标对比度，避免窗口重排
    DisposableEffect(view, isLight) {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = isLight
            controller.isAppearanceLightNavigationBars = isLight
        }
        onDispose {}
    }

    val showAddBookMenuState = remember { mutableStateOf(false) }
    var showAddBookMenu by showAddBookMenuState
    val addPopoverPresentingState = remember { mutableStateOf(false) }
    var addPopoverPresenting by addPopoverPresentingState
    val addOrbVisibilityState = remember { mutableFloatStateOf(1f) }
    var addOrbVisibility by addOrbVisibilityState
    val showCreateShelfFromDockState = remember { mutableStateOf(false) }
    var showCreateShelfFromDock by showCreateShelfFromDockState
    val addDockOrbBoundsState = remember { mutableStateOf<Rect?>(null) }
    var addDockOrbBounds by addDockOrbBoundsState
    val launchSourceRectState = remember { mutableStateOf<Rect?>(null) }
    var launchSourceRect by launchSourceRectState
    val shelfBookBoundsResolverState = remember { mutableStateOf<((String) -> Rect?)?>(null) }
    var shelfBookBoundsResolver by shelfBookBoundsResolverState
    val shelfClosingAlphaResolverState = remember { mutableStateOf<((String) -> Float)?>(null) }
    var shelfClosingAlphaResolver by shelfClosingAlphaResolverState
    val shelfClipBoundsResolverState = remember { mutableStateOf<((String) -> Rect?)?>(null) }
    var shelfClipBoundsResolver by shelfClipBoundsResolverState
    val launchedFromSeriesSheetState = remember { mutableStateOf(false) }
    var launchedFromSeriesSheet by launchedFromSeriesSheetState
    var lastTrackedBookId by remember { mutableStateOf<String?>(null) }
    var lastTrackedTimeMs by remember { mutableLongStateOf(0L) }
    val readerExpand = remember { Animatable(if (activeReaderBookId != null) 1f else 0f) }
    val readerContentReveal = remember { Animatable(if (activeReaderBookId != null) 1f else 0f) }
    val readerExpandSettledState = remember { mutableStateOf(activeReaderBookId != null) }
    var readerExpandSettled by readerExpandSettledState

    LaunchedEffect(activeReaderBookId) {
        if (activeReaderBookId != null) {
            retainedReaderBookId = activeReaderBookId
            readerExpandSettled = false
            val validLaunchRect = launchSourceRect?.takeIf { it.width >= 8f && it.height >= 8f }
            val hasHeroCover = validLaunchRect != null && CoverAssetCache.getThumb(activeReaderBookId!!) != null
            if (hasHeroCover) {
                readerContentReveal.snapTo(0f)
                readerExpand.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.88f,
                        stiffness = 500f,
                        visibilityThreshold = 0.004f,
                    ),
                )
                readerExpandSettled = true
                delay(48L)
                readerContentReveal.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 480,
                        easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
                    ),
                )
            } else {
                readerContentReveal.snapTo(0f)
                launch {
                    delay(45L)
                    readerExpandSettled = true
                    readerContentReveal.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 320,
                            easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
                        ),
                    )
                }
                readerExpand.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.90f,
                        stiffness = 470f,
                        visibilityThreshold = 0.002f,
                    ),
                )
                readerExpandSettled = true
                if (readerContentReveal.value < 1f) {
                    readerContentReveal.snapTo(1f)
                }
            }
        } else {
            readerExpandSettled = false
            val closingId = retainedReaderBookId
            val liveClosingRect = if (
                closingId != null &&
                selectedTabState.intValue == 1 &&
                !showStatsDetail &&
                !showImportPage
            ) {
                shelfBookBoundsResolver?.invoke(closingId)?.takeIf { it.width >= 8f && it.height >= 8f }
            } else {
                null
            }
            if (liveClosingRect != null) {
                launchSourceRect = liveClosingRect
            }
            val validClosingRect = (liveClosingRect ?: launchSourceRect)?.takeIf { it.width >= 8f && it.height >= 8f }
            val hasHeroCover = validClosingRect != null && closingId != null && CoverAssetCache.getThumb(closingId) != null
            if (readerExpand.value > 0.002f) {
                val acceleratedSeriesClose = launchedFromSeriesSheet && selectedTabState.intValue == 1 && !shelfSeriesSheetOpen
                if (hasHeroCover) {
                    // 退场：正文在前 85ms 干脆收起进入封面，随后同步非线性平滑落回原位；
                    // 若连按返回同步关闭系列弹窗，保留当前速度无跳变切换为高速弹簧收拢进叠牌
                    val fastModeFlow = snapshotFlow {
                        launchedFromSeriesSheet && selectedTabState.intValue == 1 && !shelfSeriesSheetOpen
                    }.distinctUntilChanged()
                    suspend fun runTrackedCloseSpring(anim: Animatable<Float, *>) {
                        val done = CompletableDeferred<Unit>()
                        coroutineScope {
                            val watcher = launch {
                                fastModeFlow.collectLatest { fast ->
                                    if (anim.value > 0.0005f) {
                                        val carriedVelocity = anim.velocity.coerceAtMost(0f)
                                        anim.animateTo(
                                            targetValue = 0f,
                                            initialVelocity = carriedVelocity,
                                            animationSpec = spring(
                                                dampingRatio = 0.90f,
                                                stiffness = if (fast) 780f else 480f,
                                                visibilityThreshold = 0.0015f,
                                            ),
                                        )
                                    }
                                    done.complete(Unit)
                                }
                            }
                            done.await()
                            watcher.cancel()
                        }
                    }
                    coroutineScope {
                        launch {
                            if (readerContentReveal.value > 0.01f) {
                                readerContentReveal.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(
                                        durationMillis = if (acceleratedSeriesClose) 85 else 120,
                                        easing = FastOutSlowInEasing,
                                    ),
                                )
                            } else {
                                readerContentReveal.snapTo(0f)
                            }
                        }
                        launch { runTrackedCloseSpring(readerExpand) }
                    }
                } else {
                    readerContentReveal.snapTo(0f)
                    readerExpand.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.90f,
                            stiffness = if (acceleratedSeriesClose) 780f else 480f,
                            visibilityThreshold = 0.0015f,
                        ),
                    )
                }
            } else {
                readerContentReveal.snapTo(0f)
            }
            retainedReaderBookId = null
            launchSourceRect = null
            launchedFromSeriesSheet = false
        }
    }

    fun openBookFromTracker(book: BookEntry, sourceRect: Rect?) {
        retainedReaderBookId = book.id
        activeReaderBookId = book.id
        launchSourceRect = sourceRect
        launchedFromSeriesSheet = selectedTabState.intValue == 1 && shelfSeriesSheetOpen
        lastTrackedBookId = book.id
        lastTrackedTimeMs = SystemClock.uptimeMillis()
        showStatsDetail = false
        showImportPage = false
        showAddBookMenu = false
        shelfSelectionMode = false
        settingsSubPageOpen = false
        viewModel.openBook(book)
    }

    fun openBook(book: BookEntry) {
        val now = SystemClock.uptimeMillis()
        val recentlyTracked = lastTrackedBookId == book.id && (now - lastTrackedTimeMs) in 0L..150L
        if (!recentlyTracked) {
            launchSourceRect = null
        }
        retainedReaderBookId = book.id
        activeReaderBookId = book.id
        launchedFromSeriesSheet = selectedTabState.intValue == 1 && shelfSeriesSheetOpen
        showStatsDetail = false
        showImportPage = false
        showAddBookMenu = false
        shelfSelectionMode = false
        settingsSubPageOpen = false
        viewModel.openBook(book)
    }

    val activeBook = remember(books, activeReaderBookId) {
        activeReaderBookId?.let { id -> books.firstOrNull { it.id == id } }
    }
    val displayedReaderBook = remember(books, retainedReaderBookId) {
        retainedReaderBookId?.let { id -> books.firstOrNull { it.id == id } }
    }
    val displayedReaderBookState = rememberUpdatedState(displayedReaderBook)

    // 预热首页与书架全量高频书籍封面至全局 CoverAssetCache，按最近阅读优先顺序并发解码，首屏可见封面率先落位
    var homeCoverBurstGen by remember { mutableIntStateOf(0) }
    var shelfCoverBurstGen by remember { mutableIntStateOf(0) }
    val displayBooksCoverKey = remember(displayTabBooks) {
        displayTabBooks
            .asSequence()
            .filter { !it.coverPath.isNullOrBlank() }
            .sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }
            .take(160)
            .map { "${it.id}:${it.coverPath}" }
            .toList()
    }
    LaunchedEffect(displayBooksCoverKey) {
        val prewarmList = displayTabBooks
            .asSequence()
            .filter { !it.coverPath.isNullOrBlank() }
            .sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }
            .take(160)
            .toList()
        val urgentTargets = prewarmList.take(8)
        val extendedTargets = prewarmList.take(24)
        val thumbOnlyTargets = prewarmList.drop(24)
        if (urgentTargets.isNotEmpty()) {
            CoverAssetCache.preloadBooks(urgentTargets, includeExtendedAssets = false, isHomeRelevant = true)
            CoverAssetCache.preloadBooks(urgentTargets, includeExtendedAssets = true, isHomeRelevant = true)
            homeCoverBurstGen++
        }
        val remainingExtended = extendedTargets.drop(urgentTargets.size)
        if (remainingExtended.isNotEmpty()) {
            CoverAssetCache.preloadBooks(
                remainingExtended,
                includeExtendedAssets = true,
                coalesceBatchUpdates = true,
                isHomeRelevant = true,
            )
            homeCoverBurstGen++
        }
        if (thumbOnlyTargets.isNotEmpty()) {
            CoverAssetCache.preloadBooks(
                thumbOnlyTargets,
                includeExtendedAssets = false,
                coalesceBatchUpdates = true,
                isHomeRelevant = false,
            )
            shelfCoverBurstGen++
        } else if (prewarmList.isNotEmpty() && remainingExtended.isEmpty()) {
            homeCoverBurstGen++
        }
    }

    // 阅读器开启时自动每秒记录阅读时长
    LaunchedEffect(activeBook?.id) {
        val bookId = activeBook?.id ?: return@LaunchedEffect
        var accSec = 0
        while (true) {
            delay(1000L)
            accSec++
            if (accSec >= 10) {
                viewModel.recordReadingDuration(bookId, accSec)
                accSec = 0
            }
        }
    }

    val today = remember { LocalDate.now() }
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

    val colorScheme = if (isLight) {
        lightColorScheme(
            primary = palette.primary,
            background = palette.background,
            surface = palette.surface,
            onBackground = palette.text,
            onSurface = palette.text,
        )
    } else {
        darkColorScheme(
            primary = palette.primary,
            background = palette.background,
            surface = palette.surface,
            onBackground = palette.text,
            onSurface = palette.text,
        )
    }

    val baseDensity = LocalDensity.current
    val scope = rememberCoroutineScope()
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val revealState = rememberThemeCircularRevealState(
        isRobolectric = isRobolectric,
        isPowerSave = isPowerSave,
    )
    val isThemeRevealingState = remember(revealState) {
        derivedStateOf { revealState.isThemeRevealing }
    }
    val isThemeRevealing by isThemeRevealingState

    fun triggerCircularThemeToggle(originInRoot: Offset) {
        revealState.triggerCircularThemeToggle(
            originInRoot = originInRoot,
            view = view,
            viewModel = viewModel,
            isSystemDark = isSystemDark,
            isRobolectric = isRobolectric,
            scope = scope,
        )
    }

    val rootBackdrop = rememberGlassBackdrop()
    val homeTabBackdrop = rememberGlassBackdrop()
    val shelfTabBackdrop = rememberGlassBackdrop()
    val statsTabBackdrop = rememberGlassBackdrop()
    val settingsTabBackdrop = rememberGlassBackdrop()
    val popoverHostState = rememberVitroPopoverHostState()

    val ambientHeroBook = remember(displayTabBooks) {
        AppViewModel.selectHeroBook(displayTabBooks)
    }
    val ambientSecondaryBook = remember(displayTabBooks, ambientHeroBook) {
        if (!ambientHeroBook?.coverPath.isNullOrBlank()) {
            ambientHeroBook
        } else {
            AppViewModel.sortRecentBooks(displayTabBooks)
                .firstOrNull { !it.coverPath.isNullOrBlank() }
                ?: ambientHeroBook
        }
    }
    val readerActiveState = remember {
        derivedStateOf { activeReaderBookId != null || retainedReaderBookId != null }
    }
    val overlayCoveringRootState = remember {
        derivedStateOf {
            readerActiveState.value ||
                showStatsDetail ||
                showImportPage ||
                (selectedTabState.intValue == 1 && (shelfSeriesSheetOpen || shelfSeriesSheetRendered))
        }
    }
    val hideAmbientColorTransitionState = remember {
        derivedStateOf {
            overlayCoveringRootState.value || (selectedTabState.intValue == 3 && settingsSubPageOpen)
        }
    }
    LaunchedEffect(
        ambientHeroBook?.id,
        ambientHeroBook?.coverPath,
        ambientSecondaryBook?.id,
        ambientSecondaryBook?.coverPath,
        isSeedTransitionBusy,
    ) {
        snapshotFlow { overlayCoveringRootState.value }.collectLatest { covering ->
            if (isSeedTransitionBusy || covering) return@collectLatest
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
    val currentAmbientGlowSource by rememberUpdatedState(style.ambientGlowSource)
    // Read CoverAssetCache.versionTick inside derivedStateOf + snapshotFlow so background cover preloads
    // never trigger full-root SQuartorRootApp recompositions.
    val targetGlowColorsState = remember {
        derivedStateOf {
            CoverAssetCache.versionTick
            val activePalette = currentAmbientPalette
            if (currentAmbientGlowSource == AmbientGlowSource.appTheme) {
                activePalette.primary to activePalette.primarySoft
            } else {
                val primaryGlow = currentAmbientHero?.let {
                    CoverAssetCache.getAmbientColor(it, 0, activePalette)
                } ?: activePalette.primary
                val secondaryGlow = currentAmbientSecondary?.let {
                    CoverAssetCache.getSecondaryAmbientColor(it, 1, activePalette)
                } ?: activePalette.primarySoft
                primaryGlow to secondaryGlow
            }
        }
    }
    val initialGlowTargets = targetGlowColorsState.value
    val primaryGlowAnim = remember(isLight) { ColorAnimatable(initialGlowTargets.first) }
    val secondaryGlowAnim = remember(isLight) { ColorAnimatable(initialGlowTargets.second) }
    LaunchedEffect(isLight) {
        snapshotFlow {
            hideAmbientColorTransitionState.value to targetGlowColorsState.value
        }.collectLatest { (hiddenNow, nextTargets) ->
            if (hiddenNow) return@collectLatest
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
    // Drive native-VSync flow time ONLY while Home waterfall is actively on screen and settled
    // so Tabs 1..3 rest at 0 FPS idle and overlays/Hero/Popover/Theme toggle/Tab slides freeze cleanly.
    val tabTransitionCoordinator = remember { TabTransitionCoordinator(selectedTabState.intValue) }
    val isTabPagerTransitioningState = tabTransitionCoordinator.isTransitioningState
    val isRecentRowInteractingState = remember { mutableStateOf(false) }
    val isHomeSettledForWaterfallState = remember { mutableStateOf(selectedTabState.intValue == 0) }
    LaunchedEffect(selectedTabState, tabTransitionCoordinator) {
        snapshotFlow {
            selectedTabState.intValue == 0 && !isTabPagerTransitioningState.value
        }.collectLatest { homeSettled ->
            if (!homeSettled) {
                isHomeSettledForWaterfallState.value = false
            } else {
                // Allow Dock's landing tail (~240ms) to finish before resuming continuous waterfall flow
                // so 1 -> 0 never stacks GPU waterfall frames on top of Dock blur updates.
                delay(240L)
                isHomeSettledForWaterfallState.value = true
            }
        }
    }
    val ambientFlowActiveState = remember {
        derivedStateOf {
            !overlayCoveringRootState.value &&
                !isPowerSave &&
                selectedTabState.intValue == 0 &&
                !showStatsDetail &&
                !showImportPage &&
                retainedReaderBookId == null &&
                !isThemeRevealing &&
                !showAddBookMenu &&
                !addPopoverPresenting &&
                !showCreateShelfFromDock &&
                !isTabPagerTransitioningState.value &&
                isHomeSettledForWaterfallState.value
        }
    }
    val sharedFlowSecondsState = rememberAmbientFlowSeconds(
        isActiveState = ambientFlowActiveState,
        minFrameIntervalNanos = 0L,
    )
    val dockCenterIconCenterXPxState = remember { mutableFloatStateOf(-1f) }
    val readingNowRecentCoverBoundsPxState = remember { mutableStateOf(Offset.Unspecified) }

    val heroSlotAlphaProvider = remember {
        { bookId: String ->
            val currentRetainedId = retainedReaderBookId
            val hasLaunchRect = launchSourceRect?.let { it.width >= 8f && it.height >= 8f } == true
            val hasThumb = currentRetainedId != null && CoverAssetCache.getThumb(currentRetainedId) != null
            if (currentRetainedId == null || bookId != currentRetainedId || !hasLaunchRect || !hasThumb) {
                1f
            } else {
                0f
            }
        }
    }

    val currentOpenBookFromTracker by rememberUpdatedState(::openBookFromTracker)
    val stableOpenBookFromTracker = remember {
        { book: BookEntry, sourceRect: Rect? -> currentOpenBookFromTracker(book, sourceRect) }
    }
    val currentOpenBook by rememberUpdatedState(::openBook)
    val stableOpenBook = remember {
        { book: BookEntry -> currentOpenBook(book) }
    }
    val currentToggleBrightness by rememberUpdatedState(::triggerCircularThemeToggle)
    val stableToggleBrightness = remember {
        { origin: Offset -> currentToggleBrightness(origin) }
    }

    val glassReadingStyle = remember(style) {
        if (style.brightnessMode == AppBrightnessMode.system) {
            style
        } else {
            style.copy(brightnessMode = AppBrightnessMode.system)
        }
    }
    CompositionLocalProvider(
        LocalDensity provides Density(density = baseDensity.density, fontScale = 1.0f),
        LocalVitroBackdrop provides rootBackdrop,
        LocalVitroPopoverHost provides popoverHostState,
        LocalReadingStyle provides glassReadingStyle,
        LocalAppBrightnessMode provides style.brightnessMode,
        LocalAmbientGlowColorsState provides ambientGlowColorsState,
        LocalAmbientFlowSeconds provides sharedFlowSecondsState,
        LocalDockCenterIconCenterXPxState provides dockCenterIconCenterXPxState,
        LocalReadingNowRecentCoverBoundsPxState provides readingNowRecentCoverBoundsPxState,
        LocalGlassDarkTheme provides !isLight,
        LocalBookLaunchTracker provides stableOpenBookFromTracker,
        LocalHeroBookSlotAlpha provides heroSlotAlphaProvider,
        LocalPowerSaveMode provides isPowerSave,
    ) {
    MaterialTheme(colorScheme = colorScheme) {
        Box(modifier = Modifier.fillMaxSize()) {
        val themeRevealCacheLayer = rememberGraphicsLayer()
        val themeRevealCacheState = remember {
            object {
                var recorded = false
                var recordedLight: Boolean? = null
                var recordedSize = IntSize.Zero
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer()
                .drawWithContent {
                    val captureSignal = revealState.pendingCaptureSignal
                    if (captureSignal != null) {
                        revealState.oldSnapshotLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(revealState.oldSnapshotLayer)
                        if (!captureSignal.isCompleted) {
                            captureSignal.complete(Unit)
                        }
                    } else {
                        drawContent()
                    }
                },
        ) {
            val rootDensity = LocalDensity.current
            val windowInfo = LocalWindowInfo.current
            val rootConfiguration = LocalConfiguration.current
            val measuredRootSizeState = remember { mutableStateOf(IntSize.Zero) }
            fun resolveRootSizePx(): Pair<Float, Float> {
                val measured = measuredRootSizeState.value
                val winSize = windowInfo.containerSize
                val effective = when {
                    measured.width > 0 && measured.height > 0 -> measured
                    winSize.width > 0 && winSize.height > 0 -> winSize
                    else -> with(rootDensity) {
                        IntSize(
                            width = rootConfiguration.screenWidthDp.dp.roundToPx().coerceAtLeast(1),
                            height = rootConfiguration.screenHeightDp.dp.roundToPx().coerceAtLeast(1),
                        )
                    }
                }
                return effective.width.toFloat().coerceAtLeast(1f) to effective.height.toFloat().coerceAtLeast(1f)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        if (isThemeRevealing) {
                            val wPx = size.width.roundToInt()
                            val hPx = size.height.roundToInt()
                            if (wPx > 0 && hPx > 0) {
                                val sizeInt = IntSize(wPx, hPx)
                                val canReuse = themeRevealCacheState.recorded &&
                                    themeRevealCacheState.recordedLight == isLight &&
                                    themeRevealCacheState.recordedSize == sizeInt
                                if (!canReuse) {
                                    themeRevealCacheLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                    themeRevealCacheLayer.record(size = sizeInt) {
                                        this@drawWithContent.drawContent()
                                    }
                                    themeRevealCacheState.recorded = true
                                    themeRevealCacheState.recordedLight = isLight
                                    themeRevealCacheState.recordedSize = sizeInt
                                }
                                drawLayer(themeRevealCacheLayer)
                            } else {
                                drawContent()
                            }
                        } else {
                            if (themeRevealCacheState.recorded) {
                                themeRevealCacheState.recorded = false
                                themeRevealCacheLayer.compositingStrategy = LayerCompositingStrategy.Auto
                            }
                            drawContent()
                        }
                    }
                    .onSizeChanged { newSize ->
                        if (newSize.width > 0 && newSize.height > 0 && newSize != measuredRootSizeState.value) {
                            measuredRootSizeState.value = newSize
                        }
                    },
            ) {
                val pageLayer0 = rememberGraphicsLayer()
                val pageLayer1 = rememberGraphicsLayer()
                val pageLayer2 = rememberGraphicsLayer()
                val pageLayer3 = rememberGraphicsLayer()
                val pageLayers = remember(pageLayer0, pageLayer1, pageLayer2, pageLayer3) {
                    listOf(pageLayer0, pageLayer1, pageLayer2, pageLayer3)
                }
                val tabLayerCaches = remember { Array(4) { TabPageLayerCache() } }
                val activeTransitionFromTabState = tabTransitionCoordinator.fromTabState
                val activeTransitionToTabState = tabTransitionCoordinator.toTabState
                val activeTransitionPreparingState = tabTransitionCoordinator.preparingState
                val activeTransitionProgress = tabTransitionCoordinator.progress
                val settledDisplayTabState = tabTransitionCoordinator.settledTabState
                val prewarmTabTargetState = remember { mutableIntStateOf(-1) }
                val prewarmPassState = remember { mutableIntStateOf(0) }
                val captureSnapshotTabTargetState = remember { mutableIntStateOf(-1) }
                val stageVisualInteractionTickState = remember { mutableIntStateOf(0) }
                val shelfVisualVersionState = remember { mutableIntStateOf(0) }
                val settingsVisualVersionState = remember { mutableIntStateOf(0) }
                val shelfTransitionRunningState = remember { mutableStateOf(false) }
                val settingsTransitionRunningState = remember { mutableStateOf(false) }
                val lastTab0CaptureFlowSecRef = remember { floatArrayOf(-1f) }
                fun isTabInternalTransitionRunning(tab: Int): Boolean = when (tab) {
                    1 -> shelfTransitionRunningState.value
                    3 -> settingsTransitionRunningState.value
                    else -> false
                }
                val tabEpochProviderRef = remember { arrayOf<(Int) -> Int>({ 0 }) }
                val activeTransitionSlidingState = tabTransitionCoordinator.isSlidingState
                DisposableEffect(tabTransitionCoordinator) {
                    onDispose {
                        tabTransitionCoordinator.disposeTransitionFlags()
                    }
                }
                LaunchedEffect(selectedTabState, tabTransitionCoordinator) {
                    tabTransitionCoordinator.driveTabSelection(
                        selectedTabState = selectedTabState,
                        onBeforeStartTransition = { fromTab, toTab ->
                            if (fromTab in 0..3 && (fromTab == 0 || isTabInternalTransitionRunning(fromTab))) {
                                tabLayerCaches[fromTab].dirtyRevision++
                                tabLayerCaches[fromTab].bitmap = null
                            }
                            if (toTab in 0..3 && isTabInternalTransitionRunning(toTab)) {
                                tabLayerCaches[toTab].dirtyRevision++
                                tabLayerCaches[toTab].bitmap = null
                            }
                        },
                        needsPrepareProvider = { fromTab, targetTab ->
                            val fromEpoch = tabEpochProviderRef[0](fromTab)
                            val toEpoch = tabEpochProviderRef[0](targetTab)
                            val fromCache = tabLayerCaches[fromTab]
                            val toCache = tabLayerCaches[targetTab]
                            val hasValidFromBitmap = fromCache.bitmap != null &&
                                fromCache.bitmapEpoch == fromEpoch &&
                                fromCache.bitmapRevision == fromCache.dirtyRevision
                            val needRecordFrom = !hasValidFromBitmap && (
                                !fromCache.hasRecorded ||
                                    fromCache.recordedEpoch != fromEpoch ||
                                    fromCache.recordedRevision != fromCache.dirtyRevision
                                )
                            val hasValidToBitmap = toCache.bitmap != null &&
                                toCache.bitmapEpoch == toEpoch &&
                                toCache.bitmapRevision == toCache.dirtyRevision
                            val needRecordTo = !hasValidToBitmap && (
                                !toCache.hasRecorded ||
                                    toCache.recordedEpoch != toEpoch ||
                                    toCache.recordedRevision != toCache.dirtyRevision
                                )
                            val needAny = needRecordFrom || needRecordTo
                            needAny
                        },
                        isPrepareStillPending = { fromTab, targetTab ->
                            val fromEpoch = tabEpochProviderRef[0](fromTab)
                            val toEpoch = tabEpochProviderRef[0](targetTab)
                            val fromCache = tabLayerCaches[fromTab]
                            val toCache = tabLayerCaches[targetTab]
                            val fromValidBitmap = fromCache.bitmap != null &&
                                fromCache.bitmapEpoch == fromEpoch &&
                                fromCache.bitmapRevision == fromCache.dirtyRevision
                            val toValidBitmap = toCache.bitmap != null &&
                                toCache.bitmapEpoch == toEpoch &&
                                toCache.bitmapRevision == toCache.dirtyRevision
                            (!fromValidBitmap && (!fromCache.hasRecorded || fromCache.recordedEpoch != fromEpoch || fromCache.recordedRevision != fromCache.dirtyRevision)) ||
                                (!toValidBitmap && (!toCache.hasRecorded || toCache.recordedEpoch != toEpoch || toCache.recordedRevision != toCache.dirtyRevision))
                        },
                        onTransitionCompleted = { _, _ -> },
                    )
                }
                val readerFullyOpaqueState = remember {
                    derivedStateOf {
                        val hasActiveHeroCover = launchSourceRect?.let { it.width >= 8f && it.height >= 8f } == true &&
                            retainedReaderBookId?.let {
                                CoverAssetCache.versionTick
                                CoverAssetCache.getThumb(it) != null
                            } == true
                        val coverOpaque = if (hasActiveHeroCover) {
                            readerExpand.value >= 0.66f
                        } else {
                            readerExpand.value >= 0.999f && readerContentReveal.value >= 0.999f
                        }
                        activeReaderBookId != null &&
                            retainedReaderBookId != null &&
                            coverOpaque &&
                            !isThemeRevealing
                    }
                }
                val readerFullyOpaque by readerFullyOpaqueState
                val isHomeWaterfallActive by remember {
                    derivedStateOf {
                        selectedTabState.intValue == 0 &&
                            !showStatsDetail &&
                            !showImportPage &&
                            !readerFullyOpaque &&
                            retainedReaderBookId == null
                    }
                }
                val hideDockState = remember {
                    derivedStateOf {
                        showStatsDetail ||
                            showImportPage ||
                            activeReaderBookId != null ||
                            retainedReaderBookId != null ||
                            (selectedTabState.intValue == 1 && (shelfSeriesSheetOpen || shelfSeriesSheetRendered)) ||
                            (selectedTabState.intValue == 3 && settingsSubPageOpen)
                    }
                }
                val hideDock by hideDockState
                val dockOffscreenSettledState = remember { mutableStateOf(hideDock) }
                var dockOffscreenSettled by dockOffscreenSettledState
                val wantImmersiveStatusBars by remember {
                    derivedStateOf {
                        activeReaderBookId != null &&
                            readerExpandSettled &&
                            readerContentReveal.value >= 0.99f
                    }
                }
                val isUiSettledForStatusBarRestore by remember {
                    derivedStateOf {
                        activeReaderBookId == null &&
                            retainedReaderBookId == null &&
                            !(selectedTabState.intValue == 1 && (shelfSeriesSheetOpen || shelfSeriesSheetRendered)) &&
                            !hideDockState.value
                    }
                }
                var didHideStatusBars by remember(view) { mutableStateOf(false) }
                LaunchedEffect(view, wantImmersiveStatusBars, isUiSettledForStatusBarRestore) {
                    val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
                    val controller = WindowCompat.getInsetsController(window, view)
                    if (wantImmersiveStatusBars && !didHideStatusBars) {
                        delay(550L)
                        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        controller.hide(WindowInsetsCompat.Type.statusBars())
                        didHideStatusBars = true
                    } else if (!wantImmersiveStatusBars && didHideStatusBars && isUiSettledForStatusBarRestore) {
                        delay(340L)
                        controller.show(WindowInsetsCompat.Type.statusBars())
                        didHideStatusBars = false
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
                // Refresh Home/Tab0 waterfall flow continuously while settled at idle, pausing automatically during transitions.
                LaunchedEffect(homeCoverBurstGen) {
                    if (homeCoverBurstGen <= 0) return@LaunchedEffect
                    if (isTabPagerTransitioningState.value) return@LaunchedEffect
                    for (t in listOf(0, 1, 2)) {
                        val cache = tabLayerCaches[t]
                        if (cache.bitmap != null || cache.hasRecorded) {
                            cache.dirtyRevision++
                            cache.bitmap = null
                        }
                    }
                    stageVisualInteractionTickState.intValue++
                }
                LaunchedEffect(shelfCoverBurstGen) {
                    if (shelfCoverBurstGen <= 0) return@LaunchedEffect
                    if (isTabPagerTransitioningState.value) return@LaunchedEffect
                    val shelfCache = tabLayerCaches[1]
                    if (shelfCache.bitmap != null || shelfCache.hasRecorded) {
                        shelfCache.dirtyRevision++
                        shelfCache.bitmap = null
                    }
                    if (settledDisplayTabState.intValue == 1) {
                        stageVisualInteractionTickState.intValue++
                    }
                }
                val hasLoadedBooks = displayTabBooks.isNotEmpty()
                val hasCoverPaths = remember(displayTabBooks) { displayTabBooks.any { !it.coverPath.isNullOrBlank() } }
                val readyForInitialPrewarm = !isBooksLoading && (!hasCoverPaths || homeCoverBurstGen > 0)
                MainReaderPrewarmEffects(
                    activeReaderBookIdState = activeReaderBookIdState,
                    books = books,
                    style = style,
                    isLight = isLight,
                    dynamicSeed = dynamicSeed,
                    palette = palette,
                    resolveRootSizePx = ::resolveRootSizePx,
                    rootDensity = rootDensity,
                    context = context,
                    isRobolectric = isRobolectric,
                    readyForInitialPrewarm = readyForInitialPrewarm,
                    ambientHeroBook = ambientHeroBook,
                    glassReadingStyle = glassReadingStyle,
                    isThemeRevealingState = isThemeRevealingState,
                    isTabPagerTransitioningState = isTabPagerTransitioningState,
                )
                MainTabLayerPrewarmEffects(
                    isLight = isLight,
                    pageLayers = pageLayers,
                    tabLayerCaches = tabLayerCaches,
                    readyForInitialPrewarm = readyForInitialPrewarm,
                    hasLoadedBooks = hasLoadedBooks,
                    homeCoverBurstGen = homeCoverBurstGen,
                    shelfCoverBurstGen = shelfCoverBurstGen,
                    isThemeRevealingState = isThemeRevealingState,
                    isTabPagerTransitioningState = isTabPagerTransitioningState,
                    activeReaderBookIdState = activeReaderBookIdState,
                    showStatsDetailState = showStatsDetailState,
                    showImportPageState = showImportPageState,
                    selectedTabState = selectedTabState,
                    overlayCoveringRootState = overlayCoveringRootState,
                    tabEpochProviderRef = tabEpochProviderRef,
                    prewarmTabTargetState = prewarmTabTargetState,
                    prewarmPassState = prewarmPassState,
                    settledDisplayTabState = settledDisplayTabState,
                    stageVisualInteractionTickState = stageVisualInteractionTickState,
                    showAddBookMenuState = showAddBookMenuState,
                    addPopoverPresentingState = addPopoverPresentingState,
                    isTabInternalTransitionRunning = ::isTabInternalTransitionRunning,
                    isRecentRowInteractingState = isRecentRowInteractingState,
                    captureSnapshotTabTargetState = captureSnapshotTabTargetState,
                    tabTransitionCoordinator = tabTransitionCoordinator,
                )
                // Keep bottom corner ambient glow visible continuously even when Dock slides off for
                // Series list or modals; only skip rendering when full-screen opaque Reader covers root.
                val dockOffscreenHiddenState = remember { mutableStateOf(false) }
                // Keep ONE persistent rootBackdrop & Dock backdrop across all 4 tabs and Reader transitions
                // so Dock glass never detaches/rebuilds drawBackdrops or triggers shader churn on Hero close.
                val needRootBackdrop = !isPowerSave
                val activeDockBackdrop = if (isPowerSave) null else rootBackdrop
                // Suspend Shelf top Chrome glass blur ONLY while opaque Reader completely covers the screen;
                // Dock keeps glassEffect bound and switches cheaply via suspendGlassBlur.
                val tab1SuspendChromeBlurState = readerFullyOpaqueState
                CompositionLocalProvider(
                    LocalDockOffscreenHiddenState provides dockOffscreenHiddenState,
                    LocalRootHandlesBottomAmbient provides true,
                ) {
                val heroBgFreezeLayer = rememberGraphicsLayer()
                val heroBgFreezeState = remember {
                    object {
                        var recorded = false
                        var bookId: String? = null
                        var isClosing: Boolean = false
                        var booksIdentity: Int = 0
                        var isLight: Boolean = false
                        var stageTick: Int = 0
                        var shelfTick: Int = 0
                        var tab: Int = 0
                        var size: IntSize = IntSize.Zero
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer()
                        .drawWithContent {
                            if (readerFullyOpaque) {
                                if (heroBgFreezeState.recorded) {
                                    heroBgFreezeState.recorded = false
                                    heroBgFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                                }
                                return@drawWithContent
                            }
                            val currentBookId = retainedReaderBookId
                            val shouldFreezeForHero = currentBookId != null &&
                                !isThemeRevealing &&
                                !(launchedFromSeriesSheet && selectedTabState.intValue == 1)
                            if (shouldFreezeForHero) {
                                val wPx = size.width.roundToInt()
                                val hPx = size.height.roundToInt()
                                if (wPx > 0 && hPx > 0) {
                                    val sizeInt = IntSize(wPx, hPx)
                                    val isClosingNow = activeReaderBookId == null
                                    val booksId = System.identityHashCode(displayTabBooks)
                                    val curTab = settledDisplayTabState.intValue
                                    val stageTick = stageVisualInteractionTickState.intValue
                                    val shelfTick = shelfVisualVersionState.intValue
                                    val canReuse = heroBgFreezeState.recorded &&
                                        heroBgFreezeState.bookId == currentBookId &&
                                        heroBgFreezeState.isClosing == isClosingNow &&
                                        heroBgFreezeState.booksIdentity == booksId &&
                                        heroBgFreezeState.isLight == isLight &&
                                        heroBgFreezeState.stageTick == stageTick &&
                                        heroBgFreezeState.shelfTick == shelfTick &&
                                        heroBgFreezeState.tab == curTab &&
                                        heroBgFreezeState.size == sizeInt
                                    if (!canReuse) {
                                        heroBgFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                        heroBgFreezeLayer.record(size = sizeInt) {
                                            this@drawWithContent.drawContent()
                                        }
                                        heroBgFreezeState.recorded = true
                                        heroBgFreezeState.bookId = currentBookId
                                        heroBgFreezeState.isClosing = isClosingNow
                                        heroBgFreezeState.booksIdentity = booksId
                                        heroBgFreezeState.isLight = isLight
                                        heroBgFreezeState.stageTick = stageTick
                                        heroBgFreezeState.shelfTick = shelfTick
                                        heroBgFreezeState.tab = curTab
                                        heroBgFreezeState.size = sizeInt
                                    }
                                    drawLayer(heroBgFreezeLayer)
                                    return@drawWithContent
                                }
                            }
                            if (heroBgFreezeState.recorded) {
                                heroBgFreezeState.recorded = false
                                heroBgFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                            }
                            drawContent()
                        },
                ) {
                    IsolatedAmbientGlassContainer(
                        backdrop = if (needRootBackdrop) rootBackdrop else null,
                        paletteBackgroundColor = palette.background,
                        isolateBottomGlow = false,
                        skipCornerGlowAndIsolation = false,
                        transparentBottomOnPagerTransition = false,
                        renderAmbientBackground = !readerFullyOpaque,
                        ambientBackground = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(palette.background),
                            ) {
                                GeminiCornerAmbientCanvas(
                                    palette = palette,
                                    primaryColorProvider = { ambientGlowColorsState.value.first },
                                    flowTimeProvider = { sharedFlowSecondsState.floatValue },
                                    topLimitFraction = if (palette.isLight) 0.78f else 0.58f,
                                )
                            }
                        },
                    ) {

                    MainTabsStageContent(
                        viewModel = viewModel,
                        palette = palette,
                        style = style,
                        shelves = shelves,
                        fonts = fonts,
                        cloudSync = cloudSync,
                        storageStats = storageStats,
                        isSyncing = isSyncing,
                        syncFeedbackMessage = syncFeedbackMessage,
                        displayTabBooks = displayTabBooks,
                        isBooksLoading = isBooksLoading,
                        todaySeconds = todaySeconds,
                        weekSeconds = weekSeconds,
                        monthSeconds = monthSeconds,
                        weekDailySeconds = weekDailySeconds,
                        displayTabDailyTotals = displayTabDailyTotals,
                        displayTabStats = displayTabStats,
                        readerFullyOpaque = readerFullyOpaque,
                        readerFullyOpaqueState = readerFullyOpaqueState,
                        isHomeWaterfallActive = isHomeWaterfallActive,
                        pageLayers = pageLayers,
                        tabLayerCaches = tabLayerCaches,
                        selectedTabState = selectedTabState,
                        settledDisplayTabState = settledDisplayTabState,
                        prewarmTabTargetState = prewarmTabTargetState,
                        prewarmPassState = prewarmPassState,
                        captureSnapshotTabTargetState = captureSnapshotTabTargetState,
                        isTabPagerTransitioningState = isTabPagerTransitioningState,
                        activeTransitionPreparingState = activeTransitionPreparingState,
                        activeTransitionSlidingState = activeTransitionSlidingState,
                        activeTransitionFromTabState = activeTransitionFromTabState,
                        activeTransitionToTabState = activeTransitionToTabState,
                        activeTransitionProgress = activeTransitionProgress,
                        stageVisualInteractionTickState = stageVisualInteractionTickState,
                        shelfVisualVersionState = shelfVisualVersionState,
                        settingsVisualVersionState = settingsVisualVersionState,
                        shelfTransitionRunningState = shelfTransitionRunningState,
                        settingsTransitionRunningState = settingsTransitionRunningState,
                        isRecentRowInteractingState = isRecentRowInteractingState,
                        tabEpochProviderRef = tabEpochProviderRef,
                        isThemeRevealingState = isThemeRevealingState,
                        showAddBookMenuState = showAddBookMenuState,
                        addPopoverPresentingState = addPopoverPresentingState,
                        showCreateShelfFromDockState = showCreateShelfFromDockState,
                        showStatsDetailState = showStatsDetailState,
                        showImportPageState = showImportPageState,
                        launchedFromSeriesSheetState = launchedFromSeriesSheetState,
                        retainedReaderBookIdState = retainedReaderBookIdState,
                        activeReaderBookIdState = activeReaderBookIdState,
                        shelfEnterBatchTokenState = shelfEnterBatchTokenState,
                        shelfSelectionModeState = shelfSelectionModeState,
                        shelfBatchAllSelectedState = shelfBatchAllSelectedState,
                        shelfBatchHasSelectionState = shelfBatchHasSelectionState,
                        shelfBatchActionsState = shelfBatchActionsState,
                        shelfSeriesSheetOpenState = shelfSeriesSheetOpenState,
                        shelfSeriesSheetRenderedState = shelfSeriesSheetRenderedState,
                        shelfDismissSeriesRef = shelfDismissSeriesRef,
                        shelfBookBoundsResolverState = shelfBookBoundsResolverState,
                        shelfClosingAlphaResolverState = shelfClosingAlphaResolverState,
                        shelfClipBoundsResolverState = shelfClipBoundsResolverState,
                        settingsSubPageOpenState = settingsSubPageOpenState,
                        sharedFlowSecondsState = sharedFlowSecondsState,
                        homeTabBackdrop = homeTabBackdrop,
                        shelfTabBackdrop = shelfTabBackdrop,
                        tab1SuspendChromeBlurState = tab1SuspendChromeBlurState,
                        statsTabBackdrop = statsTabBackdrop,
                        settingsTabBackdrop = settingsTabBackdrop,
                        stableOpenBook = stableOpenBook,
                        stableToggleBrightness = stableToggleBrightness,
                        onPickBookFiles = onPickBookFiles,
                        onPickBookFolder = onPickBookFolder,
                        onPickFontFile = onPickFontFile,
                    )
                }
                }
                } // 闭合 rootBackdrop 容器，确保二级详情页在其之上且不共享 isInside 玻璃层序

                MainSubpagesAndDockLayer(
                    viewModel = viewModel,
                    style = style,
                    palette = palette,
                    isLight = isLight,
                    isPowerSave = isPowerSave,
                    needRootBackdrop = needRootBackdrop,
                    rootBackdrop = rootBackdrop,
                    activeDockBackdrop = activeDockBackdrop,
                    popoverHostState = popoverHostState,
                    shelves = shelves,
                    displayTabBooks = displayTabBooks,
                    displayTabDailyTotals = displayTabDailyTotals,
                    displayTabStats = displayTabStats,
                    importActivity = importActivity,
                    importInProgress = importInProgress,
                    importProgress = importProgress,
                    importJustCompleted = importJustCompleted,
                    errorMessage = errorMessage,
                    selectedTabState = selectedTabState,
                    showStatsDetailState = showStatsDetailState,
                    showImportPageState = showImportPageState,
                    shelfSelectionModeState = shelfSelectionModeState,
                    shelfBatchAllSelectedState = shelfBatchAllSelectedState,
                    shelfBatchHasSelectionState = shelfBatchHasSelectionState,
                    shelfBatchActionsState = shelfBatchActionsState,
                    shelfEnterBatchTokenState = shelfEnterBatchTokenState,
                    shelfSeriesSheetOpenState = shelfSeriesSheetOpenState,
                    shelfSeriesSheetRenderedState = shelfSeriesSheetRenderedState,
                    settingsSubPageOpenState = settingsSubPageOpenState,
                    activeReaderBookIdState = activeReaderBookIdState,
                    hideDockState = hideDockState,
                    dockOffscreenSettledState = dockOffscreenSettledState,
                    readerFullyOpaque = readerFullyOpaque,
                    showAddBookMenuState = showAddBookMenuState,
                    addPopoverPresentingState = addPopoverPresentingState,
                    addOrbVisibilityState = addOrbVisibilityState,
                    showCreateShelfFromDockState = showCreateShelfFromDockState,
                    addDockOrbBoundsState = addDockOrbBoundsState,
                    dockCenterIconCenterXPxState = dockCenterIconCenterXPxState,
                    stableOpenBook = stableOpenBook,
                    onPickBookFiles = onPickBookFiles,
                    onPickBookFolder = onPickBookFolder,
                )

                MainReaderHeroOverlay(
                    viewModel = viewModel,
                    style = style,
                    palette = palette,
                    isLight = isLight,
                    dynamicSeed = dynamicSeed,
                    rootDensity = rootDensity,
                    resolveRootSizePx = ::resolveRootSizePx,
                    displayedReaderBookState = displayedReaderBookState,
                    activeReaderBookIdState = activeReaderBookIdState,
                    retainedReaderBookIdState = retainedReaderBookIdState,
                    launchSourceRectState = launchSourceRectState,
                    launchedFromSeriesSheetState = launchedFromSeriesSheetState,
                    selectedTabState = selectedTabState,
                    showStatsDetailState = showStatsDetailState,
                    showImportPageState = showImportPageState,
                    shelfSeriesSheetOpenState = shelfSeriesSheetOpenState,
                    shelfDismissSeriesRef = shelfDismissSeriesRef,
                    shelfBookBoundsResolverState = shelfBookBoundsResolverState,
                    shelfClosingAlphaResolverState = shelfClosingAlphaResolverState,
                    shelfClipBoundsResolverState = shelfClipBoundsResolverState,
                    readerExpand = readerExpand,
                    readerContentReveal = readerContentReveal,
                    readerExpandSettledState = readerExpandSettledState,
                    onSaveImageToGallery = onSaveImageToGallery,
                )
            }
        }
        MainThemeCircularRevealOverlay(revealState = revealState)
        }
    }
    }
}
