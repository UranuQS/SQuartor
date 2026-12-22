package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import com.squartor.reader.ui.glass.vitroInteractiveCard
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.GlassSceneBackdrop

/**
 * 最近阅读顶栏的原位液态形变胶囊：
 * 普通态与选择态共用同一颗玻璃外壳，只对内部内容和宽度执行统一的淡入淡出 + 弹性缩放 + 弹簧尺寸过渡。
 */
@Composable
internal fun RecentMorphingGlassCapsule(
    selectionMode: Boolean,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    height: Dp,
    wholePillVisibility: () -> Float = { 1f },
    wholePillHidden: Boolean = false,
    onWholePillPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onNormalClick: (() -> Unit)? = null,
    normalContent: @Composable () -> Unit,
    selectionContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val landBounceScale = remember { Animatable(1f) }
    val popoverOrbHidden by remember(wholePillHidden, wholePillVisibility) {
        derivedStateOf { wholePillVisibility() < 0.15f }
    }
    var popoverOrbArmed by remember { mutableStateOf(false) }
    LaunchedEffect(popoverOrbHidden) {
        if (!popoverOrbHidden) {
            if (popoverOrbArmed && landBounceScale.value != 1f) {
                landBounceScale.snapTo(1f)
            }
            popoverOrbArmed = false
        } else {
            popoverOrbArmed = true
        }
    }

    val currentVisibility = wholePillVisibility().coerceIn(0f, 1f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(height)
            .onPlaced { coords -> onWholePillPlaced?.invoke(coords) }
            .graphicsLayer {
                val visibility = wholePillVisibility().coerceIn(0f, 1f)
                alpha = if (wholePillHidden && visibility <= 0.01f) 0f else visibility
                scaleX = landBounceScale.value
                scaleY = landBounceScale.value
            }
            .vitroInteractiveCard(
                shape = CircleShape,
                variant = Ios27GlassVariant.Chrome,
                palette = palette,
                backdrop = backdrop,
                disableVitroBackdrop = backdrop == null ||
                    (wholePillHidden && currentVisibility <= 0.01f),
                verticalOnly = false,
                maxPullDp = 16.dp,
                useLayoutOffset = true,
                pressScaleTarget = null,
                showFingerHighlight = true,
                onClick = if (selectionMode) null else onNormalClick,
            ),
    ) {
        AnimatedContent(
            targetState = selectionMode,
            transitionSpec = {
                // When switching into selection mode while hidden beneath the shrinking clear
                // popover, snap immediately so the capsule reveals selection icons on Frame 0!
                if (popoverOrbHidden || wholePillHidden) {
                    EnterTransition.None togetherWith ExitTransition.None using SizeTransform(clip = false) { _, _ ->
                        snap()
                    }
                } else {
                    (fadeIn(tween(durationMillis = 170, easing = FastOutSlowInEasing)) +
                        scaleIn(
                            initialScale = 0.78f,
                            animationSpec = spring(dampingRatio = 0.74f, stiffness = 540f),
                        )) togetherWith
                        (fadeOut(tween(durationMillis = 130, easing = FastOutSlowInEasing)) +
                            scaleOut(
                                targetScale = 0.78f,
                                animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
                            )) using
                        SizeTransform(clip = false) { _, _ ->
                            spring(dampingRatio = 0.82f, stiffness = 420f)
                        }
                }
            },
            label = "recentTopCapsuleSelectionMorph",
        ) { selecting ->
            if (selecting) {
                selectionContent()
            } else {
                normalContent()
            }
        }
    }
}

/** 与书架网格 / 列表一致的主题色圆形选择标记。 */
@Composable
private fun RecentSelectionBadge(
    visible: Boolean,
    selected: Boolean,
    palette: AppPalette,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val visibilityProgress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "recentSelectionBadgeVisibility",
    )
    val selectProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "recentSelectionBadgeSelected",
    )
    if (visibilityProgress <= 0.005f) return

    val badgeFill = if (palette.isLight) palette.primary else palette.accentText
    val badgeScale = 0.72f + 0.28f * visibilityProgress
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                alpha = visibilityProgress
                scaleX = badgeScale
                scaleY = badgeScale
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.38f * (1f - selectProgress).coerceIn(0f, 1f)))
                .border(
                    width = 1.4.dp,
                    color = Color.White.copy(alpha = 0.85f * (1f - selectProgress).coerceIn(0f, 1f)),
                    shape = CircleShape,
                ),
        )
        if (selectProgress > 0.005f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = selectProgress.coerceIn(0f, 1f)
                        val scale = 0.65f + 0.35f * selectProgress
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .background(badgeFill)
                    .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape),
            ) {
                Icon(
                    imageVector = SquartorIcons.Check,
                    contentDescription = "已选中",
                    tint = Color.White,
                    modifier = Modifier.size((size.value * 0.6f).dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RecentReadingGridCard(
    model: RecentReadingItemModel,
    palette: AppPalette,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    selectionAccent: Color,
    onClick: (Rect?) -> Unit,
    onLongPress: (Rect?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = !palette.isLight
    val book = model.book
    val coverShape = remember { RoundedCornerShape(10.dp) }
    val rimColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    val selectProgress by animateFloatAsState(
        targetValue = if (isSelectionMode && isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "recentGridSelectProgress",
    )
    val coverRimColor = lerpColor(
        rimColor,
        selectionAccent.copy(alpha = 0.92f),
        selectProgress.coerceIn(0f, 1f),
    )
    val coverBoundsRef = remember(book.id) { arrayOfNulls<Rect>(1) }

    val interaction = remember(book.id) { MutableInteractionSource() }
    val pressScaleAnim = remember(book.id) { Animatable(1f) }
    LaunchedEffect(interaction) {
        var pressCount = 0
        interaction.interactions.collect { ev ->
            val wasPressed = pressCount > 0
            when (ev) {
                is PressInteraction.Press -> pressCount++
                is PressInteraction.Release,
                is PressInteraction.Cancel,
                -> pressCount = (pressCount - 1).coerceAtLeast(0)
            }
            val nowPressed = pressCount > 0
            if (nowPressed != wasPressed) {
                launch {
                    pressScaleAnim.animateTo(
                        targetValue = if (nowPressed) com.squartor.reader.ui.theme.SquartorMotion.SolidRowPressScale else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
                    )
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = { onClick(coverBoundsRef[0]) },
                onLongClick = { onLongPress(coverBoundsRef[0]) },
            ),
    ) {
        val heroSlotAlphaProvider = com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha.current
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        coverBoundsRef[0] = coords.unclippedVisibleBoundsInRoot().takeUnless { it.isEmpty }
                    }
                }
                .graphicsLayer {
                    val s = pressScaleAnim.value
                    scaleX = s
                    scaleY = s
                    alpha = heroSlotAlphaProvider(book.id).coerceIn(0f, 1f)
                }
                .clip(coverShape)
                .border((0.6f + 1.1f * selectProgress).dp, coverRimColor, coverShape),
        ) {
            BookCover(
                book = book,
                palette = palette,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 10.dp,
            )
            RecentSelectionBadge(
                visible = isSelectionMode,
                selected = isSelected,
                palette = palette,
                size = 23.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = book.title.ifBlank { "未命名书籍" }.displayAppZh(),
            color = palette.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 15.sp,
            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RecentReadingListRow(
    model: RecentReadingItemModel,
    showDivider: Boolean,
    dividerColor: Color,
    palette: AppPalette,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    selectionAccent: Color,
    onClick: (Rect?) -> Unit,
    onLongPress: (Rect?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = !palette.isLight
    val book = model.book
    val coverShape = remember { RoundedCornerShape(8.dp) }
    val rimColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    val selectProgress by animateFloatAsState(
        targetValue = if (isSelectionMode && isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "recentListSelectProgress",
    )
    val coverRimColor = lerpColor(
        rimColor,
        selectionAccent.copy(alpha = 0.92f),
        selectProgress.coerceIn(0f, 1f),
    )
    val coverBoundsRef = remember(book.id) { arrayOfNulls<Rect>(1) }
    val rowInteraction = remember(book.id) { MutableInteractionSource() }
    val rowPressScaleAnim = remember(book.id) { Animatable(1f) }
    LaunchedEffect(rowInteraction) {
        var pressCount = 0
        rowInteraction.interactions.collect { ev ->
            val wasPressed = pressCount > 0
            when (ev) {
                is PressInteraction.Press -> pressCount++
                is PressInteraction.Release,
                is PressInteraction.Cancel,
                -> pressCount = (pressCount - 1).coerceAtLeast(0)
            }
            val nowPressed = pressCount > 0
            if (nowPressed != wasPressed) {
                launch {
                    rowPressScaleAnim.animateTo(
                        targetValue = if (nowPressed) com.squartor.reader.ui.theme.SquartorMotion.SolidRowPressScale else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
                    )
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = rowInteraction,
                    indication = null,
                    onClick = { onClick(coverBoundsRef[0]) },
                    onLongClick = { onLongPress(coverBoundsRef[0]) },
                )
                .padding(vertical = 10.dp),
        ) {
            val heroSlotAlphaProvider = com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha.current
            Box(
                modifier = Modifier
                    .size(width = 58.dp, height = 78.dp)
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            coverBoundsRef[0] = coords.unclippedVisibleBoundsInRoot().takeUnless { it.isEmpty }
                        }
                    }
                    .graphicsLayer {
                        val s = rowPressScaleAnim.value
                        scaleX = s
                        scaleY = s
                        alpha = heroSlotAlphaProvider(book.id).coerceIn(0f, 1f)
                    }
                    .clip(coverShape)
                    .border((0.6f + 1.1f * selectProgress).dp, coverRimColor, coverShape),
            ) {
                BookCover(
                    book = book,
                    palette = palette,
                    modifier = Modifier.fillMaxSize(),
                    width = 58.dp,
                    height = 78.dp,
                    cornerRadius = 8.dp,
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Text(
                text = book.title.ifBlank { "未命名书籍" }.displayAppZh(),
                color = palette.text,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            AnimatedVisibility(
                visible = isSelectionMode,
                enter = expandHorizontally(
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.End,
                ) + fadeIn(tween(durationMillis = 180, easing = FastOutSlowInEasing)) +
                    scaleIn(
                        initialScale = 0.78f,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    ),
                exit = shrinkHorizontally(
                    animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.End,
                ) + fadeOut(tween(durationMillis = 140, easing = FastOutSlowInEasing)) +
                    scaleOut(
                        targetScale = 0.78f,
                        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                    ),
                label = "recentListTrailingSelectionVisibility",
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(10.dp))
                    RecentSelectionBadge(
                        visible = true,
                        selected = isSelected,
                        palette = palette,
                        size = 22.dp,
                    )
                }
            }
        }

        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 72.dp)
                    .height(0.5.dp)
                    .background(dividerColor),
            )
        }
    }
}
