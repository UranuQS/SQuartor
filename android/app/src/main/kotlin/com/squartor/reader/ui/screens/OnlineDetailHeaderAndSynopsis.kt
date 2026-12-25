package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import kotlin.math.roundToInt
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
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
import com.squartor.reader.ui.glass.WaterfallCoverBackdropHostState
import com.squartor.reader.ui.glass.WaterfallWaveLiquidGlassCurtain
import com.squartor.reader.ui.glass.appleOpticalTracking
import com.squartor.reader.ui.glass.computeLightColorWashPalette
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.washLegibleTextShadow
import com.squartor.reader.ui.glass.ios27GlassSurface

internal data class DetailLayout1HeaderMetrics(
    val waterfallBackdropHeightDp: Dp,
    val coverTopDp: Dp,
    val straddleOverlapDp: Dp,
    val rightColumnTopPaddingDp: Dp,
    val collapseThresholdDp: Dp,
)

/**
 * Computes screen-height-proportional Layout 1 banner & straddling-cover geometry so BOTH 9:16
 * and tall 9:20 / 21:9 phones match the approved mockup's relative visual proportions 1:1:
 * - Banner container = `32.5% H` (`~277dp` on 852dp Meizu 20) with tight `16dp` wave edge so vivid
 *   banner illustration fills `0%..~29.3% H` and the wave seam finishes right at `~31.0% H`.
 * - Left cover (`~34.5% W × 0.71`) straddles `~37%` of its height cleanly across the wave seam,
 *   while the right editorial column starts immediately beneath the wave (`~6..10dp` gap, zero
 *   empty white trench) and aligns its 2nd tag row nearly flush with the cover bottom.
 */
internal fun computeDetailLayout1HeaderMetrics(
    windowHeightDp: Dp,
    topInset: Dp,
    heroCoverWidthDp: Dp,
): DetailLayout1HeaderMetrics {
    val coverHeightDp = heroCoverWidthDp / 0.71f
    // Proportional to screen height (~30.5% H, `~260dp` on 852dp Meizu 20) with sculptural silk arch
    // finishing at `~28.2%~29.6% H` so banner proportion matches Layout 1 mockup 1:1 on 9:16 & 9:20.
    val waterfallBackdropHeightDp = (windowHeightDp * 0.305f).coerceIn(
        topInset + 198.dp,
        topInset + 272.dp,
    )
    // Cover straddles ~38% of its height cleanly across the silk arch (`~71dp` on 133dp cover),
    // leaving right-aligned title snug beneath the arch (`~8..12dp` gap, ZERO white trench) and
    // keeping the 2nd tag row strictly flush inside the cover bottom edge.
    val straddleOverlapDp = (coverHeightDp * 0.38f).coerceIn(66.dp, 76.dp)
    val coverTopDp = (waterfallBackdropHeightDp - straddleOverlapDp).coerceAtLeast(topInset + 72.dp)
    val rightColumnTopPaddingDp = (straddleOverlapDp - 16.dp).coerceAtLeast(44.dp)
    val collapseThresholdDp = (waterfallBackdropHeightDp - topInset - 12.dp).coerceAtLeast(180.dp)
    return DetailLayout1HeaderMetrics(
        waterfallBackdropHeightDp = waterfallBackdropHeightDp,
        coverTopDp = coverTopDp,
        straddleOverlapDp = straddleOverlapDp,
        rightColumnTopPaddingDp = rightColumnTopPaddingDp,
        collapseThresholdDp = collapseThresholdDp,
    )
}

/**
 * Layout 1 Straddling Widescreen Pencil-Sketch Banner + Left-Aligned Cover & Right Editorial Meta:
 * - Screen-height-proportional top widescreen banner (`~32.5% H`, vivid art to `~29.3% H`, tight
 *   `16.dp` sweeping silk wave finishing at `~31.0% H`) synced 1:1 with the Waterfall filter &
 *   book `auraPrimary` seed, zero Gaussian blur + 5-tap GPU lineart sharpening.
 * - Left crisp full-color cover (`~34.5% W × 0.71`) straddles the flowing seam (~35% over banner,
 *   ~65% over pure `canvasBg`), while right-aligned title, author/metadata, and natural-order
 *   compact 2-row tag pills sit cleanly right below the wave on 100% solid `canvasBg`.
 */
@OptIn(ExperimentalFoundationApi::class)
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
    windowWidthPx: Float = 0f,
    windowHeightDp: Dp,
    heroCoverWidthDp: Dp,
    @Suppress("UNUSED_PARAMETER") canvasBg: Color,
    auraPrimary: Color,
    @Suppress("UNUSED_PARAMETER") auraSecondary: Color,
    isDark: Boolean,
    palette: AppPalette,
    suppressCloseHeroFlight: Boolean,
    isHeroSettledForMeasure: () -> Boolean,
    onMeasuredTargetRect: (Rect) -> Unit,
    readerSlotAlphaProvider: () -> Float,
    detailContentRevealAlphaProvider: () -> Float,
    taggedItems: List<Pair<String, String>> = emptyList(),
    @Suppress("UNUSED_PARAMETER") chipGlassBg: Color = if (isDark) Color.White.copy(alpha = 0.09f) else Color(0xFFF1F2F6),
    onTagCopied: (String) -> Unit = {},
    onComicTagClicked: (sourceKey: String, namespace: String, tag: String) -> Unit = { _, _, _ -> },
    onTagTapMenu: ((sourceKey: String, namespace: String, tag: String, anchorBoundsInRoot: Rect, edgeMask: com.squartor.reader.ui.glass.TagStripEdgeMask?) -> Unit)? = null,
    hiddenTagKey: String? = null,
    hiddenTagAlphaProvider: (() -> Float)? = null,
    onHiddenTagBoundsUpdated: ((Rect) -> Unit)? = null,
    inShelf: Boolean = false,
    actionBusy: Boolean = false,
    pendingAutoStartReading: Boolean = false,
    effectiveCurrentChapterIndex: Int? = null,
    resumeChapterTitle: String? = null,
    onOpenShelfSheet: () -> Unit = {},
    onStartReadingClick: (Int) -> Unit = {},
    accentOnGlass: Color = auraPrimary,
    primarySolidBg: Color = auraPrimary,
) {
    val isLight = !isDark
    val loadedCover = coverBmp
    val headerMetrics = remember(windowHeightDp, topInset, heroCoverWidthDp) {
        computeDetailLayout1HeaderMetrics(
            windowHeightDp = windowHeightDp,
            topInset = topInset,
            heroCoverWidthDp = heroCoverWidthDp,
        )
    }
    val coverTopDp = headerMetrics.coverTopDp

    val cleanTags = remember(taggedItems) {
        taggedItems.filterNot { (_, tag) ->
            com.squartor.reader.novel.LegadoMetadataNormalizer.isStatMetadataTag(tag)
        }
    }
    // ReadingNow-parity sunlit wash white ink & inset pill styling over the jewel-tinted wave glass
    // (automatically falls back to dark ink when a book has no cover and rests on pure #FFFFFF canvas).
    val useWashWhiteInk = isLight && loadedCover != null
    val detailWash = remember(auraPrimary) { computeLightColorWashPalette(auraPrimary) }
    val headerTitleColor = when {
        useWashWhiteInk -> detailWash.inkPrimary
        isDark -> palette.text
        else -> palette.text
    }
    val headerMetaColor = when {
        useWashWhiteInk -> detailWash.inkSecondary
        isDark -> Color.White.copy(alpha = 0.78f)
        else -> Color(0xFF4F5561)
    }
    val headerTitleHalo = remember(useWashWhiteInk, isDark, detailWash) {
        when {
            useWashWhiteInk -> washLegibleTextShadow(detailWash, subtle = false)
            isDark -> glassLegibleTextShadow(isLight = false)
            else -> null
        }
    }
    val headerSubtleHalo = remember(useWashWhiteInk, isDark, detailWash) {
        when {
            useWashWhiteInk -> washLegibleTextShadow(detailWash, subtle = true)
            isDark -> glassLegibleTextShadow(isLight = false, subtle = true)
            else -> null
        }
    }
    // Tag pill surface matching ReadingNow's `FootprintSoftTile` translucent white inset (`White @ 17%`
    // in Light Mode over sunlit jewel glass, `White @ 10%` in Dark Mode, zero outer drop shadow).
    val onGlassTagBg = when {
        useWashWhiteInk -> Color.White.copy(alpha = 0.17f)
        isDark -> Color.White.copy(alpha = 0.10f)
        else -> Color(0xFFF1F2F6)
    }
    val onGlassTagTextColor = when {
        useWashWhiteInk -> detailWash.inkPrimary
        isDark -> Color.White.copy(alpha = 0.90f)
        else -> Color(0xFF2B303A)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Left Straddling Cover + Right Editorial Title/Meta/Tags Row
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = coverTopDp, start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            // Left Straddling Hero Cover Slot (participates in BOTH Explore->Detail Hero AND Detail->Reader Hero!)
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
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 4,
                            contentPadding = 10.dp,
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

            // Scheme A Universal Flush-Bottom Right Editorial Column:
            // Locked strictly to the cover's lower height (`coverHeightDp - rightColumnTopPaddingDp`)
            // with `SpaceBetween`: Title + clean 1-or-2-line Meta sit snug below the liquid glass wave,
            // and Tags pin dead-flush to the exact bottom edge of the left cover on EVERY book
            // (short books never float, long 2-3 line titles auto-compact tags to 1 smooth horizontal row).
            val coverHeightDp = heroCoverWidthDp / 0.71f
            val rightColumnExactHeightDp = (coverHeightDp - headerMetrics.rightColumnTopPaddingDp)
                .coerceAtLeast(112.dp)
            val resolvedTitleText = displayTitle.displayAppZh()
            val titleFontSize = when {
                resolvedTitleText.length > 22 -> 17.sp
                resolvedTitleText.length > 12 -> 18.5.sp
                else -> 21.sp
            }
            val titleLineHeight = when {
                resolvedTitleText.length > 22 -> 21.sp
                resolvedTitleText.length > 12 -> 22.5.sp
                else -> 25.sp
            }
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
            val authorSourceLine = remember(displayAuthor, summary.sourceName) {
                buildList {
                    if (displayAuthor.isNotBlank()) add(displayAuthor)
                    if (summary.sourceName.isNotBlank() && !summary.sourceName.equals(displayAuthor, ignoreCase = true)) {
                        add(summary.sourceName)
                    }
                }.joinToString(" · ")
            }.displayAppZh()
            val resolvedDate = if (isLightNovel) novelUpdateDate else compactUpdateDate
            val statDateLine = remember(novelWordCount, resolvedDate) {
                buildList {
                    if (novelWordCount.isNotBlank()) add(novelWordCount)
                    if (resolvedDate.isNotBlank()) add(resolvedDate)
                }.joinToString(" · ")
            }.displayAppZh()
            // Keep short `author · source · date` on 1 sleek line (e.g. `いぬちく · Komiic · 2026-9-28`),
            // and split `author · source` / `wordCount · date` cleanly into 2 non-wrapping lines otherwise
            // so `27.4万字` is never split mid-word and update dates are never clipped.
            val useSingleMetaLine = statDateLine.isBlank() ||
                authorSourceLine.isBlank() ||
                (novelWordCount.isBlank() && authorSourceLine.length + statDateLine.length <= 22)
            val singleMetaLine = remember(useSingleMetaLine, authorSourceLine, statDateLine) {
                if (!useSingleMetaLine) {
                    ""
                } else {
                    listOf(authorSourceLine, statDateLine).filter { it.isNotBlank() }.joinToString(" · ")
                }
            }
            val metaLineCount = when {
                authorSourceLine.isBlank() && statDateLine.isBlank() -> 0
                useSingleMetaLine -> 1
                else -> 2
            }
            val titleMeasurer = rememberTextMeasurer()
            val densityLocal = LocalDensity.current

            val maxWidthPx = if (windowWidthPx > 0f) {
                (windowWidthPx - with(densityLocal) { (heroCoverWidthDp + 46.dp).toPx() })
                    .roundToInt()
                    .coerceAtLeast(1)
            } else {
                with(densityLocal) { 210.dp.toPx() }.roundToInt().coerceAtLeast(1)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = headerMetrics.rightColumnTopPaddingDp)
                    .height(rightColumnExactHeightDp)
                    .graphicsLayer {
                        val ca = detailContentRevealAlphaProvider()
                        alpha = ca
                        translationY = if (suppressCloseHeroFlight) 0f else (1f - ca) * 14f
                    },
            ) {
                val detailUiFontFamily = LocalTextStyle.current.fontFamily
                val titleStyle = TextStyle(
                    fontFamily = detailUiFontFamily,
                    color = headerTitleColor,
                    fontSize = titleFontSize,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = appleOpticalTracking(titleFontSize, isCjk = true),
                    lineHeight = titleLineHeight,
                    shadow = headerTitleHalo,
                )
                val metaStyle = TextStyle(
                    color = headerMetaColor,
                    fontSize = 12.5.sp,
                    lineHeight = 16.5.sp,
                    shadow = headerSubtleHalo,
                )
                val measuredTitleHeightDp = remember(resolvedTitleText, titleStyle, maxWidthPx) {
                    val res = titleMeasurer.measure(
                        text = resolvedTitleText,
                        style = titleStyle,
                        constraints = Constraints(maxWidth = maxWidthPx),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    with(densityLocal) { res.size.height.toDp() }
                }
                val metaHeightDp = when (metaLineCount) {
                    0 -> 0.dp
                    1 -> 16.5.dp
                    else -> 34.dp
                }
                val titleMetaGapDp = if (metaLineCount > 0) 4.dp else 0.dp
                val remainingForTagsDp = rightColumnExactHeightDp - measuredTitleHeightDp - titleMetaGapDp - metaHeightDp - 6.dp
                // 2 rows of 24dp tags + 6dp gap = 54dp; if title+meta consumes more space (e.g. 2-3 line
                // light novel titles), auto-compact tags to 1 smooth horizontal row so bottom stays 100% flush!
                val maxTagRows = if (remainingForTagsDp >= 54.dp) 2 else 1
                val effectiveTitleMaxLines = if (cleanTags.isNotEmpty() && remainingForTagsDp < 24.dp) 2 else 3

                Column(
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = if (cleanTags.isNotEmpty()) Arrangement.SpaceBetween else Arrangement.Top,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.Start,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = resolvedTitleText,
                            style = titleStyle,
                            textAlign = TextAlign.Start,
                            maxLines = effectiveTitleMaxLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (metaLineCount == 1 && singleMetaLine.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = singleMetaLine,
                                style = metaStyle,
                                textAlign = TextAlign.Start,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else if (metaLineCount == 2) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = authorSourceLine,
                                style = metaStyle,
                                textAlign = TextAlign.Start,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = statDateLine,
                                style = metaStyle,
                                textAlign = TextAlign.Start,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Bottom-anchored inline tag strip (fade-in only so fixed column height NEVER jumps!)
                    AnimatedVisibility(
                        visible = cleanTags.isNotEmpty(),
                        enter = fadeIn(tween(220, easing = FastOutSlowInEasing)),
                        exit = ExitTransition.None,
                    ) {
                        OnlineDetailInlineRightTagStrip(
                            cleanTags = cleanTags,
                            isLightNovel = isLightNovel,
                            sourceKey = summary.sourceKey,
                            chipGlassBg = onGlassTagBg,
                            chipTextColor = onGlassTagTextColor,
                            chipTextShadow = headerSubtleHalo,
                            maxRows = maxTagRows,
                            onTagCopied = onTagCopied,
                            onComicTagClicked = onComicTagClicked,
                            onTagTapMenu = onTagTapMenu,
                            hiddenTagKey = hiddenTagKey,
                            hiddenTagAlphaProvider = hiddenTagAlphaProvider,
                            onHiddenTagBoundsUpdated = onHiddenTagBoundsUpdated,
                        )
                    }
                }
            }
            }

            // Action Row (Multi-Shelf Bookmark Orb + Dominant Reading CTA Capsule) sits directly inside
            // the full-block curved-wave Liquid Glass curtain as it quintic-melts cleanly into `canvasBg`.
            OnlineDetailActionRow(
                inShelf = inShelf,
                isLightNovel = isLightNovel,
                loadedDetails = loadedDetails,
                actionBusy = actionBusy,
                pendingAutoStartReading = pendingAutoStartReading,
                effectiveCurrentChapterIndex = effectiveCurrentChapterIndex,
                resumeChapterTitle = resumeChapterTitle,
                onOpenShelfSheet = onOpenShelfSheet,
                onStartReadingClick = onStartReadingClick,
                palette = palette,
                isDark = isDark,
                accentOnGlass = accentOnGlass,
                primarySolidBg = primarySolidBg,
                suppressCloseHeroFlight = suppressCloseHeroFlight,
                detailContentRevealAlphaProvider = detailContentRevealAlphaProvider,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun OnlineDetailInlineRightTagStrip(
    cleanTags: List<Pair<String, String>>,
    isLightNovel: Boolean,
    sourceKey: String,
    chipGlassBg: Color,
    chipTextColor: Color,
    chipTextShadow: androidx.compose.ui.graphics.Shadow? = null,
    maxRows: Int = 2,
    onTagCopied: (String) -> Unit,
    onComicTagClicked: (sourceKey: String, namespace: String, tag: String) -> Unit,
    onTagTapMenu: ((sourceKey: String, namespace: String, tag: String, anchorBoundsInRoot: Rect, edgeMask: com.squartor.reader.ui.glass.TagStripEdgeMask?) -> Unit)? = null,
    hiddenTagKey: String? = null,
    hiddenTagAlphaProvider: (() -> Float)? = null,
    onHiddenTagBoundsUpdated: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val blockedTags = com.squartor.reader.ui.glass.LocalReadingStyle.current.blockedTags
    val edgeMaskResolverRef = remember { arrayOf<(() -> com.squartor.reader.ui.glass.TagStripEdgeMask?)>({ null }) }

    @Composable
    fun TagChip(tagNamespace: String, tag: String) {
        val displayTag = tag.displayAppZh()
        val isBlocked = remember(tag, blockedTags) {
            com.squartor.reader.model.ContentBlockingFilter.isTagBlocked(tag, blockedTags)
        }
        val chipKey = "$tagNamespace::$tag"
        val chipCoordsRef = remember(tagNamespace, tag) { arrayOfNulls<LayoutCoordinates>(1) }
        var everBlocked by remember(tag) { mutableStateOf(isBlocked) }
        if (isBlocked && !everBlocked) everBlocked = true
        val resolvedTagTextColor = if (everBlocked) {
            animateColorAsState(
                targetValue = if (isBlocked) chipTextColor.copy(alpha = 0.56f) else chipTextColor,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                label = "tagChipBlockedTextColor",
            ).value
        } else {
            chipTextColor
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(24.dp)
                .graphicsLayer {
                    if (hiddenTagKey != null && hiddenTagKey == chipKey) {
                        alpha = hiddenTagAlphaProvider?.invoke()?.coerceIn(0f, 1f) ?: 1f
                    }
                }
                .onPlaced { coords ->
                    chipCoordsRef[0] = coords
                    if (hiddenTagKey != null && hiddenTagKey == chipKey && coords.isAttached) {
                        val live = coords.unclippedBoundsInRoot()
                        if (!live.isEmpty) onHiddenTagBoundsUpdated?.invoke(live)
                    }
                }
                .clip(CircleShape)
                .combinedClickable(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val anchor = chipCoordsRef[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                        if (onTagTapMenu != null && anchor != null && !anchor.isEmpty) {
                            onTagTapMenu(sourceKey, tagNamespace, tag, anchor, edgeMaskResolverRef[0]())
                        } else {
                            onComicTagClicked(sourceKey, tagNamespace, tag)
                        }
                    },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (onTagTapMenu != null) {
                            onComicTagClicked(sourceKey, tagNamespace, tag)
                        } else {
                            runCatching {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText(if (isLightNovel) "novel_tag" else "comic_tag", displayTag))
                            }
                            onTagCopied("已复制「$displayTag」")
                        }
                    },
                )
                .background(chipGlassBg, CircleShape)
                .padding(horizontal = 10.dp),
        ) {
            if (everBlocked) {
                AnimatedVisibility(
                    visible = isBlocked,
                    enter = expandHorizontally(
                        expandFrom = Alignment.Start,
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    ) + fadeIn(tween(durationMillis = 160)),
                    exit = shrinkHorizontally(
                        shrinkTowards = Alignment.Start,
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    ) + fadeOut(tween(durationMillis = 140)),
                    label = "tagChipBlockedDot",
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF453A)),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                }
            }
            Text(
                text = displayTag,
                style = TextStyle(
                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                    color = resolvedTagTextColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (isBlocked) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                    shadow = chipTextShadow,
                ),
                maxLines = 1,
            )
        }
    }

    // Compact 2-row natural left-to-right FlowRow when 2 rows fit and tag count/length won't clip.
    val useCompactFlowRow = maxRows >= 2 &&
        cleanTags.size <= 6 &&
        cleanTags.sumOf { it.second.length } <= 20
    if (useCompactFlowRow) {
        edgeMaskResolverRef[0] = { null }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            maxLines = 2,
            modifier = modifier.fillMaxWidth(),
        ) {
            cleanTags.forEach { (ns, tag) -> TagChip(ns, tag) }
        }
        return
    }

    // Overflowing tags or 1-row compact budget: synchronized horizontal strip (1 or 2 rows) with soft edge fade.
    val scrollState = rememberScrollState()
    val tagRows = remember(cleanTags, maxRows) {
        if (maxRows <= 1 || cleanTags.size <= 3) {
            listOf(cleanTags)
        } else {
            val splitIndex = (cleanTags.size + 1) / 2
            listOf(cleanTags.subList(0, splitIndex), cleanTags.subList(splitIndex, cleanTags.size))
        }
    }
    val hasHorizontalOverflow = scrollState.maxValue in 1 until Int.MAX_VALUE
    val stripCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    edgeMaskResolverRef[0] = {
        val maxScroll = scrollState.maxValue
        val stripCoords = stripCoordsRef[0]?.takeIf { it.isAttached }
        if (maxScroll in 1 until Int.MAX_VALUE && stripCoords != null) {
            val stripBounds = stripCoords.unclippedBoundsInRoot()
            val w = stripBounds.width
            if (w > 1f) {
                val fadePx = with(density) { 24.dp.toPx() }
                val rampPx = (fadePx * 0.45f).coerceAtLeast(1f)
                val leftFrac = (scrollState.value / rampPx).coerceIn(0f, 1f)
                val rightFrac = ((maxScroll - scrollState.value).coerceAtLeast(0) / rampPx).coerceIn(0f, 1f)
                val leftW = (fadePx * leftFrac).coerceAtMost(w * 0.30f)
                val rightW = (fadePx * rightFrac).coerceAtMost(w * 0.30f)
                com.squartor.reader.ui.glass.TagStripEdgeMask(
                    stripLeftInRoot = stripBounds.left,
                    stripRightInRoot = stripBounds.right,
                    leftFadeWidthPx = leftW,
                    rightFadeWidthPx = rightW,
                )
            } else {
                null
            }
        } else {
            null
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .onPlaced { coords -> stripCoordsRef[0] = coords }
            .graphicsLayer {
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
                        val fadePx = 24.dp.toPx()
                        val rampPx = (fadePx * 0.45f).coerceAtLeast(1f)
                        val leftFrac = (scrollState.value / rampPx).coerceIn(0f, 1f)
                        val rightFrac = ((maxScroll - scrollState.value).coerceAtLeast(0) / rampPx).coerceIn(0f, 1f)
                        val leftW = (fadePx * leftFrac).coerceAtMost(w * 0.30f)
                        val rightW = (fadePx * rightFrac).coerceAtMost(w * 0.30f)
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState),
        ) {
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tagRows.forEach { rowEntries ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        rowEntries.forEach { (ns, tag) -> TagChip(ns, tag) }
                    }
                }
            }
        }
    }
}

/**
 * Action Row (Multi-Shelf Bookmark Orb + Dominant Reading CTA Capsule) rendered inside the
 * full-block curved-wave Liquid Glass curtain (zero Glass-on-Glass nested refraction).
 */
@Composable
internal fun OnlineDetailActionRow(
    inShelf: Boolean,
    isLightNovel: Boolean,
    loadedDetails: VeneraComicDetails?,
    actionBusy: Boolean,
    pendingAutoStartReading: Boolean,
    effectiveCurrentChapterIndex: Int?,
    resumeChapterTitle: String?,
    onOpenShelfSheet: () -> Unit,
    onStartReadingClick: (Int) -> Unit,
    palette: AppPalette,
    isDark: Boolean,
    accentOnGlass: Color,
    primarySolidBg: Color,
    suppressCloseHeroFlight: Boolean,
    detailContentRevealAlphaProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current

    // ── Action Row: Multi-Shelf Bookmark Orb [ 🔖 ] + Dominant Reading CTA ──
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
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
                .then(
                    if (!isDark) {
                        Modifier.shadow(
                            elevation = 3.dp,
                            shape = CircleShape,
                            ambientColor = Color.Black.copy(alpha = 0.07f),
                            spotColor = Color.Black.copy(alpha = 0.09f),
                        )
                    } else {
                        Modifier
                    },
                )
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
                .background(if (!isDark) Color.White.copy(alpha = 0.84f) else Color.White.copy(alpha = 0.13f)),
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
        val onPrimarySolidInk = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(primarySolidBg)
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
                    isDarkSurface = onPrimarySolidInk == Color.White,
                )
                .clip(CircleShape)
                .background(primarySolidBg)
                .padding(horizontal = 18.dp),
        ) {
            if (showCtaSpinner) {
                LiquidGlassActivityIndicator(
                    color = onPrimarySolidInk,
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
                        tint = onPrimarySolidInk,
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
                            color = onPrimarySolidInk,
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
}

/**
 * Computes the bottom-edge feather band height during synopsis expand/collapse so that:
 * - At rest (`targetHeightPx <= minHeightPx` or `>= maxHeightPx`), feather height is strictly `0f`
 *   (zero sudden curtain pop on Frame 1 of expand or final settle frame of collapse).
 * - In flight, `targetHeightPx - activeFadePx >= minHeightPx` ALWAYS holds, guaranteeing the
 *   bottom feather NEVER overlaps or darkens collapsed lines 1..2.
 */
internal fun computeSynopsisBottomFeatherHeightPx(
    targetHeightPx: Int,
    minHeightPx: Int,
    maxHeightPx: Int,
    maxFadePx: Float,
): Float {
    if (maxHeightPx <= minHeightPx || maxFadePx <= 0f) return 0f
    val extraRevealedPx = (targetHeightPx - minHeightPx).coerceAtLeast(0).toFloat()
    val remainingPx = (maxHeightPx - targetHeightPx).coerceAtLeast(0).toFloat()
    return minOf(extraRevealedPx, remainingPx, maxFadePx).coerceAtLeast(0f)
}

/**
 * Compact Collapsible Open-Canvas Synopsis placed cleanly beneath the full-block curved-wave
 * Liquid Glass curtain on pure `#FFFFFF` / `#000000` canvas above the chapter tabs.
 */
@Composable
internal fun OnlineDetailSynopsisSection(
    loadedDetails: VeneraComicDetails?,
    synopsisExpanded: Boolean,
    onToggleSynopsis: () -> Unit,
    palette: AppPalette,
    windowWidthPx: Float = 0f,
    detailContentRevealAlphaProvider: () -> Float,
) {
    // ── Optional Compact Collapsible Synopsis on Open Canvas (ZERO box!) ──
    val descText = loadedDetails?.description?.trim().orEmpty()
    val shownDesc = descText.displayAppZh()
    val expandFracState = animateFloatAsState(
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
        val densityLocal = LocalDensity.current
        val maxWidthPx = if (windowWidthPx > 0f) {
            (windowWidthPx - with(densityLocal) { 32.dp.toPx() }).roundToInt().coerceAtLeast(1)
        } else {
            with(densityLocal) { 328.dp.toPx() }.roundToInt().coerceAtLeast(1)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 2.dp)
                .graphicsLayer {
                    alpha = detailContentRevealAlphaProvider()
                },
        ) {
            val collapsedMeasure = remember(shownDesc, maxWidthPx, synopsisStyle) {
                synopsisMeasurer.measure(
                    text = shownDesc,
                    style = synopsisStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    constraints = Constraints(maxWidth = maxWidthPx),
                )
            }
            // Defer full multi-paragraph StaticLayout measurement until the user actually expands
            // the synopsis (saves a redundant Frame-0 TextLayout pass when collapsed).
            val needFullMeasureState = remember(synopsisExpanded) {
                androidx.compose.runtime.derivedStateOf {
                    synopsisExpanded || expandFracState.value > 0.001f
                }
            }
            val needFullMeasure = needFullMeasureState.value
            val fullMeasure = remember(shownDesc, maxWidthPx, synopsisStyle, collapsedMeasure, needFullMeasure) {
                if (!collapsedMeasure.hasVisualOverflow || !needFullMeasure) {
                    collapsedMeasure
                } else {
                    synopsisMeasurer.measure(
                        text = shownDesc,
                        style = synopsisStyle,
                        maxLines = Int.MAX_VALUE,
                        constraints = Constraints(maxWidth = maxWidthPx),
                    )
                }
            }
            val hMin = collapsedMeasure.size.height.coerceAtLeast(1)
            val hMax = fullMeasure.size.height.coerceAtLeast(hMin)
            val hasOverflow = collapsedMeasure.hasVisualOverflow || (fullMeasure.lineCount > 2 && hMax > hMin)
            val synopsisInk = if (palette.isLight) Color(0xFF3E444F) else palette.muted
            val featherBg = palette.unifiedCanvasBackground
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        text = AnnotatedString(shownDesc)
                    }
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
                        val frac = expandFracState.value.coerceIn(0f, 1f)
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
                        if (hasOverflow && size.height > 8f) {
                            val maxFadePx = 22.dp.toPx()
                            val activeFadePx = computeSynopsisBottomFeatherHeightPx(
                                targetHeightPx = size.height.roundToInt(),
                                minHeightPx = hMin,
                                maxHeightPx = hMax,
                                maxFadePx = maxFadePx,
                            )
                            if (activeFadePx > 0.5f) {
                                val featherAlpha = (activeFadePx / maxFadePx).coerceIn(0f, 1f) * 0.85f
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        1f to featherBg.copy(alpha = featherAlpha),
                                        startY = size.height - activeFadePx,
                                        endY = size.height,
                                    ),
                                    topLeft = Offset(0f, size.height - activeFadePx),
                                    size = Size(size.width, activeFadePx),
                                )
                            }
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, innerConstraints ->
                            val placeable = measurable.measure(
                                Constraints.fixed(
                                    width = innerConstraints.maxWidth.coerceAtLeast(1),
                                    height = hMax.coerceAtLeast(1),
                                ),
                            )
                            layout(placeable.width, placeable.height) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                        .graphicsLayer {
                            val frac = expandFracState.value.coerceIn(0f, 1f)
                            val collapsedT = if (hasOverflow) (1f - frac / 0.14f).coerceIn(0f, 1f) else 0f
                            compositingStrategy = if (collapsedT in 0.002f..0.998f) {
                                CompositingStrategy.Offscreen
                            } else {
                                CompositingStrategy.Auto
                            }
                        }
                        .drawBehind {
                            val frac = expandFracState.value.coerceIn(0f, 1f)
                            val collapsedT = if (hasOverflow) (1f - frac / 0.14f).coerceIn(0f, 1f) else 0f
                            when {
                                collapsedT >= 0.998f -> {
                                    drawText(
                                        textLayoutResult = collapsedMeasure,
                                        color = synopsisInk,
                                        alpha = 1f,
                                        blendMode = BlendMode.SrcOver,
                                    )
                                }
                                collapsedT <= 0.002f -> {
                                    drawText(
                                        textLayoutResult = fullMeasure,
                                        color = synopsisInk,
                                        alpha = 1f,
                                        blendMode = BlendMode.SrcOver,
                                    )
                                }
                                else -> {
                                    // Exact convex linear cross-dissolve inside transparent Offscreen buffer:
                                    // for every shared glyph on lines 1..2, (1 - t)*a + t*a == 1.0*a
                                    // (eliminates the 25% SrcOver alpha dip and avoids opaque bg seams).
                                    drawText(
                                        textLayoutResult = fullMeasure,
                                        color = synopsisInk,
                                        alpha = 1f - collapsedT,
                                        blendMode = BlendMode.SrcOver,
                                    )
                                    drawText(
                                        textLayoutResult = collapsedMeasure,
                                        color = synopsisInk,
                                        alpha = collapsedT,
                                        blendMode = BlendMode.Plus,
                                    )
                                }
                            }
                        },
                )
            }
        }
    }
}
