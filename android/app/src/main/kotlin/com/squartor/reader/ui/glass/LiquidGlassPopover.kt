package com.squartor.reader.ui.glass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.GlassEffectState
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassEffect
import io.github.itshedimisawi.vitro.rememberGlassEffectState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tanh

@Stable
private class VitroPopoverPanelGeometry {
    var startW by mutableFloatStateOf(1f)
    var startH by mutableFloatStateOf(1f)
    var endW by mutableFloatStateOf(1f)
    var endH by mutableFloatStateOf(1f)
    var curW by mutableFloatStateOf(1f)
    var curH by mutableFloatStateOf(1f)
    var anchoredBottom by mutableStateOf(false)
}

/**
 * Popover 菜单选项数据契约。
 */
data class VitroGlassPopoverItem(
    val label: String,
    val selected: Boolean = false,
    val icon: ImageVector? = null,
    val tint: Color = Color.Unspecified,
    val subItems: List<VitroGlassPopoverItem> = emptyList(),
    val onClick: () -> Unit = {},
)

private data class PopoverRenderRow(
    val key: String,
    val item: VitroGlassPopoverItem,
    val parentIndex: Int,
    val isSubItem: Boolean,
)

@Stable
internal class VitroPopoverEntry(
    val token: Any,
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
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
) {
    var visible by mutableStateOf(visible)
    var anchorBoundsInRoot by mutableStateOf(anchorBoundsInRoot)
    var items by mutableStateOf(items)
    var palette by mutableStateOf(palette)
    var style by mutableStateOf(style)
    var onDismiss by mutableStateOf(onDismiss)
    var backdrop by mutableStateOf(backdrop)
    var width by mutableStateOf(width)
    var anchorCornerDp by mutableStateOf(anchorCornerDp)
    var anchorIcon by mutableStateOf(anchorIcon)
    var anchorIconSize by mutableStateOf(anchorIconSize)
    var onPresentingChanged by mutableStateOf(onPresentingChanged)
    var onOrbVisibilityChanged by mutableStateOf(onOrbVisibilityChanged)
}

/**
 * 根级 Vitro Popover 浮层宿主状态：将嵌套在 `.glassBackdrop(...)` 内部的 Popover 菜单
 * 安全提升到 Backdrop 容器外部绘制，彻底避免 Vitro `drawInsidePanes()` 自引遮挡与 GPU  stalls。
 */
@Stable
class VitroPopoverHostState internal constructor() {
    internal val entries = mutableStateListOf<VitroPopoverEntry>()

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
        onPresentingChanged: ((Boolean) -> Unit)?,
        onOrbVisibilityChanged: ((Float) -> Unit)?,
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
            existing.onPresentingChanged = onPresentingChanged
            existing.onOrbVisibilityChanged = onOrbVisibilityChanged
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
                    onPresentingChanged = onPresentingChanged,
                    onOrbVisibilityChanged = onOrbVisibilityChanged,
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
    if (entries.isEmpty()) return

    Box(modifier = Modifier.fillMaxSize().graphicsLayer()) {
        for (entry in entries) {
            key(entry.token) {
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
                    animateOnEnter = true,
                    onPresentingChanged = entry.onPresentingChanged,
                    onOrbVisibilityChanged = entry.onOrbVisibilityChanged,
                    onSettled = { hostState.settleIfClosed(entry.token) },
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
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
) {
    val readingStyle = LocalReadingStyle.current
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
                backdrop = backdrop,
                width = width,
                anchorCornerDp = anchorCornerDp,
                anchorIcon = anchorIcon,
                anchorIconSize = anchorIconSize,
                onPresentingChanged = onPresentingChanged,
                onOrbVisibilityChanged = onOrbVisibilityChanged,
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
        backdrop = backdrop,
        width = width,
        anchorCornerDp = anchorCornerDp,
        anchorIcon = anchorIcon,
        anchorIconSize = anchorIconSize,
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

    val transitionState = remember { MutableTransitionState(initialState = !animateOnEnter && visible) }
    transitionState.targetState = visible
    val transition = rememberTransition(transitionState, label = "vitroPopoverTransition")

    // iOS Liquid Glass Popover dual-spring decoupling:
    // Opening: center leaps decisively out of the anchor orb while width/height balloon behind it.
    // Closing: accelerates briskly back into the anchor orb to drive the kinetic landing recoil.
    val centerTState = transition.animateFloat(
        transitionSpec = {
            spring(
                dampingRatio = if (targetState) 0.76f else 0.80f,
                stiffness = if (targetState) 620f else 680f,
                visibilityThreshold = 0.001f,
            )
        },
        label = "vitroPopoverCenterT",
    ) { target -> if (target) 1f else 0f }

    val rawWidthTState = transition.animateFloat(
        transitionSpec = {
            spring(
                dampingRatio = if (targetState) 0.75f else 0.80f,
                stiffness = if (targetState) 360f else 640f,
                visibilityThreshold = 0.001f,
            )
        },
        label = "vitroPopoverWidthT",
    ) { target -> if (target) 1f else 0f }

    val rawHeightTState = transition.animateFloat(
        transitionSpec = {
            spring(
                dampingRatio = if (targetState) 0.78f else 0.80f,
                stiffness = if (targetState) 275f else 620f,
                visibilityThreshold = 0.001f,
            )
        },
        label = "vitroPopoverHeightT",
    ) { target -> if (target) 1f else 0f }

    fun widthMorphT(): Float = rawWidthTState.value.coerceAtLeast(0f)
    fun heightMorphT(): Float = rawHeightTState.value.coerceAtLeast(0f)
    fun widthProgress(): Float = rawWidthTState.value.coerceIn(0f, 1f)
    fun heightProgress(): Float = rawHeightTState.value.coerceIn(0f, 1f)
    fun centerProgress(): Float = centerTState.value.coerceIn(0f, 1f)
    fun boundsT(): Float = maxOf(widthProgress(), heightProgress())
    fun collapseMetric(): Float = maxOf(boundsT(), centerProgress())

    fun iconAlignT(): Float = if (visible) {
        0f
    } else {
        val rawAlign = ((0.28f - collapseMetric()) / 0.15f).coerceIn(0f, 1f)
        rawAlign * rawAlign * (3f - 2f * rawAlign)
    }

    fun popoverIconAlpha(): Float = if (visible) {
        (1f - boundsT() / 0.28f).coerceIn(0f, 1f)
    } else {
        val bT = boundsT()
        val cM = collapseMetric()
        val fadeIn = (1f - ((bT - 0.28f).coerceAtLeast(0f) / 0.16f)).coerceIn(0f, 1f)
        val fadeOutRaw = ((cM - 0.13f) / 0.11f).coerceIn(0f, 1f)
        val fadeOut = fadeOutRaw * fadeOutRaw * (3f - 2f * fadeOutRaw)
        fadeIn * fadeOut
    }

    fun contentFade(): Float {
        val minMorphProgress = minOf(widthProgress(), heightProgress())
        return if (visible) {
            ((minMorphProgress - 0.30f) / 0.42f).coerceIn(0f, 1f)
        } else {
            ((minMorphProgress - 0.36f) / 0.34f).coerceIn(0f, 1f)
        }
    }

    var closingSettledOut by remember { mutableStateOf(false) }
    if (visible) {
        closingSettledOut = false
    }

    val isSettledClosed by remember {
        derivedStateOf {
            !visible &&
                !transition.targetState &&
                !transition.currentState &&
                !transition.isRunning &&
                collapseMetric() <= 0.004f
        }
    }
    val arrivedAtStart by remember(visible) {
        derivedStateOf {
            !visible && (
                isSettledClosed || (
                    centerProgress() <= 0.004f &&
                        widthProgress() <= 0.004f &&
                        heightProgress() <= 0.004f
                    )
                )
        }
    }
    // Keep active until closingSettledOut flips alongside onPresentingChanged(false)
    val active = items.isNotEmpty() && !closingSettledOut

    fun resolveOrbVisibilityFraction(): Float = when {
        items.isEmpty() -> 1f
        visible -> 0f
        arrivedAtStart -> 1f
        else -> {
            val dockRampRaw = ((0.12f - collapseMetric()) / 0.11f).coerceIn(0f, 1f)
            dockRampRaw * dockRampRaw * (3f - 2f * dockRampRaw)
        }
    }

    fun resolvePopoverSurfaceAlpha(): Float = when {
        items.isEmpty() -> 0f
        visible -> 1f
        arrivedAtStart -> 0f
        else -> {
            val dockRampRaw = ((0.12f - collapseMetric()) / 0.11f).coerceIn(0f, 1f)
            val dockTakeover = dockRampRaw * dockRampRaw * (3f - 2f * dockRampRaw)
            (1f - dockTakeover).coerceIn(0f, 1f)
        }
    }

    fun resolvePopoverElevationFactor(): Float = when {
        items.isEmpty() -> 0f
        visible -> 1f
        else -> (1f - resolveOrbVisibilityFraction()).coerceIn(0f, 1f)
    }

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
        LaunchedEffect(visible, items.isEmpty(), arrivedAtStart) {
            snapshotFlow { resolveOrbVisibilityFraction() }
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

    LaunchedEffect(
        visible,
        arrivedAtStart,
        isSettledClosed,
        items.isEmpty(),
    ) {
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
        val scrimInteraction = remember { MutableInteractionSource() }

        val isLight = palette.isLight
        val isDark = LocalGlassDarkTheme.current ?: !isLight
        val blurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
        val baseTintAlpha = ios27BaseTintAlpha(blurLevel, isDark)
        val powerSave = LocalPowerSaveMode.current
        val usingFallback = backdrop == null || powerSave
        val isFromLargeOrb = anchorCornerDp > 25.dp
        val dockShadowCache = remember { Ios27DockElevationRenderCache() }
        val dockRimCache = remember { Ios27DockElevationRenderCache() }
        val dockLightRimBrush = rememberDockOpticalRimBrush(isDark = false)
        // Constant Glass material tint during morph so Vitro never rebuilds Glass/Shader per frame!
        val dockBaseTint = ios27DockMilkyTintColor(palette = palette, style = readingStyle)
        val stablePopoverTint = remember(usingFallback, isDark, isFromLargeOrb, blurLevel, baseTintAlpha, dockBaseTint) {
            if (usingFallback) {
                val restingFallbackAlpha = (0.52f + blurLevel * 0.42f).coerceIn(0.45f, 0.96f)
                if (isDark) {
                    Color(0xFF23252E).copy(alpha = (restingFallbackAlpha + 0.10f).coerceAtMost(0.95f))
                } else {
                    Color(0xFFF8F9FC).copy(alpha = (restingFallbackAlpha + 0.08f).coerceAtMost(0.97f))
                }
            } else if (!isDark && isFromLargeOrb) {
                val menuTint = ios27ReaderSheetTint(baseTintAlpha, isDark = false)
                lerpColor(dockBaseTint, menuTint, 0.65f)
            } else {
                ios27ReaderSheetTint(baseTintAlpha, isDark)
            }
        }
        val view = LocalView.current
        val coroutineScope = rememberCoroutineScope()

        var expandedSubmenuIndex by remember { mutableStateOf<Int?>(null) }
        var lastExpandedParentItem by remember { mutableStateOf<VitroGlassPopoverItem?>(null) }
        val activeExpandedItem = expandedSubmenuIndex?.let { items.getOrNull(it) }?.takeIf { it.subItems.isNotEmpty() }
        if (expandedSubmenuIndex != null && activeExpandedItem != null) {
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
            val exp = expandedSubmenuIndex?.let { items.getOrNull(it) }?.takeIf { it.subItems.isNotEmpty() }
            if (exp != null) {
                buildList {
                    add(
                        PopoverRenderRow(
                            key = "back",
                            item = exp,
                            parentIndex = expandedSubmenuIndex ?: 0,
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
        var menuColumnTopInRootPx by remember { mutableFloatStateOf(0f) }
        val rowRootBoundsMap = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
        val panelLeftRef = remember { floatArrayOf(0f) }
        val panelTopRef = remember { floatArrayOf(0f) }

        fun rowLocalBounds(rowKey: String): Pair<Float, Float>? {
            val (rootY, h) = rowRootBoundsMap[rowKey] ?: return null
            val localTop = rootY - menuColumnTopInRootPx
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
                        highlightTopAnim.animateTo(
                            targetTop,
                            spring(dampingRatio = 0.80f, stiffness = 680f),
                        )
                    }
                    launch {
                        highlightHeightAnim.animateTo(
                            targetHeight,
                            spring(dampingRatio = 0.80f, stiffness = 680f),
                        )
                    }
                }
                highlightAlphaAnim.animateTo(1f, tween(durationMillis = 65))
            } else {
                highlightAlphaAnim.animateTo(0f, tween(durationMillis = 155))
            }
        }

        fun resolveHoveredRow(overlayPos: Offset): Int? {
            if (visibleRows.isEmpty()) return null
            val colX = overlayPos.x - (panelLeftRef[0] + dragPullX.value)
            val colY = overlayPos.y - (panelTopRef[0] + dragPullY.value)
            val w = panelGeometry.endW
            val h = panelGeometry.endH
            val edgeOutX = with(density) { 42.dp.toPx() }
            val edgeOutY = with(density) { 28.dp.toPx() }
            if (colX < -edgeOutX || colX > w + edgeOutX || colY < -edgeOutY || colY > h + edgeOutY) {
                return null
            }
            for (i in visibleRows.indices) {
                val bounds = rowLocalBounds(visibleRows[i].key) ?: continue
                val (top, rowH) = bounds
                if (colY >= top - 3f && colY <= top + rowH + 3f) {
                    return i
                }
            }
            if (colY in 0f..h) {
                val firstBounds = rowLocalBounds(visibleRows.first().key) ?: return null
                if (colY < firstBounds.first) return 0
                return visibleRows.lastIndex
            }
            return null
        }

        val marginPx = with(density) { 12.dp.toPx() }
        val targetWidthPx = with(density) { width.roundToPx().coerceAtLeast(120) }
        val fallbackAnchorPx = with(density) { 44.dp.toPx() }
        // iOS 原生单容器原地钻入（Drill-In Morph）：同一张液态玻璃卡片平滑变高并在容器内横向淡入淡出切换层级
        val submenuShowTarget = visible && activeExpandedItem != null
        val drillProgress by animateFloatAsState(
            targetValue = if (submenuShowTarget) 1f else 0f,
            animationSpec = spring(
                dampingRatio = 0.84f,
                stiffness = 430f,
                visibilityThreshold = 0.002f,
            ),
            label = "popoverSingleCardDrill",
        )
        val submenuDisplayItem = activeExpandedItem ?: lastExpandedParentItem
        val mountLevel2 = drillProgress < 0.996f
        val mountLevel3 = submenuDisplayItem != null && (submenuShowTarget || drillProgress > 0.004f)
        val drillSlidePx = with(density) { 24.dp.toPx() }

        val localPointerProvider: () -> Offset = {
            if (menuOverlayPointer != Offset.Unspecified) {
                Offset(
                    x = menuOverlayPointer.x - (panelLeftRef[0] + dragPullX.value),
                    y = menuOverlayPointer.y - (panelTopRef[0] + dragPullY.value),
                )
            } else {
                Offset.Unspecified
            }
        }
        val dynamicGlassShape = remember(anchorCornerDp) {
            RoundedCornerShape(
                corner = object : CornerSize {
                    override fun toPx(shapeSize: Size, density: Density): Float = with(density) {
                        lerpFloat(anchorCornerDp.value, 24f, boundsT()).coerceAtLeast(4f).dp.toPx()
                    }
                },
            )
        }

        Layout(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (visible && items.isNotEmpty()) {
                        Modifier.pointerInput(visible, items, expandedSubmenuIndex) {
                            val touchSlopPx = with(density) { 8.dp.toPx() }
                            val maxPullXPx = with(density) { 12.dp.toPx() }
                            val maxPullYPx = with(density) { 12.dp.toPx() }
                            awaitEachGesture {
                                val firstDownEvent = awaitPointerEvent(PointerEventPass.Main)
                                val down = firstDownEvent.changes.firstOrNull { it.pressed } ?: return@awaitEachGesture
                                val startPos = down.position
                                val pLeft = panelLeftRef[0]
                                val pTop = panelTopRef[0]
                                val pRight = pLeft + panelGeometry.curW
                                val pBottom = pTop + panelGeometry.curH
                                val hitPadding = with(density) { 6.dp.toPx() }
                                val insidePanel = startPos.x >= pLeft - hitPadding &&
                                    startPos.x <= pRight + hitPadding &&
                                    startPos.y >= pTop - hitPadding &&
                                    startPos.y <= pBottom + hitPadding
                                if (!insidePanel) {
                                    // Consume outside tap directly here because this fillMaxSize Layout
                                    // intercepts pointer events above sibling boxes underneath.
                                    down.consume()
                                    val pointerId = down.id
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == pointerId }
                                        if (change == null) {
                                            currentOnDismiss()
                                            break
                                        }
                                        change.consume()
                                        if (!change.pressed) {
                                            currentOnDismiss()
                                            break
                                        }
                                    }
                                    return@awaitEachGesture
                                }

                                down.consume()
                                val pointerId = down.id
                                menuOverlayPointer = startPos
                                isMenuTouching = true
                                var currentHover = resolveHoveredRow(startPos)
                                hoveredIndex = currentHover
                                var maxTravelPx = 0f

                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val active = event.changes.firstOrNull { it.id == pointerId }
                                        ?: event.changes.firstOrNull()
                                        ?: break

                                    if (!active.pressed) {
                                        active.consume()
                                        val releaseHover = resolveHoveredRow(active.position)
                                        isMenuTouching = false
                                        hoveredIndex = null
                                        menuOverlayPointer = Offset.Unspecified
                                        coroutineScope.launch {
                                            dragPullX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                        }
                                        coroutineScope.launch {
                                            dragPullY.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                        }
                                        if (releaseHover != null && releaseHover in visibleRows.indices) {
                                            val tapped = visibleRows[releaseHover]
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            when {
                                                tapped.key == "back" -> {
                                                    expandedSubmenuIndex = null
                                                }
                                                !tapped.isSubItem && tapped.item.subItems.isNotEmpty() -> {
                                                    expandedSubmenuIndex = tapped.parentIndex
                                                }
                                                else -> {
                                                    currentOnDismiss()
                                                    tapped.item.onClick()
                                                }
                                            }
                                        } else if (maxTravelPx <= touchSlopPx) {
                                            currentOnDismiss()
                                        }
                                        break
                                    }

                                    active.consume()
                                    val pos = active.position
                                    menuOverlayPointer = pos
                                    val dx = pos.x - startPos.x
                                    val dy = pos.y - startPos.y
                                    maxTravelPx = maxOf(maxTravelPx, kotlin.math.hypot(dx, dy))

                                    // Elastic rubber-band displacement clamped smoothly under maxPullPx
                                    val rawPullX = maxPullXPx * kotlin.math.tanh(dx * 0.18f / maxPullXPx.coerceAtLeast(1f))
                                    val rawPullY = maxPullYPx * kotlin.math.tanh(dy * 0.11f / maxPullYPx.coerceAtLeast(1f))
                                    coroutineScope.launch {
                                        dragPullX.snapTo(rawPullX)
                                        dragPullY.snapTo(rawPullY)
                                    }

                                    val nextHover = resolveHoveredRow(pos)
                                    if (nextHover != currentHover) {
                                        currentHover = nextHover
                                        hoveredIndex = nextHover
                                        if (nextHover != null) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
            content = {
                val morphingBoundsState = remember(isFromLargeOrb) {
                    derivedStateOf { isFromLargeOrb && boundsT() < 0.94f }
                }
                val paneHiddenState = remember(isFromLargeOrb) {
                    derivedStateOf { isFromLargeOrb && resolvePopoverSurfaceAlpha() <= 0.004f }
                }
                VitroPopoverGlassPane(
                    glassShape = dynamicGlassShape,
                    surfaceAlphaProvider = { resolvePopoverSurfaceAlpha() },
                    elevationFactorProvider = { resolvePopoverElevationFactor() },
                    isMorphingBoundsState = morphingBoundsState,
                    isPaneHiddenState = paneHiddenState,
                    isDark = isDark,
                    powerSave = powerSave,
                    isFromLargeOrb = isFromLargeOrb,
                    usingFallback = usingFallback,
                    dockShadowCache = dockShadowCache,
                    dockRimCache = dockRimCache,
                    dockLightRimBrush = dockLightRimBrush,
                    palette = palette,
                    readingStyle = readingStyle,
                    backdrop = backdrop,
                    stableTint = stablePopoverTint,
                    glassState = glassState,
                    fingerPointerProvider = localPointerProvider,
                    fingerPressed = isMenuTouching,
                    showFingerHighlight = true,
                )

                val highlightPath = remember { Path() }
                val dividerColor = palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
                val backHeaderDividerColor = palette.text.copy(alpha = if (isLight) 0.12f else 0.16f)
                // [1] 单容器原地变形内容槽：同时承接二级主列表与三级子列表（顶部带「← 父项」返回栏）
                Box(
                    modifier = Modifier
                        .clip(dynamicGlassShape)
                        .onGloballyPositioned { coords ->
                            menuColumnTopInRootPx = coords.positionInRoot().y
                        }
                        .graphicsLayer {
                            val curH = panelGeometry.curH
                            val endH = panelGeometry.endH
                            val fade = contentFade()
                            transformOrigin = TransformOrigin(
                                pivotFractionX = 0f,
                                pivotFractionY = if (panelGeometry.anchoredBottom) 1f else 0f,
                            )
                            translationX = 0f
                            translationY = if (panelGeometry.anchoredBottom) {
                                curH - endH
                            } else {
                                0f
                            }
                            val scale = lerpFloat(0.86f, 1.0f, fade)
                            scaleX = scale
                            scaleY = scale
                            alpha = fade
                        }
                        .drawBehind {
                            val hlAlpha = highlightAlphaAnim.value
                            val hlHeight = highlightHeightAnim.value
                            val hlTop = highlightTopAnim.value
                            if (hlAlpha > 0.01f && hlHeight > 2f) {
                                // iOS 26/27 原生同心圆角选中胶囊：外框 24dp - 6dp = 18dp 同心圆角
                                val hInset = 6.dp.toPx()
                                val vInset = 1.dp.toPx()
                                val pillRect = Rect(
                                    left = hInset,
                                    top = hlTop + vInset,
                                    right = (size.width - hInset).coerceAtLeast(hInset + 4f),
                                    bottom = hlTop + hlHeight - vInset,
                                )
                                val pillRadius = minOf(
                                    18.dp.toPx(),
                                    (pillRect.height * 0.44f).coerceAtLeast(10f),
                                )
                                val pillRr = RoundRect(pillRect, CornerRadius(pillRadius, pillRadius))
                                highlightPath.reset()
                                highlightPath.addRoundRect(pillRr)
                                val fillBrush = if (isLight) {
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.065f * hlAlpha),
                                            Color.Black.copy(alpha = 0.085f * hlAlpha),
                                        ),
                                        startY = pillRect.top,
                                        endY = pillRect.bottom,
                                    )
                                } else {
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.16f * hlAlpha),
                                            Color.White.copy(alpha = 0.11f * hlAlpha),
                                        ),
                                        startY = pillRect.top,
                                        endY = pillRect.bottom,
                                    )
                                }
                                drawPath(path = highlightPath, brush = fillBrush)
                            }
                        },
                ) {
                    Layout(
                        content = {
                            // 子节点 [0]：二级主菜单列表（始终测量尺寸以便平滑高度插值，钻入后隐藏）
                            Box(
                                modifier = Modifier
                                    .width(width)
                                    .graphicsLayer {
                                        val p = drillProgress.coerceIn(0f, 1f)
                                        translationX = -drillSlidePx * p
                                        alpha = if (mountLevel2) (1f - p * 1.45f).coerceIn(0f, 1f) else 0f
                                    },
                            ) {
                                if (mountLevel2) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Spacer(modifier = Modifier.height(5.dp))
                                        items.forEachIndexed { index, item ->
                                            val parentKey = "p_$index"
                                            val parentVisibleIdx = visibleRows.indexOfFirst { it.key == parentKey }
                                            val isRowHovered = isMenuTouching && !submenuShowTarget && parentVisibleIdx >= 0 && hoveredIndex == parentVisibleIdx
                                            val hasSub = item.subItems.isNotEmpty()
                                            val itemColor = when {
                                                item.tint.isSpecified -> item.tint
                                                isRowHovered || item.selected -> palette.accentText
                                                else -> palette.text
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .onGloballyPositioned { coords ->
                                                        rowRootBoundsMap[parentKey] =
                                                            coords.positionInRoot().y to coords.size.height.toFloat()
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
                                                    if (item.icon != null) {
                                                        Icon(
                                                            imageVector = item.icon,
                                                            contentDescription = null,
                                                            tint = itemColor,
                                                            modifier = Modifier.size(19.dp),
                                                        )
                                                        Spacer(modifier = Modifier.width(10.dp))
                                                    }
                                                    Text(
                                                        text = item.label,
                                                        color = itemColor,
                                                        fontSize = 14.5.sp,
                                                        lineHeight = 19.sp,
                                                        fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Medium,
                                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    if (hasSub) {
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Icon(
                                                            imageVector = Icons.Rounded.ChevronRight,
                                                            contentDescription = null,
                                                            tint = palette.muted.copy(alpha = 0.72f),
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    } else if (item.selected) {
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = palette.accentText,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }
                                            }
                                            if (index < items.lastIndex) {
                                                val nextKey = "p_${index + 1}"
                                                val nextVisibleIdx = visibleRows.indexOfFirst { it.key == nextKey }
                                                val hideDivider = isMenuTouching && !submenuShowTarget &&
                                                    (hoveredIndex == parentVisibleIdx || hoveredIndex == nextVisibleIdx)
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 16.dp)
                                                        .height(0.5.dp)
                                                        .background(if (hideDivider) Color.Transparent else dividerColor),
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(5.dp))
                                    }
                                }
                            }

                            // 子节点 [1]：三级子菜单列表（顶部带「‹ 父项名称」返回栏，与二级共用同一液态玻璃容器）
                            Box(
                                modifier = Modifier
                                    .width(width)
                                    .graphicsLayer {
                                        val p = drillProgress.coerceIn(0f, 1f)
                                        translationX = drillSlidePx * (1f - p)
                                        alpha = if (mountLevel3) ((p - 0.16f) / 0.84f).coerceIn(0f, 1f) else 0f
                                    },
                            ) {
                                if (mountLevel3 && submenuDisplayItem != null) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Spacer(modifier = Modifier.height(5.dp))
                                        val backRowHovered = isMenuTouching && submenuShowTarget && hoveredIndex == 0
                                        val backColor = if (backRowHovered) palette.accentText else palette.muted
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onGloballyPositioned { coords ->
                                                    rowRootBoundsMap["back"] =
                                                        coords.positionInRoot().y to coords.size.height.toFloat()
                                                }
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 40.dp)
                                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ChevronLeft,
                                                    contentDescription = "返回上一级菜单",
                                                    tint = backColor,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = submenuDisplayItem.label,
                                                    color = backColor,
                                                    fontSize = 13.5.sp,
                                                    lineHeight = 18.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 2.dp)
                                                .height(0.75.dp)
                                                .background(backHeaderDividerColor),
                                        )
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
                                                        rowRootBoundsMap[subKey] =
                                                            coords.positionInRoot().y to coords.size.height.toFloat()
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
                                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    if (subItem.selected) {
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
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
                        },
                    ) { subMeasurables, subConstraints ->
                        val l2Placeable = subMeasurables[0].measure(subConstraints)
                        val l3Placeable = subMeasurables[1].measure(subConstraints)
                        val l2H = l2Placeable.height.toFloat()
                        val l3H = l3Placeable.height.toFloat()
                        val resolvedH = when {
                            !mountLevel2 && mountLevel3 -> l3H
                            mountLevel2 && !mountLevel3 -> l2H
                            else -> lerpFloat(l2H, l3H, drillProgress.coerceIn(0f, 1f))
                        }.roundToInt().coerceAtLeast(1)
                        val resolvedW = maxOf(l2Placeable.width, l3Placeable.width).coerceAtLeast(1)
                        val anchorBottom = panelGeometry.anchoredBottom
                        layout(resolvedW, resolvedH) {
                            // 底部锚定时固定底边贴齐（dy == 0px），确保二/三级菜单钻入与返回纯水平左右平移，绝无左下/右上斜向漂移
                            val l2Y = if (anchorBottom) resolvedH - l2Placeable.height else 0
                            val l3Y = if (anchorBottom) resolvedH - l3Placeable.height else 0
                            l2Placeable.placeRelative(0, l2Y)
                            l3Placeable.placeRelative(0, l3Y)
                        }
                    }
                }

                // [2] 可选退场锚点图标拷贝（随中心轨迹移动、轻量缩放并与原按钮 1:1 尺寸对齐）
                if (anchorIcon != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(anchorIconSize + 6.dp)
                            .graphicsLayer {
                                val curW = panelGeometry.curW
                                val expandRatio = (curW / panelGeometry.startW.coerceAtLeast(1f)).coerceIn(0.88f, 1.24f)
                                val iconScale = lerpFloat(1f, expandRatio, boundsT() * (1f - iconAlignT()))
                                scaleX = iconScale
                                scaleY = iconScale
                                alpha = popoverIconAlpha()
                            },
                    ) {
                        Icon(
                            imageVector = anchorIcon,
                            contentDescription = null,
                            tint = palette.text,
                            modifier = Modifier.size(anchorIconSize),
                        )
                    }
                }
            },
        ) { measurables, constraints ->
            val overlayW = constraints.maxWidth.coerceAtLeast(1)
            val overlayH = constraints.maxHeight.coerceAtLeast(1)
            val overlayWf = overlayW.toFloat()
            val overlayHf = overlayH.toFloat()

            val effectiveWidthPx = targetWidthPx.coerceAtMost((overlayW - (marginPx * 2f).roundToInt()).coerceAtLeast(120))
            val maxMenuHeightPx = (overlayH - (marginPx * 2f).roundToInt()).coerceAtLeast(120)
            val contentPlaceable = measurables[1].measure(
                Constraints(
                    minWidth = effectiveWidthPx,
                    maxWidth = effectiveWidthPx,
                    minHeight = 0,
                    maxHeight = maxMenuHeightPx,
                ),
            )
            val endW = contentPlaceable.width.toFloat().coerceAtLeast(1f)
            val endH = contentPlaceable.height.toFloat().coerceAtLeast(1f)

            val rawAnchor = anchorBoundsInRoot ?: lastValidAnchorBounds
            val startRect = if (rawAnchor != null && rawAnchor != Rect.Zero) {
                rawAnchor.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
            } else {
                Rect(
                    left = overlayWf - marginPx - fallbackAnchorPx,
                    top = marginPx + fallbackAnchorPx,
                    right = overlayWf - marginPx,
                    bottom = marginPx + fallbackAnchorPx * 2f,
                )
            }
            val startW = startRect.width.coerceAtLeast(16f)
            val startH = startRect.height.coerceAtLeast(16f)

            val maxEndLeft = (overlayWf - marginPx - endW).coerceAtLeast(marginPx)
            val maxEndTop = (overlayHf - marginPx - endH).coerceAtLeast(marginPx)
            val anchoredRight = startRect.center.x >= overlayWf * 0.5f
            val anchoredBottom = startRect.center.y >= overlayHf * 0.55f
            val endLeft = if (anchoredRight) {
                (startRect.right - endW).coerceIn(marginPx, maxEndLeft)
            } else {
                startRect.left.coerceIn(marginPx, maxEndLeft)
            }
            val endTop = if (anchoredBottom) {
                (startRect.bottom - endH).coerceIn(marginPx, maxEndTop)
            } else {
                startRect.top.coerceIn(marginPx, maxEndTop)
            }

            // Dual-spring Popover choreography:
            // Center leaps first out of the anchor orb (`centerTState`), while width & height fluidly balloon behind it.
            val curW = lerpFloat(startW, endW, widthMorphT())
                .coerceIn(16f, (overlayWf - 8f).coerceAtLeast(16f))
            val curH = lerpFloat(startH, endH, heightMorphT())
                .coerceIn(16f, (overlayHf - 8f).coerceAtLeast(16f))
            val endCx = endLeft + endW * 0.5f
            val endCy = endTop + endH * 0.5f
            val rawCurCx = lerpFloat(startRect.center.x, endCx, centerTState.value)
            val rawCurCy = lerpFloat(startRect.center.y, endCy, centerTState.value)

            val curLeft = (rawCurCx - curW * 0.5f).coerceIn(4f, (overlayWf - curW - 4f).coerceAtLeast(4f))
            val curTop = (rawCurCy - curH * 0.5f).coerceIn(4f, (overlayHf - curH - 4f).coerceAtLeast(4f))
            val curCx = curLeft + curW * 0.5f
            val curCy = curTop + curH * 0.5f

            panelGeometry.startW = startW
            panelGeometry.startH = startH
            panelGeometry.endW = endW
            panelGeometry.endH = endH
            panelGeometry.curW = curW
            panelGeometry.curH = curH
            panelGeometry.anchoredBottom = anchoredBottom
            panelLeftRef[0] = curLeft
            panelTopRef[0] = curTop

            val glassPlaceable = measurables[0].measure(
                Constraints.fixed(
                    curW.roundToInt().coerceAtLeast(1),
                    curH.roundToInt().coerceAtLeast(1),
                ),
            )
            val iconPlaceable = measurables.getOrNull(2)?.measure(Constraints())

            layout(overlayW, overlayH) {
                val x = (curLeft + dragPullX.value).roundToInt()
                val y = (curTop + dragPullY.value).roundToInt()
                glassPlaceable.placeRelative(x, y)
                contentPlaceable.placeRelative(x, y)
                if (iconPlaceable != null) {
                    val alignT = iconAlignT()
                    val iconCx = lerpFloat(curCx, startRect.center.x, alignT)
                    val iconCy = lerpFloat(curCy, startRect.center.y, alignT)
                    iconPlaceable.placeRelative(
                        (iconCx + dragPullX.value - iconPlaceable.width * 0.5f).roundToInt(),
                        (iconCy + dragPullY.value - iconPlaceable.height * 0.5f).roundToInt(),
                    )
                }
            }
        }
    }
}

@Composable
private fun VitroPopoverGlassPane(
    glassShape: CornerBasedShape,
    surfaceAlphaProvider: () -> Float,
    elevationFactorProvider: () -> Float,
    isMorphingBoundsState: State<Boolean>,
    isPaneHiddenState: State<Boolean>,
    isDark: Boolean,
    powerSave: Boolean,
    isFromLargeOrb: Boolean,
    alwaysRenderGlass: Boolean = false,
    usingFallback: Boolean,
    dockShadowCache: Ios27DockElevationRenderCache,
    dockRimCache: Ios27DockElevationRenderCache,
    dockLightRimBrush: Brush,
    palette: AppPalette,
    readingStyle: ReadingStyle,
    backdrop: GlassBackdrop?,
    stableTint: Color,
    glassState: GlassEffectState?,
    fingerPointerProvider: () -> Offset,
    fingerPressed: Boolean,
    showFingerHighlight: Boolean = true,
) {
    val isMorphingBounds = isMorphingBoundsState.value
    val isPaneHidden = isPaneHiddenState.value
    Box(
        modifier = (
            if (isFromLargeOrb) {
                Modifier
            } else {
                Modifier.graphicsLayer { alpha = surfaceAlphaProvider() }
            }
            )
            .drawBehind {
                val elev = elevationFactorProvider()
                if (isFromLargeOrb && !usingFallback && isMorphingBounds && !isPaneHidden && size.width > 1f && size.height > 1f) {
                    dockShadowCache.updateGeometry(glassShape, size, layoutDirection, this, 0f)
                    dockShadowCache.outline?.let { drawOutline(outline = it, color = stableTint) }
                }
                if (!powerSave && !isDark && isFromLargeOrb && !isMorphingBounds && elev > 0.004f) {
                    drawIos27DockOuterShadows(
                        cache = dockShadowCache,
                        shape = glassShape,
                        isDark = false,
                        shadowScale = elev,
                    )
                }
            }
            .ios27GlassSurface(
                shape = glassShape,
                palette = palette,
                style = readingStyle,
                variant = Ios27GlassVariant.Chrome,
                backdrop = backdrop,
                tintOverride = stableTint,
                isInteractive = false,
                state = glassState,
                showContrastBorder = usingFallback,
                shadowScale = 0f,
                isHidden = isPaneHidden || (isFromLargeOrb && !alwaysRenderGlass && isMorphingBounds),
                disableAcrossBlur = !alwaysRenderGlass && isMorphingBounds,
                showFingerHighlight = showFingerHighlight,
                fingerPressedOverride = fingerPressed,
                externalFingerControlled = true,
                fingerPointerProvider = fingerPointerProvider,
            )
            .drawBehind {
                if (!usingFallback && !isDark && isFromLargeOrb) {
                    drawIos27DockOpticalRim(
                        cache = dockRimCache,
                        shape = glassShape,
                        rimBrush = dockLightRimBrush,
                        rimAlpha = elevationFactorProvider(),
                    )
                }
            },
    )
}
