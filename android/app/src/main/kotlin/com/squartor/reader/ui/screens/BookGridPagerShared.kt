package com.squartor.reader.ui.screens

import androidx.compose.animation.core.Animatable as FloatAnimatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared persistent bottom flip chevron host mounted once above the Dock in MainAppShell so
 * switching between Tab 0 (在读) and Tab 1 (书架) reuses the exact same chevron with zero reload.
 */
@Stable
internal class SharedPagerChevronSlot {
    var visible by mutableStateOf(false)
    var isAtLastPage by mutableStateOf(false)
    var isFlipping by mutableStateOf(false)
    var accentColor by mutableStateOf(Color.Unspecified)
    var forwardContentDescription by mutableStateOf("上翻查看更多")
    var backwardContentDescription by mutableStateOf("返回第一页")
    var dragFadeProvider: () -> Float = { 1f }
    var onClick: () -> Unit = {}
}

@Stable
internal class SharedPagerChevronHost {
    val tab0 = SharedPagerChevronSlot()
    val tab1 = SharedPagerChevronSlot()
}

internal val LocalSharedPagerChevronHost = compositionLocalOf<SharedPagerChevronHost?> { null }

/** Bottom coaxial flip chevron cue shared by ReadingNowScreen and ShelfScreen Grid3. */
@Composable
internal fun PagerChevronCue(
    accentColor: Color,
    isAtLastPage: Boolean,
    isFlipping: Boolean,
    isActiveState: State<Boolean>,
    isVisibleState: State<Boolean>,
    pagerTransitioningState: State<Boolean>?,
    forwardContentDescription: String,
    backwardContentDescription: String,
    anchorCenterXPxProvider: () -> Float = { -1f },
    dragFadeProvider: () -> Float = { 1f },
    onClick: () -> Unit,
) {
    val arrowRotState = animateFloatAsState(
        targetValue = if (isAtLastPage) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "pagerArrowDir",
    )
    val flipFadeAnim = remember { FloatAnimatable(if (isFlipping) 0f else 1f) }
    val bobOffsetAnim = remember { FloatAnimatable(0f) }
    var lastNudgedPageState by remember { mutableStateOf(isAtLastPage) }
    LaunchedEffect(isFlipping) {
        if (isFlipping) {
            flipFadeAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
            )
        } else {
            if (flipFadeAnim.value < 0.999f) {
                flipFadeAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                )
            }
        }
    }
    LaunchedEffect(isAtLastPage, isFlipping) {
        if (isFlipping || lastNudgedPageState == isAtLastPage) return@LaunchedEffect
        lastNudgedPageState = isAtLastPage
        if (!isVisibleState.value || !isActiveState.value || pagerTransitioningState?.value == true) {
            if (bobOffsetAnim.value != 0f) bobOffsetAnim.snapTo(0f)
            return@LaunchedEffect
        }
        val peak = if (isAtLastPage) 2.2f else -2.2f
        bobOffsetAnim.animateTo(
            targetValue = peak,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        )
        bobOffsetAnim.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 560f),
        )
    }
    var boxLeftInRootPx by remember { mutableFloatStateOf(0f) }
    var boxWidthPx by remember { mutableFloatStateOf(0f) }
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .onPlaced { coords ->
                val left = coords.positionInRoot().x
                val w = coords.size.width.toFloat()
                if (abs(boxLeftInRootPx - left) > 0.25f) boxLeftInRootPx = left
                if (abs(boxWidthPx - w) > 0.25f) boxWidthPx = w
            }
            .semantics {
                contentDescription = if (isAtLastPage) backwardContentDescription else forwardContentDescription
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowUp,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier
                .size(26.dp)
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        val targetCx = anchorCenterXPxProvider()
                        val dx = if (targetCx > 0f && boxWidthPx > 1f) {
                            (targetCx - (boxLeftInRootPx + boxWidthPx * 0.5f)).roundToInt()
                        } else {
                            0
                        }
                        placeable.placeRelative(dx, 0)
                    }
                }
                .graphicsLayer {
                    alpha = (dragFadeProvider() * flipFadeAnim.value).coerceIn(0f, 1f)
                    translationY = bobOffsetAnim.value.dp.toPx()
                    rotationZ = arrowRotState.value
                },
        )
    }
}
