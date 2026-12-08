package com.squartor.reader.ui.screens

import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.RoundedCorner
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Animatable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable as FloatAnimatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.squartor.reader.LocalHomeShelfMorphState
import com.squartor.reader.MorphCoverAnchor
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.drawHeroSlotPrebakedShadow
import com.squartor.reader.resolveHeroSlotShadowConfig
import com.squartor.reader.model.AmbientGlowSource
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.model.LightWaterfallTransitionStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.BookCoverView
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GeminiCornerGlowBrushCache
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LiquidGlassDraggableCircleButton
import com.squartor.reader.ui.glass.LocalAmbientFlowSeconds
import com.squartor.reader.ui.glass.LocalAmbientGlowColors
import com.squartor.reader.ui.glass.LocalAmbientGlowColorsState
import com.squartor.reader.ui.glass.LocalAppBrightnessMode
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalDirectBookLaunchTracker
import com.squartor.reader.ui.glass.LocalDockCenterIconCenterXPxState
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalPagerTransitioning
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalReadingNowRecentCoverBoundsPxState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalRootHandlesTopWaterfall
import com.squartor.reader.ui.glass.LocalSharedWaterfallVitroBackdrop
import com.squartor.reader.ui.glass.LocalTabOvershootFractionState
import com.squartor.reader.ui.glass.OklabSpace
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.computeLightColorWashPalette
import com.squartor.reader.ui.glass.computeWaterfallColorWashPalette
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.ios27ContrastBorderColor
import com.squartor.reader.ui.glass.ios27FeatheredCenterVeil
import com.squartor.reader.ui.glass.rememberWaterfallTransitionShader
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.washLegibleTextShadow
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.drawGeminiCornerAmbientGlow
import com.squartor.reader.ui.glass.rememberAmbientFlowSeconds
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.glassEffectContainer
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReadingNowScreen(
    books: List<BookEntry>,
    todaySeconds: Int,
    weekSeconds: Int,
    monthSeconds: Int,
    weekDailySeconds: List<Int>,
    palette: AppPalette,
    onOpenBook: (BookEntry) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenShelf: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenStats: () -> Unit = {},
    onToggleBrightness: (Offset) -> Unit,
    onSelectWaterfallFilter: (Boolean, LightWaterfallFilter) -> Unit = { _, _ -> },
    onSelectWaterfallTransitionStyle: (Boolean, LightWaterfallTransitionStyle) -> Unit = { _, _ -> },
    themeRevealButtonProgress: Float = 1f,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    isActiveState: State<Boolean>? = null,
    isVisible: Boolean = true,
    isVisibleState: State<Boolean>? = null,
    sharedBackdrop: GlassBackdrop? = null,
    onScrolledOverDockChanged: (Boolean) -> Unit = {},
    onRecentRowDragLockChanged: (Boolean) -> Unit = {},
    onVisualStateChanged: () -> Unit = {},
    isBooksLoading: Boolean = false,
    bookStats: Map<String, Map<String, Int>> = emptyMap(),
) {
    val homeDataCache = remember {
        object {
            var lastBooks: List<BookEntry>? = null
            var lastTransientBooks: List<BookEntry>? = null
            var lastHideR18InWaterfall: Boolean? = null
            var recentBooks: List<BookEntry> = emptyList()
            var readingBooks: List<BookEntry> = emptyList()
            var heroBook: BookEntry? = null
            var galleryBooks: List<BookEntry> = emptyList()
            var finishedCount: Int = 0
            var waterfallBookIds: List<String> = emptyList()
        }
    }
    val transientRecentForHome = LocalHomeSearchFlipHost.current?.recentTransientBooksState?.value.orEmpty()
    val latestIsVisibleParam = rememberUpdatedState(isVisible)
    val resolvedIsVisibleState = remember(isVisibleState) {
        isVisibleState ?: latestIsVisibleParam
    }
    val latestIsActiveParam = rememberUpdatedState(isActive)
    val resolvedIsActiveState = remember(isActiveState) {
        isActiveState ?: latestIsActiveParam
    }
    val hideR18Waterfall = LocalReadingStyle.current.hideR18InWaterfall
    if (homeDataCache.lastBooks !== books ||
        homeDataCache.lastTransientBooks !== transientRecentForHome ||
        homeDataCache.lastHideR18InWaterfall != hideR18Waterfall
    ) {
        val shelfBookIds = books.mapTo(HashSet()) { it.id }
        val nonShelfRecent = transientRecentForHome.filter { it.id !in shelfBookIds }
        val mergedForRecent = if (nonShelfRecent.isEmpty()) books else (books + nonShelfRecent)
        val sortedShelf = books.sortedWith { a, b ->
            val aHasActivity = a.lastReadAtMillis != null || a.progress > 0.0
            val bHasActivity = b.lastReadAtMillis != null || b.progress > 0.0
            if (aHasActivity != bHasActivity) {
                return@sortedWith if (aHasActivity) -1 else 1
            }
            val aTime = a.lastReadAtMillis ?: a.importedAtMillis
            val bTime = b.lastReadAtMillis ?: b.importedAtMillis
            val cmp = bTime.compareTo(aTime)
            if (cmp != 0) cmp else b.progress.compareTo(a.progress)
        }
        val sortedRecent = mergedForRecent.sortedWith { a, b ->
            val aHasActivity = a.lastReadAtMillis != null || a.progress > 0.0
            val bHasActivity = b.lastReadAtMillis != null || b.progress > 0.0
            if (aHasActivity != bHasActivity) {
                return@sortedWith if (aHasActivity) -1 else 1
            }
            val aTime = a.lastReadAtMillis ?: a.importedAtMillis
            val bTime = b.lastReadAtMillis ?: b.importedAtMillis
            val cmp = bTime.compareTo(aTime)
            if (cmp != 0) cmp else b.progress.compareTo(a.progress)
        }
        val nextReading = sortedShelf.filter { it.progress > 0.0 || it.lastReadAtMillis != null }
        // 只有真正翻过（有阅读记录或进度大于 0）的书才配当「在读」主卡，
        // 否则留空回到引导页，避免刚导入的书被想当然地当成在读。
        val nextHero = sortedRecent.firstOrNull { it.lastReadAtMillis != null }
            ?: sortedRecent.firstOrNull { it.progress > 0.0 }
        val nextGallery = if (nextHero == null) {
            emptyList()
        } else {
            val candidates = sortedRecent.filter { it.id != nextHero.id }
            val picked = ArrayList<BookEntry>(3)
            // 只收真正读过/打开过的书（含未加入书架的在线漫画）；若仅有主卡这一本已读书，最近阅读留空展示引导文案，不重复显示同一本书。
            for (book in candidates) {
                if (book.lastReadAtMillis == null && book.progress <= 0.0) continue
                picked.add(book)
                if (picked.size >= 3) break
            }
            picked
        }
        val nextFinished = books.count { it.isFinished }
        val nextWaterfallIds = selectWaterfallBookIds(books, maxCount = 48, hideR18 = hideR18Waterfall)
        homeDataCache.lastBooks = books
        homeDataCache.lastTransientBooks = transientRecentForHome
        homeDataCache.lastHideR18InWaterfall = hideR18Waterfall
        homeDataCache.recentBooks = sortedRecent
        homeDataCache.readingBooks = nextReading
        homeDataCache.heroBook = nextHero
        homeDataCache.galleryBooks = nextGallery
        homeDataCache.finishedCount = nextFinished
        homeDataCache.waterfallBookIds = nextWaterfallIds
    }
    val recentBooks = homeDataCache.recentBooks
    val readingBooks = homeDataCache.readingBooks
    val heroBook = homeDataCache.heroBook
    val galleryBooks = homeDataCache.galleryBooks
    val finishedCount = homeDataCache.finishedCount
    var todayWeekday by remember { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }
    val weekdayLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(weekdayLifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowDay = LocalDate.now().dayOfWeek.value
                if (nowDay != todayWeekday) todayWeekday = nowDay
            }
        }
        weekdayLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { weekdayLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val waterfallBookIds = homeDataCache.waterfallBookIds
    val pagerTransitioningState = LocalPagerTransitioningState.current
    val staticPagerTransitioning = LocalPagerTransitioning.current
    LaunchedEffect(resolvedIsVisibleState, heroBook?.id, heroBook?.coverPath, pagerTransitioningState, staticPagerTransitioning) {
        snapshotFlow {
            resolvedIsVisibleState.value && !(pagerTransitioningState?.value ?: staticPagerTransitioning)
        }.collect { visibleAndSettled ->
            if (visibleAndSettled) {
                heroBook?.let { CoverAssetCache.ensureLoaded(it) }
            }
        }
    }
    LaunchedEffect(resolvedIsVisibleState, recentBooks, heroBook?.id, pagerTransitioningState, staticPagerTransitioning) {
        snapshotFlow {
            resolvedIsVisibleState.value && !(pagerTransitioningState?.value ?: staticPagerTransitioning)
        }.collect { visibleAndSettled ->
            if (!visibleAndSettled) return@collect
            val toPreload = buildList {
                if (heroBook != null) add(heroBook)
                recentBooks.forEach { book ->
                    if (book.id != heroBook?.id && size < 24) add(book)
                }
            }
            val urgent = toPreload.take(6)
            val rest = toPreload.drop(6)
            if (urgent.isNotEmpty()) {
                CoverAssetCache.preloadBooks(urgent, includeExtendedAssets = true)
            }
            if (rest.isNotEmpty()) {
                CoverAssetCache.preloadBooks(
                    rest,
                    includeExtendedAssets = true,
                    coalesceBatchUpdates = true,
                )
            }
        }
    }

    val powerSave = LocalPowerSaveMode.current
    val flowSecondsState = LocalAmbientFlowSeconds.current
        ?: rememberAmbientFlowSeconds(isActive = false)

    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)
    val navBarBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    // 令 62dp Dock 胶囊严格处于「最近阅读」卡片底边与屏幕物理底边之间的正中间
    val dockBottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(navBarBottom)
    val recentBottomToScreenBottom = dockBottom * 2 + 62.dp

    val homeBackdrop = sharedBackdrop ?: rememberGlassBackdrop()
    val scrollState = rememberScrollState()
    val hasScrolledOverDock by remember(scrollState) {
        derivedStateOf { scrollState.value > 0 }
    }
    LaunchedEffect(hasScrolledOverDock) {
        onScrolledOverDockChanged(hasScrolledOverDock)
    }
    val launchTracker = LocalBookLaunchTracker.current
    val directLaunchTracker = LocalDirectBookLaunchTracker.current
    val density = LocalDensity.current

    fun launchBook(book: BookEntry, coverBounds: Rect?, slotKind: HeroLandingSlotKind) {
        if (launchTracker != null) {
            launchTracker(book, coverBounds, slotKind)
        } else {
            onOpenBook(book)
        }
    }

    val rootWindowHeightPx = LocalWindowInfo.current.containerSize.height.coerceAtLeast(1)
    var rootBoxHeightPx by remember { mutableIntStateOf(rootWindowHeightPx) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { sz ->
                if (sz.height > 0 && rootBoxHeightPx != sz.height) {
                    rootBoxHeightPx = sz.height
                }
            },
    ) {
        val maxHeight = with(density) { rootBoxHeightPx.toDp() }
        val galleryVerticalAllowance = 8.dp
        val columnBottomPad = (recentBottomToScreenBottom - galleryVerticalAllowance).coerceAtLeast(80.dp)
        val minRequiredContentHeight = topInset + 468.dp + columnBottomPad
        val isCompactScroll = maxHeight < minRequiredContentHeight
        var frozenCoverTick by remember { mutableIntStateOf(CoverAssetCache.homeVersionTick) }
        val tick = frozenCoverTick
        LaunchedEffect(resolvedIsVisibleState, pagerTransitioningState, staticPagerTransitioning) {
            snapshotFlow {
                val settledVisible = resolvedIsVisibleState.value &&
                    !(pagerTransitioningState?.value ?: staticPagerTransitioning)
                if (settledVisible) CoverAssetCache.homeVersionTick else -1
            }.collect { visibleTick ->
                if (visibleTick >= 0 && frozenCoverTick != visibleTick) {
                    frozenCoverTick = visibleTick
                }
            }
        }
        val extractedHeroColor = remember(heroBook?.id, heroBook?.coverPath, tick) {
            CoverAssetCache.getExtractedCoverColor(heroBook)
        }
        val rawHeroAccent = remember(heroBook?.id, heroBook?.coverPath, tick, palette.primary) {
            CoverAssetCache.getAmbientColor(heroBook, palette.primary)
        }
        val hasBookSpecificAccent = extractedHeroColor != null
        val targetHeroAccent = remember(rawHeroAccent, hasBookSpecificAccent, palette) {
            if (hasBookSpecificAccent) {
                deriveHeroAccentColor(rawHeroAccent, palette.isLight)
            } else {
                if (palette.isLight) lerpColor(palette.accentText, Color.Black, 0.20f)
                else lerpColor(palette.accentText, Color.White, 0.14f)
            }
        }
        // Apply hero accent & action palette atomically (ContinueHeroCard already crossfades books cleanly
        // via AnimatedContent — avoids 7 concurrent Color Animatables recomposing ReadingNowScreen 70×/switch!)
        val heroAccent = targetHeroAccent
        val targetActionPalette = remember(rawHeroAccent, hasBookSpecificAccent, palette) {
            deriveHeroActionPalette(
                rawColor = if (hasBookSpecificAccent) rawHeroAccent else palette.primary,
                fallbackPrimary = palette.primary,
                isLight = palette.isLight,
            )
        }
        val heroActionPalette = targetActionPalette

        // 计算小屏紧凑模式与固定顶部留白（scrollState 驱动的顶栏收敛隔离在 ReadingNowTopBarOverlay 内，避免滚动逐帧触发整页重组）
        val collapseThresholdPx = with(density) { 44.dp.toPx().coerceAtLeast(1f) }
        val topBarTopPad = topInset + 10.dp
        // 保持主体区顶部留白恒定（44dp 顶栏 + 16dp 呼吸间距），避免滚动时顶栏收敛引发重测量与顶栏压卡
        val contentTopClearance = topBarTopPad + 44.dp + 16.dp

        // 在自适应一屏与可滚动溢出之间无缝衔接，避免 verticalScroll 下 Modifier.weight 失效
        val availableBodyHeight = (maxHeight - contentTopClearance - columnBottomPad).coerceAtLeast(368.dp)
        val totalSpacing = 12.dp + 12.dp
        val usableCardsHeight = (availableBodyHeight - totalSpacing).coerceAtLeast(364.dp)
        val footprintHeight = if (isCompactScroll) {
            118.dp
        } else {
            (usableCardsHeight * 0.28f).coerceIn(114.dp, 142.dp)
        }
        val heroHeight = if (isCompactScroll) {
            170.dp
        } else {
            (usableCardsHeight * 0.35f).coerceIn(168.dp, 192.dp)
        }
        val gallerySectionHeight = if (isCompactScroll) {
            210.dp
        } else {
            (usableCardsHeight - footprintHeight - heroHeight).coerceIn(194.dp, 250.dp)
        }
        // Use a device-independent 36.dp arch corner paired with a 32.dp pill (20.dp left/top inset)
        // so the "最近阅读" capsule stays flush with cards below and concentric with the divider on every phone.
        val stageCornerRadiusDp = 36.dp
        val stageCornerRadiusPx = with(density) { stageCornerRadiusDp.toPx() }
        // Keep an explicit 16.dp breathing gap between the measured Hero card bottom and arch divider crest
        // so taller font/DPI layout on TopReadingFootprintCard never pushes Hero flush against the arch.
        val heroToPlateauGapDp = 16.dp
        val seedUpperCardsSpanPx = with(density) { (footprintHeight + 12.dp + heroHeight).toPx() }
        var measuredUpperCardsSpanPx by remember(seedUpperCardsSpanPx) {
            mutableFloatStateOf(seedUpperCardsSpanPx)
        }
        val upperPlateauBasePx = with(density) {
            (contentTopClearance + heroToPlateauGapDp).toPx()
        } + measuredUpperCardsSpanPx
        val upperPlateauBaseDp = with(density) { upperPlateauBasePx.toDp() }
        val recentRowTopFraction = remember(maxHeight, upperPlateauBaseDp) {
            (upperPlateauBaseDp / maxHeight.coerceAtLeast(1.dp)).coerceIn(0.54f, 0.72f)
        }

        val rootHandlesBottomAmbient = LocalRootHandlesBottomAmbient.current
        val rootHandlesTopWaterfall = LocalRootHandlesTopWaterfall.current
        val sharedWaterfallVitroBackdrop = LocalSharedWaterfallVitroBackdrop.current
        val tabOvershootFractionState = LocalTabOvershootFractionState.current
        val homeShelfMorphState = LocalHomeShelfMorphState.current
        val surfaceMaterial = LocalSurfaceMaterialMode.current
        val useRealtimeBackdrop = !powerSave && surfaceMaterial.usesRealtimeBackdrop
        val homeDockBackdrop = if (!useRealtimeBackdrop || rootHandlesBottomAmbient) null else homeBackdrop
        val cardBlurBackdrop = rememberGlassBackdrop()
        val effectiveHomeBackdrop = when {
            !useRealtimeBackdrop -> null
            rootHandlesTopWaterfall && sharedWaterfallVitroBackdrop != null -> sharedWaterfallVitroBackdrop
            else -> cardBlurBackdrop
        }
        // Unified Light + Dark seamless borderless stage: lower stage is transparent over the full-bleed
        // organic dissolve backdrop (pure #FFFFFF Light / pure #000000 Dark), saving 1 full-screen FBO in both themes.
        val recentCardsBackdrop = if (!useRealtimeBackdrop || rootHandlesTopWaterfall) {
            null
        } else {
            rememberGlassBackdrop()
        }
        val ambientSource = LocalReadingStyle.current.ambientGlowSource
        val secondaryBook = if (heroBook?.coverPath != null) {
            heroBook
        } else {
            galleryBooks.firstOrNull { it.coverPath != null } ?: galleryBooks.firstOrNull()
        }
        val targetHeroGlow = remember(heroBook?.id, heroBook?.coverPath, tick, palette, ambientSource) {
            if (ambientSource == AmbientGlowSource.appTheme) {
                palette.primary
            } else {
                heroBook?.let { CoverAssetCache.getAmbientColor(it, 0, palette) } ?: palette.primary
            }
        }
        val targetSecondaryGlow = remember(secondaryBook?.id, secondaryBook?.coverPath, tick, palette, ambientSource) {
            if (ambientSource == AmbientGlowSource.appTheme) {
                palette.primarySoft
            } else {
                secondaryBook?.let { CoverAssetCache.getSecondaryAmbientColor(it, 1, palette) } ?: palette.primarySoft
            }
        }
        val heroGlow: Color
        val secondaryGlow: Color
        if (rootHandlesTopWaterfall && rootHandlesBottomAmbient) {
            // Root owns both top waterfall and bottom ambient glow via draw-phase GPU ColorAnimatable;
            // skip local composition-phase Animatable loops to eliminate 70-frame ReadingNow recompositions!
            heroGlow = targetHeroGlow
            secondaryGlow = targetSecondaryGlow
        } else {
            val heroGlowAnim = remember(palette.isLight) { Animatable(targetHeroGlow) }
            val secondaryGlowAnim = remember(palette.isLight) { Animatable(targetSecondaryGlow) }
            LaunchedEffect(targetHeroGlow, palette.isLight, resolvedIsVisibleState) {
                if (heroGlowAnim.value != targetHeroGlow) {
                    if (!resolvedIsVisibleState.value) {
                        heroGlowAnim.snapTo(targetHeroGlow)
                    } else {
                        heroGlowAnim.animateTo(
                            targetValue = targetHeroGlow,
                            animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                        )
                    }
                }
            }
            LaunchedEffect(targetSecondaryGlow, palette.isLight, resolvedIsVisibleState) {
                if (secondaryGlowAnim.value != targetSecondaryGlow) {
                    if (!resolvedIsVisibleState.value) {
                        secondaryGlowAnim.snapTo(targetSecondaryGlow)
                    } else {
                        secondaryGlowAnim.animateTo(
                            targetValue = targetSecondaryGlow,
                            animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                        )
                    }
                }
            }
            heroGlow = heroGlowAnim.value
            secondaryGlow = secondaryGlowAnim.value
        }
        val liveAmbientColorsState = LocalAmbientGlowColorsState.current
        val staticAmbientPrimary = LocalAmbientGlowColors.current?.first
        var cachedLiveLowerPrimary by remember(rootHandlesBottomAmbient, liveAmbientColorsState) {
            mutableStateOf<Color?>(null)
        }
        val lowerPrimary = if (!rootHandlesBottomAmbient && liveAmbientColorsState != null) {
            if (resolvedIsVisibleState.value || resolvedIsActiveState.value) {
                liveAmbientColorsState.value.first.also { cachedLiveLowerPrimary = it }
            } else {
                cachedLiveLowerPrimary ?: staticAmbientPrimary ?: heroGlow
            }
        } else {
            staticAmbientPrimary ?: heroGlow
        }
        val isLightTheme = palette.isLight
        val rootVitroBackdrop = LocalVitroBackdrop.current
        val readingDarkCanvas = palette.unifiedDarkCanvas
        val readingCanvasBg = if (isLightTheme) Color.White else readingDarkCanvas
        val upperStageColor = remember(isLightTheme, readingCanvasBg) {
            readingCanvasBg
        }
        // Tab 0 Top-Left Style Morphing Panel state + 1-frame atomic handshake (zero black flash on open/close)
        var showStyleSheet by remember { mutableStateOf(false) }
        var leftAnchorBounds by remember { mutableStateOf<Rect?>(null) }
        val leftSheetRawPresentingState = remember { mutableStateOf(false) }
        val leftSheetRawOrbVisState = remember { mutableFloatStateOf(1f) }
        var leftSheetCommittedPresenting by remember { mutableStateOf(false) }
        val leftSheetCommittedOrbVisState = remember { mutableFloatStateOf(1f) }
        LaunchedEffect(Unit) {
            snapshotFlow { leftSheetRawPresentingState.value to leftSheetRawOrbVisState.floatValue }
                .collect { (rawPres, rawVis) ->
                    if (rawPres && !leftSheetCommittedPresenting) {
                        androidx.compose.runtime.withFrameNanos { }
                    }
                    leftSheetCommittedPresenting = rawPres
                    leftSheetCommittedOrbVisState.floatValue = rawVis
                }
        }
        LaunchedEffect(resolvedIsActiveState) {
            snapshotFlow { resolvedIsActiveState.value }.collect { active ->
                if (!active && showStyleSheet) {
                    showStyleSheet = false
                }
            }
        }
        val stageGeomDensity = LocalDensity.current
        val maxHeightPx = with(stageGeomDensity) { maxHeight.toPx() }
        val upperStageBackdropHeightDp = upperPlateauBaseDp + stageCornerRadiusDp + 12.dp

        // Full-stage 3D Card Flip controller (Tab 0 Front = 在读, Back = 在线漫画搜索)
        // Mirrors StatsScreen's exact 3D perspective card flip physics (spring 0.84/360, cameraDistance 15*density).
        val homeSearchFlipHost = LocalHomeSearchFlipHost.current
        val isSearchFace = homeSearchFlipHost?.isSearchFaceState?.value == true
        BackHandler(enabled = isSearchFace && resolvedIsActiveState.value) {
            homeSearchFlipHost?.closeSearchFace()
        }
        LaunchedEffect(isSearchFace) {
            if (isSearchFace && showStyleSheet) {
                showStyleSheet = false
            }
        }
        val snapFlipToSearchFace = homeSearchFlipHost?.snapNextFlipToSearchFaceState?.value == true && isSearchFace
        // Share ONE MutableFloatState (`homeSearchFlipHost.flipProgressState`) synchronously across
        // ReadingNowScreen, MainAppShell (`showSharedTopWaterfallState` & `rootPreBlur`), and TopBar
        // capsules so landing at t=0.0f switches off `frontFlipCacheLayer` and switches on the live
        // root waterfall on the EXACT SAME FRAME (eliminates the 1-frame waterfall blank flash!).
        val fallbackFlipProgressState = remember { mutableFloatStateOf(if (isSearchFace) 1f else 0f) }
        val homeFlipProgressState = homeSearchFlipHost?.flipProgressState ?: fallbackFlipProgressState
        val homeFlipAnim = remember { FloatAnimatable(homeFlipProgressState.floatValue) }
        LaunchedEffect(isSearchFace, snapFlipToSearchFace, powerSave) {
            val target = if (isSearchFace) 1f else 0f
            if (snapFlipToSearchFace) {
                homeFlipAnim.snapTo(target)
                homeFlipProgressState.floatValue = target
                homeSearchFlipHost.snapNextFlipToSearchFaceState.value = false
                onVisualStateChanged()
                return@LaunchedEffect
            }
            if (abs(homeFlipAnim.value - target) <= 0.0005f) {
                homeFlipAnim.snapTo(target)
                if (homeFlipProgressState.floatValue != target) {
                    homeFlipProgressState.floatValue = target
                }
                return@LaunchedEffect
            }
            homeFlipAnim.animateTo(
                targetValue = target,
                animationSpec = if (powerSave) {
                    tween(durationMillis = 160, easing = FastOutSlowInEasing)
                } else {
                    spring(dampingRatio = 0.84f, stiffness = 360f, visibilityThreshold = 0.0015f)
                },
            ) {
                homeFlipProgressState.floatValue = value
            }
            homeFlipProgressState.floatValue = target
            if (target >= 0.9985f && homeSearchFlipHost?.snapNextFlipToSearchFaceState?.value == true) {
                homeSearchFlipHost.snapNextFlipToSearchFaceState.value = false
            }
            onVisualStateChanged()
        }
        val anyOnlineExtEnabled = homeSearchFlipHost?.anyOnlineExtensionEnabled == true
        var hasEverMountedSearchBackFace by remember { mutableStateOf(anyOnlineExtEnabled && isSearchFace) }
        // Library cards can request Comic Detail without the user ever opening the online-search
        // back face. Mount that face off-screen just long enough for its Detail request consumer to
        // run; do NOT flip the visible Home face or navigate away from the current tab.
        val hasPendingComicDetailRequest = anyOnlineExtEnabled &&
            homeSearchFlipHost.pendingOpenDetailTokenState.intValue > 0
        if (anyOnlineExtEnabled && !hasEverMountedSearchBackFace && (isSearchFace || hasPendingComicDetailRequest)) {
            hasEverMountedSearchBackFace = true
        }
        // Silently pre-mount the Back face container ONLY when at least one online extension is
        // enabled; when all online extensions are OFF, keep pure local Home zero-overhead!
        LaunchedEffect(anyOnlineExtEnabled) {
            if (!anyOnlineExtEnabled) {
                if (homeFlipProgressState.floatValue <= 0.0015f) {
                    hasEverMountedSearchBackFace = false
                }
                return@LaunchedEffect
            }
            if (!hasEverMountedSearchBackFace) {
                kotlinx.coroutines.delay(950L)
                if (!hasEverMountedSearchBackFace) {
                    hasEverMountedSearchBackFace = true
                }
            }
        }
        val flipDensityVal = density.density
        val flipStageShadowBrush = remember(isLightTheme) {
            Brush.radialGradient(
                0.00f to Color.Black.copy(alpha = if (!isLightTheme) 0.56f else 0.22f),
                0.55f to Color.Black.copy(alpha = if (!isLightTheme) 0.24f else 0.09f),
                1.00f to Color.Transparent,
                center = Offset.Zero,
                radius = 1f,
            )
        }
        val flipBottomGlowColor = remember(palette.primary, palette.primarySoft) {
            lerpColor(palette.primary, palette.primarySoft, 0.35f)
        }
        val flipBottomGlowPx = with(density) { (dockBottom + 160.dp).toPx() }.coerceAtLeast(1f)
        val flipTopSkylightPx = with(density) { (topInset + 166.dp).toPx() }.coerceAtLeast(1f)
        val flipBottomGlowBrush = remember(flipBottomGlowColor, isLightTheme, flipBottomGlowPx) {
            if (isLightTheme) {
                null
            } else {
                Brush.verticalGradient(
                    0.00f to Color.Transparent,
                    0.56f to flipBottomGlowColor.copy(alpha = 0.085f * 0.34f),
                    1.00f to flipBottomGlowColor.copy(alpha = 0.085f),
                    startY = 0f,
                    endY = flipBottomGlowPx,
                )
            }
        }
        val flipBackTopSkylightBrush = remember(palette.primary, isLightTheme, flipTopSkylightPx) {
            val peak = if (isLightTheme) 0.085f else 0.095f
            Brush.verticalGradient(
                0.00f to palette.primary.copy(alpha = peak),
                0.52f to palette.primary.copy(alpha = peak * 0.36f),
                1.00f to Color.Transparent,
                startY = 0f,
                endY = flipTopSkylightPx,
            )
        }
        val flipRimStroke = remember(flipDensityVal) { Stroke(width = 1.dp.value * flipDensityVal) }
        val flipRimBrush = remember(isLightTheme) {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isLightTheme) 0.65f else 0.32f),
                    Color.White.copy(alpha = if (isLightTheme) 0.18f else 0.08f),
                    Color.White.copy(alpha = if (isLightTheme) 0.45f else 0.22f),
                ),
            )
        }
        val stageBackdropBaseColor = palette.unifiedCanvasBackground
        val flipCardShape = remember(flipDensityVal) {
            RoundedCornerShape(
                corner = object : androidx.compose.foundation.shape.CornerSize {
                    override fun toPx(shapeSize: androidx.compose.ui.geometry.Size, density: androidx.compose.ui.unit.Density): Float {
                        val t = homeFlipProgressState.value.coerceIn(0f, 1f)
                        if (t <= 0.0015f || t >= 0.9985f) return 0f
                        val lift = sin(t * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                        return with(density) { (32f * lift).dp.toPx() }
                    }
                },
            )
        }
        val frontFlipCacheLayer = rememberGraphicsLayer()
        val backFlipCacheLayer = rememberGraphicsLayer()
        val frontFlipContentSig = remember(books, heroBook?.id, heroBook?.progress, tick, isLightTheme, palette.primary) {
            ((((System.identityHashCode(books) * 31 + (heroBook?.id?.hashCode() ?: 0)) * 31 +
                ((heroBook?.progress ?: 0.0) * 1000.0).toInt()) * 31 + tick) * 31 +
                (if (isLightTheme) 1 else 0)) * 31 + palette.primary.hashCode()
        }
        val flipCacheState = remember {
            object {
                var frontRecorded = false
                var frontDirty = true
                var frontSize = IntSize.Zero
                var frontRecSize = IntSize.Zero
                var frontSig = 0
                var frontHadFreshWaterfall = false
                var backRecorded = false
                var backDirty = true
                var backSize = IntSize.Zero
                var backRecSize = IntSize.Zero
                var backIsLight = false
                fun releaseAll() {
                    if (frontRecorded) {
                        frontRecorded = false
                        frontSize = IntSize.Zero
                        frontRecSize = IntSize.Zero
                        frontFlipCacheLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    frontDirty = true
                    if (backRecorded) {
                        backRecorded = false
                        backSize = IntSize.Zero
                        backRecSize = IntSize.Zero
                        backFlipCacheLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    backDirty = true
                }
            }
        }
        LaunchedEffect(isLightTheme) {
            if (flipCacheState.backRecorded && flipCacheState.backIsLight != isLightTheme) {
                flipCacheState.releaseAll()
            }
        }
        LaunchedEffect(resolvedIsActiveState) {
            snapshotFlow { resolvedIsActiveState.value }.collect { active ->
                if (!active) {
                    flipCacheState.releaseAll()
                }
            }
        }
        DisposableEffect(frontFlipCacheLayer, backFlipCacheLayer) {
            onDispose { flipCacheState.releaseAll() }
        }
        val latestDirectLaunchTracker = rememberUpdatedState(directLaunchTracker)
        val latestOnOpenBookForSearch = rememberUpdatedState(onOpenBook)
        val stableSearchFaceOpenBook: (BookEntry, Rect?) -> Unit = remember {
            { book, originRect ->
                val tracker = latestDirectLaunchTracker.value
                if (tracker != null) {
                    val slotKind = if (book.format == com.squartor.reader.model.BookFormat.webComic ||
                        book.format == com.squartor.reader.model.BookFormat.webNovel
                    ) {
                        HeroLandingSlotKind.ComicDetailCover
                    } else {
                        HeroLandingSlotKind.Other
                    }
                    tracker(book, originRect, slotKind)
                } else {
                    latestOnOpenBookForSearch.value(book)
                }
            }
        }
        // Keep BOTH faces placed at (0, 0) throughout the 3D flip (`t in 0.0015f..0.9985f`),
        // parking the inactive face at (-10000, -10000) ONLY when settled. Eliminates the heavy
        // t=0.50f mid-flight full-tree re-layout & 12x onGloballyPositioned storm!
        val frontFaceInLayoutState = remember { derivedStateOf { homeFlipProgressState.value < 0.9985f } }
        val backFaceInLayoutState = remember { derivedStateOf { homeFlipProgressState.value > 0.0015f } }

        CompositionLocalProvider(
            LocalVitroBackdrop provides effectiveHomeBackdrop,
            LocalGlassDarkTheme provides !isLightTheme,
            LocalOverscrollFactory provides null,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val t = homeFlipProgressState.value.coerceIn(0f, 1f)
                        if (t in 0.0015f..0.9985f) {
                            val theta = t * kotlin.math.PI
                            val lift = sin(theta).toFloat().coerceIn(0f, 1f)
                            drawRect(palette.unifiedCanvasBackground)
                            drawRect(
                                color = Color.Black.copy(alpha = (if (!isLightTheme) 0.55f else 0.055f) * lift),
                            )
                            val cosAbs = abs(cos(theta)).toFloat().coerceIn(0.16f, 1f)
                            val cardScale = 1f - 0.125f * lift
                            val shW = (size.width * cardScale * (0.20f + 0.44f * cosAbs)).coerceAtLeast(32f)
                            val shH = (size.height * cardScale * 0.48f).coerceAtLeast(32f)
                            val shiftX = (if (t < 0.5f) 1f else -1f) * (14f * flipDensityVal) * lift
                            val shiftY = (20f * flipDensityVal) * lift
                            withTransform({
                                translate(left = size.width * 0.5f + shiftX, top = size.height * 0.5f + shiftY)
                                scale(scaleX = shW, scaleY = shH, pivot = Offset.Zero)
                            }) {
                                drawCircle(
                                    brush = flipStageShadowBrush,
                                    radius = 1f,
                                    center = Offset.Zero,
                                    alpha = lift,
                                )
                            }
                        } else if (t <= 0.0015f) {
                            // Settled on Front: mark Front dirty for next departure so fresh state is always captured.
                            flipCacheState.frontDirty = true
                        } else {
                            // Settled on Back: mark Back dirty for next departure so searches/page changes never replay stale frames.
                            flipCacheState.backDirty = true
                        }
                    },
            ) {


                // Front face (`在读`): 3D Card Flip 0° -> -90°
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layout { measurable, constraints ->
                            val p = measurable.measure(constraints)
                            layout(p.width, p.height) {
                                if (frontFaceInLayoutState.value) {
                                    p.place(0, 0)
                                } else {
                                    p.place(-10000, -10000)
                                }
                            }
                        }
                        .graphicsLayer {
                            val t = homeFlipProgressState.value.coerceIn(0f, 1f)
                            if (t >= 0.5f) {
                                alpha = 0f
                                rotationY = -90f
                                rotationX = 0f
                                scaleX = 0.875f
                                scaleY = 0.875f
                                clip = false
                                shape = RectangleShape
                            } else if (t <= 0.0015f) {
                                alpha = 1f
                                rotationY = 0f
                                rotationX = 0f
                                scaleX = 1f
                                scaleY = 1f
                                cameraDistance = 15f * flipDensityVal
                                clip = false
                                shape = RectangleShape
                            } else {
                                val lift = sin(t * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                                val s = 1f - 0.125f * lift
                                alpha = 1f
                                rotationY = -180f * t
                                rotationX = 2.5f * lift
                                scaleX = s
                                scaleY = s
                                cameraDistance = 15f * flipDensityVal
                                clip = true
                                shape = flipCardShape
                            }
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                val t = homeFlipProgressState.value.coerceIn(0f, 1f)
                                // Front face is already placed at (-10000,-10000) with alpha=0f when t>=0.5f;
                                // skip drawing it so invisible waterfallPreBlur/glass cards never burn HWUI frames.
                                if (t >= 0.5f) return@drawWithContent
                                if (t in 0.0015f..0.9985f) {
                                    val wPx = size.width.roundToInt()
                                    val hPx = size.height.roundToInt()
                                    if (wPx > 0 && hPx > 0) {
                                        val sz = IntSize(wPx, hPx)
                                        if (!flipCacheState.frontRecorded ||
                                            flipCacheState.frontDirty ||
                                            flipCacheState.frontSize != sz ||
                                            flipCacheState.frontSig != frontFlipContentSig
                                        ) {
                                            // 0.75x resolution during fast 3D spin (44% fewer pixels to rasterize
                                            // and sample; visually indistinguishable since the card scales to 0.875x).
                                            // Include canvas + top waterfall + bottom dock glow inside the rotating card
                                            // so everything except the Dock flips together as one crisp tangible glass card.
                                            val recW = ((wPx * 3) / 4).coerceAtLeast(1)
                                            val recH = ((hPx * 3) / 4).coerceAtLeast(1)
                                            val recSz = IntSize(recW, recH)
                                            val sx = recW.toFloat() / wPx.toFloat()
                                            val sy = recH.toFloat() / hPx.toFloat()
                                            frontFlipCacheLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                            frontFlipCacheLayer.record(size = recSz) {
                                                scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                                                    this@drawWithContent.drawContent()
                                                }
                                            }
                                            flipCacheState.frontRecorded = true
                                            flipCacheState.frontDirty = false
                                            flipCacheState.frontSize = sz
                                            flipCacheState.frontRecSize = recSz
                                            flipCacheState.frontSig = frontFlipContentSig
                                            flipCacheState.frontHadFreshWaterfall = true
                                        }
                                        val lift = sin(t * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                                        val cornerPx = (32f * lift) * flipDensityVal
                                        drawRect(readingCanvasBg)
                                        val wfLayerNow = homeSearchFlipHost?.sharpWaterfallLayerProvider?.invoke()
                                        if (wfLayerNow != null && wfLayerNow.size.width > 0 && wfLayerNow.size.height > 0) {
                                            drawLayer(wfLayerNow)
                                        }
                                        flipBottomGlowBrush?.let { glowBrush ->
                                            val glowTop = (size.height - flipBottomGlowPx).coerceAtLeast(0f)
                                            withTransform({ translate(top = glowTop) }) {
                                                drawRect(brush = glowBrush, size = Size(size.width, flipBottomGlowPx))
                                            }
                                        }
                                        val recSz = flipCacheState.frontRecSize
                                        if (recSz.width > 0 && recSz.height > 0 && recSz != sz) {
                                            scale(
                                                scaleX = wPx.toFloat() / recSz.width.toFloat(),
                                                scaleY = hPx.toFloat() / recSz.height.toFloat(),
                                                pivot = Offset.Zero,
                                            ) {
                                                drawLayer(frontFlipCacheLayer)
                                            }
                                        } else {
                                            drawLayer(frontFlipCacheLayer)
                                        }
                                        val strokePx = flipRimStroke.width
                                        drawRoundRect(
                                            brush = flipRimBrush,
                                            topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                                            size = Size(size.width - strokePx, size.height - strokePx),
                                            cornerRadius = CornerRadius(cornerPx, cornerPx),
                                            alpha = lift,
                                            style = flipRimStroke,
                                        )
                                        return@drawWithContent
                                    }
                                }
                                drawContent()
                            },
                    ) {
                // Bottom ambient corner glow when standalone; inside MainActivity, root owns bottom glow + Dock backdrop.
                IsolatedAmbientGlassContainer(
                    backdrop = homeDockBackdrop,
                    paletteBackgroundColor = readingCanvasBg,
                    renderAmbientBackground = !rootHandlesBottomAmbient,
                    skipCornerGlowAndIsolation = rootHandlesBottomAmbient && effectiveHomeBackdrop != null,
                    skipTopBackgroundFill = true,
                    ambientBackground = {
                        ReadingNowBottomCornerAmbient(
                            palette = palette,
                            lowerPrimary = lowerPrimary,
                            flowTimeProvider = { flowSecondsState.floatValue },
                            topLimitFraction = if (isLightTheme) 0.78f else recentRowTopFraction.coerceAtLeast(0.54f),
                            shouldDrawProvider = { !(pagerTransitioningState?.value ?: staticPagerTransitioning) },
                        )
                    },
                ) {
                    val minPlateauPx = with(density) { (topBarTopPad + 44.dp + 12.dp).toPx() }
                    val currentPlateauPx = (upperPlateauBasePx - scrollState.value.toFloat()).coerceAtLeast(minPlateauPx)
                    val currentPlateauPxProvider: () -> Float = { currentPlateauPx }
                    if (homeShelfMorphState != null && !homeShelfMorphState.isActiveState.value) {
                        androidx.compose.runtime.SideEffect {
                            if (abs(homeShelfMorphState.tab0ArchPlateauYPx - currentPlateauPx) > 0.5f) {
                                homeShelfMorphState.tab0ArchPlateauYPx = currentPlateauPx
                            }
                        }
                    }
                    val stageGeometryCache = remember { UpperArchGeometryCache() }
                    val upperArchStageShape = remember(stageCornerRadiusPx, stageGeometryCache, currentPlateauPx) {
                        object : Shape {
                            override fun createOutline(
                                size: Size,
                                layoutDirection: LayoutDirection,
                                density: Density,
                            ): Outline {
                                stageGeometryCache.ensureUpdated(
                                    width = size.width,
                                    plateauY = currentPlateauPx,
                                    cornerR = stageCornerRadiusPx,
                                )
                                return Outline.Generic(stageGeometryCache.archPath)
                            }
                        }
                    }
                    val lowerArchClipPath = remember { Path() }

                    val readingStyle = LocalReadingStyle.current
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Layer 1a (zIndex = 0.2f): Pure clean lower stage + static 3-book portrait "最近阅读" row
                        val activeBooks = remember(galleryBooks) { galleryBooks.take(3) }
                        var stageBoxHeightPx by remember { mutableIntStateOf(0) }
                        val fallbackFlipTopPx = with(density) { (upperPlateauBaseDp + 46.dp).toPx() }
                        var flipBoxTopYInRootPx by remember(fallbackFlipTopPx) {
                            mutableFloatStateOf(fallbackFlipTopPx)
                        }
                        val dockPillTopFromBottom = dockBottom + 62.dp
                        val capsuleHeightDp = 32.dp
                        val capsuleRadiusDp = capsuleHeightDp * 0.5f
                        val concentricInsetDp = (stageCornerRadiusDp - capsuleRadiusDp).coerceAtLeast(20.dp)
                        val lowerTopPad = (upperPlateauBaseDp - if (isCompactScroll) with(density) { scrollState.value.toDp() } else 0.dp)
                            .coerceAtLeast(topBarTopPad + 56.dp)
                        val darkBackdropTopSpanPx = with(density) { (lowerTopPad + 64.dp).toPx() }
                        val dockGlowClearancePx = with(density) { (dockBottom + 190.dp).toPx() }
                        val dockGlowFadeEndPx = with(density) { (dockBottom + 146.dp).toPx() }
                        val lightDockFadeBrushCache = remember { arrayOfNulls<Brush>(1) }
                        val lightDockFadeSpanCache = remember { floatArrayOf(-1f, -1f) }
                        val lightDockFadeColorCache = remember { arrayOf<Color?>(null) }
                        val darkHeaderFrostBrush = remember(isLightTheme, readingCanvasBg, darkBackdropTopSpanPx) {
                            if (isLightTheme) {
                                null
                            } else {
                                Brush.verticalGradient(
                                    0.00f to readingCanvasBg,
                                    0.72f to readingCanvasBg,
                                    0.92f to readingCanvasBg.copy(alpha = 0.45f),
                                    1.00f to readingCanvasBg.copy(alpha = 0f),
                                    startY = 0f,
                                    endY = darkBackdropTopSpanPx,
                                )
                            }
                        }

                        val sharedRecentCoverBoundsState = LocalReadingNowRecentCoverBoundsPxState.current
                        val recentRowMorphLayer = rememberGraphicsLayer()
                        val recentRowCacheState = remember {
                            object {
                                var valid = false
                                var w = 0
                                var h = 0
                                var light = false
                                var sig = 0
                            }
                        }
                        val recentRowBaseSig = (tick * 31 + System.identityHashCode(activeBooks)) * 31 + activeBooks.size
                        val useSeamlessWaterfallStage = rootHandlesTopWaterfall
                        fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLowerStageArchFill() {
                            val stageFillColor = readingCanvasBg
                            val h = size.height
                            val solidEnd = (h - dockGlowClearancePx).coerceAtLeast(h * 0.68f).coerceAtMost(h)
                            val fadeEnd = (h - dockGlowFadeEndPx).coerceAtLeast(solidEnd + 1f).coerceAtMost(h)
                            if (solidEnd > 1f) {
                                drawRect(
                                    color = stageFillColor,
                                    size = Size(size.width, solidEnd),
                                )
                            }
                            if (fadeEnd > solidEnd + 1f && solidEnd < h) {
                                val fadeBrush = if (lightDockFadeBrushCache[0] != null &&
                                    abs(lightDockFadeSpanCache[0] - solidEnd) <= 0.5f &&
                                    abs(lightDockFadeSpanCache[1] - fadeEnd) <= 0.5f &&
                                    lightDockFadeColorCache[0] == stageFillColor
                                ) {
                                    lightDockFadeBrushCache[0]!!
                                } else {
                                    Brush.verticalGradient(
                                        0f to stageFillColor,
                                        1f to stageFillColor.copy(alpha = 0f),
                                        startY = solidEnd,
                                        endY = fadeEnd,
                                    ).also {
                                        lightDockFadeBrushCache[0] = it
                                        lightDockFadeSpanCache[0] = solidEnd
                                        lightDockFadeSpanCache[1] = fadeEnd
                                        lightDockFadeColorCache[0] = stageFillColor
                                    }
                                }
                                drawRect(
                                    brush = fadeBrush,
                                    topLeft = Offset(0f, solidEnd),
                                    size = Size(size.width, fadeEnd - solidEnd),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(0.2f)
                                .drawWithContent {
                                    if (rootHandlesTopWaterfall) {
                                        val activeMorph = homeShelfMorphState?.takeIf { it.isActiveState.value }
                                        if (useSeamlessWaterfallStage && activeMorph == null && !isCompactScroll) {
                                            // Unified Light & Dark Mode: completely open, borderless flowing aurora/cloud stage — zero arch clip.
                                            this@drawWithContent.drawContent()
                                            return@drawWithContent
                                        }
                                        val effectivePlateauY = if (activeMorph != null) {
                                            activeMorph.currentPlateauYPx(
                                                fallbackTab0YPx = currentPlateauPxProvider(),
                                                fallbackTab1YPx = minPlateauPx,
                                            )
                                        } else {
                                            currentPlateauPxProvider()
                                        }
                                        stageGeometryCache.ensureUpdated(
                                            width = size.width,
                                            plateauY = effectivePlateauY,
                                            cornerR = stageCornerRadiusPx,
                                        )
                                        val safeW = size.width.coerceAtLeast(2f)
                                        val safeY = stageGeometryCache.plateauPx
                                        val safeH = size.height.coerceAtLeast(safeY + 2f)
                                        val safeR = stageGeometryCache.cornerRPx
                                        lowerArchClipPath.reset()
                                        lowerArchClipPath.addRoundRect(
                                            RoundRect(
                                                left = 0f,
                                                top = safeY,
                                                right = safeW,
                                                bottom = safeH,
                                                topLeftCornerRadius = CornerRadius(safeR, safeR),
                                                topRightCornerRadius = CornerRadius(safeR, safeR),
                                                bottomLeftCornerRadius = CornerRadius.Zero,
                                                bottomRightCornerRadius = CornerRadius.Zero,
                                            ),
                                        )
                                        clipPath(lowerArchClipPath) {
                                            if (activeMorph != null) {
                                                val clampedT = activeMorph.morphTState.value.coerceIn(0f, 1f)
                                                if (clampedT >= 0.36f) {
                                                    drawLowerStageArchFill()
                                                    return@clipPath
                                                }
                                            }
                                            this@drawWithContent.drawContent()
                                        }
                                    } else {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                                .then(
                                    if (recentCardsBackdrop != null) {
                                        Modifier.glassBackdrop(recentCardsBackdrop)
                                    } else {
                                        Modifier
                                    },
                                )
                                .drawBehind {
                                    if (!useSeamlessWaterfallStage) {
                                        drawLowerStageArchFill()
                                    }
                                },
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val morph = homeShelfMorphState
                                        if (morph != null && morph.isActiveState.value) {
                                            val clampedT = morph.morphTState.value.coerceIn(0f, 1f)
                                            val rawFade = (1f - clampedT / 0.36f).coerceIn(0f, 1f)
                                            alpha = rawFade * rawFade * (3f - 2f * rawFade)
                                            val s = 0.96f + 0.04f * rawFade
                                            scaleX = s
                                            scaleY = s
                                            val y0 = morph.capturedTab0PlateauYPx.takeIf { it > 1f } ?: currentPlateauPx
                                            val curY = morph.currentPlateauYPx(y0, minPlateauPx)
                                            translationY = (curY - y0) * 0.26f
                                            translationX = 0f
                                        } else {
                                            alpha = 1f
                                            scaleX = 1f
                                            scaleY = 1f
                                            translationY = 0f
                                            translationX = (tabOvershootFractionState?.value ?: 0f) * size.width
                                        }
                                    }
                                    .drawWithContent {
                                        val activeMorph = homeShelfMorphState?.takeIf { it.isActiveState.value }
                                        val isTabSlide = pagerTransitioningState?.value == true
                                        if (activeMorph != null || isTabSlide) {
                                            if (activeMorph != null) {
                                                val clampedT = activeMorph.morphTState.value.coerceIn(0f, 1f)
                                                if (clampedT >= 0.36f) return@drawWithContent
                                            }
                                            val wPx = size.width.roundToInt()
                                            val hPx = size.height.roundToInt()
                                            val sig = recentRowBaseSig
                                            if (wPx > 0 && hPx > 0) {
                                                if (!recentRowCacheState.valid ||
                                                    recentRowCacheState.w != wPx ||
                                                    recentRowCacheState.h != hPx ||
                                                    recentRowCacheState.light != isLightTheme ||
                                                    recentRowCacheState.sig != sig
                                                ) {
                                                    recentRowMorphLayer.record(size = androidx.compose.ui.unit.IntSize(wPx, hPx)) {
                                                        this@drawWithContent.drawContent()
                                                    }
                                                    recentRowCacheState.valid = true
                                                    recentRowCacheState.w = wPx
                                                    recentRowCacheState.h = hPx
                                                    recentRowCacheState.light = isLightTheme
                                                    recentRowCacheState.sig = sig
                                                }
                                                drawLayer(recentRowMorphLayer)
                                                return@drawWithContent
                                            }
                                        }
                                        this@drawWithContent.drawContent()
                                    }
                                    .padding(
                                        top = lowerTopPad,
                                        bottom = dockPillTopFromBottom + 2.dp,
                                    ),
                            ) {
                                // Reserve vertical room for the floating Layer 1b "最近阅读" liquid glass capsule header
                                Spacer(modifier = Modifier.height((concentricInsetDp + capsuleHeightDp + 6.dp).coerceAtLeast(46.dp)))

                                if (activeBooks.isEmpty()) {
                                    if (isBooksLoading && books.isEmpty()) {
                                        Spacer(modifier = Modifier.fillMaxWidth().weight(1f))
                                    } else {
                                        // Borderless open-canvas empty placeholder on the pure Light/Dark lower stage
                                        // (never sample sharedWaterfallVitroBackdrop here — its GraphicsLayer ends above
                                        // the lower stage and would sample out-of-bounds black across the bottom half).
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                                .padding(horizontal = 28.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = "暂无最近阅读",
                                                    color = palette.text.copy(alpha = if (palette.isLight) 0.72f else 0.78f),
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Text(
                                                    text = "翻阅过的书籍将呈现于此",
                                                    color = palette.muted.copy(alpha = if (palette.isLight) 0.85f else 0.78f),
                                                    fontSize = 12.5.sp,
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f, fill = true)
                                            .padding(top = 4.dp)
                                            .onPlaced { coords ->
                                                val topY = coords.positionInRoot().y
                                                if (abs(flipBoxTopYInRootPx - topY) > 1f) {
                                                    flipBoxTopYInRootPx = topY
                                                }
                                            }
                                            .onSizeChanged { sz ->
                                                if (sz.height > 0 && stageBoxHeightPx != sz.height) {
                                                    stageBoxHeightPx = sz.height
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val stageAvailDp = with(density) {
                                            stageBoxHeightPx.takeIf { it > 0 }?.toDp()
                                                ?: (gallerySectionHeight - 62.dp)
                                        }.coerceAtLeast(148.dp)
                                        val screenW = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
                                        val slotWidthDp = ((screenW - 40.dp - 24.dp) / 3f).coerceIn(96.dp, 134.dp)
                                        val cardH = (stageAvailDp - 6.dp).coerceIn(146.dp, 212.dp)
                                        val (_, recentCoverHDp) = recentVerticalBookCoverDimensions(
                                            slotWidth = slotWidthDp,
                                            maxCardHeight = cardH,
                                        )
                                        val recentCoverHPx = with(density) { recentCoverHDp.toPx() }
                                        if (sharedRecentCoverBoundsState != null) {
                                            LaunchedEffect(flipBoxTopYInRootPx, recentCoverHPx, scrollState.value) {
                                                if (scrollState.value == 0 && flipBoxTopYInRootPx > 0f && recentCoverHPx > 1f) {
                                                    val target = Offset(
                                                        flipBoxTopYInRootPx,
                                                        flipBoxTopYInRootPx + recentCoverHPx,
                                                    )
                                                    val prev = sharedRecentCoverBoundsState.value
                                                    if (!prev.isSpecified ||
                                                        abs(prev.x - target.x) > 0.5f ||
                                                        abs(prev.y - target.y) > 0.5f
                                                    ) {
                                                        sharedRecentCoverBoundsState.value = target
                                                    }
                                                }
                                            }
                                        }
                                        val rowBaseTopProvider: () -> Float = { flipBoxTopYInRootPx }
                                        val zeroOffsetProvider: () -> Float = { 0f }
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.TopCenter,
                                        ) {
                                            RecentVerticalBookRow(
                                                books = activeBooks,
                                                baseIndex = 0,
                                                palette = palette,
                                                slotWidth = slotWidthDp,
                                                maxCardHeight = cardH,
                                                coverVersionTick = tick,
                                                rowTranslationYProvider = zeroOffsetProvider,
                                                rowBaseTopInRootProvider = rowBaseTopProvider,
                                                plateauYProvider = currentPlateauPxProvider,
                                                registerMorphAnchor = false,
                                                onLaunchBook = { target, bounds ->
                                                    launchBook(target, bounds, HeroLandingSlotKind.ReadingNowRecent)
                                                },
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }

                        val sharedChevronHost = LocalSharedPagerChevronHost.current
                        if (sharedChevronHost != null) {
                            androidx.compose.runtime.SideEffect {
                                sharedChevronHost.tab0.visible = false
                                sharedChevronHost.tab0.isFlipping = false
                                sharedChevronHost.tab0.onClick = {}
                            }
                        }

                        // Layer 1b (zIndex = 1.25f): Floating iOS 27 Vitro Chrome Liquid Glass "最近阅读" pill matching TopBar
                        val recentPillMorphLayer = rememberGraphicsLayer()
                        val recentPillCacheState = remember {
                            object {
                                var valid = false
                                var w = 0
                                var h = 0
                                var light = false
                                var sig = 0
                            }
                        }
                        val recentPillSig = ((activeBooks.size * 31 + surfaceMaterial.ordinal) * 31) +
                            (readingStyle.glassBlurLevel * 100f).roundToInt()
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(1.25f)
                                .graphicsLayer {
                                    val morph = homeShelfMorphState
                                    if (morph != null && morph.isActiveState.value) {
                                        val clampedT = morph.morphTState.value.coerceIn(0f, 1f)
                                        alpha = (1f - clampedT / 0.34f).coerceIn(0f, 1f)
                                        val y0 = morph.capturedTab0PlateauYPx.takeIf { it > 1f } ?: currentPlateauPx
                                        val curY = morph.currentPlateauYPx(y0, minPlateauPx)
                                        translationY = (curY - y0) * 0.55f
                                        translationX = 0f
                                    } else {
                                        alpha = 1f
                                        translationY = 0f
                                        translationX = (tabOvershootFractionState?.value ?: 0f) * size.width
                                    }
                                }
                                .drawWithContent {
                                    val activeMorph = homeShelfMorphState?.takeIf { it.isActiveState.value }
                                    val isTabSlide = pagerTransitioningState?.value == true
                                    if (activeMorph != null || isTabSlide) {
                                        if (activeMorph != null) {
                                            val clampedT = activeMorph.morphTState.value.coerceIn(0f, 1f)
                                            if (clampedT >= 0.34f) return@drawWithContent
                                        }
                                        val wPx = size.width.roundToInt()
                                        val hPx = size.height.roundToInt()
                                        if (wPx > 0 && hPx > 0) {
                                            if (!recentPillCacheState.valid ||
                                                recentPillCacheState.w != wPx ||
                                                recentPillCacheState.h != hPx ||
                                                recentPillCacheState.light != isLightTheme ||
                                                recentPillCacheState.sig != recentPillSig
                                            ) {
                                                recentPillMorphLayer.record(size = androidx.compose.ui.unit.IntSize(wPx, hPx)) {
                                                    this@drawWithContent.drawContent()
                                                }
                                                recentPillCacheState.valid = true
                                                recentPillCacheState.w = wPx
                                                recentPillCacheState.h = hPx
                                                recentPillCacheState.light = isLightTheme
                                                recentPillCacheState.sig = recentPillSig
                                            }
                                            drawLayer(recentPillMorphLayer)
                                            return@drawWithContent
                                        }
                                    }
                                    this@drawWithContent.drawContent()
                                },
                        ) {
                            val isolatedRecentPillBackdrop = if (useSeamlessWaterfallStage) {
                                rememberIsolatedVitroBackdrop(effectiveHomeBackdrop)
                            } else {
                                recentCardsBackdrop
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = lowerTopPad + concentricInsetDp, start = 20.dp, end = 20.dp)
                                    .then(
                                        if (useSeamlessWaterfallStage && effectiveHomeBackdrop != null && isolatedRecentPillBackdrop != null) {
                                            Modifier.drawBehind {
                                                com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                                                    from = effectiveHomeBackdrop,
                                                    to = isolatedRecentPillBackdrop,
                                                )
                                            }
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .then(
                                        if (isolatedRecentPillBackdrop != null) {
                                            Modifier.glassEffectContainer(spacing = 0.dp)
                                        } else {
                                            Modifier
                                        },
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Start,
                            ) {
                                val recentPillGlassHidden = false
                                val recentPillFlipHost = LocalHomeSearchFlipHost.current
                                val recentPillHaptics = LocalHapticFeedback.current
                                val pillStageAvailDp = with(density) {
                                    stageBoxHeightPx.takeIf { it > 0 }?.toDp()
                                        ?: (gallerySectionHeight - 62.dp)
                                }.coerceAtLeast(148.dp)
                                val screenWForPill = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
                                val pillSlotWidthDp = ((screenWForPill - 40.dp - 24.dp) / 3f).coerceIn(96.dp, 134.dp)
                                val pillCardH = (pillStageAvailDp - 6.dp).coerceIn(146.dp, 212.dp)
                                val (recentCoverWidthDp, _) = recentVerticalBookCoverDimensions(
                                    slotWidth = pillSlotWidthDp,
                                    maxCardHeight = pillCardH,
                                )
                                val unifiedDotColor = com.squartor.reader.ui.glass.ios27TopBarIndicatorDotColor(palette)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .height(capsuleHeightDp)
                                        .width(recentCoverWidthDp)
                                        .vitroInteractiveCard(
                                            shape = CircleShape,
                                            variant = Ios27GlassVariant.Chrome,
                                            palette = palette,
                                            style = readingStyle,
                                            backdrop = isolatedRecentPillBackdrop,
                                            disableVitroBackdrop = isolatedRecentPillBackdrop == null,
                                            verticalOnly = false,
                                            maxPullDp = 16.dp,
                                            useLayoutOffset = true,
                                            pressScaleTarget = 1.05f,
                                            showFingerHighlight = true,
                                            isHidden = recentPillGlassHidden,
                                            showFloatingCapsuleChrome = false,
                                            showFloatingCapsuleShadow = true,
                                            onClick = {
                                                recentPillHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                recentPillFlipHost?.showRecentReadingPageState?.value = true
                                            },
                                        )
                                        .then(
                                            if (powerSave) {
                                                Modifier.border(
                                                    width = 0.5.dp,
                                                    color = ios27ContrastBorderColor(palette),
                                                    shape = CircleShape,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .padding(start = 9.5.dp, end = 6.5.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(unifiedDotColor),
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "最近阅读",
                                        color = palette.text,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(modifier = Modifier.width(1.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = "查看全部最近阅读",
                                        tint = palette.text.copy(alpha = 0.62f),
                                        modifier = Modifier.size(15.dp),
                                    )
                                }

                                // 追更胶囊已移至首页右上角顶栏（日夜按钮左侧）
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(1.4f),
                        ) {
                        // Layer 2 (local zIndex = 0f): Dark Mode arch relief (Plan 2 Light Mode is borderless seamless watercolor)
                        val veilShadowColor = Color.Black
                        val veilPeakAlpha = 0.24f
                        val shadowDepthPx = with(density) { 12.dp.toPx() }
                        val edgeFadePx = with(density) { 28.dp.toPx() }
                        val edgeZeroPx = with(density) { 2.dp.toPx() }
                        val contourStrokeColor = Color.Black.copy(alpha = 0.38f)
                        val contourHighlightColor = Color.White.copy(alpha = 0.22f)
                        val shadowCache = remember(veilShadowColor, veilPeakAlpha, shadowDepthPx, edgeFadePx, edgeZeroPx) {
                            StageContourShadowCache(
                                color = veilShadowColor.copy(alpha = veilPeakAlpha),
                                depthPx = shadowDepthPx,
                                edgeFadePx = edgeFadePx,
                                edgeZeroPx = edgeZeroPx,
                            )
                        }
                        val contourStrokeBrushCache = remember(contourStrokeColor, contourHighlightColor, edgeFadePx, edgeZeroPx) {
                            StageContourStrokeBrushCache(
                                darkColor = contourStrokeColor,
                                lightColor = contourHighlightColor,
                                edgeFadePx = edgeFadePx,
                                edgeZeroPx = edgeZeroPx,
                            )
                        }
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(0f),
                        ) {
                            if (useSeamlessWaterfallStage || isLightTheme || powerSave || homeShelfMorphState?.isActiveState?.value == true || size.width <= 1f || size.height <= 1f) {
                                return@Canvas
                            }
                            val plateauY = currentPlateauPxProvider()
                            stageGeometryCache.ensureUpdated(
                                width = size.width,
                                plateauY = plateauY,
                                cornerR = stageCornerRadiusPx,
                            )
                            shadowCache.drawTo(
                                scope = this,
                                width = size.width,
                                contourPath = stageGeometryCache.contourPath,
                            )
                        }

                        // Layer 3 (local zIndex = 0.1f): Bright porcelain upper stage + single-pass Vitro backdrop
                        // 当根容器统一承载共享顶部瀑布流（rootHandlesTopWaterfall == true）时，跳过重复瀑布流与遮罩绘制，
                        // 保持上半区完全透明以便 Tab 0 ↔ Tab 1 切换时共享瀑布流纹丝不动，仅保留精致拱门轮廓线。
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(upperStageBackdropHeightDp)
                                .zIndex(0.1f),
                        ) {
                            if (!rootHandlesTopWaterfall) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (effectiveHomeBackdrop != null) {
                                                Modifier.glassBackdrop(effectiveHomeBackdrop)
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(upperArchStageShape)
                                            .background(upperStageColor),
                                    ) {
                                        ReadingNowTopWaterfallAmbient(
                                            bookIds = waterfallBookIds,
                                            palette = palette,
                                            versionTick = CoverAssetCache.waterfallVersionTick,
                                            heroGlow = heroGlow,
                                            secondaryGlow = secondaryGlow,
                                            flowTimeProvider = { flowSecondsState.floatValue },
                                            surfaceBgColor = upperStageColor,
                                            logicalHeightPx = maxHeightPx,
                                            pauseFlowProvider = { false },
                                        )
                                        StatusBarEdgeVeil(
                                            topInset = topInset,
                                            palette = palette,
                                            extraFadeDp = 14.dp,
                                            surfaceColor = upperStageColor,
                                            peakAlphaOverride = if (isLightTheme) 0.26f else 0.72f,
                                        )
                                    }
                                }
                            }
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                if (useSeamlessWaterfallStage || isLightTheme || homeShelfMorphState?.isActiveState?.value == true) return@Canvas
                                stageGeometryCache.ensureUpdated(
                                    width = size.width,
                                    plateauY = currentPlateauPxProvider(),
                                    cornerR = stageCornerRadiusPx,
                                )
                                contourStrokeBrushCache.ensureForWidth(size.width)
                                val darkStrokeBrush = contourStrokeBrushCache.darkBrush
                                val lightStrokeBrush = contourStrokeBrushCache.lightBrush
                                if (darkStrokeBrush != null && lightStrokeBrush != null) {
                                    drawPath(
                                        path = stageGeometryCache.contourPath,
                                        brush = darkStrokeBrush,
                                        style = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Butt),
                                    )
                                    translate(top = -0.9.dp.toPx()) {
                                        drawPath(
                                            path = stageGeometryCache.contourPath,
                                            brush = lightStrokeBrush,
                                            style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Butt),
                                        )
                                    }
                                }
                            }
                        }

                        // Layer 4 (local zIndex = 0.6f): Elevated upper stage foreground cards (Weekly + Hero sharing one Vitro container)
                        val footprintFadeStartPx = with(density) { 16.dp.toPx() }
                        val footprintFadeSpanPx = with(density) { 28.dp.toPx().coerceAtLeast(1f) }
                        val footprintScrollAlpha by remember(scrollState, footprintFadeStartPx, footprintFadeSpanPx) {
                            derivedStateOf {
                                val over = scrollState.value - footprintFadeStartPx
                                if (over <= 0f) 1f else (1f - over / footprintFadeSpanPx).coerceIn(0f, 1f)
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(0.6f)
                                .graphicsLayer {
                                    translationX = (tabOvershootFractionState?.value ?: 0f) * size.width
                                }
                                .then(if (isCompactScroll) Modifier.verticalScroll(scrollState) else Modifier)
                                .padding(top = contentTopClearance),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onSizeChanged { sz ->
                                        if (sz.height > 0 && abs(measuredUpperCardsSpanPx - sz.height.toFloat()) > 1f) {
                                            measuredUpperCardsSpanPx = sz.height.toFloat()
                                        }
                                    },
                            ) {
                            val sharedChromeForFootprint = com.squartor.reader.LocalSharedTopChromeHost.current
                            if (sharedChromeForFootprint != null) {
                                androidx.compose.runtime.SideEffect {
                                    sharedChromeForFootprint.tab0FootprintMorphContent = {
                                        TopReadingFootprintCard(
                                            palette = palette,
                                            backdrop = null,
                                            accentColor = heroAccent,
                                            todaySeconds = todaySeconds,
                                            weekSeconds = weekSeconds,
                                            monthSeconds = monthSeconds,
                                            weekDailySeconds = weekDailySeconds,
                                            todayWeekday = todayWeekday,
                                            finishedCount = finishedCount,
                                            totalBooks = books.size,
                                            cardHeight = footprintHeight,
                                            scale = 1f,
                                            contentAlpha = 1f,
                                            suppressGlassShell = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    sharedChromeForFootprint.tab0FootprintContentSignature =
                                        (((weekSeconds * 31 + monthSeconds) * 31 + todaySeconds) * 31 + finishedCount) * 31 + books.size
                                }
                            }
                            val isolatedFootprintBackdrop = com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop(effectiveHomeBackdrop)
                            val isolatedHeroBackdrop = com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop(effectiveHomeBackdrop)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(1f)
                                    .onSizeChanged { sz ->
                                        if (sz.height > 0 && homeShelfMorphState != null && !homeShelfMorphState.isActiveState.value) {
                                            homeShelfMorphState.tab0FootprintHeightPx = sz.height.toFloat()
                                        }
                                    }
                                    .drawWithContent {
                                        if (homeShelfMorphState?.isActiveState?.value == true) return@drawWithContent
                                        com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                                            from = effectiveHomeBackdrop,
                                            to = isolatedFootprintBackdrop,
                                        )
                                        this@drawWithContent.drawContent()
                                    },
                            ) {
                                TopReadingFootprintCard(
                                    palette = palette,
                                    backdrop = isolatedFootprintBackdrop,
                                    accentColor = heroAccent,
                                    todaySeconds = todaySeconds,
                                    weekSeconds = weekSeconds,
                                    monthSeconds = monthSeconds,
                                    weekDailySeconds = weekDailySeconds,
                                    todayWeekday = todayWeekday,
                                    finishedCount = finishedCount,
                                    totalBooks = books.size,
                                    cardHeight = footprintHeight,
                                    scale = 1f,
                                    contentAlpha = footprintScrollAlpha,
                                    isGlassHidden = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp),
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            val heroFadeLiftPx = with(density) { 26.dp.toPx() }
                            val heroMorphLayer = rememberGraphicsLayer()
                            val heroCacheState = remember {
                                object {
                                    var valid = false
                                    var w = 0
                                    var h = 0
                                    var light = false
                                    var sig = 0
                                    var flowSec = Float.NaN
                                }
                            }
                            val heroBaseSig = (((((heroBook?.id.hashCode() * 31 + tick) * 31 + ((heroBook?.progress ?: 0.0) * 1000).toInt()) * 31 +
                                (heroBook?.lastReadAtMillis ?: 0L).hashCode()) * 31 + surfaceMaterial.ordinal) * 31) +
                                (readingStyle.glassBlurLevel * 100f).roundToInt()
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .height(heroHeight)
                                    .graphicsLayer {
                                        if (homeShelfMorphState?.isActiveState?.value == true) {
                                            val clampedT = homeShelfMorphState.morphTState.value.coerceIn(0f, 1f)
                                            val vanishP = (clampedT / 0.44f).coerceIn(0f, 1f)
                                            val inv = 1f - vanishP
                                            alpha = inv * inv * (3f - 2f * inv)
                                            val s = 1f - 0.06f * vanishP
                                            scaleX = s
                                            scaleY = s
                                            translationY = -heroFadeLiftPx * vanishP
                                        } else {
                                            alpha = 1f
                                            scaleX = 1f
                                            scaleY = 1f
                                            translationY = 0f
                                        }
                                    }
                                    .drawWithContent {
                                        com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                                            from = effectiveHomeBackdrop,
                                            to = isolatedHeroBackdrop,
                                        )
                                        val morph = homeShelfMorphState
                                        if (morph != null && morph.isActiveState.value) {
                                            val clampedT = morph.morphTState.value.coerceIn(0f, 1f)
                                            if (clampedT >= 0.44f) return@drawWithContent
                                            val wPx = size.width.roundToInt()
                                            val hPx = size.height.roundToInt()
                                            val sig = heroBaseSig
                                            if (wPx > 0 && hPx > 0) {
                                                val curFlow = flowSecondsState.floatValue
                                                val needRecord = !heroCacheState.valid ||
                                                    heroCacheState.w != wPx ||
                                                    heroCacheState.h != hPx ||
                                                    heroCacheState.light != isLightTheme ||
                                                    heroCacheState.sig != sig
                                                if (needRecord) {
                                                    heroMorphLayer.record(size = androidx.compose.ui.unit.IntSize(wPx, hPx)) {
                                                        this@drawWithContent.drawContent()
                                                    }
                                                    heroCacheState.valid = true
                                                    heroCacheState.w = wPx
                                                    heroCacheState.h = hPx
                                                    heroCacheState.light = isLightTheme
                                                    heroCacheState.sig = sig
                                                    heroCacheState.flowSec = curFlow
                                                }
                                                drawLayer(heroMorphLayer)
                                                return@drawWithContent
                                            }
                                        }
                                        this@drawWithContent.drawContent()
                                    },
                            ) {
                                if (heroBook == null) {
                                    if (isBooksLoading) {
                                        Spacer(modifier = Modifier.fillMaxSize())
                                    } else {
                                        EmptyStageCard(
                                            palette = palette,
                                            backdrop = isolatedHeroBackdrop,
                                            title = "开启你的静谧阅读时光",
                                            subtitle = "前往「书架」导入 TXT 或 EPUB 书籍，正在阅读的书会置顶呈现在这里。",
                                            scale = 1f,
                                            onColorWash = isLightTheme,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                } else {
                                    val heroGlassHidden = false
                                    ContinueHeroCard(
                                        book = heroBook,
                                        palette = palette,
                                        backdrop = isolatedHeroBackdrop,
                                        actionPalette = heroActionPalette,
                                        cardHeight = heroHeight,
                                        scale = 1f,
                                        modifier = Modifier.fillMaxSize(),
                                        coverVersionTick = tick,
                                        bookStats = bookStats,
                                        isGlassHidden = heroGlassHidden,
                                        suppressBookSwitchAnimation = !resolvedIsVisibleState.value ||
                                            (pagerTransitioningState?.value ?: staticPagerTransitioning),
                                        onLaunchBook = { target, bounds ->
                                            launchBook(target, bounds, HeroLandingSlotKind.ReadingNowHero)
                                        },
                                    )
                                }
                            }
                            }
                        }
                        } // Close Offscreen Upper Stage Layer 2..4 so Layer 5 (TopBar/ThemeOrb) stays an independent RenderNode

                        // Layer 5 (zIndex = 1.6f): Floating iOS 27 TopBar isolated from cards & Upper Stage Offscreen layer
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(1.6f)
                                .graphicsLayer(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .padding(top = topBarTopPad, start = 20.dp, end = 20.dp),
                            ) {
                                ReadingNowSharedTopBarBridge(
                                    scrollState = scrollState,
                                    collapseThresholdPx = collapseThresholdPx,
                                    isCompactScroll = isCompactScroll,
                                    palette = palette,
                                    backdrop = effectiveHomeBackdrop,
                                    accentColor = com.squartor.reader.ui.glass.ios27TopBarIndicatorDotColor(palette),
                                    heroBook = heroBook,
                                    readingCount = readingBooks.size,
                                    buttonRevealProgress = themeRevealButtonProgress,
                                    leftPillHidden = leftSheetCommittedPresenting,
                                    leftPillVisibilityProvider = { leftSheetCommittedOrbVisState.floatValue },
                                    onLeftAnchorBounds = { leftAnchorBounds = it },
                                    onToggleStyleSheet = { showStyleSheet = !showStyleSheet },
                                    onToggleBrightness = onToggleBrightness,
                                )
                            }
                        }

                        // Layer 6: Root-level iOS 27 VitroGlassPopoverMenu list (matching Shelf top-right drill-in menus 1:1)
                        val useWashPopoverInk = isLightTheme && surfaceMaterial.usesRealtimeBackdrop && !powerSave
                        val styleMenuBackdrop = if (!surfaceMaterial.usesRealtimeBackdrop || powerSave) {
                            null
                        } else {
                            rootVitroBackdrop ?: effectiveHomeBackdrop
                        }
                        val styleHaptics = LocalHapticFeedback.current
                        val activeFilter = readingStyle.activeWaterfallFilter(isLightTheme)
                        val activeTransition = readingStyle.activeWaterfallTransitionStyle(isLightTheme)
                        val styleMenuItems = remember(
                            isLightTheme,
                            activeFilter,
                            activeTransition,
                            styleHaptics,
                            onSelectWaterfallFilter,
                            onSelectWaterfallTransitionStyle,
                        ) {
                            listOf(
                                VitroGlassPopoverItem(
                                    label = "瀑布流滤镜",
                                    icon = Icons.Rounded.FormatPaint,
                                    subItems = LightWaterfallFilter.entriesFor(isLightTheme).map { mode ->
                                        VitroGlassPopoverItem(
                                            label = mode.label,
                                            selected = activeFilter == mode,
                                            onClick = {
                                                styleHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectWaterfallFilter(isLightTheme, mode)
                                            },
                                        )
                                    },
                                ),
                                VitroGlassPopoverItem(
                                    label = "过渡光幕",
                                    icon = Icons.Rounded.AutoAwesomeMotion,
                                    subItems = LightWaterfallTransitionStyle.entries.map { mode ->
                                        VitroGlassPopoverItem(
                                            label = mode.label,
                                            selected = activeTransition == mode,
                                            onClick = {
                                                styleHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectWaterfallTransitionStyle(isLightTheme, mode)
                                            },
                                        )
                                    },
                                ),
                            )
                        }
                        val tab0Wash = remember(palette.primary) { computeLightColorWashPalette(palette.primary) }
                        val styleMenuPalette = remember(palette, useWashPopoverInk, tab0Wash) {
                            if (!useWashPopoverInk) {
                                palette
                            } else {
                                // 1:1 unified with Tab 0 capsule & cards: luminous white ink + soft pastel theme accent
                                palette.copy(
                                    primary = lerpColor(Color.White, palette.primary, 0.34f),
                                    text = tab0Wash.inkPrimary,
                                    muted = tab0Wash.inkSecondary,
                                )
                            }
                        }
                        val styleMenuTint = remember(useWashPopoverInk, tab0Wash, readingStyle.glassBlurLevel, activeFilter) {
                            if (useWashPopoverInk) {
                                tab0Wash.glassTintForBlur(readingStyle.glassBlurLevel, activeFilter)
                            } else {
                                Color.Unspecified
                            }
                        }
                        val styleMenuTextShadow = remember(useWashPopoverInk, tab0Wash) {
                            if (useWashPopoverInk) washLegibleTextShadow(tab0Wash, subtle = true) else null
                        }
                        VitroGlassPopoverMenu(
                            visible = showStyleSheet,
                            anchorBoundsInRoot = leftAnchorBounds,
                            items = styleMenuItems,
                            palette = styleMenuPalette,
                            onDismiss = { showStyleSheet = false },
                            backdrop = styleMenuBackdrop,
                            width = 208.dp,
                            anchorCornerDp = 22.dp,
                            anchorIcon = null,
                            tintOverride = styleMenuTint,
                            saturationOverride = if (useWashPopoverInk) 1.03f else Float.NaN,
                            textShadow = styleMenuTextShadow,
                            onPresentingChanged = { leftSheetRawPresentingState.value = it },
                            onOrbVisibilityChanged = { leftSheetRawOrbVisState.floatValue = it },
                        )
                    }
                }
                    } // close front drawWithContent Box
                    // Scheme 1A: Rounded thick-card 3D lighting (bevel shading + sweeping specular sheen + 4dp rotating glass edge)
                    Spacer(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                val t = homeFlipProgressState.value.coerceIn(0f, 1f)
                                if (t <= 0.0015f || t >= 0.5f) return@drawBehind
                                val lift = sin(t * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                                val angleFrac = (t * 2f).coerceIn(0f, 1f)
                                val bevelDark = (if (!isLightTheme) 0.22f else 0.11f) * angleFrac * angleFrac
                                if (bevelDark > 0.002f) {
                                    drawRect(Color.Black.copy(alpha = bevelDark))
                                }
                                // Sweeping soft specular light band across card face as it tilts
                                val sheenCenterX = size.width * (1.15f - angleFrac * 1.30f)
                                val sheenHalfW = size.width * 0.38f
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.White.copy(alpha = (if (!isLightTheme) 0.11f else 0.18f) * lift),
                                            Color.Transparent,
                                        ),
                                        start = Offset(sheenCenterX - sheenHalfW, 0f),
                                        end = Offset(sheenCenterX + sheenHalfW, size.height * 0.35f),
                                    ),
                                )
                                // Simulated 4dp 3D thick edge along the advancing right edge
                                val edgeW = (4.5f * flipDensityVal * angleFrac).coerceAtLeast(1f)
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.White.copy(alpha = (if (!isLightTheme) 0.24f else 0.42f) * lift),
                                        ),
                                        startX = size.width - edgeW * 2.2f,
                                        endX = size.width,
                                    ),
                                    topLeft = Offset(size.width - edgeW * 2.2f, 0f),
                                    size = Size(edgeW * 2.2f, size.height),
                                )
                            },
                    )
                } // close Front face Box

                // Back face (`漫画 / 轻小说`): 1:1 StatsScreen 2A Specular 3D Card Flip +90° -> 0°
                if (hasEverMountedSearchBackFace) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .layout { measurable, constraints ->
                                val p = measurable.measure(constraints)
                                layout(p.width, p.height) {
                                    if (backFaceInLayoutState.value) {
                                        p.place(0, 0)
                                    } else {
                                        p.place(-10000, -10000)
                                    }
                                }
                            }
                            .graphicsLayer {
                                val t = homeFlipProgressState.value.coerceIn(0f, 1f)
                                if (t < 0.5f) {
                                    alpha = 0f
                                    rotationY = 90f
                                    rotationX = 0f
                                    scaleX = 0.875f
                                    scaleY = 0.875f
                                    clip = false
                                    shape = RectangleShape
                                } else if (t >= 0.9985f) {
                                    alpha = 1f
                                    rotationY = 0f
                                    rotationX = 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                    cameraDistance = 15f * flipDensityVal
                                    clip = false
                                    shape = RectangleShape
                                } else {
                                    val lift = sin(t * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                                    val s = 1f - 0.125f * lift
                                    alpha = 1f
                                    rotationY = 180f * (1f - t)
                                    rotationX = -2.5f * lift
                                    scaleX = s
                                    scaleY = s
                                    cameraDistance = 15f * flipDensityVal
                                    clip = true
                                    shape = flipCardShape
                                }
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContent {
                                    val t = homeFlipProgressState.value.coerceIn(0f, 1f)
                                    // Back face is already placed at (-10000,-10000) with alpha=0f when t<0.5f;
                                    // skip drawing invisible search face while Home front face is visible.
                                    if (t < 0.5f) return@drawWithContent
                                    if (t in 0.0015f..0.9985f) {
                                        val wPx = size.width.roundToInt()
                                        val hPx = size.height.roundToInt()
                                        if (wPx > 0 && hPx > 0) {
                                            val sz = IntSize(wPx, hPx)
                                            if (!flipCacheState.backRecorded ||
                                                flipCacheState.backDirty ||
                                                flipCacheState.backSize != sz ||
                                                flipCacheState.backIsLight != isLightTheme
                                            ) {
                                                val recW = ((wPx * 3) / 4).coerceAtLeast(1)
                                                val recH = ((hPx * 3) / 4).coerceAtLeast(1)
                                                val recSz = IntSize(recW, recH)
                                                val sx = recW.toFloat() / wPx.toFloat()
                                                val sy = recH.toFloat() / hPx.toFloat()
                                                backFlipCacheLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                                backFlipCacheLayer.record(size = recSz) {
                                                    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                                                        this@drawWithContent.drawContent()
                                                    }
                                                }
                                                flipCacheState.backRecorded = true
                                                flipCacheState.backDirty = false
                                                flipCacheState.backSize = sz
                                                flipCacheState.backRecSize = recSz
                                                flipCacheState.backIsLight = isLightTheme
                                            }
                                            val lift = sin(t * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                                            val cornerPx = (32f * lift) * flipDensityVal
                                            drawRect(palette.unifiedCanvasBackground)
                                            drawRect(
                                                brush = flipBackTopSkylightBrush,
                                                topLeft = Offset.Zero,
                                                size = Size(size.width, flipTopSkylightPx),
                                            )
                                            flipBottomGlowBrush?.let { glowBrush ->
                                                val glowTop = (size.height - flipBottomGlowPx).coerceAtLeast(0f)
                                                withTransform({ translate(top = glowTop) }) {
                                                    drawRect(brush = glowBrush, size = Size(size.width, flipBottomGlowPx))
                                                }
                                            }
                                            val recSz = flipCacheState.backRecSize
                                            if (recSz.width > 0 && recSz.height > 0 && recSz != sz) {
                                                scale(
                                                    scaleX = wPx.toFloat() / recSz.width.toFloat(),
                                                    scaleY = hPx.toFloat() / recSz.height.toFloat(),
                                                    pivot = Offset.Zero,
                                                ) {
                                                    drawLayer(backFlipCacheLayer)
                                                }
                                            } else {
                                                drawLayer(backFlipCacheLayer)
                                            }
                                            val strokePx = flipRimStroke.width
                                            drawRoundRect(
                                                brush = flipRimBrush,
                                                topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                                                size = Size(size.width - strokePx, size.height - strokePx),
                                                cornerRadius = CornerRadius(cornerPx, cornerPx),
                                                alpha = lift,
                                                style = flipRimStroke,
                                            )
                                            return@drawWithContent
                                        }
                                    }
                                    drawContent()
                                },
                        ) {
                            ReadingNowOnlineComicSearchFace(
                                palette = palette,
                                libraryBooks = books,
                                onOpenBook = stableSearchFaceOpenBook,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    val t = homeFlipProgressState.value.coerceIn(0f, 1f)
                                    if (t < 0.5f || t >= 0.9985f) return@drawBehind
                                    val lift = sin(t * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                                    val angleFrac = ((1f - t) * 2f).coerceIn(0f, 1f)
                                    val bevelDark = (if (!isLightTheme) 0.22f else 0.11f) * angleFrac * angleFrac
                                    if (bevelDark > 0.002f) {
                                        drawRect(Color.Black.copy(alpha = bevelDark))
                                    }
                                    // Sweeping specular sheen as back card turns flat to viewer
                                    val sheenCenterX = size.width * (angleFrac * 1.30f - 0.15f)
                                    val sheenHalfW = size.width * 0.38f
                                    drawRect(
                                        brush = Brush.linearGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                Color.White.copy(alpha = (if (!isLightTheme) 0.11f else 0.18f) * lift),
                                                Color.Transparent,
                                            ),
                                            start = Offset(sheenCenterX - sheenHalfW, 0f),
                                            end = Offset(sheenCenterX + sheenHalfW, size.height * 0.35f),
                                        ),
                                    )
                                    // Simulated 4dp 3D thick edge along the incoming left edge
                                    val edgeW = (4.5f * flipDensityVal * angleFrac).coerceAtLeast(1f)
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = (if (!isLightTheme) 0.24f else 0.42f) * lift),
                                                Color.Transparent,
                                            ),
                                            startX = 0f,
                                            endX = edgeW * 2.2f,
                                        ),
                                        topLeft = Offset.Zero,
                                        size = Size(edgeW * 2.2f, size.height),
                                    )
                                },
                        )
                    }
                }
            }
        }
    }
}

private const val READING_NOW_FILTER_BADGE_LABEL = "背景滤镜"

@Composable
private fun ReadingNowSharedTopBarBridge(
    scrollState: androidx.compose.foundation.ScrollState,
    collapseThresholdPx: Float,
    isCompactScroll: Boolean,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    accentColor: Color,
    heroBook: BookEntry?,
    readingCount: Int,
    buttonRevealProgress: Float,
    leftPillHidden: Boolean,
    leftPillVisibilityProvider: () -> Float,
    onLeftAnchorBounds: (Rect) -> Unit,
    onToggleStyleSheet: () -> Unit,
    onToggleBrightness: (Offset) -> Unit,
) {
    val isCollapsed by remember(scrollState, collapseThresholdPx, isCompactScroll) {
        derivedStateOf {
            isCompactScroll || scrollState.value > collapseThresholdPx * 0.72f
        }
    }
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    if (sharedTopChromeHost != null) {
        androidx.compose.runtime.SideEffect {
            sharedTopChromeHost.tab0AccentColor = accentColor
            sharedTopChromeHost.tab0BadgeText = READING_NOW_FILTER_BADGE_LABEL
            sharedTopChromeHost.tab0Collapsed = isCollapsed
            sharedTopChromeHost.tab0ButtonRevealProgress = buttonRevealProgress
            sharedTopChromeHost.tab0LeftPillHidden = leftPillHidden
            sharedTopChromeHost.tab0LeftPillVisibilityProvider = leftPillVisibilityProvider
            sharedTopChromeHost.tab0OnLeftAnchorBounds = onLeftAnchorBounds
            sharedTopChromeHost.tab0OnToggleStyleSheet = onToggleStyleSheet
            sharedTopChromeHost.tab0OnToggleBrightness = onToggleBrightness
        }
        DisposableEffect(sharedTopChromeHost) {
            onDispose {
                sharedTopChromeHost.tab0LeftPillHidden = false
                sharedTopChromeHost.tab0LeftPillVisibilityProvider = null
            }
        }
        return
    }
    ReadingNowTopBarOverlay(
        scrollState = scrollState,
        collapseThresholdPx = collapseThresholdPx,
        isCompactScroll = isCompactScroll,
        palette = palette,
        backdrop = backdrop,
        accentColor = accentColor,
        heroBook = heroBook?.copy(shelfName = READING_NOW_FILTER_BADGE_LABEL),
        readingCount = readingCount,
        buttonRevealProgress = buttonRevealProgress,
        leftPillHidden = leftPillHidden,
        leftPillVisibilityProvider = leftPillVisibilityProvider,
        onLeftAnchorBounds = onLeftAnchorBounds,
        onToggleStyleSheet = onToggleStyleSheet,
        onToggleBrightness = onToggleBrightness,
    )
}
