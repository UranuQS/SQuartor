package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.ui.glass.GlassLayerBackdrop
import com.squartor.reader.HomeShelfMorphState
import com.squartor.reader.SharedTopChromeHost
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers
import com.squartor.reader.ui.glass.LocalTabOvershootFractionState
import com.squartor.reader.ui.glass.SharedPreBlurredVitroBackdrop
import com.squartor.reader.ui.glass.vitroInteractiveCard
import com.squartor.reader.ui.state.BookImportArrival
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import kotlin.math.roundToInt

@Composable
internal fun ShelfSharedTopChromeBridgeSection(
    sharedTopChromeHost: SharedTopChromeHost,
    rootVitroBackdrop: GlassSceneBackdrop?,
    activeScreenBackdrop: GlassSceneBackdrop?,
    tabs: List<String>,
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    onRequestDeleteShelf: (String) -> Unit,
    shelfScopedBooks: List<BookEntry>,
    accentOnGlass: Color,
    shelfPreBlurredHolders: List<SharedPreBlurredVitroBackdrop>,
    shelfPreBlurredLayers: List<GraphicsLayer>,
    rootKyantBackdropForChrome: GlassLayerBackdrop?,
    effectiveShelfKyantBackdrop: GlassLayerBackdrop?,
    shelfEffectiveSuspendBlurState: State<Boolean>,
    searchExpandAnim: Animatable<Float, AnimationVector1D>,
    searchSlotHeightDp: Dp,
    hasActiveShelfDialog: Boolean,
    isSelectionMode: Boolean,
    isManualReorderMode: Boolean = false,
    hasWaterfallHeader: Boolean = true,
    straddleDeltaYPx: Float = 0f,
    straddleTopInRootPx: Float = 0f,
    isWaterfallTopActive: Boolean = false,
    waterfallTopFracProvider: (() -> Float)? = null,
    scrollToTopReady: Boolean = false,
    onScrollToTop: (() -> Unit)? = null,
    washSeedColor: Color = Color.Unspecified,
    searchExpanded: Boolean,
    browseMode: ShelfBrowseMode,
    filteredBooksCount: Int,
    miniDockBookCount: Int = filteredBooksCount,
    petReactionKey: Any? = null,
    selectedShelf: String,
    selectedShelfLabel: String,
    selectedBookIdsCount: Int,
    onShelfPillClick: () -> Unit,
    onShelfPillPlaced: (LayoutCoordinates) -> Unit,
    onShelfAnchorBounds: (Rect) -> Unit,
    leftShelfPillHidden: Boolean,
    leftShelfPillVisibilityProvider: () -> Float,
    onExitSelectionClick: () -> Unit,
    actionPillItems: List<ShelfActionPillItem>,
    actionPillHidden: Boolean,
    wholeActionPillVisibilityProvider: () -> Float,
    onWholeActionPillPlaced: (LayoutCoordinates) -> Unit,
    onWholeActionAnchorBounds: (Rect) -> Unit,
    tab1MenuOpen: Boolean,
    palette: AppPalette,
    shelfAccentPalette: AppPalette = palette,
    shelfAccentPaletteState: State<AppPalette>? = null,
    topPillHeight: Dp,
    shelfHomeMorphState: HomeShelfMorphState?,
    shelfChromeVitroBackdrop: GlassSceneBackdrop?,
    renderSeriesModal: @Composable (GlassSceneBackdrop?) -> Unit,
    renderShelfDialogs: @Composable (GlassSceneBackdrop?) -> Unit,
    renderSecondaryChrome: @Composable (GlassSceneBackdrop?, GlassLayerBackdrop?) -> Unit,
) {
    val chromeVitro = rootVitroBackdrop ?: activeScreenBackdrop
    val latestRenderSeriesModal = rememberUpdatedState(renderSeriesModal)
    val latestRenderShelfDialogs = rememberUpdatedState(renderShelfDialogs)
    val latestChromeVitro = rememberUpdatedState(chromeVitro)
    val stableSeriesModalSlot = remember(sharedTopChromeHost) {
        @Composable {
            latestRenderSeriesModal.value(latestChromeVitro.value)
        }
    }
    val stableShelfDialogsSlot = remember(sharedTopChromeHost) {
        @Composable {
            latestRenderShelfDialogs.value(latestChromeVitro.value)
        }
    }
    val shelfMiniDockSelectedIdx = tabs.indexOf(selectedTab).coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    var prevHasWaterfallHeader by remember { mutableStateOf(hasWaterfallHeader) }
    LaunchedEffect(hasWaterfallHeader) {
        if (prevHasWaterfallHeader != hasWaterfallHeader) {
            sharedTopChromeHost.tab1MiniDockStraddleDeltaYPx = straddleDeltaYPx
            sharedTopChromeHost.tab1MiniDockStraddleTopInRootPx = straddleTopInRootPx
            if (prevHasWaterfallHeader && !hasWaterfallHeader) {
                sharedTopChromeHost.tab1MiniDockFlightToBottom = true
                sharedTopChromeHost.tab1MiniDockFlightActive = straddleDeltaYPx < -2f
                sharedTopChromeHost.tab1MiniDockFlightEpoch += 1
                sharedTopChromeHost.tab1MiniDockRelocationEpoch += 1
            } else {
                // Upward flight (collapsed -> waterfall) is driven directly by ShelfStraddlingStickyFilterPill
                // so it lands on its own glass shader with ZERO post-landing handoff or brightness jump.
                sharedTopChromeHost.tab1MiniDockFlightToBottom = false
                sharedTopChromeHost.tab1MiniDockFlightActive = false
                sharedTopChromeHost.tab1MiniDockFlightEpoch += 1
            }
            prevHasWaterfallHeader = hasWaterfallHeader
        }
    }
    LaunchedEffect(selectedTab, searchExpanded, isSelectionMode, isManualReorderMode, browseMode) {
        if (sharedTopChromeHost.mainDockScrollHidden) {
            sharedTopChromeHost.mainDockScrollHidden = false
        }
    }
    SideEffect {
        sharedTopChromeHost.tab1AccentColor = accentOnGlass
        sharedTopChromeHost.tab1AccentPaletteState = shelfAccentPaletteState
        if (shelfAccentPaletteState == null) {
            sharedTopChromeHost.tab1AccentPalette = shelfAccentPalette
        }
        sharedTopChromeHost.tab1CountText = "$filteredBooksCount 本"
        sharedTopChromeHost.tab1ShelfLabel = selectedShelfLabel
        sharedTopChromeHost.tab1OnLeftPillClick = onShelfPillClick
        sharedTopChromeHost.tab1OnLeftPillPlaced = onShelfPillPlaced
        sharedTopChromeHost.tab1OnLeftAnchorBounds = onShelfAnchorBounds
        sharedTopChromeHost.tab1LeftPillHidden = leftShelfPillHidden
        sharedTopChromeHost.tab1LeftPillVisibilityProvider = leftShelfPillVisibilityProvider
        sharedTopChromeHost.tab1IsSelectionMode = isSelectionMode
        sharedTopChromeHost.tab1IsReorderMode = isManualReorderMode
        sharedTopChromeHost.tab1WaterfallTopActive = isWaterfallTopActive
        sharedTopChromeHost.tab1WaterfallTopFracProvider = waterfallTopFracProvider
        sharedTopChromeHost.tab1ScrollToTopReady = scrollToTopReady
        sharedTopChromeHost.tab1OnScrollToTop = onScrollToTop
        sharedTopChromeHost.tab1WashSeedColor = washSeedColor
        sharedTopChromeHost.tab1SelectedCount = selectedBookIdsCount
        sharedTopChromeHost.tab1OnExitSelection = onExitSelectionClick
        sharedTopChromeHost.tab1ActionItems = actionPillItems
        sharedTopChromeHost.tab1ActionPillHidden = actionPillHidden
        sharedTopChromeHost.tab1ActionPillVisibilityProvider = wholeActionPillVisibilityProvider
        sharedTopChromeHost.tab1OnActionPillPlaced = onWholeActionPillPlaced
        sharedTopChromeHost.tab1OnActionAnchorBounds = onWholeActionAnchorBounds
        sharedTopChromeHost.tab1MenuOpen = tab1MenuOpen
        sharedTopChromeHost.tab1FilterTrackMorphContent = null
        sharedTopChromeHost.tab1ShelfSecondaryBarContent = null
        sharedTopChromeHost.tab1ShelfSecondaryBarVisible = false
        sharedTopChromeHost.tab1ShelfSecondaryBarOffsetYDpProvider = null
        // 书籍较少（无瀑布流头图）时，由根壳统一底部液态玻璃小 Dock（UnifiedFloatingBottomMiniDock）接管，
        // 位于 MainListBottomScrollEdgeFadeHost 之上、主 Dock 上方 12dp，与发现页/统计页 1:1 同材质同位置。
        sharedTopChromeHost.tab1MiniDockStraddleDeltaYPx = straddleDeltaYPx
        sharedTopChromeHost.tab1MiniDockStraddleTopInRootPx = straddleTopInRootPx
        // 保持多选模式下书架筛选小 Dock 与宠物常驻可见（仅由是否有瀑布流头图决定接管位置）
        val showBottomMiniDock = !hasWaterfallHeader
        sharedTopChromeHost.tab1MiniDockVisible = showBottomMiniDock
        sharedTopChromeHost.tab1MiniDockSelectedIndex = shelfMiniDockSelectedIdx
        sharedTopChromeHost.tab1MiniDockCountText = "$miniDockBookCount 本"
        sharedTopChromeHost.tab1MiniDockMaxCount = maxOf(shelfScopedBooks.size, miniDockBookCount)
        sharedTopChromeHost.tab1MiniDockPetReactionKey = petReactionKey
        sharedTopChromeHost.tab1MiniDockOnSelectIndex = if (showBottomMiniDock) {
            { idx ->
                tabs.getOrNull(idx)?.let { target ->
                    if (selectedTab != target) {
                        onSelectTab(target)
                    }
                }
            }
        } else {
            null
        }
        sharedTopChromeHost.tab1FilterContentSignature =
            (((((selectedShelf.hashCode() * 31 + selectedTab.hashCode()) * 31 + shelfScopedBooks.size) * 31 + tabs.size) * 31) +
                if (palette.isLight) 1 else 0) * 31 + accentOnGlass.toArgb()
        if (sharedTopChromeHost.tab1SeriesModalContent !== stableSeriesModalSlot) {
            sharedTopChromeHost.tab1SeriesModalContent = stableSeriesModalSlot
        }
        if (sharedTopChromeHost.tab1DialogsContent !== stableShelfDialogsSlot) {
            sharedTopChromeHost.tab1DialogsContent = stableShelfDialogsSlot
        }
        sharedTopChromeHost.tab1HasActiveDialog = hasActiveShelfDialog
    }
    DisposableEffect(sharedTopChromeHost) {
        onDispose {
            sharedTopChromeHost.tab1FilterTrackMorphContent = null
            sharedTopChromeHost.tab1ShelfSecondaryBarContent = null
            sharedTopChromeHost.tab1ShelfSecondaryBarVisible = false
            sharedTopChromeHost.tab1ShelfSecondaryBarOffsetYDpProvider = null
            sharedTopChromeHost.tab1MiniDockVisible = false
            sharedTopChromeHost.tab1MiniDockOnSelectIndex = null
            sharedTopChromeHost.tab1MiniDockCountText = null
            sharedTopChromeHost.tab1MiniDockMaxCount = 0
            sharedTopChromeHost.tab1MiniDockPetReactionKey = null
            sharedTopChromeHost.tab1MiniDockFlightActive = false
            sharedTopChromeHost.tab1SeriesModalContent = null
            sharedTopChromeHost.tab1DialogsContent = null
            sharedTopChromeHost.tab1HasActiveDialog = false
            sharedTopChromeHost.tab1WaterfallTopActive = false
            sharedTopChromeHost.tab1WaterfallTopFracProvider = null
            sharedTopChromeHost.tab1ScrollToTopReady = false
            sharedTopChromeHost.tab1OnScrollToTop = null
            sharedTopChromeHost.tab1WashSeedColor = Color.Unspecified
        }
    }
    Spacer(modifier = Modifier.height(topPillHeight))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawWithContent {
                if (shelfHomeMorphState?.isActiveState?.value != true) {
                    drawContent()
                }
            },
    ) {
        renderSecondaryChrome(
            shelfChromeVitroBackdrop,
            rootKyantBackdropForChrome ?: effectiveShelfKyantBackdrop,
        )
    }
}

@Composable
internal fun ShelfStandaloneTopBarSection(
    topPillHeight: Dp,
    titleHorizPad: Dp,
    titleFontSp: androidx.compose.ui.unit.TextUnit,
    isSelectionMode: Boolean,
    isManualReorderMode: Boolean = false,
    selectedBookIdsCount: Int,
    selectedShelfLabel: String,
    accentOnGlass: Color,
    palette: AppPalette,
    headerBackdrop: GlassSceneBackdrop?,
    shelfEffectiveSuspendBlurState: State<Boolean>,
    leftShelfPillHidden: Boolean,
    leftShelfPillVisibilityProvider: () -> Float,
    onShelfPillPlaced: (LayoutCoordinates) -> Unit,
    onShelfPillClick: () -> Unit,
    actionPillItems: List<ShelfActionPillItem>,
    wholeActionPillVisibilityProvider: () -> Float,
    actionPillHidden: Boolean,
    onWholeActionPillPlaced: (LayoutCoordinates) -> Unit,
    effectiveShelfKyantBackdrop: GlassLayerBackdrop?,
    useWashInk: Boolean = false,
    washPalette: com.squartor.reader.ui.glass.LightColorWashPalette? = null,
    renderSecondaryChrome: @Composable (GlassSceneBackdrop?, GlassLayerBackdrop?) -> Unit,
) {
    val standalonePrimaryInk = if (useWashInk && washPalette != null) washPalette.inkPrimary else palette.text
    val standaloneSubInk = if (useWashInk && washPalette != null) {
        washPalette.inkSecondary
    } else {
        palette.text.copy(alpha = if (palette.isLight) 0.72f else 0.78f)
    }
    val standaloneDividerColor = if (useWashInk && washPalette != null) {
        Color.White.copy(alpha = 0.34f)
    } else {
        palette.text.copy(alpha = if (palette.isLight) 0.18f else 0.22f)
    }
    val isModePill = isSelectionMode || isManualReorderMode
    val standaloneChevronInk = if (useWashInk && washPalette != null && !isModePill) {
        washPalette.inkSecondary.copy(alpha = 0.90f)
    } else {
        palette.text.copy(alpha = if (palette.isLight) 0.56f else 0.66f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(topPillHeight)
            .zIndex(2f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val standaloneLeftVis = if (!isModePill) leftShelfPillVisibilityProvider().coerceIn(0f, 1f) else 1f
            val standaloneLeftAlpha = if (leftShelfPillHidden && standaloneLeftVis <= 0.01f) 0f else standaloneLeftVis
            Box(
                modifier = Modifier
                    .height(topPillHeight)
                    .onPlaced { coords ->
                        if (!isModePill) {
                            onShelfPillPlaced(coords)
                        }
                    }
                    .graphicsLayer { alpha = standaloneLeftAlpha }
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = palette,
                        backdrop = headerBackdrop,
                        disableVitroBackdrop = headerBackdrop == null || shelfEffectiveSuspendBlurState.value || (leftShelfPillHidden && standaloneLeftVis <= 0.01f),
                        verticalOnly = false,
                        maxPullDp = 16.dp,
                        useLayoutOffset = true,
                        pressScaleTarget = null,
                        showFingerHighlight = true,
                        onClick = if (!isModePill && !leftShelfPillHidden) onShelfPillClick else null,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(start = titleHorizPad, end = if (!isModePill) 11.dp else titleHorizPad),
                ) {
                    if (!isModePill) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accentOnGlass),
                        )
                    }
                    Text(
                        text = when {
                            isManualReorderMode -> "调整顺序"
                            isSelectionMode -> "已选 $selectedBookIdsCount 本"
                            else -> "书架"
                        },
                        color = standalonePrimaryInk,
                        fontSize = titleFontSp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!isModePill) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(11.dp)
                                .background(standaloneDividerColor),
                        )
                        Text(
                            text = selectedShelfLabel,
                            color = standaloneSubInk,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 112.dp),
                        )
                        Icon(
                            imageVector = SquartorIcons.ChevronDown,
                            contentDescription = "切换书架",
                            tint = standaloneChevronInk,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        ShelfUnifiedActionPillBar(
            items = actionPillItems,
            palette = palette,
            height = topPillHeight,
            vitroBackdrop = headerBackdrop,
            suspended = shelfEffectiveSuspendBlurState.value,
            wholePillVisibility = wholeActionPillVisibilityProvider,
            wholePillHidden = actionPillHidden,
            onWholePillPlaced = onWholeActionPillPlaced,
        )
    }
    renderSecondaryChrome(
        headerBackdrop,
        effectiveShelfKyantBackdrop,
    )
}

@Composable
internal fun DitheredDockBottomThemeGlow(
    accentColor: Color,
    modifier: Modifier = Modifier,
    peakAlpha: Float = 0.085f,
) {
    val paint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.DITHER_FLAG)
    }
    val shaderState = remember {
        object {
            var h = -1f
            var argb = 0
            var alphaKey = -1f
        }
    }
    Spacer(
        modifier = modifier.drawBehind {
            val h = size.height
            val w = size.width
            if (h <= 1f || w <= 1f) return@drawBehind
            val argb = accentColor.toArgb()
            if (shaderState.h != h || shaderState.argb != argb || shaderState.alphaKey != peakAlpha) {
                val r = android.graphics.Color.red(argb)
                val g = android.graphics.Color.green(argb)
                val b = android.graphics.Color.blue(argb)
                val c0 = android.graphics.Color.argb(0, r, g, b)
                val c1 = android.graphics.Color.argb((peakAlpha * 0.34f * 255f).roundToInt().coerceIn(0, 255), r, g, b)
                val c2 = android.graphics.Color.argb((peakAlpha * 255f).roundToInt().coerceIn(0, 255), r, g, b)
                paint.shader = android.graphics.LinearGradient(
                    0f,
                    0f,
                    0f,
                    h,
                    intArrayOf(c0, c1, c2),
                    floatArrayOf(0f, 0.56f, 1f),
                    android.graphics.Shader.TileMode.CLAMP,
                )
                shaderState.h = h
                shaderState.argb = argb
                shaderState.alphaKey = peakAlpha
            }
            drawContext.canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
        },
    )
}

@Composable
internal fun ShelfActiveEffectsHost(
    resolvedIsActiveState: State<Boolean>,
    hasMenuOpen: Boolean,
    onDismissMenus: () -> Unit,
    isSelectionMode: Boolean,
    onBackSelectionMode: () -> Unit,
    isManualReorderMode: Boolean = false,
    onBackManualReorderMode: () -> Unit = {},
    searchExpanded: Boolean,
    onBackSearch: () -> Unit,
    selectedShelf: String,
    onActiveShelfChanged: (String?) -> Unit,
) {
    val isActive = resolvedIsActiveState.value
    BackHandler(enabled = isActive && hasMenuOpen, onBack = onDismissMenus)
    BackHandler(enabled = isActive && isManualReorderMode, onBack = onBackManualReorderMode)
    BackHandler(enabled = isActive && isSelectionMode, onBack = onBackSelectionMode)
    BackHandler(enabled = isActive && searchExpanded && !isSelectionMode, onBack = onBackSearch)
    val currentExitReorderCallback by rememberUpdatedState(onBackManualReorderMode)
    LaunchedEffect(isActive, isManualReorderMode) {
        if (!isActive && isManualReorderMode) {
            currentExitReorderCallback()
        }
    }
    val currentActiveShelfCallback by rememberUpdatedState(onActiveShelfChanged)
    LaunchedEffect(isActive, selectedShelf) {
        val target = if (isActive && selectedShelf != DEFAULT_SHELF_NAME) {
            selectedShelf
        } else {
            null
        }
        currentActiveShelfCallback(target)
    }
}

@Composable
internal fun ShelfBooksContentStage(
    shelfSwitchTransition: Transition<ShelfTabSwitchKey>,
    shelfSwitchKey: ShelfTabSwitchKey,
    books: List<BookEntry>,
    currentPagerHandle: ShelfBookGridPagerHandle,
    resolvedIsVisibleState: State<Boolean>,
    resolvedIsSettledActiveTabState: State<Boolean> = resolvedIsVisibleState,
    shelfHomeMorphState: HomeShelfMorphState?,
    shelfDensity: Density,
    isLightTheme: Boolean,
    tabPagerHandles: MutableMap<String, ShelfBookGridPagerHandle>,
    tabListPagerHandles: MutableMap<String, ShelfBookGridPagerHandle>,
    latestShelfSwitchKeyState: State<ShelfTabSwitchKey>,
    latestSortedBlocksState: State<List<ShelfBookBlock>>,
    blocksByTabCache: Map<String, List<ShelfBookBlock>>,
    isBooksLoading: Boolean,
    palette: AppPalette,
    searchQuery: String,
    onClearSearch: () -> Unit,
    onImportFilesClick: () -> Unit,
    onImportFolderClick: () -> Unit,
    shelfScopedBooks: List<BookEntry>,
    onSwitchToAllTab: () -> Unit,
    topEdgeClearance: Dp,
    bottomClearanceDp: Dp,
    searchSlotHeightDp: Dp,
    searchExpandAnim: Animatable<Float, AnimationVector1D>,
    shelfRootWidthDp: Dp,
    shelfRootHeightDp: Dp,
    shelfRootTopInRootPx: Float,
    topInset: Dp,
    bottomInset: Dp,
    dockPillTopFromBottom: Dp,
    isSelectionMode: Boolean,
    selectedBookIds: Set<String>,
    activeSeriesOverlayKeyState: State<String?>,
    readSeriesSlotAlpha: () -> Float,
    gridOnBlockPlaced: (ShelfBookBlock, LayoutCoordinates) -> Unit,
    gridOnBlockClick: (ShelfBookBlock, Rect?) -> Unit,
    gridOnBlockLongClick: (ShelfBookBlock) -> Unit,
    recentImportArrival: BookImportArrival,
    onEditMeta: (BookEntry) -> Unit,
    onVisualStateChanged: () -> Unit,
    sortResetKey: Any = Unit,
    headerScrollState: ShelfHeaderScrollState,
    headerSpacerHeightDp: Dp,
    collapseDistancePx: Float,
    stickyTopEdgeClearance: Dp,
    hasWaterfallHeader: Boolean = true,
    collapsedBookTopSpacerDp: Dp = stickyTopEdgeClearance,
    allowStickyAutoTuck: Boolean = true,
    isManualReorderEnabled: Boolean = false,
    onCommitManualOrder: ((List<String>) -> Unit)? = null,
) {
    val shelfTabOvershootState = LocalTabOvershootFractionState.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(0.2f),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize(),
        ) {
            val shelfGridMorphLayer = rememberGraphicsLayer()
            val shelfGridCacheState = remember {
                object {
                    var valid = false
                    var w = 0
                    var h = 0
                    var light = false
                    var sig = 0
                }
            }
            val shelfGridContentBaseSig = (shelfSwitchKey.hashCode() * 31 +
                System.identityHashCode(books)) * 31 + currentPagerHandle.settledPage
            shelfSwitchTransition.AnimatedContent(
                transitionSpec = {
                    if (!resolvedIsVisibleState.value) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        // Unified clean fade + micro-scale refresh across Shelf Mini-Dock tabs & view switches (aligned with RecentReading).
                        (fadeIn(animationSpec = tween(190, easing = FastOutSlowInEasing)) +
                            scaleIn(initialScale = 0.985f, animationSpec = tween(210, easing = FastOutSlowInEasing))) togetherWith
                            fadeOut(animationSpec = tween(130, easing = FastOutSlowInEasing))
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val morph = shelfHomeMorphState
                        if (morph != null && morph.isActiveState.value) {
                            val clampedT = morph.morphTState.value.coerceIn(0f, 1f)
                            val rawA = ((clampedT - 0.30f) / 0.70f).coerceIn(0f, 1f)
                            val smoothA = rawA * rawA * (3f - 2f * rawA)
                            alpha = smoothA
                            val s = 0.965f + 0.035f * smoothA
                            scaleX = s
                            scaleY = s
                            translationY = (1f - smoothA) * with(shelfDensity) { 28.dp.toPx() }
                            translationX = 0f
                        } else {
                            alpha = 1f
                            scaleX = 1f
                            scaleY = 1f
                            translationY = 0f
                            translationX = (shelfTabOvershootState?.value ?: 0f) * size.width
                        }
                    }
                    .drawWithContent {
                        val morph = shelfHomeMorphState
                        if (morph != null && morph.isActiveState.value) {
                            val clampedT = morph.morphTState.value.coerceIn(0f, 1f)
                            if (clampedT <= 0.30f) return@drawWithContent
                            val wPx = size.width.roundToInt()
                            val hPx = size.height.roundToInt()
                            val sig = shelfGridContentBaseSig * 31 + CoverAssetCache.versionTick
                            if (wPx > 0 && hPx > 0) {
                                if (!shelfGridCacheState.valid ||
                                    shelfGridCacheState.w != wPx ||
                                    shelfGridCacheState.h != hPx ||
                                    shelfGridCacheState.light != isLightTheme ||
                                    shelfGridCacheState.sig != sig
                                ) {
                                    shelfGridMorphLayer.record(size = androidx.compose.ui.unit.IntSize(wPx, hPx)) {
                                        this@drawWithContent.drawContent()
                                    }
                                    shelfGridCacheState.valid = true
                                    shelfGridCacheState.w = wPx
                                    shelfGridCacheState.h = hPx
                                    shelfGridCacheState.light = isLightTheme
                                    shelfGridCacheState.sig = sig
                                }
                                drawLayer(shelfGridMorphLayer)
                                return@drawWithContent
                            }
                        }
                        this@drawWithContent.drawContent()
                    },
            ) { renderTarget ->
                val renderCacheKey = "${renderTarget.selectedShelf}::${renderTarget.selectedTab}"
                val renderBlocksCacheKey = "${renderTarget.selectedShelf}::${renderTarget.selectedTab}::${renderTarget.sortMode.name}::${renderTarget.sortAscending}"
                val targetPagerHandle = tabPagerHandles.getOrPut(renderCacheKey) {
                    ShelfBookGridPagerHandle()
                }
                val targetListPagerHandle = tabListPagerHandles.getOrPut(renderCacheKey) {
                    ShelfBookGridPagerHandle()
                }
                val isCurrentRenderTarget = renderTarget == latestShelfSwitchKeyState.value
                val frozenHasWaterfallHeader = remember(renderTarget) { booleanArrayOf(hasWaterfallHeader) }
                val frozenBottomClearanceDp = remember(renderTarget) { mutableStateOf(bottomClearanceDp) }
                if (isCurrentRenderTarget) {
                    frozenHasWaterfallHeader[0] = hasWaterfallHeader
                    frozenBottomClearanceDp.value = bottomClearanceDp
                }
                val targetHasWaterfallHeader = if (isCurrentRenderTarget) {
                    hasWaterfallHeader
                } else {
                    frozenHasWaterfallHeader[0]
                }
                val targetBottomClearanceDp = if (isCurrentRenderTarget) {
                    bottomClearanceDp
                } else {
                    frozenBottomClearanceDp.value
                }
                val targetHeaderSpacerDp = if (targetHasWaterfallHeader) headerSpacerHeightDp else 0.dp
                val targetContinuousTopClearance = if (targetHasWaterfallHeader) stickyTopEdgeClearance else collapsedBookTopSpacerDp
                val targetPagerTopClearance = if (targetHasWaterfallHeader) topEdgeClearance else collapsedBookTopSpacerDp
                val targetEmptyTopPad = if (targetHasWaterfallHeader) headerSpacerHeightDp else collapsedBookTopSpacerDp
                val renderBlocks = if (isCurrentRenderTarget) {
                    latestSortedBlocksState.value
                } else {
                    blocksByTabCache[renderBlocksCacheKey] ?: emptyList()
                }
                val renderIsEmpty = renderBlocks.isEmpty()
                if (renderIsEmpty) {
                    if (isCurrentRenderTarget) {
                        val zeroProvider = remember { { 0f } }
                        SideEffect {
                            headerScrollState.activeScrollPxProvider = zeroProvider
                            headerScrollState.activeRealScrollPxProvider = zeroProvider
                            headerScrollState.stickyTuckRequestedState.value = false
                        }
                    }
                    if (isBooksLoading && books.isEmpty()) {
                        Spacer(modifier = Modifier.fillMaxSize())
                    } else {
                        val emptyPlaceholderDensity = LocalDensity.current
                        EmptyShelfPlaceholder(
                            palette = palette,
                            backdrop = null,
                            isAllShelf = renderTarget.selectedShelf == DEFAULT_SHELF_NAME &&
                                (books.isEmpty() || renderTarget.selectedTab == DEFAULT_SHELF_NAME),
                            hasSearchQuery = searchQuery.isNotBlank(),
                            onClearSearch = onClearSearch,
                            onImportFiles = onImportFilesClick,
                            onImportFolder = onImportFolderClick,
                            activeFilterTab = renderTarget.selectedTab,
                            shelfHasAnyBooks = shelfScopedBooks.isNotEmpty(),
                            onSwitchToAllTab = onSwitchToAllTab,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = targetEmptyTopPad, bottom = targetBottomClearanceDp)
                                .offset {
                                    val shiftPx = with(emptyPlaceholderDensity) { searchSlotHeightDp.toPx() } *
                                        searchExpandAnim.value.coerceIn(0f, 1f)
                                    IntOffset(0, shiftPx.roundToInt())
                                },
                        )
                    }
                } else {
                    when (renderTarget.viewMode) {
                        ShelfViewMode.Grid3 -> {
                            if (renderTarget.browseMode == ShelfBrowseMode.ContinuousScroll) {
                                ShelfGridContinuousScroll(
                                    blocks = renderBlocks,
                                    containerWidthDp = shelfRootWidthDp,
                                    containerHeightDp = shelfRootHeightDp,
                                    topInset = topInset,
                                    topEdgeClearance = targetContinuousTopClearance,
                                    searchSlotHeightDp = searchSlotHeightDp,
                                    searchExpandFractionProvider = { searchExpandAnim.value },
                                    dockPillTopFromBottom = dockPillTopFromBottom,
                                    palette = palette,
                                    isSelectionMode = isSelectionMode,
                                    selectedBookIds = selectedBookIds,
                                    isActiveRenderTarget = isCurrentRenderTarget,
                                    allowStagedReorderAnimation = isCurrentRenderTarget && resolvedIsSettledActiveTabState.value,
                                    onVisualStateChanged = onVisualStateChanged,
                                    activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                                    seriesSlotAlpha = readSeriesSlotAlpha,
                                    onBlockPlaced = gridOnBlockPlaced,
                                    onBlockClick = gridOnBlockClick,
                                    onBlockLongClick = gridOnBlockLongClick,
                                    sortResetKey = sortResetKey,
                                    headerScrollState = headerScrollState,
                                    headerSpacerHeightDp = targetHeaderSpacerDp,
                                    collapseDistancePx = collapseDistancePx,
                                    allowStickyAutoTuck = allowStickyAutoTuck,
                                    isManualReorderEnabled = isManualReorderEnabled && isCurrentRenderTarget,
                                    onCommitManualOrder = onCommitManualOrder,
                                )
                            } else {
                                ShelfBookGridPager(
                                    blocks = renderBlocks,
                                    recentImportArrival = recentImportArrival,
                                    handle = targetPagerHandle,
                                    containerWidthDp = shelfRootWidthDp,
                                    containerHeightDp = shelfRootHeightDp,
                                    shelfBoxTopInRootPx = shelfRootTopInRootPx,
                                    topEdgeClearance = targetPagerTopClearance,
                                    searchSlotHeightDp = searchSlotHeightDp,
                                    searchExpandFractionProvider = { searchExpandAnim.value },
                                    dockPillTopFromBottom = dockPillTopFromBottom,
                                    topInset = topInset,
                                    bottomInset = bottomInset,
                                    palette = palette,
                                    isSelectionMode = isSelectionMode,
                                    selectedBookIds = selectedBookIds,
                                    isActiveRenderTarget = isCurrentRenderTarget,
                                    activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                                    seriesSlotAlpha = readSeriesSlotAlpha,
                                    onBlockPlaced = gridOnBlockPlaced,
                                    onBlockClick = gridOnBlockClick,
                                    onBlockLongClick = gridOnBlockLongClick,
                                    onVisualStateChanged = onVisualStateChanged,
                                    headerScrollState = headerScrollState,
                                    headerSpacerHeightDp = targetHeaderSpacerDp,
                                    collapseDistancePx = collapseDistancePx,
                                )
                            }
                        }

                        ShelfViewMode.ListView -> {
                            val onEditMetaItem = remember(onEditMeta) { onEditMeta }
                            if (renderTarget.browseMode == ShelfBrowseMode.ContinuousScroll) {
                                ShelfListContinuousScroll(
                                    blocks = renderBlocks,
                                    containerHeightDp = shelfRootHeightDp,
                                    topInset = topInset,
                                    topEdgeClearance = targetContinuousTopClearance,
                                    searchSlotHeightDp = searchSlotHeightDp,
                                    searchExpandFractionProvider = { searchExpandAnim.value },
                                    dockPillTopFromBottom = dockPillTopFromBottom,
                                    palette = palette,
                                    isSelectionMode = isSelectionMode,
                                    selectedBookIds = selectedBookIds,
                                    isActiveRenderTarget = isCurrentRenderTarget,
                                    allowStagedReorderAnimation = isCurrentRenderTarget && resolvedIsSettledActiveTabState.value,
                                    onVisualStateChanged = onVisualStateChanged,
                                    activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                                    seriesSlotAlpha = readSeriesSlotAlpha,
                                    onBlockPlaced = gridOnBlockPlaced,
                                    onBlockClick = gridOnBlockClick,
                                    onBlockLongClick = gridOnBlockLongClick,
                                    onEditMeta = onEditMetaItem,
                                    sortResetKey = sortResetKey,
                                    headerScrollState = headerScrollState,
                                    headerSpacerHeightDp = targetHeaderSpacerDp,
                                    collapseDistancePx = collapseDistancePx,
                                    allowStickyAutoTuck = allowStickyAutoTuck,
                                    isManualReorderEnabled = isManualReorderEnabled && isCurrentRenderTarget,
                                    onCommitManualOrder = onCommitManualOrder,
                                )
                            } else {
                                ShelfListVerticalPager(
                                    blocks = renderBlocks,
                                    recentImportArrival = recentImportArrival,
                                    handle = targetListPagerHandle,
                                    containerHeightDp = shelfRootHeightDp,
                                    topEdgeClearance = targetPagerTopClearance,
                                    searchSlotHeightDp = searchSlotHeightDp,
                                    searchExpandFractionProvider = { searchExpandAnim.value },
                                    dockPillTopFromBottom = dockPillTopFromBottom,
                                    palette = palette,
                                    isSelectionMode = isSelectionMode,
                                    selectedBookIds = selectedBookIds,
                                    isActiveRenderTarget = isCurrentRenderTarget,
                                    activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                                    seriesSlotAlpha = readSeriesSlotAlpha,
                                    onBlockPlaced = gridOnBlockPlaced,
                                    onBlockClick = gridOnBlockClick,
                                    onBlockLongClick = gridOnBlockLongClick,
                                    onEditMeta = onEditMetaItem,
                                    onVisualStateChanged = onVisualStateChanged,
                                    topInset = topInset,
                                    headerScrollState = headerScrollState,
                                    headerSpacerHeightDp = targetHeaderSpacerDp,
                                    collapseDistancePx = collapseDistancePx,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
