package com.squartor.reader.ui.glass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassEffectState
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
internal fun VitroGlassPopoverMenuCore(
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    closeAnchorBoundsInRoot: Rect? = null,
    liveAnchorBoundsProvider: (() -> Rect?)? = null,
    initialOverlayOriginInRoot: Offset = Offset.Zero,
    items: List<VitroGlassPopoverItem>,
    palette: AppPalette,
    readingStyle: ReadingStyle,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop?,
    width: Dp,
    anchorCornerDp: Dp,
    anchorIcon: ImageVector?,
    anchorIconSize: Dp,
    anchorIconTint: Color = Color.Unspecified,
    anchorContent: (@Composable () -> Unit)? = null,
    anchorPortal: PopoverAnchorPortal? = null,
    tintOverride: Color = Color.Unspecified,
    anchorTintOverride: Color = Color.Unspecified,
    isDockAnchorOverride: Boolean? = null,
    saturationOverride: Float = Float.NaN,
    brightnessOverride: Float = Float.NaN,
    textShadow: Shadow? = null,
    placement: VitroPopoverPlacement = VitroPopoverPlacement.CoverAnchor,
    opening: LiquidGlassPopupOpening = LiquidGlassPopupOpening.Grow,
    anchorGapDp: Dp = 8.dp,
    bottomClearanceDp: Dp = 0.dp,
    neckAnchorCenterXInRoot: Float? = null,
    animateOnEnter: Boolean,
    onPresentingChanged: ((Boolean) -> Unit)?,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
    onTargetBoundsChanged: ((Rect) -> Unit)? = null,
    onNearRestChanged: ((Boolean) -> Unit)? = null,
    onSettled: (() -> Unit)?,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val popoverHost = LocalVitroPopoverHost.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnPresentingChanged by rememberUpdatedState(onPresentingChanged)
    val currentOnOrbVisibilityChanged by rememberUpdatedState(onOrbVisibilityChanged)
    val currentOnTargetBoundsChanged by rememberUpdatedState(onTargetBoundsChanged)
    val currentOnNearRestChanged by rememberUpdatedState(onNearRestChanged)
    val currentLiveAnchorBoundsProvider by rememberUpdatedState(liveAnchorBoundsProvider)

    var overlayOriginInRoot by remember { mutableStateOf(initialOverlayOriginInRoot) }
    val overlayCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var overlaySizePx by remember { mutableStateOf(Size.Zero) }
    var lastValidAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    if (anchorBoundsInRoot != null && anchorBoundsInRoot != Rect.Zero) {
        lastValidAnchorBounds = anchorBoundsInRoot
    }

    val anchorRectRef = remember { arrayOfNulls<Rect>(1) }
    val closeAnchorRectRef = remember { arrayOfNulls<Rect>(1) }
    val targetRectRef = remember { arrayOfNulls<Rect>(1) }
    val targetRectTick = remember { mutableIntStateOf(0) }
    val liveOriginForClose = overlayCoordsRef[0]
        ?.takeIf { it.isAttached }
        ?.positionInRoot()
        ?: overlayOriginInRoot
    closeAnchorRectRef[0] = closeAnchorBoundsInRoot
        ?.takeIf { it != Rect.Zero }
        ?.translate(-liveOriginForClose.x, -liveOriginForClose.y)
    val menuPanelCornerPx = with(density) { 24.dp.toPx() }
    val driver = rememberLiquidGlassPopupDriver(
        visible = visible,
        opening = opening,
        animateOnEnter = animateOnEnter,
        instant = false,
        itemCount = items.size,
        anchorRectProvider = {
            val liveRoot = currentLiveAnchorBoundsProvider?.invoke()?.takeIf { it != Rect.Zero }
            if (liveRoot != null) {
                val origin = overlayCoordsRef[0]
                    ?.takeIf { it.isAttached }
                    ?.positionInRoot()
                    ?: overlayOriginInRoot
                liveRoot.translate(-origin.x, -origin.y)
            } else {
                anchorRectRef[0]
            }
        },
        targetRectProvider = { targetRectRef[0] },
        closeAnchorRectProvider = { closeAnchorRectRef[0] },
        densityVal = density.density,
        panelRadiusPx = menuPanelCornerPx,
        onSettledClosedSync = {
            currentOnOrbVisibilityChanged?.invoke(1f)
            currentOnPresentingChanged?.invoke(false)
        },
    )
    var closingSettledOut by remember { mutableStateOf(false) }
    if (visible) {
        closingSettledOut = false
    }
    val hasItemsState = rememberUpdatedState(items.isNotEmpty())
    val arrivedAtStart = !visible && driver.isSettledClosed
    val active = items.isNotEmpty() && !closingSettledOut

    val isStretchMode = opening == LiquidGlassPopupOpening.Stretch
    val isDetachedMode = opening == LiquidGlassPopupOpening.DetachedPop
    // Borderless text/inline/cover long-press anchors (corner <= 14dp or custom anchorContent/Icon with corner < 20dp)
    // melt their glass rim smoothly with openProgress; glass-pill anchors (22dp+ capsules / Mini-Dock / Dock orb) stay solid 1f.
    val hasBorderlessAnchor = !isStretchMode && !isDetachedMode && (
        anchorCornerDp <= 14.dp ||
            ((anchorContent != null || anchorPortal != null || anchorIcon != null) && anchorCornerDp < 20.dp)
        )
    val isFromLargeOrbCore = anchorCornerDp > 25.dp
    val preBlurredBackdropsRoot = LocalPreBlurredVitroBackdrops.current
    val agslHolder = remember(backdrop, preBlurredBackdropsRoot) {
        findPreBlurredBackdrop(backdrop, preBlurredBackdropsRoot)
    }
    val useSinglePassAgsl = agslHolder != null
    val keepRealAnchorInStretchFallback = isDetachedMode || (isStretchMode && !useSinglePassAgsl)

    fun resolveOrbVisibility(): Float = when {
        !hasItemsState.value -> 1f
        keepRealAnchorInStretchFallback -> 1f
        visible -> 0f
        !visible && driver.isSettledClosed -> 1f
        else -> 0f
    }

    fun resolveSurfaceAlpha(): Float = when {
        !hasItemsState.value -> 0f
        !visible && driver.isSettledClosed -> 0f
        isDetachedMode -> {
            @Suppress("UNUSED_EXPRESSION")
            driver.frameTickState.intValue
            driver.detachedSurfaceAlpha
        }
        hasBorderlessAnchor -> {
            // Subscribe draw/derivedStateOf callers to physics frame ticks so VitroPopoverGlassPane
            // (`isPaneHiddenState` + `graphicsLayer`) never freezes hidden at Frame-0 openProgress=0f.
            @Suppress("UNUSED_EXPRESSION")
            driver.frameTickState.intValue
            driver.openProgress.coerceIn(0f, 1f)
        }
        else -> 1f
    }

    if (active) {
        SideEffect {
            if (visible && items.isNotEmpty()) {
                currentOnPresentingChanged?.invoke(true)
                currentOnOrbVisibilityChanged?.invoke(if (keepRealAnchorInStretchFallback) 1f else 0f)
            } else if (!visible && (items.isEmpty() || arrivedAtStart)) {
                currentOnOrbVisibilityChanged?.invoke(1f)
                currentOnPresentingChanged?.invoke(false)
            }
        }
        LaunchedEffect(visible, items.isEmpty(), arrivedAtStart) {
            snapshotFlow { resolveOrbVisibility() }
                .distinctUntilChanged()
                .collect { frac ->
                    currentOnOrbVisibilityChanged?.invoke(frac)
                }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            currentOnOrbVisibilityChanged?.invoke(1f)
        }
    }

    LaunchedEffect(visible, arrivedAtStart, items.isEmpty()) {
        if (visible && items.isNotEmpty()) {
            currentOnPresentingChanged?.invoke(true)
            currentOnOrbVisibilityChanged?.invoke(if (keepRealAnchorInStretchFallback) 1f else 0f)
        } else if (!visible && (items.isEmpty() || arrivedAtStart)) {
            currentOnOrbVisibilityChanged?.invoke(1f)
            currentOnPresentingChanged?.invoke(false)
            closingSettledOut = true
            onSettled?.invoke()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(69f)
            .onGloballyPositioned { coords ->
                overlayCoordsRef[0] = coords
                val pos = coords.positionInRoot()
                if (pos != overlayOriginInRoot) {
                    overlayOriginInRoot = pos
                }
                val sz = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
                if (sz != overlaySizePx) {
                    overlaySizePx = sz
                }
            },
    ) {
        if (!active) return@Box

        val isLight = palette.isLight
        val isDark = !isLight
        val blurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
        val baseTintAlpha = ios27BaseTintAlpha(blurLevel, isDark)
        val usingFallback = backdrop == null
        val glassState = if (!useSinglePassAgsl && backdrop != null) rememberGlassEffectState() else null
        val isFromLargeOrb = isFromLargeOrbCore
        val dockShadowCache = remember { Ios27DockElevationRenderCache() }
        val dockRimCache = remember { Ios27DockElevationRenderCache() }
        val dockLightRimBrush = rememberDockOpticalRimBrush(isDark = false)
        val stablePopoverTint = remember(usingFallback, isDark, isFromLargeOrb, blurLevel, baseTintAlpha, tintOverride) {
            resolvePopoverStableTint(
                usingFallback = usingFallback,
                isDark = isDark,
                blurLevel = blurLevel,
                baseTintAlpha = baseTintAlpha,
                tintOverride = tintOverride,
            )
        }
        val view = LocalView.current
        val coroutineScope = rememberCoroutineScope()
        val openGlowDriver = rememberGlasmioPressGlowDriver()
        val openGlowTapRootRef = remember { arrayOf(Offset.Unspecified) }
        var prevVisibleForOpenGlow by remember { mutableStateOf(false) }
        LaunchedEffect(visible) {
            if (visible && !prevVisibleForOpenGlow) {
                currentOnNearRestChanged?.invoke(false)
                openGlowTapRootRef[0] = popoverHost?.lastTriggerTapRoot ?: Offset.Unspecified
                openGlowDriver.triggerOpeningPulse(coroutineScope)
            } else if (!visible) {
                openGlowTapRootRef[0] = Offset.Unspecified
            }
            prevVisibleForOpenGlow = visible
        }

        var expandedSubmenuIndex by remember { mutableStateOf<Int?>(null) }
        var lastExpandedParentIndex by remember { mutableIntStateOf(0) }
        var lastExpandedParentItem by remember { mutableStateOf<VitroGlassPopoverItem?>(null) }
        val activeExpandedItem = expandedSubmenuIndex?.let { items.getOrNull(it) }?.takeIf { it.subItems.isNotEmpty() }
        if (expandedSubmenuIndex != null && activeExpandedItem != null) {
            lastExpandedParentIndex = expandedSubmenuIndex!!
            lastExpandedParentItem = activeExpandedItem
        }
        BackHandler(enabled = visible) {
            if (expandedSubmenuIndex != null) {
                expandedSubmenuIndex = null
            } else {
                currentOnDismiss()
            }
        }
        val visibleRows = remember(items, expandedSubmenuIndex) {
            buildPopoverVisibleRows(items, expandedSubmenuIndex)
        }
        var parentColumnTopInRootPx by remember { mutableFloatStateOf(0f) }
        var childColumnTopInRootPx by remember { mutableFloatStateOf(0f) }
        val rowRootBoundsMap = remember { mutableMapOf<String, Pair<Float, Float>>() }
        val parentRowLocalBoundsMap = remember { mutableMapOf<String, Pair<Float, Float>>() }
        val panelLeftRef = remember { floatArrayOf(0f) }
        val panelTopRef = remember { floatArrayOf(0f) }
        val parentRectRef = remember { floatArrayOf(0f, 0f, 0f, 0f) } // left, top, w, h
        val childRectRef = remember { floatArrayOf(0f, 0f, 0f, 0f) } // left, top, w, h
        val childCutoutInParentRef = remember { floatArrayOf(0f, 0f, 0f, 0f) } // relLeft, relTop, w, h
        val parentCutoutPath = remember { Path() }
        val childCutCornerPx = with(density) { 24.dp.toPx() }

        fun rowLocalBounds(rowKey: String): Pair<Float, Float>? {
            if (rowKey.startsWith("p_")) {
                val local = parentRowLocalBoundsMap[rowKey]
                if (local != null && local.second > 1f) {
                    return local.first.coerceAtLeast(0f) to local.second
                }
            }
            val (rootY, h) = rowRootBoundsMap[rowKey] ?: return null
            val colTop = if (rowKey.startsWith("p_")) parentColumnTopInRootPx else childColumnTopInRootPx
            val localTop = rootY - colTop
            return if (localTop >= -2f && h > 1f) localTop.coerceAtLeast(0f) to h else null
        }

        var isMenuTouching by remember { mutableStateOf(false) }
        var menuOverlayPointer by remember { mutableStateOf(Offset.Unspecified) }
        var hoveredIndex by remember { mutableStateOf<Int?>(null) }
        val highlightAlphaAnim = remember { Animatable(0f) }
        val highlightTopAnim = remember { Animatable(0f) }
        val highlightHeightAnim = remember { Animatable(0f) }
        val dragPullX = remember { Animatable(0f) }
        val dragPullY = remember { Animatable(0f) }

        LaunchedEffect(expandedSubmenuIndex) {
            hoveredIndex = null
            highlightAlphaAnim.snapTo(0f)
        }
        LaunchedEffect(visible, items.size) {
            if (!visible) {
                expandedSubmenuIndex = null
                isMenuTouching = false
                hoveredIndex = null
                launch { highlightAlphaAnim.animateTo(0f, tween(durationMillis = 75)) }
                launch { dragPullX.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 520f)) }
                launch { dragPullY.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 520f)) }
            }
        }
        LaunchedEffect(hoveredIndex, isMenuTouching, visibleRows) {
            val idx = hoveredIndex
            val row = idx?.let { visibleRows.getOrNull(it) }
            val bounds = row?.let { rowLocalBounds(it.key) }
            if (isMenuTouching && bounds != null) {
                val (targetTop, targetHeight) = bounds
                val jumpImmediate = highlightAlphaAnim.value < 0.06f
                if (jumpImmediate) {
                    highlightTopAnim.snapTo(targetTop)
                    highlightHeightAnim.snapTo(targetHeight)
                } else {
                    launch {
                        highlightTopAnim.animateTo(targetTop, spring(dampingRatio = 0.80f, stiffness = 680f))
                    }
                    launch {
                        highlightHeightAnim.animateTo(targetHeight, spring(dampingRatio = 0.80f, stiffness = 680f))
                    }
                }
                highlightAlphaAnim.animateTo(1f, tween(durationMillis = 65))
            } else {
                highlightAlphaAnim.animateTo(0f, tween(durationMillis = 155))
            }
        }

        val marginPx = with(density) { 12.dp.toPx() }
        val textMeasurer = rememberTextMeasurer()
        val popoverUiFontFamily = androidx.compose.material3.LocalTextStyle.current.fontFamily
        val targetWidthPx = remember(items, width, density, textMeasurer, popoverUiFontFamily) {
            val minWidthPx = with(density) { 124.dp.toPx() }
            val maxWidthPx = with(density) { maxOf(width, 240.dp).toPx() }
            val rowBasePadPx = with(density) { 32.dp.toPx() } // 6.dp*2 outer + 10.dp*2 inner
            val iconSlotPx = with(density) { 29.dp.toPx() } // 19.dp icon + 10.dp gap
            val trailingSlotPx = with(density) { 26.dp.toPx() } // 8.dp gap + 18.dp chevron/check
            val trailingBreathPx = with(density) { 14.dp.toPx() }
            val plainBreathPx = with(density) { 12.dp.toPx() }
            val measureStyle = TextStyle(
                fontFamily = popoverUiFontFamily,
                fontSize = 14.5.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            )

            fun measureRowPx(item: VitroGlassPopoverItem, reserveTrailing: Boolean): Float {
                val textPx = textMeasurer.measure(
                    text = item.label,
                    style = measureStyle,
                    maxLines = 1,
                ).size.width * 1.03f
                val leading = if (item.icon != null) iconSlotPx else 0f
                val trailing = if (reserveTrailing) trailingSlotPx + trailingBreathPx else plainBreathPx
                return rowBasePadPx + leading + textPx + trailing
            }

            val parentAnySelected = items.any { it.selected || !it.dismissOnClick }
            var widestPx = minWidthPx
            for (item in items) {
                val parentHasTrailing = item.subItems.isNotEmpty() || item.selected || parentAnySelected
                widestPx = maxOf(widestPx, measureRowPx(item, reserveTrailing = parentHasTrailing))
                item.reserveLabel?.takeIf { it.isNotBlank() }?.let { reserve ->
                    widestPx = maxOf(widestPx, measureRowPx(item.copy(label = reserve), reserveTrailing = parentHasTrailing))
                }
                if (item.subItems.isNotEmpty()) {
                    widestPx = maxOf(widestPx, measureRowPx(item, reserveTrailing = true))
                    val subAnySelected = item.subItems.any { it.selected }
                    for (sub in item.subItems) {
                        val subHasTrailing = sub.selected || subAnySelected
                        widestPx = maxOf(widestPx, measureRowPx(sub, reserveTrailing = subHasTrailing))
                    }
                }
            }
            widestPx.coerceIn(minWidthPx, maxWidthPx).roundToInt().coerceAtLeast(120)
        }
        val fallbackAnchorPx = with(density) { 44.dp.toPx() }
        // Apple iOS 原生双卡层叠纵深展开（Stacked Cascade）
        val submenuShowTarget = visible && activeExpandedItem != null
        val cascadeProgressState = animateFloatAsState(
            targetValue = if (submenuShowTarget) 1f else 0f,
            animationSpec = if (submenuShowTarget) {
                spring(dampingRatio = 0.82f, stiffness = 420f, visibilityThreshold = 0.001f)
            } else if (!visible) {
                // Direct exit from Level 2: tuck child noticeably faster than parent collapse
                // so Level 2 vanishes cleanly into Level 1 before Level 1 lands on the Dock `+` orb.
                spring(dampingRatio = 0.90f, stiffness = 760f, visibilityThreshold = 0.001f)
            } else {
                // Critically damped on L2 collapse so cascadeProgress monotonically settles to 0f
                // without undershoot bouncing across the L1<->L2 header handoff threshold.
                spring(dampingRatio = 1.0f, stiffness = 560f, visibilityThreshold = 0.001f)
            },
            label = "popoverAppleStackedCascade",
        )
        val cascadeProgress = cascadeProgressState.value
        var exitedDirectlyFromChild by remember { mutableStateOf(false) }
        var prevVisibleForDirectExit by remember { mutableStateOf(visible) }
        val directExitStartRectRef = remember { arrayOfNulls<Rect>(1) }
        if (prevVisibleForDirectExit && !visible) {
            if (expandedSubmenuIndex != null || cascadeProgress > 0.003f) {
                exitedDirectlyFromChild = true
                directExitStartRectRef[0] = if (childRectRef[2] > 16f && childRectRef[3] > 16f) {
                    Rect(
                        left = childRectRef[0],
                        top = childRectRef[1],
                        right = childRectRef[0] + childRectRef[2],
                        bottom = childRectRef[1] + childRectRef[3],
                    )
                } else {
                    null
                }
            }
        } else if (!prevVisibleForDirectExit && visible) {
            exitedDirectlyFromChild = false
            directExitStartRectRef[0] = null
        }
        prevVisibleForDirectExit = visible
        if (visible && exitedDirectlyFromChild) {
            exitedDirectlyFromChild = false
            directExitStartRectRef[0] = null
        }
        val liveLastExpandedParentItem = items.getOrNull(lastExpandedParentIndex)?.takeIf { it.subItems.isNotEmpty() }
        val submenuDisplayItem = activeExpandedItem ?: liveLastExpandedParentItem ?: lastExpandedParentItem
        val isDirectExitingFromChild = !visible && exitedDirectlyFromChild && submenuDisplayItem != null
        val mountChildGlassPane = submenuDisplayItem != null && (
            submenuShowTarget ||
                (visible && cascadeProgress > 0.003f) ||
                (isDirectExitingFromChild && cascadeProgress > 0.16f && driver.openProgress > 0.22f)
            )
        val mountChildContent = submenuDisplayItem != null && (
            mountChildGlassPane || (isDirectExitingFromChild && cascadeProgress > 0.16f && driver.openProgress > 0.22f)
            )
        val childDirectExitFade: () -> Float = {
            if (isDirectExitingFromChild) {
                val pNow = ((cascadeProgressState.value - 0.18f) / 0.50f).coerceIn(0f, 1f)
                val bNow = ((driver.openProgress - 0.30f) / 0.45f).coerceIn(0f, 1f)
                (pNow * bNow).coerceIn(0f, 1f)
            } else {
                1f
            }
        }
        val childGlassState = if (!useSinglePassAgsl && backdrop != null) rememberGlassEffectState() else null
        val childDockShadowCache = remember { Ios27DockElevationRenderCache() }
        val childDockRimCache = remember { Ios27DockElevationRenderCache() }
        val childCardShape = remember { RoundedCornerShape(24.dp) }
        val childCardCurHRef = remember { floatArrayOf(1f) }
        val hasLightInk = palette.text.luminance() > 0.5f

        val stableChildTint = remember(stablePopoverTint, isDark, blurLevel, tintOverride, usingFallback) {
            resolveChildSubmenuStableTint(stablePopoverTint, isDark, blurLevel, tintOverride, usingFallback)
        }
        val childOpticalRimBrush = remember(isDark, hasLightInk) {
            createPopoverChildOpticalRimBrush(isDark, hasLightInk)
        }
        val anchorCornerPx = with(density) { anchorCornerDp.toPx() }
        val panelCornerPx = with(density) { 24.dp.toPx() }
        val parentInsetPx = with(density) { 5.dp.toPx() }
        val parentRisePx = with(density) { 4.dp.toPx() }

        fun resolveCascadedTargetRect(): Rect? {
            @Suppress("UNUSED_EXPRESSION")
            targetRectTick.intValue
            val rawT = targetRectRef[0] ?: return null
            val pCascade = cascadeProgressState.value.coerceIn(0f, 1f)
            return if (pCascade > 0.002f) {
                Rect(
                    left = rawT.left + parentInsetPx * pCascade,
                    top = rawT.top - parentRisePx * pCascade,
                    right = rawT.right - parentInsetPx * pCascade,
                    bottom = rawT.bottom - parentRisePx * pCascade,
                )
            } else {
                rawT
            }
        }

        fun evaluateSnapshot(): LiquidPopupFrameSnapshot? {
            @Suppress("UNUSED_EXPRESSION")
            targetRectTick.intValue
            val a = (if (!visible) closeAnchorRectRef[0] else null) ?: anchorRectRef[0] ?: return null
            val rawT = targetRectRef[0] ?: return null
            val neckLocalX = neckAnchorCenterXInRoot?.let { it - overlayOriginInRoot.x }
            val baseSnap = driver.evaluateSnapshot(
                anchorRect = a,
                targetRect = rawT,
                anchorCornerPx = anchorCornerPx,
                panelRadiusPx = panelCornerPx,
                density = density.density,
                sourceHasGlassBackground = !hasBorderlessAnchor,
                neckAnchorCenterX = neckLocalX,
            )
            currentOnNearRestChanged?.let { cb ->
                if (visible) {
                    cb(false)
                } else {
                    val pad16 = 16f * density.density
                    val p = baseSnap.panelRect
                    val aRect = baseSnap.anchorBodyRect
                    cb(
                        baseSnap.contentAlpha < 0.12f &&
                            p.left >= aRect.left - pad16 &&
                            p.top >= aRect.top - pad16 &&
                            p.right <= aRect.right + pad16 &&
                            p.bottom <= aRect.bottom + pad16,
                    )
                }
            }
            val pCascade = cascadeProgressState.value.coerceIn(0f, 1f)
            if (pCascade <= 0.0005f) return baseSnap
            // Apply L2 stacked-cascade inset/rise deterministically in lockstep with resolveCascadedTargetRect()
            // so parent glass & content never snap when glasmioMotion.isExpandedSettled flips during L2 expansion.
            val weight = baseSnap.openProgress.coerceIn(0f, 1f)
            val dx = parentInsetPx * pCascade * weight
            val dy = parentRisePx * pCascade * weight
            val p = baseSnap.panelRect
            val maxInset = ((p.width - 16f) * 0.5f).coerceAtLeast(0f)
            val safeDx = dx.coerceAtMost(maxInset)
            return baseSnap.copy(
                panelRect = Rect(
                    left = p.left + safeDx,
                    top = p.top - dy,
                    right = p.right - safeDx,
                    bottom = p.bottom - dy,
                ),
            )
        }

        val parentLocalPointerProvider: () -> Offset = {
            if (menuOverlayPointer != Offset.Unspecified && !submenuShowTarget) {
                Offset(
                    x = menuOverlayPointer.x - (parentRectRef[0] + dragPullX.value),
                    y = menuOverlayPointer.y - (parentRectRef[1] + dragPullY.value),
                )
            } else {
                Offset.Unspecified
            }
        }
        val childLocalPointerProvider: () -> Offset = {
            if (menuOverlayPointer != Offset.Unspecified && submenuShowTarget) {
                Offset(
                    x = menuOverlayPointer.x - (childRectRef[0] + dragPullX.value),
                    y = menuOverlayPointer.y - (childRectRef[1] + dragPullY.value),
                )
            } else {
                Offset.Unspecified
            }
        }
        val dynamicGlassShape = remember(anchorCornerDp, driver) {
            RoundedCornerShape(
                corner = object : CornerSize {
                    override fun toPx(shapeSize: Size, density: Density): Float {
                        val snap = evaluateSnapshot() ?: return 24f * density.density
                        return if (snap.hasAnchorBody && snap.openProgress < 0.08f) {
                            snap.anchorBodyRadiusPx
                        } else {
                            snap.panelRadiusPx
                        }
                    }
                },
            )
        }
        val dividerColor = palette.text.copy(alpha = if (isLight && !hasLightInk) 0.08f else 0.14f)
        val backHeaderDividerColor = palette.text.copy(alpha = if (isLight && !hasLightInk) 0.12f else 0.18f)

        Layout(
            modifier = Modifier
                .fillMaxSize()
                .popoverMenuPointerInteraction(
                    visible = visible,
                    items = items,
                    visibleRows = visibleRows,
                    expandedSubmenuIndex = expandedSubmenuIndex,
                    density = density,
                    haptics = haptics,
                    view = view,
                    coroutineScope = coroutineScope,
                    parentRectRef = parentRectRef,
                    childRectRef = childRectRef,
                    dragPullX = dragPullX,
                    dragPullY = dragPullY,
                    resolveHoveredRow = { overlayPos, inChild ->
                        resolvePopoverHoveredRow(
                            overlayPos = overlayPos,
                            inChildCard = inChild,
                            visibleRows = visibleRows,
                            parentRectRef = parentRectRef,
                            childRectRef = childRectRef,
                            dragPullX = dragPullX.value,
                            dragPullY = dragPullY.value,
                            density = density,
                            rowLocalBounds = ::rowLocalBounds,
                        )
                    },
                    onPointerChanged = { pos -> menuOverlayPointer = pos },
                    onTouchingChanged = { touching -> isMenuTouching = touching },
                    onHoveredIndexChanged = { hoveredIndex = it },
                    onExpandedSubmenuIndexChanged = { expandedSubmenuIndex = it },
                    onDismiss = { currentOnDismiss() },
                ),
            content = {
                // [0] Parent L1 Liquid Glass pane (Single-Pass AGSL on API 33+, Vitro fallback otherwise)
                if (agslHolder != null) {
                    SinglePassAgslPopoverGlassLayer(
                        holder = agslHolder,
                        snapshotProvider = { evaluateSnapshot() },
                        dragPullProvider = {
                            if (submenuShowTarget) Offset.Zero else Offset(dragPullX.value, dragPullY.value)
                        },
                        surfaceAlphaProvider = { resolveSurfaceAlpha() },
                        isDark = isDark,
                        blurLevel = blurLevel,
                        isDockOrbAnchor = isFromLargeOrbCore,
                        isDockAnchorProvider = {
                            isDockAnchorOverride
                                ?: (isFromLargeOrbCore ||
                                    (anchorRectRef[0]?.let { a -> targetRectRef[0]?.let { t -> t.center.y < a.center.y } } == true))
                        },
                        panelTintOverride = tintOverride,
                        anchorTintOverride = if (anchorTintOverride.isSpecified) anchorTintOverride else tintOverride,
                        brightnessOverride = brightnessOverride,
                        pointerOverlayProvider = { Offset.Unspecified },
                        pointerPressedProvider = { false },
                        reserveRectProvider = { resolveCascadedTargetRect() },
                        openGlowProvider = { boxLeft, boxTop ->
                            val aOverlay = anchorRectRef[0]
                            val rawTapRoot = openGlowTapRootRef[0]
                            val aRoot = lastValidAnchorBounds
                            val tapOverlay = if (rawTapRoot != Offset.Unspecified && aRoot != null) {
                                val pad = 16f * this.density
                                if (rawTapRoot.x >= aRoot.left - pad &&
                                    rawTapRoot.x <= aRoot.right + pad &&
                                    rawTapRoot.y >= aRoot.top - pad &&
                                    rawTapRoot.y <= aRoot.bottom + pad
                                ) {
                                    Offset(
                                        x = rawTapRoot.x - overlayOriginInRoot.x,
                                        y = rawTapRoot.y - overlayOriginInRoot.y,
                                    )
                                } else {
                                    Offset.Unspecified
                                }
                            } else {
                                Offset.Unspecified
                            }
                            openGlowDriver.buildOverlayPressGlow(
                                density = this.density,
                                boxLeft = boxLeft,
                                boxTop = boxTop,
                                anchorRect = aOverlay,
                                isDark = isDark,
                                overlayTapPos = tapOverlay,
                            )
                        },
                        modifier = Modifier.drawWithContent {
                            val cascadeP = cascadeProgressState.value.coerceIn(0f, 1f)
                            @Suppress("UNUSED_EXPRESSION")
                            val _dragX = dragPullX.value
                            @Suppress("UNUSED_EXPRESSION")
                            val _dragY = dragPullY.value
                            val cw = childRectRef[2]
                            val ch = childRectRef[3]
                            if (cascadeP >= 0.55f && cw > 12f && ch > 12f) {
                                val cl = childRectRef[0] + (if (submenuShowTarget) _dragX else 0f) - 0.75f
                                val ct = childRectRef[1] + (if (submenuShowTarget) _dragY else 0f) - 0.75f
                                val cr = cl + cw + 1.5f
                                val cb = ct + ch + 1.5f
                                val r = minOf(childCutCornerPx, (cr - cl) * 0.5f, (cb - ct) * 0.5f)
                                parentCutoutPath.rewind()
                                parentCutoutPath.fillType = PathFillType.NonZero
                                parentCutoutPath.addRoundRect(
                                    RoundRect(
                                        left = cl,
                                        top = ct,
                                        right = cr,
                                        bottom = cb,
                                        cornerRadius = CornerRadius(r, r),
                                    ),
                                )
                                clipPath(parentCutoutPath, clipOp = ClipOp.Difference) {
                                    this@drawWithContent.drawContent()
                                }
                            } else {
                                drawContent()
                            }
                        },
                    )
                } else {
                    val morphingBoundsState = remember { mutableStateOf(false) }
                    val paneHiddenState = remember(driver, visible, arrivedAtStart) {
                        derivedStateOf { resolveSurfaceAlpha() <= 0.004f }
                    }
                    VitroPopoverGlassPane(
                        modifier = Modifier
                            .drawWithContent {
                                val cascadeP = cascadeProgressState.value.coerceIn(0f, 1f)
                                @Suppress("UNUSED_EXPRESSION")
                                val _dragX = dragPullX.value
                                @Suppress("UNUSED_EXPRESSION")
                                val _dragY = dragPullY.value
                                val cw = childCutoutInParentRef[2]
                                val ch = childCutoutInParentRef[3]
                                if (cascadeP >= 0.55f && cw > 12f && ch > 12f) {
                                    val cl = childCutoutInParentRef[0] - 0.75f
                                    val ct = childCutoutInParentRef[1] - 0.75f
                                    val cr = childCutoutInParentRef[0] + cw + 0.75f
                                    val cb = childCutoutInParentRef[1] + ch + 0.75f
                                    if (cr > cl + 2f && cb > ct + 2f) {
                                        val r = minOf(childCutCornerPx, (cr - cl) * 0.5f, (cb - ct) * 0.5f)
                                        parentCutoutPath.rewind()
                                        parentCutoutPath.fillType = PathFillType.NonZero
                                        parentCutoutPath.addRoundRect(
                                            RoundRect(
                                                left = cl,
                                                top = ct,
                                                right = cr,
                                                bottom = cb,
                                                cornerRadius = CornerRadius(r, r),
                                            ),
                                        )
                                        if (cb >= size.height - 8f) {
                                            parentCutoutPath.addRect(
                                                androidx.compose.ui.geometry.Rect(
                                                    left = minOf(cl, -48f),
                                                    top = ct + r,
                                                    right = maxOf(cr, size.width + 48f),
                                                    bottom = maxOf(cb, size.height + 64f),
                                                ),
                                            )
                                        }
                                        clipPath(parentCutoutPath, clipOp = ClipOp.Difference) {
                                            this@drawWithContent.drawContent()
                                        }
                                    } else {
                                        drawContent()
                                    }
                                } else {
                                    drawContent()
                                }
                            },
                        glassShape = dynamicGlassShape,
                        surfaceAlphaProvider = { resolveSurfaceAlpha() },
                        elevationFactorProvider = { resolveSurfaceAlpha() },
                        boundsTProvider = { driver.openProgress },
                        isMorphingBoundsState = morphingBoundsState,
                        isPaneHiddenState = paneHiddenState,
                        isDark = isDark,
                        isFromLargeOrb = isFromLargeOrb,
                        alwaysRenderGlass = true,
                        usingFallback = usingFallback,
                        dockShadowCache = dockShadowCache,
                        dockRimCache = dockRimCache,
                        dockLightRimBrush = dockLightRimBrush,
                        palette = palette,
                        readingStyle = readingStyle,
                        backdrop = backdrop,
                        stableTint = stablePopoverTint,
                        saturationOverride = saturationOverride,
                        brightnessOverride = brightnessOverride,
                        disableLightCenterVeil = tintOverride.isSpecified,
                        glassState = glassState,
                        fingerPointerProvider = { Offset.Unspecified },
                        fingerPressed = false,
                        showFingerHighlight = false,
                    )
                }

                // [1] Parent L1 Content Box (pinned to targetRect, clipped to live glass bounds)
                VitroPopoverParentMenuContent(
                    items = items,
                    visibleRows = visibleRows,
                    palette = palette,
                    textShadow = textShadow,
                    isLight = isLight,
                    isDark = isDark,
                    hasLightInk = hasLightInk,
                    snapshotProvider = { evaluateSnapshot() },
                    targetRectProvider = { resolveCascadedTargetRect() },
                    submenuShowTarget = submenuShowTarget,
                    mountChildContent = mountChildContent,
                    lastExpandedParentIndex = lastExpandedParentIndex,
                    isDirectExitingFromChild = isDirectExitingFromChild,
                    isMenuTouching = isMenuTouching,
                    hoveredIndex = hoveredIndex,
                    dividerColor = dividerColor,
                    cascadeProgressProvider = { cascadeProgressState.value },
                    contentFadeProvider = { evaluateSnapshot()?.contentAlpha ?: 0f },
                    highlightAlphaProvider = { highlightAlphaAnim.value },
                    highlightTopProvider = { highlightTopAnim.value },
                    highlightHeightProvider = { highlightHeightAnim.value },
                    onColumnTopPositioned = { parentColumnTopInRootPx = it },
                    onRowPositioned = { rowKey, localY, rowH -> parentRowLocalBoundsMap[rowKey] = localY to rowH },
                    childCutoutInParentRef = childCutoutInParentRef,
                )

                // [2] Child L2 Elevated Stacked Glass Pane
                if (mountChildGlassPane) {
                    VitroPopoverChildSubmenuGlassPane(
                        activeChildShape = if (isDirectExitingFromChild) dynamicGlassShape else childCardShape,
                        visible = visible,
                        isDirectExitingFromChild = isDirectExitingFromChild,
                        isDark = isDark,
                        hasLightInk = hasLightInk,
                        usingFallback = usingFallback,
                        childDockShadowCache = childDockShadowCache,
                        childDockRimCache = childDockRimCache,
                        dockLightRimBrush = dockLightRimBrush,
                        childOpticalRimBrush = childOpticalRimBrush,
                        palette = palette,
                        readingStyle = readingStyle,
                        backdrop = backdrop,
                        stableChildTint = stableChildTint,
                        saturationOverride = saturationOverride,
                        brightnessOverride = brightnessOverride,
                        disableLightCenterVeil = tintOverride.isSpecified,
                        childGlassState = childGlassState,
                        childLocalPointerProvider = childLocalPointerProvider,
                        fingerPressed = isMenuTouching && submenuShowTarget,
                        cascadeProgressState = cascadeProgressState,
                        boundsTProvider = { driver.openProgress },
                        surfaceAlphaProvider = { resolveSurfaceAlpha() },
                        elevationFactorProvider = { resolveSurfaceAlpha() },
                    )
                } else {
                    Box(modifier = Modifier.size(0.dp))
                }

                // [3] Child L2 Content Box
                if (mountChildContent) {
                    VitroPopoverChildSubmenuContent(
                        submenuDisplayItem = submenuDisplayItem,
                        palette = palette,
                        textShadow = textShadow,
                        isLight = isLight,
                        hasLightInk = hasLightInk,
                        submenuShowTarget = submenuShowTarget,
                        isDirectExitingFromChild = isDirectExitingFromChild,
                        isMenuTouching = isMenuTouching,
                        hoveredIndex = hoveredIndex,
                        dividerColor = dividerColor,
                        backHeaderDividerColor = backHeaderDividerColor,
                        childRectRef = childRectRef,
                        childCardCurHRef = childCardCurHRef,
                        cascadeProgressProvider = { cascadeProgressState.value },
                        contentFadeProvider = { evaluateSnapshot()?.contentAlpha ?: 0f },
                        childDirectExitFadeProvider = childDirectExitFade,
                        highlightAlphaProvider = { highlightAlphaAnim.value },
                        highlightTopProvider = { highlightTopAnim.value },
                        highlightHeightProvider = { highlightHeightAnim.value },
                        onColumnTopPositioned = { childColumnTopInRootPx = it },
                        onRowPositioned = { rowKey, rootY, rowH -> rowRootBoundsMap[rowKey] = rootY to rowH },
                    )
                } else {
                    Box(modifier = Modifier.size(0.dp))
                }

                // [4] Optional anchor portal / content / icon overlay (Glasmio sourceLobe tracking for Grow, swaying pill for Stretch)
                if (anchorPortal != null && !keepRealAnchorInStretchFallback) {
                    VitroPopoverAnchorPortalOverlay(
                        portal = anchorPortal,
                        snapshotProvider = { evaluateSnapshot() },
                        surfaceAlphaProvider = { resolveSurfaceAlpha() },
                        hasBorderlessAnchor = hasBorderlessAnchor,
                        anchorOverlayActiveProvider = { resolveOrbVisibility() < 0.5f },
                    )
                } else if (anchorContent != null && !keepRealAnchorInStretchFallback) {
                    VitroPopoverAnchorContentOverlay(
                        snapshotProvider = { evaluateSnapshot() },
                        anchorRectProvider = { (if (!visible) closeAnchorRectRef[0] else null) ?: anchorRectRef[0] },
                        surfaceAlphaProvider = { resolveSurfaceAlpha() },
                        hasBorderlessAnchor = hasBorderlessAnchor,
                        anchorOverlayActiveProvider = { resolveOrbVisibility() < 0.5f },
                        content = anchorContent,
                    )
                } else if (anchorIcon != null && !keepRealAnchorInStretchFallback) {
                    VitroPopoverAnchorIconOverlay(
                        anchorIcon = anchorIcon,
                        anchorIconSize = anchorIconSize,
                        tint = if (anchorIconTint.isSpecified) anchorIconTint else palette.text,
                        snapshotProvider = { evaluateSnapshot() },
                        anchorRectProvider = { (if (!visible) closeAnchorRectRef[0] else null) ?: anchorRectRef[0] },
                        surfaceAlphaProvider = { resolveSurfaceAlpha() },
                        hasBorderlessAnchor = hasBorderlessAnchor,
                        anchorOverlayActiveProvider = { resolveOrbVisibility() < 0.5f },
                    )
                }
            },
        ) { measurables, constraints ->
            val overlayW = if (constraints.hasBoundedWidth) {
                constraints.maxWidth.coerceAtLeast(1)
            } else {
                (targetWidthPx + (marginPx * 2f).roundToInt()).coerceAtLeast(320)
            }
            val overlayH = if (constraints.hasBoundedHeight) {
                constraints.maxHeight.coerceAtLeast(1)
            } else {
                with(density) { 640.dp.roundToPx() }.coerceAtLeast(480)
            }
            val overlayWf = overlayW.toFloat()
            val overlayHf = overlayH.toFloat()

            val effectiveWidthPx = targetWidthPx.coerceAtMost((overlayW - (marginPx * 2f).roundToInt()).coerceAtLeast(120))
            val maxMenuHeightPx = (overlayH - (marginPx * 2f).roundToInt()).coerceAtLeast(120)
            val p = cascadeProgressState.value.coerceIn(0f, 1f)
            val parentTargetW = (effectiveWidthPx - (parentInsetPx * 2f * p).roundToInt()).coerceAtLeast(100)

            val contentPlaceable = measurables[1].measure(
                Constraints(
                    minWidth = parentTargetW,
                    maxWidth = parentTargetW,
                    minHeight = 0,
                    maxHeight = maxMenuHeightPx,
                ),
            )
            val liveOverlayOrigin = overlayCoordsRef[0]
                ?.takeIf { it.isAttached }
                ?.positionInRoot()
                ?: overlayOriginInRoot
            val targetGeo = resolvePopoverTargetGeometry(
                overlayWf = overlayWf,
                overlayHf = overlayHf,
                marginPx = marginPx,
                fallbackAnchorPx = fallbackAnchorPx,
                effectiveWidthPx = effectiveWidthPx,
                contentHeightPx = contentPlaceable.height,
                rawAnchor = currentLiveAnchorBoundsProvider?.invoke()?.takeIf { it != Rect.Zero }
                    ?: anchorBoundsInRoot
                    ?: lastValidAnchorBounds,
                overlayOriginInRoot = liveOverlayOrigin,
                placement = placement,
                opening = opening,
                anchorGapPx = with(density) { anchorGapDp.toPx() },
                bottomClearancePx = with(density) { bottomClearanceDp.toPx() },
                neckAnchorCenterX = neckAnchorCenterXInRoot?.let { it - liveOverlayOrigin.x },
            )
            val resolvedTargetRect = if (!visible && targetRectRef[0] != null) targetRectRef[0]!! else targetGeo.targetRect
            val targetRectChanged = targetRectRef[0] != resolvedTargetRect
            anchorRectRef[0] = targetGeo.anchorRect
            closeAnchorRectRef[0] = closeAnchorBoundsInRoot
                ?.takeIf { it != Rect.Zero }
                ?.translate(-liveOverlayOrigin.x, -liveOverlayOrigin.y)
            targetRectRef[0] = resolvedTargetRect
            if (targetRectChanged) {
                targetRectTick.intValue = targetRectTick.intValue + 1
            }
            if (!visible) {
                driver.syncClosingAnchorInLayout(
                    anchorRect = targetGeo.anchorRect,
                    closeAnchorRect = closeAnchorRectRef[0],
                )
            }
            if (targetRectChanged && visible && !resolvedTargetRect.isEmpty) {
                currentOnTargetBoundsChanged?.invoke(resolvedTargetRect.translate(liveOverlayOrigin))
            }

            // Always sync Glasmio settled bounds inside Layout whenever targetRect resizes (e.g. armed-delete label
            // expansion) BEFORE either glass or content graphicsLayer draws, preventing stale curW/fullW horizontal squish!
            val liveSnap = if (!useSinglePassAgsl || mountChildContent || (targetRectChanged && visible)) {
                evaluateSnapshot()
            } else {
                null
            }
            val activePanelRect = if (liveSnap != null && liveSnap.hasAnchorBody && liveSnap.openProgress < 0.08f) {
                liveSnap.anchorBodyRect
            } else {
                liveSnap?.panelRect ?: resolvedTargetRect
            }
            val targetWithCascade = Rect(
                left = resolvedTargetRect.left + parentInsetPx * p,
                top = resolvedTargetRect.top - parentRisePx * p,
                right = resolvedTargetRect.right - parentInsetPx * p,
                bottom = resolvedTargetRect.bottom - parentRisePx * p,
            )
            panelLeftRef[0] = targetWithCascade.left
            panelTopRef[0] = targetWithCascade.top
            parentRectRef[0] = targetWithCascade.left
            parentRectRef[1] = targetWithCascade.top
            parentRectRef[2] = targetWithCascade.width
            parentRectRef[3] = targetWithCascade.height

            val glassPlaceable = if (useSinglePassAgsl) {
                measurables[0].measure(Constraints.fixed(overlayW, overlayH))
            } else {
                measurables[0].measure(
                    Constraints.fixed(
                        activePanelRect.width.roundToInt().coerceAtLeast(1),
                        activePanelRect.height.roundToInt().coerceAtLeast(1),
                    ),
                )
            }

            var childGlassPlaceable: Placeable? = null
            var childContentPlaceable: Placeable? = null
            var childPlaceX = 0
            var childPlaceY = 0
            if (mountChildContent) {
                val childWInt = effectiveWidthPx.coerceAtLeast(120)
                val cContent = measurables[3].measure(
                    Constraints(
                        minWidth = childWInt,
                        maxWidth = childWInt,
                        minHeight = 0,
                        maxHeight = maxMenuHeightPx,
                    ),
                )
                val compatParentFrame = PopoverParentFrameLayout(
                    startRect = targetGeo.anchorRect,
                    startW = targetGeo.anchorRect.width.coerceAtLeast(16f),
                    startH = targetGeo.anchorRect.height.coerceAtLeast(16f),
                    endW = resolvedTargetRect.width,
                    endH = resolvedTargetRect.height,
                    anchoredBottom = targetGeo.anchoredBottom,
                    baseLeft = resolvedTargetRect.left,
                    baseTop = resolvedTargetRect.top,
                    curW = activePanelRect.width,
                    curH = activePanelRect.height,
                    curLeft = activePanelRect.left,
                    curTop = activePanelRect.top,
                    curCx = activePanelRect.center.x,
                    curCy = activePanelRect.center.y,
                )
                val childFrame = computePopoverChildCascadeLayout(
                    overlayWf = overlayWf,
                    overlayHf = overlayHf,
                    marginPx = marginPx,
                    density = density,
                    childWInt = childWInt,
                    childContentHeightPx = cContent.height,
                    lastExpandedParentIndex = lastExpandedParentIndex,
                    tappedLocalBounds = rowLocalBounds("p_$lastExpandedParentIndex"),
                    parentFrame = compatParentFrame,
                    cascadeProgress = p,
                    isDirectExitingFromChild = isDirectExitingFromChild,
                    visible = visible,
                    directExitStartRect = directExitStartRectRef[0],
                )

                childCardCurHRef[0] = childFrame.curH
                childRectRef[0] = childFrame.curLeft
                childRectRef[1] = childFrame.curTop
                childRectRef[2] = childFrame.curW
                childRectRef[3] = childFrame.curH

                if (mountChildGlassPane) {
                    childGlassPlaceable = measurables[2].measure(
                        Constraints.fixed(
                            childFrame.curW.roundToInt().coerceAtLeast(1),
                            childFrame.curH.roundToInt().coerceAtLeast(1),
                        ),
                    )
                } else {
                    measurables[2].measure(Constraints.fixed(0, 0))
                }
                childContentPlaceable = cContent
                childPlaceX = (childFrame.curLeft + if (submenuShowTarget) dragPullX.value else 0f).roundToInt()
                childPlaceY = (childFrame.curTop + if (submenuShowTarget) dragPullY.value else 0f).roundToInt()
            } else {
                measurables[2].measure(Constraints.fixed(0, 0))
                measurables[3].measure(Constraints.fixed(0, 0))
                childRectRef[2] = 0f
                childRectRef[3] = 0f
            }

            val useAnchorPortal = anchorPortal != null && !keepRealAnchorInStretchFallback
            val iconPlaceable = if (useAnchorPortal) {
                measurables.getOrNull(4)?.measure(Constraints.fixed(overlayW, overlayH))
            } else {
                measurables.getOrNull(4)?.measure(Constraints())
            }

            layout(overlayW, overlayH) {
                val parentPullX = if (submenuShowTarget) 0f else dragPullX.value
                val parentPullY = if (submenuShowTarget) 0f else dragPullY.value
                val contentX = (targetWithCascade.left + parentPullX).roundToInt()
                val contentY = (targetWithCascade.top + parentPullY).roundToInt()
                if (mountChildGlassPane &&
                    visible &&
                    !isDirectExitingFromChild &&
                    p >= 0.003f &&
                    childRectRef[2] > 12f &&
                    childRectRef[3] > 12f
                ) {
                    childCutoutInParentRef[0] = (childPlaceX - contentX).toFloat()
                    childCutoutInParentRef[1] = (childPlaceY - contentY).toFloat()
                    childCutoutInParentRef[2] = childRectRef[2]
                    childCutoutInParentRef[3] = childRectRef[3]
                } else {
                    childCutoutInParentRef[2] = 0f
                    childCutoutInParentRef[3] = 0f
                }
                if (useSinglePassAgsl) {
                    glassPlaceable.placeRelative(0, 0)
                } else {
                    glassPlaceable.placeRelative(
                        (activePanelRect.left + parentPullX).roundToInt(),
                        (activePanelRect.top + parentPullY).roundToInt(),
                    )
                }
                contentPlaceable.placeRelative(contentX, contentY)
                childGlassPlaceable?.placeRelative(childPlaceX, childPlaceY)
                childContentPlaceable?.placeRelative(childPlaceX, childPlaceY)
                if (iconPlaceable != null) {
                    if (useAnchorPortal) {
                        iconPlaceable.placeRelative(0, 0)
                    } else {
                        val effectiveAnchor = (if (!visible) closeAnchorRectRef[0] else null) ?: targetGeo.anchorRect
                        iconPlaceable.placeRelative(
                            (effectiveAnchor.center.x - iconPlaceable.width * 0.5f).roundToInt(),
                            (effectiveAnchor.center.y - iconPlaceable.height * 0.5f).roundToInt(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Custom-content Liquid Glass Morphing Panel sharing `VitroPopoverOverlayHost`
 * (renders outside `rootBackdrop` via Single-Pass True-Refraction AGSL Liquid Glass with
 * `Grow` 4-spring directional throw or `Stretch` peaked liquid-neck physics).
 */
@Composable
fun VitroGlassMorphingPanel(
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    palette: AppPalette,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    width: Dp = Dp.Unspecified,
    horizontalMarginDp: Dp = 20.dp,
    bottomClearanceDp: Dp = Dp.Unspecified,
    anchorCornerDp: Dp = 22.dp,
    panelCornerDp: Dp = 28.dp,
    opening: LiquidGlassPopupOpening = LiquidGlassPopupOpening.Grow,
    anchorGapDp: Dp = 10.dp,
    neckAnchorCenterXInRoot: Float? = null,
    anchorContent: (@Composable () -> Unit)? = null,
    anchorPortal: PopoverAnchorPortal? = null,
    tintOverride: Color = Color.Unspecified,
    anchorTintOverride: Color = Color.Unspecified,
    scrimAlpha: Float = 0f,
    wrapContentWidth: Boolean = false,
    thickBlurScale: Float = 1f,
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
    closeAnchorBoundsInRoot: Rect? = null,
    content: @Composable () -> Unit,
) {
    val readingStyle = LocalReadingStyle.current
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val preBlurredLayers = LocalPreBlurredVitroLayers.current
    val host = LocalVitroPopoverHost.current
    if (host != null) {
        val token = remember { Any() }
        SideEffect {
            host.upsertPanel(
                token = token,
                visible = visible,
                anchorBoundsInRoot = anchorBoundsInRoot,
                closeAnchorBoundsInRoot = closeAnchorBoundsInRoot,
                palette = palette,
                style = readingStyle,
                onDismiss = onDismiss,
                backdrop = backdrop,
                width = width,
                horizontalMarginDp = horizontalMarginDp,
                bottomClearanceDp = bottomClearanceDp,
                anchorCornerDp = anchorCornerDp,
                panelCornerDp = panelCornerDp,
                opening = opening,
                anchorGapDp = anchorGapDp,
                neckAnchorCenterXInRoot = neckAnchorCenterXInRoot,
                anchorContent = anchorContent,
                anchorPortal = anchorPortal,
                tintOverride = tintOverride,
                anchorTintOverride = anchorTintOverride,
                scrimAlpha = scrimAlpha,
                wrapContentWidth = wrapContentWidth,
                thickBlurScale = thickBlurScale,
                onPresentingChanged = onPresentingChanged,
                onOrbVisibilityChanged = onOrbVisibilityChanged,
                preBlurredBackdrops = preBlurredBackdrops,
                preBlurredLayers = preBlurredLayers,
                content = content,
            )
        }
        DisposableEffect(host, token) {
            onDispose {
                host.removePanel(token)
            }
        }
        return
    }

    VitroGlassMorphingPanelCore(
        visible = visible,
        anchorBoundsInRoot = anchorBoundsInRoot,
        closeAnchorBoundsInRoot = closeAnchorBoundsInRoot,
        palette = palette,
        readingStyle = readingStyle,
        onDismiss = onDismiss,
        backdrop = backdrop,
        width = width,
        horizontalMarginDp = horizontalMarginDp,
        bottomClearanceDp = bottomClearanceDp,
        anchorCornerDp = anchorCornerDp,
        panelCornerDp = panelCornerDp,
        opening = opening,
        anchorGapDp = anchorGapDp,
        neckAnchorCenterXInRoot = neckAnchorCenterXInRoot,
        anchorContent = anchorContent,
        anchorPortal = anchorPortal,
        tintOverride = tintOverride,
        anchorTintOverride = anchorTintOverride,
        scrimAlpha = scrimAlpha,
        wrapContentWidth = wrapContentWidth,
        thickBlurScale = thickBlurScale,
        animateOnEnter = false,
        onPresentingChanged = onPresentingChanged,
        onOrbVisibilityChanged = onOrbVisibilityChanged,
        onSettled = null,
        content = content,
    )
}
