package com.squartor.reader

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import kotlin.math.abs
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun SharedTopLeftTab01BadgeSlot(
    sameBadge: Boolean,
    tab0Badge: String?,
    tab0FrontBadge: String?,
    tab1Badge: String,
    homeSearchSubtitle: String,
    isLight: Boolean,
    isHomeSearchFace: Boolean,
    isOnlineMultiSearchMode: Boolean = false,
    homeSearchFlipHost: com.squartor.reader.ui.screens.HomeSearchFlipHost?,
    activeChromeTabState: State<Int>,
    morphDirectionState: androidx.compose.runtime.MutableIntState,
    slideSpanPx: Float,
    maxSearchBadgeDp: androidx.compose.ui.unit.Dp,
    tab0DividerColor: Color,
    tab1DividerColor: Color,
    tab01DividerColor: Color,
    tab0SubInk: Color,
    tab1SubInk: Color,
    tab01SubInk: Color,
    tab0ChevronInk: Color,
    tab1ChevronInk: Color,
    tab01ChevronInk: Color,
    sharedBadgeMorphStyle: TextStyle,
    tab0BadgeStyle: TextStyle,
    tab1BadgeStyle: TextStyle,
    badgeStyle: TextStyle,
    resolveLeftTabWeight: (Int) -> Float,
) {
    // Tab 0 & Tab 1 badge slots (preserves rock-solid stationary badge when tab0Badge == tab1Badge!)
    if (sameBadge) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .graphicsLayer {
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    val w01 = (resolveLeftTabWeight(0) + resolveLeftTabWeight(1)).coerceIn(0f, 1f)
                    alpha = ((w01 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                }
                .drawWithContent {
                    val w01 = (resolveLeftTabWeight(0) + resolveLeftTabWeight(1)).coerceIn(0f, 1f)
                    val a01 = ((w01 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                    if (a01 <= 0.005f) return@drawWithContent
                    val dir = morphDirectionState.intValue
                    val tx = if (activeChromeTabState.value >= 2) {
                        -dir * slideSpanPx * (1f - w01)
                    } else if (resolveLeftTabWeight(2) + resolveLeftTabWeight(3) > 0.01f) {
                        dir * slideSpanPx * (1f - w01)
                    } else {
                        0f
                    }
                    if (abs(tx) > 0.25f) {
                        translate(left = tx) { this@drawWithContent.drawContent() }
                    } else {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(11.dp)
                    .drawBehind {
                        val w0 = resolveLeftTabWeight(0)
                        val divColor = if (isLight) {
                            lerpColor(tab1DividerColor, tab0DividerColor, w0)
                        } else {
                            tab01DividerColor
                        }
                        drawRect(color = divColor)
                    },
            )
            Spacer(modifier = Modifier.width(8.dp))
            BasicText(
                text = tab1Badge,
                style = if (isLight) sharedBadgeMorphStyle else badgeStyle,
                color = {
                    val w0 = resolveLeftTabWeight(0)
                    if (isLight) lerpColor(tab1SubInk, tab0SubInk, w0) else tab01SubInk
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 112.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(16.dp),
            ) {
                Icon(
                    imageVector = SquartorIcons.ChevronDown,
                    contentDescription = "背景滤镜设置",
                    tint = tab0ChevronInk,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer {
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            val w0 = resolveLeftTabWeight(0)
                            val w1 = resolveLeftTabWeight(1)
                            val denom = (w0 + w1).coerceAtLeast(0.001f)
                            alpha = (w0 / denom).coerceIn(0f, 1f)
                        },
                )
                Icon(
                    imageVector = SquartorIcons.ChevronDown,
                    contentDescription = "切换书架",
                    tint = tab1ChevronInk,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer {
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            val w0 = resolveLeftTabWeight(0)
                            val w1 = resolveLeftTabWeight(1)
                            val denom = (w0 + w1).coerceAtLeast(0.001f)
                            alpha = (w1 / denom).coerceIn(0f, 1f)
                        },
                )
            }
        }
    } else if (tab0Badge != null) {
        // Distinct badges (`背景滤镜` <-> `默认书架`): keep the vertical `|` divider rock-solid
        // stationary across Tab 0 <-> Tab 1 while cross-sliding badge labels & chevrons smoothly.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .graphicsLayer {
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    val w01 = (resolveLeftTabWeight(0) + resolveLeftTabWeight(1)).coerceIn(0f, 1f)
                    alpha = ((w01 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                }
                .drawWithContent {
                    val w01 = (resolveLeftTabWeight(0) + resolveLeftTabWeight(1)).coerceIn(0f, 1f)
                    val a01 = ((w01 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                    if (a01 <= 0.005f) return@drawWithContent
                    val dir = morphDirectionState.intValue
                    val tx = if (activeChromeTabState.value >= 2) {
                        -dir * slideSpanPx * (1f - w01)
                    } else if (resolveLeftTabWeight(2) + resolveLeftTabWeight(3) > 0.01f) {
                        dir * slideSpanPx * (1f - w01)
                    } else {
                        0f
                    }
                    if (abs(tx) > 0.25f) {
                        translate(left = tx) { this@drawWithContent.drawContent() }
                    } else {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            val tab1HasBadge = tab1Badge.isNotBlank()
            if (tab1HasBadge) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(11.dp)
                        .drawBehind {
                            val w0 = resolveLeftTabWeight(0)
                            if (isOnlineMultiSearchMode && w0 > 0.5f) return@drawBehind
                            val homeFlipT = homeSearchFlipHost?.flipProgressState?.floatValue
                                ?: if (isHomeSearchFace) 1f else 0f
                            val tab0Div = if (com.squartor.reader.ui.glass.isDualFaceBackChromeActive(homeFlipT)) {
                                tab01DividerColor
                            } else {
                                tab0DividerColor
                            }
                            val divColor = if (isLight) {
                                lerpColor(tab1DividerColor, tab0Div, w0)
                            } else {
                                tab01DividerColor
                            }
                            drawRect(color = divColor)
                        },
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Box(contentAlignment = Alignment.CenterStart) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .graphicsLayer {
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            val w0 = resolveLeftTabWeight(0)
                            alpha = ((w0 - 0.50f) / 0.50f).coerceIn(0f, 1f)
                        }
                        .drawWithContent {
                            val w0 = resolveLeftTabWeight(0)
                            val a0 = ((w0 - 0.50f) / 0.50f).coerceIn(0f, 1f)
                            if (a0 <= 0.005f) return@drawWithContent
                            val dir = morphDirectionState.intValue
                            val dirSign = if (activeChromeTabState.value == 0) dir else -dir
                            val tx = dirSign * slideSpanPx * (1f - w0)
                            val s = 0.94f + 0.06f * a0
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
                    if (!tab1HasBadge) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(11.dp)
                                .drawBehind {
                                    val homeFlipT = homeSearchFlipHost?.flipProgressState?.floatValue
                                        ?: if (isHomeSearchFace) 1f else 0f
                                    drawRect(
                                        color = if (com.squartor.reader.ui.glass.isDualFaceBackChromeActive(homeFlipT)) {
                                            tab01DividerColor
                                        } else {
                                            tab0DividerColor
                                        },
                                    )
                                },
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    // 1:1 StatsScreen dual-slot midpoint crossfade (`背景滤镜 ⌄` <-> `全部书源 ⌄`)
                    Box(contentAlignment = Alignment.CenterStart) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .then(if (isHomeSearchFace) Modifier.clearAndSetSemantics {} else Modifier)
                                .graphicsLayer {
                                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                    val t = homeSearchFlipHost?.flipProgressState?.floatValue
                                        ?: if (isHomeSearchFace) 1f else 0f
                                    alpha = if (!com.squartor.reader.ui.glass.isDualFaceBackChromeActive(t)) 1f else 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                },
                        ) {
                            Text(
                                text = tab0FrontBadge ?: "背景滤镜",
                                color = tab0SubInk,
                                style = tab0BadgeStyle,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 112.dp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Icon(
                                imageVector = SquartorIcons.ChevronDown,
                                contentDescription = "背景滤镜设置",
                                tint = tab0ChevronInk,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .then(if (!isHomeSearchFace || isOnlineMultiSearchMode) Modifier.clearAndSetSemantics {} else Modifier)
                                .graphicsLayer {
                                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                    val t = homeSearchFlipHost?.flipProgressState?.floatValue
                                        ?: if (isHomeSearchFace) 1f else 0f
                                    alpha = if (!isOnlineMultiSearchMode && com.squartor.reader.ui.glass.isDualFaceBackChromeActive(t)) 1f else 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                },
                        ) {
                            Text(
                                text = homeSearchSubtitle,
                                color = tab01SubInk,
                                style = badgeStyle,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = maxSearchBadgeDp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Icon(
                                imageVector = SquartorIcons.ChevronDown,
                                contentDescription = "切换书源",
                                tint = tab01ChevronInk,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .graphicsLayer {
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            val w1 = resolveLeftTabWeight(1)
                            alpha = ((w1 - 0.50f) / 0.50f).coerceIn(0f, 1f)
                        }
                        .drawWithContent {
                            val w1 = resolveLeftTabWeight(1)
                            val a1 = ((w1 - 0.50f) / 0.50f).coerceIn(0f, 1f)
                            if (a1 <= 0.005f) return@drawWithContent
                            val dir = morphDirectionState.intValue
                            val dirSign = if (activeChromeTabState.value == 1) dir else -dir
                            val tx = dirSign * slideSpanPx * (1f - w1)
                            val s = 0.94f + 0.06f * a1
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
                    if (tab1Badge.isNotBlank()) {
                        Text(
                            text = tab1Badge,
                            color = tab1SubInk,
                            style = tab1BadgeStyle,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 112.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = SquartorIcons.ChevronDown,
                        contentDescription = "切换书架",
                        tint = tab1ChevronInk,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .graphicsLayer {
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    val w0 = resolveLeftTabWeight(0)
                    alpha = ((w0 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                }
                .drawWithContent {
                    val w0 = resolveLeftTabWeight(0)
                    val a0 = ((w0 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                    if (a0 <= 0.005f) return@drawWithContent
                    val dir = morphDirectionState.intValue
                    val dirSign = if (activeChromeTabState.value == 0) dir else -dir
                    val tx = dirSign * slideSpanPx * (1f - w0)
                    if (abs(tx) > 0.25f) {
                        translate(left = tx) { this@drawWithContent.drawContent() }
                    } else {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            Spacer(modifier = Modifier.width(3.dp))
            Icon(
                imageVector = SquartorIcons.ChevronDown,
                contentDescription = "背景滤镜设置",
                tint = tab0ChevronInk,
                modifier = Modifier.size(16.dp),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .graphicsLayer {
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    val w1 = resolveLeftTabWeight(1)
                    alpha = ((w1 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                }
                .drawWithContent {
                    val w1 = resolveLeftTabWeight(1)
                    val a1 = ((w1 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                    if (a1 <= 0.005f) return@drawWithContent
                    val dir = morphDirectionState.intValue
                    val dirSign = if (activeChromeTabState.value == 1) dir else -dir
                    val tx = dirSign * slideSpanPx * (1f - w1)
                    if (abs(tx) > 0.25f) {
                        translate(left = tx) { this@drawWithContent.drawContent() }
                    } else {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            if (tab1Badge.isNotBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(11.dp)
                        .background(tab1DividerColor),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = tab1Badge,
                    color = tab1SubInk,
                    style = tab1BadgeStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 112.dp),
                )
            }
            Spacer(modifier = Modifier.width(3.dp))
            Icon(
                imageVector = SquartorIcons.ChevronDown,
                contentDescription = "切换书架",
                tint = tab1ChevronInk,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
internal fun SharedTopLeftTab23BadgeSlots(
    isStatsAnnotationsWall: Boolean,
    statsAdaptiveChrome: com.squartor.reader.ui.screens.StatsAdaptiveChromeHost?,
    activeChromeTabState: State<Int>,
    morphDirectionState: androidx.compose.runtime.MutableIntState,
    slideSpanPx: Float,
    maxTab2LeftWidthPx: Float,
    titleSlotDp: androidx.compose.ui.unit.Dp,
    tab2PosterLabelState: Tab2TopLeftLabelState,
    tab2AnnotLabelState: Tab2TopLeftLabelState,
    tab2PrimaryInk: Color,
    tab2SubInk: Color,
    tab2DividerColor: Color,
    tab2ChevronInk: Color,
    statsPeriodStyle: TextStyle,
    statsDurStyle: TextStyle,
    statsChevronRotationState: State<Float>,
    tab3Badge: String,
    tab01DividerColor: Color,
    tab01SubInk: Color,
    badgeStyle: TextStyle,
    resolveLeftTabWeight: (Int) -> Float,
) {
    val density = LocalDensity.current
    val hasAnnotBadge = tab2AnnotLabelState.primaryBadge.isNotEmpty()
    // Tab 2 (`统计` / `标注`) badge slot: PosterWall pure display `| 本周 · 48分钟`, AnnotationsWall `| 全部 ⌄`
    val tab2TrailDp = if (isStatsAnnotationsWall) 11.dp else 15.dp
    val maxStatsBadgeDp = with(density) {
        (maxTab2LeftWidthPx - (15.5.dp + 7.dp + 7.5.dp + titleSlotDp + 8.dp + 1.dp + 8.dp + tab2TrailDp).toPx())
            .coerceAtLeast(48.dp.toPx())
            .toDp()
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .graphicsLayer {
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                val w2 = resolveLeftTabWeight(2)
                alpha = ((w2 - 0.24f) / 0.76f).coerceIn(0f, 1f)
            }
            .drawWithContent {
                val w2 = resolveLeftTabWeight(2)
                val a2 = ((w2 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                if (a2 <= 0.005f) return@drawWithContent
                val dir = morphDirectionState.intValue
                val dirSign = if (activeChromeTabState.value == 2) dir else -dir
                val tx = dirSign * slideSpanPx * (1f - w2)
                if (abs(tx) > 0.25f) {
                    translate(left = tx) { this@drawWithContent.drawContent() }
                } else {
                    this@drawWithContent.drawContent()
                }
            },
    ) {
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(if (isStatsAnnotationsWall) 11.dp else 13.dp)
                .graphicsLayer {
                    val t = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                        ?: if (isStatsAnnotationsWall) 1f else 0f
                    alpha = if (com.squartor.reader.ui.glass.isDualFaceBackChromeActive(t) && !hasAnnotBadge) 0f else 1f
                }
                .background(tab2DividerColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.widthIn(max = maxStatsBadgeDp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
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
                Text(
                    text = tab2PosterLabelState.primaryBadge,
                    color = tab2PrimaryInk,
                    style = statsPeriodStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                if (tab2PosterLabelState.secondaryBadge.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = tab2PosterLabelState.secondaryBadge,
                        color = tab2SubInk,
                        style = statsDurStyle,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (hasAnnotBadge) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .then(if (!isStatsAnnotationsWall) Modifier.clearAndSetSemantics {} else Modifier)
                        .graphicsLayer {
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            val t = statsAdaptiveChrome?.wallFlipProgressState?.floatValue
                                ?: if (isStatsAnnotationsWall) 1f else 0f
                            alpha = if (com.squartor.reader.ui.glass.isDualFaceBackChromeActive(t)) 1f else 0f
                            scaleX = 1f
                            scaleY = 1f
                        },
                ) {
                    Text(
                        text = tab2AnnotLabelState.primaryBadge,
                        color = tab01SubInk,
                        style = badgeStyle,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (tab2AnnotLabelState.secondaryBadge.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = tab2AnnotLabelState.secondaryBadge,
                            color = tab2SubInk,
                            style = statsDurStyle,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = SquartorIcons.ChevronDown,
                        contentDescription = "切换标注分类",
                        tint = tab2ChevronInk,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { rotationZ = statsChevronRotationState.value },
                    )
                }
            }
        }
    }

    // Tab 3 (`设置`) badge slot: `| v1.0.0`
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .graphicsLayer {
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                val w3 = resolveLeftTabWeight(3)
                alpha = ((w3 - 0.24f) / 0.76f).coerceIn(0f, 1f)
            }
            .drawWithContent {
                val w3 = resolveLeftTabWeight(3)
                val a3 = ((w3 - 0.24f) / 0.76f).coerceIn(0f, 1f)
                if (a3 <= 0.005f) return@drawWithContent
                val dir = morphDirectionState.intValue
                val dirSign = if (activeChromeTabState.value == 3) dir else -dir
                val tx = dirSign * slideSpanPx * (1f - w3)
                if (abs(tx) > 0.25f) {
                    translate(left = tx) { this@drawWithContent.drawContent() }
                } else {
                    this@drawWithContent.drawContent()
                }
            },
    ) {
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(11.dp)
                .background(tab01DividerColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = tab3Badge,
            color = tab01SubInk,
            style = badgeStyle,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 112.dp),
        )
    }
}

@Composable
internal fun SharedTopLeftSecondaryLayers(
    showSelectionLayer: Boolean,
    selectionTitle: String,
    selectionMorphAnim: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    showStatsSeriesLayer: Boolean,
    displayTab2SeriesTitle: String,
    tab2SeriesVolText: String,
    statsSeriesMorphAnim: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    showComicDrillLayer: Boolean,
    displayTab0DrillTitle: String,
    tab0DrillCountText: String,
    tab0DrillWidthPx: Float,
    tab0DotAccent: Color = Color.Unspecified,
    comicDrillMorphAnim: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    slideSpanPx: Float,
    maxTab2LeftWidthPx: Float,
    tab01PrimaryInk: Color,
    tab01SubInk: Color,
    tab01DividerColor: Color,
    selectionPrimaryInk: Color = tab01PrimaryInk,
    selectionTitleStyle: TextStyle? = null,
    tab2PrimaryInk: Color,
    tab2SubInk: Color,
    tab2DividerColor: Color,
    titleStyle: TextStyle,
    seriesTitleStyle: TextStyle,
    statsPeriodStyle: TextStyle,
) {
    val density = LocalDensity.current
    // Tab 1 Selection mode layer (`已选 N 本`) — mounted only while active or crossfading out
    if (showSelectionLayer) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 15.5.dp)
                .graphicsLayer {
                    val selT = selectionMorphAnim.value.coerceIn(0f, 1f)
                    val a = ((selT - 0.25f) / 0.75f).coerceIn(0f, 1f)
                    alpha = a
                    val s = 0.92f + 0.08f * a
                    scaleX = s
                    scaleY = s
                    translationX = slideSpanPx * (1f - selT)
                },
        ) {
            Text(
                text = selectionTitle,
                color = selectionPrimaryInk,
                style = selectionTitleStyle ?: titleStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    // Tab 2 Series drill-down layer (`‹ 系列名 | N卷`) — mounted only while active or crossfading out
    if (showStatsSeriesLayer) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = with(density) { maxTab2LeftWidthPx.toDp() })
                .padding(start = 15.dp, end = 12.dp)
                .graphicsLayer {
                    val serT = statsSeriesMorphAnim.value.coerceIn(0f, 1f)
                    val a = ((serT - 0.25f) / 0.75f).coerceIn(0f, 1f)
                    alpha = a
                    val s = 0.92f + 0.08f * a
                    scaleX = s
                    scaleY = s
                    translationX = slideSpanPx * (1f - serT)
                },
        ) {
            Icon(
                imageVector = SquartorIcons.ChevronLeft,
                contentDescription = "返回系列总览",
                tint = tab2PrimaryInk,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = displayTab2SeriesTitle,
                color = tab2PrimaryInk,
                style = seriesTitleStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(modifier = Modifier.width(7.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(12.dp)
                    .background(tab2DividerColor),
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = tab2SeriesVolText,
                color = tab2SubInk,
                style = statsPeriodStyle,
                maxLines = 1,
                softWrap = false,
            )
        }
    }

    // Scheme 3A: Tab 0 drill-down title capsule (`• Komiic`) paired with separate 44dp circular `[ ‹ ]` back orb.
    if (showComicDrillLayer) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            modifier = Modifier
                .fillMaxHeight()
                .width(with(density) { tab0DrillWidthPx.toDp() })
                .padding(horizontal = 15.5.dp)
                .graphicsLayer {
                    val drillT = comicDrillMorphAnim.value.coerceIn(0f, 1f)
                    val a = ((drillT - 0.25f) / 0.75f).coerceIn(0f, 1f)
                    alpha = a
                    val s = 0.92f + 0.08f * a
                    scaleX = s
                    scaleY = s
                    translationX = slideSpanPx * (1f - drillT)
                },
        ) {
            Text(
                text = displayTab0DrillTitle,
                color = tab01PrimaryInk,
                style = seriesTitleStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (tab0DrillCountText.isNotEmpty()) {
                Spacer(modifier = Modifier.width(7.dp))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(12.dp)
                        .background(tab01DividerColor),
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = tab0DrillCountText,
                    color = tab01SubInk,
                    style = statsPeriodStyle,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
