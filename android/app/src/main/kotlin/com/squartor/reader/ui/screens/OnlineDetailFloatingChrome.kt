package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassSegmentedDock
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.MINI_DOCK_HEIGHT
import com.squartor.reader.ui.glass.MINI_DOCK_PAD
import com.squartor.reader.ui.glass.computeMainDockBottomDp
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassSafeHorizontalEdgeFade
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.vitroInteractiveCard

/**
 * Lightweight state bridge connecting [OnlineComicDetailMainBody]'s lower tab pager and scroll
 * position to [OnlineDetailFloatingChromeOverlay]'s bottom floating tab switcher without
 * triggering per-frame composition on horizontal swipes or list scrolls.
 */
@Stable
internal class OnlineDetailLowerTabBridge {
    val showCommentsTabState = mutableStateOf(false)
    val tabHeaderOffScreenState = mutableStateOf(false)
    val activeTabState = mutableIntStateOf(0)
    var progressProvider: () -> Float = { 0f }
    var onSelectTab: ((Int) -> Unit)? = null
}

/**
 * Layer 2 Floating Real Liquid Glass Chrome for [OnlineComicDetailFullScreenContent]:
 * - Top-Left live Vitro Back Orb (live from Frame 0, zero material swap!)
 * - Center Collapsing Liquid Glass Title Pill
 * - Bottom-Left Floating Liquid Glass Back-to-Top Orb
 * - Bottom-Center Copied-Tag Toast Pill
 */
@Composable
internal fun BoxScope.OnlineDetailFloatingChromeOverlay(
    summaryKey: String,
    displayTitle: String,
    topInset: Dp,
    navBottom: Dp,
    palette: AppPalette,
    effectiveDetailBackdrop: GlassSceneBackdrop?,
    suspendDetailGlass: Boolean,
    showCollapsedBarTitle: Boolean,
    isClosing: Boolean,
    heroProgressProvider: () -> Float,
    copiedTagToast: String?,
    onBackClick: () -> Unit,
    onBackToTopClick: () -> Unit,
    isLightNovel: Boolean = false,
    lowerTabBridge: OnlineDetailLowerTabBridge? = null,
    canvasBg: Color = palette.background,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    // Synchronize all 3 floating detail capsules (top title pill, bottom-left back-to-top orb, and
    // bottom-center tab switcher) onto ONE shared scroll visibility trigger so they enter/exit together.
    val showFloatingScrollChrome by remember(summaryKey, showCollapsedBarTitle, lowerTabBridge, isClosing) {
        derivedStateOf {
            val heroReady = heroProgressProvider() > 0.85f && !isClosing
            if (!heroReady) return@derivedStateOf false
            val bridge = lowerTabBridge
            if (bridge != null && bridge.showCommentsTabState.value) {
                bridge.tabHeaderOffScreenState.value
            } else {
                showCollapsedBarTitle
            }
        }
    }
    // Single shared reveal fraction driving all 3 floating capsules + top veil simultaneously
    // with CompositingStrategy.ModulateAlpha (0 grey shadow-clipping rectangles in Light Mode!).
    val floatingChromeVis by animateFloatAsState(
        targetValue = if (showFloatingScrollChrome) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (showFloatingScrollChrome) 190 else 140,
            easing = FastOutSlowInEasing,
        ),
        label = "detailFloatingChromeVis",
    )
    if (floatingChromeVis > 0.005f) {
        val isLightMode = palette.isLight
        val veilBrush = remember(canvasBg, isLightMode) {
            if (isLightMode) {
                // Airy iOS 26 .soft status-bar fade: protects status-bar legibility without
                // casting a milky white fog curtain over comments below the floating pills.
                Brush.verticalGradient(
                    0.00f to canvasBg.copy(alpha = 0.64f),
                    0.42f to canvasBg.copy(alpha = 0.36f),
                    0.75f to canvasBg.copy(alpha = 0.10f),
                    1.00f to Color.Transparent,
                )
            } else {
                Brush.verticalGradient(
                    0.00f to canvasBg.copy(alpha = 0.88f),
                    0.52f to canvasBg.copy(alpha = 0.68f),
                    0.82f to canvasBg.copy(alpha = 0.24f),
                    1.00f to Color.Transparent,
                )
            }
        }
        Spacer(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(topInset + if (isLightMode) 54.dp else 64.dp)
                .drawBehind {
                    drawRect(brush = veilBrush, alpha = floatingChromeVis)
                },
        )
    }

    val topOrbTint = if (palette.isLight) {
        Color.White.copy(alpha = 0.56f)
    } else {
        Color(0xFF161922).copy(alpha = 0.52f)
    }
    val topOrbIconTint = if (palette.isLight) Color(0xFF161922) else Color.White
    val bottomDockPad = computeMainDockBottomDp(navBottom)
    val isolatedBottomBackdrop = rememberIsolatedVitroBackdrop(effectiveDetailBackdrop)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .padding(top = topInset + 10.dp, start = 20.dp, end = 20.dp),
    ) {
        // Left Back Orb (exact SettingsAboutSubPage Liquid Glass interactive orb!)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = "返回"
                }
                .vitroInteractiveCard(
                    shape = CircleShape,
                    variant = Ios27GlassVariant.Chrome,
                    palette = palette,
                    style = readingStyle,
                    backdrop = effectiveDetailBackdrop,
                    disableVitroBackdrop = effectiveDetailBackdrop == null,
                    suspendVitroBlur = suspendDetailGlass,
                    tintOverride = topOrbTint,
                    showFloatingCapsuleChrome = true,
                    verticalOnly = false,
                    maxPullDp = 14.dp,
                    pressScaleTarget = null,
                    onClick = onBackClick,
                ),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                tint = topOrbIconTint,
                modifier = Modifier.size(20.dp),
            )
        }

        // Center Collapsing Liquid Glass Title Pill (fades in simultaneously with bottom capsules,
        // marquee-scrolling overflowing book titles with glass-safe AGSL soft horizontal edge fade).
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.weight(1f),
        ) {
            if (floatingChromeVis > 0.004f) {
                var marqueeViewportWidthPx by remember(displayTitle) { mutableIntStateOf(0) }
                var titleTextWidthPx by remember(displayTitle) { mutableIntStateOf(0) }
                val titleOverflows = marqueeViewportWidthPx > 0 && titleTextWidthPx > marqueeViewportWidthPx
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = floatingChromeVis
                            val sc = lerp(0.86f, 1f, floatingChromeVis)
                            scaleX = sc
                            scaleY = sc
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                        .height(44.dp)
                        .ios27GlassSurface(
                            shape = CircleShape,
                            palette = palette,
                            style = readingStyle,
                            variant = Ios27GlassVariant.Chrome,
                            backdrop = effectiveDetailBackdrop,
                            isInteractive = false,
                            showContrastBorder = false,
                            suspendVitroBlur = suspendDetailGlass,
                            showFingerHighlight = false,
                            tintOverride = topOrbTint,
                        )
                        .padding(horizontal = if (titleOverflows) 4.dp else 14.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .onSizeChanged { marqueeViewportWidthPx = it.width }
                            .glassSafeHorizontalEdgeFade(
                                fadeWidth = 14.dp,
                                enabled = titleOverflows,
                            )
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                initialDelayMillis = 1200,
                                repeatDelayMillis = 1800,
                                spacing = MarqueeSpacing(36.dp),
                                velocity = 34.dp,
                            )
                            .padding(horizontal = if (titleOverflows) 12.dp else 0.dp),
                    ) {
                        Text(
                            text = displayTitle.displayAppZh(),
                            color = topOrbIconTint,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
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

        // Right balance spacer (keeps collapsed title pill dead-center; comments moved inline into lower dual-tab!)
        Spacer(modifier = Modifier.size(44.dp))
    }

    // Bottom-Left Floating Liquid Glass Back-to-Top Orb (1:1 visual parity with Top-Left Back Orb!)
    if (floatingChromeVis > 0.004f) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, bottom = bottomDockPad)
                .graphicsLayer {
                    alpha = floatingChromeVis
                    val sc = lerp(0.86f, 1f, floatingChromeVis)
                    scaleX = sc
                    scaleY = sc
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .size(44.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = "回到顶部"
                }
                .vitroInteractiveCard(
                    shape = CircleShape,
                    variant = Ios27GlassVariant.Chrome,
                    palette = palette,
                    style = readingStyle,
                    backdrop = effectiveDetailBackdrop,
                    disableVitroBackdrop = effectiveDetailBackdrop == null,
                    suspendVitroBlur = suspendDetailGlass,
                    tintOverride = topOrbTint,
                    showFloatingCapsuleChrome = true,
                    verticalOnly = false,
                    maxPullDp = 14.dp,
                    pressScaleTarget = null,
                    onClick = {
                        if (showFloatingScrollChrome) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBackToTopClick()
                        }
                    },
                ),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = null,
                tint = topOrbIconTint,
                modifier = Modifier.size(22.dp),
            )
        }
    }

    // Bottom-Center Canonical Floating Liquid Glass Segmented Mini-Dock (`章节目录 | 吐槽`/`评论`):
    // 1:1 spec parity with Shelf / Recent Reading / Comic Updates (`LiquidGlassSegmentedDock`),
    // combining 144Hz scrub/droplet physics with live 120Hz horizontal-pager tracking.
    val showBottomTabPill = showFloatingScrollChrome &&
        (lowerTabBridge?.showCommentsTabState?.value == true)
    if (floatingChromeVis > 0.004f && lowerTabBridge?.showCommentsTabState?.value == true) {
        val bridge = lowerTabBridge
        val labels = remember(isLightNovel) {
            listOf("章节目录", if (isLightNovel) "评论" else "吐槽")
        }
        val slotWidthDp = 78.dp
        val segPillWidthDp = slotWidthDp * labels.size + MINI_DOCK_PAD * 2
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomDockPad)
                .graphicsLayer {
                    alpha = floatingChromeVis
                    val sc = lerp(0.86f, 1f, floatingChromeVis)
                    scaleX = sc
                    scaleY = sc
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .width(segPillWidthDp)
                .height(MINI_DOCK_HEIGHT)
                .drawBehind {
                    syncVitroBackdropCoordinates(from = effectiveDetailBackdrop, to = isolatedBottomBackdrop)
                },
        ) {
            LiquidGlassSegmentedDock(
                labels = labels,
                selectedIndex = bridge.activeTabState.intValue.coerceIn(0, labels.lastIndex),
                onSelectIndex = { idx ->
                    bridge.onSelectTab?.invoke(idx)
                },
                palette = palette,
                backdrop = isolatedBottomBackdrop,
                slotWidth = slotWidthDp,
                style = readingStyle,
                isHidden = floatingChromeVis <= 0.004f,
                suspendVitroBlur = suspendDetailGlass,
                touchEnabled = showBottomTabPill,
                externalProgressProvider = { bridge.progressProvider() },
                modifier = Modifier.wrapContentSize(unbounded = true),
            )
        }
    }

    // Subtle floating Liquid Glass toast pill when user long-presses a tag to copy
    AnimatedVisibility(
        visible = copiedTagToast != null,
        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 },
        exit = fadeOut(tween(160)),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = navBottom + if (showBottomTabPill) 78.dp else 28.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .height(36.dp)
                .ios27GlassSurface(
                    shape = CircleShape,
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = effectiveDetailBackdrop,
                    isInteractive = false,
                    showContrastBorder = false,
                    suspendVitroBlur = suspendDetailGlass,
                    showFingerHighlight = false,
                )
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = copiedTagToast.orEmpty(),
                color = palette.text,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}
