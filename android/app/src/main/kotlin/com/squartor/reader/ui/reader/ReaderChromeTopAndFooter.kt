package com.squartor.reader.ui.reader

import com.squartor.reader.ui.icons.SquartorIcons
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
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
import com.squartor.reader.computeUnifiedBottomDockRetreatAlpha
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.FusedCapsuleAction
import com.squartor.reader.ui.glass.FusedGlassCapsule
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassCapsule
import com.squartor.reader.ui.glass.LiquidGlassContactGroup
import com.squartor.reader.ui.glass.LiquidGlassOrb
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.resolveAppleSolidAccentFill
import com.squartor.reader.ui.glass.GlassSceneBackdrop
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
    readerBackdrop: GlassSceneBackdrop,
    readerHudLightTint: Color,
    topCapsuleMorphState: ChromeTopCapsuleMorphState,
    view: View,
    onBack: () -> Unit,
    onStepSearchHit: (Int) -> Unit,
    onToggleCurrentPageBookmark: () -> Unit,
    onOpenTopCapsuleSheet: (ReaderOverlayState) -> Unit,
    onTopFusedCapsuleBoundsChanged: (Rect) -> Unit,
    isWebComic: Boolean = false,
    showSearchAction: Boolean = true,
    showGalleryAction: Boolean = true,
) {
    val latestOnBack by rememberUpdatedState(onBack)
    val latestOnStepSearchHit by rememberUpdatedState(onStepSearchHit)
    val latestOnToggleBookmark by rememberUpdatedState(onToggleCurrentPageBookmark)
    val latestOnOpenTopCapsuleSheet by rememberUpdatedState(onOpenTopCapsuleSheet)
    val latestSheetReveal by rememberUpdatedState(sheetRevealProvider)
    val latestTopBarVisible = rememberUpdatedState(visible)
    val topBarButtonsEnabled = sheetInteractive && !topCapsuleSheetTargetOpen

    // Always initialize offscreen (1f) so lazy first-tap mount glides smoothly in via DockRetreatUp.
    val topBarRetreatAnim = remember { Animatable(1f) }
    LaunchedEffect(visible) {
        val target = if (visible) 0f else 1f
        if (kotlin.math.abs(topBarRetreatAnim.value - target) <= SquartorMotion.DockRetreatVisibilityThreshold) {
            topBarRetreatAnim.snapTo(target)
        } else {
            topBarRetreatAnim.animateTo(
                targetValue = target,
                animationSpec = if (visible) SquartorMotion.DockRetreatUp else SquartorMotion.DockRetreatDown,
            )
        }
    }
    val topBarRetreatMounted by remember(topBarRetreatAnim) {
        derivedStateOf { topBarRetreatAnim.value < 0.995f }
    }
    if (visible || topBarRetreatMounted) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    val slideT = topBarRetreatAnim.value.coerceIn(0f, 1f)
                    val retreatAlpha = computeUnifiedBottomDockRetreatAlpha(slideT)
                    val r = latestSheetReveal().coerceIn(0f, 1f)
                    alpha = (r * retreatAlpha).coerceIn(0f, 1f)
                    translationY = -(safeTop.toPx() + 96.dp.toPx()) * slideT - (1f - r) * 16.dp.toPx()
                }
                .drawWithContent {
                    if (topBarRetreatAnim.value < 0.995f) {
                        drawContent()
                    }
                },
        ) {
        val topCapsuleActions = remember(
            hasActiveSearchSession,
            dockActiveTint,
            glass.text,
            topBarButtonsEnabled,
            isWebComic,
            showSearchAction,
            showGalleryAction,
        ) {
            buildList {
                if (showSearchAction) {
                    add(
                        FusedCapsuleAction(
                            key = "reader_search",
                            icon = SquartorIcons.Search,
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
                    )
                }
                if (showGalleryAction) {
                    add(
                        FusedCapsuleAction(
                            key = "reader_gallery",
                            icon = SquartorIcons.Collections,
                            contentDescription = if (isWebComic) "本话图览" else "书内插图",
                            tint = glass.text,
                            active = false,
                            enabled = topBarButtonsEnabled,
                            onClick = {
                                if (!topBarButtonsEnabled) return@FusedCapsuleAction
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                latestOnOpenTopCapsuleSheet(ReaderOverlayState.ImagesGallery)
                            },
                        ),
                    )
                }
                add(
                    FusedCapsuleAction(
                        key = "reader_page_wheel",
                        icon = SquartorIcons.AutoAwesomeMotion,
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
                    visible = showSearchAction && hasActiveSearchSession,
                    enabled = topBarButtonsEnabled,
                    totalHits = searchHitsCount,
                    activeHitIndex = activeSearchHitIndex,
                    sideOrbsAlphaProvider = topCapsuleMorphState.sideOrbsAlphaProvider,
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

                // Top-right contact-fusion group: [FusedGlassCapsule (🔍 🖼 📑)] + 8dp + [Bookmark Orb (🔖)].
                LiquidGlassContactGroup(
                    palette = effectiveGlassPalette,
                    style = style,
                    variant = READER_HUD_GLASS_VARIANT,
                    backdrop = readerBackdrop,
                    darkPaperOverride = isPaperDark,
                    tintOverride = readerHudLightTint,
                    fusionSpacing = 10.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Top-right Fused Glass Capsule (canonical Shelf 132x44dp geometry): whole capsule morphs into window.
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
                            showFloatingCapsuleShadow = true,
                            tintOverride = readerHudLightTint,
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
        }
    }
}

@Composable
private fun ChromeTopCloseOrb(
    enabled: Boolean,
    sideOrbsAlphaProvider: () -> Float,
    effectiveGlassPalette: AppPalette,
    style: ReadingStyle,
    readerBackdrop: GlassSceneBackdrop,
    readerHudLightTint: Color,
    isPaperDark: Boolean,
    iconTint: Color,
    view: View,
    onBack: () -> Unit,
) {
    // Top-left: 44dp Liquid Glass Close (X) orb with unified single-pass refraction + 2D rubber-band drag.
    LiquidGlassOrb(
        onTap = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onBack()
        },
        palette = effectiveGlassPalette,
        size = 44.dp,
        style = style,
        variant = READER_HUD_GLASS_VARIANT,
        backdrop = readerBackdrop,
        darkPaperOverride = isPaperDark,
        tintOverride = readerHudLightTint,
        enabled = enabled,
        visibilityProvider = sideOrbsAlphaProvider,
        scaleProvider = { 0.94f + 0.06f * sideOrbsAlphaProvider().coerceIn(0f, 1f) },
        contentDescription = "退出阅读",
    ) {
        Icon(
            imageVector = SquartorIcons.Close,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    val s = glyphScale
                    scaleX = s
                    scaleY = s
                },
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
    effectiveGlassPalette: AppPalette,
    style: ReadingStyle,
    readerBackdrop: GlassSceneBackdrop,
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
        val safeTotalHits = totalHits.coerceAtLeast(1)
        val displayHitNumber = (activeHitIndex.coerceAtLeast(0) + 1).coerceIn(1, safeTotalHits)
        Box(modifier = Modifier.padding(end = 8.dp)) {
            LiquidGlassCapsule(
                palette = effectiveGlassPalette,
                modifier = Modifier.height(44.dp),
                shape = CircleShape,
                style = style,
                variant = READER_HUD_GLASS_VARIANT,
                backdrop = readerBackdrop,
                darkPaperOverride = isPaperDark,
                tintOverride = readerHudLightTint,
                enabled = enabled,
                visibilityProvider = sideOrbsAlphaProvider,
                scaleProvider = { 0.94f + 0.06f * sideOrbsAlphaProvider().coerceIn(0f, 1f) },
                maxPullX = 14.dp,
                maxPullY = 14.dp,
                spotlightAccentColor = dockActiveTint,
                spotlightIntensity = 0.72f,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 11.dp, end = 4.dp),
                ) {
                    Text(
                        text = "$displayHitNumber/$safeTotalHits",
                        color = dockActiveTint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        style = TextStyle(
                            fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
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
                                haloColor = Color.Transparent,
                                scaleOnPress = false,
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
                                haloColor = Color.Transparent,
                                scaleOnPress = false,
                                contentDescription = "上一处搜索结果",
                            ),
                    ) {
                        Icon(
                            imageVector = SquartorIcons.ChevronLeft,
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
                                haloColor = Color.Transparent,
                                scaleOnPress = false,
                                contentDescription = "下一处搜索结果",
                            ),
                    ) {
                        Icon(
                            imageVector = SquartorIcons.ChevronRight,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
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
    effectiveGlassPalette: AppPalette,
    style: ReadingStyle,
    readerBackdrop: GlassSceneBackdrop,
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

    // Top-right: 44dp Standalone Bookmark Liquid Glass orb with unified single-pass refraction + 2D drag.
    LiquidGlassOrb(
        onTap = { onToggleBookmark() },
        palette = effectiveGlassPalette,
        size = 44.dp,
        style = style,
        variant = READER_HUD_GLASS_VARIANT,
        backdrop = readerBackdrop,
        darkPaperOverride = isPaperDark,
        tintOverride = readerHudLightTint,
        enabled = enabled,
        visibilityProvider = sideOrbsAlphaProvider,
        scaleProvider = { 0.94f + 0.06f * sideOrbsAlphaProvider().coerceIn(0f, 1f) },
        spotlightAccentColor = dockActiveTint,
        contentDescription = if (hasBookmarkHere) "移除书签" else "添加书签",
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    val s = bookmarkScale * glyphScale
                    scaleX = s
                    scaleY = s
                },
        ) {
            Icon(
                imageVector = SquartorIcons.BookmarkBorder,
                contentDescription = null,
                tint = lerpColor(iconTint, dockActiveTint, bookmarkFillProgress * 0.65f),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (1f - bookmarkFillProgress * 0.55f).coerceIn(0f, 1f)
                    },
            )
            if (bookmarkFillProgress > 0.005f) {
                Icon(
                    imageVector = SquartorIcons.Bookmark,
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
    readerBackdrop: GlassSceneBackdrop,
    onTogglePlayPause: () -> Unit,
    onStopTts: () -> Unit,
    onRestoreHud: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible && com.squartor.reader.data.SQUARTOR_AUDIOBOOK_FEATURE_ENABLED,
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

@Stable
internal class ReaderMangaScrollOverlayState {
    val elasticPullPxState = mutableFloatStateOf(0f)
    val triggerPullPxState = mutableFloatStateOf(1f)
    val hasNextChapterState = mutableStateOf(false)
    val hasPrevChapterState = mutableStateOf(false)
    val nextChapterTitleState = mutableStateOf("")
    val prevChapterTitleState = mutableStateOf("")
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
    useCornerPills: Boolean = false,
    glassPalette: AppPalette? = null,
    glassStyle: ReadingStyle? = null,
    glassBackdrop: GlassSceneBackdrop? = null,
    modifier: Modifier = Modifier,
) {
    val inkColor = when {
        useCornerPills -> if (isPaperDark) {
            Color(0xFFF5F7FC).copy(alpha = 0.94f)
        } else {
            Color(0xFF14161D).copy(alpha = 0.90f)
        }
        useLegibleTextShadow -> readerPaper.text.copy(alpha = if (isPaperDark) 0.78f else 0.74f)
        else -> readerPaper.muted.copy(alpha = if (isPaperDark) 0.54f else 0.50f)
    }
    val textShadow = remember(useLegibleTextShadow, useCornerPills, isPaperDark) {
        if (useLegibleTextShadow && !useCornerPills) {
            glassLegibleTextShadow(isLight = !isPaperDark, subtle = true)
        } else {
            null
        }
    }
    val labelStyle = remember(inkColor, textShadow, useCornerPills) {
        TextStyle(
            color = inkColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = if (useCornerPills) 0.2.sp else 0.25.sp,
            fontFeatureSettings = "tnum",
            shadow = textShadow,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }
    val footerPageLabel = if (isMangaPageMode && pageCount <= 1) {
        "第 $currentChapter / $chapterCount 页"
    } else {
        "第 $currentChapter/$chapterCount 章  ·  $currentPage/$pageCount"
    }
    var footerOverflow by remember(footerPageLabel) { mutableStateOf(false) }

    if (useCornerPills) {
        val useLiveGlass = glassBackdrop != null && glassPalette != null && glassStyle != null
        val pillLegibilityVeil = if (isPaperDark) {
            Color(0xFF14161E).copy(alpha = if (useLiveGlass) 0.28f else 0.66f)
        } else {
            Color(0xFFFFFFFF).copy(alpha = if (useLiveGlass) 0.28f else 0.80f)
        }
        val pillHPad = (horizontalPadding - 4.dp).coerceAtLeast(10.dp)
        val pillBPad = (bottomPadding - 2.dp).coerceAtLeast(6.dp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
                .fillMaxWidth()
                .padding(
                    start = pillHPad,
                    end = pillHPad,
                    bottom = pillBPad,
                ),
        ) {
            ReaderFooterLiquidGlassPill(
                useLiveGlass = useLiveGlass,
                glassPalette = glassPalette,
                glassStyle = glassStyle,
                glassBackdrop = glassBackdrop,
                isPaperDark = isPaperDark,
                legibilityVeil = pillLegibilityVeil,
                horizontalPad = 8.dp,
            ) {
                Icon(
                    imageVector = if (isPaperDark) SquartorIcons.DarkMode else SquartorIcons.WbSunny,
                    contentDescription = null,
                    tint = inkColor.copy(alpha = 0.88f),
                    modifier = Modifier.size(10.5.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = clockText,
                    style = labelStyle,
                    maxLines = 1,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            ReaderFooterLiquidGlassPill(
                useLiveGlass = useLiveGlass,
                glassPalette = glassPalette,
                glassStyle = glassStyle,
                glassBackdrop = glassBackdrop,
                isPaperDark = isPaperDark,
                legibilityVeil = pillLegibilityVeil,
                horizontalPad = 9.dp,
            ) {
                if (isBookmarked) {
                    Icon(
                        imageVector = SquartorIcons.Bookmark,
                        contentDescription = null,
                        tint = accentColor.copy(alpha = 0.92f),
                        modifier = Modifier.size(11.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = footerPageLabel,
                    style = labelStyle.copy(
                        color = if (isBookmarked) accentColor.copy(alpha = 0.94f) else inkColor,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    onTextLayout = { footerOverflow = it.didOverflowWidth || it.hasVisualOverflow },
                    modifier = Modifier.readerRightEdgeFadeMask(enabled = footerOverflow, fadeWidthDp = 14.dp),
                )
            }
        }
        return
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
            imageVector = if (isPaperDark) SquartorIcons.DarkMode else SquartorIcons.WbSunny,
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
                imageVector = SquartorIcons.Bookmark,
                contentDescription = null,
                tint = accentColor.copy(alpha = 0.82f),
                modifier = Modifier.size(11.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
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

@Composable
private fun ReaderFooterLiquidGlassPill(
    useLiveGlass: Boolean,
    glassPalette: AppPalette?,
    glassStyle: ReadingStyle?,
    glassBackdrop: GlassSceneBackdrop?,
    isPaperDark: Boolean,
    legibilityVeil: Color,
    horizontalPad: Dp,
    content: @Composable RowScope.() -> Unit,
) {
    // Each corner pill MUST construct its own independent `ios27GlassSurface` modifier instance so
    // remembered bounds/refract layers are never shared between the left clock pill and right page pill.
    val surfaceMod: Modifier = if (useLiveGlass && glassPalette != null && glassStyle != null && glassBackdrop != null) {
        Modifier
            .ios27GlassSurface(
                shape = CircleShape,
                palette = glassPalette,
                style = glassStyle,
                variant = Ios27GlassVariant.Chrome,
                backdrop = glassBackdrop,
                isInteractive = false,
                showContrastBorder = false,
                showRim = false,
                darkPaperOverride = isPaperDark,
                shadowScale = if (isPaperDark) 0f else 0.55f,
                showFingerHighlight = false,
            )
            .clip(CircleShape)
            .background(legibilityVeil, CircleShape)
    } else {
        Modifier
            .clip(CircleShape)
            .background(legibilityVeil, CircleShape)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = surfaceMod.padding(horizontal = horizontalPad, vertical = 3.5.dp),
        content = content,
    )
}

/**
 * Floating borderless Liquid Glass Pull-to-Next / Pull-to-Prev chapter progress capsule rendered
 * OUTSIDE `glassSceneBackdrop` so it refracts the live scrolling manga canvas without any RenderNode
 * cycle and without adding dead static empty padding below the final manga page.
 */
@Composable
internal fun BoxScope.ReaderChapterPullGlassOverlay(
    state: ReaderMangaScrollOverlayState,
    palette: AppPalette,
    style: ReadingStyle,
    isPaperDark: Boolean,
    backdrop: GlassSceneBackdrop?,
    effectiveTopPadding: Dp,
    navBarBottom: Dp,
) {
    val pullVal = state.elasticPullPxState.floatValue
    val triggerPx = state.triggerPullPxState.floatValue.coerceAtLeast(1f)
    val isNextPull = pullVal > 4f && state.hasNextChapterState.value
    val isPrevPull = pullVal < -4f && state.hasPrevChapterState.value
    if (!isNextPull && !isPrevPull) return

    val pullFrac = (abs(pullVal) / triggerPx).coerceIn(0f, 1f)
    val smoothVis = (pullFrac * 1.45f).coerceIn(0f, 1f)
    val ready = abs(pullVal) >= triggerPx
    val accentFill = resolveAppleSolidAccentFill(palette, isPaperDark)
    val pillTextColor by animateColorAsState(
        targetValue = when {
            ready -> com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(accentFill)
            isPaperDark -> Color(0xFFF5F7FC).copy(alpha = 0.94f)
            else -> Color(0xFF14161D).copy(alpha = 0.90f)
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "chapterPullGlassText",
    )
    val readyOverlayAlpha by animateFloatAsState(
        targetValue = if (ready) 0.78f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "chapterPullReadyAlpha",
    )
    val pillScale by animateFloatAsState(
        targetValue = if (ready) 1.045f else (0.92f + 0.08f * smoothVis),
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 440f),
        label = "chapterPullGlassScale",
    )
    val arrowRotation by animateFloatAsState(
        targetValue = if (ready) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f),
        label = "chapterPullGlassArrow",
    )
    val targetTitle = if (isNextPull) state.nextChapterTitleState.value else state.prevChapterTitleState.value
    val baseLegibilityVeil = if (isPaperDark) {
        Color(0xFF14161E).copy(alpha = if (backdrop != null) 0.22f else 0.72f)
    } else {
        Color(0xFFFFFFFF).copy(alpha = if (backdrop != null) 0.24f else 0.84f)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .align(if (isNextPull) Alignment.BottomCenter else Alignment.TopCenter)
            .padding(
                top = if (isPrevPull) maxOf(effectiveTopPadding + 14.dp, 28.dp) else 0.dp,
                bottom = if (isNextPull) maxOf(navBarBottom + 42.dp, 54.dp) else 0.dp,
                start = 24.dp,
                end = 24.dp,
            )
            .graphicsLayer {
                alpha = smoothVis
                scaleX = pillScale
                scaleY = pillScale
            },
    ) {
        val surfaceMod: Modifier = if (backdrop != null) {
            Modifier.ios27GlassSurface(
                shape = CircleShape,
                palette = palette,
                style = style,
                variant = Ios27GlassVariant.Chrome,
                backdrop = backdrop,
                isInteractive = false,
                showContrastBorder = false,
                showRim = false,
                darkPaperOverride = isPaperDark,
                shadowScale = if (isPaperDark) 0f else 0.70f,
                showFingerHighlight = false,
            )
        } else {
            Modifier
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = surfaceMod
                .clip(CircleShape)
                .background(baseLegibilityVeil, CircleShape)
                .drawBehind {
                    if (readyOverlayAlpha > 0.005f) {
                        drawRect(color = accentFill.copy(alpha = readyOverlayAlpha))
                    } else if (pullFrac > 0.01f) {
                        val leadEndX = (size.width * (pullFrac + 0.14f).coerceAtMost(1.12f)).coerceAtLeast(1f)
                        val solidStop = (pullFrac * 0.78f).coerceIn(0f, 0.96f)
                        val fadeEndStop = (pullFrac + 0.14f).coerceIn(solidStop + 0.04f, 1f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to accentFill.copy(alpha = 0.42f),
                                solidStop to accentFill.copy(alpha = 0.28f),
                                fadeEndStop to Color.Transparent,
                                startX = 0f,
                                endX = leadEndX,
                            ),
                        )
                    }
                }
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = if (isNextPull) SquartorIcons.ArrowUpward else SquartorIcons.ArrowDownward,
                contentDescription = null,
                tint = pillTextColor,
                modifier = Modifier
                    .size(15.dp)
                    .graphicsLayer { rotationZ = arrowRotation },
            )
            Spacer(modifier = Modifier.width(6.dp))
            AnimatedContent(
                targetState = ready,
                transitionSpec = {
                    (fadeIn(tween(170, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(170, easing = FastOutSlowInEasing)) { if (targetState) it / 3 else -it / 3 })
                        .togetherWith(
                            fadeOut(tween(120, easing = FastOutSlowInEasing)) +
                                slideOutVertically(tween(170, easing = FastOutSlowInEasing)) { if (targetState) -it / 3 else it / 3 },
                        )
                },
                label = "chapterPullGlassLabel",
            ) { isReady ->
                Text(
                    text = if (isNextPull) {
                        if (isReady) "松开进入下一章 · $targetTitle" else "继续上拉进入下一章 · $targetTitle"
                    } else {
                        if (isReady) "松开返回上一章 · $targetTitle" else "继续下拉返回上一章 · $targetTitle"
                    },
                    color = pillTextColor,
                    fontSize = 12.5.sp,
                    fontWeight = if (isReady) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
