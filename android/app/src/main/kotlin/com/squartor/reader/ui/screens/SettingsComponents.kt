package com.squartor.reader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.LiquidGlassSheet
import com.squartor.reader.ui.glass.LiquidGlassSlider
import com.squartor.reader.ui.glass.LiquidGlassToggle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.scrollEdgeVeil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.ui.theme.SquartorRadius
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorTypography.tabularNumbers
import com.squartor.reader.ui.theme.SquartorZLayer

/**
 * Shared press feedback for L0/L1 solid settings rows, orbs, and capsule buttons:
 * fast tactile depression (`55ms` down + spring rebound) + full-bleed foreground highlight
 * clipped to [clipShape] + zero Material ripple.
 */
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.settingsSolidRowPressFeedback(
    enabled: Boolean,
    palette: AppPalette,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
    scaleOnPress: Boolean = true,
    tintOnPress: Boolean = true,
    hapticType: HapticFeedbackType? = HapticFeedbackType.TextHandleMove,
    pressedScale: Float = SquartorMotion.SolidRowPressScale,
    tintColor: Color? = null,
    clipShape: Shape? = null,
): Modifier = composed {
    val haptics = LocalHapticFeedback.current
    val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by resolvedInteraction.collectIsPressedAsState()
    val scaleAnim = remember { Animatable(1f) }
    val tintAlphaAnim = remember { Animatable(0f) }
    val pressStartUptimeMs = remember { longArrayOf(0L) }
    val activeTintColor = tintColor ?: if (palette.isLight) {
        Color.Black.copy(alpha = 0.06f)
    } else {
        Color.White.copy(alpha = 0.10f)
    }

    LaunchedEffect(pressed, enabled, scaleOnPress, tintOnPress, pressedScale) {
        if (pressed && enabled) {
            pressStartUptimeMs[0] = android.os.SystemClock.uptimeMillis()
            launch {
                if (scaleOnPress) {
                    scaleAnim.animateTo(
                        targetValue = pressedScale,
                        animationSpec = tween(durationMillis = 55),
                    )
                } else {
                    scaleAnim.snapTo(1f)
                }
            }
            launch {
                if (tintOnPress) {
                    tintAlphaAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 40),
                    )
                } else {
                    tintAlphaAnim.snapTo(0f)
                }
            }
        } else {
            val elapsed = android.os.SystemClock.uptimeMillis() - pressStartUptimeMs[0]
            if (pressStartUptimeMs[0] > 0L && elapsed in 0L..75L) {
                delay(75L - elapsed)
            }
            pressStartUptimeMs[0] = 0L
            launch {
                scaleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = SquartorMotion.SegmentedSwitch,
                )
            }
            launch {
                tintAlphaAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 150),
                )
            }
        }
    }

    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            enabled = enabled,
            interactionSource = resolvedInteraction,
            indication = null,
            onClick = {
                if (hapticType != null) {
                    haptics.performHapticFeedback(hapticType)
                }
                onClick()
            },
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            },
        )
    } else {
        Modifier.clickable(
            enabled = enabled,
            interactionSource = resolvedInteraction,
            indication = null,
        ) {
            if (hapticType != null) {
                haptics.performHapticFeedback(hapticType)
            }
            onClick()
        }
    }

    this
        .then(clickModifier)
        .graphicsLayer {
            val s = if (scaleOnPress && enabled) scaleAnim.value else 1f
            scaleX = s
            scaleY = s
        }
        .drawWithContent {
            drawContent()
            val alphaMul = if (tintOnPress && enabled) tintAlphaAnim.value.coerceIn(0f, 1f) else 0f
            if (alphaMul > 0.004f) {
                val drawTint = activeTintColor.copy(alpha = activeTintColor.alpha * alphaMul)
                if (clipShape != null) {
                    drawOutline(
                        outline = clipShape.createOutline(size, layoutDirection, this),
                        color = drawTint,
                    )
                } else {
                    drawRect(drawTint)
                }
            }
        }
}

@Composable
internal fun SettingsSheetHeaderBar(
    title: String,
    palette: AppPalette,
    onDismiss: () -> Unit,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val orbFill = if (palette.isLight) Color.Black.copy(alpha = 0.06f) else SquartorSurfaces.InsetOrbDark
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SquartorDimensions.SheetTopBarHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(SquartorDimensions.SheetActionOrbSize)
                .settingsSolidRowPressFeedback(
                    enabled = true,
                    palette = palette,
                    onClick = onDismiss,
                    pressedScale = 0.90f,
                    tintOnPress = true,
                    tintColor = if (palette.isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f),
                    clipShape = CircleShape,
                )
                .clip(CircleShape)
                .background(orbFill),
        ) {
            Icon(
                imageVector = SquartorIcons.Close,
                contentDescription = "关闭",
                tint = palette.text,
                modifier = Modifier.size(SquartorIconSizes.Inline),
            )
        }
        Text(
            text = title,
            color = palette.text,
            style = SquartorTypography.SheetTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = SquartorSpacing.Xs),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier.defaultMinSize(minWidth = SquartorDimensions.SheetActionOrbSize),
        ) {
            if (trailingContent != null) {
                trailingContent()
            } else {
                Spacer(modifier = Modifier.size(SquartorDimensions.SheetActionOrbSize))
            }
        }
    }
}

/**
 * Reusable Liquid Glass confirmation sheet for destructive or irreversible settings actions.
 */
@Composable
internal fun SettingsConfirmActionSheet(
    visible: Boolean,
    title: String,
    message: String,
    confirmText: String,
    palette: AppPalette,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    detailNote: String? = null,
    cancelText: String = "取消",
    destructive: Boolean = true,
    backdrop: com.squartor.reader.ui.glass.GlassSceneBackdrop? = null,
) {
    val resolvedBackdrop = backdrop ?: LocalSettingsModalBackdrop.current ?: LocalVitroBackdrop.current
    val insetShape = RoundedCornerShape(SquartorRadius.InsetGroup)

    LiquidGlassSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = resolvedBackdrop,
        zIndex = SquartorZLayer.RootModal,
        horizontalPadding = SquartorSpacing.ScreenHorizontal,
        verticalPadding = SquartorSpacing.Md,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm)) {
            Text(
                text = title,
                color = palette.text,
                style = SquartorTypography.SheetTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(insetShape)
                    .background(SquartorSurfaces.insetCard(palette.isLight), insetShape)
                    .padding(SquartorSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(SquartorSpacing.Xs),
            ) {
                Text(
                    text = message,
                    color = palette.text,
                    style = SquartorTypography.Body,
                )
                if (!detailNote.isNullOrBlank()) {
                    Text(
                        text = detailNote,
                        color = palette.muted,
                        style = SquartorTypography.Caption,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
            ) {
                Ios27GlassCapsuleButton(
                    text = cancelText,
                    palette = palette,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                Ios27GlassCapsuleButton(
                    text = confirmText,
                    palette = palette,
                    prominent = !destructive,
                    destructive = destructive,
                    hapticType = if (destructive) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Canonical settings picker row:
 * - Short lists (`<= 7`) open an anchored `VitroGlassPopoverMenu` (with `unclippedBoundsInRoot()` & `anchorContent`);
 * - Long lists (`> 7`) open a `LiquidGlassSheet` with a 0-border solid L1-Inset list card.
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
    popoverWidth: Dp = 204.dp,
    useScrollableModalThreshold: Int = 7,
    openCanvas: Boolean = false,
    optionIconProvider: ((T) -> ImageVector?)? = null,
    optionSwatchProvider: ((T) -> Color?)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val selectedLabel = valueOverride
        ?: options.firstOrNull { it.first == selected }?.second
        ?: ""
    var expanded by remember { mutableStateOf(false) }
    var anchorBounds by remember { mutableStateOf<Rect?>(null) }
    val anchorCoordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var anchorVisibility by remember { mutableFloatStateOf(1f) }
    val resolvedBackdrop = LocalSettingsModalBackdrop.current ?: LocalVitroBackdrop.current

    val anchorPillContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(
                start = SquartorSpacing.Xs,
                end = if (openCanvas) 0.dp else SquartorSpacing.Xs,
                top = SquartorSpacing.Xxs,
                bottom = SquartorSpacing.Xxs,
            ),
        ) {
            if (leadingSwatchColor != null) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(leadingSwatchColor, CircleShape),
                )
            }
            Text(
                text = selectedLabel,
                color = settingsSecondaryTextColor(palette),
                style = SquartorTypography.Subhead.tabularNumbers().copy(fontWeight = FontWeight.Normal),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = SquartorIcons.UnfoldMore,
                contentDescription = "选择$title",
                tint = settingsChevronTint(palette),
                modifier = Modifier.size(SquartorIconSizes.Menu),
            )
        }
    }

    // Keep anchor bounds capture OUTSIDE press scale transforms (motion-and-back.md rule #1).
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) SquartorMotion.SolidRowPressScale else 1f,
        animationSpec = SquartorMotion.SegmentedSwitch,
        label = "settingsPickerPressScale",
    )
    val pressTint by animateColorAsState(
        targetValue = when {
            !pressed -> Color.Transparent
            palette.isLight -> Color.Black.copy(alpha = 0.04f)
            else -> Color.White.copy(alpha = 0.06f)
        },
        animationSpec = tween(durationMillis = 120),
        label = "settingsPickerPressTint",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (subtitle.isNullOrBlank()) SquartorDimensions.RowStandard else 64.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                anchorCoordsHolder[0]?.takeIf { it.isAttached }?.let { liveCoords ->
                    val liveRect = liveCoords.unclippedBoundsInRoot()
                    if (liveRect != Rect.Zero) {
                        anchorBounds = liveRect
                    }
                }
                expanded = true
            }
            .drawBehind {
                if (pressTint.alpha > 0.001f) drawRect(pressTint)
            }
            .padding(
                start = if (openCanvas) 0.dp else SquartorSpacing.Md,
                end = if (openCanvas) 0.dp else SquartorSpacing.Xs,
                top = 7.dp,
                bottom = 7.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Xs),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                },
            verticalArrangement = Arrangement.spacedBy(2.dp),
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
                    color = settingsSecondaryTextColor(palette),
                    style = SquartorTypography.Caption,
                )
            }
        }
        Box(
            modifier = Modifier
                .onGloballyPositioned { coords ->
                    anchorCoordsHolder[0] = coords
                    if (expanded || anchorVisibility < 0.999f || anchorBounds == null) {
                        anchorBounds = coords.unclippedBoundsInRoot()
                    }
                }
                .graphicsLayer {
                    alpha = if (options.size <= useScrollableModalThreshold) anchorVisibility else 1f
                    scaleX = pressScale
                    scaleY = pressScale
                },
        ) {
            anchorPillContent()
        }
    }

    if (options.size <= useScrollableModalThreshold) {
        val menuItems = remember(options, selected, palette, optionIconProvider, optionSwatchProvider) {
            options.map { (optValue, optLabel) ->
                VitroGlassPopoverItem(
                    label = optLabel,
                    icon = optionIconProvider?.invoke(optValue),
                    leadingSwatchColor = optionSwatchProvider?.invoke(optValue) ?: Color.Unspecified,
                    selected = optValue == selected,
                    tint = if (optValue == selected) palette.accentText else Color.Unspecified,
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
            backdrop = resolvedBackdrop,
            width = popoverWidth,
            anchorCornerDp = 16.dp,
            anchorContent = anchorPillContent,
            tintOverride = Color.Unspecified,
            onOrbVisibilityChanged = { anchorVisibility = it },
            liveAnchorBoundsProvider = {
                anchorCoordsHolder[0]
                    ?.takeIf { it.isAttached }
                    ?.unclippedBoundsInRoot()
                    ?.takeIf { it != Rect.Zero }
            },
        )
    } else {
        val insetShape = RoundedCornerShape(SquartorRadius.InsetGroup)
        LiquidGlassSheet(
            visible = expanded,
            onDismissRequest = { expanded = false },
            palette = palette,
            backdrop = resolvedBackdrop,
            zIndex = SquartorZLayer.RootModal,
            horizontalPadding = SquartorSpacing.ScreenHorizontal,
            verticalPadding = SquartorSpacing.Md,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm)) {
                SettingsSheetHeaderBar(
                    title = title,
                    palette = palette,
                    onDismiss = { expanded = false },
                )
                val pickerScrollState = rememberScrollState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .clip(insetShape)
                        .background(SquartorSurfaces.insetCard(palette.isLight), insetShape),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .scrollEdgeVeil(
                                spec = ScrollEdgeTokens.Footnote,
                                enableTop = pickerScrollState.canScrollBackward,
                                enableBottom = pickerScrollState.canScrollForward,
                            )
                            .verticalScroll(pickerScrollState),
                    ) {
                        options.forEachIndexed { idx, (optValue, optLabel) ->
                            if (idx > 0) {
                                SettingsRowDivider(
                                    palette = palette,
                                    startIndent = if (optionIconProvider != null) 44.dp else SquartorSpacing.Md,
                                    endIndent = SquartorSpacing.Md,
                                )
                            }
                            val isSel = optValue == selected
                            val optIcon = optionIconProvider?.invoke(optValue)
                            val optSwatch = optionSwatchProvider?.invoke(optValue)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = SquartorDimensions.RowCompact)
                                    .settingsSolidRowPressFeedback(
                                        enabled = true,
                                        palette = palette,
                                        onClick = {
                                            expanded = false
                                            if (!isSel) onSelect(optValue)
                                        },
                                    )
                                    .padding(horizontal = SquartorSpacing.Md, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                if (optIcon != null) {
                                    Icon(
                                        imageVector = optIcon,
                                        contentDescription = null,
                                        tint = if (isSel) palette.accentText else palette.text.copy(alpha = 0.72f),
                                        modifier = Modifier.size(SquartorIconSizes.Menu),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                } else if (optSwatch != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(optSwatch, CircleShape),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                }
                                Text(
                                    text = optLabel,
                                    color = if (isSel) palette.accentText else palette.text,
                                    style = SquartorTypography.Body.copy(
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (isSel) {
                                    Spacer(modifier = Modifier.width(SquartorSpacing.Xs))
                                    Icon(
                                        imageVector = SquartorIcons.Check,
                                        contentDescription = null,
                                        tint = palette.primary,
                                        modifier = Modifier.size(SquartorIconSizes.Menu),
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

@Composable
internal fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    palette: AppPalette,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    openCanvas: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (subtitle.isNullOrBlank()) SquartorDimensions.RowStandard else 64.dp)
            .padding(
                horizontal = if (openCanvas) 0.dp else SquartorSpacing.Md,
                vertical = 9.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(SquartorSpacing.Xs))
                .settingsSolidRowPressFeedback(
                    enabled = enabled,
                    palette = palette,
                    tintOnPress = false,
                    onClick = { onCheckedChange(!checked) },
                ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = if (enabled) palette.text else palette.muted,
                style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = settingsSecondaryTextColor(palette),
                    style = SquartorTypography.Caption,
                )
            }
        }
        LiquidGlassToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = palette,
            enabled = enabled,
        )
    }
}

@Composable
internal fun SettingsActionRow(
    title: String,
    palette: AppPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    accentTitle: Boolean = false,
    destructive: Boolean = false,
    showChevron: Boolean = true,
    enabled: Boolean = true,
    openCanvas: Boolean = false,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    val titleColor = when {
        !enabled -> palette.muted
        destructive -> SquartorSurfaces.danger(palette.isLight)
        accentTitle -> palette.accentText
        else -> palette.text
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (subtitle.isNullOrBlank()) SquartorDimensions.RowStandard else 64.dp)
            .settingsSolidRowPressFeedback(
                enabled = enabled,
                palette = palette,
                scaleOnPress = openCanvas,
                tintOnPress = true,
                onClick = onClick,
            )
            .padding(
                horizontal = if (openCanvas) 0.dp else SquartorSpacing.Md,
                vertical = 11.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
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
                color = titleColor,
                style = SquartorTypography.Body.copy(
                    fontWeight = if (accentTitle || destructive) FontWeight.SemiBold else FontWeight.Medium,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = settingsSecondaryTextColor(palette),
                    style = SquartorTypography.Caption,
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Text(
                text = value,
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
                tint = if (destructive && enabled) {
                    SquartorSurfaces.danger(palette.isLight).copy(alpha = 0.56f)
                } else {
                    settingsChevronTint(palette)
                },
                modifier = Modifier.size(SquartorIconSizes.Menu),
            )
        }
    }
}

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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (openCanvas) 0.dp else SquartorSpacing.Md,
                vertical = if (openCanvas) 10.dp else 13.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(SquartorSpacing.Xs),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    color = palette.text,
                    style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = " · $valueLabel",
                    color = settingsSecondaryTextColor(palette),
                    style = SquartorTypography.Body.tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = settingsSecondaryTextColor(palette),
                    style = SquartorTypography.Caption,
                )
            }
        }

        LiquidGlassSlider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            palette = palette,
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
    minWidth: Dp = SquartorDimensions.MinTouchTarget,
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 1f,
        animationSpec = SquartorMotion.SegmentedSwitch,
        label = "circularSwatchScale",
    )
    val checkTint = if (swatchColor.luminance() > 0.62f) Color(0xFF1F2937) else Color.White
    val ringPadding = 2.5.dp
    Column(
        modifier = modifier
            .defaultMinSize(minWidth = minWidth, minHeight = 52.dp)
            .clip(RoundedCornerShape(SquartorSpacing.Sm))
            .settingsSolidRowPressFeedback(
                enabled = true,
                palette = palette,
                onClick = onClick,
            )
            .padding(vertical = SquartorSpacing.Xxs, horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SquartorSpacing.Xxs),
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
                    imageVector = SquartorIcons.Check,
                    contentDescription = label,
                    tint = checkTint,
                    modifier = Modifier.size(SquartorIconSizes.Inline),
                )
            }
        }
        Text(
            text = label,
            color = if (selected) palette.accentText else palette.muted,
            style = SquartorTypography.MicroBadge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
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
    val shape = RoundedCornerShape(SquartorRadius.Card)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .settingsPorcelainCardShadow(palette = palette, cornerRadius = SquartorRadius.Card)
            .clip(shape)
            .background(settingsTonalSurfaceColor(palette), shape)
            .settingsSolidRowPressFeedback(
                enabled = true,
                palette = palette,
                scaleOnPress = false,
                tintOnPress = true,
                onClick = onDismiss,
            )
            .padding(horizontal = SquartorSpacing.Sm, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Xs),
    ) {
        Icon(
            imageVector = SquartorIcons.CheckCircle,
            contentDescription = null,
            tint = SquartorSurfaces.success(palette.isLight),
            modifier = Modifier.size(SquartorIconSizes.Menu),
        )
        Text(
            text = message,
            color = palette.text,
            style = SquartorTypography.Caption.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = SquartorIcons.Close,
            contentDescription = "关闭提示",
            tint = palette.muted,
            modifier = Modifier.size(SquartorIconSizes.Inline),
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
    labelWidth: Dp = 64.dp,
) {
    val clearBg = if (palette.isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SquartorDimensions.RowCompact)
            .padding(vertical = SquartorSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = palette.text,
            style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(labelWidth),
        )
        Spacer(modifier = Modifier.width(SquartorSpacing.Xs))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            visualTransformation = visualTransformation,
            textStyle = SquartorTypography.Body.copy(
                color = if (enabled) palette.text else palette.muted,
            ),
            cursorBrush = SolidColor(palette.primary),
            modifier = Modifier.weight(1f),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = palette.muted.copy(alpha = 0.68f),
                            style = SquartorTypography.Body,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
        if (value.isNotEmpty() && enabled && trailingContent == null) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(SquartorSpacing.Lg)
                    .clip(CircleShape)
                    .background(clearBg)
                    .clickable { onValueChange("") },
            ) {
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = "清空$label",
                    tint = palette.muted,
                    modifier = Modifier.size(SquartorIconSizes.Inline),
                )
            }
        } else if (trailingContent != null) {
            Spacer(modifier = Modifier.width(6.dp))
            trailingContent()
        }
    }
}

/**
 * Canonical L1 solid primary / secondary / destructive capsule button (DESIGN.md §4.3).
 */
@Composable
internal fun Ios27GlassCapsuleButton(
    text: String,
    palette: AppPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    prominent: Boolean = false,
    destructive: Boolean = false,
    compact: Boolean = false,
    isLoading: Boolean = false,
    hapticType: HapticFeedbackType? = HapticFeedbackType.TextHandleMove,
) {
    val bgColor = when {
        destructive -> SquartorSurfaces.danger(palette.isLight)
        prominent -> palette.primary
        palette.isLight -> Color.Black.copy(alpha = 0.055f)
        else -> Color.White.copy(alpha = 0.09f)
    }
    val fgColor = when {
        destructive || prominent -> Color.White
        else -> palette.text
    }
    val effectiveEnabled = enabled && !isLoading
    val pressTintColor = when {
        destructive || prominent -> Color.Black.copy(alpha = 0.16f)
        palette.isLight -> Color.Black.copy(alpha = 0.08f)
        else -> Color.White.copy(alpha = 0.14f)
    }
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 40.dp else SquartorDimensions.PrimaryCtaHeight)
            .alpha(if (enabled || isLoading) 1f else SquartorSurfaces.DisabledAlpha)
            .settingsSolidRowPressFeedback(
                enabled = effectiveEnabled,
                palette = palette,
                onClick = onClick,
                pressedScale = 0.94f,
                tintOnPress = true,
                tintColor = pressTintColor,
                clipShape = CircleShape,
                hapticType = hapticType,
            )
            .clip(CircleShape)
            .background(bgColor, CircleShape)
            .padding(
                horizontal = if (compact) 14.dp else SquartorSpacing.Md,
                vertical = if (compact) 6.dp else 10.dp,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLoading) {
            LiquidGlassActivityIndicator(
                color = fgColor,
                modifier = Modifier.size(SquartorIconSizes.Inline),
            )
            Spacer(modifier = Modifier.width(SquartorSpacing.Xs))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(SquartorIconSizes.Inline),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = fgColor,
            style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.SemiBold),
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
            color = palette.text.copy(alpha = 0.88f),
            style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Medium),
        )
        Text(
            text = value,
            color = settingsSecondaryTextColor(palette),
            style = SquartorTypography.Subhead.tabularNumbers().copy(fontWeight = FontWeight.Normal),
        )
    }
}
