package com.squartor.reader.ui.glass

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.SurfaceMaterialMode
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme

private val DefaultAlwaysOneFloatProvider: () -> Float = { 1f }

/**
 * Canonical geometry constants matching Shelf top-right `[Search | Layout | More]` capsule
 * (`MainSharedTopBar.kt` / `ShelfComponents.kt`) so Shelf and Reader top-right capsules
 * share 100% identical dimensions and rhythm.
 */
object FusedGlassCapsuleDefaults {
    val Height: Dp = 44.dp
    val CellWidth: Dp = 40.dp
    val CellHeight: Dp = 38.dp
    val ItemSpacing: Dp = 2.dp
    val HorizontalPadding: Dp = 4.dp
    val SingleItemHorizontalPadding: Dp = 2.dp
    val IconSize: Dp = 20.dp

    fun capsuleWidth(itemCount: Int): Dp {
        val count = itemCount.coerceAtLeast(1)
        return if (count <= 1) {
            Height
        } else {
            (count * 40 + (count - 1) * 2 + 8).dp
        }
    }
}

@Immutable
data class FusedCapsuleAction(
    val key: String,
    val icon: ImageVector,
    val contentDescription: String,
    val tint: Color = Color.Unspecified,
    val active: Boolean = false,
    val enabled: Boolean = true,
    val hidden: Boolean = false,
    val visibilityProvider: () -> Float = DefaultAlwaysOneFloatProvider,
    val animateIconChange: Boolean = false,
    val onPlaced: ((LayoutCoordinates) -> Unit)? = null,
    val onClick: () -> Unit,
)

/**
 * Canonical reusable iOS 27 Liquid Glass fused multi-action capsule.
 *
 * Geometry parity with Shelf top-right capsule:
 * - Height `44.dp`, cell width `40.dp`, item spacing `2.dp`, horizontal padding `4.dp` (`132.dp` for 3 actions).
 * - Right-to-left fan reveal (`startT = 0.14f + reverseIdx * 0.11f`, smoothstep alpha/scale/slide)
 *   read strictly in `graphicsLayer` with zero per-frame recomposition.
 * - Active cell displays `ios27LiftedInnerPillSurface`.
 * - Outer glass shell uses `vitroInteractiveCard` for tactile swell, drag pull, and finger spotlight.
 * - Supports `receiveTrigger` for canonical `Receive` bounce (`0.92 -> 1.0`, `zeta=0.42, k=460, v0=1.35`).
 */
@Composable
fun FusedGlassCapsule(
    actions: List<FusedCapsuleAction>,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    style: ReadingStyle = LocalReadingStyle.current,
    variant: Ios27GlassVariant = Ios27GlassVariant.Chrome,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    darkPaperOverride: Boolean? = null,
    revealProgressProvider: () -> Float = DefaultAlwaysOneFloatProvider,
    wholeVisibilityProvider: () -> Float = DefaultAlwaysOneFloatProvider,
    wholeHidden: Boolean = false,
    receiveTrigger: Int = 0,
    suspended: Boolean = false,
    useLayoutOffset: Boolean = false,
    showFloatingCapsuleChrome: Boolean = false,
    showFloatingCapsuleShadow: Boolean = true,
    showContrastBorder: Boolean = false,
    tintOverride: Color = Color.Unspecified,
    prebakedLightShadowAlphaProvider: (() -> Float)? = null,
    onCapsulePlaced: ((LayoutCoordinates) -> Unit)? = null,
) {
    if (actions.isEmpty()) return
    val density = LocalDensity.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val isDark = darkPaperOverride ?: (LocalGlassDarkTheme.current ?: !palette.isLight)
    val isLight = !isDark
    if (prebakedLightShadowAlphaProvider != null && !isDark && !powerSave) {
        remember { PrebakedOuterShadow.getBitmap() }
    }
    val totalItems = actions.size
    val horizPadDp = if (totalItems <= 1) {
        FusedGlassCapsuleDefaults.SingleItemHorizontalPadding
    } else {
        FusedGlassCapsuleDefaults.HorizontalPadding
    }
    val capsuleWidthDp = FusedGlassCapsuleDefaults.capsuleWidth(totalItems)
    val fanSlidePx = with(density) { 16.dp.toPx() }

    val receiveScale = remember { Animatable(1f) }
    LaunchedEffect(receiveTrigger) {
        if (receiveTrigger > 0 && !powerSave) {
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

    // Never disable Vitro backdrop when `suspended = true` (Spec redline #1: pass `suspendVitroBlur`
    // so GlassNode stays mounted with zero fallback flash; never read visibilityProvider in composition).
    // Always wrap shared backdrop in an isolated Vitro backdrop synced per-draw so AnimatedVisibility
    // mount/unmount cycles (e.g. Reader HUD 2nd/Nth open) never drop border/glass sampling.
    val effectiveSourceBackdrop = if (powerSave || !surfaceMaterial.usesRealtimeBackdrop) null else backdrop
    val isolatedBackdrop = rememberIsolatedVitroBackdrop(effectiveSourceBackdrop)
    val disableVitro = isolatedBackdrop == null
    val contrastRimBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.68f),
                0.38f to Color.Black.copy(alpha = 0.045f),
                1f to Color.Black.copy(alpha = 0.085f),
            )
        } else {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.32f),
                0.38f to Color.White.copy(alpha = 0.09f),
                1f to Color.White.copy(alpha = 0.18f),
            )
        }
    }

    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val useAgslLiquid = !disableVitro &&
        surfaceMaterial == SurfaceMaterialMode.liquidGlass &&
        RenderPerfLabState.singlePassAgslGlass &&
        !powerSave &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        findPreBlurredBackdrop(effectiveSourceBackdrop, preBlurredBackdrops) != null
    val useLiveVitroSingleLayer = !disableVitro &&
        surfaceMaterial.usesOpticalRefraction &&
        !powerSave &&
        !useAgslLiquid
    val capsuleGlassState = rememberSafeGlassEffectState(
        active = useLiveVitroSingleLayer && !wholeHidden && !suspended,
    )
    CompositionLocalProvider(LocalGlassDarkTheme provides isDark) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .width(capsuleWidthDp)
                .height(FusedGlassCapsuleDefaults.Height)
                .onPlaced { coords -> onCapsulePlaced?.invoke(coords) }
                .drawBehind {
                    if (!useAgslLiquid && isolatedBackdrop != null) {
                        syncVitroBackdropCoordinates(from = effectiveSourceBackdrop, to = isolatedBackdrop)
                    }
                    if (!useLiveVitroSingleLayer && !useAgslLiquid && prebakedLightShadowAlphaProvider != null && !isDark && !powerSave && !wholeHidden) {
                        val shadowVis = prebakedLightShadowAlphaProvider().coerceIn(0f, 1f)
                        if (shadowVis > 0.004f) {
                            val rs = receiveScale.value
                            val scaledW = size.width * rs
                            val scaledH = size.height * rs
                            PrebakedOuterShadow.draw(
                                scope = this,
                                left = (size.width - scaledW) * 0.5f,
                                top = (size.height - scaledH) * 0.5f,
                                width = scaledW,
                                height = scaledH,
                                spreadPx = 10.dp.toPx() * rs,
                                tint = Color.Black,
                                alpha = 0.085f * shadowVis,
                                cornerRadiusPx = scaledH * 0.5f,
                            )
                        }
                    }
                }
                .graphicsLayer {
                    val vis = wholeVisibilityProvider().coerceIn(0f, 1f)
                    alpha = if (wholeHidden) 0f else vis
                    val rs = receiveScale.value
                    scaleX = rs
                    scaleY = rs
                }
                .then(
                    if (useLiveVitroSingleLayer || useAgslLiquid) {
                        // On API 33+, share SinglePassAgslLiquidGlass 1:1 with SinglePassAgslPopoverGlassLayer
                        // so open/close morph handoffs have 0.00% specular rim or luminance shift.
                        Modifier.ios27GlassSurface(
                            shape = CircleShape,
                            palette = palette,
                            style = style,
                            variant = variant,
                            backdrop = if (useAgslLiquid) effectiveSourceBackdrop else isolatedBackdrop,
                            tintOverride = tintOverride,
                            isInteractive = useLiveVitroSingleLayer && !wholeHidden && !suspended,
                            state = if (useLiveVitroSingleLayer) capsuleGlassState else null,
                            showContrastBorder = false,
                            darkPaperOverride = darkPaperOverride,
                            shadowScale = if (showFloatingCapsuleShadow || prebakedLightShadowAlphaProvider != null) 1f else 0f,
                            isHidden = false,
                            suspendVitroBlur = suspended,
                            showFingerHighlight = false,
                        )
                    } else {
                        Modifier.vitroInteractiveCard(
                            shape = CircleShape,
                            variant = variant,
                            palette = palette,
                            style = style,
                            backdrop = isolatedBackdrop,
                            disableVitroBackdrop = disableVitro,
                            isHidden = false,
                            suspendVitroBlur = suspended,
                            verticalOnly = false,
                            maxPullDp = 24.dp,
                            useLayoutOffset = useLayoutOffset,
                            pressScaleTarget = 1.06f,
                            showFingerHighlight = true,
                            showFloatingCapsuleChrome = showFloatingCapsuleChrome,
                            showFloatingCapsuleShadow = showFloatingCapsuleShadow,
                            darkPaperOverride = darkPaperOverride,
                            tintOverride = tintOverride,
                            onClick = null,
                        )
                    },
                )
                .then(
                    if (!useLiveVitroSingleLayer && !useAgslLiquid && showContrastBorder) {
                        Modifier.drawWithCache {
                            val strokePx = 0.8.dp.toPx()
                            val half = strokePx * 0.5f
                            val stroke = Stroke(width = strokePx)
                            onDrawWithContent {
                                drawContent()
                                if (size.width > 2f && size.height > 2f) {
                                    val drawW = (size.width - strokePx).coerceAtLeast(1f)
                                    val drawH = (size.height - strokePx).coerceAtLeast(1f)
                                    val r = drawH * 0.5f
                                    drawRoundRect(
                                        brush = contrastRimBrush,
                                        topLeft = Offset(half, half),
                                        size = Size(drawW, drawH),
                                        cornerRadius = CornerRadius(r, r),
                                        style = stroke,
                                    )
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = horizPadDp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FusedGlassCapsuleDefaults.ItemSpacing, Alignment.End),
            ) {
                actions.forEachIndexed { idx, action ->
                    val reverseIdx = (totalItems - 1 - idx).coerceAtLeast(0)
                    val startT = (0.14f + reverseIdx * 0.11f).coerceAtMost(0.45f)
                    val spanT = (1f - startT).coerceAtLeast(0.25f)
                    val resolvedTint = if (action.tint.isSpecified) action.tint else palette.text
                    key(action.key) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(
                                    width = FusedGlassCapsuleDefaults.CellWidth,
                                    height = FusedGlassCapsuleDefaults.CellHeight,
                                )
                                .onPlaced { coords -> action.onPlaced?.invoke(coords) }
                                .graphicsLayer {
                                    val revealT = revealProgressProvider().coerceIn(0f, 1f)
                                    val rawItemP = ((revealT - startT) / spanT).coerceIn(0f, 1f)
                                    val smoothItemP = rawItemP * rawItemP * (3f - 2f * rawItemP)
                                    val itemVis = action.visibilityProvider().coerceIn(0f, 1f)
                                    val effectiveVis = if (action.hidden && itemVis <= 0.01f) 0f else itemVis
                                    alpha = smoothItemP * effectiveVis
                                    val s = 0.64f + 0.36f * smoothItemP
                                    scaleX = s
                                    scaleY = s
                                    translationX = (1f - smoothItemP) * fanSlidePx * (reverseIdx + 0.5f)
                                }
                                .then(
                                    if (action.active) {
                                        Modifier.ios27LiftedInnerPillSurface(
                                            shape = CircleShape,
                                            palette = palette,
                                            style = style,
                                            lifted = true,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .glassPressable(
                                    onClick = action.onClick,
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = action.enabled && !action.hidden && !wholeHidden,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = isDark,
                                    contentDescription = action.contentDescription,
                                ),
                        ) {
                            if (action.animateIconChange) {
                                AnimatedContent(
                                    targetState = action.icon,
                                    transitionSpec = {
                                        (fadeIn(tween(150)) + scaleIn(initialScale = 0.72f, animationSpec = tween(170))) togetherWith
                                            (fadeOut(tween(110)) + scaleOut(targetScale = 0.72f, animationSpec = tween(110)))
                                    },
                                    label = "fusedCapsuleIconAnim",
                                ) { targetIcon ->
                                    Icon(
                                        imageVector = targetIcon,
                                        contentDescription = action.contentDescription,
                                        tint = resolvedTint,
                                        modifier = Modifier.size(FusedGlassCapsuleDefaults.IconSize),
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = action.contentDescription,
                                    tint = resolvedTint,
                                    modifier = Modifier.size(FusedGlassCapsuleDefaults.IconSize),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Canonical 44dp circular Liquid Glass orb control (Reader Close/Bookmark/TOC/Aa, Shelf theme orb).
 * Pairs `ios27GlassSurface` refraction + finger spotlight with zero-delay `GlassPressTier.Orb`
 * press (`0.90` -> `Receive` rebound) and optional `receiveTrigger` landing bounce.
 */
@Composable
fun GlassOrb44(
    onClick: () -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    size: Dp = FusedGlassCapsuleDefaults.Height,
    style: ReadingStyle = LocalReadingStyle.current,
    variant: Ios27GlassVariant = Ios27GlassVariant.Chrome,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    darkPaperOverride: Boolean? = null,
    enabled: Boolean = true,
    active: Boolean = false,
    hidden: Boolean = false,
    visibilityProvider: () -> Float = DefaultAlwaysOneFloatProvider,
    receiveTrigger: Int = 0,
    suspended: Boolean = false,
    showFloatingCapsuleChrome: Boolean = false,
    showFloatingCapsuleShadow: Boolean = true,
    contentDescription: String? = null,
    onPlaced: ((LayoutCoordinates) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val powerSave = LocalPowerSaveMode.current
    val isDark = darkPaperOverride ?: (LocalGlassDarkTheme.current ?: !palette.isLight)
    val isLight = !isDark

    val receiveScale = remember { Animatable(1f) }
    LaunchedEffect(receiveTrigger) {
        if (receiveTrigger > 0 && !powerSave) {
            receiveScale.animateTo(
                targetValue = 0.965f,
                animationSpec = tween(durationMillis = 50, easing = FastOutSlowInEasing),
            )
            receiveScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.55f,
                    stiffness = 460f,
                    visibilityThreshold = 0.001f,
                ),
            )
        }
    }

    // Never detach Vitro backdrop on `suspended` or `hidden`; forward via `suspendVitroBlur`/`isHidden`
    // and read `visibilityProvider()` exclusively inside `graphicsLayer` (zero per-frame recomposition).
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val effectiveBackdrop = if (powerSave || !surfaceMaterial.usesRealtimeBackdrop) null else backdrop
    val isolatedBackdrop = rememberIsolatedVitroBackdrop(effectiveBackdrop)
    val useAgslLiquid = effectiveBackdrop != null &&
        surfaceMaterial == SurfaceMaterialMode.liquidGlass &&
        RenderPerfLabState.singlePassAgslGlass &&
        !powerSave &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        findPreBlurredBackdrop(effectiveBackdrop, preBlurredBackdrops) != null
    val useLiveVitroSingleLayer = isolatedBackdrop != null &&
        surfaceMaterial.usesOpticalRefraction &&
        !powerSave &&
        !useAgslLiquid
    val orbInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val orbGlassState = rememberSafeGlassEffectState(
        interactionSource = orbInteraction,
        active = useLiveVitroSingleLayer && enabled && !hidden && !suspended,
    )
    val orbHaptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    CompositionLocalProvider(LocalGlassDarkTheme provides isDark) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(size)
                .onPlaced { coords -> onPlaced?.invoke(coords) }
                .drawBehind {
                    if (!useAgslLiquid && isolatedBackdrop != null) {
                        syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedBackdrop)
                    }
                }
                .graphicsLayer {
                    val vis = visibilityProvider().coerceIn(0f, 1f)
                    alpha = if (hidden && vis <= 0.01f) 0f else vis
                    val rs = receiveScale.value
                    scaleX = rs
                    scaleY = rs
                }
                .then(
                    if (!useLiveVitroSingleLayer) {
                        Modifier.glassPressable(
                            onClick = onClick,
                            shape = CircleShape,
                            tier = GlassPressTier.Orb,
                            enabled = enabled && !hidden,
                            haptic = HapticFeedbackType.TextHandleMove,
                            isDarkSurface = isDark,
                            contentDescription = contentDescription,
                        )
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (!useLiveVitroSingleLayer && !useAgslLiquid && showFloatingCapsuleChrome && showFloatingCapsuleShadow) {
                        Modifier.ios27FloatingCapsuleOuterShadow(
                            shape = CircleShape,
                            isLight = isLight,
                            suspended = suspended,
                        )
                    } else {
                        Modifier
                    },
                )
                .ios27GlassSurface(
                    shape = CircleShape,
                    palette = palette,
                    style = style,
                    variant = variant,
                    backdrop = if (useAgslLiquid) effectiveBackdrop else isolatedBackdrop,
                    isInteractive = useLiveVitroSingleLayer && enabled && !hidden,
                    state = if (useLiveVitroSingleLayer) orbGlassState else null,
                    interactionSource = if (useLiveVitroSingleLayer) orbInteraction else null,
                    showContrastBorder = false,
                    darkPaperOverride = darkPaperOverride,
                    shadowScale = if ((useLiveVitroSingleLayer || useAgslLiquid) && showFloatingCapsuleShadow) 1f else 0f,
                    isHidden = hidden,
                    suspendVitroBlur = suspended,
                    showFingerHighlight = !useLiveVitroSingleLayer && !useAgslLiquid,
                )
                .then(
                    if (useLiveVitroSingleLayer) {
                        Modifier.clickable(
                            enabled = enabled && !hidden,
                            interactionSource = orbInteraction,
                            indication = null,
                        ) {
                            orbHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        }
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (!useLiveVitroSingleLayer && !useAgslLiquid && showFloatingCapsuleChrome) {
                        Modifier.ios27FloatingCapsuleMilkyRim(
                            shape = CircleShape,
                            isLight = isLight,
                        )
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (active) {
                        Modifier
                            .padding(3.dp)
                            .ios27LiftedInnerPillSurface(
                                shape = CircleShape,
                                palette = palette,
                                style = style,
                                lifted = true,
                            )
                    } else {
                        Modifier
                    },
                ),
            content = content,
        )
    }
}

/**
 * Convenience icon overload for [GlassOrb44].
 */
@Composable
fun GlassOrb44(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    size: Dp = FusedGlassCapsuleDefaults.Height,
    iconSize: Dp = FusedGlassCapsuleDefaults.IconSize,
    tint: Color = Color.Unspecified,
    style: ReadingStyle = LocalReadingStyle.current,
    variant: Ios27GlassVariant = Ios27GlassVariant.Chrome,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    darkPaperOverride: Boolean? = null,
    enabled: Boolean = true,
    active: Boolean = false,
    hidden: Boolean = false,
    visibilityProvider: () -> Float = DefaultAlwaysOneFloatProvider,
    receiveTrigger: Int = 0,
    suspended: Boolean = false,
    showFloatingCapsuleChrome: Boolean = false,
    showFloatingCapsuleShadow: Boolean = true,
    onPlaced: ((LayoutCoordinates) -> Unit)? = null,
) {
    val resolvedTint = if (tint.isSpecified) tint else palette.text
    GlassOrb44(
        onClick = onClick,
        palette = palette,
        modifier = modifier,
        size = size,
        style = style,
        variant = variant,
        backdrop = backdrop,
        darkPaperOverride = darkPaperOverride,
        enabled = enabled,
        active = active,
        hidden = hidden,
        visibilityProvider = visibilityProvider,
        receiveTrigger = receiveTrigger,
        suspended = suspended,
        showFloatingCapsuleChrome = showFloatingCapsuleChrome,
        showFloatingCapsuleShadow = showFloatingCapsuleShadow,
        contentDescription = contentDescription,
        onPlaced = onPlaced,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = resolvedTint,
            modifier = Modifier.size(iconSize),
        )
    }
}
