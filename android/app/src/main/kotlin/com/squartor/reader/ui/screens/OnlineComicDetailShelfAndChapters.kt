package com.squartor.reader.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.squartor.reader.HERO_GEOMETRY_SIZE
import com.squartor.reader.HERO_PREBAKED_SHADOW_SPREAD_MULTIPLIER
import com.squartor.reader.HeroBackdropPrebakedShadowLayer
import com.squartor.reader.HeroDynamicCoverRectShape
import com.squartor.reader.HeroFrameGeometry
import com.squartor.reader.HeroGeo
import com.squartor.reader.HeroMotionSpec
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.computeHeroCardSize
import com.squartor.reader.computeHeroCoverBoxFrameState
import com.squartor.reader.computeNonSeamlessHeroCoverAlpha
import com.squartor.reader.computeNonSeamlessLoadingAwareCoverAlpha
import com.squartor.reader.computeNonSeamlessReaderContentAlpha
import com.squartor.reader.heroFlightLerpFloat
import com.squartor.reader.heroFlightSmoothstep01
import com.squartor.reader.resolveHeroShadowVisibility
import com.squartor.reader.resolveHeroSlotShadowConfig
import com.squartor.reader.toPreUploadedHardwareOrSelf
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.comic.VeneraComicChapter
import com.squartor.reader.comic.VeneraComicComment
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.toSoftwareReadableOrSelf
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootModalHost
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Ultra-lightweight skippable chapter tile leaf composable:
 * replaces 3x per-tile `animateColorAsState` + per-tile `glassPressable` (250 Animatables &
 * 50 CoroutineScopes per 50-chapter page) with zero-Animatable tactile press scaling.
 */
@Composable
internal fun OnlineComicChapterTile(
    ch: VeneraComicChapter,
    resolvedChIdx: Int,
    summaryKey: String,
    isCurrent: Boolean,
    heroSettled: Boolean,
    accentOnGlass: Color,
    textColorNormal: Color,
    chipGlassBg: Color,
    rimCol: Color,
    tileCurrentFill: Color,
    tileActiveBg: Color,
    tileActiveBorder: Color,
    heroAnnotationSlotAlpha: (String) -> Float,
    onMeasuredBounds: (Int, Rect) -> Unit,
    onTileClick: (Int, Rect?, com.squartor.reader.ui.glass.AnnotationHeroCardSpec) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tileHeroKey = "comic_chapter_${summaryKey}_${resolvedChIdx}"
    val rawLabel = ch.title.ifBlank { "第 ${ch.index + 1} 话" }
    val tileLabel = rawLabel.displayAppZh()
    val tileBoundsRef = remember(tileHeroKey) { arrayOf<Rect?>(null) }
    val interactionSource = remember(tileHeroKey) { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val tileShape = remember { RoundedCornerShape(13.dp) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(41.dp)
            .onGloballyPositioned { coords ->
                if (heroSettled && coords.isAttached) {
                    val bounds = coords.boundsInRoot()
                    tileBoundsRef[0] = bounds
                    onMeasuredBounds(resolvedChIdx, bounds)
                }
            }
            .graphicsLayer {
                alpha = heroAnnotationSlotAlpha(tileHeroKey).coerceIn(0f, 1f)
                val s = if (isPressed) 0.965f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(tileShape)
            .background(if (isCurrent) tileCurrentFill else chipGlassBg, tileShape)
            .border(
                width = if (isCurrent) 0.9.dp else 0.6.dp,
                color = if (isCurrent) tileActiveBorder else rimCol,
                shape = tileShape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                val tileSpec = com.squartor.reader.ui.glass.AnnotationHeroCardSpec(
                    key = tileHeroKey,
                    cardBgColor = tileActiveBg,
                    cardBorderColor = tileActiveBorder,
                    showBorder = true,
                    borderWidthDp = 0.9.dp,
                    cornerDp = 13.dp,
                    centerContentVertically = true,
                    renderContent = {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(tileActiveBg, tileShape)
                                .padding(horizontal = 8.dp),
                        ) {
                            Text(
                                text = tileLabel,
                                color = accentOnGlass,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    },
                )
                onTileClick(resolvedChIdx, tileBoundsRef[0], tileSpec)
            }
            .padding(horizontal = 8.dp),
    ) {
        Text(
            text = tileLabel,
            color = if (isCurrent) accentOnGlass else textColorNormal,
            fontSize = 12.5.sp,
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Registers the live chapter-tile close target for Detail launched underneath Reader.
 *
 * This intentionally lives outside [OnlineComicDetailFullScreenContent]: keeping the conditional
 * effect inline pushed that very large Compose method over the DEX register budget and produced
 * an Android runtime `VerifyError` when the Detail class was first loaded.
 */
@Composable
internal fun OnlineComicDetailChapterCloseRetargetRegistration(
    flipHost: HomeSearchFlipHost?,
    launchedOverReader: Boolean,
    summaryKey: String,
    deterministicHeroBookId: String,
    visibleChapters: List<VeneraComicChapter>,
    chapterIndexLookup: Map<Pair<String, String>, Int>,
    chapterTileBoundsMap: Map<Int, Rect>,
    topVisibleThresholdPx: Float,
    windowHeightPx: Float,
    accent: Color,
    accentOnGlass: Color,
    canvasBg: Color,
    isDark: Boolean,
) {
    val latestVisibleChapters by rememberUpdatedState(visibleChapters)
    val latestChapterIndexLookup by rememberUpdatedState(chapterIndexLookup)
    val latestAccent by rememberUpdatedState(accent)
    val latestAccentOnGlass by rememberUpdatedState(accentOnGlass)
    val latestCanvasBg by rememberUpdatedState(canvasBg)
    val latestIsDark by rememberUpdatedState(isDark)

    if (flipHost == null || launchedOverReader) return

    DisposableEffect(flipHost, summaryKey, deterministicHeroBookId) {
        val resolver: (String, Int) -> Pair<Rect, com.squartor.reader.ui.glass.AnnotationHeroCardSpec>? =
            { closingBookId, closingChIdx ->
                if (closingBookId != deterministicHeroBookId || closingChIdx < 0) {
                    null
                } else {
                    val chapter = latestVisibleChapters.firstOrNull { ch ->
                        (latestChapterIndexLookup[ch.id to ch.title] ?: ch.index) == closingChIdx
                    }
                    val rect = chapter?.let { chapterTileBoundsMap[closingChIdx] }
                    val isOnScreen = rect != null &&
                        rect.width >= 16f &&
                        rect.height >= 16f &&
                        rect.bottom > topVisibleThresholdPx &&
                        rect.top < windowHeightPx - 8f
                    if (chapter != null && isOnScreen && rect != null) {
                        val tileHeroKey = "comic_chapter_${summaryKey}_${closingChIdx}"
                        val rawTileLabel = chapter.title.ifBlank { "第 ${chapter.index + 1} 话" }
                        val darkNow = latestIsDark
                        val accentNow = latestAccent
                        val accentOnGlassNow = latestAccentOnGlass
                        val tileActiveBg = accentNow
                            .copy(alpha = if (darkNow) 0.24f else 0.14f)
                            .compositeOver(latestCanvasBg)
                        val tileActiveBorder = accentNow.copy(alpha = if (darkNow) 0.56f else 0.42f)
                        val spec = com.squartor.reader.ui.glass.AnnotationHeroCardSpec(
                            key = tileHeroKey,
                            cardBgColor = tileActiveBg,
                            cardBorderColor = tileActiveBorder,
                            showBorder = true,
                            borderWidthDp = 0.9.dp,
                            cornerDp = 13.dp,
                            centerContentVertically = true,
                            renderContent = {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(tileActiveBg, RoundedCornerShape(13.dp))
                                        .padding(horizontal = 8.dp),
                                ) {
                                    Text(
                                        text = rawTileLabel.displayAppZh(),
                                        color = accentOnGlassNow,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            },
                        )
                        rect to spec
                    } else {
                        null
                    }
                }
            }
        flipHost.resolveLiveDetailChapterCloseTarget = resolver
        onDispose {
            if (flipHost.resolveLiveDetailChapterCloseTarget === resolver) {
                flipHost.resolveLiveDetailChapterCloseTarget = null
            }
        }
    }
}

internal class DetailMorphRectOutlineShape(
    private val left: Float,
    private val top: Float,
    private val right: Float,
    private val bottom: Float,
    private val cornerPx: Float,
) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val r = right.coerceAtLeast(left + 1f)
        val b = bottom.coerceAtLeast(top + 1f)
        val c = cornerPx.coerceIn(0f, minOf(r - left, b - top) * 0.5f)
        return androidx.compose.ui.graphics.Outline.Rounded(
            androidx.compose.ui.geometry.RoundRect(
                left = left,
                top = top,
                right = r,
                bottom = b,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(c, c),
            ),
        )
    }
}

@Composable
internal fun OnlineComicDetailHeroCoverFlightLayer(
    startRect: Rect,
    endRect: Rect,
    heroProgressProvider: () -> Float,
    auraPrimary: Color,
    isDark: Boolean,
    coverBmp: Bitmap?,
) {
    // 100% GPU-driven graphicsLayer flight: ZERO Compose recomposition or re-layout at 120Hz!
    val density = LocalDensity.current
    val endW = endRect.width.coerceAtLeast(1f)
    val endH = endRect.height.coerceAtLeast(1f)
    val endWidthDp = with(density) { endW.toDp() }
    val endHeightDp = with(density) { endH.toDp() }
    val coverShape = remember { RoundedCornerShape(16.dp) }

    Box(
        modifier = Modifier
            .size(width = endWidthDp, height = endHeightDp)
            .graphicsLayer {
                val pFlight = heroProgressProvider().coerceIn(0f, 1f)
                val curLeft = lerp(startRect.left, endRect.left, pFlight)
                val curTop = lerp(startRect.top, endRect.top, pFlight)
                val curW = lerp(startRect.width, endW, pFlight).coerceAtLeast(1f)
                val curH = lerp(startRect.height, endH, pFlight).coerceAtLeast(1f)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                translationX = curLeft
                translationY = curTop
                scaleX = curW / endW
                scaleY = curH / endH
                shadowElevation = lerp(4f, 20f, pFlight).dp.toPx()
                ambientShadowColor = auraPrimary.copy(alpha = 0.42f * pFlight)
                spotShadowColor = auraPrimary.copy(alpha = 0.46f * pFlight)
                shape = coverShape
                clip = true
            }
            .background(if (isDark) Color(0xFF1F222D) else Color(0xFFE9ECF2)),
    ) {
        if (coverBmp != null && !coverBmp.isRecycled) {
            Image(
                bitmap = coverBmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnlineComicMultiShelfSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    comicTitle: String,
    comicMeta: String,
    coverBitmap: Bitmap?,
    auraColor: Color,
    palette: AppPalette,
    backdrop: io.github.itshedimisawi.vitro.GlassBackdrop?,
    libraryBooks: List<BookEntry>,
    availableShelves: List<String>,
    existingBook: BookEntry?,
    onCreateShelf: (String) -> Unit,
    onConfirm: (includeDefaultShelf: Boolean, customShelves: Set<String>) -> Unit,
) {
    val isDark = !palette.isLight
    val haptics = LocalHapticFeedback.current
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val primarySolidBg = if (palette.isLight) palette.primary else lerpColor(palette.primary, Color.White, 0.10f)
    val dividerColor = palette.text.copy(alpha = if (isDark) 0.10f else 0.075f)
    val closeBtnBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val unselectedChipBg = if (isDark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.052f)
    val unselectedChipBorder = if (isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.09f)
    val selectedChipBg = accent.copy(alpha = if (isDark) 0.22f else 0.14f)
    val selectedChipBorder = accent.copy(alpha = if (isDark) 0.54f else 0.40f)

    var includeDefaultShelf by remember { mutableStateOf(true) }
    var selectedCustomShelves by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showNewShelfInput by remember { mutableStateOf(false) }
    var newShelfDraft by remember { mutableStateOf("") }
    val newShelfFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(showNewShelfInput) {
        if (showNewShelfInput) {
            kotlinx.coroutines.delay(80)
            runCatching { newShelfFocusRequester.requestFocus() }
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    LaunchedEffect(visible, existingBook?.id, existingBook?.shelfName, existingBook?.extraShelfNames) {
        if (visible) {
            includeDefaultShelf = true
            selectedCustomShelves = existingBook?.allCustomShelfNames ?: emptySet()
            showNewShelfInput = false
            newShelfDraft = ""
        }
    }

    val customShelfList = remember(availableShelves, selectedCustomShelves) {
        (availableShelves + selectedCustomShelves)
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != DEFAULT_SHELF_NAME }
            .distinct()
    }
    val selectedTotalCount = (if (includeDefaultShelf) 1 else 0) + selectedCustomShelves.size
    val isRemovingFromShelf = existingBook != null && selectedTotalCount == 0
    val canConfirm = selectedTotalCount > 0 || existingBook != null

    // Smoked Obsidian / Milky Frosted Liquid Glass tint (crisp readability + live Vitro blur, ZERO dirty grey!)
    val smokedSheetTint = remember(isDark, auraColor) {
        if (isDark) {
            lerpColor(Color(0xFF0E111A), auraColor, 0.08f).copy(alpha = 0.86f)
        } else {
            lerpColor(Color(0xFFF7F8FC), auraColor, 0.04f).copy(alpha = 0.88f)
        }
    }

    InWindowVitroBottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = 92f,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 20.dp,
        verticalPadding = 14.dp,
        preferOpaqueIosSheet = false,
        tintOverride = smokedSheetTint,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = spring(dampingRatio = 0.84f, stiffness = 440f))
                .imePadding(),
        ) {
            // Apple iOS 26 3-Part Header: true geometric center title (`ShelfDialogs.kt:2754-2831`)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(34.dp)
                        .glassPressable(
                            onClick = onDismiss,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = isDark,
                        )
                        .clip(CircleShape)
                        .background(closeBtnBg),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = palette.text,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = "加入书架",
                    color = palette.text,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.Center),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .height(34.dp)
                        .glassPressable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onConfirm(includeDefaultShelf, selectedCustomShelves)
                            },
                            enabled = canConfirm,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = isDark,
                        )
                        .clip(CircleShape)
                        .background(
                            when {
                                isRemovingFromShelf -> Color(0xFFEF4444)
                                canConfirm -> primarySolidBg
                                else -> closeBtnBg
                            },
                        )
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = if (isRemovingFromShelf) "移出" else "保存",
                        color = if (canConfirm) Color.White else palette.muted,
                        style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Compact Cover Preview Strip (Zero box-in-box, matching Shelf's Book Meta / Merge Series sheet!)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 46.dp, height = 64.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(9.dp),
                            ambientColor = auraColor.copy(alpha = 0.36f),
                            spotColor = auraColor.copy(alpha = 0.40f),
                        )
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isDark) Color(0xFF232734) else Color(0xFFE7EAF2))
                        .border(0.7.dp, Color.White.copy(alpha = if (isDark) 0.22f else 0.55f), RoundedCornerShape(9.dp)),
                ) {
                    if (coverBitmap != null && !coverBitmap.isRecycled) {
                        Image(
                            bitmap = coverBitmap.asImageBitmap(),
                            contentDescription = comicTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            tint = palette.muted.copy(alpha = 0.45f),
                            modifier = Modifier
                                .size(20.dp)
                                .align(Alignment.Center),
                        )
                    }
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = comicTitle,
                        color = palette.text,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (comicMeta.isNotBlank()) {
                        Text(
                            text = comicMeta,
                            color = palette.muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = when {
                            isRemovingFromShelf -> "点击右上角「移出」可从书架移除"
                            selectedTotalCount > 0 -> "已选 $selectedTotalCount 个书架"
                            else -> "请选择至少一个书架"
                        },
                        color = if (isRemovingFromShelf) Color(0xFFEF4444) else accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = dividerColor)
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "选择要放入的书架",
                color = palette.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Scheme 1A: Open-Canvas FlowRow Liquid Glass Capsule Chips (ZERO ugly dark boxes!)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                ShelfCapsuleChip(
                    title = "默认书架",
                    count = libraryBooks.size,
                    checked = includeDefaultShelf,
                    accent = accent,
                    selectedBg = selectedChipBg,
                    selectedBorder = selectedChipBorder,
                    unselectedBg = unselectedChipBg,
                    unselectedBorder = unselectedChipBorder,
                    palette = palette,
                    onToggle = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        includeDefaultShelf = !includeDefaultShelf
                    },
                )
                customShelfList.forEach { shelfName ->
                    val isChecked = shelfName in selectedCustomShelves
                    val count = remember(libraryBooks, shelfName) {
                        libraryBooks.count { it.belongsToCustomShelf(shelfName) }
                    }
                    ShelfCapsuleChip(
                        title = shelfName,
                        count = count,
                        checked = isChecked,
                        accent = accent,
                        selectedBg = selectedChipBg,
                        selectedBorder = selectedChipBorder,
                        unselectedBg = unselectedChipBg,
                        unselectedBorder = unselectedChipBorder,
                        palette = palette,
                        onToggle = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedCustomShelves = if (isChecked) {
                                selectedCustomShelves - shelfName
                            } else {
                                selectedCustomShelves + shelfName
                            }
                        },
                    )
                }
                if (!showNewShelfInput) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .glassPressable(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showNewShelfInput = true
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = isDark,
                            )
                            .clip(CircleShape)
                            .border(1.dp, selectedChipBorder, CircleShape)
                            .padding(horizontal = 14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "新建书架",
                            color = accent,
                            style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.sp, FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }
                }
            }

            // Inline 48dp Frosted Input Slot when "+ 新建书架" is tapped (smooth animated height transition!)
            AnimatedVisibility(
                visible = showNewShelfInput,
                enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
                modifier = Modifier.clipToBounds(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isDark) Color.White.copy(alpha = 0.088f) else Color.Black.copy(alpha = 0.055f))
                            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (newShelfDraft.isEmpty()) {
                                Text(
                                    text = "输入新书架名称",
                                    color = palette.muted.copy(alpha = 0.7f),
                                    fontSize = 14.sp,
                                )
                            }
                            BasicTextField(
                                value = newShelfDraft,
                                onValueChange = { newShelfDraft = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = palette.text,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                cursorBrush = SolidColor(accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        val clean = newShelfDraft.trim()
                                        if (clean.isNotEmpty() && clean != DEFAULT_SHELF_NAME) {
                                            onCreateShelf(clean)
                                            selectedCustomShelves = selectedCustomShelves + clean
                                            newShelfDraft = ""
                                            showNewShelfInput = false
                                        }
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(newShelfFocusRequester),
                            )
                        }
                        if (newShelfDraft.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { newShelfDraft = "" },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "清空",
                                    tint = palette.text.copy(alpha = 0.56f),
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                    val canCreate = newShelfDraft.trim().let { it.isNotEmpty() && it != DEFAULT_SHELF_NAME }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(48.dp)
                            .glassPressable(
                                onClick = {
                                    val clean = newShelfDraft.trim()
                                    if (clean.isNotEmpty() && clean != DEFAULT_SHELF_NAME) {
                                        onCreateShelf(clean)
                                        selectedCustomShelves = selectedCustomShelves + clean
                                        newShelfDraft = ""
                                        showNewShelfInput = false
                                    }
                                },
                                enabled = canCreate,
                                shape = RoundedCornerShape(16.dp),
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = isDark,
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (canCreate) primarySolidBg else closeBtnBg)
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(
                            text = "创建",
                            color = if (canCreate) Color.White else palette.muted,
                            style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }
                }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
internal fun ShelfCapsuleChip(
    title: String,
    count: Int,
    checked: Boolean,
    accent: Color,
    selectedBg: Color,
    selectedBorder: Color,
    unselectedBg: Color,
    unselectedBorder: Color,
    palette: AppPalette,
    onToggle: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .height(40.dp)
            .glassPressable(
                onClick = onToggle,
                shape = CircleShape,
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = !palette.isLight,
            )
            .clip(CircleShape)
            .background(if (checked) selectedBg else unselectedBg, CircleShape)
            .border(
                width = if (checked) 1.1.dp else 0.85.dp,
                color = if (checked) selectedBorder else unselectedBorder,
                shape = CircleShape,
            )
            .padding(horizontal = 14.dp),
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp),
            )
        }
        Text(
            text = title,
            color = if (checked) accent else palette.text,
            style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(
                13.5.sp,
                if (checked) FontWeight.Bold else FontWeight.Medium,
            ),
            maxLines = 1,
        )
        Text(
            text = "$count",
            color = if (checked) accent.copy(alpha = 0.78f) else palette.muted,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

