package com.squartor.reader.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.squartor.reader.HERO_GEOMETRY_SIZE
import com.squartor.reader.HERO_PREBAKED_SHADOW_SPREAD_MULTIPLIER
import com.squartor.reader.HeroBackdropPrebakedShadowLayer
import com.squartor.reader.HeroDynamicCoverRectShape
import com.squartor.reader.HeroFrameGeometry
import com.squartor.reader.HeroGeo
import com.squartor.reader.HeroMotionSpec
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.computeHeroCardSize
import com.squartor.reader.computeHeroCoverBoxFrameState
import com.squartor.reader.computeNonSeamlessHeroCoverAlpha
import com.squartor.reader.computeNonSeamlessLoadingAwareCoverAlpha
import com.squartor.reader.computeNonSeamlessReaderContentAlpha
import com.squartor.reader.heroFlightLerpFloat
import com.squartor.reader.heroFlightSmoothstep01
import com.squartor.reader.resolveHeroShadowVisibility
import com.squartor.reader.resolveHeroSlotShadowConfig
import com.squartor.reader.toPreUploadedHardwareOrSelf
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.comic.VeneraComicChapter
import com.squartor.reader.comic.VeneraComicComment
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.toSoftwareReadableOrSelf
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootModalHost
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Scheme A: 3×4 Chapter Pill Shimmer Skeleton matching the exact `41.dp` / `13.dp`-radius chapter pill grid.
 */
@Composable
internal fun OnlineComicChapterShimmerGrid(
    isDark: Boolean,
    powerSave: Boolean,
    animateShimmer: Boolean = !powerSave,
) {
    val baseBg = if (isDark) Color.White.copy(alpha = 0.065f) else Color.Black.copy(alpha = 0.055f)
    val rimColor = if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)
    val shimmerHi = if (isDark) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.72f)
    // Read animated phase ONLY inside drawBehind (never in composition) and pause during Hero flight
    // so Vitro detailBackdrop is NEVER invalidated at 144Hz while the card is expanding!
    val phaseState = if (!animateShimmer || powerSave) {
        null
    } else {
        val infinite = rememberInfiniteTransition(label = "chapterPillShimmer")
        infinite.animateFloat(
            initialValue = -0.6f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1280, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "chapterPillShimmerPhase",
        )
    }
    val pillShape = remember { RoundedCornerShape(13.dp) }
    Column(
        verticalArrangement = Arrangement.spacedBy(9.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
    ) {
        repeat(4) { rowIdx ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                repeat(3) { colIdx ->
                    val staggerShift = (rowIdx * 0.08f + colIdx * 0.12f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(41.dp)
                            .clip(pillShape)
                            .drawBehind {
                                drawRect(baseBg)
                                val p = phaseState?.value
                                if (p != null) {
                                    val w = size.width.coerceAtLeast(1f)
                                    val sx = w * (p - staggerShift) - w * 0.5f
                                    drawRect(
                                        brush = Brush.linearGradient(
                                            colors = listOf(Color.Transparent, shimmerHi, Color.Transparent),
                                            start = Offset(sx, 0f),
                                            end = Offset(sx + w, size.height),
                                        ),
                                    )
                                }
                            }
                            .border(0.65.dp, rimColor, pillShape),
                    )
                }
            }
        }
    }
}


/**
 * Frameless Light Novel directory chapter row reused across both the AnimatedVisibility
 * curtain slice (first 24 chapters) and virtualized tail items for mega-volumes.
 */
@Composable
internal fun OnlineNovelDirectoryChapterRow(
    chapter: com.squartor.reader.novel.OnlineNovelChapter,
    readableIdx: Int,
    isCurrent: Boolean,
    isDark: Boolean,
    palette: AppPalette,
    accentOnGlass: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val titleColor = if (isCurrent) {
        accentOnGlass
    } else {
        androidx.compose.ui.graphics.lerp(
            palette.text,
            accentOnGlass,
            if (isDark) 0.34f else 0.18f,
        )
    }
    val cleanUpdateTime = remember(chapter.updateTime, chapter.title) {
        val rawUpd = chapter.updateTime?.trim().orEmpty()
        if (rawUpd.isEmpty()) {
            ""
        } else if (rawUpd.startsWith(chapter.title.trim())) {
            rawUpd.removePrefix(chapter.title.trim())
                .trimStart(' ', '-', '·', '—', '–', '|', ':', '：')
                .trim()
        } else {
            rawUpd
        }
    }
    val subMeta = buildString {
        append("[$readableIdx]")
        if (isCurrent) append(" 上次读到")
        if (cleanUpdateTime.isNotEmpty()) {
            append(" · ")
            append(cleanUpdateTime.displayAppZh())
        }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentOnGlass),
                )
            }
            Text(
                text = chapter.title.displayAppZh(),
                color = titleColor,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = subMeta,
            color = if (isCurrent) accentOnGlass.copy(alpha = 0.72f) else palette.muted.copy(alpha = 0.78f),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = if (isCurrent) 13.dp else 0.dp),
        )
    }
}

/**
 * Clean single-column volume/chapter row shimmer skeleton shown while Light Novel chapters are
 * loading — unified 1:1 with [OnlineComicShimmerBlock] diagonal frosted sweep (1280ms LinearEasing,
 * single shared transition, paused during Hero open flight for zero backdrop invalidation).
 */
@Composable
internal fun OnlineNovelDirectoryShimmerList(
    palette: AppPalette,
    dividerColor: Color,
    powerSave: Boolean = false,
    animateShimmer: Boolean = !powerSave,
) {
    val isDark = !palette.isLight
    val barBg = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.065f)
    val subBg = if (isDark) Color.White.copy(alpha = 0.055f) else Color.Black.copy(alpha = 0.045f)
    val shimmerHi = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.72f)
    val activeAnimate = animateShimmer && !powerSave
    val phaseState = if (!activeAnimate) {
        null
    } else {
        val infinite = rememberInfiniteTransition(label = "novelDirShimmer")
        infinite.animateFloat(
            initialValue = -0.6f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1280, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "novelDirShimmerPhase",
        )
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        repeat(4) { idx ->
            val rowStagger = idx * 0.09f
            val rowPhaseProvider: (() -> Float)? = phaseState?.let { st ->
                remember(st, rowStagger) { { st.value - rowStagger } }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                OnlineComicShimmerBlock(
                    palette = palette,
                    shape = RoundedCornerShape(6.dp),
                    sharedPhaseProvider = rowPhaseProvider,
                    animate = activeAnimate,
                    baseColorOverride = barBg,
                    highlightColorOverride = shimmerHi,
                    modifier = Modifier
                        .fillMaxWidth(if (idx % 2 == 0) 0.56f else 0.44f)
                        .height(15.dp),
                )
                OnlineComicShimmerBlock(
                    palette = palette,
                    shape = RoundedCornerShape(5.dp),
                    sharedPhaseProvider = rowPhaseProvider,
                    animate = activeAnimate,
                    baseColorOverride = subBg,
                    highlightColorOverride = shimmerHi,
                    modifier = Modifier
                        .width(64.dp)
                        .height(11.dp),
                )
            }
            if (idx < 3) {
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = dividerColor,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
    }
}

/**
 * Lightweight 1:1 visual replica of [OnlineNovelTextOnlyListRow] rendered inside the solid-boundary
 * vertical-stretch curtain during coverless Light Novel open/close morphs so ONLY the inner content
 * crossfades cleanly while the top & bottom boundary lines stay 100% solid.
 */
@Composable
internal fun OnlineNovelTextOnlyRowPreview(
    summary: VeneraComicSummary,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary?,
    existingBook: BookEntry?,
    palette: AppPalette,
    showSourceBadge: Boolean = false,
    slotHeightDp: androidx.compose.ui.unit.Dp? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (slotHeightDp != null) Modifier.height(slotHeightDp) else Modifier)
            .padding(horizontal = 20.dp),
    ) {
        OnlineNovelTextOnlyRowBody(
            comic = summary,
            novelSummary = novelSummary,
            existingBook = existingBook,
            showSourceBadge = showSourceBadge,
            palette = palette,
            compactSlot = slotHeightDp != null,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(vertical = if (slotHeightDp != null) 8.dp else 13.dp),
        )
    }
}

