package com.squartor.reader.ui.screens

import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.RoundedCorner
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.squartor.reader.model.AmbientGlowSource
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.BookCoverView
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GeminiCornerGlowBrushCache
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LiquidGlassDraggableCircleButton
import com.squartor.reader.ui.glass.LocalAmbientFlowSeconds
import com.squartor.reader.ui.glass.LocalAmbientGlowColors
import com.squartor.reader.ui.glass.LocalAmbientGlowColorsState
import com.squartor.reader.ui.glass.LocalAppBrightnessMode
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalDockCenterIconCenterXPxState
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalPagerTransitioning
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingNowRecentCoverBoundsPxState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.OklabSpace
import com.squartor.reader.ui.glass.ios27ContrastBorderColor
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.drawGeminiCornerAmbientGlow
import com.squartor.reader.ui.glass.rememberAmbientFlowSeconds
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.glassEffectContainer
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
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
            var recentBooks: List<BookEntry> = emptyList()
            var readingBooks: List<BookEntry> = emptyList()
            var heroBook: BookEntry? = null
            var galleryBooks: List<BookEntry> = emptyList()
            var finishedCount: Int = 0
            var waterfallBookIds: List<String> = emptyList()
        }
    }
    val latestIsVisibleParam = rememberUpdatedState(isVisible)
    val resolvedIsVisibleState = remember(isVisibleState) {
        isVisibleState ?: latestIsVisibleParam
    }
    val latestIsActiveParam = rememberUpdatedState(isActive)
    val resolvedIsActiveState = remember(isActiveState) {
        isActiveState ?: latestIsActiveParam
    }
    if (homeDataCache.lastBooks !== books) {
        val sortedRecent = books.sortedWith { a, b ->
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
        val nextReading = sortedRecent.filter { it.progress > 0.0 }
        val nextHero = sortedRecent.firstOrNull { it.lastReadAtMillis != null }
            ?: sortedRecent.firstOrNull { it.progress > 0.0 }
            ?: sortedRecent.firstOrNull()
        val nextGallery = if (nextHero == null) {
            emptyList()
        } else {
            val candidates = sortedRecent.filter { it.id != nextHero.id }
            val picked = ArrayList<BookEntry>(6)
            val seenUnreadKeys = HashSet<String>()
            // 1. Prefer books the user actually read/opened
            for (book in candidates) {
                if (book.lastReadAtMillis == null && book.progress <= 0.0) continue
                picked.add(book)
                if (picked.size >= 6) break
            }
            // 2. Backfill remaining slots with unread books, deduplicating identical title/author pairs
            if (picked.size < 6) {
                for (book in candidates) {
                    if (book.lastReadAtMillis != null || book.progress > 0.0) continue
                    val dedupKey = "${cleanBookTitle(book.title).trim().lowercase()}|${book.author.trim().lowercase()}"
                    if (seenUnreadKeys.add(dedupKey)) {
                        picked.add(book)
                        if (picked.size >= 6) break
                    }
                }
            }
            picked.ifEmpty { listOf(nextHero) }
        }
        val nextFinished = books.count { it.progress >= 1.0 }
        val nextWaterfallIds = sortedRecent.filter { it.coverPath != null }.take(24).map { it.id }
        homeDataCache.lastBooks = books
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
    val todayWeekday = remember { LocalDate.now().dayOfWeek.value }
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
    val dockBottom = (navBarBottom.value * 0.65f + 16f).coerceIn(24f, 32f).dp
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
    val density = LocalDensity.current

    fun launchBook(book: BookEntry, coverBounds: Rect?) {
        if (launchTracker != null) {
            launchTracker(book, coverBounds)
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
        val heroAccent = rememberAnimatedHeroColor(
            target = targetHeroAccent,
            isLight = palette.isLight,
            isVisibleState = resolvedIsVisibleState,
        )
        val targetActionPalette = remember(rawHeroAccent, hasBookSpecificAccent, palette) {
            deriveHeroActionPalette(
                rawColor = if (hasBookSpecificAccent) rawHeroAccent else palette.primary,
                fallbackPrimary = palette.primary,
                isLight = palette.isLight,
            )
        }
        val heroActionPalette = rememberAnimatedHeroActionPalette(
            target = targetActionPalette,
            isLight = palette.isLight,
            isVisibleState = resolvedIsVisibleState,
        )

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
        val homeDockBackdrop = if (powerSave || rootHandlesBottomAmbient) null else homeBackdrop
        val cardBlurBackdrop = rememberGlassBackdrop()
        val effectiveHomeBackdrop = if (powerSave) null else cardBlurBackdrop
        val recentCardsBackdrop = if (powerSave) null else rememberGlassBackdrop()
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
        val heroGlow = heroGlowAnim.value
        val secondaryGlow = secondaryGlowAnim.value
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
        val upperStageColor = remember(isLightTheme, palette.background) {
            if (isLightTheme) {
                Color.White
            } else {
                lerpColor(palette.background, Color.White, 0.055f)
            }
        }
        val statusScrimColor = upperStageColor
        val statusScrimPeak = if (isLightTheme) 0.78f else 0.72f
        val statusScrimBrush = remember(statusScrimColor, statusScrimPeak) {
            Brush.verticalGradient(
                0.00f to statusScrimColor.copy(alpha = statusScrimPeak),
                0.55f to statusScrimColor.copy(alpha = statusScrimPeak * 0.45f),
                1.00f to statusScrimColor.copy(alpha = 0f),
            )
        }
        val stageGeomDensity = LocalDensity.current
        val maxHeightPx = with(stageGeomDensity) { maxHeight.toPx() }
        val upperStageBackdropHeightDp = upperPlateauBaseDp + stageCornerRadiusDp + 12.dp
        var isRecentDragging by remember { mutableStateOf(false) }
        var isRecentRebounding by remember { mutableStateOf(false) }
        var transitioningFromPage by remember { mutableStateOf<Int?>(null) }
        val isRecentMotionActiveState = remember {
            derivedStateOf {
                isRecentDragging || isRecentRebounding || transitioningFromPage != null
            }
        }
        val latestOnVisualStateChanged by rememberUpdatedState(onVisualStateChanged)

        CompositionLocalProvider(
            LocalVitroBackdrop provides effectiveHomeBackdrop,
            LocalGlassDarkTheme provides !isLightTheme,
            LocalOverscrollFactory provides null,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Bottom ambient corner glow when standalone; inside MainActivity, root owns bottom glow + Dock backdrop.
                IsolatedAmbientGlassContainer(
                    backdrop = homeDockBackdrop,
                    paletteBackgroundColor = palette.background,
                    renderAmbientBackground = !rootHandlesBottomAmbient,
                    skipCornerGlowAndIsolation = rootHandlesBottomAmbient && effectiveHomeBackdrop != null,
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
                    val currentPlateauPxProvider: () -> Float = {
                        (upperPlateauBasePx - scrollState.value.toFloat()).coerceAtLeast(minPlateauPx)
                    }
                    val stageGeometryCache = remember { UpperArchGeometryCache() }
                    val upperArchStageShape = remember(stageCornerRadiusPx, stageGeometryCache) {
                        object : Shape {
                            override fun createOutline(
                                size: Size,
                                layoutDirection: LayoutDirection,
                                density: Density,
                            ): Outline {
                                stageGeometryCache.ensureUpdated(
                                    width = size.width,
                                    plateauY = currentPlateauPxProvider(),
                                    cornerR = stageCornerRadiusPx,
                                )
                                return Outline.Generic(stageGeometryCache.archPath)
                            }
                        }
                    }

                    val readingStyle = LocalReadingStyle.current
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Layer 1a (zIndex = 0.2f): Pure clean lower stage + vertical page-flipping portrait "最近阅读" shelf
                        // NOTE: Unclipped at top & bottom so upward pages pass behind Layer 3 upper stage
                        // and incoming adjacent groups follow the finger directly for live preview.
                        val latestOnRecentRowDragLockChanged by rememberUpdatedState(onRecentRowDragLockChanged)
                        LaunchedEffect(Unit) {
                            snapshotFlow { isRecentMotionActiveState.value }.collect { active ->
                                latestOnRecentRowDragLockChanged(active)
                            }
                        }
                        DisposableEffect(Unit) {
                            onDispose {
                                latestOnRecentRowDragLockChanged(false)
                            }
                        }

                        val galleryPages = remember(galleryBooks) { galleryBooks.chunked(3) }
                        val totalPages = galleryPages.size
                        var settledPage by rememberSaveable { mutableIntStateOf(0) }
                        LaunchedEffect(totalPages, heroBook?.id) {
                            if (totalPages == 0) {
                                settledPage = 0
                            } else if (settledPage >= totalPages) {
                                settledPage = 0
                            }
                        }
                        LaunchedEffect(heroBook?.id) {
                            settledPage = 0
                        }

                        var transitionDirection by remember { mutableIntStateOf(0) }
                        var transitionStartOffsetPx by remember { mutableFloatStateOf(0f) }
                        var transitionInStartOffsetPx by remember { mutableFloatStateOf(0f) }
                        val dragOffsetState = remember { mutableFloatStateOf(0f) }
                        var reboundJob by remember { mutableStateOf<Job?>(null) }
                        var activeFlipJob by remember { mutableStateOf<Job?>(null) }
                        var activeFlipToken by remember { mutableIntStateOf(0) }
                        var catchBaseOffsetPx by remember { mutableFloatStateOf(0f) }
                        var catchGapCorrectionPx by remember { mutableFloatStateOf(0f) }
                        val flipProgress = remember { FloatAnimatable(1f) }
                        val shelfScope = rememberCoroutineScope()
                        val shelfHaptics = LocalHapticFeedback.current
                        var stageBoxHeightPx by remember { mutableIntStateOf(0) }
                        val fallbackFlipTopPx = with(density) { (upperPlateauBaseDp + 46.dp).toPx() }
                        var flipBoxTopYInRootPx by remember(fallbackFlipTopPx) {
                            mutableFloatStateOf(fallbackFlipTopPx)
                        }
                        // [0] rowPitchPx, [1] travelOutPx, [2] travelInPx, [3] cardHPx, [4] dockTopLocalPx, [5] plateauLocalYPx
                        val dragMetricsRef = remember {
                            with(density) {
                                floatArrayOf(
                                    192.dp.toPx(),
                                    280.dp.toPx(),
                                    320.dp.toPx(),
                                    172.dp.toPx(),
                                    260.dp.toPx(),
                                    (-46).dp.toPx(),
                                )
                            }
                        }
                        val previewBridgeUpPx = with(density) { 88.dp.toPx().coerceAtLeast(1f) }
                        val previewBridgeDownPx = with(density) { 44.dp.toPx().coerceAtLeast(1f) }
                        val previewEdgeMarginPx = with(density) { 4.dp.toPx() }
                        fun computePreviewOffsetPx(pullPx: Float, dir: Int): Float {
                            val pitchPx = dragMetricsRef[0].coerceAtLeast(1f)
                            val travelIn = dragMetricsRef[2]
                            val cardHPx = dragMetricsRef[3]
                            val plateauLocalYPx = dragMetricsRef[5]
                            return if (dir > 0) {
                                // Always enter strictly from completely below the physical bottom screen edge (`travelIn`).
                                val startAnchorUp = maxOf(pitchPx, travelIn)
                                val extraGap = (startAnchorUp - pitchPx).coerceAtLeast(0f)
                                val merge = ((-pullPx) / previewBridgeUpPx).coerceIn(0f, 1f)
                                val remainExtra = extraGap * (1f - merge) * (1f - merge)
                                pullPx + pitchPx + remainExtra
                            } else {
                                val startAnchorDown = minOf(-pitchPx, plateauLocalYPx - cardHPx - previewEdgeMarginPx)
                                val extraTuck = (-pitchPx - startAnchorDown).coerceAtLeast(0f)
                                val merge = (pullPx / previewBridgeDownPx).coerceIn(0f, 1f)
                                val remainExtra = extraTuck * (1f - merge) * (1f - merge)
                                pullPx - pitchPx - remainExtra
                            }
                        }
                        fun computeAdjustedPreviewOffsetPx(pullPx: Float, dir: Int): Float {
                            val raw = computePreviewOffsetPx(pullPx, dir)
                            val correction = catchGapCorrectionPx
                            if (abs(correction) <= 0.5f) return raw
                            val decay = (1f - (abs(pullPx - catchBaseOffsetPx) / previewBridgeUpPx).coerceIn(0f, 1f))
                            return raw + correction * decay
                        }
                        val recentTouchSlop = LocalViewConfiguration.current.touchSlop
                        // Shared easing curve for both outgoing and incoming pages so flip speed feels unified.
                        val unifiedFlipEasing = UnifiedVerticalPageFlipEasing

                        fun evalFlipOutOffsetPx(): Float {
                            val flipEase = unifiedFlipEasing.transform(flipProgress.value.coerceIn(0f, 1f))
                            val curDir = transitionDirection
                            val inTravel = abs(transitionInStartOffsetPx)
                            val travelOut = dragMetricsRef[1]
                            val travelIn = dragMetricsRef[2]
                            return if (curDir > 0) {
                                val neededOut = (travelOut + transitionStartOffsetPx).coerceAtLeast(1f)
                                val delta = maxOf(inTravel, neededOut)
                                transitionStartOffsetPx - delta * flipEase
                            } else {
                                val neededOut = (travelIn - transitionStartOffsetPx).coerceAtLeast(1f)
                                val delta = maxOf(inTravel, neededOut)
                                transitionStartOffsetPx + delta * flipEase
                            }
                        }
                        fun evalFlipActiveOffsetPx(): Float {
                            val from = transitioningFromPage
                            val curDir = transitionDirection
                            return if (from != null && curDir != 0) {
                                val flipEase = unifiedFlipEasing.transform(flipProgress.value.coerceIn(0f, 1f))
                                transitionInStartOffsetPx * (1f - flipEase)
                            } else {
                                dragOffsetState.floatValue
                            }
                        }

                        fun triggerPageFlip(
                            targetPage: Int,
                            direction: Int,
                            outStartOffsetPx: Float? = null,
                            inStartOffsetPx: Float? = null,
                        ) {
                            if (totalPages <= 1) return
                            val clampedTarget = targetPage.coerceIn(0, totalPages - 1)
                            if (clampedTarget == settledPage && transitioningFromPage == null) return
                            reboundJob?.cancel()
                            reboundJob = null
                            isRecentRebounding = false
                            catchGapCorrectionPx = 0f

                            val curFrom = transitioningFromPage
                            val curActive = settledPage
                            val wasFlipping = curFrom != null && transitionDirection != 0
                            val snapActiveY = if (wasFlipping) evalFlipActiveOffsetPx() else 0f
                            val snapOutY = if (wasFlipping) evalFlipOutOffsetPx() else 0f
                            if (wasFlipping && clampedTarget == curActive && outStartOffsetPx == null) {
                                // Already animating toward `clampedTarget`; don't restart from scratch on same target tap.
                                return
                            }

                            val myToken = ++activeFlipToken
                            activeFlipJob?.cancel()
                            activeFlipJob = null

                            val oldPage = curActive
                            val unifiedSpanPx = maxOf(dragMetricsRef[1], dragMetricsRef[2]).coerceAtLeast(1f)
                            val resolvedOutStart = outStartOffsetPx ?: if (wasFlipping) snapActiveY else 0f
                            val resolvedInStart = inStartOffsetPx ?: if (wasFlipping && clampedTarget == curFrom) {
                                snapOutY
                            } else if (direction > 0) {
                                unifiedSpanPx
                            } else {
                                -unifiedSpanPx
                            }
                            val remainingOut = if (direction > 0) {
                                (dragMetricsRef[1] + resolvedOutStart).coerceAtLeast(0f)
                            } else {
                                (dragMetricsRef[2] - resolvedOutStart).coerceAtLeast(0f)
                            }
                            val maxDelta = maxOf(abs(resolvedInStart), remainingOut)
                            val durationMs = (340f * (maxDelta / unifiedSpanPx).coerceIn(0.45f, 1f))
                                .roundToInt()
                                .coerceIn(160, 340)

                            shelfHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            activeFlipJob = shelfScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                try {
                                    // Reset progress BEFORE mutating settledPage/transitioningFromPage so
                                    // incoming cards never render a single teleported frame at translationY = 0f.
                                    flipProgress.snapTo(0f)
                                    transitioningFromPage = oldPage
                                    transitionDirection = direction
                                    transitionStartOffsetPx = resolvedOutStart
                                    transitionInStartOffsetPx = resolvedInStart
                                    dragOffsetState.floatValue = 0f
                                    settledPage = clampedTarget
                                    flipProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(durationMillis = durationMs, easing = LinearEasing),
                                    )
                                } finally {
                                    if (activeFlipToken == myToken) {
                                        activeFlipJob = null
                                        transitioningFromPage = null
                                        transitionDirection = 0
                                        transitionStartOffsetPx = 0f
                                        transitionInStartOffsetPx = 0f
                                        latestOnVisualStateChanged()
                                    }
                                }
                            }
                        }

                        val dockPillTopFromBottom = dockBottom + 62.dp
                        val capsuleHeightDp = 32.dp
                        val capsuleRadiusDp = capsuleHeightDp * 0.5f
                        // Exact 20.dp left & top inset: concentric with `stageCornerRadiusDp = 36.dp`
                        // (`36 - 16 = 20.dp`) and left-aligned with cards below (`padding(horizontal = 20.dp)`).
                        val concentricInsetDp = (stageCornerRadiusDp - capsuleRadiusDp).coerceAtLeast(20.dp)
                        val lowerTopPad = (upperPlateauBaseDp - if (isCompactScroll) with(density) { scrollState.value.toDp() } else 0.dp)
                            .coerceAtLeast(topBarTopPad + 56.dp)
                        val safePageIndex = settledPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
                        val darkBackdropTopSpanPx = with(density) { (lowerTopPad + 64.dp).toPx() }
                        val dockGlowClearancePx = with(density) { (dockBottom + 114.dp).toPx() }
                        val dockGlowFadeEndPx = with(density) { (dockBottom + 44.dp).toPx() }
                        val lightDockFadeBrushCache = remember { arrayOfNulls<Brush>(1) }
                        val lightDockFadeSpanCache = remember { floatArrayOf(-1f, -1f) }
                        val darkHeaderFrostBrush = remember(isLightTheme, palette.background, darkBackdropTopSpanPx) {
                            if (isLightTheme) {
                                null
                            } else {
                                Brush.verticalGradient(
                                    0.00f to palette.background,
                                    0.72f to palette.background,
                                    0.92f to palette.background.copy(alpha = 0.45f),
                                    1.00f to palette.background.copy(alpha = 0f),
                                    startY = 0f,
                                    endY = darkBackdropTopSpanPx,
                                )
                            }
                        }

                        val sharedRecentCoverBoundsState = LocalReadingNowRecentCoverBoundsPxState.current
                        val latestSettledPage by rememberUpdatedState(settledPage)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(0.2f)
                                .then(
                                    if (recentCardsBackdrop != null) {
                                        Modifier.glassBackdrop(recentCardsBackdrop)
                                    } else {
                                        Modifier
                                    },
                                )
                                .drawBehind {
                                    if (isLightTheme) {
                                        val h = size.height
                                        val solidEnd = (h - dockGlowClearancePx).coerceAtLeast(h * 0.74f).coerceAtMost(h)
                                        val fadeEnd = (h - dockGlowFadeEndPx).coerceAtLeast(solidEnd + 1f).coerceAtMost(h)
                                        if (solidEnd > 1f) {
                                            drawRect(
                                                color = Color.White,
                                                size = Size(size.width, solidEnd),
                                            )
                                        }
                                        if (fadeEnd > solidEnd + 1f && solidEnd < h) {
                                            val fadeBrush = if (lightDockFadeBrushCache[0] != null &&
                                                abs(lightDockFadeSpanCache[0] - solidEnd) <= 0.5f &&
                                                abs(lightDockFadeSpanCache[1] - fadeEnd) <= 0.5f
                                            ) {
                                                lightDockFadeBrushCache[0]!!
                                            } else {
                                                Brush.verticalGradient(
                                                    0f to Color.White,
                                                    1f to Color.White.copy(alpha = 0f),
                                                    startY = solidEnd,
                                                    endY = fadeEnd,
                                                ).also {
                                                    lightDockFadeBrushCache[0] = it
                                                    lightDockFadeSpanCache[0] = solidEnd
                                                    lightDockFadeSpanCache[1] = fadeEnd
                                                }
                                            }
                                            drawRect(
                                                brush = fadeBrush,
                                                topLeft = Offset(0f, solidEnd),
                                                size = Size(size.width, fadeEnd - solidEnd),
                                            )
                                        }
                                    } else if (darkHeaderFrostBrush != null) {
                                        drawRect(
                                            brush = darkHeaderFrostBrush,
                                            size = Size(size.width, darkBackdropTopSpanPx.coerceAtMost(size.height)),
                                        )
                                    }
                                },
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(
                                        top = lowerTopPad,
                                        bottom = dockPillTopFromBottom + 2.dp,
                                    )
                                    .pointerInput(totalPages) {
                                        if (totalPages <= 1) return@pointerInput
                                        val triggerThresholdPx = with(density) { 26.dp.toPx() }
                                        val wallMaxPullPx = with(density) { 58.dp.toPx() }
                                        val velocityTracker = VelocityTracker()
                                        var baseOffsetPx = 0f
                                        var cumulativeDy = 0f

                                        fun startRebound(vy: Float) {
                                            reboundJob?.cancel()
                                            isRecentRebounding = true
                                            reboundJob = shelfScope.launch {
                                                try {
                                                    animate(
                                                        initialValue = dragOffsetState.floatValue,
                                                        targetValue = 0f,
                                                        initialVelocity = (vy * 0.45f).coerceIn(-2400f, 2400f),
                                                        animationSpec = spring(
                                                            dampingRatio = 0.74f,
                                                            stiffness = 420f,
                                                        ),
                                                    ) { value, _ ->
                                                        dragOffsetState.floatValue = value
                                                    }
                                                    catchGapCorrectionPx = 0f
                                                } finally {
                                                    dragOffsetState.floatValue = 0f
                                                    isRecentRebounding = false
                                                }
                                            }
                                        }

                                        detectVerticalDragGestures(
                                            onDragStart = {
                                                reboundJob?.cancel()
                                                reboundJob = null
                                                isRecentRebounding = false
                                                isRecentDragging = true
                                                val curFrom = transitioningFromPage
                                                if (curFrom != null && transitionDirection != 0) {
                                                    val curTo = latestSettledPage
                                                    val snapActiveY = evalFlipActiveOffsetPx()
                                                    val snapOutY = evalFlipOutOffsetPx()
                                                    activeFlipToken++
                                                    activeFlipJob?.cancel()
                                                    activeFlipJob = null
                                                    transitioningFromPage = null
                                                    transitionDirection = 0
                                                    transitionStartOffsetPx = 0f
                                                    transitionInStartOffsetPx = 0f
                                                    if (curFrom in galleryPages.indices && abs(snapOutY) <= abs(snapActiveY)) {
                                                        settledPage = curFrom
                                                        val previewDir = if (curTo > curFrom) +1 else -1
                                                        baseOffsetPx = snapOutY
                                                        dragOffsetState.floatValue = snapOutY
                                                        catchBaseOffsetPx = snapOutY
                                                        catchGapCorrectionPx = snapActiveY - computePreviewOffsetPx(snapOutY, previewDir)
                                                    } else {
                                                        val previewDir = if (curFrom > curTo) +1 else -1
                                                        baseOffsetPx = snapActiveY
                                                        dragOffsetState.floatValue = snapActiveY
                                                        catchBaseOffsetPx = snapActiveY
                                                        catchGapCorrectionPx = if (curFrom in galleryPages.indices) {
                                                            snapOutY - computePreviewOffsetPx(snapActiveY, previewDir)
                                                        } else {
                                                            0f
                                                        }
                                                    }
                                                } else {
                                                    catchGapCorrectionPx = 0f
                                                    baseOffsetPx = dragOffsetState.floatValue
                                                }
                                                cumulativeDy = 0f
                                                velocityTracker.resetTracking()
                                            },
                                            onVerticalDrag = { change, dragAmount ->
                                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                                cumulativeDy += dragAmount
                                                if (abs(cumulativeDy) > recentTouchSlop * 0.4f) {
                                                    change.consume()
                                                }
                                                val curPage = latestSettledPage
                                                val rawOffset = baseOffsetPx + cumulativeDy
                                                val atStart = curPage <= 0 && rawOffset > 0f
                                                val atEnd = curPage >= totalPages - 1 && rawOffset < 0f
                                                dragOffsetState.floatValue = if (atStart || atEnd) {
                                                    val absRaw = abs(rawOffset)
                                                    val sign = if (rawOffset >= 0f) 1f else -1f
                                                    val rubber = (absRaw * 0.46f) / (1f + absRaw / (wallMaxPullPx * 1.55f))
                                                    sign * rubber.coerceAtMost(wallMaxPullPx)
                                                } else {
                                                    val pullCap = maxOf(dragMetricsRef[0] * 1.12f, wallMaxPullPx * 3.4f)
                                                    // 1:1 immediate direct follow with zero coroutine hop latency
                                                    rawOffset.coerceIn(-pullCap, pullCap)
                                                }
                                            },
                                            onDragEnd = {
                                                isRecentDragging = false
                                                val curPage = latestSettledPage
                                                val vy = velocityTracker.calculateVelocity().y
                                                val currentPull = dragOffsetState.floatValue
                                                val unifiedSpanPx = maxOf(dragMetricsRef[1], dragMetricsRef[2])
                                                when {
                                                    (currentPull < -triggerThresholdPx || vy < -320f) && curPage < totalPages - 1 -> {
                                                        val inStart = if (currentPull < -0.5f) {
                                                            computeAdjustedPreviewOffsetPx(currentPull, +1)
                                                        } else {
                                                            unifiedSpanPx
                                                        }
                                                        triggerPageFlip(
                                                            targetPage = curPage + 1,
                                                            direction = +1,
                                                            outStartOffsetPx = currentPull,
                                                            inStartOffsetPx = inStart,
                                                        )
                                                    }
                                                    (currentPull > triggerThresholdPx || vy > 320f) && curPage > 0 -> {
                                                        val inStart = if (currentPull > 0.5f) {
                                                            computeAdjustedPreviewOffsetPx(currentPull, -1)
                                                        } else {
                                                            -unifiedSpanPx
                                                        }
                                                        triggerPageFlip(
                                                            targetPage = curPage - 1,
                                                            direction = -1,
                                                            outStartOffsetPx = currentPull,
                                                            inStartOffsetPx = inStart,
                                                        )
                                                    }
                                                    else -> startRebound(vy)
                                                }
                                            },
                                            onDragCancel = {
                                                isRecentDragging = false
                                                startRebound(0f)
                                            },
                                        )
                                    },
                            ) {
                                // Reserve vertical room for the floating Layer 1b "最近阅读" liquid glass capsule header
                                Spacer(modifier = Modifier.height((concentricInsetDp + capsuleHeightDp + 6.dp).coerceAtLeast(46.dp)))

                                if (galleryBooks.isEmpty()) {
                                    if (isBooksLoading && books.isEmpty()) {
                                        Spacer(modifier = Modifier.fillMaxWidth().weight(1f))
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                                .padding(top = 4.dp, start = 20.dp, end = 20.dp)
                                                .then(
                                                    if (effectiveHomeBackdrop != null) {
                                                        Modifier.glassEffectContainer(spacing = 0.dp)
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                            contentAlignment = Alignment.TopCenter,
                                        ) {
                                            EmptyStageCard(
                                                palette = palette,
                                                backdrop = effectiveHomeBackdrop,
                                                title = "最近阅读书架",
                                                subtitle = "翻阅过的书籍将呈现于此，上滑即可翻页切换。",
                                                scale = 1f,
                                            )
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
                                        val cardHPx = with(density) { cardH.toPx().coerceAtLeast(120.dp.toPx()) }
                                        val rowPitchPx = with(density) { (cardH + 20.dp).toPx().coerceAtLeast(160.dp.toPx()) }
                                        val travelOutPx = (stageBoxHeightPx.toFloat() + with(density) { 84.dp.toPx() })
                                            .coerceAtLeast(with(density) { 280.dp.toPx() })
                                        // Start incoming page strictly below the physical bottom edge of the screen (underneath the Dock)
                                        val travelInPx = (rootBoxHeightPx.toFloat() - flipBoxTopYInRootPx + with(density) { 28.dp.toPx() })
                                            .coerceAtLeast(stageBoxHeightPx.toFloat() + with(density) { 180.dp.toPx() })
                                        val dockTopLocalPx = (
                                            rootBoxHeightPx.toFloat() -
                                                with(density) { (dockPillTopFromBottom + 2.dp).toPx() } -
                                                flipBoxTopYInRootPx
                                            ).coerceAtLeast(rowPitchPx)
                                        val plateauLocalYPx = currentPlateauPxProvider() - flipBoxTopYInRootPx
                                        dragMetricsRef[0] = rowPitchPx
                                        dragMetricsRef[1] = travelOutPx
                                        dragMetricsRef[2] = travelInPx
                                        dragMetricsRef[3] = cardHPx
                                        dragMetricsRef[4] = dockTopLocalPx
                                        dragMetricsRef[5] = plateauLocalYPx

                                        val rowBaseTopProvider: () -> Float = { flipBoxTopYInRootPx }
                                        val fromIdx = transitioningFromPage

                                        val outOffsetProvider: () -> Float = { evalFlipOutOffsetPx() }
                                        val activeOffsetProvider: () -> Float = { evalFlipActiveOffsetPx() }
                                        val dragPreviewDir by remember(totalPages, safePageIndex) {
                                            derivedStateOf {
                                                if (transitioningFromPage != null || totalPages <= 1) {
                                                    0
                                                } else {
                                                    val d = dragOffsetState.floatValue
                                                    when {
                                                        d < -1.5f && safePageIndex < totalPages - 1 -> 1
                                                        d > 1.5f && safePageIndex > 0 -> -1
                                                        else -> 0
                                                    }
                                                }
                                            }
                                        }
                                        val previewOffsetProvider: () -> Float = {
                                            val dir = dragPreviewDir
                                            if (dir != 0) {
                                                computeAdjustedPreviewOffsetPx(dragOffsetState.floatValue, dir)
                                            } else {
                                                travelInPx
                                            }
                                        }

                                        // Live drag preview adjacent page (coupled directly to finger drag before release)
                                        val previewPageIdx = safePageIndex + dragPreviewDir
                                        if (dragPreviewDir != 0 && previewPageIdx in galleryPages.indices) {
                                            val previewBooks = galleryPages[previewPageIdx]
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer {
                                                        translationY = previewOffsetProvider()
                                                    },
                                                contentAlignment = Alignment.TopCenter,
                                            ) {
                                                RecentVerticalBookRow(
                                                    books = previewBooks,
                                                    baseIndex = previewPageIdx * 3,
                                                    palette = palette,
                                                    slotWidth = slotWidthDp,
                                                    maxCardHeight = cardH,
                                                    coverVersionTick = tick,
                                                    rowTranslationYProvider = previewOffsetProvider,
                                                    rowBaseTopInRootProvider = rowBaseTopProvider,
                                                    plateauYProvider = currentPlateauPxProvider,
                                                    onLaunchBook = ::launchBook,
                                                )
                                            }
                                        }

                                        // Outgoing page layer: reads flipProgress ONLY inside graphicsLayer & card overhang dimmer
                                        if (fromIdx != null && fromIdx in galleryPages.indices && transitionDirection != 0) {
                                            val outBooks = galleryPages[fromIdx]
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer {
                                                        val p = flipProgress.value.coerceIn(0f, 1f)
                                                        translationY = outOffsetProvider()
                                                        alpha = 1f - ((p - 0.86f) / 0.14f).coerceIn(0f, 1f)
                                                    },
                                                contentAlignment = Alignment.TopCenter,
                                            ) {
                                                RecentVerticalBookRow(
                                                    books = outBooks,
                                                    baseIndex = fromIdx * 3,
                                                    palette = palette,
                                                    slotWidth = slotWidthDp,
                                                    maxCardHeight = cardH,
                                                    coverVersionTick = tick,
                                                    rowTranslationYProvider = outOffsetProvider,
                                                    rowBaseTopInRootProvider = rowBaseTopProvider,
                                                    plateauYProvider = currentPlateauPxProvider,
                                                    onLaunchBook = ::launchBook,
                                                )
                                            }
                                        }

                                        // Active / Incoming page layer (reads dragOffsetState & flipProgress ONLY inside graphicsLayer & overhang dimmer)
                                        val activeBooks = galleryPages.getOrNull(safePageIndex).orEmpty()
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    translationY = activeOffsetProvider()
                                                },
                                            contentAlignment = Alignment.TopCenter,
                                        ) {
                                            RecentVerticalBookRow(
                                                books = activeBooks,
                                                baseIndex = safePageIndex * 3,
                                                palette = palette,
                                                slotWidth = slotWidthDp,
                                                maxCardHeight = cardH,
                                                coverVersionTick = tick,
                                                rowTranslationYProvider = activeOffsetProvider,
                                                rowBaseTopInRootProvider = rowBaseTopProvider,
                                                plateauYProvider = currentPlateauPxProvider,
                                                onLaunchBook = ::launchBook,
                                            )
                                        }
                                    }
                                }

                                // Reserve bottom room inside Layer 1a Column so flipBox spacing remains identical
                                if (totalPages > 1) {
                                    Spacer(modifier = Modifier.height(28.dp))
                                } else {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }
                        }

                        // Isolated chevron cue: register into shared persistent host when mounted inside MainAppShell
                        // (zero reload across ReadingNow <-> Shelf tab switches); fallback locally for standalone tests.
                        val sharedChevronHost = LocalSharedPagerChevronHost.current
                        val isAtLastPage = settledPage >= totalPages - 1
                        val cueFadeSpanPx = with(density) { 24.dp.toPx().coerceAtLeast(1f) }
                        if (sharedChevronHost != null) {
                            androidx.compose.runtime.SideEffect {
                                sharedChevronHost.tab0.visible = totalPages > 1
                                sharedChevronHost.tab0.isAtLastPage = isAtLastPage
                                sharedChevronHost.tab0.isFlipping = transitioningFromPage != null
                                sharedChevronHost.tab0.accentColor = heroAccent
                                sharedChevronHost.tab0.forwardContentDescription = "上翻查看更多最近阅读"
                                sharedChevronHost.tab0.backwardContentDescription = "返回首页最近阅读"
                                sharedChevronHost.tab0.dragFadeProvider = {
                                    (1f - abs(dragOffsetState.floatValue) / cueFadeSpanPx).coerceIn(0f, 1f)
                                }
                                sharedChevronHost.tab0.onClick = {
                                    if (isAtLastPage) {
                                        triggerPageFlip(targetPage = 0, direction = -1)
                                    } else {
                                        triggerPageFlip(targetPage = settledPage + 1, direction = +1)
                                    }
                                }
                            }
                        } else if (totalPages > 1) {
                            val dockAnchorXPxState = LocalDockCenterIconCenterXPxState.current
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(1.15f),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = dockPillTopFromBottom + 2.dp),
                                ) {
                                    PagerChevronCue(
                                        accentColor = heroAccent,
                                        isAtLastPage = isAtLastPage,
                                        isFlipping = transitioningFromPage != null,
                                        isActiveState = resolvedIsActiveState,
                                        isVisibleState = resolvedIsVisibleState,
                                        pagerTransitioningState = pagerTransitioningState,
                                        forwardContentDescription = "上翻查看更多最近阅读",
                                        backwardContentDescription = "返回首页最近阅读",
                                        anchorCenterXPxProvider = { dockAnchorXPxState?.value ?: -1f },
                                        dragFadeProvider = {
                                            (1f - abs(dragOffsetState.floatValue) / cueFadeSpanPx).coerceIn(0f, 1f)
                                        },
                                        onClick = {
                                            if (isAtLastPage) {
                                                triggerPageFlip(targetPage = 0, direction = -1)
                                            } else {
                                                triggerPageFlip(targetPage = settledPage + 1, direction = +1)
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        // Layer 1b (zIndex = 1.25f): Floating iOS 27 Vitro Chrome Liquid Glass "最近阅读" pill matching TopBar
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(1.25f)
                                .graphicsLayer(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = lowerTopPad + concentricInsetDp, start = concentricInsetDp, end = 20.dp)
                                    .then(
                                        if (recentCardsBackdrop != null) {
                                            Modifier.glassEffectContainer(spacing = 0.dp)
                                        } else {
                                            Modifier
                                        },
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Start,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .height(capsuleHeightDp)
                                        .vitroInteractiveCard(
                                            shape = CircleShape,
                                            variant = Ios27GlassVariant.Chrome,
                                            palette = palette,
                                            style = readingStyle,
                                            backdrop = recentCardsBackdrop,
                                            disableVitroBackdrop = recentCardsBackdrop == null,
                                            verticalOnly = false,
                                            maxPullDp = 16.dp,
                                            useLayoutOffset = true,
                                            pressScaleTarget = 1.05f,
                                            showFingerHighlight = true,
                                            showFloatingCapsuleChrome = false,
                                            showFloatingCapsuleShadow = false,
                                            onClick = null,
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
                                        .padding(horizontal = 12.5.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.5.dp)
                                            .clip(CircleShape)
                                            .background(heroAccent),
                                    )
                                    Spacer(modifier = Modifier.width(6.5.dp))
                                    Text(
                                        text = "最近阅读",
                                        color = palette.text,
                                        fontSize = 14.sp,
                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }

                        // Isolate Upper Stage (Layer 2..4) with hardware Offscreen caching strictly while
                        // Layer 1a "最近阅读" is actively dragging/flipping so drag frames blit in 1 TextureOp
                        // while Theme Toggle and Hero Open/Close avoid extra full-screen FBO VRAM pressure.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(1.4f)
                                .graphicsLayer {
                                    compositingStrategy = if (isRecentMotionActiveState.value) {
                                        CompositingStrategy.Offscreen
                                    } else {
                                        CompositingStrategy.Auto
                                    }
                                },
                        ) {
                        // Layer 2 (local zIndex = 0f): Crisp subtle 3D stage arch relief without casting dark smudges onto "最近阅读"
                        val veilShadowColor = if (isLightTheme) Color(0xFF475569) else Color.Black
                        val veilPeakAlpha = if (isLightTheme) 0.052f else 0.24f
                        val shadowDepthPx = with(density) { if (isLightTheme) 7.dp.toPx() else 12.dp.toPx() }
                        val edgeFadePx = with(density) { 28.dp.toPx() }
                        val edgeZeroPx = with(density) { 2.dp.toPx() }
                        val contourStrokeColor = if (isLightTheme) {
                            Color(0xFF334155).copy(alpha = 0.085f)
                        } else {
                            Color.Black.copy(alpha = 0.38f)
                        }
                        val contourHighlightColor = Color.White.copy(alpha = if (isLightTheme) 0.96f else 0.22f)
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
                            if (powerSave || size.width <= 1f || size.height <= 1f) {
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
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(upperStageBackdropHeightDp)
                                .zIndex(0.1f),
                        ) {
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
                                        versionTick = tick,
                                        heroGlow = heroGlow,
                                        secondaryGlow = secondaryGlow,
                                        flowTimeProvider = { flowSecondsState.floatValue },
                                        surfaceBgColor = upperStageColor,
                                        logicalHeightPx = maxHeightPx,
                                        pauseFlowProvider = { false },
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(topInset + 22.dp)
                                            .background(statusScrimBrush),
                                    )
                                }
                            }
                            Canvas(modifier = Modifier.fillMaxSize()) {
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
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(1f),
                            ) {
                                TopReadingFootprintCard(
                                    palette = palette,
                                    backdrop = effectiveHomeBackdrop,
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
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp),
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .height(heroHeight),
                            ) {
                                if (heroBook == null) {
                                    if (isBooksLoading) {
                                        Spacer(modifier = Modifier.fillMaxSize())
                                    } else {
                                        EmptyStageCard(
                                            palette = palette,
                                            backdrop = effectiveHomeBackdrop,
                                            title = "开启你的静谧阅读时光",
                                            subtitle = "前往「书架」导入 TXT 或 EPUB 书籍，正在阅读的书会置顶呈现在这里。",
                                            scale = 1f,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                } else {
                                    ContinueHeroCard(
                                        book = heroBook,
                                        palette = palette,
                                        backdrop = effectiveHomeBackdrop,
                                        actionPalette = heroActionPalette,
                                        cardHeight = heroHeight,
                                        scale = 1f,
                                        modifier = Modifier.fillMaxSize(),
                                        coverVersionTick = tick,
                                        bookStats = bookStats,
                                        onLaunchBook = ::launchBook,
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
                                ReadingNowTopBarOverlay(
                                    scrollState = scrollState,
                                    collapseThresholdPx = collapseThresholdPx,
                                    isCompactScroll = isCompactScroll,
                                    palette = palette,
                                    backdrop = effectiveHomeBackdrop,
                                    accentColor = heroAccent,
                                    heroBook = heroBook,
                                    readingCount = readingBooks.size,
                                    buttonRevealProgress = themeRevealButtonProgress,
                                    onToggleBrightness = onToggleBrightness,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingNowTopBarOverlay(
    scrollState: androidx.compose.foundation.ScrollState,
    collapseThresholdPx: Float,
    isCompactScroll: Boolean,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    accentColor: Color,
    heroBook: BookEntry?,
    readingCount: Int,
    buttonRevealProgress: Float,
    onToggleBrightness: (Offset) -> Unit,
) {
    val isCollapsed by remember(scrollState, collapseThresholdPx, isCompactScroll) {
        androidx.compose.runtime.derivedStateOf {
            isCompactScroll || scrollState.value > collapseThresholdPx * 0.72f
        }
    }
    ReadingNowTopBar(
        palette = palette,
        backdrop = backdrop,
        accentColor = accentColor,
        heroBook = heroBook,
        readingCount = readingCount,
        isCollapsed = isCollapsed,
        buttonRevealProgress = buttonRevealProgress,
        onToggleBrightness = onToggleBrightness,
    )
}

private class WaterfallAmbientBrushCache(
    val isLight: Boolean,
    val bg: Color,
    val heroGlow: Color,
    val secondaryGlow: Color,
) {
    private var lastSize: Size = Size.Unspecified
    var vignetteBrush: Brush? = null
        private set
    var centerGlowBrush: Brush? = null
        private set
    var centerGlowRadius: Float = 0f
        private set

    fun ensureForSize(size: Size) {
        if (size == lastSize && vignetteBrush != null) return
        lastSize = size
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)

        vignetteBrush = if (isLight) {
            Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = 0.36f),
                0.20f to Color.White.copy(alpha = 0.10f),
                0.42f to Color.White.copy(alpha = 0.05f),
                0.68f to bg.copy(alpha = 0.34f),
                0.86f to bg.copy(alpha = 0.78f),
                1.00f to bg,
                startY = 0f,
                endY = h * 0.56f,
            )
        } else {
            Brush.verticalGradient(
                0.00f to bg.copy(alpha = 0.44f),
                0.20f to bg.copy(alpha = 0.18f),
                0.42f to bg.copy(alpha = 0.14f),
                0.68f to bg.copy(alpha = 0.44f),
                0.86f to bg.copy(alpha = 0.82f),
                1.00f to bg,
                startY = 0f,
                endY = h * 0.56f,
            )
        }

        centerGlowRadius = w * 0.86f
        centerGlowBrush = Brush.radialGradient(
            colors = listOf(
                heroGlow.copy(alpha = if (isLight) 0.068f else 0.056f),
                secondaryGlow.copy(alpha = if (isLight) 0.032f else 0.024f),
                Color.Transparent,
            ),
            center = Offset.Zero,
            radius = centerGlowRadius,
        )
    }
}

@Composable
private fun ReadingNowTopWaterfallAmbient(
    bookIds: List<String>,
    palette: AppPalette,
    versionTick: Int,
    heroGlow: Color,
    secondaryGlow: Color,
    flowTimeProvider: () -> Float,
    surfaceBgColor: Color = palette.background,
    logicalHeightPx: Float? = null,
    pauseFlowProvider: () -> Boolean = { false },
) {
    val isLight = palette.isLight
    val brushCache = remember(
        isLight,
        surfaceBgColor,
        heroGlow,
        secondaryGlow,
    ) {
        WaterfallAmbientBrushCache(
            isLight = isLight,
            bg = surfaceBgColor,
            heroGlow = heroGlow,
            secondaryGlow = secondaryGlow,
        )
    }
    var frozenFlowSeconds by remember { mutableFloatStateOf(0f) }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val currentFlowSeconds = if (pauseFlowProvider()) {
            frozenFlowSeconds
        } else {
            flowTimeProvider().also { frozenFlowSeconds = it }
        }
        val logicalH = logicalHeightPx?.coerceAtLeast(size.height) ?: size.height
        if (versionTick >= 0) {
            drawIntoCanvas { canvas ->
                CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                    canvas = canvas.nativeCanvas,
                    w = size.width,
                    h = logicalH,
                    bookIds = bookIds,
                    flowTimeSeconds = currentFlowSeconds,
                    isLight = isLight,
                    bgColor = surfaceBgColor,
                    skipFullClear = true,
                )
            }
        }

        brushCache.ensureForSize(Size(size.width, logicalH))

        // Draw scatter glow BEFORE vignetteBrush so vignette's 0.68..1.00 fade to `bg`
        // dissolves it completely above 0.56h instead of slicing a visible horizontal seam.
        val phase = currentFlowSeconds * 0.48f
        val driftX1 = sin(phase) * size.width * 0.08f
        val driftY1 = cos(phase * 0.72f) * logicalH * 0.032f
        val pulse = 0.88f + 0.12f * ((sin(phase * 0.90f) + 1f) * 0.5f)

        brushCache.centerGlowBrush?.let { brush ->
            val r = brushCache.centerGlowRadius
            if (r > 1f) {
                val cx = size.width * 0.68f + driftX1
                val cy = logicalH * 0.48f + driftY1
                clipRect(bottom = (logicalH * 0.56f).coerceAtMost(size.height)) {
                    withTransform({ translate(left = cx, top = cy) }) {
                        drawCircle(brush = brush, radius = r, center = Offset.Zero, alpha = pulse)
                    }
                }
            }
        }

        // Waterfall + top scatter glow strictly confined to 0..56%, leaving lower 56..100% transparent
        // so bottom corner glow shines cleanly beneath cards without staining the Dock backdrop.
        brushCache.vignetteBrush?.let {
            drawRect(brush = it, size = Size(size.width, (logicalH * 0.56f + 2f).coerceAtMost(size.height)))
        }
    }
}

@Composable
private fun ReadingNowBottomCornerAmbient(
    palette: AppPalette,
    lowerPrimary: Color,
    flowTimeProvider: () -> Float,
    topLimitFraction: Float,
    shouldDrawProvider: () -> Boolean = { true },
) {
    val isLight = palette.isLight
    val geminiBrushCache = remember(isLight, lowerPrimary) {
        GeminiCornerGlowBrushCache(
            isLight = isLight,
            primaryColor = lowerPrimary,
        )
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        if (!shouldDrawProvider()) return@Canvas
        if (isLight) {
            drawRect(color = Color.White)
        } else {
            drawRect(
                color = palette.background,
                topLeft = Offset(0f, size.height * 0.55f),
            )
            drawGeminiCornerAmbientGlow(
                brushCache = geminiBrushCache,
                flowSeconds = flowTimeProvider(),
                topLimitFraction = topLimitFraction,
            )
        }
    }
}

private enum class ThemeOrbIconMode {
    System,
    Light,
    Dark,
}

@Composable
private fun ReadingNowTopBar(
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    accentColor: Color = palette.accentText,
    heroBook: BookEntry?,
    readingCount: Int,
    isCollapsed: Boolean,
    buttonRevealProgress: Float,
    onToggleBrightness: (Offset) -> Unit,
) {
    val isLight = palette.isLight
    val readingStyle = LocalReadingStyle.current
    val badgeText = heroBook?.let { it.shelfName?.takeIf { name -> name.isNotBlank() } ?: "默认书架" }
        ?: if (readingCount > 0) "$readingCount 本在读" else null

    val topPillHeight = 44.dp
    val titleFontSp = 19.5.sp
    val pillHorizPad = 15.5.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // iOS 27 Vitro 悬浮标题胶囊：支持顺滑橡皮筋拖拽与按压微膨胀，独立于主题球与下方卡片，不可点击
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(topPillHeight)
                .vitroInteractiveCard(
                    shape = CircleShape,
                    variant = Ios27GlassVariant.Chrome,
                    palette = palette,
                    style = readingStyle,
                    backdrop = backdrop,
                    verticalOnly = false,
                    maxPullDp = 24.dp,
                    useLayoutOffset = true,
                    pressScaleTarget = 1.06f,
                    showFingerHighlight = true,
                    onClick = null,
                )
                .padding(horizontal = pillHorizPad),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            )
            Spacer(modifier = Modifier.width(7.5.dp))
            Text(
                text = "在读",
                color = palette.text,
                fontSize = titleFontSp,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
            )
            AnimatedVisibility(
                visible = badgeText != null && !isCollapsed,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                if (badgeText != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(11.dp)
                                .background(palette.text.copy(alpha = if (isLight) 0.16f else 0.22f)),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = badgeText,
                            color = palette.text.copy(alpha = if (isLight) 0.66f else 0.72f),
                            fontSize = 12.sp,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 136.dp),
                        )
                    }
                }
            }
        }

        val resolvedBrightnessMode = LocalAppBrightnessMode.current ?: readingStyle.brightnessMode
        val orbIconMode = when (resolvedBrightnessMode) {
            AppBrightnessMode.system -> ThemeOrbIconMode.System
            AppBrightnessMode.light -> ThemeOrbIconMode.Light
            AppBrightnessMode.dark -> ThemeOrbIconMode.Dark
            AppBrightnessMode.scheduled -> if (isLight) ThemeOrbIconMode.Light else ThemeOrbIconMode.Dark
        }
        val isPowerSave = LocalPowerSaveMode.current
        Box(
            modifier = Modifier
                .size(44.dp)
                .then(
                    if (backdrop != null && !isPowerSave) {
                        Modifier.glassEffectContainer(spacing = 0.dp)
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.CenterEnd,
        ) {
            LiquidGlassDraggableCircleButton(
                palette = palette,
                size = topPillHeight,
                backdropBook = heroBook,
                revealProgress = buttonRevealProgress,
                backdrop = backdrop,
                pressScaleTarget = 1.13f,
                showFingerHighlight = true,
                onClickWithCenterInRoot = onToggleBrightness,
            ) {
                AnimatedContent(
                    targetState = orbIconMode,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(durationMillis = 0))
                            .togetherWith(fadeOut(animationSpec = tween(durationMillis = 0)))
                    },
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(20.dp),
                    label = "themeOrbIcon",
                ) { mode ->
                    when (mode) {
                        ThemeOrbIconMode.System -> {
                            val iconTint = palette.text
                            Canvas(
                                modifier = Modifier
                                    .size(20.dp)
                                    .semantics { contentDescription = "深浅色：跟随设备" },
                            ) {
                                val strokePx = 1.65.dp.toPx()
                                val insetPx = 1.75.dp.toPx()
                                val ringRadius = (size.minDimension * 0.5f - insetPx - strokePx * 0.5f)
                                    .coerceAtLeast(1f)
                                val arcTopLeft = Offset(
                                    x = center.x - ringRadius,
                                    y = center.y - ringRadius,
                                )
                                val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
                                drawArc(
                                    color = iconTint,
                                    startAngle = 90f,
                                    sweepAngle = 180f,
                                    useCenter = true,
                                    topLeft = arcTopLeft,
                                    size = arcSize,
                                )
                                drawCircle(
                                    color = iconTint,
                                    radius = ringRadius,
                                    center = center,
                                    style = Stroke(width = strokePx),
                                )
                            }
                        }

                        ThemeOrbIconMode.Light -> {
                            Icon(
                                imageVector = Icons.Outlined.LightMode,
                                contentDescription = "深浅色：浅色",
                                tint = palette.text,
                                modifier = Modifier.size(19.5.dp),
                            )
                        }

                        ThemeOrbIconMode.Dark -> {
                            Icon(
                                imageVector = Icons.Outlined.DarkMode,
                                contentDescription = "深浅色：深色",
                                tint = palette.text,
                                modifier = Modifier.size(19.5.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopReadingFootprintCard(
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    accentColor: Color = if (palette.isLight) {
        lerpColor(palette.accentText, Color.Black, 0.20f)
    } else {
        lerpColor(palette.accentText, Color.White, 0.14f)
    },
    todaySeconds: Int,
    weekSeconds: Int,
    monthSeconds: Int,
    weekDailySeconds: List<Int>,
    todayWeekday: Int,
    finishedCount: Int,
    totalBooks: Int,
    cardHeight: Dp = Dp.Unspecified,
    scale: Float = 1f,
    contentAlpha: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val isLight = palette.isLight
    val readingStyle = LocalReadingStyle.current
    // 无框透亮 Bento 子块（彻底移除黑灰色突兀描边与浑浊暗底）
    val tileBg = if (isLight) Color.White.copy(alpha = 0.56f) else Color.White.copy(alpha = 0.085f)
    val accentOnGlass = accentColor
    val secondaryText = palette.text.copy(alpha = if (isLight) 0.64f else 0.70f)
    val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")
    val maxDaySec = remember(weekDailySeconds) {
        (weekDailySeconds.maxOrNull() ?: 1800).coerceAtLeast(1800)
    }

    val compactScale = if (cardHeight != Dp.Unspecified && cardHeight < 132.dp) {
        minOf(scale, 0.90f)
    } else {
        scale
    }
    val vPad = (11f * compactScale).coerceIn(8f, 14f).dp
    val hPad = (15f * scale).coerceIn(12f, 16f).dp
    val barHeight = (28f * compactScale).coerceIn(22f, 32f).dp
    val barWidth = (6.5f * scale).coerceIn(5.5f, 7.5f).dp
    val cornerRadius = (22f * scale).coerceIn(18f, 22f).dp
    val todayBarBrush = remember(accentOnGlass) {
        Brush.verticalGradient(
            listOf(
                lerpColor(accentOnGlass, Color.White, 0.28f),
                accentOnGlass,
            ),
        )
    }
    val pastActiveBarBrush = remember(accentOnGlass, isLight) {
        Brush.verticalGradient(
            listOf(
                accentOnGlass.copy(alpha = if (isLight) 0.62f else 0.68f),
                accentOnGlass.copy(alpha = if (isLight) 0.28f else 0.34f),
            ),
        )
    }

    val cardShape = RoundedCornerShape(cornerRadius)
    Column(
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .then(if (cardHeight != Dp.Unspecified) Modifier.heightIn(min = cardHeight) else Modifier.fillMaxHeight())
            .then(if (contentAlpha < 0.999f) Modifier.graphicsLayer { alpha = contentAlpha } else Modifier)
            .vitroInteractiveCard(
                shape = cardShape,
                variant = Ios27GlassVariant.Card,
                palette = palette,
                style = readingStyle,
                backdrop = backdrop,
                verticalOnly = false,
                maxPullDp = 20.dp,
                pressScaleTarget = 1.028f,
                showFingerHighlight = true,
                onClick = null,
            )
            .padding(horizontal = hPad, vertical = vPad),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val weekLabelText = "本周累计阅读"
                val weekLabelFontSp = (11.5f * scale).coerceIn(10f, 12.5f).sp
                val weekDurationText = compactDurationLabel(weekSeconds)
                val weekDurationFontSp = (22f * compactScale).coerceIn(18f, 24.5f).sp
                val cardDensity = LocalDensity.current
                val heroLeftOpticalShiftPx = remember(weekDurationText, weekDurationFontSp, weekLabelFontSp, cardDensity) {
                    val labelPaint = android.graphics.Paint().apply {
                        textSize = with(cardDensity) { weekLabelFontSp.toPx() }
                        typeface = android.graphics.Typeface.DEFAULT
                    }
                    val numPaint = android.graphics.Paint().apply {
                        textSize = with(cardDensity) { weekDurationFontSp.toPx() }
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                    }
                    val labelRect = android.graphics.Rect()
                    val numRect = android.graphics.Rect()
                    labelPaint.getTextBounds(weekLabelText, 0, 1, labelRect)
                    numPaint.getTextBounds(weekDurationText, 0, weekDurationText.length.coerceAtLeast(1), numRect)
                    // Compensate display digit left side-bearing so inked digits flush-align with "本周累计阅读" above.
                    (numRect.left - labelRect.left).coerceIn(0, with(cardDensity) { 8.dp.roundToPx() })
                }
                Text(
                    text = weekLabelText,
                    color = secondaryText,
                    fontSize = weekLabelFontSp,
                    lineHeight = (14f * scale).sp,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
                Spacer(modifier = Modifier.height((2.5f * compactScale).dp))
                Text(
                    text = weekDurationText,
                    color = palette.text,
                    fontSize = weekDurationFontSp,
                    lineHeight = (24.5f * compactScale).sp,
                    style = TextStyle(
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    modifier = Modifier.offset { IntOffset(-heroLeftOpticalShiftPx, 0) },
                )
                Spacer(modifier = Modifier.height((3.5f * compactScale).dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((5f * compactScale).dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (todaySeconds > 0) {
                                accentOnGlass.copy(alpha = if (isLight) 0.085f else 0.13f)
                            } else {
                                if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.09f)
                            },
                        )
                        .padding(
                            horizontal = (8f * compactScale).dp,
                            vertical = (2f * compactScale).dp,
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .size((5f * scale).dp)
                            .clip(CircleShape)
                            .background(
                                if (todaySeconds > 0) accentOnGlass else secondaryText.copy(alpha = 0.55f),
                            ),
                    )
                    Text(
                        text = if (todaySeconds > 0) {
                            "今日 ${compactDurationLabel(todaySeconds)}"
                        } else {
                            "今日尚未翻阅"
                        },
                        color = if (todaySeconds > 0) accentOnGlass else secondaryText,
                        fontSize = (10.5f * scale).coerceIn(9f, 11.5f).sp,
                        lineHeight = (12.5f * scale).sp,
                        style = TextStyle(
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width((12f * scale).dp))

            // 极简悬浮胶囊周趋势：去灰底条，保留基线刻度与今日微光高亮
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy((6.5f * scale).coerceIn(5.5f, 8f).dp),
                ) {
                    for (i in 0 until 7) {
                        val sec = weekDailySeconds.getOrElse(i) { 0 }
                        val hasRead = sec > 0
                        val isToday = (i + 1) == todayWeekday
                        val fillRatio = (sec.toFloat() / maxDaySec).coerceIn(0f, 1f)
                        val fillHeight = when {
                            hasRead && isToday -> (barHeight * fillRatio.coerceIn(0.32f, 1f))
                            hasRead -> (barHeight * fillRatio.coerceIn(0.26f, 0.96f))
                            isToday -> (6f * scale).coerceIn(5f, 7f).dp
                            else -> (4.5f * scale).coerceIn(3.5f, 5.5f).dp
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Box(
                                contentAlignment = Alignment.BottomCenter,
                                modifier = Modifier
                                    .width(barWidth)
                                    .height(barHeight),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(fillHeight)
                                        .clip(RoundedCornerShape(percent = 50))
                                        .then(
                                            when {
                                                isToday && hasRead -> Modifier.background(todayBarBrush)
                                                isToday -> Modifier.background(
                                                    accentOnGlass.copy(alpha = if (isLight) 0.36f else 0.45f),
                                                )
                                                hasRead -> Modifier.background(pastActiveBarBrush)
                                                else -> Modifier.background(
                                                    if (isLight) Color(0xFF14151C).copy(alpha = 0.14f)
                                                    else Color.White.copy(alpha = 0.18f),
                                                )
                                            },
                                        ),
                                )
                            }
                            Spacer(modifier = Modifier.height((3.5f * scale).dp))
                            Box(
                                modifier = Modifier
                                    .size((15.5f * scale).coerceIn(13.5f, 17f).dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isToday) {
                                            accentOnGlass.copy(alpha = if (isLight) 0.14f else 0.24f)
                                        } else {
                                            Color.Transparent
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = weekLabels[i],
                                    color = if (isToday) accentOnGlass else secondaryText,
                                    fontSize = (9.5f * scale).coerceIn(8.5f, 10.5f).sp,
                                    lineHeight = (11f * scale).sp,
                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = (8f * compactScale).dp),
            horizontalArrangement = Arrangement.spacedBy((8f * compactScale).dp),
        ) {
            FootprintSoftTile(
                label = "本月累计",
                value = compactDurationLabel(monthSeconds),
                palette = palette,
                backgroundColor = tileBg,
                scale = compactScale,
                modifier = Modifier.weight(1f),
            )
            FootprintSoftTile(
                label = "已读完",
                value = "$finishedCount 本",
                palette = palette,
                backgroundColor = tileBg,
                scale = compactScale,
                modifier = Modifier.weight(1f),
            )
            FootprintSoftTile(
                label = "书架藏书",
                value = "$totalBooks 本",
                palette = palette,
                backgroundColor = tileBg,
                scale = compactScale,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FootprintSoftTile(
    label: String,
    value: String,
    palette: AppPalette,
    backgroundColor: Color,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    val isLight = palette.isLight
    val tileShape = RoundedCornerShape((13f * scale).coerceIn(11f, 14f).dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(tileShape)
            .background(backgroundColor)
            .padding(vertical = (6f * scale).coerceIn(4.5f, 8f).dp, horizontal = 6.dp),
    ) {
        Text(
            text = value,
            color = palette.text,
            fontSize = (13.5f * scale).coerceIn(11.5f, 14.5f).sp,
            lineHeight = (15.5f * scale).sp,
            style = TextStyle(
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                fontFeatureSettings = "tnum",
            ),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height((2f * scale).dp))
        Text(
            text = label,
            color = palette.text.copy(alpha = if (isLight) 0.62f else 0.68f),
            fontSize = (10.5f * scale).coerceIn(9f, 11.5f).sp,
            lineHeight = (12.5f * scale).sp,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ContinueHeroCard(
    book: BookEntry,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    actionPalette: HeroActionPalette,
    cardHeight: Dp = Dp.Unspecified,
    scale: Float = 1f,
    modifier: Modifier = Modifier,
    coverVersionTick: Int = CoverAssetCache.versionTick,
    bookStats: Map<String, Map<String, Int>> = emptyMap(),
    onLaunchBook: (BookEntry, Rect?) -> Unit,
) {
    val isLight = palette.isLight
    val readingStyle = LocalReadingStyle.current
    val tick = coverVersionTick
    val secondaryText = palette.text.copy(alpha = if (isLight) 0.68f else 0.74f)

    val pad = (13f * scale).coerceIn(11f, 14f).dp
    val heroCorner = (22f * scale).coerceIn(18f, 22f).dp
    val coverCorner = (13f * scale).coerceIn(10f, 14f).dp
    val coverShape = RoundedCornerShape(coverCorner)

    val coverCoordsMap = remember { mutableMapOf<String, LayoutCoordinates>() }
    val latestBook by rememberUpdatedState(book)
    val heroCardShape = RoundedCornerShape(heroCorner)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (cardHeight != Dp.Unspecified) Modifier.height(cardHeight) else Modifier.fillMaxHeight())
            .vitroInteractiveCard(
                shape = heroCardShape,
                variant = Ios27GlassVariant.Card,
                palette = palette,
                style = readingStyle,
                backdrop = backdrop,
                verticalOnly = false,
                maxPullDp = 16.dp,
                pressScaleTarget = 1.028f,
                showFingerHighlight = true,
                onClick = {
                    val target = latestBook
                    val bounds = coverCoordsMap[target.id]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                    onLaunchBook(target, bounds)
                },
            ),
    ) {
        AnimatedContent(
            targetState = book,
            contentKey = { it.id },
            transitionSpec = {
                fadeIn(animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing))
                    .togetherWith(
                        fadeOut(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)),
                    )
            },
            modifier = Modifier.fillMaxSize(),
            label = "heroBookCrossfade",
        ) { displayBook ->
            val ambientColor = remember(displayBook.id, displayBook.coverPath, tick, palette) {
                CoverAssetCache.getAmbientColor(displayBook, 0, palette)
            }
            val authorClean = remember(displayBook.author) {
                displayBook.author.trim().takeIf { it.isNotEmpty() && it != "未知" && it != "未知作者" }
            }
            val eyebrowText = remember(authorClean, displayBook.lastReadAtMillis) {
                val timeText = relativeTimeAgoLabel(displayBook.lastReadAtMillis)
                if (authorClean != null) "$authorClean · $timeText" else timeText
            }
            val animatedProgress by animateFloatAsState(
                targetValue = displayBook.progress.toFloat().coerceIn(0f, 1f),
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
                label = "heroProgress",
            )
            val progressPercent = (animatedProgress * 100f).roundToInt().coerceIn(0, 100)
            val coverShadowTint = if (isLight) {
                lerpColor(ambientColor, Color.Black, 0.55f).copy(alpha = 0.42f)
            } else {
                lerpColor(ambientColor, Color.Black, 0.35f).copy(alpha = 0.70f)
            }

            DisposableEffect(displayBook.id) {
                onDispose {
                    coverCoordsMap.remove(displayBook.id)
                }
            }

            val cardDensity = LocalDensity.current
            val cardFallbackHeightPx = LocalWindowInfo.current.containerSize.height.coerceAtLeast(1)
            var cardBoxHeightPx by remember(cardHeight) {
                mutableIntStateOf(
                    if (cardHeight != Dp.Unspecified) {
                        with(cardDensity) { cardHeight.roundToPx().coerceAtLeast(1) }
                    } else {
                        cardFallbackHeightPx
                    },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (cardHeight == Dp.Unspecified) {
                            Modifier.onSizeChanged { sz ->
                                if (sz.height > 0 && cardBoxHeightPx != sz.height) {
                                    cardBoxHeightPx = sz.height
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                val effectiveHeight = if (cardHeight != Dp.Unspecified) {
                    cardHeight
                } else {
                    with(cardDensity) { cardBoxHeightPx.toDp() }
                }
                val coverHeight = (effectiveHeight - pad * 2).coerceAtLeast(84.dp)
                val coverWidth = (coverHeight.value * 0.66f).dp
                val heroSlotAlpha = LocalHeroBookSlotAlpha.current
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(pad),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = coverWidth, height = coverHeight)
                            .graphicsLayer { alpha = heroSlotAlpha(displayBook.id) }
                            .shadow(
                                elevation = if (isLight) 11.dp else 15.dp,
                                shape = coverShape,
                                clip = false,
                                ambientColor = coverShadowTint,
                                spotColor = coverShadowTint,
                            )
                            .onPlaced { coords ->
                                coverCoordsMap[displayBook.id] = coords
                            },
                    ) {
                        BookCoverView(
                            book = displayBook,
                            palette = palette,
                            width = coverWidth,
                            height = coverHeight,
                            cornerRadius = coverCorner,
                            coverVersionTick = tick,
                        )
                    }
                    Spacer(modifier = Modifier.width((14f * scale).dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val chapterMaxLines = if (effectiveHeight < 178.dp) 1 else 2
                        val chapterTextColor = palette.text.copy(alpha = if (isLight) 0.78f else 0.82f)
                        // 顶部文案区占据剩余高度并裁切，底部「时长 + 胶囊」固定高度锚定在底边，文案再长也不会挤没按钮
                        Column(modifier = Modifier.weight(1f).clipToBounds()) {
                            AnimatedContent(
                                targetState = eyebrowText,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
                                        .togetherWith(
                                            fadeOut(animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)),
                                        )
                                },
                                label = "heroEyebrowTransition",
                            ) { labelText ->
                                Text(
                                    text = labelText,
                                    color = secondaryText,
                                    fontSize = (11f * scale).coerceIn(10f, 12f).sp,
                                    lineHeight = (13.5f * scale).sp,
                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.height((2.5f * scale).dp))
                            Text(
                                text = cleanBookTitle(displayBook.title),
                                color = palette.text,
                                fontSize = (17f * scale).coerceIn(14.5f, 18.5f).sp,
                                lineHeight = (20.5f * scale).sp,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.35).sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val chapterTitle = remember(displayBook.safeCurrentChapter.title) {
                                displayBook.safeCurrentChapter.title.trim()
                            }
                            if (chapterTitle.isNotEmpty()) {
                                Spacer(modifier = Modifier.height((2.5f * scale).dp))
                                AnimatedContent(
                                    targetState = chapterTitle,
                                    transitionSpec = {
                                        fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
                                            .togetherWith(
                                                fadeOut(animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)),
                                            )
                                    },
                                    label = "heroChapterTransition",
                                ) { chapterLabel ->
                                    Text(
                                        text = chapterLabel,
                                        color = chapterTextColor,
                                        fontSize = (12f * scale).coerceIn(10.5f, 13f).sp,
                                        lineHeight = (15.5f * scale).sp,
                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        maxLines = chapterMaxLines,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height((6f * scale).dp))
                        val compactScale = if (effectiveHeight < 176.dp) {
                            (effectiveHeight.value / 178f).coerceIn(0.84f, 1f) * scale
                        } else {
                            scale
                        }
                        val bookReadingSeconds = remember(bookStats, displayBook.id) {
                            totalReadingSecondsForBook(bookStats, displayBook.id)
                        }
                        val readingDurationLabel = remember(bookReadingSeconds) {
                            "已阅读 ${compactDurationLabel(bookReadingSeconds)}"
                        }
                        val outerHeight = (40f * compactScale).coerceIn(36f, 42f).dp
                        val ringStroke = (3.6f * compactScale).coerceIn(3.2f, 4f).dp

                        Column(modifier = Modifier.fillMaxWidth()) {
                            AnimatedContent(
                                targetState = readingDurationLabel,
                                transitionSpec = {
                                    (fadeIn(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)) +
                                        slideInVertically(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)) {
                                            (it * 0.25f).roundToInt()
                                        })
                                        .togetherWith(
                                            fadeOut(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)) +
                                                slideOutVertically(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)) {
                                                    -(it * 0.25f).roundToInt()
                                                },
                                        )
                                },
                                label = "heroDurationTransition",
                            ) { durationText ->
                                Text(
                                    text = durationText,
                                    color = secondaryText,
                                    fontSize = (11.5f * compactScale).coerceIn(10f, 12.5f).sp,
                                    lineHeight = (14f * compactScale).sp,
                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.height((4.5f * compactScale).dp))
                            CapsulePerimeterProgressButton(
                                progress = animatedProgress,
                                progressPercent = progressPercent,
                                actionPalette = actionPalette,
                                outerHeight = outerHeight,
                                ringStroke = ringStroke,
                                compactScale = compactScale,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

private class UpperArchGeometryCache {
    private var lastW = -1f
    private var lastY = -1f
    private var lastR = -1f
    var plateauPx: Float = 2f
        private set
    var cornerRPx: Float = 1f
        private set
    val archPath = Path()
    val leftEarPath = Path()
    val rightEarPath = Path()
    val contourPath = Path()

    fun ensureUpdated(width: Float, plateauY: Float, cornerR: Float) {
        if (abs(width - lastW) <= 0.25f &&
            abs(plateauY - lastY) <= 0.25f &&
            abs(cornerR - lastR) <= 0.25f
        ) {
            return
        }
        lastW = width
        lastY = plateauY
        lastR = cornerR
        val safeW = width.coerceAtLeast(2f)
        val safeY = plateauY.coerceAtLeast(2f).roundToInt().toFloat()
        val safeR = cornerR.coerceIn(1f, minOf(safeW * 0.45f, safeY * 0.45f).coerceAtLeast(1f))
        plateauPx = safeY
        cornerRPx = safeR
        val earBottomY = safeY + safeR

        archPath.reset()
        archPath.moveTo(0f, 0f)
        archPath.lineTo(safeW, 0f)
        archPath.lineTo(safeW, earBottomY)
        archPath.arcTo(
            rect = Rect(safeW - 2f * safeR, safeY, safeW, safeY + 2f * safeR),
            startAngleDegrees = 0f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false,
        )
        archPath.lineTo(safeR, safeY)
        archPath.arcTo(
            rect = Rect(0f, safeY, 2f * safeR, safeY + 2f * safeR),
            startAngleDegrees = 270f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false,
        )
        archPath.close()

        leftEarPath.reset()
        leftEarPath.moveTo(0f, safeY)
        leftEarPath.lineTo(safeR, safeY)
        leftEarPath.arcTo(
            rect = Rect(0f, safeY, 2f * safeR, safeY + 2f * safeR),
            startAngleDegrees = 270f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false,
        )
        leftEarPath.close()

        rightEarPath.reset()
        rightEarPath.moveTo(safeW - safeR, safeY)
        rightEarPath.lineTo(safeW, safeY)
        rightEarPath.lineTo(safeW, earBottomY)
        rightEarPath.arcTo(
            rect = Rect(safeW - 2f * safeR, safeY, safeW, safeY + 2f * safeR),
            startAngleDegrees = 0f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false,
        )
        rightEarPath.close()

        contourPath.reset()
        contourPath.moveTo(0f, earBottomY)
        contourPath.arcTo(
            rect = Rect(0f, safeY, 2f * safeR, safeY + 2f * safeR),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false,
        )
        contourPath.lineTo(safeW - safeR, safeY)
        contourPath.arcTo(
            rect = Rect(safeW - 2f * safeR, safeY, safeW, safeY + 2f * safeR),
            startAngleDegrees = 270f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false,
        )
    }
}

private fun buildHorizontalEdgeFadedBrush(
    width: Float,
    color: Color,
    edgeFadePx: Float,
    edgeZeroPx: Float,
): Brush {
    val safeW = width.coerceAtLeast(4f)
    val zeroFrac = (edgeZeroPx / safeW).coerceIn(0.001f, 0.10f)
    val fadeFrac = (edgeFadePx / safeW).coerceIn(zeroFrac + 0.01f, 0.45f)
    val midFrac = ((zeroFrac + fadeFrac) * 0.5f).coerceIn(zeroFrac + 0.002f, fadeFrac - 0.002f)
    val cSoft = color.copy(alpha = color.alpha * 0.42f)
    return Brush.horizontalGradient(
        0.0f to Color.Transparent,
        zeroFrac to Color.Transparent,
        midFrac to cSoft,
        fadeFrac to color,
        (1f - fadeFrac) to color,
        (1f - midFrac) to cSoft,
        (1f - zeroFrac) to Color.Transparent,
        1.0f to Color.Transparent,
        startX = 0f,
        endX = safeW,
    )
}

private class StageContourStrokeBrushCache(
    private val darkColor: Color,
    private val lightColor: Color,
    private val edgeFadePx: Float,
    private val edgeZeroPx: Float,
) {
    private var lastW = -1f
    var darkBrush: Brush? = null
        private set
    var lightBrush: Brush? = null
        private set

    fun ensureForWidth(width: Float) {
        val safeW = width.coerceAtLeast(4f)
        if (abs(safeW - lastW) <= 0.25f && darkBrush != null && lightBrush != null) return
        lastW = safeW
        darkBrush = buildHorizontalEdgeFadedBrush(safeW, darkColor, edgeFadePx, edgeZeroPx)
        lightBrush = buildHorizontalEdgeFadedBrush(safeW, lightColor, edgeFadePx, edgeZeroPx)
    }
}

private class StageContourShadowCache(
    private val color: Color,
    private val depthPx: Float,
    private val edgeFadePx: Float,
    private val edgeZeroPx: Float,
) {
    private var lastW = -1f
    private var strokeBrush: Brush? = null

    fun drawTo(
        scope: androidx.compose.ui.graphics.drawscope.DrawScope,
        width: Float,
        contourPath: Path,
    ) {
        val safeW = width.coerceAtLeast(4f)
        if (abs(safeW - lastW) > 0.25f || strokeBrush == null) {
            lastW = safeW
            strokeBrush = buildHorizontalEdgeFadedBrush(safeW, color, edgeFadePx, edgeZeroPx)
        }
        val b = strokeBrush ?: return
        // Opaque Layer 3 sits directly above Layer 2 and covers the upper half of each stroke,
        // leaving only a smooth horizontal-edge-faded downward skirt with zero cut-off seam.
        scope.drawPath(
            path = contourPath,
            brush = b,
            alpha = 0.20f,
            style = Stroke(width = depthPx * 2.0f, cap = StrokeCap.Butt),
        )
        scope.drawPath(
            path = contourPath,
            brush = b,
            alpha = 0.34f,
            style = Stroke(width = depthPx * 1.15f, cap = StrokeCap.Butt),
        )
        scope.drawPath(
            path = contourPath,
            brush = b,
            alpha = 0.46f,
            style = Stroke(width = depthPx * 0.48f, cap = StrokeCap.Butt),
        )
    }
}

private fun recentVerticalBookCoverDimensions(
    slotWidth: Dp,
    maxCardHeight: Dp,
): Pair<Dp, Dp> {
    val titleBlockReserve = 34.dp
    val coverGap = 7.dp
    val maxCoverW = (slotWidth - 8.dp).coerceAtLeast(72.dp)
    val maxCoverH = (maxCardHeight - titleBlockReserve - coverGap).coerceAtLeast(100.dp)
    val coverH = minOf(maxCoverH, (maxCoverW.value / 0.70f).dp)
    val coverW = (coverH.value * 0.70f).dp.coerceAtMost(maxCoverW)
    return coverW to coverH
}

@Composable
private fun RecentVerticalBookRow(
    books: List<BookEntry>,
    baseIndex: Int,
    palette: AppPalette,
    slotWidth: Dp,
    maxCardHeight: Dp,
    coverVersionTick: Int,
    rowTranslationYProvider: () -> Float = { 0f },
    rowBaseTopInRootProvider: () -> Float = { 0f },
    plateauYProvider: () -> Float = { 0f },
    onLaunchBook: (BookEntry, Rect?) -> Unit,
) {
    val (coverW, _) = recentVerticalBookCoverDimensions(slotWidth = slotWidth, maxCardHeight = maxCardHeight)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        for (col in 0 until 3) {
            val book = books.getOrNull(col)
            if (book != null) {
                RecentVerticalBookCard(
                    book = book,
                    index = baseIndex + col + 1,
                    palette = palette,
                    slotWidth = slotWidth,
                    maxCardHeight = maxCardHeight,
                    coverVersionTick = coverVersionTick,
                    rowTranslationYProvider = rowTranslationYProvider,
                    rowBaseTopInRootProvider = rowBaseTopInRootProvider,
                    plateauYProvider = plateauYProvider,
                    onLaunchBook = onLaunchBook,
                )
            } else {
                Spacer(modifier = Modifier.width(coverW))
            }
        }
    }
}

@Composable
private fun RecentVerticalBookCard(
    book: BookEntry,
    index: Int,
    palette: AppPalette,
    slotWidth: Dp,
    maxCardHeight: Dp,
    coverVersionTick: Int = CoverAssetCache.versionTick,
    rowTranslationYProvider: () -> Float = { 0f },
    rowBaseTopInRootProvider: () -> Float = { 0f },
    plateauYProvider: () -> Float = { 0f },
    onLaunchBook: (BookEntry, Rect?) -> Unit,
) {
    val isLight = palette.isLight
    val coverGap = 7.dp
    val titleBlockReserve = 34.dp
    val (coverW, coverH) = recentVerticalBookCoverDimensions(slotWidth = slotWidth, maxCardHeight = maxCardHeight)
    val coverCorner = 10.dp
    val coverShape = RoundedCornerShape(coverCorner)

    val coverCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val interactionSource = remember(book.id) { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    val coverRimColor = if (isLight) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f)
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val cardDensity = LocalDensity.current
    val lipFeatherPx = with(cardDensity) { 6.dp.toPx().coerceAtLeast(1f) }
    val lipProximityPx = with(cardDensity) { 2.dp.toPx() }
    val lipRampPx = with(cardDensity) { 8.dp.toPx().coerceAtLeast(1f) }
    val overhangDimBrush = remember(lipFeatherPx) {
        Brush.verticalGradient(
            0.00f to Color.Black,
            0.40f to Color.Black.copy(alpha = 0.44f),
            1.00f to Color.Transparent,
            startY = 0f,
            endY = lipFeatherPx,
        )
    }

    // Isolate cover + title column directly without card background or drop shadow so edges stay clean
    Column(
        modifier = Modifier
            .width(coverW)
            .heightIn(max = maxCardHeight)
            .graphicsLayer()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val coords = coverCoordsHolder[0]?.takeIf { it.isAttached }
                onLaunchBook(book, coords?.unclippedBoundsInRoot())
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(width = coverW, height = coverH)
                .graphicsLayer { alpha = heroSlotAlpha(book.id) }
                .clip(coverShape)
                .onPlaced { coords -> coverCoordsHolder[0] = coords },
        ) {
            BookCoverView(
                book = book,
                palette = palette,
                width = coverW,
                height = coverH,
                cornerRadius = coverCorner,
                coverVersionTick = coverVersionTick,
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(width = 0.5.dp, color = coverRimColor, shape = coverShape),
            )
            // Tight lip overhang dim restricted strictly to sliding cover bounds when passing upper stage lip
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val dy = rowTranslationYProvider()
                        val rowBaseTopY = rowBaseTopInRootProvider()
                        if (abs(dy) > 0.5f && size.height > 1f && rowBaseTopY > 0f) {
                            val cardTopInRoot = rowBaseTopY + dy
                            val lipLocalY = plateauYProvider() - cardTopInRoot
                            if (lipLocalY > -lipProximityPx && lipLocalY < size.height) {
                                val rampFrac = ((lipLocalY + lipProximityPx) / lipRampPx).coerceIn(0f, 1f)
                                val dimAlpha = (if (isLight) 0.075f else 0.17f) * rampFrac
                                if (dimAlpha > 0.003f) {
                                    val exposedLipTop = lipLocalY.coerceAtLeast(0f)
                                    val featherH = lipFeatherPx.coerceAtMost(size.height - exposedLipTop)
                                    if (featherH > 0.5f) {
                                        translate(left = 0f, top = exposedLipTop) {
                                            drawRect(
                                                brush = overhangDimBrush,
                                                alpha = dimAlpha,
                                                size = Size(size.width, featherH),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
            )
        }

        Spacer(modifier = Modifier.height(coverGap))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(titleBlockReserve),
            contentAlignment = Alignment.TopCenter,
        ) {
            Text(
                text = cleanBookTitle(book.title),
                color = palette.text,
                fontSize = 11.8.sp,
                lineHeight = 15.sp,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.1).sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

@Composable
private fun EmptyStageCard(
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    title: String,
    subtitle: String,
    scale: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val readingStyle = LocalReadingStyle.current
    val emptyCardShape = RoundedCornerShape((20f * scale).dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .vitroInteractiveCard(
                shape = emptyCardShape,
                variant = Ios27GlassVariant.Card,
                palette = palette,
                style = readingStyle,
                backdrop = backdrop,
                verticalOnly = false,
                maxPullDp = 16.dp,
                pressScaleTarget = 1.028f,
                showFingerHighlight = true,
                onClick = null,
            )
            .padding((18f * scale).dp),
    ) {
        Text(
            text = title,
            color = palette.text,
            fontSize = (16.5f * scale).sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height((6f * scale).dp))
        Text(
            text = subtitle,
            color = palette.text.copy(alpha = if (palette.isLight) 0.66f else 0.72f),
            fontSize = (12.5f * scale).sp,
            lineHeight = (19f * scale).sp,
        )
    }
}

fun compactDurationLabel(seconds: Int): String {
    if (seconds <= 0) return "0 分钟"
    val minutes = if (seconds < 60) 1 else (seconds / 60.0).roundToInt()
    if (minutes < 60) return "$minutes 分钟"
    val hours = minutes / 60
    val rest = minutes % 60
    return if (rest == 0) "${hours}小时" else "${hours}小时${rest}分"
}

private fun totalReadingSecondsForBook(
    bookStats: Map<String, Map<String, Int>>,
    bookId: String,
): Int {
    val direct = bookStats[bookId]
    if (direct != null) return direct.values.sum()
    var sum = 0
    for ((_, inner) in bookStats) {
        sum += inner[bookId] ?: 0
    }
    return sum
}

fun relativeTimeAgoLabel(timeMillis: Long?): String {
    if (timeMillis == null || timeMillis <= 0L) return "尚未翻阅"
    val diffSec = ((System.currentTimeMillis() - timeMillis) / 1000L).coerceAtLeast(0L)
    val diffMin = diffSec / 60L
    if (diffMin < 1L) return "刚刚读过"
    if (diffMin < 60L) return "$diffMin 分钟前读过"
    val diffHours = diffMin / 60L
    if (diffHours < 24L) return "$diffHours 小时前读过"
    val diffDays = diffHours / 24L
    if (diffDays < 7L) return "$diffDays 天前读过"
    val dt = Instant.ofEpochMilli(timeMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    return "${dt.monthValue}月${dt.dayOfMonth}日读过"
}

private fun contrastRatio(foreground: Color, background: Color): Float {
    val l1 = maxOf(foreground.luminance(), background.luminance())
    val l2 = minOf(foreground.luminance(), background.luminance())
    return (l1 + 0.05f) / (l2 + 0.05f)
}

/**
 * 在 OKLCH 感知空间统一精炼封面色相与彩度：
 * - 极浅粉彩（如樱花粉）提升质感彩度并收敛至温柔山茶玫瑰色相，避免压暗后变成灰浊暗紫；
 * - 高明度柠檬黄系收敛至温润蜜金琥珀，避免压暗变成泥褐色；
 * - 其余绿/青/蓝/红等色相完整保留真实色感。
 */
private fun refineHeroOklchSeed(rawColor: Color): Triple<Double, Double, Double> {
    val (l0, c0, h0) = OklabSpace.colorToOklch(rawColor)
    val isYellowLime = h0 in 82.0..118.0 && l0 >= 0.72
    val isPaleLimeGreen = h0 in 118.0..132.0 && l0 >= 0.82
    val isPastelPink = l0 >= 0.76 && (h0 >= 315.0 || h0 <= 20.0)
    return when {
        isYellowLime -> Triple(0.58, 0.135, 72.0)
        isPaleLimeGreen -> Triple(
            0.54,
            (c0 * 1.15).coerceIn(0.115, 0.145),
            (h0 + 12.0).coerceAtLeast(134.0),
        )
        isPastelPink -> Triple(
            0.56,
            (c0 * 1.65).coerceIn(0.125, 0.150),
            if (h0 in 315.0..352.0) 352.0 else h0,
        )
        else -> Triple(
            (l0 * 0.88).coerceIn(0.42, 0.57),
            (c0 * 1.12).coerceIn(0.080, 0.155),
            h0,
        )
    }
}

/**
 * 从书籍封面主色推导适合直接贴于日间亮面/夜间暗面玻璃上的清新可读强调色：
 * 与 [deriveHeroActionPalette] 共享同一套 OKLCH 色彩精炼规则，确保最近阅读进度条与主卡胶囊视觉完全统一。
 */
private fun deriveHeroAccentColor(rawColor: Color, isLight: Boolean): Color {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(rawColor.toArgb(), hsv)
    if (hsv[1] < 0.08f) {
        return if (isLight) Color(0xFF4C5261) else Color(0xFFB5BBC9)
    }
    val (baseL, baseC, hueDeg) = refineHeroOklchSeed(rawColor)
    var targetL = if (isLight) baseL.coerceIn(0.40, 0.56) else (baseL + 0.16).coerceIn(0.68, 0.82)
    val targetC = if (isLight) baseC.coerceIn(0.080, 0.145) else (baseC * 0.86).coerceIn(0.070, 0.125)
    var candidate = OklabSpace.oklchToColor(targetL, targetC, hueDeg)
    val referenceSurface = if (isLight) Color(0xFFEAECEF) else Color(0xFF1D1F26)
    val minContrast = if (isLight) 3.4f else 4.5f
    var step = 0
    while (contrastRatio(candidate, referenceSurface) < minContrast && step < 10) {
        targetL = if (isLight) (targetL - 0.025).coerceAtLeast(0.28) else (targetL + 0.025).coerceAtMost(0.92)
        candidate = OklabSpace.oklchToColor(targetL, targetC, hueDeg)
        step++
    }
    return candidate
}

/**
 * 胶囊主操作按钮 + 外围同心进度环：
 * 进度环紧贴胶囊外缘，从左侧（9 点钟）起沿逆时针绕行，已读弧线使用浅一层高亮度主题色，
 * 未读底轨采用同色系柔雾槽（日间轻浅雾灰、夜间半透明暗调磨砂槽），内部实心胶囊使用更深一层纯正主题色居中显示「继续阅读 · 百分比」。
 */
@Composable
private fun CapsulePerimeterProgressButton(
    progress: Float,
    progressPercent: Int,
    actionPalette: HeroActionPalette,
    outerHeight: Dp,
    ringStroke: Dp,
    compactScale: Float,
    modifier: Modifier = Modifier,
) {
    val trackPath = remember { Path() }
    val segmentPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }
    // 紧贴外环内缘且微压 0.25dp，防止高分屏抗锯齿产生细微缝隙
    val capsuleInset = (ringStroke - 0.25.dp).coerceAtLeast(1.dp)
    val capsuleShape = RoundedCornerShape(percent = 50)

    Box(
        modifier = modifier
            .height(outerHeight),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = ringStroke.toPx()
            val inset = strokePx / 2f
            val left = inset
            val top = inset
            val right = (size.width - inset).coerceAtLeast(left + 2f)
            val bottom = (size.height - inset).coerceAtLeast(top + 2f)
            val trackHeight = (bottom - top).coerceAtLeast(2f)
            val r = trackHeight / 2f
            val xL = left + r
            val xR = (right - r).coerceAtLeast(xL)
            val cy = (top + bottom) * 0.5f
            val leftOval = Rect(left, top, left + 2f * r, bottom)
            val rightOval = Rect(right - 2f * r, top, right, bottom)

            trackPath.reset()
            trackPath.moveTo(left, cy)
            trackPath.arcTo(leftOval, startAngleDegrees = 180f, sweepAngleDegrees = -90f, forceMoveTo = false)
            trackPath.lineTo(xR, bottom)
            trackPath.arcTo(rightOval, startAngleDegrees = 90f, sweepAngleDegrees = -180f, forceMoveTo = false)
            trackPath.lineTo(xL, top)
            trackPath.arcTo(leftOval, startAngleDegrees = -90f, sweepAngleDegrees = -90f, forceMoveTo = false)
            trackPath.close()

            drawPath(
                path = trackPath,
                color = actionPalette.ringUnreached,
                style = Stroke(width = strokePx),
            )

            val fraction = progress.coerceIn(0f, 1f)
            if (fraction >= 0.996f) {
                drawPath(
                    path = trackPath,
                    color = actionPalette.ringProgress,
                    style = Stroke(width = strokePx),
                )
            } else if (fraction > 0.004f) {
                pathMeasure.setPath(trackPath, forceClosed = true)
                val totalLen = pathMeasure.length
                if (totalLen > 0f) {
                    segmentPath.reset()
                    pathMeasure.getSegment(
                        startDistance = 0f,
                        stopDistance = totalLen * fraction,
                        destination = segmentPath,
                        startWithMoveTo = true,
                    )
                    drawPath(
                        path = segmentPath,
                        color = actionPalette.ringProgress,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(capsuleInset)
                .clip(capsuleShape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(actionPalette.ctaContainer, actionPalette.ctaContainerEnd),
                    ),
                ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = actionPalette.ctaContent,
                modifier = Modifier.size((15f * compactScale).dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "继续阅读 · $progressPercent%",
                color = actionPalette.ctaContent,
                fontSize = (12.4f * compactScale).coerceIn(11f, 13.5f).sp,
                lineHeight = (15f * compactScale).sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }
    }
}

internal data class HeroActionPalette(
    val accent: Color,
    val ringProgress: Color,
    val ringUnreached: Color,
    val ctaContainer: Color,
    val ctaContainerEnd: Color,
    val ctaContent: Color,
)

@Composable
private fun rememberAnimatedHeroColor(
    target: Color,
    isLight: Boolean,
    isVisibleState: State<Boolean>,
): Color {
    // 切换深浅色时按 isLight 重置插值起点，保证日夜切换首帧对比度准确；换书封面时 340ms 平滑过渡
    val anim = remember(isLight) { Animatable(target) }
    LaunchedEffect(target, isLight, isVisibleState) {
        if (anim.value != target) {
            if (!isVisibleState.value) {
                anim.snapTo(target)
            } else {
                anim.animateTo(target, animationSpec = tween(durationMillis = 340))
            }
        }
    }
    return anim.value
}

@Composable
private fun rememberAnimatedHeroActionPalette(
    target: HeroActionPalette,
    isLight: Boolean,
    isVisibleState: State<Boolean>,
): HeroActionPalette = HeroActionPalette(
    accent = rememberAnimatedHeroColor(target.accent, isLight, isVisibleState),
    ringProgress = rememberAnimatedHeroColor(target.ringProgress, isLight, isVisibleState),
    ringUnreached = rememberAnimatedHeroColor(target.ringUnreached, isLight, isVisibleState),
    ctaContainer = rememberAnimatedHeroColor(target.ctaContainer, isLight, isVisibleState),
    ctaContainerEnd = rememberAnimatedHeroColor(target.ctaContainerEnd, isLight, isVisibleState),
    ctaContent = rememberAnimatedHeroColor(target.ctaContent, isLight, isVisibleState),
)

/**
 * 推导主卡片胶囊与外围进度环的日夜分治配色（方案 1：全站统一纯白文字 + 内深外浅层次）：
 * - 内部实心胶囊：OKLCH 宝石质感纯正主题色，全程保证纯白文字与图标的高对比可读性；
 * - 外围进度环：浅一阶同色系清透光弧，日间强制保证相对玻璃卡片 >= 1.85 对比度，杜绝外环隐形或比未读槽更淡。
 */
internal fun deriveHeroActionPalette(
    rawColor: Color,
    fallbackPrimary: Color = Color(0xFF6B7B93),
    isLight: Boolean,
): HeroActionPalette {
    val rawHsv = FloatArray(3)
    AndroidColor.colorToHSV(rawColor.toArgb(), rawHsv)
    val baseColor = if (rawHsv[1] < 0.08f) fallbackPrimary else rawColor

    val baseHsv = FloatArray(3)
    AndroidColor.colorToHSV(baseColor.toArgb(), baseHsv)
    val isNeutral = baseHsv[1] < 0.08f
    val accent = deriveHeroAccentColor(baseColor, isLight)

    if (isNeutral) {
        return if (isLight) {
            HeroActionPalette(
                accent = accent,
                ringProgress = Color(0xFF98A1B5),
                ringUnreached = Color(0xFFDCDEE5).copy(alpha = 0.92f),
                ctaContainer = Color(0xFF4C5261),
                ctaContainerEnd = Color(0xFF3F4452),
                ctaContent = Color.White,
            )
        } else {
            HeroActionPalette(
                accent = accent,
                ringProgress = Color(0xFFB5BBC9),
                ringUnreached = Color(0xFF3E414C).copy(alpha = 0.56f),
                ctaContainer = Color(0xFF3E424E),
                ctaContainerEnd = Color(0xFF323640),
                ctaContent = Color.White,
            )
        }
    }

    val (seedL, seedC, hueDeg) = refineHeroOklchSeed(baseColor)

    if (isLight) {
        var capL = seedL
        val capC = seedC
        var ctaContainer = OklabSpace.oklchToColor(capL, capC, hueDeg)
        var step = 0
        while (contrastRatio(Color.White, ctaContainer) < 4.15f && step < 12) {
            capL = (capL - 0.02).coerceAtLeast(0.32)
            ctaContainer = OklabSpace.oklchToColor(capL, capC, hueDeg)
            step++
        }
        val ctaContainerEnd = OklabSpace.oklchToColor(
            l = (capL - 0.045).coerceAtLeast(0.28),
            c = (capC + 0.008).coerceAtMost(0.165),
            hueDeg = hueDeg,
        )

        var ringL = (capL + 0.19).coerceAtMost(0.76)
        val ringC = (capC * 0.78).coerceIn(0.070, 0.125)
        var ringProgress = OklabSpace.oklchToColor(ringL, ringC, hueDeg)
        val lightCardSurface = Color(0xFFF5F6F8)
        var ringStep = 0
        while (contrastRatio(lightCardSurface, ringProgress) < 1.85f && ringL > capL + 0.08 && ringStep < 8) {
            ringL = (ringL - 0.02).coerceAtLeast(capL + 0.08)
            ringProgress = OklabSpace.oklchToColor(ringL, ringC, hueDeg)
            ringStep++
        }
        val ringUnreached = lerpColor(Color(0xFFDDDFE6), ringProgress, 0.14f).copy(alpha = 0.94f)

        return HeroActionPalette(
            accent = accent,
            ringProgress = ringProgress,
            ringUnreached = ringUnreached,
            ctaContainer = ctaContainer,
            ctaContainerEnd = ctaContainerEnd,
            ctaContent = Color.White,
        )
    }

    // 深色模式：统一纯白文字 + 低眩光宝石质感内胶囊 + 柔和亮色外环
    var capL = seedL.coerceAtMost(0.55)
    val capC = (seedC * 0.90).coerceIn(0.070, 0.130)
    var ctaContainer = OklabSpace.oklchToColor(capL, capC, hueDeg)
    var step = 0
    while (contrastRatio(Color.White, ctaContainer) < 4.55f && step < 12) {
        capL = (capL - 0.02).coerceAtLeast(0.30)
        ctaContainer = OklabSpace.oklchToColor(capL, capC, hueDeg)
        step++
    }
    val ctaContainerEnd = OklabSpace.oklchToColor(
        l = (capL - 0.04).coerceAtLeast(0.25),
        c = (capC + 0.006).coerceAtMost(0.135),
        hueDeg = hueDeg,
    )

    val ringProgress = OklabSpace.oklchToColor(
        l = 0.78,
        c = (capC * 0.92).coerceIn(0.075, 0.130),
        hueDeg = hueDeg,
    )
    val ringUnreached = lerpColor(Color(0xFF363842), ringProgress, 0.18f).copy(alpha = 0.56f)

    return HeroActionPalette(
        accent = accent,
        ringProgress = ringProgress,
        ringUnreached = ringUnreached,
        ctaContainer = ctaContainer,
        ctaContainerEnd = ctaContainerEnd,
        ctaContent = Color.White,
    )
}

