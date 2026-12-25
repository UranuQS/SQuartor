package com.squartor.reader.ui.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch

internal val LocalReaderMangaMode = staticCompositionLocalOf { false }
internal val LocalReaderFixedPageMode = staticCompositionLocalOf { false }

internal fun resolveReaderImageCornerRadiusDp(isMangaMode: Boolean): Dp =
    if (isMangaMode) 0.dp else 10.dp

/**
 * 信息栏（Chrome）展开时仍允许用户直接滑动翻页或上下滚动；
 * 仅在目录/设置/搜索等模态面板、脚注弹层、划词、放大镜或关闭动画期间锁定视口滚动。
 */
internal fun allowsReaderViewportScroll(
    isClosing: Boolean,
    overlayState: ReaderOverlayState,
    isFootnoteOpen: Boolean,
    selectionLocked: Boolean,
    loupeActive: Boolean,
): Boolean = !isClosing &&
    (overlayState == ReaderOverlayState.None || overlayState == ReaderOverlayState.Chrome) &&
    !isFootnoteOpen &&
    !selectionLocked &&
    !loupeActive

internal data class ReaderScrollContentPaddingSpec(
    val horizontalDp: Dp,
    val topDp: Dp,
    val bottomDp: Dp,
)

/**
 * Pure JVM-testable scroll-mode padding contract:
 * - Manga mode uses 0.dp horizontal/top padding for 100% full-width seamless panel stitching.
 * - Prose/novel mode ALWAYS retains user page margins, top safe inset, and bottom status-bar clearance.
 */
internal fun resolveReaderScrollContentPadding(
    isMangaMode: Boolean,
    pageMarginDp: Dp,
    effectiveTopPadding: Dp,
    safeBottom: Dp,
): ReaderScrollContentPaddingSpec = if (isMangaMode) {
    ReaderScrollContentPaddingSpec(
        horizontalDp = 0.dp,
        topDp = 0.dp,
        bottomDp = safeBottom + 40.dp,
    )
} else {
    ReaderScrollContentPaddingSpec(
        horizontalDp = pageMarginDp,
        topDp = effectiveTopPadding,
        bottomDp = safeBottom + 76.dp,
    )
}

internal enum class ReaderTapAction {
    PreviousPage,
    NextPage,
    ToggleChrome,
    None,
}

/**
 * Pure JVM-testable tap zone resolver supporting LTR, user-reversed tap, and Japanese manga RTL.
 */
internal fun resolveReaderTapAction(
    tapXRatio: Float,
    tapPageTurnEnabled: Boolean,
    reverseTapPageTurn: Boolean,
    isMangaRtl: Boolean,
): ReaderTapAction {
    val ratio = tapXRatio.coerceIn(0f, 1f)
    val flipDirection = reverseTapPageTurn xor isMangaRtl
    return when {
        ratio < 0.30f -> {
            if (!tapPageTurnEnabled) ReaderTapAction.None
            else if (flipDirection) ReaderTapAction.NextPage
            else ReaderTapAction.PreviousPage
        }
        ratio > 0.70f -> {
            if (!tapPageTurnEnabled) ReaderTapAction.None
            else if (flipDirection) ReaderTapAction.PreviousPage
            else ReaderTapAction.NextPage
        }
        else -> ReaderTapAction.ToggleChrome
    }
}

/**
 * Pure JVM-testable volume-key turn resolver.
 * Volume Down always advances to the logical next page (including Japanese manga RTL mode,
 * where next-page itself flips right-to-left) unless the user explicitly enables [reverseVolumeKeyPageTurn].
 */
@Suppress("UNUSED_PARAMETER")
internal fun resolveVolumeKeyAdvancesNext(
    isVolumeUp: Boolean,
    reverseVolumeKeyPageTurn: Boolean,
    isMangaRtl: Boolean,
): Boolean = if (reverseVolumeKeyPageTurn) isVolumeUp else !isVolumeUp

internal data class ReaderSearchHighlightState(
    val chapterIndex: Int,
    val charOffset: Int,
    val matchLength: Int,
    val matchText: String,
    val triggerSeq: Int,
)

internal data class ReaderImagePulseState(
    val imageSrc: String,
    val triggerSeq: Int,
)

/**
 * Paper-embedded woven V-notch silk bookmark ribbon (`14×26dp`, accent color @ 90%).
 * Rendered strictly inside each paper page container so it moves and curls physically
 * with the page in Slide, Cover, Scroll, and Curl modes.
 *
 * Motion contract:
 * - Adding bookmark on active page: spring drop from top paper edge (`dampingRatio = 0.55f, stiffness = 420f`)
 *   paired with a subtle 2° pendulum settle.
 * - Removing bookmark on active page: smooth 160ms retract back above top paper edge.
 * - Navigating to an already-bookmarked page: snaps settled at `1f` with zero spurious replay.
 */
@Composable
internal fun PaperRibbonBookmark(
    isBookmarked: Boolean,
    accentColor: Color,
    isPaperDark: Boolean,
    animateToken: Int,
    isActiveSlot: Boolean = true,
    isActiveSlotProvider: (() -> Boolean)? = null,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val ribbonWidth = 14.dp
    val ribbonHeight = 26.dp
    val ribbonHeightPx = with(density) { ribbonHeight.toPx() }
    val progress = remember { Animatable(if (isBookmarked) 1f else 0f) }
    val swayDeg = remember { Animatable(0f) }
    var lastBookmarked by remember { mutableStateOf(isBookmarked) }
    var lastToken by remember { mutableIntStateOf(animateToken) }
    val latestIsActiveSlotProvider by rememberUpdatedState(isActiveSlotProvider)

    LaunchedEffect(isBookmarked, animateToken) {
        val activeNow = latestIsActiveSlotProvider?.invoke() ?: isActiveSlot
        val stateChanged = isBookmarked != lastBookmarked
        val tokenChanged = animateToken != lastToken
        lastBookmarked = isBookmarked
        lastToken = animateToken
        if (stateChanged && activeNow && tokenChanged) {
            if (isBookmarked) {
                progress.snapTo(0f)
                swayDeg.snapTo(-2.2f)
                launch {
                    swayDeg.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.38f, stiffness = 260f),
                    )
                }
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
                )
            } else {
                swayDeg.snapTo(0f)
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                )
            }
        } else {
            swayDeg.snapTo(0f)
            val target = if (isBookmarked) 1f else 0f
            if (abs(progress.value - target) > 0.001f) {
                progress.snapTo(target)
            }
        }
    }

    val p = progress.value
    if (p <= 0.004f) return

    val topDarkened = remember(accentColor) { lerpColor(accentColor, Color.Black, 0.16f).copy(alpha = 0.90f) }
    val midFill = remember(accentColor) { accentColor.copy(alpha = 0.92f) }
    val bottomFill = remember(accentColor) { lerpColor(accentColor, Color.Black, 0.06f).copy(alpha = 0.88f) }
    val sheenColor = remember(isPaperDark) { Color.White.copy(alpha = if (isPaperDark) 0.14f else 0.22f) }
    val shadowColor = remember(isPaperDark) { Color.Black.copy(alpha = if (isPaperDark) 0.34f else 0.14f) }
    val ribbonPath = remember { Path() }
    val shadowPath = remember { Path() }

    Box(
        modifier = modifier
            .size(width = ribbonWidth, height = ribbonHeight)
            .graphicsLayer {
                translationY = -(1f - p) * ribbonHeightPx
                rotationZ = swayDeg.value
                transformOrigin = TransformOrigin(0.5f, 0f)
                alpha = (p * 2.2f).coerceIn(0f, 1f)
            }
            .drawWithCache {
                val w = size.width
                val h = size.height
                val notchDepth = 5.5.dp.toPx().coerceAtMost(h * 0.32f)
                val shadowShiftX = 1.1.dp.toPx()
                val shadowShiftY = 1.4.dp.toPx()

                fun buildSwallowtail(path: Path, dx: Float, dy: Float) {
                    path.rewind()
                    path.moveTo(dx, dy)
                    path.lineTo(w + dx, dy)
                    path.lineTo(w + dx, h + dy)
                    path.lineTo(w * 0.5f + dx, (h - notchDepth) + dy)
                    path.lineTo(dx, h + dy)
                    path.close()
                }

                buildSwallowtail(shadowPath, shadowShiftX, shadowShiftY)
                buildSwallowtail(ribbonPath, 0f, 0f)

                val fillBrush = Brush.verticalGradient(
                    0.0f to topDarkened,
                    0.24f to midFill,
                    1.0f to bottomFill,
                )
                val sheenBrush = Brush.horizontalGradient(
                    0.0f to Color.Transparent,
                    0.45f to sheenColor,
                    1.0f to Color.Transparent,
                    startX = w * 0.18f,
                    endX = w * 0.56f,
                )
                val sheenTopLeft = Offset(w * 0.18f, 0f)
                val sheenSize = Size(w * 0.38f, h - notchDepth * 0.65f)

                onDrawBehind {
                    drawPath(path = shadowPath, color = shadowColor)
                    drawPath(path = ribbonPath, brush = fillBrush)
                    drawRect(
                        brush = sheenBrush,
                        topLeft = sheenTopLeft,
                        size = sheenSize,
                    )
                }
            },
    )
}
