package com.squartor.reader.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.theme.LocalSquartorUiFontFamily
import com.squartor.reader.ui.theme.SquartorZLayer

@Immutable
data class LiquidGlassInlineBubbleAction(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val onClick: () -> Unit,
)

/**
 * Exact horizontal scroll-edge fade mask captured from the parent tag strip at tap time,
 * replayed 1:1 via `BlendMode.DstOut` on the returning `anchorContent` tag pill so right/left
 * edge-faded tags (e.g. `常识改变`) never snap their fade gradient back in on dismiss handoff.
 */
@Immutable
data class TagStripEdgeMask(
    val stripLeftInRoot: Float,
    val stripRightInRoot: Float,
    val leftFadeWidthPx: Float,
    val rightFadeWidthPx: Float,
)

/**
 * Inline action card powered 100% by the official [VitroGlassMorphingPanel]
 * (identical Glasmio `Grow` + `openGlowDriver` + `hasBorderlessAnchor` + `VitroPopoverAnchorContentOverlay`
 * engine as `SettingsPickerRow` / `VitroGlassPopoverMenu` in Settings):
 * - Uses an opaque solid porcelain card surface (`#FFFFFF` Light / `#23252E` Dark via the AGSL
 *   popover shader's solid-interior fast path) so underlying colorful detail CTA buttons never
 *   compete with `# tag` / `屏蔽` / `复制` legibility while keeping Settings' exact morph physics;
 * - Retains Scheme A compact adaptive width (`156..224dp`, `wrapContentWidth = true`) with `# tag`
 *   header above equal side-by-side action buttons (`屏蔽 / 取消屏蔽` | `复制`);
 * - Replays [anchorEdgeMask] bit-for-bit on the returning borderless tag pill `anchorContent` so
 *   edge-faded chips land with zero material snap and zero edge-mask pop.
 */
@Composable
fun LiquidGlassInlineActionBubble(
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    actions: List<LiquidGlassInlineBubbleAction>,
    palette: AppPalette,
    title: String = "",
    badgeText: String? = null,
    badgeColor: Color = Color.Unspecified,
    anchorTintOverride: Color = Color.Unspecified,
    anchorChipTextColor: Color = Color.Unspecified,
    anchorChipTextShadow: Shadow? = null,
    anchorChipIsBlocked: Boolean = false,
    anchorEdgeMask: TagStripEdgeMask? = null,
    @Suppress("UNUSED_PARAMETER") style: ReadingStyle = LocalReadingStyle.current,
    backdrop: GlassSceneBackdrop? = LocalVitroBackdrop.current,
    isDarkSurface: Boolean = !palette.isLight,
    onPresentingChanged: (Boolean) -> Unit = {},
    onAnchorVisibilityChanged: (Float) -> Unit = {},
    onDismiss: () -> Unit,
    @Suppress("UNUSED_PARAMETER") zIndex: Float = SquartorZLayer.Popover,
) {
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnPresentingChanged by rememberUpdatedState(onPresentingChanged)
    val latestOnAnchorVisibilityChanged by rememberUpdatedState(onAnchorVisibilityChanged)

    var panelPresenting by remember { mutableStateOf(false) }
    val retainedAnchorRef = remember { arrayOfNulls<Rect>(1) }
    val retainedActionsRef = remember { arrayOf<List<LiquidGlassInlineBubbleAction>>(emptyList()) }
    val retainedTitleRef = remember { arrayOf("") }
    val retainedBadgeTextRef = remember { arrayOfNulls<String>(1) }
    val retainedBadgeColorRef = remember { arrayOf(Color.Unspecified) }
    val retainedAnchorTextColorRef = remember { arrayOf(Color.Unspecified) }
    val retainedAnchorTextShadowRef = remember { arrayOfNulls<Shadow>(1) }
    val retainedEdgeMaskRef = remember { arrayOfNulls<TagStripEdgeMask>(1) }

    if (anchorBoundsInRoot != null && !anchorBoundsInRoot.isEmpty) {
        retainedAnchorRef[0] = anchorBoundsInRoot
    }
    if (visible && actions.isNotEmpty()) {
        retainedActionsRef[0] = actions
        retainedTitleRef[0] = title
        retainedBadgeTextRef[0] = badgeText
        retainedBadgeColorRef[0] = badgeColor
        retainedAnchorTextColorRef[0] = anchorChipTextColor
        retainedAnchorTextShadowRef[0] = anchorChipTextShadow
        retainedEdgeMaskRef[0] = anchorEdgeMask
    } else if (!visible && !panelPresenting) {
        retainedEdgeMaskRef[0] = null
    }

    val activeAnchorInRoot = anchorBoundsInRoot?.takeIf { !it.isEmpty } ?: retainedAnchorRef[0]
    val activeActions = if (visible && actions.isNotEmpty()) actions else retainedActionsRef[0]
    val activeTitle = if (visible && title.isNotBlank()) title else retainedTitleRef[0]
    val activeBadgeText = if (visible) badgeText else retainedBadgeTextRef[0]
    val activeBadgeColor = if (visible) badgeColor else retainedBadgeColorRef[0]
    val activeAnchorTextColor = if (visible && anchorChipTextColor.isSpecified) {
        anchorChipTextColor
    } else if (retainedAnchorTextColorRef[0].isSpecified) {
        retainedAnchorTextColorRef[0]
    } else {
        palette.text
    }
    val activeAnchorTextShadow = if (visible) anchorChipTextShadow else retainedAnchorTextShadowRef[0]
    val activeAnchorBlocked = anchorChipIsBlocked
    val activeEdgeMask = if (visible) anchorEdgeMask else retainedEdgeMaskRef[0]
    val targetOpen = visible && activeAnchorInRoot != null && activeActions.isNotEmpty()

    val solidCardSurface = remember(isDarkSurface) {
        if (isDarkSurface) {
            Color(0xFF23252E)
        } else {
            Color(0xFFFFFFFF)
        }
    }
    val resolvedAnchorPillBg = if (anchorTintOverride.isSpecified) {
        anchorTintOverride
    } else {
        Color.White.copy(alpha = if (isDarkSurface) 0.10f else 0.17f)
    }
    val dividerColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.11f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }

    VitroGlassMorphingPanel(
        visible = targetOpen,
        anchorBoundsInRoot = activeAnchorInRoot,
        palette = palette,
        onDismiss = { latestOnDismiss() },
        backdrop = backdrop,
        width = 224.dp,
        horizontalMarginDp = 16.dp,
        anchorCornerDp = 12.dp,
        panelCornerDp = 18.dp,
        opening = LiquidGlassPopupOpening.Grow,
        anchorContent = {
            val edgeMask = activeEdgeMask
            val anchorRect = activeAnchorInRoot
            val hasEdgeFade = edgeMask != null && anchorRect != null && (
                edgeMask.leftFadeWidthPx > 0.5f ||
                    edgeMask.rightFadeWidthPx > 0.5f ||
                    edgeMask.stripLeftInRoot > anchorRect.left + 0.5f ||
                    edgeMask.stripRightInRoot < anchorRect.right - 0.5f
                )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .height(24.dp)
                    .then(
                        if (hasEdgeFade) {
                            Modifier
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    val chipLeft = anchorRect.left
                                    val w = size.width
                                    val h = size.height
                                    val stripRelLeft = edgeMask.stripLeftInRoot - chipLeft
                                    val stripRelRight = edgeMask.stripRightInRoot - chipLeft
                                    if (stripRelLeft > 0f) {
                                        drawRect(
                                            color = Color.Black,
                                            topLeft = Offset.Zero,
                                            size = Size(stripRelLeft.coerceAtMost(w), h),
                                            blendMode = BlendMode.DstOut,
                                        )
                                    }
                                    if (stripRelRight < w) {
                                        val clipStart = stripRelRight.coerceAtLeast(0f)
                                        drawRect(
                                            color = Color.Black,
                                            topLeft = Offset(clipStart, 0f),
                                            size = Size((w - clipStart).coerceAtLeast(0f), h),
                                            blendMode = BlendMode.DstOut,
                                        )
                                    }
                                    val leftFadeEnd = stripRelLeft + edgeMask.leftFadeWidthPx
                                    if (edgeMask.leftFadeWidthPx > 0.5f && leftFadeEnd > 0f && stripRelLeft < w) {
                                        val drawStart = stripRelLeft.coerceAtLeast(0f)
                                        drawRect(
                                            brush = Brush.horizontalGradient(
                                                colors = listOf(Color.Black, Color.Transparent),
                                                startX = stripRelLeft,
                                                endX = leftFadeEnd,
                                            ),
                                            topLeft = Offset(drawStart, 0f),
                                            size = Size((leftFadeEnd - drawStart).coerceAtLeast(0f), h),
                                            blendMode = BlendMode.DstOut,
                                        )
                                    }
                                    val rightFadeStart = stripRelRight - edgeMask.rightFadeWidthPx
                                    if (edgeMask.rightFadeWidthPx > 0.5f && rightFadeStart < w && stripRelRight > 0f) {
                                        val drawStart = rightFadeStart.coerceAtLeast(0f)
                                        val drawEnd = stripRelRight.coerceAtMost(w)
                                        drawRect(
                                            brush = Brush.horizontalGradient(
                                                colors = listOf(Color.Transparent, Color.Black),
                                                startX = rightFadeStart,
                                                endX = stripRelRight,
                                            ),
                                            topLeft = Offset(drawStart, 0f),
                                            size = Size((drawEnd - drawStart).coerceAtLeast(0f), h),
                                            blendMode = BlendMode.DstOut,
                                        )
                                    }
                                }
                        } else {
                            Modifier
                        },
                    )
                    .clip(CircleShape)
                    .background(resolvedAnchorPillBg, CircleShape)
                    .padding(horizontal = 10.dp),
            ) {
                if (activeAnchorBlocked) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF453A)),
                    )
                }
                Text(
                    text = activeTitle,
                    style = TextStyle(
                        fontFamily = LocalSquartorUiFontFamily.current,
                        color = if (activeAnchorBlocked) activeAnchorTextColor.copy(alpha = 0.56f) else activeAnchorTextColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        textDecoration = if (activeAnchorBlocked) TextDecoration.LineThrough else null,
                        shadow = activeAnchorTextShadow,
                    ),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        },
        tintOverride = solidCardSurface,
        anchorTintOverride = resolvedAnchorPillBg,
        scrimAlpha = 0f,
        wrapContentWidth = true,
        thickBlurScale = 0f,
        onPresentingChanged = { presenting ->
            panelPresenting = presenting
            latestOnPresentingChanged(presenting)
        },
        onOrbVisibilityChanged = { vis ->
            latestOnAnchorVisibilityChanged(vis)
        },
    ) {
        Column(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .widthIn(min = 156.dp, max = 224.dp),
        ) {
            if (activeTitle.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = "#",
                        color = palette.text.copy(alpha = 0.45f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = activeTitle,
                        color = palette.text,
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val bText = activeBadgeText
                    if (!bText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        val bTint = if (activeBadgeColor.isSpecified) {
                            activeBadgeColor
                        } else {
                            Color(0xFFFF453A)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(bTint.copy(alpha = if (isDarkSurface) 0.22f else 0.13f))
                                .padding(horizontal = 6.dp, vertical = 1.5.dp),
                        ) {
                            Text(
                                text = bText,
                                color = bTint,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .drawBehind { drawRect(dividerColor) },
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(39.dp),
            ) {
                activeActions.forEachIndexed { idx, action ->
                    if (idx > 0) {
                        Box(
                            modifier = Modifier
                                .width(0.5.dp)
                                .fillMaxHeight()
                                .drawBehind { drawRect(dividerColor) },
                        )
                    }
                    val isFirst = idx == 0
                    val isLast = idx == activeActions.lastIndex
                    val hasHeader = activeTitle.isNotBlank()
                    val cellShape = RoundedCornerShape(
                        topStart = if (!hasHeader && isFirst) 18.dp else 0.dp,
                        topEnd = if (!hasHeader && isLast) 18.dp else 0.dp,
                        bottomStart = if (isFirst) 18.dp else 0.dp,
                        bottomEnd = if (isLast) 18.dp else 0.dp,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .glassPressable(
                                onClick = {
                                    action.onClick()
                                    latestOnDismiss()
                                },
                                shape = cellShape,
                                tier = GlassPressTier.Row,
                                scaleOnPress = false,
                                enabled = targetOpen,
                                isDarkSurface = isDarkSurface,
                            )
                            .padding(horizontal = 12.dp),
                    ) {
                        Icon(
                            imageVector = action.icon,
                            contentDescription = null,
                            tint = action.tint,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = action.label,
                            color = action.tint,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}
