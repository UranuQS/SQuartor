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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Schedule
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.FilterQuality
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
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.ColorUtils
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.squartor.reader.AmbientSubpageBackground
import com.squartor.reader.ui.glass.floatingScrollEdgeBlurFade
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.displayAppZh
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
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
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
 * Borderless iOS 27 / spatial glass Reading Rhythm Chart hosted directly on the unified Stats Dashboard
 * glass surface (zero nested box or border), with dashed reference lines, soft recessed tracks,
 * luminous vertical gradient bars, and effortless tap/drag scrubbing.
 */
@Composable
internal fun DashboardReadingRhythmCard(
    granularity: StatsGranularity,
    spines: List<DaySpineItem>,
    maxSpineSeconds: Int,
    avgPerActiveSeconds: Int,
    selectedIndex: Int?,
    palette: AppPalette,
    accentColor: Color,
    titleInk: Color,
    subInk: Color,
    onSelectionChanged: (Int?, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val textMeasurer = rememberTextMeasurer()

    val latestSpines by rememberUpdatedState(spines)
    val latestSelected by rememberUpdatedState(selectedIndex)
    val latestOnSelection by rememberUpdatedState(onSelectionChanged)

    var stageWidthPx by remember { mutableFloatStateOf(1f) }
    val isLight = palette.isLight
    val activeScrub = selectedIndex?.let { spines.getOrNull(it) }

    val chartTitle = when (granularity) {
        StatsGranularity.Week -> "每日阅读分布"
        StatsGranularity.Month -> "本月阅读趋势"
        StatsGranularity.Year -> "年度阅读趋势"
        StatsGranularity.All -> "阅读活跃分布"
    }
    val baselineColor = if (isLight) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.15f)
    val emptyDotColor = if (isLight) Color.Black.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.24f)
    val highlightBeamColor = if (isLight) accentColor.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.10f)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 7f), 0f) }
    val needlePath = remember { Path() }
    val avgLabelText = remember(avgPerActiveSeconds) {
        if (avgPerActiveSeconds > 0) "均 ${formatShortDuration(avgPerActiveSeconds)}" else ""
    }
    val avgLabelStyle = remember(accentColor, isLight) {
        TextStyle(
            color = if (isLight) accentColor else lerpColor(accentColor, Color.White, 0.28f),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }
    val avgLabelLayout = remember(avgLabelText, avgLabelStyle, textMeasurer) {
        if (avgLabelText.isNotEmpty()) {
            textMeasurer.measure(text = avgLabelText, style = avgLabelStyle, maxLines = 1, softWrap = false)
        } else {
            null
        }
    }

    Column(
        modifier = modifier.padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Card Header: Live Scrub Inspector or Chart Title + Peak Scale Reference
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (activeScrub != null) accentColor else accentColor.copy(alpha = 0.72f)),
                )
                Text(
                    text = if (activeScrub != null) {
                        "${activeScrub.scrubDateLabel} · ${if (activeScrub.totalSeconds > 0) formatPlainDuration(activeScrub.totalSeconds) else "未阅读"}"
                    } else {
                        chartTitle
                    },
                    color = if (activeScrub != null) titleInk else titleInk.copy(alpha = 0.88f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
            Text(
                text = if (maxSpineSeconds > 0) "峰值 ${formatShortDuration(maxSpineSeconds)}" else "暂无记录",
                color = subInk,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
        }

        // Interactive Bar Chart Stage + X-Axis Labels
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached && coords.size.width > 0) {
                        stageWidthPx = coords.size.width.toFloat()
                    }
                }
                .pointerInput(spines.size) {
                    if (spines.isEmpty()) return@pointerInput

                    fun indexForX(x: Float, width: Float): Int {
                        val count = latestSpines.size.coerceAtLeast(1)
                        val frac = (x / width.coerceAtLeast(1f)).coerceIn(0f, 0.9999f)
                        return (frac * count).toInt().coerceIn(0, count - 1)
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPos = down.position
                        val downTime = down.uptimeMillis
                        var dragging = false
                        var lastIdx = -1

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                val dist = hypot(change.position.x - downPos.x, change.position.y - downPos.y)
                                val elapsed = change.uptimeMillis - downTime
                                if (dragging) {
                                    latestOnSelection(lastIdx.takeIf { it >= 0 }, false)
                                } else if (dist < touchSlop && elapsed < 380L) {
                                    val tapIdx = indexForX(change.position.x, stageWidthPx)
                                    val nextSel = if (latestSelected == tapIdx) null else tapIdx
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    latestOnSelection(nextSel, false)
                                }
                                break
                            }
                            val dx = change.position.x - downPos.x
                            val dy = change.position.y - downPos.y
                            if (!dragging && abs(dx) > touchSlop * 0.6f && abs(dx) >= abs(dy)) {
                                dragging = true
                                val idx = indexForX(change.position.x, stageWidthPx)
                                lastIdx = idx
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                latestOnSelection(idx, true)
                                change.consume()
                            } else if (dragging) {
                                change.consume()
                                val idx = indexForX(change.position.x, stageWidthPx)
                                if (idx != lastIdx) {
                                    lastIdx = idx
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    latestOnSelection(idx, true)
                                }
                            }
                        }
                    }
                },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp),
            ) {
                val count = spines.size
                if (count <= 0) return@Canvas
                val maxSec = maxSpineSeconds.coerceAtLeast(1)
                val topPad = 6.dp.toPx()
                val chartH = (size.height - topPad).coerceAtLeast(14f)
                val slotW = size.width / count.toFloat()

                // Plan A (Apple Screen Time · Prism Needle Bars):
                // Crisp solid baseline + dashed average reference line with right-aligned `均 XX分` label
                drawLine(
                    color = baselineColor,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 0.85.dp.toPx(),
                )
                if (avgPerActiveSeconds > 0 && maxSpineSeconds > 0) {
                    val avgNorm = (avgPerActiveSeconds.toFloat() / maxSec.toFloat()).coerceIn(0.08f, 0.94f)
                    val avgY = (size.height - avgNorm * chartH).coerceIn(topPad + 6.dp.toPx(), size.height - 8.dp.toPx())
                    val labelW = avgLabelLayout?.size?.width?.toFloat() ?: 0f
                    val labelH = avgLabelLayout?.size?.height?.toFloat() ?: 0f
                    val lineEndX = if (labelW > 0f) (size.width - labelW - 6.dp.toPx()).coerceAtLeast(0f) else size.width
                    drawLine(
                        color = accentColor.copy(alpha = if (isLight) 0.34f else 0.42f),
                        start = Offset(0f, avgY),
                        end = Offset(lineEndX, avgY),
                        strokeWidth = 0.9.dp.toPx(),
                        pathEffect = dashEffect,
                    )
                    if (avgLabelLayout != null) {
                        val textY = (avgY - labelH * 0.5f).coerceIn(0f, (size.height - labelH).coerceAtLeast(0f))
                        drawText(
                            textLayoutResult = avgLabelLayout,
                            topLeft = Offset((size.width - labelW).coerceAtLeast(0f), textY),
                        )
                    }
                }

                // Ultra-sleek prism needle widths: 7dp (Week), 5dp (Year/All), 2.8..4dp (Month 30-day)
                val barW = when {
                    count <= 7 -> 7.dp.toPx()
                    count <= 12 -> 5.dp.toPx()
                    else -> (slotW * 0.44f).coerceIn(2.6.dp.toPx(), 4.dp.toPx())
                }
                val topCapR = barW * 0.5f
                val minActiveH = (barW + 3.dp.toPx()).coerceAtLeast(7.dp.toPx())
                val emptyDotR = when {
                    count <= 7 -> 2.dp.toPx()
                    count <= 12 -> 1.5.dp.toPx()
                    else -> 1.1.dp.toPx()
                }
                val barTopColor = ColorUtils.blendARGB(accentColor.toArgb(), android.graphics.Color.WHITE, 0.24f).let { Color(it) }
                val barBottomColor = palette.primarySoft

                for (i in 0 until count) {
                    val item = spines[i]
                    val cx = slotW * (i + 0.5f)
                    val bx = cx - barW * 0.5f
                    val isSel = selectedIndex == i
                    val dimAlpha = if (selectedIndex != null && !isSel) 0.32f else 1f

                    // Delicate vertical spotlight column when tapped/scrubbed
                    if (isSel) {
                        val colW = (slotW * 0.72f).coerceAtLeast(barW + 8.dp.toPx())
                        drawRoundRect(
                            color = highlightBeamColor,
                            topLeft = Offset(cx - colW * 0.5f, 0f),
                            size = Size(colW, size.height),
                            cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
                        )
                    }

                    if (item.totalSeconds <= 0) {
                        // Minimalist baseline micro-dot (no heavy MD grey vertical track!)
                        drawCircle(
                            color = emptyDotColor.copy(alpha = emptyDotColor.alpha * if (item.isFuture) 0.40f else dimAlpha),
                            radius = emptyDotR,
                            center = Offset(cx, size.height - emptyDotR - 1.dp.toPx()),
                        )
                    } else {
                        val norm = (item.totalSeconds.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f)
                        val barH = (minActiveH + norm * (chartH - minActiveH)).coerceAtMost(chartH)
                        val barTop = size.height - barH

                        // Flat-bottom, semicircular-top prism needle path
                        needlePath.reset()
                        needlePath.addRoundRect(
                            RoundRect(
                                left = bx,
                                top = barTop,
                                right = bx + barW,
                                bottom = size.height,
                                topLeftCornerRadius = CornerRadius(topCapR, topCapR),
                                topRightCornerRadius = CornerRadius(topCapR, topCapR),
                                bottomLeftCornerRadius = CornerRadius.Zero,
                                bottomRightCornerRadius = CornerRadius.Zero,
                            ),
                        )
                        drawPath(
                            path = needlePath,
                            brush = Brush.verticalGradient(
                                0.00f to barTopColor.copy(alpha = 0.98f * dimAlpha),
                                0.55f to accentColor.copy(alpha = 0.78f * dimAlpha),
                                1.00f to barBottomColor.copy(alpha = 0.22f * dimAlpha),
                                startY = barTop,
                                endY = size.height,
                            ),
                        )
                        // Luminous specular top highlight bead (amplified slightly on active scrub)
                        if (isSel) {
                            drawCircle(
                                color = accentColor.copy(alpha = 0.28f),
                                radius = topCapR * 1.9f,
                                center = Offset(cx, barTop + topCapR),
                            )
                        }
                        drawCircle(
                            color = Color.White.copy(alpha = (if (isSel) 0.92f else 0.72f) * dimAlpha),
                            radius = (topCapR * 0.56f).coerceAtLeast(1.dp.toPx()),
                            center = Offset(cx, barTop + topCapR),
                        )
                    }
                }
            }

            // Crisp X-Axis Labels Row (unconstrained exact-slot positioning so 2-digit labels `10 / 20 / 30` NEVER clip!)
            val labeledSlots = remember(spines) {
                spines.mapIndexedNotNull { idx, item -> item.axisLabel?.let { idx to item } }
            }
            val totalSlots = spines.size.coerceAtLeast(1)
            androidx.compose.ui.layout.Layout(
                modifier = Modifier.fillMaxWidth(),
                content = {
                    labeledSlots.forEach { (idx, item) ->
                        val isSel = selectedIndex == idx
                        val highlight = isSel || item.isTodayLabel
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .then(
                                    if (highlight) {
                                        Modifier
                                            .clip(CircleShape)
                                            .background(
                                                if (isSel) accentColor else accentColor.copy(alpha = if (isLight) 0.16f else 0.28f),
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    } else {
                                        Modifier.padding(vertical = 2.dp)
                                    },
                                ),
                        ) {
                            Text(
                                text = item.axisLabel.orEmpty(),
                                color = when {
                                    isSel -> Color.White
                                    highlight -> titleInk
                                    else -> subInk
                                },
                                fontSize = 10.sp,
                                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
                                style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                },
            ) { measurables, constraints ->
                val loose = constraints.copy(minWidth = 0, minHeight = 0)
                val placeables = measurables.map { it.measure(loose) }
                val rowW = constraints.maxWidth.coerceAtLeast(1)
                val rowH = placeables.maxOfOrNull { it.height }?.coerceAtLeast(16) ?: 16
                val slotW = rowW.toFloat() / totalSlots.toFloat()
                layout(rowW, rowH) {
                    placeables.forEachIndexed { pIdx, p ->
                        val slotIdx = labeledSlots[pIdx].first
                        val cx = slotW * (slotIdx + 0.5f)
                        val x = (cx - p.width * 0.5f).roundToInt().coerceIn(0, (rowW - p.width).coerceAtLeast(0))
                        val y = (rowH - p.height) / 2
                        p.placeRelative(x, y)
                    }
                }
            }
        }
    }
}

/**
 * Full-Height Liquid Glass Reading Dashboard hosted inside `VitroGlassMorphingPanel`:
 * Expands from the top-left `统计` capsule down to the exact `12.dp` rhythmic gap above the
 * `周 | 月 | 年 | 全部` Mini-Dock (matching Main Dock <-> Mini-Dock gap 1:1).
 * Presents: Hero 3-Metric Strip, Interactive Daily Spine Activity + Period Chips,
 * Scrollable Top-Books/Series Leaderboard (tap any row to camera-zoom onto that cover!),
 * and Peak-Day / All-Time Insight Strip.
 */
@Composable
internal fun DailyActivityTrendOverlay(
    granularity: StatsGranularity,
    periodLabel: String,
    periodOffset: Int,
    today: LocalDate,
    totalSeconds: Int,
    allTimeSeconds: Int,
    spines: List<DaySpineItem>,
    maxSpineSeconds: Int,
    currentStreakDays: Int,
    rankedUnits: List<PosterWallBookUnit>,
    groupBySeries: Boolean,
    selectedSpineIndex: Int?,
    isScrubbing: Boolean,
    palette: AppPalette,
    accentColor: Color,
    onNavigatePeriod: (Int) -> Unit,
    onSelectPeriodOffset: (Int) -> Unit,
    onSpineSelectionChanged: (Int?, Boolean) -> Unit,
    onAutoStepPreviousPeriod: () -> Unit,
    onSelectBookUnit: (PosterWallBookUnit) -> Unit,
    onDismiss: () -> Unit,
) {
    val isLight = palette.isLight
    val titleInk = if (isLight) Color(0xFF151720) else Color.White
    val subInk = if (isLight) Color(0xFF565B6B) else Color.White.copy(alpha = 0.70f)
    val closeBg = if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.12f)
    val chipIdleText = if (isLight) Color(0xFF424654) else Color.White.copy(alpha = 0.78f)
    val dividerColor = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.13f)

    val activeSpinesCount = remember(spines) { spines.count { it.totalSeconds > 0 } }
    val avgPerActiveSec = if (activeSpinesCount > 0) totalSeconds / activeSpinesCount else 0
    val peakSpine = remember(spines) { spines.filter { it.totalSeconds > 0 }.maxByOrNull { it.totalSeconds } }
    val activeScrubSpine = selectedSpineIndex?.let { spines.getOrNull(it) }
    val coverTick = CoverAssetCache.versionTick

    data class DashboardPeriodSlideState(
        val granularity: StatsGranularity,
        val periodOffset: Int,
        val periodLabel: String,
        val totalSeconds: Int,
        val activeSpinesCount: Int,
        val avgPerActiveSec: Int,
        val spines: List<DaySpineItem>,
        val maxSpineSeconds: Int,
        val rankedUnits: List<PosterWallBookUnit>,
        val peakSpine: DaySpineItem?,
    )
    val slideState = DashboardPeriodSlideState(
        granularity = granularity,
        periodOffset = periodOffset,
        periodLabel = periodLabel,
        totalSeconds = totalSeconds,
        activeSpinesCount = activeSpinesCount,
        avgPerActiveSec = avgPerActiveSec,
        spines = spines,
        maxSpineSeconds = maxSpineSeconds,
        rankedUnits = rankedUnits,
        peakSpine = peakSpine,
    )

    // Plan B: Compact floating top data island (~30% height by default) leaving the Poster Wall
    // cleanly visible in the center/bottom; leaderboard expands smoothly on demand.
    var leaderboardExpanded by remember { mutableStateOf(false) }
    val expandChevronRot by animateFloatAsState(
        targetValue = if (leaderboardExpanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "statsDashExpandChevron",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        // 1. Header Row: Animated Period Headline + Minimal Frameless Period Steppers + Close Orb
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                )
                AnimatedContent(
                    targetState = slideState,
                    contentKey = { "${it.granularity.ordinal}:${it.periodOffset}" },
                    transitionSpec = {
                        val dir = if (targetState.periodOffset < initialState.periodOffset) -1 else 1
                        (fadeIn(tween(210, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { dir * (it / 8) }) togetherWith
                            (fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -dir * (it / 8) })
                    },
                    label = "statsDashHeaderTransition",
                    modifier = Modifier.weight(1f),
                ) { st ->
                    val scrubInThisPeriod = if (st.periodOffset == periodOffset && st.granularity == granularity) activeScrubSpine else null
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${st.periodLabel}阅读总览",
                            color = titleInk,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                        Text(
                            text = if (scrubInThisPeriod != null) {
                                "${scrubInThisPeriod.scrubDateLabel} · ${if (scrubInThisPeriod.totalSeconds > 0) formatPlainDuration(scrubInThisPeriod.totalSeconds) else "未阅读"}"
                            } else {
                                "共 ${st.rankedUnits.size} ${if (groupBySeries) "个系列" else "本书"} · 连续打卡 ${currentStreakDays} 天"
                            },
                            color = subInk,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (granularity != StatsGranularity.All) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(closeBg)
                            .glassPressable(
                                onClick = { onNavigatePeriod(-1) },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = !isLight,
                                contentDescription = "上一期",
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = null,
                            tint = titleInk.copy(alpha = 0.86f),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(closeBg)
                            .glassPressable(
                                onClick = { onNavigatePeriod(+1) },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                enabled = periodOffset < 0,
                                isDarkSurface = !isLight,
                                contentDescription = "下一期",
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = titleInk.copy(alpha = if (periodOffset < 0) 0.86f else 0.28f),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(closeBg)
                        .glassPressable(
                            onClick = onDismiss,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = !isLight,
                            contentDescription = "关闭活跃趋势",
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = titleInk.copy(alpha = 0.84f),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        // 2 + 3a. Directional Animated Borderless 3-Metric Strip + Floating Reading Rhythm Chart
        AnimatedContent(
            targetState = slideState,
            contentKey = { "${it.granularity.ordinal}:${it.periodOffset}" },
            transitionSpec = {
                val dir = if (targetState.periodOffset < initialState.periodOffset) -1 else 1
                (fadeIn(tween(230, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { dir * (it / 10) }) togetherWith
                    (fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                        slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -dir * (it / 10) })
            },
            label = "statsDashMetricsAndChartTransition",
        ) { st ->
            val liveSel = if (st.periodOffset == periodOffset && st.granularity == granularity) selectedSpineIndex else null
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatsDashboardMetricTile(
                        label = "本期总时长",
                        value = formatShortDuration(st.totalSeconds),
                        caption = if (st.totalSeconds > 0) "累计 ${formatShortDuration(allTimeSeconds)}" else "翻开即记录",
                        titleInk = titleInk,
                        subInk = subInk,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 10.dp)
                            .width(0.5.dp)
                            .height(34.dp)
                            .background(dividerColor),
                    )
                    StatsDashboardMetricTile(
                        label = if (st.granularity == StatsGranularity.Year || st.granularity == StatsGranularity.All) "活跃月份" else "活跃天数",
                        value = "${st.activeSpinesCount} ${if (st.granularity == StatsGranularity.Year || st.granularity == StatsGranularity.All) "月" else "天"}",
                        caption = "连续 $currentStreakDays 天",
                        titleInk = titleInk,
                        subInk = subInk,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 10.dp)
                            .width(0.5.dp)
                            .height(34.dp)
                            .background(dividerColor),
                    )
                    StatsDashboardMetricTile(
                        label = if (st.granularity == StatsGranularity.Year || st.granularity == StatsGranularity.All) "月均阅读" else "日均阅读",
                        value = formatShortDuration(st.avgPerActiveSec),
                        caption = "${st.rankedUnits.size} ${if (groupBySeries) "个系列" else "本书"}",
                        titleInk = titleInk,
                        subInk = subInk,
                        modifier = Modifier.weight(1f),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(dividerColor),
                )

                DashboardReadingRhythmCard(
                    granularity = st.granularity,
                    spines = st.spines,
                    maxSpineSeconds = st.maxSpineSeconds,
                    avgPerActiveSeconds = st.avgPerActiveSec,
                    selectedIndex = liveSel,
                    palette = palette,
                    accentColor = accentColor,
                    titleInk = titleInk,
                    subInk = subInk,
                    onSelectionChanged = onSpineSelectionChanged,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 3b. Unified Apple Liquid Segmented Period Selector (exact same component as Reader `字体 | 版式 | 翻页`!)
        if (granularity != StatsGranularity.All) {
            val quickPeriodOptions = remember(granularity, today) {
                (0 downTo -3).map { off ->
                    val label = when (granularity) {
                        StatsGranularity.Week -> when (off) {
                            0 -> "本周"
                            -1 -> "上周"
                            else -> {
                                val mon = today.minusDays((today.dayOfWeek.value - 1).toLong()).plusWeeks(off.toLong())
                                "${mon.monthValue}/${mon.dayOfMonth}"
                            }
                        }
                        StatsGranularity.Month -> when (off) {
                            0 -> "本月"
                            -1 -> "上月"
                            else -> {
                                val ym = YearMonth.from(today).plusMonths(off.toLong())
                                "${ym.monthValue}月"
                            }
                        }
                        StatsGranularity.Year -> when (off) {
                            0 -> "今年"
                            -1 -> "去年"
                            else -> "${today.year + off}"
                        }
                        StatsGranularity.All -> "全部"
                    }
                    off to label
                }
            }
            // Borderless open-canvas underline tabs matching OnlineComicDetailPage & UI_DESIGN_SPEC §6.4:
            // shared spring-gliding 2.6dp indicator (`dampingRatio = 0.76f, stiffness = 440f`) + animateColorAsState!
            val periodTabBounds = remember(granularity) { mutableStateMapOf<Int, Pair<Float, Float>>() }
            val periodIndLeft = remember(granularity) { Animatable(0f) }
            val periodIndWidth = remember(granularity) { Animatable(0f) }
            var periodIndInit by remember(granularity) { mutableStateOf(false) }
            val periodPowerSave = LocalPowerSaveMode.current
            val periodSelIdx = quickPeriodOptions.indexOfFirst { it.first == periodOffset }.coerceAtLeast(0)
            LaunchedEffect(periodSelIdx, granularity, periodPowerSave) {
                snapshotFlow { periodTabBounds[periodSelIdx] }.collectLatest { bounds ->
                    if (bounds == null || bounds.second <= 0f) return@collectLatest
                    val (targetLeft, targetW) = bounds
                    val barW = (targetW * 0.42f).coerceIn(24f, targetW * 0.68f)
                    val barLeft = targetLeft + (targetW - barW) * 0.5f
                    if (!periodIndInit || periodPowerSave) {
                        periodIndLeft.snapTo(barLeft)
                        periodIndWidth.snapTo(barW)
                        periodIndInit = true
                    } else {
                        coroutineScope {
                            launch {
                                periodIndLeft.animateTo(
                                    targetValue = barLeft,
                                    animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
                                )
                            }
                            launch {
                                periodIndWidth.animateTo(
                                    targetValue = barW,
                                    animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawLine(
                            color = dividerColor,
                            start = Offset(0f, size.height - 0.5.dp.toPx()),
                            end = Offset(size.width, size.height - 0.5.dp.toPx()),
                            strokeWidth = 0.8.dp.toPx(),
                        )
                        if (periodIndInit && periodIndWidth.value > 1f) {
                            val hPx = 2.6.dp.toPx()
                            drawRoundRect(
                                color = accentColor,
                                topLeft = Offset(periodIndLeft.value, size.height - hPx),
                                size = Size(periodIndWidth.value, hPx),
                                cornerRadius = CornerRadius(hPx * 0.5f, hPx * 0.5f),
                            )
                        }
                    },
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                quickPeriodOptions.forEachIndexed { idx, (off, label) ->
                    val isSel = off == periodOffset
                    val tabTextColor by animateColorAsState(
                        targetValue = if (isSel) titleInk else subInk,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                        label = "statsPeriodTabColor",
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .onPlaced { coords ->
                                periodTabBounds[idx] = coords.positionInParent().x to coords.size.width.toFloat()
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelectPeriodOffset(off) }
                            .padding(top = 4.dp, bottom = 9.dp),
                    ) {
                        Text(
                            text = label,
                            color = tabTextColor,
                            fontSize = 12.5.sp,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                    }
                }
            }
        }

        // Borderless inline expand trigger (zero nested pill box inside outer glass!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { leaderboardExpanded = !leaderboardExpanded }
                .padding(vertical = 4.dp),
        ) {
            Text(
                text = if (leaderboardExpanded) {
                    "收起${if (groupBySeries) "系列" else "阅读"}时长排行"
                } else {
                    "展开${if (groupBySeries) "系列" else "阅读"}时长排行 · ${slideState.rankedUnits.size}"
                },
                color = if (leaderboardExpanded) accentColor else subInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = if (leaderboardExpanded) accentColor else subInk,
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer { rotationZ = expandChevronRot },
            )
        }

        AnimatedVisibility(
            visible = leaderboardExpanded,
            enter = androidx.compose.animation.expandVertically(
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 400f),
            ) + fadeIn(tween(180)),
            exit = androidx.compose.animation.shrinkVertically(
                animationSpec = spring(dampingRatio = 0.90f, stiffness = 440f),
            ) + fadeOut(tween(130)),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(dividerColor.copy(alpha = dividerColor.alpha * 0.65f)),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (groupBySeries) "本期系列时长排行" else "本期阅读时长排行",
                        color = titleInk,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    )
                    Text(
                        text = "点击定位封面",
                        color = subInk,
                        fontSize = 11.sp,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    )
                }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp),
        ) {
            AnimatedContent(
                targetState = slideState,
                contentKey = { "${it.granularity.ordinal}:${it.periodOffset}" },
                transitionSpec = {
                    val dir = if (targetState.periodOffset < initialState.periodOffset) -1 else 1
                    (fadeIn(tween(230, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { dir * (it / 10) }) togetherWith
                        (fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -dir * (it / 10) })
                },
                label = "statsDashLeaderboardTransition",
                modifier = Modifier.fillMaxWidth(),
            ) { st ->
                val maxUnitSec = st.rankedUnits.firstOrNull()?.seconds?.coerceAtLeast(1) ?: 1
                val leaderboardScrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .floatingScrollEdgeBlurFade(
                            enableTop = leaderboardScrollState.canScrollBackward,
                            topFadeStart = 2.dp,
                            topFadeEnd = 24.dp,
                            enableBottom = leaderboardScrollState.canScrollForward,
                            bottomFadeSpan = 30.dp,
                            bottomFadeInset = 2.dp,
                            maxBlur = 6.dp,
                        )
                        .verticalScroll(leaderboardScrollState)
                        .padding(top = 2.dp, bottom = 14.dp),
                ) {
                    if (st.rankedUnits.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                        ) {
                            Text(
                                text = "这一期还没有阅读记录",
                                color = subInk,
                                fontSize = 12.5.sp,
                            )
                        }
                    } else {
                        st.rankedUnits.take(15).forEachIndexed { idx, unit ->
                            val thumb = remember(unit.leadBook.id, unit.leadBook.coverPath, coverTick) {
                                CoverAssetCache.getThumb(unit.leadBook.id)
                            }
                            val barFrac = (unit.seconds.toFloat() / maxUnitSec.toFloat()).coerceIn(0.05f, 1f)
                            val pct = (unit.share * 100f).roundToInt().coerceAtLeast(1)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = { onSelectBookUnit(unit) })
                                    .padding(vertical = 8.dp),
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    color = if (idx == 0) accentColor else subInk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    modifier = Modifier.width(16.dp),
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(width = 30.dp, height = 42.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(unit.spineColor),
                                ) {
                                    if (thumb != null) {
                                        Image(
                                            bitmap = thumb,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoStories,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = unit.displayTitle.displayAppZh(),
                                            color = titleInk,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = formatShortDuration(unit.seconds),
                                            color = titleInk.copy(alpha = 0.92f),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(3.5.dp)
                                                .clip(CircleShape)
                                                .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.13f)),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .fillMaxWidth(barFrac)
                                                    .clip(CircleShape)
                                                    .background(unit.spineColor),
                                            )
                                        }
                                        Text(
                                            text = if (unit.volumeCount > 1) "${unit.volumeCount}卷 · $pct%" else "$pct%",
                                            color = subInk,
                                            fontSize = 10.5.sp,
                                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        )
                                    }
                                }
                            }
                            if (idx < min(st.rankedUnits.lastIndex, 14)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(0.5.dp)
                                        .background(dividerColor.copy(alpha = dividerColor.alpha * 0.75f)),
                                )
                            }
                        }
                    }
                }
            }
        }

            }
        }

        // 5. Borderless Footer Insight Strip: Let the progressive scroll-edge fade melt smoothly into the glass above
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(15.dp),
                )
                AnimatedContent(
                    targetState = peakSpine,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
                    label = "statsDashFooterPeakTransition",
                ) { pk ->
                    Text(
                        text = if (pk != null) {
                            "最高记录：${pk.scrubDateLabel} · ${formatShortDuration(pk.totalSeconds)}"
                        } else {
                            "保持每日阅读节奏"
                        },
                        color = titleInk.copy(alpha = 0.90f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    )
                }
            }
            Text(
                text = "全时 ${formatShortDuration(allTimeSeconds)}",
                color = subInk,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
        }
    }
}

@Composable
internal fun StatsDashboardMetricTile(
    label: String,
    value: String,
    caption: String,
    titleInk: Color,
    subInk: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label,
            color = subInk,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        )
        Text(
            text = value,
            color = titleInk,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        )
        Text(
            text = caption,
            color = subInk.copy(alpha = 0.85f),
            fontSize = 10.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        )
    }
}

