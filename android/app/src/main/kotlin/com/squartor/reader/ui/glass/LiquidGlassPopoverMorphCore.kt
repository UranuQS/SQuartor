package com.squartor.reader.ui.glass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.GlassEffectState
import io.github.itshedimisawi.vitro.rememberGlassEffectState
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
internal fun VitroPopoverGlassPane(
    modifier: Modifier = Modifier,
    glassShape: CornerBasedShape,
    surfaceAlphaProvider: () -> Float,
    elevationFactorProvider: () -> Float,
    boundsTProvider: () -> Float = { 1f },
    openingBloomProvider: () -> Float = { 0f },
    isMorphingBoundsState: State<Boolean>,
    isPaneHiddenState: State<Boolean>,
    isDark: Boolean,
    isFromLargeOrb: Boolean,
    alwaysRenderGlass: Boolean = false,
    usingFallback: Boolean,
    dockShadowCache: Ios27DockElevationRenderCache,
    dockRimCache: Ios27DockElevationRenderCache,
    dockLightRimBrush: Brush,
    palette: AppPalette,
    readingStyle: ReadingStyle,
    backdrop: GlassBackdrop?,
    stableTint: Color,
    saturationOverride: Float = Float.NaN,
    brightnessOverride: Float = Float.NaN,
    disableLightCenterVeil: Boolean = false,
    glassState: GlassEffectState?,
    fingerPointerProvider: () -> Offset,
    fingerPressed: Boolean,
    showFingerHighlight: Boolean = true,
) {
    val isMorphingBounds = isMorphingBoundsState.value
    val isPaneHidden = isPaneHiddenState.value
    val popoverExtraBlurDp = computePopoverThickGlassExtraBlurDp(
        blurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f),
        expandT = 1f,
    )
    Box(
        modifier = modifier
            .then(
                if (isFromLargeOrb) {
                    Modifier
                } else {
                    Modifier.graphicsLayer {
                        val a = surfaceAlphaProvider()
                        alpha = a
                        compositingStrategy = if (a in 0.004f..0.996f) {
                            CompositingStrategy.Offscreen
                        } else {
                            CompositingStrategy.Auto
                        }
                    }
                },
            )
            .drawBehind {
                val elev = elevationFactorProvider()
                val bT = boundsTProvider().coerceIn(0f, 1f)
                if (isFromLargeOrb && !alwaysRenderGlass && !usingFallback && isMorphingBounds && !isPaneHidden && size.width > 1f && size.height > 1f) {
                    dockShadowCache.updateGeometry(glassShape, size, layoutDirection, this, 0f)
                    dockShadowCache.outline?.let { drawOutline(outline = it, color = stableTint) }
                }
                val smoothShadowFade = ((bT - 0.55f) / 0.45f).coerceIn(0f, 1f)
                val effectiveShadowScale = elev * smoothShadowFade
                if (!isDark && isFromLargeOrb && effectiveShadowScale > 0.004f) {
                    drawIos27DockOuterShadows(
                        cache = dockShadowCache,
                        shape = glassShape,
                        isDark = false,
                        shadowScale = effectiveShadowScale,
                    )
                }
            }
            .ios27GlassSurface(
                shape = glassShape,
                palette = palette,
                style = readingStyle,
                variant = Ios27GlassVariant.Chrome,
                backdrop = backdrop,
                tintOverride = stableTint,
                saturationOverride = saturationOverride,
                brightnessOverride = brightnessOverride,
                isInteractive = false,
                state = glassState,
                showContrastBorder = usingFallback,
                shadowScale = 0f,
                isHidden = isPaneHidden || (isFromLargeOrb && !alwaysRenderGlass && isMorphingBounds),
                disableAcrossBlur = false,
                showFingerHighlight = showFingerHighlight,
                fingerPressedOverride = fingerPressed,
                externalFingerControlled = true,
                fingerPointerProvider = fingerPointerProvider,
                extraBlurDpOverride = popoverExtraBlurDp,
            )
            .ios27FeatheredCenterVeil(
                isLight = !isDark,
                peakAlpha = 0.08f,
                enabled = !usingFallback && !isDark && !isPaneHidden && !disableLightCenterVeil,
            )
            .drawBehind {
                if (!usingFallback && !isDark && isFromLargeOrb) {
                    drawIos27DockOpticalRim(
                        cache = dockRimCache,
                        shape = glassShape,
                        rimBrush = dockLightRimBrush,
                        rimAlpha = elevationFactorProvider(),
                    )
                }
            },
    )
}

@Composable
internal fun VitroGlassMorphingPanelCore(
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    closeAnchorBoundsInRoot: Rect? = null,
    palette: AppPalette,
    readingStyle: ReadingStyle,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop?,
    width: Dp,
    horizontalMarginDp: Dp,
    bottomClearanceDp: Dp,
    anchorCornerDp: Dp,
    panelCornerDp: Dp,
    opening: LiquidGlassPopupOpening = LiquidGlassPopupOpening.Grow,
    anchorGapDp: Dp = 10.dp,
    neckAnchorCenterXInRoot: Float? = null,
    anchorContent: (@Composable () -> Unit)? = null,
    anchorPortal: PopoverAnchorPortal? = null,
    tintOverride: Color,
    anchorTintOverride: Color = Color.Unspecified,
    scrimAlpha: Float = 0f,
    wrapContentWidth: Boolean = false,
    thickBlurScale: Float = 1f,
    animateOnEnter: Boolean,
    onPresentingChanged: ((Boolean) -> Unit)?,
    onOrbVisibilityChanged: ((Float) -> Unit)?,
    onNearRestChanged: ((Boolean) -> Unit)? = null,
    onSettled: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val popoverHost = LocalVitroPopoverHost.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnPresentingChanged by rememberUpdatedState(onPresentingChanged)
    val currentOnOrbVisibilityChanged by rememberUpdatedState(onOrbVisibilityChanged)
    val currentOnNearRestChanged by rememberUpdatedState(onNearRestChanged)

    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var lastValidAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    if (anchorBoundsInRoot != null && anchorBoundsInRoot != Rect.Zero) {
        lastValidAnchorBounds = anchorBoundsInRoot
    }

    val anchorRectRef = remember { arrayOfNulls<Rect>(1) }
    val closeAnchorRectRef = remember { arrayOfNulls<Rect>(1) }
    val targetRectRef = remember { arrayOfNulls<Rect>(1) }
    val frozenCloseTargetRectRef = remember { arrayOfNulls<Rect>(1) }
    val frozenCloseContentSizeRef = remember { arrayOfNulls<IntSize>(1) }
    val targetRectTick = remember { mutableIntStateOf(0) }
    closeAnchorRectRef[0] = closeAnchorBoundsInRoot
        ?.takeIf { it != Rect.Zero }
        ?.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
    val driverPanelCornerPx = with(density) { panelCornerDp.toPx() }
    val driver = rememberLiquidGlassPopupDriver(
        visible = visible,
        opening = opening,
        animateOnEnter = animateOnEnter,
        instant = false,
        itemCount = 1,
        anchorRectProvider = { anchorRectRef[0] },
        targetRectProvider = { targetRectRef[0] },
        closeAnchorRectProvider = { closeAnchorRectRef[0] },
        densityVal = density.density,
        panelRadiusPx = driverPanelCornerPx,
        onSettledClosedSync = {
            currentOnOrbVisibilityChanged?.invoke(1f)
            currentOnPresentingChanged?.invoke(false)
        },
    )

    var closingSettledOut by remember { mutableStateOf(false) }
    if (visible) {
        closingSettledOut = false
    }
    val arrivedAtStart = !visible && driver.isSettledClosed
    val active = !closingSettledOut

    val isStretchMode = opening == LiquidGlassPopupOpening.Stretch
    val isDetachedMode = opening == LiquidGlassPopupOpening.DetachedPop
    val isAdjacentMode = isStretchMode || isDetachedMode
    val hasBorderlessAnchor = (anchorContent != null || anchorPortal != null) && !isAdjacentMode && anchorCornerDp < 20.dp
    val preBlurredBackdropsRoot = LocalPreBlurredVitroBackdrops.current
    val agslHolder = remember(backdrop, preBlurredBackdropsRoot) {
        findPreBlurredBackdrop(backdrop, preBlurredBackdropsRoot)
    }
    val useSinglePassAgsl = agslHolder != null
    val keepRealAnchorInStretchFallback = isDetachedMode || (isStretchMode && !useSinglePassAgsl)

    fun resolveSmoothOrbVisibility(): Float = when {
        keepRealAnchorInStretchFallback -> 1f
        visible -> 0f
        !visible && driver.isSettledClosed -> 1f
        else -> 0f
    }
    fun resolveSmoothSurfaceAlpha(): Float = when {
        !visible && driver.isSettledClosed -> 0f
        isDetachedMode -> {
            @Suppress("UNUSED_EXPRESSION")
            driver.frameTickState.intValue
            driver.detachedSurfaceAlpha
        }
        hasBorderlessAnchor -> {
            @Suppress("UNUSED_EXPRESSION")
            driver.frameTickState.intValue
            driver.openProgress.coerceIn(0f, 1f)
        }
        else -> 1f
    }

    if (active) {
        SideEffect {
            if (visible) {
                currentOnPresentingChanged?.invoke(true)
                currentOnOrbVisibilityChanged?.invoke(if (keepRealAnchorInStretchFallback) 1f else 0f)
            } else if (arrivedAtStart) {
                currentOnOrbVisibilityChanged?.invoke(1f)
                currentOnPresentingChanged?.invoke(false)
            }
        }
        LaunchedEffect(visible, arrivedAtStart) {
            snapshotFlow { resolveSmoothOrbVisibility() }
                .distinctUntilChanged()
                .collect { frac ->
                    currentOnOrbVisibilityChanged?.invoke(frac)
                }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            currentOnOrbVisibilityChanged?.invoke(1f)
            currentOnPresentingChanged?.invoke(false)
        }
    }

    LaunchedEffect(visible, arrivedAtStart) {
        if (visible) {
            currentOnPresentingChanged?.invoke(true)
            currentOnOrbVisibilityChanged?.invoke(if (keepRealAnchorInStretchFallback) 1f else 0f)
        } else if (arrivedAtStart) {
            currentOnOrbVisibilityChanged?.invoke(1f)
            currentOnPresentingChanged?.invoke(false)
            closingSettledOut = true
            onSettled?.invoke()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                if (pos != overlayOriginInRoot) {
                    overlayOriginInRoot = pos
                }
            },
    ) {
        if (!active) return@Box

        BackHandler(enabled = visible) {
            currentOnDismiss()
        }

        val isLight = palette.isLight
        val isDark = !isLight
        val blurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
        val baseTintAlpha = ios27BaseTintAlpha(blurLevel, isDark)
        val usingFallback = backdrop == null
        val glassState = if (!useSinglePassAgsl && backdrop != null) rememberGlassEffectState() else null
        val dockShadowCache = remember { Ios27DockElevationRenderCache() }
        val dockRimCache = remember { Ios27DockElevationRenderCache() }
        val dockLightRimBrush = rememberDockOpticalRimBrush(isDark = false)

        val basePopoverTint = remember(usingFallback, isDark, blurLevel, baseTintAlpha) {
            resolvePopoverStableTint(
                usingFallback = usingFallback,
                isDark = isDark,
                blurLevel = blurLevel,
                baseTintAlpha = baseTintAlpha,
                tintOverride = Color.Unspecified,
            )
        }
        val extraTintWashColor = remember(usingFallback, basePopoverTint, tintOverride) {
            if (usingFallback || !tintOverride.isSpecified) {
                Color.Transparent
            } else {
                val baseEff = basePopoverTint.alpha * 0.85f
                val targetEff = tintOverride.alpha.coerceIn(0f, 0.95f)
                val washA = ((targetEff - baseEff) / (1f - baseEff).coerceAtLeast(0.1f)).coerceIn(0f, 0.92f)
                tintOverride.copy(alpha = washA)
            }
        }

        val coroutineScope = rememberCoroutineScope()
        val openGlowDriver = rememberGlasmioPressGlowDriver()
        val openGlowTapRootRef = remember { arrayOf(Offset.Unspecified) }
        var prevVisibleForOpenGlow by remember { mutableStateOf(false) }
        val dragPullX = remember { Animatable(0f) }
        val dragPullY = remember { Animatable(0f) }
        var isTouching by remember { mutableStateOf(false) }
        var localPointer by remember { mutableStateOf(Offset.Unspecified) }

        LaunchedEffect(visible) {
            if (visible && !prevVisibleForOpenGlow) {
                currentOnNearRestChanged?.invoke(false)
                openGlowTapRootRef[0] = popoverHost?.lastTriggerTapRoot ?: Offset.Unspecified
                openGlowDriver.triggerOpeningPulse(coroutineScope)
            } else if (!visible) {
                openGlowTapRootRef[0] = Offset.Unspecified
                isTouching = false
                localPointer = Offset.Unspecified
                launch { dragPullX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 520f)) }
                launch { dragPullY.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 520f)) }
            }
            prevVisibleForOpenGlow = visible
        }

        val marginPx = with(density) { horizontalMarginDp.toPx() }
        val anchorGapPx = with(density) { anchorGapDp.toPx() }
        val anchorCornerPx = with(density) { anchorCornerDp.toPx() }
        val panelCornerPx = with(density) { panelCornerDp.toPx() }
        val hasExplicitWidth = width != Dp.Unspecified
        val targetWidthPx = if (hasExplicitWidth) with(density) { width.roundToPx().coerceAtLeast(160) } else 0
        val imeBottomPx = WindowInsets.ime.getBottom(density).toFloat()
        val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
        val topSafeMarginPx = if (imeBottomPx > 0f) maxOf(marginPx, statusTopPx + marginPx * 0.5f) else marginPx
        val hasBottomClearance = bottomClearanceDp != Dp.Unspecified
        val baseBottomClearancePx = if (hasBottomClearance) with(density) { bottomClearanceDp.toPx() } else marginPx
        val bottomClearancePx = if (imeBottomPx > 0f) {
            maxOf(baseBottomClearancePx, imeBottomPx + marginPx)
        } else {
            baseBottomClearancePx
        }
        val fallbackAnchorPx = with(density) { 44.dp.toPx() }

        fun evaluateSnapshot(): LiquidPopupFrameSnapshot? {
            @Suppress("UNUSED_EXPRESSION")
            targetRectTick.intValue
            val a = (if (!visible) closeAnchorRectRef[0] else null) ?: anchorRectRef[0] ?: return null
            val t = targetRectRef[0] ?: return null
            val neckLocalX = neckAnchorCenterXInRoot?.let { it - overlayOriginInRoot.x }
            val snap = driver.evaluateSnapshot(
                anchorRect = a,
                targetRect = t,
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
                    val p = snap.panelRect
                    val aRect = snap.anchorBodyRect
                    cb(
                        snap.contentAlpha < 0.12f &&
                            p.left >= aRect.left - pad16 &&
                            p.top >= aRect.top - pad16 &&
                            p.right <= aRect.right + pad16 &&
                            p.bottom <= aRect.bottom + pad16,
                    )
                }
            }
            return snap
        }

        val dynamicGlassShape = remember(anchorCornerDp, panelCornerDp, driver) {
            RoundedCornerShape(
                corner = object : CornerSize {
                    override fun toPx(shapeSize: Size, density: Density): Float {
                        val snap = evaluateSnapshot()
                        return snap?.panelRadiusPx ?: (panelCornerDp.value * density.density)
                    }
                },
            )
        }

        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                // [0] Fullscreen outside-tap scrim catching dismiss gestures outside the panel
                val animatedScrimAlpha by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (visible) scrimAlpha.coerceIn(0f, 0.65f) else 0f,
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = if (visible) 180 else 140),
                    label = "morphPanelScrimAlpha",
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            @Suppress("UNUSED_EXPRESSION")
                            driver.frameTickState.intValue
                            val a = animatedScrimAlpha * driver.openProgress
                            if (a > 0.002f) {
                                drawRect(Color.Black.copy(alpha = a))
                            }
                        }
                        .then(
                            if (visible) {
                                Modifier.pointerInput(visible) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        down.consume()
                                        currentOnDismiss()
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                )

                // [1] Single-Pass True-Refraction AGSL Glass (API 33+) or Vitro fallback
                if (agslHolder != null) {
                    SinglePassAgslPopoverGlassLayer(
                        holder = agslHolder,
                        snapshotProvider = { evaluateSnapshot() },
                        dragPullProvider = { Offset(dragPullX.value, dragPullY.value) },
                        surfaceAlphaProvider = { resolveSmoothSurfaceAlpha() },
                        isDark = isDark,
                        blurLevel = blurLevel,
                        isDockOrbAnchor = anchorCornerDp > 25.dp,
                        isDockAnchorProvider = {
                            anchorCornerDp > 25.dp ||
                                (anchorRectRef[0]?.let { a -> targetRectRef[0]?.let { t -> t.center.y < a.center.y } } == true)
                        },
                        panelTintOverride = tintOverride,
                        anchorTintOverride = if (anchorTintOverride.isSpecified) anchorTintOverride else tintOverride,
                        thickBlurScale = thickBlurScale,
                        pointerOverlayProvider = { Offset.Unspecified },
                        pointerPressedProvider = { false },
                        reserveRectProvider = { targetRectRef[0] },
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
                    )
                } else {
                    val morphingBoundsState = remember { mutableStateOf(false) }
                    val paneHiddenState = remember(driver, visible, arrivedAtStart) {
                        derivedStateOf { resolveSmoothSurfaceAlpha() <= 0.004f }
                    }
                    VitroPopoverGlassPane(
                        modifier = Modifier.drawWithContent {
                            drawContent()
                            if (extraTintWashColor.alpha > 0.003f && size.width > 1f && size.height > 1f) {
                                val surfaceA = resolveSmoothSurfaceAlpha()
                                val raw = ((driver.openProgress - 0.08f) / 0.38f).coerceIn(0f, 1f)
                                val washAlpha = extraTintWashColor.alpha * (raw * raw * (3f - 2f * raw)) * surfaceA
                                if (washAlpha > 0.003f) {
                                    val rPx = evaluateSnapshot()?.panelRadiusPx ?: panelCornerPx
                                    drawRoundRect(
                                        color = extraTintWashColor.copy(alpha = washAlpha),
                                        cornerRadius = CornerRadius(rPx, rPx),
                                    )
                                }
                            }
                        },
                        glassShape = dynamicGlassShape,
                        surfaceAlphaProvider = { resolveSmoothSurfaceAlpha() },
                        elevationFactorProvider = { resolveSmoothSurfaceAlpha() },
                        boundsTProvider = { driver.openProgress },
                        isMorphingBoundsState = morphingBoundsState,
                        isPaneHiddenState = paneHiddenState,
                        isDark = isDark,
                        isFromLargeOrb = false,
                        usingFallback = usingFallback,
                        dockShadowCache = dockShadowCache,
                        dockRimCache = dockRimCache,
                        dockLightRimBrush = dockLightRimBrush,
                        palette = palette,
                        readingStyle = readingStyle,
                        backdrop = backdrop,
                        stableTint = basePopoverTint,
                        glassState = glassState,
                        fingerPointerProvider = { Offset.Unspecified },
                        fingerPressed = false,
                        showFingerHighlight = false,
                    )
                }

                // [2] Interactive custom panel content anchored at targetRect & clipped to live glass rect.
                // During close (`!visible`), freeze into a touchless layer and park live content offscreen
                // so rapid taps on the underlying Mini-Dock / TopBar trigger immediately interrupt & reopen!
                val panelContentOpticalCache = remember { PopoverContentOpticalEffectCache() }
                val panelLiveClipPath = remember { Path() }
                val panelCloseFreezeLayer = rememberGraphicsLayer()
                val panelCloseFreezeReady = remember { mutableStateOf(false) }
                if (visible && panelCloseFreezeReady.value) {
                    panelCloseFreezeReady.value = false
                }
                val panelCloseFreezeSizeRef = remember { arrayOf(IntSize.Zero) }
                Box(
                    modifier = Modifier
                        .drawWithContent {
                            val snap = evaluateSnapshot()
                            val t = targetRectRef[0]
                            if (snap != null && t != null) {
                                val clipL = snap.panelRect.left - t.left
                                val clipT = snap.panelRect.top - t.top
                                val clipR = snap.panelRect.right - t.left
                                val clipB = snap.panelRect.bottom - t.top
                                val radiusX = snap.panelRadiusXPx.coerceIn(0f, (snap.panelRect.width * 0.5f).coerceAtLeast(0f))
                                val radiusY = snap.panelRadiusYPx.coerceIn(0f, (snap.panelRect.height * 0.5f).coerceAtLeast(0f))
                                if (clipR > clipL + 1f && clipB > clipT + 1f) {
                                    panelLiveClipPath.rewind()
                                    panelLiveClipPath.addRoundRect(
                                        RoundRect(
                                            left = clipL,
                                            top = clipT,
                                            right = clipR,
                                            bottom = clipB,
                                            cornerRadius = CornerRadius(radiusX, radiusY),
                                        ),
                                    )
                                    if (snap.hasAnchorBody && snap.anchorBodyRect.width > 1f && snap.anchorBodyRect.height > 1f) {
                                        val aL = snap.anchorBodyRect.left - t.left
                                        val aT = snap.anchorBodyRect.top - t.top
                                        val aR = snap.anchorBodyRect.right - t.left
                                        val aB = snap.anchorBodyRect.bottom - t.top
                                        panelLiveClipPath.addRoundRect(
                                            RoundRect(
                                                left = aL,
                                                top = aT,
                                                right = aR,
                                                bottom = aB,
                                                cornerRadius = CornerRadius(
                                                    snap.anchorRadiusXPx.coerceIn(0f, (snap.anchorBodyRect.width * 0.5f).coerceAtLeast(0f)),
                                                    snap.anchorRadiusYPx.coerceIn(0f, (snap.anchorBodyRect.height * 0.5f).coerceAtLeast(0f)),
                                                ),
                                            ),
                                        )
                                    }
                                    clipPath(panelLiveClipPath) {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                            } else {
                                drawContent()
                            }
                        }
                        .graphicsLayer {
                            val snap = evaluateSnapshot()
                            val target = targetRectRef[0]
                            if (snap != null) {
                                if (snap.contentUsesLiveBoundsScale && target != null) {
                                    val localL = snap.panelRect.left - target.left
                                    val localT = snap.panelRect.top - target.top
                                    val curW = snap.panelRect.width.coerceAtLeast(1f)
                                    val curH = snap.panelRect.height.coerceAtLeast(1f)
                                    val fullW = size.width.coerceAtLeast(1f)
                                    val fullH = size.height.coerceAtLeast(1f)
                                    transformOrigin = TransformOrigin(0f, 0f)
                                    val liveScaleX = (curW / fullW) * snap.contentZoom
                                    val liveScaleY = (curH / fullH) * snap.contentZoom
                                    scaleX = liveScaleX
                                    scaleY = liveScaleY
                                    translationX = localL + curW * 0.5f * (1f - snap.contentZoom)
                                    translationY = localT + curH * 0.5f * (1f - snap.contentZoom)
                                    alpha = snap.contentAlpha
                                    renderEffect = panelContentOpticalCache.resolveEffect(
                                        blurDp = snap.contentBlurDp,
                                        densityVal = this.density,
                                        lensHeightPx = snap.morphLensHeightPx,
                                        lensAmountPx = snap.morphLensAmountPx,
                                        viewWidthPx = fullW,
                                        viewHeightPx = fullH,
                                        scaleX = liveScaleX,
                                        scaleY = liveScaleY,
                                        panelWidthPx = curW,
                                        panelHeightPx = curH,
                                        radiusXPx = snap.panelRadiusXPx,
                                        radiusYPx = snap.panelRadiusYPx,
                                        enableMeniscusLens = snap.opening == LiquidGlassPopupOpening.Grow,
                                    )
                                } else if (snap.opening == LiquidGlassPopupOpening.Grow) {
                                    transformOrigin = TransformOrigin(snap.contentOriginX, snap.contentOriginY)
                                    scaleX = snap.contentZoom
                                    scaleY = snap.contentZoom
                                    translationX = snap.contentShiftX
                                    translationY = snap.contentShiftY
                                    alpha = snap.contentAlpha
                                    renderEffect = panelContentOpticalCache.resolveEffect(
                                        blurDp = snap.contentBlurDp,
                                        densityVal = this.density,
                                        lensHeightPx = 0f,
                                        lensAmountPx = 0f,
                                        viewWidthPx = size.width,
                                        viewHeightPx = size.height,
                                        scaleX = 1f,
                                        scaleY = 1f,
                                        panelWidthPx = size.width,
                                        panelHeightPx = size.height,
                                        radiusXPx = snap.panelRadiusXPx,
                                        radiusYPx = snap.panelRadiusYPx,
                                        enableMeniscusLens = false,
                                    )
                                } else {
                                    transformOrigin = TransformOrigin(snap.contentOriginX, snap.contentOriginY)
                                    scaleX = 1f
                                    scaleY = 1f
                                    translationX = 0f
                                    translationY = (1f - snap.contentAlpha) * 6.dp.toPx()
                                    alpha = snap.contentAlpha
                                    renderEffect = null
                                }
                            }
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .drawBehind {
                                if (!visible && panelCloseFreezeReady.value && panelCloseFreezeSizeRef[0].width > 0) {
                                    drawLayer(panelCloseFreezeLayer)
                                }
                            },
                    )
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                if (!visible && panelCloseFreezeReady.value) {
                                    translationX = -100_000f
                                    alpha = 0f
                                }
                            }
                            .then(
                                if (visible) {
                                    Modifier.pointerInput(visible) {
                                        val maxPullXPx = with(density) { 14.dp.toPx() }
                                        val maxPullYPx = with(density) { 14.dp.toPx() }
                                        val dismissPullUpPx = with(density) { 54.dp.toPx() }
                                        awaitEachGesture {
                                            val firstEvent = awaitPointerEvent(PointerEventPass.Main)
                                            val down = firstEvent.changes.firstOrNull { it.pressed } ?: return@awaitEachGesture
                                            val startPos = down.position
                                            val pointerId = down.id
                                            isTouching = true
                                            localPointer = startPos
                                            var maxUpPull = 0f
                                            var draggingPanel = false

                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Main)
                                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                if (!change.pressed) {
                                                    isTouching = false
                                                    localPointer = Offset.Unspecified
                                                    if (draggingPanel && maxUpPull >= dismissPullUpPx) {
                                                        currentOnDismiss()
                                                    }
                                                    coroutineScope.launch {
                                                        dragPullX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                                    }
                                                    coroutineScope.launch {
                                                        dragPullY.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                                    }
                                                    break
                                                }
                                                localPointer = change.position
                                                if (!change.isConsumed) {
                                                    val dx = change.position.x - startPos.x
                                                    val dy = change.position.y - startPos.y
                                                    if (!draggingPanel && hypot(dx, dy) > viewConfiguration.touchSlop) {
                                                        draggingPanel = true
                                                    }
                                                    if (draggingPanel) {
                                                        change.consume()
                                                        if (-dy > maxUpPull) maxUpPull = -dy
                                                        val rx = maxPullXPx * tanh(dx * 0.24f / maxPullXPx.coerceAtLeast(1f))
                                                        val ry = maxPullYPx * tanh(dy * 0.24f / maxPullYPx.coerceAtLeast(1f))
                                                        coroutineScope.launch {
                                                            dragPullX.snapTo(rx)
                                                            dragPullY.snapTo(ry)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .drawWithContent {
                                if (!visible) {
                                    val wPx = size.width.roundToInt()
                                    val hPx = size.height.roundToInt()
                                    if (wPx > 0 && hPx > 0) {
                                        val sz = IntSize(wPx, hPx)
                                        if (!panelCloseFreezeReady.value || panelCloseFreezeSizeRef[0] != sz) {
                                            panelCloseFreezeLayer.alpha = 1f
                                            panelCloseFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                            panelCloseFreezeLayer.record(size = sz) {
                                                this@drawWithContent.drawContent()
                                            }
                                            panelCloseFreezeSizeRef[0] = sz
                                            panelCloseFreezeReady.value = true
                                        }
                                        drawLayer(panelCloseFreezeLayer)
                                        return@drawWithContent
                                    }
                                }
                                this@drawWithContent.drawContent()
                            },
                    ) {
                        content()
                    }
                }

                // [3] Reserved slot
                Box(modifier = Modifier)

                // [4] Optional anchor portal / content overlay (Glasmio sourceLobe tracking for Grow, swaying pill for Stretch)
                if (anchorPortal != null && !keepRealAnchorInStretchFallback) {
                    VitroPopoverAnchorPortalOverlay(
                        portal = anchorPortal,
                        snapshotProvider = { evaluateSnapshot() },
                        surfaceAlphaProvider = { resolveSmoothSurfaceAlpha() },
                        hasBorderlessAnchor = hasBorderlessAnchor,
                        anchorOverlayActiveProvider = { resolveSmoothOrbVisibility() < 0.5f },
                    )
                } else if (anchorContent != null && !keepRealAnchorInStretchFallback) {
                    VitroPopoverAnchorContentOverlay(
                        snapshotProvider = { evaluateSnapshot() },
                        anchorRectProvider = { (if (!visible) closeAnchorRectRef[0] else null) ?: anchorRectRef[0] },
                        surfaceAlphaProvider = { resolveSmoothSurfaceAlpha() },
                        hasBorderlessAnchor = hasBorderlessAnchor,
                        anchorOverlayActiveProvider = { resolveSmoothOrbVisibility() < 0.5f },
                        content = anchorContent,
                    )
                } else {
                    Box(modifier = Modifier)
                }
            },
        ) { measurables, constraints ->
            val overlayW = constraints.maxWidth.coerceAtLeast(1)
            val overlayH = constraints.maxHeight.coerceAtLeast(1)
            val overlayWf = overlayW.toFloat()
            val overlayHf = overlayH.toFloat()

            val scrimPlaceable = measurables[0].measure(Constraints.fixed(overlayW, overlayH))
            val startRect = resolveMorphPanelStartRect(
                rawAnchor = anchorBoundsInRoot ?: lastValidAnchorBounds,
                overlayOriginInRoot = overlayOriginInRoot,
                marginPx = marginPx,
                fallbackAnchorPx = fallbackAnchorPx,
            )

            val maxAvailWidthPx = (overlayW - (marginPx * 2f).roundToInt()).coerceAtLeast(160)
            val effectiveWidthPx = if (hasExplicitWidth) {
                targetWidthPx.coerceAtMost(maxAvailWidthPx)
            } else {
                maxAvailWidthPx
            }
            val maxPanelHeightPx = if (hasBottomClearance) {
                (overlayHf - startRect.top - bottomClearancePx).roundToInt().coerceAtLeast(180)
            } else if (isAdjacentMode && startRect.center.y >= overlayHf * 0.50f) {
                (startRect.top - anchorGapPx - marginPx).roundToInt().coerceAtLeast(160)
            } else if (imeBottomPx > 0f) {
                (overlayHf - topSafeMarginPx - bottomClearancePx).roundToInt().coerceAtLeast(120)
            } else {
                (overlayH - (marginPx * 2f).roundToInt()).coerceAtLeast(120)
            }
            val frozenCloseSize = if (!visible) frozenCloseContentSizeRef[0] else null
            val contentPlaceable = measurables[2].measure(
                if (frozenCloseSize != null) {
                    Constraints.fixed(frozenCloseSize.width, frozenCloseSize.height)
                } else if (hasBottomClearance) {
                    Constraints.fixed(effectiveWidthPx, maxPanelHeightPx)
                } else {
                    Constraints(
                        minWidth = if (wrapContentWidth) 0 else effectiveWidthPx,
                        maxWidth = effectiveWidthPx,
                        minHeight = 0,
                        maxHeight = maxPanelHeightPx,
                    )
                },
            )
            val computedTargetGeo = resolveMorphPanelTargetGeometry(
                overlayWf = overlayWf,
                overlayHf = overlayHf,
                marginPx = marginPx,
                bottomClearancePx = bottomClearancePx,
                hasExplicitWidth = hasExplicitWidth,
                hasBottomClearance = hasBottomClearance,
                startRect = startRect,
                contentWidthPx = contentPlaceable.width,
                contentHeightPx = contentPlaceable.height,
                opening = opening,
                anchorGapPx = anchorGapPx,
            )
            // Freeze the closing origin rect while `!visible` so concurrent IME soft-keyboard dismissal
            // never drags `targetRect` downward mid-flight while the panel collapses back to its orb.
            val targetGeo = if (visible) {
                frozenCloseTargetRectRef[0] = computedTargetGeo.targetRect
                frozenCloseContentSizeRef[0] = IntSize(contentPlaceable.width, contentPlaceable.height)
                computedTargetGeo
            } else {
                val frozenTarget = frozenCloseTargetRectRef[0]
                if (frozenTarget != null) {
                    computedTargetGeo.copy(targetRect = frozenTarget)
                } else {
                    computedTargetGeo
                }
            }
            val prevTarget = targetRectRef[0]
            anchorRectRef[0] = targetGeo.anchorRect
            closeAnchorRectRef[0] = closeAnchorBoundsInRoot
                ?.takeIf { it != Rect.Zero }
                ?.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
            targetRectRef[0] = targetGeo.targetRect
            if (prevTarget != targetGeo.targetRect) {
                targetRectTick.intValue = targetRectTick.intValue + 1
            }
            if (!visible) {
                driver.syncClosingAnchorInLayout(
                    anchorRect = targetGeo.anchorRect,
                    closeAnchorRect = closeAnchorRectRef[0],
                )
            }

            val fallbackSnap = if (!useSinglePassAgsl) evaluateSnapshot() else null
            val fallbackRect = if (fallbackSnap != null && fallbackSnap.hasAnchorBody && fallbackSnap.openProgress < 0.08f) {
                fallbackSnap.anchorBodyRect
            } else {
                fallbackSnap?.panelRect ?: targetGeo.targetRect
            }
            val glassPlaceable = if (useSinglePassAgsl) {
                measurables[1].measure(Constraints.fixed(overlayW, overlayH))
            } else {
                measurables[1].measure(
                    Constraints.fixed(
                        fallbackRect.width.roundToInt().coerceAtLeast(1),
                        fallbackRect.height.roundToInt().coerceAtLeast(1),
                    ),
                )
            }
            val rimPlaceable = measurables[3].measure(Constraints.fixed(0, 0))
            val useAnchorPortal = anchorPortal != null && !keepRealAnchorInStretchFallback
            val anchorPlaceable = if (useAnchorPortal) {
                measurables[4].measure(Constraints.fixed(overlayW, overlayH))
            } else if (anchorContent != null && !keepRealAnchorInStretchFallback) {
                measurables[4].measure(Constraints())
            } else {
                measurables[4].measure(Constraints.fixed(0, 0))
            }

            layout(overlayW, overlayH) {
                scrimPlaceable.placeRelative(0, 0)
                val pullX = dragPullX.value
                val pullY = dragPullY.value
                if (useSinglePassAgsl) {
                    glassPlaceable.placeRelative(0, 0)
                } else {
                    glassPlaceable.placeRelative((fallbackRect.left + pullX).roundToInt(), (fallbackRect.top + pullY).roundToInt())
                }
                contentPlaceable.placeRelative(
                    (targetGeo.targetRect.left + pullX).roundToInt(),
                    (targetGeo.targetRect.top + pullY).roundToInt(),
                )
                if (useAnchorPortal) {
                    anchorPlaceable.placeRelative(0, 0)
                } else if (anchorContent != null && !keepRealAnchorInStretchFallback) {
                    val effectiveAnchor = (if (!visible) closeAnchorRectRef[0] else null) ?: targetGeo.anchorRect
                    anchorPlaceable.placeRelative(
                        (effectiveAnchor.center.x - anchorPlaceable.width * 0.5f).roundToInt(),
                        (effectiveAnchor.center.y - anchorPlaceable.height * 0.5f).roundToInt(),
                    )
                }
                rimPlaceable.placeRelative(0, 0)
            }
        }
    }
}
