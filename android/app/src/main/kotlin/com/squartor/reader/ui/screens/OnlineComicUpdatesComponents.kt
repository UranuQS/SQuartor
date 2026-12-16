package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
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
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.novel.OnlineNovelSummary
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalDirectBookLaunchTracker
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.PopoverAnchorPortal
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
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.Dispatchers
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
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnlineComicUpdatesFullScreenPage(
    shelfBooks: List<BookEntry>,
    palette: AppPalette,
    flipHost: HomeSearchFlipHost,
    onBack: () -> Unit,
    onOpenBook: ((BookEntry, Rect?) -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val readingStyle = LocalReadingStyle.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val powerSave = LocalPowerSaveMode.current
    val fallbackLaunchTracker = LocalDirectBookLaunchTracker.current
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val canvasBg = palette.unifiedCanvasBackground
    val dividerColor = palette.text.copy(alpha = if (isLight) 0.08f else 0.09f)
    var activeNovelDetailLaunch by remember { mutableStateOf<ActiveOnlineComicLaunch?>(null) }

    // Hold theme accent shifts while Detail / Reader covers the frozen Updates backdrop, then smoothly
    // cross-fade accents over 520ms right as the user returns to Updates (zero jarring post-exit snap).
    val overlayObscuringUpdates = flipHost.isReaderOpenState.value ||
        flipHost.detailPageOverlayContentState.value != null ||
        activeNovelDetailLaunch != null ||
        flipHost.detailHeroBackdropDepthState.floatValue > 0.004f
    var committedThemeTriplet by remember(isLight) {
        mutableStateOf(Triple(palette.primary, palette.primarySoft, palette.accentText))
    }
    LaunchedEffect(overlayObscuringUpdates, palette.primary, palette.primarySoft, palette.accentText, isLight) {
        if (!overlayObscuringUpdates) {
            committedThemeTriplet = Triple(palette.primary, palette.primarySoft, palette.accentText)
        }
    }
    val themeColorSpec = remember(powerSave) {
        tween<Color>(durationMillis = if (powerSave) 1 else 520, easing = FastOutSlowInEasing)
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
            (comicEnabled && book.format == BookFormat.webComic && book.remoteComicMeta != null) ||
                (novelEnabled && book.format == BookFormat.webNovel && book.remoteNovelMeta != null)
        }.sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }
    }

    val comicBooks = remember(collectedBooks) {
        collectedBooks.filter { it.format == BookFormat.webComic }
    }
    val novelBooks = remember(collectedBooks) {
        collectedBooks.filter { it.format == BookFormat.webNovel }
    }

    var records by remember { mutableStateOf(OnlineComicUpdateStore.peekCached() ?: emptyMap()) }
    val storeVersion by OnlineComicUpdateStore.recordsVersion.collectAsState()
    LaunchedEffect(context, storeVersion) {
        val loaded = OnlineComicUpdateStore.peekCached()
            ?: withContext(Dispatchers.IO) { OnlineComicUpdateStore.loadAll(context) }
        records = loaded
    }

    var isChecking by remember { mutableStateOf(false) }
    var checkedProgress by remember { mutableIntStateOf(0) }
    var checkedTotal by remember { mutableIntStateOf(0) }
    var selectedMediaTab by remember { mutableStateOf(UpdatesMediaTab.All) }
    var selectedSourceKey by remember { mutableStateOf<String?>(null) }
    var showSourceMenu by remember { mutableStateOf(false) }

    fun syncBadgeCount(map: Map<String, OnlineComicUpdateRecord>) {
        flipHost.comicUpdatesCountState.intValue = collectedBooks.count { (map[it.id]?.newChapters ?: 0) > 0 }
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
                        records = updatedMap
                        syncBadgeCount(updatedMap)
                    },
                )
                records = finalRecords
                syncBadgeCount(finalRecords)
            } finally {
                isChecking = false
            }
        }
    }

    LaunchedEffect(collectedBooks) {
        val loaded = withContext(Dispatchers.IO) { OnlineComicUpdateStore.loadAll(context) }
        records = loaded
        syncBadgeCount(loaded)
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

    val pageBackdrop = rememberGlassBackdrop()
    val useRealtimeBackdrop = surfaceMaterial.usesRealtimeBackdrop && !powerSave
    val isRobolectric = remember { Build.FINGERPRINT.contains("robolectric", ignoreCase = true) }
    val pagePreBlurScale = com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(
        blurLevel = readingStyle.glassBlurLevel,
        material = surfaceMaterial,
        enableLiquidPreBlur = com.squartor.reader.ui.glass.RenderPerfLabState.liquidSharedPreBlur,
        liquidPreBlurScale = com.squartor.reader.ui.glass.RenderPerfLabState.preBlurResolution.scale,
    )
    val pagePreBlurDp = com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(
        blurLevel = readingStyle.glassBlurLevel,
        material = surfaceMaterial,
        enableLiquidPreBlur = com.squartor.reader.ui.glass.RenderPerfLabState.liquidSharedPreBlur,
    )
    val usePagePreBlur = useRealtimeBackdrop &&
        !isRobolectric &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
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
    LaunchedEffect(usePagePreBlur, pageCoordsReady, isLight, surfaceMaterial, readingStyle.glassBlurLevel) {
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
    val effectiveBackdrop = when {
        !useRealtimeBackdrop -> null
        usePagePreBlur && pagePreBlur.backdrop != null -> pagePreBlur.backdrop
        else -> pageBackdrop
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
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                modifier = Modifier.widthIn(max = 88.dp),
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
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
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg),
    ) {
        // Layer 0: Open-Canvas Content (recorded into pageBackdrop & pre-blurred into pagePreBlur for single-pass AGSL glass!)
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
                    this@drawWithContent.drawContent()
                    if (usePagePreBlur) {
                        val fullBlurPx = pagePreBlurDp.dp.toPx()
                        val popoverOpenNow = showSourceMenu || sourceCommittedPresenting || sourceRawPresentingState.value
                        val modeTransitioned = lastPopoverOpenBakeRef[0] != popoverOpenNow
                        if (modeTransitioned) {
                            lastPopoverOpenBakeRef[0] = popoverOpenNow
                            pagePreBlur.requestGlassPaneRefresh()
                        }
                        if (popoverOpenNow) {
                            pagePreBlur.bakeFrom(
                                drawScope = this,
                                sourceBackdrop = pageBackdrop,
                                fullResBlurPx = fullBlurPx,
                                downsampleScale = pagePreBlurScale,
                                sourceCoords = pageCoordsRef[0],
                                minBakeIntervalMs = if (modeTransitioned) 0L else 48L,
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
                                minBakeIntervalMs = if (modeTransitioned) 0L else 28L,
                            )
                        }
                    }
                }
                .then(if (useRealtimeBackdrop) Modifier.glassBackdrop(pageBackdrop) else Modifier)
                .background(canvasBg),
        ) {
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
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoStories,
                        contentDescription = null,
                        tint = palette.muted.copy(alpha = 0.48f),
                        modifier = Modifier.size(38.dp),
                    )
                    Text(
                        text = emptyTitle,
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = emptySubtitle,
                        color = palette.muted,
                        fontSize = 12.5.sp,
                    )
                }
            } else {
                // Full-bleed viewport list matching RecentReadingFullScreenPage so scrolled rows pass cleanly
                // behind the floating Liquid Glass top bar (`← 追更更新` / `↻ 检查`), with unified fade+scale tab switch.
                AnimatedContent(
                    targetState = activeTabIdx to activeSourceOption?.sourceKey,
                    transitionSpec = {
                        if (powerSave) {
                            fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                        } else {
                            (fadeIn(tween(190, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.985f, animationSpec = tween(210, easing = FastOutSlowInEasing))) togetherWith
                                fadeOut(tween(130, easing = FastOutSlowInEasing))
                        }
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
                        val classified = remember(filteredBooks, records) {
                            filteredBooks.map { book ->
                                book to classifyComicFollowProgress(book, records[book.id])
                            }
                        }
                        val updatedItems = remember(classified) {
                            classified.filter { it.second.bucket == ComicFollowBucket.HasUpdates }
                                .sortedByDescending { it.second.newChapters }
                        }
                        val catchingUpItems = remember(classified) {
                            classified.filter { it.second.bucket == ComicFollowBucket.CatchingUp }
                        }
                        val caughtUpItems = remember(classified) {
                            classified.filter { it.second.bucket == ComicFollowBucket.CaughtUp }
                        }
                        val notStartedItems = remember(classified) {
                            classified.filter { it.second.bucket == ComicFollowBucket.NotStarted }
                        }
                        val showSourceInMeta = sourceKeyFilter == null
                        val listState = rememberLazyListState()
                        val overscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)

                        fun openUpdateRow(book: BookEntry, rect: Rect, bmp: Bitmap?, clearPendingDelta: Boolean) {
                            if (clearPendingDelta) {
                                records[book.id]?.let { rec ->
                                    OnlineComicUpdateStore.markBookSynced(
                                        context,
                                        book.id,
                                        rec.remoteChapterCount,
                                        rec.latestChapterTitle,
                                    )
                                    val next = records.toMutableMap().apply {
                                        put(
                                            book.id,
                                            rec.copy(
                                                newChapters = 0,
                                                syncedChapterCount = rec.remoteChapterCount,
                                            ),
                                        )
                                    }
                                    records = next
                                    syncBadgeCount(next)
                                }
                            }
                            if (book.format == BookFormat.webNovel && book.remoteNovelMeta != null) {
                                val meta = book.remoteNovelMeta
                                val novelSummary = OnlineNovelSummary(
                                    sourceUrl = meta.sourceUrl,
                                    sourceName = meta.sourceName,
                                    bookUrl = meta.bookUrl,
                                    title = book.title,
                                    author = book.author,
                                    coverUrl = meta.coverUrl,
                                    intro = meta.description,
                                    tags = meta.tags,
                                    lastChapter = meta.lastChapter,
                                )
                                val unifiedSummary = novelSummary.toUnifiedFeedSummary()
                                val cachedCover = bmp?.takeIf { !it.isRecycled }
                                    ?: LegadoSourceRepository.getInstance(context)
                                        .getCachedCoverBitmap(meta.sourceUrl, meta.coverUrl)
                                activeNovelDetailLaunch = ActiveOnlineComicLaunch(
                                    summary = unifiedSummary,
                                    originRect = rect,
                                    initialCoverBitmap = cachedCover,
                                    skipOpenHeroAnimation = false,
                                    sourceBookId = book.id,
                                    sourceSlotKind = HeroLandingSlotKind.Other,
                                    novelSummary = novelSummary,
                                )
                                return
                            }
                            val summary = book.toOnlineComicSummary() ?: return
                            flipHost.pendingOpenDetailSummaryState.value = summary
                            flipHost.pendingOpenDetailNovelSummaryState.value = null
                            flipHost.pendingOpenDetailOriginRectState.value = rect
                            flipHost.pendingOpenDetailSourceBookIdState.value = book.id
                            flipHost.pendingOpenDetailSlotKindState.value = HeroLandingSlotKind.Other
                            flipHost.pendingOpenDetailInitialCoverState.value = bmp
                            flipHost.pendingOpenDetailInstantState.value = false
                            flipHost.pendingOpenDetailLandingBottomFadeActiveState.value = false
                            flipHost.pendingOpenDetailTokenState.intValue += 1
                        }

                        if (filteredBooks.isEmpty()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 32.dp),
                            ) {
                                Text(
                                    text = when (UpdatesMediaTab.entries.getOrElse(tabIndex) { UpdatesMediaTab.All }) {
                                        UpdatesMediaTab.Comic -> "暂无收藏的在线漫画"
                                        UpdatesMediaTab.Novel -> "暂无收藏的在线轻小说"
                                        UpdatesMediaTab.All -> "暂无追更作品"
                                    },
                                    color = palette.muted,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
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
                            val hasCaughtUpFirst = caughtUpItems.isNotEmpty() && claimFirstSection()
                            val hasNotStartedFirst = notStartedItems.isNotEmpty() && claimFirstSection()

                            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(
                                        top = topInset + 10.dp + 44.dp + 16.dp,
                                        bottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(navBottom) + 44.dp + 24.dp,
                                        start = 20.dp,
                                        end = 20.dp,
                                    ),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(overscrollMod),
                                ) {
                                    if (updatedItems.isNotEmpty()) {
                                        item(key = "hdr_updated") {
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
                                        itemsIndexed(updatedItems, key = { _, (book, _) -> "upd_${book.id}" }) { idx, (book, follow) ->
                                            ComicUpdateListRow(
                                                book = book,
                                                record = records[book.id],
                                                follow = follow,
                                                showSourceInMeta = showSourceInMeta,
                                                showDivider = idx < updatedItems.lastIndex,
                                                dividerColor = dividerColor,
                                                palette = animatedPalette,
                                                accentText = accentText,
                                                powerSave = powerSave,
                                                onOpen = { rect, bmp -> openUpdateRow(book, rect, bmp, clearPendingDelta = true) },
                                            )
                                        }
                                    }

                                    if (catchingUpItems.isNotEmpty()) {
                                        item(key = "hdr_catching_up") {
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
                                        itemsIndexed(catchingUpItems, key = { _, (book, _) -> "ing_${book.id}" }) { idx, (book, follow) ->
                                            ComicUpdateListRow(
                                                book = book,
                                                record = records[book.id],
                                                follow = follow,
                                                showSourceInMeta = showSourceInMeta,
                                                showDivider = idx < catchingUpItems.lastIndex,
                                                dividerColor = dividerColor,
                                                palette = animatedPalette,
                                                accentText = accentText,
                                                powerSave = powerSave,
                                                onOpen = { rect, bmp -> openUpdateRow(book, rect, bmp, clearPendingDelta = false) },
                                            )
                                        }
                                    }

                                    if (caughtUpItems.isNotEmpty()) {
                                        item(key = "hdr_caught_up") {
                                            ComicUpdatesSectionHeader(
                                                title = "已追平",
                                                count = caughtUpItems.size,
                                                accentDot = null,
                                                countColor = palette.muted,
                                                trailingStatus = if (hasCaughtUpFirst) statusTrailText else null,
                                                trailingStatusColor = if (isChecking) accentText else palette.muted,
                                                showCheckingBar = hasCaughtUpFirst && isChecking,
                                                checkingProgress = checkProgressFraction,
                                                palette = animatedPalette,
                                                topPadding = if (hasCaughtUpFirst) 0.dp else 18.dp,
                                            )
                                        }
                                        itemsIndexed(caughtUpItems, key = { _, (book, _) -> "done_${book.id}" }) { idx, (book, follow) ->
                                            ComicUpdateListRow(
                                                book = book,
                                                record = records[book.id],
                                                follow = follow,
                                                showSourceInMeta = showSourceInMeta,
                                                showDivider = idx < caughtUpItems.lastIndex,
                                                dividerColor = dividerColor,
                                                palette = animatedPalette,
                                                accentText = accentText,
                                                powerSave = powerSave,
                                                onOpen = { rect, bmp -> openUpdateRow(book, rect, bmp, clearPendingDelta = false) },
                                            )
                                        }
                                    }

                                    if (notStartedItems.isNotEmpty()) {
                                        item(key = "hdr_not_started") {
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
                                        itemsIndexed(notStartedItems, key = { _, (book, _) -> "new_${book.id}" }) { idx, (book, follow) ->
                                            ComicUpdateListRow(
                                                book = book,
                                                record = records[book.id],
                                                follow = follow,
                                                showSourceInMeta = showSourceInMeta,
                                                showDivider = idx < notStartedItems.lastIndex,
                                                dividerColor = dividerColor,
                                                palette = animatedPalette,
                                                accentText = accentText,
                                                powerSave = powerSave,
                                                onOpen = { rect, bmp -> openUpdateRow(book, rect, bmp, clearPendingDelta = false) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
            }
        }

        // Layer 1: Unified Status Bar Soft Edge Veil (1:1 RecentReadingFullScreenPage)
        StatusBarEdgeVeil(
            topInset = topInset,
            palette = palette,
            extraFadeDp = 36.dp,
            surfaceColor = canvasBg,
            peakAlphaOverride = if (isLight) 0.42f else 0.38f,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Layer 2: Floating Pure Liquid Glass Top Bar (`[ ← 追更更新 ]` + `[ ↻ 检查 ]`)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = topInset + 10.dp, start = 20.dp, end = 20.dp)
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
                        maxPullDp = 24.dp,
                        useLayoutOffset = true,
                        pressScaleTarget = 1.06f,
                        showFingerHighlight = true,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBack()
                        },
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = "返回",
                    tint = animatedPalette.text,
                    modifier = Modifier.size(22.dp),
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxHeight()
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
                        maxPullDp = 20.dp,
                        useLayoutOffset = true,
                        pressScaleTarget = 1.06f,
                        showFingerHighlight = true,
                        onClick = {
                            if (!isChecking && activeBooksForCheck.isNotEmpty()) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                runCheckTargets(activeBooksForCheck)
                            }
                        },
                    )
                    .padding(horizontal = 14.dp),
            ) {
                AnimatedContent(
                    targetState = isChecking,
                    transitionSpec = {
                        fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(130, easing = FastOutSlowInEasing))
                    },
                    label = "updatesCheckActionContent",
                ) { checking ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (checking) {
                            CircularProgressIndicator(
                                color = accentText,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (checkedTotal > 0) "$checkedProgress/$checkedTotal" else "检查中",
                                color = accentText,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(
                                    fontFeatureSettings = "tnum",
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
                                maxLines = 1,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "检查更新",
                                tint = if (activeBooksForCheck.isEmpty()) palette.text.copy(alpha = 0.38f) else palette.text,
                                modifier = Modifier.size(17.dp),
                            )
                            Text(
                                text = "检查",
                                color = if (activeBooksForCheck.isEmpty()) palette.text.copy(alpha = 0.38f) else palette.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Layer 2.5: Unified Bottom Floating Liquid Glass Mini-Dock ([ 全部 | 漫画 | 轻小说 ] + [ 书源 ⌄ ])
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
                    StandaloneFloatingSegmentedMiniDock(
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
                    // PopoverAnchorPortal: pure Glasmio Grow morph with zero legacy close-landing bounce!
                    val sourcePillDockTint = ios27DockMilkyTintColor(palette = palette, style = readingStyle)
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
                            .glassPressable(
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = isDark,
                                onClick = { showSourceMenu = true },
                            ),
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

        // Layer 3: Sibling-isolated live Liquid Glass source dropdown popover (UI_DESIGN_SPEC §6.5 & §6.6)
        val sourceMenuItems = remember(availableSourcesForTab, mediaFilteredBooks.size, activeSourceOption, accentText) {
            if (availableSourcesForTab.isEmpty()) {
                emptyList()
            } else {
                buildList {
                    add(
                        VitroGlassPopoverItem(
                            label = "全部书源 (${mediaFilteredBooks.size})",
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
        val sourceMenuAnchorTint = ios27DockMilkyTintColor(palette = palette, style = readingStyle)
            .let { c -> c.copy(alpha = (c.alpha * 0.85f).coerceIn(0f, 1f)) }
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

    // Unified Detail Page host for Online Light Novel rows opened from Updates (publishes into MainOnlineComicDetailSlot z=65f)
    val comicRepoForDetail = remember(context) { VeneraSourceRepository.getInstance(context) }
    val novelRepoForDetail = remember(context) { LegadoSourceRepository.getInstance(context) }
    OnlineComicDetailFullScreenHost(
        launch = activeNovelDetailLaunch,
        isReaderOpen = flipHost.isReaderOpenState.value,
        flipHost = flipHost,
        repo = comicRepoForDetail,
        novelRepo = novelRepoForDetail,
        palette = palette,
        libraryBooks = shelfBooks,
        pendingChapterIndexByBookId = flipHost.pendingChapterIndexByBookIdState.value,
        availableShelves = flipHost.availableShelvesState.value,
        onHeroSlotStateChanged = { key, _ ->
            flipHost.detailHeroBookIdState.value = if (key != null) activeNovelDetailLaunch?.sourceBookId else null
        },
        onOpenChapterInReader = { details, chIdx, detailCoverRect ->
            val handler = flipHost.onUpsertAndOpenComic
            if (handler != null) {
                val entry = handler(details, chIdx, true)
                flipHost.detailHeroBookIdState.value = null
                if (onOpenBook != null) {
                    onOpenBook(entry, detailCoverRect)
                } else {
                    fallbackLaunchTracker?.invoke(entry, detailCoverRect, HeroLandingSlotKind.ComicDetailCover)
                }
            }
        },
        onOpenNovelChapterInReader = { novelDetails, chIdx, detailCoverRect ->
            val handler = flipHost.onUpsertAndOpenNovel
            if (handler != null) {
                val entry = handler(novelDetails, chIdx)
                flipHost.detailHeroBookIdState.value = null
                if (onOpenBook != null) {
                    onOpenBook(entry, detailCoverRect)
                } else {
                    fallbackLaunchTracker?.invoke(entry, detailCoverRect, HeroLandingSlotKind.ComicDetailCover)
                }
            }
        },
        onSaveShelves = { details, includeDefaultShelf, customShelfNames ->
            flipHost.onSaveComicShelves?.invoke(details, includeDefaultShelf, customShelfNames)
        },
        onSaveNovelShelves = { novelDetails, includeDefaultShelf, customShelfNames ->
            flipHost.onSaveNovelShelves?.invoke(novelDetails, includeDefaultShelf, customShelfNames)
        },
        onCreateShelf = { name ->
            flipHost.onCreateShelf?.invoke(name)
        },
        onSearchByTag = { sourceKey, namespace, tag ->
            val isNovelTag = namespace == "__light_novel__"
            activeNovelDetailLaunch = null
            onBack()
            flipHost.triggerTagSearch(
                tag = tag,
                sourceKey = sourceKey,
                namespace = if (isNovelTag) "" else namespace,
                isLightNovel = isNovelTag,
            )
        },
        onDismissFinished = {
            activeNovelDetailLaunch = null
            flipHost.detailHeroBookIdState.value = null
            flipHost.detailHeroBackdropDepthState.floatValue = 0f
        },
    )
}
