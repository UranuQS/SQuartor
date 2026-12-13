package com.squartor.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import io.github.itshedimisawi.vitro.GlassBackdrop

@Composable
internal fun ColdStartBreathingSplashOverlay(
    dismissed: Boolean,
    palette: com.squartor.reader.model.AppPalette,
) {
    val overlayAlpha = remember { Animatable(if (dismissed) 0f else 1f) }
    var unmount by remember { mutableStateOf(dismissed) }
    LaunchedEffect(dismissed) {
        if (dismissed && !unmount) {
            overlayAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
            )
            unmount = true
        }
    }
    if (unmount) return

    // 冷启动去背景图标居中静态展示：严格保持亮度恒定（alpha=1）与大小恒定（88.dp），与系统启动窗 1:1 零跳变，就绪后单次平滑淡出
    val iconRes = if (palette.isLight) R.drawable.ic_squartor_mark_light else R.drawable.ic_squartor_mark_dark
    val splashBgColor = if (palette.isLight) Color(0xFFF5F5F7) else Color(0xFF000000)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .zIndex(1000f)
            .graphicsLayer { alpha = overlayAlpha.value.coerceIn(0f, 1f) }
            .background(splashBgColor),
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            modifier = Modifier.size(88.dp),
        )
    }
}

internal val cachedVitroLayerField: java.lang.reflect.Field? by lazy {
    runCatching {
        GlassBackdrop::class.java.declaredFields
            .firstOrNull { GraphicsLayer::class.java.isAssignableFrom(it.type) }
            ?.apply { isAccessible = true }
    }.getOrNull()
}

internal fun extractVitroBackdropLayer(backdrop: GlassBackdrop): GraphicsLayer? =
    runCatching { cachedVitroLayerField?.get(backdrop) as? GraphicsLayer }.getOrNull()

/**
 * 零重复录制 Kyant0 [com.kyant.backdrop.Backdrop] 适配器：
 * 直接复读 Vitro [GlassBackdrop] 已经录制好的 [GraphicsLayer]，消除第二张全屏 1080×2400
 * `Modifier.layerBackdrop(...)` 的 DisplayList 录制与 RenderThread Issue 耗时。
 */
internal class SharedLayerKyantBackdrop(
    private val layer: GraphicsLayer,
    private val layerCoordsState: State<LayoutCoordinates?>,
) : com.kyant.backdrop.Backdrop {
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
