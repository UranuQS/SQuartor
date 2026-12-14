package com.squartor.reader

import android.view.Choreographer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlinx.coroutines.Job
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.roundToInt
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import io.github.itshedimisawi.vitro.GlassBackdrop
import com.squartor.reader.ui.screens.ShelfActionPillItem
import com.squartor.reader.ui.screens.StatsGranularity

/**
 * Flat idle-captured bitmap snapshot of a settled Front-face top bar (`在读` or `统计海报`), drawn
 * directly inside the receding Front face card during T1 vertical Sheet Deck transitions so the
 * old top capsules recede naturally with the Front face while live Back capsules ride up inside
 * the rising Back sheet.
 *
 * Uses a flat `ImageBitmap` (baked asynchronously strictly at rest via `toImageBitmap()`) rather
 * than replaying a live `GraphicsLayer` inside `rootVitro`, which eliminates both:
 * 1) HWUI `RenderNode::prepareTreeImpl` infinite recursion (`rootVitro -> ReadingNow -> topBar -> rootVitro`),
 * 2) mid-flight `leftFgLayer`/`rightFgLayer` mutation leakage when live SharedTopChromeBar switches to Back.
 */
internal class DualFaceFrontTopBarSnapshot {
    var layer: GraphicsLayer? = null
    var frozenBitmap: ImageBitmap? = null
    var recordedThemeKey: Int = 0
    var recordedContentKey: Int = 0
    var recordedPadPx: Int = 0
    var recordedTopPx: Float = 0f
    var pendingBakeThemeKey: Int = 0
    var pendingBakeContentKey: Int = 0
    var pendingBakePadPx: Int = 0
    var pendingBakeTopPx: Float = 0f
    val recordSeqState = mutableIntStateOf(0)

    fun clear() {
        frozenBitmap = null
        recordedContentKey = 0
        pendingBakeContentKey = 0
    }

    fun drawIfValid(drawScope: DrawScope, expectedThemeKey: Int) {
        val bmp = frozenBitmap ?: return
        if (recordedThemeKey != expectedThemeKey) return
        val pad = recordedPadPx
        drawScope.drawImage(
            image = bmp,
            dstOffset = IntOffset(-pad, (recordedTopPx - pad).roundToInt()),
            filterQuality = FilterQuality.Low,
        )
    }
}

/**
 * 「在读」(Tab 0)、「书架」(Tab 1) 与「统计」(Tab 2) 共用的常驻顶部悬浮液态玻璃控制栏宿主：
 * 切换 Tab 0 ↔ Tab 1 ↔ Tab 2 时，左右两个液态玻璃胶囊不随页面滑出，而是固定在顶部原地弹性形变
 * （[● 在读 | 背景滤镜 ⌄] ↔ [● 书架 | 默认书架 ⌄] ↔ [● 统计 | 本周 · 48分钟 ⌄] / [‹ 系列名 | N卷]，
 *   [☀/🌙/◐] 44dp 圆球 ↔ [🔍 ≡ ⋯] 132dp 胶囊 ↔ [按单本/按系列 | 🖼] 合并胶囊），
 * 仅在跨 {0,1,2} ↔ 设置(Tab 3) 时随页面同步水平滑入/滑出；统一采用 Vitro 液态玻璃材质与果冻弹性拖拽回弹手感。
 */
@Stable
internal class SharedTopChromeHost {
    // Tab 0 (在读)
    var tab0AccentColor by mutableStateOf(Color.Unspecified)
    var tab0BadgeText by mutableStateOf<String?>("背景滤镜")
    var tab0Collapsed by mutableStateOf(false)
    var tab0ButtonRevealProgress by mutableFloatStateOf(1f)
    var tab0OnToggleBrightness by mutableStateOf<((Offset) -> Unit)?>(null)
    var tab0LeftPillHidden by mutableStateOf(false)
    var tab0LeftPillVisibilityProvider by mutableStateOf<(() -> Float)?>(null)
    var tab0OnLeftAnchorBounds by mutableStateOf<((Rect) -> Unit)?>(null)
    var tab0OnToggleStyleSheet by mutableStateOf<(() -> Unit)?>(null)
    var tab0FootprintMorphContent by mutableStateOf<(@Composable () -> Unit)?>(null)
    var tab0FootprintContentSignature: Int = 0
    var tab0ComicSecondaryBarContent by mutableStateOf<(@Composable (AppPalette) -> Unit)?>(null)
    var tab0ComicSecondaryBarVisible by mutableStateOf(false)
    var tab0ComicSecondaryBarOffsetYDpProvider by mutableStateOf<(() -> Float)?>(null)
    var tab0ComicSecondaryBarAlphaProvider by mutableStateOf<(() -> Float)?>(null)

    // Tab 0 背面（发现页）底部悬浮小 Dock（[ ⊞ 分类 | ‹ 1 › ]）
    var tab0MiniDockVisible by mutableStateOf(false)
    var tab0MiniDockPage by mutableIntStateOf(1)
    var tab0MiniDockMaxPage by mutableStateOf<Int?>(null)
    var tab0MiniDockHasNext by mutableStateOf(false)
    var tab0MiniDockLoading by mutableStateOf(false)
    var tab0MiniDockCategoryLabel by mutableStateOf("分类")
    var tab0MiniDockCategoryActive by mutableStateOf(false)
    var tab0MiniDockCategoryIsRanking by mutableStateOf(false)
    var tab0MiniDockLeftVisProvider by mutableStateOf<(() -> Float)?>(null)
    var tab0MiniDockCenterVisProvider by mutableStateOf<(() -> Float)?>(null)
    var tab0MiniDockOnLeftPlaced by mutableStateOf<((Rect) -> Unit)?>(null)
    var tab0MiniDockOnCenterPlaced by mutableStateOf<((Rect) -> Unit)?>(null)
    var tab0MiniDockFullRect by mutableStateOf<Rect?>(null)
    var tab0MiniDockForegroundPortal by mutableStateOf<com.squartor.reader.ui.glass.PopoverAnchorPortal?>(null)
    var tab0MiniDockOnCategoryClick by mutableStateOf<(() -> Unit)?>(null)
    var tab0MiniDockOnPrevPage by mutableStateOf<(() -> Unit)?>(null)
    var tab0MiniDockOnNextPage by mutableStateOf<(() -> Unit)?>(null)
    var tab0MiniDockOnPageJumpClick by mutableStateOf<(() -> Unit)?>(null)
    val tab0FrontTopBarSnap = DualFaceFrontTopBarSnapshot()
    val tab2FrontTopBarSnap = DualFaceFrontTopBarSnapshot()

    // Tab 1 (书架)
    var tab1AccentColor by mutableStateOf(Color.Unspecified)
    var tab1CountText by mutableStateOf("")
    var tab1ShelfLabel by mutableStateOf("默认书架")
    var tab1OnLeftPillClick by mutableStateOf<(() -> Unit)?>(null)
    var tab1OnLeftPillPlaced by mutableStateOf<((LayoutCoordinates) -> Unit)?>(null)
    var tab1OnLeftAnchorBounds by mutableStateOf<((Rect) -> Unit)?>(null)
    var tab1LeftPillHidden by mutableStateOf(false)
    var tab1LeftPillVisibilityProvider by mutableStateOf<(() -> Float)?>(null)
    var tab1IsSelectionMode by mutableStateOf(false)
    var tab1SelectedCount by mutableIntStateOf(0)
    var tab1OnExitSelection by mutableStateOf<(() -> Unit)?>(null)
    var tab1ActionItems by mutableStateOf<List<ShelfActionPillItem>>(emptyList())
    var tab1ActionPillHidden by mutableStateOf(false)
    var tab1ActionPillVisibilityProvider by mutableStateOf<(() -> Float)?>(null)
    var tab1OnActionPillPlaced by mutableStateOf<((LayoutCoordinates) -> Unit)?>(null)
    var tab1OnActionAnchorBounds by mutableStateOf<((Rect) -> Unit)?>(null)
    var tab1MenuOpen by mutableStateOf(false)
    var tab1FilterTrackMorphContent by mutableStateOf<(@Composable (AppPalette) -> Unit)?>(null)
    var tab1FilterContentSignature by mutableIntStateOf(0)
    var tab1ShelfSecondaryBarContent by mutableStateOf<(@Composable (AppPalette, GlassBackdrop?, Boolean) -> Unit)?>(null)
    var tab1ShelfSecondaryBarVisible by mutableStateOf(false)
    var tab1ShelfSecondaryBarOffsetYDpProvider by mutableStateOf<(() -> Float)?>(null)
    // Tab 1（书架页）底部悬浮小 Dock（[ 在读 | 未读 | 全部 ]）
    var tab1MiniDockVisible by mutableStateOf(false)
    var tab1MiniDockSelectedIndex by mutableIntStateOf(0)
    var tab1MiniDockOnSelectIndex by mutableStateOf<((Int) -> Unit)?>(null)
    // 发现页 / 书架页连续滚动下滑自动收起主 Dock 并将小 Dock 下沉至主 Dock 槽位（统计页不触发）
    var mainDockScrollHidden by mutableStateOf(false)
    var tab1SeriesModalContent by mutableStateOf<(@Composable () -> Unit)?>(null)
    var tab1DialogsContent by mutableStateOf<(@Composable () -> Unit)?>(null)
    var tab1HasActiveDialog by mutableStateOf(false)

    // Tab 2 (统计)
    var tab2PeriodLabel by mutableStateOf("本周")
    var tab2DurationShort by mutableStateOf("0分钟")
    var tab2ActiveSeriesTitle by mutableStateOf<String?>(null)
    var tab2ActiveSeriesVolumeCount by mutableIntStateOf(0)
    var tab2ActivityExpanded by mutableStateOf(false)
    var tab2GroupBySeries by mutableStateOf(false)
    var tab2CanExport by mutableStateOf(false)
    val tab2TopIsLightState = mutableStateOf(false)
    var tab2TopIsLight: Boolean
        get() = tab2TopIsLightState.value
        set(v) { tab2TopIsLightState.value = v }
    val tab2TopLumState = mutableFloatStateOf(0.25f)
    var tab2TopGlassPalette by mutableStateOf<AppPalette?>(null)
    var tab2AccentColor by mutableStateOf(Color.Unspecified)
    var tab2LeftPillHidden by mutableStateOf(false)
    var tab2LeftPillVisibilityProvider by mutableStateOf<(() -> Float)?>(null)
    var tab2ExportMenuHidden by mutableStateOf(false)
    var tab2ExportVisibilityProvider by mutableStateOf<(() -> Float)?>(null)
    var tab2OnToggleActivitySheet by mutableStateOf<(() -> Unit)?>(null)
    var tab2OnExitSeriesDrillDown by mutableStateOf<(() -> Unit)?>(null)
    var tab2OnLeftAnchorBounds by mutableStateOf<((Rect) -> Unit)?>(null)
    var tab2OnToggleSeries by mutableStateOf<(() -> Unit)?>(null)
    var tab2OnClickExport by mutableStateOf<(() -> Unit)?>(null)
    var tab2OnExportAnchorBounds by mutableStateOf<((Rect) -> Unit)?>(null)
    var tab2AnnotationsActionItems by mutableStateOf<List<ShelfActionPillItem>>(emptyList())
    var tab2AnnotationsActionPillHidden by mutableStateOf(false)
    var tab2AnnotationsActionPillVisibilityProvider by mutableStateOf<(() -> Float)?>(null)
    var tab2OnAnnotationsActionPillPlaced by mutableStateOf<((LayoutCoordinates) -> Unit)?>(null)
    var tab2OnAnnotationsActionAnchorBounds by mutableStateOf<((Rect) -> Unit)?>(null)
    var tab2AnnotSecondaryBarContent by mutableStateOf<(@Composable (AppPalette, GlassBackdrop?, Boolean) -> Unit)?>(null)
    var tab2AnnotSecondaryBarVisible by mutableStateOf(false)
    // Tab 2 背面（标注墙）底部悬浮小 Dock（[ 书签 | 划线 | 想法 ]）
    var tab2AnnotMiniDockVisible by mutableStateOf(false)
    var tab2AnnotSelectedIndex by mutableIntStateOf(1)
    var tab2AnnotOnSelectIndex by mutableStateOf<((Int) -> Unit)?>(null)

    // Tab 2 底部周月年小 Dock 状态（由 MainSubpagesAndDockLayer 托管于主 Dock 正后方 Z 轴，零闪现平滑升起）
    var tab2Granularity by mutableStateOf(StatsGranularity.Week)
    var tab2CameraFocused by mutableStateOf(false)
    val tab2BotIsLightState = mutableStateOf(false)
    var tab2BotIsLight: Boolean
        get() = tab2BotIsLightState.value
        set(v) { tab2BotIsLightState.value = v }
    val tab2BotLumState = mutableFloatStateOf(0.25f)
    var tab2BotGlassPalette by mutableStateOf<AppPalette?>(null)
    var tab2OnSelectGranularity by mutableStateOf<((StatsGranularity) -> Unit)?>(null)

    // Tab 3 (设置)
    var tab3VersionBadge by mutableStateOf("")
    var tab3ButtonRevealProgress by mutableFloatStateOf(1f)
    var tab3OnOpenAbout by mutableStateOf<(() -> Unit)?>(null)
    var tab3OnToggleBrightness by mutableStateOf<((Offset) -> Unit)?>(null)

    // Live GPU foreground portals for zero-seam Glasmio menu morph handoff
    var leftForegroundPortal by mutableStateOf<com.squartor.reader.ui.glass.PopoverAnchorPortal?>(null)
    var rightForegroundPortal by mutableStateOf<com.squartor.reader.ui.glass.PopoverAnchorPortal?>(null)
}

internal fun resolveAppVersionName(context: android.content.Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName?.takeIf { it.isNotBlank() }
}.getOrNull() ?: "1.0.1"

internal val LocalSharedTopChromeHost = staticCompositionLocalOf<SharedTopChromeHost?> { null }

internal enum class SharedThemeOrbMode { System, Light, Dark }

/**
 * Lightweight scalar semi-implicit Euler spring backed by Compose `mutableFloatStateOf`.
 * Read strictly in `graphicsLayer` / `drawWithContent` / `drawBehind` (0 recompositions, <0.002ms/step).
 */
internal class TopChromeScalarSpring(
    initialValue: Float,
    private val epsilon: Float = 0.004f,
) {
    private val _state = mutableFloatStateOf(initialValue)
    val value: Float get() = _state.floatValue
    var target: Float = initialValue
        private set
    var velocity: Float = 0f
        private set
    private var stiffness: Float = 500f
    private var damping: Float = 36f
    var isActive: Boolean = false
        private set
    var onActivate: (() -> Unit)? = null

    fun snapTo(v: Float) {
        _state.floatValue = v
        target = v
        velocity = 0f
        isActive = false
    }

    fun animateTo(
        newTarget: Float,
        stiffness: Float = 500f,
        dampingRatio: Float = 0.80f,
        initialVelocity: Float? = null,
    ) {
        this.target = newTarget
        this.stiffness = stiffness
        this.damping = 2f * dampingRatio * sqrt(stiffness)
        if (initialVelocity != null) {
            this.velocity = initialVelocity
        }
        if (abs(_state.floatValue - newTarget) <= epsilon &&
            abs(velocity) <= epsilon * 10f
        ) {
            snapTo(newTarget)
            return
        }
        isActive = true
        onActivate?.invoke()
    }

    fun step(dtSec: Float): Boolean {
        if (!isActive) return false
        val dt = dtSec.coerceIn(0.001f, 0.032f)
        val cur = _state.floatValue
        val acc = stiffness * (target - cur) - damping * velocity
        var nextV = velocity + acc * dt
        var nextX = cur + nextV * dt
        if (abs(target - nextX) <= epsilon &&
            abs(nextV) <= epsilon * 12f
        ) {
            nextX = target
            nextV = 0f
            isActive = false
        }
        _state.floatValue = nextX
        velocity = nextV
        return isActive
    }
}

/**
 * Single unified 144Hz Choreographer spring ticker driving ALL TopBar morph scalars
 * (replacing 10 concurrent coroutine `Animatable` loops with 1 `<0.02ms` frame callback; 0% idle CPU).
 */
@Stable
internal class TopChromeSpringDriver(
    initialTab: Int,
) {
    val impulsePx = TopChromeScalarSpring(0f, epsilon = 0.35f)
    val leftWidthPx = TopChromeScalarSpring(0f, epsilon = 0.75f)
    val leftScaleX = TopChromeScalarSpring(1f, epsilon = 0.003f)
    val tab0Weight = TopChromeScalarSpring(if (initialTab == 0) 1f else 0f, epsilon = 0.004f)
    val tab1Weight = TopChromeScalarSpring(if (initialTab == 1) 1f else 0f, epsilon = 0.004f)
    val tab2Weight = TopChromeScalarSpring(if (initialTab == 2) 1f else 0f, epsilon = 0.004f)
    val tab3Weight = TopChromeScalarSpring(if (initialTab == 3) 1f else 0f, epsilon = 0.004f)
    val rightWidthPx = TopChromeScalarSpring(0f, epsilon = 0.75f)
    val rightTab0Weight = TopChromeScalarSpring(if (initialTab == 0) 1f else 0f, epsilon = 0.004f)
    val rightTab1Weight = TopChromeScalarSpring(if (initialTab == 1) 1f else 0f, epsilon = 0.004f)
    val rightTab2Weight = TopChromeScalarSpring(if (initialTab == 2) 1f else 0f, epsilon = 0.004f)
    val rightTab3Weight = TopChromeScalarSpring(if (initialTab == 3) 1f else 0f, epsilon = 0.004f)

    private val allSprings = arrayOf(
        impulsePx,
        leftWidthPx,
        leftScaleX,
        tab0Weight,
        tab1Weight,
        tab2Weight,
        tab3Weight,
        rightWidthPx,
        rightTab0Weight,
        rightTab1Weight,
        rightTab2Weight,
        rightTab3Weight,
    )

    private var choreographer: Choreographer? = null
    private var running = false
    private var lastFrameNanos = 0L

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val dt = if (lastFrameNanos == 0L) {
                0.008f
            } else {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat()
            }
            lastFrameNanos = frameTimeNanos
            var anyActive = false
            for (s in allSprings) {
                if (s.step(dt)) anyActive = true
            }
            if (anyActive) {
                choreographer?.postFrameCallback(this)
            } else {
                running = false
                lastFrameNanos = 0L
            }
        }
    }

    private val ensureLoop: () -> Unit = {
        if (!running) {
            val ch = choreographer
            if (ch != null) {
                running = true
                lastFrameNanos = 0L
                ch.postFrameCallback(frameCallback)
            } else {
                for (s in allSprings) {
                    if (s.isActive) s.snapTo(s.target)
                }
            }
        }
    }

    fun attach(ch: Choreographer) {
        choreographer = ch
        for (s in allSprings) s.onActivate = ensureLoop
        var anyActive = false
        for (s in allSprings) {
            if (s.isActive) {
                anyActive = true
                break
            }
        }
        if (anyActive) ensureLoop()
    }

    fun detach() {
        running = false
        lastFrameNanos = 0L
        choreographer?.removeFrameCallback(frameCallback)
        choreographer = null
        for (s in allSprings) s.onActivate = null
    }
}

internal fun topCapsuleRubberBand2D(delta: Float, maxPull: Float): Float {
    if (maxPull <= 0f || delta == 0f) return 0f
    return sign(delta) * maxPull * tanh(abs(delta) / (maxPull * 1.65f))
}

internal fun topCapsuleInverseRubberBand(offset: Float, maxPull: Float): Float {
    if (maxPull <= 0f || offset == 0f) return 0f
    val r = (abs(offset) / maxPull).coerceIn(0f, 0.97f)
    return sign(offset) * maxPull * 1.65f * 0.5f * kotlin.math.ln((1f + r) / (1f - r))
}

/**
 * Interactive 2D jelly drag (`24.dp`), press scale (`1.08f`), finger spotlight, and right-anchored
 * hit-test guard for dual-shell top capsules (0 extra Vitro GlassNodes, empty left region passes touches through).
 */
@Composable
internal fun Modifier.sharedTopRightCapsuleInteractive(
    maxPullDp: androidx.compose.ui.unit.Dp,
    pressScaleTarget: Float,
    palette: AppPalette,
    powerSave: Boolean,
    visibleWidthPxProvider: () -> Float,
    isDarkSurfaceProvider: () -> Boolean,
    alignRight: Boolean = true,
    enabled: Boolean = true,
    suppressVisualsProvider: () -> Boolean = { false },
    onClick: () -> Unit,
): Modifier {
    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val maxPullPx = with(density) { maxPullDp.toPx().coerceAtLeast(0f) }
    val clickThresholdPx = maxOf(touchSlop * 1.2f, with(density) { 18.dp.toPx() })
    val currentOnClick by rememberUpdatedState(onClick)
    val currentVisibleWidth by rememberUpdatedState(visibleWidthPxProvider)
    val currentIsDark by rememberUpdatedState(isDarkSurfaceProvider)
    val currentSuppressVisuals by rememberUpdatedState(suppressVisualsProvider)

    val dragOffsetX = remember { mutableFloatStateOf(0f) }
    val dragOffsetY = remember { mutableFloatStateOf(0f) }
    val fingerPressedState = remember { mutableStateOf(false) }
    val rawFingerPosRef = remember { arrayOf(Offset.Unspecified) }
    val boxWidthRef = remember { floatArrayOf(0f) }
    var snapBackJob by remember { mutableStateOf<Job?>(null) }

    val pressScaleState = animateFloatAsState(
        targetValue = if (fingerPressedState.value && !powerSave && !currentSuppressVisuals()) pressScaleTarget else 1f,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 460f),
        label = "sharedTopRightPressScale",
    )
    SideEffect {
        if (currentSuppressVisuals() && fingerPressedState.value) {
            fingerPressedState.value = false
        }
    }

    fun triggerSnapBack(vx: Float = 0f, vy: Float = 0f) {
        val sx = dragOffsetX.floatValue
        val sy = dragOffsetY.floatValue
        if (abs(sx) < 0.25f && abs(sy) < 0.25f && abs(vx) < 20f && abs(vy) < 20f) {
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
            return
        }
        snapBackJob?.cancel()
        snapBackJob = scope.launch {
            val spec = spring<Float>(dampingRatio = 0.68f, stiffness = 360f, visibilityThreshold = 0.25f)
            val jx = launch {
                Animatable(sx).animateTo(0f, spec, initialVelocity = vx) { dragOffsetX.floatValue = value }
            }
            val jy = launch {
                Animatable(sy).animateTo(0f, spec, initialVelocity = vy) { dragOffsetY.floatValue = value }
            }
            jx.join()
            jy.join()
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
        }
    }

    return this
        .then(
            if (enabled) {
                Modifier.semantics(mergeDescendants = false) {
                    role = Role.Button
                    onClick {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnClick()
                        true
                    }
                }
            } else {
                Modifier
            },
        )
        .pointerInput(powerSave, maxPullPx, touchSlop, alignRight, enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val fullW = size.width.toFloat().coerceAtLeast(1f)
                boxWidthRef[0] = fullW
                val visW = currentVisibleWidth().coerceIn(1f, fullW)
                // Pass through touches outside the anchored visible capsule width
                if (if (alignRight) down.position.x < fullW - visW - 4f else down.position.x > visW + 4f) {
                    return@awaitEachGesture
                }
                val suppressed = currentSuppressVisuals()
                if (powerSave || suppressed) {
                    val startPos = down.position
                    var maxMoved = 0f
                    var committed = true
                    var handedOff = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) {
                            committed = change != null
                            break
                        }
                        if (change.isConsumed) {
                            handedOff = true
                            break
                        }
                        val d = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                        if (d > maxMoved) maxMoved = d
                    }
                    if (committed && !handedOff && maxMoved < clickThresholdPx) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnClick()
                    }
                    return@awaitEachGesture
                }
                snapBackJob?.cancel()
                val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
                val startPos = down.position
                var pointerId = down.id
                var maxMoved = 0f
                var handedOff = false
                var committed = true
                var dragLocked = false
                var slopAnchorX = 0f
                var slopAnchorY = 0f
                val baseDeltaX = topCapsuleInverseRubberBand(dragOffsetX.floatValue, maxPullPx)
                val baseDeltaY = topCapsuleInverseRubberBand(dragOffsetY.floatValue, maxPullPx)
                rawFingerPosRef[0] = startPos
                fingerPressedState.value = true

                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) {
                            committed = change != null
                            break
                        }
                        pointerId = change.id
                        if (change.isConsumed) {
                            handedOff = true
                            fingerPressedState.value = false
                            break
                        }
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        val dist = hypot(dx, dy)
                        if (dist > maxMoved) maxMoved = dist
                        rawFingerPosRef[0] = change.position
                        if (maxPullPx > 0f && (dragLocked || dist > touchSlop)) {
                            if (!dragLocked) {
                                dragLocked = true
                                val scale = if (dist > 0f) min(dist, touchSlop) / dist else 0f
                                slopAnchorX = dx * scale
                                slopAnchorY = dy * scale
                            }
                            dragOffsetX.floatValue = topCapsuleRubberBand2D(baseDeltaX + (dx - slopAnchorX), maxPullPx)
                            dragOffsetY.floatValue = topCapsuleRubberBand2D(baseDeltaY + (dy - slopAnchorY), maxPullPx)
                            change.consume()
                        }
                    }
                } finally {
                    fingerPressedState.value = false
                    val vel = if (committed && !handedOff && dragLocked) tracker.calculateVelocity() else Velocity.Zero
                    triggerSnapBack(
                        vx = (vel.x * 0.30f).coerceIn(-1400f, 1400f),
                        vy = (vel.y * 0.30f).coerceIn(-1400f, 1400f),
                    )
                }
                if (committed && !handedOff && !dragLocked && maxMoved < clickThresholdPx) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnClick()
                }
            }
        }
        .offset {
            IntOffset(dragOffsetX.floatValue.roundToInt(), dragOffsetY.floatValue.roundToInt())
        }
        .graphicsLayer {
            val s = pressScaleState.value
            if (abs(s - 1f) <= 0.001f) {
                scaleX = 1f
                scaleY = 1f
                transformOrigin = TransformOrigin.Center
            } else {
                val fullW = size.width.coerceAtLeast(1f)
                val visW = currentVisibleWidth().coerceIn(1f, fullW)
                val pivotX = if (alignRight) {
                    (1f - (visW * 0.5f / fullW)).coerceIn(0f, 1f)
                } else {
                    (visW * 0.5f / fullW).coerceIn(0f, 1f)
                }
                transformOrigin = TransformOrigin(
                    pivotFractionX = pivotX,
                    pivotFractionY = 0.5f,
                )
                scaleX = s
                scaleY = s
            }
        }
        .vitroFingerSpotlight(
            shape = CircleShape,
            accentColor = palette.primary,
            isDarkSurface = currentIsDark(),
            enabled = !powerSave && enabled && !currentSuppressVisuals(),
            externalPointer = true,
            pressedState = fingerPressedState,
            pointerProvider = { rawFingerPosRef[0] },
            maxRadiusDp = 64.dp,
            intensity = 1.15f,
            visibleWidthPxProvider = { currentVisibleWidth().coerceAtLeast(1f) },
            alignRight = alignRight,
        )
}
