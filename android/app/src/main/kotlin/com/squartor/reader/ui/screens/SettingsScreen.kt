package com.squartor.reader.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.squartor.reader.LocalSharedTopChromeHost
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
import com.squartor.reader.ui.components.PredictiveBackSubpageHost
import com.squartor.reader.ui.components.computeUnderlyingParallaxScrimAlpha
import com.squartor.reader.ui.components.computeUnderlyingParallaxTranslationX
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.glassSceneBackdrop
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import com.squartor.reader.ui.state.AppViewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    style: ReadingStyle,
    @Suppress("UNUSED_PARAMETER") fonts: List<ImportedFont>,
    cloudSync: CloudSyncSettings,
    storageStats: StorageStats,
    palette: AppPalette,
    onUpdateStyle: (ReadingStyle) -> Unit,
    onToggleBrightness: (Offset) -> Unit,
    themeRevealButtonProgress: Float = 1f,
    @Suppress("UNUSED_PARAMETER") onImportFontClick: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onDeleteFont: (ImportedFont) -> Unit,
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
    @Suppress("UNUSED_PARAMETER") sharedBackdrop: GlassSceneBackdrop? = null,
    @Suppress("UNUSED_PARAMETER") requireDockBackdrop: Boolean = false,
    isVisible: Boolean = true,
    isVisibleState: State<Boolean>? = null,
    books: List<BookEntry>? = null,
    @Suppress("UNUSED_PARAMETER") temporaryAppearanceOverride: AppearanceOverride? = null,
    wallpaperSeedColor: Color? = null,
    storageFeedbackMessage: String? = null,
    onClearStorageFeedback: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") onClearTemporaryOverride: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") onSetBrightnessPolicy: ((AppBrightnessMode) -> Unit)? = null,
    onSetThemeColorSource: ((ThemeColorSource) -> Unit)? = null,
    onSetCustomThemeColor: ((Int) -> Unit)? = null,
    onSetKeepScreenOn: ((Boolean) -> Unit)? = null,
    onSetTrackReadingStats: ((Boolean) -> Unit)? = null,
    onSetDefaultBookStorageMode: ((BookStorageMode) -> Unit)? = null,
    onReclaimRedundantCopies: (() -> Unit)? = null,
    onRequestRelinkFolderPicker: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") onPickBookFiles: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") onPickBookFolder: (() -> Unit)? = null,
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

    // Keep unused resolved setters referenced cleanly if future subpages bind directly
    @Suppress("UNUSED_VARIABLE")
    val keepScreenOnHandler = resolvedSetKeepScreenOn
    @Suppress("UNUSED_VARIABLE")
    val trackReadingStatsHandler = resolvedSetTrackReadingStats

    val latestIsVisibleParam = rememberUpdatedState(isVisible)
    val resolvedIsVisibleState = remember(isVisibleState) {
        isVisibleState ?: latestIsVisibleParam
    }
    var activeSubPage by rememberSaveable { mutableStateOf<SettingsSubPage?>(null) }
    var retainedSubPage by remember { mutableStateOf<SettingsSubPage?>(activeSubPage) }
    var nestedChildOpen by remember { mutableStateOf(false) }
    var showWebDavConfigSheet by rememberSaveable { mutableStateOf(false) }
    val subPagePresenceState = remember { mutableFloatStateOf(if (activeSubPage != null) 1f else 0f) }
    val catalogScrollState = rememberScrollState()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }

    fun openSubPage(next: SettingsSubPage) {
        nestedChildOpen = false
        retainedSubPage = next
        activeSubPage = next
    }

    fun popSubPage() {
        nestedChildOpen = false
        activeSubPage = null
    }

    val subPageHidesMainTopBar by remember {
        derivedStateOf {
            activeSubPage != null || (retainedSubPage != null && subPagePresenceState.floatValue > 0.68f)
        }
    }
    LaunchedEffect(subPageHidesMainTopBar) {
        onSubPageActiveChanged(subPageHidesMainTopBar)
    }

    val isSubPageTransitionRunning by remember {
        derivedStateOf {
            val p = subPagePresenceState.floatValue
            (activeSubPage != null || retainedSubPage != null) && p > 0.002f && p < 0.998f
        }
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

    // Support direct shortcut from Tab 0 Online Discover ("扩展与书源") into Settings -> ComicSources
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

    // Leaving Tab 3 resets subpage & sheet state synchronously so host chrome never desyncs on return.
    LaunchedEffect(Unit) {
        var wasVisible = resolvedIsVisibleState.value
        snapshotFlow { resolvedIsVisibleState.value }
            .collect { visibleNow ->
                val hadOpenOverlay = activeSubPage != null ||
                    retainedSubPage != null ||
                    showWebDavConfigSheet ||
                    subPagePresenceState.floatValue > 0.001f
                if (!visibleNow && hadOpenOverlay) {
                    activeSubPage = null
                    retainedSubPage = null
                    nestedChildOpen = false
                    showWebDavConfigSheet = false
                    subPagePresenceState.floatValue = 0f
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

    // Publish Tab 3 (设置) callbacks & unique version badge to the unified 4-tab SharedTopChromeHost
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

    // Pre-bake ONE shared resident SubPage glow backdrop while idle on Tab 3 so pushing ANY subpage
    // skips full-screen FBO allocation, Gaussian blur, and Frame-1 notifyReadyIfBaked recomposition.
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
    val settingsRootCoordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val residentSubPageCoordsState = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val residentSubPageSigState = remember { mutableLongStateOf(0L) }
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
                    delay(380L)
                }
                residentSubPageBakeToken++
            }
    }

    val catalogGlassEnv = remember { SettingsCatalogGlassEnv() }
    val subPageCanvasBg = remember(palette) { iosSettingsCanvasBackground(palette) }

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
            .drawWithContent {
                val bakeToken = residentSubPageBakeToken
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
            // Z=0: Permanently mounted MainSettingsCatalog with standard iOS -33% parallax + depth scrim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (activeSubPage != null) Modifier.clearAndSetSemantics {} else Modifier)
                    .drawWithContent {
                        val p = subPagePresenceState.floatValue.coerceIn(0f, 1f)
                        if (p < 0.999f) {
                            drawContent()
                            if (p > 0.001f) {
                                val scrimA = computeUnderlyingParallaxScrimAlpha(
                                    foregroundPresence = p,
                                    isLight = palette.isLight,
                                )
                                if (scrimA > 0.001f) {
                                    drawRect(Color.Black.copy(alpha = scrimA))
                                }
                            }
                        }
                    }
                    .graphicsLayer {
                        val p = subPagePresenceState.floatValue.coerceIn(0f, 1f)
                        translationX = if (p > 0.001f) {
                            computeUnderlyingParallaxTranslationX(
                                widthPx = size.width,
                                foregroundPresence = p,
                            )
                        } else {
                            0f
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
                    isVisible = isVisible && (activeSubPage == null || subPagePresenceState.floatValue < 0.999f),
                    isVisibleState = isVisibleState,
                    onOpenSubPage = { next ->
                        if (resolvedIsVisibleState.value) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            openSubPage(next)
                        }
                    },
                )
            }

            // Z=1: Canonical Option B iOS Horizontal Push & Predictive Back SubPage Host
            val activeOverlaySubPage = activeSubPage ?: retainedSubPage
            PredictiveBackSubpageHost(
                visible = activeSubPage != null,
                backEnabled = activeSubPage != null && !showWebDavConfigSheet && !nestedChildOpen,
                isLight = palette.isLight,
                onDismiss = { popSubPage() },
                onPresenceChanged = { p ->
                    subPagePresenceState.floatValue = p
                    if (p <= 0.001f && activeSubPage == null && retainedSubPage != null) {
                        retainedSubPage = null
                        nestedChildOpen = false
                        onVisualStateChanged()
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                val page = activeOverlaySubPage ?: return@PredictiveBackSubpageHost
                val isSubPageTransitionSettled by remember {
                    derivedStateOf { activeSubPage != null && subPagePresenceState.floatValue >= 0.996f }
                }
                CompositionLocalProvider(
                    LocalSettingsSharedSubPagePreBlur provides residentSubPageHost,
                    LocalSettingsSubPageTransitionSettled provides isSubPageTransitionSettled,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(subPageCanvasBg),
                    ) {
                        when (page) {
                            SettingsSubPage.Appearance -> {
                                AppearanceAndGlassSubPage(
                                    style = style,
                                    palette = palette,
                                    books = resolvedBooks,
                                    wallpaperSeedColor = resolvedWallpaperSeed,
                                    onUpdateStyle = onUpdateStyle,
                                    onSetThemeColorSource = resolvedSetThemeColorSource,
                                    onSetCustomThemeColor = resolvedSetCustomThemeColor,
                                    onBack = { popSubPage() },
                                )
                            }

                            SettingsSubPage.RenderPerfLab -> {
                                RenderPerfLabSubPage(
                                    style = style,
                                    palette = palette,
                                    onBack = { popSubPage() },
                                )
                            }

                            SettingsSubPage.Audiobook -> {
                                AudiobookSettingsSubPage(
                                    ttsSettings = resolvedTtsSettings,
                                    availableVoices = resolvedAvailableTtsVoices,
                                    palette = palette,
                                    onEnsureVoicesLoaded = resolvedOnEnsureTtsVoicesLoaded,
                                    onUpdateTtsSettings = resolvedOnUpdateTtsSettings,
                                    onBack = { popSubPage() },
                                )
                            }

                            SettingsSubPage.ComicSources -> {
                                ComicSourcesSubPage(
                                    style = style,
                                    onUpdateStyle = onUpdateStyle,
                                    palette = palette,
                                    onBack = { popSubPage() },
                                    onNestedChildActiveChanged = { nestedChildOpen = it },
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
                                    onBack = { popSubPage() },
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
                                    onBack = { popSubPage() },
                                )
                            }

                            SettingsSubPage.About -> {
                                AboutSubPage(
                                    palette = palette,
                                    bookCount = resolvedBooks.size,
                                    onApplyImportedStyle = onUpdateStyle,
                                    onBack = { popSubPage() },
                                    onNestedChildActiveChanged = { nestedChildOpen = it },
                                )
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
