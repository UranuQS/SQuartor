package com.squartor.reader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.LiquidGlassToggle
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.glass.resolveAppleSolidAccentFill
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorTypography.tabularNumbers
import java.net.URLDecoder
import kotlin.math.abs
import kotlinx.coroutines.launch

internal sealed interface ComicSourcesChildPage {
    data object Repositories : ComicSourcesChildPage
    data class ComicSourceDetail(val sourceKey: String) : ComicSourcesChildPage
    data class NovelSourceDetail(val sourceUrl: String) : ComicSourcesChildPage
}

internal enum class SettingsSourceKindTab {
    Comic,
    LightNovel,
}

internal enum class SourceSubscriptionKind {
    VeneraComicRepoIndex,
    VeneraComicScript,
    LegadoNovelJson,
    Unknown,
}

private val JSON_LEGADO_KEY_REGEX = Regex(""""(?:bookSourceUrl|bookSourceName|ruleSearch|ruleBookInfo)"\s*:""")
private val JSON_VENERA_FILENAME_REGEX = Regex(""""(?:fileName|filename)"\s*:""")
private val JSON_VENERA_WRAPPER_REGEX = Regex(""""(?:sources|comics)"\s*:\s*\[""")
private val JSON_NAME_KEY_REGEX = Regex(""""name"\s*:""")
private val JSON_URL_OR_VERSION_KEY_REGEX = Regex(""""(?:url|version)"\s*:""")

/**
 * Classifies a downloaded or pasted book-source payload purely from its open schema fields
 * (Legado JSON vs Venera repository index vs Venera JS script) with zero hardcoded domains.
 */
internal fun classifySourceSubscriptionPayload(
    rawBody: String,
    sourceUrl: String? = null,
): SourceSubscriptionKind {
    val trimmed = rawBody.trim().removePrefix("\uFEFF").trimStart()
    if (trimmed.isEmpty()) return SourceSubscriptionKind.Unknown
    if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
        val sample = if (trimmed.length > 32_768) trimmed.substring(0, 32_768) else trimmed
        return when {
            JSON_LEGADO_KEY_REGEX.containsMatchIn(sample) -> SourceSubscriptionKind.LegadoNovelJson
            JSON_VENERA_FILENAME_REGEX.containsMatchIn(sample) -> SourceSubscriptionKind.VeneraComicRepoIndex
            JSON_VENERA_WRAPPER_REGEX.containsMatchIn(sample) -> SourceSubscriptionKind.VeneraComicRepoIndex
            JSON_NAME_KEY_REGEX.containsMatchIn(sample) && JSON_URL_OR_VERSION_KEY_REGEX.containsMatchIn(sample) ->
                SourceSubscriptionKind.VeneraComicRepoIndex
            else -> SourceSubscriptionKind.Unknown
        }
    }

    val cleanPath = sourceUrl?.trim()?.substringBefore('?')?.substringBefore('#').orEmpty()
    if (cleanPath.endsWith(".js", ignoreCase = true)) {
        return SourceSubscriptionKind.VeneraComicScript
    }
    if (trimmed.contains("extends ComicSource") ||
        (trimmed.contains("class ") && (trimmed.contains("loadComic") || trimmed.contains("key =") || trimmed.contains("key=")))
    ) {
        return SourceSubscriptionKind.VeneraComicScript
    }
    return SourceSubscriptionKind.Unknown
}

@Composable
internal fun OnlineExtensionsToggleSection(
    style: ReadingStyle,
    onUpdateStyle: (ReadingStyle) -> Unit,
    palette: AppPalette,
) {
    SettingsTonalSection(
        header = "在线扩展",
        palette = palette,
    ) {
        CompactExtensionToggleRow(
            title = "在线漫画扩展",
            checked = style.onlineComicExtensionEnabled,
            palette = palette,
            onCheckedChange = { enabled ->
                onUpdateStyle(style.copy(onlineComicExtensionEnabled = enabled))
            },
        )
        SettingsRowDivider(palette)
        CompactExtensionToggleRow(
            title = "在线轻小说扩展",
            checked = style.onlineNovelExtensionEnabled,
            palette = palette,
            onCheckedChange = { enabled ->
                onUpdateStyle(style.copy(onlineNovelExtensionEnabled = enabled))
            },
        )
    }
}

@Composable
internal fun CompactExtensionToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    palette: AppPalette,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
            .padding(horizontal = SquartorSpacing.Md, vertical = 7.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(SquartorSpacing.Xs))
                .settingsSolidRowPressFeedback(
                    enabled = true,
                    palette = palette,
                    tintOnPress = false,
                    onClick = { onCheckedChange(!checked) },
                ),
        ) {
            Text(
                text = title,
                color = palette.text,
                style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = palette.muted,
                    style = SquartorTypography.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        LiquidGlassToggle(
            checked = checked,
            onCheckedChange = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(it)
            },
            palette = palette,
        )
    }
}

@Composable
internal fun SectionHeaderTextAction(
    label: String,
    active: Boolean,
    palette: AppPalette,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val accent = resolveAppleCrispAccentInk(palette, !palette.isLight)
    Text(
        text = label,
        color = if (active) accent else settingsSecondaryTextColor(palette),
        style = SquartorTypography.Caption.copy(
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
        ),
        maxLines = 1,
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
    )
}

@Composable
internal fun SettingsSourceTypeSegmentedPill(
    selectedTab: SettingsSourceKindTab,
    comicLabel: String,
    novelLabel: String,
    onSelectTab: (SettingsSourceKindTab) -> Unit,
    palette: AppPalette,
) {
    val haptics = LocalHapticFeedback.current
    val isDark = !palette.isLight
    val trackBg = if (isDark) Color(0xFF1F2027) else SquartorSurfaces.SegmentedTrackLight
    val thumbBg = if (isDark) Color(0xFF45464E) else Color.White
    val selectedInk = if (isDark) Color.White else Color(0xFF1C1C1E)
    val unselectedInk = if (isDark) Color(0xFFEBEBF5).copy(alpha = 0.56f) else Color(0xFF3C3C43).copy(alpha = 0.60f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(CircleShape)
            .background(trackBg)
            .padding(3.dp),
    ) {
        val halfWidth = maxWidth / 2
        val thumbOffset by animateDpAsState(
            targetValue = if (selectedTab == SettingsSourceKindTab.Comic) 0.dp else halfWidth,
            animationSpec = spring(
                dampingRatio = SquartorMotion.SegmentedSwitch.dampingRatio,
                stiffness = SquartorMotion.SegmentedSwitch.stiffness,
            ),
            label = "settingsSourceKindSegThumb",
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(halfWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(thumbBg),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            val comicSelected = selectedTab == SettingsSourceKindTab.Comic
            val comicColor by animateColorAsState(
                targetValue = if (comicSelected) selectedInk else unselectedInk,
                animationSpec = tween(180),
                label = "settingsSourceKindComicText",
            )
            val novelColor by animateColorAsState(
                targetValue = if (!comicSelected) selectedInk else unselectedInk,
                animationSpec = tween(180),
                label = "settingsSourceKindNovelText",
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
                        if (!comicSelected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(SettingsSourceKindTab.Comic)
                        }
                    },
            ) {
                Text(
                    text = comicLabel,
                    color = comicColor,
                    style = SquartorTypography.Subhead.tabularNumbers().copy(
                        fontWeight = if (comicSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }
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
                        if (comicSelected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(SettingsSourceKindTab.LightNovel)
                        }
                    },
            ) {
                Text(
                    text = novelLabel,
                    color = novelColor,
                    style = SquartorTypography.Subhead.tabularNumbers().copy(
                        fontWeight = if (!comicSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Tactile iOS 26 drag-to-reorder grouped source list:
 * - In [reorderMode], dragging vertically anywhere on a row (including its `=` drag handle) lifts it
 *   immediately with zero hold delay and swaps smoothly across neighbors with haptic ticks.
 * - Outside [reorderMode], long-pressing a row (when >= 2 items) lifts it directly for ad-hoc reorder
 *   while preserving normal row taps, toggle switches, and parent vertical scrolling.
 */
@Composable
internal fun <T> DraggableSourceListContent(
    items: List<T>,
    itemKey: (T) -> String,
    reorderMode: Boolean,
    palette: AppPalette,
    onMoveItem: (key: String, delta: Int) -> Unit,
    onDraggingChanged: (Boolean) -> Unit,
    rowContent: @Composable (item: T, isDragged: Boolean, dragHandleModifier: Modifier) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val isDark = !palette.isLight
    var draggedKey by remember { mutableStateOf<String?>(null) }
    var liveDragOffsetY by remember { mutableFloatStateOf(0f) }
    val settleOffsetY = remember { Animatable(0f) }
    var settlingKey by remember { mutableStateOf<String?>(null) }
    val rowHeightsPx = remember { mutableStateMapOf<String, Float>() }
    val latestItems by rememberUpdatedState(items)
    val latestOnMoveItem by rememberUpdatedState(onMoveItem)
    val latestOnDraggingChanged by rememberUpdatedState(onDraggingChanged)

    DisposableEffect(Unit) {
        onDispose { latestOnDraggingChanged(false) }
    }

    LaunchedEffect(items.size) {
        if (items.size < 2 && draggedKey != null) {
            draggedKey = null
            liveDragOffsetY = 0f
            settlingKey = null
            settleOffsetY.snapTo(0f)
            latestOnDraggingChanged(false)
        }
    }

    val elevatedCardBg = if (isDark) Color(0xFF27272D) else Color.White
    val elevatedShape = RoundedCornerShape(18.dp)
    val canDrag = items.size >= 2

    items.forEachIndexed { idx, item ->
        val k = itemKey(item)
        key(k) {
            val latestIdx by rememberUpdatedState(idx)
            var committedIndex by remember { mutableIntStateOf(idx) }
            var pendingJumpPx by remember { mutableFloatStateOf(0f) }
            val swapOffsetY = remember { Animatable(0f) }
            val isDragged = draggedKey == k
            val isSettling = settlingKey == k && !isDragged
            val draggedIndex = draggedKey?.let { dk -> items.indexOfFirst { itemKey(it) == dk } } ?: -1

            // Synchronously compensate index shifts during composition (BEFORE draw) so swapped
            // sibling rows never flash at their new slot for 1 frame before gliding smoothly.
            if (idx != committedIndex) {
                val delta = committedIndex - idx
                committedIndex = idx
                val myHeight = rowHeightsPx[k] ?: 0f
                if (!isDragged && myHeight > 1f) {
                    pendingJumpPx += delta * myHeight
                }
            }

            LaunchedEffect(committedIndex, isDragged) {
                val jump = pendingJumpPx
                if (isDragged) {
                    pendingJumpPx = 0f
                    swapOffsetY.snapTo(0f)
                } else if (abs(jump) > 0.5f) {
                    val start = swapOffsetY.value + jump
                    swapOffsetY.snapTo(start)
                    pendingJumpPx = 0f
                    swapOffsetY.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = 480f,
                            visibilityThreshold = 0.5f,
                        ),
                    )
                }
            }

            val liftScale by animateFloatAsState(
                targetValue = if (isDragged) 1.015f else 1f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
                label = "sourceDragLiftScale",
            )

            fun handleDragDelta(dy: Float) {
                val listNow = latestItems
                val curIdx = listNow.indexOfFirst { itemKey(it) == k }
                if (curIdx < 0) return
                val curH = rowHeightsPx[k]?.takeIf { it > 1f } ?: 160f
                val maxUp = -(curIdx * curH + curH * 0.28f)
                val maxDown = ((listNow.lastIndex - curIdx) * curH + curH * 0.28f)
                var nextOffset = (liveDragOffsetY + dy).coerceIn(maxUp, maxDown)

                if (nextOffset > curH * 0.52f && curIdx < listNow.lastIndex) {
                    val neighborKey = itemKey(listNow[curIdx + 1])
                    val neighborH = rowHeightsPx[neighborKey]?.takeIf { it > 1f } ?: curH
                    nextOffset -= neighborH
                    liveDragOffsetY = nextOffset
                    latestOnMoveItem(k, +1)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } else if (nextOffset < -curH * 0.52f && curIdx > 0) {
                    val neighborKey = itemKey(listNow[curIdx - 1])
                    val neighborH = rowHeightsPx[neighborKey]?.takeIf { it > 1f } ?: curH
                    nextOffset += neighborH
                    liveDragOffsetY = nextOffset
                    latestOnMoveItem(k, -1)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } else {
                    liveDragOffsetY = nextOffset
                }
            }

            fun finishDrag() {
                if (draggedKey != k) return
                val residual = liveDragOffsetY
                settlingKey = k
                draggedKey = null
                liveDragOffsetY = 0f
                latestOnDraggingChanged(false)
                scope.launch {
                    settleOffsetY.snapTo(residual)
                    if (abs(residual) > 0.5f) {
                        settleOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.84f, stiffness = 540f, visibilityThreshold = 0.5f),
                        )
                    }
                    if (settlingKey == k) settlingKey = null
                }
            }

            val immediateDragModifier = if (canDrag && reorderMode) {
                Modifier.pointerInput(k, reorderMode) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            settlingKey = null
                            liveDragOffsetY = 0f
                            draggedKey = k
                            latestOnDraggingChanged(true)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            handleDragDelta(dragAmount)
                        },
                        onDragEnd = { finishDrag() },
                        onDragCancel = { finishDrag() },
                    )
                }
            } else {
                Modifier
            }

            val longPressDragModifier = if (canDrag && !reorderMode) {
                Modifier.pointerInput(k, canDrag, reorderMode) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            if (latestIdx in latestItems.indices) {
                                settlingKey = null
                                liveDragOffsetY = 0f
                                draggedKey = k
                                latestOnDraggingChanged(true)
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            handleDragDelta(dragAmount.y)
                        },
                        onDragEnd = { finishDrag() },
                        onDragCancel = { finishDrag() },
                    )
                }
            } else {
                Modifier
            }

            val hideTopDivider = isDragged || (draggedIndex >= 0 && idx == draggedIndex + 1)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragged || isSettling) 10f else if (abs(swapOffsetY.value + pendingJumpPx) > 1f) 2f else 0f)
                    .graphicsLayer {
                        translationY = when {
                            isDragged -> liveDragOffsetY
                            isSettling -> settleOffsetY.value
                            else -> swapOffsetY.value + pendingJumpPx
                        }
                        scaleX = liftScale
                        scaleY = liftScale
                    }
                    .then(
                        if (isDragged) {
                            Modifier
                                .shadow(
                                    elevation = if (isDark) 12.dp else 8.dp,
                                    shape = elevatedShape,
                                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.16f),
                                    spotColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.16f),
                                )
                                .clip(elevatedShape)
                                .background(elevatedCardBg, elevatedShape)
                        } else {
                            Modifier
                        },
                    )
                    .onSizeChanged { sz ->
                        if (sz.height > 0) rowHeightsPx[k] = sz.height.toFloat()
                    }
                    .then(immediateDragModifier)
                    .then(longPressDragModifier),
            ) {
                if (idx > 0 && !hideTopDivider) {
                    SettingsRowDivider(palette)
                }
                rowContent(item, isDragged, immediateDragModifier)
            }
        }
    }
}

@Composable
internal fun ComicSourceHubStatCell(
    value: String,
    label: String,
    valueColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier,
    ) {
        Text(
            text = value,
            color = valueColor,
            style = SquartorTypography.TopBarTitle.tabularNumbers(),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Text(
            text = label,
            color = mutedColor,
            style = SquartorTypography.MicroBadge,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
internal fun ComicSourcesHubNavRow(
    title: String,
    trailingText: String,
    icon: ImageVector,
    iconTint: Color,
    palette: AppPalette,
    showChevron: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
            .settingsSolidRowPressFeedback(
                enabled = enabled,
                palette = palette,
                scaleOnPress = false,
                tintOnPress = true,
                onClick = onClick,
            )
            .padding(horizontal = SquartorSpacing.Md, vertical = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(24.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint.copy(alpha = if (enabled) iconTint.alpha else SquartorSurfaces.DisabledAlpha),
                modifier = Modifier.size(21.dp),
            )
        }
        Text(
            text = title,
            color = palette.text.copy(alpha = if (enabled) 1f else SquartorSurfaces.DisabledAlpha),
            style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailingText.isNotEmpty()) {
            Text(
                text = trailingText,
                color = settingsSecondaryTextColor(palette),
                style = SquartorTypography.Subhead.tabularNumbers().copy(fontWeight = FontWeight.Normal),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showChevron) {
            Icon(
                imageVector = SquartorIcons.ChevronRight,
                contentDescription = null,
                tint = settingsChevronTint(palette),
                modifier = Modifier.size(SquartorIconSizes.Menu),
            )
        }
    }
}

@Composable
internal fun SourceMiniActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    palette: AppPalette,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Xxs),
        modifier = Modifier
            .defaultMinSize(minHeight = 34.dp)
            .clip(CircleShape)
            .background(bg)
            .settingsSolidRowPressFeedback(
                enabled = true,
                palette = palette,
                tintOnPress = false,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(SquartorIconSizes.Inline),
        )
        Text(
            text = label,
            color = tint,
            style = SquartorTypography.MicroBadge.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Integrated borderless URL / JSON input row sitting directly inside a [SettingsTonalGroupCard]
 * with an inline submit capsule (replaces floating orphan search bars on canvas).
 */
@Composable
internal fun SettingsCardInlineUrlInputRow(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    submitLabel: String,
    enabled: Boolean,
    palette: AppPalette,
    onSubmit: () -> Unit,
) {
    val isDark = !palette.isLight
    val accent = resolveAppleCrispAccentInk(palette, isDark)
    val solidAccentFill = resolveAppleSolidAccentFill(palette, isDark)
    val focusManager = LocalFocusManager.current
    val clearBg = if (palette.isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f)
    val canSubmit = value.isNotBlank() && enabled

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Xs),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
            .padding(start = SquartorSpacing.Md, end = 10.dp, top = 7.dp, bottom = 7.dp),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = SquartorTypography.Subhead.copy(
                color = if (enabled) palette.text else palette.muted,
                fontWeight = FontWeight.Normal,
            ),
            cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (canSubmit) {
                        focusManager.clearFocus()
                        onSubmit()
                    }
                },
            ),
            modifier = Modifier.weight(1f),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = palette.muted.copy(alpha = 0.65f),
                            style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Normal),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
        if (value.isNotEmpty() && enabled) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(clearBg)
                    .clickable { onValueChange("") },
            ) {
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = "清空链接",
                    tint = palette.muted,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .height(32.dp)
                .clip(CircleShape)
                .background(
                    if (canSubmit) solidAccentFill
                    else palette.text.copy(alpha = if (isDark) 0.09f else 0.06f),
                )
                .settingsSolidRowPressFeedback(
                    enabled = canSubmit,
                    palette = palette,
                    tintOnPress = false,
                    onClick = {
                        focusManager.clearFocus()
                        onSubmit()
                    },
                )
                .padding(horizontal = 13.dp),
        ) {
            Text(
                text = submitLabel,
                color = if (canSubmit) Color.White else palette.text.copy(alpha = SquartorSurfaces.DisabledAlpha),
                style = SquartorTypography.Caption.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private val GENERIC_REPO_PATH_SEGMENTS = setOf(
    "gh", "npm", "blob", "raw", "refs", "heads", "tags", "tree", "main", "master",
)

/**
 * Formats a repository/subscription URL into a readable `(title, host)` pair so multiple files
 * hosted on the same CDN (e.g. `fastly.jsdelivr.net`) never collapse into identical titles.
 */
internal fun formatSourceRepoDisplay(url: String): Pair<String, String> {
    val cleanUrl = url.trim().substringBefore('?').substringBefore('#')
    val afterScheme = cleanUrl.substringAfter("://", cleanUrl)
    val host = afterScheme.substringBefore('/').ifBlank { cleanUrl }
    val rawPath = afterScheme.substringAfter('/', "")
    if (rawPath.isBlank()) return host to cleanUrl

    val segments = rawPath.split('/')
        .map { seg ->
            runCatching { URLDecoder.decode(seg, "UTF-8") }.getOrDefault(seg).trim()
        }
        .filter { it.isNotBlank() }
    if (segments.isEmpty()) return host to cleanUrl

    val meaningful = segments.filter { seg ->
        seg.lowercase() !in GENERIC_REPO_PATH_SEGMENTS
    }.map { seg ->
        seg.substringBefore('@').ifBlank { seg }
    }
    val effective = if (meaningful.isNotEmpty()) meaningful else segments
    val title = if (effective.size >= 2) {
        "${effective[effective.lastIndex - 1]} / ${effective.last()}"
    } else {
        effective.last()
    }
    return title to host
}
