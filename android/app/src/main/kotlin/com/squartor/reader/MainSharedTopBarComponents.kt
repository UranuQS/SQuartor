package com.squartor.reader

import android.view.Choreographer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshots.Snapshot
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.util.lerp
import com.squartor.reader.ui.glass.ios27GlassSurface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.onClick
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.vitroInteractiveCard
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
    val isShelfTabState = remember(activeChromeTabState) {
        derivedStateOf { activeChromeTabState.value == 1 }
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
    val fallbackTopBarTopPx = with(LocalDensity.current) { (topInset + 10.dp).toPx() }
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
    val topBarFlipCoordCtx = remember(isTopBar3DFlipState, activeChromeTabState, homeSearchFlipHost, statsAdaptiveChrome) {
        com.squartor.reader.ui.glass.DualFaceFlipCoordContext(
            isRotatedProvider = { isTopBar3DFlipState.value },
            faceKeyProvider = {
                val tab = activeChromeTabState.value
                val t = when (tab) {
                    0 -> homeSearchFlipHost?.flipProgressState?.floatValue
                        ?: if (homeSearchFlipHost?.isSearchFaceState?.value == true) 1f else 0f
                    2 -> statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                        ?: if (statsAdaptiveChrome?.wallFaceState?.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall) 1f else 0f
                    else -> 0f
                }
                (tab shl 1) or (if (t >= 0.5f) 1 else 0)
            },
            hasDualFaces = true,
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
                val y = coords.positionInRoot().y
                if (kotlin.math.abs(topBarTopPxState.floatValue - y) > 0.5f) {
                    topBarTopPxState.floatValue = y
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

@Suppress("unused")
private data class SecondaryMorphWeights(
    val tab0ComicW: Float,
    val tab1ShelfW: Float,
    val tab2AnnotW: Float,
    val dir: Float,
)

@Suppress("unused")
@Composable
private fun SharedSecondaryMorphCapsule(
    host: SharedTopChromeHost,
    activeChromeTabState: State<Int>,
    visibleState: State<Boolean>,
    suspended: Boolean,
    isHomeShelfMorph: Boolean,
    isTabPagerTransitioningState: State<Boolean>,
    transitionFromTabState: State<Int>,
    transitionToTabState: State<Int>,
    transitionProgressState: State<Float>?,
    isLight: Boolean,
    powerSave: Boolean,
    palette: AppPalette,
    readingStyle: com.squartor.reader.model.ReadingStyle,
    chromeBackdrop: GlassBackdrop?,
) {
    val homeSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
    val statsAdaptiveChrome = com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost.current
    val isolatedSecondaryBackdrop = com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop(chromeBackdrop)

    fun resolveWeights(): SecondaryMorphWeights {
        val activeTab = activeChromeTabState.value
        val transitioning = isTabPagerTransitioningState.value && transitionProgressState != null
        val fromTab = transitionFromTabState.value
        val toTab = transitionToTabState.value
        val rawP = transitionProgressState?.value?.coerceIn(0f, 1f) ?: 1f

        val tab0Base = if (transitioning) {
            when {
                fromTab == 0 && toTab == 0 -> 1f
                fromTab == 0 -> 1f - rawP
                toTab == 0 -> rawP
                else -> 0f
            }
        } else {
            if (activeTab == 0) 1f else 0f
        }
        val tab1Base = if (transitioning) {
            when {
                fromTab == 1 && toTab == 1 -> 1f
                fromTab == 1 -> 1f - rawP
                toTab == 1 -> rawP
                else -> 0f
            }
        } else {
            if (activeTab == 1) 1f else 0f
        }
        val tab2Base = if (transitioning) {
            when {
                fromTab == 2 && toTab == 2 -> 1f
                fromTab == 2 -> 1f - rawP
                toTab == 2 -> rawP
                else -> 0f
            }
        } else {
            if (activeTab == 2) 1f else 0f
        }

        val flipT = homeSearchFlipHost?.flipProgressState?.floatValue
            ?: if (homeSearchFlipHost?.isSearchFaceState?.value == true) 1f else 0f
        val comicFaceReveal = ((flipT - 0.50f) / 0.50f).coerceIn(0f, 1f)
        val comicBarAlpha = if (host.tab0ComicSecondaryBarVisible) {
            (host.tab0ComicSecondaryBarAlphaProvider?.invoke() ?: 1f).coerceIn(0f, 1f)
        } else {
            0f
        }
        val tab0ComicW = tab0Base * comicFaceReveal * comicBarAlpha
        val tab1ShelfW = tab1Base * (if (host.tab1ShelfSecondaryBarVisible) 1f else 0f)
        val annotFlipT = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
            ?: if (statsAdaptiveChrome?.wallFaceState?.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall) 1f else 0f
        val annotFaceReveal = ((annotFlipT - 0.50f) / 0.50f).coerceIn(0f, 1f)
        val tab2AnnotW = tab2Base * annotFaceReveal * (if (host.tab2AnnotSecondaryBarVisible) 1f else 0f)
        val dir = if (transitioning) {
            if (toTab >= fromTab) 1f else -1f
        } else {
            1f
        }
        return SecondaryMorphWeights(tab0ComicW, tab1ShelfW, tab2AnnotW, dir)
    }

    val shouldMountCapsule by remember(host, activeChromeTabState, isHomeShelfMorph, homeSearchFlipHost, statsAdaptiveChrome) {
        derivedStateOf {
            if (isHomeShelfMorph) {
                false
            } else {
                val (w0, w1, w2, _) = resolveWeights()
                // Pre-mount the Comic pagination capsule & Annotations category capsule at flip takeoff
                // (t > 0.0015f) while alpha stays 0f below t=0.50f, eliminating mid-flight layout/AGSL spikes!
                val flipInvolvingComic = activeChromeTabState.value == 0 &&
                    homeSearchFlipHost != null &&
                    host.tab0ComicSecondaryBarVisible &&
                    host.tab0ComicSecondaryBarContent != null &&
                    (homeSearchFlipHost.isSearchFaceState.value || homeSearchFlipHost.flipProgressState.floatValue > 0.0015f)
                val flipInvolvingAnnot = activeChromeTabState.value == 2 &&
                    statsAdaptiveChrome != null &&
                    host.tab2AnnotSecondaryBarVisible &&
                    host.tab2AnnotSecondaryBarContent != null &&
                    (statsAdaptiveChrome.wallFaceState.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall ||
                        statsAdaptiveChrome.wallFlipProgressState.floatValue > 0.0015f)
                (w0 + w1 + w2) > 0.005f || flipInvolvingComic || flipInvolvingAnnot
            }
        }
    }
    val mountTab0Layer by remember(host, activeChromeTabState, isHomeShelfMorph, homeSearchFlipHost, statsAdaptiveChrome) {
        derivedStateOf {
            if (isHomeShelfMorph || host.tab0ComicSecondaryBarContent == null) {
                false
            } else {
                val flipInvolvingComic = activeChromeTabState.value == 0 &&
                    homeSearchFlipHost != null &&
                    host.tab0ComicSecondaryBarVisible &&
                    (homeSearchFlipHost.isSearchFaceState.value || homeSearchFlipHost.flipProgressState.floatValue > 0.0015f)
                resolveWeights().tab0ComicW > 0.005f || flipInvolvingComic
            }
        }
    }
    val mountTab1Layer by remember(host, activeChromeTabState, isHomeShelfMorph, homeSearchFlipHost, statsAdaptiveChrome) {
        derivedStateOf {
            !isHomeShelfMorph && resolveWeights().tab1ShelfW > 0.005f && host.tab1ShelfSecondaryBarContent != null
        }
    }
    val mountTab2Layer by remember(host, activeChromeTabState, isHomeShelfMorph, homeSearchFlipHost, statsAdaptiveChrome) {
        derivedStateOf {
            if (isHomeShelfMorph || host.tab2AnnotSecondaryBarContent == null) {
                false
            } else {
                val flipInvolvingAnnot = activeChromeTabState.value == 2 &&
                    statsAdaptiveChrome != null &&
                    host.tab2AnnotSecondaryBarVisible &&
                    (statsAdaptiveChrome.wallFaceState.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall ||
                        statsAdaptiveChrome.wallFlipProgressState.floatValue > 0.0015f)
                resolveWeights().tab2AnnotW > 0.005f || flipInvolvingAnnot
            }
        }
    }
    val secondaryBarTopPxState = remember { androidx.compose.runtime.mutableFloatStateOf(-1f) }
    val rootHeightPxState = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val fallbackStatusTopPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        112.dp.toPx()
    }
    val isTab03DFlipState = remember(isHomeShelfMorph, isTabPagerTransitioningState, activeChromeTabState, homeSearchFlipHost) {
        derivedStateOf {
            !isHomeShelfMorph &&
                !isTabPagerTransitioningState.value &&
                activeChromeTabState.value == 0 &&
                homeSearchFlipHost != null &&
                homeSearchFlipHost.flipProgressState.floatValue in
                    com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
        }
    }
    val secondaryBarFlipCoordCtx = remember(isTab03DFlipState) {
        com.squartor.reader.ui.glass.DualFaceFlipCoordContext(
            isRotatedProvider = { isTab03DFlipState.value },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                if (shouldMountCapsule) {
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(0, 0)
                    }
                } else {
                    layout(0, 0) {}
                }
            }
            .padding(top = 12.dp, start = 16.dp, end = 16.dp)
            .height(44.dp)
            .onGloballyPositioned { coords ->
                secondaryBarFlipCoordCtx.flatTargetCoords = coords
                val y = coords.positionInRoot().y
                if (kotlin.math.abs(secondaryBarTopPxState.floatValue - y) > 0.5f) {
                    secondaryBarTopPxState.floatValue = y
                }
                val rootH = coords.findRootCoordinates().size.height.toFloat()
                if (rootH > 1f && kotlin.math.abs(rootHeightPxState.floatValue - rootH) > 0.5f) {
                    rootHeightPxState.floatValue = rootH
                }
            }
            .graphicsLayer {
                val flipT = homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
                val isTab03DFlip = isTab03DFlipState.value
                if (isTab03DFlip) {
                    val comicAlpha = if (host.tab0ComicSecondaryBarVisible) {
                        (host.tab0ComicSecondaryBarAlphaProvider?.invoke() ?: 1f).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val off0 = host.tab0ComicSecondaryBarOffsetYDpProvider?.invoke() ?: 0f
                    translationY = off0.dp.toPx()
                    val u = ((flipT - 0.16f) / 0.74f).coerceIn(0f, 1f)
                    val smoothU = u * u * (3f - 2f * u)
                    alpha = comicAlpha * smoothU
                    rotationY = 0f
                    rotationX = 0f
                    val s = lerp(0.96f, 1f, smoothU)
                    scaleX = s
                    scaleY = s
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                } else {
                    val (w0, w1, w2, _) = resolveWeights()
                    val combined = (w0 + w1 + w2).coerceIn(0f, 1f)
                    val smoothCombined = combined * combined * (3f - 2f * combined)
                    alpha = if (isHomeShelfMorph) 0f else smoothCombined
                    val s = lerp(0.955f, 1f, smoothCombined)
                    scaleX = s
                    scaleY = s
                    rotationY = 0f
                    rotationX = 0f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                    val off0 = host.tab0ComicSecondaryBarOffsetYDpProvider?.invoke() ?: 0f
                    val off1 = host.tab1ShelfSecondaryBarOffsetYDpProvider?.invoke() ?: 0f
                    val effectiveOffsetDp = if (combined > 0.001f) {
                        (off0 * w0 + off1 * w1) / combined
                    } else {
                        0f
                    }
                    translationY = effectiveOffsetDp.dp.toPx()
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                }
            },
    ) {
        // Persistent single 44dp Vitro Liquid Glass outer capsule — stays stationary during Tab 0 (Comic) <-> Tab 1 (Shelf) <-> Tab 2 (Annotations)!
        // Provide secondaryBarFlipCoordCtx so Tab 0 3D rotationY flips bypass RuntimeShader RenderEffect
        // (eliminating Android 16 HWUI's right/bottom dark charcoal clipping on the pagination capsule).
        androidx.compose.runtime.CompositionLocalProvider(
            com.squartor.reader.ui.glass.LocalDualFaceFlipCoordContext provides secondaryBarFlipCoordCtx,
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                            from = chromeBackdrop,
                            to = isolatedSecondaryBackdrop,
                        )
                    }
                    .ios27GlassSurface(
                        shape = CircleShape,
                        palette = palette,
                        style = readingStyle,
                        variant = Ios27GlassVariant.Chrome,
                        backdrop = if (powerSave) null else isolatedSecondaryBackdrop,
                        isInteractive = false,
                        showContrastBorder = false,
                        shadowScale = 1f,
                        suspendVitroBlur = powerSave || suspended || chromeBackdrop == null,
                        showFingerHighlight = false,
                    ),
            )
        }

        // Layer A: Tab 0 Comic Pagination Bar inner content (`‹ 上一页 | 第 1 页 ⌄ | 下一页 ›`)
        if (mountTab0Layer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val isTrans = isTabPagerTransitioningState.value
                        val flipT = homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
                        if (!isTrans && activeChromeTabState.value == 0 && flipT in 0.5f..0.9985f) {
                            alpha = 1f
                            translationX = 0f
                        } else {
                            val (w0, w1, w2, dir) = resolveWeights()
                            val inMorph = w0 > 0.005f && (w1 > 0.005f || w2 > 0.005f)
                            val remapped = if (inMorph) ((w0 - 0.52f) / 0.48f).coerceIn(0f, 1f) else w0
                            val smooth = remapped * remapped * (3f - 2f * remapped)
                            alpha = smooth
                            translationX = -14.dp.toPx() * dir * (1f - smooth)
                        }
                    },
            ) {
                host.tab0ComicSecondaryBarContent?.invoke(palette)
            }
        }

        // Layer B: Tab 1 Shelf Filter Capsule Track inner content (`在读 6 | 未读 62 | 全部 100`)
        if (mountTab1Layer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val (w0, w1, w2, dir) = resolveWeights()
                        val inMorph = w1 > 0.005f && (w0 > 0.005f || w2 > 0.005f)
                        val remapped = if (inMorph) ((w1 - 0.52f) / 0.48f).coerceIn(0f, 1f) else w1
                        val smooth = remapped * remapped * (3f - 2f * remapped)
                        alpha = smooth
                        val slideSign = if (w2 > w0) -1f else 1f
                        translationX = 14.dp.toPx() * slideSign * dir * (1f - smooth)
                    },
            ) {
                host.tab1ShelfSecondaryBarContent?.invoke(palette, chromeBackdrop, suspended)
            }
        }

        // Layer C: Tab 2 Annotations Wall Category Capsule Track inner content (`书签 N | 划线 N | 想法 N`)
        if (mountTab2Layer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val isTrans = isTabPagerTransitioningState.value
                        val annotFlipT = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                            ?: if (statsAdaptiveChrome?.wallFaceState?.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall) 1f else 0f
                        if (!isTrans && activeChromeTabState.value == 2) {
                            alpha = if (annotFlipT > 0.50f && host.tab2AnnotSecondaryBarVisible) 1f else 0f
                            translationX = 0f
                        } else {
                            val (w0, w1, w2, dir) = resolveWeights()
                            val inMorph = w2 > 0.005f && (w0 > 0.005f || w1 > 0.005f)
                            val remapped = if (inMorph) ((w2 - 0.52f) / 0.48f).coerceIn(0f, 1f) else w2
                            val smooth = remapped * remapped * (3f - 2f * remapped)
                            alpha = smooth
                            translationX = 14.dp.toPx() * dir * (1f - smooth)
                        }
                    },
            ) {
                host.tab2AnnotSecondaryBarContent?.invoke(palette, chromeBackdrop, suspended)
            }
        }
    }
}

@Composable
internal fun SharedTopSelectionCloseSlot(
    host: SharedTopChromeHost,
    isShelfTabState: State<Boolean>,
    visibleState: State<Boolean>,
    palette: AppPalette,
    readingStyle: com.squartor.reader.model.ReadingStyle,
    chromeBackdrop: GlassBackdrop?,
    topPillHeight: androidx.compose.ui.unit.Dp,
) {
    val showSelectionClose by remember(isShelfTabState, host) {
        derivedStateOf { isShelfTabState.value && host.tab1IsSelectionMode }
    }
    AnimatedVisibility(
        visible = showSelectionClose,
        enter = fadeIn(tween(170, easing = FastOutSlowInEasing)) + expandHorizontally(
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
            expandFrom = Alignment.Start,
        ),
        exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) + shrinkHorizontally(
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            shrinkTowards = Alignment.Start,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(topPillHeight)
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = palette,
                        style = readingStyle,
                        backdrop = chromeBackdrop,
                        disableVitroBackdrop = chromeBackdrop == null,
                        verticalOnly = false,
                        maxPullDp = 24.dp,
                        useLayoutOffset = true,
                        pressScaleTarget = 1.12f,
                        showFingerHighlight = true,
                        onClick = {
                            if (visibleState.value) {
                                host.tab1OnExitSelection?.invoke()
                            }
                        },
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "退出多选",
                    tint = palette.text,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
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
 * Immutable value-typed right-anchored capsule clip shape so Compose's ReusableGraphicsLayerScope
 * reliably invalidates RenderNode Outline on every morph frame without resizing Vitro's GlassNode FBO.
 */
internal data class RightAnchoredCapsuleShape(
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
        val left = (size.width - w).coerceAtLeast(0f)
        return Outline.Rounded(
            RoundRect(
                left = left,
                top = 0f,
                right = size.width,
                bottom = h,
                cornerRadius = CornerRadius(r, r),
            ),
        )
    }
}
