package com.squartor.reader.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraComicComment
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.isRobolectricRuntime

internal data class OnlineCommentThreadAnalysis(
    val displayedComments: List<VeneraComicComment>,
    val parsedBodies: List<ParsedCommentBody>,
    val parentMatches: List<QuotedParentCommentMatch?>,
)

@Composable
internal fun rememberOnlineCommentThreadAnalysis(
    comments: List<VeneraComicComment>,
    reverseComments: Boolean,
): OnlineCommentThreadAnalysis {
    val displayedComments = remember(comments, reverseComments) {
        if (reverseComments) comments.asReversed() else comments
    }
    val parsedBodies = remember(displayedComments) {
        displayedComments.map { parseQuotedCommentBody(it.content) }
    }
    val parentMatches = remember(displayedComments, parsedBodies) {
        displayedComments.indices.map { idx ->
            val q = parsedBodies[idx].quotedText
            if (q != null) findQuotedParentComment(displayedComments, parsedBodies, idx, q) else null
        }
    }
    return remember(displayedComments, parsedBodies, parentMatches) {
        OnlineCommentThreadAnalysis(
            displayedComments = displayedComments,
            parsedBodies = parsedBodies,
            parentMatches = parentMatches,
        )
    }
}

@Composable
internal fun OnlineComicCommentsNonListState(
    loading: Boolean,
    errorMsg: String?,
    emptyLabel: String,
    palette: AppPalette,
    @Suppress("UNUSED_PARAMETER") accent: Color,
    @Suppress("UNUSED_PARAMETER") accentOnGlass: Color,
    isDark: Boolean,
    dividerColor: Color,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        when {
            loading -> {
                val isRobolectric = remember { isRobolectricRuntime() }
                val baseBg = if (isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.055f)
                val shimmerHi = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.72f)
                val phaseState = if (isRobolectric) {
                    null
                } else {
                    val infinite = rememberInfiniteTransition(label = "commentsShimmer")
                    infinite.animateFloat(
                        initialValue = -0.6f,
                        targetValue = 1.6f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1280, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart,
                        ),
                        label = "commentsShimmerPhase",
                    )
                }
                repeat(3) { idx ->
                    val rowStagger = idx * 0.10f
                    val rowPhaseProvider: (() -> Float)? = phaseState?.let { st ->
                        remember(st, rowStagger) { { st.value - rowStagger } }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 16.dp, top = 7.dp, bottom = 7.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OnlineComicShimmerBlock(
                                palette = palette,
                                shape = CircleShape,
                                sharedPhaseProvider = rowPhaseProvider,
                                animate = !isRobolectric,
                                baseColorOverride = baseBg,
                                highlightColorOverride = shimmerHi,
                                modifier = Modifier.size(36.dp),
                            )
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                OnlineComicShimmerBlock(
                                    palette = palette,
                                    shape = CircleShape,
                                    sharedPhaseProvider = rowPhaseProvider,
                                    animate = !isRobolectric,
                                    baseColorOverride = baseBg,
                                    highlightColorOverride = shimmerHi,
                                    modifier = Modifier
                                        .width(92.dp)
                                        .height(13.dp),
                                )
                                OnlineComicShimmerBlock(
                                    palette = palette,
                                    shape = CircleShape,
                                    sharedPhaseProvider = rowPhaseProvider,
                                    animate = !isRobolectric,
                                    baseColorOverride = baseBg,
                                    highlightColorOverride = shimmerHi,
                                    modifier = Modifier
                                        .width(64.dp)
                                        .height(10.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OnlineComicShimmerBlock(
                            palette = palette,
                            shape = RoundedCornerShape(
                                topStart = 5.dp,
                                topEnd = 15.dp,
                                bottomEnd = 15.dp,
                                bottomStart = 15.dp,
                            ),
                            sharedPhaseProvider = rowPhaseProvider,
                            animate = !isRobolectric,
                            baseColorOverride = baseBg,
                            highlightColorOverride = shimmerHi,
                            modifier = Modifier
                                .padding(start = 46.dp)
                                .fillMaxWidth(if (idx % 2 == 0) 0.86f else 0.64f)
                                .height(42.dp),
                        )
                    }
                }
            }

            errorMsg != null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 32.dp),
                ) {
                    Text(
                        text = errorMsg,
                        color = palette.muted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(34.dp)
                            .glassPressable(
                                onClick = onRetry,
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = true,
                            )
                            .clip(CircleShape)
                            .background(com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(palette, isDark))
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(
                            text = "重试",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            else -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 36.dp),
                ) {
                    Text(
                        text = emptyLabel,
                        color = palette.muted,
                        fontSize = 13.5.sp,
                    )
                }
            }
        }
    }
}
