package com.squartor.reader.ui.reader

import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.glassPressable
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Full-dock-width Liquid Glass horizontal alarm-style numeric page wheel (#12).
 * Center digit magnifies inside the frosted focus lens, with subtle horizontal perspective
 * and crisp per-page tick haptics + live chapter page switching.
 */
@Composable
internal fun ReaderChapterPageWheelPanel(
    chapterTitle: String,
    chapterIndex: Int,
    currentPageIndex: Int,
    pageCount: Int,
    palette: AppPalette,
    glass: ReaderGlassColors,
    view: View,
    isInteractive: Boolean,
    onJumpToPage: (Int) -> Unit,
    chapterCount: Int = 1,
    currentChapterIndex: Int = chapterIndex,
    chapterTitles: List<String> = emptyList(),
    onSelectChapter: ((Int) -> Unit)? = null,
    isMangaMode: Boolean = false,
    returnToPositionLabel: String? = null,
    onReturnToPreviousPosition: (() -> Unit)? = null,
) {
    val safePageCount = pageCount.coerceAtLeast(1)
    val safeChapterCount = chapterCount.coerceAtLeast(1)
    // Manga / 1-page-per-chapter books (一页一章漫画) switch the horizontal drum wheel
    // directly to whole-book page/chapter scrubbing (`0 until chapterCount`) so users can flick/scrub
    // rapidly across all pages instead of seeing a stuck `1 / 1` single-page wheel!
    val isWholeBookChapterWheel = safePageCount <= 1 && safeChapterCount > 1 && onSelectChapter != null
    val effectiveItemCount = if (isWholeBookChapterWheel) safeChapterCount else safePageCount
    val maxItemIndex = effectiveItemCount - 1
    val clampedCurrentItem = if (isWholeBookChapterWheel) {
        currentChapterIndex.coerceIn(0, maxItemIndex)
    } else {
        currentPageIndex.coerceIn(0, maxItemIndex)
    }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val latestOnJumpToPage by rememberUpdatedState(onJumpToPage)
    val latestOnSelectChapterTop by rememberUpdatedState(onSelectChapter)
    val latestIsInteractive by rememberUpdatedState(isInteractive)
    val latestMaxItem by rememberUpdatedState(maxItemIndex)
    val latestIsWholeBookWheel by rememberUpdatedState(isWholeBookChapterWheel)

    val wheelKey = if (isWholeBookChapterWheel) -1 else chapterIndex
    val wheelPos = remember(wheelKey) { Animatable(clampedCurrentItem.toFloat()) }
    var isUserControlling by remember(wheelKey) { mutableStateOf(false) }
    var activeSnapJob by remember(wheelKey) { mutableStateOf<Job?>(null) }
    var lastEmittedItem by remember(wheelKey) { mutableIntStateOf(clampedCurrentItem) }
    var pendingLiveJumpJob by remember(wheelKey) { mutableStateOf<Job?>(null) }
    var lastDispatchedJumpMs by remember(wheelKey) { androidx.compose.runtime.mutableLongStateOf(0L) }

    // Keep wheel synced to external page/chapter changes when user is not actively scrubbing or settling
    LaunchedEffect(wheelKey, clampedCurrentItem, effectiveItemCount) {
        if (!isUserControlling && activeSnapJob == null) {
            lastEmittedItem = clampedCurrentItem
            if (abs(wheelPos.value - clampedCurrentItem.toFloat()) > 0.02f) {
                wheelPos.animateTo(
                    targetValue = clampedCurrentItem.toFloat(),
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 380f),
                )
            } else {
                wheelPos.snapTo(clampedCurrentItem.toFloat())
            }
        }
    }

    // Dispatch live page/manga-chapter jumps + crisp iOS drum tick haptics as wheel crosses each integer
    LaunchedEffect(wheelKey, effectiveItemCount, isWholeBookChapterWheel) {
        snapshotFlow {
            wheelPos.value.roundToInt().coerceIn(0, effectiveItemCount - 1)
        }
            .distinctUntilChanged()
            .collect { snappedIdx ->
                if (!isUserControlling && activeSnapJob == null) return@collect
                if (snappedIdx != lastEmittedItem) {
                    lastEmittedItem = snappedIdx
                    if (Build.VERSION.SDK_INT >= 34) {
                        view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    if (latestIsWholeBookWheel) {
                        val nowMs = android.os.SystemClock.uptimeMillis()
                        val minInterval = if (isMangaMode) 55L else 45L
                        val elapsed = nowMs - lastDispatchedJumpMs
                        pendingLiveJumpJob?.cancel()
                        if (elapsed >= minInterval) {
                            lastDispatchedJumpMs = nowMs
                            latestOnSelectChapterTop?.invoke(snappedIdx)
                        } else {
                            pendingLiveJumpJob = scope.launch {
                                kotlinx.coroutines.delay((minInterval - elapsed).coerceAtLeast(16L))
                                lastDispatchedJumpMs = android.os.SystemClock.uptimeMillis()
                                latestOnSelectChapterTop?.invoke(snappedIdx)
                            }
                        }
                    } else {
                        latestOnJumpToPage(snappedIdx)
                    }
                }
            }
    }

    val selectedAccentColor = if (glass.dark) {
        lerpColor(palette.primarySoft, Color.White, 0.24f)
    } else {
        palette.accentText
    }
    val lensBg = if (glass.dark) {
        Color(0xFFF0F2FA).copy(alpha = 0.16f)
    } else {
        Color.White.copy(alpha = 0.78f)
    }
    val lensShape = RoundedCornerShape(14.dp)

    val itemPitchPx = with(density) { (if (effectiveItemCount >= 100) 54.dp else 48.dp).toPx() }
    val lensWidthDp = if (effectiveItemCount >= 100) 62.dp else 52.dp
    val minTextPx = with(density) { 12.5.sp.toPx() }
    val maxTextPx = with(density) { (if (effectiveItemCount >= 100) 21.sp else 23.sp).toPx() }

    val digitPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            textAlign = AndroidPaint.Align.CENTER
            fontFeatureSettings = "tnum"
        }
    }
    val regularTypeface = remember { Typeface.create(Typeface.DEFAULT, Typeface.NORMAL) }
    val boldTypeface = remember { Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }

    val displayItem = wheelPos.value.roundToInt().coerceIn(0, maxItemIndex)
    val headerTitleText = if (isWholeBookChapterWheel) {
        chapterTitles.getOrNull(displayItem)?.takeIf { it.isNotBlank() } ?: "第 ${displayItem + 1} 页"
    } else {
        chapterTitle
    }
    val headerCounterText = " · 第 ${displayItem + 1} / $effectiveItemCount 页"

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(28.dp))
            .padding(top = 7.dp, bottom = 5.dp),
    ) {
        // Top compact chapter + live page counter line
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .padding(horizontal = 20.dp),
        ) {
            Text(
                text = headerTitleText,
                color = glass.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                text = headerCounterText,
                color = selectedAccentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                style = TextStyle(
                    fontFeatureSettings = "tnum",
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
            )
        }

        // Horizontal alarm-style numeric drum wheel
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(wheelKey, effectiveItemCount, itemPitchPx) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!latestIsInteractive) return@awaitEachGesture
                        down.consume()

                        activeSnapJob?.cancel()
                        activeSnapJob = null
                        isUserControlling = true

                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                        var dragFloatPos = wheelPos.value
                        var totalAbsDx = 0f
                        var pointerId = down.id
                        var liftedCleanly = false

                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                pointerId = change.id
                                if (!change.pressed) {
                                    liftedCleanly = true
                                    change.consume()
                                    break
                                }
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                val dx = change.positionChange().x
                                totalAbsDx += abs(dx)
                                if (abs(dx) > 0.01f) {
                                    change.consume()
                                    dragFloatPos -= dx / itemPitchPx
                                    val upper = latestMaxItem.toFloat()
                                    val bounded = when {
                                        dragFloatPos < 0f -> -0.55f * tanh(-dragFloatPos / 0.85f)
                                        dragFloatPos > upper -> upper + 0.55f * tanh((dragFloatPos - upper) / 0.85f)
                                        else -> dragFloatPos
                                    }
                                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        wheelPos.snapTo(bounded)
                                    }
                                }
                            }
                        } finally {
                            val vx = if (liftedCleanly) {
                                runCatching { velocityTracker.calculateVelocity().x }.getOrDefault(0f)
                            } else {
                                0f
                            }
                            val upper = latestMaxItem
                            val targetPage = if (liftedCleanly && totalAbsDx <= touchSlop * 0.7f && size.width > 0) {
                                // Direct tap on an off-center page number jumps cleanly to it
                                val tappedFloat = wheelPos.value + (down.position.x - size.width * 0.5f) / itemPitchPx
                                tappedFloat.roundToInt().coerceIn(0, upper)
                            } else {
                                // Natural inertial projection + integer page snap (faster glide for long manga!)
                                val throwFactor = if (latestIsWholeBookWheel && upper >= 30) 0.24f else 0.17f
                                val projected = wheelPos.value - (vx / itemPitchPx) * throwFactor
                                projected.roundToInt().coerceIn(0, upper)
                            }
                            val myJob = scope.launch {
                                try {
                                    wheelPos.animateTo(
                                        targetValue = targetPage.toFloat(),
                                        animationSpec = spring(
                                            dampingRatio = 0.86f,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    )
                                } finally {
                                    if (latestIsWholeBookWheel) {
                                        pendingLiveJumpJob?.cancel()
                                        pendingLiveJumpJob = null
                                        latestOnSelectChapterTop?.invoke(targetPage)
                                    }
                                    isUserControlling = false
                                    activeSnapJob = null
                                }
                            }
                            activeSnapJob = myJob
                        }
                    }
                },
        ) {
            // Fixed center borderless frosted focus lens
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(lensWidthDp)
                    .height(38.dp)
                    .clip(lensShape)
                    .background(lensBg),
            )

            // Cylindrical horizontal numeric wheel + bottom scale ticks with horizontal edge fade
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithCache {
                        val w = size.width.coerceAtLeast(1f)
                        val fadeW = minOf(38.dp.toPx(), w * 0.14f)
                        val leftStop = (fadeW / w).coerceIn(0f, 0.35f)
                        val rightStop = (1f - leftStop).coerceIn(0.65f, 1f)
                        val edgeFadeBrush = Brush.horizontalGradient(
                            0f to Color.Transparent,
                            leftStop to Color.Black,
                            rightStop to Color.Black,
                            1f to Color.Transparent,
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(
                                brush = edgeFadeBrush,
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    },
            ) {
                val pos = wheelPos.value
                val centerX = size.width * 0.5f
                val digitCenterY = size.height * 0.5f

                val minIdx = (floor(pos).toInt() - 5).coerceAtLeast(0)
                val maxIdx = (ceil(pos).toInt() + 5).coerceAtMost(maxItemIndex)

                for (idx in minIdx..maxIdx) {
                    val dist = idx.toFloat() - pos
                    val absDist = abs(dist)
                    if (absDist > 4.6f) continue

                    // Subtle cylindrical foreshortening as numbers curve away from center
                    val perspective = (1f - 0.048f * absDist.coerceAtMost(4f)).coerceAtLeast(0.75f)
                    val x = centerX + dist * itemPitchPx * perspective
                    if (x < -itemPitchPx || x > size.width + itemPitchPx) continue

                    val rawFocus = (1f - absDist / 1.05f).coerceIn(0f, 1f)
                    val focus = rawFocus * rawFocus * (3f - 2f * rawFocus)

                    val textSizePx = minTextPx + (maxTextPx - minTextPx) * focus
                    val alpha = (1f - (absDist / 4.2f)).coerceIn(0.18f, 1f) * (0.42f + 0.58f * focus)
                    val itemColor = lerpColor(glass.muted, selectedAccentColor, focus).copy(alpha = alpha)

                    digitPaint.textSize = textSizePx
                    digitPaint.typeface = if (focus > 0.38f) boldTypeface else regularTypeface
                    digitPaint.color = itemColor.toArgb()

                    val fm = digitPaint.fontMetrics
                    val baselineY = digitCenterY - (fm.ascent + fm.descent) * 0.5f

                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawText("${idx + 1}", x, baselineY, digitPaint)
                    }
                }
            }
        }

        // Whole-book chapter / manga-page fast-scrub track (1:1 synced with the wheel in whole-manga mode!)
        if (safeChapterCount > 1 && onSelectChapter != null) {
            val clampedChIdx = currentChapterIndex.coerceIn(0, safeChapterCount - 1)
            var isScrubbingChapter by remember { mutableStateOf(false) }
            var scrubChapterIdx by remember(clampedChIdx, safeChapterCount) {
                mutableIntStateOf(clampedChIdx)
            }
            val latestOnSelectChapter by rememberUpdatedState(onSelectChapter)

            AnimatedVisibility(
                visible = isScrubbingChapter,
                enter = fadeIn(tween(110)),
                exit = fadeOut(tween(140)),
            ) {
                val previewTitle = chapterTitles.getOrNull(scrubChapterIdx)?.takeIf { it.isNotBlank() }
                    ?: if (isWholeBookChapterWheel) "第 ${scrubChapterIdx + 1} 页" else "第 ${scrubChapterIdx + 1} 章"
                Box(
                    modifier = Modifier
                        .padding(horizontal = 18.dp, vertical = 2.dp)
                        .clip(CircleShape)
                        .background(selectedAccentColor.copy(alpha = if (glass.dark) 0.20f else 0.12f))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "${scrubChapterIdx + 1}/$safeChapterCount · $previewTitle",
                        color = selectedAccentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        style = TextStyle(
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        modifier = Modifier.horizontalRightEdgeFadeMask(),
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .padding(horizontal = 18.dp)
                    .pointerInput(safeChapterCount, latestIsInteractive, isWholeBookChapterWheel) {
                        val maxIdx = (safeChapterCount - 1).coerceAtLeast(1)
                        fun idxForX(x: Float): Int {
                            val pad = 8.dp.toPx()
                            val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                            val frac = ((x - pad) / usable).coerceIn(0f, 1f)
                            return (frac * maxIdx).roundToInt().coerceIn(0, maxIdx)
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (!latestIsInteractive) return@awaitEachGesture
                            down.consume()
                            isScrubbingChapter = true
                            if (isWholeBookChapterWheel) {
                                activeSnapJob?.cancel()
                                activeSnapJob = null
                                isUserControlling = true
                            }
                            var current = idxForX(down.position.x)
                            if (current != scrubChapterIdx) {
                                scrubChapterIdx = current
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            if (isWholeBookChapterWheel) {
                                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    wheelPos.snapTo(current.toFloat())
                                }
                            }
                            var pointerId = down.id
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == pointerId }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    pointerId = change.id
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    change.consume()
                                    val next = idxForX(change.position.x)
                                    if (next != current) {
                                        current = next
                                        scrubChapterIdx = next
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        if (isWholeBookChapterWheel) {
                                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                                wheelPos.snapTo(next.toFloat())
                                            }
                                        }
                                    }
                                }
                            } finally {
                                isScrubbingChapter = false
                                if (isWholeBookChapterWheel) {
                                    pendingLiveJumpJob?.cancel()
                                    pendingLiveJumpJob = null
                                    isUserControlling = false
                                }
                                if (isWholeBookChapterWheel || current != clampedChIdx) {
                                    latestOnSelectChapter(current)
                                }
                            }
                        }
                    },
            ) {
                val displayChIdx = when {
                    isScrubbingChapter -> scrubChapterIdx
                    isWholeBookChapterWheel -> displayItem
                    else -> clampedChIdx
                }
                val trackColor = if (glass.dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)
                val tickColor = if (glass.dark) Color.White.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.24f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pad = 8.dp.toPx()
                    val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                    val cy = size.height * 0.5f
                    val trackH = 3.dp.toPx()
                    val frac = displayChIdx.toFloat() / (safeChapterCount - 1).coerceAtLeast(1).toFloat()
                    val thumbX = pad + usable * frac

                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(pad, cy - trackH * 0.5f),
                        size = Size(usable, trackH),
                        cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f),
                    )
                    if (thumbX > pad + 1f) {
                        drawRoundRect(
                            color = selectedAccentColor.copy(alpha = 0.72f),
                            topLeft = Offset(pad, cy - trackH * 0.5f),
                            size = Size((thumbX - pad).coerceAtLeast(0f), trackH),
                            cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f),
                        )
                    }

                    // Chapter tick dots along the track
                    val tickCount = minOf(safeChapterCount, 24)
                    val tickRadius = 1.4.dp.toPx()
                    for (t in 0 until tickCount) {
                        val tx = if (tickCount <= 1) pad else pad + usable * (t.toFloat() / (tickCount - 1).toFloat())
                        drawCircle(
                            color = if (tx <= thumbX) selectedAccentColor else tickColor,
                            radius = tickRadius,
                            center = Offset(tx, cy),
                        )
                    }

                    // Active chapter thumb bead
                    drawCircle(
                        color = selectedAccentColor,
                        radius = if (isScrubbingChapter) 6.dp.toPx() else 4.8.dp.toPx(),
                        center = Offset(thumbX, cy),
                    )
                }
            }
        }

        // Session-only inline return pill ("↩ 回到第 X 页") — strictly inside the panel
        if (!returnToPositionLabel.isNullOrBlank() && onReturnToPreviousPosition != null) {
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(selectedAccentColor.copy(alpha = if (glass.dark) 0.18f else 0.11f))
                    .glassPressable(
                        onClick = onReturnToPreviousPosition,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = isInteractive,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = glass.dark,
                    )
                    .padding(horizontal = 11.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = null,
                    tint = selectedAccentColor,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = returnToPositionLabel,
                    color = selectedAccentColor,
                    fontSize = 11.5.sp,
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
}
