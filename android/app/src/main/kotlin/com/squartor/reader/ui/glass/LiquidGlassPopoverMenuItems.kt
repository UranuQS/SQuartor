package com.squartor.reader.ui.glass

import com.squartor.reader.ui.icons.SquartorIcons
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.GlassEffectState
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Popover 菜单选项数据契约。
 */
data class VitroGlassPopoverItem(
    val label: String,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    val icon: ImageVector? = null,
    val leadingThumbnail: ImageBitmap? = null,
    val leadingSwatchColor: Color = Color.Unspecified,
    val tint: Color = Color.Unspecified,
    val subItems: List<VitroGlassPopoverItem> = emptyList(),
    val closeParentOnClick: Boolean = false,
    val dismissOnClick: Boolean = true,
    val armedHighlight: Boolean = false,
    val reserveLabel: String? = null,
    val sectionBreakBefore: Boolean = false,
    val onClick: () -> Unit = {},
)

internal fun buildPopoverVisibleRows(
    items: List<VitroGlassPopoverItem>,
    expandedSubmenuIndex: Int?,
): List<PopoverRenderRow> {
    val exp = expandedSubmenuIndex?.let { items.getOrNull(it) }?.takeIf { it.subItems.isNotEmpty() }
    return if (exp != null) {
        buildList {
            add(
                PopoverRenderRow(
                    key = "back",
                    item = exp,
                    parentIndex = expandedSubmenuIndex,
                    isSubItem = false,
                ),
            )
            exp.subItems.forEachIndexed { subIdx, subItem ->
                add(
                    PopoverRenderRow(
                        key = "s_$subIdx",
                        item = subItem,
                        parentIndex = subIdx,
                        isSubItem = true,
                    ),
                )
            }
        }
    } else {
        items.mapIndexed { parentIdx, item ->
            PopoverRenderRow(
                key = "p_$parentIdx",
                item = item,
                parentIndex = parentIdx,
                isSubItem = false,
            )
        }
    }
}

internal fun resolvePopoverHoveredRow(
    overlayPos: Offset,
    inChildCard: Boolean,
    visibleRows: List<PopoverRenderRow>,
    parentRectRef: FloatArray,
    childRectRef: FloatArray,
    dragPullX: Float,
    dragPullY: Float,
    density: Density,
    rowLocalBounds: (String) -> Pair<Float, Float>?,
): Int? {
    if (visibleRows.isEmpty()) return null
    val activeLeft = if (inChildCard) childRectRef[0] else parentRectRef[0]
    val activeTop = if (inChildCard) childRectRef[1] else parentRectRef[1]
    val activeW = if (inChildCard) childRectRef[2] else parentRectRef[2]
    val activeH = if (inChildCard) childRectRef[3] else parentRectRef[3]
    val colX = overlayPos.x - (activeLeft + dragPullX)
    val colY = overlayPos.y - (activeTop + dragPullY)
    val edgeOutX = with(density) { 42.dp.toPx() }
    val edgeOutY = with(density) { 28.dp.toPx() }
    if (colX < -edgeOutX || colX > activeW + edgeOutX || colY < -edgeOutY || colY > activeH + edgeOutY) {
        return null
    }
    for (i in visibleRows.indices) {
        val bounds = rowLocalBounds(visibleRows[i].key) ?: continue
        val (top, rowH) = bounds
        if (colY >= top - 3f && colY <= top + rowH + 3f) {
            val row = visibleRows[i]
            return if (row.key == "back" || row.item.enabled) i else null
        }
    }
    if (colY in 0f..activeH) {
        val firstBounds = rowLocalBounds(visibleRows.first().key) ?: return null
        if (colY < firstBounds.first) {
            val firstRow = visibleRows.first()
            return if (firstRow.key == "back" || firstRow.item.enabled) 0 else null
        }
        val lastRow = visibleRows.last()
        return if (lastRow.key == "back" || lastRow.item.enabled) visibleRows.lastIndex else null
    }
    return null
}

internal fun Modifier.popoverMenuPointerInteraction(
    visible: Boolean,
    items: List<VitroGlassPopoverItem>,
    visibleRows: List<PopoverRenderRow>,
    expandedSubmenuIndex: Int?,
    density: Density,
    haptics: HapticFeedback,
    view: View,
    coroutineScope: CoroutineScope,
    parentRectRef: FloatArray,
    childRectRef: FloatArray,
    dragPullX: Animatable<Float, AnimationVector1D>,
    dragPullY: Animatable<Float, AnimationVector1D>,
    resolveHoveredRow: (Offset, Boolean) -> Int?,
    onPointerChanged: (Offset) -> Unit,
    onTouchingChanged: (Boolean) -> Unit,
    onHoveredIndexChanged: (Int?) -> Unit,
    onExpandedSubmenuIndexChanged: (Int?) -> Unit,
    onDismiss: () -> Unit,
): Modifier = if (visible && items.isNotEmpty()) {
    this.pointerInput(visible, items, expandedSubmenuIndex) {
        val touchSlopPx = with(density) { 8.dp.toPx() }
        val maxPullXPx = with(density) { 12.dp.toPx() }
        val maxPullYPx = with(density) { 12.dp.toPx() }
        val hitPadding = with(density) { 6.dp.toPx() }
        awaitEachGesture {
            val firstDownEvent = awaitPointerEvent(PointerEventPass.Main)
            val down = firstDownEvent.changes.firstOrNull { it.pressed } ?: return@awaitEachGesture
            val startPos = down.position
            val isChildOpen = expandedSubmenuIndex != null
            val cLeft = childRectRef[0]
            val cTop = childRectRef[1]
            val cRight = cLeft + childRectRef[2]
            val cBottom = cTop + childRectRef[3]
            val pLeft = parentRectRef[0]
            val pTop = parentRectRef[1]
            val pRight = pLeft + parentRectRef[2]
            val pBottom = pTop + parentRectRef[3]

            val insideChild = isChildOpen &&
                startPos.x >= cLeft - hitPadding &&
                startPos.x <= cRight + hitPadding &&
                startPos.y >= cTop - hitPadding &&
                startPos.y <= cBottom + hitPadding
            val insideParent = startPos.x >= pLeft - hitPadding &&
                startPos.x <= pRight + hitPadding &&
                startPos.y >= pTop - hitPadding &&
                startPos.y <= pBottom + hitPadding

            // Tapping the recessed parent card while child submenu is open collapses ONLY the child card!
            if (isChildOpen && !insideChild && insideParent) {
                down.consume()
                val pointerId = down.id
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == pointerId }
                    if (change == null) {
                        onExpandedSubmenuIndexChanged(null)
                        break
                    }
                    change.consume()
                    if (!change.pressed) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onExpandedSubmenuIndexChanged(null)
                        break
                    }
                }
                return@awaitEachGesture
            }

            val insideActiveCard = if (isChildOpen) insideChild else insideParent
            if (!insideActiveCard) {
                // Consume down immediately and start dismissing on touch-down (0ms iOS dismiss latency;
                // avoids waiting for finger-lift so rapid dismiss -> reopen feels instantaneous!).
                down.consume()
                onDismiss()
                return@awaitEachGesture
            }

            down.consume()
            val pointerId = down.id
            onPointerChanged(startPos)
            onTouchingChanged(true)
            var currentHover = resolveHoveredRow(startPos, isChildOpen)
            onHoveredIndexChanged(currentHover)
            var maxTravelPx = 0f

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val active = event.changes.firstOrNull { it.id == pointerId }
                    ?: event.changes.firstOrNull()
                    ?: break

                if (!active.pressed) {
                    active.consume()
                    val releaseHover = resolveHoveredRow(active.position, isChildOpen)
                    onTouchingChanged(false)
                    onHoveredIndexChanged(null)
                    onPointerChanged(Offset.Unspecified)
                    coroutineScope.launch {
                        dragPullX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                    }
                    coroutineScope.launch {
                        dragPullY.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                    }
                    if (releaseHover != null && releaseHover in visibleRows.indices) {
                        val tapped = visibleRows[releaseHover]
                        if (tapped.key == "back" || tapped.item.enabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            when {
                                tapped.key == "back" -> {
                                    onExpandedSubmenuIndexChanged(null)
                                }
                                !tapped.isSubItem && tapped.item.subItems.isNotEmpty() -> {
                                    onExpandedSubmenuIndexChanged(tapped.parentIndex)
                                }
                                tapped.isSubItem -> {
                                    if (tapped.item.closeParentOnClick) {
                                        onDismiss()
                                    } else if (tapped.item.dismissOnClick) {
                                        // Clicking a sub-item collapses ONLY the L2 stacked card back to L1!
                                        onExpandedSubmenuIndexChanged(null)
                                    }
                                    tapped.item.onClick()
                                }
                                else -> {
                                    if (tapped.item.dismissOnClick) {
                                        onDismiss()
                                    }
                                    tapped.item.onClick()
                                }
                            }
                        }
                    } else if (maxTravelPx <= touchSlopPx) {
                        val releasedInsideCard = if (isChildOpen) {
                            active.position.x in (cLeft - hitPadding)..(cRight + hitPadding) &&
                                active.position.y in (cTop - hitPadding)..(cBottom + hitPadding)
                        } else {
                            active.position.x in (pLeft - hitPadding)..(pRight + hitPadding) &&
                                active.position.y in (pTop - hitPadding)..(pBottom + hitPadding)
                        }
                        if (!releasedInsideCard) {
                            if (isChildOpen) {
                                onExpandedSubmenuIndexChanged(null)
                            } else {
                                onDismiss()
                            }
                        }
                    }
                    break
                }

                active.consume()
                val pos = active.position
                onPointerChanged(pos)
                val dx = pos.x - startPos.x
                val dy = pos.y - startPos.y
                maxTravelPx = maxOf(maxTravelPx, hypot(dx, dy))

                // Elastic rubber-band displacement clamped smoothly under maxPullPx
                val rawPullX = maxPullXPx * tanh(dx * 0.18f / maxPullXPx.coerceAtLeast(1f))
                val rawPullY = maxPullYPx * tanh(dy * 0.11f / maxPullYPx.coerceAtLeast(1f))
                coroutineScope.launch {
                    dragPullX.snapTo(rawPullX)
                    dragPullY.snapTo(rawPullY)
                }

                val nextHover = resolveHoveredRow(pos, isChildOpen)
                if (nextHover != currentHover) {
                    currentHover = nextHover
                    onHoveredIndexChanged(nextHover)
                    if (nextHover != null) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
            }
        }
    }
} else {
    this
}

@Composable
internal fun VitroPopoverParentMenuContent(
    items: List<VitroGlassPopoverItem>,
    visibleRows: List<PopoverRenderRow>,
    palette: AppPalette,
    textShadow: Shadow?,
    isLight: Boolean,
    isDark: Boolean,
    hasLightInk: Boolean,
    snapshotProvider: () -> LiquidPopupFrameSnapshot?,
    targetRectProvider: () -> Rect?,
    submenuShowTarget: Boolean,
    mountChildContent: Boolean,
    lastExpandedParentIndex: Int,
    isDirectExitingFromChild: Boolean,
    isMenuTouching: Boolean,
    hoveredIndex: Int?,
    dividerColor: Color,
    cascadeProgressProvider: () -> Float,
    contentFadeProvider: () -> Float,
    highlightAlphaProvider: () -> Float,
    highlightTopProvider: () -> Float,
    highlightHeightProvider: () -> Float,
    onColumnTopPositioned: (Float) -> Unit,
    onRowPositioned: (String, Float, Float) -> Unit,
    childCutoutInParentRef: FloatArray = FloatArray(4),
) {
    val parentHighlightPath = remember { Path() }
    val parentHighlightBrushCache = remember(isLight, hasLightInk) { PopoverHighlightBrushCache() }

    // [1] Parent L1 Content Box: stays rock-solid at targetRect and clips cleanly to live glass bounds
    // (`Grow` near-edge zoom + Gaussian defocus, or `Stretch` per-row staggered emergence).
    val parentClipDensity = LocalDensity.current
    val parentMaxCornerPx = with(parentClipDensity) { 24.dp.toPx() }
    val parentLiveClipPath = remember { Path() }
    val parentChildCutoutPath = remember { Path() }
    val contentOpticalCache = remember { PopoverContentOpticalEffectCache() }
    Box(
        modifier = Modifier
            .drawWithContent {
                val snap = snapshotProvider()
                val target = targetRectProvider()
                val clipL: Float
                val clipT: Float
                val clipR: Float
                val clipB: Float
                val clipRadX: Float
                val clipRadY: Float
                if (snap != null && target != null) {
                    clipL = snap.panelRect.left - target.left
                    clipT = snap.panelRect.top - target.top
                    clipR = snap.panelRect.right - target.left
                    clipB = snap.panelRect.bottom - target.top
                    clipRadX = snap.panelRadiusXPx.coerceIn(0f, (snap.panelRect.width * 0.5f).coerceAtLeast(0f))
                    clipRadY = snap.panelRadiusYPx.coerceIn(0f, (snap.panelRect.height * 0.5f).coerceAtLeast(0f))
                } else {
                    clipL = 0f
                    clipT = 0f
                    clipR = size.width.coerceAtLeast(1f)
                    clipB = size.height.coerceAtLeast(1f)
                    val fallbackR = parentMaxCornerPx.coerceAtMost(minOf(clipR, clipB) * 0.5f)
                    clipRadX = fallbackR
                    clipRadY = fallbackR
                }
                if (clipR <= clipL + 1f || clipB <= clipT + 1f) return@drawWithContent
                parentLiveClipPath.rewind()
                parentLiveClipPath.addRoundRect(
                    RoundRect(
                        left = clipL,
                        top = clipT,
                        right = clipR,
                        bottom = clipB,
                        cornerRadius = CornerRadius(clipRadX, clipRadY),
                    ),
                )
                if (snap != null && target != null && snap.hasAnchorBody &&
                    snap.anchorBodyRect.width > 1f && snap.anchorBodyRect.height > 1f
                ) {
                    val aL = snap.anchorBodyRect.left - target.left
                    val aT = snap.anchorBodyRect.top - target.top
                    val aR = snap.anchorBodyRect.right - target.left
                    val aB = snap.anchorBodyRect.bottom - target.top
                    parentLiveClipPath.addRoundRect(
                        RoundRect(
                            left = aL,
                            top = aT,
                            right = aR,
                            bottom = aB,
                            cornerRadius = CornerRadius(
                                snap.anchorRadiusXPx.coerceIn(0f, (snap.anchorBodyRect.width * 0.5f).coerceAtLeast(0f)),
                                snap.anchorRadiusYPx.coerceIn(0f, (snap.anchorBodyRect.height * 0.5f).coerceAtLeast(0f)),
                            ),
                        ),
                    )
                }
                clipPath(parentLiveClipPath) {
                    val cascadeP = cascadeProgressProvider()
                    val cw = childCutoutInParentRef[2]
                    val ch = childCutoutInParentRef[3]
                    if (cascadeP >= 0.55f && cw > 12f && ch > 12f) {
                        val cl = childCutoutInParentRef[0] - 0.75f
                        val ct = childCutoutInParentRef[1] - 0.75f
                        val cr = childCutoutInParentRef[0] + cw + 0.75f
                        val cb = childCutoutInParentRef[1] + ch + 0.75f
                        if (cr > cl + 2f && cb > ct + 2f) {
                            val r = minOf(parentMaxCornerPx, (cr - cl) * 0.5f, (cb - ct) * 0.5f)
                            parentChildCutoutPath.rewind()
                            parentChildCutoutPath.addRoundRect(
                                RoundRect(
                                    left = cl,
                                    top = ct,
                                    right = cr,
                                    bottom = cb,
                                    cornerRadius = CornerRadius(r, r),
                                ),
                            )
                            if (cb >= size.height - 8f) {
                                parentChildCutoutPath.addRect(
                                    androidx.compose.ui.geometry.Rect(
                                        left = minOf(cl, -32f),
                                        top = ct + r,
                                        right = maxOf(cr, size.width + 32f),
                                        bottom = maxOf(cb, size.height + 32f),
                                    ),
                                )
                            }
                            clipPath(parentChildCutoutPath, clipOp = ClipOp.Difference) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            this@drawWithContent.drawContent()
                        }
                    } else {
                        this@drawWithContent.drawContent()
                    }
                }
            }
            .onGloballyPositioned { coords ->
                onColumnTopPositioned(coords.positionInRoot().y)
            }
            .graphicsLayer {
                val snap = snapshotProvider()
                val target = targetRectProvider()
                if (snap != null && snap.contentUsesLiveBoundsScale && target != null) {
                    val localL = snap.panelRect.left - target.left
                    val localT = snap.panelRect.top - target.top
                    val curW = snap.panelRect.width.coerceAtLeast(1f)
                    val curH = snap.panelRect.height.coerceAtLeast(1f)
                    val fullW = size.width.coerceAtLeast(1f)
                    val fullH = size.height.coerceAtLeast(1f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    val liveScaleX = (curW / fullW) * snap.contentZoom
                    val liveScaleY = (curH / fullH) * snap.contentZoom
                    scaleX = liveScaleX
                    scaleY = liveScaleY
                    translationX = localL + curW * 0.5f * (1f - snap.contentZoom)
                    translationY = localT + curH * 0.5f * (1f - snap.contentZoom)
                    alpha = snap.contentAlpha
                    renderEffect = contentOpticalCache.resolveEffect(
                        blurDp = snap.contentBlurDp,
                        densityVal = this.density,
                        lensHeightPx = snap.morphLensHeightPx,
                        lensAmountPx = snap.morphLensAmountPx,
                        viewWidthPx = fullW,
                        viewHeightPx = fullH,
                        scaleX = liveScaleX,
                        scaleY = liveScaleY,
                        panelWidthPx = curW,
                        panelHeightPx = curH,
                        radiusXPx = snap.panelRadiusXPx,
                        radiusYPx = snap.panelRadiusYPx,
                        enableMeniscusLens = snap.opening == LiquidGlassPopupOpening.Grow,
                    )
                } else if (snap != null && snap.opening == LiquidGlassPopupOpening.Grow) {
                    transformOrigin = TransformOrigin(snap.contentOriginX, snap.contentOriginY)
                    scaleX = snap.contentZoom
                    scaleY = snap.contentZoom
                    translationX = snap.contentShiftX
                    translationY = snap.contentShiftY
                    alpha = snap.contentAlpha
                    renderEffect = contentOpticalCache.resolveEffect(
                        blurDp = snap.contentBlurDp,
                        densityVal = this.density,
                        lensHeightPx = 0f,
                        lensAmountPx = 0f,
                        viewWidthPx = size.width,
                        viewHeightPx = size.height,
                        scaleX = 1f,
                        scaleY = 1f,
                        panelWidthPx = size.width,
                        panelHeightPx = size.height,
                        radiusXPx = snap.panelRadiusXPx,
                        radiusYPx = snap.panelRadiusYPx,
                        enableMeniscusLens = false,
                    )
                } else if (snap != null) {
                    transformOrigin = TransformOrigin.Center
                    scaleX = 1f
                    scaleY = 1f
                    translationX = 0f
                    translationY = 0f
                    alpha = snap.stretchListOut
                    renderEffect = null
                } else {
                    transformOrigin = TransformOrigin.Center
                    alpha = contentFadeProvider().coerceIn(0f, 1f)
                    renderEffect = null
                }
            }
            .drawWithContent {
                val p = cascadeProgressProvider().coerceIn(0f, 1f)
                val hlAlpha = if (p < 0.15f) highlightAlphaProvider() * (1f - p / 0.15f) else 0f
                drawPopoverHoverHighlightPill(
                    highlightPath = parentHighlightPath,
                    brushCache = parentHighlightBrushCache,
                    isLight = isLight,
                    hasLightInk = hasLightInk,
                    hlAlpha = hlAlpha,
                    hlTop = highlightTopProvider(),
                    hlHeight = highlightHeightProvider(),
                )
                drawContent()
                if (p > 0.005f) {
                    val fade = contentFadeProvider().coerceIn(0f, 1f)
                    val dimAlpha = (if (isDark || hasLightInk) 0.36f else 0.13f) * p * fade
                    if (dimAlpha > 0.002f) {
                        drawRect(color = Color.Black.copy(alpha = dimAlpha))
                    }
                }
            },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.height(5.dp))
            items.forEachIndexed { index, item ->
                val parentKey = "p_$index"
                val parentVisibleIdx = visibleRows.indexOfFirst { it.key == parentKey }
                val isRowHovered = item.enabled && isMenuTouching && !submenuShowTarget && parentVisibleIdx >= 0 && hoveredIndex == parentVisibleIdx
                val hasSub = item.subItems.isNotEmpty()
                val isExpandedRow = mountChildContent && index == lastExpandedParentIndex
                val targetItemColor = when {
                    !item.enabled -> (if (item.tint.isSpecified) item.tint else palette.text).copy(
                        alpha = if (isLight) 0.32f else 0.35f,
                    )
                    item.tint.isSpecified -> item.tint
                    isRowHovered || item.selected -> palette.accentText
                    else -> palette.text
                }
                val itemColor by animateColorAsState(
                    targetValue = targetItemColor,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    label = "popoverRowItemColor",
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isExpandedRow && submenuShowTarget) {
                                Modifier.clearAndSetSemantics {}
                            } else {
                                Modifier
                            },
                        )
                        .onGloballyPositioned { coords ->
                            onRowPositioned(
                                parentKey,
                                coords.positionInParent().y,
                                coords.size.height.toFloat(),
                            )
                        }
                        .graphicsLayer {
                            val p = cascadeProgressProvider().coerceIn(0f, 1f)
                            val baseAlpha = if (isExpandedRow) {
                                // Exact atomic single-frame handoff at p >= 0.003f matching parent cutout,
                                // L2 glass pane, and L2 header so the title NEVER dips to blank or flickers!
                                if (p >= 0.003f) 0f else 1f
                            } else {
                                lerpFloat(1f, 0.48f, p)
                            }
                            val snap = snapshotProvider()
                            if (snap != null && snap.opening == LiquidGlassPopupOpening.Stretch) {
                                val (staggerA, staggerDyDp) = snap.stretchItemReveal(index, items.size)
                                alpha = (baseAlpha * staggerA).coerceIn(0f, 1f)
                                translationY = staggerDyDp.dp.toPx()
                            } else {
                                alpha = baseAlpha
                                translationY = 0f
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    val armedFill by animateColorAsState(
                        targetValue = if (item.armedHighlight) {
                            if (isLight) Color.Black.copy(alpha = 0.075f) else Color.White.copy(alpha = 0.12f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                        label = "popoverRowArmedBg",
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(armedFill)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (item.leadingThumbnail != null) {
                            Image(
                                bitmap = item.leadingThumbnail,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 18.dp, height = 24.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        } else if (item.leadingSwatchColor != Color.Unspecified) {
                            val swatchRim = if (item.leadingSwatchColor.luminance() > 0.72f) {
                                Color.Black.copy(alpha = 0.22f)
                            } else {
                                Color.White.copy(alpha = 0.30f)
                            }
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(item.leadingSwatchColor, CircleShape)
                                    .border(0.6.dp, swatchRim, CircleShape),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        } else if (item.icon != null) {
                            AnimatedContent(
                                targetState = item.icon,
                                transitionSpec = {
                                    (fadeIn(tween(170, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 0.84f, animationSpec = tween(170, easing = FastOutSlowInEasing)))
                                        .togetherWith(
                                            fadeOut(tween(110, easing = FastOutSlowInEasing)) +
                                                scaleOut(targetScale = 0.84f, animationSpec = tween(110, easing = FastOutSlowInEasing)),
                                        )
                                },
                                label = "popoverRowIconTransition",
                            ) { animatedIcon ->
                                Icon(
                                    imageVector = animatedIcon,
                                    contentDescription = null,
                                    tint = itemColor,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        AnimatedContent(
                            targetState = Pair(item.label, item.armedHighlight),
                            transitionSpec = {
                                (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                    slideInVertically(tween(180, easing = FastOutSlowInEasing)) { it / 3 })
                                    .togetherWith(
                                        fadeOut(tween(110, easing = FastOutSlowInEasing)) +
                                            slideOutVertically(tween(110, easing = FastOutSlowInEasing)) { -it / 3 },
                                    )
                            },
                            label = "popoverRowLabelTransition",
                            modifier = Modifier.weight(1f),
                        ) { (animatedLabel, isArmed) ->
                            Text(
                                text = animatedLabel,
                                color = itemColor,
                                fontSize = 14.5.sp,
                                lineHeight = 19.sp,
                                fontWeight = if (item.selected || isArmed) FontWeight.SemiBold else FontWeight.Medium,
                                style = TextStyle(
                                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                    shadow = textShadow,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (hasSub) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = SquartorIcons.ChevronRight,
                                contentDescription = null,
                                tint = palette.muted.copy(alpha = if (item.enabled) 0.72f else 0.30f),
                                modifier = Modifier.size(18.dp),
                            )
                        } else if (item.selected || !item.dismissOnClick) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier.size(18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = item.selected,
                                    enter = fadeIn(tween(170, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 0.84f, animationSpec = tween(170, easing = FastOutSlowInEasing)),
                                    exit = fadeOut(tween(110, easing = FastOutSlowInEasing)) +
                                        scaleOut(targetScale = 0.84f, animationSpec = tween(110, easing = FastOutSlowInEasing)),
                                    label = "popoverRowCheckTransition",
                                ) {
                                    Icon(
                                        imageVector = SquartorIcons.Check,
                                        contentDescription = null,
                                        tint = if (item.enabled) palette.accentText else palette.accentText.copy(alpha = 0.35f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (index < items.lastIndex && items[index + 1].sectionBreakBefore) {
                    val nextKey = "p_${index + 1}"
                    val nextVisibleIdx = visibleRows.indexOfFirst { it.key == nextKey }
                    val hideDivider = isMenuTouching && !submenuShowTarget &&
                        (hoveredIndex == parentVisibleIdx || hoveredIndex == nextVisibleIdx)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .height(0.75.dp)
                            .background(if (hideDivider) Color.Transparent else dividerColor),
                    )
                }
            }
            Spacer(modifier = Modifier.height(5.dp))
        }
    }
}

@Composable
internal fun VitroPopoverChildSubmenuGlassPane(
    activeChildShape: CornerBasedShape,
    visible: Boolean,
    isDirectExitingFromChild: Boolean,
    isDark: Boolean,
    hasLightInk: Boolean,
    usingFallback: Boolean,
    childDockShadowCache: Ios27DockElevationRenderCache,
    childDockRimCache: Ios27DockElevationRenderCache,
    dockLightRimBrush: Brush,
    childOpticalRimBrush: Brush,
    palette: AppPalette,
    readingStyle: ReadingStyle,
    backdrop: GlassBackdrop?,
    stableChildTint: Color,
    saturationOverride: Float,
    brightnessOverride: Float = Float.NaN,
    disableLightCenterVeil: Boolean,
    childGlassState: GlassEffectState?,
    childLocalPointerProvider: () -> Offset,
    fingerPressed: Boolean,
    cascadeProgressState: State<Float>,
    boundsTProvider: () -> Float,
    surfaceAlphaProvider: () -> Float,
    elevationFactorProvider: () -> Float,
) {
    val latestSurfaceAlphaProvider by rememberUpdatedState(surfaceAlphaProvider)
    val latestBoundsTProvider by rememberUpdatedState(boundsTProvider)
    val childEffectiveAlphaProvider: () -> Float = {
        val p = cascadeProgressState.value.coerceIn(0f, 1f)
        val baseA = latestSurfaceAlphaProvider()
        if (isDirectExitingFromChild || !visible) {
            // Smoothly dissolve Level 2 glass & rim BEFORE Level 1 collapses down to the Dock `+` orb.
            val pFade = ((p - 0.18f) / 0.48f).coerceIn(0f, 1f)
            val bFade = ((latestBoundsTProvider() - 0.28f) / 0.44f).coerceIn(0f, 1f)
            (pFade * bFade * baseA).coerceIn(0f, 1f)
        } else if (p >= 0.35f) {
            // Stay 100% opaque while L1's ClipOp.Difference cutout is active (p >= 0.35f) so
            // releasing L1's cutout at p = 0.35f happens completely behind solid L2 glass!
            baseA
        } else if (p >= 0.003f) {
            // Smoothly dissolve L2 glass over 100% intact, full-blur L1 glass (ZERO blur holes!).
            val rawSeam = (p / 0.35f).coerceIn(0f, 1f)
            val seamBlend = rawSeam * rawSeam * (3f - 2f * rawSeam)
            (seamBlend * baseA).coerceIn(0f, 1f)
        } else {
            0f
        }
    }
    val childChromeRimAlphaProvider: () -> Float = {
        val p = cascadeProgressState.value.coerceIn(0f, 1f)
        val baseA = childEffectiveAlphaProvider()
        if (isDirectExitingFromChild || !visible) {
            baseA
        } else {
            // Dissolve the 0.85dp optical rim & outer shadow completely before the final landing
            // so no curved contour line lingers between parent rows on collapse!
            val raw = ((p - 0.12f) / 0.32f).coerceIn(0f, 1f)
            val smooth = raw * raw * (3f - 2f * raw)
            (smooth * baseA).coerceIn(0f, 1f)
        }
    }
    // Keep live Vitro glass blur active throughout internal L2 expand/collapse (only disable blur during
    // full menu dismiss so tapping to collapse L2 never flashes transparent on Frame 1!).
    val childMorphingState = remember(isDirectExitingFromChild) {
        derivedStateOf { isDirectExitingFromChild }
    }
    val childHiddenState = remember(cascadeProgressState, isDirectExitingFromChild, visible) {
        derivedStateOf { childEffectiveAlphaProvider() <= 0.004f }
    }
    Box(
        modifier = Modifier
            .drawBehind {
                val a = childChromeRimAlphaProvider()
                if (a > 0.01f && size.width > 1f && size.height > 1f) {
                    drawIos27DockOuterShadows(
                        cache = childDockShadowCache,
                        shape = activeChildShape,
                        isDark = isDark || hasLightInk,
                        shadowScale = a * 1.15f,
                    )
                }
            },
    ) {
        VitroPopoverGlassPane(
            modifier = Modifier.fillMaxSize(),
            glassShape = activeChildShape,
            surfaceAlphaProvider = childEffectiveAlphaProvider,
            elevationFactorProvider = {
                if (isDirectExitingFromChild || !visible) {
                    childEffectiveAlphaProvider() * elevationFactorProvider()
                } else {
                    cascadeProgressState.value.coerceIn(0f, 1f) * elevationFactorProvider()
                }
            },
            boundsTProvider = boundsTProvider,
            isMorphingBoundsState = childMorphingState,
            isPaneHiddenState = childHiddenState,
            isDark = isDark,
            isFromLargeOrb = false,
            usingFallback = usingFallback,
            dockShadowCache = childDockShadowCache,
            dockRimCache = childDockRimCache,
            dockLightRimBrush = dockLightRimBrush,
            palette = palette,
            readingStyle = readingStyle,
            backdrop = backdrop,
            stableTint = stableChildTint,
            saturationOverride = saturationOverride,
            brightnessOverride = brightnessOverride,
            disableLightCenterVeil = disableLightCenterVeil,
            glassState = childGlassState,
            fingerPointerProvider = { Offset.Unspecified },
            fingerPressed = false,
            showFingerHighlight = false,
        )
        // Crisp 0.85dp optical highlight rim defining the elevated stacked card contour
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = childChromeRimAlphaProvider()
                }
                .border(width = 0.85.dp, brush = childOpticalRimBrush, shape = activeChildShape),
        )
    }
}

@Composable
internal fun VitroPopoverChildSubmenuContent(
    submenuDisplayItem: VitroGlassPopoverItem,
    palette: AppPalette,
    textShadow: Shadow?,
    isLight: Boolean,
    hasLightInk: Boolean,
    submenuShowTarget: Boolean,
    isDirectExitingFromChild: Boolean,
    isMenuTouching: Boolean,
    hoveredIndex: Int?,
    dividerColor: Color,
    backHeaderDividerColor: Color,
    childRectRef: FloatArray,
    childCardCurHRef: FloatArray,
    cascadeProgressProvider: () -> Float,
    contentFadeProvider: () -> Float,
    childDirectExitFadeProvider: () -> Float,
    highlightAlphaProvider: () -> Float,
    highlightTopProvider: () -> Float,
    highlightHeightProvider: () -> Float,
    onColumnTopPositioned: (Float) -> Unit,
    onRowPositioned: (String, Float, Float) -> Unit,
) {
    val density = LocalDensity.current
    val cornerRadiusPx = with(density) { 24.dp.toPx() }
    val subRevealSlidePx = with(density) { 10.dp.toPx() }
    val childCardClipPath = remember { Path() }
    val childHighlightPath = remember { Path() }
    val childHighlightBrushCache = remember(isLight, hasLightInk) { PopoverHighlightBrushCache() }

    Box(
        modifier = Modifier
            .graphicsLayer {
                if (isDirectExitingFromChild) {
                    alpha = (contentFadeProvider() * childDirectExitFadeProvider()).coerceIn(0f, 1f)
                }
            }
            .onGloballyPositioned { coords ->
                onColumnTopPositioned(coords.positionInRoot().y)
            }
            .drawWithContent {
                val clipW = if (isDirectExitingFromChild) {
                    childRectRef[2].coerceIn(1f, size.width.coerceAtLeast(1f))
                } else {
                    size.width.coerceAtLeast(1f)
                }
                val clipH = childCardCurHRef[0].coerceIn(1f, size.height.coerceAtLeast(1f))
                val clipR = if (isDirectExitingFromChild) {
                    minOf(cornerRadiusPx, clipW * 0.5f, clipH * 0.5f)
                } else {
                    cornerRadiusPx
                }
                childCardClipPath.reset()
                childCardClipPath.addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = 0f,
                        right = clipW,
                        bottom = clipH,
                        cornerRadius = CornerRadius(clipR, clipR),
                    ),
                )
                clipPath(childCardClipPath) {
                    val p = cascadeProgressProvider().coerceIn(0f, 1f)
                    val hlAlpha = if (p > 0.30f) {
                        highlightAlphaProvider() * ((p - 0.30f) / 0.70f).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    drawPopoverHoverHighlightPill(
                        highlightPath = childHighlightPath,
                        brushCache = childHighlightBrushCache,
                        isLight = isLight,
                        hasLightInk = hasLightInk,
                        hlAlpha = hlAlpha,
                        hlTop = highlightTopProvider(),
                        hlHeight = highlightHeightProvider(),
                    )
                    this@drawWithContent.drawContent()
                }
            },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.height(5.dp))
            val backRowHovered = isMenuTouching && submenuShowTarget && hoveredIndex == 0
            val headerTint = if (backRowHovered) palette.accentText else palette.text
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        onRowPositioned(
                            "back",
                            coords.positionInRoot().y,
                            coords.size.height.toFloat(),
                        )
                    }
                    .graphicsLayer {
                        val p = cascadeProgressProvider().coerceIn(0f, 1f)
                        alpha = if (p >= 0.003f) contentFadeProvider() else 0f
                    }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 42.dp)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (submenuDisplayItem.icon != null) {
                        AnimatedContent(
                            targetState = submenuDisplayItem.icon,
                            transitionSpec = {
                                (fadeIn(tween(170, easing = FastOutSlowInEasing)) +
                                    scaleIn(initialScale = 0.84f, animationSpec = tween(170, easing = FastOutSlowInEasing)))
                                    .togetherWith(
                                        fadeOut(tween(110, easing = FastOutSlowInEasing)) +
                                            scaleOut(targetScale = 0.84f, animationSpec = tween(110, easing = FastOutSlowInEasing)),
                                    )
                            },
                            label = "popoverChildHeaderIconTransition",
                        ) { animatedHeaderIcon ->
                            Icon(
                                imageVector = animatedHeaderIcon,
                                contentDescription = null,
                                tint = headerTint,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Text(
                        text = submenuDisplayItem.label,
                        color = headerTint,
                        fontSize = 14.5.sp,
                        lineHeight = 19.sp,
                        fontWeight = if (submenuDisplayItem.selected || submenuDisplayItem.armedHighlight) {
                            FontWeight.SemiBold
                        } else {
                            FontWeight.Medium
                        },
                        style = TextStyle(
                            fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                            shadow = textShadow,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    // Smoothly rotates `>` counterclockwise -90° into `^` (finishes returning to 0° before handoff!)
                    Icon(
                        imageVector = SquartorIcons.ChevronRight,
                        contentDescription = "收起二级菜单",
                        tint = if (backRowHovered) palette.accentText else palette.muted.copy(alpha = 0.72f),
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer {
                                val p = cascadeProgressProvider().coerceIn(0f, 1f)
                                val rotP = ((p - 0.12f) / 0.88f).coerceIn(0f, 1f)
                                rotationZ = -90f * rotP
                            },
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .height(0.5.dp)
                    .graphicsLayer {
                        val p = cascadeProgressProvider().coerceIn(0f, 1f)
                        alpha = ((p - 0.08f) / 0.45f).coerceIn(0f, 1f) * contentFadeProvider()
                    }
                    .background(backHeaderDividerColor),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val p = cascadeProgressProvider().coerceIn(0f, 1f)
                        alpha = ((p - 0.14f) / 0.54f).coerceIn(0f, 1f) * contentFadeProvider()
                        translationY = -subRevealSlidePx * (1f - p)
                    },
            ) {
                submenuDisplayItem.subItems.forEachIndexed { subIdx, subItem ->
                    val subKey = "s_$subIdx"
                    val subVisibleIdx = subIdx + 1
                    val subHovered = isMenuTouching && submenuShowTarget && hoveredIndex == subVisibleIdx
                    val subColor = when {
                        subItem.tint.isSpecified -> subItem.tint
                        subHovered || subItem.selected -> palette.accentText
                        else -> palette.text
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                onRowPositioned(
                                    subKey,
                                    coords.positionInRoot().y,
                                    coords.size.height.toFloat(),
                                )
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 42.dp)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (subItem.icon != null) {
                                Icon(
                                    imageVector = subItem.icon,
                                    contentDescription = null,
                                    tint = subColor,
                                    modifier = Modifier.size(19.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Text(
                                text = subItem.label,
                                color = subColor,
                                fontSize = 14.5.sp,
                                lineHeight = 19.sp,
                                fontWeight = if (subItem.selected) FontWeight.SemiBold else FontWeight.Medium,
                                style = TextStyle(
                                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                    shadow = textShadow,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (subItem.selected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = SquartorIcons.Check,
                                    contentDescription = null,
                                    tint = palette.accentText,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    if (subIdx < submenuDisplayItem.subItems.lastIndex) {
                        val hideSubDiv = isMenuTouching && submenuShowTarget &&
                            (hoveredIndex == subVisibleIdx || hoveredIndex == subVisibleIdx + 1)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(0.5.dp)
                                .background(if (hideSubDiv) Color.Transparent else dividerColor),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(5.dp))
            }
        }
    }
}

@Composable
internal fun VitroPopoverAnchorIconOverlay(
    anchorIcon: ImageVector,
    anchorIconSize: Dp,
    tint: Color,
    snapshotProvider: () -> LiquidPopupFrameSnapshot?,
    anchorRectProvider: () -> Rect?,
    surfaceAlphaProvider: () -> Float,
    hasBorderlessAnchor: Boolean = false,
    anchorOverlayActiveProvider: () -> Boolean = { true },
) {
    VitroPopoverAnchorContentOverlay(
        snapshotProvider = snapshotProvider,
        anchorRectProvider = anchorRectProvider,
        surfaceAlphaProvider = surfaceAlphaProvider,
        hasBorderlessAnchor = hasBorderlessAnchor,
        anchorOverlayActiveProvider = anchorOverlayActiveProvider,
        modifier = Modifier.size(anchorIconSize),
    ) {
        Icon(
            imageVector = anchorIcon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(anchorIconSize),
        )
    }
}

@Composable
internal fun VitroPopoverAnchorContentOverlay(
    snapshotProvider: () -> LiquidPopupFrameSnapshot?,
    anchorRectProvider: () -> Rect?,
    surfaceAlphaProvider: () -> Float,
    hasBorderlessAnchor: Boolean = false,
    anchorOverlayActiveProvider: () -> Boolean = { true },
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val anchorBlurCache = remember { PopoverBlurEffectCache() }
    val unionClipPath = remember { Path() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .drawWithContent {
                val snap = snapshotProvider()
                val baseAnchor = anchorRectProvider()
                if (!hasBorderlessAnchor &&
                    snap != null &&
                    snap.contentUsesLiveBoundsScale &&
                    baseAnchor != null &&
                    snap.anchorLabelAlpha > 0.002f
                ) {
                    val placeL = baseAnchor.center.x - size.width * 0.5f
                    val placeT = baseAnchor.center.y - size.height * 0.5f
                    val localPanel = snap.panelRect.translate(-placeL, -placeT)
                    val localSource = snap.anchorBodyRect.translate(-placeL, -placeT)
                    unionClipPath.rewind()
                    if (localPanel.width > 1f && localPanel.height > 1f) {
                        unionClipPath.addRoundRect(
                            RoundRect(
                                rect = localPanel,
                                cornerRadius = CornerRadius(snap.panelRadiusXPx, snap.panelRadiusYPx),
                            ),
                        )
                    }
                    if (snap.hasAnchorBody && localSource.width > 1f && localSource.height > 1f) {
                        unionClipPath.addRoundRect(
                            RoundRect(
                                rect = localSource,
                                cornerRadius = CornerRadius(snap.anchorRadiusXPx, snap.anchorRadiusYPx),
                            ),
                        )
                    }
                    clipPath(unionClipPath) {
                        this@drawWithContent.drawContent()
                    }
                } else {
                    drawContent()
                }
            }
            .graphicsLayer {
                if (!anchorOverlayActiveProvider()) {
                    alpha = 0f
                    renderEffect = null
                    return@graphicsLayer
                }
                val snap = snapshotProvider()
                val surfaceA = surfaceAlphaProvider().coerceIn(0f, 1f)
                if (snap != null && snap.opening == LiquidGlassPopupOpening.Stretch) {
                    translationX = 0f
                    translationY = snap.anchorSwayY
                    scaleX = snap.anchorSwaySx
                    scaleY = snap.anchorSwaySy
                    alpha = surfaceA
                    renderEffect = null
                } else if (snap != null && hasBorderlessAnchor && snap.contentUsesLiveBoundsScale) {
                    // Borderless plain-text/inline anchors track the jitter-free monotonic rebound
                    // center (`borderlessAnchorCenter`, preserving the full Glasmio elastic rebound
                    // without `sourceKick`/`merge^3` mid-flight reversal) and scale isotropically
                    // by height so CJK/Latin glyphs never squash horizontally during morph.
                    val baseAnchor = anchorRectProvider()
                    val sourceLobe = snap.anchorBodyRect
                    transformOrigin = TransformOrigin.Center
                    if (baseAnchor != null && baseAnchor.width > 1f && baseAnchor.height > 1f) {
                        translationX = sourceLobe.center.x - baseAnchor.center.x
                        translationY = sourceLobe.center.y - baseAnchor.center.y
                        val isoScale = (sourceLobe.height / baseAnchor.height) * snap.anchorLabelZoom
                        scaleX = isoScale
                        scaleY = isoScale
                    } else {
                        translationX = 0f
                        translationY = 0f
                        scaleX = snap.anchorLabelZoom
                        scaleY = snap.anchorLabelZoom
                    }
                    alpha = snap.anchorLabelAlpha.coerceIn(0f, 1f)
                    renderEffect = anchorBlurCache.resolveBlurEffect(
                        blurDp = snap.anchorLabelBlurDp,
                        densityVal = this.density,
                        enabled = true,
                    )
                } else if (snap != null && snap.contentUsesLiveBoundsScale) {
                    val baseAnchor = anchorRectProvider()
                    val sourceLobe = snap.anchorBodyRect
                    transformOrigin = TransformOrigin.Center
                    if (baseAnchor != null && baseAnchor.width > 1f && baseAnchor.height > 1f) {
                        translationX = sourceLobe.center.x - baseAnchor.center.x
                        translationY = sourceLobe.center.y - baseAnchor.center.y
                        scaleX = (sourceLobe.width / baseAnchor.width) * snap.anchorLabelZoom
                        scaleY = (sourceLobe.height / baseAnchor.height) * snap.anchorLabelZoom
                    } else {
                        translationX = 0f
                        translationY = 0f
                        scaleX = snap.anchorLabelZoom
                        scaleY = snap.anchorLabelZoom
                    }
                    val gate = if (hasBorderlessAnchor) 1f else surfaceA
                    alpha = (snap.anchorLabelAlpha * gate).coerceIn(0f, 1f)
                    renderEffect = anchorBlurCache.resolveBlurEffect(
                        blurDp = snap.anchorLabelBlurDp,
                        densityVal = this.density,
                        enabled = true,
                    )
                } else if (snap != null) {
                    translationX = 0f
                    translationY = 0f
                    scaleX = 1f
                    scaleY = 1f
                    alpha = (snap.anchorLabelAlpha * surfaceA).coerceIn(0f, 1f)
                    renderEffect = anchorBlurCache.resolveBlurEffect(
                        blurDp = snap.anchorLabelBlurDp,
                        densityVal = this.density,
                        enabled = true,
                    )
                } else {
                    alpha = 0f
                }
            },
    ) {
        content()
    }
}

/**
 * Pixel-exact trigger foreground morph overlay (ported from Glasmio's `drawSourceForeground` in
 * `LiquidMenuMorphSurface.kt`, Apache-2.0): draws the live `GraphicsLayer` recorded directly from
 * the trigger capsule, cropped to its exact visible bounds and transformed along `sourceLobe` with
 * `sourceZoom`, `sourceOpacity`, and smooth sub-pixel blur for a 0.00px-seam landing handoff.
 */
@Composable
internal fun VitroPopoverAnchorPortalOverlay(
    portal: PopoverAnchorPortal,
    snapshotProvider: () -> LiquidPopupFrameSnapshot?,
    surfaceAlphaProvider: () -> Float,
    hasBorderlessAnchor: Boolean = false,
    anchorOverlayActiveProvider: () -> Boolean = { true },
) {
    val sourceContents = rememberGraphicsLayer()
    val blurCache = remember { PopoverBlurEffectCache() }
    val unionClipPath = remember { Path() }
    val cacheState = remember(portal) {
        object {
            var recordedVersion = Long.MIN_VALUE
            var recordedCrop: Rect = Rect.Zero
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                if (!anchorOverlayActiveProvider()) return@drawBehind
                val snap = snapshotProvider() ?: return@drawBehind
                val surfaceA = surfaceAlphaProvider().coerceIn(0f, 1f)
                val gate = if (hasBorderlessAnchor) 1f else surfaceA
                val outAlpha = (snap.anchorLabelAlpha * gate).coerceIn(0f, 1f)
                if (outAlpha <= 0.002f) return@drawBehind

                val crop = portal.cropRectProvider()
                if (crop.width < 1f || crop.height < 1f) return@drawBehind
                val target = snap.anchorBodyRect
                if (target.width < 1f || target.height < 1f) return@drawBehind

                val cropW = ceil(crop.width).toInt().coerceAtLeast(1)
                val cropH = ceil(crop.height).toInt().coerceAtLeast(1)
                val liveVer = portal.version
                if (cacheState.recordedVersion != liveVer || cacheState.recordedCrop != crop) {
                    sourceContents.clip = false
                    sourceContents.record(size = IntSize(cropW, cropH)) {
                        clipRect(0f, 0f, crop.width, crop.height) {
                            withTransform({
                                translate(left = -crop.left, top = -crop.top)
                            }) {
                                drawLayer(portal.layer)
                            }
                        }
                    }
                    cacheState.recordedVersion = liveVer
                    cacheState.recordedCrop = crop
                }

                sourceContents.alpha = outAlpha
                sourceContents.renderEffect = blurCache.resolveBlurEffect(
                    blurDp = snap.anchorLabelBlurDp,
                    densityVal = this.density,
                    enabled = true,
                )

                val sx = if (snap.opening == LiquidGlassPopupOpening.Stretch) {
                    snap.anchorSwaySx
                } else {
                    (target.width / crop.width) * snap.anchorLabelZoom
                }
                val sy = if (snap.opening == LiquidGlassPopupOpening.Stretch) {
                    snap.anchorSwaySy
                } else {
                    (target.height / crop.height) * snap.anchorLabelZoom
                }

                fun drawTransformedPortal() {
                    val nearUnitScale = abs(sx - 1f) < 0.004f && abs(sy - 1f) < 0.004f
                    if (nearUnitScale) {
                        val drawLeft = (target.center.x - crop.width * 0.5f).roundToInt().toFloat()
                        val drawTop = (target.center.y - crop.height * 0.5f).roundToInt().toFloat()
                        translate(left = drawLeft, top = drawTop) {
                            drawLayer(sourceContents)
                        }
                    } else {
                        withTransform({
                            translate(left = target.center.x, top = target.center.y)
                            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero)
                            translate(left = -crop.width * 0.5f, top = -crop.height * 0.5f)
                        }) {
                            drawLayer(sourceContents)
                        }
                    }
                }

                if (!hasBorderlessAnchor && snap.contentUsesLiveBoundsScale) {
                    unionClipPath.rewind()
                    if (snap.panelRect.width > 1f && snap.panelRect.height > 1f) {
                        unionClipPath.addRoundRect(
                            RoundRect(
                                rect = snap.panelRect,
                                cornerRadius = CornerRadius(snap.panelRadiusXPx, snap.panelRadiusYPx),
                            ),
                        )
                    }
                    if (snap.hasAnchorBody) {
                        unionClipPath.addRoundRect(
                            RoundRect(
                                rect = target,
                                cornerRadius = CornerRadius(snap.anchorRadiusXPx, snap.anchorRadiusYPx),
                            ),
                        )
                    }
                    clipPath(unionClipPath) {
                        drawTransformedPortal()
                    }
                } else {
                    drawTransformedPortal()
                }
            },
    )
}
