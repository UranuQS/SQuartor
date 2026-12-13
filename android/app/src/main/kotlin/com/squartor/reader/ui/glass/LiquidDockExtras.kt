package com.squartor.reader.ui.glass

import android.graphics.Paint as AndroidPaint
import android.graphics.RuntimeShader
import android.os.Build
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import com.squartor.reader.PrebakedOuterShadow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassEffect
import io.github.itshedimisawi.vitro.glassEffectContainer
import kotlin.math.roundToInt

internal class DockActiveIconsBackdrop(
    private val layer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    private val layerCoordsState: State<LayoutCoordinates?>,
) : Backdrop {
    override val isCoordinatesDependent: Boolean = true
    private val inverseScope: GraphicsLayerScope = GraphicsLayerScope()

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val targetCoords = coordinates ?: return
        val srcCoords = layerCoordsState.value?.takeIf { it.isAttached } ?: return
        if (!targetCoords.isAttached) return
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
                // Match Kyant0 InverseLayerScope.inverseTransformAtTopLeft:
                // `localPositionOf(targetCoords, Offset.Zero)` already includes `layerBlock`'s
                // translationX/Y, so ONLY undo scale around TopLeft (Offset.Zero)!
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
internal fun BoxScope.LiquidDockDropletOverlay(
    useVitroDroplet: Boolean,
    dockSceneBackdrop: GlassBackdrop?,
    dockKyantBackdrop: Backdrop? = null,
    dockActiveIconsBackdrop: Backdrop? = null,
    activeIconsLayer: androidx.compose.ui.graphics.layer.GraphicsLayer? = null,
    activeIconsCoordsState: State<LayoutCoordinates?>? = null,
    activeIconsRecordedProvider: () -> Boolean = { false },
    dockPreBlurredHolder: SharedPreBlurredVitroBackdrop? = null,
    batchProgressState: State<Float>,
    isDockGlassSuspended: Boolean,
    isLensLiftedState: State<Boolean>,
    lift: DockSpring,
    stretch: DockSpring,
    glow: DockSpring,
    glowSpread: DockSpring,
    glowAtProvider: () -> Offset,
    animatedPillWidthState: State<Dp>,
    targetPillWidthDp: Dp = 300.dp,
    computeLensRectPx: (Float) -> Rect,
    appIsLight: Boolean,
    darkSurfaceFracState: State<Float>,
    powerSave: Boolean,
    blurLevel: Float,
    distortionLevel: Float,
    dockAppearance: GlassAppearance,
    lensShellShader: RuntimeShader?,
    cachedLensShellPaint: AndroidPaint,
) {
    val rootKyantBackdrop = LocalKyantBackdrop.current
    val useKyantDroplet = dockKyantBackdrop != null &&
        !powerSave &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    if (useVitroDroplet && dockSceneBackdrop != null) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(if (useKyantDroplet) Modifier else Modifier.glassEffectContainer(spacing = 0.dp)),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val batchFade = (1f - batchProgressState.value.coerceIn(0f, 1f))
                if (batchFade <= 0.005f || isDockGlassSuspended) return@Canvas
                val lifted = lift.value.coerceIn(0f, 1.08f)
                if (lifted <= 0.01f) return@Canvas
                val pillWidthPx = animatedPillWidthState.value.toPx()
                val rawLens = computeLensRectPx(pillWidthPx)
                val stretchPx = stretch.value
                val lensRectPx = Rect(
                    left = rawLens.left + stretchPx,
                    top = rawLens.top,
                    right = rawLens.right + stretchPx,
                    bottom = rawLens.bottom,
                )
                if (lensRectPx.width <= 1f || lensRectPx.height <= 1f) return@Canvas
                if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@Canvas
                val lensR = lensRectPx.height * 0.5f
                val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
                PrebakedOuterShadow.draw(
                    scope = this,
                    left = lensRectPx.left,
                    top = lensRectPx.top,
                    width = lensRectPx.width,
                    height = lensRectPx.height,
                    spreadPx = 12.dp.toPx() * lifted.coerceAtLeast(0.30f),
                    tint = Color.Black,
                    alpha = (0.09f + 0.13f * darkFrac) * lifted * batchFade,
                    cornerRadiusPx = lensR,
                )
            }
            DockLiftedGlassDroplet(
                dockSceneBackdrop = dockSceneBackdrop,
                dockKyantBackdrop = if (useKyantDroplet) dockKyantBackdrop else null,
                dockActiveIconsBackdrop = if (useKyantDroplet) dockActiveIconsBackdrop else null,
                rootKyantBackdrop = if (useKyantDroplet) rootKyantBackdrop else null,
                rootPreBlurredHolder = if (useKyantDroplet) dockPreBlurredHolder else null,
                isLensLiftedState = isLensLiftedState,
                isDockGlassSuspended = isDockGlassSuspended,
                liftState = lift,
                stretchState = stretch,
                pillWidthDpProvider = { animatedPillWidthState.value },
                targetPillWidthDp = targetPillWidthDp,
                computeLensRectPx = computeLensRectPx,
                appIsLight = appIsLight,
                darkSurfaceFracState = darkSurfaceFracState,
                blurLevel = blurLevel,
                distortionLevel = distortionLevel,
                appearance = dockAppearance,
            )
        }
    }
    if (!useKyantDroplet &&
        useVitroDroplet &&
        lensShellShader != null &&
        !powerSave &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val batchFade = (1f - batchProgressState.value.coerceIn(0f, 1f))
            if (batchFade <= 0.005f || isDockGlassSuspended) return@Canvas
            val lifted = lift.value.coerceIn(0f, 1.08f)
            if (lifted <= 0.005f) return@Canvas
            if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@Canvas
            val pillWidthPx = animatedPillWidthState.value.toPx()
            val rawLens = computeLensRectPx(pillWidthPx)
            val stretchPx = stretch.value
            val lensRectPx = Rect(
                left = rawLens.left + stretchPx,
                top = rawLens.top,
                right = rawLens.right + stretchPx,
                bottom = rawLens.bottom,
            )
            if (lensRectPx.width <= 1f || lensRectPx.height <= 1f) return@Canvas
            val glowReachPx = GLOW_REACH_DP.dp.toPx() * (1f + GLOW_GROWTH * glowSpread.value)
            val glowStrength = (GLOW_PEAK * glow.value * glow.value * batchFade).coerceIn(0f, 1f)
            val shellScale = 0.88f + distortionLevel * 0.34f
            drawLiftedDropletShell(
                shader = lensShellShader,
                paint = cachedLensShellPaint,
                lensRectPx = lensRectPx,
                cornerRadiusPx = lensRectPx.height * 0.5f,
                lift = lifted,
                batchFade = batchFade,
                darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f),
                glowAt = glowAtProvider().let { Offset(it.x + stretchPx, it.y) },
                glowStrength = glowStrength,
                glowReachPx = glowReachPx,
                shellScale = shellScale,
            )
        }
    }
}

@Composable
internal fun LiquidDockBatchRow(
    batchInteractive: Boolean,
    batchAllSelected: Boolean,
    batchHasSelection: Boolean,
    batchSingleSelected: Boolean = false,
    batchDeleteArmed: Boolean = false,
    activeTint: Color,
    inactiveColor: Color,
    dangerTint: Color,
    onBatchSelectAll: () -> Unit,
    onBatchMoveToShelf: () -> Unit,
    onBatchEditSingleBook: () -> Unit = {},
    onBatchMergeSeries: () -> Unit,
    onBatchDelete: () -> Unit,
    performTickHaptic: () -> Unit,
    performConfirmHaptic: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = (BAR_PADDING_DP * 2f).dp,
                vertical = (LENS_OVERFLOW_PAD_DP + BAR_PADDING_DP).dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockBatchActionSlot(
            icon = if (batchAllSelected) Icons.Rounded.CheckCircle else Icons.Rounded.SelectAll,
            label = if (batchAllSelected) "取消全选" else "全选",
            tint = if (batchAllSelected) activeTint else inactiveColor,
            enabled = batchInteractive,
            isHighlighted = batchAllSelected,
            highlightTint = activeTint,
            onClick = {
                performTickHaptic()
                onBatchSelectAll()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        DockBatchActionSlot(
            icon = Icons.AutoMirrored.Rounded.DriveFileMove,
            label = "移至书架",
            tint = inactiveColor,
            enabled = batchInteractive && batchHasSelection,
            onClick = {
                performConfirmHaptic()
                onBatchMoveToShelf()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        DockBatchActionSlot(
            icon = if (batchSingleSelected) Icons.Rounded.Edit else Icons.Rounded.AutoAwesomeMotion,
            label = if (batchSingleSelected) "编辑信息" else "合并系列",
            tint = inactiveColor,
            enabled = batchInteractive && batchHasSelection,
            onClick = {
                performConfirmHaptic()
                if (batchSingleSelected) {
                    onBatchEditSingleBook()
                } else {
                    onBatchMergeSeries()
                }
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        DockBatchActionSlot(
            icon = if (batchDeleteArmed) Icons.Rounded.Check else Icons.Rounded.DeleteOutline,
            label = if (batchDeleteArmed) "确认删除" else "删除",
            tint = dangerTint,
            enabled = batchInteractive && batchHasSelection,
            isHighlighted = batchDeleteArmed,
            highlightTint = dangerTint,
            mutedAlpha = 0.34f,
            onClick = {
                performConfirmHaptic()
                onBatchDelete()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
    }
}

@Composable
internal fun DockLiftedGlassDroplet(
    dockSceneBackdrop: GlassBackdrop,
    dockKyantBackdrop: Backdrop? = null,
    dockActiveIconsBackdrop: Backdrop? = null,
    rootKyantBackdrop: Backdrop? = null,
    rootPreBlurredHolder: SharedPreBlurredVitroBackdrop? = null,
    isLensLiftedState: State<Boolean>,
    isDockGlassSuspended: Boolean = false,
    liftState: DockSpring,
    stretchState: DockSpring,
    pillWidthDpProvider: () -> androidx.compose.ui.unit.Dp,
    targetPillWidthDp: Dp = 300.dp,
    computeLensRectPx: (Float) -> Rect,
    appIsLight: Boolean,
    darkSurfaceFracState: State<Float>,
    blurLevel: Float,
    distortionLevel: Float,
    appearance: GlassAppearance,
) {
    if (dockKyantBackdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val latestSuspended = rememberUpdatedState(isDockGlassSuspended)
        val latestPillWidthDpProvider = rememberUpdatedState(pillWidthDpProvider)
        val latestComputeLensRectPx = rememberUpdatedState(computeLensRectPx)
        // Composite BOTH the outer Dock capsule (`dockKyantBackdrop`) AND the vibrant active-colored
        // icons/labels (`dockActiveIconsBackdrop`) into a SINGLE Kyant0 7-band chromatic prism pass:
        // - Dock capsule gets subtle vertical compression (0.87x) so its bright top/bottom specular rims
        //   sit squarely at y_rim ≈ 8.7dp inside the 72dp droplet, producing Fig 1's iconic twin
        //   closed-oval rainbow caustics with zero fake rings in uniform interiors;
        // - Active-colored icons & labels keep 1:1 coordinate continuity across the grey<->colored split
        //   boundary so edge characters like `统` are never eaten while smoothly refracting along the rim.
        val effectiveKyantBackdrop = remember(
            dockKyantBackdrop,
            dockActiveIconsBackdrop,
            liftState,
            isLensLiftedState,
        ) {
            object : Backdrop {
                override val isCoordinatesDependent: Boolean = true
                override fun DrawScope.drawBackdrop(
                    density: Density,
                    coordinates: LayoutCoordinates?,
                    layerBlock: (GraphicsLayerScope.() -> Unit)?,
                ) {
                    val t = liftState.value.coerceIn(0f, 1f)
                    if (latestSuspended.value || !isLensLiftedState.value || t <= 0.005f) return
                    scale(scaleX = 1f - 0.04f * t, scaleY = 1f - 0.13f * t) {
                        with(dockKyantBackdrop) {
                            drawBackdrop(density, coordinates, layerBlock)
                        }
                    }
                    if (dockActiveIconsBackdrop != null) {
                        with(dockActiveIconsBackdrop) {
                            drawBackdrop(density, coordinates, layerBlock)
                        }
                    }
                }
            }
        }
        val staticDropletHighlight = remember(appIsLight) {
            Highlight.Default.copy(alpha = if (appIsLight) 0.56f else 0.72f)
        }
        // Lock DrawBackdropNode + HighlightNode to a SINGLE screen-width-constant size across ALL 4 tabs
        // (NEVER resizing on Tab 0/1/2 <-> Tab 3 `+` orb visibility changes!). Resizing DrawBackdropNode
        // + updating BlockGraphicsLayerModifier/DrawBackdropElement mid-tap caused Compose/HWUI to freeze
        // a stale transform/alpha snapshot on DrawBackdropNode (producing blank or dim-shrunken droplets).
        val staticBaseW = remember(density, targetPillWidthDp) {
            with(density) {
                val targetPillPx = targetPillWidthDp.toPx().coerceAtLeast(1f)
                val padPx = BAR_PADDING_DP.dp.toPx()
                val growthPx = LENS_GROWTH_DP.dp.toPx()
                (((targetPillPx - padPx * 4f).coerceAtLeast(1f) / 4f) + padPx * 2f + growthPx * 2f)
                    .roundToInt()
                    .coerceAtLeast(1)
            }
        }
        val staticBaseH = remember(density) {
            with(density) {
                val padPx = BAR_PADDING_DP.dp.toPx()
                val growthPx = LENS_GROWTH_DP.dp.toPx()
                (BAR_HEIGHT_DP.dp.toPx() - padPx * 2f + growthPx * 2f)
                    .roundToInt()
                    .coerceAtLeast(1)
            }
        }
        // Keep EVERY lambda passed to `drawBackdrop(...)` remember-stable so `BlockGraphicsLayerElement`
        // and `DrawBackdropElement` NEVER churn (`update()` / `invalidateDrawCache()`) on tab switches!
        val dropletShape: () -> androidx.compose.ui.graphics.Shape = remember { { CircleShape } }
        val dropletHighlight: () -> Highlight = remember(staticDropletHighlight) { { staticDropletHighlight } }
        val dropletEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(appIsLight) {
            {
                // Guard against DrawBackdropNode.onAttach() invoking effects before first draw when
                // `size == Size.Unspecified` (`Float.NaN`), preventing NaN uniforms in RuntimeShader.
                if (size.width.isFinite() && size.height.isFinite() && size.width > 1f && size.height > 1f) {
                    vibrancy()
                    val refractionHeightPx = 10.5.dp.toPx().coerceAtMost(size.minDimension * 0.42f)
                    val refractionAmountPx = (if (appIsLight) 15.dp else 14.5.dp).toPx()
                    if (padding > 0f) {
                        padding = (padding - refractionHeightPx).coerceAtLeast(0f)
                    }
                    runtimeShaderEffect(
                        key = "SQuartorDockPrismLensV5",
                        shaderString = AGSL_KYANT_DOCK_PRISM_DISPERSION_SHADER,
                        uniformShaderName = "content",
                    ) {
                        setFloatUniform("size", size.width, size.height)
                        setFloatUniform("offset", -padding, -padding)
                        setFloatUniform("refractionHeight", refractionHeightPx)
                        setFloatUniform("refractionAmount", -refractionAmountPx)
                        setFloatUniform("depthEffect", if (appIsLight) 0.96f else 0.94f)
                        setFloatUniform("chromaticAberration", if (appIsLight) 1.38f else 1.48f)
                    }
                }
            }
        }
        val dropletLayerBlock: GraphicsLayerScope.() -> Unit = remember(
            density,
            staticBaseW,
            staticBaseH,
            liftState,
            stretchState,
            isLensLiftedState,
        ) {
            {
                val t = liftState.value.coerceIn(0f, 1f)
                // Enforce CircleShape clip directly on the outer RenderNode so HWUI never drops
                // the inner Offscreen clip into a rectangular bounding box while alpha < 1f.
                clip = true
                shape = CircleShape
                if (latestSuspended.value || !isLensLiftedState.value || t <= 0.005f) {
                    alpha = 0f
                } else {
                    // Use captured Compose `density` (NOT `this.toPx()`), since `inverseScope`
                    // has density == 1f during backdrop inverse-transform evaluation.
                    val pillW = with(density) { latestPillWidthDpProvider.value().toPx() }
                    val r = latestComputeLensRectPx.value(pillW)
                    val sx = (r.width / staticBaseW.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.22f)
                    val sy = (r.height / staticBaseH.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.16f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = stretchState.value + r.left
                    translationY = r.top
                    scaleX = sx
                    scaleY = sy
                    alpha = t
                }
            }
        }
        val dropletOnDrawBackdrop: DrawScope.(DrawScope.() -> Unit) -> Unit = remember {
            { drawBackdrop -> drawBackdrop() }
        }
        val dropletOnDrawSurface: DrawScope.() -> Unit = remember(liftState, darkSurfaceFracState, isLensLiftedState) {
            {
                val t = liftState.value.coerceIn(0f, 1f)
                if (!latestSuspended.value && isLensLiftedState.value && t > 0.005f) {
                    val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
                    val surfAlpha = (0.028f + (0.018f - 0.028f) * darkFrac) * t
                    val r = size.minDimension * 0.5f
                    drawRoundRect(
                        color = Color.White.copy(alpha = surfAlpha),
                        cornerRadius = CornerRadius(r, r),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .layout { measurable, _ ->
                    val placeable = measurable.measure(Constraints.fixed(staticBaseW, staticBaseH))
                    layout(staticBaseW, staticBaseH) {
                        placeable.placeRelative(0, 0)
                    }
                }
                .drawWithContent {
                    val t = liftState.value.coerceIn(0f, 1f)
                    if (!latestSuspended.value && isLensLiftedState.value && t > 0.005f) {
                        drawContent()
                    }
                }
                .drawBackdrop(
                    backdrop = effectiveKyantBackdrop,
                    shape = dropletShape,
                    effects = dropletEffects,
                    highlight = dropletHighlight,
                    // Shadow is already painted by LiquidDockDropletOverlay's PrebakedOuterShadow;
                    // disabling Kyant0's default shadow & innerShadow removes a 543x501 FBO, a 275x221 FBO,
                    // and a per-frame 329x329 CPU blur-mask Texture upload on every Dock travel frame.
                    shadow = null,
                    innerShadow = null,
                    layerBlock = dropletLayerBlock,
                    onDrawBackdrop = dropletOnDrawBackdrop,
                    onDrawSurface = dropletOnDrawSurface,
                ),
        )
        return
    }
    val liftedGlass = if (isDockGlassSuspended || !isLensLiftedState.value) {
        Glass.Identity
    } else {
        val t = liftState.value.coerceIn(0f, 1f)
        if (t <= 0.005f) {
            Glass.Identity
        } else {
            val tSmooth = t * t
            val clampedBlur = blurLevel.coerceIn(0f, 1f)
            val clampedDistortion = distortionLevel.coerceIn(0f, 1f)
            // Skip per-resize BlurTaps acrossEffect FBO pyramid on the fast-moving droplet so
            // optical magnification, edge refraction, brightness, and specular rim stay crisp at zero FBO churn.
            val blurVal = 0.dp
            val refractionHeightVal = (8.5f + clampedDistortion * 10.5f) * t
            val refractionAmountVal = (6.0f + clampedDistortion * 13.0f) * t
            val dispersionVal = (1.8f + clampedDistortion * 2.4f) * t
            val magnificationVal = 1f + (0.09f + clampedDistortion * 0.14f) * t
            val brightnessVal = (if (appIsLight) 0.008f + clampedBlur * 0.032f else 0.014f + clampedBlur * 0.056f) * tSmooth
            val highlightVal = (0.95f + clampedDistortion * 0.55f) * t
            val saturationVal = 1f + (0.06f + clampedDistortion * 0.14f) * t
            val tintAlpha = if (appIsLight) (clampedBlur * 0.08f) * tSmooth else (clampedBlur * 0.05f) * tSmooth
            val tintVal = when {
                tintAlpha <= 0.001f -> Color.Unspecified
                appIsLight -> Color.White.copy(alpha = tintAlpha)
                else -> Color(0xFFE8EEF8).copy(alpha = tintAlpha)
            }
            Glass.Clear.copy(
                blurRadius = blurVal,
                refractionHeight = refractionHeightVal.dp,
                refractionAmount = refractionAmountVal.dp,
                dispersion = dispersionVal,
                magnification = magnificationVal,
                saturation = saturationVal,
                brightness = brightnessVal,
                appearance = appearance,
                tint = tintVal,
                dimming = 0f,
                highlightIntensity = highlightVal,
                shadowRadius = 0.dp,
                shadowOffset = 0.dp,
                shadowOpacity = 0f,
                isInteractive = false,
            )
        }
    }
    Box(
        modifier = Modifier
            .layout { measurable, _ ->
                val pillW = pillWidthDpProvider().toPx()
                val r = computeLensRectPx(pillW)
                val w = r.width.roundToInt().coerceAtLeast(1)
                val h = r.height.roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) {
                    placeable.placeRelative(
                        stretchState.value.roundToInt() + r.left.roundToInt(),
                        r.top.roundToInt(),
                    )
                }
            }
            .glassEffect(
                backdrop = dockSceneBackdrop,
                glass = liftedGlass,
                shape = CircleShape,
            ),
    )
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLiftedDropletShell(
    shader: RuntimeShader,
    paint: AndroidPaint,
    lensRectPx: Rect,
    cornerRadiusPx: Float,
    lift: Float,
    batchFade: Float,
    darkFrac: Float,
    glowAt: Offset,
    glowStrength: Float,
    glowReachPx: Float,
    shellScale: Float,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    shader.setFloatUniform("uLensOrigin", lensRectPx.left, lensRectPx.top)
    shader.setFloatUniform("uLensSize", lensRectPx.width, lensRectPx.height)
    shader.setFloatUniform("uLift", lift)
    shader.setFloatUniform("uBatchFade", batchFade)
    shader.setFloatUniform("uIsDark", darkFrac.coerceIn(0f, 1f))
    shader.setFloatUniform("uGlowAt", glowAt.x, glowAt.y)
    shader.setFloatUniform("uGlowStrength", glowStrength)
    shader.setFloatUniform("uGlowReach", glowReachPx)
    shader.setFloatUniform("uDensity", this.density)
    shader.setFloatUniform("uShellScale", shellScale)
    paint.shader = shader
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawRoundRect(
            lensRectPx.left,
            lensRectPx.top,
            lensRectPx.right,
            lensRectPx.bottom,
            cornerRadiusPx,
            cornerRadiusPx,
            paint,
        )
    }
}

@Composable
internal fun DockBatchActionSlot(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isHighlighted: Boolean = false,
    highlightTint: Color = tint,
    mutedAlpha: Float = 0.34f,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.89f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 480f),
        label = "batchSlotScale",
    )
    // Elastic confirmation pulse when toggling 全选 <-> 取消全选 or 删除 <-> 确认删除
    val togglePulse = remember { androidx.compose.animation.core.Animatable(1f) }
    var lastHighlightKey by remember { mutableStateOf(Pair(isHighlighted, label)) }
    LaunchedEffect(isHighlighted, label) {
        val nextKey = Pair(isHighlighted, label)
        if (nextKey != lastHighlightKey) {
            lastHighlightKey = nextKey
            togglePulse.snapTo(0.92f)
            togglePulse.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.50f, stiffness = 460f),
            )
        }
    }
    val contentAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else mutedAlpha,
        animationSpec = tween(durationMillis = 170),
        label = "batchSlotAlpha",
    )
    val targetTint = if (isHighlighted && enabled) highlightTint else tint
    val animatedTint by androidx.compose.animation.animateColorAsState(
        targetValue = targetTint,
        animationSpec = tween(durationMillis = 180),
        label = "batchSlotTint",
    )
    val targetBg = when {
        pressed && enabled -> targetTint.copy(alpha = 0.13f)
        isHighlighted && enabled -> highlightTint.copy(alpha = 0.14f)
        else -> Color.Transparent
    }
    val animatedBg by androidx.compose.animation.animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 180),
        label = "batchSlotBg",
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(animatedBg)
            .graphicsLayer {
                val combinedScale = scale * togglePulse.value
                scaleX = combinedScale
                scaleY = combinedScale
                alpha = contentAlpha
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = Pair(icon, label),
            transitionSpec = {
                (androidx.compose.animation.fadeIn(tween(160)) +
                    androidx.compose.animation.scaleIn(
                        initialScale = 0.80f,
                        animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
                    )) togetherWith
                    (androidx.compose.animation.fadeOut(tween(100)) +
                        androidx.compose.animation.scaleOut(targetScale = 0.84f, animationSpec = tween(100)))
            },
            contentKey = { it.second },
            label = "batchSlotContent",
        ) { (curIcon, curLabel) ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = curIcon,
                    contentDescription = curLabel,
                    tint = animatedTint,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = curLabel,
                    color = animatedTint,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = if (isHighlighted && enabled) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
