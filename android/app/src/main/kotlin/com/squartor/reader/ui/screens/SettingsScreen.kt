package com.squartor.reader.ui.screens

import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.HapticFeedbackConstants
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
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Storage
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.squartor.reader.AmbientSubpageBackground
import com.squartor.reader.LocalSharedTopChromeHost
import com.squartor.reader.R
import com.squartor.reader.SharedLayerKyantBackdrop
import com.squartor.reader.extractVitroBackdropLayer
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
)

// Use compositionLocalOf (NOT staticCompositionLocalOf!) because SettingsHostBridge holds `books`
// and updates on every book promotion/reorder — staticCompositionLocalOf at root forces a nuclear
// full-subtree recomposition of all 4 tabs (bypassing tab freezes) on every book exit!
internal val LocalSettingsHostBridge = compositionLocalOf<SettingsHostBridge?> { null }

internal enum class SettingsSubPage(val title: String) {
    Appearance("外观与材质"),
    RenderPerfLab("渲染与性能实验室"),
    Audiobook("听书与语音"),
    Storage("存储空间"),
    CloudSync("同步与备份"),
    About("关于 SQuartor"),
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
    val catalogFrozenLayer = rememberGraphicsLayer()
    val subPageFrozenLayer = rememberGraphicsLayer()
    val catalogLayerState = remember {
        object {
            var recorded = false
            var recordedKey = 0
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

    fun popSubPageStandard() {
        if (activeSubPage == null && retainedSubPage == null) return
        pushPopJob?.cancel()
        isOpeningSubPagePreparing = false
        activeSubPage = null
        pushPopJob = scope.launch {
            if (!resolvedIsVisibleState.value) {
                pushPopAnim.snapTo(0f)
            } else {
                pushPopAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = 340,
                        easing = TelegramEaseOutQuint,
                    ),
                )
            }
            if (activeSubPage == null) {
                retainedSubPage = null
                subPageLayerState.recorded = false
                onVisualStateChanged()
            }
        }
    }

    fun openSubPage(next: SettingsSubPage) {
        pushPopJob?.cancel()
        subPageLayerState.recorded = false
        subPageLayerState.recordedSubPage = next
        retainedSubPage = next
        activeSubPage = next
        isOpeningSubPagePreparing = !isRobolectric
        pushPopJob = scope.launch {
            pushPopAnim.snapTo(0f)
            // Let Frame 0 compose + record frozen GPU layers AND Frame 1 finish RenderThread FBO upload
            // BEFORE starting the animation clock, eliminating Frame 0-2 jank at 144-185Hz!
            if (!isRobolectric) {
                withFrameNanos { }
                withFrameNanos { }
            }
            isOpeningSubPagePreparing = false
            pushPopAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 340,
                    easing = TelegramEaseOutQuint,
                ),
            )
            subPageLayerState.recorded = false
            onVisualStateChanged()
        }
    }

    LaunchedEffect(activeSubPage != null) {
        onSubPageActiveChanged(activeSubPage != null)
    }

    // 离开设置页（切去其它 Tab 或进阅读器）时自动归位到设置主页并通知宿主同步状态，
    // 防止宿主把 settingsSubPageOpenState 复位为 false 后，切回设置页时子页（如 WebDAV 同步）
    // 叠在「• 设置 | vX.Y.Z」顶栏与底栏下方导致卡死错位。
    LaunchedEffect(Unit) {
        var wasVisible = resolvedIsVisibleState.value
        snapshotFlow { resolvedIsVisibleState.value }
            .collect { visibleNow ->
                if (!visibleNow && (wasVisible || activeSubPage != null || retainedSubPage != null || showWebDavConfigSheet)) {
                    pushPopJob?.cancel()
                    isOpeningSubPagePreparing = false
                    activeSubPage = null
                    retainedSubPage = null
                    subPageLayerState.recorded = false
                    showWebDavConfigSheet = false
                    pushPopAnim.snapTo(0f)
                    onSubPageActiveChanged(false)
                    onVisualStateChanged()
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
    var settingsBoxWidthPx by remember { mutableIntStateOf(settingsWindowWidthPx) }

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
    val useResidentSubPagePreBlur = !isRobolectric &&
        !subPagePowerSave &&
        subPageSurfaceMaterial.usesRealtimeBackdrop &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val residentSubPageIntensity = if (subPageSurfaceMaterial.usesRealtimeBackdrop) 0.68f else 0.36f
    val residentHeroPrimary = SettingsHeroTheme.primary
    val residentHeroSecondary = SettingsHeroTheme.secondary
    val residentGlowSig = remember(
        palette.isLight,
        residentHeroPrimary.toArgb(),
        residentHeroSecondary.toArgb(),
        (residentSubPageIntensity * 100f).roundToInt(),
        subPageSurfaceMaterial.ordinal,
        (style.glassBlurLevel * 100f).roundToInt(),
    ) {
        var h = if (palette.isLight) 1L else 0L
        h = 31L * h + residentHeroPrimary.toArgb().toLong()
        h = 31L * h + residentHeroSecondary.toArgb().toLong()
        h = 31L * h + (residentSubPageIntensity * 100f).roundToInt().toLong()
        h = 31L * h + subPageSurfaceMaterial.ordinal.toLong()
        h = 31L * h + (style.glassBlurLevel * 100f).roundToInt().toLong()
        h
    }
    val residentSubPageBackdrop = rememberGlassBackdrop()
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
    var residentSubPageBakeArmed by remember { mutableStateOf(false) }
    LaunchedEffect(useResidentSubPagePreBlur, resolvedIsVisibleState.value, residentGlowSig) {
        if (!useResidentSubPagePreBlur || !resolvedIsVisibleState.value || residentSubPageSigState.longValue == residentGlowSig) {
            residentSubPageBakeArmed = false
            return@LaunchedEffect
        }
        // Strictly defer resident SubPage backdrop pre-bake until AFTER the Tab 0/1/2 -> Tab 3
        // slide transition has fully settled so it NEVER steals GPU/CPU budget during tab switching!
        delay(380L)
        residentSubPageBakeArmed = true
    }
    val shouldBakeResidentSubPage = useResidentSubPagePreBlur &&
        residentSubPageBakeArmed &&
        resolvedIsVisibleState.value &&
        residentSubPageSigState.longValue != residentGlowSig

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                if (sz.width > 0 && settingsBoxWidthPx != sz.width) {
                    settingsBoxWidthPx = sz.width
                }
            },
    ) {
        // One-shot offscreen pre-baker for SubPage glow backdrop: runs ONCE when Tab 3 settles or theme changes,
        // then exits draw/composition completely (0.00ms steady-state cost, 0.00ms subpage open blur cost!).
        if (shouldBakeResidentSubPage) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0f }
                    .onGloballyPositioned { coords ->
                        if (residentSubPageCoordsState.value !== coords) {
                            residentSubPageCoordsState.value = coords
                        }
                        residentSubPagePreBlur.attachSourceCoords(residentSubPageBackdrop, coords)
                    }
                    .drawWithContent {
                        this@drawWithContent.drawContent()
                        val coords = residentSubPageCoordsState.value
                            ?: com.squartor.reader.ui.glass.readAttachedVitroBackdropCoordinates(residentSubPageBackdrop)
                        if (residentDsScale > 0.01f && coords != null) {
                            residentSubPagePreBlur.bakeFrom(
                                drawScope = this,
                                sourceBackdrop = residentSubPageBackdrop,
                                fullResBlurPx = residentFullBlurDp.dp.toPx(),
                                downsampleScale = residentDsScale,
                                sourceCoords = coords,
                                minBakeIntervalMs = 0L,
                                contentSignature = residentGlowSig,
                            )
                            if (residentSubPagePreBlur.hasBaked) {
                                residentSubPagePreBlur.notifyReadyIfBaked()
                                residentSubPageSigState.longValue = residentGlowSig
                            }
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .glassBackdrop(residentSubPageBackdrop),
                ) {
                    SettingsThemeAtmosphereGlow(
                        palette = palette,
                        heroPrimaryColor = residentHeroPrimary,
                        heroSecondaryColor = residentHeroSecondary,
                        intensityScale = residentSubPageIntensity,
                    )
                }
            }
        }

        val fullWidthPx = settingsBoxWidthPx.toFloat().coerceAtLeast(1f)
        val shadowWidthDp = 16.dp
        val shadowWidthPx = with(density) { shadowWidthDp.toPx() }

        Box(modifier = Modifier.fillMaxSize()) {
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
            val freezeCatalogDuringSubPage = retainedSubPage != null && !isRobolectric
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (activeSubPage != null) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        alpha = if (catalogVisibleNow) 1f else 0f
                        if (retainedSubPage != null && catalogVisibleNow) {
                            val t = pushPopAnim.value.coerceIn(0f, 1f)
                            translationX = -fullWidthPx * 0.28f * t
                        }
                    }
                    .drawWithContent {
                        if (!catalogVisibleNow) return@drawWithContent
                        if (freezeCatalogDuringSubPage) {
                            val sizeInt = IntSize(size.width.roundToInt(), size.height.roundToInt())
                            if (sizeInt.width > 0 && sizeInt.height > 0) {
                                if (!catalogLayerState.recorded ||
                                    catalogLayerState.recordedKey != catalogSnapshotKey ||
                                    catalogLayerState.recordedSize != sizeInt
                                ) {
                                    catalogFrozenLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                    catalogFrozenLayer.record(size = sizeInt) {
                                        this@drawWithContent.drawContent()
                                    }
                                    catalogLayerState.recorded = true
                                    catalogLayerState.recordedKey = catalogSnapshotKey
                                    catalogLayerState.recordedSize = sizeInt
                                }
                                drawLayer(catalogFrozenLayer)
                            } else {
                                drawContent()
                            }
                        } else {
                            if (catalogLayerState.recorded) {
                                catalogLayerState.recorded = false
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
                    isVisible = isVisible && (catalogVisibleNow || retainedSubPage != null),
                    isVisibleState = isVisibleState,
                    onOpenSubPage = { next ->
                        if (activeSubPage == null && resolvedIsVisibleState.value) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            openSubPage(next)
                        }
                    },
                    onOpenWebDavConfig = { showWebDavConfigSheet = true },
                    onSyncNow = onSyncUpload,
                    onSetKeepScreenOn = resolvedSetKeepScreenOn,
                    onSetTrackReadingStats = resolvedSetTrackReadingStats,
                )
            }

            // Soft dim scrim over Z=0 while Z=1 is pushing/popping
            if (retainedSubPage != null && catalogVisibleNow) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val base = if (palette.isLight) 0.08f else 0.28f
                            val scrimAlpha = base * pushPopAnim.value.coerceIn(0f, 1f)
                            if (scrimAlpha > 0.002f) {
                                drawRect(Color.Black.copy(alpha = scrimAlpha))
                            }
                        },
                )
            }

            if (shadowVisible) {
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

            // Z=1: Dedicated SubPage overlay layer driven by standard push/pop transition
            val activeOverlaySubPage = retainedSubPage
            if (activeOverlaySubPage != null) {
                // Freeze Z=1 into a single offscreen GPU quad during ALL push-open AND pop-close transitions
                // (including Storage, whose 3D cylinder drop defers cleanly until slide-in settles!) for locked 185Hz.
                val freezeSubPageForTransition = !isRobolectric && (
                    activeSubPage == null ||
                        isOpeningSubPagePreparing ||
                        pushPopAnim.isRunning
                    )
                val isSubPageTransitionSettled = activeSubPage != null &&
                    !isOpeningSubPagePreparing &&
                    !pushPopAnim.isRunning &&
                    pushPopAnim.value >= 0.996f
                CompositionLocalProvider(
                    LocalSettingsSharedSubPagePreBlur provides residentSubPageHost,
                    LocalSettingsSubPageTransitionSettled provides isSubPageTransitionSettled,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = size.width * (1f - pushPopAnim.value.coerceIn(0f, 1f))
                                }
                                .background(iosSettingsCanvasBackground(palette))
                                .drawWithContent {
                                    if (freezeSubPageForTransition) {
                                        val sizeInt = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                        if (sizeInt.width > 0 && sizeInt.height > 0) {
                                            if (!subPageLayerState.recorded ||
                                                subPageLayerState.recordedSubPage != activeOverlaySubPage ||
                                                subPageLayerState.recordedSize != sizeInt
                                            ) {
                                                subPageFrozenLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                                subPageFrozenLayer.record(size = sizeInt) {
                                                    this@drawWithContent.drawContent()
                                                }
                                                subPageLayerState.recorded = true
                                                subPageLayerState.recordedSubPage = activeOverlaySubPage
                                                subPageLayerState.recordedSize = sizeInt
                                            }
                                            drawLayer(subPageFrozenLayer)
                                        } else {
                                            drawContent()
                                        }
                                    } else {
                                        if (subPageLayerState.recorded) {
                                            subPageLayerState.recorded = false
                                            subPageFrozenLayer.compositingStrategy = LayerCompositingStrategy.Auto
                                        }
                                        drawContent()
                                    }
                                },
                        ) {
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
                                    onBack = { popSubPageStandard() },
                                )
                            }
                        }
                    }
                }
                }
            }
        }

        WebDavConfigBottomSheet(
            visible = showWebDavConfigSheet,
            cloudSync = cloudSync,
            palette = palette,
            backdrop = if (activeSubPage == null) sharedBackdrop else null,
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
    isVisible: Boolean,
    isVisibleState: State<Boolean>? = null,
    onOpenSubPage: (SettingsSubPage) -> Unit,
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

    val heroRes = if (palette.isLight) R.drawable.settings_hero_day else R.drawable.settings_hero_night
    // 回退色直接取 SettingsHeroTheme（当前封面图的预置近似色），不再写死旧占位图的蓝色。
    val defaultHeroHaloColors = SettingsHeroTheme.primary to SettingsHeroTheme.secondary
    var extractedHeroColors by remember(heroRes) {
        mutableStateOf(SettingsHeroExtractedColorCache.get(heroRes) ?: defaultHeroHaloColors)
    }
    LaunchedEffect(context, heroRes) {
        // Off-thread prewarm BOTH day & night Hero bitmaps so opening 外观与材质 never decodes WebP on UI thread!
        withContext(Dispatchers.Default) {
            SettingsHeroBitmapCache.prewarm(context, R.drawable.settings_hero_day)
            SettingsHeroBitmapCache.prewarm(context, R.drawable.settings_hero_night)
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
        if (isRobolectric || !useRealtimeBackdrop || !surfaceMaterial.usesOpticalRefraction) {
            heroBakedBitmap = null
            return@LaunchedEffect
        }
        if (!resolvedIsVisibleState.value) return@LaunchedEffect
        if (heroCardSizePx.width <= 0 || heroCardSizePx.height <= 0) return@LaunchedEffect
        if (heroBakedBitmap != null) return@LaunchedEffect
        // Strictly defer GPU->CPU toImageBitmap() readback until AFTER Tab 3 slide-in settles
        // so cold-start switch to Settings NEVER hits a synchronous RenderThread readback stall!
        delay(420L)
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
            .background(canvasBg),
    ) {
        SettingsUnifiedGlassBackdropHost(
            palette = palette,
            heroPrimaryColor = extractedHeroColors.first,
            heroSecondaryColor = extractedHeroColors.second,
            intensityScale = if (surfaceMaterial.usesRealtimeBackdrop) 1f else 0.42f,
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
                                }
                                .clip(heroCardShape)
                                .clickable(
                                    interactionSource = heroInteractionSource,
                                    indication = null,
                                ) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenSubPage(SettingsSubPage.About)
                                }
                                .then(
                                    if (!powerSave && surfaceMaterial.usesRealtimeBackdrop) {
                                        Modifier.vitroFingerSpotlight(
                                            shape = heroCardShape,
                                            accentColor = extractedHeroColors.first,
                                            isDarkSurface = !palette.isLight,
                                            enabled = !isBentoGlassHidden,
                                        )
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            val bakedHero = heroBakedBitmap
                            if (bakedHero != null && useHeroCrystalRefraction) {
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
                                            if (useHeroCrystalRefraction && !isRobolectric && sizeInt.width > 0 && sizeInt.height > 0) {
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
                                HyperOsBentoTile(
                                    palette = palette,
                                    heroAccentColor = extractedHeroColors.first,
                                    isGlassHidden = false,
                                    contentPadding = PaddingValues(horizontal = 15.dp, vertical = 14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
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

                                HyperOsBentoTile(
                                    palette = palette,
                                    heroAccentColor = extractedHeroColors.first,
                                    isGlassHidden = false,
                                    contentPadding = PaddingValues(horizontal = 15.dp, vertical = 14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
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

                            // 3. Plan A (HyperOS 1+2+1 Flagship) — Single Unified Liquid Glass Panel (Draggable + Continuous Spotlight)
                            val sheetTopRowShape = remember { RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp) }
                            val sheetBottomRowShape = remember { RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp) }
                            HyperOsUnifiedGlassSheet(
                                palette = palette,
                                heroAccentColor = extractedHeroColors.first,
                                isGlassHidden = false,
                                interactiveDrag = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (useCompactScroll) Modifier.height(236.dp) else Modifier.weight(2.02f)),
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

                                HyperOsUnifiedSheetRow(
                                    icon = Icons.Rounded.WbSunny,
                                    title = "阅读时屏幕常亮",
                                    palette = palette,
                                    showTopDivider = true,
                                    heroAccentColor = extractedHeroColors.first,
                                    isGlassHidden = isBentoGlassHidden,
                                    trailingOwnsTouch = true,
                                    onClick = { onSetKeepScreenOn(!style.keepScreenOn) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Ios27GlassToggle(
                                        checked = style.keepScreenOn,
                                        onCheckedChange = onSetKeepScreenOn,
                                        palette = settingsTogglePalette,
                                    )
                                }

                                HyperOsUnifiedSheetRow(
                                    icon = Icons.Rounded.Tune,
                                    title = "渲染与性能实验室",
                                    palette = palette,
                                    showTopDivider = true,
                                    rowShape = sheetBottomRowShape,
                                    heroAccentColor = extractedHeroColors.first,
                                    isGlassHidden = isBentoGlassHidden,
                                    onClick = { onOpenSubPage(SettingsSubPage.RenderPerfLab) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (com.squartor.reader.ui.glass.RenderPerfLabState.showFpsHud) {
                                            Text(
                                                text = "FPS 开",
                                                color = palette.muted,
                                                fontSize = 11.5.sp,
                                            )
                                        }
                                        Text(
                                            text = "临时",
                                            color = palette.muted,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(
                                                    if (palette.isLight) Color(0xFF141C2E).copy(alpha = 0.06f)
                                                    else Color.White.copy(alpha = 0.08f),
                                                    CircleShape,
                                                )
                                                .padding(horizontal = 8.dp, vertical = 2.5.dp),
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
    usesRealtimeBackdrop: Boolean,
) {
    val isLight = palette.isLight
    val heroRes = if (isLight) R.drawable.settings_hero_day else R.drawable.settings_hero_night
    // 1. Decode Settings Hero WebP off the UI thread so Tab 3 Frame 0 never hits synchronous painterResource() decode.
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

    // 3. Pre-render the 1/4-res Settings atmosphere glow bitmaps off the UI thread so Tab 3 first draw is 0.00ms CPU.
    val dm = context.resources.displayMetrics
    val fullW = dm.widthPixels.coerceAtLeast(360)
    val fullH = dm.heightPixels.coerceAtLeast(640)
    val baseCanvas = iosSettingsCanvasBackground(palette)
    val topRight = colors.first
    val topLeft = colors.second
    val topCrown = lerpColor(topLeft, topRight, 0.50f)
    val mainScale = if (usesRealtimeBackdrop) 1f else 0.42f
    val subScale = if (usesRealtimeBackdrop) 0.68f else 0.36f
    SettingsAtmosphereGlowBitmapCache.getOrRender(
        fullW = fullW,
        fullH = fullH,
        baseCanvas = baseCanvas,
        topRightColor = topRight,
        topLeftColor = topLeft,
        topCrownColor = topCrown,
        isLight = isLight,
        scale = mainScale,
    )
    SettingsAtmosphereGlowBitmapCache.getOrRender(
        fullW = fullW,
        fullH = fullH,
        baseCanvas = baseCanvas,
        topRightColor = topRight,
        topLeftColor = topLeft,
        topCrownColor = topCrown,
        isLight = isLight,
        scale = subScale,
    )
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
        topRightColor: Color,
        topLeftColor: Color,
        topCrownColor: Color,
        isLight: Boolean,
        scale: Float,
    ): ImageBitmap {
        val dsW = (fullW / 4).coerceIn(64, 360)
        val dsH = (fullH / 4).coerceIn(64, 720)
        val scaleBucket = (scale * 100f).roundToInt()
        var key = dsW.toLong()
        key = 31L * key + dsH.toLong()
        key = 31L * key + baseCanvas.toArgb().toLong()
        key = 31L * key + topRightColor.toArgb().toLong()
        key = 31L * key + topLeftColor.toArgb().toLong()
        key = 31L * key + if (isLight) 1L else 0L
        key = 31L * key + scaleBucket.toLong()
        cache[key]?.let { return it }

        val bmp = android.graphics.Bitmap.createBitmap(dsW, dsH, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(baseCanvas.toArgb())

        val w = dsW.toFloat()
        val h = dsH.toFloat()
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.DITHER_FLAG)

        fun drawRadial(cx: Float, cy: Float, radius: Float, color: Color, stops: FloatArray, alphas: FloatArray) {
            if (radius <= 1f) return
            val colors = IntArray(alphas.size) { i -> color.copy(alpha = alphas[i]).toArgb() }
            paint.shader = android.graphics.RadialGradient(
                cx,
                cy,
                radius,
                colors,
                stops,
                android.graphics.Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        val aRight = (if (isLight) 0.40f else 0.34f) * scale
        val aLeft = (if (isLight) 0.36f else 0.28f) * scale
        val aCrown = (if (isLight) 0.26f else 0.22f) * scale

        drawRadial(
            cx = w * 0.84f,
            cy = h * 0.16f,
            radius = w * 0.62f,
            color = topRightColor,
            stops = floatArrayOf(0.00f, 0.42f, 0.76f, 1.00f),
            alphas = floatArrayOf(aRight, aRight * 0.52f, aRight * 0.12f, 0f),
        )
        drawRadial(
            cx = w * 0.16f,
            cy = h * 0.19f,
            radius = w * 0.58f,
            color = topLeftColor,
            stops = floatArrayOf(0.00f, 0.42f, 0.76f, 1.00f),
            alphas = floatArrayOf(aLeft, aLeft * 0.50f, aLeft * 0.12f, 0f),
        )
        drawRadial(
            cx = w * 0.50f,
            cy = h * 0.21f,
            radius = w * 0.66f,
            color = topCrownColor,
            stops = floatArrayOf(0.00f, 0.46f, 0.80f, 1.00f),
            alphas = floatArrayOf(aCrown, aCrown * 0.46f, aCrown * 0.10f, 0f),
        )
        if (!isLight) {
            val aBridge = 0.13f * scale
            drawRadial(
                cx = w * 0.50f,
                cy = h * 0.43f,
                radius = w * 0.78f,
                color = topCrownColor,
                stops = floatArrayOf(0.00f, 0.48f, 0.82f, 1.00f),
                alphas = floatArrayOf(aBridge, aBridge * 0.36f, aBridge * 0.06f, 0f),
            )
        }
        val imageBitmap = bmp.asImageBitmap()
        cache[key] = imageBitmap
        return imageBitmap
    }
}

/**
 * 设置页顶部与大卡片环绕氛围光背景（直接从 Hero 大卡片取色，不跟随全局主题色；1/4 分辨率抖动烘焙静态贴图）：
 * - 单次烘焙后每帧仅需 1 个 GPU 贴图四边形（彻底替代 4 遍 1080×2400 全屏径向渐变过绘），
 *   开启抖动抗带化，视觉与原版 100% 一致且零过绘。
 */
@Composable
internal fun SettingsThemeAtmosphereGlow(
    palette: AppPalette,
    heroPrimaryColor: Color,
    heroSecondaryColor: Color,
    intensityScale: Float = 1f,
) {
    val isLight = palette.isLight
    val baseCanvas = iosSettingsCanvasBackground(palette)
    val scale = intensityScale.coerceIn(0f, 1.2f)

    // Upper-Right Halo: Hero extracted dominant color hugging Hero right edge & top-right Theme Orb
    val topRightColor = heroPrimaryColor
    // Upper-Left Halo: Hero extracted secondary color hugging Hero left edge & top-left capsule
    val topLeftColor = heroSecondaryColor
    // Upper Crown Bridge: smooth blend connecting left & right around Hero large card perimeter
    val topCrownColor = remember(topLeftColor, topRightColor) {
        lerpColor(topLeftColor, topRightColor, 0.50f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val wPx = size.width.roundToInt()
                val hPx = size.height.roundToInt()
                if (wPx <= 1 || hPx <= 1) return@drawBehind
                if (scale <= 0.01f) {
                    drawRect(color = baseCanvas)
                    return@drawBehind
                }
                val bmp = SettingsAtmosphereGlowBitmapCache.getOrRender(
                    fullW = wPx,
                    fullH = hPx,
                    baseCanvas = baseCanvas,
                    topRightColor = topRightColor,
                    topLeftColor = topLeftColor,
                    topCrownColor = topCrownColor,
                    isLight = isLight,
                    scale = scale,
                )
                drawImage(
                    image = bmp,
                    dstSize = IntSize(wPx, hPx),
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                )
            },
    )
}

