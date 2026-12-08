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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
 * Standalone full-screen Apple iOS 26 Liquid Glass Comments Page (`zIndex = 90f` above Detail Page).
 * Opaque canvas (`palette.unifiedCanvasBackground`) with floating `vitroInteractiveCard` `[ ← ]` / `[ ↻ ]` orbs,
 * smooth horizontal slide transition, and ZERO background bleed-through!
 */
@Composable
internal fun OnlineComicCommentsFullScreenPage(
    visible: Boolean,
    onDismiss: () -> Unit,
    comicTitle: String,
    sourceKey: String,
    comicId: String,
    repo: VeneraSourceRepository,
    palette: AppPalette,
) {
    val host = LocalRootModalHost.current
    val readingStyle = LocalReadingStyle.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val powerSave = LocalPowerSaveMode.current
    val glassDarkTheme = !palette.isLight
    val token = remember { Any() }

    val slideProgress = remember { Animatable(if (visible) 1f else 0f) }
    var keepMounted by remember { mutableStateOf(visible) }

    LaunchedEffect(visible, powerSave) {
        if (visible) {
            keepMounted = true
            if (powerSave) {
                slideProgress.snapTo(1f)
            } else {
                slideProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f, visibilityThreshold = 0.001f),
                )
            }
        } else {
            if (powerSave) {
                slideProgress.snapTo(0f)
            } else {
                slideProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                )
            }
            keepMounted = false
        }
    }

    val shouldMount = visible || keepMounted

    if (host != null) {
        SideEffect {
            if (shouldMount) {
                host.upsert(
                    token = token,
                    zIndex = 90f,
                    readingStyle = readingStyle,
                    surfaceMaterial = surfaceMaterial,
                    powerSave = powerSave,
                    glassDarkTheme = glassDarkTheme,
                ) {
                    OnlineComicCommentsPageContent(
                        visible = visible,
                        slideProgress = slideProgress.value,
                        onDismiss = onDismiss,
                        comicTitle = comicTitle,
                        sourceKey = sourceKey,
                        comicId = comicId,
                        repo = repo,
                        palette = palette,
                    )
                }
            } else {
                host.remove(token)
            }
        }
        DisposableEffect(host, token) {
            onDispose { host.remove(token) }
        }
    } else if (shouldMount) {
        OnlineComicCommentsPageContent(
            visible = visible,
            slideProgress = slideProgress.value,
            onDismiss = onDismiss,
            comicTitle = comicTitle,
            sourceKey = sourceKey,
            comicId = comicId,
            repo = repo,
            palette = palette,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnlineComicCommentsPageContent(
    visible: Boolean,
    slideProgress: Float,
    onDismiss: () -> Unit,
    comicTitle: String,
    sourceKey: String,
    comicId: String,
    repo: VeneraSourceRepository,
    palette: AppPalette,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val useRealtimeBackdrop = surfaceMaterial.usesRealtimeBackdrop && !powerSave
    val commentsBackdrop = rememberGlassBackdrop()
    val effectiveBackdrop = if (useRealtimeBackdrop) commentsBackdrop else null
    val isDark = !palette.isLight
    val canvasBg = palette.unifiedCanvasBackground
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val dividerColor = palette.text.copy(alpha = if (isDark) 0.10f else 0.075f)

    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTop, cutoutTop)
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    BackHandler(enabled = visible) {
        onDismiss()
    }

    var loading by remember(sourceKey, comicId) { mutableStateOf(false) }
    var loadingMore by remember(sourceKey, comicId) { mutableStateOf(false) }
    var supported by remember(sourceKey, comicId) { mutableStateOf(true) }
    var errorMsg by remember(sourceKey, comicId) { mutableStateOf<String?>(null) }
    var loadMoreError by remember(sourceKey, comicId) { mutableStateOf<String?>(null) }
    var comments by remember(sourceKey, comicId) { mutableStateOf<List<VeneraComicComment>>(emptyList()) }
    var page by remember(sourceKey, comicId) { mutableIntStateOf(1) }
    var maxPage by remember(sourceKey, comicId) { mutableIntStateOf(1) }
    var loadedOnce by remember(sourceKey, comicId) { mutableStateOf(false) }

    fun fetchPage(targetPage: Int, append: Boolean) {
        if (append && (loading || loadingMore || targetPage <= page)) return
        if (append) {
            loadingMore = true
            loadMoreError = null
        } else {
            loading = true
            errorMsg = null
            loadMoreError = null
        }
        scope.launch {
            val res = repo.loadComicComments(sourceKey, comicId, page = targetPage)
            supported = res.supported
            if (res.error != null) {
                if (append) loadMoreError = res.error else errorMsg = res.error
            } else {
                if (append) {
                    val existing = comments.map { it.id }.toHashSet()
                    val added = res.comments.filter { it.id !in existing }
                    comments = comments + added
                    page = targetPage
                    maxPage = if (added.isEmpty()) targetPage else (res.maxPage ?: targetPage)
                } else {
                    comments = res.comments
                    page = targetPage
                    maxPage = res.maxPage ?: targetPage
                }
            }
            loadedOnce = true
            loading = false
            loadingMore = false
        }
    }

    LaunchedEffect(visible, sourceKey, comicId) {
        if (visible && !loadedOnce) {
            fetchPage(1, append = false)
        }
    }

    val p = slideProgress.coerceIn(0f, 1f)
    val topBarClearance = topInset + 10.dp + 44.dp + 12.dp
    val commentsListState = rememberLazyListState()
    LaunchedEffect(commentsListState, visible, page, maxPage, loading, loadingMore, loadMoreError, comments.size) {
        if (!visible || loading || loadingMore || loadMoreError != null || page >= maxPage || comments.isEmpty()) {
            return@LaunchedEffect
        }
        snapshotFlow {
            val info = commentsListState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible >= (total - 4).coerceAtLeast(0)
        }.collect { nearEnd ->
            if (nearEnd && !loading && !loadingMore && page < maxPage && loadMoreError == null) {
                fetchPage(page + 1, append = true)
            }
        }
    }
    val commentsScrolled by remember(commentsListState) {
        derivedStateOf {
            commentsListState.firstVisibleItemIndex > 0 || commentsListState.firstVisibleItemScrollOffset > 0
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = (1f - p) * size.width
                alpha = (p / 0.35f).coerceIn(0f, 1f)
            },
    ) {
        // Layer 1: Full-screen opaque canvas captured by commentsBackdrop (glassBackdrop BEFORE background!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (useRealtimeBackdrop) Modifier.glassBackdrop(commentsBackdrop) else Modifier)
                .background(canvasBg),
        ) {
            when {
                loading && comments.isEmpty() -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        CircularProgressIndicator(
                            color = accent,
                            strokeWidth = 2.4.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                !supported -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp),
                    ) {
                        Text(
                            text = "当前书源暂不支持评论",
                            color = palette.muted,
                            fontSize = 14.sp,
                        )
                    }
                }

                errorMsg != null && comments.isEmpty() -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 32.dp),
                    ) {
                        Text(
                            text = errorMsg ?: "评论加载失败",
                            color = palette.muted,
                            fontSize = 13.5.sp,
                            textAlign = TextAlign.Center,
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(36.dp)
                                .glassPressable(
                                    onClick = { fetchPage(1, append = false) },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    isDarkSurface = isDark,
                                )
                                .clip(CircleShape)
                                .background(accent.copy(alpha = if (isDark) 0.24f else 0.14f))
                                .padding(horizontal = 18.dp),
                        ) {
                            Text(
                                text = "重试",
                                color = accent,
                                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.sp, FontWeight.SemiBold),
                            )
                        }
                    }
                }

                comments.isEmpty() -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp),
                    ) {
                        Text(
                            text = "暂无评论",
                            color = palette.muted,
                            fontSize = 14.sp,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        state = commentsListState,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            top = topBarClearance,
                            bottom = navBottom + 64.dp,
                            start = 20.dp,
                            end = 20.dp,
                        ),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(
                            items = comments,
                            key = { idx, cm -> "${cm.id}_$idx" },
                        ) { idx, cm ->
                            val sheetAvatarUrl = cm.avatar?.trim().orEmpty()
                            val cachedSheetAvatar = remember(sourceKey, sheetAvatarUrl) {
                                if (sheetAvatarUrl.isNotEmpty()) repo.getCachedCoverBitmap(sourceKey, sheetAvatarUrl) else null
                            }
                            var loadedSheetAvatar by remember(sourceKey, sheetAvatarUrl) { mutableStateOf(cachedSheetAvatar) }
                            LaunchedEffect(sourceKey, sheetAvatarUrl) {
                                if (sheetAvatarUrl.isNotEmpty() && loadedSheetAvatar == null) {
                                    loadedSheetAvatar = repo.loadCoverBitmap(sourceKey, sheetAvatarUrl)
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 15.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = if (isDark) 0.26f else 0.15f)),
                                    ) {
                                        val bmp = loadedSheetAvatar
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
                                                color = if (palette.isLight) palette.accentText else palette.primarySoft,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                    Text(
                                        text = cm.userName,
                                        color = palette.text,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (!cm.time.isNullOrBlank()) {
                                        Text(
                                            text = formatComicCommentTime(cm.time),
                                            color = palette.muted,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(7.dp))
                                Text(
                                    text = cm.content,
                                    color = palette.text.copy(alpha = 0.92f),
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp,
                                    modifier = Modifier.padding(start = 40.dp),
                                )
                                val footerMeta = buildList {
                                    if (cm.score != null && cm.score > 0) add("♥ ${cm.score}")
                                    if (cm.replyCount != null && cm.replyCount > 0) add("${cm.replyCount} 条回复")
                                }.joinToString("  ·  ")
                                if (footerMeta.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = footerMeta,
                                        color = palette.muted,
                                        fontSize = 11.5.sp,
                                        modifier = Modifier.padding(start = 40.dp),
                                    )
                                }
                            }
                            if (idx < comments.lastIndex) {
                                HorizontalDivider(color = dividerColor)
                            }
                        }
                        if (page < maxPage) {
                            item(key = "load_more_comments") {
                                LaunchedEffect(page, loadingMore, loadMoreError) {
                                    if (!loadingMore && loadMoreError == null && page < maxPage) {
                                        fetchPage(page + 1, append = true)
                                    }
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                ) {
                                    if (loadMoreError != null && !loadingMore) {
                                        Text(
                                            text = "加载失败，轻点重试",
                                            color = if (palette.isLight) palette.accentText else palette.primarySoft,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier
                                                .clickable { fetchPage(page + 1, append = true) }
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
                                                color = palette.muted,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Soft top scroll feather veil behind floating header orbs (only when scrolled, 1:1 Shelf!)
            if (commentsScrolled) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(topBarClearance + 14.dp)
                        .background(
                            Brush.verticalGradient(
                                0.0f to canvasBg,
                                0.62f to canvasBg.copy(alpha = 0.90f),
                                1.0f to Color.Transparent,
                            ),
                        ),
                )
            }
        }

        // Layer 2: Floating Real Liquid Glass Top Bar (1:1 SettingsAboutSubPage & Detail Page Orbs!)
        val topOrbTint = if (palette.isLight) {
            Color.White.copy(alpha = 0.56f)
        } else {
            Color(0xFF1A1420).copy(alpha = 0.52f)
        }
        val topOrbIconTint = if (palette.isLight) Color(0xFF1D1721) else Color.White
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = topInset + 10.dp, start = 20.dp, end = 20.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "返回" }
                    .vitroInteractiveCard(
                        shape = CircleShape,
                        variant = Ios27GlassVariant.Chrome,
                        palette = palette,
                        style = readingStyle,
                        backdrop = effectiveBackdrop,
                        disableVitroBackdrop = effectiveBackdrop == null,
                        tintOverride = topOrbTint,
                        showFloatingCapsuleChrome = true,
                        verticalOnly = false,
                        maxPullDp = 14.dp,
                        pressScaleTarget = 1.12f,
                        onClick = onDismiss,
                    ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = topOrbIconTint,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = if (comments.isNotEmpty()) "评论 · ${comments.size}" else "评论",
                    color = palette.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (comicTitle.isNotBlank()) {
                    Text(
                        text = comicTitle,
                        color = palette.muted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Right balance spacer (keeps title optically dead-center, NO redundant refresh button!)
            Spacer(modifier = Modifier.size(44.dp))
        }
    }
}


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
    accent: Color,
    accentOnGlass: Color,
    isDark: Boolean,
    powerSave: Boolean,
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
                val baseBg = if (isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.055f)
                val shimmerHi = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.72f)
                val phaseState = if (powerSave) {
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
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OnlineComicShimmerBlock(
                                palette = palette,
                                shape = CircleShape,
                                sharedPhaseProvider = rowPhaseProvider,
                                animate = !powerSave,
                                baseColorOverride = baseBg,
                                highlightColorOverride = shimmerHi,
                                modifier = Modifier.size(28.dp),
                            )
                            OnlineComicShimmerBlock(
                                palette = palette,
                                shape = CircleShape,
                                sharedPhaseProvider = rowPhaseProvider,
                                animate = !powerSave,
                                baseColorOverride = baseBg,
                                highlightColorOverride = shimmerHi,
                                modifier = Modifier
                                    .width(96.dp)
                                    .height(13.dp),
                            )
                        }
                        OnlineComicShimmerBlock(
                            palette = palette,
                            shape = CircleShape,
                            sharedPhaseProvider = rowPhaseProvider,
                            animate = !powerSave,
                            baseColorOverride = baseBg,
                            highlightColorOverride = shimmerHi,
                            modifier = Modifier
                                .padding(start = 38.dp)
                                .fillMaxWidth(0.92f)
                                .height(13.dp),
                        )
                        OnlineComicShimmerBlock(
                            palette = palette,
                            shape = CircleShape,
                            sharedPhaseProvider = rowPhaseProvider,
                            animate = !powerSave,
                            baseColorOverride = baseBg,
                            highlightColorOverride = shimmerHi,
                            modifier = Modifier
                                .padding(start = 38.dp)
                                .fillMaxWidth(0.64f)
                                .height(13.dp),
                        )
                    }
                    if (idx < 2) {
                        HorizontalDivider(
                            color = dividerColor,
                            modifier = Modifier.padding(horizontal = 20.dp),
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
                        .padding(horizontal = 20.dp, vertical = 32.dp),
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
                                isDarkSurface = isDark,
                            )
                            .clip(CircleShape)
                            .background(accent.copy(alpha = if (isDark) 0.22f else 0.14f))
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(
                            text = "重试",
                            color = accentOnGlass,
                            fontSize = 12.5.sp,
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
                        .padding(horizontal = 20.dp, vertical = 36.dp),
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

/**
 * Single virtualized comment row rendered directly inside Detail's `LazyColumn`:
 * preserves full-width edge-to-edge highlight between dividers, lazy avatar fetch,
 * collapsible quote block, and off-screen-capable jump-to-parent scroll.
 */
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
) {
    val haptics = LocalHapticFeedback.current
    val quoteBoxBg = if (isDark) Color.White.copy(alpha = 0.055f) else Color.Black.copy(alpha = 0.042f)
    val quoteBarColor = accent.copy(alpha = if (isDark) 0.72f else 0.65f)
    val highlightTargetBg = accent.copy(alpha = if (isDark) 0.14f else 0.09f)
    val rowHighlightBg by animateColorAsState(
        targetValue = if (isHighlighted) highlightTargetBg else Color.Transparent,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "commentJumpHighlight",
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(rowHighlightBg)
                .padding(horizontal = 20.dp, vertical = 13.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val avatarUrl = cm.avatar?.trim().orEmpty()
                val useNovelAvatarRepo = novelRepo != null && !novelSourceUrl.isNullOrBlank()
                val cachedAvatar = remember(sourceKey, novelSourceUrl, avatarUrl, useNovelAvatarRepo) {
                    if (avatarUrl.isEmpty()) {
                        null
                    } else if (useNovelAvatarRepo) {
                        novelRepo!!.getCachedCoverBitmap(novelSourceUrl!!, avatarUrl)
                    } else {
                        repo.getCachedCoverBitmap(sourceKey, avatarUrl)
                    }
                }
                var loadedAvatar by remember(sourceKey, novelSourceUrl, avatarUrl, useNovelAvatarRepo) {
                    mutableStateOf(cachedAvatar)
                }
                LaunchedEffect(sourceKey, novelSourceUrl, avatarUrl, useNovelAvatarRepo) {
                    if (avatarUrl.isNotEmpty() && loadedAvatar == null) {
                        loadedAvatar = if (useNovelAvatarRepo) {
                            novelRepo!!.loadCoverBitmap(novelSourceUrl!!, avatarUrl)
                        } else {
                            repo.loadCoverBitmap(sourceKey, avatarUrl)
                        }
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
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
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Text(
                    text = cm.userName.displayAppZh(),
                    color = palette.text,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!cm.time.isNullOrBlank()) {
                    Text(
                        text = formatComicCommentTime(cm.time),
                        color = palette.muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            if (!parsed.quotedText.isNullOrBlank()) {
                val canJumpToParent = parentMatch != null && onJumpToParent != null
                var quoteExpanded by remember(cm.id, idx) { mutableStateOf(false) }
                var quoteHasOverflow by remember(cm.id, idx, parsed.quotedText) { mutableStateOf(false) }
                val jumpToParent: () -> Unit = {
                    if (canJumpToParent && parentMatch != null) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToParent?.invoke(parentMatch.index)
                    }
                }
                val canToggleQuote = quoteHasOverflow || quoteExpanded
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .padding(start = 38.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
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
                        .padding(start = 16.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                ) {
                    if (parentMatch != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "回复 ${parentMatch.userName.displayAppZh()}",
                                color = accentOnGlass.copy(alpha = 0.88f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "原评 ›",
                                color = palette.muted.copy(alpha = 0.76f),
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
                        text = parsed.quotedText.displayAppZh(),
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
                color = palette.text.copy(alpha = 0.90f),
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(start = 38.dp),
            )
            val footerMeta = buildList {
                if (cm.score != null && cm.score > 0) add("♥ ${cm.score}")
                if (cm.replyCount != null && cm.replyCount > 0) add("${cm.replyCount} 条回复")
            }.joinToString("  ·  ")
            if (footerMeta.isNotEmpty()) {
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = footerMeta,
                    color = palette.muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(start = 38.dp),
                )
            }
        }
        if (showBottomDivider) {
            HorizontalDivider(
                color = dividerColor,
                modifier = Modifier.padding(horizontal = 20.dp),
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
    onLoadMore: () -> Unit,
) {
    val latestOnLoadMore = rememberUpdatedState(onLoadMore)
    LaunchedEffect(loadingMore, loadMoreError) {
        if (!loadingMore && loadMoreError == null) {
            latestOnLoadMore.value()
        }
    }
    val mutedColor = palette?.muted ?: if (isDark) Color.White.copy(alpha = 0.56f) else Color.Black.copy(alpha = 0.48f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 16.dp),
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        when {
            loading && comments.isEmpty() -> {
                val baseBg = if (isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.055f)
                val shimmerHi = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.72f)
                val phaseState = if (powerSave) {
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
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OnlineComicShimmerBlock(
                                palette = palette,
                                shape = CircleShape,
                                sharedPhaseProvider = rowPhaseProvider,
                                animate = !powerSave,
                                baseColorOverride = baseBg,
                                highlightColorOverride = shimmerHi,
                                modifier = Modifier.size(28.dp),
                            )
                            OnlineComicShimmerBlock(
                                palette = palette,
                                shape = CircleShape,
                                sharedPhaseProvider = rowPhaseProvider,
                                animate = !powerSave,
                                baseColorOverride = baseBg,
                                highlightColorOverride = shimmerHi,
                                modifier = Modifier
                                    .width(96.dp)
                                    .height(13.dp),
                            )
                        }
                        OnlineComicShimmerBlock(
                            palette = palette,
                            shape = CircleShape,
                            sharedPhaseProvider = rowPhaseProvider,
                            animate = !powerSave,
                            baseColorOverride = baseBg,
                            highlightColorOverride = shimmerHi,
                            modifier = Modifier
                                .padding(start = 38.dp)
                                .fillMaxWidth(0.92f)
                                .height(13.dp),
                        )
                        OnlineComicShimmerBlock(
                            palette = palette,
                            shape = CircleShape,
                            sharedPhaseProvider = rowPhaseProvider,
                            animate = !powerSave,
                            baseColorOverride = baseBg,
                            highlightColorOverride = shimmerHi,
                            modifier = Modifier
                                .padding(start = 38.dp)
                                .fillMaxWidth(0.64f)
                                .height(13.dp),
                        )
                    }
                    if (idx < 2) {
                        HorizontalDivider(
                            color = dividerColor,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
            }

            errorMsg != null && comments.isEmpty() -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 32.dp),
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
                                isDarkSurface = isDark,
                            )
                            .clip(CircleShape)
                            .background(accent.copy(alpha = if (isDark) 0.22f else 0.14f))
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(
                            text = "重试",
                            color = accentOnGlass,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            comments.isEmpty() -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 36.dp),
                ) {
                    Text(
                        text = emptyLabel,
                        color = palette.muted,
                        fontSize = 13.5.sp,
                    )
                }
            }

            else -> {
                val haptics = LocalHapticFeedback.current
                val commentScope = rememberCoroutineScope()
                val parsedBodies = remember(comments) {
                    comments.map { parseQuotedCommentBody(it.content) }
                }
                val parentMatches = remember(comments, parsedBodies) {
                    comments.indices.map { idx ->
                        val q = parsedBodies[idx].quotedText
                        if (q != null) findQuotedParentComment(comments, parsedBodies, idx, q) else null
                    }
                }
                val bringIntoViewRequesters = remember(comments.size) {
                    List(comments.size) { BringIntoViewRequester() }
                }
                var highlightedIdx by remember(comments.size) { mutableIntStateOf(-1) }
                val quoteBoxBg = if (isDark) Color.White.copy(alpha = 0.055f) else Color.Black.copy(alpha = 0.042f)
                val quoteBarColor = accent.copy(alpha = if (isDark) 0.72f else 0.65f)
                val highlightTargetBg = accent.copy(alpha = if (isDark) 0.14f else 0.09f)

                comments.forEachIndexed { idx, cm ->
                    val parsed = parsedBodies[idx]
                    val parentMatch = parentMatches[idx]
                    val rowHighlightBg by animateColorAsState(
                        targetValue = if (highlightedIdx == idx) highlightTargetBg else Color.Transparent,
                        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                        label = "commentJumpHighlight",
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(bringIntoViewRequesters[idx])
                            .background(rowHighlightBg)
                            .padding(horizontal = 20.dp, vertical = 13.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val avatarUrl = cm.avatar?.trim().orEmpty()
                            val useNovelAvatarRepo = novelRepo != null && !novelSourceUrl.isNullOrBlank()
                            val cachedAvatar = remember(sourceKey, novelSourceUrl, avatarUrl, useNovelAvatarRepo) {
                                if (avatarUrl.isEmpty()) {
                                    null
                                } else if (useNovelAvatarRepo) {
                                    novelRepo!!.getCachedCoverBitmap(novelSourceUrl!!, avatarUrl)
                                } else {
                                    repo.getCachedCoverBitmap(sourceKey, avatarUrl)
                                }
                            }
                            var loadedAvatar by remember(sourceKey, novelSourceUrl, avatarUrl, useNovelAvatarRepo) {
                                mutableStateOf(cachedAvatar)
                            }
                            LaunchedEffect(sourceKey, novelSourceUrl, avatarUrl, useNovelAvatarRepo) {
                                if (avatarUrl.isNotEmpty() && loadedAvatar == null) {
                                    loadedAvatar = if (useNovelAvatarRepo) {
                                        novelRepo!!.loadCoverBitmap(novelSourceUrl!!, avatarUrl)
                                    } else {
                                        repo.loadCoverBitmap(sourceKey, avatarUrl)
                                    }
                                }
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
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
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Text(
                                text = cm.userName.displayAppZh(),
                                color = palette.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (!cm.time.isNullOrBlank()) {
                                Text(
                                    text = formatComicCommentTime(cm.time),
                                    color = palette.muted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        if (!parsed.quotedText.isNullOrBlank()) {
                            val canJumpToParent = parentMatch != null && parentMatch.index in bringIntoViewRequesters.indices
                            var quoteExpanded by remember(cm.id, idx) { mutableStateOf(false) }
                            var quoteHasOverflow by remember(cm.id, idx, parsed.quotedText) { mutableStateOf(false) }
                            val jumpToParent: () -> Unit = {
                                if (canJumpToParent && parentMatch != null) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val targetIdx = parentMatch.index
                                    commentScope.launch {
                                        highlightedIdx = targetIdx
                                        runCatching { bringIntoViewRequesters[targetIdx].bringIntoView() }
                                        kotlinx.coroutines.delay(1300L)
                                        if (highlightedIdx == targetIdx) highlightedIdx = -1
                                    }
                                }
                            }
                            val canToggleQuote = quoteHasOverflow || quoteExpanded
                            Column(
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .padding(start = 38.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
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
                                    .padding(start = 16.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                            ) {
                                if (parentMatch != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "回复 ${parentMatch.userName.displayAppZh()}",
                                            color = accentOnGlass.copy(alpha = 0.88f),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "原评 ›",
                                            color = palette.muted.copy(alpha = 0.76f),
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
                                    text = parsed.quotedText.displayAppZh(),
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
                            color = palette.text.copy(alpha = 0.90f),
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.padding(start = 38.dp),
                        )
                        val footerMeta = buildList {
                            if (cm.score != null && cm.score > 0) add("♥ ${cm.score}")
                            if (cm.replyCount != null && cm.replyCount > 0) add("${cm.replyCount} 条回复")
                        }.joinToString("  ·  ")
                        if (footerMeta.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = footerMeta,
                                color = palette.muted,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(start = 38.dp),
                            )
                        }
                    }
                    if (idx < comments.lastIndex) {
                        HorizontalDivider(
                            color = dividerColor,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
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

/**
 * Cleans ISO-8601 comment timestamps (e.g. `2026-03-13T02:27:33Z` -> `2026-03-13 02:27`).
 */
internal fun formatComicCommentTime(raw: String): String {
    val trimmed = raw.trim()
    val iso = Regex("""^(\d{4}-\d{2}-\d{2})T(\d{2}:\d{2})(?::\d{2})?(?:\.\d+)?(?:Z|[+-]\d{2}:?\d{2})?$""")
        .matchEntire(trimmed)
    if (iso != null) {
        return "${iso.groupValues[1]} ${iso.groupValues[2]}"
    }
    return trimmed
}

