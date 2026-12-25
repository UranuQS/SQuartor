package com.squartor.reader.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.GlassBackdrop

/**
 * 根级 Vitro Popover 浮层宿主状态：将嵌套在 `.glassBackdrop(...)` 内部的 Popover 菜单
 * 安全提升到 Backdrop 容器外部绘制，彻底避免 Vitro `drawInsidePanes()` 自引遮挡与 GPU stalls。
 */
@Stable
class VitroPopoverHostState internal constructor() {
    internal val entries = mutableStateListOf<VitroPopoverEntry>()
    internal val panelEntries = mutableStateListOf<VitroMorphingPanelEntry>()
    internal var hostAttached: Boolean = false
    internal var lastTriggerTapRoot: Offset = Offset.Unspecified
        private set

    internal fun recordTriggerTap(rootPoint: Offset) {
        if (rootPoint != Offset.Unspecified && rootPoint.x.isFinite() && rootPoint.y.isFinite()) {
            lastTriggerTapRoot = rootPoint
        }
    }

    /**
     * Synchronously evicts any closing popover/panel whose morph has already retracted near its
     * resting anchor under [rootPoint], releasing anchor ownership before the user's immediate re-tap
     * evaluates `suppressVisuals` (eliminates post-close invisible tail suppression).
     */
    internal fun evictSettlingClosingAt(rootPoint: Offset, density: Float): Boolean {
        if (rootPoint == Offset.Unspecified || !rootPoint.x.isFinite() || !rootPoint.y.isFinite()) {
            return false
        }
        val pad = 6f * density.coerceAtLeast(1f)
        fun containsInflated(r: Rect?): Boolean {
            if (r == null || r.isEmpty) return false
            return rootPoint.x >= r.left - pad &&
                rootPoint.x <= r.right + pad &&
                rootPoint.y >= r.top - pad &&
                rootPoint.y <= r.bottom + pad
        }
        var evicted = false
        val closingEntries = entries.filter { other ->
            !other.visible && other.nearRestForEviction && (
                containsInflated(other.closeAnchorBoundsInRoot) ||
                    containsInflated(other.anchorBoundsInRoot)
                )
        }
        closingEntries.forEach { other ->
            other.onOrbVisibilityChanged?.invoke(1f)
            other.onPresentingChanged?.invoke(false)
            entries.remove(other)
            evicted = true
        }
        val closingPanels = panelEntries.filter { other ->
            !other.visible && other.nearRestForEviction && (
                containsInflated(other.closeAnchorBoundsInRoot) ||
                    containsInflated(other.anchorBoundsInRoot)
                )
        }
        closingPanels.forEach { other ->
            other.onOrbVisibilityChanged?.invoke(1f)
            other.onPresentingChanged?.invoke(false)
            panelEntries.remove(other)
            evicted = true
        }
        return evicted
    }

    /**
     * Immediately dismisses any open popover/panel and evicts all closing anchor portals.
     * Invoked when a root full-screen subpage (`z = 28f`, e.g. Recent Reading / Stats Detail /
     * Comic Updates / Import) pushes in so a closing `z = 69f` anchor portal can never stay
     * floating over the incoming subpage's top bar during its spring settle tail.
     */
    internal fun dismissAndEvictAll() {
        if (entries.isEmpty() && panelEntries.isEmpty()) return
        val entrySnapshot = entries.toList()
        entries.clear()
        entrySnapshot.forEach { entry ->
            if (entry.visible) {
                entry.onDismiss()
            }
            entry.onOrbVisibilityChanged?.invoke(1f)
            entry.onPresentingChanged?.invoke(false)
        }
        val panelSnapshot = panelEntries.toList()
        panelEntries.clear()
        panelSnapshot.forEach { panel ->
            if (panel.visible) {
                panel.onDismiss()
            }
            panel.onOrbVisibilityChanged?.invoke(1f)
            panel.onPresentingChanged?.invoke(false)
        }
    }

    private fun rectsOverlap(a: Rect?, b: Rect?): Boolean {
        if (a == null || b == null || a.isEmpty || b.isEmpty) return false
        return a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top
    }

    private fun evictClosingAtSameAnchor(
        openingToken: Any,
        anchor: Rect?,
        closeAnchor: Rect? = null,
    ) {
        if ((anchor == null || anchor.isEmpty) && (closeAnchor == null || closeAnchor.isEmpty)) return
        val toRemoveEntries = entries.filter { other ->
            other.token !== openingToken && !other.visible && (
                rectsOverlap(other.anchorBoundsInRoot, anchor) ||
                    rectsOverlap(other.closeAnchorBoundsInRoot, anchor) ||
                    rectsOverlap(other.lastTargetBoundsInRoot, anchor) ||
                    rectsOverlap(other.anchorBoundsInRoot, closeAnchor) ||
                    rectsOverlap(other.closeAnchorBoundsInRoot, closeAnchor)
                )
        }
        toRemoveEntries.forEach { other ->
            other.onOrbVisibilityChanged?.invoke(1f)
            other.onPresentingChanged?.invoke(false)
            entries.remove(other)
        }
        val toRemovePanels = panelEntries.filter { other ->
            other.token !== openingToken && !other.visible && (
                rectsOverlap(other.anchorBoundsInRoot, anchor) ||
                    rectsOverlap(other.closeAnchorBoundsInRoot, anchor) ||
                    rectsOverlap(other.anchorBoundsInRoot, closeAnchor) ||
                    rectsOverlap(other.closeAnchorBoundsInRoot, closeAnchor)
                )
        }
        toRemovePanels.forEach { other ->
            other.onOrbVisibilityChanged?.invoke(1f)
            other.onPresentingChanged?.invoke(false)
            panelEntries.remove(other)
        }
    }

    internal fun upsert(
        token: Any,
        visible: Boolean,
        anchorBoundsInRoot: Rect?,
        closeAnchorBoundsInRoot: Rect? = null,
        liveAnchorBoundsProvider: (() -> Rect?)? = null,
        items: List<VitroGlassPopoverItem>,
        palette: AppPalette,
        style: ReadingStyle,
        onDismiss: () -> Unit,
        backdrop: GlassBackdrop?,
        width: Dp,
        anchorCornerDp: Dp,
        anchorIcon: ImageVector?,
        anchorIconSize: Dp,
        anchorIconTint: Color = Color.Unspecified,
        anchorContent: (@Composable () -> Unit)? = null,
        anchorPortal: PopoverAnchorPortal? = null,
        tintOverride: Color = Color.Unspecified,
        anchorTintOverride: Color = Color.Unspecified,
        isDockAnchorOverride: Boolean? = null,
        saturationOverride: Float = Float.NaN,
        brightnessOverride: Float = Float.NaN,
        textShadow: Shadow? = null,
        placement: VitroPopoverPlacement = VitroPopoverPlacement.CoverAnchor,
        opening: LiquidGlassPopupOpening = LiquidGlassPopupOpening.Grow,
        anchorGapDp: Dp = 8.dp,
        bottomClearanceDp: Dp = 0.dp,
        neckAnchorCenterXInRoot: Float? = null,
        onPresentingChanged: ((Boolean) -> Unit)?,
        onOrbVisibilityChanged: ((Float) -> Unit)?,
        onTargetBoundsChanged: ((Rect) -> Unit)? = null,
        preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop> = emptyList(),
        preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer> = emptyList(),
    ) {
        val keepRealAnchor = opening == LiquidGlassPopupOpening.DetachedPop ||
            (opening == LiquidGlassPopupOpening.Stretch && preBlurredBackdrops.isEmpty())
        val existing = entries.firstOrNull { it.token === token }
        if (existing != null) {
            existing.visible = visible
            if (anchorBoundsInRoot != null && anchorBoundsInRoot != Rect.Zero) {
                existing.anchorBoundsInRoot = anchorBoundsInRoot
            }
            existing.closeAnchorBoundsInRoot = closeAnchorBoundsInRoot?.takeIf { it != Rect.Zero }
            existing.liveAnchorBoundsProvider = liveAnchorBoundsProvider
            existing.items = items
            existing.palette = palette
            existing.style = style
            existing.onDismiss = onDismiss
            existing.backdrop = backdrop
            existing.width = width
            existing.anchorCornerDp = anchorCornerDp
            existing.anchorIcon = anchorIcon
            existing.anchorIconSize = anchorIconSize
            existing.anchorIconTint = anchorIconTint
            existing.anchorContent = anchorContent
            existing.anchorPortal = anchorPortal
            existing.tintOverride = tintOverride
            existing.anchorTintOverride = anchorTintOverride
            existing.isDockAnchorOverride = isDockAnchorOverride
            existing.saturationOverride = saturationOverride
            existing.brightnessOverride = brightnessOverride
            existing.textShadow = textShadow
            existing.placement = placement
            existing.opening = opening
            existing.anchorGapDp = anchorGapDp
            existing.bottomClearanceDp = bottomClearanceDp
            existing.neckAnchorCenterXInRoot = neckAnchorCenterXInRoot
            existing.onPresentingChanged = onPresentingChanged
            existing.onOrbVisibilityChanged = onOrbVisibilityChanged
            existing.onTargetBoundsChanged = onTargetBoundsChanged
            existing.preBlurredBackdrops = preBlurredBackdrops
            existing.preBlurredLayers = preBlurredLayers
            if (visible && items.isNotEmpty()) {
                existing.nearRestForEviction = false
                evictClosingAtSameAnchor(token, existing.anchorBoundsInRoot, existing.closeAnchorBoundsInRoot)
                onPresentingChanged?.invoke(true)
                onOrbVisibilityChanged?.invoke(if (keepRealAnchor) 1f else 0f)
            }
        } else if (visible && items.isNotEmpty()) {
            evictClosingAtSameAnchor(token, anchorBoundsInRoot, closeAnchorBoundsInRoot)
            onPresentingChanged?.invoke(true)
            // When VitroPopoverOverlayHost is mounted, defer hiding the real resting anchor until
            // VitroGlassPopoverMenuCore actually enters composition on the next frame so there is
            // never a 1-frame blank hole where neither the capsule nor the overlay draws.
            if (!hostAttached) {
                onOrbVisibilityChanged?.invoke(if (keepRealAnchor) 1f else 0f)
            }
            entries.add(
                VitroPopoverEntry(
                    token = token,
                    visible = true,
                    anchorBoundsInRoot = anchorBoundsInRoot,
                    closeAnchorBoundsInRoot = closeAnchorBoundsInRoot?.takeIf { it != Rect.Zero },
                    liveAnchorBoundsProvider = liveAnchorBoundsProvider,
                    items = items,
                    palette = palette,
                    style = style,
                    onDismiss = onDismiss,
                    backdrop = backdrop,
                    width = width,
                    anchorCornerDp = anchorCornerDp,
                    anchorIcon = anchorIcon,
                    anchorIconSize = anchorIconSize,
                    anchorIconTint = anchorIconTint,
                    anchorContent = anchorContent,
                    anchorPortal = anchorPortal,
                    tintOverride = tintOverride,
                    anchorTintOverride = anchorTintOverride,
                    isDockAnchorOverride = isDockAnchorOverride,
                    saturationOverride = saturationOverride,
                    brightnessOverride = brightnessOverride,
                    textShadow = textShadow,
                    placement = placement,
                    opening = opening,
                    anchorGapDp = anchorGapDp,
                    bottomClearanceDp = bottomClearanceDp,
                    neckAnchorCenterXInRoot = neckAnchorCenterXInRoot,
                    onPresentingChanged = onPresentingChanged,
                    onOrbVisibilityChanged = onOrbVisibilityChanged,
                    onTargetBoundsChanged = onTargetBoundsChanged,
                    preBlurredBackdrops = preBlurredBackdrops,
                    preBlurredLayers = preBlurredLayers,
                ),
            )
        } else if (!visible) {
            onOrbVisibilityChanged?.invoke(1f)
            onPresentingChanged?.invoke(false)
        }
    }

    internal fun remove(token: Any) {
        entries.filter { it.token === token }.forEach { entry ->
            entry.onOrbVisibilityChanged?.invoke(1f)
            entry.onPresentingChanged?.invoke(false)
        }
        entries.removeAll { it.token === token }
    }

    internal fun settleIfClosed(token: Any) {
        val entry = entries.firstOrNull { it.token === token } ?: return
        if (!entry.visible) {
            entry.onOrbVisibilityChanged?.invoke(1f)
            entry.onPresentingChanged?.invoke(false)
            entries.remove(entry)
        }
    }

    internal fun upsertPanel(
        token: Any,
        visible: Boolean,
        anchorBoundsInRoot: Rect?,
        closeAnchorBoundsInRoot: Rect? = null,
        palette: AppPalette,
        style: ReadingStyle,
        onDismiss: () -> Unit,
        backdrop: GlassBackdrop?,
        width: Dp,
        horizontalMarginDp: Dp,
        bottomClearanceDp: Dp,
        anchorCornerDp: Dp,
        panelCornerDp: Dp,
        opening: LiquidGlassPopupOpening = LiquidGlassPopupOpening.Grow,
        anchorGapDp: Dp = 10.dp,
        neckAnchorCenterXInRoot: Float? = null,
        anchorContent: (@Composable () -> Unit)? = null,
        anchorPortal: PopoverAnchorPortal? = null,
        tintOverride: Color,
        anchorTintOverride: Color = Color.Unspecified,
        scrimAlpha: Float = 0f,
        wrapContentWidth: Boolean = false,
        thickBlurScale: Float = 1f,
        onPresentingChanged: ((Boolean) -> Unit)?,
        onOrbVisibilityChanged: ((Float) -> Unit)?,
        preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop> = emptyList(),
        preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer> = emptyList(),
        content: @Composable () -> Unit,
    ) {
        val keepRealAnchor = opening == LiquidGlassPopupOpening.DetachedPop ||
            (opening == LiquidGlassPopupOpening.Stretch && preBlurredBackdrops.isEmpty())
        val existing = panelEntries.firstOrNull { it.token === token }
        if (existing != null) {
            existing.visible = visible
            if (anchorBoundsInRoot != null && anchorBoundsInRoot != Rect.Zero) {
                existing.anchorBoundsInRoot = anchorBoundsInRoot
            }
            existing.closeAnchorBoundsInRoot = closeAnchorBoundsInRoot?.takeIf { it != Rect.Zero }
            existing.palette = palette
            existing.style = style
            existing.onDismiss = onDismiss
            existing.backdrop = backdrop
            existing.width = width
            existing.horizontalMarginDp = horizontalMarginDp
            existing.bottomClearanceDp = bottomClearanceDp
            existing.anchorCornerDp = anchorCornerDp
            existing.panelCornerDp = panelCornerDp
            existing.opening = opening
            existing.anchorGapDp = anchorGapDp
            existing.neckAnchorCenterXInRoot = neckAnchorCenterXInRoot
            existing.anchorContent = anchorContent
            existing.anchorPortal = anchorPortal
            existing.tintOverride = tintOverride
            existing.anchorTintOverride = anchorTintOverride
            existing.scrimAlpha = scrimAlpha
            existing.wrapContentWidth = wrapContentWidth
            existing.thickBlurScale = thickBlurScale
            existing.onPresentingChanged = onPresentingChanged
            existing.onOrbVisibilityChanged = onOrbVisibilityChanged
            existing.preBlurredBackdrops = preBlurredBackdrops
            existing.preBlurredLayers = preBlurredLayers
            existing.content = content
            if (visible) {
                existing.nearRestForEviction = false
                evictClosingAtSameAnchor(token, existing.anchorBoundsInRoot, existing.closeAnchorBoundsInRoot)
                onPresentingChanged?.invoke(true)
                onOrbVisibilityChanged?.invoke(if (keepRealAnchor) 1f else 0f)
            }
        } else if (visible) {
            evictClosingAtSameAnchor(token, anchorBoundsInRoot, closeAnchorBoundsInRoot)
            onPresentingChanged?.invoke(true)
            if (!hostAttached) {
                onOrbVisibilityChanged?.invoke(if (keepRealAnchor) 1f else 0f)
            }
            panelEntries.add(
                VitroMorphingPanelEntry(
                    token = token,
                    visible = true,
                    anchorBoundsInRoot = anchorBoundsInRoot,
                    closeAnchorBoundsInRoot = closeAnchorBoundsInRoot?.takeIf { it != Rect.Zero },
                    palette = palette,
                    style = style,
                    onDismiss = onDismiss,
                    backdrop = backdrop,
                    width = width,
                    horizontalMarginDp = horizontalMarginDp,
                    bottomClearanceDp = bottomClearanceDp,
                    anchorCornerDp = anchorCornerDp,
                    panelCornerDp = panelCornerDp,
                    opening = opening,
                    anchorGapDp = anchorGapDp,
                    neckAnchorCenterXInRoot = neckAnchorCenterXInRoot,
                    anchorContent = anchorContent,
                    anchorPortal = anchorPortal,
                    tintOverride = tintOverride,
                    anchorTintOverride = anchorTintOverride,
                    scrimAlpha = scrimAlpha,
                    wrapContentWidth = wrapContentWidth,
                    thickBlurScale = thickBlurScale,
                    onPresentingChanged = onPresentingChanged,
                    onOrbVisibilityChanged = onOrbVisibilityChanged,
                    preBlurredBackdrops = preBlurredBackdrops,
                    preBlurredLayers = preBlurredLayers,
                    content = content,
                ),
            )
        } else {
            onOrbVisibilityChanged?.invoke(1f)
            onPresentingChanged?.invoke(false)
        }
    }

    internal fun removePanel(token: Any) {
        panelEntries.filter { it.token === token }.forEach { entry ->
            entry.onOrbVisibilityChanged?.invoke(1f)
            entry.onPresentingChanged?.invoke(false)
        }
        panelEntries.removeAll { it.token === token }
    }

    internal fun settlePanelIfClosed(token: Any) {
        val entry = panelEntries.firstOrNull { it.token === token } ?: return
        if (!entry.visible) {
            entry.onOrbVisibilityChanged?.invoke(1f)
            entry.onPresentingChanged?.invoke(false)
            panelEntries.remove(entry)
        }
    }
}

@Composable
fun rememberVitroPopoverHostState(): VitroPopoverHostState =
    remember { VitroPopoverHostState() }

val LocalVitroPopoverHost = staticCompositionLocalOf<VitroPopoverHostState?> { null }

/**
 * 根级 Vitro Popover 叠加宿主：必须放置在 `.glassBackdrop(rootBackdrop)` 容器之外的顶层 `Box` 中。
 */
@Composable
fun VitroPopoverOverlayHost(
    hostState: VitroPopoverHostState,
    fallbackBackdrop: GlassBackdrop? = null,
) {
    DisposableEffect(hostState) {
        hostState.hostAttached = true
        onDispose {
            hostState.hostAttached = false
        }
    }
    val entries = hostState.entries
    val panelEntries = hostState.panelEntries
    val hostCoordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(69f)
            .onGloballyPositioned { coords -> hostCoordsHolder[0] = coords },
    ) {
        if (entries.isEmpty() && panelEntries.isEmpty()) return@Box
        val liveHostOriginInRoot = hostCoordsHolder[0]
            ?.takeIf { it.isAttached }
            ?.positionInRoot()
            ?: Offset.Zero
        for (entry in entries) {
            key(entry.token) {
                val rootPreBlurs = LocalPreBlurredVitroBackdrops.current
                val rootPreLayers = LocalPreBlurredVitroLayers.current
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalPreBlurredVitroBackdrops provides (if (entry.preBlurredBackdrops.isNotEmpty()) entry.preBlurredBackdrops else rootPreBlurs),
                    LocalPreBlurredVitroLayers provides (if (entry.preBlurredLayers.isNotEmpty()) entry.preBlurredLayers else rootPreLayers),
                ) {
                    VitroGlassPopoverMenuCore(
                        visible = entry.visible,
                        anchorBoundsInRoot = entry.anchorBoundsInRoot,
                        closeAnchorBoundsInRoot = entry.closeAnchorBoundsInRoot,
                        liveAnchorBoundsProvider = entry.liveAnchorBoundsProvider,
                        initialOverlayOriginInRoot = liveHostOriginInRoot,
                        items = entry.items,
                        palette = entry.palette,
                        readingStyle = entry.style,
                        onDismiss = entry.onDismiss,
                        backdrop = entry.backdrop ?: fallbackBackdrop ?: LocalVitroBackdrop.current,
                        width = entry.width,
                        anchorCornerDp = entry.anchorCornerDp,
                        anchorIcon = entry.anchorIcon,
                        anchorIconSize = entry.anchorIconSize,
                        anchorIconTint = entry.anchorIconTint,
                        anchorContent = entry.anchorContent,
                        anchorPortal = entry.anchorPortal,
                        tintOverride = entry.tintOverride,
                        anchorTintOverride = entry.anchorTintOverride,
                        isDockAnchorOverride = entry.isDockAnchorOverride,
                        saturationOverride = entry.saturationOverride,
                        brightnessOverride = entry.brightnessOverride,
                        textShadow = entry.textShadow,
                        placement = entry.placement,
                        opening = entry.opening,
                        anchorGapDp = entry.anchorGapDp,
                        bottomClearanceDp = entry.bottomClearanceDp,
                        neckAnchorCenterXInRoot = entry.neckAnchorCenterXInRoot,
                        animateOnEnter = true,
                        onPresentingChanged = entry.onPresentingChanged,
                        onOrbVisibilityChanged = entry.onOrbVisibilityChanged,
                        onTargetBoundsChanged = { rect ->
                            entry.lastTargetBoundsInRoot = rect
                            entry.onTargetBoundsChanged?.invoke(rect)
                        },
                        onNearRestChanged = { entry.nearRestForEviction = it },
                        onSettled = { hostState.settleIfClosed(entry.token) },
                    )
                }
            }
        }
        for (panel in panelEntries) {
            key(panel.token) {
                val rootPreBlurs = LocalPreBlurredVitroBackdrops.current
                val rootPreLayers = LocalPreBlurredVitroLayers.current
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalPreBlurredVitroBackdrops provides (if (panel.preBlurredBackdrops.isNotEmpty()) panel.preBlurredBackdrops else rootPreBlurs),
                    LocalPreBlurredVitroLayers provides (if (panel.preBlurredLayers.isNotEmpty()) panel.preBlurredLayers else rootPreLayers),
                ) {
                    VitroGlassMorphingPanelCore(
                        visible = panel.visible,
                        anchorBoundsInRoot = panel.anchorBoundsInRoot,
                        closeAnchorBoundsInRoot = panel.closeAnchorBoundsInRoot,
                        palette = panel.palette,
                        readingStyle = panel.style,
                        onDismiss = panel.onDismiss,
                        backdrop = panel.backdrop ?: fallbackBackdrop ?: LocalVitroBackdrop.current,
                        width = panel.width,
                        horizontalMarginDp = panel.horizontalMarginDp,
                        bottomClearanceDp = panel.bottomClearanceDp,
                        anchorCornerDp = panel.anchorCornerDp,
                        panelCornerDp = panel.panelCornerDp,
                        opening = panel.opening,
                        anchorGapDp = panel.anchorGapDp,
                        neckAnchorCenterXInRoot = panel.neckAnchorCenterXInRoot,
                        anchorContent = panel.anchorContent,
                        anchorPortal = panel.anchorPortal,
                        tintOverride = panel.tintOverride,
                        anchorTintOverride = panel.anchorTintOverride,
                        scrimAlpha = panel.scrimAlpha,
                        wrapContentWidth = panel.wrapContentWidth,
                        thickBlurScale = panel.thickBlurScale,
                        animateOnEnter = true,
                        onPresentingChanged = panel.onPresentingChanged,
                        onOrbVisibilityChanged = panel.onOrbVisibilityChanged,
                        onNearRestChanged = { panel.nearRestForEviction = it },
                        onSettled = { hostState.settlePanelIfClosed(panel.token) },
                        content = panel.content,
                    )
                }
            }
        }
    }
}

/**
 * YumeBox Vitro-Safe 窗内展开液态玻璃 Popover 菜单：
 * - 严禁使用 PopupWindow / DropdownMenu（避免跨 Window 破坏 Vitro Backdrop 坐标与模糊共享）；
 * - 当 `LocalVitroPopoverHost.current != null` 时自动委托到 Backdrop 外部的 `VitroPopoverOverlayHost` 绘制，
 *   避免 Vitro `drawInsidePanes()` 将玻璃面板覆盖到菜单文字上方；
 * - 严禁对 `.glassEffect` 节点施加 `graphicsLayer` 缩放/平移，通过 `Layout` 驱动宽/高/位置/圆角展开；
 * - 仅对预测量内层选项 `Column` 与退场按钮图标拷贝施加轻量级过渡 + 淡入淡出。
 */
@Composable
fun VitroGlassPopoverMenu(
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    items: List<VitroGlassPopoverItem>,
    palette: AppPalette,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    width: Dp = 204.dp,
    anchorCornerDp: Dp = 22.dp,
    anchorIcon: ImageVector? = null,
    anchorIconSize: Dp = 20.dp,
    anchorIconTint: Color = Color.Unspecified,
    anchorContent: (@Composable () -> Unit)? = null,
    anchorPortal: PopoverAnchorPortal? = null,
    tintOverride: Color = Color.Unspecified,
    anchorTintOverride: Color = Color.Unspecified,
    isDockAnchorOverride: Boolean? = null,
    saturationOverride: Float = Float.NaN,
    brightnessOverride: Float = Float.NaN,
    textShadow: Shadow? = null,
    placement: VitroPopoverPlacement = VitroPopoverPlacement.CoverAnchor,
    opening: LiquidGlassPopupOpening = LiquidGlassPopupOpening.Grow,
    anchorGapDp: Dp = 8.dp,
    bottomClearanceDp: Dp = 0.dp,
    neckAnchorCenterXInRoot: Float? = null,
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
    onTargetBoundsChanged: ((Rect) -> Unit)? = null,
    liveAnchorBoundsProvider: (() -> Rect?)? = null,
    closeAnchorBoundsInRoot: Rect? = null,
) {
    val readingStyle = LocalReadingStyle.current
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val preBlurredLayers = LocalPreBlurredVitroLayers.current
    val host = LocalVitroPopoverHost.current
    if (host != null) {
        val token = remember { Any() }
        SideEffect {
            host.upsert(
                token = token,
                visible = visible,
                anchorBoundsInRoot = anchorBoundsInRoot,
                closeAnchorBoundsInRoot = closeAnchorBoundsInRoot,
                liveAnchorBoundsProvider = liveAnchorBoundsProvider,
                items = items,
                palette = palette,
                style = readingStyle,
                onDismiss = onDismiss,
                backdrop = backdrop,
                width = width,
                anchorCornerDp = anchorCornerDp,
                anchorIcon = anchorIcon,
                anchorIconSize = anchorIconSize,
                anchorIconTint = anchorIconTint,
                anchorContent = anchorContent,
                anchorPortal = anchorPortal,
                tintOverride = tintOverride,
                anchorTintOverride = anchorTintOverride,
                isDockAnchorOverride = isDockAnchorOverride,
                saturationOverride = saturationOverride,
                brightnessOverride = brightnessOverride,
                textShadow = textShadow,
                placement = placement,
                opening = opening,
                anchorGapDp = anchorGapDp,
                bottomClearanceDp = bottomClearanceDp,
                neckAnchorCenterXInRoot = neckAnchorCenterXInRoot,
                onPresentingChanged = onPresentingChanged,
                onOrbVisibilityChanged = onOrbVisibilityChanged,
                onTargetBoundsChanged = onTargetBoundsChanged,
                preBlurredBackdrops = preBlurredBackdrops,
                preBlurredLayers = preBlurredLayers,
            )
        }
        DisposableEffect(host, token) {
            onDispose {
                host.remove(token)
            }
        }
        return
    }

    VitroGlassPopoverMenuCore(
        visible = visible,
        anchorBoundsInRoot = anchorBoundsInRoot,
        closeAnchorBoundsInRoot = closeAnchorBoundsInRoot,
        liveAnchorBoundsProvider = liveAnchorBoundsProvider,
        items = items,
        palette = palette,
        readingStyle = readingStyle,
        onDismiss = onDismiss,
        backdrop = backdrop,
        width = width,
        anchorCornerDp = anchorCornerDp,
        anchorIcon = anchorIcon,
        anchorIconSize = anchorIconSize,
        anchorIconTint = anchorIconTint,
        anchorContent = anchorContent,
        anchorPortal = anchorPortal,
        tintOverride = tintOverride,
        anchorTintOverride = anchorTintOverride,
        isDockAnchorOverride = isDockAnchorOverride,
        saturationOverride = saturationOverride,
        brightnessOverride = brightnessOverride,
        textShadow = textShadow,
        placement = placement,
        opening = opening,
        anchorGapDp = anchorGapDp,
        bottomClearanceDp = bottomClearanceDp,
        neckAnchorCenterXInRoot = neckAnchorCenterXInRoot,
        animateOnEnter = false,
        onPresentingChanged = onPresentingChanged,
        onOrbVisibilityChanged = onOrbVisibilityChanged,
        onTargetBoundsChanged = onTargetBoundsChanged,
        onSettled = null,
    )
}
