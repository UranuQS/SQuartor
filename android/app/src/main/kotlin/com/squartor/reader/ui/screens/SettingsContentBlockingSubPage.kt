package com.squartor.reader.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ContentBlockingFilter
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.resolveAppleSolidAccentFill
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import kotlinx.coroutines.delay

/**
 * 「内容屏蔽」设置子页（开放画布 + 0 嵌套框 + 0 外描边 + 全状态规范过渡）：
 * - 顶部独立 L1 胶囊输入框 + 拆分的独立同高「添加」胶囊按钮（颜色、占位符与按压均平滑过渡）；
 * - 极简「屏蔽范围」单行开关卡；
 * - 固定 `24.dp` 组头（`· N` 与「清空全部」柔和显隐，零位置跳变）+ 定高开放画布标签墙
 *   （单条增删 `200ms/160ms` 缩放淡入淡出不裁切，空态严格遵循 `160ms` 淡出 + `240ms` 淡入微升）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContentBlockingSubPage(
    style: ReadingStyle,
    palette: AppPalette,
    onUpdateStyle: (ReadingStyle) -> Unit,
    onBack: () -> Unit,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val currentStyle by rememberUpdatedState(style)
    val isLight = palette.isLight
    val isDark = !isLight
    val accentSolidFill = remember(palette.primary, isDark) {
        resolveAppleSolidAccentFill(palette, isDark)
    }
    val secondaryInk = settingsSecondaryTextColor(palette)
    val dangerInk = SquartorSurfaces.danger(isLight)
    val tonalSurface = settingsTonalSurfaceColor(palette)

    var inputDraft by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }

    // Retain last non-zero count so `" · N"` fades out smoothly without flashing `" · 0"`.
    var retainedCount by remember { mutableIntStateOf(style.blockedTags.size) }
    if (style.blockedTags.isNotEmpty() && retainedCount != style.blockedTags.size) {
        retainedCount = style.blockedTags.size
    }

    // Per-tag transition states so newly added chips fade+scale in and removed chips fade+scale out
    // cleanly without horizontal clip artifacts or layout jumps.
    val renderedTags = remember {
        mutableStateListOf<String>().apply { addAll(style.blockedTags) }
    }
    val tagVisibilityMap = remember {
        LinkedHashMap<String, MutableTransitionState<Boolean>>().apply {
            style.blockedTags.forEach { tag ->
                put(tag, MutableTransitionState(true))
            }
        }
    }

    // Synchronize additions & removals immediately on Frame 0 so every transition starts without 1-frame lag.
    val activeTagSet = style.blockedTags.toHashSet()
    style.blockedTags.forEach { tag ->
        val existingState = tagVisibilityMap[tag]
        if (existingState == null) {
            tagVisibilityMap[tag] = MutableTransitionState(false).apply { targetState = true }
        } else if (!existingState.targetState) {
            existingState.targetState = true
        }
        if (tag !in renderedTags) {
            renderedTags.add(tag)
        }
    }
    renderedTags.forEach { tag ->
        if (tag !in activeTagSet) {
            tagVisibilityMap[tag]?.targetState = false
        }
    }

    LaunchedEffect(style.blockedTags) {
        val currentActive = style.blockedTags.toHashSet()
        val hasInactive = renderedTags.any { it !in currentActive }
        if (hasInactive) {
            delay(180L)
            val latestActive = currentStyle.blockedTags.toHashSet()
            val toPrune = renderedTags.filter { it !in latestActive }
            toPrune.forEach { tag ->
                renderedTags.remove(tag)
                tagVisibilityMap.remove(tag)
            }
        }
    }

    fun submitInput() {
        val raw = inputDraft.trim()
        if (raw.isEmpty()) return
        val next = ContentBlockingFilter.addBlockedTags(currentStyle.blockedTags, raw)
        if (next !== currentStyle.blockedTags) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onUpdateStyle(currentStyle.copy(blockedTags = next))
        }
        inputDraft = ""
        focusManager.clearFocus()
    }

    val canAdd = inputDraft.isNotBlank()
    val placeholderAlpha by animateFloatAsState(
        targetValue = if (inputDraft.isEmpty()) 1f else 0f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "blockingPlaceholderAlpha",
    )
    val addButtonInteraction = remember { MutableInteractionSource() }
    val addButtonPressed by addButtonInteraction.collectIsPressedAsState()
    val addButtonBg by animateColorAsState(
        targetValue = if (canAdd) accentSolidFill else tonalSurface,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "blockingAddBtnBg",
    )
    val addButtonInk by animateColorAsState(
        targetValue = if (canAdd) {
            com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(accentSolidFill)
        } else {
            palette.text.copy(alpha = SquartorSurfaces.DisabledAlpha)
        },
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "blockingAddBtnInk",
    )
    val addButtonScale by animateFloatAsState(
        targetValue = if (canAdd && addButtonPressed) 0.968f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
        label = "blockingAddBtnScale",
    )
    val emptyLiftPx = remember(density) { with(density) { 10.dp.roundToPx() } }

    SubPageScaffold(
        title = "内容屏蔽",
        palette = palette,
        onBack = onBack,
        overlays = {
            SettingsConfirmActionSheet(
                visible = showClearConfirm,
                title = "清空全部屏蔽词？",
                message = "清空后将恢复发现页与搜索中被隐藏的在线作品。",
                confirmText = "清空全部",
                palette = palette,
                destructive = true,
                onDismiss = { showClearConfirm = false },
                onConfirm = {
                    showClearConfirm = false
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onUpdateStyle(currentStyle.copy(blockedTags = emptyList()))
                },
            )
        },
    ) {
        // Section 1: Decoupled L1 capsule input + standalone L1 Add pill button (ZERO nested boxes, ZERO borders)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .settingsPorcelainCardShadow(palette = palette, cornerRadius = 25.dp)
                    .clip(CircleShape)
                    .background(tonalSurface, CircleShape)
                    .padding(horizontal = 18.dp),
            ) {
                if (placeholderAlpha > 0.004f) {
                    Text(
                        text = "添加标签或关键词，逗号分隔",
                        color = secondaryInk,
                        style = SquartorTypography.Subhead,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer { alpha = placeholderAlpha },
                    )
                }
                BasicTextField(
                    value = inputDraft,
                    onValueChange = { inputDraft = it },
                    singleLine = true,
                    textStyle = SquartorTypography.Body.copy(
                        color = palette.text,
                        fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                    ),
                    cursorBrush = SolidColor(accentSolidFill),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitInput() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(50.dp)
                    .graphicsLayer {
                        scaleX = addButtonScale
                        scaleY = addButtonScale
                    }
                    .settingsPorcelainCardShadow(palette = palette, cornerRadius = 25.dp)
                    .clip(CircleShape)
                    .background(addButtonBg, CircleShape)
                    .clickable(
                        enabled = canAdd,
                        interactionSource = addButtonInteraction,
                        indication = null,
                    ) { submitInput() }
                    .padding(horizontal = 20.dp),
            ) {
                Text(
                    text = "添加",
                    color = addButtonInk,
                    style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }

        // Section 2: Clean single-row scope toggle (no verbose explanatory paragraph)
        SettingsTonalSection(
            header = "屏蔽范围",
            palette = palette,
        ) {
            SettingsToggleRow(
                title = "同时匹配作品标题",
                checked = style.blockMatchTitle,
                palette = palette,
                openCanvas = false,
                onCheckedChange = { enabled ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateStyle(currentStyle.copy(blockMatchTitle = enabled))
                },
            )
        }

        // Section 3: Fixed-height header (ZERO vertical jump) + non-clipping open-canvas tag wall
        Column(
            verticalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .padding(horizontal = SquartorSpacing.Md),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "已屏蔽词条",
                        color = secondaryInk,
                        style = SquartorTypography.Caption.copy(
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.2.sp,
                        ),
                        maxLines = 1,
                    )
                    AnimatedVisibility(
                        visible = style.blockedTags.isNotEmpty(),
                        enter = fadeIn(tween(200, easing = FastOutSlowInEasing)),
                        exit = fadeOut(tween(150, easing = FastOutSlowInEasing)),
                    ) {
                        Text(
                            text = " · $retainedCount",
                            color = secondaryInk,
                            style = SquartorTypography.Caption.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                                letterSpacing = 0.2.sp,
                            ),
                            maxLines = 1,
                        )
                    }
                }
                AnimatedVisibility(
                    visible = style.blockedTags.isNotEmpty(),
                    enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                        scaleIn(
                            initialScale = 0.90f,
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                        ),
                    exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                        scaleOut(
                            targetScale = 0.90f,
                            animationSpec = tween(150, easing = FastOutSlowInEasing),
                        ),
                ) {
                    Text(
                        text = "清空全部",
                        color = dangerInk,
                        style = SquartorTypography.Caption.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showClearConfirm = true
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Stable-min-height open canvas: empty state and tag chips cross-fade cleanly in place
            // with ZERO container height-clipping or downward drift (DESIGN.md §4.3: 160ms out / 240ms lift-in).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 188.dp),
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = style.blockedTags.isEmpty(),
                    enter = fadeIn(
                        tween(durationMillis = 240, delayMillis = 100, easing = FastOutSlowInEasing),
                    ) + slideInVertically(
                        animationSpec = tween(durationMillis = 240, delayMillis = 100, easing = FastOutSlowInEasing),
                    ) { emptyLiftPx },
                    exit = fadeOut(
                        tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    ) {
                        AppleEmptyStateView(
                            icon = SquartorIcons.VisibilityOff,
                            headline = "暂无屏蔽词",
                            subtitle = "",
                            palette = palette,
                            accentOverride = accentSolidFill,
                            iconTintOverride = secondaryInk,
                        )
                    }
                }

                if (renderedTags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopStart),
                    ) {
                        renderedTags.forEach { tag ->
                            key(tag) {
                                val visState = tagVisibilityMap.getOrPut(tag) {
                                    MutableTransitionState(true)
                                }
                                AnimatedVisibility(
                                    visibleState = visState,
                                    enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                        scaleIn(
                                            initialScale = 0.86f,
                                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                        ),
                                    exit = fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                                        scaleOut(
                                            targetScale = 0.86f,
                                            animationSpec = tween(160, easing = FastOutSlowInEasing),
                                        ),
                                ) {
                                    val chipInteraction = remember { MutableInteractionSource() }
                                    val chipPressed by chipInteraction.collectIsPressedAsState()
                                    val chipScale by animateFloatAsState(
                                        targetValue = if (chipPressed) 0.968f else 1f,
                                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
                                        label = "blockedTagChipPressScale",
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .height(36.dp)
                                            .graphicsLayer {
                                                scaleX = chipScale
                                                scaleY = chipScale
                                            }
                                            .settingsPorcelainCardShadow(palette = palette, cornerRadius = 18.dp)
                                            .clip(CircleShape)
                                            .background(tonalSurface, CircleShape)
                                            .clickable(
                                                interactionSource = chipInteraction,
                                                indication = null,
                                            ) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onUpdateStyle(
                                                    currentStyle.copy(
                                                        blockedTags = ContentBlockingFilter.removeBlockedTag(
                                                            currentStyle.blockedTags,
                                                            tag,
                                                        ),
                                                    ),
                                                )
                                            }
                                            .padding(start = 14.dp, end = 10.dp),
                                    ) {
                                        Text(
                                            text = tag.displayAppZh(),
                                            color = palette.text,
                                            style = SquartorTypography.Subhead,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Icon(
                                            imageVector = SquartorIcons.Close,
                                            contentDescription = "移除屏蔽词",
                                            tint = secondaryInk,
                                            modifier = Modifier.size(13.dp),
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
