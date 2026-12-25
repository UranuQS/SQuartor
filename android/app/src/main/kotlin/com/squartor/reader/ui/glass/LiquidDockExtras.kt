package com.squartor.reader.ui.glass

import com.squartor.reader.ui.icons.SquartorIcons
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.runtimeShaderEffect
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal class DockActiveIconsBackdrop(
    private val layer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    private val layerCoordsState: State<LayoutCoordinates?>,
    var contentScaleProvider: () -> Float = { 1f },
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
        val contentScale = contentScaleProvider().coerceIn(0.85f, 1.40f)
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
                // translationX/Y, so undo droplet scale while preserving puffed contentScale!
                val drawScaleX = if (sx != 0f) contentScale / sx else contentScale
                val drawScaleY = if (sy != 0f) contentScale / sy else contentScale
                if (drawScaleX != 1f || drawScaleY != 1f) {
                    scale(
                        scaleX = drawScaleX,
                        scaleY = drawScaleY,
                        pivot = Offset.Zero,
                    )
                }
            } else if (contentScale != 1f) {
                scale(
                    scaleX = contentScale,
                    scaleY = contentScale,
                    pivot = Offset.Zero,
                )
            }
            translate(left = -offset.x, top = -offset.y)
        }) {
            drawLayer(layer)
        }
    }
}

internal class DockPageLayerBackdrop(
    private val holder: SharedPreBlurredVitroBackdrop,
) : Backdrop {
    override val isCoordinatesDependent: Boolean = true
    private val inverseScope: GraphicsLayerScope = GraphicsLayerScope()

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val targetCoords = coordinates ?: return
        val srcCoords = holder.sourceCoords?.takeIf { it.isAttached } ?: return
        if (!targetCoords.isAttached || !holder.hasBaked) return
        val layer = holder.outputLayer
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
internal fun BoxScope.LiquidDockDropletOverlay(
    useVitroDroplet: Boolean,
    pageKyantBackdrop: Backdrop? = null,
    dockPreBlurredHolder: SharedPreBlurredVitroBackdrop? = null,
    dockKyantBackdrop: Backdrop? = null,
    dockActiveIconsBackdrop: Backdrop? = null,
    batchProgressState: State<Float>,
    isDockGlassSuspended: Boolean,
    isLensLiftedState: State<Boolean>,
    lift: DockSpring,
    stretch: DockSpring,
    animatedPillWidthState: State<Dp>,
    targetPillWidthDp: Dp = 300.dp,
    computeLensRectPx: (Float) -> Rect,
    pressScaleProvider: () -> Float = { 1f },
    restPillColorProvider: () -> Color = { Color.Transparent },
    appIsLight: Boolean,
    darkSurfaceFracState: State<Float>,
) {
    if (useVitroDroplet && dockKyantBackdrop != null) {
        Box(modifier = Modifier.matchParentSize()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val batchFade = (1f - batchProgressState.value.coerceIn(0f, 1f))
                if (batchFade <= 0.005f || isDockGlassSuspended) return@Canvas
                val lifted = lift.value.coerceIn(0f, 1.08f)
                if (lifted <= 0.01f) return@Canvas
                val pillWidthPx = animatedPillWidthState.value.toPx()
                val rawLens = computeLensRectPx(pillWidthPx)
                val pScale = pressScaleProvider()
                val pivotX = pillWidthPx * 0.5f
                val pivotY = (LENS_OVERFLOW_PAD_DP + BAR_HEIGHT_DP * 0.5f).dp.toPx()
                val stretchPx = stretch.value
                val scaledLeft = pivotX + (rawLens.left - pivotX) * pScale + stretchPx
                val scaledTop = pivotY + (rawLens.top - pivotY) * pScale
                val scaledW = rawLens.width * pScale
                val scaledH = rawLens.height * pScale
                val lensRectPx = Rect(
                    left = scaledLeft,
                    top = scaledTop,
                    right = scaledLeft + scaledW,
                    bottom = scaledTop + scaledH,
                )
                if (lensRectPx.width <= 1f || lensRectPx.height <= 1f) return@Canvas
                if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@Canvas
                val lensR = lensRectPx.height * 0.5f
                val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
                val lightFrac = 1f - darkFrac
                // PrebakedOuterShadow already bakes downward DROP_BIAS_Y and punches out its exact
                // (left, top, width, height) interior via ClipOp.Difference; offsetting `top` creates
                // a hollow white crescent between the droplet's bottom rim and the shadow.
                PrebakedOuterShadow.draw(
                    scope = this,
                    left = lensRectPx.left,
                    top = lensRectPx.top,
                    width = lensRectPx.width,
                    height = lensRectPx.height,
                    spreadPx = (10f + 2.5f * lightFrac).dp.toPx() * lifted.coerceAtLeast(0.30f),
                    tint = Color.Black,
                    alpha = (0.088f * lightFrac + 0.19f * darkFrac) * lifted * batchFade,
                    cornerRadiusPx = lensR,
                )
            }
            DockLiftedGlassDroplet(
                pageKyantBackdrop = pageKyantBackdrop,
                dockPreBlurredHolder = dockPreBlurredHolder,
                dockKyantBackdrop = dockKyantBackdrop,
                dockActiveIconsBackdrop = dockActiveIconsBackdrop,
                isLensLiftedState = isLensLiftedState,
                isDockGlassSuspended = isDockGlassSuspended,
                liftState = lift,
                stretchState = stretch,
                pillWidthDpProvider = { animatedPillWidthState.value },
                targetPillWidthDp = targetPillWidthDp,
                computeLensRectPx = computeLensRectPx,
                pressScaleProvider = pressScaleProvider,
                restPillColorProvider = restPillColorProvider,
                appIsLight = appIsLight,
                darkSurfaceFracState = darkSurfaceFracState,
            )
        }
    }
}

enum class DockBatchModeVariant {
    ShelfBooks,
    Annotations,
}

internal const val DOCK_BATCH_ICON_SLOT_WIDTH_DP = 48f
internal const val DOCK_BATCH_ROW_HPAD_DP = 6f

@Composable
internal fun LiquidDockBatchRow(
    batchInteractive: Boolean,
    batchVariant: DockBatchModeVariant = DockBatchModeVariant.ShelfBooks,
    batchAllSelected: Boolean,
    batchHasSelection: Boolean,
    batchSingleSelected: Boolean = false,
    batchDeleteArmed: Boolean = false,
    annotationEditMorph: Float = if (batchSingleSelected) 1f else 0f,
    activeTint: Color,
    inactiveColor: Color,
    dangerTint: Color,
    onBatchSelectAll: () -> Unit,
    onBatchMoveToShelf: () -> Unit,
    onBatchReadingStatus: () -> Unit = {},
    onBatchEditSingleBook: () -> Unit = {},
    onBatchMergeSeries: () -> Unit,
    onBatchEditAnnotation: () -> Unit = {},
    onBatchDelete: () -> Unit,
    performTickHaptic: () -> Unit,
    performConfirmHaptic: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = DOCK_BATCH_ROW_HPAD_DP.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        DockBatchActionSlot(
            icon = if (batchAllSelected) SquartorIcons.CheckCircle else SquartorIcons.SelectAll,
            label = if (batchAllSelected) "取消全选" else "全选",
            tint = if (batchAllSelected) activeTint else inactiveColor,
            enabled = batchInteractive,
            isHighlighted = false,
            highlightTint = activeTint,
            onClick = {
                performTickHaptic()
                onBatchSelectAll()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        if (batchVariant == DockBatchModeVariant.Annotations) {
            val editM = annotationEditMorph.coerceIn(0f, 1f)
            if (editM > 0.01f) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width((DOCK_BATCH_ICON_SLOT_WIDTH_DP * editM).dp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            alpha = editM
                            val s = 0.62f + 0.38f * editM
                            scaleX = s
                            scaleY = s
                        },
                ) {
                    DockBatchActionSlot(
                        icon = SquartorIcons.Edit,
                        label = "编辑标注",
                        tint = inactiveColor,
                        enabled = batchInteractive && batchSingleSelected && editM > 0.55f,
                        onClick = {
                            performConfirmHaptic()
                            onBatchEditAnnotation()
                        },
                        modifier = Modifier
                            .width(DOCK_BATCH_ICON_SLOT_WIDTH_DP.dp)
                            .fillMaxHeight(),
                    )
                }
            }
        } else {
            DockBatchActionSlot(
                icon = SquartorIcons.DriveFileMove,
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
                icon = SquartorIcons.Flag,
                label = "阅读状态",
                tint = inactiveColor,
                enabled = batchInteractive && batchHasSelection,
                onClick = {
                    performConfirmHaptic()
                    onBatchReadingStatus()
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            DockBatchActionSlot(
                icon = if (batchSingleSelected) SquartorIcons.Edit else SquartorIcons.AutoAwesomeMotion,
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
        }
        DockBatchActionSlot(
            icon = if (batchDeleteArmed) SquartorIcons.Check else SquartorIcons.DeleteOutline,
            label = if (batchDeleteArmed) "确认删除" else "删除",
            tint = dangerTint,
            enabled = batchInteractive && batchHasSelection,
            isHighlighted = batchDeleteArmed,
            solidHighlightFill = batchDeleteArmed,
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
    pageKyantBackdrop: Backdrop? = null,
    dockPreBlurredHolder: SharedPreBlurredVitroBackdrop? = null,
    dockKyantBackdrop: Backdrop,
    dockActiveIconsBackdrop: Backdrop? = null,
    isLensLiftedState: State<Boolean>,
    isDockGlassSuspended: Boolean = false,
    liftState: DockSpring,
    stretchState: DockSpring,
    pillWidthDpProvider: () -> androidx.compose.ui.unit.Dp,
    targetPillWidthDp: Dp = 300.dp,
    computeLensRectPx: (Float) -> Rect,
    pressScaleProvider: () -> Float = { 1f },
    restPillColorProvider: () -> Color = { Color.Transparent },
    appIsLight: Boolean,
    darkSurfaceFracState: State<Float>,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val latestSuspended = rememberUpdatedState(isDockGlassSuspended)
    val latestPillWidthDpProvider = rememberUpdatedState(pillWidthDpProvider)
    val latestComputeLensRectPx = rememberUpdatedState(computeLensRectPx)
    val latestPressScaleProvider = rememberUpdatedState(pressScaleProvider)
    val latestRestPillColorProvider = rememberUpdatedState(restPillColorProvider)
    val holderPageBackdrop = remember(dockPreBlurredHolder) {
        dockPreBlurredHolder?.let { DockPageLayerBackdrop(it) }
    }

    // Pass 1 Backdrop: real underlying page (crisp `pageKyantBackdrop` on Tabs 0/1/2, or
    // `holderPageBackdrop` on Tab 3 static-glow / fallback) + Dock capsule bar (`dockKyantBackdrop`).
    // Contains ZERO icons so the raised-lens shader bends and disperses only the true physical
    // Dock glass boundary and underlying page content through a 100% transparent clear lens.
    val barLensBackdrop = remember(
        pageKyantBackdrop,
        dockPreBlurredHolder,
        holderPageBackdrop,
        dockKyantBackdrop,
        liftState,
        isLensLiftedState,
        appIsLight,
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
                val preferHolder = dockPreBlurredHolder != null &&
                    dockPreBlurredHolder.hasBaked &&
                    dockPreBlurredHolder.directImageBitmap != null
                drawRect(color = if (appIsLight) Color.White else Color.Black)
                when {
                    preferHolder && holderPageBackdrop != null -> {
                        with(holderPageBackdrop) {
                            drawBackdrop(density, coordinates, layerBlock)
                        }
                    }
                    pageKyantBackdrop != null -> {
                        with(pageKyantBackdrop) {
                            drawBackdrop(density, coordinates, layerBlock)
                        }
                    }
                    holderPageBackdrop != null -> {
                        with(holderPageBackdrop) {
                            drawBackdrop(density, coordinates, layerBlock)
                        }
                    }
                }
                with(dockKyantBackdrop) {
                    drawBackdrop(density, coordinates, layerBlock)
                }
            }
        }
    }

    // Pass 2 Backdrop: ONLY the active-tinted icons/labels drawn alone offscreen,
    // routed through independent convex-content optics with half the dispersion so icons stay
    // crisp and never tear into blurry double-vision ghosts.
    val iconLensBackdrop = remember(
        dockActiveIconsBackdrop,
        liftState,
        isLensLiftedState,
    ) {
        if (dockActiveIconsBackdrop == null) {
            null
        } else {
            object : Backdrop {
                override val isCoordinatesDependent: Boolean = true
                override fun DrawScope.drawBackdrop(
                    density: Density,
                    coordinates: LayoutCoordinates?,
                    layerBlock: (GraphicsLayerScope.() -> Unit)?,
                ) {
                    val t = liftState.value.coerceIn(0f, 1f)
                    if (latestSuspended.value || !isLensLiftedState.value || t <= 0.005f) return
                    with(dockActiveIconsBackdrop) {
                        drawBackdrop(density, coordinates, layerBlock)
                    }
                }
            }
        }
    }

    // Lock DrawBackdropNode to a SINGLE screen-width-constant size across ALL 4 tabs so HWUI
    // never tears down or freezes stale RenderNodes mid-tap across Tab 3 <-> Tab 0/1/2 transitions.
    val staticBaseW = remember(density, targetPillWidthDp) {
        with(density) {
            val targetPillPx = targetPillWidthDp.toPx().coerceAtLeast(1f)
            val padPx = BAR_PADDING_DP.dp.toPx()
            val growthXPx = LENS_GROWTH_X_DP.dp.toPx()
            val baseSlotW = (((targetPillPx - padPx * 4f).coerceAtLeast(1f) / 4f) + padPx * 2f)
                .coerceAtLeast(MIN_FOUR_TAB_LENS_BASE_DP.dp.toPx().coerceAtMost(targetPillPx * 0.36f))
            (baseSlotW + growthXPx * 2f).roundToInt().coerceAtLeast(1)
        }
    }
    val staticBaseH = remember(density) {
        with(density) {
            val padPx = BAR_PADDING_DP.dp.toPx()
            val growthYPx = LENS_GROWTH_DP.dp.toPx()
            (BAR_HEIGHT_DP.dp.toPx() - padPx * 2f + growthYPx * 2f)
                .roundToInt()
                .coerceAtLeast(1)
        }
    }

    val dropletShape: () -> androidx.compose.ui.graphics.Shape = remember { { CircleShape } }
    val dropletOnDrawBackdrop: DrawScope.(DrawScope.() -> Unit) -> Unit = remember {
        { drawBackdrop -> drawBackdrop() }
    }
    val noOpSurface: DrawScope.() -> Unit = remember { {} }

    fun GraphicsLayerScope.applyDropletGeometry(t: Float, fadeIn: Boolean) {
        clip = true
        shape = CircleShape
        if (latestSuspended.value || !isLensLiftedState.value || t <= 0.005f) {
            alpha = 0f
        } else {
            val pillW = with(density) { latestPillWidthDpProvider.value().toPx() }
            val r = latestComputeLensRectPx.value(pillW)
            val pScale = latestPressScaleProvider.value()
            val pivotX = pillW * 0.5f
            val pivotY = with(density) { (LENS_OVERFLOW_PAD_DP + BAR_HEIGHT_DP * 0.5f).dp.toPx() }
            val scaledLeft = pivotX + (r.left - pivotX) * pScale
            val scaledTop = pivotY + (r.top - pivotY) * pScale
            val scaledW = r.width * pScale
            val scaledH = r.height * pScale
            val sx = (scaledW / staticBaseW.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.45f)
            val sy = (scaledH / staticBaseH.toFloat().coerceAtLeast(1f)).coerceIn(0.60f, 1.45f)
            transformOrigin = TransformOrigin(0f, 0f)
            translationX = stretchState.value + scaledLeft
            translationY = scaledTop
            scaleX = sx
            scaleY = sy
            alpha = if (fadeIn) (t / 0.06f).coerceIn(0f, 1f) else 1f
        }
    }

    // Pass 1 (bar glass) ramps alpha 0 -> 1 over t in [0..0.06] to hand off smoothly from the resting pill;
    // Pass 2 (active icon) stays strictly alpha = 1f on top of Pass 1 for all t > 0.005 so the icon never
    // suffers a 3-layer SrcOver alpha dip (`1 - a(1-a) = 0.75`) or brightness snap on takeoff/landing!
    val barDropletLayerBlock: GraphicsLayerScope.() -> Unit = remember(
        density,
        staticBaseW,
        staticBaseH,
        liftState,
        stretchState,
        isLensLiftedState,
    ) {
        {
            applyDropletGeometry(t = liftState.value.coerceIn(0f, 1f), fadeIn = true)
        }
    }

    val iconDropletLayerBlock: GraphicsLayerScope.() -> Unit = remember(
        density,
        staticBaseW,
        staticBaseH,
        liftState,
        stretchState,
        isLensLiftedState,
    ) {
        {
            applyDropletGeometry(t = liftState.value.coerceIn(0f, 1f), fadeIn = false)
        }
    }

    val barLensEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(appIsLight, darkSurfaceFracState, liftState) {
        {
            // Read all reactive snapshot states BEFORE the `size` guard so Kyant0's
            // `DrawBackdropNode.onAttach()` (`observeReads { updateEffects() }` while
            // `size == Size.Unspecified`) registers observers for every frame of `liftState`.
            val t = liftState.value.coerceIn(0f, 1f)
            val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
            val lightFrac = 1f - darkFrac
            val restColor = latestRestPillColorProvider.value()
            if (size.width.isFinite() && size.height.isFinite() && size.width > 1f && size.height > 1f) {
                val padMargin = (10.0.dp.toPx() + size.height / 19f).coerceAtLeast(14.dp.toPx())
                if (padding < padMargin) {
                    padding = padMargin
                }
                runtimeShaderEffect(
                    key = "SQuartorDockBarRaisedLensV7",
                    shaderString = AGSL_DOCK_BAR_RAISED_LENS_SHADER,
                    uniformShaderName = "content",
                ) {
                    setFloatUniform("size", size.width, size.height)
                    setFloatUniform("offset", -padding, -padding)
                    setFloatUniform("density", 1.dp.toPx())
                    setFloatUniform("brightness", 1.00f * lightFrac + 1.16f * darkFrac)
                    setFloatUniform("chromaBoost", 1.65f * lightFrac + 1.55f * darkFrac)
                    setFloatUniform("maxDisp", 0.24f)
                    setFloatUniform("lightMode", lightFrac)
                    setFloatUniform("liftProgress", t)
                    setFloatUniform("restPillColor", restColor.red, restColor.green, restColor.blue, restColor.alpha)
                }
            }
        }
    }

    val iconLensEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(appIsLight, darkSurfaceFracState, liftState) {
        {
            // Read reactive snapshot states BEFORE the `size` guard so `onAttach()` registers
            // `observeReads` observers and `zoomFactor` tracks every frame of `liftState`.
            val t = liftState.value.coerceIn(0f, 1f)
            val darkFrac = darkSurfaceFracState.value.coerceIn(0f, 1f)
            val lightFrac = 1f - darkFrac
            if (size.width.isFinite() && size.height.isFinite() && size.width > 1f && size.height > 1f) {
                val padMargin = 6.0.dp.toPx()
                if (padding < padMargin) {
                    padding = padMargin
                }
                val gR = 0.955f * lightFrac + 0.145f * darkFrac
                val gG = 0.960f * lightFrac + 0.150f * darkFrac
                val gB = 0.975f * lightFrac + 0.185f * darkFrac
                val recordScale = 1.0f + LENS_MAGNIFY
                runtimeShaderEffect(
                    key = "SQuartorDockIconConvexLensV3",
                    shaderString = AGSL_DOCK_ICON_CONVEX_LENS_SHADER,
                    uniformShaderName = "content",
                ) {
                    setFloatUniform("size", size.width, size.height)
                    setFloatUniform("offset", -padding, -padding)
                    setFloatUniform("density", 1.dp.toPx())
                    setFloatUniform("bevelPx", 11.5.dp.toPx())
                    setFloatUniform("refractionPx", (8.0f * t).dp.toPx())
                    setFloatUniform("dispersionPx", 0f)
                    setFloatUniform("rimBlurPx", (0.45f * t).dp.toPx())
                    setFloatUniform("zoomFactor", (1.0f + LENS_MAGNIFY * t) / recordScale)
                    setFloatUniform("brightness", 1.0f)
                    setFloatUniform("groundColor", gR, gG, gB)
                }
            }
        }
    }

    // Layer 1: Crystal-clear water droplet bending real page + Dock bar (4-corner prism caustics).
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
                backdrop = barLensBackdrop,
                shape = dropletShape,
                effects = barLensEffects,
                highlight = null,
                shadow = null,
                innerShadow = null,
                layerBlock = barDropletLayerBlock,
                onDrawBackdrop = dropletOnDrawBackdrop,
                onDrawSurface = noOpSurface,
            ),
    )

    // Layer 2: Independent crisp active icons lens (convex rim wrap + subtle chromatic edge glint).
    if (iconLensBackdrop != null) {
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
                    backdrop = iconLensBackdrop,
                    shape = dropletShape,
                    effects = iconLensEffects,
                    highlight = null,
                    shadow = null,
                    innerShadow = null,
                    layerBlock = iconDropletLayerBlock,
                    onDrawBackdrop = dropletOnDrawBackdrop,
                    onDrawSurface = noOpSurface,
                ),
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
    solidHighlightFill: Boolean = false,
    highlightTint: Color = tint,
    mutedAlpha: Float = 0.34f,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.88f else 1f,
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
            togglePulse.snapTo(0.90f)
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
    val targetTint = when {
        solidHighlightFill && isHighlighted && enabled -> Color.White
        isHighlighted && enabled -> highlightTint
        else -> tint
    }
    val animatedTint by androidx.compose.animation.animateColorAsState(
        targetValue = targetTint,
        animationSpec = tween(durationMillis = 180),
        label = "batchSlotTint",
    )
    val targetBg = when {
        solidHighlightFill && isHighlighted && enabled -> highlightTint
        pressed && enabled -> targetTint.copy(alpha = 0.14f)
        isHighlighted && enabled -> highlightTint.copy(alpha = 0.16f)
        else -> Color.Transparent
    }
    val animatedBg by androidx.compose.animation.animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 180),
        label = "batchSlotBg",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(CircleShape)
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
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = Pair(icon, label),
            transitionSpec = {
                (androidx.compose.animation.fadeIn(tween(150)) +
                    androidx.compose.animation.scaleIn(
                        initialScale = 0.78f,
                        animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
                    )) togetherWith
                    (androidx.compose.animation.fadeOut(tween(100)) +
                        androidx.compose.animation.scaleOut(targetScale = 0.82f, animationSpec = tween(100)))
            },
            contentKey = { it.second },
            label = "batchSlotContent",
        ) { (curIcon, curLabel) ->
            Icon(
                imageVector = curIcon,
                contentDescription = curLabel,
                tint = animatedTint,
                modifier = Modifier.size(20.5.dp),
            )
        }
    }
}
