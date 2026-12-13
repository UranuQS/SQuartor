package com.squartor.reader.ui.screens

import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.LocalSharedTopChromeHost
import com.squartor.reader.R
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.trueRefractionAgslLiquidGlass
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.glassEffect
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    @Suppress("UNUSED_PARAMETER") sharedBackdrop: GlassBackdrop?,
    catalogGlassEnv: SettingsCatalogGlassEnv? = null,
    isVisible: Boolean,
    isVisibleState: State<Boolean>? = null,
    hiddenCardSlot: SettingsCardSlot? = null,
    captureCardSlot: SettingsCardSlot? = null,
    onCaptureCardContent: ((SettingsCardSlot, androidx.compose.ui.graphics.drawscope.ContentDrawScope) -> Unit)? = null,
    onOpenSubPage: (SettingsSubPage) -> Unit,
    onCatalogCoordsChanged: (LayoutCoordinates) -> Unit = {},
    onCardBoundsChanged: (SettingsCardSlot, LayoutCoordinates) -> Unit = { _, _ -> },
    @Suppress("UNUSED_PARAMETER") onOpenWebDavConfig: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onSyncNow: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onSetKeepScreenOn: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onSetTrackReadingStats: (Boolean) -> Unit,
) {
    val latestIsVisibleParam = rememberUpdatedState(isVisible)
    val resolvedIsVisibleState = remember(isVisibleState) {
        isVisibleState ?: latestIsVisibleParam
    }
    val monoIconTint = settingsMonochromeIconTint(palette)
    val subtleChevronTint = palette.text.copy(alpha = 0.34f)
    val formattedStorage = StorageStats.formatBytes(storageStats.totalBytes)
    val audiobookSummary = "${formatSettingsSpeedRate(ttsSettings.defaultSpeechRate)} · ${ttsSettings.engineKind.badge}"
    val appearanceSummary = "${style.brightnessMode.label} · ${style.themeColorSource.label}"
    val storageSummary = "$formattedStorage · $bookCount 本"
    val haptics = LocalHapticFeedback.current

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
    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val heroScope = rememberCoroutineScope()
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
    val heroMaxPullPx = with(density) { 12.dp.toPx().coerceAtLeast(1f) }
    var heroPressed by remember { mutableStateOf(false) }
    val heroDragOffsetX = remember { mutableFloatStateOf(0f) }
    val heroDragOffsetY = remember { mutableFloatStateOf(0f) }
    var heroSnapBackJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(powerSave, resolvedIsVisibleState.value) {
        if (powerSave || !resolvedIsVisibleState.value) {
            heroSnapBackJob?.cancel()
            heroPressed = false
            heroDragOffsetX.floatValue = 0f
            heroDragOffsetY.floatValue = 0f
        }
    }
    val heroPressScaleState = animateFloatAsState(
        targetValue = if (heroPressed && !powerSave) 1.024f else 1f,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 460f),
        label = "settingsHeroPressScale",
    )
    fun triggerHeroSnapBack(vx: Float = 0f, vy: Float = 0f) {
        val sx = heroDragOffsetX.floatValue
        val sy = heroDragOffsetY.floatValue
        if (abs(sx) < 0.25f && abs(sy) < 0.25f && abs(vx) < 20f && abs(vy) < 20f) {
            heroDragOffsetX.floatValue = 0f
            heroDragOffsetY.floatValue = 0f
            return
        }
        heroSnapBackJob?.cancel()
        heroSnapBackJob = heroScope.launch {
            val spec = spring<Float>(dampingRatio = 0.62f, stiffness = 400f, visibilityThreshold = 0.25f)
            val jx = launch {
                Animatable(sx).animateTo(0f, spec, initialVelocity = vx) {
                    heroDragOffsetX.floatValue = value
                }
            }
            val jy = launch {
                Animatable(sy).animateTo(0f, spec, initialVelocity = vy) {
                    heroDragOffsetY.floatValue = value
                }
            }
            jx.join()
            jy.join()
            heroDragOffsetX.floatValue = 0f
            heroDragOffsetY.floatValue = 0f
        }
    }
    val heroDragModifier = if (!powerSave) {
        Modifier.pointerInput(heroMaxPullPx, touchSlop) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                heroSnapBackJob?.cancel()
                heroPressed = true
                val startPos = down.position
                var pointerId = down.id
                var dragLocked = false
                var handedOff = false
                var slopX = 0f
                var slopY = 0f
                val velocityTracker = VelocityTracker().apply {
                    addPosition(down.uptimeMillis, down.position)
                }
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (event.changes.count { it.pressed } > 1) {
                            handedOff = true
                            break
                        }
                        val change = event.changes.firstOrNull { it.id == pointerId }
                            ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) break
                        pointerId = change.id
                        if (change.isConsumed) {
                            handedOff = true
                            break
                        }
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        val dist = hypot(dx, dy)
                        if (!dragLocked && dist > touchSlop) {
                            dragLocked = true
                            val s = (minOf(dist, touchSlop) / dist).coerceIn(0f, 1f)
                            slopX = dx * s
                            slopY = dy * s
                        }
                        if (dragLocked) {
                            val effDx = dx - slopX
                            val effDy = dy - slopY
                            heroDragOffsetX.floatValue = heroMaxPullPx * tanh(effDx * 0.36f / heroMaxPullPx)
                            heroDragOffsetY.floatValue = heroMaxPullPx * tanh(effDy * 0.36f / heroMaxPullPx)
                            change.consume()
                        }
                    }
                } finally {
                    heroPressed = false
                    val vel = if (!handedOff && dragLocked) velocityTracker.calculateVelocity() else androidx.compose.ui.unit.Velocity.Zero
                    triggerHeroSnapBack(
                        vx = (vel.x * 0.30f).coerceIn(-1200f, 1200f),
                        vy = (vel.y * 0.30f).coerceIn(-1200f, 1200f),
                    )
                }
            }
        }
    } else {
        Modifier
    }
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
    // 方案 1A：SQ 直接与全页强调色同源，uartor 由同一封面主题色相派生深暖墨色，0 阴影、0 蒙版。
    // 头图只承载品牌字标（艺术封面），版本号全页唯一保留在顶栏左胶囊 `• 设置 | vX.Y.Z`。
    val brandSqColor = SettingsHeroTheme.accent(true, extractedHeroColors.first)
    val brandInkColor = SettingsHeroTheme.heroBrandInk(extractedHeroColors.first)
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

    // 零冗余全屏 Backdrop FBO：Hero 真实 Vitro 晶透折射玻璃离屏烘焙为静态位图！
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
                    // 头图 184 + 两组 L1 分组容器（5 × 56dp 行）+ 页脚 ≈ 620dp；不足时切换紧凑头图并允许滚动。
                    val useCompactScroll = availableHeight < 640.dp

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
                    ) {
                        // 1. Crystal Liquid Glass Hero Card — sole visual centerpiece (sleek editorial ratio, zero hollow tile clash!)
                        val heroPainter = rememberSettingsHeroPainter(heroRes)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (useCompactScroll) 152.dp else 184.dp)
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
                                    translationX = heroDragOffsetX.floatValue
                                    translationY = heroDragOffsetY.floatValue
                                    alpha = if (hiddenCardSlot == SettingsCardSlot.TopHeroBanner) 0f else 1f
                                }
                                .clip(heroCardShape)
                                .then(heroDragModifier)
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
                                        if (palette.isLight && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            // Light mode uses the already-warm single-pass AGSL crystal
                                            // refraction shader instead of Vitro's multi-loop GlassNode,
                                            // eliminating the 22ms+17ms FillRRectOp shader_compile stall.
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .trueRefractionAgslLiquidGlass(
                                                        shape = heroCardShape,
                                                        holder = null,
                                                        directBackdrop = heroArtBackdrop,
                                                        glass = heroCrystalGlass,
                                                        isDarkSurface = false,
                                                        shadowScale = 0f,
                                                        fallbackColorProvider = { Color.Transparent },
                                                    ),
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .glassEffect(
                                                        backdrop = heroArtBackdrop,
                                                        glass = heroCrystalGlass,
                                                        shape = heroCardShape,
                                                    ),
                                            )
                                        }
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

                                Text(
                                    text = brandTitle,
                                    fontSize = 34.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.9).sp,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 22.dp, end = 128.dp),
                                )
                            }

                            // 2. 头图下方两组 L1 Tonal 分组容器（「无形内容装盒」，UI_DESIGN_SPEC §5.2）：
                            //    行高由内容自然撑开，绝不 weight() 纵向拉伸，剩余空间自然留白在底部。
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
                            Spacer(modifier = Modifier.height(20.dp))

                            SettingsTonalSection(
                                palette = palette,
                                header = "阅读与体验",
                            ) {
                                SettingsHomeTonalRow(
                                    slot = SettingsCardSlot.BentoAppearance,
                                    icon = Icons.Rounded.FormatPaint,
                                    title = "外观与材质",
                                    summary = appearanceSummary,
                                    palette = palette,
                                    monoIconTint = monoIconTint,
                                    chevronTint = subtleChevronTint,
                                    hiddenCardSlot = hiddenCardSlot,
                                    captureCardSlot = captureCardSlot,
                                    onCaptureCardContent = onCaptureCardContent,
                                    onCardBoundsChanged = onCardBoundsChanged,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenSubPage(SettingsSubPage.Appearance)
                                    },
                                )
                                SettingsRowDivider(palette = palette, startIndent = 58.dp, endIndent = 16.dp)
                                SettingsHomeTonalRow(
                                    slot = SettingsCardSlot.BentoSources,
                                    icon = Icons.Rounded.Extension,
                                    title = "扩展与书源",
                                    summary = comicSourcesSummary,
                                    palette = palette,
                                    monoIconTint = monoIconTint,
                                    chevronTint = subtleChevronTint,
                                    hiddenCardSlot = hiddenCardSlot,
                                    captureCardSlot = captureCardSlot,
                                    onCaptureCardContent = onCaptureCardContent,
                                    onCardBoundsChanged = onCardBoundsChanged,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenSubPage(SettingsSubPage.ComicSources)
                                    },
                                )
                                SettingsRowDivider(palette = palette, startIndent = 58.dp, endIndent = 16.dp)
                                SettingsHomeTonalRow(
                                    slot = SettingsCardSlot.RowAudiobook,
                                    icon = Icons.Rounded.Headphones,
                                    title = "听书与语音",
                                    summary = audiobookSummary,
                                    palette = palette,
                                    monoIconTint = monoIconTint,
                                    chevronTint = subtleChevronTint,
                                    hiddenCardSlot = hiddenCardSlot,
                                    captureCardSlot = captureCardSlot,
                                    onCaptureCardContent = onCaptureCardContent,
                                    onCardBoundsChanged = onCardBoundsChanged,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenSubPage(SettingsSubPage.Audiobook)
                                    },
                                )
                            }

                            Spacer(modifier = Modifier.height(24.dp))

                            SettingsTonalSection(
                                palette = palette,
                                header = "数据",
                            ) {
                                SettingsHomeTonalRow(
                                    slot = SettingsCardSlot.BentoCloudSync,
                                    icon = Icons.Rounded.CloudSync,
                                    title = "WebDAV 同步",
                                    summary = webDavValue,
                                    statusDotColor = webDavDotColor,
                                    palette = palette,
                                    monoIconTint = monoIconTint,
                                    chevronTint = subtleChevronTint,
                                    hiddenCardSlot = hiddenCardSlot,
                                    captureCardSlot = captureCardSlot,
                                    onCaptureCardContent = onCaptureCardContent,
                                    onCardBoundsChanged = onCardBoundsChanged,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenSubPage(SettingsSubPage.CloudSync)
                                    },
                                )
                                SettingsRowDivider(palette = palette, startIndent = 58.dp, endIndent = 16.dp)
                                SettingsHomeTonalRow(
                                    slot = SettingsCardSlot.BentoStorage,
                                    icon = Icons.Rounded.Storage,
                                    title = "存储空间",
                                    summary = storageSummary,
                                    palette = palette,
                                    monoIconTint = monoIconTint,
                                    chevronTint = subtleChevronTint,
                                    hiddenCardSlot = hiddenCardSlot,
                                    captureCardSlot = captureCardSlot,
                                    onCaptureCardContent = onCaptureCardContent,
                                    onCardBoundsChanged = onCardBoundsChanged,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenSubPage(SettingsSubPage.Storage)
                                    },
                                )
                            }

                            // 3. 页脚：关于入口降级为居中轻文字收尾（版本号不在此重复，唯一保留在顶栏左胶囊）。
                            Spacer(modifier = Modifier.height(14.dp))
                            SettingsHomeAboutFooter(
                                palette = palette,
                                chevronTint = subtleChevronTint,
                                hiddenCardSlot = hiddenCardSlot,
                                captureCardSlot = captureCardSlot,
                                onCaptureCardContent = onCaptureCardContent,
                                onCardBoundsChanged = onCardBoundsChanged,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenSubPage(SettingsSubPage.About)
                                },
                            )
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

/** 行按压态：容器内整行柔和点亮（不缩放、无 Material 水波纹），浅色墨 4% / 深色白 5%。 */
@Composable
private fun rememberSettingsHomePressTint(
    palette: AppPalette,
    interactionSource: MutableInteractionSource,
): State<Color> {
    val pressed by interactionSource.collectIsPressedAsState()
    return animateColorAsState(
        targetValue = when {
            !pressed -> Color.Transparent
            palette.isLight -> Color(0xFF10131C).copy(alpha = 0.04f)
            else -> Color.White.copy(alpha = 0.05f)
        },
        animationSpec = tween(durationMillis = 120),
        label = "settingsHomeRowPressTint",
    )
}

/**
 * 设置主页 L1 分组容器内的入口行（UI_DESIGN_SPEC §5.2）：
 * `56.dp` 行高 + `16.dp` 水平内边距；`30.dp` 中性图标底（深色 White 8% / 浅色 Black 5%，严禁强调色孤例）；
 * 标题列起点 `58.dp` 与行间发丝分隔线严格对齐；行尾仅承载差异化读数 + 克制 `›`。
 */
@Composable
private fun SettingsHomeTonalRow(
    slot: SettingsCardSlot,
    icon: ImageVector,
    title: String,
    summary: String,
    palette: AppPalette,
    monoIconTint: Color,
    chevronTint: Color,
    hiddenCardSlot: SettingsCardSlot?,
    captureCardSlot: SettingsCardSlot?,
    onCaptureCardContent: ((SettingsCardSlot, androidx.compose.ui.graphics.drawscope.ContentDrawScope) -> Unit)?,
    onCardBoundsChanged: (SettingsCardSlot, LayoutCoordinates) -> Unit,
    onClick: () -> Unit,
    statusDotColor: Color? = null,
) {
    val iconBg = if (palette.isLight) {
        Color(0xFF10131C).copy(alpha = 0.05f)
    } else {
        Color.White.copy(alpha = 0.08f)
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressTint = rememberSettingsHomePressTint(palette, interactionSource)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .onGloballyPositioned { coords ->
                onCardBoundsChanged(slot, coords)
            }
            .graphicsLayer {
                alpha = if (hiddenCardSlot == slot) 0f else 1f
            }
            .then(
                if (captureCardSlot == slot && onCaptureCardContent != null) {
                    Modifier.drawWithContent {
                        onCaptureCardContent(slot, this)
                        drawContent()
                    }
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .drawBehind { drawRect(pressTint.value) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(iconBg),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = monoIconTint,
                modifier = Modifier.size(17.dp),
            )
        }
        Text(
            text = title,
            color = palette.text,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (statusDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(statusDotColor),
                )
            }
            Text(
                text = summary,
                color = palette.muted,
                fontSize = 13.sp,
                style = TabularNumStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = chevronTint,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * 设置主页页脚：居中轻文字 `关于 SQuartor · 检查更新 ›`（最小点击高度 `44.dp`），作为页面收尾；
 * 继续上报 [SettingsCardSlot.UnifiedLowerSheet] 坐标，保证进入关于页的形变起点准确。
 */
@Composable
private fun SettingsHomeAboutFooter(
    palette: AppPalette,
    chevronTint: Color,
    hiddenCardSlot: SettingsCardSlot?,
    captureCardSlot: SettingsCardSlot?,
    onCaptureCardContent: ((SettingsCardSlot, androidx.compose.ui.graphics.drawscope.ContentDrawScope) -> Unit)?,
    onCardBoundsChanged: (SettingsCardSlot, LayoutCoordinates) -> Unit,
    onClick: () -> Unit,
) {
    val slot = SettingsCardSlot.UnifiedLowerSheet
    val interactionSource = remember { MutableInteractionSource() }
    val pressTint = rememberSettingsHomePressTint(palette, interactionSource)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .defaultMinSize(minHeight = 44.dp)
                .onGloballyPositioned { coords ->
                    onCardBoundsChanged(slot, coords)
                }
                .graphicsLayer {
                    alpha = if (hiddenCardSlot == slot) 0f else 1f
                }
                .then(
                    if (captureCardSlot == slot && onCaptureCardContent != null) {
                        Modifier.drawWithContent {
                            onCaptureCardContent(slot, this)
                            drawContent()
                        }
                    } else {
                        Modifier
                    },
                )
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .drawBehind { drawRect(pressTint.value) }
                .padding(start = 16.dp, end = 12.dp),
        ) {
            Text(
                text = "关于 SQuartor · 检查更新",
                color = palette.muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = chevronTint,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}
