package com.squartor.reader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.glassPressable
import kotlin.math.roundToInt

/**
 * Isolated recomposition host for the focused-tile on-cover HUD:
 * reads `physics.activeFocus`, `physics.focusProgressAnim.value`, `heroSlotAlpha`, and
 * `hudPostHeroAlpha` strictly inside its own Composable scope so HUD fade-in / Hero handoff
 * animations never trigger recomposition of the 144Hz poster wall Canvas.
 */
@Composable
internal fun StatsPosterWallFocusedHudHost(
    physics: StatsPosterWallPhysicsState,
    unitById: Map<String, PosterWallBookUnit>,
    stageOriginInRoot: Offset,
    heroSlotAlpha: (String) -> Float,
    palette: AppPalette,
    onDismiss: () -> Unit,
    onOpenBookFromFocusedTile: (BookEntry, Rect?) -> Unit,
) {
    val hudPostHeroAlpha = remember { Animatable(1f) }
    val foc = physics.activeFocus
    val focusedBookIdForHero = foc?.unit?.leadBook?.id
    val isHeroTakingOverFocused = focusedBookIdForHero != null && heroSlotAlpha(focusedBookIdForHero) < 0.5f

    // Smoothly hide HUD the instant Reader Hero launches, then gently fade HUD back in (180ms) after landing!
    LaunchedEffect(focusedBookIdForHero, isHeroTakingOverFocused, physics.hudResetTick) {
        if (focusedBookIdForHero == null) {
            hudPostHeroAlpha.snapTo(1f)
        } else if (isHeroTakingOverFocused) {
            hudPostHeroAlpha.snapTo(0f)
        } else if (hudPostHeroAlpha.value < 0.99f) {
            hudPostHeroAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            )
        }
    }

    val focT = physics.focusProgressAnim.value.coerceIn(0f, 1f)
    if (foc != null && focT > 0.25f) {
        val liveUnit = unitById[foc.unit.id] ?: foc.unit
        val liveFoc = if (liveUnit === foc.unit) foc else foc.copy(unit = liveUnit)
        val liveRect = computeFocusedLiveRect(liveFoc, focT)
        val slotA = heroSlotAlpha(liveFoc.unit.leadBook.id).coerceIn(0f, 1f)
        val hudAlpha = ((focT - 0.28f) / 0.55f).coerceIn(0f, 1f) * slotA * hudPostHeroAlpha.value.coerceIn(0f, 1f)
        val liveRectInRoot = Rect(
            left = stageOriginInRoot.x + liveRect.left,
            top = stageOriginInRoot.y + liveRect.top,
            right = stageOriginInRoot.x + liveRect.right,
            bottom = stageOriginInRoot.y + liveRect.bottom,
        )
        FocusedTileOnCoverHud(
            focus = liveFoc,
            screenLeftPx = liveRect.left,
            screenTopPx = liveRect.top,
            screenWidthPx = liveRect.width,
            screenHeightPx = liveRect.height,
            hudAlpha = hudAlpha,
            palette = palette,
            onDismiss = onDismiss,
            onOpenBook = { onOpenBookFromFocusedTile(liveFoc.unit.leadBook, liveRectInRoot) },
        )
    }
}

/**
 * Interactive metadata + 「继续阅读」 HUD anchored 1:1 directly over the in-place camera-zoomed book cover.
 */
@Composable
internal fun FocusedTileOnCoverHud(
    focus: CameraFocusTile,
    screenLeftPx: Float,
    screenTopPx: Float,
    screenWidthPx: Float,
    screenHeightPx: Float,
    hudAlpha: Float,
    palette: AppPalette,
    onDismiss: () -> Unit,
    onOpenBook: () -> Unit,
) {
    val density = LocalDensity.current
    val unit = focus.unit
    Box(
        modifier = Modifier
            .offset { IntOffset(screenLeftPx.roundToInt(), screenTopPx.roundToInt()) }
            .size(
                width = with(density) { screenWidthPx.coerceAtLeast(32f).toDp() },
                height = with(density) { screenHeightPx.coerceAtLeast(32f).toDp() },
            )
            .graphicsLayer { alpha = hudAlpha }
            .padding(16.dp),
    ) {
        // Top-left rank / share badge
        val badgeLabel = buildString {
            append("#${focus.rankInView + 1}")
            if (unit.seconds > 0) {
                val pct = (unit.share * 100f).roundToInt().coerceAtLeast(1)
                append(if (focus.isInsideSeriesDrillDown) " · 系列占比 $pct%" else " · 占比 $pct%")
            } else {
                append(" · 本期未读")
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .clip(CircleShape)
                .background(Color(0x8A0D0F16))
                .border(0.6.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(
                text = badgeLabel,
                color = Color.White.copy(alpha = 0.95f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
        }

        // Top-right crisp close orb
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(32.dp)
                .clip(CircleShape)
                .background(Color(0x8A0D0F16))
                .border(0.6.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                .glassPressable(
                    onClick = onDismiss,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = true,
                    contentDescription = "关闭封面预览",
                ),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(16.dp),
            )
        }

        // Bottom on-cover title, author, reading duration, progress bar & 「继续阅读」
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = unit.displayTitle.displayAppZh(),
                    color = Color.White,
                    fontSize = 19.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        shadow = Shadow(Color.Black.copy(alpha = 0.80f), Offset(0f, 1.5f), 8f),
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                )
                val authorText = unit.author.takeIf { it.isNotBlank() && it != "未知作者" }
                if (authorText != null) {
                    Text(
                        text = authorText,
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            shadow = Shadow(Color.Black.copy(alpha = 0.72f), Offset(0f, 1f), 6f),
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val pct = (unit.avgProgress * 100.0).roundToInt().coerceIn(0, 100)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = if (unit.seconds > 0) formatPlainDuration(unit.seconds) else "本期未读",
                        color = Color.White.copy(alpha = 0.96f),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TabularNumStyle.copy(
                            shadow = Shadow(Color.Black.copy(alpha = 0.72f), Offset(0f, 1f), 6f),
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                    Text(
                        text = "·",
                        color = Color.White.copy(alpha = 0.56f),
                        fontSize = 12.sp,
                    )
                    Text(
                        text = "进度 $pct%",
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        style = TabularNumStyle.copy(
                            shadow = Shadow(Color.Black.copy(alpha = 0.72f), Offset(0f, 1f), 6f),
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }

                val coverTick = CoverAssetCache.observeBookVersion(unit.leadBook.id)
                val coverButtonColorTarget = remember(unit.leadBook.id, unit.leadBook.coverPath, coverTick, palette.primary) {
                    val raw = CoverAssetCache.getAmbientColor(unit.leadBook, palette.primary)
                    val hsl = FloatArray(3)
                    ColorUtils.colorToHSL(raw.toArgb(), hsl)
                    // Preserve book cover hue while guaranteeing vibrant legibility behind white CTA text
                    hsl[1] = hsl[1].coerceIn(0.32f, 0.74f)
                    hsl[2] = hsl[2].coerceIn(0.34f, 0.50f)
                    Color(ColorUtils.HSLToColor(hsl))
                }
                val coverButtonColor by animateColorAsState(
                    targetValue = coverButtonColorTarget,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    label = "statsFocusedCtaCoverColor",
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(coverButtonColor.copy(alpha = 0.94f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                        .glassPressable(
                            onClick = onOpenBook,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            haptic = HapticFeedbackType.TextHandleMove,
                            isDarkSurface = true,
                        )
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "继续阅读",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.24f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(unit.avgProgress.toFloat().coerceIn(0.03f, 1f))
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.94f)),
                )
            }
        }
    }
}

@Composable
internal fun EmptyPosterWallState(
    allTimeSeconds: Int,
    isAllGranularity: Boolean,
    hidePlaceholder: Boolean,
    fallbackResumeBook: BookEntry?,
    palette: AppPalette,
    isDark: Boolean,
    topInset: Dp = 0.dp,
    bottomGlowHeightDp: Dp = 200.dp,
    onSwitchToAll: () -> Unit,
    onOpenBookWithBounds: (BookEntry, Rect?) -> Unit,
) {
    val silhouetteTint = palette.text.copy(alpha = if (isDark) 0.07f else 0.055f)
    val contentAlpha by animateFloatAsState(
        targetValue = if (hidePlaceholder) 0f else 1f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "emptyWallPlaceholderAlpha",
    )
    val canvasBg = palette.unifiedCanvasBackground
    val topSkylightBrush = remember(palette.primary, palette.isLight) {
        val peakAlpha = if (palette.isLight) 0.085f else 0.095f
        Brush.verticalGradient(
            0.00f to palette.primary.copy(alpha = peakAlpha),
            0.52f to palette.primary.copy(alpha = peakAlpha * 0.36f),
            1.00f to Color.Transparent,
        )
    }
    // Unified open-canvas background (#0A0B0F dark / #F5F5F7 light) + top skylight + bottom dock
    // dithered theme glow matching Shelf, Online Browse, and AnnotationsWall 1:1 (UI_DESIGN_SPEC §9.1).
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(topInset + 10.dp + 44.dp + 120.dp)
                .background(topSkylightBrush),
        )
        if (isDark) {
            DitheredDockBottomThemeGlow(
                accentColor = palette.primary,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(bottomGlowHeightDp),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(28.dp)
                .graphicsLayer { alpha = contentAlpha },
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 68.dp, height = 92.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(silhouetteTint)
                        .border(0.7.dp, palette.text.copy(alpha = 0.08f), RoundedCornerShape(6.dp)),
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 54.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(silhouetteTint),
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(silhouetteTint),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "这一期还没有阅读足迹",
                    color = palette.text.copy(alpha = 0.88f),
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "翻开一本书，封面会在这里铺开整面海报墙",
                    color = palette.muted,
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center,
                )
            }

            if (allTimeSeconds > 0 && !isAllGranularity) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.primary.copy(alpha = if (isDark) 0.22f else 0.13f))
                        .border(0.6.dp, palette.primary.copy(alpha = 0.36f), CircleShape)
                        .glassPressable(
                            onClick = onSwitchToAll,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            haptic = HapticFeedbackType.TextHandleMove,
                            isDarkSurface = isDark,
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "查看全部海报墙",
                        color = palette.accentText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else if (fallbackResumeBook != null) {
                var btnBounds by remember { mutableStateOf<Rect?>(null) }
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { if (it.isAttached) btnBounds = it.boundsInRoot() }
                        .clip(CircleShape)
                        .background(palette.primary)
                        .glassPressable(
                            onClick = { onOpenBookWithBounds(fallbackResumeBook, btnBounds) },
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            haptic = HapticFeedbackType.TextHandleMove,
                            isDarkSurface = true,
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "继续阅读《${cleanBookTitle(fallbackResumeBook.title).displayAppZh()}》",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
