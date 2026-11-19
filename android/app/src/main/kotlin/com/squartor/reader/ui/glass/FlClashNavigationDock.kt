package com.squartor.reader.ui.glass

import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.glassEffect
import io.github.itshedimisawi.vitro.glassEffectContainer
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.launch

/**
 * 基于 Vitro 0.1.0 (`glassEffectContainer(spacing = 10.dp)` + `glassEffect`) 的 iOS 27 底部液态玻璃导航栏：
 * - 底部主 4-Tab 胶囊与右侧上下文动作圆球同处一个 `glassEffectContainer(spacing = 10.dp)`，随显隐和近距离交互产生液态融合与分离；
 * - 保留 120Hz/144Hz 物理阻尼弹性滑块与跟手 scrub 拖拽、微放大光学折射与色散、分段触感反馈；
 * - 无 Vitro 上下文时优雅退化为 iOS 27 高对比磨砂胶囊。
 */
@Composable
fun FlClashNavigationDock(
    selectedIndex: Int,
    palette: AppPalette,
    hidden: Boolean,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    destinations: List<DockDestination> = defaultDockDestinations,
    contextualAction: DockContextualAction? = null,
    onOffscreenSettledChanged: ((Boolean) -> Unit)? = null,
    backdrop: GlassBackdrop? = null,
    batchMode: Boolean = false,
    batchAllSelected: Boolean = false,
    batchHasSelection: Boolean = false,
    onBatchSelectAll: () -> Unit = {},
    onBatchMoveToShelf: () -> Unit = {},
    onBatchMergeSeries: () -> Unit = {},
    onBatchDelete: () -> Unit = {},
    onBatchExit: () -> Unit = {},
    importInProgress: Boolean = false,
    importProgress: Float = 0f,
    importJustCompleted: Boolean = false,
    unmountWhenOffscreen: Boolean = true,
    suspendGlassBlur: Boolean = false,
    suspendBackgroundBlur: Boolean = false,
    selectedIndexState: State<Int>? = null,
    onCenterDestinationCenterXChanged: ((Float) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val isLight = palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val vitroBackdrop = if (powerSave) null else (backdrop ?: LocalVitroBackdrop.current)
    val readingStyle = LocalReadingStyle.current
    val lastIndex = max(0, destinations.size - 1)
    val latestSelectedIndexParam = rememberUpdatedState(selectedIndex)
    val resolvedSelectedIndexState = remember(selectedIndexState) {
        selectedIndexState ?: latestSelectedIndexParam
    }
    val safeSelectedState = remember(lastIndex, resolvedSelectedIndexState) {
        derivedStateOf { resolvedSelectedIndexState.value.coerceIn(0, lastIndex) }
    }
    val currentOnSelected by rememberUpdatedState(onSelected)
    val currentOnOffscreenSettledChanged by rememberUpdatedState(onOffscreenSettledChanged)
    val currentBatchMode by rememberUpdatedState(batchMode)
    val currentBatchSelectAll by rememberUpdatedState(onBatchSelectAll)
    val currentBatchMoveToShelf by rememberUpdatedState(onBatchMoveToShelf)
    val currentBatchMergeSeries by rememberUpdatedState(onBatchMergeSeries)
    val currentBatchDelete by rememberUpdatedState(onBatchDelete)
    val currentBatchExit by rememberUpdatedState(onBatchExit)

    val batchProgressState = animateFloatAsState(
        targetValue = if (batchMode) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium),
        label = "dockBatchMode",
    )

    val lens = remember { DockSpring(safeSelectedState.value.toFloat()) }
    val lift = remember { DockSpring(0f) }
    val swell = remember { DockSpring(0f) }
    val stretch = remember { DockSpring(0f) }
    val jelly = remember { DockSpring(0f) }
    val glow = remember { DockSpring(0f) }
    val glowSpread = remember { DockSpring(0f) }

    var glowAt by remember { mutableStateOf(Offset.Zero) }
    var pressedIndex by remember { mutableStateOf<Int?>(null) }
    var dropping by remember { mutableStateOf(false) }
    var isDragScrubbing by remember { mutableStateOf(false) }

    LaunchedEffect(batchMode) {
        if (batchMode) {
            pressedIndex = null
            dropping = false
            lift.springTo(0f, liftDownSpring)
            swell.springTo(0f, pressSpring)
            stretch.springTo(0f, pressSpring)
            glow.springTo(0f, glowOutSpring)
            glowSpread.springTo(0f, glowOutSpring)
        }
    }

    val lensContentShader = remember(powerSave) {
        if (!powerSave && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(AGSL_FLCLASH_LENS_CONTENT_SHADER)
            } catch (_: Throwable) {
                null
            }
        } else null
    }
    val lensShellShader = remember(powerSave) {
        if (!powerSave && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(AGSL_DOCK_LIFTED_DROPLET_SHADER)
            } catch (_: Throwable) {
                null
            }
        } else null
    }
    val cachedLensShellPaint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }

    LaunchedEffect(safeSelectedState) {
        snapshotFlow { safeSelectedState.value }.collect { targetIdx ->
            if (pressedIndex == null && lens.target != targetIdx.toFloat()) {
                dropping = true
                lift.springTo(1f, liftUpSpring)
                lens.springTo(targetIdx.toFloat(), travelSpring)
            }
        }
    }

    val choreographer = remember { Choreographer.getInstance() }
    val loopState = remember { DockSpringLoopState() }

    val frameCallback = remember {
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val dt = if (loopState.lastFrameNanos == 0L) {
                    0.008f
                } else {
                    ((frameTimeNanos - loopState.lastFrameNanos) / 1_000_000_000.0).toFloat()
                }
                loopState.lastFrameNanos = frameTimeNanos

                lens.step(dt)
                lift.step(dt)
                swell.step(dt)
                stretch.step(dt)
                jelly.step(dt)
                glow.step(dt)
                glowSpread.step(dt)

                if (lens.isActive || jelly.isActive) {
                    val v = lens.velocity
                    val braking = max(0f, -lens.acceleration * sign(v))
                    val jellyTarget = JELLY_STRETCH * saturate(abs(v) / JELLY_SPEED) -
                        JELLY_SQUASH * saturate(braking / JELLY_BRAKE)
                    if (abs(jellyTarget - jelly.target) > 0.001f) {
                        jelly.springTo(jellyTarget, jellySpring)
                    }
                }

                if (dropping && pressedIndex == null && lift.value >= LIFT_SNAP) {
                    if (abs(lens.target - lens.value) <= LIFT_RELEASE) {
                        dropping = false
                        lift.springTo(0f, liftDownSpring)
                    }
                }

                val anyActive = lens.isActive || lift.isActive || swell.isActive ||
                    stretch.isActive || jelly.isActive || glow.isActive || glowSpread.isActive ||
                    (dropping && lift.value > 0.001f)
                if (anyActive) {
                    choreographer.postFrameCallback(this)
                } else {
                    loopState.running = false
                    loopState.lastFrameNanos = 0L
                }
            }
        }
    }

    val ensureSpringLoop: () -> Unit = remember {
        {
            if (!loopState.running) {
                loopState.running = true
                loopState.lastFrameNanos = 0L
                choreographer.postFrameCallback(frameCallback)
            }
        }
    }

    DisposableEffect(frameCallback) {
        lens.onActive = ensureSpringLoop
        lift.onActive = ensureSpringLoop
        swell.onActive = ensureSpringLoop
        stretch.onActive = ensureSpringLoop
        jelly.onActive = ensureSpringLoop
        glow.onActive = ensureSpringLoop
        glowSpread.onActive = ensureSpringLoop

        if (lens.isActive || lift.isActive || swell.isActive ||
            stretch.isActive || jelly.isActive || glow.isActive || glowSpread.isActive
        ) {
            ensureSpringLoop()
        }

        onDispose {
            loopState.running = false
            loopState.lastFrameNanos = 0L
            choreographer.removeFrameCallback(frameCallback)
            lens.onActive = null
            lift.onActive = null
            swell.onActive = null
            stretch.onActive = null
            jelly.onActive = null
            glow.onActive = null
            glowSpread.onActive = null
        }
    }

    fun performTickHaptic() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (!view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    fun performConfirmHaptic() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!view.performHapticFeedback(HapticFeedbackConstants.CONFIRM, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)) {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    fun performEdgeHaptic() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    fun performLimitHaptic() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val slideProgressState = animateFloatAsState(
        targetValue = if (hidden) 1.25f else 0f,
        animationSpec = spring(
            dampingRatio = 0.88f,
            stiffness = if (hidden) 560f else 480f,
            visibilityThreshold = 0.002f,
        ),
        label = "dockSlide",
    )
    val isSlideVisible by remember {
        derivedStateOf { slideProgressState.value <= 0.05f }
    }
    val currentPowerSaveState = rememberUpdatedState(powerSave)
    val currentSuspendGlassBlurState = rememberUpdatedState(suspendGlassBlur)
    val currentSuspendBgBlurState = rememberUpdatedState(suspendBackgroundBlur)
    val isDockGlassSuspended by remember {
        derivedStateOf {
            currentSuspendGlassBlurState.value || currentPowerSaveState.value
        }
    }
    val isBackgroundGlassSuspended by remember {
        derivedStateOf {
            currentSuspendGlassBlurState.value || currentSuspendBgBlurState.value || currentPowerSaveState.value
        }
    }
    val slideSettledOffscreen by remember {
        derivedStateOf { slideProgressState.value >= 1.18f }
    }
    val isOffscreenSettled = hidden && slideSettledOffscreen
    LaunchedEffect(isOffscreenSettled) {
        currentOnOffscreenSettledChanged?.invoke(isOffscreenSettled)
    }
    DisposableEffect(Unit) {
        onDispose {
            currentOnOffscreenSettledChanged?.invoke(true)
        }
    }

    val dockAppearance = if (isLight) GlassAppearance.Light else GlassAppearance.Dark
    val blurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
    val distortionLevel = readingStyle.glassDistortionLevel.coerceIn(0f, 1f)
    // 浅/深色模式随设置中的模糊度与扭曲度平滑联动，允许底层柔和氛围光自然透入，避免纯黑死底无反差
    val dockTintOverride = remember(isLight, blurLevel) {
        if (!isLight) {
            val a = (0.02f + blurLevel * 0.36f).coerceIn(0.02f, 0.42f)
            Color(0xFF16181E).copy(alpha = a)
        } else {
            val a = (0.04f + blurLevel * 0.46f).coerceIn(0.04f, 0.56f)
            Color(0xFFFAFAFC).copy(alpha = a)
        }
    }
    val rawPillGlass = rememberIos27Glass(
        style = readingStyle,
        palette = palette,
        variant = Ios27GlassVariant.Chrome,
        isInteractive = false,
        appearanceOverride = dockAppearance,
        tintOverride = dockTintOverride,
    )
    val pillGlass = remember(rawPillGlass, isLight, blurLevel) {
        rawPillGlass.withCleanDockFrostedLook(isLight = isLight, blurLevel = blurLevel)
    }
    // 右侧动作圆球与主胶囊采用同一 GlassMaterial 参数，确保 Vitro glassEffectContainer 自动合并同组渲染管线
    val rawActionGlass = rememberIos27Glass(
        style = readingStyle,
        palette = palette,
        variant = Ios27GlassVariant.Chrome,
        isInteractive = true,
        appearanceOverride = dockAppearance,
        tintOverride = dockTintOverride,
    )
    val actionGlass = remember(rawActionGlass, isLight, blurLevel) {
        rawActionGlass.withCleanDockFrostedLook(isLight = isLight, blurLevel = blurLevel)
    }
    // 落地弹性缩放期间临时关闭 MotionStretch，避免居中的 Layout 尺寸变化触发横向果冻拉伸
    val staticActionGlass = remember(actionGlass) { actionGlass.interactive(false) }
    val pillGlassState = rememberSafeGlassEffectState(active = vitroBackdrop != null)
    val actionInteractionSource = remember { MutableInteractionSource() }
    val actionPressed by actionInteractionSource.collectIsPressedAsState()

    val pillShape = RoundedCornerShape((BAR_HEIGHT_DP * 0.5f).dp)
    val fallbackBorderColor = ios27ContrastBorderColor(palette = palette)
    val fallbackDockBg = remember(isLight, palette) {
        if (isLight) Color(0xFFECEDF3).copy(alpha = 0.92f) else Color(0xFF262832).copy(alpha = 0.86f)
    }

    // 预缓存所有绘制对象，保证 120Hz 静止与拖拽期间零 Path / Paint / Brush 分配
    val cachedShadowClipPath = remember { Path() }
    val cachedInactiveClipPath = remember { Path() }
    val cachedActiveClipPath = remember { Path() }
    val cachedInnerCorePath = remember { Path() }
    val cachedPillShadowClipPath = remember { Path() }
    val cachedOrbShadowClipPath = remember { Path() }
    val cachedShadowBlurPx = with(density) { 6.dp.toPx() }
    val cachedAmbientShadowBlurPx = with(density) { 14.dp.toPx() }
    val cachedSpotShadowBlurPx = with(density) { 5.dp.toPx() }
    val cachedRestingLensShadowBlurPx = with(density) { 3.5.dp.toPx() }
    val rimStrokeWidthPx = with(density) { 0.8.dp.toPx() }
    val progressRingStrokePx = with(density) { 2.6.dp.toPx() }
    val progressGlowStrokePx = with(density) { 5.dp.toPx() }
    val cachedLensShadowPaint = remember(cachedShadowBlurPx) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(cachedShadowBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val cachedDockAmbientShadowPaint = remember(cachedAmbientShadowBlurPx) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(cachedAmbientShadowBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val cachedDockSpotShadowPaint = remember(cachedSpotShadowBlurPx) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(cachedSpotShadowBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val cachedRestingLensShadowPaint = remember(cachedRestingLensShadowBlurPx) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(cachedRestingLensShadowBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val cachedRimStroke = remember(rimStrokeWidthPx) {
        Stroke(width = rimStrokeWidthPx)
    }
    val cachedProgressArcStroke = remember(progressRingStrokePx) {
        Stroke(width = progressRingStrokePx, cap = StrokeCap.Round)
    }
    val cachedProgressGlowStroke = remember(progressGlowStrokePx) {
        Stroke(width = progressGlowStrokePx, cap = StrokeCap.Round)
    }
    val lightOpticalRimBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.62f),
            0.36f to Color.Black.copy(alpha = 0.045f),
            1f to Color.Black.copy(alpha = 0.075f),
        )
    }
    val darkOpticalRimBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.34f),
            0.38f to Color.White.copy(alpha = 0.10f),
            1f to Color.White.copy(alpha = 0.20f),
        )
    }
    val opticalRimBrush = if (isLight) lightOpticalRimBrush else darkOpticalRimBrush
    val cachedUnitGlowBrush = remember {
        Brush.radialGradient(
            0f to Color.White,
            1f to Color.Transparent,
            center = Offset.Zero,
            radius = 1f,
        )
    }

    val atRestCapsuleFill = remember(isLight, blurLevel) {
        if (isLight) {
            val a = (0.58f + blurLevel * 0.36f).coerceIn(0.56f, 0.96f)
            Color.White.copy(alpha = a)
        } else {
            val a = (0.09f + blurLevel * 0.26f).coerceIn(0.09f, 0.36f)
            Color(0xFFF0F2FA).copy(alpha = a)
        }
    }

    val importSpinActive = !batchMode && importInProgress
    val importSpinAngle = remember { Animatable(0f) }
    val orbRingProgressAnim = remember { Animatable(0f) }
    val orbRingAlphaAnim = remember { Animatable(0f) }
    var showImportCompletedCheck by remember { mutableStateOf(false) }
    var prevImportInProgress by remember { mutableStateOf(false) }
    val effectiveImportTarget = when {
        batchMode -> 0f
        importJustCompleted -> 1f
        importInProgress -> importProgress.coerceIn(0f, 1f).coerceAtLeast(0.04f)
        else -> 0f
    }
    LaunchedEffect(batchMode, importInProgress, importJustCompleted, effectiveImportTarget) {
        when {
            batchMode -> {
                prevImportInProgress = false
                showImportCompletedCheck = false
                orbRingAlphaAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                )
                orbRingProgressAnim.snapTo(0f)
            }
            importInProgress -> {
                if (!prevImportInProgress) {
                    prevImportInProgress = true
                    showImportCompletedCheck = false
                    orbRingProgressAnim.snapTo(0f)
                }
                launch {
                    orbRingAlphaAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    )
                }
                orbRingProgressAnim.animateTo(
                    targetValue = maxOf(orbRingProgressAnim.value, effectiveImportTarget),
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                )
            }
            importJustCompleted -> {
                prevImportInProgress = false
                if (orbRingAlphaAnim.value < 0.99f) {
                    launch {
                        orbRingAlphaAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                        )
                    }
                }
                orbRingProgressAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                )
                showImportCompletedCheck = true
            }
            else -> {
                prevImportInProgress = false
                showImportCompletedCheck = false
                if (orbRingAlphaAnim.value > 0.005f) {
                    orbRingAlphaAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    )
                }
                orbRingProgressAnim.snapTo(0f)
            }
        }
    }
    val importSpinScale by animateFloatAsState(
        targetValue = if (importSpinActive) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "dockImportSpinScale",
    )
    val importSpinTint by animateColorAsState(
        targetValue = if (importSpinActive) palette.primary else palette.text,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "dockImportSpinTint",
    )
    LaunchedEffect(importSpinActive) {
        if (importSpinActive) {
            // 平缓加速切入适中转速（1440ms/圈），与外圈进度环同步呈现
            importSpinAngle.animateTo(
                targetValue = importSpinAngle.value + 90f,
                animationSpec = tween(durationMillis = 420, easing = CubicBezierEasing(0.35f, 0f, 1f, 1f)),
            )
            while (true) {
                val base = importSpinAngle.value % 360f
                importSpinAngle.snapTo(base)
                importSpinAngle.animateTo(
                    targetValue = base + 360f,
                    animationSpec = tween(durationMillis = 1440, easing = LinearEasing),
                )
            }
        } else {
            val current = importSpinAngle.value
            val remainder = ((current % 90f) + 90f) % 90f
            if (remainder > 0.5f) {
                importSpinAngle.animateTo(
                    targetValue = current + (90f - remainder),
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                )
            }
            importSpinAngle.snapTo(0f)
        }
    }

    var lastAction by remember { mutableStateOf(contextualAction) }
    if (contextualAction != null) {
        lastAction = contextualAction
    }
    val orbVisible = batchMode || contextualAction != null
    val orbRevealState = animateFloatAsState(
        targetValue = if (orbVisible) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "dockOrbReveal",
    )
    val hasOrbReveal by remember {
        derivedStateOf { orbRevealState.value > 0.02f }
    }
    if (!orbVisible && !hasOrbReveal && lastAction != null) {
        lastAction = null
    }
    val lastReportedOrbBoundsState = remember(contextualAction?.contentDescription) {
        mutableStateOf<Rect?>(null)
    }

    val dockWindowWidthPx = LocalWindowInfo.current.containerSize.width.coerceAtLeast(1)
    val fallbackDockWidthPx = (dockWindowWidthPx - with(density) { 40.dp.roundToPx() }).coerceAtLeast(1)
    var dockContainerWidthPx by remember { mutableIntStateOf(-1) }
    val dockMeasured = dockContainerWidthPx > 0
    val effectiveDockWidthPx = if (dockMeasured) dockContainerWidthPx else fallbackDockWidthPx

    val maxWidth = with(density) { effectiveDockWidthPx.toDp() }
    val hasContextual = batchMode || contextualAction != null
    val desiredOrbFootprintDp = if (hasContextual) (ORB_SIZE_DP + 10f).dp else 0.dp

    val isStretchCompressed by remember(stretch) {
        derivedStateOf { stretch.value > 3f }
    }
    val actionGapDpState = animateDpAsState(
        targetValue = if (actionPressed || isStretchCompressed) 6.dp else 10.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "dockActionGap",
    )

    if (unmountWhenOffscreen && isOffscreenSettled) {
        return
    }
    val suppressOffscreenDraw = !unmountWhenOffscreen && isOffscreenSettled

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { sz ->
                if (sz.width > 0 && dockContainerWidthPx != sz.width) {
                    dockContainerWidthPx = sz.width
                }
            }
            .offset {
                IntOffset(
                    x = 0,
                    y = ((slideProgressState.value * with(density) { 80.dp.toPx() }) + with(density) { LENS_OVERFLOW_PAD_DP.dp.toPx() }).roundToInt(),
                )
            }
            .drawWithContent {
                if (!suppressOffscreenDraw) {
                    drawContent()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val animatedOrbFootprintState = animateDpAsState(
            targetValue = desiredOrbFootprintDp,
            animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMedium),
            label = "dockOrbFootprint",
        )
        val maxWidthState = rememberUpdatedState(maxWidth)
        val minPillWidth = if (hasContextual) 216.dp else 240.dp
        val animatedPillWidthState = remember(minPillWidth, animatedOrbFootprintState) {
            derivedStateOf {
                (maxWidthState.value - animatedOrbFootprintState.value).coerceAtLeast(minPillWidth)
            }
        }

        val barHeightPx = with(density) { BAR_HEIGHT_DP.dp.toPx() }
        val vPadPx = with(density) { LENS_OVERFLOW_PAD_DP.dp.toPx() }
        val padPx = with(density) { BAR_PADDING_DP.dp.toPx() }
        val lensGrowthPx = with(density) { LENS_GROWTH_DP.dp.toPx() }
        val innerHeightPx = max(1f, barHeightPx - padPx * 2f)
        val trackStartX = padPx * 2f
        val barTopPx = vPadPx
        val barBottomPx = vPadPx + barHeightPx

        val computeLensRectPx = { containerWidthPx: Float ->
            val safeW = max(1f, containerWidthPx)
            val innerSpan = max(1f, safeW - padPx * 4f)
            val pitchPx = innerSpan / max(1, destinations.size)
            val lensBaseWidthPx = pitchPx + padPx * 2f
            val curLifted = lift.value.coerceIn(0f, 1.08f)
            val curGrowth = lensGrowthPx * 2f * curLifted
            val curW = (lensBaseWidthPx + curGrowth) * (1f + jelly.value)
            val jellyVert = 1f - max(0f, jelly.value) * 0.24f - min(0f, jelly.value) * 0.85f
            val curH = (innerHeightPx + curGrowth) * jellyVert
            val curLeft = trackStartX + (lens.value + 0.5f) * pitchPx - curW / 2f
            val curTop = vPadPx + padPx + (innerHeightPx - curH) / 2f
            Rect(
                left = curLeft,
                top = curTop,
                right = curLeft + curW,
                bottom = curTop + curH,
            )
        }
        val isLensSettledAtRestNow = {
            lift.value.coerceIn(0f, 1.08f) <= 0.005f && abs(lens.value - safeSelectedState.value) <= 0.01f
        }

        val useVitroDroplet = vitroBackdrop != null &&
            !powerSave &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val dockSceneBackdrop = if (useVitroDroplet) rememberGlassBackdrop() else null
        val isLensLifted by remember {
            derivedStateOf {
                lift.value > 0.005f && batchProgressState.value < 0.98f
            }
        }
        val passthroughGlass = remember(dockAppearance) {
            Glass.Clear.copy(
                blurRadius = 0.dp,
                refractionHeight = 1.dp,
                refractionAmount = 0.dp,
                dispersion = 0f,
                magnification = 1f,
                saturation = 1f,
                brightness = 0f,
                appearance = dockAppearance,
                tint = Color.Unspecified,
                dimming = 0f,
                highlightIntensity = 0f,
                shadowRadius = 0.dp,
                shadowOffset = 0.dp,
                shadowOpacity = 0f,
                isInteractive = false,
            )
        }
        val backdropOverflowDp = 24.dp

        Box(contentAlignment = Alignment.CenterStart) {
            Box(
                modifier = if (useVitroDroplet && dockSceneBackdrop != null) {
                    Modifier
                        .layout { measurable, constraints ->
                            val padIntPx = backdropOverflowDp.roundToPx()
                            val expandedMaxW = if (constraints.hasBoundedWidth) {
                                constraints.maxWidth + padIntPx * 2
                            } else {
                                constraints.maxWidth
                            }
                            val placeable = measurable.measure(constraints.copy(maxWidth = expandedMaxW))
                            val reportedW = (placeable.width - padIntPx * 2).coerceAtLeast(0)
                            layout(reportedW, placeable.height) {
                                placeable.placeRelative(-padIntPx, 0)
                            }
                        }
                        .glassBackdrop(dockSceneBackdrop)
                } else {
                    Modifier
                },
            ) {
                if (useVitroDroplet) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .glassEffectContainer(spacing = 0.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .layout { measurable, _ ->
                                    val pillW = animatedPillWidthState.value.toPx()
                                    val r = computeLensRectPx(pillW)
                                    val hPadPx = backdropOverflowDp.roundToPx()
                                    val w = r.width.roundToInt().coerceAtLeast(1)
                                    val h = r.height.roundToInt().coerceAtLeast(1)
                                    val placeable = measurable.measure(Constraints.fixed(w, h))
                                    layout(w, h) {
                                        placeable.placeRelative(
                                            hPadPx + stretch.value.roundToInt() + r.left.roundToInt(),
                                            r.top.roundToInt(),
                                        )
                                    }
                                }
                                .glassEffect(
                                    backdrop = vitroBackdrop,
                                    glass = if (isLensLifted && !isBackgroundGlassSuspended) passthroughGlass else Glass.Identity,
                                    shape = CircleShape,
                                ),
                        )
                    }
                }

        val orbDragX = remember { Animatable(0f) }
        val orbDragY = remember { Animatable(0f) }
        val computeFusionRimAlpha: Density.() -> Float = {
            if (!hasContextual || orbRevealState.value <= 0.01f) {
                1f
            } else {
                val baseGapPx = actionGapDpState.value.toPx() * orbRevealState.value.coerceIn(0f, 1f)
                val pullClosePx = stretch.value.coerceAtLeast(0f) + swell.value.coerceAtLeast(0f) * 1.5f.dp.toPx()
                val currentGapPx = baseGapPx + orbDragX.value - pullClosePx
                val fadeStartPx = 8.5.dp.toPx()
                val fadeZeroPx = 3.5.dp.toPx()
                ((currentGapPx - fadeZeroPx) / (fadeStartPx - fadeZeroPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
            }
        }

        Row(
            modifier = Modifier
                .then(
                    if (useVitroDroplet) Modifier.padding(horizontal = backdropOverflowDp) else Modifier,
                )
                .then(
                    if (vitroBackdrop != null) {
                        Modifier.glassEffectContainer(spacing = 6.dp)
                    } else {
                        Modifier
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            // =====================================================================
            // 1. 底部主 4-Tab 液态玻璃胶囊（严禁对 .glassEffect 节点施加 graphicsLayer 缩放/平移）
            // =====================================================================
            FlClashDockPillBase(
                animatedPillWidthState = animatedPillWidthState,
                stretch = stretch,
                swell = swell,
                lift = lift,
                glow = glow,
                glowSpread = glowSpread,
                glowAtProvider = { glowAt },
                batchProgressState = batchProgressState,
                slideProgressState = slideProgressState,
                vitroBackdrop = vitroBackdrop,
                isBackgroundGlassSuspended = isBackgroundGlassSuspended,
                isDockGlassSuspended = isDockGlassSuspended,
                isLight = isLight,
                powerSave = powerSave,
                useVitroDroplet = useVitroDroplet,
                pillGlass = pillGlass,
                pillGlassState = pillGlassState,
                pillShape = pillShape,
                fallbackDockBg = fallbackDockBg,
                fallbackBorderColor = fallbackBorderColor,
                atRestCapsuleFill = atRestCapsuleFill,
                computeLensRectPx = computeLensRectPx,
                computeFusionRimAlpha = computeFusionRimAlpha,
                lensShellShader = lensShellShader,
                cachedLensShellPaint = cachedLensShellPaint,
                cachedShadowClipPath = cachedShadowClipPath,
                cachedPillShadowClipPath = cachedPillShadowClipPath,
                cachedDockAmbientShadowPaint = cachedDockAmbientShadowPaint,
                cachedDockSpotShadowPaint = cachedDockSpotShadowPaint,
                cachedRestingLensShadowPaint = cachedRestingLensShadowPaint,
                cachedLensShadowPaint = cachedLensShadowPaint,
                cachedRimStroke = cachedRimStroke,
                opticalRimBrush = opticalRimBrush,
                cachedUnitGlowBrush = cachedUnitGlowBrush,
                rimStrokeWidthPx = rimStrokeWidthPx,
            )

            // =====================================================================
            // 2. 右侧上下文独立动作圆球（与主胶囊同组，支持常态 contextualAction 与批量选择 `×` 无缝变身）
            // =====================================================================
            val activeAction = contextualAction ?: if (hasOrbReveal) lastAction else null
            if (batchMode || activeAction != null || hasOrbReveal) {
                FlClashDockActionOrb(
                    palette = palette,
                    hidden = hidden,
                    isSlideVisible = isSlideVisible,
                    orbVisible = orbVisible,
                    batchMode = batchMode,
                    activeAction = activeAction,
                    unmountWhenOffscreen = unmountWhenOffscreen,
                    orbRevealState = orbRevealState,
                    actionGapDpState = actionGapDpState,
                    slideProgressState = slideProgressState,
                    orbDragX = orbDragX,
                    orbDragY = orbDragY,
                    vitroBackdrop = vitroBackdrop,
                    isLight = isLight,
                    powerSave = powerSave,
                    isDockGlassSuspended = isDockGlassSuspended,
                    isBackgroundGlassSuspended = isBackgroundGlassSuspended,
                    actionInteractionSource = actionInteractionSource,
                    actionPressed = actionPressed,
                    actionGlass = actionGlass,
                    staticActionGlass = staticActionGlass,
                    fallbackDockBg = fallbackDockBg,
                    fallbackBorderColor = fallbackBorderColor,
                    computeFusionRimAlpha = computeFusionRimAlpha,
                    cachedOrbShadowClipPath = cachedOrbShadowClipPath,
                    cachedDockAmbientShadowPaint = cachedDockAmbientShadowPaint,
                    cachedDockSpotShadowPaint = cachedDockSpotShadowPaint,
                    cachedRimStroke = cachedRimStroke,
                    opticalRimBrush = opticalRimBrush,
                    rimStrokeWidthPx = rimStrokeWidthPx,
                    orbRingAlphaAnim = orbRingAlphaAnim,
                    orbRingProgressAnim = orbRingProgressAnim,
                    progressRingStrokePx = progressRingStrokePx,
                    cachedProgressArcStroke = cachedProgressArcStroke,
                    cachedProgressGlowStroke = cachedProgressGlowStroke,
                    showImportCompletedCheck = showImportCompletedCheck,
                    importSpinScale = importSpinScale,
                    importSpinTint = importSpinTint,
                    importSpinAngle = importSpinAngle,
                    lastReportedOrbBoundsState = lastReportedOrbBoundsState,
                    performConfirmHaptic = ::performConfirmHaptic,
                    onBatchExit = { currentBatchExit() },
                )
            }
        }
            } // close dockSceneBackdrop Box
            FlClashDockDropletOverlay(
                useVitroDroplet = useVitroDroplet,
                dockSceneBackdrop = dockSceneBackdrop,
                batchProgressState = batchProgressState,
                isDockGlassSuspended = isDockGlassSuspended,
                isLensLifted = isLensLifted,
                lift = lift,
                stretch = stretch,
                glow = glow,
                glowSpread = glowSpread,
                glowAtProvider = { glowAt },
                animatedPillWidthState = animatedPillWidthState,
                computeLensRectPx = computeLensRectPx,
                isLight = isLight,
                powerSave = powerSave,
                blurLevel = blurLevel,
                distortionLevel = distortionLevel,
                dockAppearance = dockAppearance,
                cachedShadowClipPath = cachedShadowClipPath,
                cachedLensShadowPaint = cachedLensShadowPaint,
                lensShellShader = lensShellShader,
                cachedLensShellPaint = cachedLensShellPaint,
            )

            // C. 图标与手势跟手 Scrub 层 / 书架批量选择操作切换层（位于玻璃水滴上方，保障文字/图标始终锐利无重影，并与主胶囊等宽对齐不遮挡右侧动作球）
            Box(
                modifier = Modifier.layout { measurable, _ ->
                    val w = animatedPillWidthState.value.roundToPx().coerceAtLeast(1)
                    val h = TOTAL_CONTAINER_HEIGHT_DP.dp.roundToPx().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(w, h) {
                        placeable.placeRelative(stretch.value.roundToInt(), 0)
                    }
                },
            ) {
                val activeTint = if (isLight) palette.accentText else lerpColor(palette.primarySoft, Color.White, 0.20f)
                val inactiveColor = if (isLight) Color(0xFF44424A) else Color(0xFFE6E8F2)
                val dangerTint = if (isLight) Color(0xFFDC3545) else Color(0xFFFF6B76)

                AnimatedContent(
                    targetState = batchMode,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        (fadeIn(tween(durationMillis = 200)) + scaleIn(
                            initialScale = 0.94f,
                            animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
                        )) togetherWith (fadeOut(tween(durationMillis = 150)) + scaleOut(
                            targetScale = 0.94f,
                            animationSpec = tween(durationMillis = 150),
                        ))
                    },
                    label = "dockBatchContentMorph",
                ) { isBatch ->
                    if (isBatch) {
                        FlClashDockBatchRow(
                            batchInteractive = !hidden && isSlideVisible,
                            batchAllSelected = batchAllSelected,
                            batchHasSelection = batchHasSelection,
                            activeTint = activeTint,
                            inactiveColor = inactiveColor,
                            dangerTint = dangerTint,
                            onBatchSelectAll = { currentBatchSelectAll() },
                            onBatchMoveToShelf = { currentBatchMoveToShelf() },
                            onBatchMergeSeries = { currentBatchMergeSeries() },
                            onBatchDelete = { currentBatchDelete() },
                            performTickHaptic = ::performTickHaptic,
                            performConfirmHaptic = ::performConfirmHaptic,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(destinations.size, hidden, batchMode) {
                                    if (hidden || currentBatchMode) return@pointerInput
                                    val bottomGestureGuardPx = 1.5.dp.toPx()
                                    val topHitMarginPx = 3.dp.toPx()
                                    val upSwipeAbortThresholdPx = 22.dp.toPx()
                                    val horizontalDragSlopPx = viewConfiguration.touchSlop * 0.45f
                                    val edgeThresholdPx = 3.dp.toPx()
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = true)
                                        if (slideProgressState.value > 0.05f) {
                                            return@awaitEachGesture
                                        }

                                        val liveBarWidthPx = max(1f, size.width.toFloat())
                                        val liveInnerSpan = max(1f, liveBarWidthPx - padPx * 4f)
                                        val livePitchPx = liveInnerSpan / max(1, destinations.size)
                                        val liveTrackStartX = padPx * 2f

                                        fun livePositionAt(xPx: Float): Float {
                                            val pos = (xPx - liveTrackStartX) / livePitchPx - 0.5f
                                            if (pos < 0f) return rubberBand(pos, OVERDRAG)
                                            if (pos > lastIndex) return lastIndex + rubberBand(pos - lastIndex, OVERDRAG)
                                            return pos
                                        }

                                        fun liveIndexAt(pos: Float): Int = pos.roundToInt().coerceIn(0, lastIndex)

                                        val startX = down.position.x
                                        val startY = down.position.y

                                        if (startX < 0f ||
                                            startX > liveBarWidthPx ||
                                            startY < barTopPx - topHitMarginPx ||
                                            startY > barBottomPx - bottomGestureGuardPx
                                        ) {
                                            return@awaitEachGesture
                                        }

                                        val tracker = VelocityTracker()
                                        tracker.addPosition(down.uptimeMillis, down.position)
                                        var dragging = false
                                        var abortedByVerticalGesture = false
                                        var lastX = startX
                                        var wasOverdragging = false
                                        var wasLimitReached = false

                                        val initialIdx = liveIndexAt(livePositionAt(startX))
                                        pressedIndex = initialIdx
                                        dropping = false
                                        isDragScrubbing = false
                                        glowAt = down.position
                                        glowSpread.jumpTo(0f)
                                        glow.springTo(1f, glowInSpring)
                                        lift.springTo(1f, liftUpSpring)
                                        lens.springTo(initialIdx.toFloat(), travelSpring)

                                        var pointerId = down.id
                                        var committed = true
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Main)
                                            val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                                            if (change == null) {
                                                committed = false
                                                break
                                            }
                                            if (change.isConsumed && !dragging) {
                                                abortedByVerticalGesture = true
                                                committed = false
                                                break
                                            }
                                            val dx = change.position.x
                                            val dy = change.position.y
                                            lastX = dx
                                            val rawDx = dx - startX
                                            val rawDy = dy - startY

                                            tracker.addPosition(change.uptimeMillis, change.position)

                                            if (!dragging) {
                                                if (abs(rawDx) > horizontalDragSlopPx && abs(rawDx) >= abs(rawDy) * 0.75f) {
                                                    dragging = true
                                                    isDragScrubbing = true
                                                    swell.springTo(1f, pressSpring)
                                                } else if (rawDy < -upSwipeAbortThresholdPx && abs(rawDy) > abs(rawDx) * 1.6f) {
                                                    abortedByVerticalGesture = true
                                                    committed = false
                                                    break
                                                }
                                            }

                                            if (!change.pressed) {
                                                committed = true
                                                break
                                            }
                                            pointerId = change.id
                                            glowAt = change.position
                                            if (dragging) {
                                                val overshoot = dx - dx.coerceIn(0f, liveBarWidthPx)
                                                val isOverdrag = abs(overshoot) > edgeThresholdPx
                                                if (isOverdrag && !wasOverdragging) {
                                                    wasOverdragging = true
                                                    performEdgeHaptic()
                                                } else if (!isOverdrag && wasOverdragging) {
                                                    wasOverdragging = false
                                                }

                                                val maxPullPx = barHeightPx * PULL_LIMIT
                                                stretch.springTo(
                                                    rubberBand(overshoot, maxPullPx),
                                                    trackSpring,
                                                )

                                                val isAtLimit = abs(stretch.value) >= maxPullPx * 0.90f
                                                if (isAtLimit && !wasLimitReached) {
                                                    wasLimitReached = true
                                                    performLimitHaptic()
                                                } else if (!isAtLimit && wasLimitReached) {
                                                    wasLimitReached = false
                                                }

                                                val pos = livePositionAt(dx)
                                                lens.springTo(pos, followSpring)
                                                val idx = liveIndexAt(pos)
                                                if (idx != pressedIndex) {
                                                    performTickHaptic()
                                                    pressedIndex = idx
                                                }
                                                change.consume()
                                            }
                                        }

                                        if (abortedByVerticalGesture) {
                                            pressedIndex = null
                                            dropping = true
                                            isDragScrubbing = false
                                            lens.springTo(safeSelectedState.value.toFloat(), travelSpring)
                                            lift.springTo(0f, liftDownSpring)
                                            glow.springTo(0f, glowOutSpring)
                                            glowSpread.springTo(1f, glowOutSpring)
                                            stretch.springTo(0f, pressSpring)
                                            swell.springTo(0f, pressSpring)
                                            return@awaitEachGesture
                                        }

                                        val currentPressed = pressedIndex
                                        var releaseVelocityOverride: Float? = null
                                        if (dragging && currentPressed != null && committed) {
                                            val vx = tracker.calculateVelocity().x
                                            val velSlots = (vx / livePitchPx).coerceIn(-12f, 12f)
                                            val endPos = livePositionAt(lastX)
                                            val deltaFromStart = endPos - initialIdx.toFloat()
                                            val lead = (vx / livePitchPx * 0.16f).coerceIn(-1.25f, 1.25f)
                                            var flingIdx = (endPos + lead).roundToInt().coerceIn(0, lastIndex)

                                            if (flingIdx == initialIdx) {
                                                if (abs(deltaFromStart) >= 0.22f && velSlots * deltaFromStart >= -0.4f) {
                                                    flingIdx = (initialIdx + sign(deltaFromStart).toInt()).coerceIn(0, lastIndex)
                                                } else if (abs(velSlots) >= 1.35f && velSlots * deltaFromStart >= -0.05f) {
                                                    flingIdx = (initialIdx + sign(velSlots).toInt()).coerceIn(0, lastIndex)
                                                }
                                            }

                                            if (flingIdx != currentPressed) {
                                                performTickHaptic()
                                                pressedIndex = flingIdx
                                            }
                                            releaseVelocityOverride = (velSlots * 0.65f + lens.velocity * 0.35f).coerceIn(-10f, 10f)
                                        }

                                        val finalIdx = pressedIndex
                                        pressedIndex = null
                                        dropping = true
                                        isDragScrubbing = false
                                        val currentSelected = safeSelectedState.value
                                        val settleIdx = if (committed && finalIdx != null) finalIdx else currentSelected
                                        lens.springTo(settleIdx.toFloat(), travelSpring, velocityOverride = releaseVelocityOverride)
                                        if (lift.value >= LIFT_SNAP && abs(lens.target - lens.value) <= LIFT_RELEASE) {
                                            dropping = false
                                            lift.springTo(0f, liftDownSpring)
                                        }
                                        glow.springTo(0f, glowOutSpring)
                                        glowSpread.springTo(1f, glowOutSpring)
                                        stretch.springTo(0f, pressSpring)
                                        swell.springTo(0f, pressSpring)

                                        if (committed && finalIdx != null) {
                                            if (finalIdx != currentSelected) {
                                                performConfirmHaptic()
                                            } else {
                                                performTickHaptic()
                                            }
                                            currentOnSelected(finalIdx)
                                        }
                                    }
                                },
                        ) {
                            // 外部未选中图标文字层（静止时跳过 clipPath 离屏裁切，保留语义节点 count = 2）
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawWithContent {
                                        if (isLensSettledAtRestNow()) {
                                            this@drawWithContent.drawContent()
                                        } else {
                                            val lensRectPx = computeLensRectPx(size.width)
                                            val r = lensRectPx.height / 2f
                                            cachedInactiveClipPath.reset()
                                            cachedInactiveClipPath.addRoundRect(RoundRect(lensRectPx, CornerRadius(r, r)))
                                            clipPath(cachedInactiveClipPath, clipOp = ClipOp.Difference) {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                    }
                                    .padding(
                                        horizontal = (BAR_PADDING_DP * 2f).dp,
                                        vertical = (LENS_OVERFLOW_PAD_DP + BAR_PADDING_DP).dp,
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    destinations.forEachIndexed { idx, dest ->
                                        val isSelected = idx == safeSelectedState.value
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .drawWithContent {
                                                    if (!(isLensSettledAtRestNow() && idx == safeSelectedState.value)) {
                                                        this@drawWithContent.drawContent()
                                                    }
                                                }
                                                .graphicsLayer(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (isSelected) dest.filled else dest.outlined,
                                                contentDescription = dest.label,
                                                tint = inactiveColor,
                                                modifier = Modifier.size(23.dp),
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = dest.label,
                                                color = inactiveColor,
                                                fontSize = 10.5.sp,
                                                lineHeight = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }

                            // 内部聚焦选中层：静止时跳过 clipPath，抬升/滑动时置于水滴上方并以 AGSL 做纯净 2D 放大
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawWithContent {
                                        if (isLensSettledAtRestNow()) {
                                            this@drawWithContent.drawContent()
                                        } else {
                                            val lensRectPx = computeLensRectPx(size.width)
                                            val r = lensRectPx.height / 2f
                                            cachedActiveClipPath.reset()
                                            cachedActiveClipPath.addRoundRect(RoundRect(lensRectPx, CornerRadius(r, r)))
                                            clipPath(cachedActiveClipPath, clipOp = ClipOp.Intersect) {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                    },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (!powerSave &&
                                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                lensContentShader != null
                                            ) {
                                                Modifier.graphicsLayer {
                                                    val lifted = lift.value.coerceIn(0f, 1.08f)
                                                    val lensRectPx = computeLensRectPx(size.width)
                                                    if (lifted > 0.005f &&
                                                        lensRectPx.width > 1f &&
                                                        lensRectPx.height > 1f
                                                    ) {
                                                        lensContentShader.setFloatUniform("uLensOrigin", lensRectPx.left, lensRectPx.top)
                                                        lensContentShader.setFloatUniform("uLensSize", lensRectPx.width, lensRectPx.height)
                                                        lensContentShader.setFloatUniform("uLift", lifted)
                                                        lensContentShader.setFloatUniform("uIsDark", if (isLight) 0f else 1f)
                                                        lensContentShader.setFloatUniform("uDensity", this.density)
                                                        renderEffect = AndroidRenderEffect.createRuntimeShaderEffect(
                                                            lensContentShader,
                                                            "uTexture",
                                                        ).asComposeRenderEffect()
                                                    } else {
                                                        renderEffect = null
                                                    }
                                                }
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .padding(
                                            horizontal = (BAR_PADDING_DP * 2f).dp,
                                            vertical = (LENS_OVERFLOW_PAD_DP + BAR_PADDING_DP).dp,
                                        ),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        destinations.forEachIndexed { idx, dest ->
                                            val isSelected = idx == safeSelectedState.value
                                            val isCenterAnchorDest = idx == if (destinations.size >= 4) 2 else destinations.size / 2
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .drawWithContent {
                                                        if (!isLensSettledAtRestNow() || idx == safeSelectedState.value) {
                                                            this@drawWithContent.drawContent()
                                                        }
                                                    }
                                                    .graphicsLayer {
                                                        val useAgslZoom = !powerSave &&
                                                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                            lensContentShader != null
                                                        val magnifyScale = if (useAgslZoom) {
                                                            1f
                                                        } else {
                                                            1f + LENS_MAGNIFY * lift.value.coerceIn(0f, 1.08f)
                                                        }
                                                        scaleX = magnifyScale
                                                        scaleY = magnifyScale
                                                    },
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                            ) {
                                                Icon(
                                                    imageVector = if (isSelected) dest.filled else dest.outlined,
                                                    contentDescription = dest.label,
                                                    tint = activeTint,
                                                    modifier = Modifier
                                                        .size(23.dp)
                                                        .then(
                                                            if (isCenterAnchorDest && onCenterDestinationCenterXChanged != null) {
                                                                Modifier.onGloballyPositioned { coords ->
                                                                    if (abs(stretch.value) <= 0.5f &&
                                                                        slideProgressState.value <= 0.01f &&
                                                                        !currentBatchMode
                                                                    ) {
                                                                        onCenterDestinationCenterXChanged(coords.boundsInRoot().center.x)
                                                                    }
                                                                }
                                                            } else {
                                                                Modifier
                                                            },
                                                        ),
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = dest.label,
                                                    color = activeTint,
                                                    fontSize = 10.5.sp,
                                                    lineHeight = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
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
        } // close wrapContent Box
    }
}
