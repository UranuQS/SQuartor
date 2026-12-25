package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Refined editorial typographic placeholder cover for coverless or broken-cover books.
 * Deterministic muted spine-tinted wash derived from title hash + subtle left book-spine crease,
 * harmonized for OLED dark and daylight light palettes.
 */
@Composable
internal fun OnlineTypographicPlaceholderCover(
    title: String,
    palette: AppPalette,
    author: String = "",
    fontSize: androidx.compose.ui.unit.TextUnit = 11.5.sp,
    lineHeight: androidx.compose.ui.unit.TextUnit = 16.sp,
    maxLines: Int = 3,
    contentPadding: Dp = 9.dp,
    formatLabel: String = "",
    bookId: String = "",
    modifier: Modifier = Modifier,
) {
    UnifiedTypographicBookCover(
        title = title,
        author = author,
        palette = palette,
        isCompact = false,
        fontSize = fontSize,
        lineHeight = lineHeight,
        maxLines = maxLines,
        contentPadding = contentPadding,
        formatLabel = formatLabel,
        bookId = bookId,
        modifier = modifier,
    )
}

/**
 * Shared editorial body for coverless Light Novel rows (used 1:1 by BOTH [OnlineNovelTextOnlyListRow]
 * and [OnlineNovelTextOnlyRowPreview] so the Hero container stretch morph has zero visual/color snap).
 * Hierarchy: soft emerald accent title -> readable original title/subtitle -> clean `/` slash tags ->
 * structured borderless status pill + tabular translation/chapter stats strip.
 */
@Composable
internal fun OnlineNovelTextOnlyRowBody(
    comic: VeneraComicSummary,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary?,
    existingBook: BookEntry?,
    showSourceBadge: Boolean,
    palette: AppPalette,
    compactSlot: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val isLight = palette.isLight
    val emeraldTitle = coverlessNovelEmeraldAccent(isLight)
    val subtitleColor = palette.text.copy(alpha = if (isLight) 0.78f else 0.80f)
    val tagTextColor = palette.text.copy(alpha = if (isLight) 0.54f else 0.56f)
    val statsTextColor = palette.text.copy(alpha = if (isLight) 0.50f else 0.52f)
    val mutedText = palette.text.copy(alpha = if (isLight) 0.44f else 0.46f)

    val authorEyebrow = remember(comic.subtitle, comic.sourceName, showSourceBadge) {
        val rawAuthor = comic.subtitle.trim()
        val hasAuthor = rawAuthor.isNotEmpty() &&
            rawAuthor != "未知" &&
            rawAuthor != "未知作者" &&
            !rawAuthor.equals(comic.sourceName.trim(), ignoreCase = true)
        when {
            showSourceBadge && hasAuthor -> "$rawAuthor · ${comic.sourceName}"
            showSourceBadge -> comic.sourceName
            hasAuthor -> rawAuthor
            else -> ""
        }
    }
    val parsed = remember(
        comic.title,
        comic.tags,
        comic.description,
        novelSummary?.wordCount,
        novelSummary?.updateDate,
    ) {
        parseCoverlessNovelRowDisplay(
            title = comic.title,
            tags = comic.tags,
            description = comic.description,
            wordCount = novelSummary?.wordCount.orEmpty(),
            updateDate = novelSummary?.updateDate.orEmpty(),
        )
    }
    val slashTagsLine = remember(parsed.contentTags) {
        parsed.contentTags.take(12).joinToString(" / ")
    }
    val statsLine = remember(parsed.statsParts) {
        parsed.statsParts.joinToString(" / ")
    }
    val progressPct = if (existingBook != null) {
        com.squartor.reader.model.formatReadingProgressPercent(existingBook.progress, existingBook.isFinished)
    } else {
        0
    }
    val noFontPadStyle = remember {
        TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
    }
    val tnumNoFontPadStyle = remember {
        TextStyle(
            fontFeatureSettings = "tnum",
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (authorEyebrow.isNotEmpty()) {
            Text(
                text = authorEyebrow.displayAppZh(),
                color = mutedText,
                fontSize = 11.5.sp,
                lineHeight = 14.sp,
                style = noFontPadStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = comic.title.ifBlank { "未命名作品" }.displayAppZh(),
                color = emeraldTitle,
                fontSize = 15.5.sp,
                lineHeight = 21.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                style = noFontPadStyle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (existingBook != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clip(CircleShape)
                        .background(palette.text.copy(alpha = if (isLight) 0.06f else 0.09f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = if (progressPct > 0) "$progressPct%" else "在架",
                        color = com.squartor.reader.ui.glass.resolveAppleCrispAccentInk(palette, !isLight),
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = noFontPadStyle,
                        maxLines = 1,
                    )
                }
            }
        }

        if (parsed.subtitleOrOriginalTitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = parsed.subtitleOrOriginalTitle.displayAppZh(),
                color = subtitleColor,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                style = noFontPadStyle,
                maxLines = if (compactSlot) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (slashTagsLine.isNotBlank()) {
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = slashTagsLine.displayAppZh(),
                color = tagTextColor,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                style = noFontPadStyle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (parsed.statusLabel != null || statsLine.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (parsed.statusLabel != null) {
                    val isOngoing = parsed.statusLabel == "连载中"
                    val statusTint = if (isOngoing) emeraldTitle else palette.muted
                    val statusBg = palette.text.copy(alpha = if (isLight) 0.06f else 0.09f)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(statusBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = parsed.statusLabel,
                            color = statusTint,
                            fontSize = 10.5.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Medium,
                            style = noFontPadStyle,
                            maxLines = 1,
                        )
                    }
                }
                if (statsLine.isNotBlank()) {
                    Text(
                        text = statsLine.displayAppZh(),
                        color = statsTextColor,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        style = tnumNoFontPadStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * Frameless, borderless open-canvas text-first row for coverless Light Novel feeds.
 * Tracks its root bounds for Apple iOS vertical stretch-expand container morph into & out of Detail.
 */
@Composable
internal fun OnlineNovelTextOnlyListRow(
    comic: VeneraComicSummary,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary?,
    existingBook: BookEntry?,
    showDivider: Boolean,
    dividerColor: Color,
    showSourceBadge: Boolean,
    palette: AppPalette,
    heroSlotAlphaProvider: (String) -> Float = { 1f },
    liveRowRects: MutableMap<String, Pair<Any, Rect>>? = null,
    slotHeightDp: Dp? = null,
    onSelect: (Rect) -> Unit,
) {
    val comicKey = "${comic.sourceKey}::${comic.id}"
    val flipHostForRowCoords = LocalHomeSearchFlipHost.current
    val rowCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val rectToken = remember { Any() }
    DisposableEffect(liveRowRects, flipHostForRowCoords, comicKey) {
        onDispose {
            if (flipHostForRowCoords?.liveOnlineCoverCoords?.get(comicKey)?.first === rectToken) {
                flipHostForRowCoords.liveOnlineCoverCoords.remove(comicKey)
            }
            if (liveRowRects?.get(comicKey)?.first === rectToken) {
                liveRowRects.remove(comicKey)
            }
        }
    }

    val rowInteraction = rememberLazyPressScaleInteractionSource(
        comic.sourceKey,
        comic.id,
        targetScale = 0.985f,
        dampingRatio = 0.74f,
        stiffness = 540f,
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (slotHeightDp != null) Modifier.height(slotHeightDp) else Modifier)
            .onPlaced { coords ->
                rowCoordsRef[0] = coords
                if (flipHostForRowCoords != null) {
                    flipHostForRowCoords.liveOnlineCoverCoords[comicKey] = rectToken to coords
                } else if (liveRowRects != null && coords.isAttached) {
                    val b = coords.unclippedVisibleBoundsInRoot()
                    if (b != Rect.Zero) {
                        liveRowRects[comicKey] = rectToken to b
                    } else if (liveRowRects[comicKey]?.first === rectToken) {
                        liveRowRects.remove(comicKey)
                    }
                }
            }
            .clickable(
                interactionSource = rowInteraction,
                indication = null,
                onClick = {
                    val b = rowCoordsRef[0]
                        ?.takeIf { it.isAttached }
                        ?.unclippedVisibleBoundsInRoot()
                        ?.takeUnless { it.isEmpty }
                        ?: Rect.Zero
                    onSelect(b)
                },
            ),
    ) {
        OnlineNovelTextOnlyRowBody(
            comic = comic,
            novelSummary = novelSummary,
            existingBook = existingBook,
            showSourceBadge = showSourceBadge,
            palette = palette,
            compactSlot = slotHeightDp != null,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .graphicsLayer {
                    val s = rowInteraction.scaleState.floatValue
                    scaleX = s
                    scaleY = s
                }
                .drawWithContent {
                    if (heroSlotAlphaProvider(comicKey) <= 0.002f) return@drawWithContent
                    drawContent()
                }
                .padding(vertical = if (slotHeightDp != null) 8.dp else 13.dp),
        )

        if (showDivider) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .drawWithContent {
                        if (heroSlotAlphaProvider(comicKey) <= 0.002f) return@drawWithContent
                        drawContent()
                    }
                    .background(dividerColor),
            )
        }
    }
}

/**
 * Compact horizontal carousel cover card for Scheme A grouped per-source search results (upgraded 图 3).
 * Uses synchronous [VeneraSourceRepository.getCachedCoverBitmap] for 0-flash rendering & exact Shelf resting shadow!
 */
@Composable
internal fun OnlineComicHorizontalSearchCard(
    comic: VeneraComicSummary,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository? = null,
    isLightNovel: Boolean = false,
    heroSlotAlphaProvider: (String) -> Float = { 1f },
    liveCoverRects: MutableMap<String, Pair<Any, Rect>>? = null,
    onSelect: (Rect, Bitmap?) -> Unit,
) {
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val placeholderBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.055f)
    val cardWidth = 104.dp
    val coverHeight = 146.dp
    val coverCorner = 10.dp
    val coverShape = SHELF_GRID3_COVER_SHAPE
    val comicKey = "${comic.sourceKey}::${comic.id}"

    val initialCachedCover = remember(comic.sourceKey, comic.cover, isLightNovel, novelRepo) {
        if (isLightNovel && novelRepo != null) {
            novelRepo.getCachedCoverBitmap(comic.sourceKey, comic.cover)
        } else {
            repo.getCachedCoverBitmap(comic.sourceKey, comic.cover)
        }
    }
    val initialKnownMissing = remember(comic.sourceKey, comic.cover, isLightNovel, novelRepo) {
        comic.cover.isBlank() || if (isLightNovel && novelRepo != null) {
            novelRepo.isCoverKnownMissing(comic.sourceKey, comic.cover)
        } else {
            repo.isCoverKnownMissing(comic.sourceKey, comic.cover)
        }
    }
    var coverBitmap by remember(comic.sourceKey, comic.cover) {
        mutableStateOf(initialCachedCover)
    }
    var coverLoadFailed by remember(comic.sourceKey, comic.cover) { mutableStateOf(initialKnownMissing) }
    val flipHostForSearchCoords = LocalHomeSearchFlipHost.current
    val coverCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val rectToken = remember { Any() }
    DisposableEffect(liveCoverRects, flipHostForSearchCoords, comicKey) {
        onDispose {
            if (flipHostForSearchCoords?.liveOnlineCoverCoords?.get(comicKey)?.first === rectToken) {
                flipHostForSearchCoords.liveOnlineCoverCoords.remove(comicKey)
            }
            if (liveCoverRects?.get(comicKey)?.first === rectToken) {
                liveCoverRects.remove(comicKey)
            }
        }
    }

    if (coverBitmap == null && comic.cover.isNotBlank() && !coverLoadFailed) {
        LaunchedEffect(comic.sourceKey, comic.cover, isLightNovel, novelRepo) {
            val loaded = if (isLightNovel && novelRepo != null) {
                novelRepo.loadCoverBitmap(comic.sourceKey, comic.cover)
            } else {
                repo.loadCoverBitmap(comic.sourceKey, comic.cover)
            }
            coverBitmap = loaded
            coverLoadFailed = loaded == null
        }
    }

    val cardInteraction = rememberLazyPressScaleInteractionSource(
        comic.sourceKey,
        comic.id,
        targetScale = 0.968f,
    )

    Column(
        modifier = Modifier
            .width(cardWidth)
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
            ) {
                val clickBounds = coverCoordsRef[0]
                    ?.takeIf { it.isAttached }
                    ?.unclippedVisibleBoundsInRoot()
                    ?.takeUnless { it.isEmpty }
                    ?: Rect.Zero
                onSelect(clickBounds, coverBitmap)
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(coverHeight)
                .onPlaced { coords ->
                    coverCoordsRef[0] = coords
                    if (flipHostForSearchCoords != null) {
                        flipHostForSearchCoords.liveOnlineCoverCoords[comicKey] = rectToken to coords
                    } else if (liveCoverRects != null && coords.isAttached) {
                        val b = coords.unclippedVisibleBoundsInRoot()
                        if (b != Rect.Zero) {
                            liveCoverRects[comicKey] = rectToken to b
                        } else if (liveCoverRects[comicKey]?.first === rectToken) {
                            liveCoverRects.remove(comicKey)
                        }
                    }
                }
                .graphicsLayer {
                    val s = cardInteraction.scaleState.floatValue
                    scaleX = s
                    scaleY = s
                }
                .drawBehind {
                    val gAlpha = heroSlotAlphaProvider(comicKey).coerceIn(0f, 1f)
                    if (gAlpha > 0.002f) {
                        drawShelfLeadCoverRestingShadow(
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            cornerRadiusPx = coverCorner.toPx(),
                            isCompactList = false,
                            isLight = isLight,
                            alpha = gAlpha,
                        )
                    }
                },
        ) {
            val showSearchPlaceholder = comic.cover.isBlank() || coverLoadFailed
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        if (heroSlotAlphaProvider(comicKey) <= 0.002f) return@drawWithContent
                        drawContent()
                    }
                    .clip(coverShape)
                    .then(if (showSearchPlaceholder) Modifier.background(placeholderBg) else Modifier),
            ) {
                if (showSearchPlaceholder) {
                    OnlineTypographicPlaceholderCover(
                        title = comic.title,
                        author = comic.subtitle,
                        palette = palette,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = 3,
                        contentPadding = 8.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    OnlineComicCoverImage(
                        bitmap = coverBitmap,
                        initiallyCached = initialCachedCover != null,
                        contentDescription = comic.title,
                        palette = palette,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = comic.title.ifBlank { "未命名漫画" }.displayAppZh(),
            color = palette.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 15.sp,
            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun LiquidGlassEmptyStateCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    body: String,
    ctaLabel: String?,
    onCtaClick: (() -> Unit)?,
    palette: AppPalette,
    @Suppress("UNUSED_PARAMETER") accent: Color,
    @Suppress("UNUSED_PARAMETER") ctaInk: Color,
    bottomClearance: Dp,
) {
    val isDark = !palette.isLight
    val solidAccentFill = com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(palette, isDark)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 44.dp, bottom = bottomClearance, start = 16.dp, end = 16.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(52.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.055f)),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            color = palette.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = body,
            color = palette.muted,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
        )
        if (!ctaLabel.isNullOrBlank() && onCtaClick != null) {
            Spacer(modifier = Modifier.height(18.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(42.dp)
                    .glassPressable(
                        onClick = onCtaClick,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = true,
                    )
                    .clip(CircleShape)
                    .background(solidAccentFill, CircleShape)
                    .padding(horizontal = 22.dp),
            ) {
                Text(
                    text = ctaLabel,
                    color = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(solidAccentFill),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
