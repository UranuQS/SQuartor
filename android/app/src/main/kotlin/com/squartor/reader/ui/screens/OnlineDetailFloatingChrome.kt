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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.GlassBackdrop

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
    effectiveDetailBackdrop: GlassBackdrop?,
    suspendDetailGlass: Boolean,
    showCollapsedBarTitle: Boolean,
    isClosing: Boolean,
    heroProgressProvider: () -> Float,
    copiedTagToast: String?,
    onBackClick: () -> Unit,
    onBackToTopClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current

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

    // Subtle floating Liquid Glass toast pill when user long-presses a tag to copy
    AnimatedVisibility(
        visible = copiedTagToast != null,
        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 },
        exit = fadeOut(tween(160)),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = navBottom + 28.dp),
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
