package com.squartor.reader.ui.screens

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure, unit-testable 1:1 port of reverse-engineered native iOS 18/26 `UIZoomTransition` &
 * `ZoomDismissPhysics.ios26` (grounded in `JakeThomson/swift_transitions` frame-by-frame parity
 * measurements against native iOS `NavigationStack` zoom transitions).
 *
 * Covers:
 * - Push / programmatic pop (`kZoomPushSpring`, critically damped ω = 19 rad/s, aspect lead/lag);
 * - Interactive downward pull-to-dismiss (grab-point pivot shrink, linear-to-rubber-band knee,
 *   cubic fall lag, cross-axis horizontal rubber-band + stiff tracking spring, 120ms velocity
 *   projection commit rule, velocity-carrying arc landing with natural ~3% overshoot);
 * - Interactive horizontal back-swipe dismiss (anywhere on modal, iOS 26 `0.79` scale threshold);
 * - Floating modal geometry (App Store Today iPad-style floating card adapted to phones with
 *   compact controlled-height hero header so low-res covers stay crisp).
 */
internal object Ios26ZoomSpec {
    // Bento / scrapbook outer card & floating modal continuous corner radii (Apple continuous squircle)
    const val BENTO_CARD_CORNER_DP = 10f
    const val SCRAPBOOK_CARD_CORNER_DP = 18f
    const val FLOATING_MODAL_CORNER_DP = 22f
    const val SCRAPBOOK_MODAL_CORNER_DP = 26f

    // Floating modal breathing margins (Apple Today floating card over colorful blurred bokeh backdrop)
    const val FLOATING_MODAL_H_INSET_DP = 18f
    const val FLOATING_MODAL_MAX_WIDTH_DP = 500f
    const val FLOATING_MODAL_TOP_EXTRA_DP = 20f
    const val FLOATING_MODAL_BOTTOM_EXTRA_DP = 24f

    // Controlled hero header height inside the floating modal (~30% height, prevents low-res cover blowup)
    const val HERO_HEADER_HEIGHT_FRACTION = 0.305f
    const val HERO_HEADER_MIN_HEIGHT_DP = 208f
    const val HERO_HEADER_MAX_HEIGHT_DP = 248f

    // Brisk critically-damped iOS 26 open spring + authentic iOS 26 cushioned landing spring
    // (ω ≈ 15.3 rad/s, ζ = 0.72 -> ~3.8% smooth flight-vector inertia overshoot + unhurried settle,
    // matching native iOS 26/27 `ZoomDismissPhysics.landingSpring` feel on tap-close & double-back).
    const val PUSH_STIFFNESS = 440f
    const val PUSH_DAMPING_RATIO = 1.0f
    const val POP_CLOSE_STIFFNESS = 235f
    const val POP_CLOSE_DAMPING_RATIO = 0.72f

    // Aspect lead/lag along the flight line (`zoomVerticalProgress`)
    const val PUSH_VERTICAL_LEAD = -0.05f
    const val POP_VERTICAL_LEAD = 0.03f

    // Source <-> modal content cross-fade windows (`zoom_frame.dart`)
    const val CROSS_FADE_PUSH_WINDOW = 0.55f
    const val CROSS_FADE_POP_START = 0.86f
    const val CROSS_FADE_LANDING_WINDOW = 0.45f
    const val SHADOW_FADE_WINDOW = 0.10f

    // Crisp dark dimming scrim over unblurred underlying wall (no muddy background blur behind
    // floating Liquid Glass orbs; clean Apple modal dimming in both Light and Dark themes).
    const val COVERED_PAGE_RECESSION_SCALE = 0.055f
    const val DIMMING_LIGHT_ALPHA = 0.42f
    const val DIMMING_DARK_ALPHA = 0.58f

    // ZoomDismissPhysics.ios26 (`zoom_dismiss_physics.dart`)
    const val SCALE_GAIN = 0.67f
    const val TRAVEL_KNEE = 0.52f
    const val MINIMUM_SCALE = 0.37f
    const val MAXIMUM_TRAVEL = (1f - MINIMUM_SCALE) / SCALE_GAIN // ~0.9403 card heights
    const val FALL_LAG = 0.45f
    const val CROSS_AXIS_GAIN = 0.56f
    const val CROSS_AXIS_LIMIT = 0.90f

    // Interactive tracking spring: ω ≈ 44.7 rad/s, ζ ≈ 0.995 (stiffness = 2000, damping = 89)
    const val TRACKING_STIFFNESS = 2000f
    const val TRACKING_DAMPING = 89f

    // Cancelled dismissal return spring: ω = 22 rad/s, ζ = 0.90 (stiffness = 484, damping = 39.6)
    const val RETURN_STIFFNESS = 484f
    const val RETURN_DAMPING_RATIO = 0.90f

    // Committed dismissal landing spring: ω = 15 rad/s, ζ = 0.75 (stiffness = 225, damping = 22.5)
    const val LANDING_STIFFNESS = 225f
    const val LANDING_DAMPING_RATIO = 0.75f
    const val LANDING_QUICKENING = 0.30f
    const val MAX_LANDING_SPEED = 3.0f
    const val MAX_COMMIT_VELOCITY = 20f

    // Dismiss commit thresholds + 120ms velocity projection window
    const val PAN_DISMISS_THRESHOLD = 0.905f
    const val BACK_SWIPE_DISMISS_THRESHOLD = 0.79f
    const val RELEASE_PROJECTION_SEC = 0.12f

    fun pushSpringSpec(): SpringSpec<Float> = spring(
        dampingRatio = PUSH_DAMPING_RATIO,
        stiffness = PUSH_STIFFNESS,
        visibilityThreshold = 0.0005f,
    )

    fun popCloseSpringSpec(): SpringSpec<Float> = spring(
        dampingRatio = POP_CLOSE_DAMPING_RATIO,
        stiffness = POP_CLOSE_STIFFNESS,
        visibilityThreshold = 0.0005f,
    )

    fun returnSpringSpec(): SpringSpec<Float> = spring(
        dampingRatio = RETURN_DAMPING_RATIO,
        stiffness = RETURN_STIFFNESS,
        visibilityThreshold = 0.0005f,
    )

    fun landingSpringSpec(releaseSpeedWidthsPerSec: Float = 0f): SpringSpec<Float> {
        val clampedSpeed = releaseSpeedWidthsPerSec.coerceIn(0f, MAX_LANDING_SPEED)
        val quicker = 1f + LANDING_QUICKENING * clampedSpeed
        return spring(
            dampingRatio = LANDING_DAMPING_RATIO,
            stiffness = LANDING_STIFFNESS * quicker * quicker,
            visibilityThreshold = 0.0005f,
        )
    }

    fun carrySpringSpec(): SpringSpec<Float> = spring(
        dampingRatio = LANDING_DAMPING_RATIO,
        stiffness = LANDING_STIFFNESS,
        visibilityThreshold = 0.25f,
    )
}

internal enum class Ios26DismissGesture {
    Pan,
    BackSwipe,
}

@Immutable
internal data class Ios26ZoomFrame(
    val rect: Rect,
    val cornerDp: Float,
    val sourceOpacity: Float,
    val overshootOffset: Offset = Offset.Zero,
    val overshootScaleX: Float = 1f,
    val overshootScaleY: Float = 1f,
)

@Immutable
internal data class Ios26ZoomDeparture(
    val frame: Ios26ZoomFrame,
    val progress: Float,
    val toSource: Boolean,
    val velocityPxPerSec: Offset = Offset.Zero,
)

/**
 * Computes the centered floating Today Modal target rect (App Store Today style on phones & tablets).
 */
internal fun computeFloatingTodayModalRect(
    rootWidthPx: Float,
    rootHeightPx: Float,
    statusBarPx: Float,
    navBarPx: Float,
    density: Float,
): Rect {
    val safeW = rootWidthPx.coerceAtLeast(1f)
    val safeH = rootHeightPx.coerceAtLeast(1f)
    val hInsetPx = Ios26ZoomSpec.FLOATING_MODAL_H_INSET_DP * density
    val maxModalWPx = Ios26ZoomSpec.FLOATING_MODAL_MAX_WIDTH_DP * density
    val modalW = (safeW - hInsetPx * 2f).coerceIn(120f.coerceAtMost(safeW), maxModalWPx)
    val left = (safeW - modalW) * 0.5f
    val top = (statusBarPx + Ios26ZoomSpec.FLOATING_MODAL_TOP_EXTRA_DP * density)
        .coerceIn(0f, (safeH - 160f).coerceAtLeast(0f))
    val bottom = (safeH - navBarPx - Ios26ZoomSpec.FLOATING_MODAL_BOTTOM_EXTRA_DP * density)
        .coerceIn((top + 160f).coerceAtMost(safeH), safeH)
    return Rect(left = left, top = top, right = left + modalW, bottom = bottom)
}

/**
 * Estimates wrapped line count for mixed CJK/ASCII editorial prose without Android TextMeasurer
 * so Frame-0 adaptive Zoom modal bounds are deterministic and pure-JVM unit-testable.
 */
internal fun estimateWrappedEditorialLineCount(
    text: String,
    maxLineWidthDp: Float,
    fontSizeSp: Float,
): Int {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return 0
    val safeWidth = max(maxLineWidthDp, fontSizeSp * 3f)
    val safeFont = max(fontSizeSp, 8f)
    var totalLines = 0
    for (paragraph in trimmed.split('\n')) {
        val p = paragraph.trimEnd()
        if (p.isEmpty()) {
            totalLines += 1
            continue
        }
        var lineWidth = 0f
        var pLines = 1
        for (ch in p) {
            val chWidth = if (ch.code > 0x2E7F) safeFont * 1.02f else safeFont * 0.56f
            if (lineWidth + chWidth > safeWidth && lineWidth > 0f) {
                pLines += 1
                lineWidth = chWidth
            } else {
                lineWidth += chWidth
            }
        }
        totalLines += pLines
    }
    return max(1, totalLines)
}

/**
 * Computes a vertically centered floating Zoom modal [Rect] whose height strictly fits the
 * clicked annotation item's real information volume (short bookmarks/notes stay crisp & compact
 * with zero awkward blank void; long quotes or tall manga pages expand cleanly up to safe bounds).
 */
internal fun computeAdaptiveAnnotationItemModalRect(
    item: StatsAnnotationWallItem,
    rootWidthPx: Float,
    rootHeightPx: Float,
    statusBarPx: Float,
    navBarPx: Float,
    density: Float,
    mangaPageAspectRatio: Float? = null,
): Rect {
    val safeW = rootWidthPx.coerceAtLeast(1f)
    val safeH = rootHeightPx.coerceAtLeast(1f)
    val safeDensity = density.coerceAtLeast(0.5f)
    val hInsetPx = Ios26ZoomSpec.FLOATING_MODAL_H_INSET_DP * safeDensity
    val maxModalWPx = min(Ios26ZoomSpec.FLOATING_MODAL_MAX_WIDTH_DP, 440f) * safeDensity
    val modalW = (safeW - hInsetPx * 2f).coerceIn(120f.coerceAtMost(safeW), maxModalWPx)
    val modalWDp = modalW / safeDensity
    val left = (safeW - modalW) * 0.5f

    val safeTop = (statusBarPx + Ios26ZoomSpec.FLOATING_MODAL_TOP_EXTRA_DP * safeDensity)
        .coerceIn(0f, (safeH - 160f).coerceAtLeast(0f))
    val safeBottom = (safeH - navBarPx - Ios26ZoomSpec.FLOATING_MODAL_BOTTOM_EXTRA_DP * safeDensity)
        .coerceIn((safeTop + 160f).coerceAtMost(safeH), safeH)
    val availHPx = (safeBottom - safeTop).coerceAtLeast(160f)
    val maxHDp = availHPx / safeDensity

    val isMangaBookmark = item.isMangaBook && item.kind == StatsAnnotationItemKind.Bookmark
    val desiredHDp = if (isMangaBookmark) {
        val aspect = (mangaPageAspectRatio ?: 0.74f).coerceIn(0.60f, 1.45f)
        val footerDp = 116f
        val imageMaxDp = (maxHDp - footerDp - 10f).coerceAtLeast(180f)
        val imageDp = ((modalWDp - 20f).coerceAtLeast(120f) / aspect).coerceIn(210f, imageMaxDp)
        (imageDp + 10f + footerDp).coerceIn(min(320f, maxHDp), maxHDp)
    } else {
        // Tight content-hugging layout: full symmetric width (close button sits in bottom action row)
        val innerTextWidthDp = (modalWDp - 36f).coerceAtLeast(130f) // 18dp*2 horizontal pad
        val section1Dp = when (item.kind) {
            StatsAnnotationItemKind.Highlight -> {
                val lines = estimateWrappedEditorialLineCount(
                    text = item.excerptText.ifBlank { item.chapterTitle },
                    maxLineWidthDp = (innerTextWidthDp - 16f).coerceAtLeast(96f),
                    fontSizeSp = 14.5f,
                )
                lines * 21.5f
            }
            StatsAnnotationItemKind.Bookmark -> {
                val titleText = item.customTitle?.takeIf { it.isNotBlank() }
                    ?: item.chapterTitle.ifBlank { "第 ${item.chapterIndex + 1} 章" }
                val titleLines = estimateWrappedEditorialLineCount(
                    text = titleText,
                    maxLineWidthDp = innerTextWidthDp,
                    fontSizeSp = 14.5f,
                )
                val excerptDp = if (item.excerptText.isNotBlank()) {
                    val lines = estimateWrappedEditorialLineCount(
                        text = item.excerptText,
                        maxLineWidthDp = innerTextWidthDp,
                        fontSizeSp = 13f,
                    )
                    6f + lines * 19f
                } else {
                    0f
                }
                titleLines * 20.5f + excerptDp
            }
            StatsAnnotationItemKind.Note -> {
                val excerptDp = if (item.excerptText.isNotBlank()) {
                    val lines = estimateWrappedEditorialLineCount(
                        text = item.excerptText,
                        maxLineWidthDp = (innerTextWidthDp - 16f).coerceAtLeast(96f),
                        fontSizeSp = 12.5f,
                    )
                    lines * 18.5f + 9f
                } else {
                    0f
                }
                val noteLines = estimateWrappedEditorialLineCount(
                    text = item.noteText.orEmpty().ifBlank { item.excerptText },
                    maxLineWidthDp = (innerTextWidthDp - 24f).coerceAtLeast(96f),
                    fontSizeSp = 15f,
                )
                excerptDp + noteLines * 22f + 16f
            }
        }
        // topPad(16) + gap(12) + bookRow(35) + gap(14) + hairline(1) + gap(12) + actionBar(40) + bottomPad(16) = 146dp
        val rawDp = section1Dp + 146f
        rawDp.coerceIn(min(168f, maxHDp), maxHDp)
    }

    val clampedHPx = (desiredHDp * safeDensity).coerceIn(min(160f, availHPx), availHPx)
    val top = safeTop + (availHPx - clampedHPx) * 0.5f
    return Rect(left = left, top = top, right = left + modalW, bottom = top + clampedHPx)
}

/**
 * Computes the compact editorial hero header height inside the floating modal (~30.5% of modal height,
 * clamped to 208..248dp so low-resolution covers stay sharp and ~65% of the modal immediately shows notes).
 */
internal fun computeFloatingModalHeroHeightDp(modalHeightDp: Float): Float =
    (modalHeightDp * Ios26ZoomSpec.HERO_HEADER_HEIGHT_FRACTION)
        .coerceIn(Ios26ZoomSpec.HERO_HEADER_MIN_HEIGHT_DP, Ios26ZoomSpec.HERO_HEADER_MAX_HEIGHT_DP)

/**
 * Exact iOS `zoomVerticalProgress(t, pushing)`:
 * - Push: card widens slightly ahead of growing tall (`-0.05 * sin(pi * t)`).
 * - Pop: card shortens slightly ahead of narrowing (`+0.03 * sin(pi * t)`).
 */
internal fun ios26VerticalProgress(t: Float, pushing: Boolean): Float {
    val clamped = t.coerceIn(0f, 1f)
    val lead = if (pushing) Ios26ZoomSpec.PUSH_VERTICAL_LEAD else Ios26ZoomSpec.POP_VERTICAL_LEAD
    return (clamped + lead * sin(PI * clamped.toDouble()).toFloat()).coerceIn(0f, 1f)
}

/**
 * Exact iOS `UIScrollView` rubber-band curve: `f(x) = (1 - 1 / (|x| * tension / limit + 1)) * limit`.
 */
internal fun ios26RubberBand(
    offset: Float,
    limit: Float,
    tension: Float = 1f,
): Float {
    if (limit <= 0f || offset == 0f) return 0f
    val mag = abs(offset)
    val damped = (1f - 1f / (mag * tension / limit + 1f)) * limit
    return if (offset < 0f) -damped else damped
}

/**
 * Exact iOS 26 pan travel curve: 1:1 linear up to `travelKnee` (`0.52`), then rubber-banded toward
 * `maximumTravel` so a long downward drag parks cleanly instead of sliding off-screen.
 */
internal fun ios26DampedTravel(travel: Float): Float {
    val raw = travel.coerceIn(0f, Ios26ZoomSpec.MAXIMUM_TRAVEL * 4f)
    if (raw <= Ios26ZoomSpec.TRAVEL_KNEE) return raw
    return Ios26ZoomSpec.TRAVEL_KNEE + ios26RubberBand(
        offset = raw - Ios26ZoomSpec.TRAVEL_KNEE,
        limit = Ios26ZoomSpec.MAXIMUM_TRAVEL - Ios26ZoomSpec.TRAVEL_KNEE,
        tension = 1f,
    )
}

internal fun ios26PanScale(travel: Float): Float =
    (1f - Ios26ZoomSpec.SCALE_GAIN * ios26DampedTravel(travel))
        .coerceIn(Ios26ZoomSpec.MINIMUM_SCALE, 1f)

internal fun ios26BackSwipeScale(travel: Float): Float =
    max(Ios26ZoomSpec.MINIMUM_SCALE, 1f - Ios26ZoomSpec.SCALE_GAIN * max(0f, travel))
        .coerceIn(Ios26ZoomSpec.MINIMUM_SCALE, 1f)

/**
 * Exact cubic fall lag (`t - 0.45 * t^3`): imperceptible over the first third of screen height,
 * then gently cushions behind the finger near the bottom.
 */
internal fun ios26FallFraction(travel: Float): Float {
    val cap = (1.0 / sqrt(3.0 * Ios26ZoomSpec.FALL_LAG.toDouble())).toFloat()
    val t = max(0f, travel).coerceAtMost(cap)
    return t - Ios26ZoomSpec.FALL_LAG * t * t * t
}

internal fun ios26CrossAxisOffset(offsetPx: Float, cardWidthPx: Float): Float =
    ios26RubberBand(
        offset = offsetPx,
        limit = cardWidthPx * Ios26ZoomSpec.CROSS_AXIS_LIMIT,
        tension = Ios26ZoomSpec.CROSS_AXIS_GAIN,
    )

internal fun ios26CrossAxisSlope(offsetPx: Float, cardWidthPx: Float): Float {
    val limit = cardWidthPx * Ios26ZoomSpec.CROSS_AXIS_LIMIT
    if (limit <= 0f) return 0f
    val band = abs(offsetPx) * Ios26ZoomSpec.CROSS_AXIS_GAIN / limit + 1f
    return Ios26ZoomSpec.CROSS_AXIS_GAIN / (band * band)
}

/**
 * Exact `ZoomDismissPhysics.dismissedRect` + corner radius interpolation for an interactive downward pan.
 */
internal fun ios26PanDismissedFrame(
    restingRect: Rect,
    restingProgress: Float,
    travelPx: Float,
    horizontalOffsetPx: Float,
    anchor: Offset,
    sourceCornerDp: Float = Ios26ZoomSpec.BENTO_CARD_CORNER_DP,
    modalCornerDp: Float = Ios26ZoomSpec.FLOATING_MODAL_CORNER_DP,
): Pair<Ios26ZoomFrame, Float> {
    val h = restingRect.height.coerceAtLeast(1f)
    val travel = (travelPx / h).coerceAtLeast(0f)
    val fallY = ios26FallFraction(travel) * h
    val fallen = restingRect.translate(0f, fallY)
    val scale = ios26PanScale(travel)
    val pivotX = anchor.x
    val pivotY = anchor.y + fallY
    val scaled = Rect(
        left = pivotX + (fallen.left - pivotX) * scale,
        top = pivotY + (fallen.top - pivotY) * scale,
        right = pivotX + (fallen.right - pivotX) * scale,
        bottom = pivotY + (fallen.bottom - pivotY) * scale,
    )
    val lift = restingRect.bottom - scaled.bottom
    val grounded = if (lift > 0f) scaled.translate(0f, lift) else scaled
    val finalRect = grounded.translate(horizontalOffsetPx, 0f)
    val progress = (restingProgress * scale).coerceIn(0f, 1f)
    val cornerDp = lerp(sourceCornerDp, modalCornerDp, progress) * scale
    return Ios26ZoomFrame(
        rect = finalRect,
        cornerDp = cornerDp.coerceAtLeast(sourceCornerDp * 0.75f),
        sourceOpacity = 0f,
    ) to progress
}

/**
 * Exact `ZoomInteraction` frame for an interactive horizontal back-swipe anywhere on the modal.
 */
internal fun ios26BackSwipeDismissedFrame(
    restingRect: Rect,
    restingProgress: Float,
    travelPx: Float,
    horizontalTrackedPx: Float,
    verticalDeltaPx: Float,
    anchor: Offset,
    sourceCornerDp: Float = Ios26ZoomSpec.BENTO_CARD_CORNER_DP,
    modalCornerDp: Float = Ios26ZoomSpec.FLOATING_MODAL_CORNER_DP,
): Pair<Ios26ZoomFrame, Float> {
    val w = restingRect.width.coerceAtLeast(1f)
    val travel = (travelPx / w).coerceAtLeast(0f)
    val scale = ios26BackSwipeScale(travel)
    val scaled = Rect(
        left = anchor.x + (restingRect.left - anchor.x) * scale,
        top = anchor.y + (restingRect.top - anchor.y) * scale,
        right = anchor.x + (restingRect.right - anchor.x) * scale,
        bottom = anchor.y + (restingRect.bottom - anchor.y) * scale,
    )
    val crossY = ios26CrossAxisOffset(verticalDeltaPx, w)
    val finalRect = scaled.translate(horizontalTrackedPx, crossY)
    val progress = (restingProgress * scale).coerceIn(0f, 1f)
    val cornerDp = lerp(sourceCornerDp, modalCornerDp, progress) * scale
    return Ios26ZoomFrame(
        rect = finalRect,
        cornerDp = cornerDp.coerceAtLeast(sourceCornerDp * 0.75f),
        sourceOpacity = 0f,
    ) to progress
}

internal fun ios26ShouldCommitPan(
    travelPx: Float,
    velocityYPxPerSec: Float,
    cardHeightPx: Float,
): Boolean {
    val h = cardHeightPx.coerceAtLeast(1f)
    val projectedTravel = (travelPx + velocityYPxPerSec * Ios26ZoomSpec.RELEASE_PROJECTION_SEC) / h
    return ios26PanScale(projectedTravel) < Ios26ZoomSpec.PAN_DISMISS_THRESHOLD
}

internal fun ios26ShouldCommitBackSwipe(
    travelPx: Float,
    velocityXPxPerSec: Float,
    cardWidthPx: Float,
): Boolean {
    val w = cardWidthPx.coerceAtLeast(1f)
    val projectedTravel = (travelPx + velocityXPxPerSec * Ios26ZoomSpec.RELEASE_PROJECTION_SEC) / w
    return ios26BackSwipeScale(projectedTravel) < Ios26ZoomSpec.BACK_SWIPE_DISMISS_THRESHOLD
}

internal fun ios26CommitVelocity(rate: Float, remainingScale: Float): Float {
    if (remainingScale <= 0.001f || rate <= 0f) return 0f
    return min(Ios26ZoomSpec.MAX_COMMIT_VELOCITY, rate / remainingScale)
}

/**
 * Exact `zoomFlightFrame`: non-interactive open or programmatic pop along the iOS flight line.
 */
internal fun ios26FlightFrame(
    t: Float,
    sourceRect: Rect,
    targetRect: Rect,
    pushing: Boolean,
    sourceCornerDp: Float = Ios26ZoomSpec.BENTO_CARD_CORNER_DP,
    modalCornerDp: Float = Ios26ZoomSpec.FLOATING_MODAL_CORNER_DP,
    verticalLead: Boolean = true,
): Ios26ZoomFrame {
    val clamped = t.coerceIn(0f, 1f)
    val ty = if (verticalLead) ios26VerticalProgress(clamped, pushing = pushing) else clamped
    val rect = Rect(
        left = lerp(sourceRect.left, targetRect.left, clamped),
        top = lerp(sourceRect.top, targetRect.top, ty),
        right = lerp(sourceRect.right, targetRect.right, clamped),
        bottom = lerp(sourceRect.bottom, targetRect.bottom, ty),
    )
    val cornerDp = lerp(sourceCornerDp, modalCornerDp, clamped)
    val sourceOpacity = if (pushing) {
        (1f - clamped / Ios26ZoomSpec.CROSS_FADE_PUSH_WINDOW).coerceIn(0f, 1f)
    } else {
        ((Ios26ZoomSpec.CROSS_FADE_POP_START - clamped) / Ios26ZoomSpec.CROSS_FADE_PUSH_WINDOW).coerceIn(0f, 1f)
    }
    var overshootOffset = Offset.Zero
    var overshootScaleX = 1f
    var overshootScaleY = 1f
    if (!pushing && t < 0f && sourceRect.width > 1f && sourceRect.height > 1f) {
        // Exact C1-continuous linear extrapolation of `Rect.lerp(sourceRect, targetRect, t)` past t=0:
        // carries the card's real flight-vector momentum (position + size) smoothly past the slot and
        // springs back into rest, while keeping layout bounds locked at `sourceRect` (0 text reflow).
        val safeT = t.coerceAtLeast(-0.08f)
        val extLeft = lerp(sourceRect.left, targetRect.left, safeT)
        val extTop = lerp(sourceRect.top, targetRect.top, safeT)
        val extRight = lerp(sourceRect.right, targetRect.right, safeT)
        val extBottom = lerp(sourceRect.bottom, targetRect.bottom, safeT)
        overshootOffset = Offset(
            x = (extLeft + extRight) * 0.5f - sourceRect.center.x,
            y = (extTop + extBottom) * 0.5f - sourceRect.center.y,
        )
        overshootScaleX = ((extRight - extLeft) / sourceRect.width).coerceIn(0.86f, 1.08f)
        overshootScaleY = ((extBottom - extTop) / sourceRect.height).coerceIn(0.86f, 1.08f)
    }
    return Ios26ZoomFrame(
        rect = rect,
        cornerDp = cornerDp,
        sourceOpacity = sourceOpacity,
        overshootOffset = overshootOffset,
        overshootScaleX = overshootScaleX,
        overshootScaleY = overshootScaleY,
    )
}

/**
 * Exact `zoomDepartureFrame` + `_carryValue` momentum arc from an interactive drag release:
 * - `u = 0f` is the exact held frame at release; `u = 1f` is the destination (`sourceRect` or `targetRect`).
 * - When `toSource == true` and the underdamped `landingSpring` (`ζ = 0.75`) naturally overshoots past
 *   `u = 1f` (~3%), the card settles gracefully into the slot and scales corners proportionally.
 */
internal fun ios26DepartureFrame(
    u: Float,
    from: Ios26ZoomFrame,
    toRect: Rect,
    toCornerDp: Float,
    toSource: Boolean,
    carryOffset: Offset = Offset.Zero,
): Ios26ZoomFrame {
    val safeU = if (toSource) u.coerceIn(0f, 1.12f) else u.coerceIn(0f, 1f)
    val rect = Rect(
        left = lerp(from.rect.left, toRect.left, safeU) + carryOffset.x,
        top = lerp(from.rect.top, toRect.top, safeU) + carryOffset.y,
        right = lerp(from.rect.right, toRect.right, safeU) + carryOffset.x,
        bottom = lerp(from.rect.bottom, toRect.bottom, safeU) + carryOffset.y,
    )
    val cornerDp = if (safeU <= 1f) {
        lerp(from.cornerDp, toCornerDp, safeU)
    } else {
        (toCornerDp * (rect.width / toRect.width.coerceAtLeast(1f))).coerceAtLeast(2f)
    }
    val sourceOpacity = if (toSource) {
        (safeU / Ios26ZoomSpec.CROSS_FADE_LANDING_WINDOW).coerceIn(0f, 1f)
    } else {
        0f
    }
    return Ios26ZoomFrame(
        rect = rect,
        cornerDp = cornerDp,
        sourceOpacity = sourceOpacity,
    )
}

@Immutable
internal data class ScrapbookZoomCrossFadeAlphas(
    val sourceAlpha: Float,
    val detailAlpha: Float,
)

internal fun zoomSmoothstep01(edge0: Float, edge1: Float, x: Float): Float {
    if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
    val u = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}

/**
 * Computes strictly overlap-guaranteed source-card <-> expanded-detail cross-fade alphas across
 * open flight (`pushing = true`), programmatic close (`pushing = false`), and interactive
 * landing (`interactiveLandingU != null`), guaranteeing:
 * - `t = 0`: `sourceAlpha == 1f, detailAlpha == 0f` (0-pixel-diff Frame-0 & close handoff);
 * - `t = 1`: `sourceAlpha == 0f, detailAlpha == 1f`;
 * - Everywhere on `[0, 1]`: `sourceAlpha + detailAlpha >= 1f` (zero blank white dip).
 */
internal fun computeScrapbookZoomCrossFadeAlphas(
    progress: Float,
    pushing: Boolean,
    interactiveHoldOrReturn: Boolean = false,
    interactiveLandingU: Float? = null,
): ScrapbookZoomCrossFadeAlphas {
    if (interactiveHoldOrReturn) {
        return ScrapbookZoomCrossFadeAlphas(sourceAlpha = 0f, detailAlpha = 1f)
    }
    if (interactiveLandingU != null) {
        val u = interactiveLandingU.coerceIn(0f, 1f)
        return ScrapbookZoomCrossFadeAlphas(
            sourceAlpha = zoomSmoothstep01(0.10f, 0.50f, u),
            detailAlpha = 1f - zoomSmoothstep01(0.12f, 0.52f, u),
        )
    }
    val t = progress.coerceIn(0f, 1f)
    return if (pushing) {
        ScrapbookZoomCrossFadeAlphas(
            sourceAlpha = 1f - zoomSmoothstep01(0.06f, 0.38f, t),
            detailAlpha = zoomSmoothstep01(0.04f, 0.36f, t),
        )
    } else {
        ScrapbookZoomCrossFadeAlphas(
            sourceAlpha = 1f - zoomSmoothstep01(0.14f, 0.48f, t),
            detailAlpha = zoomSmoothstep01(0.12f, 0.46f, t),
        )
    }
}

/**
 * Exact `ZoomTransitionLayer._shadowFade`: fades the floating card's elevated shadow cleanly over
 * the final 10% of landing travel so handing off to the resting Bento card has zero shadow pop.
 */
internal fun ios26ShadowFade(
    currentWidthPx: Float,
    sourceWidthPx: Float,
    targetWidthPx: Float,
): Float {
    val span = targetWidthPx - sourceWidthPx
    if (span <= 1f) return 1f
    val along = ((currentWidthPx - sourceWidthPx) / span).coerceIn(0f, 1f)
    return (along / Ios26ZoomSpec.SHADOW_FADE_WINDOW).coerceIn(0f, 1f)
}

/**
 * Lightweight 1D critically-damped tracking spring integrator (exact Euler-substepped chase matching
 * `swift_transitions`'s `_Chase` with `stiffness = 2000, damping = 89`), so horizontal follow chases
 * a moving finger smoothly without restarting its clock on every pointer update.
 */
internal class Ios26SpringChase(
    initialValue: Float = 0f,
    private val stiffness: Float = Ios26ZoomSpec.TRACKING_STIFFNESS,
    private val damping: Float = Ios26ZoomSpec.TRACKING_DAMPING,
) {
    var value: Float = initialValue
        private set
    var velocity: Float = 0f
        private set
    var target: Float = initialValue

    fun snapTo(v: Float) {
        value = v
        target = v
        velocity = 0f
    }

    fun step(dtSec: Float) {
        val clampedDt = dtSec.coerceIn(0f, 0.05f)
        if (clampedDt <= 0f) return
        // Sub-step at <= 4ms for unconditional numerical stability at ω ≈ 45 rad/s
        val steps = max(1, (clampedDt / 0.004f).toInt() + 1)
        val h = clampedDt / steps.toFloat()
        repeat(steps) {
            val acc = -stiffness * (value - target) - damping * velocity
            velocity += acc * h
            value += velocity * h
        }
    }
}
