package com.squartor.reader.ui.reader

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.glass.FusedCapsuleAction
import com.squartor.reader.ui.glass.FusedGlassCapsule
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.RenderPerfLabState
import com.squartor.reader.ui.glass.findPreBlurredBackdrop
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.rememberSafeGlassEffectState
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlinx.coroutines.delay

internal class ChromeTopCapsuleMorphState(
    val topCapsuleRevealProvider: () -> Float,
    val sideOrbsAlphaProvider: () -> Float,
    val receiveTrigger: Int,
)

/**
 * Coordinates the top-right fused capsule reveal handoff, side orbs fade-out during morph,
 * and inertial arrival recoil trigger when Search / ImagesGallery / PageWheel collapses back.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun rememberChromeTopCapsuleMorphState(
    overlayState: ReaderOverlayState,
    isPaperDark: Boolean,
    topCapsuleSheetTargetOpen: Boolean,
    anyTopCapsuleSheetVisible: Boolean,
    searchSheetVisible: Boolean,
    searchMorph: ReaderSheetMorphValues,
    imagesGallerySheetVisible: Boolean,
    imagesGalleryMorph: ReaderSheetMorphValues,
    pageWheelSheetVisible: Boolean,
    pageWheelMorph: ReaderSheetMorphValues,
): ChromeTopCapsuleMorphState {
    val latestSearchSheetVisible = rememberUpdatedState(searchSheetVisible)
    val latestImagesGallerySheetVisible = rememberUpdatedState(imagesGallerySheetVisible)
    val latestPageWheelSheetVisible = rememberUpdatedState(pageWheelSheetVisible)
    val latestTopCapsuleSheetTargetOpen = rememberUpdatedState(topCapsuleSheetTargetOpen)
    val latestAnyTopCapsuleSheetVisible = rememberUpdatedState(anyTopCapsuleSheetVisible)
    var suppressSideOrbsForDismiss by remember { mutableStateOf(false) }
    if (overlayState == ReaderOverlayState.None && anyTopCapsuleSheetVisible) {
        suppressSideOrbsForDismiss = true
    } else if (overlayState != ReaderOverlayState.None) {
        suppressSideOrbsForDismiss = false
    }
    val latestSuppressSideOrbsForDismiss = rememberUpdatedState(suppressSideOrbsForDismiss)

    val activeTopSheetBoundsTProvider = remember(searchMorph, imagesGalleryMorph, pageWheelMorph) {
        {
            maxOf(
                if (latestSearchSheetVisible.value && !searchMorph.isSettledClosed) searchMorph.boundsT else 0f,
                if (latestImagesGallerySheetVisible.value && !imagesGalleryMorph.isSettledClosed) imagesGalleryMorph.boundsT else 0f,
                if (latestPageWheelSheetVisible.value && !pageWheelMorph.isSettledClosed) pageWheelMorph.boundsT else 0f,
            )
        }
    }
    val topCapsuleRevealProvider = remember(searchMorph, imagesGalleryMorph, pageWheelMorph) {
        {
            when {
                latestTopCapsuleSheetTargetOpen.value -> 0f
                !latestAnyTopCapsuleSheetVisible.value -> 1f
                else -> {
                    val anyActive = (latestSearchSheetVisible.value && !searchMorph.isSettledClosed) ||
                        (latestImagesGallerySheetVisible.value && !imagesGalleryMorph.isSettledClosed) ||
                        (latestPageWheelSheetVisible.value && !pageWheelMorph.isSettledClosed)
                    if (anyActive) 0f else 1f
                }
            }
        }
    }
    val sideOrbsAlphaProvider = remember(activeTopSheetBoundsTProvider) {
        {
            when {
                latestSuppressSideOrbsForDismiss.value -> 0f
                !latestAnyTopCapsuleSheetVisible.value -> 1f
                else -> {
                    val raw = ((0.55f - activeTopSheetBoundsTProvider()) / (0.55f - 0.05f)).coerceIn(0f, 1f)
                    raw * raw * (3f - 2f * raw)
                }
            }
        }
    }

    return remember(topCapsuleRevealProvider, sideOrbsAlphaProvider) {
        ChromeTopCapsuleMorphState(
            topCapsuleRevealProvider = topCapsuleRevealProvider,
            sideOrbsAlphaProvider = sideOrbsAlphaProvider,
            receiveTrigger = 0,
        )
    }
}

private fun Modifier.chromeTopSideOrbMotionAndShadow(
    alphaProvider: () -> Float,
    isDockLight: Boolean,
    chromePowerSave: Boolean,
    useLiveVitro: Boolean = false,
): Modifier = this
    .drawBehind {
        val vis = alphaProvider().coerceIn(0f, 1f)
        // Live Vitro draws native single-layer analytical SDF shadow synced to jelly stretch;
        // only draw PrebakedOuterShadow in FrostedGlass / CleanMinimal / fallback modes.
        if (!useLiveVitro && vis > 0.004f && isDockLight && !chromePowerSave) {
            val s = 0.94f + 0.06f * vis
            val scaledW = size.width * s
            val scaledH = size.height * s
            PrebakedOuterShadow.draw(
                scope = this,
                left = (size.width - scaledW) * 0.5f,
                top = (size.height - scaledH) * 0.5f,
                width = scaledW,
                height = scaledH,
                spreadPx = 10.dp.toPx() * s,
                tint = Color.Black,
                alpha = 0.085f * vis,
                cornerRadiusPx = scaledH * 0.5f,
            )
        }
    }
    .graphicsLayer {
        clip = false
        compositingStrategy = CompositingStrategy.ModulateAlpha
        val vis = alphaProvider().coerceIn(0f, 1f)
        alpha = vis
        val s = 0.94f + 0.06f * vis
        scaleX = s
        scaleY = s
    }

/**
 * Apple Books 27.2 Top Bar: Close Orb | [Search Quick-Jump Pill] + [Whole-Morphing Fused 3-Action Capsule] + [Liquid-Fill Bookmark Orb].
 * Kept mounted & stationary while any top-capsule sheet is open so the whole capsule morphs directly into/out of the window.
 */
@Composable
internal fun BoxScope.ChromeTopBarHost(
    visible: Boolean,
    topCapsuleSheetTargetOpen: Boolean,
    sheetRevealProvider: () -> Float = { 1f },
    sheetInteractive: Boolean = true,
    hasActiveSearchSession: Boolean,
    searchHitsCount: Int,
    activeSearchHitIndex: Int,
    hasBookmarkHere: Boolean,
    bookmarkPulseSeq: Int,
    safeTop: Dp,
    style: ReadingStyle,
    effectiveGlassPalette: AppPalette,
    glass: ReaderGlassColors,
    dockActiveTint: Color,
    isPaperDark: Boolean,
    isDockLight: Boolean,
    chromePowerSave: Boolean,
    readerBackdrop: GlassBackdrop,
    readerHudLightTint: Color,
    topCapsuleMorphState: ChromeTopCapsuleMorphState,
    view: View,
    onBack: () -> Unit,
    onStepSearchHit: (Int) -> Unit,
    onToggleCurrentPageBookmark: () -> Unit,
    onOpenTopCapsuleSheet: (ReaderOverlayState) -> Unit,
    onTopFusedCapsuleBoundsChanged: (Rect) -> Unit,
    isWebComic: Boolean = false,
) {
    val latestOnBack by rememberUpdatedState(onBack)
    val latestOnStepSearchHit by rememberUpdatedState(onStepSearchHit)
    val latestOnToggleBookmark by rememberUpdatedState(onToggleCurrentPageBookmark)
    val latestOnOpenTopCapsuleSheet by rememberUpdatedState(onOpenTopCapsuleSheet)
    val latestSheetReveal by rememberUpdatedState(sheetRevealProvider)
    val latestTopBarVisible = rememberUpdatedState(visible)
    val topBarButtonsEnabled = sheetInteractive && !topCapsuleSheetTargetOpen

    val topBarVisibleTransitionState = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    topBarVisibleTransitionState.targetState = visible
    AnimatedVisibility(
        visibleState = topBarVisibleTransitionState,
        enter = slideInVertically(
            initialOffsetY = { -it * 2 },
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
        ) + fadeIn(tween(180)),
        exit = slideOutVertically(
            targetOffsetY = { -it * 2 },
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f),
        ) + fadeOut(tween(150)),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                val r = latestSheetReveal().coerceIn(0f, 1f)
                alpha = r
                translationY = -(1f - r) * 16.dp.toPx()
            },
    ) {
        val topCapsuleActions = remember(
            hasActiveSearchSession,
            dockActiveTint,
            glass.text,
            topBarButtonsEnabled,
            isWebComic,
        ) {
            listOf(
                FusedCapsuleAction(
                    key = "reader_search",
                    icon = Icons.Rounded.Search,
                    contentDescription = "全书搜索",
                    tint = if (hasActiveSearchSession) dockActiveTint else glass.text,
                    active = false,
                    enabled = topBarButtonsEnabled,
                    onClick = {
                        if (!topBarButtonsEnabled) return@FusedCapsuleAction
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        latestOnOpenTopCapsuleSheet(ReaderOverlayState.Search)
                    },
                ),
                FusedCapsuleAction(
                    key = "reader_gallery",
                    icon = if (isWebComic) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.Collections,
                    contentDescription = if (isWebComic) "章节目录" else "书内插图",
                    tint = glass.text,
                    active = false,
                    enabled = topBarButtonsEnabled,
                    onClick = {
                        if (!topBarButtonsEnabled) return@FusedCapsuleAction
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        latestOnOpenTopCapsuleSheet(ReaderOverlayState.ImagesGallery)
                    },
                ),
                FusedCapsuleAction(
                    key = "reader_page_wheel",
                    icon = Icons.Rounded.AutoAwesomeMotion,
                    contentDescription = "页码跳转",
                    tint = glass.text,
                    active = false,
                    enabled = topBarButtonsEnabled,
                    onClick = {
                        if (!topBarButtonsEnabled) return@FusedCapsuleAction
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        latestOnOpenTopCapsuleSheet(ReaderOverlayState.PageWheel)
                    },
                ),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = maxOf(safeTop + 4.dp, 12.dp),
                    bottom = 12.dp,
                ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ChromeTopCloseOrb(
                    enabled = topBarButtonsEnabled,
                    sideOrbsAlphaProvider = topCapsuleMorphState.sideOrbsAlphaProvider,
                    isDockLight = isDockLight,
                    chromePowerSave = chromePowerSave,
                    effectiveGlassPalette = effectiveGlassPalette,
                    style = style,
                    readerBackdrop = readerBackdrop,
                    readerHudLightTint = readerHudLightTint,
                    isPaperDark = isPaperDark,
                    iconTint = glass.text,
                    view = view,
                    onBack = { latestOnBack() },
                )

                Spacer(modifier = Modifier.weight(1f))

                ChromeTopSearchQuickJumpPill(
                    visible = hasActiveSearchSession,
                    enabled = topBarButtonsEnabled,
                    totalHits = searchHitsCount,
                    activeHitIndex = activeSearchHitIndex,
                    sideOrbsAlphaProvider = topCapsuleMorphState.sideOrbsAlphaProvider,
                    isDockLight = isDockLight,
                    chromePowerSave = chromePowerSave,
                    effectiveGlassPalette = effectiveGlassPalette,
                    style = style,
                    readerBackdrop = readerBackdrop,
                    readerHudLightTint = readerHudLightTint,
                    isPaperDark = isPaperDark,
                    dockActiveTint = dockActiveTint,
                    iconTint = glass.text,
                    onOpenSearchSheet = { latestOnOpenTopCapsuleSheet(ReaderOverlayState.Search) },
                    onStepSearchHit = { latestOnStepSearchHit(it) },
                )

                // Top-right Fused Glass Capsule (canonical Shelf 132x44dp geometry): whole capsule morphs into window.
                // Unified 100% with bottom Dock Chrome glass, tint, isolated backdrop sync, contrast rim, and pre-graphicsLayer PrebakedOuterShadow.
                FusedGlassCapsule(
                    actions = topCapsuleActions,
                    palette = effectiveGlassPalette,
                    style = style,
                    variant = READER_HUD_GLASS_VARIANT,
                    backdrop = readerBackdrop,
                    darkPaperOverride = isPaperDark,
                    wholeVisibilityProvider = topCapsuleMorphState.topCapsuleRevealProvider,
                    wholeHidden = false,
                    receiveTrigger = topCapsuleMorphState.receiveTrigger,
                    showFloatingCapsuleChrome = false,
                    showFloatingCapsuleShadow = false,
                    showContrastBorder = false,
                    tintOverride = readerHudLightTint,
                    prebakedLightShadowAlphaProvider = topCapsuleMorphState.topCapsuleRevealProvider,
                    onCapsulePlaced = { coords ->
                        // Freeze resting anchor bounds once TopBar begins exiting off-screen so
                        // Search/Gallery/PageWheel collapse animations never chase y < 0 off-screen.
                        if (coords.isAttached && latestTopBarVisible.value) {
                            val rect = coords.boundsInRoot()
                            if (rect.top >= 0f && rect.width > 0f && rect.height > 0f) {
                                onTopFusedCapsuleBoundsChanged(rect)
                            }
                        }
                    },
                )

                Spacer(modifier = Modifier.width(8.dp))

                ChromeTopBookmarkOrb(
                    enabled = topBarButtonsEnabled,
                    hasBookmarkHere = hasBookmarkHere,
                    bookmarkPulseSeq = bookmarkPulseSeq,
                    sideOrbsAlphaProvider = topCapsuleMorphState.sideOrbsAlphaProvider,
                    isDockLight = isDockLight,
                    chromePowerSave = chromePowerSave,
                    effectiveGlassPalette = effectiveGlassPalette,
                    style = style,
                    readerBackdrop = readerBackdrop,
                    readerHudLightTint = readerHudLightTint,
                    isPaperDark = isPaperDark,
                    dockActiveTint = dockActiveTint,
                    iconTint = glass.text,
                    onToggleBookmark = { latestOnToggleBookmark() },
                )
            }
        }
    }
}

@Composable
private fun ChromeTopCloseOrb(
    enabled: Boolean,
    sideOrbsAlphaProvider: () -> Float,
    isDockLight: Boolean,
    chromePowerSave: Boolean,
    effectiveGlassPalette: AppPalette,
    style: ReadingStyle,
    readerBackdrop: GlassBackdrop,
    readerHudLightTint: Color,
    isPaperDark: Boolean,
    iconTint: Color,
    view: View,
    onBack: () -> Unit,
) {
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val effectiveBackdrop = if (chromePowerSave || !surfaceMaterial.usesRealtimeBackdrop) null else readerBackdrop
    val isolatedBackdrop = rememberIsolatedVitroBackdrop(effectiveBackdrop)
    val useAgslLiquid = effectiveBackdrop != null &&
        surfaceMaterial == SurfaceMaterialMode.liquidGlass &&
        RenderPerfLabState.singlePassAgslGlass &&
        !chromePowerSave &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        findPreBlurredBackdrop(effectiveBackdrop, preBlurredBackdrops) != null
    val useLiveVitro = isolatedBackdrop != null && surfaceMaterial.usesOpticalRefraction && !chromePowerSave && !useAgslLiquid
    val closeInteraction = remember { MutableInteractionSource() }
    val closeGlassState = rememberSafeGlassEffectState(
        interactionSource = closeInteraction,
        active = useLiveVitro && enabled,
    )

    // Top-left: 44dp Glass Close (X) orb — unified with SinglePassAgslLiquidGlass on API 33+
    // so every Reader top-bar control shares identical specular rim luminance.
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .then(
                if (!useLiveVitro) {
                    Modifier.glassPressable(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onBack()
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.Orb,
                        enabled = enabled,
                        haptic = null,
                        isDarkSurface = isPaperDark,
                        contentDescription = "退出阅读",
                    )
                } else {
                    Modifier
                },
            )
            .drawBehind {
                if (!useAgslLiquid && isolatedBackdrop != null) {
                    syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedBackdrop)
                }
            }
            .chromeTopSideOrbMotionAndShadow(
                alphaProvider = sideOrbsAlphaProvider,
                isDockLight = isDockLight,
                chromePowerSave = chromePowerSave,
                useLiveVitro = useLiveVitro || useAgslLiquid,
            )
            .ios27GlassSurface(
                shape = CircleShape,
                palette = effectiveGlassPalette,
                style = style,
                variant = READER_HUD_GLASS_VARIANT,
                backdrop = if (useAgslLiquid) effectiveBackdrop else isolatedBackdrop,
                tintOverride = readerHudLightTint,
                isInteractive = useLiveVitro && enabled,
                state = if (useLiveVitro) closeGlassState else null,
                interactionSource = if (useLiveVitro) closeInteraction else null,
                showContrastBorder = !useLiveVitro && !useAgslLiquid,
                darkPaperOverride = isPaperDark,
                shadowScale = if (useLiveVitro || useAgslLiquid) 1f else 0f,
                showFingerHighlight = false,
            )
            .readerDockOpticalSpecularRim(
                isLight = !isPaperDark,
                enabled = !useLiveVitro && !useAgslLiquid,
            )
            .then(
                if (useLiveVitro) {
                    Modifier.clickable(
                        enabled = enabled,
                        interactionSource = closeInteraction,
                        indication = null,
                    ) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onBack()
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = if (useLiveVitro) "退出阅读" else null,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ChromeTopSearchQuickJumpPill(
    visible: Boolean,
    enabled: Boolean,
    totalHits: Int,
    activeHitIndex: Int,
    sideOrbsAlphaProvider: () -> Float,
    isDockLight: Boolean,
    chromePowerSave: Boolean,
    effectiveGlassPalette: AppPalette,
    style: ReadingStyle,
    readerBackdrop: GlassBackdrop,
    readerHudLightTint: Color,
    isPaperDark: Boolean,
    dockActiveTint: Color,
    iconTint: Color,
    onOpenSearchSheet: () -> Unit,
    onStepSearchHit: (Int) -> Unit,
) {
    // Session Search quick-jump pill ("3/27 ‹ ›") attached to left of top-right fused capsule
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(
            initialOffsetX = { it / 2 },
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        ) + fadeIn(tween(170)),
        exit = slideOutHorizontally(
            targetOffsetX = { it / 2 },
            animationSpec = tween(140),
        ) + fadeOut(tween(130)),
    ) {
        val surfaceMaterial = LocalSurfaceMaterialMode.current
        val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
        val effectiveBackdrop = if (chromePowerSave || !surfaceMaterial.usesRealtimeBackdrop) null else readerBackdrop
        val isolatedBackdrop = rememberIsolatedVitroBackdrop(effectiveBackdrop)
        val useAgslLiquid = effectiveBackdrop != null &&
            surfaceMaterial == SurfaceMaterialMode.liquidGlass &&
            RenderPerfLabState.singlePassAgslGlass &&
            !chromePowerSave &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            findPreBlurredBackdrop(effectiveBackdrop, preBlurredBackdrops) != null
        val useLiveVitro = isolatedBackdrop != null && surfaceMaterial.usesOpticalRefraction && !chromePowerSave && !useAgslLiquid
        val quickJumpGlassState = rememberSafeGlassEffectState(
            active = useLiveVitro && enabled,
        )
        val safeTotalHits = totalHits.coerceAtLeast(1)
        val displayHitNumber = (activeHitIndex.coerceAtLeast(0) + 1).coerceIn(1, safeTotalHits)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(end = 8.dp)
                .height(44.dp)
                .drawBehind {
                    if (!useAgslLiquid && isolatedBackdrop != null) {
                        syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedBackdrop)
                    }
                }
                .chromeTopSideOrbMotionAndShadow(
                    alphaProvider = sideOrbsAlphaProvider,
                    isDockLight = isDockLight,
                    chromePowerSave = chromePowerSave,
                    useLiveVitro = useLiveVitro || useAgslLiquid,
                )
                .ios27GlassSurface(
                    shape = CircleShape,
                    palette = effectiveGlassPalette,
                    style = style,
                    variant = READER_HUD_GLASS_VARIANT,
                    backdrop = if (useAgslLiquid) effectiveBackdrop else isolatedBackdrop,
                    tintOverride = readerHudLightTint,
                    isInteractive = useLiveVitro && enabled,
                    state = if (useLiveVitro) quickJumpGlassState else null,
                    showContrastBorder = !useLiveVitro && !useAgslLiquid,
                    darkPaperOverride = isPaperDark,
                    shadowScale = if (useLiveVitro || useAgslLiquid) 1f else 0f,
                    showFingerHighlight = false,
                )
                .readerDockOpticalSpecularRim(
                    isLight = !isPaperDark,
                    enabled = !useLiveVitro && !useAgslLiquid,
                )
                .padding(start = 11.dp, end = 4.dp),
        ) {
            Text(
                text = "$displayHitNumber/$safeTotalHits",
                color = dockActiveTint,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                style = TextStyle(
                    fontFeatureSettings = "tnum",
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                modifier = Modifier
                    .clip(CircleShape)
                    .glassPressable(
                        onClick = {
                            if (!enabled) return@glassPressable
                            onOpenSearchSheet()
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = enabled,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = isPaperDark,
                        contentDescription = "展开搜索结果",
                    )
                    .padding(horizontal = 3.dp, vertical = 6.dp),
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .glassPressable(
                        onClick = { onStepSearchHit(-1) },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = enabled,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = isPaperDark,
                        contentDescription = "上一处搜索结果",
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(17.dp),
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .glassPressable(
                        onClick = { onStepSearchHit(1) },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = enabled,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = isPaperDark,
                        contentDescription = "下一处搜索结果",
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun ChromeTopBookmarkOrb(
    enabled: Boolean,
    hasBookmarkHere: Boolean,
    bookmarkPulseSeq: Int,
    sideOrbsAlphaProvider: () -> Float,
    isDockLight: Boolean,
    chromePowerSave: Boolean,
    effectiveGlassPalette: AppPalette,
    style: ReadingStyle,
    readerBackdrop: GlassBackdrop,
    readerHudLightTint: Color,
    isPaperDark: Boolean,
    dockActiveTint: Color,
    iconTint: Color,
    onToggleBookmark: () -> Unit,
) {
    var bookmarkScaleTarget by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(bookmarkPulseSeq) {
        if (bookmarkPulseSeq > 0) {
            bookmarkScaleTarget = 1.20f
            delay(110L)
            bookmarkScaleTarget = 1f
        }
    }
    val bookmarkScale by animateFloatAsState(
        targetValue = bookmarkScaleTarget,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 520f),
        label = "bookmarkPulse",
    )
    // Bottom-up 180ms liquid-fill icon animation for standalone bookmark orb
    val bookmarkFillProgress by animateFloatAsState(
        targetValue = if (hasBookmarkHere) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "bookmarkLiquidFill",
    )
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val effectiveBackdrop = if (chromePowerSave || !surfaceMaterial.usesRealtimeBackdrop) null else readerBackdrop
    val isolatedBackdrop = rememberIsolatedVitroBackdrop(effectiveBackdrop)
    val useAgslLiquid = effectiveBackdrop != null &&
        surfaceMaterial == SurfaceMaterialMode.liquidGlass &&
        RenderPerfLabState.singlePassAgslGlass &&
        !chromePowerSave &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        findPreBlurredBackdrop(effectiveBackdrop, preBlurredBackdrops) != null
    val useLiveVitro = isolatedBackdrop != null && surfaceMaterial.usesOpticalRefraction && !chromePowerSave && !useAgslLiquid
    val bookmarkInteraction = remember { MutableInteractionSource() }
    val bookmarkGlassState = rememberSafeGlassEffectState(
        interactionSource = bookmarkInteraction,
        active = useLiveVitro && enabled,
    )

    // Top-right: 44dp Standalone Bookmark glass orb — unified with SinglePassAgslLiquidGlass on API 33+.
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .then(
                if (!useLiveVitro) {
                    Modifier.glassPressable(
                        onClick = onToggleBookmark,
                        shape = CircleShape,
                        tier = GlassPressTier.Orb,
                        enabled = enabled,
                        haptic = null,
                        isDarkSurface = isPaperDark,
                        contentDescription = if (hasBookmarkHere) "移除书签" else "添加书签",
                    )
                } else {
                    Modifier
                },
            )
            .drawBehind {
                if (!useAgslLiquid && isolatedBackdrop != null) {
                    syncVitroBackdropCoordinates(from = effectiveBackdrop, to = isolatedBackdrop)
                }
            }
            .chromeTopSideOrbMotionAndShadow(
                alphaProvider = sideOrbsAlphaProvider,
                isDockLight = isDockLight,
                chromePowerSave = chromePowerSave,
                useLiveVitro = useLiveVitro || useAgslLiquid,
            )
            .ios27GlassSurface(
                shape = CircleShape,
                palette = effectiveGlassPalette,
                style = style,
                variant = READER_HUD_GLASS_VARIANT,
                backdrop = if (useAgslLiquid) effectiveBackdrop else isolatedBackdrop,
                tintOverride = readerHudLightTint,
                isInteractive = useLiveVitro && enabled,
                state = if (useLiveVitro) bookmarkGlassState else null,
                interactionSource = if (useLiveVitro) bookmarkInteraction else null,
                showContrastBorder = !useLiveVitro && !useAgslLiquid,
                darkPaperOverride = isPaperDark,
                shadowScale = if (useLiveVitro || useAgslLiquid) 1f else 0f,
                showFingerHighlight = false,
            )
            .readerDockOpticalSpecularRim(
                isLight = !isPaperDark,
                enabled = !useLiveVitro && !useAgslLiquid,
            )
            .then(
                if (useLiveVitro) {
                    Modifier.clickable(
                        enabled = enabled,
                        interactionSource = bookmarkInteraction,
                        indication = null,
                    ) {
                        onToggleBookmark()
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    scaleX = bookmarkScale
                    scaleY = bookmarkScale
                },
        ) {
            Icon(
                imageVector = Icons.Outlined.BookmarkBorder,
                contentDescription = if (useLiveVitro) {
                    if (hasBookmarkHere) "移除书签" else "添加书签"
                } else {
                    null
                },
                tint = lerpColor(iconTint, dockActiveTint, bookmarkFillProgress * 0.65f),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (1f - bookmarkFillProgress * 0.55f).coerceIn(0f, 1f)
                    },
            )
            if (bookmarkFillProgress > 0.005f) {
                Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = null,
                    tint = dockActiveTint,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            val clipTopY = size.height * (1f - bookmarkFillProgress.coerceIn(0f, 1f))
                            clipRect(
                                left = 0f,
                                top = clipTopY,
                                right = size.width,
                                bottom = size.height,
                            ) {
                                this@drawWithContent.drawContent()
                            }
                        },
                )
            }
        }
    }
}

/**
 * HUD-Hidden Minimalist Breathing Soundwave TTS Capsule
 * (tap: play/pause, × when paused: stop, long-press: expand full player / wake HUD).
 */
@Composable
internal fun BoxScope.ChromeBottomTtsMiniSlot(
    visible: Boolean,
    dockBottomDp: Dp,
    ttsState: TtsPlaybackState,
    effectiveGlassPalette: AppPalette,
    style: ReadingStyle,
    isPaperDark: Boolean,
    readerBackdrop: GlassBackdrop,
    onTogglePlayPause: () -> Unit,
    onStopTts: () -> Unit,
    onRestoreHud: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)) + slideInVertically(initialOffsetY = { it / 2 }),
        exit = fadeOut(tween(150)) + slideOutVertically(targetOffsetY = { it / 2 }),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = (dockBottomDp + 4.dp).coerceAtLeast(18.dp)),
    ) {
        ReaderTtsMiniFloatingCapsule(
            ttsState = ttsState,
            palette = effectiveGlassPalette,
            style = style,
            isPaperDark = isPaperDark,
            backdrop = readerBackdrop,
            onTogglePlayPause = onTogglePlayPause,
            onStopTts = onStopTts,
            onRestoreHud = onRestoreHud,
        )
    }
}

@Composable
internal fun ReaderPaperFooter(
    clockText: String,
    isPaperDark: Boolean,
    currentPage: Int,
    pageCount: Int,
    currentChapter: Int,
    chapterCount: Int,
    isBookmarked: Boolean,
    readerPaper: ReaderPalette,
    accentColor: Color,
    horizontalPadding: Dp,
    bottomPadding: Dp,
    topFadePadding: Dp,
    scrollFadeBrush: Brush?,
    isMangaPageMode: Boolean = false,
    useLegibleTextShadow: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val inkColor = if (useLegibleTextShadow) {
        readerPaper.text.copy(alpha = if (isPaperDark) 0.78f else 0.74f)
    } else {
        readerPaper.muted.copy(alpha = if (isPaperDark) 0.54f else 0.50f)
    }
    val textShadow = remember(useLegibleTextShadow, isPaperDark) {
        if (useLegibleTextShadow) {
            glassLegibleTextShadow(isLight = !isPaperDark, subtle = true)
        } else {
            null
        }
    }
    val labelStyle = remember(inkColor, textShadow) {
        TextStyle(
            color = inkColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.25.sp,
            fontFeatureSettings = "tnum",
            shadow = textShadow,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .then(if (scrollFadeBrush != null) Modifier.background(scrollFadeBrush) else Modifier)
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = topFadePadding,
                bottom = bottomPadding,
            ),
    ) {
        Icon(
            imageVector = if (isPaperDark) Icons.Rounded.DarkMode else Icons.Rounded.WbSunny,
            contentDescription = null,
            tint = inkColor.copy(alpha = (inkColor.alpha * 0.85f).coerceIn(0f, 1f)),
            modifier = Modifier.size(10.5.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = clockText,
            style = labelStyle,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.weight(1f))
        if (isBookmarked) {
            Icon(
                imageVector = Icons.Rounded.Bookmark,
                contentDescription = null,
                tint = accentColor.copy(alpha = 0.82f),
                modifier = Modifier.size(11.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        val footerPageLabel = if (isMangaPageMode && pageCount <= 1) {
            "第 $currentChapter / $chapterCount 页"
        } else {
            "第 $currentChapter/$chapterCount 章  ·  $currentPage/$pageCount"
        }
        var footerOverflow by remember(footerPageLabel) { mutableStateOf(false) }
        Text(
            text = footerPageLabel,
            style = labelStyle.copy(
                fontWeight = FontWeight.Normal,
                color = if (isBookmarked) accentColor.copy(alpha = 0.84f) else inkColor,
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            onTextLayout = { footerOverflow = it.didOverflowWidth || it.hasVisualOverflow },
            modifier = Modifier.readerRightEdgeFadeMask(enabled = footerOverflow, fadeWidthDp = 14.dp),
        )
    }
}

internal fun dockRubberBand(offset: Float, limit: Float): Float {
    if (limit <= 0f) return 0f
    return (offset * limit) / (abs(offset) + limit)
}
