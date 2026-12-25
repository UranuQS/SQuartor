package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.squartor.reader.HeroGeo
import com.squartor.reader.heroFlightSmoothstep01
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.LocalReadingStyle
import kotlinx.coroutines.launch

/**
 * Uniform inner typography scale factor inside the cover-fill (`maxOf`) flight container.
 * Keeps the outer editorial gradient spanning 100% of `cardW x cardH` edge-to-edge while scaling
 * the inner title/author/watermark block strictly by `minOf(cardW / fitW, cardH / fitH)` so
 * tall mid-flight morph cards NEVER crop typographic text off the left/right edges, while staying
 * 1.000x pixel-identical to the resting slot at `p = 0f` (`cardW / fitW == cardH / fitH`).
 */
internal fun computeTypographicFlightInnerContentScale(
    cardW: Float,
    cardH: Float,
    fitW: Float,
    fitH: Float,
): Float {
    val safeFitW = fitW.coerceAtLeast(1f)
    val safeFitH = fitH.coerceAtLeast(1f)
    val sx = (cardW / safeFitW).coerceAtLeast(0.05f)
    val sy = (cardH / safeFitH).coerceAtLeast(0.05f)
    val maxS = maxOf(sx, sy)
    val minS = minOf(sx, sy)
    return (minS / maxS).coerceIn(0.1f, 1f)
}

@Composable
internal fun OnlineComicDetailFlightOverlays(
    originContainer: Rect?,
    suppressCloseHeroFlight: Boolean,
    isCoverlessRowContainerMorph: Boolean,
    isOrbContainerMorph: Boolean,
    coverBmp: Bitmap?,
    fitWidthDp: androidx.compose.ui.unit.Dp,
    fitHeightDp: androidx.compose.ui.unit.Dp,
    fitW: Float,
    fitH: Float,
    isDark: Boolean,
    isClosing: Boolean,
    heroProgress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    coverDrawScratch: FloatArray,
    resolveCoverBoxState: (FloatArray) -> Boolean,
    resolveLiveStartRect: () -> Rect,
    resolveActiveRestingSlotAlpha: () -> Float = { 1f },
    summary: VeneraComicSummary,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary?,
    existingInShelf: BookEntry?,
    heroBookId: String = existingInShelf?.id ?: "",
    heroCoverWidthDp: androidx.compose.ui.unit.Dp = 148.dp,
    palette: AppPalette,
    launch: ActiveOnlineComicLaunch,
    matchedOrbIconInk: Color,
) {
    val density = LocalDensity.current
    val t2sEnabled = com.squartor.reader.ui.glass.LocalReadingStyle.current.convertAppTraditionalToSimplified
    val isLightNovel = novelSummary != null || existingInShelf?.format == com.squartor.reader.model.BookFormat.webNovel
    val detailFormatLabel = remember(isLightNovel, summary.sourceName) {
        resolveOnlineTypographicFormatEyebrow(
            isLightNovel = isLightNovel,
            sourceName = summary.sourceName,
        )
    }
    val restingLibrarySlotCoverless = launch.sourceBookId != null &&
        existingInShelf != null &&
        existingInShelf.coverPath.isNullOrBlank()
    val loadedOverlayCover = if (restingLibrarySlotCoverless) {
        null
    } else {
        coverBmp?.takeIf { !it.isRecycled }
    }
    val showTypographicCoverFlight = loadedOverlayCover == null &&
        originContainer != null &&
        !suppressCloseHeroFlight &&
        !isCoverlessRowContainerMorph &&
        !isOrbContainerMorph &&
        (novelSummary != null || summary.cover.isBlank())
    if (originContainer != null && !suppressCloseHeroFlight && !isCoverlessRowContainerMorph && !isOrbContainerMorph && (loadedOverlayCover != null || showTypographicCoverFlight)) {
        Box(
            modifier = Modifier
                .size(width = fitWidthDp, height = fitHeightDp)
                .graphicsLayer {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    val coverAlpha = computeOnlineComicCoverOverlayAlpha(
                        p = pNow,
                        closing = isClosing,
                    )
                    if (coverAlpha <= 0.003f) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    alpha = coverAlpha
                    compositingStrategy = if (coverAlpha < 0.999f) {
                        androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    } else {
                        androidx.compose.ui.graphics.CompositingStrategy.Auto
                    }
                    resolveCoverBoxState(coverDrawScratch)
                    val cardLeft = coverDrawScratch[HeroGeo.CARD_LEFT]
                    val cardTop = coverDrawScratch[HeroGeo.CARD_TOP]
                    val cardW = coverDrawScratch[HeroGeo.CARD_W]
                    val cardH = coverDrawScratch[HeroGeo.CARD_H]
                    val coverScale = maxOf(
                        cardW / fitW.coerceAtLeast(1f),
                        cardH / fitH.coerceAtLeast(1f),
                    ).coerceAtLeast(0.05f)
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                    scaleX = coverScale
                    scaleY = coverScale
                    translationX = (cardLeft + cardW * 0.5f) - fitW * 0.5f
                    translationY = (cardTop + cardH * 0.5f) - fitH * 0.5f
                }
                .background(if (isDark) Color(0xFF1F222D) else Color(0xFFE9ECF2)),
        ) {
            if (loadedOverlayCover != null) {
                Image(
                    bitmap = loadedOverlayCover.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = if (launch.sourceSlotKind == HeroLandingSlotKind.StatsPosterTile) {
                        androidx.compose.ui.BiasAlignment(0f, -0.64f)
                    } else {
                        Alignment.Center
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                val isStatsPosterSlot = launch.sourceSlotKind == HeroLandingSlotKind.StatsPosterTile
                val statsPosterTypoBitmap = remember(
                    isStatsPosterSlot,
                    existingInShelf?.id,
                    existingInShelf?.title,
                    existingInShelf?.author,
                    existingInShelf?.format,
                    palette.primary,
                    t2sEnabled,
                ) {
                    if (isStatsPosterSlot && existingInShelf != null) {
                        StatsTypographicCoverCache.getOrCreate(
                            book = existingInShelf,
                            palette = palette,
                            convertToSimplified = t2sEnabled,
                        )
                    } else {
                        null
                    }
                }
                if (statsPosterTypoBitmap != null) {
                    // Stats Poster Wall -> Online Detail coverless Hero flight:
                    // Start 100% pixel-identical to StatsTypographicCoverCache (0px jump on launch/landing),
                    // and crossfade smoothly mid-flight into the exact Online Detail cover typography!
                    val detailCoverHDp = heroCoverWidthDp / 0.71f
                    val detailBaseWPx = with(density) { heroCoverWidthDp.toPx().coerceAtLeast(1f) }
                    val detailBaseHPx = with(density) { detailCoverHDp.toPx().coerceAtLeast(1f) }
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            bitmap = statsPosterTypoBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = androidx.compose.ui.BiasAlignment(0f, -0.64f),
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = ((heroProgress.value - 0.18f) / 0.56f).coerceIn(0f, 1f)
                                    val smooth = p * p * (3f - 2f * p)
                                    alpha = smooth
                                    compositingStrategy = if (smooth in 0.001f..0.999f) {
                                        androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                    } else {
                                        androidx.compose.ui.graphics.CompositingStrategy.Auto
                                    }
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = heroCoverWidthDp, height = detailCoverHDp)
                                    .graphicsLayer {
                                        scaleX = (fitW / detailBaseWPx).coerceAtLeast(0.1f)
                                        scaleY = (fitH / detailBaseHPx).coerceAtLeast(0.1f)
                                    },
                            ) {
                                UnifiedTypographicBookCover(
                                    title = existingInShelf?.title ?: novelSummary?.title ?: summary.title,
                                    author = existingInShelf?.author ?: novelSummary?.author ?: summary.subtitle,
                                    palette = palette,
                                    isCompact = false,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    maxLines = 4,
                                    contentPadding = 10.dp,
                                    formatLabel = detailFormatLabel,
                                    bookId = heroBookId,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                } else {
                    // Match source slot's exact resting dp dimensions & typography 1:1 (Shelf BookCover /
                    // BookCoverView / OnlineBrowseCards / OnlineBrowseListRows / OnlineDetail) so title
                    // lines, font size, and format eyebrow (`| LIGHT NOVEL`) NEVER jump on open or close.
                    val startRect = resolveLiveStartRect()
                    val slotBaseWDp = with(density) { startRect.width.coerceAtLeast(48f).toDp() }
                    val slotBaseHDp = with(density) { startRect.height.coerceAtLeast(64f).toDp() }
                    val baseCoverWPx = with(density) { slotBaseWDp.toPx().coerceAtLeast(1f) }
                    val baseCoverHPx = with(density) { slotBaseHDp.toPx().coerceAtLeast(1f) }
                    val isDetailCoverSlot = launch.sourceSlotKind == HeroLandingSlotKind.ComicDetailCover
                    val isLibraryBookCoverSlot = !isDetailCoverSlot && launch.sourceBookId != null
                    val isCompactBookCover = slotBaseWDp < 72.dp || slotBaseHDp < 96.dp
                    val isOnlineListSlot = !isLibraryBookCoverSlot &&
                        launch.sourceSlotKind == HeroLandingSlotKind.ShelfList
                    val typoInnerScaleScratch = remember { FloatArray(com.squartor.reader.HERO_GEOMETRY_SIZE) }
                    val typoInnerScaleProvider: () -> Float = {
                        // Read `heroProgress.value` so Compose invalidates the inner graphicsLayer every flight frame.
                        @Suppress("UNUSED_VARIABLE")
                        val pTrack = heroProgress.value
                        resolveCoverBoxState(typoInnerScaleScratch)
                        computeTypographicFlightInnerContentScale(
                            cardW = typoInnerScaleScratch[HeroGeo.CARD_W],
                            cardH = typoInnerScaleScratch[HeroGeo.CARD_H],
                            fitW = fitW,
                            fitH = fitH,
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = slotBaseWDp, height = slotBaseHDp)
                                .graphicsLayer {
                                    scaleX = (fitW / baseCoverWPx).coerceAtLeast(0.1f)
                                    scaleY = (fitH / baseCoverHPx).coerceAtLeast(0.1f)
                                },
                        ) {
                            val shelfBookForFlight = if (isLibraryBookCoverSlot) existingInShelf else null
                            if (shelfBookForFlight != null) {
                                TypographicCoverPlaceholder(
                                    book = shelfBookForFlight,
                                    palette = palette,
                                    isCompact = isCompactBookCover,
                                    isLarge = false,
                                    innerContentScaleProvider = typoInnerScaleProvider,
                                )
                            } else {
                                val typoCompact = isLibraryBookCoverSlot && isCompactBookCover
                                val typoFontSize = when {
                                    isDetailCoverSlot -> 13.sp
                                    isLibraryBookCoverSlot -> if (typoCompact) 10.sp else 12.sp
                                    isOnlineListSlot -> 11.5.sp
                                    else -> 11.5.sp
                                }
                                val typoLineHeight = when {
                                    isDetailCoverSlot -> 18.sp
                                    isLibraryBookCoverSlot -> if (typoCompact) 13.5.sp else 16.sp
                                    isOnlineListSlot -> 16.sp
                                    else -> 16.sp
                                }
                                val typoMaxLines = when {
                                    isDetailCoverSlot -> 4
                                    isLibraryBookCoverSlot -> if (typoCompact) 2 else 3
                                    else -> 3
                                }
                                val typoPadding = when {
                                    isDetailCoverSlot -> 10.dp
                                    isLibraryBookCoverSlot -> if (typoCompact) 6.dp else 9.dp
                                    else -> 8.dp
                                }
                                // Match resting online cards (`OnlineComicListRow` / `OnlineComicGridCard` /
                                // `OnlineComicHorizontalSearchCard` pass `bookId = ""`, hashing `displayTitle`)
                                // so Frame-0 open & close landing have 0 background tone/luminance snap!
                                val typoBookId = if (isDetailCoverSlot || isLibraryBookCoverSlot) heroBookId else ""
                                UnifiedTypographicBookCover(
                                    title = existingInShelf?.title ?: novelSummary?.title ?: summary.title,
                                    author = existingInShelf?.author ?: novelSummary?.author ?: summary.subtitle,
                                    palette = palette,
                                    isCompact = typoCompact,
                                    fontSize = typoFontSize,
                                    lineHeight = typoLineHeight,
                                    maxLines = typoMaxLines,
                                    contentPadding = typoPadding,
                                    formatLabel = if (isDetailCoverSlot || isLibraryBookCoverSlot) detailFormatLabel else "",
                                    bookId = typoBookId,
                                    innerContentScaleProvider = typoInnerScaleProvider,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        }
        // Smooth 1:1 Stats focused-card chrome crossfade (dark vignette, HUD text/buttons, and 2dp white /
        // 1dp dark border) synced directly with `heroProgress` so nothing abruptly vanishes on open or pops on close!
        if (launch.sourceSlotKind == HeroLandingSlotKind.StatsPosterTile) {
            val statsChrome = launch.statsChromeSnapshot
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        val chromeAlpha = computeOnlineComicCoverOverlayAlpha(
                            p = pNow,
                            closing = isClosing,
                        )
                        if (chromeAlpha <= 0.003f) return@drawBehind
                        resolveCoverBoxState(coverDrawScratch)
                        val leftF = coverDrawScratch[HeroGeo.CARD_LEFT]
                        val topF = coverDrawScratch[HeroGeo.CARD_TOP]
                        val wF = coverDrawScratch[HeroGeo.CARD_W].coerceAtLeast(1f)
                        val hF = coverDrawScratch[HeroGeo.CARD_H].coerceAtLeast(1f)
                        val bottomF = topF + hF
                        val rad = kotlin.math.hypot(wF, hF) * 0.56f
                        drawRect(
                            brush = Brush.radialGradient(
                                0.00f to Color.Transparent,
                                0.48f to Color(0xFF05060B).copy(alpha = 0.04f * chromeAlpha),
                                0.76f to Color(0xFF05060B).copy(alpha = 0.22f * chromeAlpha),
                                1.00f to Color(0xFF05060B).copy(alpha = 0.44f * chromeAlpha),
                                center = androidx.compose.ui.geometry.Offset(leftF + wF * 0.5f, topF + hF * 0.44f),
                                radius = rad.coerceAtLeast(1f),
                            ),
                            topLeft = androidx.compose.ui.geometry.Offset(leftF, topF),
                            size = androidx.compose.ui.geometry.Size(wF, hF),
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color(0xFF05060B).copy(alpha = 0.26f * chromeAlpha),
                                1.0f to Color.Transparent,
                                startY = topF,
                                endY = topF + hF * 0.20f,
                            ),
                            topLeft = androidx.compose.ui.geometry.Offset(leftF, topF),
                            size = androidx.compose.ui.geometry.Size(wF, hF * 0.20f),
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.44f to Color(0xFF05060B).copy(alpha = 0.28f * chromeAlpha),
                                1.00f to Color(0xFF05060B).copy(alpha = 0.66f * chromeAlpha),
                                startY = topF + hF * 0.52f,
                                endY = bottomF,
                            ),
                            topLeft = androidx.compose.ui.geometry.Offset(leftF, topF + hF * 0.52f),
                            size = androidx.compose.ui.geometry.Size(wF, hF * 0.48f),
                        )
                    },
            )
            if (statsChrome != null) {
                val baseW = statsChrome.targetWidthPx.coerceAtLeast(32f)
                val baseH = statsChrome.targetHeightPx.coerceAtLeast(32f)
                Box(
                    modifier = Modifier
                        .size(
                            width = with(density) { baseW.toDp() },
                            height = with(density) { baseH.toDp() },
                        )
                        .graphicsLayer {
                            val pNow = heroProgress.value.coerceIn(0f, 1f)
                            val chromeAlpha = computeOnlineComicCoverOverlayAlpha(
                                p = pNow,
                                closing = isClosing,
                            )
                            if (chromeAlpha <= 0.003f) {
                                alpha = 0f
                                return@graphicsLayer
                            }
                            alpha = chromeAlpha
                            compositingStrategy = if (chromeAlpha < 0.999f) {
                                androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            } else {
                                androidx.compose.ui.graphics.CompositingStrategy.Auto
                            }
                            resolveCoverBoxState(coverDrawScratch)
                            val cardLeft = coverDrawScratch[HeroGeo.CARD_LEFT]
                            val cardTop = coverDrawScratch[HeroGeo.CARD_TOP]
                            val cardW = coverDrawScratch[HeroGeo.CARD_W].coerceAtLeast(1f)
                            val cardH = coverDrawScratch[HeroGeo.CARD_H].coerceAtLeast(1f)
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                            scaleX = (cardW / baseW).coerceIn(0.2f, 2.5f)
                            scaleY = (cardH / baseH).coerceIn(0.2f, 2.5f)
                            translationX = (cardLeft + cardW * 0.5f) - baseW * 0.5f
                            translationY = (cardTop + cardH * 0.5f) - baseH * 0.5f
                        }
                        .padding(16.dp),
                ) {
                    StatsFocusedCardHudOverlayContent(
                        badgeLabel = statsChrome.badgeLabel,
                        title = statsChrome.title,
                        author = statsChrome.author,
                        durationLabel = statsChrome.durationLabel,
                        progressPercent = statsChrome.progressPercent,
                        progressFraction = statsChrome.progressFraction,
                        ctaButtonColor = statsChrome.ctaButtonColor,
                        interactive = false,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        val chromeAlpha = computeOnlineComicCoverOverlayAlpha(
                            p = pNow,
                            closing = isClosing,
                        )
                        if (chromeAlpha <= 0.003f) return@drawBehind
                        resolveCoverBoxState(coverDrawScratch)
                        val leftF = coverDrawScratch[HeroGeo.CARD_LEFT]
                        val topF = coverDrawScratch[HeroGeo.CARD_TOP]
                        val wF = coverDrawScratch[HeroGeo.CARD_W].coerceAtLeast(1f)
                        val hF = coverDrawScratch[HeroGeo.CARD_H].coerceAtLeast(1f)
                        val fOuter = 2.dp.toPx()
                        val oHalf = fOuter * 0.5f
                        drawRect(
                            color = Color.White.copy(alpha = 0.96f * chromeAlpha),
                            topLeft = androidx.compose.ui.geometry.Offset(leftF + oHalf, topF + oHalf),
                            size = androidx.compose.ui.geometry.Size(
                                (wF - fOuter).coerceAtLeast(1f),
                                (hF - fOuter).coerceAtLeast(1f),
                            ),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = fOuter),
                        )
                    },
            )
        }
    } else if (originContainer != null && !suppressCloseHeroFlight && isCoverlessRowContainerMorph) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    val basePreviewAlpha = computeCoverlessRowPreviewAlpha(
                        p = pNow,
                        closing = isClosing,
                    )
                    val restSlotAlpha = resolveActiveRestingSlotAlpha()
                    val previewAlpha = if (restSlotAlpha < 0.99f) {
                        val veilBlend = computeBottomBandLandingVeilBlend(
                            progress = pNow,
                            closing = isClosing,
                        )
                        basePreviewAlpha * lerp(1f, restSlotAlpha, veilBlend)
                    } else {
                        basePreviewAlpha
                    }
                    if (previewAlpha <= 0.003f) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val sr = resolveLiveStartRect()
                    translationX = 0f
                    translationY = lerp(sr.top, 0f, pNow)
                    alpha = previewAlpha
                    compositingStrategy = if (previewAlpha < 0.999f) {
                        androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    } else {
                        androidx.compose.ui.graphics.CompositingStrategy.Auto
                    }
                },
        ) {
            OnlineNovelTextOnlyRowPreview(
                summary = summary,
                novelSummary = novelSummary,
                existingBook = existingInShelf,
                palette = palette,
                showSourceBadge = launch.showCoverlessSourceBadge,
                slotHeightDp = launch.coverlessSlotHeightDp,
            )
        }
    } else if (originContainer != null && !suppressCloseHeroFlight && isOrbContainerMorph) {
        val orbIconBoxPx = with(density) { 38.dp.toPx() }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .graphicsLayer {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    val iconAlpha = if (!isClosing) {
                        1f - heroFlightSmoothstep01((pNow / 0.14f).coerceIn(0f, 1f))
                    } else {
                        1f - heroFlightSmoothstep01(((pNow - 0.04f) / 0.24f).coerceIn(0f, 1f))
                    }
                    if (iconAlpha <= 0.003f) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    resolveCoverBoxState(coverDrawScratch)
                    val cx = coverDrawScratch[HeroGeo.CARD_LEFT] + coverDrawScratch[HeroGeo.CARD_W] * 0.5f
                    val cy = coverDrawScratch[HeroGeo.CARD_TOP] + coverDrawScratch[HeroGeo.CARD_H] * 0.5f
                    val bloomS = lerp(1f, 1.32f, (pNow / 0.22f).coerceIn(0f, 1f))
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                    translationX = cx - orbIconBoxPx * 0.5f
                    translationY = cy - orbIconBoxPx * 0.5f
                    scaleX = bloomS
                    scaleY = bloomS
                    alpha = iconAlpha
                },
        ) {
            Icon(
                imageVector = SquartorIcons.AutoStories,
                contentDescription = null,
                tint = matchedOrbIconInk,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
internal fun OnlineComicDetailShelfSheetHost(
    summaryKey: String,
    showShelfSheet: Boolean,
    onDismiss: () -> Unit,
    displayTitle: String,
    displayAuthor: String,
    sourceName: String,
    coverBmp: Bitmap?,
    auraPrimary: Color,
    comicPalette: AppPalette,
    effectiveDetailBackdrop: com.squartor.reader.ui.glass.GlassSceneBackdrop?,
    libraryBooks: List<BookEntry>,
    availableShelves: List<String>,
    existingInShelf: BookEntry?,
    onCreateShelf: (String) -> Unit,
    isLightNovel: Boolean,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary?,
    novelDetails: com.squartor.reader.novel.OnlineNovelDetails?,
    summaryDescription: String,
    buildFallbackDetails: () -> VeneraComicDetails,
    onSaveNovelShelves: suspend (com.squartor.reader.novel.OnlineNovelDetails, Boolean, Set<String>) -> BookEntry?,
    onSaveShelves: suspend (VeneraComicDetails, Boolean, Set<String>) -> BookEntry?,
) {
    val scope = rememberCoroutineScope()
    var mountShelfSheet by remember(summaryKey) { mutableStateOf(false) }
    if (showShelfSheet && !mountShelfSheet) {
        mountShelfSheet = true
    }
    if (mountShelfSheet) {
        OnlineComicMultiShelfSheet(
            visible = showShelfSheet,
            onDismiss = onDismiss,
            comicTitle = displayTitle,
            comicMeta = listOfNotNull(
                displayAuthor.takeIf { it.isNotBlank() },
                sourceName.takeIf { it.isNotBlank() },
            ).joinToString(" · "),
            coverBitmap = coverBmp,
            auraColor = auraPrimary,
            palette = comicPalette,
            backdrop = effectiveDetailBackdrop,
            libraryBooks = libraryBooks,
            availableShelves = availableShelves,
            existingBook = existingInShelf,
            onCreateShelf = onCreateShelf,
            onConfirm = { includeDefaultShelf, selectedCustomShelves ->
                onDismiss()
                if (isLightNovel && novelSummary != null) {
                    val targetNovel = novelDetails ?: com.squartor.reader.novel.OnlineNovelDetails(
                        summary = novelSummary,
                        tocUrl = novelSummary.bookUrl,
                        chapters = emptyList(),
                        description = summaryDescription,
                        tags = novelSummary.tags,
                        coverUrl = novelSummary.coverUrl,
                    )
                    scope.launch {
                        runCatching {
                            onSaveNovelShelves(targetNovel, includeDefaultShelf, selectedCustomShelves)
                        }
                    }
                } else {
                    val targetDetails = buildFallbackDetails()
                    scope.launch {
                        runCatching {
                            onSaveShelves(targetDetails, includeDefaultShelf, selectedCustomShelves)
                        }
                    }
                }
            },
        )
    }
}
