package com.squartor.reader

import android.view.Choreographer
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.util.lerp
import com.squartor.reader.ui.glass.computeLightColorWashPalette
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.washLegibleTextShadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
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
import com.squartor.reader.ui.glass.rememberIos27Glass
import io.github.itshedimisawi.vitro.GlassBackdrop
import com.squartor.reader.ui.screens.ShelfActionPillItem
import com.squartor.reader.ui.screens.SettingsHeroTheme
import com.squartor.reader.ui.screens.ShelfUnifiedActionPillButton
import com.squartor.reader.ui.screens.StatsGranularity

/**
 * Computes the Tab 2 Photo-Wall adaptive overlay weight (`veil`, `lightStatsRimBrush` / `darkStatsRimBrush`).
 * Strictly `0f` when viewing `AnnotationsWall` (`annotationsWallFraction == 1f`) OR when the PosterWall is
 * empty (`hasPosterWallContent == false`) so TopLeft & TopRight capsules match Shelf (Tab 1)'s pure glossy
 * Liquid Glass sheen 1:1 with zero matte haze or dark embossed border.
 */
internal fun resolveTab2PhotoWallOverlayWeight(
    tab2Weight: Float,
    annotationsWallFraction: Float,
    hasPosterWallContent: Boolean = true,
): Float = if (!hasPosterWallContent) {
    0f
} else {
    (tab2Weight.coerceIn(0f, 1f) * (1f - annotationsWallFraction.coerceIn(0f, 1f))).coerceIn(0f, 1f)
}

/**
 * Atomic Tab 2 TopLeft title + badge snapshot so `统计 | 本周 · 48分钟` and `标注 | N 条 · M 本书`
 * (or compact `标注` when empty) never mix mid-flip across `PosterWall ↔ AnnotationsWall`.
 */
@Immutable
internal data class Tab2TopLeftLabelState(
    val isAnnotationsWall: Boolean,
    val title: String,
    val primaryBadge: String,
    val secondaryBadge: String,
)

internal fun resolveTab2TopLeftLabelState(
    isAnnotationsWall: Boolean,
    periodLabel: String,
    durationShort: String,
    annotationsBadge: String,
): Tab2TopLeftLabelState = if (isAnnotationsWall) {
    Tab2TopLeftLabelState(
        isAnnotationsWall = true,
        title = "标注",
        primaryBadge = periodLabel.ifBlank { "本周" },
        secondaryBadge = "",
    )
} else {
    Tab2TopLeftLabelState(
        isAnnotationsWall = false,
        title = "统计",
        primaryBadge = periodLabel.ifBlank { "本周" },
        secondaryBadge = "· ${durationShort.ifBlank { "0分钟" }}",
    )
}

/**
 * Isolated leaf composable for the persistent top-left title pill across `在读 (0) ↔ 书架 (1) ↔ 统计 (2)`:
 * - Uses 3 independent per-tab weight animatables so direct jumps (`0 ↔ 2`) NEVER flash intermediate Tab 1,
 *   and directional slide offsets (`morphDir`) always align with horizontal page motion.
 * - During width morphs, Vitro `GlassNode` stays locked at `max(startW, targetW)` while GPU `graphicsLayer`
 *   hardware-clips via [LeftAnchoredCapsuleShape] (0 layout resizes, 0 Vitro FBO / Skia Scratch RT churn);
 *   once settled (`+80ms` idle), width matches exact target 1:1 for native 360° specular rim lighting.
 */
@Composable
internal fun SharedTopLeftTitlePill(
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
    tab0FrontVisibleWidthPxState: androidx.compose.runtime.MutableFloatState? = null,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()
    val leftCapsuleBackdrop = com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop(chromeBackdrop)
    val windowWidthPx = LocalWindowInfo.current.containerSize.width.toFloat()
        .takeIf { it > 0f } ?: with(density) { 390.dp.toPx() }

    val isSelectionMode by remember(activeChromeTabState, host) {
        derivedStateOf { activeChromeTabState.value == 1 && host.tab1IsSelectionMode }
    }
    val statsAdaptiveChrome = com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost.current
    val isStatsAnnotationsWall = statsAdaptiveChrome?.wallFaceState?.value ==
        com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
    val isStatsBackVisualActive by remember(statsAdaptiveChrome, isStatsAnnotationsWall) {
        derivedStateOf {
            (statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                ?: if (isStatsAnnotationsWall) 1f else 0f) >= 0.50f
        }
    }
    val tab2SeriesTitle = host.tab2ActiveSeriesTitle
    // Retain last non-null series title & volume count while crossfading out (`1f -> 0f`)
    // so exiting a series NEVER flashes `<  | 0卷` for 1-2 frames!
    val retainedSeriesRef = remember {
        object {
            var title: String = ""
            var volumeCount: Int = 0
        }
    }
    if (tab2SeriesTitle != null) {
        retainedSeriesRef.title = tab2SeriesTitle
        retainedSeriesRef.volumeCount = host.tab2ActiveSeriesVolumeCount
    }
    val displayTab2SeriesTitle = tab2SeriesTitle ?: retainedSeriesRef.title
    val displayTab2SeriesVolCount = if (tab2SeriesTitle != null) host.tab2ActiveSeriesVolumeCount else retainedSeriesRef.volumeCount
    val isStatsSeriesMode by remember(activeChromeTabState, host, statsAdaptiveChrome) {
        derivedStateOf {
            activeChromeTabState.value == 2 &&
                statsAdaptiveChrome?.wallFaceState?.value != com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall &&
                host.tab2ActiveSeriesTitle != null
        }
    }
    val homeSearchFlipHostForDrill = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
    val tab0DrillTitle = homeSearchFlipHostForDrill?.drillDownTitleState?.value
    val retainedComicDrillRef = remember {
        object {
            var title: String = ""
            var count: Int = 0
            var subtitle: String? = null
        }
    }
    if (tab0DrillTitle != null) {
        retainedComicDrillRef.title = tab0DrillTitle
        retainedComicDrillRef.count = homeSearchFlipHostForDrill.drillDownCountState.intValue
        retainedComicDrillRef.subtitle = homeSearchFlipHostForDrill.drillDownSubtitleState.value
    }
    val displayTab0DrillTitle = tab0DrillTitle ?: retainedComicDrillRef.title
    val displayTab0DrillCount = if (tab0DrillTitle != null) homeSearchFlipHostForDrill.drillDownCountState.intValue else retainedComicDrillRef.count
    val displayTab0DrillSubtitle = if (tab0DrillTitle != null) homeSearchFlipHostForDrill.drillDownSubtitleState.value else retainedComicDrillRef.subtitle
    val tab0DrillCountText = displayTab0DrillSubtitle?.takeIf { it.isNotBlank() }
        ?: if (displayTab0DrillCount > 0) "${displayTab0DrillCount}本" else ""
    val isComicDrillMode by remember(activeChromeTabState, homeSearchFlipHostForDrill) {
        derivedStateOf {
            activeChromeTabState.value == 0 &&
                homeSearchFlipHostForDrill?.isSearchFaceState?.value == true &&
                homeSearchFlipHostForDrill.drillDownTitleState.value != null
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
    val homeBrowseMode = homeSearchFlipHost?.browseModeState?.value
        ?: com.squartor.reader.ui.screens.OnlineBrowseMode.Comic
    val homeSearchTitle = if (homeBrowseMode == com.squartor.reader.ui.screens.OnlineBrowseMode.Comic) {
        "漫画"
    } else {
        "轻小说"
    }
    val homeSearchSubtitle = homeSearchFlipHost?.selectedSourceLabelState?.value?.ifBlank { "全部书源" } ?: "全部书源"
    val usesGlassSurface = LocalSurfaceMaterialMode.current.usesRealtimeBackdrop && !powerSave
    val useTab0WashInk = isLight && usesGlassSurface &&
        com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
        com.squartor.reader.ui.glass.LabWaterfallMode.Off
    val hasPosterWallContent = statsAdaptiveChrome?.hasPosterWallContentState?.value ?: false
    val isStatsCleanCanvas = isStatsBackVisualActive || !hasPosterWallContent
    // Use discrete target polarity in composition (text already crossfades cleanly via AnimatedContent);
    // drawBehind still samples tab2LightFracAnim / annotationsWallFracAnim smoothly at 144Hz with 0 recompositions!
    val tab2LightFrac = when {
        !usesGlassSurface -> if (isLight) 1f else 0f
        isStatsCleanCanvas -> if (isLight) 1f else 0f
        else -> if (host.tab2TopIsLightState.value) 1f else 0f
    }
    val tab2AnnotFrac = if (isStatsCleanCanvas) 1f else 0f
    val tab0Wash = remember(palette.primary) { computeLightColorWashPalette(palette.primary) }
    val tab0PrimaryInk = if (useTab0WashInk) tab0Wash.inkPrimary else palette.text
    val tab0SubInk = if (useTab0WashInk) tab0Wash.inkSecondary else palette.text.copy(alpha = if (isLight) 0.74f else 0.82f)
    val tab0DividerColor = if (useTab0WashInk) Color.White.copy(alpha = 0.34f) else palette.text.copy(alpha = if (isLight) 0.18f else 0.22f)
    val tab0ChevronInk = if (useTab0WashInk) tab0Wash.inkSecondary.copy(alpha = 0.90f) else palette.text.copy(alpha = if (isLight) 0.68f else 0.72f)
    val tab01PrimaryInk = palette.text
    val tab01SubInk = palette.text.copy(alpha = if (isLight) 0.84f else 0.82f)
    val tab01DividerColor = palette.text.copy(alpha = if (isLight) 0.20f else 0.22f)
    val tab01ChevronInk = palette.text.copy(alpha = if (isLight) 0.68f else 0.72f)
    val tab2PosterPrimaryInk = lerpColor(Color.White, Color(0xFF151720), tab2LightFrac)
    val tab2PosterSubInk = lerpColor(Color.White.copy(alpha = 0.84f), Color(0xFF4B4F5E), tab2LightFrac)
    val tab2PosterDividerColor = lerpColor(Color.White.copy(alpha = 0.24f), Color.Black.copy(alpha = 0.14f), tab2LightFrac)
    val tab2PosterChevronInk = tab2PosterSubInk.copy(alpha = 0.85f)
    val tab2PrimaryInk = lerpColor(tab2PosterPrimaryInk, tab01PrimaryInk, tab2AnnotFrac)
    val tab2SubInk = lerpColor(tab2PosterSubInk, tab01SubInk, tab2AnnotFrac)
    val tab2DividerColor = lerpColor(tab2PosterDividerColor, tab01DividerColor, tab2AnnotFrac)
    val tab2ChevronInk = lerpColor(tab2PosterChevronInk, tab01ChevronInk, tab2AnnotFrac)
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

    val defaultIndicatorDot = com.squartor.reader.ui.glass.ios27TopBarIndicatorDotColor(palette)
    val tab0DotAccent = host.tab0AccentColor.takeIf { it != Color.Unspecified } ?: defaultIndicatorDot
    val tab1DotAccent = host.tab1AccentColor.takeIf { it != Color.Unspecified } ?: defaultIndicatorDot
    val tab2PosterDotAccent = host.tab2AccentColor.takeIf { it != Color.Unspecified }
        ?: lerpColor(palette.primarySoft, defaultIndicatorDot, tab2LightFrac)
    val tab2DotAccent = lerpColor(tab2PosterDotAccent, defaultIndicatorDot, tab2AnnotFrac)

    val tab0FrontBadge = if (!host.tab0Collapsed) {
        host.tab0BadgeText?.takeIf { it.isNotBlank() } ?: "背景滤镜"
    } else {
        null
    }
    val tab0Badge = if (isHomeSearchFace) {
        homeSearchSubtitle
    } else {
        tab0FrontBadge
    }
    val tab1Badge = host.tab1ShelfLabel.takeIf { it.isNotBlank() } ?: "默认书架"
    val capsuleContext = LocalContext.current
    val defaultTab3VersionBadge = remember(capsuleContext) { "v${resolveAppVersionName(capsuleContext)}" }
    val tab3Badge = host.tab3VersionBadge.ifBlank { defaultTab3VersionBadge }
    val sameBadge = tab0Badge != null && tab0Badge == tab1Badge
    val selectionTitle = "已选 ${host.tab1SelectedCount} 本"
    val tab2PosterLabelState = resolveTab2TopLeftLabelState(
        isAnnotationsWall = false,
        periodLabel = host.tab2PeriodLabel,
        durationShort = host.tab2DurationShort,
        annotationsBadge = "",
    )
    val tab2AnnotLabelState = resolveTab2TopLeftLabelState(
        isAnnotationsWall = true,
        periodLabel = host.tab2PeriodLabel,
        durationShort = host.tab2DurationShort,
        annotationsBadge = statsAdaptiveChrome?.annotationsSummaryBadgeState?.value.orEmpty(),
    )
    val tab2SeriesVolText = "${displayTab2SeriesVolCount}卷"

    val baseTextStyle = LocalTextStyle.current
    val tab0Halo = remember(useTab0WashInk, isLight, tab0Wash) {
        when {
            useTab0WashInk -> washLegibleTextShadow(tab0Wash, subtle = true)
            isLight -> null
            else -> com.squartor.reader.ui.glass.glassLegibleTextShadow(isLight = false, subtle = true)
        }
    }
    val tab01Halo = remember(usesGlassSurface, isLight) {
        if (!usesGlassSurface && isLight) null else com.squartor.reader.ui.glass.glassLegibleTextShadow(isLight = isLight, subtle = true)
    }
    val tab0TitleStyle = remember(baseTextStyle, tab0Halo) {
        baseTextStyle.merge(
            TextStyle(
                fontSize = 19.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                shadow = tab0Halo,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
    val titleStyle = remember(baseTextStyle, tab01Halo) {
        baseTextStyle.merge(
            TextStyle(
                fontSize = 19.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                shadow = tab01Halo,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
    val tab0BadgeStyle = remember(baseTextStyle, tab0Halo) {
        baseTextStyle.merge(
            TextStyle(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                shadow = tab0Halo,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
    val badgeStyle = remember(baseTextStyle, tab01Halo) {
        baseTextStyle.merge(
            TextStyle(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                shadow = tab01Halo,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
    val sharedBadgeMorphStyle = remember(baseTextStyle) {
        baseTextStyle.merge(
            TextStyle(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
    val statsPeriodStyle = remember(baseTextStyle) {
        baseTextStyle.merge(
            TextStyle(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
    val statsDurStyle = remember(baseTextStyle) {
        baseTextStyle.merge(
            TextStyle(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
    val seriesTitleStyle = remember(baseTextStyle) {
        baseTextStyle.merge(
            TextStyle(
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }

    val minPillPx = with(density) { topPillHeight.toPx().coerceAtLeast(1f) }
    val slideSpanPx = with(density) { 10.dp.toPx() }
    val chevronSlidePx = with(density) { 6.dp.toPx() }
    val maxBadgeWidthPx = with(density) { 112.dp.roundToPx() }
    val maxTab2LeftWidthPx = (windowWidthPx - with(density) { (40.dp + 8.dp + 122.dp).toPx() })
        .coerceAtLeast(with(density) { 160.dp.toPx() })
    val maxTab0SearchLeftWidthPx = (windowWidthPx - with(density) { (40.dp + 12.dp + 132.dp).toPx() })
        .coerceAtLeast(with(density) { 156.dp.toPx() })

    val measuredLayout = remember(
        textMeasurer,
        density,
        titleStyle,
        badgeStyle,
        statsPeriodStyle,
        statsDurStyle,
        seriesTitleStyle,
        tab0Badge,
        tab1Badge,
        tab3Badge,
        selectionTitle,
        tab2PosterLabelState,
        tab2AnnotLabelState,
        isStatsAnnotationsWall,
        isHomeSearchFace,
        homeSearchTitle,
        homeSearchSubtitle,
        tab2SeriesTitle,
        displayTab2SeriesTitle,
        tab2SeriesVolText,
        tab0DrillTitle,
        displayTab0DrillTitle,
        tab0DrillCountText,
        minPillPx,
        maxBadgeWidthPx,
        maxTab2LeftWidthPx,
        maxTab0SearchLeftWidthPx,
    ) {
        val startPadPx = with(density) { 15.5.dp.toPx() }
        val dotClusterPx = with(density) { (7.dp + 7.5.dp).toPx() }
        val dividerClusterPx = with(density) { (8.dp + 1.dp + 8.dp).toPx() }
        val chevronClusterPx = with(density) { (3.dp + 16.dp).toPx() }
        val statsChevronClusterPx = with(density) { (2.dp + 16.dp).toPx() }
        val endPadPlainPx = with(density) { 15.5.dp.toPx() }
        val endPadChevronPx = with(density) { 11.dp.toPx() }

        val title0W = textMeasurer.measure("在读", style = titleStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        val title1W = textMeasurer.measure("书架", style = titleStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        val title2W = textMeasurer.measure("统计", style = titleStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        val title3W = textMeasurer.measure("设置", style = titleStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        val titleSlotW = maxOf(title0W, title1W, title2W, title3W)
        val titleSearchW = textMeasurer.measure(homeSearchTitle, style = titleStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        val tab0SearchTitleW = maxOf(titleSlotW, titleSearchW)
        val tab0TrailPx = chevronClusterPx + endPadChevronPx
        val tab0SearchFixedPx = startPadPx + dotClusterPx + tab0SearchTitleW + dividerClusterPx + tab0TrailPx + 2f
        val maxSearchBadgeWidthPx = (maxTab0SearchLeftWidthPx - tab0SearchFixedPx)
            .roundToInt()
            .coerceIn(with(density) { 44.dp.roundToPx() }, maxBadgeWidthPx)

        val badge0FrontW = tab0FrontBadge?.let {
            textMeasurer.measure(
                text = it,
                style = badgeStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = maxBadgeWidthPx),
            ).size.width.toFloat()
        } ?: 0f
        val badge0SearchW = textMeasurer.measure(
            text = homeSearchSubtitle,
            style = badgeStyle,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = maxSearchBadgeWidthPx),
        ).size.width.toFloat()
        val badge1W = textMeasurer.measure(
            text = tab1Badge,
            style = badgeStyle,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = maxBadgeWidthPx),
        ).size.width.toFloat()
        val selectionW = textMeasurer.measure(
            text = selectionTitle,
            style = titleStyle,
            maxLines = 1,
            softWrap = false,
        ).size.width.toFloat()

        val posterPeriodW = textMeasurer.measure(tab2PosterLabelState.primaryBadge, style = statsPeriodStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        val posterDurW = if (tab2PosterLabelState.secondaryBadge.isNotEmpty()) {
            textMeasurer.measure(tab2PosterLabelState.secondaryBadge, style = statsDurStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        } else {
            0f
        }
        val posterGapPx = if (tab2PosterLabelState.secondaryBadge.isNotEmpty()) with(density) { 3.dp.toPx() } else 0f
        val tab2PosterW = (startPadPx + dotClusterPx + titleSlotW + dividerClusterPx +
            posterPeriodW + posterGapPx + posterDurW + statsChevronClusterPx + endPadChevronPx + 2f)
            .coerceIn(minPillPx, maxTab2LeftWidthPx)
        val hasAnnotBadge = tab2AnnotLabelState.primaryBadge.isNotEmpty()
        val annotBadgeW = if (hasAnnotBadge) {
            textMeasurer.measure(tab2AnnotLabelState.primaryBadge, style = statsPeriodStyle, maxLines = 1, softWrap = false).size.width.toFloat()
        } else {
            0f
        }
        val tab2AnnotW = (startPadPx + dotClusterPx + titleSlotW +
            (if (hasAnnotBadge) dividerClusterPx + annotBadgeW + statsChevronClusterPx else 0f) +
            endPadChevronPx + 2f)
            .coerceIn(minPillPx, maxTab2LeftWidthPx)
        val tab2NormalW = if (isStatsAnnotationsWall) tab2AnnotW else tab2PosterW

        val tab2SeriesW = if (displayTab2SeriesTitle.isNotEmpty()) {
            val sTitleW = textMeasurer.measure(displayTab2SeriesTitle, style = seriesTitleStyle, maxLines = 1, softWrap = false).size.width.toFloat()
            val sVolW = textMeasurer.measure(tab2SeriesVolText, style = statsPeriodStyle, maxLines = 1, softWrap = false).size.width.toFloat()
            val seriesFixedPx = with(density) { (15.dp + 20.dp + 4.dp + 7.dp + 1.dp + 7.dp + 12.dp).toPx() }
            (seriesFixedPx + sTitleW + sVolW + 2f).coerceIn(minPillPx, maxTab2LeftWidthPx)
        } else {
            tab2NormalW
        }
        val tab0DrillW = if (displayTab0DrillTitle.isNotEmpty()) {
            val dTitleW = textMeasurer.measure(displayTab0DrillTitle, style = seriesTitleStyle, maxLines = 1, softWrap = false).size.width.toFloat()
            val hasCountSegment = tab0DrillCountText.isNotEmpty()
            val dCountW = if (hasCountSegment) {
                textMeasurer.measure(tab0DrillCountText, style = statsPeriodStyle, maxLines = 1, softWrap = false).size.width.toFloat()
            } else {
                0f
            }
            val drillFixedPx = with(density) {
                if (hasCountSegment) {
                    (15.dp + 20.dp + 4.dp + 7.dp + 1.dp + 7.dp + 12.dp).toPx()
                } else {
                    (15.dp + 20.dp + 4.dp + 15.dp).toPx()
                }
            }
            (drillFixedPx + dTitleW + dCountW + 2f).coerceIn(minPillPx, minOf(maxTab2LeftWidthPx, maxTab0SearchLeftWidthPx))
        } else {
            tab2NormalW
        }

        val tab0FrontW = (startPadPx + dotClusterPx + titleSlotW +
            (if (tab0FrontBadge != null) dividerClusterPx + badge0FrontW else 0f) +
            tab0TrailPx + 2f).coerceAtLeast(minPillPx)
        val tab0SearchW = (tab0SearchFixedPx + badge0SearchW)
            .coerceIn(minPillPx, maxTab0SearchLeftWidthPx)
        val tab0W = if (isHomeSearchFace) tab0SearchW else tab0FrontW
        val tab1W = (startPadPx + dotClusterPx + titleSlotW +
            dividerClusterPx + badge1W + chevronClusterPx +
            endPadChevronPx + 2f).coerceAtLeast(minPillPx)
        val badge3W = textMeasurer.measure(
            text = tab3Badge,
            style = badgeStyle,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = maxBadgeWidthPx),
        ).size.width.toFloat()
        val tab3W = (startPadPx + dotClusterPx + titleSlotW +
            dividerClusterPx + badge3W + endPadPlainPx + 2f).coerceAtLeast(minPillPx)
        val selW = (startPadPx + selectionW + endPadPlainPx + 2f).coerceAtLeast(minPillPx)

        floatArrayOf(
            tab0W,
            tab1W,
            selW,
            tab2NormalW,
            tab2SeriesW,
            titleSlotW,
            maxOf(tab0FrontW, tab0SearchW, tab1W, tab2PosterW, tab2AnnotW, tab3W),
            tab3W,
            tab0SearchTitleW,
            tab0FrontW,
            tab0SearchW,
            tab2PosterW,
            tab2AnnotW,
            tab0DrillW,
            maxSearchBadgeWidthPx.toFloat(),
        )
    }
    val tab0WidthPx = measuredLayout[0]
    val tab1WidthPx = measuredLayout[1]
    val selectionWidthPx = measuredLayout[2]
    val tab2NormalWidthPx = measuredLayout[3]
    val tab2SeriesWidthPx = measuredLayout[4]
    val titleSlotDp = with(density) { measuredLayout[5].toDp() }
    val maxBrowseWidthPxInt = measuredLayout[6].roundToInt()
    val tab3WidthPx = measuredLayout[7]
    val tab0SearchTitleSlotDp = with(density) { measuredLayout[8].toDp() }
    val tab0FrontWidthPx = measuredLayout[9]
    if (tab0FrontVisibleWidthPxState != null) {
        SideEffect {
            if (abs(tab0FrontVisibleWidthPxState.floatValue - tab0FrontWidthPx) > 0.5f) {
                tab0FrontVisibleWidthPxState.floatValue = tab0FrontWidthPx
            }
        }
    }
    val tab0SearchWidthPx = measuredLayout[10]
    val tab2PosterWidthPx = measuredLayout[11]
    val tab2AnnotWidthPx = measuredLayout[12]
    val tab0DrillWidthPx = measuredLayout[13]
    val maxSearchBadgeDp = with(density) { measuredLayout[14].toDp() }

    val latestTab0WidthPx = rememberUpdatedState(tab0WidthPx)
    val latestTab1WidthPx = rememberUpdatedState(tab1WidthPx)
    val latestSelectionWidthPx = rememberUpdatedState(selectionWidthPx)
    val latestTab2NormalWidthPx = rememberUpdatedState(tab2NormalWidthPx)
    val latestTab2SeriesWidthPx = rememberUpdatedState(tab2SeriesWidthPx)
    val latestTab0DrillWidthPx = rememberUpdatedState(tab0DrillWidthPx)
    val latestTab3WidthPx = rememberUpdatedState(tab3WidthPx)
    val latestIsSelectionMode = rememberUpdatedState(isSelectionMode)
    val latestIsStatsSeriesMode = rememberUpdatedState(isStatsSeriesMode)
    val latestIsComicDrillMode = rememberUpdatedState(isComicDrillMode)

    val leftTargetWidthPxState = remember(activeChromeTabState) {
        derivedStateOf {
            when {
                latestIsSelectionMode.value -> latestSelectionWidthPx.value
                latestIsStatsSeriesMode.value -> latestTab2SeriesWidthPx.value
                latestIsComicDrillMode.value -> latestTab0DrillWidthPx.value
                activeChromeTabState.value == 3 -> latestTab3WidthPx.value
                activeChromeTabState.value == 2 -> latestTab2NormalWidthPx.value
                activeChromeTabState.value == 1 -> latestTab1WidthPx.value
                else -> latestTab0WidthPx.value
            }
        }
    }

    // Seed initial leftWidthPx once synchronously before first frame WITHOUT subscribing composition to
    // 144Hz spring ticks (previously reading leftWidthPx.value here recomposed all 1,719 lines every frame!).
    if (Snapshot.withoutReadObservation { springDriver.leftWidthPx.value } <= 0.5f) {
        springDriver.leftWidthPx.snapTo(Snapshot.withoutReadObservation { leftTargetWidthPxState.value })
    }

    val selectionMorphAnim = remember { Animatable(if (isSelectionMode) 1f else 0f) }
    val statsSeriesMorphAnim = remember { Animatable(if (isStatsSeriesMode) 1f else 0f) }
    val comicDrillMorphAnim = remember { Animatable(if (isComicDrillMode) 1f else 0f) }
    val morphDirectionState = remember { mutableIntStateOf(1) }
    // Permanently monotonic locked Vitro width initialized to max(tab0, tab1, tab2) so >1.5s real-human
    // dwells NEVER shrink and reallocate Vitro's GlassNode FBO on the next tab tap!
    var lockedCapsuleWidthPx by remember {
        mutableFloatStateOf(
            maxOf(measuredLayout[6], Snapshot.withoutReadObservation { leftTargetWidthPxState.value }),
        )
    }

    fun leftNormalWidthForTab(tab: Int): Float = when (tab) {
        3 -> latestTab3WidthPx.value
        2 -> latestTab2NormalWidthPx.value
        1 -> latestTab1WidthPx.value
        else -> latestTab0WidthPx.value
    }

    fun isLeftPagerChromeMorph(): Boolean {
        if (powerSave || latestIsSelectionMode.value || latestIsStatsSeriesMode.value) return false
        val fromT = transitionFromTabState.value
        val toT = transitionToTabState.value
        return isTabPagerTransitioningState.value && fromT in 0..3 && toT in 0..3 && fromT != toT
    }

    fun isLeftEnteringChromeFromSettings(): Boolean = false

    val latestTab0FrontWidthPx = rememberUpdatedState(tab0FrontWidthPx)
    val latestTab0SearchWidthPx = rememberUpdatedState(tab0SearchWidthPx)
    val latestTab2PosterWidthPx = rememberUpdatedState(tab2PosterWidthPx)
    val latestTab2AnnotWidthPx = rememberUpdatedState(tab2AnnotWidthPx)

    fun resolveLeftWidthPx(): Float {
        if (isLeftPagerChromeMorph()) {
            val p = (transitionProgressState?.value ?: 1f).coerceIn(0f, 1f)
            return lerp(
                leftNormalWidthForTab(transitionFromTabState.value),
                leftNormalWidthForTab(transitionToTabState.value),
                p,
            )
        }
        val curTab = activeChromeTabState.value
        if (!powerSave && curTab == 0 && !latestIsComicDrillMode.value) {
            val isSearchFaceNow = homeSearchFlipHost?.isSearchFaceState?.value == true
            val t = homeSearchFlipHost?.flipProgressState?.floatValue ?: if (isSearchFaceNow) 1f else 0f
            val isFlipPendingOrActive = t in 0.0015f..0.9985f ||
                (isSearchFaceNow && t < 0.5f) ||
                (!isSearchFaceNow && t >= 0.5f)
            if (isFlipPendingOrActive) {
                return if (t < 0.5f) latestTab0FrontWidthPx.value else latestTab0SearchWidthPx.value
            }
        }
        if (!powerSave && curTab == 2 && !latestIsStatsSeriesMode.value) {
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
        return springDriver.leftWidthPx.value
    }

    fun resolveLeftTabWeight(tab: Int): Float {
        if (!isLeftPagerChromeMorph()) {
            val spring = when (tab) {
                0 -> springDriver.tab0Weight
                1 -> springDriver.tab1Weight
                2 -> springDriver.tab2Weight
                else -> springDriver.tab3Weight
            }
            val v = spring.value.coerceIn(0f, 1f)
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

    val leftFeatherSpanPx = with(density) { 14.dp.toPx() }
    val cachedRightFeatherBrush = remember(leftFeatherSpanPx) {
        Brush.horizontalGradient(
            0f to Color.Transparent,
            1f to Color.White,
            startX = 0f,
            endX = leftFeatherSpanPx.coerceAtLeast(1f),
        )
    }

    val statsChevronRotationState = animateFloatAsState(
        targetValue = if (host.tab2ActivityExpanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "sharedTopStatsChevronRot",
    )

    val showSelectionLayer by remember(isSelectionMode) {
        derivedStateOf { isSelectionMode || selectionMorphAnim.value > 0.005f }
    }
    val showStatsSeriesLayer by remember(isStatsSeriesMode) {
        derivedStateOf { isStatsSeriesMode || statsSeriesMorphAnim.value > 0.005f }
    }
    val showComicDrillLayer by remember(isComicDrillMode) {
        derivedStateOf { isComicDrillMode || comicDrillMorphAnim.value > 0.005f }
    }

    // Grow lockedCapsuleWidthPx monotonically (never shrink on idle timer -> 0 recompositions & 0 Vitro FBO resizes!).
    // During 0 <-> 1 <-> 2 pager slides, resolveLeftWidthPx() locks 1:1 to transitionProgressState (0 Choreographer lag!);
    // springDriver only animates intra-tab morphs (Selection Mode / Series Drill-Down / shelf label change).
    LaunchedEffect(springDriver, powerSave, isTabPagerTransitioningState, transitionFromTabState, transitionToTabState) {
        var lastHomeSearchFace = homeSearchFlipHost?.isSearchFaceState?.value == true
        var lastStatsAnnotFace = statsAdaptiveChrome?.wallFaceState?.value ==
            com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
        snapshotFlow { leftTargetWidthPxState.value }.collect { targetW ->
            val neededW = maxOf(springDriver.leftWidthPx.value, targetW, measuredLayout[6])
            if (neededW > lockedCapsuleWidthPx + 0.5f) {
                lockedCapsuleWidthPx = neededW
            }
            val startW = springDriver.leftWidthPx.value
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
            if (powerSave || isDualFaceFlipActive || isLeftPagerChromeMorph() || isLeftEnteringChromeFromSettings() || abs(startW - targetW) <= 1.5f) {
                springDriver.leftWidthPx.snapTo(targetW)
            } else {
                springDriver.leftWidthPx.animateTo(
                    newTarget = targetW,
                    stiffness = 560f,
                    dampingRatio = 1.0f,
                )
            }
        }
    }

    // Keep springDriver weights silently synced on 0 <-> 1 <-> 2 slides (1:1 driven by transitionProgressState -> 0 lag!)
    LaunchedEffect(activeChromeTabState, springDriver, powerSave) {
        var lastTab = activeChromeTabState.value
        snapshotFlow { activeChromeTabState.value }.collect { curTab ->
            val changedTab = curTab != lastTab
            if (changedTab) {
                morphDirectionState.intValue = if (curTab > lastTab) 1 else -1
                lastTab = curTab
            }
            val t0 = if (curTab == 0) 1f else 0f
            val t1 = if (curTab == 1) 1f else 0f
            val t2 = if (curTab == 2) 1f else 0f
            val t3 = if (curTab == 3) 1f else 0f
            springDriver.leftScaleX.snapTo(1f)
            if (powerSave || isLeftPagerChromeMorph() || isLeftEnteringChromeFromSettings()) {
                springDriver.tab0Weight.snapTo(t0)
                springDriver.tab1Weight.snapTo(t1)
                springDriver.tab2Weight.snapTo(t2)
                springDriver.tab3Weight.snapTo(t3)
            } else {
                springDriver.tab0Weight.animateTo(t0, stiffness = 560f, dampingRatio = 1.0f)
                springDriver.tab1Weight.animateTo(t1, stiffness = 560f, dampingRatio = 1.0f)
                springDriver.tab2Weight.animateTo(t2, stiffness = 560f, dampingRatio = 1.0f)
                springDriver.tab3Weight.animateTo(t3, stiffness = 560f, dampingRatio = 1.0f)
            }
        }
    }

    LaunchedEffect(isSelectionMode, powerSave) {
        val targetSel = if (isSelectionMode) 1f else 0f
        if (powerSave) {
            selectionMorphAnim.snapTo(targetSel)
        } else if (abs(selectionMorphAnim.value - targetSel) > 0.005f) {
            selectionMorphAnim.animateTo(
                targetValue = targetSel,
                animationSpec = tween(durationMillis = 175, easing = FastOutSlowInEasing),
            )
        } else {
            selectionMorphAnim.snapTo(targetSel)
        }
    }

    LaunchedEffect(isStatsSeriesMode, powerSave) {
        val targetSeries = if (isStatsSeriesMode) 1f else 0f
        if (powerSave) {
            statsSeriesMorphAnim.snapTo(targetSeries)
        } else if (abs(statsSeriesMorphAnim.value - targetSeries) > 0.005f) {
            statsSeriesMorphAnim.animateTo(
                targetValue = targetSeries,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            )
        } else {
            statsSeriesMorphAnim.snapTo(targetSeries)
        }
    }

    LaunchedEffect(isComicDrillMode, powerSave) {
        val targetDrill = if (isComicDrillMode) 1f else 0f
        if (powerSave) {
            comicDrillMorphAnim.snapTo(targetDrill)
        } else if (abs(comicDrillMorphAnim.value - targetDrill) > 0.005f) {
            comicDrillMorphAnim.animateTo(
                targetValue = targetDrill,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            )
        } else {
            comicDrillMorphAnim.snapTo(targetDrill)
        }
    }

    // 左侧弹窗退出回弹：完全基于 snapshotFlow 驱动，0 根部重组
    val leftLandBounceScale = remember { Animatable(1f) }
    LaunchedEffect(activeChromeTabState, visibleState, host, homeSearchFlipHost, powerSave) {
        var leftPopoverArmed = false
        var lastBounceTab = activeChromeTabState.value
        snapshotFlow {
            val tab = activeChromeTabState.value
            val vis = visibleState.value
            val sel = tab == 1 && host.tab1IsSelectionMode
            val ser = tab == 2 && host.tab2ActiveSeriesTitle != null
            val supportsPopover = (tab == 0) || (tab == 1 && !sel) || (tab == 2 && !ser)
            val orbHidden = when {
                tab == 0 && homeSearchFlipHost?.isSearchFaceState?.value == true ->
                    homeSearchFlipHost.sourceMenuOrbVisState.floatValue < 0.15f
                tab == 0 -> (host.tab0LeftPillVisibilityProvider?.invoke() ?: if (host.tab0LeftPillHidden) 0f else 1f) < 0.15f
                tab == 1 && !sel -> (host.tab1LeftPillVisibilityProvider?.invoke() ?: if (host.tab1LeftPillHidden) 0f else 1f) < 0.15f
                tab == 2 && !ser -> (host.tab2LeftPillVisibilityProvider?.invoke() ?: if (host.tab2LeftPillHidden) 0f else 1f) < 0.15f
                else -> false
            }
            Triple(tab, vis && supportsPopover, !orbHidden)
        }.collectLatest { (tab, supportedAndVis, landed) ->
            if (lastBounceTab != tab) {
                lastBounceTab = tab
                leftPopoverArmed = false
                leftLandBounceScale.snapTo(1f)
                return@collectLatest
            }
            if (!supportedAndVis || powerSave) {
                leftPopoverArmed = false
                leftLandBounceScale.snapTo(1f)
            } else if (landed) {
                if (leftPopoverArmed && leftLandBounceScale.value != 1f) {
                    leftLandBounceScale.snapTo(1f)
                }
                leftPopoverArmed = false
            } else {
                leftPopoverArmed = true
            }
        }
    }

    val fixedCapsuleWidthDp = with(density) { lockedCapsuleWidthPx.coerceAtLeast(minPillPx).toDp() }

    val leftPillCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun publishLeftAnchorsIfReady() {
        val coords = leftPillCoordsRef[0]?.takeIf { it.isAttached } ?: return
        val targetW = leftTargetWidthPxState.value
        if (isTabPagerTransitioningState.value || abs(springDriver.leftWidthPx.value - targetW) > 1.5f) return
        val curTab = activeChromeTabState.value
        if (curTab == 0 && homeSearchFlipHost?.isSearchFaceState?.value == true) {
            val raw = coords.boundsInRoot()
            val exactW = targetW.coerceAtMost(raw.width)
            val rect = Rect(raw.left, raw.top, raw.left + exactW, raw.bottom)
            host.tab0OnLeftAnchorBounds?.invoke(rect)
            homeSearchFlipHost.leftAnchorBoundsState.value = rect
        } else if (curTab == 0 && !host.tab0LeftPillHidden) {
            val raw = coords.boundsInRoot()
            val exactW = targetW.coerceAtMost(raw.width)
            val rect = Rect(raw.left, raw.top, raw.left + exactW, raw.bottom)
            host.tab0OnLeftAnchorBounds?.invoke(rect)
            homeSearchFlipHost?.leftAnchorBoundsState?.value = rect
        }
        if (curTab == 1 && !latestIsSelectionMode.value) {
            val raw = coords.boundsInRoot()
            val exactW = targetW.coerceAtMost(raw.width)
            host.tab1OnLeftAnchorBounds?.invoke(
                Rect(raw.left, raw.top, raw.left + exactW, raw.bottom),
            )
            host.tab1OnLeftPillPlaced?.invoke(coords)
        }
        if (curTab == 2 && !host.tab2LeftPillHidden) {
            val raw = coords.boundsInRoot()
            val exactW = targetW.coerceAtMost(raw.width)
            host.tab2OnLeftAnchorBounds?.invoke(
                Rect(raw.left, raw.top, raw.left + exactW, raw.bottom),
            )
        }
    }
    LaunchedEffect(activeChromeTabState, host, springDriver) {
        snapshotFlow {
            val tab = activeChromeTabState.value
            val targetW = leftTargetWidthPxState.value
            val hiddenAny = host.tab0LeftPillHidden || host.tab1LeftPillHidden || host.tab2LeftPillHidden
            val idleNow = !isTabPagerTransitioningState.value && abs(springDriver.leftWidthPx.value - targetW) <= 1.5f
            listOf(tab, targetW.roundToInt(), if (hiddenAny) 1 else 0, if (idleNow) 1 else 0)
        }.collectLatest { state ->
            val tab = state[0]
            val idleNow = state[3] == 1
            if (idleNow) {
                publishLeftAnchorsIfReady()
            } else if (tab == 0 && homeSearchFlipHost?.isSearchFaceState?.value == true) {
                // Immediately publish the new exact target width when source label changes mid-close
                // so the shrinking morph targets the updated pill width rather than the old source width (1:1 Shelf cb324a4!).
                val coords = leftPillCoordsRef[0]?.takeIf { it.isAttached }
                if (coords != null) {
                    val raw = coords.boundsInRoot()
                    val exactW = leftTargetWidthPxState.value.coerceAtMost(raw.width)
                    homeSearchFlipHost.leftAnchorBoundsState.value =
                        Rect(raw.left, raw.top, raw.left + exactW, raw.bottom)
                }
            } else if (tab == 1 && !latestIsSelectionMode.value) {
                // Immediately publish the new exact target width when shelf label changes mid-close
                // so the shrinking morph targets the updated pill width rather than the old shelf width.
                val coords = leftPillCoordsRef[0]?.takeIf { it.isAttached }
                if (coords != null) {
                    val raw = coords.boundsInRoot()
                    val exactW = leftTargetWidthPxState.value.coerceAtMost(raw.width)
                    host.tab1OnLeftAnchorBounds?.invoke(
                        Rect(raw.left, raw.top, raw.left + exactW, raw.bottom),
                    )
                }
            }
        }
    }

    val latestPowerSave = rememberUpdatedState(powerSave)
    val stableLeftPillClick = remember(host, scope, activeChromeTabState, visibleState, statsAdaptiveChrome, homeSearchFlipHost) {
        {
            val curTab = activeChromeTabState.value
            val isSel = curTab == 1 && host.tab1IsSelectionMode
            val isSer = curTab == 2 && host.tab2ActiveSeriesTitle != null
            val isSearchFaceNow = homeSearchFlipHost?.isSearchFaceState?.value == true
            if (visibleState.value) {
                when (curTab) {
                    0 -> if (isSearchFaceNow && homeSearchFlipHost.drillDownTitleState.value != null) {
                        if (!latestPowerSave.value) {
                            scope.launch {
                                leftLandBounceScale.snapTo(0.91f)
                                leftLandBounceScale.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
                                    initialVelocity = 1.1f,
                                )
                            }
                        }
                        homeSearchFlipHost.onExitDrillDown?.invoke()
                    } else if (isSearchFaceNow) {
                        publishLeftAnchorsIfReady()
                        homeSearchFlipHost.toggleSourceMenu()
                    } else {
                        host.tab0OnToggleStyleSheet?.invoke()
                    }
                    1 -> if (!isSel) {
                        host.tab1OnLeftPillClick?.invoke()
                    }
                    2 -> if (isSer) {
                        if (!latestPowerSave.value) {
                            scope.launch {
                                leftLandBounceScale.snapTo(0.91f)
                                leftLandBounceScale.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
                                    initialVelocity = 1.1f,
                                )
                            }
                        }
                        host.tab2OnExitSeriesDrillDown?.invoke()
                    } else {
                        host.tab2OnToggleActivitySheet?.invoke()
                    }
                    3 -> Unit
                }
            }
        }
    }

    fun resolveLeftPillVis(): Float {
        val curTab = activeChromeTabState.value
        val isSel = curTab == 1 && host.tab1IsSelectionMode
        val isSer = curTab == 2 && host.tab2ActiveSeriesTitle != null
        val isSearchFaceNow = homeSearchFlipHost?.isSearchFaceState?.value == true
        val currentVis = when {
            curTab == 0 && isSearchFaceNow ->
                homeSearchFlipHost.sourceMenuOrbVisState.floatValue.coerceIn(0f, 1f)
            curTab == 0 ->
                (host.tab0LeftPillVisibilityProvider?.invoke() ?: 1f).coerceIn(0f, 1f)
            curTab == 1 && !isSel ->
                (host.tab1LeftPillVisibilityProvider?.invoke() ?: 1f).coerceIn(0f, 1f)
            curTab == 2 && !isSer ->
                (host.tab2LeftPillVisibilityProvider?.invoke() ?: 1f).coerceIn(0f, 1f)
            else -> 1f
        }
        val isHiddenFlag = (curTab == 0 && if (isSearchFaceNow) (homeSearchFlipHost.showSourceMenuState.value || homeSearchFlipHost.sourceMenuPresentingState.value) else host.tab0LeftPillHidden) ||
            (curTab == 1 && !isSel && host.tab1LeftPillHidden) ||
            (curTab == 2 && !isSer && host.tab2LeftPillHidden)
        return if (isHiddenFlag && currentVis <= 0.01f) 0f else currentVis
    }

    val leftSpotIsDarkState = remember(activeChromeTabState, host, statsAdaptiveChrome, isLight) {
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
    val topPillHeightPx = with(density) { topPillHeight.toPx().coerceAtLeast(1f) }
    val leftFgLayer = rememberGraphicsLayer()
    val leftFgPortal = remember(leftFgLayer) {
        com.squartor.reader.ui.glass.PopoverAnchorPortal(
            layer = leftFgLayer,
            cropRectProvider = {
                val maxW = lockedCapsuleWidthPx.coerceAtLeast(minPillPx)
                val rawW = if (!isTabPagerTransitioningState.value) {
                    leftTargetWidthPxState.value
                } else {
                    resolveLeftWidthPx()
                }
                val visW = rawW.coerceIn(minPillPx, maxW)
                Rect(0f, 0f, visW, topPillHeightPx)
            },
        )
    }
    SideEffect {
        if (host.leftForegroundPortal !== leftFgPortal) {
            host.leftForegroundPortal = leftFgPortal
        }
    }
    DisposableEffect(host, leftFgPortal) {
        onDispose {
            if (host.leftForegroundPortal === leftFgPortal) {
                host.leftForegroundPortal = null
            }
        }
    }

    val leftGlassClipPath = remember { Path() }
    val preserveLeftOuterAgslShadow = !powerSave &&
        LocalSurfaceMaterialMode.current.usesOpticalRefraction &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU

    Box(
        modifier = Modifier
            .width(fixedCapsuleWidthDp)
            .height(topPillHeight)
            .onPlaced { coords ->
                leftPillCoordsRef[0] = coords
                publishLeftAnchorsIfReady()
            }
            .sharedTopRightCapsuleInteractive(
                maxPullDp = 24.dp,
                pressScaleTarget = 1.06f,
                palette = palette,
                powerSave = powerSave,
                visibleWidthPxProvider = {
                    val maxW = lockedCapsuleWidthPx.coerceAtLeast(minPillPx)
                    resolveLeftWidthPx().coerceIn(minPillPx, maxW)
                },
                isDarkSurfaceProvider = { leftSpotIsDarkState.value },
                alignRight = false,
                enabled = activeChromeTabState.value != 3,
                suppressVisualsProvider = { resolveLeftPillVis() <= 0.01f },
                onClick = stableLeftPillClick,
            )
            .graphicsLayer {
                val morphSx = springDriver.leftScaleX.value
                val bounce = leftLandBounceScale.value
                val sx = morphSx * bounce
                val sy = (1f + (1f - morphSx) * 0.42f) * bounce
                if (abs(sx - 1f) > 0.001f || abs(sy - 1f) > 0.001f) {
                    val maxW = size.width.coerceAtLeast(minPillPx)
                    val clampedVisibleW = resolveLeftWidthPx().coerceIn(minPillPx, maxW)
                    transformOrigin = if (maxW - clampedVisibleW > 0.75f) {
                        TransformOrigin(
                            pivotFractionX = (clampedVisibleW * 0.5f / maxW).coerceIn(0f, 1f),
                            pivotFractionY = 0.5f,
                        )
                    } else {
                        TransformOrigin.Center
                    }
                } else {
                    transformOrigin = TransformOrigin.Center
                }
                scaleX = sx
                scaleY = sy
                translationX = springDriver.impulsePx.value
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        // Sibling Glass Shell: hides cleanly via alpha = 0f while active popover owns the glass,
        // keeping outer Box live for rapid reopen & allowing the foreground portal layer to update live.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                        from = chromeBackdrop,
                        to = leftCapsuleBackdrop,
                    )
                }
                .graphicsLayer {
                    alpha = resolveLeftPillVis()
                }
                .drawWithContent {
                    if (resolveLeftPillVis() <= 0.005f) return@drawWithContent
                    val maxW = size.width.coerceAtLeast(minPillPx)
                    val clampedVisibleW = resolveLeftWidthPx().coerceIn(minPillPx, maxW)
                    if (maxW - clampedVisibleW > 0.75f && size.height > 2f) {
                        val r = (minOf(clampedVisibleW, size.height) * 0.5f).coerceAtLeast(0.5f)
                        val pad = if (preserveLeftOuterAgslShadow) 10.dp.toPx() else 0f
                        leftGlassClipPath.rewind()
                        leftGlassClipPath.addRoundRect(
                            RoundRect(
                                left = -pad,
                                top = -pad,
                                right = clampedVisibleW + pad,
                                bottom = size.height + pad,
                                cornerRadius = CornerRadius(r + pad, r + pad),
                            ),
                        )
                        clipPath(leftGlassClipPath) {
                            this@drawWithContent.drawContent()
                        }
                    } else {
                        this@drawWithContent.drawContent()
                    }
                }
                .ios27GlassSurface(
                    shape = CircleShape,
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = leftCapsuleBackdrop,
                    isInteractive = false,
                    showContrastBorder = false,
                    shadowScale = 1f,
                    suspendVitroBlur = suspended || leftCapsuleBackdrop == null,
                    showFingerHighlight = false,
                    visibleWidthPxProvider = {
                        val maxW = lockedCapsuleWidthPx.coerceAtLeast(minPillPx)
                        resolveLeftWidthPx().coerceIn(minPillPx, maxW)
                    },
                ),
        )
        val leftInnerContentClipPath = remember { Path() }
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f)
                // Isolate inner draw invalidations from outer Vitro GlassNode RenderNode
                .graphicsLayer()
                .drawWithContent {
                    // Always record pure foreground (dot + title + divider + badge + chevron) into leftFgLayer
                    // so active popovers render pixel-identical text even if selection updates mid-close.
                    val recW = ceil(size.width).toInt().coerceAtLeast(1)
                    val recH = ceil(size.height).toInt().coerceAtLeast(1)
                    leftFgLayer.record(size = IntSize(recW, recH)) {
                        this@drawWithContent.drawContent()
                    }
                    leftFgPortal.markUpdated()
                    val pillVis = resolveLeftPillVis()
                    if (pillVis <= 0.01f) return@drawWithContent
                    // GPU-only Tab 2 continuous iOS 26 adaptive frost veil (0 Vitro GlassNode rebuilds, >= 5:1 contrast even at blur = 0%!)
                    val maxW = size.width.coerceAtLeast(minPillPx)
                    val clampedVisibleW = resolveLeftWidthPx().coerceIn(minPillPx, maxW)
                    val isClipped = maxW - clampedVisibleW > 0.75f && size.height > 2f
                    val w0 = resolveLeftTabWeight(0)
                    val w2 = resolveLeftTabWeight(2)
                    // Tab 0 Light Color-Wash crystal glass tint (stays solid on Front half, clears cleanly at 90° midpoint!)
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
                                topLeft = Offset.Zero,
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
                    val lf = if (!usesGlassSurface) {
                        if (isLight) 1f else 0f
                    } else if (isStatsFlipPendingOrActive) {
                        val isCleanNow = wallFlipTNow >= 0.50f || !hasPosterWallContent
                        if (if (isCleanNow) isLight else host.tab2TopIsLightState.value) 1f else 0f
                    } else {
                        tab2LightFracAnim.value.coerceIn(0f, 1f)
                    }
                    val photoWallOverlayWeight = resolveTab2PhotoWallOverlayWeight(
                        tab2Weight = w2,
                        annotationsWallFraction = effectiveAnnotFrac,
                    )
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
                                topLeft = Offset.Zero,
                                size = Size(clampedVisibleW, size.height),
                                cornerRadius = CornerRadius(r, r),
                            )
                        }
                    }
                    if (isClipped) {
                        val r = (minOf(clampedVisibleW, size.height) * 0.5f).coerceAtLeast(0.5f)
                        leftInnerContentClipPath.rewind()
                        leftInnerContentClipPath.addRoundRect(
                            RoundRect(
                                left = 0f,
                                top = 0f,
                                right = clampedVisibleW,
                                bottom = size.height,
                                cornerRadius = CornerRadius(r, r),
                            ),
                        )
                        clipPath(leftInnerContentClipPath) {
                            drawLayer(leftFgLayer)
                        }
                    } else {
                        drawLayer(leftFgLayer)
                    }
                    // Continuous Tab 2 PosterWall optical rim (strictly skipped on AnnotationsWall to match Shelf's pure Vitro sheen 1:1!)
                    if (photoWallOverlayWeight > 0.005f && size.height > 2f) {
                        val strokePx = 0.8.dp.toPx()
                        val half = strokePx * 0.5f
                        val drawW = (if (isClipped) clampedVisibleW else size.width) - strokePx
                        val drawH = size.height - strokePx
                        val r = drawH * 0.5f
                        if (lf > 0.005f) {
                            drawRoundRect(
                                brush = lightStatsRimBrush,
                                topLeft = Offset(half, half),
                                size = Size(drawW.coerceAtLeast(1f), drawH.coerceAtLeast(1f)),
                                cornerRadius = CornerRadius(r, r),
                                alpha = photoWallOverlayWeight * lf,
                                style = Stroke(width = strokePx),
                            )
                        }
                        if (1f - lf > 0.005f) {
                            drawRoundRect(
                                brush = darkStatsRimBrush,
                                topLeft = Offset(half, half),
                                size = Size(drawW.coerceAtLeast(1f), drawH.coerceAtLeast(1f)),
                                cornerRadius = CornerRadius(r, r),
                                alpha = photoWallOverlayWeight * (1f - lf),
                                style = Stroke(width = strokePx),
                            )
                        }
                    }
                    // While clipped on legacy Vitro panes (non-AGSL), preserve Vitro's native top/bottom/left
                    // rim and feather ONLY the rightmost 14dp cap; SinglePassAgslLiquidGlass natively draws the
                    // full 360° rim around clampedVisibleW, so skipping avoids a doubled bright right-endcap pop.
                    if (isClipped && !preserveLeftOuterAgslShadow && photoWallOverlayWeight < 0.99f) {
                        val strokePx = 0.85.dp.toPx()
                        val half = strokePx * 0.5f
                        val w = (clampedVisibleW - strokePx).coerceAtLeast(1f)
                        val h = (size.height - strokePx).coerceAtLeast(1f)
                        val r = h * 0.5f
                        val darkFrac = lerp(if (isLight) 0f else 1f, 1f - lf, photoWallOverlayWeight)
                        val capAlpha = lerp(0.32f, 0.16f, darkFrac) * (1f - photoWallOverlayWeight)
                        if (capAlpha > 0.005f) {
                            val featherStart = (clampedVisibleW - leftFeatherSpanPx).coerceAtLeast(0f)
                            translate(left = featherStart) {
                                drawRoundRect(
                                    brush = cachedRightFeatherBrush,
                                    topLeft = Offset(half - featherStart, half),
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
            // Browse layer (`• 在读 | 背景滤镜 ⌄` ↔ `• 书架 | 默认书架 ⌄` ↔ `• 统计 | 本周 · 48分钟 ⌄`)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxHeight()
                    .layout { measurable, constraints ->
                        val naturalMaxPx = maxOf(constraints.maxWidth, maxBrowseWidthPxInt)
                        val placeable = measurable.measure(
                            constraints.copy(minWidth = 0, maxWidth = naturalMaxPx),
                        )
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .graphicsLayer {
                        val selT = selectionMorphAnim.value.coerceIn(0f, 1f)
                        val serT = statsSeriesMorphAnim.value.coerceIn(0f, 1f)
                        val drillT = comicDrillMorphAnim.value.coerceIn(0f, 1f)
                        val hideT = maxOf(selT, serT, drillT)
                        alpha = (1f - hideT * 1.45f).coerceIn(0f, 1f)
                        translationX = -slideSpanPx * hideT
                    }
                    .padding(start = 15.5.dp, end = 11.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .drawBehind {
                            val w0 = resolveLeftTabWeight(0)
                            val w1 = resolveLeftTabWeight(1)
                            val w2 = resolveLeftTabWeight(2)
                            val w3 = resolveLeftTabWeight(3)
                            val tab3DotAccent = if (isLight) {
                                SettingsHeroTheme.accent(true)
                            } else {
                                lerpColor(SettingsHeroTheme.accent(false), Color.White, 0.30f)
                            }
                            val w01 = (w0 + w1).coerceAtLeast(0.001f)
                            val c01 = lerpColor(tab0DotAccent, tab1DotAccent, (w1 / w01).coerceIn(0f, 1f))
                            val c012 = lerpColor(c01, tab2DotAccent, w2)
                            val blended = lerpColor(c012, tab3DotAccent, w3)
                            drawCircle(color = blended)
                        },
                )
                Spacer(modifier = Modifier.width(7.5.dp))

                // Switch the title slot width strictly at the invisible midpoint `t = 0.50f` (where BOTH
                // Front and Back labels are at `alpha = 0f`), never on Frame 0 when `isHomeSearchFace` flips.
                val isTab0BackVisualActive by remember(homeSearchFlipHost, isHomeSearchFace) {
                    derivedStateOf {
                        (homeSearchFlipHost?.flipProgressState?.floatValue ?: if (isHomeSearchFace) 1f else 0f) >= 0.50f
                    }
                }
                val activeTitleSlotDp = if (isTab0BackVisualActive && activeChromeTabState.value == 0) {
                    tab0SearchTitleSlotDp
                } else {
                    titleSlotDp
                }
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .width(activeTitleSlotDp)
                        .fillMaxHeight(),
                ) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .graphicsLayer {
                                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                val w = resolveLeftTabWeight(0)
                                alpha = ((w - 0.50f) / 0.50f).coerceIn(0f, 1f)
                            }
                            .drawWithContent {
                                val w = resolveLeftTabWeight(0)
                                val a = ((w - 0.50f) / 0.50f).coerceIn(0f, 1f)
                                if (a <= 0.005f) return@drawWithContent
                                val dir = morphDirectionState.intValue
                                val dirSign = if (activeChromeTabState.value == 0) dir else -dir
                                val tx = dirSign * slideSpanPx * (1f - w)
                                val s = 0.92f + 0.08f * a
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
                        Text(
                            text = "在读",
                            color = tab0PrimaryInk,
                            style = tab0TitleStyle,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.graphicsLayer {
                                val t = homeSearchFlipHost?.flipProgressState?.floatValue
                                    ?: if (isHomeSearchFace) 1f else 0f
                                alpha = if (t < 0.5f) 1f else 0f
                                scaleX = 1f
                                scaleY = 1f
                            },
                        )
                        Text(
                            text = homeSearchTitle,
                            color = tab01PrimaryInk,
                            style = titleStyle,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.graphicsLayer {
                                val t = homeSearchFlipHost?.flipProgressState?.floatValue
                                    ?: if (isHomeSearchFace) 1f else 0f
                                alpha = if (t >= 0.5f) 1f else 0f
                                scaleX = 1f
                                scaleY = 1f
                            },
                        )
                    }
                    Text(
                        text = "书架",
                        color = tab01PrimaryInk,
                        style = titleStyle,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .graphicsLayer {
                                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                val w = resolveLeftTabWeight(1)
                                alpha = ((w - 0.50f) / 0.50f).coerceIn(0f, 1f)
                            }
                            .drawWithContent {
                                val w = resolveLeftTabWeight(1)
                                val a = ((w - 0.50f) / 0.50f).coerceIn(0f, 1f)
                                if (a <= 0.005f) return@drawWithContent
                                val dir = morphDirectionState.intValue
                                val dirSign = if (activeChromeTabState.value == 1) dir else -dir
                                val tx = dirSign * slideSpanPx * (1f - w)
                                val s = 0.92f + 0.08f * a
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
                    )
                    // Zero-mount dual-slot GPU crossfade synchronized to the 3D Card Flip midpoint
                    // (eliminates 19ms AnimatedContent mount/unmount & accessibility structure churn on `⇄`!)
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .graphicsLayer {
                                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                val w = resolveLeftTabWeight(2)
                                alpha = ((w - 0.24f) / 0.76f).coerceIn(0f, 1f)
                            }
                            .drawWithContent {
                                val w = resolveLeftTabWeight(2)
                                val a = ((w - 0.24f) / 0.76f).coerceIn(0f, 1f)
                                if (a <= 0.005f) return@drawWithContent
                                val dir = morphDirectionState.intValue
                                val dirSign = if (activeChromeTabState.value == 2) dir else -dir
                                val tx = dirSign * slideSpanPx * (1f - w)
                                val s = 0.92f + 0.08f * a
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
                        Text(
                            text = tab2PosterLabelState.title,
                            color = tab2PrimaryInk,
                            style = titleStyle,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .then(if (isStatsAnnotationsWall) Modifier.clearAndSetSemantics {} else Modifier)
                                .graphicsLayer {
                                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                    val t = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                                        ?: if (isStatsAnnotationsWall) 1f else 0f
                                    alpha = if (t < 0.5f) 1f else 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                },
                        )
                        Text(
                            text = tab2AnnotLabelState.title,
                            color = tab2PrimaryInk,
                            style = titleStyle,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .then(if (!isStatsAnnotationsWall) Modifier.clearAndSetSemantics {} else Modifier)
                                .graphicsLayer {
                                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                    val t = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                                        ?: if (isStatsAnnotationsWall) 1f else 0f
                                    alpha = if (t >= 0.5f) 1f else 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                },
                        )
                    }
                    Text(
                        text = "设置",
                        color = tab01PrimaryInk,
                        style = titleStyle,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .graphicsLayer {
                                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                val w = resolveLeftTabWeight(3)
                                alpha = ((w - 0.24f) / 0.76f).coerceIn(0f, 1f)
                            }
                            .drawWithContent {
                                val w = resolveLeftTabWeight(3)
                                val a = ((w - 0.24f) / 0.76f).coerceIn(0f, 1f)
                                if (a <= 0.005f) return@drawWithContent
                                val dir = morphDirectionState.intValue
                                val dirSign = if (activeChromeTabState.value == 3) dir else -dir
                                val tx = dirSign * slideSpanPx * (1f - w)
                                val s = 0.92f + 0.08f * a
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
                    )
                }

                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    SharedTopLeftTab01BadgeSlot(
                        sameBadge = sameBadge,
                        tab0Badge = tab0Badge,
                        tab0FrontBadge = tab0FrontBadge,
                        tab1Badge = tab1Badge,
                        homeSearchSubtitle = homeSearchSubtitle,
                        isLight = isLight,
                        isHomeSearchFace = isHomeSearchFace,
                        homeSearchFlipHost = homeSearchFlipHost,
                        activeChromeTabState = activeChromeTabState,
                        morphDirectionState = morphDirectionState,
                        slideSpanPx = slideSpanPx,
                        maxSearchBadgeDp = maxSearchBadgeDp,
                        tab0DividerColor = tab0DividerColor,
                        tab01DividerColor = tab01DividerColor,
                        tab0SubInk = tab0SubInk,
                        tab01SubInk = tab01SubInk,
                        tab0ChevronInk = tab0ChevronInk,
                        tab01ChevronInk = tab01ChevronInk,
                        sharedBadgeMorphStyle = sharedBadgeMorphStyle,
                        tab0BadgeStyle = tab0BadgeStyle,
                        badgeStyle = badgeStyle,
                        resolveLeftTabWeight = ::resolveLeftTabWeight,
                    )

                    SharedTopLeftTab23BadgeSlots(
                        isStatsAnnotationsWall = isStatsAnnotationsWall,
                        statsAdaptiveChrome = statsAdaptiveChrome,
                        activeChromeTabState = activeChromeTabState,
                        morphDirectionState = morphDirectionState,
                        slideSpanPx = slideSpanPx,
                        maxTab2LeftWidthPx = maxTab2LeftWidthPx,
                        titleSlotDp = titleSlotDp,
                        tab2PosterLabelState = tab2PosterLabelState,
                        tab2AnnotLabelState = tab2AnnotLabelState,
                        tab2PrimaryInk = tab2PrimaryInk,
                        tab2SubInk = tab2SubInk,
                        tab2DividerColor = tab2DividerColor,
                        tab2ChevronInk = tab2ChevronInk,
                        statsPeriodStyle = statsPeriodStyle,
                        statsDurStyle = statsDurStyle,
                        statsChevronRotationState = statsChevronRotationState,
                        tab3Badge = tab3Badge,
                        tab01DividerColor = tab01DividerColor,
                        tab01SubInk = tab01SubInk,
                        badgeStyle = badgeStyle,
                        resolveLeftTabWeight = ::resolveLeftTabWeight,
                    )
                }
            }

            SharedTopLeftSecondaryLayers(
                showSelectionLayer = showSelectionLayer,
                selectionTitle = selectionTitle,
                selectionMorphAnim = selectionMorphAnim,
                showStatsSeriesLayer = showStatsSeriesLayer,
                displayTab2SeriesTitle = displayTab2SeriesTitle,
                tab2SeriesVolText = tab2SeriesVolText,
                statsSeriesMorphAnim = statsSeriesMorphAnim,
                showComicDrillLayer = showComicDrillLayer,
                displayTab0DrillTitle = displayTab0DrillTitle,
                tab0DrillCountText = tab0DrillCountText,
                comicDrillMorphAnim = comicDrillMorphAnim,
                slideSpanPx = slideSpanPx,
                maxTab2LeftWidthPx = maxTab2LeftWidthPx,
                tab01PrimaryInk = tab01PrimaryInk,
                tab01SubInk = tab01SubInk,
                tab01DividerColor = tab01DividerColor,
                tab2PrimaryInk = tab2PrimaryInk,
                tab2SubInk = tab2SubInk,
                tab2DividerColor = tab2DividerColor,
                titleStyle = titleStyle,
                seriesTitleStyle = seriesTitleStyle,
                statsPeriodStyle = statsPeriodStyle,
            )
        }
    }
}

@Composable
private fun SharedTopLeftTab01BadgeSlot(
    sameBadge: Boolean,
    tab0Badge: String?,
    tab0FrontBadge: String?,
    tab1Badge: String,
    homeSearchSubtitle: String,
    isLight: Boolean,
    isHomeSearchFace: Boolean,
    homeSearchFlipHost: com.squartor.reader.ui.screens.HomeSearchFlipHost?,
    activeChromeTabState: State<Int>,
    morphDirectionState: androidx.compose.runtime.MutableIntState,
    slideSpanPx: Float,
    maxSearchBadgeDp: androidx.compose.ui.unit.Dp,
    tab0DividerColor: Color,
    tab01DividerColor: Color,
    tab0SubInk: Color,
    tab01SubInk: Color,
    tab0ChevronInk: Color,
    tab01ChevronInk: Color,
    sharedBadgeMorphStyle: TextStyle,
    tab0BadgeStyle: TextStyle,
    badgeStyle: TextStyle,
    resolveLeftTabWeight: (Int) -> Float,
) {
    // Tab 0 & Tab 1 badge slots (preserves rock-solid stationary badge when tab0Badge == tab1Badge!)
    if (sameBadge) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .graphicsLayer {
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    val w01 = (resolveLeftTabWeight(0) + resolveLeftTabWeight(1)).coerceIn(0f, 1f)
                    alpha = ((w01 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                }
                .drawWithContent {
                    val w01 = (resolveLeftTabWeight(0) + resolveLeftTabWeight(1)).coerceIn(0f, 1f)
                    val a01 = ((w01 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                    if (a01 <= 0.005f) return@drawWithContent
                    val dir = morphDirectionState.intValue
                    val tx = if (activeChromeTabState.value >= 2) {
                        -dir * slideSpanPx * (1f - w01)
                    } else if (resolveLeftTabWeight(2) + resolveLeftTabWeight(3) > 0.01f) {
                        dir * slideSpanPx * (1f - w01)
                    } else {
                        0f
                    }
                    if (abs(tx) > 0.25f) {
                        translate(left = tx) { this@drawWithContent.drawContent() }
                    } else {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(11.dp)
                    .drawBehind {
                        val w0 = resolveLeftTabWeight(0)
                        val divColor = if (isLight) {
                            lerpColor(tab01DividerColor, tab0DividerColor, w0)
                        } else {
                            tab01DividerColor
                        }
                        drawRect(color = divColor)
                    },
            )
            Spacer(modifier = Modifier.width(8.dp))
            BasicText(
                text = tab1Badge,
                style = if (isLight) sharedBadgeMorphStyle else badgeStyle,
                color = {
                    val w0 = resolveLeftTabWeight(0)
                    if (isLight) lerpColor(tab01SubInk, tab0SubInk, w0) else tab01SubInk
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 112.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "背景滤镜设置",
                    tint = tab0ChevronInk,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer {
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            val w0 = resolveLeftTabWeight(0)
                            val w1 = resolveLeftTabWeight(1)
                            val denom = (w0 + w1).coerceAtLeast(0.001f)
                            alpha = (w0 / denom).coerceIn(0f, 1f)
                        },
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "切换书架",
                    tint = tab01ChevronInk,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer {
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            val w0 = resolveLeftTabWeight(0)
                            val w1 = resolveLeftTabWeight(1)
                            val denom = (w0 + w1).coerceAtLeast(0.001f)
                            alpha = (w1 / denom).coerceIn(0f, 1f)
                        },
                )
            }
        }
    } else if (tab0Badge != null) {
        // Distinct badges (`背景滤镜` <-> `默认书架`): keep the vertical `|` divider rock-solid
        // stationary across Tab 0 <-> Tab 1 while cross-sliding badge labels & chevrons smoothly.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .graphicsLayer {
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    val w01 = (resolveLeftTabWeight(0) + resolveLeftTabWeight(1)).coerceIn(0f, 1f)
                    alpha = ((w01 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                }
                .drawWithContent {
                    val w01 = (resolveLeftTabWeight(0) + resolveLeftTabWeight(1)).coerceIn(0f, 1f)
                    val a01 = ((w01 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                    if (a01 <= 0.005f) return@drawWithContent
                    val dir = morphDirectionState.intValue
                    val tx = if (activeChromeTabState.value >= 2) {
                        -dir * slideSpanPx * (1f - w01)
                    } else if (resolveLeftTabWeight(2) + resolveLeftTabWeight(3) > 0.01f) {
                        dir * slideSpanPx * (1f - w01)
                    } else {
                        0f
                    }
                    if (abs(tx) > 0.25f) {
                        translate(left = tx) { this@drawWithContent.drawContent() }
                    } else {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(11.dp)
                    .drawBehind {
                        val w0 = resolveLeftTabWeight(0)
                        val divColor = if (isLight) {
                            lerpColor(tab01DividerColor, tab0DividerColor, w0)
                        } else {
                            tab01DividerColor
                        }
                        drawRect(color = divColor)
                    },
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(contentAlignment = Alignment.CenterStart) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .graphicsLayer {
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            val w0 = resolveLeftTabWeight(0)
                            alpha = ((w0 - 0.50f) / 0.50f).coerceIn(0f, 1f)
                        }
                        .drawWithContent {
                            val w0 = resolveLeftTabWeight(0)
                            val a0 = ((w0 - 0.50f) / 0.50f).coerceIn(0f, 1f)
                            if (a0 <= 0.005f) return@drawWithContent
                            val dir = morphDirectionState.intValue
                            val dirSign = if (activeChromeTabState.value == 0) dir else -dir
                            val tx = dirSign * slideSpanPx * (1f - w0)
                            val s = 0.94f + 0.06f * a0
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
                    // 1:1 StatsScreen dual-slot midpoint crossfade (`背景滤镜 ⌄` <-> `全部书源 ⌄`)
                    Box(contentAlignment = Alignment.CenterStart) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .then(if (isHomeSearchFace) Modifier.clearAndSetSemantics {} else Modifier)
                                .graphicsLayer {
                                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                    val t = homeSearchFlipHost?.flipProgressState?.floatValue
                                        ?: if (isHomeSearchFace) 1f else 0f
                                    alpha = if (t < 0.5f) 1f else 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                },
                        ) {
                            Text(
                                text = tab0FrontBadge ?: "背景滤镜",
                                color = tab0SubInk,
                                style = tab0BadgeStyle,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 112.dp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "背景滤镜设置",
                                tint = tab0ChevronInk,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .then(if (!isHomeSearchFace) Modifier.clearAndSetSemantics {} else Modifier)
                                .graphicsLayer {
                                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                    val t = homeSearchFlipHost?.flipProgressState?.floatValue
                                        ?: if (isHomeSearchFace) 1f else 0f
                                    alpha = if (t >= 0.5f) 1f else 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                },
                        ) {
                            Text(
                                text = homeSearchSubtitle,
                                color = tab01SubInk,
                                style = badgeStyle,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = maxSearchBadgeDp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "切换书源",
                                tint = tab01ChevronInk,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .graphicsLayer {
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            val w1 = resolveLeftTabWeight(1)
                            alpha = ((w1 - 0.50f) / 0.50f).coerceIn(0f, 1f)
                        }
                        .drawWithContent {
                            val w1 = resolveLeftTabWeight(1)
                            val a1 = ((w1 - 0.50f) / 0.50f).coerceIn(0f, 1f)
                            if (a1 <= 0.005f) return@drawWithContent
                            val dir = morphDirectionState.intValue
                            val dirSign = if (activeChromeTabState.value == 1) dir else -dir
                            val tx = dirSign * slideSpanPx * (1f - w1)
                            val s = 0.94f + 0.06f * a1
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
                    Text(
                        text = tab1Badge,
                        color = tab01SubInk,
                        style = badgeStyle,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 112.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "切换书架",
                        tint = tab01ChevronInk,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .graphicsLayer {
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    val w0 = resolveLeftTabWeight(0)
                    alpha = ((w0 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                }
                .drawWithContent {
                    val w0 = resolveLeftTabWeight(0)
                    val a0 = ((w0 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                    if (a0 <= 0.005f) return@drawWithContent
                    val dir = morphDirectionState.intValue
                    val dirSign = if (activeChromeTabState.value == 0) dir else -dir
                    val tx = dirSign * slideSpanPx * (1f - w0)
                    if (abs(tx) > 0.25f) {
                        translate(left = tx) { this@drawWithContent.drawContent() }
                    } else {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            Spacer(modifier = Modifier.width(3.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "背景滤镜设置",
                tint = tab0ChevronInk,
                modifier = Modifier.size(16.dp),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .graphicsLayer {
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    val w1 = resolveLeftTabWeight(1)
                    alpha = ((w1 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                }
                .drawWithContent {
                    val w1 = resolveLeftTabWeight(1)
                    val a1 = ((w1 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                    if (a1 <= 0.005f) return@drawWithContent
                    val dir = morphDirectionState.intValue
                    val dirSign = if (activeChromeTabState.value == 1) dir else -dir
                    val tx = dirSign * slideSpanPx * (1f - w1)
                    if (abs(tx) > 0.25f) {
                        translate(left = tx) { this@drawWithContent.drawContent() }
                    } else {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(11.dp)
                    .background(tab01DividerColor),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = tab1Badge,
                color = tab01SubInk,
                style = badgeStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 112.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "切换书架",
                tint = tab01ChevronInk,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun SharedTopLeftTab23BadgeSlots(
    isStatsAnnotationsWall: Boolean,
    statsAdaptiveChrome: com.squartor.reader.ui.screens.StatsAdaptiveChromeHost?,
    activeChromeTabState: State<Int>,
    morphDirectionState: androidx.compose.runtime.MutableIntState,
    slideSpanPx: Float,
    maxTab2LeftWidthPx: Float,
    titleSlotDp: androidx.compose.ui.unit.Dp,
    tab2PosterLabelState: Tab2TopLeftLabelState,
    tab2AnnotLabelState: Tab2TopLeftLabelState,
    tab2PrimaryInk: Color,
    tab2SubInk: Color,
    tab2DividerColor: Color,
    tab2ChevronInk: Color,
    statsPeriodStyle: TextStyle,
    statsDurStyle: TextStyle,
    statsChevronRotationState: State<Float>,
    tab3Badge: String,
    tab01DividerColor: Color,
    tab01SubInk: Color,
    badgeStyle: TextStyle,
    resolveLeftTabWeight: (Int) -> Float,
) {
    val density = LocalDensity.current
    val hasAnnotBadge = tab2AnnotLabelState.primaryBadge.isNotEmpty()
    // Tab 2 (`统计` / `标注`) badge slot: `| 本周 · 48分钟 ⌄`（仅统计海报墙保留小三角；标注页空态干净隐藏 `|`）
    val tab2TrailDp = if (isStatsAnnotationsWall) 15.5.dp else 11.dp
    val maxStatsBadgeDp = with(density) {
        (maxTab2LeftWidthPx - (15.5.dp + 7.dp + 7.5.dp + titleSlotDp + 8.dp + 1.dp + 8.dp + tab2TrailDp).toPx())
            .coerceAtLeast(48.dp.toPx())
            .toDp()
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .graphicsLayer {
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                val w2 = resolveLeftTabWeight(2)
                alpha = ((w2 - 0.24f) / 0.76f).coerceIn(0f, 1f)
            }
            .drawWithContent {
                val w2 = resolveLeftTabWeight(2)
                val a2 = ((w2 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                if (a2 <= 0.005f) return@drawWithContent
                val dir = morphDirectionState.intValue
                val dirSign = if (activeChromeTabState.value == 2) dir else -dir
                val tx = dirSign * slideSpanPx * (1f - w2)
                if (abs(tx) > 0.25f) {
                    translate(left = tx) { this@drawWithContent.drawContent() }
                } else {
                    this@drawWithContent.drawContent()
                }
            },
    ) {
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(13.dp)
                .graphicsLayer {
                    val t = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                        ?: if (isStatsAnnotationsWall) 1f else 0f
                    alpha = if (t >= 0.5f && !hasAnnotBadge) 0f else 1f
                }
                .background(tab2DividerColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.widthIn(max = maxStatsBadgeDp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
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
                Text(
                    text = tab2PosterLabelState.primaryBadge,
                    color = tab2PrimaryInk,
                    style = statsPeriodStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                if (tab2PosterLabelState.secondaryBadge.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = tab2PosterLabelState.secondaryBadge,
                        color = tab2SubInk,
                        style = statsDurStyle,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "展开阅读活跃与时间段",
                    tint = tab2ChevronInk,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = statsChevronRotationState.value },
                )
            }
            if (hasAnnotBadge) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .then(if (!isStatsAnnotationsWall) Modifier.clearAndSetSemantics {} else Modifier)
                        .graphicsLayer {
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            val t = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                                ?: if (isStatsAnnotationsWall) 1f else 0f
                            alpha = if (t >= 0.5f) 1f else 0f
                            scaleX = 1f
                            scaleY = 1f
                        },
                ) {
                    Text(
                        text = tab2AnnotLabelState.primaryBadge,
                        color = tab2PrimaryInk,
                        style = statsPeriodStyle,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (tab2AnnotLabelState.secondaryBadge.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = tab2AnnotLabelState.secondaryBadge,
                            color = tab2SubInk,
                            style = statsDurStyle,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "切换标注时间范围",
                        tint = tab2ChevronInk,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { rotationZ = statsChevronRotationState.value },
                    )
                }
            }
        }
    }

    // Tab 3 (`设置`) badge slot: `| v1.0.0`
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .graphicsLayer {
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                val w3 = resolveLeftTabWeight(3)
                alpha = ((w3 - 0.24f) / 0.76f).coerceIn(0f, 1f)
            }
            .drawWithContent {
                val w3 = resolveLeftTabWeight(3)
                val a3 = ((w3 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                if (a3 <= 0.005f) return@drawWithContent
                val dir = morphDirectionState.intValue
                val dirSign = if (activeChromeTabState.value == 3) dir else -dir
                val tx = dirSign * slideSpanPx * (1f - w3)
                if (abs(tx) > 0.25f) {
                    translate(left = tx) { this@drawWithContent.drawContent() }
                } else {
                    this@drawWithContent.drawContent()
                }
            },
    ) {
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(11.dp)
                .background(tab01DividerColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = tab3Badge,
            color = tab01SubInk,
            style = badgeStyle,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 112.dp),
        )
    }
}

@Composable
private fun SharedTopLeftSecondaryLayers(
    showSelectionLayer: Boolean,
    selectionTitle: String,
    selectionMorphAnim: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    showStatsSeriesLayer: Boolean,
    displayTab2SeriesTitle: String,
    tab2SeriesVolText: String,
    statsSeriesMorphAnim: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    showComicDrillLayer: Boolean,
    displayTab0DrillTitle: String,
    tab0DrillCountText: String,
    comicDrillMorphAnim: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    slideSpanPx: Float,
    maxTab2LeftWidthPx: Float,
    tab01PrimaryInk: Color,
    tab01SubInk: Color,
    tab01DividerColor: Color,
    tab2PrimaryInk: Color,
    tab2SubInk: Color,
    tab2DividerColor: Color,
    titleStyle: TextStyle,
    seriesTitleStyle: TextStyle,
    statsPeriodStyle: TextStyle,
) {
    val density = LocalDensity.current
    // Tab 1 Selection mode layer (`已选 N 本`) — mounted only while active or crossfading out
    if (showSelectionLayer) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 15.5.dp)
                .graphicsLayer {
                    val selT = selectionMorphAnim.value.coerceIn(0f, 1f)
                    val a = ((selT - 0.25f) / 0.75f).coerceIn(0f, 1f)
                    alpha = a
                    val s = 0.92f + 0.08f * a
                    scaleX = s
                    scaleY = s
                    translationX = slideSpanPx * (1f - selT)
                },
        ) {
            Text(
                text = selectionTitle,
                color = tab01PrimaryInk,
                style = titleStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    // Tab 2 Series drill-down layer (`‹ 系列名 | N卷`) — mounted only while active or crossfading out
    if (showStatsSeriesLayer) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = with(density) { maxTab2LeftWidthPx.toDp() })
                .padding(start = 15.dp, end = 12.dp)
                .graphicsLayer {
                    val serT = statsSeriesMorphAnim.value.coerceIn(0f, 1f)
                    val a = ((serT - 0.25f) / 0.75f).coerceIn(0f, 1f)
                    alpha = a
                    val s = 0.92f + 0.08f * a
                    scaleX = s
                    scaleY = s
                    translationX = slideSpanPx * (1f - serT)
                },
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronLeft,
                contentDescription = "返回系列总览",
                tint = tab2PrimaryInk,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = displayTab2SeriesTitle,
                color = tab2PrimaryInk,
                style = seriesTitleStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(modifier = Modifier.width(7.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(12.dp)
                    .background(tab2DividerColor),
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = tab2SeriesVolText,
                color = tab2SubInk,
                style = statsPeriodStyle,
                maxLines = 1,
                softWrap = false,
            )
        }
    }

    // Tab 0 Comic drill-down layer (`‹ Komiic | 8本`) — 1:1 visual clone of Stats' Series capsule!
    if (showComicDrillLayer) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = with(density) { maxTab2LeftWidthPx.toDp() })
                .padding(start = 15.dp, end = 12.dp)
                .graphicsLayer {
                    val drillT = comicDrillMorphAnim.value.coerceIn(0f, 1f)
                    val a = ((drillT - 0.25f) / 0.75f).coerceIn(0f, 1f)
                    alpha = a
                    val s = 0.92f + 0.08f * a
                    scaleX = s
                    scaleY = s
                    translationX = slideSpanPx * (1f - drillT)
                },
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronLeft,
                contentDescription = "返回全部结果",
                tint = tab01PrimaryInk,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = displayTab0DrillTitle,
                color = tab01PrimaryInk,
                style = seriesTitleStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (tab0DrillCountText.isNotEmpty()) {
                Spacer(modifier = Modifier.width(7.dp))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(12.dp)
                        .background(tab01DividerColor),
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = tab0DrillCountText,
                    color = tab01SubInk,
                    style = statsPeriodStyle,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

