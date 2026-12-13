package com.squartor.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import com.squartor.reader.model.AmbientGlowSource
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.DockContextualAction
import com.squartor.reader.ui.glass.LiquidNavigationDock
import com.squartor.reader.ui.glass.GeminiCornerToneState
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalAmbientGlowColors
import com.squartor.reader.ui.glass.LocalAmbientGlowColorsState
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalPagerTransitioning
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.drawGeminiCornerAmbientGlowTextures
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberAmbientFlowSeconds
import com.squartor.reader.ui.screens.FolderImportSelectionModal
import com.squartor.reader.ui.screens.ShelfBatchActions
import com.squartor.reader.ui.state.FolderScanCandidate
import com.squartor.reader.ui.state.FolderScanPreviewState
import com.squartor.reader.ui.screens.ImportBooksScreen
import com.squartor.reader.ui.screens.SettingsHeroTheme
import com.squartor.reader.ui.screens.StatsDetailScreen
import com.squartor.reader.ui.state.AppViewModel
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.abs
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoxScope.MainSubpagesAndDockLayer(
    viewModel: AppViewModel,
    style: ReadingStyle,
    palette: AppPalette,
    isLight: Boolean,
    isPowerSave: Boolean,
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
) {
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

        // 统计详情二级页（标准返回手势 + 内部作用域化 detailBackdrop）
        BackHandler(enabled = showStatsDetailState.value) {
            showStatsDetailState.value = false
        }
        AnimatedVisibility(
            visible = showStatsDetailState.value,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                initialOffsetX = { it },
            ),
            exit = slideOutHorizontally(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f),
                targetOffsetX = { it },
            ),
        ) {
            val detailBackdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalVitroBackdrop provides if (isPowerSave || !needRootBackdrop) null else detailBackdrop,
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

        // 最近阅读全屏页（无底部 Dock 栏，从 Tab 0 `[ • 最近阅读 › ]` 胶囊推入，支持 Hero 一镜到底开书）
        val recentFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
        val recentHiddenBeforeMillis by viewModel.recentHiddenBeforeMillis.collectAsState()
        val recentHiddenBookIds by viewModel.recentHiddenBookIds.collectAsState()
        val showRecentReadingPage = recentFlipHost?.showRecentReadingPageState?.value == true
        BackHandler(enabled = showRecentReadingPage && activeReaderBookIdState.value == null) {
            recentFlipHost?.showRecentReadingPageState?.value = false
        }
        AnimatedVisibility(
            visible = showRecentReadingPage,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                initialOffsetX = { it },
            ),
            exit = slideOutHorizontally(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f),
                targetOffsetX = { it },
            ),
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
                onOpenBook = { book, coverBounds ->
                    if (recentLaunchTracker != null) {
                        recentLaunchTracker(book, coverBounds, HeroLandingSlotKind.Other)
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
            recentFlipHost?.showComicUpdatesPageState?.value == true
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
        BackHandler(enabled = showComicUpdatesPage && activeReaderBookIdState.value == null) {
            recentFlipHost?.showComicUpdatesPageState?.value = false
        }
        AnimatedVisibility(
            visible = showComicUpdatesPage,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                initialOffsetX = { it },
            ),
            exit = slideOutHorizontally(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f),
                targetOffsetX = { it },
            ),
            modifier = Modifier.zIndex(28f),
        ) {
            if (recentFlipHost != null) {
                val updatesLaunchTracker = LocalBookLaunchTracker.current
                com.squartor.reader.ui.screens.OnlineComicUpdatesFullScreenPage(
                    shelfBooks = displayTabBooks,
                    palette = palette,
                    flipHost = recentFlipHost,
                    onBack = { recentFlipHost.showComicUpdatesPageState.value = false },
                    onOpenBook = { book, coverBounds ->
                        if (updatesLaunchTracker != null) {
                            updatesLaunchTracker(book, coverBounds, HeroLandingSlotKind.Other)
                        } else {
                            stableOpenBook(book)
                        }
                    },
                )
            }
        }

        // 添加书籍二级页（全屏 iOS 27 液态玻璃导入工作台，标准返回手势）
        BackHandler(enabled = showImportPageState.value) {
            showImportPageState.value = false
        }
        AnimatedVisibility(
            visible = showImportPageState.value,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 400f),
                initialOffsetX = { it },
            ),
            exit = slideOutHorizontally(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 440f),
                targetOffsetX = { it },
            ),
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
    LaunchedEffect(hideDockState.value, isShelfBatchDockActive) {
        if (hideDockState.value || isShelfBatchDockActive) {
            showAddBookMenuState.value = false
        }
    }
    val dockContextualAction = remember {
        DockContextualAction(
            icon = Icons.Rounded.Add,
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
                label = "选择书籍导入",
                icon = Icons.Rounded.LibraryAdd,
                subItems = listOf(
                    VitroGlassPopoverItem(
                        label = "多选电子书文件",
                        icon = Icons.Rounded.UploadFile,
                        closeParentOnClick = true,
                        onClick = { latestDockPickBookFiles() },
                    ),
                    VitroGlassPopoverItem(
                        label = "扫描导入文件夹",
                        icon = Icons.Rounded.CreateNewFolder,
                        closeParentOnClick = true,
                        onClick = { latestDockPickBookFolder() },
                    ),
                ),
            ),
            VitroGlassPopoverItem(
                label = "批量选择",
                icon = Icons.Rounded.SelectAll,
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

    // Capture the bottom Dock into a lightweight GraphicsLayer ONLY on legacy API < 33 / fallback Vitro paths
    // where SinglePassAgslPopoverGlass is unavailable; on API 33+ AGSL, Dock `+` shares activeDockBackdrop
    // directly for 1:1 circular orb optical parity and zero extra offscreen compositing overhead.
    val useCompositeAddBackdrop = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
        !com.squartor.reader.ui.glass.RenderPerfLabState.singlePassAgslGlass
    val addMenuTargetVisible = showAddBookMenuState.value && !hideDockState.value && !isShelfBatchDockActive
    val addMenuBackdropActive = useCompositeAddBackdrop &&
        (addMenuTargetVisible || addPopoverPresentingState.value || addPopoverRawPresentingState.value)
    val latestAddMenuBackdropActive by rememberUpdatedState(addMenuBackdropActive)
    val dockCaptureLayer = rememberGraphicsLayer()
    val dockOriginInRootRef = remember { arrayOf(Offset.Zero) }
    val dockCaptureValidRef = remember { booleanArrayOf(false) }
    val hostOriginInRootRef = remember { arrayOf(Offset.Zero) }
    val (addMenuCompositeLayer, addMenuCompositeBackdrop) = com.squartor.reader.ui.glass.rememberCompositeVitroBackdrop(
        enabled = activeDockBackdrop != null && !isPowerSave,
    )
    val rootLayerForPopover = remember(rootBackdrop, needRootBackdrop) {
        if (needRootBackdrop) extractVitroBackdropLayer(rootBackdrop) else null
    }
    // Keep dockCaptureLayer & addMenuCompositeLayer Offscreen strictly while the `+` orb popover is active
    // so L1/L2 popover Vitro panes sample ONE rasterized texture instead of nested-replaying rootBackdrop +
    // Dock Vitro shaders 2-4x/frame at 144Hz; reset immediately to Auto when dismissed (0 idle VRAM).
    SideEffect {
        val useOffscreen = addMenuBackdropActive && activeDockBackdrop != null && !isPowerSave
        val targetStrategy = if (useOffscreen) {
            LayerCompositingStrategy.Offscreen
        } else {
            LayerCompositingStrategy.Auto
        }
        if (dockCaptureLayer.compositingStrategy != targetStrategy) {
            dockCaptureLayer.compositingStrategy = targetStrategy
        }
        if (addMenuCompositeLayer.compositingStrategy != targetStrategy) {
            addMenuCompositeLayer.compositingStrategy = targetStrategy
        }
    }
    DisposableEffect(dockCaptureLayer, addMenuCompositeLayer) {
        onDispose {
            dockCaptureLayer.compositingStrategy = LayerCompositingStrategy.Auto
            addMenuCompositeLayer.compositingStrategy = LayerCompositingStrategy.Auto
        }
    }

    // 隔离底部 Dock 自适应色温订阅：避免 selectedTabState 每次切页导致 600 行 MainSubpagesAndDockLayer 根部全量重组！
    MainBottomNavigationDockSlot(
        selectedTabState = selectedTabState,
        palette = palette,
        isShelfBatchDockActive = isShelfBatchDockActive,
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
        dockCaptureLayer = dockCaptureLayer,
        captureDockForPopoverProvider = { latestAddMenuBackdropActive && activeDockBackdrop != null && !isPowerSave },
        dockOriginInRootRef = dockOriginInRootRef,
        dockCaptureValidRef = dockCaptureValidRef,
    )

    // 根级 Vitro Popover 叠加宿主：位于 .glassBackdrop(rootBackdrop) 容器之外，杜绝自引用模糊与文字被 pane 遮盖
    Box(
        modifier = Modifier
            .fillMaxSize()
            // 最近阅读全屏页使用 zIndex(28f)；悬浮宿主必须高于它，否则其原位形变菜单会被整页内容盖住。
            .zIndex(29f)
            .onGloballyPositioned { coords ->
                hostOriginInRootRef[0] = coords.positionInRoot()
            }
            .drawBehind {
                if (latestAddMenuBackdropActive &&
                    activeDockBackdrop != null &&
                    addMenuCompositeBackdrop != null &&
                    rootLayerForPopover != null
                ) {
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if (wPx > 1 && hPx > 1) {
                        val padPx = DOCK_CAPTURE_SHADOW_PAD_DP.roundToPx().toFloat()
                        val dockDx = dockOriginInRootRef[0].x - hostOriginInRootRef[0].x - padPx
                        val dockDy = dockOriginInRootRef[0].y - hostOriginInRootRef[0].y - padPx
                        addMenuCompositeLayer.record(size = IntSize(wPx, hPx)) {
                            drawLayer(rootLayerForPopover)
                            if (dockCaptureValidRef[0]) {
                                translate(left = dockDx, top = dockDy) {
                                    drawLayer(dockCaptureLayer)
                                }
                            }
                        }
                        com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                            from = activeDockBackdrop,
                            to = addMenuCompositeBackdrop,
                        )
                    }
                }
            },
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
    VitroGlassPopoverMenu(
        visible = addMenuTargetVisible,
        onDismiss = { showAddBookMenuState.value = false },
        anchorBoundsInRoot = addDockOrbBoundsState.value,
        palette = palette,
        anchorIcon = Icons.Rounded.Add,
        anchorIconSize = 23.dp,
        anchorIconTint = if (palette.isLight) palette.text else Color(0xFF9EA2B0),
        anchorCornerDp = 29.dp,
        width = 218.dp,
        backdrop = if (useCompositeAddBackdrop) (addMenuCompositeBackdrop ?: activeDockBackdrop) else activeDockBackdrop,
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
        val createShelfDockTransition = updateTransition(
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
                .zIndex(40f)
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
                        backdrop = if (needRootBackdrop) rootBackdrop else null,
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
        val promptTransition = updateTransition(allFilesPromptTransitionState, label = "allFilesPromptModal")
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
                .zIndex(45f)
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
                        backdrop = if (needRootBackdrop) rootBackdrop else null,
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
                    backdrop = if (needRootBackdrop) rootBackdrop else null,
                    tintOverride = Color(0xFFFF3B30).copy(alpha = 0.14f),
                    showContrastBorder = false,
                )
                .clickable { viewModel.clearError() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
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
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭",
                    tint = palette.muted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun BoxScope.MainSharedTopChromeSlot(
    sharedTopChromeHost: SharedTopChromeHost,
    selectedTabState: MutableIntState,
    palette: AppPalette,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    settingsSubPageOpenState: State<Boolean>,
    readerFullyOpaque: Boolean,
    isTabPagerTransitioningState: State<Boolean>,
    activeTransitionFromTabState: State<Int>,
    activeTransitionToTabState: State<Int>,
    activeTransitionProgress: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
) {
    val topBarTransitionProgressState = remember(activeTransitionProgress) {
        activeTransitionProgress.asState()
    }
    SharedTopChromeBar(
        host = sharedTopChromeHost,
        selectedTabState = selectedTabState,
        palette = palette,
        showStatsDetailState = showStatsDetailState,
        showImportPageState = showImportPageState,
        settingsSubPageOpenState = settingsSubPageOpenState,
        suspended = readerFullyOpaque,
        isTabPagerTransitioningState = isTabPagerTransitioningState,
        transitionFromTabState = activeTransitionFromTabState,
        transitionToTabState = activeTransitionToTabState,
        transitionProgressState = topBarTransitionProgressState,
    )
}

@Composable
private fun BoxScope.MainStatsMiniDockSlot(
    sharedTopChromeHost: SharedTopChromeHost,
    selectedTabState: State<Int>,
    isTabPagerTransitioningState: State<Boolean>,
    activeTransitionPreparingState: State<Boolean>,
    activeTransitionFromTabState: State<Int>,
    activeTransitionToTabState: State<Int>,
    activeTransitionProgress: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    isShelfBatchDockActive: Boolean,
    hideDockState: State<Boolean>,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    readerFullyOpaque: Boolean,
    style: ReadingStyle,
    fallbackPalette: AppPalette,
    backdrop: GlassBackdrop?,
    dockBottom: androidx.compose.ui.unit.Dp,
) {
    // Guard against the 1-2 frame `preparingState == true` window where `activeTransitionProgress`
    // still holds `1.0f` from the prior slide, completely eliminating destination-text flash on tab switch!
    val transitionProgressState = remember(activeTransitionProgress, activeTransitionPreparingState) {
        derivedStateOf {
            if (activeTransitionPreparingState.value) 0f else activeTransitionProgress.value.coerceIn(0f, 1f)
        }
    }
    // Reset scroll-hidden Main Dock whenever switching tabs, starting a tab transition, or entering batch mode.
    LaunchedEffect(
        selectedTabState.value,
        isTabPagerTransitioningState.value,
        isShelfBatchDockActive,
        hideDockState.value,
    ) {
        if (sharedTopChromeHost.mainDockScrollHidden) {
            sharedTopChromeHost.mainDockScrollHidden = false
        }
    }
    val lowerMiniDockOnScroll = sharedTopChromeHost.mainDockScrollHidden &&
        !isTabPagerTransitioningState.value &&
        !isShelfBatchDockActive &&
        (selectedTabState.value == 0 || selectedTabState.value == 1)
    com.squartor.reader.ui.screens.UnifiedFloatingBottomMiniDock(
        selectedTabState = selectedTabState,
        isTabPagerTransitioningState = isTabPagerTransitioningState,
        transitionFromTabState = activeTransitionFromTabState,
        transitionToTabState = activeTransitionToTabState,
        transitionProgressState = transitionProgressState,
        isShelfBatchDockActive = isShelfBatchDockActive,
        hideDockState = hideDockState,
        showStatsDetailState = showStatsDetailState,
        showImportPageState = showImportPageState,
        readerFullyOpaque = readerFullyOpaque,
        appPalette = fallbackPalette,
        style = style,
        backdrop = backdrop,
        dockBottom = dockBottom,
        lowerToMainDockBottom = lowerMiniDockOnScroll,
        discoveryVisible = sharedTopChromeHost.tab0MiniDockVisible,
        discoveryPage = sharedTopChromeHost.tab0MiniDockPage,
        discoveryMaxPage = sharedTopChromeHost.tab0MiniDockMaxPage,
        discoveryHasNext = sharedTopChromeHost.tab0MiniDockHasNext,
        discoveryLoading = sharedTopChromeHost.tab0MiniDockLoading,
        discoveryCategoryLabel = sharedTopChromeHost.tab0MiniDockCategoryLabel,
        discoveryCategoryActive = sharedTopChromeHost.tab0MiniDockCategoryActive,
        discoveryCategoryIsRanking = sharedTopChromeHost.tab0MiniDockCategoryIsRanking,
        discoveryLeftVisProvider = { sharedTopChromeHost.tab0MiniDockLeftVisProvider?.invoke() ?: 1f },
        discoveryCenterVisProvider = { sharedTopChromeHost.tab0MiniDockCenterVisProvider?.invoke() ?: 1f },
        onDiscoveryLeftPlaced = { rect -> sharedTopChromeHost.tab0MiniDockOnLeftPlaced?.invoke(rect) },
        onDiscoveryCenterPlaced = { rect -> sharedTopChromeHost.tab0MiniDockOnCenterPlaced?.invoke(rect) },
        onDiscoveryCategoryClick = { sharedTopChromeHost.tab0MiniDockOnCategoryClick?.invoke() },
        onDiscoveryPrevPage = { sharedTopChromeHost.tab0MiniDockOnPrevPage?.invoke() },
        onDiscoveryNextPage = { sharedTopChromeHost.tab0MiniDockOnNextPage?.invoke() },
        onDiscoveryPageJumpClick = { sharedTopChromeHost.tab0MiniDockOnPageJumpClick?.invoke() },
        shelfVisible = sharedTopChromeHost.tab1MiniDockVisible,
        shelfSelectedIndex = sharedTopChromeHost.tab1MiniDockSelectedIndex,
        onShelfSelectIndex = { idx -> sharedTopChromeHost.tab1MiniDockOnSelectIndex?.invoke(idx) },
        posterCameraFocused = sharedTopChromeHost.tab2CameraFocused,
        posterGranularity = sharedTopChromeHost.tab2Granularity,
        onPosterSelectGranularity = { next -> sharedTopChromeHost.tab2OnSelectGranularity?.invoke(next) },
        posterBotIsLightState = sharedTopChromeHost.tab2BotIsLightState,
        posterBotLuminanceState = sharedTopChromeHost.tab2BotLumState,
        annotVisible = sharedTopChromeHost.tab2AnnotMiniDockVisible,
        annotSelectedIndex = sharedTopChromeHost.tab2AnnotSelectedIndex,
        onAnnotSelectIndex = { idx -> sharedTopChromeHost.tab2AnnotOnSelectIndex?.invoke(idx) },
        modifier = Modifier.align(Alignment.BottomCenter),
    )
}

private val DOCK_CAPTURE_SHADOW_PAD_DP = 24.dp

@Composable
private fun BoxScope.MainBottomNavigationDockSlot(
    selectedTabState: MutableIntState,
    palette: AppPalette,
    isShelfBatchDockActive: Boolean,
    hideDockState: State<Boolean>,
    onSelected: (Int) -> Unit,
    contextualAction: DockContextualAction,
    dockOffscreenSettledState: MutableState<Boolean>,
    activeDockBackdrop: GlassBackdrop?,
    shelfBatchAllSelectedState: State<Boolean>,
    shelfBatchHasSelectionState: State<Boolean>,
    shelfBatchSingleSelectedState: State<Boolean>,
    shelfBatchDeleteArmedState: State<Boolean>,
    shelfBatchActionsState: State<ShelfBatchActions?>,
    importInProgress: Boolean,
    importProgress: Float,
    importJustCompleted: Boolean,
    readerFullyOpaque: Boolean,
    dockCenterIconCenterXPxState: MutableFloatState,
    dockBottom: androidx.compose.ui.unit.Dp,
    dockCaptureLayer: GraphicsLayer? = null,
    captureDockForPopoverProvider: () -> Boolean = { false },
    dockOriginInRootRef: Array<Offset>? = null,
    dockCaptureValidRef: BooleanArray? = null,
) {
    val statsAdaptiveChrome = com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost.current
    val adaptiveDockIsLightOverrideState = remember(statsAdaptiveChrome, isShelfBatchDockActive) {
        derivedStateOf {
            if (selectedTabState.intValue == 2 &&
                !isShelfBatchDockActive &&
                statsAdaptiveChrome?.wallFaceState?.value != com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            ) {
                statsAdaptiveChrome?.dockIsLightOverrideState?.value
            } else {
                null
            }
        }
    }
    val adaptiveDockLuminanceState = remember(statsAdaptiveChrome, isShelfBatchDockActive) {
        derivedStateOf {
            if (selectedTabState.intValue == 2 &&
                !isShelfBatchDockActive &&
                statsAdaptiveChrome?.wallFaceState?.value != com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            ) {
                statsAdaptiveChrome?.dockZoneLuminanceState?.floatValue ?: -1f
            } else {
                -1f
            }
        }
    }
    // Keep palette & contextualAction composition-stable across Tab 0/1/2 <-> Tab 3 so switching
    // to/from Settings triggers ZERO full-Dock recompositions; Settings accent tint & `+` orb hide
    // are resolved inside LiquidNavigationDock in draw-phase / snapshotFlow.
    val settingsHeroPrimary = SettingsHeroTheme.primary
    val settingsAccentPalette = remember(palette, settingsHeroPrimary) {
        palette.copy(
            primary = SettingsHeroTheme.accent(palette.isLight, settingsHeroPrimary),
            primarySoft = SettingsHeroTheme.dockSoft(palette.isLight, settingsHeroPrimary),
        )
    }
    val hideContextualActionOnSettingsTab = !importInProgress && !importJustCompleted
    val sharedTopChromeHostForDock = LocalSharedTopChromeHost.current
    val statsPureShowcaseActiveState = remember(statsAdaptiveChrome, selectedTabState, isShelfBatchDockActive) {
        derivedStateOf {
            !isShelfBatchDockActive &&
                selectedTabState.intValue == 2 &&
                statsAdaptiveChrome?.pureAllShowcaseModeState?.value == true
        }
    }
    val feedScrollDockHiddenState = remember(sharedTopChromeHostForDock, selectedTabState, isShelfBatchDockActive) {
        derivedStateOf {
            !isShelfBatchDockActive &&
                (selectedTabState.intValue == 0 || selectedTabState.intValue == 1) &&
                sharedTopChromeHostForDock?.mainDockScrollHidden == true
        }
    }
    // Invisible touch shield spanning the Dock band + bottom system-gesture inset (below LiquidNavigationDock
    // in Z-order) so upward home-gesture swipes or stray touches around Dock gaps/corners never pass through
    // to tap underlying books/posters on Home, Shelf, Stats, or Settings.
    // Stats `全部` and Discovery/Shelf scroll-hide lower the Mini-Dock into this exact band, so the shield
    // must be absent there or it would consume every Mini-Dock tap/drag while Main Dock is hidden.
    if (!hideDockState.value && !statsPureShowcaseActiveState.value && !feedScrollDockHiddenState.value) {
        Spacer(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(dockBottom + 62.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                },
        )
    }
    LiquidNavigationDock(
        selectedIndex = 0,
        selectedIndexState = selectedTabState,
        palette = palette,
        settingsAccentPalette = settingsAccentPalette,
        hideContextualActionOnSettingsTab = hideContextualActionOnSettingsTab,
        adaptivePhotoOverlayMode = false,
        adaptiveSurfaceIsLightOverride = null,
        adaptiveSurfaceOverrideState = adaptiveDockIsLightOverrideState,
        adaptiveLuminanceState = adaptiveDockLuminanceState,
        hidden = hideDockState.value,
        onSelected = onSelected,
        contextualAction = contextualAction,
        onOffscreenSettledChanged = { dockOffscreenSettledState.value = it },
        backdrop = activeDockBackdrop,
        batchMode = isShelfBatchDockActive,
        batchAllSelected = shelfBatchAllSelectedState.value,
        batchHasSelection = shelfBatchHasSelectionState.value,
        batchSingleSelected = shelfBatchSingleSelectedState.value,
        batchDeleteArmed = shelfBatchDeleteArmedState.value,
        onBatchSelectAll = { shelfBatchActionsState.value?.onSelectAll?.invoke() },
        onBatchMoveToShelf = { shelfBatchActionsState.value?.onMoveToShelf?.invoke() },
        onBatchEditSingleBook = { shelfBatchActionsState.value?.onEditSingleBook?.invoke() },
        onBatchMergeSeries = { shelfBatchActionsState.value?.onMergeSeries?.invoke() },
        onBatchDelete = { shelfBatchActionsState.value?.onDelete?.invoke() },
        onBatchExit = { shelfBatchActionsState.value?.onExit?.invoke() },
        importInProgress = importInProgress,
        importProgress = importProgress,
        importJustCompleted = importJustCompleted,
        unmountWhenOffscreen = false,
        // Keep Liquid Glass live throughout Dock hide/show slide transitions (UI_DESIGN_SPEC redline #1);
        // offscreen-settled draw skipping is already handled synchronously by `suppressOffscreenDraw`
        // inside LiquidNavigationDock, avoiding any 1-frame async LaunchedEffect opaque-fallback flash on wake-up.
        suspendGlassBlur = readerFullyOpaque,
        suspendBackgroundBlur = readerFullyOpaque,
        onCenterDestinationCenterXChanged = { cx ->
            if (abs(dockCenterIconCenterXPxState.floatValue - cx) > 0.25f) {
                dockCenterIconCenterXPxState.floatValue = cx
            }
        },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(start = 16.dp, end = 16.dp, bottom = dockBottom)
            .onGloballyPositioned { coords ->
                dockOriginInRootRef?.set(0, coords.positionInRoot())
            }
            .drawWithContent {
                if (dockCaptureLayer != null && captureDockForPopoverProvider()) {
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if (wPx > 1 && hPx > 1) {
                        // Pad the Offscreen FBO on all 4 sides so LiquidNavigationDock's 12-14dp
                        // PrebakedOuterShadow and press-swell never hard-clip to the tight Dock bounds.
                        val padPx = DOCK_CAPTURE_SHADOW_PAD_DP.roundToPx()
                        val padF = padPx.toFloat()
                        dockCaptureLayer.record(size = IntSize(wPx + padPx * 2, hPx + padPx * 2)) {
                            translate(left = padF, top = padF) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        dockCaptureValidRef?.set(0, true)
                        translate(left = -padF, top = -padF) {
                            drawLayer(dockCaptureLayer)
                        }
                        return@drawWithContent
                    }
                }
                dockCaptureValidRef?.set(0, false)
                drawContent()
            }
            .graphicsLayer(),
    )
}

@Composable
internal fun MainOnlineComicDetailSlot(
    homeSearchFlipHost: com.squartor.reader.ui.screens.HomeSearchFlipHost,
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    availableShelves: List<String>,
    selectedTabState: MutableIntState,
) {
    val content = homeSearchFlipHost.detailPageOverlayContentState.value
    // Root-level guard for system edge-back. The Detail content publishes its animated close
    // request here; keeping this handler in the always-mounted slot prevents the Activity from
    // finishing when the overlay content is hosted through a stored composable lambda.
    // Disabled while closing so edge-back is never swallowed during the retiring flight.
    BackHandler(enabled = content != null && homeSearchFlipHost.detailPageBackEnabledState.value) {
        homeSearchFlipHost.detailPageDismissRequestState.value?.invoke()
    }
    // Parallel retiring online comic flights render strictly below the active Detail page
    // (1:1 mirror of RetiringHeroFlightOverlayLayer below MainReaderHeroOverlay).
    com.squartor.reader.ui.screens.RetiringOnlineComicDetailOverlayLayer(
        retiringFlights = homeSearchFlipHost.retiringDetailFlights,
        liveRectResolver = { key -> homeSearchFlipHost.liveComicCoverRectResolver?.invoke(key) },
    )
    if (content != null) {
        // Rendered in tree order directly above MainHeroUnifiedBlurFreezeContainer and strictly
        // below MainReaderHeroOverlayHost (which uses default zIndex 0f), so opening a local book
        // Reader Hero always covers a closing online comic detail card cleanly.
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            content()
        }
    }
}

@Composable
internal fun MainReaderComicDetailOverlaySlot(
    homeSearchFlipHost: com.squartor.reader.ui.screens.HomeSearchFlipHost,
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    availableShelves: List<String>,
    selectedTabState: MutableIntState,
    onDismissReaderForTagSearch: () -> Unit,
) {
    val standaloneLaunch = homeSearchFlipHost.standaloneDetailLaunchState.value ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember(context) {
        com.squartor.reader.comic.VeneraSourceRepository.getInstance(context)
    }
    val novelRepo = remember(context) {
        com.squartor.reader.novel.LegadoSourceRepository.getInstance(context)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(88f),
    ) {
        com.squartor.reader.ui.screens.OnlineComicDetailFullScreenHost(
            launch = standaloneLaunch,
            isReaderOpen = false, // Detail sits ABOVE Reader, so its BackHandler intercepts Back -> shrinks back into Reader!
            flipHost = null,
            repo = repo,
            novelRepo = novelRepo,
            palette = palette,
            libraryBooks = libraryBooks,
            pendingChapterIndexByBookId = homeSearchFlipHost.pendingChapterIndexByBookIdState.value,
            availableShelves = availableShelves,
            onHeroSlotStateChanged = { hiddenKey, slotAlpha ->
                // Orb-to-page container transform owns the top-right Detail orb slot while airborne;
                // flipping true -> false at close-landing (p <= 0.045f) triggers UI_DESIGN_SPEC §4 recoil.
                homeSearchFlipHost.standaloneDetailHideOrbState.value = hiddenKey != null && slotAlpha < 0.5f
                homeSearchFlipHost.standaloneDetailHideCoverState.value = false
            },
            onOpenChapterInReader = { _, chIdx, _ ->
                homeSearchFlipHost.onJumpOpenReaderToChapter?.invoke(chIdx)
            },
            onOpenNovelChapterInReader = { _, chIdx, _ ->
                homeSearchFlipHost.onJumpOpenReaderToChapter?.invoke(chIdx)
            },
            onSaveShelves = { details, includeDefaultShelf, customShelfNames ->
                homeSearchFlipHost.onSaveComicShelves?.invoke(details, includeDefaultShelf, customShelfNames)
            },
            onSaveNovelShelves = { novelDetails, includeDefaultShelf, customShelfNames ->
                homeSearchFlipHost.onSaveNovelShelves?.invoke(novelDetails, includeDefaultShelf, customShelfNames)
            },
            onCreateShelf = { name ->
                homeSearchFlipHost.onCreateShelf?.invoke(name)
            },
            onSearchByTag = { sourceKey, namespace, tag ->
                val isNovelTag = namespace == "__light_novel__"
                onDismissReaderForTagSearch()
                selectedTabState.intValue = 0
                homeSearchFlipHost.triggerTagSearch(
                    tag = tag,
                    sourceKey = sourceKey,
                    namespace = if (isNovelTag) "" else namespace,
                    isLightNovel = isNovelTag,
                )
            },
            renderInline = true,
            onDismissFinished = {
                homeSearchFlipHost.standaloneDetailHideOrbState.value = false
                homeSearchFlipHost.standaloneDetailHideCoverState.value = false
                homeSearchFlipHost.standaloneDetailLaunchState.value = null
            },
        )
    }
}

@Composable
private fun MainShelfSeriesModalSlot(
    sharedTopChromeHost: SharedTopChromeHost,
    shelfSeriesSheetOpenState: State<Boolean>,
    shelfSeriesSheetRenderedState: State<Boolean>,
) {
    if (shelfSeriesSheetOpenState.value || shelfSeriesSheetRenderedState.value) {
        sharedTopChromeHost.tab1SeriesModalContent?.invoke()
    }
}

@Composable
private fun MainShelfDialogsSlot(
    sharedTopChromeHost: SharedTopChromeHost,
) {
    val hasActiveDialog = sharedTopChromeHost.tab1HasActiveDialog
    var mounted by remember { mutableStateOf(hasActiveDialog) }
    LaunchedEffect(hasActiveDialog) {
        if (hasActiveDialog) {
            mounted = true
        } else if (mounted) {
            // Keep mounted briefly after dismissal so InWindowVitroModal/BottomSheet 140~200ms exit
            // fade/scale completes seamlessly without clipping, while 0 <-> 1 tab switches stay 0-mount.
            delay(320L)
            mounted = false
        }
    }
    if (hasActiveDialog || mounted) {
        sharedTopChromeHost.tab1DialogsContent?.invoke()
    }
}

/**
 * 全页面通用的静态底色背景（置于页面最底层 Z=0）：
 * 保留外部兼容签名，去除原先空转的 120Hz rememberAmbientFlowSeconds 与未用笔刷分配。
 */
@Composable
internal fun AmbientSubpageBackground(
    palette: AppPalette,
    @Suppress("UNUSED_PARAMETER") topOnlyWhenPagerTransitioning: Boolean = false,
    @Suppress("UNUSED_PARAMETER") isAnimating: Boolean = true,
    @Suppress("UNUSED_PARAMETER") isAnimatingState: State<Boolean>? = null,
    @Suppress("UNUSED_PARAMETER") topLimitFraction: Float = 0.58f,
) {
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        drawRect(color = palette.background)
    }
}

@Composable
private fun BoxScope.SharedPagerChevronOverlay(
    sharedChevronHost: com.squartor.reader.ui.screens.SharedPagerChevronHost,
    selectedTabState: MutableIntState,
    hideDockState: State<Boolean>,
    isShelfBatchDockActive: Boolean,
    showAddBookMenuState: MutableState<Boolean>,
    shelfSeriesSheetOpenState: MutableState<Boolean>,
    shelfSeriesSheetRenderedState: MutableState<Boolean>,
    dockCenterIconCenterXPxState: MutableFloatState,
    palette: AppPalette,
    dockBottom: androidx.compose.ui.unit.Dp,
) {
    val activeTab = selectedTabState.intValue
    val activeSlot = when (activeTab) {
        0 -> sharedChevronHost.tab0
        1 -> sharedChevronHost.tab1
        else -> null
    }
    val shouldShowChevron = activeSlot != null &&
        activeSlot.visible &&
        !hideDockState.value &&
        !isShelfBatchDockActive &&
        !showAddBookMenuState.value &&
        !shelfSeriesSheetOpenState.value &&
        !shelfSeriesSheetRenderedState.value
    val chevronPresenceAlphaState = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (shouldShowChevron) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 160),
        label = "sharedChevronPresence",
    )
    val chevronMounted by remember {
        androidx.compose.runtime.derivedStateOf { chevronPresenceAlphaState.value > 0.01f }
    }
    val activeSlotState = rememberUpdatedState(activeSlot)
    val chevronActiveState = remember {
        androidx.compose.runtime.derivedStateOf {
            val tab = selectedTabState.intValue
            (tab == 0 || tab == 1) && !hideDockState.value && !shelfSeriesSheetOpenState.value
        }
    }
    val chevronVisibleState = remember {
        androidx.compose.runtime.derivedStateOf {
            val slot = activeSlotState.value
            slot != null &&
                slot.visible &&
                !hideDockState.value &&
                !isShelfBatchDockActive &&
                !showAddBookMenuState.value &&
                !shelfSeriesSheetOpenState.value &&
                !shelfSeriesSheetRenderedState.value
        }
    }
    if (chevronMounted && activeSlot != null) {
        val accentColor = if (activeSlot.accentColor != Color.Unspecified) {
            activeSlot.accentColor
        } else {
            palette.accentText
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = dockBottom + 62.dp + 2.dp)
                .graphicsLayer { alpha = chevronPresenceAlphaState.value },
        ) {
            com.squartor.reader.ui.screens.PagerChevronCue(
                accentColor = accentColor,
                isAtLastPage = activeSlot.isAtLastPage,
                isFlipping = activeSlot.isFlipping,
                isActiveState = chevronActiveState,
                isVisibleState = chevronVisibleState,
                pagerTransitioningState = null,
                forwardContentDescription = activeSlot.forwardContentDescription,
                backwardContentDescription = activeSlot.backwardContentDescription,
                anchorCenterXPxProvider = { dockCenterIconCenterXPxState.floatValue },
                dragFadeProvider = { activeSlot.dragFadeProvider() },
                onClick = { activeSlot.onClick() },
            )
        }
    }
}
