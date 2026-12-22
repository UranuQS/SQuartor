package com.squartor.reader.ui.screens

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

internal enum class InkPetMood {
    Idle,
    Curious,
    Smug,
    Angry,
    Splatter,
    Sleepy,
}

/**
 * Passive, zero-recomposition screen pointer tracker for Live2D-style eye gaze tracking.
 * Observed on `PointerEventPass.Initial` without ever consuming events so scrolling, clicks,
 * and gestures remain 100% unaffected.
 */
internal class ScreenPointerGazeState {
    @Volatile
    var hasTouch: Boolean = false

    @Volatile
    var isPressed: Boolean = false

    @Volatile
    var rootX: Float = 0f

    @Volatile
    var rootY: Float = 0f

    @Volatile
    var touchSequence: Long = 0L

    fun recordTouch(x: Float, y: Float, pressed: Boolean) {
        rootX = x
        rootY = y
        isPressed = pressed
        hasTouch = true
        touchSequence += 1L
    }

    fun recordRelease(x: Float, y: Float) {
        rootX = x
        rootY = y
        isPressed = false
        hasTouch = true
        touchSequence += 1L
    }
}

internal val LocalScreenPointerGazeState = compositionLocalOf<ScreenPointerGazeState?> { null }

internal fun Modifier.observeScreenPointerGaze(state: ScreenPointerGazeState): Modifier = composed {
    val coordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    this
        .onGloballyPositioned { coords ->
            coordsRef[0] = coords
        }
        .pointerInput(state) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val active = event.changes.firstOrNull { it.pressed } ?: event.changes.firstOrNull()
                    if (active != null) {
                        val coords = coordsRef[0]
                        val rootPos = if (coords != null && coords.isAttached) {
                            coords.localToRoot(active.position)
                        } else {
                            active.position
                        }
                        val anyPressed = event.changes.any { it.pressed }
                        if (anyPressed) {
                            state.recordTouch(rootPos.x, rootPos.y, pressed = true)
                        } else {
                            state.recordRelease(rootPos.x, rootPos.y)
                        }
                    }
                }
            }
        }
}

internal val INK_PET_WIDTH_DP: Dp = 58.dp
internal val INK_PET_HEIGHT_DP: Dp = 56.dp
internal val INK_PET_TOP_HEADROOM_DP: Dp = 22.dp

/** Normalized vector design box (`100 x 96.55`): flat melted belly seats cleanly at `y = 66f`. */
internal const val DESIGN_W = 100f
internal const val DESIGN_H = 96.55f
internal const val SEAT_Y = 66f
internal const val INK_PET_SEAT_FRAC = SEAT_Y / DESIGN_H
private const val INK_PET_SLEEP_IDLE_SEC = 16.0f
private const val INK_PET_TOUCH_LINGER_SEC = 0.75f
private const val INK_PET_TAB_GLANCE_SEC = 0.85f

/**
 * Computes a clamped pupil vertical center (`py` in design space) that keeps at least ~75% of the
 * pupil clearly visible inside the open sclera aperture even during extreme upward gaze combined
 * with lowered mood eyelids (`Smug`, `Angry`, `Sleepy`). Transient fast blinks (`blinkClose`) are
 * intentionally excluded so pupils do not jitter downward during a 60ms blink.
 */
internal fun computeInkPetClampedPupilCenterY(
    cy: Float,
    ry: Float,
    gazeY: Float,
    pupilRadius: Float,
    trembleY: Float = 0f,
    smug: Float = 0f,
    angry: Float = 0f,
    sleepy: Float = 0f,
): Float {
    val moodUpperCover = maxOf(
        smug.coerceIn(0f, 1f) * 0.45f,
        angry.coerceIn(0f, 1f) * 0.40f,
        sleepy.coerceIn(0f, 1f) * 0.64f,
    )
    val moodLowerCover = maxOf(
        sleepy.coerceIn(0f, 1f) * 0.22f,
        angry.coerceIn(0f, 1f) * 0.24f,
    )
    val visibleTopY = (cy - ry) + (2f * ry) * moodUpperCover
    val visibleBotY = (cy + ry) - (2f * ry) * moodLowerCover
    val baseClearance = (ry - pupilRadius).coerceAtLeast(0.8f)
    val upTravel = (baseClearance * 0.62f).coerceAtLeast(0.8f)
    val downTravel = (baseClearance * 0.82f).coerceAtLeast(1.0f)
    val rawPy = cy + (if (gazeY < 0f) gazeY * upTravel else gazeY * downTravel) + trembleY
    val minSafePy = visibleTopY + pupilRadius * 0.58f
    val maxSafePy = visibleBotY - pupilRadius * 0.58f
    return if (minSafePy <= maxSafePy) {
        rawPy.coerceIn(minSafePy, maxSafePy)
    } else {
        (visibleTopY + visibleBotY) * 0.5f
    }
}

/**
 * Maps a screen pointer location relative to the pet's eyes into smooth bounded 2D gaze coordinates
 * inside the unit circle (`hypot(gx, gy) <= 1f`), using hyperbolic soft-saturation so nearby taps
 * steer smoothly and distant edges reach full expressive gaze without harsh snapping.
 */
internal fun computeInkPetGazeTarget(
    touchRootX: Float,
    touchRootY: Float,
    eyeCenterRootX: Float,
    eyeCenterRootY: Float,
    softRadiusPx: Float,
): Pair<Float, Float> {
    val dx = touchRootX - eyeCenterRootX
    val dy = touchRootY - eyeCenterRootY
    val dist = hypot(dx, dy)
    if (dist < 0.001f) return 0f to 0f
    val r = softRadiusPx.coerceAtLeast(1f)
    val mag = (dist / (dist + r)).coerceIn(0f, 1f)
    return (dx / dist) * mag to (dy / dist) * mag
}

/** Extra layout room under the Mini-Dock so the dangling slime & strands never clip. */
internal val INK_PET_HANG_EXTRA_BOTTOM_DP: Dp = 56.dp

/** Book list is pushed down by this much (only while the pet hangs under the dock) so no cover is hidden. */
internal val INK_PET_HANG_LIST_PUSH_DP: Dp = 24.dp

/** Vertical distance between the top-rim belly plane and bottom-rim belly plane (each tucked 1.4dp into the bezel). */
internal const val INK_PET_DOCK_BELLY_SPAN_DP: Float = 41.2f

/** Vertical fling pose relative to the capsule's top belly plane (`yDp = 0` top rim, `41.2` bottom rim). */
internal data class InkPetFlingMetrics(
    val danglingBelowDp: Float,
    val flungAboveDp: Float,
    val strandLenDp: Float,
    val inverted: Boolean,
)

/**
 * Pure geometry helper for the vertical inertial slime fling:
 * - `slimeDropYDp <= 0`: seated on or flung above the top rim (strands pull down to `y = 0`).
 * - `slimeDropYDp >= dockSpanDp`: clinging to or dangling below the bottom rim (strands pull up to `y = dockSpanDp`).
 */
internal fun computeInkPetFlingMetrics(
    slimeDropYDp: Float,
    dockSpanDp: Float = INK_PET_DOCK_BELLY_SPAN_DP,
): InkPetFlingMetrics {
    val danglingBelow = (slimeDropYDp - dockSpanDp).coerceAtLeast(0f)
    val flungAbove = (-slimeDropYDp).coerceAtLeast(0f)
    return InkPetFlingMetrics(
        danglingBelowDp = danglingBelow,
        flungAboveDp = flungAbove,
        strandLenDp = maxOf(danglingBelow, flungAbove),
        inverted = slimeDropYDp >= dockSpanDp * 0.5f,
    )
}

internal class Spring1D(
    var value: Float = 0f,
    var velocity: Float = 0f,
) {
    fun step(target: Float, stiffness: Float, damping: Float, dt: Float) {
        val force = (target - value) * stiffness - velocity * damping
        velocity += force * dt
        value += velocity * dt
    }

    fun snap(v: Float) {
        value = v
        velocity = 0f
    }
}

internal class SplatterDrop {
    var active: Boolean = false
    var angleRad: Float = 0f
    var baseRadius: Float = 0f
    var dist: Float = 0f
    var speed: Float = 0f
    var size: Float = 2.6f
    var age: Float = 0f
    var maxAge: Float = 0.6f
}

/**
 * Pure Kotlin zero-allocation 120Hz soft-body & Live2D-style physics rig for the living manga-ink pet:
 * - Full-screen touch gaze tracking with eye-jelly spring settle & 2.5D head parallax
 * - Independent coupled pendulums for top cyan-gleam cowlick (`ahoge`) & both hanging ink drips
 * - Natural asymmetric blinking (with occasional quick double-blink)
 * - Continuous smooth mood morphing (`Idle`, `Smug ¬‿¬`, `Splatter O_O`, `Sleepy u_u`)
 * - Ballistic flying ink droplets & bookshelf scroll velocity inertia
 */
internal class InkPetRigState {
    var mood: InkPetMood = InkPetMood.Idle
    var elapsedSec: Float = 0f
    var moodTimerSec: Float = 0f
    var idleQuietSec: Float = 0f
    var lastObservedTouchSeq: Long = -1L
    var timeSinceTouchSec: Float = 99f
    var lastScrollYPx: Float = Float.NaN

    // Vertical inertial fling & upside-down hanging under the dock (straight down/up, zero side orbiting)
    var hangTarget: Boolean = false
    val slimeDropYSpring = Spring1D(0f) // 0dp = top rim, 41.2dp = bottom rim; overshoots to ~66dp / -24dp on fling
    var restInverted: Boolean = false // dome-down hanging orientation of the SOLID resting body (flips at landing)
    var liquidBlend: Float = 0f // 0 = solid dome slime, 1 = faceless liquid paint pouch while flung
    val eyePopSpring = Spring1D(1f) // eyes shrink to nothing while liquid, pop back (with overshoot) on landing
    var flingLandingArmed: Boolean = false
    var flingPeakReached: Boolean = false
    var relocationLandIntoIdle: Boolean = false
    var lastDockTopDp: Float = Float.NaN
    var dockVelDpPerSec: Float = 0f
    var panicBlend: Float = 0f
    var invertBlend: Float = 0f // 0 = upright (dome up), 1 = upside-down (dome down)
    var slimeSwayXDp: Float = 0f
    var peakFlingStrandDp: Float = 0f

    // Smooth continuous mood blends (0..1)
    var curiousBlend: Float = 0f
    var smugBlend: Float = 0f
    var angryBlend: Float = 0f
    var splatterBlend: Float = 0f
    var sleepyBlend: Float = 0f

    // Tap-streak & wake tracking for the 4-tier tap interaction
    var pokeStreak: Int = 0
    var lastPokeElapsedSec: Float = -99f
    var wasSleepyAtPressDown: Boolean = false
    var wokeFromSleepAtSec: Float = -99f
    val curiousPopSpring = Spring1D(0f)
    val angryPopSpring = Spring1D(0f)

    // Tactile press-squish & soft-body springs
    var isPressedDirectly: Boolean = false
    val squashSpring = Spring1D(0f) // + = squash wider/shorter, - = stretch taller/slimmer
    val leanSpring = Spring1D(0f) // -1..+1 horizontal lean toward finger or motion
    val gazeXSpring = Spring1D(0f)
    val gazeYSpring = Spring1D(0f)

    // 2-stage coupled cowlick (ahoge) pendulum
    val ahogeBaseSpring = Spring1D(0f)
    val ahogeTipSpring = Spring1D(0f)

    // Independent left & right hanging viscous ink drip pendulums
    val dripLAngleSpring = Spring1D(0f)
    val dripLStretchSpring = Spring1D(0f)
    val dripRAngleSpring = Spring1D(0f)
    val dripRStretchSpring = Spring1D(0f)

    // Natural organic blink engine
    var blinkCountdownSec: Float = 2.6f
    var blinkPhaseSec: Float = -1f // < 0 means eyes open
    var doubleBlinkPending: Boolean = false
    var blinkClose: Float = 0f

    // Idle curious look-around cycle (naturally explores all directions + straight ahead)
    var tabGlanceTimerSec: Float = 0f
    var idleLookSlot: Int = 0
    var saccadeCountdownSec: Float = 1.6f
    var saccadeOffsetX: Float = 0f
    var saccadeOffsetY: Float = 0f
    private var pseudoRandState: Int = 0x51A9F32B

    // Pre-allocated ballistic ink splatter droplet pool
    val splatterDrops: Array<SplatterDrop> = Array(10) { SplatterDrop() }
    private var pokeParity: Int = 0

    private fun nextRand01(): Float {
        var x = pseudoRandState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        pseudoRandState = x
        return ((x ushr 8) and 0xFFFFFF) / 16_777_216f
    }

    /** `snap = true` jumps straight to the final pose (power-save / first composition); otherwise flings vertically. */
    fun setHangTarget(target: Boolean, snap: Boolean) {
        val restY = if (target) INK_PET_DOCK_BELLY_SPAN_DP else 0f
        if (snap) {
            hangTarget = target
            slimeDropYSpring.snap(restY)
            invertBlend = if (target) 1f else 0f
            restInverted = target
            liquidBlend = 0f
            eyePopSpring.snap(1f)
            flingLandingArmed = false
            flingPeakReached = false
            slimeSwayXDp = 0f
            return
        }
        if (target == hangTarget) return
        hangTarget = target
        flingLandingArmed = true
        flingPeakReached = false
        peakFlingStrandDp = 0f
        idleQuietSec = 0f
        // Exit Sleepy/Smug right into wide-eyed panic as the dock yanks away
        if (mood == InkPetMood.Sleepy || mood == InkPetMood.Smug) {
            mood = InkPetMood.Idle
            moodTimerSec = 0f
        }
        // Real vertical inertial fling:
        // - Dock rockets UP (target = true)  -> slime lags straight DOWN past the capsule (+620 dp/s),
        //   dangling ~28dp below on taut vertical slime strands before rubber-banding back onto the bottom rim!
        // - Dock drops DOWN (target = false) -> slime flings straight UP above the capsule (-620 dp/s),
        //   stretching strands to the top rim before splatting back onto the top!
        slimeDropYSpring.velocity = if (target) 620f else -620f
        squashSpring.velocity -= 4.2f
        ahogeBaseSpring.velocity += if (target) 5.5f else -5.5f
        ahogeTipSpring.velocity -= if (target) 8.5f else -8.5f
        dripLStretchSpring.velocity += 5.0f
        dripRStretchSpring.velocity += 4.6f
    }

    /**
     * Triggers an upright inertial slime fling when the Bookshelf Mini-Dock relocates vertically
     * between the mid-screen straddle position and the bottom floating Mini-Dock position (above Main Dock).
     * Always lands upright on top of the capsule (never hangs underneath into the Main Dock):
     * - `movingDown = true` (straddle -> bottom): capsule drops away beneath the pet, flinging it upward
     *   into mid-air on taut vertical slime strands before rubber-banding back onto the top rim.
     * - `movingDown = false` (bottom -> straddle): capsule surges upward and brakes, squashing then
     *   launching the pet slightly upward on elastic strands before splatting back onto the top rim.
     */
    fun triggerDockRelocationFling(movingDown: Boolean) {
        hangTarget = false
        restInverted = false
        flingLandingArmed = true
        flingPeakReached = false
        relocationLandIntoIdle = !movingDown
        peakFlingStrandDp = 0f
        idleQuietSec = 0f
        if (mood == InkPetMood.Sleepy || mood == InkPetMood.Smug) {
            mood = InkPetMood.Idle
            moodTimerSec = 0f
        }
        if (movingDown) {
            slimeDropYSpring.velocity = -620f
            squashSpring.velocity -= 4.2f
            ahogeBaseSpring.velocity -= 5.5f
            ahogeTipSpring.velocity += 8.5f
            dripLStretchSpring.velocity += 5.0f
            dripRStretchSpring.velocity += 4.6f
        } else {
            slimeDropYSpring.velocity = -480f
            squashSpring.velocity += 5.4f
            ahogeBaseSpring.velocity += 4.8f
            ahogeTipSpring.velocity -= 7.2f
            dripLStretchSpring.velocity += 4.4f
            dripRStretchSpring.velocity += 4.0f
        }
    }

    fun onDirectPressDown() {
        isPressedDirectly = true
        idleQuietSec = 0f
        wasSleepyAtPressDown = (mood == InkPetMood.Sleepy) || (elapsedSec - wokeFromSleepAtSec < 0.35f)
        if (mood == InkPetMood.Sleepy) {
            mood = InkPetMood.Idle
            moodTimerSec = 0f
            wokeFromSleepAtSec = elapsedSec
        }
        squashSpring.velocity += 3.2f
        ahogeTipSpring.velocity += 1.6f
    }

    fun onDirectPressCancelOrUp() {
        isPressedDirectly = false
    }

    fun triggerPoke() {
        pokeParity++
        isPressedDirectly = false
        idleQuietSec = 0f
        val wasSleeping = mood == InkPetMood.Sleepy ||
            wasSleepyAtPressDown ||
            (elapsedSec - wokeFromSleepAtSec < 0.45f)
        wasSleepyAtPressDown = false
        wokeFromSleepAtSec = -99f
        val tiltSign = if (pokeParity % 2 == 0) 1f else -1f

        if (wasSleeping) {
            // Waking from sleep -> startled spike burst + trembling pinpoint pupils
            pokeStreak = 0
            lastPokeElapsedSec = -99f
            mood = InkPetMood.Splatter
            moodTimerSec = 0f
            squashSpring.velocity -= 6.8f
            leanSpring.velocity += tiltSign * 5.2f
            ahogeBaseSpring.velocity += tiltSign * 7.5f
            ahogeTipSpring.velocity -= tiltSign * 11.5f
            dripLAngleSpring.velocity += tiltSign * 8.5f
            dripRAngleSpring.velocity -= tiltSign * 7.5f
            dripLStretchSpring.velocity += 5.5f
            dripRStretchSpring.velocity += 4.8f
            spawnSplatterBurst()
            return
        }

        // Awake multi-tap progression within 1.25s: 1 -> Curious (?), 2-3 -> Smug, 4+ -> Angry (dark-red ink 💢)
        if (elapsedSec - lastPokeElapsedSec <= 1.25f) {
            pokeStreak++
        } else {
            pokeStreak = 1
        }
        lastPokeElapsedSec = elapsedSec

        when {
            pokeStreak >= 4 -> {
                val newlyAngry = mood != InkPetMood.Angry
                mood = InkPetMood.Angry
                moodTimerSec = 0f
                if (newlyAngry) {
                    angryPopSpring.snap(0.25f)
                    angryPopSpring.velocity = 8.5f
                } else {
                    angryPopSpring.velocity += 4.5f
                }
                squashSpring.velocity += 4.5f
                leanSpring.velocity += tiltSign * 3.8f
                ahogeBaseSpring.velocity += tiltSign * 6.0f
                ahogeTipSpring.velocity -= tiltSign * 9.0f
            }
            pokeStreak >= 2 -> {
                mood = InkPetMood.Smug
                moodTimerSec = 0f
                squashSpring.velocity -= 4.2f
                leanSpring.velocity += tiltSign * 3.4f
                ahogeBaseSpring.velocity += tiltSign * 4.5f
                ahogeTipSpring.velocity -= tiltSign * 6.5f
                dripLAngleSpring.velocity += tiltSign * 4.5f
                dripRAngleSpring.velocity -= tiltSign * 3.8f
            }
            else -> {
                mood = InkPetMood.Curious
                moodTimerSec = 0f
                curiousPopSpring.snap(0.15f)
                curiousPopSpring.velocity = 9.5f
                if (blinkPhaseSec < 0f) blinkPhaseSec = 0f
                squashSpring.velocity -= 3.2f
                leanSpring.velocity += 3.6f // cute inquisitive tilt toward the `?`
                ahogeBaseSpring.velocity += 4.2f
                ahogeTipSpring.velocity -= 6.2f
                dripLAngleSpring.velocity += 2.6f
            }
        }
    }

    fun triggerTabReaction(tabFraction: Float) {
        idleQuietSec = 0f
        tabGlanceTimerSec = INK_PET_TAB_GLANCE_SEC
        if (mood == InkPetMood.Sleepy) {
            mood = InkPetMood.Idle
            moodTimerSec = 0f
        }
        if (mood != InkPetMood.Splatter) {
            mood = InkPetMood.Smug
            moodTimerSec = 0f
        }
        val impulseDir = (tabFraction - 0.5f) * 2f
        squashSpring.velocity -= 2.6f
        leanSpring.velocity += impulseDir * 2.2f
        ahogeBaseSpring.velocity += impulseDir * 3.8f
        ahogeTipSpring.velocity -= impulseDir * 5.2f
        dripLAngleSpring.velocity += impulseDir * 3.4f
        dripRAngleSpring.velocity += impulseDir * 3.0f
    }

    private fun spawnSplatterBurst() {
        val count = splatterDrops.size
        for (i in 0 until count) {
            val drop = splatterDrops[i]
            val spread = -PI.toFloat() * 0.96f + (i.toFloat() / (count - 1).coerceAtLeast(1)) * (PI.toFloat() * 0.92f)
            val jitter = (nextRand01() - 0.5f) * 0.22f
            drop.active = true
            drop.angleRad = spread + jitter
            drop.baseRadius = 25f + nextRand01() * 5f
            drop.dist = 0f
            drop.speed = 38f + nextRand01() * 32f
            drop.size = 2.0f + nextRand01() * 2.1f
            drop.age = 0f
            drop.maxAge = 0.52f + nextRand01() * 0.22f
        }
    }

    fun step(
        dtSec: Float,
        gazeState: ScreenPointerGazeState?,
        eyeCenterRootX: Float,
        eyeCenterRootY: Float,
        softRadiusPx: Float,
        activeTabFraction: Float,
        scrollYPx: Float,
        densityPxPerDp: Float,
        dockTopDp: Float = Float.NaN,
    ) {
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        elapsedSec += dt
        moodTimerSec += dt

        // 1. Observe screen-wide finger touch updates (wakes sleepy pet immediately!)
        val touchActiveNow: Boolean
        if (gazeState != null && gazeState.hasTouch) {
            val seq = gazeState.touchSequence
            if (seq != lastObservedTouchSeq) {
                lastObservedTouchSeq = seq
                timeSinceTouchSec = 0f
                idleQuietSec = 0f
                if (mood == InkPetMood.Sleepy) {
                    mood = InkPetMood.Idle
                    moodTimerSec = 0f
                    wokeFromSleepAtSec = elapsedSec
                    blinkPhaseSec = 0f
                    squashSpring.velocity -= 2.2f
                }
            } else if (!gazeState.isPressed) {
                timeSinceTouchSec += dt
            }
            touchActiveNow = gazeState.isPressed || timeSinceTouchSec < INK_PET_TOUCH_LINGER_SEC
        } else {
            timeSinceTouchSec += dt
            touchActiveNow = false
        }

        // 2. Observe bookshelf scroll velocity for physical inertia (cowlick & hanging drips react!)
        var scrollVelDpPerSec = 0f
        if (!lastScrollYPx.isNaN()) {
            val deltaPx = scrollYPx - lastScrollYPx
            if (abs(deltaPx) > 0.25f) {
                idleQuietSec = 0f
                if (mood == InkPetMood.Sleepy) {
                    mood = InkPetMood.Idle
                    moodTimerSec = 0f
                }
                val safeDensity = densityPxPerDp.coerceAtLeast(1f)
                scrollVelDpPerSec = ((deltaPx / safeDensity) / dt).coerceIn(-1200f, 1200f)
                val normScroll = (scrollVelDpPerSec / 650f).coerceIn(-1f, 1f)
                squashSpring.velocity -= normScroll * 1.45f * dt * 28f
                ahogeBaseSpring.velocity += normScroll * 2.2f * dt * 28f
                ahogeTipSpring.velocity -= normScroll * 3.1f * dt * 28f
                dripLStretchSpring.velocity += normScroll * 2.1f * dt * 28f
                dripRStretchSpring.velocity += normScroll * 1.8f * dt * 28f
                dripLAngleSpring.velocity += normScroll * 1.4f * dt * 28f
                dripRAngleSpring.velocity -= normScroll * 1.2f * dt * 28f
            }
        }
        lastScrollYPx = scrollYPx

        // 2b. Dock flight secondary wobble (squash, cowlick, drips feel dock acceleration)
        if (!dockTopDp.isNaN()) {
            if (!lastDockTopDp.isNaN()) {
                val vy = (dockTopDp - lastDockTopDp) / dt
                val ay = ((vy - dockVelDpPerSec) / dt).coerceIn(-60_000f, 60_000f)
                dockVelDpPerSec = vy
                if (abs(vy) > 8f || abs(ay) > 200f) {
                    idleQuietSec = 0f
                    if (mood == InkPetMood.Sleepy) {
                        mood = InkPetMood.Idle
                        moodTimerSec = 0f
                    }
                    squashSpring.velocity += (-ay * 0.0022f * dt).coerceIn(-1.2f, 1.2f)
                    ahogeBaseSpring.velocity += (ay * 0.0007f * dt).coerceIn(-0.5f, 0.5f)
                    ahogeTipSpring.velocity -= (ay * 0.0011f * dt).coerceIn(-0.8f, 0.8f)
                    dripLStretchSpring.velocity += (-ay * 0.0022f * dt).coerceIn(-1.0f, 1.0f)
                    dripRStretchSpring.velocity += (-ay * 0.0020f * dt).coerceIn(-0.9f, 0.9f)
                }
            }
            lastDockTopDp = dockTopDp
        }

        // 2c. Vertical inertial fling spring: shoots past the target rim into mid-air dangling on taut slime
        //     strands, then rubber-bands back -> SPLAT squash onto the rim -> cheeky "survived!" smug squint!
        val restY = if (hangTarget) INK_PET_DOCK_BELLY_SPAN_DP else 0f
        val prevY = slimeDropYSpring.value
        val flingStiff = if (flingLandingArmed) 95f else 220f
        val flingDamp = if (flingLandingArmed) 7.5f else 22f
        slimeDropYSpring.step(restY, stiffness = flingStiff, damping = flingDamp, dt = dt)
        val nowY = slimeDropYSpring.value

        val metrics = computeInkPetFlingMetrics(nowY, INK_PET_DOCK_BELLY_SPAN_DP)
        if (metrics.strandLenDp > peakFlingStrandDp) {
            peakFlingStrandDp = metrics.strandLenDp
        }
        if (flingLandingArmed) {
            idleQuietSec = 0f
            if (hangTarget) {
                if (nowY > INK_PET_DOCK_BELLY_SPAN_DP + 8f) {
                    flingPeakReached = true
                }
                // Rubber-band snap-back hit the bottom rim -> SPLAT stick + cheeky "phew, survived!" smug squint
                if (flingPeakReached && prevY > INK_PET_DOCK_BELLY_SPAN_DP + 1.2f && nowY <= INK_PET_DOCK_BELLY_SPAN_DP + 1.2f) {
                    flingLandingArmed = false
                    restInverted = true
                    slimeDropYSpring.value = INK_PET_DOCK_BELLY_SPAN_DP
                    slimeDropYSpring.velocity = 42f // tiny juicy sticky rebound against the glass underside
                    squashSpring.velocity += 6.4f
                    ahogeBaseSpring.velocity += 4.6f
                    ahogeTipSpring.velocity -= 7.8f
                    leanSpring.velocity += 2.4f
                    mood = InkPetMood.Smug
                    moodTimerSec = 0f
                }
            } else {
                if (nowY < -8f) {
                    flingPeakReached = true
                }
                // Rubber-band snap-back hit the top rim -> SPLAT stick + cheeky "phew, survived!" smug squint
                if (flingPeakReached && prevY < -1.2f && nowY >= -1.2f) {
                    flingLandingArmed = false
                    restInverted = false
                    slimeDropYSpring.value = 0f
                    slimeDropYSpring.velocity = -38f
                    squashSpring.velocity += 5.8f
                    ahogeBaseSpring.velocity -= 4.2f
                    ahogeTipSpring.velocity += 7.2f
                    leanSpring.velocity -= 2.2f
                    if (relocationLandIntoIdle) {
                        relocationLandIntoIdle = false
                        mood = InkPetMood.Idle
                        moodTimerSec = 0f
                    } else {
                        mood = InkPetMood.Smug
                        moodTimerSec = 0f
                    }
                }
            }
        } else {
            // Keep settled belly clamped on the solid glass surface (never penetrates inside the capsule)
            if (hangTarget && slimeDropYSpring.value < INK_PET_DOCK_BELLY_SPAN_DP) {
                slimeDropYSpring.value = INK_PET_DOCK_BELLY_SPAN_DP
                if (slimeDropYSpring.velocity < 0f) slimeDropYSpring.velocity *= -0.15f
            } else if (!hangTarget && slimeDropYSpring.value > 0f) {
                slimeDropYSpring.value = 0f
                if (slimeDropYSpring.velocity > 0f) slimeDropYSpring.velocity *= -0.15f
            }
        }

        // Solid body orientation only changes at landing (`restInverted`); flung slime is a liquid paint blob
        val targetInvert = if (restInverted) 1f else 0f
        invertBlend += (targetInvert - invertBlend) * (dt * 24f).coerceIn(0f, 1f)

        // Paint-splat morph: dome melts into a viscous pouch at fling start; for upright dock relocation,
        // continuously reform dome + eyes proportional to remaining strand stretch on the return stroke
        // so landing never pops abruptly in a single frame.
        val liquidTarget = when {
            !flingLandingArmed -> 0f
            !hangTarget && !restInverted && flingPeakReached ->
                ((metrics.strandLenDp - 2.5f) / 14f).coerceIn(0f, 1f)
            else -> 1f
        }
        liquidBlend += (liquidTarget - liquidBlend) * (dt * (if (liquidTarget > liquidBlend) 28f else 11f)).coerceIn(0f, 1f)
        val eyeTarget = (1f - liquidBlend * 1.15f).coerceIn(0f, 1f)
        if (eyeTarget < 0.15f) {
            eyePopSpring.step(0f, stiffness = 420f, damping = 38f, dt = dt)
        } else {
            eyePopSpring.step(eyeTarget, stiffness = 240f, damping = 15f, dt = dt)
        }

        // Wide-eyed terrified panic while flying across the glass or dangling on stretched slime strands
        val strandPanic = (metrics.strandLenDp / 16f).coerceIn(0f, 1f)
        val slidePanic = if (flingLandingArmed && nowY in 4f..(INK_PET_DOCK_BELLY_SPAN_DP - 4f)) 0.85f else 0f
        val panicTarget = maxOf(strandPanic, slidePanic, (abs(dockVelDpPerSec) / 1100f).coerceIn(0f, 1f))
        panicBlend += (panicTarget - panicBlend) * (dt * 16f).coerceIn(0f, 1f)

        // Subtle organic horizontal sway (±2.6dp) while dangling in mid-air on taut strands (zero wide side orbiting!)
        val targetSwayX = sin(elapsedSec * 15f) * strandPanic * 2.6f
        slimeSwayXDp += (targetSwayX - slimeSwayXDp) * (dt * 14f).coerceIn(0f, 1f)

        // 3. Mood lifecycle transitions
        if (!isPressedDirectly && !touchActiveNow) {
            idleQuietSec += dt
        }
        when (mood) {
            InkPetMood.Splatter -> {
                if (moodTimerSec >= 0.95f) {
                    mood = InkPetMood.Idle
                    moodTimerSec = 0f
                }
            }
            InkPetMood.Curious -> {
                if (moodTimerSec >= 1.65f) {
                    mood = InkPetMood.Idle
                    moodTimerSec = 0f
                }
            }
            InkPetMood.Smug -> {
                if (moodTimerSec >= 2.15f) {
                    mood = InkPetMood.Idle
                    moodTimerSec = 0f
                }
            }
            InkPetMood.Angry -> {
                if (moodTimerSec >= 1.25f) {
                    mood = InkPetMood.Idle
                    moodTimerSec = 0f
                    pokeStreak = 0
                }
            }
            InkPetMood.Idle -> {
                if (idleQuietSec >= INK_PET_SLEEP_IDLE_SEC && !isPressedDirectly) {
                    mood = InkPetMood.Sleepy
                    moodTimerSec = 0f
                }
            }
            InkPetMood.Sleepy -> Unit
        }

        // Smooth exponential mood blending (zero harsh cuts!)
        val blendRate = (dt * 11.5f).coerceIn(0f, 1f)
        val sleepRate = (dt * 4.2f).coerceIn(0f, 1f)
        curiousBlend += ((if (mood == InkPetMood.Curious) 1f else 0f) - curiousBlend) * blendRate
        smugBlend += ((if (mood == InkPetMood.Smug) 1f else 0f) - smugBlend) * blendRate
        angryBlend += ((if (mood == InkPetMood.Angry) 1f else 0f) - angryBlend) * (dt * 14f).coerceIn(0f, 1f)
        splatterBlend += ((if (mood == InkPetMood.Splatter) 1f else 0f) - splatterBlend) * (dt * 15f).coerceIn(0f, 1f)
        sleepyBlend += ((if (mood == InkPetMood.Sleepy) 1f else 0f) - sleepyBlend) * sleepRate

        curiousPopSpring.step(if (mood == InkPetMood.Curious) 1f else 0f, stiffness = 240f, damping = 11.5f, dt = dt)
        angryPopSpring.step(if (mood == InkPetMood.Angry) 1f else 0f, stiffness = 260f, damping = 11f, dt = dt)

        // 4. Target Gaze Computation (screen finger tracking -> brief tab glance -> organic curious look-around)
        if (tabGlanceTimerSec > 0f) {
            tabGlanceTimerSec = (tabGlanceTimerSec - dt).coerceAtLeast(0f)
        }
        if (touchActiveNow) {
            // Shortly after releasing a touch, pause briefly facing the user before resuming look-around
            idleLookSlot = 0
            saccadeOffsetX = 0f
            saccadeOffsetY = 0f
            saccadeCountdownSec = 1.15f
        } else {
            saccadeCountdownSec -= dt
            if (saccadeCountdownSec <= 0f) {
                // Organic curious look-around across all directions + direct eye contact with the user:
                // 0, 8 = straight ahead (~25% weight), 1..7 = left / right / up-left / up-right / up / down-left / down-right
                val slotsX = floatArrayOf(0.00f, -0.62f, 0.62f, -0.48f, 0.48f, 0.02f, -0.44f, 0.44f, 0.00f)
                val slotsY = floatArrayOf(0.00f, -0.05f, -0.05f, -0.50f, -0.50f, -0.54f, 0.30f, 0.30f, 0.03f)
                var nextSlot = (nextRand01() * slotsX.size).toInt().coerceIn(0, slotsX.lastIndex)
                if (nextSlot == idleLookSlot || ((nextSlot == 0 || nextSlot == 8) && (idleLookSlot == 0 || idleLookSlot == 8))) {
                    nextSlot = (nextSlot + 1 + (nextRand01() * (slotsX.size - 2)).toInt()) % slotsX.size
                }
                idleLookSlot = nextSlot
                val isCenter = nextSlot == 0 || nextSlot == 8
                val jitterX = if (isCenter) (nextRand01() - 0.5f) * 0.08f else (nextRand01() - 0.5f) * 0.16f
                val jitterY = if (isCenter) (nextRand01() - 0.5f) * 0.06f else (nextRand01() - 0.5f) * 0.14f
                saccadeOffsetX = (slotsX[nextSlot] + jitterX).coerceIn(-0.74f, 0.74f)
                saccadeOffsetY = (slotsY[nextSlot] + jitterY).coerceIn(-0.62f, 0.42f)
                saccadeCountdownSec = if (isCenter) {
                    1.35f + nextRand01() * 1.45f
                } else {
                    1.55f + nextRand01() * 1.85f
                }
            }
        }

        val targetGazeX: Float
        val targetGazeY: Float
        if (mood == InkPetMood.Sleepy) {
            targetGazeX = 0f
            targetGazeY = 0.22f
        } else if (touchActiveNow && gazeState != null && eyeCenterRootX > 0.5f) {
            val (gx, gy) = computeInkPetGazeTarget(
                touchRootX = gazeState.rootX,
                touchRootY = gazeState.rootY,
                eyeCenterRootX = eyeCenterRootX,
                eyeCenterRootY = eyeCenterRootY,
                softRadiusPx = softRadiusPx,
            )
            targetGazeX = gx
            targetGazeY = gy
        } else if (tabGlanceTimerSec > 0.001f) {
            val glanceW = (tabGlanceTimerSec / INK_PET_TAB_GLANCE_SEC).coerceIn(0f, 1f)
            val smoothGlance = glanceW * glanceW * (3f - 2f * glanceW)
            val tabLookX = (-0.56f + activeTabFraction.coerceIn(0f, 1f) * 0.44f)
            val tabLookY = 0.24f * (1f - 2f * invertBlend.coerceIn(0f, 1f))
            targetGazeX = (tabLookX * smoothGlance + saccadeOffsetX * (1f - smoothGlance)).coerceIn(-0.78f, 0.78f)
            targetGazeY = (tabLookY * smoothGlance + saccadeOffsetY * (1f - smoothGlance)).coerceIn(-0.62f, 0.68f)
        } else {
            // Untouched curious idle: smoothly look all around (left, right, up at covers, down, and straight ahead)
            targetGazeX = saccadeOffsetX
            targetGazeY = saccadeOffsetY
        }

        // Eye-jelly spring: snappy toward finger, soft organic overshoot!
        val gazeStiff = if (touchActiveNow) 230f else 92f
        val gazeDamp = if (touchActiveNow) 21f else 15f
        gazeXSpring.step(targetGazeX, stiffness = gazeStiff, damping = gazeDamp, dt = dt)
        gazeYSpring.step(targetGazeY, stiffness = gazeStiff, damping = gazeDamp, dt = dt)

        // 5. Soft-body squash, breathing & 2.5D finger-lean springs
        val targetSquash = when {
            isPressedDirectly -> 0.28f
            mood == InkPetMood.Sleepy -> 0.16f
            mood == InkPetMood.Angry -> -0.07f
            else -> 0f
        }
        squashSpring.step(targetSquash, stiffness = 210f, damping = 13.5f, dt = dt)

        val idleBreathSway = sin(elapsedSec * 1.35f) * 0.08f * (1f - sleepyBlend * 0.7f)
        val targetLean = if (mood == InkPetMood.Sleepy) {
            0.05f
        } else {
            (gazeXSpring.value * 0.55f + idleBreathSway).coerceIn(-1f, 1f)
        }
        leanSpring.step(targetLean, stiffness = 95f, damping = 11.5f, dt = dt)

        // 6. Coupled 2-stage cowlick (ahoge) pendulum driven by body lean + inertia + micro-wobble
        val ahogeTargetBase = -leanSpring.value * 0.35f +
            sleepyBlend * 0.42f -
            splatterBlend * 0.25f +
            sin(elapsedSec * 2.15f) * 0.075f
        ahogeBaseSpring.step(ahogeTargetBase, stiffness = 135f, damping = 9.2f, dt = dt)
        val ahogeTargetTip = ahogeBaseSpring.value * 1.15f -
            ahogeBaseSpring.velocity * 0.055f +
            sin(elapsedSec * 2.95f + 0.8f) * 0.08f
        ahogeTipSpring.step(ahogeTargetTip, stiffness = 105f, damping = 7.4f, dt = dt)

        // 7. Independent viscous hanging ink drips (slow oozing cycle + pendulum lag)
        val oozeL = sin(elapsedSec * 1.15f) * 0.14f + sin(elapsedSec * 0.47f + 1.2f) * 0.09f
        val oozeR = sin(elapsedSec * 1.32f + 1.9f) * 0.13f + sin(elapsedSec * 0.53f) * 0.08f
        val dripLTargetAngle = -leanSpring.value * 0.24f - leanSpring.velocity * 0.06f + sin(elapsedSec * 1.6f) * 0.05f
        val dripRTargetAngle = -leanSpring.value * 0.22f - leanSpring.velocity * 0.055f + sin(elapsedSec * 1.85f + 1.4f) * 0.05f
        dripLAngleSpring.step(dripLTargetAngle, stiffness = 88f, damping = 6.8f, dt = dt)
        dripRAngleSpring.step(dripRTargetAngle, stiffness = 96f, damping = 7.2f, dt = dt)
        dripLStretchSpring.step(oozeL - squashSpring.value * 0.35f, stiffness = 70f, damping = 7.5f, dt = dt)
        dripRStretchSpring.step(oozeR - squashSpring.value * 0.30f, stiffness = 78f, damping = 7.8f, dt = dt)

        // 8. Natural organic blink state machine (fast close 60ms, soft open 125ms, occasional double-blink)
        if (mood == InkPetMood.Splatter || mood == InkPetMood.Sleepy || mood == InkPetMood.Angry) {
            blinkClose += (0f - blinkClose) * (dt * 18f).coerceIn(0f, 1f)
            blinkPhaseSec = -1f
        } else if (blinkPhaseSec >= 0f) {
            blinkPhaseSec += dt
            val closeDur = 0.062f
            val holdDur = 0.022f
            val openDur = 0.125f
            val totalDur = closeDur + holdDur + openDur
            blinkClose = when {
                blinkPhaseSec < closeDur -> {
                    val t = blinkPhaseSec / closeDur
                    t * t
                }
                blinkPhaseSec < closeDur + holdDur -> 1f
                blinkPhaseSec < totalDur -> {
                    val t = (blinkPhaseSec - closeDur - holdDur) / openDur
                    1f - (1f - (1f - t) * (1f - t))
                }
                else -> {
                    blinkPhaseSec = -1f
                    if (doubleBlinkPending) {
                        doubleBlinkPending = false
                        blinkCountdownSec = 0.12f
                    } else {
                        blinkCountdownSec = 2.6f + nextRand01() * 3.1f
                        doubleBlinkPending = nextRand01() < 0.22f
                    }
                    0f
                }
            }
        } else {
            blinkClose = 0f
            blinkCountdownSec -= dt
            if (blinkCountdownSec <= 0f) {
                blinkPhaseSec = 0f
            }
        }

        // 9. Advance ballistic splatter droplets
        for (drop in splatterDrops) {
            if (!drop.active) continue
            drop.age += dt
            if (drop.age >= drop.maxAge) {
                drop.active = false
            } else {
                drop.dist += drop.speed * dt
                drop.speed *= (1f - 3.6f * dt).coerceAtLeast(0.4f)
            }
        }
    }
}

