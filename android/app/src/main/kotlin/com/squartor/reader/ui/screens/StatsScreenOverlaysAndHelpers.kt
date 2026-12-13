package com.squartor.reader.ui.screens

import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.invalidateSemantics
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.squartor.reader.SharedTopChromeHost
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.glassPressable
import io.github.itshedimisawi.vitro.GlassBackdrop
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay

@Composable
internal fun BoxScope.StatsScreenOverlays(
    sharedTopChromeHost: SharedTopChromeHost?,
    isPureAllShowcase: Boolean,
    topInset: Dp,
    snapshot: PosterWallPeriodSnapshot,
    groupBySeries: Boolean,
    activeSeriesTitle: String?,
    activeUnits: List<PosterWallBookUnit>,
    canExportPoster: Boolean,
    showActivitySheet: Boolean,
    onDismissActivitySheet: () -> Unit,
    leftSheetCommittedPresenting: Boolean,
    leftSheetCommittedOrbVisState: MutableFloatState,
    leftSheetRawPresentingState: State<Boolean>,
    exportCommittedPresenting: Boolean,
    exportCommittedOrbVisState: MutableFloatState,
    effectiveTopIsLight: Boolean,
    topGlassPalette: AppPalette,
    palette: AppPalette,
    style: ReadingStyle,
    effectiveBackdrop: GlassBackdrop?,
    leftAnchorBounds: Rect?,
    onLeftAnchorBounds: (Rect) -> Unit,
    toggleActivitySheetAction: () -> Unit,
    exitSeriesDrillDownAction: () -> Unit,
    toggleSeriesAction: () -> Unit,
    exportAnchorBounds: Rect?,
    onExportAnchorBounds: (Rect) -> Unit,
    clickExportAction: () -> Unit,
    isAnnotationsWall: Boolean,
    annotationsSummaryBadgeNow: String,
    toggleWallFaceLocal: () -> Unit,
    stableExportAnnotationsAction: () -> Unit,
    activeSeriesDrillDownId: String?,
    targetPanelGlassTint: Color,
    publishLeftSheetPresenting: (Boolean) -> Unit,
    publishLeftSheetOrbVis: (Float) -> Unit,
    granularity: StatsGranularity,
    periodOffset: Int,
    today: LocalDate,
    selectedSpineIndex: Int?,
    isScrubbing: Boolean,
    navigatePeriod: (Int) -> Unit,
    onSelectPeriodOffset: (Int) -> Unit,
    onSpineSelectionChanged: (Int?, Boolean) -> Unit,
    view: View,
    requestSeriesFlip: (String?, Offset) -> Unit,
    onSelectSingleBookUnit: (String) -> Unit,
    showAnnotPeriodMenu: Boolean,
    onDismissAnnotPeriodMenu: () -> Unit,
    selectGranularity: (StatsGranularity) -> Unit,
    showMiniDockState: State<Boolean>,
    effectiveMiniDockIsLight: Boolean,
    miniDockGlassPalette: AppPalette,
    miniDockOuterBottomPad: Dp,
    miniDockZoneLumState: MutableFloatState,
    surfaceMaterial: SurfaceMaterialMode,
    posterFeedbackToast: String?,
    isDark: Boolean,
    showExportMenu: Boolean,
    onDismissExportMenu: () -> Unit,
    triggerPosterExport: (Boolean) -> Unit,
    publishExportPresenting: (Boolean) -> Unit,
    publishExportOrbVis: (Float) -> Unit,
) {
    // Layer 2: Standalone fallback Top Capsules (when hosted in MainAppShell, SharedTopChromeBar morphs in place!)
    if (sharedTopChromeHost == null) {
        AnimatedVisibility(
            visible = !isPureAllShowcase,
            enter = fadeIn(tween(durationMillis = 180, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.94f, animationSpec = spring(dampingRatio = 0.86f, stiffness = 520f)),
            exit = fadeOut(tween(durationMillis = 130, easing = FastOutSlowInEasing)) +
                scaleOut(targetScale = 0.94f, animationSpec = spring(dampingRatio = 0.90f, stiffness = 520f)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = topInset + 10.dp),
        ) {
            StatsIos27TopHeader(
                periodLabel = snapshot.periodLabel,
                displaySeconds = snapshot.totalSeconds,
                groupBySeries = groupBySeries,
                activeSeriesTitle = activeSeriesTitle,
                activeSeriesVolumeCount = if (activeSeriesTitle != null) activeUnits.size else 0,
                canExport = canExportPoster,
                activityExpanded = showActivitySheet,
                leftPillPresenting = leftSheetCommittedPresenting,
                leftPillVisibilityProvider = { leftSheetCommittedOrbVisState.floatValue },
                exportMenuPresenting = exportCommittedPresenting,
                exportOrbVisibilityProvider = { exportCommittedOrbVisState.floatValue },
                topIsLight = effectiveTopIsLight,
                topGlassPalette = topGlassPalette,
                basePalette = palette,
                style = style,
                backdrop = effectiveBackdrop,
                onLeftAnchorBounds = onLeftAnchorBounds,
                onToggleActivitySheet = toggleActivitySheetAction,
                onExitSeriesDrillDown = exitSeriesDrillDownAction,
                onToggleSeries = toggleSeriesAction,
                onExportAnchorBounds = onExportAnchorBounds,
                onClickExport = clickExportAction,
                modifier = Modifier.fillMaxWidth(),
                isAnnotationsWall = isAnnotationsWall,
                annotationsBadgeText = annotationsSummaryBadgeNow,
                onToggleWallFace = toggleWallFaceLocal,
                onExportAnnotations = stableExportAnnotationsAction,
            )
        }
    }

    // Layer 2b: Full-Height Liquid Glass Reading Dashboard morphing out of the Left Top Capsule
    // Bottom stops at `expandedStatsSheetBottomClearance` — exact same `12.dp` gap as Main Dock <-> Mini-Dock!
    IsolatedRecomposeScope {
        val panelActiveNow = !isAnnotationsWall &&
            (showActivitySheet || leftSheetRawPresentingState.value) &&
            activeSeriesDrillDownId == null
        val scopedPanelGlassTint = if (panelActiveNow) {
            animateColorAsState(
                targetValue = targetPanelGlassTint,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                label = "statsPanelGlassTint",
            ).value
        } else {
            targetPanelGlassTint
        }
        VitroGlassMorphingPanel(
            visible = !isAnnotationsWall && showActivitySheet && activeSeriesDrillDownId == null,
            anchorBoundsInRoot = leftAnchorBounds,
            palette = topGlassPalette,
            onDismiss = onDismissActivitySheet,
            backdrop = effectiveBackdrop,
            width = Dp.Unspecified,
            horizontalMarginDp = 20.dp,
            anchorCornerDp = 22.dp,
            panelCornerDp = 26.dp,
            anchorPortal = sharedTopChromeHost?.leftForegroundPortal,
            tintOverride = scopedPanelGlassTint,
            onPresentingChanged = publishLeftSheetPresenting,
            onOrbVisibilityChanged = publishLeftSheetOrbVis,
        ) {
            DailyActivityTrendOverlay(
                granularity = granularity,
                periodLabel = snapshot.periodLabel,
                periodOffset = periodOffset,
                today = today,
                totalSeconds = snapshot.totalSeconds,
                allTimeSeconds = snapshot.allTimeSeconds,
                spines = snapshot.spines,
                maxSpineSeconds = snapshot.maxSpineSeconds,
                currentStreakDays = snapshot.currentStreakDays,
                rankedUnits = activeUnits,
                groupBySeries = groupBySeries,
                selectedSpineIndex = selectedSpineIndex,
                isScrubbing = isScrubbing,
                palette = topGlassPalette,
                accentColor = palette.primary,
                onNavigatePeriod = navigatePeriod,
                onSelectPeriodOffset = onSelectPeriodOffset,
                onSpineSelectionChanged = onSpineSelectionChanged,
                onAutoStepPreviousPeriod = { navigatePeriod(-1) },
                onSelectBookUnit = { unit ->
                    onDismissActivitySheet()
                    val seriesSubs = if (groupBySeries) snapshot.seriesSubUnitsBySeriesId[unit.id] else null
                    if (seriesSubs != null && seriesSubs.size > 1) {
                        requestSeriesFlip(unit.id, Offset(view.width * 0.5f, view.height * 0.48f))
                    } else {
                        onSelectSingleBookUnit(unit.id)
                    }
                },
                onDismiss = onDismissActivitySheet,
            )
        }
    }

    // Layer 2c: Annotations Wall top-left `标注 | 本周 ⌄` period selector popover
    val annotPeriodItems = remember(granularity, palette) {
        val accent = if (palette.isLight) palette.accentText else palette.primarySoft
        StatsGranularity.entries.map { g ->
            val lbl = when (g) {
                StatsGranularity.Week -> "本周"
                StatsGranularity.Month -> "本月"
                StatsGranularity.Year -> "今年"
                StatsGranularity.All -> "全部时间"
            }
            VitroGlassPopoverItem(
                label = lbl,
                selected = g == granularity,
                tint = if (g == granularity) accent else Color.Unspecified,
                onClick = {
                    onDismissAnnotPeriodMenu()
                    selectGranularity(g)
                },
            )
        }
    }
    VitroGlassPopoverMenu(
        visible = isAnnotationsWall && showAnnotPeriodMenu,
        anchorBoundsInRoot = leftAnchorBounds,
        items = annotPeriodItems,
        palette = palette,
        onDismiss = onDismissAnnotPeriodMenu,
        backdrop = effectiveBackdrop,
        width = 166.dp,
        anchorCornerDp = 22.dp,
        anchorPortal = sharedTopChromeHost?.leftForegroundPortal,
        onPresentingChanged = publishLeftSheetPresenting,
        onOrbVisibilityChanged = publishLeftSheetOrbVis,
    )

    // Layer 3: Standalone fallback Mini-Dock (when hosted in MainAppShell, MainStatsMiniDockSlot hosts it strictly BEHIND Main Navigation Dock!)
    if (sharedTopChromeHost == null) {
        StatsBottomPeriodCapsule(
            granularity = granularity,
            visibleState = showMiniDockState,
            botIsLight = effectiveMiniDockIsLight,
            glassPalette = miniDockGlassPalette,
            style = style,
            backdrop = effectiveBackdrop,
            onSelectGranularity = { next -> selectGranularity(next) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = miniDockOuterBottomPad),
            botLuminanceState = miniDockZoneLumState,
            appPalette = palette,
            pureAllShowcaseMode = isPureAllShowcase,
        )
    }

    // Subtle high-contrast notice when reading time tracking is disabled in Settings
    AnimatedVisibility(
        visible = !style.trackReadingStats && !isAnnotationsWall && !showActivitySheet && posterFeedbackToast == null,
        enter = fadeIn(tween(180)) + slideInVertically { -it / 2 },
        exit = fadeOut(tween(160)) + slideOutVertically { -it / 2 },
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = topInset + if (isPureAllShowcase) 16.dp else 72.dp),
    ) {
        val noticeIsLight = effectiveTopIsLight && !surfaceMaterial.usesRealtimeBackdrop
        val noticeBg = if (noticeIsLight) Color(0xF5FFFFFF) else Color(0xE6161822)
        val noticeBorder = if (noticeIsLight) palette.primary.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.16f)
        val noticeInk = if (noticeIsLight) palette.text.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.92f)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(CircleShape)
                .background(noticeBg)
                .border(0.6.dp, noticeBorder, CircleShape)
                .padding(horizontal = 13.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.VisibilityOff,
                contentDescription = null,
                tint = noticeInk.copy(alpha = 0.78f),
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "已关闭阅读时长统计",
                color = noticeInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }

    // Poster export feedback toast
    AnimatedVisibility(
        visible = posterFeedbackToast != null,
        enter = fadeIn(tween(180)) + slideInVertically { -it / 2 },
        exit = fadeOut(tween(160)) + slideOutVertically { -it / 2 },
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = topInset + 76.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xE816171E))
                .border(0.6.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                text = posterFeedbackToast.orEmpty(),
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }

    // Right-capsule morphing Export Liquid Glass Popover with exact anchor icon handoff & landing recoil!
    val exportMenuItems = remember(activeUnits, snapshot, isDark) {
        listOf(
            VitroGlassPopoverItem(
                label = "导出完整封面海报墙",
                selected = false,
                icon = Icons.Rounded.Image,
                onClick = { triggerPosterExport(false) },
            ),
            VitroGlassPopoverItem(
                label = "无书名隐私版",
                selected = false,
                icon = Icons.Rounded.VisibilityOff,
                onClick = { triggerPosterExport(true) },
            ),
        )
    }
    VitroGlassPopoverMenu(
        visible = !isAnnotationsWall && showExportMenu,
        anchorBoundsInRoot = exportAnchorBounds,
        items = exportMenuItems,
        palette = topGlassPalette,
        onDismiss = onDismissExportMenu,
        backdrop = effectiveBackdrop,
        width = 196.dp,
        anchorCornerDp = 22.dp,
        anchorIcon = null,
        anchorPortal = sharedTopChromeHost?.rightForegroundPortal,
        onPresentingChanged = publishExportPresenting,
        onOrbVisibilityChanged = publishExportOrbVis,
    )
}

internal fun computeMillisUntilNextMidnight(now: LocalDateTime): Long {
    val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay()
    return Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1L)
}

@Composable
internal fun rememberCurrentLocalDateState(
    nowProvider: () -> LocalDateTime = { LocalDateTime.now() },
): State<LocalDate> {
    val currentDateState = remember { mutableStateOf(nowProvider().toLocalDate()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestNowProvider by rememberUpdatedState(nowProvider)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val fresh = latestNowProvider().toLocalDate()
                if (currentDateState.value != fresh) {
                    currentDateState.value = fresh
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    LaunchedEffect(currentDateState.value) {
        val now = latestNowProvider()
        val freshToday = now.toLocalDate()
        if (currentDateState.value != freshToday) {
            currentDateState.value = freshToday
            return@LaunchedEffect
        }
        val waitMs = computeMillisUntilNextMidnight(now)
        delay(waitMs + 250L)
        currentDateState.value = latestNowProvider().toLocalDate()
    }
    return currentDateState
}

/**
 * Backward-compatible host for MainModalsAndHelpers.kt.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsDetailScreen(
    books: List<BookEntry>,
    dailyTotals: Map<String, Int>,
    bookStats: Map<String, Map<String, Int>>,
    palette: AppPalette,
    onBack: () -> Unit,
    onOpenBook: (BookEntry) -> Unit,
) {
    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    Box(modifier = Modifier.fillMaxSize()) {
        StatsScreen(
            books = books,
            dailyTotals = dailyTotals,
            bookStats = bookStats,
            palette = palette,
            onOpenBook = onOpenBook,
            onOpenDetail = {},
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 18.dp, top = topInset + 10.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(if (palette.isLight) Color.White.copy(alpha = 0.88f) else Color(0xFF22242D).copy(alpha = 0.88f))
                .glassPressable(
                    onClick = onBack,
                    shape = CircleShape,
                    tier = GlassPressTier.Orb,
                    haptic = HapticFeedbackType.TextHandleMove,
                    isDarkSurface = !palette.isLight,
                    contentDescription = "返回",
                ),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                tint = palette.text,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun StatsBackHandlersHost(
    resolvedIsVisibleState: State<Boolean>,
    isCameraFocused: Boolean,
    isAnnotationsWall: Boolean,
    hasActiveSeriesDrillDown: Boolean,
    isPureAllShowcase: Boolean,
    onDismissCameraFocus: () -> Unit,
    onExitSeriesDrillDown: () -> Unit,
    onToggleWallFace: () -> Unit,
    onExitPureAllShowcase: () -> Unit,
) {
    val visible = resolvedIsVisibleState.value
    BackHandler(enabled = visible && isCameraFocused && !isAnnotationsWall, onBack = onDismissCameraFocus)
    BackHandler(enabled = visible && !isCameraFocused && hasActiveSeriesDrillDown && !isAnnotationsWall, onBack = onExitSeriesDrillDown)
    BackHandler(enabled = visible && isAnnotationsWall, onBack = onToggleWallFace)
    BackHandler(enabled = visible && isPureAllShowcase && !isCameraFocused, onBack = onExitPureAllShowcase)
}

/**
 * Zero-recomposition Semantics pruner for Stats dual-face 3D flip:
 * clears descendant semantics on the hidden rear face AND on both faces while the 3D card is mid-flip
 * so Accessibility services (TalkBack / GKD / Mika) skip walking hidden poster tiles & annotation cards
 * during 144Hz flips, restoring full semantics cleanly once settled.
 */
internal data class ClearHiddenStatsFlipFaceSemanticsElement(
    val clearedState: State<Boolean>,
) : ModifierNodeElement<ClearHiddenStatsFlipFaceSemanticsNode>() {
    override fun create() = ClearHiddenStatsFlipFaceSemanticsNode(clearedState)
    override fun update(node: ClearHiddenStatsFlipFaceSemanticsNode) {
        val changed = node.clearedState !== clearedState
        node.clearedState = clearedState
        if (changed) node.refreshObservation()
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "clearHiddenStatsFlipFaceSemantics"
    }
}

internal class ClearHiddenStatsFlipFaceSemanticsNode(
    var clearedState: State<Boolean>,
) : Modifier.Node(),
    SemanticsModifierNode,
    ObserverModifierNode {
    private var cleared: Boolean = true
    override val shouldClearDescendantSemantics: Boolean get() = cleared
    override fun onAttach() {
        refreshObservation()
    }
    override fun onObservedReadsChanged() {
        refreshObservation()
    }
    fun refreshObservation() {
        var nextCleared = true
        observeReads {
            nextCleared = clearedState.value
        }
        if (nextCleared != cleared) {
            cleared = nextCleared
            invalidateSemantics()
        }
    }
    override fun SemanticsPropertyReceiver.applySemantics() {
        if (cleared) hideFromAccessibility()
    }
}
