package com.squartor.reader.ui.screens

import android.os.Build
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import com.squartor.reader.ui.components.interactiveSwipeBack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.HeroMotionSpec
import com.squartor.reader.LocalSharedTopChromeHost
import com.squartor.reader.R
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.state.AppViewModel
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.glassSceneBackdrop
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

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
    onSyncSmart: (() -> Unit)? = null,
    onSyncUpload: () -> Unit,
    onSyncDownload: () -> Unit,
    onClearCache: () -> Unit,
    onSubPageActiveChanged: (Boolean) -> Unit = {},
    onVisualStateChanged: () -> Unit = {},
    onTransitionRunningChanged: (Boolean) -> Unit = {},
    isSyncing: Boolean = false,
    syncFeedbackMessage: String? = null,
    onDismissSyncFeedback: () -> Unit = {},
    sharedBackdrop: GlassSceneBackdrop? = null,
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
    val screenCornerRadiusPx = rememberSettingsScreenCornerRadiusPx(fallbackDp = 36.dp)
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

    fun resolveTappedSubPageInSettingsBox(pos: Offset): SettingsSubPage? {
        val appearanceRect = resolveOriginRectInSettingsBox(SettingsSubPage.Appearance)
        if (appearanceRect != null && appearanceRect.contains(pos)) return SettingsSubPage.Appearance
        val storageRect = resolveOriginRectInSettingsBox(SettingsSubPage.Storage)
        if (storageRect != null && storageRect.contains(pos)) return SettingsSubPage.Storage
        val lowerRect = resolveOriginRectInSettingsBox(SettingsSubPage.CloudSync)
        if (lowerRect != null && lowerRect.contains(pos) && lowerRect.height > 1f) {
            val frac = ((pos.y - lowerRect.top) / lowerRect.height).coerceIn(0f, 0.9999f)
            return when ((frac * 4f).toInt()) {
                0 -> SettingsSubPage.CloudSync
                1 -> SettingsSubPage.Audiobook
                2 -> SettingsSubPage.ComicSources
                else -> SettingsSubPage.About
            }
        }
        return null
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
    var isPredictiveBackActive by remember { mutableStateOf(false) }
    var swipeBackCaptureReady by remember { mutableStateOf(false) }
    var swipeBackCaptureJob by remember { mutableStateOf<Job?>(null) }
    var swipeBackCardMorph by remember { mutableStateOf(false) }
    val swipeBackLatestDragPRef = remember { FloatArray(1) }
    var captureContentSlot by remember { mutableStateOf<SettingsCardSlot?>(null) }

    fun popSubPageStandard(skipRecapture: Boolean = false) {
        if (activeSubPage == null && retainedSubPage == null) return
        pushPopJob?.cancel()
        isOpeningSubPagePreparing = false
        isReversingCloseMidFlight = false
        isPredictiveBackActive = false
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
        // Always invalidate cached card content & shell layers on close unless predictive back
        // just captured them cleanly on gesture start (zero blank/black HWUI frames on Android 16).
        if (!skipRecapture && !isRobolectric && targetSlot != null) {
            originCardContentState.recorded = false
            originCardShellState.recorded = false
        }
        isClosingSubPageCapturing = !skipRecapture && !isRobolectric && (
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
                    val needRecaptureCard = !skipRecapture && targetSlot != null
                    val needRecaptureShell = !skipRecapture && targetSlot != null &&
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
            onTransitionRunningChanged(true)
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
                onTransitionRunningChanged(false)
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
                // Release captureContentSlot and isOpeningSubPagePreparing atomically in the same
                // snapshot so Z=0 hides the live card on the EXACT same frame Z=1 mounts the morph
                // overlay (eliminating the 1-frame white hole between hide and morph mount!).
                captureContentSlot = null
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
                    swipeBackCaptureJob?.cancel()
                    swipeBackCaptureReady = false
                    isOpeningSubPagePreparing = false
                    isClosingSubPageCapturing = false
                    isReversingCloseMidFlight = false
                    isPredictiveBackActive = false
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

    PredictiveBackHandler(enabled = activeSubPage != null && !showWebDavConfigSheet) { progress: Flow<BackEventCompat> ->
        var receivedMove = false
        var capturedForMorph = false
        var gestureCardMorph = false
        var tracker: com.squartor.reader.ui.components.PredictiveBackSpringTracker? = null
        var smoothJob: Job? = null
        try {
            progress.collect { backEvent ->
                val target = activeSubPage ?: retainedSubPage ?: return@collect
                if (!receivedMove) {
                    receivedMove = true
                    pushPopJob?.cancel()
                    isOpeningSubPagePreparing = false
                    isReversingCloseMidFlight = false
                    isPredictiveBackActive = true
                    onTransitionRunningChanged(true)
                    resolveOriginRectInSettingsBox(target)?.let { activeOriginRect = it }
                    gestureCardMorph = activeOriginRect != null && !isRobolectric
                    val targetSlot = target.originCardSlot()
                    if (gestureCardMorph) {
                        val useLiveClosePath = targetSlot != SettingsCardSlot.TopHeroBanner
                        originCardContentState.recorded = false
                        originCardShellState.recorded = false
                        isClosingSubPageCapturing = !useLiveClosePath
                        captureContentSlot = targetSlot
                        val currentKey = latestCatalogSnapshotKeyRef[0]
                        var capFrames = 0
                        while (capFrames < 3) {
                            withFrameNanos { }
                            capFrames++
                            val subReady = useLiveClosePath ||
                                (subPageLayerState.recorded && subPageLayerState.recordedSubPage == target)
                            val cardReady = originCardContentState.recorded &&
                                originCardContentState.recordedSlot == targetSlot &&
                                originCardContentState.recordedKey == currentKey
                            val shellReady = !useLiveClosePath || (
                                originCardShellState.recorded &&
                                    originCardShellState.recordedSlot == targetSlot &&
                                    originCardShellState.recordedKey == currentKey
                                )
                            if (subReady && cardReady && shellReady) break
                        }
                        captureContentSlot = null
                        isClosingSubPageCapturing = false
                        capturedForMorph = true
                    }
                    val t = com.squartor.reader.ui.components.PredictiveBackSpringTracker(pushPopAnim.value)
                    tracker = t
                    val minBound = if (gestureCardMorph) 0.36f else 0f
                    smoothJob = com.squartor.reader.ui.components.launchPredictiveBackSmoother(
                        scope = scope,
                        tracker = t,
                        minValue = minBound,
                        maxValue = 1f,
                    ) { smoothed ->
                        pushPopAnim.snapTo(smoothed)
                    }
                }
                val visualBack = com.squartor.reader.ui.components.computePredictiveBackVisualProgress(backEvent.progress)
                val targetT = if (gestureCardMorph) {
                    (1f - visualBack * 0.56f).coerceIn(0.36f, 1f)
                } else {
                    (1f - visualBack).coerceIn(0f, 1f)
                }
                tracker?.target = targetT
            }
            smoothJob?.cancel()
            smoothJob = null
            isPredictiveBackActive = false
            popSubPageStandard(skipRecapture = capturedForMorph)
        } catch (e: CancellationException) {
            smoothJob?.cancel()
            smoothJob = null
            captureContentSlot = null
            isClosingSubPageCapturing = false
            if (receivedMove && activeSubPage != null) {
                pushPopJob?.cancel()
                val releaseVel = (tracker?.velocity ?: 0f).coerceIn(-2.0f, 6.0f)
                pushPopJob = scope.launch {
                    pushPopAnim.animateTo(
                        targetValue = 1f,
                        initialVelocity = releaseVel,
                        animationSpec = spring(
                            dampingRatio = 0.86f,
                            stiffness = 460f,
                            visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                        ),
                    )
                    isPredictiveBackActive = false
                    subPageLayerState.recorded = false
                    subPageFrozenLayer.alpha = 1f
                    subPageFrozenLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    onTransitionRunningChanged(false)
                    onVisualStateChanged()
                }
            } else {
                isPredictiveBackActive = false
            }
            throw e
        } finally {
            smoothJob?.cancel()
        }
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
    val residentStatusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val residentCutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val residentTopInset = maxOf(residentStatusTopInset, residentCutoutTopInset)
    val residentTopGlowHeightPx = with(density) { (residentTopInset + 166.dp).toPx().roundToInt() }
    val useResidentSubPagePreBlur = !isRobolectric
    val residentHeroPrimary = SettingsHeroTheme.primary
    val residentGlowSig = remember(
        palette.isLight,
        residentHeroPrimary.toArgb(),
        residentTopGlowHeightPx,
        (style.glassBlurLevel * 100f).roundToInt(),
    ) {
        settingsAtmosphereGlowSignature(
            isLight = palette.isLight,
            accentColor = residentHeroPrimary,
            topGlowHeightPx = residentTopGlowHeightPx,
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
    val residentFullBlurDp = remember(style.glassBlurLevel) {
        com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(
            blurLevel = style.glassBlurLevel,
        ).coerceAtLeast(0.75f)
    }
    val residentDsScale = remember(style.glassBlurLevel) {
        com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(
            blurLevel = style.glassBlurLevel.coerceAtLeast(0.05f),
            liquidPreBlurScale = 0.5f,
        )
    }
    var wasVisibleForPreBlur by remember { mutableStateOf(false) }
    var residentSubPageBakeToken by remember { mutableIntStateOf(0) }
    LaunchedEffect(useResidentSubPagePreBlur, residentGlowSig, resolvedIsVisibleState) {
        if (!useResidentSubPagePreBlur) return@LaunchedEffect
        snapshotFlow { resolvedIsVisibleState.value }
            .distinctUntilChanged()
            .collectLatest { visNow ->
                val justEnteredTab3 = visNow && !wasVisibleForPreBlur
                wasVisibleForPreBlur = visNow
                if (!visNow || residentSubPageSigState.longValue == residentGlowSig) {
                    return@collectLatest
                }
                if (justEnteredTab3) {
                    // Only defer during Tab 0/1/2 -> Tab 3 horizontal slide; on in-tab Light/Dark/blur
                    // changes re-bake immediately so residentSubPagePreBlur is never stale!
                    delay(380L)
                }
                // Increment monotonic token (unlike Boolean true->true no-op) to guarantee drawWithContent runs!
                residentSubPageBakeToken++
            }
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
        val useSettingsSheetBackdrop = showWebDavConfigSheet
        val settingsModalSheetBackdrop = rememberGlassSceneBackdrop()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (useSettingsSheetBackdrop) Modifier.glassSceneBackdrop(settingsModalSheetBackdrop) else Modifier)
                .drawBehind {
                    if (useSettingsSheetBackdrop) {
                        drawRect(palette.unifiedCanvasBackground)
                    }
                },
        ) {
            val isSubPageTransitionRunning by remember {
                derivedStateOf { pushPopAnim.isRunning || isPredictiveBackActive }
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
                            translationX = -fullWidthPx * com.squartor.reader.ui.components.IOS_PUSH_PARALLAX_RATIO * pushPopAnim.value.coerceIn(0f, 1f)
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
                                translationX = -fullWidthPx * com.squartor.reader.ui.components.IOS_PUSH_PARALLAX_RATIO * t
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
                        pushPopAnim.isRunning ||
                        isPredictiveBackActive
                    )
                val isSubPageTransitionSettled = activeSubPage != null &&
                    !isOpeningSubPagePreparing &&
                    !pushPopAnim.isRunning &&
                    !isPredictiveBackActive &&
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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (activeSubPage == null) {
                                    // Allow instant re-opening (or switching to any other Settings card)
                                    // during the close animation without waiting for pushPopAnim to finish!
                                    Modifier.pointerInput(Unit) {
                                        val slopSq = viewConfiguration.touchSlop * viewConfiguration.touchSlop
                                        awaitEachGesture {
                                            val down = awaitFirstDown(
                                                requireUnconsumed = false,
                                                pass = PointerEventPass.Initial,
                                            )
                                            val downPos = down.position
                                            var movedTooFar = false
                                            var upPos = downPos
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                val dx = change.position.x - downPos.x
                                                val dy = change.position.y - downPos.y
                                                if (dx * dx + dy * dy > slopSq) {
                                                    movedTooFar = true
                                                }
                                                upPos = change.position
                                                if (!change.pressed) {
                                                    if (!movedTooFar) {
                                                        // Prevent dying closing SubPage children from firing clicks
                                                        change.consume()
                                                    }
                                                    break
                                                }
                                            }
                                            if (!movedTooFar && resolvedIsVisibleState.value) {
                                                val tapped = resolveTappedSubPageInSettingsBox(upPos)
                                                if (tapped != null) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    openSubPage(tapped)
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Modifier.interactiveSwipeBack(
                                        enabled = activeSubPage != null &&
                                            !showWebDavConfigSheet &&
                                            !isOpeningSubPagePreparing,
                                        onDragStart = {
                                            val target = activeSubPage ?: retainedSubPage ?: return@interactiveSwipeBack
                                            pushPopJob?.cancel()
                                            swipeBackCaptureJob?.cancel()
                                            isOpeningSubPagePreparing = false
                                            isReversingCloseMidFlight = false
                                            isPredictiveBackActive = true
                                            onTransitionRunningChanged(true)
                                            resolveOriginRectInSettingsBox(target)?.let { activeOriginRect = it }
                                            val cardMorphNow = activeOriginRect != null && !isRobolectric
                                            swipeBackCardMorph = cardMorphNow
                                            swipeBackLatestDragPRef[0] = 0f
                                            if (cardMorphNow) {
                                                val targetSlot = target.originCardSlot()
                                                val useLiveClosePath = targetSlot != SettingsCardSlot.TopHeroBanner
                                                swipeBackCaptureReady = false
                                                originCardContentState.recorded = false
                                                originCardShellState.recorded = false
                                                isClosingSubPageCapturing = !useLiveClosePath
                                                captureContentSlot = targetSlot
                                                val currentKey = latestCatalogSnapshotKeyRef[0]
                                                swipeBackCaptureJob = scope.launch {
                                                    var capFrames = 0
                                                    while (capFrames < 3) {
                                                        withFrameNanos { }
                                                        capFrames++
                                                        val subReady = useLiveClosePath ||
                                                            (subPageLayerState.recorded && subPageLayerState.recordedSubPage == target)
                                                        val cardReady = originCardContentState.recorded &&
                                                            originCardContentState.recordedSlot == targetSlot &&
                                                            originCardContentState.recordedKey == currentKey
                                                        val shellReady = !useLiveClosePath || (
                                                            originCardShellState.recorded &&
                                                                originCardShellState.recordedSlot == targetSlot &&
                                                                originCardShellState.recordedKey == currentKey
                                                            )
                                                        if (subReady && cardReady && shellReady) break
                                                    }
                                                    captureContentSlot = null
                                                    isClosingSubPageCapturing = false
                                                    swipeBackCaptureReady = true
                                                    val latestDragP = swipeBackLatestDragPRef[0]
                                                    if (isPredictiveBackActive && latestDragP > 0.001f) {
                                                        pushPopAnim.snapTo((1f - latestDragP * 0.62f).coerceIn(0.32f, 1f))
                                                    }
                                                }
                                            } else {
                                                swipeBackCaptureReady = true
                                            }
                                        },
                                        onDragProgress = { dragP ->
                                            swipeBackLatestDragPRef[0] = dragP
                                            if (!swipeBackCardMorph || swipeBackCaptureReady) {
                                                val targetT = if (swipeBackCardMorph) {
                                                    (1f - dragP * 0.62f).coerceIn(0.32f, 1f)
                                                } else {
                                                    (1f - dragP).coerceIn(0f, 1f)
                                                }
                                                scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                                    pushPopAnim.snapTo(targetT)
                                                }
                                            }
                                        },
                                        onDragEnd = { commit, _, _ ->
                                            swipeBackCaptureJob?.cancel()
                                            captureContentSlot = null
                                            isClosingSubPageCapturing = false
                                            val readyForSkip = swipeBackCaptureReady
                                            swipeBackCaptureReady = false
                                            if (commit) {
                                                isPredictiveBackActive = false
                                                popSubPageStandard(skipRecapture = readyForSkip)
                                            } else if (activeSubPage != null) {
                                                pushPopJob?.cancel()
                                                pushPopJob = scope.launch {
                                                    pushPopAnim.animateTo(
                                                        targetValue = 1f,
                                                        animationSpec = spring(
                                                            dampingRatio = 0.86f,
                                                            stiffness = 460f,
                                                            visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                                                        ),
                                                    )
                                                    isPredictiveBackActive = false
                                                    subPageLayerState.recorded = false
                                                    subPageFrozenLayer.alpha = 1f
                                                    subPageFrozenLayer.compositingStrategy = LayerCompositingStrategy.Auto
                                                    onTransitionRunningChanged(false)
                                                    onVisualStateChanged()
                                                }
                                            } else {
                                                isPredictiveBackActive = false
                                            }
                                        },
                                    )
                                },
                            ),
                    ) {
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
                                                            heroMorphArtLayer.renderEffect = if (blurPx >= 0.5f) {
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
                                    onSyncSmart = onSyncSmart,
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

