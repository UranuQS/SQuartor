package com.squartor.reader

import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import io.github.itshedimisawi.vitro.GlassBackdrop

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
