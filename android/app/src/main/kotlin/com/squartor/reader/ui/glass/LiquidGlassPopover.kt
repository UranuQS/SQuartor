package com.squartor.reader.ui.glass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassEffectState
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * 根级 Vitro Popover 浮层宿主状态：将嵌套在 `.glassBackdrop(...)` 内部的 Popover 菜单
 * 安全提升到 Backdrop 容器外部绘制，彻底避免 Vitro `drawInsidePanes()` 自引遮挡与 GPU stalls。
 */
@Stable
class VitroPopoverHostState internal constructor() {
    internal val entries = mutableStateListOf<VitroPopoverEntry>()
    internal val panelEntries = mutableStateListOf<VitroMorphingPanelEntry>()

    internal fun upsert(
        token: Any,
        visible: Boolean,
        anchorBoundsInRoot: Rect?,
        items: List<VitroGlassPopoverItem>,
        palette: AppPalette,
        style: ReadingStyle,
        onDismiss: () -> Unit,
        backdrop: GlassBackdrop?,
        width: Dp,
        anchorCornerDp: Dp,
        anchorIcon: ImageVector?,
        anchorIconSize: Dp,
        anchorContent: (@Composable () -> Unit)? = null,
        tintOverride: Color = Color.Unspecified,
        saturationOverride: Float = Float.NaN,
        textShadow: Shadow? = null,
        placement: VitroPopoverPlacement = VitroPopoverPlacement.CoverAnchor,
        anchorGapDp: Dp = 8.dp,
        bottomClearanceDp: Dp = 0.dp,
        onPresentingChanged: ((Boolean) -> Unit)?,
        onOrbVisibilityChanged: ((Float) -> Unit)?,
        preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop> = emptyList(),
        preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer> = emptyList(),
    ) {
        val existing = entries.firstOrNull { it.token === token }
        if (existing != null) {
            existing.visible = visible
            if (anchorBoundsInRoot != null && anchorBoundsInRoot != Rect.Zero) {
                existing.anchorBoundsInRoot = anchorBoundsInRoot
            }
            existing.items = items
            existing.palette = palette
            existing.style = style
            existing.onDismiss = onDismiss
            existing.backdrop = backdrop
            existing.width = width
            existing.anchorCornerDp = anchorCornerDp
            existing.anchorIcon = anchorIcon
            existing.anchorIconSize = anchorIconSize
            existing.anchorContent = anchorContent
            existing.tintOverride = tintOverride
            existing.saturationOverride = saturationOverride
            existing.textShadow = textShadow
            existing.placement = placement
            existing.anchorGapDp = anchorGapDp
            existing.bottomClearanceDp = bottomClearanceDp
            existing.onPresentingChanged = onPresentingChanged
            existing.onOrbVisibilityChanged = onOrbVisibilityChanged
            existing.preBlurredBackdrops = preBlurredBackdrops
            existing.preBlurredLayers = preBlurredLayers
            if (visible && items.isNotEmpty()) {
                onPresentingChanged?.invoke(true)
                onOrbVisibilityChanged?.invoke(0f)
            }
        } else if (visible && items.isNotEmpty()) {
            onPresentingChanged?.invoke(true)
            onOrbVisibilityChanged?.invoke(0f)
            entries.add(
                VitroPopoverEntry(
                    token = token,
                    visible = true,
                    anchorBoundsInRoot = anchorBoundsInRoot,
                    items = items,
                    palette = palette,
                    style = style,
                    onDismiss = onDismiss,
                    backdrop = backdrop,
                    width = width,
                    anchorCornerDp = anchorCornerDp,
                    anchorIcon = anchorIcon,
                    anchorIconSize = anchorIconSize,
                    anchorContent = anchorContent,
                    tintOverride = tintOverride,
                    saturationOverride = saturationOverride,
                    textShadow = textShadow,
                    placement = placement,
                    anchorGapDp = anchorGapDp,
                    bottomClearanceDp = bottomClearanceDp,
                    onPresentingChanged = onPresentingChanged,
                    onOrbVisibilityChanged = onOrbVisibilityChanged,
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
        palette: AppPalette,
        style: ReadingStyle,
        onDismiss: () -> Unit,
        backdrop: GlassBackdrop?,
        width: Dp,
        horizontalMarginDp: Dp,
        bottomClearanceDp: Dp,
        anchorCornerDp: Dp,
        panelCornerDp: Dp,
        anchorContent: (@Composable () -> Unit)? = null,
        tintOverride: Color,
        scrimAlpha: Float = 0f,
        onPresentingChanged: ((Boolean) -> Unit)?,
        onOrbVisibilityChanged: ((Float) -> Unit)?,
        content: @Composable () -> Unit,
    ) {
        val existing = panelEntries.firstOrNull { it.token === token }
        if (existing != null) {
            existing.visible = visible
            if (anchorBoundsInRoot != null && anchorBoundsInRoot != Rect.Zero) {
                existing.anchorBoundsInRoot = anchorBoundsInRoot
            }
            existing.palette = palette
            existing.style = style
            existing.onDismiss = onDismiss
            existing.backdrop = backdrop
            existing.width = width
            existing.horizontalMarginDp = horizontalMarginDp
            existing.bottomClearanceDp = bottomClearanceDp
            existing.anchorCornerDp = anchorCornerDp
            existing.panelCornerDp = panelCornerDp
            existing.anchorContent = anchorContent
            existing.tintOverride = tintOverride
            existing.scrimAlpha = scrimAlpha
            existing.onPresentingChanged = onPresentingChanged
            existing.onOrbVisibilityChanged = onOrbVisibilityChanged
            existing.content = content
            if (visible) {
                onPresentingChanged?.invoke(true)
                onOrbVisibilityChanged?.invoke(0f)
            }
        } else if (visible) {
            onPresentingChanged?.invoke(true)
            panelEntries.add(
                VitroMorphingPanelEntry(
                    token = token,
                    visible = true,
                    anchorBoundsInRoot = anchorBoundsInRoot,
                    palette = palette,
                    style = style,
                    onDismiss = onDismiss,
                    backdrop = backdrop,
                    width = width,
                    horizontalMarginDp = horizontalMarginDp,
                    bottomClearanceDp = bottomClearanceDp,
                    anchorCornerDp = anchorCornerDp,
                    panelCornerDp = panelCornerDp,
                    anchorContent = anchorContent,
                    tintOverride = tintOverride,
                    scrimAlpha = scrimAlpha,
                    onPresentingChanged = onPresentingChanged,
                    onOrbVisibilityChanged = onOrbVisibilityChanged,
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
    val entries = hostState.entries
    val panelEntries = hostState.panelEntries
    if (entries.isEmpty() && panelEntries.isEmpty()) return

    Box(modifier = Modifier.fillMaxSize().graphicsLayer()) {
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
                        items = entry.items,
                        palette = entry.palette,
                        readingStyle = entry.style,
                        onDismiss = entry.onDismiss,
                        backdrop = entry.backdrop ?: fallbackBackdrop ?: LocalVitroBackdrop.current,
                        width = entry.width,
                        anchorCornerDp = entry.anchorCornerDp,
                        anchorIcon = entry.anchorIcon,
                        anchorIconSize = entry.anchorIconSize,
                        anchorContent = entry.anchorContent,
                        tintOverride = entry.tintOverride,
                        saturationOverride = entry.saturationOverride,
                        textShadow = entry.textShadow,
                        placement = entry.placement,
                        anchorGapDp = entry.anchorGapDp,
                        bottomClearanceDp = entry.bottomClearanceDp,
                        animateOnEnter = true,
                        onPresentingChanged = entry.onPresentingChanged,
                        onOrbVisibilityChanged = entry.onOrbVisibilityChanged,
                        onSettled = { hostState.settleIfClosed(entry.token) },
                    )
                }
            }
        }
        for (panel in panelEntries) {
            key(panel.token) {
                VitroGlassMorphingPanelCore(
                    visible = panel.visible,
                    anchorBoundsInRoot = panel.anchorBoundsInRoot,
                    palette = panel.palette,
                    readingStyle = panel.style,
                    onDismiss = panel.onDismiss,
                    backdrop = panel.backdrop ?: fallbackBackdrop ?: LocalVitroBackdrop.current,
                    width = panel.width,
                    horizontalMarginDp = panel.horizontalMarginDp,
                    bottomClearanceDp = panel.bottomClearanceDp,
                    anchorCornerDp = panel.anchorCornerDp,
                    panelCornerDp = panel.panelCornerDp,
                    anchorContent = panel.anchorContent,
                    tintOverride = panel.tintOverride,
                    scrimAlpha = panel.scrimAlpha,
                    animateOnEnter = true,
                    onPresentingChanged = panel.onPresentingChanged,
                    onOrbVisibilityChanged = panel.onOrbVisibilityChanged,
                    onSettled = { hostState.settlePanelIfClosed(panel.token) },
                    content = panel.content,
                )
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
    anchorContent: (@Composable () -> Unit)? = null,
    tintOverride: Color = Color.Unspecified,
    saturationOverride: Float = Float.NaN,
    textShadow: Shadow? = null,
    placement: VitroPopoverPlacement = VitroPopoverPlacement.CoverAnchor,
    anchorGapDp: Dp = 8.dp,
    bottomClearanceDp: Dp = 0.dp,
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
) {
    val readingStyle = LocalReadingStyle.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val effectiveBackdrop = if (surfaceMaterial.usesRealtimeBackdrop) backdrop else null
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
                items = items,
                palette = palette,
                style = readingStyle,
                onDismiss = onDismiss,
                backdrop = effectiveBackdrop,
                width = width,
                anchorCornerDp = anchorCornerDp,
                anchorIcon = anchorIcon,
                anchorIconSize = anchorIconSize,
                anchorContent = anchorContent,
                tintOverride = tintOverride,
                saturationOverride = saturationOverride,
                textShadow = textShadow,
                placement = placement,
                anchorGapDp = anchorGapDp,
                bottomClearanceDp = bottomClearanceDp,
                onPresentingChanged = onPresentingChanged,
                onOrbVisibilityChanged = onOrbVisibilityChanged,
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
        items = items,
        palette = palette,
        readingStyle = readingStyle,
        onDismiss = onDismiss,
        backdrop = effectiveBackdrop,
        width = width,
        anchorCornerDp = anchorCornerDp,
        anchorIcon = anchorIcon,
        anchorIconSize = anchorIconSize,
        anchorContent = anchorContent,
        tintOverride = tintOverride,
        saturationOverride = saturationOverride,
        textShadow = textShadow,
        placement = placement,
        anchorGapDp = anchorGapDp,
        bottomClearanceDp = bottomClearanceDp,
        animateOnEnter = false,
        onPresentingChanged = onPresentingChanged,
        onOrbVisibilityChanged = onOrbVisibilityChanged,
        onSettled = null,
    )
}

@Composable
private fun VitroGlassPopoverMenuCore(
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    items: List<VitroGlassPopoverItem>,
    palette: AppPalette,
    readingStyle: ReadingStyle,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop?,
    width: Dp,
    anchorCornerDp: Dp,
    anchorIcon: ImageVector?,
    anchorIconSize: Dp,
    anchorContent: (@Composable () -> Unit)? = null,
    tintOverride: Color = Color.Unspecified,
    saturationOverride: Float = Float.NaN,
    textShadow: Shadow? = null,
    placement: VitroPopoverPlacement = VitroPopoverPlacement.CoverAnchor,
    anchorGapDp: Dp = 8.dp,
    bottomClearanceDp: Dp = 0.dp,
    animateOnEnter: Boolean,
    onPresentingChanged: ((Boolean) -> Unit)?,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
    onSettled: (() -> Unit)?,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnPresentingChanged by rememberUpdatedState(onPresentingChanged)
    val currentOnOrbVisibilityChanged by rememberUpdatedState(onOrbVisibilityChanged)

    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var overlaySizePx by remember { mutableStateOf(Size.Zero) }
    var lastValidAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    if (anchorBoundsInRoot != null && anchorBoundsInRoot != Rect.Zero) {
        lastValidAnchorBounds = anchorBoundsInRoot
    }

    val springs = rememberVitroPopoverMorphSprings(
        visible = visible,
        animateOnEnter = animateOnEnter,
        labelPrefix = "vitroPopover",
    )
    var closingSettledOut by remember { mutableStateOf(false) }
    if (visible) {
        closingSettledOut = false
    }
    val hasItemsState = rememberUpdatedState(items.isNotEmpty())
    val arrivedAtStart = springs.arrivedAtStart
    val isSettledClosed = springs.isSettledClosed
    // Keep active until closingSettledOut flips alongside onPresentingChanged(false)
    val active = items.isNotEmpty() && !closingSettledOut

    val hasBorderlessAnchor = anchorContent != null
    val isFromLargeOrbCore = anchorCornerDp > 25.dp
    if (active) {
        SideEffect {
            if (visible && items.isNotEmpty()) {
                currentOnPresentingChanged?.invoke(true)
                currentOnOrbVisibilityChanged?.invoke(0f)
            } else if (!visible && (items.isEmpty() || arrivedAtStart)) {
                currentOnOrbVisibilityChanged?.invoke(1f)
                currentOnPresentingChanged?.invoke(false)
            }
        }
        LaunchedEffect(visible, items.isEmpty(), arrivedAtStart, hasBorderlessAnchor, isFromLargeOrbCore) {
            snapshotFlow {
                springs.resolveOrbVisibilityFraction(
                    hasItems = hasItemsState.value,
                    hasBorderlessAnchor = hasBorderlessAnchor,
                    isFromLargeOrb = isFromLargeOrbCore,
                )
            }
                .distinctUntilChanged()
                .collect { frac ->
                    currentOnOrbVisibilityChanged?.invoke(frac)
                }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            currentOnOrbVisibilityChanged?.invoke(1f)
        }
    }

    LaunchedEffect(visible, arrivedAtStart, isSettledClosed, items.isEmpty()) {
        if (visible && items.isNotEmpty()) {
            currentOnPresentingChanged?.invoke(true)
            currentOnOrbVisibilityChanged?.invoke(0f)
        } else if (!visible && (items.isEmpty() || arrivedAtStart)) {
            currentOnOrbVisibilityChanged?.invoke(1f)
            currentOnPresentingChanged?.invoke(false)
            closingSettledOut = true
            onSettled?.invoke()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                if (pos != overlayOriginInRoot) {
                    overlayOriginInRoot = pos
                }
                val sz = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
                if (sz != overlaySizePx) {
                    overlaySizePx = sz
                }
            },
    ) {
        if (!active) return@Box

        val panelGeometry = remember { VitroPopoverPanelGeometry() }
        val glassState = if (backdrop != null) rememberGlassEffectState() else null
        val isLight = palette.isLight
        val isDark = !isLight
        val blurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
        val baseTintAlpha = ios27BaseTintAlpha(blurLevel, isDark)
        val powerSave = LocalPowerSaveMode.current
        val surfaceMaterial = LocalSurfaceMaterialMode.current
        val usingFallback = backdrop == null || powerSave || !surfaceMaterial.usesRealtimeBackdrop
        val isFromLargeOrb = anchorCornerDp > 25.dp
        val dockShadowCache = remember { Ios27DockElevationRenderCache() }
        val dockRimCache = remember { Ios27DockElevationRenderCache() }
        val dockLightRimBrush = rememberDockOpticalRimBrush(isDark = false)
        // Constant Glass material tint during morph so Vitro never rebuilds Glass/Shader per frame!
        val stablePopoverTint = remember(usingFallback, isDark, isFromLargeOrb, blurLevel, baseTintAlpha, tintOverride) {
            resolvePopoverStableTint(
                usingFallback = usingFallback,
                isDark = isDark,
                blurLevel = blurLevel,
                baseTintAlpha = baseTintAlpha,
                tintOverride = tintOverride,
            )
        }
        val view = LocalView.current
        val coroutineScope = rememberCoroutineScope()

        var expandedSubmenuIndex by remember { mutableStateOf<Int?>(null) }
        var lastExpandedParentIndex by remember { mutableIntStateOf(0) }
        var lastExpandedParentItem by remember { mutableStateOf<VitroGlassPopoverItem?>(null) }
        val activeExpandedItem = expandedSubmenuIndex?.let { items.getOrNull(it) }?.takeIf { it.subItems.isNotEmpty() }
        if (expandedSubmenuIndex != null && activeExpandedItem != null) {
            lastExpandedParentIndex = expandedSubmenuIndex!!
            lastExpandedParentItem = activeExpandedItem
        }
        BackHandler(enabled = visible) {
            if (expandedSubmenuIndex != null) {
                expandedSubmenuIndex = null
            } else {
                currentOnDismiss()
            }
        }
        val visibleRows = remember(items, expandedSubmenuIndex) {
            buildPopoverVisibleRows(items, expandedSubmenuIndex)
        }
        var parentColumnTopInRootPx by remember { mutableFloatStateOf(0f) }
        var childColumnTopInRootPx by remember { mutableFloatStateOf(0f) }
        val rowRootBoundsMap = remember { mutableMapOf<String, Pair<Float, Float>>() }
        val parentRowLocalBoundsMap = remember { mutableMapOf<String, Pair<Float, Float>>() }
        val panelLeftRef = remember { floatArrayOf(0f) }
        val panelTopRef = remember { floatArrayOf(0f) }
        val parentRectRef = remember { floatArrayOf(0f, 0f, 0f, 0f) } // left, top, w, h
        val childRectRef = remember { floatArrayOf(0f, 0f, 0f, 0f) } // left, top, w, h
        val childCutoutInParentRef = remember { floatArrayOf(0f, 0f, 0f, 0f) } // relLeft, relTop, w, h
        val parentCutoutPath = remember { Path() }
        val childCutCornerPx = with(density) { 24.dp.toPx() }

        fun rowLocalBounds(rowKey: String): Pair<Float, Float>? {
            if (rowKey.startsWith("p_")) {
                val local = parentRowLocalBoundsMap[rowKey]
                if (local != null && local.second > 1f) {
                    return local.first.coerceAtLeast(0f) to local.second
                }
            }
            val (rootY, h) = rowRootBoundsMap[rowKey] ?: return null
            val colTop = if (rowKey.startsWith("p_")) parentColumnTopInRootPx else childColumnTopInRootPx
            val localTop = rootY - colTop
            return if (localTop >= -2f && h > 1f) localTop.coerceAtLeast(0f) to h else null
        }

        var isMenuTouching by remember { mutableStateOf(false) }
        var menuOverlayPointer by remember { mutableStateOf(Offset.Unspecified) }
        var hoveredIndex by remember { mutableStateOf<Int?>(null) }
        val highlightAlphaAnim = remember { Animatable(0f) }
        val highlightTopAnim = remember { Animatable(0f) }
        val highlightHeightAnim = remember { Animatable(0f) }
        val dragPullX = remember { Animatable(0f) }
        val dragPullY = remember { Animatable(0f) }

        LaunchedEffect(expandedSubmenuIndex) {
            hoveredIndex = null
            highlightAlphaAnim.snapTo(0f)
        }
        LaunchedEffect(visible, items.size) {
            if (!visible) {
                expandedSubmenuIndex = null
                isMenuTouching = false
                hoveredIndex = null
                launch { highlightAlphaAnim.animateTo(0f, tween(durationMillis = 75)) }
                launch { dragPullX.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 520f)) }
                launch { dragPullY.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 520f)) }
            }
        }
        LaunchedEffect(hoveredIndex, isMenuTouching, visibleRows) {
            val idx = hoveredIndex
            val row = idx?.let { visibleRows.getOrNull(it) }
            val bounds = row?.let { rowLocalBounds(it.key) }
            if (isMenuTouching && bounds != null) {
                val (targetTop, targetHeight) = bounds
                val jumpImmediate = highlightAlphaAnim.value < 0.06f
                if (jumpImmediate) {
                    highlightTopAnim.snapTo(targetTop)
                    highlightHeightAnim.snapTo(targetHeight)
                } else {
                    launch {
                        highlightTopAnim.animateTo(targetTop, spring(dampingRatio = 0.80f, stiffness = 680f))
                    }
                    launch {
                        highlightHeightAnim.animateTo(targetHeight, spring(dampingRatio = 0.80f, stiffness = 680f))
                    }
                }
                highlightAlphaAnim.animateTo(1f, tween(durationMillis = 65))
            } else {
                highlightAlphaAnim.animateTo(0f, tween(durationMillis = 155))
            }
        }

        val marginPx = with(density) { 12.dp.toPx() }
        val targetWidthPx = with(density) { width.roundToPx().coerceAtLeast(120) }
        val fallbackAnchorPx = with(density) { 44.dp.toPx() }
        // Apple iOS 原生双卡层叠纵深展开（Stacked Cascade）
        val submenuShowTarget = visible && activeExpandedItem != null
        val cascadeProgressState = animateFloatAsState(
            targetValue = if (submenuShowTarget) 1f else 0f,
            animationSpec = if (submenuShowTarget) {
                spring(dampingRatio = 0.82f, stiffness = 420f, visibilityThreshold = 0.001f)
            } else if (!visible) {
                // Direct exit from Level 2: tuck child noticeably faster than parent collapse
                // so Level 2 vanishes cleanly into Level 1 before Level 1 lands on the Dock `+` orb.
                spring(dampingRatio = 0.90f, stiffness = 760f, visibilityThreshold = 0.001f)
            } else {
                // Critically damped on L2 collapse so cascadeProgress monotonically settles to 0f
                // without undershoot bouncing across the L1<->L2 header handoff threshold.
                spring(dampingRatio = 1.0f, stiffness = 560f, visibilityThreshold = 0.001f)
            },
            label = "popoverAppleStackedCascade",
        )
        val cascadeProgress = cascadeProgressState.value
        var exitedDirectlyFromChild by remember { mutableStateOf(false) }
        var prevVisibleForDirectExit by remember { mutableStateOf(visible) }
        val directExitStartRectRef = remember { arrayOfNulls<Rect>(1) }
        if (prevVisibleForDirectExit && !visible) {
            if (expandedSubmenuIndex != null || cascadeProgress > 0.003f) {
                exitedDirectlyFromChild = true
                directExitStartRectRef[0] = if (childRectRef[2] > 16f && childRectRef[3] > 16f) {
                    Rect(
                        left = childRectRef[0],
                        top = childRectRef[1],
                        right = childRectRef[0] + childRectRef[2],
                        bottom = childRectRef[1] + childRectRef[3],
                    )
                } else {
                    null
                }
            }
        } else if (!prevVisibleForDirectExit && visible) {
            exitedDirectlyFromChild = false
            directExitStartRectRef[0] = null
        }
        prevVisibleForDirectExit = visible
        if (visible && exitedDirectlyFromChild) {
            exitedDirectlyFromChild = false
            directExitStartRectRef[0] = null
        }
        val submenuDisplayItem = activeExpandedItem ?: lastExpandedParentItem
        val isDirectExitingFromChild = !visible && exitedDirectlyFromChild && submenuDisplayItem != null
        val mountChildGlassPane = submenuDisplayItem != null && (
            submenuShowTarget ||
                (visible && cascadeProgress > 0.003f) ||
                (isDirectExitingFromChild && cascadeProgress > 0.16f && springs.boundsT() > 0.22f)
            )
        val mountChildContent = submenuDisplayItem != null && (
            mountChildGlassPane || (isDirectExitingFromChild && cascadeProgress > 0.16f && springs.boundsT() > 0.22f)
            )
        val childDirectExitFade: () -> Float = {
            if (isDirectExitingFromChild) {
                val pNow = ((cascadeProgressState.value - 0.18f) / 0.50f).coerceIn(0f, 1f)
                val bNow = ((springs.boundsT() - 0.30f) / 0.45f).coerceIn(0f, 1f)
                (pNow * bNow).coerceIn(0f, 1f)
            } else {
                1f
            }
        }
        val childGlassState = if (backdrop != null) rememberGlassEffectState() else null
        val childDockShadowCache = remember { Ios27DockElevationRenderCache() }
        val childDockRimCache = remember { Ios27DockElevationRenderCache() }
        val childCardShape = remember { RoundedCornerShape(24.dp) }
        val childCardCurHRef = remember { floatArrayOf(1f) }
        val hasLightInk = palette.text.luminance() > 0.5f

        val stableChildTint = remember(stablePopoverTint, isDark, tintOverride, usingFallback) {
            resolveChildSubmenuStableTint(stablePopoverTint, isDark, tintOverride, usingFallback)
        }
        val childOpticalRimBrush = remember(isDark, hasLightInk) {
            createPopoverChildOpticalRimBrush(isDark, hasLightInk)
        }
        val parentLocalPointerProvider: () -> Offset = {
            if (menuOverlayPointer != Offset.Unspecified && !submenuShowTarget) {
                Offset(
                    x = menuOverlayPointer.x - (parentRectRef[0] + dragPullX.value),
                    y = menuOverlayPointer.y - (parentRectRef[1] + dragPullY.value),
                )
            } else {
                Offset.Unspecified
            }
        }
        val childLocalPointerProvider: () -> Offset = {
            if (menuOverlayPointer != Offset.Unspecified && submenuShowTarget) {
                Offset(
                    x = menuOverlayPointer.x - (childRectRef[0] + dragPullX.value),
                    y = menuOverlayPointer.y - (childRectRef[1] + dragPullY.value),
                )
            } else {
                Offset.Unspecified
            }
        }
        val dynamicGlassShape = rememberDynamicPopoverGlassShape(
            anchorCornerDp = anchorCornerDp,
            targetCornerDp = 24.dp,
            boundsTProvider = { springs.boundsT() },
        )
        val dividerColor = palette.text.copy(alpha = if (isLight && !hasLightInk) 0.08f else 0.14f)
        val backHeaderDividerColor = palette.text.copy(alpha = if (isLight && !hasLightInk) 0.12f else 0.18f)

        Layout(
            modifier = Modifier
                .fillMaxSize()
                .popoverMenuPointerInteraction(
                    visible = visible,
                    items = items,
                    visibleRows = visibleRows,
                    expandedSubmenuIndex = expandedSubmenuIndex,
                    density = density,
                    haptics = haptics,
                    view = view,
                    coroutineScope = coroutineScope,
                    parentRectRef = parentRectRef,
                    childRectRef = childRectRef,
                    dragPullX = dragPullX,
                    dragPullY = dragPullY,
                    resolveHoveredRow = { overlayPos, inChild ->
                        resolvePopoverHoveredRow(
                            overlayPos = overlayPos,
                            inChildCard = inChild,
                            visibleRows = visibleRows,
                            parentRectRef = parentRectRef,
                            childRectRef = childRectRef,
                            dragPullX = dragPullX.value,
                            dragPullY = dragPullY.value,
                            density = density,
                            rowLocalBounds = ::rowLocalBounds,
                        )
                    },
                    onPointerChanged = { menuOverlayPointer = it },
                    onTouchingChanged = { isMenuTouching = it },
                    onHoveredIndexChanged = { hoveredIndex = it },
                    onExpandedSubmenuIndexChanged = { expandedSubmenuIndex = it },
                    onDismiss = { currentOnDismiss() },
                ),
            content = {
                // [0] Parent L1 Vitro Liquid Glass pane
                val morphingBoundsState = remember(springs) {
                    derivedStateOf { springs.boundsT() < 0.94f }
                }
                val paneHiddenState = remember(isFromLargeOrb, hasBorderlessAnchor, springs) {
                    derivedStateOf {
                        (isFromLargeOrb || hasBorderlessAnchor) &&
                            springs.resolveSurfaceAlpha(
                                hasItems = hasItemsState.value,
                                hasBorderlessAnchor = hasBorderlessAnchor,
                                isFromLargeOrb = isFromLargeOrb,
                            ) <= 0.004f
                    }
                }
                VitroPopoverGlassPane(
                    modifier = Modifier
                        .drawWithContent {
                            // Read Compose snapshot states so L1's draw node invalidates live on every L2 animation/drag frame!
                            val cascadeP = cascadeProgressState.value.coerceIn(0f, 1f)
                            val _dragX = dragPullX.value
                            val _dragY = dragPullY.value
                            val cw = childCutoutInParentRef[2]
                            val ch = childCutoutInParentRef[3]
                            // Only clip L1 while L2 glass is 100% opaque (cascadeP >= 0.35f).
                            // Below 0.35f L1 renders 100% intact & full-blur underneath while L2 smoothly
                            // fades 1 -> 0 on top: ZERO Porter-Duff/Offscreen blur holes and ZERO end-frame seam pop!
                            if (cascadeP >= 0.35f && cw > 12f && ch > 12f) {
                                val cl = childCutoutInParentRef[0] - 0.75f
                                val ct = childCutoutInParentRef[1] - 0.75f
                                val cr = childCutoutInParentRef[0] + cw + 0.75f
                                val cb = childCutoutInParentRef[1] + ch + 0.75f
                                if (cr > cl + 2f && cb > ct + 2f) {
                                    val r = minOf(childCutCornerPx, (cr - cl) * 0.5f, (cb - ct) * 0.5f)
                                    parentCutoutPath.reset()
                                    parentCutoutPath.fillType = PathFillType.NonZero
                                    parentCutoutPath.addRoundRect(
                                        RoundRect(
                                            left = cl,
                                            top = ct,
                                            right = cr,
                                            bottom = cb,
                                            cornerRadius = CornerRadius(r, r),
                                        ),
                                    )
                                    // If L2 extends to or past L1's bottom edge, sweep out the lower area below L2's shoulder
                                    // so L1's old rounded bottom corners & outer rim NEVER peek out or fuse with L2's liquid glass!
                                    if (cb >= size.height - 8f) {
                                        parentCutoutPath.addRect(
                                            androidx.compose.ui.geometry.Rect(
                                                left = minOf(cl, -48f),
                                                top = ct + r,
                                                right = maxOf(cr, size.width + 48f),
                                                bottom = maxOf(cb, size.height + 64f),
                                            ),
                                        )
                                    }
                                    clipPath(parentCutoutPath, clipOp = ClipOp.Difference) {
                                        this@drawWithContent.drawContent()
                                    }
                                } else {
                                    drawContent()
                                }
                            } else {
                                drawContent()
                            }
                        },
                    glassShape = dynamicGlassShape,
                    surfaceAlphaProvider = {
                        springs.resolveSurfaceAlpha(
                            hasItems = hasItemsState.value,
                            hasBorderlessAnchor = hasBorderlessAnchor,
                            isFromLargeOrb = isFromLargeOrb,
                        )
                    },
                    elevationFactorProvider = {
                        springs.resolveElevationFactor(
                            hasItems = hasItemsState.value,
                            hasBorderlessAnchor = hasBorderlessAnchor,
                            isFromLargeOrb = isFromLargeOrb,
                        )
                    },
                    boundsTProvider = { springs.boundsT() },
                    isMorphingBoundsState = morphingBoundsState,
                    isPaneHiddenState = paneHiddenState,
                    isDark = isDark,
                    powerSave = powerSave,
                    isFromLargeOrb = isFromLargeOrb,
                    alwaysRenderGlass = true,
                    usingFallback = usingFallback,
                    dockShadowCache = dockShadowCache,
                    dockRimCache = dockRimCache,
                    dockLightRimBrush = dockLightRimBrush,
                    palette = palette,
                    readingStyle = readingStyle,
                    backdrop = backdrop,
                    stableTint = stablePopoverTint,
                    saturationOverride = saturationOverride,
                    disableLightCenterVeil = tintOverride.isSpecified,
                    glassState = glassState,
                    fingerPointerProvider = parentLocalPointerProvider,
                    fingerPressed = isMenuTouching && !submenuShowTarget,
                    showFingerHighlight = true,
                )

                // [1] Parent L1 Content Box
                VitroPopoverParentMenuContent(
                    items = items,
                    visibleRows = visibleRows,
                    palette = palette,
                    textShadow = textShadow,
                    isLight = isLight,
                    isDark = isDark,
                    hasLightInk = hasLightInk,
                    dynamicGlassShape = dynamicGlassShape,
                    panelGeometry = panelGeometry,
                    submenuShowTarget = submenuShowTarget,
                    mountChildContent = mountChildContent,
                    lastExpandedParentIndex = lastExpandedParentIndex,
                    isDirectExitingFromChild = isDirectExitingFromChild,
                    isMenuTouching = isMenuTouching,
                    hoveredIndex = hoveredIndex,
                    dividerColor = dividerColor,
                    cascadeProgressProvider = { cascadeProgressState.value },
                    contentFadeProvider = {
                        springs.contentFade(
                            openStart = 0.30f,
                            closeStart = if (hasBorderlessAnchor) 0.48f else 0.36f,
                        )
                    },
                    highlightAlphaProvider = { highlightAlphaAnim.value },
                    highlightTopProvider = { highlightTopAnim.value },
                    highlightHeightProvider = { highlightHeightAnim.value },
                    onColumnTopPositioned = { parentColumnTopInRootPx = it },
                    onRowPositioned = { rowKey, localY, rowH -> parentRowLocalBoundsMap[rowKey] = localY to rowH },
                    childCutoutInParentRef = childCutoutInParentRef,
                )

                // [2] Child L2 Elevated Stacked Glass Pane
                if (mountChildGlassPane) {
                    VitroPopoverChildSubmenuGlassPane(
                        activeChildShape = if (isDirectExitingFromChild) dynamicGlassShape else childCardShape,
                        visible = visible,
                        isDirectExitingFromChild = isDirectExitingFromChild,
                        isDark = isDark,
                        hasLightInk = hasLightInk,
                        powerSave = powerSave,
                        usingFallback = usingFallback,
                        childDockShadowCache = childDockShadowCache,
                        childDockRimCache = childDockRimCache,
                        dockLightRimBrush = dockLightRimBrush,
                        childOpticalRimBrush = childOpticalRimBrush,
                        palette = palette,
                        readingStyle = readingStyle,
                        backdrop = backdrop,
                        stableChildTint = stableChildTint,
                        saturationOverride = saturationOverride,
                        disableLightCenterVeil = tintOverride.isSpecified,
                        childGlassState = childGlassState,
                        childLocalPointerProvider = childLocalPointerProvider,
                        fingerPressed = isMenuTouching && submenuShowTarget,
                        cascadeProgressState = cascadeProgressState,
                        boundsTProvider = { springs.boundsT() },
                        surfaceAlphaProvider = {
                            springs.resolveSurfaceAlpha(
                                hasItems = hasItemsState.value,
                                hasBorderlessAnchor = hasBorderlessAnchor,
                                isFromLargeOrb = isFromLargeOrb,
                            )
                        },
                        elevationFactorProvider = {
                            springs.resolveElevationFactor(
                                hasItems = hasItemsState.value,
                                hasBorderlessAnchor = hasBorderlessAnchor,
                                isFromLargeOrb = isFromLargeOrb,
                            )
                        },
                    )
                } else {
                    Box(modifier = Modifier.size(0.dp))
                }

                // [3] Child L2 Content Box
                if (mountChildContent) {
                    VitroPopoverChildSubmenuContent(
                        submenuDisplayItem = submenuDisplayItem,
                        palette = palette,
                        textShadow = textShadow,
                        isLight = isLight,
                        hasLightInk = hasLightInk,
                        submenuShowTarget = submenuShowTarget,
                        isDirectExitingFromChild = isDirectExitingFromChild,
                        isMenuTouching = isMenuTouching,
                        hoveredIndex = hoveredIndex,
                        dividerColor = dividerColor,
                        backHeaderDividerColor = backHeaderDividerColor,
                        childRectRef = childRectRef,
                        childCardCurHRef = childCardCurHRef,
                        cascadeProgressProvider = { cascadeProgressState.value },
                        contentFadeProvider = { springs.contentFade(openStart = 0.30f, closeStart = 0.36f) },
                        childDirectExitFadeProvider = childDirectExitFade,
                        highlightAlphaProvider = { highlightAlphaAnim.value },
                        highlightTopProvider = { highlightTopAnim.value },
                        highlightHeightProvider = { highlightHeightAnim.value },
                        onColumnTopPositioned = { childColumnTopInRootPx = it },
                        onRowPositioned = { rowKey, rootY, rowH -> rowRootBoundsMap[rowKey] = rootY to rowH },
                    )
                } else {
                    Box(modifier = Modifier.size(0.dp))
                }

                // [4] 可选退场锚点内容/图标拷贝（支持文字 + 展开图标一镜到底缩回）
                if (anchorContent != null) {
                    VitroPopoverAnchorContentOverlay(
                        panelGeometry = panelGeometry,
                        boundsTProvider = { springs.boundsT() },
                        iconAlignTProvider = { springs.iconAlignT() },
                        popoverIconAlphaProvider = {
                            springs.popoverIconAlpha(
                                hasBorderlessAnchor = true,
                                isFromLargeOrb = false,
                            )
                        },
                        content = anchorContent,
                    )
                } else if (anchorIcon != null) {
                    VitroPopoverAnchorIconOverlay(
                        anchorIcon = anchorIcon,
                        anchorIconSize = anchorIconSize,
                        tint = palette.text,
                        panelGeometry = panelGeometry,
                        boundsTProvider = { springs.boundsT() },
                        iconAlignTProvider = { springs.iconAlignT() },
                        popoverIconAlphaProvider = {
                            springs.popoverIconAlpha(
                                hasBorderlessAnchor = false,
                                isFromLargeOrb = isFromLargeOrb,
                            )
                        },
                    )
                }
            },
        ) { measurables, constraints ->
            val overlayW = constraints.maxWidth.coerceAtLeast(1)
            val overlayH = constraints.maxHeight.coerceAtLeast(1)
            val overlayWf = overlayW.toFloat()
            val overlayHf = overlayH.toFloat()

            val effectiveWidthPx = targetWidthPx.coerceAtMost((overlayW - (marginPx * 2f).roundToInt()).coerceAtLeast(120))
            val maxMenuHeightPx = (overlayH - (marginPx * 2f).roundToInt()).coerceAtLeast(120)
            val p = cascadeProgressState.value.coerceIn(0f, 1f)
            val pParentLayout = p
            val parentInsetPx = with(density) { 5.dp.toPx() }
            val parentRisePx = with(density) { 4.dp.toPx() }
            val parentTargetW = (effectiveWidthPx - (parentInsetPx * 2f * pParentLayout).roundToInt()).coerceAtLeast(100)

            val contentPlaceable = measurables[1].measure(
                Constraints(
                    minWidth = parentTargetW,
                    maxWidth = parentTargetW,
                    minHeight = 0,
                    maxHeight = maxMenuHeightPx,
                ),
            )
            val parentFrame = computePopoverParentFrameLayout(
                overlayWf = overlayWf,
                overlayHf = overlayHf,
                marginPx = marginPx,
                fallbackAnchorPx = fallbackAnchorPx,
                effectiveWidthPx = effectiveWidthPx,
                contentHeightPx = contentPlaceable.height,
                directStartRect = null,
                rawAnchor = anchorBoundsInRoot ?: lastValidAnchorBounds,
                overlayOriginInRoot = overlayOriginInRoot,
                widthMorphT = springs.widthMorphT(),
                heightMorphT = springs.heightMorphT(),
                centerT = springs.centerTState.value,
                parentInsetPx = parentInsetPx,
                parentRisePx = parentRisePx,
                pParentLayout = pParentLayout,
                placement = placement,
                anchorGapPx = with(density) { anchorGapDp.toPx() },
                bottomClearancePx = with(density) { bottomClearanceDp.toPx() },
            )

            panelGeometry.startW = parentFrame.startW
            panelGeometry.startH = parentFrame.startH
            panelGeometry.endW = parentFrame.endW
            panelGeometry.endH = parentFrame.endH
            panelGeometry.curW = parentFrame.curW
            panelGeometry.curH = parentFrame.curH
            panelGeometry.anchoredBottom = parentFrame.anchoredBottom
            panelLeftRef[0] = parentFrame.curLeft
            panelTopRef[0] = parentFrame.curTop
            parentRectRef[0] = parentFrame.curLeft
            parentRectRef[1] = parentFrame.curTop
            parentRectRef[2] = parentFrame.curW
            parentRectRef[3] = parentFrame.curH

            val glassPlaceable = measurables[0].measure(
                Constraints.fixed(
                    parentFrame.curW.roundToInt().coerceAtLeast(1),
                    parentFrame.curH.roundToInt().coerceAtLeast(1),
                ),
            )

            var childGlassPlaceable: Placeable? = null
            var childContentPlaceable: Placeable? = null
            var childPlaceX = 0
            var childPlaceY = 0
            if (mountChildContent) {
                val childWInt = effectiveWidthPx.coerceAtLeast(120)
                val cContent = measurables[3].measure(
                    Constraints(
                        minWidth = childWInt,
                        maxWidth = childWInt,
                        minHeight = 0,
                        maxHeight = maxMenuHeightPx,
                    ),
                )
                val childFrame = computePopoverChildCascadeLayout(
                    overlayWf = overlayWf,
                    overlayHf = overlayHf,
                    marginPx = marginPx,
                    density = density,
                    childWInt = childWInt,
                    childContentHeightPx = cContent.height,
                    lastExpandedParentIndex = lastExpandedParentIndex,
                    tappedLocalBounds = rowLocalBounds("p_$lastExpandedParentIndex"),
                    parentFrame = parentFrame,
                    cascadeProgress = p,
                    isDirectExitingFromChild = isDirectExitingFromChild,
                    visible = visible,
                    directExitStartRect = directExitStartRectRef[0],
                )

                childCardCurHRef[0] = childFrame.curH
                childRectRef[0] = childFrame.curLeft
                childRectRef[1] = childFrame.curTop
                childRectRef[2] = childFrame.curW
                childRectRef[3] = childFrame.curH

                if (mountChildGlassPane) {
                    childGlassPlaceable = measurables[2].measure(
                        Constraints.fixed(
                            childFrame.curW.roundToInt().coerceAtLeast(1),
                            childFrame.curH.roundToInt().coerceAtLeast(1),
                        ),
                    )
                } else {
                    measurables[2].measure(Constraints.fixed(0, 0))
                }
                childContentPlaceable = cContent
                childPlaceX = (childFrame.curLeft + if (submenuShowTarget) dragPullX.value else 0f).roundToInt()
                childPlaceY = (childFrame.curTop + if (submenuShowTarget) dragPullY.value else 0f).roundToInt()
            } else {
                measurables[2].measure(Constraints.fixed(0, 0))
                measurables[3].measure(Constraints.fixed(0, 0))
                childRectRef[2] = 0f
                childRectRef[3] = 0f
            }

            val iconPlaceable = measurables.getOrNull(4)?.measure(Constraints())

            layout(overlayW, overlayH) {
                val parentPullX = if (submenuShowTarget) 0f else dragPullX.value
                val parentPullY = if (submenuShowTarget) 0f else dragPullY.value
                val x = (parentFrame.curLeft + parentPullX).roundToInt()
                val y = (parentFrame.curTop + parentPullY).roundToInt()
                if (mountChildGlassPane &&
                    visible &&
                    !isDirectExitingFromChild &&
                    p >= 0.003f &&
                    childRectRef[2] > 12f &&
                    childRectRef[3] > 12f
                ) {
                    childCutoutInParentRef[0] = (childPlaceX - x).toFloat()
                    childCutoutInParentRef[1] = (childPlaceY - y).toFloat()
                    childCutoutInParentRef[2] = childRectRef[2]
                    childCutoutInParentRef[3] = childRectRef[3]
                } else {
                    childCutoutInParentRef[2] = 0f
                    childCutoutInParentRef[3] = 0f
                }
                glassPlaceable.placeRelative(x, y)
                contentPlaceable.placeRelative(x, y)
                childGlassPlaceable?.placeRelative(childPlaceX, childPlaceY)
                childContentPlaceable?.placeRelative(childPlaceX, childPlaceY)
                if (iconPlaceable != null) {
                    val alignT = springs.iconAlignT()
                    val iconCx = lerpFloat(parentFrame.curCx, parentFrame.startRect.center.x, alignT)
                    val iconCy = lerpFloat(parentFrame.curCy, parentFrame.startRect.center.y, alignT)
                    iconPlaceable.placeRelative(
                        (iconCx + parentPullX - iconPlaceable.width * 0.5f).roundToInt(),
                        (iconCy + parentPullY - iconPlaceable.height * 0.5f).roundToInt(),
                    )
                }
            }
        }
    }
}

/**
 * Custom-content iOS 27 Liquid Glass Morphing Panel sharing `VitroPopoverOverlayHost`
 * (renders outside `rootBackdrop` for true live refraction, zero self-occlusion, dual-spring
 * `Layout`-driven width/height/position/corner morph straight from `anchorBoundsInRoot`,
 * elastic drag pull, and exact anchor hide + landing recoil bounce handshake).
 */
@Composable
fun VitroGlassMorphingPanel(
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    palette: AppPalette,
    onDismiss: () -> Unit,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    width: Dp = Dp.Unspecified,
    horizontalMarginDp: Dp = 20.dp,
    bottomClearanceDp: Dp = Dp.Unspecified,
    anchorCornerDp: Dp = 22.dp,
    panelCornerDp: Dp = 28.dp,
    anchorContent: (@Composable () -> Unit)? = null,
    tintOverride: Color = Color.Unspecified,
    scrimAlpha: Float = 0f,
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val readingStyle = LocalReadingStyle.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val effectiveBackdrop = if (surfaceMaterial.usesRealtimeBackdrop) backdrop else null
    val host = LocalVitroPopoverHost.current
    if (host != null) {
        val token = remember { Any() }
        SideEffect {
            host.upsertPanel(
                token = token,
                visible = visible,
                anchorBoundsInRoot = anchorBoundsInRoot,
                palette = palette,
                style = readingStyle,
                onDismiss = onDismiss,
                backdrop = effectiveBackdrop,
                width = width,
                horizontalMarginDp = horizontalMarginDp,
                bottomClearanceDp = bottomClearanceDp,
                anchorCornerDp = anchorCornerDp,
                panelCornerDp = panelCornerDp,
                anchorContent = anchorContent,
                tintOverride = tintOverride,
                scrimAlpha = scrimAlpha,
                onPresentingChanged = onPresentingChanged,
                onOrbVisibilityChanged = onOrbVisibilityChanged,
                content = content,
            )
        }
        DisposableEffect(host, token) {
            onDispose {
                host.removePanel(token)
            }
        }
        return
    }

    VitroGlassMorphingPanelCore(
        visible = visible,
        anchorBoundsInRoot = anchorBoundsInRoot,
        palette = palette,
        readingStyle = readingStyle,
        onDismiss = onDismiss,
        backdrop = effectiveBackdrop,
        width = width,
        horizontalMarginDp = horizontalMarginDp,
        bottomClearanceDp = bottomClearanceDp,
        anchorCornerDp = anchorCornerDp,
        panelCornerDp = panelCornerDp,
        anchorContent = anchorContent,
        tintOverride = tintOverride,
        scrimAlpha = scrimAlpha,
        animateOnEnter = false,
        onPresentingChanged = onPresentingChanged,
        onOrbVisibilityChanged = onOrbVisibilityChanged,
        onSettled = null,
        content = content,
    )
}
