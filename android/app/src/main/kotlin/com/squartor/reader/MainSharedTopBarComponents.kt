package com.squartor.reader

import android.view.Choreographer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import kotlin.math.abs
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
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
            onStatsTarget && (statsAdaptiveChrome?.pureAllShowcaseModeState?.value == true)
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
    val powerSave = LocalPowerSaveMode.current
    // 顶栏胶囊统一采样 rootVitro（同时包含在读页书封瀑布流、书架页、统计页封面墙与设置页全出血窗景），切页零 Backdrop 重建。
    val rootVitro = LocalVitroBackdrop.current
    val chromeBackdrop: GlassBackdrop? = if (powerSave || suspended) {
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
        animationSpec = tween(durationMillis = if (barTargetShown) 180 else 110, easing = FastOutSlowInEasing),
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
        readingStyle.surfaceMaterialMode.ordinal,
        readingStyle.glassBlurLevel,
    ) {
        var h = activeChromeTabState.value
        h = 31 * h + if (isLight) 1 else 0
        h = 31 * h + palette.primary.toArgb()
        h = 31 * h + readingStyle.surfaceMaterialMode.ordinal
        h = 31 * h + (readingStyle.glassBlurLevel * 100f).roundToInt()
        h
    }

    val homeSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
    val topBarTopPxState = remember { androidx.compose.runtime.mutableFloatStateOf(-1f) }
    val topBarRootHeightPxState = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val densityForTopBar = androidx.compose.ui.platform.LocalDensity.current
    val windowHeightPxForTopBar = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toFloat()
    val frontSnapThemeKey = remember(
        isLight,
        palette.primary.toArgb(),
        readingStyle.surfaceMaterialMode.ordinal,
        readingStyle.glassBlurLevel,
    ) {
        com.squartor.reader.ui.glass.computeDualFaceTopBarThemeKey(
            isLight = isLight,
            primaryArgb = palette.primary.toArgb(),
            surfaceMaterialOrdinal = readingStyle.surfaceMaterialMode.ordinal,
            glassBlurLevel = readingStyle.glassBlurLevel,
        )
    }
    val tab0FrontTopBarLayer = rememberGraphicsLayer()
    val tab2FrontTopBarLayer = rememberGraphicsLayer()
    DisposableEffect(host, tab0FrontTopBarLayer, tab2FrontTopBarLayer) {
        host.tab0FrontTopBarSnap.layer = tab0FrontTopBarLayer
        host.tab2FrontTopBarSnap.layer = tab2FrontTopBarLayer
        onDispose {
            if (host.tab0FrontTopBarSnap.layer === tab0FrontTopBarLayer) {
                host.tab0FrontTopBarSnap.clear()
                host.tab0FrontTopBarSnap.layer = null
            }
            if (host.tab2FrontTopBarSnap.layer === tab2FrontTopBarLayer) {
                host.tab2FrontTopBarSnap.clear()
                host.tab2FrontTopBarSnap.layer = null
            }
            tab0FrontTopBarLayer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
            tab2FrontTopBarLayer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
        }
    }
    // Strictly idle-only async GPU->Bitmap bake at rest (NEVER during flip flight): converts the
    // 1080x180px Offscreen front top bar recording into an immutable flat ImageBitmap so receding
    // Front faces blit a cycle-free quad with zero live RenderNode reference back to `rootVitro`.
    LaunchedEffect(host, tab0FrontTopBarLayer, isRobolectricTopBar, powerSave) {
        if (isRobolectricTopBar || powerSave) return@LaunchedEffect
        snapshotFlow { host.tab0FrontTopBarSnap.recordSeqState.intValue }.collectLatest { seq ->
            if (seq <= 0) return@collectLatest
            kotlinx.coroutines.delay(60L)
            val curTab = activeChromeTabState.value
            val flipT = homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
            val isBack = homeSearchFlipHost?.isSearchFaceState?.value == true
            if (curTab != 0 || isBack || com.squartor.reader.ui.glass.isDualFaceBackChromeActive(flipT) || isTabPagerTransitioningState.value) {
                return@collectLatest
            }
            val snap = host.tab0FrontTopBarSnap
            val baked = runCatching { tab0FrontTopBarLayer.toImageBitmap() }.getOrNull()
            tab0FrontTopBarLayer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
            if (baked != null) {
                snap.frozenBitmap = baked
                snap.recordedThemeKey = snap.pendingBakeThemeKey
                snap.recordedContentKey = snap.pendingBakeContentKey
                snap.recordedPadPx = snap.pendingBakePadPx
                snap.recordedTopPx = snap.pendingBakeTopPx
            }
        }
    }
    LaunchedEffect(host, tab2FrontTopBarLayer, isRobolectricTopBar, powerSave) {
        if (isRobolectricTopBar || powerSave) return@LaunchedEffect
        snapshotFlow { host.tab2FrontTopBarSnap.recordSeqState.intValue }.collectLatest { seq ->
            if (seq <= 0) return@collectLatest
            kotlinx.coroutines.delay(60L)
            val curTab = activeChromeTabState.value
            val flipT = statsAdaptiveChrome?.wallFlipProgressState?.floatValue ?: 0f
            val isBack = statsAdaptiveChrome?.wallFaceState?.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            if (curTab != 2 || isBack || com.squartor.reader.ui.glass.isDualFaceBackChromeActive(flipT) || isTabPagerTransitioningState.value) {
                return@collectLatest
            }
            val snap = host.tab2FrontTopBarSnap
            val baked = runCatching { tab2FrontTopBarLayer.toImageBitmap() }.getOrNull()
            tab2FrontTopBarLayer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
            if (baked != null) {
                snap.frozenBitmap = baked
                snap.recordedThemeKey = snap.pendingBakeThemeKey
                snap.recordedContentKey = snap.pendingBakeContentKey
                snap.recordedPadPx = snap.pendingBakePadPx
                snap.recordedTopPx = snap.pendingBakeTopPx
            }
        }
    }

    fun resolveActiveDualFaceSheetTranslationYPx(): Float {
        if (powerSave || isTabPagerTransitioningState.value) return 0f
        val rootH = topBarRootHeightPxState.floatValue.takeIf { it > 1f } ?: windowHeightPxForTopBar
        if (rootH <= 1f) return 0f
        val t = when (activeChromeTabState.value) {
            0 -> homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
            2 -> statsAdaptiveChrome?.wallFlipProgressState?.floatValue ?: 0f
            else -> 0f
        }
        return com.squartor.reader.ui.glass.computeDualFaceBackSheetTranslationYPx(t, rootH)
    }

    fun resolveActiveDualFaceSheetChromeAlpha(): Float {
        if (powerSave || isTabPagerTransitioningState.value) return 1f
        val t = when (activeChromeTabState.value) {
            0 -> homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
            2 -> statsAdaptiveChrome?.wallFlipProgressState?.floatValue ?: 0f
            else -> 0f
        }
        return com.squartor.reader.ui.glass.computeDualFaceBackSheetChromeAlpha(t)
    }

    val isTopBar3DFlipState = remember(
        powerSave,
        isTabPagerTransitioningState,
        activeChromeTabState,
        homeSearchFlipHost,
        statsAdaptiveChrome,
    ) {
        derivedStateOf {
            if (powerSave || isTabPagerTransitioningState.value) {
                false
            } else {
                val t = when (activeChromeTabState.value) {
                    0 -> homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
                    2 -> statsAdaptiveChrome?.wallFlipProgressState?.floatValue ?: 0f
                    else -> 0f
                }
                t in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
            }
        }
    }
    // Under flat 2D T1 vertical Sheet Deck, SharedTopChromeBar glides vertically with the Back
    // sheet (`rotationY == 0f`) so `isRotatedProvider = { false }` lets AGSL/Vitro capsules sample
    // the live rising Back sheet directly behind them at 144Hz via `liveOffsetInvalidationProvider`.
    val topBarFlipCoordCtx = remember(activeChromeTabState, homeSearchFlipHost, statsAdaptiveChrome, powerSave, isTabPagerTransitioningState) {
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
            liveOffsetInvalidationProvider = { resolveActiveDualFaceSheetTranslationYPx() },
        )
    }

    val isTopBarFadeFrozenState = remember(isRobolectricTopBar, powerSave, isTopBar3DFlipState) {
        derivedStateOf {
            val a = barAlphaState.value
            !isRobolectricTopBar && !powerSave && !isTopBar3DFlipState.value && a > 0.005f && a < 0.995f
        }
    }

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
                val a = barAlphaState.value * resolveActiveDualFaceSheetChromeAlpha()
                val s = barScaleState.value
                val sheetTy = resolveActiveDualFaceSheetTranslationYPx()
                alpha = a
                scaleX = s
                scaleY = s
                translationY = -22.dp.toPx() * barPureShowcaseLiftState.value + sheetTy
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
                // Record settled Front-face top capsules (Tab 0 `在读` / Tab 2 `统计海报`) strictly at rest
                // so the idle LaunchedEffect bakes a cycle-free flat ImageBitmap for receding Front faces.
                if (!isRobolectricTopBar && !powerSave && !isTabPagerTransitioningState.value && barAlphaState.value >= 0.995f) {
                    val curTabNow = activeChromeTabState.value
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if (wPx > 0 && hPx > 0) {
                        val homeFlipT = homeSearchFlipHost?.flipProgressState?.floatValue
                            ?: if (homeSearchFlipHost?.isSearchFaceState?.value == true) 1f else 0f
                        val wallFlipT = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                            ?: if (statsAdaptiveChrome?.wallFaceState?.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall) 1f else 0f
                        val tab0SettledFront = curTabNow == 0 &&
                            homeSearchFlipHost?.isSearchFaceState?.value != true &&
                            !com.squartor.reader.ui.glass.isDualFaceBackChromeActive(homeFlipT)
                        val tab2SettledFront = curTabNow == 2 &&
                            statsAdaptiveChrome?.wallFaceState?.value != com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall &&
                            !com.squartor.reader.ui.glass.isDualFaceBackChromeActive(wallFlipT)
                        if (tab0SettledFront || tab2SettledFront) {
                            val snap = if (tab0SettledFront) host.tab0FrontTopBarSnap else host.tab2FrontTopBarSnap
                            val snapLayer = if (tab0SettledFront) tab0FrontTopBarLayer else tab2FrontTopBarLayer
                            var contentKey = frontSnapThemeKey
                            contentKey = 31 * contentKey + wPx
                            contentKey = 31 * contentKey + hPx
                            contentKey = 31 * contentKey + topBarTopPxState.floatValue.roundToInt()
                            if (tab0SettledFront) {
                                contentKey = 31 * contentKey + (host.tab0BadgeText?.hashCode() ?: 0)
                                contentKey = 31 * contentKey + (homeSearchFlipHost?.comicUpdatesCountState?.intValue ?: 0)
                                contentKey = 31 * contentKey + if (homeSearchFlipHost?.isSyncingState?.value == true) 1 else 0
                            } else {
                                contentKey = 31 * contentKey + host.tab2PeriodLabel.hashCode()
                                contentKey = 31 * contentKey + host.tab2DurationShort.hashCode()
                                contentKey = 31 * contentKey + if (host.tab2GroupBySeries) 1 else 0
                                contentKey = 31 * contentKey + if (host.tab2TopIsLightState.value) 1 else 0
                            }
                            if (snap.pendingBakeContentKey != contentKey ||
                                snap.pendingBakeThemeKey != frontSnapThemeKey ||
                                (snap.frozenBitmap == null && snap.recordSeqState.intValue == 0)
                            ) {
                                val padPx = 16.dp.roundToPx()
                                val padF = padPx.toFloat()
                                val paddedSize = androidx.compose.ui.unit.IntSize(wPx + padPx * 2, hPx + padPx * 2)
                                snapLayer.compositingStrategy =
                                    androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
                                snapLayer.record(size = paddedSize) {
                                    translate(left = padF, top = padF) {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                                snap.layer = snapLayer
                                snap.pendingBakeThemeKey = frontSnapThemeKey
                                snap.pendingBakeContentKey = contentKey
                                snap.pendingBakePadPx = padPx
                                snap.pendingBakeTopPx = topBarTopPxState.floatValue.takeIf { it >= 0f }
                                    ?: with(densityForTopBar) { (topInset + 10.dp).toPx() }
                                snap.recordSeqState.intValue += 1
                                translate(left = -padF, top = -padF) {
                                    drawLayer(snapLayer)
                                }
                                return@drawWithContent
                            }
                        }
                    }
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
                if (resolveActiveDualFaceSheetTranslationYPx() == 0f) {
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
                    // 左侧常驻形变标题胶囊（覆盖 在读 / 书架 / 多选 / 统计 / 系列钻取；多选退出统一由右下角 Dock `[×]` 承接）：
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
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
                            powerSave = powerSave,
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
                        powerSave = powerSave,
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
                powerSave = powerSave,
                suspended = suspended,
                fallbackBackdrop = chromeBackdrop,
            )
        }
    }

    // 分类栏与发现页翻页栏统一沉降至底部悬浮小 Dock（MainStatsMiniDockSlot），全站顶部保持极简单排双胶囊。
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
    powerSave: Boolean,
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
    LaunchedEffect(host, statsAdaptiveChrome, isLight, powerSave) {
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
            if (powerSave || isMidFlip) {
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
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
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
