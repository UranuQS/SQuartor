package com.squartor.reader

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect as AndroidRect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import androidx.compose.animation.Animatable as ColorAnimatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingSessionSource
import com.squartor.reader.model.ReadingTimerPolicy
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.computeLightColorWashPalette
import com.squartor.reader.ui.glass.GeminiCornerAmbientCanvas
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LocalAmbientFlowSeconds
import com.squartor.reader.ui.glass.LocalAmbientGlowColorsState
import com.squartor.reader.ui.glass.LocalAppBrightnessMode
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalDockCenterIconCenterXPxState
import com.squartor.reader.ui.glass.LocalDockOffscreenHiddenState
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingNowRecentCoverBoundsPxState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalRootHandlesTopWaterfall
import com.squartor.reader.ui.glass.LocalSharedWaterfallKyantBackdrop
import com.squartor.reader.ui.glass.LocalSharedWaterfallVitroBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.rememberAmbientFlowSeconds
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.screens.LocalSettingsHostBridge
import com.squartor.reader.ui.screens.ReadingNowTopWaterfallAmbient
import com.squartor.reader.ui.screens.SettingsHostBridge
import com.squartor.reader.ui.screens.ShelfBatchActions
import com.squartor.reader.ui.screens.selectWaterfallBookIds
import com.squartor.reader.ui.reader.AudiobookHostBridge
import com.squartor.reader.ui.reader.AudiobookPlayerFullScreenOverlay
import com.squartor.reader.ui.reader.GlobalAudiobookMiniBar
import com.squartor.reader.ui.reader.LocalAudiobookHost
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.state.AppViewModel
import com.squartor.reader.ui.state.FolderScanCandidate
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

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
