package com.squartor.reader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroModal
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.Ios27PrecisionSlider
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27LiftedInnerPillSurface

/**
 * 统一设置子页行内单选下拉项（参考图 2/3「当前值 ⇅」样式）：
 * - 常规选项（≤7 项）点击后从行右侧原地展开实时液态玻璃 `VitroGlassPopoverMenu`；
 * - 超长列表（如系统 TTS 音色）自动切换为可滚动的 `InWindowVitroModal` 玻璃选择器，避免页面臃肿。
 */
@Composable
internal fun <T> SettingsPickerRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    palette: AppPalette,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    valueOverride: String? = null,
    leadingSwatchColor: Color? = null,
    @Suppress("UNUSED_PARAMETER") rowShape: Shape = RectangleShape,
    popoverWidth: Dp = 204.dp,
    useScrollableModalThreshold: Int = 7,
    openCanvas: Boolean = false,
) {
    val haptics = LocalHapticFeedback.current
    val powerSave = LocalPowerSaveMode.current
    val accentPalette = rememberSettingsAccentPalette(palette)
    val selectedLabel = valueOverride
        ?: options.firstOrNull { it.first == selected }?.second
        ?: ""
    var expanded by remember { mutableStateOf(false) }
    var anchorBounds by remember { mutableStateOf<Rect?>(null) }
    var anchorVisibility by remember { mutableFloatStateOf(1f) }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fallbackPressBg by animateColorAsState(
        targetValue = if (pressed && powerSave) {
            if (palette.isLight) Color(0xFF131826).copy(alpha = 0.045f)
            else Color.White.copy(alpha = 0.065f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(120),
        label = "settingsPickerFallbackPress",
    )

    val anchorPillContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(
                start = 8.dp,
                end = if (openCanvas) 0.dp else 8.dp,
                top = 4.dp,
                bottom = 4.dp,
            ),
        ) {
            if (leadingSwatchColor != null) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(leadingSwatchColor)
                        .border(0.6.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                )
            }
            Text(
                text = selectedLabel,
                color = palette.muted,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Rounded.UnfoldMore,
                contentDescription = "选择$title",
                tint = palette.text.copy(alpha = 0.36f),
                modifier = Modifier.size(17.dp),
            )
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (subtitle.isNullOrBlank()) 54.dp else 64.dp)
            .background(fallbackPressBg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                expanded = true
            }
            .padding(
                start = if (openCanvas) 0.dp else 16.dp,
                end = if (openCanvas) 0.dp else 8.dp,
                top = 7.dp,
                bottom = 7.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        }
        Box(
            modifier = Modifier
                .onGloballyPositioned { coords ->
                    anchorBounds = coords.boundsInRoot()
                }
                .graphicsLayer {
                    alpha = if (options.size <= useScrollableModalThreshold) anchorVisibility else 1f
                },
        ) {
            anchorPillContent()
        }
    }

    if (options.size <= useScrollableModalThreshold) {
        val menuItems = remember(options, selected, accentPalette) {
            options.map { (optValue, optLabel) ->
                VitroGlassPopoverItem(
                    label = optLabel,
                    selected = optValue == selected,
                    tint = if (optValue == selected) accentPalette.accentText else Color.Unspecified,
                    onClick = {
                        expanded = false
                        if (optValue != selected) {
                            onSelect(optValue)
                        }
                    },
                )
            }
        }
        VitroGlassPopoverMenu(
            visible = expanded,
            anchorBoundsInRoot = anchorBounds,
            items = menuItems,
            palette = palette,
            onDismiss = { expanded = false },
            backdrop = LocalVitroBackdrop.current ?: LocalSettingsModalBackdrop.current,
            width = popoverWidth,
            anchorCornerDp = 16.dp,
            anchorContent = anchorPillContent,
            tintOverride = Color.Unspecified,
            onOrbVisibilityChanged = { anchorVisibility = it },
        )
    } else {
        InWindowVitroModal(
            visible = expanded,
            onDismissRequest = { expanded = false },
            palette = palette,
            backdrop = LocalVitroBackdrop.current ?: LocalSettingsModalBackdrop.current,
            cornerRadius = 24.dp,
        ) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 16.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                options.forEachIndexed { idx, (optValue, optLabel) ->
                    if (idx > 0) {
                        SettingsRowDivider(palette, startIndent = 4.dp, endIndent = 4.dp)
                    }
                    val isSel = optValue == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                expanded = false
                                if (!isSel) onSelect(optValue)
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = optLabel,
                            color = if (isSel) accentPalette.accentText else palette.text,
                            fontSize = 14.5.sp,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSel) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = accentPalette.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 统一设置子页开关行（与设置主页冰蓝 `Ios27GlassToggle` 及手指按压高光 100% 同源）。
 */
@Composable
internal fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    palette: AppPalette,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    @Suppress("UNUSED_PARAMETER") rowShape: Shape = RectangleShape,
    enabled: Boolean = true,
    openCanvas: Boolean = false,
) {
    val haptics = LocalHapticFeedback.current
    val powerSave = LocalPowerSaveMode.current
    val accentPalette = rememberSettingsAccentPalette(palette)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fallbackPressBg by animateColorAsState(
        targetValue = if (pressed && powerSave && enabled) {
            if (palette.isLight) Color(0xFF131826).copy(alpha = 0.045f)
            else Color.White.copy(alpha = 0.065f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(120),
        label = "settingsToggleFallbackPress",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (subtitle.isNullOrBlank()) 54.dp else 64.dp)
            .background(fallbackPressBg)
            .padding(horizontal = if (openCanvas) 0.dp else 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                },
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = if (enabled) palette.text else palette.muted,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        }
        Ios27GlassToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = accentPalette,
            enabled = enabled,
        )
    }
}

/**
 * 统一设置子页动作/跳转行（支持右侧辅助值、图标/箭头与手指按压高光）。
 */
@Composable
internal fun SettingsActionRow(
    title: String,
    palette: AppPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    accentTitle: Boolean = false,
    showChevron: Boolean = true,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") rowShape: Shape = RectangleShape,
    openCanvas: Boolean = false,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val powerSave = LocalPowerSaveMode.current
    val accentPalette = rememberSettingsAccentPalette(palette)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fallbackPressBg by animateColorAsState(
        targetValue = if (pressed && powerSave && enabled) {
            if (palette.isLight) Color(0xFF131826).copy(alpha = 0.045f)
            else Color.White.copy(alpha = 0.065f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(120),
        label = "settingsActionFallbackPress",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (subtitle.isNullOrBlank()) 54.dp else 64.dp)
            .background(fallbackPressBg)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = if (openCanvas) 0.dp else 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leadingContent != null) {
            leadingContent()
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = when {
                    !enabled -> palette.muted
                    accentTitle -> accentPalette.accentText
                    else -> palette.text
                },
                fontSize = 15.sp,
                fontWeight = if (accentTitle) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Text(
                text = value,
                color = palette.muted,
                fontSize = 13.5.sp,
                style = TabularNumStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.text.copy(alpha = 0.34f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * 参考图 3 同款全宽厚胶囊滑块行：
 * - 上行左标题 + 右等宽数值；
 * - 下行 28dp 高全宽圆润冰蓝胶囊滑轨 + 内嵌圆点指示器，支持点按直达与跟手顺滑拖动。
 */
@Composable
internal fun SettingsPillSliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    palette: AppPalette,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: () -> Unit = {},
    subtitle: String? = null,
    sliderContentDescription: String = title,
    openCanvas: Boolean = false,
) {
    val accent = settingsAccentColor(palette)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (openCanvas) 0.dp else 16.dp,
                vertical = if (openCanvas) 10.dp else 13.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = palette.muted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = valueLabel,
                color = palette.muted,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                style = TabularNumStyle,
                maxLines = 1,
            )
        }

        Ios27PrecisionSlider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            palette = palette,
            accentColor = accent,
            continuousWhileDragging = true,
            compactTrackPadding = true,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = sliderContentDescription
                    stateDescription = valueLabel
                },
        )
    }
}

internal val TelegramEaseOutQuint = CubicBezierEasing(0.23f, 1.0f, 0.32f, 1.0f)

@Composable
internal fun CircularColorSwatchItem(
    label: String,
    swatchColor: Color,
    selected: Boolean,
    palette: AppPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    circleSize: Dp = 36.dp,
    minWidth: Dp = 44.dp,
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
        label = "circularSwatchScale",
    )
    val checkTint = if (swatchColor.luminance() > 0.62f) Color(0xFF1F2937) else Color.White
    val ringPadding = 2.5.dp
    Column(
        modifier = modifier
            .defaultMinSize(minWidth = minWidth, minHeight = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .glassPressable(
                onClick = onClick,
                shape = RoundedCornerShape(12.dp),
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = !palette.isLight,
            )
            .padding(vertical = 4.dp, horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(circleSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .then(
                    if (selected) Modifier.border(width = 2.dp, color = palette.primary, shape = CircleShape)
                    else Modifier,
                )
                .padding(ringPadding)
                .clip(CircleShape)
                .background(swatchColor),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = label,
                    tint = checkTint,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
        Text(
            text = label,
            color = if (selected) palette.accentText else palette.muted,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
internal fun SyncFeedbackStatusPill(
    message: String,
    palette: AppPalette,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .ios27LiftedInnerPillSurface(
                shape = RoundedCornerShape(14.dp),
                palette = palette,
                lifted = true,
                shadowScale = 0.7f,
            )
            .clickable(onClick = onDismiss)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = palette.accentText,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = message,
            color = palette.text,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "关闭提示",
            tint = palette.muted,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
internal fun InsetGlassTextFieldRow(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    palette: AppPalette,
    enabled: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(64.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            visualTransformation = visualTransformation,
            textStyle = TextStyle(
                color = if (enabled) palette.text else palette.muted,
                fontSize = 15.sp,
            ),
            cursorBrush = SolidColor(settingsAccentColor(palette)),
            modifier = Modifier.weight(1f),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = palette.muted.copy(alpha = 0.68f),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(6.dp))
            trailingContent()
        }
    }
}

@Composable
internal fun Ios27GlassCapsuleButton(
    text: String,
    palette: AppPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    prominent: Boolean = false,
    compact: Boolean = false,
    isLoading: Boolean = false,
) {
    val capsuleShape = CircleShape
    val style = LocalReadingStyle.current
    val tintOverride = when {
        prominent -> palette.primary.copy(alpha = if (palette.isLight) 0.15f else 0.28f)
        else -> Color.Unspecified
    }
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 42.dp else 46.dp)
            .glassPressable(
                onClick = onClick,
                shape = capsuleShape,
                tier = GlassPressTier.CapsuleItem,
                enabled = enabled && !isLoading,
                isDarkSurface = !palette.isLight,
            )
            .ios27LiftedInnerPillSurface(
                shape = capsuleShape,
                palette = palette,
                style = style,
                lifted = true,
                shadowScale = if (enabled) 0.85f else 0.35f,
                tintOverride = if (enabled || !prominent) tintOverride else tintOverride.copy(alpha = 0.08f),
            )
            .padding(
                horizontal = if (compact) 14.dp else 16.dp,
                vertical = if (compact) 6.dp else 10.dp,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = palette.accentText,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) palette.accentText else palette.muted,
                modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = when {
                !enabled -> palette.muted
                prominent -> palette.accentText
                else -> palette.text
            },
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun StorageMetricRow(
    label: String,
    value: String,
    palette: AppPalette,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = palette.muted,
            fontSize = 13.5.sp,
        )
        Text(
            text = value,
            color = palette.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            style = TabularNumStyle,
        )
    }
}
