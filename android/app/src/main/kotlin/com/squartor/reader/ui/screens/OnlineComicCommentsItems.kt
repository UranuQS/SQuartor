package com.squartor.reader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import kotlinx.coroutines.flow.first

internal data class CommentRepliesThreadState(
    val expanded: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val replies: List<VeneraComicComment> = emptyList(),
    val page: Int = 0,
    val maxPage: Int = 1,
)

/**
 * Single virtualized comment row rendered directly inside Detail's `LazyColumn`:
 * preserves full-width edge-to-edge highlight between dividers, lazy avatar fetch,
 * collapsible quote block, inline expandable nested reply thread (楼中楼),
 * and off-screen-capable jump-to-parent scroll.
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
    repliesThread: CommentRepliesThreadState? = null,
    onToggleReplies: (() -> Unit)? = null,
    onLoadMoreReplies: (() -> Unit)? = null,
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
    val highlightTargetBg = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.095f)
    val bubbleBg by animateColorAsState(
        targetValue = if (isHighlighted) highlightTargetBg else bubbleBaseBg,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "commentJumpHighlight",
    )
    val authorTextColor = palette.text.copy(alpha = if (isDark) 0.78f else 0.72f)
    val formattedTime = remember(cm.time) {
        cm.time?.takeIf { it.isNotBlank() }?.let { formatComicCommentTime(it) }.orEmpty()
    }

    // Concentric with the 44.dp floating back / back-to-top orbs (start=16.dp, centerX=38.dp, right=60.dp):
    // 20.dp start + 18.dp avatar radius = 38.dp axis; avatar is vertically centered right between
    // username & timestamp, and the bubble column starts at 20+46 = 66.dp (6.dp clear of orbs).
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(rowModifier)
            .padding(start = 20.dp, end = 16.dp, top = 7.dp, bottom = 7.dp),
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
                    .background(if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)),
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
                        color = palette.text.copy(alpha = 0.78f),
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
                            fontFeatureSettings = "tnum",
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
                            fontSize = 12.sp,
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
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                )
            }

            val hasScore = cm.score != null && cm.score > 0
            val replyCount = cm.replyCount?.takeIf { it > 0 } ?: 0
            val canExpandReplies = replyCount > 0 && onToggleReplies != null && cm.id.isNotBlank()
            val repliesExpanded = repliesThread?.expanded == true
            if (hasScore || replyCount > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = 4.dp),
                ) {
                    if (hasScore) {
                        Text(
                            text = "♥ ${cm.score}",
                            color = palette.muted.copy(alpha = 0.85f),
                            fontSize = 11.5.sp,
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                    if (hasScore && replyCount > 0) {
                        Text(
                            text = "·",
                            color = palette.muted.copy(alpha = 0.52f),
                            fontSize = 11.5.sp,
                        )
                    }
                    if (replyCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .then(
                                    if (canExpandReplies) {
                                        Modifier.clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleReplies.invoke()
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = if (repliesExpanded) "收起回复" else "$replyCount 条回复",
                                color = if (canExpandReplies) accentOnGlass.copy(alpha = 0.90f) else palette.muted.copy(alpha = 0.85f),
                                fontSize = 11.5.sp,
                                fontWeight = if (canExpandReplies) FontWeight.Medium else FontWeight.Normal,
                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                            )
                            if (canExpandReplies) {
                                Icon(
                                    imageVector = if (repliesExpanded) SquartorIcons.ChevronUp else SquartorIcons.ChevronDown,
                                    contentDescription = if (repliesExpanded) "收起回复" else "展开回复",
                                    tint = accentOnGlass.copy(alpha = 0.86f),
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (canExpandReplies) {
                val railColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                        ),
                ) {
                    if (repliesThread != null && repliesThread.expanded) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .drawBehind {
                                    val barW = 2.dp.toPx()
                                    drawRoundRect(
                                        color = railColor,
                                        topLeft = Offset(3.dp.toPx(), 2.dp.toPx()),
                                        size = Size(barW, (size.height - 4.dp.toPx()).coerceAtLeast(8.dp.toPx())),
                                        cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f),
                                    )
                                }
                                .padding(start = 13.dp, top = 2.dp, bottom = 2.dp),
                        ) {
                            when {
                                repliesThread.loading && repliesThread.replies.isEmpty() -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    ) {
                                        LiquidGlassActivityIndicator(
                                            color = accent,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = "正在加载回复…",
                                            color = palette.muted.copy(alpha = 0.84f),
                                            fontSize = 12.sp,
                                        )
                                    }
                                }
                                repliesThread.error != null && repliesThread.replies.isEmpty() -> {
                                    Text(
                                        text = "回复加载失败，轻点重试",
                                        color = accentOnGlass,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onLoadMoreReplies?.invoke()
                                            }
                                            .padding(vertical = 4.dp),
                                    )
                                }
                                repliesThread.replies.isEmpty() -> {
                                    Text(
                                        text = "暂无更多回复",
                                        color = palette.muted.copy(alpha = 0.78f),
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(vertical = 2.dp),
                                    )
                                }
                                else -> {
                                    repliesThread.replies.forEach { reply ->
                                        OnlineComicSubReplyItem(
                                            reply = reply,
                                            sourceKey = sourceKey,
                                            repo = repo,
                                            palette = palette,
                                            isDark = isDark,
                                            authorTextColor = authorTextColor,
                                            bubbleBg = bubbleBaseBg,
                                        )
                                    }
                                    val hasMoreReplies = repliesThread.page < repliesThread.maxPage
                                    if (repliesThread.loadingMore) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                                        ) {
                                            LiquidGlassActivityIndicator(
                                                color = accent,
                                                modifier = Modifier.size(12.dp),
                                            )
                                            Text(
                                                text = "正在加载更多回复…",
                                                color = palette.muted.copy(alpha = 0.82f),
                                                fontSize = 11.5.sp,
                                            )
                                        }
                                    } else if (repliesThread.error != null) {
                                        Text(
                                            text = "加载更多失败，轻点重试",
                                            color = accentOnGlass,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                ) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onLoadMoreReplies?.invoke()
                                                }
                                                .padding(vertical = 2.dp),
                                        )
                                    } else if (hasMoreReplies) {
                                        Text(
                                            text = "查看更多回复",
                                            color = accentOnGlass.copy(alpha = 0.90f),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                ) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onLoadMoreReplies?.invoke()
                                                }
                                                .padding(vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineComicSubReplyItem(
    reply: VeneraComicComment,
    sourceKey: String,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    isDark: Boolean,
    authorTextColor: Color,
    bubbleBg: Color,
) {
    val avatarUrl = reply.avatar?.trim().orEmpty()
    val cachedAvatar = remember(sourceKey, avatarUrl) {
        if (avatarUrl.isEmpty()) null else repo.getCachedCoverBitmap(sourceKey, avatarUrl)
    }
    var loadedAvatar by remember(sourceKey, avatarUrl) { mutableStateOf(cachedAvatar) }
    LaunchedEffect(sourceKey, avatarUrl) {
        if (avatarUrl.isNotEmpty() && loadedAvatar == null) {
            loadedAvatar = repo.loadCoverBitmap(sourceKey, avatarUrl)
        }
    }
    val formattedTime = remember(reply.time) {
        reply.time?.takeIf { it.isNotBlank() }?.let { formatComicCommentTime(it) }.orEmpty()
    }
    val subBubbleShape = remember {
        RoundedCornerShape(topStart = 4.dp, topEnd = 12.dp, bottomEnd = 12.dp, bottomStart = 12.dp)
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)),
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
                        text = reply.userName.trim().take(1).ifEmpty { "读" },
                        color = palette.text.copy(alpha = 0.78f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(
                text = reply.userName.displayAppZh(),
                color = authorTextColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (formattedTime.isNotEmpty()) {
                Text(
                    text = formattedTime,
                    color = palette.muted.copy(alpha = 0.76f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
        Box(
            modifier = Modifier
                .padding(start = 29.dp)
                .clip(subBubbleShape)
                .background(bubbleBg)
                .padding(horizontal = 11.dp, vertical = 7.dp),
        ) {
            Text(
                text = reply.content.displayAppZh(),
                color = palette.text,
                fontSize = 13.5.sp,
                lineHeight = 19.5.sp,
            )
        }
        if (reply.score != null && reply.score > 0) {
            Text(
                text = "♥ ${reply.score}",
                color = palette.muted.copy(alpha = 0.80f),
                fontSize = 10.5.sp,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.padding(start = 33.dp),
            )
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
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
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
                fontSize = 12.sp,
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
                LiquidGlassActivityIndicator(
                    color = accent,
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
