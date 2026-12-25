package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.ceil
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassSegmentedDock
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.MINI_DOCK_HEIGHT
import com.squartor.reader.ui.glass.MINI_DOCK_PAD
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.PopoverAnchorPortal
import com.squartor.reader.ui.glass.BottomMiniDockScrollEdgeFade
import com.squartor.reader.ui.glass.DarkCoolEdgeBlack
import com.squartor.reader.ui.glass.DarkTopCoolBlackHeaderBand
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.VitroPopoverPlacement
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27DockMilkyTintColor
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.vitroInteractiveCard
import com.squartor.reader.ui.glass.glassSceneBackdropWithHeroPatchFreeze
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen open-canvas「追更更新」page (1:1 aligned with UI_DESIGN_SPEC §5.5, §6.2, §6.4, §6.5, §6.6, §7, §9.1 & §11):
 * - Pure unified canvas + 220dp top skylight atmosphere + [StatusBarEdgeVeil];
 * - Floating pure [Ios27GlassVariant.Chrome] Liquid Glass top bar (`← 追更更新` + `↻ 检查`);
 * - Scheme 1 open-canvas underline bar: fixed 3 media tabs (`全部 · 漫画 · 轻小说`) with
 *   shared spring-gliding `2.6.dp` underline (`spring(0.76f, 440f)`), `0.8.dp` hairline,
 *   and right-aligned `全部书源 ⌄` / `<书源名> ⌄` live Liquid Glass [VitroGlassPopoverMenu]
 *   with §11 continuous 180° chevron rotation and §6.2 C¹ kinetic landing rebound;
 * - Accurate 4-state follow classification (`有新章节 / 追更中 / 已追平 / 未开始`) for both
 *   online comics (`+N 话`) and online light novels (`+N 章`), with Hero flight into unified Detail.
 */
internal data class PendingUpdateSyncBaseline(
    val bookId: String,
    val baselineLastReadMillis: Long,
    val baselineChapterIndex: Int,
    val baselinePage: Int,
    val baselineProgress: Double,
)

/**
 * Determines whether a book opened from the Updates page's「有新章节」bucket actually received
 * real reading activity (entering Reader AND earning dwell/page-turn/chapter progress), so
 * merely peeking at the Detail page or an accidental `< 3s` 0-turn Reader bounce NEVER clears
 * its `+N` new-chapter badge or marks it as read.
 */
internal fun hasUpdatesBookEarnedReadActivity(
    baseline: PendingUpdateSyncBaseline,
    sawReaderOpen: Boolean,
    liveBook: BookEntry?,
    pendingChapterIndex: Int?,
    hasEarnedTimestampAdvance: Boolean,
): Boolean {
    if (!sawReaderOpen) return false
    if (hasEarnedTimestampAdvance) return true
    if (pendingChapterIndex != null && pendingChapterIndex != baseline.baselineChapterIndex) return true
    if (liveBook == null) return false
    return liveBook.currentChapterIndex != baseline.baselineChapterIndex ||
        liveBook.currentPage != baseline.baselinePage ||
        kotlin.math.abs(liveBook.progress - baseline.baselineProgress) >= 0.001
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnlineComicUpdatesFullScreenPage(
    shelfBooks: List<BookEntry>,
    palette: AppPalette,
    flipHost: HomeSearchFlipHost,
    hasEarnedTimestampAdvance: (bookId: String, baselineMillis: Long) -> Boolean = { _, _ -> false },
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val readingStyle = LocalReadingStyle.current
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val canvasBg = palette.unifiedCanvasBackground
    val dividerColor = palette.text.copy(alpha = if (isLight) 0.08f else 0.09f)

    // Hold theme accent shifts & update buckets while Detail / Reader covers the frozen Updates backdrop.
    // Wrapped in derivedStateOf so reading `detailHeroBackdropDepthState.floatValue` NEVER triggers
    // 144Hz full-page recompositions during Detail open/close!
    val overlayObscuringUpdates by remember(flipHost) {
        androidx.compose.runtime.derivedStateOf {
            flipHost.isReaderOpenState.value ||
                flipHost.pendingOpenDetailSummaryState.value != null ||
                flipHost.detailPageOverlayContentState.value != null ||
                flipHost.retiringDetailFlights.isNotEmpty() ||
                flipHost.detailHeroBackdropDepthState.floatValue > 0.004f
        }
    }
    // Live zero-recomposition cover LayoutCoordinates map so closing Detail/Reader Hero flights
    // track fast-scrolled Updates rows pixel-for-pixel at 144Hz.
    val liveCoverCoordsMap = remember { java.util.HashMap<String, LayoutCoordinates>() }
    DisposableEffect(flipHost) {
        val resolver: (String) -> Rect? = { bookId ->
            liveCoverCoordsMap[bookId]
                ?.takeIf { it.isAttached }
                ?.unclippedVisibleBoundsInRoot()
                ?.takeUnless { it.isEmpty }
        }
        flipHost.updatesBookBoundsResolver = resolver
        onDispose {
            if (flipHost.updatesBookBoundsResolver === resolver) {
                flipHost.updatesBookBoundsResolver = null
            }
            liveCoverCoordsMap.clear()
        }
    }
    var committedThemeTriplet by remember(isLight) {
        mutableStateOf(Triple(palette.primary, palette.primarySoft, palette.accentText))
    }
    LaunchedEffect(overlayObscuringUpdates, palette.primary, palette.primarySoft, palette.accentText, isLight) {
        if (!overlayObscuringUpdates) {
            committedThemeTriplet = Triple(palette.primary, palette.primarySoft, palette.accentText)
        }
    }
    val themeColorSpec = remember {
        tween<Color>(durationMillis = 520, easing = FastOutSlowInEasing)
    }
    val animatedPrimary by animateColorAsState(
        targetValue = committedThemeTriplet.first,
        animationSpec = themeColorSpec,
        label = "updatesThemePrimary",
    )
    val animatedPrimarySoft by animateColorAsState(
        targetValue = committedThemeTriplet.second,
        animationSpec = themeColorSpec,
        label = "updatesThemePrimarySoft",
    )
    val animatedAccentTextBase by animateColorAsState(
        targetValue = committedThemeTriplet.third,
        animationSpec = themeColorSpec,
        label = "updatesThemeAccentText",
    )
    val animatedPalette = remember(palette, animatedPrimary, animatedPrimarySoft) {
        palette.copy(
            primary = animatedPrimary,
            primarySoft = animatedPrimarySoft,
        )
    }
    val accent = if (isLight) animatedPrimary else animatedPrimarySoft
    val accentText = if (isLight) animatedAccentTextBase else lerpColor(animatedPrimarySoft, Color.White, 0.20f)

    val topInset = maxOf(
        WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
    )
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    val comicEnabled = flipHost.onlineComicEnabledState.value
    val novelEnabled = flipHost.onlineNovelEnabledState.value

    val collectedBooks = remember(shelfBooks, comicEnabled, novelEnabled) {
        shelfBooks.filter { book ->
            !book.isShelved && (
                (comicEnabled && book.format == BookFormat.webComic && book.remoteComicMeta != null) ||
                    (novelEnabled && book.format == BookFormat.webNovel && book.remoteNovelMeta != null)
                )
        }.sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }
    }

    val comicBooks = remember(collectedBooks) {
        collectedBooks.filter { it.format == BookFormat.webComic }
    }
    val novelBooks = remember(collectedBooks) {
        collectedBooks.filter { it.format == BookFormat.webNovel }
    }

    var records by remember { mutableStateOf(OnlineComicUpdateStore.peekCached() ?: emptyMap()) }
    var pendingSyncBaseline by remember { mutableStateOf<PendingUpdateSyncBaseline?>(null) }
    var pendingSyncSawOverlay by remember { mutableStateOf(false) }
    var pendingSyncSawReader by remember { mutableStateOf(false) }
    var dissolvingBookId by remember { mutableStateOf<String?>(null) }
    val latestCollectedBooks by rememberUpdatedState(collectedBooks)
    val latestHasEarnedTimestampAdvance by rememberUpdatedState(hasEarnedTimestampAdvance)
    val storeVersion by OnlineComicUpdateStore.recordsVersion.collectAsState()
    LaunchedEffect(context, storeVersion) {
        val loaded = OnlineComicUpdateStore.peekCached()
            ?: withContext(Dispatchers.IO) { OnlineComicUpdateStore.loadAll(context) }
        records = loaded
    }

    // Freeze displayed update buckets while Detail / Reader is open or closing (and during the
    // post-landing dissolve beat) so the Hero cover ALWAYS lands on its exact original row in
    // 「有新章节」 before smoothly dissolving and gliding remaining rows up (ZERO wild mid-flight jumps!).
    val holdRecordsFrozen = overlayObscuringUpdates || pendingSyncBaseline != null
    val frozenRecordsHolder = remember { arrayOf(records) }
    if (!holdRecordsFrozen || frozenRecordsHolder[0].isEmpty()) {
        frozenRecordsHolder[0] = records
    }
    val effectiveRecords = frozenRecordsHolder[0]

    var isChecking by remember { mutableStateOf(false) }
    var checkedProgress by remember { mutableIntStateOf(0) }
    var checkedTotal by remember { mutableIntStateOf(0) }
    var selectedMediaTab by remember { mutableStateOf(UpdatesMediaTab.All) }
    var selectedSourceKey by remember { mutableStateOf<String?>(null) }
    var showSourceMenu by remember { mutableStateOf(false) }

    fun syncBadgeCount(map: Map<String, OnlineComicUpdateRecord>) {
        flipHost.comicUpdatesCountState.intValue = if (flipHost.showComicUpdatesPageState.value) {
            0
        } else {
            OnlineComicUpdateStore.countUnseenPendingUpdates(
                records = map,
                shelfBooks = collectedBooks,
                comicEnabled = comicEnabled,
                novelEnabled = novelEnabled,
            )
        }
    }

    fun runCheckTargets(targets: List<BookEntry>) {
        if (isChecking || targets.isEmpty()) return
        isChecking = true
        checkedProgress = 0
        checkedTotal = targets.size
        scope.launch {
            try {
                val finalRecords = OnlineComicUpdateStore.refreshCollectedUpdates(
                    context = context,
                    shelfBooks = targets,
                    comicEnabled = comicEnabled,
                    novelEnabled = novelEnabled,
                    onComicDetailsFetched = flipHost.onSyncLoadedComicDetails,
                    onNovelDetailsFetched = flipHost.onSyncLoadedNovelDetails,
                    onProgress = { checked, _, updatedMap ->
                        checkedProgress = checked
                        val effectiveMap = if (flipHost.showComicUpdatesPageState.value) {
                            withContext(Dispatchers.IO) {
                                OnlineComicUpdateStore.markUpdatesSeen(
                                    context = context,
                                    shelfBooks = collectedBooks,
                                    comicEnabled = comicEnabled,
                                    novelEnabled = novelEnabled,
                                )
                            }
                        } else {
                            updatedMap
                        }
                        records = effectiveMap
                        syncBadgeCount(effectiveMap)
                    },
                )
                val settledRecords = if (flipHost.showComicUpdatesPageState.value) {
                    withContext(Dispatchers.IO) {
                        OnlineComicUpdateStore.markUpdatesSeen(
                            context = context,
                            shelfBooks = collectedBooks,
                            comicEnabled = comicEnabled,
                            novelEnabled = novelEnabled,
                        )
                    }
                } else {
                    finalRecords
                }
                records = settledRecords
                syncBadgeCount(settledRecords)
            } finally {
                isChecking = false
            }
        }
    }

    LaunchedEffect(collectedBooks) {
        val loaded = withContext(Dispatchers.IO) {
            if (flipHost.showComicUpdatesPageState.value) {
                OnlineComicUpdateStore.markUpdatesSeen(
                    context = context,
                    shelfBooks = collectedBooks,
                    comicEnabled = comicEnabled,
                    novelEnabled = novelEnabled,
                )
            } else {
                OnlineComicUpdateStore.loadAll(context)
            }
        }
        records = loaded
        syncBadgeCount(loaded)
    }

    LaunchedEffect(flipHost.isReaderOpenState.value, pendingSyncBaseline) {
        if (pendingSyncBaseline != null && flipHost.isReaderOpenState.value) {
            pendingSyncSawReader = true
        }
    }

    LaunchedEffect(overlayObscuringUpdates, pendingSyncBaseline) {
        val baseline = pendingSyncBaseline ?: return@LaunchedEffect
        val targetId = baseline.bookId
        if (overlayObscuringUpdates) {
            pendingSyncSawOverlay = true
            return@LaunchedEffect
        }
        if (!pendingSyncSawOverlay) return@LaunchedEffect
        val liveBook = latestCollectedBooks.firstOrNull { it.id == targetId }
        val pendingCh = flipHost.pendingChapterIndexByBookIdState.value[targetId]
        val earnedRead = hasUpdatesBookEarnedReadActivity(
            baseline = baseline,
            sawReaderOpen = pendingSyncSawReader,
            liveBook = liveBook,
            pendingChapterIndex = pendingCh,
            hasEarnedTimestampAdvance = latestHasEarnedTimestampAdvance(targetId, baseline.baselineLastReadMillis),
        )
        if (!earnedRead) {
            pendingSyncBaseline = null
            pendingSyncSawOverlay = false
            pendingSyncSawReader = false
            dissolvingBookId = null
            return@LaunchedEffect
        }
        // User genuinely read inside Reader and Hero cover has landed cleanly at alpha == 1f on its
        // exact original row in「有新章节」. Hold 120ms grounded, dissolve cleanly IN PLACE over 220ms,
        // then commit the synced bucket move!
        delay(120L)
        dissolvingBookId = targetId
        delay(230L)
        val rec = records[targetId]
        if (rec != null && rec.newChapters > 0) {
            OnlineComicUpdateStore.markBookSynced(
                context,
                targetId,
                rec.remoteChapterCount,
                rec.latestChapterTitle,
            )
            val next = records.toMutableMap().apply {
                put(
                    targetId,
                    rec.copy(
                        newChapters = 0,
                        syncedChapterCount = rec.remoteChapterCount,
                    ),
                )
            }
            records = next
            syncBadgeCount(next)
        }
        pendingSyncBaseline = null
        pendingSyncSawOverlay = false
        pendingSyncSawReader = false
        dissolvingBookId = null
    }

    DisposableEffect(Unit) {
        onDispose {
            val baseline = pendingSyncBaseline
            if (baseline != null) {
                val targetId = baseline.bookId
                val liveBook = latestCollectedBooks.firstOrNull { it.id == targetId }
                val pendingCh = flipHost.pendingChapterIndexByBookIdState.value[targetId]
                val earnedRead = hasUpdatesBookEarnedReadActivity(
                    baseline = baseline,
                    sawReaderOpen = pendingSyncSawReader,
                    liveBook = liveBook,
                    pendingChapterIndex = pendingCh,
                    hasEarnedTimestampAdvance = latestHasEarnedTimestampAdvance(targetId, baseline.baselineLastReadMillis),
                )
                if (earnedRead) {
                    val rec = records[targetId]
                    if (rec != null && rec.newChapters > 0) {
                        OnlineComicUpdateStore.markBookSynced(
                            context,
                            targetId,
                            rec.remoteChapterCount,
                            rec.latestChapterTitle,
                        )
                    }
                }
            }
        }
    }

    val mediaFilteredBooks = remember(collectedBooks, comicBooks, novelBooks, selectedMediaTab) {
        when (selectedMediaTab) {
            UpdatesMediaTab.All -> collectedBooks
            UpdatesMediaTab.Comic -> comicBooks
            UpdatesMediaTab.Novel -> novelBooks
        }
    }

    val availableSourcesForTab = remember(mediaFilteredBooks, records) {
        mediaFilteredBooks
            .groupBy { it.updatesCompositeSourceKey().orEmpty() }
            .entries
            .filter { it.key.isNotBlank() }
            .map { (srcKey, booksInSource) ->
                val rawName = booksInSource.firstNotNullOfOrNull {
                    it.updatesSourceDisplayName().takeIf { n -> n.isNotBlank() }
                } ?: srcKey
                UpdatesSourceOption(
                    sourceKey = srcKey,
                    label = rawName,
                    count = booksInSource.size,
                    updatedCount = booksInSource.count { (records[it.id]?.newChapters ?: 0) > 0 },
                )
            }
            .sortedWith(
                compareByDescending<UpdatesSourceOption> { it.updatedCount > 0 }
                    .thenByDescending { it.updatedCount }
                    .thenByDescending { it.count }
                    .thenBy { it.label },
            )
    }

    LaunchedEffect(selectedMediaTab, availableSourcesForTab) {
        if (selectedSourceKey != null && availableSourcesForTab.none { it.sourceKey == selectedSourceKey }) {
            selectedSourceKey = null
        }
    }

    val activeSourceOption = remember(availableSourcesForTab, selectedSourceKey) {
        if (selectedSourceKey == null) null else availableSourcesForTab.firstOrNull { it.sourceKey == selectedSourceKey }
    }

    val activeBooksForCheck = remember(mediaFilteredBooks, activeSourceOption) {
        if (activeSourceOption == null) {
            mediaFilteredBooks
        } else {
            mediaFilteredBooks.filter { it.updatesCompositeSourceKey() == activeSourceOption.sourceKey }
        }
    }

    val lastCheckedMillis = remember(records, activeBooksForCheck) {
        activeBooksForCheck.maxOfOrNull { records[it.id]?.checkedAtMillis ?: 0L } ?: 0L
    }
    val statusTrailText = remember(isChecking, lastCheckedMillis) {
        when {
            isChecking -> "正在检查更新…"
            lastCheckedMillis > 0L -> formatUpdateCheckedTime(lastCheckedMillis)
            else -> "点右上角检查"
        }
    }
    val checkProgressFraction by animateFloatAsState(
        targetValue = if (isChecking && checkedTotal > 0) {
            (checkedProgress.toFloat() / checkedTotal.toFloat()).coerceIn(0.04f, 1f)
        } else {
            0f
        },
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "comicUpdateCheckProgress",
    )

    val pageBackdrop = rememberGlassSceneBackdrop()
    val isRobolectric = remember { Build.FINGERPRINT.contains("robolectric", ignoreCase = true) }
    val pagePreBlurScale = com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(
        blurLevel = readingStyle.glassBlurLevel,
        liquidPreBlurScale = com.squartor.reader.ui.glass.RenderPerfLabState.preBlurResolution.scale,
    )
    val pagePreBlurDp = com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(
        blurLevel = readingStyle.glassBlurLevel,
    )
    val usePagePreBlur = !isRobolectric &&
        pagePreBlurScale > 0f &&
        pagePreBlurDp > 0.01f
    val pagePreBlur = com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop(
        enabled = usePagePreBlur,
    )
    val pageCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var pageCoordsReady by remember { mutableStateOf(false) }
    val lastPopoverOpenBakeRef = remember { booleanArrayOf(false) }
    DisposableEffect(pagePreBlur) {
        onDispose { pagePreBlur.releaseOffscreen() }
    }
    LaunchedEffect(usePagePreBlur, pageCoordsReady, isLight, readingStyle.glassBlurLevel) {
        if (usePagePreBlur && pageCoordsReady) {
            withFrameNanos { }
            pagePreBlur.notifyReadyIfBaked()
        }
    }
    val parentPreBlurredBackdrops = com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops.current
    val parentPreBlurredLayers = com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers.current
    val updatesPreBlurredBackdrops = remember(usePagePreBlur, pagePreBlur, parentPreBlurredBackdrops) {
        if (usePagePreBlur && pagePreBlur.backdrop != null) {
            parentPreBlurredBackdrops + pagePreBlur
        } else {
            parentPreBlurredBackdrops
        }
    }
    val updatesPreBlurredLayers = remember(usePagePreBlur, pagePreBlur, parentPreBlurredLayers) {
        if (usePagePreBlur && pagePreBlur.backdrop != null) {
            parentPreBlurredLayers + pagePreBlur.outputLayer
        } else {
            parentPreBlurredLayers
        }
    }
    val effectiveBackdrop = if (usePagePreBlur && pagePreBlur.backdrop != null) {
        pagePreBlur.backdrop
    } else {
        pageBackdrop
    }
    val isolatedHeaderBackdrop = rememberIsolatedVitroBackdrop(effectiveBackdrop)
    val isolatedBottomBackdrop = rememberIsolatedVitroBackdrop(effectiveBackdrop)
    val existingPopoverHost = LocalVitroPopoverHost.current
    val fallbackPopoverHost = rememberVitroPopoverHostState()
    val effectivePopoverHost = existingPopoverHost ?: fallbackPopoverHost

    val activeTabIdx = selectedMediaTab.ordinal
    val updatesMiniDockLabels = remember { listOf("全部", "漫画", "轻小说") }

    // 1:1 StatsScreen / MainTopLeftCapsule zero-flicker Glasmio PopoverAnchorPortal + 1-frame atomic handoff
    var sourceAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    val sourceRawPresentingState = remember { mutableStateOf(false) }
    val sourceRawOrbVisState = remember { mutableFloatStateOf(1f) }
    var sourceCommittedPresenting by remember { mutableStateOf(false) }
    val sourceCommittedOrbVisState = remember { mutableFloatStateOf(1f) }
    val sourcePillSizeRef = remember { floatArrayOf(0f, 0f) }
    val sourceFgLayer = rememberGraphicsLayer()
    val sourceFgPortal = remember(sourceFgLayer) {
        PopoverAnchorPortal(
            layer = sourceFgLayer,
            cropRectProvider = {
                val w = sourcePillSizeRef[0]
                val h = sourcePillSizeRef[1]
                if (w > 1f && h > 1f) Rect(Offset.Zero, Size(w, h)) else Rect.Zero
            },
        )
    }

    LaunchedEffect(Unit) {
        snapshotFlow { sourceRawPresentingState.value to sourceRawOrbVisState.floatValue }
            .collect { (rawPres, rawVis) ->
                if (rawPres && !sourceCommittedPresenting) {
                    // Defer hiding trigger pill by 1 frame so VitroPopoverOverlayHost paints its first glass frame atomically!
                    withFrameNanos { }
                }
                sourceCommittedPresenting = rawPres
                sourceCommittedOrbVisState.floatValue = rawVis
            }
    }

    val publishSourcePresenting: (Boolean) -> Unit = { presenting ->
        sourceRawPresentingState.value = presenting
        if (!presenting) {
            sourceCommittedPresenting = false
            sourceCommittedOrbVisState.floatValue = 1f
        }
    }
    val publishSourceOrbVis: (Float) -> Unit = { vis ->
        sourceRawOrbVisState.floatValue = vis
        if (vis >= 0.99f) {
            sourceCommittedOrbVisState.floatValue = 1f
            sourceCommittedPresenting = false
        } else if (sourceCommittedPresenting) {
            sourceCommittedOrbVisState.floatValue = vis
        }
    }
    fun resolveSourcePillVis(): Float =
        if (!sourceCommittedPresenting && !showSourceMenu) 1f else sourceCommittedOrbVisState.floatValue.coerceIn(0f, 1f)

    val sourceChevronRotation by animateFloatAsState(
        targetValue = if (showSourceMenu) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "updatesSourceChevronRotation",
    )
    val sourceAnchorLabel = activeSourceOption?.label?.displayAppZh() ?: "全部书源"
    val sourceAnchorActive = activeSourceOption != null || showSourceMenu

    val sourceAnchorInlineContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 13.dp),
        ) {
            Text(
                text = sourceAnchorLabel,
                color = if (sourceAnchorActive) accentText else palette.text.copy(alpha = if (isLight) 0.78f else 0.86f),
                fontSize = 13.sp,
                fontWeight = if (sourceAnchorActive) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                modifier = Modifier.widthIn(max = 88.dp),
            )
            Icon(
                imageVector = SquartorIcons.ChevronDown,
                contentDescription = "切换书源",
                tint = if (sourceAnchorActive) accentText else palette.text.copy(alpha = if (isLight) 0.56f else 0.68f),
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer { rotationZ = sourceChevronRotation },
            )
        }
    }

    val mediaTabCounts = remember(collectedBooks, comicBooks, novelBooks, records) {
        listOf(
            Triple(
                UpdatesMediaTab.All,
                collectedBooks.size,
                collectedBooks.count { (records[it.id]?.newChapters ?: 0) > 0 },
            ),
            Triple(
                UpdatesMediaTab.Comic,
                comicBooks.size,
                comicBooks.count { (records[it.id]?.newChapters ?: 0) > 0 },
            ),
            Triple(
                UpdatesMediaTab.Novel,
                novelBooks.size,
                novelBooks.count { (records[it.id]?.newChapters ?: 0) > 0 },
            ),
        )
    }

    CompositionLocalProvider(
        com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops provides updatesPreBlurredBackdrops,
        com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers provides updatesPreBlurredLayers,
    ) {
    val heroPatchHost = com.squartor.reader.ui.glass.LocalHeroBackdropPatchOverlayHost.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg),
    ) {
        // Layer 0: Open-Canvas Content (recorded into pageBackdrop with Hero cover patch freeze & pre-blurred into pagePreBlur!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        pageCoordsRef[0] = coords
                        if (!pageCoordsReady) pageCoordsReady = true
                    }
                }
                .drawWithContent {
                    val detailOpaqueNow = (flipHost.detailPageOverlayContentState.value != null ||
                        flipHost.standaloneDetailLaunchState.value != null) &&
                        flipHost.detailHeroBackdropDepthState.floatValue >= com.squartor.reader.HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                    this@drawWithContent.drawContent()
                    if (usePagePreBlur && !detailOpaqueNow) {
                        val heroFreeze = heroPatchHost != null && heroPatchHost.isFreezeActive()
                        val curHeroPatchSig = if (heroFreeze) {
                            heroPatchHost.patchSignature()
                        } else {
                            0L
                        }
                        val heroPatchDirty = curHeroPatchSig != pagePreBlur.bakedHeroPatchSignature
                        val fullBlurPx = pagePreBlurDp.dp.toPx()
                        val popoverOpenNow = showSourceMenu || sourceCommittedPresenting || sourceRawPresentingState.value
                        val modeTransitioned = lastPopoverOpenBakeRef[0] != popoverOpenNow
                        if (modeTransitioned) {
                            lastPopoverOpenBakeRef[0] = popoverOpenNow
                            pagePreBlur.requestGlassPaneRefresh()
                        }
                        if (!(heroFreeze && pagePreBlur.hasBaked) || heroPatchDirty || modeTransitioned) {
                            if (popoverOpenNow) {
                                pagePreBlur.bakeFrom(
                                    drawScope = this,
                                    sourceBackdrop = pageBackdrop,
                                    fullResBlurPx = fullBlurPx,
                                    downsampleScale = pagePreBlurScale,
                                    sourceCoords = pageCoordsRef[0],
                                    minBakeIntervalMs = if (modeTransitioned || heroPatchDirty) 0L else 48L,
                                    heroPatchSignature = curHeroPatchSig,
                                )
                            } else {
                                pagePreBlur.bakeDualBands(
                                    drawScope = this,
                                    sourceBackdrop = pageBackdrop,
                                    fullResBlurPx = fullBlurPx,
                                    downsampleScale = pagePreBlurScale,
                                    topBandPx = 156.dp.toPx(),
                                    bottomBandPx = 188.dp.toPx(),
                                    sourceCoords = pageCoordsRef[0],
                                    minBakeIntervalMs = if (modeTransitioned || heroPatchDirty) 0L else 28L,
                                    heroPatchSignature = curHeroPatchSig,
                                )
                            }
                            if (heroPatchDirty) {
                                heroPatchHost?.onBackdropRecorded?.invoke()
                            }
                        }
                    }
                }
                .glassSceneBackdropWithHeroPatchFreeze(pageBackdrop)
                .background(canvasBg),
        ) {
            DarkTopCoolBlackHeaderBand(
                topInset = topInset,
                isLight = isLight,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            if (collectedBooks.isEmpty()) {
                val emptyTitle = when {
                    comicEnabled && novelEnabled -> "暂无收藏的在线作品"
                    novelEnabled -> "暂无收藏的在线轻小说"
                    else -> "暂无收藏的在线漫画"
                }
                val emptySubtitle = when {
                    comicEnabled && novelEnabled -> "将在线漫画或轻小说加入书架后，可在此一键追更"
                    novelEnabled -> "将在线轻小说加入书架后，可在此一键追更"
                    else -> "将在线漫画加入书架后，可在此一键追更"
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    AppleEmptyStateView(
                        icon = SquartorIcons.AutoStories,
                        headline = emptyTitle,
                        subtitle = emptySubtitle,
                        palette = palette,
                    )
                }
            } else {
                // Full-bleed viewport list matching RecentReadingFullScreenPage so scrolled rows pass cleanly
                // behind the floating Liquid Glass top bar (`← 追更更新` / `↻ 检查`), with unified fade+scale tab switch.
                AnimatedContent(
                    targetState = activeTabIdx to activeSourceOption?.sourceKey,
                    transitionSpec = {
                        (fadeIn(tween(190, easing = FastOutSlowInEasing)) +
                            scaleIn(initialScale = 0.985f, animationSpec = tween(210, easing = FastOutSlowInEasing))) togetherWith
                            fadeOut(tween(130, easing = FastOutSlowInEasing))
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "comicUpdatesSourceTabContent",
                ) { (tabIndex, sourceKeyFilter) ->
                        val tabBooks = remember(collectedBooks, comicBooks, novelBooks, tabIndex) {
                            when (UpdatesMediaTab.entries.getOrElse(tabIndex) { UpdatesMediaTab.All }) {
                                UpdatesMediaTab.All -> collectedBooks
                                UpdatesMediaTab.Comic -> comicBooks
                                UpdatesMediaTab.Novel -> novelBooks
                            }
                        }
                        val filteredBooks = remember(tabBooks, sourceKeyFilter) {
                            if (sourceKeyFilter == null) {
                                tabBooks
                            } else {
                                tabBooks.filter { it.updatesCompositeSourceKey() == sourceKeyFilter }
                            }
                        }
                        val classified = remember(filteredBooks, effectiveRecords) {
                            filteredBooks.map { book ->
                                book to classifyComicFollowProgress(book, effectiveRecords[book.id])
                            }
                        }
                        val updatedItems = remember(classified) {
                            classified.filter { it.second.bucket == ComicFollowBucket.HasUpdates }
                                .sortedByDescending { it.second.newChapters }
                        }
                        val catchingUpItems = remember(classified) {
                            classified.filter { it.second.bucket == ComicFollowBucket.CatchingUp }
                        }
                        val notStartedItems = remember(classified) {
                            classified.filter { it.second.bucket == ComicFollowBucket.NotStarted }
                        }
                        val showSourceInMeta = sourceKeyFilter == null
                        val listState = rememberLazyListState()
                        val overscrollMod = Modifier.shelfTanhVerticalOverscroll()

                        val updatesDensity = androidx.compose.ui.platform.LocalDensity.current
                        val latestUpdatesWinSize = rememberUpdatedState(
                            androidx.compose.ui.platform.LocalWindowInfo.current.containerSize,
                        )
                        val latestUpdatesPalette = rememberUpdatedState(palette)
                        val latestUpdatesStyle = rememberUpdatedState(readingStyle)
                        val latestUpdatesTopInset = rememberUpdatedState(topInset)

                        fun prewarmUpdateDetailHero(
                            summaryKey: String,
                            book: BookEntry,
                            rect: Rect,
                            bmp: Bitmap?,
                        ): Bitmap? {
                            val resolvedBmp = bmp?.takeIf { !it.isRecycled }
                                ?: com.squartor.reader.ui.glass.CoverAssetCache.getThumb(book.id)
                                    ?.asAndroidBitmap()
                                    ?.takeIf { !it.isRecycled }
                            if (resolvedBmp != null) {
                                // Pre-bake Detail's GPU waterfall + aurora wave + pre-blur on tap
                                // (1:1 MainAppShell.prewarmDetailBackdropOnTap) to eliminate Frame-0 GPU stalls!
                                val winSz = latestUpdatesWinSize.value
                                if (winSz.width > 0 && winSz.height > 0) {
                                    val pal = latestUpdatesPalette.value
                                    val st = latestUpdatesStyle.value
                                    val topIn = latestUpdatesTopInset.value
                                    val winWDp = with(updatesDensity) { winSz.width.toDp() }
                                    val winHDp = with(updatesDensity) { winSz.height.toDp() }
                                    val coverWDp = (winWDp * 0.347f).coerceIn(126.dp, 144.dp)
                                    val metrics = computeDetailLayout1HeaderMetrics(
                                        windowHeightDp = winHDp,
                                        topInset = topIn,
                                        heroCoverWidthDp = coverWDp,
                                    )
                                    val backdropMetrics = computeDetailBackdropAndWaveMetrics(
                                        windowHeightDp = winHDp,
                                        headerMetrics = metrics,
                                        heroCoverWidthDp = coverWDp,
                                    )
                                    val fixedH = backdropMetrics.fixedBackdropHeightDp
                                    val meltStartYDp = backdropMetrics.meltStartYDp
                                    val floorEndYDp = backdropMetrics.floorEndYDp
                                    val waveLayerHDp = backdropMetrics.waveCurtainHeightDp
                                    val rawColor = OnlineComicCoverAccentCache.peekOrSeed(
                                        key = summaryKey,
                                        seedColor = com.squartor.reader.ui.glass.CoverAssetCache.getExtractedCoverColor(book),
                                        bitmap = resolvedBmp,
                                    )
                                    val seedColor = resolveOnlineComicAccentTokens(
                                        rawCoverColor = rawColor,
                                        palette = pal,
                                    ).primarySolidBg
                                    com.squartor.reader.ui.glass.prewarmDetailWaterfallBackdrop(
                                        coverBitmap = resolvedBmp,
                                        widthPx = winSz.width,
                                        heightPx = with(updatesDensity) { fixedH.roundToPx() },
                                        waveAnchorPx = with(updatesDensity) { metrics.waterfallBackdropHeightDp.toPx() },
                                        density = updatesDensity.density,
                                        seedColor = seedColor,
                                        canvasBg = pal.unifiedCanvasBackground,
                                        isLight = pal.isLight,
                                        filterMode = st.activeWaterfallFilter(pal.isLight),
                                        glassBlurLevel = st.glassBlurLevel,
                                        waveLayerHeightPx = with(updatesDensity) { waveLayerHDp.roundToPx() },
                                        meltStartYPx = with(updatesDensity) { meltStartYDp.toPx() },
                                        floorEndYPx = with(updatesDensity) { floorEndYDp.toPx() },
                                        glassDistortionLevel = st.glassDistortionLevel,
                                        transitionStyle = st.activeWaterfallTransitionStyle(pal.isLight),
                                    )
                                }
                                if (OnlineComicBlurredHeaderCache.get(summaryKey) == null) {
                                    scope.launch(kotlinx.coroutines.Dispatchers.Default) {
                                        OnlineComicBlurredHeaderCache.getOrCreate(summaryKey, resolvedBmp)
                                    }
                                }
                                if (rect.width >= 8f && rect.height >= 8f) {
                                    flipHost.activeDetailBackdropCoverPatchState.value =
                                        com.squartor.reader.ui.glass.HeroBackdropCoverPatch(
                                            key = summaryKey,
                                            launchId = 0L,
                                            rectInRoot = rect,
                                            imageBitmap = resolvedBmp.asImageBitmap(),
                                            cornerRadiusPx = com.squartor.reader.HeroMotionSpec.resolveHeroStartCornerPx(
                                                HeroLandingSlotKind.UpdatesList,
                                                rect,
                                                updatesDensity,
                                            ),
                                            restingAlpha = 1f,
                                            isOnlineCard = false,
                                        )
                                }
                            }
                            return resolvedBmp
                        }

                        fun openUpdateRow(book: BookEntry, rect: Rect, bmp: Bitmap?, clearPendingDelta: Boolean) {
                            if (clearPendingDelta) {
                                val rec = records[book.id]
                                if (rec != null && rec.newChapters > 0) {
                                    // Snapshot baseline reading state and defer bucket removal until Detail's
                                    // Hero close flight lands cleanly AND real reading occurred in Reader.
                                    pendingSyncBaseline = PendingUpdateSyncBaseline(
                                        bookId = book.id,
                                        baselineLastReadMillis = book.lastReadAtMillis ?: book.importedAtMillis,
                                        baselineChapterIndex = book.currentChapterIndex,
                                        baselinePage = book.currentPage,
                                        baselineProgress = book.progress,
                                    )
                                    pendingSyncSawOverlay = false
                                    pendingSyncSawReader = false
                                    dissolvingBookId = null
                                }
                            }
                            if (book.format == BookFormat.webNovel && book.remoteNovelMeta != null) {
                                val novelSummary = book.toOnlineNovelSummary() ?: return
                                val unifiedSummary = novelSummary.toUnifiedFeedSummary()
                                val summaryKey = "${unifiedSummary.sourceKey}::${unifiedSummary.id}"
                                val resolvedBmp = prewarmUpdateDetailHero(summaryKey, book, rect, bmp)
                                flipHost.pendingOpenDetailSummaryState.value = unifiedSummary
                                flipHost.pendingOpenDetailNovelSummaryState.value = novelSummary
                                flipHost.pendingOpenDetailOriginRectState.value = rect
                                flipHost.pendingOpenDetailSourceBookIdState.value = book.id
                                flipHost.pendingOpenDetailSlotKindState.value = HeroLandingSlotKind.UpdatesList
                                flipHost.pendingOpenDetailInitialCoverState.value = resolvedBmp
                                flipHost.pendingOpenDetailInstantState.value = false
                                flipHost.pendingOpenDetailLandingBottomFadeActiveState.value = true
                                flipHost.pendingOpenDetailLandingBottomFadeShelfSpecState.value = true
                                flipHost.pendingOpenDetailLandingBottomFadeMiniDockOnlyState.value = true
                                flipHost.pendingOpenDetailTokenState.intValue += 1
                                return
                            }
                            val summary = book.toOnlineComicSummary() ?: return
                            val summaryKey = "${summary.sourceKey}::${summary.id}"
                            val resolvedBmp = prewarmUpdateDetailHero(summaryKey, book, rect, bmp)
                            flipHost.pendingOpenDetailSummaryState.value = summary
                            flipHost.pendingOpenDetailNovelSummaryState.value = null
                            flipHost.pendingOpenDetailOriginRectState.value = rect
                            flipHost.pendingOpenDetailSourceBookIdState.value = book.id
                            flipHost.pendingOpenDetailSlotKindState.value = HeroLandingSlotKind.UpdatesList
                            flipHost.pendingOpenDetailInitialCoverState.value = resolvedBmp
                            flipHost.pendingOpenDetailInstantState.value = false
                            flipHost.pendingOpenDetailLandingBottomFadeActiveState.value = true
                            flipHost.pendingOpenDetailLandingBottomFadeShelfSpecState.value = true
                            flipHost.pendingOpenDetailLandingBottomFadeMiniDockOnlyState.value = true
                            flipHost.pendingOpenDetailTokenState.intValue += 1
                        }

                        if (filteredBooks.isEmpty()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                AppleEmptyStateView(
                                    icon = SquartorIcons.AutoStories,
                                    headline = when (UpdatesMediaTab.entries.getOrElse(tabIndex) { UpdatesMediaTab.All }) {
                                        UpdatesMediaTab.Comic -> "暂无收藏的在线漫画"
                                        UpdatesMediaTab.Novel -> "暂无收藏的在线轻小说"
                                        UpdatesMediaTab.All -> "暂无追更作品"
                                    },
                                    subtitle = "切换其他分类或从发现页收藏作品后即可在此追更",
                                    palette = palette,
                                )
                            }
                        } else if (updatedItems.isEmpty() && catchingUpItems.isEmpty() && notStartedItems.isEmpty()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                AppleEmptyStateView(
                                    icon = SquartorIcons.AutoStories,
                                    headline = "已全部追平",
                                    subtitle = "可点击右上角刷新按钮拉取最新章节",
                                    palette = palette,
                                )
                            }
                        } else {
                            var firstSectionClaimed = false
                            fun claimFirstSection(): Boolean {
                                if (!firstSectionClaimed) {
                                    firstSectionClaimed = true
                                    return true
                                }
                                return false
                            }

                            val hasUpdatedFirst = updatedItems.isNotEmpty() && claimFirstSection()
                            val hasCatchingUpFirst = catchingUpItems.isNotEmpty() && claimFirstSection()
                            val hasNotStartedFirst = notStartedItems.isNotEmpty() && claimFirstSection()

                            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                                LazyColumn(
                                    state = listState,
                                    flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                                    contentPadding = PaddingValues(
                                        top = topInset + 10.dp + 44.dp + 16.dp,
                                        bottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(navBottom) + 44.dp + 24.dp,
                                        start = 16.dp,
                                        end = 16.dp,
                                    ),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(overscrollMod),
                                ) {
                                    if (updatedItems.isNotEmpty()) {
                                        item(key = "hdr_updated", contentType = "upd_hdr") {
                                            ComicUpdatesSectionHeader(
                                                title = "有新章节",
                                                count = updatedItems.size,
                                                accentDot = accent,
                                                countColor = accentText,
                                                trailingStatus = if (hasUpdatedFirst) statusTrailText else null,
                                                trailingStatusColor = if (isChecking) accentText else palette.muted,
                                                showCheckingBar = hasUpdatedFirst && isChecking,
                                                checkingProgress = checkProgressFraction,
                                                palette = animatedPalette,
                                                topPadding = 0.dp,
                                            )
                                        }
                                        val hasActiveUpdatesDissolve = dissolvingBookId != null
                                        itemsIndexed(
                                            items = updatedItems,
                                            key = { _, (book, _) -> "upd_${book.id}" },
                                            contentType = { _, _ -> "upd_row" },
                                        ) { idx, (book, follow) ->
                                            val dissolveMod = if (hasActiveUpdatesDissolve) {
                                                val isDissolving = dissolvingBookId == book.id
                                                val dissolveAnim = remember("upd_${book.id}") { Animatable(1f) }
                                                LaunchedEffect(isDissolving) {
                                                    if (isDissolving) {
                                                        dissolveAnim.animateTo(
                                                            targetValue = 0f,
                                                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                                        )
                                                    } else {
                                                        dissolveAnim.snapTo(1f)
                                                    }
                                                }
                                                Modifier.graphicsLayer {
                                                    val p = dissolveAnim.value.coerceIn(0f, 1f)
                                                    if (p < 0.999f) {
                                                        alpha = p
                                                        val s = 0.95f + 0.05f * p
                                                        scaleX = s
                                                        scaleY = s
                                                    }
                                                }
                                            } else {
                                                Modifier
                                            }
                                            val onCoverPlacedRow = remember(book.id) {
                                                { coords: LayoutCoordinates -> liveCoverCoordsMap[book.id] = coords }
                                            }
                                            ComicUpdateListRow(
                                                book = book,
                                                record = effectiveRecords[book.id],
                                                follow = follow,
                                                showSourceInMeta = showSourceInMeta,
                                                showDivider = idx < updatedItems.lastIndex,
                                                dividerColor = dividerColor,
                                                palette = animatedPalette,
                                                accentText = accentText,
                                                onCoverPlaced = onCoverPlacedRow,
                                                onOpen = { rect, bmp -> openUpdateRow(book, rect, bmp, clearPendingDelta = true) },
                                                modifier = Modifier
                                                    .animateItem(
                                                        fadeInSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                                        fadeOutSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                                        placementSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                                    )
                                                    .then(dissolveMod),
                                            )
                                        }
                                    }

                                    if (catchingUpItems.isNotEmpty()) {
                                        item(key = "hdr_catching_up", contentType = "upd_hdr") {
                                            ComicUpdatesSectionHeader(
                                                title = "追更中",
                                                count = catchingUpItems.size,
                                                accentDot = null,
                                                countColor = accentText,
                                                trailingStatus = if (hasCatchingUpFirst) statusTrailText else null,
                                                trailingStatusColor = if (isChecking) accentText else palette.muted,
                                                showCheckingBar = hasCatchingUpFirst && isChecking,
                                                checkingProgress = checkProgressFraction,
                                                palette = animatedPalette,
                                                topPadding = if (hasCatchingUpFirst) 0.dp else 18.dp,
                                            )
                                        }
                                        itemsIndexed(
                                            items = catchingUpItems,
                                            key = { _, (book, _) -> "ing_${book.id}" },
                                            contentType = { _, _ -> "upd_row" },
                                        ) { idx, (book, follow) ->
                                            val onCoverPlacedRow = remember(book.id) {
                                                { coords: LayoutCoordinates -> liveCoverCoordsMap[book.id] = coords }
                                            }
                                            ComicUpdateListRow(
                                                book = book,
                                                record = effectiveRecords[book.id],
                                                follow = follow,
                                                showSourceInMeta = showSourceInMeta,
                                                showDivider = idx < catchingUpItems.lastIndex,
                                                dividerColor = dividerColor,
                                                palette = animatedPalette,
                                                accentText = accentText,
                                                onCoverPlaced = onCoverPlacedRow,
                                                onOpen = { rect, bmp -> openUpdateRow(book, rect, bmp, clearPendingDelta = false) },
                                                modifier = Modifier.animateItem(
                                                    fadeInSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                                    fadeOutSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                                    placementSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                                ),
                                            )
                                        }
                                    }

                                    if (notStartedItems.isNotEmpty()) {
                                        item(key = "hdr_not_started", contentType = "upd_hdr") {
                                            ComicUpdatesSectionHeader(
                                                title = "未开始",
                                                count = notStartedItems.size,
                                                accentDot = null,
                                                countColor = palette.muted,
                                                trailingStatus = if (hasNotStartedFirst) statusTrailText else null,
                                                trailingStatusColor = if (isChecking) accentText else palette.muted,
                                                showCheckingBar = hasNotStartedFirst && isChecking,
                                                checkingProgress = checkProgressFraction,
                                                palette = animatedPalette,
                                                topPadding = if (hasNotStartedFirst) 0.dp else 18.dp,
                                            )
                                        }
                                        itemsIndexed(
                                            items = notStartedItems,
                                            key = { _, (book, _) -> "new_${book.id}" },
                                            contentType = { _, _ -> "upd_row" },
                                        ) { idx, (book, follow) ->
                                            val onCoverPlacedRow = remember(book.id) {
                                                { coords: LayoutCoordinates -> liveCoverCoordsMap[book.id] = coords }
                                            }
                                            ComicUpdateListRow(
                                                book = book,
                                                record = effectiveRecords[book.id],
                                                follow = follow,
                                                showSourceInMeta = showSourceInMeta,
                                                showDivider = idx < notStartedItems.lastIndex,
                                                dividerColor = dividerColor,
                                                palette = animatedPalette,
                                                accentText = accentText,
                                                onCoverPlaced = onCoverPlacedRow,
                                                onOpen = { rect, bmp -> openUpdateRow(book, rect, bmp, clearPendingDelta = false) },
                                                modifier = Modifier.animateItem(
                                                    fadeInSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                                    fadeOutSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                                    placementSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
            }
            BottomMiniDockScrollEdgeFade(
                bottomInset = navBottom,
                isLight = isLight,
                lightColor = canvasBg,
                visible = collectedBooks.isNotEmpty(),
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            // Layer 1: Unified Top Soft Edge Veil inside backdrop (1:1 RecentReadingFullScreenPage & MainAppShell)
            StatusBarEdgeVeil(
                topInset = topInset,
                palette = palette,
                extraFadeDp = if (isLight) com.squartor.reader.ui.glass.VITRO_LIGHT_TOP_BAR_EXTRA_DP.dp else 36.dp,
                surfaceColor = if (isLight) canvasBg else DarkCoolEdgeBlack,
                peakAlphaOverride = if (isLight) com.squartor.reader.ui.glass.VITRO_LIGHT_SCROLL_EDGE_STRENGTH else 0.38f,
                useVitroLightEase = isLight,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        // Layer 2: Floating Pure Liquid Glass Top Bar (`[ ← 追更更新 ]` + `[ ↻ 检查 ]`)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = topInset + 10.dp, start = 16.dp, end = 16.dp)
                .height(44.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .drawBehind {
                        syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedHeaderBackdrop)
                    }
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = animatedPalette,
                        style = readingStyle,
                        backdrop = isolatedHeaderBackdrop,
                        disableVitroBackdrop = isolatedHeaderBackdrop == null,
                        verticalOnly = false,
                        maxPullDp = 16.dp,
                        useLayoutOffset = true,
                        pressScaleTarget = null,
                        showFingerHighlight = true,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBack()
                        },
                    ),
            ) {
                Icon(
                    imageVector = SquartorIcons.ChevronLeft,
                    contentDescription = "返回",
                    tint = animatedPalette.text,
                    modifier = Modifier.size(22.dp),
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .drawBehind {
                        syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedHeaderBackdrop)
                    }
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = palette,
                        style = readingStyle,
                        backdrop = isolatedHeaderBackdrop,
                        disableVitroBackdrop = isolatedHeaderBackdrop == null,
                        verticalOnly = false,
                        maxPullDp = 16.dp,
                        useLayoutOffset = true,
                        pressScaleTarget = null,
                        showFingerHighlight = true,
                        onClick = {
                            if (!isChecking && activeBooksForCheck.isNotEmpty()) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                runCheckTargets(activeBooksForCheck)
                            }
                        },
                    ),
            ) {
                AnimatedContent(
                    targetState = isChecking,
                    transitionSpec = {
                        fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(130, easing = FastOutSlowInEasing))
                    },
                    label = "updatesCheckActionContent",
                ) { checking ->
                    if (checking) {
                        LiquidGlassActivityIndicator(
                            color = accentText,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Icon(
                            imageVector = SquartorIcons.Refresh,
                            contentDescription = "检查更新",
                            tint = if (activeBooksForCheck.isEmpty()) palette.text.copy(alpha = 0.38f) else palette.text,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Layer 2.5: Unified Bottom Floating Liquid Glass Mini-Dock ([ 全部 | 漫画 | 轻小说 ] + [ 书源 ⌄ ]),
        // hoisted to root z=66f dockHeroTransitLayer for 1:1 Hero retreat/return parity with Discovery.
        SubpageBottomMiniDockPortal(slotKey = "comic_updates") {
            CompositionLocalProvider(
                com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops provides updatesPreBlurredBackdrops,
                com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers provides updatesPreBlurredLayers,
            ) {
                if (collectedBooks.isNotEmpty()) {
                    val unreadDotIndices = remember(mediaTabCounts) {
                        mediaTabCounts.mapIndexedNotNull { idx, (_, _, upd) -> if (upd > 0) idx else null }.toSet()
                    }
                    val bottomDockPad = com.squartor.reader.ui.glass.computeMainDockBottomDp(navBottom)
                    val segPillWidthDp = 64.dp * updatesMiniDockLabels.size + MINI_DOCK_PAD * 2
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = bottomDockPad),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(segPillWidthDp)
                                .height(MINI_DOCK_HEIGHT)
                                .drawBehind {
                                    syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedBottomBackdrop)
                                },
                        ) {
                            LiquidGlassSegmentedDock(
                                labels = updatesMiniDockLabels,
                                selectedIndex = activeTabIdx,
                                onSelectIndex = { idx ->
                                    UpdatesMediaTab.entries.getOrNull(idx)?.let { next ->
                                        if (selectedMediaTab != next) {
                                            selectedMediaTab = next
                                        }
                                    }
                                },
                                palette = animatedPalette,
                                backdrop = isolatedBottomBackdrop,
                                dotIndices = unreadDotIndices,
                                slotWidth = 64.dp,
                                style = readingStyle,
                                modifier = Modifier.wrapContentSize(unbounded = true),
                            )
                        }
                        if (availableSourcesForTab.isNotEmpty()) {
                            // Sibling Glass Shell (`isInteractive = false` + ios27DockMilkyTintColor matching
                            // StandaloneFloatingSegmentedMiniDock & SinglePassAgslPopoverGlassLayer 1:1) + Live GPU
                            // PopoverAnchorPortal + Glasmio outward press puff & AGSL BigGlow+LittleGlow!
                            val sourcePillDockTint = ios27DockMilkyTintColor(palette = palette, style = readingStyle)
                            val sourcePillDensity = androidx.compose.ui.platform.LocalDensity.current
                            val sourcePillInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            val sourcePillPuffAnim = remember { Animatable(0f) }
                            val sourcePillGlowDriver = com.squartor.reader.ui.glass.rememberGlasmioPressGlowDriver()
                            LaunchedEffect(sourcePillInteraction) {
                                var activePresses = 0
                                sourcePillInteraction.interactions.collect { ev ->
                                    val wasPressed = activePresses > 0
                                    when (ev) {
                                        is androidx.compose.foundation.interaction.PressInteraction.Press -> {
                                            activePresses++
                                            sourcePillGlowDriver.onPressDown(this, ev.pressPosition)
                                        }
                                        is androidx.compose.foundation.interaction.PressInteraction.Release -> {
                                            activePresses = (activePresses - 1).coerceAtLeast(0)
                                            if (activePresses == 0) sourcePillGlowDriver.onPressUp(this)
                                        }
                                        is androidx.compose.foundation.interaction.PressInteraction.Cancel -> {
                                            activePresses = (activePresses - 1).coerceAtLeast(0)
                                            if (activePresses == 0) sourcePillGlowDriver.cancel(this)
                                        }
                                    }
                                    val nowPressed = activePresses > 0
                                    if (nowPressed != wasPressed) {
                                        val wDp = (sourcePillSizeRef[0] / sourcePillDensity.density).coerceAtLeast(44f)
                                        launch {
                                            sourcePillPuffAnim.animateTo(
                                                targetValue = if (nowPressed) 1f else 0f,
                                                animationSpec = if (nowPressed) {
                                                    com.squartor.reader.ui.glass.glasmioControlPressSpring(wDp)
                                                } else {
                                                    com.squartor.reader.ui.glass.glasmioControlReleaseSpring(wDp)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(44.dp)
                                    .onGloballyPositioned { coords ->
                                        if (coords.isAttached) sourceAnchorBounds = coords.boundsInRoot()
                                    }
                                    .onSizeChanged { sz ->
                                        sourcePillSizeRef[0] = sz.width.toFloat()
                                        sourcePillSizeRef[1] = sz.height.toFloat()
                                    }
                                    .graphicsLayer {
                                        val wDp = (size.width / density).coerceAtLeast(44f)
                                        val s = com.squartor.reader.ui.glass.computeGlasmioControlPressScale(
                                            widthDp = wDp,
                                            heightDp = 44f,
                                            puff = sourcePillPuffAnim.value,
                                        )
                                        scaleX = s
                                        scaleY = s
                                    }
                                    .clickable(
                                        interactionSource = sourcePillInteraction,
                                        indication = null,
                                        enabled = !showSourceMenu && !sourceCommittedPresenting,
                                    ) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showSourceMenu = true
                                    },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .drawBehind {
                                            syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedBottomBackdrop)
                                        }
                                        .graphicsLayer {
                                            alpha = resolveSourcePillVis()
                                        }
                                        .drawWithContent {
                                            if (resolveSourcePillVis() > 0.005f) {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                        .ios27GlassSurface(
                                            shape = CircleShape,
                                            palette = palette,
                                            style = readingStyle,
                                            variant = Ios27GlassVariant.Chrome,
                                            backdrop = isolatedBottomBackdrop,
                                            tintOverride = sourcePillDockTint,
                                            isInteractive = false,
                                            showContrastBorder = false,
                                            shadowScale = 1f,
                                            suspendVitroBlur = isolatedBottomBackdrop == null,
                                            showFingerHighlight = false,
                                            pressGlowProvider = { wPx, hPx ->
                                                sourcePillGlowDriver.buildPressGlow(
                                                    density = sourcePillDensity.density,
                                                    wPx = wPx,
                                                    hPx = hPx,
                                                    isDark = !palette.isLight,
                                                )
                                            },
                                        ),
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .zIndex(1f)
                                        .graphicsLayer()
                                        .drawWithContent {
                                            val recW = ceil(size.width).toInt().coerceAtLeast(1)
                                            val recH = ceil(size.height).toInt().coerceAtLeast(1)
                                            sourceFgLayer.record(size = IntSize(recW, recH)) {
                                                this@drawWithContent.drawContent()
                                            }
                                            sourceFgPortal.markUpdated()
                                            val vis = resolveSourcePillVis()
                                            if (vis > 0.01f) {
                                                drawLayer(sourceFgLayer)
                                            }
                                        },
                                ) {
                                    sourceAnchorInlineContent()
                                }
                            }
                        }
                    }
                }
            }
        }

        // Layer 3: Sibling-isolated live Liquid Glass source dropdown popover (UI_DESIGN_SPEC §6.5 & §6.6)
        val sourceMenuItems = remember(availableSourcesForTab, mediaFilteredBooks.size, activeSourceOption, accentText) {
            if (availableSourcesForTab.isEmpty()) {
                emptyList()
            } else {
                buildList {
                    add(
                        VitroGlassPopoverItem(
                            label = "全部书源 (${mediaFilteredBooks.size})",
                            icon = SquartorIcons.GridView,
                            selected = activeSourceOption == null,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedSourceKey = null
                            },
                        ),
                    )
                    availableSourcesForTab.forEach { opt ->
                        val hasNew = opt.updatedCount > 0
                        val displayName = if (readingStyle.convertAppTraditionalToSimplified) {
                            com.squartor.reader.data.TraditionalSimplifiedConverter.toSimplified(opt.label)
                        } else {
                            opt.label
                        }
                        add(
                            VitroGlassPopoverItem(
                                label = if (hasNew) "• $displayName (${opt.count})" else "$displayName (${opt.count})",
                                icon = SquartorIcons.Extension,
                                selected = activeSourceOption?.sourceKey == opt.sourceKey,
                                tint = if (hasNew) accentText else Color.Unspecified,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedSourceKey = opt.sourceKey
                                },
                            ),
                        )
                    }
                }
            }
        }
        val sourceMenuAnchorTint = com.squartor.reader.ui.glass.resolveGlassOrbAnchorTint(
            ios27DockMilkyTintColor(palette = palette, style = readingStyle),
        )
        CompositionLocalProvider(LocalVitroPopoverHost provides effectivePopoverHost) {
            VitroGlassPopoverMenu(
                visible = showSourceMenu && sourceMenuItems.isNotEmpty(),
                anchorBoundsInRoot = sourceAnchorBounds,
                items = sourceMenuItems,
                palette = animatedPalette,
                onDismiss = { showSourceMenu = false },
                backdrop = effectiveBackdrop,
                width = 218.dp,
                anchorCornerDp = 22.dp,
                anchorContent = null,
                anchorPortal = sourceFgPortal,
                anchorTintOverride = sourceMenuAnchorTint,
                isDockAnchorOverride = false,
                placement = VitroPopoverPlacement.CoverAnchor,
                bottomClearanceDp = navBottom + 20.dp,
                onPresentingChanged = publishSourcePresenting,
                onOrbVisibilityChanged = publishSourceOrbVis,
            )
        }
        if (existingPopoverHost == null) {
            VitroPopoverOverlayHost(
                hostState = fallbackPopoverHost,
                fallbackBackdrop = effectiveBackdrop,
            )
        }
    }
    }
}
