package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.drawHeroSlotPrebakedShadow
import com.squartor.reader.resolveHeroSlotShadowConfig
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.BookCoverView
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.OklabSpace
import com.squartor.reader.ui.glass.computeLightColorWashPalette
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.resolveVibrantDockActiveInk
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.glass.washLegibleTextShadow
import com.squartor.reader.ui.glass.vitroInteractiveCard
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

@Composable
internal fun ContinueHeroCard(
    book: BookEntry,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    actionPalette: HeroActionPalette,
    cardHeight: Dp = Dp.Unspecified,
    scale: Float = 1f,
    modifier: Modifier = Modifier,
    coverVersionTick: Int = CoverAssetCache.observeBookVersion(book.id),
    bookStats: Map<String, Map<String, Int>> = emptyMap(),
    isGlassHidden: Boolean = false,
    suppressBookSwitchAnimation: Boolean = false,
    onLaunchBook: (BookEntry, Rect?) -> Unit,
) {
    val isLight = palette.isLight
    val readingStyle = LocalReadingStyle.current
    val labWaterfallVisible = com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
        com.squartor.reader.ui.glass.LabWaterfallMode.Off
    val labHeroTinted = com.squartor.reader.ui.glass.RenderPerfLabState.heroCardMode ==
        com.squartor.reader.ui.glass.LabHeroCardRenderMode.TintedTranslucent
    val tab0HasWaterfallCovers = com.squartor.reader.LocalSharedTopChromeHost.current?.tab0HasWaterfallCovers ?: true
    val useWashGlassInk = isLight &&
        tab0HasWaterfallCovers &&
        readingStyle.activeWaterfallFilter(true).usesLightColorWashStage &&
        labWaterfallVisible &&
        !labHeroTinted
    val tick = coverVersionTick
    val wash = remember(palette.primary) { computeLightColorWashPalette(palette.primary) }
    val primaryText = if (useWashGlassInk) wash.inkPrimary else palette.text
    val secondaryText = when {
        useWashGlassInk -> wash.inkSecondary
        isLight -> palette.text.copy(alpha = 0.62f)
        else -> palette.text.copy(alpha = 0.78f)
    }
    val heroTextHalo = remember(useWashGlassInk, isLight, wash) {
        when {
            useWashGlassInk -> washLegibleTextShadow(wash, subtle = false)
            isLight -> null
            else -> glassLegibleTextShadow(isLight = false)
        }
    }
    val heroSubtleHalo = remember(useWashGlassInk, isLight, wash) {
        when {
            useWashGlassInk -> washLegibleTextShadow(wash, subtle = true)
            isLight -> null
            else -> glassLegibleTextShadow(isLight = false, subtle = true)
        }
    }
    val effectiveActionPalette = remember(useWashGlassInk, isLight, wash, actionPalette, palette) {
        when {
            useWashGlassInk -> HeroActionPalette(
                accent = wash.accentHighlight,
                ringProgress = Color.White.copy(alpha = 0.96f),
                ringUnreached = Color.White.copy(alpha = 0.24f),
                ctaContainer = Color.White.copy(alpha = 0.94f),
                ctaContainerEnd = wash.inkPrimary.copy(alpha = 0.86f),
                ctaContent = resolveVibrantDockActiveInk(palette.primary, isDark = false),
            )
            isLight -> {
                val isSunlit = palette.primary.luminance() >= 0.40f
                val lightCtaStart = if (isSunlit) {
                    com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(palette, isDark = false)
                } else {
                    palette.primary
                }
                val lightCtaEnd = if (isSunlit) {
                    Color(0xFFC57800)
                } else {
                    lerpColor(palette.primary, palette.accentText, 0.24f)
                }
                HeroActionPalette(
                    accent = if (isSunlit) palette.accentText else palette.primary,
                    ringProgress = if (isSunlit) Color(0xFFE5A82B) else lerpColor(palette.primarySoft, Color.White, 0.35f),
                    ringUnreached = palette.primary.copy(alpha = 0.22f),
                    ctaContainer = lightCtaStart,
                    ctaContainerEnd = lightCtaEnd,
                    ctaContent = Color.White,
                )
            }
            else -> actionPalette
        }
    }

    val pad = (13f * scale).coerceIn(11f, 14f).dp
    val heroCorner = (22f * scale).coerceIn(18f, 22f).dp
    val coverCorner = (13f * scale).coerceIn(10f, 14f).dp

    val coverCoordsMap = remember { mutableMapOf<String, LayoutCoordinates>() }
    val restingCardCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val heroCardDensity = LocalDensity.current
    val latestBook by rememberUpdatedState(book)
    val heroCardShape = RoundedCornerShape(heroCorner)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (cardHeight != Dp.Unspecified) Modifier.height(cardHeight) else Modifier.fillMaxHeight())
            // 在 .vitroInteractiveCard 的 1.028x 按压缩放与拖拽位移之前记录真实静止坐标，避免退出阅读缩回时目标框偏大/偏移导致末帧位置突变
            .onPlaced { coords -> restingCardCoords[0] = coords }
            .vitroInteractiveCard(
                shape = heroCardShape,
                variant = if (tab0HasWaterfallCovers) Ios27GlassVariant.Card else Ios27GlassVariant.Chrome,
                palette = palette,
                style = readingStyle,
                backdrop = backdrop,
                tintOverride = if (useWashGlassInk) wash.glassTintForBlur(readingStyle.glassBlurLevel, readingStyle.activeWaterfallFilter(isLight)) else Color.Unspecified,
                saturationOverride = if (useWashGlassInk) 1.22f else Float.NaN,
                verticalOnly = false,
                maxPullDp = 16.dp,
                pressScaleTarget = 1.028f,
                showFingerHighlight = true,
                isHidden = isGlassHidden,
                onClick = {
                    val target = latestBook
                    val restingCardRect = restingCardCoords[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                    val bounds = if (restingCardRect != null && restingCardRect.width > 1f && restingCardRect.height > 1f) {
                        val padPx = with(heroCardDensity) { pad.toPx() }
                        val effH = if (cardHeight != Dp.Unspecified) {
                            cardHeight
                        } else {
                            with(heroCardDensity) { restingCardRect.height.toDp() }
                        }
                        val covH = (effH - pad * 2).coerceAtLeast(84.dp)
                        val covW = (covH.value * 0.66f).dp
                        val covWPx = with(heroCardDensity) { covW.toPx() }
                        val covHPx = with(heroCardDensity) { covH.toPx() }
                        val left = restingCardRect.left + padPx
                        val top = restingCardRect.top + (restingCardRect.height - covHPx) * 0.5f
                        Rect(left, top, left + covWPx, top + covHPx)
                    } else {
                        coverCoordsMap[target.id]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                    }
                    onLaunchBook(target, bounds)
                },
            ),
    ) {
        AnimatedContent(
            targetState = book,
            contentKey = { it.id },
            transitionSpec = {
                if (suppressBookSwitchAnimation) {
                    androidx.compose.animation.EnterTransition.None
                        .togetherWith(androidx.compose.animation.ExitTransition.None)
                } else {
                    fadeIn(animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing))
                        .togetherWith(
                            fadeOut(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)),
                        )
                }
            },
            modifier = Modifier.fillMaxSize(),
            label = "heroBookCrossfade",
        ) { displayBook ->
            val ambientColor = remember(displayBook.id, displayBook.coverPath, tick, palette) {
                CoverAssetCache.getAmbientColor(displayBook, 0, palette)
            }
            val authorClean = remember(displayBook.author) {
                displayBook.author.trim().takeIf { it.isNotEmpty() && it != "未知" && it != "未知作者" }
            }
            val eyebrowText = remember(authorClean, displayBook.lastReadAtMillis) {
                val timeText = relativeTimeAgoLabel(displayBook.lastReadAtMillis)
                if (authorClean != null) "$authorClean · $timeText" else timeText
            }
            val animatedProgress by animateFloatAsState(
                targetValue = displayBook.progress.toFloat().coerceIn(0f, 1f),
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
                label = "heroProgress",
            )
            val progressPercent = com.squartor.reader.model.formatReadingProgressPercent(animatedProgress, displayBook.isFinished)
            val heroCoverShadowConfig = remember(isLight, ambientColor) {
                resolveHeroSlotShadowConfig(
                    slotKind = HeroLandingSlotKind.ReadingNowHero,
                    isLight = isLight,
                    readingNowAmbientColor = ambientColor,
                )
            }
            remember { PrebakedOuterShadow.getBitmap() }

            DisposableEffect(displayBook.id) {
                onDispose {
                    coverCoordsMap.remove(displayBook.id)
                }
            }

            val cardDensity = LocalDensity.current
            val cardFallbackHeightPx = LocalWindowInfo.current.containerSize.height.coerceAtLeast(1)
            var cardBoxHeightPx by remember(cardHeight) {
                mutableIntStateOf(
                    if (cardHeight != Dp.Unspecified) {
                        with(cardDensity) { cardHeight.roundToPx().coerceAtLeast(1) }
                    } else {
                        cardFallbackHeightPx
                    },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (cardHeight == Dp.Unspecified) {
                            Modifier.onSizeChanged { sz ->
                                if (sz.height > 0 && cardBoxHeightPx != sz.height) {
                                    cardBoxHeightPx = sz.height
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                val effectiveHeight = if (cardHeight != Dp.Unspecified) {
                    cardHeight
                } else {
                    with(cardDensity) { cardBoxHeightPx.toDp() }
                }
                val coverHeight = (effectiveHeight - pad * 2).coerceAtLeast(84.dp)
                val coverWidth = (coverHeight.value * 0.66f).dp
                val heroSlotAlpha = LocalHeroBookSlotAlpha.current
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(pad),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = coverWidth, height = coverHeight)
                            .graphicsLayer {
                                alpha = heroSlotAlpha(displayBook.id)
                            }
                            .drawBehind {
                                drawHeroSlotPrebakedShadow(
                                    scope = this,
                                    left = 0f,
                                    top = 0f,
                                    width = size.width,
                                    height = size.height,
                                    elevationPx = heroCoverShadowConfig.elevationDp.dp.toPx(),
                                    tint = heroCoverShadowConfig.tint,
                                    alpha = 1f,
                                    cornerRadiusPx = coverCorner.toPx(),
                                )
                            }
                            .onPlaced { coords ->
                                coverCoordsMap[displayBook.id] = coords
                            },
                    ) {
                        BookCoverView(
                            book = displayBook,
                            palette = palette,
                            width = coverWidth,
                            height = coverHeight,
                            cornerRadius = coverCorner,
                            coverVersionTick = tick,
                        )
                    }
                    Spacer(modifier = Modifier.width((14f * scale).dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val chapterMaxLines = if (effectiveHeight < 178.dp) 1 else 2
                        val chapterTextColor = when {
                            useWashGlassInk -> wash.inkPrimary.copy(alpha = 0.88f)
                            isLight -> palette.text.copy(alpha = 0.76f)
                            else -> palette.text.copy(alpha = 0.82f)
                        }
                        // 顶部文案区占据剩余高度并裁切，底部「时长 + 胶囊」固定高度锚定在底边，文案再长也不会挤没按钮
                        Column(modifier = Modifier.weight(1f).clipToBounds()) {
                            AnimatedContent(
                                targetState = eyebrowText,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
                                        .togetherWith(
                                            fadeOut(animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)),
                                        )
                                },
                                label = "heroEyebrowTransition",
                            ) { labelText ->
                                Text(
                                    text = labelText,
                                    color = secondaryText,
                                    fontSize = (11f * scale).coerceIn(10f, 12f).sp,
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = (13.5f * scale).sp,
                                    style = TextStyle(
                                        fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        shadow = heroSubtleHalo,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.height((2.5f * scale).dp))
                            Text(
                                text = with(com.squartor.reader.ui.glass.LocalReadingStyle.current) {
                                    com.squartor.reader.ui.glass.displayAppZh(cleanBookTitle(displayBook.title), convertAppTraditionalToSimplified)
                                },
                                color = primaryText,
                                fontSize = (17f * scale).coerceIn(14.5f, 18.5f).sp,
                                lineHeight = (20.5f * scale).sp,
                                style = TextStyle(
                                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    shadow = heroTextHalo,
                                ),
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.35).sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val chapterTitle = remember(displayBook.safeCurrentChapter.title) {
                                displayBook.safeCurrentChapter.title.trim()
                            }
                            if (chapterTitle.isNotEmpty()) {
                                Spacer(modifier = Modifier.height((2.5f * scale).dp))
                                AnimatedContent(
                                    targetState = chapterTitle,
                                    transitionSpec = {
                                        fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
                                            .togetherWith(
                                                fadeOut(animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)),
                                            )
                                    },
                                    label = "heroChapterTransition",
                                ) { chapterLabel ->
                                    Text(
                                        text = chapterLabel,
                                        color = chapterTextColor,
                                        fontSize = (12f * scale).coerceIn(10.5f, 13f).sp,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = (15.5f * scale).sp,
                                        style = TextStyle(
                                            fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                            shadow = heroSubtleHalo,
                                        ),
                                        maxLines = chapterMaxLines,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height((6f * scale).dp))
                        val compactScale = if (effectiveHeight < 176.dp) {
                            (effectiveHeight.value / 178f).coerceIn(0.84f, 1f) * scale
                        } else {
                            scale
                        }
                        val bookReadingSeconds = remember(bookStats, displayBook.id) {
                            totalReadingSecondsForBook(bookStats, displayBook.id)
                        }
                        val readingDurationLabel = remember(bookReadingSeconds) {
                            "已阅读 ${compactDurationLabel(bookReadingSeconds)}"
                        }
                        val outerHeight = (40f * compactScale).coerceIn(36f, 42f).dp
                        val ringStroke = (3.6f * compactScale).coerceIn(3.2f, 4f).dp

                        Column(modifier = Modifier.fillMaxWidth()) {
                            AnimatedContent(
                                targetState = readingDurationLabel,
                                transitionSpec = {
                                    (fadeIn(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)) +
                                        slideInVertically(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)) {
                                            (it * 0.25f).roundToInt()
                                        })
                                        .togetherWith(
                                            fadeOut(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)) +
                                                slideOutVertically(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)) {
                                                    -(it * 0.25f).roundToInt()
                                                },
                                        )
                                },
                                label = "heroDurationTransition",
                            ) { durationText ->
                                Text(
                                    text = durationText,
                                    color = secondaryText,
                                    fontSize = (11.5f * compactScale).coerceIn(10f, 12.5f).sp,
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = (14f * compactScale).sp,
                                    style = TextStyle(
                                        fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        shadow = heroSubtleHalo,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.height((4.5f * compactScale).dp))
                            CapsulePerimeterProgressButton(
                                progress = animatedProgress,
                                progressPercent = progressPercent,
                                isFinished = displayBook.isFinished,
                                actionPalette = effectiveActionPalette,
                                outerHeight = outerHeight,
                                ringStroke = ringStroke,
                                compactScale = compactScale,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EmptyStageCard(
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    title: String,
    subtitle: String,
    scale: Float = 1f,
    onColorWash: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val readingStyle = LocalReadingStyle.current
    val tab0HasWaterfallCovers = com.squartor.reader.LocalSharedTopChromeHost.current?.tab0HasWaterfallCovers ?: true
    val effectiveOnColorWash = onColorWash &&
        tab0HasWaterfallCovers &&
        readingStyle.activeWaterfallFilter(true).usesLightColorWashStage &&
        com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
        com.squartor.reader.ui.glass.LabWaterfallMode.Off
    val wash = remember(palette.primary) { computeLightColorWashPalette(palette.primary) }
    val emptyCardShape = RoundedCornerShape((20f * scale).dp)
    val titleColor = if (effectiveOnColorWash) wash.inkPrimary else palette.text
    val subColor = if (effectiveOnColorWash) wash.inkSecondary else palette.text.copy(alpha = if (palette.isLight) 0.66f else 0.72f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .vitroInteractiveCard(
                shape = emptyCardShape,
                variant = if (tab0HasWaterfallCovers) Ios27GlassVariant.Card else Ios27GlassVariant.Chrome,
                palette = palette,
                style = readingStyle,
                backdrop = backdrop,
                tintOverride = if (effectiveOnColorWash) wash.glassTintForBlur(readingStyle.glassBlurLevel, readingStyle.activeWaterfallFilter(true)) else Color.Unspecified,
                saturationOverride = if (effectiveOnColorWash) 1.22f else Float.NaN,
                verticalOnly = false,
                maxPullDp = 16.dp,
                pressScaleTarget = 1.028f,
                showFingerHighlight = true,
                onClick = null,
            )
            .padding((18f * scale).dp),
    ) {
        Text(
            text = title,
            color = titleColor,
            fontSize = (16.5f * scale).sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height((6f * scale).dp))
        Text(
            text = subtitle,
            color = subColor,
            fontSize = (12.5f * scale).sp,
            lineHeight = (19f * scale).sp,
        )
    }
}

fun compactDurationLabel(seconds: Int): String {
    if (seconds <= 0) return "0 分钟"
    val minutes = if (seconds < 60) 1 else (seconds / 60.0).roundToInt()
    if (minutes < 60) return "$minutes 分钟"
    val hours = minutes / 60
    val rest = minutes % 60
    return if (rest == 0) "${hours}小时" else "${hours}小时${rest}分"
}

internal fun totalReadingSecondsForBook(
    bookStats: Map<String, Map<String, Int>>,
    bookId: String,
): Int {
    val direct = bookStats[bookId]
    if (direct != null) return direct.values.sum()
    var sum = 0
    for ((_, inner) in bookStats) {
        sum += inner[bookId] ?: 0
    }
    return sum
}

fun relativeTimeAgoLabel(timeMillis: Long?): String {
    if (timeMillis == null || timeMillis <= 0L) return "尚未翻阅"
    val diffSec = ((System.currentTimeMillis() - timeMillis) / 1000L).coerceAtLeast(0L)
    val diffMin = diffSec / 60L
    if (diffMin < 1L) return "刚刚读过"
    if (diffMin < 60L) return "$diffMin 分钟前读过"
    val diffHours = diffMin / 60L
    if (diffHours < 24L) return "$diffHours 小时前读过"
    val diffDays = diffHours / 24L
    if (diffDays < 7L) return "$diffDays 天前读过"
    val dt = Instant.ofEpochMilli(timeMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    return "${dt.monthValue}月${dt.dayOfMonth}日读过"
}

internal fun contrastRatio(foreground: Color, background: Color): Float {
    val l1 = maxOf(foreground.luminance(), background.luminance())
    val l2 = minOf(foreground.luminance(), background.luminance())
    return (l1 + 0.05f) / (l2 + 0.05f)
}

/**
 * 在 OKLCH 感知空间统一精炼封面色相与彩度：
 * - 极浅粉彩（如樱花粉）提升质感彩度并收敛至温柔山茶玫瑰色相，避免压暗后变成灰浊暗紫；
 * - 高明度柠檬黄系收敛至温润蜜金琥珀，避免压暗变成泥褐色；
 * - 其余绿/青/蓝/红等色相完整保留真实色感。
 */
internal fun refineHeroOklchSeed(rawColor: Color): Triple<Double, Double, Double> =
    com.squartor.reader.ui.glass.refineCoverOklchSeed(rawColor)

/**
 * 从书籍封面主色推导适合直接贴于日间亮面/夜间暗面玻璃上的清新可读强调色：
 * 与 [deriveHeroActionPalette] 共享同一套 OKLCH 色彩精炼规则，确保最近阅读进度条与主卡胶囊视觉完全统一。
 */
internal fun deriveHeroAccentColor(rawColor: Color, isLight: Boolean): Color {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(rawColor.toArgb(), hsv)
    if (hsv[1] < 0.08f) {
        return if (isLight) Color(0xFF4C5261) else Color(0xFFB5BBC9)
    }
    val (baseL, baseC, hueDeg) = refineHeroOklchSeed(rawColor)
    if (com.squartor.reader.ui.glass.isCleanSunlitYellowOklch(baseL, baseC, hueDeg)) {
        return if (isLight) {
            OklabSpace.oklchToColor(l = 0.56, c = 0.135, hueDeg = 68.0)
        } else {
            OklabSpace.oklchToColor(l = 0.86, c = 0.148, hueDeg = hueDeg.coerceIn(82.0, 90.0))
        }
    }
    var targetL = if (isLight) baseL.coerceIn(0.40, 0.56) else (baseL + 0.16).coerceIn(0.68, 0.82)
    val targetC = if (isLight) baseC.coerceIn(0.080, 0.145) else (baseC * 0.86).coerceIn(0.070, 0.125)
    var candidate = OklabSpace.oklchToColor(targetL, targetC, hueDeg)
    val referenceSurface = if (isLight) Color(0xFFEAECEF) else Color(0xFF1D1F26)
    val minContrast = if (isLight) 3.4f else 4.5f
    var step = 0
    while (contrastRatio(candidate, referenceSurface) < minContrast && step < 10) {
        targetL = if (isLight) (targetL - 0.025).coerceAtLeast(0.28) else (targetL + 0.025).coerceAtMost(0.92)
        candidate = OklabSpace.oklchToColor(targetL, targetC, hueDeg)
        step++
    }
    return candidate
}

/**
 * 胶囊主操作按钮 + 外围同心进度环：
 * 进度环紧贴胶囊外缘，从左侧（9 点钟）起沿逆时针绕行，已读弧线使用浅一层高亮度主题色，
 * 未读底轨采用同色系柔雾槽（日间轻浅雾灰、夜间半透明暗调磨砂槽），内部实心胶囊使用更深一层纯正主题色居中显示「继续阅读 · 百分比」。
 */
@Composable
internal fun CapsulePerimeterProgressButton(
    progress: Float,
    progressPercent: Int,
    actionPalette: HeroActionPalette,
    outerHeight: Dp,
    ringStroke: Dp,
    compactScale: Float,
    modifier: Modifier = Modifier,
    isFinished: Boolean = false,
) {
    val trackPath = remember { Path() }
    val segmentPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }
    // 紧贴外环内缘且微压 0.25dp，防止高分屏抗锯齿产生细微缝隙
    val capsuleInset = (ringStroke - 0.25.dp).coerceAtLeast(1.dp)
    val capsuleShape = RoundedCornerShape(percent = 50)

    Box(
        modifier = modifier
            .height(outerHeight),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = ringStroke.toPx()
            val inset = strokePx / 2f
            val left = inset
            val top = inset
            val right = (size.width - inset).coerceAtLeast(left + 2f)
            val bottom = (size.height - inset).coerceAtLeast(top + 2f)
            val trackHeight = (bottom - top).coerceAtLeast(2f)
            val r = trackHeight / 2f
            val xL = left + r
            val xR = (right - r).coerceAtLeast(xL)
            val cy = (top + bottom) * 0.5f
            val leftOval = Rect(left, top, left + 2f * r, bottom)
            val rightOval = Rect(right - 2f * r, top, right, bottom)

            trackPath.reset()
            trackPath.moveTo(left, cy)
            trackPath.arcTo(leftOval, startAngleDegrees = 180f, sweepAngleDegrees = -90f, forceMoveTo = false)
            trackPath.lineTo(xR, bottom)
            trackPath.arcTo(rightOval, startAngleDegrees = 90f, sweepAngleDegrees = -180f, forceMoveTo = false)
            trackPath.lineTo(xL, top)
            trackPath.arcTo(leftOval, startAngleDegrees = -90f, sweepAngleDegrees = -90f, forceMoveTo = false)
            trackPath.close()

            drawPath(
                path = trackPath,
                color = actionPalette.ringUnreached,
                style = Stroke(width = strokePx),
            )

            val fraction = progress.coerceIn(0f, 1f)
            if (fraction >= 0.996f) {
                drawPath(
                    path = trackPath,
                    color = actionPalette.ringProgress,
                    style = Stroke(width = strokePx),
                )
            } else if (fraction > 0.004f) {
                pathMeasure.setPath(trackPath, forceClosed = true)
                val totalLen = pathMeasure.length
                if (totalLen > 0f) {
                    segmentPath.reset()
                    pathMeasure.getSegment(
                        startDistance = 0f,
                        stopDistance = totalLen * fraction,
                        destination = segmentPath,
                        startWithMoveTo = true,
                    )
                    drawPath(
                        path = segmentPath,
                        color = actionPalette.ringProgress,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(capsuleInset)
                .clip(capsuleShape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(actionPalette.ctaContainer, actionPalette.ctaContainerEnd),
                    ),
                ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = SquartorIcons.PlayArrow,
                contentDescription = null,
                tint = actionPalette.ctaContent,
                modifier = Modifier.size((15f * compactScale).dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (isFinished) "已完成 · $progressPercent%" else "继续阅读 · $progressPercent%",
                color = actionPalette.ctaContent,
                fontSize = (12.4f * compactScale).coerceIn(11f, 13.5f).sp,
                lineHeight = (15f * compactScale).sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(
                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }
    }
}

internal data class HeroActionPalette(
    val accent: Color,
    val ringProgress: Color,
    val ringUnreached: Color,
    val ctaContainer: Color,
    val ctaContainerEnd: Color,
    val ctaContent: Color,
)

/**
 * 推导主卡片胶囊与外围进度环的日夜分治配色（方案 1：全站统一纯白文字 + 内深外浅层次）：
 * - 内部实心胶囊：OKLCH 宝石质感纯正主题色，全程保证纯白文字与图标的高对比可读性；
 * - 外围进度环：浅一阶同色系清透光弧，日间强制保证相对玻璃卡片 >= 1.85 对比度，杜绝外环隐形或比未读槽更淡。
 */
internal fun deriveHeroActionPalette(
    rawColor: Color,
    fallbackPrimary: Color = Color(0xFF6B7B93),
    isLight: Boolean,
): HeroActionPalette {
    val rawHsv = FloatArray(3)
    AndroidColor.colorToHSV(rawColor.toArgb(), rawHsv)
    val baseColor = if (rawHsv[1] < 0.08f) fallbackPrimary else rawColor

    val baseHsv = FloatArray(3)
    AndroidColor.colorToHSV(baseColor.toArgb(), baseHsv)
    val isNeutral = baseHsv[1] < 0.08f
    val accent = deriveHeroAccentColor(baseColor, isLight)

    if (isNeutral) {
        return if (isLight) {
            HeroActionPalette(
                accent = accent,
                ringProgress = Color(0xFF98A1B5),
                ringUnreached = Color(0xFFDCDEE5).copy(alpha = 0.92f),
                ctaContainer = Color(0xFF4C5261),
                ctaContainerEnd = Color(0xFF3F4452),
                ctaContent = Color.White,
            )
        } else {
            HeroActionPalette(
                accent = accent,
                ringProgress = Color(0xFFB5BBC9),
                ringUnreached = Color(0xFF3E414C).copy(alpha = 0.56f),
                ctaContainer = Color(0xFF3E424E),
                ctaContainerEnd = Color(0xFF323640),
                ctaContent = Color.White,
            )
        }
    }

    val (seedL, seedC, hueDeg) = refineHeroOklchSeed(baseColor)
    if (com.squartor.reader.ui.glass.isCleanSunlitYellowOklch(seedL, seedC, hueDeg)) {
        return if (isLight) {
            val ctaContainer = OklabSpace.oklchToColor(l = 0.69, c = 0.158, hueDeg = hueDeg.coerceIn(74.0, 78.0))
            val ctaContainerEnd = OklabSpace.oklchToColor(l = 0.64, c = 0.155, hueDeg = (hueDeg - 5.0).coerceIn(69.0, 74.0))
            val ringProgress = OklabSpace.oklchToColor(l = 0.77, c = 0.148, hueDeg = 80.0)
            val ringUnreached = lerpColor(Color(0xFFDDDFE6), ringProgress, 0.14f).copy(alpha = 0.94f)
            HeroActionPalette(
                accent = accent,
                ringProgress = ringProgress,
                ringUnreached = ringUnreached,
                ctaContainer = ctaContainer,
                ctaContainerEnd = ctaContainerEnd,
                ctaContent = Color.White,
            )
        } else {
            val ctaContainer = OklabSpace.oklchToColor(l = 0.71, c = 0.158, hueDeg = hueDeg.coerceIn(74.0, 78.0))
            val ctaContainerEnd = OklabSpace.oklchToColor(l = 0.66, c = 0.156, hueDeg = (hueDeg - 5.0).coerceIn(69.0, 74.0))
            val ringProgress = OklabSpace.oklchToColor(l = 0.89, c = 0.130, hueDeg = 88.0)
            val ringUnreached = lerpColor(Color(0xFF363842), ringProgress, 0.18f).copy(alpha = 0.56f)
            HeroActionPalette(
                accent = accent,
                ringProgress = ringProgress,
                ringUnreached = ringUnreached,
                ctaContainer = ctaContainer,
                ctaContainerEnd = ctaContainerEnd,
                ctaContent = Color.White,
            )
        }
    }

    if (isLight) {
        var capL = seedL
        val capC = seedC
        var ctaContainer = OklabSpace.oklchToColor(capL, capC, hueDeg)
        var step = 0
        while (contrastRatio(Color.White, ctaContainer) < 4.15f && step < 12) {
            capL = (capL - 0.02).coerceAtLeast(0.32)
            ctaContainer = OklabSpace.oklchToColor(capL, capC, hueDeg)
            step++
        }
        val ctaContainerEnd = OklabSpace.oklchToColor(
            l = (capL - 0.045).coerceAtLeast(0.28),
            c = (capC + 0.008).coerceAtMost(0.165),
            hueDeg = hueDeg,
        )

        var ringL = (capL + 0.19).coerceAtMost(0.76)
        val ringC = (capC * 0.78).coerceIn(0.070, 0.125)
        var ringProgress = OklabSpace.oklchToColor(ringL, ringC, hueDeg)
        val lightCardSurface = Color(0xFFF5F6F8)
        var ringStep = 0
        while (contrastRatio(lightCardSurface, ringProgress) < 1.85f && ringL > capL + 0.08 && ringStep < 8) {
            ringL = (ringL - 0.02).coerceAtLeast(capL + 0.08)
            ringProgress = OklabSpace.oklchToColor(ringL, ringC, hueDeg)
            ringStep++
        }
        val ringUnreached = lerpColor(Color(0xFFDDDFE6), ringProgress, 0.14f).copy(alpha = 0.94f)

        return HeroActionPalette(
            accent = accent,
            ringProgress = ringProgress,
            ringUnreached = ringUnreached,
            ctaContainer = ctaContainer,
            ctaContainerEnd = ctaContainerEnd,
            ctaContent = Color.White,
        )
    }

    // 深色模式：统一纯白文字 + 低眩光宝石质感内胶囊 + 柔和亮色外环
    var capL = seedL.coerceAtMost(0.55)
    val capC = (seedC * 0.90).coerceIn(0.070, 0.130)
    var ctaContainer = OklabSpace.oklchToColor(capL, capC, hueDeg)
    var step = 0
    while (contrastRatio(Color.White, ctaContainer) < 4.55f && step < 12) {
        capL = (capL - 0.02).coerceAtLeast(0.30)
        ctaContainer = OklabSpace.oklchToColor(capL, capC, hueDeg)
        step++
    }
    val ctaContainerEnd = OklabSpace.oklchToColor(
        l = (capL - 0.04).coerceAtLeast(0.25),
        c = (capC + 0.006).coerceAtMost(0.135),
        hueDeg = hueDeg,
    )

    val ringProgress = OklabSpace.oklchToColor(
        l = 0.78,
        c = (capC * 0.92).coerceIn(0.075, 0.130),
        hueDeg = hueDeg,
    )
    val ringUnreached = lerpColor(Color(0xFF363842), ringProgress, 0.18f).copy(alpha = 0.56f)

    return HeroActionPalette(
        accent = accent,
        ringProgress = ringProgress,
        ringUnreached = ringUnreached,
        ctaContainer = ctaContainer,
        ctaContainerEnd = ctaContainerEnd,
        ctaContent = Color.White,
    )
}
