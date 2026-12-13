package com.squartor.reader.ui.glass

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Matrix as AndroidMatrix
import android.graphics.Paint as AndroidPaint
import android.graphics.RuntimeShader
import android.graphics.Shader as AndroidShader
import android.os.Build
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.SurfaceMaterialMode
import kotlinx.coroutines.launch
import kotlin.math.sqrt
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassEffect
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

internal class Ios27DockElevationRenderCache {
    var cachedSize: Size = Size.Unspecified
    var cachedLayoutDirection: LayoutDirection? = null
    var cachedDensity: Float = -1f
    var cachedShape: Shape? = null
    var cachedCornerPx: Float = -1f
    var outline: Outline? = null
    val clipPath: Path = Path()
    var androidPath: android.graphics.Path? = null
    val insetRimPath: Path = Path()
    var cachedRimStrokePx: Float = -1f
    var hasUniformInsetPath: Boolean = false
    var cachedRimStroke: Stroke? = null
    var ambientBlurPx: Float = -1f
    var ambientPaint: AndroidPaint? = null
    var spotBlurPx: Float = -1f
    var spotPaint: AndroidPaint? = null
    var innerPillBlurPx: Float = -1f
    var innerPillPaint: AndroidPaint? = null

    fun resolveRimStroke(strokeWidthPx: Float): Stroke {
        val existing = cachedRimStroke
        if (existing != null && cachedRimStrokePx == strokeWidthPx) {
            return existing
        }
        return Stroke(width = strokeWidthPx).also {
            cachedRimStroke = it
        }
    }

    fun updateGeometry(
        shape: Shape,
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
        rimStrokePx: Float,
    ) {
        val resolvedCornerPx = (shape as? CornerBasedShape)?.topStart?.toPx(size, density) ?: -1f
        if (cachedSize == size &&
            cachedLayoutDirection == layoutDirection &&
            cachedDensity == density.density &&
            cachedShape == shape &&
            kotlin.math.abs(cachedCornerPx - resolvedCornerPx) <= 0.25f &&
            cachedRimStrokePx == rimStrokePx
        ) {
            return
        }
        val resolvedOutline = shape.createOutline(size, layoutDirection, density)
        outline = resolvedOutline
        clipPath.rewind()
        clipPath.addOutline(resolvedOutline)
        androidPath = clipPath.asAndroidPath()

        insetRimPath.rewind()
        hasUniformInsetPath = false
        if (resolvedOutline is Outline.Rounded && rimStrokePx > 0f) {
            val rr = resolvedOutline.roundRect
            val half = rimStrokePx * 0.5f
            if (rr.width > rimStrokePx && rr.height > rimStrokePx) {
                insetRimPath.addRoundRect(
                    RoundRect(
                        left = rr.left + half,
                        top = rr.top + half,
                        right = rr.right - half,
                        bottom = rr.bottom - half,
                        topLeftCornerRadius = CornerRadius(
                            (rr.topLeftCornerRadius.x - half).coerceAtLeast(0f),
                            (rr.topLeftCornerRadius.y - half).coerceAtLeast(0f),
                        ),
                        topRightCornerRadius = CornerRadius(
                            (rr.topRightCornerRadius.x - half).coerceAtLeast(0f),
                            (rr.topRightCornerRadius.y - half).coerceAtLeast(0f),
                        ),
                        bottomRightCornerRadius = CornerRadius(
                            (rr.bottomRightCornerRadius.x - half).coerceAtLeast(0f),
                            (rr.bottomRightCornerRadius.y - half).coerceAtLeast(0f),
                        ),
                        bottomLeftCornerRadius = CornerRadius(
                            (rr.bottomLeftCornerRadius.x - half).coerceAtLeast(0f),
                            (rr.bottomLeftCornerRadius.y - half).coerceAtLeast(0f),
                        ),
                    ),
                )
                hasUniformInsetPath = true
            }
        }
        cachedSize = size
        cachedLayoutDirection = layoutDirection
        cachedDensity = density.density
        cachedShape = shape
        cachedCornerPx = resolvedCornerPx
        cachedRimStrokePx = rimStrokePx
    }

    fun ensureAmbientPaint(blurPx: Float): AndroidPaint {
        val existing = ambientPaint
        if (existing != null && ambientBlurPx == blurPx) return existing
        return AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(blurPx.coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
        }.also {
            ambientBlurPx = blurPx
            ambientPaint = it
        }
    }

    fun ensureSpotPaint(blurPx: Float): AndroidPaint {
        val existing = spotPaint
        if (existing != null && spotBlurPx == blurPx) return existing
        return AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(blurPx.coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
        }.also {
            spotBlurPx = blurPx
            spotPaint = it
        }
    }

    fun ensureInnerPillPaint(blurPx: Float): AndroidPaint {
        val existing = innerPillPaint
        if (existing != null && innerPillBlurPx == blurPx) return existing
        return AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(blurPx.coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
        }.also {
            innerPillBlurPx = blurPx
            innerPillPaint = it
        }
    }
}

@Composable
internal fun rememberDockOpticalRimBrush(isDark: Boolean): Brush = remember(isDark) {
    if (isDark) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.24f),
            0.35f to Color.White.copy(alpha = 0.07f),
            1f to Color.White.copy(alpha = 0.03f),
        )
    } else {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.62f),
            0.36f to Color.Black.copy(alpha = 0.045f),
            1f to Color.Black.copy(alpha = 0.075f),
        )
    }
}

private fun DrawScope.drawNativeOutlineShadowPass(
    cache: Ios27DockElevationRenderCache,
    dy: Float,
    spreadX: Float,
    paint: AndroidPaint,
    nativeCanvas: android.graphics.Canvas,
) {
    val resolvedOutline = cache.outline
    if (resolvedOutline is Outline.Rounded) {
        val rr = resolvedOutline.roundRect
        val tlx = rr.topLeftCornerRadius.x
        val sameRadii = tlx == rr.topLeftCornerRadius.y &&
            tlx == rr.topRightCornerRadius.x &&
            tlx == rr.topRightCornerRadius.y &&
            tlx == rr.bottomLeftCornerRadius.x &&
            tlx == rr.bottomLeftCornerRadius.y &&
            tlx == rr.bottomRightCornerRadius.x &&
            tlx == rr.bottomRightCornerRadius.y
        if (sameRadii) {
            nativeCanvas.drawRoundRect(
                rr.left - spreadX,
                rr.top + dy,
                rr.right + spreadX,
                rr.bottom + dy,
                tlx,
                tlx,
                paint,
            )
            return
        }
    }
    val androidPath = cache.androidPath ?: return
    nativeCanvas.save()
    nativeCanvas.translate(0f, dy)
    nativeCanvas.drawPath(androidPath, paint)
    nativeCanvas.restore()
}

internal fun DrawScope.drawIos27DockOuterShadows(
    cache: Ios27DockElevationRenderCache,
    shape: Shape,
    isDark: Boolean,
    shadowScale: Float,
) {
    val scale = shadowScale.coerceIn(0f, 1.5f)
    if (scale <= 0.004f || size.width <= 1f || size.height <= 1f) return
    val nativeCanvas = drawContext.canvas.nativeCanvas
    if (!nativeCanvas.isHardwareAccelerated) return

    val rimStrokePx = 0.65.dp.toPx()
    cache.updateGeometry(shape, size, layoutDirection, this, rimStrokePx)

    val resolvedOutline = cache.outline
    if (resolvedOutline is Outline.Rounded) {
        val rr = resolvedOutline.roundRect
        val tlx = rr.topLeftCornerRadius.x
        val sameRadii = tlx == rr.topLeftCornerRadius.y &&
            tlx == rr.topRightCornerRadius.x &&
            tlx == rr.topRightCornerRadius.y &&
            tlx == rr.bottomLeftCornerRadius.x &&
            tlx == rr.bottomLeftCornerRadius.y &&
            tlx == rr.bottomRightCornerRadius.x &&
            tlx == rr.bottomRightCornerRadius.y
        if (sameRadii) {
            val spreadPx = (if (isDark) 15.dp else 17.dp).toPx() * scale.coerceAtMost(1.25f)
            val prebakedAlpha = (if (isDark) 0.24f else 0.085f) * scale
            PrebakedOuterShadow.draw(
                scope = this,
                left = rr.left,
                top = rr.top,
                width = (rr.right - rr.left).coerceAtLeast(1f),
                height = (rr.bottom - rr.top).coerceAtLeast(1f),
                spreadPx = spreadPx,
                tint = Color.Black,
                alpha = prebakedAlpha,
                cornerRadiusPx = tlx,
            )
            return
        }
    }

    val ambientBlurPx = (if (isDark) 12.dp else 14.dp).toPx()
    val spotBlurPx = (if (isDark) 4.dp else 5.dp).toPx()
    val ambientPaint = cache.ensureAmbientPaint(ambientBlurPx)
    val spotPaint = cache.ensureSpotPaint(spotBlurPx)

    val ambientAlpha = (if (isDark) 0.20f else 0.065f) * scale
    val spotAlpha = (if (isDark) 0.14f else 0.045f) * scale
    ambientPaint.color = android.graphics.Color.argb((ambientAlpha * 255).toInt().coerceIn(0, 255), 0, 0, 0)
    spotPaint.color = android.graphics.Color.argb((spotAlpha * 255).toInt().coerceIn(0, 255), 0, 0, 0)

    val ambientDy = (if (isDark) 3.5.dp else 4.dp).toPx()
    val spotDy = (if (isDark) 1.dp else 1.5.dp).toPx()
    val ambientSpreadX = (if (isDark) 0.5.dp else 1.dp).toPx()

    clipPath(cache.clipPath, clipOp = ClipOp.Difference) {
        drawIntoCanvas { canvas ->
            val hwCanvas = canvas.nativeCanvas
            drawNativeOutlineShadowPass(cache, ambientDy, ambientSpreadX, ambientPaint, hwCanvas)
            drawNativeOutlineShadowPass(cache, spotDy, 0f, spotPaint, hwCanvas)
        }
    }
}

internal fun DrawScope.drawIos27DockOpticalRim(
    cache: Ios27DockElevationRenderCache,
    shape: Shape,
    rimBrush: Brush,
    rimAlpha: Float = 1f,
) {
    val alpha = rimAlpha.coerceIn(0f, 1f)
    if (alpha <= 0.004f || size.width <= 2f || size.height <= 2f) return
    val rimStrokePx = 0.65.dp.toPx()
    val stroke = cache.resolveRimStroke(rimStrokePx)
    cache.updateGeometry(shape, size, layoutDirection, this, rimStrokePx)
    if (cache.hasUniformInsetPath) {
        drawPath(
            path = cache.insetRimPath,
            brush = rimBrush,
            alpha = alpha,
            style = stroke,
        )
    } else {
        val outline = cache.outline ?: return
        clipPath(cache.clipPath) {
            drawOutline(
                outline = outline,
                brush = rimBrush,
                alpha = alpha,
                style = stroke,
            )
        }
    }
}

private fun DrawScope.drawIos27InnerPillRestingShadow(
    cache: Ios27DockElevationRenderCache,
    shape: Shape,
    isDark: Boolean,
    shadowScale: Float,
) {
    val scale = shadowScale.coerceIn(0f, 1.5f)
    if (scale <= 0.004f || size.width <= 1f || size.height <= 1f) return
    val nativeCanvas = drawContext.canvas.nativeCanvas
    if (!nativeCanvas.isHardwareAccelerated) return

    cache.updateGeometry(shape, size, layoutDirection, this, 0f)
    val resolvedOutline = cache.outline
    if (resolvedOutline is Outline.Rounded) {
        val rr = resolvedOutline.roundRect
        PrebakedOuterShadow.draw(
            scope = this,
            left = rr.left,
            top = rr.top + 1.dp.toPx(),
            width = (rr.right - rr.left).coerceAtLeast(1f),
            height = (rr.bottom - rr.top).coerceAtLeast(1f),
            spreadPx = 5.dp.toPx() * scale.coerceAtMost(1.25f),
            tint = Color.Black,
            alpha = (if (isDark) 0.16f else 0.045f) * scale,
            cornerRadiusPx = rr.topLeftCornerRadius.x,
        )
        return
    }
    val paint = cache.ensureInnerPillPaint(3.5.dp.toPx())
    val restAlpha = (if (isDark) 0.18f else 0.055f) * scale
    paint.color = android.graphics.Color.argb((restAlpha * 255).toInt().coerceIn(0, 255), 0, 0, 0)
    val dy = 1.dp.toPx()

    clipPath(cache.clipPath, clipOp = ClipOp.Difference) {
        drawIntoCanvas { canvas ->
            drawNativeOutlineShadowPass(cache, dy, 0f, paint, canvas.nativeCanvas)
        }
    }
}

/**
 * Resolves the milky frosted surface tint shared with `LiquidNavigationDock`
 * (`0xFFECEDF3` clarity-modulated frost in Light Mode, deep specular `ios27ChromeTint` in Dark Mode).
 */
@Composable
fun ios27DockMilkyTintColor(
    palette: AppPalette,
    style: ReadingStyle = LocalReadingStyle.current,
): Color {
    val isDark = LocalGlassDarkTheme.current ?: !palette.isLight
    val blur = style.glassBlurLevel.coerceIn(0f, 1f)
    val ease = 0.25f * blur + 0.75f * blur * blur
    return if (!isDark) {
        Color(0xFFF9FAFC).copy(alpha = (ease * 0.24f).coerceIn(0f, 0.26f))
    } else {
        Color(0xFF1F1E2A).copy(alpha = (0.34f + ease * 0.24f).coerceIn(0.32f, 0.56f))
    }
}

/**
 * Single source of truth for the resting selected pill fill shared by Main Dock,
 * Stats Mini-Dock (`周/月/年/全部`), and Settings Dock preview.
 * Light Mode uses a clean flat theme-tinted pastel capsule (zero 3D white drop shadow);
 * Dark Mode uses a restrained smoked-charcoal tint with a soft theme accent whisper.
 */
fun ios27DockRestingPillColorFor(
    palette: AppPalette,
    blurLevel: Float,
    isDark: Boolean,
    isPhotoWall: Boolean = false,
): Color {
    val blur = blurLevel.coerceIn(0f, 1f)
    return if (!isDark) {
        val lightEase = 0.12f * blur + 0.28f * blur * blur + 0.60f * blur * blur * blur
        val pastel = androidx.compose.ui.graphics.lerp(palette.primarySoft, palette.primary, 0.14f)
        pastel.copy(alpha = (0.30f + lightEase * 0.12f).coerceIn(0.28f, 0.44f))
    } else if (isPhotoWall) {
        val frost = androidx.compose.ui.graphics.lerp(Color(0xFF3E3A4A), palette.primarySoft, 0.30f)
        frost.copy(alpha = (0.48f + blur * 0.12f).coerceIn(0.46f, 0.60f))
    } else {
        val smoked = androidx.compose.ui.graphics.lerp(Color(0xFF3A3546), palette.primarySoft, 0.22f)
        smoked.copy(alpha = (0.44f + blur * 0.12f).coerceIn(0.42f, 0.56f))
    }
}

/**
 * Borderless resting selected pill policy shared by Main Dock, Stats Mini-Dock, and Settings preview:
 * returns [Color.Transparent] so the selected pill remains strictly borderless without an outline ring.
 */
fun ios27DockRestingPillStrokeColorFor(
    palette: AppPalette,
    isDark: Boolean,
    isPhotoWall: Boolean = false,
): Color = Color.Transparent

@Composable
fun ios27DockRestingPillColor(
    palette: AppPalette,
    style: ReadingStyle = LocalReadingStyle.current,
): Color {
    val isDark = LocalGlassDarkTheme.current ?: !palette.isLight
    return ios27DockRestingPillColorFor(
        palette = palette,
        blurLevel = style.glassBlurLevel,
        isDark = isDark,
        isPhotoWall = false,
    )
}

/**
 * Unified Apple liquid-droplet segmented pill control shared by Reader (`字体 | 版式 | 翻页`)
 * and Stats Dashboard quick period selector (`本周 | 上周 | 11/9 | 11/2`, `本月 | 上月 | ...`).
 */
@Composable
fun <T> Ios27LiquidSegmentedPill(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    palette: AppPalette,
    isDarkSurface: Boolean,
    enabled: Boolean = true,
    height: Dp = 36.dp,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val powerSave = LocalPowerSaveMode.current
    val count = options.size.coerceAtLeast(1)
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val trackBg = if (isDarkSurface) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.055f)
    val activePillFill = if (isDarkSurface) Color(0xFFF0F2FA).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.90f)
    val selectedLabelColor = if (isDarkSurface) {
        androidx.compose.ui.graphics.lerp(palette.primarySoft, Color.White, 0.20f)
    } else {
        palette.accentText
    }
    val unselectedLabelColor = if (isDarkSurface) Color(0xFFE6E8F2) else Color(0xFF44424A)

    val stretchAnim = remember { Animatable(0f) }
    var lastSelectedIdx by remember { mutableIntStateOf(selectedIndex) }
    LaunchedEffect(selectedIndex, powerSave) {
        if (selectedIndex != lastSelectedIdx && !powerSave) {
            stretchAnim.snapTo(0.14f)
            stretchAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
            )
        }
        lastSelectedIdx = selectedIndex
    }

    BoxWithConstraints(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .background(trackBg)
            .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.76f, stiffness = 460f),
            label = "ios27SegmentedIndicatorOffset",
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    val s = stretchAnim.value
                    scaleX = 1f + s
                    scaleY = 1f - s * 0.38f
                }
                .clip(CircleShape)
                .background(activePillFill),
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { (option, label) ->
                val isSelected = option == selected
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .glassPressable(
                            onClick = {
                                if (!isSelected) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSelect(option)
                                }
                            },
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = enabled,
                            haptic = null,
                            isDarkSurface = isDarkSurface,
                            contentDescription = label,
                        )
                        .vitroFingerSpotlight(
                            shape = CircleShape,
                            accentColor = palette.accentText,
                            isDarkSurface = isDarkSurface,
                            maxRadiusDp = 50.dp,
                            intensity = 0.85f,
                        ),
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) selectedLabelColor else unselectedLabelColor,
                        fontSize = if (count >= 5) 11.sp else 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Reusable 3D frosted Dock-style card/container surface replicating `LiquidNavigationDock`:
 * milky `0xFFECEDF3` frost + `ClipOp.Difference` two-tier ambient & spot outer shadows +
 * `0.65.dp` top-bright vertical optical rim in Light Mode, and deep specular frost in Dark Mode.
 */
@Composable
fun Modifier.ios27ElevatedDockSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    palette: AppPalette,
    style: ReadingStyle = LocalReadingStyle.current,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    shadowScale: Float = 1f,
    isInteractive: Boolean = false,
    interactionSource: InteractionSource? = null,
    showFingerHighlight: Boolean = isInteractive,
    tintOverride: Color = Color.Unspecified,
): Modifier {
    val isDark = LocalGlassDarkTheme.current ?: !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val effectiveBackdrop = if (powerSave || !surfaceMaterial.usesRealtimeBackdrop) null else backdrop
    val blur = style.glassBlurLevel.coerceIn(0f, 1f)
    val effectiveTint = when {
        !surfaceMaterial.usesRealtimeBackdrop -> if (isDark) {
            Color(0xFF1E2028).copy(alpha = 0.95f)
        } else {
            Color(0xFFFAFBFD).copy(alpha = 0.97f)
        }
        tintOverride.isSpecified -> tintOverride
        effectiveBackdrop != null -> ios27DockMilkyTintColor(palette = palette, style = style)
        isDark -> Color(0xFF262832).copy(alpha = (0.78f + blur * 0.14f).coerceIn(0.76f, 0.92f))
        else -> Color(0xFFECEDF3).copy(alpha = (0.84f + blur * 0.10f).coerceIn(0.84f, 0.95f))
    }
    val glassShape: CornerBasedShape = (shape as? CornerBasedShape)
        ?: if (shape == RectangleShape) RoundedCornerShape(0.dp) else RoundedCornerShape(24.dp)
    val shadowCache = remember { Ios27DockElevationRenderCache() }
    val rimCache = remember { Ios27DockElevationRenderCache() }
    val rimBrush = rememberDockOpticalRimBrush(isDark = isDark)
    val spotlightModifier = if (showFingerHighlight && !powerSave) {
        Modifier.vitroFingerSpotlight(
            shape = shape,
            accentColor = palette.primary,
            isDarkSurface = isDark,
            enabled = true,
        )
    } else {
        Modifier
    }

    val useLiveVitroSingleLayer = effectiveBackdrop != null &&
        surfaceMaterial.usesOpticalRefraction &&
        !powerSave

    return this
        .then(
            if (!useLiveVitroSingleLayer && !powerSave && shadowScale > 0.004f) {
                Modifier.drawBehind {
                    drawIos27DockOuterShadows(
                        cache = shadowCache,
                        shape = shape,
                        isDark = isDark,
                        shadowScale = shadowScale,
                    )
                }
            } else {
                Modifier
            },
        )
        .ios27GlassSurface(
            shape = glassShape,
            palette = palette,
            style = style,
            variant = Ios27GlassVariant.Chrome,
            backdrop = effectiveBackdrop,
            tintOverride = effectiveTint,
            // Live Vitro Liquid Glass renders shadow + specular rim + interactive jelly stretch
            // atomically in ONE single SDF layer (zero external shadow/rim shell to ever detach).
            isInteractive = useLiveVitroSingleLayer && isInteractive,
            interactionSource = interactionSource,
            showContrastBorder = false,
            shadowScale = if (useLiveVitroSingleLayer) shadowScale else 0f,
            showFingerHighlight = false,
        )
        .then(
            if (!useLiveVitroSingleLayer) {
                Modifier.drawBehind {
                    drawIos27DockOpticalRim(
                        cache = rimCache,
                        shape = shape,
                        rimBrush = rimBrush,
                        rimAlpha = 1f,
                    )
                }
            } else {
                Modifier
            },
        )
        .then(spotlightModifier)
}

/**
 * Lifted inner active capsule matching `LiquidNavigationDock`'s selected pill:
 * resting outer `ClipOp.Difference` drop shadow, bright `Color.White` / dark frost fill, and hairline edge.
 */
@Composable
fun Modifier.ios27LiftedInnerPillSurface(
    shape: Shape = CircleShape,
    palette: AppPalette,
    style: ReadingStyle = LocalReadingStyle.current,
    lifted: Boolean = true,
    shadowScale: Float = 1f,
    tintOverride: Color = Color.Unspecified,
): Modifier {
    if (!lifted) return this
    val isDark = LocalGlassDarkTheme.current ?: !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val clampedShadow = shadowScale.coerceIn(0f, 1.5f)
    val fillColor = if (tintOverride.isSpecified) {
        tintOverride
    } else {
        ios27DockRestingPillColor(palette = palette, style = style)
    }
    val shadowCache = remember { Ios27DockElevationRenderCache() }
    return this
        .drawBehind {
            if (!powerSave && clampedShadow > 0.004f) {
                drawIos27InnerPillRestingShadow(
                    cache = shadowCache,
                    shape = shape,
                    isDark = isDark,
                    shadowScale = clampedShadow,
                )
            }
        }
        .clip(shape)
        .background(color = fillColor, shape = shape)
}

/**
 * Android 13+ 液态玻璃 `liquid_glass.frag` 屏幕级双纹理球面折射与中心漫射着色器：
 * - 采样与屏幕坐标 1:1 对齐的 `uSharp` 与 `uHaze`，绝无任何图像拉伸或边缘钳制紫框；
 * - 中心区域（inset > uBevel）：融合统一的 `uTint` 与 `uHaze`，保证 5 大组件背景色调完全统一、文字极高可读性；
 * - 四周曲面倒角（0 < inset <= uBevel）：按球面透镜曲率 `depth = uRefraction * (1 - sqrt(1 - rise^2))`
 *   弯曲采样 `uSharp(screenPt + shift ± part)`，叠加左右曲率暗角 `EndShade`、上下高光带 `Rim Shine`、
 *   对角圆角高光弧 `ShineAround`、触控流光 `uGlow` 与 `0.85px` 亚像素玻璃亮边 `Hairline`。
 */
private const val AGSL_IOS26_SCREEN_REFRACT_SHADER = """
uniform shader uSharp;
uniform shader uHaze;
uniform float uHasBackdrop;
uniform float2 uSize;
uniform float2 uCardOrigin;
uniform float2 uScreenSize;
uniform float2 uSharpDim;
uniform float2 uHazeDim;
uniform float uCornerRadius;
uniform float uBevel;
uniform float uRefraction;
uniform half4 uTint;
uniform float uSaturation;
uniform float uContrast;
uniform float uRimStrength;
uniform float uHairline;
uniform float uEndShade;
uniform float uIsDark;
uniform float2 uGlowCenter;
uniform float uGlowReach;
uniform float uGlowStrength;
uniform float uDispersion;
uniform float uEnableFrost;
uniform float uLightCoverWaterfall;
uniform float uLightCoverSolid;

const float3 kLuma = float3(0.2126, 0.7152, 0.0722);
const float kLine = 1.8;
const float kLineCap = 0.298;
const float kRimTail = 12.0;

float roundedBoxDistance(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + radius;
    float2 m = max(q, 0.0);
    float corner = (m.x <= 0.0 && m.y <= 0.0) ? 0.0 : pow(pow(m.x, 4.0) + pow(m.y, 4.0), 0.25);
    return corner + min(max(q.x, q.y), 0.0) - radius;
}

float2 roundedBoxNormal(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + radius;
    float2 softQ = max(q, float2(0.0));
    float2 q3 = softQ * softQ * softQ;
    float lenQ3 = length(q3);
    float2 n;
    if (lenQ3 > 1e-4) {
        n = q3 / lenQ3;
    } else {
        float diff = q.x - q.y;
        float w = smoothstep(-4.0, 4.0, diff);
        n = normalize(mix(float2(0.0, 1.0), float2(1.0, 0.0), w));
    }
    return n * float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
}

half4 sampleSharpScreen(float2 screenPt) {
    float2 uv = clamp(screenPt / max(uScreenSize, float2(1.0)), float2(0.005), float2(0.995));
    float2 texPt = uv * uSharpDim;
    // 亚像素级 (±0.34 纹素半径) 5x 旋转网格超采样抗锯齿 (5x RGSS MSAA)：
    // 仅平滑亚像素斜边台阶，0 模糊、100% 保留玻璃内书籍封面的锐利细节！
    float2 o1 = float2(0.34, 0.14);
    float2 o2 = float2(-0.14, 0.34);
    half4 c0 = uSharp.eval(texPt) * 0.44;
    half4 c1 = (
        uSharp.eval(texPt + o1) +
        uSharp.eval(texPt - o1) +
        uSharp.eval(texPt + o2) +
        uSharp.eval(texPt - o2)
    ) * 0.14;
    return c0 + c1;
}

half4 sampleHazeScreen(float2 screenPt) {
    float2 uv = clamp(screenPt / max(uScreenSize, float2(1.0)), float2(0.005), float2(0.995));
    float2 texPt = uv * uHazeDim;
    // 低分辨率磨砂纹理放大时用 4 点帐篷采样，消除双线性放大的菱形棱纹，保证磨砂面如奶油般平滑
    float2 d1 = float2(0.5, 0.5);
    float2 d2 = float2(-0.5, 0.5);
    return (
        uHaze.eval(texPt + d1) +
        uHaze.eval(texPt - d1) +
        uHaze.eval(texPt + d2) +
        uHaze.eval(texPt - d2)
    ) * 0.25;
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float halfMinor = min(halfSize.x, halfSize.y);
    float radius = min(uCornerRadius, halfMinor);
    float2 centered = fragCoord - halfSize;
    float dist = roundedBoxDistance(centered, halfSize, radius);
    if (dist > 0.5) {
        return half4(0.0);
    }

    float inset = max(-dist, 0.0);
    float bevel = max(min(uBevel, min(radius * 0.92, halfMinor * 0.5)), 1.0);
    float2 normal = roundedBoxNormal(centered, halfSize, max(radius, bevel * 1.05));
    float rise = 1.0 - clamp(inset / bevel, 0.0, 1.0);

    // 1. 1:1 液态玻璃 球面透镜边缘折射（严格限制在 bevel <= 0.92 * radius 内，彻底消除 45° 对角线跳变与内框断层）
    float depth = min(uRefraction, halfMinor) * (1.0 - sqrt(max(1.0 - rise * rise, 0.0)));
    float2 shift = -normal * depth;

    float3 glass;
    float coverage;
    float screenYRatio = clamp((uCardOrigin.y + fragCoord.y) / max(uScreenSize.y, 1.0), 0.0, 1.0);
    float lowerSolidZone = smoothstep(0.42, 0.53, screenYRatio);
    float waterfallZone = 1.0 - lowerSolidZone;
    float edgeBehindLuma = uIsDark > 0.5 ? 0.12 : mix(0.45, 0.95, lowerSolidZone);

    if (uHasBackdrop > 0.5) {
        float2 refractPt = uCardOrigin + fragCoord + shift;
        half4 base = sampleSharpScreen(refractPt);

        // 仅在瀑布流可见区或触控抬起时施加棱镜色散，避免在底部纯色渐隐区（红圈区域）放大暗部残余色偏造成闪烁
        float effectiveDisp = uDispersion * mix(0.25, 1.0, waterfallZone);
        if (effectiveDisp > 0.05 && inset < bevel * 0.85) {
            float2 part = normal.yx * 0.50 * effectiveDisp
                * (0.60 + 0.40 * abs(normal.y) * max(1.0 - inset / (bevel * 0.65), 0.0))
                * (1.0 - smoothstep(bevel * 0.55, bevel * 0.85, inset));
            half4 redS = sampleSharpScreen(refractPt + part);
            half4 blueS = sampleSharpScreen(refractPt - part);
            base = half4(redS.r, base.g, blueS.b, 1.0);
        }

        // 双通道液态磨砂光学架构 (Dual-Channel Liquid Frosted Glass):
        // 通道 1 (边缘曲面 Bevel): 锐利折射 (uSharp) + 球面透镜偏转 (shift) + 棱镜色散 (dispersion)
        // 通道 2 (内部核心 Core): 柔和高斯磨砂漫射 (uHaze) + 动态底色融合，确保深浅色模式下文字极高对比度
        float bevelLens = rise * rise;
        float3 sharpRgb = float3(base.rgb);
        float3 hazeRgb = float3(sampleHazeScreen(refractPt).rgb);
        float frostFactor = uEnableFrost > 0.5 ? (1.0 - bevelLens) : 0.0;
        float3 mixedRgb = mix(sharpRgb, hazeRgb, frostFactor);
        float luma = dot(mixedRgb, kLuma);

        // 在暗部渐隐区平滑收束饱和度增益，防止刚进入底部渐隐区的暗淡封面被高倍饱和度放大而闪烁
        float lumaActivity = uIsDark > 0.5 ? smoothstep(0.03, 0.18, luma) : 1.0;
        float satBoost = mix(1.0, (uIsDark > 0.5 ? uSaturation : 1.42) + 0.22 * bevelLens, lumaActivity);
        float3 color = clamp(mix(float3(luma), mixedRgb, satBoost), float3(0.0), float3(1.0));
        // 左右曲率暗角仅用于深色模式；浅色模式下它会在卡片左右边缘压出一圈灰黑脏边
        if (uIsDark > 0.5) {
            color *= 1.0 - uEndShade * abs(normal.x) * exp(-inset / 6.0);
        }

        // 浅色模式：磨砂 + 白色柔光底色（瀑布流区 62% / 白底区 74%）；深色模式：磨砂 + 熏黑底色。
        // 磨砂已抹平封面的明暗细节，底色无需再压到 90% 也能保证可读性；曲面倒角处适度减薄，维持玻璃立体感。
        float3 targetTint = float3(uTint.rgb);
        float baseCover;
        float bevelClearFactor;
        if (uIsDark < 0.5) {
            targetTint = float3(0.975, 0.978, 0.988);
            baseCover = mix(uLightCoverWaterfall, uLightCoverSolid, lowerSolidZone);
            // 瀑布流区按「暗背景」处理 ⇒ 外沿用白色亮边而非深色描边；仅白底区使用浅灰微轮廓边
            edgeBehindLuma = mix(0.40, 0.95, lowerSolidZone);
            bevelClearFactor = uEnableFrost > 0.5 ? 0.08 : mix(0.12, 0.22, waterfallZone);
        } else {
            baseCover = mix(0.54, 0.52, lowerSolidZone);
            edgeBehindLuma = 0.12;
            bevelClearFactor = mix(0.24, 0.52, waterfallZone * lumaActivity);
        }

        float cover = baseCover * (1.0 - bevelClearFactor * bevelLens);
        coverage = 1.0;
        glass = color * (1.0 - cover) + targetTint * cover;
    } else {
        glass = float3(uTint.rgb);
        coverage = float(uTint.a);
    }

    // 2. 液态玻璃胶囊 上下边缘镜面高光折射带（仅限 1.6px 窄带，不向卡片内部扩散白光）
    float facing = normal.y * normal.y;
    float rimBand = clamp(1.0 - max(inset - 0.67, 0.0) / 1.6, 0.0, 1.0);
    float shine = min(uRimStrength * facing * rimBand * 0.36, 1.0);
    glass += (float3(coverage) - glass) * shine;

    // 3. iOS 26/27 背景自适应微细玻璃轮廓边
    float line = clamp((1.18 - inset) + 0.5, 0.0, 1.0);
    float brightRimBg = smoothstep(0.64, 0.86, edgeBehindLuma);
    float3 darkBgRim = mix(glass, float3(1.0), clamp(line * uHairline * 0.68, 0.0, 1.0));
    float3 lightBgRim = mix(glass, float3(0.08, 0.09, 0.13), clamp(line * 0.13, 0.0, 1.0));
    glass = mix(darkBgRim, lightBgRim, brightRimBg);

    // 3. 触控流光 (LiquidGlassGlow)
    if (uGlowStrength > 0.001) {
        float2 toGlow = fragCoord - uGlowCenter;
        float reach2 = max(uGlowReach * uGlowReach, 1.0);
        float glow = uGlowStrength * mix(exp(-dot(toGlow, toGlow) / reach2), 1.0, 0.55);
        glass = min(glass + float3(glow), float3(1.0));
    }

    return half4(half3(min(glass, float3(coverage))), half(coverage));
}
"""

/**
 * 1:1 对应液态玻璃胶囊 的基底色（Light: 0x93F4F4F4 = 57.6% alpha, Dark: 48% alpha）：
 * 配合 shader 内部的 5 点自适应对比度（clash）与 2.1x 饱和度漫射，既通透折射又保证文字清晰！
 */
fun unifiedLiquidGlassTint(isLight: Boolean, alphaOverride: Float? = null): Color {
    return if (isLight) {
        Color(0xFFF4F4F4).copy(alpha = alphaOverride ?: 0.78f)
    } else {
        Color(0xFF181920).copy(alpha = alphaOverride ?: 0.52f)
    }
}

private val dummy1x1Bitmap: Bitmap by lazy {
    Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
        eraseColor(android.graphics.Color.TRANSPARENT)
    }
}

private val dummy1x1Shader: BitmapShader by lazy {
    BitmapShader(dummy1x1Bitmap, AndroidShader.TileMode.CLAMP, AndroidShader.TileMode.CLAMP)
}

/**
 * 1:1 屏幕坐标对齐的 iOS 26 双区光学液态玻璃卡片修饰符：
 * - 自动读取 `LocalLiquidGlassBackdrop` 中与屏幕 1:1 对齐的合成背景双纹理（直接复用缓存的 BitmapShader，零对象分配）；
 * - 中心阅读区保持丝滑高对比度磨砂，外圈 24dp 曲面倒角实时折射流转正下方的冷暖色带光影；
 * - 边框与底部 Dock 完全统一为全周均匀的 1.15px 亚像素微细玻璃边！
 */
@Composable
fun Modifier.liquidGlassCard(
    palette: AppPalette,
    cornerRadius: Dp = 22.dp,
    backdropBook: BookEntry? = null,
    localBackdropMode: Boolean = false,
    tintAlphaOverride: Float? = null,
    refractionDp: Dp = 36.dp,
    bevelDp: Dp = 18.dp,
    dispersion: Float = 0f,
    originOverride: Offset? = null,
    dragOffsetPx: Offset = Offset.Zero,
    glowCenterPx: Offset? = null,
    glowStrength: Float = 0f,
): Modifier {
    val isLight = palette.isLight
    val baseTint = unifiedLiquidGlassTint(isLight, tintAlphaOverride)
    val backdrop = LocalLiquidGlassBackdrop.current
    val powerSave = LocalPowerSaveMode.current
    var cardOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    val agslShader = remember(powerSave) {
        if (!powerSave && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(AGSL_IOS26_SCREEN_REFRACT_SHADER)
            } catch (_: Throwable) {
                null
            }
        } else null
    }
    val reusableAgslPaint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }
    val outerClipPath = remember { Path() }
    val fallbackCardPath = remember { Path() }
    val density = LocalDensity.current
    val shadowBlurPx = with(density) { 6.5.dp.toPx() }
    val reusableShadowPaint = remember(shadowBlurPx, powerSave) {
        if (powerSave) {
            null
        } else {
            AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                maskFilter = BlurMaskFilter(shadowBlurPx, BlurMaskFilter.Blur.NORMAL)
            }
        }
    }

    return this
        .then(
            if (originOverride == null) {
                Modifier.onGloballyPositioned { coords ->
                    cardOriginInRoot = coords.positionInRoot()
                }
            } else {
                Modifier
            }
        )
        .drawWithContent {
            val w = size.width
            val h = size.height
            val rPx = cornerRadius.toPx().coerceAtMost(min(w, h) * 0.5f)
            val bevelPx = bevelDp.toPx().coerceAtMost(min(w, h) * 0.45f)
            val refractionPx = refractionDp.toPx()
            val cr = CornerRadius(rPx, rPx)
            val effectiveOrigin = (originOverride ?: cardOriginInRoot) + dragOffsetPx
            val effectiveGlowCenter = glowCenterPx ?: Offset(w * 0.35f, h * 0.18f)
            val effectiveGlowStrength = if (glowStrength > 0.001f) glowStrength else 0f

            // 0. 硬件加速画布下绘制 iOS 26/27 卡片外沿微環境悬浮投影（裁切在圆角矩形外，绝不污染半透明玻璃内部）
            if (!powerSave &&
                reusableShadowPaint != null &&
                w > 0f &&
                h > 0f &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                outerClipPath.reset()
                outerClipPath.addRoundRect(RoundRect(Rect(0f, 0f, w, h), cr))
                clipPath(outerClipPath, clipOp = ClipOp.Difference) {
                    drawIntoCanvas { canvas ->
                        val shadowAlpha = if (isLight) 0.04f else 0.20f
                        reusableShadowPaint.color = android.graphics.Color.argb(
                            (shadowAlpha * 255).toInt().coerceIn(0, 255),
                            0,
                            0,
                            0,
                        )
                        val shadowDy = 2.5.dp.toPx()
                        canvas.nativeCanvas.drawRoundRect(
                            0f,
                            shadowDy,
                            w,
                            h + shadowDy,
                            rPx,
                            rPx,
                            reusableShadowPaint,
                        )
                    }
                }
            }

            // 1. 绘制液态玻璃基底（Android 13+ 使用 AGSL 1:1 屏幕坐标折射 + Haze 漫射着色器）
            if (!powerSave &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                agslShader != null &&
                w > 0f &&
                h > 0f &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                if (backdrop != null) {
                    val isUpperWaterfallCard = effectiveOrigin.y < backdrop.screenHeightPx * 0.60f
                    val dynamicFrame = if (isUpperWaterfallCard) backdrop.dynamicFrameProvider?.invoke() else null
                    val sharpBmp = dynamicFrame?.bitmap ?: backdrop.sharpScreenBitmap
                    val sharpShader = dynamicFrame?.shader ?: backdrop.sharpShader
                    val hazeBmp = dynamicFrame?.hazeBitmap ?: dynamicFrame?.bitmap ?: backdrop.hazeScreenBitmap
                    val hazeShader = dynamicFrame?.hazeShader ?: dynamicFrame?.shader ?: backdrop.hazeShader
                    agslShader.setInputShader("uSharp", sharpShader)
                    agslShader.setInputShader("uHaze", hazeShader)
                    agslShader.setFloatUniform("uHasBackdrop", 1f)
                    agslShader.setFloatUniform("uScreenSize", backdrop.screenWidthPx, backdrop.screenHeightPx)
                    agslShader.setFloatUniform("uSharpDim", sharpBmp.width.toFloat(), sharpBmp.height.toFloat())
                    agslShader.setFloatUniform("uHazeDim", hazeBmp.width.toFloat(), hazeBmp.height.toFloat())
                } else {
                    agslShader.setInputShader("uSharp", dummy1x1Shader)
                    agslShader.setInputShader("uHaze", dummy1x1Shader)
                    agslShader.setFloatUniform("uHasBackdrop", 0f)
                    agslShader.setFloatUniform("uScreenSize", max(w, 1f), max(h, 1f))
                    agslShader.setFloatUniform("uSharpDim", 1f, 1f)
                    agslShader.setFloatUniform("uHazeDim", 1f, 1f)
                }

                agslShader.setFloatUniform("uSize", w, h)
                agslShader.setFloatUniform("uCardOrigin", effectiveOrigin.x, effectiveOrigin.y)
                agslShader.setFloatUniform("uCornerRadius", rPx)
                agslShader.setFloatUniform("uBevel", bevelPx)
                agslShader.setFloatUniform("uRefraction", refractionPx)
                agslShader.setFloatUniform(
                    "uTint",
                    baseTint.red,
                    baseTint.green,
                    baseTint.blue,
                    baseTint.alpha,
                )
                agslShader.setFloatUniform("uSaturation", if (isLight) 1.85f else 1.75f)
                agslShader.setFloatUniform("uContrast", 0.72f)
                agslShader.setFloatUniform("uRimStrength", if (isLight) 0.45f else 0.32f)
                agslShader.setFloatUniform("uHairline", 0.34f)
                agslShader.setFloatUniform("uEndShade", if (isLight) 0.035f else 0.05f)
                agslShader.setFloatUniform("uIsDark", if (isLight) 0f else 1f)
                agslShader.setFloatUniform("uGlowCenter", effectiveGlowCenter.x, effectiveGlowCenter.y)
                agslShader.setFloatUniform("uGlowReach", max(w, h) * 0.55f)
                agslShader.setFloatUniform("uGlowStrength", effectiveGlowStrength)
                agslShader.setFloatUniform("uDispersion", dispersion)
                agslShader.setFloatUniform("uEnableFrost", if (LiquidGlassConfig.ENABLE_LIGHT_MODE_FROST) 1f else 0f)
                agslShader.setFloatUniform("uLightCoverWaterfall", LiquidGlassConfig.lightCoverWaterfall)
                agslShader.setFloatUniform("uLightCoverSolid", LiquidGlassConfig.lightCoverSolid)

                drawIntoCanvas { canvas ->
                    reusableAgslPaint.shader = agslShader
                    canvas.nativeCanvas.drawRoundRect(0f, 0f, w, h, rPx, rPx, reusableAgslPaint)
                }
            } else if (w > 0f && h > 0f) {
                // Android 12 或软件截屏画布的双区光学玻璃模拟（省电模式降级为纯色轻质磨砂面板）
                if (!powerSave && backdrop != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    fallbackCardPath.reset()
                    fallbackCardPath.addRoundRect(RoundRect(Rect(0f, 0f, w, h), cr))
                    clipPath(fallbackCardPath) {
                        val sharpBmp = backdrop.sharpScreenBitmap
                        val hazeBmp = backdrop.hazeScreenBitmap
                        val sw = backdrop.screenWidthPx.coerceAtLeast(1f)
                        val sh = backdrop.screenHeightPx.coerceAtLeast(1f)

                        drawIntoCanvas { canvas ->
                            val nc = canvas.nativeCanvas
                            val satFilter = android.graphics.ColorMatrixColorFilter(
                                android.graphics.ColorMatrix().apply {
                                    setSaturation(if (isLight) 1.65f else 1.55f)
                                }
                            )

                            // 1a) 中心阅读区采样丝滑 Haze 纹理
                            val hazeMatrix = AndroidMatrix().apply {
                                setScale(
                                    sw / hazeBmp.width.toFloat().coerceAtLeast(1f),
                                    sh / hazeBmp.height.toFloat().coerceAtLeast(1f),
                                )
                                postTranslate(-effectiveOrigin.x, -effectiveOrigin.y)
                            }
                            val hazePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG).apply {
                                colorFilter = satFilter
                                shader = backdrop.hazeShader.apply { setLocalMatrix(hazeMatrix) }
                            }
                            nc.drawRoundRect(0f, 0f, w, h, rPx, rPx, hazePaint)
                            drawRoundRect(color = baseTint, cornerRadius = cr)

                            // 1b) 外圈倒角向内弯曲折射 Sharp 色带
                            val refractMatrix = AndroidMatrix().apply {
                                setScale(
                                    sw / sharpBmp.width.toFloat().coerceAtLeast(1f),
                                    sh / sharpBmp.height.toFloat().coerceAtLeast(1f),
                                )
                                postTranslate(-effectiveOrigin.x, -effectiveOrigin.y)
                                postScale(1.15f, 1.15f, w * 0.5f, h * 0.5f)
                            }
                            val refractPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG).apply {
                                style = AndroidPaint.Style.STROKE
                                strokeWidth = 18.dp.toPx()
                                alpha = if (isLight) 150 else 135
                                colorFilter = satFilter
                                shader = backdrop.sharpShader.apply { setLocalMatrix(refractMatrix) }
                            }
                            nc.drawRoundRect(0f, 0f, w, h, rPx, rPx, refractPaint)
                        }
                    }
                } else {
                    drawRoundRect(color = baseTint, cornerRadius = cr)
                }

                val strokeW = 0.6.dp.toPx()
                drawRoundRect(
                    color = Color.White.copy(alpha = if (isLight) 0.18f else 0.08f),
                    topLeft = Offset(strokeW * 0.5f, strokeW * 0.5f),
                    size = Size(w - strokeW, h - strokeW),
                    cornerRadius = cr,
                    style = Stroke(width = strokeW),
                )
            }

            // 2. 绘制卡片内部内容（不再叠加多余的对角线渐变描边，保持与图5 Dock 完全一致的干净均匀细边！）
            drawContent()
        }
}

/**
 * 为大卡片（「本周累计阅读」、「在读书籍大卡」）及横向列表卡片（「最近阅读」）提供与日夜按钮 / Dock 同源的 120Hz 液态水滴形变物理：
 * - 按压瞬间液态膨胀（`1.046x` / `1.055x`）并联动增强倒角折射与棱镜色散；
 * - 拖动时根据拉力方向动态移动反向缩放锚点（`transformOrigin`），产生高达 `8.5%` 的顺向拉伸与 `4.2%` 的正交体积守恒挤压；
 * - 松手回弹时触发速度耦合的 `jellySpring` 果冻弹性振荡，彻底消除刚体平移的割裂感！
 */
@Composable
fun Modifier.liquidGlassInteractiveCard(
    palette: AppPalette,
    cornerRadius: Dp = 22.dp,
    maxPullDp: Dp = 18.dp,
    pressScaleTarget: Float = 1.046f,
    stretchRatio: Float = 0.085f,
    verticalOnly: Boolean = false,
    onClick: () -> Unit,
): Modifier {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)

    val offsetX = remember { SimpleSpring(0f) }
    val offsetY = remember { SimpleSpring(0f) }
    val pressScale = remember { SimpleSpring(1f) }
    val lift = remember { SimpleSpring(0f) }
    val jellyX = remember { SimpleSpring(0f) }
    val jellyY = remember { SimpleSpring(0f) }
    val glowAlpha = remember { SimpleSpring(0f) }
    var glowCenter by remember { mutableStateOf<Offset?>(null) }
    var layoutOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    val maxPullPx = with(density) { maxPullDp.toPx() }
    val clickThresholdPx = with(density) { 28.dp.toPx() }
    val choreographer = remember { Choreographer.getInstance() }
    var loopRunning by remember { mutableStateOf(false) }
    var lastNanos by remember { mutableStateOf(0L) }

    val frameCallback = remember(maxPullPx) {
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val dt = if (lastNanos == 0L) 0.008f else ((frameTimeNanos - lastNanos) / 1_000_000_000.0).toFloat()
                lastNanos = frameTimeNanos
                offsetX.step(dt)
                offsetY.step(dt)
                pressScale.step(dt)
                lift.step(dt)
                jellyX.step(dt)
                jellyY.step(dt)
                glowAlpha.step(dt)

                // 当位置弹簧运动时，根据回弹/拖拽速度耦合驱动果冻弹性形变振荡
                if (offsetX.isActive || offsetY.isActive) {
                    val vxNorm = (abs(offsetX.velocity) / (maxPullPx * 10f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val vyNorm = (abs(offsetY.velocity) / (maxPullPx * 10f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val jxTarget = vxNorm * 0.045f
                    val jyTarget = vyNorm * 0.045f
                    if (abs(jxTarget - jellyX.target) > 0.003f) {
                        jellyX.springTo(jxTarget, durationMs = 360, bounce = 0.36)
                    }
                    if (abs(jyTarget - jellyY.target) > 0.003f) {
                        jellyY.springTo(jyTarget, durationMs = 360, bounce = 0.36)
                    }
                } else if (jellyX.target != 0f || jellyY.target != 0f) {
                    jellyX.springTo(0f, durationMs = 420, bounce = 0.38)
                    jellyY.springTo(0f, durationMs = 420, bounce = 0.38)
                }

                val anyActive = offsetX.isActive || offsetY.isActive || pressScale.isActive ||
                    lift.isActive || jellyX.isActive || jellyY.isActive || glowAlpha.isActive
                if (anyActive) {
                    choreographer.postFrameCallback(this)
                } else {
                    loopRunning = false
                    lastNanos = 0L
                }
            }
        }
    }

    fun ensureSpringLoop() {
        if (!loopRunning) {
            loopRunning = true
            lastNanos = 0L
            choreographer.postFrameCallback(frameCallback)
        }
    }

    DisposableEffect(frameCallback) {
        onDispose {
            loopRunning = false
            choreographer.removeFrameCallback(frameCallback)
        }
    }

    return this
        .onGloballyPositioned { coords ->
            layoutOriginInRoot = coords.positionInRoot()
        }
        .pointerInput(verticalOnly, maxPullPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startPos = down.position
                var pointerId = down.id
                var lastRawDx = 0f
                var lastRawDy = 0f
                var handedOffToHorizontalScroll = false
                var committed = true

                glowCenter = startPos
                pressScale.springTo(pressScaleTarget, durationMs = 190, bounce = 0.25)
                lift.springTo(1f, durationMs = 190, bounce = 0.18)
                glowAlpha.springTo(0.08f, durationMs = 140, bounce = 0.0)
                ensureSpringLoop()

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        committed = change != null
                        break
                    }
                    pointerId = change.id
                    glowCenter = change.position
                    lastRawDx = change.position.x - startPos.x
                    lastRawDy = change.position.y - startPos.y

                    if (verticalOnly) {
                        if (!handedOffToHorizontalScroll &&
                            abs(lastRawDx) > viewConfiguration.touchSlop * 1.15f &&
                            abs(lastRawDx) > abs(lastRawDy) * 1.15f
                        ) {
                            handedOffToHorizontalScroll = true
                            offsetY.springTo(0f, durationMs = 300, bounce = 0.26)
                            pressScale.springTo(1f, durationMs = 260, bounce = 0.20)
                            lift.springTo(0f, durationMs = 260, bounce = 0.12)
                            glowAlpha.springTo(0f, durationMs = 240, bounce = 0.0)
                            ensureSpringLoop()
                        }
                        if (!handedOffToHorizontalScroll) {
                            val pulledY = rubberBand2D(lastRawDy, maxPullPx)
                            offsetY.springTo(pulledY, durationMs = 65, bounce = 0.0)
                            ensureSpringLoop()
                            if (abs(lastRawDy) > viewConfiguration.touchSlop * 0.8f) {
                                change.consume()
                            }
                        }
                    } else {
                        val pulledX = rubberBand2D(lastRawDx, maxPullPx)
                        val pulledY = rubberBand2D(lastRawDy, maxPullPx)
                        offsetX.springTo(pulledX, durationMs = 65, bounce = 0.0)
                        offsetY.springTo(pulledY, durationMs = 65, bounce = 0.0)
                        ensureSpringLoop()
                        change.consume()
                    }
                }

                val rawDist = hypot(lastRawDx, lastRawDy)
                offsetX.springTo(0f, durationMs = 430, bounce = 0.34)
                offsetY.springTo(0f, durationMs = 430, bounce = 0.34)
                pressScale.springTo(1f, durationMs = 380, bounce = 0.28)
                lift.springTo(0f, durationMs = 340, bounce = 0.15)
                glowAlpha.springTo(0f, durationMs = 320, bounce = 0.0)
                ensureSpringLoop()

                if (committed && !handedOffToHorizontalScroll && rawDist < clickThresholdPx) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnClick()
                }
            }
        }
        .graphicsLayer {
            val dx = offsetX.value
            val dy = offsetY.value
            val signedX = (dx / maxPullPx.coerceAtLeast(1f)).coerceIn(-1f, 1f)
            val signedY = (dy / maxPullPx.coerceAtLeast(1f)).coerceIn(-1f, 1f)
            val normX = abs(signedX)
            val normY = abs(signedY)

            // 动态反向锚点（反向锚点按压形变：拉向右侧时左侧锚定，水滴向右侧延展）
            transformOrigin = TransformOrigin(
                pivotFractionX = (0.5f - signedX * 0.26f).coerceIn(0.18f, 0.82f),
                pivotFractionY = (0.5f - signedY * 0.26f).coerceIn(0.18f, 0.82f),
            )

            // 顺向水滴拉伸 + 正交方向体积守恒挤压 + 松手果冻振荡 (jellyX / jellyY)
            val totalStretchX = normX * stretchRatio + jellyX.value
            val totalStretchY = normY * stretchRatio + jellyY.value
            val sx = 1f + totalStretchX - totalStretchY * 0.48f
            val sy = 1f + totalStretchY - totalStretchX * 0.48f
            scaleX = pressScale.value * sx
            scaleY = pressScale.value * sy
            translationX = dx
            translationY = dy
        }
        .liquidGlassCard(
            palette = palette,
            cornerRadius = cornerRadius,
            refractionDp = 42.dp,
            bevelDp = 19.dp,
            dispersion = 2.6f,
            originOverride = layoutOriginInRoot,
            dragOffsetPx = Offset(offsetX.value, offsetY.value),
            glowCenterPx = glowCenter,
            glowStrength = glowAlpha.value,
        )
        .clip(squircleShape(cornerRadius))
}

/**
 * 「最近阅读」横向滑动容器（纯正顺滑左右滚动，无上下拉扯形变、无截断）：
 */
@Composable
fun LiquidGlassHorizontalGallery(
    modifier: Modifier = Modifier,
    contentPaddingHorizontal: Dp = 20.dp,
    itemSpacing: Dp = 12.dp,
    verticalAllowance: Dp = 10.dp,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = contentPaddingHorizontal, vertical = verticalAllowance),
        horizontalArrangement = Arrangement.spacedBy(itemSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

/**
 * iOS 26/27 磨砂高阶浮层模态对话框容器：
 * - 在独立 Dialog Window 中不挂载嵌套 Vitro `glassBackdrop`/`glassEffect`（规避 RenderNode 循环引用 SIGSEGV），
 *   改为高质感磨砂渐变层 + 顶部高光釉面 + 镜面细边框 + 柔和阴影；
 * - 强制将 `LocalVitroBackdrop` 与 `LocalLiquidGlassBackdrop` 置空，防止子控件跨 Window 继承或共享 Backdrop。
 */
@Composable
fun LiquidGlassDialog(
    onDismissRequest: () -> Unit,
    palette: AppPalette,
    cornerRadius: Dp = 28.dp,
    properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false),
    content: @Composable BoxScope.() -> Unit,
) {
    val powerSave = LocalPowerSaveMode.current
    val density = LocalDensity.current
    val isLight = palette.isLight
    val dialogShape = RoundedCornerShape(cornerRadius)

    val sheetBrush = remember(isLight) {
        if (isLight) {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.96f),
                    Color(0xFFFAFAFC).copy(alpha = 0.94f),
                    Color(0xFFF3F4F8).copy(alpha = 0.93f),
                ),
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFF23252E).copy(alpha = 0.94f),
                    Color(0xFF1A1C24).copy(alpha = 0.93f),
                    Color(0xFF14161D).copy(alpha = 0.92f),
                ),
            )
        }
    }
    val sheenBrush = remember(isLight) {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = if (isLight) 0.42f else 0.08f),
            0.36f to Color.Transparent,
        )
    }
    val borderBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.48f),
                0.45f to Color.White.copy(alpha = 0.14f),
                1.0f to Color.Black.copy(alpha = 0.05f),
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.16f),
                0.45f to Color.White.copy(alpha = 0.06f),
                1.0f to Color.White.copy(alpha = 0.03f),
            )
        }
    }
    val shadowModifier = if (powerSave) {
        Modifier
    } else {
        Modifier.graphicsLayer {
            shadowElevation = with(density) { 24.dp.toPx() }
            shape = dialogShape
            clip = false
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = properties,
    ) {
        CompositionLocalProvider(
            LocalVitroBackdrop provides null,
            LocalLiquidGlassBackdrop provides null,
            LocalGlassDarkTheme provides !isLight,
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .then(shadowModifier)
                    .clip(dialogShape)
                    .background(sheetBrush)
                    .background(sheenBrush)
                    .border(
                        width = if (isLight) 0.8.dp else 0.75.dp,
                        brush = borderBrush,
                        shape = dialogShape,
                    )
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
                content = content,
            )
        }
    }
}

@Stable
internal class RootModalEntry(
    val token: Any,
    zIndex: Float,
    readingStyle: ReadingStyle,
    surfaceMaterial: SurfaceMaterialMode,
    powerSave: Boolean,
    glassDarkTheme: Boolean?,
    preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop>,
    preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer>,
    content: @Composable () -> Unit,
) {
    var zIndex by mutableFloatStateOf(zIndex)
    var readingStyle by mutableStateOf(readingStyle)
    var surfaceMaterial by mutableStateOf(surfaceMaterial)
    var powerSave by mutableStateOf(powerSave)
    var glassDarkTheme by mutableStateOf(glassDarkTheme)
    var preBlurredBackdrops by mutableStateOf(preBlurredBackdrops)
    var preBlurredLayers by mutableStateOf(preBlurredLayers)
    var content by mutableStateOf(content)
}

/**
 * 根级窗内 Modal / BottomSheet 托举宿主状态：
 * 将嵌套在各 Tab / 子页中的 `InWindowVitroModal` 与 `InWindowVitroBottomSheet`
 * 统一托举至 `MainAppShell` 根层（严格位于主 Dock 之上），彻底杜绝底部操作按钮被主 Dock 遮挡。
 */
@Stable
class RootModalHostState internal constructor() {
    internal val entries = mutableStateListOf<RootModalEntry>()

    internal fun upsert(
        token: Any,
        zIndex: Float,
        readingStyle: ReadingStyle,
        surfaceMaterial: SurfaceMaterialMode,
        powerSave: Boolean,
        glassDarkTheme: Boolean?,
        preBlurredBackdrops: List<SharedPreBlurredVitroBackdrop> = emptyList(),
        preBlurredLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer> = emptyList(),
        content: @Composable () -> Unit,
    ) {
        val existing = entries.firstOrNull { it.token === token }
        if (existing != null) {
            existing.zIndex = zIndex
            existing.readingStyle = readingStyle
            existing.surfaceMaterial = surfaceMaterial
            existing.powerSave = powerSave
            existing.glassDarkTheme = glassDarkTheme
            existing.preBlurredBackdrops = preBlurredBackdrops
            existing.preBlurredLayers = preBlurredLayers
            existing.content = content
        } else {
            entries.add(
                RootModalEntry(
                    token = token,
                    zIndex = zIndex,
                    readingStyle = readingStyle,
                    surfaceMaterial = surfaceMaterial,
                    powerSave = powerSave,
                    glassDarkTheme = glassDarkTheme,
                    preBlurredBackdrops = preBlurredBackdrops,
                    preBlurredLayers = preBlurredLayers,
                    content = content,
                ),
            )
        }
    }

    internal fun remove(token: Any) {
        entries.removeAll { it.token === token }
    }
}

@Composable
fun rememberRootModalHostState(): RootModalHostState =
    remember { RootModalHostState() }

val LocalRootModalHost = staticCompositionLocalOf<RootModalHostState?> { null }

/**
 * 根级 Modal / BottomSheet 叠加宿主：挂载在 `MainAppShell` 顶层（高于主 Dock `zIndex 72f`）。
 */
@Composable
fun RootModalOverlayHost(
    hostState: RootModalHostState,
    modifier: Modifier = Modifier,
) {
    val entries = hostState.entries
    if (entries.isEmpty()) return

    Box(modifier = modifier.fillMaxSize()) {
        for (entry in entries) {
            key(entry.token) {
                CompositionLocalProvider(
                    LocalReadingStyle provides entry.readingStyle,
                    LocalSurfaceMaterialMode provides entry.surfaceMaterial,
                    LocalPowerSaveMode provides entry.powerSave,
                    LocalGlassDarkTheme provides entry.glassDarkTheme,
                    LocalPreBlurredVitroBackdrops provides entry.preBlurredBackdrops,
                    LocalPreBlurredVitroLayers provides entry.preBlurredLayers,
                ) {
                    Box(modifier = Modifier.fillMaxSize().zIndex(entry.zIndex)) {
                        entry.content()
                    }
                }
            }
        }
    }
}

/**
 * 窗内无界 Vitro 液态玻璃居中弹窗：
 * 替代跨 Window `Dialog`，保留实时 Backdrop 折射与暗霜质感，零外框线、零独立 Window 黑闪。
 * 当 `LocalRootModalHost.current != null` 时自动托举至根级 `RootModalOverlayHost`，确保始终浮于主 Dock 之上。
 */
@Composable
fun InWindowVitroModal(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    zIndex: Float = 50f,
    cornerRadius: Dp = 28.dp,
    maxWidth: Dp = 360.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = visible
    val isRendered = visibleState.currentState || visibleState.targetState

    val host = LocalRootModalHost.current
    if (host != null) {
        val token = remember { Any() }
        val readingStyle = LocalReadingStyle.current
        val surfaceMaterial = LocalSurfaceMaterialMode.current
        val powerSave = LocalPowerSaveMode.current
        val glassDarkTheme = LocalGlassDarkTheme.current
        val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
        val preBlurredLayers = LocalPreBlurredVitroLayers.current
        SideEffect {
            if (isRendered) {
                host.upsert(
                    token = token,
                    zIndex = zIndex,
                    readingStyle = readingStyle,
                    surfaceMaterial = surfaceMaterial,
                    powerSave = powerSave,
                    glassDarkTheme = glassDarkTheme,
                    preBlurredBackdrops = preBlurredBackdrops,
                    preBlurredLayers = preBlurredLayers,
                ) {
                    InWindowVitroModalCore(
                        visibleState = visibleState,
                        visible = visible,
                        onDismissRequest = onDismissRequest,
                        palette = palette,
                        backdrop = backdrop,
                        zIndex = zIndex,
                        cornerRadius = cornerRadius,
                        maxWidth = maxWidth,
                        content = content,
                    )
                }
            } else {
                host.remove(token)
            }
        }
        DisposableEffect(host, token) {
            onDispose { host.remove(token) }
        }
        return
    }

    if (!isRendered) return
    InWindowVitroModalCore(
        visibleState = visibleState,
        visible = visible,
        onDismissRequest = onDismissRequest,
        palette = palette,
        backdrop = backdrop,
        zIndex = zIndex,
        cornerRadius = cornerRadius,
        maxWidth = maxWidth,
        content = content,
    )
}

@Composable
private fun InWindowVitroModalCore(
    visibleState: MutableTransitionState<Boolean>,
    visible: Boolean,
    onDismissRequest: () -> Unit,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    zIndex: Float,
    cornerRadius: Dp,
    maxWidth: Dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(enabled = visible, onBack = onDismissRequest)

    val transition = updateTransition(
        transitionState = visibleState,
        label = "inWindowVitroModalTransition",
    )
    val scaleProgress by transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.78f, stiffness = 440f)
            } else {
                spring(dampingRatio = 0.96f, stiffness = 560f)
            }
        },
        label = "inWindowVitroModalScale",
    ) { shown -> if (shown) 1f else 0f }
    val alphaProgress by transition.animateFloat(
        transitionSpec = {
            tween(durationMillis = if (targetState) 180 else 140)
        },
        label = "inWindowVitroModalAlpha",
    ) { shown -> if (shown) 1f else 0f }

    val readingStyle = LocalReadingStyle.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val isCleanMinimal = surfaceMaterial == SurfaceMaterialMode.cleanMinimal
    val isolatedBackdrop = if (isCleanMinimal) null else rememberIsolatedVitroBackdrop(backdrop)
    val sheetTint = remember(palette.isLight, readingStyle.glassBlurLevel, isCleanMinimal) {
        if (isCleanMinimal) {
            if (palette.isLight) Color(0xFFFFFFFF) else Color(0xFF1C1C1E)
        } else {
            val blur = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
            if (!palette.isLight) {
                Color(0xFF1A1D26).copy(alpha = (0.44f + blur * 0.20f).coerceIn(0.42f, 0.68f))
            } else {
                Color(0xFFF7F8FC).copy(alpha = (0.48f + blur * 0.20f).coerceIn(0.46f, 0.72f))
            }
        }
    }
    val modalShape = RoundedCornerShape(cornerRadius)
    val scrimInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(zIndex)
            .background(
                Color.Black.copy(alpha = (if (palette.isLight) 0.20f else 0.36f) * alphaProgress.coerceIn(0f, 1f)),
            )
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                onClick = onDismissRequest,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .imePadding()
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .then(
                    if (!isCleanMinimal && isolatedBackdrop != null) {
                        Modifier.drawBehind {
                            syncVitroBackdropCoordinates(from = backdrop, to = isolatedBackdrop)
                        }
                    } else {
                        Modifier
                    },
                )
                .graphicsLayer {
                    val s = 0.88f + 0.12f * scaleProgress
                    scaleX = s
                    scaleY = s
                    alpha = alphaProgress.coerceIn(0f, 1f)
                }
                .clickable(
                    interactionSource = cardInteraction,
                    indication = null,
                ) {}
                .then(
                    if (isCleanMinimal) {
                        Modifier
                            .clip(modalShape)
                            .background(sheetTint, modalShape)
                            .border(
                                width = 0.6.dp,
                                color = if (palette.isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f),
                                shape = modalShape,
                            )
                    } else {
                        Modifier.ios27GlassSurface(
                            shape = modalShape,
                            palette = palette,
                            style = readingStyle,
                            variant = Ios27GlassVariant.ReaderSheet,
                            backdrop = isolatedBackdrop,
                            tintOverride = sheetTint,
                            isInteractive = false,
                            state = null,
                            showContrastBorder = false,
                            darkPaperOverride = !palette.isLight,
                            showFingerHighlight = false,
                        )
                    },
                )
                .padding(horizontal = 22.dp, vertical = 20.dp),
        ) {
            CompositionLocalProvider(
                LocalVitroBackdrop provides null,
                LocalLiquidGlassBackdrop provides null,
                LocalGlassDarkTheme provides !palette.isLight,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
        }
    }
}

/**
 * 窗内悬浮式无界 Vitro 液态玻璃底部面板：
 * 替代 Material3 `ModalBottomSheet`，消除原生边框与深色泛白断层；
 * 当 `LocalRootModalHost.current != null` 时自动托举至根级 `RootModalOverlayHost`，浮于主 Dock 之上，
 * 并在 `纯净质感` 下呈现正统 Apple iOS 分组卡片底色与下滑关闭手势。
 */
@Composable
fun InWindowVitroBottomSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    zIndex: Float = 50f,
    bottomPadding: Dp = 20.dp,
    showGrabber: Boolean = true,
    horizontalPadding: Dp = 20.dp,
    verticalPadding: Dp = 16.dp,
    preferOpaqueIosSheet: Boolean = false,
    tintOverride: Color = Color.Unspecified,
    enableDragToDismiss: Boolean = true,
    fillHeightSymmetric: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = visible
    val isRendered = visibleState.currentState || visibleState.targetState

    val host = LocalRootModalHost.current
    if (host != null) {
        val token = remember { Any() }
        val readingStyle = LocalReadingStyle.current
        val surfaceMaterial = LocalSurfaceMaterialMode.current
        val powerSave = LocalPowerSaveMode.current
        val glassDarkTheme = LocalGlassDarkTheme.current
        val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
        val preBlurredLayers = LocalPreBlurredVitroLayers.current
        SideEffect {
            if (isRendered) {
                host.upsert(
                    token = token,
                    zIndex = zIndex,
                    readingStyle = readingStyle,
                    surfaceMaterial = surfaceMaterial,
                    powerSave = powerSave,
                    glassDarkTheme = glassDarkTheme,
                    preBlurredBackdrops = preBlurredBackdrops,
                    preBlurredLayers = preBlurredLayers,
                ) {
                    InWindowVitroBottomSheetCore(
                        visibleState = visibleState,
                        visible = visible,
                        onDismissRequest = onDismissRequest,
                        palette = palette,
                        backdrop = backdrop,
                        zIndex = zIndex,
                        bottomPadding = bottomPadding,
                        showGrabber = showGrabber,
                        horizontalPadding = horizontalPadding,
                        verticalPadding = verticalPadding,
                        preferOpaqueIosSheet = preferOpaqueIosSheet,
                        tintOverride = tintOverride,
                        enableDragToDismiss = enableDragToDismiss,
                        fillHeightSymmetric = fillHeightSymmetric,
                        content = content,
                    )
                }
            } else {
                host.remove(token)
            }
        }
        DisposableEffect(host, token) {
            onDispose { host.remove(token) }
        }
        return
    }

    if (!isRendered) return
    InWindowVitroBottomSheetCore(
        visibleState = visibleState,
        visible = visible,
        onDismissRequest = onDismissRequest,
        palette = palette,
        backdrop = backdrop,
        zIndex = zIndex,
        bottomPadding = bottomPadding,
        showGrabber = showGrabber,
        horizontalPadding = horizontalPadding,
        verticalPadding = verticalPadding,
        preferOpaqueIosSheet = preferOpaqueIosSheet,
        tintOverride = tintOverride,
        enableDragToDismiss = enableDragToDismiss,
        fillHeightSymmetric = fillHeightSymmetric,
        content = content,
    )
}

@Composable
private fun InWindowVitroBottomSheetCore(
    visibleState: MutableTransitionState<Boolean>,
    visible: Boolean,
    onDismissRequest: () -> Unit,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    zIndex: Float,
    bottomPadding: Dp,
    showGrabber: Boolean,
    horizontalPadding: Dp,
    verticalPadding: Dp,
    preferOpaqueIosSheet: Boolean,
    tintOverride: Color = Color.Unspecified,
    enableDragToDismiss: Boolean = true,
    fillHeightSymmetric: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(enabled = visible, onBack = onDismissRequest)

    val transition = updateTransition(
        transitionState = visibleState,
        label = "inWindowVitroBottomSheetTransition",
    )
    val slideProgress by transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                // Apple iOS 26 nonlinear bottom sheet spring: brisk launch from below screen edge
                // followed by long silky deceleration into place.
                spring(dampingRatio = 0.80f, stiffness = 360f, visibilityThreshold = 0.001f)
            } else {
                spring(dampingRatio = 0.94f, stiffness = 520f, visibilityThreshold = 0.001f)
            }
        },
        label = "inWindowVitroBottomSheetSlide",
    ) { shown -> if (shown) 1f else 0f }
    val alphaProgress by transition.animateFloat(
        transitionSpec = {
            tween(durationMillis = if (targetState) 115 else 130)
        },
        label = "inWindowVitroBottomSheetAlpha",
    ) { shown -> if (shown) 1f else 0f }

    val density = LocalDensity.current
    val readingStyle = LocalReadingStyle.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val isCleanMinimal = surfaceMaterial == SurfaceMaterialMode.cleanMinimal
    val useOpaqueIosSurface = isCleanMinimal || preferOpaqueIosSheet
    val isolatedBackdrop = if (useOpaqueIosSurface) null else rememberIsolatedVitroBackdrop(backdrop)
    val sheetTint = remember(palette.isLight, readingStyle.glassBlurLevel, useOpaqueIosSurface, tintOverride) {
        if (tintOverride != Color.Unspecified) {
            tintOverride
        } else if (useOpaqueIosSurface) {
            if (palette.isLight) Color(0xFFF2F2F7) else Color(0xFF1C1C1E)
        } else {
            val blur = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
            if (!palette.isLight) {
                Color(0xFF1A1D26).copy(alpha = (0.42f + blur * 0.20f).coerceIn(0.40f, 0.66f))
            } else {
                Color(0xFFF7F8FC).copy(alpha = (0.46f + blur * 0.20f).coerceIn(0.44f, 0.70f))
            }
        }
    }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    val bottomTravelPx = with(density) { (bottomPadding + 72.dp).toPx() }
    val dismissThresholdPx = with(density) { 84.dp.toPx() }
    val dragOffsetAnim = remember { Animatable(0f) }
    val dragScope = rememberCoroutineScope()
    val latestOnDismiss by rememberUpdatedState(onDismissRequest)
    LaunchedEffect(visible) {
        if (visible && dragOffsetAnim.value != 0f) {
            dragOffsetAnim.snapTo(0f)
        }
    }

    val sheetShape = RoundedCornerShape(30.dp)
    val scrimInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }
    val cleanBorderBrush = remember(palette.isLight) {
        if (palette.isLight) {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.92f),
                0.28f to Color.Black.copy(alpha = 0.055f),
                1f to Color.Black.copy(alpha = 0.085f),
            )
        } else {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.24f),
                0.35f to Color.White.copy(alpha = 0.08f),
                1f to Color.White.copy(alpha = 0.10f),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(zIndex)
            .background(
                Color.Black.copy(
                    alpha = (if (palette.isLight) 0.20f else 0.36f) *
                        alphaProgress.coerceIn(0f, 1f) *
                        (1f - (dragOffsetAnim.value / (dismissThresholdPx * 2.6f)).coerceIn(0f, 0.65f)),
                ),
            )
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                onClick = onDismissRequest,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .then(if (fillHeightSymmetric) Modifier.statusBarsPadding() else Modifier)
                .navigationBarsPadding()
                .imePadding()
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = if (fillHeightSymmetric) bottomPadding else 0.dp,
                    bottom = bottomPadding,
                )
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .then(if (fillHeightSymmetric) Modifier.fillMaxHeight() else Modifier)
                .onSizeChanged { sz ->
                    if (sz.height > 0) sheetHeightPx = sz.height.toFloat()
                }
                .then(
                    if (!useOpaqueIosSurface && isolatedBackdrop != null) {
                        Modifier.drawBehind {
                            syncVitroBackdropCoordinates(from = backdrop, to = isolatedBackdrop)
                        }
                    } else {
                        Modifier
                    },
                )
                .graphicsLayer {
                    val travel = (sheetHeightPx.coerceAtLeast(320f) + bottomTravelPx)
                    val p = slideProgress.coerceIn(0f, 1.04f)
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    scaleX = 0.95f + 0.05f * p
                    scaleY = 0.96f + 0.04f * p
                    translationY = (1f - slideProgress) * travel + dragOffsetAnim.value.coerceAtLeast(0f)
                    alpha = alphaProgress.coerceIn(0f, 1f)
                }
                .then(
                    if (enableDragToDismiss) {
                        Modifier.pointerInput(visible) {
                            if (!visible) return@pointerInput
                            detectVerticalDragGestures(
                                onVerticalDrag = { change, dragAmount ->
                                    val next = (dragOffsetAnim.value + dragAmount).coerceAtLeast(0f)
                                    if (dragAmount > 0f || dragOffsetAnim.value > 0f) {
                                        change.consume()
                                        dragScope.launch { dragOffsetAnim.snapTo(next) }
                                    }
                                },
                                onDragEnd = {
                                    if (dragOffsetAnim.value >= dismissThresholdPx) {
                                        latestOnDismiss()
                                    } else {
                                        dragScope.launch {
                                            dragOffsetAnim.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 460f))
                                        }
                                    }
                                },
                                onDragCancel = {
                                    dragScope.launch {
                                        dragOffsetAnim.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 460f))
                                    }
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .clickable(
                    interactionSource = cardInteraction,
                    indication = null,
                ) {}
                .then(
                    if (useOpaqueIosSurface) {
                        Modifier
                            .clip(sheetShape)
                            .background(sheetTint, sheetShape)
                            .border(width = 0.75.dp, brush = cleanBorderBrush, shape = sheetShape)
                    } else {
                        Modifier.ios27GlassSurface(
                            shape = sheetShape,
                            palette = palette,
                            style = readingStyle,
                            variant = Ios27GlassVariant.ReaderSheet,
                            backdrop = isolatedBackdrop,
                            tintOverride = sheetTint,
                            isInteractive = false,
                            state = null,
                            showContrastBorder = false,
                            darkPaperOverride = !palette.isLight,
                            showFingerHighlight = false,
                        )
                            .border(width = 0.7.dp, brush = cleanBorderBrush, shape = sheetShape)
                    },
                )
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        ) {
            CompositionLocalProvider(
                LocalVitroBackdrop provides null,
                LocalLiquidGlassBackdrop provides null,
                LocalGlassDarkTheme provides !palette.isLight,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (fillHeightSymmetric) Modifier.fillMaxHeight() else Modifier),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (showGrabber) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .width(36.dp)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(palette.text.copy(alpha = if (palette.isLight) 0.18f else 0.24f)),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    content()
                }
            }
        }
    }
}
