package com.squartor.reader.ui.glass

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

internal val DefaultAlwaysOneFloatProvider: () -> Float = { 1f }
private val DefaultAlwaysTrueProvider: () -> Boolean = { true }

/**
 * Canonical iOS hyperbolic rubber-band curve for 2D Liquid Glass drag pull.
 */
internal fun liquidGlassRubberBand(offset: Float, limit: Float): Float {
    if (limit <= 0f) return 0f
    return (offset * limit) / (abs(offset) + limit)
}

/**
 * Content scope for [LiquidGlassOrb], exposing live press/drag lift and dragged root bounds
 * without forcing recompositions per frame when read inside `graphicsLayer` or click callbacks.
 */
interface LiquidGlassOrbScope : BoxScope {
    val pressLift: Float
    val glyphScale: Float
    fun liveBoundsInRoot(): Rect?
}

/**
 * Content scope for [LiquidGlassCapsule], exposing live drag lift and dragged root bounds
 * for inner child controls (e.g., morphing sheet handoff anchors).
 */
interface LiquidGlassCapsuleScope : BoxScope {
    val pressLift: Float
    fun liveBoundsInRoot(): Rect?
}

private class LiquidGlassOrbScopeImpl(
    private val delegate: BoxScope,
    private val liftProvider: () -> Float,
    private val swellScale: Float,
    private val boundsProvider: () -> Rect?,
) : LiquidGlassOrbScope, BoxScope by delegate {
    override val pressLift: Float
        get() = liftProvider()

    override val glyphScale: Float
        get() = 1f + ((if (swellScale.isFinite()) swellScale else 1.05f) - 1f) * liftProvider()

    override fun liveBoundsInRoot(): Rect? = boundsProvider()
}

private class LiquidGlassCapsuleScopeImpl(
    private val delegate: BoxScope,
    private val liftProvider: () -> Float,
    private val boundsProvider: () -> Rect?,
) : LiquidGlassCapsuleScope, BoxScope by delegate {
    override val pressLift: Float
        get() = liftProvider()

    override fun liveBoundsInRoot(): Rect? = boundsProvider()
}

/**
 * Canonical circular Liquid Glass button primitive.
 *
 * Atomically binds:
 * - Single-pass AGSL true refraction (`0%..100%` blur, with isolated Vitro fallback when needed)
 * - Immediate Glasmio size-adaptive outward press swell (`Float.NaN` default -> auto `computeGlasmioControlPressScale`)
 * - 2D hyperbolic rubber-band drag & spring rebound (`dampingRatio = 0.62f, stiffness = 460f`)
 * - Single-Pass AGSL `BigGlow + LittleGlow` press illumination (with `vitroFingerSpotlight` fallback below API 33)
 * - Optional haptic feedback, `receiveTrigger` landing bounce, semantics, and live dragged bounds handoff
 */
@Composable
fun LiquidGlassOrb(
    onTap: (Rect?) -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    size: Dp = FusedGlassCapsuleDefaults.Height,
    style: ReadingStyle = LocalReadingStyle.current,
    variant: Ios27GlassVariant = Ios27GlassVariant.Chrome,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    darkPaperOverride: Boolean? = null,
    tintOverride: Color = Color.Unspecified,
    enabled: Boolean = true,
    hidden: Boolean = false,
    suspended: Boolean = false,
    allowDragProvider: () -> Boolean = DefaultAlwaysTrueProvider,
    allowPressLift: Boolean = true,
    visibilityProvider: () -> Float = DefaultAlwaysOneFloatProvider,
    scaleProvider: () -> Float = DefaultAlwaysOneFloatProvider,
    receiveTrigger: Int = 0,
    shadowScale: Float = 1f,
    pressSwellScale: Float = Float.NaN,
    maxPullX: Dp = 14.dp,
    maxPullY: Dp = 14.dp,
    commitRadius: Dp = 44.dp,
    spotlightAccentColor: Color = Color.Unspecified,
    spotlightMaxRadiusDp: Dp = 52.dp,
    spotlightIntensity: Float = 0.72f,
    showSpotlight: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    externalPressed: Boolean = false,
    externalDragging: Boolean = false,
    onDraggingChanged: ((Boolean) -> Unit)? = null,
    onBoundsChanged: ((Rect) -> Unit)? = null,
    onPlaced: ((LayoutCoordinates) -> Unit)? = null,
    hapticFeedback: HapticFeedbackType? = null,
    contentDescription: String? = null,
    onClickActionLabel: String? = contentDescription,
    content: @Composable LiquidGlassOrbScope.() -> Unit,
) {
    LiquidGlassInteractiveShell(
        shape = CircleShape,
        palette = palette,
        modifier = modifier.size(size),
        style = style,
        variant = variant,
        backdrop = backdrop,
        darkPaperOverride = darkPaperOverride,
        tintOverride = tintOverride,
        enabled = enabled,
        hidden = hidden,
        suspended = suspended,
        allowDragProvider = allowDragProvider,
        allowPressLift = allowPressLift,
        visibilityProvider = visibilityProvider,
        scaleProvider = scaleProvider,
        receiveTrigger = receiveTrigger,
        shadowScale = shadowScale,
        pressSwellScale = pressSwellScale,
        maxPullX = maxPullX,
        maxPullY = maxPullY,
        commitRadius = commitRadius,
        spotlightAccentColor = spotlightAccentColor,
        spotlightMaxRadiusDp = spotlightMaxRadiusDp,
        spotlightIntensity = spotlightIntensity,
        showSpotlight = showSpotlight,
        interactionSource = interactionSource,
        externalPressed = externalPressed,
        externalDragging = externalDragging,
        onDraggingChanged = onDraggingChanged,
        onBoundsChanged = onBoundsChanged,
        onPlaced = onPlaced,
        hapticFeedback = hapticFeedback,
        contentDescription = contentDescription,
        onClickActionLabel = onClickActionLabel,
        onTap = onTap,
    ) { liftProvider, boundsProvider ->
        val orbScope = remember(this, liftProvider, pressSwellScale, boundsProvider) {
            LiquidGlassOrbScopeImpl(
                delegate = this,
                liftProvider = liftProvider,
                swellScale = pressSwellScale,
                boundsProvider = boundsProvider,
            )
        }
        orbScope.content()
    }
}

/**
 * Canonical pill/capsule Liquid Glass primitive supporting both:
 * - **Single-action capsule** (`onTap != null`, e.g., Reader book progress capsule): immediate press
 *   swell, 2D rubber-band drag, spotlight, and tap commit with live dragged bounds.
 * - **Multi-child interactive container** (`onTap == null`, e.g., fused top-bar action capsule,
 *   search quick-jump pill, bottom chapter/TTS strip): intercepts drags on `PointerEventPass.Initial`
 *   past `0.70 * touchSlop` so inner buttons receive crisp taps while dragging anywhere pulls the
 *   whole capsule cleanly with 2D rubber-band damping and cancels accidental child clicks.
 */
@Composable
fun LiquidGlassCapsule(
    palette: AppPalette,
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = CircleShape,
    style: ReadingStyle = LocalReadingStyle.current,
    variant: Ios27GlassVariant = Ios27GlassVariant.Chrome,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    darkPaperOverride: Boolean? = null,
    tintOverride: Color = Color.Unspecified,
    enabled: Boolean = true,
    hidden: Boolean = false,
    suspended: Boolean = false,
    allowDragProvider: () -> Boolean = DefaultAlwaysTrueProvider,
    allowPressLift: Boolean = true,
    visibilityProvider: () -> Float = DefaultAlwaysOneFloatProvider,
    scaleProvider: () -> Float = DefaultAlwaysOneFloatProvider,
    receiveTrigger: Int = 0,
    shadowScale: Float = 1f,
    pressSwellScale: Float = Float.NaN,
    maxPullX: Dp = 16.dp,
    maxPullY: Dp = 14.dp,
    commitRadius: Dp = 46.dp,
    spotlightAccentColor: Color = Color.Unspecified,
    spotlightMaxRadiusDp: Dp = 64.dp,
    spotlightIntensity: Float = 0.78f,
    showSpotlight: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    externalPressed: Boolean = false,
    externalDragging: Boolean = false,
    onDraggingChanged: ((Boolean) -> Unit)? = null,
    onBoundsChanged: ((Rect) -> Unit)? = null,
    onPlaced: ((LayoutCoordinates) -> Unit)? = null,
    hapticFeedback: HapticFeedbackType? = null,
    contentDescription: String? = null,
    onClickActionLabel: String? = contentDescription,
    onTap: ((Rect?) -> Unit)? = null,
    content: @Composable LiquidGlassCapsuleScope.() -> Unit,
) {
    LiquidGlassInteractiveShell(
        shape = shape,
        palette = palette,
        modifier = modifier,
        style = style,
        variant = variant,
        backdrop = backdrop,
        darkPaperOverride = darkPaperOverride,
        tintOverride = tintOverride,
        enabled = enabled,
        hidden = hidden,
        suspended = suspended,
        allowDragProvider = allowDragProvider,
        allowPressLift = allowPressLift,
        visibilityProvider = visibilityProvider,
        scaleProvider = scaleProvider,
        receiveTrigger = receiveTrigger,
        shadowScale = shadowScale,
        pressSwellScale = pressSwellScale,
        maxPullX = maxPullX,
        maxPullY = maxPullY,
        commitRadius = commitRadius,
        spotlightAccentColor = spotlightAccentColor,
        spotlightMaxRadiusDp = spotlightMaxRadiusDp,
        spotlightIntensity = spotlightIntensity,
        showSpotlight = showSpotlight,
        interactionSource = interactionSource,
        externalPressed = externalPressed,
        externalDragging = externalDragging,
        onDraggingChanged = onDraggingChanged,
        onBoundsChanged = onBoundsChanged,
        onPlaced = onPlaced,
        hapticFeedback = hapticFeedback,
        contentDescription = contentDescription,
        onClickActionLabel = onClickActionLabel,
        onTap = onTap,
    ) { liftProvider, boundsProvider ->
        val capsuleScope = remember(this, liftProvider, boundsProvider) {
            LiquidGlassCapsuleScopeImpl(
                delegate = this,
                liftProvider = liftProvider,
                boundsProvider = boundsProvider,
            )
        }
        capsuleScope.content()
    }
}

@Composable
private fun LiquidGlassInteractiveShell(
    shape: CornerBasedShape,
    palette: AppPalette,
    modifier: Modifier,
    style: ReadingStyle,
    variant: Ios27GlassVariant,
    backdrop: GlassBackdrop?,
    darkPaperOverride: Boolean?,
    tintOverride: Color,
    enabled: Boolean,
    hidden: Boolean,
    suspended: Boolean,
    allowDragProvider: () -> Boolean,
    allowPressLift: Boolean,
    visibilityProvider: () -> Float,
    scaleProvider: () -> Float,
    receiveTrigger: Int,
    shadowScale: Float,
    pressSwellScale: Float,
    maxPullX: Dp,
    maxPullY: Dp,
    commitRadius: Dp,
    spotlightAccentColor: Color,
    spotlightMaxRadiusDp: Dp,
    spotlightIntensity: Float,
    showSpotlight: Boolean,
    interactionSource: MutableInteractionSource?,
    externalPressed: Boolean,
    externalDragging: Boolean,
    onDraggingChanged: ((Boolean) -> Unit)?,
    onBoundsChanged: ((Rect) -> Unit)?,
    onPlaced: ((LayoutCoordinates) -> Unit)?,
    hapticFeedback: HapticFeedbackType?,
    contentDescription: String?,
    onClickActionLabel: String?,
    onTap: ((Rect?) -> Unit)?,
    content: @Composable BoxScope.(liftProvider: () -> Float, boundsProvider: () -> Rect?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val isDark = darkPaperOverride ?: (LocalGlassDarkTheme.current ?: !palette.isLight)
    val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
    val sampling = rememberResolvedLiquidGlassSampling(
        backdrop = backdrop,
        blurLevel = style.glassBlurLevel,
    )
    val useSinglePassAgsl = sampling.useSinglePassAgsl
    val contactGroup = LocalLiquidGlassContactGroup.current
    val delegateGlassToGroup = contactGroup != null && contactGroup.isSinglePassActive && !suspended
    val isolatedBackdrop = if (useSinglePassAgsl || delegateGlassToGroup) {
        null
    } else {
        rememberIsolatedVitroBackdrop(backdrop)
    }
    val effectiveBackdrop = if (useSinglePassAgsl) backdrop else isolatedBackdrop

    var restingRect by remember { mutableStateOf<Rect?>(null) }
    var restingCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val measuredSizePxState = remember { mutableStateOf(Size.Zero) }
    val dragOffsetXState = remember { mutableFloatStateOf(0f) }
    val dragOffsetYState = remember { mutableFloatStateOf(0f) }
    var snapBackJob by remember { mutableStateOf<Job?>(null) }
    var localPressed by remember { mutableStateOf(false) }
    var localDragging by remember { mutableStateOf(false) }
    val pressDownUptimeMsState = remember { mutableLongStateOf(0L) }
    val pointerPosState = remember { mutableStateOf(Offset.Unspecified) }
    val spotlightPressedState = remember { mutableStateOf(false) }
    val glowDriver = rememberGlasmioPressGlowDriver()

    val receiveScale = remember { Animatable(1f) }
    LaunchedEffect(receiveTrigger) {
        if (receiveTrigger > 0) {
            receiveScale.animateTo(
                targetValue = 1f,
                initialVelocity = -1.85f,
                animationSpec = spring(
                    dampingRatio = 0.46f,
                    stiffness = 460f,
                    visibilityThreshold = 0.001f,
                ),
            )
        }
    }

    val isSingleAction = onTap != null
    val isLiftEngaged = allowPressLift && enabled && !hidden &&
        (localPressed || localDragging || externalPressed || externalDragging)
    val liftAnim = remember { Animatable(0f) }
    var prevLiftEngaged by remember { mutableStateOf(false) }
    LaunchedEffect(isLiftEngaged) {
        val sz = measuredSizePxState.value
        val longDimDp = if (sz.width > 1f || sz.height > 1f) {
            maxOf(sz.width, sz.height) / density.density
        } else {
            44f
        }
        if (isLiftEngaged) {
            if (!prevLiftEngaged && pressDownUptimeMsState.longValue == 0L) {
                pressDownUptimeMsState.longValue = SystemClock.uptimeMillis()
            }
            prevLiftEngaged = true
            liftAnim.animateTo(
                targetValue = 1f,
                animationSpec = glasmioControlPressSpring(longDimDp),
            )
        } else {
            val wasEngaged = prevLiftEngaged
            prevLiftEngaged = false
            if (hidden) {
                liftAnim.snapTo(0f)
            } else {
                if (wasEngaged && enabled) {
                    val heldMs = (SystemClock.uptimeMillis() - pressDownUptimeMsState.longValue).coerceAtLeast(0L)
                    if (heldMs < 110L) {
                        val holdDelayMs = (110L - heldMs).coerceIn(40L, 110L)
                        val holdJob = launch {
                            liftAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = glasmioControlPressSpring(longDimDp),
                            )
                        }
                        delay(holdDelayMs)
                        holdJob.cancel()
                    }
                }
                pressDownUptimeMsState.longValue = 0L
                liftAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = glasmioControlReleaseSpring(longDimDp),
                )
            }
        }
    }

    var prevExternalPressed by remember { mutableStateOf(externalPressed) }
    LaunchedEffect(externalPressed, enabled, hidden) {
        if (!enabled || hidden) {
            prevExternalPressed = false
            return@LaunchedEffect
        }
        if (externalPressed && !prevExternalPressed && !localPressed) {
            pressDownUptimeMsState.longValue = SystemClock.uptimeMillis()
            glowDriver.onPressDown(scope, Offset.Unspecified)
        } else if (!externalPressed && prevExternalPressed && !localPressed) {
            glowDriver.onPressUp(scope)
        }
        prevExternalPressed = externalPressed
    }

    LaunchedEffect(enabled, hidden) {
        if (!enabled || hidden) {
            localPressed = false
            if (localDragging) {
                localDragging = false
                onDraggingChanged?.invoke(false)
            }
            spotlightPressedState.value = false
            glowDriver.cancel(scope)
            snapBackJob?.cancel()
            if (hidden) {
                dragOffsetXState.floatValue = 0f
                dragOffsetYState.floatValue = 0f
            } else if (abs(dragOffsetXState.floatValue) > 0.5f || abs(dragOffsetYState.floatValue) > 0.5f) {
                val startX = dragOffsetXState.floatValue
                val startY = dragOffsetYState.floatValue
                snapBackJob = scope.launch {
                    launch {
                        animate(
                            initialValue = startX,
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                        ) { v, _ -> dragOffsetXState.floatValue = v }
                    }
                    launch {
                        animate(
                            initialValue = startY,
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                        ) { v, _ -> dragOffsetYState.floatValue = v }
                    }
                }
            }
        }
    }

    val currentEnabled by rememberUpdatedState(enabled && !hidden)
    val currentAllowDragProvider by rememberUpdatedState(allowDragProvider)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDraggingChanged by rememberUpdatedState(onDraggingChanged)
    val currentHaptic by rememberUpdatedState(hapticFeedback)
    val currentVisibilityProvider by rememberUpdatedState(visibilityProvider)
    val currentScaleProvider by rememberUpdatedState(scaleProvider)
    val currentHidden by rememberUpdatedState(hidden)
    val currentShadowScale by rememberUpdatedState(shadowScale)
    val currentShowSpotlight by rememberUpdatedState(showSpotlight)
    val currentPressSwellScale by rememberUpdatedState(pressSwellScale)
    val currentTintOverride by rememberUpdatedState(tintOverride)

    val contactSlot = remember(contactGroup) {
        if (contactGroup == null) {
            null
        } else {
            LiquidGlassContactBodySlot(
                coordsProvider = { restingCoords },
                dragOffsetXProvider = { dragOffsetXState.floatValue },
                dragOffsetYProvider = { dragOffsetYState.floatValue },
                liveScaleXProvider = { widthPx, heightPx, d ->
                    val lift = liftAnim.value
                    val pSwell = currentPressSwellScale
                    val swell = if (pSwell.isFinite()) {
                        (1f + (pSwell - 1f) * lift).coerceIn(0.92f, 1.38f)
                    } else {
                        computeGlasmioControlPressScale(
                            widthDp = widthPx / d,
                            heightDp = heightPx / d,
                            puff = lift,
                        )
                    }
                    val deform = computeGlasmioDragDeformExtra(
                        widthPx = widthPx,
                        heightPx = heightPx,
                        dragOffsetX = dragOffsetXState.floatValue,
                        dragOffsetY = dragOffsetYState.floatValue,
                        density = d,
                    )
                    currentScaleProvider() * receiveScale.value * swell + deform.x
                },
                liveScaleYProvider = { widthPx, heightPx, d ->
                    val lift = liftAnim.value
                    val pSwell = currentPressSwellScale
                    val swell = if (pSwell.isFinite()) {
                        (1f + (pSwell - 1f) * lift).coerceIn(0.92f, 1.38f)
                    } else {
                        computeGlasmioControlPressScale(
                            widthDp = widthPx / d,
                            heightDp = heightPx / d,
                            puff = lift,
                        )
                    }
                    val deform = computeGlasmioDragDeformExtra(
                        widthPx = widthPx,
                        heightPx = heightPx,
                        dragOffsetX = dragOffsetXState.floatValue,
                        dragOffsetY = dragOffsetYState.floatValue,
                        density = d,
                    )
                    currentScaleProvider() * receiveScale.value * swell + deform.y
                },
                alphaProvider = { if (currentHidden) 0f else currentVisibilityProvider().coerceIn(0f, 1f) },
                shadowScaleProvider = { if (currentHidden) 0f else currentShadowScale },
                glowDriver = glowDriver,
                showSpotlightProvider = { currentShowSpotlight },
                tintOverrideProvider = { currentTintOverride },
            )
        }
    }
    DisposableEffect(contactGroup, delegateGlassToGroup, contactSlot) {
        if (contactGroup != null && delegateGlassToGroup && contactSlot != null) {
            contactGroup.register(contactSlot)
            onDispose { contactGroup.unregister(contactSlot) }
        } else {
            onDispose {}
        }
    }

    val maxPullXPx = with(density) { maxPullX.toPx() }
    val maxPullYPx = with(density) { maxPullY.toPx() }
    val commitRadiusPx = with(density) { commitRadius.toPx() }
    val resolvedSpotlightAccent = if (spotlightAccentColor.isSpecified) {
        spotlightAccentColor
    } else {
        palette.primarySoft
    }

    val snapshotLiveBounds: () -> Rect? = remember(pressSwellScale, density) {
        {
            val base = restingCoords?.takeIf { it.isAttached }?.boundsInRoot() ?: restingRect
            if (base == null) {
                null
            } else {
                val lift = liftAnim.value
                val swell = if (pressSwellScale.isFinite()) {
                    (1f + (pressSwellScale - 1f) * lift).coerceIn(0.92f, 1.38f)
                } else {
                    computeGlasmioControlPressScale(
                        widthDp = base.width / density.density,
                        heightDp = base.height / density.density,
                        puff = lift,
                    )
                }
                val halfW = base.width * 0.5f * swell
                val halfH = base.height * 0.5f * swell
                val cx = base.center.x + dragOffsetXState.floatValue
                val cy = base.center.y + dragOffsetYState.floatValue
                Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
            }
        }
    }
    val liftProvider: () -> Float = remember { { liftAnim.value.coerceIn(0f, 1f) } }

    fun launchRebound() {
        val releaseX = dragOffsetXState.floatValue
        val releaseY = dragOffsetYState.floatValue
        if (abs(releaseX) <= 0.1f && abs(releaseY) <= 0.1f) {
            dragOffsetXState.floatValue = 0f
            dragOffsetYState.floatValue = 0f
            return
        }
        snapBackJob?.cancel()
        snapBackJob = scope.launch {
            launch {
                animate(
                    initialValue = releaseX,
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                ) { v, _ -> dragOffsetXState.floatValue = v }
            }
            launch {
                animate(
                    initialValue = releaseY,
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                ) { v, _ -> dragOffsetYState.floatValue = v }
            }
        }
    }

    val semanticsModifier = if (isSingleAction) {
        Modifier.semantics(mergeDescendants = true) {
            if (contentDescription != null) {
                this.contentDescription = contentDescription
            }
            role = Role.Button
            onClick(label = onClickActionLabel) {
                if (currentEnabled) {
                    currentHaptic?.let { haptics.performHapticFeedback(it) }
                    currentOnTap?.invoke(snapshotLiveBounds())
                    true
                } else {
                    false
                }
            }
        }
    } else if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
        }
    } else {
        Modifier
    }

    val gestureModifier = if (isSingleAction) {
        Modifier.pointerInput(resolvedInteraction, maxPullXPx, maxPullYPx, commitRadiusPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (!currentEnabled) return@awaitEachGesture
                down.consume()
                snapBackJob?.cancel()
                val press = PressInteraction.Press(down.position)
                if (!resolvedInteraction.tryEmit(press)) {
                    scope.launch { resolvedInteraction.emit(press) }
                }
                pressDownUptimeMsState.longValue = SystemClock.uptimeMillis()
                pointerPosState.value = down.position
                spotlightPressedState.value = true
                glowDriver.onPressDown(scope, down.position)
                localPressed = true
                localDragging = true
                currentOnDraggingChanged?.invoke(true)
                var prevLocalX = down.position.x
                var prevLocalY = down.position.y
                var prevOffsetX = dragOffsetXState.floatValue
                var prevOffsetY = dragOffsetYState.floatValue
                var totalDx = 0f
                var totalDy = 0f
                var lifted = false
                var shouldCommitTap = false
                var tapBounds: Rect? = null
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                            ?: break
                        if (!change.pressed) {
                            lifted = true
                            change.consume()
                            break
                        }
                        pointerPosState.value = change.position
                        glowDriver.onPointerMove(change.position)
                        val curOffsetX = dragOffsetXState.floatValue
                        val curOffsetY = dragOffsetYState.floatValue
                        totalDx += (change.position.x + curOffsetX) - (prevLocalX + prevOffsetX)
                        totalDy += (change.position.y + curOffsetY) - (prevLocalY + prevOffsetY)
                        prevLocalX = change.position.x
                        prevLocalY = change.position.y
                        prevOffsetX = curOffsetX
                        prevOffsetY = curOffsetY
                        val allowRubber = currentEnabled && currentAllowDragProvider()
                        dragOffsetXState.floatValue = if (allowRubber) {
                            liquidGlassRubberBand(totalDx, maxPullXPx)
                        } else {
                            0f
                        }
                        dragOffsetYState.floatValue = if (allowRubber) {
                            liquidGlassRubberBand(totalDy, maxPullYPx)
                        } else {
                            0f
                        }
                        change.consume()
                    }
                    shouldCommitTap = lifted && hypot(totalDx, totalDy) <= commitRadiusPx
                    if (shouldCommitTap) {
                        tapBounds = snapshotLiveBounds()
                    }
                } finally {
                    spotlightPressedState.value = false
                    glowDriver.onPressUp(scope)
                    localPressed = false
                    localDragging = false
                    currentOnDraggingChanged?.invoke(false)
                    val endInteraction = if (lifted) {
                        PressInteraction.Release(press)
                    } else {
                        PressInteraction.Cancel(press)
                    }
                    if (!resolvedInteraction.tryEmit(endInteraction)) {
                        scope.launch { resolvedInteraction.emit(endInteraction) }
                    }
                    launchRebound()
                }
                if (shouldCommitTap && currentEnabled) {
                    currentHaptic?.let { haptics.performHapticFeedback(it) }
                    currentOnTap?.invoke(tapBounds)
                }
            }
        }
    } else {
        Modifier
            .pointerInput(resolvedInteraction, maxPullXPx, maxPullYPx) {
                val dragSlopPx = viewConfiguration.touchSlop * 0.70f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!currentEnabled) return@awaitEachGesture
                    val press = PressInteraction.Press(down.position)
                    if (!resolvedInteraction.tryEmit(press)) {
                        scope.launch { resolvedInteraction.emit(press) }
                    }
                    snapBackJob?.cancel()
                    pressDownUptimeMsState.longValue = SystemClock.uptimeMillis()
                    pointerPosState.value = down.position
                    spotlightPressedState.value = true
                    glowDriver.onPressDown(scope, down.position)
                    localPressed = true
                    var prevLocalX = down.position.x
                    var prevLocalY = down.position.y
                    var prevOffsetX = dragOffsetXState.floatValue
                    var prevOffsetY = dragOffsetYState.floatValue
                    var totalDx = 0f
                    var totalDy = 0f
                    var engagedDrag = false
                    var lifted = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) {
                                lifted = true
                                if (engagedDrag) {
                                    change.consume()
                                }
                                break
                            }
                            pointerPosState.value = change.position
                            glowDriver.onPointerMove(change.position)
                            val curOffsetX = dragOffsetXState.floatValue
                            val curOffsetY = dragOffsetYState.floatValue
                            totalDx += (change.position.x + curOffsetX) - (prevLocalX + prevOffsetX)
                            totalDy += (change.position.y + curOffsetY) - (prevLocalY + prevOffsetY)
                            prevLocalX = change.position.x
                            prevLocalY = change.position.y
                            prevOffsetX = curOffsetX
                            prevOffsetY = curOffsetY
                            val allowRubber = currentEnabled && currentAllowDragProvider()
                            if (allowRubber && !engagedDrag && hypot(totalDx, totalDy) > dragSlopPx) {
                                engagedDrag = true
                                localDragging = true
                                currentOnDraggingChanged?.invoke(true)
                            }
                            if (engagedDrag) {
                                dragOffsetXState.floatValue = liquidGlassRubberBand(totalDx, maxPullXPx)
                                dragOffsetYState.floatValue = liquidGlassRubberBand(totalDy, maxPullYPx)
                                change.consume()
                            }
                        }
                    } finally {
                        spotlightPressedState.value = false
                        glowDriver.onPressUp(scope)
                        localPressed = false
                        val endInteraction = if (lifted) {
                            PressInteraction.Release(press)
                        } else {
                            PressInteraction.Cancel(press)
                        }
                        if (!resolvedInteraction.tryEmit(endInteraction)) {
                            scope.launch { resolvedInteraction.emit(endInteraction) }
                        }
                        if (engagedDrag) {
                            localDragging = false
                            currentOnDraggingChanged?.invoke(false)
                            launchRebound()
                        }
                    }
                }
            }
            // Absorb bare taps on non-button glass padding so touches never leak through to the Reader canvas.
            .clickable(
                enabled = enabled && !hidden,
                interactionSource = resolvedInteraction,
                indication = null,
            ) {}
    }

    val spotlightModifier = if (showSpotlight && !useSinglePassAgsl && !delegateGlassToGroup) {
        Modifier.vitroFingerSpotlight(
            shape = shape,
            accentColor = resolvedSpotlightAccent,
            isDarkSurface = isDark,
            enabled = enabled && !hidden,
            pointerProvider = { pointerPosState.value },
            pressedState = spotlightPressedState,
            externalPointer = true,
            maxRadiusDp = spotlightMaxRadiusDp,
            intensity = spotlightIntensity,
        )
    } else {
        Modifier
    }

    CompositionLocalProvider(LocalGlassDarkTheme provides isDark) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .onPlaced { coords ->
                    if (coords.isAttached) {
                        restingCoords = coords
                        val sz = coords.size
                        if (sz.width > 0 && sz.height > 0) {
                            measuredSizePxState.value = Size(sz.width.toFloat(), sz.height.toFloat())
                        }
                        onPlaced?.invoke(coords)
                    }
                }
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        restingCoords = coords
                        val sz = coords.size
                        if (sz.width > 0 && sz.height > 0) {
                            measuredSizePxState.value = Size(sz.width.toFloat(), sz.height.toFloat())
                        }
                        val rect = coords.boundsInRoot()
                        val moved = restingRect != rect
                        restingRect = rect
                        if (delegateGlassToGroup && moved) {
                            contactGroup.notifySlotPositioned()
                        }
                        onBoundsChanged?.invoke(rect)
                    }
                }
                .offset {
                    IntOffset(
                        x = dragOffsetXState.floatValue.roundToInt(),
                        y = dragOffsetYState.floatValue.roundToInt(),
                    )
                }
                .drawBehind {
                    if (!useSinglePassAgsl && isolatedBackdrop != null) {
                        syncVitroBackdropCoordinates(from = backdrop, to = isolatedBackdrop)
                    }
                }
                .graphicsLayer {
                    clip = false
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    val vis = if (hidden) 0f else currentVisibilityProvider().coerceIn(0f, 1f)
                    alpha = vis
                    val lift = liftAnim.value
                    val swell = if (pressSwellScale.isFinite()) {
                        (1f + (pressSwellScale - 1f) * lift).coerceIn(0.92f, 1.38f)
                    } else {
                        computeGlasmioControlPressScale(
                            widthDp = size.width / this.density,
                            heightDp = size.height / this.density,
                            puff = lift,
                        )
                    }
                    val deform = computeGlasmioDragDeformExtra(
                        widthPx = size.width,
                        heightPx = size.height,
                        dragOffsetX = dragOffsetXState.floatValue,
                        dragOffsetY = dragOffsetYState.floatValue,
                        density = this.density,
                    )
                    val baseS = currentScaleProvider() * receiveScale.value * swell
                    scaleX = baseS + deform.x
                    scaleY = baseS + deform.y
                }
                .then(semanticsModifier)
                .then(
                    if (delegateGlassToGroup) {
                        Modifier
                    } else {
                        Modifier.ios27GlassSurface(
                            shape = shape,
                            palette = palette,
                            style = style,
                            variant = variant,
                            backdrop = effectiveBackdrop,
                            tintOverride = tintOverride,
                            isInteractive = false,
                            state = null,
                            interactionSource = null,
                            showContrastBorder = false,
                            darkPaperOverride = darkPaperOverride,
                            shadowScale = if (!hidden) shadowScale else 0f,
                            isHidden = hidden,
                            suspendVitroBlur = suspended,
                            showFingerHighlight = false,
                            pressGlowProvider = if (showSpotlight && useSinglePassAgsl) {
                                { wPx, hPx ->
                                    glowDriver.buildPressGlow(
                                        density = this.density,
                                        wPx = wPx,
                                        hPx = hPx,
                                        isDark = isDark,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    },
                )
                .then(gestureModifier)
                .then(spotlightModifier),
        ) {
            content(liftProvider, snapshotLiveBounds)
        }
    }
}

/**
 * Canonical Liquid Glass card/panel container primitive (#3 of the 5 public primitives).
 * Wraps unified single-pass AGSL / Vitro surface styling or interactive card drag without exposing
 * underlying rendering-backend branches to business screens.
 */
@Composable
fun LiquidGlassCard(
    palette: AppPalette,
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = RoundedCornerShape(24.dp),
    style: ReadingStyle = LocalReadingStyle.current,
    variant: Ios27GlassVariant = Ios27GlassVariant.Card,
    backdrop: GlassSceneBackdrop? = LocalVitroBackdrop.current,
    darkPaperOverride: Boolean? = null,
    tintOverride: Color = Color.Unspecified,
    interactive: Boolean = false,
    onClick: (() -> Unit)? = null,
    maxPullDp: Dp = 16.dp,
    pressScaleTarget: Float? = null,
    showFingerHighlight: Boolean = interactive,
    shadowScale: Float = 1f,
    suspended: Boolean = false,
    hidden: Boolean = false,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val surfaceModifier = if (interactive) {
        Modifier.vitroInteractiveCard(
            shape = shape,
            variant = variant,
            palette = palette,
            style = style,
            backdrop = backdrop,
            disableVitroBackdrop = backdrop == null,
            isHidden = hidden,
            suspendVitroBlur = suspended,
            maxPullDp = maxPullDp,
            pressScaleTarget = pressScaleTarget,
            showFingerHighlight = showFingerHighlight,
            darkPaperOverride = darkPaperOverride,
            tintOverride = tintOverride,
            onClick = onClick,
        )
    } else {
        Modifier.ios27GlassSurface(
            shape = shape,
            palette = palette,
            style = style,
            variant = variant,
            backdrop = backdrop,
            tintOverride = tintOverride,
            darkPaperOverride = darkPaperOverride,
            shadowScale = shadowScale,
            isHidden = hidden,
            suspendVitroBlur = suspended,
            showFingerHighlight = showFingerHighlight,
        )
    }
    Box(
        contentAlignment = contentAlignment,
        modifier = modifier.then(surfaceModifier),
        content = content,
    )
}

/**
 * Canonical Liquid Glass popover menu primitive (#4a of the 5 public primitives).
 * Enforces unified Glasmio `Grow` / `Stretch` morph physics via [VitroGlassPopoverMenu].
 */
@Composable
fun LiquidGlassPopover(
    visible: Boolean,
    anchorBoundsInRoot: Rect?,
    items: List<VitroGlassPopoverItem>,
    palette: AppPalette,
    onDismiss: () -> Unit,
    backdrop: GlassSceneBackdrop? = LocalVitroBackdrop.current,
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
    textShadow: Shadow? = null,
    placement: VitroPopoverPlacement = VitroPopoverPlacement.CoverAnchor,
    opening: LiquidGlassPopupOpening = LiquidGlassPopupOpening.Grow,
    anchorGapDp: Dp = 8.dp,
    bottomClearanceDp: Dp = 0.dp,
    neckAnchorCenterXInRoot: Float? = null,
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
    onTargetBoundsChanged: ((Rect) -> Unit)? = null,
) {
    VitroGlassPopoverMenu(
        visible = visible,
        anchorBoundsInRoot = anchorBoundsInRoot,
        items = items,
        palette = palette,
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
        textShadow = textShadow,
        placement = placement,
        opening = opening,
        anchorGapDp = anchorGapDp,
        bottomClearanceDp = bottomClearanceDp,
        neckAnchorCenterXInRoot = neckAnchorCenterXInRoot,
        onPresentingChanged = onPresentingChanged,
        onOrbVisibilityChanged = onOrbVisibilityChanged,
        onTargetBoundsChanged = onTargetBoundsChanged,
    )
}

/**
 * Canonical Liquid Glass floating bottom sheet primitive (#4b of the 5 public primitives).
 * Delegates directly to [InWindowVitroBottomSheet] with root-host lifting and iOS opaque-sheet support.
 */
@Composable
fun LiquidGlassSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop? = LocalVitroBackdrop.current,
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
    InWindowVitroBottomSheet(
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

/**
 * Canonical Liquid Glass toggle switch primitive (#5b alongside [LiquidGlassSegmentedDock]).
 */
@Composable
fun LiquidGlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isDarkOverride: Boolean? = null,
) {
    Ios27GlassToggle(
        checked = checked,
        onCheckedChange = onCheckedChange,
        palette = palette,
        modifier = modifier,
        enabled = enabled,
        isDarkOverride = isDarkOverride,
    )
}

/**
 * Canonical Liquid Glass precision slider primitive (#5c alongside [LiquidGlassSegmentedDock]).
 */
@Composable
fun LiquidGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    accentColor: Color = Color.Unspecified,
    step: Float = 0f,
    hapticOnStep: Boolean = false,
    continuousWhileDragging: Boolean = false,
    onDragStart: (() -> Unit)? = null,
    isDarkOverride: Boolean? = null,
    pulseToken: Int = 0,
    endpointBounceToken: Int = 0,
    endpointBounceDirection: Int = 0,
    compactTrackPadding: Boolean = false,
    sliderHeight: Dp = 52.dp,
    belowTrackTickCount: Int = 0,
) {
    Ios27PrecisionSlider(
        value = value,
        onValueChange = onValueChange,
        palette = palette,
        modifier = modifier,
        valueRange = valueRange,
        onValueChangeFinished = onValueChangeFinished,
        accentColor = accentColor,
        step = step,
        hapticOnStep = hapticOnStep,
        continuousWhileDragging = continuousWhileDragging,
        onDragStart = onDragStart,
        isDarkOverride = isDarkOverride,
        pulseToken = pulseToken,
        endpointBounceToken = endpointBounceToken,
        endpointBounceDirection = endpointBounceDirection,
        compactTrackPadding = compactTrackPadding,
        sliderHeight = sliderHeight,
        belowTrackTickCount = belowTrackTickCount,
    )
}

/**
 * Canonical native iOS 26/27 & Glasmio merged capsule stepper primitive (`[ - | + ]`).
 */
@Composable
fun LiquidGlassStepper(
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    canDecrease: Boolean = true,
    canIncrease: Boolean = true,
    isDarkOverride: Boolean? = null,
    compact: Boolean = false,
    decreaseContentDescription: String = "减少",
    increaseContentDescription: String = "增加",
    autorepeat: Boolean = true,
    onRepeatStart: (() -> Unit)? = null,
    onDecreaseRepeat: (() -> Unit)? = null,
    onIncreaseRepeat: (() -> Unit)? = null,
) {
    Ios27CapsuleStepper(
        onDecrease = onDecrease,
        onIncrease = onIncrease,
        palette = palette,
        modifier = modifier,
        enabled = enabled,
        canDecrease = canDecrease,
        canIncrease = canIncrease,
        isDarkOverride = isDarkOverride,
        compact = compact,
        decreaseContentDescription = decreaseContentDescription,
        increaseContentDescription = increaseContentDescription,
        autorepeat = autorepeat,
        onRepeatStart = onRepeatStart,
        onDecreaseRepeat = onDecreaseRepeat,
        onIncreaseRepeat = onIncreaseRepeat,
    )
}

/**
 * Canonical smooth sweeping circular arc activity indicator primitive (HWUI-safe Canvas ring
 * replacing raw Material `CircularProgressIndicator` across all screens, readers, and glass capsules).
 */
@Composable
fun LiquidGlassActivityIndicator(
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    size: Dp = 24.dp,
) {
    Ios27ActivityIndicator(
        modifier = modifier,
        color = color,
        size = size,
    )
}
