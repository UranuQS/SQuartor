package com.squartor.reader

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberTransition
import com.squartor.reader.ui.components.PredictiveBackSubpageHost
import com.squartor.reader.ui.components.computeUnderlyingParallaxScrimAlpha
import com.squartor.reader.ui.components.computeUnderlyingParallaxTranslationX
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.DockContextualAction
import com.squartor.reader.ui.glass.LiquidNavigationDock
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalDirectBookLaunchTracker
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.screens.FolderImportSelectionModal
import com.squartor.reader.ui.screens.ShelfBatchActions
import com.squartor.reader.ui.state.FolderScanCandidate
import com.squartor.reader.ui.state.FolderScanPreviewState
import com.squartor.reader.ui.screens.ImportBooksScreen
import com.squartor.reader.ui.screens.StatsDetailScreen
import com.squartor.reader.ui.state.AppViewModel
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.max
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import com.squartor.reader.ui.glass.VitroPopoverHostState
import com.squartor.reader.ui.state.ImportActivity
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Process-level one-shot guard so cold app launch runs at most one silent background update check. */
private val hasAutoCheckedUpdatesThisProcess = AtomicBoolean(false)

internal fun computeHeroBottomDockRetreatSlide(depth: Float): Float {
    val d = depth.coerceIn(0f, 1f)
    if (d <= 0.002f) return 0f
    if (d >= 0.16f) return 1f
    val x = ((d - 0.002f) / 0.158f).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

internal fun computeHeroBottomDockRetreatAlpha(depth: Float): Float {
    val d = depth.coerceIn(0f, 1f)
    if (d <= 0.14f) return 1f
    if (d >= 0.18f) return 0f
    val x = ((d - 0.14f) / 0.04f).coerceIn(0f, 1f)
    return 1f - x * x * (3f - 2f * x)
}

internal fun computeHeroBottomDockRetreatDim(depth: Float, isLight: Boolean): Float {
    val d = depth.coerceIn(0f, 1f)
    if (d <= 0.002f) return 0f
    val x = ((d - 0.002f) / 0.158f).coerceIn(0f, 1f)
    val smooth = x * x * (3f - 2f * x)
    val peak = if (isLight) 0.10f else 0.24f
    return (smooth * peak).coerceIn(0f, 0.35f)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoxScope.MainSubpagesAndDockLayer(
    viewModel: AppViewModel,
    style: ReadingStyle,
    palette: AppPalette,
    isLight: Boolean,
    needRootBackdrop: Boolean,
    rootBackdrop: GlassBackdrop,
    activeDockBackdrop: GlassBackdrop?,
    popoverHostState: VitroPopoverHostState,
    sharedTopChromeHost: SharedTopChromeHost,
    shelves: List<String>,
    displayTabBooks: List<BookEntry>,
    displayTabDailyTotals: Map<String, Int>,
    displayTabStats: Map<String, Map<String, Int>>,
    importActivity: ImportActivity?,
    importInProgress: Boolean,
    importProgress: Float,
    importJustCompleted: Boolean,
    errorMessage: String?,
    selectedTabState: MutableIntState,
    showStatsDetailState: MutableState<Boolean>,
    showImportPageState: MutableState<Boolean>,
    shelfSelectionModeState: MutableState<Boolean>,
    shelfBatchAllSelectedState: State<Boolean>,
    shelfBatchHasSelectionState: State<Boolean>,
    shelfBatchSingleSelectedState: State<Boolean>,
    shelfBatchDeleteArmedState: State<Boolean>,
    shelfBatchActionsState: State<ShelfBatchActions?>,
    shelfEnterBatchTokenState: MutableIntState,
    shelfSeriesSheetOpenState: MutableState<Boolean>,
    shelfSeriesSheetRenderedState: MutableState<Boolean>,
    settingsSubPageOpenState: MutableState<Boolean>,
    activeReaderBookIdState: State<String?>,
    retainedReaderBookIdState: State<String?>,
    retiringHeroBookIdsState: State<List<String>> = remember { mutableStateOf(emptyList()) },
    hideDockState: State<Boolean>,
    dockOffscreenSettledState: MutableState<Boolean>,
    readerFullyOpaque: Boolean,
    showAddBookMenuState: MutableState<Boolean>,
    addPopoverPresentingState: MutableState<Boolean>,
    folderImportPresentingState: MutableState<Boolean> = remember { mutableStateOf(false) },
    addOrbVisibilityState: MutableFloatState,
    showCreateShelfFromDockState: MutableState<Boolean>,
    addDockOrbBoundsState: MutableState<Rect?>,
    dockCenterIconCenterXPxState: MutableFloatState,
    isTabPagerTransitioningState: State<Boolean>,
    settledTabState: State<Int> = selectedTabState,
    activeTransitionPreparingState: State<Boolean> = remember { mutableStateOf(false) },
    activeTransitionFromTabState: State<Int>,
    activeTransitionToTabState: State<Int>,
    activeTransitionProgress: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    stableOpenBook: (BookEntry) -> Unit,
    onPickBookFiles: () -> Unit,
    onPickBookFolder: () -> Unit,
    folderScanPreview: FolderScanPreviewState? = null,
    onConfirmFolderImport: (List<FolderScanCandidate>) -> Unit = {},
    renderTopChromeAndSubpages: Boolean = true,
    renderBottomDocksAndPopovers: Boolean = true,
    heroDockRetreatDepthProvider: (() -> Float)? = null,
    isHeroDockFreezeActiveProvider: (() -> Boolean)? = null,
    dockBackdropVersionProvider: (() -> Long)? = null,
    rootSubpageParallaxState: MutableFloatState = remember { mutableFloatStateOf(0f) },
) {
    if (renderTopChromeAndSubpages) {
    val lastStorageRefreshMsState = remember { mutableLongStateOf(0L) }

    // 1. 隔离顶栏与切页过渡订阅：高频切页时仅重绘极薄顶栏槽位，严禁整块 MainSubpagesAndDockLayer / Dock 重组；
    // 书架系列弹窗展开/收拢期间将底部静态顶栏一次性冻结为 Offscreen 纹理，省去 6 次/帧无效 Vitro 离屏切换。
    val seriesTopChromeFreezeLayer = rememberGraphicsLayer()
    val seriesTopChromeFreezeState = remember {
        object {
            var recorded = false
            var size = IntSize.Zero
            var light = false
            fun release() {
                if (recorded) {
                    recorded = false
                    size = IntSize.Zero
                    seriesTopChromeFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }
            }
        }
    }
    DisposableEffect(seriesTopChromeFreezeLayer) {
        onDispose { seriesTopChromeFreezeState.release() }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val pushP = rootSubpageParallaxState.floatValue.coerceIn(0f, 1f)
                translationX = computeUnderlyingParallaxTranslationX(
                    widthPx = size.width,
                    foregroundPresence = pushP,
                )
            }
            .drawWithContent {
                val shouldFreezeTopChrome = shelfSeriesSheetRenderedState.value &&
                    selectedTabState.intValue == 1 &&
                    !isTabPagerTransitioningState.value &&
                    !showStatsDetailState.value &&
                    !showImportPageState.value
                if (shouldFreezeTopChrome) {
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if (wPx > 0 && hPx > 0) {
                        val sz = IntSize(wPx, hPx)
                        if (!seriesTopChromeFreezeState.recorded ||
                            seriesTopChromeFreezeState.size != sz ||
                            seriesTopChromeFreezeState.light != isLight
                        ) {
                            seriesTopChromeFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            seriesTopChromeFreezeLayer.record(size = sz) {
                                this@drawWithContent.drawContent()
                            }
                            seriesTopChromeFreezeState.recorded = true
                            seriesTopChromeFreezeState.size = sz
                            seriesTopChromeFreezeState.light = isLight
                        }
                        drawLayer(seriesTopChromeFreezeLayer)
                        return@drawWithContent
                    }
                } else {
                    seriesTopChromeFreezeState.release()
                }
                drawContent()
                val pushP = rootSubpageParallaxState.floatValue.coerceIn(0f, 1f)
                val scrimA = computeUnderlyingParallaxScrimAlpha(
                    foregroundPresence = pushP,
                    isLight = isLight,
                )
                if (scrimA > 0.002f) {
                    drawRect(color = Color.Black.copy(alpha = scrimA))
                }
            },
    ) {
        MainSharedTopChromeSlot(
            sharedTopChromeHost = sharedTopChromeHost,
            selectedTabState = selectedTabState,
            palette = palette,
            showStatsDetailState = showStatsDetailState,
            showImportPageState = showImportPageState,
            settingsSubPageOpenState = settingsSubPageOpenState,
            readerFullyOpaque = readerFullyOpaque,
            isTabPagerTransitioningState = isTabPagerTransitioningState,
            activeTransitionFromTabState = activeTransitionFromTabState,
            activeTransitionToTabState = activeTransitionToTabState,
            activeTransitionProgress = activeTransitionProgress,
        )
    }

    // 2. 隔离书架系列合集弹窗槽位（仅在系列弹窗打开或退场渲染期挂载，0 <-> 1 切页零挂载/卸载开销）
    MainShelfSeriesModalSlot(
        sharedTopChromeHost = sharedTopChromeHost,
        shelfSeriesSheetOpenState = shelfSeriesSheetOpenState,
        shelfSeriesSheetRenderedState = shelfSeriesSheetRenderedState,
    )

    // 2.2 标注页一镜到底书卡展开浮层已提升至 MainAppShell（z=68f，高于统一模糊景深容器与底部 Dock (66f)、
    // 低于 Popover 宿主 (69f) 与阅读器 Hero (70f)），使底层标注墙与顶栏执行 1/4 分辨率 3 级高斯模糊 + 景深退后。

    // 2.5 在线漫画详情页槽位已提升至 MainAppShell（位于 MainHeroUnifiedBlurFreezeContainer 之上、MainReaderHeroOverlayHost 之下），
    // 使打开/关闭在线漫画详情时底层页面与本地书籍一致执行 1/4 分辨率 3 级高斯模糊 + 景深退后缩放。

    // Tab 3 存储统计防抖刷新：避开 180ms 连点切页滑入中段触发磁盘 IO 与整页重组
    LaunchedEffect(viewModel) {
        snapshotFlow {
            selectedTabState.intValue == 3 && !isTabPagerTransitioningState.value
        }.collectLatest { settledOnSettings ->
            if (!settledOnSettings) return@collectLatest
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastStorageRefreshMsState.longValue < 5_000L) return@collectLatest
            delay(520L)
            if (selectedTabState.intValue == 3 && !isTabPagerTransitioningState.value) {
                lastStorageRefreshMsState.longValue = android.os.SystemClock.uptimeMillis()
                viewModel.refreshStorageStats()
            }
        }
    }

        val subpagePresenceSlots = remember { FloatArray(4) }
        val publishSubpageParallax: (Int, Float) -> Unit = remember(rootSubpageParallaxState) {
            { slot, presence ->
                val clamped = presence.coerceIn(0f, 1f)
                if (subpagePresenceSlots[slot] != clamped) {
                    subpagePresenceSlots[slot] = clamped
                    var peak = 0f
                    for (i in subpagePresenceSlots.indices) {
                        if (subpagePresenceSlots[i] > peak) peak = subpagePresenceSlots[i]
                    }
                    rootSubpageParallaxState.floatValue = peak
                }
            }
        }

        // 统计详情二级页（Android 16 预测性侧滑返回 + iOS -33% 底层视差 + 内部作用域化 detailBackdrop）
        PredictiveBackSubpageHost(
            visible = showStatsDetailState.value,
            isLight = isLight,
            onDismiss = { showStatsDetailState.value = false },
            onPresenceChanged = { p -> publishSubpageParallax(0, p) },
            enterDampingRatio = 0.86f,
            enterStiffness = 380f,
            exitStiffness = 420f,
        ) {
            val detailBackdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalVitroBackdrop provides if (!needRootBackdrop) null else detailBackdrop,
            ) {
                val liveTransientForStatsDetail = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
                    ?.recentTransientBooksState?.value.orEmpty()
                val statsDetailBooks = remember(displayTabBooks, liveTransientForStatsDetail) {
                    if (liveTransientForStatsDetail.isEmpty()) {
                        displayTabBooks
                    } else {
                        val shelfIds = displayTabBooks.mapTo(HashSet(displayTabBooks.size * 2)) { it.id }
                        val extra = liveTransientForStatsDetail.filter { it.id !in shelfIds }
                        if (extra.isEmpty()) displayTabBooks else displayTabBooks + extra
                    }
                }
                StatsDetailScreen(
                    books = statsDetailBooks,
                    dailyTotals = displayTabDailyTotals,
                    bookStats = displayTabStats,
                    palette = palette,
                    onBack = { showStatsDetailState.value = false },
                    onOpenBook = stableOpenBook,
                )
            }
        }

        // 最近阅读全屏页（无底部 Dock 栏，从 Tab 0 `[ • 最近阅读 › ]` 胶囊推入，支持预测性侧滑返回与 Hero 一镜到底开书）
        val recentFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
        val recentHiddenBeforeMillis by viewModel.recentHiddenBeforeMillis.collectAsState()
        val recentHiddenBookIds by viewModel.recentHiddenBookIds.collectAsState()
        val showRecentReadingPage = recentFlipHost?.showRecentReadingPageState?.value == true
        PredictiveBackSubpageHost(
            visible = showRecentReadingPage,
            backEnabled = showRecentReadingPage && activeReaderBookIdState.value == null,
            isLight = isLight,
            onDismiss = { recentFlipHost?.showRecentReadingPageState?.value = false },
            onPresenceChanged = { p -> publishSubpageParallax(1, p) },
            enterDampingRatio = 0.86f,
            enterStiffness = 380f,
            exitStiffness = 420f,
            modifier = Modifier.zIndex(28f),
        ) {
            val recentLaunchTracker = LocalBookLaunchTracker.current
            val liveTransientRecent = recentFlipHost?.recentTransientBooksState?.value.orEmpty()
            com.squartor.reader.ui.screens.RecentReadingFullScreenPage(
                shelfBooks = displayTabBooks,
                recentTransientBooks = liveTransientRecent,
                bookStats = displayTabStats,
                palette = palette,
                onBack = { recentFlipHost?.showRecentReadingPageState?.value = false },
                onOpenBook = { book, coverBounds, slotKind ->
                    if (recentLaunchTracker != null) {
                        recentLaunchTracker(book, coverBounds, slotKind)
                    } else {
                        stableOpenBook(book)
                    }
                },
                onRemoveTransientRecent = { bookId ->
                    viewModel.removeRecentTransientBook(bookId)
                },
                onClearTransientRecent = {
                    viewModel.clearRecentTransientBooks()
                },
                onRemoveRecentBooks = { bookIds ->
                    viewModel.removeRecentReadingBooks(bookIds)
                },
                recentHiddenBeforeMillis = recentHiddenBeforeMillis,
                recentHiddenBookIds = recentHiddenBookIds,
                activeReaderBookId = activeReaderBookIdState.value,
                retainedReaderBookId = retainedReaderBookIdState.value,
                retiringHeroBookIds = retiringHeroBookIdsState.value,
                hasEarnedTimestampAdvance = { bookId, baselineMillis ->
                    viewModel.hasEarnedRecentTimestampAdvance(bookId, baselineMillis)
                },
                onCommitPendingReorder = {
                    viewModel.flushPendingBookProgress(bookId = null)
                },
                onPersistListView = { listMode ->
                    val cur = viewModel.style.value
                    if (cur.recentReadingListView != listMode) {
                        viewModel.updateStyle(cur.copy(recentReadingListView = listMode))
                    }
                },
            )
        }

        // 追更更新全屏页（从 Tab 0 `[ • N 项更新 › ]` / `[ 追更 › ]` 胶囊推入；漫画与轻小说扩展全关时零后台检查）
        val comicExtensionEnabledForUpdates = recentFlipHost?.onlineComicEnabledState?.value == true
        val novelExtensionEnabledForUpdates = recentFlipHost?.onlineNovelEnabledState?.value == true
        val anyOnlineExtensionEnabledForUpdates = comicExtensionEnabledForUpdates || novelExtensionEnabledForUpdates
        val showComicUpdatesPage = anyOnlineExtensionEnabledForUpdates &&
            recentFlipHost.showComicUpdatesPageState.value
        val updatesContext = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(
            displayTabBooks,
            recentFlipHost,
            comicExtensionEnabledForUpdates,
            novelExtensionEnabledForUpdates,
        ) {
            if (recentFlipHost != null) {
                if (!anyOnlineExtensionEnabledForUpdates) {
                    recentFlipHost.comicUpdatesCountState.intValue = 0
                } else {
                    recentFlipHost.comicUpdatesCountState.intValue =
                        com.squartor.reader.ui.screens.OnlineComicUpdateStore.countPendingUpdates(
                            context = updatesContext,
                            shelfBooks = displayTabBooks,
                            comicEnabled = comicExtensionEnabledForUpdates,
                            novelEnabled = novelExtensionEnabledForUpdates,
                        )
                }
            }
        }
        val hasCollectibleOnlineForUpdates = remember(
            displayTabBooks,
            comicExtensionEnabledForUpdates,
            novelExtensionEnabledForUpdates,
        ) {
            displayTabBooks.any { book ->
                (comicExtensionEnabledForUpdates &&
                    book.format == com.squartor.reader.model.BookFormat.webComic &&
                    book.remoteComicMeta != null) ||
                    (novelExtensionEnabledForUpdates &&
                        book.format == com.squartor.reader.model.BookFormat.webNovel &&
                        book.remoteNovelMeta != null)
            }
        }
        val latestDisplayBooksForAutoCheck by rememberUpdatedState(displayTabBooks)
        val latestComicEnabledForAutoCheck by rememberUpdatedState(comicExtensionEnabledForUpdates)
        val latestNovelEnabledForAutoCheck by rememberUpdatedState(novelExtensionEnabledForUpdates)
        val autoCheckUpdatesEnabled = style.autoCheckUpdatesOnStartup
        LaunchedEffect(
            recentFlipHost,
            anyOnlineExtensionEnabledForUpdates,
            hasCollectibleOnlineForUpdates,
            autoCheckUpdatesEnabled,
        ) {
            if (recentFlipHost == null ||
                !autoCheckUpdatesEnabled ||
                !anyOnlineExtensionEnabledForUpdates ||
                !hasCollectibleOnlineForUpdates ||
                hasAutoCheckedUpdatesThisProcess.get()
            ) {
                return@LaunchedEffect
            }
            // Defer QuickJS + network auto-update polling well past cold-start interaction
            // so the user's first taps never contend with QuickJS VM init and bulk JSON updates!
            delay(5_500L)
            if (activeReaderBookIdState.value != null ||
                recentFlipHost.detailPageOverlayContentState.value != null ||
                recentFlipHost.standaloneDetailLaunchState.value != null
            ) {
                kotlinx.coroutines.delay(2_500L)
            }
            val cEnabled = latestComicEnabledForAutoCheck
            val nEnabled = latestNovelEnabledForAutoCheck
            val snapshotBooks = latestDisplayBooksForAutoCheck
            if ((!cEnabled && !nEnabled) || snapshotBooks.isEmpty()) return@LaunchedEffect
            if (!hasAutoCheckedUpdatesThisProcess.compareAndSet(false, true)) return@LaunchedEffect
            withContext(Dispatchers.IO) {
                com.squartor.reader.ui.screens.OnlineComicUpdateStore.refreshCollectedUpdates(
                    context = updatesContext,
                    shelfBooks = snapshotBooks,
                    comicEnabled = cEnabled,
                    novelEnabled = nEnabled,
                    onComicDetailsFetched = recentFlipHost.onSyncLoadedComicDetails,
                    onNovelDetailsFetched = recentFlipHost.onSyncLoadedNovelDetails,
                    onProgress = { _, _, _ ->
                        val count = com.squartor.reader.ui.screens.OnlineComicUpdateStore.countPendingUpdates(
                            context = updatesContext,
                            shelfBooks = latestDisplayBooksForAutoCheck,
                            comicEnabled = latestComicEnabledForAutoCheck,
                            novelEnabled = latestNovelEnabledForAutoCheck,
                        )
                        withContext(Dispatchers.Main.immediate) {
                            recentFlipHost.comicUpdatesCountState.intValue = count
                        }
                    },
                )
            }
            recentFlipHost.comicUpdatesCountState.intValue =
                com.squartor.reader.ui.screens.OnlineComicUpdateStore.countPendingUpdates(
                    context = updatesContext,
                    shelfBooks = latestDisplayBooksForAutoCheck,
                    comicEnabled = latestComicEnabledForAutoCheck,
                    novelEnabled = latestNovelEnabledForAutoCheck,
                )
        }
        PredictiveBackSubpageHost(
            visible = showComicUpdatesPage,
            backEnabled = showComicUpdatesPage && activeReaderBookIdState.value == null,
            isLight = isLight,
            onDismiss = { recentFlipHost?.showComicUpdatesPageState?.value = false },
            onPresenceChanged = { p -> publishSubpageParallax(2, p) },
            enterDampingRatio = 0.86f,
            enterStiffness = 380f,
            exitStiffness = 420f,
            modifier = Modifier.zIndex(28f),
        ) {
            if (recentFlipHost != null) {
                com.squartor.reader.ui.screens.OnlineComicUpdatesFullScreenPage(
                    shelfBooks = displayTabBooks,
                    palette = palette,
                    flipHost = recentFlipHost,
                    hasEarnedTimestampAdvance = { bookId, baselineMillis ->
                        viewModel.hasEarnedRecentTimestampAdvance(bookId, baselineMillis)
                    },
                    onBack = { recentFlipHost.showComicUpdatesPageState.value = false },
                )
            }
        }

        // 添加书籍二级页（全屏 iOS 27 液态玻璃导入工作台，Android 16 预测性侧滑返回 + -33% 视差）
        PredictiveBackSubpageHost(
            visible = showImportPageState.value,
            isLight = isLight,
            onDismiss = { showImportPageState.value = false },
            onPresenceChanged = { p -> publishSubpageParallax(3, p) },
            enterDampingRatio = 0.88f,
            enterStiffness = 400f,
            exitStiffness = 440f,
            modifier = Modifier.zIndex(28f),
        ) {
            ImportBooksScreen(
                palette = palette,
                totalBooks = displayTabBooks.size,
                shelfCount = shelves.size,
                importActivity = importActivity,
                onPickFiles = onPickBookFiles,
                onPickFolder = onPickBookFolder,
                onAddShelf = viewModel::addShelf,
                onGoToShelf = {
                    showImportPageState.value = false
                    selectedTabState.intValue = 1
                },
                onBack = { showImportPageState.value = false },
            )
        }
    }

    if (!renderBottomDocksAndPopovers) return

    val createShelfDockVisibleState = remember { MutableTransitionState(false) }
    createShelfDockVisibleState.targetState = showCreateShelfFromDockState.value
    val createShelfDockRendered = createShelfDockVisibleState.currentState || createShelfDockVisibleState.targetState
    val folderImportOrbVisibilityState = remember { mutableFloatStateOf(1f) }
    // 将 VitroGlassPopoverMenu 的原始回调与 Dock 实际隐藏状态解耦：
    // VSync N 的 SideEffect 仅写入 raw 状态并向 popoverHostState 注册条目；
    // LaunchedEffect(addMenuTargetVisible) 在 VSync N 绘制完成后、VSync N+1 重组前原子提交给 Dock，
    // 确保 LiquidNavigationDock 卸载 Glass.Identity 与 VitroPopoverOverlayHost 挂载 `+` 图标发生在同一帧，
    // 彻底消除点击 `+` 球第 1 帧出现 1 帧空黑圆闪烁！
    val addPopoverRawPresentingState = remember { mutableStateOf(false) }
    val addPopoverRawOrbVisState = remember { mutableFloatStateOf(1f) }

    // 底部 Vitro 0.1.0 液态玻璃 Dock + 全页面统一的「添加书籍」悬浮弹出菜单
    val navBarBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val dockBottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(navBarBottom)
    val isShelfBatchDockActive by remember {
        derivedStateOf {
            selectedTabState.intValue == 1 &&
                shelfSelectionModeState.value &&
                !showStatsDetailState.value &&
                !showImportPageState.value &&
                activeReaderBookIdState.value == null
        }
    }
    val isAnnotBatchDockActive by remember(sharedTopChromeHost) {
        derivedStateOf {
            selectedTabState.intValue == 2 &&
                sharedTopChromeHost.tab2AnnotIsSelectionMode &&
                !showStatsDetailState.value &&
                !showImportPageState.value &&
                activeReaderBookIdState.value == null
        }
    }
    val isAnyBatchDockActive = isShelfBatchDockActive || isAnnotBatchDockActive
    LaunchedEffect(hideDockState.value, isAnyBatchDockActive) {
        if (hideDockState.value || isAnyBatchDockActive) {
            showAddBookMenuState.value = false
        }
    }
    val dockContextualAction = remember {
        DockContextualAction(
            icon = SquartorIcons.Add,
            contentDescription = "添加书籍",
            onClick = {
                // On Tab 0 (在读), LiquidDockActionOrb morphs into Search magnifying glass and flips to Online Comic Search;
                // On Tab 2 (统计), LiquidDockActionOrb morphs into `⇄` and flips to Annotations Wall.
                if (selectedTabState.intValue != 0 && selectedTabState.intValue != 2) {
                    showAddBookMenuState.value = !showAddBookMenuState.value
                }
            },
            onAnchorBoundsChanged = { rect -> addDockOrbBoundsState.value = rect },
            hideOrb = false,
            hideOrbProvider = {
                if (selectedTabState.intValue == 0 || selectedTabState.intValue == 2) {
                    false
                } else {
                    (addPopoverPresentingState.value && addOrbVisibilityState.floatValue < 0.99f) ||
                        (folderImportPresentingState.value && folderImportOrbVisibilityState.floatValue < 0.99f)
                }
            },
            orbVisibilityProvider = {
                if (selectedTabState.intValue == 0 || selectedTabState.intValue == 2) {
                    1f
                } else {
                    // Keep underlying Dock `+` orb strictly hidden (0f) while the `+` popover glass pane
                    // is still rendering/closing so dockCaptureLayer NEVER captures a white `+` icon into
                    // addMenuCompositeBackdrop (whose 26dp bevel refraction would otherwise project 4 white
                    // dots onto the top/bottom/left/right border of the closing `+` orb!).
                    val addVis = if (addPopoverPresentingState.value && addOrbVisibilityState.floatValue < 0.99f) 0f else 1f
                    val folderVis = if (folderImportPresentingState.value && folderImportOrbVisibilityState.floatValue < 0.99f) 0f else 1f
                    minOf(addVis, folderVis)
                }
            },
        )
    }
    val onDockTabSelected = remember {
        { next: Int ->
            showStatsDetailState.value = false
            showImportPageState.value = false
            showAddBookMenuState.value = false
            shelfSelectionModeState.value = false
            sharedTopChromeHost.tab2AnnotOnExitSelection?.invoke()
            sharedTopChromeHost.tab2AnnotIsSelectionMode = false
            shelfSeriesSheetOpenState.value = false
            shelfSeriesSheetRenderedState.value = false
            settingsSubPageOpenState.value = false
            selectedTabState.intValue = next
        }
    }
    val latestDockPickBookFiles by rememberUpdatedState(onPickBookFiles)
    val latestDockPickBookFolder by rememberUpdatedState(onPickBookFolder)
    val addMenuPopoverItems = remember {
        listOf(
            VitroGlassPopoverItem(
                label = "导入书籍",
                icon = SquartorIcons.LibraryAdd,
                subItems = listOf(
                    VitroGlassPopoverItem(
                        label = "导入文件",
                        icon = SquartorIcons.UploadFile,
                        closeParentOnClick = true,
                        onClick = { latestDockPickBookFiles() },
                    ),
                    VitroGlassPopoverItem(
                        label = "扫描文件夹",
                        icon = SquartorIcons.CreateNewFolder,
                        closeParentOnClick = true,
                        onClick = { latestDockPickBookFolder() },
                    ),
                ),
            ),
            VitroGlassPopoverItem(
                label = "批量选择",
                icon = SquartorIcons.SelectAll,
                onClick = {
                    showStatsDetailState.value = false
                    showImportPageState.value = false
                    settingsSubPageOpenState.value = false
                    shelfSeriesSheetOpenState.value = false
                    shelfSeriesSheetRenderedState.value = false
                    selectedTabState.intValue = 1
                    shelfEnterBatchTokenState.intValue++
                },
            ),
        )
    }
    val addMenuTargetVisible = showAddBookMenuState.value && !hideDockState.value && !isAnyBatchDockActive

    val docksRetreatedOffscreenState = remember(heroDockRetreatDepthProvider) {
        derivedStateOf { (heroDockRetreatDepthProvider?.invoke() ?: 0f) >= 0.19f }
    }
    // Single-shot Offscreen transit snapshot strictly during Hero open/close (released to Auto at rest,
    // 0 idle VRAM): captures the resting Big Dock + Mini-Dock at `translationY = 0` over the already-frozen
    // `rootBackdrop` / `rootPreBlur` (with resting Row-4 covers intact), eliminating BOTH 0%-blur Vitro
    // coordinate drift/smear AND black-hole flashes while applying smooth depth-matched dimming during transit!
    val subpageMiniDockHost = com.squartor.reader.ui.screens.LocalSubpageBottomMiniDockHost.current
    val dockHeroTransitLayer = rememberGraphicsLayer()
    val dockHeroTransitState = remember {
        object {
            var recorded = false
            var size = IntSize.Zero
            var light = false
            var tab = -1
            var lastGain = 1f
            var lastBackdropVersion = Long.MIN_VALUE
            var lastSubpageDockKeysHash = 0
            fun release() {
                if (recorded) {
                    recorded = false
                    size = IntSize.Zero
                    lastGain = 1f
                    lastBackdropVersion = Long.MIN_VALUE
                    lastSubpageDockKeysHash = 0
                    dockHeroTransitLayer.colorFilter = null
                    dockHeroTransitLayer.alpha = 1f
                    dockHeroTransitLayer.translationY = 0f
                    dockHeroTransitLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }
            }
        }
    }
    DisposableEffect(dockHeroTransitLayer) {
        onDispose { dockHeroTransitState.release() }
    }
    // 物理前置底部 Dock 浮层（zIndex = 66f）：严格高于在线详情页 (65f)、低于 Popover (69f) 与阅读器 (70f)，
    // 详情页 / 阅读器展开与归位期间由单层 Offscreen GPU 纹理顺势下滑/回场并同步景深压暗，零黑洞闪跳、零玻璃漂移、零层级突跳！
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(66f)
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                if (docksRetreatedOffscreenState.value) {
                    layout(0, 0) {
                        placeable.place(-10000, -10000)
                    }
                } else {
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, 0)
                    }
                }
            },
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                val depth = heroDockRetreatDepthProvider?.invoke() ?: 0f
                val heroFreeze = isHeroDockFreezeActiveProvider?.invoke() ?: (depth > 0.002f)
                val useTransitLayer = !isTabPagerTransitioningState.value &&
                    (heroFreeze || depth > 0.002f)
                if (!useTransitLayer) {
                    dockHeroTransitState.release()
                    drawContent()
                    return@drawWithContent
                }
                val wPx = size.width.roundToInt()
                val hPx = size.height.roundToInt()
                if (wPx <= 0 || hPx <= 0) {
                    drawContent()
                    return@drawWithContent
                }
                val sz = IntSize(wPx, hPx)
                val curTab = selectedTabState.intValue
                val curBackdropVer = dockBackdropVersionProvider?.invoke() ?: 0L
                var curSubpageDockKeysHash = 0
                val subpageEntries = subpageMiniDockHost?.entries
                if (subpageEntries != null) {
                    for (i in subpageEntries.indices) {
                        curSubpageDockKeysHash = curSubpageDockKeysHash * 31 + subpageEntries[i].key.hashCode()
                    }
                }
                if (!dockHeroTransitState.recorded ||
                    dockHeroTransitState.size != sz ||
                    dockHeroTransitState.light != isLight ||
                    dockHeroTransitState.tab != curTab ||
                    dockHeroTransitState.lastBackdropVersion != curBackdropVer ||
                    dockHeroTransitState.lastSubpageDockKeysHash != curSubpageDockKeysHash
                ) {
                    dockHeroTransitLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                    dockHeroTransitLayer.colorFilter = null
                    dockHeroTransitLayer.alpha = 1f
                    dockHeroTransitLayer.translationY = 0f
                    dockHeroTransitLayer.record(size = sz) {
                        this@drawWithContent.drawContent()
                    }
                    dockHeroTransitState.recorded = true
                    dockHeroTransitState.size = sz
                    dockHeroTransitState.light = isLight
                    dockHeroTransitState.tab = curTab
                    dockHeroTransitState.lastGain = 1f
                    dockHeroTransitState.lastBackdropVersion = curBackdropVer
                    dockHeroTransitState.lastSubpageDockKeysHash = curSubpageDockKeysHash
                }
                val slideT = computeHeroBottomDockRetreatSlide(depth)
                val fadeA = computeHeroBottomDockRetreatAlpha(depth)
                val dimFrac = computeHeroBottomDockRetreatDim(depth, isLight)
                val gain = (1f - dimFrac).coerceIn(0.65f, 1f)
                if (kotlin.math.abs(gain - dockHeroTransitState.lastGain) > 0.002f) {
                    dockHeroTransitLayer.colorFilter = if (gain >= 0.998f) {
                        null
                    } else {
                        androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                            androidx.compose.ui.graphics.ColorMatrix().apply {
                                setToScale(gain, gain, gain, 1f)
                            },
                        )
                    }
                    dockHeroTransitState.lastGain = gain
                }
                dockHeroTransitLayer.alpha = fadeA
                dockHeroTransitLayer.translationY = 176.dp.toPx() * slideT
                drawLayer(dockHeroTransitLayer)
            },
    ) {
    val sharedChevronHost = com.squartor.reader.ui.screens.LocalSharedPagerChevronHost.current
    if (sharedChevronHost != null) {
        SharedPagerChevronOverlay(
            sharedChevronHost = sharedChevronHost,
            selectedTabState = selectedTabState,
            hideDockState = hideDockState,
            isShelfBatchDockActive = isShelfBatchDockActive,
            showAddBookMenuState = showAddBookMenuState,
            shelfSeriesSheetOpenState = shelfSeriesSheetOpenState,
            shelfSeriesSheetRenderedState = shelfSeriesSheetRenderedState,
            dockCenterIconCenterXPxState = dockCenterIconCenterXPxState,
            palette = palette,
            dockBottom = dockBottom,
        )
    }

    // 子页（最近阅读 / 追更更新）真实提升至 z=66f 的底部悬浮小 Dock 宿主层：
    // 严格位于 heroUnifiedSharpLayer 之外，与发现页 / 书架 / 统计页共享同一套 dockHeroTransitLayer 退场与返场！
    if (subpageMiniDockHost != null) {
        com.squartor.reader.ui.screens.SubpageBottomMiniDockHostOverlay(
            host = subpageMiniDockHost,
        )
    }

    // 全站统一底部悬浮小 Dock（发现页 / 书架 / 统计海报墙 / 标注墙）：严格置于 LiquidNavigationDock 正后方 Z 轴，
    // 单一常驻 AGSL 液态玻璃壳（与主 Dock 材质/冷灰字色 1:1 统一），跨 Tab 与 3D 翻转连续形变，无小 Dock 页平滑沉入主 Dock 背后。
    MainStatsMiniDockSlot(
        sharedTopChromeHost = sharedTopChromeHost,
        selectedTabState = settledTabState,
        isTabPagerTransitioningState = isTabPagerTransitioningState,
        activeTransitionPreparingState = activeTransitionPreparingState,
        activeTransitionFromTabState = activeTransitionFromTabState,
        activeTransitionToTabState = activeTransitionToTabState,
        activeTransitionProgress = activeTransitionProgress,
        isShelfBatchDockActive = isShelfBatchDockActive,
        hideDockState = hideDockState,
        showStatsDetailState = showStatsDetailState,
        showImportPageState = showImportPageState,
        readerFullyOpaque = readerFullyOpaque,
        style = style,
        fallbackPalette = palette,
        backdrop = activeDockBackdrop,
        dockBottom = dockBottom,
    )

    // 隔离底部 Dock 自适应色温订阅：避免 selectedTabState 每次切页导致 600 行 MainSubpagesAndDockLayer 根部全量重组！
    MainBottomNavigationDockSlot(
        selectedTabState = selectedTabState,
        palette = palette,
        isShelfBatchDockActive = isShelfBatchDockActive,
        isAnnotBatchDockActive = isAnnotBatchDockActive,
        sharedTopChromeHost = sharedTopChromeHost,
        hideDockState = hideDockState,
        onSelected = onDockTabSelected,
        contextualAction = dockContextualAction,
        dockOffscreenSettledState = dockOffscreenSettledState,
        activeDockBackdrop = activeDockBackdrop,
        shelfBatchAllSelectedState = shelfBatchAllSelectedState,
        shelfBatchHasSelectionState = shelfBatchHasSelectionState,
        shelfBatchSingleSelectedState = shelfBatchSingleSelectedState,
        shelfBatchDeleteArmedState = shelfBatchDeleteArmedState,
        shelfBatchActionsState = shelfBatchActionsState,
        importInProgress = importInProgress,
        importProgress = importProgress,
        importJustCompleted = importJustCompleted,
        readerFullyOpaque = readerFullyOpaque,
        dockCenterIconCenterXPxState = dockCenterIconCenterXPxState,
        dockBottom = dockBottom,
    )
    }
    }

    // 根级 Vitro Popover 叠加宿主：位于 .glassBackdrop(rootBackdrop) 容器之外，严格高于 Detail (65f) 与 Dock (66f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(69f),
    ) {
        VitroPopoverOverlayHost(
            hostState = popoverHostState,
            fallbackBackdrop = activeDockBackdrop,
        )
    }

    // 书架管理类窗内 Vitro 弹窗与底部面板（仅在弹窗实际打开或退出动画期内挂载，0 <-> 1 切页零挂载/卸载开销）
    MainShelfDialogsSlot(
        sharedTopChromeHost = sharedTopChromeHost,
    )

    // 全页面统一的「添加书籍」Vitro 弹性玻璃二级菜单（与书架右上角菜单同源，从 Dock `+` 球原子交接弹出，零 1 帧空圆）
    LaunchedEffect(addMenuTargetVisible) {
        if (addMenuTargetVisible) {
            snapshotFlow {
                addPopoverRawPresentingState.value && popoverHostState.entries.isNotEmpty()
            }.first { it }
            Snapshot.withMutableSnapshot {
                addPopoverPresentingState.value = true
                addOrbVisibilityState.floatValue = addPopoverRawOrbVisState.floatValue
            }
        }
    }
    val addOrbBatchMorphAnim = remember {
        Animatable(if (isAnyBatchDockActive) 1f else 0f)
    }
    LaunchedEffect(isAnyBatchDockActive) {
        val target = if (isAnyBatchDockActive) 1f else 0f
        if (kotlin.math.abs(addOrbBatchMorphAnim.value - target) > 0.001f) {
            addOrbBatchMorphAnim.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
            )
        }
    }
    val addMenuDensity = LocalDensity.current
    val effectiveAddMenuAnchorBounds = remember(addDockOrbBoundsState.value, isAnyBatchDockActive, addMenuDensity) {
        val base = addDockOrbBoundsState.value
        if (base != null && isAnyBatchDockActive) {
            val shrinkThresholdPx = with(addMenuDensity) { 48.dp.toPx() }
            if (base.width > shrinkThresholdPx) {
                val targetDiaPx = with(addMenuDensity) { 44.dp.toPx() }
                val shiftYPx = with(addMenuDensity) { ((62f - 44f) * 0.5f).dp.toPx() }
                val cx = base.right - targetDiaPx * 0.5f
                val cy = base.center.y + shiftYPx
                Rect(
                    left = cx - targetDiaPx * 0.5f,
                    top = cy - targetDiaPx * 0.5f,
                    right = cx + targetDiaPx * 0.5f,
                    bottom = cy + targetDiaPx * 0.5f,
                )
            } else {
                base
            }
        } else {
            base
        }
    }
    VitroGlassPopoverMenu(
        visible = addMenuTargetVisible,
        onDismiss = { showAddBookMenuState.value = false },
        anchorBoundsInRoot = effectiveAddMenuAnchorBounds,
        palette = palette,
        anchorContent = {
            val anchorTint = if (palette.isLight) palette.text else Color(0xFF9EA2B0)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = SquartorIcons.Add,
                    contentDescription = null,
                    tint = anchorTint,
                    modifier = Modifier
                        .size(23.dp)
                        .graphicsLayer {
                            val bt = addOrbBatchMorphAnim.value.coerceIn(0f, 1f)
                            val u = ((bt - 0.35f) / 0.30f).coerceIn(0f, 1f)
                            val smooth = u * u * (3f - 2f * u)
                            alpha = (1f - smooth).coerceIn(0f, 1f)
                            rotationZ = bt * 45f
                            val dip = (1f - 0.14f * kotlin.math.sin(bt * kotlin.math.PI).toFloat()) * (1f - 0.06f * bt)
                            scaleX = dip
                            scaleY = dip
                        },
                )
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = null,
                    tint = anchorTint,
                    modifier = Modifier
                        .size(23.dp)
                        .graphicsLayer {
                            val bt = addOrbBatchMorphAnim.value.coerceIn(0f, 1f)
                            val u = ((bt - 0.35f) / 0.30f).coerceIn(0f, 1f)
                            val smooth = u * u * (3f - 2f * u)
                            alpha = smooth.coerceIn(0f, 1f)
                            rotationZ = (bt - 1f) * 45f
                            val dip = (1f - 0.14f * kotlin.math.sin(bt * kotlin.math.PI).toFloat()) * (1f - 0.06f * bt)
                            scaleX = dip
                            scaleY = dip
                        },
                )
            }
        },
        anchorCornerDp = if (isAnyBatchDockActive) 22.dp else 29.dp,
        width = 218.dp,
        backdrop = activeDockBackdrop,
        onPresentingChanged = { presenting ->
            addPopoverRawPresentingState.value = presenting
            if (!presenting) {
                addPopoverPresentingState.value = false
                addOrbVisibilityState.floatValue = 1f
            }
        },
        onOrbVisibilityChanged = { vis ->
            addPopoverRawOrbVisState.floatValue = vis
            if (addPopoverPresentingState.value) {
                addOrbVisibilityState.floatValue = vis
            }
        },
        items = addMenuPopoverItems,
    )

    // 文件夹扫描导入：返回应用瞬间由 `+` 按钮形变展开的屏幕居中大号液态玻璃选书列表 (#3)
    FolderImportSelectionModal(
        previewState = folderScanPreview,
        existingBooks = displayTabBooks,
        anchorBoundsInRoot = addDockOrbBoundsState.value,
        palette = palette,
        style = style,
        backdrop = activeDockBackdrop ?: if (needRootBackdrop) rootBackdrop else null,
        onPresentingChanged = { folderImportPresentingState.value = it },
        onOrbVisibilityChanged = { folderImportOrbVisibilityState.floatValue = it },
        onDismiss = { viewModel.dismissFolderScanPreview() },
        onConfirmImport = onConfirmFolderImport,
    )

    if (createShelfDockRendered) {
        var dockShelfNameInput by remember { mutableStateOf("") }
        LaunchedEffect(showCreateShelfFromDockState.value) {
            if (showCreateShelfFromDockState.value) {
                dockShelfNameInput = ""
            }
        }
        BackHandler(enabled = showCreateShelfFromDockState.value) {
            showCreateShelfFromDockState.value = false
        }
        val createShelfDockTransition = rememberTransition(
            transitionState = createShelfDockVisibleState,
            label = "dockCreateShelfTransition",
        )
        val modalScaleProgress by createShelfDockTransition.animateFloat(
            transitionSpec = {
                if (targetState) {
                    spring(dampingRatio = 0.78f, stiffness = 440f)
                } else {
                    spring(dampingRatio = 0.96f, stiffness = 560f)
                }
            },
            label = "dockCreateShelfScale",
        ) { shown -> if (shown) 1f else 0f }
        val modalAlpha by createShelfDockTransition.animateFloat(
            transitionSpec = {
                tween(durationMillis = if (targetState) 180 else 140)
            },
            label = "dockCreateShelfAlpha",
        ) { shown -> if (shown) 1f else 0f }
        val accentOnGlass = if (isLight) {
            lerpColor(palette.accentText, Color.Black, 0.20f)
        } else {
            lerpColor(palette.accentText, Color.White, 0.12f)
        }
        val scrimInteraction = remember { MutableInteractionSource() }
        val cardInteraction = remember { MutableInteractionSource() }
        val fieldBgColor = if (isLight) {
            Color.Black.copy(alpha = 0.06f)
        } else {
            Color.White.copy(alpha = 0.09f)
        }
        val canConfirmCreate = dockShelfNameInput.trim().isNotEmpty()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(69.5f)
                .background(
                    Color.Black.copy(alpha = (if (isLight) 0.24f else 0.44f) * modalAlpha.coerceIn(0f, 1f)),
                )
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                ) {
                    showCreateShelfFromDockState.value = false
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .imePadding()
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val s = 0.86f + (1f - 0.86f) * modalScaleProgress
                        scaleX = s
                        scaleY = s
                        alpha = modalAlpha.coerceIn(0f, 1f)
                    }
                    .clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                    ) {}
                    .ios27GlassSurface(
                        shape = RoundedCornerShape(28.dp),
                        palette = palette,
                        style = style,
                        variant = Ios27GlassVariant.ReaderSheet,
                        backdrop = activeDockBackdrop ?: if (needRootBackdrop) rootBackdrop else null,
                        isInteractive = false,
                        showContrastBorder = false,
                    )
                    .padding(horizontal = 22.dp, vertical = 20.dp),
            ) {
                CompositionLocalProvider(
                    LocalVitroBackdrop provides null,
                    LocalGlassDarkTheme provides !isLight,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            text = "新建书架分组",
                            color = palette.text,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(fieldBgColor)
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                        ) {
                            if (dockShelfNameInput.isEmpty()) {
                                Text(
                                    text = "例如：轻小说、科幻、已完结",
                                    color = palette.muted.copy(alpha = 0.72f),
                                    fontSize = 14.5.sp,
                                )
                            }
                            BasicTextField(
                                value = dockShelfNameInput,
                                onValueChange = { dockShelfNameInput = it },
                                singleLine = true,
                                cursorBrush = SolidColor(accentOnGlass),
                                textStyle = TextStyle(
                                    color = palette.text,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(fieldBgColor)
                                    .clickable { showCreateShelfFromDockState.value = false }
                                    .padding(horizontal = 18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "取消",
                                    color = palette.text.copy(alpha = 0.82f),
                                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                                    maxLines = 1,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (canConfirmCreate) {
                                            palette.primary.copy(alpha = if (isLight) 0.92f else 0.88f)
                                        } else {
                                            palette.primary.copy(alpha = 0.28f)
                                        },
                                    )
                                    .clickable(enabled = canConfirmCreate) {
                                        val trimmed = dockShelfNameInput.trim()
                                        if (trimmed.isNotEmpty()) {
                                            viewModel.addShelf(trimmed)
                                            selectedTabState.intValue = 1
                                        }
                                        showCreateShelfFromDockState.value = false
                                    }
                                    .padding(horizontal = 20.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "创建",
                                    color = Color.White.copy(alpha = if (canConfirmCreate) 1f else 0.6f),
                                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 首次进入应用：询问是否开启「所有文件访问权限」（仅弹一次，平滑弹性过渡，支持直接跳过）
    val showAllFilesPrompt by viewModel.showAllFilesOnboardingPrompt.collectAsState()
    val isLoadingApp by viewModel.loading.collectAsState()
    val allFilesPromptVisible = showAllFilesPrompt && !isLoadingApp
    val allFilesPromptTransitionState = remember { MutableTransitionState(false) }
    allFilesPromptTransitionState.targetState = allFilesPromptVisible
    if (allFilesPromptTransitionState.currentState || allFilesPromptTransitionState.targetState) {
        val promptTransition = rememberTransition(allFilesPromptTransitionState, label = "allFilesPromptModal")
        val promptScale by promptTransition.animateFloat(
            transitionSpec = {
                if (targetState) {
                    spring(dampingRatio = 0.86f, stiffness = 460f)
                } else {
                    tween(durationMillis = 150, easing = FastOutSlowInEasing)
                }
            },
            label = "allFilesPromptScale",
        ) { shown -> if (shown) 1f else 0f }
        val promptAlpha by promptTransition.animateFloat(
            transitionSpec = {
                tween(durationMillis = if (targetState) 180 else 140)
            },
            label = "allFilesPromptAlpha",
        ) { shown -> if (shown) 1f else 0f }
        val scrimInteraction = remember { MutableInteractionSource() }
        val cardInteraction = remember { MutableInteractionSource() }
        val secondaryBtnBg = if (isLight) {
            Color.Black.copy(alpha = 0.06f)
        } else {
            Color.White.copy(alpha = 0.09f)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(69.8f)
                .background(
                    Color.Black.copy(alpha = (if (isLight) 0.24f else 0.46f) * promptAlpha.coerceIn(0f, 1f)),
                )
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                ) {
                    viewModel.dismissAllFilesOnboardingPrompt(openSettings = false)
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val s = 0.88f + (1f - 0.88f) * promptScale
                        scaleX = s
                        scaleY = s
                        alpha = promptAlpha.coerceIn(0f, 1f)
                    }
                    .clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                    ) {}
                    .ios27GlassSurface(
                        shape = RoundedCornerShape(28.dp),
                        palette = palette,
                        style = style,
                        variant = Ios27GlassVariant.ReaderSheet,
                        backdrop = activeDockBackdrop ?: if (needRootBackdrop) rootBackdrop else null,
                        isInteractive = false,
                        showContrastBorder = false,
                    )
                    .padding(horizontal = 22.dp, vertical = 20.dp),
            ) {
                CompositionLocalProvider(
                    LocalVitroBackdrop provides null,
                    LocalGlassDarkTheme provides !isLight,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "开启文件访问权限",
                            color = palette.text,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "可直接读取本地原书，文件移动或改名也能自动找回，不额外占用应用空间。",
                            color = palette.muted,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(secondaryBtnBg)
                                    .clickable {
                                        viewModel.dismissAllFilesOnboardingPrompt(openSettings = false)
                                    }
                                    .padding(horizontal = 18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "暂不开启",
                                    color = palette.text.copy(alpha = 0.82f),
                                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                                    maxLines = 1,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(palette.primary.copy(alpha = if (isLight) 0.92f else 0.88f))
                                    .clickable {
                                        viewModel.dismissAllFilesOnboardingPrompt(openSettings = true)
                                    }
                                    .padding(horizontal = 20.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "去开启",
                                    color = Color.White,
                                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 错误提示横幅
    errorMessage?.let { msg ->
        val topPad = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(start = 20.dp, end = 20.dp, top = topPad + 10.dp)
                .fillMaxWidth()
                .ios27GlassSurface(
                    shape = RoundedCornerShape(20.dp),
                    palette = palette,
                    style = style,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = activeDockBackdrop ?: if (needRootBackdrop) rootBackdrop else null,
                    tintOverride = Color(0xFFFF3B30).copy(alpha = 0.14f),
                    showContrastBorder = false,
                )
                .clickable { viewModel.clearError() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = SquartorIcons.ErrorOutline,
                contentDescription = null,
                tint = palette.accentText,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = msg,
                color = palette.text,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { viewModel.clearError() },
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = "关闭",
                    tint = palette.muted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
