package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.appleOpticalTracking
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Full-height Apple Books Inset Grouped Reading Dashboard hosted inside `VitroGlassMorphingPanel`:
 * - Stretches cleanly down to `12.dp` above the Mini-Dock (exact 1:1 rhythm with Main Dock <-> Mini-Dock);
 * - Single minimal top header (`‹ 本周阅读 12/14 – 12/20 ›` + neutral borderless `×` orb);
 * - Inset Grouped Card 1 (0-stroke `#FFFFFF` / `#25252A`, `18.dp` radius): hero tabular duration +
 *   high-density 2-line secondary KPI strip + full-width interactive silky Bezier wave chart;
 * - Inset Grouped Card 2 (`weight(1f)`, 0-stroke `#FFFFFF` / `#25252A`, `18.dp` radius): high-density
 *   Squarified Editorial Treemap brick mosaic where each book's tile area reflects its reading share,
 *   linked with upper wave scrubbing and 1-tap Poster Wall camera focus.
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
    @Suppress("UNUSED_PARAMETER") onSelectPeriodOffset: (Int) -> Unit,
    onSpineSelectionChanged: (Int?, Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onAutoStepPreviousPeriod: () -> Unit,
    onSelectBookUnit: (PosterWallBookUnit) -> Unit,
    onDismiss: () -> Unit,
) {
    val isLight = palette.isLight
    val convertToSimplified = LocalReadingStyle.current.convertAppTraditionalToSimplified
    val coverTick = CoverAssetCache.versionTick
    val cardSurface = if (isLight) Color(0xFFFFFFFF) else Color(0xFF25252A)
    val closeOrbBg = if (isLight) Color(0xFFFFFFFF) else Color(0xFF2C2C32)
    val titleInk = if (isLight) Color(0xFF14161F) else Color(0xFFF4F5FA)
    val subInk = if (isLight) Color(0xFF5A5F70) else Color.White.copy(alpha = 0.64f)
    val faintInk = if (isLight) Color(0xFF838899) else Color.White.copy(alpha = 0.44f)
    val waveAccent = remember(accentColor, isLight, palette.accentText, palette.primarySoft) {
        if (isLight) {
            palette.accentText
        } else {
            lerpColor(palette.primarySoft, Color(0xFFFFE4C4), 0.18f)
        }
    }

    val activeSpinesCount = remember(spines) { spines.count { it.totalSeconds > 0 } }
    val avgPerActiveSec = if (activeSpinesCount > 0) totalSeconds / activeSpinesCount else 0
    val activeScrubSpine = selectedSpineIndex?.let { spines.getOrNull(it) }

    val dateRangeCaption = remember(granularity, periodOffset, today) {
        formatDashboardDateSpan(granularity, periodOffset, today)
    }

    data class DashboardPeriodSlideState(
        val granularity: StatsGranularity,
        val periodOffset: Int,
        val periodLabel: String,
        val dateRangeCaption: String,
        val totalSeconds: Int,
        val activeSpinesCount: Int,
        val avgPerActiveSec: Int,
        val spines: List<DaySpineItem>,
        val maxSpineSeconds: Int,
        val rankedUnits: List<PosterWallBookUnit>,
    )

    val slideState = DashboardPeriodSlideState(
        granularity = granularity,
        periodOffset = periodOffset,
        periodLabel = periodLabel,
        dateRangeCaption = dateRangeCaption,
        totalSeconds = totalSeconds,
        activeSpinesCount = activeSpinesCount,
        avgPerActiveSec = avgPerActiveSec,
        spines = spines,
        maxSpineSeconds = maxSpineSeconds,
        rankedUnits = rankedUnits,
    )

    val cardShape = remember { RoundedCornerShape(18.dp) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. Minimal Apple Books Header (`‹ 本周阅读 12/14 – 12/20 ›` + neutral `×` orb)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                if (granularity != StatsGranularity.All) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .glassPressable(
                                onClick = { onNavigatePeriod(-1) },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = !isLight,
                                contentDescription = "上一期",
                            ),
                    ) {
                        Icon(
                            imageVector = SquartorIcons.ChevronLeft,
                            contentDescription = null,
                            tint = titleInk.copy(alpha = 0.78f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                AnimatedContent(
                    targetState = slideState,
                    contentKey = { "${it.granularity.ordinal}:${it.periodOffset}" },
                    transitionSpec = {
                        val dir = if (targetState.periodOffset < initialState.periodOffset) -1 else 1
                        (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(230, easing = FastOutSlowInEasing)) { dir * (it / 10) }) togetherWith
                            (fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(tween(170, easing = FastOutSlowInEasing)) { -dir * (it / 10) })
                    },
                    label = "statsDashHeaderSlide",
                ) { st ->
                    val scrubHere = if (st.periodOffset == periodOffset && st.granularity == granularity) activeScrubSpine else null
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.padding(horizontal = if (granularity != StatsGranularity.All) 2.dp else 4.dp),
                    ) {
                        Text(
                            text = "${st.periodLabel}阅读",
                            color = titleInk,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                        val subCaption = scrubHere?.scrubDateLabel ?: st.dateRangeCaption
                        if (subCaption.isNotBlank()) {
                            Text(
                                text = subCaption,
                                color = if (scrubHere != null) waveAccent else subInk,
                                fontSize = 12.sp,
                                fontWeight = if (scrubHere != null) FontWeight.SemiBold else FontWeight.Medium,
                                style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (granularity != StatsGranularity.All) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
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
                            imageVector = SquartorIcons.ChevronRight,
                            contentDescription = null,
                            tint = titleInk.copy(alpha = if (periodOffset < 0) 0.78f else 0.24f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(closeOrbBg)
                    .glassPressable(
                        onClick = onDismiss,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = !isLight,
                        contentDescription = "关闭活跃趋势",
                    ),
            ) {
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = null,
                    tint = titleInk.copy(alpha = 0.72f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // 2. Full-Height Period-Animated Body: Compact Card 1 (KPI + Wave) + Tall Card 2 (Treemap Mosaic)
        AnimatedContent(
            targetState = slideState,
            contentKey = { "${it.granularity.ordinal}:${it.periodOffset}" },
            transitionSpec = {
                val dir = if (targetState.periodOffset < initialState.periodOffset) -1 else 1
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(250, easing = FastOutSlowInEasing)) { dir * (it / 10) }) togetherWith
                    (fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                        slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -dir * (it / 10) })
            },
            label = "statsDashBodySlide",
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { st ->
            val liveSel = if (st.periodOffset == periodOffset && st.granularity == granularity) selectedSpineIndex else null
            val scrubSpine = liveSel?.let { st.spines.getOrNull(it) }
            val displaySec = scrubSpine?.totalSeconds ?: st.totalSeconds
            val isYearOrAll = st.granularity == StatsGranularity.Year || st.granularity == StatsGranularity.All
            val avgPrefix = if (isYearOrAll) "月均" else "日均"
            val spineUnit = if (isYearOrAll) "月" else "天"
            val unitLabel = if (groupBySeries) "个系列" else "本"
            val peakCompact = remember(st.maxSpineSeconds) {
                if (st.maxSpineSeconds > 0) formatWavePeakCompact(st.maxSpineSeconds) else "0分"
            }

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                // Card 1: Compact High-Density Inset Grouped Trend Card (Hero Duration + 2-Line KPI + Wave)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(cardSurface)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        EditorialHeroDuration(
                            seconds = displaySec,
                            titleInk = titleInk,
                            unitInk = subInk,
                        )
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            if (scrubSpine != null) {
                                val sharePct = if (st.totalSeconds > 0) {
                                    ((scrubSpine.totalSeconds.toFloat() / st.totalSeconds.toFloat()) * 100f)
                                        .roundToInt()
                                        .coerceIn(0, 100)
                                } else {
                                    0
                                }
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(color = subInk)) { append("本期占比 ") }
                                        withStyle(SpanStyle(color = waveAccent, fontWeight = FontWeight.SemiBold)) {
                                            append(if (scrubSpine.totalSeconds > 0) "$sharePct%" else "未阅读")
                                        }
                                        if (scrubSpine.segments.isNotEmpty()) {
                                            withStyle(SpanStyle(color = subInk)) {
                                                append(" · ${scrubSpine.segments.size} 本")
                                            }
                                        }
                                    },
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                )
                                Text(
                                    text = "$avgPrefix ${formatShortDuration(st.avgPerActiveSec)} · 本期 ${formatShortDuration(st.totalSeconds)}",
                                    color = faintInk,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                )
                            } else {
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(color = subInk)) { append("$avgPrefix ") }
                                        withStyle(SpanStyle(color = titleInk, fontWeight = FontWeight.SemiBold)) {
                                            append(formatShortDuration(st.avgPerActiveSec))
                                        }
                                        withStyle(SpanStyle(color = subInk)) { append(" · 连续 ") }
                                        withStyle(SpanStyle(color = waveAccent, fontWeight = FontWeight.SemiBold)) {
                                            append("${currentStreakDays}天")
                                        }
                                        withStyle(SpanStyle(color = subInk)) {
                                            append(" · 活跃 ${st.activeSpinesCount}/${st.spines.size}$spineUnit")
                                        }
                                    },
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                )
                                Text(
                                    text = "峰值 $peakCompact · ${st.rankedUnits.size}$unitLabel · 全时 ${formatShortDuration(allTimeSeconds)}",
                                    color = faintInk,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                )
                            }
                        }
                    }

                    FullWidthSilkWaveChart(
                        spines = st.spines,
                        maxSpineSeconds = st.maxSpineSeconds,
                        selectedIndex = liveSel,
                        isScrubbing = isScrubbing && liveSel != null,
                        isLight = isLight,
                        waveAccent = waveAccent,
                        titleInk = titleInk,
                        subInk = subInk,
                        faintInk = faintInk,
                        onSelectionChanged = onSpineSelectionChanged,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Section Header outside Card 2
                val scrubbedIds = remember(scrubSpine) { scrubSpine?.bookIds?.takeIf { it.isNotEmpty() } }
                val sectionLeftTitle = if (scrubSpine != null && scrubbedIds != null) {
                    val matchedCount = st.rankedUnits.count { u -> u.memberBookIds.any { it in scrubbedIds } }
                    "${scrubSpine.scrubDateLabel} · 涉及 $matchedCount $unitLabel"
                } else {
                    "${st.periodLabel}占比堆积 · ${st.rankedUnits.size} $unitLabel"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = sectionLeftTitle,
                        color = subInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (st.rankedUnits.isNotEmpty()) {
                        Text(
                            text = "点砖块定位 ›",
                            color = faintInk,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                    }
                }

                // Card 2: Full-Height 0-Stroke Inset Grouped Squarified Treemap Brick Wall
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(cardShape)
                        .background(cardSurface)
                        .padding(8.dp),
                ) {
                    if (st.rankedUnits.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Text(
                                text = "这一期还没有阅读记录",
                                color = faintInk,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    } else {
                        StatsTreemapBrickWall(
                            rankedUnits = st.rankedUnits,
                            periodTotalSeconds = st.totalSeconds,
                            groupBySeries = groupBySeries,
                            scrubbedBookIds = scrubbedIds,
                            coverTick = coverTick,
                            palette = palette,
                            convertToSimplified = convertToSimplified,
                            isLight = isLight,
                            onSelectBookUnit = onSelectBookUnit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialHeroDuration(
    seconds: Int,
    titleInk: Color,
    unitInk: Color,
) {
    val parts = remember(seconds) { splitHeroDurationParts(seconds) }
    val numSize = if (parts.size >= 2) 30.sp else 36.sp
    val unitSize = if (parts.size >= 2) 13.sp else 14.sp

    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        parts.forEachIndexed { idx, (num, unit) ->
            if (idx > 0) {
                Spacer(modifier = Modifier.width(3.dp))
            }
            Text(
                text = num,
                color = titleInk,
                fontSize = numSize,
                fontWeight = FontWeight.Medium,
                letterSpacing = appleOpticalTracking(numSize, isCjk = false),
                maxLines = 1,
                softWrap = false,
                style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                text = unit,
                color = unitInk,
                fontSize = unitSize,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

private fun splitHeroDurationParts(seconds: Int): List<Pair<String, String>> {
    if (seconds <= 0) return listOf("0" to "分钟")
    val totalMin = roundedDurationMinutes(seconds)
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h >= 100 -> listOf("$h" to "小时")
        h > 0 && m > 0 -> listOf("$h" to "时", "$m" to "分")
        h > 0 -> listOf("$h" to "小时")
        totalMin > 0 -> listOf("$totalMin" to "分钟")
        else -> listOf("$seconds" to "秒")
    }
}

private fun formatDashboardDateSpan(
    granularity: StatsGranularity,
    periodOffset: Int,
    today: LocalDate,
): String = when (granularity) {
    StatsGranularity.Week -> {
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong()).plusWeeks(periodOffset.toLong())
        val sunday = monday.plusDays(6)
        "${monday.monthValue}/${monday.dayOfMonth} – ${sunday.monthValue}/${sunday.dayOfMonth}"
    }
    StatsGranularity.Month -> {
        val ym = YearMonth.from(today).plusMonths(periodOffset.toLong())
        "${ym.year}年${ym.monthValue}月"
    }
    StatsGranularity.Year -> "${today.year + periodOffset}年"
    StatsGranularity.All -> "全时段"
}

/**
 * Full-width interactive silky Bezier area wave chart hosted inside Plan A's Inset Grouped Trend Card:
 * - Smooth horizontal-tangent cubic Bezier curve + translucent accent gradient veil;
 * - Luminous peak/scrub dot with crisp floating tabular duration caption right above the peak;
 * - Full tap & horizontal drag finger scrubbing with clock-tick haptics;
 * - Frameless X-axis labels cleanly aligned to every slot.
 */
@Composable
private fun FullWidthSilkWaveChart(
    spines: List<DaySpineItem>,
    maxSpineSeconds: Int,
    selectedIndex: Int?,
    isScrubbing: Boolean,
    isLight: Boolean,
    waveAccent: Color,
    titleInk: Color,
    subInk: Color,
    faintInk: Color,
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

    val peakIndex = remember(spines) {
        var bestIdx = -1
        var bestSec = 0
        spines.forEachIndexed { idx, item ->
            if (item.totalSeconds > bestSec) {
                bestSec = item.totalSeconds
                bestIdx = idx
            }
        }
        bestIdx
    }
    val highlightIdx = selectedIndex ?: peakIndex
    val highlightSec = highlightIdx.takeIf { it in spines.indices }?.let { spines[it].totalSeconds } ?: 0
    val highlightLabelText = remember(highlightSec) {
        if (highlightSec > 0) formatWavePeakCompact(highlightSec) else ""
    }
    val statsUiFontFamily = androidx.compose.material3.LocalTextStyle.current.fontFamily
    val highlightLabelStyle = remember(waveAccent, statsUiFontFamily) {
        TextStyle(
            fontFamily = statsUiFontFamily,
            color = waveAccent,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }
    val highlightLabelLayout = remember(highlightLabelText, highlightLabelStyle, textMeasurer) {
        if (highlightLabelText.isNotEmpty()) {
            textMeasurer.measure(text = highlightLabelText, style = highlightLabelStyle, maxLines = 1, softWrap = false)
        } else {
            null
        }
    }

    val wavePath = remember { Path() }
    val fillPath = remember { Path() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f) }

    Column(
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (coords.isAttached && coords.size.width > 0) {
                    stageWidthPx = coords.size.width.toFloat()
                }
            }
            .pointerInput(spines.size) {
                if (spines.isEmpty()) return@pointerInput

                fun indexForX(x: Float, width: Float): Int {
                    val count = latestSpines.size.coerceAtLeast(1)
                    if (count == 1) return 0
                    val pad = 10f
                    val usable = (width - pad * 2f).coerceAtLeast(1f)
                    val frac = ((x - pad) / usable).coerceIn(0f, 1f)
                    return (frac * (count - 1)).roundToInt().coerceIn(0, count - 1)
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
                        if (!dragging && abs(dx) > touchSlop * 0.55f && abs(dx) >= abs(dy)) {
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
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(70.dp),
        ) {
            val count = spines.size
            if (count <= 0) return@Canvas
            val maxSec = maxSpineSeconds.coerceAtLeast(1)
            val padX = 10.dp.toPx()
            val topPad = 19.dp.toPx()
            val bottomY = size.height - 2.dp.toPx()
            val waveH = (bottomY - topPad).coerceAtLeast(16f)
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)

            val pts = Array(count) { i ->
                val x = if (count == 1) size.width * 0.5f else padX + usableW * (i.toFloat() / (count - 1).toFloat())
                val norm = (spines[i].totalSeconds.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f)
                val y = if (spines[i].totalSeconds <= 0) {
                    bottomY
                } else {
                    (bottomY - (0.08f + norm * 0.92f) * waveH).coerceIn(topPad, bottomY)
                }
                Offset(x, y)
            }

            // Ultra-subtle baseline hairline
            drawLine(
                color = titleInk.copy(alpha = if (isLight) 0.08f else 0.10f),
                start = Offset(padX, bottomY),
                end = Offset(size.width - padX, bottomY),
                strokeWidth = 0.75.dp.toPx(),
            )

            // Build smooth horizontal-tangent cubic Bezier wave (guaranteed never to overshoot below baseline!)
            wavePath.reset()
            fillPath.reset()
            wavePath.moveTo(pts[0].x, pts[0].y)
            fillPath.moveTo(pts[0].x, bottomY)
            fillPath.lineTo(pts[0].x, pts[0].y)
            for (i in 0 until count - 1) {
                val p0 = pts[i]
                val p1 = pts[i + 1]
                val midX = (p0.x + p1.x) * 0.5f
                wavePath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                fillPath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
            fillPath.lineTo(pts[count - 1].x, bottomY)
            fillPath.close()

            if (maxSpineSeconds > 0) {
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        0.00f to waveAccent.copy(alpha = if (isLight) 0.24f else 0.30f),
                        0.70f to waveAccent.copy(alpha = if (isLight) 0.06f else 0.08f),
                        1.00f to Color.Transparent,
                        startY = topPad,
                        endY = bottomY,
                    ),
                )
                drawPath(
                    path = wavePath,
                    brush = Brush.horizontalGradient(
                        0.00f to waveAccent.copy(alpha = 0.55f),
                        0.32f to waveAccent.copy(alpha = 0.94f),
                        0.82f to (if (isLight) waveAccent else Color(0xFFFFF0D4)),
                        1.00f to waveAccent.copy(alpha = 0.84f),
                    ),
                    style = Stroke(
                        width = 2.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }

            // Luminous highlight stem + halo dot + floating duration caption on active scrub or peak
            if (highlightIdx in pts.indices && spines[highlightIdx].totalSeconds > 0) {
                val hp = pts[highlightIdx]
                drawLine(
                    color = waveAccent.copy(alpha = if (selectedIndex != null) 0.52f else 0.28f),
                    start = Offset(hp.x, hp.y),
                    end = Offset(hp.x, bottomY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (selectedIndex != null) null else dashEffect,
                )
                drawCircle(
                    color = waveAccent.copy(alpha = if (isLight) 0.22f else 0.30f),
                    radius = when {
                        isScrubbing -> 9.5.dp.toPx()
                        selectedIndex != null -> 8.dp.toPx()
                        else -> 6.5.dp.toPx()
                    },
                    center = hp,
                )
                drawCircle(
                    color = if (isLight) waveAccent else Color(0xFFFFF0D4),
                    radius = if (selectedIndex != null) 4.dp.toPx() else 3.4.dp.toPx(),
                    center = hp,
                )
                if (highlightLabelLayout != null) {
                    val lw = highlightLabelLayout.size.width.toFloat()
                    val lh = highlightLabelLayout.size.height.toFloat()
                    val tx = (hp.x - lw * 0.5f).coerceIn(0f, (size.width - lw).coerceAtLeast(0f))
                    val ty = (hp.y - lh - 6.dp.toPx()).coerceAtLeast(0f)
                    drawText(
                        textLayoutResult = highlightLabelLayout,
                        topLeft = Offset(tx, ty),
                    )
                }
            }
        }

        // Frameless X-Axis Labels aligned cleanly across full width
        val labeledSlots = remember(spines) {
            spines.mapIndexedNotNull { idx, item -> item.axisLabel?.let { idx to item } }
        }
        val totalSlots = spines.size.coerceAtLeast(1)
        Layout(
            modifier = Modifier.fillMaxWidth(),
            content = {
                labeledSlots.forEach { (idx, item) ->
                    val isSel = selectedIndex == idx
                    val isPeak = selectedIndex == null && idx == peakIndex && item.totalSeconds > 0
                    val color = when {
                        isSel || isPeak -> waveAccent
                        item.isTodayLabel -> titleInk
                        item.totalSeconds > 0 -> subInk
                        else -> faintInk.copy(alpha = faintInk.alpha * 0.85f)
                    }
                    Text(
                        text = item.axisLabel.orEmpty(),
                        color = color,
                        fontSize = 10.5.sp,
                        fontWeight = if (isSel || isPeak || item.isTodayLabel) FontWeight.Bold else FontWeight.Medium,
                        style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            },
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val placeables = measurables.map { it.measure(loose) }
            val rowW = constraints.maxWidth.coerceAtLeast(1)
            val rowH = placeables.maxOfOrNull { it.height }?.coerceAtLeast(14) ?: 14
            val padPx = 10.dp.toPx()
            val usableW = (rowW.toFloat() - padPx * 2f).coerceAtLeast(1f)
            layout(rowW, rowH) {
                placeables.forEachIndexed { pIdx, p ->
                    val slotIdx = labeledSlots[pIdx].first
                    val cx = if (totalSlots == 1) {
                        rowW * 0.5f
                    } else {
                        padPx + usableW * (slotIdx.toFloat() / (totalSlots - 1).toFloat())
                    }
                    val x = (cx - p.width * 0.5f).roundToInt().coerceIn(0, (rowW - p.width).coerceAtLeast(0))
                    val y = (rowH - p.height) / 2
                    p.placeRelative(x, y)
                }
            }
        }
    }
}

private fun formatWavePeakCompact(seconds: Int): String {
    if (seconds <= 0) return ""
    val totalMin = seconds / 60
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h > 0 && m > 0 -> "${h}h${m}m"
        h > 0 -> "${h}小时"
        totalMin > 0 -> "${totalMin}分"
        else -> "${seconds}秒"
    }
}

/**
 * Placed rectangle produced by [computeSquarifiedTreemap] in container-local pixels.
 */
internal data class TreemapBrickRect(
    val index: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

/**
 * Deterministic Bruls–Huizing–van Wijk squarified treemap layout over `[0, width] x [0, height]`.
 * Input weights should be positive and sorted descending; guarantees 100% area conservation,
 * zero overlap, and aspect ratios as close to 1:1 as possible (eliminating razor-thin slivers).
 */
internal fun computeSquarifiedTreemap(
    weights: List<Float>,
    width: Float,
    height: Float,
): List<TreemapBrickRect> {
    if (weights.isEmpty() || width <= 1f || height <= 1f) return emptyList()
    val valid = weights.mapIndexedNotNull { idx, w ->
        val safe = if (w.isFinite() && w > 0f) w else 0f
        if (safe > 0f) idx to safe else null
    }
    if (valid.isEmpty()) return emptyList()
    val totalWeight = valid.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(1e-6f)
    val totalArea = width * height
    val areas = valid.map { (idx, w) -> idx to (w / totalWeight * totalArea) }

    fun worstRatio(row: List<Pair<Int, Float>>, side: Float): Float {
        if (row.isEmpty() || side <= 1e-4f) return Float.POSITIVE_INFINITY
        var sum = 0f
        var rMax = 0f
        var rMin = Float.POSITIVE_INFINITY
        for ((_, a) in row) {
            sum += a
            if (a > rMax) rMax = a
            if (a < rMin) rMin = a
        }
        if (sum <= 1e-6f || rMin <= 1e-6f) return Float.POSITIVE_INFINITY
        val s2 = sum * sum
        val w2 = side * side
        return max((w2 * rMax) / s2, s2 / (w2 * rMin))
    }

    val out = ArrayList<TreemapBrickRect>(areas.size)
    var rx = 0f
    var ry = 0f
    var rw = width
    var rh = height
    val row = ArrayList<Pair<Int, Float>>()

    fun flushRow(isFinal: Boolean) {
        if (row.isEmpty()) return
        val rowArea = row.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(1e-6f)
        if (rw >= rh) {
            val colW = if (isFinal) rw else (rowArea / rh.coerceAtLeast(1e-4f)).coerceIn(0f, rw)
            var cy = ry
            val colRight = (rx + colW).coerceAtMost(width)
            for (i in row.indices) {
                val (idx, a) = row[i]
                val nextY = if (i == row.lastIndex) {
                    (ry + rh).coerceAtMost(height)
                } else {
                    (cy + a / colW.coerceAtLeast(1e-4f)).coerceAtMost(ry + rh)
                }
                out.add(TreemapBrickRect(index = idx, left = rx, top = cy, right = colRight, bottom = nextY))
                cy = nextY
            }
            rx = colRight
            rw = (width - rx).coerceAtLeast(0f)
        } else {
            val rowH = if (isFinal) rh else (rowArea / rw.coerceAtLeast(1e-4f)).coerceIn(0f, rh)
            var cx = rx
            val rowBottom = (ry + rowH).coerceAtMost(height)
            for (i in row.indices) {
                val (idx, a) = row[i]
                val nextX = if (i == row.lastIndex) {
                    (rx + rw).coerceAtMost(width)
                } else {
                    (cx + a / rowH.coerceAtLeast(1e-4f)).coerceAtMost(rx + rw)
                }
                out.add(TreemapBrickRect(index = idx, left = cx, top = ry, right = nextX, bottom = rowBottom))
                cx = nextX
            }
            ry = rowBottom
            rh = (height - ry).coerceAtLeast(0f)
        }
        row.clear()
    }

    for (item in areas) {
        val shortSide = min(rw, rh)
        if (row.isEmpty()) {
            row.add(item)
        } else {
            val currentWorst = worstRatio(row, shortSide)
            val candidate = ArrayList<Pair<Int, Float>>(row.size + 1).apply {
                addAll(row)
                add(item)
            }
            val nextWorst = worstRatio(candidate, shortSide)
            if (nextWorst <= currentWorst) {
                row.add(item)
            } else {
                flushRow(isFinal = false)
                row.add(item)
            }
        }
    }
    flushRow(isFinal = true)
    return out
}

private data class TreemapBrickItem(
    val id: String,
    val title: String,
    val seconds: Int,
    val sharePercent: Int,
    val volumeCount: Int,
    val targetUnit: PosterWallBookUnit,
    val tailCollageUnits: List<PosterWallBookUnit> = emptyList(),
    val memberBookIds: Set<String>,
    val spineColor: Color,
    val isTailAggregate: Boolean = false,
)

private val TREEMAP_EDITORIAL_HUES = floatArrayOf(
    14f,   // muted terracotta
    208f,  // slate blue
    38f,   // warm ochre
    154f,  // sage green
    276f,  // dusty plum
    186f,  // steel teal
    344f,  // copper rose
    74f,   // olive bronze
)

private fun resolveTreemapBrickGradientColors(
    item: TreemapBrickItem,
    rankIndex: Int,
    isLight: Boolean,
): Pair<Color, Color> {
    if (item.isTailAggregate) {
        return if (isLight) {
            Color(0xFF7B8090) to Color(0xFF666B7B)
        } else {
            Color(0xFF3E414C) to Color(0xFF32343E)
        }
    }
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(item.spineColor.toArgb(), hsl)
    val hue = if (hsl[1] < 0.14f) {
        val idx = abs(rankIndex * 3 + (item.id.hashCode() and 0x7FFF)) % TREEMAP_EDITORIAL_HUES.size
        TREEMAP_EDITORIAL_HUES[idx]
    } else {
        hsl[0]
    }
    val sat = if (isLight) {
        hsl[1].coerceIn(0.28f, 0.50f)
    } else {
        hsl[1].coerceIn(0.24f, 0.46f)
    }
    val baseLight = if (isLight) {
        hsl[2].coerceIn(0.36f, 0.46f)
    } else {
        hsl[2].coerceIn(0.24f, 0.34f)
    }
    val topHsl = floatArrayOf(hue, sat, (baseLight + 0.04f).coerceAtMost(0.54f))
    val botHsl = floatArrayOf(hue, (sat + 0.03f).coerceAtMost(0.56f), (baseLight - 0.04f).coerceAtLeast(0.18f))
    return Color(ColorUtils.HSLToColor(topHsl)) to Color(ColorUtils.HSLToColor(botHsl))
}

@Composable
private fun rememberTreemapUnitCoverBitmap(
    unit: PosterWallBookUnit,
    coverTick: Int,
    palette: AppPalette,
    convertToSimplified: Boolean,
): androidx.compose.ui.graphics.ImageBitmap {
    val book = unit.leadBook
    val realThumb = remember(book.id, book.coverPath, coverTick) {
        CoverAssetCache.getThumb(book.id)
            ?: book.coverPath?.takeIf { it.isNotBlank() }?.let { CoverBitmapCache.get(it) }
    }
    if (realThumb != null) return realThumb
    return remember(book.id, book.title, palette.primary, convertToSimplified) {
        StatsTypographicCoverCache.getOrCreate(
            book = book,
            palette = palette,
            convertToSimplified = convertToSimplified,
        )
    }
}

/**
 * Plan 1 High-Density Squarified Cover-Mosaic Treemap Brick Wall:
 * - Every brick renders its actual book cover (head-safe upper-third crop, falling back to
 *   `StatsTypographicCoverCache` for TXT/coverless books), separated by uniform `3.dp` gutters;
 * - Bottom-anchored soft dark gradient scrim keeps cover art crisp in the upper 60% while making
 *   title, duration, and share percentage razor-legible at the bottom;
 * - Tail books beyond top 15 fold cleanly into a 2x2 mini-cover collage `其余 N 本` brick;
 * - Syncs smoothly with upper wave scrubbing and supports tactile spring press + 1-tap wall focus.
 */
@Composable
private fun StatsTreemapBrickWall(
    rankedUnits: List<PosterWallBookUnit>,
    periodTotalSeconds: Int,
    groupBySeries: Boolean,
    scrubbedBookIds: Set<String>?,
    coverTick: Int,
    palette: AppPalette,
    convertToSimplified: Boolean,
    isLight: Boolean,
    onSelectBookUnit: (PosterWallBookUnit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val safeTotalSec = periodTotalSeconds.coerceAtLeast(1)
    val brickRimColor = if (isLight) Color.Black.copy(alpha = 0.085f) else Color.White.copy(alpha = 0.14f)

    val items = remember(rankedUnits, safeTotalSec, groupBySeries) {
        val maxDirectBricks = 15
        if (rankedUnits.size <= maxDirectBricks + 1) {
            rankedUnits.map { unit ->
                TreemapBrickItem(
                    id = unit.id,
                    title = unit.displayTitle,
                    seconds = unit.seconds.coerceAtLeast(1),
                    sharePercent = ((unit.seconds.toFloat() / safeTotalSec.toFloat()) * 100f)
                        .roundToInt()
                        .coerceIn(0, 100),
                    volumeCount = unit.volumeCount,
                    targetUnit = unit,
                    memberBookIds = unit.memberBookIds,
                    spineColor = unit.spineColor,
                )
            }
        } else {
            val head = rankedUnits.take(maxDirectBricks)
            val tail = rankedUnits.drop(maxDirectBricks)
            val tailSeconds = tail.sumOf { it.seconds }.coerceAtLeast(1)
            val tailMemberIds = buildSet {
                tail.forEach { addAll(it.memberBookIds) }
            }
            val tailUnitWord = if (groupBySeries) "个系列" else "本"
            buildList(maxDirectBricks + 1) {
                head.forEach { unit ->
                    add(
                        TreemapBrickItem(
                            id = unit.id,
                            title = unit.displayTitle,
                            seconds = unit.seconds.coerceAtLeast(1),
                            sharePercent = ((unit.seconds.toFloat() / safeTotalSec.toFloat()) * 100f)
                                .roundToInt()
                                .coerceIn(0, 100),
                            volumeCount = unit.volumeCount,
                            targetUnit = unit,
                            memberBookIds = unit.memberBookIds,
                            spineColor = unit.spineColor,
                        ),
                    )
                }
                add(
                    TreemapBrickItem(
                        id = "__treemap_tail_${tail.size}",
                        title = "其余 ${tail.size} $tailUnitWord",
                        seconds = tailSeconds,
                        sharePercent = ((tailSeconds.toFloat() / safeTotalSec.toFloat()) * 100f)
                            .roundToInt()
                            .coerceIn(0, 100),
                        volumeCount = 1,
                        targetUnit = tail.first(),
                        tailCollageUnits = tail.take(4),
                        memberBookIds = tailMemberIds,
                        spineColor = Color.Gray,
                        isTailAggregate = true,
                    ),
                )
            }
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val bricks = remember(items, widthPx, heightPx) {
            val weights = items.map { it.seconds.toFloat().coerceAtLeast(1f) }
            computeSquarifiedTreemap(weights = weights, width = widthPx, height = heightPx)
        }
        val halfGapPx = with(density) { 1.5.dp.toPx() }
        val headSafeAlign = remember { androidx.compose.ui.BiasAlignment(0f, -0.34f) }

        bricks.forEach { rect ->
            val item = items.getOrNull(rect.index) ?: return@forEach
            val insetLeft = (rect.left + halfGapPx).roundToInt()
            val insetTop = (rect.top + halfGapPx).roundToInt()
            val insetRight = (rect.right - halfGapPx).roundToInt()
            val insetBottom = (rect.bottom - halfGapPx).roundToInt()
            val brickWPx = (insetRight - insetLeft).coerceAtLeast(2)
            val brickHPx = (insetBottom - insetTop).coerceAtLeast(2)
            val brickWDp = with(density) { brickWPx.toDp() }
            val brickHDp = with(density) { brickHPx.toDp() }
            val minEdgeDp = min(brickWDp.value, brickHDp.value)
            val cornerDp = when {
                minEdgeDp >= 64f -> 10.dp
                minEdgeDp >= 38f -> 8.dp
                else -> 6.dp
            }
            val matchesScrub = scrubbedBookIds == null || item.memberBookIds.any { it in scrubbedBookIds }
            val targetAlpha = if (matchesScrub) 1f else 0.30f
            val animatedAlpha by animateFloatAsState(
                targetValue = targetAlpha,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                label = "treemapBrickScrubAlpha",
            )
            val interaction = remember(item.id) { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val pressScale by animateFloatAsState(
                targetValue = if (pressed) 0.962f else 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 560f),
                label = "treemapBrickPressScale",
            )
            val (topBg, botBg) = remember(item.id, item.spineColor, item.isTailAggregate, rect.index, isLight) {
                resolveTreemapBrickGradientColors(item = item, rankIndex = rect.index, isLight = isLight)
            }
            val brickShape = remember(cornerDp) { RoundedCornerShape(cornerDp) }
            val shareText = when {
                item.sharePercent > 0 -> "${item.sharePercent}%"
                item.seconds > 0 -> "<1%"
                else -> "0%"
            }
            val durationText = formatShortDuration(item.seconds)
            val compactDurText = formatWavePeakCompact(item.seconds)
            val showOverlayText = (brickWDp >= 48.dp && brickHDp >= 34.dp)

            Box(
                modifier = Modifier
                    .offset { IntOffset(insetLeft, insetTop) }
                    .size(width = brickWDp, height = brickHDp)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                        alpha = animatedAlpha
                    }
                    .clip(brickShape)
                    .background(Brush.verticalGradient(listOf(topBg, botBg)))
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                    ) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSelectBookUnit(item.targetUnit)
                    },
            ) {
                // Layer 1: Real Book Cover (or 2x2 collage for `其余 N 本` tail brick)
                if (item.isTailAggregate && item.tailCollageUnits.isNotEmpty()) {
                    val collage = item.tailCollageUnits
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            for (c in 0..1) {
                                val u = collage.getOrNull(c) ?: collage.first()
                                val bmp = rememberTreemapUnitCoverBitmap(u, coverTick, palette, convertToSimplified)
                                Image(
                                    bitmap = bmp,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alignment = headSafeAlign,
                                    modifier = Modifier.weight(1f).fillMaxSize(),
                                )
                            }
                        }
                        if (collage.size > 2) {
                            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                for (c in 2..3) {
                                    val u = collage.getOrNull(c) ?: collage.last()
                                    val bmp = rememberTreemapUnitCoverBitmap(u, coverTick, palette, convertToSimplified)
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        alignment = headSafeAlign,
                                        modifier = Modifier.weight(1f).fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF0A0B10).copy(alpha = 0.56f)),
                    )
                } else {
                    val coverBmp = rememberTreemapUnitCoverBitmap(
                        unit = item.targetUnit,
                        coverTick = coverTick,
                        palette = palette,
                        convertToSimplified = convertToSimplified,
                    )
                    Image(
                        bitmap = coverBmp,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        alignment = headSafeAlign,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Layer 2: Bottom legibility scrim ONLY when text is shown (keeps upper cover vivid!)
                if (showOverlayText && !item.isTailAggregate) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.00f to Color.Transparent,
                                    0.38f to Color.Transparent,
                                    0.70f to Color(0xFF06070B).copy(alpha = 0.44f),
                                    1.00f to Color(0xFF06070B).copy(alpha = 0.84f),
                                ),
                            ),
                    )
                }

                // Layer 3: Crisp hairline inner rim for clean cover separation on dark & light cards
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(0.5.dp, brickRimColor, brickShape),
                )

                // Layer 4: Adaptive bottom-anchored typography (zero text over faces, zero overflow)
                val padH = when {
                    brickWDp >= 112.dp -> 10.dp
                    brickWDp >= 68.dp -> 7.dp
                    else -> 5.dp
                }
                val padV = when {
                    brickHDp >= 80.dp -> 8.dp
                    brickHDp >= 48.dp -> 6.dp
                    else -> 4.dp
                }
                when {
                    // Tier 1: Large hero brick (bottom-anchored title + duration · share)
                    brickWDp >= 112.dp && brickHDp >= 78.dp -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = padH, vertical = padV),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = item.title.displayAppZh(),
                                color = Color(0xFFFAFBFD),
                                fontSize = if (brickWDp >= 150.dp && brickHDp >= 110.dp) 14.sp else 12.5.sp,
                                lineHeight = if (brickWDp >= 150.dp && brickHDp >= 110.dp) 18.sp else 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            )
                            val metaLine = buildString {
                                append("$durationText · $shareText")
                                if (groupBySeries && !item.isTailAggregate && item.volumeCount > 1) {
                                    append(" · ${item.volumeCount}卷")
                                }
                            }
                            Text(
                                text = metaLine,
                                color = Color.White.copy(alpha = 0.86f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            )
                        }
                    }

                    // Tier 2: Medium brick (bottom-anchored 1-line title + compact duration)
                    brickWDp >= 68.dp && brickHDp >= 46.dp -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = padH, vertical = padV),
                            verticalArrangement = Arrangement.spacedBy(1.5.dp),
                        ) {
                            Text(
                                text = item.title.displayAppZh(),
                                color = Color(0xFFFAFBFD),
                                fontSize = 11.sp,
                                lineHeight = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            )
                            Text(
                                text = if (brickWDp >= 98.dp) "$compactDurText · $shareText" else compactDurText,
                                color = Color.White.copy(alpha = 0.84f),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            )
                        }
                    }

                    // Tier 3: Compact brick (single compact duration badge or 1-line title)
                    brickWDp >= 48.dp && brickHDp >= 34.dp -> {
                        Text(
                            text = if (item.isTailAggregate) item.title else compactDurText,
                            color = Color(0xFFFAFBFD),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = padH, vertical = padV),
                        )
                    }
                }
            }
        }
    }
}
