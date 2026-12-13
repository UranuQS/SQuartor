package com.squartor.reader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraComicComment
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.displayAppZh
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Single virtualized comment row rendered directly inside Detail's `LazyColumn`:
 * preserves full-width edge-to-edge highlight between dividers, lazy avatar fetch,
 * collapsible quote block, and off-screen-capable jump-to-parent scroll.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun OnlineComicCommentRowItem(
    idx: Int,
    cm: VeneraComicComment,
    parsed: ParsedCommentBody,
    parentMatch: QuotedParentCommentMatch?,
    isHighlighted: Boolean,
    showBottomDivider: Boolean,
    sourceKey: String,
    repo: VeneraSourceRepository,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository? = null,
    novelSourceUrl: String? = null,
    palette: AppPalette,
    accent: Color,
    accentOnGlass: Color,
    isDark: Boolean,
    dividerColor: Color,
    onJumpToParent: ((Int) -> Unit)?,
    rowModifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val bubbleShape = remember {
        RoundedCornerShape(
            topStart = 5.dp,
            topEnd = 15.dp,
            bottomEnd = 15.dp,
            bottomStart = 15.dp,
        )
    }
    val bubbleBaseBg = if (isDark) Color.White.copy(alpha = 0.058f) else Color.Black.copy(alpha = 0.038f)
    val quoteBoxBg = if (isDark) Color.White.copy(alpha = 0.062f) else Color.Black.copy(alpha = 0.044f)
    val quoteBarColor = accent.copy(alpha = if (isDark) 0.74f else 0.68f)
    val highlightTargetBg = accent.copy(alpha = if (isDark) 0.16f else 0.10f)
    val bubbleBg by animateColorAsState(
        targetValue = if (isHighlighted) highlightTargetBg else bubbleBaseBg,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "commentJumpHighlight",
    )
    val authorTextColor = palette.text.copy(alpha = if (isDark) 0.78f else 0.72f)
    val formattedTime = remember(cm.time) {
        cm.time?.takeIf { it.isNotBlank() }?.let { formatComicCommentTime(it) }.orEmpty()
    }

    // Concentric with the 44.dp floating back / back-to-top orbs (start=20.dp, centerX=42.dp, right=64.dp):
    // 24.dp start + 18.dp avatar radius = 42.dp axis; avatar is vertically centered right between
    // username & timestamp, and the bubble column starts at 24+46 = 70.dp (6.dp clear of orbs).
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(rowModifier)
            .padding(start = 24.dp, end = 20.dp, top = 7.dp, bottom = 7.dp),
    ) {
        val avatarUrl = cm.avatar?.trim().orEmpty()
        val resolvedNovelRepo = novelRepo
        val resolvedNovelUrl = novelSourceUrl?.takeIf { it.isNotBlank() }
        val useNovelAvatarRepo = resolvedNovelRepo != null && resolvedNovelUrl != null
        val cachedAvatar = remember(sourceKey, resolvedNovelUrl, avatarUrl, useNovelAvatarRepo) {
            if (avatarUrl.isEmpty()) {
                null
            } else if (useNovelAvatarRepo) {
                resolvedNovelRepo.getCachedCoverBitmap(resolvedNovelUrl, avatarUrl)
            } else {
                repo.getCachedCoverBitmap(sourceKey, avatarUrl)
            }
        }
        var loadedAvatar by remember(sourceKey, resolvedNovelUrl, avatarUrl, useNovelAvatarRepo) {
            mutableStateOf(cachedAvatar)
        }
        LaunchedEffect(sourceKey, resolvedNovelUrl, avatarUrl, useNovelAvatarRepo) {
            if (avatarUrl.isNotEmpty() && loadedAvatar == null) {
                loadedAvatar = if (useNovelAvatarRepo) {
                    resolvedNovelRepo.loadCoverBitmap(resolvedNovelUrl, avatarUrl)
                } else {
                    repo.loadCoverBitmap(sourceKey, avatarUrl)
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (isDark) 0.24f else 0.14f)),
            ) {
                val bmp = loadedAvatar
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = cm.userName.trim().take(1).ifEmpty { "读" },
                        color = accentOnGlass,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 2.dp),
            ) {
                Text(
                    text = cm.userName.displayAppZh(),
                    color = authorTextColor,
                    fontSize = 13.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = androidx.compose.ui.text.TextStyle(
                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                    ),
                )
                if (formattedTime.isNotEmpty()) {
                    Text(
                        text = formattedTime,
                        color = palette.muted.copy(alpha = 0.84f),
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        style = androidx.compose.ui.text.TextStyle(
                            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 46.dp, top = 5.dp),
        ) {
            // Borderless soft-tinted speech bubble (Option C): shrink-wraps short remarks, expands for quoted replies.
            val quotedText = parsed.quotedText?.takeIf { it.isNotBlank() }
            Column(
                modifier = Modifier
                    .then(if (quotedText != null) Modifier.fillMaxWidth() else Modifier)
                    .clip(bubbleShape)
                    .background(bubbleBg)
                    .padding(horizontal = 13.dp, vertical = 9.dp),
            ) {
                if (quotedText != null) {
                    val jumpTarget = parentMatch
                    val jumpCallback = onJumpToParent
                    val canJumpToParent = jumpTarget != null && jumpCallback != null
                    var quoteExpanded by remember(cm.id, idx) { mutableStateOf(false) }
                    var quoteHasOverflow by remember(cm.id, idx, quotedText) { mutableStateOf(false) }
                    val jumpToParent: () -> Unit = {
                        if (jumpTarget != null && jumpCallback != null) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            jumpCallback(jumpTarget.index)
                        }
                    }
                    val canToggleQuote = quoteHasOverflow || quoteExpanded
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(quoteBoxBg)
                            .then(
                                when {
                                    canToggleQuote -> Modifier.clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        quoteExpanded = !quoteExpanded
                                    }
                                    canJumpToParent -> Modifier.clickable { jumpToParent() }
                                    else -> Modifier
                                },
                            )
                            .animateContentSize(
                                animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
                            )
                            .drawBehind {
                                val barW = 2.5.dp.toPx()
                                val padV = 7.dp.toPx()
                                val barH = (size.height - padV * 2f).coerceAtLeast(8.dp.toPx())
                                drawRoundRect(
                                    color = quoteBarColor,
                                    topLeft = Offset(7.dp.toPx(), (size.height - barH) * 0.5f),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f),
                                )
                            }
                            .padding(start = 15.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                    ) {
                        if (jumpTarget != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "回复 ${jumpTarget.userName.displayAppZh()}",
                                    color = accentOnGlass.copy(alpha = 0.88f),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "原评 ›",
                                    color = palette.muted.copy(alpha = 0.78f),
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .then(
                                            if (canJumpToParent) {
                                                Modifier.clickable { jumpToParent() }
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                )
                            }
                        }
                        Text(
                            text = quotedText.displayAppZh(),
                            color = palette.muted,
                            fontSize = 12.5.sp,
                            lineHeight = 17.5.sp,
                            maxLines = if (quoteExpanded) Int.MAX_VALUE else 2,
                            overflow = if (quoteExpanded) TextOverflow.Clip else TextOverflow.Ellipsis,
                            onTextLayout = { layoutResult ->
                                if (!quoteExpanded && layoutResult.hasVisualOverflow && !quoteHasOverflow) {
                                    quoteHasOverflow = true
                                }
                            },
                        )
                        if (canToggleQuote) {
                            Text(
                                text = if (quoteExpanded) "收起" else "展开全文",
                                color = accentOnGlass.copy(alpha = 0.78f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(top = 1.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Text(
                    text = parsed.replyBody.displayAppZh(),
                    color = palette.text,
                    fontSize = 14.8.sp,
                    lineHeight = 22.sp,
                )
            }

            val footerMeta = buildList {
                if (cm.score != null && cm.score > 0) add("♥ ${cm.score}")
                if (cm.replyCount != null && cm.replyCount > 0) add("${cm.replyCount} 条回复")
            }.joinToString("  ·  ")
            if (footerMeta.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = footerMeta,
                    color = palette.muted.copy(alpha = 0.85f),
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}

@Composable
internal fun OnlineComicCommentsLoadMoreFooter(
    loadingMore: Boolean,
    loadMoreError: String? = null,
    palette: AppPalette? = null,
    accent: Color,
    accentOnGlass: Color,
    isDark: Boolean,
    triggerKey: Any? = Unit,
    horizontalPadding: androidx.compose.ui.unit.Dp = 20.dp,
    topPadding: androidx.compose.ui.unit.Dp = 14.dp,
    bottomPadding: androidx.compose.ui.unit.Dp = 16.dp,
    onLoadMore: () -> Unit,
) {
    val latestOnLoadMore = rememberUpdatedState(onLoadMore)
    LaunchedEffect(triggerKey, loadingMore, loadMoreError) {
        if (!loadingMore && loadMoreError == null) {
            latestOnLoadMore.value()
        }
    }
    val mutedColor = palette?.muted ?: if (isDark) Color.White.copy(alpha = 0.56f) else Color.Black.copy(alpha = 0.48f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = horizontalPadding, end = horizontalPadding, top = topPadding, bottom = bottomPadding),
    ) {
        if (loadMoreError != null && !loadingMore) {
            Text(
                text = "加载失败，轻点重试",
                color = accentOnGlass,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clickable { latestOnLoadMore.value() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    color = accent,
                    strokeWidth = 1.8.dp,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "正在加载更多…",
                    color = mutedColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/**
 * Inline open-canvas `吐槽` tab rendered directly in the lower half of [OnlineComicDetailFullScreenContent].
 */
@Composable
internal fun OnlineComicInlineCommentsSection(
    sourceKey: String,
    repo: VeneraSourceRepository,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository? = null,
    novelSourceUrl: String? = null,
    comments: List<VeneraComicComment>,
    loading: Boolean,
    loadingMore: Boolean,
    errorMsg: String?,
    hasMore: Boolean,
    emptyLabel: String = "暂无吐槽",
    palette: AppPalette,
    accent: Color,
    accentOnGlass: Color,
    isDark: Boolean,
    powerSave: Boolean,
    dividerColor: Color,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
) {
    if (comments.isEmpty()) {
        OnlineComicCommentsNonListState(
            loading = loading,
            errorMsg = errorMsg,
            emptyLabel = emptyLabel,
            palette = palette,
            accent = accent,
            accentOnGlass = accentOnGlass,
            isDark = isDark,
            powerSave = powerSave,
            dividerColor = dividerColor,
            onRetry = onRetry,
        )
        return
    }

    val commentScope = rememberCoroutineScope()
    val analysis = rememberOnlineCommentThreadAnalysis(comments = comments, reverseComments = false)
    val bringIntoViewRequesters = remember(comments.size) {
        List(comments.size) { BringIntoViewRequester() }
    }
    var highlightedIdx by remember(comments.size) { mutableIntStateOf(-1) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        comments.forEachIndexed { idx, cm ->
            val parentMatch = analysis.parentMatches[idx]
            val canJumpToParent = parentMatch != null && parentMatch.index in bringIntoViewRequesters.indices
            OnlineComicCommentRowItem(
                idx = idx,
                cm = cm,
                parsed = analysis.parsedBodies[idx],
                parentMatch = parentMatch,
                isHighlighted = highlightedIdx == idx,
                showBottomDivider = idx < comments.lastIndex,
                sourceKey = sourceKey,
                repo = repo,
                novelRepo = novelRepo,
                novelSourceUrl = novelSourceUrl,
                palette = palette,
                accent = accent,
                accentOnGlass = accentOnGlass,
                isDark = isDark,
                dividerColor = dividerColor,
                rowModifier = Modifier.bringIntoViewRequester(bringIntoViewRequesters[idx]),
                onJumpToParent = if (canJumpToParent) {
                    { targetIdx ->
                        if (targetIdx in bringIntoViewRequesters.indices) {
                            commentScope.launch {
                                highlightedIdx = targetIdx
                                runCatching { bringIntoViewRequesters[targetIdx].bringIntoView() }
                                kotlinx.coroutines.delay(1300L)
                                if (highlightedIdx == targetIdx) highlightedIdx = -1
                            }
                        }
                    }
                } else {
                    null
                },
            )
        }
        if (hasMore) {
            OnlineComicCommentsLoadMoreFooter(
                loadingMore = loadingMore,
                palette = palette,
                accent = accent,
                accentOnGlass = accentOnGlass,
                isDark = isDark,
                onLoadMore = onLoadMore,
            )
        }
    }
}

internal data class ParsedCommentBody(
    val quotedText: String?,
    val replyBody: String,
)

internal data class QuotedParentCommentMatch(
    val index: Int,
    val userName: String,
)

/**
 * Splits leading markdown-style `> quoted text` lines from a reply comment body (e.g. ESJ Zone
 * replies) into a structured quote block + main reply body.
 */
internal fun parseQuotedCommentBody(rawContent: String): ParsedCommentBody {
    val trimmed = rawContent.trim()
    if (trimmed.isEmpty()) return ParsedCommentBody(null, "")
    val lines = trimmed.lines()
    val quoteLines = ArrayList<String>()
    var idx = 0
    while (idx < lines.size) {
        val line = lines[idx].trim()
        if (line.startsWith(">") || line.startsWith("＞")) {
            val cleaned = line.trimStart('>', '＞', ' ', '\t').trim()
            if (cleaned.isNotEmpty()) quoteLines.add(cleaned)
            idx++
        } else if (line.isEmpty() && quoteLines.isNotEmpty()) {
            idx++
        } else {
            break
        }
    }
    if (quoteLines.isEmpty()) return ParsedCommentBody(null, trimmed)
    val reply = lines.drop(idx).joinToString("\n").trim()
    return if (reply.isNotEmpty()) {
        ParsedCommentBody(quotedText = quoteLines.joinToString(" "), replyBody = reply)
    } else {
        ParsedCommentBody(quotedText = null, replyBody = quoteLines.joinToString("\n"))
    }
}

internal fun findQuotedParentComment(
    comments: List<VeneraComicComment>,
    parsedBodies: List<ParsedCommentBody>,
    currentIdx: Int,
    quotedText: String,
): QuotedParentCommentMatch? {
    fun normalizeForMatch(raw: String): String {
        val noSpace = raw.replace(Regex("[\\s\\u3000\\u200B-\\u200D\\uFEFF]+"), "").lowercase()
        return com.squartor.reader.data.TraditionalSimplifiedConverter.toSimplified(noSpace)
    }
    val compactQ = normalizeForMatch(quotedText)
    if (compactQ.length < 2) return null
    val compactQPrefix = compactQ.take(36)
    // Prefer an exact/containment match among other comments (searching nearby earlier comments first).
    val candidateIndices = buildList {
        for (i in currentIdx - 1 downTo 0) add(i)
        for (i in currentIdx + 1 until comments.size) add(i)
    }
    var substringFallback: QuotedParentCommentMatch? = null
    for (i in candidateIndices) {
        val bodyCompact = normalizeForMatch(parsedBodies[i].replyBody)
        if (bodyCompact.isEmpty()) continue
        if (bodyCompact == compactQ) {
            return QuotedParentCommentMatch(index = i, userName = comments[i].userName)
        }
        if (substringFallback == null &&
            bodyCompact.length >= 3 &&
            (bodyCompact.contains(compactQPrefix) || compactQ.contains(bodyCompact.take(36)))
        ) {
            substringFallback = QuotedParentCommentMatch(index = i, userName = comments[i].userName)
        }
    }
    return substringFallback
}

private val COMMENT_MONTH_MAP = mapOf(
    "jan" to "01", "january" to "01",
    "feb" to "02", "february" to "02",
    "mar" to "03", "march" to "03",
    "apr" to "04", "april" to "04",
    "may" to "05",
    "jun" to "06", "june" to "06",
    "jul" to "07", "july" to "07",
    "aug" to "08", "august" to "08",
    "sep" to "09", "sept" to "09", "september" to "09",
    "oct" to "10", "october" to "10",
    "nov" to "11", "november" to "11",
    "dec" to "12", "december" to "12",
)

private val ISO_COMMENT_TIME_REGEX =
    Regex("""^(\d{4}-\d{2}-\d{2})T(\d{2}:\d{2})(?::\d{2})?(?:\.\d+)?(?:Z|[+-]\d{2}:?\d{2})?$""")

private val ENG_MDY_COMMENT_TIME_REGEX =
    Regex("""^([A-Za-z]{3,9})\.?\s+(\d{1,2}),?\s+(\d{4})(?:\s+(\d{1,2}:\d{2})(?::\d{2})?)?$""")

private val ENG_DMY_COMMENT_TIME_REGEX =
    Regex("""^(\d{1,2})\s+([A-Za-z]{3,9})\.?,?\s+(\d{4})(?:\s+(\d{1,2}:\d{2})(?::\d{2})?)?$""")

private val SLASH_YMD_COMMENT_TIME_REGEX =
    Regex("""^(\d{4})/(\d{1,2})/(\d{1,2})(?:\s+(\d{1,2}:\d{2})(?::\d{2})?)?$""")

/**
 * Normalizes comment timestamps into clean ISO-like date strings (e.g. `Aug 29, 2026` -> `2026-08-29`,
 * `2026-03-13T02:27:33Z` -> `2026-03-13 02:27`).
 */
internal fun formatComicCommentTime(raw: String): String {
    val trimmed = raw.trim()
    ISO_COMMENT_TIME_REGEX.matchEntire(trimmed)?.let { m ->
        return "${m.groupValues[1]} ${m.groupValues[2]}"
    }
    ENG_MDY_COMMENT_TIME_REGEX.matchEntire(trimmed)?.let { m ->
        val month = COMMENT_MONTH_MAP[m.groupValues[1].lowercase()]
        if (month != null) {
            val day = m.groupValues[2].padStart(2, '0')
            val year = m.groupValues[3]
            val hm = m.groupValues[4]
            return if (hm.isNotEmpty()) "$year-$month-$day $hm" else "$year-$month-$day"
        }
    }
    ENG_DMY_COMMENT_TIME_REGEX.matchEntire(trimmed)?.let { m ->
        val month = COMMENT_MONTH_MAP[m.groupValues[2].lowercase()]
        if (month != null) {
            val day = m.groupValues[1].padStart(2, '0')
            val year = m.groupValues[3]
            val hm = m.groupValues[4]
            return if (hm.isNotEmpty()) "$year-$month-$day $hm" else "$year-$month-$day"
        }
    }
    SLASH_YMD_COMMENT_TIME_REGEX.matchEntire(trimmed)?.let { m ->
        val year = m.groupValues[1]
        val month = m.groupValues[2].padStart(2, '0')
        val day = m.groupValues[3].padStart(2, '0')
        val hm = m.groupValues[4]
        return if (hm.isNotEmpty()) "$year-$month-$day $hm" else "$year-$month-$day"
    }
    return trimmed
}
