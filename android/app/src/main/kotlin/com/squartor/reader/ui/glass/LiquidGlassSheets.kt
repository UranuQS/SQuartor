package com.squartor.reader.ui.glass

import android.view.Choreographer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.SurfaceMaterialMode
import kotlinx.coroutines.launch
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassEffect
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * 为大卡片（「本周累计阅读」、「在读书籍大卡」）及横向列表卡片（「最近阅读」）提供与日夜按钮 / Dock 同源的 120Hz 液态水滴形变物理：
 * - 按压瞬间液态膨胀（`1.046x` / `1.055x`）并联动增强倒角折射与棱镜色散；
 * - 拖动时根据拉力方向动态移动反向缩放锚点（`transformOrigin`），产生高达 `8.5%` 的顺向拉伸与 `4.2%` 的正交体积守恒挤压；
 * - 松手回弹时触发速度耦合的 `jellySpring` 果冻弹性振荡，彻底消除刚体平移的割裂感！
 */
@Composable
fun Modifier.liquidGlassInteractiveCard(
    palette: AppPalette,
    cornerRadius: Dp = 22.dp,
    maxPullDp: Dp = 18.dp,
    pressScaleTarget: Float = 1.046f,
    stretchRatio: Float = 0.085f,
    verticalOnly: Boolean = false,
    onClick: () -> Unit,
): Modifier {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)

    val offsetX = remember { SimpleSpring(0f) }
    val offsetY = remember { SimpleSpring(0f) }
    val pressScale = remember { SimpleSpring(1f) }
    val lift = remember { SimpleSpring(0f) }
    val jellyX = remember { SimpleSpring(0f) }
    val jellyY = remember { SimpleSpring(0f) }
    val glowAlpha = remember { SimpleSpring(0f) }
    var glowCenter by remember { mutableStateOf<Offset?>(null) }
    var layoutOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    val maxPullPx = with(density) { maxPullDp.toPx() }
    val clickThresholdPx = with(density) { 28.dp.toPx() }
    val choreographer = remember { Choreographer.getInstance() }
    var loopRunning by remember { mutableStateOf(false) }
    var lastNanos by remember { mutableStateOf(0L) }

    val frameCallback = remember(maxPullPx) {
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val dt = if (lastNanos == 0L) 0.008f else ((frameTimeNanos - lastNanos) / 1_000_000_000.0).toFloat()
                lastNanos = frameTimeNanos
                offsetX.step(dt)
                offsetY.step(dt)
                pressScale.step(dt)
                lift.step(dt)
                jellyX.step(dt)
                jellyY.step(dt)
                glowAlpha.step(dt)

                // 当位置弹簧运动时，根据回弹/拖拽速度耦合驱动果冻弹性形变振荡
                if (offsetX.isActive || offsetY.isActive) {
                    val vxNorm = (abs(offsetX.velocity) / (maxPullPx * 10f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val vyNorm = (abs(offsetY.velocity) / (maxPullPx * 10f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val jxTarget = vxNorm * 0.045f
                    val jyTarget = vyNorm * 0.045f
                    if (abs(jxTarget - jellyX.target) > 0.003f) {
                        jellyX.springTo(jxTarget, durationMs = 360, bounce = 0.36)
                    }
                    if (abs(jyTarget - jellyY.target) > 0.003f) {
                        jellyY.springTo(jyTarget, durationMs = 360, bounce = 0.36)
                    }
                } else if (jellyX.target != 0f || jellyY.target != 0f) {
                    jellyX.springTo(0f, durationMs = 420, bounce = 0.38)
                    jellyY.springTo(0f, durationMs = 420, bounce = 0.38)
                }

                val anyActive = offsetX.isActive || offsetY.isActive || pressScale.isActive ||
                    lift.isActive || jellyX.isActive || jellyY.isActive || glowAlpha.isActive
                if (anyActive) {
                    choreographer.postFrameCallback(this)
                } else {
                    loopRunning = false
                    lastNanos = 0L
                }
            }
        }
    }

    fun ensureSpringLoop() {
        if (!loopRunning) {
            loopRunning = true
            lastNanos = 0L
            choreographer.postFrameCallback(frameCallback)
        }
    }

    DisposableEffect(frameCallback) {
        onDispose {
            loopRunning = false
            choreographer.removeFrameCallback(frameCallback)
        }
    }

    return this
        .onGloballyPositioned { coords ->
            layoutOriginInRoot = coords.positionInRoot()
        }
        .pointerInput(verticalOnly, maxPullPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startPos = down.position
                var pointerId = down.id
                var lastRawDx = 0f
                var lastRawDy = 0f
                var handedOffToHorizontalScroll = false
                var committed = true

                glowCenter = startPos
                pressScale.springTo(pressScaleTarget, durationMs = 190, bounce = 0.25)
                lift.springTo(1f, durationMs = 190, bounce = 0.18)
                glowAlpha.springTo(0.08f, durationMs = 140, bounce = 0.0)
                ensureSpringLoop()

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        committed = change != null
                        break
                    }
                    pointerId = change.id
                    glowCenter = change.position
                    lastRawDx = change.position.x - startPos.x
                    lastRawDy = change.position.y - startPos.y

                    if (verticalOnly) {
                        if (!handedOffToHorizontalScroll &&
                            abs(lastRawDx) > viewConfiguration.touchSlop * 1.15f &&
                            abs(lastRawDx) > abs(lastRawDy) * 1.15f
                        ) {
                            handedOffToHorizontalScroll = true
                            offsetY.springTo(0f, durationMs = 300, bounce = 0.26)
                            pressScale.springTo(1f, durationMs = 260, bounce = 0.20)
                            lift.springTo(0f, durationMs = 260, bounce = 0.12)
                            glowAlpha.springTo(0f, durationMs = 240, bounce = 0.0)
                            ensureSpringLoop()
                        }
                        if (!handedOffToHorizontalScroll) {
                            val pulledY = rubberBand2D(lastRawDy, maxPullPx)
                            offsetY.springTo(pulledY, durationMs = 65, bounce = 0.0)
                            ensureSpringLoop()
                            if (abs(lastRawDy) > viewConfiguration.touchSlop * 0.8f) {
                                change.consume()
                            }
                        }
                    } else {
                        val pulledX = rubberBand2D(lastRawDx, maxPullPx)
                        val pulledY = rubberBand2D(lastRawDy, maxPullPx)
                        offsetX.springTo(pulledX, durationMs = 65, bounce = 0.0)
                        offsetY.springTo(pulledY, durationMs = 65, bounce = 0.0)
                        ensureSpringLoop()
                        change.consume()
                    }
                }

                val rawDist = hypot(lastRawDx, lastRawDy)
                offsetX.springTo(0f, durationMs = 430, bounce = 0.34)
                offsetY.springTo(0f, durationMs = 430, bounce = 0.34)
                pressScale.springTo(1f, durationMs = 380, bounce = 0.28)
                lift.springTo(0f, durationMs = 340, bounce = 0.15)
                glowAlpha.springTo(0f, durationMs = 320, bounce = 0.0)
                ensureSpringLoop()

                if (committed && !handedOffToHorizontalScroll && rawDist < clickThresholdPx) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnClick()
                }
            }
        }
        .graphicsLayer {
            val dx = offsetX.value
            val dy = offsetY.value
            val signedX = (dx / maxPullPx.coerceAtLeast(1f)).coerceIn(-1f, 1f)
            val signedY = (dy / maxPullPx.coerceAtLeast(1f)).coerceIn(-1f, 1f)
            val normX = abs(signedX)
            val normY = abs(signedY)

            // 动态反向锚点（反向锚点按压形变：拉向右侧时左侧锚定，水滴向右侧延展）
            transformOrigin = TransformOrigin(
                pivotFractionX = (0.5f - signedX * 0.26f).coerceIn(0.18f, 0.82f),
                pivotFractionY = (0.5f - signedY * 0.26f).coerceIn(0.18f, 0.82f),
            )

            // 顺向水滴拉伸 + 正交方向体积守恒挤压 + 松手果冻振荡 (jellyX / jellyY)
            val totalStretchX = normX * stretchRatio + jellyX.value
            val totalStretchY = normY * stretchRatio + jellyY.value
            val sx = 1f + totalStretchX - totalStretchY * 0.48f
            val sy = 1f + totalStretchY - totalStretchX * 0.48f
            scaleX = pressScale.value * sx
            scaleY = pressScale.value * sy
            translationX = dx
            translationY = dy
        }
        .liquidGlassCard(
            palette = palette,
            cornerRadius = cornerRadius,
            refractionDp = 42.dp,
            bevelDp = 19.dp,
            dispersion = 2.6f,
            originOverride = layoutOriginInRoot,
            dragOffsetPx = Offset(offsetX.value, offsetY.value),
            glowCenterPx = glowCenter,
            glowStrength = glowAlpha.value,
        )
        .clip(squircleShape(cornerRadius))
}

/**
 * 「最近阅读」横向滑动容器（纯正顺滑左右滚动，无上下拉扯形变、无截断）：
 */
@Composable
fun LiquidGlassHorizontalGallery(
    modifier: Modifier = Modifier,
    contentPaddingHorizontal: Dp = 20.dp,
    itemSpacing: Dp = 12.dp,
    verticalAllowance: Dp = 10.dp,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = contentPaddingHorizontal, vertical = verticalAllowance),
        horizontalArrangement = Arrangement.spacedBy(itemSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

/**
 * iOS 26/27 磨砂高阶浮层模态对话框容器：
 * - 在独立 Dialog Window 中不挂载嵌套 Vitro `glassBackdrop`/`glassEffect`（规避 RenderNode 循环引用 SIGSEGV），
 *   改为高质感磨砂渐变层 + 顶部高光釉面 + 镜面细边框 + 柔和阴影；
 * - 强制将 `LocalVitroBackdrop` 与 `LocalLiquidGlassBackdrop` 置空，防止子控件跨 Window 继承或共享 Backdrop。
 */
@Composable
fun LiquidGlassDialog(
    onDismissRequest: () -> Unit,
    palette: AppPalette,
    cornerRadius: Dp = 28.dp,
    properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false),
    content: @Composable BoxScope.() -> Unit,
) {
    val powerSave = LocalPowerSaveMode.current
    val density = LocalDensity.current
    val isLight = palette.isLight
    val dialogShape = RoundedCornerShape(cornerRadius)

    val sheetBrush = remember(isLight) {
        if (isLight) {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.96f),
                    Color(0xFFFAFAFC).copy(alpha = 0.94f),
                    Color(0xFFF3F4F8).copy(alpha = 0.93f),
                ),
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFF23252E).copy(alpha = 0.94f),
                    Color(0xFF1A1C24).copy(alpha = 0.93f),
                    Color(0xFF14161D).copy(alpha = 0.92f),
                ),
            )
        }
    }
    val sheenBrush = remember(isLight) {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = if (isLight) 0.42f else 0.08f),
            0.36f to Color.Transparent,
        )
    }
    val borderBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.48f),
                0.45f to Color.White.copy(alpha = 0.14f),
                1.0f to Color.Black.copy(alpha = 0.05f),
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.16f),
                0.45f to Color.White.copy(alpha = 0.06f),
                1.0f to Color.White.copy(alpha = 0.03f),
            )
        }
    }
    val shadowModifier = if (powerSave) {
        Modifier
    } else {
        Modifier.graphicsLayer {
            shadowElevation = with(density) { 24.dp.toPx() }
            shape = dialogShape
            clip = false
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = properties,
    ) {
        CompositionLocalProvider(
            LocalVitroBackdrop provides null,
            LocalLiquidGlassBackdrop provides null,
            LocalGlassDarkTheme provides !isLight,
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .then(shadowModifier)
                    .clip(dialogShape)
                    .background(sheetBrush)
                    .background(sheenBrush)
                    .border(
                        width = if (isLight) 0.8.dp else 0.75.dp,
                        brush = borderBrush,
                        shape = dialogShape,
                    )
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
                content = content,
            )
        }
    }
}

@Stable
internal class RootModalEntry(
    val token: Any,
    zIndex: Float,
    readingStyle: ReadingStyle,
    surfaceMaterial: SurfaceMaterialMode,
    powerSave: Boolean,
    glassDarkTheme: Boolean?,
    preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop>,
    preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer>,
    content: @Composable () -> Unit,
) {
    var zIndex by mutableFloatStateOf(zIndex)
    var readingStyle by mutableStateOf(readingStyle)
    var surfaceMaterial by mutableStateOf(surfaceMaterial)
    var powerSave by mutableStateOf(powerSave)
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

    internal fun upsert(
        token: Any,
        zIndex: Float,
        readingStyle: ReadingStyle,
        surfaceMaterial: SurfaceMaterialMode,
        powerSave: Boolean,
        glassDarkTheme: Boolean?,
        preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop> = emptyList(),
        preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer> = emptyList(),
        content: @Composable () -> Unit,
    ) {
        val existing = entries.firstOrNull { it.token === token }
        if (existing != null) {
            existing.zIndex = zIndex
            existing.readingStyle = readingStyle
            existing.surfaceMaterial = surfaceMaterial
            existing.powerSave = powerSave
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
                    surfaceMaterial = surfaceMaterial,
                    powerSave = powerSave,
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
    val entries = hostState.entries
    if (entries.isEmpty()) return

    Box(modifier = modifier.fillMaxSize()) {
        for (entry in entries) {
            key(entry.token) {
                CompositionLocalProvider(
                    LocalReadingStyle provides entry.readingStyle,
                    LocalSurfaceMaterialMode provides entry.surfaceMaterial,
                    LocalPowerSaveMode provides entry.powerSave,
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
        val surfaceMaterial = LocalSurfaceMaterialMode.current
        val powerSave = LocalPowerSaveMode.current
        val glassDarkTheme = LocalGlassDarkTheme.current
        val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
        val preBlurredLayers = LocalPreBlurredVitroLayers.current
        SideEffect {
            if (isRendered) {
                host.upsert(
                    token = token,
                    zIndex = zIndex,
                    readingStyle = readingStyle,
                    surfaceMaterial = surfaceMaterial,
                    powerSave = powerSave,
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
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val isCleanMinimal = surfaceMaterial == SurfaceMaterialMode.cleanMinimal
    val isolatedBackdrop = if (isCleanMinimal) null else rememberIsolatedVitroBackdrop(backdrop)
    val sheetTint = remember(palette.isLight, readingStyle.glassBlurLevel, isCleanMinimal) {
        if (isCleanMinimal) {
            if (palette.isLight) Color(0xFFFFFFFF) else Color(0xFF1C1C1E)
        } else {
            val blur = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
            if (!palette.isLight) {
                Color(0xFF1A1D26).copy(alpha = (0.44f + blur * 0.20f).coerceIn(0.42f, 0.68f))
            } else {
                Color(0xFFF7F8FC).copy(alpha = (0.48f + blur * 0.20f).coerceIn(0.46f, 0.72f))
            }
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
                Color.Black.copy(alpha = (if (palette.isLight) 0.20f else 0.36f) * alphaProgress.coerceIn(0f, 1f)),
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
                    if (!isCleanMinimal && isolatedBackdrop != null) {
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
                .then(
                    if (isCleanMinimal) {
                        Modifier
                            .clip(modalShape)
                            .background(sheetTint, modalShape)
                            .border(
                                width = 0.6.dp,
                                color = if (palette.isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f),
                                shape = modalShape,
                            )
                    } else {
                        Modifier.ios27GlassSurface(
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
                    },
                )
                .padding(horizontal = 22.dp, vertical = 20.dp),
        ) {
            CompositionLocalProvider(
                LocalVitroBackdrop provides null,
                LocalLiquidGlassBackdrop provides null,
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
 * 并在 `纯净质感` 下呈现正统 Apple iOS 分组卡片底色与下滑关闭手势。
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
        val surfaceMaterial = LocalSurfaceMaterialMode.current
        val powerSave = LocalPowerSaveMode.current
        val glassDarkTheme = LocalGlassDarkTheme.current
        val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
        val preBlurredLayers = LocalPreBlurredVitroLayers.current
        SideEffect {
            if (isRendered) {
                host.upsert(
                    token = token,
                    zIndex = zIndex,
                    readingStyle = readingStyle,
                    surfaceMaterial = surfaceMaterial,
                    powerSave = powerSave,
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
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val isCleanMinimal = surfaceMaterial == SurfaceMaterialMode.cleanMinimal
    val useOpaqueIosSurface = isCleanMinimal || preferOpaqueIosSheet
    val isolatedBackdrop = if (useOpaqueIosSurface) null else rememberIsolatedVitroBackdrop(backdrop)
    val sheetTint = remember(palette.isLight, readingStyle.glassBlurLevel, useOpaqueIosSurface, tintOverride) {
        if (tintOverride != Color.Unspecified) {
            tintOverride
        } else if (useOpaqueIosSurface) {
            if (palette.isLight) Color(0xFFF2F2F7) else Color(0xFF1C1C1E)
        } else {
            val blur = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
            if (!palette.isLight) {
                Color(0xFF1A1D26).copy(alpha = (0.42f + blur * 0.20f).coerceIn(0.40f, 0.66f))
            } else {
                Color(0xFFF7F8FC).copy(alpha = (0.46f + blur * 0.20f).coerceIn(0.44f, 0.70f))
            }
        }
    }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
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
                    alpha = (if (palette.isLight) 0.20f else 0.36f) *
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
        Box(
            modifier = Modifier
                .then(if (fillHeightSymmetric) Modifier.statusBarsPadding() else Modifier)
                .navigationBarsPadding()
                .imePadding()
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = if (fillHeightSymmetric) bottomPadding else 0.dp,
                    bottom = bottomPadding,
                )
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .then(if (fillHeightSymmetric) Modifier.fillMaxHeight() else Modifier)
                .onSizeChanged { sz ->
                    if (sz.height > 0) sheetHeightPx = sz.height.toFloat()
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
                        )
                            .border(width = 0.7.dp, brush = cleanBorderBrush, shape = sheetShape)
                    },
                )
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        ) {
            CompositionLocalProvider(
                LocalVitroBackdrop provides null,
                LocalLiquidGlassBackdrop provides null,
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
