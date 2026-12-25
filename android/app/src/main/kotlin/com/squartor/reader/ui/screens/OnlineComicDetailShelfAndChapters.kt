package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraComicChapter
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

internal fun formatEditorialMangaChapterLabel(
    rawTitle: String,
    fallbackIndex: Int,
): String {
    val trimmed = rawTitle.trim()
    if (trimmed.isEmpty()) {
        return "第 ${fallbackIndex + 1} 话"
    }
    if (trimmed.all { it.isDigit() }) {
        return "第 $trimmed 话"
    }
    return trimmed
}

/**
 * Editorial two-column hairline chapter row (Plan 3: 0 border, 0 repetitive boxed tiles, 0 duplicate index):
 * displays clean chapter title separated by a subtle 0.5dp column hairline, with a crisp 3dp left
 * vertical accent bar and compact "在读" tag solely on the active chapter.
 */
@Composable
internal fun OnlineComicChapterTile(
    ch: VeneraComicChapter,
    resolvedChIdx: Int,
    summaryKey: String,
    isCurrent: Boolean,
    isRead: Boolean,
    showTopDivider: Boolean,
    dividerColor: Color,
    heroSettledProvider: () -> Boolean = { true },
    accentOnGlass: Color,
    textColorNormal: Color,
    tileActiveBg: Color,
    heroAnnotationSlotAlpha: (String) -> Float,
    onMeasuredBounds: (Int, Rect) -> Unit,
    onTileClick: (Int, Rect?, com.squartor.reader.ui.glass.AnnotationHeroCardSpec?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tileHeroKey = "comic_chapter_${summaryKey}_${resolvedChIdx}"
    val formattedTitle = remember(ch.title, ch.index) {
        formatEditorialMangaChapterLabel(ch.title, ch.index)
    }
    val tileLabel = formattedTitle.displayAppZh()
    val interactionSource = remember(tileHeroKey) { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressShape = remember { RoundedCornerShape(8.dp) }

    Box(
        modifier = modifier
            .height(48.dp)
            .onGloballyPositioned { coords ->
                if (heroSettledProvider() && coords.isAttached) {
                    val bounds = coords.boundsInRoot()
                    onMeasuredBounds(resolvedChIdx, bounds)
                }
            }
            .graphicsLayer {
                val s = if (isPressed) 0.97f else 1f
                scaleX = s
                scaleY = s
            }
            .background(
                color = if (isPressed) textColorNormal.copy(alpha = 0.06f) else Color.Transparent,
                shape = pressShape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                // Plan A: borderless editorial chapter row routes through cover Hero when the
                // top cover is visible on screen, or 100% solid native iOS Push when scrolled past.
                onTileClick(resolvedChIdx, null, null)
            },
    ) {
        if (showTopDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = dividerColor,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 2.dp),
        ) {
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(accentOnGlass),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = tileLabel,
                    color = accentOnGlass,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = androidx.compose.ui.text.TextStyle(
                        fontFeatureSettings = "tnum",
                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                    ),
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "在读",
                    color = accentOnGlass,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    style = androidx.compose.ui.text.TextStyle(
                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                    ),
                )
            } else {
                Text(
                    text = tileLabel,
                    color = if (isRead) textColorNormal.copy(alpha = 0.44f) else textColorNormal,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = androidx.compose.ui.text.TextStyle(
                        fontFeatureSettings = "tnum",
                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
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
                    if (chapter != null && isOnScreen) {
                        val tileHeroKey = "comic_chapter_${summaryKey}_${closingChIdx}"
                        val spec = com.squartor.reader.ui.glass.AnnotationHeroCardSpec(
                            key = tileHeroKey,
                            cardBgColor = Color.Transparent,
                            cardBorderColor = Color.Transparent,
                            showBorder = false,
                            borderWidthDp = 0.dp,
                            cornerDp = 16.dp,
                            centerContentVertically = true,
                            renderContent = {},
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
    backdrop: com.squartor.reader.ui.glass.GlassSceneBackdrop?,
    libraryBooks: List<BookEntry>,
    availableShelves: List<String>,
    existingBook: BookEntry?,
    onCreateShelf: (String) -> Unit,
    onConfirm: (includeDefaultShelf: Boolean, customShelves: Set<String>) -> Unit,
) {
    val isDark = !palette.isLight
    val haptics = LocalHapticFeedback.current
    val accent = com.squartor.reader.ui.glass.resolveAppleCrispAccentInk(palette, isDark)
    val primarySolidBg = com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(palette, isDark)
    val dividerColor = palette.text.copy(alpha = if (isDark) 0.10f else 0.075f)
    val closeBtnBg = if (isDark) Color(0xFF26272E).copy(alpha = 0.88f) else Color.White
    val unselectedChipBg = if (isDark) Color(0xFF23242B) else Color.White
    val unselectedChipBorder = Color.Transparent
    val selectedChipBg = if (isDark) Color(0xFF2E303A) else Color.White
    val selectedChipBorder = Color.Transparent

    var includeDefaultShelf by remember { mutableStateOf(true) }
    var selectedCustomShelves by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showNewShelfInput by remember { mutableStateOf(false) }
    var newShelfDraft by remember { mutableStateOf("") }
    val newShelfFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(showNewShelfInput) {
        if (showNewShelfInput) {
            kotlinx.coroutines.delay(150)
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

    // Pure neutral Smoked Obsidian / Milky Frosted Liquid Glass tint (zero ambient color wash)
    val smokedSheetTint = remember(isDark) {
        if (isDark) {
            Color(0xFF0E1016).copy(alpha = 0.88f)
        } else {
            Color(0xFFF6F7FA).copy(alpha = 0.90f)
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
        // InWindowVitroBottomSheetCore already applies single-source imePadding(); avoid double
        // imePadding here so the sheet lifts cleanly above the keyboard without pushing its header offscreen.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f)),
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
                        imageVector = SquartorIcons.Close,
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
                val dangerColor = com.squartor.reader.ui.theme.SquartorSurfaces.danger(palette.isLight)
                val confirmBtnBg by animateColorAsState(
                    targetValue = when {
                        isRemovingFromShelf -> dangerColor
                        canConfirm -> primarySolidBg
                        else -> closeBtnBg
                    },
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    label = "shelfSheetConfirmBg",
                )
                val confirmBtnTextColor by animateColorAsState(
                    targetValue = when {
                        isRemovingFromShelf -> Color.White
                        canConfirm -> com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(primarySolidBg)
                        else -> palette.muted
                    },
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    label = "shelfSheetConfirmInk",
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
                        .background(confirmBtnBg)
                        .padding(horizontal = 16.dp),
                ) {
                    AnimatedContent(
                        targetState = isRemovingFromShelf,
                        transitionSpec = {
                            (fadeIn(tween(190, delayMillis = 35, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.90f, animationSpec = tween(190, delayMillis = 35, easing = FastOutSlowInEasing)))
                                .togetherWith(
                                    fadeOut(tween(130, easing = FastOutSlowInEasing)) +
                                        scaleOut(targetScale = 0.90f, animationSpec = tween(130, easing = FastOutSlowInEasing)),
                                )
                                .using(SizeTransform(clip = false))
                        },
                        label = "shelfSheetConfirmLabel",
                    ) { removing ->
                        Text(
                            text = if (removing) "移出" else "保存",
                            color = confirmBtnTextColor,
                            style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }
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
                        .background(if (isDark) Color(0xFF232734) else Color(0xFFE7EAF2)),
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
                            imageVector = SquartorIcons.MenuBook,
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
                    val statusDangerColor = com.squartor.reader.ui.theme.SquartorSurfaces.danger(palette.isLight)
                    val statusColor by animateColorAsState(
                        targetValue = if (isRemovingFromShelf) statusDangerColor else accent,
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        label = "shelfSheetStatusColor",
                    )
                    val statusMessage = when {
                        isRemovingFromShelf -> "点击右上角「移出」可从书架移除"
                        selectedTotalCount > 0 -> "已选 $selectedTotalCount 个书架"
                        else -> "请选择至少一个书架"
                    }
                    AnimatedContent(
                        targetState = statusMessage,
                        transitionSpec = {
                            (fadeIn(tween(200, delayMillis = 30, easing = FastOutSlowInEasing)) +
                                slideInVertically(tween(200, delayMillis = 30, easing = FastOutSlowInEasing)) { it / 3 })
                                .togetherWith(
                                    fadeOut(tween(130, easing = FastOutSlowInEasing)) +
                                        slideOutVertically(tween(130, easing = FastOutSlowInEasing)) { -it / 3 },
                                )
                                .using(SizeTransform(clip = false))
                        },
                        label = "shelfSheetStatusText",
                    ) { msg ->
                        Text(
                            text = msg,
                            color = statusColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(thickness = 0.5.dp, color = dividerColor)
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
                    .animateContentSize(animationSpec = spring(dampingRatio = 0.82f, stiffness = 440f))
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
                    modifier = Modifier.animateFlowChipPlacement("default_shelf_chip"),
                    onToggle = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        includeDefaultShelf = !includeDefaultShelf
                    },
                )
                customShelfList.forEach { shelfName ->
                    key(shelfName) {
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
                            modifier = Modifier.animateFlowChipPlacement(shelfName),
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
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Smooth in-place morph between "+ 新建书架" pill and the inline 48dp frosted input bar.
            AnimatedContent(
                targetState = showNewShelfInput,
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 45, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.94f, animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f)))
                        .togetherWith(
                            fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                scaleOut(targetScale = 0.94f, animationSpec = tween(140, easing = FastOutSlowInEasing)),
                        )
                        .using(
                            SizeTransform(clip = false) { _, _ ->
                                spring(dampingRatio = 0.84f, stiffness = 400f)
                            },
                        )
                },
                label = "detailNewShelfMorph",
                modifier = Modifier.fillMaxWidth(),
            ) { editingNewShelf ->
                if (!editingNewShelf) {
                    Box(modifier = Modifier.fillMaxWidth()) {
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
                                .background(unselectedChipBg, CircleShape)
                                .padding(horizontal = 14.dp),
                        ) {
                            Icon(
                                imageVector = SquartorIcons.Add,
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
                } else {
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
                                .background(unselectedChipBg)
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
                                        fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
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
                            AnimatedVisibility(
                                visible = newShelfDraft.isNotEmpty(),
                                enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.75f, animationSpec = tween(150)),
                                exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.75f, animationSpec = tween(110)),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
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
                                            imageVector = SquartorIcons.Close,
                                            contentDescription = "清空",
                                            tint = palette.text.copy(alpha = 0.56f),
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }
                        }
                        val canCreate = newShelfDraft.trim().let { it.isNotEmpty() && it != DEFAULT_SHELF_NAME }
                        val createBtnBg by animateColorAsState(
                            targetValue = if (canCreate) primarySolidBg else closeBtnBg,
                            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                            label = "detailCreateShelfBg",
                        )
                        val createBtnInk by animateColorAsState(
                            targetValue = if (canCreate) {
                                com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(primarySolidBg)
                            } else {
                                palette.muted
                            },
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                            label = "detailCreateShelfInk",
                        )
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
                                .background(createBtnBg)
                                .padding(horizontal = 16.dp),
                        ) {
                            Text(
                                text = "创建",
                                color = createBtnInk,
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
internal fun Modifier.animateFlowChipPlacement(key: Any): Modifier {
    val anim = remember(key) { Animatable(Offset.Zero, Offset.VectorConverter) }
    val liveOffsetX = remember(key) { mutableFloatStateOf(0f) }
    val liveOffsetY = remember(key) { mutableFloatStateOf(0f) }
    val lastPosRef = remember(key) { arrayOf(Offset.Unspecified) }
    val animJobRef = remember(key) { arrayOfNulls<Job>(1) }
    val scope = rememberCoroutineScope()
    return this
        .onPlaced { coords ->
            val pos = coords.positionInParent()
            val prev = lastPosRef[0]
            lastPosRef[0] = pos
            if (prev != Offset.Unspecified) {
                val delta = prev - pos
                if (abs(delta.x) > 0.5f || abs(delta.y) > 0.5f) {
                    liveOffsetX.floatValue += delta.x
                    liveOffsetY.floatValue += delta.y
                    animJobRef[0]?.cancel()
                    animJobRef[0] = scope.launch {
                        val carryVel = anim.velocity
                        anim.snapTo(Offset(liveOffsetX.floatValue, liveOffsetY.floatValue))
                        anim.animateTo(
                            targetValue = Offset.Zero,
                            animationSpec = spring(
                                dampingRatio = 0.78f,
                                stiffness = 460f,
                                visibilityThreshold = Offset(0.5f, 0.5f),
                            ),
                            initialVelocity = carryVel,
                        ) {
                            liveOffsetX.floatValue = value.x
                            liveOffsetY.floatValue = value.y
                        }
                        liveOffsetX.floatValue = 0f
                        liveOffsetY.floatValue = 0f
                    }
                }
            }
        }
        .graphicsLayer {
            translationX = liveOffsetX.floatValue
            translationY = liveOffsetY.floatValue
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
    modifier: Modifier = Modifier,
    onToggle: () -> Unit,
) {
    val bgColor by animateColorAsState(
        targetValue = if (checked) selectedBg else unselectedBg,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "shelfChipBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) selectedBorder else unselectedBorder,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "shelfChipBorder",
    )
    val titleColor by animateColorAsState(
        targetValue = if (checked) accent else palette.text,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "shelfChipTitle",
    )
    val countColor by animateColorAsState(
        targetValue = if (checked) accent.copy(alpha = 0.78f) else palette.muted,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "shelfChipCount",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(40.dp)
            .glassPressable(
                onClick = onToggle,
                shape = CircleShape,
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = !palette.isLight,
            )
            .clip(CircleShape)
            .background(bgColor, CircleShape)
            .then(
                if (borderColor.alpha > 0.001f) {
                    Modifier.border(
                        width = if (checked) 1.1.dp else 0.85.dp,
                        color = borderColor,
                        shape = CircleShape,
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 14.dp),
    ) {
        AnimatedVisibility(
            visible = checked,
            enter = fadeIn(tween(durationMillis = 180, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.68f, animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f)) +
                expandHorizontally(
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 440f),
                    expandFrom = Alignment.Start,
                ),
            exit = fadeOut(tween(durationMillis = 130, easing = FastOutSlowInEasing)) +
                scaleOut(targetScale = 0.68f, animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing)) +
                shrinkHorizontally(
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 480f),
                    shrinkTowards = Alignment.Start,
                ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = SquartorIcons.Check,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
        }
        Text(
            text = title,
            color = titleColor,
            style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(
                13.5.sp,
                if (checked) FontWeight.Bold else FontWeight.Medium,
            ),
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "$count",
            color = countColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
