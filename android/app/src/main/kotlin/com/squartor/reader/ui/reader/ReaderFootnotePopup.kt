package com.squartor.reader.ui.reader

import android.graphics.RectF
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassPopupOpening
import com.squartor.reader.ui.glass.LiquidPopupFrameSnapshot
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.PopoverBlurEffectCache
import com.squartor.reader.ui.glass.RenderPerfLabState
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.SinglePassAgslPopoverGlassLayer
import com.squartor.reader.ui.glass.findPreBlurredBackdrop
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberLiquidGlassPopupDriver
import com.squartor.reader.ui.glass.scrollEdgeVeil
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.launch

internal data class ReaderFootnoteState(
    val label: String,
    val content: String,
    val anchorRect: Rect? = null,
)

/**
 * Shared-element Liquid Glass footnote bubble powered by the unified Glasmio physics driver
 * (`rememberLiquidGlassPopupDriver`) and single-pass AGSL true-refraction glass
 * (`SinglePassAgslPopoverGlassLayer`):
 * - Single seamless optical glass surface (zero two-layer rim/veil split, zero mid-flight blur pop)
 * - 2D tanh rubber-band drag + live finger spotlight + drag-away-to-dismiss
 * - Organic Glasmio landing recoil directly on the returning native Canvas superscript badge
 *   before atomic zero-flash handoff back to the reading page canvas.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReaderFootnoteGlassPopup(
    footnote: ReaderFootnoteState?,
    style: ReadingStyle,
    effectiveGlassPalette: AppPalette,
    glass: ReaderGlassColors,
    isPaperDark: Boolean,
    footnoteAccentArgb: Int,
    readerBackdrop: GlassBackdrop?,
    view: View,
    onPresentingChanged: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val targetOpen = footnote != null
    val density = LocalDensity.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val scope = rememberCoroutineScope()
    val latestOnPresentingChanged by rememberUpdatedState(onPresentingChanged)
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    val anchorRectRef = remember { arrayOfNulls<Rect>(1) }
    val targetRectRef = remember { arrayOfNulls<Rect>(1) }
    val endCornerPx = with(density) { 20.dp.toPx() }
    val landHapticArmed = remember { booleanArrayOf(false) }

    val driver = rememberLiquidGlassPopupDriver(
        visible = targetOpen,
        opening = LiquidGlassPopupOpening.Grow,
        animateOnEnter = true,
        instant = powerSave,
        itemCount = 1,
        anchorRectProvider = { anchorRectRef[0] },
        targetRectProvider = { targetRectRef[0] },
        densityVal = density.density,
        panelRadiusPx = endCornerPx,
        largeSheetMode = false,
        onSettledClosedSync = {
            if (landHapticArmed[0]) {
                landHapticArmed[0] = false
                if (Build.VERSION.SDK_INT >= 34) {
                    view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
                } else {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            }
            Snapshot.withMutableSnapshot {
                latestOnPresentingChanged(false)
            }
        },
    )

    val isSettledClosed = !targetOpen && driver.isSettledClosed
    SideEffect {
        if (targetOpen) {
            landHapticArmed[0] = true
            latestOnPresentingChanged(true)
        } else if (isSettledClosed) {
            latestOnPresentingChanged(false)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            latestOnPresentingChanged(false)
        }
    }

    val lastFootnoteRef = remember { arrayOfNulls<ReaderFootnoteState>(1) }
    if (footnote != null) {
        lastFootnoteRef[0] = footnote
    } else if (isSettledClosed) {
        lastFootnoteRef[0] = null
    }
    val displayFootnote = footnote ?: lastFootnoteRef[0]
    val isPresenting = displayFootnote != null && (targetOpen || !isSettledClosed)
    if (!isPresenting) return

    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val agslHolder = remember(readerBackdrop, preBlurredBackdrops, powerSave, surfaceMaterial) {
        if (!powerSave &&
            surfaceMaterial == SurfaceMaterialMode.liquidGlass &&
            RenderPerfLabState.singlePassAgslGlass &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            findPreBlurredBackdrop(readerBackdrop, preBlurredBackdrops)
        } else {
            null
        }
    }
    val useSinglePassAgsl = agslHolder != null

    val accentColor = remember(footnoteAccentArgb) { Color(footnoteAccentArgb) }
    val badgeBgColor = remember(accentColor) { accentColor.copy(alpha = 0.16f) }
    val badgeDrawRect = remember { RectF() }
    val liveOpacityOverride = LocalLiveReaderOverlayOpacityState.current?.floatValue
    val effectiveOpacity = if (liveOpacityOverride != null && !liveOpacityOverride.isNaN()) {
        liveOpacityOverride
    } else {
        style.readerOverlayOpacity
    }
    val agslPanelTint = remember(isPaperDark, effectiveOpacity) {
        val base = resolveReaderSheetGlassBaseColor(effectiveOpacity, isPaperDark)
        val targetAlpha = computeReaderOverlayTargetOpacity(effectiveOpacity, isPaperDark)
        base.copy(alpha = targetAlpha)
    }
    val fallbackOpacityMix = remember(isPaperDark, effectiveOpacity) {
        resolveReaderSheetOpacityMix(effectiveOpacity, isPaperDark)
    }
    val fallbackSheetTint = remember(isPaperDark, effectiveOpacity, fallbackOpacityMix.vitroTintAlpha) {
        resolveReaderSheetGlassBaseColor(effectiveOpacity, isPaperDark)
            .copy(alpha = fallbackOpacityMix.vitroTintAlpha.coerceAtLeast(0.24f))
    }

    val dragPullX = remember { Animatable(0f) }
    val dragPullY = remember { Animatable(0f) }
    var isTouching by remember { mutableStateOf(false) }
    var localPointer by remember { mutableStateOf(Offset.Unspecified) }

    LaunchedEffect(targetOpen) {
        if (!targetOpen) {
            isTouching = false
            localPointer = Offset.Unspecified
            if (abs(dragPullX.value) > 0.25f || abs(dragPullY.value) > 0.25f) {
                launch {
                    dragPullX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 460f))
                }
                launch {
                    dragPullY.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 460f))
                }
            }
        }
    }

    fun evaluateSnapshot(): LiquidPopupFrameSnapshot? {
        val a = anchorRectRef[0] ?: return null
        val t = targetRectRef[0] ?: return null
        val anchorCornerPx = (minOf(a.width, a.height) * 0.5f).coerceAtLeast(2f)
        return driver.evaluateSnapshot(
            anchorRect = a,
            targetRect = t,
            anchorCornerPx = anchorCornerPx,
            panelRadiusPx = endCornerPx,
            density = density.density,
            sourceHasGlassBackground = true,
        )
    }

    fun resolveSurfaceAlpha(): Float {
        if (isSettledClosed) return 0f
        val snap = evaluateSnapshot() ?: return 0f
        val p = snap.openProgress.coerceIn(0f, 1f)
        return if (targetOpen) {
            (p / 0.08f).coerceIn(0f, 1f)
        } else {
            (p / 0.14f).coerceIn(0f, 1f)
        }
    }

    val scrimInteraction = remember { MutableInteractionSource() }
    val contentBlurCache = remember { PopoverBlurEffectCache() }
    val bubbleClipPath = remember { Path() }
    val closeFreezeLayer = rememberGraphicsLayer()
    val closeFreezeReady = remember { mutableStateOf(false) }
    if (targetOpen && closeFreezeReady.value) {
        closeFreezeReady.value = false
    }
    val closeFreezeSizeRef = remember { arrayOf(IntSize.Zero) }

    val fallbackCornerSize = remember {
        object : CornerSize {
            override fun toPx(shapeSize: Size, density: Density): Float {
                val maxR = (minOf(shapeSize.width, shapeSize.height) * 0.5f).coerceAtLeast(0f)
                val r = evaluateSnapshot()?.panelRadiusPx ?: endCornerPx
                return r.coerceIn(0f, maxR)
            }
        }
    }
    val fallbackShape = remember(fallbackCornerSize) { RoundedCornerShape(fallbackCornerSize) }
    val safeTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(30f),
    ) {
        val safeTopPx = with(density) { (safeTop + 12.dp).toPx() }
        val safeBottomPx = with(density) { 28.dp.toPx() }
        val hMarginPx = with(density) { 16.dp.toPx() }
        val anchorGapPx = with(density) { 10.dp.toPx() }

        // Transparent outside-tap catcher dismisses and collapses bubble back into superscript badge (zero page dim)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    enabled = targetOpen,
                    interactionSource = scrimInteraction,
                    indication = null,
                ) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    latestOnDismiss()
                },
        )

        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                // [0] Single-Pass AGSL Liquid Glass (API 33+) or single-layer Vitro fallback (zero two-layer veil)
                if (agslHolder != null) {
                    SinglePassAgslPopoverGlassLayer(
                        holder = agslHolder,
                        snapshotProvider = { evaluateSnapshot() },
                        dragPullProvider = { Offset(dragPullX.value, dragPullY.value) },
                        surfaceAlphaProvider = { resolveSurfaceAlpha() },
                        isDark = isPaperDark,
                        blurLevel = style.glassBlurLevel,
                        isDockOrbAnchor = false,
                        panelTintOverride = agslPanelTint,
                        anchorTintOverride = badgeBgColor,
                        pointerOverlayProvider = {
                            val t = targetRectRef[0]
                            if (localPointer != Offset.Unspecified && t != null) {
                                Offset(
                                    x = t.left + dragPullX.value + localPointer.x,
                                    y = t.top + dragPullY.value + localPointer.y,
                                )
                            } else {
                                Offset.Unspecified
                            }
                        },
                        pointerPressedProvider = { isTouching },
                        reserveRectProvider = { targetRectRef[0] },
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .graphicsLayer { alpha = resolveSurfaceAlpha() }
                            .ios27GlassSurface(
                                shape = fallbackShape,
                                palette = effectiveGlassPalette,
                                style = style,
                                variant = Ios27GlassVariant.Chrome,
                                backdrop = if (powerSave) null else readerBackdrop,
                                tintOverride = fallbackSheetTint,
                                showContrastBorder = false,
                                darkPaperOverride = isPaperDark,
                                disableAcrossBlur = false,
                                showFingerHighlight = false,
                            ),
                    )
                }

                // [1] Interactive footnote body clipped to live Glasmio silhouette + 2D rubber-band drag
                Box(
                    modifier = Modifier
                        .widthIn(min = 180.dp, max = 300.dp)
                        .drawWithContent {
                            val snap = evaluateSnapshot()
                            val t = targetRectRef[0]
                            if (snap != null && t != null) {
                                val clipL = snap.panelRect.left - t.left
                                val clipT = snap.panelRect.top - t.top
                                val clipR = snap.panelRect.right - t.left
                                val clipB = snap.panelRect.bottom - t.top
                                val radX = snap.panelRadiusXPx.coerceIn(1f, snap.panelRect.width * 0.5f)
                                val radY = snap.panelRadiusYPx.coerceIn(1f, snap.panelRect.height * 0.5f)
                                if (clipR > clipL + 1f && clipB > clipT + 1f) {
                                    bubbleClipPath.rewind()
                                    bubbleClipPath.addRoundRect(
                                        RoundRect(
                                            left = clipL,
                                            top = clipT,
                                            right = clipR,
                                            bottom = clipB,
                                            cornerRadius = CornerRadius(radX, radY),
                                        ),
                                    )
                                    clipPath(bubbleClipPath) {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                            } else {
                                drawContent()
                            }
                        }
                        .graphicsLayer {
                            val snap = evaluateSnapshot()
                            val target = targetRectRef[0]
                            if (snap != null && target != null) {
                                val localL = snap.panelRect.left - target.left
                                val localT = snap.panelRect.top - target.top
                                val curW = snap.panelRect.width.coerceAtLeast(1f)
                                val curH = snap.panelRect.height.coerceAtLeast(1f)
                                val fullW = size.width.coerceAtLeast(1f)
                                val fullH = size.height.coerceAtLeast(1f)
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = (curW / fullW) * snap.contentZoom
                                scaleY = (curH / fullH) * snap.contentZoom
                                translationX = localL + curW * 0.5f * (1f - snap.contentZoom)
                                translationY = localT + curH * 0.5f * (1f - snap.contentZoom)
                                alpha = snap.contentAlpha.coerceIn(0f, 1f)
                                renderEffect = contentBlurCache.resolveBlurEffect(
                                    blurDp = snap.contentBlurDp,
                                    densityVal = this.density,
                                    enabled = !powerSave,
                                )
                            } else {
                                alpha = 0f
                            }
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .drawBehind {
                                if (!targetOpen && closeFreezeReady.value && closeFreezeSizeRef[0].width > 0) {
                                    drawLayer(closeFreezeLayer)
                                }
                            },
                    )
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                if (!targetOpen && closeFreezeReady.value) {
                                    translationX = -100_000f
                                    alpha = 0f
                                }
                            }
                            .then(
                                if (targetOpen) {
                                    Modifier.pointerInput(targetOpen) {
                                        val maxPullPx = with(density) { 18.dp.toPx() }
                                        val dismissPullPx = with(density) { 56.dp.toPx() }
                                        awaitEachGesture {
                                            val firstEvent = awaitPointerEvent(PointerEventPass.Main)
                                            val down = firstEvent.changes.firstOrNull { it.pressed } ?: return@awaitEachGesture
                                            val startPos = down.position
                                            val pointerId = down.id
                                            isTouching = true
                                            localPointer = startPos
                                            var maxDragDist = 0f
                                            var draggingPanel = false

                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Main)
                                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                if (!change.pressed) {
                                                    isTouching = false
                                                    localPointer = Offset.Unspecified
                                                    if (draggingPanel && maxDragDist >= dismissPullPx) {
                                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                        latestOnDismiss()
                                                    } else if (draggingPanel) {
                                                        scope.launch {
                                                            dragPullX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                                        }
                                                        scope.launch {
                                                            dragPullY.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                                        }
                                                    }
                                                    break
                                                }
                                                localPointer = change.position
                                                if (!change.isConsumed) {
                                                    val dx = change.position.x - startPos.x
                                                    val dy = change.position.y - startPos.y
                                                    val dist = hypot(dx, dy)
                                                    if (!draggingPanel && dist > viewConfiguration.touchSlop) {
                                                        draggingPanel = true
                                                    }
                                                    if (draggingPanel) {
                                                        change.consume()
                                                        if (dist > maxDragDist) maxDragDist = dist
                                                        val rx = maxPullPx * tanh(dx * 0.28f / maxPullPx.coerceAtLeast(1f))
                                                        val ry = maxPullPx * tanh(dy * 0.28f / maxPullPx.coerceAtLeast(1f))
                                                        scope.launch {
                                                            dragPullX.snapTo(rx)
                                                            dragPullY.snapTo(ry)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .drawWithContent {
                                if (!targetOpen) {
                                    val wPx = size.width.roundToInt()
                                    val hPx = size.height.roundToInt()
                                    if (wPx > 0 && hPx > 0) {
                                        val sz = IntSize(wPx, hPx)
                                        if (!closeFreezeReady.value || closeFreezeSizeRef[0] != sz) {
                                            closeFreezeLayer.alpha = 1f
                                            closeFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                            closeFreezeLayer.record(size = sz) {
                                                this@drawWithContent.drawContent()
                                            }
                                            closeFreezeSizeRef[0] = sz
                                            closeFreezeReady.value = true
                                        }
                                        drawLayer(closeFreezeLayer)
                                        return@drawWithContent
                                    }
                                }
                                this@drawWithContent.drawContent()
                            }
                            .padding(horizontal = 15.dp, vertical = 12.dp),
                    ) {
                        CompositionLocalProvider(
                            LocalVitroBackdrop provides null,
                            LocalKyantBackdrop provides null,
                            LocalGlassDarkTheme provides isPaperDark,
                        ) {
                            val noteScrollState = rememberScrollState()
                            Column(
                                modifier = Modifier
                                    .heightIn(max = 220.dp)
                                    .scrollEdgeVeil(
                                        spec = ScrollEdgeTokens.Footnote,
                                        enableTop = noteScrollState.canScrollBackward,
                                        enableBottom = noteScrollState.canScrollForward,
                                        enabled = targetOpen && (noteScrollState.canScrollBackward || noteScrollState.canScrollForward),
                                    )
                                    .verticalScroll(noteScrollState),
                            ) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = if (displayFootnote.label == "注") "注释" else "注释 · ${displayFootnote.label}",
                                        color = accentColor,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    )
                                }
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = displayFootnote.content,
                                    color = glass.text.copy(alpha = 0.94f),
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.5.sp,
                                    fontWeight = FontWeight.Normal,
                                )
                            }
                        }
                    }
                }

                // [2] Exact-pixel native Canvas superscript badge riding Glasmio's live sourceLobe
                // recoil & landing rebound before zero-flash atomic handoff to the page canvas.
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val snap = evaluateSnapshot() ?: return@Canvas
                    val anchor = anchorRectRef[0] ?: return@Canvas
                    val badgeAlpha = snap.anchorLabelAlpha.coerceIn(0f, 1f)
                    if (badgeAlpha <= 0.002f) return@Canvas
                    val liveBody = if (snap.hasAnchorBody) snap.anchorBodyRect else anchor
                    val cx = liveBody.center.x + dragPullX.value * (1f - badgeAlpha) * 0.25f
                    val cy = liveBody.center.y + dragPullY.value * (1f - badgeAlpha) * 0.25f
                    val sw = anchor.width.coerceAtLeast(10f)
                    val sh = anchor.height.coerceAtLeast(10f)
                    val scaleX = (liveBody.width / sw).coerceIn(0.84f, 1.18f) * snap.anchorLabelZoom.coerceIn(0.90f, 1.12f)
                    val scaleY = (liveBody.height / sh).coerceIn(0.84f, 1.18f) * snap.anchorLabelZoom.coerceIn(0.90f, 1.12f)
                    val baseTextSizePx = (sh / 0.50f).coerceAtLeast(16f)
                    badgeDrawRect.set(
                        cx - sw * 0.5f,
                        cy - sh * 0.5f,
                        cx + sw * 0.5f,
                        cy + sh * 0.5f,
                    )
                    drawIntoCanvas { canvas ->
                        val native = canvas.nativeCanvas
                        native.save()
                        if (abs(scaleX - 1f) > 0.001f || abs(scaleY - 1f) > 0.001f) {
                            native.scale(scaleX, scaleY, cx, cy)
                        }
                        NativeStaticLayoutPager.drawFootnoteBadgeExact(
                            canvas = native,
                            label = displayFootnote.label,
                            rect = badgeDrawRect,
                            baseTextSizePx = baseTextSizePx,
                            accentColorArgb = footnoteAccentArgb,
                            alphaMultiplier = badgeAlpha,
                        )
                        native.restore()
                    }
                }
            },
        ) { measurables, constraints ->
            val layoutW = constraints.maxWidth.coerceAtLeast(1)
            val layoutH = constraints.maxHeight.coerceAtLeast(1)
            val maxBubbleW = with(density) { 300.dp.roundToPx() }
                .coerceAtMost((layoutW - (hMarginPx * 2f).roundToInt()).coerceAtLeast(180))
            val minBubbleW = minOf(with(density) { 180.dp.roundToPx() }, maxBubbleW)

            val contentPlaceable = measurables[1].measure(
                Constraints(
                    minWidth = minBubbleW,
                    maxWidth = maxBubbleW,
                    minHeight = 0,
                    maxHeight = (layoutH - (safeTopPx + safeBottomPx).roundToInt()).coerceAtLeast(120),
                ),
            )
            val endW = contentPlaceable.width.toFloat().coerceAtLeast(1f)
            val endH = contentPlaceable.height.toFloat().coerceAtLeast(1f)

            val anchor = displayFootnote.anchorRect
            val fallbackOrb = with(density) { 18.dp.toPx() }
            val startW = anchor?.width?.coerceAtLeast(10f) ?: fallbackOrb
            val startH = anchor?.height?.coerceAtLeast(10f) ?: fallbackOrb
            val startCenterX = anchor?.center?.x ?: (layoutW * 0.5f)
            val startCenterY = anchor?.center?.y ?: (layoutH * 0.5f)
            val resolvedAnchorRect = Rect(
                left = startCenterX - startW * 0.5f,
                top = startCenterY - startH * 0.5f,
                right = startCenterX + startW * 0.5f,
                bottom = startCenterY + startH * 0.5f,
            )

            val minEndLeft = hMarginPx
            val maxEndLeft = (layoutW - hMarginPx - endW).coerceAtLeast(minEndLeft)
            val endLeft = (startCenterX - endW * 0.5f).coerceIn(minEndLeft, maxEndLeft)

            val minEndTop = safeTopPx
            val maxEndTop = (layoutH - safeBottomPx - endH).coerceAtLeast(minEndTop)
            val endTop = if (anchor != null) {
                val aboveTop = anchor.top - anchorGapPx - endH
                val belowTop = anchor.bottom + anchorGapPx
                when {
                    aboveTop >= minEndTop -> aboveTop.coerceIn(minEndTop, maxEndTop)
                    belowTop <= maxEndTop -> belowTop.coerceIn(minEndTop, maxEndTop)
                    else -> ((layoutH - endH) * 0.5f).coerceIn(minEndTop, maxEndTop)
                }
            } else {
                ((layoutH - endH) * 0.5f).coerceIn(minEndTop, maxEndTop)
            }
            val resolvedTargetRect = Rect(
                left = endLeft,
                top = endTop,
                right = endLeft + endW,
                bottom = endTop + endH,
            )
            anchorRectRef[0] = resolvedAnchorRect
            targetRectRef[0] = resolvedTargetRect

            val fallbackSnap = if (!useSinglePassAgsl) evaluateSnapshot() else null
            val fallbackRect = fallbackSnap?.panelRect ?: resolvedTargetRect
            val glassPlaceable = if (useSinglePassAgsl) {
                measurables[0].measure(Constraints.fixed(layoutW, layoutH))
            } else {
                measurables[0].measure(
                    Constraints.fixed(
                        fallbackRect.width.roundToInt().coerceAtLeast(1),
                        fallbackRect.height.roundToInt().coerceAtLeast(1),
                    ),
                )
            }
            val originPlaceable = measurables[2].measure(Constraints.fixed(layoutW, layoutH))

            layout(layoutW, layoutH) {
                val pullX = dragPullX.value
                val pullY = dragPullY.value
                if (useSinglePassAgsl) {
                    glassPlaceable.placeRelative(0, 0)
                } else {
                    glassPlaceable.placeRelative(
                        (fallbackRect.left + pullX).roundToInt(),
                        (fallbackRect.top + pullY).roundToInt(),
                    )
                }
                contentPlaceable.placeRelative(
                    (resolvedTargetRect.left + pullX).roundToInt(),
                    (resolvedTargetRect.top + pullY).roundToInt(),
                )
                originPlaceable.placeRelative(0, 0)
            }
        }
    }
}
