package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.squartor.reader.ui.glass.AppleContinuousRoundedCornerShape
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.glassPressable
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal const val SCRAPBOOK_BENTO_WIDE_WEIGHT = 0.56f
internal const val SCRAPBOOK_BENTO_NARROW_WEIGHT = 0.44f
internal const val SCRAPBOOK_BENTO_MANGA_WEIGHT = 0.52f
internal const val SCRAPBOOK_BENTO_STACK_WEIGHT = 0.48f

/**
 * Resolves the unified pure neutral elevated card surface shared 1:1 between each Bento card
 * and its expanded single-item Zoom modal. Highlight colors are strictly reserved for crisp
 * accent elements (3dp vertical accent bar & subtle indicator dot) — never muddy tinted fills.
 */
internal fun resolveScrapbookCardSurfaceColor(
    @Suppress("UNUSED_PARAMETER") item: StatsAnnotationWallItem,
    isDark: Boolean,
): Color = if (isDark) Color(0xFF17181E) else Color.White

internal fun resolveScrapbookAccentColor(
    item: StatsAnnotationWallItem,
    palette: AppPalette,
    isDark: Boolean,
): Color {
    val swatchArgb = item.highlightColorArgb
        ?: item.highlightColorIndex?.let { STATS_HIGHLIGHT_SWATCHES.getOrNull(it)?.argb }
    if (swatchArgb != null) {
        val raw = Color(swatchArgb)
        return if (isDark) lerpColor(raw, Color.White, 0.16f) else raw
    }
    return if (isDark) lerpColor(palette.primarySoft, Color.White, 0.18f) else palette.accentText
}

/**
 * Alternating wide/narrow editorial Bento clusters for the Annotations Wall:
 * - [TallMangaWithTwoStacked]: pairs a tall Manga Polaroid (`52%`) alongside 2 vertically stacked
 *   text cards (`48%`) with zero awkward dead whitespace, alternating left/right sides.
 * - [AlternatingPair]: classic Z-zigzag `56:44` / `44:56` row with flush-aligned card bottoms.
 * - [Solo]: sleek full-width editorial card for an odd trailing text item (or 56% centered/left for solo manga).
 */
internal sealed interface StatsScrapbookBentoCluster {
    val stableKey: String

    @Immutable
    data class TallMangaWithTwoStacked(
        val manga: StatsAnnotationWallItem,
        val topText: StatsAnnotationWallItem,
        val bottomText: StatsAnnotationWallItem,
        val mangaOnLeft: Boolean,
    ) : StatsScrapbookBentoCluster {
        override val stableKey: String = "bento_m3:${manga.key}:${topText.key}:${bottomText.key}"
    }

    @Immutable
    data class AlternatingPair(
        val left: StatsAnnotationWallItem,
        val right: StatsAnnotationWallItem,
        val leftWeight: Float,
        val rightWeight: Float,
    ) : StatsScrapbookBentoCluster {
        override val stableKey: String = "bento_p2:${left.key}:${right.key}"
    }

    @Immutable
    data class Solo(
        val item: StatsAnnotationWallItem,
    ) : StatsScrapbookBentoCluster {
        override val stableKey: String = "bento_s1:${item.key}"
    }
}

internal fun isStatsMangaPolaroidItem(item: StatsAnnotationWallItem): Boolean =
    item.isMangaBook && item.kind == StatsAnnotationItemKind.Bookmark

internal fun buildStatsScrapbookBentoClusters(
    items: List<StatsAnnotationWallItem>,
): List<StatsScrapbookBentoCluster> {
    if (items.isEmpty()) return emptyList()
    val out = ArrayList<StatsScrapbookBentoCluster>((items.size + 1) / 2)
    var i = 0
    var rowIdx = 0
    while (i < items.size) {
        if (i + 2 < items.size) {
            val a = items[i]
            val b = items[i + 1]
            val c = items[i + 2]
            if (isStatsMangaPolaroidItem(a) && !isStatsMangaPolaroidItem(b) && !isStatsMangaPolaroidItem(c)) {
                out.add(
                    StatsScrapbookBentoCluster.TallMangaWithTwoStacked(
                        manga = a,
                        topText = b,
                        bottomText = c,
                        mangaOnLeft = (rowIdx % 2 == 0),
                    ),
                )
                i += 3
                rowIdx += 1
                continue
            }
            if (!isStatsMangaPolaroidItem(a) && isStatsMangaPolaroidItem(b) && !isStatsMangaPolaroidItem(c)) {
                out.add(
                    StatsScrapbookBentoCluster.TallMangaWithTwoStacked(
                        manga = b,
                        topText = a,
                        bottomText = c,
                        mangaOnLeft = (rowIdx % 2 == 0),
                    ),
                )
                i += 3
                rowIdx += 1
                continue
            }
        }
        if (i + 1 < items.size) {
            val wideLeft = (rowIdx % 2 == 0)
            out.add(
                StatsScrapbookBentoCluster.AlternatingPair(
                    left = items[i],
                    right = items[i + 1],
                    leftWeight = if (wideLeft) SCRAPBOOK_BENTO_WIDE_WEIGHT else SCRAPBOOK_BENTO_NARROW_WEIGHT,
                    rightWeight = if (wideLeft) SCRAPBOOK_BENTO_NARROW_WEIGHT else SCRAPBOOK_BENTO_WIDE_WEIGHT,
                ),
            )
            i += 2
            rowIdx += 1
        } else {
            out.add(StatsScrapbookBentoCluster.Solo(items[i]))
            i += 1
        }
    }
    return out
}

@Composable
internal fun StatsScrapbookBookMiniCover(
    bookCoverThumb: ImageBitmap?,
    bookTitle: String,
    isDark: Boolean,
    width: Dp = 17.dp,
    height: Dp = 23.dp,
    cornerRadius: Dp = 3.5.dp,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val placeholderBg = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFECEDF2)
    val placeholderTint = if (isDark) Color.White.copy(alpha = 0.42f) else Color(0xFF8B90A0)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = width, height = height)
            .clip(shape)
            .background(placeholderBg),
    ) {
        if (bookCoverThumb != null) {
            Image(
                bitmap = bookCoverThumb,
                contentDescription = bookTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = SquartorIcons.MenuBook,
                contentDescription = null,
                tint = placeholderTint,
                modifier = Modifier.size((width * 0.65f).coerceAtLeast(10.dp)),
            )
        }
    }
}

/**
 * Single-item staggered scrapbook card for the redesigned Option C Annotations Wall:
 * - Note card: muted quoted excerpt + prominent bold user thought + mini book footer;
 * - Highlight card: oversized opening quote mark or 3dp vertical semantic bar + crisp excerpt + mini book footer;
 * - Text Bookmark card: chapter & progress headline + optional snippet + mini book footer;
 * - Manga Bookmark card: real bookmarked manga page polaroid (zero overlaid text) + clean bottom caption.
 */
@Composable
internal fun StatsAnnotationScrapbookCard(
    item: StatsAnnotationWallItem,
    bookCoverThumb: ImageBitmap?,
    palette: AppPalette,
    isDark: Boolean,
    primaryText: Color,
    secondaryText: Color,
    subtleText: Color,
    isHiddenForZoom: Boolean,
    slotAlphaProvider: (String) -> Float,
    resolveMangaBookmarkThumb: (suspend (book: BookEntry, chapterIndex: Int, pageIndex: Int) -> ImageBitmap?)?,
    onOpenItemZoom: (StatsAnnotationWallItem, Rect?, ImageBitmap?) -> Unit,
    fillHeight: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    onToggleSelect: (() -> Unit)? = null,
    dissolveProgressProvider: (() -> Float)? = null,
    onCardOriginPlaced: ((String, Offset) -> Unit)? = null,
    consumeFlipOrigin: ((String) -> Offset?)? = null,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val cardCornerDp = Ios26ZoomSpec.SCRAPBOOK_CARD_CORNER_DP.dp
    val cardShape = remember { AppleContinuousRoundedCornerShape(cardCornerDp) }
    val surfaceColor = remember(item.kind, item.highlightColorIndex, item.isMangaBook, isDark) {
        resolveScrapbookCardSurfaceColor(item = item, isDark = isDark)
    }
    val accentColor = remember(item.highlightColorArgb, item.highlightColorIndex, palette.primary, palette.accentText, isDark) {
        resolveScrapbookAccentColor(item = item, palette = palette, isDark = isDark)
    }
    val isMangaPolaroid = item.isMangaBook && item.kind == StatsAnnotationItemKind.Bookmark
    val syncCachedMangaThumb = remember(item.book.id, item.chapterIndex, item.pageIndex, isMangaPolaroid) {
        if (isMangaPolaroid) {
            peekCachedStatsMangaBookmarkThumb(item.book.id, item.chapterIndex, item.pageIndex)
        } else {
            null
        }
    }
    val mangaPageThumb by produceState<ImageBitmap?>(
        initialValue = syncCachedMangaThumb,
        item.book.id,
        item.chapterIndex,
        item.pageIndex,
        isMangaPolaroid,
        syncCachedMangaThumb,
    ) {
        if (!isMangaPolaroid) {
            value = null
            return@produceState
        }
        if (syncCachedMangaThumb != null) {
            value = syncCachedMangaThumb
            return@produceState
        }
        val resolver = resolveMangaBookmarkThumb ?: ::resolveStatsMangaBookmarkThumb
        value = resolver(item.book, item.chapterIndex, item.pageIndex)
    }

    var cardRect by remember(item.key) { mutableStateOf<Rect?>(null) }
    val flipScope = rememberCoroutineScope()
    val flipOffsetX = remember(item.key) { mutableFloatStateOf(0f) }
    val flipOffsetY = remember(item.key) { mutableFloatStateOf(0f) }
    val flipAnimJobRef = remember(item.key) { arrayOfNulls<Job>(1) }
    val selectionBadgeVis by animateFloatAsState(
        targetValue = if (isSelectionMode) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "annotCardSelectionBadgeVis",
    )
    val selectProgress by animateFloatAsState(
        targetValue = if (isSelectionMode && isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
        label = "annotCardSelectionProgress",
    )
    val selectionAccent = if (!isDark) palette.primary else palette.accentText

    Box(
        modifier = modifier
            .fillMaxWidth()
            // Measure pre-translation layout origin so card-level FLIP spring reflow smoothly
            // glides surviving cards across Bento row repacks starting on Frame 0 (0px teleport!).
            .onGloballyPositioned { coords ->
                if (!coords.isAttached) return@onGloballyPositioned
                val layoutOrigin = coords.positionInRoot()
                onCardOriginPlaced?.invoke(item.key, layoutOrigin)
                val oldOrigin = consumeFlipOrigin?.invoke(item.key)
                if (oldOrigin != null) {
                    val dx = oldOrigin.x - layoutOrigin.x
                    val dy = oldOrigin.y - layoutOrigin.y
                    if ((abs(dx) > 1.5f || abs(dy) > 1.5f) && abs(dx) < 2000f && abs(dy) < 2000f) {
                        flipOffsetX.floatValue = dx
                        flipOffsetY.floatValue = dy
                        flipAnimJobRef[0]?.cancel()
                        flipAnimJobRef[0] = flipScope.launch {
                            val ax = Animatable(dx)
                            val ay = Animatable(dy)
                            val glideSpec = spring<Float>(dampingRatio = 0.84f, stiffness = 360f)
                            val jx = launch {
                                if (abs(dx) > 1.5f) {
                                    ax.animateTo(0f, glideSpec) { flipOffsetX.floatValue = value }
                                }
                                flipOffsetX.floatValue = 0f
                            }
                            val jy = launch {
                                if (abs(dy) > 1.5f) {
                                    ay.animateTo(0f, glideSpec) { flipOffsetY.floatValue = value }
                                }
                                flipOffsetY.floatValue = 0f
                            }
                            jx.join()
                            jy.join()
                        }
                    }
                }
            }
            .graphicsLayer {
                val dissolveP = dissolveProgressProvider?.invoke()?.coerceIn(0f, 1f) ?: 0f
                val baseAlpha = if (isHiddenForZoom) 0f else slotAlphaProvider(item.key)
                alpha = baseAlpha * (1f - dissolveP)
                translationX = flipOffsetX.floatValue
                if (dissolveP > 0.001f) {
                    val ds = 1f - 0.12f * dissolveP
                    scaleX = ds
                    scaleY = ds
                    translationY = flipOffsetY.floatValue - 10.dp.toPx() * dissolveP
                } else {
                    scaleX = 1f
                    scaleY = 1f
                    translationY = flipOffsetY.floatValue
                }
            }
            .onGloballyPositioned { coords ->
                if (coords.isAttached) cardRect = coords.unclippedBoundsInRoot()
            }
            // Keep `scaleOnPress = isSelectionMode` so normal taps launch the Zoom Modal from
            // exact 1.000f resting bounds (0% 1.00 -> 0.94 -> 1.00 pre-flight recoil jitter, 1:1 Shelf!).
            .glassPressable(
                onClick = {
                    if (isSelectionMode) {
                        onToggleSelect?.invoke()
                    } else {
                        onOpenItemZoom(item, cardRect, mangaPageThumb)
                    }
                },
                onLongPressStart = if (onLongPress != null) {
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPress()
                    }
                } else {
                    null
                },
                shape = cardShape,
                tier = GlassPressTier.CapsuleItem,
                enabled = true,
                haloColor = Color.Transparent,
                scaleOnPress = isSelectionMode,
                isDarkSurface = isDark,
            )
            .then(
                if (!isDark) {
                    Modifier.drawBehind {
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            spreadPx = 11.dp.toPx(),
                            tint = Color(0xFF0F1423),
                            alpha = 0.068f,
                            cornerRadiusPx = cardCornerDp.toPx(),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .clip(cardShape)
            .background(surfaceColor)
            .then(
                if (selectProgress > 0.005f) {
                    Modifier.border(
                        width = (1.5f * selectProgress).dp,
                        color = selectionAccent.copy(alpha = 0.86f * selectProgress),
                        shape = cardShape,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        if (isMangaPolaroid) {
            val pageNum = resolveMangaBookmarkDisplayPageNumber(item)
            val pageAspect = mangaPageThumb?.let { bmp ->
                if (bmp.width > 0 && bmp.height > 0) {
                    (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.64f, 1.25f)
                } else {
                    0.74f
                }
            } ?: 0.74f
            val artShape = remember { AppleContinuousRoundedCornerShape(13.dp) }
            val placeholderBg = if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFECEEF3)
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, top = 6.dp, end = 6.dp)
                        .aspectRatio(pageAspect)
                        .clip(artShape)
                        .background(placeholderBg),
                ) {
                    StatsMangaRealPageImage(
                        pageThumb = mangaPageThumb,
                        bookTitle = item.bookTitle,
                        pageNumber = pageNum,
                        secondaryText = secondaryText,
                    )
                }
                Text(
                    text = "${item.bookTitle} · P$pageNum",
                    color = primaryText.copy(alpha = if (isDark) 0.84f else 0.82f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                )
            }
        } else {
            StatsAnnotationScrapbookTextBody(
                item = item,
                bookCoverThumb = bookCoverThumb,
                accentColor = accentColor,
                isDark = isDark,
                primaryText = primaryText,
                secondaryText = secondaryText,
                subtleText = subtleText,
                fillHeight = fillHeight,
                reserveTopEndForBadge = isSelectionMode,
            )
        }

        // Top-end 22dp selection checkmark badge (1:1 Shelf multi-select parity, avoids left 3dp accent bar)
        if (selectionBadgeVis > 0.005f) {
            val badgeScale = 0.72f + 0.28f * selectionBadgeVis
            val unselectedRingBg = if (isDark) {
                Color.Black.copy(alpha = 0.44f * (1f - selectProgress).coerceIn(0f, 1f))
            } else {
                Color.White.copy(alpha = 0.90f * (1f - selectProgress).coerceIn(0f, 1f))
            }
            val unselectedRingStroke = if (isDark) {
                Color.White.copy(alpha = 0.82f * (1f - selectProgress).coerceIn(0f, 1f))
            } else {
                Color(0xFF14161F).copy(alpha = (if (isMangaPolaroid) 0.34f else 0.28f) * (1f - selectProgress).coerceIn(0f, 1f))
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(if (isMangaPolaroid) 10.dp else 8.dp)
                    .size(22.dp)
                    .graphicsLayer {
                        alpha = selectionBadgeVis
                        scaleX = badgeScale
                        scaleY = badgeScale
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(unselectedRingBg)
                        .border(
                            width = 1.3.dp,
                            color = unselectedRingStroke,
                            shape = CircleShape,
                        ),
                )
                if (selectProgress > 0.005f) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = selectProgress.coerceIn(0f, 1f)
                                val s = 0.65f + 0.35f * selectProgress
                                scaleX = s
                                scaleY = s
                            }
                            .clip(CircleShape)
                            .background(selectionAccent)
                            .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                    ) {
                        Icon(
                            imageVector = SquartorIcons.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Unified neutral text Bento card interior (zero oversized quote marks, pure 3dp flush-left
 * highlight accent bar) matching [StatsAnnotationItemZoomModal]'s single-entity one-shot layout.
 */
@Composable
internal fun StatsAnnotationScrapbookTextBody(
    item: StatsAnnotationWallItem,
    bookCoverThumb: ImageBitmap?,
    accentColor: Color,
    isDark: Boolean,
    primaryText: Color,
    secondaryText: Color,
    subtleText: Color,
    fillHeight: Boolean = false,
    reserveTopEndForBadge: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val badgeEndPad = if (reserveTopEndForBadge) 24.dp else 0.dp
    Column(
        verticalArrangement = Arrangement.Top,
        modifier = modifier
            .then(if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .padding(14.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            when (item.kind) {
                StatsAnnotationItemKind.Note -> {
                    if (item.excerptText.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = badgeEndPad)
                                .height(IntrinsicSize.Min),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(accentColor.copy(alpha = if (isDark) 0.72f else 0.62f)),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = item.excerptText,
                                color = secondaryText,
                                fontSize = 12.5.sp,
                                lineHeight = 18.5.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Text(
                        text = item.noteText.orEmpty().ifBlank { item.excerptText },
                        color = primaryText,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = if (item.excerptText.isBlank()) Modifier.padding(end = badgeEndPad) else Modifier,
                    )
                }

                StatsAnnotationItemKind.Highlight -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = badgeEndPad)
                            .height(IntrinsicSize.Min),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = if (isDark) 0.88f else 0.82f)),
                        )
                        Spacer(modifier = Modifier.width(9.dp))
                        Text(
                            text = item.excerptText.ifBlank { item.chapterTitle },
                            color = primaryText,
                            fontSize = 14.5.sp,
                            lineHeight = 21.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                StatsAnnotationItemKind.Bookmark -> {
                    val titleLine = item.customTitle?.takeIf { it.isNotBlank() }
                        ?: item.chapterTitle.ifBlank { "第 ${item.chapterIndex + 1} 章" }
                    Text(
                        text = titleLine,
                        color = primaryText,
                        fontSize = 14.5.sp,
                        lineHeight = 20.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = Modifier.padding(end = badgeEndPad),
                    )
                    if (item.excerptText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = item.excerptText,
                            color = secondaryText,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            StatsScrapbookBookMiniCover(
                bookCoverThumb = bookCoverThumb,
                bookTitle = item.bookTitle,
                isDark = isDark,
            )
            Text(
                text = item.bookTitle,
                color = subtleText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                modifier = Modifier.weight(1f),
            )
        }
    }
}
