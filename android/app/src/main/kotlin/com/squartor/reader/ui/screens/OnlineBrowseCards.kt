package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.displayAppZh
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Returns the full unclipped root-window geometry of a visible card/row, or [Rect.Zero] when
 * completely scrolled/clipped out of the viewport. Prevents partially clipped top/bottom/side
 * cards (e.g. search carousel right-edge cards or rows scrolled partially behind the search bar)
 * from squashing or distorting Hero open/close landing geometry.
 */
internal fun LayoutCoordinates.unclippedVisibleBoundsInRoot(): Rect {
    val clipped = boundsInRoot()
    if (clipped.width < 1f || clipped.height < 1f) return Rect.Zero
    val pos = positionInRoot()
    return Rect(
        left = pos.x,
        top = pos.y,
        right = pos.x + size.width.toFloat(),
        bottom = pos.y + size.height.toFloat(),
    )
}

/**
 * 1:1 visual & geometric match to Shelf's 3-column book card (`ShelfBookGridPager.kt:675-690`):
 * - Exact `stackHeadroomDp + coverHeightDp + captionHeightDp` cell height so Row 4 aligns flush with Dock top!
 * - Soft Shelf-identical hardcover outer resting shadow (`drawShelfLeadCoverRestingShadow`);
 * - Single-line bold title + single-line muted author locked cleanly inside `captionHeightDp` (zero jagged baselines!).
 */
@Composable
internal fun OnlineComicGridCard(
    comic: VeneraComicSummary,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    coverHeightDp: Dp,
    stackHeadroomDp: Dp,
    captionHeightDp: Dp,
    rowCellHeightDp: Dp,
    showSourceInSubtitle: Boolean,
    heroSlotAlphaProvider: (String) -> Float = { 1f },
    liveCoverRects: MutableMap<String, Pair<Any, Rect>>? = null,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository? = null,
    isLightNovel: Boolean = false,
    onSelect: (Rect, Bitmap?) -> Unit,
) {
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val placeholderBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.055f)
    val rimColor = if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.17f)
    val mutedText = palette.text.copy(alpha = if (isLight) 0.44f else 0.46f)
    val coverCorner = 10.dp // 1:1 ShelfBookGridTiles.kt:151!
    val coverShape = remember { RoundedCornerShape(coverCorner) }
    val comicKey = "${comic.sourceKey}::${comic.id}"

    val initialCachedCover = remember(comic.sourceKey, comic.cover, isLightNovel, novelRepo) {
        if (isLightNovel && novelRepo != null) {
            novelRepo.getCachedCoverBitmap(comic.sourceKey, comic.cover)
        } else {
            repo.getCachedCoverBitmap(comic.sourceKey, comic.cover)
        }
    }
    // Store cover bitmap in non-delegated MutableStates read ONLY by OnlineComicCoverImage's
    // drawBehind leaf & onClick lambda: when all 12 uncached covers arrive over network, there
    // are ZERO OnlineComicGridCard recompositions (eliminating 24+ card rebuilds per page!).
    val coverBitmapState = remember(comic.sourceKey, comic.cover) { mutableStateOf(initialCachedCover) }
    val coverImageBitmapState = remember(comic.sourceKey, comic.cover) {
        mutableStateOf(initialCachedCover?.takeIf { !it.isRecycled }?.asImageBitmap())
    }
    val initialKnownMissing = remember(comic.sourceKey, comic.cover, isLightNovel, novelRepo) {
        comic.cover.isBlank() || if (isLightNovel && novelRepo != null) {
            novelRepo.isCoverKnownMissing(comic.sourceKey, comic.cover)
        } else {
            repo.isCoverKnownMissing(comic.sourceKey, comic.cover)
        }
    }
    var coverLoadFailed by remember(comic.sourceKey, comic.cover) { mutableStateOf(initialKnownMissing) }
    val coverBoundsRef = remember { arrayOf(Rect.Zero) }
    val rectToken = remember { Any() }
    DisposableEffect(liveCoverRects, comicKey) {
        onDispose {
            if (liveCoverRects?.get(comicKey)?.first === rectToken) {
                liveCoverRects.remove(comicKey)
            }
        }
    }

    val initialAccentColor = remember(comicKey, initialCachedCover, palette.primary, palette.primarySoft, palette.isLight) {
        val rawSeed = OnlineComicCoverAccentCache.peekOrSeed(comicKey, null, initialCachedCover)
        resolveOnlineComicAccentTokens(rawSeed, palette).accent
    }
    val glowAccentAnim = remember(comicKey) { androidx.compose.animation.Animatable(initialAccentColor) }
    val latestPaletteState = rememberUpdatedState(palette)

    // ONE merged coroutine per card: loads cover bitmap, reads pre-seeded cover accent (0ms hit),
    // and smoothly crossfades the aura purely in drawBehind phase (was 3 separate coroutines!).
    LaunchedEffect(comic.sourceKey, comic.cover, isLightNovel, novelRepo, palette.isLight, palette.primary) {
        var bmp = coverBitmapState.value?.takeIf { !it.isRecycled }
        if (bmp == null && comic.cover.isNotBlank() && !coverLoadFailed) {
            bmp = if (isLightNovel && novelRepo != null) {
                novelRepo.loadCoverBitmap(comic.sourceKey, comic.cover)?.takeIf { !it.isRecycled }
            } else {
                repo.loadCoverBitmap(comic.sourceKey, comic.cover)?.takeIf { !it.isRecycled }
            }
            if (bmp != null) {
                coverImageBitmapState.value = bmp.asImageBitmap()
                coverBitmapState.value = bmp
                coverLoadFailed = false
            } else {
                coverLoadFailed = true
            }
        }
        val rawAccent = OnlineComicCoverAccentCache.peekOrSeed(comicKey, null, bmp)
            ?: bmp?.let { OnlineComicCoverAccentCache.resolve(comicKey, it) }
        val targetAccent = resolveOnlineComicAccentTokens(rawAccent, latestPaletteState.value).accent
        if (glowAccentAnim.value != targetAccent) {
            glowAccentAnim.animateTo(
                targetValue = targetAccent,
                animationSpec = tween(240, easing = FastOutSlowInEasing),
            )
        }
    }
    val glowColorFilterCache = remember(comicKey) {
        object {
            var lastColor: Color = Color.Unspecified
            var filter: ColorFilter? = null
        }
    }
    val glowPeakAlpha = if (isLight) 0.15f else 0.21f

    val titleDisplay = comic.title.ifBlank { "未命名漫画" }.displayAppZh()
    val subtitleRaw = remember(comic.subtitle, comic.sourceName, showSourceInSubtitle) {
        val author = comic.subtitle.trim()
        val hasAuthor = author.isNotEmpty() &&
            author != "未知" &&
            author != "未知作者" &&
            !author.equals(comic.sourceName.trim(), ignoreCase = true)
        when {
            showSourceInSubtitle && hasAuthor -> "$author · ${comic.sourceName}"
            showSourceInSubtitle -> comic.sourceName
            hasAuthor -> author
            else -> ""
        }
    }
    val subtitleDisplay = subtitleRaw.displayAppZh()

    val itemInteraction = remember(comic.sourceKey, comic.id) { MutableInteractionSource() }
    val pressScaleAnim = remember(comic.sourceKey, comic.id) { Animatable(1f) }
    LaunchedEffect(itemInteraction) {
        var pressCount = 0
        itemInteraction.interactions.collect { interaction ->
            val wasPressed = pressCount > 0
            when (interaction) {
                is androidx.compose.foundation.interaction.PressInteraction.Press -> pressCount++
                is androidx.compose.foundation.interaction.PressInteraction.Release,
                is androidx.compose.foundation.interaction.PressInteraction.Cancel,
                -> pressCount = (pressCount - 1).coerceAtLeast(0)
            }
            val nowPressed = pressCount > 0
            if (nowPressed != wasPressed) {
                launch {
                    pressScaleAnim.animateTo(
                        targetValue = if (nowPressed) 0.968f else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
                    )
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowCellHeightDp)
            .clickable(
                interactionSource = itemInteraction,
                indication = null,
            ) {
                onSelect(coverBoundsRef[0], coverBitmapState.value)
            },
    ) {
        Spacer(modifier = Modifier.height(stackHeadroomDp))
        val glowBitmap = remember { ShelfBookGlowBitmapCache.get() }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(coverHeightDp)
                .graphicsLayer {
                    val s = pressScaleAnim.value
                    scaleX = s
                    scaleY = s
                }
                .drawBehind {
                    val gAlpha = heroSlotAlphaProvider(comicKey).coerceIn(0f, 1f)
                    if (!powerSave && gAlpha > 0.002f) {
                        val curGlowColor = glowAccentAnim.value
                        val cf = if (glowColorFilterCache.lastColor == curGlowColor && glowColorFilterCache.filter != null) {
                            glowColorFilterCache.filter!!
                        } else {
                            ColorFilter.tint(curGlowColor).also {
                                glowColorFilterCache.lastColor = curGlowColor
                                glowColorFilterCache.filter = it
                            }
                        }
                        // 1:1 ShelfBookGridTiles.kt:218-233 continuous slotAlpha-driven cover aura + resting shadow (ZERO pop flash on Hero land!)
                        val glowRadius = size.height * 0.64f
                        val glowCenter = Offset(size.width * 0.50f, size.height * 0.54f)
                        val diameterPx = (glowRadius * 2f).roundToInt().coerceAtLeast(1)
                        drawImage(
                            image = glowBitmap,
                            dstOffset = IntOffset(
                                (glowCenter.x - glowRadius).roundToInt(),
                                (glowCenter.y - glowRadius).roundToInt(),
                            ),
                            dstSize = IntSize(diameterPx, diameterPx),
                            alpha = (glowPeakAlpha * gAlpha).coerceIn(0f, 1f),
                            colorFilter = cf,
                        )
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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            val b = coords.unclippedVisibleBoundsInRoot()
                            coverBoundsRef[0] = b
                            if (b != Rect.Zero) {
                                liveCoverRects?.put(comicKey, rectToken to b)
                            } else if (liveCoverRects?.get(comicKey)?.first === rectToken) {
                                liveCoverRects.remove(comicKey)
                            }
                        }
                    }
                    .drawWithContent {
                        if (heroSlotAlphaProvider(comicKey) <= 0.002f) return@drawWithContent
                        drawContent()
                    }
                    .clip(coverShape)
                    .background(placeholderBg)
                    .border(0.7.dp, rimColor, coverShape),
            ) {
                if (comic.cover.isBlank() || coverLoadFailed) {
                    OnlineTypographicPlaceholderCover(
                        title = titleDisplay,
                        author = comic.subtitle,
                        palette = palette,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        maxLines = 3,
                        contentPadding = 8.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    OnlineComicCoverImage(
                        bitmapState = coverBitmapState,
                        imageBitmapState = coverImageBitmapState,
                        initiallyCached = initialCachedCover != null,
                        contentDescription = titleDisplay,
                        palette = palette,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        // 1:1 ShelfBookGridTiles.kt exact 31.5dp caption typography & alignment
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .height(captionHeightDp)
                .padding(top = 4.5.dp),
        ) {
            Text(
                text = titleDisplay,
                color = palette.text,
                fontSize = 11.8.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.15).sp,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitleDisplay,
                color = mutedText,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 1:1 visual & geometric match to [ShelfListRowItem] (`ShelfComponents.kt:1819-2342` & `ShelfBookGridPager.kt:536-610`):
 * - Identical dynamic `cardHeight` (`availStageHeightDp / 3f`) & `0.67` cover ratio so Row 4 aligns flush with Dock top;
 * - Identical OKLCH cover-color ambient glow (`ShelfBookGlowBitmapCache`) + prebaked resting shadow;
 * - Identical indented hairline divider (`coverWidth + 20.dp`) and crisp typography (`11.5sp / 17sp Bold / 12sp`);
 * - ZERO fake progress bars & ZERO old-style `>` chevrons: shows real Shelf progress bar if already read,
 *   or clean status + cover-tinted source pill badge (`Komiic`) when unread!
 */
@Composable
internal fun OnlineComicListRow(
    comic: VeneraComicSummary,
    existingBook: BookEntry?,
    cardHeight: Dp,
    rowVerticalPad: Dp,
    showDivider: Boolean,
    dividerStartIndentDp: Dp,
    dividerColor: Color,
    showSourceBadge: Boolean,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    heroSlotAlphaProvider: (String) -> Float = { 1f },
    liveCoverRects: MutableMap<String, Pair<Any, Rect>>? = null,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository? = null,
    isLightNovel: Boolean = false,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary? = null,
    onSelect: (Rect, Bitmap?) -> Unit,
) {
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val placeholderBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.055f)
    val rimColor = if (isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.09f)
    val secondaryText = palette.text.copy(alpha = if (isLight) 0.56f else 0.60f)
    val mutedText = palette.text.copy(alpha = if (isLight) 0.44f else 0.46f)
    val subtitleText = palette.text.copy(alpha = if (isLight) 0.64f else 0.68f)
    val coverCorner = 12.dp
    val coverShape = remember { RoundedCornerShape(coverCorner) }
    val coverHeight = (cardHeight - rowVerticalPad * 2).coerceAtLeast(112.dp)
    val coverWidth = (coverHeight.value * 0.67f).dp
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
    var coverBitmap by remember(comic.sourceKey, comic.cover) { mutableStateOf(initialCachedCover) }
    var coverLoadFailed by remember(comic.sourceKey, comic.cover) { mutableStateOf(initialKnownMissing) }
    val coverBoundsRef = remember { arrayOf(Rect.Zero) }
    val rectToken = remember { Any() }
    DisposableEffect(liveCoverRects, comicKey) {
        onDispose {
            if (liveCoverRects?.get(comicKey)?.first === rectToken) {
                liveCoverRects.remove(comicKey)
            }
        }
    }

    LaunchedEffect(comic.sourceKey, comic.cover, isLightNovel, novelRepo) {
        if (coverBitmap == null && comic.cover.isNotBlank() && !coverLoadFailed) {
            val loaded = if (isLightNovel && novelRepo != null) {
                novelRepo.loadCoverBitmap(comic.sourceKey, comic.cover)
            } else {
                repo.loadCoverBitmap(comic.sourceKey, comic.cover)
            }
            coverBitmap = loaded
            coverLoadFailed = loaded == null
        }
    }

    // Keep list rows on the same per-cover extraction and cache key as Detail and grid cards.
    val coverAccentTokens = rememberOnlineComicAccentTokens(
        bitmap = coverBitmap,
        cacheKey = "${comic.sourceKey}::${comic.id}",
        palette = palette,
    )
    val chromaticCoverAccent by animateColorAsState(
        targetValue = coverAccentTokens.accent,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "onlineComicListCoverAccent",
    )
    val rowAccent = chromaticCoverAccent
    val glowCenterColor = chromaticCoverAccent
    val glowPeakAlpha = if (isLight) 0.19f else 0.27f

    val authorEyebrow = remember(comic.subtitle, comic.sourceName, showSourceBadge) {
        val author = comic.subtitle.trim()
        val hasAuthor = author.isNotEmpty() &&
            author != "未知" &&
            author != "未知作者" &&
            !author.equals(comic.sourceName.trim(), ignoreCase = true)
        when {
            showSourceBadge && hasAuthor -> "$author · ${comic.sourceName}"
            showSourceBadge -> comic.sourceName
            hasAuthor -> author
            else -> ""
        }
    }
    val tagsLine = remember(comic.tags, isLightNovel) {
        if (comic.tags.isNotEmpty()) {
            comic.tags.take(if (isLightNovel) 8 else 4).joinToString(" · ")
        } else {
            ""
        }
    }
    val descLine = remember(comic.description) {
        comic.description.trim()
    }
    val tagsOrDesc = remember(tagsLine, descLine) {
        tagsLine.ifBlank { descLine }
    }

    val progressPct = if (existingBook != null) {
        com.squartor.reader.model.formatReadingProgressPercent(existingBook.progress, existingBook.isFinished)
    } else {
        0
    }
    val hasReadingProgress = existingBook != null && progressPct > 0
    val progressFraction = (existingBook?.progress ?: 0.0).toFloat().coerceIn(0f, 1f)
    val novelFooterMeta = remember(isLightNovel, novelSummary?.wordCount, novelSummary?.updateDate) {
        if (!isLightNovel || novelSummary == null) {
            ""
        } else {
            listOfNotNull(
                novelSummary.wordCount.trim().takeIf { it.isNotEmpty() },
                novelSummary.updateDate.trim().takeIf { it.isNotEmpty() },
            ).joinToString(" · ")
        }
    }
    val statusLabel = remember(existingBook, progressPct, comic.stars, novelFooterMeta) {
        when {
            existingBook != null && (existingBook.isFinished || progressPct >= 100) -> "已读完"
            existingBook != null && progressPct > 0 -> relativeTimeAgoLabel(existingBook.lastReadAtMillis)
            existingBook != null && existingBook.lastReadAtMillis != null ->
                "${relativeTimeAgoLabel(existingBook.lastReadAtMillis)} · 未开始"
            existingBook != null -> "已加入书架"
            comic.stars != null && comic.stars > 0.0 -> String.format("%.1f ★", comic.stars)
            novelFooterMeta.isNotEmpty() -> novelFooterMeta
            else -> ""
        }
    }

    val rowInteraction = remember(comic.sourceKey, comic.id) { MutableInteractionSource() }
    val coverPressScaleAnim = remember(comic.sourceKey, comic.id) { Animatable(1f) }
    LaunchedEffect(rowInteraction) {
        var pressCount = 0
        rowInteraction.interactions.collect { interaction ->
            val wasPressed = pressCount > 0
            when (interaction) {
                is androidx.compose.foundation.interaction.PressInteraction.Press -> pressCount++
                is androidx.compose.foundation.interaction.PressInteraction.Release,
                is androidx.compose.foundation.interaction.PressInteraction.Cancel,
                -> pressCount = (pressCount - 1).coerceAtLeast(0)
            }
            val nowPressed = pressCount > 0
            if (nowPressed != wasPressed) {
                launch {
                    coverPressScaleAnim.animateTo(
                        targetValue = if (nowPressed) 0.968f else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(cardHeight),
    ) {
        // 1:1 ShelfListRowItem: ZERO grey press rectangle, ZERO long-press multi-select — pure tactile cover micro-scale!
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = rowInteraction,
                    indication = null,
                ) {
                    onSelect(coverBoundsRef[0], coverBitmap)
                }
                .padding(horizontal = 0.dp, vertical = rowVerticalPad),
        ) {
            val glowBitmap = remember { ShelfBookGlowBitmapCache.get() }
            val glowColorFilter = remember(glowCenterColor) { ColorFilter.tint(glowCenterColor) }
            Box(
                modifier = Modifier
                    .size(width = coverWidth, height = coverHeight)
                    .graphicsLayer {
                        val s = coverPressScaleAnim.value
                        scaleX = s
                        scaleY = s
                    }
                    .drawBehind {
                        val gAlpha = heroSlotAlphaProvider(comicKey).coerceIn(0f, 1f)
                        if (!powerSave && gAlpha > 0.002f) {
                            val glowRadius = size.height * 0.72f
                            val glowCenter = Offset(size.width * 0.50f, size.height * 0.52f)
                            val diameterPx = (glowRadius * 2f).roundToInt().coerceAtLeast(1)
                            drawImage(
                                image = glowBitmap,
                                dstOffset = IntOffset(
                                    (glowCenter.x - glowRadius).roundToInt(),
                                    (glowCenter.y - glowRadius).roundToInt(),
                                ),
                                dstSize = IntSize(diameterPx, diameterPx),
                                alpha = (glowPeakAlpha * gAlpha).coerceIn(0f, 1f),
                                colorFilter = glowColorFilter,
                            )
                            drawShelfLeadCoverRestingShadow(
                                left = 0f,
                                top = 0f,
                                width = size.width,
                                height = size.height,
                                cornerRadiusPx = coverCorner.toPx(),
                                isCompactList = true,
                                isLight = isLight,
                                alpha = gAlpha,
                            )
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                val b = coords.unclippedVisibleBoundsInRoot()
                                coverBoundsRef[0] = b
                                if (b != Rect.Zero) {
                                    liveCoverRects?.put(comicKey, rectToken to b)
                                } else if (liveCoverRects?.get(comicKey)?.first === rectToken) {
                                    liveCoverRects.remove(comicKey)
                                }
                            }
                        }
                        .drawWithContent {
                            if (heroSlotAlphaProvider(comicKey) <= 0.002f) return@drawWithContent
                            drawContent()
                        }
                        .clip(coverShape)
                        .background(placeholderBg)
                        .border(0.7.dp, rimColor, coverShape),
                ) {
                    if (comic.cover.isBlank() || coverLoadFailed) {
                        OnlineTypographicPlaceholderCover(
                            title = comic.title,
                            author = comic.subtitle,
                            palette = palette,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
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

            Spacer(modifier = Modifier.width(20.dp))

            // Right info column strictly aligned to `coverHeight` (top eyebrow 0dp flush, bottom footer 0dp flush!)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(coverHeight),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (authorEyebrow.isNotEmpty()) {
                        Text(
                            text = (if (hasReadingProgress && showSourceBadge && !authorEyebrow.contains(comic.sourceName)) "$authorEyebrow · ${comic.sourceName}" else authorEyebrow).displayAppZh(),
                            color = secondaryText,
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Spacer(modifier = Modifier.height(7.dp))
                    }

                    Text(
                        text = comic.title.ifBlank { "未命名漫画" }.displayAppZh(),
                        color = palette.text,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (isLightNovel) {
                        if (tagsLine.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = tagsLine.displayAppZh(),
                                color = subtitleText,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = if (descLine.isNotBlank()) 2 else 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (descLine.isNotBlank()) {
                            Spacer(modifier = Modifier.height(if (tagsLine.isNotBlank()) 4.dp else 6.dp))
                            Text(
                                text = descLine.displayAppZh(),
                                color = if (tagsLine.isNotBlank()) secondaryText else subtitleText,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = if (tagsLine.isNotBlank()) 1 else 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else if (tagsOrDesc.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = tagsOrDesc.displayAppZh(),
                            color = subtitleText,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (hasReadingProgress) {
                    Column(modifier = Modifier.fillMaxWidth()) {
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
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            if (showSourceBadge) {
                                val pillTint = chromaticCoverAccent
                                val pillBg = pillTint.copy(alpha = if (isLight) 0.10f else 0.15f)
                                val pillFg = pillTint
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(pillBg)
                                        .padding(horizontal = 7.5.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = comic.sourceName,
                                        color = pillFg,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        maxLines = 1,
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = "$progressPct%",
                                color = rowAccent,
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Bold,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        val trackColor = palette.text.copy(alpha = if (isLight) 0.10f else 0.13f)
                        val progressStartColor = remember(rowAccent, isLight) {
                            if (isLight) lerpColor(rowAccent, Color.White, 0.14f) else lerpColor(rowAccent, Color.White, 0.22f)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.5.dp)
                                .drawBehind {
                                    val r = size.height * 0.5f
                                    val radius = CornerRadius(r, r)
                                    drawRoundRect(color = trackColor, cornerRadius = radius)
                                    val fillW = (size.width * progressFraction).coerceAtLeast(size.height)
                                    drawRoundRect(
                                        brush = Brush.horizontalGradient(
                                            0.0f to progressStartColor,
                                            1.0f to rowAccent,
                                            startX = 0f,
                                            endX = fillW,
                                        ),
                                        size = Size(fillW.coerceAtMost(size.width), size.height),
                                        cornerRadius = radius,
                                    )
                                },
                        )
                    }
                } else {
                    // Unread / Explore comic: ZERO fake progress bar, ZERO redundant "在线漫画" filler, & ZERO duplicate source badge!
                    val trailingBadgeText = when {
                        showSourceBadge -> comic.sourceName
                        existingBook != null -> "在架"
                        else -> null
                    }
                    if (statusLabel.isNotEmpty() || trailingBadgeText != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = statusLabel,
                                color = mutedText,
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (trailingBadgeText != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                                val pillTint = chromaticCoverAccent
                                val pillBg = pillTint.copy(alpha = if (isLight) 0.10f else 0.14f)
                                val pillFg = pillTint
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(pillBg)
                                        .padding(horizontal = 8.dp, vertical = 2.5.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = trailingBadgeText,
                                        color = pillFg,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showDivider) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = dividerStartIndentDp)
                    .height(0.65.dp)
                    .background(dividerColor),
            )
        }
    }
}
