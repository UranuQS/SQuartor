package com.squartor.reader.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.glass.vitroFingerSpotlight
import com.squartor.reader.ui.glass.vitroInteractiveCard
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal fun hyperOsBentoCardColor(
    palette: AppPalette,
    surfaceMaterial: SurfaceMaterialMode = SurfaceMaterialMode.liquidGlass,
    glassBlurLevel: Float = 0.5f,
): Color {
    if (surfaceMaterial == SurfaceMaterialMode.cleanMinimal) {
        return if (palette.isLight) Color(0xFFFFFFFF) else Color(0xFF141824)
    }
    val blur = glassBlurLevel.coerceIn(0f, 1f)
    return if (palette.isLight) {
        Color.White.copy(alpha = 0.64f + blur * 0.14f)
    } else {
        Color(0xFF151C2E).copy(alpha = 0.56f + blur * 0.16f)
    }
}

@Composable
internal fun HyperOsBentoTile(
    palette: AppPalette,
    modifier: Modifier = Modifier,
    height: Dp = Dp.Unspecified,
    cornerRadius: Dp = 22.dp,
    heroAccentColor: Color = SettingsHeroTheme.primary,
    activeTint: Color? = null,
    isGlassHidden: Boolean = false,
    showRim: Boolean = false,
    useHeroSurfaceTint: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.SpaceBetween,
    contentDrawModifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tileShape = RoundedCornerShape(cornerRadius)
    val isLight = palette.isLight
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val style = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val backdrop = LocalVitroBackdrop.current
    val useInteractiveLiquidCard = surfaceMaterial.usesRealtimeBackdrop && !powerSave
    val glassTint = if (useHeroSurfaceTint) {
        settingsGlassSurfaceTint(palette, heroAccentColor, activeTint)
    } else {
        Color.Transparent
    }
    val surfaceModifier = if (useInteractiveLiquidCard) {
        // 全应用统一真实单趟 AGSL 液态玻璃 / 原生磨砂材质 + 2D 弹性拖拽 + 1.032x 按压放大 + 实时手指光斑
        Modifier.vitroInteractiveCard(
            shape = tileShape,
            variant = Ios27GlassVariant.Card,
            palette = palette,
            style = style,
            backdrop = backdrop,
            disableVitroBackdrop = false,
            tintOverride = glassTint,
            verticalOnly = false,
            maxPullDp = 12.dp,
            pressScaleTarget = 1.032f,
            showFingerHighlight = true,
            fingerHighlightIntensity = if (isLight) 0.50f else 0.36f,
            showRim = showRim,
            isHidden = isGlassHidden,
            onClick = onClick,
        )
    } else {
        Modifier
            .ios27GlassSurface(
                shape = tileShape,
                palette = palette,
                style = style,
                variant = Ios27GlassVariant.Card,
                backdrop = null,
                tintOverride = glassTint,
                isInteractive = false,
                showRim = showRim,
                showFingerHighlight = false,
            )
            .glassPressable(
                onClick = onClick,
                shape = tileShape,
                tier = GlassPressTier.Row,
                isDarkSurface = !isLight,
            )
    }

    Column(
        modifier = modifier
            .then(if (height != Dp.Unspecified) Modifier.height(height) else Modifier)
            .then(surfaceModifier)
            .then(contentDrawModifier)
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

@Composable
internal fun HyperOsUnifiedGlassSheet(
    palette: AppPalette,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    heroAccentColor: Color = SettingsHeroTheme.primary,
    isGlassHidden: Boolean = false,
    showRim: Boolean = false,
    showFingerHighlight: Boolean = true,
    useHeroSurfaceTint: Boolean = false,
    interactiveDrag: Boolean = false,
    maxPullDp: Dp = 10.dp,
    pressScaleTarget: Float = 1.018f,
    contentDrawModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetShape = RoundedCornerShape(cornerRadius)
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val style = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val scope = rememberCoroutineScope()

    val maxPullPx = with(density) { maxPullDp.toPx().coerceAtLeast(0f) }
    var sheetSizePx by remember { mutableStateOf(IntSize.Zero) }
    var rawFingerPos by remember { mutableStateOf(Offset.Unspecified) }
    var fingerPressed by remember { mutableStateOf(false) }
    val dragOffsetX = remember { mutableFloatStateOf(0f) }
    val dragOffsetY = remember { mutableFloatStateOf(0f) }
    var snapBackJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(isGlassHidden, powerSave) {
        if (isGlassHidden || powerSave) {
            snapBackJob?.cancel()
            fingerPressed = false
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
        }
    }

    val pressScaleState = animateFloatAsState(
        targetValue = if (fingerPressed && interactiveDrag && !powerSave) pressScaleTarget else 1f,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 460f),
        label = "unifiedSheetPressScale",
    )
    val fingerPressedState = remember { derivedStateOf { fingerPressed } }
    val fingerPointerProvider = remember {
        {
            val p = rawFingerPos
            if (p == Offset.Unspecified) {
                Offset.Unspecified
            } else {
                val s = pressScaleState.value.coerceAtLeast(0.5f)
                val cx = sheetSizePx.width * 0.5f
                val cy = sheetSizePx.height * 0.5f
                Offset(
                    x = cx + (p.x - dragOffsetX.floatValue - cx) / s,
                    y = cy + (p.y - dragOffsetY.floatValue - cy) / s,
                )
            }
        }
    }

    fun triggerSheetSnapBack(vx: Float = 0f, vy: Float = 0f) {
        val sx = dragOffsetX.floatValue
        val sy = dragOffsetY.floatValue
        if (abs(sx) < 0.25f && abs(sy) < 0.25f && abs(vx) < 20f && abs(vy) < 20f) {
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
            return
        }
        snapBackJob?.cancel()
        snapBackJob = scope.launch {
            val spec = spring<Float>(dampingRatio = 0.62f, stiffness = 400f, visibilityThreshold = 0.25f)
            val jx = launch {
                Animatable(sx).animateTo(0f, spec, initialVelocity = vx) {
                    dragOffsetX.floatValue = value
                }
            }
            val jy = launch {
                Animatable(sy).animateTo(0f, spec, initialVelocity = vy) {
                    dragOffsetY.floatValue = value
                }
            }
            jx.join()
            jy.join()
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
        }
    }

    // Passive spotlight tracker in Initial pass: gives ONE seamless sheet-wide finger spotlight
    // across the entire glass card with ZERO clipping at internal hairline dividers!
    val spotlightTrackModifier = if (showFingerHighlight && !powerSave && !isGlassHidden) {
        Modifier.pointerInput(Unit) {
            val marginPx = 28.dp.toPx()
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val active = event.changes.firstOrNull { it.pressed }
                    if (active != null && event.changes.count { it.pressed } == 1) {
                        val p = active.position
                        val inside = p.x >= -marginPx && p.x <= size.width + marginPx &&
                            p.y >= -marginPx && p.y <= size.height + marginPx
                        if (inside || fingerPressed) {
                            rawFingerPos = p
                            fingerPressed = inside
                        }
                    } else if (fingerPressed) {
                        fingerPressed = false
                    }
                }
            }
        }
    } else {
        Modifier
    }

    // Optional 2D rubber-band sheet drag (for Settings Home unified card):
    // Before dragLocked, inspect Main AFTER child toggles get first dibs (so horizontal toggle drags
    // work untouched). Once dragLocked == true, consume ALL subsequent moves AND the final UP in
    // PointerEventPass.Initial (top-down BEFORE child clickable's Main pass), guaranteeing 0 false clicks!
    val sheetDragModifier = if (interactiveDrag && !powerSave && !isGlassHidden) {
        Modifier.pointerInput(maxPullPx, touchSlop) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                snapBackJob?.cancel()
                val startPos = down.position
                var pointerId = down.id
                var dragLocked = false
                var handedOff = false
                var slopX = 0f
                var slopY = 0f
                val velocityTracker = VelocityTracker().apply {
                    addPosition(down.uptimeMillis, down.position)
                }
                try {
                    while (true) {
                        val initEvent = awaitPointerEvent(PointerEventPass.Initial)
                        val initChange = initEvent.changes.firstOrNull { it.id == pointerId }
                            ?: initEvent.changes.firstOrNull()
                        if (dragLocked) {
                            if (initChange == null) break
                            initChange.consume()
                            if (!initChange.pressed) break
                            if (initEvent.changes.count { it.pressed } > 1) {
                                handedOff = true
                                break
                            }
                            pointerId = initChange.id
                            velocityTracker.addPosition(initChange.uptimeMillis, initChange.position)
                            val effDx = initChange.position.x - startPos.x - slopX
                            val effDy = initChange.position.y - startPos.y - slopY
                            dragOffsetX.floatValue = maxPullPx * tanh(effDx * 0.36f / maxPullPx.coerceAtLeast(1f))
                            dragOffsetY.floatValue = maxPullPx * tanh(effDy * 0.36f / maxPullPx.coerceAtLeast(1f))
                            continue
                        }
                        if (initChange == null || !initChange.pressed) break
                        if (initEvent.changes.count { it.pressed } > 1) {
                            handedOff = true
                            break
                        }
                        val mainEvent = awaitPointerEvent(PointerEventPass.Main)
                        val change = mainEvent.changes.firstOrNull { it.id == pointerId }
                            ?: mainEvent.changes.firstOrNull()
                        if (change == null || !change.pressed) break
                        pointerId = change.id
                        if (change.isConsumed) {
                            handedOff = true
                            break
                        }
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        val dist = hypot(dx, dy)
                        if (maxPullPx > 0f && dist > touchSlop) {
                            dragLocked = true
                            val s = (minOf(dist, touchSlop) / dist).coerceIn(0f, 1f)
                            slopX = dx * s
                            slopY = dy * s
                            val effDx = dx - slopX
                            val effDy = dy - slopY
                            dragOffsetX.floatValue = maxPullPx * tanh(effDx * 0.36f / maxPullPx.coerceAtLeast(1f))
                            dragOffsetY.floatValue = maxPullPx * tanh(effDy * 0.36f / maxPullPx.coerceAtLeast(1f))
                            change.consume()
                        }
                    }
                } finally {
                    val vel = if (!handedOff && dragLocked) velocityTracker.calculateVelocity() else androidx.compose.ui.unit.Velocity.Zero
                    triggerSheetSnapBack(
                        vx = (vel.x * 0.30f).coerceIn(-1200f, 1200f),
                        vy = (vel.y * 0.30f).coerceIn(-1200f, 1200f),
                    )
                }
            }
        }
    } else {
        Modifier
    }

    val motionModifier = if (interactiveDrag && !powerSave) {
        Modifier.graphicsLayer {
            val s = pressScaleState.value
            scaleX = s
            scaleY = s
            translationX = dragOffsetX.floatValue
            translationY = dragOffsetY.floatValue
        }
    } else {
        Modifier
    }

    val backdrop = LocalVitroBackdrop.current
    val surfaceModifier = Modifier.ios27GlassSurface(
        shape = sheetShape,
        palette = palette,
        style = style,
        variant = Ios27GlassVariant.Card,
        backdrop = backdrop,
        tintOverride = if (useHeroSurfaceTint) {
            settingsGlassSurfaceTint(palette, heroAccentColor)
        } else {
            Color.Transparent
        },
        isInteractive = false,
        isHidden = isGlassHidden,
        showRim = showRim,
        showFingerHighlight = false,
    )

    Column(
        modifier = modifier
            .onSizeChanged { sheetSizePx = it }
            .then(spotlightTrackModifier)
            .then(sheetDragModifier)
            .then(motionModifier)
            .then(surfaceModifier)
            .clip(sheetShape)
            .then(
                if (showFingerHighlight && !powerSave) {
                    Modifier.vitroFingerSpotlight(
                        shape = sheetShape,
                        accentColor = heroAccentColor,
                        isDarkSurface = !palette.isLight,
                        enabled = !isGlassHidden,
                        externalPointer = true,
                        pointerProvider = fingerPointerProvider,
                        pressedState = fingerPressedState,
                        maxRadiusDp = 84.dp,
                        intensity = if (palette.isLight) 0.50f else 0.36f,
                    )
                } else {
                    Modifier
                },
            )
            .then(contentDrawModifier),
        content = content,
    )
}

@Composable
internal fun HyperOsUnifiedSheetRow(
    icon: ImageVector,
    title: String,
    palette: AppPalette,
    showTopDivider: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") rowShape: Shape = RectangleShape,
    @Suppress("UNUSED_PARAMETER") heroAccentColor: Color = SettingsHeroTheme.primary,
    @Suppress("UNUSED_PARAMETER") isGlassHidden: Boolean = false,
    trailingOwnsTouch: Boolean = false,
    trailing: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val powerSave = LocalPowerSaveMode.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fallbackPressBg by animateColorAsState(
        targetValue = if (pressed && powerSave) {
            if (palette.isLight) Color(0xFF131826).copy(alpha = 0.045f)
            else Color.White.copy(alpha = 0.065f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 120),
        label = "unifiedSheetRowFallbackPress",
    )
    val dividerColor = if (palette.isLight) {
        Color(0xFF131826).copy(alpha = 0.075f)
    } else {
        Color.White.copy(alpha = 0.075f)
    }
    val clickModifier = Modifier.clickable(
        interactionSource = interactionSource,
        indication = null,
    ) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(fallbackPressBg)
            .then(if (!trailingOwnsTouch) clickModifier else Modifier),
    ) {
        if (showTopDivider) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(start = 50.dp, end = 16.dp)
                    .height(0.5.dp)
                    .background(dividerColor),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (trailingOwnsTouch) clickModifier else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = settingsMonochromeIconTint(palette),
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = title,
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            trailing()
        }
    }
}

@Composable
internal fun HyperOsTileIconBadge(
    icon: ImageVector,
    palette: AppPalette,
    accentColor: Color,
    darkIconTint: Color = accentColor,
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp,
) {
    val badgeShape = RoundedCornerShape(11.dp)
    val isLight = palette.isLight
    val containerColor = if (isLight) {
        accentColor.copy(alpha = 0.12f)
    } else {
        accentColor.copy(alpha = 0.17f)
    }
    val tint = if (isLight) accentColor else darkIconTint
    Box(
        modifier = Modifier
            .size(size)
            .clip(badgeShape)
            .background(containerColor, badgeShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

internal fun iosSettingsCardSurfaceColor(
    palette: AppPalette,
    surfaceMaterial: SurfaceMaterialMode,
): Color = when {
    palette.isLight && surfaceMaterial == SurfaceMaterialMode.cleanMinimal -> Color(0xFFFFFFFF)
    palette.isLight -> Color.White.copy(alpha = 0.94f)
    surfaceMaterial == SurfaceMaterialMode.cleanMinimal -> Color(0xFF1C1C1E)
    else -> Color(0xFF1C1C1E).copy(alpha = 0.94f)
}

internal fun iosSettingsCardBorderColor(
    palette: AppPalette,
    surfaceMaterial: SurfaceMaterialMode,
): Color = when {
    palette.isLight && surfaceMaterial == SurfaceMaterialMode.cleanMinimal -> Color.Black.copy(alpha = 0.045f)
    palette.isLight -> Color.Black.copy(alpha = 0.065f)
    surfaceMaterial == SurfaceMaterialMode.cleanMinimal -> Color.White.copy(alpha = 0.07f)
    else -> Color.White.copy(alpha = 0.10f)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubPageScaffold(
    title: String,
    palette: AppPalette,
    onBack: () -> Unit,
    sectionSpacing: Dp = 18.dp,
    headerGap: Dp = 14.dp,
    bottomPadding: Dp = 24.dp,
    catalogGlassEnv: SettingsCatalogGlassEnv? = null,
    content: @Composable () -> Unit,
) {
    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    val style = LocalReadingStyle.current
    val canvasBg = iosSettingsCanvasBackground(palette)
    val scrollState = rememberScrollState()
    val headerScrollThresholdPx = with(density) { 42.dp.toPx().roundToInt() }
    val scrimRampPx = with(density) { 28.dp.toPx() }.coerceAtLeast(1f)
    val isScrolled by remember {
        derivedStateOf {
            scrollState.value >= headerScrollThresholdPx
        }
    }
    val topScrimAlphaState = remember {
        derivedStateOf {
            (scrollState.value / scrimRampPx).coerceIn(0f, 1f)
        }
    }
    val largeTitleAlphaState = animateFloatAsState(
        targetValue = if (isScrolled) 0f else 1f,
        animationSpec = tween(150),
        label = "subPageLargeTitleAlpha",
    )

    val isRobolectric = remember { Build.FINGERPRINT.equals("robolectric", ignoreCase = true) }
    val canScroll by remember {
        derivedStateOf {
            scrollState.maxValue > 0
        }
    }
    val existingPopoverHost = LocalVitroPopoverHost.current
    val localPopoverHost = rememberVitroPopoverHostState()
    val effectivePopoverHost = existingPopoverHost ?: localPopoverHost
    val subPageGlowPrimary = SettingsHeroTheme.primary

    // 二级页接入与全应用 100% 同源的 SettingsUnifiedGlassBackdropHost：单次预烘静态背景 + 真实单趟 AGSL 液态玻璃 /
    // 原生磨砂 / 纯净模式，同时阻断祖先 rootKyantBackdrop 环路，保留根级 VitroPopoverOverlayHost 实时折射弹出菜单。
    CompositionLocalProvider(
        LocalVitroPopoverHost provides effectivePopoverHost,
        LocalSubPageCanScroll provides canScroll,
    ) {
        SettingsUnifiedGlassBackdropHost(
            palette = palette,
            heroPrimaryColor = subPageGlowPrimary,
            useSharedSubPagePreBlur = true,
            catalogGlassEnv = catalogGlassEnv,
            modifier = Modifier.background(canvasBg),
        ) {
            // Plain verticalScroll Column instead of 2-item LazyColumn: eliminates SubcomposeLayout
            // dispatchDraw overhead on Frame 0 while keeping identical scroll lock & performScrollTo semantics!
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState, enabled = canScroll || isRobolectric)
                    .padding(
                        start = 20.dp,
                        top = topInset + 66.dp,
                        end = 20.dp,
                        bottom = bottomInset + bottomPadding,
                    ),
                verticalArrangement = Arrangement.spacedBy(headerGap),
            ) {
                Text(
                    text = title,
                    color = palette.text,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    modifier = Modifier
                        .padding(start = 4.dp, top = 2.dp, bottom = 0.dp)
                        .graphicsLayer { alpha = largeTitleAlphaState.value },
                )

                Column(verticalArrangement = Arrangement.spacedBy(sectionSpacing)) {
                    content()
                }
            }

            // Draw-phase-only feathered top veil: ZERO recompositions during scroll!
            val topVeilBrush = remember(canvasBg) {
                Brush.verticalGradient(
                    0.00f to canvasBg.copy(alpha = 0.97f),
                    0.58f to canvasBg.copy(alpha = 0.88f),
                    0.82f to canvasBg.copy(alpha = 0.42f),
                    1.00f to Color.Transparent,
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topInset + 78.dp)
                    .drawBehind {
                        val a = topScrimAlphaState.value
                        if (a > 0.004f) {
                            drawRect(brush = topVeilBrush, alpha = a)
                        }
                    },
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(start = 20.dp, top = topInset + 10.dp, end = 20.dp)
                    .height(44.dp),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(44.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = "返回"
                        }
                        .vitroInteractiveCard(
                            shape = CircleShape,
                            variant = Ios27GlassVariant.Chrome,
                            palette = palette,
                            style = style,
                            backdrop = LocalVitroBackdrop.current,
                            disableVitroBackdrop = LocalVitroBackdrop.current == null,
                            showFloatingCapsuleChrome = true,
                            verticalOnly = false,
                            maxPullDp = 14.dp,
                            pressScaleTarget = 1.12f,
                            showFingerHighlight = true,
                            onClick = onBack,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = palette.text,
                        modifier = Modifier.size(20.dp),
                    )
                }

                AnimatedVisibility(
                    visible = isScrolled,
                    enter = fadeIn(tween(170)),
                    exit = fadeOut(tween(130)),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Text(
                        text = title,
                        color = palette.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (existingPopoverHost == null) {
                VitroPopoverOverlayHost(
                    hostState = localPopoverHost,
                    fallbackBackdrop = LocalVitroBackdrop.current,
                )
            }
        }
    }
}

@Composable
internal fun IosSettingsSection(
    palette: AppPalette,
    header: String? = null,
    footer: String? = null,
    contentPadding: PaddingValues = PaddingValues(vertical = 0.dp),
    interactiveDrag: Boolean = !LocalSubPageCanScroll.current,
    showFingerHighlight: Boolean = true,
    sheetModifier: Modifier = Modifier,
    sheetContentDrawModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (!header.isNullOrBlank()) {
            Text(
                text = header,
                color = palette.muted,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.15.sp,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 7.dp),
            )
        }
        HyperOsUnifiedGlassSheet(
            palette = palette,
            cornerRadius = 22.dp,
            interactiveDrag = interactiveDrag,
            showFingerHighlight = showFingerHighlight,
            modifier = sheetModifier.fillMaxWidth(),
            contentDrawModifier = sheetContentDrawModifier,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content,
            )
        }
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                color = palette.muted.copy(alpha = 0.84f),
                fontSize = 12.sp,
                lineHeight = 16.5.sp,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 7.dp),
            )
        }
    }
}

