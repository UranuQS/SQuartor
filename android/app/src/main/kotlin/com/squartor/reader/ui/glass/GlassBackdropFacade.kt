package com.squartor.reader.ui.glass

import android.os.Build
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.ScrollEdgeEffectStyle
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.glassEffect
import io.github.itshedimisawi.vitro.glassEffectContainer
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import io.github.itshedimisawi.vitro.scrollEdgeEffect

/**
 * Single public backdrop/scene facade sealing `io.github.itshedimisawi.vitro.*` and
 * `com.kyant.backdrop.*` behind `com.squartor.reader.ui.glass`.
 *
 * Business layers (`ui/screens/`, `ui/reader/`) MUST use these facade symbols and the 5 canonical
 * Liquid Glass primitives rather than importing Vitro or Kyant0 types directly.
 */
typealias GlassSceneBackdrop = GlassBackdrop
typealias GlassLayerBackdrop = Backdrop
typealias GlassSceneLayerBackdrop = LayerBackdrop
typealias GlassScrollEdgeStyle = ScrollEdgeEffectStyle

val LocalGlassSurfaceDark
    get() = LocalGlassDarkTheme

/**
 * Carries the live unblurred Reader page [GlassLayerBackdrop] past `ReaderMorphingSheetHost`'s
 * `LocalKyantBackdrop provides null` boundary so ghosted typography sliders (`字号 / 字重 / 行距 /
 * 段距 / 字距 / 页边距`) refract the actual reflowing book text at 1:1 resolution instead of
 * falling back to an opaque card surface.
 */
val LocalReaderPageKyantBackdrop = compositionLocalOf<GlassLayerBackdrop?> { null }

/**
 * Adapts an already-recorded [GlassSceneBackdrop] (Vitro `GraphicsLayer`) into a
 * [GlassLayerBackdrop] (Kyant `Backdrop`) with zero extra FBO recording.
 */
@Composable
fun rememberGlassSceneLayerBackdropAdapter(
    sourceBackdrop: GlassSceneBackdrop?,
    sourceCoordsProvider: () -> LayoutCoordinates?,
    fallbackBackgroundColor: Color,
): GlassLayerBackdrop? {
    val latestCoordsProvider = rememberUpdatedState(sourceCoordsProvider)
    val latestFallbackBg = rememberUpdatedState(fallbackBackgroundColor)
    val layer = remember(sourceBackdrop) {
        sourceBackdrop?.let { com.squartor.reader.extractVitroBackdropLayer(it) }
    }
    return remember(layer) {
        if (layer == null) {
            null
        } else {
            VitroSceneKyantBackdrop(
                layer = layer,
                sourceCoordsProvider = { latestCoordsProvider.value.invoke() },
                fallbackBackgroundColorProvider = { latestFallbackBg.value },
            )
        }
    }
}

private class VitroSceneKyantBackdrop(
    private val layer: GraphicsLayer,
    private val sourceCoordsProvider: () -> LayoutCoordinates?,
    private val fallbackBackgroundColorProvider: () -> Color,
) : Backdrop {
    override val isCoordinatesDependent: Boolean = true
    private val inverseScope: GraphicsLayerScope = GraphicsLayerScope()

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        drawRect(color = fallbackBackgroundColorProvider())
        val targetCoords = coordinates?.takeIf { it.isAttached } ?: return
        val srcCoords = sourceCoordsProvider()?.takeIf { it.isAttached } ?: return
        if (layer.size.width <= 0 || layer.size.height <= 0) return
        val offset = try {
            srcCoords.localPositionOf(targetCoords, Offset.Zero)
        } catch (_: Exception) {
            targetCoords.positionInWindow() - srcCoords.positionInWindow()
        }
        withTransform({
            if (layerBlock != null) {
                inverseScope.scaleX = 1f
                inverseScope.scaleY = 1f
                inverseScope.translationX = 0f
                inverseScope.translationY = 0f
                inverseScope.transformOrigin = TransformOrigin(0f, 0f)
                inverseScope.layerBlock()
                val sx = inverseScope.scaleX
                val sy = inverseScope.scaleY
                if (sx != 1f || sy != 1f) {
                    scale(
                        scaleX = if (sx != 0f) 1f / sx else 1f,
                        scaleY = if (sy != 0f) 1f / sy else 1f,
                        pivot = Offset.Zero,
                    )
                }
            }
            translate(left = -offset.x, top = -offset.y)
        }) {
            drawLayer(layer)
        }
    }
}

@Composable
fun rememberGlassSceneBackdrop(): GlassSceneBackdrop = rememberGlassBackdrop()

fun Modifier.glassSceneBackdrop(backdrop: GlassSceneBackdrop): Modifier =
    this.glassBackdrop(backdrop)

/**
 * Root-provided Hero backdrop cover patch overlay host so hoisted subpage Liquid Glass docks
 * (`RecentReadingFullScreenPage`, `OnlineComicUpdatesPage`) NEVER refract an empty canvas hole
 * when the origin cover hides (`heroSlotAlpha == 0f`) during Hero launch and close landing.
 */
@Stable
internal class HeroBackdropPatchOverlayHost(
    val isFreezeActive: () -> Boolean,
    val patchSignature: () -> Long,
    val drawPatches: DrawScope.(LayoutCoordinates?) -> Unit,
    val onBackdropRecorded: () -> Unit,
)

internal val LocalHeroBackdropPatchOverlayHost =
    staticCompositionLocalOf<HeroBackdropPatchOverlayHost?> { null }

/**
 * Records [backdrop] for a subpage open-canvas layer and automatically freezes ONE Offscreen
 * snapshot with active Hero cover patches stamped back into the glass backdrop during Hero
 * flights, while keeping the on-screen draw untouched (zero double cover, zero white/black hole
 * snap inside hoisted `z=66f` Liquid Glass Mini-Docks on Open Frame 0 or Close unmount).
 */
@Composable
fun Modifier.glassSceneBackdropWithHeroPatchFreeze(
    backdrop: GlassSceneBackdrop,
    freezeDirectWhen: () -> Boolean = { true },
): Modifier {
    val heroPatchHost = LocalHeroBackdropPatchOverlayHost.current
    val sharedLayer = remember(backdrop) {
        com.squartor.reader.extractVitroBackdropLayer(backdrop)
    }
    if (heroPatchHost == null || sharedLayer == null) {
        return this.glassSceneBackdrop(backdrop)
    }
    val coordsRef = remember(backdrop) { arrayOfNulls<LayoutCoordinates>(1) }
    val freezeState = remember(sharedLayer) {
        object {
            var recorded = false
            var size = IntSize.Zero
            var patchSig = Long.MIN_VALUE
            fun release() {
                if (recorded) {
                    recorded = false
                    size = IntSize.Zero
                    patchSig = Long.MIN_VALUE
                    sharedLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }
            }
        }
    }
    DisposableEffect(sharedLayer) {
        onDispose { freezeState.release() }
    }
    return this
        .onGloballyPositioned { coords ->
            if (coords.isAttached) {
                coordsRef[0] = coords
                writeAttachedVitroBackdropCoordinates(backdrop, coords)
            }
        }
        .drawWithContent {
            if (freezeDirectWhen() && heroPatchHost.isFreezeActive()) {
                val w = size.width.toInt().coerceAtLeast(1)
                val h = size.height.toInt().coerceAtLeast(1)
                val sz = IntSize(w, h)
                val curPatchSig = heroPatchHost.patchSignature()
                if (!freezeState.recorded ||
                    freezeState.size != sz ||
                    freezeState.patchSig != curPatchSig
                ) {
                    sharedLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                    sharedLayer.record(size = sz) {
                        this@drawWithContent.drawContent()
                        heroPatchHost.drawPatches(this, coordsRef[0])
                    }
                    freezeState.recorded = true
                    freezeState.size = sz
                    freezeState.patchSig = curPatchSig
                    heroPatchHost.onBackdropRecorded()
                }
                this@drawWithContent.drawContent()
            } else {
                freezeState.release()
                val w = size.width.toInt().coerceAtLeast(1)
                val h = size.height.toInt().coerceAtLeast(1)
                sharedLayer.record(size = IntSize(w, h)) {
                    this@drawWithContent.drawContent()
                }
                drawLayer(sharedLayer)
            }
        }
}

/**
 * Unified pre-blurred Single-Pass AGSL backdrop bundle for all standalone full-screen subpages
 * and modal hosts, guaranteeing 1:1 optical, refraction, and `BigGlow+LittleGlow` parity with
 * the root shell without duplicating boilerplate in `ui/screens/`.
 */
@Stable
class SubpageGlassPreBlurBundle internal constructor(
    val sourceBackdrop: GlassSceneBackdrop,
    val effectiveBackdrop: GlassSceneBackdrop,
    internal val preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop>,
    val preBlurredLayers: List<GraphicsLayer>,
    internal val preBlur: SharedPreBlurredVitroBackdrop,
    internal val usePreBlur: Boolean,
    internal val preBlurDp: Float,
    internal val preBlurScale: Float,
    internal val coordsRef: Array<LayoutCoordinates?>,
    internal val coordsReadyState: MutableState<Boolean>,
    internal val lastFullFrameBakeRef: BooleanArray,
    internal val wasHeroFrozenRef: BooleanArray,
    internal val refreshTickState: MutableIntState,
    internal val lastRefreshTickRef: IntArray,
) {
    fun requestRefresh() {
        refreshTickState.intValue = refreshTickState.intValue + 1
    }
}

@Composable
fun rememberSubpageGlassPreBlurBundle(
    readingStyle: ReadingStyle,
    isLight: Boolean,
    enabled: Boolean = true,
): SubpageGlassPreBlurBundle {
    val isRobolectric = remember { Build.FINGERPRINT.contains("robolectric", ignoreCase = true) }
    val sourceBackdrop = rememberGlassSceneBackdrop()
    val preBlurScale = resolvePreBlurDownsampleScale(
        blurLevel = readingStyle.glassBlurLevel,
        liquidPreBlurScale = RenderPerfLabState.preBlurResolution.scale,
    )
    val preBlurDp = computeSharedPreBlurFullResDp(
        blurLevel = readingStyle.glassBlurLevel,
    )
    val usePreBlur = enabled && !isRobolectric && preBlurScale > 0f && preBlurDp > 0.01f
    val preBlur = rememberSharedPreBlurredVitroBackdrop(enabled = usePreBlur)
    val coordsRef = remember(sourceBackdrop) { arrayOfNulls<LayoutCoordinates>(1) }
    val coordsReadyState = remember(sourceBackdrop) { mutableStateOf(false) }
    val lastFullFrameBakeRef = remember(sourceBackdrop) { booleanArrayOf(false) }
    val wasHeroFrozenRef = remember(sourceBackdrop) { booleanArrayOf(false) }
    val refreshTickState = remember(sourceBackdrop) { mutableIntStateOf(0) }
    val lastRefreshTickRef = remember(sourceBackdrop) { intArrayOf(0) }

    DisposableEffect(preBlur) {
        onDispose { preBlur.releaseOffscreen() }
    }
    LaunchedEffect(usePreBlur, coordsReadyState.value, isLight, readingStyle.glassBlurLevel) {
        if (usePreBlur && coordsReadyState.value) {
            withFrameNanos { }
            preBlur.notifyReadyIfBaked()
        }
    }

    val parentBackdrops = LocalPreBlurredVitroBackdrops.current
    val parentLayers = LocalPreBlurredVitroLayers.current
    val preBlurredBackdrops = remember(usePreBlur, preBlur, parentBackdrops) {
        if (usePreBlur && preBlur.backdrop != null) parentBackdrops + preBlur else parentBackdrops
    }
    val preBlurredLayers = remember(usePreBlur, preBlur, parentLayers) {
        if (usePreBlur && preBlur.backdrop != null) parentLayers + preBlur.outputLayer else parentLayers
    }
    val effectiveBackdrop = if (usePreBlur && preBlur.backdrop != null) {
        preBlur.backdrop
    } else {
        sourceBackdrop
    }
    return remember(
        sourceBackdrop,
        effectiveBackdrop,
        preBlurredBackdrops,
        preBlurredLayers,
        preBlur,
        usePreBlur,
        preBlurDp,
        preBlurScale,
    ) {
        SubpageGlassPreBlurBundle(
            sourceBackdrop = sourceBackdrop,
            effectiveBackdrop = effectiveBackdrop,
            preBlurredBackdrops = preBlurredBackdrops,
            preBlurredLayers = preBlurredLayers,
            preBlur = preBlur,
            usePreBlur = usePreBlur,
            preBlurDp = preBlurDp,
            preBlurScale = preBlurScale,
            coordsRef = coordsRef,
            coordsReadyState = coordsReadyState,
            lastFullFrameBakeRef = lastFullFrameBakeRef,
            wasHeroFrozenRef = wasHeroFrozenRef,
            refreshTickState = refreshTickState,
            lastRefreshTickRef = lastRefreshTickRef,
        )
    }
}

@Composable
fun ProvideSubpageGlassPreBlur(
    bundle: SubpageGlassPreBlurBundle,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalPreBlurredVitroBackdrops provides bundle.preBlurredBackdrops,
        LocalPreBlurredVitroLayers provides bundle.preBlurredLayers,
        content = content,
    )
}

@Composable
fun Modifier.subpageGlassSceneBackdrop(
    bundle: SubpageGlassPreBlurBundle,
    fullFrameBakeProvider: () -> Boolean = { false },
    topBandDp: Dp = 156.dp,
    bottomBandDp: Dp = 188.dp,
    topOnly: Boolean = false,
    topOnlyFraction: Float = 0.28f,
    topOnlyMinBakeIntervalMs: Long = 28L,
    topOnlyMinBakeIntervalMsProvider: (() -> Long)? = null,
    useHeroPatchFreeze: Boolean = false,
    recordBackingColor: Color = Color.Unspecified,
    recordAndBakeEnabledProvider: (() -> Boolean)? = null,
    contentDrawsOpaqueBacking: Boolean = false,
): Modifier {
    val heroPatchHost = if (useHeroPatchFreeze) LocalHeroBackdropPatchOverlayHost.current else null
    val backingRecordLayer = if (recordBackingColor.isSpecified && !useHeroPatchFreeze) {
        remember(bundle.sourceBackdrop) {
            com.squartor.reader.extractVitroBackdropLayer(bundle.sourceBackdrop)
        }
    } else {
        null
    }
    val singlePassContentLayer = if (backingRecordLayer != null && !contentDrawsOpaqueBacking) {
        androidx.compose.ui.graphics.rememberGraphicsLayer()
    } else {
        null
    }
    val wasRecordEnabledRef = remember(bundle) { booleanArrayOf(true) }
    val recordMod = when {
        useHeroPatchFreeze -> Modifier.glassSceneBackdropWithHeroPatchFreeze(bundle.sourceBackdrop)
        backingRecordLayer != null -> Modifier
        else -> Modifier.glassSceneBackdrop(bundle.sourceBackdrop)
    }
    return this
        .onGloballyPositioned { coords ->
            if (coords.isAttached) {
                bundle.coordsRef[0] = coords
                if (backingRecordLayer != null) {
                    writeAttachedVitroBackdropCoordinates(bundle.sourceBackdrop, coords)
                }
                if (!bundle.coordsReadyState.value) bundle.coordsReadyState.value = true
            }
        }
        .drawWithContent {
            val recordEnabledNow = recordAndBakeEnabledProvider?.invoke() ?: true
            val justEnabledRecord = !wasRecordEnabledRef[0] && recordEnabledNow
            wasRecordEnabledRef[0] = recordEnabledNow
            if (!recordEnabledNow) {
                this@drawWithContent.drawContent()
                return@drawWithContent
            }
            val curRefreshTick = bundle.refreshTickState.intValue
            val heroFreeze = heroPatchHost != null && heroPatchHost.isFreezeActive()
            val heroFreezeExited = bundle.wasHeroFrozenRef[0] && !heroFreeze
            val curHeroPatchSig = if (heroFreeze) heroPatchHost.patchSignature() else 0L
            val heroPatchDirty = curHeroPatchSig != bundle.preBlur.bakedHeroPatchSignature || heroFreezeExited
            val refreshRequested = curRefreshTick != bundle.lastRefreshTickRef[0]
            val fullBlurPx = bundle.preBlurDp.dp.toPx()
            val fullFrameNow = fullFrameBakeProvider()
            val modeTransitioned = bundle.lastFullFrameBakeRef[0] != fullFrameNow
            val forceImmediateBake = modeTransitioned || justEnabledRecord || heroPatchDirty || refreshRequested
            val w = size.width.roundToInt().coerceAtLeast(1)
            val h = size.height.roundToInt().coerceAtLeast(1)
            val resolvedTopOnlyMinBakeMs = topOnlyMinBakeIntervalMsProvider?.invoke() ?: topOnlyMinBakeIntervalMs
            val skipBackingRecordForThrottle = if (bundle.usePreBlur && !forceImmediateBake) {
                if (heroFreeze && bundle.preBlur.hasBaked) {
                    true
                } else {
                    val expectedMinMs = when {
                        fullFrameNow -> 48L
                        topOnly -> resolvedTopOnlyMinBakeMs
                        else -> 28L
                    }
                    val expectedRegionH = when {
                        fullFrameNow -> h
                        topOnly -> (h * topOnlyFraction.coerceIn(0.20f, 1f)).roundToInt().coerceIn(4, h)
                        else -> topBandDp.toPx().roundToInt().coerceIn(8, h) +
                            bottomBandDp.toPx().roundToInt().coerceIn(8, h)
                    }
                    bundle.preBlur.willSkipBakeForThrottle(
                        widthPx = w,
                        heightPx = h,
                        fullResBlurPx = fullBlurPx,
                        downsampleScale = bundle.preBlurScale,
                        minBakeIntervalMs = expectedMinMs,
                        heroPatchSignature = curHeroPatchSig,
                        expectedRegionHeightPx = expectedRegionH,
                        requireFullFrame = fullFrameNow,
                    )
                }
            } else {
                false
            }
            if (backingRecordLayer != null && !skipBackingRecordForThrottle) {
                if (contentDrawsOpaqueBacking) {
                    backingRecordLayer.record(size = IntSize(w, h)) {
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(backingRecordLayer)
                } else if (singlePassContentLayer != null) {
                    singlePassContentLayer.record(size = IntSize(w, h)) {
                        this@drawWithContent.drawContent()
                    }
                    backingRecordLayer.record(size = IntSize(w, h)) {
                        drawRect(recordBackingColor)
                        drawLayer(singlePassContentLayer)
                    }
                    drawLayer(singlePassContentLayer)
                } else {
                    this@drawWithContent.drawContent()
                }
            } else {
                this@drawWithContent.drawContent()
            }
            if (bundle.usePreBlur) {
                bundle.wasHeroFrozenRef[0] = heroFreeze
                if (refreshRequested) {
                    bundle.lastRefreshTickRef[0] = curRefreshTick
                }
                if (modeTransitioned || justEnabledRecord) {
                    bundle.lastFullFrameBakeRef[0] = fullFrameNow
                    bundle.preBlur.requestGlassPaneRefresh()
                }
                if (!(heroFreeze && bundle.preBlur.hasBaked) || forceImmediateBake) {
                    if (fullFrameNow) {
                        bundle.preBlur.bakeFrom(
                            drawScope = this,
                            sourceBackdrop = bundle.sourceBackdrop,
                            fullResBlurPx = fullBlurPx,
                            downsampleScale = bundle.preBlurScale,
                            sourceCoords = bundle.coordsRef[0],
                            minBakeIntervalMs = if (forceImmediateBake) 0L else 48L,
                            heroPatchSignature = curHeroPatchSig,
                        )
                    } else if (topOnly) {
                        bundle.preBlur.bakeTopRegion(
                            drawScope = this,
                            sourceBackdrop = bundle.sourceBackdrop,
                            fullResBlurPx = fullBlurPx,
                            downsampleScale = bundle.preBlurScale,
                            heightFraction = topOnlyFraction,
                            sourceCoords = bundle.coordsRef[0],
                            minBakeIntervalMs = if (forceImmediateBake) 0L else resolvedTopOnlyMinBakeMs,
                            heroPatchSignature = curHeroPatchSig,
                        )
                    } else {
                        bundle.preBlur.bakeDualBands(
                            drawScope = this,
                            sourceBackdrop = bundle.sourceBackdrop,
                            fullResBlurPx = fullBlurPx,
                            downsampleScale = bundle.preBlurScale,
                            topBandPx = topBandDp.toPx(),
                            bottomBandPx = bottomBandDp.toPx(),
                            sourceCoords = bundle.coordsRef[0],
                            minBakeIntervalMs = if (forceImmediateBake) 0L else 28L,
                            heroPatchSignature = curHeroPatchSig,
                        )
                    }
                    if (heroPatchDirty) {
                        heroPatchHost?.onBackdropRecorded?.invoke()
                    }
                }
            }
        }
        .then(recordMod)
}

@Composable
fun rememberGlassLayerBackdrop(): GlassSceneLayerBackdrop = rememberLayerBackdrop()

fun Modifier.glassLayerBackdrop(backdrop: GlassSceneLayerBackdrop): Modifier =
    this.layerBackdrop(backdrop)

fun Modifier.glassSceneEffectContainer(spacing: Dp = 0.dp): Modifier =
    this.glassEffectContainer(spacing = spacing)

fun Modifier.glassScrollEdgeEffect(
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
    style: GlassScrollEdgeStyle = GlassScrollEdgeStyle.Soft,
    color: Color = Color.Unspecified,
    isTopHidden: Boolean = false,
    isBottomHidden: Boolean = false,
): Modifier = this.scrollEdgeEffect(
    top = top,
    bottom = bottom,
    style = style,
    color = color,
    isTopHidden = isTopHidden,
    isBottomHidden = isBottomHidden,
)

/**
 * Unified single source of truth resolving `0%` direct sharp AGSL sampling vs `>0%` shared
 * pre-blurred pyramid sampling across the entire Liquid Glass pipeline.
 */
internal data class ResolvedLiquidGlassSampling(
    val preBlurredHolder: SharedPreBlurredVitroBackdrop?,
    val useDirectSharpAgsl: Boolean,
) {
    val useSinglePassAgsl: Boolean
        get() = preBlurredHolder != null || useDirectSharpAgsl
}

@Composable
internal fun rememberResolvedLiquidGlassSampling(
    backdrop: GlassSceneBackdrop?,
    blurLevel: Float,
): ResolvedLiquidGlassSampling {
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val preBlurredHolder = remember(backdrop, preBlurredBackdrops) {
        findPreBlurredBackdrop(backdrop, preBlurredBackdrops)
    }
    val useDirectSharpAgsl = preBlurredHolder == null &&
        backdrop != null &&
        blurLevel.coerceIn(0f, 1f) <= 0.001f &&
        readVitroBackdropLayer(backdrop) != null
    return remember(preBlurredHolder, useDirectSharpAgsl) {
        ResolvedLiquidGlassSampling(
            preBlurredHolder = preBlurredHolder,
            useDirectSharpAgsl = useDirectSharpAgsl,
        )
    }
}

/**
 * Looks up the shared pre-blurred backdrop holder registered for [backdrop], if any.
 */
@Composable
internal fun rememberPreBlurredBackdropHolder(
    backdrop: GlassSceneBackdrop?,
): SharedPreBlurredVitroBackdrop? {
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    return remember(backdrop, preBlurredBackdrops) {
        findPreBlurredBackdrop(backdrop, preBlurredBackdrops)
    }
}

/**
 * Zero-blur crystal cover plate used over Settings Hero artwork: keeps underlying art razor-sharp
 * while applying -45° Fresnel specular edge refraction (Light mode uses warm single-pass AGSL;
 * Dark mode uses Vitro's crystal refraction pass matching the baked Dark hero layer).
 */
@Composable
fun Modifier.liquidGlassCrystalPlate(
    shape: CornerBasedShape,
    backdrop: GlassSceneBackdrop,
    isLight: Boolean,
): Modifier {
    val crystalGlass = remember(isLight) {
        Glass.Regular.copy(
            blurRadius = 0.dp,
            refractionHeight = 12.dp,
            refractionAmount = 24.dp,
            dispersion = 0f,
            magnification = 1.0f,
            saturation = if (isLight) 1.02f else 1.06f,
            brightness = 0.04f,
            appearance = if (isLight) GlassAppearance.Light else GlassAppearance.Dark,
            tint = Color.Transparent,
            dimming = 0f,
            lightAngle = -45f,
            highlightIntensity = if (isLight) 1.06f else 1.02f,
            shadowRadius = 0.dp,
            shadowOffset = 0.dp,
            shadowOpacity = 0f,
            isInteractive = false,
        )
    }
    return if (isLight) {
        this.trueRefractionAgslLiquidGlass(
            shape = shape,
            holder = null,
            directBackdrop = backdrop,
            glass = crystalGlass,
            isDarkSurface = false,
            shadowScale = 0f,
            fallbackColorProvider = { Color.Transparent },
        )
    } else {
        this.glassEffect(
            backdrop = backdrop,
            glass = crystalGlass,
            shape = shape,
        )
    }
}

/**
 * Floating Dock-matched Liquid Glass shell for the global Audiobook mini-bar, preserving exact
 * Main Dock frosted tint calibration, isolated backdrop coordinate sync, `Glass.Identity` handoff
 * hide, and hardware-accelerated outer shadow fallback without exposing Vitro types to `ui/reader`.
 */
@Composable
fun Modifier.liquidGlassDockMiniBarSurface(
    shape: CornerBasedShape,
    palette: AppPalette,
    style: ReadingStyle,
    backdrop: GlassSceneBackdrop?,
    isLight: Boolean,
    hidden: Boolean,
    handoffAlphaProvider: () -> Float,
    dragOffsetXProvider: () -> Float,
    dragOffsetYProvider: () -> Float,
): Modifier {
    val effectiveBackdrop = backdrop ?: LocalVitroBackdrop.current
    val preBlurredLayers = LocalPreBlurredVitroLayers.current
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val preBlurredHolder = remember(effectiveBackdrop, preBlurredBackdrops) {
        findPreBlurredBackdrop(effectiveBackdrop, preBlurredBackdrops)
    }
    val isolatedBackdrop = rememberIsolatedVitroBackdrop(effectiveBackdrop)
    val capsuleGlassState = rememberSafeGlassEffectState(active = isolatedBackdrop != null)

    val dockAppearance = if (isLight) GlassAppearance.Light else GlassAppearance.Dark
    val blurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    val miniBarDockTint = remember(isLight, blurLevel) {
        val ease = 0.25f * blurLevel + 0.75f * blurLevel * blurLevel
        if (!isLight) {
            Color.Black.copy(alpha = (ease * 0.26f).coerceIn(0f, 0.28f))
        } else {
            Color.White.copy(alpha = (ease * 0.24f).coerceIn(0f, 0.26f))
        }
    }
    val rawMiniBarGlass = rememberIos27Glass(
        style = style,
        palette = palette,
        variant = Ios27GlassVariant.Chrome,
        isInteractive = false,
        appearanceOverride = dockAppearance,
        tintOverride = miniBarDockTint,
    )
    val backdropPreBlurred = remember(effectiveBackdrop, preBlurredLayers, preBlurredHolder) {
        preBlurredHolder != null || isBackdropLayerPreBlurred(effectiveBackdrop, preBlurredLayers)
    }
    val miniBarGlass = remember(rawMiniBarGlass, isLight, blurLevel, backdropPreBlurred) {
        val base = rawMiniBarGlass.withCleanDockFrostedLook(isLight = isLight, blurLevel = blurLevel)
        if (backdropPreBlurred) base.copy(blurRadius = 0.dp) else base
    }
    val fallbackBg = if (isLight) Color(0xFFFAFBFD).copy(alpha = 0.96f) else Color(0xFF1E2028).copy(alpha = 0.95f)
    val fallbackBorder = ios27ContrastBorderColor(palette = palette)

    return this
        .drawBehind {
            val handoffA = handoffAlphaProvider()
            if (isolatedBackdrop == null &&
                isLight &&
                handoffA > 0.01f &&
                size.width > 1f &&
                size.height > 1f &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                val r = size.height * 0.5f
                PrebakedOuterShadow.draw(
                    scope = this,
                    left = dragOffsetXProvider(),
                    top = dragOffsetYProvider(),
                    width = size.width,
                    height = size.height,
                    spreadPx = 12.dp.toPx(),
                    tint = Color.Black,
                    alpha = 0.085f * handoffA,
                    cornerRadiusPx = r,
                )
            }
            if (isolatedBackdrop != null) {
                syncVitroBackdropCoordinates(
                    from = effectiveBackdrop,
                    to = isolatedBackdrop,
                )
            }
        }
        .then(
            if (isolatedBackdrop != null) {
                Modifier.glassEffect(
                    backdrop = isolatedBackdrop,
                    glass = if (hidden) Glass.Identity else miniBarGlass,
                    shape = shape,
                    state = capsuleGlassState,
                )
            } else {
                Modifier
                    .clip(shape)
                    .background(fallbackBg)
                    .border(width = 0.5.dp, color = fallbackBorder, shape = shape)
            },
        )
}
