package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.model.AppPalette
import com.squartor.reader.novel.OnlineNovelDetails
import com.squartor.reader.novel.OnlineNovelSummary
import com.squartor.reader.drawHeroSlotPrebakedShadow
import com.squartor.reader.resolveHeroSlotShadowConfig
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.appleOpticalTracking
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Hero Cover Zone with Immersive Blurred Actual Cover Backdrop, centered editorial cover slot,
 * and centered editorial title + metadata line.
 */
@Composable
internal fun OnlineDetailHeroCoverSection(
    summaryKey: String,
    heroBookId: String = summaryKey,
    summary: VeneraComicSummary,
    loadedDetails: VeneraComicDetails?,
    novelDetails: OnlineNovelDetails?,
    novelSummary: OnlineNovelSummary?,
    isLightNovel: Boolean,
    coverBmp: Bitmap?,
    initiallyCachedCover: Boolean,
    coverLoadFailed: Boolean,
    displayTitle: String,
    displayAuthor: String,
    displayUpdateTime: String,
    topInset: Dp,
    heroCoverWidthDp: Dp,
    canvasBg: Color,
    auraPrimary: Color,
    auraSecondary: Color,
    isDark: Boolean,
    palette: AppPalette,
    suppressCloseHeroFlight: Boolean,
    isHeroSettledForMeasure: () -> Boolean,
    onMeasuredTargetRect: (Rect) -> Unit,
    readerSlotAlphaProvider: () -> Float,
    detailContentRevealAlphaProvider: () -> Float,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds(),
    ) {
        // Blurred Real Cover Backdrop feathered seamlessly into canvasBg.
        // Use matchParentSize() so the backdrop strictly hugs the Cover + Title + Meta column
        // (ZERO dead vertical void between Meta and Tags!) while finishing its gradient into
        // solid canvasBg well above the bottom edge so Android 16 HWUI never leaks a 1px seam.
        val loadedCover = coverBmp
        val preBlurredHeaderBmp by produceState(
            initialValue = OnlineComicBlurredHeaderCache.get(summaryKey),
            key1 = summaryKey,
            key2 = loadedCover,
        ) {
            val src = loadedCover
            if (src != null && !src.isRecycled) {
                value = OnlineComicBlurredHeaderCache.get(summaryKey)
                    ?: withContext(Dispatchers.Default) {
                        OnlineComicBlurredHeaderCache.getOrCreate(summaryKey, src)
                    }
            }
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(bottom = 18.dp)
                .clipToBounds(),
        ) {
            val headerBackdropBmp = preBlurredHeaderBmp?.takeIf { !it.isRecycled }
            val headerBackdropImg = remember(headerBackdropBmp) { headerBackdropBmp?.asImageBitmap() }
            if (headerBackdropImg != null) {
                Image(
                    bitmap = headerBackdropImg,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier
                        .fillMaxSize()
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            scaleX = 1.10f
                            scaleY = 1.10f
                            alpha = if (isDark) 0.78f else 0.84f
                        },
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to canvasBg.copy(alpha = if (isDark) 0.18f else 0.24f),
                                    0.38f to canvasBg.copy(alpha = if (isDark) 0.48f else 0.46f),
                                    0.72f to canvasBg.copy(alpha = 0.96f),
                                    0.86f to canvasBg,
                                    1.0f to canvasBg,
                                ),
                            ),
                        ),
                )
            } else {
                // Pure Apple canvas when coverless or before cover loads (zero ambient radial halo).
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(canvasBg),
                )
            }
        }
        // Solid canvasBg overlap band sitting OUTSIDE the clipped backdrop box so 1/3-res
        // close-freeze scaling can never leak a 1px subpixel clip seam below the header.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .align(Alignment.BottomCenter)
                .background(canvasBg),
        )

        // Centered Editorial Cover + Title + Meta (unified vertical rhythm with bottom breathing room)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = topInset + 10.dp + 44.dp + 12.dp, start = 16.dp, end = 16.dp, bottom = 14.dp),
        ) {
            // Centered Hero Cover Slot (participates in BOTH Explore->Detail Hero AND Detail->Reader Hero!)
            val detailCoverShadowConfig = remember(isDark, auraPrimary) {
                resolveHeroSlotShadowConfig(
                    slotKind = HeroLandingSlotKind.ComicDetailCover,
                    isLight = !isDark,
                    readingNowAmbientColor = auraPrimary,
                )
            }
            Box(
                modifier = Modifier
                    .width(heroCoverWidthDp)
                    .aspectRatio(0.71f)
                    .onGloballyPositioned { coords ->
                        // Never overwrite target rect while Layer 1 is scaled/translated
                        // during Hero flight, otherwise the flying cover chases a moving
                        // target and snaps on the final frame.
                        if (coords.isAttached && isHeroSettledForMeasure()) {
                            onMeasuredTargetRect(coords.unclippedBoundsInRoot())
                        }
                    }
                    .drawBehind {
                        // Share the exact same PrebakedOuterShadow config as MainHeroTransitions
                        // (`ComicDetailCover`) so Reader -> Detail Hero landing has ZERO shadow pop!
                        val slotAlpha = readerSlotAlphaProvider().coerceIn(0f, 1f)
                        if (slotAlpha > 0.003f) {
                            drawHeroSlotPrebakedShadow(
                                scope = this,
                                left = 0f,
                                top = 0f,
                                width = size.width,
                                height = size.height,
                                elevationPx = detailCoverShadowConfig.elevationDp.dp.toPx(),
                                tint = detailCoverShadowConfig.tint,
                                alpha = slotAlpha,
                                cornerRadiusPx = 16.dp.toPx(),
                            )
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = readerSlotAlphaProvider()
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isDark) Color(0xFF1F222D) else Color(0xFFE9ECF2)),
                ) {
                    val effectiveCoverUrl = loadedDetails?.cover?.ifBlank { summary.cover } ?: summary.cover
                    if (loadedCover == null && (isLightNovel || effectiveCoverUrl.isBlank() || coverLoadFailed)) {
                        OnlineTypographicPlaceholderCover(
                            title = displayTitle,
                            author = displayAuthor,
                            palette = palette,
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            maxLines = 4,
                            contentPadding = 12.dp,
                            formatLabel = resolveOnlineTypographicFormatEyebrow(
                                isLightNovel = isLightNovel,
                                sourceName = summary.sourceName,
                            ),
                            bookId = heroBookId,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        OnlineComicCoverImage(
                            bitmap = loadedCover,
                            initiallyCached = initiallyCachedCover,
                            contentDescription = displayTitle,
                            palette = palette,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Editorial Title + Meta
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val ca = detailContentRevealAlphaProvider()
                        alpha = ca
                        translationY = if (suppressCloseHeroFlight) 0f else (1f - ca) * 18f
                    },
            ) {
                Text(
                    text = displayTitle.displayAppZh(),
                    color = palette.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = appleOpticalTracking(20.sp, isCjk = true),
                    lineHeight = 26.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(8.dp))
                val compactUpdateDate = remember(displayUpdateTime) {
                    displayUpdateTime.trim().substringBefore('T').substringBefore(' ')
                }
                val novelWordCount = remember(isLightNovel, novelDetails, novelSummary) {
                    if (!isLightNovel) {
                        ""
                    } else {
                        novelDetails?.summary?.wordCount?.trim().orEmpty()
                            .ifBlank { novelSummary?.wordCount?.trim().orEmpty() }
                    }
                }
                val novelUpdateDate = remember(isLightNovel, novelDetails, novelSummary) {
                    if (!isLightNovel) {
                        ""
                    } else {
                        novelDetails?.summary?.updateDate?.trim().orEmpty()
                            .ifBlank { novelSummary?.updateDate?.trim().orEmpty() }
                    }
                }
                // Omit redundant chapter count (already shown on the `章节目录 N` tab right below)
                // so word count & update date stay unobstructed, with automatic marquee fallback if long.
                val metaLine = buildList {
                    if (displayAuthor.isNotBlank()) add(displayAuthor)
                    if (summary.sourceName.isNotBlank() && !summary.sourceName.equals(displayAuthor, ignoreCase = true)) {
                        add(summary.sourceName)
                    }
                    if (novelWordCount.isNotBlank()) {
                        add(novelWordCount)
                    }
                    val resolvedDate = if (isLightNovel) novelUpdateDate else compactUpdateDate
                    if (resolvedDate.isNotBlank()) {
                        add(resolvedDate)
                    }
                }.joinToString(" · ")
                if (metaLine.isNotBlank()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = metaLine.displayAppZh(),
                            color = palette.muted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.basicMarquee(
                                iterations = Int.MAX_VALUE,
                                initialDelayMillis = 1500,
                                repeatDelayMillis = 2400,
                                velocity = 28.dp,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Centered Multi-Row Tag Cloud (`FlowRow`) with direct tag search on tap (both Light Novel & Comic)
 * and clipboard copy on long-press, automatically wrapping cleanly across 2+ rows with an expand/collapse
 * toggle when a book carries more than 12 tags.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun OnlineDetailTagStripRow(
    taggedItems: List<Pair<String, String>>,
    isLightNovel: Boolean,
    sourceKey: String,
    palette: AppPalette,
    canvasBg: Color,
    chipGlassBg: Color,
    rimCol: Color,
    detailContentRevealAlphaProvider: () -> Float,
    onTagCopied: (String) -> Unit,
    onComicTagClicked: (sourceKey: String, namespace: String, tag: String) -> Unit,
) {
    val cleanTags = remember(taggedItems) {
        taggedItems.filterNot { (_, tag) ->
            com.squartor.reader.novel.LegadoMetadataNormalizer.isStatMetadataTag(tag)
        }
    }
    AnimatedVisibility(
        visible = cleanTags.isNotEmpty(),
        enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
            expandVertically(
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 420f),
                expandFrom = Alignment.Top,
            ),
        exit = ExitTransition.None,
    ) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scrollState = rememberScrollState()

    // Balance tags into 1 row (when compact) or 2 synchronized rows that glide horizontally together (zero expand/collapse).
    val tagRows: List<List<Pair<String, String>>> = remember(cleanTags) {
        fun estimateChipUnits(raw: String): Float {
            var u = 3.2f
            for (ch in raw) {
                u += if (ch.code > 0x7F) 1.0f else 0.58f
            }
            return u
        }
        val totalUnits = cleanTags.sumOf { estimateChipUnits(it.second).toDouble() }.toFloat()
        if (cleanTags.size <= 5 && totalUnits <= 26f) {
            listOf(cleanTags)
        } else {
            val row1 = ArrayList<Pair<String, String>>()
            val row2 = ArrayList<Pair<String, String>>()
            var w1 = 0f
            var w2 = 0f
            for (entry in cleanTags) {
                val u = estimateChipUnits(entry.second)
                if (w1 <= w2) {
                    row1.add(entry)
                    w1 += u
                } else {
                    row2.add(entry)
                    w2 += u
                }
            }
            if (row2.isEmpty()) listOf(row1) else listOf(row1, row2)
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
    Spacer(modifier = Modifier.height(14.dp))
    val hasHorizontalOverflow = scrollState.maxValue in 1 until Int.MAX_VALUE
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = detailContentRevealAlphaProvider()
                if (hasHorizontalOverflow) {
                    compositingStrategy = CompositingStrategy.Offscreen
                }
            }
            .drawWithContent {
                drawContent()
                val maxScroll = scrollState.maxValue
                if (maxScroll in 1 until Int.MAX_VALUE) {
                    val w = size.width
                    val h = size.height
                    if (w > 1f && h > 1f) {
                        val fadePx = 28.dp.toPx()
                        val rampPx = (fadePx * 0.45f).coerceAtLeast(1f)
                        val leftFrac = (scrollState.value / rampPx).coerceIn(0f, 1f)
                        val rightFrac = ((maxScroll - scrollState.value).coerceAtLeast(0) / rampPx).coerceIn(0f, 1f)
                        val leftW = (fadePx * leftFrac).coerceAtMost(w * 0.35f)
                        val rightW = (fadePx * rightFrac).coerceAtMost(w * 0.35f)
                        if (leftW > 0.5f) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startX = 0f,
                                    endX = leftW,
                                ),
                                topLeft = Offset.Zero,
                                size = Size(leftW, h),
                                blendMode = BlendMode.DstOut,
                            )
                        }
                        if (rightW > 0.5f) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, Color.Black),
                                    startX = w - rightW,
                                    endX = w,
                                ),
                                topLeft = Offset(w - rightW, 0f),
                                size = Size(rightW, h),
                                blendMode = BlendMode.DstOut,
                            )
                        }
                    }
                }
            },
    ) {
        val minContentWidth = (maxWidth - 32.dp).coerceAtLeast(0.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
        ) {
            Column(
                horizontalAlignment = if (hasHorizontalOverflow) Alignment.Start else Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.widthIn(min = minContentWidth),
            ) {
                tagRows.forEach { rowEntries ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(
                            7.dp,
                            if (hasHorizontalOverflow) Alignment.Start else Alignment.CenterHorizontally,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        rowEntries.forEach { (tagNamespace, tag) ->
                            val displayTag = tag.displayAppZh()
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(28.dp)
                                    .clip(CircleShape)
                                    .combinedClickable(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onComicTagClicked(sourceKey, tagNamespace, tag)
                                        },
                                        onLongClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            runCatching {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText(if (isLightNovel) "novel_tag" else "comic_tag", displayTag))
                                            }
                                            onTagCopied("已复制「$displayTag」")
                                        },
                                    )
                                    .background(chipGlassBg, CircleShape)
                                    .padding(horizontal = 12.dp),
                            ) {
                                Text(
                                    text = displayTag,
                                    color = palette.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
    }
}

/**
 * Action Row (Multi-Shelf Bookmark Orb + Dominant Reading CTA Capsule) + Compact Collapsible Open-Canvas Synopsis.
 */
@Composable
internal fun OnlineDetailActionAndSynopsisSection(
    inShelf: Boolean,
    isLightNovel: Boolean,
    loadedDetails: VeneraComicDetails?,
    actionBusy: Boolean,
    pendingAutoStartReading: Boolean,
    effectiveCurrentChapterIndex: Int?,
    resumeChapterTitle: String?,
    synopsisExpanded: Boolean,
    onToggleSynopsis: () -> Unit,
    onOpenShelfSheet: () -> Unit,
    onStartReadingClick: (Int) -> Unit,
    palette: AppPalette,
    isDark: Boolean,
    accentOnGlass: Color,
    primarySolidBg: Color,
    suppressCloseHeroFlight: Boolean,
    detailContentRevealAlphaProvider: () -> Float,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current

    // ── Action Row: Multi-Shelf Bookmark Orb [ 🔖 ] + Dominant Reading CTA ──
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 0.dp)
            .graphicsLayer {
                if (suppressCloseHeroFlight) {
                    alpha = 1f
                    translationY = 0f
                } else {
                    val ca = detailContentRevealAlphaProvider()
                    alpha = ca
                    translationY = (1f - ca) * 20f
                }
            },
    ) {
        // Bookmark Orb -> opens Multi-Select `加入书架` Bottom Sheet
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .glassPressable(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenShelfSheet()
                    },
                    shape = CircleShape,
                    tier = GlassPressTier.Orb,
                    isDarkSurface = isDark,
                )
                .clip(CircleShape)
                .background(if (!isDark) Color(0xFFF0F1F4) else com.squartor.reader.ui.theme.SquartorSurfaces.InsetOrbDark),
        ) {
            Icon(
                imageVector = if (inShelf) SquartorIcons.Bookmark else SquartorIcons.BookmarkBorder,
                contentDescription = "加入书架",
                tint = if (inShelf) accentOnGlass else palette.text,
                modifier = Modifier.size(21.dp),
            )
        }

        // Dominant Start / Continue Reading CTA Capsule:
        // Keep full cover-harmonized primarySolidBg from Frame 0 (ZERO muddy-to-bright color snap when chapters finish loading!).
        val showCtaSpinner = actionBusy || (pendingAutoStartReading && loadedDetails == null)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    ambientColor = primarySolidBg.copy(alpha = 0.34f),
                    spotColor = primarySolidBg.copy(alpha = 0.38f),
                )
                .glassPressable(
                    onClick = {
                        if (!showCtaSpinner) {
                            onStartReadingClick(effectiveCurrentChapterIndex ?: 0)
                        }
                    },
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = true,
                )
                .clip(CircleShape)
                .background(primarySolidBg)
                .padding(horizontal = 18.dp),
        ) {
            if (showCtaSpinner) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.2.dp,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = SquartorIcons.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                    val novelEmptyChapters = isLightNovel && loadedDetails != null && loadedDetails.chapters.isEmpty()
                    val ctaLabel = when {
                        novelEmptyChapters -> "暂无在线章节"
                        effectiveCurrentChapterIndex != null && !resumeChapterTitle.isNullOrBlank() ->
                            "继续阅读 · $resumeChapterTitle"
                        effectiveCurrentChapterIndex != null -> "继续阅读"
                        else -> "开始阅读"
                    }
                    AnimatedContent(
                        targetState = ctaLabel,
                        transitionSpec = {
                            (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 3 })
                                .togetherWith(
                                    fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                                        slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { -it / 3 },
                                )
                        },
                        label = "comicDetailCtaLabel",
                    ) { labelText ->
                        Text(
                            text = labelText,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    // ── Optional Compact Collapsible Synopsis on Open Canvas (ZERO box!) ──
    val descText = loadedDetails?.description?.trim().orEmpty()
    val shownDesc = descText.displayAppZh()
    val expandFrac by animateFloatAsState(
        targetValue = if (synopsisExpanded) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.90f,
            stiffness = 340f,
            visibilityThreshold = 0.001f,
        ),
        label = "detailSynopsisExpandFrac",
    )
    val synopsisMeasurer = rememberTextMeasurer()
    val baseSynopsisStyle = LocalTextStyle.current
    val synopsisStyle = remember(baseSynopsisStyle) {
        baseSynopsisStyle.merge(
            TextStyle(
                fontSize = 13.sp,
                lineHeight = 19.5.sp,
            ),
        )
    }
    AnimatedVisibility(
        visible = descText.isNotBlank(),
        enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
            expandVertically(
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 420f),
                expandFrom = Alignment.Top,
            ),
        exit = ExitTransition.None,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp)
                .graphicsLayer {
                    alpha = detailContentRevealAlphaProvider()
                },
        ) {
            val maxWidthPx = constraints.maxWidth.coerceAtLeast(1)
            val collapsedMeasure = remember(shownDesc, maxWidthPx, synopsisStyle) {
                synopsisMeasurer.measure(
                    text = shownDesc,
                    style = synopsisStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    constraints = Constraints(maxWidth = maxWidthPx),
                )
            }
            val fullMeasure = remember(shownDesc, maxWidthPx, synopsisStyle) {
                synopsisMeasurer.measure(
                    text = shownDesc,
                    style = synopsisStyle,
                    maxLines = Int.MAX_VALUE,
                    constraints = Constraints(maxWidth = maxWidthPx),
                )
            }
            val hMin = collapsedMeasure.size.height.coerceAtLeast(1)
            val hMax = fullMeasure.size.height.coerceAtLeast(hMin)
            val hasOverflow = fullMeasure.lineCount > 2 && hMax > hMin
            val frac = expandFrac.coerceIn(0f, 1f)
            val showBottomFeather = hasOverflow && frac > 0.004f && frac < 0.995f
            val collapsedOverlayAlpha = if (hasOverflow) (1f - frac / 0.14f).coerceIn(0f, 1f) else 0f
            val fullTextAlpha = if (hasOverflow) (frac / 0.14f).coerceIn(0f, 1f) else 1f
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (hasOverflow) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onToggleSynopsis,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .clipToBounds()
                    .layout { measurable, innerConstraints ->
                        val placeable = measurable.measure(
                            innerConstraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
                        )
                        val targetH = if (!hasOverflow) {
                            placeable.height
                        } else {
                            val clampedMin = hMin.coerceAtMost(placeable.height.coerceAtLeast(hMin))
                            val clampedMax = hMax.coerceAtLeast(clampedMin)
                            (clampedMin + (clampedMax - clampedMin) * frac).roundToInt()
                                .coerceIn(clampedMin, clampedMax)
                        }
                        layout(placeable.width, targetH) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        if (showBottomFeather && size.height > 8f) {
                            val fadeH = (26.dp.toPx()).coerceAtMost(size.height * 0.45f)
                            val featherStrength = (1f - frac).coerceIn(0f, 1f)
                            val featherBg = palette.unifiedCanvasBackground
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    1f to featherBg.copy(alpha = 0.92f * featherStrength),
                                    startY = size.height - fadeH,
                                    endY = size.height,
                                ),
                                topLeft = Offset(0f, size.height - fadeH),
                                size = Size(size.width, fadeH),
                            )
                        }
                    },
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (fullTextAlpha > 0.002f) {
                        Text(
                            text = shownDesc,
                            color = palette.muted,
                            style = synopsisStyle,
                            maxLines = Int.MAX_VALUE,
                            modifier = Modifier.graphicsLayer {
                                alpha = fullTextAlpha
                            },
                        )
                    }
                    if (hasOverflow && collapsedOverlayAlpha > 0.002f) {
                        Text(
                            text = shownDesc,
                            color = palette.muted,
                            style = synopsisStyle,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.graphicsLayer {
                                alpha = collapsedOverlayAlpha
                            },
                        )
                    }
                }
            }
        }
    }
}
