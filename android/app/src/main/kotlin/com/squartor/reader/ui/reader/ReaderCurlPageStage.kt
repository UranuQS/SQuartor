package com.squartor.reader.ui.reader

import android.graphics.Matrix as AndroidMatrix
import android.text.TextPaint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal data class CurlPoints(
    val a: Offset,
    val f: Offset,
    val g: Offset,
    val e: Offset,
    val h: Offset,
    val c: Offset,
    val j: Offset,
    val b: Offset,
    val k: Offset,
    val d: Offset,
    val i: Offset,
    val eHalf: Offset,
    val hHalf: Offset,
    val m00: Float,
    val m01: Float,
    val m10: Float,
    val m11: Float,
    val tx: Float,
    val ty: Float,
) {
    fun writeReflectionMatrix(outValues: FloatArray) {
        // Compose Matrix is column-major (col * 4 + row)
        outValues[0] = m00
        outValues[1] = m10
        outValues[2] = 0f
        outValues[3] = 0f
        outValues[4] = m01
        outValues[5] = m11
        outValues[6] = 0f
        outValues[7] = 0f
        outValues[8] = 0f
        outValues[9] = 0f
        outValues[10] = 1f
        outValues[11] = 0f
        outValues[12] = tx
        outValues[13] = ty
        outValues[14] = 0f
        outValues[15] = 1f
    }

    fun writeAndroidMatrix(outMatrix: AndroidMatrix) {
        outMatrix.setValues(
            floatArrayOf(
                m00, m01, tx,
                m10, m11, ty,
                0f, 0f, 1f,
            ),
        )
    }
}

internal object CurlPageGeometry {
    private fun intersectLines(p1: Offset, p2: Offset, p3: Offset, p4: Offset): Offset {
        val x1 = p1.x
        val y1 = p1.y
        val x2 = p2.x
        val y2 = p2.y
        val x3 = p3.x
        val y3 = p3.y
        val x4 = p4.x
        val y4 = p4.y
        val den = (x1 - x2) * (y3 - y4) - (y1 - y2) * (x3 - x4)
        if (abs(den) < 1e-4f) {
            return Offset((p1.x + p3.x) * 0.5f, (p1.y + p3.y) * 0.5f)
        }
        val cross12 = x1 * y2 - y1 * x2
        val cross34 = x3 * y4 - y3 * x4
        val px = (cross12 * (x3 - x4) - (x1 - x2) * cross34) / den
        val py = (cross12 * (y3 - y4) - (y1 - y2) * cross34) / den
        return Offset(px, py)
    }

    fun compute(
        width: Float,
        height: Float,
        touchX: Float,
        touchY: Float,
        cornerY: Float,
        spineReleaseFraction: Float = 0f,
    ): CurlPoints? {
        if (width <= 8f || height <= 8f) return null
        val fx = width
        val fy = if (cornerY <= height * 0.5f) 0f else height

        if (touchX >= fx - 1f) return null

        var ax = touchX.coerceAtMost(fx - 1.5f)
        var ay = if (fy == 0f) {
            touchY.coerceIn(1.5f, height * 0.94f)
        } else {
            touchY.coerceIn(height * 0.06f, height - 1.5f)
        }

        val minSpineX = -width * 1.65f * spineReleaseFraction.coerceIn(0f, 1f)

        var gx = (ax + fx) * 0.5f
        var gy = (ay + fy) * 0.5f
        var nx = fx - ax
        var ny = fy - ay
        var d = nx * gx + ny * gy
        var ex = (d - ny * fy) / nx
        var cx = ex - (fx - ex) * 0.5f

        if (cx < minSpineX) {
            val exMin = (fx + 2f * minSpineX) / 3f
            val dx = (fx - ax).coerceAtLeast(1.5f)
            val availableForDy = dx * (ax + fx - 2f * exMin)
            if (availableForDy > 2.25f) {
                // Track fingertip X 1:1 while easing fold tilt toward a steeper roll so cx >= minSpineX
                val maxDy = sqrt(availableForDy).coerceAtLeast(1.5f)
                ay = if (fy == 0f) {
                    (fy + maxDy).coerceIn(1.5f, height * 0.94f)
                } else {
                    (fy - maxDy).coerceIn(height * 0.06f, height - 1.5f)
                }
            } else {
                ax = (2f * exMin - fx + 1.5f).coerceAtMost(fx - 1.5f)
                ay = if (fy == 0f) 1.5f else height - 1.5f
            }
            gx = (ax + fx) * 0.5f
            gy = (ay + fy) * 0.5f
            nx = fx - ax
            ny = fy - ay
            d = nx * gx + ny * gy
            ex = (d - ny * fy) / nx
            cx = ex - (fx - ex) * 0.5f
        }

        val safeNy = if (abs(ny) < 1.5f) (if (ny >= 0f) 1.5f else -1.5f) else ny
        val hy = (d - nx * fx) / safeNy
        val jy = hy - (fy - hy) * 0.5f

        val a = Offset(ax, ay)
        val f = Offset(fx, fy)
        val g = Offset(gx, gy)
        val e = Offset(ex, fy)
        val h = Offset(fx, hy)
        val c = Offset(cx, fy)
        val j = Offset(fx, jy)

        val b = intersectLines(a, e, c, j)
        val k = intersectLines(a, h, c, j)

        val eHalf = Offset((e.x + b.x) * 0.5f, (e.y + b.y) * 0.5f)
        val hHalf = Offset((h.x + k.x) * 0.5f, (h.y + k.y) * 0.5f)

        val dPt = Offset((c.x + 2f * e.x + b.x) * 0.25f, (c.y + 2f * e.y + b.y) * 0.25f)
        val iPt = Offset((j.x + 2f * h.x + k.x) * 0.25f, (j.y + 2f * h.y + k.y) * 0.25f)

        val vecX = ax - fx
        val vecY = ay - fy
        val len = hypot(vecX, vecY).coerceAtLeast(1f)
        val ux = vecX / len
        val uy = vecY / len
        val distDot = gx * ux + gy * uy

        val m00 = 1f - 2f * ux * ux
        val m01 = -2f * ux * uy
        val m10 = m01
        val m11 = 1f - 2f * uy * uy
        val tx = 2f * distDot * ux
        val ty = 2f * distDot * uy

        return CurlPoints(
            a = a,
            f = f,
            g = g,
            e = e,
            h = h,
            c = c,
            j = j,
            b = b,
            k = k,
            d = dPt,
            i = iPt,
            eHalf = eHalf,
            hHalf = hHalf,
            m00 = m00,
            m01 = m01,
            m10 = m10,
            m11 = m11,
            tx = tx,
            ty = ty,
        )
    }

    fun writePaths(
        pts: CurlPoints,
        curlRegionPath: Path,
        backfacePath: Path,
    ) {
        curlRegionPath.rewind()
        curlRegionPath.moveTo(pts.j.x, pts.j.y)
        curlRegionPath.quadraticTo(pts.h.x, pts.h.y, pts.k.x, pts.k.y)
        curlRegionPath.lineTo(pts.a.x, pts.a.y)
        curlRegionPath.lineTo(pts.b.x, pts.b.y)
        curlRegionPath.quadraticTo(pts.e.x, pts.e.y, pts.c.x, pts.c.y)
        curlRegionPath.lineTo(pts.f.x, pts.f.y)
        curlRegionPath.close()

        backfacePath.rewind()
        backfacePath.moveTo(pts.a.x, pts.a.y)
        backfacePath.lineTo(pts.b.x, pts.b.y)
        backfacePath.quadraticTo(pts.eHalf.x, pts.eHalf.y, pts.d.x, pts.d.y)
        backfacePath.lineTo(pts.i.x, pts.i.y)
        backfacePath.quadraticTo(pts.hHalf.x, pts.hHalf.y, pts.k.x, pts.k.y)
        backfacePath.close()
    }
}

@Stable
internal class CurlFooterConfig(
    val clockText: String,
    val isPaperDark: Boolean,
    val chapterCount: Int,
    val bookmarkedPageKeys: Set<Long>,
    val accentColor: Color,
    val horizontalPadding: Dp,
    val bottomPadding: Dp,
    val footerVisible: Boolean,
    val footerAlphaProvider: () -> Float,
    val isMangaPageMode: Boolean = false,
) {
    fun isBookmarked(chapterIndex: Int, pageIndex: Int): Boolean =
        bookmarkKey(chapterIndex, pageIndex) in bookmarkedPageKeys

    companion object {
        fun bookmarkKey(chapterIndex: Int, pageIndex: Int): Long =
            (chapterIndex.toLong() shl 32) or (pageIndex.toLong() and 0xFFFFFFFFL)
    }
}

@Stable
internal class ReaderCurlController(
    private val scope: CoroutineScope,
    private val pagerState: PagerState,
) {
    var viewportWidth by mutableStateOf(0f)
    var viewportHeight by mutableStateOf(0f)
    var totalSlots by mutableIntStateOf(1)
    var isAtBookStart: Boolean = false
    var isAtBookEnd: Boolean = false
    var onNeedChapterJump: ((forward: Boolean) -> Unit)? = null

    var currentSlot by mutableIntStateOf(pagerState.currentPage.coerceAtLeast(0))
        private set
    var isCurling by mutableStateOf(false)
        private set
    var isForwardCurl by mutableStateOf(true)
        private set
    var curlBaseSlot by mutableIntStateOf(0)
        private set
    var activeCornerY by mutableStateOf(0f)
        private set
    var touchX by mutableStateOf(0f)
        private set
    var touchY by mutableStateOf(0f)
        private set
    var spineReleaseFraction by mutableStateOf(0f)
        private set
    var isBoundaryBounce by mutableStateOf(false)
        private set
    var boundaryOverscrollX by mutableStateOf(0f)
        private set

    private var activeAnimJob: Job? = null
    private var animGeneration = 0L
    private var pendingCommitTarget: Int? = null
    private val animProgress = Animatable(0f)
    private var dragOriginFingerX = 0f
    private var dragOriginFingerY = 0f
    private var dragOriginAx = 0f
    private var isHorizontalRollMode = false

    fun snapToSlot(slot: Int) {
        val clamped = slot.coerceIn(0, (totalSlots - 1).coerceAtLeast(0))
        pendingCommitTarget = null
        if (currentSlot != clamped) {
            currentSlot = clamped
        }
        pagerState.requestScrollToPage(clamped, 0f)
    }

    private fun consumeEffectiveCurrentSlot(): Int {
        val pending = pendingCommitTarget
        pendingCommitTarget = null
        val fallback = currentSlot.coerceIn(0, (totalSlots - 1).coerceAtLeast(0))
        if (pending == null || pending !in 0 until totalSlots) {
            return fallback
        }
        currentSlot = pending
        pagerState.requestScrollToPage(pending, 0f)
        return pending
    }

    private fun computeInteractiveSpineRelease(ax: Float, w: Float): Float =
        ((w * 0.35f - ax) / (w * 0.85f).coerceAtLeast(1f)).coerceIn(0f, 1f)

    fun startInteractiveDrag(
        forward: Boolean,
        startOffset: Offset,
        initialTouch: Offset,
    ): Boolean {
        val w = viewportWidth
        val h = viewportHeight
        if (w <= 8f || h <= 8f) return false
        val current = (pendingCommitTarget ?: currentSlot).coerceIn(0, (totalSlots - 1).coerceAtLeast(0))
        if (forward && current >= totalSlots - 1) {
            if (!isAtBookEnd) return false
            animGeneration++
            activeAnimJob?.cancel()
            activeAnimJob = null
            val resolvedCurrent = consumeEffectiveCurrentSlot()
            isBoundaryBounce = true
            boundaryOverscrollX = 0f
            isForwardCurl = true
            curlBaseSlot = resolvedCurrent
            isHorizontalRollMode = startOffset.y in (h * 0.30f)..(h * 0.70f)
            activeCornerY = if (startOffset.y < h * 0.30f) 0f else h
            dragOriginFingerX = initialTouch.x
            dragOriginFingerY = initialTouch.y
            dragOriginAx = w - 2f
            val initialPull = (startOffset.x - initialTouch.x).coerceAtLeast(0f)
            val dampedPull = (w * 0.14f) * tanh((initialPull / (w * 0.38f)).toDouble()).toFloat()
            touchX = (w - 2f - dampedPull).coerceIn(w * 0.80f, w - 2f)
            touchY = mapFingerY(
                rawY = initialTouch.y,
                cornerY = activeCornerY,
                height = h,
                curX = touchX,
                width = w,
                horizontalRoll = isHorizontalRollMode,
                originY = dragOriginFingerY,
            )
            spineReleaseFraction = 0f
            isCurling = true
            return true
        }
        if (!forward && current <= 0) {
            if (!isAtBookStart) return false
            animGeneration++
            activeAnimJob?.cancel()
            activeAnimJob = null
            val resolvedCurrent = consumeEffectiveCurrentSlot()
            isBoundaryBounce = true
            isForwardCurl = false
            curlBaseSlot = resolvedCurrent
            isHorizontalRollMode = true
            activeCornerY = h
            dragOriginFingerX = initialTouch.x
            dragOriginFingerY = initialTouch.y
            val initialPull = (initialTouch.x - startOffset.x).coerceAtLeast(0f)
            boundaryOverscrollX = (w * 0.065f) * tanh((initialPull / (w * 0.35f)).toDouble()).toFloat()
            isCurling = false
            spineReleaseFraction = 0f
            return true
        }
        animGeneration++
        activeAnimJob?.cancel()
        activeAnimJob = null
        val resolvedCurrent = consumeEffectiveCurrentSlot()
        isBoundaryBounce = false
        boundaryOverscrollX = 0f
        isForwardCurl = forward
        curlBaseSlot = resolvedCurrent
        if (forward) {
            when {
                startOffset.y < h * 0.30f -> {
                    activeCornerY = 0f
                    isHorizontalRollMode = false
                }
                startOffset.y > h * 0.70f -> {
                    activeCornerY = h
                    isHorizontalRollMode = false
                }
                else -> {
                    activeCornerY = h
                    isHorizontalRollMode = true
                }
            }
        } else {
            activeCornerY = if (startOffset.y < h * 0.25f) 0f else h
            isHorizontalRollMode = true
        }
        val rawDx = initialTouch.x - startOffset.x
        dragOriginFingerX = initialTouch.x
        dragOriginFingerY = initialTouch.y
        dragOriginAx = if (forward) {
            if (startOffset.x >= w * 0.65f) {
                initialTouch.x.coerceIn(1.5f, w - 2f)
            } else {
                (w + rawDx).coerceIn(1.5f, w - 2f)
            }
        } else {
            (-w * 0.82f + rawDx.coerceAtLeast(0f) * 1.85f).coerceIn(-w * 0.92f, w * 0.55f)
        }
        touchX = dragOriginAx
        touchY = mapFingerY(
            rawY = initialTouch.y,
            cornerY = activeCornerY,
            height = h,
            curX = touchX,
            width = w,
            horizontalRoll = isHorizontalRollMode,
            originY = dragOriginFingerY,
        )
        spineReleaseFraction = computeInteractiveSpineRelease(touchX, w)
        isCurling = true
        return true
    }

    fun updateInteractiveDrag(currentOffset: Offset) {
        val w = viewportWidth
        val h = viewportHeight
        if (w <= 8f || h <= 8f) return
        if (isBoundaryBounce && !isForwardCurl) {
            val pull = (currentOffset.x - dragOriginFingerX).coerceAtLeast(0f)
            boundaryOverscrollX = (w * 0.065f) * tanh((pull / (w * 0.35f)).toDouble()).toFloat()
            return
        }
        if (!isCurling) return
        if (isBoundaryBounce && isForwardCurl) {
            val pull = (dragOriginFingerX - currentOffset.x).coerceAtLeast(0f)
            val dampedPull = (w * 0.14f) * tanh((pull / (w * 0.38f)).toDouble()).toFloat()
            val clampedX = (w - 2f - dampedPull).coerceIn(w * 0.80f, w - 2f)
            touchX = clampedX
            touchY = mapFingerY(
                rawY = currentOffset.y,
                cornerY = activeCornerY,
                height = h,
                curX = clampedX,
                width = w,
                horizontalRoll = isHorizontalRollMode,
                originY = dragOriginFingerY,
            )
            spineReleaseFraction = 0f
            return
        }
        val movedX = currentOffset.x - dragOriginFingerX
        val mappedX = if (isForwardCurl) {
            dragOriginAx + movedX
        } else {
            dragOriginAx + movedX * 1.85f
        }
        val clampedX = if (isForwardCurl) {
            mappedX.coerceIn(-w * 0.45f, w - 2f)
        } else {
            mappedX.coerceIn(-w * 0.92f, w - 1.5f)
        }
        touchX = clampedX
        touchY = mapFingerY(
            rawY = currentOffset.y,
            cornerY = activeCornerY,
            height = h,
            curX = clampedX,
            width = w,
            horizontalRoll = isHorizontalRollMode,
            originY = dragOriginFingerY,
        )
        spineReleaseFraction = computeInteractiveSpineRelease(clampedX, w)
    }

    fun finishInteractiveDrag(velocityX: Float) {
        val w = viewportWidth
        val h = viewportHeight
        if (w <= 8f || h <= 8f) {
            cancelImmediate()
            return
        }
        if (isBoundaryBounce && !isForwardCurl) {
            val myGen = ++animGeneration
            activeAnimJob?.cancel()
            val startOverscroll = boundaryOverscrollX
            activeAnimJob = scope.launch {
                try {
                    animProgress.snapTo(0f)
                    animProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 220,
                            easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
                        ),
                    ) {
                        if (animGeneration != myGen) return@animateTo
                        boundaryOverscrollX = startOverscroll * (1f - value.coerceIn(0f, 1f))
                    }
                } finally {
                    if (animGeneration == myGen) {
                        isBoundaryBounce = false
                        boundaryOverscrollX = 0f
                        activeAnimJob = null
                    }
                }
            }
            return
        }
        if (!isCurling) return
        if (isBoundaryBounce && isForwardCurl) {
            runSettleAnimation(
                forward = true,
                commit = false,
                initialVelocityX = 0f,
                isTapTurn = false,
            )
            return
        }
        val forward = isForwardCurl
        val commit = if (forward) {
            touchX < w * 0.68f || velocityX < -520f
        } else {
            touchX > -w * 0.32f || velocityX > 520f
        }
        runSettleAnimation(
            forward = forward,
            commit = commit,
            initialVelocityX = velocityX,
            isTapTurn = false,
        )
    }

    fun animateTurn(forward: Boolean, tapYRatio: Float = 0.78f) {
        val w = viewportWidth
        val h = viewportHeight
        val current = (pendingCommitTarget ?: currentSlot).coerceIn(0, (totalSlots - 1).coerceAtLeast(0))
        val targetSlot = if (forward) current + 1 else current - 1
        if (targetSlot !in 0 until totalSlots) {
            animGeneration++
            activeAnimJob?.cancel()
            activeAnimJob = null
            consumeEffectiveCurrentSlot()
            isCurling = false
            isBoundaryBounce = false
            boundaryOverscrollX = 0f
            spineReleaseFraction = 0f
            onNeedChapterJump?.invoke(forward)
            return
        }
        if (w <= 8f || h <= 8f) {
            animGeneration++
            activeAnimJob?.cancel()
            activeAnimJob = null
            pendingCommitTarget = null
            isBoundaryBounce = false
            boundaryOverscrollX = 0f
            snapToSlot(targetSlot)
            return
        }
        animGeneration++
        activeAnimJob?.cancel()
        activeAnimJob = null
        val resolvedCurrent = consumeEffectiveCurrentSlot()
        isBoundaryBounce = false
        boundaryOverscrollX = 0f
        isForwardCurl = forward
        curlBaseSlot = resolvedCurrent
        val clampedRatio = tapYRatio.coerceIn(0f, 1f)
        if (forward) {
            when {
                clampedRatio < 0.35f -> {
                    activeCornerY = 0f
                    isHorizontalRollMode = false
                    touchX = w - 2f
                    touchY = 24f
                }
                clampedRatio > 0.65f -> {
                    activeCornerY = h
                    isHorizontalRollMode = false
                    touchX = w - 2f
                    touchY = (h - 24f).coerceAtLeast(24f)
                }
                else -> {
                    activeCornerY = h
                    isHorizontalRollMode = true
                    touchX = w - 2f
                    touchY = (h - (h * 0.028f).coerceAtLeast(42f)).coerceAtLeast(36f)
                }
            }
        } else {
            isHorizontalRollMode = true
            activeCornerY = if (clampedRatio < 0.30f) 0f else h
            touchX = -w * 0.78f
            val dy = (h * 0.032f).coerceAtLeast(42f)
            touchY = if (activeCornerY == 0f) dy else (h - dy).coerceAtLeast(36f)
        }
        spineReleaseFraction = computeInteractiveSpineRelease(touchX, w)
        isCurling = true
        runSettleAnimation(
            forward = forward,
            commit = true,
            initialVelocityX = 0f,
            isTapTurn = true,
        )
    }

    fun cancelImmediate() {
        animGeneration++
        activeAnimJob?.cancel()
        activeAnimJob = null
        pendingCommitTarget = null
        isCurling = false
        isBoundaryBounce = false
        boundaryOverscrollX = 0f
        spineReleaseFraction = 0f
    }

    private fun runSettleAnimation(
        forward: Boolean,
        commit: Boolean,
        initialVelocityX: Float = 0f,
        isTapTurn: Boolean = false,
    ) {
        val myGen = ++animGeneration
        activeAnimJob?.cancel()
        val w = viewportWidth
        val h = viewportHeight
        val cornerY = activeCornerY
        val horizontalRoll = isHorizontalRollMode
        val startX = touchX
        val startY = touchY
        val commitTarget = (if (forward) curlBaseSlot + 1 else curlBaseSlot - 1)
            .takeIf { commit && it in 0 until totalSlots }
        pendingCommitTarget = commitTarget
        val endX = when {
            forward && commit -> -w * 1.08f
            forward && !commit -> w - 1f
            !forward && commit -> w - 1f
            else -> -w * 0.95f
        }
        val targetEdgeY = when {
            horizontalRoll && cornerY == 0f -> (h * 0.035f).coerceAtLeast(42f)
            horizontalRoll -> (h - (h * 0.035f).coerceAtLeast(42f)).coerceAtLeast(36f)
            cornerY == 0f && commit -> h * 0.08f
            cornerY == 0f -> 24f
            commit -> h * 0.92f
            else -> (h - 24f).coerceAtLeast(24f)
        }
        val endY = if (isTapTurn) {
            targetEdgeY
        } else {
            (startY + (targetEdgeY - startY) * 0.55f).coerceIn(24f, (h - 24f).coerceAtLeast(24f))
        }
        val deltaX = endX - startX
        val directionalSpeed = if (deltaX < 0f) {
            (-initialVelocityX).coerceAtLeast(0f)
        } else {
            initialVelocityX.coerceAtLeast(0f)
        }
        val durationMs = if (isTapTurn) {
            480
        } else {
            val remainRatio = (abs(deltaX) / (w * 1.6f).coerceAtLeast(1f)).coerceIn(0.30f, 1.25f)
            val speedReduction = (directionalSpeed / 3600f).coerceIn(0f, 1f) * 0.22f
            (500f * remainRatio * (1f - speedReduction)).roundToInt().coerceIn(320, 580)
        }
        val easing = when {
            isTapTurn -> CubicBezierEasing(0.28f, 0.12f, 0.28f, 1.0f)
            directionalSpeed > 900f -> CubicBezierEasing(0.25f, 0.46f, 0.45f, 0.94f)
            else -> CubicBezierEasing(0.30f, 0.25f, 0.45f, 0.96f)
        }

        activeAnimJob = scope.launch {
            try {
                animProgress.snapTo(0f)
                animProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = durationMs, easing = easing),
                ) {
                    if (animGeneration != myGen) return@animateTo
                    val p = value.coerceIn(0f, 1f)
                    val curX = startX + (endX - startX) * p
                    val arcDip = if (isTapTurn) {
                        val s = sin(p * PI).toFloat()
                        val dir = if (cornerY == 0f) 1f else -1f
                        val amplitude = if (horizontalRoll) h * 0.045f else h * 0.12f
                        dir * amplitude * s
                    } else {
                        0f
                    }
                    touchX = curX
                    touchY = (startY + (endY - startY) * p + arcDip).coerceIn(24f, (h - 24f).coerceAtLeast(24f))
                    spineReleaseFraction = computeInteractiveSpineRelease(curX, w)
                }
                if (animGeneration == myGen && commitTarget != null) {
                    pendingCommitTarget = null
                    currentSlot = commitTarget
                    pagerState.requestScrollToPage(commitTarget, 0f)
                }
            } finally {
                if (animGeneration == myGen) {
                    isCurling = false
                    isBoundaryBounce = false
                    boundaryOverscrollX = 0f
                    spineReleaseFraction = 0f
                    activeAnimJob = null
                    pendingCommitTarget = null
                }
            }
        }
    }

    private fun mapFingerY(
        rawY: Float,
        cornerY: Float,
        height: Float,
        curX: Float,
        width: Float,
        horizontalRoll: Boolean,
        originY: Float,
    ): Float {
        if (horizontalRoll) {
            val pullRatio = ((width - curX) / width.coerceAtLeast(1f)).coerceIn(0f, 1.2f)
            val baseDy = (height * 0.028f + pullRatio * height * 0.025f).coerceAtLeast(42f)
            val drift = if (cornerY == 0f) (rawY - originY) * 0.45f else (originY - rawY) * 0.45f
            val dy = (baseDy + drift).coerceIn(36f, (height * 0.42f).coerceAtLeast(36f))
            return if (cornerY == 0f) dy else (height - dy).coerceAtLeast(36f)
        }
        val progress = ((width - curX) / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val minOffset = (progress * height * 0.05f).coerceAtLeast(24f)
        return if (cornerY == 0f) {
            rawY.coerceIn(minOffset, (height * 0.90f).coerceAtLeast(minOffset))
        } else {
            rawY.coerceIn(height * 0.10f, (height - minOffset).coerceAtLeast(height * 0.10f))
        }
    }
}

@Composable
internal fun rememberReaderCurlController(
    bookId: String,
    pagerState: PagerState,
): ReaderCurlController {
    val scope = rememberCoroutineScope()
    return remember(bookId, pagerState) {
        ReaderCurlController(scope = scope, pagerState = pagerState)
    }
}

@Composable
internal fun ReaderCurlPageStage(
    curlController: ReaderCurlController,
    overlayActive: Boolean,
    isRtl: Boolean = false,
    pagerState: PagerState,
    pagerWindowState: PagerWindowState,
    liveChapterPageLookup: ((Int) -> ComposedPage?)? = null,
    chapterCount: Int,
    style: ReadingStyle,
    readerPaper: ReaderPalette,
    bodyPaint: TextPaint,
    titlePaint: TextPaint,
    footnoteAccentArgb: Int,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    contentWidthPx: Int,
    loadImageBytes: suspend (String) -> ByteArray?,
    onImageDecoded: (String) -> Unit,
    hiddenImageSrc: String?,
    hiddenFootnoteRect: Rect?,
    onImageTapRootX: (Float) -> Unit,
    onImageLongPress: (String, Rect?) -> Unit,
    footerConfig: CurlFooterConfig? = null,
    bookmarkAnimateToken: Int = 0,
    searchHighlight: ReaderSearchHighlightState? = null,
    imagePulse: ReaderImagePulseState? = null,
    highlightAccentColor: Color = footerConfig?.accentColor ?: Color(0xFF4C8BF5),
    pageAnnotations: List<ReaderAnnotation> = emptyList(),
    pageCharacterNotes: List<CharacterNote> = emptyList(),
    activeSelectionRange: IntRange? = null,
    activeSelectionChapterIndex: Int = -1,
    selectionBloomProgress: Float = 1f,
    selectionBloomOrigin: Offset? = null,
    ttsHighlightRange: IntRange? = null,
    ttsHighlightChapterIndex: Int = -1,
    onTapAnnotation: ((ReaderAnnotation, Rect) -> Unit)? = null,
    onTapCharacterNote: ((CharacterNote, Rect) -> Unit)? = null,
    onLongPressText: ((CharHitResult, Offset) -> Unit)? = null,
    onDragSelectionHandle: ((isStartHandle: Boolean, dragOffsetInPage: Offset) -> Unit)? = null,
    onDragSelectionHandleEnd: (() -> Unit)? = null,
) {
    val currentOverlayActive by rememberUpdatedState(overlayActive)
    val currentIsRtl by rememberUpdatedState(isRtl)
    val slots = pagerWindowState.slots
    curlController.totalSlots = slots.size.coerceAtLeast(1)
    curlController.isAtBookStart = slots.firstOrNull()?.let {
        it.chapterIndex <= 0 && it.pageIndexInChapter <= 0
    } ?: true
    curlController.isAtBookEnd = slots.lastOrNull()?.let {
        it.chapterIndex >= chapterCount - 1 && it.pageIndexInChapter >= (it.pageCountInChapter - 1).coerceAtLeast(0)
    } ?: true

    val currentSlotIdx = curlController.currentSlot.coerceIn(0, (slots.size - 1).coerceAtLeast(0))
    val activeFrontSlotIdx: Int
    val activeUnderSlotIdx: Int?
    if (curlController.isCurling) {
        val base = curlController.curlBaseSlot.coerceIn(0, (slots.size - 1).coerceAtLeast(0))
        if (curlController.isForwardCurl) {
            activeFrontSlotIdx = base
            activeUnderSlotIdx = (base + 1).takeIf { it in slots.indices }
        } else {
            activeFrontSlotIdx = (base - 1).coerceAtLeast(0)
            activeUnderSlotIdx = base
        }
    } else {
        activeFrontSlotIdx = currentSlotIdx
        activeUnderSlotIdx = null
    }

    val frontLayer = rememberGraphicsLayer()
    val underLayer = rememberGraphicsLayer()
    val layerCache = remember {
        object {
            var frontSlot = -1
            var underSlot = -1
            var frontSize = IntSize.Zero
            var underSize = IntSize.Zero
            var frontPage: ComposedPage? = null
            var underPage: ComposedPage? = null
            var frontBgValue = 0UL
            var underBgValue = 0UL
            var frontClockText = ""
            var underClockText = ""
            var frontFooterVisible = true
            var underFooterVisible = true
            var frontChapterCount = -1
            var underChapterCount = -1
            var frontBookmarked = false
            var underBookmarked = false
        }
    }
    val stableFrontInteractionsEnabled: () -> Boolean = remember(curlController) {
        { !curlController.isCurling }
    }
    val latestOnTapAnnotation by rememberUpdatedState(onTapAnnotation)
    val latestOnTapCharacterNote by rememberUpdatedState(onTapCharacterNote)
    val latestOnLongPressText by rememberUpdatedState(onLongPressText)
    val latestOnDragSelectionHandle by rememberUpdatedState(onDragSelectionHandle)
    val latestOnDragSelectionHandleEnd by rememberUpdatedState(onDragSelectionHandleEnd)
    val hasTapAnn = onTapAnnotation != null
    val hasTapChar = onTapCharacterNote != null
    val hasLongText = onLongPressText != null
    val hasDragSel = onDragSelectionHandle != null
    val hasDragSelEnd = onDragSelectionHandleEnd != null
    // Stable curl-gated wrappers keep StaticLayoutPageCanvas's PointerInputModifierNode mounted across
    // curls instead of tearing down & re-launching pointer coroutines twice on every page turn.
    val stableFrontTapAnnotation = remember(hasTapAnn, curlController) {
        if (!hasTapAnn) null else { ann: ReaderAnnotation, rect: Rect ->
            if (!curlController.isCurling) latestOnTapAnnotation?.invoke(ann, rect)
        }
    }
    val stableFrontTapCharacterNote = remember(hasTapChar, curlController) {
        if (!hasTapChar) null else { note: CharacterNote, rect: Rect ->
            if (!curlController.isCurling) latestOnTapCharacterNote?.invoke(note, rect)
        }
    }
    val stableFrontLongPressText = remember(hasLongText, curlController) {
        if (!hasLongText) null else { hit: CharHitResult, off: Offset ->
            if (!curlController.isCurling) latestOnLongPressText?.invoke(hit, off)
        }
    }
    val stableFrontDragSelectionHandle = remember(hasDragSel, curlController) {
        if (!hasDragSel) null else { isStart: Boolean, off: Offset ->
            if (!curlController.isCurling) latestOnDragSelectionHandle?.invoke(isStart, off)
        }
    }
    val stableFrontDragSelectionHandleEnd: (() -> Unit)? = remember(hasDragSelEnd, curlController) {
        if (!hasDragSelEnd) null else ({
            if (!curlController.isCurling) latestOnDragSelectionHandleEnd?.invoke()
        })
    }

    LaunchedEffect(curlController.isCurling) {
        if (!curlController.isCurling) {
            layerCache.frontSlot = -1
            layerCache.underSlot = -1
            layerCache.frontPage = null
            layerCache.underPage = null
            // Keep Offscreen FBOs warm across rapid consecutive page curls, releasing VRAM cleanly after 1.5s idle.
            delay(1500L)
            frontLayer.compositingStrategy = LayerCompositingStrategy.Auto
            underLayer.compositingStrategy = LayerCompositingStrategy.Auto
        }
    }
    DisposableEffect(frontLayer, underLayer) {
        onDispose {
            frontLayer.compositingStrategy = LayerCompositingStrategy.Auto
            underLayer.compositingStrategy = LayerCompositingStrategy.Auto
        }
    }

    val isDarkPaper = readerPaper.background.luminance() < 0.5f
    val curlRegionPath = remember { Path() }
    val backfacePath = remember { Path() }
    val reflectionMatrix = remember { Matrix() }
    val backfaceTint = remember(readerPaper.background, isDarkPaper) {
        if (isDarkPaper) {
            lerp(readerPaper.background, Color(0xFF23252C), 0.62f)
        } else {
            lerp(readerPaper.background, Color(0xFFE6E1D6), 0.30f)
        }
    }
    val bookEdgeBackdropColor = remember(readerPaper.background, isDarkPaper) {
        lerp(
            readerPaper.background,
            if (isDarkPaper) Color(0xFF0A0B0D) else Color(0xFFDAD5CB),
            0.65f,
        )
    }
    val underCastShadowBrush = remember(isDarkPaper) {
        if (isDarkPaper) {
            Brush.horizontalGradient(
                0.0f to Color.Black.copy(alpha = 0.55f),
                0.30f to Color.Black.copy(alpha = 0.24f),
                0.70f to Color.Black.copy(alpha = 0.06f),
                1.0f to Color.Transparent,
                startX = 0f,
                endX = 1f,
            )
        } else {
            Brush.horizontalGradient(
                0.0f to Color.Black.copy(alpha = 0.32f),
                0.30f to Color.Black.copy(alpha = 0.14f),
                0.70f to Color.Black.copy(alpha = 0.03f),
                1.0f to Color.Transparent,
                startX = 0f,
                endX = 1f,
            )
        }
    }
    val backfaceRollBrush = remember(isDarkPaper) {
        if (isDarkPaper) {
            Brush.horizontalGradient(
                0.0f to Color.Black.copy(alpha = 0.14f),
                0.38f to Color.Transparent,
                0.72f to Color.White.copy(alpha = 0.035f),
                0.90f to Color.Black.copy(alpha = 0.16f),
                1.0f to Color.Black.copy(alpha = 0.42f),
                startX = 0f,
                endX = 1f,
            )
        } else {
            Brush.horizontalGradient(
                0.0f to Color.Black.copy(alpha = 0.08f),
                0.42f to Color.Transparent,
                0.74f to Color.White.copy(alpha = 0.22f),
                0.90f to Color.Black.copy(alpha = 0.10f),
                1.0f to Color.Black.copy(alpha = 0.28f),
                startX = 0f,
                endX = 1f,
            )
        }
    }
    val foldEdgeShadowBrush = remember(isDarkPaper) {
        Brush.horizontalGradient(
            0.0f to Color.Transparent,
            1.0f to Color.Black.copy(alpha = if (isDarkPaper) 0.16f else 0.12f),
            startX = 0f,
            endX = 1f,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                curlController.viewportWidth = sz.width.toFloat()
                curlController.viewportHeight = sz.height.toFloat()
            }
            .drawBehind {
                val overscroll = curlController.boundaryOverscrollX
                if (!curlController.isCurling && overscroll > 0.5f) {
                    if (isRtl) {
                        val edgeLeft = (size.width - overscroll - 4f).coerceAtLeast(0f)
                        drawRect(
                            color = bookEdgeBackdropColor,
                            topLeft = Offset(edgeLeft, 0f),
                            size = Size(overscroll + 4f, size.height),
                        )
                    } else {
                        drawRect(
                            color = bookEdgeBackdropColor,
                            topLeft = Offset.Zero,
                            size = Size(overscroll + 4f, size.height),
                        )
                        drawRect(
                            brush = foldEdgeShadowBrush,
                            topLeft = Offset((overscroll - 14.dp.toPx()).coerceAtLeast(0f), 0f),
                            size = Size(14.dp.toPx().coerceAtMost(overscroll), size.height),
                        )
                    }
                }
            }
            .pointerInput(curlController) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (currentOverlayActive) return@awaitEachGesture
                    val startPos = down.position
                    val rtlOnDown = currentIsRtl
                    fun mapPoint(p: Offset): Offset =
                        if (rtlOnDown) Offset(size.width.toFloat() - p.x, p.y) else p
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, startPos)
                    var dragging = false
                    var boundaryDragging = false
                    var boundaryForward = true
                    var lastDx = 0f
                    var pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                        if (change == null) {
                            if (dragging) curlController.finishInteractiveDrag(0f)
                            break
                        }
                        if (!dragging && !boundaryDragging && change.isConsumed) break
                        pointerId = change.id
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        lastDx = dx
                        if (!change.pressed) {
                            if (dragging) {
                                change.consume()
                                val rawVel = tracker.calculateVelocity().x
                                curlController.finishInteractiveDrag(if (rtlOnDown) -rawVel else rawVel)
                            } else if (boundaryDragging) {
                                change.consume()
                                if (abs(lastDx) > size.width * 0.16f) {
                                    curlController.onNeedChapterJump?.invoke(boundaryForward)
                                }
                            }
                            break
                        }
                        if (!dragging && !boundaryDragging) {
                            val dist = hypot(dx, dy)
                            if (dist > touchSlop * 0.75f) {
                                if (abs(dx) >= abs(dy) * 0.35f) {
                                    val forward = if (abs(dx) >= 4f) {
                                        if (rtlOnDown) dx > 0f else dx < 0f
                                    } else {
                                        if (rtlOnDown) startPos.x < size.width * 0.5f else startPos.x >= size.width * 0.5f
                                    }
                                    val started = curlController.startInteractiveDrag(
                                        forward = forward,
                                        startOffset = mapPoint(startPos),
                                        initialTouch = mapPoint(change.position),
                                    )
                                    if (started) {
                                        dragging = true
                                        change.consume()
                                    } else {
                                        boundaryDragging = true
                                        boundaryForward = forward
                                        change.consume()
                                    }
                                } else if (abs(dy) > touchSlop * 1.8f && abs(dy) > abs(dx) * 3f) {
                                    break
                                }
                            }
                        } else if (dragging) {
                            change.consume()
                            curlController.updateInteractiveDrag(mapPoint(change.position))
                        } else {
                            change.consume()
                        }
                    }
                }
            },
    ) {
        val currentClockText = footerConfig?.clockText ?: ""
        val currentFooterVisible = footerConfig?.footerVisible ?: false
        val currentChapterTotal = footerConfig?.chapterCount ?: chapterCount

        // 1. Under / Next page slot (records into underLayer only while curling)
        val underSlot = activeUnderSlotIdx?.let { slots.getOrNull(it) }
        if (underSlot != null && curlController.isCurling) {
            val resolvedUnderPage = underSlot.page ?: if (pagerWindowState.isDirectChapterStream) {
                liveChapterPageLookup?.invoke(underSlot.chapterIndex)
            } else {
                null
            }
            val underBookmarked = footerConfig?.isBookmarked(underSlot.chapterIndex, underSlot.pageIndexInChapter) ?: false
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(0f)
                    .drawWithContent {
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (wPx > 0 && hPx > 0) {
                            val sz = IntSize(wPx, hPx)
                            val bgVal = readerPaper.background.value
                            if (
                                layerCache.underSlot != activeUnderSlotIdx ||
                                layerCache.underSize != sz ||
                                layerCache.underPage !== resolvedUnderPage ||
                                layerCache.underBgValue != bgVal ||
                                layerCache.underClockText != currentClockText ||
                                layerCache.underFooterVisible != currentFooterVisible ||
                                layerCache.underChapterCount != currentChapterTotal ||
                                layerCache.underBookmarked != underBookmarked
                            ) {
                                underLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                underLayer.record(size = sz) {
                                    drawRect(color = readerPaper.background)
                                    this@drawWithContent.drawContent()
                                }
                                layerCache.underSlot = activeUnderSlotIdx
                                layerCache.underSize = sz
                                layerCache.underPage = resolvedUnderPage
                                layerCache.underBgValue = bgVal
                                layerCache.underClockText = currentClockText
                                layerCache.underFooterVisible = currentFooterVisible
                                layerCache.underChapterCount = currentChapterTotal
                                layerCache.underBookmarked = underBookmarked
                            }
                        }
                    },
            ) {
                CurlSlotPageContent(
                    slot = underSlot,
                    pageOverride = resolvedUnderPage,
                    style = style,
                    readerPaper = readerPaper,
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                    footnoteAccentArgb = footnoteAccentArgb,
                    horizontalMarginPx = horizontalMarginPx,
                    topMarginPx = topMarginPx,
                    contentWidthPx = contentWidthPx,
                    loadImageBytes = loadImageBytes,
                    onImageDecoded = onImageDecoded,
                    hiddenImageSrc = hiddenImageSrc,
                    hiddenFootnoteCenter = null,
                    onImageTapRootX = onImageTapRootX,
                    onImageLongPress = onImageLongPress,
                    footerConfig = footerConfig,
                    isPaperDark = isDarkPaper,
                    bookmarkAnimateToken = bookmarkAnimateToken,
                    isActiveSlot = false,
                    searchHighlight = null,
                    imagePulse = null,
                    highlightAccentColor = highlightAccentColor,
                    pageAnnotations = pageAnnotations,
                    pageCharacterNotes = pageCharacterNotes,
                    activeSelectionRange = null,
                    activeSelectionChapterIndex = -1,
                    selectionBloomProgress = 1f,
                    selectionBloomOrigin = null,
                    ttsHighlightRange = ttsHighlightRange,
                    ttsHighlightChapterIndex = ttsHighlightChapterIndex,
                    onTapAnnotation = null,
                    onTapCharacterNote = null,
                    onLongPressText = null,
                    onDragSelectionHandle = null,
                    onDragSelectionHandleEnd = null,
                    cacheTextLayer = false,
                )
            }
        }

        // 2. Front / Active page slot (live interactive when at rest; records into frontLayer during curl)
        val frontSlot = slots.getOrNull(activeFrontSlotIdx)
        if (frontSlot != null) {
            val resolvedFrontPage = frontSlot.page ?: if (pagerWindowState.isDirectChapterStream) {
                liveChapterPageLookup?.invoke(frontSlot.chapterIndex)
            } else {
                null
            }
            val frontBookmarked = footerConfig?.isBookmarked(frontSlot.chapterIndex, frontSlot.pageIndexInChapter) ?: false
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(1f)
                    .graphicsLayer {
                        translationX = if (!curlController.isCurling) {
                            if (isRtl) -curlController.boundaryOverscrollX else curlController.boundaryOverscrollX
                        } else {
                            0f
                        }
                    }
                    .drawWithContent {
                        if (!curlController.isCurling) {
                            layerCache.frontSlot = -1
                            layerCache.underSlot = -1
                            layerCache.frontPage = null
                            layerCache.underPage = null
                            drawRect(color = readerPaper.background)
                            this@drawWithContent.drawContent()
                            return@drawWithContent
                        }
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (wPx > 0 && hPx > 0) {
                            val sz = IntSize(wPx, hPx)
                            val bgVal = readerPaper.background.value
                            if (
                                layerCache.frontSlot != activeFrontSlotIdx ||
                                layerCache.frontSize != sz ||
                                layerCache.frontPage !== resolvedFrontPage ||
                                layerCache.frontBgValue != bgVal ||
                                layerCache.frontClockText != currentClockText ||
                                layerCache.frontFooterVisible != currentFooterVisible ||
                                layerCache.frontChapterCount != currentChapterTotal ||
                                layerCache.frontBookmarked != frontBookmarked
                            ) {
                                frontLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                frontLayer.record(size = sz) {
                                    drawRect(color = readerPaper.background)
                                    this@drawWithContent.drawContent()
                                }
                                layerCache.frontSlot = activeFrontSlotIdx
                                layerCache.frontSize = sz
                                layerCache.frontPage = resolvedFrontPage
                                layerCache.frontBgValue = bgVal
                                layerCache.frontClockText = currentClockText
                                layerCache.frontFooterVisible = currentFooterVisible
                                layerCache.frontChapterCount = currentChapterTotal
                                layerCache.frontBookmarked = frontBookmarked
                            }
                        }
                    },
            ) {
                CurlSlotPageContent(
                    slot = frontSlot,
                    pageOverride = resolvedFrontPage,
                    style = style,
                    readerPaper = readerPaper,
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                    footnoteAccentArgb = footnoteAccentArgb,
                    horizontalMarginPx = horizontalMarginPx,
                    topMarginPx = topMarginPx,
                    contentWidthPx = contentWidthPx,
                    loadImageBytes = loadImageBytes,
                    onImageDecoded = onImageDecoded,
                    hiddenImageSrc = hiddenImageSrc,
                    hiddenFootnoteCenter = if (!curlController.isCurling && activeFrontSlotIdx == currentSlotIdx) {
                        hiddenFootnoteRect?.center
                    } else {
                        null
                    },
                    onImageTapRootX = onImageTapRootX,
                    onImageLongPress = onImageLongPress,
                    footerConfig = footerConfig,
                    isPaperDark = isDarkPaper,
                    bookmarkAnimateToken = bookmarkAnimateToken,
                    isActiveSlot = !curlController.isCurling && activeFrontSlotIdx == currentSlotIdx,
                    searchHighlight = if (!curlController.isCurling) searchHighlight else null,
                    imagePulse = if (!curlController.isCurling) imagePulse else null,
                    highlightAccentColor = highlightAccentColor,
                    pageAnnotations = pageAnnotations,
                    pageCharacterNotes = pageCharacterNotes,
                    activeSelectionRange = if (!curlController.isCurling) activeSelectionRange else null,
                    activeSelectionChapterIndex = activeSelectionChapterIndex,
                    selectionBloomProgress = selectionBloomProgress,
                    selectionBloomOrigin = selectionBloomOrigin,
                    ttsHighlightRange = ttsHighlightRange,
                    ttsHighlightChapterIndex = ttsHighlightChapterIndex,
                    onTapAnnotation = stableFrontTapAnnotation,
                    onTapCharacterNote = stableFrontTapCharacterNote,
                    onLongPressText = stableFrontLongPressText,
                    onDragSelectionHandle = stableFrontDragSelectionHandle,
                    onDragSelectionHandleEnd = stableFrontDragSelectionHandleEnd,
                    interactionsEnabledProvider = stableFrontInteractionsEnabled,
                    cacheTextLayer = true,
                )
            }
        }

        // 3. 2D Bezier Curl Composite Layer
        if (curlController.isCurling) {
            val densityVal = androidx.compose.ui.platform.LocalDensity.current.density
            val rimColor = if (isDarkPaper) Color.White else Color.Black
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(2f)
                    .drawBehind {
                        val pts = CurlPageGeometry.compute(
                            width = size.width,
                            height = size.height,
                            touchX = curlController.touchX,
                            touchY = curlController.touchY,
                            cornerY = curlController.activeCornerY,
                            spineReleaseFraction = curlController.spineReleaseFraction,
                        )
                        if (pts == null) {
                            drawLayer(frontLayer)
                            return@drawBehind
                        }

                        CurlPageGeometry.writePaths(
                            pts = pts,
                            curlRegionPath = curlRegionPath,
                            backfacePath = backfacePath,
                        )

                        // Fold normal direction vector pointing from fold crest toward original corner F
                        val vecFx = pts.f.x - pts.a.x
                        val vecFy = pts.f.y - pts.a.y
                        val distAF = hypot(vecFx, vecFy).coerceAtLeast(1f)
                        val ux = vecFx / distAF
                        val uy = vecFy / distAF
                        val centerX = size.width * 0.5f
                        val centerY = size.height * 0.5f
                        val distCenterToCrease = (pts.d.x - centerX) * ux + (pts.d.y - centerY) * uy
                        val creaseAnchorX = centerX + distCenterToCrease * ux
                        val creaseAnchorY = centerY + distCenterToCrease * uy
                        val backfaceDepth = ((pts.d.x - pts.a.x) * ux + (pts.d.y - pts.a.y) * uy)
                            .coerceAtLeast(16f * densityVal)
                        val foldAngleDeg = Math.toDegrees(
                            atan2(vecFy.toDouble(), vecFx.toDouble()),
                        ).toFloat()
                        val pullStrength = (distAF / (size.width * 0.35f)).coerceIn(0f, 1f)
                        val spanH = hypot(size.width, size.height) * 2.2f

                        val mirrorPivot = Offset(size.width * 0.5f, 0f)
                        fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPageLayerCorrectly(layer: GraphicsLayer) {
                            if (isRtl) {
                                withTransform({
                                    scale(scaleX = -1f, scaleY = 1f, pivot = mirrorPivot)
                                }) {
                                    drawLayer(layer)
                                }
                            } else {
                                drawLayer(layer)
                            }
                        }

                        fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCompositeInternal() {
                            // A. Unrolled Front Page outside curlRegionPath
                            clipPath(curlRegionPath, clipOp = ClipOp.Difference) {
                                drawPageLayerCorrectly(frontLayer)

                                val frontShadowW = (14f * densityVal * pullStrength).coerceAtLeast(3f * densityVal)
                                withTransform({
                                    translate(left = creaseAnchorX, top = creaseAnchorY)
                                    rotate(degrees = foldAngleDeg, pivot = Offset.Zero)
                                    translate(left = -frontShadowW, top = -spanH * 0.5f)
                                    scale(scaleX = frontShadowW, scaleY = spanH, pivot = Offset.Zero)
                                }) {
                                    drawRect(
                                        brush = foldEdgeShadowBrush,
                                        topLeft = Offset.Zero,
                                        size = Size(1f, 1f),
                                        alpha = pullStrength,
                                    )
                                }
                            }

                            // B. Revealed Under / Next Page inside curlRegionPath + directional cast shadow
                            clipPath(curlRegionPath) {
                                if (activeUnderSlotIdx != null) {
                                    drawPageLayerCorrectly(underLayer)
                                } else {
                                    drawRect(color = bookEdgeBackdropColor)
                                }

                                val underShadowW = (36f * densityVal * pullStrength).coerceAtLeast(8f * densityVal)
                                withTransform({
                                    translate(left = creaseAnchorX, top = creaseAnchorY)
                                    rotate(degrees = foldAngleDeg, pivot = Offset.Zero)
                                    translate(left = -2f * densityVal, top = -spanH * 0.5f)
                                    scale(scaleX = underShadowW, scaleY = spanH, pivot = Offset.Zero)
                                }) {
                                    drawRect(
                                        brush = underCastShadowBrush,
                                        topLeft = Offset.Zero,
                                        size = Size(1f, 1f),
                                        alpha = pullStrength,
                                    )
                                }
                            }

                            // C. Curled Backface: matte charcoal/paper base + mirrored page + cylindrical shading
                            clipPath(backfacePath) {
                                drawRect(color = backfaceTint)
                                pts.writeReflectionMatrix(reflectionMatrix.values)
                                withTransform({
                                    transform(reflectionMatrix)
                                }) {
                                    drawPageLayerCorrectly(frontLayer)
                                }
                                drawRect(
                                    color = backfaceTint.copy(alpha = if (isDarkPaper) 0.68f else 0.72f),
                                )

                                withTransform({
                                    translate(left = creaseAnchorX, top = creaseAnchorY)
                                    rotate(degrees = foldAngleDeg, pivot = Offset.Zero)
                                    translate(left = -backfaceDepth, top = -spanH * 0.5f)
                                    scale(scaleX = backfaceDepth, scaleY = spanH, pivot = Offset.Zero)
                                }) {
                                    drawRect(
                                        brush = backfaceRollBrush,
                                        topLeft = Offset.Zero,
                                        size = Size(1f, 1f),
                                        alpha = pullStrength,
                                    )
                                }
                            }

                            // Subtle lifted matte paper edge rim so curled contour reads cleanly on dark/light paper
                            val rimAlpha = 0.09f * pullStrength
                            if (rimAlpha > 0.005f) {
                                val rimStroke = 1f * densityVal
                                drawLine(
                                    color = rimColor.copy(alpha = rimAlpha),
                                    start = pts.b,
                                    end = pts.a,
                                    strokeWidth = rimStroke,
                                )
                                drawLine(
                                    color = rimColor.copy(alpha = rimAlpha),
                                    start = pts.a,
                                    end = pts.k,
                                    strokeWidth = rimStroke,
                                )
                            }
                        }

                        if (isRtl) {
                            withTransform({
                                scale(scaleX = -1f, scaleY = 1f, pivot = mirrorPivot)
                            }) {
                                drawCompositeInternal()
                            }
                        } else {
                            drawCompositeInternal()
                        }
                    },
            )
        }
    }
}

@Composable
private fun CurlSlotPageContent(
    slot: PagerWindowSlot,
    pageOverride: ComposedPage? = null,
    style: ReadingStyle,
    readerPaper: ReaderPalette,
    bodyPaint: TextPaint,
    titlePaint: TextPaint,
    footnoteAccentArgb: Int,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    contentWidthPx: Int,
    loadImageBytes: suspend (String) -> ByteArray?,
    onImageDecoded: (String) -> Unit,
    hiddenImageSrc: String?,
    hiddenFootnoteCenter: Offset?,
    onImageTapRootX: (Float) -> Unit,
    onImageLongPress: (String, Rect?) -> Unit,
    footerConfig: CurlFooterConfig?,
    isPaperDark: Boolean,
    bookmarkAnimateToken: Int,
    isActiveSlot: Boolean,
    searchHighlight: ReaderSearchHighlightState?,
    imagePulse: ReaderImagePulseState?,
    highlightAccentColor: Color,
    pageAnnotations: List<ReaderAnnotation>,
    pageCharacterNotes: List<CharacterNote>,
    activeSelectionRange: IntRange?,
    activeSelectionChapterIndex: Int,
    selectionBloomProgress: Float,
    selectionBloomOrigin: Offset?,
    ttsHighlightRange: IntRange?,
    ttsHighlightChapterIndex: Int,
    onTapAnnotation: ((ReaderAnnotation, Rect) -> Unit)?,
    onTapCharacterNote: ((CharacterNote, Rect) -> Unit)?,
    onLongPressText: ((CharHitResult, Offset) -> Unit)?,
    onDragSelectionHandle: ((isStartHandle: Boolean, dragOffsetInPage: Offset) -> Unit)?,
    onDragSelectionHandleEnd: (() -> Unit)?,
    interactionsEnabledProvider: (() -> Boolean)? = null,
    cacheTextLayer: Boolean = true,
) {
    val page = pageOverride ?: slot.page
    val slotBookmarked = footerConfig?.isBookmarked(slot.chapterIndex, slot.pageIndexInChapter) ?: false
    val ribbonEndPadding = maxOf(style.pageMargin.dp, 20.dp)
    Box(modifier = Modifier.fillMaxSize()) {
        if (page != null) {
            StaticLayoutPageCanvas(
                page = page,
                style = style,
                bodyPaint = bodyPaint,
                titlePaint = titlePaint,
                mutedColor = readerPaper.muted,
                footnoteAccentArgb = footnoteAccentArgb,
                horizontalMarginPx = horizontalMarginPx,
                topMarginPx = topMarginPx,
                contentWidthPx = contentWidthPx,
                loadImageBytes = loadImageBytes,
                onImageDecoded = onImageDecoded,
                hiddenImageSrc = hiddenImageSrc,
                hiddenFootnoteCenter = hiddenFootnoteCenter,
                onImageTapRootX = onImageTapRootX,
                onImageLongPress = onImageLongPress,
                cacheTextLayer = cacheTextLayer,
                searchHighlight = searchHighlight,
                imagePulse = imagePulse,
                highlightAccentColor = highlightAccentColor,
                isPaperDark = isPaperDark,
                pageAnnotations = pageAnnotations,
                pageCharacterNotes = pageCharacterNotes,
                activeSelectionRange = activeSelectionRange,
                activeSelectionChapterIndex = activeSelectionChapterIndex,
                selectionBloomProgress = selectionBloomProgress,
                selectionBloomOrigin = selectionBloomOrigin,
                ttsHighlightRange = ttsHighlightRange,
                ttsHighlightChapterIndex = ttsHighlightChapterIndex,
                onTapAnnotation = onTapAnnotation,
                onTapCharacterNote = onTapCharacterNote,
                onLongPressText = onLongPressText,
                onDragSelectionHandle = onDragSelectionHandle,
                onDragSelectionHandleEnd = onDragSelectionHandleEnd,
                interactionsEnabledProvider = interactionsEnabledProvider,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                CircularProgressIndicator(
                    color = readerPaper.muted.copy(alpha = 0.45f),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        if (!slot.isPlaceholder) {
            PaperRibbonBookmark(
                isBookmarked = slotBookmarked,
                accentColor = footerConfig?.accentColor ?: highlightAccentColor,
                isPaperDark = isPaperDark,
                animateToken = bookmarkAnimateToken,
                isActiveSlot = isActiveSlot,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = ribbonEndPadding),
            )
        }
        if (footerConfig != null && footerConfig.footerVisible) {
            ReaderPaperFooter(
                clockText = footerConfig.clockText,
                isPaperDark = footerConfig.isPaperDark,
                currentPage = slot.pageIndexInChapter + 1,
                pageCount = slot.pageCountInChapter.coerceAtLeast(1),
                currentChapter = slot.chapterIndex + 1,
                chapterCount = footerConfig.chapterCount.coerceAtLeast(1),
                isBookmarked = slotBookmarked,
                readerPaper = readerPaper,
                accentColor = footerConfig.accentColor,
                horizontalPadding = footerConfig.horizontalPadding,
                bottomPadding = footerConfig.bottomPadding,
                topFadePadding = 0.dp,
                scrollFadeBrush = null,
                isMangaPageMode = footerConfig.isMangaPageMode,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = footerConfig.footerAlphaProvider() },
            )
        }
    }
}
