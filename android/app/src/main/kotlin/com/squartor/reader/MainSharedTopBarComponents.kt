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
import androidx.compose.ui.graphics.drawscope.clipPath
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ios27GlassSurface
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

    fun resolveActiveDualFaceFlipProgress(): Float {
        if (powerSave || isTabPagerTransitioningState.value) return 0f
        return when (activeChromeTabState.value) {
            0 -> (homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f).coerceIn(0f, 1f)
            2 -> (statsAdaptiveChrome?.wallFlipProgressState?.floatValue ?: 0f).coerceIn(0f, 1f)
            else -> 0f
        }
    }

    val isTopBar3DFlipState = remember(
        powerSave,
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
            liveOffsetInvalidationProvider = { resolveActiveDualFaceFlipProgress() },
        )
    }

    val isTopBarFadeFrozenState = remember(isRobolectricTopBar, powerSave, isTopBar3DFlipState) {
        derivedStateOf {
            val a = barAlphaState.value
            !isRobolectricTopBar && !powerSave && !isTopBar3DFlipState.value && a > 0.005f && a < 0.995f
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
    }
}

/**
 * 1:1 visual twin of settled Back-face top capsules (`发现` or `批注墙`), rendered strictly inside
 * the rising/descending Back sheet during T1 vertical Sheet Deck flight (`t in REST_LOW..REST_HIGH`).
 * Because it lives inside the Back sheet itself:
 * 1) It glides 1:1 with the new page and automatically tucks behind the floating Bottom Dock;
 * 2) Live `SharedTopChromeBar` never swaps to a bitmap snapshot at `t = 0`, eliminating all Front
 *    capsule pop/flashing while receding;
 * 3) Hands off seamlessly to live `SharedTopChromeBar` once the sheet lands (`t >= REST_HIGH`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DualFaceBackSheetTransitTopBar(
    progressState: State<Float>,
    palette: AppPalette,
    title: String,
    subtitle: String?,
    rightIcons: List<androidx.compose.ui.graphics.vector.ImageVector>,
    modifier: Modifier = Modifier,
) {
    val readingStyle = LocalReadingStyle.current
    val isLight = palette.isLight
    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTop, cutoutTop)
    val baseTextStyle = androidx.compose.material3.LocalTextStyle.current
    val dotColor = com.squartor.reader.ui.glass.ios27TopBarIndicatorDotColor(palette)
    val subInk = palette.text.copy(alpha = if (isLight) 0.84f else 0.82f)
    val dividerColor = palette.text.copy(alpha = if (isLight) 0.20f else 0.22f)
    val chevronInk = palette.text.copy(alpha = if (isLight) 0.68f else 0.72f)
    val textHalo = remember(isLight) {
        com.squartor.reader.ui.glass.glassLegibleTextShadow(isLight = isLight, subtle = true)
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
                shadow = textHalo,
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
    val isShownState = remember(progressState) {
        derivedStateOf {
            val t = progressState.value.coerceIn(0f, 1f)
            t in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
        }
    }
    if (!isShownState.value) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = topInset + 10.dp, start = 16.dp, end = 16.dp)
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Left title + subtitle pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f, fill = false)
                .height(44.dp)
                .ios27GlassSurface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    palette = palette,
                    style = readingStyle,
                    variant = com.squartor.reader.ui.glass.Ios27GlassVariant.Chrome,
                    backdrop = null,
                    isInteractive = false,
                    showContrastBorder = false,
                    shadowScale = 1f,
                    suspendVitroBlur = true,
                    showFingerHighlight = false,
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
            androidx.compose.material3.Text(
                text = title,
                color = palette.text,
                style = titleStyle,
                maxLines = 1,
                softWrap = false,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(13.dp)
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
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(modifier = Modifier.width(3.dp))
                androidx.compose.material3.Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = chevronInk,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        // Right action capsule
        if (rightIcons.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                modifier = Modifier
                    .height(44.dp)
                    .ios27GlassSurface(
                        shape = androidx.compose.foundation.shape.CircleShape,
                        palette = palette,
                        style = readingStyle,
                        variant = com.squartor.reader.ui.glass.Ios27GlassVariant.Chrome,
                        backdrop = null,
                        isInteractive = false,
                        showContrastBorder = false,
                        shadowScale = 1f,
                        suspendVitroBlur = true,
                        showFingerHighlight = false,
                    )
                    .padding(horizontal = 4.dp),
            ) {
                rightIcons.forEach { vec ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(40.dp),
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = vec,
                            contentDescription = null,
                            tint = palette.text,
                            modifier = Modifier.size(20.dp),
                        )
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
