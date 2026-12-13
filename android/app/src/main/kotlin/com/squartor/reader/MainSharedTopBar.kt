package com.squartor.reader

import android.view.Choreographer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.util.lerp
import com.squartor.reader.ui.glass.computeLightColorWashPalette
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.washLegibleTextShadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalAmbientFlowSeconds
import com.squartor.reader.ui.glass.LocalAppBrightnessMode
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSharedWaterfallVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.rememberIos27Glass
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.GlassBackdrop
import com.squartor.reader.ui.screens.ShelfActionPillItem
import com.squartor.reader.ui.screens.ShelfUnifiedActionPillButton
import com.squartor.reader.ui.screens.StatsGranularity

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
    var tab0TemporaryOverride by mutableStateOf(AppearanceOverride.none)
    var tab0OnSelectBrightnessPolicy by mutableStateOf<((AppBrightnessMode, Offset) -> Unit)?>(null)
    var tab0OnClearTemporaryOverride by mutableStateOf<((Offset) -> Unit)?>(null)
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
    var tab0MiniDockOnCategoryClick by mutableStateOf<(() -> Unit)?>(null)
    var tab0MiniDockOnPrevPage by mutableStateOf<(() -> Unit)?>(null)
    var tab0MiniDockOnNextPage by mutableStateOf<(() -> Unit)?>(null)
    var tab0MiniDockOnPageJumpClick by mutableStateOf<(() -> Unit)?>(null)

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoxScope.SharedTopChromeBar(
    host: SharedTopChromeHost,
    selectedTabState: State<Int>,
    palette: AppPalette,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    settingsSubPageOpenState: State<Boolean> = remember { mutableStateOf(false) },
    suspended: Boolean = false,
    isTabPagerTransitioningState: State<Boolean>,
    transitionFromTabState: State<Int>,
    transitionToTabState: State<Int>,
    transitionProgressState: State<Float>? = null,
) {
    // Pass all transition/tab states into derivedStateOf so 0 <-> 1 <-> 2 <-> 3 rapid switches trigger
    // ZERO SharedTopChromeBar root recompositions (neither on tap, nor transition start, nor landing).
    val statsAdaptiveChrome = com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost.current
    val statsPureShowcaseHiddenState = remember(
        selectedTabState,
        isTabPagerTransitioningState,
        transitionToTabState,
        statsAdaptiveChrome,
    ) {
        derivedStateOf {
            val sel = selectedTabState.value
            val isTrans = isTabPagerTransitioningState.value
            val toT = transitionToTabState.value
            val onStatsTarget = if (isTrans) toT == 2 else sel == 2
            onStatsTarget && (statsAdaptiveChrome?.pureAllShowcaseModeState?.value == true)
        }
    }
    val visibleState = remember(
        selectedTabState,
        isTabPagerTransitioningState,
        transitionToTabState,
        showStatsDetailState,
        showImportPageState,
        settingsSubPageOpenState,
        suspended,
        statsPureShowcaseHiddenState,
    ) {
        derivedStateOf {
            val sel = selectedTabState.value
            val isTrans = isTabPagerTransitioningState.value
            val toT = transitionToTabState.value
            val onSettingsSub = settingsSubPageOpenState.value && (if (isTrans) toT == 3 else sel == 3)
            sel in 0..3 &&
                !onSettingsSub &&
                !statsPureShowcaseHiddenState.value &&
                !showStatsDetailState.value &&
                !showImportPageState.value &&
                !suspended
        }
    }
    val topRowSlidingState = remember { mutableStateOf(false) }
    val shouldMountBarState = remember(visibleState, selectedTabState, isTabPagerTransitioningState) {
        derivedStateOf {
            visibleState.value || selectedTabState.value in 0..3 || isTabPagerTransitioningState.value
        }
    }
    var hasEverMountedBar by remember { mutableStateOf(Snapshot.withoutReadObservation { shouldMountBarState.value }) }
    if (!hasEverMountedBar && shouldMountBarState.value) {
        hasEverMountedBar = true
    }
    if (!hasEverMountedBar) return

    val isLight = palette.isLight
    val powerSave = LocalPowerSaveMode.current
    // 顶栏胶囊统一采样 rootVitro（同时包含在读页书封瀑布流、书架页、统计页封面墙与设置页全出血窗景），切页零 Backdrop 重建。
    val rootVitro = LocalVitroBackdrop.current
    val chromeBackdrop: GlassBackdrop? = if (powerSave || suspended) {
        null
    } else {
        rootVitro
    }
    val readingStyle = LocalReadingStyle.current
    // 使用 statusBarsIgnoringVisibility + displayCutout，避免退出沉浸式阅读器时状态栏尚未恢复导致顶栏按钮短暂顶到屏幕最上方
    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)

    val activeChromeTabState = remember(selectedTabState) {
        derivedStateOf { selectedTabState.value.coerceIn(0, 3) }
    }
    val isShelfTabState = remember(activeChromeTabState) {
        derivedStateOf { activeChromeTabState.value == 1 }
    }

    val barTargetShown by remember(visibleState, topRowSlidingState) {
        derivedStateOf { visibleState.value || topRowSlidingState.value }
    }
    val barAlphaState = animateFloatAsState(
        targetValue = if (barTargetShown) 1f else 0f,
        animationSpec = tween(durationMillis = if (barTargetShown) 180 else 110, easing = FastOutSlowInEasing),
        label = "sharedTopChromeAlpha",
    )
    val barScaleState = animateFloatAsState(
        targetValue = if (barTargetShown) 1f else 0.94f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 520f),
        label = "sharedTopChromeScale",
    )
    val barPureShowcaseLiftState = animateFloatAsState(
        targetValue = if (statsPureShowcaseHiddenState.value) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f),
        label = "sharedTopChromePureShowcaseLift",
    )
    val isChromeDrawnState = remember(shouldMountBarState, barTargetShown) {
        derivedStateOf {
            shouldMountBarState.value && (barTargetShown || barAlphaState.value > 0.005f)
        }
    }

    val topPillHeight = 44.dp

    // 统一单 Choreographer 物理弹簧引擎：驱动页内形变（多选/系列钻取）；0 <-> 1 <-> 2 跨页切页直绑 transitionProgressState 零滞后同步！
    val springDriver = remember { TopChromeSpringDriver(activeChromeTabState.value) }
    DisposableEffect(springDriver) {
        springDriver.attach(Choreographer.getInstance())
        onDispose { springDriver.detach() }
    }

    val isRobolectricTopBar = remember { "robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true) }
    val topBarFadeFreezeLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val topBarFadeFreezeState = remember {
        object {
            var recorded = false
            var recordedKey = 0
            var recordedSize = androidx.compose.ui.unit.IntSize.Zero
        }
    }
    DisposableEffect(topBarFadeFreezeLayer) {
        onDispose {
            topBarFadeFreezeLayer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
        }
    }
    val topBarFreezeKey = remember(
        activeChromeTabState.value,
        isLight,
        palette.primary.toArgb(),
        readingStyle.surfaceMaterialMode.ordinal,
        readingStyle.glassBlurLevel,
    ) {
        var h = activeChromeTabState.value
        h = 31 * h + if (isLight) 1 else 0
        h = 31 * h + palette.primary.toArgb()
        h = 31 * h + readingStyle.surfaceMaterialMode.ordinal
        h = 31 * h + (readingStyle.glassBlurLevel * 100f).roundToInt()
        h
    }

    val homeSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
    val topBarTopPxState = remember { androidx.compose.runtime.mutableFloatStateOf(-1f) }
    val topBarRootHeightPxState = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val fallbackTopBarTopPx = with(LocalDensity.current) { (topInset + 10.dp).toPx() }
    val isTopBar3DFlipState = remember(
        powerSave,
        isTabPagerTransitioningState,
        activeChromeTabState,
        homeSearchFlipHost,
        statsAdaptiveChrome,
    ) {
        derivedStateOf {
            if (powerSave || isTabPagerTransitioningState.value) {
                false
            } else {
                val t = when (activeChromeTabState.value) {
                    0 -> homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
                    2 -> statsAdaptiveChrome?.wallFlipProgressState?.floatValue ?: 0f
                    else -> 0f
                }
                t in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
            }
        }
    }
    val topBarFlipCoordCtx = remember(isTopBar3DFlipState, activeChromeTabState, homeSearchFlipHost, statsAdaptiveChrome) {
        com.squartor.reader.ui.glass.DualFaceFlipCoordContext(
            isRotatedProvider = { isTopBar3DFlipState.value },
            faceKeyProvider = {
                val tab = activeChromeTabState.value
                val t = when (tab) {
                    0 -> homeSearchFlipHost?.flipProgressState?.floatValue
                        ?: if (homeSearchFlipHost?.isSearchFaceState?.value == true) 1f else 0f
                    2 -> statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                        ?: if (statsAdaptiveChrome?.wallFaceState?.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall) 1f else 0f
                    else -> 0f
                }
                (tab shl 1) or (if (t >= 0.5f) 1 else 0)
            },
            hasDualFaces = true,
        )
    }

    val isTopBarFadeFrozenState = remember(isRobolectricTopBar, powerSave, isTopBar3DFlipState) {
        derivedStateOf {
            val a = barAlphaState.value
            !isRobolectricTopBar && !powerSave && !isTopBar3DFlipState.value && a > 0.005f && a < 0.995f
        }
    }

    Column(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                if (isChromeDrawnState.value) {
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(0, 0)
                    }
                } else {
                    layout(0, 0) {
                        placeable.placeRelative(-10000, -10000)
                    }
                }
            }
            .padding(top = topInset + 10.dp)
            .graphicsLayer {
                val a = barAlphaState.value
                val s = barScaleState.value
                alpha = a
                scaleX = s
                scaleY = s
                translationY = -22.dp.toPx() * barPureShowcaseLiftState.value
                compositingStrategy = if (isTopBarFadeFrozenState.value) {
                    androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                } else {
                    androidx.compose.ui.graphics.CompositingStrategy.Auto
                }
            }
            .drawWithContent {
                if (!isChromeDrawnState.value) {
                    if (topBarFadeFreezeState.recorded) {
                        topBarFadeFreezeState.recorded = false
                        topBarFadeFreezeLayer.compositingStrategy =
                            androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
                    }
                    return@drawWithContent
                }
                if (isTopBarFadeFrozenState.value) {
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    val padPx = 16.dp.roundToPx()
                    val paddedSize = androidx.compose.ui.unit.IntSize(wPx + padPx * 2, hPx + padPx * 2)
                    if (wPx > 0 && hPx > 0) {
                        if (!topBarFadeFreezeState.recorded ||
                            topBarFadeFreezeState.recordedKey != topBarFreezeKey ||
                            topBarFadeFreezeState.recordedSize != paddedSize
                        ) {
                            topBarFadeFreezeLayer.compositingStrategy =
                                androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
                            val padF = padPx.toFloat()
                            topBarFadeFreezeLayer.record(size = paddedSize) {
                                translate(left = padF, top = padF) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                            topBarFadeFreezeState.recorded = true
                            topBarFadeFreezeState.recordedKey = topBarFreezeKey
                            topBarFadeFreezeState.recordedSize = paddedSize
                        }
                        val padF = padPx.toFloat()
                        translate(left = -padF, top = -padF) {
                            drawLayer(topBarFadeFreezeLayer)
                        }
                        return@drawWithContent
                    }
                } else if (topBarFadeFreezeState.recorded) {
                    topBarFadeFreezeState.recorded = false
                    topBarFadeFreezeLayer.compositingStrategy =
                        androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
                }
                this@drawWithContent.drawContent()
            },
    ) {
    val tab0FrontVisibleWidthPxState = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    // Outer flat Box (strictly un-rotated!) measures flatTargetCoords + root-Y pivot so 3D rotationY
    // on the inner Box NEVER feeds projected coordinates back into pivotY or glass backdrop sampling.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(topPillHeight)
            .onGloballyPositioned { coords ->
                topBarFlipCoordCtx.flatTargetCoords = coords
                val y = coords.positionInRoot().y
                if (kotlin.math.abs(topBarTopPxState.floatValue - y) > 0.5f) {
                    topBarTopPxState.floatValue = y
                }
                val rootH = coords.findRootCoordinates().size.height.toFloat()
                if (rootH > 1f && kotlin.math.abs(topBarRootHeightPxState.floatValue - rootH) > 0.5f) {
                    topBarRootHeightPxState.floatValue = rootH
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (isTopBar3DFlipState.value) {
                        val t = when (activeChromeTabState.value) {
                            0 -> homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
                            2 -> statsAdaptiveChrome?.wallFlipProgressState?.floatValue ?: 0f
                            else -> 0f
                        }.coerceIn(0f, 1f)
                        val lift = kotlin.math.sin(t * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                        val s = 1f - com.squartor.reader.ui.glass.DUAL_FACE_FLIP_MIN_SCALE_DROP * lift
                        val barTop = topBarTopPxState.floatValue.takeIf { it >= 0f } ?: fallbackTopBarTopPx
                        val rootH = topBarRootHeightPxState.floatValue
                        val pivotY = if (size.height > 1f && rootH > 1f) {
                            (rootH * 0.5f - barTop) / size.height
                        } else {
                            0.5f
                        }
                        if (t < 0.5f) {
                            rotationY = -180f * t
                            rotationX = com.squartor.reader.ui.glass.DUAL_FACE_FLIP_TILT_X_DEG * lift
                        } else {
                            rotationY = 180f * (1f - t)
                            rotationX = -com.squartor.reader.ui.glass.DUAL_FACE_FLIP_TILT_X_DEG * lift
                        }
                        scaleX = s
                        scaleY = s
                        cameraDistance = com.squartor.reader.ui.glass.DUAL_FACE_FLIP_CAMERA_DISTANCE_DP * density
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, pivotY)
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
                    } else {
                        rotationY = 0f
                        rotationX = 0f
                        scaleX = 1f
                        scaleY = 1f
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
                    }
                },
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                com.squartor.reader.ui.glass.LocalDualFaceFlipCoordContext provides topBarFlipCoordCtx,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .onPlaced { coords ->
                            topBarFlipCoordCtx.faceCoords = coords
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // 左侧常驻形变标题胶囊（覆盖 在读 / 书架 / 多选 / 统计 / 系列钻取；多选退出统一由右下角 Dock `[×]` 承接）：
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SharedTopLeftTitlePill(
                            host = host,
                            activeChromeTabState = activeChromeTabState,
                            visibleState = visibleState,
                            suspended = suspended,
                            isTabPagerTransitioningState = isTabPagerTransitioningState,
                            transitionFromTabState = transitionFromTabState,
                            transitionToTabState = transitionToTabState,
                            transitionProgressState = transitionProgressState,
                            isLight = isLight,
                            powerSave = powerSave,
                            palette = palette,
                            readingStyle = readingStyle,
                            chromeBackdrop = chromeBackdrop,
                            topPillHeight = topPillHeight,
                            springDriver = springDriver,
                            tab0FrontVisibleWidthPxState = tab0FrontVisibleWidthPxState,
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // 右侧常驻形变功能胶囊：[☀/🌙/◐] 44dp 圆球 ↔ [🔍 ≡ ⋯] 132dp 合并胶囊 ↔ [按单本/按系列 | 🖼] 统计合并胶囊
                    SharedTopRightActionCapsule(
                        host = host,
                        activeChromeTabState = activeChromeTabState,
                        visibleState = visibleState,
                        suspended = suspended,
                        isTabPagerTransitioningState = isTabPagerTransitioningState,
                        transitionFromTabState = transitionFromTabState,
                        transitionToTabState = transitionToTabState,
                        transitionProgressState = transitionProgressState,
                        isLight = isLight,
                        powerSave = powerSave,
                        palette = palette,
                        readingStyle = readingStyle,
                        chromeBackdrop = chromeBackdrop,
                        topPillHeight = topPillHeight,
                        springDriver = springDriver,
                    )
                }
            }
        }
    }

    // 在读足迹卡 ↔ 书架筛选条一镜到底形变大卡片
    val homeShelfMorphState = LocalHomeShelfMorphState.current
    val isHomeShelfMorph by remember(homeShelfMorphState) {
        derivedStateOf { homeShelfMorphState?.isActiveState?.value == true }
    }
    if (homeShelfMorphState != null && isHomeShelfMorph) {
        Box(modifier = Modifier.fillMaxWidth()) {
            HomeShelfMorphTopCapsule(
                morphState = homeShelfMorphState,
                isActive = isHomeShelfMorph,
                host = host,
                palette = palette,
                readingStyle = readingStyle,
                isLight = isLight,
                powerSave = powerSave,
                suspended = suspended,
                fallbackBackdrop = chromeBackdrop,
            )
        }
    }

    // 分类栏与发现页翻页栏统一沉降至底部悬浮小 Dock（MainStatsMiniDockSlot），全站顶部保持极简单排双胶囊。
    }
}

@Suppress("unused")
private data class SecondaryMorphWeights(
    val tab0ComicW: Float,
    val tab1ShelfW: Float,
    val tab2AnnotW: Float,
    val dir: Float,
)

@Suppress("unused")
@Composable
private fun SharedSecondaryMorphCapsule(
    host: SharedTopChromeHost,
    activeChromeTabState: State<Int>,
    visibleState: State<Boolean>,
    suspended: Boolean,
    isHomeShelfMorph: Boolean,
    isTabPagerTransitioningState: State<Boolean>,
    transitionFromTabState: State<Int>,
    transitionToTabState: State<Int>,
    transitionProgressState: State<Float>?,
    isLight: Boolean,
    powerSave: Boolean,
    palette: AppPalette,
    readingStyle: com.squartor.reader.model.ReadingStyle,
    chromeBackdrop: GlassBackdrop?,
) {
    val homeSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
    val statsAdaptiveChrome = com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost.current
    val isolatedSecondaryBackdrop = com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop(chromeBackdrop)

    fun resolveWeights(): SecondaryMorphWeights {
        val activeTab = activeChromeTabState.value
        val transitioning = isTabPagerTransitioningState.value && transitionProgressState != null
        val fromTab = transitionFromTabState.value
        val toTab = transitionToTabState.value
        val rawP = transitionProgressState?.value?.coerceIn(0f, 1f) ?: 1f

        val tab0Base = if (transitioning) {
            when {
                fromTab == 0 && toTab == 0 -> 1f
                fromTab == 0 -> 1f - rawP
                toTab == 0 -> rawP
                else -> 0f
            }
        } else {
            if (activeTab == 0) 1f else 0f
        }
        val tab1Base = if (transitioning) {
            when {
                fromTab == 1 && toTab == 1 -> 1f
                fromTab == 1 -> 1f - rawP
                toTab == 1 -> rawP
                else -> 0f
            }
        } else {
            if (activeTab == 1) 1f else 0f
        }
        val tab2Base = if (transitioning) {
            when {
                fromTab == 2 && toTab == 2 -> 1f
                fromTab == 2 -> 1f - rawP
                toTab == 2 -> rawP
                else -> 0f
            }
        } else {
            if (activeTab == 2) 1f else 0f
        }

        val flipT = homeSearchFlipHost?.flipProgressState?.floatValue
            ?: if (homeSearchFlipHost?.isSearchFaceState?.value == true) 1f else 0f
        val comicFaceReveal = ((flipT - 0.50f) / 0.50f).coerceIn(0f, 1f)
        val comicBarAlpha = if (host.tab0ComicSecondaryBarVisible) {
            (host.tab0ComicSecondaryBarAlphaProvider?.invoke() ?: 1f).coerceIn(0f, 1f)
        } else {
            0f
        }
        val tab0ComicW = tab0Base * comicFaceReveal * comicBarAlpha
        val tab1ShelfW = tab1Base * (if (host.tab1ShelfSecondaryBarVisible) 1f else 0f)
        val annotFlipT = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
            ?: if (statsAdaptiveChrome?.wallFaceState?.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall) 1f else 0f
        val annotFaceReveal = ((annotFlipT - 0.50f) / 0.50f).coerceIn(0f, 1f)
        val tab2AnnotW = tab2Base * annotFaceReveal * (if (host.tab2AnnotSecondaryBarVisible) 1f else 0f)
        val dir = if (transitioning) {
            if (toTab >= fromTab) 1f else -1f
        } else {
            1f
        }
        return SecondaryMorphWeights(tab0ComicW, tab1ShelfW, tab2AnnotW, dir)
    }

    val shouldMountCapsule by remember(host, activeChromeTabState, isHomeShelfMorph, homeSearchFlipHost, statsAdaptiveChrome) {
        derivedStateOf {
            if (isHomeShelfMorph) {
                false
            } else {
                val (w0, w1, w2, _) = resolveWeights()
                // Pre-mount the Comic pagination capsule & Annotations category capsule at flip takeoff
                // (t > 0.0015f) while alpha stays 0f below t=0.50f, eliminating mid-flight layout/AGSL spikes!
                val flipInvolvingComic = activeChromeTabState.value == 0 &&
                    homeSearchFlipHost != null &&
                    host.tab0ComicSecondaryBarVisible &&
                    host.tab0ComicSecondaryBarContent != null &&
                    (homeSearchFlipHost.isSearchFaceState.value || homeSearchFlipHost.flipProgressState.floatValue > 0.0015f)
                val flipInvolvingAnnot = activeChromeTabState.value == 2 &&
                    statsAdaptiveChrome != null &&
                    host.tab2AnnotSecondaryBarVisible &&
                    host.tab2AnnotSecondaryBarContent != null &&
                    (statsAdaptiveChrome.wallFaceState.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall ||
                        statsAdaptiveChrome.wallFlipProgressState.floatValue > 0.0015f)
                (w0 + w1 + w2) > 0.005f || flipInvolvingComic || flipInvolvingAnnot
            }
        }
    }
    val mountTab0Layer by remember(host, activeChromeTabState, isHomeShelfMorph, homeSearchFlipHost, statsAdaptiveChrome) {
        derivedStateOf {
            if (isHomeShelfMorph || host.tab0ComicSecondaryBarContent == null) {
                false
            } else {
                val flipInvolvingComic = activeChromeTabState.value == 0 &&
                    homeSearchFlipHost != null &&
                    host.tab0ComicSecondaryBarVisible &&
                    (homeSearchFlipHost.isSearchFaceState.value || homeSearchFlipHost.flipProgressState.floatValue > 0.0015f)
                resolveWeights().tab0ComicW > 0.005f || flipInvolvingComic
            }
        }
    }
    val mountTab1Layer by remember(host, activeChromeTabState, isHomeShelfMorph, homeSearchFlipHost, statsAdaptiveChrome) {
        derivedStateOf {
            !isHomeShelfMorph && resolveWeights().tab1ShelfW > 0.005f && host.tab1ShelfSecondaryBarContent != null
        }
    }
    val mountTab2Layer by remember(host, activeChromeTabState, isHomeShelfMorph, homeSearchFlipHost, statsAdaptiveChrome) {
        derivedStateOf {
            if (isHomeShelfMorph || host.tab2AnnotSecondaryBarContent == null) {
                false
            } else {
                val flipInvolvingAnnot = activeChromeTabState.value == 2 &&
                    statsAdaptiveChrome != null &&
                    host.tab2AnnotSecondaryBarVisible &&
                    (statsAdaptiveChrome.wallFaceState.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall ||
                        statsAdaptiveChrome.wallFlipProgressState.floatValue > 0.0015f)
                resolveWeights().tab2AnnotW > 0.005f || flipInvolvingAnnot
            }
        }
    }
    val secondaryBarTopPxState = remember { androidx.compose.runtime.mutableFloatStateOf(-1f) }
    val rootHeightPxState = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val fallbackStatusTopPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        112.dp.toPx()
    }
    val isTab03DFlipState = remember(isHomeShelfMorph, isTabPagerTransitioningState, activeChromeTabState, homeSearchFlipHost) {
        derivedStateOf {
            !isHomeShelfMorph &&
                !isTabPagerTransitioningState.value &&
                activeChromeTabState.value == 0 &&
                homeSearchFlipHost != null &&
                homeSearchFlipHost.flipProgressState.floatValue in
                    com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
        }
    }
    val secondaryBarFlipCoordCtx = remember(isTab03DFlipState) {
        com.squartor.reader.ui.glass.DualFaceFlipCoordContext(
            isRotatedProvider = { isTab03DFlipState.value },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                if (shouldMountCapsule) {
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(0, 0)
                    }
                } else {
                    layout(0, 0) {}
                }
            }
            .padding(top = 12.dp, start = 16.dp, end = 16.dp)
            .height(44.dp)
            .onGloballyPositioned { coords ->
                secondaryBarFlipCoordCtx.flatTargetCoords = coords
                val y = coords.positionInRoot().y
                if (kotlin.math.abs(secondaryBarTopPxState.floatValue - y) > 0.5f) {
                    secondaryBarTopPxState.floatValue = y
                }
                val rootH = coords.findRootCoordinates().size.height.toFloat()
                if (rootH > 1f && kotlin.math.abs(rootHeightPxState.floatValue - rootH) > 0.5f) {
                    rootHeightPxState.floatValue = rootH
                }
            }
            .graphicsLayer {
                val flipT = homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
                val isTab03DFlip = isTab03DFlipState.value
                if (isTab03DFlip) {
                    val comicAlpha = if (host.tab0ComicSecondaryBarVisible) {
                        (host.tab0ComicSecondaryBarAlphaProvider?.invoke() ?: 1f).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val off0 = host.tab0ComicSecondaryBarOffsetYDpProvider?.invoke() ?: 0f
                    translationY = off0.dp.toPx()
                    if (flipT < 0.5f || comicAlpha <= 0.004f) {
                        alpha = 0f
                        rotationY = 90f
                        rotationX = 0f
                        scaleX = 0.875f
                        scaleY = 0.875f
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                    } else {
                        val lift = kotlin.math.sin(flipT * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                        val s = 1f - com.squartor.reader.ui.glass.DUAL_FACE_FLIP_MIN_SCALE_DROP * lift
                        val barTop = secondaryBarTopPxState.floatValue.takeIf { it >= 0f } ?: fallbackStatusTopPx
                        val rootH = rootHeightPxState.floatValue
                        val pivotY = if (size.height > 1f && rootH > 1f) {
                            (rootH * 0.5f - barTop) / size.height
                        } else {
                            0.5f
                        }
                        alpha = comicAlpha
                        rotationY = 180f * (1f - flipT)
                        rotationX = -com.squartor.reader.ui.glass.DUAL_FACE_FLIP_TILT_X_DEG * lift
                        scaleX = s
                        scaleY = s
                        cameraDistance = com.squartor.reader.ui.glass.DUAL_FACE_FLIP_CAMERA_DISTANCE_DP * density
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, pivotY)
                    }
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
                } else {
                    val (w0, w1, w2, _) = resolveWeights()
                    val combined = (w0 + w1 + w2).coerceIn(0f, 1f)
                    val smoothCombined = combined * combined * (3f - 2f * combined)
                    alpha = if (isHomeShelfMorph) 0f else smoothCombined
                    val s = lerp(0.955f, 1f, smoothCombined)
                    scaleX = s
                    scaleY = s
                    rotationY = 0f
                    rotationX = 0f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                    val off0 = host.tab0ComicSecondaryBarOffsetYDpProvider?.invoke() ?: 0f
                    val off1 = host.tab1ShelfSecondaryBarOffsetYDpProvider?.invoke() ?: 0f
                    val effectiveOffsetDp = if (combined > 0.001f) {
                        (off0 * w0 + off1 * w1) / combined
                    } else {
                        0f
                    }
                    translationY = effectiveOffsetDp.dp.toPx()
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                }
            },
    ) {
        // Persistent single 44dp Vitro Liquid Glass outer capsule — stays stationary during Tab 0 (Comic) <-> Tab 1 (Shelf) <-> Tab 2 (Annotations)!
        // Provide secondaryBarFlipCoordCtx so Tab 0 3D rotationY flips bypass RuntimeShader RenderEffect
        // (eliminating Android 16 HWUI's right/bottom dark charcoal clipping on the pagination capsule).
        androidx.compose.runtime.CompositionLocalProvider(
            com.squartor.reader.ui.glass.LocalDualFaceFlipCoordContext provides secondaryBarFlipCoordCtx,
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        com.squartor.reader.ui.glass.syncVitroBackdropCoordinates(
                            from = chromeBackdrop,
                            to = isolatedSecondaryBackdrop,
                        )
                    }
                    .ios27GlassSurface(
                        shape = CircleShape,
                        palette = palette,
                        style = readingStyle,
                        variant = Ios27GlassVariant.Chrome,
                        backdrop = if (powerSave) null else isolatedSecondaryBackdrop,
                        isInteractive = false,
                        showContrastBorder = false,
                        shadowScale = 1f,
                        suspendVitroBlur = powerSave || suspended || chromeBackdrop == null,
                        showFingerHighlight = false,
                    ),
            )
        }

        // Layer A: Tab 0 Comic Pagination Bar inner content (`‹ 上一页 | 第 1 页 ⌄ | 下一页 ›`)
        if (mountTab0Layer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val isTrans = isTabPagerTransitioningState.value
                        val flipT = homeSearchFlipHost?.flipProgressState?.floatValue ?: 0f
                        if (!isTrans && activeChromeTabState.value == 0 && flipT in 0.5f..0.9985f) {
                            alpha = 1f
                            translationX = 0f
                        } else {
                            val (w0, w1, w2, dir) = resolveWeights()
                            val inMorph = w0 > 0.005f && (w1 > 0.005f || w2 > 0.005f)
                            val remapped = if (inMorph) ((w0 - 0.52f) / 0.48f).coerceIn(0f, 1f) else w0
                            val smooth = remapped * remapped * (3f - 2f * remapped)
                            alpha = smooth
                            translationX = -14.dp.toPx() * dir * (1f - smooth)
                        }
                    },
            ) {
                host.tab0ComicSecondaryBarContent?.invoke(palette)
            }
        }

        // Layer B: Tab 1 Shelf Filter Capsule Track inner content (`在读 6 | 未读 62 | 全部 100`)
        if (mountTab1Layer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val (w0, w1, w2, dir) = resolveWeights()
                        val inMorph = w1 > 0.005f && (w0 > 0.005f || w2 > 0.005f)
                        val remapped = if (inMorph) ((w1 - 0.52f) / 0.48f).coerceIn(0f, 1f) else w1
                        val smooth = remapped * remapped * (3f - 2f * remapped)
                        alpha = smooth
                        val slideSign = if (w2 > w0) -1f else 1f
                        translationX = 14.dp.toPx() * slideSign * dir * (1f - smooth)
                    },
            ) {
                host.tab1ShelfSecondaryBarContent?.invoke(palette, chromeBackdrop, suspended)
            }
        }

        // Layer C: Tab 2 Annotations Wall Category Capsule Track inner content (`书签 N | 划线 N | 想法 N`)
        if (mountTab2Layer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val isTrans = isTabPagerTransitioningState.value
                        val annotFlipT = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                            ?: if (statsAdaptiveChrome?.wallFaceState?.value == com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall) 1f else 0f
                        if (!isTrans && activeChromeTabState.value == 2) {
                            alpha = if (annotFlipT > 0.50f && host.tab2AnnotSecondaryBarVisible) 1f else 0f
                            translationX = 0f
                        } else {
                            val (w0, w1, w2, dir) = resolveWeights()
                            val inMorph = w2 > 0.005f && (w0 > 0.005f || w1 > 0.005f)
                            val remapped = if (inMorph) ((w2 - 0.52f) / 0.48f).coerceIn(0f, 1f) else w2
                            val smooth = remapped * remapped * (3f - 2f * remapped)
                            alpha = smooth
                            translationX = 14.dp.toPx() * dir * (1f - smooth)
                        }
                    },
            ) {
                host.tab2AnnotSecondaryBarContent?.invoke(palette, chromeBackdrop, suspended)
            }
        }
    }
}

@Composable
internal fun SharedTopSelectionCloseSlot(
    host: SharedTopChromeHost,
    isShelfTabState: State<Boolean>,
    visibleState: State<Boolean>,
    palette: AppPalette,
    readingStyle: com.squartor.reader.model.ReadingStyle,
    chromeBackdrop: GlassBackdrop?,
    topPillHeight: androidx.compose.ui.unit.Dp,
) {
    val showSelectionClose by remember(isShelfTabState, host) {
        derivedStateOf { isShelfTabState.value && host.tab1IsSelectionMode }
    }
    AnimatedVisibility(
        visible = showSelectionClose,
        enter = fadeIn(tween(170, easing = FastOutSlowInEasing)) + expandHorizontally(
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
            expandFrom = Alignment.Start,
        ),
        exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) + shrinkHorizontally(
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            shrinkTowards = Alignment.Start,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(topPillHeight)
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = palette,
                        style = readingStyle,
                        backdrop = chromeBackdrop,
                        disableVitroBackdrop = chromeBackdrop == null,
                        verticalOnly = false,
                        maxPullDp = 24.dp,
                        useLayoutOffset = true,
                        pressScaleTarget = 1.12f,
                        showFingerHighlight = true,
                        onClick = {
                            if (visibleState.value) {
                                host.tab1OnExitSelection?.invoke()
                            }
                        },
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "退出多选",
                    tint = palette.text,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
    }
}

/**
 * Immutable value-typed left-anchored capsule clip shape so Compose's ReusableGraphicsLayerScope
 * reliably invalidates RenderNode Outline on every morph frame without resizing Vitro's GlassNode FBO.
 */
internal data class LeftAnchoredCapsuleShape(
    val visibleWidthPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = visibleWidthPx.coerceIn(1f, size.width.coerceAtLeast(1f))
        val h = size.height.coerceAtLeast(1f)
        val r = (minOf(w, h) * 0.5f).coerceAtLeast(0.5f)
        return Outline.Rounded(
            RoundRect(
                left = 0f,
                top = 0f,
                right = w,
                bottom = h,
                cornerRadius = CornerRadius(r, r),
            ),
        )
    }
}

/**
 * Immutable value-typed right-anchored capsule clip shape so Compose's ReusableGraphicsLayerScope
 * reliably invalidates RenderNode Outline on every morph frame without resizing Vitro's GlassNode FBO.
 */
internal data class RightAnchoredCapsuleShape(
    val visibleWidthPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = visibleWidthPx.coerceIn(1f, size.width.coerceAtLeast(1f))
        val h = size.height.coerceAtLeast(1f)
        val r = (minOf(w, h) * 0.5f).coerceAtLeast(0.5f)
        val left = (size.width - w).coerceAtLeast(0f)
        return Outline.Rounded(
            RoundRect(
                left = left,
                top = 0f,
                right = size.width,
                bottom = h,
                cornerRadius = CornerRadius(r, r),
            ),
        )
    }
}

