package com.squartor.reader.ui.reader

import android.view.HapticFeedbackConstants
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.scrollEdgeVeil
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import kotlin.math.abs
import kotlin.math.roundToInt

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
    val powerSave = LocalPowerSaveMode.current
    val isMangaMode = LocalReaderMangaMode.current
    var selectedSection by rememberSaveable { mutableIntStateOf(0) }
    val scrollState = rememberScrollState()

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
        if (!isInteractive && (activeDraggingControl != null || activeTypographyDraft != null || pendingCommittedStyle != null)) {
            clearTransientTypographyState()
        }
    }
    LaunchedEffect(selectedSection) {
        if (activeDraggingControl != null || activeTypographyDraft != null) {
            activeDraggingControl = null
            activeTypographyDraft = null
            latestOnSliderDraggingChanged(false)
            latestOnTypographyDragDraftChanged(null)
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

    val accentTint = if (glass.dark) {
        lerpColor(palette.primarySoft, Color.White, 0.18f)
    } else {
        palette.accentText
    }

    val scrollFadeMaskModifier = Modifier.scrollEdgeVeil(
        spec = ScrollEdgeTokens.SheetBottom,
        enableTop = !isDraggingSlider && scrollState.canScrollBackward,
        enableBottom = !isDraggingSlider && scrollState.canScrollForward,
        enabled = !isDraggingSlider && (scrollState.canScrollBackward || scrollState.canScrollForward),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(28.dp))
            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
    ) {
        // 1. Compact Pinned Header: 「阅读版式」 + 「独立版式」 toggle + borderless close orb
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
                Text(
                    text = "阅读版式",
                    color = glass.text,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f),
                )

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
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                val closeFill = if (glass.dark) {
                    Color.White.copy(alpha = 0.09f)
                } else {
                    Color.Black.copy(alpha = 0.06f)
                }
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
                        .background(closeFill),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = glass.text,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }

            // Expandable per-book scope banner (borderless frosted card, smooth spring height + dismissible ×)
            ReaderSettingsBookOverrideBanner(
                hasBookOverride = hasBookOverride,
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

            Spacer(modifier = Modifier.height(6.dp))

            // Liquid droplet segmented control: 字体(或漫画) | 版式 | 翻页
            ReaderLiquidSegmentedPill(
                options = listOf(
                    0 to if (isMangaMode) "漫画" else "字体",
                    1 to "版式",
                    2 to "翻页",
                ),
                selected = selectedSection,
                onSelect = { targetSection ->
                    if (selectedSection != targetSection) {
                        selectedSection = targetSection
                    }
                },
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(8.dp))
        }

        // 2. Three clean split-view tabs (~355dp panel leaves top ~56-58% live reading text unobstructed for zero-click preview)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true)
                .then(scrollFadeMaskModifier)
                .verticalScroll(scrollState, enabled = isInteractive && !isDraggingSlider),
            contentAlignment = Alignment.TopCenter,
        ) {
            AnimatedContent(
                targetState = selectedSection,
                transitionSpec = {
                    val forward = targetState > initialState
                    val slideDur = if (powerSave) 90 else 180
                    (fadeIn(tween(slideDur, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(tween(slideDur, easing = FastOutSlowInEasing)) { w ->
                            if (forward) (w * 0.08f).roundToInt() else -(w * 0.08f).roundToInt()
                        })
                        .togetherWith(
                            fadeOut(tween(110, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(tween(110, easing = FastOutSlowInEasing)) { w ->
                                    if (forward) -(w * 0.08f).roundToInt() else (w * 0.08f).roundToInt()
                                },
                        )
                },
                label = "readerSettingsSectionSwitch",
                modifier = Modifier.fillMaxWidth(),
            ) { section ->
                when (section) {
                    // ======================== TAB 0: 字体 / 漫画 ========================
                    0 -> ReaderSettingsFontAndMangaTab(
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
                        updateOverridableStyle = { transform -> updateOverridableStyle(transform) },
                        updateTypographyDraft = { transform -> updateTypographyDraft(transform) },
                        setDraggingControl = { controlId, active -> setDraggingControl(controlId, active) },
                        updateGlobalOnlyStyle = { transform -> updateGlobalOnlyStyle(transform) },
                    )

                    // ======================== TAB 1: 版式 ========================
                    1 -> ReaderSettingsLayoutTab(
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

                    // ======================== TAB 2: 翻页 ========================
                    else -> ReaderSettingsFlowTab(
                        isMangaMode = isMangaMode,
                        powerSave = powerSave,
                        globalStyle = globalStyle,
                        effectiveStyle = effectiveStyle,
                        palette = palette,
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
