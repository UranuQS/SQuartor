package com.squartor.reader.ui.glass

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme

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
 * - Outer glass shell delegates atomically to [LiquidGlassCapsule] for unified single-pass AGSL
 *   refraction, 2D hyperbolic rubber-band drag/rebound, finger spotlight, and `receiveTrigger` bounce.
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
    showFloatingCapsuleShadow: Boolean = true,
    tintOverride: Color = Color.Unspecified,
    onCapsulePlaced: ((LayoutCoordinates) -> Unit)? = null,
) {
    if (actions.isEmpty()) return
    val density = LocalDensity.current
    val isDark = darkPaperOverride ?: (LocalGlassDarkTheme.current ?: !palette.isLight)
    val totalItems = actions.size
    val horizPadDp = if (totalItems <= 1) {
        FusedGlassCapsuleDefaults.SingleItemHorizontalPadding
    } else {
        FusedGlassCapsuleDefaults.HorizontalPadding
    }
    val capsuleWidthDp = FusedGlassCapsuleDefaults.capsuleWidth(totalItems)
    val fanSlidePx = with(density) { 16.dp.toPx() }
    val capsuleInteractive = !wholeHidden && !suspended && actions.any { it.enabled && !it.hidden }

    LiquidGlassCapsule(
        palette = palette,
        modifier = modifier
            .width(capsuleWidthDp)
            .height(FusedGlassCapsuleDefaults.Height),
        shape = CircleShape,
        style = style,
        variant = variant,
        backdrop = backdrop,
        darkPaperOverride = darkPaperOverride,
        tintOverride = tintOverride,
        enabled = capsuleInteractive,
        hidden = wholeHidden,
        suspended = suspended,
        visibilityProvider = wholeVisibilityProvider,
        receiveTrigger = receiveTrigger,
        shadowScale = if (showFloatingCapsuleShadow) 1f else 0f,
        maxPullX = 16.dp,
        maxPullY = 14.dp,
        spotlightAccentColor = palette.primarySoft,
        spotlightIntensity = 0.72f,
        onPlaced = onCapsulePlaced,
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
                                haloColor = Color.Transparent,
                                scaleOnPress = false,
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
