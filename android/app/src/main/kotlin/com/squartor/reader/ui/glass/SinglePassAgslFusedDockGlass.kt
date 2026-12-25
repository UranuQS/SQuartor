package com.squartor.reader.ui.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.itshedimisawi.vitro.Glass
import kotlin.math.abs
import kotlin.math.ceil

private val FUSED_DOCK_DEFAULT_LIGHT_DIR: Pair<Float, Float> = computeLightDirection(-45f)

private class DockFusedAgslDrawCache {
    var lastBoxLeft: Int = Int.MIN_VALUE
    var lastBoxTop: Int = Int.MIN_VALUE
    var lastBoxW: Int = -1
    var lastBoxH: Int = -1
    var lastRelX: Float = Float.NaN
    var lastRelY: Float = Float.NaN
    var lastOutputLayer: GraphicsLayer? = null
    var lastBakeVersion: Long = -1L
    var lastDirectBotTop: Float = Float.NaN
    var lastDirectBotInvSx: Float = Float.NaN
    var lastDirectBotInvSy: Float = Float.NaN
    var stableFrames: Int = 0
    var cachedEffect: ComposeRenderEffect? = null
    var uF0x: Float = Float.NaN
    var uF0y: Float = Float.NaN
    var uF0w: Float = Float.NaN
    var uF0h: Float = Float.NaN
    var uR0: Float = Float.NaN
    var uF1x: Float = Float.NaN
    var uF1y: Float = Float.NaN
    var uF1w: Float = Float.NaN
    var uF1h: Float = Float.NaN
    var uR1: Float = Float.NaN
    var uHasSecond: Float = Float.NaN
    var uBlend: Float = Float.NaN
    var uDensity: Float = Float.NaN
    var uBevel: Float = Float.NaN
    var uDepth: Float = Float.NaN
    var uSat: Float = Float.NaN
    var uBright: Float = Float.NaN
    var uDark: Float = Float.NaN
    var uDim: Float = Float.NaN
    var uHi: Float = Float.NaN
    var uTintR: Float = Float.NaN
    var uTintG: Float = Float.NaN
    var uTintB: Float = Float.NaN
    var uTintA: Float = Float.NaN
    var uVeilR: Float = Float.NaN
    var uVeilG: Float = Float.NaN
    var uVeilB: Float = Float.NaN
    var uVeilA: Float = Float.NaN
    var uShadR: Float = Float.NaN
    var uShadO: Float = Float.NaN
    var uShadOp: Float = Float.NaN
    var uGlowCx: Float = Float.NaN
    var uGlowCy: Float = Float.NaN
    var uGlowRx: Float = Float.NaN
    var uGlowRy: Float = Float.NaN
    var uGlowBig: Float = Float.NaN
    var uGlowLit: Float = Float.NaN
    var uGlowGain: Float = Float.NaN
    var uGlowTarget: Float = Float.NaN
    var uLiqProg: Float = Float.NaN
    var uLiqPhase: Float = Float.NaN
    var uLiqAlpha: Float = Float.NaN
    var uLiqTarget: Float = Float.NaN
    var uLiqR: Float = Float.NaN
    var uLiqG: Float = Float.NaN
    var uLiqB: Float = Float.NaN

    fun reset() {
        lastBoxLeft = Int.MIN_VALUE
        lastBoxTop = Int.MIN_VALUE
        lastBoxW = -1
        lastBoxH = -1
        lastRelX = Float.NaN
        lastRelY = Float.NaN
        lastOutputLayer = null
        lastBakeVersion = -1L
        lastDirectBotTop = Float.NaN
        lastDirectBotInvSx = Float.NaN
        lastDirectBotInvSy = Float.NaN
        stableFrames = 0
        cachedEffect = null
        uGlowCx = Float.NaN
        uGlowCy = Float.NaN
        uGlowRx = Float.NaN
        uGlowRy = Float.NaN
        uGlowBig = Float.NaN
        uGlowLit = Float.NaN
        uGlowGain = Float.NaN
        uGlowTarget = Float.NaN
        uLiqProg = Float.NaN
        uLiqPhase = Float.NaN
        uLiqAlpha = Float.NaN
        uLiqTarget = Float.NaN
        uLiqR = Float.NaN
        uLiqG = Float.NaN
        uLiqB = Float.NaN
    }
}

/**
 * Shared live geometry bridge connecting `LiquidDockPillBase`, `LiquidDockActionOrb`, and
 * `Modifier.trueRefractionFusedDockGlass` on the outer Dock Row so BOTH shapes + their physical
 * smooth-min liquid metaball fusion bridge render in ONE single tight `RenderEffect` pass!
 */
@Stable
internal class DockBatchedGlassGeometry {
    var rowCoords: LayoutCoordinates? = null
    var pillCoords: LayoutCoordinates? = null
    var orbCoords: LayoutCoordinates? = null
    var layoutVersion by mutableIntStateOf(0)
    var orbScaleProvider: (() -> Float)? = null
    var orbLandOffsetYPxProvider: (() -> Float)? = null
    var orbVisibleProvider: (() -> Boolean)? = null
    var orbLiquidProgressProvider: (() -> Float)? = null
    var orbLiquidPhaseProvider: (() -> Float)? = null
    var orbLiquidAlphaProvider: (() -> Float)? = null
    var orbLiquidColorProvider: (() -> Color)? = null
    var zeroLayoutPillWidthPxProvider: (() -> Float)? = null
    var zeroLayoutPillHeightPxProvider: (() -> Float)? = null
    var zeroLayoutPillOffsetXPxProvider: (() -> Float)? = null
    var zeroLayoutPillOffsetYPxProvider: (() -> Float)? = null
    var zeroLayoutDockSpanWidthPxProvider: (() -> Float)? = null
    var zeroLayoutStretchPxProvider: (() -> Float)? = null
    var centerZeroLayoutPill: Boolean = false
    var zeroLayoutOrbRevealProvider: (() -> Float)? = null
    var zeroLayoutOrbGapPxProvider: (() -> Float)? = null
    var zeroLayoutOrbDragProvider: (() -> Offset)? = null
    var zeroLayoutOrbRadiusScaleProvider: (() -> Float)? = null
    var zeroLayoutOrbOffsetXPxProvider: (() -> Float)? = null
    var zeroLayoutOrbOffsetYPxProvider: (() -> Float)? = null
    var zeroLayoutOrbFullRadiusDp: Float = 29f
    var zeroLayoutOrbFollowPillRightEdge: Boolean = false

    private var rowX = Float.NaN
    private var rowY = Float.NaN
    private var pillX = Float.NaN
    private var pillY = Float.NaN
    private var pillW = -1
    private var pillH = -1
    private var orbX = Float.NaN
    private var orbY = Float.NaN
    private var orbW = -1
    private var orbH = -1

    fun updateRowCoords(coords: LayoutCoordinates) {
        rowCoords = coords
        val p = coords.positionInRoot()
        if (rowX.isNaN() || abs(p.x - rowX) > 0.25f || abs(p.y - rowY) > 0.25f) {
            rowX = p.x
            rowY = p.y
            layoutVersion++
        }
    }

    fun updatePillCoords(coords: LayoutCoordinates) {
        pillCoords = coords
        val p = coords.positionInRoot()
        val s = coords.size
        if (pillX.isNaN() || abs(p.x - pillX) > 0.25f || abs(p.y - pillY) > 0.25f || s.width != pillW || s.height != pillH) {
            pillX = p.x
            pillY = p.y
            pillW = s.width
            pillH = s.height
            layoutVersion++
        }
    }

    fun updateOrbCoords(coords: LayoutCoordinates) {
        orbCoords = coords
        val p = coords.positionInRoot()
        val s = coords.size
        if (orbX.isNaN() || abs(p.x - orbX) > 0.25f || abs(p.y - orbY) > 0.25f || s.width != orbW || s.height != orbH) {
            orbX = p.x
            orbY = p.y
            orbW = s.width
            orbH = s.height
            layoutVersion++
        }
    }

    fun clearOrb() {
        orbScaleProvider = null
        orbLandOffsetYPxProvider = null
        orbVisibleProvider = null
        orbLiquidProgressProvider = null
        orbLiquidPhaseProvider = null
        orbLiquidAlphaProvider = null
        orbLiquidColorProvider = null
        orbCoords = null
        orbX = Float.NaN
        orbY = Float.NaN
        orbW = -1
        orbH = -1
        layoutVersion++
    }
}

/**
 * Single-pass True-Refraction + Smooth-Min Metaball Fusion AGSL Glass modifier for `LiquidNavigationDock`:
 * replaces Vitro's `glassEffectContainer(spacing = 6.dp)` + Pill `.glassEffect` + Orb `.glassEffect`
 * + separate Shadow FBO + separate Adaptive Veil Canvas with ONE single tight ~960x190px `RenderEffect`,
 * with zero-churn uniform/record caching and automatic `Offscreen` settle caching!
 */
@Composable
internal fun Modifier.trueRefractionFusedDockGlass(
    geometry: DockBatchedGlassGeometry,
    holder: SharedPreBlurredVitroBackdrop,
    fusionSpacing: Dp = 6.dp,
    appIsLight: Boolean,
    blurLevel: Float,
    darkSurfaceFracProvider: () -> Float,
    buoyancyProvider: () -> Float,
    adaptiveVeilProvider: () -> Color,
    fallbackColorProvider: () -> Color,
    fallbackBorderColor: Color,
    suspended: Boolean = false,
    shadowScaleProvider: () -> Float = { 0f },
    pillVisibleProvider: () -> Boolean = { true },
    pressGlowProvider: (
        androidx.compose.ui.unit.Density.(
            pillW: Float,
            pillH: Float,
            pillCx: Float,
            pillCy: Float,
            orbCx: Float,
            orbCy: Float,
            orbHalf: Float,
        ) -> DockAgslPressGlow
    )? = null,
): Modifier {
    val latestHolder by rememberUpdatedState(holder)
    val latestAppIsLight by rememberUpdatedState(appIsLight)
    val latestBlurLevel by rememberUpdatedState(blurLevel.coerceIn(0f, 1f))
    val latestDarkFrac by rememberUpdatedState(darkSurfaceFracProvider)
    val latestBuoyancy by rememberUpdatedState(buoyancyProvider)
    val latestShadowScaleProvider by rememberUpdatedState(shadowScaleProvider)
    val latestPillVisible by rememberUpdatedState(pillVisibleProvider)
    val latestPressGlowProvider by rememberUpdatedState(pressGlowProvider)
    val latestAdaptiveVeil by rememberUpdatedState(adaptiveVeilProvider)
    val latestFallback by rememberUpdatedState(fallbackColorProvider)
    val latestFallbackBorder by rememberUpdatedState(fallbackBorderColor)
    val latestSuspended by rememberUpdatedState(suspended)
    val dockFlipCoordCtx = LocalDualFaceFlipCoordContext.current
    val liveDockSlideTick = LocalDockLiveSlideTickProvider.current

    val dockLayer = rememberGraphicsLayer()
    val drawCache = remember { DockFusedAgslDrawCache() }
    val shader = remember { SharedAgslRuntimeShaderPool.fusedDual() }
    val polarityRefreshTick = remember { mutableIntStateOf(0) }
    val lastKnownAppIsLightRef = remember { booleanArrayOf(appIsLight) }
    SideEffect {
        if (lastKnownAppIsLightRef[0] != appIsLight) {
            lastKnownAppIsLightRef[0] = appIsLight
            // Force atomic RenderEffect rebuild + dockLayer re-record on the next draw pass even if
            // this dock was parked off-screen during a Light <-> Dark theme toggle (e.g. Mini-Dock).
            drawCache.cachedEffect = null
            drawCache.uDark = Float.NaN
            polarityRefreshTick.intValue++
        }
    }
    DisposableEffect(dockLayer) {
        onDispose {
            drawCache.reset()
        }
    }

    return this
        .onGloballyPositioned { coords ->
            geometry.updateRowCoords(coords)
        }
        .drawBehind {
            @Suppress("UNUSED_EXPRESSION")
            geometry.layoutVersion
            @Suppress("UNUSED_EXPRESSION")
            latestHolder.readyTickState.intValue
            @Suppress("UNUSED_EXPRESSION")
            polarityRefreshTick.intValue
            val curAppIsLight = latestAppIsLight
            val liveSlideVal = liveDockSlideTick?.invoke() ?: 0f
            val liveSlideActive = liveSlideVal > 0.0005f
            val rCoords = geometry.rowCoords?.takeIf { it.isAttached } ?: return@drawBehind
            val pCoords = geometry.pillCoords?.takeIf { it.isAttached } ?: return@drawBehind
            val pillSize = pCoords.size
            if (pillSize.width <= 1 || pillSize.height <= 1) return@drawBehind
            val pillPos = runCatching { rCoords.localPositionOf(pCoords, Offset.Zero) }.getOrNull()
                ?.takeIf { it.x.isFinite() && it.y.isFinite() } ?: return@drawBehind

            val bVal = latestBuoyancy()
            val zeroLayoutPillWProvider = geometry.zeroLayoutPillWidthPxProvider
            val livePillWidthPx = if (zeroLayoutPillWProvider != null) {
                zeroLayoutPillWProvider().coerceIn(2f, pillSize.width * 1.10f)
            } else {
                pillSize.width.toFloat()
            }
            val livePillHeightPx = geometry.zeroLayoutPillHeightPxProvider?.invoke()
                ?.coerceIn(2f, pillSize.height * 1.12f)
                ?: pillSize.height.toFloat()
            val zScale = computeGlasmioPressScale(
                widthDp = livePillWidthPx / density,
                heightDp = livePillHeightPx / density,
                puff = bVal,
            )
            val pillHalfW = livePillWidthPx * 0.5f * zScale
            val pillHalfH = livePillHeightPx * 0.5f * zScale
            val pillOffsetX = geometry.zeroLayoutPillOffsetXPxProvider?.invoke() ?: 0f
            val pillCx = if (geometry.centerZeroLayoutPill) {
                pillPos.x + pillSize.width * 0.5f + (geometry.zeroLayoutStretchPxProvider?.invoke() ?: 0f)
            } else {
                pillPos.x + pillOffsetX + livePillWidthPx * 0.5f
            }
            val baseRowCy = pillPos.y + pillSize.height * 0.5f
            val pillCy = baseRowCy + (geometry.zeroLayoutPillOffsetYPxProvider?.invoke() ?: 0f)
            val pillR = minOf(pillHalfW, pillHalfH)

            val orbVisibleNow = geometry.orbVisibleProvider?.invoke() ?: false
            var hasOrb = false
            var orbCx = 0f
            var orbCy = 0f
            var orbHalf = 0f
            val zeroLayoutOrbRevealProvider = geometry.zeroLayoutOrbRevealProvider
            var followOrbRevealNow = 0f
            val compactOrbRadScale = (geometry.zeroLayoutOrbRadiusScaleProvider?.invoke() ?: 1f).coerceIn(0.55f, 1.25f)
            if (zeroLayoutPillWProvider != null && zeroLayoutOrbRevealProvider != null) {
                if (orbVisibleNow) {
                    val orbReveal = zeroLayoutOrbRevealProvider().coerceIn(0f, 1f)
                    val oScale = (geometry.orbScaleProvider?.invoke() ?: 1f).coerceIn(0.6f, 1.35f)
                    val fullOrbHalfPx = geometry.zeroLayoutOrbFullRadiusDp.dp.toPx() * compactOrbRadScale
                    if (geometry.zeroLayoutOrbFollowPillRightEdge) {
                        if (orbReveal > 0.005f) {
                            followOrbRevealNow = orbReveal
                            val gapPx = geometry.zeroLayoutOrbGapPxProvider?.invoke() ?: 8.dp.toPx()
                            val pitchPx = fullOrbHalfPx * 2f + gapPx
                            val tRad = (orbReveal / 0.14f).coerceIn(0f, 1f)
                            val budRadiusScale = 0.94f + 0.06f * (tRad * tRad * (3f - 2f * tRad))
                            orbHalf = fullOrbHalfPx * budRadiusScale * oScale
                            val drag = geometry.zeroLayoutOrbDragProvider?.invoke() ?: Offset.Zero
                            val landY = geometry.orbLandOffsetYPxProvider?.invoke() ?: 0f
                            // Start concentric inside pill's right semicircular cap and bud outward via smin!
                            orbCx = pillCx + pillHalfW - fullOrbHalfPx + pitchPx * orbReveal + drag.x
                            orbCy = pillCy + drag.y + landY
                            hasOrb = true
                        }
                    } else {
                        val minOrbHalfPx = 11.dp.toPx()
                        orbHalf = fullOrbHalfPx * orbReveal * oScale
                        if (orbHalf >= minOrbHalfPx) {
                            val drag = geometry.zeroLayoutOrbDragProvider?.invoke() ?: Offset.Zero
                            val stretchPx = geometry.zeroLayoutStretchPxProvider?.invoke() ?: 0f
                            val gapPx = (geometry.zeroLayoutOrbGapPxProvider?.invoke() ?: 8.dp.toPx()) * orbReveal
                            val baseGapPx = 8.dp.toPx() * orbReveal
                            val dockLeftX = pillPos.x - stretchPx
                            val dockSpanW = geometry.zeroLayoutDockSpanWidthPxProvider?.invoke() ?: pillSize.width.toFloat()
                            val gapDeltaPx = gapPx - baseGapPx
                            val orbOffsetX = geometry.zeroLayoutOrbOffsetXPxProvider?.invoke() ?: 0f
                            val landY = geometry.orbLandOffsetYPxProvider?.invoke() ?: 0f
                            orbCx = dockLeftX + dockSpanW - fullOrbHalfPx * orbReveal + gapDeltaPx + orbOffsetX + drag.x
                            orbCy = baseRowCy + (geometry.zeroLayoutOrbOffsetYPxProvider?.invoke() ?: 0f) + drag.y + landY
                            hasOrb = true
                        }
                    }
                }
            } else {
                val oCoords = if (orbVisibleNow) geometry.orbCoords?.takeIf { it.isAttached } else null
                if (oCoords != null && oCoords.size.width > 2 && oCoords.size.height > 2) {
                    val orbPos = runCatching { rCoords.localPositionOf(oCoords, Offset.Zero) }.getOrNull()
                        ?.takeIf { it.x.isFinite() && it.y.isFinite() }
                    if (orbPos != null) {
                        val oScale = (geometry.orbScaleProvider?.invoke() ?: 1f).coerceIn(0.6f, 1.35f)
                        val minOrbHalfPx = 11.dp.toPx()
                        orbHalf = minOf(oCoords.size.width, oCoords.size.height) * 0.5f * oScale
                        if (orbHalf >= minOrbHalfPx) {
                            val landY = geometry.orbLandOffsetYPxProvider?.invoke() ?: 0f
                            orbCx = orbPos.x + oCoords.size.width * 0.5f
                            orbCy = orbPos.y + oCoords.size.height * 0.5f + landY
                            hasOrb = true
                        }
                    }
                }
            }

            val pillVisibleNow = latestPillVisible()
            if (!pillVisibleNow && !hasOrb) return@drawBehind

            val darkFrac = latestDarkFrac().coerceIn(0f, 1f)
            val lightFrac = 1f - darkFrac
            val h = latestHolder
            val bCoords = h.sourceCoords
            val canRefract = shader != null &&
                !latestSuspended &&
                h.hasBaked &&
                bCoords != null &&
                bCoords.isAttached &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            val rowRelInBackdrop = if (canRefract) {
                resolveBackdropSampleOrigin(bCoords, rCoords, dockFlipCoordCtx)
                    ?.takeIf { it.x.isFinite() && it.y.isFinite() }
            } else {
                null
            }

            if (rowRelInBackdrop != null && shader != null) {
                val blur = latestBlurLevel
                val orbFullHalfPx = (geometry.zeroLayoutOrbFullRadiusDp * compactOrbRadScale + 2f).dp.toPx().coerceAtLeast(1f)
                val orbSizeFrac = if (!hasOrb) {
                    0f
                } else if (geometry.zeroLayoutOrbFollowPillRightEdge) {
                    val tb = ((followOrbRevealNow - 0.05f) / 0.25f).coerceIn(0f, 1f)
                    tb * tb * (3f - 2f * tb)
                } else {
                    ((orbHalf / orbFullHalfPx) - 0.32f).coerceIn(0f, 0.68f) / 0.68f
                }
                val blendPx = fusionSpacing.toPx().coerceAtLeast(0f) * orbSizeFrac
                // Match `rememberIos27Glass(Chrome)` 1:1 across continuous darkFrac!
                val lightBright = ios27LightGlassBrightness(blur)
                val darkBright = 0.36f + blur * 0.28f
                val effBright = lightBright * lightFrac + darkBright * darkFrac
                val lightSat = IOS27_LIGHT_GLASS_SATURATION
                val darkSat = 1.12f
                val effSat = lightSat * lightFrac + darkSat * darkFrac
                val effDimming = 0f
                val lightHi = 0.98f + blur * 0.14f
                val darkHi = 0.94f + blur * 0.14f
                val effHighlight = lightHi * lightFrac + darkHi * darkFrac

                val lightTint = ios27ChromeTint(ios27BaseTintAlpha(blur, isDark = false), isDark = false)
                val darkTint = ios27ChromeTint(ios27BaseTintAlpha(blur, isDark = true), isDark = true)
                val baseTint = premulLerpColor(lightTint, darkTint, darkFrac)
                val adaptiveVeil = latestAdaptiveVeil()

                // Single unified Apple Light Mode floating glass shadow
                val sScale = latestShadowScaleProvider().coerceIn(0f, 1.5f)
                val shadowOp = if (curAppIsLight && sScale > 0.001f) {
                    (AppleFloatingGlassShadowSpec.lightOpacity * sScale * lightFrac).coerceIn(0f, 0.25f)
                } else {
                    0f
                }
                val baseShadowRadPx = AppleFloatingGlassShadowSpec.lightBlurRadiusDp.toPx()
                val baseShadowOffPx = AppleFloatingGlassShadowSpec.lightOffsetYDp.toPx()
                val shadowRadPx = if (shadowOp > 0.001f) baseShadowRadPx * sScale else 0f
                val shadowOffPx = if (shadowOp > 0.001f) baseShadowOffPx * sScale else 0f
                val shadowReservePx = AppleFloatingGlassShadowSpec.padPx(baseShadowRadPx, baseShadowOffPx).toFloat()
                val padPx = maxOf(
                    2f + if (hasOrb) ceil(blendPx * 0.5f) else 0f,
                    shadowReservePx,
                ).toInt()

                var minX = if (pillVisibleNow) pillCx - pillHalfW else orbCx - orbHalf
                var minY = if (pillVisibleNow) pillCy - pillHalfH else orbCy - orbHalf
                var maxX = if (pillVisibleNow) pillCx + pillHalfW else orbCx + orbHalf
                var maxY = if (pillVisibleNow) pillCy + pillHalfH else orbCy + orbHalf
                if (pillVisibleNow && hasOrb) {
                    minX = minOf(minX, orbCx - orbHalf)
                    minY = minOf(minY, orbCy - orbHalf)
                    maxX = maxOf(maxX, orbCx + orbHalf)
                    maxY = maxOf(maxY, orbCy + orbHalf)
                }
                // Anchor dockLayer to the Row's constant outer bounds (expanding only on extreme overdrag)
                // and trim shadow padding cleanly to the physical backdrop viewport edge (matching
                // SinglePassAgslPopoverGlass 1:1) so bottom shadow reserve NEVER pushes `rawSampleY + boxH`
                // past `backdropH` and shifts the refracted background by ~26px on Dock `+` orb handoff!
                val rowW = ceil(size.width).toInt().coerceAtLeast(2)
                val rowH = ceil(size.height).toInt().coerceAtLeast(2)
                val directSz = h.directImageSize
                val rawBackdropW = if (directSz.width > 0) directSz.width.toFloat() else (bCoords?.size?.width ?: 0).toFloat()
                val rawBackdropH = if (directSz.height > 0) directSz.height.toFloat() else (bCoords?.size?.height ?: 0).toFloat()
                val rawBoxLeft = minOf(0, kotlin.math.floor(minX - padPx).toInt())
                val rawBoxTop = minOf(0, kotlin.math.floor(minY - padPx).toInt())
                val rawBoxRight = maxOf(rowW, ceil(maxX + padPx).toInt())
                val rawBoxBottom = maxOf(rowH, ceil(maxY + padPx).toInt())
                val minLocalLeft = if (rawBackdropW > 1f) ceil(-rowRelInBackdrop.x).toInt() else rawBoxLeft
                val minLocalTop = if (rawBackdropH > 1f) ceil(-rowRelInBackdrop.y).toInt() else rawBoxTop
                val maxLocalRight = if (rawBackdropW > 1f) kotlin.math.floor(rawBackdropW - rowRelInBackdrop.x).toInt() else rawBoxRight
                val maxLocalBottom = if (rawBackdropH > 1f) kotlin.math.floor(rawBackdropH - rowRelInBackdrop.y).toInt() else rawBoxBottom
                val boxLeft = if (rawBoxLeft < minLocalLeft && minLocalLeft < rawBoxRight - 2) minLocalLeft else rawBoxLeft
                val boxTop = if (rawBoxTop < minLocalTop && minLocalTop < rawBoxBottom - 2) minLocalTop else rawBoxTop
                val boxRight = if (rawBoxRight > maxLocalRight && maxLocalRight > boxLeft + 2) maxLocalRight else rawBoxRight
                val boxBottom = if (!liveSlideActive && rawBoxBottom > maxLocalBottom && maxLocalBottom > boxTop + 2) {
                    maxLocalBottom
                } else {
                    rawBoxBottom
                }
                val boxW = (boxRight - boxLeft).coerceAtLeast(2)
                val boxH = (boxBottom - boxTop).coerceAtLeast(2)

                val f0x = if (pillVisibleNow) pillCx - boxLeft else orbCx - boxLeft
                val f0y = if (pillVisibleNow) pillCy - boxTop else orbCy - boxTop
                val f0w = if (pillVisibleNow) pillHalfW else orbHalf
                val f0h = if (pillVisibleNow) pillHalfH else orbHalf
                val r0 = if (pillVisibleNow) pillR else orbHalf
                val hasSecondShape = pillVisibleNow && hasOrb
                val f1x = if (hasSecondShape) orbCx - boxLeft else 0f
                val f1y = if (hasSecondShape) orbCy - boxTop else 0f
                val f1Half = if (hasSecondShape) orbHalf else 0f
                val hasSecondF = if (hasSecondShape) 1f else 0f
                val effBlendPx = if (hasSecondShape) blendPx else 0f
                val bevelPx = 12.dp.toPx()
                val depthPx = 26.dp.toPx()
                val tintA = baseTint.alpha * AGSL_GLASS_TINT_ALPHA_SCALE
                val veilA = adaptiveVeil.alpha.coerceIn(0f, 0.92f)
                val glow = latestPressGlowProvider?.invoke(
                    this,
                    livePillWidthPx,
                    livePillHeightPx,
                    pillCx,
                    pillCy,
                    orbCx,
                    orbCy,
                    if (hasOrb) orbHalf else 0f,
                ) ?: DockAgslPressGlow.None
                val glowActive = glow.isActive
                val glowCx = if (glowActive) glow.centerX - boxLeft.toFloat() else 0f
                val glowCy = if (glowActive) glow.centerY - boxTop.toFloat() else 0f
                val glowRx = if (glowActive) glow.radiusX.coerceAtLeast(1f) else 1f
                val glowRy = if (glowActive) glow.radiusY.coerceAtLeast(1f) else 1f
                val glowBig = if (glowActive) glow.bigOpacity.coerceIn(0f, 1f) else 0f
                val glowLit = if (glowActive) glow.littleOpacity.coerceIn(0f, 1f) else 0f
                val glowGain = if (glowActive) glow.dodgeGain else 1.667f
                val glowTarget = if (glowActive) glow.targetMask else 0f

                val rawLiqAlpha = if (hasOrb) {
                    (geometry.orbLiquidAlphaProvider?.invoke() ?: 0f).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val liqActiveNow = rawLiqAlpha > 0.002f
                val liqProg = if (liqActiveNow) (geometry.orbLiquidProgressProvider?.invoke() ?: 0f).coerceIn(0f, 1f) else 0f
                val liqPhase = if (liqActiveNow) (geometry.orbLiquidPhaseProvider?.invoke() ?: 0f) else 0f
                val liqAlpha = if (liqActiveNow) rawLiqAlpha else 0f
                val liqTargetIsFrame0 = if (pillVisibleNow) 0f else 1f
                val liqCol = if (liqActiveNow) (geometry.orbLiquidColorProvider?.invoke() ?: Color.White) else Color.White
                val liqR = liqCol.red
                val liqG = liqCol.green
                val liqB = liqCol.blue

                val backdropW = rawBackdropW.coerceAtLeast(boxW.toFloat())
                val backdropH = rawBackdropH.coerceAtLeast(boxH.toFloat())
                val rawSampleX = rowRelInBackdrop.x + boxLeft.toFloat()
                val rawSampleY = rowRelInBackdrop.y + boxTop.toFloat()
                val clampedSample = if (liveSlideActive) {
                    // Live vertical Dock slide: keep Y strictly unclamped in world space so book covers
                    // stay stationary behind the descending/rising glass Dock instead of freezing & dragging!
                    val maxX = (backdropW - boxW.toFloat()).coerceAtLeast(0f)
                    Offset(x = rawSampleX.coerceIn(0f, maxX), y = rawSampleY)
                } else {
                    computeClampedBackdropSampleOrigin(
                        rawSampleX = rawSampleX,
                        rawSampleY = rawSampleY,
                        boxW = boxW,
                        boxH = boxH,
                        backdropW = backdropW,
                        backdropH = backdropH,
                    )
                }

                val useDirectTab0Bottom = !liveSlideActive &&
                    h.canDirectSampleTab0Bottom(clampedSample.y, boxH.toFloat())
                val activeSourceLayer = if (useDirectTab0Bottom) h.directBottomLayer else h.outputLayer
                val activeBakeVersion = if (useDirectTab0Bottom) h.bottomBakeVersion else h.bakeVersion
                val directBotTransformChanged = useDirectTab0Bottom && (
                    drawCache.lastDirectBotTop.isNaN() ||
                        abs(h.directBottomTopPx - drawCache.lastDirectBotTop) > 0.25f ||
                        abs(h.directBottomInvSx - drawCache.lastDirectBotInvSx) > 0.0005f ||
                        abs(h.directBottomInvSy - drawCache.lastDirectBotInvSy) > 0.0005f
                    )

                val geoChanged = boxLeft != drawCache.lastBoxLeft ||
                    boxTop != drawCache.lastBoxTop ||
                    boxW != drawCache.lastBoxW ||
                    boxH != drawCache.lastBoxH ||
                    drawCache.lastOutputLayer !== activeSourceLayer ||
                    directBotTransformChanged ||
                    drawCache.lastRelX.isNaN() ||
                    abs(clampedSample.x - drawCache.lastRelX) > 0.25f ||
                    abs(clampedSample.y - drawCache.lastRelY) > 0.25f

                val uniformsChanged = drawCache.cachedEffect == null ||
                    boxW != drawCache.lastBoxW ||
                    boxH != drawCache.lastBoxH ||
                    !nearEq(drawCache.uF0x, f0x, 0.2f) ||
                    !nearEq(drawCache.uF0y, f0y, 0.2f) ||
                    !nearEq(drawCache.uF0w, f0w, 0.2f) ||
                    !nearEq(drawCache.uF0h, f0h, 0.2f) ||
                    !nearEq(drawCache.uR0, r0, 0.2f) ||
                    !nearEq(drawCache.uHasSecond, hasSecondF) ||
                    (hasSecondShape && (
                        !nearEq(drawCache.uF1x, f1x, 0.2f) ||
                            !nearEq(drawCache.uF1y, f1y, 0.2f) ||
                            !nearEq(drawCache.uF1w, f1Half, 0.2f) ||
                            !nearEq(drawCache.uF1h, f1Half, 0.2f) ||
                            !nearEq(drawCache.uR1, f1Half, 0.2f)
                        )) ||
                    !nearEq(drawCache.uBlend, effBlendPx, 0.1f) ||
                    !nearEq(drawCache.uDensity, density) ||
                    !nearEq(drawCache.uBevel, bevelPx, 0.1f) ||
                    !nearEq(drawCache.uDepth, depthPx, 0.1f) ||
                    !nearEq(drawCache.uSat, effSat) ||
                    !nearEq(drawCache.uBright, effBright) ||
                    !nearEq(drawCache.uDark, darkFrac) ||
                    !nearEq(drawCache.uDim, effDimming) ||
                    !nearEq(drawCache.uHi, effHighlight) ||
                    !nearEq(drawCache.uTintR, baseTint.red) ||
                    !nearEq(drawCache.uTintG, baseTint.green) ||
                    !nearEq(drawCache.uTintB, baseTint.blue) ||
                    !nearEq(drawCache.uTintA, tintA) ||
                    !nearEq(drawCache.uVeilR, adaptiveVeil.red) ||
                    !nearEq(drawCache.uVeilG, adaptiveVeil.green) ||
                    !nearEq(drawCache.uVeilB, adaptiveVeil.blue) ||
                    !nearEq(drawCache.uVeilA, veilA) ||
                    !nearEq(drawCache.uShadR, shadowRadPx, 0.1f) ||
                    !nearEq(drawCache.uShadO, shadowOffPx, 0.1f) ||
                    !nearEq(drawCache.uShadOp, shadowOp) ||
                    !nearEq(drawCache.uGlowCx, glowCx, 0.25f) ||
                    !nearEq(drawCache.uGlowCy, glowCy, 0.25f) ||
                    !nearEq(drawCache.uGlowRx, glowRx, 0.25f) ||
                    !nearEq(drawCache.uGlowRy, glowRy, 0.25f) ||
                    !nearEq(drawCache.uGlowBig, glowBig) ||
                    !nearEq(drawCache.uGlowLit, glowLit) ||
                    !nearEq(drawCache.uGlowGain, glowGain) ||
                    !nearEq(drawCache.uGlowTarget, glowTarget) ||
                    !nearEq(drawCache.uLiqAlpha, liqAlpha) ||
                    (liqActiveNow && (
                        !nearEq(drawCache.uLiqProg, liqProg, 0.001f) ||
                            !nearEq(drawCache.uLiqPhase, liqPhase, 0.002f) ||
                            !nearEq(drawCache.uLiqTarget, liqTargetIsFrame0) ||
                            !nearEq(drawCache.uLiqR, liqR) ||
                            !nearEq(drawCache.uLiqG, liqG) ||
                            !nearEq(drawCache.uLiqB, liqB)
                        ))

                val bakeChanged = activeBakeVersion != drawCache.lastBakeVersion
                val darkPolarityCrossed = drawCache.uDark.isNaN() ||
                    (drawCache.uDark < 0.5f) != (darkFrac < 0.5f)
                if (geoChanged || uniformsChanged || bakeChanged) {
                    drawCache.stableFrames = 0
                } else {
                    drawCache.stableFrames = (drawCache.stableFrames + 1).coerceAtMost(8)
                }
                drawCache.lastBakeVersion = activeBakeVersion

                if (dockLayer.compositingStrategy != LayerCompositingStrategy.Auto) {
                    dockLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }

                if (geoChanged || bakeChanged || darkPolarityCrossed) {
                    dockLayer.clip = true
                    dockLayer.record(size = IntSize(boxW, boxH)) {
                        if (liveSlideActive) {
                            drawRect(if (darkFrac >= 0.5f) Color.Black else Color.White)
                        }
                        if (useDirectTab0Bottom) {
                            withTransform({
                                translate(
                                    left = -clampedSample.x,
                                    top = -clampedSample.y + h.directBottomTopPx,
                                )
                                scale(
                                    scaleX = h.directBottomInvSx,
                                    scaleY = h.directBottomInvSy,
                                    pivot = Offset.Zero,
                                )
                            }) {
                                drawLayer(h.directBottomLayer)
                            }
                        } else {
                            translate(
                                left = -clampedSample.x,
                                top = -clampedSample.y,
                            ) {
                                drawLayer(h.outputLayer)
                            }
                        }
                    }
                    drawCache.lastBoxLeft = boxLeft
                    drawCache.lastBoxTop = boxTop
                    drawCache.lastBoxW = boxW
                    drawCache.lastBoxH = boxH
                    drawCache.lastRelX = clampedSample.x
                    drawCache.lastRelY = clampedSample.y
                    drawCache.lastOutputLayer = activeSourceLayer
                    if (useDirectTab0Bottom) {
                        drawCache.lastDirectBotTop = h.directBottomTopPx
                        drawCache.lastDirectBotInvSx = h.directBottomInvSx
                        drawCache.lastDirectBotInvSy = h.directBottomInvSy
                    } else {
                        drawCache.lastDirectBotTop = Float.NaN
                        drawCache.lastDirectBotInvSx = Float.NaN
                        drawCache.lastDirectBotInvSy = Float.NaN
                    }
                }

                if (uniformsChanged) {
                    val (lx, ly) = FUSED_DOCK_DEFAULT_LIGHT_DIR
                    shader.setFloatUniform("uViewSize", boxW.toFloat(), boxH.toFloat())
                    shader.setFloatUniform("uFrame0", f0x, f0y, f0w, f0h)
                    shader.setFloatUniform("uRadius0", r0)
                    shader.setFloatUniform("uFrame1", f1x, f1y, f1Half, f1Half)
                    shader.setFloatUniform("uRadius1", f1Half)
                    shader.setFloatUniform("uHasSecond", hasSecondF)
                    shader.setFloatUniform("uBlend", effBlendPx)
                    shader.setFloatUniform("uDensity", density)
                    shader.setFloatUniform("uBevel", bevelPx)
                    shader.setFloatUniform("uDepth", depthPx)
                    shader.setFloatUniform("uSaturation", effSat)
                    shader.setFloatUniform("uBrightness", effBright)
                    shader.setFloatUniform("uDark", darkFrac)
                    shader.setFloatUniform("uDimming", effDimming)
                    shader.setFloatUniform("uHighlight", effHighlight)
                    shader.setFloatUniform("uLight", lx, ly)
                    shader.setFloatUniform("uTint", baseTint.red, baseTint.green, baseTint.blue, tintA)
                    shader.setFloatUniform("uAdaptiveVeil", adaptiveVeil.red, adaptiveVeil.green, adaptiveVeil.blue, veilA)
                    shader.setFloatUniform("uShadow", shadowRadPx, shadowOffPx, shadowOp)
                    shader.setFloatUniform("uGlowPosRad", glowCx, glowCy, glowRx, glowRy)
                    shader.setFloatUniform("uGlowParams", glowBig, glowLit, glowGain, glowTarget)
                    shader.setFloatUniform("uOrbLiquid", liqProg, liqPhase, liqAlpha, liqTargetIsFrame0)
                    shader.setFloatUniform("uOrbLiquidColor", liqR, liqG, liqB, 0f)
                    val eff = AndroidRenderEffect
                        .createRuntimeShaderEffect(shader, "backdrop")
                        .asComposeRenderEffect()
                    drawCache.cachedEffect = eff
                    drawCache.uF0x = f0x
                    drawCache.uF0y = f0y
                    drawCache.uF0w = f0w
                    drawCache.uF0h = f0h
                    drawCache.uR0 = r0
                    drawCache.uF1x = f1x
                    drawCache.uF1y = f1y
                    drawCache.uF1w = f1Half
                    drawCache.uF1h = f1Half
                    drawCache.uR1 = f1Half
                    drawCache.uHasSecond = hasSecondF
                    drawCache.uBlend = effBlendPx
                    drawCache.uDensity = density
                    drawCache.uBevel = bevelPx
                    drawCache.uDepth = depthPx
                    drawCache.uSat = effSat
                    drawCache.uBright = effBright
                    drawCache.uDark = darkFrac
                    drawCache.uDim = effDimming
                    drawCache.uHi = effHighlight
                    drawCache.uTintR = baseTint.red
                    drawCache.uTintG = baseTint.green
                    drawCache.uTintB = baseTint.blue
                    drawCache.uTintA = tintA
                    drawCache.uVeilR = adaptiveVeil.red
                    drawCache.uVeilG = adaptiveVeil.green
                    drawCache.uVeilB = adaptiveVeil.blue
                    drawCache.uVeilA = veilA
                    drawCache.uShadR = shadowRadPx
                    drawCache.uShadO = shadowOffPx
                    drawCache.uShadOp = shadowOp
                    drawCache.uGlowCx = glowCx
                    drawCache.uGlowCy = glowCy
                    drawCache.uGlowRx = glowRx
                    drawCache.uGlowRy = glowRy
                    drawCache.uGlowBig = glowBig
                    drawCache.uGlowLit = glowLit
                    drawCache.uGlowGain = glowGain
                    drawCache.uGlowTarget = glowTarget
                    drawCache.uLiqProg = liqProg
                    drawCache.uLiqPhase = liqPhase
                    drawCache.uLiqAlpha = liqAlpha
                    drawCache.uLiqTarget = liqTargetIsFrame0
                    drawCache.uLiqR = liqR
                    drawCache.uLiqG = liqG
                    drawCache.uLiqB = liqB
                    dockLayer.renderEffect = eff
                }

                // Draw single-consumer `dockLayer` directly: on Android 16 HWUI, wrapping a
                // RenderEffect RenderNode inside an Offscreen GraphicsLayer executes BOTH layers
                // on every frame (wasting an extra 1080x306 FBO copy with zero caching benefit).
                translate(left = boxLeft.toFloat(), top = boxTop.toFloat()) {
                    drawLayer(dockLayer)
                }
            } else {
                // Suspended / fallback crisp vector pill + orb
                val fb = latestFallback()
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.5.dp.toPx())
                if (pillVisibleNow) {
                    drawRoundRect(
                        color = fb,
                        topLeft = Offset(pillCx - pillHalfW, pillCy - pillHalfH),
                        size = Size(pillHalfW * 2f, pillHalfH * 2f),
                        cornerRadius = CornerRadius(pillR, pillR),
                    )
                    drawRoundRect(
                        color = latestFallbackBorder,
                        topLeft = Offset(pillCx - pillHalfW, pillCy - pillHalfH),
                        size = Size(pillHalfW * 2f, pillHalfH * 2f),
                        cornerRadius = CornerRadius(pillR, pillR),
                        style = stroke,
                    )
                }
                if (hasOrb) {
                    drawCircle(color = fb, radius = orbHalf, center = Offset(orbCx, orbCy))
                    drawCircle(color = latestFallbackBorder, radius = orbHalf, center = Offset(orbCx, orbCy), style = stroke)
                }
            }
        }
}
