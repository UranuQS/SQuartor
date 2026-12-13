package com.squartor.reader

import android.view.Choreographer
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.util.lerp
import com.squartor.reader.ui.glass.computeLightColorWashPalette
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.washLegibleTextShadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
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
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlinx.coroutines.Job
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalAmbientFlowSeconds
import com.squartor.reader.ui.glass.LocalAppBrightnessMode
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSharedWaterfallVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.rememberIos27Glass
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.GlassBackdrop
import com.squartor.reader.ui.screens.ShelfActionPillItem
import com.squartor.reader.ui.screens.ShelfUnifiedActionPillButton
import com.squartor.reader.ui.screens.StatsGranularity

@Composable
internal fun SharedTopRightActionCapsule(
    host: SharedTopChromeHost,
    activeChromeTabState: State<Int>,
    visibleState: State<Boolean>,
    suspended: Boolean,
    isTabPagerTransitioningState: State<Boolean>,
    transitionFromTabState: State<Int>,
    transitionToTabState: State<Int>,
    transitionProgressState: State<Float>?,
    isLight: Boolean,
    powerSave: Boolean,
    palette: AppPalette,
    readingStyle: com.squartor.reader.model.ReadingStyle,
    chromeBackdrop: GlassBackdrop?,
    topPillHeight: androidx.compose.ui.unit.Dp,
    springDriver: TopChromeSpringDriver,
) {
    val shelfItems = host.tab1ActionItems
    val tab2AnnotItems = host.tab2AnnotationsActionItems
    val rightDensity = LocalDensity.current
    val capsuleScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()

    val statsAdaptiveChrome = com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost.current
    val isStatsAnnotationsWall = statsAdaptiveChrome?.wallFaceState?.value ==
        com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
    val isStatsBackVisualActive by remember(statsAdaptiveChrome, isStatsAnnotationsWall) {
        derivedStateOf {
            (statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                ?: if (isStatsAnnotationsWall) 1f else 0f) >= 0.50f
        }
    }

    val tab2LightFracAnim = remember {
        val initIsLight = Snapshot.withoutReadObservation {
            val isAnnot = statsAdaptiveChrome?.wallFaceState?.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            val hasPoster = statsAdaptiveChrome?.hasPosterWallContentState?.value ?: false
            if (isAnnot || !hasPoster) {
                isLight
            } else {
                host.tab2TopIsLightState.value
            }
        }
        Animatable(if (initIsLight) 1f else 0f)
    }
    val annotationsWallFracAnim = remember {
        val initClean = Snapshot.withoutReadObservation {
            val isAnnot = statsAdaptiveChrome?.wallFaceState?.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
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
            val isAnnot = if (flipP != null) flipP >= 0.50f else isAnnotTarget
            val isMidFlip = flipP != null && (
                flipP in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH ||
                    (isAnnotTarget && flipP < 0.50f) ||
                    (!isAnnotTarget && flipP >= 0.50f)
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
    val homeSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
    val isHomeSearchFace = homeSearchFlipHost?.isSearchFaceState?.value == true
    val anyOnlineExtensionEnabled = homeSearchFlipHost?.anyOnlineExtensionEnabled == true
    val usesGlassSurface = LocalSurfaceMaterialMode.current.usesRealtimeBackdrop && !powerSave
    val useTab0WashInk = isLight && usesGlassSurface &&
        com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
        com.squartor.reader.ui.glass.LabWaterfallMode.Off
    val hasPosterWallContent = statsAdaptiveChrome?.hasPosterWallContentState?.value ?: false
    val isStatsCleanCanvas = isStatsBackVisualActive || !hasPosterWallContent
    // Discrete target polarity in composition eliminates 144Hz full-capsule recomposition during Stats wall flip;
    // drawBehind still samples tab2LightFracAnim / annotationsWallFracAnim smoothly in GPU draw phase!
    val tab2LightFrac = when {
        !usesGlassSurface -> if (isLight) 1f else 0f
        isStatsCleanCanvas -> if (isLight) 1f else 0f
        else -> if (host.tab2TopIsLightState.value) 1f else 0f
    }
    val tab2AnnotFrac = if (isStatsCleanCanvas) 1f else 0f
    val tab0Wash = remember(palette.primary) { computeLightColorWashPalette(palette.primary) }
    val tab2PosterPrimaryInk = lerpColor(Color.White, Color(0xFF151720), tab2LightFrac)
    val tab2PosterDividerColor = lerpColor(Color.White.copy(alpha = 0.24f), Color.Black.copy(alpha = 0.14f), tab2LightFrac)
    val tab2PrimaryInk = lerpColor(tab2PosterPrimaryInk, palette.text, tab2AnnotFrac)
    val tab2DividerColor = lerpColor(tab2PosterDividerColor, palette.text.copy(alpha = if (isLight) 0.20f else 0.22f), tab2AnnotFrac)
    val statsBlurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
    val lightStatsRimBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.78f),
            0.38f to Color.Black.copy(alpha = 0.055f),
            1f to Color.Black.copy(alpha = 0.105f),
        )
    }
    val darkStatsRimBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.28f),
            0.38f to Color.White.copy(alpha = 0.09f),
            1f to Color.White.copy(alpha = 0.16f),
        )
    }

    val baseTextStyle = LocalTextStyle.current
    val statsToggleTextStyle = remember(baseTextStyle) {
        baseTextStyle.merge(
            TextStyle(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
    val tab2RightWidthDp = remember(textMeasurer, rightDensity, statsToggleTextStyle) {
        val w1 = textMeasurer.measure("按单本", style = statsToggleTextStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        val w2 = textMeasurer.measure("按系列", style = statsToggleTextStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        val labelDp = with(rightDensity) { maxOf(w1, w2).toDp() }
        // outer pad 5dp*2 + series chip (10 + 14.5 + 4 + label + 10) + divider (2+1+2) + export (34) + 2dp buffer
        (5.dp + 10.dp + 14.5.dp + 4.dp + labelDp + 10.dp + 5.dp + 34.dp + 5.dp + 2.dp)
            .coerceAtLeast(122.dp)
    }
    val tab2AnnotationsRightWidthDp = remember(tab2AnnotItems.size, topPillHeight) {
        // 1:1 mirror of Tab 1 Shelf pure-icon Liquid Glass action capsule (`[ 🔍 | ≡ | 📖 ]` = 132.dp)
        val count = if (tab2AnnotItems.isEmpty()) 3 else tab2AnnotItems.size
        if (count <= 1) topPillHeight else (count * 40 + (count - 1) * 2 + 8).dp
    }
    val bothOnlineExtensionsEnabled =
        homeSearchFlipHost?.onlineComicEnabledState?.value == true &&
            homeSearchFlipHost.onlineNovelEnabledState.value == true
    val homeSingleSearchDrillForWidth = homeSearchFlipHost?.isSingleSearchDrillDownState?.value == true
    val tab0FrontIconCount = if (anyOnlineExtensionEnabled) 3 else 2
    val tab0FrontRightWidthDp = remember(tab0FrontIconCount, topPillHeight) {
        // 1:1 mirror of Shelf's pure-icon Liquid Glass action capsule: [ 追更 | WebDAV | 昼夜 ] (132dp) / [ WebDAV | 昼夜 ] (90dp)
        (tab0FrontIconCount * 40 + (tab0FrontIconCount - 1) * 2 + 8).dp.coerceAtLeast(topPillHeight)
    }
    val tab0SearchIconCount = if (homeSingleSearchDrillForWidth || bothOnlineExtensionsEnabled) 3 else 2
    val tab0SearchRightWidthDp = remember(tab0SearchIconCount, topPillHeight) {
        // 3 icons when both comic & novel enabled or in single-source drill-down; 2 icons [ 🔍  ··· ] otherwise
        (tab0SearchIconCount * 40 + (tab0SearchIconCount - 1) * 2 + 8).dp.coerceAtLeast(topPillHeight)
    }
    val tab0SearchMaxWidthDp = remember(topPillHeight) {
        (3 * 40 + 2 * 2 + 8).dp.coerceAtLeast(topPillHeight)
    }
    val shelfExpandedWidthDp = remember(shelfItems.size, topPillHeight) {
        val count = shelfItems.size.coerceAtLeast(1)
        if (count <= 1) topPillHeight else (count * 40 + (count - 1) * 2 + 8).dp
    }
    // Dual Constant-Size Vitro Shells:
    // - Shell 1 (Wide Capsule) permanently stays at maxRightWidthDp (~134dp), zero FBO resize ever!
    // - Shell 2 (Native 44dp Orb) permanently stays at topPillHeight (44dp) with true pivot = right - 22dp
    //   and genuine 360° curved Vitro refraction, taking over cleanly over 66dp -> 44dp with zero dip!
    val maxRightWidthDp = maxOf(
        shelfExpandedWidthDp,
        tab2RightWidthDp,
        tab2AnnotationsRightWidthDp,
        tab0SearchMaxWidthDp,
        tab0FrontRightWidthDp,
        topPillHeight,
    )
    val minPillPx = with(rightDensity) { topPillHeight.toPx().coerceAtLeast(1f) }
    val shelfExpandedWidthPx = with(rightDensity) { shelfExpandedWidthDp.toPx().coerceAtLeast(minPillPx) }
    val tab0FrontRightWidthPx = with(rightDensity) { tab0FrontRightWidthDp.toPx().coerceAtLeast(minPillPx) }
    val tab0SearchRightWidthPx = with(rightDensity) { tab0SearchRightWidthDp.toPx().coerceAtLeast(minPillPx) }
    val tab0RightWidthPx = if (isHomeSearchFace) tab0SearchRightWidthPx else tab0FrontRightWidthPx
    val tab2PosterRightWidthPx = with(rightDensity) { tab2RightWidthDp.toPx().coerceAtLeast(minPillPx) }
    val tab2AnnotationsRightWidthPx = with(rightDensity) { tab2AnnotationsRightWidthDp.toPx().coerceAtLeast(minPillPx) }
    val tab2RightWidthPx = if (isStatsAnnotationsWall) tab2AnnotationsRightWidthPx else tab2PosterRightWidthPx
    val takeoverSpanPx = with(rightDensity) { 12.dp.toPx() }
    val rightFeatherSpanPx = with(rightDensity) { 14.dp.toPx() }
    val cachedLeftFeatherBrush = remember(rightFeatherSpanPx) {
        Brush.horizontalGradient(
            0f to Color.White,
            1f to Color.Transparent,
            startX = 0f,
            endX = rightFeatherSpanPx.coerceAtLeast(1f),
        )
    }

    val latestTab0WidthPx = rememberUpdatedState(tab0RightWidthPx)
    val latestShelfWidthPx = rememberUpdatedState(shelfExpandedWidthPx)
    val latestTab2WidthPx = rememberUpdatedState(tab2RightWidthPx)
    val rightTargetWidthPxState = remember(activeChromeTabState, minPillPx) {
        derivedStateOf {
            when (activeChromeTabState.value) {
                0 -> latestTab0WidthPx.value
                1 -> latestShelfWidthPx.value
                2 -> latestTab2WidthPx.value
                else -> minPillPx
            }
        }
    }

    if (Snapshot.withoutReadObservation { springDriver.rightWidthPx.value } <= 0.5f) {
        springDriver.rightWidthPx.snapTo(Snapshot.withoutReadObservation { rightTargetWidthPxState.value })
    }

    val rightLandBounceScale = remember { Animatable(1f) }
    val themeClickScale = remember { Animatable(1f) }
    var themeClickBounceJob by remember { mutableStateOf<Job?>(null) }

    // Tab 0 front WebDAV Liquid Glass PopoverMenu state & isolated backdrop (strictly non-null sibling backdrop)
    var showWebDavMenu by remember { mutableStateOf(false) }
    var webDavMenuPresenting by remember { mutableStateOf(false) }
    val webDavMenuOrbVisState = remember { mutableFloatStateOf(1f) }
    val webDavAnchorBoundsState = remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(activeChromeTabState, homeSearchFlipHost) {
        snapshotFlow {
            activeChromeTabState.value == 0 && homeSearchFlipHost?.isSearchFaceState?.value != true
        }.collectLatest { onTab0Front ->
            if (!onTab0Front && showWebDavMenu) {
                showWebDavMenu = false
            }
        }
    }

    // Popover exit land-bounce & theme click cleanup driven strictly via snapshotFlow (0 root recompositions!)
    LaunchedEffect(activeChromeTabState, visibleState, host, homeSearchFlipHost, statsAdaptiveChrome, powerSave) {
        var rightPopoverArmed = false
        var lastBounceTab = activeChromeTabState.value
        snapshotFlow {
            val tab = activeChromeTabState.value
            val vis = visibleState.value
            val isTab0FrontNow = tab == 0 && homeSearchFlipHost?.isSearchFaceState?.value != true
            val isTab0SearchNow = tab == 0 && homeSearchFlipHost?.isSearchFaceState?.value == true
            val supportsPopover = tab == 1 || tab == 2 || isTab0SearchNow || isTab0FrontNow
            val orbHidden = when {
                isTab0FrontNow -> webDavMenuOrbVisState.floatValue.coerceIn(0f, 1f) < 0.15f
                isTab0SearchNow -> (homeSearchFlipHost.rightActionMenuOrbVisState.floatValue).coerceIn(0f, 1f) < 0.15f
                tab == 1 -> (host.tab1ActionPillVisibilityProvider?.invoke() ?: if (host.tab1ActionPillHidden) 0f else 1f) < 0.15f
                tab == 2 -> {
                    val isAnnotNow = statsAdaptiveChrome?.wallFaceState?.value ==
                        com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
                    if (isAnnotNow) {
                        (host.tab2AnnotationsActionPillVisibilityProvider?.invoke()
                            ?: if (host.tab2AnnotationsActionPillHidden) 0f else 1f) < 0.15f
                    } else {
                        (host.tab2ExportVisibilityProvider?.invoke()
                            ?: if (host.tab2ExportMenuHidden) 0f else 1f) < 0.15f
                    }
                }
                else -> false
            }
            Triple(tab, vis && supportsPopover, !orbHidden)
        }.collectLatest { (tab, supportedAndVis, landed) ->
            if ((tab != 0 && tab != 3) || powerSave) {
                themeClickBounceJob?.cancel()
                themeClickBounceJob = null
                if (themeClickScale.value != 1f) {
                    themeClickScale.snapTo(1f)
                }
            }
            if (lastBounceTab != tab) {
                lastBounceTab = tab
                rightPopoverArmed = false
                rightLandBounceScale.snapTo(1f)
                return@collectLatest
            }
            if (!supportedAndVis || powerSave) {
                rightPopoverArmed = false
                rightLandBounceScale.snapTo(1f)
            } else if (landed) {
                if (rightPopoverArmed && rightLandBounceScale.value != 1f) {
                    rightLandBounceScale.snapTo(1f)
                }
                rightPopoverArmed = false
            } else {
                rightPopoverArmed = true
            }
        }
    }

    val themeOrbCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val tab0ThemeBtnCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val resolvedBrightnessMode = LocalAppBrightnessMode.current ?: readingStyle.brightnessMode
    val orbIconMode = when (resolvedBrightnessMode) {
        AppBrightnessMode.system -> SharedThemeOrbMode.System
        AppBrightnessMode.light -> SharedThemeOrbMode.Light
        AppBrightnessMode.dark -> SharedThemeOrbMode.Dark
        AppBrightnessMode.scheduled -> SharedThemeOrbMode.System
    }

    // Isolated Vitro backdrop views sharing the exact same root GraphicsLayer (0 extra FBO recording!)
    val rightWideBackdrop = com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop(chromeBackdrop)
    val rightOrbBackdrop = com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop(chromeBackdrop)
    val webDavPopoverBackdrop = com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop(chromeBackdrop)

    fun rightWidthForTab(tab: Int): Float = when (tab) {
        0 -> latestTab0WidthPx.value
        1 -> latestShelfWidthPx.value
        2 -> latestTab2WidthPx.value
        else -> minPillPx
    }

    fun isRightPagerChromeMorph(): Boolean {
        if (powerSave) return false
        val fromT = transitionFromTabState.value
        val toT = transitionToTabState.value
        return isTabPagerTransitioningState.value && fromT in 0..3 && toT in 0..3 && fromT != toT
    }

    fun isEnteringChromeFromSettings(): Boolean = false

    val latestTab0FrontWidthPx = rememberUpdatedState(tab0FrontRightWidthPx)
    val latestTab0SearchWidthPx = rememberUpdatedState(tab0SearchRightWidthPx)
    val latestTab2PosterWidthPx = rememberUpdatedState(tab2PosterRightWidthPx)
    val latestTab2AnnotWidthPx = rememberUpdatedState(tab2AnnotationsRightWidthPx)

    fun resolveRightWidthPx(): Float {
        if (isRightPagerChromeMorph()) {
            val p = (transitionProgressState?.value ?: 1f).coerceIn(0f, 1f)
            return lerp(
                rightWidthForTab(transitionFromTabState.value),
                rightWidthForTab(transitionToTabState.value),
                p,
            )
        }
        val curTab = activeChromeTabState.value
        if (!powerSave && curTab == 0) {
            val isSearchFaceNow = homeSearchFlipHost?.isSearchFaceState?.value == true
            val t = homeSearchFlipHost?.flipProgressState?.floatValue ?: if (isSearchFaceNow) 1f else 0f
            val isFlipPendingOrActive = t in 0.0015f..0.9985f ||
                (isSearchFaceNow && t < 0.5f) ||
                (!isSearchFaceNow && t >= 0.5f)
            if (isFlipPendingOrActive) {
                return if (t < 0.5f) latestTab0FrontWidthPx.value else latestTab0SearchWidthPx.value
            }
        }
        if (!powerSave && curTab == 2) {
            val isAnnotFaceNow = statsAdaptiveChrome?.wallFaceState?.value ==
                com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            val t = statsAdaptiveChrome?.wallFlipProgressState?.floatValue ?: if (isAnnotFaceNow) 1f else 0f
            val isFlipPendingOrActive = t in 0.0015f..0.9985f ||
                (isAnnotFaceNow && t < 0.5f) ||
                (!isAnnotFaceNow && t >= 0.5f)
            if (isFlipPendingOrActive) {
                return if (t < 0.5f) latestTab2PosterWidthPx.value else latestTab2AnnotWidthPx.value
            }
        }
        return springDriver.rightWidthPx.value
    }

    fun resolveRightTabWeight(tab: Int): Float {
        if (!isRightPagerChromeMorph()) {
            val spring = when (tab) {
                0 -> springDriver.rightTab0Weight
                1 -> springDriver.rightTab1Weight
                2 -> springDriver.rightTab2Weight
                else -> springDriver.rightTab3Weight
            }
            val v = spring.value.coerceIn(0f, 1f)
            // Settled failsafe: if spring is idle and not transitioning, always guarantee the active tab's icons stay visible.
            if (!spring.isActive && !isTabPagerTransitioningState.value) {
                val curTab = activeChromeTabState.value
                if (curTab == tab && v < 0.99f) return 1f
                if (curTab != tab && v > 0.01f) return 0f
            }
            return v
        }
        val toT = transitionToTabState.value
        val fromT = transitionFromTabState.value
        if (tab != toT && tab != fromT) return 0f
        val p = (transitionProgressState?.value ?: 1f).coerceIn(0f, 1f)
        return (if (tab == toT) p else 1f - p).coerceIn(0f, 1f)
    }

    // Keep springDriver silently synced on 0 <-> 1 <-> 2 slides (1:1 phase-locked to transitionProgressState -> 0 lag!)
    LaunchedEffect(springDriver, powerSave, isTabPagerTransitioningState, transitionFromTabState, transitionToTabState) {
        var lastHomeSearchFace = homeSearchFlipHost?.isSearchFaceState?.value == true
        var lastStatsAnnotFace = statsAdaptiveChrome?.wallFaceState?.value ==
            com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
        snapshotFlow { rightTargetWidthPxState.value }.collect { targetW ->
            val curTabNow = activeChromeTabState.value
            val isHomeSearchNow = homeSearchFlipHost?.isSearchFaceState?.value == true
            val isStatsAnnotNow = statsAdaptiveChrome?.wallFaceState?.value ==
                com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            val homeFlipT = homeSearchFlipHost?.flipProgressState?.floatValue ?: if (isHomeSearchNow) 1f else 0f
            val wallFlipT = statsAdaptiveChrome?.wallFlipProgressState?.floatValue ?: if (isStatsAnnotNow) 1f else 0f
            val homeFaceChanged = isHomeSearchNow != lastHomeSearchFace
            val statsFaceChanged = isStatsAnnotNow != lastStatsAnnotFace
            lastHomeSearchFace = isHomeSearchNow
            lastStatsAnnotFace = isStatsAnnotNow
            val isDualFaceFlipActive = !powerSave && !isTabPagerTransitioningState.value && (
                (curTabNow == 0 && (homeFaceChanged || homeFlipT in 0.0015f..0.9985f || (isHomeSearchNow && homeFlipT < 0.5f) || (!isHomeSearchNow && homeFlipT >= 0.5f))) ||
                    (curTabNow == 2 && (statsFaceChanged || wallFlipT in 0.0015f..0.9985f || (isStatsAnnotNow && wallFlipT < 0.5f) || (!isStatsAnnotNow && wallFlipT >= 0.5f)))
                )
            if (powerSave || isDualFaceFlipActive || isRightPagerChromeMorph() || isEnteringChromeFromSettings() || abs(springDriver.rightWidthPx.value - targetW) <= 1.0f) {
                springDriver.rightWidthPx.snapTo(targetW)
            } else {
                springDriver.rightWidthPx.animateTo(
                    newTarget = targetW,
                    stiffness = 560f,
                    dampingRatio = 1.0f,
                )
            }
        }
    }
    LaunchedEffect(activeChromeTabState, springDriver, powerSave) {
        snapshotFlow { activeChromeTabState.value }.collect { curTab ->
            val t0 = if (curTab == 0) 1f else 0f
            val t1 = if (curTab == 1) 1f else 0f
            val t2 = if (curTab == 2) 1f else 0f
            val t3 = if (curTab == 3) 1f else 0f
            if (powerSave || isRightPagerChromeMorph() || isEnteringChromeFromSettings()) {
                springDriver.rightTab0Weight.snapTo(t0)
                springDriver.rightTab1Weight.snapTo(t1)
                springDriver.rightTab2Weight.snapTo(t2)
                springDriver.rightTab3Weight.snapTo(t3)
            } else {
                springDriver.rightTab0Weight.animateTo(t0, stiffness = 560f, dampingRatio = 1.0f)
                springDriver.rightTab1Weight.animateTo(t1, stiffness = 560f, dampingRatio = 1.0f)
                springDriver.rightTab2Weight.animateTo(t2, stiffness = 560f, dampingRatio = 1.0f)
                springDriver.rightTab3Weight.animateTo(t3, stiffness = 560f, dampingRatio = 1.0f)
            }
        }
    }

    fun publishRightAnchorsIfReady() {
        val coords = themeOrbCoords[0]?.takeIf { it.isAttached } ?: return
        val targetW = rightTargetWidthPxState.value
        if (isTabPagerTransitioningState.value || abs(springDriver.rightWidthPx.value - targetW) > 1.5f) return
        val curTab = activeChromeTabState.value
        if (curTab == 0) {
            val raw = coords.boundsInRoot()
            val exactW = targetW.coerceAtMost(raw.width)
            val exactRect = Rect(raw.right - exactW, raw.top, raw.right, raw.bottom)
            if (homeSearchFlipHost?.isSearchFaceState?.value == true) {
                homeSearchFlipHost.modeAnchorBoundsState.value = exactRect
                homeSearchFlipHost.moreAnchorBoundsState.value = exactRect
            } else {
                webDavAnchorBoundsState.value = exactRect
            }
        }
        if (curTab == 1) {
            val raw = coords.boundsInRoot()
            val exactW = targetW.coerceAtMost(raw.width)
            host.tab1OnActionAnchorBounds?.invoke(
                Rect(raw.right - exactW, raw.top, raw.right, raw.bottom),
            )
            host.tab1OnActionPillPlaced?.invoke(coords)
        }
        if (curTab == 2) {
            val isAnnotNow = statsAdaptiveChrome?.wallFaceState?.value ==
                com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            if (isAnnotNow) {
                val raw = coords.boundsInRoot()
                val exactW = targetW.coerceAtMost(raw.width)
                host.tab2OnAnnotationsActionAnchorBounds?.invoke(
                    Rect(raw.right - exactW, raw.top, raw.right, raw.bottom),
                )
                host.tab2OnAnnotationsActionPillPlaced?.invoke(coords)
            } else if (!host.tab2ExportMenuHidden) {
                val raw = coords.boundsInRoot()
                val exactW = targetW.coerceAtMost(raw.width)
                host.tab2OnExportAnchorBounds?.invoke(
                    Rect(raw.right - exactW, raw.top, raw.right, raw.bottom),
                )
            }
        }
    }
    LaunchedEffect(activeChromeTabState, host, statsAdaptiveChrome, springDriver) {
        snapshotFlow {
            val tab = activeChromeTabState.value
            val targetW = rightTargetWidthPxState.value
            val isAnnotNow = statsAdaptiveChrome?.wallFaceState?.value ==
                com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            val hidden2 = if (isAnnotNow) host.tab2AnnotationsActionPillHidden else host.tab2ExportMenuHidden
            val idleNow = !isTabPagerTransitioningState.value && abs(springDriver.rightWidthPx.value - targetW) <= 1.5f
            Triple(tab to isAnnotNow, hidden2, idleNow)
        }.collectLatest { (_, _, idleNow) ->
            if (idleNow) {
                publishRightAnchorsIfReady()
            }
        }
    }

    val latestRightPowerSave = rememberUpdatedState(powerSave)
    val stableRightPillClick = remember(host, capsuleScope, activeChromeTabState, visibleState, minPillPx) {
        {
            val curTab = activeChromeTabState.value
            if (curTab == 3 && visibleState.value) {
                if (!latestRightPowerSave.value) {
                    themeClickBounceJob?.cancel()
                    themeClickBounceJob = capsuleScope.launch {
                        themeClickScale.snapTo(0.86f)
                        themeClickScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = 0.42f,
                                stiffness = 460f,
                                visibilityThreshold = 0.001f,
                            ),
                            initialVelocity = 1.35f,
                        )
                    }
                }
                val rawBounds = themeOrbCoords[0]
                    ?.takeIf { it.isAttached }
                    ?.boundsInRoot()
                // Radiate circular theme reveal from the exact right-anchored 44dp orb center
                val center = if (rawBounds != null) {
                    Offset(rawBounds.right - minPillPx * 0.5f, rawBounds.center.y)
                } else {
                    Offset.Zero
                }
                val handler = host.tab3OnToggleBrightness ?: host.tab0OnToggleBrightness
                handler?.invoke(center)
            }
        }
    }

    // Porter-Duff zero-dip takeover helper between constant 134dp Wide Shell and native 44dp Orb Shell:
    // - Orb ramps 0 -> 1 over visW: 66dp -> 51.7dp while Wide Shell holds 1.0f (zero transparency dip!)
    // - Wide Shell dissolves 1 -> 0 over visW: 51.7dp -> 44dp once Orb is already 100% solid!
    fun computeOrbShellAlpha(visW: Float): Float {
        val prox = ((minPillPx + takeoverSpanPx - visW) / takeoverSpanPx).coerceIn(0f, 1f)
        val raw = (prox / 0.65f).coerceIn(0f, 1f)
        return raw * raw * (3f - 2f * raw)
    }
    fun computeWideShellAlpha(visW: Float): Float {
        val prox = ((minPillPx + takeoverSpanPx - visW) / takeoverSpanPx).coerceIn(0f, 1f)
        val raw = ((prox - 0.65f) / 0.35f).coerceIn(0f, 1f)
        return 1f - raw * raw * (3f - 2f * raw)
    }

    val rightSpotIsDarkState = remember(activeChromeTabState, host, statsAdaptiveChrome, isLight) {
        derivedStateOf {
            if (activeChromeTabState.value == 2) {
                val annWall = statsAdaptiveChrome?.wallFaceState?.value ==
                    com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
                if (annWall) !isLight else !host.tab2TopIsLightState.value
            } else {
                !isLight
            }
        }
    }

    fun resolveRightPillVis(): Float {
        val curTab = activeChromeTabState.value
        val isTab0FrontNow = curTab == 0 && homeSearchFlipHost?.isSearchFaceState?.value != true
        val isTab0SearchNow = curTab == 0 && homeSearchFlipHost?.isSearchFaceState?.value == true
        val isTab2AnnotNow = curTab == 2 && statsAdaptiveChrome?.wallFaceState?.value ==
            com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
        val currentVis = when {
            isTab0FrontNow -> webDavMenuOrbVisState.floatValue.coerceIn(0f, 1f)
            isTab0SearchNow -> homeSearchFlipHost.rightActionMenuOrbVisState.floatValue.coerceIn(0f, 1f)
            curTab == 1 -> (host.tab1ActionPillVisibilityProvider?.invoke() ?: 1f).coerceIn(0f, 1f)
            isTab2AnnotNow -> (host.tab2AnnotationsActionPillVisibilityProvider?.invoke() ?: 1f).coerceIn(0f, 1f)
            curTab == 2 -> (host.tab2ExportVisibilityProvider?.invoke() ?: 1f).coerceIn(0f, 1f)
            else -> 1f
        }
        val isHiddenFlag = (curTab == 1 && host.tab1ActionPillHidden) ||
            (isTab2AnnotNow && host.tab2AnnotationsActionPillHidden) ||
            (curTab == 2 && !isTab2AnnotNow && host.tab2ExportMenuHidden) ||
            (isTab0FrontNow && (showWebDavMenu || webDavMenuPresenting)) ||
            (isTab0SearchNow && (homeSearchFlipHost.showModeMenuState.value || homeSearchFlipHost.showMoreMenuState.value || homeSearchFlipHost.rightActionMenuPresentingState.value))
        return if (isHiddenFlag && currentVis <= 0.01f) 0f else currentVis
    }

    val maxRightWidthPx = with(rightDensity) { maxRightWidthDp.toPx().coerceAtLeast(minPillPx) }
    val rightPillHeightPx = with(rightDensity) { topPillHeight.toPx().coerceAtLeast(1f) }
    val rightFgLayer = rememberGraphicsLayer()
    val rightFgPortal = remember(rightFgLayer, maxRightWidthPx, rightPillHeightPx) {
        com.squartor.reader.ui.glass.PopoverAnchorPortal(
            layer = rightFgLayer,
            cropRectProvider = {
                val rawW = if (!isTabPagerTransitioningState.value) {
                    rightTargetWidthPxState.value
                } else {
                    resolveRightWidthPx()
                }
                val visW = rawW.coerceIn(minPillPx, maxRightWidthPx)
                Rect((maxRightWidthPx - visW).coerceAtLeast(0f), 0f, maxRightWidthPx, rightPillHeightPx)
            },
        )
    }
    SideEffect {
        if (host.rightForegroundPortal !== rightFgPortal) {
            host.rightForegroundPortal = rightFgPortal
        }
    }
    DisposableEffect(host, rightFgPortal) {
        onDispose {
            if (host.rightForegroundPortal === rightFgPortal) {
                host.rightForegroundPortal = null
            }
        }
    }

    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier
            .size(width = maxRightWidthDp, height = topPillHeight)
            .onPlaced { coords ->
                themeOrbCoords[0] = coords
                publishRightAnchorsIfReady()
            }
            .sharedTopRightCapsuleInteractive(
                maxPullDp = 24.dp,
                pressScaleTarget = 1.08f,
                palette = palette,
                powerSave = powerSave,
                visibleWidthPxProvider = { resolveRightWidthPx().coerceAtLeast(minPillPx) },
                isDarkSurfaceProvider = { rightSpotIsDarkState.value },
                suppressVisualsProvider = { resolveRightPillVis() <= 0.01f },
                onClick = stableRightPillClick,
            )
            .graphicsLayer {
                // Keep outer Box alpha = 1f so foreground portal stays live while popovers own the glass
                // and inner trigger buttons remain immediately clickable for rapid mid-close reopen.
                val rightBounceVal = rightLandBounceScale.value
                val themeClickVal = themeClickScale.value
                val sx = rightBounceVal * themeClickVal
                val sy = sx
                if (abs(sx - 1f) > 0.001f) {
                    val clampedVisibleW = resolveRightWidthPx().coerceIn(minPillPx, size.width.coerceAtLeast(minPillPx))
                    transformOrigin = TransformOrigin(
                        pivotFractionX = (1f - (clampedVisibleW * 0.5f / size.width.coerceAtLeast(1f))).coerceIn(0f, 1f),
                        pivotFractionY = 0.5f,
                    )
                } else {
                    transformOrigin = TransformOrigin.Center
                }
                scaleX = sx
                scaleY = sy
                translationX = springDriver.impulsePx.value
            },
    ) {
        val rightCapsuleShadowScale = 1f
        val preserveRightOuterAgslShadow = !powerSave &&
            LocalSurfaceMaterialMode.current.usesOpticalRefraction &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
        // Shell 1: Constant-size Wide Vitro Capsule (~134dp × 44dp), pure Canvas clipPath (0 outlineChanged!), 0.00ms GPU on Tab 0!
        val rightWideClipPath = remember { Path() }
        val rightLayer3ClipPath = remember { Path() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                        from = chromeBackdrop,
                        to = rightWideBackdrop,
                    )
                    com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                        from = chromeBackdrop,
                        to = webDavPopoverBackdrop,
                    )
                }
                .graphicsLayer {
                    val maxW = size.width.coerceAtLeast(minPillPx)
                    val clampedVisibleW = resolveRightWidthPx().coerceIn(minPillPx, maxW)
                    alpha = computeWideShellAlpha(clampedVisibleW) * resolveRightPillVis()
                }
                .drawWithContent {
                    val pillVis = resolveRightPillVis()
                    val maxW = size.width.coerceAtLeast(minPillPx)
                    val clampedVisibleW = resolveRightWidthPx().coerceIn(minPillPx, maxW)
                    if (pillVis > 0.005f && computeWideShellAlpha(clampedVisibleW) > 0.005f) {
                        if (maxW - clampedVisibleW > 0.75f && size.height > 2f) {
                            val r = (minOf(clampedVisibleW, size.height) * 0.5f).coerceAtLeast(0.5f)
                            val left = (size.width - clampedVisibleW).coerceAtLeast(0f)
                            val pad = if (preserveRightOuterAgslShadow) 10.dp.toPx() else 0f
                            rightWideClipPath.rewind()
                            rightWideClipPath.addRoundRect(
                                RoundRect(
                                    left = left - pad,
                                    top = -pad,
                                    right = size.width + pad,
                                    bottom = size.height + pad,
                                    cornerRadius = CornerRadius(r + pad, r + pad),
                                ),
                            )
                            clipPath(rightWideClipPath) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            this@drawWithContent.drawContent()
                        }
                    }
                }
                .ios27GlassSurface(
                    shape = CircleShape,
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = rightWideBackdrop,
                    isInteractive = false,
                    showContrastBorder = false,
                    shadowScale = rightCapsuleShadowScale,
                    suspendVitroBlur = suspended || rightWideBackdrop == null,
                    showFingerHighlight = false,
                    visibleWidthPxProvider = {
                        resolveRightWidthPx().coerceIn(minPillPx, maxRightWidthPx)
                    },
                    alignVisibleWidthRight = true,
                ),
        )

        // Shell 2: Constant-size Native 44dp × 44dp Vitro Orb (true pivot = right - 22dp, full 360° optics!),
        // 0.00ms GPU on Tab 1 & Tab 2, eliminates t=380.8ms FBO resize spike & theme-orb color snap!
        Box(
            modifier = Modifier
                .size(topPillHeight)
                .align(Alignment.CenterEnd)
                .drawBehind {
                    com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                        from = chromeBackdrop,
                        to = rightOrbBackdrop,
                    )
                }
                .graphicsLayer {
                    val clampedVisibleW = resolveRightWidthPx().coerceAtLeast(minPillPx)
                    alpha = computeOrbShellAlpha(clampedVisibleW) * resolveRightPillVis()
                }
                .drawWithContent {
                    val clampedVisibleW = resolveRightWidthPx().coerceAtLeast(minPillPx)
                    if (resolveRightPillVis() > 0.005f && computeOrbShellAlpha(clampedVisibleW) > 0.005f) {
                        this@drawWithContent.drawContent()
                    }
                }
                .ios27GlassSurface(
                    shape = CircleShape,
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = rightOrbBackdrop,
                    isInteractive = false,
                    showContrastBorder = false,
                    shadowScale = rightCapsuleShadowScale,
                    suspendVitroBlur = suspended || rightOrbBackdrop == null,
                    showFingerHighlight = false,
                ),
        )

        // Layer 3: Isolated Content + Tab-0 Wash Tint + Continuous Tab-2 Frost Veil + Feathered Left-Cap Rim
        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f)
                // Isolate inner draw invalidations from both outer Vitro GlassNode RenderNodes (0 outline rebuilds!)
                .graphicsLayer()
                .drawWithContent {
                    // Always record pure foreground (icons/labels) into rightFgLayer for zero-seam morph handoff
                    val recW = ceil(size.width).toInt().coerceAtLeast(1)
                    val recH = ceil(size.height).toInt().coerceAtLeast(1)
                    rightFgLayer.record(size = IntSize(recW, recH)) {
                        this@drawWithContent.drawContent()
                    }
                    rightFgPortal.markUpdated()
                    if (resolveRightPillVis() <= 0.01f) return@drawWithContent
                    // GPU-only Tab 0 Light Color-Wash crystal glass tint weighted strictly by w0 (so Tab 1 multi-select
                    // 44dp `⋯` orb stays 100% bright pure Liquid Glass instead of inheriting Tab 0's dark sky wash!)
                    val maxW = size.width.coerceAtLeast(minPillPx)
                    val clampedVisibleW = resolveRightWidthPx().coerceIn(minPillPx, maxW)
                    val isClipped = maxW - clampedVisibleW > 0.75f && size.height > 2f
                    val clipLeft = (size.width - clampedVisibleW).coerceAtLeast(0f)
                    val w0 = resolveRightTabWeight(0)
                    val w2 = resolveRightTabWeight(2)
                    val homeFlipT = homeSearchFlipHost?.flipProgressState?.floatValue
                        ?: if (isHomeSearchFace) 1f else 0f
                    val homeFrontWashFactor = if (homeFlipT < 0.5f) 1f else 0f
                    if (useTab0WashInk && w0 > 0.01f && homeFrontWashFactor > 0.005f && size.height > 2f) {
                        val r = size.height * 0.5f
                        val washTint = tab0Wash.glassTintForBlur(statsBlurLevel, readingStyle.activeWaterfallFilter(isLight))
                        val veilA = (washTint.alpha * w0 * homeFrontWashFactor).coerceIn(0f, 0.72f)
                        if (veilA > 0.004f) {
                            drawRoundRect(
                                color = washTint.copy(alpha = veilA),
                                topLeft = Offset(clipLeft, 0f),
                                size = Size(clampedVisibleW, size.height),
                                cornerRadius = CornerRadius(r, r),
                            )
                        }
                    }
                    val wallFlipTNow = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                    val isAnnotTargetNow = statsAdaptiveChrome?.wallFaceState?.value ==
                        com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
                    val isStatsFlipPendingOrActive = !powerSave && wallFlipTNow != null && (
                        wallFlipTNow in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH ||
                            (isAnnotTargetNow && wallFlipTNow < 0.50f) ||
                            (!isAnnotTargetNow && wallFlipTNow >= 0.50f)
                        )
                    val effectiveAnnotFrac = if (isStatsFlipPendingOrActive) {
                        if (wallFlipTNow >= 0.50f || !hasPosterWallContent) 1f else 0f
                    } else {
                        annotationsWallFracAnim.value
                    }
                    val photoWallOverlayWeight = resolveTab2PhotoWallOverlayWeight(
                        tab2Weight = w2,
                        annotationsWallFraction = effectiveAnnotFrac,
                    )
                    val lf = if (!usesGlassSurface) {
                        if (isLight) 1f else 0f
                    } else if (isStatsFlipPendingOrActive) {
                        val isCleanNow = wallFlipTNow >= 0.50f || !hasPosterWallContent
                        if (if (isCleanNow) isLight else host.tab2TopIsLightState.value) 1f else 0f
                    } else {
                        tab2LightFracAnim.value.coerceIn(0f, 1f)
                    }
                    val topLum = host.tab2TopLumState.floatValue
                    if (usesGlassSurface && photoWallOverlayWeight > 0.008f && size.height > 2f) {
                        val r = size.height * 0.5f
                        val baseVeil = com.squartor.reader.ui.screens.Ios26AdaptiveGlassPhysics.computeAdaptiveVeilColor(
                            appIsLight = isLight,
                            blurLevel = statsBlurLevel,
                            lightFrac = lf,
                            luminance = topLum,
                            standaloneNeutralVitro = false,
                        )
                        val veilA = (baseVeil.alpha * photoWallOverlayWeight).coerceIn(0f, 0.85f)
                        if (veilA > 0.005f) {
                            drawRoundRect(
                                color = baseVeil.copy(alpha = veilA),
                                topLeft = Offset(clipLeft, 0f),
                                size = Size(clampedVisibleW, size.height),
                                cornerRadius = CornerRadius(r, r),
                            )
                        }
                    }
                    if (isClipped) {
                        val r = (minOf(clampedVisibleW, size.height) * 0.5f).coerceAtLeast(0.5f)
                        rightLayer3ClipPath.rewind()
                        rightLayer3ClipPath.addRoundRect(
                            RoundRect(
                                left = clipLeft,
                                top = 0f,
                                right = size.width,
                                bottom = size.height,
                                cornerRadius = CornerRadius(r, r),
                            ),
                        )
                        clipPath(rightLayer3ClipPath) {
                            drawLayer(rightFgLayer)
                        }
                    } else {
                        drawLayer(rightFgLayer)
                    }
                    // Continuous Tab 2 PosterWall optical rim (strictly skipped on AnnotationsWall to match Shelf's pure Vitro sheen 1:1!)
                    if (photoWallOverlayWeight > 0.005f && size.height > 2f) {
                        val strokePx = 0.8.dp.toPx()
                        val half = strokePx * 0.5f
                        val drawW = (if (isClipped) clampedVisibleW else size.width) - strokePx
                        val left = (if (isClipped) clipLeft else 0f) + half
                        val drawH = size.height - strokePx
                        val r = drawH * 0.5f
                        if (lf > 0.005f) {
                            drawRoundRect(
                                brush = lightStatsRimBrush,
                                topLeft = Offset(left, half),
                                size = Size(drawW.coerceAtLeast(1f), drawH.coerceAtLeast(1f)),
                                cornerRadius = CornerRadius(r, r),
                                alpha = photoWallOverlayWeight * lf,
                                style = Stroke(width = strokePx),
                            )
                        }
                        if (1f - lf > 0.005f) {
                            drawRoundRect(
                                brush = darkStatsRimBrush,
                                topLeft = Offset(left, half),
                                size = Size(drawW.coerceAtLeast(1f), drawH.coerceAtLeast(1f)),
                                cornerRadius = CornerRadius(r, r),
                                alpha = photoWallOverlayWeight * (1f - lf),
                                style = Stroke(width = strokePx),
                            )
                        }
                    }
                    // Feather ONLY the leftmost 14dp cap on legacy clipped Vitro panes; SinglePassAgslLiquidGlass
                    // already renders the full 360° rim natively around clampedVisibleW.
                    val wideAlpha = computeWideShellAlpha(clampedVisibleW)
                    if (isClipped && !preserveRightOuterAgslShadow && wideAlpha > 0.01f && photoWallOverlayWeight < 0.99f) {
                        val strokePx = 0.85.dp.toPx()
                        val half = strokePx * 0.5f
                        val w = (clampedVisibleW - strokePx).coerceAtLeast(1f)
                        val h = (size.height - strokePx).coerceAtLeast(1f)
                        val r = h * 0.5f
                        val darkFrac = lerp(if (isLight) 0f else 1f, 1f - lf, photoWallOverlayWeight)
                        val capAlpha = lerp(0.32f, 0.16f, darkFrac) * wideAlpha * (1f - photoWallOverlayWeight)
                        if (capAlpha > 0.005f) {
                            translate(left = clipLeft) {
                                drawRoundRect(
                                    brush = cachedLeftFeatherBrush,
                                    topLeft = Offset(half, half),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(r, r),
                                    alpha = capAlpha,
                                    style = Stroke(width = strokePx),
                                )
                            }
                        }
                    }
                },
        ) {
            // 1a. 「设置」(Tab 3) 独立 44.dp 昼夜切换圆球
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(topPillHeight)
                    .align(Alignment.CenterEnd)
                    .then(if (activeChromeTabState.value != 3) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        val w3 = resolveRightTabWeight(3)
                        val orbProgress = ((w3 - 0.44f) / 0.56f).coerceIn(0f, 1f)
                        val smoothOrb = orbProgress * orbProgress * (3f - 2f * orbProgress)
                        alpha = smoothOrb * host.tab3ButtonRevealProgress.coerceIn(0f, 1f)
                    }
                    .drawWithContent {
                        val w3 = resolveRightTabWeight(3)
                        if (w3 <= 0.42f) return@drawWithContent
                        val orbProgress = ((w3 - 0.44f) / 0.56f).coerceIn(0f, 1f)
                        val smoothOrb = orbProgress * orbProgress * (3f - 2f * orbProgress)
                        val s = 0.66f + 0.34f * smoothOrb
                        val rot = (1f - smoothOrb) * -42f
                        if (abs(s - 1f) > 0.002f || abs(rot) > 0.1f) {
                            withTransform({
                                rotate(degrees = rot)
                                scale(scaleX = s, scaleY = s)
                            }) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            this@drawWithContent.drawContent()
                        }
                    },
            ) {
                SharedThemeOrbIcon(
                    mode = orbIconMode,
                    tint = palette.text,
                )
            }

            // 1a'. 「在读」(Tab 0 正面) 44.dp 纯净液态玻璃多图标胶囊：[ 追更 | WebDAV | 昼夜 ] (132dp) 或 [ WebDAV | 昼夜 ] (90dp)
            val tab0UpdatesCount = homeSearchFlipHost?.comicUpdatesCountState?.intValue ?: 0
            val tab0IsSyncing = homeSearchFlipHost?.isSyncingState?.value == true
            val tab0SyncFailed = homeSearchFlipHost?.isSyncFailedState?.value == true
            val tab0SyncSuccessVisible = !tab0IsSyncing && !tab0SyncFailed &&
                (homeSearchFlipHost?.isSyncSuccessState?.value == true)
            val tab0WebDavVisualState = when {
                tab0IsSyncing -> 1
                tab0SyncFailed -> 2
                tab0SyncSuccessVisible -> 3
                else -> 0
            }
            val tab0FrontNormalInk = if (useTab0WashInk) tab0Wash.inkPrimary else palette.text
            val tab0UpdatesAccentInk = if (isLight) {
                if (useTab0WashInk) com.squartor.reader.ui.glass.ios27TopBarIndicatorDotColor(palette) else palette.primary
            } else {
                lerpColor(palette.primarySoft, Color.White, 0.10f)
            }
            val tab0UpdatesIconTint by animateColorAsState(
                targetValue = if (tab0UpdatesCount > 0) tab0UpdatesAccentInk else tab0FrontNormalInk,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "tab0UpdatesIconTint",
            )
            val tab0WebDavSuccessInk = if (isLight) Color(0xFF16A34A) else Color(0xFF34D399)
            val tab0WebDavFailInk = if (isLight) Color(0xFFD97706) else Color(0xFFFBBF24)
            val tab0WebDavIconTint by animateColorAsState(
                targetValue = when {
                    tab0IsSyncing || showWebDavMenu -> tab0UpdatesAccentInk
                    tab0SyncFailed -> tab0WebDavFailInk
                    tab0SyncSuccessVisible -> tab0WebDavSuccessInk
                    else -> tab0FrontNormalInk
                },
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "tab0WebDavIconTint",
            )
            val tab0FrontClickable = visibleState.value &&
                activeChromeTabState.value == 0 &&
                !isHomeSearchFace &&
                !showWebDavMenu
            val tab0FrontHaloLight = isLight && !useTab0WashInk
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .requiredWidth(tab0FrontRightWidthDp)
                    .fillMaxHeight()
                    .padding(horizontal = 4.dp)
                    .then(if (activeChromeTabState.value != 0 || isHomeSearchFace) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        val w0 = resolveRightTabWeight(0)
                        val homeFlipT = homeSearchFlipHost?.flipProgressState?.floatValue
                            ?: if (isHomeSearchFace) 1f else 0f
                        val flipOut = if (homeFlipT < 0.5f) 1f else 0f
                        val tabIn = ((w0 - 0.50f) / 0.50f).coerceIn(0f, 1f)
                        val raw = (flipOut * tabIn).coerceIn(0f, 1f)
                        val smooth = raw * raw * (3f - 2f * raw)
                        alpha = smooth * host.tab0ButtonRevealProgress.coerceIn(0f, 1f)
                        scaleX = 1f
                        scaleY = 1f
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
            ) {
                AnimatedVisibility(
                    visible = anyOnlineExtensionEnabled,
                    enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                        scaleIn(
                            initialScale = 0.72f,
                            animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f),
                        ) +
                        expandHorizontally(
                            expandFrom = Alignment.End,
                            animationSpec = spring(dampingRatio = 0.84f, stiffness = 480f),
                        ),
                    exit = fadeOut(tween(120, easing = FastOutSlowInEasing)) +
                        scaleOut(targetScale = 0.72f, animationSpec = tween(120)) +
                        shrinkHorizontally(
                            shrinkTowards = Alignment.End,
                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 520f),
                        ),
                ) {
                    Tab0FrontIconPillButton(
                        contentDescription = if (tab0UpdatesCount > 0) "追更（有 $tab0UpdatesCount 项更新）" else "追更",
                        isLight = tab0FrontHaloLight,
                        clickableEnabled = tab0FrontClickable,
                        onClick = {
                            if (activeChromeTabState.value == 0 && !isHomeSearchFace && resolveRightTabWeight(0) > 0.6f) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                homeSearchFlipHost?.showComicUpdatesPageState?.value = true
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Update,
                            contentDescription = null,
                            tint = tab0UpdatesIconTint,
                            modifier = Modifier.size(19.5.dp),
                        )
                    }
                }

                Tab0FrontIconPillButton(
                    contentDescription = when {
                        tab0IsSyncing -> "WebDAV 云同步（同步中）"
                        tab0SyncFailed -> "WebDAV 云同步（同步失败）"
                        tab0SyncSuccessVisible -> "WebDAV 云同步（同步成功）"
                        else -> "WebDAV 云同步"
                    },
                    isLight = tab0FrontHaloLight,
                    clickableEnabled = tab0FrontClickable,
                    onClick = {
                        if (activeChromeTabState.value == 0 && !isHomeSearchFace && resolveRightTabWeight(0) > 0.6f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            publishRightAnchorsIfReady()
                            if (webDavAnchorBoundsState.value == null) {
                                themeOrbCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()?.let { raw ->
                                    val exactW = rightTargetWidthPxState.value.coerceAtMost(raw.width)
                                    webDavAnchorBoundsState.value = Rect(raw.right - exactW, raw.top, raw.right, raw.bottom)
                                }
                            }
                            showWebDavMenu = !showWebDavMenu
                        }
                    },
                ) {
                    AnimatedContent(
                        targetState = tab0WebDavVisualState,
                        transitionSpec = {
                            (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.68f, animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f))) togetherWith
                                (fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                    scaleOut(targetScale = 0.72f, animationSpec = tween(150, easing = FastOutSlowInEasing)))
                        },
                        label = "tab0WebDavSyncIconMorph",
                    ) { syncState ->
                        when (syncState) {
                            1 -> CircularProgressIndicator(
                                color = tab0WebDavIconTint,
                                trackColor = tab0WebDavIconTint.copy(alpha = 0.22f),
                                strokeWidth = 2.dp,
                                strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
                                modifier = Modifier.size(17.dp),
                            )
                            2 -> Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = tab0WebDavFailInk,
                                modifier = Modifier.size(19.5.dp),
                            )
                            3 -> Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = tab0WebDavSuccessInk,
                                modifier = Modifier.size(20.dp),
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.CloudSync,
                                contentDescription = null,
                                tint = tab0WebDavIconTint,
                                modifier = Modifier.size(19.5.dp),
                            )
                        }
                    }
                }

                Tab0FrontIconPillButton(
                    contentDescription = "切换深浅色主题",
                    isLight = tab0FrontHaloLight,
                    clickableEnabled = tab0FrontClickable,
                    modifier = Modifier.onPlaced { coords ->
                        tab0ThemeBtnCoords[0] = coords
                    },
                    onClick = {
                        if (activeChromeTabState.value == 0 && !isHomeSearchFace && resolveRightTabWeight(0) > 0.6f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val btnBounds = tab0ThemeBtnCoords[0]
                                ?.takeIf { it.isAttached }
                                ?.boundsInRoot()
                            val center = btnBounds?.center ?: run {
                                val rawBounds = themeOrbCoords[0]
                                    ?.takeIf { it.isAttached }
                                    ?.boundsInRoot()
                                if (rawBounds != null) {
                                    Offset(rawBounds.right - minPillPx * 0.5f, rawBounds.center.y)
                                } else {
                                    Offset.Zero
                                }
                            }
                            host.tab0OnToggleBrightness?.invoke(center)
                        }
                    },
                ) {
                    SharedThemeOrbIcon(
                        mode = orbIconMode,
                        tint = tab0FrontNormalInk,
                    )
                }
            }

            // 1b. 「漫画 / 轻小说」(Tab 0 背面) 1:1 复刻书架三合一纯图标液态玻璃胶囊 [ 🔍  📖  ··· ]
            //     单源搜索下钻时自动无缝切换为 [ ×  ⇅  筛选 ]（排序 + 分类筛选，与网页端操作对齐）
            val homeSearchExpanded = homeSearchFlipHost?.searchExpandedState?.value == true
            val homeSearchHasQuery = homeSearchFlipHost?.searchQueryState?.value?.isNotBlank() == true
            val homeSingleSearchDrill = homeSearchFlipHost?.isSingleSearchDrillDownState?.value == true
            val homeModeMenuOpen = homeSearchFlipHost?.showModeMenuState?.value == true
            val homeMoreMenuOpen = homeSearchFlipHost?.showMoreMenuState?.value == true
            val homeSearchSortMenuOpen = homeSearchFlipHost?.showSearchSortMenuState?.value == true
            val homeSearchFilterMenuOpen = homeSearchFlipHost?.showSearchFilterMenuState?.value == true
            val homeSearchSortActive = (homeSearchFlipHost?.singleSearchSortModeState?.value != null &&
                homeSearchFlipHost.singleSearchSortModeState.value != com.squartor.reader.ui.screens.SingleSearchSortMode.Default) ||
                homeSearchFlipHost?.singleSearchServerSortActiveState?.value == true
            val homeSearchFilterActive = homeSearchFlipHost?.hasActiveSingleSearchFilter == true
            val homeRightMenuHidden = homeSearchFlipHost != null && (
                homeSearchFlipHost.showModeMenuState.value ||
                    homeSearchFlipHost.showMoreMenuState.value ||
                    homeSearchFlipHost.showSearchSortMenuState.value ||
                    homeSearchFlipHost.showSearchFilterMenuState.value ||
                    homeSearchFlipHost.rightActionMenuPresentingState.value
                )
            val homeRightMenuOrbVis = homeSearchFlipHost?.rightActionMenuOrbVisState?.floatValue ?: 1f
            val homeAccentOnGlass = if (isLight) palette.accentText else palette.primarySoft
            val homeSearchRightClickable = visibleState.value &&
                activeChromeTabState.value == 0 &&
                isHomeSearchFace
            // Keep per-button `hidden = false` / `orbVisibility = { 1f }` (1:1 identical to Shelf `ShelfScreen.kt:1817-1845`!)
            // because the outer `SharedTopRightActionCapsule` already drives whole-capsule alpha once (eliminates double-alpha fade bug!).
            val homeBrowseMode = homeSearchFlipHost?.browseModeState?.value
                ?: com.squartor.reader.ui.screens.OnlineBrowseMode.Comic
            val isNovelBrowseMode = homeBrowseMode == com.squartor.reader.ui.screens.OnlineBrowseMode.LightNovel
            val homeActionItems = remember(
                homeSearchExpanded,
                homeSearchHasQuery,
                homeSingleSearchDrill,
                bothOnlineExtensionsEnabled,
                isNovelBrowseMode,
                homeMoreMenuOpen,
                homeSearchSortMenuOpen,
                homeSearchFilterMenuOpen,
                homeSearchSortActive,
                homeSearchFilterActive,
                palette.text,
                homeAccentOnGlass,
                homeSearchFlipHost,
            ) {
                buildList {
                    add(
                        ShelfActionPillItem(
                            key = "home_search",
                            icon = if (homeSearchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = if (homeSearchExpanded) "收起搜索" else if (isNovelBrowseMode) "搜索轻小说" else "搜索漫画",
                            tint = if (homeSearchExpanded || homeSearchHasQuery) homeAccentOnGlass else palette.text,
                            animateIconChange = true,
                            onClick = {
                                if (activeChromeTabState.value == 0 && resolveRightTabWeight(0) > 0.6f) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    homeSearchFlipHost?.toggleSearchExpanded()
                                }
                            },
                        ),
                    )
                    if (homeSingleSearchDrill) {
                        add(
                            ShelfActionPillItem(
                                key = "home_mode",
                                icon = Icons.Rounded.SwapVert,
                                contentDescription = "搜索结果排序",
                                tint = if (homeSearchSortMenuOpen || homeSearchSortActive) homeAccentOnGlass else palette.text,
                                animateIconChange = true,
                                onClick = {
                                    if (activeChromeTabState.value == 0 && resolveRightTabWeight(0) > 0.6f) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        publishRightAnchorsIfReady()
                                        homeSearchFlipHost.openSearchSortMenu()
                                    }
                                },
                            ),
                        )
                    } else if (bothOnlineExtensionsEnabled) {
                        add(
                            ShelfActionPillItem(
                                key = "home_mode",
                                icon = if (isNovelBrowseMode) Icons.AutoMirrored.Rounded.MenuBook else Icons.Rounded.Extension,
                                contentDescription = if (isNovelBrowseMode) "切换到漫画" else "切换到轻小说",
                                tint = palette.text,
                                animateIconChange = true,
                                onClick = {
                                    if (activeChromeTabState.value == 0 && resolveRightTabWeight(0) > 0.6f) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        homeSearchFlipHost?.toggleBrowseMode()
                                    }
                                },
                            ),
                        )
                    }
                    add(
                        if (homeSingleSearchDrill) {
                        ShelfActionPillItem(
                            key = "home_more",
                            icon = Icons.Rounded.Tune,
                            contentDescription = "筛选分类与标签",
                            tint = if (homeSearchFilterMenuOpen || homeSearchFilterActive) homeAccentOnGlass else palette.text,
                            animateIconChange = true,
                            onClick = {
                                if (activeChromeTabState.value == 0 && resolveRightTabWeight(0) > 0.6f) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    publishRightAnchorsIfReady()
                                    homeSearchFlipHost.openSearchFilterMenu()
                                }
                            },
                        )
                    } else {
                        ShelfActionPillItem(
                            key = "home_more",
                            icon = Icons.Rounded.MoreHoriz,
                            contentDescription = "显示方式与更多",
                            tint = if (homeMoreMenuOpen) homeAccentOnGlass else palette.text,
                            animateIconChange = true,
                            onClick = {
                                if (activeChromeTabState.value == 0 && resolveRightTabWeight(0) > 0.6f) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    publishRightAnchorsIfReady()
                                    homeSearchFlipHost?.openMoreMenu()
                                }
                            },
                        )
                    },
                    )
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .requiredWidth(tab0SearchRightWidthDp)
                    .fillMaxHeight()
                    .padding(horizontal = 4.dp)
                    .then(if (!isHomeSearchFace) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        val w0 = resolveRightTabWeight(0)
                        val homeFlipT = homeSearchFlipHost?.flipProgressState?.floatValue
                            ?: if (isHomeSearchFace) 1f else 0f
                        val flipIn = if (homeFlipT >= 0.5f) 1f else 0f
                        val tabIn = ((w0 - 0.50f) / 0.50f).coerceIn(0f, 1f)
                        val a = (flipIn * tabIn).coerceIn(0f, 1f)
                        alpha = a
                        // Keep scale strictly 1f so the leftmost 🔍 icon NEVER shifts laterally next to the expanding left edge!
                        scaleX = 1f
                        scaleY = 1f
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
            ) {
                homeActionItems.forEach { item ->
                    key(item.key) {
                        Box(
                            modifier = Modifier.onPlaced { coords ->
                                val targetW = rightTargetWidthPxState.value
                                if (!isTabPagerTransitioningState.value && abs(springDriver.rightWidthPx.value - targetW) <= 1.5f) {
                                    item.onPlaced?.invoke(coords)
                                }
                            },
                        ) {
                            ShelfUnifiedActionPillButton(
                                icon = item.icon,
                                contentDescription = item.contentDescription,
                                tint = item.tint,
                                isLight = isLight,
                                hidden = item.hidden,
                                orbVisibility = item.orbVisibility,
                                animateIconChange = item.animateIconChange,
                                clickableEnabled = homeSearchRightClickable,
                                onClick = item.onClick,
                            )
                        }
                    }
                }
            }

            // 2. 「书架」页三合一图标组 [🔍 ≡ ⋯]：保持原点布局 (0,0) 并按激活态挂载 clickable，杜绝离屏停泊导致 Android 15 HWUI 渲染节点失活与跨页点击拦截
            if (shelfItems.isNotEmpty()) {
                val shelfItemsActiveState = remember(
                    springDriver,
                    powerSave,
                    activeChromeTabState,
                    isTabPagerTransitioningState,
                    transitionFromTabState,
                    transitionToTabState,
                    transitionProgressState,
                ) {
                    derivedStateOf { resolveRightTabWeight(1) > 0.04f }
                }
                val shelfItemsClickableState = remember(activeChromeTabState, shelfItemsActiveState) {
                    derivedStateOf { activeChromeTabState.value == 1 && shelfItemsActiveState.value }
                }
                val horizPadDp = if (shelfItems.size <= 1) 2.dp else 4.dp
                val totalItems = shelfItems.size.coerceAtLeast(1)
                val fanSlidePx = with(rightDensity) { 16.dp.toPx() }
                Row(
                    modifier = Modifier
                        .requiredWidth(shelfExpandedWidthDp)
                        .fillMaxHeight()
                        .padding(horizontal = horizPadDp)
                        .drawWithContent {
                            if (shelfItemsActiveState.value) {
                                this@drawWithContent.drawContent()
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                ) {
                    shelfItems.forEachIndexed { idx, item ->
                        val reverseIdx = (totalItems - 1 - idx).coerceAtLeast(0)
                        val baseStartT = (0.14f + reverseIdx * 0.11f).coerceAtMost(0.45f)
                        val startT = if (isHomeSearchFace) 0.50f else baseStartT
                        val spanT = (1f - startT).coerceAtLeast(0.25f)
                        key(item.key) {
                            val itemClick = remember(item, host, activeChromeTabState, visibleState, springDriver) {
                                {
                                    if (visibleState.value && activeChromeTabState.value == 1 && resolveRightTabWeight(1) > 0.6f) {
                                        item.onClick()
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .onPlaced { coords ->
                                        val targetW = rightTargetWidthPxState.value
                                        if (!isTabPagerTransitioningState.value && abs(springDriver.rightWidthPx.value - targetW) <= 1.5f) {
                                            item.onPlaced?.invoke(coords)
                                        }
                                    }
                                    .graphicsLayer {
                                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                        val morphClamped = resolveRightTabWeight(1)
                                        val rawItemP = ((morphClamped - startT) / spanT).coerceIn(0f, 1f)
                                        alpha = rawItemP * rawItemP * (3f - 2f * rawItemP)
                                    }
                                    .drawWithContent {
                                        val morphClamped = resolveRightTabWeight(1)
                                        val rawItemP = ((morphClamped - startT) / spanT).coerceIn(0f, 1f)
                                        val smoothItemP = rawItemP * rawItemP * (3f - 2f * rawItemP)
                                        if (smoothItemP <= 0.005f) return@drawWithContent
                                        val isSameWidthComicShelfSwap = (isHomeSearchFace || anyOnlineExtensionEnabled) && totalItems >= 3
                                        val s = if (isSameWidthComicShelfSwap) {
                                            if (idx == 1) 0.94f + 0.06f * smoothItemP else 1f
                                        } else {
                                            0.64f + 0.36f * smoothItemP
                                        }
                                        val tx = if (isSameWidthComicShelfSwap) {
                                            0f
                                        } else {
                                            (1f - smoothItemP) * fanSlidePx * (reverseIdx + 0.5f)
                                        }
                                        if (abs(tx) > 0.25f || abs(s - 1f) > 0.002f) {
                                            withTransform({
                                                translate(left = tx)
                                                scale(scaleX = s, scaleY = s)
                                            }) {
                                                this@drawWithContent.drawContent()
                                            }
                                        } else {
                                            this@drawWithContent.drawContent()
                                        }
                                    },
                            ) {
                                ShelfUnifiedActionPillButton(
                                    icon = item.icon,
                                    contentDescription = item.contentDescription,
                                    tint = item.tint,
                                    isLight = isLight,
                                    hidden = item.hidden,
                                    orbVisibility = item.orbVisibility,
                                    animateIconChange = item.animateIconChange,
                                    clickableEnabled = shelfItemsClickableState.value,
                                    onClick = itemClick,
                                )
                            }
                        }
                    }
                }
            }

            // 3. 「统计」页合并胶囊内容：海报墙 [按单本/按系列 | 🖼] ↔ 标注墙 1:1 书架同款 3 图标胶囊 [🔍 ≡ 📖]，原点布局 + 按激活态挂载 clickable
            val statsRightActiveState = remember(
                springDriver,
                powerSave,
                activeChromeTabState,
                isTabPagerTransitioningState,
                transitionFromTabState,
                transitionToTabState,
                transitionProgressState,
            ) {
                derivedStateOf { resolveRightTabWeight(2) > 0.04f }
            }
            val statsRightClickableState = remember(activeChromeTabState, statsRightActiveState) {
                derivedStateOf { activeChromeTabState.value == 2 && statsRightActiveState.value }
            }
            val statsSlidePx = with(rightDensity) { 14.dp.toPx() }
            val annotHorizPadDp = if (tab2AnnotItems.size <= 1) 2.dp else 4.dp
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .requiredWidth(maxOf(tab2RightWidthDp, tab2AnnotationsRightWidthDp))
                    .fillMaxHeight()
                    .graphicsLayer {
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        val w2 = resolveRightTabWeight(2)
                        val rawP = ((w2 - 0.18f) / 0.82f).coerceIn(0f, 1f)
                        alpha = rawP * rawP * (3f - 2f * rawP)
                    }
                    .drawWithContent {
                        if (!statsRightActiveState.value) return@drawWithContent
                        val w2 = resolveRightTabWeight(2)
                        val rawP = ((w2 - 0.18f) / 0.82f).coerceIn(0f, 1f)
                        val smoothP = rawP * rawP * (3f - 2f * rawP)
                        if (smoothP <= 0.005f) return@drawWithContent
                        val s = 0.78f + 0.22f * smoothP
                        val tx = (1f - smoothP) * statsSlidePx
                        if (abs(tx) > 0.25f || abs(s - 1f) > 0.002f) {
                            withTransform({
                                translate(left = tx)
                                scale(scaleX = s, scaleY = s)
                            }) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            this@drawWithContent.drawContent()
                        }
                    },
            ) {
                // Zero-mount dual-slot GPU crossfade synchronized to the 3D Card Flip midpoint
                // (eliminates 19ms AnimatedContent mount/unmount & accessibility structure churn on `⇄`!)
                Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.fillMaxHeight()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                        modifier = Modifier
                            .requiredWidth(tab2AnnotationsRightWidthDp)
                            .fillMaxHeight()
                            .then(if (!isStatsAnnotationsWall) Modifier.clearAndSetSemantics {} else Modifier)
                            .graphicsLayer {
                                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                val t = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                                    ?: if (isStatsAnnotationsWall) 1f else 0f
                                alpha = if (t >= 0.5f) 1f else 0f
                            }
                            .padding(horizontal = annotHorizPadDp),
                    ) {
                        tab2AnnotItems.forEach { item ->
                            key(item.key) {
                                val itemClick = remember(item, host, activeChromeTabState, visibleState, springDriver, isStatsAnnotationsWall) {
                                    {
                                        if (visibleState.value &&
                                            activeChromeTabState.value == 2 &&
                                            isStatsAnnotationsWall &&
                                            resolveRightTabWeight(2) > 0.6f
                                        ) {
                                            item.onClick()
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier.onPlaced { coords ->
                                        val targetW = rightTargetWidthPxState.value
                                        if (!isTabPagerTransitioningState.value &&
                                            abs(springDriver.rightWidthPx.value - targetW) <= 1.5f &&
                                            isStatsAnnotationsWall
                                        ) {
                                            item.onPlaced?.invoke(coords)
                                        }
                                    },
                                ) {
                                    ShelfUnifiedActionPillButton(
                                        icon = item.icon,
                                        contentDescription = item.contentDescription,
                                        tint = item.tint,
                                        isLight = isLight,
                                        hidden = item.hidden,
                                        orbVisibility = item.orbVisibility,
                                        animateIconChange = item.animateIconChange,
                                        clickableEnabled = statsRightClickableState.value && isStatsAnnotationsWall,
                                        onClick = itemClick,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier
                            .padding(horizontal = 5.dp)
                            .then(if (isStatsAnnotationsWall) Modifier.clearAndSetSemantics {} else Modifier)
                            .graphicsLayer {
                                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                val t = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                                    ?: if (isStatsAnnotationsWall) 1f else 0f
                                alpha = if (t < 0.5f) 1f else 0f
                                scaleX = 1f
                                scaleY = 1f
                            },
                    ) {
                        val seriesInteraction = remember { MutableInteractionSource() }
                        val seriesPressed by seriesInteraction.collectIsPressedAsState()
                        val seriesBtnScale by animateFloatAsState(
                            targetValue = if (seriesPressed) 0.90f else 1f,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
                            label = "sharedStatsSeriesBtnScale",
                        )
                        val pillFill by animateColorAsState(
                            targetValue = if (host.tab2GroupBySeries) palette.primary.copy(alpha = 0.88f) else Color.Transparent,
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                            label = "sharedStatsSeriesPillFill",
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(34.dp)
                                .graphicsLayer {
                                    scaleX = seriesBtnScale
                                    scaleY = seriesBtnScale
                                }
                                .clip(CircleShape)
                                .background(pillFill)
                                .then(
                                    if (statsRightClickableState.value && !isStatsAnnotationsWall) {
                                        Modifier.clickable(
                                            interactionSource = seriesInteraction,
                                            indication = null,
                                            role = Role.Button,
                                            onClickLabel = if (host.tab2GroupBySeries) "按系列合并" else "按单本展示",
                                            onClick = {
                                                if (visibleState.value && activeChromeTabState.value == 2 && resolveRightTabWeight(2) > 0.6f) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (!powerSave) {
                                                        capsuleScope.launch {
                                                            rightLandBounceScale.snapTo(0.92f)
                                                            rightLandBounceScale.animateTo(
                                                                targetValue = 1f,
                                                                animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
                                                                initialVelocity = 1.1f,
                                                            )
                                                        }
                                                    }
                                                    host.tab2OnToggleSeries?.invoke()
                                                }
                                            },
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 10.dp),
                        ) {
                            AnimatedContent(
                                targetState = host.tab2GroupBySeries,
                                transitionSpec = {
                                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.86f, animationSpec = spring(0.76f, 460f))) togetherWith
                                        (fadeOut(tween(120)) + scaleOut(targetScale = 0.86f))
                                },
                                label = "sharedStatsSeriesToggleContent",
                            ) { isSeries ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isSeries) Icons.Rounded.Layers else Icons.AutoMirrored.Rounded.MenuBook,
                                        contentDescription = null,
                                        tint = if (isSeries) Color.White else tab2PrimaryInk.copy(alpha = 0.90f),
                                        modifier = Modifier.size(14.5.dp),
                                    )
                                    Text(
                                        text = if (isSeries) "按系列" else "按单本",
                                        color = if (isSeries) Color.White else tab2PrimaryInk,
                                        style = statsToggleTextStyle,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .width(1.dp)
                                .height(14.dp)
                                .background(tab2DividerColor),
                        )

                        val exportInteraction = remember { MutableInteractionSource() }
                        val exportPressed by exportInteraction.collectIsPressedAsState()
                        val exportBtnScale by animateFloatAsState(
                            targetValue = if (exportPressed) 0.86f else 1f,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
                            label = "sharedStatsExportBtnScale",
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .graphicsLayer {
                                    scaleX = exportBtnScale
                                    scaleY = exportBtnScale
                                }
                                .then(
                                    if (statsRightClickableState.value && !isStatsAnnotationsWall) {
                                        Modifier.clickable(
                                            interactionSource = exportInteraction,
                                            indication = null,
                                            enabled = host.tab2CanExport,
                                            role = Role.Button,
                                            onClickLabel = "导出画框海报",
                                            onClick = {
                                                if (visibleState.value && activeChromeTabState.value == 2 && resolveRightTabWeight(2) > 0.6f) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    host.tab2OnClickExport?.invoke()
                                                }
                                            },
                                        )
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                tint = if (host.tab2CanExport) tab2PrimaryInk.copy(alpha = 0.90f) else tab2PrimaryInk.copy(alpha = 0.34f),
                                modifier = Modifier.size(17.5.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    val webDavMenuItems = remember(homeSearchFlipHost, haptics) {
        listOf(
            VitroGlassPopoverItem(
                label = "上传到 WebDAV",
                icon = Icons.Rounded.CloudUpload,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    homeSearchFlipHost?.onSyncUpload?.invoke()
                },
            ),
            VitroGlassPopoverItem(
                label = "从 WebDAV 下载",
                icon = Icons.Rounded.CloudDownload,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    homeSearchFlipHost?.onSyncDownload?.invoke()
                },
            ),
        )
    }
    if (showWebDavMenu || webDavMenuPresenting) {
        val anchorShowUpdates = homeSearchFlipHost?.anyOnlineExtensionEnabled == true
        val anchorNormalInk = if (useTab0WashInk) tab0Wash.inkPrimary else palette.text
        val anchorAccentInk = if (isLight) {
            if (useTab0WashInk) com.squartor.reader.ui.glass.ios27TopBarIndicatorDotColor(palette) else palette.primary
        } else {
            lerpColor(palette.primarySoft, Color.White, 0.10f)
        }
        val anchorUpdatesTint = if ((homeSearchFlipHost?.comicUpdatesCountState?.intValue ?: 0) > 0) anchorAccentInk else anchorNormalInk
        val anchorWebDavTint = if (homeSearchFlipHost?.isSyncingState?.value == true || showWebDavMenu) anchorAccentInk else anchorNormalInk
        val webDavMenuPalette = remember(palette, useTab0WashInk, tab0Wash) {
            if (!useTab0WashInk) {
                palette
            } else {
                palette.copy(
                    primary = lerpColor(Color.White, palette.primary, 0.34f),
                    text = tab0Wash.inkPrimary,
                    muted = tab0Wash.inkSecondary,
                )
            }
        }
        val webDavMenuTint = remember(useTab0WashInk, tab0Wash, readingStyle.glassBlurLevel, isLight, readingStyle) {
            if (useTab0WashInk) {
                tab0Wash.glassTintForBlur(readingStyle.glassBlurLevel, readingStyle.activeWaterfallFilter(isLight))
            } else {
                Color.Unspecified
            }
        }
        val webDavMenuTextShadow = remember(useTab0WashInk, tab0Wash) {
            if (useTab0WashInk) washLegibleTextShadow(tab0Wash, subtle = true) else null
        }
        VitroGlassPopoverMenu(
            visible = showWebDavMenu,
            anchorBoundsInRoot = webDavAnchorBoundsState.value,
            items = webDavMenuItems,
            palette = webDavMenuPalette,
            onDismiss = { showWebDavMenu = false },
            backdrop = webDavPopoverBackdrop ?: chromeBackdrop,
            width = 188.dp,
            anchorCornerDp = 22.dp,
            anchorPortal = host.rightForegroundPortal,
            tintOverride = webDavMenuTint,
            saturationOverride = if (useTab0WashInk) 1.03f else Float.NaN,
            textShadow = webDavMenuTextShadow,
            anchorContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    if (anchorShowUpdates) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Update,
                                contentDescription = null,
                                tint = anchorUpdatesTint,
                                modifier = Modifier.size(19.5.dp),
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(40.dp),
                    ) {
                        val anchorFailInk = if (isLight) Color(0xFFD97706) else Color(0xFFFBBF24)
                        val anchorSuccessInk = if (isLight) Color(0xFF16A34A) else Color(0xFF34D399)
                        val anchorSyncVisualState = when {
                            homeSearchFlipHost?.isSyncingState?.value == true -> 1
                            homeSearchFlipHost?.isSyncFailedState?.value == true -> 2
                            homeSearchFlipHost?.isSyncSuccessState?.value == true -> 3
                            else -> 0
                        }
                        AnimatedContent(
                            targetState = anchorSyncVisualState,
                            transitionSpec = {
                                (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                    scaleIn(initialScale = 0.68f, animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f))) togetherWith
                                    (fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                        scaleOut(targetScale = 0.72f, animationSpec = tween(150, easing = FastOutSlowInEasing)))
                            },
                            label = "webDavPopoverAnchorSyncIcon",
                        ) { syncState ->
                            when (syncState) {
                                1 -> CircularProgressIndicator(
                                    color = anchorWebDavTint,
                                    trackColor = anchorWebDavTint.copy(alpha = 0.22f),
                                    strokeWidth = 2.dp,
                                    strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
                                    modifier = Modifier.size(17.dp),
                                )
                                2 -> Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = anchorFailInk,
                                    modifier = Modifier.size(19.5.dp),
                                )
                                3 -> Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = anchorSuccessInk,
                                    modifier = Modifier.size(20.dp),
                                )
                                else -> Icon(
                                    imageVector = Icons.Rounded.CloudSync,
                                    contentDescription = null,
                                    tint = anchorWebDavTint,
                                    modifier = Modifier.size(19.5.dp),
                                )
                            }
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(40.dp),
                    ) {
                        SharedThemeOrbIcon(
                            mode = orbIconMode,
                            tint = anchorNormalInk,
                        )
                    }
                }
            },
            onPresentingChanged = { presenting ->
                webDavMenuPresenting = presenting
                if (!presenting) {
                    webDavMenuOrbVisState.floatValue = 1f
                }
            },
            onOrbVisibilityChanged = { vis ->
                webDavMenuOrbVisState.floatValue = vis
            },
        )
    }
}

@Composable
private fun Tab0FrontIconPillButton(
    contentDescription: String,
    isLight: Boolean,
    clickableEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
        label = "tab0FrontPillBtnScale",
    )
    val pressHaloAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(durationMillis = 90),
        label = "tab0FrontPillBtnHalo",
    )
    val haloColor = if (isLight) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.14f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 40.dp, height = 40.dp)
            .clip(CircleShape)
            .drawBehind {
                if (pressHaloAlpha > 0.01f) {
                    drawCircle(color = haloColor.copy(alpha = haloColor.alpha * pressHaloAlpha))
                }
            }
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(
                if (clickableEnabled) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = contentDescription,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        content()
    }
}

@Composable
internal fun SharedThemeOrbIcon(
    mode: SharedThemeOrbMode,
    tint: Color,
) {
    AnimatedContent(
        targetState = mode,
        transitionSpec = {
            (fadeIn(animationSpec = tween(durationMillis = 110)) +
                scaleIn(
                    initialScale = 0.72f,
                    animationSpec = spring(dampingRatio = 0.52f, stiffness = 520f),
                ))
                .togetherWith(
                    fadeOut(animationSpec = tween(durationMillis = 80)) +
                        scaleOut(
                            targetScale = 0.72f,
                            animationSpec = tween(durationMillis = 80),
                        ),
                )
        },
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(20.dp),
        label = "sharedThemeOrbIcon",
    ) { currentMode ->
        when (currentMode) {
            SharedThemeOrbMode.System -> {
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
                        color = tint,
                        startAngle = 90f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = arcTopLeft,
                        size = arcSize,
                    )
                    drawCircle(
                        color = tint,
                        radius = ringRadius,
                        center = center,
                        style = Stroke(width = strokePx),
                    )
                }
            }

            SharedThemeOrbMode.Light -> {
                Icon(
                    imageVector = Icons.Outlined.LightMode,
                    contentDescription = "深浅色：浅色",
                    tint = tint,
                    modifier = Modifier.size(19.5.dp),
                )
            }

            SharedThemeOrbMode.Dark -> {
                Icon(
                    imageVector = Icons.Outlined.DarkMode,
                    contentDescription = "深浅色：深色",
                    tint = tint,
                    modifier = Modifier.size(19.5.dp),
                )
            }
        }
    }
}
