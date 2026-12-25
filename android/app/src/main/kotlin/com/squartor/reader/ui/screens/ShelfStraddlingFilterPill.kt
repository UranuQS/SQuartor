package com.squartor.reader.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.DEFAULT_SHELF_LABEL
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.ui.glass.LiquidGlassSegmentedDock
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.MINI_DOCK_HEIGHT
import com.squartor.reader.ui.glass.MINI_DOCK_OVERFLOW_PAD
import com.squartor.reader.ui.glass.MINI_DOCK_PAD
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.washLegibleTextShadow
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import kotlin.math.roundToInt

internal val SHELF_FILTER_EXPANDED_HEIGHT_DP = MINI_DOCK_HEIGHT
internal val SHELF_FILTER_STICKY_HEIGHT_DP = 38.dp
internal val SHELF_FILTER_STICKY_GAP_DP = 10.dp
internal val SHELF_FILTER_HORIZONTAL_MARGIN_DP = 16.dp
internal val SHELF_FILTER_FADE_SPAN_DP = 68.dp

/**
 * Pure geometry helper for the Bookshelf straddling compact Mini-Dock filter pill:
 * - Centered `200.dp × 44.dp` liquid-droplet segmented capsule (`在读 | 未读 | 全部`) straddling
 *   the bottom feathered boundary of the flowing waterfall header.
 * - On upward scroll, gently mist-dissolves in place (`scrollAlpha: 1 -> 0` with subtle `0.22x`
 *   upward drift) rather than racing up to collide with or pass off the top bar.
 */
internal data class ShelfFilterPillGeometry(
    val leftXPx: Float,
    val topYPx: Float,
    val widthPx: Float,
    val heightPx: Float,
    val scrollAlpha: Float,
    val isVisibleOnScreen: Boolean,
)

internal fun computeShelfFilterPillGeometry(
    scrollYPx: Float,
    fullWidthPx: Float,
    expandedTopPx: Float,
    stickyTopPx: Float,
    expandedHeightPx: Float,
    searchShiftPx: Float,
    fadeSpanPx: Float,
    collapsibleHeaderEnabled: Boolean,
): ShelfFilterPillGeometry {
    val safeFullW = fullWidthPx.coerceAtLeast(1f)
    if (!collapsibleHeaderEnabled) {
        return ShelfFilterPillGeometry(
            leftXPx = 0f,
            topYPx = stickyTopPx + searchShiftPx,
            widthPx = safeFullW,
            heightPx = expandedHeightPx,
            scrollAlpha = 1f,
            isVisibleOnScreen = true,
        )
    }
    val clampedScroll = scrollYPx.coerceAtLeast(0f)
    val safeFadeSpan = fadeSpanPx.coerceAtLeast(1f)
    val rawT = (clampedScroll / safeFadeSpan).coerceIn(0f, 1f)
    val easedOut = rawT * rawT * (3f - 2f * rawT)
    val scrollAlpha = (1f - easedOut).coerceIn(0f, 1f)
    val gentleDriftPx = clampedScroll.coerceAtMost(safeFadeSpan) * 0.22f
    val topYPx = expandedTopPx + searchShiftPx - gentleDriftPx
    return ShelfFilterPillGeometry(
        leftXPx = 0f,
        topYPx = topYPx,
        widthPx = safeFullW,
        heightPx = expandedHeightPx,
        scrollAlpha = scrollAlpha,
        isVisibleOnScreen = scrollAlpha > 0.004f,
    )
}

/**
 * Bookshelf straddling Liquid Glass segmented Mini-Dock (`[ 在读 | 未读 | 全部 ]`):
 * - Uses the exact same compact draggable crystal-droplet Mini-Dock styling (`StandaloneFloatingSegmentedMiniDock`,
 *   `200.dp × 44.dp`, Kyant prism dispersion droplet + spring inertia) as Stats (`周 | 月 | 年 | 全部`).
 * - Keeps the straddling header position and gentle in-place scroll fade untouched.
 */
@Composable
internal fun ShelfStraddlingStickyFilterPill(
    tabs: List<String>,
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    displayedBookCount: Int,
    maxShelfBookCount: Int = displayedBookCount,
    palette: AppPalette,
    washSeedColor: Color,
    headerBackdrop: GlassSceneBackdrop?,
    suspendBlurState: State<Boolean>,
    headerScrollState: ShelfHeaderScrollState,
    expandedTopDp: Dp,
    expandedTopDpProvider: (() -> Dp)? = null,
    stickyTopDp: Dp,
    topBarBottomDp: Dp,
    searchSlotHeightDp: Dp,
    searchExpandAnim: Animatable<Float, AnimationVector1D>,
    isHidden: Boolean = false,
    snapVisibility: Boolean = false,
    isPetHanging: Boolean = false,
    petReactionKey: Any = selectedTab,
    petRelocationEpoch: Int = 0,
    flightFromBottomEpoch: Int = 0,
    flightFromBottomStartOffsetYPx: Float = 0f,
    onFlightFromBottomActiveChanged: ((Boolean) -> Unit)? = null,
    onStraddleCapsuleTopInRoot: ((Float) -> Unit)? = null,
    petTickActiveState: State<Boolean>? = null,
    modifier: Modifier = Modifier,
) {
    @Suppress("UNUSED_VARIABLE")
    val unusedTopBarBottom = topBarBottomDp

    val density = LocalDensity.current
    val readingStyle = LocalReadingStyle.current

    val expandedTopPx = with(density) { expandedTopDp.toPx() }
    val stickyTopPx = with(density) { stickyTopDp.toPx() }
    val expandedHeightPx = with(density) { SHELF_FILTER_EXPANDED_HEIGHT_DP.toPx() }
    val overflowPadPx = with(density) { MINI_DOCK_OVERFLOW_PAD.toPx() }
    val petHeadroomPx = with(density) { INK_PET_TOP_HEADROOM_DP.toPx() }
    val searchSlotHeightPx = with(density) { searchSlotHeightDp.toPx() }
    val fadeSpanPx = with(density) { SHELF_FILTER_FADE_SPAN_DP.toPx() }
    val collapseSpanPx = maxOf(expandedTopPx - stickyTopPx, fadeSpanPx)

    val animatedPillVisibleAlpha by animateFloatAsState(
        targetValue = if (isHidden) 0f else 1f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "shelfFilterPillVisibility",
    )
    val pillVisibleAlpha = if (snapVisibility) {
        if (isHidden) 0f else 1f
    } else {
        animatedPillVisibleAlpha
    }
    val scrollAlphaState = remember(headerScrollState, collapseSpanPx, fadeSpanPx) {
        derivedStateOf {
            if (!headerScrollState.collapsibleHeaderEnabledState.value) {
                1f
            } else {
                val scrollPx = headerScrollState.readScrollYPx(collapseSpanPx).coerceAtLeast(0f)
                val rawT = (scrollPx / fadeSpanPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                val easedOut = rawT * rawT * (3f - 2f * rawT)
                (1f - easedOut).coerceIn(0f, 1f)
            }
        }
    }
    val isOnScreenState = remember(scrollAlphaState) {
        derivedStateOf { scrollAlphaState.value > 0.004f }
    }
    // Detach pointerInput strictly before rising Row 1 book covers reach the capsule bottom
    // (~28dp scroll -> scrollAlpha ~0.63) so taps on book covers gliding over the pill
    // always hit the cover rather than the occluded pill underneath.
    val isTouchableState = remember(scrollAlphaState, isHidden) {
        derivedStateOf { !isHidden && scrollAlphaState.value >= 0.65f }
    }

    val consumedFlightFromBottomEpochState = remember { mutableIntStateOf(flightFromBottomEpoch) }
    val flightFromBottomOffsetY = remember { Animatable(0f) }
    val latestOnFlightFromBottomActiveChanged by rememberUpdatedState(onFlightFromBottomActiveChanged)
    LaunchedEffect(flightFromBottomEpoch) {
        if (flightFromBottomEpoch <= consumedFlightFromBottomEpochState.intValue) return@LaunchedEffect
        consumedFlightFromBottomEpochState.intValue = flightFromBottomEpoch
        val startY = flightFromBottomStartOffsetYPx.coerceAtLeast(0f)
        if (startY <= 2f) {
            flightFromBottomOffsetY.snapTo(0f)
            latestOnFlightFromBottomActiveChanged?.invoke(false)
            return@LaunchedEffect
        }
        latestOnFlightFromBottomActiveChanged?.invoke(true)
        try {
            flightFromBottomOffsetY.snapTo(startY)
            flightFromBottomOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = 420f,
                    visibilityThreshold = 0.5f,
                ),
            )
            flightFromBottomOffsetY.snapTo(0f)
        } finally {
            latestOnFlightFromBottomActiveChanged?.invoke(false)
        }
    }

    val isolatedBackdrop = rememberIsolatedVitroBackdrop(headerBackdrop)
    val labels = remember(tabs) {
        tabs.map { if (it == DEFAULT_SHELF_NAME) DEFAULT_SHELF_LABEL else it }
    }
    val selectedIdx = tabs.indexOf(selectedTab).coerceIn(0, (tabs.size - 1).coerceAtLeast(0))

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawWithContent {
                if (pillVisibleAlpha * scrollAlphaState.value > 0.004f) {
                    this@drawWithContent.drawContent()
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val fullW = constraints.maxWidth.coerceAtLeast(1).toFloat()
                    val scrollPx = headerScrollState.readScrollYPx(collapseSpanPx)
                    val searchShiftPx = searchSlotHeightPx * searchExpandAnim.value.coerceIn(0f, 1f)
                    val liveExpandedTopPx = expandedTopDpProvider?.invoke()?.toPx() ?: expandedTopPx
                    val geom = computeShelfFilterPillGeometry(
                        scrollYPx = scrollPx,
                        fullWidthPx = fullW,
                        expandedTopPx = liveExpandedTopPx,
                        stickyTopPx = stickyTopPx,
                        expandedHeightPx = expandedHeightPx,
                        searchShiftPx = searchShiftPx,
                        fadeSpanPx = fadeSpanPx,
                        collapsibleHeaderEnabled = headerScrollState.collapsibleHeaderEnabledState.value,
                    )
                    val animFlightY = flightFromBottomOffsetY.value
                    val liveFlightY = if (flightFromBottomEpoch > consumedFlightFromBottomEpochState.intValue) {
                        flightFromBottomStartOffsetYPx.coerceAtLeast(0f)
                    } else {
                        animFlightY
                    }
                    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    val placeX = ((constraints.maxWidth - placeable.width) * 0.5f).roundToInt().coerceAtLeast(0)
                    val placeY = (geom.topYPx - overflowPadPx - petHeadroomPx + liveFlightY).roundToInt()
                    layout(constraints.maxWidth, (placeY + placeable.height).coerceAtLeast(0)) {
                        if (geom.isVisibleOnScreen) {
                            placeable.placeRelative(placeX, placeY)
                        }
                    }
                }
                .graphicsLayer {
                    val combinedAlpha = (pillVisibleAlpha * scrollAlphaState.value).coerceIn(0f, 1f)
                    alpha = combinedAlpha
                    compositingStrategy = if (combinedAlpha in 0.004f..0.996f) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                }
                .drawBehind {
                    syncVitroBackdropCoordinates(
                        from = headerBackdrop,
                        to = isolatedBackdrop,
                    )
                },
        ) {
            val hideGlassNow = isHidden || !isOnScreenState.value
            val countText = "$displayedBookCount 本"
            // Keep slot width rock-steady across `在读` / `未读` / `全部` / `搁置` tab switches so the
            // centered capsule & Kyant active-label layer NEVER shift horizontally mid-flight!
            val countSlotWidth = if (maxOf(maxShelfBookCount, displayedBookCount) >= 1000) 64.dp else 58.dp
            val slotWidthDp = if (labels.size >= 4) 52.dp else 58.dp
            val totalPillWidthDp = slotWidthDp * labels.size + MINI_DOCK_PAD * 2 + 6.dp + countSlotWidth
            val petOffsetXDp = (totalPillWidthDp * 0.5f - 44.dp).coerceAtLeast(48.dp)
            val petExtraBottomDp = if (isPetHanging) INK_PET_HANG_EXTRA_BOTTOM_DP else 0.dp
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier.height(
                    MINI_DOCK_HEIGHT + MINI_DOCK_OVERFLOW_PAD * 2 + INK_PET_TOP_HEADROOM_DP + petExtraBottomDp,
                ),
            ) {
                val useLightWashStyling = palette.isLight &&
                    readingStyle.activeWaterfallFilter(true).usesLightColorWashStage &&
                    !isPetHanging
                val washPalette = remember(useLightWashStyling, washSeedColor) {
                    if (useLightWashStyling) {
                        com.squartor.reader.ui.glass.computeLightColorWashPalette(washSeedColor)
                    } else {
                        null
                    }
                }
                // Keep selected tab accent ink 100% unified with Main Dock (`resolveVibrantDockActiveInk`)
                // across both Dark Mode and Light Waterfall wash modes.
                val selectedInkOverride = Color.Unspecified
                val inactiveInkOverride = when {
                    washPalette != null -> washPalette.inkSecondary
                    else -> Color.Unspecified
                }
                val glassTintOverride = if (washPalette != null) {
                    val base = washPalette.glassTintForBlur(
                        blurLevel = readingStyle.glassBlurLevel,
                        filter = readingStyle.lightWaterfallFilter,
                    )
                    // L1 Light Waterfall legibility: richer luminous theme crystal glass (26..40%)
                    // keeping refined ink unmistakably crisp over bright pastel covers.
                    base.copy(alpha = (base.alpha + 0.12f).coerceIn(0.26f, 0.40f))
                } else {
                    Color.Unspecified
                }
                val restPillFillOverride = if (washPalette != null) {
                    // Clean frosted-white backing so the unified theme accent label pops crisply over pastel covers.
                    Color.White.copy(alpha = 0.56f)
                } else {
                    Color.Unspecified
                }
                val dividerColorOverride = if (washPalette != null) {
                    Color.White.copy(alpha = 0.38f)
                } else {
                    Color.Unspecified
                }
                val lightWashTextShadow = remember(washPalette) {
                    washPalette?.let { washLegibleTextShadow(it, subtle = true) }
                }
                LiquidGlassSegmentedDock(
                    labels = labels,
                    selectedIndex = selectedIdx,
                    onSelectIndex = { idx ->
                        tabs.getOrNull(idx)?.let { target ->
                            if (selectedTab != target) {
                                onSelectTab(target)
                            }
                        }
                    },
                    palette = palette,
                    backdrop = isolatedBackdrop,
                    slotWidth = slotWidthDp,
                    style = readingStyle,
                    isHidden = hideGlassNow,
                    suspendVitroBlur = suspendBlurState.value,
                    touchEnabled = isTouchableState.value,
                    trailingLabel = countText,
                    trailingSlotWidth = countSlotWidth,
                    selectedInkOverride = selectedInkOverride,
                    inactiveInkOverride = inactiveInkOverride,
                    glassTintOverride = glassTintOverride,
                    restPillFillOverride = restPillFillOverride,
                    dividerColorOverride = dividerColorOverride,
                    textShadow = lightWashTextShadow,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = INK_PET_TOP_HEADROOM_DP)
                        .onGloballyPositioned { coords ->
                            val isAtRest = kotlin.math.abs(flightFromBottomOffsetY.value) <= 0.5f &&
                                flightFromBottomEpoch <= consumedFlightFromBottomEpochState.intValue
                            if (coords.isAttached && isAtRest && headerScrollState.readScrollYPx(collapseSpanPx) <= 1f && searchExpandAnim.value <= 0.01f) {
                                val capsuleTop = coords.boundsInRoot().top + overflowPadPx
                                if (capsuleTop > 0f) {
                                    onStraddleCapsuleTopInRoot?.invoke(capsuleTop)
                                }
                            }
                        },
                )
                val latestHideGlassNow = rememberUpdatedState(hideGlassNow)
                val resolvedPetTickActiveState = remember(petTickActiveState) {
                    derivedStateOf {
                        !latestHideGlassNow.value && (petTickActiveState?.value ?: true)
                    }
                }
                ShelfMiniDockInkPet(
                    isLight = palette.isLight,
                    isVisible = !hideGlassNow,
                    touchEnabled = isTouchableState.value,
                    reactionKey = petReactionKey,
                    selectedTabIndex = selectedIdx,
                    tabCount = labels.size,
                    scrollYPxProvider = { headerScrollState.readScrollYPx(collapseSpanPx) },
                    hanging = isPetHanging,
                    relocationEpoch = petRelocationEpoch,
                    relocationMovingDown = false,
                    dockTopDpProvider = { (expandedTopDpProvider?.invoke() ?: expandedTopDp).value },
                    isTickActiveState = resolvedPetTickActiveState,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(
                            x = petOffsetXDp,
                            // Capsule top sits at `INK_PET_TOP_HEADROOM_DP + MINI_DOCK_OVERFLOW_PAD = 40dp`,
                            // belly tucks 1.4dp into top bezel (`41.4dp`), minus internal `SEAT_Y` (`38.28dp`) = `3.12dp`
                            y = 3.12.dp,
                        ),
                )
            }
        }
    }
}

/**
 * Passive scroll observer kept as a clean no-op when sticky auto-tuck is disabled (natural fade mode).
 */
@Composable
internal fun rememberShelfStickyFilterAutoTuckConnection(
    enabled: Boolean,
    collapseDistancePx: Float,
    readScrollYPx: () -> Float,
    onTuckChanged: (Boolean) -> Unit,
): NestedScrollConnection {
    val latestEnabled = rememberUpdatedState(enabled)
    val latestOnTuckChanged = rememberUpdatedState(onTuckChanged)
    @Suppress("UNUSED_VARIABLE")
    val unusedCollapse = collapseDistancePx
    @Suppress("UNUSED_VARIABLE")
    val unusedRead = readScrollYPx
    return remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!latestEnabled.value) {
                    latestOnTuckChanged.value(false)
                }
                return Offset.Zero
            }
        }
    }
}
