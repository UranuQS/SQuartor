package com.squartor.reader

import com.squartor.reader.ui.icons.SquartorIcons
import android.view.Choreographer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberGlasmioPressGlowDriver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import kotlin.math.abs
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import kotlin.math.roundToInt
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop
import com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale
import io.github.itshedimisawi.vitro.GlassBackdrop

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoxScope.SharedTopChromeBar(
    host: SharedTopChromeHost,
    selectedTabState: State<Int>,
    palette: AppPalette,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    settingsSubPageOpenState: State<Boolean> = remember { mutableStateOf(false) },
    suspended: Boolean = false,
    isTabPagerTransitioningState: State<Boolean>,
    transitionFromTabState: State<Int>,
    transitionToTabState: State<Int>,
    transitionProgressState: State<Float>? = null,
) {
    // Pass all transition/tab states into derivedStateOf so 0 <-> 1 <-> 2 <-> 3 rapid switches trigger
    // ZERO SharedTopChromeBar root recompositions (neither on tap, nor transition start, nor landing).
    val statsAdaptiveChrome = com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost.current
    val statsPureShowcaseHiddenState = remember(
        selectedTabState,
        isTabPagerTransitioningState,
        transitionToTabState,
        statsAdaptiveChrome,
    ) {
        derivedStateOf {
            val sel = selectedTabState.value
            val isTrans = isTabPagerTransitioningState.value
            val toT = transitionToTabState.value
            val onStatsTarget = if (isTrans) toT == 2 else sel == 2
            onStatsTarget &&
                !host.tab2AnnotIsSelectionMode &&
                (statsAdaptiveChrome?.pureAllShowcaseModeState?.value == true)
        }
    }
    val visibleState = remember(
        selectedTabState,
        isTabPagerTransitioningState,
        transitionToTabState,
        showStatsDetailState,
        showImportPageState,
        settingsSubPageOpenState,
        suspended,
        statsPureShowcaseHiddenState,
    ) {
        derivedStateOf {
            val sel = selectedTabState.value
            val isTrans = isTabPagerTransitioningState.value
            val toT = transitionToTabState.value
            val onSettingsSub = settingsSubPageOpenState.value && (if (isTrans) toT == 3 else sel == 3)
            sel in 0..3 &&
                !onSettingsSub &&
                !statsPureShowcaseHiddenState.value &&
                !showStatsDetailState.value &&
                !showImportPageState.value &&
                !suspended
        }
    }
    val topRowSlidingState = remember { mutableStateOf(false) }
    val shouldMountBarState = remember(visibleState, selectedTabState, isTabPagerTransitioningState) {
        derivedStateOf {
            visibleState.value || selectedTabState.value in 0..3 || isTabPagerTransitioningState.value
        }
    }
    var hasEverMountedBar by remember { mutableStateOf(Snapshot.withoutReadObservation { shouldMountBarState.value }) }
    if (!hasEverMountedBar && shouldMountBarState.value) {
        hasEverMountedBar = true
    }
    if (!hasEverMountedBar) return

    val isLight = palette.isLight
    // 顶栏胶囊统一采样 rootVitro（同时包含在读页书封瀑布流、书架页、统计页封面墙与设置页全出血窗景），切页零 Backdrop 重建。
    val rootVitro = LocalVitroBackdrop.current
    val chromeBackdrop: GlassBackdrop? = if (suspended) {
        null
    } else {
        rootVitro
    }
    val readingStyle = LocalReadingStyle.current
    // 使用 statusBarsIgnoringVisibility + displayCutout，避免退出沉浸式阅读器时状态栏尚未恢复导致顶栏按钮短暂顶到屏幕最上方
    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)

    val activeChromeTabState = remember(selectedTabState) {
        derivedStateOf { selectedTabState.value.coerceIn(0, 3) }
    }

    val barTargetShown by remember(visibleState, topRowSlidingState) {
        derivedStateOf { visibleState.value || topRowSlidingState.value }
    }
    val barAlphaState = animateFloatAsState(
        targetValue = if (barTargetShown) 1f else 0f,
        animationSpec = tween(durationMillis = if (barTargetShown) 180 else 150, easing = FastOutSlowInEasing),
        label = "sharedTopChromeAlpha",
    )
    val barScaleState = animateFloatAsState(
        targetValue = if (barTargetShown) 1f else 0.94f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 520f),
        label = "sharedTopChromeScale",
    )
    val barPureShowcaseLiftState = animateFloatAsState(
        targetValue = if (statsPureShowcaseHiddenState.value) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f),
        label = "sharedTopChromePureShowcaseLift",
    )
    val isChromeDrawnState = remember(shouldMountBarState, barTargetShown) {
        derivedStateOf {
            shouldMountBarState.value && (barTargetShown || barAlphaState.value > 0.005f)
        }
    }

    val topPillHeight = 44.dp

    // 统一单 Choreographer 物理弹簧引擎：驱动页内形变（多选/系列钻取）；0 <-> 1 <-> 2 跨页切页直绑 transitionProgressState 零滞后同步！
    val springDriver = remember { TopChromeSpringDriver(activeChromeTabState.value) }
    DisposableEffect(springDriver) {
        springDriver.attach(Choreographer.getInstance())
        onDispose { springDriver.detach() }
    }

    val isRobolectricTopBar = remember { "robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true) }
    val topBarFadeFreezeLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val topBarFadeFreezeState = remember {
        object {
            var recorded = false
            var recordedKey = 0
            var recordedSize = androidx.compose.ui.unit.IntSize.Zero
        }
    }
    DisposableEffect(topBarFadeFreezeLayer) {
        onDispose {
            topBarFadeFreezeLayer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
        }
    }
    val topBarFreezeKey = remember(
        activeChromeTabState.value,
        isLight,
        palette.primary.toArgb(),
        readingStyle.glassBlurLevel,
    ) {
        var h = activeChromeTabState.value
        h = 31 * h + if (isLight) 1 else 0
        h = 31 * h + palette.primary.toArgb()
        h = 31 * h + (readingStyle.glassBlurLevel * 100f).roundToInt()
        h
    }

    val homeSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
    val topBarTopPxState = remember { androidx.compose.runtime.mutableFloatStateOf(-1f) }
    val topBarRootHeightPxState = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }

    fun resolveActiveDualFaceFlipProgress(): Float {
        val raw = when (activeChromeTabState.value) {
            0 -> (homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f).coerceIn(0f, 1f)
            2 -> (statsAdaptiveChrome?.wallFlipProgressState?.floatValue ?: 0f).coerceIn(0f, 1f)
            else -> 0f
        }
        // Allow an active dual-face sheet flight (`0.0015..0.9985`) to drive the top bar immediately
        // even while an incoming tab-slide finishes its invisible <3px settle tail (prevents Front bar
        // freeze and delayed Back capsule pop-in when opening Discover right after `1 -> 0`).
        if (isTabPagerTransitioningState.value &&
            raw !in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
        ) {
            return 0f
        }
        return raw
    }

    val isTopBar3DFlipState = remember(
        isTabPagerTransitioningState,
        activeChromeTabState,
        homeSearchFlipHost,
        statsAdaptiveChrome,
    ) {
        derivedStateOf {
            val t = resolveActiveDualFaceFlipProgress()
            t in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
        }
    }
    // Under flat 2D T1 vertical Sheet Deck, live SharedTopChromeBar stays on the receding Front
    // face (`scale 1.0 -> 0.95`, `translationY = -12dp * t`) with zero bitmap snapshot swap and
    // zero 3D rotationY; `liveOffsetInvalidationProvider` keeps AGSL/Vitro glass sampling locked
    // 1:1 to the receding Front face waterfall on every 144Hz frame!
    val topBarFlipCoordCtx = remember(activeChromeTabState, homeSearchFlipHost, statsAdaptiveChrome, isTabPagerTransitioningState) {
        com.squartor.reader.ui.glass.DualFaceFlipCoordContext(
            isRotatedProvider = { false },
            faceKeyProvider = {
                val tab = activeChromeTabState.value
                val t = when (tab) {
                    0 -> homeSearchFlipHost?.flipProgressState?.floatValue
                        ?: if (homeSearchFlipHost?.isSearchFaceState?.value == true) 1f else 0f
                    2 -> statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                        ?: if (statsAdaptiveChrome?.wallFaceState?.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall) 1f else 0f
                    else -> 0f
                }
                (tab shl 1) or (if (com.squartor.reader.ui.glass.isDualFaceBackChromeActive(t)) 1 else 0)
            },
            hasDualFaces = true,
            liveOffsetInvalidationProvider = { resolveActiveDualFaceFlipProgress() },
        )
    }

    val isTopBarFadeFrozenState = remember(isRobolectricTopBar, isTopBar3DFlipState) {
        derivedStateOf {
            val a = barAlphaState.value
            !isRobolectricTopBar && !isTopBar3DFlipState.value && a > 0.005f && a < 0.995f
        }
    }

    val risingSheetClipPath = remember { androidx.compose.ui.graphics.Path() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                val t = resolveActiveDualFaceFlipProgress()
                if (t in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH) {
                    val sheetTopY = com.squartor.reader.ui.glass.computeDualFaceRisingSheetClipTopPx(t, size.height)
                    val cornerR = com.squartor.reader.ui.glass.computeDualFaceRisingSheetCornerRadiusPx(t, density)
                    risingSheetClipPath.rewind()
                    risingSheetClipPath.addRoundRect(
                        RoundRect(
                            left = 0f,
                            top = sheetTopY,
                            right = size.width,
                            bottom = size.height + cornerR + 4f,
                            topLeftCornerRadius = CornerRadius(cornerR, cornerR),
                            topRightCornerRadius = CornerRadius(cornerR, cornerR),
                            bottomRightCornerRadius = CornerRadius.Zero,
                            bottomLeftCornerRadius = CornerRadius.Zero,
                        ),
                    )
                    clipPath(
                        path = risingSheetClipPath,
                        clipOp = androidx.compose.ui.graphics.ClipOp.Difference,
                    ) {
                        this@drawWithContent.drawContent()
                    }
                } else {
                    this@drawWithContent.drawContent()
                }
            },
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val t = resolveActiveDualFaceFlipProgress()
                if (t in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH) {
                    val s = 1f - 0.05f * t
                    scaleX = s
                    scaleY = s
                    translationY = -12.dp.toPx() * t
                    transformOrigin = TransformOrigin.Center
                } else {
                    scaleX = 1f
                    scaleY = 1f
                    translationY = 0f
                    transformOrigin = TransformOrigin.Center
                }
            },
    ) {
    Column(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                if (isChromeDrawnState.value) {
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(0, 0)
                    }
                } else {
                    layout(0, 0) {
                        placeable.placeRelative(-10000, -10000)
                    }
                }
            }
            .padding(top = topInset + 10.dp)
            .graphicsLayer {
                val a = barAlphaState.value
                val s = barScaleState.value
                alpha = a
                scaleX = s
                scaleY = s
                translationY = -22.dp.toPx() * barPureShowcaseLiftState.value
                compositingStrategy = if (isTopBarFadeFrozenState.value) {
                    androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                } else {
                    androidx.compose.ui.graphics.CompositingStrategy.Auto
                }
            }
            .drawWithContent {
                if (!isChromeDrawnState.value) {
                    if (topBarFadeFreezeState.recorded) {
                        topBarFadeFreezeState.recorded = false
                        topBarFadeFreezeLayer.compositingStrategy =
                            androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
                    }
                    return@drawWithContent
                }
                if (isTopBarFadeFrozenState.value) {
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    val padPx = 16.dp.roundToPx()
                    val paddedSize = androidx.compose.ui.unit.IntSize(wPx + padPx * 2, hPx + padPx * 2)
                    if (wPx > 0 && hPx > 0) {
                        if (!topBarFadeFreezeState.recorded ||
                            topBarFadeFreezeState.recordedKey != topBarFreezeKey ||
                            topBarFadeFreezeState.recordedSize != paddedSize
                        ) {
                            topBarFadeFreezeLayer.compositingStrategy =
                                androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
                            val padF = padPx.toFloat()
                            topBarFadeFreezeLayer.record(size = paddedSize) {
                                translate(left = padF, top = padF) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                            topBarFadeFreezeState.recorded = true
                            topBarFadeFreezeState.recordedKey = topBarFreezeKey
                            topBarFadeFreezeState.recordedSize = paddedSize
                        }
                        val padF = padPx.toFloat()
                        translate(left = -padF, top = -padF) {
                            drawLayer(topBarFadeFreezeLayer)
                        }
                        return@drawWithContent
                    }
                } else if (topBarFadeFreezeState.recorded) {
                    topBarFadeFreezeState.recorded = false
                    topBarFadeFreezeLayer.compositingStrategy =
                        androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
                }
                this@drawWithContent.drawContent()
            },
    ) {
    val tab0FrontVisibleWidthPxState = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    // Outer flat Box (strictly un-rotated!) measures flatTargetCoords + root-Y pivot so 3D rotationY
    // on the inner Box NEVER feeds projected coordinates back into pivotY or glass backdrop sampling.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(topPillHeight)
            .onGloballyPositioned { coords ->
                topBarFlipCoordCtx.flatTargetCoords = coords
                val t = resolveActiveDualFaceFlipProgress()
                if (t <= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW ||
                    t >= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
                ) {
                    val y = coords.positionInRoot().y
                    if (kotlin.math.abs(topBarTopPxState.floatValue - y) > 0.5f) {
                        topBarTopPxState.floatValue = y
                    }
                }
                val rootH = coords.findRootCoordinates().size.height.toFloat()
                if (rootH > 1f && kotlin.math.abs(topBarRootHeightPxState.floatValue - rootH) > 0.5f) {
                    topBarRootHeightPxState.floatValue = rootH
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Under flat Parallax Dissolve, the shared Liquid Glass top bar stays rock-solid
                    // in place while its left & right capsules continuously morph across faces.
                    rotationY = 0f
                    rotationX = 0f
                    scaleX = 1f
                    scaleY = 1f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
                },
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                com.squartor.reader.ui.glass.LocalDualFaceFlipCoordContext provides topBarFlipCoordCtx,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .onPlaced { coords ->
                            topBarFlipCoordCtx.faceCoords = coords
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // 左侧常驻形变标题胶囊（覆盖 在读 / 书架 / 多选 / 统计 / 系列钻取；方案 3A：单源搜索/钻取时左侧独立正圆 `[ ‹ ]` 返回钮 + 独立标题胶囊 `[ • Komiic ]`）：
                    val topBarSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
                    val showSeparateDrillBackOrb by remember(activeChromeTabState, topBarSearchFlipHost, visibleState) {
                        derivedStateOf {
                            visibleState.value &&
                                activeChromeTabState.value == 0 &&
                                topBarSearchFlipHost?.isSearchFaceState?.value == true &&
                                topBarSearchFlipHost.drillDownTitleState.value != null
                        }
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val topPillHeightPx = with(androidx.compose.ui.platform.LocalDensity.current) {
                            topPillHeight.toPx()
                        }
                        val drillBackOrbReveal by animateFloatAsState(
                            targetValue = if (showSeparateDrillBackOrb) 1f else 0f,
                            animationSpec = if (showSeparateDrillBackOrb) {
                                tween(220, easing = FastOutSlowInEasing)
                            } else {
                                tween(160, easing = FastOutSlowInEasing)
                            },
                            label = "topLeftDrillBackOrbReveal",
                        )
                        if (drillBackOrbReveal > 0.005f) {
                            val clampedReveal = drillBackOrbReveal.coerceIn(0f, 1f)
                            val drillBackGlowDriver = rememberGlasmioPressGlowDriver()
                            Box(
                                modifier = Modifier
                                    .width((topPillHeight + 8.dp) * clampedReveal)
                                    .height(topPillHeight),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .wrapContentSize(align = Alignment.CenterStart, unbounded = true)
                                        .size(topPillHeight)
                                        .graphicsLayer {
                                            val s = 0.86f + 0.14f * clampedReveal
                                            alpha = clampedReveal
                                            scaleX = s
                                            scaleY = s
                                            compositingStrategy =
                                                androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                        }
                                        .sharedTopRightCapsuleInteractive(
                                            maxPullDp = 24.dp,
                                            palette = palette,
                                            visibleWidthPxProvider = { topPillHeightPx },
                                            isDarkSurfaceProvider = { !isLight },
                                            alignRight = false,
                                            enabled = showSeparateDrillBackOrb,
                                            glowDriver = drillBackGlowDriver,
                                            onClick = { topBarSearchFlipHost?.onExitDrillDown?.invoke() },
                                        )
                                        .ios27GlassSurface(
                                            shape = CircleShape,
                                            palette = palette,
                                            style = readingStyle,
                                            variant = Ios27GlassVariant.Chrome,
                                            backdrop = chromeBackdrop,
                                            isInteractive = false,
                                            showContrastBorder = false,
                                            shadowScale = clampedReveal,
                                            suspendVitroBlur = suspended,
                                            showFingerHighlight = false,
                                            pressGlowProvider = { wPx, hPx ->
                                                drillBackGlowDriver.buildPressGlow(
                                                    density = this.density,
                                                    wPx = wPx,
                                                    hPx = hPx,
                                                    isDark = !isLight,
                                                )
                                            },
                                        ),
                                ) {
                                    Icon(
                                        imageVector = SquartorIcons.ChevronLeft,
                                        contentDescription = "返回全部结果",
                                        tint = palette.text,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                        SharedTopLeftTitlePill(
                            host = host,
                            activeChromeTabState = activeChromeTabState,
                            visibleState = visibleState,
                            suspended = suspended,
                            isTabPagerTransitioningState = isTabPagerTransitioningState,
                            transitionFromTabState = transitionFromTabState,
                            transitionToTabState = transitionToTabState,
                            transitionProgressState = transitionProgressState,
                            isLight = isLight,
                            palette = palette,
                            readingStyle = readingStyle,
                            chromeBackdrop = chromeBackdrop,
                            topPillHeight = topPillHeight,
                            springDriver = springDriver,
                            tab0FrontVisibleWidthPxState = tab0FrontVisibleWidthPxState,
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // 右侧常驻形变功能胶囊：[☀/🌙/◐] 44dp 圆球 ↔ [🔍 ≡ ⋯] 132dp 合并胶囊 ↔ [按单本/按系列 | 🖼] 统计合并胶囊
                    SharedTopRightActionCapsule(
                        host = host,
                        activeChromeTabState = activeChromeTabState,
                        visibleState = visibleState,
                        suspended = suspended,
                        isTabPagerTransitioningState = isTabPagerTransitioningState,
                        transitionFromTabState = transitionFromTabState,
                        transitionToTabState = transitionToTabState,
                        transitionProgressState = transitionProgressState,
                        isLight = isLight,
                        palette = palette,
                        readingStyle = readingStyle,
                        chromeBackdrop = chromeBackdrop,
                        topPillHeight = topPillHeight,
                        springDriver = springDriver,
                    )
                }
            }
        }
    }

    // 在读足迹卡 ↔ 书架筛选条一镜到底形变大卡片
    val homeShelfMorphState = LocalHomeShelfMorphState.current
    val isHomeShelfMorph by remember(homeShelfMorphState) {
        derivedStateOf { homeShelfMorphState?.isActiveState?.value == true }
    }
    if (homeShelfMorphState != null && isHomeShelfMorph) {
        Box(modifier = Modifier.fillMaxWidth()) {
            HomeShelfMorphTopCapsule(
                morphState = homeShelfMorphState,
                isActive = isHomeShelfMorph,
                host = host,
                palette = palette,
                readingStyle = readingStyle,
                isLight = isLight,
                suspended = suspended,
                fallbackBackdrop = chromeBackdrop,
            )
        }
    }

    // 分类栏与发现页翻页栏统一沉降至底部悬浮小 Dock（MainStatsMiniDockSlot），全站顶部保持极简单排双胶囊。
    }
    }
    }

    // Live AGSL Liquid Glass transit top capsules for the rising/descending Back sheet (`发现` / `批注墙`):
    // Rendered strictly OUTSIDE `rootBackdrop` (0 RenderNode cycle, 0 rootPreBlur pollution!) and
    // strictly BELOW the `z = 66f` floating Bottom Docks, clipped to the rising sheet's exact `32dp`
    // top arch and baked from `flipCache.back.layer`'s top 224dp band with identical blur sigma ->
    // 0.00 RGB Liquid Glass handoff parity with settled `SharedTopChromeBar` on both Light & Dark modes!
    if (isTopBar3DFlipState.value && (activeChromeTabState.value == 0 || activeChromeTabState.value == 2)) {
        val activeTab = activeChromeTabState.value
        val isTab0Transit = activeTab == 0
        val transitBrowseMode = homeSearchFlipHost?.browseModeState?.value
            ?: com.squartor.reader.ui.screens.OnlineBrowseMode.Comic
        val transitIsNovel = transitBrowseMode == com.squartor.reader.ui.screens.OnlineBrowseMode.LightNovel
        val transitTitle = if (isTab0Transit) {
            if (transitIsNovel) "轻小说" else "漫画"
        } else {
            "标注"
        }
        val transitSubtitle = if (isTab0Transit) {
            homeSearchFlipHost?.selectedSourceLabelState?.value?.ifBlank { "全部书源" } ?: "全部书源"
        } else {
            host.tab2AnnotFilterLabel.ifBlank { "全部" }
        }
        val transitBothExt = homeSearchFlipHost?.onlineComicEnabledState?.value == true &&
            homeSearchFlipHost.onlineNovelEnabledState.value == true
        val transitRightIcons: List<Pair<androidx.compose.ui.graphics.vector.ImageVector, androidx.compose.ui.graphics.Color>> = if (isTab0Transit) {
            remember(transitIsNovel, transitBothExt, palette.text) {
                buildList {
                    add(SquartorIcons.Search to palette.text)
                    if (transitBothExt) {
                        add((if (transitIsNovel) SquartorIcons.MenuBook else SquartorIcons.Extension) to palette.text)
                    }
                    add(SquartorIcons.MoreHoriz to palette.text)
                }
            }
        } else {
            remember(host.tab2AnnotationsActionItems, palette.text) {
                if (host.tab2AnnotationsActionItems.isNotEmpty()) {
                    host.tab2AnnotationsActionItems.map { it.icon to it.tint }
                } else {
                    listOf(
                        SquartorIcons.Search to palette.text,
                        SquartorIcons.MenuBook to palette.text,
                        SquartorIcons.MoreHoriz to palette.text,
                    )
                }
            }
        }
        val transitDotColor = if (isTab0Transit) {
            host.tab0AccentColor.takeIf { it != androidx.compose.ui.graphics.Color.Unspecified }
                ?: com.squartor.reader.ui.glass.ios27TopBarIndicatorDotColor(palette)
        } else {
            com.squartor.reader.ui.glass.ios27TopBarIndicatorDotColor(palette)
        }
        DualFaceBackSheetTransitTopBar(
            progressProvider = { resolveActiveDualFaceFlipProgress() },
            backFaceSnapshotLayerProvider = {
                if (isTab0Transit) homeSearchFlipHost?.backFaceSnapshotLayer else statsAdaptiveChrome?.backFaceSnapshotLayer
            },
            backFaceSnapshotRevisionProvider = {
                if (isTab0Transit) (homeSearchFlipHost?.backFaceSnapshotRevision ?: 0) else (statsAdaptiveChrome?.backFaceSnapshotRevision ?: 0)
            },
            palette = palette,
            readingStyle = readingStyle,
            topInset = topInset,
            dotColor = transitDotColor,
            title = transitTitle,
            subtitle = transitSubtitle,
            isStatsBack = !isTab0Transit,
            rightIcons = transitRightIcons,
            fallbackRootCoordsProvider = {
                topBarFlipCoordCtx.flatTargetCoords?.takeIf { it.isAttached }?.findRootCoordinates()
            },
        )
    }
}

/**
 * 1:1 live AGSL Liquid Glass twin of settled Back-face top capsules (`漫画/轻小说` or `批注墙`),
 * hosted as a sibling inside `SharedTopChromeBar` (OUTSIDE `rootBackdrop`, BELOW `z = 66f` Bottom Docks).
 * - Clipped strictly to the rising Back sheet's exact `32dp -> 0dp` rounded top arch (`ClipOp.Intersect`);
 * - Glides 1:1 with `translationY = (1 - t) * rootH`, naturally tucking behind the Bottom Docks;
 * - Bakes ONLY the top `224dp` strip from `flipCache.back.layer` once per flip at identical blur sigma
 *   and locks `backdropSampleRectProvider` to resting `(x, topInset + 10dp)` coordinates -> 0.00 RGB
 *   glass/rim/shadow/width handoff parity with live `SharedTopChromeBar` on both Open landing & Close Frame 0!
 */
@Composable
internal fun DualFaceBackSheetTransitTopBar(
    progressProvider: () -> Float,
    backFaceSnapshotLayerProvider: () -> androidx.compose.ui.graphics.layer.GraphicsLayer?,
    backFaceSnapshotRevisionProvider: () -> Int,
    palette: AppPalette,
    readingStyle: com.squartor.reader.model.ReadingStyle,
    topInset: androidx.compose.ui.unit.Dp,
    dotColor: androidx.compose.ui.graphics.Color,
    title: String,
    subtitle: String?,
    isStatsBack: Boolean,
    rightIcons: List<Pair<androidx.compose.ui.graphics.vector.ImageVector, androidx.compose.ui.graphics.Color>>,
    fallbackRootCoordsProvider: () -> androidx.compose.ui.layout.LayoutCoordinates? = { null },
    modifier: Modifier = Modifier,
) {
    val isLight = palette.isLight
    val isRobolectric = remember { com.squartor.reader.ui.glass.isRobolectricRuntime() }
    val useRealtimeBackGlass = !isRobolectric
    val backTopPreBlur = rememberSharedPreBlurredVitroBackdrop(enabled = useRealtimeBackGlass)
    val parentPreBlurredHolders = LocalPreBlurredVitroBackdrops.current
    val combinedPreBlurredHolders = remember(parentPreBlurredHolders, backTopPreBlur, useRealtimeBackGlass) {
        if (useRealtimeBackGlass && backTopPreBlur.backdrop != null) {
            parentPreBlurredHolders + backTopPreBlur
        } else {
            parentPreBlurredHolders
        }
    }
    val labPreBlurScale = com.squartor.reader.ui.glass.RenderPerfLabState.preBlurResolution.scale
    val blurDownsampleScale = resolvePreBlurDownsampleScale(
        blurLevel = readingStyle.glassBlurLevel,
        liquidPreBlurScale = labPreBlurScale,
    )
    val blurFullResDp = computeSharedPreBlurFullResDp(
        blurLevel = readingStyle.glassBlurLevel,
    )

    val density = androidx.compose.ui.platform.LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val baseTextStyle = androidx.compose.material3.LocalTextStyle.current
    val subInk = palette.text.copy(alpha = if (isLight) 0.84f else 0.82f)
    val dividerColor = palette.text.copy(alpha = if (isLight) 0.20f else 0.22f)
    val chevronInk = palette.text.copy(alpha = if (isLight) 0.68f else 0.72f)
    val textHalo = remember(useRealtimeBackGlass, isLight) {
        if (!useRealtimeBackGlass && isLight) null else com.squartor.reader.ui.glass.glassLegibleTextShadow(isLight = isLight, subtle = true)
    }
    val titleStyle = remember(baseTextStyle, textHalo) {
        baseTextStyle.merge(
            androidx.compose.ui.text.TextStyle(
                fontSize = 19.5.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                shadow = textHalo,
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
    val badgeStyle = remember(baseTextStyle, textHalo) {
        baseTextStyle.merge(
            androidx.compose.ui.text.TextStyle(
                fontSize = 12.5.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                fontFeatureSettings = "tnum",
                shadow = textHalo,
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
    val windowWidthPx = LocalWindowInfo.current.containerSize.width.toFloat()
        .takeIf { it > 0f } ?: with(density) { 390.dp.toPx() }
    val windowHeightPx = LocalWindowInfo.current.containerSize.height.toFloat()
        .takeIf { it > 1f } ?: with(density) { 800.dp.toPx() }
    val pillHeightPx = with(density) { 44.dp.toPx() }
    val horizontalPadPx = with(density) { 16.dp.toPx() }
    val topBarRestYPx = with(density) { (topInset + 10.dp).toPx() }

    // 1:1 exact width formula shared with MainTopLeftCapsule so Discover (`漫画/轻小说 | 源`) &
    // Annotations (`标注 | 全部`) have 0.00px capsule length delta on landing/takeoff!
    val measuredTransitLeft = remember(
        textMeasurer,
        density,
        titleStyle,
        badgeStyle,
        title,
        subtitle,
        isStatsBack,
        windowWidthPx,
        pillHeightPx,
    ) {
        val startPadPx = with(density) { 15.5.dp.toPx() }
        val dotClusterPx = with(density) { (7.dp + 7.5.dp).toPx() }
        val dividerClusterPx = with(density) { (8.dp + 1.dp + 8.dp).toPx() }
        val endPadChevronPx = with(density) { 11.dp.toPx() }
        val endPadPlainPx = with(density) { 15.5.dp.toPx() }

        val w0 = textMeasurer.measure("在读", style = titleStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        val w1 = textMeasurer.measure("书架", style = titleStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        val w2 = textMeasurer.measure("统计", style = titleStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        val w3 = textMeasurer.measure("设置", style = titleStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        val baseTitleSlotW = maxOf(w0, w1, w2, w3)
        val wt = textMeasurer.measure(title, style = titleStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        val resolvedTitleSlotW = maxOf(baseTitleSlotW, wt)
        val maxBadgePxCap = with(density) { 112.dp.roundToPx() }

        if (isStatsBack) {
            val maxTab2LeftW = (windowWidthPx - with(density) { (40.dp + 8.dp + 122.dp).toPx() })
                .coerceAtLeast(with(density) { 160.dp.toPx() })
            val statsChevronClusterPx = with(density) { (3.dp + 16.dp).toPx() }
            val hasSub = !subtitle.isNullOrBlank()
            val subW = if (hasSub) {
                textMeasurer.measure(subtitle, style = badgeStyle, maxLines = 1, softWrap = false).size.width.toFloat()
            } else {
                0f
            }
            val exactW = (startPadPx + dotClusterPx + baseTitleSlotW +
                (if (hasSub) dividerClusterPx + subW + statsChevronClusterPx else 0f) +
                endPadChevronPx + 2f).coerceIn(pillHeightPx, maxTab2LeftW)
            val maxSubW = (maxTab2LeftW - (startPadPx + dotClusterPx + baseTitleSlotW + dividerClusterPx + statsChevronClusterPx + endPadChevronPx))
                .coerceAtLeast(with(density) { 48.dp.toPx() })
            Triple(baseTitleSlotW, exactW, maxSubW)
        } else {
            val maxTab0SearchLeftW = (windowWidthPx - with(density) { (40.dp + 12.dp + 132.dp).toPx() })
                .coerceAtLeast(with(density) { 156.dp.toPx() })
            val chevronClusterPx = with(density) { (3.dp + 16.dp).toPx() }
            val tab0TrailPx = chevronClusterPx + endPadChevronPx
            val hasSub = !subtitle.isNullOrBlank()
            val fixedPx = startPadPx + dotClusterPx + resolvedTitleSlotW +
                (if (hasSub) dividerClusterPx + tab0TrailPx else endPadPlainPx) + 2f
            val maxSearchBadgePx = (maxTab0SearchLeftW - fixedPx)
                .roundToInt()
                .coerceIn(with(density) { 44.dp.roundToPx() }, maxBadgePxCap)
            val subW = if (hasSub) {
                textMeasurer.measure(
                    text = subtitle,
                    style = badgeStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    constraints = Constraints(maxWidth = maxSearchBadgePx),
                ).size.width.toFloat()
            } else {
                0f
            }
            val exactW = (fixedPx + subW).coerceIn(pillHeightPx, maxTab0SearchLeftW)
            Triple(resolvedTitleSlotW, exactW, maxSearchBadgePx.toFloat())
        }
    }
    val titleSlotDp = with(density) { measuredTransitLeft.first.toDp() }
    val exactLeftPillWidthPx = measuredTransitLeft.second
    val exactLeftPillWidthDp = with(density) { exactLeftPillWidthPx.toDp() }
    val maxBadgeWidthDp = with(density) { measuredTransitLeft.third.toDp() }
    val exactRightPillWidthPx = with(density) {
        if (rightIcons.isEmpty()) {
            0f
        } else {
            (rightIcons.size * 40.dp.toPx() + (rightIcons.size - 1).coerceAtLeast(0) * 2.dp.toPx() + 8.dp.toPx())
                .coerceAtLeast(pillHeightPx)
        }
    }

    val transitClipPath = remember { androidx.compose.ui.graphics.Path() }
    val hostCoordsRef = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val hostWidthPxRef = remember { floatArrayOf(windowWidthPx) }
    val leftPillSizePxRef = remember { floatArrayOf(exactLeftPillWidthPx, pillHeightPx) }
    val rightPillSizePxRef = remember { floatArrayOf(exactRightPillWidthPx, pillHeightPx) }
    val activeTransitBackdrop = if (useRealtimeBackGlass) backTopPreBlur.backdrop else null

    CompositionLocalProvider(
        LocalPreBlurredVitroBackdrops provides combinedPreBlurredHolders,
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    hostCoordsRef[0] = coords
                    hostWidthPxRef[0] = coords.size.width.toFloat()
                    if (useRealtimeBackGlass) {
                        backTopPreBlur.attachSourceCoords(coords = coords)
                    }
                }
                .drawWithContent {
                    val t = progressProvider().coerceIn(0f, 1f)
                    if (t !in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH) {
                        return@drawWithContent
                    }
                    if (useRealtimeBackGlass) {
                        val backLayer = backFaceSnapshotLayerProvider()
                        if (backLayer != null) {
                            val rev = backFaceSnapshotRevisionProvider().toLong()
                            val sig = (((if (isLight) 1L else 0L) * 31L + palette.primary.toArgb().toLong()) * 31L +
                                (if (isStatsBack) 2L else 0L)) * 31L + rev
                            val effectiveRootCoords = hostCoordsRef[0]?.takeIf { it.isAttached }
                                ?: fallbackRootCoordsProvider()?.takeIf { it.isAttached }
                            val veilColor = if (isLight) {
                                if (isStatsBack) palette.background else androidx.compose.ui.graphics.Color.White
                            } else {
                                androidx.compose.ui.graphics.Color(0xFF0C0C11)
                            }
                            val veilPeakAlpha = if (isLight) {
                                com.squartor.reader.ui.glass.VITRO_LIGHT_SCROLL_EDGE_STRENGTH
                            } else if (isStatsBack) {
                                0.72f
                            } else {
                                0.38f
                            }
                            val veilExtraDp = if (isLight) {
                                com.squartor.reader.ui.glass.VITRO_LIGHT_TOP_BAR_EXTRA_DP
                            } else if (isStatsBack) {
                                16f
                            } else {
                                36f
                            }
                            val veilTotalPx = (topInset.toPx() + veilExtraDp.dp.toPx()).coerceAtLeast(1f)
                            val veilBrush = if (isLight) {
                                val positions = com.squartor.reader.ui.glass.VITRO_LIGHT_SCROLL_EDGE_POSITIONS
                                val ease = com.squartor.reader.ui.glass.VITRO_LIGHT_TOP_SCROLL_EDGE_EASE
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    colorStops = Array(positions.size) { i ->
                                        positions[i] to veilColor.copy(alpha = veilPeakAlpha * ease[i])
                                    },
                                    startY = 0f,
                                    endY = veilTotalPx,
                                )
                            } else {
                                val positions = floatArrayOf(0.00f, 0.22f, 0.42f, 0.60f, 0.76f, 0.90f, 1.00f)
                                val weights = floatArrayOf(1.00f, 0.86f, 0.62f, 0.36f, 0.16f, 0.045f, 0.00f)
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    colorStops = Array(positions.size) { i ->
                                        positions[i] to veilColor.copy(alpha = veilPeakAlpha * weights[i])
                                    },
                                    startY = 0f,
                                    endY = veilTotalPx,
                                )
                            }
                            val resolvedTopBandPx = if (isStatsBack) 156.dp.toPx() else 224.dp.toPx()
                            // Capture full-res dimensions BEFORE entering recordBlurredBand's scaled DrawScope
                            // (inside midHalfResLayer/downsampleLayer `this.size` is downsampled, which previously
                            // clipped veilBrush to only 25–50% of the screen width and missed the right capsule!).
                            val fullResVeilW = size.width
                            val fullResVeilH = veilTotalPx.coerceAtMost(resolvedTopBandPx)
                            backTopPreBlur.bakeTopBandFromLayer(
                                drawScope = this,
                                sourceLayer = backLayer,
                                fullResBlurPx = blurFullResDp.dp.toPx(),
                                downsampleScale = blurDownsampleScale,
                                topBandPx = resolvedTopBandPx,
                                sourceCoords = effectiveRootCoords,
                                contentSignature = sig,
                                bandOverlay = {
                                    // Match MainUnifiedStatusBarEdgeVeilHost 1:1 inside backTopPreBlur across the
                                    // FULL width & height so transit top capsules and settled SharedTopChromeBar
                                    // have 0.00 RGB handoff parity on both left and right capsules!
                                    drawRect(
                                        brush = veilBrush,
                                        size = androidx.compose.ui.geometry.Size(fullResVeilW, fullResVeilH),
                                    )
                                },
                            )
                        }
                    }
                    val sheetTopY = com.squartor.reader.ui.glass.computeDualFaceRisingSheetClipTopPx(t, size.height)
                    val cornerR = com.squartor.reader.ui.glass.computeDualFaceRisingSheetCornerRadiusPx(t, this.density)
                    transitClipPath.rewind()
                    transitClipPath.addRoundRect(
                        RoundRect(
                            left = 0f,
                            top = sheetTopY,
                            right = size.width,
                            bottom = size.height,
                            topLeftCornerRadius = CornerRadius(cornerR, cornerR),
                            topRightCornerRadius = CornerRadius(cornerR, cornerR),
                            bottomRightCornerRadius = CornerRadius.Zero,
                            bottomLeftCornerRadius = CornerRadius.Zero,
                        ),
                    )
                    clipPath(
                        path = transitClipPath,
                        clipOp = androidx.compose.ui.graphics.ClipOp.Intersect,
                    ) {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val t = progressProvider().coerceIn(0f, 1f)
                        val rootH = hostCoordsRef[0]?.size?.height?.toFloat()?.takeIf { it > 1f }
                            ?: windowHeightPx
                        translationY = com.squartor.reader.ui.glass.computeDualFaceRisingSheetClipTopPx(t, rootH)
                    }
                    .padding(top = topInset + 10.dp, start = 16.dp, end = 16.dp)
                    .height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Left title + subtitle live AGSL Liquid Glass capsule (1:1 exact width parity with settled MainTopLeftCapsule)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .width(exactLeftPillWidthDp)
                        .height(44.dp)
                        .onSizeChanged { sz ->
                            leftPillSizePxRef[0] = sz.width.toFloat()
                            leftPillSizePxRef[1] = sz.height.toFloat()
                        }
                        .ios27GlassSurface(
                            shape = androidx.compose.foundation.shape.CircleShape,
                            palette = palette,
                            style = readingStyle,
                            variant = com.squartor.reader.ui.glass.Ios27GlassVariant.Chrome,
                            backdrop = activeTransitBackdrop,
                            isInteractive = false,
                            showContrastBorder = false,
                            shadowScale = 1f,
                            suspendVitroBlur = activeTransitBackdrop == null,
                            showFingerHighlight = false,
                            backdropSampleRectProvider = { _ ->
                                val w = exactLeftPillWidthPx.coerceAtLeast(pillHeightPx)
                                val h = leftPillSizePxRef[1].takeIf { it > 1f } ?: pillHeightPx
                                Rect(
                                    left = horizontalPadPx,
                                    top = topBarRestYPx,
                                    right = horizontalPadPx + w,
                                    bottom = topBarRestYPx + h,
                                )
                            },
                        )
                        .padding(start = 15.5.dp, end = 11.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .drawWithContent { drawCircle(color = dotColor) },
                    )
                    Spacer(modifier = Modifier.width(7.5.dp))
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.width(titleSlotDp),
                    ) {
                        androidx.compose.material3.Text(
                            text = title,
                            color = palette.text,
                            style = titleStyle,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(11.dp)
                                .drawWithContent { drawRect(color = dividerColor) },
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        androidx.compose.material3.Text(
                            text = subtitle,
                            color = subInk,
                            style = badgeStyle,
                            maxLines = 1,
                            softWrap = false,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .widthIn(max = maxBadgeWidthDp),
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        androidx.compose.material3.Icon(
                            imageVector = SquartorIcons.ChevronDown,
                            contentDescription = null,
                            tint = chevronInk,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                // Right action live AGSL Liquid Glass capsule
                if (rightIcons.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                        modifier = Modifier
                            .height(44.dp)
                            .onSizeChanged { sz ->
                                rightPillSizePxRef[0] = sz.width.toFloat()
                                rightPillSizePxRef[1] = sz.height.toFloat()
                            }
                            .ios27GlassSurface(
                                shape = androidx.compose.foundation.shape.CircleShape,
                                palette = palette,
                                style = readingStyle,
                                variant = com.squartor.reader.ui.glass.Ios27GlassVariant.Chrome,
                                backdrop = activeTransitBackdrop,
                                isInteractive = false,
                                showContrastBorder = false,
                                shadowScale = 1f,
                                suspendVitroBlur = activeTransitBackdrop == null,
                                showFingerHighlight = false,
                                backdropSampleRectProvider = { _ ->
                                    val w = exactRightPillWidthPx.coerceAtLeast(pillHeightPx)
                                    val h = rightPillSizePxRef[1].takeIf { it > 1f } ?: pillHeightPx
                                    val hostW = hostWidthPxRef[0].takeIf { it > 1f } ?: windowWidthPx
                                    val left = (hostW - horizontalPadPx - w).coerceAtLeast(0f)
                                    Rect(
                                        left = left,
                                        top = topBarRestYPx,
                                        right = left + w,
                                        bottom = topBarRestYPx + h,
                                    )
                                },
                            )
                            .padding(horizontal = 4.dp),
                    ) {
                        rightIcons.forEach { (vec, iconTint) ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(40.dp),
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector = vec,
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Immutable value-typed left-anchored capsule clip shape so Compose's ReusableGraphicsLayerScope
 * reliably invalidates RenderNode Outline on every morph frame without resizing Vitro's GlassNode FBO.
 */
internal data class LeftAnchoredCapsuleShape(
    val visibleWidthPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = visibleWidthPx.coerceIn(1f, size.width.coerceAtLeast(1f))
        val h = size.height.coerceAtLeast(1f)
        val r = (minOf(w, h) * 0.5f).coerceAtLeast(0.5f)
        return Outline.Rounded(
            RoundRect(
                left = 0f,
                top = 0f,
                right = w,
                bottom = h,
                cornerRadius = CornerRadius(r, r),
            ),
        )
    }
}

/**
 * Shared Tab 2 (Stats) adaptive glass tone & clean-canvas fraction driver used in lockstep
 * by both [SharedTopLeftTitlePill] and [SharedTopRightActionCapsule].
 */
@Composable
internal fun rememberTab2AdaptiveGlassFractions(
    host: SharedTopChromeHost,
    statsAdaptiveChrome: com.squartor.reader.ui.screens.StatsAdaptiveChromeHost?,
    isLight: Boolean,
): Pair<Animatable<Float, AnimationVector1D>, Animatable<Float, AnimationVector1D>> {
    val tab2LightFracAnim = remember {
        val initIsLight = Snapshot.withoutReadObservation {
            val isAnnot = statsAdaptiveChrome?.wallFaceState?.value ==
                com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            val hasPoster = statsAdaptiveChrome?.hasPosterWallContentState?.value ?: false
            if (isAnnot || !hasPoster) isLight else host.tab2TopIsLightState.value
        }
        Animatable(if (initIsLight) 1f else 0f)
    }
    val annotationsWallFracAnim = remember {
        val initClean = Snapshot.withoutReadObservation {
            val isAnnot = statsAdaptiveChrome?.wallFaceState?.value ==
                com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            val hasPoster = statsAdaptiveChrome?.hasPosterWallContentState?.value ?: false
            isAnnot || !hasPoster
        }
        Animatable(if (initClean) 1f else 0f)
    }
    LaunchedEffect(host, statsAdaptiveChrome, isLight) {
        var wasMidFlip = false
        snapshotFlow {
            val isAnnotTarget = statsAdaptiveChrome?.wallFaceState?.value ==
                com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            val flipP = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
            val isAnnot = if (flipP != null) {
                com.squartor.reader.ui.glass.isDualFaceBackChromeActive(flipP)
            } else {
                isAnnotTarget
            }
            val isMidFlip = flipP != null && (
                flipP in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH ||
                    (isAnnotTarget && !com.squartor.reader.ui.glass.isDualFaceBackChromeActive(flipP)) ||
                    (!isAnnotTarget && com.squartor.reader.ui.glass.isDualFaceBackChromeActive(flipP))
                )
            val hasPoster = statsAdaptiveChrome?.hasPosterWallContentState?.value ?: false
            val isCleanCanvas = isAnnot || !hasPoster
            val effLight = if (isCleanCanvas) isLight else host.tab2TopIsLightState.value
            Triple(effLight, isCleanCanvas, isMidFlip)
        }.collectLatest { (isLightNow, isCleanCanvasNow, isMidFlip) ->
            val targetLight = if (isLightNow) 1f else 0f
            val targetAnnot = if (isCleanCanvasNow) 1f else 0f
            val shouldSnap = isMidFlip || wasMidFlip
            wasMidFlip = isMidFlip
            if (shouldSnap) {
                tab2LightFracAnim.snapTo(targetLight)
                annotationsWallFracAnim.snapTo(targetAnnot)
            } else {
                kotlinx.coroutines.coroutineScope {
                    if (abs(tab2LightFracAnim.value - targetLight) > 0.001f) {
                        launch {
                            tab2LightFracAnim.animateTo(
                                targetValue = targetLight,
                                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                            )
                        }
                    } else {
                        tab2LightFracAnim.snapTo(targetLight)
                    }
                    if (abs(annotationsWallFracAnim.value - targetAnnot) > 0.001f) {
                        launch {
                            annotationsWallFracAnim.animateTo(
                                targetValue = targetAnnot,
                                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                            )
                        }
                    } else {
                        annotationsWallFracAnim.snapTo(targetAnnot)
                    }
                }
            }
        }
    }
    return tab2LightFracAnim to annotationsWallFracAnim
}

@androidx.compose.runtime.Immutable
internal data class Tab2CompositionInkFractions(
    val lightFrac: Float,
    val annotFrac: Float,
)

/**
 * Isolated composition-phase ink fraction helper for Tab 2 (Stats) top capsules.
 * Kept out of the large TopLeft/TopRight composables to avoid D8/ART register pressure while
 * keeping 3D wall flips 0-recomposition and smoothly syncing Empty <-> PosterWall ink to 240ms.
 */
@Composable
internal fun rememberTab2CompositionInkFractions(
    isLight: Boolean,
    isStatsBackVisualActive: Boolean,
    hasPosterWallContent: Boolean,
    tab2TopIsLight: Boolean,
): Tab2CompositionInkFractions {
    val posterContentFrac by animateFloatAsState(
        targetValue = if (hasPosterWallContent) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "tab2PosterContentFrac",
    )
    val posterInkDarkFrac = com.squartor.reader.ui.glass.resolveAdaptiveInkDarkFrac(posterContentFrac)
    val lightFrac = if (isStatsBackVisualActive) {
        if (isLight) 1f else 0f
    } else {
        androidx.compose.ui.util.lerp(
            if (isLight) 1f else 0f,
            if (tab2TopIsLight) 1f else 0f,
            posterInkDarkFrac,
        )
    }
    val annotFrac = if (isStatsBackVisualActive) 1f else (1f - posterInkDarkFrac)
    return Tab2CompositionInkFractions(lightFrac = lightFrac, annotFrac = annotFrac)
}

internal data class Tab2DrawOverlayParams(
    val lightFrac: Float,
    val photoWallOverlayWeight: Float,
)

internal fun resolveTab2DrawBehindOverlayParams(
    statsAdaptiveChrome: com.squartor.reader.ui.screens.StatsAdaptiveChromeHost?,
    host: SharedTopChromeHost,
    isLight: Boolean,
    hasPosterWallContent: Boolean,
    w2: Float,
    tab2LightFracAnimValue: Float,
    annotationsWallFracAnimValue: Float,
): Tab2DrawOverlayParams {
    val wallFlipTNow = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
    val isAnnotTargetNow = statsAdaptiveChrome?.wallFaceState?.value ==
        com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
    val wallBackActiveNow = wallFlipTNow != null && com.squartor.reader.ui.glass.isDualFaceBackChromeActive(wallFlipTNow)
    val isStatsFlipPendingOrActive = wallFlipTNow != null && (
        wallFlipTNow in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH ||
            (isAnnotTargetNow && !wallBackActiveNow) ||
            (!isAnnotTargetNow && wallBackActiveNow)
        )
    val effectiveAnnotFrac = when {
        wallBackActiveNow -> 1f
        isStatsFlipPendingOrActive -> if (hasPosterWallContent) 0f else 1f
        else -> annotationsWallFracAnimValue.coerceIn(0f, 1f)
    }
    val lf = when {
        wallBackActiveNow -> if (isLight) 1f else 0f
        isStatsFlipPendingOrActive -> if (!hasPosterWallContent) {
            if (isLight) 1f else 0f
        } else {
            if (host.tab2TopIsLightState.value) 1f else 0f
        }
        else -> tab2LightFracAnimValue.coerceIn(0f, 1f)
    }
    val photoWallOverlayWeight = resolveTab2PhotoWallOverlayWeight(
        tab2Weight = w2,
        annotationsWallFraction = effectiveAnnotFrac,
        hasPosterWallContent = hasPosterWallContent || effectiveAnnotFrac < 0.995f,
    )
    return Tab2DrawOverlayParams(lightFrac = lf, photoWallOverlayWeight = photoWallOverlayWeight)
}
