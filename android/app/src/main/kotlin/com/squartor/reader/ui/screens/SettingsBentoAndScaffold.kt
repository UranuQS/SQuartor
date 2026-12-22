package com.squartor.reader.ui.screens

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.DarkBottomCoolBlackFooterBand
import com.squartor.reader.ui.glass.DarkCoolEdgeBlack
import com.squartor.reader.ui.glass.DarkTopCoolBlackHeaderBand
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassCapsule
import com.squartor.reader.ui.glass.LiquidGlassOrb
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootModalHost
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.ProvideSubpageGlassPreBlur
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.glassSafeHorizontalEdgeFade
import com.squartor.reader.ui.glass.rememberSubpageGlassPreBlurBundle
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.glass.subpageGlassSceneBackdrop
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.ui.theme.SquartorRadius
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import kotlin.math.roundToInt

/**
 * Unified scaffold for all Settings subpages and nested child pages (Option B):
 * - Pure L0-Grouped canvas (`#FFFFFF` light unified with all main tabs / `#000000` dark) with 16.dp horizontal walls;
 * - Single-pass AGSL `rememberSubpageGlassPreBlurBundle` for floating top chrome and local popovers;
 * - Recorded subtree keeps `LocalVitroBackdrop = null` to avoid HWUI RenderNode self-reference cycles;
 *   overlays consume `LocalSettingsModalBackdrop` outside the recorded subtree.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubPageScaffold(
    title: String,
    palette: AppPalette,
    onBack: () -> Unit,
    sectionSpacing: Dp = SquartorSpacing.SectionGap,
    headerGap: Dp = 14.dp,
    bottomPadding: Dp = SquartorSpacing.Lg,
    scrollEnabled: Boolean = true,
    topBarTrailing: (@Composable (backdrop: GlassSceneBackdrop?) -> Unit)? = null,
    overlays: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    val style = LocalReadingStyle.current
    val canvasBg = iosSettingsCanvasBackground(palette)
    val scrollState = rememberScrollState()
    val headerScrollThresholdPx = with(density) { 42.dp.toPx().roundToInt() }
    val isScrolled by remember {
        derivedStateOf {
            scrollState.value >= headerScrollThresholdPx
        }
    }
    val largeTitleAlphaState = animateFloatAsState(
        targetValue = if (isScrolled) 0f else 1f,
        animationSpec = tween(150),
        label = "subPageLargeTitleAlpha",
    )

    val isRobolectric = remember { Build.FINGERPRINT.equals("robolectric", ignoreCase = true) }
    val useTopChromeLiveBackdrop = !isRobolectric
    val subPageTopPreBlurBundle = rememberSubpageGlassPreBlurBundle(
        readingStyle = style,
        isLight = palette.isLight,
        enabled = useTopChromeLiveBackdrop,
    )
    val subPageContentBackdrop = subPageTopPreBlurBundle.effectiveBackdrop
    val canScroll by remember {
        derivedStateOf {
            scrollState.maxValue > 0
        }
    }
    val localPopoverHost = rememberVitroPopoverHostState()
    val rootModalHost = LocalRootModalHost.current

    CompositionLocalProvider(
        LocalVitroPopoverHost provides localPopoverHost,
        LocalSubPageCanScroll provides canScroll,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (useTopChromeLiveBackdrop) {
                            Modifier.subpageGlassSceneBackdrop(
                                bundle = subPageTopPreBlurBundle,
                                fullFrameBakeProvider = {
                                    localPopoverHost.entries.isNotEmpty() ||
                                        localPopoverHost.panelEntries.isNotEmpty() ||
                                        (rootModalHost?.entries?.isNotEmpty() == true)
                                },
                                topOnly = true,
                                topOnlyFraction = 0.28f,
                                useHeroPatchFreeze = false,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .background(canvasBg),
            ) {
                DarkTopCoolBlackHeaderBand(
                    topInset = topInset,
                    isLight = palette.isLight,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                DarkBottomCoolBlackFooterBand(
                    bottomInset = bottomInset,
                    isLight = palette.isLight,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
                ProvideSubpageGlassPreBlur(subPageTopPreBlurBundle) {
                    CompositionLocalProvider(
                        LocalVitroBackdrop provides null,
                        LocalKyantBackdrop provides null,
                        LocalSettingsModalBackdrop provides if (useTopChromeLiveBackdrop) subPageContentBackdrop else null,
                        LocalOverscrollFactory provides null,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .shelfTanhVerticalOverscroll(SquartorMotion.OverscrollMaxPull)
                                .verticalScroll(
                                    state = scrollState,
                                    enabled = scrollEnabled,
                                    flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                                )
                                .padding(
                                    start = SquartorSpacing.ScreenHorizontal,
                                    top = topInset + SquartorDimensions.TopBarOffset + SquartorDimensions.TopBarHeight + SquartorSpacing.Sm,
                                    end = SquartorSpacing.ScreenHorizontal,
                                    bottom = bottomInset + bottomPadding,
                                ),
                            verticalArrangement = Arrangement.spacedBy(headerGap),
                        ) {
                            Text(
                                text = title,
                                color = palette.text,
                                style = SquartorTypography.PageHero,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .graphicsLayer { alpha = largeTitleAlphaState.value },
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(sectionSpacing)) {
                                content()
                            }
                        }
                    }
                }
                StatusBarEdgeVeil(
                    topInset = topInset,
                    palette = palette,
                    extraFadeDp = if (palette.isLight) 72.dp else 36.dp,
                    surfaceColor = if (palette.isLight) canvasBg else DarkCoolEdgeBlack,
                    peakAlphaOverride = if (palette.isLight) com.squartor.reader.ui.glass.VITRO_LIGHT_SCROLL_EDGE_STRENGTH else null,
                    useVitroLightEase = palette.isLight,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }

            // Floating top chrome and local popover host share the live pre-blur bundle outside the recorded tree.
            ProvideSubpageGlassPreBlur(subPageTopPreBlurBundle) {
                val titlePillVis by animateFloatAsState(
                    targetValue = if (isScrolled) 1f else 0f,
                    animationSpec = tween(
                        durationMillis = if (isScrolled) 180 else 140,
                        easing = FastOutSlowInEasing,
                    ),
                    label = "subPageTitlePillVis",
                )
                val topChromeBackdrop = if (useTopChromeLiveBackdrop) subPageContentBackdrop else null
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(
                            start = SquartorSpacing.ScreenHorizontal,
                            top = topInset + SquartorDimensions.TopBarOffset,
                            end = SquartorSpacing.ScreenHorizontal,
                        )
                        .height(SquartorDimensions.TopBarHeight),
                ) {
                    LiquidGlassOrb(
                        onTap = { onBack() },
                        palette = palette,
                        size = SquartorDimensions.TopBarHeight,
                        style = style,
                        variant = Ios27GlassVariant.Chrome,
                        backdrop = topChromeBackdrop,
                        tintOverride = Color.Unspecified,
                        maxPullX = SquartorMotion.StandardGlassDragPull,
                        maxPullY = SquartorMotion.StandardGlassDragPull,
                        contentDescription = "返回",
                        modifier = Modifier.align(Alignment.CenterStart),
                    ) {
                        Icon(
                            imageVector = SquartorIcons.ChevronLeft,
                            contentDescription = null,
                            tint = palette.text,
                            modifier = Modifier.size(SquartorIconSizes.Bar),
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(
                                start = 54.dp,
                                end = if (topBarTrailing != null) 104.dp else 54.dp,
                            ),
                    ) {
                        if (titlePillVis > 0.004f) {
                            var marqueeViewportWidthPx by remember(title) { mutableIntStateOf(0) }
                            var titleTextWidthPx by remember(title) { mutableIntStateOf(0) }
                            val titleOverflows = marqueeViewportWidthPx > 0 && titleTextWidthPx > marqueeViewportWidthPx
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .wrapContentSize(unbounded = true)
                                    .graphicsLayer {
                                        alpha = titlePillVis
                                        compositingStrategy = CompositingStrategy.ModulateAlpha
                                    },
                            ) {
                                LiquidGlassCapsule(
                                    palette = palette,
                                    style = style,
                                    variant = Ios27GlassVariant.Chrome,
                                    backdrop = topChromeBackdrop,
                                    tintOverride = Color.Unspecified,
                                    enabled = true,
                                    onTap = null,
                                    maxPullX = SquartorMotion.StandardGlassDragPull,
                                    maxPullY = SquartorMotion.StandardGlassDragPull,
                                    modifier = Modifier.height(SquartorDimensions.TopBarHeight),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .padding(horizontal = if (titleOverflows) 6.dp else 18.dp)
                                            .onSizeChanged { marqueeViewportWidthPx = it.width }
                                            .glassSafeHorizontalEdgeFade(
                                                fadeWidth = 14.dp,
                                                enabled = titleOverflows,
                                            )
                                            .basicMarquee(
                                                iterations = Int.MAX_VALUE,
                                                initialDelayMillis = 1200,
                                                repeatDelayMillis = 1800,
                                                spacing = MarqueeSpacing(32.dp),
                                                velocity = 34.dp,
                                            )
                                            .padding(horizontal = if (titleOverflows) 10.dp else 0.dp),
                                    ) {
                                        Text(
                                            text = title,
                                            color = palette.text,
                                            style = SquartorTypography.CardTitle,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Clip,
                                            onTextLayout = { res ->
                                                val w = res.size.width
                                                if (w != titleTextWidthPx) titleTextWidthPx = w
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (topBarTrailing != null) {
                        Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                            topBarTrailing(topChromeBackdrop)
                        }
                    }
                }

                VitroPopoverOverlayHost(
                    hostState = localPopoverHost,
                    fallbackBackdrop = if (useTopChromeLiveBackdrop) subPageContentBackdrop else null,
                )

                CompositionLocalProvider(
                    LocalSettingsModalBackdrop provides if (useTopChromeLiveBackdrop) subPageContentBackdrop else null,
                ) {
                    overlays()
                }
            }
        }
    }
}

/** L1 porcelain grouped surface: pure `#FFFFFF` light lifted by soft diffuse shadow / `#17181E` cool-obsidian dark (0 border). */
internal fun settingsTonalSurfaceColor(palette: AppPalette): Color =
    if (palette.isLight) SquartorSurfaces.TonalCardLight else SquartorSurfaces.TonalCardDark

/** Transparent border token retained for helper parity; L1 grouped cards are borderless (`0.dp`). */
internal fun settingsTonalBorderColor(palette: AppPalette): Color =
    if (palette.isLight) SquartorSurfaces.TonalBorderLight else SquartorSurfaces.TonalBorderDark

/**
 * Light-mode pure-white porcelain diffuse ambient shadow (`PrebakedOuterShadow`, 0 dark border,
 * `15.dp` spread safely inside `16.dp` horizontal screen walls). No-op in dark mode.
 */
internal fun Modifier.settingsPorcelainCardShadow(
    palette: AppPalette,
    cornerRadius: Dp = SquartorRadius.SettingsGroup,
): Modifier = if (!palette.isLight) {
    this
} else {
    this.drawBehind {
        if (size.width > 1f && size.height > 1f && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            PrebakedOuterShadow.draw(
                scope = this,
                left = 0f,
                top = 0f,
                width = size.width,
                height = size.height,
                spreadPx = SquartorSurfaces.TonalCardLightShadowSpread.toPx(),
                tint = SquartorSurfaces.TonalCardLightShadowTint,
                alpha = SquartorSurfaces.TonalCardLightShadowAlpha,
                cornerRadiusPx = cornerRadius.toPx(),
            )
        }
    }
}

/**
 * Canonical L1 Settings grouped card container (`26.dp` radius, 0 outer border):
 * - Light mode (Option A · Porcelain Floating Card): pure `#FFFFFF` card over pure `#FFFFFF` canvas
 *   lifted by ultra-soft diffuse [PrebakedOuterShadow] matching the floating white glass chrome.
 * - Dark mode: solid `#17181E` cool-obsidian surface (1:1 unified with Annotations Wall cards, 0 shadow)
 *   over `#000000` OLED canvas.
 * Never nest a second rounded card inside.
 */
@Composable
internal fun SettingsTonalGroupCard(
    palette: AppPalette,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = SquartorRadius.SettingsGroup,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .settingsPorcelainCardShadow(palette = palette, cornerRadius = cornerRadius)
            .clip(shape)
            .background(settingsTonalSurfaceColor(palette), shape)
            .padding(contentPadding),
        content = content,
    )
}

/**
 * Canonical L1 Tonal section with native iOS secondary-gray `Caption` header above the card
 * and optional `Caption` footer below.
 */
@Composable
internal fun SettingsTonalSection(
    palette: AppPalette,
    header: String? = null,
    headerAction: (@Composable RowScope.() -> Unit)? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val secondaryInk = settingsSecondaryTextColor(palette)
    Column(modifier = modifier.fillMaxWidth()) {
        if (!header.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = SquartorSpacing.Md,
                        end = SquartorSpacing.Md,
                        bottom = SquartorSpacing.Xs,
                    ),
            ) {
                Text(
                    text = header,
                    color = secondaryInk,
                    style = SquartorTypography.Caption.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                headerAction?.invoke(this)
            }
        }
        SettingsTonalGroupCard(
            palette = palette,
            contentPadding = contentPadding,
            content = content,
        )
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                color = secondaryInk,
                style = SquartorTypography.Caption,
                modifier = Modifier.padding(
                    start = SquartorSpacing.Md,
                    end = SquartorSpacing.Md,
                    top = SquartorSpacing.Xs,
                ),
            )
        }
    }
}
