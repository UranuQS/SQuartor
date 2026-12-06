package com.squartor.reader.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.horizontalScrollEdgeBlurFade
import kotlinx.coroutines.flow.collectLatest
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Scheme B One-Screen Spatial Liquid Glass Reading Dashboard hosted inside `VitroGlassMorphingPanel`:
 * - ZERO nested boxes/pills/circles/tracks inside the outer glass shell (strictly complies with
 *   UI_DESIGN_SPEC §5.5 & §9 — no "box-in-box", no Material 3-column KPI tables, no MD underline TabRow,
 *   and no vertical accordion list);
 * - Top frameless header (`‹ 本周阅读 11/30–12/6 ›` + naked `×`);
 * - Split horizontal upper stage: Left slender editorial hero duration + 2-line zero-duplication metadata,
 *   Right interactive smooth Bezier silk-wave rhythm chart with finger scrubbing & peak halo;
 * - Lower horizontal real-cover reading strip with floating spine-tinted proportional hairlines,
 *   AGSL horizontal edge fade, and 1-tap camera zoom onto the Poster Wall;
 * - Bottom frameless chronological timeline (`11/9 · 11/16 · 上周 · 本周`) with a single spring-gliding dot.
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
    val subInk = if (isLight) Color(0xFF565B6B) else Color.White.copy(alpha = 0.62f)
    val faintInk = if (isLight) Color(0xFF7B8090) else Color.White.copy(alpha = 0.42f)
    val dividerColor = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.09f)
    val waveAccent = remember(accentColor, isLight, palette.accentText) {
        if (isLight) palette.accentText else lerpColor(accentColor, Color(0xFFFFF2CC), 0.36f)
    }

    val activeSpinesCount = remember(spines) { spines.count { it.totalSeconds > 0 } }
    val avgPerActiveSec = if (activeSpinesCount > 0) totalSeconds / activeSpinesCount else 0
    val activeScrubSpine = selectedSpineIndex?.let { spines.getOrNull(it) }
    val coverTick = CoverAssetCache.versionTick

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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Frameless Minimal Header (`‹ 本周阅读 11/30 – 12/6 ›`   `×`) — ZERO inner circles/capsules!
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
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
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = null,
                            tint = titleInk.copy(alpha = 0.80f),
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
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                        val subCaption = scrubHere?.scrubDateLabel ?: st.dateRangeCaption
                        if (subCaption.isNotBlank()) {
                            Text(
                                text = subCaption,
                                color = if (scrubHere != null) waveAccent else faintInk,
                                fontSize = 11.5.sp,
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
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = titleInk.copy(alpha = if (periodOffset < 0) 0.80f else 0.24f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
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
                    tint = titleInk.copy(alpha = 0.74f),
                    modifier = Modifier.size(17.dp),
                )
            }
        }

        // 2. Split Horizontal Stage (Left Slender Hero Numeral + Calm Metadata | Right Compact Silk Wave)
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
        ) { st ->
            val liveSel = if (st.periodOffset == periodOffset && st.granularity == granularity) selectedSpineIndex else null
            val scrubSpine = liveSel?.let { st.spines.getOrNull(it) }
            val displaySec = scrubSpine?.totalSeconds ?: st.totalSeconds
            val isYearOrAll = st.granularity == StatsGranularity.Year || st.granularity == StatsGranularity.All
            val avgPrefix = if (isYearOrAll) "月均" else "日均"
            val spineUnit = if (isYearOrAll) "月" else "天"

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    // Left: Editorial Slender Hero Duration + 2-Line Zero-Duplication Readout
                    Column(
                        modifier = Modifier.weight(0.47f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        EditorialHeroDuration(
                            seconds = displaySec,
                            titleInk = titleInk,
                            unitInk = titleInk.copy(alpha = 0.72f),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
                                    },
                                    fontSize = 11.5.sp,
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
                                        withStyle(SpanStyle(color = titleInk.copy(alpha = 0.90f), fontWeight = FontWeight.SemiBold)) {
                                            append(formatShortDuration(st.avgPerActiveSec))
                                        }
                                        withStyle(SpanStyle(color = subInk)) { append(" · 连续 ") }
                                        withStyle(SpanStyle(color = waveAccent, fontWeight = FontWeight.SemiBold)) {
                                            append("${currentStreakDays}天")
                                        }
                                    },
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                )
                                Text(
                                    text = "活跃 ${st.activeSpinesCount}/${st.spines.size}$spineUnit · 全时 ${formatShortDuration(allTimeSeconds)}",
                                    color = faintInk,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                )
                            }
                        }
                    }

                    // Right: Compact Interactive Silky Bezier Wave Chart
                    CompactSilkWaveChart(
                        spines = st.spines,
                        maxSpineSeconds = st.maxSpineSeconds,
                        selectedIndex = liveSel,
                        isLight = isLight,
                        waveAccent = waveAccent,
                        titleInk = titleInk,
                        subInk = subInk,
                        faintInk = faintInk,
                        onSelectionChanged = onSpineSelectionChanged,
                        modifier = Modifier.weight(0.53f),
                    )
                }

                // 3. Horizontal Real-Cover Reading Strip (Replaces vertical MD accordion list completely!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .height(0.6.dp)
                        .background(dividerColor),
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${st.periodLabel}常读 · ${st.rankedUnits.size} ${if (groupBySeries) "个系列" else "本书"}",
                            color = titleInk.copy(alpha = if (isLight) 0.72f else 0.66f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                        if (st.rankedUnits.isNotEmpty()) {
                            Text(
                                text = "点封面定位 ›",
                                color = faintInk,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            )
                        }
                    }

                    if (st.rankedUnits.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp),
                        ) {
                            Text(
                                text = "这一期还没有阅读记录",
                                color = faintInk,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    } else {
                        val stripListState = rememberLazyListState()
                        val canScrollLeft by remember(stripListState) {
                            derivedStateOf { stripListState.canScrollBackward }
                        }
                        val canScrollRight by remember(stripListState) {
                            derivedStateOf { stripListState.canScrollForward }
                        }
                        val leftFadeStr by animateFloatAsState(
                            targetValue = if (canScrollLeft) 1f else 0f,
                            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                            label = "statsStripLeftFade",
                        )
                        val rightFadeStr by animateFloatAsState(
                            targetValue = if (canScrollRight) 1f else 0f,
                            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                            label = "statsStripRightFade",
                        )
                        val maxUnitSec = st.rankedUnits.firstOrNull()?.seconds?.coerceAtLeast(1) ?: 1

                        CompositionLocalProvider(LocalOverscrollFactory provides null) {
                            LazyRow(
                                state = stripListState,
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScrollEdgeBlurFade(
                                        enableLeft = true,
                                        enableRight = true,
                                        leftInset = 0.dp,
                                        leftSpan = 24.dp,
                                        rightInset = 0.dp,
                                        rightSpan = 30.dp,
                                        maxBlur = 5.dp,
                                        leftStrengthProvider = { leftFadeStr },
                                        rightStrengthProvider = { rightFadeStr },
                                        keepEffectMounted = true,
                                    ),
                            ) {
                                itemsIndexed(
                                    items = st.rankedUnits.take(15),
                                    key = { _, unit -> unit.id },
                                ) { idx, unit ->
                                    StatsHorizontalCoverStripItem(
                                        unit = unit,
                                        isTopRanked = idx == 0,
                                        barFraction = (unit.seconds.toFloat() / maxUnitSec.toFloat()).coerceIn(0.14f, 1f),
                                        coverTick = coverTick,
                                        isLight = isLight,
                                        waveAccent = waveAccent,
                                        titleInk = titleInk,
                                        subInk = subInk,
                                        onClick = { onSelectBookUnit(unit) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Frameless Chronological Bottom Timeline (`11/9 · 11/16 · 上周 · 本周` + 4dp glowing dot — ZERO nested box!)
        if (granularity != StatsGranularity.All) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .height(0.6.dp)
                    .background(dividerColor),
            )
            FramelessTimelineSwitcher(
                granularity = granularity,
                periodOffset = periodOffset,
                today = today,
                titleInk = titleInk,
                faintInk = faintInk,
                dotColor = waveAccent,
                onSelectPeriodOffset = onSelectPeriodOffset,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
            )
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
    val numSize = if (parts.size >= 2) 32.sp else 42.sp
    val unitSize = if (parts.size >= 2) 13.5.sp else 15.sp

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
                fontWeight = FontWeight.Light,
                letterSpacing = (-1.2).sp,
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
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

private fun splitHeroDurationParts(seconds: Int): List<Pair<String, String>> {
    if (seconds <= 0) return listOf("0" to "分钟")
    val totalMin = seconds / 60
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
 * Compact interactive silky Bezier area wave chart (Scheme B right half):
 * - Smooth clamped monotone cubic curve + translucent vertical gradient veil;
 * - Luminous peak/scrub dot with floating compact label right above the peak;
 * - Full tap & horizontal drag finger scrubbing with clock-tick haptics;
 * - Frameless axis labels (zero circle badges around `今`).
 */
@Composable
private fun CompactSilkWaveChart(
    spines: List<DaySpineItem>,
    maxSpineSeconds: Int,
    selectedIndex: Int?,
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
    val highlightLabelStyle = remember(waveAccent) {
        TextStyle(
            color = waveAccent,
            fontSize = 9.5.sp,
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
                    val pad = 8f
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
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
        ) {
            val count = spines.size
            if (count <= 0) return@Canvas
            val maxSec = maxSpineSeconds.coerceAtLeast(1)
            val padX = 7.dp.toPx()
            val topPad = 17.dp.toPx()
            val bottomY = size.height - 2.dp.toPx()
            val waveH = (bottomY - topPad).coerceAtLeast(12f)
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
                color = titleInk.copy(alpha = if (isLight) 0.10f else 0.11f),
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
                        0.00f to waveAccent.copy(alpha = if (isLight) 0.28f else 0.34f),
                        0.68f to waveAccent.copy(alpha = if (isLight) 0.08f else 0.10f),
                        1.00f to Color.Transparent,
                        startY = topPad,
                        endY = bottomY,
                    ),
                )
                drawPath(
                    path = wavePath,
                    brush = Brush.horizontalGradient(
                        0.00f to waveAccent.copy(alpha = 0.42f),
                        0.32f to waveAccent.copy(alpha = 0.92f),
                        0.82f to (if (isLight) waveAccent else Color(0xFFFFF4D6)),
                        1.00f to waveAccent.copy(alpha = 0.80f),
                    ),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }

            // Luminous highlight stem + halo dot + floating duration caption on active scrub or peak
            if (highlightIdx in pts.indices && spines[highlightIdx].totalSeconds > 0) {
                val hp = pts[highlightIdx]
                drawLine(
                    color = waveAccent.copy(alpha = if (selectedIndex != null) 0.55f else 0.30f),
                    start = Offset(hp.x, hp.y),
                    end = Offset(hp.x, bottomY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (selectedIndex != null) null else dashEffect,
                )
                drawCircle(
                    color = waveAccent.copy(alpha = if (isLight) 0.24f else 0.34f),
                    radius = if (selectedIndex != null) 8.dp.toPx() else 6.dp.toPx(),
                    center = hp,
                )
                drawCircle(
                    color = if (isLight) waveAccent else Color(0xFFFFF4D6),
                    radius = if (selectedIndex != null) 3.8.dp.toPx() else 3.2.dp.toPx(),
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

        // Frameless X-Axis Labels (ZERO circular/pill boxes around labels!)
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
                        fontSize = 9.5.sp,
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
            val rowH = placeables.maxOfOrNull { it.height }?.coerceAtLeast(13) ?: 13
            val padPx = 7.dp.toPx()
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
 * Single frameless real-cover item in Scheme B's horizontal reading strip:
 * - Zero card background box, zero gray progress track box;
 * - Crisp `64×88.dp` poster cover with subtle rim & tactile press micro-scale;
 * - Floating `2.dp` book-spine-colored proportional accent line directly under cover.
 */
@Composable
private fun StatsHorizontalCoverStripItem(
    unit: PosterWallBookUnit,
    isTopRanked: Boolean,
    barFraction: Float,
    coverTick: Int,
    isLight: Boolean,
    waveAccent: Color,
    titleInk: Color,
    subInk: Color,
    onClick: () -> Unit,
) {
    val thumb = remember(unit.leadBook.id, unit.leadBook.coverPath, coverTick) {
        CoverAssetCache.getThumb(unit.leadBook.id)
    }
    val interaction = remember(unit.id) { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.945f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
        label = "statsCoverStripPressScale",
    )
    val coverShape = remember { RoundedCornerShape(9.dp) }
    val rimColor = if (isLight) Color.Black.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.20f)
    val accentLineColor = if (isTopRanked) waveAccent else unit.spineColor

    Column(
        modifier = Modifier
            .width(66.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = 66.dp, height = 90.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(coverShape)
                .background(unit.spineColor)
                .border(0.6.dp, rimColor, coverShape),
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb,
                    contentDescription = unit.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.AutoStories,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.86f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(5.dp))

        // Floating spine-colored proportional accent line (ZERO gray background box!)
        Box(
            modifier = Modifier
                .width((66f * barFraction).dp.coerceAtLeast(10.dp))
                .height(2.dp)
                .clip(CircleShape)
                .background(accentLineColor.copy(alpha = if (isLight) 0.90f else 0.95f)),
        )

        Spacer(modifier = Modifier.height(5.dp))

        Text(
            text = unit.displayTitle.displayAppZh(),
            color = titleInk,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = formatShortDuration(unit.seconds),
            color = if (isTopRanked) waveAccent else subInk,
            fontSize = 10.sp,
            fontWeight = if (isTopRanked) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        )
    }
}

/**
 * Frameless chronological period timeline (`11/9  11/16  上周  本周`) with a single
 * `4.dp` spring-gliding luminous dot under the active period — ZERO nested capsule/track box
 * and ZERO Material Design bottom underline!
 */
@Composable
private fun FramelessTimelineSwitcher(
    granularity: StatsGranularity,
    periodOffset: Int,
    today: LocalDate,
    titleInk: Color,
    faintInk: Color,
    dotColor: Color,
    onSelectPeriodOffset: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val quickPeriodOptions = remember(granularity, today) {
        (-3..0).map { off ->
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

    val tabCenters = remember(granularity) { mutableStateMapOf<Int, Float>() }
    val dotCenterX = remember(granularity) { Animatable(0f) }
    var dotInitialized by remember(granularity) { mutableStateOf(false) }
    val powerSave = LocalPowerSaveMode.current
    val selectedIdx = quickPeriodOptions.indexOfFirst { it.first == periodOffset }

    LaunchedEffect(selectedIdx, granularity, powerSave) {
        if (selectedIdx !in quickPeriodOptions.indices) return@LaunchedEffect
        snapshotFlow { tabCenters[selectedIdx] }.collectLatest { targetX ->
            if (targetX == null || targetX <= 0f) return@collectLatest
            if (!dotInitialized || powerSave) {
                dotCenterX.snapTo(targetX)
                dotInitialized = true
            } else {
                dotCenterX.animateTo(
                    targetValue = targetX,
                    animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
                )
            }
        }
    }

    Row(
        modifier = modifier
            .drawBehind {
                if (dotInitialized && selectedIdx in quickPeriodOptions.indices) {
                    val rPx = 2.dp.toPx()
                    drawCircle(
                        color = dotColor,
                        radius = rPx,
                        center = Offset(dotCenterX.value, size.height - rPx),
                    )
                }
            },
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        quickPeriodOptions.forEachIndexed { idx, (off, label) ->
            val isSel = off == periodOffset
            val textColor by animateColorAsState(
                targetValue = if (isSel) titleInk else faintInk,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                label = "statsTimelineLabelColor",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .onPlaced { coords ->
                        tabCenters[idx] = coords.positionInParent().x + coords.size.width * 0.5f
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelectPeriodOffset(off) }
                    .padding(top = 1.dp, bottom = 9.dp),
            ) {
                Text(
                    text = label,
                    color = textColor,
                    fontSize = if (isSel) 12.sp else 11.5.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                )
            }
        }
    }
}
