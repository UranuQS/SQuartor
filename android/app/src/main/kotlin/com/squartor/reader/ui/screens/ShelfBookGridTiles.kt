package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.LocalHomeShelfMorphState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import kotlin.math.roundToInt

/**
 * 三列纯画廊单本书籍单元（与单列方案 2 保持统一精装语言）：
 * - 封面：10.dp 精致圆角 + 克制局部封面主色微光 + 实体精装书脊压痕 + 多卷顶部物理叠册；
 * - 底部极简两行：纯净黑白单行书名 + 有进度时显示封面主色 2.6.dp 细进度线与百分比，未开始时仅留极轻作者/格式字样。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfUnifiedTrayBookCell(
    block: ShelfBookBlock,
    palette: AppPalette,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isPartial: Boolean,
    activeSeriesOverlayKeyState: State<String?>? = null,
    seriesSlotAlpha: () -> Float = AlwaysOneFloatProvider,
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onClick: (Rect?) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLight = palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val leadBook = block.books.first()
    val volumeCount = block.books.size
    val allBooksFinished = block.books.isNotEmpty() && block.books.all { it.isFinished }
    val progressPct = com.squartor.reader.model.formatReadingProgressPercent(block.progress, allBooksFinished)
    val progressFraction = block.progress.toFloat().coerceIn(0f, 1f)
    val hasReadingProgress = progressPct > 0

    val coverColorBook = remember(block.books) {
        block.books.firstOrNull { !it.coverPath.isNullOrBlank() } ?: leadBook
    }
    val coverColorTick = CoverAssetCache.observeBookVersion(coverColorBook.id)
    val rawCoverColor = remember(coverColorBook.id, coverColorBook.coverPath, coverColorTick) {
        CoverAssetCache.getExtractedCoverColor(coverColorBook)
    }
    LaunchedEffect(coverColorBook.id, coverColorBook.coverPath, rawCoverColor == null) {
        if (rawCoverColor == null && !coverColorBook.coverPath.isNullOrBlank()) {
            CoverAssetCache.ensureColorLoaded(coverColorBook)
        }
    }
    val chromaticCoverAccent = remember(rawCoverColor, isLight) {
        resolveCoverShelfAccent(rawCoverColor = rawCoverColor, isLight = isLight)
    }
    val accentOnGlass = if (isLight) {
        lerpColor(palette.accentText, Color.Black, 0.20f)
    } else {
        lerpColor(palette.accentText, Color.White, 0.10f)
    }
    val rowAccent = chromaticCoverAccent ?: accentOnGlass
    val mutedText = palette.text.copy(alpha = if (isLight) 0.44f else 0.46f)

    val authorClean = remember(block.author, leadBook.author, volumeCount) {
        val raw = if (volumeCount > 1) block.author else leadBook.author
        raw.trim().takeIf { it.isNotEmpty() && it != "未知" && it != "未知作者" }
    }
    val unreadSubLabel = remember(authorClean, leadBook.formatLabel) {
        when {
            authorClean != null && !authorClean.equals("本地 ${leadBook.formatLabel}", ignoreCase = true) -> authorClean
            else -> leadBook.formatLabel
        }
    }

    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val cardLayer: GraphicsLayer = rememberGraphicsLayer()
    val coverCoordsHolder = remember(leadBook.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val itemInteraction = remember { MutableInteractionSource() }
    val isHighlighted = isSelectionMode && (isSelected || isPartial)
    val selectProgress by animateFloatAsState(
        targetValue = if (isHighlighted) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "shelfBookGridSelectProgress",
    )
    val coverCorner = 10.dp
    val coverShape = remember { RoundedCornerShape(coverCorner) }
    val baseCoverRimColor = if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.17f)
    val coverRimColor = lerpColor(
        baseCoverRimColor,
        palette.accentText.copy(alpha = 0.88f),
        selectProgress.coerceIn(0f, 1f),
    )
    val glowCenterColor = chromaticCoverAccent ?: (if (isLight) Color(0xFF64748B) else Color(0xFF94A3B8))
    val glowPeakAlpha = when {
        chromaticCoverAccent != null && isLight -> 0.15f
        chromaticCoverAccent != null -> 0.21f
        isLight -> 0.08f
        else -> 0.10f
    }
    val stackBackFill = remember(chromaticCoverAccent, isLight) {
        val base = chromaticCoverAccent ?: if (isLight) Color(0xFF94A3B8) else Color(0xFF64748B)
        if (isLight) lerpColor(Color(0xFFE9EDF5), base, 0.24f) else lerpColor(Color(0xFF262B38), base, 0.34f)
    }
    val stackMidFill = remember(chromaticCoverAccent, isLight) {
        val base = chromaticCoverAccent ?: if (isLight) Color(0xFF94A3B8) else Color(0xFF64748B)
        if (isLight) lerpColor(Color(0xFFF3F6FC), base, 0.14f) else lerpColor(Color(0xFF343B4D), base, 0.40f)
    }
    val stackRimColor = if (isLight) {
        lerpColor(Color(0xFF334155), chromaticCoverAccent ?: Color(0xFF334155), 0.35f).copy(alpha = 0.38f)
    } else {
        lerpColor(Color.White, chromaticCoverAccent ?: Color.White, 0.32f).copy(alpha = 0.56f)
    }
    val cellMorphState = LocalHomeShelfMorphState.current

    Column(
        modifier = modifier
            .semantics {
                set(SemanticsProperties.Text, listOf(AnnotatedString(block.title)))
            }
            .combinedClickable(
                interactionSource = itemInteraction,
                indication = null,
                onClick = { onClick(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()) },
                onLongClick = onLongClick,
            ),
    ) {
        Spacer(modifier = Modifier.height(5.dp))

        val glowBitmap = remember { ShelfBookGlowBitmapCache.get() }
        val glowColorFilter = remember(glowCenterColor) { ColorFilter.tint(glowCenterColor) }
        remember { ShelfSpineEdgeFadeBitmapCache.get() }
        // 精装封面展台（局部微光 + 顶部多卷物理叠册 + 书脊压痕 + 多选勾选态）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .drawBehind {
                    val morphHidden = cellMorphState?.isActiveState?.value == true &&
                        block.key in cellMorphState.flyingTab1BlockKeys
                    if (morphHidden) return@drawBehind
                    val slotAlpha = if (volumeCount > 1) {
                        if (activeSeriesOverlayKeyState?.value == block.key) {
                            seriesSlotAlpha().coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                    } else {
                        heroSlotAlpha(leadBook.id).coerceIn(0f, 1f)
                    }
                    if (slotAlpha <= 0.002f) return@drawBehind
                    // 1. 克制局部封面微光底座（预烘焙单张纹理 + ColorFilter，零逐帧 Brush/Shader 分配）
                    if (!powerSave) {
                        val glowRadius = size.height * 0.64f
                        val glowCenter = Offset(size.width * 0.50f, size.height * 0.54f)
                        val peak = (glowPeakAlpha * slotAlpha).coerceIn(0f, 1f)
                        val diameterPx = (glowRadius * 2f).roundToInt().coerceAtLeast(1)
                        drawImage(
                            image = glowBitmap,
                            dstOffset = IntOffset(
                                (glowCenter.x - glowRadius).roundToInt(),
                                (glowCenter.y - glowRadius).roundToInt(),
                            ),
                            dstSize = IntSize(diameterPx, diameterPx),
                            alpha = peak,
                            colorFilter = glowColorFilter,
                        )
                    }
                    // 2. 多卷系列顶部物理叠册（在封面上方清晰探出两层内收书脊，无需卷数角标即可直观识别系列）
                    if (volumeCount > 1) {
                        val strokePx = 0.95.dp.toPx()
                        val rBack = 4.5.dp.toPx()
                        val rMid = 5.dp.toPx()
                        val insetBack = 8.dp.toPx()
                        val dyBack = (-6.2).dp.toPx()
                        val hStrip = 13.dp.toPx()
                        drawRoundRect(
                            color = stackBackFill.copy(alpha = 0.84f * slotAlpha),
                            topLeft = Offset(insetBack, dyBack),
                            size = Size((size.width - insetBack * 2f).coerceAtLeast(1f), hStrip),
                            cornerRadius = CornerRadius(rBack, rBack),
                        )
                        drawRoundRect(
                            color = stackRimColor.copy(alpha = stackRimColor.alpha * 0.78f * slotAlpha),
                            topLeft = Offset(insetBack, dyBack),
                            size = Size((size.width - insetBack * 2f).coerceAtLeast(1f), hStrip),
                            cornerRadius = CornerRadius(rBack, rBack),
                            style = Stroke(width = strokePx),
                        )
                        val insetMid = 4.dp.toPx()
                        val dyMid = (-3.2).dp.toPx()
                        drawRoundRect(
                            color = stackMidFill.copy(alpha = 0.96f * slotAlpha),
                            topLeft = Offset(insetMid, dyMid),
                            size = Size((size.width - insetMid * 2f).coerceAtLeast(1f), hStrip),
                            cornerRadius = CornerRadius(rMid, rMid),
                        )
                        drawRoundRect(
                            color = stackRimColor.copy(alpha = stackRimColor.alpha * slotAlpha),
                            topLeft = Offset(insetMid, dyMid),
                            size = Size((size.width - insetMid * 2f).coerceAtLeast(1f), hStrip),
                            cornerRadius = CornerRadius(rMid, rMid),
                            style = Stroke(width = strokePx),
                        )
                    }
                    // 3. 主封面预烘焙纯外缘柔影（与 ShelfSeriesModal / Hero [0.8] ShelfGrid3 100% 同源，根治九宫格快速退出阴影突变）
                    if (!powerSave) {
                        drawShelfLeadCoverRestingShadow(
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            cornerRadiusPx = coverCorner.toPx(),
                            isCompactList = false,
                            isLight = isLight,
                            alpha = slotAlpha,
                        )
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val morphHidden = cellMorphState?.isActiveState?.value == true &&
                            block.key in cellMorphState.flyingTab1BlockKeys
                        if (morphHidden) return@drawWithContent
                        val slotAlpha = if (volumeCount > 1) {
                            if (activeSeriesOverlayKeyState?.value == block.key) {
                                seriesSlotAlpha().coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                        } else {
                            heroSlotAlpha(leadBook.id).coerceIn(0f, 1f)
                        }
                        if (slotAlpha <= 0.002f) return@drawWithContent
                        if (slotAlpha >= 0.999f) {
                            this@drawWithContent.drawContent()
                            return@drawWithContent
                        }
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (wPx <= 0 || hPx <= 0) return@drawWithContent
                        cardLayer.record(size = IntSize(wPx, hPx)) {
                            this@drawWithContent.drawContent()
                        }
                        cardLayer.alpha = slotAlpha
                        drawLayer(cardLayer)
                    }
                    .clip(coverShape)
                    .border(
                        width = (0.7f + 0.8f * selectProgress).dp,
                        color = coverRimColor,
                        shape = coverShape,
                    ),
            ) {
                BookCover(
                    book = leadBook,
                    palette = palette,
                    width = 108.dp,
                    height = 148.dp,
                    cornerRadius = coverCorner,
                    modifier = Modifier
                        .fillMaxSize()
                        .onPlaced { coords ->
                            coverCoordsHolder[0] = coords
                            onCoverPlaced?.invoke(coords)
                        },
                )

                val selectionBadgeVis by animateFloatAsState(
                    targetValue = if (isSelectionMode) 1f else 0f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    label = "shelfBookGridSelectionBadgeVis",
                )
                if (selectionBadgeVis > 0.005f) {
                    val badgeFill = if (isLight) palette.primary else palette.accentText
                    val badgeScale = 0.72f + 0.28f * selectionBadgeVis
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(22.dp)
                            .graphicsLayer {
                                alpha = selectionBadgeVis
                                scaleX = badgeScale
                                scaleY = badgeScale
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.38f * (1f - selectProgress).coerceIn(0f, 1f)))
                                .border(
                                    width = 1.3.dp,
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
                                        val s = 0.65f + 0.35f * selectProgress
                                        scaleX = s
                                        scaleY = s
                                    }
                                    .clip(CircleShape)
                                    .background(badgeFill)
                                    .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 底部极简两行信息区（固定 31.5.dp，保障三列底边齐平且紧贴封面）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(31.5.dp)
                .padding(top = 4.5.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = com.squartor.reader.ui.glass.displayAppZh(
                    block.title,
                    com.squartor.reader.ui.glass.LocalReadingStyle.current.convertAppTraditionalToSimplified,
                ),
                color = palette.text,
                fontSize = 11.8.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.15).sp,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            val animatedProgressFraction by animateFloatAsState(
                targetValue = if (hasReadingProgress) progressFraction else 0f,
                animationSpec = if (powerSave) {
                    tween(durationMillis = 120)
                } else {
                    spring(dampingRatio = 0.86f, stiffness = 320f)
                },
                label = "shelfGridTileProgressFraction",
            )
            AnimatedContent(
                targetState = hasReadingProgress,
                transitionSpec = {
                    fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(durationMillis = 150, easing = FastOutSlowInEasing))
                },
                label = "shelfGridTileProgressMode",
            ) { showProgress ->
                if (showProgress) {
                    val trackColor = palette.text.copy(alpha = if (isLight) 0.10f else 0.14f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(2.6.dp)
                                .drawBehind {
                                    val r = size.height * 0.5f
                                    val radius = CornerRadius(r, r)
                                    drawRoundRect(color = trackColor, cornerRadius = radius)
                                    val frac = animatedProgressFraction.coerceIn(0f, 1f)
                                    if (frac > 0.001f) {
                                        val fillW = (size.width * frac).coerceAtLeast(size.height)
                                        drawRoundRect(
                                            color = rowAccent,
                                            size = Size(fillW.coerceAtMost(size.width), size.height),
                                            cornerRadius = radius,
                                        )
                                    }
                                },
                        )
                        Text(
                            text = "$progressPct%",
                            color = rowAccent,
                            fontSize = 9.5.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                    }
                } else {
                    Text(
                        text = unreadSubLabel,
                        color = mutedText,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

internal val TRAILING_EDITION_TAG_REGEX = Regex(
    """(?:\s*[(（【\[][^()（）【】\[\]]*(?:搬运版|台版?|文库|文庫|特典|精校|合集|DIGITAL|\d+)[^()（）【】\[\]]*[)）】\]])+\s*$""",
    RegexOption.IGNORE_CASE,
)

internal val FOLDER_RANGE_SUFFIX_REGEX = Regex(
    """(?:\s*[+\-_·・]?\s*(?:第?\s*\d+(?:\.\d+)?\s*[-~～+到至]\s*\d+(?:\.\d+)?|\+?if\s*\d+\s*[-~～]\s*\d+|全[集套册卷]|精校合集|合集|[卷册集完])$)+""",
    RegexOption.IGNORE_CASE,
)

internal val SERIES_SUFFIX_PATTERNS = listOf(
    Regex("""[\s\-_:：·.]*[(（\[]?\s*(?:第|卷|vol(?:ume)?\.?\s*)\s*[\d一二三四五六七八九十百千万零〇两]+(?:\.\d+)?\s*(?:卷|册|集|话|章|部)?\s*[)）\]]?\s*$""", RegexOption.IGNORE_CASE),
    Regex("""[\s\-_:：·.]*第?\s*[\d一二三四五六七八九十百千万零〇两]+(?:\.\d+)?\s*(?:卷|册|集)\s*(?:番外|外传|外傳|短篇|特典|if线|if線|bd|dvd).*$""", RegexOption.IGNORE_CASE),
    // Matches punctuation/CJK/Kana directly followed by decimal/int volume + optional arc/if subtitle (e.g. "示例作品！13 外传if 上", "示例作品！8.5卷", "サンプル2")
    Regex("""(?<=[\u4E00-\u9FFF\u3040-\u30FF！。？!\?\s\-_:：·.])\s*\d+(?:\.\d+)?\s*(?:卷|册|集)?(?:\s+(?:.*if.*|.*[上下中前后]|(?:番外|外传|外傳|短篇|特典|后日谈|後日談).*))?\s*$""", RegexOption.IGNORE_CASE),
    Regex("""[\s\-_:：·.]+(?:番外|外传|外傳|短篇|特典|if线|if線|后日谈|後日談).*$""", RegexOption.IGNORE_CASE),
    Regex("""[\s\-_:：·.]+[\d一二三四五六七八九十百千万零〇两]{1,4}\s*(?:[(（][^)）]*[)）])?\s*$""", RegexOption.IGNORE_CASE),
)

internal val VOLUME_EXTRACT_PATTERNS = listOf(
    Regex("""(?:第|卷|vol(?:ume)?\.?\s*)\s*([0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE),
    Regex("""([0-9]+(?:\.[0-9]+)?)\s*(?:卷|册|集)""", RegexOption.IGNORE_CASE),
    Regex("""(?:第|卷)\s*([一二三四五六七八九十百千万零〇两]+)\s*(?:卷|册|集)?"""),
    Regex("""([一二三四五六七八九十百千万零〇两]+)\s*(?:卷|册|集)\s*$"""),
    Regex("""(?<=[\u4E00-\u9FFF\u3040-\u30FF！。？!\?\s\-_:：·.])([0-9]{1,3}(?:\.[0-9]+)?)(?:\s+(?:.*if.*|.*[上下中前后]|(?:番外|外传|外傳|短篇|特典).*))?\s*$""", RegexOption.IGNORE_CASE),
)

internal fun normalizeFullwidthDigits(raw: String): String {
    var hasFullwidth = false
    for (ch in raw) {
        if (ch in '０'..'９' || ch == '．') {
            hasFullwidth = true
            break
        }
    }
    if (!hasFullwidth) return raw
    return buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                in '０'..'９' -> append(('0'.code + (ch.code - '０'.code)).toChar())
                '．' -> append('.')
                else -> append(ch)
            }
        }
    }
}

internal fun chineseDigitValue(ch: Char): Int = when (ch) {
    '零', '〇' -> 0
    '一', '壹' -> 1
    '二', '两', '兩', '贰', '貳' -> 2
    '三', '叁', '參' -> 3
    '四', '肆' -> 4
    '五', '伍' -> 5
    '六', '陆', '陸' -> 6
    '七', '柒' -> 7
    '八', '捌' -> 8
    '九', '玖' -> 9
    else -> -1
}

internal fun chineseUnitValue(ch: Char): Int = when (ch) {
    '十', '拾' -> 10
    '百', '佰' -> 100
    '千', '仟' -> 1000
    '万', '萬' -> 10000
    else -> -1
}

internal fun parseChineseInt(raw: String): Int? {
    if (raw.isEmpty()) return null
    raw.toIntOrNull()?.let { return it }
    var total = 0
    var current = 0
    var hasMatched = false
    for (ch in raw) {
        if (ch == '廿') {
            hasMatched = true
            total += 20
            current = 0
            continue
        }
        val d = chineseDigitValue(ch)
        if (d >= 0) {
            current = d
            hasMatched = true
            continue
        }
        val u = chineseUnitValue(ch)
        if (u > 0) {
            hasMatched = true
            val mult = if (current == 0) 1 else current
            total += mult * u
            current = 0
        }
    }
    total += current
    return if (hasMatched && total > 0) total else null
}

internal fun extractVolumeOrderKey(title: String): Double? {
    val cleaned = normalizeFullwidthDigits(cleanBookTitle(title))
        .replace(TRAILING_EDITION_TAG_REGEX, "")
        .trim()
    for (pattern in VOLUME_EXTRACT_PATTERNS) {
        val match = pattern.find(cleaned) ?: continue
        val group = match.groupValues.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: continue
        group.toDoubleOrNull()?.let { return it }
        parseChineseInt(group)?.let { return it.toDouble() }
    }
    return null
}

internal fun extractVolumeNumber(title: String): Int? =
    extractVolumeOrderKey(title)?.toInt()

internal val MULTI_SPACE_REGEX = Regex("""\s+""")
internal val SERIES_KEY_STRIP_REGEX = Regex("""[\s\-_·・:：,，.。!！?？\[\]【】()（）]+""")
internal val SIDE_STORY_MARKER_REGEX = Regex(
    """(?:番外|外传|外傳|短篇|特典|if线|if線|后日谈|後日談|限定版|广播剧|\b(?:bd|dvd|drama|ss|extra|spinoff)\b)""",
    RegexOption.IGNORE_CASE,
)

internal fun effectiveSeriesVolumeKey(title: String, groupNormalizedKey: String): Double? {
    extractVolumeOrderKey(title)?.let { return it }
    val cleanedNoTag = normalizeFullwidthDigits(cleanBookTitle(title))
        .replace(TRAILING_EDITION_TAG_REGEX, "")
        .trim()
    if (SIDE_STORY_MARKER_REGEX.containsMatchIn(cleanedNoTag)) return null
    val titleKey = normalizeSeriesKey(cleanedNoTag)
    return if (titleKey.isNotEmpty() && titleKey == groupNormalizedKey) 0.5 else null
}

internal fun normalizeSeriesBaseTitle(rawTitle: String): String {
    val cleaned = normalizeFullwidthDigits(cleanBookTitle(rawTitle))
        .replace('\u3000', ' ')
        .trim()
    var s = cleaned.replace(TRAILING_EDITION_TAG_REGEX, "").trim()
    for (regex in SERIES_SUFFIX_PATTERNS) {
        s = s.replace(regex, "").trim()
    }
    s = s.replace(MULTI_SPACE_REGEX, " ").trim()
    return s.ifEmpty { cleaned }
}

internal fun cleanFolderSeriesName(folderName: String): String {
    var s = normalizeFullwidthDigits(cleanBookTitle(folderName))
        .replace('\u3000', ' ')
        .trim()
    s = s.replace(TRAILING_EDITION_TAG_REGEX, "").trim()
    var prev: String
    do {
        prev = s
        s = s.replace(FOLDER_RANGE_SUFFIX_REGEX, "").trim()
    } while (s != prev && s.isNotEmpty())
    val base = normalizeSeriesBaseTitle(s)
    return base.ifEmpty { s }
}

internal fun normalizeSeriesKey(baseTitle: String): String =
    baseTitle.lowercase()
        .replace(SERIES_KEY_STRIP_REGEX, "")

fun buildShelfBookBlocks(books: List<BookEntry>): List<ShelfBookBlock> {
    if (books.isEmpty()) return emptyList()

    val groups = linkedMapOf<String, MutableList<BookEntry>>()
    val groupTitles = linkedMapOf<String, String>()
    val ungroupedBooks = mutableListOf<BookEntry>()
    val cleanTitleCache = HashMap<String, String>(books.size * 2)
    val volumeCache = HashMap<String, Double?>(books.size * 2)
    val bookNormalizedKeys = HashMap<String, String>(books.size * 2)

    fun cachedCleanTitle(book: BookEntry): String =
        cleanTitleCache.getOrPut(book.id) { cleanBookTitle(book.title) }

    fun cachedVolume(book: BookEntry): Double? =
        if (volumeCache.containsKey(book.id)) volumeCache[book.id]
        else effectiveSeriesVolumeKey(book.title, bookNormalizedKeys[book.id].orEmpty())
            .also { volumeCache[book.id] = it }

    for (book in books) {
        val rawOverride = book.seriesOverride?.trim()?.takeIf { it.isNotEmpty() }
        if (rawOverride == "__ungrouped__") {
            ungroupedBooks.add(book)
            continue
        }
        val baseTitle = if (rawOverride != null) {
            normalizeSeriesBaseTitle(rawOverride)
        } else {
            normalizeSeriesBaseTitle(book.title)
        }
        val normalizedKey = normalizeSeriesKey(baseTitle)
        bookNormalizedKeys[book.id] = normalizedKey
        val key = "series::$normalizedKey"
        groups.getOrPut(key) { mutableListOf() }.add(book)
        if (rawOverride != null && baseTitle == rawOverride) {
            groupTitles[key] = rawOverride
        } else {
            groupTitles.putIfAbsent(key, baseTitle)
        }
    }

    // Self-heal orphaned single-book stray folder `seriesOverride`s (e.g. from legacy folder re-imports):
    // if a book carries an explicit `seriesOverride` (not `__ungrouped__`) that forms a 1-book group,
    // AND its natural title series already exists in `groups`, reunite it back into its natural series.
    val orphanKeysToMerge = mutableListOf<Pair<String, String>>()
    for ((key, groupBooks) in groups) {
        if (groupBooks.size != 1) continue
        val sole = groupBooks.first()
        val rawOverride = sole.seriesOverride?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        if (rawOverride == "__ungrouped__") continue
        val naturalBase = normalizeSeriesBaseTitle(sole.title)
        val naturalNormKey = normalizeSeriesKey(naturalBase)
        val naturalGroupKey = "series::$naturalNormKey"
        if (naturalGroupKey != key && naturalNormKey.isNotEmpty() && groups.containsKey(naturalGroupKey)) {
            bookNormalizedKeys[sole.id] = naturalNormKey
            orphanKeysToMerge.add(key to naturalGroupKey)
        }
    }
    for ((orphanKey, targetKey) in orphanKeysToMerge) {
        val removed = groups.remove(orphanKey) ?: continue
        groups[targetKey]?.addAll(removed)
    }

    val comparator = Comparator<BookEntry> { a, b ->
        val ao = a.seriesOrder
        val bo = b.seriesOrder
        if (ao != null && bo != null && ao != bo) return@Comparator ao.compareTo(bo)
        if (ao != null || bo != null) return@Comparator if (ao != null) -1 else 1
        val av = cachedVolume(a)
        val bv = cachedVolume(b)
        if (av != null && bv != null && av != bv) return@Comparator av.compareTo(bv)
        if (av != null || bv != null) return@Comparator if (av != null) -1 else 1
        cachedCleanTitle(a).compareTo(cachedCleanTitle(b))
    }

    val blocks = mutableListOf<ShelfBookBlock>()

    for ((key, groupBooks) in groups) {
        if (groupBooks.size > 1 || groupBooks.first().seriesOverride != null) {
            val sorted = if (groupBooks.size > 1) groupBooks.sortedWith(comparator) else groupBooks
            val title = if (sorted.size > 1) {
                groupTitles[key] ?: normalizeSeriesBaseTitle(sorted.first().title)
            } else {
                cachedCleanTitle(sorted.first())
            }
            val author = sorted.firstOrNull { it.author.isNotBlank() }?.author ?: "未知作者"
            blocks.add(
                ShelfBookBlock(
                    key = key,
                    title = title,
                    author = author,
                    books = sorted,
                ),
            )
        } else {
            val single = groupBooks.first()
            blocks.add(
                ShelfBookBlock(
                    key = "single::${single.id}",
                    title = cachedCleanTitle(single),
                    author = single.author,
                    books = listOf(single),
                ),
            )
        }
    }

    for (single in ungroupedBooks) {
        blocks.add(
            ShelfBookBlock(
                key = "single::${single.id}",
                title = cachedCleanTitle(single),
                author = single.author,
                books = listOf(single),
            ),
        )
    }

    return blocks
}

internal fun refreshShelfBlocksIfStructureUnchanged(
    prevBooks: List<BookEntry>,
    newBooks: List<BookEntry>,
    prevBlocks: List<ShelfBookBlock>,
): List<ShelfBookBlock>? {
    if (prevBooks === newBooks) return prevBlocks
    if (prevBooks.size != newBooks.size) return null
    for (i in prevBooks.indices) {
        val a = prevBooks[i]
        val b = newBooks[i]
        if (a.id != b.id ||
            a.title != b.title ||
            a.author != b.author ||
            a.seriesOverride != b.seriesOverride ||
            a.seriesOrder != b.seriesOrder
        ) {
            return null
        }
    }
    if (newBooks.isEmpty()) return prevBlocks
    val byId = HashMap<String, BookEntry>(newBooks.size * 2)
    for (book in newBooks) {
        byId[book.id] = book
    }
    var anyBlockChanged = false
    val updated = ArrayList<ShelfBookBlock>(prevBlocks.size)
    for (block in prevBlocks) {
        var blockChanged = false
        for (oldBook in block.books) {
            if (byId[oldBook.id] != oldBook) {
                blockChanged = true
                break
            }
        }
        if (!blockChanged) {
            updated.add(block)
        } else {
            anyBlockChanged = true
            updated.add(
                block.copy(
                    books = block.books.map { oldBook -> byId[oldBook.id] ?: oldBook },
                ),
            )
        }
    }
    return if (anyBlockChanged) updated else prevBlocks
}
