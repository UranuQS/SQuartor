package com.squartor.reader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.horizontalScrollEdgeBlurFade

@Immutable
internal data class AppleCategorySheetColors(
    val isDark: Boolean,
    val cardBg: Color,
    val cardBorder: Color,
    val trackBg: Color,
    val activePillBg: Color,
    val activePillBorder: Color,
    val idlePillBg: Color,
    val closeBg: Color,
    val closeBorder: Color,
    val handleColor: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textActive: Color,
    val textMuted: Color,
    val accentTint: Color,
)

@Composable
internal fun rememberAppleCategorySheetColors(
    palette: AppPalette,
    accentTint: Color,
): AppleCategorySheetColors {
    val isDark = !palette.isLight
    return remember(isDark, palette.text, palette.muted, accentTint) {
        if (isDark) {
            AppleCategorySheetColors(
                isDark = true,
                cardBg = Color(0xFF242428),
                cardBorder = Color.White.copy(alpha = 0.06f),
                trackBg = Color(0x3D767680),
                activePillBg = Color(0xFF48484A),
                activePillBorder = Color.White.copy(alpha = 0.14f),
                idlePillBg = Color(0xFF29292E),
                closeBg = Color(0xFF2C2C31),
                closeBorder = Color.White.copy(alpha = 0.08f),
                handleColor = Color.White.copy(alpha = 0.22f),
                hairline = Color.White.copy(alpha = 0.08f),
                textPrimary = Color(0xFFF2F2F7),
                textActive = Color.White,
                textMuted = Color(0xFF98989F),
                accentTint = accentTint,
            )
        } else {
            AppleCategorySheetColors(
                isDark = false,
                cardBg = Color.White,
                cardBorder = Color.Black.copy(alpha = 0.055f),
                trackBg = Color(0x1F767680),
                activePillBg = Color.White,
                activePillBorder = accentTint.copy(alpha = 0.52f),
                idlePillBg = Color.White,
                closeBg = Color.White,
                closeBorder = Color.Black.copy(alpha = 0.06f),
                handleColor = Color.Black.copy(alpha = 0.16f),
                hairline = Color.Black.copy(alpha = 0.07f),
                textPrimary = Color(0xFF1C1C1E),
                textActive = Color(0xFF1C1C1E),
                textMuted = Color(0xFF6E6E73),
                accentTint = accentTint,
            )
        }
    }
}

internal fun appleCategorySheetShellTint(isLight: Boolean): Color =
    if (isLight) Color(0xFFF2F2F7).copy(alpha = 0.96f) else Color(0xFF1A1A1D).copy(alpha = 0.96f)

internal val APPLE_SHEET_FLOATING_HEADER_HEIGHT_DP = 72.dp

@Composable
internal fun AppleSheetFloatingHeaderOverlay(
    isLight: Boolean,
    colors: AppleCategorySheetColors,
    modifier: Modifier = Modifier,
    headerContent: @Composable () -> Unit,
) {
    val baseColor = if (isLight) Color(0xFFF2F2F7) else Color(0xFF1A1A1D)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0.00f to baseColor.copy(alpha = 0.98f),
                    0.62f to baseColor.copy(alpha = 0.92f),
                    0.85f to baseColor.copy(alpha = 0.42f),
                    1.00f to Color.Transparent,
                ),
            )
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp),
    ) {
        AppleSheetDragHandle(colors = colors)
        headerContent()
    }
}

internal fun Modifier.appleSheetScrollEdgeFade(
    isLight: Boolean,
    topStrength: Float,
    @Suppress("UNUSED_PARAMETER") bottomStrength: Float,
    @Suppress("UNUSED_PARAMETER") topFadeDp: androidx.compose.ui.unit.Dp = 20.dp,
    @Suppress("UNUSED_PARAMETER") bottomFadeDp: androidx.compose.ui.unit.Dp = 24.dp,
): Modifier = drawWithContent {
    drawContent()
    val tAlpha = topStrength.coerceIn(0f, 1f)
    if (tAlpha > 0.01f) {
        val hairlineColor = if (isLight) {
            Color.Black.copy(alpha = 0.09f * tAlpha)
        } else {
            Color.White.copy(alpha = 0.11f * tAlpha)
        }
        val strokePx = 0.5.dp.toPx().coerceAtLeast(1f)
        drawRect(
            color = hairlineColor,
            topLeft = Offset.Zero,
            size = Size(size.width, strokePx),
        )
    }
}

@Composable
internal fun AppleSheetDragHandle(
    colors: AppleCategorySheetColors,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 10.dp),
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(colors.handleColor),
        )
    }
}

@Composable
internal fun AppleSheetCloseButton(
    colors: AppleCategorySheetColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(colors.closeBg, CircleShape)
            .border(0.6.dp, colors.closeBorder, CircleShape)
            .glassPressable(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
                shape = CircleShape,
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = colors.isDark,
            ),
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "关闭",
            tint = colors.textPrimary.copy(alpha = 0.88f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
internal fun AppleSheetSectionLabel(
    text: String,
    colors: AppleCategorySheetColors,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = colors.textMuted,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        modifier = modifier.padding(start = 6.dp, bottom = 6.dp),
    )
}

@Composable
internal fun AppleSheetSegmentedControl(
    labels: List<String>,
    selectedIndex: Int,
    colors: AppleCategorySheetColors,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(colors.trackBg, CircleShape)
            .padding(3.dp),
    ) {
        labels.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val bg by animateColorAsState(
                targetValue = if (selected) colors.activePillBg else Color.Transparent,
                animationSpec = tween(durationMillis = 160),
                label = "appleSegBg",
            )
            val txt by animateColorAsState(
                targetValue = if (selected) colors.textActive else colors.textMuted,
                animationSpec = tween(durationMillis = 160),
                label = "appleSegTxt",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxHeight()
                    .defaultMinSize(minWidth = 74.dp)
                    .then(
                        if (selected && !colors.isDark) {
                            Modifier.shadow(
                                elevation = 1.5.dp,
                                shape = CircleShape,
                                ambientColor = Color.Black.copy(alpha = 0.08f),
                                spotColor = Color.Black.copy(alpha = 0.12f),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .clip(CircleShape)
                    .background(bg, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (!selected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(idx)
                        }
                    }
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = label,
                    color = txt,
                    fontSize = 13.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun AppleSheetScrollableTabBar(
    labels: List<String>,
    selectedIndex: Int,
    activeDotIndices: Set<Int>,
    colors: AppleCategorySheetColors,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    val tabBoundsPx = remember(labels.size) { mutableStateMapOf<Int, Pair<Float, Float>>() }

    val leftFade by animateFloatAsState(
        targetValue = if (scrollState.canScrollBackward) 1f else 0f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "appleTabLeftFade",
    )
    val rightFade by animateFloatAsState(
        targetValue = if (scrollState.canScrollForward) 1f else 0f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "appleTabRightFade",
    )

    LaunchedEffect(selectedIndex, viewportWidthPx) {
        val bounds = tabBoundsPx[selectedIndex] ?: return@LaunchedEffect
        if (viewportWidthPx <= 0) return@LaunchedEffect
        val leftPx = bounds.first.toInt()
        val widthPx = bounds.second.toInt()
        val centerOffset = (leftPx + widthPx / 2 - viewportWidthPx / 2).coerceIn(0, scrollState.maxValue)
        val safeMarginPx = with(density) { 20.dp.roundToPx() }
        if (leftPx < scrollState.value + safeMarginPx || leftPx + widthPx > scrollState.value + viewportWidthPx - safeMarginPx) {
            scrollState.animateScrollTo(centerOffset)
        }
    }

    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Box(
            modifier = modifier
                .onSizeChanged { viewportWidthPx = it.width }
                .horizontalScrollEdgeBlurFade(
                    enableLeft = true,
                    enableRight = true,
                    leftSpan = 18.dp,
                    rightSpan = 24.dp,
                    maxBlur = 4.dp,
                    leftStrengthProvider = { leftFade },
                    rightStrengthProvider = { rightFade },
                ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.horizontalScroll(scrollState),
            ) {
                labels.forEachIndexed { idx, label ->
                    val selected = idx == selectedIndex
                    val hasDot = idx in activeDotIndices && !selected
                    val bg by animateColorAsState(
                        targetValue = if (selected) colors.activePillBg else Color.Transparent,
                        animationSpec = tween(durationMillis = 150),
                        label = "appleScrollTabBg",
                    )
                    val txt by animateColorAsState(
                        targetValue = when {
                            selected -> colors.textActive
                            hasDot -> colors.accentTint
                            else -> colors.textMuted
                        },
                        animationSpec = tween(durationMillis = 150),
                        label = "appleScrollTabTxt",
                    )
                    val borderCol by animateColorAsState(
                        targetValue = if (selected && !colors.isDark) colors.cardBorder else Color.Transparent,
                        animationSpec = tween(durationMillis = 150),
                        label = "appleScrollTabBorder",
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .height(32.dp)
                            .onGloballyPositioned { coords ->
                                tabBoundsPx[idx] = coords.positionInParent().x to coords.size.width.toFloat()
                            }
                            .clip(CircleShape)
                            .background(bg, CircleShape)
                            .border(0.6.dp, borderCol, CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                            .padding(horizontal = 13.dp),
                    ) {
                        Text(
                            text = label,
                            color = txt,
                            fontSize = 13.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                        if (hasDot) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(colors.accentTint),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun <T> AppleBinarySegmentedRow(
    options: List<T>,
    selectedPredicate: (T) -> Boolean,
    labelOf: (T) -> String,
    colors: AppleCategorySheetColors,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(CircleShape)
            .background(colors.trackBg, CircleShape)
            .padding(3.dp),
    ) {
        options.forEach { opt ->
            val selected = selectedPredicate(opt)
            val fill by animateColorAsState(
                targetValue = if (selected) colors.activePillBg else Color.Transparent,
                animationSpec = tween(durationMillis = 160),
                label = "appleBinarySegBg",
            )
            val txt by animateColorAsState(
                targetValue = if (selected) colors.textActive else colors.textMuted,
                animationSpec = tween(durationMillis = 160),
                label = "appleBinarySegTxt",
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(
                        if (selected && !colors.isDark) {
                            Modifier.shadow(
                                elevation = 1.5.dp,
                                shape = CircleShape,
                                ambientColor = Color.Black.copy(alpha = 0.08f),
                                spotColor = Color.Black.copy(alpha = 0.12f),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .clip(CircleShape)
                    .background(fill, CircleShape)
                    .glassPressable(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(opt)
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = colors.isDark,
                    )
                    .padding(horizontal = 10.dp),
            ) {
                Text(
                    text = labelOf(opt),
                    color = txt,
                    fontSize = 13.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun <T> AppleInsetGroupedTwoColList(
    items: List<T>,
    isSelected: (T) -> Boolean,
    labelOf: (T) -> String,
    colors: AppleCategorySheetColors,
    onClick: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val cardShape = remember { RoundedCornerShape(18.dp) }
    val rows = remember(items) { items.chunked(2) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.cardBg, cardShape)
            .border(0.6.dp, colors.cardBorder, cardShape),
    ) {
        rows.forEachIndexed { rowIdx, rowItems ->
            if (rowIdx > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .height(0.6.dp)
                        .background(colors.hairline),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
            ) {
                val left = rowItems[0]
                AppleInsetListCell(
                    label = labelOf(left),
                    selected = isSelected(left),
                    colors = colors,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick(left)
                    },
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 9.dp)
                        .width(0.6.dp)
                        .background(colors.hairline),
                )
                val right = rowItems.getOrNull(1)
                if (right != null) {
                    AppleInsetListCell(
                        label = labelOf(right),
                        selected = isSelected(right),
                        colors = colors,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick(right)
                        },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AppleInsetListCell(
    label: String,
    selected: Boolean,
    colors: AppleCategorySheetColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            color = if (selected) {
                if (colors.isDark) colors.textActive else colors.accentTint
            } else {
                colors.textPrimary.copy(alpha = 0.90f)
            },
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = if (colors.isDark) colors.textActive else colors.accentTint,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> AppleCompactFilterPillRow(
    options: List<T>,
    isSelected: (T) -> Boolean,
    labelOf: (T) -> String,
    colors: AppleCategorySheetColors,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        options.forEach { opt ->
            val selected = isSelected(opt)
            val fill = if (selected) {
                if (colors.isDark) colors.activePillBg else Color.White
            } else {
                colors.idlePillBg
            }
            val borderColor = if (selected) {
                if (colors.isDark) colors.activePillBorder else colors.activePillBorder
            } else {
                colors.cardBorder
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = 52.dp)
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(fill, CircleShape)
                    .border(if (selected) 0.9.dp else 0.6.dp, borderColor, CircleShape)
                    .glassPressable(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(opt)
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = colors.isDark,
                    )
                    .padding(horizontal = 13.dp),
            ) {
                Text(
                    text = labelOf(opt),
                    color = if (selected) {
                        if (colors.isDark) colors.textActive else colors.accentTint
                    } else {
                        colors.textPrimary.copy(alpha = 0.84f)
                    },
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

internal data class AppleQuickActionItem(
    val label: String,
    val selected: Boolean,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

internal fun resolveAppleQuickActionIcon(label: String): ImageVector = when {
    label.contains("历史") || label.contains("记录") || label.contains("最近") -> Icons.Rounded.History
    else -> Icons.Rounded.BookmarkBorder
}

@Composable
internal fun AppleQuickActionCard(
    items: List<AppleQuickActionItem>,
    colors: AppleCategorySheetColors,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val cardShape = remember { RoundedCornerShape(16.dp) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(cardShape)
            .background(colors.cardBg, cardShape)
            .border(0.6.dp, colors.cardBorder, cardShape),
    ) {
        items.forEachIndexed { idx, item ->
            if (idx > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 10.dp)
                        .width(0.6.dp)
                        .background(colors.hairline),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 44.dp)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        item.onClick()
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = if (item.selected) colors.accentTint else colors.textPrimary.copy(alpha = 0.82f),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = item.label,
                    color = if (item.selected) colors.accentTint else colors.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Medium,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.textMuted.copy(alpha = 0.72f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
