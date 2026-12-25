package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.theme.SquartorSurfaces

internal val SERIES_BENTO_HERO_COVER_SHAPE = RoundedCornerShape(SERIES_BENTO_HERO_CORNER_DP.dp)
internal val SERIES_BENTO_TILE_COVER_SHAPE = RoundedCornerShape(SERIES_BENTO_TILE_CORNER_DP.dp)

internal const val SERIES_LIST_COVER_CORNER_DP = 12f
internal const val SERIES_LIST_ROW_GAP_DP = 20f
internal val SERIES_LIST_COVER_SHAPE = RoundedCornerShape(SERIES_LIST_COVER_CORNER_DP.dp)

private val BARE_VOLUME_NUMBER_REGEX = Regex("^\\d{1,3}(?:\\.\\d)?$")

/**
 * Strips redundant series-name prefix from a volume title for Option A editorial Bento captions
 * (e.g., `"玩乐关系 第一卷"` -> `"第一卷"`, `"魔女之旅 01"` -> `"第 01 卷"`), while preserving
 * full titles unchanged when a volume does not start with the series name.
 */
internal fun formatSeriesVolumeShortTitle(
    bookTitle: String,
    seriesTitle: String,
): String {
    val clean = cleanBookTitle(bookTitle).trim()
    val series = cleanBookTitle(seriesTitle).trim()
    if (series.isEmpty() || clean.length <= series.length) return clean
    if (!clean.startsWith(series, ignoreCase = true)) return clean
    val stripped = clean.substring(series.length)
        .trimStart { ch ->
            ch.isWhitespace() || ch in charArrayOf('·', '•', '-', '—', '–', ':', '：', '_', '/', '|', '~', '～')
        }
        .trim()
    if (stripped.isEmpty()) return clean
    return if (BARE_VOLUME_NUMBER_REGEX.matches(stripped)) {
        "第 $stripped 卷"
    } else {
        stripped
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SeriesVolumeGridTile(
    book: BookEntry,
    palette: AppPalette,
    accentOnGlass: Color,
    coverAlpha: Float = 1f,
    coverAlphaProvider: () -> Float = { 1f },
    chromeAlphaProvider: () -> Float = { 1f },
    isReorderMode: Boolean = false,
    isManageMode: Boolean = false,
    isSelected: Boolean = false,
    isDragged: Boolean = false,
    interactive: Boolean = true,
    dragHighlightProgress: Float = if (isDragged) 1f else 0f,
    dragHandleModifier: Modifier = Modifier,
    onHandlePlaced: ((LayoutCoordinates) -> Unit)? = null,
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onOpen: (Rect?) -> Unit,
    onToggleSelect: () -> Unit = {},
    onLongPressManage: () -> Unit = {},
    onOpenMoreMenu: ((Rect?) -> Unit)? = null,
    moreOrbAlphaProvider: () -> Float = { 1f },
    skipCoverAndAnimationsForClosing: Boolean = false,
    seriesTitle: String = "",
    isBentoHero: Boolean = false,
    bentoCoverHeightDp: Dp = Dp.Unspecified,
    useBentoCaption: Boolean = false,
    isCompactCaption: Boolean = true,
) {
    val isLight = palette.isLight
    val haptics = LocalHapticFeedback.current
    val progressPct = com.squartor.reader.model.formatReadingProgressPercent(book.progress, book.isFinished)
    val coverCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val moreBtnCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val currentCoverAlphaProvider by rememberUpdatedState(coverAlphaProvider)
    val currentChromeAlphaProvider by rememberUpdatedState(chromeAlphaProvider)
    val currentMoreOrbAlphaProvider by rememberUpdatedState(moreOrbAlphaProvider)
    val coverCornerDp = if (isBentoHero) SERIES_BENTO_HERO_CORNER_DP.dp else SERIES_BENTO_TILE_CORNER_DP.dp
    val coverShape = if (isBentoHero) SERIES_BENTO_HERO_COVER_SHAPE else SERIES_BENTO_TILE_COVER_SHAPE
    val cleanTitle = remember(book.title, seriesTitle, useBentoCaption, isCompactCaption) {
        if (useBentoCaption && isCompactCaption && seriesTitle.isNotBlank()) {
            formatSeriesVolumeShortTitle(book.title, seriesTitle)
        } else {
            cleanBookTitle(book.title)
        }
    }
    val reorderProgress = if (skipCoverAndAnimationsForClosing) {
        0f
    } else {
        animateFloatAsState(
            targetValue = if (isReorderMode) 1f else 0f,
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            label = "seriesGridReorderProgress",
        ).value
    }
    val manageProgress = if (skipCoverAndAnimationsForClosing) {
        0f
    } else {
        animateFloatAsState(
            targetValue = if (isManageMode) 1f else 0f,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            label = "seriesGridManageProgress",
        ).value
    }
    val selectedProgress = if (skipCoverAndAnimationsForClosing) {
        0f
    } else {
        animateFloatAsState(
            targetValue = if (isManageMode && isSelected) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f),
            label = "seriesGridSelectedProgress",
        ).value.coerceIn(0f, 1f)
    }
    val hl = dragHighlightProgress.coerceIn(0f, 1f)
    val reorderP = reorderProgress.coerceIn(0f, 1f)
    val selectedP = selectedProgress.coerceIn(0f, 1f)
    val showGridCoverBorder = reorderP > 0.005f || selectedP > 0.005f
    val reorderHairline = accentOnGlass.copy(alpha = (0.36f + 0.49f * hl) * reorderP)
    val hairline = lerpColor(reorderHairline, palette.primary, selectedP)
    val borderWidthDp = ((1.0f + 0.5f * hl) * reorderP + (1.8f - (1.0f + 0.5f * hl) * reorderP) * selectedP).coerceAtLeast(0.8f).dp
    val tileInteraction = remember { MutableInteractionSource() }
    val isPressed by tileInteraction.collectIsPressedAsState()
    val pressScale = if (skipCoverAndAnimationsForClosing || !interactive || isReorderMode) {
        1f
    } else {
        animateFloatAsState(
            targetValue = if (isPressed) 0.968f else 1f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f),
            label = "seriesBentoPressScale",
        ).value
    }
    val isActivelyReading = !book.isFinished && progressPct in 1..99
    val isCompleted = book.isFinished || progressPct >= 100

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (!interactive || isReorderMode) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        interactionSource = tileInteraction,
                        indication = null,
                        onClick = {
                            if (isManageMode) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleSelect()
                            } else {
                                onOpen(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot())
                            }
                        },
                        onLongClick = {
                            if (isManageMode) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleSelect()
                            } else {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPressManage()
                            }
                        },
                    )
                },
            ),
    ) {
        val coverSizeModifier = if (bentoCoverHeightDp != Dp.Unspecified) {
            Modifier.fillMaxWidth().height(bentoCoverHeightDp)
        } else {
            Modifier.fillMaxWidth().aspectRatio(0.71f)
        }
        // Modifier order contract (motion-and-back.md §5.1): `.onPlaced` BEFORE press `.graphicsLayer`!
        Box(
            modifier = coverSizeModifier
                .onPlaced { coords ->
                    coverCoordsHolder[0] = coords
                    onCoverPlaced?.invoke(coords)
                }
                .then(
                    if (useBentoCaption && !skipCoverAndAnimationsForClosing) {
                        Modifier.drawBehind {
                            val vis = (heroSlotAlpha(book.id) * coverAlpha * currentCoverAlphaProvider())
                                .coerceIn(0f, 1f)
                            if (vis > 0.01f) {
                                PrebakedOuterShadow.draw(
                                    scope = this,
                                    left = 0f,
                                    top = 0f,
                                    width = size.width,
                                    height = size.height,
                                    spreadPx = (if (isBentoHero) 7.5.dp else 5.dp).toPx(),
                                    tint = Color(0xFF0A0D18),
                                    alpha = (if (isLight) (if (isBentoHero) 0.10f else 0.075f) else 0.24f) * vis,
                                    cornerRadiusPx = coverCornerDp.toPx(),
                                )
                            }
                        }
                    } else {
                        Modifier
                    },
                )
                .graphicsLayer {
                    alpha = heroSlotAlpha(book.id)
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(coverShape),
        ) {
            // 100% unobstructed hardcover artwork with uniform 4-corner rounded radii & clean hairline.
            if (!skipCoverAndAnimationsForClosing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = (coverAlpha * currentCoverAlphaProvider()).coerceIn(0f, 1f)
                        }
                        .then(
                            if (showGridCoverBorder) {
                                Modifier.border(
                                    width = borderWidthDp,
                                    color = hairline,
                                    shape = coverShape,
                                )
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    BookCover(
                        book = book,
                        palette = palette,
                        width = if (isBentoHero) 228.dp else 109.dp,
                        height = if (isBentoHero) 340.dp else 154.dp,
                        cornerRadius = 0.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (!skipCoverAndAnimationsForClosing && reorderProgress > 0.01f) {
                // Attach drag gesture strictly to the top-right handle zone so swiping the card body still scrolls the grid.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(38.dp)
                        .onPlaced { onHandlePlaced?.invoke(it) }
                        .then(if (interactive && isReorderMode) dragHandleModifier else Modifier)
                        .padding(4.dp)
                        .graphicsLayer {
                            alpha = (reorderProgress * currentChromeAlphaProvider()).coerceIn(0f, 1f)
                            val s = 0.84f + 0.16f * reorderProgress
                            scaleX = s
                            scaleY = s
                        },
                    contentAlignment = Alignment.TopEnd,
                ) {
                    val solidHandleBg = lerpColor(
                        if (isLight) SquartorSurfaces.InsetCardLight else SquartorSurfaces.InsetOrbDark,
                        palette.primary,
                        hl,
                    )
                    val solidHandleIconTint = lerpColor(
                        if (isLight) Color(0xFF1C1C1E) else Color.White,
                        Color.White,
                        hl,
                    )
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .drawBehind {
                                PrebakedOuterShadow.draw(
                                    scope = this,
                                    left = 0f,
                                    top = 0f,
                                    width = size.width,
                                    height = size.height,
                                    spreadPx = 3.5.dp.toPx(),
                                    tint = Color(0xFF0A0D18),
                                    alpha = if (isLight) 0.16f else 0.34f,
                                    cornerRadiusPx = size.minDimension * 0.5f,
                                )
                            }
                            .background(
                                color = solidHandleBg,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = SquartorIcons.DragIndicator,
                            contentDescription = "拖动调整顺序",
                            tint = solidHandleIconTint,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            if (!skipCoverAndAnimationsForClosing && manageProgress > 0.01f && reorderProgress < 0.05f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(20.dp)
                        .graphicsLayer {
                            alpha = (manageProgress * currentChromeAlphaProvider()).coerceIn(0f, 1f)
                            val s = 0.78f + 0.22f * manageProgress
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(
                            lerpColor(
                                Color.Black.copy(alpha = 0.42f),
                                com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(palette, !isLight),
                                selectedProgress,
                            ),
                        )
                        .border(
                            width = 1.6.dp,
                            color = Color.White.copy(alpha = 0.94f),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selectedProgress > 0.01f) {
                        val seriesCheckFill = com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(palette, !isLight)
                        Icon(
                            imageVector = SquartorIcons.Check,
                            contentDescription = "已选中",
                            tint = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(seriesCheckFill),
                            modifier = Modifier
                                .size(13.dp)
                                .graphicsLayer {
                                    alpha = selectedProgress
                                    val cs = 0.65f + 0.35f * selectedProgress
                                    scaleX = cs
                                    scaleY = cs
                                },
                        )
                    }
                }
            }
            val hasProgress = book.progress > 0.0 || book.isFinished
            if (!useBentoCaption && !skipCoverAndAnimationsForClosing && hasProgress) {
                val latestCoverAlpha by rememberUpdatedState(coverAlpha)
                val latestHeroSlotAlpha by rememberUpdatedState(heroSlotAlpha)
                val targetProgressFraction = if (book.isFinished) 1f else book.progress.toFloat().coerceIn(0.06f, 1f)
                val animatedBarFraction by animateFloatAsState(
                    targetValue = targetProgressFraction,
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
                    label = "seriesTileBarFraction",
                )
                val primaryColor = palette.primary
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .drawBehind {
                            val heroVis = if (latestHeroSlotAlpha(book.id) >= 0.5f) 1f else 0f
                            val a = (latestCoverAlpha * heroVis * currentChromeAlphaProvider()).coerceIn(0f, 1f)
                            if (a > 0.002f) {
                                drawRect(color = Color.Black.copy(alpha = 0.34f * a))
                                drawRect(
                                    color = primaryColor.copy(alpha = a),
                                    size = Size(size.width * animatedBarFraction.coerceIn(0f, 1f), size.height),
                                )
                            }
                        },
                )
            }
        }
        if (useBentoCaption) {
            val quietCheckTint = palette.text.copy(alpha = if (isLight) 0.40f else 0.46f)
            if (isCompactCaption) {
                // Single-series compact caption: 6.dp spacer + 18.dp single row = 24.dp exact
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .graphicsLayer {
                            alpha = currentChromeAlphaProvider().coerceIn(0f, 1f)
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = cleanTitle,
                        color = palette.text,
                        fontSize = if (isBentoHero) 13.sp else 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isCompleted || isActivelyReading) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isCompleted) "100%" else "$progressPct%",
                            color = if (isCompleted) quietCheckTint else accentOnGlass,
                            fontSize = if (isBentoHero) 12.sp else 11.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium,
                            style = TextStyle(
                                fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                fontFeatureSettings = "tnum",
                            ),
                            maxLines = 1,
                        )
                    }
                }
            } else {
                // Unified full 2-line title caption: 4.dp spacer + 34.dp (2 full lines @ 12sp/15sp) + 18.dp status+more row = 56.dp exact
                val normalMoreVis = if (skipCoverAndAnimationsForClosing) {
                    0f
                } else {
                    (1f - maxOf(reorderProgress, manageProgress)).coerceIn(0f, 1f)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((SERIES_BENTO_FULL_CAPTION_HEIGHT_DP - 4f).dp)
                        .graphicsLayer {
                            alpha = currentChromeAlphaProvider().coerceIn(0f, 1f)
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp),
                        contentAlignment = Alignment.TopStart,
                    ) {
                        Text(
                            text = cleanTitle,
                            color = palette.text,
                            fontSize = if (isBentoHero) 12.5.sp else 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Medium,
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (isCompleted || isActivelyReading) {
                                Text(
                                    text = if (isCompleted) "100%" else "$progressPct%",
                                    color = if (isCompleted) quietCheckTint else accentOnGlass,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(
                                        fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        fontFeatureSettings = "tnum",
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                        if (!skipCoverAndAnimationsForClosing && normalMoreVis > 0.01f && onOpenMoreMenu != null) {
                            val moreInteraction = remember(book.id) { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .size(width = 26.dp, height = 18.dp)
                                    .onGloballyPositioned { coords ->
                                        if (coords.isAttached) {
                                            moreBtnCoordsHolder[0] = coords
                                        }
                                    }
                                    .graphicsLayer {
                                        alpha = (normalMoreVis * currentMoreOrbAlphaProvider()).coerceIn(0f, 1f)
                                        val s = 0.86f + 0.14f * normalMoreVis
                                        scaleX = s
                                        scaleY = s
                                    }
                                    .then(
                                        if (interactive) {
                                            Modifier.semantics { contentDescription = "分卷更多操作" }
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .then(
                                        if (interactive && !isReorderMode && !isManageMode) {
                                            Modifier.clickable(
                                                interactionSource = moreInteraction,
                                                indication = null,
                                                onClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    val anchor = moreBtnCoordsHolder[0]
                                                        ?.takeIf { it.isAttached }
                                                        ?.unclippedBoundsInRoot()
                                                    onOpenMoreMenu(anchor)
                                                },
                                            )
                                        } else {
                                            Modifier
                                        },
                                    ),
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Icon(
                                    imageVector = SquartorIcons.MoreHoriz,
                                    contentDescription = null,
                                    tint = seriesVolumeMoreIconTint(palette),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.height(5.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = currentChromeAlphaProvider().coerceIn(0f, 1f)
                    },
            ) {
                Text(
                    text = cleanTitle,
                    color = palette.text,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val statusText = when {
                    book.isShelved && progressPct > 0 -> "已搁置 · $progressPct%"
                    book.isShelved -> "已搁置"
                    book.isFinished || progressPct >= 100 -> "100%"
                    progressPct > 0 -> "已读 $progressPct%"
                    else -> "未读"
                }
                val statusInProgress = !book.isShelved && !book.isFinished && progressPct in 1..99
                val normalMoreVis = if (skipCoverAndAnimationsForClosing) {
                    0f
                } else {
                    (1f - maxOf(reorderProgress, manageProgress)).coerceIn(0f, 1f)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = statusText,
                        color = if (statusInProgress) {
                            accentOnGlass
                        } else {
                            palette.text.copy(alpha = if (isLight) 0.56f else 0.64f)
                        },
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (!skipCoverAndAnimationsForClosing && normalMoreVis > 0.01f && onOpenMoreMenu != null) {
                        val moreInteraction = remember(book.id) { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .onGloballyPositioned { coords ->
                                    if (coords.isAttached) {
                                        moreBtnCoordsHolder[0] = coords
                                    }
                                }
                                .graphicsLayer {
                                    alpha = (normalMoreVis * currentMoreOrbAlphaProvider()).coerceIn(0f, 1f)
                                    val s = 0.86f + 0.14f * normalMoreVis
                                    scaleX = s
                                    scaleY = s
                                }
                                .semantics { contentDescription = "分卷更多操作" }
                                .then(
                                    if (interactive && !isReorderMode && !isManageMode) {
                                        Modifier.clickable(
                                            interactionSource = moreInteraction,
                                            indication = null,
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val anchor = moreBtnCoordsHolder[0]
                                                    ?.takeIf { it.isAttached }
                                                    ?.unclippedBoundsInRoot()
                                                onOpenMoreMenu(anchor)
                                            },
                                        )
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            SeriesVolumeMoreDotsVisual(
                                iconTint = seriesVolumeMoreIconTint(palette),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SeriesVolumeRow(
    book: BookEntry,
    listRowMetrics: ShelfListRowMetrics = DEFAULT_SERIES_LIST_ROW_METRICS,
    palette: AppPalette,
    accentOnGlass: Color,
    coverAlpha: Float = 1f,
    coverAlphaProvider: () -> Float = { 1f },
    chromeAlphaProvider: () -> Float = { 1f },
    isReorderMode: Boolean = false,
    isManageMode: Boolean = false,
    isSelected: Boolean = false,
    isDragged: Boolean = false,
    interactive: Boolean = true,
    dragHighlightProgress: Float = if (isDragged) 1f else 0f,
    showDivider: Boolean = true,
    rowVerticalPadOverride: Dp? = null,
    horizontalContentPad: Dp = 0.dp,
    dragHandleModifier: Modifier = Modifier,
    onHandlePlaced: ((LayoutCoordinates) -> Unit)? = null,
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onOpen: (Rect?) -> Unit,
    onToggleSelect: () -> Unit = {},
    onLongPressManage: () -> Unit = {},
    onOpenMoreMenu: ((Rect?) -> Unit)? = null,
    moreOrbAlphaProvider: () -> Float = { 1f },
) {
    val isLight = palette.isLight
    val haptics = LocalHapticFeedback.current
    val progressPct = com.squartor.reader.model.formatReadingProgressPercent(book.progress, book.isFinished)
    val coverCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val moreBtnCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val currentCoverAlphaProvider by rememberUpdatedState(coverAlphaProvider)
    val currentChromeAlphaProvider by rememberUpdatedState(chromeAlphaProvider)
    val currentMoreOrbAlphaProvider by rememberUpdatedState(moreOrbAlphaProvider)
    val rowInteraction = remember { MutableInteractionSource() }
    val cleanTitle = remember(book.title) { cleanBookTitle(book.title) }
    val authorClean = remember(book.author) {
        book.author.trim().takeIf { it.isNotEmpty() && it != "未知" && it != "未知作者" }
    }
    val eyebrowLabel = remember(authorClean, book.formatLabel) {
        when {
            authorClean != null &&
                !authorClean.equals("本地 ${book.formatLabel}", ignoreCase = true) &&
                !authorClean.equals(book.formatLabel, ignoreCase = true) ->
                "$authorClean · ${book.formatLabel}"
            authorClean != null -> authorClean
            else -> book.formatLabel
        }
    }
    val chapterSubtitle = remember(book.safeCurrentChapter.title, book.chapters.size) {
        book.safeCurrentChapter.title.trim().takeIf { it.isNotEmpty() } ?: "共 ${book.chapters.size} 章"
    }
    val statusLabel = remember(book.isFinished, progressPct, book.lastReadAtMillis) {
        when {
            book.isFinished || progressPct >= 100 -> "已读完"
            progressPct > 0 || book.lastReadAtMillis != null -> relativeTimeAgoLabel(book.lastReadAtMillis)
            else -> "尚未翻阅"
        }
    }
    val secondaryText = palette.text.copy(alpha = if (isLight) 0.56f else 0.62f)
    val subtitleText = palette.text.copy(alpha = if (isLight) 0.64f else 0.68f)
    val mutedText = palette.text.copy(alpha = if (isLight) 0.44f else 0.50f)
    val dividerColor = SquartorSurfaces.hairline(isLight)
    val reorderProgress by animateFloatAsState(
        targetValue = if (isReorderMode) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "seriesRowReorderProgress",
    )
    val manageProgress by animateFloatAsState(
        targetValue = if (isManageMode) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "seriesRowManageProgress",
    )
    val selectedProgress by animateFloatAsState(
        targetValue = if (isManageMode && isSelected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f),
        label = "seriesRowSelectedProgress",
    )
    val selP = selectedProgress.coerceIn(0f, 1f)
    val hl = dragHighlightProgress.coerceIn(0f, 1f)
    val coverRimEmphasis = maxOf(selP, hl * 0.75f)
    val coverWidthDp = listRowMetrics.coverWidthDp
    val coverHeightDp = listRowMetrics.coverHeightDp
    val rowVerticalPadDp = rowVerticalPadOverride ?: listRowMetrics.rowVerticalPadDp
    val rowSlotHeightDp = if (rowVerticalPadOverride != null) {
        coverHeightDp + rowVerticalPadOverride * 2
    } else {
        listRowMetrics.rowSlotHeightDp
    }
    val dragCardShape = remember { RoundedCornerShape(18.dp) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowSlotHeightDp)
            .then(
                if (hl > 0.005f) {
                    // Option A iOS elevated floating drag card: symmetric 10.dp 4-edge padding,
                    // 18.dp concentric corners, subtle #27272D Dark / #FFFFFF Light elevation, 0 border.
                    val elevatedDragBg = if (isLight) Color.White else Color(0xFF27272D)
                    Modifier.background(elevatedDragBg.copy(alpha = hl), dragCardShape)
                } else {
                    // 1:1 Bookshelf List parity: zero legacy tinted rectangle box on selected rows.
                    Modifier
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (!interactive || isReorderMode) {
                        Modifier
                    } else {
                        Modifier.combinedClickable(
                            interactionSource = rowInteraction,
                            indication = null,
                            onClick = {
                                if (isManageMode) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleSelect()
                                } else {
                                    onOpen(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot())
                                }
                            },
                            onLongClick = {
                                if (isManageMode) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleSelect()
                                } else {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onLongPressManage()
                                }
                            },
                        )
                    },
                )
                .padding(horizontal = horizontalContentPad, vertical = rowVerticalPadDp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = coverWidthDp, height = coverHeightDp)
                    .onPlaced { coords ->
                        coverCoordsHolder[0] = coords
                        onCoverPlaced?.invoke(coords)
                    }
                    .drawBehind {
                        val vis = (heroSlotAlpha(book.id) * coverAlpha * currentCoverAlphaProvider()).coerceIn(0f, 1f)
                        if (vis > 0.01f) {
                            PrebakedOuterShadow.draw(
                                scope = this,
                                left = 0f,
                                top = 0f,
                                width = size.width,
                                height = size.height,
                                spreadPx = 5.dp.toPx(),
                                tint = Color(0xFF0A0D18),
                                alpha = (if (isLight) 0.075f else 0.24f) * vis,
                                cornerRadiusPx = SERIES_LIST_COVER_CORNER_DP.dp.toPx(),
                            )
                        }
                    }
                    .graphicsLayer {
                        alpha = (heroSlotAlpha(book.id) * coverAlpha * currentCoverAlphaProvider()).coerceIn(0f, 1f)
                    }
                    .clip(SERIES_LIST_COVER_SHAPE)
                    .then(
                        if (coverRimEmphasis > 0.005f) {
                            Modifier.border(
                                width = 1.7.dp,
                                color = accentOnGlass.copy(alpha = 0.92f * coverRimEmphasis),
                                shape = SERIES_LIST_COVER_SHAPE,
                            )
                        } else {
                            Modifier
                        },
                    ),
            ) {
                BookCover(
                    book = book,
                    palette = palette,
                    width = coverWidthDp,
                    height = coverHeightDp,
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(modifier = Modifier.width(SERIES_LIST_ROW_GAP_DP.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(coverHeightDp)
                    .graphicsLayer {
                        alpha = currentChromeAlphaProvider().coerceIn(0f, 1f)
                    },
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Fixed 22.dp eyebrow row matches checkbox & `···` height 1:1 so entering/exiting
                    // Reorder or Multi-Select mode causes ZERO vertical title jump.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = eyebrowLabel,
                            color = secondaryText,
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        val normalActionsVisibility = (1f - maxOf(reorderProgress, manageProgress)).coerceIn(0f, 1f)
                        if ((manageProgress > 0.01f && reorderProgress < 0.05f) ||
                            (normalActionsVisibility > 0.01f && onOpenMoreMenu != null)
                        ) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(contentAlignment = Alignment.CenterEnd) {
                                if (manageProgress > 0.01f && reorderProgress < 0.05f) {
                                    val badgeFill = if (isLight) palette.primary else accentOnGlass
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .graphicsLayer {
                                                alpha = manageProgress.coerceIn(0f, 1f)
                                                val s = 0.82f + 0.18f * manageProgress
                                                scaleX = s
                                                scaleY = s
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape)
                                                .border(
                                                    width = 1.4.dp,
                                                    color = palette.text.copy(alpha = (if (isLight) 0.28f else 0.34f) * (1f - selP)),
                                                    shape = CircleShape,
                                                ),
                                        )
                                        if (selP > 0.005f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer {
                                                        alpha = selP
                                                        val cs = 0.65f + 0.35f * selP
                                                        scaleX = cs
                                                        scaleY = cs
                                                    }
                                                    .clip(CircleShape)
                                                    .background(badgeFill),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = SquartorIcons.Check,
                                                    contentDescription = "已选中",
                                                    tint = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(badgeFill),
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                if (normalActionsVisibility > 0.01f && onOpenMoreMenu != null) {
                                    val moreInteraction = remember(book.id) { MutableInteractionSource() }
                                    Box(
                                        modifier = Modifier
                                            .size(width = 26.dp, height = 18.dp)
                                            .onGloballyPositioned { coords ->
                                                if (coords.isAttached) {
                                                    moreBtnCoordsHolder[0] = coords
                                                }
                                            }
                                            .graphicsLayer {
                                                alpha = (normalActionsVisibility * currentMoreOrbAlphaProvider()).coerceIn(0f, 1f)
                                                val s = 0.86f + 0.14f * normalActionsVisibility
                                                scaleX = s
                                                scaleY = s
                                            }
                                            .then(
                                                if (interactive) {
                                                    Modifier.semantics { contentDescription = "分卷更多操作" }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .then(
                                                if (interactive && !isReorderMode && !isManageMode) {
                                                    Modifier.clickable(
                                                        interactionSource = moreInteraction,
                                                        indication = null,
                                                        onClick = {
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            val anchor = moreBtnCoordsHolder[0]
                                                                ?.takeIf { it.isAttached }
                                                                ?.unclippedBoundsInRoot()
                                                            onOpenMoreMenu(anchor)
                                                        },
                                                    )
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                        contentAlignment = Alignment.CenterEnd,
                                    ) {
                                        Icon(
                                            imageVector = SquartorIcons.MoreHoriz,
                                            contentDescription = null,
                                            tint = seriesVolumeMoreIconTint(palette),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = cleanTitle,
                        color = palette.text,
                        fontSize = 16.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.25).sp,
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = chapterSubtitle,
                        color = subtitleText,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = statusLabel,
                        color = secondaryText,
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            book.isFinished || progressPct >= 100 -> "100%"
                            progressPct > 0 -> "$progressPct%"
                            else -> "未开始"
                        },
                        color = if (!book.isFinished && progressPct in 1..99) {
                            accentOnGlass
                        } else if (book.isFinished || progressPct >= 100) {
                            mutedText
                        } else {
                            palette.text.copy(alpha = if (isLight) 0.34f else 0.38f)
                        },
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(
                            fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        maxLines = 1,
                    )
                }
            }
            if (reorderProgress > 0.01f) {
                Spacer(modifier = Modifier.width((8f * reorderProgress).dp))
                Box(
                    modifier = Modifier
                        .size(width = (38f * reorderProgress).dp, height = 38.dp)
                        .onPlaced { onHandlePlaced?.invoke(it) }
                        .then(if (interactive && isReorderMode) dragHandleModifier else Modifier)
                        .graphicsLayer {
                            alpha = (reorderProgress * currentChromeAlphaProvider()).coerceIn(0f, 1f)
                            val s = 0.84f + 0.16f * reorderProgress
                            scaleX = s
                            scaleY = s
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = SquartorIcons.DragHandle,
                        contentDescription = "拖动调整顺序",
                        tint = lerpColor(palette.text.copy(alpha = 0.64f), accentOnGlass, hl),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        if (showDivider && !isDragged) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = coverWidthDp + SERIES_LIST_ROW_GAP_DP.dp, end = 0.dp)
                    .height(SquartorSurfaces.HairlineWidth)
                    .graphicsLayer {
                        alpha = currentChromeAlphaProvider().coerceIn(0f, 1f)
                    }
                    .background(dividerColor),
            )
        }
    }
}
