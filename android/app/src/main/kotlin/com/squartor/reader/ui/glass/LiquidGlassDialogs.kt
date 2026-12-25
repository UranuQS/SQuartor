package com.squartor.reader.ui.glass

import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme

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
 * Resolves the surface tint shared with `LiquidNavigationDock` and top-bar chrome capsules
 * via canonical `ios27ChromeTint(ios27BaseTintAlpha(blur, isDark), isDark)`.
 */
@Composable
fun ios27DockMilkyTintColor(
    palette: AppPalette,
    style: ReadingStyle = LocalReadingStyle.current,
): Color {
    val isDark = LocalGlassDarkTheme.current ?: !palette.isLight
    val blur = style.glassBlurLevel.coerceIn(0f, 1f)
    return ios27ChromeTint(
        baseTintAlpha = ios27BaseTintAlpha(blur = blur, isDark = isDark),
        isDark = isDark,
    )
}

/**
 * Derives Dock active icon/label ink in perceptual OKLCH space so it matches the Hero CTA
 * (`继续阅读` capsule) gemstone hue & richness while guaranteeing crisp readability over
 * both colorful Light Mode book covers and Dark Mode smoked glass.
 */
fun resolveVibrantDockActiveInk(
    base: Color,
    isDark: Boolean,
): Color {
    val (l0, c0, h0) = OklabSpace.colorToOklch(base)
    if (c0 < 0.025) {
        val neutralL = if (!isDark) l0.coerceIn(0.32, 0.44) else l0.coerceIn(0.68, 0.78)
        return OklabSpace.oklchToColor(neutralL, c0, h0).copy(alpha = base.alpha)
    }
    if (isCleanSunlitYellowOklch(l0, c0, h0)) {
        return if (isDark) {
            OklabSpace.oklchToColor(0.86, 0.148, h0.coerceIn(82.0, 90.0)).copy(alpha = base.alpha)
        } else {
            OklabSpace.oklchToColor(0.56, 0.135, 68.0).copy(alpha = base.alpha)
        }
    }
    val lOut = if (!isDark) {
        (l0 + 0.05).coerceIn(0.57, 0.63)
    } else {
        (l0 + 0.11).coerceIn(0.62, 0.67)
    }
    val cOut = if (!isDark) {
        (c0 * 1.22).coerceIn(0.100, 0.128)
    } else {
        (c0 * 1.22).coerceIn(0.105, 0.132)
    }
    return OklabSpace.oklchToColor(lOut, cOut, h0).copy(alpha = base.alpha)
}

/**
 * Apple monochrome-first crisp accent ink: preserves perceptual OKLCH chroma & luminance so
 * theme/cover accents stay clean and unmistakable on pure Light (`#FFFFFF`) and Dark (`#17181E` / `#25252A`)
 * surfaces without Material Design 3 pastel triple-whitening.
 */
fun resolveAppleCrispAccentInk(
    palette: AppPalette,
    isDark: Boolean,
): Color {
    val base = palette.primary
    val (l0, c0, h0) = OklabSpace.colorToOklch(base)
    if (c0 < 0.025) {
        return if (isDark) Color(0xFFF5F5F7) else Color(0xFF1C1C1E)
    }
    if (isCleanSunlitYellowOklch(l0, c0, h0)) {
        return if (isDark) {
            OklabSpace.oklchToColor(0.86, 0.148, h0.coerceIn(82.0, 90.0)).copy(alpha = 1f)
        } else {
            OklabSpace.oklchToColor(0.56, 0.135, 68.0).copy(alpha = 1f)
        }
    }
    val lOut = if (!isDark) {
        l0.coerceIn(0.46, 0.56)
    } else {
        (l0 + 0.14).coerceIn(0.66, 0.75)
    }
    val cOut = if (!isDark) {
        (c0 * 1.24).coerceIn(0.110, 0.150)
    } else {
        (c0 * 1.28).coerceIn(0.118, 0.158)
    }
    return OklabSpace.oklchToColor(lOut, cOut, h0).copy(alpha = 1f)
}

/**
 * Unified pure-white foreground ink for all solid theme-accent containers (`继续阅读`, primary CTAs,
 * active badges/chips, empty-state buttons, and Reader solid selection pills).
 */
fun resolveAppleSolidAccentOnInk(@Suppress("UNUSED_PARAMETER") containerColor: Color): Color =
    Color.White

/**
 * Rich, borderless solid theme accent fill:
 * - Standard hues stay deep enough for crisp [Color.White] text/icons (`>= 4.5:1`);
 * - Clean sunlit yellow/gold settles on rich warm honey-gold (`#D99100` dark / `#D28B00` light)
 *   so pure white [Color.White] text/icons stay crisp while completely avoiding muddy olive-brown.
 */
fun resolveAppleSolidAccentFill(
    palette: AppPalette,
    isDark: Boolean,
): Color {
    val base = palette.primary
    val (l0, c0, h0) = OklabSpace.colorToOklch(base)
    if (c0 < 0.025) {
        return if (isDark) Color(0xFF42444E) else Color(0xFF1C1C1E)
    }
    if (isCleanSunlitYellowOklch(l0, c0, h0)) {
        val lOut = if (isDark) 0.71 else 0.69
        val cOut = (c0 * 1.15).coerceIn(0.150, 0.162)
        return OklabSpace.oklchToColor(lOut, cOut, h0.coerceIn(74.0, 78.0)).copy(alpha = 1f)
    }
    val lOut = if (isDark) {
        l0.coerceIn(0.51, 0.59)
    } else {
        l0.coerceIn(0.45, 0.53)
    }
    val cOut = (c0 * 1.28).coerceIn(0.118, 0.165)
    return OklabSpace.oklchToColor(lOut, cOut, h0).copy(alpha = 1f)
}

/**
 * Single source of truth for the resting selected pill fill shared by Main Dock,
 * Stats Mini-Dock (`周/月/年/全部`), and Settings Dock preview.
 * Pure neutral Apple iOS 26 airy translucent glass indicator (zero muddy accent wash):
 * cool silver-charcoal in Light Mode and pure white smoked-crystal in Dark Mode.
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
        Color(0xFF1C1C22).copy(alpha = (0.075f + lightEase * 0.035f).coerceIn(0.07f, 0.115f))
    } else if (isPhotoWall) {
        Color.White.copy(alpha = (0.14f + blur * 0.04f).coerceIn(0.13f, 0.19f))
    } else {
        Color.White.copy(alpha = (0.11f + blur * 0.04f).coerceIn(0.10f, 0.16f))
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
    val count = options.size.coerceAtLeast(1)
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val trackBg = if (isDarkSurface) Color(0x3D767680) else Color(0x1F767680)
    val activePillFill = if (isDarkSurface) Color(0xFF636366) else Color.White
    val selectedLabelColor = if (isDarkSurface) Color.White else Color(0xFF111114)
    val unselectedLabelColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.58f)
    } else {
        Color(0xFF111114).copy(alpha = 0.56f)
    }

    val stretchAnim = remember { Animatable(0f) }
    var lastSelectedIdx by remember { mutableIntStateOf(selectedIndex) }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex != lastSelectedIdx) {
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
    val blur = style.glassBlurLevel.coerceIn(0f, 1f)
    val effectiveTint = when {
        tintOverride.isSpecified -> tintOverride
        backdrop != null -> ios27DockMilkyTintColor(palette = palette, style = style)
        isDark -> Color(0xFF262832).copy(alpha = (0.78f + blur * 0.14f).coerceIn(0.76f, 0.92f))
        else -> Color(0xFFECEDF3).copy(alpha = (0.84f + blur * 0.10f).coerceIn(0.84f, 0.95f))
    }
    val glassShape: CornerBasedShape = (shape as? CornerBasedShape)
        ?: if (shape == RectangleShape) RoundedCornerShape(0.dp) else RoundedCornerShape(24.dp)
    val shadowCache = remember { Ios27DockElevationRenderCache() }
    val rimCache = remember { Ios27DockElevationRenderCache() }
    val rimBrush = rememberDockOpticalRimBrush(isDark = isDark)
    val spotlightModifier = if (showFingerHighlight) {
        Modifier.vitroFingerSpotlight(
            shape = shape,
            accentColor = palette.primary,
            isDarkSurface = isDark,
            enabled = true,
        )
    } else {
        Modifier
    }

    val useLiveVitroSingleLayer = backdrop != null

    return this
        .then(
            if (!useLiveVitroSingleLayer && shadowScale > 0.004f) {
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
            backdrop = backdrop,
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
    val clampedShadow = shadowScale.coerceIn(0f, 1.5f)
    val fillColor = if (tintOverride.isSpecified) {
        tintOverride
    } else {
        ios27DockRestingPillColor(palette = palette, style = style)
    }
    val shadowCache = remember { Ios27DockElevationRenderCache() }
    return this
        .drawBehind {
            if (clampedShadow > 0.004f) {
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
