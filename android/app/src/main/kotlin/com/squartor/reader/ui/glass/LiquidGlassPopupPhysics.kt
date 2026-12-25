package com.squartor.reader.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Opening choreography mode for Liquid Glass menus & morphing panels.
 *
 * - [Grow]: Dual-lobe iOS 26/27 Liquid Glass menu morph ported from `NEORUAA/Glasmio`
 *   (`LiquidMenuMorphMotion.kt`, Apache-2.0 — https://github.com/NEORUAA/Glasmio).
 *   Uses 21 independent closed-form spring channels (`GeometrySpeed = 0.7f`) uniting the
 *   shrinking/returning source capsule (`sourceLobe`) and the ejecting elliptical menu droplet
 *   (`bounds`) via QuartzCore's opposing-gradient smooth-min, launch/absorption kicks,
 *   over-rounded corner correction, dynamic refraction lens pulse, and optical portal zoom/blur.
 * - [Stretch]: Trigger pill stays in place and swells a menu/panel out of its facing edge on a
 *   peaked `smooth-min` liquid glass neck (`bilalgursen/liquid-glass`, MIT —
 *   https://github.com/bilalgursen/liquid-glass) that thins, snaps with subtle recoil, and
 *   staggers items in; closing rewinds the exact recorded opening frames in reverse at 2.36× speed.
 * - [DetachedPop]: Separate attached iOS 27 Liquid Glass pop-out (`morphFromAnchor = false` in
 *   UIKitCore `_UIContextMenuLiquidMorphPresentationAnimation` / `AnimationKit`). Source trigger
 *   pill/button stays intact in place while the floating glass panel + interior content scale
 *   uniformly (`0.20 <-> 1.0`) and fade continuously from the anchor-facing edge pivot on a single
 *   unit-mass spring (`damping = 0.80, response = 0.30s` for menus; `0.82 / 0.33s` open &
 *   `0.92 / 0.32s` close for large Reader sheets).
 */
enum class LiquidGlassPopupOpening {
    Grow,
    Stretch,
    DetachedPop,
}

/**
 * Native iOS 27 `morphFromAnchor = false` separate attached pop-out spring parameters
 * (`AnimationKit MorphAnimationSettings`: unit-mass spring `omega = 2π / response`).
 */
internal object DetachedPopMotionSpec {
    private val TWO_PI = (2.0 * PI).toFloat()
    val MENU_OPEN = PopupSpringParams(omega = TWO_PI / 0.30f, zeta = 0.80f)
    val MENU_CLOSE = PopupSpringParams(omega = TWO_PI / 0.28f, zeta = 0.90f)
    val SHEET_OPEN = PopupSpringParams(omega = TWO_PI / 0.33f, zeta = 0.82f)
    val SHEET_CLOSE = PopupSpringParams(omega = TWO_PI / 0.32f, zeta = 0.92f)
    const val MIN_SCALE = 0.20f
}

internal class PopupSpring(
    var x: Float = 0f,
    var v: Float = 0f,
) {
    fun snapTo(value: Float) {
        x = value
        v = 0f
    }
}

internal data class PopupSpringParams(
    val omega: Float,
    val zeta: Float,
)

/**
 * Closed-form analytical damped harmonic oscillator (`bilalgursen/liquid-glass` MIT `stepSpring`).
 * Unconditionally stable across 60Hz / 90Hz / 120Hz / 144Hz refresh rates.
 * Returns `true` while still in motion, `false` once settled at [target].
 */
internal fun stepPopupSpring(
    s: PopupSpring,
    target: Float,
    params: PopupSpringParams,
    dt: Float,
): Boolean {
    val omega = params.omega.coerceAtLeast(0.1f)
    val zeta = params.zeta.coerceAtLeast(0.05f)
    val d = s.x - target
    if (zeta > 0.9995f) {
        val b = s.v + omega * d
        val e = exp(-omega * dt)
        s.x = target + (d + b * dt) * e
        s.v = (s.v - omega * b * dt) * e
    } else {
        val wd = omega * sqrt(1f - zeta * zeta)
        val b = (s.v + zeta * omega * d) / wd
        val e = exp(-zeta * omega * dt)
        val angle = wd * dt
        val c = cos(angle)
        val sn = sin(angle)
        val x = (d * c + b * sn) * e
        s.x = target + x
        s.v = e * wd * (b * c - d * sn) - zeta * omega * x
    }
    val scale = max(1f, abs(target))
    val settled = abs(s.x - target) < 5e-4f * scale && abs(s.v) < 0.005f * scale
    if (settled) {
        s.x = target
        s.v = 0f
    }
    return !settled
}

internal fun popupSmoothStep(edge0: Float, edge1: Float, value: Float): Float {
    val denom = (edge1 - edge0).let { if (abs(it) < 1e-5f) 1e-5f else it }
    val t = ((value - edge0) / denom).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Exact `bilalgursen/liquid-glass` `GOOEY` constants (MIT) for `Stretch` liquid-neck popups,
 * preserving neck softness, peaked thinning, snap recoil, and frame-recorded rewind playback.
 */
internal object StretchGooeyMotionSpec {
    const val WEIGHT = 6f
    const val OPEN_SPEED = 11f
    const val OPEN_DAMPING = 1f
    const val CLOSE_SPEED = 26f
    const val DETACH_AT = 0.10f
    const val SNAP_SPEED = 5.6f

    val ATTACH = PopupSpringParams(omega = 28f, zeta = 1f)
    val LET_GO = PopupSpringParams(omega = 16f, zeta = 1f)

    const val NECK_SOFTNESS_DP = 48f
    const val SMALL_NECK_SOFTNESS_DP = 14f
    const val NECK_PULL_DP = 14f
    const val TRIGGER_SAG_DP = 6f
    const val NEAR_EDGE_T = 0.30f

    const val KICK = 10f
    const val RECOIL_SPEED = 18f
    const val RECOIL_DAMPING = 1f

    const val SMALL_NECK = 0.6f
    const val SMALL_NECK_WIDE = 1.2f

    const val ITEMS_AT = 0.44f
    const val ITEMS_GAP_SEC = 0.022f
    const val ITEMS_FADE_SEC = 0.14f
    const val LIST_OUT_SEC = 0.11f

    // Crisp Delivery-style liquid-neck tempo (~380-460ms visual open, ~230-290ms rewind close)
    const val MOBILE_OPEN_TIME_SCALE = 1.38f
    const val MOBILE_CLOSE_TIME_SCALE = 1.00f
    const val REWIND_PLAYBACK_RATIO = 1.65f
}

private data class StretchRecordedFrame(
    val t: Float,
    val open: Float,
    val bridge: Float,
    val rc: Float,
    val reveal: Float,
    val snapped: Boolean,
)

/**
 * Immutable per-frame geometric & optical output produced by [LiquidGlassPopupDriver].
 * Coordinates are strictly in overlay-local pixels.
 */
internal data class LiquidPopupFrameSnapshot(
    val opening: LiquidGlassPopupOpening,
    val panelRect: Rect,
    val panelRadiusPx: Float,
    val hasAnchorBody: Boolean,
    val anchorBodyRect: Rect,
    val anchorBodyRadiusPx: Float,
    val anchorSwayY: Float,
    val anchorSwaySx: Float,
    val anchorSwaySy: Float,
    val neckBlendPx: Float,
    val neckCenterX: Float,
    val neckWidthPx: Float,
    val joined: Boolean,
    val outFactor: Float,
    val openProgress: Float,
    val contentAlpha: Float,
    val contentBlurDp: Float,
    val contentZoom: Float,
    val contentShiftX: Float,
    val contentShiftY: Float,
    val contentOriginX: Float,
    val contentOriginY: Float,
    val openGlow: Float,
    val anchorLabelAlpha: Float,
    val anchorLabelBlurDp: Float,
    val stretchRevealSec: Float,
    val stretchListOut: Float,
    val opensUpward: Boolean = false,
    val panelRadiusXPx: Float = panelRadiusPx,
    val panelRadiusYPx: Float = panelRadiusPx,
    val anchorRadiusXPx: Float = anchorBodyRadiusPx,
    val anchorRadiusYPx: Float = anchorBodyRadiusPx,
    val anchorLabelZoom: Float = 1f,
    val morphLensHeightPx: Float = 0f,
    val morphLensAmountPx: Float = 0f,
    val useOpposingGradientUnion: Boolean = false,
    val contentUsesLiveBoundsScale: Boolean = false,
) {
    /**
     * Per-item stagger reveal `(alpha, translationYDp)` for `Stretch` list items.
     * Flows outward along the stretching direction (top-down when opening below, bottom-up when opening above).
     */
    fun stretchItemReveal(index: Int, totalCount: Int = 0): Pair<Float, Float> {
        if (opening != LiquidGlassPopupOpening.Stretch) return 1f to 0f
        val orderIdx = if (opensUpward && totalCount > 1) {
            (totalCount - 1 - index).coerceAtLeast(0)
        } else {
            index.coerceAtLeast(0)
        }
        val fade = max(StretchGooeyMotionSpec.ITEMS_FADE_SEC, 0.01f)
        val itemIn = ((stretchRevealSec - orderIdx * StretchGooeyMotionSpec.ITEMS_GAP_SEC) / fade).coerceIn(0f, 1f)
        val alpha = (itemIn * stretchListOut).coerceIn(0f, 1f)
        val dirSign = if (opensUpward) 1f else -1f
        val dyDp = (1f - itemIn) * 6f * dirSign
        return alpha to dyDp
    }
}

/**
 * Frame-driven physics controller for both [LiquidGlassPopupOpening.Grow] (Glasmio V2 dual-lobe
 * iOS 26/27 liquid menu morph) and [LiquidGlassPopupOpening.Stretch] (peaked liquid-neck select).
 *
 * Driven by a `withFrameNanos` loop while [isMoving] is `true`; zero allocations/CPU at rest.
 */
@Stable
internal class LiquidGlassPopupDriver(
    val opening: LiquidGlassPopupOpening,
    initiallyOpen: Boolean = false,
    private val largeSheetMode: Boolean = false,
    private val useNativeGlasmioOptics: Boolean = true,
) {
    private val openSpring = PopupSpring(if (initiallyOpen) 1f else 0f, 0f)
    // Grow mode: faithful Glasmio V2 21-channel dual-lobe liquid morph engine
    private val glasmioMotion = GlasmioLiquidMenuMorphMotion()
    private var glasmioInitialOpen: Boolean = initiallyOpen
    private var glasmioRetargetedForGoal: Boolean = initiallyOpen
    private var glasmioCloseAnchorHandoffApplied: Boolean = false
    // Stretch mode liquid-neck springs + recorded rewind buffer
    private val bridgeSpring = PopupSpring(0f, 0f)
    private val recoilSpring = PopupSpring(0f, 0f)
    private val rec = ArrayList<StretchRecordedFrame>(160)
    private var recT: Float = 0f
    private var rewindT: Float? = null
    private var pushed: Boolean = initiallyOpen
    private var snapped: Boolean = initiallyOpen
    private var joined: Boolean = false
    private var wasJoined: Boolean = false

    private var listOut: Float = if (initiallyOpen) 1f else 0f
    private var stretchRevealSec: Float = if (initiallyOpen) 99f else 0f
    private var lastGoal: Boolean = initiallyOpen
    private var landedClosed: Boolean = !initiallyOpen

    /** Monotonic tick bumped once per active physics frame so draw/layout scopes observe changes without recomposition. */
    val frameTickState = mutableIntStateOf(0)

    var isMoving by mutableStateOf(false)
        private set

    var isSettledClosed by mutableStateOf(!initiallyOpen)
        private set

    /** Normalized 0..1 open metric (used for orb visibility, scrim, and L2 submenu coordination). */
    val openProgress: Float
        get() = when (opening) {
            LiquidGlassPopupOpening.Grow -> if (glasmioMotion.initialized) {
                glasmioMotion.frame.contentProgress.coerceIn(0f, 1f)
            } else {
                openSpring.x.coerceIn(0f, 1f)
            }
            LiquidGlassPopupOpening.Stretch -> openSpring.x.coerceIn(0f, 1f)
            LiquidGlassPopupOpening.DetachedPop -> openSpring.x.coerceIn(0f, 1f)
        }

    /** Smooth glass-shell opacity for [LiquidGlassPopupOpening.DetachedPop] (`0.02..0.42` smoothstep). */
    val detachedSurfaceAlpha: Float
        get() = if (isSettledClosed && !lastGoal) {
            0f
        } else {
            popupSmoothStep(0.02f, 0.42f, openSpring.x)
        }

    /** Peak collapse metric across all active shape springs (`0f` = completely back at anchor). */
    val collapseMetric: Float
        get() = when (opening) {
            LiquidGlassPopupOpening.Grow -> openProgress
            LiquidGlassPopupOpening.Stretch -> maxOf(
                openSpring.x.coerceIn(0f, 1f),
                bridgeSpring.x.coerceIn(0f, 1f) * 0.25f,
            )
            LiquidGlassPopupOpening.DetachedPop -> openSpring.x.coerceIn(0f, 1f)
        }

    fun requestGoal(
        goalOpen: Boolean,
        instant: Boolean = false,
        closeAnchorRect: Rect? = null,
    ) {
        if (instant) {
            snapState(goalOpen)
            return
        }
        val goalChanged = goalOpen != lastGoal
        val needsStart = (goalOpen && landedClosed) || (!goalOpen && !landedClosed && !isMoving)
        if (goalChanged || needsStart) {
            lastGoal = goalOpen
            if (opening == LiquidGlassPopupOpening.Grow) {
                if (goalOpen) {
                    glasmioCloseAnchorHandoffApplied = false
                }
                if (!glasmioMotion.initialized) {
                    glasmioRetargetedForGoal = false
                } else if (goalChanged || !glasmioRetargetedForGoal || glasmioMotion.isExpandedGoal != goalOpen) {
                    if (!goalOpen && !glasmioCloseAnchorHandoffApplied) {
                        val handoff = closeAnchorRect?.takeIf { !it.isEmpty }
                        if (handoff != null && handoff != glasmioMotion.sourceBounds) {
                            glasmioMotion.retargetCloseSource(handoff)
                        }
                        glasmioCloseAnchorHandoffApplied = true
                    }
                    glasmioMotion.retarget(goalOpen)
                    glasmioRetargetedForGoal = true
                }
            }
            if (goalOpen) {
                landedClosed = false
                isSettledClosed = false
            }
            if (!isMoving) {
                isMoving = true
            }
            frameTickState.intValue++
        }
    }

    fun snapState(goalOpen: Boolean) {
        lastGoal = goalOpen
        val v = if (goalOpen) 1f else 0f
        openSpring.snapTo(v)
        if (opening == LiquidGlassPopupOpening.Grow) {
            glasmioInitialOpen = goalOpen
            if (glasmioMotion.initialized) {
                glasmioMotion.snapTo(goalOpen)
                glasmioRetargetedForGoal = true
            } else {
                glasmioRetargetedForGoal = false
            }
        }
        bridgeSpring.snapTo(0f)
        recoilSpring.snapTo(0f)
        rec.clear()
        recT = 0f
        rewindT = null
        pushed = goalOpen
        snapped = goalOpen
        joined = false
        wasJoined = false
        listOut = v
        stretchRevealSec = if (goalOpen) 99f else 0f
        landedClosed = !goalOpen
        isSettledClosed = !goalOpen
        isMoving = false
        frameTickState.intValue++
    }

    /**
     * Synchronously shifts the closing coordinate frame inside Layout on Frame N when an anchor's
     * parent container scrolls, avoiding 1-frame draw lag without mutating Compose snapshot state.
     */
    fun syncClosingAnchorInLayout(
        anchorRect: Rect?,
        closeAnchorRect: Rect? = null,
    ) {
        if (opening != LiquidGlassPopupOpening.Grow || lastGoal || isSettledClosed) return
        if (!glasmioMotion.initialized) return
        val handoff = closeAnchorRect?.takeIf { !it.isEmpty }
        if (handoff != null && !glasmioCloseAnchorHandoffApplied) {
            if (handoff != glasmioMotion.sourceBounds) {
                glasmioMotion.retargetCloseSource(handoff)
            }
            glasmioCloseAnchorHandoffApplied = true
            return
        }
        val effectiveAnchor = handoff ?: anchorRect
        if (effectiveAnchor == null || effectiveAnchor.isEmpty) return
        glasmioMotion.updateSource(effectiveAnchor, through = effectiveAnchor, allowScrollSnap = false)
    }

    /**
     * Advance physics by [rawDtSec] seconds. Returns `true` if another frame is needed.
     */
    fun step(
        rawDtSec: Float,
        goalOpen: Boolean,
        instant: Boolean,
        itemCount: Int,
        anchorRect: Rect?,
        targetRect: Rect?,
        density: Float,
        panelRadiusPx: Float = 24f * density,
        closeAnchorRect: Rect? = null,
    ): Boolean {
        if (instant) {
            snapState(goalOpen)
            return false
        }
        val dt = rawDtSec.coerceIn(0.001f, 0.05f)
        lastGoal = goalOpen
        if (goalOpen) {
            landedClosed = false
            isSettledClosed = false
            glasmioCloseAnchorHandoffApplied = false
        }
        val stillMoving = when (opening) {
            LiquidGlassPopupOpening.Grow -> stepGrow(
                dt = dt,
                goalOpen = goalOpen,
                anchorRect = anchorRect,
                closeAnchorRect = closeAnchorRect,
                targetRect = targetRect,
                panelRadiusPx = panelRadiusPx,
                density = density,
            )
            LiquidGlassPopupOpening.Stretch -> stepStretch(dt, goalOpen, itemCount, anchorRect, targetRect, density)
            LiquidGlassPopupOpening.DetachedPop -> stepDetachedPop(dt, goalOpen)
        }
        isMoving = stillMoving
        frameTickState.intValue++
        return stillMoving
    }

    private fun stepGrow(
        dt: Float,
        goalOpen: Boolean,
        anchorRect: Rect?,
        closeAnchorRect: Rect?,
        targetRect: Rect?,
        panelRadiusPx: Float,
        density: Float,
    ): Boolean {
        val effectiveAnchor = if (!goalOpen) {
            closeAnchorRect?.takeIf { !it.isEmpty } ?: anchorRect
        } else {
            anchorRect
        }
        if (effectiveAnchor == null || targetRect == null || effectiveAnchor.isEmpty || targetRect.isEmpty) {
            if (!goalOpen && !glasmioMotion.initialized) {
                openSpring.snapTo(0f)
                landedClosed = true
                isSettledClosed = true
                return false
            }
            return true
        }
        val d = density.coerceAtLeast(1f)
        val opensAbove = targetRect.center.y < effectiveAnchor.center.y
        if (!glasmioMotion.initialized) {
            glasmioMotion.initialize(
                source = effectiveAnchor,
                target = targetRect,
                targetRadius = panelRadiusPx,
                density = d,
                through = effectiveAnchor,
                largeSheetMode = largeSheetMode,
            )
            glasmioMotion.setOpeningDirection(opensAbove)
            if (glasmioInitialOpen) {
                glasmioMotion.snapTo(true)
            }
            glasmioRetargetedForGoal = false
        } else {
            glasmioMotion.setOpeningDirection(opensAbove)
            if (goalOpen) {
                if (glasmioMotion.isExpandedSettled) {
                    glasmioMotion.snapExpandedTarget(targetRect, panelRadiusPx)
                } else {
                    glasmioMotion.updateTarget(targetRect, panelRadiusPx)
                }
            } else {
                val handoff = closeAnchorRect?.takeIf { !it.isEmpty }
                if (handoff != null && !glasmioCloseAnchorHandoffApplied) {
                    if (handoff != glasmioMotion.sourceBounds) {
                        glasmioMotion.retargetCloseSource(handoff)
                    }
                    glasmioCloseAnchorHandoffApplied = true
                } else if (glasmioMotion.updateSource(effectiveAnchor, through = effectiveAnchor, allowScrollSnap = true)) {
                    openSpring.snapTo(0f)
                    landedClosed = true
                    isSettledClosed = true
                    return false
                }
            }
        }
        if (!glasmioRetargetedForGoal || glasmioMotion.isExpandedGoal != goalOpen) {
            glasmioMotion.retarget(goalOpen)
            glasmioRetargetedForGoal = true
        }
        val settled = glasmioMotion.advanceBy(dt)
        openSpring.x = glasmioMotion.frame.contentProgress
        openSpring.v = 0f
        if (!goalOpen && settled) {
            openSpring.snapTo(0f)
            landedClosed = true
            isSettledClosed = true
            return false
        }
        return !settled
    }

    private fun stepDetachedPop(
        dt: Float,
        goalOpen: Boolean,
    ): Boolean {
        val params = if (largeSheetMode) {
            if (goalOpen) DetachedPopMotionSpec.SHEET_OPEN else DetachedPopMotionSpec.SHEET_CLOSE
        } else {
            if (goalOpen) DetachedPopMotionSpec.MENU_OPEN else DetachedPopMotionSpec.MENU_CLOSE
        }
        val target = if (goalOpen) 1f else 0f
        val moving = stepPopupSpring(openSpring, target, params, dt)
        if (!goalOpen && (!moving || (openSpring.x <= 0.008f && abs(openSpring.v) < 0.08f))) {
            openSpring.snapTo(0f)
            landedClosed = true
            isSettledClosed = true
            return false
        }
        return moving
    }

    private fun stepStretch(
        rawDt: Float,
        goalOpen: Boolean,
        itemCount: Int,
        anchorRect: Rect?,
        targetRect: Rect?,
        density: Float,
    ): Boolean {
        val dt = rawDt * if (goalOpen) StretchGooeyMotionSpec.MOBILE_OPEN_TIME_SCALE else StretchGooeyMotionSpec.MOBILE_CLOSE_TIME_SCALE
        val count = itemCount.coerceAtLeast(1)
        val shownSpan = count * StretchGooeyMotionSpec.ITEMS_GAP_SEC + StretchGooeyMotionSpec.ITEMS_FADE_SEC

        if (goalOpen && openSpring.x == 0f && !pushed) {
            rec.clear()
            recT = 0f
        }

        // Start frame-recorded rewind when closing an open/partially-open Stretch popup.
        // Trim the flat asymptotic tail (>=0.975) so close launches crisply without hovering.
        if (!goalOpen && rewindT == null && rec.size > 1 && openSpring.x > 0.004f) {
            var i = rec.lastIndex
            while (i > 0 && rec[i].open >= 0.975f && rec[i].bridge <= 0.02f) {
                i--
            }
            rewindT = rec[min(i + 1, rec.lastIndex)].t
        }

        // Interruptible mid-close reopen: resume smoothly from the exact rewound frame
        if (goalOpen && rewindT != null) {
            val at = rewindT!!
            while (rec.isNotEmpty() && rec.last().t > at) {
                rec.removeAt(rec.lastIndex)
            }
            recT = at
            rewindT = null
            openSpring.v = 0f
            bridgeSpring.v = 0f
            recoilSpring.v = 0f
            pushed = openSpring.x > 0.02f
        }

        // Active rewind playback: accelerate smoothly across the exponentially flat top of the
        // critically-damped opening curve (>0.72) so close launches briskly without hovering as an empty box,
        // then settles to natural 1.65x tempo across the teardrop & hourglass liquid-neck rejoin.
        val currentRewind = rewindT
        if (currentRewind != null) {
            val tailBoost = 1f + 5.5f * popupSmoothStep(0.70f, 0.96f, openSpring.x)
            val nextRewind = currentRewind - rawDt *
                StretchGooeyMotionSpec.MOBILE_OPEN_TIME_SCALE *
                StretchGooeyMotionSpec.REWIND_PLAYBACK_RATIO *
                tailBoost
            if (nextRewind <= 0f) {
                rewindT = null
                rec.clear()
                recT = 0f
                openSpring.snapTo(0f)
                bridgeSpring.snapTo(0f)
                recoilSpring.snapTo(0f)
                pushed = false
                snapped = false
                joined = false
                wasJoined = false
                listOut = 0f
                stretchRevealSec = 0f
                landedClosed = true
                isSettledClosed = true
                return false
            }
            rewindT = nextRewind
            var j = rec.size - 2
            while (j > 0 && rec[j].t > nextRewind) j--
            val f0 = rec[j]
            val f1 = rec[min(j + 1, rec.lastIndex)]
            val u = ((nextRewind - f0.t) / max(f1.t - f0.t, 1e-4f)).coerceIn(0f, 1f)
            openSpring.x = lerpFloat(f0.open, f1.open, u)
            bridgeSpring.x = lerpFloat(f0.bridge, f1.bridge, u)
            recoilSpring.x = lerpFloat(f0.rc, f1.rc, u)
            openSpring.v = 0f
            bridgeSpring.v = 0f
            recoilSpring.v = 0f
            snapped = f0.snapped
            stretchRevealSec = lerpFloat(f0.reveal, f1.reveal, u)
            listOut = max(0f, listOut - rawDt / StretchGooeyMotionSpec.LIST_OUT_SEC)
            updateStretchJoinedFlag(anchorRect, targetRect, density)
            wasJoined = joined
            return true
        }

        val weight = StretchGooeyMotionSpec.WEIGHT
        val kick = StretchGooeyMotionSpec.KICK / weight
        val m1 = stepPopupSpring(
            openSpring,
            if (goalOpen) 1f else 0f,
            if (goalOpen) {
                PopupSpringParams(StretchGooeyMotionSpec.OPEN_SPEED, StretchGooeyMotionSpec.OPEN_DAMPING)
            } else {
                PopupSpringParams(StretchGooeyMotionSpec.CLOSE_SPEED, 0.7f)
            },
            dt,
        )
        val live = anchorRect != null && targetRect != null
        val attached = live && (if (goalOpen) openSpring.x < StretchGooeyMotionSpec.DETACH_AT else true)
        val bridgeParams = when {
            attached || !goalOpen -> StretchGooeyMotionSpec.ATTACH
            snapped -> StretchGooeyMotionSpec.LET_GO
            else -> PopupSpringParams(StretchGooeyMotionSpec.SNAP_SPEED, 1f)
        }
        val m2 = stepPopupSpring(bridgeSpring, if (attached) 1f else 0f, bridgeParams, dt)

        updateStretchJoinedFlag(anchorRect, targetRect, density)

        if (goalOpen && !pushed && openSpring.x > 0.02f) {
            pushed = true
            recoilSpring.v += kick * 0.5f
        }
        if (!goalOpen) {
            pushed = false
            snapped = false
        }
        if (wasJoined && !joined && goalOpen && !snapped) {
            snapped = true
            recoilSpring.v += kick
        }
        if (!wasJoined && joined && !goalOpen) {
            recoilSpring.v += kick * 0.5f
        }
        wasJoined = joined

        var m3 = stepPopupSpring(
            recoilSpring,
            0f,
            PopupSpringParams(
                omega = StretchGooeyMotionSpec.RECOIL_SPEED / sqrt(weight),
                zeta = min(StretchGooeyMotionSpec.RECOIL_DAMPING, 0.999f),
            ),
            dt,
        )
        if (m3 && abs(recoilSpring.x) < 0.010f && abs(recoilSpring.v) < 0.035f) {
            recoilSpring.snapTo(0f)
            m3 = false
        }

        val itemsMoving: Boolean
        if (goalOpen) {
            listOut = 1f
            if (openSpring.x > StretchGooeyMotionSpec.ITEMS_AT) {
                stretchRevealSec = min(stretchRevealSec + rawDt, 99f)
            }
            itemsMoving = stretchRevealSec < shownSpan
        } else {
            listOut = max(0f, listOut - rawDt / StretchGooeyMotionSpec.LIST_OUT_SEC)
            if (listOut <= 0.001f) stretchRevealSec = 0f
            itemsMoving = listOut > 0.001f
        }

        if (!goalOpen && openSpring.x < 0.004f) {
            openSpring.snapTo(0f)
            bridgeSpring.snapTo(0f)
            recoilSpring.snapTo(0f)
            listOut = 0f
            stretchRevealSec = 0f
            landedClosed = true
            isSettledClosed = true
            return false
        }

        val stillMoving = m1 || m2 || m3 || itemsMoving
        if (goalOpen && stillMoving && rec.size < 450) {
            recT += dt
            rec.add(
                StretchRecordedFrame(
                    t = recT,
                    open = openSpring.x,
                    bridge = bridgeSpring.x,
                    rc = recoilSpring.x,
                    reveal = stretchRevealSec,
                    snapped = snapped,
                ),
            )
        }
        return stillMoving
    }

    private fun updateStretchJoinedFlag(anchorRect: Rect?, targetRect: Rect?, density: Float) {
        if (anchorRect == null || targetRect == null) {
            joined = false
            return
        }
        val d = density.coerceAtLeast(1f)
        val dir = if (targetRect.top < anchorRect.top) -1f else 1f
        val b = bridgeSpring.x.coerceIn(0f, 1.1f)
        val y = openSpring.x.coerceIn(-0.04f, 1.08f)
        val t = y.coerceIn(0f, 1f)
        val hold = b * popupSmoothStep(0f, 0.6f, t)
        val rc = (recoilSpring.x * 128f).roundToInt() / 128f
        val bodyCy = anchorRect.center.y + dir * (StretchGooeyMotionSpec.TRIGGER_SAG_DP * d * hold)
        val bodyHy = anchorRect.height * 0.5f + d * hold - 2f * d * rc
        val edge = if (dir < 0f) anchorRect.top else anchorRect.bottom
        val panelNear = if (dir < 0f) targetRect.bottom else targetRect.top
        val panelFar = if (dir < 0f) targetRect.top else targetRect.bottom
        val near = lerpFloat(
            edge - dir * 6f * d,
            panelNear - dir * StretchGooeyMotionSpec.NECK_PULL_DP * d * b,
            popupSmoothStep(0f, StretchGooeyMotionSpec.NEAR_EDGE_T, t),
        )
        val far = lerpFloat(edge - dir * d, panelFar, y)
        val small = 1f - popupSmoothStep(2.0f, 2.4f, anchorRect.width / max(anchorRect.height, 1f))
        val k = max(
            lerpFloat(StretchGooeyMotionSpec.NECK_SOFTNESS_DP * d, StretchGooeyMotionSpec.SMALL_NECK_SOFTNESS_DP * d, small) *
                b * popupSmoothStep(0f, 90f * d, dir * (far - edge)),
            0.05f,
        )
        joined = k > 2f * max(dir * (near - (bodyCy + dir * bodyHy)), 0f)
    }

    /**
     * Evaluate the exact overlay-space silhouette & content transforms for the current frame.
     */
    fun evaluateSnapshot(
        anchorRect: Rect,
        targetRect: Rect,
        anchorCornerPx: Float,
        panelRadiusPx: Float,
        density: Float,
        sourceHasGlassBackground: Boolean = true,
        neckAnchorCenterX: Float? = null,
    ): LiquidPopupFrameSnapshot {
        // Touch frameTickState so draw/layout callers invalidate cleanly on every animation step.
        @Suppress("UNUSED_EXPRESSION")
        frameTickState.intValue
        return when (opening) {
            LiquidGlassPopupOpening.Grow -> evaluateGrow(
                a = anchorRect,
                c = targetRect,
                anchorCornerPx = anchorCornerPx,
                panelRadiusPx = panelRadiusPx,
                density = density,
                sourceHasGlassBackground = sourceHasGlassBackground,
            )
            LiquidGlassPopupOpening.Stretch -> evaluateStretch(
                a = anchorRect,
                c = targetRect,
                anchorCornerPx = anchorCornerPx,
                panelRadiusPx = panelRadiusPx,
                density = density,
                neckAnchorCenterX = neckAnchorCenterX,
            )
            LiquidGlassPopupOpening.DetachedPop -> evaluateDetachedPop(anchorRect, targetRect, panelRadiusPx)
        }
    }

    private fun evaluateDetachedPop(
        a: Rect,
        c: Rect,
        panelRadiusPx: Float,
    ): LiquidPopupFrameSnapshot {
        val rawP = openSpring.x.coerceIn(0f, 1.06f)
        val pClamped = rawP.coerceIn(0f, 1f)
        val opensAbove = c.center.y < a.center.y
        val scale = (DetachedPopMotionSpec.MIN_SCALE + (1f - DetachedPopMotionSpec.MIN_SCALE) * rawP)
            .coerceAtLeast(0.16f)
        val safeTargetW = c.width.coerceAtLeast(1f)
        val safeTargetH = c.height.coerceAtLeast(1f)
        val curW = (safeTargetW * scale).coerceAtLeast(4f)
        val curH = (safeTargetH * scale).coerceAtLeast(4f)
        val inset = panelRadiusPx.coerceAtMost(safeTargetW * 0.35f)
        val targetPivotX = a.center.x.coerceIn(c.left + inset, (c.right - inset).coerceAtLeast(c.left + inset))
        val targetPivotY = if (opensAbove) c.bottom else c.top
        val anchorEdgeY = if (opensAbove) a.top else a.bottom
        val pivotFracX = ((targetPivotX - c.left) / safeTargetW).coerceIn(0.08f, 0.92f)
        val pivotFracY = if (opensAbove) 1f else 0f
        val curPivotX = lerpFloat(a.center.x, targetPivotX, rawP.coerceIn(0f, 1.04f))
        val curPivotY = lerpFloat(anchorEdgeY, targetPivotY, rawP.coerceIn(0f, 1.04f))
        val panelRect = Rect(
            left = curPivotX - curW * pivotFracX,
            top = curPivotY - curH * pivotFracY,
            right = curPivotX + curW * (1f - pivotFracX),
            bottom = curPivotY + curH * (1f - pivotFracY),
        )
        val cornerPx = (panelRadiusPx * scale).coerceIn(4f, min(curW, curH) * 0.5f)
        val contentAlpha = popupSmoothStep(0.06f, 0.55f, rawP)
        return LiquidPopupFrameSnapshot(
            opening = LiquidGlassPopupOpening.DetachedPop,
            panelRect = panelRect,
            panelRadiusPx = cornerPx,
            hasAnchorBody = false,
            anchorBodyRect = a,
            anchorBodyRadiusPx = min(a.width, a.height) * 0.5f,
            anchorSwayY = 0f,
            anchorSwaySx = 1f,
            anchorSwaySy = 1f,
            neckBlendPx = 0f,
            neckCenterX = curPivotX,
            neckWidthPx = 0f,
            joined = false,
            outFactor = pClamped,
            openProgress = pClamped,
            contentAlpha = contentAlpha,
            contentBlurDp = 0f,
            contentZoom = 1f,
            contentShiftX = 0f,
            contentShiftY = 0f,
            contentOriginX = pivotFracX,
            contentOriginY = pivotFracY,
            openGlow = 0f,
            anchorLabelAlpha = 0f,
            anchorLabelBlurDp = 0f,
            stretchRevealSec = 99f,
            stretchListOut = contentAlpha,
            opensUpward = opensAbove,
            panelRadiusXPx = cornerPx,
            panelRadiusYPx = cornerPx,
            anchorRadiusXPx = 0f,
            anchorRadiusYPx = 0f,
            anchorLabelZoom = 1f,
            morphLensHeightPx = 0f,
            morphLensAmountPx = 0f,
            useOpposingGradientUnion = false,
            contentUsesLiveBoundsScale = true,
        )
    }

    private fun evaluateGrow(
        a: Rect,
        c: Rect,
        anchorCornerPx: Float,
        panelRadiusPx: Float,
        density: Float,
        sourceHasGlassBackground: Boolean,
    ): LiquidPopupFrameSnapshot {
        val d = density.coerceAtLeast(1f)
        if (!glasmioMotion.initialized) {
            glasmioMotion.initialize(
                source = a,
                target = c,
                targetRadius = panelRadiusPx,
                density = d,
                through = a,
                largeSheetMode = largeSheetMode,
            )
            glasmioMotion.setOpeningDirection(c.center.y < a.center.y)
            if (glasmioInitialOpen || (lastGoal && !isMoving)) {
                glasmioMotion.snapTo(true)
                glasmioRetargetedForGoal = true
            }
        } else if (glasmioMotion.isExpandedSettled && lastGoal) {
            glasmioMotion.snapExpandedTarget(c, panelRadiusPx)
        }

        val f = glasmioMotion.frame
        val rawOutgoing = f.sourceLobe
        val outgoingVisible = sourceHasGlassBackground &&
            rawOutgoing != null &&
            !isGlasmioOutgoingBuried(rawOutgoing, f.bounds, f.radiusX, f.radiusY, f.smoothing)
        val largeSheetProtrusionDp = if (largeSheetMode && outgoingVisible) {
            maxOf(
                rawOutgoing.left - f.bounds.left,
                rawOutgoing.top - f.bounds.top,
                f.bounds.right - rawOutgoing.right,
                f.bounds.bottom - rawOutgoing.bottom,
                0f,
            ) / d
        } else {
            0f
        }
        val transitionOptics = if (sourceHasGlassBackground) {
            val contentOptics = ((f.contentProgress - 0.045f) / 0.085f).coerceIn(0f, 1f)
            if (largeSheetMode && outgoingVisible) {
                maxOf(contentOptics, ((largeSheetProtrusionDp - 1.5f) / 10f).coerceIn(0f, 1f))
            } else {
                contentOptics
            }
        } else {
            1f
        }
        val enableNativeOptics = useNativeGlasmioOptics
        val maxLensHeightDp = if (enableNativeOptics) 44f else 14f
        val maxLensAmountDp = if (enableNativeOptics) 9f else 4.2f
        val lensHeightPx = (f.lensHeight * transitionOptics).coerceAtMost(maxLensHeightDp * d)
        val lensAmountPx = (lensHeightPx * 0.22f).coerceAtMost(maxLensAmountDp * d)
        // For compact menus, once contentProgress drops below 0.12f while sourceLobe is visible, tuck any
        // lagging empty incoming circle cleanly inside sourceLobe (goal-invariant so mid-close reopen has 0px jump).
        // Large Reader sheets drive bounds directly to the exact anchor orb via SheetClosePosSpring/ScaleSpring,
        // so never hijack them mid-air when SheetCloseContentSpring finishes earlier than vertical travel.
        val resolvedPanelRect = if (!largeSheetMode && outgoingVisible && f.contentProgress < 0.12f) {
            val outgoing = rawOutgoing
            val rawTuck = ((0.12f - f.contentProgress) / 0.09f).coerceIn(0f, 1f)
            val tuck = rawTuck * rawTuck * (3f - 2f * rawTuck)
            val clampedL = f.bounds.left.coerceIn(outgoing.left, outgoing.right - 2f)
            val clampedT = f.bounds.top.coerceIn(outgoing.top, outgoing.bottom - 2f)
            val clampedR = f.bounds.right.coerceIn(clampedL + 2f, outgoing.right)
            val clampedB = f.bounds.bottom.coerceIn(clampedT + 2f, outgoing.bottom)
            Rect(
                left = lerpFloat(f.bounds.left, clampedL, tuck),
                top = lerpFloat(f.bounds.top, clampedT, tuck),
                right = lerpFloat(f.bounds.right, clampedR, tuck),
                bottom = lerpFloat(f.bounds.bottom, clampedB, tuck),
            )
        } else {
            f.bounds
        }
        val minRadius = min(f.radiusX, f.radiusY)
        val rawEffectiveSmoothing = when {
            !sourceHasGlassBackground || rawOutgoing == null -> 0f
            !outgoingVisible && f.smoothing * f.smoothing <= minRadius -> 0f
            else -> f.smoothing
        }
        // Taper dual-lobe union smoothing smoothly to 0 before single-lobe resting parity so there is
        // zero contour or bevel step (both compact menus and orb-into-capsule large sheets taper smoothly
        // once the round droplet nests inside `rawOutgoing` and `contentProgress` approaches 0.045f).
        val smoothingTaper = if (outgoingVisible) {
            val contentTaper = ((f.contentProgress - 0.045f) / 0.045f).coerceIn(0f, 1f)
            if (largeSheetMode) {
                val geomTaper = ((largeSheetProtrusionDp - 1.5f) / 10f).coerceIn(0f, 1f)
                maxOf(contentTaper, geomTaper)
            } else {
                contentTaper
            }
        } else {
            1f
        }
        val effectiveSmoothing = rawEffectiveSmoothing * smoothingTaper
        val anchorRadiusX = if (rawOutgoing != null) {
            min(f.sourceRadiusX, lerpFloat(f.sourceRadiusX, min(anchorCornerPx, f.sourceRadiusX), f.sourceOpacity))
        } else {
            0f
        }
        val anchorRadiusY = if (rawOutgoing != null) {
            min(f.sourceRadiusY, lerpFloat(f.sourceRadiusY, min(anchorCornerPx, f.sourceRadiusY), f.sourceOpacity))
        } else {
            0f
        }
        // Reader sheets opt into native additive defocus (up to 8dp). The 2.6dp content cap
        // applies only when native optics are disabled, independently of largeSheetMode.
        val portalBlurPx = f.portalBlur * transitionOptics
        val contentBlurDp = if (!enableNativeOptics) {
            (maxOf(f.contentBlur, portalBlurPx * 0.55f) / d).coerceIn(0f, 2.6f)
        } else if (f.contentProgress <= 0.002f) {
            0f
        } else {
            ((f.contentBlur + portalBlurPx) / d).coerceIn(0f, 8.0f)
        }
        val rawSourceBlurDp = (maxOf(f.sourceBlur, portalBlurPx * 0.55f) / d).coerceIn(0f, 2.6f)
        val sourceBlurSettleGate = (1f - ((f.sourceOpacity - 0.78f) / 0.12f).coerceIn(0f, 1f))
        val sourceBlurDp = rawSourceBlurDp * sourceBlurSettleGate
        // Restrain source portal zoom on wide multi-label pills (e.g. `[• 在读 | 背景滤镜 v]`) so leading/trailing
        // glyphs are never clipped past the pill rim, and taper zoom cleanly to 1.000x before landing handoff.
        val anchorAspect = (a.width / a.height.coerceAtLeast(1f)).coerceAtLeast(1f)
        val widePillZoomDamp = ((2.4f - anchorAspect) / 1.2f).coerceIn(0.16f, 1f)
        val sourceZoomSettleGate = (1f - ((f.sourceOpacity - 0.70f) / 0.18f).coerceIn(0f, 1f))
        val effectiveAnchorLabelZoom = (1f + (f.sourceZoom - 1f) * widePillZoomDamp * sourceZoomSettleGate)
            .coerceIn(0.85f, 1.35f)

        val resolvedAnchorBodyRect = when {
            rawOutgoing == null -> a
            sourceHasGlassBackground -> rawOutgoing
            else -> Rect(
                left = f.borderlessAnchorCenter.x - rawOutgoing.width * 0.5f,
                top = f.borderlessAnchorCenter.y - rawOutgoing.height * 0.5f,
                right = f.borderlessAnchorCenter.x + rawOutgoing.width * 0.5f,
                bottom = f.borderlessAnchorCenter.y + rawOutgoing.height * 0.5f,
            )
        }

        return LiquidPopupFrameSnapshot(
            opening = LiquidGlassPopupOpening.Grow,
            panelRect = resolvedPanelRect,
            panelRadiusPx = minRadius.coerceAtLeast(1f),
            hasAnchorBody = outgoingVisible,
            anchorBodyRect = resolvedAnchorBodyRect,
            anchorBodyRadiusPx = min(anchorRadiusX, anchorRadiusY).coerceAtLeast(1f),
            anchorSwayY = 0f,
            anchorSwaySx = 1f,
            anchorSwaySy = 1f,
            neckBlendPx = effectiveSmoothing,
            neckCenterX = f.bounds.center.x,
            neckWidthPx = 0f,
            joined = outgoingVisible && effectiveSmoothing > 0.25f,
            outFactor = f.contentProgress.coerceIn(0f, 1f),
            openProgress = f.contentProgress.coerceIn(0f, 1f),
            contentAlpha = f.contentProgress.coerceIn(0f, 1f),
            contentBlurDp = contentBlurDp,
            contentZoom = f.contentZoom.coerceAtLeast(0.5f),
            contentShiftX = 0f,
            contentShiftY = 0f,
            contentOriginX = 0f,
            contentOriginY = 0f,
            openGlow = 0f,
            anchorLabelAlpha = f.sourceOpacity.coerceIn(0f, 1f),
            anchorLabelBlurDp = sourceBlurDp,
            stretchRevealSec = 99f,
            stretchListOut = f.contentProgress.coerceIn(0f, 1f),
            opensUpward = c.center.y < a.center.y,
            panelRadiusXPx = f.radiusX.coerceAtLeast(1f),
            panelRadiusYPx = f.radiusY.coerceAtLeast(1f),
            anchorRadiusXPx = anchorRadiusX.coerceAtLeast(1f),
            anchorRadiusYPx = anchorRadiusY.coerceAtLeast(1f),
            anchorLabelZoom = effectiveAnchorLabelZoom,
            morphLensHeightPx = lensHeightPx,
            morphLensAmountPx = lensAmountPx,
            useOpposingGradientUnion = true,
            contentUsesLiveBoundsScale = true,
        )
    }

    private fun evaluateStretch(
        a: Rect,
        c: Rect,
        anchorCornerPx: Float,
        panelRadiusPx: Float,
        density: Float,
        neckAnchorCenterX: Float? = null,
    ): LiquidPopupFrameSnapshot {
        val d = density.coerceAtLeast(1f)
        val dir = if (c.top < a.top) -1f else 1f
        val b = bridgeSpring.x.coerceIn(0f, 1.1f)
        val y = openSpring.x.coerceIn(-0.04f, 1.08f)
        val t = y.coerceIn(0f, 1f)
        val rc = (recoilSpring.x * 128f).roundToInt() / 128f
        val hold = b * popupSmoothStep(0f, 0.6f, t)

        val bodyCx = a.center.x
        val bodyCy = a.center.y + dir * (StretchGooeyMotionSpec.TRIGGER_SAG_DP * d * hold)
        val bodyHx = max(a.width * 0.5f - 1.5f * d * hold + 3.2f * d * rc, 8f)
        val bodyHy = max(a.height * 0.5f + 1.0f * d * hold - 2.0f * d * rc, 8f)
        val bodyR = min(anchorCornerPx, min(bodyHx, bodyHy))
        val bodyRect = Rect(bodyCx - bodyHx, bodyCy - bodyHy, bodyCx + bodyHx, bodyCy + bodyHy)
        val pullMinX = a.left + bodyR
        val pullMaxX = (a.right - bodyR).coerceAtLeast(pullMinX)
        val pullOriginX = (neckAnchorCenterX ?: bodyCx).coerceIn(pullMinX, pullMaxX)
        val effectiveAnchorSpan = if (neckAnchorCenterX != null) min(a.width, 132f * d) else a.width

        val edge = if (dir < 0f) a.top else a.bottom
        val panelNear = if (dir < 0f) c.bottom else c.top
        val panelFar = if (dir < 0f) c.top else c.bottom
        val near = lerpFloat(
            edge - dir * 6f * d,
            panelNear - dir * StretchGooeyMotionSpec.NECK_PULL_DP * d * b,
            popupSmoothStep(0f, StretchGooeyMotionSpec.NEAR_EDGE_T, t),
        )
        val far = lerpFloat(edge - dir * d, panelFar, y)
        val widthT = popupSmoothStep(0.06f, 0.92f, t)
        val blobHx = max(lerpFloat(effectiveAnchorSpan * 0.26f, c.width * 0.5f, widthT) * (1f - 0.012f * rc), 8f)
        val blobHy = max(abs(far - near) * 0.5f, 1f)
        val blobCx = lerpFloat(pullOriginX, c.center.x, widthT)
        val blobCy = (near + far) * 0.5f
        val blobR = min(lerpFloat(panelRadiusPx, panelRadiusPx * 1.8f, b), min(blobHx, blobHy)).coerceAtLeast(2f)
        val blobRect = Rect(blobCx - blobHx, blobCy - blobHy, blobCx + blobHx, blobCy + blobHy)

        val protrusion = dir * (far - edge)
        val outFactor = popupSmoothStep(0f, 48f * d, protrusion)
        val small = 1f - popupSmoothStep(2.0f, 2.4f, a.width / max(a.height, 1f))
        val baseNeckK = lerpFloat(
            StretchGooeyMotionSpec.NECK_SOFTNESS_DP * d,
            StretchGooeyMotionSpec.SMALL_NECK_SOFTNESS_DP * d,
            small,
        )
        // Ramp neck softness smoothly from 0 as blob emerges past the anchor edge (prevents Frame-0 bulge)
        val k = if (protractionVisible(protrusion)) {
            (baseNeckK * b * popupSmoothStep(0f, 90f * d, protrusion)).coerceAtLeast(0f)
        } else {
            0f
        }
        val neckW = max(
            effectiveAnchorSpan * lerpFloat(0.22f, 0.56f, b.coerceIn(0f, 1f)),
            small * a.height * lerpFloat(StretchGooeyMotionSpec.SMALL_NECK, StretchGooeyMotionSpec.SMALL_NECK_WIDE, b.coerceIn(0f, 1f)),
        )
        val isJoined = k > 2f * max(dir * (near - (bodyCy + dir * bodyHy)), 0f)
        joined = isJoined

        val swayY = bodyCy - a.center.y
        val swaySx = 1f + (3.2f * d * rc - 1.5f * d * hold) / max(a.width * 0.5f, 1f)
        val swaySy = 1f + (1.0f * d * hold - 2.0f * d * rc) / max(a.height * 0.5f, 1f)

        val panelFade = if (stretchRevealSec >= 90f) {
            listOut
        } else {
            (popupSmoothStep(0f, StretchGooeyMotionSpec.ITEMS_FADE_SEC, stretchRevealSec) * listOut).coerceIn(0f, 1f)
        }

        return LiquidPopupFrameSnapshot(
            opening = LiquidGlassPopupOpening.Stretch,
            panelRect = blobRect,
            panelRadiusPx = blobR,
            hasAnchorBody = true,
            anchorBodyRect = bodyRect,
            anchorBodyRadiusPx = bodyR,
            anchorSwayY = swayY,
            anchorSwaySx = swaySx.coerceIn(0.88f, 1.12f),
            anchorSwaySy = swaySy.coerceIn(0.88f, 1.12f),
            neckBlendPx = k,
            neckCenterX = lerpFloat(pullOriginX, c.center.x, t * 0.25f),
            neckWidthPx = neckW,
            joined = isJoined,
            outFactor = outFactor,
            openProgress = t,
            contentAlpha = panelFade,
            contentBlurDp = 0f,
            contentZoom = 1f,
            contentShiftX = 0f,
            contentShiftY = 0f,
            contentOriginX = 0.5f,
            contentOriginY = if (dir < 0f) 1f else 0f,
            openGlow = 0f,
            anchorLabelAlpha = 1f,
            anchorLabelBlurDp = 0f,
            stretchRevealSec = stretchRevealSec,
            stretchListOut = listOut.coerceIn(0f, 1f),
            opensUpward = dir < 0f,
        )
    }

    private fun protractionVisible(protrusionPx: Float): Boolean = protrusionPx > 1.5f
}

@Composable
internal fun rememberLiquidGlassPopupDriver(
    visible: Boolean,
    opening: LiquidGlassPopupOpening,
    animateOnEnter: Boolean,
    instant: Boolean,
    itemCount: Int,
    anchorRectProvider: () -> Rect?,
    targetRectProvider: () -> Rect?,
    closeAnchorRectProvider: (() -> Rect?)? = null,
    densityVal: Float,
    panelRadiusPx: Float = 24f * densityVal,
    largeSheetMode: Boolean = false,
    useNativeGlasmioOptics: Boolean = true,
    onSettledClosedSync: (() -> Unit)? = null,
): LiquidGlassPopupDriver {
    val driver = remember(opening, largeSheetMode, useNativeGlasmioOptics) {
        LiquidGlassPopupDriver(
            opening = opening,
            initiallyOpen = (!animateOnEnter || instant) && visible,
            largeSheetMode = largeSheetMode,
            useNativeGlasmioOptics = useNativeGlasmioOptics,
        )
    }
    val latestVisible by rememberUpdatedState(visible)
    val latestInstant by rememberUpdatedState(instant)
    val latestItemCount by rememberUpdatedState(itemCount)
    val latestAnchorProvider by rememberUpdatedState(anchorRectProvider)
    val latestCloseAnchorProvider by rememberUpdatedState(closeAnchorRectProvider)
    val latestTargetProvider by rememberUpdatedState(targetRectProvider)
    val latestDensity by rememberUpdatedState(densityVal)
    val latestPanelRadiusPx by rememberUpdatedState(panelRadiusPx)
    val latestOnSettledClosedSync by rememberUpdatedState(onSettledClosedSync)

    // Retarget synchronously on commit so rapid open -> close -> open flips immediately preserve
    // live spring velocities without waiting for LaunchedEffect cancellation/relaunch.
    SideEffect {
        val wasSettledClosed = driver.isSettledClosed
        driver.requestGoal(
            goalOpen = visible,
            instant = instant,
            closeAnchorRect = latestCloseAnchorProvider?.invoke(),
        )
        if (!visible && !wasSettledClosed && driver.isSettledClosed) {
            latestOnSettledClosedSync?.invoke()
        }
    }

    LaunchedEffect(driver) {
        snapshotFlow { driver.isMoving }
            .distinctUntilChanged()
            .collectLatest { moving ->
                if (!moving) return@collectLatest
                var lastNanos = 0L
                while (driver.isMoving) {
                    withFrameNanos { frameNanos ->
                        val dtSec = if (lastNanos == 0L) {
                            1f / 120f
                        } else {
                            ((frameNanos - lastNanos).toFloat() / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                        }
                        lastNanos = frameNanos
                        // Commit settledClosed and resting-capsule reveal in ONE atomic snapshot so
                        // sibling TopBar/Dock capsules and overlay popovers swap on the exact same frame.
                        Snapshot.withMutableSnapshot {
                            val wasSettledClosed = driver.isSettledClosed
                            driver.step(
                                rawDtSec = dtSec,
                                goalOpen = latestVisible,
                                instant = latestInstant,
                                itemCount = latestItemCount,
                                anchorRect = latestAnchorProvider(),
                                targetRect = latestTargetProvider(),
                                density = latestDensity,
                                panelRadiusPx = latestPanelRadiusPx,
                                closeAnchorRect = latestCloseAnchorProvider?.invoke(),
                            )
                            if (!latestVisible && !wasSettledClosed && driver.isSettledClosed) {
                                latestOnSettledClosedSync?.invoke()
                            }
                        }
                    }
                }
            }
    }
    return driver
}
