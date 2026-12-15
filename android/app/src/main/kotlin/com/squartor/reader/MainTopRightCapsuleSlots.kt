package com.squartor.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.LightColorWashPalette
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.washLegibleTextShadow
import com.squartor.reader.ui.screens.HomeSearchFlipHost
import com.squartor.reader.ui.screens.ShelfActionPillItem
import com.squartor.reader.ui.screens.ShelfUnifiedActionPillButton
import com.squartor.reader.ui.screens.StatsAdaptiveChromeHost
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun SharedTopRightStatsSlot(
    host: SharedTopChromeHost,
    springDriver: TopChromeSpringDriver,
    powerSave: Boolean,
    activeChromeTabState: State<Int>,
    visibleState: State<Boolean>,
    isTabPagerTransitioningState: State<Boolean>,
    transitionFromTabState: State<Int>,
    transitionToTabState: State<Int>,
    transitionProgressState: State<Float>?,
    rightDensity: Density,
    tab2AnnotItems: List<ShelfActionPillItem>,
    tab2RightWidthDp: Dp,
    tab2AnnotationsRightWidthDp: Dp,
    isStatsAnnotationsWall: Boolean,
    statsAdaptiveChrome: StatsAdaptiveChromeHost?,
    rightTargetWidthPxState: State<Float>,
    isLight: Boolean,
    palette: AppPalette,
    haptics: HapticFeedback,
    capsuleScope: CoroutineScope,
    rightLandBounceScale: Animatable<Float, AnimationVector1D>,
    tab2PrimaryInk: Color,
    tab2DividerColor: Color,
    statsToggleTextStyle: TextStyle,
    resolveRightTabWeight: (Int) -> Float,
) {
    // 3. 「统计」页合并胶囊内容：海报墙 [按单本/按系列 | 🖼] ↔ 标注墙 1:1 书架同款 3 图标胶囊 [🔍 ≡ 📖]，原点布局 + 按激活态挂载 clickable
    val statsRightActiveState = remember(
        springDriver,
        powerSave,
        activeChromeTabState,
        isTabPagerTransitioningState,
        transitionFromTabState,
        transitionToTabState,
        transitionProgressState,
    ) {
        derivedStateOf { resolveRightTabWeight(2) > 0.04f }
    }
    val statsRightClickableState = remember(activeChromeTabState, statsRightActiveState) {
        derivedStateOf { activeChromeTabState.value == 2 && statsRightActiveState.value }
    }
    val statsSlidePx = with(rightDensity) { 14.dp.toPx() }
    val annotHorizPadDp = if (tab2AnnotItems.size <= 1) 2.dp else 4.dp
    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier
            .requiredWidth(maxOf(tab2RightWidthDp, tab2AnnotationsRightWidthDp))
            .fillMaxHeight()
            .graphicsLayer {
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                val w2 = resolveRightTabWeight(2)
                val rawP = ((w2 - 0.18f) / 0.82f).coerceIn(0f, 1f)
                alpha = rawP * rawP * (3f - 2f * rawP)
            }
            .drawWithContent {
                if (!statsRightActiveState.value) return@drawWithContent
                val w2 = resolveRightTabWeight(2)
                val rawP = ((w2 - 0.18f) / 0.82f).coerceIn(0f, 1f)
                val smoothP = rawP * rawP * (3f - 2f * rawP)
                if (smoothP <= 0.005f) return@drawWithContent
                val s = 0.78f + 0.22f * smoothP
                val tx = (1f - smoothP) * statsSlidePx
                if (abs(tx) > 0.25f || abs(s - 1f) > 0.002f) {
                    withTransform({
                        translate(left = tx)
                        scale(scaleX = s, scaleY = s)
                    }) {
                        this@drawWithContent.drawContent()
                    }
                } else {
                    this@drawWithContent.drawContent()
                }
            },
    ) {
        // Zero-mount dual-slot GPU crossfade synchronized to the 3D Card Flip midpoint
        // (eliminates 19ms AnimatedContent mount/unmount & accessibility structure churn on `⇄`!)
        Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.fillMaxHeight()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                modifier = Modifier
                    .requiredWidth(tab2AnnotationsRightWidthDp)
                    .fillMaxHeight()
                    .then(if (!isStatsAnnotationsWall) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        val t = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                            ?: if (isStatsAnnotationsWall) 1f else 0f
                        alpha = if (com.squartor.reader.ui.glass.isDualFaceBackChromeActive(t)) 1f else 0f
                    }
                    .padding(horizontal = annotHorizPadDp),
            ) {
                tab2AnnotItems.forEach { item ->
                    key(item.key) {
                        val itemClick = remember(item, host, activeChromeTabState, visibleState, springDriver, isStatsAnnotationsWall) {
                            {
                                if (visibleState.value &&
                                    activeChromeTabState.value == 2 &&
                                    isStatsAnnotationsWall &&
                                    resolveRightTabWeight(2) > 0.6f
                                ) {
                                    item.onClick()
                                }
                            }
                        }
                        Box(
                            modifier = Modifier.onPlaced { coords ->
                                val targetW = rightTargetWidthPxState.value
                                if (!isTabPagerTransitioningState.value &&
                                    abs(springDriver.rightWidthPx.value - targetW) <= 1.5f &&
                                    isStatsAnnotationsWall
                                ) {
                                    item.onPlaced?.invoke(coords)
                                }
                            },
                        ) {
                            ShelfUnifiedActionPillButton(
                                icon = item.icon,
                                contentDescription = item.contentDescription,
                                tint = item.tint,
                                isLight = isLight,
                                hidden = item.hidden,
                                orbVisibility = item.orbVisibility,
                                animateIconChange = item.animateIconChange,
                                clickableEnabled = statsRightClickableState.value && isStatsAnnotationsWall,
                                onClick = itemClick,
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier
                    .padding(horizontal = 5.dp)
                    .then(if (isStatsAnnotationsWall) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        val t = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                            ?: if (isStatsAnnotationsWall) 1f else 0f
                        alpha = if (!com.squartor.reader.ui.glass.isDualFaceBackChromeActive(t)) 1f else 0f
                        scaleX = 1f
                        scaleY = 1f
                    },
            ) {
                val seriesInteraction = remember { MutableInteractionSource() }
                val seriesPressed by seriesInteraction.collectIsPressedAsState()
                val seriesBtnScale by animateFloatAsState(
                    targetValue = if (seriesPressed) 0.90f else 1f,
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
                    label = "sharedStatsSeriesBtnScale",
                )
                val pillFill by animateColorAsState(
                    targetValue = if (host.tab2GroupBySeries) palette.primary.copy(alpha = 0.88f) else Color.Transparent,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    label = "sharedStatsSeriesPillFill",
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
                        .then(
                            if (statsRightClickableState.value && !isStatsAnnotationsWall) {
                                Modifier.clickable(
                                    interactionSource = seriesInteraction,
                                    indication = null,
                                    role = Role.Button,
                                    onClickLabel = if (host.tab2GroupBySeries) "按系列合并" else "按单本展示",
                                    onClick = {
                                        if (visibleState.value && activeChromeTabState.value == 2 && resolveRightTabWeight(2) > 0.6f) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (!powerSave) {
                                                capsuleScope.launch {
                                                    rightLandBounceScale.snapTo(0.92f)
                                                    rightLandBounceScale.animateTo(
                                                        targetValue = 1f,
                                                        animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
                                                        initialVelocity = 1.1f,
                                                    )
                                                }
                                            }
                                            host.tab2OnToggleSeries?.invoke()
                                        }
                                    },
                                )
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 10.dp),
                ) {
                    AnimatedContent(
                        targetState = host.tab2GroupBySeries,
                        transitionSpec = {
                            (fadeIn(tween(180)) + scaleIn(initialScale = 0.86f, animationSpec = spring(0.76f, 460f))) togetherWith
                                (fadeOut(tween(120)) + scaleOut(targetScale = 0.86f))
                        },
                        label = "sharedStatsSeriesToggleContent",
                    ) { isSeries ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (isSeries) Icons.Rounded.Layers else Icons.AutoMirrored.Rounded.MenuBook,
                                contentDescription = null,
                                tint = if (isSeries) Color.White else tab2PrimaryInk.copy(alpha = 0.90f),
                                modifier = Modifier.size(14.5.dp),
                            )
                            Text(
                                text = if (isSeries) "按系列" else "按单本",
                                color = if (isSeries) Color.White else tab2PrimaryInk,
                                style = statsToggleTextStyle,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .width(1.dp)
                        .height(14.dp)
                        .background(tab2DividerColor),
                )

                val exportInteraction = remember { MutableInteractionSource() }
                val exportPressed by exportInteraction.collectIsPressedAsState()
                val exportBtnScale by animateFloatAsState(
                    targetValue = if (exportPressed) 0.86f else 1f,
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
                    label = "sharedStatsExportBtnScale",
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .graphicsLayer {
                            scaleX = exportBtnScale
                            scaleY = exportBtnScale
                        }
                        .then(
                            if (statsRightClickableState.value && !isStatsAnnotationsWall) {
                                Modifier.clickable(
                                    interactionSource = exportInteraction,
                                    indication = null,
                                    enabled = host.tab2CanExport,
                                    role = Role.Button,
                                    onClickLabel = "导出画框海报",
                                    onClick = {
                                        if (visibleState.value && activeChromeTabState.value == 2 && resolveRightTabWeight(2) > 0.6f) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            host.tab2OnClickExport?.invoke()
                                        }
                                    },
                                )
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = null,
                        tint = if (host.tab2CanExport) tab2PrimaryInk.copy(alpha = 0.90f) else tab2PrimaryInk.copy(alpha = 0.34f),
                        modifier = Modifier.size(17.5.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SharedTopRightWebDavPopover(
    host: SharedTopChromeHost,
    homeSearchFlipHost: HomeSearchFlipHost?,
    haptics: HapticFeedback,
    showWebDavMenu: Boolean,
    webDavMenuPresenting: Boolean,
    onDismissWebDavMenu: () -> Unit,
    onPresentingChanged: (Boolean) -> Unit,
    webDavAnchorBoundsState: State<Rect?>,
    webDavPopoverBackdrop: GlassBackdrop?,
    chromeBackdrop: GlassBackdrop?,
    useTab0WashInk: Boolean,
    tab0Wash: LightColorWashPalette,
    palette: AppPalette,
    isLight: Boolean,
    readingStyle: ReadingStyle,
    orbIconMode: SharedThemeOrbMode,
    webDavMenuOrbVisState: MutableFloatState,
) {
    val webDavMenuItems = remember(homeSearchFlipHost, haptics) {
        listOf(
            VitroGlassPopoverItem(
                label = "上传到 WebDAV",
                icon = Icons.Rounded.CloudUpload,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    homeSearchFlipHost?.onSyncUpload?.invoke()
                },
            ),
            VitroGlassPopoverItem(
                label = "从 WebDAV 下载",
                icon = Icons.Rounded.CloudDownload,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    homeSearchFlipHost?.onSyncDownload?.invoke()
                },
            ),
        )
    }
    if (showWebDavMenu || webDavMenuPresenting) {
        val anchorShowUpdates = homeSearchFlipHost?.anyOnlineExtensionEnabled == true
        val anchorNormalInk = if (useTab0WashInk) tab0Wash.inkPrimary else palette.text
        val anchorAccentInk = if (isLight) {
            if (useTab0WashInk) com.squartor.reader.ui.glass.ios27TopBarIndicatorDotColor(palette) else palette.primary
        } else {
            lerpColor(palette.primarySoft, Color.White, 0.10f)
        }
        val anchorUpdatesTint = if ((homeSearchFlipHost?.comicUpdatesCountState?.intValue ?: 0) > 0) anchorAccentInk else anchorNormalInk
        val anchorWebDavTint = if (homeSearchFlipHost?.isSyncingState?.value == true || showWebDavMenu) anchorAccentInk else anchorNormalInk
        val webDavMenuPalette = remember(palette, useTab0WashInk, tab0Wash) {
            if (!useTab0WashInk) {
                palette
            } else {
                palette.copy(
                    primary = Color.White,
                    text = tab0Wash.inkPrimary.copy(alpha = 0.84f),
                    muted = tab0Wash.inkSecondary.copy(alpha = 0.78f),
                )
            }
        }
        val webDavMenuTint = remember(useTab0WashInk, tab0Wash, readingStyle.glassBlurLevel, isLight, readingStyle) {
            if (useTab0WashInk) {
                tab0Wash.glassTintForBlur(readingStyle.glassBlurLevel, readingStyle.activeWaterfallFilter(isLight))
            } else {
                Color.Unspecified
            }
        }
        val webDavAnchorTint = remember(webDavMenuTint, readingStyle.glassBlurLevel) {
            if (webDavMenuTint != Color.Unspecified) {
                com.squartor.reader.ui.glass.composeLightWashAnchorTint(readingStyle.glassBlurLevel, webDavMenuTint)
            } else {
                Color.Unspecified
            }
        }
        val webDavMenuTextShadow = remember(useTab0WashInk, tab0Wash) {
            if (useTab0WashInk) washLegibleTextShadow(tab0Wash, subtle = true) else null
        }
        VitroGlassPopoverMenu(
            visible = showWebDavMenu,
            anchorBoundsInRoot = webDavAnchorBoundsState.value,
            items = webDavMenuItems,
            palette = webDavMenuPalette,
            onDismiss = onDismissWebDavMenu,
            backdrop = webDavPopoverBackdrop ?: chromeBackdrop,
            width = 188.dp,
            anchorCornerDp = 22.dp,
            anchorPortal = host.rightForegroundPortal,
            tintOverride = webDavMenuTint,
            anchorTintOverride = webDavAnchorTint,
            saturationOverride = if (useTab0WashInk) 1.22f else Float.NaN,
            textShadow = webDavMenuTextShadow,
            anchorContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    if (anchorShowUpdates) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Update,
                                contentDescription = null,
                                tint = anchorUpdatesTint,
                                modifier = Modifier.size(19.5.dp),
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(40.dp),
                    ) {
                        val anchorFailInk = if (isLight) Color(0xFFD97706) else Color(0xFFFBBF24)
                        val anchorSuccessInk = if (isLight) Color(0xFF16A34A) else Color(0xFF34D399)
                        val anchorSyncVisualState = when {
                            homeSearchFlipHost?.isSyncingState?.value == true -> 1
                            homeSearchFlipHost?.isSyncFailedState?.value == true -> 2
                            homeSearchFlipHost?.isSyncSuccessState?.value == true -> 3
                            else -> 0
                        }
                        AnimatedContent(
                            targetState = anchorSyncVisualState,
                            transitionSpec = {
                                (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                    scaleIn(initialScale = 0.68f, animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f))) togetherWith
                                    (fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                        scaleOut(targetScale = 0.72f, animationSpec = tween(150, easing = FastOutSlowInEasing)))
                            },
                            label = "webDavPopoverAnchorSyncIcon",
                        ) { syncState ->
                            when (syncState) {
                                1 -> CircularProgressIndicator(
                                    color = anchorWebDavTint,
                                    trackColor = anchorWebDavTint.copy(alpha = 0.22f),
                                    strokeWidth = 2.dp,
                                    strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
                                    modifier = Modifier.size(17.dp),
                                )
                                2 -> Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = anchorFailInk,
                                    modifier = Modifier.size(19.5.dp),
                                )
                                3 -> Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = anchorSuccessInk,
                                    modifier = Modifier.size(20.dp),
                                )
                                else -> Icon(
                                    imageVector = Icons.Rounded.CloudSync,
                                    contentDescription = null,
                                    tint = anchorWebDavTint,
                                    modifier = Modifier.size(19.5.dp),
                                )
                            }
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(40.dp),
                    ) {
                        SharedThemeOrbIcon(
                            mode = orbIconMode,
                            tint = anchorNormalInk,
                        )
                    }
                }
            },
            onPresentingChanged = { presenting ->
                onPresentingChanged(presenting)
                if (!presenting) {
                    webDavMenuOrbVisState.floatValue = 1f
                }
            },
            onOrbVisibilityChanged = { vis ->
                webDavMenuOrbVisState.floatValue = vis
            },
        )
    }
}

@Composable
internal fun Tab0FrontIconPillButton(
    contentDescription: String,
    isLight: Boolean,
    clickableEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
        label = "tab0FrontPillBtnScale",
    )
    val pressHaloAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(durationMillis = 90),
        label = "tab0FrontPillBtnHalo",
    )
    val haloColor = if (isLight) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.14f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 40.dp, height = 40.dp)
            .clip(CircleShape)
            .drawBehind {
                if (pressHaloAlpha > 0.01f) {
                    drawCircle(color = haloColor.copy(alpha = haloColor.alpha * pressHaloAlpha))
                }
            }
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(
                if (clickableEnabled) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = contentDescription,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        content()
    }
}

@Composable
internal fun SharedThemeOrbIcon(
    mode: SharedThemeOrbMode,
    tint: Color,
) {
    AnimatedContent(
        targetState = mode,
        transitionSpec = {
            (fadeIn(animationSpec = tween(durationMillis = 110)) +
                scaleIn(
                    initialScale = 0.72f,
                    animationSpec = spring(dampingRatio = 0.52f, stiffness = 520f),
                ))
                .togetherWith(
                    fadeOut(animationSpec = tween(durationMillis = 80)) +
                        scaleOut(
                            targetScale = 0.72f,
                            animationSpec = tween(durationMillis = 80),
                        ),
                )
        },
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(20.dp),
        label = "sharedThemeOrbIcon",
    ) { currentMode ->
        when (currentMode) {
            SharedThemeOrbMode.System -> {
                Canvas(
                    modifier = Modifier
                        .size(20.dp)
                        .semantics { contentDescription = "深浅色：跟随设备" },
                ) {
                    val strokePx = 1.65.dp.toPx()
                    val insetPx = 1.75.dp.toPx()
                    val ringRadius = (size.minDimension * 0.5f - insetPx - strokePx * 0.5f)
                        .coerceAtLeast(1f)
                    val arcTopLeft = Offset(
                        x = center.x - ringRadius,
                        y = center.y - ringRadius,
                    )
                    val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
                    drawArc(
                        color = tint,
                        startAngle = 90f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = arcTopLeft,
                        size = arcSize,
                    )
                    drawCircle(
                        color = tint,
                        radius = ringRadius,
                        center = center,
                        style = Stroke(width = strokePx),
                    )
                }
            }

            SharedThemeOrbMode.Light -> {
                Icon(
                    imageVector = Icons.Outlined.LightMode,
                    contentDescription = "深浅色：浅色",
                    tint = tint,
                    modifier = Modifier.size(19.5.dp),
                )
            }

            SharedThemeOrbMode.Dark -> {
                Icon(
                    imageVector = Icons.Outlined.DarkMode,
                    contentDescription = "深浅色：深色",
                    tint = tint,
                    modifier = Modifier.size(19.5.dp),
                )
            }
        }
    }
}
