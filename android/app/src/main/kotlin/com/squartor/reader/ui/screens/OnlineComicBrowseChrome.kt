package com.squartor.reader.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.comic.VeneraCategoryItem
import com.squartor.reader.comic.VeneraCategoryOptionGroup
import com.squartor.reader.comic.VeneraCategorySchema
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.computeMainDockBottomDp
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.unifiedScrollEdgeBlurFade
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray

/**
 * Inner 3-slot content for the 44dp Apple iOS 26 Liquid Glass Browse Capsule:
 * Clean single-layer layout (`⊞ 分类 ⌄  |  第 1 页 ⌄  |  下一页 ›`) with two hairline vertical
 * dividers, morphing shrink-back-to-text & landing rebound inertia on BOTH left (Category) and center (Page Jump)!
 */
@Composable
internal fun ComicPaginationBarInnerContent(
    currentPage: Int,
    maxPage: Int?,
    hasNextPage: Boolean,
    isLoading: Boolean,
    palette: AppPalette,
    categoryLabel: String = "分类",
    categoryActive: Boolean = false,
    categoryIsRanking: Boolean = false,
    leftVisibilityProvider: () -> Float = { 1f },
    centerVisibilityProvider: () -> Float = { 1f },
    onLeftPillPlaced: (Rect) -> Unit = {},
    onCategoryClick: () -> Unit,
    onNextPage: () -> Unit,
    onCenterPillPlaced: (Rect) -> Unit,
    onCenterClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDarkGlass = !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val accentTint = if (palette.isLight) palette.accentText else lerpColor(palette.primarySoft, Color.White, 0.22f)
    val activeText = if (palette.isLight) Color(0xFF1F232C) else Color(0xFFF2F4FA)
    val disabledText = palette.text.copy(alpha = if (palette.isLight) 0.28f else 0.30f)
    val dividerColor = palette.text.copy(alpha = if (palette.isLight) 0.13f else 0.16f)
    val canGoNext = hasNextPage && !isLoading
    val canJumpPage = currentPage > 1 || hasNextPage || (maxPage != null && maxPage > 1)
    val pageLabel = if (maxPage != null && maxPage > 1) "第 $currentPage / $maxPage 页" else "第 $currentPage 页"
    val leftTint = if (categoryActive) accentTint else activeText

    // C1-continuous kinetic momentum settle (zero snapTo teleport!):
    // Trigger immediately on handoff (`>= 0.15f`) and fire velocity impulse smoothly from resting
    // `(scale = 1f, offset = 0dp)` along the collapse vector (up-left into the top-left anchor).
    val leftLandScale = remember { Animatable(1f) }
    val leftLandOffsetX = remember { Animatable(0f) }
    val leftLandOffsetY = remember { Animatable(0f) }
    var leftWasHidden by remember { mutableStateOf(false) }
    val leftLanded by remember(leftVisibilityProvider) {
        derivedStateOf { leftVisibilityProvider() >= 0.15f }
    }
    LaunchedEffect(leftLanded, powerSave) {
        if (leftLanded) {
            if (leftWasHidden && !powerSave) {
                kotlinx.coroutines.coroutineScope {
                    launch {
                        leftLandScale.snapTo(1f)
                        leftLandScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.56f, stiffness = 460f),
                            initialVelocity = -1.35f,
                        )
                    }
                    launch {
                        leftLandOffsetX.snapTo(0f)
                        leftLandOffsetX.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                            initialVelocity = -84f,
                        )
                    }
                    launch {
                        leftLandOffsetY.snapTo(0f)
                        leftLandOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                            initialVelocity = -92f,
                        )
                    }
                }
            } else {
                leftLandScale.snapTo(1f)
                leftLandOffsetX.snapTo(0f)
                leftLandOffsetY.snapTo(0f)
            }
            leftWasHidden = false
        } else {
            leftWasHidden = true
        }
    }

    // C1-continuous upward momentum settle when page-jump popover collapses back into center anchor.
    val centerLandScale = remember { Animatable(1f) }
    val centerLandOffsetY = remember { Animatable(0f) }
    var centerWasHidden by remember { mutableStateOf(false) }
    val centerLanded by remember(centerVisibilityProvider) {
        derivedStateOf { centerVisibilityProvider() >= 0.15f }
    }
    LaunchedEffect(centerLanded, powerSave) {
        if (centerLanded) {
            if (centerWasHidden && !powerSave) {
                kotlinx.coroutines.coroutineScope {
                    launch {
                        centerLandScale.snapTo(1f)
                        centerLandScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.56f, stiffness = 460f),
                            initialVelocity = -1.35f,
                        )
                    }
                    launch {
                        centerLandOffsetY.snapTo(0f)
                        centerLandOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                            initialVelocity = -92f,
                        )
                    }
                }
            } else {
                centerLandScale.snapTo(1f)
                centerLandOffsetY.snapTo(0f)
            }
            centerWasHidden = false
        } else {
            centerWasHidden = true
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp),
    ) {
        // Left: `⊞ 分类 ⌄` (or active category/ranking label, morphing seamlessly with VitroGlassMorphingPanel!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 3.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) onLeftPillPlaced(coords.boundsInRoot())
                }
                .graphicsLayer {
                    alpha = leftVisibilityProvider().coerceIn(0f, 1f)
                    val s = leftLandScale.value
                    scaleX = s
                    scaleY = s
                    translationX = leftLandOffsetX.value * density
                    translationY = leftLandOffsetY.value * density
                }
                .glassPressable(
                    onClick = onCategoryClick,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = isDarkGlass,
                )
                .padding(horizontal = 6.dp),
        ) {
            Icon(
                imageVector = if (categoryIsRanking) Icons.Rounded.LocalFireDepartment else Icons.Rounded.GridView,
                contentDescription = "分类",
                tint = leftTint,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = categoryLabel,
                color = leftTint,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(
                    13.sp,
                    if (categoryActive) FontWeight.Bold else FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(1.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = leftTint.copy(alpha = 0.72f),
                modifier = Modifier.size(15.dp),
            )
        }

        Box(
            modifier = Modifier
                .width(0.8.dp)
                .height(14.dp)
                .background(dividerColor),
        )

        // Center: Clean borderless `第 X 页 ⌄` quick page-jump trigger (NO nested grey box!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1.36f)
                .fillMaxHeight()
                .padding(horizontal = 4.dp, vertical = 3.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) onCenterPillPlaced(coords.boundsInRoot())
                }
                .graphicsLayer {
                    alpha = centerVisibilityProvider().coerceIn(0f, 1f)
                    val s = centerLandScale.value
                    scaleX = s
                    scaleY = s
                    translationY = centerLandOffsetY.value * density
                }
                .glassPressable(
                    onClick = onCenterClick,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    enabled = canJumpPage,
                    isDarkSurface = isDarkGlass,
                ),
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = isLoading,
                enter = androidx.compose.animation.expandHorizontally(
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                ) + fadeIn(tween(durationMillis = 140)),
                exit = androidx.compose.animation.shrinkHorizontally(
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                ) + fadeOut(tween(durationMillis = 140)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = accentTint,
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
            }
            Text(
                text = pageLabel,
                color = if (canJumpPage) accentTint else disabledText,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(
                    13.sp,
                    if (canJumpPage) FontWeight.Bold else FontWeight.Medium,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            if (canJumpPage) {
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "快速跳页",
                    tint = accentTint.copy(alpha = 0.78f),
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .width(0.8.dp)
                .height(14.dp)
                .background(dividerColor),
        )

        // Right: `下一页 ›`
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 3.dp)
                .glassPressable(
                    onClick = onNextPage,
                    enabled = canGoNext,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = isDarkGlass,
                ),
        ) {
            Text(
                text = "下一页",
                color = if (canGoNext) activeText else disabledText,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.sp, FontWeight.SemiBold),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "下一页",
                tint = if (canGoNext) activeText else disabledText,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

/**
 * Scheme 3A — 44dp Apple iOS 26 Liquid Glass Browse Capsule (`⊞ 分类 ⌄ | 第 1 页 ⌄ | 下一页 ›`),
 * matching Shelf's 44dp segmented capsule height & isolated Vitro backdrop architecture 1:1.
 */
@Composable
internal fun ComicLiquidPaginationBar(
    currentPage: Int,
    maxPage: Int?,
    hasNextPage: Boolean,
    isLoading: Boolean,
    palette: AppPalette,
    backdrop: io.github.itshedimisawi.vitro.GlassBackdrop?,
    suspendBlur: Boolean,
    categoryLabel: String = "分类",
    categoryActive: Boolean = false,
    categoryIsRanking: Boolean = false,
    leftVisibilityProvider: () -> Float = { 1f },
    centerVisibilityProvider: () -> Float = { 1f },
    onLeftPillPlaced: (Rect) -> Unit = {},
    onCategoryClick: () -> Unit,
    onNextPage: () -> Unit,
    onCenterPillPlaced: (Rect) -> Unit,
    onCenterClick: () -> Unit,
) {
    val readingStyle = LocalReadingStyle.current
    val isolatedTrackBackdrop = rememberIsolatedVitroBackdrop(backdrop)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(44.dp),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    syncVitroBackdropCoordinates(from = backdrop, to = isolatedTrackBackdrop)
                }
                .ios27GlassSurface(
                    shape = CircleShape,
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = isolatedTrackBackdrop,
                    isInteractive = false,
                    showContrastBorder = false,
                    suspendVitroBlur = suspendBlur,
                    showFingerHighlight = false,
                ),
        )
        ComicPaginationBarInnerContent(
            currentPage = currentPage,
            maxPage = maxPage,
            hasNextPage = hasNextPage,
            isLoading = isLoading,
            palette = palette,
            categoryLabel = categoryLabel,
            categoryActive = categoryActive,
            categoryIsRanking = categoryIsRanking,
            leftVisibilityProvider = leftVisibilityProvider,
            centerVisibilityProvider = centerVisibilityProvider,
            onLeftPillPlaced = onLeftPillPlaced,
            onCategoryClick = onCategoryClick,
            onNextPage = onNextPage,
            onCenterPillPlaced = onCenterPillPlaced,
            onCenterClick = onCenterClick,
        )
    }
}

/**
 * Scheme A High-Frost Tabbed Category & Ranking Liquid Glass panel hosted inside [VitroGlassMorphingPanel]:
 * - Top row: Spring-gliding segmented rail (`排行` | `主题`) + right-aligned `✦ 发现` reset pill;
 * - Ranking Tab: Directly renders the source's dynamic `optionList` (Komiic `月/综合`, JM `总/月/周/日排行`,
 *   CopyManga `男频/女频 + 上升最快/最近7天/最近30天/总榜单`), zero extra 3rd row on the main grid!
 * - Theme Tab: High-contrast elevated white/frosted 4-column tag chips (+ active theme sort options if any).
 * - Tapping any item immediately applies and shrinks the panel cleanly back into the left-slot anchor text!
 */
@Composable
internal fun OnlineComicCategoryMorphPanelContent(
    source: VeneraSourceRecord,
    schema: VeneraCategorySchema?,
    isLoadingSchema: Boolean,
    activeCategory: ActiveTagCategoryState?,
    palette: AppPalette,
    accentTint: Color,
    onSelectDefaultExplore: () -> Unit,
    onSelectRankingWithOptions: (rankingItem: VeneraCategoryItem?, isDedicated: Boolean, selectedOptions: List<String>) -> Unit,
    onSelectCategoryItem: (item: VeneraCategoryItem, selectedOptions: List<String>?) -> Unit,
) {
    val isDark = !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val haptics = LocalHapticFeedback.current
    val dividerColor = palette.text.copy(alpha = if (isDark) 0.10f else 0.075f)
    // Open borderless translucent pills (NO "大框套小框" solid white boxes inside glass panel!)
    val chipFillIdle = if (isDark) Color.White.copy(alpha = 0.085f) else Color.Black.copy(alpha = 0.055f)
    val chipFillActive = accentTint.copy(alpha = if (isDark) 0.24f else 0.15f)
    val chipBorderActive = accentTint.copy(alpha = if (isDark) 0.50f else 0.40f)
    val chipTextIdle = if (isDark) Color(0xFFEEF1F8) else Color(0xFF1F222A)
    val chipShape = remember { RoundedCornerShape(11.dp) }

    val promotedRankingItem = remember(schema) {
        schema?.parts?.firstNotNullOfOrNull { part ->
            part.items.firstOrNull { isRankingLabel(it.label) || isRankingLabel(it.displayLabel) }
        }
    }
    val hasRankingEntry = promotedRankingItem != null || schema?.supportsDedicatedRanking == true
    val isDedicatedRanking = promotedRankingItem == null && schema?.supportsDedicatedRanking == true
    val rankingOptionGroups = remember(schema, promotedRankingItem, isDedicatedRanking) {
        when {
            promotedRankingItem != null -> schema?.activeOptionGroupsFor(promotedRankingItem.label).orEmpty()
            isDedicatedRanking && schema != null && schema.rankingOptions.isNotEmpty() ->
                listOf(VeneraCategoryOptionGroup(options = schema.rankingOptions))
            else -> emptyList()
        }
    }
    val remainingParts = remember(schema, promotedRankingItem) {
        schema?.parts?.mapNotNull { part ->
            val filtered = if (promotedRankingItem != null) {
                part.items.filterNot { it.label == promotedRankingItem.label && it.param == promotedRankingItem.param }
            } else {
                part.items
            }
            if (filtered.isEmpty()) null else part.copy(items = filtered)
        }.orEmpty()
    }
    val hasThemeParts = remainingParts.isNotEmpty()
    val isDefaultActive = activeCategory == null
    val isRankingActive = activeCategory != null && (
        activeCategory.isDedicatedRanking ||
            (promotedRankingItem != null && activeCategory.category == promotedRankingItem.label)
        )
    val activeThemeCat = activeCategory?.takeIf { !isRankingActive && it.sourceKey == source.key }

    // Initial tab: show 主题 if currently in a Theme; otherwise 排行 (when available) or 主题
    var selectedTab by remember(source.key, hasRankingEntry, hasThemeParts) {
        mutableIntStateOf(
            when {
                activeThemeCat != null && hasThemeParts -> 1
                hasRankingEntry -> 0
                else -> 1
            },
        )
    }
    LaunchedEffect(activeCategory?.category, hasRankingEntry, hasThemeParts) {
        if (activeThemeCat != null && hasThemeParts) {
            selectedTab = 1
        } else if (isRankingActive && hasRankingEntry) {
            selectedTab = 0
        }
    }

    val currentRankingSelectedOpts = remember(activeCategory, isRankingActive, rankingOptionGroups) {
        if (isRankingActive && activeCategory != null && activeCategory.selectedOptions.size == rankingOptionGroups.size) {
            activeCategory.selectedOptions
        } else {
            rankingOptionGroups.map { it.options.firstOrNull()?.value.orEmpty() }
        }
    }

    val catTabBounds = remember(hasRankingEntry, hasThemeParts) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val catIndLeft = remember { Animatable(0f) }
    val catIndWidth = remember { Animatable(0f) }
    var catIndInit by remember { mutableStateOf(false) }
    LaunchedEffect(selectedTab, hasRankingEntry, hasThemeParts, powerSave) {
        if (!hasRankingEntry || !hasThemeParts) return@LaunchedEffect
        snapshotFlow { catTabBounds[selectedTab] }.collectLatest { bounds ->
            if (bounds == null || bounds.second <= 0f) return@collectLatest
            val (tLeft, tW) = bounds
            val barW = (tW * 0.72f).coerceIn(20f, tW)
            val barLeft = tLeft + (tW - barW) * 0.5f
            if (!catIndInit || powerSave) {
                catIndLeft.snapTo(barLeft)
                catIndWidth.snapTo(barW)
                catIndInit = true
            } else {
                kotlinx.coroutines.coroutineScope {
                    launch { catIndLeft.animateTo(barLeft, spring(dampingRatio = 0.76f, stiffness = 440f)) }
                    launch { catIndWidth.animateTo(barW, spring(dampingRatio = 0.76f, stiffness = 440f)) }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        // Scheme B2: Borderless open-canvas underline Tab bar (1:1 OnlineComicDetailPage style — ZERO box-in-box!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = dividerColor,
                        start = androidx.compose.ui.geometry.Offset(0f, size.height - 0.5.dp.toPx()),
                        end = androidx.compose.ui.geometry.Offset(size.width, size.height - 0.5.dp.toPx()),
                        strokeWidth = 0.7.dp.toPx(),
                    )
                    if (hasRankingEntry && hasThemeParts && catIndInit && catIndWidth.value > 1f) {
                        val hPx = 2.4.dp.toPx()
                        drawRoundRect(
                            color = accentTint,
                            topLeft = androidx.compose.ui.geometry.Offset(catIndLeft.value, size.height - hPx),
                            size = androidx.compose.ui.geometry.Size(catIndWidth.value, hPx),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(hPx * 0.5f, hPx * 0.5f),
                        )
                    }
                },
        ) {
            if (hasRankingEntry && hasThemeParts) {
                listOf("排行", "主题").forEachIndexed { tabIdx, tabLabel ->
                    if (tabIdx > 0) Spacer(modifier = Modifier.width(20.dp))
                    val isSel = selectedTab == tabIdx
                    val tabColor by animateColorAsState(
                        targetValue = if (isSel) palette.text else palette.muted,
                        animationSpec = tween(durationMillis = 160),
                        label = "catPanelTabText",
                    )
                    Text(
                        text = tabLabel,
                        color = tabColor,
                        fontSize = 14.5.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1,
                        modifier = Modifier
                            .onPlaced { coords ->
                                catTabBounds[tabIdx] = coords.positionInParent().x to coords.size.width.toFloat()
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (selectedTab != tabIdx) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedTab = tabIdx
                                }
                            }
                            .padding(top = 4.dp, bottom = 11.dp),
                    )
                }
            } else {
                Text(
                    text = "${source.name.displayAppZh()} · ${if (hasRankingEntry) "排行" else "分类"}",
                    color = chipTextIdle,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 4.dp, bottom = 11.dp),
                )
            }

            if (hasRankingEntry && hasThemeParts) {
                Spacer(modifier = Modifier.weight(1f))
            }

            // Borderless lightweight text reset action (ZERO nested capsule!)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onSelectDefaultExplore,
                    )
                    .padding(top = 4.dp, bottom = 11.dp, start = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = if (isDefaultActive) accentTint else accentTint.copy(alpha = 0.85f),
                    modifier = Modifier.size(13.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isDefaultActive) "发现中" else "恢复发现",
                    color = if (isDefaultActive) accentTint else accentTint.copy(alpha = 0.88f),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (isLoadingSchema) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        repeat(4) {
                            OnlineComicShimmerBlock(
                                palette = palette,
                                shape = chipShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp),
                            )
                        }
                    }
                }
            }
        } else {
            val effectiveTab = when {
                hasRankingEntry && hasThemeParts -> selectedTab
                hasRankingEntry -> 0
                else -> 1
            }
            AnimatedContent(
                targetState = effectiveTab,
                transitionSpec = {
                    val dir = if (targetState >= initialState) 1 else -1
                    (slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { (it * 0.14f * dir).roundToInt() } +
                        fadeIn(tween(170))) togetherWith
                        (slideOutHorizontally(tween(170, easing = FastOutSlowInEasing)) { (-it * 0.10f * dir).roundToInt() } +
                            fadeOut(tween(130)))
                },
                label = "catPanelTabContent",
            ) { tab ->
                val tabScrollState = rememberScrollState()
                val tabOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)
                // Unified with Shelf Series (`ScrollEdgeTokens.SheetTop`): whenever content can
                // still scroll past an edge (even by a few dp), that edge stays at full 1.0f
                // strength so the 6dp inset reaches pure alpha=0 with zero hard clip; keep the
                // AGSL effect mounted and ease 0f <-> 1f smoothly when reaching the exact ends.
                val topEdgeStrength by animateFloatAsState(
                    targetValue = if (tabScrollState.canScrollBackward) 1f else 0f,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    label = "catPanelTopEdgeStrength",
                )
                val bottomEdgeStrength by animateFloatAsState(
                    targetValue = if (tabScrollState.canScrollForward) 1f else 0f,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    label = "catPanelBottomEdgeStrength",
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                CompositionLocalProvider(LocalOverscrollFactory provides null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 264.dp)
                        .clipToBounds()
                        .unifiedScrollEdgeBlurFade(
                            enableTop = true,
                            topFadeStart = ScrollEdgeTokens.SheetTop.topFadeStart,
                            topFadeEnd = 30.dp,
                            enableBottom = true,
                            bottomFadeSpan = ScrollEdgeTokens.SheetTop.bottomFadeSpan,
                            bottomFadeInset = ScrollEdgeTokens.SheetTop.bottomFadeInset,
                            maxBlur = ScrollEdgeTokens.SheetTop.maxBlur,
                            enabled = true,
                            topStrengthProvider = { topEdgeStrength },
                            bottomStrengthProvider = { bottomEdgeStrength },
                            keepEffectMounted = true,
                        )
                        .then(tabOverscrollMod)
                        .verticalScroll(tabScrollState)
                        .padding(top = 6.dp, bottom = 12.dp),
                ) {
                    if (tab == 0 && hasRankingEntry) {
                        if (rankingOptionGroups.isNotEmpty()) {
                            Text(
                                text = "${source.name.displayAppZh()} · 选择榜单维度",
                                color = palette.muted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 10.dp),
                            )
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                rankingOptionGroups.forEachIndexed { groupIdx, group ->
                                    if (group.options.isEmpty()) return@forEachIndexed
                                    val selectedVal = currentRankingSelectedOpts.getOrNull(groupIdx)
                                    val perRow = when {
                                        group.options.size <= 2 -> group.options.size
                                        group.options.size <= 4 -> group.options.size
                                        else -> 4
                                    }.coerceAtLeast(1)
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        group.options.chunked(perRow).forEach { rowOpts ->
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                rowOpts.forEach { opt ->
                                                    val isOptActive = isRankingActive && opt.value == selectedVal
                                                    val isDraftSelected = !isRankingActive && opt.value == selectedVal
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(38.dp)
                                                            .clip(chipShape)
                                                            .background(if (isOptActive) chipFillActive else chipFillIdle)
                                                            .then(
                                                                if (isOptActive) {
                                                                    Modifier.border(0.9.dp, chipBorderActive, chipShape)
                                                                } else if (isDraftSelected) {
                                                                    Modifier.border(0.6.dp, accentTint.copy(alpha = 0.24f), chipShape)
                                                                } else {
                                                                    Modifier
                                                                },
                                                            )
                                                            .glassPressable(
                                                                onClick = {
                                                                    val nextOpts = currentRankingSelectedOpts.toMutableList()
                                                                    if (groupIdx in nextOpts.indices) {
                                                                        nextOpts[groupIdx] = opt.value
                                                                    }
                                                                    onSelectRankingWithOptions(
                                                                        promotedRankingItem,
                                                                        isDedicatedRanking,
                                                                        nextOpts,
                                                                    )
                                                                },
                                                                shape = chipShape,
                                                                tier = GlassPressTier.CapsuleItem,
                                                                isDarkSurface = isDark,
                                                            )
                                                            .padding(horizontal = 8.dp),
                                                    ) {
                                                        Text(
                                                            text = opt.text.displayAppZh(),
                                                            color = if (isOptActive) accentTint else chipTextIdle,
                                                            fontSize = 13.sp,
                                                            fontWeight = if (isOptActive) FontWeight.Bold else FontWeight.SemiBold,
                                                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                                repeat(perRow - rowOpts.size) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Source has a ranking category with no optionList: single direct launch card
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(chipShape)
                                    .background(if (isRankingActive) chipFillActive else chipFillIdle)
                                    .then(
                                        if (isRankingActive) {
                                            Modifier.border(0.9.dp, chipBorderActive, chipShape)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .glassPressable(
                                        onClick = {
                                            onSelectRankingWithOptions(
                                                promotedRankingItem,
                                                isDedicatedRanking,
                                                emptyList(),
                                            )
                                        },
                                        shape = chipShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        isDarkSurface = isDark,
                                    ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = accentTint,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "进入${promotedRankingItem?.displayLabel?.displayAppZh() ?: "排行榜"}",
                                    color = if (isRankingActive) accentTint else chipTextIdle,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    } else if (hasThemeParts) {
                        // If a theme is active and has sort/status optionGroups, show compact sort pills at top
                        if (activeThemeCat != null && activeThemeCat.optionGroups.isNotEmpty()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp),
                            ) {
                                Text(
                                    text = "当前「${activeThemeCat.displayLabel.displayAppZh()}」筛选",
                                    color = palette.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                activeThemeCat.optionGroups.forEachIndexed { gIdx, grp ->
                                    val curVal = activeThemeCat.selectedOptions.getOrNull(gIdx)
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                    ) {
                                        grp.options.forEach { opt ->
                                            val sel = opt.value == curVal
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .height(30.dp)
                                                    .clip(CircleShape)
                                                    .background(if (sel) chipFillActive else chipFillIdle)
                                                    .then(
                                                        if (sel) {
                                                            Modifier.border(0.9.dp, chipBorderActive, CircleShape)
                                                        } else {
                                                            Modifier
                                                        },
                                                    )
                                                    .glassPressable(
                                                        onClick = {
                                                            val nextOpts = activeThemeCat.selectedOptions.toMutableList()
                                                            if (gIdx in nextOpts.indices) nextOpts[gIdx] = opt.value
                                                            onSelectCategoryItem(
                                                                VeneraCategoryItem(
                                                                    label = activeThemeCat.category,
                                                                    displayLabel = activeThemeCat.displayLabel,
                                                                    param = activeThemeCat.param,
                                                                ),
                                                                nextOpts,
                                                            )
                                                        },
                                                        shape = CircleShape,
                                                        tier = GlassPressTier.CapsuleItem,
                                                        isDarkSurface = isDark,
                                                    )
                                                    .padding(horizontal = 12.dp),
                                            ) {
                                                Text(
                                                    text = opt.text.displayAppZh(),
                                                    color = if (sel) accentTint else chipTextIdle,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .height(0.6.dp)
                                    .background(dividerColor),
                            )
                        }

                        remainingParts.forEachIndexed { partIdx, part ->
                            if (partIdx > 0) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(0.6.dp)
                                        .background(dividerColor),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            if (part.name.isNotBlank() && (remainingParts.size > 1 || part.name.displayAppZh() != "主题")) {
                                Text(
                                    text = part.name.displayAppZh(),
                                    color = palette.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                            // Adaptive FlowRow pure-typography grid: short labels pack ~5/row while
                            // longer labels (e.g. 「每周必看」「禁漫汉化」) expand naturally with zero ellipsis truncation.
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                part.items.forEach { item ->
                                    val selected = activeThemeCat != null && activeThemeCat.category == item.label
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 54.dp)
                                            .height(34.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (selected) {
                                                    Modifier
                                                        .background(chipFillActive, CircleShape)
                                                        .border(0.9.dp, chipBorderActive, CircleShape)
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .glassPressable(
                                                onClick = { onSelectCategoryItem(item, null) },
                                                shape = CircleShape,
                                                tier = GlassPressTier.CapsuleItem,
                                                isDarkSurface = isDark,
                                            )
                                            .padding(horizontal = 11.dp),
                                    ) {
                                        Text(
                                            text = item.displayLabel.displayAppZh(),
                                            color = if (selected) accentTint else chipTextIdle.copy(alpha = 0.88f),
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "当前书源未提供分类目录",
                            color = palette.muted,
                            fontSize = 12.5.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                        )
                    }
                }
                }
                }
            }
        }
    }
}

/** 1:1 clone of [ShelfSwitcherMorphRow] (`ShelfDialogs.kt:3042`) for Comic top-left `VitroGlassMorphingPanel`. */
@Composable
internal fun ComicSourceMorphRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    palette: AppPalette,
    accentColor: Color,
    tintOverride: Color = Color.Unspecified,
    onClick: () -> Unit,
) {
    val isLight = palette.isLight
    val contentTint = when {
        tintOverride != Color.Unspecified -> tintOverride
        selected -> accentColor
        else -> palette.text.copy(alpha = if (isLight) 0.88f else 0.92f)
    }
    val rowBg = if (selected) {
        palette.primary.copy(alpha = if (isLight) 0.09f else 0.16f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .defaultMinSize(minHeight = 42.dp)
            .glassPressable(
                onClick = onClick,
                shape = RoundedCornerShape(14.dp),
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = !isLight,
            )
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentTint,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = contentTint,
            fontSize = 14.5.sp,
            fontWeight = if (selected || tintOverride != Color.Unspecified) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
