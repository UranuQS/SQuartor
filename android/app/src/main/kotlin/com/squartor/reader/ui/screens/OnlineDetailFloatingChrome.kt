package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.MINI_DOCK_DARK_INACTIVE_INK
import com.squartor.reader.ui.glass.MINI_DOCK_LIGHT_INACTIVE_INK
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27DockRestingPillColorFor
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.vitroInteractiveCard
import com.squartor.reader.ui.glass.GlassSceneBackdrop

/**
 * Lightweight state bridge connecting [OnlineComicDetailMainBody]'s lower tab pager and scroll
 * position to [OnlineDetailFloatingChromeOverlay]'s bottom floating tab switcher without
 * triggering per-frame composition on horizontal swipes or list scrolls.
 */
@Stable
internal class OnlineDetailLowerTabBridge {
    val showCommentsTabState = mutableStateOf(false)
    val tabHeaderOffScreenState = mutableStateOf(false)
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
    val topBarVeilAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (showCollapsedBarTitle) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "detailTopBarVeilAlpha",
    )
    if (topBarVeilAlpha > 0.005f) {
        val veilBrush = remember(canvasBg) {
            androidx.compose.ui.graphics.Brush.verticalGradient(
                0.00f to canvasBg.copy(alpha = 0.96f),
                0.76f to canvasBg.copy(alpha = 0.94f),
                0.90f to canvasBg.copy(alpha = 0.45f),
                1.00f to Color.Transparent,
            )
        }
        Spacer(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(topInset + 72.dp)
                .drawBehind {
                    drawRect(brush = veilBrush, alpha = topBarVeilAlpha)
                },
        )
    }

    val topOrbTint = if (palette.isLight) {
        Color.White.copy(alpha = 0.56f)
    } else {
        Color(0xFF161922).copy(alpha = 0.52f)
    }
    val topOrbIconTint = if (palette.isLight) Color(0xFF161922) else Color.White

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
                    pressScaleTarget = 1.12f,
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

        // Center Collapsing Liquid Glass Title Pill (fades in once scrolled past cover)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.weight(1f),
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = showCollapsedBarTitle,
                enter = fadeIn(tween(180, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(140)),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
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
                        .padding(horizontal = 18.dp),
                ) {
                    Text(
                        text = displayTitle.displayAppZh(),
                        color = topOrbIconTint,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Right balance spacer (keeps collapsed title pill dead-center; comments moved inline into lower dual-tab!)
        Spacer(modifier = Modifier.size(44.dp))
    }

    // Bottom-Left Floating Liquid Glass Back-to-Top Orb (1:1 visual parity with Top-Left Back Orb!)
    val showBackToTopOrb by remember(summaryKey, showCollapsedBarTitle, isClosing) {
        derivedStateOf { showCollapsedBarTitle && heroProgressProvider() > 0.85f && !isClosing }
    }
    AnimatedVisibility(
        visible = showBackToTopOrb,
        enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
            scaleIn(initialScale = 0.86f, animationSpec = tween(200, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(140)) +
            scaleOut(targetScale = 0.88f, animationSpec = tween(140)),
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(start = 20.dp, bottom = navBottom + 24.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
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
                    pressScaleTarget = 1.12f,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBackToTopClick()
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

    // Bottom-Center Floating Liquid Glass Tab Switcher (`章节目录 | 吐槽`/`评论`):
    // appears naturally alongside the 44.dp Back-to-Top orb with matching 44.dp height once the
    // inline lower tab header scrolls off screen, tracking live horizontal swipes at 120Hz.
    val showBottomTabPill by remember(summaryKey, lowerTabBridge, isClosing) {
        derivedStateOf {
            val bridge = lowerTabBridge ?: return@derivedStateOf false
            bridge.showCommentsTabState.value &&
                bridge.tabHeaderOffScreenState.value &&
                heroProgressProvider() > 0.85f &&
                !isClosing
        }
    }
    AnimatedVisibility(
        visible = showBottomTabPill,
        enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
            scaleIn(initialScale = 0.86f, animationSpec = tween(200, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(140)) +
            scaleOut(targetScale = 0.88f, animationSpec = tween(140)),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = navBottom + 24.dp),
    ) {
        val bridge = lowerTabBridge
        val isDarkGlass = !palette.isLight
        val activePillColor = remember(palette, readingStyle.glassBlurLevel) {
            ios27DockRestingPillColorFor(
                palette = palette,
                blurLevel = readingStyle.glassBlurLevel,
                isDark = isDarkGlass,
            )
        }
        val activeInk = topOrbIconTint
        val inactiveInk = if (palette.isLight) MINI_DOCK_LIGHT_INACTIVE_INK else MINI_DOCK_DARK_INACTIVE_INK
        val labelStyle = remember {
            opticalCenteredButtonTextStyle(13.sp, FontWeight.SemiBold)
        }
        val slotWidthDp = 80.dp
        val padDp = 4.dp
        val labels = remember(isLightNovel) {
            listOf("章节目录", if (isLightNovel) "评论" else "吐槽")
        }
        Box(
            modifier = Modifier
                .width(slotWidthDp * 2 + padDp * 2)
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
                .drawBehind {
                    val p = (bridge?.progressProvider?.invoke() ?: 0f).coerceIn(0f, 1f)
                    val padPx = padDp.toPx()
                    val innerW = (size.width - padPx * 2f).coerceAtLeast(1f)
                    val slotW = innerW * 0.5f
                    val pillH = (size.height - padPx * 2f).coerceAtLeast(1f)
                    val pillLeft = padPx + slotW * p
                    drawRoundRect(
                        color = activePillColor,
                        topLeft = Offset(pillLeft, padPx),
                        size = Size(slotW, pillH),
                        cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f),
                    )
                }
                .padding(padDp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            ) {
                labels.forEachIndexed { idx, tabLabel ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(slotWidthDp)
                            .fillMaxHeight()
                            .semantics(mergeDescendants = true) {
                                role = Role.Tab
                                selected = ((bridge?.progressProvider?.invoke() ?: 0f) >= 0.5f) == (idx == 1)
                                contentDescription = tabLabel
                            }
                            .glassPressable(
                                onClick = {
                                    bridge?.onSelectTab?.invoke(idx)
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = isDarkGlass,
                            ),
                    ) {
                        BasicText(
                            text = tabLabel,
                            style = labelStyle,
                            color = ColorProducer {
                                val p = (bridge?.progressProvider?.invoke() ?: 0f).coerceIn(0f, 1f)
                                val weight = if (idx == 0) 1f - p else p
                                lerpColor(inactiveInk, activeInk, weight)
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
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
