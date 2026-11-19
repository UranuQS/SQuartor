package com.squartor.reader.ui.reader

import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberSafeGlassEffectState
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassEffectContainer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun ReaderAppleBooks272DockBar(
    style: ReadingStyle,
    isPaperDark: Boolean,
    backdrop: io.github.itshedimisawi.vitro.GlassBackdrop,
    effectiveGlassPalette: AppPalette,
    glass: ReaderGlassColors,
    chapterTitle: String,
    chapterTitles: List<String> = emptyList(),
    currentChapterIndex: Int = 0,
    progress: Float,
    dockInteractive: Boolean = true,
    tocTargetOpen: Boolean = false,
    settingsTargetOpen: Boolean = false,
    hideTocOrbGlass: Boolean = false,
    tocDockReveal: Float = 1f,
    tocOrbIconReveal: Float = 1f,
    aaDockReveal: Float = 1f,
    aaAccentEngaged: Boolean = false,
    tocIconColor: Color,
    aaLabelColor: Color,
    aaSubLabelColor: Color,
    tocInteraction: MutableInteractionSource,
    tocPressed: Boolean,
    tocDragging: Boolean,
    onTocDraggingChanged: (Boolean) -> Unit,
    aaInteraction: MutableInteractionSource,
    aaPressed: Boolean,
    aaDragging: Boolean,
    onAaDraggingChanged: (Boolean) -> Unit,
    onTocOrbBoundsChanged: (Rect) -> Unit = {},
    onAaPillBoundsChanged: (Rect) -> Unit = {},
    onTapToc: (Rect?) -> Unit,
    onJumpToChapter: (Int) -> Unit = {},
    onScrubStart: () -> Unit = {},
    onScrubChange: (Float) -> Unit = {},
    onScrubEnd: () -> Unit = {},
    onTapSettings: (Rect?) -> Unit,
) {
    val barHeight = 62.dp
    val orbSize = 58.dp
    val overflowPad = 14.dp
    val outerHeight = barHeight + overflowPad * 2
    val pillShape = RoundedCornerShape(31.dp)
    val actionGap = 10.dp

    val isLight = !isPaperDark
    val activeTint = if (isLight) {
        effectiveGlassPalette.accentText
    } else {
        lerpColor(effectiveGlassPalette.primarySoft, Color.White, 0.20f)
    }
    val chapterTitleInk = if (isLight) Color(0xFF1E1D23) else Color(0xFFF2F4FA)
    val percent = (progress.coerceIn(0f, 1f) * 100f).roundToInt().coerceIn(0, 100)

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val currentDockInteractive by rememberUpdatedState(dockInteractive)
    val tocButtonInteractive = dockInteractive
    val aaButtonInteractive = dockInteractive
    val currentTocInteractive by rememberUpdatedState(tocButtonInteractive)
    val currentAaInteractive by rememberUpdatedState(aaButtonInteractive)
    val currentAllowTocRubber by rememberUpdatedState(!tocTargetOpen && tocDockReveal > 0.5f)
    val currentAllowAaRubber by rememberUpdatedState(!settingsTargetOpen && aaDockReveal > 0.5f)

    // Right TOC orb physics + persistent GlassEffectState (never reset when hideTocOrbGlass toggles)
    val tocGlassState = rememberSafeGlassEffectState(
        interactionSource = tocInteraction,
        active = true,
    )
    var tocRestingRect by remember { mutableStateOf<Rect?>(null) }
    var tocPointerPos by remember { mutableStateOf<Offset?>(null) }
    val tocLift by animateFloatAsState(
        targetValue = if ((tocPressed || tocDragging) && dockInteractive && !tocTargetOpen && tocDockReveal > 0.5f) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
        label = "dockTocLift",
    )
    val tocIconScale = 1f + 0.18f * tocLift
    val maxOrbPullPx = with(density) { 14.dp.toPx() }
    val orbCommitRadiusPx = with(density) { 44.dp.toPx() }
    val orbDragX = remember { Animatable(0f) }
    val orbDragY = remember { Animatable(0f) }
    val currentOnTapToc by rememberUpdatedState(onTapToc)
    val currentOnTocDraggingChanged by rememberUpdatedState(onTocDraggingChanged)

    // Left Aa Typography droplet pill physics
    var aaRestingRect by remember { mutableStateOf<Rect?>(null) }
    var aaPointerPos by remember { mutableStateOf<Offset?>(null) }
    val aaLift by animateFloatAsState(
        targetValue = if ((aaPressed || aaDragging) && dockInteractive && !settingsTargetOpen && aaDockReveal > 0.5f) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
        label = "dockAaLift",
    )
    val maxAaPullXPx = with(density) { 10.dp.toPx() }
    val maxAaPullYPx = with(density) { 14.dp.toPx() }
    val aaCommitRadiusPx = with(density) { 44.dp.toPx() }
    val aaDragX = remember { Animatable(0f) }
    val aaDragY = remember { Animatable(0f) }
    val currentOnTapSettings by rememberUpdatedState(onTapSettings)
    val currentOnAaDraggingChanged by rememberUpdatedState(onAaDraggingChanged)

    // Close-landing rebound ("抖一下"): when a sheet's glass blob lands back into its Dock button,
    // the button takes a brief compression impulse and springs elastically through ~1.05 back to 1.0.
    val aaLandScale = remember { Animatable(1f) }
    val tocLandScale = remember { Animatable(1f) }
    val aaLanded = aaDockReveal >= 0.15f
    val tocLanded = tocDockReveal >= 0.15f
    var aaLandArmed by remember { mutableStateOf(false) }
    var tocLandArmed by remember { mutableStateOf(false) }
    LaunchedEffect(aaLanded) {
        if (aaLanded && aaLandArmed) {
            aaLandScale.snapTo(0.90f)
            aaLandScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f),
                initialVelocity = 1.2f,
            )
        }
        aaLandArmed = true
    }
    LaunchedEffect(tocLanded) {
        if (tocLanded && tocLandArmed) {
            tocLandScale.snapTo(0.90f)
            tocLandScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f),
                initialVelocity = 1.2f,
            )
        }
        tocLandArmed = true
    }
    val aaShadowPaint = remember { AndroidPaint().apply { isAntiAlias = true } }
    val dockPowerSave = LocalPowerSaveMode.current
    val dockBlurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    val lightDockTintOverride = remember(isLight, dockBlurLevel) {
        if (!isLight) {
            Color.Unspecified
        } else {
            Color(0xFFECEDF3).copy(alpha = (0.64f + dockBlurLevel * 0.28f).coerceIn(0.62f, 0.94f))
        }
    }
    val cachedPillShadowClipPath = remember { Path() }
    val cachedOrbShadowClipPath = remember { Path() }
    val cachedAmbientShadowBlurPx = with(density) { 14.dp.toPx() }.coerceAtLeast(1f)
    val cachedSpotShadowBlurPx = with(density) { 5.dp.toPx() }.coerceAtLeast(1f)
    val cachedDockAmbientShadowPaint = remember(cachedAmbientShadowBlurPx) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(cachedAmbientShadowBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val cachedDockSpotShadowPaint = remember(cachedSpotShadowBlurPx) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(cachedSpotShadowBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }

    val aaRestFill by animateColorAsState(
        targetValue = when {
            aaAccentEngaged && isLight -> Color.White.copy(alpha = 0.86f)
            aaAccentEngaged -> Color.White.copy(alpha = 0.22f)
            isLight -> Color.White.copy(alpha = 0.56f)
            else -> Color.White.copy(alpha = 0.12f)
        },
        animationSpec = tween(
            durationMillis = if (aaAccentEngaged) 100 else 420,
            easing = FastOutSlowInEasing,
        ),
        label = "dockAaRestFill",
    )
    val aaLiftedFill = if (isLight) {
        Color.White.copy(alpha = 0.90f)
    } else {
        Color.White.copy(alpha = 0.28f)
    }

    fun snapshotAaLiveBounds(): Rect? {
        val base = aaRestingRect ?: return null
        val padX = with(density) { 6.dp.toPx() } * aaLift
        val padY = with(density) { 7.dp.toPx() } * aaLift
        val dx = aaDragX.value
        val dy = aaDragY.value
        return Rect(
            left = base.left - padX + dx,
            top = base.top - padY + dy,
            right = base.right + padX + dx,
            bottom = base.bottom + padY + dy,
        )
    }

    fun snapshotTocLiveBounds(): Rect? {
        val base = tocRestingRect ?: return null
        val swellScale = 1f + 0.20f * tocLift
        val halfW = base.width * 0.5f * swellScale
        val halfH = base.height * 0.5f * swellScale
        val cx = base.center.x + orbDragX.value
        val cy = base.center.y + orbDragY.value
        return Rect(
            left = cx - halfW,
            top = cy - halfH,
            right = cx + halfW,
            bottom = cy + halfH,
        )
    }

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
    ) {
        val pillWidth = minOf(284.dp, (maxWidth - (orbSize + 18.dp)).coerceAtLeast(220.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(actionGap),
            modifier = Modifier
                .height(outerHeight),
        ) {
            // 1. Left standalone 58dp Liquid Glass orb: TOC & Bookmarks morph origin (matches Shelf "+" orb)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(orbSize)
                    .height(outerHeight)
                    .then(
                        if (!LocalPowerSaveMode.current) {
                            Modifier.glassEffectContainer(spacing = 0.dp)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(orbSize)
                        .onGloballyPositioned { coords ->
                            val r = coords.boundsInRoot()
                            tocRestingRect = r
                            onTocOrbBoundsChanged(r)
                        }
                        .offset {
                            IntOffset(
                                x = orbDragX.value.roundToInt(),
                                y = orbDragY.value.roundToInt(),
                            )
                        }
                        .graphicsLayer {
                            alpha = if (hideTocOrbGlass && backdrop != null) 1f else tocDockReveal.coerceIn(0f, 1f)
                            val landScale = tocLandScale.value
                            scaleX = landScale
                            scaleY = landScale
                        }
                        .semantics(mergeDescendants = true) {
                            contentDescription = "目录与书签"
                            role = Role.Button
                            onClick(label = "打开目录与书签") {
                                if (currentDockInteractive) {
                                    currentOnTapToc(tocRestingRect)
                                    true
                                } else {
                                    false
                                }
                            }
                        }
                        .drawBehind {
                            if (!hideTocOrbGlass &&
                                tocDockReveal > 0.004f &&
                                isLight &&
                                !dockPowerSave &&
                                size.width > 1f &&
                                size.height > 1f &&
                                drawContext.canvas.nativeCanvas.isHardwareAccelerated
                            ) {
                                val r = size.height * 0.5f
                                val liftBoost = tocLift.coerceIn(0f, 1f)
                                cachedOrbShadowClipPath.reset()
                                cachedOrbShadowClipPath.addRoundRect(
                                    RoundRect(0f, 0f, size.width, size.height, r, r),
                                )
                                clipPath(cachedOrbShadowClipPath, clipOp = ClipOp.Difference) {
                                    drawIntoCanvas { canvas ->
                                        val ambientAlpha = 0.065f + 0.03f * liftBoost
                                        cachedDockAmbientShadowPaint.color = android.graphics.Color.argb(
                                            (ambientAlpha * 255).toInt().coerceIn(0, 255),
                                            0,
                                            0,
                                            0,
                                        )
                                        val ambientDy = 4.dp.toPx() + 2.dp.toPx() * liftBoost
                                        canvas.nativeCanvas.drawRoundRect(
                                            -1.dp.toPx(),
                                            ambientDy,
                                            size.width + 1.dp.toPx(),
                                            size.height + ambientDy,
                                            r,
                                            r,
                                            cachedDockAmbientShadowPaint,
                                        )
                                        val spotAlpha = 0.045f + 0.02f * liftBoost
                                        cachedDockSpotShadowPaint.color = android.graphics.Color.argb(
                                            (spotAlpha * 255).toInt().coerceIn(0, 255),
                                            0,
                                            0,
                                            0,
                                        )
                                        val spotDy = 1.5.dp.toPx() + 0.5.dp.toPx() * liftBoost
                                        canvas.nativeCanvas.drawRoundRect(
                                            0f,
                                            spotDy,
                                            size.width,
                                            size.height + spotDy,
                                            r,
                                            r,
                                            cachedDockSpotShadowPaint,
                                        )
                                    }
                                }
                            }
                        }
                        .ios27GlassSurface(
                            shape = CircleShape,
                            palette = effectiveGlassPalette,
                            style = style,
                            variant = Ios27GlassVariant.Chrome,
                            backdrop = backdrop,
                            tintOverride = lightDockTintOverride,
                            isInteractive = dockInteractive,
                            state = tocGlassState,
                            interactionSource = tocInteraction,
                            showContrastBorder = false,
                            darkPaperOverride = isPaperDark,
                            isHidden = hideTocOrbGlass,
                            showFingerHighlight = false,
                        )
                        .pointerInput(maxOrbPullPx, orbCommitRadiusPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (!currentTocInteractive) {
                                    return@awaitEachGesture
                                }
                                val press = PressInteraction.Press(down.position)
                                if (!tocInteraction.tryEmit(press)) {
                                    scope.launch { tocInteraction.emit(press) }
                                }
                                tocPointerPos = down.position
                                currentOnTocDraggingChanged(true)
                                var prevLocalX = down.position.x
                                var prevLocalY = down.position.y
                                var prevOffsetX = orbDragX.value
                                var prevOffsetY = orbDragY.value
                                var totalDx = 0f
                                var totalDy = 0f
                                var lifted = false
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: event.changes.firstOrNull()
                                            ?: break
                                        if (!change.pressed) {
                                            lifted = true
                                            change.consume()
                                            break
                                        }
                                        tocPointerPos = change.position
                                        val curOffsetX = orbDragX.value
                                        val curOffsetY = orbDragY.value
                                        totalDx += (change.position.x + curOffsetX) - (prevLocalX + prevOffsetX)
                                        totalDy += (change.position.y + curOffsetY) - (prevLocalY + prevOffsetY)
                                        prevLocalX = change.position.x
                                        prevLocalY = change.position.y
                                        prevOffsetX = curOffsetX
                                        prevOffsetY = curOffsetY
                                        val pullX = if (currentAllowTocRubber) dockRubberBand(totalDx, maxOrbPullPx) else 0f
                                        val pullY = if (currentAllowTocRubber) dockRubberBand(totalDy, maxOrbPullPx) else 0f
                                        scope.launch {
                                            orbDragX.snapTo(pullX)
                                            orbDragY.snapTo(pullY)
                                        }
                                        change.consume()
                                    }
                                } finally {
                                    currentOnTocDraggingChanged(false)
                                    val endInteraction = if (lifted) {
                                        PressInteraction.Release(press)
                                    } else {
                                        PressInteraction.Cancel(press)
                                    }
                                    if (!tocInteraction.tryEmit(endInteraction)) {
                                        scope.launch { tocInteraction.emit(endInteraction) }
                                    }
                                    scope.launch {
                                        orbDragX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                                        )
                                    }
                                    scope.launch {
                                        orbDragY.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                                        )
                                    }
                                }
                                if (lifted && hypot(totalDx, totalDy) <= orbCommitRadiusPx) {
                                    currentOnTapToc(snapshotTocLiveBounds())
                                }
                            }
                        },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = "目录与书签",
                        tint = tocIconColor,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                alpha = if (hideTocOrbGlass) 0f else 1f
                                scaleX = tocIconScale
                                scaleY = tocIconScale
                            },
                    )
                }
            }

            // 2. Right Main-Dock-matched 62dp Liquid Glass capsule inside 90dp unclipped overflow container
            //    (own isolated glass container: pressing the TOC orb never fuses a bridge seam to this capsule)
            Box(
                modifier = Modifier
                    .width(pillWidth)
                    .height(outerHeight)
                    .then(
                        if (!LocalPowerSaveMode.current) {
                            Modifier.glassEffectContainer(spacing = 0.dp)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(pillWidth)
                        .height(barHeight)
                        .drawBehind {
                            if (isLight &&
                                !dockPowerSave &&
                                size.width > 1f &&
                                size.height > 1f &&
                                drawContext.canvas.nativeCanvas.isHardwareAccelerated
                            ) {
                                val r = size.height * 0.5f
                                cachedPillShadowClipPath.reset()
                                cachedPillShadowClipPath.addRoundRect(
                                    RoundRect(0f, 0f, size.width, size.height, r, r),
                                )
                                clipPath(cachedPillShadowClipPath, clipOp = ClipOp.Difference) {
                                    drawIntoCanvas { canvas ->
                                        cachedDockAmbientShadowPaint.color = android.graphics.Color.argb(
                                            (0.065f * 255).toInt(),
                                            0,
                                            0,
                                            0,
                                        )
                                        val ambientDy = 4.dp.toPx()
                                        canvas.nativeCanvas.drawRoundRect(
                                            -1.dp.toPx(),
                                            ambientDy,
                                            size.width + 1.dp.toPx(),
                                            size.height + ambientDy,
                                            r,
                                            r,
                                            cachedDockAmbientShadowPaint,
                                        )
                                        cachedDockSpotShadowPaint.color = android.graphics.Color.argb(
                                            (0.045f * 255).toInt(),
                                            0,
                                            0,
                                            0,
                                        )
                                        val spotDy = 1.5.dp.toPx()
                                        canvas.nativeCanvas.drawRoundRect(
                                            0f,
                                            spotDy,
                                            size.width,
                                            size.height + spotDy,
                                            r,
                                            r,
                                            cachedDockSpotShadowPaint,
                                        )
                                    }
                                }
                            }
                        }
                        .ios27GlassSurface(
                            shape = pillShape,
                            palette = effectiveGlassPalette,
                            style = style,
                            variant = Ios27GlassVariant.Chrome,
                            backdrop = backdrop,
                            tintOverride = lightDockTintOverride,
                            isInteractive = false,
                            showContrastBorder = false,
                            darkPaperOverride = isPaperDark,
                            showFingerHighlight = false,
                        )
                        .padding(4.dp),
                ) {
                    // Reserve exact 72dp Aa droplet pill + 4dp spacing on the left
                    Spacer(modifier = Modifier.width(76.dp))

                    ReaderThickCapsuleProgressBar(
                        chapterTitle = chapterTitle,
                        chapterTitles = chapterTitles,
                        currentChapterIndex = currentChapterIndex,
                        percent = percent,
                        progress = progress,
                        activeTint = activeTint,
                        secondaryTint = effectiveGlassPalette.primary,
                        inkColor = chapterTitleInk,
                        isLight = isLight,
                        enabled = currentDockInteractive,
                        onJumpToChapter = onJumpToChapter,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }

                // Leftmost slot: Main-Dock "在读" unclipped liquid droplet lens for Aa Typography & Display
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 4.dp)
                        .width(72.dp)
                        .height(barHeight - 8.dp)
                        .onGloballyPositioned { coords ->
                            val r = coords.boundsInRoot()
                            aaRestingRect = r
                            onAaPillBoundsChanged(r)
                        }
                        .graphicsLayer {
                            val landScale = aaLandScale.value
                            scaleX = landScale
                            scaleY = landScale
                        }
                        .semantics(mergeDescendants = true) {
                            contentDescription = "阅读排版与设置"
                            role = Role.Button
                            onClick(label = "打开阅读排版与设置") {
                                if (currentDockInteractive) {
                                    currentOnTapSettings(aaRestingRect)
                                    true
                                } else {
                                    false
                                }
                            }
                        }
                        .pointerInput(maxAaPullXPx, maxAaPullYPx, aaCommitRadiusPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (!currentAaInteractive) {
                                    return@awaitEachGesture
                                }
                                val press = PressInteraction.Press(down.position)
                                if (!aaInteraction.tryEmit(press)) {
                                    scope.launch { aaInteraction.emit(press) }
                                }
                                aaPointerPos = down.position
                                currentOnAaDraggingChanged(true)
                                var totalDx = 0f
                                var totalDy = 0f
                                var prevX = down.position.x
                                var prevY = down.position.y
                                var lifted = false
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: event.changes.firstOrNull()
                                            ?: break
                                        if (!change.pressed) {
                                            lifted = true
                                            change.consume()
                                            break
                                        }
                                        aaPointerPos = change.position
                                        totalDx += change.position.x - prevX
                                        totalDy += change.position.y - prevY
                                        prevX = change.position.x
                                        prevY = change.position.y
                                        val pullX = if (currentAllowAaRubber) dockRubberBand(totalDx, maxAaPullXPx) else 0f
                                        val pullY = if (currentAllowAaRubber) dockRubberBand(totalDy, maxAaPullYPx) else 0f
                                        scope.launch {
                                            aaDragX.snapTo(pullX)
                                            aaDragY.snapTo(pullY)
                                        }
                                        change.consume()
                                    }
                                } finally {
                                    currentOnAaDraggingChanged(false)
                                    val endInteraction = if (lifted) {
                                        PressInteraction.Release(press)
                                    } else {
                                        PressInteraction.Cancel(press)
                                    }
                                    if (!aaInteraction.tryEmit(endInteraction)) {
                                        scope.launch { aaInteraction.emit(endInteraction) }
                                    }
                                    scope.launch {
                                        aaDragX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                                        )
                                    }
                                    scope.launch {
                                        aaDragY.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                                        )
                                    }
                                }
                                if (lifted && hypot(totalDx, totalDy) <= aaCommitRadiusPx) {
                                    currentOnTapSettings(snapshotAaLiveBounds())
                                }
                            }
                        },
                ) {
                    // Unclipped liquid droplet pill body + radial finger spotlight (cross-fades smoothly on collapse)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val reveal = aaDockReveal.coerceIn(0f, 1f)
                        if (reveal <= 0.005f) return@Canvas
                        val lift = aaLift.coerceIn(0f, 1.15f)
                        val clampedLift = lift.coerceIn(0f, 1f)
                        val padX = 6.dp.toPx() * lift
                        val padY = 7.dp.toPx() * lift
                        val dx = aaDragX.value
                        val dy = aaDragY.value
                        val left = -padX + dx
                        val top = -padY + dy
                        val curW = (size.width + padX * 2f).coerceAtLeast(1f)
                        val curH = (size.height + padY * 2f).coerceAtLeast(1f)
                        val cornerPx = minOf(curW, curH) * 0.5f

                        if (clampedLift > 0.01f) {
                            val blurPx = (9.dp.toPx() * clampedLift).coerceAtLeast(1f)
                            aaShadowPaint.color = Color.Black.copy(
                                alpha = (if (isLight) 0.14f else 0.34f) * clampedLift * reveal,
                            ).toArgb()
                            aaShadowPaint.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                            val yOff = 2.5.dp.toPx() * clampedLift
                            drawIntoCanvas { canvas ->
                                canvas.nativeCanvas.drawRoundRect(
                                    left,
                                    top + yOff,
                                    left + curW,
                                    top + curH + yOff,
                                    cornerPx,
                                    cornerPx,
                                    aaShadowPaint,
                                )
                            }
                        }

                        val dropletPath = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    left = left,
                                    top = top,
                                    right = left + curW,
                                    bottom = top + curH,
                                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                                ),
                            )
                        }
                        val fillColor = lerpColor(aaRestFill, aaLiftedFill, clampedLift)
                        drawPath(
                            path = dropletPath,
                            color = fillColor.copy(alpha = fillColor.alpha * reveal),
                        )

                        if (clampedLift > 0.01f) {
                            val rawSpot = aaPointerPos ?: Offset(size.width * 0.5f, size.height * 0.5f)
                            val spotCenter = Offset(
                                x = rawSpot.x.coerceIn(left, left + curW),
                                y = rawSpot.y.coerceIn(top, top + curH),
                            )
                            val spotRadius = max(curW, curH) * 0.92f
                            val spotLift = clampedLift * reveal
                            clipPath(dropletPath) {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.White.copy(alpha = (if (isLight) 0.45f else 0.22f) * spotLift),
                                        0.48f to Color.Transparent,
                                        1f to Color.White.copy(alpha = (if (isLight) 0.18f else 0.10f) * spotLift),
                                    ),
                                    topLeft = Offset(left, top),
                                    size = Size(curW, curH),
                                )
                                drawRect(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = (if (isLight) 0.68f else 0.42f) * spotLift),
                                            activeTint.copy(alpha = 0.18f * spotLift),
                                            Color.Transparent,
                                        ),
                                        center = spotCenter,
                                        radius = spotRadius,
                                    ),
                                    topLeft = Offset(left, top),
                                    size = Size(curW, curH),
                                )
                            }
                            // Finger-proximal specular gleam only (zero full-perimeter stroke border)
                            drawPath(
                                path = dropletPath,
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.85f * spotLift),
                                        Color.White.copy(alpha = 0.25f * spotLift),
                                        Color.Transparent,
                                    ),
                                    center = spotCenter,
                                    radius = spotRadius * 0.72f,
                                ),
                                style = Stroke(width = 1.4.dp.toPx()),
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.graphicsLayer {
                            alpha = aaDockReveal.coerceIn(0f, 1f)
                            translationX = aaDragX.value
                            translationY = aaDragY.value
                            val labelScale = 1f + 0.16f * aaLift
                            scaleX = labelScale
                            scaleY = labelScale
                        },
                    ) {
                        Text(
                            text = "Aa",
                            color = aaLabelColor,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.4).sp,
                            maxLines = 1,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = "字体",
                            color = aaSubLabelColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun Modifier.readerSpringPress(
    interactionSource: MutableInteractionSource,
    shape: Shape,
    haloColor: Color,
    targetScale: Float = 1.07f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) targetScale else 1f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 540f),
        label = "readerPressScale",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(durationMillis = 100),
        label = "readerPressHalo",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            if (haloAlpha > 0.01f) {
                val outline = shape.createOutline(size, layoutDirection, this)
                val outlinePath = Path().apply { addOutline(outline) }
                clipPath(outlinePath) {
                    drawRect(color = haloColor.copy(alpha = haloColor.alpha * haloAlpha))
                }
            }
            drawContent()
        }
}

private val ReaderChapterFlipEasing = CubicBezierEasing(0.22f, 0.68f, 0.30f, 1.0f)

@Composable
private fun ReaderThickCapsuleProgressBar(
    chapterTitle: String,
    chapterTitles: List<String>,
    currentChapterIndex: Int,
    percent: Int,
    progress: Float,
    activeTint: Color,
    secondaryTint: Color,
    inkColor: Color,
    isLight: Boolean,
    enabled: Boolean = true,
    onJumpToChapter: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalChapters = chapterTitles.size.coerceAtLeast(1)
    val safeExternalChapter = currentChapterIndex.coerceIn(0, totalChapters - 1)
    val barShape = RoundedCornerShape(27.dp)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    var isPressed by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var scrubPointerPos by remember { mutableStateOf<Offset?>(null) }

    // 与书架页一致的可打断单章切换状态机（一次仅切换 ±1 章，飞行途中按下立刻无缝接管）
    var settledChapterIndex by remember { mutableIntStateOf(safeExternalChapter) }
    var transitioningFromChapter by remember { mutableStateOf<Int?>(null) }
    var transitionDirection by remember { mutableIntStateOf(0) } // +1 下一章，-1 上一章
    var transitionStartOffsetPx by remember { mutableFloatStateOf(0f) }
    var transitionInStartOffsetPx by remember { mutableFloatStateOf(0f) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var activeFlipJob by remember { mutableStateOf<Job?>(null) }
    var reboundJob by remember { mutableStateOf<Job?>(null) }
    var activeFlipToken by remember { mutableIntStateOf(0) }
    val flipProgress = remember { Animatable(1f) }

    // 当外部页码/目录跳转更新章节时同步（不打断正在进行的手势或连续切章动画）
    LaunchedEffect(safeExternalChapter) {
        if (!isDragging && activeFlipJob == null && reboundJob == null) {
            settledChapterIndex = safeExternalChapter
        }
    }

    val latestWidthPx by rememberUpdatedState(trackWidthPx)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestTotalChapters by rememberUpdatedState(totalChapters)
    val latestOnJumpToChapter by rememberUpdatedState(onJumpToChapter)

    fun titleForChapter(index: Int): String {
        val clamped = index.coerceIn(0, totalChapters - 1)
        return chapterTitles.getOrNull(clamped)?.takeIf { it.isNotBlank() }
            ?: if (clamped == safeExternalChapter) chapterTitle else "第 ${clamped + 1} 章"
    }

    val slotGapPx = with(density) { 6.dp.toPx() }
    val latestSlotGapPx by rememberUpdatedState(slotGapPx)

    fun progressForChapter(index: Int): Float {
        val clamped = index.coerceIn(0, totalChapters - 1)
        if (clamped == safeExternalChapter) return progress.coerceIn(0f, 1f)
        if (totalChapters <= 1) return progress.coerceIn(0f, 1f)
        return (clamped.toFloat() / totalChapters.toFloat()).coerceIn(0f, 1f)
    }

    fun percentForChapter(index: Int): Int {
        val clamped = index.coerceIn(0, totalChapters - 1)
        if (clamped == safeExternalChapter) return percent
        if (totalChapters <= 1) return percent
        return ((clamped.toFloat() / totalChapters.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }

    fun evalActiveOffsetPx(): Float {
        val from = transitioningFromChapter
        val dir = transitionDirection
        return if (from != null && dir != 0) {
            val ease = ReaderChapterFlipEasing.transform(flipProgress.value.coerceIn(0f, 1f))
            transitionInStartOffsetPx * (1f - ease)
        } else {
            dragOffsetPx
        }
    }

    fun evalOutOffsetPx(): Float {
        val pitch = (latestWidthPx + latestSlotGapPx).coerceAtLeast(1f)
        val dir = transitionDirection
        if (dir == 0) return 0f
        val ease = ReaderChapterFlipEasing.transform(flipProgress.value.coerceIn(0f, 1f))
        val targetOut = if (dir > 0) -pitch else pitch
        return transitionStartOffsetPx + (targetOut - transitionStartOffsetPx) * ease
    }

    fun triggerChapterStep(
        delta: Int,
        outStartOffsetPx: Float? = null,
        inStartOffsetPx: Float? = null,
    ) {
        if (delta == 0 || latestTotalChapters <= 1) return
        val curActive = settledChapterIndex.coerceIn(0, latestTotalChapters - 1)
        val targetChapter = (curActive + delta).coerceIn(0, latestTotalChapters - 1)
        if (targetChapter == curActive) return

        reboundJob?.cancel()
        reboundJob = null

        val pitch = (latestWidthPx + latestSlotGapPx).coerceAtLeast(1f)
        val wasFlipping = transitioningFromChapter != null && transitionDirection != 0
        val snapActiveX = if (wasFlipping) evalActiveOffsetPx() else dragOffsetPx

        val myToken = ++activeFlipToken
        activeFlipJob?.cancel()
        activeFlipJob = null

        val resolvedOutStart = outStartOffsetPx ?: snapActiveX
        val resolvedInStart = inStartOffsetPx ?: if (delta > 0) {
            pitch + resolvedOutStart
        } else {
            -pitch + resolvedOutStart
        }
        val remaining = abs(resolvedInStart)
        val durationMs = (320f * (remaining / pitch).coerceIn(0.45f, 1f))
            .roundToInt()
            .coerceIn(160, 320)

        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        latestOnJumpToChapter(targetChapter)

        activeFlipJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                flipProgress.snapTo(0f)
                transitioningFromChapter = curActive
                transitionDirection = delta
                transitionStartOffsetPx = resolvedOutStart
                transitionInStartOffsetPx = resolvedInStart
                dragOffsetPx = 0f
                settledChapterIndex = targetChapter
                flipProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = durationMs, easing = LinearEasing),
                )
            } finally {
                if (activeFlipToken == myToken) {
                    activeFlipJob = null
                    transitioningFromChapter = null
                    transitionDirection = 0
                    transitionStartOffsetPx = 0f
                    transitionInStartOffsetPx = 0f
                }
            }
        }
    }

    fun launchRebound(fromPx: Float) {
        reboundJob?.cancel()
        reboundJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                animate(
                    initialValue = fromPx,
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                ) { v, _ ->
                    dragOffsetPx = v
                }
            } finally {
                reboundJob = null
            }
        }
    }

    val targetBarProgress = if (settledChapterIndex == safeExternalChapter) {
        progress.coerceIn(0f, 1f)
    } else if (totalChapters > 1) {
        (settledChapterIndex.toFloat() / totalChapters.toFloat()).coerceIn(0f, 1f)
    } else {
        progress.coerceIn(0f, 1f)
    }
    val smoothProgress by animateFloatAsState(
        targetValue = targetBarProgress,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
        label = "thickProgressSmooth",
    )

    val fillAlphaBoost by animateFloatAsState(
        targetValue = if (isPressed || isDragging) 1f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "thickProgressBoost",
    )
    val fillStartColor = activeTint.copy(
        alpha = (if (isLight) 0.14f else 0.24f) + (if (isLight) 0.08f else 0.10f) * fillAlphaBoost,
    )
    val fillEndColor = lerpColor(activeTint, secondaryTint, 0.35f).copy(
        alpha = (if (isLight) 0.24f else 0.36f) + (if (isLight) 0.10f else 0.12f) * fillAlphaBoost,
    )

    val displayActiveChapter = settledChapterIndex.coerceIn(0, totalChapters - 1)
    val activeTitle = titleForChapter(displayActiveChapter)
    val activePercent = percentForChapter(displayActiveChapter)
    val canStepPrev = displayActiveChapter > 0
    val canStepNext = displayActiveChapter < totalChapters - 1
    val edgeTapWidthPx = with(density) { 38.dp.toPx() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription = "阅读进度，$activeTitle，$activePercent%"
            }
            .clip(barShape)
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled) {
                        return@awaitEachGesture
                    }
                    isPressed = true
                    scrubPointerPos = down.position

                    // 若在切换动画或回弹途中按下，立即无缝接管当前位置（100% 可打断，无回跳）
                    val caughtFromFlight = activeFlipJob != null || reboundJob != null || transitioningFromChapter != null
                    var catchBaseOffsetPx = 0f
                    if (caughtFromFlight) {
                        val liveX = evalActiveOffsetPx()
                        reboundJob?.cancel()
                        reboundJob = null
                        ++activeFlipToken
                        activeFlipJob?.cancel()
                        activeFlipJob = null
                        transitioningFromChapter = null
                        transitionDirection = 0
                        transitionStartOffsetPx = 0f
                        transitionInStartOffsetPx = 0f
                        dragOffsetPx = liveX
                        catchBaseOffsetPx = liveX
                    }

                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                    var dragMode = if (caughtFromFlight) 1 else 0 // 0 = undecided, 1 = horizontal swipe, -1 = vertical cancel
                    if (caughtFromFlight) {
                        isDragging = true
                    }
                    var totalDx = 0f
                    var totalDy = 0f
                    var pointerId = down.id
                    var releasedCleanly = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId }
                                ?: event.changes.firstOrNull()
                                ?: break
                            pointerId = change.id
                            scrubPointerPos = change.position
                            val delta = change.positionChange()
                            if (!change.pressed) {
                                releasedCleanly = !change.isConsumed
                                if (dragMode == 1) {
                                    change.consume()
                                } else if (dragMode == 0 && releasedCleanly && latestTotalChapters > 1) {
                                    // 轻点胶囊左右边缘箭头区也可平滑切换上/下一章（与书架小箭头手感一致）
                                    val w = latestWidthPx.coerceAtLeast(1f)
                                    val tapX = change.position.x
                                    if (tapX <= edgeTapWidthPx && settledChapterIndex > 0) {
                                        change.consume()
                                        triggerChapterStep(delta = -1)
                                    } else if (tapX >= w - edgeTapWidthPx && settledChapterIndex < latestTotalChapters - 1) {
                                        change.consume()
                                        triggerChapterStep(delta = +1)
                                    }
                                }
                                break
                            }
                            if (change.isConsumed) {
                                dragMode = -1
                                break
                            }
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            totalDx += delta.x
                            totalDy += delta.y

                            if (dragMode == 0) {
                                if (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx) * 0.9f) {
                                    dragMode = -1
                                    break
                                } else if (abs(totalDx) > touchSlop * 0.45f && abs(totalDx) >= abs(totalDy)) {
                                    dragMode = 1
                                    isDragging = true
                                    change.consume()
                                }
                            }
                            if (dragMode == 1) {
                                change.consume()
                                val w = latestWidthPx.coerceAtLeast(1f)
                                val raw = catchBaseOffsetPx + totalDx
                                val hasPrev = settledChapterIndex > 0
                                val hasNext = settledChapterIndex < latestTotalChapters - 1
                                dragOffsetPx = when {
                                    raw > 0f && !hasPrev -> {
                                        val maxPull = w * 0.22f
                                        maxPull * tanh(raw / (maxPull * 1.8f))
                                    }
                                    raw < 0f && !hasNext -> {
                                        val maxPull = w * 0.22f
                                        -maxPull * tanh((-raw) / (maxPull * 1.8f))
                                    }
                                    raw > w -> w + (w * 0.14f) * tanh((raw - w) / (w * 0.28f))
                                    raw < -w -> -w - (w * 0.14f) * tanh((-raw - w) / (w * 0.28f))
                                    else -> raw
                                }
                            }
                        }
                    } finally {
                        val wasDragging = dragMode == 1
                        val currentOffset = dragOffsetPx
                        isPressed = false
                        isDragging = false
                        if (wasDragging) {
                            val w = latestWidthPx.coerceAtLeast(1f)
                            val vx = runCatching { velocityTracker.calculateVelocity().x }.getOrDefault(0f)
                            val hasPrev = settledChapterIndex > 0
                            val hasNext = settledChapterIndex < latestTotalChapters - 1
                            val commitThresholdPx = w * 0.24f
                            val commitVelocityPx = 460f
                            val commitDelta = when {
                                !releasedCleanly -> 0
                                hasNext && (currentOffset <= -commitThresholdPx || (vx < -commitVelocityPx && currentOffset < -8f)) -> +1
                                hasPrev && (currentOffset >= commitThresholdPx || (vx > commitVelocityPx && currentOffset > 8f)) -> -1
                                else -> 0
                            }
                            if (commitDelta != 0) {
                                val pitch = (w + latestSlotGapPx).coerceAtLeast(1f)
                                val inStart = if (commitDelta > 0) pitch + currentOffset else -pitch + currentOffset
                                triggerChapterStep(
                                    delta = commitDelta,
                                    outStartOffsetPx = currentOffset,
                                    inStartOffsetPx = inStart,
                                )
                            } else if (abs(currentOffset) > 0.5f) {
                                launchRebound(currentOffset)
                            } else {
                                dragOffsetPx = 0f
                            }
                        }
                    }
                }
            }
            .vitroFingerSpotlight(
                shape = barShape,
                accentColor = activeTint,
                isDarkSurface = !isLight,
                enabled = enabled,
                pointerOverride = scrubPointerPos,
                pressedOverride = isPressed || isDragging,
                externalPointer = true,
                maxRadiusDp = 64.dp,
                intensity = 0.85f,
            ),
    ) {
        val fromChapter = transitioningFromChapter
        val pitch = (trackWidthPx + slotGapPx).coerceAtLeast(1f)
        val isSliding = fromChapter != null || abs(dragOffsetPx) > 0.5f

        // 1. 离场章节卡片（飞行动画阶段）
        if (fromChapter != null && transitionDirection != 0) {
            val outTitle = titleForChapter(fromChapter)
            val outPercent = percentForChapter(fromChapter)
            ReaderChapterSlotCard(
                title = outTitle,
                percent = outPercent,
                chapterProgress = progressForChapter(fromChapter),
                fillStartColor = fillStartColor,
                fillEndColor = fillEndColor,
                inkColor = inkColor,
                activeTint = activeTint,
                isLight = isLight,
                emphasizeBorder = true,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val tx = evalOutOffsetPx()
                        translationX = tx
                        alpha = (1f - (abs(tx) / pitch) * 0.25f).coerceIn(0.60f, 1f)
                    },
            )
        }

        // 2. 当前主章节卡片（自带独立圆角底色与边界描边）
        ReaderChapterSlotCard(
            title = activeTitle,
            percent = activePercent,
            chapterProgress = smoothProgress,
            fillStartColor = fillStartColor,
            fillEndColor = fillEndColor,
            inkColor = inkColor,
            activeTint = activeTint,
            isLight = isLight,
            emphasizeBorder = isSliding,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val tx = evalActiveOffsetPx()
                    translationX = tx
                    alpha = (1f - (abs(tx) / pitch) * 0.25f).coerceIn(0.60f, 1f)
                },
        )

        // 3. 拖拽预览相邻章节卡片（与当前章节卡片保持 6dp 间距，清晰呈现章节边界）
        if (fromChapter == null) {
            if (dragOffsetPx < -0.5f && canStepNext) {
                val nextIndex = displayActiveChapter + 1
                ReaderChapterSlotCard(
                    title = titleForChapter(nextIndex),
                    percent = percentForChapter(nextIndex),
                    chapterProgress = progressForChapter(nextIndex),
                    fillStartColor = fillStartColor,
                    fillEndColor = fillEndColor,
                    inkColor = inkColor,
                    activeTint = activeTint,
                    isLight = isLight,
                    emphasizeBorder = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val tx = pitch + dragOffsetPx
                            translationX = tx
                            alpha = (1f - (abs(tx) / pitch) * 0.25f).coerceIn(0.60f, 1f)
                        },
                )
            } else if (dragOffsetPx > 0.5f && canStepPrev) {
                val prevIndex = displayActiveChapter - 1
                ReaderChapterSlotCard(
                    title = titleForChapter(prevIndex),
                    percent = percentForChapter(prevIndex),
                    chapterProgress = progressForChapter(prevIndex),
                    fillStartColor = fillStartColor,
                    fillEndColor = fillEndColor,
                    inkColor = inkColor,
                    activeTint = activeTint,
                    isLight = isLight,
                    emphasizeBorder = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val tx = -pitch + dragOffsetPx
                            translationX = tx
                            alpha = (1f - (abs(tx) / pitch) * 0.25f).coerceIn(0.60f, 1f)
                        },
                )
            }
        }

        // 4. 左右微弱方向提示箭头（视觉传达可左右滑动切换上/下一章，低对比不抢文字）
        if (totalChapters > 1) {
            if (canStepPrev) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = null,
                    tint = inkColor.copy(alpha = if (isLight) 0.30f else 0.34f),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 7.dp)
                        .size(16.dp),
                )
            }
            if (canStepNext) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = inkColor.copy(alpha = if (isLight) 0.30f else 0.34f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 7.dp)
                        .size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun ReaderChapterSlotCard(
    title: String,
    percent: Int,
    chapterProgress: Float,
    fillStartColor: Color,
    fillEndColor: Color,
    inkColor: Color,
    activeTint: Color,
    isLight: Boolean,
    emphasizeBorder: Boolean,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(24.dp)
    val cardBaseColor = if (isLight) {
        Color.White.copy(alpha = if (emphasizeBorder) 0.46f else 0.30f)
    } else {
        Color.White.copy(alpha = if (emphasizeBorder) 0.095f else 0.055f)
    }
    val cardBorderColor = if (isLight) {
        Color.Black.copy(alpha = if (emphasizeBorder) 0.12f else 0.06f)
    } else {
        Color.White.copy(alpha = if (emphasizeBorder) 0.22f else 0.11f)
    }
    val safeProgress = chapterProgress.coerceIn(0f, 1f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .padding(vertical = 1.dp)
            .clip(cardShape)
            .drawBehind {
                drawRect(color = cardBaseColor)
                val fillW = (size.width * safeProgress).coerceAtLeast(0f)
                if (fillW > 0.5f) {
                    if (safeProgress >= 0.992f) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(fillStartColor, fillEndColor),
                                startX = 0f,
                                endX = size.width.coerceAtLeast(1f),
                            ),
                            topLeft = Offset.Zero,
                            size = size,
                        )
                    } else {
                        val featherPx = minOf(18.dp.toPx(), size.width * 0.14f).coerceAtLeast(1f)
                        val featherEnd = (fillW + featherPx * 0.45f).coerceAtMost(size.width).coerceAtLeast(1f)
                        val solidEnd = (fillW - featherPx * 0.55f).coerceAtLeast(0f)
                        val solidStop = (solidEnd / featherEnd).coerceIn(0f, 0.97f)
                        val midStop = (fillW / featherEnd).coerceIn(solidStop + 0.005f, 0.99f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to fillStartColor,
                                solidStop to fillEndColor,
                                midStop to fillEndColor.copy(alpha = fillEndColor.alpha * 0.34f),
                                1f to Color.Transparent,
                                startX = 0f,
                                endX = featherEnd,
                            ),
                            topLeft = Offset.Zero,
                            size = Size(featherEnd, size.height),
                        )
                    }
                }
            }
            .border(width = if (emphasizeBorder) 0.85.dp else 0.6.dp, color = cardBorderColor, shape = cardShape),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
        ) {
            Text(
                text = title,
                color = inkColor.copy(alpha = if (isLight) 0.96f else 0.95f),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$percent%",
                color = if (percent > 0) activeTint else inkColor.copy(alpha = 0.65f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                style = TextStyle(
                    fontFeatureSettings = "tnum",
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
            )
        }
    }
}
