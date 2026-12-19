package com.squartor.reader.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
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
