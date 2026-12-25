package com.squartor.reader.ui.glass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import kotlinx.coroutines.launch
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import kotlin.math.max

@Stable
internal class RootModalEntry(
    val token: Any,
    zIndex: Float,
    readingStyle: ReadingStyle,
    glassDarkTheme: Boolean?,
    preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop>,
    preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer>,
    content: @Composable () -> Unit,
) {
    var zIndex by mutableFloatStateOf(zIndex)
    var readingStyle by mutableStateOf(readingStyle)
    var glassDarkTheme by mutableStateOf(glassDarkTheme)
    var preBlurredBackdrops by mutableStateOf(preBlurredBackdrops)
    var preBlurredLayers by mutableStateOf(preBlurredLayers)
    var content by mutableStateOf(content)
}

/**
 * 根级窗内 Modal / BottomSheet 托举宿主状态：
 * 将嵌套在各 Tab / 子页中的 `InWindowVitroModal` 与 `InWindowVitroBottomSheet`
 * 统一托举至 `MainAppShell` 根层（严格位于主 Dock 之上），彻底杜绝底部操作按钮被主 Dock 遮挡。
 */
@Stable
class RootModalHostState internal constructor() {
    internal val entries = mutableStateListOf<RootModalEntry>()

    /**
     * Live `0f..1f` eased progress of the active full-screen Cupertino page-sheet modal (if any).
     * Read inside `MainAppShell`'s `graphicsLayer` / `drawWithContent` so the underlying app stage
     * recedes in exact 0-frame-lag lockstep (`scale 1.0 -> 0.9165`, `16dp` rounded corners, subtle
     * top ledge veil) with zero root recomposition.
     */
    internal var activeFullScreenSheetBgProgress by mutableStateOf<State<Float>?>(null)

    internal fun upsert(
        token: Any,
        zIndex: Float,
        readingStyle: ReadingStyle,
        glassDarkTheme: Boolean?,
        preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop> = emptyList(),
        preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer> = emptyList(),
        content: @Composable () -> Unit,
    ) {
        val existing = entries.firstOrNull { it.token === token }
        if (existing != null) {
            existing.zIndex = zIndex
            existing.readingStyle = readingStyle
            existing.glassDarkTheme = glassDarkTheme
            existing.preBlurredBackdrops = preBlurredBackdrops
            existing.preBlurredLayers = preBlurredLayers
            existing.content = content
        } else {
            entries.add(
                RootModalEntry(
                    token = token,
                    zIndex = zIndex,
                    readingStyle = readingStyle,
                    glassDarkTheme = glassDarkTheme,
                    preBlurredBackdrops = preBlurredBackdrops,
                    preBlurredLayers = preBlurredLayers,
                    content = content,
                ),
            )
        }
    }

    internal fun remove(token: Any) {
        entries.removeAll { it.token === token }
    }
}

@Composable
fun rememberRootModalHostState(): RootModalHostState =
    remember { RootModalHostState() }

val LocalRootModalHost = staticCompositionLocalOf<RootModalHostState?> { null }

/**
 * 根级 Modal / BottomSheet 叠加宿主：挂载在 `MainAppShell` 顶层（高于主 Dock `zIndex 72f`）。
 */
@Composable
fun RootModalOverlayHost(
    hostState: RootModalHostState,
    modifier: Modifier = Modifier,
) {
    val modalPopoverHost = rememberVitroPopoverHostState()
    val entries = hostState.entries
    if (entries.isEmpty()) {
        LaunchedEffect(modalPopoverHost) {
            modalPopoverHost.dismissAndEvictAll()
        }
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalVitroPopoverHost provides modalPopoverHost,
        ) {
            for (entry in entries) {
                key(entry.token) {
                    CompositionLocalProvider(
                        LocalReadingStyle provides entry.readingStyle,
                        LocalGlassDarkTheme provides entry.glassDarkTheme,
                        LocalPreBlurredVitroBackdrops provides entry.preBlurredBackdrops,
                        LocalPreBlurredVitroLayers provides entry.preBlurredLayers,
                    ) {
                        Box(modifier = Modifier.fillMaxSize().zIndex(entry.zIndex)) {
                            entry.content()
                        }
                    }
                }
            }
        }
        // Host popovers opened inside lifted modals/sheets (e.g. S3 preset picker inside
        // CloudSyncConfigBottomSheet at z=85f) strictly above all modal entries so they are
        // never obscured behind the sheet by the lower z=69f global popover host.
        Box(modifier = Modifier.fillMaxSize().zIndex(1000f)) {
            VitroPopoverOverlayHost(hostState = modalPopoverHost)
        }
    }
}

/**
 * 窗内无界 Vitro 液态玻璃居中弹窗：
 * 替代跨 Window `Dialog`，保留实时 Backdrop 折射与暗霜质感，零外框线、零独立 Window 黑闪。
 * 当 `LocalRootModalHost.current != null` 时自动托举至根级 `RootModalOverlayHost`，确保始终浮于主 Dock 之上。
 */
@Composable
fun InWindowVitroModal(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    zIndex: Float = 50f,
    cornerRadius: Dp = 28.dp,
    maxWidth: Dp = 360.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = visible
    val isRendered = visibleState.currentState || visibleState.targetState

    val host = LocalRootModalHost.current
    if (host != null) {
        val token = remember { Any() }
        val readingStyle = LocalReadingStyle.current
        val glassDarkTheme = LocalGlassDarkTheme.current
        val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
        val preBlurredLayers = LocalPreBlurredVitroLayers.current
        SideEffect {
            if (isRendered) {
                host.upsert(
                    token = token,
                    zIndex = zIndex,
                    readingStyle = readingStyle,
                    glassDarkTheme = glassDarkTheme,
                    preBlurredBackdrops = preBlurredBackdrops,
                    preBlurredLayers = preBlurredLayers,
                ) {
                    InWindowVitroModalCore(
                        visibleState = visibleState,
                        visible = visible,
                        onDismissRequest = onDismissRequest,
                        palette = palette,
                        backdrop = backdrop,
                        zIndex = zIndex,
                        cornerRadius = cornerRadius,
                        maxWidth = maxWidth,
                        content = content,
                    )
                }
            } else {
                host.remove(token)
            }
        }
        DisposableEffect(host, token) {
            onDispose { host.remove(token) }
        }
        return
    }

    if (!isRendered) return
    InWindowVitroModalCore(
        visibleState = visibleState,
        visible = visible,
        onDismissRequest = onDismissRequest,
        palette = palette,
        backdrop = backdrop,
        zIndex = zIndex,
        cornerRadius = cornerRadius,
        maxWidth = maxWidth,
        content = content,
    )
}

@Composable
private fun InWindowVitroModalCore(
    visibleState: MutableTransitionState<Boolean>,
    visible: Boolean,
    onDismissRequest: () -> Unit,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    zIndex: Float,
    cornerRadius: Dp,
    maxWidth: Dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(enabled = visible, onBack = onDismissRequest)

    val transition = rememberTransition(
        transitionState = visibleState,
        label = "inWindowVitroModalTransition",
    )
    val scaleProgress by transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.78f, stiffness = 440f)
            } else {
                spring(dampingRatio = 0.96f, stiffness = 560f)
            }
        },
        label = "inWindowVitroModalScale",
    ) { shown -> if (shown) 1f else 0f }
    val alphaProgress by transition.animateFloat(
        transitionSpec = {
            tween(durationMillis = if (targetState) 180 else 140)
        },
        label = "inWindowVitroModalAlpha",
    ) { shown -> if (shown) 1f else 0f }

    val readingStyle = LocalReadingStyle.current
    val isolatedBackdrop = rememberIsolatedVitroBackdrop(backdrop)
    val sheetTint = remember(palette.isLight, readingStyle.glassBlurLevel) {
        val blur = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
        // iOS 26 Liquid Glass modal: dark uses deep obsidian tint; light aligns with Apple's
        // official iOS UI Kit Regular Light (~32% white) so edge refraction & cover vibrancy shine through.
        if (!palette.isLight) {
            Color(0xFF0E0F15).copy(alpha = (0.58f + blur * 0.12f).coerceIn(0.56f, 0.70f))
        } else {
            Color(0xFFFDFDFF).copy(alpha = (0.30f + blur * 0.12f).coerceIn(0.28f, 0.42f))
        }
    }
    val modalShape = RoundedCornerShape(cornerRadius)
    val scrimInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(zIndex)
            .background(
                Color.Black.copy(alpha = (if (palette.isLight) 0.28f else 0.44f) * alphaProgress.coerceIn(0f, 1f)),
            )
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                onClick = onDismissRequest,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .imePadding()
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .then(
                    if (isolatedBackdrop != null) {
                        Modifier.drawBehind {
                            syncVitroBackdropCoordinates(from = backdrop, to = isolatedBackdrop)
                        }
                    } else {
                        Modifier
                    },
                )
                .graphicsLayer {
                    val s = 0.88f + 0.12f * scaleProgress
                    scaleX = s
                    scaleY = s
                    alpha = alphaProgress.coerceIn(0f, 1f)
                }
                .clickable(
                    interactionSource = cardInteraction,
                    indication = null,
                ) {}
                .ios27GlassSurface(
                    shape = modalShape,
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.ReaderSheet,
                    backdrop = isolatedBackdrop,
                    tintOverride = sheetTint,
                    isInteractive = false,
                    state = null,
                    showContrastBorder = false,
                    darkPaperOverride = !palette.isLight,
                    showFingerHighlight = false,
                )
                .padding(horizontal = 22.dp, vertical = 20.dp),
        ) {
            CompositionLocalProvider(
                LocalVitroBackdrop provides null,
                LocalGlassDarkTheme provides !palette.isLight,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
        }
    }
}

/**
 * 窗内悬浮式无界 Vitro 液态玻璃底部面板：
 * 替代 Material3 `ModalBottomSheet`，消除原生边框与深色泛白断层；
 * 当 `LocalRootModalHost.current != null` 时自动托举至根级 `RootModalOverlayHost`，浮于主 Dock 之上，
 * 并在 `preferOpaqueIosSheet` 下呈现正统 Apple iOS 分组卡片底色与下滑关闭手势。
 */
@Composable
fun InWindowVitroBottomSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    zIndex: Float = 50f,
    bottomPadding: Dp = 20.dp,
    showGrabber: Boolean = true,
    horizontalPadding: Dp = 20.dp,
    verticalPadding: Dp = 16.dp,
    preferOpaqueIosSheet: Boolean = false,
    tintOverride: Color = Color.Unspecified,
    enableDragToDismiss: Boolean = true,
    fillHeightSymmetric: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = visible
    val isRendered = visibleState.currentState || visibleState.targetState

    val host = LocalRootModalHost.current
    if (host != null) {
        val token = remember { Any() }
        val readingStyle = LocalReadingStyle.current
        val glassDarkTheme = LocalGlassDarkTheme.current
        val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
        val preBlurredLayers = LocalPreBlurredVitroLayers.current
        SideEffect {
            if (isRendered) {
                host.upsert(
                    token = token,
                    zIndex = zIndex,
                    readingStyle = readingStyle,
                    glassDarkTheme = glassDarkTheme,
                    preBlurredBackdrops = preBlurredBackdrops,
                    preBlurredLayers = preBlurredLayers,
                ) {
                    InWindowVitroBottomSheetCore(
                        visibleState = visibleState,
                        visible = visible,
                        onDismissRequest = onDismissRequest,
                        palette = palette,
                        backdrop = backdrop,
                        zIndex = zIndex,
                        bottomPadding = bottomPadding,
                        showGrabber = showGrabber,
                        horizontalPadding = horizontalPadding,
                        verticalPadding = verticalPadding,
                        preferOpaqueIosSheet = preferOpaqueIosSheet,
                        tintOverride = tintOverride,
                        enableDragToDismiss = enableDragToDismiss,
                        fillHeightSymmetric = fillHeightSymmetric,
                        content = content,
                    )
                }
            } else {
                host.remove(token)
            }
        }
        DisposableEffect(host, token) {
            onDispose { host.remove(token) }
        }
        return
    }

    if (!isRendered) return
    InWindowVitroBottomSheetCore(
        visibleState = visibleState,
        visible = visible,
        onDismissRequest = onDismissRequest,
        palette = palette,
        backdrop = backdrop,
        zIndex = zIndex,
        bottomPadding = bottomPadding,
        showGrabber = showGrabber,
        horizontalPadding = horizontalPadding,
        verticalPadding = verticalPadding,
        preferOpaqueIosSheet = preferOpaqueIosSheet,
        tintOverride = tintOverride,
        enableDragToDismiss = enableDragToDismiss,
        fillHeightSymmetric = fillHeightSymmetric,
        content = content,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InWindowVitroBottomSheetCore(
    visibleState: MutableTransitionState<Boolean>,
    visible: Boolean,
    onDismissRequest: () -> Unit,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    zIndex: Float,
    bottomPadding: Dp,
    showGrabber: Boolean,
    horizontalPadding: Dp,
    verticalPadding: Dp,
    preferOpaqueIosSheet: Boolean,
    tintOverride: Color = Color.Unspecified,
    enableDragToDismiss: Boolean = true,
    fillHeightSymmetric: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(enabled = visible, onBack = onDismissRequest)

    val transition = rememberTransition(
        transitionState = visibleState,
        label = "inWindowVitroBottomSheetTransition",
    )
    val slideProgress by transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                // Apple iOS 26 nonlinear bottom sheet spring: brisk launch from below screen edge
                // followed by long silky deceleration into place.
                spring(dampingRatio = 0.80f, stiffness = 360f, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = 0.94f, stiffness = 520f, visibilityThreshold = 0.001f)
            }
        },
        label = "inWindowVitroBottomSheetSlide",
    ) { shown -> if (shown) 1f else 0f }
    val alphaProgress by transition.animateFloat(
        transitionSpec = {
            tween(durationMillis = if (targetState) 115 else 130)
        },
        label = "inWindowVitroBottomSheetAlpha",
    ) { shown -> if (shown) 1f else 0f }

    val density = LocalDensity.current
    val readingStyle = LocalReadingStyle.current
    val useOpaqueIosSurface = preferOpaqueIosSheet
    val isolatedBackdrop = if (useOpaqueIosSurface) null else rememberIsolatedVitroBackdrop(backdrop)
    val sheetTint = remember(palette.isLight, readingStyle.glassBlurLevel, useOpaqueIosSurface, fillHeightSymmetric, tintOverride) {
        if (tintOverride != Color.Unspecified) {
            tintOverride
        } else if (useOpaqueIosSurface) {
            if (palette.isLight) Color(0xFFF2F2F7) else Color(0xFF1C1C1E)
        } else if (fillHeightSymmetric) {
            // iOS 26 WWDC25 full-height sheet transitions to high-coverage surface for dense forms/WebViews
            if (palette.isLight) Color(0xFFF7F8FC).copy(alpha = 0.92f) else Color(0xFF1A1D26).copy(alpha = 0.92f)
        } else {
            val blur = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
            // iOS 26 Liquid Glass partial-height sheet: dark uses deep obsidian tint; light aligns with
            // Apple's official iOS UI Kit Regular Light (~32% white) instead of opaque milky washout.
            if (!palette.isLight) {
                Color(0xFF0E0F15).copy(alpha = (0.58f + blur * 0.12f).coerceIn(0.56f, 0.70f))
            } else {
                Color(0xFFFDFDFF).copy(alpha = (0.30f + blur * 0.12f).coerceIn(0.28f, 0.42f))
            }
        }
    }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    var sheetRestOriginInRoot by remember { mutableStateOf<Offset?>(null) }
    var sheetSizePx by remember { mutableStateOf(IntSize.Zero) }
    val bottomTravelPx = with(density) { (bottomPadding + 72.dp).toPx() }
    val dismissThresholdPx = with(density) { 84.dp.toPx() }
    val dragOffsetAnim = remember { Animatable(0f) }
    val dragScope = rememberCoroutineScope()
    val latestOnDismiss by rememberUpdatedState(onDismissRequest)
    LaunchedEffect(visible) {
        if (visible && dragOffsetAnim.value != 0f) {
            dragOffsetAnim.snapTo(0f)
        }
    }

    val sheetShape = RoundedCornerShape(30.dp)
    val scrimInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }
    val cleanBorderBrush = remember(palette.isLight) {
        if (palette.isLight) {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.92f),
                0.28f to Color.Black.copy(alpha = 0.055f),
                1f to Color.Black.copy(alpha = 0.085f),
            )
        } else {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.24f),
                0.35f to Color.White.copy(alpha = 0.08f),
                1f to Color.White.copy(alpha = 0.10f),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(zIndex)
            .background(
                Color.Black.copy(
                    alpha = (if (palette.isLight) 0.28f else 0.44f) *
                        alphaProgress.coerceIn(0f, 1f) *
                        (1f - (dragOffsetAnim.value / (dismissThresholdPx * 2.6f)).coerceIn(0f, 0.65f)),
                ),
            )
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                onClick = onDismissRequest,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val stableTopInset = if (fillHeightSymmetric) {
            maxOf(
                WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
                WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
            )
        } else {
            0.dp
        }
        val stableBottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
        Box(
            modifier = Modifier
                .imePadding()
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = if (fillHeightSymmetric) stableTopInset + bottomPadding else 0.dp,
                    bottom = stableBottomInset + bottomPadding,
                )
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .then(if (fillHeightSymmetric) Modifier.fillMaxHeight() else Modifier)
                .onSizeChanged { sz ->
                    if (sz.height > 0) sheetHeightPx = sz.height.toFloat()
                    if (sz.width > 0 && sz.height > 0) sheetSizePx = sz
                }
                .onGloballyPositioned { coords ->
                    // Capture resting layout origin BEFORE graphicsLayer translationY so backdrop
                    // sampling tracks live drag-to-dismiss offsets 1:1 without bottom-edge clamping.
                    if (coords.isAttached) {
                        sheetRestOriginInRoot = coords.positionInRoot()
                    }
                }
                .then(
                    if (!useOpaqueIosSurface && isolatedBackdrop != null) {
                        Modifier.drawBehind {
                            syncVitroBackdropCoordinates(from = backdrop, to = isolatedBackdrop)
                        }
                    } else {
                        Modifier
                    },
                )
                .graphicsLayer {
                    val travel = (sheetHeightPx.coerceAtLeast(320f) + bottomTravelPx)
                    val p = slideProgress.coerceIn(0f, 1.04f)
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    scaleX = 0.95f + 0.05f * p
                    scaleY = 0.96f + 0.04f * p
                    translationY = (1f - slideProgress) * travel + dragOffsetAnim.value.coerceAtLeast(0f)
                    alpha = alphaProgress.coerceIn(0f, 1f)
                }
                .then(
                    if (enableDragToDismiss) {
                        Modifier.pointerInput(visible) {
                            if (!visible) return@pointerInput
                            detectVerticalDragGestures(
                                onVerticalDrag = { change, dragAmount ->
                                    val next = (dragOffsetAnim.value + dragAmount).coerceAtLeast(0f)
                                    if (dragAmount > 0f || dragOffsetAnim.value > 0f) {
                                        change.consume()
                                        dragScope.launch { dragOffsetAnim.snapTo(next) }
                                    }
                                },
                                onDragEnd = {
                                    if (dragOffsetAnim.value >= dismissThresholdPx) {
                                        latestOnDismiss()
                                    } else {
                                        dragScope.launch {
                                            dragOffsetAnim.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 460f))
                                        }
                                    }
                                },
                                onDragCancel = {
                                    dragScope.launch {
                                        dragOffsetAnim.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 460f))
                                    }
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .clickable(
                    interactionSource = cardInteraction,
                    indication = null,
                ) {}
                .then(
                    if (useOpaqueIosSurface) {
                        Modifier
                            .clip(sheetShape)
                            .background(sheetTint, sheetShape)
                            .border(width = 0.75.dp, brush = cleanBorderBrush, shape = sheetShape)
                    } else {
                        Modifier.ios27GlassSurface(
                            shape = sheetShape,
                            palette = palette,
                            style = readingStyle,
                            variant = Ios27GlassVariant.ReaderSheet,
                            backdrop = isolatedBackdrop,
                            tintOverride = sheetTint,
                            isInteractive = false,
                            state = null,
                            showContrastBorder = false,
                            darkPaperOverride = !palette.isLight,
                            showFingerHighlight = false,
                            backdropSampleRectProvider = { bCoords ->
                                val restPos = sheetRestOriginInRoot
                                val sz = sheetSizePx
                                if (restPos != null && sz.width > 1 && sz.height > 1 && bCoords.isAttached) {
                                    val bOrigin = bCoords.positionInRoot()
                                    val travel = (sheetHeightPx.coerceAtLeast(320f) + bottomTravelPx)
                                    val liveTransY = (1f - slideProgress) * travel + dragOffsetAnim.value.coerceAtLeast(0f)
                                    val relX = restPos.x - bOrigin.x
                                    val relY = (restPos.y - bOrigin.y) + liveTransY
                                    Rect(
                                        left = relX,
                                        top = relY,
                                        right = relX + sz.width.toFloat(),
                                        bottom = relY + sz.height.toFloat(),
                                    )
                                } else {
                                    Rect.Zero
                                }
                            },
                        )
                    },
                )
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        ) {
            CompositionLocalProvider(
                LocalVitroBackdrop provides null,
                LocalGlassDarkTheme provides !palette.isLight,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (fillHeightSymmetric) Modifier.fillMaxHeight() else Modifier),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (showGrabber) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .width(36.dp)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(palette.text.copy(alpha = if (palette.isLight) 0.18f else 0.24f)),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    content()
                }
            }
        }
    }
}

/**
 * Exact three-point cubic curve matching Flutter's `Curves.fastEaseInToSlowEaseOut` used by
 * `CupertinoSheetTransition` (fitted directly against physical iOS `UIModalPresentationPageSheet`).
 */
private val CupertinoSheetFirstCubic = CubicBezierEasing(0.282828f, 0.044362f, 0.545455f, 0.570240f)
private val CupertinoSheetSecondCubic = CubicBezierEasing(0.208853f, 1.0f, 0.434539f, 0.976035f)
internal val CupertinoSheetFastEaseInToSlowEaseOut = Easing { fraction ->
    val t = fraction.coerceIn(0f, 1f)
    if (t <= 0.198f) {
        CupertinoSheetFirstCubic.transform(t / 0.198f) * 0.541f
    } else {
        0.541f + CupertinoSheetSecondCubic.transform((t - 0.198f) / 0.802f) * 0.459f
    }
}

/**
 * Exact background recede curve matching Flutter's `Curves.linearToEaseOut` used by
 * `CupertinoSheetTransition` (`Cubic(0.35, 0.91, 0.33, 0.97)`).
 */
internal val CupertinoSheetLinearToEaseOut = CubicBezierEasing(0.35f, 0.91f, 0.33f, 0.97f)

internal const val CUPERTINO_SHEET_ENTER_DURATION_MS = 500
internal const val CUPERTINO_SHEET_EXIT_DURATION_MS = 420
internal const val CUPERTINO_SHEET_BG_SCALE_DROP = 0.0835f

/**
 * Full-screen root-lifted modal overlay container implementing Apple's `UIModalPresentationPageSheet`
 * stacked card transition (`CupertinoSheetTransition` parity):
 * - Foreground sheet stays 100% opaque (`alpha = 1f`, zero fade-in flash) and glides from `100%`
 *   bottom edge using [CupertinoSheetFastEaseInToSlowEaseOut] (`500ms` enter / `420ms` exit).
 * - Background app stage synchronously recedes via [RootModalHostState.activeFullScreenSheetBgProgress]
 *   using [CupertinoSheetLinearToEaseOut] (`scale 1.0 -> 0.9165`, top-center pivot, rounded corners).
 */
@Composable
fun LiquidGlassFullScreenOverlay(
    visible: Boolean,
    palette: AppPalette,
    zIndex: Float = 96f,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = visible
    val isRendered = visibleState.currentState || visibleState.targetState

    val host = LocalRootModalHost.current
    if (host != null) {
        val token = remember { Any() }
        val readingStyle = LocalReadingStyle.current
        val glassDarkTheme = LocalGlassDarkTheme.current
        val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
        val preBlurredLayers = LocalPreBlurredVitroLayers.current
        SideEffect {
            if (isRendered) {
                host.upsert(
                    token = token,
                    zIndex = zIndex,
                    readingStyle = readingStyle,
                    glassDarkTheme = glassDarkTheme,
                    preBlurredBackdrops = preBlurredBackdrops,
                    preBlurredLayers = preBlurredLayers,
                ) {
                    LiquidGlassFullScreenOverlayCore(
                        visibleState = visibleState,
                        palette = palette,
                        host = host,
                        onDismissRequest = onDismissRequest,
                        content = content,
                    )
                }
            } else {
                host.remove(token)
            }
        }
        DisposableEffect(host, token) {
            onDispose { host.remove(token) }
        }
    } else if (isRendered) {
        Box(modifier = Modifier.fillMaxSize().zIndex(zIndex)) {
            LiquidGlassFullScreenOverlayCore(
                visibleState = visibleState,
                palette = palette,
                host = null,
                onDismissRequest = onDismissRequest,
                content = content,
            )
        }
    }
}

@Composable
private fun LiquidGlassFullScreenOverlayCore(
    visibleState: MutableTransitionState<Boolean>,
    palette: AppPalette,
    host: RootModalHostState?,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val transition = rememberTransition(visibleState, label = "liquidGlassFullScreenOverlay")
    val fgProgress by transition.animateFloat(
        transitionSpec = {
            tween(
                durationMillis = if (targetState) CUPERTINO_SHEET_ENTER_DURATION_MS else CUPERTINO_SHEET_EXIT_DURATION_MS,
                easing = CupertinoSheetFastEaseInToSlowEaseOut,
            )
        },
        label = "cupertinoSheetFgProgress",
    ) { shown -> if (shown) 1f else 0f }

    val bgProgressState = transition.animateFloat(
        transitionSpec = {
            tween(
                durationMillis = if (targetState) CUPERTINO_SHEET_ENTER_DURATION_MS else CUPERTINO_SHEET_EXIT_DURATION_MS,
                easing = CupertinoSheetLinearToEaseOut,
            )
        },
        label = "cupertinoSheetBgProgress",
    ) { shown -> if (shown) 1f else 0f }

    DisposableEffect(host, bgProgressState) {
        host?.activeFullScreenSheetBgProgress = bgProgressState
        onDispose {
            if (host?.activeFullScreenSheetBgProgress === bgProgressState) {
                host.activeFullScreenSheetBgProgress = null
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Transparent tap-to-dismiss barrier over the exposed stacked background ledge (the black
        // stage backdrop and Apple's 10% receding-card veil are rendered directly in MainAppShell).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (host == null) {
                        Color.Black.copy(alpha = (if (palette.isLight) 0.24f else 0.50f) * bgProgressState.value.coerceIn(0f, 1f))
                    } else {
                        Color.Transparent
                    },
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest,
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = fgProgress.coerceIn(0f, 1f)
                    translationY = size.height * (1f - p)
                    alpha = if (p <= 0.0005f) 0f else 1f
                },
        ) {
            CompositionLocalProvider(
                LocalVitroBackdrop provides null,
                LocalGlassDarkTheme provides !palette.isLight,
            ) {
                content()
            }
        }
    }
}
