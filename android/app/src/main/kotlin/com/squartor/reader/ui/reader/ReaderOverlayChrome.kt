package com.squartor.reader.ui.reader

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.resolveThemeReaderPalette
import com.squartor.reader.model.resolveWeightedProgressPosition
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberSafeGlassEffectState
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassEffectContainer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
internal fun BoxScope.ReaderOverlayChromeHost(
    book: BookEntry,
    style: ReadingStyle,
    palette: AppPalette,
    effectiveGlassPalette: AppPalette,
    glass: ReaderGlassColors,
    isPaperDark: Boolean,
    readerBackdrop: GlassBackdrop,
    readerRootCoordsHolder: Array<LayoutCoordinates?>,
    safeTop: Dp,
    dockBottomDp: Dp,
    maxWidth: Dp,
    maxHeight: Dp,
    chapterCount: Int,
    chapterPagesMap: Map<Int, List<ComposedPage>>,
    displayChapterIndex: Int,
    displayChapterTitle: String,
    currentPageIndex: Int,
    pageCount: Int,
    overallProgress: Double,
    overlayState: ReaderOverlayState,
    onOverlayStateChange: (ReaderOverlayState) -> Unit,
    isSideOverlayOpen: Boolean,
    bookmarkPulseSeq: Int,
    tocShowsBookmarks: Boolean,
    onTocShowsBookmarksChange: (Boolean) -> Unit,
    previousJumpPosition: Pair<Int, Int>?,
    onPreviousJumpPositionChange: (Pair<Int, Int>?) -> Unit,
    view: View,
    onBack: () -> Unit,
    onToggleCurrentPageBookmark: () -> Unit,
    onRequestExternalJump: (Int, Int) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onUpdateStyle: (ReadingStyle) -> Unit,
) {
        // 3. Transparent tap-to-dismiss catcher when TOC or Settings half-screen panel is open
        // (No dark/blur scrim over upper half so live reader page stays 100% sharp during typography adjustments)
        if (isSideOverlayOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        onOverlayStateChange(ReaderOverlayState.Chrome)
                    },
            )
        }

        // 4. Apple Books 27.2 Top Corner Glass Orbs (cutout-safe, unclipped expand room)
        AnimatedVisibility(
            visible = overlayState == ReaderOverlayState.Chrome,
            enter = slideInVertically(
                initialOffsetY = { -it * 2 },
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { -it * 2 },
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f),
            ) + fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            val hasBookmarkHere = book.bookmarks.any {
                it.chapterIndex == displayChapterIndex && it.page == currentPageIndex
            }
            var bookmarkScaleTarget by remember { mutableFloatStateOf(1f) }
            LaunchedEffect(bookmarkPulseSeq) {
                if (bookmarkPulseSeq > 0) {
                    bookmarkScaleTarget = 1.24f
                    delay(110L)
                    bookmarkScaleTarget = 1f
                }
            }
            val bookmarkScale by animateFloatAsState(
                targetValue = bookmarkScaleTarget,
                animationSpec = spring(dampingRatio = 0.52f, stiffness = 520f),
                label = "bookmarkPulse",
            )
            val closeInteraction = remember { MutableInteractionSource() }
            val closeGlassState = rememberSafeGlassEffectState(interactionSource = closeInteraction, active = true)
            val bookmarkInteraction = remember { MutableInteractionSource() }
            val bookmarkGlassState = rememberSafeGlassEffectState(interactionSource = bookmarkInteraction, active = true)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = safeTop)
                    .then(
                        if (!LocalPowerSaveMode.current) {
                            Modifier.glassEffectContainer(spacing = 0.dp)
                        } else {
                            Modifier
                        },
                    )
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    // Top-left: 44dp Glass Close (X) orb
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .ios27GlassSurface(
                                shape = CircleShape,
                                palette = effectiveGlassPalette,
                                style = style,
                                variant = Ios27GlassVariant.ReaderControl,
                                backdrop = readerBackdrop,
                                isInteractive = true,
                                state = closeGlassState,
                                interactionSource = closeInteraction,
                                showContrastBorder = false,
                                darkPaperOverride = isPaperDark,
                                showFingerHighlight = false,
                            )
                            .clickable(
                                interactionSource = closeInteraction,
                                indication = null,
                            ) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onBack()
                            },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "退出阅读",
                            tint = glass.text,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // Top-right: 44dp Standalone Bookmark glass orb (pulse only on inner icon so Vitro rect stays synced)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .ios27GlassSurface(
                                shape = CircleShape,
                                palette = effectiveGlassPalette,
                                style = style,
                                variant = Ios27GlassVariant.ReaderControl,
                                backdrop = readerBackdrop,
                                isInteractive = true,
                                state = bookmarkGlassState,
                                interactionSource = bookmarkInteraction,
                                showContrastBorder = false,
                                darkPaperOverride = isPaperDark,
                                showFingerHighlight = true,
                            )
                            .clickable(
                                interactionSource = bookmarkInteraction,
                                indication = null,
                            ) {
                                onToggleCurrentPageBookmark()
                            },
                    ) {
                        Icon(
                            imageVector = if (hasBookmarkHere) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (hasBookmarkHere) "移除书签" else "添加书签",
                            tint = if (hasBookmarkHere) effectiveGlassPalette.accentText else glass.text,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    scaleX = bookmarkScale
                                    scaleY = bookmarkScale
                                },
                        )
                    }
                }
            }
        }

        // 5-7. Reader Morphing Sheet State, Bottom Main-Dock-Matched Bar, and Live Scrubbing Preview
        var tocOrbBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
        var aaPillBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
        var tocTapOriginBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
        var aaTapOriginBoundsInRoot by remember { mutableStateOf<Rect?>(null) }

        var isScrubbingProgress by remember(book.id) { mutableStateOf(false) }
        var scrubFraction by remember(overallProgress) {
            mutableFloatStateOf(overallProgress.toFloat().coerceIn(0f, 1f))
        }

        fun resolveScrubTarget(fraction: Float): Pair<Int, Int> {
            val p = fraction.coerceIn(0f, 1f)
            if (chapterCount <= 1) {
                val targetP = (p * (pageCount - 1).coerceAtLeast(0)).roundToInt()
                return 0 to targetP
            }
            if (p >= 0.996f) {
                val lastCh = chapterCount - 1
                val lastKnown = chapterPagesMap[lastCh]
                return lastCh to ((lastKnown?.size?.minus(1))?.coerceAtLeast(0) ?: 99999)
            }
            val (chIdx, inChFrac) = resolveWeightedProgressPosition(
                fraction = p,
                chapters = book.chapters,
                chapterCountFallback = chapterCount,
            )
            val knownCount = when (chIdx) {
                displayChapterIndex -> pageCount
                else -> chapterPagesMap[chIdx]?.size
            }
            val pageIdx = if (knownCount != null && knownCount > 0) {
                (inChFrac * (knownCount - 1).coerceAtLeast(0)).roundToInt()
            } else {
                0
            }
            return chIdx to pageIdx
        }

        LaunchedEffect(previousJumpPosition) {
            if (previousJumpPosition != null) {
                delay(5_000L)
                onPreviousJumpPositionChange(null)
            }
        }

        val tocTargetOpen = overlayState == ReaderOverlayState.Toc
        val settingsTargetOpen = overlayState == ReaderOverlayState.Settings

        var lastSideOverlay by remember { mutableStateOf(ReaderOverlayState.Toc) }
        val activeFrontOverlay = if (isSideOverlayOpen) overlayState else lastSideOverlay
        SideEffect {
            if (isSideOverlayOpen && lastSideOverlay != overlayState) {
                lastSideOverlay = overlayState
            }
        }

        val tocExpandedState = remember { MutableTransitionState(false) }
        tocExpandedState.targetState = tocTargetOpen
        val tocMorph = rememberReaderSheetMorphValues(tocExpandedState, labelPrefix = "readerTocSheet")
        var tocSheetVisible by remember { mutableStateOf(tocTargetOpen) }
        if (tocTargetOpen && !tocSheetVisible) {
            tocSheetVisible = true
        }
        LaunchedEffect(tocTargetOpen, tocMorph.isSettledClosed) {
            if (!tocTargetOpen && tocMorph.isSettledClosed) {
                tocSheetVisible = false
            }
        }

        val settingsExpandedState = remember { MutableTransitionState(false) }
        settingsExpandedState.targetState = settingsTargetOpen
        val settingsMorph = rememberReaderSheetMorphValues(settingsExpandedState, labelPrefix = "readerSettingsSheet")
        var settingsSheetVisible by remember { mutableStateOf(settingsTargetOpen) }
        if (settingsTargetOpen && !settingsSheetVisible) {
            settingsSheetVisible = true
        }
        LaunchedEffect(settingsTargetOpen, settingsMorph.isSettledClosed) {
            if (!settingsTargetOpen && settingsMorph.isSettledClosed) {
                settingsSheetVisible = false
            }
        }

        val anySheetVisible = tocSheetVisible || settingsSheetVisible

        LaunchedEffect(tocSheetVisible) {
            if (!tocSheetVisible) {
                tocTapOriginBoundsInRoot = null
            }
        }

        LaunchedEffect(settingsSheetVisible) {
            if (!settingsSheetVisible) {
                aaTapOriginBoundsInRoot = null
            }
        }

        val tocInteraction = remember { MutableInteractionSource() }
        val tocPressed by tocInteraction.collectIsPressedAsState()
        var tocDragging by remember { mutableStateOf(false) }

        val aaInteraction = remember { MutableInteractionSource() }
        val aaPressed by aaInteraction.collectIsPressedAsState()
        var aaDragging by remember { mutableStateOf(false) }

        val dockVisible = overlayState != ReaderOverlayState.None || anySheetVisible
        LaunchedEffect(dockVisible) {
            if (!dockVisible) {
                tocDragging = false
                aaDragging = false
            }
        }

        val isDockLight = !isPaperDark
        val dockActiveTint = if (isDockLight) {
            effectiveGlassPalette.accentText
        } else {
            lerpColor(effectiveGlassPalette.primarySoft, Color.White, 0.20f)
        }
        val dockInactiveInk = if (isDockLight) Color(0xFF44424A) else Color(0xFFE6E8F2)
        val dockInactiveSubInk = dockInactiveInk.copy(alpha = 0.78f)

        val aaAccentEngaged = settingsTargetOpen || aaPressed || aaDragging ||
            (settingsSheetVisible && !settingsMorph.isSettledClosed && settingsMorph.collapseMetric > 0.06f)
        val aaLabelColor by animateColorAsState(
            targetValue = if (aaAccentEngaged) dockActiveTint else dockInactiveInk,
            animationSpec = tween(
                durationMillis = if (aaAccentEngaged) 100 else 420,
                easing = FastOutSlowInEasing,
            ),
            label = "readerAaLabelColor",
        )
        val aaSubLabelColor by animateColorAsState(
            targetValue = if (aaAccentEngaged) dockActiveTint else dockInactiveSubInk,
            animationSpec = tween(
                durationMillis = if (aaAccentEngaged) 100 else 420,
                easing = FastOutSlowInEasing,
            ),
            label = "readerAaSubLabelColor",
        )

        val tocAccentEngaged = tocTargetOpen || tocPressed || tocDragging ||
            (tocSheetVisible && !tocMorph.isSettledClosed && tocMorph.collapseMetric > 0.06f)
        val tocIconColor by animateColorAsState(
            targetValue = if (tocAccentEngaged) dockActiveTint else dockInactiveInk,
            animationSpec = tween(
                durationMillis = if (tocAccentEngaged) 100 else 420,
                easing = FastOutSlowInEasing,
            ),
            label = "readerTocIconColor",
        )

        val aaDockReveal = when {
            !settingsSheetVisible || settingsMorph.isSettledClosed -> 1f
            settingsTargetOpen -> 0f
            else -> {
                val raw = ((0.12f - settingsMorph.collapseMetric) / 0.10f).coerceIn(0f, 1f)
                raw * raw * (3f - 2f * raw)
            }
        }
        val tocDockReveal = when {
            !tocSheetVisible || tocMorph.isSettledClosed -> 1f
            tocTargetOpen -> 0f
            else -> {
                val raw = ((0.12f - tocMorph.collapseMetric) / 0.10f).coerceIn(0f, 1f)
                raw * raw * (3f - 2f * raw)
            }
        }
        val tocOrbIconReveal = if (tocDockReveal > 0.004f) 1f else 0f
        val hideTocOrbGlass = tocSheetVisible && !tocMorph.isSettledClosed &&
            (tocTargetOpen || tocMorph.collapseMetric > 0.12f)
        val dockInteractive = overlayState != ReaderOverlayState.None

        // 5. Bottom Main-Dock-matched control cluster (carries 14dp overflow room for unclipped glass orb interactions)
        AnimatedVisibility(
            visible = dockVisible,
            enter = slideInVertically(
                initialOffsetY = { it * 2 },
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { it * 2 },
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f),
            ) + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = (dockBottomDp - 14.dp).coerceAtLeast(0.dp)),
        ) {
            val activeFraction = if (isScrubbingProgress) scrubFraction else overallProgress.toFloat().coerceIn(0f, 1f)
            val (activePreviewCh, _) = if (isScrubbingProgress) {
                resolveScrubTarget(scrubFraction)
            } else {
                displayChapterIndex to currentPageIndex
            }
            val activeChapterTitle = book.chapters.getOrNull(activePreviewCh)?.title ?: displayChapterTitle

            ReaderAppleBooks272DockBar(
                style = style,
                isPaperDark = isPaperDark,
                backdrop = readerBackdrop,
                effectiveGlassPalette = effectiveGlassPalette,
                glass = glass,
                chapterTitle = activeChapterTitle,
                progress = activeFraction,
                dockInteractive = dockInteractive,
                tocTargetOpen = tocTargetOpen,
                settingsTargetOpen = settingsTargetOpen,
                hideTocOrbGlass = hideTocOrbGlass,
                tocDockReveal = tocDockReveal,
                tocOrbIconReveal = tocOrbIconReveal,
                aaDockReveal = aaDockReveal,
                aaAccentEngaged = aaAccentEngaged,
                tocIconColor = tocIconColor,
                aaLabelColor = aaLabelColor,
                aaSubLabelColor = aaSubLabelColor,
                tocInteraction = tocInteraction,
                tocPressed = tocPressed,
                tocDragging = tocDragging,
                onTocDraggingChanged = { tocDragging = it },
                aaInteraction = aaInteraction,
                aaPressed = aaPressed,
                aaDragging = aaDragging,
                onAaDraggingChanged = { aaDragging = it },
                onTocOrbBoundsChanged = { tocOrbBoundsInRoot = it },
                onAaPillBoundsChanged = { aaPillBoundsInRoot = it },
                onTapToc = { tapOrigin ->
                    if (!dockInteractive) return@ReaderAppleBooks272DockBar
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    if (overlayState == ReaderOverlayState.Toc) {
                        onOverlayStateChange(ReaderOverlayState.Chrome)
                    } else {
                        tocTapOriginBoundsInRoot = tapOrigin ?: tocOrbBoundsInRoot
                        onOverlayStateChange(ReaderOverlayState.Toc)
                    }
                },
                onScrubStart = {
                    if (dockInteractive) {
                        isScrubbingProgress = true
                    }
                },
                onScrubChange = { nextFraction ->
                    if (dockInteractive) {
                        scrubFraction = nextFraction.coerceIn(0f, 1f)
                    }
                },
                onScrubEnd = {
                    val (targetCh, targetPg) = resolveScrubTarget(scrubFraction)
                    isScrubbingProgress = false
                    if (targetCh != displayChapterIndex) {
                        onPreviousJumpPositionChange(displayChapterIndex to currentPageIndex)
                    }
                    if (targetCh != displayChapterIndex || targetPg != currentPageIndex) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onRequestExternalJump(targetCh, targetPg)
                    }
                },
                onTapSettings = { tapOrigin ->
                    if (!dockInteractive) return@ReaderAppleBooks272DockBar
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    if (overlayState == ReaderOverlayState.Settings) {
                        onOverlayStateChange(ReaderOverlayState.Chrome)
                    } else {
                        aaTapOriginBoundsInRoot = tapOrigin ?: aaPillBoundsInRoot
                        onOverlayStateChange(ReaderOverlayState.Settings)
                    }
                },
            )
        }

        // 6. Dual independent concurrent Liquid Glass morph sheets (TOC & Settings expand/collapse strictly
        // from/to their own Dock anchors; direct cross-switch layers incoming panel above outgoing shrinking panel)
        if (anySheetVisible) {
            val themeSwatchColor = remember(palette) { resolveThemeReaderPalette(palette).background }
            val sheetBaseTint = remember(isPaperDark, style.glassBlurLevel) {
                val blur = style.glassBlurLevel.coerceIn(0f, 1f)
                val baseA = if (isPaperDark) 0.02f + blur * 0.44f else 0.12f + blur * 0.56f
                if (isPaperDark) {
                    Color(0xFF23252E).copy(alpha = (baseA + 0.22f).coerceIn(0.30f, 0.68f))
                } else {
                    Color(0xFFF8F9FC).copy(alpha = (baseA + 0.30f).coerceIn(0.45f, 0.86f))
                }
            }
            val dockOrbChromeTint = remember(isPaperDark, style.glassBlurLevel) {
                val blur = style.glassBlurLevel.coerceIn(0f, 1f)
                if (!isPaperDark) {
                    Color(0xFFECEDF3).copy(alpha = (0.64f + blur * 0.28f).coerceIn(0.62f, 0.94f))
                } else {
                    val baseA = 0.02f + blur * 0.44f
                    Color(0xFF2B2D38).copy(alpha = baseA.coerceIn(0.02f, 0.54f))
                }
            }
            val tocZIndex = if (activeFrontOverlay == ReaderOverlayState.Toc) 1f else 0f
            val settingsZIndex = if (activeFrontOverlay == ReaderOverlayState.Settings) 1f else 0f
            val hostMaxWidth = maxWidth
            val hostMaxHeight = maxHeight

            Box(modifier = Modifier.fillMaxSize()) {
                if (tocSheetVisible) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(tocZIndex),
                    ) {
                        ReaderMorphingSheetHost(
                            isSettingsPanel = false,
                            targetOpen = tocTargetOpen,
                            morph = tocMorph,
                            restingOriginBoundsInRoot = tocOrbBoundsInRoot,
                            tapOriginBoundsInRoot = tocTapOriginBoundsInRoot,
                            rootCoordsHolder = readerRootCoordsHolder,
                            maxWidth = hostMaxWidth,
                            maxHeight = hostMaxHeight,
                            safeTop = safeTop,
                            dockBottomDp = dockBottomDp,
                            style = style,
                            isPaperDark = isPaperDark,
                            readerBackdrop = readerBackdrop,
                            effectiveGlassPalette = effectiveGlassPalette,
                            sheetBaseTint = sheetBaseTint,
                            dockOrbChromeTint = dockOrbChromeTint,
                            originIconColor = tocIconColor,
                            originSubLabelColor = tocIconColor,
                        ) {
                            ReaderTocFloatingPanel(
                                book = book,
                                currentChapterIndex = displayChapterIndex,
                                showBookmarks = tocShowsBookmarks,
                                isInteractive = tocTargetOpen,
                                onToggleBookmarks = {
                                    if (tocTargetOpen) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onTocShowsBookmarksChange(it)
                                    }
                                },
                                palette = effectiveGlassPalette,
                                glass = glass,
                                onClosePanel = {
                                    if (tocTargetOpen) {
                                        onOverlayStateChange(ReaderOverlayState.Chrome)
                                    }
                                },
                                onSelectChapter = { idx ->
                                    if (tocTargetOpen) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onRequestExternalJump(idx, 0)
                                        onOverlayStateChange(ReaderOverlayState.None)
                                    }
                                },
                                onSelectBookmark = { bm ->
                                    if (tocTargetOpen) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onRequestExternalJump(bm.chapterIndex, bm.page)
                                        onOverlayStateChange(ReaderOverlayState.None)
                                    }
                                },
                                onRemoveBookmark = { bmId ->
                                    if (tocTargetOpen) {
                                        onRemoveBookmark(bmId)
                                    }
                                },
                            )
                        }
                    }
                }

                if (settingsSheetVisible) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(settingsZIndex),
                    ) {
                        ReaderMorphingSheetHost(
                            isSettingsPanel = true,
                            targetOpen = settingsTargetOpen,
                            morph = settingsMorph,
                            restingOriginBoundsInRoot = aaPillBoundsInRoot,
                            tapOriginBoundsInRoot = aaTapOriginBoundsInRoot,
                            rootCoordsHolder = readerRootCoordsHolder,
                            maxWidth = hostMaxWidth,
                            maxHeight = hostMaxHeight,
                            safeTop = safeTop,
                            dockBottomDp = dockBottomDp,
                            style = style,
                            isPaperDark = isPaperDark,
                            readerBackdrop = readerBackdrop,
                            effectiveGlassPalette = effectiveGlassPalette,
                            sheetBaseTint = sheetBaseTint,
                            dockOrbChromeTint = dockOrbChromeTint,
                            originIconColor = aaLabelColor,
                            originSubLabelColor = aaSubLabelColor,
                        ) {
                            ReaderSettingsFloatingPanel(
                                style = style,
                                palette = effectiveGlassPalette,
                                themeSwatchColor = themeSwatchColor,
                                glass = glass,
                                isInteractive = settingsTargetOpen,
                                onClosePanel = {
                                    if (settingsTargetOpen) {
                                        onOverlayStateChange(ReaderOverlayState.Chrome)
                                    }
                                },
                                onUpdateStyle = { nextStyle ->
                                    if (settingsTargetOpen) {
                                        onUpdateStyle(nextStyle)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        // 7. Live scrub target preview or cross-chapter jump confirmation/undo pill (rendered above Sheet & Dock)
        val previewTarget = if (isScrubbingProgress) resolveScrubTarget(scrubFraction) else null
        AnimatedVisibility(
            visible = overlayState != ReaderOverlayState.None && (isScrubbingProgress || (previousJumpPosition != null && !isSideOverlayOpen)),
            enter = fadeIn(tween(150)) + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut(tween(130)) + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 18.dp)
                .padding(bottom = dockBottomDp + 74.dp),
        ) {
            val previewShape = RoundedCornerShape(20.dp)
            if (previewTarget != null) {
                val (targetCh, targetPg) = previewTarget
                val targetChTitle = book.chapters.getOrNull(targetCh)?.title ?: "第 ${targetCh + 1} 章"
                val pct = (scrubFraction * 100f).roundToInt().coerceIn(0, 100)
                val targetTotalPages = if (targetCh == displayChapterIndex) pageCount else chapterPagesMap[targetCh]?.size
                CompositionLocalProvider(LocalVitroBackdrop provides null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .ios27GlassSurface(
                                shape = previewShape,
                                palette = effectiveGlassPalette,
                                style = style,
                                variant = Ios27GlassVariant.ReaderControl,
                                backdrop = readerBackdrop,
                                showContrastBorder = false,
                                darkPaperOverride = isPaperDark,
                                showFingerHighlight = false,
                            )
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = "第 ${targetCh + 1}/$chapterCount 章 · $targetChTitle",
                            color = glass.text,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 200.dp),
                        )
                        Text(
                            text = if (targetTotalPages != null && targetTotalPages > 0) {
                                "${targetPg + 1}/$targetTotalPages 页 ($pct%)"
                            } else {
                                "$pct%"
                            },
                            color = effectiveGlassPalette.accentText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            } else {
                previousJumpPosition?.let { (prevCh, prevPg) ->
                    val prevTitle = book.chapters.getOrNull(prevCh)?.title ?: "第 ${prevCh + 1} 章"
                    CompositionLocalProvider(LocalVitroBackdrop provides null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .ios27GlassSurface(
                                    shape = previewShape,
                                    palette = effectiveGlassPalette,
                                    style = style,
                                    variant = Ios27GlassVariant.ReaderControl,
                                    backdrop = readerBackdrop,
                                    isInteractive = true,
                                    showContrastBorder = false,
                                    darkPaperOverride = isPaperDark,
                                    showFingerHighlight = false,
                                )
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onPreviousJumpPositionChange(null)
                                    onRequestExternalJump(prevCh, prevPg)
                                }
                                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "回到原位置",
                                tint = effectiveGlassPalette.accentText,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "回到第 ${prevCh + 1} 章 · $prevTitle",
                                color = glass.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 200.dp),
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable { onPreviousJumpPositionChange(null) },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "收起提示",
                                    tint = glass.muted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
}

@Composable
internal fun ReaderPaperFooter(
    clockText: String,
    isPaperDark: Boolean,
    currentPage: Int,
    pageCount: Int,
    currentChapter: Int,
    chapterCount: Int,
    isBookmarked: Boolean,
    readerPaper: ReaderPalette,
    accentColor: Color,
    horizontalPadding: Dp,
    bottomPadding: Dp,
    topFadePadding: Dp,
    scrollFadeBrush: Brush?,
    modifier: Modifier = Modifier,
) {
    val inkColor = readerPaper.muted.copy(alpha = if (isPaperDark) 0.54f else 0.50f)
    val labelStyle = remember(inkColor) {
        TextStyle(
            color = inkColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.25.sp,
            fontFeatureSettings = "tnum",
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .then(if (scrollFadeBrush != null) Modifier.background(scrollFadeBrush) else Modifier)
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = topFadePadding,
                bottom = bottomPadding,
            ),
    ) {
        Icon(
            imageVector = if (isPaperDark) Icons.Rounded.DarkMode else Icons.Rounded.WbSunny,
            contentDescription = null,
            tint = inkColor.copy(alpha = (inkColor.alpha * 0.85f).coerceIn(0f, 1f)),
            modifier = Modifier.size(10.5.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = clockText,
            style = labelStyle,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.weight(1f))
        if (isBookmarked) {
            Icon(
                imageVector = Icons.Rounded.Bookmark,
                contentDescription = null,
                tint = accentColor.copy(alpha = 0.82f),
                modifier = Modifier.size(11.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = "第 $currentChapter/$chapterCount 章  ·  $currentPage/$pageCount",
            style = labelStyle.copy(
                fontWeight = FontWeight.Normal,
                color = if (isBookmarked) accentColor.copy(alpha = 0.84f) else inkColor,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}


internal fun dockRubberBand(offset: Float, limit: Float): Float {
    if (limit <= 0f) return 0f
    return (offset * limit) / (abs(offset) + limit)
}

private class ReaderSheetPanelGeometry {
    var startW by mutableFloatStateOf(0f)
    var startH by mutableFloatStateOf(0f)
    var endW by mutableFloatStateOf(0f)
    var endH by mutableFloatStateOf(0f)
    var curW by mutableFloatStateOf(0f)
    var curH by mutableFloatStateOf(0f)
    var curCornerPx by mutableFloatStateOf(0f)
}

private data class ReaderSheetMorphValues(
    val rawWidthT: Float,
    val rawHeightT: Float,
    val centerT: Float,
    val boundsT: Float,
    val collapseMetric: Float,
    val isSettledClosed: Boolean,
)

@Composable
private fun rememberReaderSheetMorphValues(
    expandedState: MutableTransitionState<Boolean>,
    labelPrefix: String,
): ReaderSheetMorphValues {
    val transition = rememberTransition(expandedState, label = labelPrefix)
    val rawWidthT by transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.75f, stiffness = 360f, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = 0.84f, stiffness = 720f, visibilityThreshold = 0.001f)
            }
        },
        label = "${labelPrefix}WidthT",
    ) { expanded -> if (expanded) 1f else 0f }

    val rawHeightT by transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.78f, stiffness = 275f, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = 0.84f, stiffness = 700f, visibilityThreshold = 0.001f)
            }
        },
        label = "${labelPrefix}HeightT",
    ) { expanded -> if (expanded) 1f else 0f }

    val centerT by transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.76f, stiffness = 620f, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = 0.84f, stiffness = 760f, visibilityThreshold = 0.001f)
            }
        },
        label = "${labelPrefix}CenterT",
    ) { expanded -> if (expanded) 1f else 0f }

    val boundsT = ((rawWidthT.coerceIn(0f, 1f) + rawHeightT.coerceIn(0f, 1f)) * 0.5f).coerceIn(0f, 1f)
    val collapseMetric = maxOf(boundsT, centerT.coerceIn(0f, 1f))
    val isSettledClosed = !expandedState.targetState &&
        !transition.targetState &&
        !transition.currentState &&
        !transition.isRunning &&
        collapseMetric <= 0.004f
    return ReaderSheetMorphValues(
        rawWidthT = rawWidthT,
        rawHeightT = rawHeightT,
        centerT = centerT,
        boundsT = boundsT,
        collapseMetric = collapseMetric,
        isSettledClosed = isSettledClosed,
    )
}

@Composable
private fun ReaderMorphingSheetHost(
    isSettingsPanel: Boolean,
    targetOpen: Boolean,
    morph: ReaderSheetMorphValues,
    restingOriginBoundsInRoot: Rect?,
    tapOriginBoundsInRoot: Rect?,
    rootCoordsHolder: Array<LayoutCoordinates?>,
    maxWidth: Dp,
    maxHeight: Dp,
    safeTop: Dp,
    dockBottomDp: Dp,
    style: ReadingStyle,
    isPaperDark: Boolean,
    readerBackdrop: io.github.itshedimisawi.vitro.GlassBackdrop,
    effectiveGlassPalette: AppPalette,
    sheetBaseTint: Color,
    dockOrbChromeTint: Color,
    originIconColor: Color,
    originSubLabelColor: Color,
    panelContent: @Composable () -> Unit,
) {
    val sheetPanelHeightDp = (maxHeight * 0.52f)
        .coerceIn(320.dp, 488.dp)
        .coerceAtMost((maxHeight - safeTop - dockBottomDp - 120.dp).coerceAtLeast(280.dp))
    val sheetWidthDp = minOf(352.dp, (maxWidth - 24.dp).coerceAtLeast(260.dp))
    val composeDensity = LocalDensity.current
    val sheetGeom = remember { ReaderSheetPanelGeometry() }
    val morphCornerSize = remember(sheetGeom) {
        object : CornerSize {
            override fun toPx(shapeSize: Size, density: Density): Float {
                val maxRadius = (minOf(shapeSize.width, shapeSize.height) * 0.5f).coerceAtLeast(0f)
                return sheetGeom.curCornerPx.coerceIn(0f, maxRadius)
            }
        }
    }
    val morphSheetShape = remember(morphCornerSize) {
        RoundedCornerShape(morphCornerSize)
    }
    val boundsT = morph.boundsT
    val collapseMetric = morph.collapseMetric
    val contentAlpha = if (targetOpen) {
        ((boundsT - 0.08f) / 0.30f).coerceIn(0f, 1f)
    } else {
        ((boundsT - 0.42f) / 0.34f).coerceIn(0f, 1f)
    }
    val anchorIconAlpha = if (targetOpen) {
        (1f - ((boundsT - 0.05f).coerceAtLeast(0f) / 0.19f)).coerceIn(0f, 1f)
    } else {
        // Strictly fades out 0.24f -> 0.13f BEFORE resting Dock glyph/orb reveals (0.12f -> 0.02f)
        val fadeIn = (1f - ((boundsT - 0.28f).coerceAtLeast(0f) / 0.14f)).coerceIn(0f, 1f)
        val fadeOutRaw = ((collapseMetric - 0.13f) / 0.11f).coerceIn(0f, 1f)
        val fadeOut = fadeOutRaw * fadeOutRaw * (3f - 2f * fadeOutRaw)
        fadeIn * fadeOut
    }
    val collapseFadeAlpha = if (targetOpen) {
        1f
    } else {
        val dockTakeoverRaw = ((0.12f - collapseMetric) / 0.10f).coerceIn(0f, 1f)
        val dockTakeover = dockTakeoverRaw * dockTakeoverRaw * (3f - 2f * dockTakeoverRaw)
        (1f - dockTakeover).coerceIn(0f, 1f)
    }
    val dockTintBlend = (1f - (boundsT / 0.35f)).coerceIn(0f, 1f)
    val morphTintOverride = lerpColor(sheetBaseTint, dockOrbChromeTint, dockTintBlend)
    val sheetConsumeInteraction = remember { MutableInteractionSource() }

    Layout(
        content = {
            // [0] Live Vitro glass background node — never scaled/translated via graphicsLayer;
            // permanent graphicsLayer alpha & clickable(enabled = targetOpen) prevent ModifierNodeChain churn on dismiss
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        alpha = collapseFadeAlpha
                    }
                    .shadow(
                        elevation = (16f * boundsT * collapseFadeAlpha).dp,
                        shape = morphSheetShape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = if (isPaperDark) 0.42f else 0.14f),
                        spotColor = Color.Black.copy(alpha = if (isPaperDark) 0.42f else 0.14f),
                    )
                    .ios27GlassSurface(
                        shape = morphSheetShape,
                        palette = effectiveGlassPalette,
                        style = style,
                        variant = Ios27GlassVariant.ReaderSheet,
                        backdrop = readerBackdrop,
                        tintOverride = morphTintOverride,
                        showContrastBorder = false,
                        darkPaperOverride = isPaperDark,
                        isHidden = false,
                        showFingerHighlight = false,
                    )
                    .clickable(
                        enabled = targetOpen,
                        interactionSource = sheetConsumeInteraction,
                        indication = null,
                    ) {},
            )

            // [1] Sheet content scaled uniformly inside the morphing glass bubble (no header/exit unclip pop)
            Box(
                modifier = Modifier
                    .drawWithContent {
                        val targetW = sheetGeom.endW.coerceAtLeast(1f)
                        val targetH = sheetGeom.endH.coerceAtLeast(1f)
                        val fitScale = minOf(sheetGeom.curW / targetW, sheetGeom.curH / targetH)
                            .coerceIn(0.16f, 1.0f)
                        val insetPx = 1.dp.toPx()
                        val effW = (minOf(sheetGeom.curW, targetW * fitScale) - insetPx * 2f).coerceAtLeast(1f)
                        val effH = (minOf(sheetGeom.curH, targetH * fitScale) - insetPx * 2f).coerceAtLeast(1f)
                        val effCorner = (sheetGeom.curCornerPx - insetPx).coerceAtLeast(0f)
                        clipPath(
                            Path().apply {
                                val left = (size.width - effW) * 0.5f
                                val top = (size.height - effH) * 0.5f
                                addRoundRect(
                                    RoundRect(
                                        left = left,
                                        top = top,
                                        right = left + effW,
                                        bottom = top + effH,
                                        cornerRadius = CornerRadius(effCorner, effCorner),
                                    ),
                                )
                            },
                        ) {
                            this@drawWithContent.drawContent()
                        }
                    }
                    .graphicsLayer {
                        val targetW = sheetGeom.endW.coerceAtLeast(1f)
                        val targetH = sheetGeom.endH.coerceAtLeast(1f)
                        val fitScale = minOf(sheetGeom.curW / targetW, sheetGeom.curH / targetH)
                            .coerceIn(0.16f, 1.0f)
                        alpha = contentAlpha
                        scaleX = fitScale
                        scaleY = fitScale
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        shape = RoundedCornerShape(28.dp)
                        clip = true
                    },
            ) {
                CompositionLocalProvider(LocalVitroBackdrop provides null) {
                    panelContent()
                }
            }

            // [2] Origin glyph transitioning seamlessly out of / back into the orb or Aa pill, color-synced with Dock
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = anchorIconAlpha
                    val glyphScale = if (targetOpen) {
                        1f + 0.12f * (1f - anchorIconAlpha)
                    } else {
                        0.92f + 0.08f * anchorIconAlpha
                    }
                    scaleX = glyphScale
                    scaleY = glyphScale
                },
            ) {
                if (isSettingsPanel) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "Aa",
                            color = originIconColor,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.4).sp,
                            maxLines = 1,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = "字体",
                            color = originSubLabelColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = null,
                        tint = originIconColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val layoutW = constraints.maxWidth.coerceAtLeast(1)
        val layoutH = constraints.maxHeight.coerceAtLeast(1)
        val rootTopLeft = rootCoordsHolder[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero

        val endW = with(composeDensity) { sheetWidthDp.toPx() }.coerceAtMost(layoutW - 16f).coerceAtLeast(1f)
        val endH = with(composeDensity) { sheetPanelHeightDp.toPx() }.coerceAtMost(layoutH - 32f).coerceAtLeast(1f)
        val endLeft = (layoutW - endW) * 0.5f
        val endBottom = (layoutH - with(composeDensity) { (dockBottomDp + 74.dp).toPx() })
            .coerceAtLeast(endH + 16f)
        val endTop = (endBottom - endH).coerceAtLeast(12f)
        val endCenterX = endLeft + endW * 0.5f
        val endCenterY = endTop + endH * 0.5f

        val rawOrigin = if (!targetOpen) {
            restingOriginBoundsInRoot ?: tapOriginBoundsInRoot
        } else {
            tapOriginBoundsInRoot ?: restingOriginBoundsInRoot
        }
        val orbFallbackPx = with(composeDensity) { 58.dp.toPx() }
        val startW = rawOrigin?.width?.coerceAtLeast(24f) ?: orbFallbackPx
        val startH = rawOrigin?.height?.coerceAtLeast(24f) ?: orbFallbackPx
        val startCenterX = if (rawOrigin != null) {
            rawOrigin.center.x - rootTopLeft.x
        } else if (isSettingsPanel) {
            endLeft + orbFallbackPx * 1.9f
        } else {
            endLeft + orbFallbackPx * 0.5f
        }
        val startCenterY = if (rawOrigin != null) {
            rawOrigin.center.y - rootTopLeft.y
        } else {
            layoutH - with(composeDensity) { dockBottomDp.toPx() } - with(composeDensity) { 31.dp.toPx() }
        }

        val curW = (startW + (endW - startW) * morph.rawWidthT).coerceAtLeast(16f)
        val curH = (startH + (endH - startH) * morph.rawHeightT).coerceAtLeast(16f)
        val centerX = startCenterX + (endCenterX - startCenterX) * morph.centerT
        val centerY = startCenterY + (endCenterY - startCenterY) * morph.centerT

        val startCornerPx = minOf(startW, startH) * 0.5f
        val endCornerPx = with(composeDensity) { 28.dp.toPx() }
        val curCornerPx = startCornerPx + (endCornerPx - startCornerPx) * boundsT

        sheetGeom.startW = startW
        sheetGeom.startH = startH
        sheetGeom.endW = endW
        sheetGeom.endH = endH
        sheetGeom.curW = curW
        sheetGeom.curH = curH
        sheetGeom.curCornerPx = curCornerPx

        val glassPlaceable = measurables[0].measure(
            Constraints.fixed(curW.roundToInt().coerceAtLeast(1), curH.roundToInt().coerceAtLeast(1)),
        )
        val contentPlaceable = measurables[1].measure(
            Constraints.fixed(endW.roundToInt().coerceAtLeast(1), endH.roundToInt().coerceAtLeast(1)),
        )
        val iconPlaceable = measurables.getOrNull(2)?.measure(
            Constraints.fixed(startW.roundToInt().coerceAtLeast(1), startH.roundToInt().coerceAtLeast(1)),
        )

        layout(layoutW, layoutH) {
            val glassX = (centerX - curW * 0.5f).roundToInt()
            val glassY = (centerY - curH * 0.5f).roundToInt()
            glassPlaceable.placeRelative(glassX, glassY)

            val contentX = (centerX - endW * 0.5f).roundToInt()
            val contentY = (centerY - endH * 0.5f).roundToInt()
            contentPlaceable.placeRelative(contentX, contentY)

            iconPlaceable?.let {
                val iconX = (centerX - startW * 0.5f).roundToInt()
                val iconY = (centerY - startH * 0.5f).roundToInt()
                it.placeRelative(iconX, iconY)
            }
        }
    }
}
