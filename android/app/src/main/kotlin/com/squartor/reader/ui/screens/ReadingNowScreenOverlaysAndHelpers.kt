package com.squartor.reader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable as FloatAnimatable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.model.LightWaterfallTransitionStyle
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.DualFaceFlipCacheController
import com.squartor.reader.ui.glass.DualFaceFlipCoordContext
import com.squartor.reader.ui.glass.DualFaceFlipVisuals
import com.squartor.reader.ui.glass.LocalDualFaceFlipCoordContext
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.applyDualFace3DFlipFlatClip
import com.squartor.reader.ui.glass.applyDualFace3DFlipTransform
import com.squartor.reader.ui.glass.computeLightColorWashPalette
import com.squartor.reader.ui.glass.drawDualFaceFlipBottomGlow
import com.squartor.reader.ui.glass.drawDualFaceFlipCachedFace
import com.squartor.reader.ui.glass.drawDualFaceFlipThickSpecularLighting
import com.squartor.reader.ui.glass.drawDualFaceFlipTopSkylight
import com.squartor.reader.ui.glass.dualFace3DFlipAnimationSpec
import com.squartor.reader.ui.glass.dualFaceFlipParkWhenHidden
import com.squartor.reader.ui.glass.washLegibleTextShadow
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs

internal const val READING_NOW_FILTER_BADGE_LABEL = "背景滤镜"

@Composable
internal fun ReadingNowStylePopoverMenu(
    showStyleSheet: Boolean,
    onDismissStyleSheet: () -> Unit,
    isLightTheme: Boolean,
    surfaceMaterial: SurfaceMaterialMode,
    powerSave: Boolean,
    rootVitroBackdrop: GlassBackdrop?,
    effectiveHomeBackdrop: GlassBackdrop?,
    readingStyle: ReadingStyle,
    palette: AppPalette,
    leftAnchorBounds: Rect?,
    onSelectWaterfallFilter: (Boolean, LightWaterfallFilter) -> Unit,
    onSelectWaterfallTransitionStyle: (Boolean, LightWaterfallTransitionStyle) -> Unit,
    leftSheetRawPresentingState: MutableState<Boolean>,
    leftSheetRawOrbVisState: MutableFloatState,
    leftSheetCommittedPresenting: Boolean,
    onLeftSheetCommittedPresentingChanged: (Boolean) -> Unit,
    leftSheetCommittedOrbVisState: MutableFloatState,
) {
    // Layer 6: Root-level iOS 27 VitroGlassPopoverMenu list (matching Shelf top-right drill-in menus 1:1)
    val useWashPopoverInk = isLightTheme && surfaceMaterial.usesRealtimeBackdrop && !powerSave
    val styleMenuBackdrop = if (!surfaceMaterial.usesRealtimeBackdrop || powerSave) {
        null
    } else {
        rootVitroBackdrop ?: effectiveHomeBackdrop
    }
    val styleHaptics = LocalHapticFeedback.current
    val activeFilter = readingStyle.activeWaterfallFilter(isLightTheme)
    val activeTransition = readingStyle.activeWaterfallTransitionStyle(isLightTheme)
    val styleMenuItems = remember(
        isLightTheme,
        activeFilter,
        activeTransition,
        styleHaptics,
        onSelectWaterfallFilter,
        onSelectWaterfallTransitionStyle,
    ) {
        listOf(
            VitroGlassPopoverItem(
                label = "瀑布流滤镜",
                icon = Icons.Rounded.FormatPaint,
                subItems = LightWaterfallFilter.entriesFor(isLightTheme).map { mode ->
                    VitroGlassPopoverItem(
                        label = mode.label,
                        selected = activeFilter == mode,
                        onClick = {
                            styleHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectWaterfallFilter(isLightTheme, mode)
                        },
                    )
                },
            ),
            VitroGlassPopoverItem(
                label = "过渡光幕",
                icon = Icons.Rounded.AutoAwesomeMotion,
                subItems = LightWaterfallTransitionStyle.entries.map { mode ->
                    VitroGlassPopoverItem(
                        label = mode.label,
                        selected = activeTransition == mode,
                        onClick = {
                            styleHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectWaterfallTransitionStyle(isLightTheme, mode)
                        },
                    )
                },
            ),
        )
    }
    val tab0Wash = remember(palette.primary) { computeLightColorWashPalette(palette.primary) }
    val styleMenuPalette = remember(palette, useWashPopoverInk, tab0Wash) {
        if (!useWashPopoverInk) {
            palette
        } else {
            // 1:1 unified with Tab 0 capsule & cards: luminous white ink + soft pastel theme accent
            palette.copy(
                primary = lerpColor(Color.White, palette.primary, 0.34f),
                text = tab0Wash.inkPrimary,
                muted = tab0Wash.inkSecondary,
            )
        }
    }
    val styleMenuTint = remember(useWashPopoverInk, tab0Wash, readingStyle.glassBlurLevel, activeFilter) {
        if (useWashPopoverInk) {
            tab0Wash.glassTintForBlur(readingStyle.glassBlurLevel, activeFilter)
        } else {
            Color.Unspecified
        }
    }
    val styleMenuTextShadow = remember(useWashPopoverInk, tab0Wash) {
        if (useWashPopoverInk) washLegibleTextShadow(tab0Wash, subtle = true) else null
    }
    val styleChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    VitroGlassPopoverMenu(
        visible = showStyleSheet,
        anchorBoundsInRoot = leftAnchorBounds,
        items = styleMenuItems,
        palette = styleMenuPalette,
        onDismiss = onDismissStyleSheet,
        backdrop = styleMenuBackdrop,
        width = 208.dp,
        anchorCornerDp = 22.dp,
        anchorIcon = null,
        anchorPortal = styleChromeHost?.leftForegroundPortal,
        tintOverride = styleMenuTint,
        saturationOverride = if (useWashPopoverInk) 1.03f else Float.NaN,
        textShadow = styleMenuTextShadow,
        onPresentingChanged = { presenting ->
            leftSheetRawPresentingState.value = presenting
            if (!presenting) {
                onLeftSheetCommittedPresentingChanged(false)
                leftSheetCommittedOrbVisState.floatValue = 1f
            }
        },
        onOrbVisibilityChanged = { vis ->
            leftSheetRawOrbVisState.floatValue = vis
            if (vis >= 0.99f) {
                leftSheetCommittedOrbVisState.floatValue = 1f
                onLeftSheetCommittedPresentingChanged(false)
            } else if (leftSheetCommittedPresenting) {
                leftSheetCommittedOrbVisState.floatValue = vis
            }
        },
    )
}

@Composable
internal fun ReadingNowSearchBackFaceLayer(
    backFaceInLayoutState: State<Boolean>,
    homeFlipProgressState: State<Float>,
    flipDensityVal: Float,
    flipCardShape: Shape,
    flipCache: DualFaceFlipCacheController,
    backFlipCoordCtx: DualFaceFlipCoordContext,
    backFlipThemeSig: Int,
    flipVisuals: DualFaceFlipVisuals,
    palette: AppPalette,
    isLightTheme: Boolean,
    books: List<BookEntry>,
    stableSearchFaceOpenBook: (BookEntry, Rect?) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .dualFaceFlipParkWhenHidden(backFaceInLayoutState)
            .graphicsLayer {
                applyDualFace3DFlipTransform(
                    progress = homeFlipProgressState.value,
                    isFrontFace = false,
                    densityVal = flipDensityVal,
                )
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    applyDualFace3DFlipFlatClip(
                        progress = homeFlipProgressState.value,
                        isFrontFace = false,
                        flipCardShape = flipCardShape,
                    )
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onPlaced {
                        flipCache.back.faceCoords = it
                        backFlipCoordCtx.faceCoords = it
                    }
                    .drawWithContent {
                        drawDualFaceFlipCachedFace(
                            progress = homeFlipProgressState.value,
                            isFrontFace = false,
                            slot = flipCache.back,
                            expectedSignature = backFlipThemeSig,
                            densityVal = flipDensityVal,
                            visuals = flipVisuals,
                        ) {
                            drawRect(palette.unifiedCanvasBackground)
                            drawDualFaceFlipTopSkylight(flipVisuals)
                            drawDualFaceFlipBottomGlow(flipVisuals)
                        }
                    },
            ) {
                CompositionLocalProvider(LocalDualFaceFlipCoordContext provides backFlipCoordCtx) {
                    ReadingNowOnlineComicSearchFace(
                        palette = palette,
                        libraryBooks = books,
                        onOpenBook = stableSearchFaceOpenBook,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            // 1:1 transit top capsules riding strictly inside the rising/descending Discovery sheet
            val transitFlipHost = LocalHomeSearchFlipHost.current
            val transitBrowseMode = transitFlipHost?.browseModeState?.value ?: OnlineBrowseMode.Comic
            val transitIsNovel = transitBrowseMode == OnlineBrowseMode.LightNovel
            val transitTitle = if (transitIsNovel) "轻小说" else "漫画"
            val transitSubtitle = transitFlipHost?.selectedSourceLabelState?.value?.ifBlank { "全部书源" } ?: "全部书源"
            val transitBothExt = transitFlipHost?.onlineComicEnabledState?.value == true &&
                transitFlipHost.onlineNovelEnabledState.value == true
            val transitRightIcons = remember(transitIsNovel, transitBothExt) {
                buildList {
                    add(Icons.Rounded.Search)
                    if (transitBothExt) {
                        add(if (transitIsNovel) Icons.AutoMirrored.Rounded.MenuBook else Icons.Rounded.Extension)
                    }
                    add(Icons.Rounded.MoreHoriz)
                }
            }
            com.squartor.reader.DualFaceBackSheetTransitTopBar(
                progressState = homeFlipProgressState,
                palette = palette,
                title = transitTitle,
                subtitle = transitSubtitle,
                rightIcons = transitRightIcons,
            )
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawDualFaceFlipThickSpecularLighting(
                            progress = homeFlipProgressState.value,
                            isFrontFace = false,
                            isDark = !isLightTheme,
                            densityVal = flipDensityVal,
                            visuals = flipVisuals,
                        )
                    },
            )
        }
    }
}

@Composable
internal fun HomeFlipAnimationDriver(
    homeSearchFlipHost: HomeSearchFlipHost?,
    homeFlipProgressState: MutableFloatState,
    resolvedIsActiveState: State<Boolean>,
    powerSave: Boolean,
    anyOnlineExtEnabled: Boolean,
    onEnsureBackFaceMounted: () -> Unit,
    onDismissStyleSheet: () -> Unit,
    onVisualStateChanged: () -> Unit,
) {
    val isSearchFace = homeSearchFlipHost?.isSearchFaceState?.value == true
    BackHandler(enabled = isSearchFace && resolvedIsActiveState.value) {
        homeSearchFlipHost?.closeSearchFace()
    }
    LaunchedEffect(isSearchFace) {
        if (isSearchFace) {
            onDismissStyleSheet()
        }
    }
    val hasPendingComicDetailRequest = anyOnlineExtEnabled &&
        homeSearchFlipHost != null &&
        homeSearchFlipHost.pendingOpenDetailTokenState.intValue > 0
    if (anyOnlineExtEnabled && (isSearchFace || hasPendingComicDetailRequest)) {
        androidx.compose.runtime.SideEffect {
            onEnsureBackFaceMounted()
        }
    }
    val snapFlipToSearchFace = homeSearchFlipHost?.snapNextFlipToSearchFaceState?.value == true && isSearchFace
    val homeFlipAnim = remember { FloatAnimatable(homeFlipProgressState.floatValue) }
    LaunchedEffect(isSearchFace, snapFlipToSearchFace, powerSave) {
        val target = if (isSearchFace) 1f else 0f
        if (snapFlipToSearchFace) {
            homeFlipAnim.snapTo(target)
            homeFlipProgressState.floatValue = target
            homeSearchFlipHost.snapNextFlipToSearchFaceState.value = false
            onVisualStateChanged()
            return@LaunchedEffect
        }
        if (abs(homeFlipAnim.value - target) <= 0.0005f) {
            homeFlipAnim.snapTo(target)
            if (homeFlipProgressState.floatValue != target) {
                homeFlipProgressState.floatValue = target
            }
            return@LaunchedEffect
        }
        homeFlipAnim.animateTo(
            targetValue = target,
            animationSpec = dualFace3DFlipAnimationSpec(powerSave = powerSave),
        ) {
            homeFlipProgressState.floatValue = value
        }
        homeFlipProgressState.floatValue = target
        if (target >= 0.9985f && homeSearchFlipHost?.snapNextFlipToSearchFaceState?.value == true) {
            homeSearchFlipHost.snapNextFlipToSearchFaceState.value = false
        }
        onVisualStateChanged()
    }
}

@Composable
internal fun ReadingNowSharedTopBarBridge(
    scrollState: ScrollState,
    collapseThresholdPx: Float,
    isCompactScroll: Boolean,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    accentColor: Color,
    heroBook: BookEntry?,
    readingCount: Int,
    buttonRevealProgress: Float,
    leftPillHidden: Boolean,
    leftPillVisibilityProvider: () -> Float,
    onLeftAnchorBounds: (Rect) -> Unit,
    onToggleStyleSheet: () -> Unit,
    onToggleBrightness: (Offset) -> Unit,
) {
    val isCollapsed by remember(scrollState, collapseThresholdPx, isCompactScroll) {
        derivedStateOf {
            isCompactScroll || scrollState.value > collapseThresholdPx * 0.72f
        }
    }
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    if (sharedTopChromeHost != null) {
        androidx.compose.runtime.SideEffect {
            sharedTopChromeHost.tab0AccentColor = accentColor
            sharedTopChromeHost.tab0BadgeText = READING_NOW_FILTER_BADGE_LABEL
            sharedTopChromeHost.tab0Collapsed = isCollapsed
            sharedTopChromeHost.tab0ButtonRevealProgress = buttonRevealProgress
            sharedTopChromeHost.tab0LeftPillHidden = leftPillHidden
            sharedTopChromeHost.tab0LeftPillVisibilityProvider = leftPillVisibilityProvider
            sharedTopChromeHost.tab0OnLeftAnchorBounds = onLeftAnchorBounds
            sharedTopChromeHost.tab0OnToggleStyleSheet = onToggleStyleSheet
            sharedTopChromeHost.tab0OnToggleBrightness = onToggleBrightness
        }
        DisposableEffect(sharedTopChromeHost) {
            onDispose {
                sharedTopChromeHost.tab0LeftPillHidden = false
                sharedTopChromeHost.tab0LeftPillVisibilityProvider = null
            }
        }
        return
    }
    ReadingNowTopBarOverlay(
        scrollState = scrollState,
        collapseThresholdPx = collapseThresholdPx,
        isCompactScroll = isCompactScroll,
        palette = palette,
        backdrop = backdrop,
        accentColor = accentColor,
        heroBook = heroBook?.copy(shelfName = READING_NOW_FILTER_BADGE_LABEL),
        readingCount = readingCount,
        buttonRevealProgress = buttonRevealProgress,
        leftPillHidden = leftPillHidden,
        leftPillVisibilityProvider = leftPillVisibilityProvider,
        onLeftAnchorBounds = onLeftAnchorBounds,
        onToggleStyleSheet = onToggleStyleSheet,
        onToggleBrightness = onToggleBrightness,
    )
}
