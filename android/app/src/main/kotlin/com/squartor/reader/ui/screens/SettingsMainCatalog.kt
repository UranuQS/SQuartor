package com.squartor.reader.ui.screens

import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.glassEffect
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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

