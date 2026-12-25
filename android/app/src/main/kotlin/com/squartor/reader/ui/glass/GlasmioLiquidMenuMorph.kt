/*
 * Liquid menu morph physics and continuous-corner SDF distance field ported from
 * NEORUAA/Glasmio (`LiquidMenuMorphMotion.kt` and `LiquidMenuContour.kt`).
 * Copyright Glasmio contributors.
 * Licensed under the Apache License, Version 2.0:
 * https://github.com/NEORUAA/Glasmio
 */
package com.squartor.reader.ui.glass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Physical geometry in overlay-local coordinates; the shader joins both lobes into one field. */
internal data class GlasmioLiquidMenuMorphFrame(
    val bounds: Rect,
    val radiusX: Float,
    val radiusY: Float,
    val contentProgress: Float,
    val lensProgress: Float,
    val sourceLobe: Rect? = null,
    val sourceRadiusX: Float = 0f,
    val sourceRadiusY: Float = 0f,
    val smoothing: Float = 0f,
    val sourceOpacity: Float = 1f,
    val sourceBlur: Float = 0f,
    val sourceZoom: Float = 1f,
    val contentBlur: Float = 0f,
    val contentZoom: Float = 1f,
    val portalBlur: Float = 0f,
    val lensHeight: Float = 0f,
    val lensAmount: Float = 0f,
    val borderlessAnchorCenter: Offset = Offset.Zero,
)

internal data class GlasmioLiquidMenuSpringSpec(val dampingRatio: Float, val response: Float) {
    val omega = (2.0 * PI / response).toFloat()
    val alpha = dampingRatio * omega
    val frequency = if (dampingRatio >= 0.9999f) 0f else omega * sqrt(1f - dampingRatio * dampingRatio)
}

internal val GlasmioGlassExpansionSpring = GlasmioLiquidMenuSpringSpec(0.7f, 0.5f)

/** Closed-form damped oscillator; integrating a long frame never injects numerical energy. */
internal class GlasmioLiquidMenuSpring(
    private val valueTolerance: Float = 0.2f,
    private val velocityTolerance: Float = 3f,
) {
    var value = 0f
        private set
    var velocity = 0f
        private set
    private var destination = 0f
    private var spec = GlasmioLiquidMenuSpringSpec(1f, 0.3f)

    val isSettled: Boolean
        get() = abs(value - destination) < valueTolerance && abs(velocity) < velocityTolerance

    fun reset(value: Float) {
        this.value = value
        destination = value
        velocity = 0f
    }

    fun target(value: Float, spec: GlasmioLiquidMenuSpringSpec) {
        destination = value
        this.spec = spec
    }

    fun finish() {
        value = destination
        velocity = 0f
    }

    fun shiftBy(delta: Float) {
        value += delta
        destination += delta
    }

    fun scaleVelocity(pace: Float) {
        velocity *= pace
    }

    fun impulse(value: Float, velocity: Float = this.velocity) {
        this.value = value
        this.velocity = velocity
    }

    fun advance(seconds: Float, snapWhenSettled: Boolean = true) {
        val omega = spec.omega
        val displacement = value - destination
        val alpha = spec.alpha
        val decay = exp(-alpha * seconds)
        if (spec.dampingRatio >= 0.9999f) {
            val coefficient = velocity + omega * displacement
            val nextDisplacement = decay * (displacement + coefficient * seconds)
            velocity = decay * (velocity - omega * coefficient * seconds)
            value = destination + nextDisplacement
        } else {
            val frequency = spec.frequency
            val cosine = cos(frequency * seconds)
            val sine = sin(frequency * seconds)
            val coefficient = (velocity + alpha * displacement) / frequency
            val nextDisplacement = decay * (displacement * cosine + coefficient * sine)
            velocity = decay * (
                -alpha * (displacement * cosine + coefficient * sine) +
                    frequency * (-displacement * sine + coefficient * cosine)
                )
            value = destination + nextDisplacement
        }
        if (snapWhenSettled && isSettled) finish()
    }
}

/**
 * Independent 21-channel analytical spring engine for dual-lobe iOS 26/27 Liquid Glass menu morphs.
 * Ported faithfully from `NEORUAA/Glasmio` (`LiquidMenuMorphMotion`), retaining all AnimationKit V2
 * spring specs, `GeometrySpeed = 0.7f`, kick/correction/smoothing/optical timelines, and live velocity
 * preservation across mid-flight interruptions.
 */
internal class GlasmioLiquidMenuMorphMotion {
    var initialized: Boolean = false
        private set
    var isExpandedSettled: Boolean = false
        private set
    var frame: GlasmioLiquidMenuMorphFrame = GlasmioLiquidMenuMorphFrame(Rect.Zero, 0f, 0f, 0f, 1f)
        private set

    private var source = Rect.Zero
    val sourceBounds: Rect get() = source
    val isExpandedGoal: Boolean get() = expanded
    val renderedSourceBlend: Float
        get() = if (closingPoint != null) {
            0f
        } else {
            ((1f - frame.contentProgress / 0.12f) * (sourcePositionMerge.value / 0.98f).coerceIn(0f, 1f))
                .coerceIn(0f, 1f)
        }

    private var through = Rect.Zero
    private var closingPoint: Offset? = null
    private val closingBounds: Rect
        get() = closingPoint?.let { Rect(it.x - 0.5f, it.y - 0.5f, it.x + 0.5f, it.y + 0.5f) } ?: source
    private var destination = Rect.Zero
    private var destinationRadius = 0f
    private var portalZoomReferenceHeight = 0f
    private var density = 1f
    private var opensAbove = false
    private var largeSheetMode = false
    private var openFromPanelSurface = false
    private var expanded = false
    private var elapsed = 0f
    private var correctionApplied = false
    private var smoothingReleased = false
    private var lensReleased = false
    private var closingKickReleased = false
    private var sourceKickReleased = false
    private var portalBlurReleased = false

    private val x = GlasmioLiquidMenuSpring()
    private val y = GlasmioLiquidMenuSpring()
    private val recoilY = GlasmioLiquidMenuSpring()
    private val width = GlasmioLiquidMenuSpring()
    private val height = GlasmioLiquidMenuSpring()
    private val radiusX = GlasmioLiquidMenuSpring()
    private val radiusY = GlasmioLiquidMenuSpring()
    private val sourceX = GlasmioLiquidMenuSpring()
    private val sourceY = GlasmioLiquidMenuSpring()
    private val sourceWidth = GlasmioLiquidMenuSpring()
    private val sourceHeight = GlasmioLiquidMenuSpring()
    private val sourceScale = GlasmioLiquidMenuSpring(0.0005f, 0.01f)
    private val sourcePositionMerge = GlasmioLiquidMenuSpring(0.001f, 0.01f)
    private val incomingScale = GlasmioLiquidMenuSpring(0.0005f, 0.01f)
    private val kick = GlasmioLiquidMenuSpring()
    private val sourceKick = GlasmioLiquidMenuSpring()
    private val content = GlasmioLiquidMenuSpring(0.001f, 0.01f)
    private val sourceContent = GlasmioLiquidMenuSpring(0.001f, 0.01f)
    private val lens = GlasmioLiquidMenuSpring(0.001f, 0.01f)
    private val portalBlur = GlasmioLiquidMenuSpring(0.001f, 0.01f)
    private val smoothing = GlasmioLiquidMenuSpring(0.05f, 1f)
    private val channels = listOf(
        x, y, recoilY, width, height, radiusX, radiusY,
        sourceX, sourceY, sourceWidth, sourceHeight, sourceScale, sourcePositionMerge, incomingScale,
        kick, sourceKick, content, sourceContent, lens, portalBlur, smoothing,
    )

    fun initialize(
        source: Rect,
        target: Rect,
        targetRadius: Float,
        density: Float = 1f,
        through: Rect = source,
        largeSheetMode: Boolean = false,
    ) {
        if (!source.isFiniteAndPositive() || !target.isFiniteAndPositive() || !through.isFiniteAndPositive()) return
        if (!targetRadius.isFinite() || targetRadius < 0f || !density.isFinite() || density <= 0f) return
        this.source = source
        this.through = through
        closingPoint = null
        destination = target
        destinationRadius = targetRadius.coerceAtMost(target.size.minDimension / 2f)
        portalZoomReferenceHeight = target.height
        this.density = density
        opensAbove = target.center.y < source.center.y
        val sourceAspect = source.width / source.height.coerceAtLeast(1f)
        val travelDp = hypot(target.center.x - source.center.x, target.center.y - source.center.y) / density
        this.largeSheetMode = largeSheetMode || (
            sourceAspect < 1.5f &&
                target.width / density > 260f &&
                target.height / density > 360f &&
                travelDp > 180f
            )
        // When opening directly from an already-expanded popover/menu surface (e.g. Shelf dropdown
        // list -> Create/Rename card), morph the menu rectangle directly into the target card as
        // one continuous sheet (suppressing any duplicate shrinking sourceLobe or pill portal).
        this.openFromPanelSurface = !this.largeSheetMode &&
            min(source.width, source.height) >= 120f * density
        val diameter = initialIncomingDiameter()
        val incomingCenter = initialIncomingCenter()
        if (openFromPanelSurface) {
            val sourceCorner = min(24f * density, source.size.minDimension * 0.5f)
            x.reset(source.center.x)
            y.reset(source.center.y)
            recoilY.reset(source.center.y)
            width.reset(source.width)
            height.reset(source.height)
            radiusX.reset(sourceCorner)
            radiusY.reset(sourceCorner)
            incomingScale.reset(1f)
            sourceX.reset(source.center.x)
            sourceY.reset(source.center.y)
            sourceWidth.reset(1f)
            sourceHeight.reset(1f)
            sourceScale.reset(0.01f)
            sourcePositionMerge.reset(0f)
            kick.reset(0f)
            sourceKick.reset(0f)
            content.reset(0f)
            sourceContent.reset(0f)
        } else {
            x.reset(incomingCenter.x)
            y.reset(incomingCenter.y)
            recoilY.reset(incomingCenter.y)
            if (isWideCompactPanel) {
                val shortSide = min(target.width, target.height).coerceAtLeast(1f)
                val startScale = minOf(
                    through.width / target.width.coerceAtLeast(1f),
                    through.height / target.height.coerceAtLeast(1f),
                ).coerceIn(0.12f, 0.92f)
                width.reset(target.width)
                height.reset(target.height)
                radiusX.reset(shortSide / 2f)
                radiusY.reset(shortSide / 2f)
                incomingScale.reset(startScale)
            } else {
                width.reset(target.width)
                height.reset(target.width)
                radiusX.reset(target.width / 2f)
                radiusY.reset(target.width / 2f)
                incomingScale.reset(diameter / target.width)
            }
            sourceX.reset(source.center.x)
            sourceY.reset(source.center.y)
            sourceWidth.reset(source.width)
            sourceHeight.reset(source.height)
            sourceScale.reset(1f)
            sourcePositionMerge.reset(0f)
            kick.reset(0f)
            sourceKick.reset(0f)
            content.reset(0f)
            sourceContent.reset(1f)
        }
        lens.reset(1f)
        portalBlur.reset(0f)
        smoothing.reset(0f)
        expanded = false
        elapsed = 0f
        correctionApplied = false
        smoothingReleased = false
        lensReleased = false
        closingKickReleased = false
        sourceKickReleased = false
        portalBlurReleased = false
        initialized = true
        isExpandedSettled = false
        frame = calculateFrame()
    }

    /** Immediately snap to the exact resting open or closed pose (used for instant/power-save or initiallyOpen). */
    fun snapTo(expanded: Boolean) {
        if (!initialized) return
        this.expanded = expanded
        elapsed = 10f
        correctionApplied = true
        smoothingReleased = true
        lensReleased = true
        closingKickReleased = true
        sourceKickReleased = true
        portalBlurReleased = true
        if (expanded) {
            closingPoint = null
            configureExpansionGeometry()
            sourcePositionMerge.target(0f, EjectSpring)
            incomingScale.target(1f, EjectSpring)
            sourceKick.target(0f, KickSpring)
            sourceContent.target(0f, EjectSpring)
            content.target(1f, EjectSpring)
            radiusX.target(destinationRadius, CorrectionSpring)
            radiusY.target(destinationRadius, CorrectionSpring)
            kick.target(0f, KickSpring)
            smoothing.target(0f, SmoothingReleaseSpring)
            portalBlur.target(0f, BlurOutSpring)
            lens.target(0f, EjectLensOffSpring)
        } else {
            sourcePositionMerge.target(1f, GlasmioGlassExpansionSpring)
            configureCollapse()
            kick.target(0f, KickSpring)
            sourceKick.target(0f, KickSpring)
            smoothing.target(0f, SmoothingReleaseSpring)
            portalBlur.target(0f, BlurOutSpring)
            lens.target(0f, AbsorbLensOffSpring)
        }
        channels.forEach { it.finish() }
        isExpandedSettled = expanded
        frame = calculateFrame()
    }

    /** Track small settled target adjustments (such as L2 cascade inset/rise) without replaying morph physics. */
    fun snapExpandedTarget(target: Rect, targetRadius: Float) {
        if (!initialized || !expanded || !isExpandedSettled) return
        if (!target.isFiniteAndPositive() || !targetRadius.isFinite() || targetRadius < 0f) return
        val radius = targetRadius.coerceAtMost(target.size.minDimension / 2f)
        if (destination == target && destinationRadius == radius) return
        destination = target
        destinationRadius = radius
        x.reset(target.center.x)
        y.reset(target.center.y)
        recoilY.reset(target.center.y)
        width.reset(target.width)
        height.reset(target.height)
        radiusX.reset(radius)
        radiusY.reset(radius)
        val buriedPivot = if (largeSheetMode) largeSheetCollapsedPivot() else collapsedPivot()
        sourceX.reset(buriedPivot.x)
        sourceY.reset(buriedPivot.y)
        frame = calculateFrame()
    }

    /**
     * Follow anchor changes without restarting springs.
     * During collapse (`!expanded`), rigidly translates the closing coordinate frame by the
     * anchor's scroll delta `(dx, dy)` so scrolling a page while a popover is closing/settling
     * never detaches the returning pill into adjacent rows or postpones settle.
     * Returns `true` if a compact popover had already visually folded into its anchor and snapped
     * closed on scroll to hand control immediately back to the native scrolling row.
     */
    fun updateSource(
        source: Rect,
        through: Rect = source,
        allowScrollSnap: Boolean = true,
    ): Boolean {
        if (!initialized || !source.isFiniteAndPositive() || !through.isFiniteAndPositive()) return false
        if (this.source == source && this.through == through) return false
        val prevCenter = this.source.center
        val dx = source.center.x - prevCenter.x
        val dy = source.center.y - prevCenter.y
        this.source = source
        this.through = through
        if (!expanded) {
            val movedPx = hypot(dx, dy)
            if (movedPx > 0f) {
                if (allowScrollSnap &&
                    !largeSheetMode &&
                    movedPx > 1.5f * density &&
                    frame.contentProgress < 0.08f &&
                    frame.sourceOpacity > 0.85f
                ) {
                    snapTo(false)
                    return true
                }
                destination = destination.translate(dx, dy)
                closingPoint = closingPoint?.let { Offset(it.x + dx, it.y + dy) }
                x.shiftBy(dx)
                y.shiftBy(dy)
                recoilY.shiftBy(dy)
                sourceX.shiftBy(dx)
                sourceY.shiftBy(dy)
            }
            configureCollapse()
            frame = calculateFrame()
        }
        return false
    }

    fun setOpeningDirection(opensAbove: Boolean) {
        this.opensAbove = opensAbove
    }

    /**
     * Redirects collapse onto a distinct resting anchor (e.g. a Create/Rename card opened from a
     * dropdown menu closing back into the top-left pill / header orb, or a Sort menu closing into
     * the narrower `[× ✓]` reorder capsule) WITHOUT treating the anchor swap as a page scroll that
     * translates [destination] or the live open panel position.
     */
    fun retargetCloseSource(closeSource: Rect) {
        if (!initialized || !closeSource.isFiniteAndPositive()) return
        this.source = closeSource
        this.through = closeSource
        this.openFromPanelSurface = false
        this.opensAbove = destination.center.y < closeSource.center.y
        val prevSource = frame.sourceLobe
        val sourceWasBuried = sourceContent.value < 0.02f || (
            prevSource != null &&
                isGlasmioOutgoingBuried(prevSource, frame.bounds, frame.radiusX, frame.radiusY, frame.smoothing)
            )
        if (sourceWasBuried) {
            sourceX.reset(x.value)
            sourceY.reset(y.value)
            sourceWidth.reset(closeSource.width)
            sourceHeight.reset(closeSource.height)
            sourceScale.reset(0.25f)
            sourceContent.reset(0f)
        }
        frame = calculateFrame()
    }

    /** Resize the destination without replaying the eject, blur or lens actions. */
    fun updateTarget(target: Rect, targetRadius: Float): Boolean {
        if (!initialized || !target.isFiniteAndPositive() || !targetRadius.isFinite() || targetRadius < 0f) return false
        val radius = targetRadius.coerceAtMost(target.size.minDimension / 2f)
        if (destination == target && destinationRadius == radius) return false
        destination = target
        destinationRadius = radius
        isExpandedSettled = false
        if (expanded) configureExpansionGeometry() else configureCollapse()
        frame = calculateFrame()
        return true
    }

    /** Retarget every live channel. Values and velocities are never reset on interruption. */
    fun retarget(expanded: Boolean) {
        if (!initialized) return
        if (this.expanded != expanded && !largeSheetMode) {
            val pace = if (expanded) RecoilPlaybackRate else 1f / RecoilPlaybackRate
            recoilY.scaleVelocity(pace)
            sourcePositionMerge.scaleVelocity(pace)
        }
        this.expanded = expanded
        isExpandedSettled = false
        portalZoomReferenceHeight = destination.height
        elapsed = 0f
        correctionApplied = false
        smoothingReleased = false
        lensReleased = false
        closingKickReleased = false
        sourceKickReleased = expanded
        portalBlurReleased = false
        portalBlur.target(1f, BlurInSpring)
        lens.target(1f, LensOnSpring)
        if (expanded) {
            closingPoint = null
            configureExpansionGeometry()
            if (!largeSheetMode &&
                !openFromPanelSurface &&
                source.width > 0f &&
                source.height > 0f &&
                sourceScale.value in 0.96f..1.01f &&
                abs(sourceScale.velocity) < 0.8f
            ) {
                val puffScale = computeGlasmioControlPressScale(
                    widthDp = source.width / density,
                    heightDp = source.height / density,
                    puff = 0.85f,
                    maxOrbScale = 1.18f,
                )
                val delta = (puffScale - 1f).coerceAtLeast(0f)
                if (delta > 0.002f) {
                    sourceScale.impulse(
                        value = 1f + delta * 0.55f,
                        velocity = delta * 24f,
                    )
                }
            }
            sourcePositionMerge.target(0f, EjectSpring)
            incomingScale.target(1f, EjectSpring)
            sourceKick.target(0f, KickSpring)
            sourceContent.target(0f, EjectSpring)
            content.target(1f, EjectSpring)
            smoothing.target(if (openFromPanelSurface) 0f else 20f * density, CollapseSpring)
        } else {
            sourcePositionMerge.target(
                1f,
                if (largeSheetMode) SheetCloseMergeSpring else GlasmioGlassExpansionSpring,
            )
            configureCollapse()
        }
        frame = calculateFrame()
    }

    private fun configureExpansionGeometry() {
        if (largeSheetMode) {
            // Pull sourceLobe cleanly into destination's nearest rounded-corner interior so
            // isGlasmioOutgoingBuried swallows it completely before settle (zero dangling orb
            // peeking outside the open sheet) while keeping kick = 0 to avoid Frame-1 rocket jumps.
            val sheetPivot = largeSheetCollapsedPivot()
            sourceX.target(sheetPivot.x, SheetOpenSpring)
            sourceY.target(sheetPivot.y, SheetOpenSpring)
            sourceWidth.target(source.size.minDimension, CollapseSpring)
            sourceHeight.target(source.size.minDimension, CollapseSpring)
            sourceScale.target(0.25f, SheetOpenSpring)
            x.target(destination.center.x, SheetOpenSpring)
            y.target(destination.center.y, SheetOpenSpring)
            recoilY.target(destination.center.y, SheetOpenSpring)
            width.target(destination.width, SheetOpenSpring)
            height.target(destination.height, SheetOpenSpring)
            radiusX.target(if (correctionApplied) destinationRadius else destination.width * 0.42f, SheetOpenSpring)
            radiusY.target(if (correctionApplied) destinationRadius else destination.width * 0.42f, SheetOpenSpring)
            kick.target(0f, KickSpring)
            return
        }
        if (openFromPanelSurface) {
            sourceX.target(destination.center.x, EjectSpring)
            sourceY.target(destination.center.y, EjectSpring)
            sourceWidth.target(1f, CollapseSpring)
            sourceHeight.target(1f, CollapseSpring)
            sourceScale.target(0.01f, EjectSpring)
            x.target(destination.center.x, EjectSpring)
            y.target(destination.center.y, EjectSpring)
            recoilY.target(destination.center.y, EjectSpring)
            width.target(destination.width, EjectSpring)
            height.target(destination.height, EjectSpring)
            radiusX.target(destinationRadius, EjectSpring)
            radiusY.target(destinationRadius, EjectSpring)
            kick.target(0f, KickSpring)
            return
        }
        val pivot = collapsedPivot()
        sourceX.target(pivot.x, EjectSpring)
        sourceY.target(pivot.y, EjectSpring)
        sourceWidth.target(source.size.minDimension, CollapseSpring)
        sourceHeight.target(source.size.minDimension, CollapseSpring)
        sourceScale.target(0.25f, EjectSpring)
        x.target(destination.center.x, EjectSpring)
        y.target(destination.center.y, EjectSpring)
        recoilY.target(destination.center.y, EjectSpring)
        width.target(destination.width, EjectSpring)
        height.target(destination.height, EjectSpring)
        if (isWideCompactPanel) {
            val wideInitialRadius = destination.height * 0.5f
            radiusX.target(if (correctionApplied) destinationRadius else wideInitialRadius, EjectSpring)
            radiusY.target(if (correctionApplied) destinationRadius else wideInitialRadius, EjectSpring)
            kick.target(0f, KickSpring)
        } else {
            radiusX.target(if (correctionApplied) destinationRadius else destination.width, EjectSpring)
            radiusY.target(if (correctionApplied) destinationRadius else destination.width, EjectSpring)
            kick.target(if (correctionApplied) 0f else kickAmount(-80f), KickSpring)
        }
    }

    /** Advance the exact second-order solutions, splitting at timeline action boundaries. */
    fun advanceBy(seconds: Float): Boolean {
        if (!initialized) return true
        var remaining = seconds.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
        while (remaining > 0f) {
            applyTimelineActions()
            val nextAction = minOf(
                if (expanded && !correctionApplied) CorrectionDelay else Float.POSITIVE_INFINITY,
                if (!lensReleased) opticalReleaseDelay() else Float.POSITIVE_INFINITY,
                if (!portalBlurReleased) opticalReleaseDelay() else Float.POSITIVE_INFINITY,
                if (!smoothingReleased) {
                    smoothingReleaseDelay()
                } else Float.POSITIVE_INFINITY,
                if (!expanded && !closingKickReleased) AbsorbEjecteeUnkickDelay else Float.POSITIVE_INFINITY,
                if (!expanded && !sourceKickReleased) AbsorbSourceUnkickDelay else Float.POSITIVE_INFINITY,
            )
            val step = minOf(remaining, (nextAction - elapsed).coerceAtLeast(0f))
            if (step <= 0f) {
                applyTimelineActions()
                continue
            }
            val nextElapsed = elapsed + step
            val recoilStep = if (expanded || largeSheetMode) step else step * RecoilPlaybackRate
            channels.forEach { spring ->
                val stepSec = if (spring === recoilY || spring === sourcePositionMerge) recoilStep else step
                spring.advance(stepSec, snapWhenSettled = expanded)
            }
            elapsed = nextElapsed
            remaining -= step
        }
        applyTimelineActions()
        val nextFrame = calculateFrame()
        val timelineFinished = smoothingReleased && (expanded || sourceKickReleased)
        val settled = timelineFinished && (channels.all { it.isSettled } || (!expanded && visuallyCollapsed(nextFrame)))
        if (!expanded && settled) {
            channels.forEach { it.finish() }
            frame = calculateFrame()
        } else {
            frame = nextFrame
        }
        isExpandedSettled = expanded && settled
        return settled
    }

    private fun applyTimelineActions() {
        if (!portalBlurReleased && elapsed + 0.000001f >= opticalReleaseDelay()) {
            portalBlurReleased = true
            portalBlur.target(0f, BlurOutSpring)
        }
        if (!lensReleased && elapsed + 0.000001f >= opticalReleaseDelay()) {
            lensReleased = true
            lens.target(0f, if (expanded) EjectLensOffSpring else AbsorbLensOffSpring)
        }
        if (!expanded) {
            if (!closingKickReleased && elapsed + 0.000001f >= AbsorbEjecteeUnkickDelay) {
                closingKickReleased = true
                kick.target(0f, KickSpring)
            }
            if (!sourceKickReleased && elapsed + 0.000001f >= AbsorbSourceUnkickDelay) {
                sourceKickReleased = true
                sourceKick.target(0f, KickSpring)
            }
            if (!smoothingReleased && elapsed + 0.000001f >= smoothingReleaseDelay()) {
                smoothingReleased = true
                smoothing.target(0f, SmoothingReleaseSpring)
            }
            return
        }
        if (!correctionApplied && elapsed + 0.000001f >= CorrectionDelay) {
            correctionApplied = true
            radiusX.target(destinationRadius, CorrectionSpring)
            radiusY.target(destinationRadius, CorrectionSpring)
            kick.target(0f, KickSpring)
        }
        if (!smoothingReleased && elapsed + 0.000001f >= SmoothingReleaseDelay) {
            smoothingReleased = true
            smoothing.target(0f, SmoothingReleaseSpring)
        }
    }

    private fun configureCollapse() {
        val target = closingBounds
        if (largeSheetMode) {
            // Coherent single-entity Glasmio collapse (aligned with upstream LiquidMenuMorphMotion):
            // 1. If sourceLobe is buried/invisible inside the open sheet, co-locate sourceX/Y at the
            //    incoming center so both lobes move together as ONE continuous droplet (zero split!).
            // 2. Fast SheetCloseAspectSpring squares tall 2.1:1 Reader sheets into a true 1:1 round
            //    orb by ~90-120ms (no vertical sausage), while SheetCloseSrcPosYSpring leads y by
            //    only ~12% so the horizontal capsule emerges directly out of the orb's base with a
            //    lush 20dp smin liquid neck (1:1 Discover Fig 2 -> Fig 3) and <= 3px landing overshoot.
            val diameter = if (closingPoint != null) {
                target.width.coerceAtLeast(1f)
            } else {
                (min(target.width, target.height) * 0.92f).coerceAtLeast(1f)
            }
            val prevSource = frame.sourceLobe
            val sourceWasBuried = sourceContent.value < 0.02f || (
                prevSource != null &&
                    isGlasmioOutgoingBuried(prevSource, frame.bounds, frame.radiusX, frame.radiusY, frame.smoothing)
                )
            if (sourceWasBuried) {
                sourceX.reset(x.value)
                sourceY.reset(y.value)
            }
            x.target(target.center.x, SheetCloseMainSpring)
            y.target(target.center.y, SheetCloseMainSpring)
            recoilY.target(target.center.y, SheetCloseMainSpring)
            width.target(destination.width, SheetCloseMainSpring)
            height.target(destination.width, SheetCloseAspectSpring)
            incomingScale.target(diameter / destination.width, SheetCloseMainSpring)
            radiusX.target(destination.width * 0.5f, SheetCloseRadiusSpring)
            radiusY.target(destination.width * 0.5f, SheetCloseRadiusSpring)
            sourceX.target(target.center.x, SheetCloseMainSpring)
            sourceY.target(target.center.y, SheetCloseSrcPosYSpring)
            sourceWidth.target(target.width, SheetCloseMainSpring)
            sourceHeight.target(target.height, SheetCloseMainSpring)
            sourceScale.target(1f, SheetCloseMainSpring)
            // Keep kick = 0 and restrained sourceKick (+3.5dp) so 300-400dp tall sheets stay calm.
            kick.target(0f, KickSpring)
            sourceKick.target(if (sourceKickReleased) 0f else kickAmount(3.5f), KickSpring)
            content.target(0f, SheetCloseContentSpring)
            sourceContent.target(if (closingPoint != null) 0f else 1f, SheetCloseMainSpring)
            smoothing.target(
                if (smoothingReleased) 0f else 20f * density,
                if (smoothingReleased) SmoothingReleaseSpring else AbsorbSmoothingSpring,
            )
            return
        }
        val diameter = if (closingPoint != null) target.width else initialIncomingDiameter()
        val collapseTravel = hypot(destination.center.x - target.center.x, destination.center.y - target.center.y)
        val isWidePanelToCompactOrb = closingPoint == null && (
            isWideCompactPanel || (
                destination.width > target.width * 3.2f &&
                    collapseTravel > 120f * density
                )
            )
        if (isWidePanelToCompactOrb) {
            // Wide horizontal input/edit morphing panels closing back into a capsule or edge orb:
            // keep height proportional to the wide card (never inflating into a giant target.width
            // circle!) and synchronize travel with incomingScale on AbsorbSpring so the shrinking
            // droplet stays cleanly inside the anchor without dark oval bloat or violent -80dp kick.
            val prevSource = frame.sourceLobe
            val sourceWasBuried = sourceContent.value < 0.02f || (
                prevSource != null &&
                    isGlasmioOutgoingBuried(prevSource, frame.bounds, frame.radiusX, frame.radiusY, frame.smoothing)
                )
            if (sourceWasBuried) {
                sourceX.reset(x.value)
                sourceY.reset(y.value)
            }
            val wideCollapseHeight = if (isWideCompactPanel) destination.height else destination.width
            val wideCollapseRadius = wideCollapseHeight * 0.5f
            val wideCollapseScale = if (isWideCompactPanel) {
                minOf(
                    target.width / destination.width.coerceAtLeast(1f),
                    target.height / destination.height.coerceAtLeast(1f),
                ).coerceIn(0.12f, 0.92f)
            } else {
                diameter / destination.width
            }
            x.target(target.center.x, AbsorbSpring)
            y.target(target.center.y, AbsorbSpring)
            recoilY.target(target.center.y, AbsorbSpring)
            width.target(destination.width, AbsorbSpring)
            height.target(wideCollapseHeight, AbsorbSpring)
            incomingScale.target(wideCollapseScale, AbsorbSpring)
            radiusX.target(wideCollapseRadius, AbsorbSpring)
            radiusY.target(wideCollapseRadius, AbsorbSpring)
            sourceX.target(target.center.x, AbsorbSpring)
            sourceY.target(target.center.y, AbsorbSpring)
            sourceWidth.target(target.width, AbsorbSpring)
            sourceHeight.target(target.height, AbsorbSpring)
            sourceScale.target(1f, AbsorbSpring)
            kick.target(0f, KickSpring)
            sourceKick.target(if (sourceKickReleased) 0f else kickAmount(4f), KickSpring)
            content.target(0f, AbsorbSpring)
            sourceContent.target(1f, AbsorbSpring)
            smoothing.target(
                if (smoothingReleased) 0f else 20f * density,
                if (smoothingReleased) SmoothingReleaseSpring else AbsorbSmoothingSpring,
            )
            return
        }
        x.target(target.center.x, CollapseSpring)
        y.target(target.center.y, GlasmioGlassExpansionSpring)
        recoilY.target(target.center.y, GlasmioGlassExpansionSpring)
        width.target(destination.width, AbsorbSpring)
        height.target(destination.width, AbsorbSpring)
        incomingScale.target(diameter / destination.width, AbsorbSpring)
        radiusX.target(destination.width / 2f, AbsorbSpring)
        radiusY.target(destination.width / 2f, AbsorbSpring)
        sourceX.target(target.center.x, CollapseSpring)
        sourceY.target(target.center.y, AbsorbSpring)
        sourceWidth.target(target.width, AbsorbSpring)
        sourceHeight.target(target.height, AbsorbSpring)
        sourceScale.target(1f, AbsorbSpring)
        kick.target(if (closingKickReleased) 0f else kickAmount(-80f), KickSpring)
        sourceKick.target(if (sourceKickReleased) 0f else kickAmount(24f), KickSpring)
        content.target(0f, AbsorbSpring)
        sourceContent.target(if (closingPoint != null) 0f else 1f, AbsorbSpring)
        smoothing.target(
            if (smoothingReleased) 0f else 20f * density,
            if (smoothingReleased) SmoothingReleaseSpring else AbsorbSmoothingSpring,
        )
    }

    private fun visuallyCollapsed(frame: GlasmioLiquidMenuMorphFrame): Boolean {
        val scaleEps = if (largeSheetMode) 0.018f else 0.005f
        val scaleVelEps = if (largeSheetMode) 0.22f else 0.07f
        val posVelEps = if (largeSheetMode) 48f else 18f
        if (abs(sourceScale.value - 1f) > scaleEps || abs(sourceScale.velocity) > scaleVelEps) return false
        if (abs(sourceX.velocity) > posVelEps || abs(sourceY.velocity) > posVelEps ||
            abs(sourceWidth.velocity) > posVelEps || abs(sourceHeight.velocity) > posVelEps
        ) return false
        if (!recoilY.isSettled && (sourcePositionMerge.velocity >= 0f || abs(recoilY.velocity) > (if (largeSheetMode) 60f else 24f))) {
            return false
        }
        val shell = frame.sourceLobe ?: return false
        val shellEps = if (largeSheetMode) 1.6f else 0.50f
        val target = closingBounds
        if (abs(shell.left - target.left) > shellEps || abs(shell.top - target.top) > shellEps ||
            abs(shell.right - target.right) > shellEps || abs(shell.bottom - target.bottom) > shellEps
        ) return false
        val incoming = frame.bounds
        val inEps = if (largeSheetMode) 2.6f else 0.90f
        val sourceOpacitySettled = if (closingPoint != null) {
            frame.sourceOpacity < 0.035f
        } else {
            frame.sourceOpacity > (if (largeSheetMode) 0.985f else 0.990f)
        }
        val kickEps = if (largeSheetMode) 2.8f else 1.2f
        val sourceKickEps = if (largeSheetMode) 2.8f else 0.65f
        val smoothingEps = if (largeSheetMode) 9.5f else 3.5f
        // Once incoming is tucked inside shell, opposing-gradient smoothing contributes 0px on the outer
        // boundary; tight sub-pixel tolerances for compact menus prevent icon/orb snap on landing handoff.
        return incoming.left >= target.left - inEps && incoming.top >= target.top - inEps &&
            incoming.right <= target.right + inEps && incoming.bottom <= target.bottom + inEps &&
            frame.contentProgress < 0.035f && sourceOpacitySettled &&
            portalBlur.value < 0.04f &&
            abs(kick.value) < kickEps && abs(sourceKick.value) < sourceKickEps &&
            frame.smoothing < smoothingEps && frame.lensProgress < 0.12f
    }

    private fun largeSheetCollapsedPivot(): Offset {
        val shrunkHalfDiag = source.size.minDimension * 0.25f * 0.72f
        val safeInset = destinationRadius * 1.15f + shrunkHalfDiag + 8f * density
        return alignedCenter(
            Offset(
                boundedCenter(through.center.x, destination.left, destination.right, safeInset),
                boundedCenter(through.center.y, destination.top, destination.bottom, safeInset),
            ),
            source.size.minDimension,
        )
    }

    private fun collapsedPivot(): Offset {
        val center = through.center * 0.75f + destination.center * 0.25f
        val inset = source.size.minDimension / 8f
        return alignedCenter(
            Offset(
                boundedCenter(center.x, destination.left, destination.right, inset),
                boundedCenter(center.y, destination.top, destination.bottom, inset),
            ),
            source.size.minDimension,
        )
    }

    private val isWideCompactPanel: Boolean
        get() = !largeSheetMode &&
            destination.width > 1f &&
            destination.height > 1f &&
            destination.width > destination.height * 1.25f

    private fun initialIncomingDiameter(): Float =
        (destination.width * 0.5f * through.height / maxOf(destination.width, destination.height))
            .coerceAtLeast(1f)

    private fun initialIncomingCenter(): Offset = alignedCenter(
        Offset(
            boundedCenter(through.center.x, source.left, source.right, through.width / 2f),
            boundedCenter(through.center.y, source.top, source.bottom, through.height / 2f),
        ),
        destination.width,
    )

    private fun boundedCenter(value: Float, start: Float, end: Float, inset: Float): Float {
        val minimum = start + inset
        val maximum = end - inset
        return if (minimum <= maximum) value.coerceIn(minimum, maximum) else start + (end - start) / 2f
    }

    private fun alignedCenter(center: Offset, side: Float): Offset {
        fun aligned(value: Float): Float {
            val points = value / density
            return (if (points < 0f) ceil(points - 0.5f) else floor(points + 0.5f)) * density
        }
        return Offset(
            aligned(center.x - side / 2f) + side / 2f,
            aligned(center.y - side / 2f) + side / 2f,
        )
    }

    private fun kickAmount(points: Float): Float {
        val heightPoints = destination.height / density
        val heightFactor = ((heightPoints - 60f) / 140f).coerceIn(0.5f, 1f)
        val anchorY = ((through.center.y - destination.top) / destination.height).coerceIn(0f, 1f)
        return points * density * heightFactor * (2f * anchorY - 1f)
    }

    private fun calculateFrame(): GlasmioLiquidMenuMorphFrame {
        val scaleIn = incomingScale.value.coerceAtLeast(if (closingPoint != null) 0f else 0.001f)
        val size = Size((width.value * scaleIn).coerceAtLeast(1f), (height.value * scaleIn).coerceAtLeast(1f))
        val incoming = Rect(
            Offset(x.value - size.width / 2f, y.value + kick.value * scaleIn - size.height / 2f),
            size,
        )
        val scale = sourceScale.value.coerceAtLeast(0.01f)
        val sourceSize = Size(
            (sourceWidth.value * scale).coerceAtLeast(1f),
            (sourceHeight.value * scale).coerceAtLeast(1f),
        )
        val capsuleCenter = Offset(sourceX.value, sourceY.value + sourceKick.value * scale)
        val sourceCenter = if (largeSheetMode) {
            // Upstream Glasmio LiquidMenuMorphMotion uses pure (sourceX, sourceY + sourceKick)
            // without recoilY/merge^3 drift, keeping both lobes coherently fused throughout close.
            capsuleCenter
        } else {
            val merge = sourcePositionMerge.value.coerceIn(0f, 1f)
            val openingDirection = if (opensAbove) -1f else 1f
            val traveledY = (destination.center.y - (closingPoint ?: source.center).y) * openingDirection
            val minimumTravel = 60f * density
            val verticalCorrection = (minimumTravel - traveledY).coerceAtLeast(0f) * openingDirection *
                (1f - sourcePositionMerge.value)
            val returningCenter = Offset(incoming.center.x, recoilY.value + kick.value * scaleIn + verticalCorrection)
            capsuleCenter + (returningCenter - capsuleCenter) * (merge * merge * merge)
        }
        val sourceBounds = Rect(
            Offset(sourceCenter.x - sourceSize.width / 2f, sourceCenter.y - sourceSize.height / 2f),
            sourceSize,
        )
        val sourceRadius = sourceSize.minDimension / 2f
        val lensDimension = if (expanded) source.size.minDimension else destination.size.minDimension
        val lensFactor = lens.value.coerceIn(0f, 1f) *
            (lensDimension / (250f * density)).coerceAtMost(1f)
        val lensHeight = 75f * density * lensFactor
        val maxRadX = size.width * 0.5f
        val maxRadY = size.height * 0.5f
        return GlasmioLiquidMenuMorphFrame(
            bounds = incoming,
            radiusX = (radiusX.value * scaleIn).coerceIn(0f, maxRadX),
            radiusY = (radiusY.value * scaleIn).coerceIn(0f, maxRadY),
            contentProgress = content.value.coerceIn(0f, 1f),
            lensProgress = lens.value.coerceIn(0f, 1f),
            sourceLobe = sourceBounds,
            sourceRadiusX = sourceRadius,
            sourceRadiusY = sourceRadius,
            smoothing = smoothing.value.coerceAtLeast(0f),
            sourceOpacity = sourceContent.value.coerceIn(0f, 1f),
            sourceBlur = 4f * density * (1f - sourceContent.value.coerceIn(0f, 1f)),
            sourceZoom = 1f + (portalZoomScale() - 1f) * portalBlur.value,
            contentBlur = 4f * density * (1f - content.value.coerceIn(0f, 1f)),
            contentZoom = 1f + (portalZoomScale() - 1f) * portalBlur.value,
            portalBlur = 4f * density * portalBlur.value.coerceAtLeast(0f),
            lensHeight = lensHeight,
            lensAmount = minOf(-lensHeight, -0.001f * density),
            borderlessAnchorCenter = Offset(
                x = sourceX.value,
                y = sourceY.value + (recoilY.value - sourceY.value) * 0.65f,
            ),
        )
    }

    private fun opticalReleaseDelay(): Float = when {
        expanded -> EjectOpticalReleaseDelay
        largeSheetMode -> SheetAbsorbOpticalReleaseDelay
        else -> AbsorbOpticalReleaseDelay
    }

    private fun smoothingReleaseDelay(): Float = when {
        expanded -> SmoothingReleaseDelay
        largeSheetMode -> SheetAbsorbSmoothingReleaseDelay
        else -> AbsorbSmoothingReleaseDelay
    }

    private fun portalZoomScale(): Float {
        val heightFactor = ((portalZoomReferenceHeight / density - 215f) / 305f).coerceIn(0f, 1f)
        return 1.65f + (1.2f - 1.65f) * heightFactor
    }

    private companion object {
        const val GeometrySpeed = 0.7f
        const val CorrectionDelay = 0.1f * GeometrySpeed
        const val SmoothingReleaseDelay = 0.3f * GeometrySpeed
        const val EjectOpticalReleaseDelay = 0.12f * GeometrySpeed
        const val AbsorbOpticalReleaseDelay = 0.1f * GeometrySpeed
        const val SheetAbsorbOpticalReleaseDelay = 0.22f * GeometrySpeed
        const val AbsorbEjecteeUnkickDelay = 0.1f * GeometrySpeed
        const val AbsorbSourceUnkickDelay = 0.15f * GeometrySpeed
        const val AbsorbSmoothingReleaseDelay = 0.1f * GeometrySpeed
        const val SheetAbsorbSmoothingReleaseDelay = 0.24f * GeometrySpeed
        val CollapseSpring = GlasmioLiquidMenuSpringSpec(1f, 0.3f * GeometrySpeed)
        val EjectSpring = GlasmioLiquidMenuSpringSpec(0.75f, 0.5f * GeometrySpeed)
        val CorrectionSpring = EjectSpring
        val KickSpring = GlasmioLiquidMenuSpringSpec(1f, 0.2f * GeometrySpeed)
        val BlurInSpring = GlasmioLiquidMenuSpringSpec(1f, 0.3f * GeometrySpeed)
        val BlurOutSpring = GlasmioLiquidMenuSpringSpec(0.8f, 0.45f * GeometrySpeed)
        val LensOnSpring = GlasmioLiquidMenuSpringSpec(1f, 0.2f * GeometrySpeed)
        val EjectLensOffSpring = GlasmioLiquidMenuSpringSpec(1f, 0.6f * GeometrySpeed)
        val AbsorbLensOffSpring = GlasmioLiquidMenuSpringSpec(1f, 0.4f * GeometrySpeed)
        val AbsorbSpring = GlasmioLiquidMenuSpringSpec(0.8f, 0.7f * GeometrySpeed)
        val AbsorbSmoothingSpring = GlasmioLiquidMenuSpringSpec(1f, 0.1f * GeometrySpeed)
        val SmoothingReleaseSpring = GlasmioLiquidMenuSpringSpec(1f, 0.6f * GeometrySpeed)
        val SheetOpenSpring = GlasmioLiquidMenuSpringSpec(0.84f, 0.52f * GeometrySpeed)
        val SheetCloseMainSpring = GlasmioLiquidMenuSpringSpec(0.92f, 0.64f * GeometrySpeed)
        val SheetCloseSrcPosYSpring = GlasmioLiquidMenuSpringSpec(0.93f, 0.56f * GeometrySpeed)
        val SheetCloseAspectSpring = GlasmioLiquidMenuSpringSpec(0.95f, 0.40f * GeometrySpeed)
        val SheetCloseRadiusSpring = GlasmioLiquidMenuSpringSpec(0.93f, 0.42f * GeometrySpeed)
        val SheetCloseMergeSpring = GlasmioLiquidMenuSpringSpec(0.94f, 0.48f * GeometrySpeed)
        val SheetCloseContentSpring = GlasmioLiquidMenuSpringSpec(0.94f, 0.48f * GeometrySpeed)
        val RecoilPlaybackRate = PI.toFloat() / (GlasmioGlassExpansionSpring.frequency * 0.250f)
    }
}

private const val GLASMIO_CORNER_EXPANSION = 1.5286649465560913f
private const val GLASMIO_CORNER_ADJUSTMENT = 0.5286649465560913f

/** CASDF continuous-corner distance evaluator (Glasmio `RoundedMenuField`). */
internal class GlasmioRoundedMenuField(bounds: Rect, radii: Offset) {
    private val centerX = bounds.center.x
    private val centerY = bounds.center.y
    private val radiusX = radii.x.coerceAtLeast(0.01f)
    private val radiusY = radii.y.coerceAtLeast(0.01f)
    private val radius = min(radiusX, radiusY)
    private val inverseAxisX = radius / radiusX
    private val inverseAxisY = radius / radiusY
    private val halfWidth = bounds.width / 2f * inverseAxisX
    private val halfHeight = bounds.height / 2f * inverseAxisY
    private val expandedRadius = radius * GLASMIO_CORNER_EXPANSION
    private val curvatureX = (2.8915570351735034f - 1.4457785175867517f * (halfWidth * 2f) / expandedRadius).coerceIn(0f, 1f)
    private val curvatureY = (2.8915570351735034f - 1.4457785175867517f * (halfHeight * 2f) / expandedRadius).coerceIn(0f, 1f)
    private val baseRadius = radius * (GLASMIO_CORNER_EXPANSION - GLASMIO_CORNER_ADJUSTMENT * max(curvatureX, curvatureY))
    private val circular = curvatureX == 1f && curvatureY == 1f
    val cornerAspect = max(radiusX, radiusY) / radius

    fun distance(x: Float, y: Float): Float {
        val qx = abs((x - centerX) * inverseAxisX) - halfWidth
        val qy = abs((y - centerY) * inverseAxisY) - halfHeight
        val circularX = qx + baseRadius
        val circularY = qy + baseRadius
        val interior = min(max(circularX, circularY), 0f)
        if (circular) {
            val dx = max(circularX, 0f)
            val dy = max(circularY, 0f)
            return interior + sqrt(dx * dx + dy * dy) - radius
        }
        val ux = (qx + expandedRadius) / expandedRadius
        val uy = (qy + expandedRadius) / expandedRadius
        val zx = max(ux, 0f)
        val zy = max(uy, 0f)
        val maximum = max(zx, zy)
        val t = if (maximum > 0f) min(zx, zy) / maximum else 0f
        val length = sqrt(zx * zx + zy * zy)
        val polynomial = ((((-0.9260540008544922f * t + 3.1560099124908447f) * t -
            3.6412200927734375f) * t + 1.268030047416687f) * t + 0.2685309946537018f) * t * t
        val continuous = length + 1f - 1f / max(1f - polynomial * min(length, 1f), 0.0001f)
        val ax = max(GLASMIO_CORNER_EXPANSION * ux - GLASMIO_CORNER_ADJUSTMENT, 0f)
        val ay = max(GLASMIO_CORNER_EXPANSION * uy - GLASMIO_CORNER_ADJUSTMENT, 0f)
        val correction = 0.3458344340324402f - continuous + 0.6541655659675598f * sqrt(ax * ax + ay * ay)
        val weight = ((if (zx < zy) 1f else -1f) * (t - 1f) + 0.5f).coerceIn(0f, 1f)
        val corner = continuous - 1f + correction * (curvatureX + (curvatureY - curvatureX) * weight)
        return interior + expandedRadius * corner
    }
}

/** Returns true when [outgoing] lies far enough inside [incoming] that union blending cannot reach it. */
internal fun isGlasmioOutgoingBuried(
    outgoing: Rect,
    incoming: Rect,
    radiusX: Float,
    radiusY: Float,
    smoothing: Float,
): Boolean {
    if (outgoing.isEmpty || incoming.isEmpty) return false
    val field = GlasmioRoundedMenuField(incoming, Offset(radiusX, radiusY))
    val centerDistance = field.distance(outgoing.center.x, outgoing.center.y)
    val halfDiagonal = hypot(outgoing.width * 0.5f, outgoing.height * 0.5f)
    val safetyMargin = halfDiagonal * field.cornerAspect + maxOf(smoothing * 4f, 4f)
    return centerDistance <= -safetyMargin
}

private fun Rect.isFiniteAndPositive(): Boolean =
    left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite() &&
        width > 0f && height > 0f
