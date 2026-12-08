package com.squartor.reader.ui.screens

import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.RoundedCorner
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.squartor.reader.AmbientSubpageBackground
import com.squartor.reader.HeroMotionSpec
import com.squartor.reader.LocalSharedTopChromeHost
import com.squartor.reader.R
import com.squartor.reader.SharedLayerKyantBackdrop
import com.squartor.reader.extractVitroBackdropLayer
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.data.TtsEngineKind
import com.squartor.reader.data.TtsEngineRegistry
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.data.TtsVoiceOption
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.FusedCapsuleAction
import com.squartor.reader.ui.glass.FusedGlassCapsule
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.ios27FeatheredCenterVeil
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.InWindowVitroModal
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.Ios27PrecisionSlider
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27ElevatedDockSurface
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.ios27LiftedInnerPillSurface
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import com.squartor.reader.ui.state.AppViewModel
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.glassEffect
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
internal data class SettingsHostBridge(
    val books: List<BookEntry> = emptyList(),
    val temporaryAppearanceOverride: AppearanceOverride = AppearanceOverride.none,
    val wallpaperSeedColor: Color? = null,
    val storageFeedbackMessage: String? = null,
    val isSystemDark: Boolean = false,
    val ttsSettings: TtsSettings = TtsSettings(),
    val availableTtsVoices: List<TtsVoiceOption> = emptyList(),
    val onUpdateTtsSettings: (TtsSettings) -> Unit = {},
    val onEnsureTtsVoicesLoaded: () -> Unit = {},
    val onClearStorageFeedback: () -> Unit = {},
    val onClearTemporaryOverride: () -> Unit = {},
    val onSetBrightnessPolicy: (AppBrightnessMode) -> Unit = {},
    val onSetThemeColorSource: (ThemeColorSource) -> Unit = {},
    val onSetCustomThemeColor: (Int) -> Unit = {},
    val onSetKeepScreenOn: (Boolean) -> Unit = {},
    val onSetTrackReadingStats: (Boolean) -> Unit = {},
    val onSetDefaultBookStorageMode: (BookStorageMode) -> Unit = {},
    val onReclaimRedundantCopies: () -> Unit = {},
    val onPickBookFiles: () -> Unit = {},
    val onPickBookFolder: () -> Unit = {},
    val onEnsureCustomShelves: (List<String>) -> Unit = {},
    val onUpdateBookCustomShelves: (String, Set<String>) -> Unit = { _, _ -> },
    val onUpsertWebComicBook: suspend (VeneraComicDetails, Set<String>) -> BookEntry = { _, _ ->
        error("onUpsertWebComicBook is not configured")
    },
)

// Use compositionLocalOf (NOT staticCompositionLocalOf!) because SettingsHostBridge holds `books`
// and updates on every book promotion/reorder — staticCompositionLocalOf at root forces a nuclear
// full-subtree recomposition of all 4 tabs (bypassing tab freezes) on every book exit!
internal val LocalSettingsHostBridge = compositionLocalOf<SettingsHostBridge?> { null }

internal enum class SettingsSubPage(val title: String) {
    Appearance("外观与材质"),
    RenderPerfLab("渲染与性能实验室"),
    Audiobook("听书与语音"),
    ComicSources("扩展与书源"),
    Storage("存储空间"),
    CloudSync("同步与备份"),
    About("关于 SQuartor"),
}

internal enum class SettingsCardSlot {
    TopHeroBanner,
    BentoAppearance,
    BentoStorage,
    UnifiedLowerSheet,
}

internal fun SettingsSubPage.originCardSlot(): SettingsCardSlot = when (this) {
    SettingsSubPage.Appearance -> SettingsCardSlot.BentoAppearance
    SettingsSubPage.Storage -> SettingsCardSlot.BentoStorage
    SettingsSubPage.About,
    SettingsSubPage.CloudSync,
    SettingsSubPage.Audiobook,
    SettingsSubPage.ComicSources,
    SettingsSubPage.RenderPerfLab -> SettingsCardSlot.UnifiedLowerSheet
}

private fun settingsMorphSmooth01(v: Float): Float {
    val c = v.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

internal fun snapGlassLevel(raw: Float): Float {
    val clamped = raw.coerceIn(0f, 1f)
    return when {
        clamped <= 0.03f -> 0f
        abs(clamped - 0.5f) <= 0.03f -> 0.5f
        clamped >= 0.97f -> 1f
        else -> (clamped * 100f).roundToInt() / 100f
    }
}

private class MorphRectOutlineShape(
    private val left: Float,
    private val top: Float,
    private val right: Float,
    private val bottom: Float,
    private val cornerPx: Float,
) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val r = right.coerceAtLeast(left + 1f)
        val b = bottom.coerceAtLeast(top + 1f)
        val c = cornerPx.coerceIn(0f, minOf(r - left, b - top) * 0.5f)
        return androidx.compose.ui.graphics.Outline.Rounded(
            RoundRect(
                left = left,
                top = top,
                right = r,
                bottom = b,
                cornerRadius = CornerRadius(c, c),
            ),
        )
    }
}

private fun clampMorphBounds(
    origin: Rect,
    w: Float,
    h: Float,
): Rect {
    val safeW = w.coerceAtLeast(1f)
    val safeH = h.coerceAtLeast(1f)
    val maxLeft = (safeW - 1f).coerceAtLeast(0f)
    val maxTop = (safeH - 1f).coerceAtLeast(0f)
    val oLeft = origin.left.coerceIn(0f, maxLeft)
    val oTop = origin.top.coerceIn(0f, maxTop)
    val minRight = (oLeft + 8f).coerceAtMost(safeW)
    val minBottom = (oTop + 8f).coerceAtMost(safeH)
    val oRight = origin.right.coerceIn(minRight, safeW)
    val oBottom = origin.bottom.coerceIn(minBottom, safeH)
    return Rect(left = oLeft, top = oTop, right = oRight, bottom = oBottom)
}

@Composable
internal fun SettingsFastPropertyMorphOverlay(
    morphOrigin: Rect,
    pushPopAnim: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    isClosingProvider: () -> Boolean,
    hideForPrep: Boolean,
    forcePreRaster: Boolean,
    cardOriginCornerPx: Float,
    screenCornerRadiusPx: Float,
    isLightPalette: Boolean,
    originCardShellLayer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    isShellRecordedProvider: () -> Boolean,
    shellRecordedSizeProvider: () -> IntSize,
    subPageFrozenLayer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    isSubPageRecordedProvider: () -> Boolean,
    originCardContentLayer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    isContentRecordedProvider: () -> Boolean,
    contentRecordedSizeProvider: () -> IntSize,
    shellBackingColor: Color = if (isLightPalette) Color(0xFFF5F6FA) else Color(0xFF17151C),
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (size.width <= 1f || size.height <= 1f) {
                    alpha = 0f
                    clip = false
                    return@graphicsLayer
                }
                val w = size.width
                val h = size.height
                val t = pushPopAnim.value.coerceIn(0f, 1f)
                val o = clampMorphBounds(morphOrigin, w, h)
                val curLeft = o.left * (1f - t)
                val curTop = o.top * (1f - t)
                val curRight = o.right + (w - o.right) * t
                val curBottom = o.bottom + (h - o.bottom) * t
                val curW = (curRight - curLeft).coerceAtLeast(1f)
                val curH = (curBottom - curTop).coerceAtLeast(1f)
                val curCorner = (cardOriginCornerPx + (screenCornerRadiusPx - cardOriginCornerPx) * settingsMorphSmooth01(t))
                    .coerceIn(0f, minOf(curW, curH) * 0.5f)
                alpha = if (hideForPrep) 0f else 1f
                shape = MorphRectOutlineShape(curLeft, curTop, curRight, curBottom, curCorner)
                clip = true
            }
            // Guaranteed 100% opaque base strictly clipped to MorphRectOutlineShape so Z=0 cards/Hero
            // can NEVER bleed through the morphing card on open OR close (even if shell FBO is recapturing).
            .background(shellBackingColor),
    ) {
        // Child 1: Frozen one-shot glass shell (NEVER reads pushPopAnim in drawBehind!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (size.width <= 1f || size.height <= 1f) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val w = size.width
                    val h = size.height
                    val t = pushPopAnim.value.coerceIn(0f, 1f)
                    val isClosingNow = isClosingProvider()
                    val subAlpha = if (!isClosingNow) {
                        settingsMorphSmooth01(((t - 0.06f) / 0.18f).coerceIn(0f, 1f))
                    } else {
                        settingsMorphSmooth01(((t - 0.18f) / 0.42f).coerceIn(0f, 1f))
                    }
                    val o = clampMorphBounds(morphOrigin, w, h)
                    val curLeft = o.left * (1f - t)
                    val curTop = o.top * (1f - t)
                    val curW = ((o.right + (w - o.right) * t) - curLeft).coerceAtLeast(1f)
                    val curH = ((o.bottom + (h - o.bottom) * t) - curTop).coerceAtLeast(1f)
                    val recSize = shellRecordedSizeProvider()
                    val shellW = recSize.width.toFloat().coerceAtLeast(1f)
                    val shellH = recSize.height.toFloat().coerceAtLeast(1f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = curLeft
                    translationY = curTop
                    scaleX = (curW / shellW).coerceAtLeast(0.05f)
                    scaleY = (curH / shellH).coerceAtLeast(0.05f)
                    alpha = if (subAlpha < 0.996f && isShellRecordedProvider()) 1f else 0f
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                }
                .drawBehind {
                    drawLayer(originCardShellLayer)
                },
        )
        // Child 2: Frozen full-screen SubPage (NEVER reads pushPopAnim in drawBehind!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (size.width <= 1f || size.height <= 1f) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val w = size.width
                    val h = size.height
                    val t = pushPopAnim.value.coerceIn(0f, 1f)
                    val isClosingNow = isClosingProvider()
                    val subAlpha = if (!isClosingNow) {
                        settingsMorphSmooth01(((t - 0.06f) / 0.18f).coerceIn(0f, 1f))
                    } else {
                        settingsMorphSmooth01(((t - 0.18f) / 0.42f).coerceIn(0f, 1f))
                    }
                    val o = clampMorphBounds(morphOrigin, w, h)
                    val curLeft = o.left * (1f - t)
                    val curTop = o.top * (1f - t)
                    val curW = ((o.right + (w - o.right) * t) - curLeft).coerceAtLeast(1f)
                    val curH = ((o.bottom + (h - o.bottom) * t) - curTop).coerceAtLeast(1f)
                    val subScale = maxOf(curW / w, curH / h).coerceAtLeast(0.05f)
                    val subDx = curLeft + (curW - w * subScale) * 0.5f
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = subDx
                    translationY = curTop
                    scaleX = subScale
                    scaleY = subScale
                    alpha = if (forcePreRaster && subAlpha <= 0.004f) 0.004f else subAlpha
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                }
                .drawBehind {
                    drawLayer(subPageFrozenLayer)
                },
        )
        // Child 3: Frozen foreground-only card content (NEVER reads pushPopAnim in drawBehind!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (size.width <= 1f || size.height <= 1f) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val w = size.width
                    val h = size.height
                    val t = pushPopAnim.value.coerceIn(0f, 1f)
                    val isClosingNow = isClosingProvider()
                    val cardAlpha = if (!isClosingNow) {
                        1f - settingsMorphSmooth01(((t - 0.02f) / 0.16f).coerceIn(0f, 1f))
                    } else {
                        1f - settingsMorphSmooth01(((t - 0.22f) / 0.40f).coerceIn(0f, 1f))
                    }
                    val o = clampMorphBounds(morphOrigin, w, h)
                    val curLeft = o.left * (1f - t)
                    val curTop = o.top * (1f - t)
                    val curW = ((o.right + (w - o.right) * t) - curLeft).coerceAtLeast(1f)
                    val recW = contentRecordedSizeProvider().width.toFloat().coerceAtLeast(1f)
                    val cardScale = (curW / recW).coerceAtLeast(0.05f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = curLeft
                    translationY = curTop
                    scaleX = cardScale
                    scaleY = cardScale
                    alpha = if (isContentRecordedProvider()) cardAlpha else 0f
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                }
                .drawBehind {
                    drawLayer(originCardContentLayer)
                },
        )
    }
    // Crisp specular rim + subtle contrast hairline along morph outline (never stretches corners!)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                if (hideForPrep || size.width <= 1f || size.height <= 1f) return@drawBehind
                val t = pushPopAnim.value.coerceIn(0f, 1f)
                val isClosingNow = isClosingProvider()
                val subAlpha = if (!isClosingNow) {
                    settingsMorphSmooth01(((t - 0.06f) / 0.18f).coerceIn(0f, 1f))
                } else {
                    settingsMorphSmooth01(((t - 0.16f) / 0.48f).coerceIn(0f, 1f))
                }
                val midFlightFactor = settingsMorphSmooth01((t / 0.16f).coerceIn(0f, 1f))
                val edgeWeight = (1f - subAlpha) * midFlightFactor
                if (edgeWeight <= 0.005f) return@drawBehind
                val w = size.width
                val h = size.height
                val o = clampMorphBounds(morphOrigin, w, h)
                val curLeft = o.left * (1f - t)
                val curTop = o.top * (1f - t)
                val curW = ((o.right + (w - o.right) * t) - curLeft).coerceAtLeast(1f)
                val curH = ((o.bottom + (h - o.bottom) * t) - curTop).coerceAtLeast(1f)
                val curCorner = (cardOriginCornerPx + (screenCornerRadiusPx - cardOriginCornerPx) * settingsMorphSmooth01(t))
                    .coerceIn(0f, minOf(curW, curH) * 0.5f)
                if (isLightPalette) {
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.065f * edgeWeight),
                        topLeft = Offset(curLeft, curTop),
                        size = Size(curW, curH),
                        cornerRadius = CornerRadius(curCorner, curCorner),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                val rimAlpha = edgeWeight * (if (isLightPalette) 0.58f else 0.18f)
                drawRoundRect(
                    color = Color.White.copy(alpha = rimAlpha),
                    topLeft = Offset(curLeft, curTop),
                    size = Size(curW, curH),
                    cornerRadius = CornerRadius(curCorner, curCorner),
                    style = Stroke(width = 0.8.dp.toPx()),
                )
            },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    style: ReadingStyle,
    fonts: List<ImportedFont>,
    cloudSync: CloudSyncSettings,
    storageStats: StorageStats,
    palette: AppPalette,
    onUpdateStyle: (ReadingStyle) -> Unit,
    onToggleBrightness: (Offset) -> Unit,
    themeRevealButtonProgress: Float = 1f,
    onImportFontClick: () -> Unit,
    onDeleteFont: (ImportedFont) -> Unit,
    onUpdateCloudSync: (CloudSyncSettings) -> Unit,
    onSyncUpload: () -> Unit,
    onSyncDownload: () -> Unit,
    onClearCache: () -> Unit,
    onSubPageActiveChanged: (Boolean) -> Unit = {},
    onVisualStateChanged: () -> Unit = {},
    onTransitionRunningChanged: (Boolean) -> Unit = {},
    isSyncing: Boolean = false,
    syncFeedbackMessage: String? = null,
    onDismissSyncFeedback: () -> Unit = {},
    sharedBackdrop: GlassBackdrop? = null,
    requireDockBackdrop: Boolean = false,
    isVisible: Boolean = true,
    isVisibleState: State<Boolean>? = null,
    books: List<BookEntry>? = null,
    temporaryAppearanceOverride: AppearanceOverride? = null,
    wallpaperSeedColor: Color? = null,
    storageFeedbackMessage: String? = null,
    onClearStorageFeedback: (() -> Unit)? = null,
    onClearTemporaryOverride: (() -> Unit)? = null,
    onSetBrightnessPolicy: ((AppBrightnessMode) -> Unit)? = null,
    onSetThemeColorSource: ((ThemeColorSource) -> Unit)? = null,
    onSetCustomThemeColor: ((Int) -> Unit)? = null,
    onSetKeepScreenOn: ((Boolean) -> Unit)? = null,
    onSetTrackReadingStats: ((Boolean) -> Unit)? = null,
    onSetDefaultBookStorageMode: ((BookStorageMode) -> Unit)? = null,
    onReclaimRedundantCopies: (() -> Unit)? = null,
    onRequestRelinkFolderPicker: (() -> Unit)? = null,
    onPickBookFiles: (() -> Unit)? = null,
    onPickBookFolder: (() -> Unit)? = null,
) {
    val hostBridge = LocalSettingsHostBridge.current
    val resolvedBooks = books ?: hostBridge?.books ?: emptyList()
    val resolvedWallpaperSeed = wallpaperSeedColor ?: hostBridge?.wallpaperSeedColor
    val resolvedStorageFeedback = storageFeedbackMessage ?: hostBridge?.storageFeedbackMessage
    val resolvedClearStorageFeedback: () -> Unit = onClearStorageFeedback
        ?: hostBridge?.onClearStorageFeedback
        ?: {}
    val resolvedSetThemeColorSource: (ThemeColorSource) -> Unit = onSetThemeColorSource
        ?: hostBridge?.onSetThemeColorSource
        ?: { src -> onUpdateStyle(style.copy(themeColorSource = src)) }
    val resolvedSetCustomThemeColor: (Int) -> Unit = onSetCustomThemeColor
        ?: hostBridge?.onSetCustomThemeColor
        ?: { argb ->
            val updatedRecent = (listOf(argb) + style.recentCustomColors.filter { it != argb }).take(6)
            onUpdateStyle(
                style.copy(
                    themeColorSource = ThemeColorSource.custom,
                    customThemeColorValue = argb,
                    recentCustomColors = updatedRecent,
                ),
            )
        }
    val resolvedSetKeepScreenOn: (Boolean) -> Unit = onSetKeepScreenOn
        ?: hostBridge?.onSetKeepScreenOn
        ?: { enabled -> onUpdateStyle(style.copy(keepScreenOn = enabled)) }
    val resolvedSetTrackReadingStats: (Boolean) -> Unit = onSetTrackReadingStats
        ?: hostBridge?.onSetTrackReadingStats
        ?: { enabled -> onUpdateStyle(style.copy(trackReadingStats = enabled)) }
    val resolvedSetDefaultStorageMode: (BookStorageMode) -> Unit = onSetDefaultBookStorageMode
        ?: hostBridge?.onSetDefaultBookStorageMode
        ?: { mode -> onUpdateStyle(style.copy(defaultBookStorageMode = mode)) }
    val resolvedReclaimCopies: () -> Unit = onReclaimRedundantCopies
        ?: hostBridge?.onReclaimRedundantCopies
        ?: {}
    val resolvedTtsSettings = hostBridge?.ttsSettings ?: TtsSettings()
    val resolvedAvailableTtsVoices = hostBridge?.availableTtsVoices ?: emptyList()
    val resolvedOnUpdateTtsSettings: (TtsSettings) -> Unit = hostBridge?.onUpdateTtsSettings ?: {}
    val resolvedOnEnsureTtsVoicesLoaded: () -> Unit = hostBridge?.onEnsureTtsVoicesLoaded ?: {}

    val latestIsVisibleParam = rememberUpdatedState(isVisible)
    val resolvedIsVisibleState = remember(isVisibleState) {
        isVisibleState ?: latestIsVisibleParam
    }
    var activeSubPage by rememberSaveable { mutableStateOf<SettingsSubPage?>(null) }
    var retainedSubPage by remember { mutableStateOf<SettingsSubPage?>(activeSubPage) }
    var showWebDavConfigSheet by rememberSaveable { mutableStateOf(false) }
    val catalogScrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    // Single continuous slide/reveal progress for Z=1 subpage overlay (0f = closed, 1f = fully open).
    // Keeping Z=0 (MainSettingsCatalog) permanently mounted eliminates ALL AnimatedContent
    // cold-start glass flashes and duplicate-catalog flicker during predictive back & edge swipes!
    val pushPopAnim = remember { Animatable(if (activeSubPage != null) 1f else 0f) }
    var pushPopJob by remember { mutableStateOf<Job?>(null) }

    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val settingsView = LocalView.current
    val screenCornerRadiusPx = remember(settingsView, density) {
        val sysPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            settingsView.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat()
        } else {
            null
        }
        sysPx?.takeIf { it > 4f } ?: with(density) { 36.dp.toPx() }
    }
    val cardOriginCornerPx = with(density) { 22.dp.toPx() }
    val cardBorderStrokePx = with(density) { 0.75.dp.toPx().coerceAtLeast(1f) }
    val settingsRootCoordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val catalogRootCoordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val cardCoordsMap = remember { HashMap<SettingsCardSlot, LayoutCoordinates>(4) }
    var activeOriginRect by remember { mutableStateOf<Rect?>(null) }

    fun resolveOriginRectInSettingsBox(subPage: SettingsSubPage?): Rect? {
        val target = subPage ?: return null
        val cardCoords = cardCoordsMap[target.originCardSlot()]?.takeIf { it.isAttached } ?: return null
        val catalogCoords = catalogRootCoordsHolder[0]?.takeIf { it.isAttached }
        // Measure card bounds in MainSettingsCatalog's LOCAL space (inside Z=0's depth scale) so
        // Z=0's 0.945x shrink while a subpage is open NEVER leaks into open/close originRect!
        val rect = if (catalogCoords != null) {
            catalogCoords.localBoundingBoxOf(cardCoords, clipBounds = false)
        } else {
            val rootPos = settingsRootCoordsHolder[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
            cardCoords.boundsInRoot().translate(-rootPos.x, -rootPos.y)
        }
        return rect.takeIf { it.width >= 8f && it.height >= 8f }
    }

    val catalogFrozenLayer = rememberGraphicsLayer()
    val originCardShellLayer = rememberGraphicsLayer()
    val originCardContentLayer = rememberGraphicsLayer()
    val subPageFrozenLayer = rememberGraphicsLayer()
    val morphContainerLayer = rememberGraphicsLayer()
    val heroMorphArtLayer = rememberGraphicsLayer()
    val heroMorphMaskLayer = rememberGraphicsLayer()
    val latestCatalogSnapshotKeyRef = remember { IntArray(1) }
    val catalogLayerState = remember {
        object {
            var recorded = false
            var recordedKey = 0
            var recordedHiddenSlot: SettingsCardSlot? = null
            var recordedSize = IntSize.Zero
        }
    }
    val originCardShellState = remember {
        object {
            var recorded = false
            var recordedKey = 0
            var recordedSlot: SettingsCardSlot? = null
            var recordedSize = IntSize.Zero
        }
    }
    val originCardContentState = remember {
        object {
            var recorded = false
            var recordedKey = 0
            var recordedSlot: SettingsCardSlot? = null
            var recordedSize = IntSize.Zero
        }
    }
    val subPageLayerState = remember {
        object {
            var recorded = false
            var recordedSubPage: SettingsSubPage? = null
            var recordedSize = IntSize.Zero
        }
    }
    var isOpeningSubPagePreparing by remember { mutableStateOf(false) }
    var isClosingSubPageCapturing by remember { mutableStateOf(false) }
    var isReversingCloseMidFlight by remember { mutableStateOf(false) }
    var captureContentSlot by remember { mutableStateOf<SettingsCardSlot?>(null) }

    fun popSubPageStandard() {
        if (activeSubPage == null && retainedSubPage == null) return
        pushPopJob?.cancel()
        isOpeningSubPagePreparing = false
        isReversingCloseMidFlight = false
        val closingTarget = activeSubPage ?: retainedSubPage
        resolveOriginRectInSettingsBox(closingTarget)?.let {
            activeOriginRect = it
        }
        val targetSlot = closingTarget?.originCardSlot()
        val useLiveClosePath = !isRobolectric &&
            activeOriginRect != null &&
            targetSlot != null &&
            targetSlot != SettingsCardSlot.TopHeroBanner
        val alreadyRecordedForTarget = !isRobolectric &&
            subPageLayerState.recorded &&
            subPageLayerState.recordedSubPage == closingTarget
        // Always invalidate cached card content & shell layers on close: once the open morph ends
        // Layer A/C unmount and HWUI (Android 16) can evict unreferenced Offscreen GraphicsLayers,
        // leaving UnifiedLowerSheet blank/black on close if not freshly re-recorded.
        if (!isRobolectric && targetSlot != null) {
            originCardContentState.recorded = false
            originCardShellState.recorded = false
        }
        isClosingSubPageCapturing = !isRobolectric && (
            if (useLiveClosePath) true else (!alreadyRecordedForTarget || targetSlot != null)
        )
        activeSubPage = null
        pushPopJob = scope.launch {
            if (!resolvedIsVisibleState.value) {
                isClosingSubPageCapturing = false
                pushPopAnim.snapTo(0f)
            } else {
                val useCardMorph = activeOriginRect != null && !isRobolectric
                if (useCardMorph) {
                    // Capture fresh foreground-only card content & glass shell on Frame 0 while live
                    // SubPage remains visible onscreen (live-close path never re-records subPageFrozenLayer,
                    // eliminating Android 16 HWUI Offscreen black-frame capture failures on close!).
                    val currentKey = latestCatalogSnapshotKeyRef[0]
                    val needRecaptureCard = targetSlot != null
                    val needRecaptureShell = targetSlot != null &&
                        targetSlot != SettingsCardSlot.TopHeroBanner
                    if (needRecaptureCard || needRecaptureShell || isClosingSubPageCapturing) {
                        if (needRecaptureCard) {
                            captureContentSlot = targetSlot
                        }
                        var capFrames = 0
                        while (capFrames < 4) {
                            withFrameNanos { }
                            capFrames++
                            val subReady = useLiveClosePath || !isClosingSubPageCapturing ||
                                (subPageLayerState.recorded && subPageLayerState.recordedSubPage == closingTarget)
                            val cardReady = !needRecaptureCard || (
                                originCardContentState.recorded &&
                                    originCardContentState.recordedSlot == targetSlot &&
                                    originCardContentState.recordedKey == currentKey
                                )
                            val shellReady = !needRecaptureShell || (
                                originCardShellState.recorded &&
                                    originCardShellState.recordedSlot == targetSlot &&
                                    originCardShellState.recordedKey == currentKey
                                )
                            if (subReady && cardReady && shellReady) break
                        }
                        withFrameNanos { }
                        captureContentSlot = null
                        isClosingSubPageCapturing = false
                    }
                    val startVel = minOf(pushPopAnim.velocity, HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY)
                    pushPopAnim.animateTo(
                        targetValue = 0f,
                        initialVelocity = startVel,
                        animationSpec = spring(
                            dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                            stiffness = HeroMotionSpec.CLOSE_X_STIFFNESS,
                            visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                        ),
                    )
                } else {
                    isClosingSubPageCapturing = false
                    pushPopAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = 340,
                            easing = TelegramEaseOutQuint,
                        ),
                    )
                }
            }
            if (activeSubPage == null) {
                isClosingSubPageCapturing = false
                retainedSubPage = null
                activeOriginRect = null
                captureContentSlot = null
                subPageLayerState.recorded = false
                subPageFrozenLayer.alpha = 1f
                subPageFrozenLayer.compositingStrategy = LayerCompositingStrategy.Auto
                originCardContentState.recorded = false
                originCardContentLayer.compositingStrategy = LayerCompositingStrategy.Auto
                originCardShellState.recorded = false
                originCardShellLayer.compositingStrategy = LayerCompositingStrategy.Auto
                onVisualStateChanged()
            }
        }
    }

    fun openSubPage(next: SettingsSubPage) {
        pushPopJob?.cancel()
        // Instant Apple-style mid-flight reversal when re-tapping the SAME card while it is closing:
        // reverse momentum smoothly from the current pushPopAnim.value right back to 1f with 0ms delay!
        val canReverseMidFlight = !isRobolectric &&
            retainedSubPage == next &&
            activeSubPage == null &&
            pushPopAnim.value > 0.01f &&
            activeOriginRect != null
        if (canReverseMidFlight) {
            isClosingSubPageCapturing = false
            isOpeningSubPagePreparing = false
            isReversingCloseMidFlight = next.originCardSlot() != SettingsCardSlot.TopHeroBanner
            captureContentSlot = null
            activeSubPage = next
            pushPopJob = scope.launch {
                val startVel = maxOf(pushPopAnim.velocity, HeroMotionSpec.OPEN_X_INITIAL_VELOCITY)
                pushPopAnim.animateTo(
                    targetValue = 1f,
                    initialVelocity = startVel,
                    animationSpec = spring(
                        dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                        stiffness = HeroMotionSpec.OPEN_X_STIFFNESS,
                        visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                    ),
                )
                isReversingCloseMidFlight = false
                subPageLayerState.recorded = false
                subPageFrozenLayer.alpha = 1f
                subPageFrozenLayer.compositingStrategy = LayerCompositingStrategy.Auto
                onVisualStateChanged()
            }
            return
        }
        isReversingCloseMidFlight = false
        isClosingSubPageCapturing = false
        subPageLayerState.recorded = false
        subPageLayerState.recordedSubPage = next
        originCardContentState.recorded = false
        originCardContentState.recordedSlot = next.originCardSlot()
        originCardShellState.recorded = false
        originCardShellState.recordedSlot = next.originCardSlot()
        activeOriginRect = resolveOriginRectInSettingsBox(next)
        retainedSubPage = next
        activeSubPage = next
        isOpeningSubPagePreparing = !isRobolectric
        captureContentSlot = if (!isRobolectric) next.originCardSlot() else null
        onTransitionRunningChanged(true)
        pushPopJob = scope.launch {
            pushPopAnim.snapTo(0f)
            // Frame 0: capture transparent foreground-only content (originCardContentLayer) in Z=0 +
            // one-shot fixed-size originCardShellLayer + compose & record Z=1 subPageFrozenLayer offscreen
            // (while Z=1 skips painting over Z=0 so the live card never blinks blank!).
            if (!isRobolectric) {
                val targetSlot = next.originCardSlot()
                val useLiveOpenPath = activeOriginRect != null && targetSlot != SettingsCardSlot.TopHeroBanner
                var prepFrames = 0
                while (prepFrames < 4) {
                    withFrameNanos { }
                    prepFrames++
                    val contentReady = originCardContentState.recorded && originCardContentState.recordedSlot == targetSlot
                    val shellReady = targetSlot == SettingsCardSlot.TopHeroBanner ||
                        (originCardShellState.recorded && originCardShellState.recordedSlot == targetSlot)
                    val subReady = useLiveOpenPath || (subPageLayerState.recorded && subPageLayerState.recordedSubPage == next)
                    if (contentReady && shellReady && subReady) break
                }
                // Release captureContentSlot ONLY AFTER card content + glass shell are recorded
                // so Z=0 hides the live card on the exact same frame live-morph paints them at t=0.0.
                captureContentSlot = null
                if (activeOriginRect != null) {
                    withFrameNanos { }
                }
            }
            isOpeningSubPagePreparing = false
            val useCardMorph = activeOriginRect != null && !isRobolectric
            if (useCardMorph) {
                pushPopAnim.animateTo(
                    targetValue = 1f,
                    initialVelocity = HeroMotionSpec.OPEN_X_INITIAL_VELOCITY,
                    animationSpec = spring(
                        dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                        stiffness = HeroMotionSpec.OPEN_X_STIFFNESS,
                        visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                    ),
                )
            } else {
                pushPopAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 340,
                        easing = TelegramEaseOutQuint,
                    ),
                )
            }
            subPageLayerState.recorded = false
            subPageFrozenLayer.alpha = 1f
            subPageFrozenLayer.compositingStrategy = LayerCompositingStrategy.Auto
            onVisualStateChanged()
        }
    }

    val subPageHidesMainTopBar by remember {
        derivedStateOf {
            retainedSubPage != null && (activeSubPage != null || pushPopAnim.value > 0.68f)
        }
    }
    LaunchedEffect(subPageHidesMainTopBar) {
        onSubPageActiveChanged(subPageHidesMainTopBar)
    }

    // Support direct shortcut from Tab 0 Online Comic Search ("书源管理") into Settings -> 书源与账号
    val homeSearchFlipHost = LocalHomeSearchFlipHost.current
    var consumedComicSourcesToken by remember {
        mutableIntStateOf(homeSearchFlipHost?.pendingOpenComicSourcesTokenState?.intValue ?: 0)
    }
    LaunchedEffect(homeSearchFlipHost) {
        val host = homeSearchFlipHost ?: return@LaunchedEffect
        snapshotFlow {
            host.pendingOpenComicSourcesTokenState.intValue to resolvedIsVisibleState.value
        }.collect { (token, visibleNow) ->
            if (visibleNow && token != consumedComicSourcesToken) {
                consumedComicSourcesToken = token
                delay(180L)
                if (resolvedIsVisibleState.value && activeSubPage != SettingsSubPage.ComicSources) {
                    openSubPage(SettingsSubPage.ComicSources)
                }
            }
        }
    }

    // 离开设置页（切去其它 Tab 或进阅读器）时自动归位到设置主页并通知宿主同步状态，
    // 防止宿主把 settingsSubPageOpenState 复位为 false 后，切回设置页时子页（如 WebDAV 同步）
    // 叠在「• 设置 | vX.Y.Z」顶栏与底栏下方导致卡死错位。
    LaunchedEffect(Unit) {
        var wasVisible = resolvedIsVisibleState.value
        snapshotFlow { resolvedIsVisibleState.value }
            .collect { visibleNow ->
                val hadOpenSubPageOrSheet = activeSubPage != null ||
                    retainedSubPage != null ||
                    showWebDavConfigSheet ||
                    isOpeningSubPagePreparing ||
                    isClosingSubPageCapturing ||
                    pushPopAnim.value > 0.001f
                if (!visibleNow && hadOpenSubPageOrSheet) {
                    pushPopJob?.cancel()
                    isOpeningSubPagePreparing = false
                    isClosingSubPageCapturing = false
                    isReversingCloseMidFlight = false
                    activeSubPage = null
                    retainedSubPage = null
                    activeOriginRect = null
                    captureContentSlot = null
                    subPageLayerState.recorded = false
                    originCardContentState.recorded = false
                    originCardContentLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    showWebDavConfigSheet = false
                    pushPopAnim.snapTo(0f)
                    onSubPageActiveChanged(false)
                    onVisualStateChanged()
                } else if (!visibleNow && wasVisible) {
                    onSubPageActiveChanged(false)
                } else if (visibleNow) {
                    onSubPageActiveChanged(activeSubPage != null)
                }
                wasVisible = visibleNow
            }
    }

    LaunchedEffect(syncFeedbackMessage) {
        if (!syncFeedbackMessage.isNullOrBlank()) {
            delay(4000L)
            onDismissSyncFeedback()
        }
    }

    LaunchedEffect(resolvedStorageFeedback) {
        if (!resolvedStorageFeedback.isNullOrBlank()) {
            delay(4000L)
            resolvedClearStorageFeedback()
        }
    }

    val settingsWindowSize = LocalWindowInfo.current.containerSize
    val settingsWindowWidthPx = settingsWindowSize.width.coerceAtLeast(1)
    val settingsWindowHeightPx = settingsWindowSize.height.coerceAtLeast(1)
    var settingsBoxWidthPx by remember { mutableIntStateOf(settingsWindowWidthPx) }
    var settingsBoxHeightPx by remember { mutableIntStateOf(settingsWindowHeightPx) }
    val catalogGlassEnv = remember { SettingsCatalogGlassEnv() }
    val morphCardOriginShape = remember { RoundedCornerShape(22.dp) }
    val sinkCornerShapesPool = remember { Array(49) { dp -> RoundedCornerShape(dp.dp) } }

    BackHandler(enabled = activeSubPage != null && !showWebDavConfigSheet) {
        popSubPageStandard()
    }

    // Publish Tab 3 (设置) callbacks & badge to the unified 4-tab SharedTopChromeHost
    val settingsVersionContext = LocalContext.current
    val appVersionName = remember(settingsVersionContext) {
        com.squartor.reader.resolveAppVersionName(settingsVersionContext)
    }
    val sharedTopChromeHost = LocalSharedTopChromeHost.current
    val latestOnToggleBrightness = rememberUpdatedState(onToggleBrightness)
    if (sharedTopChromeHost != null) {
        SideEffect {
            sharedTopChromeHost.tab3VersionBadge = "v$appVersionName"
            sharedTopChromeHost.tab3ButtonRevealProgress = themeRevealButtonProgress
            sharedTopChromeHost.tab3OnOpenAbout = null
            sharedTopChromeHost.tab3OnToggleBrightness = { origin -> latestOnToggleBrightness.value(origin) }
        }
        DisposableEffect(sharedTopChromeHost) {
            onDispose {
                sharedTopChromeHost.tab3OnOpenAbout = null
                sharedTopChromeHost.tab3OnToggleBrightness = null
            }
        }
    }

    // Pre-bake ONE shared resident SubPage glow backdrop while idle on Tab 3 so opening ANY subpage
    // skips full-screen FBO allocation, Gaussian blur, and Frame-1 notifyReadyIfBaked recomposition (0ms GPU)!
    val subPagePowerSave = LocalPowerSaveMode.current
    val subPageSurfaceMaterial = LocalSurfaceMaterialMode.current
    val residentStatusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val residentCutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val residentTopInset = maxOf(residentStatusTopInset, residentCutoutTopInset)
    val residentTopGlowHeightPx = with(density) { (residentTopInset + 166.dp).toPx().roundToInt() }
    val useResidentSubPagePreBlur = !isRobolectric &&
        !subPagePowerSave &&
        subPageSurfaceMaterial.usesRealtimeBackdrop &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val residentHeroPrimary = SettingsHeroTheme.primary
    val residentGlowSig = remember(
        palette.isLight,
        residentHeroPrimary.toArgb(),
        residentTopGlowHeightPx,
        subPageSurfaceMaterial.ordinal,
        (style.glassBlurLevel * 100f).roundToInt(),
    ) {
        settingsAtmosphereGlowSignature(
            isLight = palette.isLight,
            accentColor = residentHeroPrimary,
            topGlowHeightPx = residentTopGlowHeightPx,
            surfaceMaterial = subPageSurfaceMaterial,
            glassBlurLevel = style.glassBlurLevel,
        )
    }
    val residentSubPagePreBlur = com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop(
        enabled = useResidentSubPagePreBlur,
    )
    val residentSubPageCoordsState = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val residentSubPageSigState = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val residentSubPageHost = remember(residentSubPagePreBlur) {
        SettingsSharedSubPagePreBlurHost(
            preBlur = residentSubPagePreBlur,
            signatureState = residentSubPageSigState,
        )
    }
    DisposableEffect(residentSubPagePreBlur) {
        onDispose { residentSubPagePreBlur.releaseOffscreen() }
    }
    LaunchedEffect(useResidentSubPagePreBlur) {
        if (!useResidentSubPagePreBlur) {
            residentSubPagePreBlur.releaseOffscreen()
            residentSubPageSigState.longValue = 0L
        }
    }
    val residentFullBlurDp = remember(style.glassBlurLevel, subPageSurfaceMaterial) {
        com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(
            blurLevel = style.glassBlurLevel,
            material = subPageSurfaceMaterial,
            enableLiquidPreBlur = true,
        ).coerceAtLeast(if (subPageSurfaceMaterial == com.squartor.reader.model.SurfaceMaterialMode.frostedGlass) 2.6f else 0.75f)
    }
    val residentDsScale = remember(style.glassBlurLevel, subPageSurfaceMaterial) {
        com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(
            blurLevel = style.glassBlurLevel.coerceAtLeast(0.05f),
            material = subPageSurfaceMaterial,
            enableLiquidPreBlur = true,
            liquidPreBlurScale = 0.5f,
        )
    }
    var wasVisibleForPreBlur by remember { mutableStateOf(resolvedIsVisibleState.value) }
    var residentSubPageBakeToken by remember { mutableIntStateOf(0) }
    LaunchedEffect(useResidentSubPagePreBlur, resolvedIsVisibleState.value, residentGlowSig) {
        val visNow = resolvedIsVisibleState.value
        val justEnteredTab3 = visNow && !wasVisibleForPreBlur
        wasVisibleForPreBlur = visNow
        if (!useResidentSubPagePreBlur || !visNow || residentSubPageSigState.longValue == residentGlowSig) {
            return@LaunchedEffect
        }
        if (justEnteredTab3) {
            // Only defer during Tab 0/1/2 -> Tab 3 horizontal slide; on in-tab Light/Dark/blur
            // changes re-bake immediately so residentSubPagePreBlur is never stale!
            delay(380L)
        }
        // Increment monotonic token (unlike Boolean true->true no-op) to guarantee drawWithContent runs!
        residentSubPageBakeToken++
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                settingsRootCoordsHolder[0] = coords
                if (useResidentSubPagePreBlur && coords.isAttached) {
                    residentSubPageCoordsState.value = coords
                    residentSubPagePreBlur.attachSourceCoords(coords = coords)
                }
            }
            .onSizeChanged { sz ->
                if (sz.width > 0 && settingsBoxWidthPx != sz.width) {
                    settingsBoxWidthPx = sz.width
                }
                if (sz.height > 0 && settingsBoxHeightPx != sz.height) {
                    settingsBoxHeightPx = sz.height
                }
            }
            .drawWithContent {
                val bakeToken = residentSubPageBakeToken
                // Self-contained offscreen pre-bake directly from the cached atmosphere glow ImageBitmap:
                // NEVER relies on a transient Box(Modifier.glassBackdrop(...)) whose srcLayer gets
                // detached/cleared before HWUI rasterizes outputLayer (which caused muddy dark gray
                // Light-Mode glass cards & Back orb on every SubPage!).
                if (useResidentSubPagePreBlur &&
                    bakeToken > 0 &&
                    resolvedIsVisibleState.value &&
                    residentSubPageSigState.longValue != residentGlowSig &&
                    residentDsScale > 0.01f
                ) {
                    val permanentCoords = settingsRootCoordsHolder[0]?.takeIf { it.isAttached }
                        ?: residentSubPageCoordsState.value?.takeIf { it.isAttached }
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if (permanentCoords != null && wPx > 4 && hPx > 4) {
                        val glowBmp = SettingsAtmosphereGlowBitmapCache.getOrRender(
                            fullW = wPx,
                            fullH = hPx,
                            baseCanvas = iosSettingsCanvasBackground(palette),
                            accentColor = residentHeroPrimary,
                            isLight = palette.isLight,
                            topGlowHeightPx = residentTopGlowHeightPx,
                        )
                        residentSubPagePreBlur.bakeImageBitmap(
                            drawScope = this,
                            bitmap = glowBmp,
                            fullResBlurPx = residentFullBlurDp.dp.toPx(),
                            downsampleScale = residentDsScale,
                            sourceCoords = permanentCoords,
                            contentSignature = residentGlowSig,
                        )
                        if (residentSubPagePreBlur.hasBaked) {
                            residentSubPagePreBlur.notifyReadyIfBaked()
                            residentSubPageSigState.longValue = residentGlowSig
                        }
                    }
                }
                this@drawWithContent.drawContent()
            },
    ) {

        val fullWidthPx = settingsBoxWidthPx.toFloat().coerceAtLeast(1f)
        val shadowWidthDp = 16.dp
        val shadowWidthPx = with(density) { shadowWidthDp.toPx() }
        val useSettingsSheetBackdrop = !subPagePowerSave &&
            subPageSurfaceMaterial.usesRealtimeBackdrop &&
            showWebDavConfigSheet
        val settingsModalSheetBackdrop = rememberGlassBackdrop()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (useSettingsSheetBackdrop) Modifier.glassBackdrop(settingsModalSheetBackdrop) else Modifier),
        ) {
            val isSubPageTransitionRunning by remember {
                derivedStateOf { pushPopAnim.isRunning }
            }
            val isCatalogOccluded by remember {
                derivedStateOf {
                    retainedSubPage != null &&
                        activeSubPage != null &&
                        pushPopAnim.value >= 0.996f
                }
            }
            val shadowVisible by remember {
                derivedStateOf {
                    retainedSubPage != null &&
                        pushPopAnim.value > 0.01f &&
                        pushPopAnim.value < 0.99f
                }
            }
            val edgeShadowBrush = remember(palette.isLight) {
                Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = if (palette.isLight) 0.10f else 0.34f),
                    ),
                )
            }

            var prevSubPageTransitionRunning by remember { mutableStateOf(isSubPageTransitionRunning) }
            LaunchedEffect(isSubPageTransitionRunning) {
                onTransitionRunningChanged(isSubPageTransitionRunning)
                val finishedNow = prevSubPageTransitionRunning && !isSubPageTransitionRunning
                prevSubPageTransitionRunning = isSubPageTransitionRunning
                if (finishedNow) {
                    onVisualStateChanged()
                }
            }

            // Z=0: Permanently mounted MainSettingsCatalog. While ANY subpage is mounted/animating,
            // freeze Z=0 into a single offscreen GraphicsLayer (0.05ms GPU quad blit instead of
            // re-running 7 Vitro/Kyant0 backdrops every frame behind the sliding/shrinking subpage!),
            // automatically re-recording once if settings/theme changed inside the subpage.
            val catalogVisibleNow = !isCatalogOccluded
            val catalogSnapshotKey = remember(
                style,
                cloudSync,
                storageStats,
                resolvedBooks.size,
                resolvedTtsSettings,
                palette,
                isSyncing,
                catalogScrollState.value,
            ) {
                var h = style.hashCode()
                h = 31 * h + cloudSync.hashCode()
                h = 31 * h + storageStats.hashCode()
                h = 31 * h + resolvedBooks.size
                h = 31 * h + resolvedTtsSettings.hashCode()
                h = 31 * h + palette.hashCode()
                h = 31 * h + if (isSyncing) 1 else 0
                h = 31 * h + catalogScrollState.value
                h
            }
            latestCatalogSnapshotKeyRef[0] = catalogSnapshotKey
            val useCardContainerTransform = activeOriginRect != null && !isRobolectric
            val hiddenCardSlotForMorph = if (
                useCardContainerTransform &&
                retainedSubPage != null &&
                captureContentSlot == null &&
                !isClosingSubPageCapturing
            ) {
                retainedSubPage?.originCardSlot()
            } else {
                null
            }
            val freezeCatalogDuringSubPage = retainedSubPage != null && !isRobolectric && captureContentSlot == null
            val morphBackdropFill = remember(palette.isLight, palette.background) {
                if (palette.isLight) lerpColor(palette.background, Color(0xFF141820), 0.12f) else Color.Black
            }
            val subPageCanvasBg = remember(palette) { iosSettingsCanvasBackground(palette) }
            // Keep backdrop fill permanently mounted (alpha=0f when idle -> 0ms HWUI cost) so Z=0
            // never shifts sibling index inside the root Box when a subpage mounts/unmounts.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val showFill = useCardContainerTransform &&
                            retainedSubPage != null &&
                            catalogVisibleNow &&
                            pushPopAnim.value > 0.002f
                        alpha = if (showFill) 1f else 0f
                    }
                    .background(morphBackdropFill),
            )
            val useFrozenCatalogSibling = freezeCatalogDuringSubPage && catalogVisibleNow
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (activeSubPage != null) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        // Keep live MainSettingsCatalog at static identity transform during frozen transitions!
                        // Animating scale/clip on the empty sibling Box below stops 65x onGloballyPositioned ->
                        // SinglePassAgslLiquidGlass.coordsVersion++ re-flushes AND 195ms of semantics tree diffing!
                        alpha = if (catalogVisibleNow) 1f else 0f
                        if (!useFrozenCatalogSibling && retainedSubPage != null && catalogVisibleNow && !useCardContainerTransform) {
                            translationX = -fullWidthPx * 0.28f * pushPopAnim.value.coerceIn(0f, 1f)
                        } else {
                            translationX = 0f
                        }
                        scaleX = 1f
                        scaleY = 1f
                        clip = false
                    }
                    .drawWithContent {
                        // CRITICAL: NEVER read pushPopAnim.value or mutate catalogFrozenLayer properties here!
                        if (!catalogVisibleNow) return@drawWithContent
                        if (freezeCatalogDuringSubPage) {
                            val sizeInt = IntSize(size.width.roundToInt(), size.height.roundToInt())
                            if (sizeInt.width > 0 && sizeInt.height > 0) {
                                if (!catalogLayerState.recorded ||
                                    catalogLayerState.recordedKey != catalogSnapshotKey ||
                                    catalogLayerState.recordedHiddenSlot != hiddenCardSlotForMorph ||
                                    catalogLayerState.recordedSize != sizeInt
                                ) {
                                    catalogFrozenLayer.clip = false
                                    catalogFrozenLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                    catalogFrozenLayer.record(size = sizeInt) {
                                        this@drawWithContent.drawContent()
                                    }
                                    catalogLayerState.recorded = true
                                    catalogLayerState.recordedKey = catalogSnapshotKey
                                    catalogLayerState.recordedHiddenSlot = hiddenCardSlotForMorph
                                    catalogLayerState.recordedSize = sizeInt
                                }
                                // Painted onscreen by the zero-child GPU sibling Box below.
                                return@drawWithContent
                            } else {
                                drawContent()
                            }
                        } else {
                            if (catalogLayerState.recorded && retainedSubPage == null) {
                                catalogLayerState.recorded = false
                                catalogLayerState.recordedHiddenSlot = null
                                catalogFrozenLayer.compositingStrategy = LayerCompositingStrategy.Auto
                            }
                            drawContent()
                        }
                    },
            ) {
                MainSettingsCatalog(
                    style = style,
                    cloudSync = cloudSync,
                    storageStats = storageStats,
                    bookCount = resolvedBooks.size,
                    ttsSettings = resolvedTtsSettings,
                    palette = palette,
                    isSyncing = isSyncing,
                    scrollState = catalogScrollState,
                    showFloatingChrome = sharedTopChromeHost == null && activeSubPage == null,
                    sharedBackdrop = sharedBackdrop,
                    catalogGlassEnv = catalogGlassEnv,
                    isVisible = isVisible && (catalogVisibleNow || retainedSubPage != null),
                    isVisibleState = isVisibleState,
                    hiddenCardSlot = hiddenCardSlotForMorph,
                    captureCardSlot = captureContentSlot,
                    onCaptureCardContent = { slot, drawScope ->
                        val sz = IntSize(
                            drawScope.size.width.roundToInt().coerceAtLeast(1),
                            drawScope.size.height.roundToInt().coerceAtLeast(1),
                        )
                        if (!originCardContentState.recorded ||
                            originCardContentState.recordedKey != catalogSnapshotKey ||
                            originCardContentState.recordedSlot != slot ||
                            originCardContentState.recordedSize != sz
                        ) {
                            originCardContentLayer.alpha = 1f
                            originCardContentLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            with(drawScope) {
                                originCardContentLayer.record(size = sz) {
                                    drawScope.drawContent()
                                }
                            }
                            originCardContentState.recorded = true
                            originCardContentState.recordedKey = catalogSnapshotKey
                            originCardContentState.recordedSlot = slot
                            originCardContentState.recordedSize = sz
                        }
                    },
                    onOpenSubPage = { next ->
                        if (activeSubPage == null && resolvedIsVisibleState.value) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            openSubPage(next)
                        }
                    },
                    onCatalogCoordsChanged = { coords ->
                        if (coords.isAttached) {
                            catalogRootCoordsHolder[0] = coords
                        }
                    },
                    onCardBoundsChanged = { slot, coords ->
                        if (coords.isAttached) {
                            cardCoordsMap[slot] = coords
                        }
                    },
                    onOpenWebDavConfig = { showWebDavConfigSheet = true },
                    onSyncNow = onSyncUpload,
                    onSetKeepScreenOn = resolvedSetKeepScreenOn,
                    onSetTrackReadingStats = resolvedSetTrackReadingStats,
                )
            }

            // Pure GPU-property sibling player for frozen Z=0 catalog (zero semantic children, zero
            // onGloballyPositioned cascades, zero SinglePassAgslLiquidGlass coordsVersion churn!).
            if (useFrozenCatalogSibling) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (size.width <= 1f || size.height <= 1f) {
                                alpha = 0f
                                clip = false
                                return@graphicsLayer
                            }
                            val t = pushPopAnim.value.coerceIn(0f, 1f)
                            if (useCardContainerTransform) {
                                val depth = settingsMorphSmooth01(t)
                                val s = 1f - 0.055f * depth
                                scaleX = s
                                scaleY = s
                                translationX = 0f
                                val sinkCornerPx = (screenCornerRadiusPx * settingsMorphSmooth01((t / 0.30f).coerceIn(0f, 1f)))
                                    .coerceIn(0f, minOf(size.width, size.height) * 0.25f)
                                val cornerDpInt = with(density) {
                                    sinkCornerPx.toDp().value.roundToInt().coerceIn(0, 48)
                                }
                                shape = sinkCornerShapesPool[cornerDpInt]
                                clip = cornerDpInt > 0
                            } else {
                                scaleX = 1f
                                scaleY = 1f
                                translationX = -fullWidthPx * 0.28f * t
                                clip = false
                            }
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        }
                        .drawBehind {
                            drawLayer(catalogFrozenLayer)
                        },
                )
            }

            // Soft dim scrim over Z=0 while Z=1 is expanding/collapsing
            if (retainedSubPage != null && catalogVisibleNow) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val base = if (useCardContainerTransform) {
                                if (palette.isLight) 0.14f else 0.42f
                            } else {
                                if (palette.isLight) 0.08f else 0.28f
                            }
                            val scrimAlpha = base * settingsMorphSmooth01(pushPopAnim.value.coerceIn(0f, 1f))
                            if (scrimAlpha > 0.002f) {
                                drawRect(Color.Black.copy(alpha = scrimAlpha))
                            }
                        },
                )
            }

            if (shadowVisible && !useCardContainerTransform) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(shadowWidthDp)
                        .graphicsLayer {
                            val subLeft = fullWidthPx * (1f - pushPopAnim.value.coerceIn(0f, 1f))
                            translationX = subLeft - shadowWidthPx
                            alpha = (1f - (subLeft / fullWidthPx).coerceIn(0f, 1f))
                        }
                        .background(edgeShadowBrush),
                )
            }

            // Z=1: Dedicated SubPage overlay layer driven by Apple Card Container-Transform (matching Annotation Card Hero)
            val activeOverlaySubPage = retainedSubPage
            if (activeOverlaySubPage != null) {
                // Freeze Z=1 into a single offscreen GPU quad during ALL open AND close transitions
                // (including Storage, whose 3D cylinder drop defers cleanly until expand settles!) for locked 144Hz.
                val freezeSubPageForTransition = !isRobolectric && (
                    activeSubPage == null ||
                        isOpeningSubPagePreparing ||
                        pushPopAnim.isRunning
                    )
                val isSubPageTransitionSettled = activeSubPage != null &&
                    !isOpeningSubPagePreparing &&
                    !pushPopAnim.isRunning &&
                    pushPopAnim.value >= 0.996f
                val morphOrigin = activeOriginRect
                val suppressAboutCanopy = useCardContainerTransform &&
                    activeOverlaySubPage == SettingsSubPage.About &&
                    activeOverlaySubPage.originCardSlot() == SettingsCardSlot.TopHeroBanner &&
                    freezeSubPageForTransition &&
                    morphOrigin != null
                CompositionLocalProvider(
                    LocalSettingsSharedSubPagePreBlur provides residentSubPageHost,
                    LocalSettingsSubPageTransitionSettled provides isSubPageTransitionSettled,
                    LocalSuppressAboutHeroCanopy provides suppressAboutCanopy,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Layer A (One-Shot Fixed-Size Offscreen Glass Shell Recorder):
                        // Renders the EXACT live ios27GlassSurface ONCE at fixed originRect size (oW x oH,
                        // RoundedCornerShape(0.dp) -> zero transparent corners) into originCardShellLayer.
                        // Kept mounted while freezeSubPageForTransition == true so SinglePassAgslLiquidGlass
                        // layers stay alive until HWUI rasterizes originCardShellLayer, while costing 0.00ms
                        // (0 layout passes, 0 FBO reallocations, 0 AGSL re-runs!) on every animation frame!
                        val activeMorphSlot = activeOverlaySubPage.originCardSlot()
                        if (useCardContainerTransform &&
                            freezeSubPageForTransition &&
                            morphOrigin != null &&
                            activeMorphSlot != SettingsCardSlot.TopHeroBanner
                        ) {
                            val wFull = settingsBoxWidthPx.toFloat().coerceAtLeast(1f)
                            val hFull = settingsBoxHeightPx.toFloat().coerceAtLeast(1f)
                            val o = clampMorphBounds(morphOrigin, wFull, hFull)
                            val oLeft = o.left
                            val oTop = o.top
                            val oRight = o.right
                            val oBottom = o.bottom
                            val fixedOriginW = (oRight - oLeft).roundToInt().coerceAtLeast(8)
                            val fixedOriginH = (oBottom - oTop).roundToInt().coerceAtLeast(8)
                            val fixedSampleRect = remember(oLeft, oTop, oRight, oBottom) {
                                Rect(left = oLeft, top = oTop, right = oRight, bottom = oBottom)
                            }
                            CompositionLocalProvider(
                                LocalVitroBackdrop provides catalogGlassEnv.backdrop,
                                com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops provides catalogGlassEnv.preBlurredBackdrops,
                                com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers provides catalogGlassEnv.preBlurredLayers,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .layout { measurable, _ ->
                                            val placeable = measurable.measure(Constraints.fixed(fixedOriginW, fixedOriginH))
                                            layout(fixedOriginW, fixedOriginH) {
                                                placeable.place(0, 0)
                                            }
                                        }
                                        .drawWithContent {
                                            val sz = IntSize(fixedOriginW, fixedOriginH)
                                            if (!originCardShellState.recorded ||
                                                originCardShellState.recordedKey != catalogSnapshotKey ||
                                                originCardShellState.recordedSlot != activeMorphSlot ||
                                                originCardShellState.recordedSize != sz
                                            ) {
                                                originCardShellLayer.alpha = 1f
                                                originCardShellLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                                originCardShellLayer.record(size = sz) {
                                                    drawRect(
                                                        if (palette.isLight) {
                                                            Color(0xFFF5F6FA)
                                                        } else {
                                                            lerpColor(subPageCanvasBg, Color.White, 0.085f)
                                                        },
                                                    )
                                                    this@drawWithContent.drawContent()
                                                }
                                                originCardShellState.recorded = true
                                                originCardShellState.recordedKey = catalogSnapshotKey
                                                originCardShellState.recordedSlot = activeMorphSlot
                                                originCardShellState.recordedSize = sz
                                            }
                                            // Do NOT draw onscreen here; Layer B draws originCardShellLayer
                                            // clipped strictly to morphClipPath with zero per-frame FBO churn!
                                        }
                                        .ios27GlassSurface(
                                            shape = morphCardOriginShape,
                                            palette = palette,
                                            style = style,
                                            variant = Ios27GlassVariant.Card,
                                            backdrop = catalogGlassEnv.backdrop,
                                            tintOverride = Color.Transparent,
                                            isInteractive = false,
                                            isHidden = false,
                                            showRim = false,
                                            showFingerHighlight = false,
                                            backdropSampleRectProvider = { _ -> fixedSampleRect },
                                        ),
                                )
                            }
                        }

                        // Layer B: Unified live GPU-transformed SubPage for BOTH Open AND Close on all regular
                        // Settings cards (zero subPageFrozenLayer Offscreen recording -> mathematically immune
                        // to Android 16 HWUI Offscreen blank #07080D captures on both open & close!).
                        val useFastPropertyMorph = useCardContainerTransform &&
                            freezeSubPageForTransition &&
                            morphOrigin != null &&
                            activeMorphSlot != SettingsCardSlot.TopHeroBanner
                        val useLiveCloseMorph = useFastPropertyMorph
                        val isOpenPrepHidingLive = useLiveCloseMorph &&
                            activeSubPage != null &&
                            !isReversingCloseMidFlight &&
                            (isOpeningSubPagePreparing || captureContentSlot != null)
                        val liveCloseMorphActive = useLiveCloseMorph &&
                            captureContentSlot == null &&
                            !isClosingSubPageCapturing &&
                            !isOpenPrepHidingLive
                        val closeShellBackingColor = if (palette.isLight) {
                            Color(0xFFF5F6FA)
                        } else {
                            lerpColor(subPageCanvasBg, Color.White, 0.085f)
                        }

                        // Live-morph backing + frozen glass shell strictly behind live Layer B
                        if (liveCloseMorphActive) {
                            val activeSlot = activeMorphSlot
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (size.width <= 1f || size.height <= 1f) {
                                            alpha = 0f
                                            clip = false
                                            return@graphicsLayer
                                        }
                                        val w = size.width
                                        val h = size.height
                                        val t = pushPopAnim.value.coerceIn(0f, 1f)
                                        val o = clampMorphBounds(morphOrigin, w, h)
                                        val curLeft = o.left * (1f - t)
                                        val curTop = o.top * (1f - t)
                                        val curRight = o.right + (w - o.right) * t
                                        val curBottom = o.bottom + (h - o.bottom) * t
                                        val curW = (curRight - curLeft).coerceAtLeast(1f)
                                        val curH = (curBottom - curTop).coerceAtLeast(1f)
                                        val curCorner = (cardOriginCornerPx + (screenCornerRadiusPx - cardOriginCornerPx) * settingsMorphSmooth01(t))
                                            .coerceIn(0f, minOf(curW, curH) * 0.5f)
                                        shape = MorphRectOutlineShape(curLeft, curTop, curRight, curBottom, curCorner)
                                        clip = true
                                    }
                                    .background(closeShellBackingColor),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            if (size.width <= 1f || size.height <= 1f) {
                                                alpha = 0f
                                                return@graphicsLayer
                                            }
                                            val w = size.width
                                            val h = size.height
                                            val t = pushPopAnim.value.coerceIn(0f, 1f)
                                            val isClosingNow = activeSubPage == null
                                            val subAlpha = if (!isClosingNow) {
                                                settingsMorphSmooth01(((t - 0.06f) / 0.20f).coerceIn(0f, 1f))
                                            } else {
                                                settingsMorphSmooth01(((t - 0.18f) / 0.42f).coerceIn(0f, 1f))
                                            }
                                            val o = clampMorphBounds(morphOrigin, w, h)
                                            val curLeft = o.left * (1f - t)
                                            val curTop = o.top * (1f - t)
                                            val curW = ((o.right + (w - o.right) * t) - curLeft).coerceAtLeast(1f)
                                            val curH = ((o.bottom + (h - o.bottom) * t) - curTop).coerceAtLeast(1f)
                                            val recSize = originCardShellState.recordedSize
                                            val shellW = recSize.width.toFloat().coerceAtLeast(1f)
                                            val shellH = recSize.height.toFloat().coerceAtLeast(1f)
                                            transformOrigin = TransformOrigin(0f, 0f)
                                            translationX = curLeft
                                            translationY = curTop
                                            scaleX = (curW / shellW).coerceAtLeast(0.05f)
                                            scaleY = (curH / shellH).coerceAtLeast(0.05f)
                                            val shellReady = originCardShellState.recorded && originCardShellState.recordedSlot == activeSlot
                                            alpha = if (subAlpha < 0.996f && shellReady) 1f else 0f
                                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                        }
                                        .drawBehind {
                                            drawLayer(originCardShellLayer)
                                        },
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (isOpenPrepHidingLive) {
                                        alpha = 0f
                                        clip = false
                                        translationX = 0f
                                    } else if (liveCloseMorphActive) {
                                        if (size.width <= 1f || size.height <= 1f) {
                                            alpha = 0f
                                            clip = false
                                            return@graphicsLayer
                                        }
                                        val w = size.width
                                        val h = size.height
                                        val t = pushPopAnim.value.coerceIn(0f, 1f)
                                        val o = clampMorphBounds(morphOrigin, w, h)
                                        val curLeft = o.left * (1f - t)
                                        val curTop = o.top * (1f - t)
                                        val curRight = o.right + (w - o.right) * t
                                        val curBottom = o.bottom + (h - o.bottom) * t
                                        val curW = (curRight - curLeft).coerceAtLeast(1f)
                                        val curH = (curBottom - curTop).coerceAtLeast(1f)
                                        val curCorner = (cardOriginCornerPx + (screenCornerRadiusPx - cardOriginCornerPx) * settingsMorphSmooth01(t))
                                            .coerceIn(0f, minOf(curW, curH) * 0.5f)
                                        alpha = 1f
                                        translationX = 0f
                                        shape = MorphRectOutlineShape(curLeft, curTop, curRight, curBottom, curCorner)
                                        clip = true
                                    } else {
                                        alpha = 1f
                                        clip = false
                                        if (!useCardContainerTransform) {
                                            translationX = size.width * (1f - pushPopAnim.value.coerceIn(0f, 1f))
                                        } else {
                                            translationX = 0f
                                        }
                                    }
                                }
                                .then(
                                    if (useCardContainerTransform && freezeSubPageForTransition && morphOrigin != null && !useLiveCloseMorph) {
                                        Modifier
                                    } else if (liveCloseMorphActive || isOpenPrepHidingLive) {
                                        Modifier
                                    } else {
                                        Modifier.background(subPageCanvasBg)
                                    },
                                )
                                .drawWithContent {
                                    if (useLiveCloseMorph) {
                                        drawContent()
                                    } else if (freezeSubPageForTransition) {
                                        val sizeInt = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                        if (sizeInt.width > 0 && sizeInt.height > 0) {
                                            if (!subPageLayerState.recorded ||
                                                subPageLayerState.recordedSubPage != activeOverlaySubPage ||
                                                subPageLayerState.recordedSize != sizeInt
                                            ) {
                                                subPageFrozenLayer.alpha = 1f
                                                subPageFrozenLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                                subPageFrozenLayer.record(size = sizeInt) {
                                                    if (!suppressAboutCanopy) {
                                                        drawRect(subPageCanvasBg)
                                                    }
                                                    this@drawWithContent.drawContent()
                                                }
                                                subPageLayerState.recorded = true
                                                subPageLayerState.recordedSubPage = activeOverlaySubPage
                                                subPageLayerState.recordedSize = sizeInt
                                            }
                                            if (useFastPropertyMorph) {
                                                return@drawWithContent
                                            }
                                            if (useCardContainerTransform && morphOrigin != null) {
                                                // Frame 0 offscreen prep: keep Z=0's live card cleanly visible while
                                                // originCardContentLayer and subPageFrozenLayer finish recording.
                                                val activeSlot = activeOverlaySubPage.originCardSlot()
                                                if (isOpeningSubPagePreparing && (
                                                        captureContentSlot != null ||
                                                            !originCardContentState.recorded ||
                                                            (activeSlot != SettingsCardSlot.TopHeroBanner && !originCardShellState.recorded)
                                                        )
                                                ) {
                                                    return@drawWithContent
                                                }
                                                val w = size.width.coerceAtLeast(1f)
                                                val h = size.height.coerceAtLeast(1f)
                                                val t = pushPopAnim.value.coerceIn(0f, 1f)
                                                val isClosingNow = activeSubPage == null
                                                val o = clampMorphBounds(morphOrigin, w, h)
                                                val oLeft = o.left
                                                val oTop = o.top
                                                val oRight = o.right
                                                val oBottom = o.bottom

                                                val curLeft = oLeft * (1f - t)
                                                val curTop = oTop * (1f - t)
                                                val curRight = oRight + (w - oRight) * t
                                                val curBottom = oBottom + (h - oBottom) * t
                                                val curW = (curRight - curLeft).coerceAtLeast(1f)
                                                val curH = (curBottom - curTop).coerceAtLeast(1f)
                                                val curCorner = (cardOriginCornerPx + (screenCornerRadiusPx - cardOriginCornerPx) * settingsMorphSmooth01(t))
                                                    .coerceIn(0f, minOf(curW, curH) * 0.5f)

                                                // Tightened overlapping crossfade (zero blank valley + finishes while compact,
                                                // cutting full-screen dual-layer alpha overdraw to <60ms so 80%+ of motion locks 144Hz):
                                                // open: card 0.02..0.18 out while subpage 0.06..0.24 in;
                                                // close: subpage 0.76..0.30 out while card 0.56..0.12 in.
                                                val subAlpha = if (!isClosingNow) {
                                                    settingsMorphSmooth01(((t - 0.06f) / 0.18f).coerceIn(0f, 1f))
                                                } else {
                                                    settingsMorphSmooth01(((t - 0.30f) / 0.46f).coerceIn(0f, 1f))
                                                }
                                                val cardAlpha = if (!isClosingNow) {
                                                    1f - settingsMorphSmooth01(((t - 0.02f) / 0.16f).coerceIn(0f, 1f))
                                                } else {
                                                    1f - settingsMorphSmooth01(((t - 0.12f) / 0.44f).coerceIn(0f, 1f))
                                                }

                                                // Force HWUI to rasterize & upload subPageFrozenLayer on Frame-1 prep
                                                // BEFORE pushPopAnim starts (eliminates 12.8ms mid-flight stall at t=0.10!).
                                                val forcePreRasterSubPage = isOpeningSubPagePreparing &&
                                                    captureContentSlot == null &&
                                                    subPageLayerState.recorded

                                                // Native HWUI hardware analytical RRect outline clip (Auto strategy = 0 extra FBO,
                                                // 0 SkPath AA stencil mask pass across 1080x2400 pixels on every frame!).
                                                morphContainerLayer.compositingStrategy = LayerCompositingStrategy.Auto
                                                morphContainerLayer.clip = true
                                                morphContainerLayer.setRoundRectOutline(
                                                    topLeft = Offset(curLeft, curTop),
                                                    size = Size(curW, curH),
                                                    cornerRadius = curCorner,
                                                )
                                                if (activeSlot == SettingsCardSlot.TopHeroBanner) {
                                                        // True Real-Blur One-Shot ("一镜到底") Shared Hero Artwork Morph:
                                                        // - Single Hero artwork layer (ZERO double-exposure ghosting!)
                                                        // - heroH = curH.coerceAtMost(canopyHeightPx) (ZERO black flap on open/close!)
                                                        // - Native hardware GPU BlurEffect(0.dp -> 10.dp) + progressive atmospheric veil
                                                        // - True BlendMode.DstIn C2 smootherstep bottom dissolve (alpha = 0.000 at bottom, ZERO razor edge!)
                                                        // - Transparent AboutSubPage foreground UI (icon + SQuartor + 3 cards) composited cleanly ON TOP!
                                                        val smoothT = settingsMorphSmooth01(t)
                                                        val heroGlowBmp = if (smoothT > 0.004f) {
                                                            SettingsAtmosphereGlowBitmapCache.getOrRender(
                                                                fullW = w.roundToInt().coerceAtLeast(2),
                                                                fullH = h.roundToInt().coerceAtLeast(2),
                                                                baseCanvas = subPageCanvasBg,
                                                                accentColor = residentHeroPrimary,
                                                                isLight = palette.isLight,
                                                                topGlowHeightPx = residentTopGlowHeightPx,
                                                            )
                                                        } else {
                                                            null
                                                        }
                                                        val canopyHeightPx = with(density) {
                                                            (h.toDp() * 0.41f).coerceIn(270.dp, 360.dp).toPx()
                                                        }
                                                        val heroH = curH.coerceAtMost(canopyHeightPx).coerceAtLeast(1f)
                                                        val heroWInt = curW.roundToInt().coerceAtLeast(1)
                                                        val heroHInt = heroH.roundToInt().coerceAtLeast(1)
                                                        val blurProgress = smoothT
                                                        val blurPx = with(density) { 10.dp.toPx() } * blurProgress
                                                        val veilColor = if (palette.isLight) Color(0xFFFFF8FA) else Color(0xFF150E1B)
                                                        val targetVeilAlpha = if (palette.isLight) 0.34f else 0.54f

                                                        // 1. Single continuously-blurring Hero artwork layer (real GPU BlurEffect + true DstIn bottom dissolve)
                                                        val heroBmp = SettingsHeroBitmapCache.get(R.drawable.settings_hero)
                                                        if (heroBmp != null && heroBmp.width > 0 && heroBmp.height > 0) {
                                                            val bw = heroBmp.width.toFloat()
                                                            val bh = heroBmp.height.toFloat()
                                                            val cropScale = maxOf(curW / bw, heroH / bh).coerceAtLeast(0.001f)
                                                            val visSrcW = (curW / cropScale).coerceIn(1f, bw)
                                                            val visSrcH = (heroH / cropScale).coerceIn(1f, bh)
                                                            val srcX = ((bw - visSrcW) * 0.63f).roundToInt().coerceIn(0, heroBmp.width - 1)
                                                            val srcY = ((bh - visSrcH) * 0.39f).roundToInt().coerceIn(0, heroBmp.height - 1)
                                                            val srcW = visSrcW.roundToInt().coerceIn(1, heroBmp.width - srcX)
                                                            val srcH = visSrcH.roundToInt().coerceIn(1, heroBmp.height - srcY)

                                                            heroMorphArtLayer.alpha = 1f
                                                            heroMorphArtLayer.renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurPx >= 0.5f) {
                                                                BlurEffect(blurPx, blurPx, TileMode.Clamp)
                                                            } else {
                                                                null
                                                            }
                                                            heroMorphArtLayer.record(size = IntSize(heroWInt, heroHInt)) {
                                                                drawImage(
                                                                    image = heroBmp,
                                                                    srcOffset = androidx.compose.ui.unit.IntOffset(srcX, srcY),
                                                                    srcSize = IntSize(srcW, srcH),
                                                                    dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                                                                    dstSize = IntSize(heroWInt, heroHInt),
                                                                    filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                                                                )
                                                                val veilA = targetVeilAlpha * blurProgress
                                                                if (veilA > 0.004f) {
                                                                    drawRect(color = veilColor.copy(alpha = veilA))
                                                                }
                                                            }

                                                            val overhangPx = (curH - heroH).coerceAtLeast(0f)
                                                            if (overhangPx > 0.5f) {
                                                                val dissolveProgress = settingsMorphSmooth01(
                                                                    (overhangPx / (h - canopyHeightPx).coerceAtLeast(1f) * 2.2f).coerceIn(0f, 1f),
                                                                )
                                                                val fadeStart = 0.96f + (0.25f - 0.96f) * dissolveProgress
                                                                val fadeEnd = 0.99f
                                                                val maskStops = Array(14) { idx ->
                                                                    when (idx) {
                                                                        0 -> 0f to Color.Black
                                                                        13 -> 1f to Color.Transparent
                                                                        else -> {
                                                                            val u = (idx - 1).toFloat() / 11f
                                                                            val s = u * u * u * (u * (u * 6f - 15f) + 10f)
                                                                            val pos = fadeStart + (fadeEnd - fadeStart) * u
                                                                            pos to Color.Black.copy(alpha = (1f - s).coerceIn(0f, 1f))
                                                                        }
                                                                    }
                                                                }
                                                                heroMorphMaskLayer.alpha = 1f
                                                                heroMorphMaskLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                                                heroMorphMaskLayer.record(size = IntSize(heroWInt, heroHInt)) {
                                                                    drawLayer(heroMorphArtLayer)
                                                                    drawRect(
                                                                        brush = Brush.verticalGradient(colorStops = maskStops),
                                                                        blendMode = BlendMode.DstIn,
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        val heroReadyArt = heroBmp != null && heroBmp.width > 0 && heroBmp.height > 0
                                                        val heroUseMask = heroReadyArt && (curH - heroH) > 0.5f
                                                        morphContainerLayer.record(size = sizeInt) {
                                                            if (forcePreRasterSubPage) {
                                                                subPageFrozenLayer.alpha = 0.004f
                                                                drawLayer(subPageFrozenLayer)
                                                            }
                                                            drawRect(
                                                                color = subPageCanvasBg,
                                                                topLeft = Offset(curLeft, curTop),
                                                                size = Size(curW, curH),
                                                            )
                                                            heroGlowBmp?.let { glowBmp ->
                                                                drawImage(
                                                                    image = glowBmp,
                                                                    dstOffset = androidx.compose.ui.unit.IntOffset(curLeft.roundToInt(), curTop.roundToInt()),
                                                                    dstSize = IntSize(curW.roundToInt().coerceAtLeast(1), curH.roundToInt().coerceAtLeast(1)),
                                                                    alpha = smoothT,
                                                                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                                                                )
                                                            }
                                                            if (heroReadyArt) {
                                                                translate(left = curLeft, top = curTop) {
                                                                    drawLayer(if (heroUseMask) heroMorphMaskLayer else heroMorphArtLayer)
                                                                }
                                                            }

                                                        // 2. Original TopHeroBanner chrome (SQuartor / Version label & crystal bevel) fades cleanly early
                                                        val heroCardChromeAlpha = if (!isClosingNow) {
                                                            1f - settingsMorphSmooth01((t / 0.20f).coerceIn(0f, 1f))
                                                        } else {
                                                            1f - settingsMorphSmooth01((t / 0.22f).coerceIn(0f, 1f))
                                                        }
                                                        if (heroCardChromeAlpha > 0.004f && originCardContentState.recorded && originCardContentState.recordedSlot == activeSlot) {
                                                            val recW = originCardContentState.recordedSize.width.toFloat().coerceAtLeast(1f)
                                                            val recH = originCardContentState.recordedSize.height.toFloat().coerceAtLeast(1f)
                                                            val chromeScale = maxOf(curW / recW, heroH / recH).coerceAtLeast(0.05f)
                                                            val dx = curLeft + (curW - recW * chromeScale) * 0.63f
                                                            val dy = curTop + (heroH - recH * chromeScale) * 0.39f
                                                            originCardContentLayer.alpha = heroCardChromeAlpha
                                                            clipRect(
                                                                left = curLeft,
                                                                top = curTop,
                                                                right = curLeft + curW,
                                                                bottom = curTop + heroH,
                                                            ) {
                                                                translate(left = dx, top = dy) {
                                                                    scale(scaleX = chromeScale, scaleY = chromeScale, pivot = Offset.Zero) {
                                                                        drawLayer(originCardContentLayer)
                                                                    }
                                                                }
                                                            }
                                                        }

                                                        // 3. Transparent AboutSubPage foreground UI (icon + SQuartor + pill + 3 cards) composited ON TOP!
                                                        val heroSubAlpha = if (!isClosingNow) {
                                                            settingsMorphSmooth01(((t - 0.16f) / 0.42f).coerceIn(0f, 1f))
                                                        } else {
                                                            settingsMorphSmooth01(((t - 0.24f) / 0.46f).coerceIn(0f, 1f))
                                                        }
                                                        if (heroSubAlpha > 0.004f) {
                                                            val subScale = (curW / w).coerceAtLeast(0.05f)
                                                            subPageFrozenLayer.alpha = heroSubAlpha
                                                            translate(left = curLeft, top = curTop) {
                                                                scale(scaleX = subScale, scaleY = subScale, pivot = Offset.Zero) {
                                                                    drawLayer(subPageFrozenLayer)
                                                                }
                                                            }
                                                        }
                                                    }
                                                    drawLayer(morphContainerLayer)
                                                } else {
                                                    morphContainerLayer.record(size = sizeInt) {
                                                        if (forcePreRasterSubPage && subAlpha <= 0.004f) {
                                                            subPageFrozenLayer.alpha = 0.004f
                                                            drawLayer(subPageFrozenLayer)
                                                        }
                                                        // 0. Frozen one-shot glass shell scaled cleanly inside hardware RRect outline (0.04ms quad blit!)
                                                        if (subAlpha < 0.996f) {
                                                            if (originCardShellState.recorded && originCardShellState.recordedSlot == activeSlot) {
                                                                val shellW = originCardShellState.recordedSize.width.toFloat().coerceAtLeast(1f)
                                                                val shellH = originCardShellState.recordedSize.height.toFloat().coerceAtLeast(1f)
                                                                originCardShellLayer.alpha = 1f
                                                                translate(left = curLeft, top = curTop) {
                                                                    scale(
                                                                        scaleX = (curW / shellW).coerceAtLeast(0.05f),
                                                                        scaleY = (curH / shellH).coerceAtLeast(0.05f),
                                                                        pivot = Offset.Zero,
                                                                    ) {
                                                                        drawLayer(originCardShellLayer)
                                                                    }
                                                                }
                                                            } else {
                                                                drawRect(
                                                                    color = subPageCanvasBg,
                                                                    topLeft = Offset(curLeft, curTop),
                                                                    size = Size(curW, curH),
                                                                )
                                                            }
                                                        }
                                                        // 1. Frozen full-screen SubPage texture blended directly over frozen glass shell
                                                        if (subAlpha > 0.004f) {
                                                            val subScale = maxOf(curW / w, curH / h).coerceAtLeast(0.05f)
                                                            val subDx = curLeft + (curW - w * subScale) * 0.5f
                                                            subPageFrozenLayer.alpha = subAlpha
                                                            translate(left = subDx, top = curTop) {
                                                                scale(scaleX = subScale, scaleY = subScale, pivot = Offset.Zero) {
                                                                    drawLayer(subPageFrozenLayer)
                                                                }
                                                            }
                                                        }
                                                        // 2. Transparent foreground-only card content
                                                        if (cardAlpha > 0.004f && originCardContentState.recorded && originCardContentState.recordedSlot == activeSlot) {
                                                            val recW = originCardContentState.recordedSize.width.toFloat().coerceAtLeast(1f)
                                                            val cardScale = (curW / recW).coerceAtLeast(0.05f)
                                                            originCardContentLayer.alpha = cardAlpha
                                                            translate(left = curLeft, top = curTop) {
                                                                scale(scaleX = cardScale, scaleY = cardScale, pivot = Offset.Zero) {
                                                                    drawLayer(originCardContentLayer)
                                                                }
                                                            }
                                                        }
                                                    }
                                                    drawLayer(morphContainerLayer)
                                                }
                                                // Crisp specular rim along morph outline (never stretches corners!)
                                                if (activeSlot != SettingsCardSlot.TopHeroBanner && subAlpha < 0.996f) {
                                                    val rimAlpha = (1f - subAlpha) * (if (palette.isLight) 0.42f else 0.16f)
                                                    if (rimAlpha > 0.005f) {
                                                        drawRoundRect(
                                                            color = Color.White.copy(alpha = rimAlpha),
                                                            topLeft = Offset(curLeft, curTop),
                                                            size = Size(curW, curH),
                                                            cornerRadius = CornerRadius(curCorner, curCorner),
                                                            style = Stroke(width = 0.8.dp.toPx()),
                                                        )
                                                    }
                                                }
                                            } else {
                                                subPageFrozenLayer.alpha = 1f
                                                drawLayer(subPageFrozenLayer)
                                            }
                                        } else {
                                            drawContent()
                                        }
                                    } else {
                                        if (subPageLayerState.recorded ||
                                            subPageFrozenLayer.compositingStrategy != LayerCompositingStrategy.Auto
                                        ) {
                                            subPageLayerState.recorded = false
                                            subPageFrozenLayer.alpha = 1f
                                            subPageFrozenLayer.compositingStrategy = LayerCompositingStrategy.Auto
                                        }
                                        drawContent()
                                    }
                                },
                        ) {
                            // Permanent wrapper Box keeps live SubPage mounted in the exact same composition slot
                            // across settled <-> live-close morph (zero remount, pure RenderThread GPU transform!).
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (liveCloseMorphActive && size.width > 1f && size.height > 1f) {
                                            val w = size.width
                                            val h = size.height
                                            val t = pushPopAnim.value.coerceIn(0f, 1f)
                                            val isClosingNow = activeSubPage == null
                                            val subAlpha = if (!isClosingNow) {
                                                settingsMorphSmooth01(((t - 0.06f) / 0.20f).coerceIn(0f, 1f))
                                            } else {
                                                settingsMorphSmooth01(((t - 0.18f) / 0.42f).coerceIn(0f, 1f))
                                            }
                                            val o = clampMorphBounds(morphOrigin, w, h)
                                            val curLeft = o.left * (1f - t)
                                            val curTop = o.top * (1f - t)
                                            val curW = ((o.right + (w - o.right) * t) - curLeft).coerceAtLeast(1f)
                                            val curH = ((o.bottom + (h - o.bottom) * t) - curTop).coerceAtLeast(1f)
                                            val subScale = maxOf(curW / w, curH / h).coerceAtLeast(0.05f)
                                            val subDx = curLeft + (curW - w * subScale) * 0.5f
                                            transformOrigin = TransformOrigin(0f, 0f)
                                            translationX = subDx
                                            translationY = curTop
                                            scaleX = subScale
                                            scaleY = subScale
                                            alpha = subAlpha
                                            // Use Auto (group alpha compositing when alpha < 1f) instead of ModulateAlpha
                                            // on a live multi-layer SubPage so the top sakura canopy, icon, update pill,
                                            // and bottom glass cards fade strictly as ONE unified sheet with zero mismatch!
                                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
                                        } else {
                                            transformOrigin = TransformOrigin(0f, 0f)
                                            translationX = 0f
                                            translationY = 0f
                                            scaleX = 1f
                                            scaleY = 1f
                                            alpha = 1f
                                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
                                        }
                                    },
                            ) {
                            if (activeSubPage != null || isClosingSubPageCapturing || useLiveCloseMorph || isRobolectric) {
                            when (activeOverlaySubPage) {
                                SettingsSubPage.Appearance -> {
                                    AppearanceAndGlassSubPage(
                                    style = style,
                                    palette = palette,
                                    books = resolvedBooks,
                                    wallpaperSeedColor = resolvedWallpaperSeed,
                                    onUpdateStyle = onUpdateStyle,
                                    onSetThemeColorSource = resolvedSetThemeColorSource,
                                    onSetCustomThemeColor = resolvedSetCustomThemeColor,
                                    onBack = { popSubPageStandard() },
                                )
                            }

                            SettingsSubPage.RenderPerfLab -> {
                                RenderPerfLabSubPage(
                                    style = style,
                                    palette = palette,
                                    onBack = { popSubPageStandard() },
                                )
                            }

                            SettingsSubPage.Audiobook -> {
                                AudiobookSettingsSubPage(
                                    ttsSettings = resolvedTtsSettings,
                                    availableVoices = resolvedAvailableTtsVoices,
                                    palette = palette,
                                    onEnsureVoicesLoaded = resolvedOnEnsureTtsVoicesLoaded,
                                    onUpdateTtsSettings = resolvedOnUpdateTtsSettings,
                                    onBack = { popSubPageStandard() },
                                )
                            }

                            SettingsSubPage.ComicSources -> {
                                ComicSourcesSubPage(
                                    style = style,
                                    onUpdateStyle = onUpdateStyle,
                                    palette = palette,
                                    onBack = { popSubPageStandard() },
                                )
                            }

                            SettingsSubPage.Storage -> {
                                StorageSubPage(
                                    style = style,
                                    storageStats = storageStats,
                                    books = resolvedBooks,
                                    palette = palette,
                                    storageFeedbackMessage = resolvedStorageFeedback,
                                    onDismissStorageFeedback = resolvedClearStorageFeedback,
                                    onSetDefaultStorageMode = resolvedSetDefaultStorageMode,
                                    onClearCache = onClearCache,
                                    onReclaimRedundantCopies = resolvedReclaimCopies,
                                    onRequestRelinkFolderPicker = onRequestRelinkFolderPicker
                                        ?: { AppViewModel.requestRelinkFolderPickerGlobal() },
                                    onBack = { popSubPageStandard() },
                                )
                            }

                            SettingsSubPage.CloudSync -> {
                                CloudSyncSubPage(
                                    cloudSync = cloudSync,
                                    palette = palette,
                                    isSyncing = isSyncing,
                                    syncFeedbackMessage = syncFeedbackMessage,
                                    onDismissSyncFeedback = onDismissSyncFeedback,
                                    onSaveCloudSync = onUpdateCloudSync,
                                    onOpenWebDavConfig = { showWebDavConfigSheet = true },
                                    onSyncUpload = onSyncUpload,
                                    onSyncDownload = onSyncDownload,
                                    onBack = { popSubPageStandard() },
                                )
                            }

                            SettingsSubPage.About -> {
                                AboutSubPage(
                                    palette = palette,
                                    bookCount = resolvedBooks.size,
                                    onApplyImportedStyle = onUpdateStyle,
                                    onBack = { popSubPageStandard() },
                                )
                            }
                            }
                            }
                            }
                        }

                        // Live-close foreground card content + specular rim on top of live Layer B
                        if (liveCloseMorphActive) {
                            val activeSlot = activeMorphSlot
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (size.width <= 1f || size.height <= 1f) {
                                            alpha = 0f
                                            clip = false
                                            return@graphicsLayer
                                        }
                                        val w = size.width
                                        val h = size.height
                                        val t = pushPopAnim.value.coerceIn(0f, 1f)
                                        val o = clampMorphBounds(morphOrigin, w, h)
                                        val curLeft = o.left * (1f - t)
                                        val curTop = o.top * (1f - t)
                                        val curRight = o.right + (w - o.right) * t
                                        val curBottom = o.bottom + (h - o.bottom) * t
                                        val curW = (curRight - curLeft).coerceAtLeast(1f)
                                        val curH = (curBottom - curTop).coerceAtLeast(1f)
                                        val curCorner = (cardOriginCornerPx + (screenCornerRadiusPx - cardOriginCornerPx) * settingsMorphSmooth01(t))
                                            .coerceIn(0f, minOf(curW, curH) * 0.5f)
                                        shape = MorphRectOutlineShape(curLeft, curTop, curRight, curBottom, curCorner)
                                        clip = true
                                    },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            if (size.width <= 1f || size.height <= 1f) {
                                                alpha = 0f
                                                return@graphicsLayer
                                            }
                                            val w = size.width
                                            val h = size.height
                                            val t = pushPopAnim.value.coerceIn(0f, 1f)
                                            val isClosingNow = activeSubPage == null
                                            val cardAlpha = if (!isClosingNow) {
                                                1f - settingsMorphSmooth01(((t - 0.02f) / 0.16f).coerceIn(0f, 1f))
                                            } else {
                                                1f - settingsMorphSmooth01(((t - 0.22f) / 0.40f).coerceIn(0f, 1f))
                                            }
                                            val o = clampMorphBounds(morphOrigin, w, h)
                                            val curLeft = o.left * (1f - t)
                                            val curTop = o.top * (1f - t)
                                            val curW = ((o.right + (w - o.right) * t) - curLeft).coerceAtLeast(1f)
                                            val recW = originCardContentState.recordedSize.width.toFloat().coerceAtLeast(1f)
                                            val cardScale = (curW / recW).coerceAtLeast(0.05f)
                                            transformOrigin = TransformOrigin(0f, 0f)
                                            translationX = curLeft
                                            translationY = curTop
                                            scaleX = cardScale
                                            scaleY = cardScale
                                            val contentReady = originCardContentState.recorded && originCardContentState.recordedSlot == activeSlot
                                            alpha = if (contentReady) cardAlpha else 0f
                                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                        }
                                        .drawBehind {
                                            drawLayer(originCardContentLayer)
                                        },
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawBehind {
                                        if (size.width <= 1f || size.height <= 1f) return@drawBehind
                                        val t = pushPopAnim.value.coerceIn(0f, 1f)
                                        val isClosingNow = activeSubPage == null
                                        val subAlpha = if (!isClosingNow) {
                                            settingsMorphSmooth01(((t - 0.06f) / 0.20f).coerceIn(0f, 1f))
                                        } else {
                                            settingsMorphSmooth01(((t - 0.16f) / 0.48f).coerceIn(0f, 1f))
                                        }
                                        val midFlightFactor = settingsMorphSmooth01((t / 0.16f).coerceIn(0f, 1f))
                                        val edgeWeight = (1f - subAlpha) * midFlightFactor
                                        if (edgeWeight <= 0.005f) return@drawBehind
                                        val w = size.width
                                        val h = size.height
                                        val o = clampMorphBounds(morphOrigin, w, h)
                                        val curLeft = o.left * (1f - t)
                                        val curTop = o.top * (1f - t)
                                        val curW = ((o.right + (w - o.right) * t) - curLeft).coerceAtLeast(1f)
                                        val curH = ((o.bottom + (h - o.bottom) * t) - curTop).coerceAtLeast(1f)
                                        val curCorner = (cardOriginCornerPx + (screenCornerRadiusPx - cardOriginCornerPx) * settingsMorphSmooth01(t))
                                            .coerceIn(0f, minOf(curW, curH) * 0.5f)
                                        val rimAlpha = edgeWeight * (if (palette.isLight) 0.58f else 0.18f)
                                        drawRoundRect(
                                            color = Color.White.copy(alpha = rimAlpha),
                                            topLeft = Offset(curLeft, curTop),
                                            size = Size(curW, curH),
                                            cornerRadius = CornerRadius(curCorner, curCorner),
                                            style = Stroke(width = 0.85.dp.toPx()),
                                        )
                                    },
                            )
                        }

                        // Layer C (100% GPU-Property-Only Morph Player for Open transitions):
                        // Mount ONLY once captureContentSlot == null (strictly complementary to Z=0's
                        // hiddenCardSlotForMorph) so all 3 offscreen layers are guaranteed 100% recorded
                        // on its very first frame -> 0 blank-card frames, 0 re-flushes, 0 saveLayer FBOs!
                        if (useFastPropertyMorph && !useLiveCloseMorph && captureContentSlot == null && !isClosingSubPageCapturing) {
                            val activeSlot = activeMorphSlot
                            val forcePreRasterNow = isOpeningSubPagePreparing && subPageLayerState.recorded
                            SettingsFastPropertyMorphOverlay(
                                morphOrigin = morphOrigin,
                                pushPopAnim = pushPopAnim,
                                isClosingProvider = { activeSubPage == null },
                                hideForPrep = false,
                                forcePreRaster = forcePreRasterNow,
                                cardOriginCornerPx = cardOriginCornerPx,
                                screenCornerRadiusPx = screenCornerRadiusPx,
                                isLightPalette = palette.isLight,
                                originCardShellLayer = originCardShellLayer,
                                isShellRecordedProvider = {
                                    originCardShellState.recorded && originCardShellState.recordedSlot == activeSlot
                                },
                                shellRecordedSizeProvider = { originCardShellState.recordedSize },
                                subPageFrozenLayer = subPageFrozenLayer,
                                isSubPageRecordedProvider = { subPageLayerState.recorded },
                                originCardContentLayer = originCardContentLayer,
                                isContentRecordedProvider = {
                                    originCardContentState.recorded && originCardContentState.recordedSlot == activeSlot
                                },
                                contentRecordedSizeProvider = { originCardContentState.recordedSize },
                                shellBackingColor = if (palette.isLight) {
                                    Color(0xFFF5F6FA)
                                } else {
                                    lerpColor(subPageCanvasBg, Color.White, 0.085f)
                                },
                            )
                        }
                    }
                }
            }
        }

        WebDavConfigBottomSheet(
            visible = showWebDavConfigSheet,
            cloudSync = cloudSync,
            palette = palette,
            backdrop = if (useSettingsSheetBackdrop) settingsModalSheetBackdrop else null,
            isSyncing = isSyncing,
            onDismiss = { showWebDavConfigSheet = false },
            onSave = { updated ->
                onUpdateCloudSync(updated)
                showWebDavConfigSheet = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainSettingsCatalog(
    style: ReadingStyle,
    cloudSync: CloudSyncSettings,
    storageStats: StorageStats,
    bookCount: Int = 0,
    ttsSettings: TtsSettings = TtsSettings(),
    palette: AppPalette,
    isSyncing: Boolean,
    scrollState: ScrollState,
    showFloatingChrome: Boolean,
    sharedBackdrop: GlassBackdrop?,
    catalogGlassEnv: SettingsCatalogGlassEnv? = null,
    isVisible: Boolean,
    isVisibleState: State<Boolean>? = null,
    hiddenCardSlot: SettingsCardSlot? = null,
    captureCardSlot: SettingsCardSlot? = null,
    onCaptureCardContent: ((SettingsCardSlot, androidx.compose.ui.graphics.drawscope.ContentDrawScope) -> Unit)? = null,
    onOpenSubPage: (SettingsSubPage) -> Unit,
    onCatalogCoordsChanged: (LayoutCoordinates) -> Unit = {},
    onCardBoundsChanged: (SettingsCardSlot, LayoutCoordinates) -> Unit = { _, _ -> },
    onOpenWebDavConfig: () -> Unit,
    onSyncNow: () -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSetTrackReadingStats: (Boolean) -> Unit,
) {
    val latestIsVisibleParam = rememberUpdatedState(isVisible)
    val resolvedIsVisibleState = remember(isVisibleState) {
        isVisibleState ?: latestIsVisibleParam
    }
    val appearanceValue = style.surfaceMaterialMode.displayName
    val blurPercent = (style.glassBlurLevel * 100f).roundToInt()
    val monoIconTint = settingsMonochromeIconTint(palette)
    val subtleChevronTint = palette.text.copy(alpha = 0.34f)
    val formattedStorage = StorageStats.formatBytes(storageStats.totalBytes)
    val storageParts = remember(formattedStorage) { formattedStorage.trim().split(" ", limit = 2) }
    val storageAmountText = storageParts.getOrElse(0) { formattedStorage }
    val storageUnitText = storageParts.getOrElse(1) { "" }
    val audiobookSummary = "${formatSettingsSpeedRate(ttsSettings.defaultSpeechRate)} · ${ttsSettings.engineKind.badge}"

    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val dockBottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(bottomInset)
    val uniformGapDp = 12.dp
    // Pixel-exact alignment with MainSharedTopBar (topInset + 10dp + 44dp) and LiquidNavigationDock (dockBottom + 62dp)
    val topContentPad = topInset + 54.dp + uniformGapDp
    val bottomContentPad = dockBottom + 62.dp + uniformGapDp

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val useRealtimeBackdrop = !powerSave && surfaceMaterial.usesRealtimeBackdrop
    val canvasBg = iosSettingsCanvasBackground(palette)
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val webDavValue = when {
        isSyncing -> "同步中…"
        cloudSync.configured -> "已连接"
        else -> "未连接"
    }
    val webDavDotColor = when {
        isSyncing -> Color(0xFFF59E0B)
        cloudSync.configured -> Color(0xFF10B981)
        else -> if (palette.isLight) Color(0xFFC5C9D3) else Color.White.copy(alpha = 0.24f)
    }

    val heroRes = R.drawable.settings_hero
    // 回退色直接取 SettingsHeroTheme（当前封面图的预置近似色），不再写死旧占位图的蓝色。
    val defaultHeroHaloColors = SettingsHeroTheme.primary to SettingsHeroTheme.secondary
    var extractedHeroColors by remember(heroRes) {
        mutableStateOf(SettingsHeroExtractedColorCache.get(heroRes) ?: defaultHeroHaloColors)
    }
    LaunchedEffect(context, heroRes) {
        // Off-thread prewarm single lossless Hero PNG so Tab 3 & Appearance never decode on UI thread!
        withContext(Dispatchers.Default) {
            SettingsHeroBitmapCache.prewarm(context, R.drawable.settings_hero)
        }
        val cached = SettingsHeroExtractedColorCache.get(heroRes)
        if (cached != null) {
            extractedHeroColors = cached
            SettingsHeroTheme.update(cached)
            return@LaunchedEffect
        }
        val sampled = withContext(Dispatchers.Default) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                val bmp = BitmapFactory.decodeResource(context.resources, heroRes, opts)
                if (bmp != null) {
                    try {
                        CoverAssetCache.extractVibrantColorPair(bmp)
                    } finally {
                        bmp.recycle()
                    }
                } else {
                    null
                }
            }.getOrNull()
        }
        if (sampled != null) {
            val themed = SettingsHeroTheme.themed(sampled)
            SettingsHeroExtractedColorCache.put(heroRes, themed)
            extractedHeroColors = themed
            SettingsHeroTheme.update(themed)
        }
    }

    val heroCardShape = RoundedCornerShape(22.dp)
    val heroArtBackdrop = rememberGlassBackdrop()
    val heroInteractionSource = remember { MutableInteractionSource() }
    val heroPressed by heroInteractionSource.collectIsPressedAsState()
    val heroPressScaleState = animateFloatAsState(
        targetValue = if (heroPressed && !powerSave) 1.022f else 1f,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = 460f),
        label = "settingsHeroPressScale",
    )
    val heroGlassGlintBrush = remember(palette.isLight) {
        if (palette.isLight) {
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.00f to Color.White.copy(alpha = 0.24f),
                    0.36f to Color.White.copy(alpha = 0.04f),
                    0.66f to Color.Transparent,
                    1.00f to Color.White.copy(alpha = 0.08f),
                ),
            )
        } else {
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.00f to Color.White.copy(alpha = 0.14f),
                    0.38f to Color.White.copy(alpha = 0.02f),
                    0.66f to Color.Transparent,
                    1.00f to Color.White.copy(alpha = 0.06f),
                ),
            )
        }
    }
    val heroRimTintHero = SettingsHeroTheme.primary
    val heroFallbackRimBrush = remember(palette.isLight, heroRimTintHero) {
        if (palette.isLight) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.90f),
                    lerpColor(Color(0xFF8AA0C8), heroRimTintHero, 0.75f).copy(alpha = 0.20f),
                ),
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.30f),
                    Color.White.copy(alpha = 0.08f),
                ),
            )
        }
    }
    val heroCrystalGlass = remember(palette.isLight) {
        // Real 0-blur Vitro crystal cover plate: keeps artwork razor-sharp while bending all 4 edges
        // with the exact same -45° Fresnel specular highlights as the Liquid Glass Bento cards below.
        Glass.Regular.copy(
            blurRadius = 0.dp,
            refractionHeight = 12.dp,
            refractionAmount = 24.dp,
            dispersion = 0f,
            magnification = 1.0f,
            saturation = if (palette.isLight) 1.02f else 1.06f,
            brightness = 0.04f,
            appearance = if (palette.isLight) GlassAppearance.Light else GlassAppearance.Dark,
            tint = Color.Transparent,
            dimming = 0f,
            lightAngle = -45f,
            highlightIntensity = if (palette.isLight) 1.06f else 1.02f,
            shadowRadius = 0.dp,
            shadowOffset = 0.dp,
            shadowOpacity = 0f,
            isInteractive = false,
        )
    }
    // 方案 1A：SQ 直接与全页强调色同源，uartor 与版本号均由同一封面主题色相派生深暖墨色，0 阴影、0 蒙版。
    val brandSqColor = SettingsHeroTheme.accent(true, extractedHeroColors.first)
    val brandInkColor = SettingsHeroTheme.heroBrandInk(extractedHeroColors.first)
    val brandVersionColor = SettingsHeroTheme.heroVersionInk(extractedHeroColors.first)
    val brandTitle = remember(brandSqColor, brandInkColor) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = brandSqColor)) {
                append("SQ")
            }
            withStyle(SpanStyle(color = brandInkColor)) {
                append("uartor")
            }
        }
    }

    // 零冗余全屏 Backdrop FBO：Settings Home 不再录制无人读取的 settingsTabBackdrop / bentoGlassBackdrop /
    // bentoKyantBackdrop（直接省掉 3 张 1080×2400 GPU FBO）；Hero 真实 Vitro 晶透折射玻璃离屏烘焙为静态位图！
    val isBentoGlassHidden by remember(resolvedIsVisibleState) {
        derivedStateOf { !resolvedIsVisibleState.value }
    }
    val heroCrystalLayer = rememberGraphicsLayer()
    var heroCardSizePx by remember { mutableStateOf(IntSize.Zero) }
    val heroRecordedKeyRef = remember { IntArray(2) } // [0] = key, [1] = recordedPasses for this key
    val heroTargetBakeKey = remember(heroRes, palette.isLight, surfaceMaterial.usesOpticalRefraction, heroCardSizePx) {
        var k = heroRes
        k = 31 * k + if (palette.isLight) 1 else 0
        k = 31 * k + if (surfaceMaterial.usesOpticalRefraction) 1 else 0
        k = 31 * k + heroCardSizePx.width
        k = 31 * k + heroCardSizePx.height
        k
    }
    var heroBakedBitmap by remember(heroTargetBakeKey) {
        mutableStateOf(
            if (heroCardSizePx.width > 0 && heroCardSizePx.height > 0) {
                SettingsHeroBakedCache.get(heroTargetBakeKey)
            } else {
                null
            },
        )
    }
    LaunchedEffect(heroTargetBakeKey, resolvedIsVisibleState.value, isRobolectric, useRealtimeBackdrop) {
        // Light mode keeps the Hero live: the light Vitro plate can rasterize as a near-white
        // surface during offscreen readback, which used to replace the artwork with a blank card.
        if (isRobolectric || !useRealtimeBackdrop || !surfaceMaterial.usesOpticalRefraction || palette.isLight) {
            heroBakedBitmap = null
            return@LaunchedEffect
        }
        if (!resolvedIsVisibleState.value) return@LaunchedEffect
        if (heroCardSizePx.width <= 0 || heroCardSizePx.height <= 0) return@LaunchedEffect
        if (heroBakedBitmap != null) return@LaunchedEffect
        // Strictly defer GPU->CPU toImageBitmap() readback until AFTER Tab 3 slide-in + dock morph settle
        // so cold-start switch to Settings NEVER hits a synchronous RenderThread readback stall!
        delay(680L)
        withFrameNanos { }
        if (resolvedIsVisibleState.value && heroRecordedKeyRef[0] == heroTargetBakeKey) {
            val bmp = runCatching { heroCrystalLayer.toImageBitmap() }.getOrNull()
            if (bmp != null) {
                SettingsHeroBakedCache.put(heroTargetBakeKey, bmp)
                heroBakedBitmap = bmp
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                onCatalogCoordsChanged(coords)
            }
            .background(canvasBg),
    ) {
        SettingsUnifiedGlassBackdropHost(
            palette = palette,
            heroPrimaryColor = extractedHeroColors.first,
            catalogGlassEnv = catalogGlassEnv,
        ) {
            CompositionLocalProvider(
                LocalOverscrollFactory provides null,
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val availableHeight = (maxHeight - topContentPad - bottomContentPad).coerceAtLeast(0.dp)
                    val useCompactScroll = availableHeight < 560.dp

                    val useHeroCrystalRefraction = useRealtimeBackdrop &&
                        surfaceMaterial.usesOpticalRefraction

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (useCompactScroll) {
                                    Modifier.verticalScroll(scrollState)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(
                                start = 20.dp,
                                top = topContentPad,
                                end = 20.dp,
                                bottom = bottomContentPad,
                            ),
                        verticalArrangement = Arrangement.spacedBy(uniformGapDp),
                    ) {
                        // 1. Crystal Liquid Glass Hero Card (real Vitro crystal refraction baked once into ImageBitmap -> 0.03ms GPU!)
                        val heroPainter = rememberSettingsHeroPainter(heroRes)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (useCompactScroll) Modifier.height(172.dp) else Modifier.weight(1.42f))
                                .onGloballyPositioned { coords ->
                                    onCardBoundsChanged(SettingsCardSlot.TopHeroBanner, coords)
                                }
                                .onSizeChanged { sz ->
                                    if (sz != heroCardSizePx) {
                                        heroCardSizePx = sz
                                        heroBakedBitmap = null
                                    }
                                }
                                .graphicsLayer {
                                    val s = heroPressScaleState.value
                                    scaleX = s
                                    scaleY = s
                                    alpha = if (hiddenCardSlot == SettingsCardSlot.TopHeroBanner) 0f else 1f
                                }
                                .clip(heroCardShape)
                                .then(
                                    if (captureCardSlot == SettingsCardSlot.TopHeroBanner && onCaptureCardContent != null) {
                                        Modifier.drawWithContent {
                                            onCaptureCardContent(SettingsCardSlot.TopHeroBanner, this)
                                            drawContent()
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                ,
                        ) {
                            val bakedHero = heroBakedBitmap
                            if (bakedHero != null && useHeroCrystalRefraction && !palette.isLight) {
                                Image(
                                    bitmap = bakedHero,
                                    contentDescription = "SQuartor 主题封面",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .drawWithContent {
                                            val sizeInt = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                            // Light mode must stay fully live. Recording the first frames into a
                                            // GraphicsLayer can capture the asynchronous Hero painter before its
                                            // bitmap is ready, and replaying that layer would keep the card blank.
                                            // Dark mode keeps the two-pass recorder because its baked result is
                                            // deliberately promoted to a static bitmap after the settle delay.
                                            val shouldRecordHeroLayer =
                                                useHeroCrystalRefraction &&
                                                    !palette.isLight &&
                                                    !isRobolectric &&
                                                    sizeInt.width > 0 &&
                                                    sizeInt.height > 0
                                            if (shouldRecordHeroLayer) {
                                                if (heroRecordedKeyRef[0] != heroTargetBakeKey) {
                                                    heroRecordedKeyRef[0] = heroTargetBakeKey
                                                    heroRecordedKeyRef[1] = 0
                                                }
                                                if (heroRecordedKeyRef[1] < 2) {
                                                    heroCrystalLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                                    heroCrystalLayer.record(size = sizeInt) {
                                                        this@drawWithContent.drawContent()
                                                    }
                                                    heroRecordedKeyRef[1] += 1
                                                }
                                                drawLayer(heroCrystalLayer)
                                            } else {
                                                drawContent()
                                            }
                                        },
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(
                                                if (useHeroCrystalRefraction) {
                                                    Modifier.glassBackdrop(heroArtBackdrop)
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    ) {
                                        Image(
                                            painter = heroPainter,
                                            contentDescription = "SQuartor 主题封面",
                                            contentScale = ContentScale.Crop,
                                            alignment = BiasAlignment(horizontalBias = 0.26f, verticalBias = -0.22f),
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }

                                    if (useHeroCrystalRefraction) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .glassEffect(
                                                    backdrop = heroArtBackdrop,
                                                    glass = heroCrystalGlass,
                                                    shape = heroCardShape,
                                                ),
                                        )
                                        if (palette.isLight) {
                                            // Keep the complete Hero artwork visible above the light
                                            // crystal plate while retaining its refracted rim/glint.
                                            Image(
                                                painter = heroPainter,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                alignment = BiasAlignment(horizontalBias = 0.26f, verticalBias = -0.22f),
                                                alpha = 0.94f,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                    } else if (surfaceMaterial.usesRealtimeBackdrop) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .border(0.7.dp, heroFallbackRimBrush, heroCardShape),
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(heroGlassGlintBrush),
                                    )
                                }
                            }

                                Column(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 22.dp, end = 128.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = brandTitle,
                                        fontSize = 34.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.9).sp,
                                        maxLines = 1,
                                    )
                                    val heroVersionContext = LocalContext.current
                                    val heroVersionName = remember(heroVersionContext) {
                                        com.squartor.reader.resolveAppVersionName(heroVersionContext)
                                    }
                                    Text(
                                        text = "Version $heroVersionName",
                                        color = brandVersionColor.copy(alpha = 0.92f),
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TabularNumStyle,
                                        maxLines = 1,
                                    )
                                }
                            }

                            // 2. Plan A (HyperOS 1+2+1 Flagship) — 2 Equal Core Hero Liquid Glass Tiles (外观与材质 + 存储空间)
                            val settingsTogglePalette = remember(palette, extractedHeroColors.first) {
                                val accent = SettingsHeroTheme.accent(palette.isLight, extractedHeroColors.first)
                                palette.copy(primary = accent)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (useCompactScroll) Modifier.height(138.dp) else Modifier.weight(1.16f)),
                                horizontalArrangement = Arrangement.spacedBy(uniformGapDp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .onGloballyPositioned { coords ->
                                            onCardBoundsChanged(SettingsCardSlot.BentoAppearance, coords)
                                        },
                                ) {
                                    HyperOsBentoTile(
                                        palette = palette,
                                        heroAccentColor = extractedHeroColors.first,
                                        isGlassHidden = false,
                                        showRim = false,
                                        useHeroSurfaceTint = false,
                                        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 14.dp),
                                        contentDrawModifier = if (captureCardSlot == SettingsCardSlot.BentoAppearance && onCaptureCardContent != null) {
                                            Modifier.drawWithContent {
                                                onCaptureCardContent(SettingsCardSlot.BentoAppearance, this)
                                                drawContent()
                                            }
                                        } else {
                                            Modifier
                                        },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                alpha = if (hiddenCardSlot == SettingsCardSlot.BentoAppearance) 0f else 1f
                                            },
                                        onClick = { onOpenSubPage(SettingsSubPage.Appearance) },
                                    ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.FormatPaint,
                                                contentDescription = null,
                                                tint = monoIconTint,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = "外观与材质",
                                                color = palette.muted,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = subtleChevronTint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        if (style.surfaceMaterialMode.usesRealtimeBackdrop) {
                                            Row(
                                                verticalAlignment = Alignment.Bottom,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = "$blurPercent",
                                                    color = palette.text,
                                                    fontSize = 27.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = (-0.8).sp,
                                                    style = TabularNumStyle,
                                                    maxLines = 1,
                                                )
                                                Text(
                                                    text = "%",
                                                    color = palette.muted,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(bottom = 3.dp),
                                                    maxLines = 1,
                                                )
                                            }
                                            Text(
                                                text = "$appearanceValue · 模糊强度",
                                                color = palette.muted,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        } else {
                                            Text(
                                                text = appearanceValue,
                                                color = palette.text,
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = (-0.5).sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "零模糊 · 极简表面",
                                                color = palette.muted,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .onGloballyPositioned { coords ->
                                            onCardBoundsChanged(SettingsCardSlot.BentoStorage, coords)
                                        },
                                ) {
                                    HyperOsBentoTile(
                                        palette = palette,
                                        heroAccentColor = extractedHeroColors.first,
                                        isGlassHidden = false,
                                        showRim = false,
                                        useHeroSurfaceTint = false,
                                        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 14.dp),
                                        contentDrawModifier = if (captureCardSlot == SettingsCardSlot.BentoStorage && onCaptureCardContent != null) {
                                            Modifier.drawWithContent {
                                                onCaptureCardContent(SettingsCardSlot.BentoStorage, this)
                                                drawContent()
                                            }
                                        } else {
                                            Modifier
                                        },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                alpha = if (hiddenCardSlot == SettingsCardSlot.BentoStorage) 0f else 1f
                                            },
                                        onClick = { onOpenSubPage(SettingsSubPage.Storage) },
                                    ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Storage,
                                                contentDescription = null,
                                                tint = monoIconTint,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = "存储空间",
                                                color = palette.muted,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = subtleChevronTint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.Bottom,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Text(
                                                text = storageAmountText,
                                                color = palette.text,
                                                fontSize = 26.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = (-0.7).sp,
                                                style = TabularNumStyle,
                                                maxLines = 1,
                                            )
                                            if (storageUnitText.isNotEmpty()) {
                                                Text(
                                                    text = storageUnitText,
                                                    color = palette.muted,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(bottom = 3.dp),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                        Text(
                                            text = "$bookCount 本藏书 · 3D 分布",
                                            color = palette.muted,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TabularNumStyle,
                                        )
                                        Spacer(modifier = Modifier.height(5.dp))
                                        StorageSegmentedBar(
                                            storageStats = storageStats,
                                            palette = palette,
                                            height = 5.dp,
                                            monochrome = true,
                                        )
                                    }
                                    }
                                }
                            }

                            // 3. Plan A (HyperOS 1+2+1 Flagship) — Single Unified Liquid Glass Panel (Draggable + Continuous Spotlight)
                            val sheetTopRowShape = remember { RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp) }
                            val sheetBottomRowShape = remember { RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp) }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (useCompactScroll) Modifier.height(236.dp) else Modifier.weight(2.02f))
                                    .onGloballyPositioned { coords ->
                                        onCardBoundsChanged(SettingsCardSlot.UnifiedLowerSheet, coords)
                                    },
                            ) {
                                HyperOsUnifiedGlassSheet(
                                    palette = palette,
                                    heroAccentColor = extractedHeroColors.first,
                                    isGlassHidden = false,
                                    showRim = false,
                                    useHeroSurfaceTint = false,
                                    interactiveDrag = true,
                                    contentDrawModifier = if (captureCardSlot == SettingsCardSlot.UnifiedLowerSheet && onCaptureCardContent != null) {
                                        Modifier.drawWithContent {
                                            onCaptureCardContent(SettingsCardSlot.UnifiedLowerSheet, this)
                                            drawContent()
                                        }
                                    } else {
                                        Modifier
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            alpha = if (hiddenCardSlot == SettingsCardSlot.UnifiedLowerSheet) 0f else 1f
                                        },
                                ) {
                                HyperOsUnifiedSheetRow(
                                    icon = Icons.Rounded.CloudSync,
                                    title = "WebDAV 同步",
                                    palette = palette,
                                    showTopDivider = false,
                                    rowShape = sheetTopRowShape,
                                    heroAccentColor = extractedHeroColors.first,
                                    isGlassHidden = isBentoGlassHidden,
                                    onClick = { onOpenSubPage(SettingsSubPage.CloudSync) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(webDavDotColor),
                                        )
                                        Text(
                                            text = webDavValue,
                                            color = palette.muted,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Normal,
                                            maxLines = 1,
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = subtleChevronTint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }

                                HyperOsUnifiedSheetRow(
                                    icon = Icons.Rounded.Headphones,
                                    title = "听书与语音",
                                    palette = palette,
                                    showTopDivider = true,
                                    heroAccentColor = extractedHeroColors.first,
                                    isGlassHidden = isBentoGlassHidden,
                                    onClick = { onOpenSubPage(SettingsSubPage.Audiobook) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Text(
                                            text = audiobookSummary,
                                            color = palette.muted,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Normal,
                                            style = TabularNumStyle,
                                            maxLines = 1,
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = subtleChevronTint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }

                                val comicSourcesCtx = LocalContext.current
                                val comicSourcesSummary = when {
                                    style.onlineComicExtensionEnabled && style.onlineNovelExtensionEnabled -> "漫画 · 轻小说"
                                    style.onlineComicExtensionEnabled -> {
                                        val comicSourcesRepo = remember(comicSourcesCtx) {
                                            com.squartor.reader.comic.VeneraSourceRepository.getInstance(comicSourcesCtx)
                                        }
                                        val installedComicSources by comicSourcesRepo.sources.collectAsState()
                                        val enabledCount = installedComicSources.count { it.enabled }
                                        if (installedComicSources.isEmpty()) "已开启" else "$enabledCount/${installedComicSources.size} 个源"
                                    }
                                    style.onlineNovelExtensionEnabled -> {
                                        val novelSourcesRepo = remember(comicSourcesCtx) {
                                            com.squartor.reader.novel.LegadoSourceRepository.getInstance(comicSourcesCtx)
                                        }
                                        val installedNovelSources by novelSourcesRepo.sources.collectAsState()
                                        val enabledCount = installedNovelSources.count { it.enabled }
                                        if (installedNovelSources.isEmpty()) "已开启" else "$enabledCount/${installedNovelSources.size} 个源"
                                    }
                                    else -> "未开启"
                                }
                                HyperOsUnifiedSheetRow(
                                    icon = Icons.Rounded.Extension,
                                    title = "扩展与书源",
                                    palette = palette,
                                    showTopDivider = true,
                                    heroAccentColor = extractedHeroColors.first,
                                    isGlassHidden = isBentoGlassHidden,
                                    onClick = { onOpenSubPage(SettingsSubPage.ComicSources) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Text(
                                            text = comicSourcesSummary,
                                            color = palette.muted,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Normal,
                                            style = TabularNumStyle,
                                            maxLines = 1,
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = subtleChevronTint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }

                                val aboutRowContext = LocalContext.current
                                val aboutRowVersion = remember(aboutRowContext) {
                                    com.squartor.reader.resolveAppVersionName(aboutRowContext)
                                }
                                HyperOsUnifiedSheetRow(
                                    icon = Icons.Rounded.Info,
                                    title = "关于 SQuartor",
                                    palette = palette,
                                    showTopDivider = true,
                                    rowShape = sheetBottomRowShape,
                                    heroAccentColor = extractedHeroColors.first,
                                    isGlassHidden = isBentoGlassHidden,
                                    onClick = { onOpenSubPage(SettingsSubPage.About) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "v$aboutRowVersion",
                                            color = palette.muted,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Normal,
                                            style = TabularNumStyle,
                                            maxLines = 1,
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = subtleChevronTint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                }
                            }
                        }
                    }
                }
            }

        // Standalone fallback top capsule when rendered outside MainAppShell (e.g. isolated tests)
        if (showFloatingChrome && LocalSharedTopChromeHost.current == null) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = topInset + 8.dp)
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (palette.isLight) Color.White.copy(alpha = 0.78f)
                        else Color(0xFF14161D).copy(alpha = 0.72f),
                        CircleShape,
                    )
                    .border(
                        0.6.dp,
                        if (palette.isLight) Color.Black.copy(alpha = 0.08f)
                        else Color.White.copy(alpha = 0.16f),
                        CircleShape,
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(palette.primary),
                )
                Text(
                    text = "设置",
                    color = palette.text,
                    fontSize = 19.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(14.dp)
                        .background(palette.text.copy(alpha = 0.22f)),
                )
                val fallbackVersionContext = LocalContext.current
                val fallbackVersionName = remember(fallbackVersionContext) {
                    com.squartor.reader.resolveAppVersionName(fallbackVersionContext)
                }
                Text(
                    text = "v$fallbackVersionName",
                    color = palette.text.copy(alpha = 0.76f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    style = TabularNumStyle,
                    maxLines = 1,
                )
            }
        }
    }
}

private object SettingsHeroExtractedColorCache {
    private val cache = java.util.concurrent.ConcurrentHashMap<Int, Pair<Color, Color>>()
    fun get(resId: Int): Pair<Color, Color>? = cache[resId]
    fun put(resId: Int, pair: Pair<Color, Color>) {
        cache[resId] = pair
    }
}

private object SettingsHeroBakedCache {
    private val cache = object : LinkedHashMap<Int, ImageBitmap>(6, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ImageBitmap>?): Boolean = size > 4
    }

    @Synchronized
    fun get(key: Int): ImageBitmap? = cache[key]

    @Synchronized
    fun put(key: Int, bitmap: ImageBitmap) {
        cache[key] = bitmap
    }
}

internal fun prewarmSettingsColdStartAssets(
    context: android.content.Context,
    palette: AppPalette,
) {
    val isLight = palette.isLight
    val heroRes = R.drawable.settings_hero
    // 1. Decode Settings Hero lossless PNG off the UI thread so Tab 3 Frame 0 never hits synchronous painterResource() decode.
    SettingsHeroBitmapCache.prewarm(context, heroRes)
    // 2. Populate extracted hero color cache off-thread before Tab 3 mounts so Frame 0 glow/backdrop never re-bakes.
    val colors = SettingsHeroExtractedColorCache.get(heroRes) ?: runCatching {
        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
        val bmp = BitmapFactory.decodeResource(context.resources, heroRes, opts)
        if (bmp != null) {
            try {
                CoverAssetCache.extractVibrantColorPair(bmp)?.let { SettingsHeroTheme.themed(it) }
            } finally {
                bmp.recycle()
            }
        } else {
            null
        }
    }.getOrNull()?.also { themed ->
        SettingsHeroExtractedColorCache.put(heroRes, themed)
        SettingsHeroTheme.update(themed)
    } ?: (SettingsHeroTheme.primary to SettingsHeroTheme.secondary)

    // 3. Pre-render the 1/4-res Settings skylight bitmap off the UI thread so Tab 3 first draw is 0.00ms CPU.
    val dm = context.resources.displayMetrics
    val fullW = dm.widthPixels.coerceAtLeast(360)
    val fullH = dm.heightPixels.coerceAtLeast(640)
    val baseCanvas = iosSettingsCanvasBackground(palette)
    fun systemDimenPx(name: String): Int = runCatching {
        val id = context.resources.getIdentifier(name, "dimen", "android")
        if (id > 0) context.resources.getDimensionPixelSize(id) else 0
    }.getOrDefault(0)
    val topGlowHeightPx = systemDimenPx("status_bar_height") + (166f * dm.density).roundToInt()
    SettingsAtmosphereGlowBitmapCache.getOrRender(
        fullW = fullW,
        fullH = fullH,
        baseCanvas = baseCanvas,
        accentColor = colors.first,
        isLight = isLight,
        topGlowHeightPx = topGlowHeightPx,
    )
}

internal fun settingsAtmosphereGlowSignature(
    isLight: Boolean,
    accentColor: Color,
    topGlowHeightPx: Int,
    surfaceMaterial: SurfaceMaterialMode,
    glassBlurLevel: Float,
): Long {
    var signature = if (isLight) 1L else 0L
    signature = 31L * signature + accentColor.toArgb().toLong()
    signature = 31L * signature + topGlowHeightPx.toLong()
    signature = 31L * signature + surfaceMaterial.ordinal.toLong()
    signature = 31L * signature + (glassBlurLevel * 100f).roundToInt().toLong()
    return signature
}

internal object SettingsAtmosphereGlowBitmapCache {
    private val cache = object : LinkedHashMap<Long, ImageBitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ImageBitmap>?): Boolean = size > 6
    }

    @Synchronized
    fun getOrRender(
        fullW: Int,
        fullH: Int,
        baseCanvas: Color,
        accentColor: Color,
        isLight: Boolean,
        topGlowHeightPx: Int,
        bottomGlowColor: Color = accentColor,
        bottomGlowHeightPx: Int = (fullH * 0.22f).roundToInt(),
    ): ImageBitmap {
        val dsW = (fullW / 4).coerceIn(64, 360)
        val dsH = (fullH / 4).coerceIn(64, 720)
        var key = dsW.toLong()
        key = 31L * key + dsH.toLong()
        key = 31L * key + baseCanvas.toArgb().toLong()
        key = 31L * key + accentColor.toArgb().toLong()
        key = 31L * key + bottomGlowColor.toArgb().toLong()
        key = 31L * key + if (isLight) 1L else 0L
        key = 31L * key + topGlowHeightPx.toLong()
        key = 31L * key + bottomGlowHeightPx.toLong()
        cache[key]?.let { return it }

        val bmp = android.graphics.Bitmap.createBitmap(dsW, dsH, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(baseCanvas.toArgb())

        val w = dsW.toFloat()
        val h = dsH.toFloat()
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.DITHER_FLAG)
        val verticalScale = dsH.toFloat() / fullH.coerceAtLeast(1).toFloat()
        val topHeight = (topGlowHeightPx * verticalScale).coerceIn(1f, h)
        val topPeakAlpha = if (isLight) 0.085f else 0.095f
        paint.shader = android.graphics.LinearGradient(
            0f,
            0f,
            0f,
            topHeight,
            intArrayOf(
                accentColor.copy(alpha = topPeakAlpha).toArgb(),
                accentColor.copy(alpha = topPeakAlpha * 0.36f).toArgb(),
                accentColor.copy(alpha = 0f).toArgb(),
            ),
            floatArrayOf(0f, 0.52f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, topHeight, paint)

        if (!isLight && bottomGlowHeightPx > 1) {
            val botHeight = (bottomGlowHeightPx * verticalScale).coerceIn(1f, h)
            val botTop = (h - botHeight).coerceAtLeast(0f)
            val botPeakAlpha = 0.22f
            paint.shader = android.graphics.LinearGradient(
                0f,
                botTop,
                0f,
                h,
                intArrayOf(
                    bottomGlowColor.copy(alpha = 0f).toArgb(),
                    bottomGlowColor.copy(alpha = botPeakAlpha * 0.34f).toArgb(),
                    bottomGlowColor.copy(alpha = botPeakAlpha).toArgb(),
                ),
                floatArrayOf(0f, 0.56f, 1f),
                android.graphics.Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, botTop, w, h, paint)
        }

        val imageBitmap = bmp.asImageBitmap()
        cache[key] = imageBitmap
        return imageBitmap
    }
}

/**
 * 设置页氛围光背景：与主舞台完全同参数的顶部线性天光 + 深色模式底部 Dock 氛围光。
 * 1/4 分辨率抖动烘焙后，可见背景、玻璃预模糊与 Hero 过渡共用同一张位图。
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun SettingsThemeAtmosphereGlow(
    palette: AppPalette,
    accentColor: Color,
    topGlowHeightPx: Int,
) {
    val isLight = palette.isLight
    val baseCanvas = iosSettingsCanvasBackground(palette)
    val bottomGlowColor = remember(palette.primary, palette.primarySoft) {
        lerpColor(palette.primary, palette.primarySoft, 0.35f)
    }
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val dockBottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(navBottom)
    val density = LocalDensity.current
    val bottomGlowHeightPx = with(density) { (dockBottom + 160.dp).roundToPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val wPx = size.width.roundToInt()
                val hPx = size.height.roundToInt()
                if (wPx <= 1 || hPx <= 1) return@drawBehind
                val bmp = SettingsAtmosphereGlowBitmapCache.getOrRender(
                    fullW = wPx,
                    fullH = hPx,
                    baseCanvas = baseCanvas,
                    accentColor = accentColor,
                    isLight = isLight,
                    topGlowHeightPx = topGlowHeightPx,
                    bottomGlowColor = bottomGlowColor,
                    bottomGlowHeightPx = bottomGlowHeightPx,
                )
                drawImage(
                    image = bmp,
                    dstSize = IntSize(wPx, hPx),
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                )
            },
    )
}

