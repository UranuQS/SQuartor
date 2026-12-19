package com.squartor.reader.ui.screens

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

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
private const val DESIGN_W = 100f
private const val DESIGN_H = 96.55f
private const val SEAT_Y = 66f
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

private class InkPetPathScratch {
    val domePath = Path()
    val tetherPath = Path()
    val pouchPts = FloatArray(22)
    val cowlickPath = Path()
    val dripLPath = Path()
    val dripRPath = Path()
    val spikesPath = Path()
    val leftScleraPath = Path()
    val rightScleraPath = Path()
    val lidPath = Path()
    val glossPath = Path()
    val cyanPath = Path()
    val browPath = Path()
    val zPath = Path()
    val fxPath = Path()
}

/**
 * Interactive procedural Live2D-style living manga-ink mascot perched on the Bookshelf Mini-Dock:
 * - Zero external PNGs, zero WebView, 120Hz vector soft-body & coupled pendulum physics
 * - Real-time full-screen finger gaze tracking (`LocalScreenPointerGazeState`) with true `clipPath` eye masking
 * - Press-and-hold tactile liquid squish, tap for cheeky `:3` smug smirk or ballistic ink splatter burst
 * - Reacts physically to bookshelf scrolling inertia and Mini-Dock tab switches; dozes into a sleepy puddle on idle
 */
@Composable
internal fun ShelfMiniDockInkPet(
    isLight: Boolean,
    isVisible: Boolean,
    touchEnabled: Boolean,
    reactionKey: Any,
    selectedTabIndex: Int = 0,
    tabCount: Int = 3,
    scrollYPxProvider: (() -> Float)? = null,
    hanging: Boolean = false,
    relocationEpoch: Int = 0,
    consumedRelocationEpochRef: IntArray? = null,
    relocationMovingDown: Boolean = true,
    dockTopDpProvider: (() -> Float)? = null,
    modifier: Modifier = Modifier,
) {
    val isRobolectric = remember { Build.FINGERPRINT.contains("robolectric", ignoreCase = true) }
    val view = LocalView.current
    val density = LocalDensity.current
    val gazeState = LocalScreenPointerGazeState.current

    val rig = remember {
        InkPetRigState().also {
            it.setHangTarget(hanging, snap = true)
        }
    }
    val scratch = remember { InkPetPathScratch() }
    val frameTick = remember { mutableLongStateOf(0L) }

    val petEyeCenterRootRef = remember { floatArrayOf(0f, 0f) }
    val petBaseCenterRootRef = remember { floatArrayOf(0f, 0f) }
    var initializedReaction by remember { mutableStateOf(false) }

    val activeTabFraction = if (tabCount > 1) {
        selectedTabIndex.coerceIn(0, tabCount - 1).toFloat() / (tabCount - 1).toFloat()
    } else {
        0.5f
    }

    LaunchedEffect(reactionKey) {
        if (!initializedReaction) {
            initializedReaction = true
            return@LaunchedEffect
        }
        rig.triggerTabReaction(activeTabFraction)
        frameTick.longValue += 1L
    }

    val softRadiusPx = with(density) { 118.dp.toPx() }
    val densityPxPerDp = density.density

    // Dock flies up (few books -> no waterfall header) => slime gets flung around the capsule rim and clings
    // upside-down under the dock; dock drops back => it flops back on top. Snaps when it cannot animate.
    LaunchedEffect(hanging, isRobolectric, isVisible) {
        rig.setHangTarget(hanging, snap = isRobolectric || !isVisible)
        frameTick.longValue += 1L
    }

    // Only fire an inertial vertical relocation fling when `relocationEpoch` explicitly advances
    // (i.e. Bookshelf actually switched between waterfall straddle <-> bottom Mini-Dock).
    // Tab switches (Reading/Stats/Settings -> Shelf) keep `relocationEpoch` unchanged, so pet stays calm.
    val localConsumedRelocationEpochRef = remember { intArrayOf(relocationEpoch) }
    val activeConsumedRelocationEpochRef = consumedRelocationEpochRef ?: localConsumedRelocationEpochRef
    LaunchedEffect(relocationEpoch, isVisible, isRobolectric) {
        if (!isVisible) return@LaunchedEffect
        val lastConsumed = activeConsumedRelocationEpochRef[0]
        if (relocationEpoch > lastConsumed) {
            activeConsumedRelocationEpochRef[0] = relocationEpoch
            if (!isRobolectric) {
                rig.triggerDockRelocationFling(movingDown = relocationMovingDown)
                frameTick.longValue += 1L
            }
        }
    }

    LaunchedEffect(isVisible, isRobolectric, gazeState) {
        if (!isVisible || isRobolectric) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                val dtSec = if (lastNanos == 0L) {
                    1f / 60f
                } else {
                    ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                }
                lastNanos = nowNanos
                val scrollNow = scrollYPxProvider?.invoke() ?: 0f
                // Eye position in root px: seated-box center + vertical fling offset + upright/inverted face offset
                val faceDyDp = -16f * (if (rig.restInverted) -1f else 1f)
                petEyeCenterRootRef[0] = petBaseCenterRootRef[0] + rig.slimeSwayXDp * densityPxPerDp
                petEyeCenterRootRef[1] = petBaseCenterRootRef[1] +
                    (INK_PET_SEAT_FRAC * INK_PET_HEIGHT_DP.value - INK_PET_HEIGHT_DP.value * 0.5f + faceDyDp + rig.slimeDropYSpring.value) *
                    densityPxPerDp
                rig.step(
                    dtSec = dtSec,
                    gazeState = gazeState,
                    eyeCenterRootX = petEyeCenterRootRef[0],
                    eyeCenterRootY = petEyeCenterRootRef[1],
                    softRadiusPx = softRadiusPx,
                    activeTabFraction = activeTabFraction,
                    scrollYPx = scrollNow,
                    densityPxPerDp = densityPxPerDp,
                    dockTopDp = dockTopDpProvider?.invoke() ?: Float.NaN,
                )
                frameTick.longValue = nowNanos
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = INK_PET_WIDTH_DP, height = INK_PET_HEIGHT_DP)
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                petBaseCenterRootRef[0] = pos.x + coords.size.width * 0.5f
                petBaseCenterRootRef[1] = pos.y + coords.size.height * 0.5f
            }
            .graphicsLayer {
                // Vertical inertial fling translation + flip-aware vertical center shift so hit-testing
                // stays centered on the slime whether upright on top or hanging upside-down under the dock
                @Suppress("UNUSED_VARIABLE")
                val tick = frameTick.longValue
                val flipFrac = if (rig.restInverted) 1f else 0f
                val seatDp = INK_PET_SEAT_FRAC * INK_PET_HEIGHT_DP.value
                val flipShiftDp = flipFrac * (2f * seatDp - INK_PET_HEIGHT_DP.value)
                translationX = rig.slimeSwayXDp * densityPxPerDp
                translationY = (rig.slimeDropYSpring.value + flipShiftDp) * densityPxPerDp
            }
            .semantics {
                contentDescription = "书架墨水小宠"
                role = Role.Button
            }
            .then(
                if (touchEnabled) {
                    Modifier.pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                rig.onDirectPressDown()
                                frameTick.longValue += 1L
                                tryAwaitRelease()
                                rig.onDirectPressCancelOrUp()
                                frameTick.longValue += 1L
                            },
                            onTap = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                rig.triggerPoke()
                                frameTick.longValue += 1L
                            },
                        )
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read single draw-phase invalidation ticker (0 recompositions per frame!)
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTick.longValue
            val flipFrac = if (rig.restInverted) 1f else 0f
            val seatDp = INK_PET_SEAT_FRAC * INK_PET_HEIGHT_DP.value
            val flipShiftPx = flipFrac * (2f * seatDp - INK_PET_HEIGHT_DP.value) * densityPxPerDp
            translate(top = -flipShiftPx) {
                drawLivingInkPet(
                    rig = rig,
                    scratch = scratch,
                    isLight = isLight,
                )
            }
        }
    }
}

private fun DrawScope.drawLivingInkPet(
    rig: InkPetRigState,
    scratch: InkPetPathScratch,
    isLight: Boolean,
) {
    val s = size.width / DESIGN_W
    val inkColor = if (isLight) Color(0xFF0A0B0F) else Color(0xFF0F1117)
    val scleraColor = Color(0xFFFFFFFF)
    val cyanHighlight = if (isLight) Color(0xFF22DEFF) else Color(0xFF4BEBFF)

    val t = rig.elapsedSec
    val sleepy = rig.sleepyBlend.coerceIn(0f, 1f)
    val curious = rig.curiousBlend.coerceIn(0f, 1f)
    val smug = rig.smugBlend.coerceIn(0f, 1f)
    val angry = rig.angryBlend.coerceIn(0f, 1f)
    val splatter = rig.splatterBlend.coerceIn(0f, 1f)
    val panic = rig.panicBlend.coerceIn(0f, 1f)
    val invertT = rig.invertBlend.coerceIn(0f, 1f)
    val orientSign = if (rig.restInverted) -1f else 1f // resting dome: +1 upright, -1 hanging (dome down)
    val pouchOrient = if (rig.hangTarget) -1f else 1f // liquid paint blob always flows toward its target side
    val liquid = rig.liquidBlend.coerceIn(0f, 1f)
    val pouchVis = popSmooth(0.08f, 0.72f, liquid)
    val domeVis = 1f - popSmooth(0.18f, 0.88f, liquid)
    val eyePop = rig.eyePopSpring.value.coerceIn(0f, 1.3f)

    val flingMetrics = computeInkPetFlingMetrics(rig.slimeDropYSpring.value, INK_PET_DOCK_BELLY_SPAN_DP)
    val designUnitsPerDp = DESIGN_W / INK_PET_WIDTH_DP.value
    val strandLenDesign = (flingMetrics.strandLenDp * designUnitsPerDp).coerceIn(0f, 64f)
    val stretchFrac = (flingMetrics.strandLenDp / 24f).coerceIn(0f, 1.15f)
    val alarm = maxOf(splatter, panic * 0.85f).coerceIn(0f, 1f)

    // Volume-preserving breathing + puffed simmering rage + elastic stretch on fling
    val breathWave = sin(t * (if (sleepy > 0.5f) 2.1f else if (angry > 0.4f) 7.5f else 3.1f))
    val angryPuff = angry * (0.055f + 0.025f * sin(t * 14f))
    val squashTotal = (rig.squashSpring.value + breathWave * 0.032f - stretchFrac * 0.22f - angryPuff * 0.4f).coerceIn(-0.38f, 0.40f)
    val scaleY = (1f - squashTotal * 0.72f).coerceIn(0.68f, 1.32f)
    val scaleX = (1f / sqrt(scaleY)).coerceIn(0.78f, 1.24f) * (1f + angryPuff * 0.85f)
    val angryShakeX = if (angry > 0.05f) sin(t * 38f) * 0.55f * angry else 0f
    val leanPx = rig.leanSpring.value.coerceIn(-1.2f, 1.2f) * 5.2f + angryShakeX

    // Subtle organic dome slosh wave so even resting silhouette feels like viscous liquid
    val slosh = sin(t * 2.4f) * 0.9f * (1f - sleepy * 0.5f)

    // Key dome anchors in body-local design space (0..100 x 0..96.55)
    val bodyBaseY = SEAT_Y
    val baseHalfW = (34.0f + sleepy * 6.2f - stretchFrac * 6.5f + angry * 2.4f) * scaleX
    val domeH = (40.5f - sleepy * 11.2f + stretchFrac * 4.5f + angry * 2.5f) * scaleY
    val apexX = 50f + leanPx
    val apexY = bodyBaseY - domeH
    val leftFootX = (50f - baseHalfW).coerceAtLeast(7f)
    val rightFootX = (50f + baseHalfW).coerceAtMost(93f)

    // 1. Build unified dome body path (melted flat belly + flared liquid feet + plump glossy crown)
    val domePath = scratch.domePath
    domePath.reset()
    val footLift = 4.6f * scaleY
    val shoulderY = bodyBaseY - domeH * 0.44f
    val shoulderLeftX = 50f - (28.5f + sleepy * 3.8f - stretchFrac * 4.2f) * scaleX + leanPx * 0.42f + slosh
    val shoulderRightX = 50f + (28.5f + sleepy * 3.8f - stretchFrac * 4.2f) * scaleX + leanPx * 0.42f + slosh
    val crownCtrlSpan = (22.5f + sleepy * 3.5f - stretchFrac * 2.5f) * scaleX

    domePath.moveTo(leftFootX * s, (bodyBaseY - 1.1f) * s)
    // Left melted flange flowing up into plump dome cheek
    domePath.cubicTo(
        (leftFootX + 3.2f) * s, (bodyBaseY - footLift * 0.95f) * s,
        (shoulderLeftX - 3.6f) * s, (bodyBaseY - footLift * 1.25f) * s,
        shoulderLeftX * s, shoulderY * s,
    )
    // Left shoulder up to glossy crown apex
    domePath.cubicTo(
        (shoulderLeftX + 1.8f) * s, (apexY + domeH * 0.16f) * s,
        (apexX - crownCtrlSpan) * s, apexY * s,
        apexX * s, apexY * s,
    )
    // Crown apex down to right shoulder
    domePath.cubicTo(
        (apexX + crownCtrlSpan) * s, apexY * s,
        (shoulderRightX - 1.8f) * s, (apexY + domeH * 0.16f) * s,
        shoulderRightX * s, shoulderY * s,
    )
    // Right cheek flowing out into right melted flange
    domePath.cubicTo(
        (shoulderRightX + 3.6f) * s, (bodyBaseY - footLift * 1.25f) * s,
        (rightFootX - 3.2f) * s, (bodyBaseY - footLift * 0.95f) * s,
        rightFootX * s, (bodyBaseY - 1.1f) * s,
    )
    // Rounded melted toe tips & flat belly glued onto capsule border
    domePath.cubicTo(
        (rightFootX + 0.8f) * s, (bodyBaseY + 1.4f) * s,
        (rightFootX - 4.5f) * s, (bodyBaseY + 1.8f) * s,
        (rightFootX - 9.5f) * s, (bodyBaseY + 0.8f) * s,
    )
    domePath.lineTo((leftFootX + 9.5f) * s, (bodyBaseY + 0.8f) * s)
    domePath.cubicTo(
        (leftFootX + 4.5f) * s, (bodyBaseY + 1.8f) * s,
        (leftFootX - 0.8f) * s, (bodyBaseY + 1.4f) * s,
        leftFootX * s, (bodyBaseY - 1.1f) * s,
    )
    domePath.close()

    // 1b. Liquid paint pouch: while flung, the slime melts into a faceless viscous bag stuck to the capsule rim
    //     (two stretchy waisted sides, lumpy wobbling far end) — exactly like paint splashed onto the glass edge.
    val pouchPath = scratch.tetherPath
    pouchPath.reset()
    val hasPouch = pouchVis > 0.02f
    val pouchLen = strandLenDesign + domeH * 0.94f
    val pouchYRim = SEAT_Y + strandLenDesign
    val pouchYFar = SEAT_Y - domeH * 0.94f
    val pouchCx = 50f - rig.slimeSwayXDp * designUnitsPerDp * 0.55f + leanPx * 0.4f
    val pouchHwBulb = (27.5f - stretchFrac * 4.5f).coerceAtLeast(18f) * scaleX
    if (hasPouch) {
        val link = (strandLenDesign / 5f).coerceIn(0f, 1f)
        val hwTop = (22f - stretchFrac * 5.5f).coerceAtLeast(10f) * scaleX
        val waist = (hwTop - 2f - stretchFrac * 7.5f).coerceAtLeast(5.5f)
        val wob = 0.4f + liquid
        val w1 = sin(t * 7.1f) * 1.1f * wob
        val w2 = sin(t * 5.3f + 1.7f) * 1.3f * wob
        val w3 = sin(t * 6.4f + 3.1f) * 1.2f * wob
        val w4 = sin(t * 8.2f + 4.4f) * 1.0f * wob
        val cornerY = pouchYRim + 1.2f - (1f - link) * 4.0f
        val capY = pouchYRim + 1.2f
        val pts = scratch.pouchPts
        var pi = 0
        fun put(x: Float, y: Float) {
            pts[pi++] = x
            pts[pi++] = y
        }
        put(pouchCx, capY)
        put(pouchCx + hwTop, cornerY)
        put(pouchCx + waist, pouchYRim - pouchLen * 0.30f)
        put(pouchCx + pouchHwBulb, pouchYFar + pouchLen * 0.32f)
        put(pouchCx + pouchHwBulb * 0.74f, pouchYFar + 4.0f + w4)
        put(pouchCx + pouchHwBulb * 0.24f, pouchYFar + 1.4f + w3)
        put(pouchCx - pouchHwBulb * 0.30f, pouchYFar - 0.2f + w2)
        put(pouchCx - pouchHwBulb * 0.80f, pouchYFar + 4.4f + w1)
        put(pouchCx - pouchHwBulb, pouchYFar + pouchLen * 0.32f)
        put(pouchCx - waist, pouchYRim - pouchLen * 0.30f)
        put(pouchCx - hwTop, cornerY)
        val n = 11
        for (i in 0 until n) {
            val i0 = ((i - 1 + n) % n) * 2
            val i1 = i * 2
            val i2 = ((i + 1) % n) * 2
            val i3 = ((i + 2) % n) * 2
            val c1x = pts[i1] + (pts[i2] - pts[i0]) / 6f
            val c1y = pts[i1 + 1] + (pts[i2 + 1] - pts[i0 + 1]) / 6f
            val c2x = pts[i2] - (pts[i3] - pts[i1]) / 6f
            val c2y = pts[i2 + 1] - (pts[i3 + 1] - pts[i1 + 1]) / 6f
            if (i == 0) pouchPath.moveTo(pts[i1] * s, pts[i1 + 1] * s)
            pouchPath.cubicTo(c1x * s, c1y * s, c2x * s, c2y * s, pts[i2] * s, pts[i2 + 1] * s)
        }
        pouchPath.close()
    }

    // 2. Build organic splash spikes around dome perimeter when startled (`splatter > 0.01f`)
    val spikesPath = scratch.spikesPath
    spikesPath.reset()
    if (splatter > 0.01f) {
        val centerX = apexX
        val centerY = bodyBaseY - domeH * 0.48f
        val spikeAngles = floatArrayOf(-156f, -132f, -110f, -70f, -46f, -22f)
        val spikeLengths = floatArrayOf(11.5f, 13.5f, 10.5f, 11.0f, 13.0f, 10.8f)
        for (i in spikeAngles.indices) {
            val rad = spikeAngles[i] * (PI.toFloat() / 180f)
            val wobble = sin(t * 24f + i * 1.7f) * 1.2f * splatter
            val baseR = 23.5f
            val tipR = baseR + (spikeLengths[i] + wobble) * splatter
            val halfAngle = 0.17f
            val bx1 = centerX + cos(rad - halfAngle) * (baseR - 4f)
            val by1 = centerY + sin(rad - halfAngle) * (baseR - 4f)
            val bx2 = centerX + cos(rad + halfAngle) * (baseR - 4f)
            val by2 = centerY + sin(rad + halfAngle) * (baseR - 4f)
            val tx = centerX + cos(rad) * tipR
            val ty = centerY + sin(rad) * tipR
            val midR = baseR + (tipR - baseR) * 0.42f
            val cx1 = centerX + cos(rad - 0.05f) * midR
            val cy1 = centerY + sin(rad - 0.05f) * midR
            val cx2 = centerX + cos(rad + 0.05f) * midR
            val cy2 = centerY + sin(rad + 0.05f) * midR
            spikesPath.moveTo(bx1 * s, by1 * s)
            spikesPath.quadraticTo(cx1 * s, cy1 * s, tx * s, ty * s)
            spikesPath.quadraticTo(cx2 * s, cy2 * s, bx2 * s, by2 * s)
            spikesPath.close()
        }
    }

    // 3. Build 2-stage coupled glossy cowlick (`ahoge`) path emerging seamlessly from dome apex
    val ahogeRootX = apexX + 0.8f
    val ahogeRootY = apexY + 2.6f
    val baseAng = 0.16f + rig.ahogeBaseSpring.value.coerceIn(-0.85f, 0.85f) * 0.72f
    val tipAng = baseAng + 0.52f + rig.ahogeTipSpring.value.coerceIn(-1.1f, 1.1f) * 0.65f
    val stemLen = (9.8f - sleepy * 1.4f + splatter * 2.2f + stretchFrac * 2.4f)
    val midX = ahogeRootX + sin(baseAng) * stemLen
    val midY = ahogeRootY - cos(baseAng) * stemLen
    val bulbLen = 6.2f
    val tipX = midX + sin(tipAng) * bulbLen
    val tipY = midY - cos(tipAng) * bulbLen
    val bulbR = 3.65f

    val cowlickPath = scratch.cowlickPath
    cowlickPath.reset()
    val perpBaseX = cos(baseAng)
    val perpBaseY = sin(baseAng)
    val perpTipX = cos(tipAng)
    val perpTipY = sin(tipAng)
    val rootHalf = 4.2f
    val midHalf = 1.65f
    cowlickPath.moveTo((ahogeRootX - perpBaseX * rootHalf) * s, (ahogeRootY - perpBaseY * rootHalf) * s)
    cowlickPath.cubicTo(
        (ahogeRootX - perpBaseX * 1.8f + sin(baseAng) * 3.5f) * s,
        (ahogeRootY - perpBaseY * 1.8f - cos(baseAng) * 3.5f) * s,
        (midX - perpBaseX * midHalf) * s,
        (midY - perpBaseY * midHalf) * s,
        (tipX - perpTipX * bulbR * 0.88f) * s,
        (tipY - perpTipY * bulbR * 0.88f) * s,
    )
    // Plump glossy teardrop cap at tip
    cowlickPath.cubicTo(
        (tipX - perpTipX * bulbR * 0.45f + sin(tipAng) * bulbR * 1.35f) * s,
        (tipY - perpTipY * bulbR * 0.45f - cos(tipAng) * bulbR * 1.35f) * s,
        (tipX + perpTipX * bulbR * 1.05f + sin(tipAng) * bulbR * 1.05f) * s,
        (tipY + perpTipY * bulbR * 1.05f - cos(tipAng) * bulbR * 1.05f) * s,
        (tipX + perpTipX * bulbR * 0.92f) * s,
        (tipY + perpTipY * bulbR * 0.92f) * s,
    )
    cowlickPath.cubicTo(
        (midX + perpBaseX * midHalf * 1.1f) * s,
        (midY + perpBaseY * midHalf * 1.1f) * s,
        (ahogeRootX + perpBaseX * 2.1f + sin(baseAng) * 3.0f) * s,
        (ahogeRootY + perpBaseY * 2.1f - cos(baseAng) * 3.0f) * s,
        (ahogeRootX + perpBaseX * rootHalf) * s,
        (ahogeRootY + perpBaseY * rootHalf) * s,
    )
    cowlickPath.close()

    // 4. Build independent hanging viscous ink drips (`dripL` & `dripR`) — tucked short while mid-air on strands
    val dripHideFactor = (1f - invertT * 0.30f) * (1f - stretchFrac * 0.55f).coerceIn(0.30f, 1f)
    val dripLRootX = 50f - (18.2f + sleepy * 2.0f) * scaleX
    val dripLLen = (16.5f + rig.dripLStretchSpring.value.coerceIn(-0.45f, 0.75f) * 5.2f + splatter * 2.5f) * dripHideFactor
    val dripLAng = rig.dripLAngleSpring.value.coerceIn(-0.6f, 0.6f) * 0.48f - stretchFrac * 0.26f
    val dripLCurl = smug * 5.8f
    val dripLTip = buildViscousDripPath(
        path = scratch.dripLPath,
        rootX = dripLRootX,
        rootY = SEAT_Y - 1.4f,
        rootHalfW = 7.4f,
        neckHalfW = 2.05f,
        bulbRadius = 3.15f,
        length = dripLLen,
        angleRad = dripLAng,
        curlX = dripLCurl,
        s = s,
    )

    val dripRRootX = 50f + (18.2f + sleepy * 2.0f) * scaleX
    val dripRLen = (12.6f + rig.dripRStretchSpring.value.coerceIn(-0.45f, 0.75f) * 4.4f + splatter * 2.0f) * dripHideFactor
    val dripRAng = rig.dripRAngleSpring.value.coerceIn(-0.6f, 0.6f) * 0.45f + stretchFrac * 0.24f
    val dripRTip = buildViscousDripPath(
        path = scratch.dripRPath,
        rootX = dripRRootX,
        rootY = SEAT_Y - 1.4f,
        rootHalfW = 6.6f,
        neckHalfW = 1.85f,
        bulbRadius = 2.75f,
        length = dripRLen,
        angleRad = dripRAng,
        curlX = -smug * 1.4f,
        s = s,
    )

    val seatPivot = Offset(50f * s, SEAT_Y * s)
    val layerBounds = Rect(-size.width, -size.height * 2f, size.width * 2f, size.height * 3f)

    // Liquid paint pouch (target orientation): faceless, no cowlick, no drips — pure splashed ink
    if (hasPouch) {
        val pouchLayered = pouchVis < 0.995f
        if (pouchLayered) {
            drawContext.canvas.saveLayer(layerBounds, Paint().apply { alpha = pouchVis })
        }
        scale(scaleX = 1f, scaleY = pouchOrient, pivot = seatPivot) {
            if (!isLight) {
                val haloColor = Color(0xFFBFD4FF)
                val haloWidths = floatArrayOf(9.5f, 6.8f, 4.4f)
                val haloAlphas = floatArrayOf(0.035f, 0.055f, 0.085f)
                for (i in haloWidths.indices) {
                    drawPath(
                        pouchPath,
                        color = haloColor.copy(alpha = haloAlphas[i]),
                        style = Stroke(width = haloWidths[i] * s, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
            // Pure flat splashed ink: no gloss streak, no face, nothing white while it is liquid
            drawPath(pouchPath, color = inkColor, style = Fill)
        }
        if (pouchLayered) {
            drawContext.canvas.restore()
        }
    }

    // Solid dome slime (resting orientation) fades out as it melts into the paint pouch and re-forms on landing
    val domeLayered = domeVis < 0.995f
    if (domeLayered) {
        drawContext.canvas.saveLayer(layerBounds, Paint().apply { alpha = domeVis })
    }

    // Vertical mirror across the belly contact plane (ZERO sideways rotation; specular stays on upper-left!)
    scale(scaleX = 1f, scaleY = orientSign, pivot = seatPivot) {
        // 5. Subtle contact shadow directly against the Liquid Glass rim (fades out while dangling in mid-air)
        val contactAlpha = (1f - stretchFrac * 1.5f).coerceIn(0f, 1f)
        if (contactAlpha > 0.02f) {
            drawOval(
                color = Color.Black.copy(alpha = (if (isLight) 0.14f else 0.28f) * contactAlpha),
                topLeft = Offset((leftFootX + 3f) * s, (SEAT_Y - 0.8f) * s),
                size = androidx.compose.ui.geometry.Size(
                    width = ((rightFootX - leftFootX - 6f).coerceAtLeast(10f)) * s,
                    height = 4.0f * s,
                ),
            )
        }

        // 6. Dark Mode: feathered ambient halo (zero hard outline, painter's order prevents internal seams)
        if (!isLight) {
            val haloColor = Color(0xFFBFD4FF)
            val haloWidths = floatArrayOf(9.5f, 6.8f, 4.4f)
            val haloAlphas = floatArrayOf(0.035f, 0.055f, 0.085f)
            for (i in haloWidths.indices) {
                val haloStroke = Stroke(width = haloWidths[i] * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val c = haloColor.copy(alpha = haloAlphas[i])
                drawPath(cowlickPath, color = c, style = haloStroke)
                drawPath(scratch.dripLPath, color = c, style = haloStroke)
                drawPath(scratch.dripRPath, color = c, style = haloStroke)
                if (splatter > 0.01f) {
                    drawPath(spikesPath, color = c, style = haloStroke)
                }
                drawPath(domePath, color = c, style = haloStroke)
            }
        }

        // 7. Unified glossy sumi-ink fill pass (covers all inner stroke seams cleanly!)
        drawPath(cowlickPath, color = inkColor, style = Fill)
        drawPath(scratch.dripLPath, color = inkColor, style = Fill)
        drawPath(scratch.dripRPath, color = inkColor, style = Fill)
        if (splatter > 0.01f) {
            drawPath(spikesPath, color = inkColor, style = Fill)
        }
        drawPath(domePath, color = inkColor, style = Fill)

        // 8. Glossy wet-ink specular highlights (upper-left dome crescent + dot, cyan cowlick gleam, drip dots)
        val glossPath = scratch.glossPath
        glossPath.reset()
        val gx1 = apexX - 18.8f * scaleX
        val gy1 = apexY + domeH * 0.22f
        val gx2 = apexX - 10.2f * scaleX
        val gy2 = apexY + domeH * 0.075f
        glossPath.moveTo(gx1 * s, gy1 * s)
        glossPath.quadraticTo(
            (apexX - 15.8f * scaleX) * s,
            (apexY + domeH * 0.10f) * s,
            gx2 * s,
            gy2 * s,
        )
        drawPath(
            path = glossPath,
            color = scleraColor.copy(alpha = 0.94f),
            style = Stroke(width = 2.65f * s, cap = StrokeCap.Round),
        )
        drawCircle(
            color = scleraColor.copy(alpha = 0.92f),
            radius = 1.45f * s,
            center = Offset((apexX - 22.0f * scaleX) * s, (apexY + domeH * 0.31f) * s),
        )

        // Signature cyan highlight nestled inside the curved cowlick bulb
        val cyanPath = scratch.cyanPath
        cyanPath.reset()
        val cyShiftX = sin(tipAng) * 0.55f - perpTipX * 0.35f
        val cyShiftY = -cos(tipAng) * 0.55f - perpTipY * 0.35f
        cyanPath.moveTo(
            (tipX - perpTipX * 1.4f + cyShiftX) * s,
            (tipY - perpTipY * 1.4f + cyShiftY) * s,
        )
        cyanPath.quadraticTo(
            (tipX + sin(tipAng) * 1.85f) * s,
            (tipY - cos(tipAng) * 1.85f) * s,
            (tipX + perpTipX * 1.35f + sin(tipAng) * 0.65f) * s,
            (tipY + perpTipY * 1.35f - cos(tipAng) * 0.65f) * s,
        )
        drawPath(
            path = cyanPath,
            color = cyanHighlight,
            style = Stroke(width = 1.95f * s, cap = StrokeCap.Round),
        )

        // Tiny vertical white specular highlights inside both dangling ink drop bulbs
        drawLine(
            color = scleraColor.copy(alpha = 0.88f),
            start = Offset((dripLTip.x - 0.55f) * s, (dripLTip.y - 1.4f) * s),
            end = Offset((dripLTip.x - 0.35f) * s, (dripLTip.y + 1.0f) * s),
            strokeWidth = 1.15f * s,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = scleraColor.copy(alpha = 0.85f),
            start = Offset((dripRTip.x - 0.45f) * s, (dripRTip.y - 1.15f) * s),
            end = Offset((dripRTip.x - 0.25f) * s, (dripRTip.y + 0.85f) * s),
            strokeWidth = 1.05f * s,
            cap = StrokeCap.Round,
        )

        if (splatter > 0.05f) {
            // Comic motion ticks (`//`) beside the whipped cowlick
            val tickColor = if (isLight) inkColor.copy(alpha = splatter * 0.85f) else scleraColor.copy(alpha = splatter * 0.80f)
            drawLine(
                color = tickColor,
                start = Offset((midX - 6.5f) * s, (midY - 3.5f) * s),
                end = Offset((midX - 8.5f) * s, (midY + 2.2f) * s),
                strokeWidth = 1.45f * s,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = tickColor,
                start = Offset((midX - 10.0f) * s, (midY - 1.5f) * s),
                end = Offset((midX - 11.4f) * s, (midY + 3.0f) * s),
                strokeWidth = 1.25f * s,
                cap = StrokeCap.Round,
            )
        }
    }
    if (domeLayered) {
        drawContext.canvas.restore()
    }

    // 9. Upright Live2D Clipped Eyes: anchored inside the upright OR upside-down dome so the face NEVER flips
    //    upside-down while dangling or hanging under the dock, and keeps tracking your finger seamlessly!
    val gx = rig.gazeXSpring.value.coerceIn(-1.1f, 1.1f)
    val gy = rig.gazeYSpring.value.coerceIn(-1.1f, 1.1f)
    val worldFaceCenterX = 50f + leanPx * 0.62f + gx * 3.8f * (1f - sleepy * 0.7f)
    val eyeCenterY = SEAT_Y - orientSign * (domeH * 0.40f - sleepy * 2.8f + splatter * 1.2f) + gy * 2.4f * (1f - sleepy * 0.7f)
    val eyeSpacing = (11.2f + alarm * 0.9f) * scaleX
    val leftEyeX = worldFaceCenterX - eyeSpacing
    val rightEyeX = worldFaceCenterX + eyeSpacing

    val baseRx = (8.3f + alarm * 1.45f) * scaleX * eyePop
    val baseRy = (8.7f + alarm * 1.55f - sleepy * 1.6f) * scaleY * eyePop
    val leftRx = baseRx * (1f - gx * 0.055f)
    val rightRx = baseRx * (1f + gx * 0.055f)

    // Pinpoint wide-eyed panic when woken from sleep (`splatter`) / flung (`panic`), slightly pouty glare when `angry`
    val pupilScale = (1f - maxOf(splatter * 0.62f, panic * 0.52f, angry * 0.06f)).coerceIn(0.32f, 1.05f)
    val trembleAmp = maxOf(splatter, panic * 0.82f, angry * 0.18f)
    val trembleX = if (trembleAmp > 0.05f) sin(t * 62f) * 0.95f * trembleAmp else 0f
    val trembleY = if (trembleAmp > 0.05f) cos(t * 53f) * 0.85f * trembleAmp else 0f

    if (eyePop > 0.04f) drawClippedEye(
        scleraPath = scratch.leftScleraPath,
        lidPath = scratch.lidPath,
        cx = leftEyeX,
        cy = eyeCenterY,
        rx = leftRx,
        ry = baseRy,
        gazeX = gx,
        gazeY = gy,
        pupilRadius = 4.25f * pupilScale * eyePop,
        trembleX = trembleX,
        trembleY = trembleY,
        blinkClose = rig.blinkClose,
        smug = smug,
        angry = angry,
        sleepy = sleepy,
        isLeftEye = true,
        scleraColor = scleraColor,
        inkColor = inkColor,
        s = s,
    )
    if (eyePop > 0.04f) drawClippedEye(
        scleraPath = scratch.rightScleraPath,
        lidPath = scratch.lidPath,
        cx = rightEyeX,
        cy = eyeCenterY,
        rx = rightRx,
        ry = baseRy,
        gazeX = gx,
        gazeY = gy,
        pupilRadius = 4.25f * pupilScale * eyePop,
        trembleX = -trembleX,
        trembleY = trembleY,
        blinkClose = rig.blinkClose,
        smug = smug,
        angry = angry,
        sleepy = sleepy,
        isLeftEye = false,
        scleraColor = scleraColor,
        inkColor = inkColor,
        s = s,
    )

    // 10. Upright Mood Accents (mouthless by design):
    //     - Smug: cheeky raised arch brow
    //     - Angry: sharp slanted furrowed brows (`\ /`) + detached crimson-tinted ink `💢` + boiling ink bubbles
    //     - Curious: detached viscous black `?` droplet beside the pet
    //     - Sleepy: cozy lower-lid creases + upright `Zzz`
    if (smug > 0.04f && eyePop > 0.08f) {
        val browAlpha = smug.coerceIn(0f, 1f) * eyePop.coerceAtMost(1f)
        val browPath = scratch.browPath
        // Left brow: cheeky downward inward angle
        browPath.reset()
        browPath.moveTo((leftEyeX - 4.2f) * s, (eyeCenterY - baseRy * 0.78f) * s)
        browPath.quadraticTo(
            (leftEyeX + 0.5f) * s,
            (eyeCenterY - baseRy * 0.62f) * s,
            (leftEyeX + 4.8f) * s,
            (eyeCenterY - baseRy * 0.44f) * s,
        )
        drawPath(
            path = browPath,
            color = scleraColor.copy(alpha = browAlpha),
            style = Stroke(width = 1.65f * s, cap = StrokeCap.Round),
        )
        // Right brow: playfully arched higher
        browPath.reset()
        browPath.moveTo((rightEyeX - 4.5f) * s, (eyeCenterY - baseRy * 0.78f) * s)
        browPath.quadraticTo(
            (rightEyeX + 0.4f) * s,
            (eyeCenterY - baseRy * 1.18f) * s,
            (rightEyeX + 4.4f) * s,
            (eyeCenterY - baseRy * 0.72f) * s,
        )
        drawPath(
            path = browPath,
            color = scleraColor.copy(alpha = browAlpha),
            style = Stroke(width = 1.65f * s, cap = StrokeCap.Round),
        )
    }

    if (angry > 0.04f && eyePop > 0.08f) {
        val browAlpha = angry.coerceIn(0f, 1f) * eyePop.coerceAtMost(1f) * 0.90f
        val browPath = scratch.browPath
        // Cute softly curved grumpy chibi brows tucked gently above the pouty lids (no harsh razor sticks)
        browPath.reset()
        browPath.moveTo((leftEyeX - 4.0f) * s, (eyeCenterY - baseRy * 0.78f) * s)
        browPath.quadraticTo(
            (leftEyeX + 0.5f) * s,
            (eyeCenterY - baseRy * 0.70f) * s,
            (leftEyeX + 4.2f) * s,
            (eyeCenterY - baseRy * 0.42f) * s,
        )
        drawPath(
            path = browPath,
            color = scleraColor.copy(alpha = browAlpha),
            style = Stroke(width = 1.55f * s, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        browPath.reset()
        browPath.moveTo((rightEyeX + 4.0f) * s, (eyeCenterY - baseRy * 0.78f) * s)
        browPath.quadraticTo(
            (rightEyeX - 0.5f) * s,
            (eyeCenterY - baseRy * 0.70f) * s,
            (rightEyeX - 4.2f) * s,
            (eyeCenterY - baseRy * 0.42f) * s,
        )
        drawPath(
            path = browPath,
            color = scleraColor.copy(alpha = browAlpha),
            style = Stroke(width = 1.55f * s, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    // 10b. Detached Viscous Ink `?` (Single Poke / Curious) — floats off top-right (or bottom-right when hanging)
    val qScale = rig.curiousPopSpring.value.coerceIn(0f, 1.35f)
    if (qScale > 0.04f && !flingMetrics.strandLenDp.let { it > 4f }) {
        val qFade = (curious * 1.35f).coerceIn(0f, 1f) * qScale.coerceAtMost(1f)
        val qBob = sin(t * 5.2f) * 1.4f
        val qPivotX = 95f + leanPx * 0.4f
        val qPivotY = SEAT_Y - orientSign * 38f + qBob
        val qTilt = 7f + sin(t * 4.4f) * 4f
        rotate(degrees = qTilt, pivot = Offset(qPivotX * s, qPivotY * s)) {
            scale(scaleX = qScale, scaleY = qScale, pivot = Offset(qPivotX * s, qPivotY * s)) {
                val fx = scratch.fxPath
                fx.reset()
                // Plump viscous ink `?` hook
                fx.moveTo((qPivotX - 4.4f) * s, (qPivotY - 6.8f) * s)
                fx.cubicTo(
                    (qPivotX - 4.8f) * s, (qPivotY - 13.8f) * s,
                    (qPivotX + 6.6f) * s, (qPivotY - 13.6f) * s,
                    (qPivotX + 5.4f) * s, (qPivotY - 6.6f) * s,
                )
                fx.cubicTo(
                    (qPivotX + 4.8f) * s, (qPivotY - 2.6f) * s,
                    (qPivotX + 0.2f) * s, (qPivotY - 1.8f) * s,
                    (qPivotX + 0.2f) * s, (qPivotY + 2.4f) * s,
                )
                val qDotY = qPivotY + 7.2f
                if (!isLight) {
                    val haloColor = Color(0xFFBFD4FF)
                    val qHaloWidths = floatArrayOf(7.2f, 5.4f)
                    val qHaloAlphas = floatArrayOf(0.05f * qFade, 0.09f * qFade)
                    for (hi in qHaloWidths.indices) {
                        drawPath(
                            path = fx,
                            color = haloColor.copy(alpha = qHaloAlphas[hi]),
                            style = Stroke(width = qHaloWidths[hi] * s, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                        drawCircle(
                            color = haloColor.copy(alpha = qHaloAlphas[hi]),
                            radius = (2.15f + (qHaloWidths[hi] - 3.3f) * 0.5f) * s,
                            center = Offset((qPivotX + 0.2f) * s, qDotY * s),
                        )
                    }
                }
                drawPath(
                    path = fx,
                    color = inkColor.copy(alpha = qFade),
                    style = Stroke(width = 3.5f * s, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawCircle(
                    color = inkColor.copy(alpha = qFade),
                    radius = 2.15f * s,
                    center = Offset((qPivotX + 0.2f) * s, qDotY * s),
                )
            }
        }
    }

    // 10c. Detached Cross-Vein Anger Mark `💢` (Ink-Black with Subtle Dark-Crimson Glow) + Boiling Ink Bubbles
    val aScale = rig.angryPopSpring.value.coerceIn(0f, 1.35f)
    if (aScale > 0.04f && !flingMetrics.strandLenDp.let { it > 4f }) {
        val aFade = (angry * 1.4f).coerceIn(0f, 1f) * aScale.coerceAtMost(1f)
        val aPulse = aScale * (1f + 0.14f * abs(sin(t * 14f)))
        val aPivotX = 95f + leanPx * 0.35f
        val aPivotY = SEAT_Y - orientSign * 37f
        val crimsonInk = if (isLight) Color(0xFF1A070B) else Color(0xFF21080E)
        val crimsonGlow = if (isLight) Color(0xFF6B101E) else Color(0xFF841323)

        rotate(degrees = 12f + sin(t * 14f) * 2.5f, pivot = Offset(aPivotX * s, aPivotY * s)) {
            scale(scaleX = aPulse, scaleY = aPulse, pivot = Offset(aPivotX * s, aPivotY * s)) {
                val fx = scratch.fxPath
                fx.reset()
                val g = 2.4f
                val arm = 6.2f
                val bend = 1.9f
                // Four rounded manga cross-vein corners forming `💢`
                for (sx in floatArrayOf(-1f, 1f)) {
                    for (sy in floatArrayOf(-1f, 1f)) {
                        fx.moveTo((aPivotX + sx * arm) * s, (aPivotY + sy * g) * s)
                        fx.quadraticTo(
                            (aPivotX + sx * bend) * s,
                            (aPivotY + sy * bend) * s,
                            (aPivotX + sx * g) * s,
                            (aPivotY + sy * arm) * s,
                        )
                    }
                }
                if (!isLight) {
                    drawPath(
                        path = fx,
                        color = crimsonGlow.copy(alpha = 0.14f * aFade),
                        style = Stroke(width = 5.6f * s, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
                drawPath(
                    path = fx,
                    color = crimsonInk.copy(alpha = aFade),
                    style = Stroke(width = 3.2f * s, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                // Subtle dark-crimson undertone nestled inside ink-black strokes (not bright red)
                drawPath(
                    path = fx,
                    color = crimsonGlow.copy(alpha = (if (isLight) 0.24f else 0.30f) * aFade),
                    style = Stroke(width = 1.25f * s, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }

        // 2 boiling ink droplets bubbling up from the simmering head
        for (bi in 0 until 2) {
            val cycle = ((t * 1.45f + bi * 0.5f) % 1f)
            val bAlpha = sin(cycle * PI.toFloat()).coerceIn(0f, 1f) * aFade
            if (bAlpha > 0.05f) {
                val bx = 50f + leanPx + (if (bi == 0) -24f else 22f) + sin(cycle * 8f) * 1.8f
                val by = SEAT_Y - orientSign * (domeH + 4f + cycle * 15f)
                val br = (2.3f - cycle * 0.9f).coerceAtLeast(0.8f) * s
                if (!isLight) {
                    drawCircle(
                        color = crimsonGlow.copy(alpha = 0.16f * bAlpha),
                        radius = br + 1.4f * s,
                        center = Offset(bx * s, by * s),
                    )
                }
                drawCircle(
                    color = crimsonInk.copy(alpha = bAlpha),
                    radius = br,
                    center = Offset(bx * s, by * s),
                )
            }
        }
    }

    if (sleepy > 0.10f) {
        // Subtle crisp white lower-eyelid pouch creases (matching cozy sleepy expression)
        val creaseAlpha = sleepy * 0.85f * eyePop.coerceAtMost(1f)
        val browPath = scratch.browPath
        for (ex in floatArrayOf(leftEyeX, rightEyeX)) {
            browPath.reset()
            browPath.moveTo((ex - 5.2f) * s, (eyeCenterY + baseRy * 0.42f) * s)
            browPath.quadraticTo(
                ex * s,
                (eyeCenterY + baseRy * 0.82f) * s,
                (ex + 5.2f) * s,
                (eyeCenterY + baseRy * 0.42f) * s,
            )
            drawPath(
                path = browPath,
                color = scleraColor.copy(alpha = creaseAlpha),
                style = Stroke(width = 1.1f * s, cap = StrokeCap.Round),
            )
        }

        // Animated upright floating `Zzz` drifting lazily up-right from the face
        val zColor = if (isLight) inkColor else Color(0xFFEAF2FF)
        for (i in 0 until 2) {
            val cycle = ((t * 0.42f + i * 0.5f) % 1f)
            val zAlpha = sin(cycle * PI.toFloat()).coerceIn(0f, 1f) * sleepy * 0.88f
            if (zAlpha > 0.04f) {
                val zx = worldFaceCenterX + 18.5f + cycle * 11.5f + sin(cycle * 6f) * 1.4f
                val zy = eyeCenterY - 12.5f - cycle * 16.5f
                val zSize = (3.4f + cycle * 2.4f) * s
                val zPath = scratch.zPath
                zPath.reset()
                zPath.moveTo(zx * s - zSize * 0.5f, zy * s - zSize * 0.5f)
                zPath.lineTo(zx * s + zSize * 0.5f, zy * s - zSize * 0.5f)
                zPath.lineTo(zx * s - zSize * 0.5f, zy * s + zSize * 0.5f)
                zPath.lineTo(zx * s + zSize * 0.5f, zy * s + zSize * 0.5f)
                drawPath(
                    path = zPath,
                    color = zColor.copy(alpha = zAlpha),
                    style = Stroke(width = 1.55f * s, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }

    // 11. Dynamic Ballistic Flying Ink Splatter Droplets (radiating from live dome center!)
    val burstCenterX = 50f + leanPx
    val burstCenterY = SEAT_Y - orientSign * (domeH * 0.48f)
    for (drop in rig.splatterDrops) {
        if (!drop.active) continue
        val lifeFrac = (drop.age / drop.maxAge).coerceIn(0f, 1f)
        val env = if (lifeFrac < 0.18f) lifeFrac / 0.18f else (1f - (lifeFrac - 0.18f) / 0.82f)
        val rScale = env.coerceIn(0f, 1f)
        if (rScale <= 0.05f) continue
        val radius = drop.baseRadius + drop.dist
        val dx = burstCenterX + cos(drop.angleRad) * radius
        val dy = burstCenterY + sin(drop.angleRad) * radius + drop.age * drop.age * 16f
        val deg = drop.angleRad * (180f / PI.toFloat())
        val dropW = drop.size * 1.65f * rScale * s
        val dropH = drop.size * 0.92f * rScale * s
        rotate(degrees = deg, pivot = Offset(dx * s, dy * s)) {
            if (!isLight) {
                drawOval(
                    color = Color(0xFFBFD4FF).copy(alpha = 0.07f * rScale),
                    topLeft = Offset(dx * s - dropW * 0.5f - 1.6f * s, dy * s - dropH * 0.5f - 1.6f * s),
                    size = androidx.compose.ui.geometry.Size(dropW + 3.2f * s, dropH + 3.2f * s),
                )
            }
            drawOval(
                color = inkColor.copy(alpha = rScale),
                topLeft = Offset(dx * s - dropW * 0.5f, dy * s - dropH * 0.5f),
                size = androidx.compose.ui.geometry.Size(dropW, dropH),
            )
        }
    }
}

private fun popSmooth(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun buildViscousDripPath(
    path: Path,
    rootX: Float,
    rootY: Float,
    rootHalfW: Float,
    neckHalfW: Float,
    bulbRadius: Float,
    length: Float,
    angleRad: Float,
    curlX: Float,
    s: Float,
): Offset {
    path.reset()
    val sinA = sin(angleRad)
    val cosA = cos(angleRad)
    val tipX = rootX + sinA * length + curlX
    val tipY = rootY + cosA * length
    val midX = rootX + sinA * (length * 0.56f) + curlX * 0.28f
    val midY = rootY + cosA * (length * 0.56f)
    val dirAngle = atan2((tipX - midX), (tipY - midY))
    val perpX = cos(dirAngle)
    val perpY = -sin(dirAngle)

    path.moveTo((rootX - rootHalfW) * s, rootY * s)
    // Concave liquid fillet flowing down into narrow viscous neck
    path.cubicTo(
        (rootX - rootHalfW * 0.35f) * s, (rootY + length * 0.22f) * s,
        (midX - neckHalfW * 1.15f) * s, (midY - length * 0.12f) * s,
        (midX - neckHalfW) * s, midY * s,
    )
    // Neck widening into plump hanging bulb
    path.cubicTo(
        (midX - neckHalfW * 0.9f) * s, (midY + length * 0.22f) * s,
        (tipX - perpX * bulbRadius * 1.1f) * s, (tipY - bulbRadius * 0.45f) * s,
        (tipX - perpX * bulbRadius * 0.95f) * s, (tipY + perpY * bulbRadius * 0.95f) * s,
    )
    // Bottom rounded drop arc
    path.cubicTo(
        (tipX - perpX * bulbRadius * 0.5f) * s, (tipY + bulbRadius * 1.32f) * s,
        (tipX + perpX * bulbRadius * 0.5f) * s, (tipY + bulbRadius * 1.32f) * s,
        (tipX + perpX * bulbRadius * 0.95f) * s, (tipY - perpY * bulbRadius * 0.95f) * s,
    )
    // Back up right side into concave right root fillet
    path.cubicTo(
        (tipX + perpX * bulbRadius * 1.1f) * s, (tipY - bulbRadius * 0.45f) * s,
        (midX + neckHalfW * 0.9f) * s, (midY + length * 0.22f) * s,
        (midX + neckHalfW) * s, midY * s,
    )
    path.cubicTo(
        (midX + neckHalfW * 1.15f) * s, (midY - length * 0.12f) * s,
        (rootX + rootHalfW * 0.35f) * s, (rootY + length * 0.22f) * s,
        (rootX + rootHalfW) * s, rootY * s,
    )
    path.close()
    return Offset(tipX, tipY)
}

private fun DrawScope.drawClippedEye(
    scleraPath: Path,
    lidPath: Path,
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    gazeX: Float,
    gazeY: Float,
    pupilRadius: Float,
    trembleX: Float,
    trembleY: Float,
    blinkClose: Float,
    smug: Float,
    angry: Float,
    sleepy: Float,
    isLeftEye: Boolean,
    scleraColor: Color,
    inkColor: Color,
    s: Float,
) {
    scleraPath.reset()
    scleraPath.addOval(
        Rect(
            left = (cx - rx) * s,
            top = (cy - ry) * s,
            right = (cx + rx) * s,
            bottom = (cy + ry) * s,
        ),
    )
    drawPath(scleraPath, color = scleraColor, style = Fill)

    clipPath(scleraPath) {
        // Pupil sliding freely inside the visible open sclera aperture (clamped against lowered
        // mood eyelids and upper rim so upward gaze never swallows the pupils into the black crown)
        val maxTravelX = (rx - pupilRadius + 0.25f).coerceAtLeast(1.2f)
        val px = cx + gazeX * maxTravelX + trembleX
        val py = computeInkPetClampedPupilCenterY(
            cy = cy,
            ry = ry,
            gazeY = gazeY,
            pupilRadius = pupilRadius,
            trembleY = trembleY,
            smug = smug,
            angry = angry,
            sleepy = sleepy,
        )
        drawCircle(
            color = inkColor,
            radius = pupilRadius * s,
            center = Offset(px * s, py * s),
        )
    }

    // Eyelids drawn OUTSIDE `clipPath(scleraPath)` (padded ~1.4u beyond the oval edge in `inkColor`) so
    // anti-aliased sclera edge pixels under closed/half-lids are completely covered with ZERO white hairline ring!
    val upperCover = maxOf(
        blinkClose.coerceIn(0f, 1f),
        smug * 0.45f,
        angry * 0.40f,
        sleepy * 0.64f,
    )
    if (upperCover > 0.008f) {
        val lidBottomBase = (cy - ry) + (2f * ry) * upperCover
        // Soft chibi pouty slant for angry (`0.23 * ry`) rather than harsh razor eyes
        val slant = (smug * 2.1f + angry * (ry * 0.23f)) * (if (isLeftEye) 1f else -1f)
        val leftLidY = lidBottomBase - slant
        val rightLidY = lidBottomBase + slant
        val archDip = (blinkClose * 2.2f + sleepy * 2.6f - smug * 0.8f - angry * 0.6f)
        lidPath.reset()
        lidPath.moveTo((cx - rx - 1.5f) * s, (cy - ry - 1.5f) * s)
        lidPath.lineTo((cx + rx + 1.5f) * s, (cy - ry - 1.5f) * s)
        lidPath.lineTo((cx + rx + 1.5f) * s, rightLidY * s)
        lidPath.quadraticTo(
            cx * s,
            (lidBottomBase + archDip) * s,
            (cx - rx - 1.5f) * s,
            leftLidY * s,
        )
        lidPath.close()
        drawPath(lidPath, color = inkColor, style = Fill)
    }

    val lowerCover = maxOf(
        blinkClose * 0.16f,
        sleepy * 0.22f,
        angry * 0.24f,
    )
    if (lowerCover > 0.008f) {
        val lidTop = (cy + ry) - (2f * ry) * lowerCover
        lidPath.reset()
        lidPath.moveTo((cx - rx - 1.5f) * s, (cy + ry + 1.5f) * s)
        lidPath.lineTo((cx + rx + 1.5f) * s, (cy + ry + 1.5f) * s)
        lidPath.lineTo((cx + rx + 1.5f) * s, (lidTop + 1.5f) * s)
        lidPath.quadraticTo(
            cx * s,
            (lidTop - 1.4f) * s,
            (cx - rx - 1.5f) * s,
            (lidTop + 1.5f) * s,
        )
        lidPath.close()
        drawPath(lidPath, color = inkColor, style = Fill)
    }
}
