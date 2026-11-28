package com.squartor.reader.ui.reader

import android.graphics.RectF
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.scrollEdgeVeil
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal data class ReaderFootnoteState(
    val label: String,
    val content: String,
    val anchorRect: Rect? = null,
)

private class FootnoteBubbleGeom {
    var endW by mutableFloatStateOf(1f)
    var endH by mutableFloatStateOf(1f)
    var curW by mutableFloatStateOf(1f)
    var curH by mutableFloatStateOf(1f)
    var curCornerPx by mutableFloatStateOf(0f)
    var curCenterX by mutableFloatStateOf(0f)
    var curCenterY by mutableFloatStateOf(0f)
    var startW by mutableFloatStateOf(18f)
    var startH by mutableFloatStateOf(18f)
}

/**
 * Shared-element Liquid Glass footnote bubble ("一镜到底"):
 * Page canvas hides its static superscript badge while presenting, and this node morphs 1:1
 * from/to the exact borderless superscript pill rect (`anchorRect`), then performs a single
 * crisp haptic + elastic rebound directly on the returning badge before handing back to the canvas.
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
    val expandedState = remember { MutableTransitionState(false) }
    expandedState.targetState = targetOpen

    val transition = rememberTransition(expandedState, label = "readerFootnoteMorph")
    val rawWidthT by transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.68f, stiffness = 420f, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = 0.90f, stiffness = 460f, visibilityThreshold = 0.001f)
            }
        },
        label = "footnoteWidthT",
    ) { expanded -> if (expanded) 1f else 0f }

    val rawHeightT by transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.72f, stiffness = 340f, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = 0.90f, stiffness = 460f, visibilityThreshold = 0.001f)
            }
        },
        label = "footnoteHeightT",
    ) { expanded -> if (expanded) 1f else 0f }

    val centerT by transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.74f, stiffness = 540f, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = 0.90f, stiffness = 480f, visibilityThreshold = 0.001f)
            }
        },
        label = "footnoteCenterT",
    ) { expanded -> if (expanded) 1f else 0f }

    val boundsT = ((rawWidthT.coerceIn(0f, 1f) + rawHeightT.coerceIn(0f, 1f)) * 0.5f).coerceIn(0f, 1f)
    val collapseMetric = maxOf(boundsT, centerT.coerceIn(0f, 1f))

    // Close-landing elastic rebound directly on the returned superscript badge
    val landScale = remember { Animatable(1f) }
    var landReboundActive by remember { mutableStateOf(false) }
    var landArmed by remember { mutableStateOf(false) }
    val latestOnPresentingChanged by rememberUpdatedState(onPresentingChanged)

    LaunchedEffect(targetOpen) {
        if (targetOpen) {
            latestOnPresentingChanged(true)
            landArmed = true
            landReboundActive = false
            landScale.snapTo(1f)
        }
    }
    val landPhaseReached = !targetOpen && collapseMetric <= 0.05f
    LaunchedEffect(landPhaseReached) {
        if (landPhaseReached && landArmed) {
            landArmed = false
            landReboundActive = true
            if (Build.VERSION.SDK_INT >= 34) {
                view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
            } else {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            landScale.animateTo(
                targetValue = 0.93f,
                animationSpec = tween(durationMillis = 55, easing = FastOutSlowInEasing),
            )
            landScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.44f, stiffness = 540f),
            )
            // Atomically restore page canvas badge and unmount popup in the exact same snapshot frame (zero flash)
            Snapshot.withMutableSnapshot {
                latestOnPresentingChanged(false)
                landReboundActive = false
            }
        }
    }

    val isSettledClosed = !targetOpen &&
        !transition.targetState &&
        !transition.currentState &&
        !transition.isRunning &&
        collapseMetric <= 0.004f &&
        !landReboundActive

    LaunchedEffect(isSettledClosed) {
        if (isSettledClosed) {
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
    if (!isPresenting || displayFootnote == null) return

    val scrimAlpha by animateFloatAsState(
        targetValue = if (targetOpen) (if (isPaperDark) 0.14f else 0.06f) else 0f,
        animationSpec = tween(durationMillis = if (targetOpen) 160 else 130),
        label = "footnoteScrimAlpha",
    )

    val collapseFadeAlpha = if (targetOpen) {
        (boundsT / 0.08f).coerceIn(0f, 1f)
    } else {
        val raw = ((0.24f - collapseMetric) / 0.22f).coerceIn(0f, 1f)
        val takeover = raw * raw * (3f - 2f * raw)
        (1f - takeover).coerceIn(0f, 1f)
    }
    val contentAlpha = if (targetOpen) {
        ((boundsT - 0.14f) / 0.30f).coerceIn(0f, 1f)
    } else {
        ((boundsT - 0.48f) / 0.36f).coerceIn(0f, 1f)
    }
    val originBadgeAlpha = when {
        targetOpen -> (1f - ((boundsT - 0.03f).coerceAtLeast(0f) / 0.19f)).coerceIn(0f, 1f)
        landPhaseReached || landReboundActive -> 1f
        else -> {
            val raw = ((0.44f - boundsT) / 0.22f).coerceIn(0f, 1f)
            raw * raw * (3f - 2f * raw)
        }
    }

    val accentColor = remember(footnoteAccentArgb) { Color(footnoteAccentArgb) }
    val badgeBgColor = accentColor.copy(alpha = 0.16f)
    val badgeDrawRect = remember { RectF() }
    val opacityMix = remember(isPaperDark, style.readerOverlayOpacity) {
        resolveReaderSheetOpacityMix(style.readerOverlayOpacity, isPaperDark)
    }
    val sheetBaseColor = if (isPaperDark) Color(0xFF1E2028) else Color(0xFFF6F7FB)
    val sheetTint = remember(sheetBaseColor, opacityMix.vitroTintAlpha) {
        sheetBaseColor.copy(alpha = opacityMix.vitroTintAlpha.coerceAtLeast(0.22f))
    }
    val originTintBlend = (1f - (boundsT / 0.32f)).coerceIn(0f, 1f)
    val morphTintOverride = lerpColor(sheetTint, badgeBgColor, originTintBlend)

    val density = LocalDensity.current
    val powerSave = LocalPowerSaveMode.current
    val scrimInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }
    val bubbleGeom = remember { FootnoteBubbleGeom() }
    val morphCornerSize = remember(bubbleGeom) {
        object : CornerSize {
            override fun toPx(shapeSize: Size, density: Density): Float {
                val maxR = (minOf(shapeSize.width, shapeSize.height) * 0.5f).coerceAtLeast(0f)
                return bubbleGeom.curCornerPx.coerceIn(0f, maxR)
            }
        }
    }
    val morphShape = remember(morphCornerSize) { RoundedCornerShape(morphCornerSize) }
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

        // Outside-tap scrim dismisses and collapses bubble back into superscript marker
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    enabled = targetOpen,
                    interactionSource = scrimInteraction,
                    indication = null,
                ) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onDismiss()
                },
        )

        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                // [0] Live Vitro liquid-glass bubble background (PrebakedOuterShadow + continuous opacity veil)
                Box(
                    modifier = Modifier
                        .graphicsLayer { alpha = collapseFadeAlpha }
                        .drawWithContent {
                            val sAlpha = (if (isPaperDark) 0.28f else 0.11f) * boundsT * collapseFadeAlpha
                            if (!powerSave && sAlpha > 0.004f && size.width > 2f && size.height > 2f) {
                                com.squartor.reader.PrebakedOuterShadow.draw(
                                    scope = this,
                                    left = 0f,
                                    top = 2.dp.toPx() * boundsT,
                                    width = size.width,
                                    height = size.height,
                                    spreadPx = 16.dp.toPx() * boundsT,
                                    tint = Color.Black,
                                    alpha = sAlpha,
                                    cornerRadiusPx = bubbleGeom.curCornerPx,
                                )
                            }
                            drawContent()
                            if (opacityMix.postVitroVeilAlpha > 0.003f) {
                                val ramp = ((boundsT - 0.15f) / 0.30f).coerceIn(0f, 1f)
                                val veilA = (opacityMix.postVitroVeilAlpha * ramp).coerceIn(0f, 1f)
                                if (veilA > 0.003f) {
                                    val r = bubbleGeom.curCornerPx.coerceIn(0f, minOf(size.width, size.height) * 0.5f)
                                    drawRoundRect(
                                        color = sheetBaseColor.copy(alpha = veilA),
                                        cornerRadius = CornerRadius(r, r),
                                    )
                                }
                            }
                        }
                        .ios27GlassSurface(
                            shape = morphShape,
                            palette = effectiveGlassPalette,
                            style = style,
                            variant = Ios27GlassVariant.ReaderSheet,
                            backdrop = if (powerSave) null else readerBackdrop,
                            tintOverride = morphTintOverride,
                            showContrastBorder = false,
                            darkPaperOverride = isPaperDark,
                            disableAcrossBlur = boundsT < 0.96f,
                            showFingerHighlight = false,
                        )
                        .clickable(
                            enabled = targetOpen,
                            interactionSource = cardInteraction,
                            indication = null,
                        ) {},
                )

                // [1] Compact footnote body clipped cleanly inside live bubble bounds
                val bubbleClipPath = remember { Path() }
                Box(
                    modifier = Modifier
                        .widthIn(min = 180.dp, max = 300.dp)
                        .drawWithContent {
                            val insetPx = 1.dp.toPx()
                            val effW = (bubbleGeom.curW - insetPx * 2f).coerceAtLeast(1f)
                            val effH = (bubbleGeom.curH - insetPx * 2f).coerceAtLeast(1f)
                            val effCorner = (bubbleGeom.curCornerPx - insetPx).coerceAtLeast(0f)
                            val left = (size.width - effW) * 0.5f
                            val top = (size.height - effH) * 0.5f
                            bubbleClipPath.rewind()
                            bubbleClipPath.addRoundRect(
                                RoundRect(
                                    left = left,
                                    top = top,
                                    right = left + effW,
                                    bottom = top + effH,
                                    cornerRadius = CornerRadius(effCorner, effCorner),
                                ),
                            )
                            clipPath(bubbleClipPath) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        .graphicsLayer {
                            val contentScale = 0.86f + 0.14f * boundsT
                            alpha = contentAlpha
                            scaleX = contentScale
                            scaleY = contentScale
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                        }
                        .padding(horizontal = 15.dp, vertical = 12.dp),
                ) {
                    CompositionLocalProvider(
                        LocalVitroBackdrop provides null,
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
                                    enabled = targetOpen,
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

                // [2] Exact-pixel native Canvas superscript badge: zero font-metric/rounding shift on return
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val badgeAlpha = originBadgeAlpha
                    if (badgeAlpha <= 0.002f) return@Canvas
                    val cx = bubbleGeom.curCenterX
                    val cy = bubbleGeom.curCenterY
                    val sw = bubbleGeom.startW
                    val sh = bubbleGeom.startH
                    val s = when {
                        landReboundActive -> landScale.value
                        targetOpen -> 0.94f + 0.06f * badgeAlpha
                        else -> 1f
                    }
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
                        if (abs(s - 1f) > 0.0005f) {
                            native.scale(s, s, cx, cy)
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
            val maxBubbleW = with(density) { 300.dp.roundToPx() }.coerceAtMost((layoutW - (hMarginPx * 2f).roundToInt()).coerceAtLeast(180))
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
            val endCenterX = endLeft + endW * 0.5f
            val endCenterY = endTop + endH * 0.5f

            val curW = (startW + (endW - startW) * rawWidthT).coerceAtLeast(10f)
            val curH = (startH + (endH - startH) * rawHeightT).coerceAtLeast(10f)
            val centerX = startCenterX + (endCenterX - startCenterX) * centerT
            val centerY = startCenterY + (endCenterY - startCenterY) * centerT

            val startCornerPx = minOf(startW, startH) * 0.5f
            val endCornerPx = with(density) { 20.dp.toPx() }
            val curCornerPx = startCornerPx + (endCornerPx - startCornerPx) * boundsT

            bubbleGeom.endW = endW
            bubbleGeom.endH = endH
            bubbleGeom.curW = curW
            bubbleGeom.curH = curH
            bubbleGeom.curCornerPx = curCornerPx
            bubbleGeom.curCenterX = centerX
            bubbleGeom.curCenterY = centerY
            bubbleGeom.startW = startW
            bubbleGeom.startH = startH

            val glassPlaceable = measurables[0].measure(
                Constraints.fixed(curW.roundToInt().coerceAtLeast(1), curH.roundToInt().coerceAtLeast(1)),
            )
            val originPlaceable = measurables.getOrNull(2)?.measure(
                Constraints.fixed(layoutW, layoutH),
            )

            layout(layoutW, layoutH) {
                glassPlaceable.placeRelative(
                    (centerX - curW * 0.5f).roundToInt(),
                    (centerY - curH * 0.5f).roundToInt(),
                )
                contentPlaceable.placeRelative(
                    (centerX - endW * 0.5f).roundToInt(),
                    (centerY - endH * 0.5f).roundToInt(),
                )
                originPlaceable?.placeRelative(0, 0)
            }
        }
    }
}
