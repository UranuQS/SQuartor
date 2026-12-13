package com.squartor.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.LocalHomeShelfMorphState
import com.squartor.reader.MorphCoverAnchor
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.BookCoverView
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import kotlin.math.abs

internal fun recentVerticalBookCoverDimensions(
    slotWidth: Dp,
    maxCardHeight: Dp,
): Pair<Dp, Dp> {
    val titleBlockReserve = 34.dp
    val coverGap = 7.dp
    val maxCoverW = (slotWidth - 8.dp).coerceAtLeast(72.dp)
    val maxCoverH = (maxCardHeight - titleBlockReserve - coverGap).coerceAtLeast(100.dp)
    val coverH = minOf(maxCoverH, (maxCoverW.value / 0.70f).dp)
    val coverW = (coverH.value * 0.70f).dp.coerceAtMost(maxCoverW)
    return coverW to coverH
}

@Composable
internal fun RecentVerticalBookRow(
    books: List<BookEntry>,
    baseIndex: Int,
    palette: AppPalette,
    slotWidth: Dp,
    maxCardHeight: Dp,
    coverVersionTick: Int,
    rowTranslationYProvider: () -> Float = { 0f },
    rowBaseTopInRootProvider: () -> Float = { 0f },
    plateauYProvider: () -> Float = { 0f },
    registerMorphAnchor: Boolean = false,
    onLaunchBook: (BookEntry, Rect?) -> Unit,
) {
    val (coverW, _) = recentVerticalBookCoverDimensions(slotWidth = slotWidth, maxCardHeight = maxCardHeight)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        for (col in 0 until 3) {
            val book = books.getOrNull(col)
            if (book != null) {
                androidx.compose.runtime.key(book.id) {
                    RecentVerticalBookCard(
                        book = book,
                        index = baseIndex + col + 1,
                        palette = palette,
                        slotWidth = slotWidth,
                        maxCardHeight = maxCardHeight,
                        coverVersionTick = coverVersionTick,
                        rowTranslationYProvider = rowTranslationYProvider,
                        rowBaseTopInRootProvider = rowBaseTopInRootProvider,
                        plateauYProvider = plateauYProvider,
                        registerMorphAnchor = registerMorphAnchor,
                        onLaunchBook = onLaunchBook,
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(coverW))
            }
        }
    }
}

@Composable
internal fun RecentVerticalBookCard(
    book: BookEntry,
    index: Int,
    palette: AppPalette,
    slotWidth: Dp,
    maxCardHeight: Dp,
    coverVersionTick: Int = CoverAssetCache.observeBookVersion(book.id),
    rowTranslationYProvider: () -> Float = { 0f },
    rowBaseTopInRootProvider: () -> Float = { 0f },
    plateauYProvider: () -> Float = { 0f },
    registerMorphAnchor: Boolean = false,
    onLaunchBook: (BookEntry, Rect?) -> Unit,
) {
    val isLight = palette.isLight
    val coverGap = 7.dp
    val titleBlockReserve = 34.dp
    val (coverW, coverH) = recentVerticalBookCoverDimensions(slotWidth = slotWidth, maxCardHeight = maxCardHeight)
    val coverCorner = 10.dp
    val coverShape = RoundedCornerShape(coverCorner)

    val coverCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val interactionSource = remember(book.id) { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    val coverRimColor = if (isLight) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f)
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val cardDensity = LocalDensity.current
    val lipFeatherPx = with(cardDensity) { 6.dp.toPx().coerceAtLeast(1f) }
    val lipProximityPx = with(cardDensity) { 2.dp.toPx() }
    val lipRampPx = with(cardDensity) { 8.dp.toPx().coerceAtLeast(1f) }
    val overhangDimBrush = remember(lipFeatherPx) {
        Brush.verticalGradient(
            0.00f to Color.Black,
            0.40f to Color.Black.copy(alpha = 0.44f),
            1.00f to Color.Transparent,
            startY = 0f,
            endY = lipFeatherPx,
        )
    }

    // Isolate cover + title column directly without card background or drop shadow so edges stay clean
    Column(
        modifier = Modifier
            .width(coverW)
            .heightIn(max = maxCardHeight)
            .graphicsLayer()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val coords = coverCoordsHolder[0]?.takeIf { it.isAttached }
                onLaunchBook(book, coords?.unclippedBoundsInRoot())
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val recentMorphState = LocalHomeShelfMorphState.current
        val recentPagerTransState = LocalPagerTransitioningState.current
        Box(
            modifier = Modifier
                .size(width = coverW, height = coverH)
                .graphicsLayer {
                    val morphHidden = recentMorphState?.isActiveState?.value == true &&
                        book.id in recentMorphState.flyingTab0BookIds
                    alpha = if (morphHidden) 0f else heroSlotAlpha(book.id)
                }
                .clip(coverShape)
                .onPlaced { coords ->
                    coverCoordsHolder[0] = coords
                    if (registerMorphAnchor && recentMorphState != null && coords.isAttached) {
                        val isSettled = !recentMorphState.isActiveState.value &&
                            recentPagerTransState?.value != true
                        val existing = recentMorphState.tab0RecentCovers[book.id]
                        val rect = if (isSettled) {
                            coords.unclippedBoundsInRoot()
                        } else {
                            existing?.boundsInRoot ?: coords.unclippedBoundsInRoot()
                        }
                        if (!rect.isEmpty && rect.left >= -4f && rect.top >= -4f) {
                            recentMorphState.tab0RecentCovers[book.id] = MorphCoverAnchor(
                                book = book,
                                boundsInRoot = rect,
                                cornerRadiusDp = coverCorner.value,
                                isHero = false,
                                coords = coords,
                            )
                        }
                    }
                },
        ) {
            BookCoverView(
                book = book,
                palette = palette,
                width = coverW,
                height = coverH,
                cornerRadius = coverCorner,
                coverVersionTick = coverVersionTick,
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(width = 0.5.dp, color = coverRimColor, shape = coverShape),
            )
            // Tight lip overhang dim restricted strictly to sliding cover bounds when passing upper stage lip
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val dy = rowTranslationYProvider()
                        val rowBaseTopY = rowBaseTopInRootProvider()
                        if (abs(dy) > 0.5f && size.height > 1f && rowBaseTopY > 0f) {
                            val cardTopInRoot = rowBaseTopY + dy
                            val lipLocalY = plateauYProvider() - cardTopInRoot
                            if (lipLocalY > -lipProximityPx && lipLocalY < size.height) {
                                val rampFrac = ((lipLocalY + lipProximityPx) / lipRampPx).coerceIn(0f, 1f)
                                val dimAlpha = (if (isLight) 0.075f else 0.17f) * rampFrac
                                if (dimAlpha > 0.003f) {
                                    val exposedLipTop = lipLocalY.coerceAtLeast(0f)
                                    val featherH = lipFeatherPx.coerceAtMost(size.height - exposedLipTop)
                                    if (featherH > 0.5f) {
                                        translate(left = 0f, top = exposedLipTop) {
                                            drawRect(
                                                brush = overhangDimBrush,
                                                alpha = dimAlpha,
                                                size = Size(size.width, featherH),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
            )
        }

        Spacer(modifier = Modifier.height(coverGap))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(titleBlockReserve),
            contentAlignment = Alignment.TopCenter,
        ) {
            Text(
                text = com.squartor.reader.ui.glass.displayAppZh(
                    cleanBookTitle(book.title),
                    com.squartor.reader.ui.glass.LocalReadingStyle.current.convertAppTraditionalToSimplified,
                ),
                color = palette.text,
                fontSize = 11.8.sp,
                lineHeight = 15.sp,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.1).sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}
