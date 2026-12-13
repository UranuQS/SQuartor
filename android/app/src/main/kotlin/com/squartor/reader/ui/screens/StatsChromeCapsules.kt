package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlinx.coroutines.launch

/**
 * Unified Draggable Top Liquid Glass Header matching `在读` & `书架` (`MainSharedTopBar.kt`) 1:1:
 * - Both Left and Right capsules use `.vitroInteractiveCard(..., maxPullDp = 24.dp, useLayoutOffset = true,
 *   pressScaleTarget = 1.06f, showFingerHighlight = true)` for identical 2D jelly drag & spring snap-back!
 * - Left capsule hides seamlessly while morphing open into `VitroGlassMorphingPanel` and fires the exact
 *   `0.92f -> 1f` (`dampingRatio = 0.44f, stiffness = 460f, v0 = 1.1f`) liquid landing recoil on dismiss;
 *   when inside a flipped series drill-down, morphs into a crisp `‹ 系列名 | N卷` back capsule.
 * - Right capsule hosts `按单本/按系列 | 🖼` with standard non-drag-stealing clicks so the whole capsule drags
 *   smoothly in 2D, and fires the exact `0.90f -> 1f` (`0.42f / 460f, v0 = 1.2f`) recoil when the Export
 *   `VitroGlassPopoverMenu` lands back into the capsule!
 */
@Composable
internal fun StatsIos27TopHeader(
    periodLabel: String,
    displaySeconds: Int,
    groupBySeries: Boolean,
    activeSeriesTitle: String?,
    activeSeriesVolumeCount: Int,
    canExport: Boolean,
    activityExpanded: Boolean,
    leftPillPresenting: Boolean,
    leftPillVisibilityProvider: () -> Float,
    exportMenuPresenting: Boolean,
    exportOrbVisibilityProvider: () -> Float,
    topIsLight: Boolean,
    topGlassPalette: AppPalette,
    basePalette: AppPalette,
    style: ReadingStyle,
    backdrop: GlassBackdrop?,
    onLeftAnchorBounds: (Rect) -> Unit,
    onToggleActivitySheet: () -> Unit,
    onExitSeriesDrillDown: () -> Unit,
    onToggleSeries: () -> Unit,
    onExportAnchorBounds: (Rect) -> Unit,
    onClickExport: () -> Unit,
    modifier: Modifier = Modifier,
    isAnnotationsWall: Boolean = false,
    annotationsBadgeText: String = "",
    onToggleWallFace: (() -> Unit)? = null,
    onExportAnnotations: (() -> Unit)? = null,
) {
    val topPillHeight = 44.dp
    val pillShape = CircleShape
    val powerSave = LocalPowerSaveMode.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val leftCapsuleBackdrop = rememberIsolatedVitroBackdrop(backdrop)
    val rightCapsuleBackdrop = rememberIsolatedVitroBackdrop(backdrop)

    val primaryInk by animateColorAsState(
        targetValue = if (topIsLight) Color(0xFF151720) else Color.White,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "statsTopPrimaryInk",
    )
    val subInk by animateColorAsState(
        targetValue = if (topIsLight) Color(0xFF525666) else Color.White.copy(alpha = 0.84f),
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "statsTopSubInk",
    )
    val dividerColor by animateColorAsState(
        targetValue = if (topIsLight) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.24f),
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "statsTopDivider",
    )
    val dotColor by animateColorAsState(
        targetValue = if (topIsLight) basePalette.accentText else basePalette.primarySoft,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "statsTopDotColor",
    )
    val blurLevel = style.glassBlurLevel.coerceIn(0f, 1f)
    val targetGlassTint = if (!topIsLight) {
        Color.Black.copy(alpha = (0.12f + blurLevel * 0.38f).coerceIn(0.12f, 0.50f))
    } else {
        Color(0xFFFAFAFC).copy(alpha = (0.12f + blurLevel * 0.44f).coerceIn(0.12f, 0.56f))
    }
    val glassTintOverride by animateColorAsState(
        targetValue = targetGlassTint,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "statsTopGlassTint",
    )
    val opticalRimBrush = remember(topIsLight) {
        if (topIsLight) {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.72f),
                0.38f to Color.Black.copy(alpha = 0.045f),
                1f to Color.Black.copy(alpha = 0.075f),
            )
        } else {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.28f),
                0.38f to Color.White.copy(alpha = 0.09f),
                1f to Color.White.copy(alpha = 0.16f),
            )
        }
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (activityExpanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "statsTopChevronRot",
    )

    // Left capsule landing recoil bounce matching SharedTopLeftTitlePill in MainSharedTopBar.kt 1:1
    val leftLandBounceScale = remember { Animatable(1f) }
    val leftPopoverHidden by remember(leftPillPresenting) {
        derivedStateOf {
            leftPillVisibilityProvider().coerceIn(0f, 1f) < 0.15f
        }
    }
    var leftRecoilArmed by remember { mutableStateOf(false) }
    LaunchedEffect(leftPopoverHidden, powerSave) {
        if (powerSave) {
            leftRecoilArmed = false
            leftLandBounceScale.snapTo(1f)
        } else if (!leftPopoverHidden) {
            if (leftRecoilArmed && leftLandBounceScale.value != 1f) {
                leftLandBounceScale.snapTo(1f)
            }
            leftRecoilArmed = false
        } else {
            leftRecoilArmed = true
        }
    }

    // Right capsule landing recoil bounce matching SharedTopRightActionCapsule in MainSharedTopBar.kt 1:1
    val rightLandBounceScale = remember { Animatable(1f) }
    val rightPopoverHidden by remember(exportMenuPresenting) {
        derivedStateOf {
            exportOrbVisibilityProvider().coerceIn(0f, 1f) < 0.15f
        }
    }
    var rightRecoilArmed by remember { mutableStateOf(false) }
    LaunchedEffect(rightPopoverHidden, powerSave) {
        if (powerSave) {
            rightRecoilArmed = false
            rightLandBounceScale.snapTo(1f)
        } else if (!rightPopoverHidden) {
            if (rightRecoilArmed && rightLandBounceScale.value != 1f) {
                rightLandBounceScale.snapTo(1f)
            }
            rightRecoilArmed = false
        } else {
            rightRecoilArmed = true
        }
    }

    val latestInSeriesDrillDown by rememberUpdatedState(activeSeriesTitle != null)
    val latestIsAnnotationsWall by rememberUpdatedState(isAnnotationsWall)
    val latestOnToggleActivity by rememberUpdatedState(onToggleActivitySheet)
    val latestOnExitSeries by rememberUpdatedState(onExitSeriesDrillDown)
    val latestOnToggleWallFace by rememberUpdatedState(onToggleWallFace)
    val stableLeftClick = remember(scope) {
        {
            if (latestIsAnnotationsWall) {
                latestOnToggleWallFace?.invoke()
                Unit
            } else if (latestInSeriesDrillDown) {
                scope.launch {
                    leftLandBounceScale.snapTo(0.91f)
                    leftLandBounceScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
                        initialVelocity = 1.1f,
                    )
                }
                latestOnExitSeries()
            } else {
                latestOnToggleActivity()
            }
        }
    }

    Row(
        modifier = modifier.height(topPillHeight),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left Draggable Liquid Glass Capsule (`• 统计 | 本周 · 48分钟 ⌄` or `‹ 系列名 | N卷`)
        // Keep `disableVitroBackdrop = leftCapsuleBackdrop == null` CONSTANT (never toggle on presenting -> zero flash!)
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f, fill = false)
                .height(topPillHeight)
                .onPlaced { coords ->
                    if (!leftPillPresenting) {
                        onLeftAnchorBounds(coords.boundsInRoot())
                    }
                }
                .drawBehind {
                    syncVitroBackdropCoordinates(from = backdrop, to = leftCapsuleBackdrop)
                }
                .graphicsLayer {
                    val vis = leftPillVisibilityProvider().coerceIn(0f, 1f)
                    alpha = if (leftPillPresenting && vis <= 0.01f) 0f else vis
                    val b = leftLandBounceScale.value
                    scaleX = b
                    scaleY = b
                }
                .vitroInteractiveCard(
                    shape = pillShape,
                    variant = Ios27GlassVariant.Chrome,
                    palette = topGlassPalette,
                    style = style,
                    backdrop = leftCapsuleBackdrop,
                    disableVitroBackdrop = leftCapsuleBackdrop == null,
                    verticalOnly = false,
                    maxPullDp = 24.dp,
                    useLayoutOffset = true,
                    pressScaleTarget = 1.06f,
                    showFingerHighlight = true,
                    tintOverride = glassTintOverride,
                    onClick = stableLeftClick,
                )
                .border(width = 0.8.dp, brush = opticalRimBrush, shape = pillShape),
        ) {
            CompositionLocalProvider(
                LocalVitroBackdrop provides null,
                LocalKyantBackdrop provides null,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(start = 15.dp, end = 11.dp),
                ) {
                    if (isAnnotationsWall) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Spacer(Modifier.width(7.5.dp))
                        Text(
                            text = "标注",
                            color = primaryInk,
                            fontSize = 19.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(13.dp)
                                .background(dividerColor),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = annotationsBadgeText.ifBlank { "${periodLabel}标注" },
                            color = subInk,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else if (activeSeriesTitle != null) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = "返回系列总览",
                            tint = primaryInk,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = activeSeriesTitle,
                            color = primaryInk,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(7.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(12.dp)
                                .background(dividerColor),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "${activeSeriesVolumeCount}卷",
                            color = subInk,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Spacer(Modifier.width(7.5.dp))
                        Text(
                            text = "统计",
                            color = primaryInk,
                            fontSize = 19.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(13.dp)
                                .background(dividerColor),
                        )
                        Spacer(Modifier.width(8.dp))

                        Text(
                            text = periodLabel,
                            color = primaryInk,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "· ${formatShortDuration(displaySeconds)}",
                            color = subInk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "展开阅读活跃与时间段",
                            tint = subInk.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer { rotationZ = chevronRotation },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.width(8.dp))

        // Right Draggable Fused `44.dp` Liquid Glass Action Capsule: `按单本 / 按系列 | 🖼`
        // The ENTIRE right capsule serves as the morph anchor & hides atomically when Export menu morphs out!
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .height(topPillHeight)
                .onPlaced { coords ->
                    if (!exportMenuPresenting) {
                        onExportAnchorBounds(coords.boundsInRoot())
                    }
                }
                .drawBehind {
                    syncVitroBackdropCoordinates(from = backdrop, to = rightCapsuleBackdrop)
                }
                .graphicsLayer {
                    val vis = exportOrbVisibilityProvider().coerceIn(0f, 1f)
                    alpha = if (exportMenuPresenting && vis <= 0.01f) 0f else vis
                    val b = rightLandBounceScale.value
                    scaleX = b
                    scaleY = b
                }
                .vitroInteractiveCard(
                    shape = pillShape,
                    variant = Ios27GlassVariant.Chrome,
                    palette = topGlassPalette,
                    style = style,
                    backdrop = rightCapsuleBackdrop,
                    disableVitroBackdrop = rightCapsuleBackdrop == null,
                    verticalOnly = false,
                    maxPullDp = 24.dp,
                    useLayoutOffset = true,
                    pressScaleTarget = 1.06f,
                    showFingerHighlight = true,
                    tintOverride = glassTintOverride,
                    onClick = null,
                )
                .border(width = 0.8.dp, brush = opticalRimBrush, shape = pillShape),
        ) {
            CompositionLocalProvider(
                LocalVitroBackdrop provides null,
                LocalKyantBackdrop provides null,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = 5.dp),
                ) {
                    val seriesInteraction = remember { MutableInteractionSource() }
                    val seriesPressed by seriesInteraction.collectIsPressedAsState()
                    val seriesBtnScale by animateFloatAsState(
                        targetValue = if (seriesPressed) 0.90f else 1f,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
                        label = "statsSeriesBtnScale",
                    )
                    val pillFill by animateColorAsState(
                        targetValue = if (!isAnnotationsWall && groupBySeries) basePalette.primary.copy(alpha = 0.88f) else Color.Transparent,
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        label = "statsSeriesPillFill",
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(34.dp)
                            .graphicsLayer {
                                scaleX = seriesBtnScale
                                scaleY = seriesBtnScale
                            }
                            .clip(CircleShape)
                            .background(pillFill)
                            .clickable(
                                interactionSource = seriesInteraction,
                                indication = null,
                                role = Role.Button,
                                onClickLabel = if (isAnnotationsWall) "切回海报墙" else if (groupBySeries) "按系列合并" else "按单本展示",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!powerSave) {
                                        scope.launch {
                                            rightLandBounceScale.snapTo(0.92f)
                                            rightLandBounceScale.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
                                                initialVelocity = 1.1f,
                                            )
                                        }
                                    }
                                    if (isAnnotationsWall) {
                                        onToggleWallFace?.invoke()
                                    } else {
                                        onToggleSeries()
                                    }
                                },
                            )
                            .padding(horizontal = 10.dp),
                    ) {
                        if (isAnnotationsWall) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    tint = primaryInk.copy(alpha = 0.90f),
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "海报墙",
                                    color = primaryInk,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    maxLines = 1,
                                )
                            }
                        } else {
                            AnimatedContent(
                                targetState = groupBySeries,
                                transitionSpec = {
                                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.86f, animationSpec = spring(0.76f, 460f))) togetherWith
                                        (fadeOut(tween(120)) + scaleOut(targetScale = 0.86f))
                                },
                                label = "statsSeriesToggleContent",
                            ) { isSeries ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isSeries) Icons.Rounded.Layers else Icons.AutoMirrored.Rounded.MenuBook,
                                        contentDescription = null,
                                        tint = if (isSeries) Color.White else primaryInk.copy(alpha = 0.90f),
                                        modifier = Modifier.size(14.5.dp),
                                    )
                                    Text(
                                        text = if (isSeries) "按系列" else "按单本",
                                        color = if (isSeries) Color.White else primaryInk,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .width(1.dp)
                            .height(14.dp)
                            .background(dividerColor),
                    )

                    val exportInteraction = remember { MutableInteractionSource() }
                    val exportPressed by exportInteraction.collectIsPressedAsState()
                    val exportBtnScale by animateFloatAsState(
                        targetValue = if (exportPressed) 0.86f else 1f,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
                        label = "statsExportBtnScale",
                    )
                    val exportEnabled = if (isAnnotationsWall) onExportAnnotations != null else canExport
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .graphicsLayer {
                                scaleX = exportBtnScale
                                scaleY = exportBtnScale
                            }
                            .clickable(
                                interactionSource = exportInteraction,
                                indication = null,
                                enabled = exportEnabled,
                                role = Role.Button,
                                onClickLabel = if (isAnnotationsWall) "导出 Markdown 标注" else "导出画框海报",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (isAnnotationsWall) {
                                        onExportAnnotations?.invoke()
                                    } else {
                                        onClickExport()
                                    }
                                },
                            ),
                    ) {
                        Icon(
                            imageVector = if (isAnnotationsWall) Icons.Rounded.SaveAlt else Icons.Rounded.Image,
                            contentDescription = null,
                            tint = if (exportEnabled) primaryInk.copy(alpha = 0.90f) else primaryInk.copy(alpha = 0.34f),
                            modifier = Modifier.size(17.5.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Real Draggable & Scrubbable Kyant0 + Vitro Liquid Glass Mini-Dock (`周 | 月 | 年 | 全部`)
 * floating right above the main Navigation Dock:
 * - Outer pill uses real Vitro `glassEffect` + iOS 27 Beta 1 adaptive tint + specular optical rim +
 *   live `vitroFingerSpotlight` glow + tactile press swell/buoyancy/overdrag stretch.
 * - Inner indicator is a real interactive Kyant0 `drawBackdrop` refractive liquid glass droplet
 *   (`vibrancy + lens(depthEffect + chromaticAberration) + Highlight.Default`) that lifts up on
 *   touch, tap, or horizontal drag, follows your finger 1:1 across `周 · 月 · 年 · 全部` with
 *   rubber-band overdrag, elastic velocity stretch, and crisp haptic ticks!
 */
/**
 * Computes the reveal opacity of the Stats Mini-Dock (`周 | 月 | 年 | 全部`) during vertical emergence
 * from / retraction toward the Main Navigation Dock.
 * Fades cleanly to `0f` well before the pill slides behind the translucent Main Dock glass
 * (`revealProgress <= 0.46f` when hosted behind Main Dock), working alongside the vertical
 * `clipRect` at Main Dock's top rim so `周 月 年 全` never ghosts through the Main Dock glass.
 */
internal fun computeStatsMiniDockRevealAlpha(
    revealProgress: Float,
    isBehindMainDockSlot: Boolean,
): Float = if (isBehindMainDockSlot) {
    ((revealProgress - 0.54f) / 0.38f).coerceIn(0f, 1f)
} else {
    ((revealProgress - 0.35f) / 0.55f).coerceIn(0f, 1f)
}
