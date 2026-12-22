package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.AppleContinuousRoundedCornerShape
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.glassPressable
import kotlin.math.roundToInt

@Composable
internal fun StatsMangaExpandedFooter(
    bookTitle: String,
    pageNum: Int,
    relTime: String,
    canDelete: Boolean,
    deleteArmed: Boolean = false,
    palette: AppPalette,
    isDark: Boolean,
    utilityOrbBg: Color,
    primaryText: Color,
    subtleText: Color,
    onPrimaryClick: () -> Unit,
    onExportClick: () -> Unit,
    onDeleteClick: () -> Unit,
    interactive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 14.dp),
    ) {
        Text(
            text = bookTitle,
            color = primaryText,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "第 $pageNum 页 · $relTime",
            color = subtleText,
            fontSize = 12.5.sp,
            maxLines = 1,
            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        )
        Spacer(modifier = Modifier.height(10.dp))
        StatsAnnotationItemActionFooter(
            primaryLabel = "前往此页",
            showCopy = false,
            showShare = true,
            canDelete = canDelete,
            deleteArmed = deleteArmed,
            palette = palette,
            isDark = isDark,
            utilityOrbBg = utilityOrbBg,
            primaryText = primaryText,
            interactive = interactive,
            onPrimaryClick = onPrimaryClick,
            onCopyClick = {},
            onExportClick = onExportClick,
            onDeleteClick = onDeleteClick,
        )
    }
}

@Composable
private fun StatsAnnotationItemActionFooter(
    primaryLabel: String,
    showCopy: Boolean,
    showShare: Boolean = true,
    canDelete: Boolean,
    deleteArmed: Boolean = false,
    palette: AppPalette,
    isDark: Boolean,
    utilityOrbBg: Color,
    primaryText: Color,
    interactive: Boolean = true,
    onPrimaryClick: () -> Unit,
    onCopyClick: () -> Unit,
    onExportClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val primaryFill = palette.primary
    val primaryInk = Color.White
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .height(40.dp)
                .then(
                    if (interactive) {
                        Modifier.glassPressable(
                            onClick = onPrimaryClick,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = true,
                            contentDescription = primaryLabel,
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(CircleShape)
                .background(primaryFill)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = primaryLabel,
                color = primaryInk,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
            Icon(
                imageVector = SquartorIcons.ArrowForward,
                contentDescription = null,
                tint = primaryInk,
                modifier = Modifier.size(15.dp),
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        if (showCopy) {
            StatsItemUtilityOrbButton(
                icon = SquartorIcons.ContentCopy,
                contentDescription = "复制摘录",
                bg = utilityOrbBg,
                tint = primaryText.copy(alpha = 0.80f),
                isDark = isDark,
                interactive = interactive,
                onClick = onCopyClick,
            )
        }
        if (showShare) {
            StatsItemUtilityOrbButton(
                icon = SquartorIcons.Share,
                contentDescription = "导出 Markdown",
                bg = utilityOrbBg,
                tint = primaryText.copy(alpha = 0.80f),
                isDark = isDark,
                interactive = interactive,
                onClick = onExportClick,
            )
        }
        if (canDelete) {
            StatsItemDeleteButton(
                armed = deleteArmed,
                bg = utilityOrbBg,
                isDark = isDark,
                interactive = interactive,
                onClick = onDeleteClick,
            )
        }
    }
}

@Composable
private fun StatsItemDeleteButton(
    armed: Boolean,
    bg: Color,
    isDark: Boolean,
    interactive: Boolean = true,
    onClick: () -> Unit,
) {
    val dangerRed = Color(0xFFFF453A)
    val fill by animateColorAsState(
        targetValue = if (armed) dangerRed else bg,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "statsAnnotDeleteFill",
    )
    val ink by animateColorAsState(
        targetValue = if (armed) Color.White else dangerRed.copy(alpha = if (isDark) 0.92f else 0.86f),
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "statsAnnotDeleteInk",
    )
    val desc = if (armed) "确认删除标注" else "删除标注"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .height(38.dp)
            .widthIn(min = 38.dp)
            .animateContentSize(animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f))
            .then(
                if (interactive) {
                    Modifier.glassPressable(
                        onClick = onClick,
                        shape = CircleShape,
                        tier = if (armed) GlassPressTier.CapsuleItem else GlassPressTier.Orb,
                        isDarkSurface = if (armed) true else isDark,
                        contentDescription = desc,
                    )
                } else {
                    Modifier
                },
            )
            .clip(CircleShape)
            .background(fill)
            .padding(horizontal = if (armed) 12.dp else 0.dp),
    ) {
        Icon(
            imageVector = SquartorIcons.DeleteOutline,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(17.dp),
        )
        if (armed) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "确认删除",
                color = ink,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
        }
    }
}

@Composable
private fun StatsItemUtilityOrbButton(
    icon: ImageVector,
    contentDescription: String,
    bg: Color,
    tint: Color,
    isDark: Boolean,
    interactive: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .then(
                if (interactive) {
                    Modifier.glassPressable(
                        onClick = onClick,
                        shape = CircleShape,
                        tier = GlassPressTier.Orb,
                        isDarkSurface = isDark,
                        contentDescription = contentDescription,
                    )
                } else {
                    Modifier
                },
            )
            .clip(CircleShape)
            .background(bg)
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(17.dp),
        )
    }
}

/**
 * Single-entity one-shot text card <-> expanded modal layout (`morphT in 0f..1f`):
 * - At `morphT == 0f`: pixel-identical to [StatsAnnotationScrapbookTextBody] (14dp pad, 3dp accent bar,
 *   14.5/15sp constant crisp ink, 17x23dp mini cover + 12sp book title at bottom, zero extra controls).
 * - Across `morphT: 0f -> 1f`: THE EXACT SAME accent bar, excerpt/thought text, mini cover, and book
 *   title remain 100% solid opaque (`alpha = 1f`, constant font size -> zero double-text cross-fade,
 *   zero blurry whole-card scale, zero CJK font-atlas thrash!), smoothly gliding while metadata and
 *   the bottom action bar unfold cleanly underneath.
 */
private fun estimateAnnotationWrapChanges(
    item: StatsAnnotationWallItem,
    sourceInnerWDp: Float,
    targetInnerWDp: Float,
): Boolean {
    if (targetInnerWDp - sourceInnerWDp < 14f) return false
    val safeSrc = (sourceInnerWDp - 16f).coerceAtLeast(64f)
    val safeTgt = (targetInnerWDp - 16f).coerceAtLeast(80f)
    return when (item.kind) {
        StatsAnnotationItemKind.Highlight -> {
            val txt = item.excerptText.ifBlank { item.chapterTitle }
            estimateWrappedEditorialLineCount(txt, safeSrc - 10f, 14.5f) > 1 &&
                estimateWrappedEditorialLineCount(txt, safeSrc, 14.5f) !=
                estimateWrappedEditorialLineCount(txt, safeTgt, 14.5f)
        }
        StatsAnnotationItemKind.Note -> {
            val note = item.noteText.orEmpty().ifBlank { item.excerptText }
            val ex = item.excerptText
            (ex.isNotBlank() && estimateWrappedEditorialLineCount(ex, safeSrc - 10f, 12.5f) > 1) ||
                estimateWrappedEditorialLineCount(note, safeSrc - 10f, 15f) > 1 ||
                estimateWrappedEditorialLineCount(note, (targetInnerWDp - 24f).coerceAtLeast(64f), 15f) > 1
        }
        StatsAnnotationItemKind.Bookmark -> {
            val title = item.customTitle?.takeIf { it.isNotBlank() }
                ?: item.chapterTitle.ifBlank { "第 ${item.chapterIndex + 1} 章" }
            estimateWrappedEditorialLineCount(title, sourceInnerWDp - 8f, 14.5f) > 1 ||
                (item.excerptText.isNotBlank() && estimateWrappedEditorialLineCount(item.excerptText, sourceInnerWDp - 8f, 13f) > 1)
        }
    }
}

@Composable
private fun StatsAnnotationQuoteBodyBlock(
    item: StatsAnnotationWallItem,
    accentColor: Color,
    isDark: Boolean,
    primaryText: Color,
    secondaryText: Color,
    noteCalloutBg: Color,
    morphT: Float,
    expandedStyle: Boolean,
    interactive: Boolean,
    onQuoteClick: () -> Unit,
    modifier: Modifier = Modifier,
    showAccentBar: Boolean = true,
    onAccentBarHeightMeasured: ((Int) -> Unit)? = null,
    reserveCalloutEndLayout: Boolean = false,
) {
    val t = morphT.coerceIn(0f, 1f)
    // Exact 1:1 linear phase lock with `ios26FlightFrame(t)` so `cardTop(t) + innerY(t)` traces a
    // strictly monotonic screen-space line with zero mid-flight up-down-up bobbing!
    val styleT = t
    val calloutAlpha = styleT
    Column(modifier = modifier) {
        when (item.kind) {
            StatsAnnotationItemKind.Note -> {
                if (item.excerptText.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .then(
                                if (interactive) {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onQuoteClick,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        // Constant 3dp bar + 8dp spacer: 0px horizontal drift between Bento and Modal!
                        if (showAccentBar) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(accentColor.copy(alpha = if (isDark) 0.72f else 0.62f)),
                            )
                        } else {
                            Spacer(modifier = Modifier.width(3.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = item.excerptText,
                            color = secondaryText,
                            fontSize = 12.5.sp,
                            lineHeight = 18.5.sp,
                            maxLines = if (expandedStyle) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { layout -> onAccentBarHeightMeasured?.invoke(layout.size.height) },
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                val hasExcerpt = item.excerptText.isNotBlank()
                val noteTopGapDp = if (hasExcerpt) 1f else 0f
                val noteTranslateYDp = if (hasExcerpt) 9f else 8f
                val noteBottomReserveDp = if (hasExcerpt) 17.dp else 16.dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            if (calloutAlpha > 0.002f) {
                                val reservePx = noteBottomReserveDp.toPx()
                                val textBodyH = (size.height - reservePx).coerceAtLeast(0f)
                                val topOffPx = lerp(0f, noteTopGapDp, calloutAlpha).dp.toPx()
                                val bgHeight = textBodyH + lerp(0f, 16f, calloutAlpha).dp.toPx()
                                val cornerPx = lerp(0f, 14f, calloutAlpha).dp.toPx()
                                drawRoundRect(
                                    color = noteCalloutBg.copy(alpha = noteCalloutBg.alpha * calloutAlpha),
                                    topLeft = Offset(0f, topOffPx),
                                    size = Size(size.width, bgHeight),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                                )
                            }
                        },
                ) {
                    Text(
                        text = item.noteText.orEmpty().ifBlank { item.excerptText },
                        color = primaryText,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = if (expandedStyle) Int.MAX_VALUE else 5,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = Modifier
                            .padding(
                                end = if (reserveCalloutEndLayout) 24.dp else 0.dp,
                                bottom = noteBottomReserveDp,
                            )
                            .graphicsLayer {
                                translationX = lerp(0f, 12f, calloutAlpha).dp.toPx()
                                translationY = lerp(0f, noteTranslateYDp, calloutAlpha).dp.toPx()
                            },
                    )
                }
            }

            StatsAnnotationItemKind.Highlight -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .then(
                            if (interactive) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onQuoteClick,
                                )
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    // Constant 3dp bar + 9dp spacer: exact 0.00px horizontal lock with Bento card!
                    if (showAccentBar) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = if (isDark) 0.88f else 0.82f)),
                        )
                    } else {
                        Spacer(modifier = Modifier.width(3.dp))
                    }
                    Spacer(modifier = Modifier.width(9.dp))
                    Text(
                        text = item.excerptText.ifBlank { item.chapterTitle },
                        color = primaryText,
                        fontSize = 14.5.sp,
                        lineHeight = 21.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = if (expandedStyle) Int.MAX_VALUE else 6,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { layout -> onAccentBarHeightMeasured?.invoke(layout.size.height) },
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            StatsAnnotationItemKind.Bookmark -> {
                val chapterText = item.chapterTitle.ifBlank { "第 ${item.chapterIndex + 1} 章" }
                val titleLine = item.customTitle?.takeIf { it.isNotBlank() } ?: chapterText
                Text(
                    text = titleLine,
                    color = primaryText,
                    fontSize = 14.5.sp,
                    lineHeight = 20.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (expandedStyle) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    modifier = if (interactive) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onQuoteClick,
                        )
                    } else {
                        Modifier
                    },
                )
                if (item.excerptText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = item.excerptText,
                        color = secondaryText,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        maxLines = if (expandedStyle) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = if (interactive) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onQuoteClick,
                            )
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun StatsAnnotationOneShotTextContent(
    item: StatsAnnotationWallItem,
    bookCoverThumb: ImageBitmap?,
    nowMillis: Long,
    palette: AppPalette,
    isDark: Boolean,
    accentColor: Color,
    primaryText: Color,
    secondaryText: Color,
    subtleText: Color,
    hairlineColor: Color,
    noteCalloutBg: Color,
    utilityOrbBg: Color,
    canDelete: Boolean,
    deleteArmed: Boolean = false,
    morphT: Float,
    sourceWidthDp: Dp,
    targetWidthDp: Dp,
    targetHeightDp: Dp,
    scrollState: ScrollState?,
    nestedScrollConnection: NestedScrollConnection?,
    interactive: Boolean,
    onQuoteClick: () -> Unit,
    onPrimaryClick: () -> Unit,
    onCopyClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val t = morphT.coerceIn(0f, 1f)
    // Exact 1:1 linear phase lock with `ios26FlightFrame(t)` (zero up-down-up screen-Y bobbing!)
    // and clear `actionAlpha` start (`t >= 0.68f`) so the action bar never collides with book row.
    val styleT = t
    val metaAlpha = zoomSmoothstep01(0.52f, 0.90f, t)
    val actionAlpha = zoomSmoothstep01(0.68f, 0.96f, t)
    val padH = lerp(14f, 18f, styleT).dp
    val relTime = formatWallRelativeTime(item.createdAtMillis, nowMillis)
    val chapterText = item.chapterTitle.ifBlank { "第 ${item.chapterIndex + 1} 章" }
    val kindLabel = when (item.kind) {
        StatsAnnotationItemKind.Bookmark -> "书签"
        StatsAnnotationItemKind.Highlight -> "划线"
        StatsAnnotationItemKind.Note -> "想法"
    }

    val sourceInnerWDp = (sourceWidthDp.value - 28f).coerceAtLeast(80f)
    val targetInnerWDp = (targetWidthDp.value - 36f).coerceAtLeast(120f)
    val needsReflowSwap = remember(item.key, item.excerptText, item.noteText, item.customTitle, sourceInnerWDp, targetInnerWDp) {
        estimateAnnotationWrapChanges(item, sourceInnerWDp, targetInnerWDp)
    }

    // Reserve bottom space using the CONSTANT settled target height (NEVER mid-flight curHeightDp!),
    // so short/medium note callouts are never sliced to 56dp mid-open and kicked downward at landing!
    val maxScrollBodyHDp = (targetHeightDp.value - 16f - 12f - 35f - 67f - 16f).coerceAtLeast(56f).dp
    val scrollModifier = if (scrollState != null && nestedScrollConnection != null) {
        if (interactive) {
            Modifier
                .heightIn(max = maxScrollBodyHDp)
                .nestedScroll(nestedScrollConnection)
                .verticalScroll(scrollState, enabled = t > 0.88f)
        } else {
            Modifier.heightIn(max = maxScrollBodyHDp)
        }
    } else {
        Modifier
    }

    // Overlapping sum-to-1 crossfade (`src + tgt == 1f`) starts once the expanding card has enough
    // width (`t = 0.46..0.78`) so the wide settled 1-line text never right-clips against the card edge!
    val wrapSwapT = zoomSmoothstep01(0.46f, 0.78f, t)
    val sourceWrapAlpha = 1f - wrapSwapT
    val targetWrapAlpha = wrapSwapT
    val hoistPersistentAccentBar = needsReflowSwap && (
        item.kind == StatsAnnotationItemKind.Highlight ||
            (item.kind == StatsAnnotationItemKind.Note && item.excerptText.isNotBlank())
        )
    val srcBarHPxState = remember(item.key) { mutableIntStateOf(0) }
    val tgtBarHPxState = remember(item.key) { mutableIntStateOf(0) }

    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Top-anchored editorial unit (quote/note + book attribution): strictly decoupled from
            // bottom action bar with constant layout padding + pure sub-pixel GPU float transforms!
            Layout(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 14.dp),
                content = {
                    if (needsReflowSwap) {
                        Box(
                            modifier = Modifier
                                .graphicsLayer { alpha = sourceWrapAlpha },
                        ) {
                            StatsAnnotationQuoteBodyBlock(
                                item = item,
                                accentColor = accentColor,
                                isDark = isDark,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                noteCalloutBg = noteCalloutBg,
                                morphT = 0f,
                                expandedStyle = false,
                                interactive = false,
                                onQuoteClick = {},
                                showAccentBar = !hoistPersistentAccentBar,
                                onAccentBarHeightMeasured = if (hoistPersistentAccentBar) {
                                    { srcBarHPxState.intValue = it }
                                } else {
                                    null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .then(scrollModifier)
                                .graphicsLayer { alpha = targetWrapAlpha },
                        ) {
                            StatsAnnotationQuoteBodyBlock(
                                item = item,
                                accentColor = accentColor,
                                isDark = isDark,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                noteCalloutBg = noteCalloutBg,
                                morphT = t,
                                expandedStyle = true,
                                interactive = interactive,
                                onQuoteClick = onQuoteClick,
                                showAccentBar = !hoistPersistentAccentBar,
                                reserveCalloutEndLayout = true,
                                onAccentBarHeightMeasured = if (hoistPersistentAccentBar) {
                                    { tgtBarHPxState.intValue = it }
                                } else {
                                    null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(scrollModifier),
                        ) {
                            StatsAnnotationQuoteBodyBlock(
                                item = item,
                                accentColor = accentColor,
                                isDark = isDark,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                noteCalloutBg = noteCalloutBg,
                                morphT = t,
                                expandedStyle = t > 0.08f,
                                interactive = interactive,
                                onQuoteClick = onQuoteClick,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    // Single persistent Book Cover + Title (`alpha = 1f` constant): GPU-scaled cover +
                    // TopStart sub-pixel float translation eliminates ±1px CenterStart integer rounding jitter!
                    Box(
                        contentAlignment = Alignment.TopStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(35.dp),
                    ) {
                        Box(
                            modifier = Modifier.graphicsLayer {
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = lerp(17f / 26f, 1f, styleT)
                                scaleY = lerp(23f / 35f, 1f, styleT)
                            },
                        ) {
                            StatsScrapbookBookMiniCover(
                                bookCoverThumb = bookCoverThumb,
                                bookTitle = item.bookTitle,
                                isDark = isDark,
                                width = 26.dp,
                                height = 35.dp,
                                cornerRadius = 5.5.dp,
                            )
                        }
                        Layout(
                            modifier = Modifier.fillMaxSize(),
                            content = {
                                Text(
                                    text = item.bookTitle,
                                    color = lerpColor(subtleText, primaryText, styleT),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                )
                                if (metaAlpha > 0.005f) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.5.dp)
                                                .clip(CircleShape)
                                                .background(accentColor),
                                        )
                                        Text(
                                            text = "$kindLabel · $chapterText · $relTime",
                                            color = subtleText,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        )
                                    }
                                }
                            },
                        ) { measurables, constraints ->
                            val startX = (17.dp.roundToPx() + 6.dp.roundToPx()).toFloat()
                            val endX = 36.dp.toPx()
                            val curX = lerp(startX, endX, styleT)
                            val availW = (constraints.maxWidth - curX.roundToInt()).coerceAtLeast(1)
                            val childConstraints = Constraints(
                                minWidth = 0,
                                maxWidth = availW,
                                minHeight = 0,
                                maxHeight = constraints.maxHeight,
                            )
                            val titlePlaceable = measurables[0].measure(childConstraints)
                            val metaPlaceable = measurables.getOrNull(1)?.measure(childConstraints)
                            val startY = Alignment.CenterVertically.align(
                                size = titlePlaceable.height,
                                space = 23.dp.roundToPx(),
                            ).toFloat()
                            val endY = 1.5.dp.toPx()
                            val curY = lerp(startY, endY, styleT)
                            val metaY = 19.5.dp.toPx()
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                titlePlaceable.placeRelativeWithLayer(0, 0) {
                                    translationX = curX
                                    translationY = curY
                                }
                                metaPlaceable?.placeRelativeWithLayer(0, 0) {
                                    translationX = curX
                                    translationY = metaY
                                    alpha = metaAlpha
                                }
                            }
                        }
                    }

                    // Single persistent solid 3dp vertical accent bar during line-reflow transitions:
                    // smoothly telescopes from 2-line height -> 1-line height in one continuous shot!
                    if (hoistPersistentAccentBar) {
                        val barAlpha = if (item.kind == StatsAnnotationItemKind.Highlight) {
                            if (isDark) 0.88f else 0.82f
                        } else {
                            if (isDark) 0.72f else 0.62f
                        }
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = barAlpha)),
                        )
                    }
                },
            ) { measurables, constraints ->
                val gapStartPx = 12.dp.toPx()
                val gapEndPx = 12.dp.toPx()
                val padShiftXPx = lerp(0f, 4f, styleT).dp.toPx()
                val padShiftYPx = lerp(0f, 2f, styleT).dp.toPx()
                val innerMaxW = (constraints.maxWidth - (padShiftXPx * 2f).roundToInt()).coerceAtLeast(1)
                val innerConstraints = constraints.copy(minWidth = 0, maxWidth = innerMaxW, minHeight = 0)
                val noteExtraEndPx = if (item.kind == StatsAnnotationItemKind.Note) {
                    (if (item.excerptText.isNotBlank()) 17f else 16f).dp.toPx()
                } else {
                    0f
                }
                if (needsReflowSwap && measurables.size >= 3) {
                    // Measure BOTH source & target wrap variants at their EXACT constant settled inner widths
                    // (NOT clamped to mid-flight `constraints.maxWidth`!) so text NEVER re-wraps mid-flight
                    // and `bookY` NEVER kicks vertically by ±21dp on line-count changes!
                    val srcFixedW = sourceInnerWDp.dp.roundToPx().coerceAtLeast(1)
                    val tgtFixedW = targetInnerWDp.dp.roundToPx().coerceAtLeast(1)
                    val srcPlaceable = measurables[0].measure(
                        Constraints(minWidth = srcFixedW, maxWidth = srcFixedW, minHeight = 0, maxHeight = Constraints.Infinity),
                    )
                    val tgtPlaceable = measurables[1].measure(
                        Constraints(minWidth = tgtFixedW, maxWidth = tgtFixedW, minHeight = 0, maxHeight = Constraints.Infinity),
                    )
                    val bookPlaceable = measurables[2].measure(
                        innerConstraints.copy(minWidth = innerMaxW),
                    )
                    val barPlaceable = if (hoistPersistentAccentBar && measurables.size >= 4) {
                        val fallbackSrcH = if (item.kind == StatsAnnotationItemKind.Highlight) {
                            srcPlaceable.height
                        } else {
                            18.5.dp.roundToPx()
                        }
                        val fallbackTgtH = if (item.kind == StatsAnnotationItemKind.Highlight) {
                            tgtPlaceable.height
                        } else {
                            fallbackSrcH
                        }
                        val srcBarH = srcBarHPxState.intValue.takeIf { it > 0 } ?: fallbackSrcH
                        val tgtBarH = tgtBarHPxState.intValue.takeIf { it > 0 } ?: fallbackTgtH
                        val curBarH = lerp(srcBarH.toFloat(), tgtBarH.toFloat(), styleT)
                            .roundToInt()
                            .coerceAtLeast(1)
                        measurables[3].measure(Constraints.fixed(3.dp.roundToPx().coerceAtLeast(1), curBarH))
                    } else {
                        null
                    }
                    // Both src & tgt unconditionally include constant noteExtraEndPx at the bottom of Note.
                    val srcBookY = (srcPlaceable.height.toFloat() - noteExtraEndPx) + gapStartPx
                    val tgtBookY = tgtPlaceable.height.toFloat() + gapEndPx
                    val bookYFloat = lerp(srcBookY, tgtBookY, styleT)
                    val totalH = maxOf(
                        srcPlaceable.height,
                        tgtPlaceable.height,
                        (bookYFloat + bookPlaceable.height).roundToInt(),
                    ) + padShiftYPx.roundToInt()
                    layout(constraints.maxWidth, totalH) {
                        if (sourceWrapAlpha > 0.004f) {
                            srcPlaceable.placeRelativeWithLayer(0, 0) {
                                translationX = padShiftXPx
                                translationY = padShiftYPx
                            }
                        }
                        if (targetWrapAlpha > 0.004f) {
                            tgtPlaceable.placeRelativeWithLayer(0, 0) {
                                translationX = padShiftXPx
                                translationY = padShiftYPx
                            }
                        }
                        barPlaceable?.placeRelativeWithLayer(0, 0) {
                            translationX = padShiftXPx
                            translationY = padShiftYPx
                        }
                        bookPlaceable.placeRelativeWithLayer(0, 0) {
                            translationX = padShiftXPx
                            translationY = padShiftYPx + bookYFloat
                        }
                    }
                } else {
                    val bodyPlaceable = measurables[0].measure(innerConstraints)
                    val bookPlaceable = measurables[1].measure(
                        innerConstraints.copy(minWidth = innerMaxW),
                    )
                    val gapPx = lerp(gapStartPx, gapEndPx, styleT)
                    val baseBodyH = bodyPlaceable.height.toFloat() - noteExtraEndPx
                    val curNoteExtraPx = lerp(0f, noteExtraEndPx, styleT)
                    val bookYFloat = baseBodyH + curNoteExtraPx + gapPx
                    val totalH = maxOf(
                        bodyPlaceable.height,
                        (bookYFloat + bookPlaceable.height).roundToInt(),
                    ) + padShiftYPx.roundToInt()
                    layout(constraints.maxWidth, totalH) {
                        bodyPlaceable.placeRelativeWithLayer(0, 0) {
                            translationX = padShiftXPx
                            translationY = padShiftYPx
                        }
                        bookPlaceable.placeRelativeWithLayer(0, 0) {
                            translationX = padShiftXPx
                            translationY = padShiftYPx + bookYFloat
                        }
                    }
                }
            }

            // Bottom-anchored natural-height Action Footer: ZERO `.height()` slicing, ZERO pushing above!
            if (actionAlpha > 0.004f) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = padH, end = padH, bottom = 16.dp)
                        .graphicsLayer {
                            alpha = actionAlpha
                            val s = lerp(0.96f, 1f, actionAlpha)
                            scaleX = s
                            scaleY = s
                            translationY = lerp(5.dp.toPx(), 0f, actionAlpha)
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(hairlineColor),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    StatsAnnotationItemActionFooter(
                        primaryLabel = "前往原文",
                        showCopy = true,
                        showShare = false,
                        canDelete = canDelete,
                        deleteArmed = deleteArmed,
                        palette = palette,
                        isDark = isDark,
                        utilityOrbBg = utilityOrbBg,
                        primaryText = primaryText,
                        interactive = interactive,
                        onPrimaryClick = onPrimaryClick,
                        onCopyClick = onCopyClick,
                        onExportClick = {},
                        onDeleteClick = onDeleteClick,
                    )
                }
            }
        }
    }
}

/**
 * 1:1 pixel-matched Hero flight proxy rendered inside [HeroAnnotationCardMorphLayer] when launching
 * Reader from [StatsAnnotationItemZoomModal] (`前往原文` / `前往此页`), eliminating any Frame-0 layout
 * mutation on open or snap-back pop on close. Outer paper fill is provided by `HeroBackdropPaperFillLeaf`
 * so the neutral card surface smoothly dissolves directly into Reader paper with zero inner seam.
 */
@Composable
internal fun StatsAnnotationItemHeroProxyCard(
    item: StatsAnnotationWallItem,
    bookCoverThumb: ImageBitmap?,
    preloadedMangaThumb: ImageBitmap?,
    nowMillis: Long,
    @Suppress("UNUSED_PARAMETER") colorSemantics: Map<Int, String>,
    palette: AppPalette,
    isDark: Boolean,
    canDelete: Boolean,
    morphT: Float = 1f,
    sourceWidthDp: Dp? = null,
    sourceHeightDp: Dp? = null,
    targetWidthDp: Dp? = null,
    targetHeightDp: Dp? = null,
) {
    val cardSurface = remember(item.kind, item.highlightColorIndex, item.isMangaBook, isDark) {
        resolveScrapbookCardSurfaceColor(item = item, isDark = isDark)
    }
    val accentColor = remember(item.highlightColorArgb, item.highlightColorIndex, palette.primary, palette.accentText, isDark) {
        resolveScrapbookAccentColor(item = item, palette = palette, isDark = isDark)
    }
    val primaryText = if (isDark) Color(0xFFF5F6FA) else Color(0xFF14161F)
    val secondaryText = if (isDark) Color(0xFFA8ADBE) else Color(0xFF565B6C)
    val subtleText = if (isDark) Color(0xFF7B8094) else Color(0xFF818799)
    val hairlineColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF10131C).copy(alpha = 0.07f)
    val noteCalloutBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFF10131C).copy(alpha = 0.038f)
    val utilityOrbBg = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF10131C).copy(alpha = 0.055f)
    val isMangaPolaroid = item.isMangaBook && item.kind == StatsAnnotationItemKind.Bookmark
    val clampedMorphT = morphT.coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(cardSurface),
    ) {
        val effSourceWDp = sourceWidthDp ?: maxWidth
        val effSourceHDp = sourceHeightDp ?: maxHeight
        val effTargetWDp = targetWidthDp ?: maxWidth
        val effTargetHDp = targetHeightDp ?: maxHeight
        if (isMangaPolaroid) {
            val pageNum = resolveMangaBookmarkDisplayPageNumber(item)
            val relTime = formatWallRelativeTime(item.createdAtMillis, nowMillis)
            val placeholderBg = if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFECEEF3)
            val mangaCardAspect = preloadedMangaThumb?.let { bmp ->
                if (bmp.width > 0 && bmp.height > 0) {
                    (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.64f, 1.25f)
                } else {
                    0.74f
                }
            } ?: 0.74f
            val sourceCaptionHDp = (
                effSourceHDp.value - 6f - ((effSourceWDp.value - 12f).coerceAtLeast(32f) / mangaCardAspect)
                ).coerceIn(28f, 46f)
            val expandedFooterHDp = 116f
            val imgPadDp = lerp(6f, 10f, clampedMorphT).dp
            val artCornerDp = lerp(13f, 18f, clampedMorphT).dp
            val bottomSlotHDp = lerp(sourceCaptionHDp, expandedFooterHDp, clampedMorphT).dp
            val mangaCaptionAlpha = 1f - zoomSmoothstep01(0.06f, 0.24f, clampedMorphT)
            val mangaFooterAlpha = zoomSmoothstep01(0.30f, 0.68f, clampedMorphT)
            val sourceScale = (maxWidth.value / effSourceWDp.value.coerceAtLeast(1f)).coerceIn(0.45f, 3.0f)
            val detailScale = (maxWidth.value / effTargetWDp.value.coerceAtLeast(1f)).coerceIn(0.22f, 1.15f)

            Column(
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(start = imgPadDp, top = imgPadDp, end = imgPadDp)
                        .clip(AppleContinuousRoundedCornerShape(artCornerDp))
                        .background(if (preloadedMangaThumb != null) cardSurface else placeholderBg),
                ) {
                    if (preloadedMangaThumb != null) {
                        Image(
                            bitmap = preloadedMangaThumb,
                            contentDescription = "${item.bookTitle} 第 $pageNum 页",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        StatsMangaRealPageImage(
                            pageThumb = null,
                            bookTitle = item.bookTitle,
                            pageNumber = pageNum,
                            secondaryText = secondaryText,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bottomSlotHDp),
                ) {
                    if (mangaCaptionAlpha > 0.004f) {
                        Box(
                            modifier = Modifier
                                .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                                .width(effSourceWDp)
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0f, 0f)
                                    scaleX = sourceScale
                                    scaleY = sourceScale
                                    alpha = mangaCaptionAlpha
                                },
                        ) {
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
                    }
                    if (mangaFooterAlpha > 0.004f) {
                        StatsMangaExpandedFooter(
                            bookTitle = item.bookTitle,
                            pageNum = pageNum,
                            relTime = relTime,
                            canDelete = canDelete,
                            palette = palette,
                            isDark = isDark,
                            utilityOrbBg = utilityOrbBg,
                            primaryText = primaryText,
                            subtleText = subtleText,
                            onPrimaryClick = {},
                            onExportClick = {},
                            onDeleteClick = {},
                            interactive = false,
                            modifier = Modifier
                                .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                                .width(effTargetWDp)
                                .height(expandedFooterHDp.dp)
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0f, 0f)
                                    scaleX = detailScale
                                    scaleY = detailScale
                                    alpha = mangaFooterAlpha
                                },
                        )
                    }
                }
            }
        } else {
            StatsAnnotationOneShotTextContent(
                item = item,
                bookCoverThumb = bookCoverThumb,
                nowMillis = nowMillis,
                palette = palette,
                isDark = isDark,
                accentColor = accentColor,
                primaryText = primaryText,
                secondaryText = secondaryText,
                subtleText = subtleText,
                hairlineColor = hairlineColor,
                noteCalloutBg = noteCalloutBg,
                utilityOrbBg = utilityOrbBg,
                canDelete = canDelete,
                morphT = clampedMorphT,
                sourceWidthDp = effSourceWDp,
                targetWidthDp = effTargetWDp,
                targetHeightDp = effTargetHDp,
                scrollState = null,
                nestedScrollConnection = null,
                interactive = false,
                onQuoteClick = {},
                onPrimaryClick = {},
                onCopyClick = {},
                onDeleteClick = {},
            )
        }
    }
}
