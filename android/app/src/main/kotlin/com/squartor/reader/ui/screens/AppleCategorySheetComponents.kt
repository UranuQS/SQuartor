package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
    val trackBg: Color,
    val activePillBg: Color,
    val idlePillBg: Color,
    val closeBg: Color,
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
                cardBg = Color(0xFF25252A),
                trackBg = Color(0x40767680),
                activePillBg = Color(0xFF3E3E46),
                idlePillBg = Color(0xFF25252A),
                closeBg = Color(0xFF2C2C32),
                hairline = Color.White.copy(alpha = 0.08f),
                textPrimary = Color(0xFFF2F2F7),
                textActive = Color.White,
                textMuted = Color(0xFFA8A8B3),
                accentTint = accentTint,
            )
        } else {
            AppleCategorySheetColors(
                isDark = false,
                cardBg = Color.White,
                trackBg = Color(0x1C000000),
                activePillBg = Color.White,
                idlePillBg = Color.White,
                closeBg = Color.White,
                hairline = Color.Black.copy(alpha = 0.065f),
                textPrimary = Color(0xFF1C1C1E),
                textActive = Color(0xFF1C1C1E),
                textMuted = Color(0xFF525258),
                accentTint = accentTint,
            )
        }
    }
}

/**
 * Translucent iOS 26 `.regular` Liquid Glass shell tint for floating panels morphed out of the
 * bottom Mini-Dock (aligned with iOS 26 Safari's floating bottom page menu): lets underlying
 * covers refract softly through the outer glass frame while solid borderless inner cards maintain
 * crisp legibility in both Light and Dark themes.
 */
internal fun appleCategorySheetShellTint(isLight: Boolean): Color =
    if (isLight) Color(0xFFF6F7FB).copy(alpha = 0.56f) else Color(0xFF1A1B24).copy(alpha = 0.62f)

/**
 * Top content padding below [AppleSheetFloatingHeaderOverlay] and matching [ScrollEdgeTokens.TocSheet]
 * top veil span so scrolled rows blur & fade smoothly under the floating transparent header
 * (1:1 unified with `ReaderTocPanel` / UI_DESIGN_SPEC §4.4).
 */
internal val APPLE_SHEET_CONTENT_TOP_PADDING_DP = 58.dp
internal val APPLE_SHEET_VEIL_TOP_END_DP = 70.dp

@Composable
internal fun AppleSheetFloatingHeaderOverlay(
    modifier: Modifier = Modifier,
    headerContent: @Composable () -> Unit,
) {
    // Non-resizable morphed Liquid Glass floating panel: no sheet grabber handle and no opaque
    // header slab so the top Liquid Glass rim and scrollEdgeVeil blur-fade stay unobstructed.
    // Swallows stray taps in header gaps without blocking vertical scroll gestures underneath.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 10.dp),
    ) {
        headerContent()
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
            .then(
                if (!colors.isDark) {
                    Modifier.shadow(
                        elevation = 1.5.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.06f),
                        spotColor = Color.Black.copy(alpha = 0.10f),
                    )
                } else {
                    Modifier
                },
            )
            .glassPressable(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
                shape = CircleShape,
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = colors.isDark,
            )
            .clip(CircleShape)
            .background(colors.closeBg, CircleShape),
    ) {
        Icon(
            imageVector = SquartorIcons.Close,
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
        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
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
    if (labels.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val safeSelected = selectedIndex.coerceIn(0, labels.lastIndex)
    val trackWidth = 80.dp * labels.size + 6.dp
    BoxWithConstraints(
        modifier = modifier
            .width(trackWidth)
            .height(34.dp)
            .clip(CircleShape)
            .background(colors.trackBg, CircleShape)
            .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / labels.size.toFloat()
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * safeSelected,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
            label = "appleSegPillOffset",
        )
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .then(
                    if (!colors.isDark) {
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
                .background(colors.activePillBg, CircleShape),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize(),
        ) {
            labels.forEachIndexed { idx, label ->
                val selected = idx == safeSelected
                val txt by animateColorAsState(
                    targetValue = if (selected) colors.textActive else colors.textMuted,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    label = "appleSegTxt",
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (!selected) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                        }
                        .padding(horizontal = 8.dp),
                ) {
                    Text(
                        text = label,
                        color = txt,
                        fontSize = 13.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .height(32.dp)
                            .onGloballyPositioned { coords ->
                                tabBoundsPx[idx] = coords.positionInParent().x to coords.size.width.toFloat()
                            }
                            .then(
                                if (selected && !colors.isDark) {
                                    Modifier.shadow(
                                        elevation = 1.5.dp,
                                        shape = CircleShape,
                                        ambientColor = Color.Black.copy(alpha = 0.06f),
                                        spotColor = Color.Black.copy(alpha = 0.10f),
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
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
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
    if (options.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val selectedIdx = options.indexOfFirst(selectedPredicate).coerceAtLeast(0)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(CircleShape)
            .background(colors.trackBg, CircleShape)
            .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / options.size.toFloat()
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIdx,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
            label = "appleBinarySegOffset",
        )
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .then(
                    if (!colors.isDark) {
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
                .background(colors.activePillBg, CircleShape),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize(),
        ) {
            options.forEachIndexed { idx, opt ->
                val selected = idx == selectedIdx
                val txt by animateColorAsState(
                    targetValue = if (selected) colors.textActive else colors.textMuted,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    label = "appleBinarySegTxt",
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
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
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
    val cardShape = remember { RoundedCornerShape(20.dp) }
    val rows = remember(items) { items.chunked(2) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.cardBg, cardShape),
    ) {
        rows.forEachIndexed { rowIdx, rowItems ->
            if (rowIdx > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .height(0.5.dp)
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
                        .padding(vertical = 10.dp)
                        .width(0.5.dp)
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
            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = SquartorIcons.Check,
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
            val fill by animateColorAsState(
                targetValue = if (selected) colors.accentTint else colors.idlePillBg,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                label = "appleFilterPillFill",
            )
            val txtColor by animateColorAsState(
                targetValue = if (selected) Color.White else colors.textPrimary.copy(alpha = 0.88f),
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                label = "appleFilterPillTxt",
            )
            val selectScale by animateFloatAsState(
                targetValue = if (selected) 1.02f else 1f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 520f),
                label = "appleFilterPillScale",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = 52.dp)
                    .height(32.dp)
                    .graphicsLayer {
                        scaleX = selectScale
                        scaleY = selectScale
                    }
                    .glassPressable(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(opt)
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = colors.isDark,
                    )
                    .clip(CircleShape)
                    .background(fill, CircleShape)
                    .padding(horizontal = 13.dp),
            ) {
                Text(
                    text = labelOf(opt),
                    color = txtColor,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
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
    label.contains("历史") || label.contains("记录") || label.contains("最近") -> SquartorIcons.History
    else -> SquartorIcons.BookmarkBorder
}

@Composable
internal fun AppleQuickActionCard(
    items: List<AppleQuickActionItem>,
    colors: AppleCategorySheetColors,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val cardShape = remember { RoundedCornerShape(18.dp) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(cardShape)
            .background(colors.cardBg, cardShape),
    ) {
        items.forEachIndexed { idx, item ->
            if (idx > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 10.dp)
                        .width(0.5.dp)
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
                    style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = SquartorIcons.ChevronRight,
                    contentDescription = null,
                    tint = colors.textMuted.copy(alpha = 0.72f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
