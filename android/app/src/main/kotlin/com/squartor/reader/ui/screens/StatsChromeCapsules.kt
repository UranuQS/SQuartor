package com.squartor.reader.ui.screens

import android.graphics.Camera as AndroidCamera3D
import android.graphics.Matrix as AndroidMatrix
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.util.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.ColorUtils
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.squartor.reader.AmbientSubpageBackground
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.Ios27LiquidSegmentedPill
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.findPreBlurredBackdrop
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27DockRestingPillColorFor
import com.squartor.reader.ui.glass.ios27DockRestingPillStrokeColorFor
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin


/**
 * Unified Draggable Top Liquid Glass Header matching `在读` & `书架` (`MainSharedTopBar.kt`) 1:1:
 * - Both Left and Right capsules use `.vitroInteractiveCard(..., maxPullDp = 24.dp, useLayoutOffset = true,
 *   pressScaleTarget = 1.06f, showFingerHighlight = true)` for identical 2D jelly drag & spring snap-back!
 * - Left capsule hides seamlessly while morphing open into `VitroGlassMorphingPanel` and fires the exact
 *   `0.92f -> 1f` (`dampingRatio = 0.44f, stiffness = 460f, v0 = 1.1f`) liquid landing recoil on dismiss;
 *   when inside a flipped series drill-down, morphs into a crisp `‹ 系列名 | N卷` back capsule.
 * - Right capsule hosts `按单本/按系列 | 🖼` with standard non-drag-stealing clicks so the whole capsule drags
 *   smoothly in 2D, and fires the exact `0.90f -> 1f` (`0.42f / 460f, v0 = 1.2f`) recoil when the Export
 *   `VitroGlassPopoverMenu` lands back into the capsule!
 */
@Composable
internal fun StatsIos27TopHeader(
    periodLabel: String,
    displaySeconds: Int,
    groupBySeries: Boolean,
    activeSeriesTitle: String?,
    activeSeriesVolumeCount: Int,
    canExport: Boolean,
    activityExpanded: Boolean,
    leftPillPresenting: Boolean,
    leftPillVisibilityProvider: () -> Float,
    exportMenuPresenting: Boolean,
    exportOrbVisibilityProvider: () -> Float,
    topIsLight: Boolean,
    topGlassPalette: AppPalette,
    basePalette: AppPalette,
    style: ReadingStyle,
    backdrop: GlassBackdrop?,
    onLeftAnchorBounds: (Rect) -> Unit,
    onToggleActivitySheet: () -> Unit,
    onExitSeriesDrillDown: () -> Unit,
    onToggleSeries: () -> Unit,
    onExportAnchorBounds: (Rect) -> Unit,
    onClickExport: () -> Unit,
    modifier: Modifier = Modifier,
    isAnnotationsWall: Boolean = false,
    annotationsBadgeText: String = "",
    onToggleWallFace: (() -> Unit)? = null,
    onExportAnnotations: (() -> Unit)? = null,
) {
    val topPillHeight = 44.dp
    val pillShape = CircleShape
    val powerSave = LocalPowerSaveMode.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val leftCapsuleBackdrop = rememberIsolatedVitroBackdrop(backdrop)
    val rightCapsuleBackdrop = rememberIsolatedVitroBackdrop(backdrop)

    val primaryInk by animateColorAsState(
        targetValue = if (topIsLight) Color(0xFF151720) else Color.White,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "statsTopPrimaryInk",
    )
    val subInk by animateColorAsState(
        targetValue = if (topIsLight) Color(0xFF525666) else Color.White.copy(alpha = 0.84f),
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "statsTopSubInk",
    )
    val dividerColor by animateColorAsState(
        targetValue = if (topIsLight) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.24f),
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "statsTopDivider",
    )
    val dotColor by animateColorAsState(
        targetValue = if (topIsLight) basePalette.accentText else basePalette.primarySoft,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "statsTopDotColor",
    )
    val blurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    val targetGlassTint = if (!topIsLight) {
        Color.Black.copy(alpha = (0.12f + blurLevel * 0.38f).coerceIn(0.12f, 0.50f))
    } else {
        Color(0xFFFAFAFC).copy(alpha = (0.12f + blurLevel * 0.44f).coerceIn(0.12f, 0.56f))
    }
    val glassTintOverride by animateColorAsState(
        targetValue = targetGlassTint,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "statsTopGlassTint",
    )
    val opticalRimBrush = remember(topIsLight) {
        if (topIsLight) {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.72f),
                0.38f to Color.Black.copy(alpha = 0.045f),
                1f to Color.Black.copy(alpha = 0.075f),
            )
        } else {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.28f),
                0.38f to Color.White.copy(alpha = 0.09f),
                1f to Color.White.copy(alpha = 0.16f),
            )
        }
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (activityExpanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "statsTopChevronRot",
    )

    // Left capsule landing recoil bounce matching SharedTopLeftTitlePill in MainSharedTopBar.kt 1:1
    val leftLandBounceScale = remember { Animatable(1f) }
    val leftPopoverHidden by remember(leftPillPresenting) {
        derivedStateOf {
            leftPillVisibilityProvider().coerceIn(0f, 1f) < 0.15f
        }
    }
    var leftRecoilArmed by remember { mutableStateOf(false) }
    LaunchedEffect(leftPopoverHidden, powerSave) {
        if (powerSave) {
            leftRecoilArmed = false
            leftLandBounceScale.snapTo(1f)
        } else if (!leftPopoverHidden) {
            if (leftRecoilArmed) {
                leftLandBounceScale.snapTo(0.92f)
                leftLandBounceScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
                    initialVelocity = 1.1f,
                )
            }
            leftRecoilArmed = false
        } else {
            leftRecoilArmed = true
        }
    }

    // Right capsule landing recoil bounce matching SharedTopRightActionCapsule in MainSharedTopBar.kt 1:1
    val rightLandBounceScale = remember { Animatable(1f) }
    val rightPopoverHidden by remember(exportMenuPresenting) {
        derivedStateOf {
            exportOrbVisibilityProvider().coerceIn(0f, 1f) < 0.15f
        }
    }
    var rightRecoilArmed by remember { mutableStateOf(false) }
    LaunchedEffect(rightPopoverHidden, powerSave) {
        if (powerSave) {
            rightRecoilArmed = false
            rightLandBounceScale.snapTo(1f)
        } else if (!rightPopoverHidden) {
            if (rightRecoilArmed) {
                rightLandBounceScale.snapTo(0.90f)
                rightLandBounceScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.42f, stiffness = 460f),
                    initialVelocity = 1.2f,
                )
            }
            rightRecoilArmed = false
        } else {
            rightRecoilArmed = true
        }
    }

    val latestInSeriesDrillDown by rememberUpdatedState(activeSeriesTitle != null)
    val latestIsAnnotationsWall by rememberUpdatedState(isAnnotationsWall)
    val latestOnToggleActivity by rememberUpdatedState(onToggleActivitySheet)
    val latestOnExitSeries by rememberUpdatedState(onExitSeriesDrillDown)
    val latestOnToggleWallFace by rememberUpdatedState(onToggleWallFace)
    val stableLeftClick = remember(scope) {
        {
            if (latestIsAnnotationsWall) {
                latestOnToggleWallFace?.invoke()
                Unit
            } else if (latestInSeriesDrillDown) {
                scope.launch {
                    leftLandBounceScale.snapTo(0.91f)
                    leftLandBounceScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
                        initialVelocity = 1.1f,
                    )
                }
                latestOnExitSeries()
            } else {
                latestOnToggleActivity()
            }
        }
    }

    Row(
        modifier = modifier.height(topPillHeight),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left Draggable Liquid Glass Capsule (`• 统计 | 本周 · 48分钟 ⌄` or `‹ 系列名 | N卷`)
        // Keep `disableVitroBackdrop = leftCapsuleBackdrop == null` CONSTANT (never toggle on presenting -> zero flash!)
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f, fill = false)
                .height(topPillHeight)
                .onPlaced { coords ->
                    if (!leftPillPresenting) {
                        onLeftAnchorBounds(coords.boundsInRoot())
                    }
                }
                .drawBehind {
                    syncVitroBackdropCoordinates(from = backdrop, to = leftCapsuleBackdrop)
                }
                .graphicsLayer {
                    val vis = leftPillVisibilityProvider().coerceIn(0f, 1f)
                    alpha = if (leftPillPresenting && vis <= 0.01f) 0f else vis
                    val b = leftLandBounceScale.value
                    scaleX = b
                    scaleY = b
                }
                .vitroInteractiveCard(
                    shape = pillShape,
                    variant = Ios27GlassVariant.Chrome,
                    palette = topGlassPalette,
                    style = style,
                    backdrop = leftCapsuleBackdrop,
                    disableVitroBackdrop = leftCapsuleBackdrop == null,
                    verticalOnly = false,
                    maxPullDp = 24.dp,
                    useLayoutOffset = true,
                    pressScaleTarget = 1.06f,
                    showFingerHighlight = true,
                    tintOverride = glassTintOverride,
                    onClick = stableLeftClick,
                )
                .border(width = 0.8.dp, brush = opticalRimBrush, shape = pillShape),
        ) {
            CompositionLocalProvider(
                LocalVitroBackdrop provides null,
                LocalKyantBackdrop provides null,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(start = 15.dp, end = 11.dp),
                ) {
                    if (isAnnotationsWall) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Spacer(Modifier.width(7.5.dp))
                        Text(
                            text = "标注",
                            color = primaryInk,
                            fontSize = 19.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(13.dp)
                                .background(dividerColor),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = annotationsBadgeText.ifBlank { "${periodLabel}标注" },
                            color = subInk,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else if (activeSeriesTitle != null) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = "返回系列总览",
                            tint = primaryInk,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = activeSeriesTitle,
                            color = primaryInk,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(7.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(12.dp)
                                .background(dividerColor),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "${activeSeriesVolumeCount}卷",
                            color = subInk,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Spacer(Modifier.width(7.5.dp))
                        Text(
                            text = "统计",
                            color = primaryInk,
                            fontSize = 19.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(13.dp)
                                .background(dividerColor),
                        )
                        Spacer(Modifier.width(8.dp))

                        Text(
                            text = periodLabel,
                            color = primaryInk,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "· ${formatShortDuration(displaySeconds)}",
                            color = subInk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "展开阅读活跃与时间段",
                            tint = subInk.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer { rotationZ = chevronRotation },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.width(8.dp))

        // Right Draggable Fused `44.dp` Liquid Glass Action Capsule: `按单本 / 按系列 | 🖼`
        // The ENTIRE right capsule serves as the morph anchor & hides atomically when Export menu morphs out!
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .height(topPillHeight)
                .onPlaced { coords ->
                    if (!exportMenuPresenting) {
                        onExportAnchorBounds(coords.boundsInRoot())
                    }
                }
                .drawBehind {
                    syncVitroBackdropCoordinates(from = backdrop, to = rightCapsuleBackdrop)
                }
                .graphicsLayer {
                    val vis = exportOrbVisibilityProvider().coerceIn(0f, 1f)
                    alpha = if (exportMenuPresenting && vis <= 0.01f) 0f else vis
                    val b = rightLandBounceScale.value
                    scaleX = b
                    scaleY = b
                }
                .vitroInteractiveCard(
                    shape = pillShape,
                    variant = Ios27GlassVariant.Chrome,
                    palette = topGlassPalette,
                    style = style,
                    backdrop = rightCapsuleBackdrop,
                    disableVitroBackdrop = rightCapsuleBackdrop == null,
                    verticalOnly = false,
                    maxPullDp = 24.dp,
                    useLayoutOffset = true,
                    pressScaleTarget = 1.06f,
                    showFingerHighlight = true,
                    tintOverride = glassTintOverride,
                    onClick = null,
                )
                .border(width = 0.8.dp, brush = opticalRimBrush, shape = pillShape),
        ) {
            CompositionLocalProvider(
                LocalVitroBackdrop provides null,
                LocalKyantBackdrop provides null,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = 5.dp),
                ) {
                    val seriesInteraction = remember { MutableInteractionSource() }
                    val seriesPressed by seriesInteraction.collectIsPressedAsState()
                    val seriesBtnScale by animateFloatAsState(
                        targetValue = if (seriesPressed) 0.90f else 1f,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
                        label = "statsSeriesBtnScale",
                    )
                    val pillFill by animateColorAsState(
                        targetValue = if (!isAnnotationsWall && groupBySeries) basePalette.primary.copy(alpha = 0.88f) else Color.Transparent,
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        label = "statsSeriesPillFill",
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
                            .clickable(
                                interactionSource = seriesInteraction,
                                indication = null,
                                role = Role.Button,
                                onClickLabel = if (isAnnotationsWall) "切回海报墙" else if (groupBySeries) "按系列合并" else "按单本展示",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!powerSave) {
                                        scope.launch {
                                            rightLandBounceScale.snapTo(0.92f)
                                            rightLandBounceScale.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
                                                initialVelocity = 1.1f,
                                            )
                                        }
                                    }
                                    if (isAnnotationsWall) {
                                        onToggleWallFace?.invoke()
                                    } else {
                                        onToggleSeries()
                                    }
                                },
                            )
                            .padding(horizontal = 10.dp),
                    ) {
                        if (isAnnotationsWall) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    tint = primaryInk.copy(alpha = 0.90f),
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "海报墙",
                                    color = primaryInk,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    maxLines = 1,
                                )
                            }
                        } else {
                            AnimatedContent(
                                targetState = groupBySeries,
                                transitionSpec = {
                                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.86f, animationSpec = spring(0.76f, 460f))) togetherWith
                                        (fadeOut(tween(120)) + scaleOut(targetScale = 0.86f))
                                },
                                label = "statsSeriesToggleContent",
                            ) { isSeries ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isSeries) Icons.Rounded.Layers else Icons.AutoMirrored.Rounded.MenuBook,
                                        contentDescription = null,
                                        tint = if (isSeries) Color.White else primaryInk.copy(alpha = 0.90f),
                                        modifier = Modifier.size(14.5.dp),
                                    )
                                    Text(
                                        text = if (isSeries) "按系列" else "按单本",
                                        color = if (isSeries) Color.White else primaryInk,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .width(1.dp)
                            .height(14.dp)
                            .background(dividerColor),
                    )

                    val exportInteraction = remember { MutableInteractionSource() }
                    val exportPressed by exportInteraction.collectIsPressedAsState()
                    val exportBtnScale by animateFloatAsState(
                        targetValue = if (exportPressed) 0.86f else 1f,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
                        label = "statsExportBtnScale",
                    )
                    val exportEnabled = if (isAnnotationsWall) onExportAnnotations != null else canExport
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .graphicsLayer {
                                scaleX = exportBtnScale
                                scaleY = exportBtnScale
                            }
                            .clickable(
                                interactionSource = exportInteraction,
                                indication = null,
                                enabled = exportEnabled,
                                role = Role.Button,
                                onClickLabel = if (isAnnotationsWall) "导出 Markdown 标注" else "导出画框海报",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (isAnnotationsWall) {
                                        onExportAnnotations?.invoke()
                                    } else {
                                        onClickExport()
                                    }
                                },
                            ),
                    ) {
                        Icon(
                            imageVector = if (isAnnotationsWall) Icons.Rounded.SaveAlt else Icons.Rounded.Image,
                            contentDescription = null,
                            tint = if (exportEnabled) primaryInk.copy(alpha = 0.90f) else primaryInk.copy(alpha = 0.34f),
                            modifier = Modifier.size(17.5.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Real Draggable & Scrubbable Kyant0 + Vitro Liquid Glass Mini-Dock (`周 | 月 | 年 | 全部`)
 * floating right above the main Navigation Dock:
 * - Outer pill uses real Vitro `glassEffect` + iOS 27 Beta 1 adaptive tint + specular optical rim +
 *   live `vitroFingerSpotlight` glow + tactile press swell/buoyancy/overdrag stretch.
 * - Inner indicator is a real interactive Kyant0 `drawBackdrop` refractive liquid glass droplet
 *   (`vibrancy + lens(depthEffect + chromaticAberration) + Highlight.Default`) that lifts up on
 *   touch, tap, or horizontal drag, follows your finger 1:1 across `周 · 月 · 年 · 全部` with
 *   rubber-band overdrag, elastic velocity stretch, and crisp haptic ticks!
 */
/**
 * Computes the reveal opacity of the Stats Mini-Dock (`周 | 月 | 年 | 全部`) during vertical emergence
 * from / retraction toward the Main Navigation Dock.
 * Fades cleanly to `0f` well before the pill slides behind the translucent Main Dock glass
 * (`revealProgress <= 0.46f` when hosted behind Main Dock), working alongside the vertical
 * `clipRect` at Main Dock's top rim so `周 月 年 全` never ghosts through the Main Dock glass.
 */
internal fun computeStatsMiniDockRevealAlpha(
    revealProgress: Float,
    isBehindMainDockSlot: Boolean,
): Float = if (isBehindMainDockSlot) {
    ((revealProgress - 0.54f) / 0.38f).coerceIn(0f, 1f)
} else {
    ((revealProgress - 0.35f) / 0.55f).coerceIn(0f, 1f)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatsBottomPeriodCapsule(
    granularity: StatsGranularity,
    visibleState: State<Boolean>,
    botIsLight: Boolean,
    glassPalette: AppPalette,
    style: ReadingStyle,
    backdrop: GlassBackdrop?,
    onSelectGranularity: (StatsGranularity) -> Unit,
    modifier: Modifier = Modifier,
    riseProgressState: State<Float>? = null,
    riseOffsetDp: Dp = 66.dp,
    botLuminanceState: State<Float>? = null,
    appPalette: AppPalette = glassPalette,
    botIsLightState: State<Boolean>? = null,
    pureAllShowcaseMode: Boolean = false,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val powerSave = LocalPowerSaveMode.current
    val scope = rememberCoroutineScope()

    val count = StatsGranularity.entries.size
    val lastIdx = count - 1
    val pillShape = CircleShape
    val barHeight = 44.dp
    val padDp = 4.dp
    val slotWidth = 54.dp
    val pillWidth = slotWidth * count + padDp * 2
    val overflowPadDp = 18.dp
    val growthDp = 10.dp

    val slotWidthPx = with(density) { slotWidth.toPx() }
    val padPx = with(density) { padDp.toPx() }
    val barHeightPx = with(density) { barHeight.toPx() }
    val overflowPadPx = with(density) { overflowPadDp.toPx() }
    val growthPx = with(density) { growthDp.toPx() }
    val riseOffsetPx = with(density) { riseOffsetDp.toPx() }

    val latestGranularity by rememberUpdatedState(granularity)
    val latestOnSelect by rememberUpdatedState(onSelectGranularity)

    val adaptiveChromeHost = LocalStatsAdaptiveChromeHost.current
    val isPureAllShowcase by remember(adaptiveChromeHost, pureAllShowcaseMode, visibleState) {
        derivedStateOf {
            visibleState.value && (pureAllShowcaseMode || (adaptiveChromeHost?.pureAllShowcaseModeState?.value == true))
        }
    }
    val isAnnotationsWall by remember(adaptiveChromeHost) {
        derivedStateOf {
            adaptiveChromeHost?.wallFaceState?.value == StatsWallFace.AnnotationsWall
        }
    }
    val hasPosterWallContent by remember(adaptiveChromeHost) {
        derivedStateOf {
            adaptiveChromeHost?.hasPosterWallContentState?.value == true
        }
    }
    val usePhotoWallOverlay = !isAnnotationsWall && hasPosterWallContent
    // 1f = populated PosterWall photo backdrop (smoked veil + protective optical rim);
    // 0f = empty PosterWall OR AnnotationsWall clean app canvas (exact 1:1 shadow & crystal glass parity with LiquidNavigationDock!)
    val miniDockAdaptiveEasing = remember { CubicBezierEasing(0.32f, 0.0f, 0.20f, 1.0f) }
    val photoWallOverlayAnim = remember { Animatable(if (usePhotoWallOverlay) 1f else 0f) }
    LaunchedEffect(usePhotoWallOverlay, powerSave) {
        val target = if (usePhotoWallOverlay) 1f else 0f
        if (powerSave) {
            photoWallOverlayAnim.snapTo(target)
        } else if (abs(photoWallOverlayAnim.value - target) > 0.001f) {
            photoWallOverlayAnim.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = 340, easing = miniDockAdaptiveEasing),
            )
        }
    }
    val navBarBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val mainDockBottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(navBarBottom)
    val normalPillBottom = mainDockBottom + 62.dp + 12.dp
    val pureAllPillBottom = mainDockBottom
    val pureAllDropPx = with(density) { (normalPillBottom - pureAllPillBottom).coerceAtLeast(0.dp).toPx() }
    val pureAllProgressState = animateFloatAsState(
        targetValue = if (isPureAllShowcase) 1f else 0f,
        animationSpec = if (powerSave) {
            tween(durationMillis = 1)
        } else {
            spring(
                dampingRatio = 0.84f,
                stiffness = if (isPureAllShowcase) 400f else 540f,
                visibilityThreshold = 0.002f,
            )
        },
        label = "statsMiniDockPureAllDrop",
    )
    val dockTopRimOffsetFromBoxBottomPx = with(density) { 3.dp.toPx() }
    val clipHorizontalMarginPx = with(density) { 64.dp.toPx() }
    val isBehindMainDockSlot = riseProgressState != null

    val internalRevealProgress = if (riseProgressState == null) {
        animateFloatAsState(
            targetValue = if (visibleState.value) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.80f, stiffness = 380f),
            label = "statsMiniDockReveal",
        )
    } else {
        null
    }
    val effectiveRevealState = riseProgressState ?: internalRevealProgress!!

    // Physical liquid-glass droplet animatables matching LiquidNavigationDock feel
    val lensPosAnim = remember { Animatable(granularity.ordinal.toFloat()) }
    val liftAnim = remember { Animatable(0f) }
    val swellAnim = remember { Animatable(0f) }
    val buoyancyAnim = remember { Animatable(0f) }
    val stretchAnim = remember { Animatable(0f) }
    val jellyAnim = remember { Animatable(0f) }

    var isPointerActive by remember { mutableStateOf(false) }
    val spotlightActiveState = remember { mutableStateOf(false) }
    var spotlightPos by remember { mutableStateOf(Offset.Unspecified) }

    // Sync droplet when granularity changes externally (e.g., two-finger pinch zoom!)
    LaunchedEffect(granularity.ordinal) {
        if (!isPointerActive && abs(lensPosAnim.value - granularity.ordinal.toFloat()) > 0.01f) {
            launch {
                liftAnim.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 560f))
                liftAnim.animateTo(0f, spring(dampingRatio = 0.80f, stiffness = 320f))
            }
            lensPosAnim.animateTo(
                targetValue = granularity.ordinal.toFloat(),
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
            )
        }
    }

    val blurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    val distortionLevel = style.glassDistortionLevel.coerceIn(0f, 1f)
    // Continuous draw-phase lightFrac (0f = dark smoked glass + white ink, 1f = light frosted glass + dark ink)
    // Driven via State<Boolean> + snapshotFlow so tab2BotIsLight flips trigger 0 recompositions.
    val latestBotIsLight = rememberUpdatedState(botIsLight)
    val usesGlassMiniDock = !powerSave && com.squartor.reader.ui.glass.LocalSurfaceMaterialMode.current.usesRealtimeBackdrop
    val initialBotIsLight = remember(usesGlassMiniDock, appPalette.isLight) {
        if (!usesGlassMiniDock) appPalette.isLight
        else Snapshot.withoutReadObservation { botIsLightState?.value } ?: botIsLight
    }
    val lightFracAnim = remember { Animatable(if (initialBotIsLight) 1f else 0f) }
    LaunchedEffect(botIsLightState, if (botIsLightState == null) botIsLight else false, powerSave, usesGlassMiniDock, appPalette.isLight) {
        if (!usesGlassMiniDock) {
            lightFracAnim.snapTo(if (appPalette.isLight) 1f else 0f)
            return@LaunchedEffect
        }
        if (botIsLightState != null) {
            snapshotFlow { botIsLightState.value }
                .distinctUntilChanged()
                .collectLatest { isLight ->
                    val target = if (isLight) 1f else 0f
                    if (powerSave) {
                        lightFracAnim.snapTo(target)
                    } else if (abs(lightFracAnim.value - target) > 0.001f) {
                        lightFracAnim.animateTo(
                            targetValue = target,
                            animationSpec = tween(durationMillis = 340, easing = miniDockAdaptiveEasing),
                        )
                    }
                }
        } else {
            val target = if (latestBotIsLight.value) 1f else 0f
            if (powerSave) {
                lightFracAnim.snapTo(target)
            } else if (abs(lightFracAnim.value - target) > 0.001f) {
                lightFracAnim.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 340, easing = miniDockAdaptiveEasing),
                )
            }
        }
    }
    val lightSelectedInk = remember(appPalette) {
        buildAdaptiveGlassPalette(appPalette, isLightSurface = true).accentText
    }
    val darkSelectedInk = remember(appPalette.primarySoft) {
        lerpColor(appPalette.primarySoft, Color.White, 0.26f)
    }
    val lightRestPillFill = remember(appPalette.primary, appPalette.primarySoft, blurLevel) {
        ios27DockRestingPillColorFor(palette = appPalette, blurLevel = blurLevel, isDark = false, isPhotoWall = false)
    }
    val darkPhotoRestPillFill = remember(appPalette.primary, appPalette.primarySoft, blurLevel) {
        ios27DockRestingPillColorFor(palette = appPalette, blurLevel = blurLevel, isDark = true, isPhotoWall = true)
    }
    val darkBaseRestPillFill = remember(appPalette.primary, appPalette.primarySoft, blurLevel) {
        ios27DockRestingPillColorFor(palette = appPalette, blurLevel = blurLevel, isDark = true, isPhotoWall = false)
    }
    val lightRestPillStroke = remember(appPalette.primary) {
        ios27DockRestingPillStrokeColorFor(palette = appPalette, isDark = false, isPhotoWall = false)
    }
    val darkRestPillStroke = remember(appPalette.primary) {
        ios27DockRestingPillStrokeColorFor(palette = appPalette, isDark = true, isPhotoWall = true)
    }
    val lightInactiveInk = Color(0xFF3A3D4A)
    val darkInactiveInk = Color.White.copy(alpha = 0.84f)
    val lightOpticalRimBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.80f),
            0.38f to Color.Black.copy(alpha = 0.06f),
            1f to Color.Black.copy(alpha = 0.11f),
        )
    }
    val darkOpticalRimBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.30f),
            0.38f to Color.White.copy(alpha = 0.10f),
            1f to Color.White.copy(alpha = 0.18f),
        )
    }
    // Luminous clean-canvas Liquid Glass rims matching LiquidNavigationDock 1:1 on AnnotationsWall
    // (zero heavy dark-bottom emboss stroke!)
    val lightCleanGlassRimBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.56f),
            0.36f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.032f),
        )
    }
    val darkCleanGlassRimBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.28f),
            0.38f to Color.White.copy(alpha = 0.07f),
            1f to Color.White.copy(alpha = 0.14f),
        )
    }
    val cleanDockTint = remember(appPalette.isLight, blurLevel) {
        val ease = 0.25f * blurLevel + 0.75f * blurLevel * blurLevel
        if (!appPalette.isLight) {
            Color.Black.copy(alpha = (ease * 0.26f).coerceIn(0f, 0.28f))
        } else {
            Color(0xFFFAFAFC).copy(alpha = (ease * 0.24f).coerceIn(0f, 0.26f))
        }
    }
    val selectedLabelStyle = remember {
        TextStyle(
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }
    val unselectedLabelStyle = remember {
        TextStyle(
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }

    if (riseProgressState == null && effectiveRevealState.value <= 0.005f) return

    if (!powerSave) {
        remember { com.squartor.reader.PrebakedOuterShadow.getBitmap() }
    }
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val useKyantDroplet = !powerSave &&
        surfaceMaterial.usesDynamicDropletShaders &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val miniDockFreezeLayer = rememberGraphicsLayer()
    val miniDockRecordTracker = remember {
        object {
            var recordedAtLeastOnce = false
            var freezeValid = false
            var freezeW = 0
            var freezeH = 0
            var freezeBaseSig = 0
            var freezeFullSig = 0
        }
    }
    val miniDockKyantBackdrop = rememberLayerBackdrop {
        if (!miniDockRecordTracker.recordedAtLeastOnce || liftAnim.value > 0.008f) {
            miniDockRecordTracker.recordedAtLeastOnce = true
            drawContent()
        }
    }
    LaunchedEffect(miniDockKyantBackdrop, useKyantDroplet, miniDockFreezeLayer, powerSave) {
        miniDockKyantBackdrop.graphicsLayer.compositingStrategy = if (useKyantDroplet) {
            androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        } else {
            androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
        }
        if (powerSave) {
            miniDockFreezeLayer.compositingStrategy =
                androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
            miniDockRecordTracker.freezeValid = false
        }
    }
    DisposableEffect(miniDockKyantBackdrop, miniDockFreezeLayer) {
        onDispose {
            miniDockKyantBackdrop.graphicsLayer.compositingStrategy =
                androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
            miniDockFreezeLayer.compositingStrategy =
                androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
        }
    }
    val staticDropletHighlight = remember { Highlight.Default.copy(alpha = 0.95f) }

    fun rubberBandOverdrag(over: Float, limit: Float): Float {
        val a = abs(over)
        val s = if (over >= 0f) 1f else -1f
        return s * (limit * a) / (a + limit * 1.4f)
    }

    fun posToIndex(xPx: Float): Float {
        val raw = ((xPx - padPx) / slotWidthPx) - 0.5f
        return when {
            raw < 0f -> rubberBandOverdrag(raw, 0.36f)
            raw > lastIdx -> lastIdx + rubberBandOverdrag(raw - lastIdx, 0.36f)
            else -> raw
        }
    }

    // Outer stationary wrapper anchored directly above the Main Dock top rim (and lowered via layout
    // `.offset` to the comfortable bottom resting dock spot when Main Dock hides in `All` pure showcase mode).
    // Applies a strict vertical `clipRect` right at Main Dock's top rim during rise/retract so ZERO pixels
    // (neither `周 月 年 全` labels nor outer shadow) can ever bleed behind the translucent Main Dock glass!
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .offset {
                val dropY = (pureAllDropPx * pureAllProgressState.value).roundToInt()
                IntOffset(0, dropY)
            }
            .width(pillWidth + overflowPadDp * 2)
            .height(barHeight + overflowPadDp * 2)
            .drawWithContent {
                val p = effectiveRevealState.value
                val revealAlpha = computeStatsMiniDockRevealAlpha(p, isBehindMainDockSlot)
                val pureAllP = pureAllProgressState.value
                // Completely faded out before sliding behind Main Dock glass, OR leaving Tab 2 while lowered in
                // Pure-All showcase mode (occupying Main Dock's exact Y slot): immediately skip draw so ZERO ghost
                // pixels of `周 月 年 全` can ever bleed through the translucent Main Dock during tab switches!
                if (revealAlpha <= 0.004f || (isBehindMainDockSlot && !visibleState.value && pureAllP > 0.02f)) {
                    return@drawWithContent
                }
                if (isBehindMainDockSlot && !(visibleState.value && isPureAllShowcase)) {
                    val dropY = pureAllDropPx * pureAllP
                    val clipBottomY = (size.height - dockTopRimOffsetFromBoxBottomPx - dropY).coerceAtLeast(0f)
                    if (clipBottomY <= 0.5f) {
                        return@drawWithContent
                    }
                    clipRect(
                        left = -clipHorizontalMarginPx,
                        top = -clipHorizontalMarginPx,
                        right = size.width + clipHorizontalMarginPx,
                        bottom = clipBottomY,
                    ) {
                        this@drawWithContent.drawContent()
                    }
                } else {
                    this@drawWithContent.drawContent()
                }
            },
    ) {
    // Inner GPU-animated pill container: fades smoothly to 0f BEFORE reaching Main Dock's top rim,
    // and blits cached `miniDockFreezeLayer` in-flight for 0.02ms zero-blur 144Hz tab switching!
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = effectiveRevealState.value
                translationY = (1f - p) * riseOffsetPx
                val sc = 0.80f + 0.20f * p.coerceIn(0f, 1.06f)
                scaleX = sc
                scaleY = sc
                alpha = computeStatsMiniDockRevealAlpha(p, isBehindMainDockSlot)
            }
            .drawWithContent {
                val p = effectiveRevealState.value
                val revealAlpha = computeStatsMiniDockRevealAlpha(p, isBehindMainDockSlot)
                if (revealAlpha <= 0.004f) {
                    return@drawWithContent
                }
                val pureAllP = pureAllProgressState.value
                val isPureAllSettled = pureAllP <= 0.005f || pureAllP >= 0.995f
                val inFlight = riseProgressState != null && p < 0.995f && liftAnim.value <= 0.008f
                val wPx = size.width.roundToInt()
                val hPx = size.height.roundToInt()
                val baseSig = (((granularity.ordinal * 31 + appPalette.primary.hashCode()) * 31 +
                    (if (appPalette.isLight) 1 else 0)) * 31 +
                    (blurLevel * 1000f).roundToInt()) * 31 +
                    surfaceMaterial.ordinal
                val fullSig = ((baseSig * 31 + (if (lightFracAnim.value >= 0.5f) 1 else 0)) * 31 +
                    (if (pureAllP >= 0.5f) 1 else 0)) * 31 +
                    (if (photoWallOverlayAnim.value >= 0.5f) 1 else 0)
                if (!powerSave && riseProgressState != null && wPx > 1 && hPx > 1) {
                    if (inFlight) {
                        // Reuse already-captured settled pill texture (0.02ms blit, 0 Vitro blur, 0 mid-flight recording!)
                        if (miniDockRecordTracker.freezeValid &&
                            miniDockRecordTracker.freezeW == wPx &&
                            miniDockRecordTracker.freezeH == hPx &&
                            miniDockRecordTracker.freezeBaseSig == baseSig &&
                            miniDockRecordTracker.freezeFullSig == fullSig
                        ) {
                            drawLayer(miniDockFreezeLayer)
                            return@drawWithContent
                        }
                    } else if (
                        isPureAllSettled &&
                        miniDockRecordTracker.recordedAtLeastOnce &&
                        !lightFracAnim.isRunning &&
                        !photoWallOverlayAnim.isRunning &&
                        liftAnim.value <= 0.008f &&
                        swellAnim.value <= 0.005f &&
                        abs(buoyancyAnim.value) <= 0.005f &&
                        abs(stretchAnim.value) <= 0.5f &&
                        (!miniDockRecordTracker.freezeValid ||
                            miniDockRecordTracker.freezeW != wPx ||
                            miniDockRecordTracker.freezeH != hPx ||
                            miniDockRecordTracker.freezeFullSig != fullSig)
                    ) {
                        // Capture once when fully settled & miniDockKyantBackdrop is idle (0 nested Offscreen recordings!)
                        if (miniDockFreezeLayer.compositingStrategy !=
                            androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
                        ) {
                            miniDockFreezeLayer.compositingStrategy =
                                androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
                        }
                        miniDockFreezeLayer.record(size = IntSize(wPx, hPx)) {
                            this@drawWithContent.drawContent()
                        }
                        miniDockRecordTracker.freezeValid = true
                        miniDockRecordTracker.freezeW = wPx
                        miniDockRecordTracker.freezeH = hPx
                        miniDockRecordTracker.freezeBaseSig = baseSig
                        miniDockRecordTracker.freezeFullSig = fullSig
                        drawLayer(miniDockFreezeLayer)
                        return@drawWithContent
                    }
                }
                this@drawWithContent.drawContent()
            },
    ) {
        // Layer A: Recorded Frosted Vitro Pill + Crisp Text Labels (sampled by the lifted Kyant0 refractive droplet!)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (useKyantDroplet) {
                        Modifier
                            .drawBehind {
                                if (liftAnim.value > 0.008f) {
                                    lensPosAnim.value
                                }
                            }
                            .layerBackdrop(miniDockKyantBackdrop)
                    } else {
                        Modifier
                    },
                ),
        ) {
            val useLiveVitroMini = usesGlassMiniDock &&
                surfaceMaterial.usesOpticalRefraction &&
                !powerSave
            Box(
                modifier = Modifier
                    .width(pillWidth)
                    .height(barHeight)
                    .drawBehind {
                        if (!useLiveVitroMini &&
                            !powerSave &&
                            size.width > 1f &&
                            size.height > 1f &&
                            drawContext.canvas.nativeCanvas.isHardwareAccelerated
                        ) {
                            val s = swellAnim.value
                            val b = buoyancyAnim.value
                            val zScale = 1f - b * 0.028f + s * 0.018f
                            val scaledW = size.width * zScale
                            val scaledH = size.height * zScale
                            val tx = stretchAnim.value
                            val lf = lightFracAnim.value.coerceIn(0f, 1f)
                            val photoW = photoWallOverlayAnim.value.coerceIn(0f, 1f)
                            val lum = botLuminanceState?.value ?: (if (lf > 0.5f) 0.84f else 0.28f)
                            val lightShadowAlpha = Ios26AdaptiveGlassPhysics.computeLightPillShadowAlpha(
                                baseAlpha = 0.082f,
                                luminance = lum,
                            )
                            val photoAlpha = lerp(0.24f, lightShadowAlpha, lf)
                            val photoSpreadPx = lerp(12.dp.toPx(), 10.5.dp.toPx(), lf)
                            // Clean-canvas shadow matching LiquidDockPillBase 1:1 (whisper halo in Light, 0 in Dark)
                            val cleanAlpha = 0.072f * lf
                            val cleanSpreadPx = 10.5.dp.toPx()
                            val finalShadowAlpha = lerp(cleanAlpha, photoAlpha, photoW)
                            if (finalShadowAlpha > 0.004f) {
                                com.squartor.reader.PrebakedOuterShadow.draw(
                                    scope = this,
                                    left = (size.width - scaledW) * 0.5f + tx,
                                    top = (size.height - scaledH) * 0.5f,
                                    width = scaledW,
                                    height = scaledH,
                                    spreadPx = lerp(cleanSpreadPx, photoSpreadPx, photoW) * zScale,
                                    tint = Color.Black,
                                    alpha = finalShadowAlpha,
                                    cornerRadiusPx = scaledH * 0.5f,
                                )
                            }
                        }
                    }
                    .graphicsLayer {
                        val s = swellAnim.value
                        val b = buoyancyAnim.value
                        val zScale = 1f - b * 0.028f + s * 0.018f
                        scaleX = zScale
                        scaleY = zScale
                        translationX = stretchAnim.value
                    }
                    .ios27GlassSurface(
                        shape = pillShape,
                        palette = appPalette,
                        style = style,
                        variant = Ios27GlassVariant.Chrome,
                        backdrop = backdrop,
                        tintOverride = Color.Transparent,
                        showContrastBorder = false,
                        shadowScale = if (useLiveVitroMini) 1f else 0f,
                        showFingerHighlight = false,
                    )
                    .drawWithContent {
                        val lf = if (usesGlassMiniDock) lightFracAnim.value.coerceIn(0f, 1f) else if (appPalette.isLight) 1f else 0f
                        val photoW = photoWallOverlayAnim.value.coerceIn(0f, 1f)
                        val annotW = 1f - photoW
                        val lum = botLuminanceState?.value ?: (if (lf > 0.5f) 0.84f else 0.28f)
                        val r = size.height * 0.5f
                        // Always draw the adaptive smoked contrast veil over PosterWall (including Live Liquid Glass
                        // and Single-Pass AGSL!) so white `周/月/年/全部` labels stay razor-sharp over bright Manga B&W.
                        if (usesGlassMiniDock) {
                            if (photoW > 0.005f) {
                                val veilColor = Ios26AdaptiveGlassPhysics.computeAdaptiveVeilColor(
                                    appIsLight = appPalette.isLight,
                                    blurLevel = blurLevel,
                                    lightFrac = lf,
                                    luminance = lum,
                                    // tintOverride is Color.Transparent, so Mini-Dock always owns its full
                                    // adaptive smoked dark veil in BOTH Light and Dark modes over bright Manga B&W!
                                    standaloneNeutralVitro = true,
                                )
                                val weightedVeilAlpha = veilColor.alpha * photoW
                                if (weightedVeilAlpha > 0.005f) {
                                    drawRoundRect(
                                        color = veilColor.copy(alpha = weightedVeilAlpha),
                                        cornerRadius = CornerRadius(r, r),
                                    )
                                }
                            }
                            if (annotW > 0.005f) {
                                // Pure luminous Liquid Glass tint matching LiquidNavigationDock (zero milky matte haze!)
                                val cleanTintAlpha = cleanDockTint.alpha * annotW
                                if (cleanTintAlpha > 0.004f) {
                                    drawRoundRect(
                                        color = cleanDockTint.copy(alpha = cleanTintAlpha),
                                        cornerRadius = CornerRadius(r, r),
                                    )
                                }
                            }
                        }
                        this@drawWithContent.drawContent()
                        if (useLiveVitroMini) {
                            // Live Vitro / Single-Pass AGSL already renders SDF/Fresnel specular rim in one pass
                            // (skip external rim stroke so zero double outline can ever expose).
                            return@drawWithContent
                        }
                        val strokePx = lerp(0.65.dp.toPx(), 0.85.dp.toPx(), photoW)
                        val half = strokePx * 0.5f
                        val rimW = (size.width - strokePx).coerceAtLeast(1f)
                        val rimH = (size.height - strokePx).coerceAtLeast(1f)
                        val rimR = rimH * 0.5f
                        if (photoW > 0.005f) {
                            if (lf > 0.005f) {
                                drawRoundRect(
                                    brush = lightOpticalRimBrush,
                                    topLeft = Offset(half, half),
                                    size = Size(rimW, rimH),
                                    cornerRadius = CornerRadius(rimR, rimR),
                                    alpha = lf * photoW,
                                    style = Stroke(width = strokePx),
                                )
                            }
                            if (1f - lf > 0.005f) {
                                drawRoundRect(
                                    brush = darkOpticalRimBrush,
                                    topLeft = Offset(half, half),
                                    size = Size(rimW, rimH),
                                    cornerRadius = CornerRadius(rimR, rimR),
                                    alpha = (1f - lf) * photoW,
                                    style = Stroke(width = strokePx),
                                )
                            }
                        }
                        if (annotW > 0.005f) {
                            if (lf > 0.005f) {
                                drawRoundRect(
                                    brush = lightCleanGlassRimBrush,
                                    topLeft = Offset(half, half),
                                    size = Size(rimW, rimH),
                                    cornerRadius = CornerRadius(rimR, rimR),
                                    alpha = lf * annotW,
                                    style = Stroke(width = strokePx),
                                )
                            }
                            if (1f - lf > 0.005f) {
                                drawRoundRect(
                                    brush = darkCleanGlassRimBrush,
                                    topLeft = Offset(half, half),
                                    size = Size(rimW, rimH),
                                    cornerRadius = CornerRadius(rimR, rimR),
                                    alpha = (1f - lf) * annotW,
                                    style = Stroke(width = strokePx),
                                )
                            }
                        }
                    }
                    .vitroFingerSpotlight(
                        shape = pillShape,
                        accentColor = appPalette.primary,
                        isDarkSurface = !appPalette.isLight,
                        enabled = !powerSave,
                        externalPointer = true,
                        pressedState = spotlightActiveState,
                        pointerProvider = { spotlightPos },
                        maxRadiusDp = 64.dp,
                        intensity = 1.2f,
                    ),
            ) {
                CompositionLocalProvider(
                    LocalVitroBackdrop provides null,
                    LocalKyantBackdrop provides null,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padDp),
                    ) {
                        // At-rest translucent active droplet (draw-phase smooth tint interpolation, 0 recompositions)
                        Box(
                            modifier = Modifier
                                .graphicsLayer {
                                    val t = liftAnim.value.coerceIn(0f, 1f)
                                    val j = jellyAnim.value.coerceIn(-0.14f, 0.14f)
                                    translationX = lensPosAnim.value * slotWidthPx
                                    scaleX = 1f + abs(j)
                                    scaleY = 1f - abs(j) * 0.65f
                                    alpha = if (useKyantDroplet) (1f - t * 0.85f).coerceIn(0f, 1f) else 1f
                                }
                                .width(slotWidth)
                                .fillMaxHeight()
                                .drawBehind {
                                    val lf = lightFracAnim.value.coerceIn(0f, 1f)
                                    val photoW = photoWallOverlayAnim.value.coerceIn(0f, 1f)
                                    val darkFill = lerpColor(darkBaseRestPillFill, darkPhotoRestPillFill, photoW)
                                    val r = size.height * 0.5f
                                    drawRoundRect(
                                        color = lerpColor(darkFill, lightRestPillFill, lf),
                                        cornerRadius = CornerRadius(r, r),
                                    )
                                },
                        )

                        val baseLabelPunchPath = remember { Path() }
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContent {
                                    val t = if (useKyantDroplet) liftAnim.value.coerceIn(0f, 1f) else 0f
                                    if (t > 0.008f) {
                                        val j = jellyAnim.value.coerceIn(-0.14f, 0.14f)
                                        val curW = (slotWidthPx + growthPx * 2f * t) * (1f + abs(j))
                                        val curH = ((barHeightPx - padPx * 2f).coerceAtLeast(1f) + growthPx * 2f * t) * (1f - abs(j) * 0.55f)
                                        val cx = (lensPosAnim.value + 0.5f) * slotWidthPx + stretchAnim.value
                                        val cy = size.height * 0.5f
                                        baseLabelPunchPath.rewind()
                                        baseLabelPunchPath.addRoundRect(
                                            RoundRect(
                                                left = cx - curW * 0.5f,
                                                top = cy - curH * 0.5f,
                                                right = cx + curW * 0.5f,
                                                bottom = cy + curH * 0.5f,
                                                cornerRadius = CornerRadius(curH * 0.5f, curH * 0.5f),
                                            ),
                                        )
                                        clipPath(baseLabelPunchPath, clipOp = ClipOp.Difference) {
                                            this@drawWithContent.drawContent()
                                        }
                                    } else {
                                        drawContent()
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatsGranularity.entries.forEach { item ->
                                val selected = item == granularity
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .width(slotWidth)
                                        .fillMaxHeight(),
                                ) {
                                    BasicText(
                                        text = item.shortLabel,
                                        style = if (selected) selectedLabelStyle else unselectedLabelStyle,
                                        color = ColorProducer {
                                            val lf = lightFracAnim.value.coerceIn(0f, 1f)
                                            if (selected) {
                                                lerpColor(darkSelectedInk, lightSelectedInk, lf)
                                            } else {
                                                lerpColor(darkInactiveInk, lightInactiveInk, lf)
                                            }
                                        },
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Layer B: Real Lifted Refractive Kyant0 Liquid Glass Droplet (1:1 parity with Main Navigation Dock!)
        // Composites live poster-wall root backdrop + miniDockKyantBackdrop with zero opaque fill so rainbow
        // chromatic aberration & convex magnification glow vividly while dragging across `周 · 月 · 年 · 全部`!
        if (useKyantDroplet) {
            val rootKyantBackdrop = LocalKyantBackdrop.current
            val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
            val rootPreBlurredHolder = remember(backdrop, preBlurredBackdrops) {
                findPreBlurredBackdrop(backdrop, preBlurredBackdrops)
            }
            val effectiveMiniDockKyantBackdrop = remember(rootPreBlurredHolder, rootKyantBackdrop, miniDockKyantBackdrop) {
                val inverseScope = GraphicsLayerScope()
                object : Backdrop {
                    override val isCoordinatesDependent: Boolean = true
                    override fun DrawScope.drawBackdrop(
                        density: Density,
                        coordinates: LayoutCoordinates?,
                        layerBlock: (GraphicsLayerScope.() -> Unit)?,
                    ) {
                        val preHolder = rootPreBlurredHolder
                        val srcCoords = preHolder?.sourceCoords?.takeIf { it.isAttached }
                        if (preHolder != null &&
                            preHolder.hasBaked &&
                            srcCoords != null &&
                            coordinates != null &&
                            coordinates.isAttached
                        ) {
                            val offset = try {
                                srcCoords.localPositionOf(coordinates, Offset.Zero)
                            } catch (_: Exception) {
                                coordinates.positionInWindow() - srcCoords.positionInWindow()
                            }
                            if (offset.x.isFinite() && offset.y.isFinite()) {
                                withTransform({
                                    if (layerBlock != null) {
                                        inverseScope.scaleX = 1f
                                        inverseScope.scaleY = 1f
                                        inverseScope.translationX = 0f
                                        inverseScope.translationY = 0f
                                        inverseScope.transformOrigin = TransformOrigin(0f, 0f)
                                        inverseScope.layerBlock()
                                        val sx = inverseScope.scaleX
                                        val sy = inverseScope.scaleY
                                        if (sx != 1f || sy != 1f) {
                                            scale(
                                                scaleX = if (sx != 0f) 1f / sx else 1f,
                                                scaleY = if (sy != 0f) 1f / sy else 1f,
                                                pivot = Offset.Zero,
                                            )
                                        }
                                    }
                                    translate(left = -offset.x, top = -offset.y)
                                }) {
                                    drawLayer(preHolder.outputLayer)
                                }
                            }
                        } else if (rootKyantBackdrop != null) {
                            with(rootKyantBackdrop) {
                                drawBackdrop(density, coordinates, layerBlock)
                            }
                        }
                        with(miniDockKyantBackdrop) {
                            drawBackdrop(density, coordinates, layerBlock)
                        }
                    }
                }
            }
            val baseInnerH = (barHeightPx - padPx * 2f).coerceAtLeast(1f)
            val fixedW = (slotWidthPx + growthPx * 2f).roundToInt().coerceAtLeast(1)
            val fixedH = (baseInnerH + growthPx * 2f).roundToInt().coerceAtLeast(1)
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .layout { measurable, _ ->
                        val placeable = measurable.measure(Constraints.fixed(fixedW, fixedH))
                        layout(fixedW, fixedH) { placeable.placeRelative(0, 0) }
                    }
                    .drawWithContent {
                        if (liftAnim.value > 0.008f) {
                            drawContent()
                        }
                    }
                    .drawBackdrop(
                        backdrop = effectiveMiniDockKyantBackdrop,
                        shape = { CircleShape },
                        effects = {
                            vibrancy()
                            lens(
                                refractionHeight = 12.dp.toPx(),
                                refractionAmount = 24.dp.toPx(),
                                depthEffect = true,
                                chromaticAberration = true,
                            )
                        },
                        highlight = { staticDropletHighlight },
                        shadow = null,
                        innerShadow = null,
                        layerBlock = {
                            val t = liftAnim.value.coerceIn(0f, 1f)
                            clip = true
                            shape = CircleShape
                            if (t <= 0.008f) {
                                alpha = 0f
                            } else {
                                val j = jellyAnim.value.coerceIn(-0.14f, 0.14f)
                                val curW = (slotWidthPx + growthPx * 2f * t) * (1f + abs(j))
                                val curH = (baseInnerH + growthPx * 2f * t) * (1f - abs(j) * 0.55f)
                                val centerX = overflowPadPx + padPx + (lensPosAnim.value + 0.5f) * slotWidthPx + stretchAnim.value
                                val centerY = overflowPadPx + barHeightPx * 0.5f
                                transformOrigin = TransformOrigin(0f, 0f)
                                translationX = centerX - curW * 0.5f
                                translationY = centerY - curH * 0.5f
                                scaleX = (curW / fixedW.toFloat().coerceAtLeast(1f)).coerceAtLeast(0.01f)
                                scaleY = (curH / fixedH.toFloat().coerceAtLeast(1f)).coerceAtLeast(0.01f)
                                alpha = t
                            }
                        },
                        onDrawBackdrop = { drawBg ->
                            val t = liftAnim.value.coerceIn(0f, 1f)
                            scale(scaleX = 1f - 0.08f * t, scaleY = 1f - 0.12f * t) {
                                drawBg()
                            }
                        },
                        onDrawSurface = {
                            val t = liftAnim.value.coerceIn(0f, 1f)
                            val lf = lightFracAnim.value.coerceIn(0f, 1f)
                            val r = size.minDimension * 0.5f
                            drawRoundRect(
                                color = Color.White.copy(alpha = lerp(0.04f, 0.07f, lf) * t),
                                cornerRadius = CornerRadius(r, r),
                            )
                        },
                    ),
            )

            // Layer B2: Clipped Convex Magnified Label Overlay inside the lifted droplet (matching Main Dock LENS_MAGNIFY!)
            val dropletClipPath = remember { Path() }
            Row(
                modifier = Modifier
                    .clearAndSetSemantics {}
                    .width(pillWidth)
                    .height(barHeight)
                    .drawWithContent {
                        val t = liftAnim.value.coerceIn(0f, 1f)
                        if (t <= 0.008f) return@drawWithContent
                        val j = jellyAnim.value.coerceIn(-0.14f, 0.14f)
                        val curW = (slotWidthPx + growthPx * 2f * t) * (1f + abs(j))
                        val curH = (baseInnerH + growthPx * 2f * t) * (1f - abs(j) * 0.55f)
                        val cx = padPx + (lensPosAnim.value + 0.5f) * slotWidthPx + stretchAnim.value
                        val cy = barHeightPx * 0.5f
                        dropletClipPath.rewind()
                        dropletClipPath.addRoundRect(
                            RoundRect(
                                left = cx - curW * 0.5f,
                                top = cy - curH * 0.5f,
                                right = cx + curW * 0.5f,
                                bottom = cy + curH * 0.5f,
                                cornerRadius = CornerRadius(curH * 0.5f, curH * 0.5f),
                            ),
                        )
                        clipPath(dropletClipPath) {
                            this@drawWithContent.drawContent()
                        }
                    }
                    .padding(padDp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatsGranularity.entries.forEach { item ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(slotWidth)
                            .fillMaxHeight()
                            .graphicsLayer {
                                val t = liftAnim.value.coerceIn(0f, 1f)
                                val mag = 1f + 0.24f * t
                                scaleX = mag
                                scaleY = mag
                                alpha = t
                            },
                    ) {
                        BasicText(
                            text = item.shortLabel,
                            style = selectedLabelStyle,
                            color = ColorProducer {
                                val lf = lightFracAnim.value.coerceIn(0f, 1f)
                                lerpColor(darkSelectedInk, lightSelectedInk, lf)
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Layer C: Unified Interactive Tap + 1:1 Horizontal Scrub Drag Gesture Layer
        Box(
            modifier = Modifier
                .width(pillWidth)
                .height(barHeight)
                .pointerInput(count, slotWidthPx, padPx) {
                    val touchSlop = viewConfiguration.touchSlop * 0.45f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (effectiveRevealState.value < 0.5f) return@awaitEachGesture
                        isPointerActive = true
                        spotlightPos = down.position
                        spotlightActiveState.value = true

                        val startX = down.position.x
                        var prevX = startX
                        var dragged = false
                        var activeIndex = latestGranularity.ordinal

                        // Immediate tactile press response: swell pill, dip buoyancy, lift refractive glass droplet!
                        scope.launch { swellAnim.animateTo(1f, spring(0.70f, 520f)) }
                        scope.launch { buoyancyAnim.animateTo(1f, spring(0.72f, 520f)) }
                        scope.launch { liftAnim.animateTo(1f, spring(0.72f, 540f)) }

                        val initialHoverIdx = posToIndex(startX).roundToInt().coerceIn(0, lastIdx)
                        if (initialHoverIdx != activeIndex) {
                            scope.launch {
                                lensPosAnim.animateTo(
                                    initialHoverIdx.toFloat(),
                                    spring(dampingRatio = 0.72f, stiffness = 420f),
                                )
                            }
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                // Finger lifted: commit final slot cleanly
                                val releasePos = posToIndex(change.position.x)
                                val finalIdx = releasePos.roundToInt().coerceIn(0, lastIdx)
                                if (finalIdx != latestGranularity.ordinal) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    latestOnSelect(StatsGranularity.entries[finalIdx])
                                } else if (!dragged) {
                                    // Crisp subtle click tick even on same-item tap
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                break
                            }

                            val curX = change.position.x
                            spotlightPos = change.position
                            val dx = curX - prevX
                            prevX = curX

                            if (!dragged && abs(curX - startX) > touchSlop) {
                                dragged = true
                            }

                            if (dragged) {
                                change.consume()
                                val livePos = posToIndex(curX)
                                val overStretch = when {
                                    livePos < 0f -> livePos * 14.dp.toPx()
                                    livePos > lastIdx -> (livePos - lastIdx) * 14.dp.toPx()
                                    else -> 0f
                                }
                                val velocityJelly = (dx / slotWidthPx).coerceIn(-0.14f, 0.14f)
                                scope.launch {
                                    lensPosAnim.snapTo(livePos)
                                    stretchAnim.snapTo(overStretch)
                                    jellyAnim.snapTo(velocityJelly)
                                }

                                val hoveredIdx = livePos.roundToInt().coerceIn(0, lastIdx)
                                if (hoveredIdx != activeIndex) {
                                    activeIndex = hoveredIdx
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    latestOnSelect(StatsGranularity.entries[hoveredIdx])
                                }
                            }
                        }

                        // Settle back with liquid spring rebound!
                        isPointerActive = false
                        spotlightActiveState.value = false
                        val settledIdx = latestGranularity.ordinal.toFloat()
                        scope.launch { lensPosAnim.animateTo(settledIdx, spring(0.72f, 380f)) }
                        scope.launch { stretchAnim.animateTo(0f, spring(0.68f, 360f)) }
                        scope.launch { jellyAnim.animateTo(0f, spring(0.62f, 320f)) }
                        scope.launch { swellAnim.animateTo(0f, spring(0.74f, 400f)) }
                        scope.launch { buoyancyAnim.animateTo(0f, spring(0.70f, 420f)) }
                        scope.launch {
                            if (!dragged) delay(110L)
                            liftAnim.animateTo(0f, spring(0.78f, 340f))
                        }
                    }
                },
        )
    }
    }
}
