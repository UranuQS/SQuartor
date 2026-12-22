package com.squartor.reader.ui.reader

import com.squartor.reader.ui.icons.SquartorIcons
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.ProvideSubpageGlassPreBlur
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.VitroPopoverHostState
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.rememberSubpageGlassPreBlurBundle
import com.squartor.reader.ui.glass.scrollEdgeVeil
import com.squartor.reader.ui.glass.subpageGlassSceneBackdrop
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

internal enum class ReaderSettingsRoute {
    Home,
    Layout,
    Prefs,
}

internal enum class ReaderLensControlId {
    FontSize,
    FontWeight,
    LineHeight,
    ParagraphSpacing,
    LetterSpacing,
    PageMargin,
    OverlayOpacity,
}

internal enum class ReaderTypographyPreset(
    val label: String,
    val lineHeight: Float,
    val paragraphSpacing: Float,
    val letterSpacing: Float,
    val pageMargin: Float,
    val verticalMargin: Float,
) {
    Compact(
        label = "紧凑",
        lineHeight = 1.45f,
        paragraphSpacing = 6f,
        letterSpacing = 0.0f,
        pageMargin = 16f,
        verticalMargin = 20f,
    ),
    Standard(
        label = "标准",
        lineHeight = 1.65f,
        paragraphSpacing = 12f,
        letterSpacing = 0.2f,
        pageMargin = 22f,
        verticalMargin = 28f,
    ),
    Airy(
        label = "舒展",
        lineHeight = 1.90f,
        paragraphSpacing = 18f,
        letterSpacing = 0.5f,
        pageMargin = 28f,
        verticalMargin = 36f,
    );

    fun matches(style: ReadingStyle): Boolean {
        return abs(style.lineHeight - lineHeight) <= 0.03f &&
            abs(style.paragraphSpacing - paragraphSpacing) <= 1.1f &&
            abs(style.letterSpacing - letterSpacing) <= 0.06f &&
            abs(style.pageMargin - pageMargin) <= 1.1f
    }

    fun applyTo(style: ReadingStyle): ReadingStyle = style.copy(
        lineHeight = lineHeight,
        paragraphSpacing = paragraphSpacing,
        letterSpacing = letterSpacing,
        pageMargin = pageMargin,
        verticalMargin = verticalMargin,
    )
}

@androidx.compose.runtime.Immutable
internal data class ReaderTypographyDragDraft(
    val fontSize: Float,
    val fontWeightValue: Int,
    val lineHeight: Float,
    val paragraphSpacing: Float,
    val letterSpacing: Float,
    val pageMargin: Float,
) {
    fun toPreviewStyle(base: ReadingStyle): ReadingStyle = base.copy(
        fontSize = fontSize.coerceIn(14f, 32f),
        fontWeightValue = quantizeDragWeight(fontWeightValue),
        lineHeight = lineHeight.coerceIn(1.2f, 2.6f),
        paragraphSpacing = paragraphSpacing.coerceIn(0f, 30f),
        letterSpacing = letterSpacing.coerceIn(0f, 2f),
        pageMargin = pageMargin.coerceIn(0f, 52f),
    )

    /**
     * Quantizes typography parameters that trigger StaticLayout shaping & Android CJK Glyph Atlas
     * rasterization during 144Hz slider drags (only 19 integer font sizes, 9 weights, 0.05 lineHeight,
     * 0.05 letterSpacing, 2dp margin). Keeps [paragraphSpacing] continuous because paragraph spacing
     * uses a 0.01ms pure yOffset fast path with zero StaticLayout rebuild.
     */
    fun toQuantizedLayoutStyle(base: ReadingStyle): ReadingStyle = base.copy(
        fontSize = fontSize.roundToInt().toFloat().coerceIn(14f, 32f),
        fontWeightValue = ((fontWeightValue / 100f).roundToInt() * 100).coerceIn(100, 900),
        lineHeight = ((lineHeight * 20f).roundToInt() / 20f).coerceIn(1.2f, 2.6f),
        paragraphSpacing = paragraphSpacing.coerceIn(0f, 30f),
        letterSpacing = ((letterSpacing * 20f).roundToInt() / 20f).coerceIn(0f, 2f),
        pageMargin = ((pageMargin / 2f).roundToInt() * 2f).coerceIn(0f, 52f),
    )

    /**
     * Continuous GPU micro-scale ratio bridging the quantized integer layout font size to the exact
     * finger-tracked continuous fontSize (e.g. 20.49/20 -> 21*0.9767 = 20.51sp: C0-continuous with
     * zero Glyph Atlas cache misses).
     */
    fun fontSizeVisualScale(): Float {
        val clamped = fontSize.coerceIn(14f, 32f)
        val quantized = clamped.roundToInt().toFloat().coerceIn(14f, 32f)
        return (clamped / quantized).coerceIn(0.95f, 1.05f)
    }

    fun snappedToCommittedStyle(base: ReadingStyle): ReadingStyle = base.copy(
        fontSize = fontSize.roundToInt().toFloat().coerceIn(14f, 32f),
        fontWeightValue = ((fontWeightValue / 100f).roundToInt() * 100).coerceIn(100, 900),
        lineHeight = ((lineHeight * 20f).roundToInt() / 20f).coerceIn(1.2f, 2.6f),
        paragraphSpacing = ((paragraphSpacing / 2f).roundToInt() * 2).toFloat().coerceIn(0f, 30f),
        letterSpacing = ((letterSpacing * 10f).roundToInt() / 10f).coerceIn(0f, 2f),
        pageMargin = ((pageMargin / 2f).roundToInt() * 2).toFloat().coerceIn(0f, 52f),
    )

    companion object {
        fun quantizeDragWeight(rawWeight: Int): Int =
            ((rawWeight.coerceIn(100, 900) / 25f).roundToInt() * 25).coerceIn(100, 900)

        fun fromStyle(style: ReadingStyle): ReaderTypographyDragDraft = ReaderTypographyDragDraft(
            fontSize = style.fontSize,
            fontWeightValue = style.fontWeightValue,
            lineHeight = style.lineHeight,
            paragraphSpacing = style.paragraphSpacing,
            letterSpacing = style.letterSpacing,
            pageMargin = style.pageMargin,
        )
    }
}

@Composable
internal fun ReaderSettingsFloatingPanel(
    bookTitle: String,
    globalStyle: ReadingStyle,
    effectiveStyle: ReadingStyle,
    bookOverride: BookReadingOverride?,
    importedFonts: List<ImportedFont> = emptyList(),
    palette: AppPalette,
    themeSwatchColor: Color,
    glass: ReaderGlassColors,
    isInteractive: Boolean = true,
    onSliderDraggingChanged: (Boolean) -> Unit = {},
    onTypographyDragDraftChanged: (ReaderTypographyDragDraft?) -> Unit = {},
    onTypographyDragCommit: (ReaderTypographyDragDraft) -> Unit = {},
    onImportFontClick: (() -> Unit)? = null,
    onEnableBookOverride: (() -> Unit)? = null,
    onUpdateBookOverride: (((BookReadingOverride) -> BookReadingOverride) -> Unit)? = null,
    onResetBookOverride: (() -> Unit)? = null,
    onPromoteBookOverrideToGlobal: (() -> Unit)? = null,
    onClosePanel: () -> Unit,
    onUpdateGlobalStyle: (ReadingStyle) -> Unit,
) {
    val view = LocalView.current
    val isMangaMode = LocalReaderMangaMode.current
    var activeRoute by remember { mutableStateOf(ReaderSettingsRoute.Home) }
    val scrollState = rememberScrollState()

    // System edge-swipe back already triggers Android 16 / Flyme native navigation haptic;
    // do not fire a second CLOCK_TICK here (keep CLOCK_TICK strictly on explicit `<` button taps).
    BackHandler(enabled = isInteractive && activeRoute != ReaderSettingsRoute.Home) {
        activeRoute = ReaderSettingsRoute.Home
    }

    val hasBookOverride = bookOverride != null
    val persistedBannerDismissed = bookOverride?.scopeBannerDismissed == true
    var optimisticDismissed by remember(bookTitle, hasBookOverride, persistedBannerDismissed) {
        mutableStateOf(persistedBannerDismissed)
    }
    val diffCount = remember(bookOverride, globalStyle) {
        bookOverride?.diffCountAgainst(globalStyle) ?: 0
    }
    val cleanTitle = remember(bookTitle) { cleanBookTitle(bookTitle) }

    val latestGlobalStyle by rememberUpdatedState(globalStyle)
    val latestEffectiveStyle by rememberUpdatedState(effectiveStyle)
    val latestBookOverride by rememberUpdatedState(bookOverride)
    val latestOnUpdateGlobalStyle by rememberUpdatedState(onUpdateGlobalStyle)
    val latestOnUpdateBookOverride by rememberUpdatedState(onUpdateBookOverride)
    val latestOnSliderDraggingChanged by rememberUpdatedState(onSliderDraggingChanged)
    val latestOnTypographyDragDraftChanged by rememberUpdatedState(onTypographyDragDraftChanged)
    val latestOnTypographyDragCommit by rememberUpdatedState(onTypographyDragCommit)

    // Effortless Auto-Ghost While Dragging: softly dims non-active rows & sheet chrome while finger holds & drags
    // any typography slider — zero layout resize, zero extra clicks, instant smooth restore the millisecond finger lifts.
    // Typography sliders mutate only this lightweight local draft while dragging (zero chapter re-pagination!),
    // committing the final snapped style in one shot on finger lift.
    var activeDraggingControl by remember { mutableStateOf<ReaderLensControlId?>(null) }
    var activeTypographyDraft by remember { mutableStateOf<ReaderTypographyDragDraft?>(null) }
    // Keeps rapid back-to-back slider drags (e.g. FontSize -> LineHeight) & odometer readouts consistent
    // during the 1-2 frame window before ViewModel StateFlow emits the newly committed effectiveStyle.
    var pendingCommittedStyle by remember { mutableStateOf<ReadingStyle?>(null) }
    var lastCommittedStyleBaseline by remember { mutableStateOf<ReadingStyle?>(null) }
    val latestPendingCommittedStyle by rememberUpdatedState(pendingCommittedStyle)
    val isDraggingSlider = activeDraggingControl != null
    val effectiveBaseStyle = pendingCommittedStyle ?: effectiveStyle
    val displayStyle = remember(effectiveBaseStyle, activeTypographyDraft) {
        activeTypographyDraft?.toPreviewStyle(effectiveBaseStyle) ?: effectiveBaseStyle
    }
    LaunchedEffect(effectiveStyle) {
        if (pendingCommittedStyle != null && effectiveStyle != lastCommittedStyleBaseline) {
            pendingCommittedStyle = null
            lastCommittedStyleBaseline = null
        }
    }
    fun clearTransientTypographyState() {
        activeDraggingControl = null
        activeTypographyDraft = null
        pendingCommittedStyle = null
        lastCommittedStyleBaseline = null
        latestOnSliderDraggingChanged(false)
        latestOnTypographyDragDraftChanged(null)
    }
    LaunchedEffect(isInteractive) {
        if (!isInteractive) {
            if (activeDraggingControl != null || activeTypographyDraft != null || pendingCommittedStyle != null) {
                clearTransientTypographyState()
            }
            if (activeRoute != ReaderSettingsRoute.Home) {
                delay(260L)
                activeRoute = ReaderSettingsRoute.Home
            }
        }
    }
    LaunchedEffect(activeRoute) {
        if (activeDraggingControl != null || activeTypographyDraft != null) {
            activeDraggingControl = null
            activeTypographyDraft = null
            latestOnSliderDraggingChanged(false)
            latestOnTypographyDragDraftChanged(null)
        }
        if (scrollState.value > 0) {
            scrollState.scrollTo(0)
        }
    }
    LaunchedEffect(isMangaMode) {
        if (isMangaMode && activeRoute == ReaderSettingsRoute.Layout) {
            activeRoute = ReaderSettingsRoute.Home
        }
    }
    val ghostOthersAlpha by animateFloatAsState(
        targetValue = if (isDraggingSlider) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (isDraggingSlider) 105 else 155,
            easing = FastOutSlowInEasing,
        ),
        label = "readerSettingsGhostOthers",
    )

    fun currentSeedEffectiveStyle(): ReadingStyle = latestPendingCommittedStyle ?: latestEffectiveStyle

    fun updateOverridableStyle(transform: (ReadingStyle) -> ReadingStyle) {
        val currentOverride = latestBookOverride
        val updateOverrideCb = latestOnUpdateBookOverride
        val seedEffective = currentSeedEffectiveStyle()
        if (currentOverride != null && updateOverrideCb != null) {
            val nextEffective = transform(seedEffective)
            val nextOverride = nextEffective.toBookReadingOverride(
                scopeBannerDismissed = currentOverride.scopeBannerDismissed,
            )
            if (nextOverride != currentOverride) {
                updateOverrideCb { latest ->
                    nextEffective.toBookReadingOverride(
                        scopeBannerDismissed = latest.scopeBannerDismissed,
                    )
                }
            }
        } else {
            val currentGlobal = latestPendingCommittedStyle ?: latestGlobalStyle
            val nextGlobal = transform(currentGlobal)
            if (nextGlobal != latestGlobalStyle) {
                latestOnUpdateGlobalStyle(nextGlobal)
            }
        }
    }

    fun updateTypographyDraft(transform: (ReaderTypographyDragDraft) -> ReaderTypographyDragDraft) {
        val seed = activeTypographyDraft ?: ReaderTypographyDragDraft.fromStyle(currentSeedEffectiveStyle())
        val next = transform(seed)
        if (next != activeTypographyDraft) {
            activeTypographyDraft = next
            latestOnTypographyDragDraftChanged(next)
        }
    }

    fun commitTypographyDraftIfNeeded() {
        val draft = activeTypographyDraft ?: return
        activeTypographyDraft = null
        val seedEffective = currentSeedEffectiveStyle()
        val committedStyle = draft.snappedToCommittedStyle(seedEffective)
        val committedDraft = ReaderTypographyDragDraft.fromStyle(committedStyle)
        if (committedStyle != seedEffective) {
            lastCommittedStyleBaseline = latestEffectiveStyle
            pendingCommittedStyle = committedStyle
            latestOnTypographyDragCommit(committedDraft)
            updateOverridableStyle { draft.snappedToCommittedStyle(it) }
        } else if (pendingCommittedStyle == null) {
            latestOnTypographyDragDraftChanged(null)
        }
    }

    fun setDraggingControl(controlId: ReaderLensControlId, active: Boolean) {
        if (active) {
            activeDraggingControl = controlId
            latestOnSliderDraggingChanged(true)
            if (activeTypographyDraft == null) {
                val seed = ReaderTypographyDragDraft.fromStyle(currentSeedEffectiveStyle())
                activeTypographyDraft = seed
                latestOnTypographyDragDraftChanged(seed)
            }
        } else if (activeDraggingControl == controlId) {
            activeDraggingControl = null
            latestOnSliderDraggingChanged(false)
            commitTypographyDraftIfNeeded()
        }
    }

    fun updateGlobalOnlyStyle(transform: (ReadingStyle) -> ReadingStyle) {
        val currentGlobal = latestGlobalStyle
        val nextGlobal = transform(currentGlobal)
        if (nextGlobal != currentGlobal) {
            latestOnUpdateGlobalStyle(nextGlobal)
        }
    }

    val accentTint = remember(palette.primary, glass.dark) {
        resolveReaderCrispAccent(palette, glass.dark)
    }

    val sheetPopoverHost = remember { VitroPopoverHostState() }
    val sheetHasPopover by remember {
        derivedStateOf {
            sheetPopoverHost.entries.isNotEmpty() || sheetPopoverHost.panelEntries.isNotEmpty()
        }
    }
    val useSheetPopoverBackdrop = (activeRoute == ReaderSettingsRoute.Home || activeRoute == ReaderSettingsRoute.Prefs) &&
        isInteractive &&
        activeDraggingControl == null
    val sheetBackdropBundle = rememberSubpageGlassPreBlurBundle(
        readingStyle = effectiveStyle,
        isLight = !glass.dark,
        enabled = useSheetPopoverBackdrop,
    )
    LaunchedEffect(useSheetPopoverBackdrop, sheetHasPopover) {
        if (!useSheetPopoverBackdrop || !sheetHasPopover) {
            sheetBackdropBundle.preBlur.releaseOffscreen()
        }
    }
    val sheetRecordBackingColor = if (glass.dark) Color(0xFF151519) else Color(0xFFF3F3F7)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(28.dp)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (useSheetPopoverBackdrop) {
                        Modifier.subpageGlassSceneBackdrop(
                            bundle = sheetBackdropBundle,
                            fullFrameBakeProvider = { sheetHasPopover },
                            topOnly = false,
                            recordBackingColor = sheetRecordBackingColor,
                            recordAndBakeEnabledProvider = { sheetHasPopover },
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(start = 14.dp, end = 14.dp, top = 10.dp),
        ) {
        // 1. Compact Pinned Header: Home (「阅读版式」/「漫画设置」 + 「独立版式」) or Subpage (‹ Back + Title) + Close orb
        val isSubpage = activeRoute != ReaderSettingsRoute.Home
        val headerOrbFill = glass.solidOrb
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = ghostOthersAlpha },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 38.dp),
            ) {
                AnimatedContent(
                    targetState = activeRoute,
                    transitionSpec = {
                        val isPush = targetState != ReaderSettingsRoute.Home && initialState == ReaderSettingsRoute.Home
                        val enterDur = 210
                        val exitDur = 135
                        if (isPush) {
                            (fadeIn(tween(enterDur, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(tween(enterDur, easing = FastOutSlowInEasing)) { w ->
                                    (w * 0.14f).roundToInt()
                                })
                                .togetherWith(
                                    fadeOut(tween(exitDur, easing = FastOutSlowInEasing)) +
                                        slideOutHorizontally(tween(exitDur, easing = FastOutSlowInEasing)) { w ->
                                            -(w * 0.08f).roundToInt()
                                        },
                                )
                        } else {
                            (fadeIn(tween(enterDur, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(tween(enterDur, easing = FastOutSlowInEasing)) { w ->
                                    -(w * 0.10f).roundToInt()
                                })
                                .togetherWith(
                                    fadeOut(tween(exitDur, easing = FastOutSlowInEasing)) +
                                        slideOutHorizontally(tween(exitDur, easing = FastOutSlowInEasing)) { w ->
                                            (w * 0.14f).roundToInt()
                                        },
                                )
                        }
                    },
                    label = "readerSettingsHeaderUnified",
                    modifier = Modifier.weight(1f),
                ) { route ->
                    val routeIsSubpage = route != ReaderSettingsRoute.Home
                    val routeTitle = when (route) {
                        ReaderSettingsRoute.Home -> if (isMangaMode) "漫画设置" else "阅读版式"
                        ReaderSettingsRoute.Layout -> "版式精调"
                        ReaderSettingsRoute.Prefs -> if (isMangaMode) "纸张与操控偏好" else "文本与交互"
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 38.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (routeIsSubpage) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .glassPressable(
                                            onClick = {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                activeRoute = ReaderSettingsRoute.Home
                                            },
                                            shape = CircleShape,
                                            tier = GlassPressTier.Orb,
                                            enabled = isInteractive,
                                            haptic = null,
                                            isDarkSurface = glass.dark,
                                            contentDescription = "返回阅读版式主页",
                                        )
                                        .vitroFingerSpotlight(
                                            shape = CircleShape,
                                            accentColor = palette.accentText,
                                            isDarkSurface = glass.dark,
                                            maxRadiusDp = 36.dp,
                                            intensity = 0.95f,
                                        )
                                        .clip(CircleShape)
                                        .background(headerOrbFill),
                                ) {
                                    Icon(
                                        imageVector = SquartorIcons.ChevronLeft,
                                        contentDescription = null,
                                        tint = glass.text,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                            Text(
                                text = routeTitle,
                                color = glass.text,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }

                        if (!routeIsSubpage) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "独立版式",
                                    color = if (hasBookOverride) accentTint else glass.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (hasBookOverride) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .then(
                                            if (hasBookOverride && optimisticDismissed && isInteractive) {
                                                Modifier.glassPressable(
                                                    onClick = {
                                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                        optimisticDismissed = false
                                                        latestOnUpdateBookOverride?.invoke {
                                                            it.copy(scopeBannerDismissed = false)
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(8.dp),
                                                    tier = GlassPressTier.CapsuleItem,
                                                    enabled = true,
                                                    haptic = null,
                                                    isDarkSurface = glass.dark,
                                                    contentDescription = "展开独立版式提示",
                                                )
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .padding(horizontal = 2.dp, vertical = 2.dp),
                                )
                                Ios27GlassToggle(
                                    checked = hasBookOverride,
                                    onCheckedChange = { enable ->
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        clearTransientTypographyState()
                                        if (enable) {
                                            optimisticDismissed = false
                                            onEnableBookOverride?.invoke()
                                        } else {
                                            optimisticDismissed = false
                                            onResetBookOverride?.invoke()
                                        }
                                    },
                                    palette = palette,
                                    enabled = isInteractive && (onEnableBookOverride != null || onResetBookOverride != null),
                                    isDarkOverride = glass.dark,
                                    surfaceBackdropColor = sheetRecordBackingColor,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .glassPressable(
                            onClick = onClosePanel,
                            shape = CircleShape,
                            tier = GlassPressTier.Orb,
                            enabled = isInteractive,
                            haptic = HapticFeedbackType.TextHandleMove,
                            isDarkSurface = glass.dark,
                            contentDescription = "关闭",
                        )
                        .vitroFingerSpotlight(
                            shape = CircleShape,
                            accentColor = palette.accentText,
                            isDarkSurface = glass.dark,
                            maxRadiusDp = 36.dp,
                            intensity = 0.95f,
                        )
                        .clip(CircleShape)
                        .background(headerOrbFill),
                ) {
                    Icon(
                        imageVector = SquartorIcons.Close,
                        contentDescription = null,
                        tint = glass.text,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }

            // Expandable per-book scope banner (shown on Home; collapses cleanly when drilling into a subpage)
            ReaderSettingsBookOverrideBanner(
                hasBookOverride = hasBookOverride && !isSubpage,
                scopeBannerDismissed = optimisticDismissed,
                diffCount = diffCount,
                cleanTitle = cleanTitle,
                accentTint = accentTint,
                glass = glass,
                isInteractive = isInteractive,
                onDismissBanner = {
                    optimisticDismissed = true
                    latestOnUpdateBookOverride?.invoke { it.copy(scopeBannerDismissed = true) }
                },
                onResetBookOverride = onResetBookOverride?.let { reset ->
                    {
                        clearTransientTypographyState()
                        reset()
                    }
                },
                onPromoteBookOverrideToGlobal = onPromoteBookOverrideToGlobal?.let { promote ->
                    {
                        clearTransientTypographyState()
                        promote()
                    }
                },
            )

            Spacer(modifier = Modifier.height(8.dp))
        }

        // 2. Apple-Books style no-tab Home quick-controls + horizontal push/pop drill-down subpages
        val canScrollSettingsBody by remember { derivedStateOf { scrollState.maxValue > 0 } }
        val settingsScrollVeil = Modifier.scrollEdgeVeil(
            spec = ScrollEdgeTokens.Footnote,
            enableTop = scrollState.canScrollBackward && !isDraggingSlider,
            enableBottom = scrollState.canScrollForward && !isDraggingSlider,
            enabled = canScrollSettingsBody && !isDraggingSlider,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true)
                .padding(bottom = 12.dp)
                .then(settingsScrollVeil)
                .verticalScroll(
                    state = scrollState,
                    enabled = isInteractive && !isDraggingSlider && canScrollSettingsBody,
                    flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                )
                .padding(bottom = 2.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            AnimatedContent(
                targetState = activeRoute,
                transitionSpec = {
                    val isPush = targetState != ReaderSettingsRoute.Home && initialState == ReaderSettingsRoute.Home
                    val enterDur = 210
                    val exitDur = 135
                    if (isPush) {
                        (fadeIn(tween(enterDur, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(enterDur, easing = FastOutSlowInEasing)) { w ->
                                (w * 0.22f).roundToInt()
                            })
                            .togetherWith(
                                fadeOut(tween(exitDur, easing = FastOutSlowInEasing)) +
                                    slideOutHorizontally(tween(exitDur, easing = FastOutSlowInEasing)) { w ->
                                        -(w * 0.12f).roundToInt()
                                    },
                            )
                    } else {
                        (fadeIn(tween(enterDur, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(enterDur, easing = FastOutSlowInEasing)) { w ->
                                -(w * 0.16f).roundToInt()
                            })
                            .togetherWith(
                                fadeOut(tween(exitDur, easing = FastOutSlowInEasing)) +
                                    slideOutHorizontally(tween(exitDur, easing = FastOutSlowInEasing)) { w ->
                                        (w * 0.22f).roundToInt()
                                    },
                            )
                    }
                },
                label = "readerSettingsRouteSwitch",
                modifier = Modifier.fillMaxWidth(),
            ) { route ->
                when (route) {
                    ReaderSettingsRoute.Home -> ProvideSubpageGlassPreBlur(sheetBackdropBundle) {
                        CompositionLocalProvider(
                            LocalVitroPopoverHost provides sheetPopoverHost,
                            LocalVitroBackdrop provides if (useSheetPopoverBackdrop) sheetBackdropBundle.effectiveBackdrop else null,
                        ) {
                            ReaderSettingsHomePage(
                                isMangaMode = isMangaMode,
                                globalStyle = globalStyle,
                                effectiveStyle = effectiveStyle,
                                displayStyle = displayStyle,
                                importedFonts = importedFonts,
                                palette = palette,
                                themeSwatchColor = themeSwatchColor,
                                accentTint = accentTint,
                                glass = glass,
                                isInteractive = isInteractive,
                                activeDraggingControl = activeDraggingControl,
                                ghostOthersAlpha = ghostOthersAlpha,
                                onImportFontClick = onImportFontClick,
                                onNavigate = { target ->
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    activeRoute = target
                                },
                                updateOverridableStyle = { transform -> updateOverridableStyle(transform) },
                                updateTypographyDraft = { transform -> updateTypographyDraft(transform) },
                                setDraggingControl = { controlId, active -> setDraggingControl(controlId, active) },
                                updateGlobalOnlyStyle = { transform -> updateGlobalOnlyStyle(transform) },
                            )
                        }
                    }

                    ReaderSettingsRoute.Layout -> ReaderSettingsLayoutSubpage(
                        effectiveStyle = effectiveStyle,
                        displayStyle = displayStyle,
                        palette = palette,
                        accentTint = accentTint,
                        glass = glass,
                        isInteractive = isInteractive,
                        activeDraggingControl = activeDraggingControl,
                        ghostOthersAlpha = ghostOthersAlpha,
                        updateOverridableStyle = { transform -> updateOverridableStyle(transform) },
                        updateTypographyDraft = { transform -> updateTypographyDraft(transform) },
                        setDraggingControl = { controlId, active -> setDraggingControl(controlId, active) },
                    )

                    ReaderSettingsRoute.Prefs -> ProvideSubpageGlassPreBlur(sheetBackdropBundle) {
                        CompositionLocalProvider(
                            LocalVitroPopoverHost provides sheetPopoverHost,
                            LocalVitroBackdrop provides if (useSheetPopoverBackdrop) sheetBackdropBundle.effectiveBackdrop else null,
                        ) {
                            ReaderSettingsPrefsSubpage(
                                isMangaMode = isMangaMode,
                                globalStyle = globalStyle,
                                effectiveStyle = effectiveStyle,
                                palette = palette,
                                themeSwatchColor = themeSwatchColor,
                                accentTint = accentTint,
                                glass = glass,
                                isInteractive = isInteractive,
                                updateOverridableStyle = { transform -> updateOverridableStyle(transform) },
                                updateGlobalOnlyStyle = { transform -> updateGlobalOnlyStyle(transform) },
                            )
                        }
                    }
                }
            }
        }
        }

        ProvideSubpageGlassPreBlur(sheetBackdropBundle) {
            VitroPopoverOverlayHost(
                hostState = sheetPopoverHost,
                fallbackBackdrop = if (useSheetPopoverBackdrop) sheetBackdropBundle.effectiveBackdrop else null,
            )
        }
    }
}

@Composable
internal fun <T> ReaderLiquidSegmentedPill(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    palette: AppPalette,
    glass: ReaderGlassColors,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    com.squartor.reader.ui.glass.Ios27LiquidSegmentedPill(
        options = options,
        selected = selected,
        onSelect = onSelect,
        palette = palette,
        isDarkSurface = glass.dark,
        enabled = enabled,
        height = 36.dp,
        modifier = modifier,
    )
}
