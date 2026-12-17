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
import androidx.compose.runtime.Immutable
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
 * Lightweight immutable snapshot of the Stats focused card HUD chrome captured on tap of
 * 「继续阅读」, allowing Online Detail's Hero flight layer to cross-fade the exact white border,
 * dark vignette, and HUD smoothly `1f -> 0f` on open and `0f -> 1f` on close (0 hard 1-frame cuts).
 */
@Immutable
internal data class StatsFocusedCardChromeSnapshot(
    val badgeLabel: String,
    val title: String,
    val author: String?,
    val durationLabel: String,
    val progressPercent: Int,
    val progressFraction: Float,
    val ctaButtonColor: Color,
    val targetWidthPx: Float,
    val targetHeightPx: Float,
)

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
    val flipHost = LocalHomeSearchFlipHost.current
    val hudPostHeroAlpha = remember { Animatable(1f) }
    val foc = physics.activeFocus
    val focusedBookIdForHero = foc?.unit?.leadBook?.id
    val isHeroTakingOverFocused = focusedBookIdForHero != null && heroSlotAlpha(focusedBookIdForHero) < 0.5f
    val isDetailHeroTakingOver = focusedBookIdForHero != null &&
        flipHost?.detailHeroBookIdState?.value == focusedBookIdForHero
    val wasTakenOverByDetailRef = remember { booleanArrayOf(false) }

    // Smoothly hide HUD the instant local Reader Hero launches, then gently fade HUD back in (180ms) after landing.
    // For Online Detail Hero, the Detail flight layer already cross-fades the identical HUD smoothly `1 -> 0` on open
    // and `0 -> 1` BEFORE landing, so hand back at `alpha = 1f` atomically with zero double-fade blink!
    LaunchedEffect(focusedBookIdForHero, isHeroTakingOverFocused, isDetailHeroTakingOver, physics.hudResetTick) {
        if (focusedBookIdForHero == null) {
            wasTakenOverByDetailRef[0] = false
            hudPostHeroAlpha.snapTo(1f)
        } else if (isDetailHeroTakingOver) {
            wasTakenOverByDetailRef[0] = true
            hudPostHeroAlpha.snapTo(1f)
        } else if (isHeroTakingOverFocused) {
            wasTakenOverByDetailRef[0] = false
            hudPostHeroAlpha.snapTo(0f)
        } else if (wasTakenOverByDetailRef[0]) {
            wasTakenOverByDetailRef[0] = false
            hudPostHeroAlpha.snapTo(1f)
        } else if (hudPostHeroAlpha.value < 0.99f) {
            hudPostHeroAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            )
        }
    }

    if (foc != null) {
        val liveUnit = unitById[foc.unit.id] ?: foc.unit
        val liveFoc = if (liveUnit === foc.unit) foc else foc.copy(unit = liveUnit)
        val targetW = liveFoc.targetUncroppedW.coerceAtLeast(32f)
        val targetH = liveFoc.targetUncroppedH.coerceAtLeast(32f)
        val targetLeft = liveFoc.targetScreenCx - targetW * 0.5f
        val targetTop = liveFoc.targetScreenCy - targetH * 0.5f
        FocusedTileOnCoverHud(
            focus = liveFoc,
            targetLeftPx = targetLeft,
            targetTopPx = targetTop,
            targetWidthPx = targetW,
            targetHeightPx = targetH,
            focusProgressProvider = { physics.focusProgressAnim.value.coerceIn(0f, 1f) },
            interactive = !physics.isReleasingFocus,
            slotAlphaProvider = {
                heroSlotAlpha(liveFoc.unit.leadBook.id).coerceIn(0f, 1f) *
                    hudPostHeroAlpha.value.coerceIn(0f, 1f)
            },
            palette = palette,
            onDismiss = onDismiss,
            onOpenBook = { chromeSnapshot ->
                flipHost?.pendingOpenDetailStatsChromeSnapshotState?.value = chromeSnapshot
                val curRect = computeFocusedLiveRect(liveFoc, physics.focusProgressAnim.value.coerceIn(0f, 1f))
                val liveRectInRoot = Rect(
                    left = stageOriginInRoot.x + curRect.left,
                    top = stageOriginInRoot.y + curRect.top,
                    right = stageOriginInRoot.x + curRect.right,
                    bottom = stageOriginInRoot.y + curRect.bottom,
                )
                onOpenBookFromFocusedTile(liveFoc.unit.leadBook, liveRectInRoot)
            },
        )
    }
}

/**
 * Interactive metadata + 「继续阅读」 HUD anchored 1:1 directly over the in-place camera-zoomed book cover.
 * Laid out once at target bounds and synced purely via GPU `graphicsLayer` (zero mid-flight text squish).
 */
@Composable
internal fun FocusedTileOnCoverHud(
    focus: CameraFocusTile,
    targetLeftPx: Float,
    targetTopPx: Float,
    targetWidthPx: Float,
    targetHeightPx: Float,
    focusProgressProvider: () -> Float,
    interactive: Boolean,
    slotAlphaProvider: () -> Float,
    palette: AppPalette,
    onDismiss: () -> Unit,
    onOpenBook: (StatsFocusedCardChromeSnapshot) -> Unit,
) {
    val density = LocalDensity.current
    val unit = focus.unit
    val badgeLabel = when {
        unit.seconds <= 0 -> "书架藏书 · 本期未读"
        focus.tile.isEcho || focus.rankInView < 0 -> {
            val pct = (unit.share * 100f).roundToInt().coerceAtLeast(1)
            if (focus.isInsideSeriesDrillDown) "系列占比 $pct%" else "占比 $pct%"
        }
        else -> {
            val pct = (unit.share * 100f).roundToInt().coerceAtLeast(1)
            "#${focus.rankInView + 1} · " + if (focus.isInsideSeriesDrillDown) "系列占比 $pct%" else "占比 $pct%"
        }
    }
    val displayTitle = unit.displayTitle.displayAppZh()
    val authorText = unit.author.takeIf { it.isNotBlank() && it != "未知作者" }
    val durationLabel = if (unit.seconds > 0) formatPlainDuration(unit.seconds) else "本期未读"
    val progressPercent = (unit.avgProgress * 100.0).roundToInt().coerceIn(0, 100)
    val progressFraction = unit.avgProgress.toFloat().coerceIn(0.03f, 1f)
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

    Box(
        modifier = Modifier
            .offset { IntOffset(targetLeftPx.roundToInt(), targetTopPx.roundToInt()) }
            .size(
                width = with(density) { targetWidthPx.coerceAtLeast(32f).toDp() },
                height = with(density) { targetHeightPx.coerceAtLeast(32f).toDp() },
            )
            .graphicsLayer {
                val t = focusProgressProvider().coerceIn(0f, 1f)
                val hudAlpha = ((t - 0.42f) / 0.48f).coerceIn(0f, 1f) * slotAlphaProvider().coerceIn(0f, 1f)
                alpha = hudAlpha
                if (hudAlpha > 0.002f) {
                    val liveRect = computeFocusedLiveRect(focus, t)
                    scaleX = (liveRect.width / targetWidthPx).coerceIn(0.2f, 1.5f)
                    scaleY = (liveRect.height / targetHeightPx).coerceIn(0.2f, 1.5f)
                    translationX = (liveRect.left + liveRect.width * 0.5f) - focus.targetScreenCx
                    translationY = (liveRect.top + liveRect.height * 0.5f) - focus.targetScreenCy
                }
            }
            .padding(16.dp),
    ) {
        StatsFocusedCardHudOverlayContent(
            badgeLabel = badgeLabel,
            title = displayTitle,
            author = authorText,
            durationLabel = durationLabel,
            progressPercent = progressPercent,
            progressFraction = progressFraction,
            ctaButtonColor = coverButtonColor,
            interactive = interactive,
            onDismiss = onDismiss,
            onOpenBook = {
                onOpenBook(
                    StatsFocusedCardChromeSnapshot(
                        badgeLabel = badgeLabel,
                        title = displayTitle,
                        author = authorText,
                        durationLabel = durationLabel,
                        progressPercent = progressPercent,
                        progressFraction = progressFraction,
                        ctaButtonColor = coverButtonColor,
                        targetWidthPx = targetWidthPx,
                        targetHeightPx = targetHeightPx,
                    ),
                )
            },
        )
    }
}

/**
 * Shared 1:1 visual layout for the Stats focused cover HUD, reused directly inside Online Detail's
 * Hero flight layer so opening & closing cross-fade every badge, title, button, and progress bar
 * smoothly with zero 1-frame disappearance or pop-back.
 */
@Composable
internal fun StatsFocusedCardHudOverlayContent(
    badgeLabel: String,
    title: String,
    author: String?,
    durationLabel: String,
    progressPercent: Int,
    progressFraction: Float,
    ctaButtonColor: Color,
    interactive: Boolean,
    onDismiss: () -> Unit = {},
    onOpenBook: () -> Unit = {},
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Top-left rank / share badge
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
        val closeModifier = Modifier
            .align(Alignment.TopEnd)
            .size(32.dp)
            .clip(CircleShape)
            .background(Color(0x8A0D0F16))
            .border(0.6.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .let { base ->
                if (interactive) {
                    base.glassPressable(
                        onClick = onDismiss,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = true,
                        contentDescription = "关闭封面预览",
                    )
                } else {
                    base
                }
            }
        Box(
            contentAlignment = Alignment.Center,
            modifier = closeModifier,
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
                    text = title,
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
                if (author != null) {
                    Text(
                        text = author,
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = durationLabel,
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
                        text = "进度 $progressPercent%",
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        style = TabularNumStyle.copy(
                            shadow = Shadow(Color.Black.copy(alpha = 0.72f), Offset(0f, 1f), 6f),
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }

                val ctaModifier = Modifier
                    .clip(CircleShape)
                    .background(ctaButtonColor.copy(alpha = 0.94f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                    .let { base ->
                        if (interactive) {
                            base.glassPressable(
                                onClick = onOpenBook,
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = true,
                            )
                        } else {
                            base
                        }
                    }
                    .padding(horizontal = 13.dp, vertical = 7.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = ctaModifier,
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
                        .fillMaxWidth(progressFraction)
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
    Box(
        modifier = Modifier.fillMaxSize(),
    ) {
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
