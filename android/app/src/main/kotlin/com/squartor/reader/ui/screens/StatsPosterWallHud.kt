package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.theme.SquartorSurfaces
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
 * Exact resting screen-space geometry of a poster tile's pre-measured Title & Duration labels
 * computed with the bit-exact mirror of Pass 2 (`drawLayerVisiblePosterTiles`), anchoring the
 * zero-fade one-shot morph from resting wall tile (`t = 0`) into the focused cover HUD (`t = 1`).
 */
@Immutable
internal data class RestingPosterLabelGeometry(
    val titleLeft: Float,
    val titleTop: Float,
    val titleWidth: Float,
    val titleHeight: Float,
    val titleLayout: TextLayoutResult,
    val textScale: Float,
    val restingAlpha: Float,
    val hasSub: Boolean,
    val subLeft: Float,
    val subTop: Float,
    val subWidth: Float,
    val subHeight: Float,
)

internal fun computeRestingPosterLabelGeometry(
    focus: CameraFocusTile,
    labels: PremeasuredTileLabels?,
    metrics: StatsPosterTileDrawMetrics,
): RestingPosterLabelGeometry? {
    if (focus.tile.isEcho || labels == null) return null
    val groutScreenPx = metrics.strokeOuterPx
    val l0 = focus.startScreenCx - focus.startScreenW * 0.5f + groutScreenPx
    val t0 = focus.startScreenCy - focus.startScreenH * 0.5f + groutScreenPx
    val r0 = focus.startScreenCx + focus.startScreenW * 0.5f - groutScreenPx
    val b0 = focus.startScreenCy + focus.startScreenH * 0.5f - groutScreenPx
    val w0 = (r0 - l0).coerceAtLeast(1f)
    val h0 = (b0 - t0).coerceAtLeast(1f)
    val tileWDp0 = w0 / metrics.density
    val tileHDp0 = h0 / metrics.density
    if (tileWDp0 < 54f || tileHDp0 < 48f) return null
    val zoomLabelFade = ((minOf(tileWDp0 / 56f, tileHDp0 / 48f) - 0.78f) / 0.34f).coerceIn(0f, 1f)
    if (zoomLabelFade <= 0.01f) return null

    val padH = if (labels.padHPx > 0f) labels.padHPx else if (tileWDp0 >= 110f) metrics.padHLargePx else metrics.padHSmallPx
    val padV = if (labels.padVPx > 0f) labels.padVPx else if (tileWDp0 >= 110f) metrics.padVLargePx else metrics.padVSmallPx
    val subLayout = labels.subLayout
    val availW = (w0 - padH * 2f).coerceAtLeast(1f)
    val contentMaxW = maxOf(
        labels.titleLayout.size.width.toFloat(),
        subLayout?.size?.width?.toFloat() ?: 0f,
    ).coerceAtLeast(1f)
    val totalTextH = labels.titleLayout.size.height.toFloat() +
        (subLayout?.let { it.size.height.toFloat() + metrics.subGapPx } ?: 0f)
    val availH = (h0 - padV * 2f).coerceAtLeast(1f)
    val scaleW = (availW / contentMaxW).coerceAtMost(1f)
    val scaleH = if (totalTextH > availH * 0.56f) ((availH * 0.56f) / totalTextH).coerceAtMost(1f) else 1f
    val textScale = minOf(scaleW, scaleH).coerceIn(0.42f, 1f)

    val pivotX = l0 + padH
    val pivotY = b0 - padV
    val subHUnscaled = subLayout?.let { it.size.height + metrics.subGapPx } ?: 0f
    val drawnSub = if (subLayout != null &&
        (pivotY - subHUnscaled - labels.titleLayout.size.height) >= t0 + padV - (h0 * (1f / textScale - 1f))
    ) {
        subLayout
    } else {
        null
    }

    val subW = if (drawnSub != null) drawnSub.size.width * textScale else 0f
    val subH = if (drawnSub != null) drawnSub.size.height * textScale else 0f
    val subLeft = pivotX
    val subTop = pivotY - subH

    val titleW = labels.titleLayout.size.width * textScale
    val titleH = labels.titleLayout.size.height * textScale
    val titleBottom = pivotY - if (drawnSub != null) (drawnSub.size.height + metrics.subGapPx) * textScale else 0f
    val titleLeft = pivotX
    val titleTop = titleBottom - titleH

    return RestingPosterLabelGeometry(
        titleLeft = titleLeft,
        titleTop = titleTop,
        titleWidth = titleW,
        titleHeight = titleH,
        titleLayout = labels.titleLayout,
        textScale = textScale,
        restingAlpha = zoomLabelFade,
        hasSub = drawnSub != null,
        subLeft = subLeft,
        subTop = subTop,
        subWidth = subW,
        subHeight = subH,
    )
}

private fun smoothstep01(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

private fun hasIdenticalLineBreaks(a: TextLayoutResult, b: TextLayoutResult): Boolean {
    if (a.lineCount != b.lineCount || a.lineCount <= 0) return false
    for (i in 0 until a.lineCount) {
        if (a.getLineStart(i) != b.getLineStart(i) || a.getLineEnd(i) != b.getLineEnd(i)) {
            return false
        }
    }
    return true
}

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
    tileLabelsBySourceId: Map<String, PremeasuredTileLabels>,
    drawMetrics: StatsPosterTileDrawMetrics,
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
        val tileLabels = tileLabelsBySourceId[liveFoc.tile.sourceId]
        val restingLabelGeom = remember(liveFoc, tileLabels, drawMetrics) {
            computeRestingPosterLabelGeometry(liveFoc, tileLabels, drawMetrics)
        }
        FocusedTileOnCoverHud(
            focus = liveFoc,
            restingLabelGeom = restingLabelGeom,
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
 * Laid out once at target bounds and synced purely via GPU `graphicsLayer` (zero mid-flight text squish),
 * while Title & Reading Duration perform a true unbroken one-shot morph from their exact resting poster
 * tile coordinates (`t = 0`) straight into their settled focused card slots (`t = 1`).
 */
@Composable
internal fun FocusedTileOnCoverHud(
    focus: CameraFocusTile,
    restingLabelGeom: RestingPosterLabelGeometry?,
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
    // Unified with resting poster tiles & top capsule (`formatShortDuration`) for character-identical 1-shot morph.
    val durationLabel = if (unit.seconds > 0) formatShortDuration(unit.seconds) else "本期未读"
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

    val settledLeftPx = targetLeftPx.roundToInt().toFloat()
    val settledTopPx = targetTopPx.roundToInt().toFloat()
    val cardRootCoordsRef = remember(focus.tile.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val titleCoordsRef = remember(focus.tile.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val durationCoordsRef = remember(focus.tile.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val titleLocalRectRef = remember(focus.tile.id) { arrayOfNulls<Rect>(1) }
    val durationLocalRectRef = remember(focus.tile.id) { arrayOfNulls<Rect>(1) }
    val targetTitleLayoutRef = remember(focus.tile.id) { arrayOfNulls<TextLayoutResult>(1) }
    var layoutGeomRevision by remember(focus.tile.id) { mutableIntStateOf(0) }

    fun syncPlacedRects() {
        val root = cardRootCoordsRef[0]?.takeIf { it.isAttached } ?: return
        var changed = false
        titleCoordsRef[0]?.takeIf { it.isAttached }?.let { coords ->
            val rect = root.localBoundingBoxOf(coords, clipBounds = false)
            if (titleLocalRectRef[0] != rect) {
                titleLocalRectRef[0] = rect
                changed = true
            }
        }
        durationCoordsRef[0]?.takeIf { it.isAttached }?.let { coords ->
            val rect = root.localBoundingBoxOf(coords, clipBounds = false)
            if (durationLocalRectRef[0] != rect) {
                durationLocalRectRef[0] = rect
                changed = true
            }
        }
        if (changed) {
            layoutGeomRevision += 1
        }
    }

    val morphTitle = restingLabelGeom != null
    val morphDuration = restingLabelGeom != null && restingLabelGeom.hasSub
    val innerMaxWidthDp = with(density) { (targetWidthPx - 32.dp.toPx()).coerceAtLeast(16f).toDp() }
    val subStartLuminanceAlpha = if (unit.seconds > 0) 0.94f else 0.71f

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Secondary Focused Card HUD (rank pill, close orb, Author eyebrow above Title,
        //    `· 进度 X%`, `▶ 继续阅读`, and bottom progress bar). Title & Duration stay in layout
        //    so all neighbors anchor accurately, while visually hidden when owned by the 1-shot layer.
        Box(
            modifier = Modifier
                .offset { IntOffset(settledLeftPx.toInt(), settledTopPx.toInt()) }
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
                        translationX = (liveRect.left + liveRect.width * 0.5f) - (settledLeftPx + targetWidthPx * 0.5f)
                        translationY = (liveRect.top + liveRect.height * 0.5f) - (settledTopPx + targetHeightPx * 0.5f)
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onPlaced {
                        cardRootCoordsRef[0] = it
                        syncPlacedRects()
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
                    hideMorphingTitle = morphTitle,
                    hideMorphingDuration = morphDuration,
                    onTitlePlaced = { coords ->
                        titleCoordsRef[0] = coords
                        syncPlacedRects()
                    },
                    onTitleTextLayout = { result ->
                        if (targetTitleLayoutRef[0] != result) {
                            targetTitleLayoutRef[0] = result
                            layoutGeomRevision += 1
                        }
                    },
                    onDurationPlaced = { coords ->
                        durationCoordsRef[0] = coords
                        syncPlacedRects()
                    },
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

        // 2. One-Shot Continuous Hero Title Overlay (0 fade-out / 0 re-fade when line breaks match;
        //    trajectory-locked bottom-left Magic Move cross-dissolve when narrow wrap reflows lines).
        if (restingLabelGeom != null) {
            // Outgoing resting TextLayoutResult — ONLY renders mid-flight when line wrapping differs.
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (layoutGeomRevision < 0) return@Canvas
                val endLocal = titleLocalRectRef[0] ?: return@Canvas
                val targetLayout = targetTitleLayoutRef[0] ?: return@Canvas
                if (hasIdenticalLineBreaks(restingLabelGeom.titleLayout, targetLayout)) return@Canvas
                val restingLines = restingLabelGeom.titleLayout.lineCount.coerceAtLeast(1)
                val targetLines = targetLayout.lineCount.coerceAtLeast(1)
                val t = focusProgressProvider().coerceIn(0f, 1f)
                val slotA = slotAlphaProvider().coerceIn(0f, 1f)
                val outAlpha = (1f - smoothstep01((t - 0.14f) / 0.36f)) * restingLabelGeom.restingAlpha * slotA
                if (outAlpha <= 0.004f) return@Canvas

                val startX = restingLabelGeom.titleLeft
                val startBottomY = restingLabelGeom.titleTop + restingLabelGeom.titleHeight
                val endX = targetLeftPx + endLocal.left
                val endBottomY = targetTopPx + endLocal.bottom
                val startLineH = (restingLabelGeom.titleHeight / restingLines).coerceAtLeast(1f)
                val endLineH = (endLocal.height / targetLines).coerceAtLeast(1f)
                val outEndScale = restingLabelGeom.textScale * (endLineH / startLineH).coerceIn(0.6f, 2.5f)
                val curOutScale = restingLabelGeom.textScale + (outEndScale - restingLabelGeom.textScale) * t
                val curX = startX + (endX - startX) * t
                val curBottomY = startBottomY + (endBottomY - startBottomY) * t

                withTransform({
                    translate(left = curX, top = curBottomY)
                    scale(scaleX = curOutScale, scaleY = curOutScale, pivot = Offset.Zero)
                }) {
                    drawText(
                        restingLabelGeom.titleLayout,
                        topLeft = Offset(0f, -restingLabelGeom.titleLayout.size.height.toFloat()),
                        alpha = outAlpha,
                    )
                }
            }

            // Incoming / continuous Hero Title Text
            Text(
                text = displayTitle,
                color = Color.White,
                fontSize = 19.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                    shadow = Shadow(Color.Black.copy(alpha = 0.80f), Offset(0f, 1.5f), 8f),
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                modifier = Modifier
                    .widthIn(max = innerMaxWidthDp)
                    .graphicsLayer {
                        if (layoutGeomRevision < 0) return@graphicsLayer
                        val endLocal = titleLocalRectRef[0]
                        val targetLayout = targetTitleLayoutRef[0]
                        if (endLocal == null || targetLayout == null) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val t = focusProgressProvider().coerceIn(0f, 1f)
                        val slotA = slotAlphaProvider().coerceIn(0f, 1f)
                        val endX = targetLeftPx + endLocal.left
                        val endY = targetTopPx + endLocal.top
                        val endW = endLocal.width.coerceAtLeast(1f)
                        val endH = endLocal.height.coerceAtLeast(1f)
                        val identicalBreaks = hasIdenticalLineBreaks(restingLabelGeom.titleLayout, targetLayout)

                        if (identicalBreaks) {
                            // Width-matched left-center pivot matches exact glyph cap-height & baseline on Frame 0!
                            val startScale = (restingLabelGeom.titleWidth / endW).coerceIn(0.25f, 2.0f)
                            val curScale = startScale + (1f - startScale) * t
                            val startCenterY = restingLabelGeom.titleTop + restingLabelGeom.titleHeight * 0.5f
                            val endCenterY = endY + endH * 0.5f
                            val curCenterY = startCenterY + (endCenterY - startCenterY) * t
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            translationX = restingLabelGeom.titleLeft + (endX - restingLabelGeom.titleLeft) * t
                            translationY = curCenterY - endH * 0.5f
                            scaleX = curScale
                            scaleY = curScale
                            val baseAlpha = (restingLabelGeom.restingAlpha * (0.96f + 0.04f * t)).coerceIn(0f, 1f)
                            alpha = (baseAlpha + (1f - baseAlpha) * t).coerceIn(0f, 1f) * slotA
                        } else {
                            val restingLines = restingLabelGeom.titleLayout.lineCount.coerceAtLeast(1)
                            val targetLines = targetLayout.lineCount.coerceAtLeast(1)
                            val startLineH = (restingLabelGeom.titleHeight / restingLines).coerceAtLeast(1f)
                            val endLineH = (endH / targetLines).coerceAtLeast(1f)
                            val startScale = (startLineH / endLineH).coerceIn(0.35f, 1.6f)
                            val curScale = startScale + (1f - startScale) * t
                            val startBottomY = restingLabelGeom.titleTop + restingLabelGeom.titleHeight
                            val endBottomY = endY + endH
                            val curBottomY = startBottomY + (endBottomY - startBottomY) * t
                            transformOrigin = TransformOrigin(0f, 1f)
                            translationX = restingLabelGeom.titleLeft + (endX - restingLabelGeom.titleLeft) * t
                            translationY = curBottomY - endH
                            scaleX = curScale
                            scaleY = curScale
                            alpha = smoothstep01((t - 0.08f) / 0.34f) * slotA
                        }
                    },
            )
        }

        // 3. One-Shot Continuous Hero Reading Duration Overlay (always 1 line -> 1 line, character-identical).
        if (restingLabelGeom != null && restingLabelGeom.hasSub) {
            Text(
                text = durationLabel,
                color = Color.White.copy(alpha = 0.96f),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                style = TabularNumStyle.copy(
                    shadow = Shadow(Color.Black.copy(alpha = 0.72f), Offset(0f, 1f), 6f),
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                modifier = Modifier.graphicsLayer {
                    if (layoutGeomRevision < 0) return@graphicsLayer
                    val endLocal = durationLocalRectRef[0]
                    if (endLocal == null) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val t = focusProgressProvider().coerceIn(0f, 1f)
                    val slotA = slotAlphaProvider().coerceIn(0f, 1f)
                    val endX = targetLeftPx + endLocal.left
                    val endY = targetTopPx + endLocal.top
                    val endW = endLocal.width.coerceAtLeast(1f)
                    val endH = endLocal.height.coerceAtLeast(1f)
                    val startScale = (restingLabelGeom.subWidth / endW).coerceIn(0.25f, 2.0f)
                    val curScale = startScale + (1f - startScale) * t
                    val startCenterY = restingLabelGeom.subTop + restingLabelGeom.subHeight * 0.5f
                    val endCenterY = endY + endH * 0.5f
                    val curCenterY = startCenterY + (endCenterY - startCenterY) * t
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    translationX = restingLabelGeom.subLeft + (endX - restingLabelGeom.subLeft) * t
                    translationY = curCenterY - endH * 0.5f
                    scaleX = curScale
                    scaleY = curScale
                    val lumAlpha = subStartLuminanceAlpha + (1f - subStartLuminanceAlpha) * t
                    val visAlpha = restingLabelGeom.restingAlpha + (1f - restingLabelGeom.restingAlpha) * t
                    alpha = (lumAlpha * visAlpha).coerceIn(0f, 1f) * slotA
                },
            )
        }
    }
}

/**
 * Shared 1:1 visual layout for the Stats focused cover HUD, reused directly inside Online Detail's
 * Hero flight layer so opening & closing cross-fade every badge, author eyebrow, title, button,
 * and progress bar smoothly with zero 1-frame disappearance or pop-back.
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
    hideMorphingTitle: Boolean = false,
    hideMorphingDuration: Boolean = false,
    onTitlePlaced: ((LayoutCoordinates) -> Unit)? = null,
    onTitleTextLayout: ((TextLayoutResult) -> Unit)? = null,
    onDurationPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onDismiss: () -> Unit = {},
    onOpenBook: () -> Unit = {},
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Top-left rank / share badge (100% opaque borderless L1 solid pill + soft lift shadow)
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .drawBehind {
                    PrebakedOuterShadow.draw(
                        scope = this,
                        left = 0f,
                        top = 0f,
                        width = size.width,
                        height = size.height,
                        spreadPx = 4.dp.toPx(),
                        tint = Color(0xFF0A0D18),
                        alpha = 0.24f,
                        cornerRadiusPx = size.minDimension * 0.5f,
                    )
                }
                .clip(CircleShape)
                .background(SquartorSurfaces.InsetOrbDark)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(
                text = badgeLabel,
                color = Color.White.copy(alpha = 0.96f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
        }

        // Top-right crisp close orb (100% opaque borderless L1 solid orb + soft lift shadow)
        val closeModifier = Modifier
            .align(Alignment.TopEnd)
            .size(32.dp)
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
            .drawBehind {
                PrebakedOuterShadow.draw(
                    scope = this,
                    left = 0f,
                    top = 0f,
                    width = size.width,
                    height = size.height,
                    spreadPx = 4.dp.toPx(),
                    tint = Color(0xFF0A0D18),
                    alpha = 0.24f,
                    cornerRadiusPx = size.minDimension * 0.5f,
                )
            }
            .clip(CircleShape)
            .background(SquartorSurfaces.InsetOrbDark)
        Box(
            contentAlignment = Alignment.Center,
            modifier = closeModifier,
        ) {
            Icon(
                imageVector = SquartorIcons.Close,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.96f),
                modifier = Modifier.size(16.dp),
            )
        }

        // Bottom on-cover editorial stack: Author eyebrow ON TOP -> Bold Title -> Duration + Progress + CTA -> Progress bar.
        // Keeping Title directly above Duration preserves their 1:1 vertical relationship for the unbroken 1-shot morph!
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (author != null) {
                    Text(
                        text = author,
                        color = Color.White.copy(alpha = 0.80f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                            shadow = Shadow(Color.Black.copy(alpha = 0.72f), Offset(0f, 1f), 6f),
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 19.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { onTitleTextLayout?.invoke(it) },
                    style = TextStyle(
                        fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                        shadow = Shadow(Color.Black.copy(alpha = 0.80f), Offset(0f, 1.5f), 8f),
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    modifier = Modifier
                        .then(if (onTitlePlaced != null) Modifier.onPlaced(onTitlePlaced) else Modifier)
                        .then(
                            if (hideMorphingTitle) {
                                Modifier
                                    .clearAndSetSemantics {}
                                    .graphicsLayer { alpha = 0f }
                            } else {
                                Modifier
                            },
                        ),
                )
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
                        maxLines = 1,
                        style = TabularNumStyle.copy(
                            shadow = Shadow(Color.Black.copy(alpha = 0.72f), Offset(0f, 1f), 6f),
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        modifier = Modifier
                            .then(if (onDurationPlaced != null) Modifier.onPlaced(onDurationPlaced) else Modifier)
                            .then(
                                if (hideMorphingDuration) {
                                    Modifier
                                        .clearAndSetSemantics {}
                                        .graphicsLayer { alpha = 0f }
                                } else {
                                    Modifier
                                },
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
                    .drawBehind {
                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            spreadPx = 4.5.dp.toPx(),
                            tint = Color(0xFF0A0D18),
                            alpha = 0.26f,
                            cornerRadiusPx = size.minDimension * 0.5f,
                        )
                    }
                    .clip(CircleShape)
                    .background(ctaButtonColor)
                    .padding(horizontal = 13.dp, vertical = 7.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = ctaModifier,
                ) {
                    Icon(
                        imageVector = SquartorIcons.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "继续阅读",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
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
                val emptyCtaFill = com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(palette, isDark)
                Box(
                    modifier = Modifier
                        .glassPressable(
                            onClick = onSwitchToAll,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            haptic = HapticFeedbackType.TextHandleMove,
                            isDarkSurface = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(emptyCtaFill) == Color.White,
                        )
                        .clip(CircleShape)
                        .background(emptyCtaFill)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "查看全部海报墙",
                        color = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(emptyCtaFill),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else if (fallbackResumeBook != null) {
                var btnBounds by remember { mutableStateOf<Rect?>(null) }
                val resumeCtaFill = com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(palette, isDark)
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { if (it.isAttached) btnBounds = it.unclippedBoundsInRoot() }
                        .glassPressable(
                            onClick = { onOpenBookWithBounds(fallbackResumeBook, btnBounds) },
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            haptic = HapticFeedbackType.TextHandleMove,
                            isDarkSurface = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(resumeCtaFill) == Color.White,
                        )
                        .clip(CircleShape)
                        .background(resumeCtaFill)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "继续阅读《${cleanBookTitle(fallbackResumeBook.title).displayAppZh()}》",
                        color = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(resumeCtaFill),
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
