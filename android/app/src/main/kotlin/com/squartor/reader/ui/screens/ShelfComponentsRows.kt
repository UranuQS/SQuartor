package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.squartor.reader.ui.glass.displayAppZh
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.OklabSpace
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.resolveHeroSlotShadowConfig
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfGrid3Item(
    block: ShelfBookBlock,
    palette: AppPalette,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isPartial: Boolean,
    activeSeriesOverlayKeyState: State<String?>? = null,
    seriesSlotAlpha: () -> Float = AlwaysOneFloatProvider,
    overrideCoverDimensions: Pair<Dp, Dp>? = null,
    overrideTotalCardHeightDp: Dp? = null,
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onClick: (Rect?) -> Unit,
    onLongClick: () -> Unit,
) {
    val density = LocalDensity.current
    val isLight = palette.isLight
    val leadBook = block.books.first()
    val volumeCount = block.books.size
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val cardLayer: GraphicsLayer = rememberGraphicsLayer()
    val isHighlighted = isSelectionMode && (isSelected || isPartial)
    val selectProgress by animateFloatAsState(
        targetValue = if (isHighlighted) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "shelfGridSelectProgress",
    )
    val coverCoordsHolder = remember(leadBook.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val itemInteraction = remember { MutableInteractionSource() }
    val outerCardShape = RoundedCornerShape(31.dp)
    val cardBgBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.94f),
                1.0f to Color.White.copy(alpha = 0.86f),
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color(0xFF1F222E).copy(alpha = 0.80f),
                1.0f to Color(0xFF161822).copy(alpha = 0.72f),
            )
        }
    }
    val baseCardBorderBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                0.0f to Color(0xFF3C3C43).copy(alpha = 0.08f),
                1.0f to Color(0xFF3C3C43).copy(alpha = 0.12f),
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.16f),
                0.5f to Color.White.copy(alpha = 0.08f),
                1.0f to Color.White.copy(alpha = 0.05f),
            )
        }
    }
    val selectedCardBorderBrush = remember(palette.accentText) {
        Brush.verticalGradient(
            0.0f to palette.accentText.copy(alpha = 0.86f),
            1.0f to palette.accentText.copy(alpha = 0.50f),
        )
    }
    val powerSave = LocalPowerSaveMode.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (overrideTotalCardHeightDp != null) {
                    Modifier.height(overrideTotalCardHeightDp)
                } else {
                    Modifier
                },
            )
            .drawBehind {
                if (isLight && !powerSave && size.width > 1f && size.height > 1f && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    PrebakedOuterShadow.draw(
                        scope = this,
                        left = 0f,
                        top = 0f,
                        width = size.width,
                        height = size.height,
                        spreadPx = 7.dp.toPx(),
                        tint = Color.Black,
                        alpha = 0.10f,
                        cornerRadiusPx = 31.dp.toPx(),
                    )
                }
            }
            .clip(outerCardShape)
            .background(cardBgBrush)
            .border(
                width = 0.65.dp,
                brush = baseCardBorderBrush,
                shape = outerCardShape,
            )
            .then(
                if (selectProgress > 0.005f) {
                    Modifier.border(
                        width = (0.65f + 0.60f * selectProgress).dp,
                        brush = selectedCardBorderBrush,
                        shape = outerCardShape,
                    )
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                interactionSource = itemInteraction,
                indication = null,
                onClick = { onClick(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()) },
                onLongClick = onLongClick,
            ),
    ) {
        // 封面全出血嵌合在半玻璃卡片上半区（无悬空阴影、无割裂白边，与卡片外圆角无缝融合）
        Box(
            modifier = Modifier
                .then(
                    when {
                        overrideCoverDimensions != null -> {
                            Modifier.size(width = overrideCoverDimensions.first, height = overrideCoverDimensions.second)
                        }
                        overrideTotalCardHeightDp != null -> {
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        }
                        else -> {
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.79f)
                        }
                    },
                )
                .drawWithContent {
                    val slotAlpha = if (volumeCount > 1) {
                        if (activeSeriesOverlayKeyState?.value == block.key) {
                            seriesSlotAlpha().coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                    } else {
                        heroSlotAlpha(leadBook.id).coerceIn(0f, 1f)
                    }
                    if (slotAlpha <= 0.002f) return@drawWithContent
                    if (slotAlpha >= 0.999f) {
                        this@drawWithContent.drawContent()
                        return@drawWithContent
                    }
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if (wPx <= 0 || hPx <= 0) return@drawWithContent
                    cardLayer.record(size = IntSize(wPx, hPx)) {
                        this@drawWithContent.drawContent()
                    }
                    cardLayer.alpha = slotAlpha
                    drawLayer(cardLayer)
                },
        ) {
            BookCover(
                book = leadBook,
                palette = palette,
                width = 112.dp,
                height = 158.dp,
                cornerRadius = 0.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .onPlaced { coords ->
                        coverCoordsHolder[0] = coords
                        onCoverPlaced?.invoke(coords)
                    },
            )

            // Crisp iOS circular selection indicator on Grid cover (smooth fade + scale in/out)
            val selectionBadgeVis by animateFloatAsState(
                targetValue = if (isSelectionMode) 1f else 0f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                label = "shelfGridSelectionBadgeVis",
            )
            if (selectionBadgeVis > 0.005f) {
                val badgeFill = if (isLight) palette.primary else palette.accentText
                val badgeScale = 0.72f + 0.28f * selectionBadgeVis
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(23.dp)
                        .graphicsLayer {
                            alpha = selectionBadgeVis
                            scaleX = badgeScale
                            scaleY = badgeScale
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.38f * (1f - selectProgress).coerceIn(0f, 1f)))
                            .border(
                                width = 1.4.dp,
                                color = Color.White.copy(alpha = 0.85f * (1f - selectProgress).coerceIn(0f, 1f)),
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
                                .background(badgeFill)
                                .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }

        // 封面与半玻璃信息底座间的极细光学分隔线
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(
                    if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(
                text = block.title,
                color = palette.text,
                fontSize = 13.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(4.dp))

            val allBooksFinished = block.books.isNotEmpty() && block.books.all { it.isFinished }
            val progressPct = com.squartor.reader.model.formatReadingProgressPercent(block.progress, allBooksFinished)
            val metaText = if (volumeCount > 1) {
                "共 $volumeCount 卷 · $progressPct%"
            } else if (progressPct > 0) {
                "已读 $progressPct%"
            } else {
                "未读"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = metaText,
                    color = palette.text.copy(alpha = if (isLight) 0.58f else 0.64f),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (progressPct > 0) {
                    val progressFraction = (progressPct / 100f).coerceIn(0.08f, 1f)
                    val trackColor = palette.text.copy(alpha = if (isLight) 0.11f else 0.18f)
                    val barFillColor = palette.accentText.copy(alpha = if (isLight) 0.82f else 0.90f)
                    Box(
                        modifier = Modifier
                            .width(32.dp)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(trackColor),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressFraction)
                                .clip(CircleShape)
                                .background(barFillColor),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 方案 2 精装画廊克制点色：在 OKLCH 色彩空间从书籍封面提取高雅的点缀色，
 * 仅用于「局部封面微光、多卷叠册高光边、正在阅读进度条与卷数/格式微标」，
 * 书名本身严格保持纯净的 `palette.text`，无封面或黑白低饱和封面返回 null。
 */
internal fun resolveCoverShelfAccent(
    rawCoverColor: Color?,
    isLight: Boolean,
): Color? {
    if (rawCoverColor == null) return null
    val (_, origC, hueDeg) = OklabSpace.colorToOklch(rawCoverColor)
    if (origC < 0.025) return null
    return if (isLight) {
        val targetL = if (hueDeg in 65.0..120.0) 0.46 else 0.50
        val targetC = (origC * 1.15).coerceIn(0.11, 0.19)
        OklabSpace.oklchToColor(l = targetL, c = targetC, hueDeg = hueDeg)
    } else {
        val targetL = 0.64
        val targetC = (origC * 0.72).coerceIn(0.055, 0.105)
        OklabSpace.oklchToColor(l = targetL, c = targetC, hueDeg = hueDeg)
    }
}

internal data class ShelfSeriesStackPalette(
    val backFill: Color,
    val midFill: Color,
    val rimColor: Color,
)

internal fun resolveShelfSeriesStackPalette(
    chromaticCoverAccent: Color?,
    isLight: Boolean,
    isCompactList: Boolean,
): ShelfSeriesStackPalette {
    val base = chromaticCoverAccent ?: if (isLight) Color(0xFF94A3B8) else Color(0xFF64748B)
    val backFill = if (isLight) {
        lerpColor(Color(0xFFE9EDF5), base, 0.24f)
    } else {
        lerpColor(Color(0xFF262B38), base, 0.34f)
    }
    val midFill = if (isLight) {
        lerpColor(Color(0xFFF3F6FC), base, 0.14f)
    } else {
        lerpColor(Color(0xFF343B4D), base, 0.40f)
    }
    val rimColor = if (isLight) {
        lerpColor(Color(0xFF334155), chromaticCoverAccent ?: Color(0xFF334155), 0.35f).copy(alpha = 0.38f)
    } else {
        lerpColor(Color.White, chromaticCoverAccent ?: Color.White, 0.32f)
            .copy(alpha = if (isCompactList) 0.54f else 0.56f)
    }
    return ShelfSeriesStackPalette(
        backFill = backFill,
        midFill = midFill,
        rimColor = rimColor,
    )
}

/**
 * Single-source resting 2-card pastel stack renderer shared pixel-for-pixel by
 * `ShelfListRowItem` and `ShelfSeriesModalOverlay` (both List & Grid modes) so
 * series open Frame 0 and close Frame N->0 have zero stack mutation or pop.
 */
internal fun DrawScope.drawShelfSeriesRestingBackCards(
    leadLeft: Float,
    leadTop: Float,
    leadWidth: Float,
    leadHeight: Float,
    isCompactList: Boolean,
    stackPalette: ShelfSeriesStackPalette,
    alpha: Float,
    retractFraction: Float = 0f,
) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.003f || leadWidth <= 2f || leadHeight <= 2f) return
    val offsetScale = 1f - retractFraction.coerceIn(0f, 1f) * 0.38f
    if (isCompactList) {
        val strokePx = 1.05.dp.toPx()
        val rBack = 10.dp.toPx()
        val rMid = 11.dp.toPx()
        val dxBack = 9.5.dp.toPx() * offsetScale
        val dyBack = (-6.5).dp.toPx() * offsetScale
        val hBack = (leadHeight - 9.dp.toPx()).coerceAtLeast(1f)
        val wBack = (leadWidth - 3.dp.toPx()).coerceAtLeast(1f)
        drawRoundRect(
            color = stackPalette.backFill.copy(alpha = 0.86f * a),
            topLeft = Offset(leadLeft + dxBack, leadTop + dyBack),
            size = Size(wBack, hBack),
            cornerRadius = CornerRadius(rBack, rBack),
        )
        drawRoundRect(
            color = stackPalette.rimColor.copy(alpha = stackPalette.rimColor.alpha * 0.78f * a),
            topLeft = Offset(leadLeft + dxBack, leadTop + dyBack),
            size = Size(wBack, hBack),
            cornerRadius = CornerRadius(rBack, rBack),
            style = Stroke(width = strokePx),
        )
        val dxMid = 4.8.dp.toPx() * offsetScale
        val dyMid = (-3.2).dp.toPx() * offsetScale
        val hMid = (leadHeight - 4.5.dp.toPx()).coerceAtLeast(1f)
        val wMid = (leadWidth - 1.5.dp.toPx()).coerceAtLeast(1f)
        drawRoundRect(
            color = stackPalette.midFill.copy(alpha = 0.96f * a),
            topLeft = Offset(leadLeft + dxMid, leadTop + dyMid),
            size = Size(wMid, hMid),
            cornerRadius = CornerRadius(rMid, rMid),
        )
        drawRoundRect(
            color = stackPalette.rimColor.copy(alpha = stackPalette.rimColor.alpha * a),
            topLeft = Offset(leadLeft + dxMid, leadTop + dyMid),
            size = Size(wMid, hMid),
            cornerRadius = CornerRadius(rMid, rMid),
            style = Stroke(width = strokePx),
        )
    } else {
        val strokePx = 0.95.dp.toPx()
        val rBack = 4.5.dp.toPx()
        val rMid = 5.dp.toPx()
        val hStrip = 13.dp.toPx()
        val insetBack = 8.dp.toPx()
        val dyBack = (-6.2).dp.toPx() * offsetScale
        val wBack = (leadWidth - insetBack * 2f).coerceAtLeast(1f)
        drawRoundRect(
            color = stackPalette.backFill.copy(alpha = 0.84f * a),
            topLeft = Offset(leadLeft + insetBack, leadTop + dyBack),
            size = Size(wBack, hStrip),
            cornerRadius = CornerRadius(rBack, rBack),
        )
        drawRoundRect(
            color = stackPalette.rimColor.copy(alpha = stackPalette.rimColor.alpha * 0.78f * a),
            topLeft = Offset(leadLeft + insetBack, leadTop + dyBack),
            size = Size(wBack, hStrip),
            cornerRadius = CornerRadius(rBack, rBack),
            style = Stroke(width = strokePx),
        )
        val insetMid = 4.dp.toPx()
        val dyMid = (-3.2).dp.toPx() * offsetScale
        val wMid = (leadWidth - insetMid * 2f).coerceAtLeast(1f)
        drawRoundRect(
            color = stackPalette.midFill.copy(alpha = 0.96f * a),
            topLeft = Offset(leadLeft + insetMid, leadTop + dyMid),
            size = Size(wMid, hStrip),
            cornerRadius = CornerRadius(rMid, rMid),
        )
        drawRoundRect(
            color = stackPalette.rimColor.copy(alpha = stackPalette.rimColor.alpha * a),
            topLeft = Offset(leadLeft + insetMid, leadTop + dyMid),
            size = Size(wMid, hStrip),
            cornerRadius = CornerRadius(rMid, rMid),
            style = Stroke(width = strokePx),
        )
    }
}

/**
 * Calibrated hollow outer shadow for Shelf lead covers shared 1:1 between
 * resting `ShelfListRowItem` and `ShelfSeriesModalOverlay` / Hero handoff.
 */
internal fun DrawScope.drawShelfLeadCoverRestingShadow(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    cornerRadiusPx: Float,
    isCompactList: Boolean,
    isLight: Boolean,
    alpha: Float,
) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.003f || width <= 2f || height <= 2f) return
    val elevationDp: Float
    val tint: Color
    if (isCompactList) {
        val cfg = resolveHeroSlotShadowConfig(HeroLandingSlotKind.ShelfList, isLight, Color.Transparent)
        elevationDp = cfg.elevationDp
        tint = cfg.tint
    } else {
        elevationDp = if (isLight) 6f else 9f
        tint = if (isLight) Color.Black.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.50f)
    }
    PrebakedOuterShadow.draw(
        scope = this,
        left = left,
        top = top,
        width = width,
        height = height,
        spreadPx = elevationDp.dp.toPx() * 1.65f,
        tint = tint,
        alpha = a,
        cornerRadiusPx = cornerRadiusPx,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfListRowItem(
    block: ShelfBookBlock,
    cardHeight: Dp,
    rowVerticalPad: Dp = 18.dp,
    palette: AppPalette,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isPartial: Boolean = false,
    activeSeriesOverlayKeyState: State<String?>? = null,
    seriesSlotAlpha: () -> Float = { 1f },
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onClick: (Rect?) -> Unit,
    onLongClick: () -> Unit,
    onEditMeta: ((BookEntry) -> Unit)? = null,
) {
    val isLight = palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val leadBook = block.books.first()
    val hasIllustratedCover = !leadBook.coverPath.isNullOrBlank()
    val coverColorBook = remember(block.books) {
        block.books.firstOrNull { !it.coverPath.isNullOrBlank() } ?: leadBook
    }
    val coverColorTick = CoverAssetCache.observeBookVersion(coverColorBook.id)
    val rawCoverColor = remember(coverColorBook.id, coverColorBook.coverPath, coverColorTick) {
        CoverAssetCache.getExtractedCoverColor(coverColorBook)
    }
    LaunchedEffect(coverColorBook.id, coverColorBook.coverPath, rawCoverColor == null) {
        if (rawCoverColor == null && !coverColorBook.coverPath.isNullOrBlank()) {
            CoverAssetCache.ensureColorLoaded(coverColorBook)
        }
    }
    val chromaticCoverAccent = remember(rawCoverColor, isLight) {
        resolveCoverShelfAccent(rawCoverColor = rawCoverColor, isLight = isLight)
    }
    val volumeCount = block.books.size
    val startedVolumeCount = remember(block.books, volumeCount) {
        if (volumeCount <= 1) 0 else block.books.count { it.progress > 0.0 }
    }
    val allBooksFinished = block.books.isNotEmpty() && block.books.all { it.isFinished }
    val progressPct = com.squartor.reader.model.formatReadingProgressPercent(block.progress, allBooksFinished)
    val displayProgressPct = if (progressPct > 0) progressPct else if (startedVolumeCount > 0) 1 else 0
    val progressFraction = block.progress.toFloat().coerceIn(0f, 1f)
    val hasReadingProgress = displayProgressPct > 0

    val rowInteraction = remember { MutableInteractionSource() }
    val coverCoordsHolder = remember(block.key, leadBook.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val cardLayer: GraphicsLayer = rememberGraphicsLayer()

    val accentOnGlass = if (isLight) {
        lerpColor(palette.accentText, Color.Black, 0.20f)
    } else {
        lerpColor(palette.accentText, Color.White, 0.10f)
    }
    val rowAccent = chromaticCoverAccent ?: accentOnGlass
    val secondaryText = palette.text.copy(alpha = if (isLight) 0.56f else 0.60f)
    val mutedText = palette.text.copy(alpha = if (isLight) 0.44f else 0.46f)
    val subtitleText = palette.text.copy(alpha = if (isLight) 0.64f else 0.68f)

    val coverCorner = 12.dp
    val coverShape = remember { RoundedCornerShape(coverCorner) }
    val isHighlighted = isSelectionMode && (isSelected || isPartial)
    val selectProgress by animateFloatAsState(
        targetValue = if (isHighlighted) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "shelfListSelectProgress",
    )
    val baseCoverRimColor = if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.18f)
    val coverRimColor = lerpColor(baseCoverRimColor, accentOnGlass.copy(alpha = 0.92f), selectProgress.coerceIn(0f, 1f))

    val coverHeight = (cardHeight - rowVerticalPad * 2).coerceAtLeast(112.dp)
    val coverWidth = (coverHeight.value * 0.67f).dp

    val authorClean = remember(block.author, leadBook.author) {
        val raw = if (volumeCount > 1) block.author else leadBook.author
        raw.trim().takeIf { it.isNotEmpty() && it != "未知" && it != "未知作者" }
    }
    val activeSeriesVolume = remember(block.books, volumeCount) {
        if (volumeCount <= 1) {
            null
        } else {
            block.books
                .filter { it.lastReadAtMillis != null || it.progress > 0.0 }
                .maxByOrNull { it.lastReadAtMillis ?: 0L }
        }
    }
    val subtitleLabel = remember(volumeCount, leadBook.safeCurrentChapter.title, leadBook.chapters.size, leadBook.formatLabel, activeSeriesVolume) {
        if (volumeCount > 1) {
            if (activeSeriesVolume != null) {
                "最近阅读 · ${cleanBookTitle(activeSeriesVolume.title)}"
            } else {
                "${leadBook.formatLabel} · 点击查看全部 $volumeCount 卷"
            }
        } else {
            leadBook.safeCurrentChapter.title.trim().takeIf { it.isNotEmpty() }
                ?: "共 ${leadBook.chapters.size} 章"
        }
    }
    val statusLabel = remember(volumeCount, startedVolumeCount, progressPct, leadBook.isFinished, block.lastReadAtMillis, leadBook.lastReadAtMillis) {
        if (volumeCount > 1) {
            if (startedVolumeCount > 0) {
                "已读 $startedVolumeCount/$volumeCount 卷 · ${relativeTimeAgoLabel(block.lastReadAtMillis)}"
            } else {
                "尚未翻阅"
            }
        } else {
            when {
                leadBook.isFinished || progressPct >= 100 -> "已读完"
                progressPct > 0 -> relativeTimeAgoLabel(leadBook.lastReadAtMillis)
                leadBook.lastReadAtMillis != null -> "${relativeTimeAgoLabel(leadBook.lastReadAtMillis)} · 未开始"
                else -> "尚未翻阅"
            }
        }
    }

    val glowCenterColor = chromaticCoverAccent ?: (if (isLight) Color(0xFF64748B) else Color(0xFF94A3B8))
    val glowPeakAlpha = when {
        chromaticCoverAccent != null && isLight -> 0.19f
        chromaticCoverAccent != null -> 0.27f
        isLight -> 0.11f
        else -> 0.14f
    }
    val stackPalette = remember(chromaticCoverAccent, isLight) {
        resolveShelfSeriesStackPalette(
            chromaticCoverAccent = chromaticCoverAccent,
            isLight = isLight,
            isCompactList = true,
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(cardHeight)
            .combinedClickable(
                interactionSource = rowInteraction,
                indication = null,
                onClick = { onClick(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()) },
                onLongClick = onLongClick,
            )
            .padding(
                horizontal = 0.dp,
                vertical = rowVerticalPad,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val heroSlotAlpha = LocalHeroBookSlotAlpha.current
        val glowBitmap = remember { ShelfBookGlowBitmapCache.get() }
        val glowColorFilter = remember(glowCenterColor) { ColorFilter.tint(glowCenterColor) }
        // 封面展台：外层不裁切绘制「局部封面微光底座 + 多卷物理叠册轮廓 + 预烘焙外缘柔影」，内层锁齐精确 Hero 坐标并绘制精装书脊压痕
        Box(
            modifier = Modifier
                .size(width = coverWidth, height = coverHeight)
                .drawBehind {
                    val slotAlpha = if (volumeCount > 1) {
                        if (activeSeriesOverlayKeyState?.value == block.key) {
                            seriesSlotAlpha().coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                    } else {
                        heroSlotAlpha(leadBook.id).coerceIn(0f, 1f)
                    }
                    if (slotAlpha <= 0.002f) return@drawBehind
                    // 1. 局部封面主色漫反射微光（预烘焙单张 64px 纹理 + ColorFilter，零逐帧 Brush/Shader 分配）
                    if (!powerSave) {
                        val glowRadius = size.height * 0.72f
                        val glowCenter = Offset(size.width * 0.50f, size.height * 0.52f)
                        val peak = (glowPeakAlpha * slotAlpha).coerceIn(0f, 1f)
                        val diameterPx = (glowRadius * 2f).roundToInt().coerceAtLeast(1)
                        drawImage(
                            image = glowBitmap,
                            dstOffset = IntOffset(
                                (glowCenter.x - glowRadius).roundToInt(),
                                (glowCenter.y - glowRadius).roundToInt(),
                            ),
                            dstSize = IntSize(diameterPx, diameterPx),
                            alpha = peak,
                            colorFilter = glowColorFilter,
                        )
                    }
                    // 2. 多卷系列「物理叠册」清晰阶梯书堆（与 ShelfSeriesModal 共用同一绘制函数，落位零突变）
                    if (volumeCount > 1) {
                        drawShelfSeriesRestingBackCards(
                            leadLeft = 0f,
                            leadTop = 0f,
                            leadWidth = size.width,
                            leadHeight = size.height,
                            isCompactList = true,
                            stackPalette = stackPalette,
                            alpha = slotAlpha,
                        )
                    }
                    // 3. 主封面预烘焙纯外缘柔影（与 ShelfSeriesModal / Hero [0.8] 100% 同源，彻底消除开合阴影跳变）
                    if (!powerSave) {
                        drawShelfLeadCoverRestingShadow(
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            cornerRadiusPx = coverCorner.toPx(),
                            isCompactList = true,
                            isLight = isLight,
                            alpha = slotAlpha,
                        )
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val slotAlpha = if (volumeCount > 1) {
                            if (activeSeriesOverlayKeyState?.value == block.key) {
                                seriesSlotAlpha().coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                        } else {
                            heroSlotAlpha(leadBook.id).coerceIn(0f, 1f)
                        }
                        if (slotAlpha <= 0.002f) return@drawWithContent
                        if (slotAlpha >= 0.999f) {
                            this@drawWithContent.drawContent()
                            return@drawWithContent
                        }
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (wPx <= 0 || hPx <= 0) return@drawWithContent
                        cardLayer.record(size = IntSize(wPx, hPx)) {
                            this@drawWithContent.drawContent()
                        }
                        cardLayer.alpha = slotAlpha
                        drawLayer(cardLayer)
                    }
                    .clip(coverShape)
                    .border((0.7f + 1.1f * selectProgress).dp, coverRimColor, coverShape)
                    .onPlaced { coords ->
                        coverCoordsHolder[0] = coords
                        onCoverPlaced?.invoke(coords)
                    },
            ) {
                BookCover(
                    book = leadBook,
                    palette = palette,
                    width = coverWidth,
                    height = coverHeight,
                    cornerRadius = coverCorner,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Spacer(modifier = Modifier.width(20.dp))

        // 右侧文字信息列高度严格锁齐 coverHeight：顶部眉标与封面顶边 0dp 齐平，底部状态/进度与封面底边 0dp 齐平
        Column(
            modifier = Modifier
                .weight(1f)
                .height(coverHeight),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (volumeCount > 1) {
                            val seriesEyebrow = authorClean ?: "${leadBook.formatLabel} · 系列合集"
                            Text(
                                text = seriesEyebrow,
                                color = secondaryText,
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            val eyebrow = when {
                                authorClean != null && !authorClean.equals("本地 ${leadBook.formatLabel}", ignoreCase = true) ->
                                    if (hasReadingProgress) "$authorClean · ${leadBook.formatLabel}" else authorClean
                                authorClean != null ->
                                    "$authorClean · ${leadBook.chapters.size} 章"
                                else ->
                                    "${leadBook.formatLabel} · ${leadBook.chapters.size} 章"
                            }
                            Text(
                                text = eyebrow,
                                color = secondaryText,
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    AnimatedContent(
                        targetState = when {
                            isSelectionMode -> 0
                            volumeCount == 1 && onEditMeta != null -> 1
                            else -> 2
                        },
                        transitionSpec = {
                            (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.78f, animationSpec = tween(180, easing = FastOutSlowInEasing)))
                                .togetherWith(
                                    fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                        scaleOut(targetScale = 0.78f, animationSpec = tween(140, easing = FastOutSlowInEasing)),
                                )
                        },
                        label = "shelfListTrailingMode",
                    ) { trailingMode ->
                        when (trailingMode) {
                            0 -> {
                                val badgeFill = if (isLight) palette.primary else accentOnGlass
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(22.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .border(
                                                width = 1.4.dp,
                                                color = palette.text.copy(alpha = 0.28f * (1f - selectProgress).coerceIn(0f, 1f)),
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
                                                .background(badgeFill),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "已选中",
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            1 -> {
                                Box(
                                    modifier = Modifier
                                        .size(width = 26.dp, height = 18.dp)
                                        .clip(CircleShape)
                                        .semantics { contentDescription = "编辑书籍" }
                                        .clickable { onEditMeta?.invoke(leadBook) },
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreHoriz,
                                        contentDescription = null,
                                        tint = palette.text.copy(alpha = if (isLight) 0.48f else 0.54f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "查看系列",
                                    tint = palette.text.copy(alpha = if (isLight) 0.40f else 0.48f),
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(7.dp))

                Text(
                    text = com.squartor.reader.ui.glass.displayAppZh(
                        block.title,
                        com.squartor.reader.ui.glass.LocalReadingStyle.current.convertAppTraditionalToSimplified,
                    ),
                    color = palette.text,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = com.squartor.reader.ui.glass.displayAppZh(
                        subtitleLabel,
                        com.squartor.reader.ui.glass.LocalReadingStyle.current.convertAppTraditionalToSimplified,
                    ),
                    color = subtitleText,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
                        Text(
                            text = "$displayProgressPct%",
                            color = rowAccent,
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val animatedListProgressFraction by animateFloatAsState(
                        targetValue = progressFraction.coerceIn(0f, 1f),
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 320f),
                        label = "shelfListRowProgressFraction",
                    )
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
                                val fillW = (size.width * animatedListProgressFraction.coerceIn(0f, 1f)).coerceAtLeast(size.height)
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
                // 未开始（0%）书籍：隐去空灰下载条，仅保留轻盈阅读状态 + 极简格式微标，让书单呼吸通透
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
                    Spacer(modifier = Modifier.width(8.dp))
                    val pillTint = chromaticCoverAccent
                    val pillBg = pillTint?.copy(alpha = if (isLight) 0.10f else 0.14f)
                        ?: palette.text.copy(alpha = if (isLight) 0.06f else 0.08f)
                    val pillFg = pillTint ?: mutedText
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillBg)
                            .padding(horizontal = 8.dp, vertical = 2.5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (volumeCount > 1) "共 $volumeCount 卷" else leadBook.formatLabel,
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

@Composable
internal fun ShelfTabPillText(
    label: String,
    isSelected: Boolean,
    selectedColor: Color,
    unselectedColor: Color,
) {
    val animatedColor by animateColorAsState(
        targetValue = if (isSelected) selectedColor else unselectedColor,
        animationSpec = tween(durationMillis = 200),
        label = "shelfTabTextColor",
    )
    val spaceIdx = label.lastIndexOf(' ')
    val hasNumericSuffix = spaceIdx in 1 until label.lastIndex &&
        label.substring(spaceIdx + 1).all { it.isDigit() }
    if (hasNumericSuffix) {
        val titlePart = label.substring(0, spaceIdx)
        val countPart = label.substring(spaceIdx + 1)
        val countColor = animatedColor.copy(alpha = animatedColor.alpha * if (isSelected) 0.84f else 0.80f)
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = animatedColor,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                ) {
                    append(titlePart)
                }
                append(" ")
                withStyle(
                    SpanStyle(
                        color = countColor,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                ) {
                    append(countPart)
                }
            },
            fontSize = 13.5.sp,
            maxLines = 1,
            softWrap = false,
        )
    } else {
        Text(
            text = label,
            color = animatedColor,
            fontSize = 13.5.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}
