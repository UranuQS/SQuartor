package com.squartor.reader.ui.screens

import com.squartor.reader.computeUnifiedBottomDockRetreatAlpha
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorMotion
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.BottomMiniDockScrollEdgeFade
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassSegmentedDock
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.MINI_DOCK_HEIGHT
import com.squartor.reader.ui.glass.MINI_DOCK_PAD
import com.squartor.reader.ui.glass.computeMainDockBottomDp
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassSafeHorizontalEdgeFade
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.vitroInteractiveCard

/**
 * Lightweight state bridge connecting [OnlineComicDetailMainBody]'s lower tab pager and scroll
 * position to [OnlineDetailFloatingChromeOverlay]'s bottom floating tab switcher without
 * triggering per-frame composition on horizontal swipes or list scrolls.
 */
@Stable
internal class OnlineDetailLowerTabBridge {
    val showCommentsTabState = mutableStateOf(false)
    val tabHeaderOffScreenState = mutableStateOf(false)
    val activeTabState = mutableIntStateOf(0)
    var progressProvider: () -> Float = { 0f }
    var onSelectTab: ((Int) -> Unit)? = null
}

internal fun shouldMountDetailFloatingChrome(
    floatingChromeVis: Float,
    isPredictiveBackActive: Boolean,
    isClosing: Boolean,
    scrollChromeWantedWithoutHero: Boolean,
    threshold: Float = 0.004f,
): Boolean = floatingChromeVis > threshold ||
    (isPredictiveBackActive && !isClosing && scrollChromeWantedWithoutHero)

/**
 * Layer 2 Floating Real Liquid Glass Chrome for [OnlineComicDetailFullScreenContent]:
 * - Top-Left live Vitro Back Orb (live from Frame 0, zero material swap!)
 * - Center Collapsing Liquid Glass Title Pill
 * - Bottom-Left Floating Liquid Glass Back-to-Top Orb
 * - Bottom-Center Copied-Tag Toast Pill
 */
/**
 * Resolves a genuine HTTP(S) original webpage URL for an online comic or light novel purely from
 * source-provided metadata (zero hardcoded third-party domains). Returns `null` when the source
 * only exposes an opaque internal identifier without a real webpage URL.
 */
internal fun resolveOnlineDetailOriginalWebUrl(
    isLightNovel: Boolean,
    sourceKey: String,
    bookId: String,
    loadedDetailsUrl: String?,
    novelBookUrl: String?,
    resolvedNovelBaseUrl: String?,
    sourceBookWebUrl: String?,
    rewriteNovelUrl: ((String) -> String)? = null,
): String? {
    fun sanitizeHttpUrl(raw: String?): String? {
        val cleaned = com.squartor.reader.novel.LegadoRuleEngine
            .stripLegadoUrlOptions(raw.orEmpty())
            .trim()
        if (cleaned.isEmpty()) return null
        if (!(cleaned.startsWith("http://", ignoreCase = true) ||
                cleaned.startsWith("https://", ignoreCase = true))
        ) {
            return null
        }
        val host = cleaned.substringAfter("://", "").substringBefore('/').substringBefore('?').trim()
        return if (host.isNotEmpty() && !host.contains(' ')) cleaned else null
    }
    if (isLightNovel) {
        val rawCandidate = listOf(novelBookUrl, sourceBookWebUrl, loadedDetailsUrl, bookId)
            .firstNotNullOfOrNull { it?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?: return null
        val baseUrl = resolvedNovelBaseUrl?.trim()?.takeIf { it.isNotEmpty() } ?: sourceKey.trim()
        val resolved = com.squartor.reader.novel.LegadoRuleEngine.resolveUrl(baseUrl, rawCandidate)
        val rewritten = rewriteNovelUrl?.invoke(resolved) ?: resolved
        return sanitizeHttpUrl(rewritten) ?: sanitizeHttpUrl(resolved)
    }
    return sanitizeHttpUrl(loadedDetailsUrl)
        ?: sanitizeHttpUrl(sourceBookWebUrl)
        ?: sanitizeHttpUrl(bookId)
}

internal enum class OnlineDetailMoreActionKind {
    CopyTitle,
    CopyAuthor,
    CopyId,
    OpenOriginalWeb,
}

internal data class OnlineDetailMoreActionSpec(
    val kind: OnlineDetailMoreActionKind,
    val label: String,
    val copyValue: String? = null,
    val sectionBreakBefore: Boolean = false,
)

internal fun buildOnlineDetailMoreActionSpecs(
    displayTitle: String,
    displayAuthor: String,
    bookId: String,
    hasOriginalWebUrl: Boolean,
): List<OnlineDetailMoreActionSpec> = buildList {
    val cleanTitle = displayTitle.trim()
    if (cleanTitle.isNotEmpty()) {
        add(
            OnlineDetailMoreActionSpec(
                kind = OnlineDetailMoreActionKind.CopyTitle,
                label = "复制标题",
                copyValue = cleanTitle,
            ),
        )
    }
    val cleanAuthor = displayAuthor.trim()
    if (cleanAuthor.isNotEmpty() && cleanAuthor != "未知作者") {
        add(
            OnlineDetailMoreActionSpec(
                kind = OnlineDetailMoreActionKind.CopyAuthor,
                label = "复制作者",
                copyValue = cleanAuthor,
            ),
        )
    }
    val cleanId = bookId.trim()
    if (cleanId.isNotEmpty()) {
        add(
            OnlineDetailMoreActionSpec(
                kind = OnlineDetailMoreActionKind.CopyId,
                label = "复制 ID",
                copyValue = cleanId,
            ),
        )
    }
    if (hasOriginalWebUrl) {
        add(
            OnlineDetailMoreActionSpec(
                kind = OnlineDetailMoreActionKind.OpenOriginalWeb,
                label = "打开原网页",
                sectionBreakBefore = isNotEmpty(),
            ),
        )
    }
}

@Composable
internal fun BoxScope.OnlineDetailFloatingChromeOverlay(
    summaryKey: String,
    displayTitle: String,
    displayAuthor: String = "",
    bookId: String = "",
    topInset: Dp,
    navBottom: Dp,
    palette: AppPalette,
    effectiveDetailBackdrop: GlassSceneBackdrop?,
    suspendDetailGlass: Boolean,
    showCollapsedBarTitle: Boolean,
    isClosing: Boolean,
    isPredictiveBackActive: Boolean = false,
    heroProgressProvider: () -> Float,
    copiedTagToast: String?,
    onBackClick: () -> Unit,
    onBackToTopClick: () -> Unit,
    hasOriginalWebUrl: Boolean = false,
    onOpenOriginalWebUrl: (() -> Unit)? = null,
    onCopyDetailText: ((label: String, text: String) -> Unit)? = null,
    onMoreMenuOpened: (() -> Unit)? = null,
    isLightNovel: Boolean = false,
    lowerTabBridge: OnlineDetailLowerTabBridge? = null,
    canvasBg: Color = palette.background,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    var showMoreMenu by remember(summaryKey) { mutableStateOf(false) }
    var moreAnchorRect by remember(summaryKey) { mutableStateOf<Rect?>(null) }
    var moreMenuOrbVis by remember(summaryKey) { mutableFloatStateOf(1f) }
    if (isClosing && showMoreMenu) {
        showMoreMenu = false
    }
    val effectiveHasOriginalWebUrl = hasOriginalWebUrl && onOpenOriginalWebUrl != null
    val moreActionSpecs = remember(displayTitle, displayAuthor, bookId, effectiveHasOriginalWebUrl) {
        buildOnlineDetailMoreActionSpecs(
            displayTitle = displayTitle,
            displayAuthor = displayAuthor,
            bookId = bookId,
            hasOriginalWebUrl = effectiveHasOriginalWebUrl,
        )
    }
    val morePopoverItems = remember(
        moreActionSpecs,
        onOpenOriginalWebUrl,
        onCopyDetailText,
        context,
        haptics,
    ) {
        moreActionSpecs.map { spec ->
            val icon = when (spec.kind) {
                OnlineDetailMoreActionKind.CopyTitle -> SquartorIcons.ContentCopy
                OnlineDetailMoreActionKind.CopyAuthor -> SquartorIcons.Person
                OnlineDetailMoreActionKind.CopyId -> SquartorIcons.Link
                OnlineDetailMoreActionKind.OpenOriginalWeb -> SquartorIcons.OpenInNew
            }
            VitroGlassPopoverItem(
                label = spec.label,
                icon = icon,
                sectionBreakBefore = spec.sectionBreakBefore,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    when (spec.kind) {
                        OnlineDetailMoreActionKind.OpenOriginalWeb -> onOpenOriginalWebUrl?.invoke()
                        OnlineDetailMoreActionKind.CopyTitle -> {
                            val value = spec.copyValue.orEmpty()
                            if (value.isNotEmpty()) {
                                if (onCopyDetailText != null) {
                                    onCopyDetailText("标题", value)
                                } else {
                                    runCatching {
                                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                            as? android.content.ClipboardManager
                                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("book_title", value))
                                    }
                                }
                            }
                        }
                        OnlineDetailMoreActionKind.CopyAuthor -> {
                            val value = spec.copyValue.orEmpty()
                            if (value.isNotEmpty()) {
                                if (onCopyDetailText != null) {
                                    onCopyDetailText("作者", value)
                                } else {
                                    runCatching {
                                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                            as? android.content.ClipboardManager
                                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("book_author", value))
                                    }
                                }
                            }
                        }
                        OnlineDetailMoreActionKind.CopyId -> {
                            val value = spec.copyValue.orEmpty()
                            if (value.isNotEmpty()) {
                                if (onCopyDetailText != null) {
                                    onCopyDetailText("ID", value)
                                } else {
                                    runCatching {
                                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                            as? android.content.ClipboardManager
                                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("book_id", value))
                                    }
                                }
                            }
                        }
                    }
                },
            )
        }
    }
    val scrollChromeWantedWithoutHero by remember(summaryKey, showCollapsedBarTitle, lowerTabBridge) {
        derivedStateOf {
            val bridge = lowerTabBridge
            if (bridge != null && bridge.showCommentsTabState.value) {
                bridge.tabHeaderOffScreenState.value
            } else {
                showCollapsedBarTitle
            }
        }
    }
    // Synchronize all 3 floating detail capsules (top title pill, bottom-left back-to-top orb, and
    // bottom-center tab switcher) onto ONE shared scroll visibility trigger so they enter/exit together.
    val showFloatingScrollChrome by remember(summaryKey, showCollapsedBarTitle, lowerTabBridge, isClosing) {
        derivedStateOf {
            val heroReady = heroProgressProvider() > 0.85f && !isClosing
            heroReady && scrollChromeWantedWithoutHero
        }
    }
    // Canonical Main Dock / Reader Chrome vertical slide-in / slide-out transition (`DockRetreatUp` /
    // `DockRetreatDown` + `computeUnifiedBottomDockRetreatAlpha`, scale = 1f, zero per-frame recomposition).
    // Always initialize offscreen (1f) so first scroll reveal glides in smoothly instead of popping.
    val chromeRetreatAnim = remember(summaryKey) { Animatable(1f) }
    LaunchedEffect(showFloatingScrollChrome) {
        val target = if (showFloatingScrollChrome) 0f else 1f
        if (kotlin.math.abs(chromeRetreatAnim.value - target) <= SquartorMotion.DockRetreatVisibilityThreshold) {
            chromeRetreatAnim.snapTo(target)
        } else {
            chromeRetreatAnim.animateTo(
                targetValue = target,
                animationSpec = if (showFloatingScrollChrome) SquartorMotion.DockRetreatUp else SquartorMotion.DockRetreatDown,
            )
        }
    }
    val chromeRetreatMounted by remember(chromeRetreatAnim) {
        derivedStateOf { chromeRetreatAnim.value < 0.995f }
    }
    val mountVisProxy = if (chromeRetreatMounted) 1f else 0f
    // Keep floating capsule RenderNodes mounted at alpha = 0f throughout interactive predictive-back
    // drag & cancel rebound so `detailPredictiveFreezeLayer`'s recorded DisplayList keeps referencing
    // the exact same child RenderNodes and fades them smoothly back in (0% -> 100%) on cancel!
    val mountFloatingChrome = shouldMountDetailFloatingChrome(
        floatingChromeVis = mountVisProxy,
        isPredictiveBackActive = isPredictiveBackActive,
        isClosing = isClosing,
        scrollChromeWantedWithoutHero = scrollChromeWantedWithoutHero,
        threshold = 0.004f,
    )
    val mountTopVeil = shouldMountDetailFloatingChrome(
        floatingChromeVis = mountVisProxy,
        isPredictiveBackActive = isPredictiveBackActive,
        isClosing = isClosing,
        scrollChromeWantedWithoutHero = scrollChromeWantedWithoutHero,
        threshold = 0.005f,
    )
    if (mountTopVeil) {
        val isLightMode = palette.isLight
        val veilBrush = remember(canvasBg, isLightMode) {
            if (isLightMode) {
                // Airy iOS 26 .soft status-bar fade: protects status-bar legibility without
                // casting a milky white fog curtain over comments below the floating pills.
                Brush.verticalGradient(
                    0.00f to canvasBg.copy(alpha = 0.64f),
                    0.42f to canvasBg.copy(alpha = 0.36f),
                    0.75f to canvasBg.copy(alpha = 0.10f),
                    1.00f to Color.Transparent,
                )
            } else {
                Brush.verticalGradient(
                    0.00f to canvasBg.copy(alpha = 0.88f),
                    0.52f to canvasBg.copy(alpha = 0.68f),
                    0.82f to canvasBg.copy(alpha = 0.24f),
                    1.00f to Color.Transparent,
                )
            }
        }
        Spacer(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(topInset + if (isLightMode) 54.dp else 64.dp)
                .graphicsLayer {
                    val slideT = chromeRetreatAnim.value.coerceIn(0f, 1f)
                    alpha = computeUnifiedBottomDockRetreatAlpha(slideT)
                }
                .drawBehind {
                    drawRect(brush = veilBrush)
                },
        )
    }

    // Canonical adaptive Chrome tint (`Color.Unspecified` -> `ios27ChromeTint`) so Detail top/bottom
    // orbs match Updates, RecentReading, and MainChrome 1:1 across 0% Clear -> 100% Frosted!
    val topOrbTint = Color.Unspecified
    val topOrbIconTint = if (palette.isLight) Color(0xFF161922) else Color.White
    val bottomDockPad = computeMainDockBottomDp(navBottom)
    val isolatedBottomBackdrop = rememberIsolatedVitroBackdrop(effectiveDetailBackdrop)

    BottomMiniDockScrollEdgeFade(
        bottomInset = navBottom,
        isLight = palette.isLight,
        lightColor = canvasBg,
        visible = showFloatingScrollChrome,
        modifier = Modifier.align(Alignment.BottomCenter),
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .padding(top = topInset + 10.dp, start = 16.dp, end = 16.dp),
    ) {
        // Left Back Orb (exact SettingsAboutSubPage Liquid Glass interactive orb!)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = "返回"
                }
                .vitroInteractiveCard(
                    shape = CircleShape,
                    variant = Ios27GlassVariant.Chrome,
                    palette = palette,
                    style = readingStyle,
                    backdrop = effectiveDetailBackdrop,
                    disableVitroBackdrop = effectiveDetailBackdrop == null,
                    suspendVitroBlur = suspendDetailGlass,
                    tintOverride = topOrbTint,
                    showFloatingCapsuleChrome = true,
                    verticalOnly = false,
                    maxPullDp = 16.dp,
                    pressScaleTarget = null,
                    showFingerHighlight = true,
                    onClick = onBackClick,
                ),
        ) {
            Icon(
                imageVector = SquartorIcons.ChevronLeft,
                contentDescription = null,
                tint = topOrbIconTint,
                modifier = Modifier.size(20.dp),
            )
        }

        // Center Collapsing Liquid Glass Title Pill (fades in simultaneously with bottom capsules,
        // marquee-scrolling overflowing book titles with glass-safe AGSL soft horizontal edge fade).
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.weight(1f),
        ) {
            if (mountFloatingChrome) {
                var marqueeViewportWidthPx by remember(displayTitle) { mutableIntStateOf(0) }
                var titleTextWidthPx by remember(displayTitle) { mutableIntStateOf(0) }
                val titleOverflows = marqueeViewportWidthPx > 0 && titleTextWidthPx > marqueeViewportWidthPx
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .graphicsLayer {
                            val slideT = chromeRetreatAnim.value.coerceIn(0f, 1f)
                            alpha = computeUnifiedBottomDockRetreatAlpha(slideT)
                            translationY = -(topInset.toPx() + 96.dp.toPx()) * slideT
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                        .height(44.dp)
                        .ios27GlassSurface(
                            shape = CircleShape,
                            palette = palette,
                            style = readingStyle,
                            variant = Ios27GlassVariant.Chrome,
                            backdrop = effectiveDetailBackdrop,
                            isInteractive = false,
                            showContrastBorder = false,
                            suspendVitroBlur = suspendDetailGlass,
                            showFingerHighlight = false,
                            tintOverride = topOrbTint,
                        )
                        .padding(horizontal = if (titleOverflows) 4.dp else 14.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .onSizeChanged { marqueeViewportWidthPx = it.width }
                            .glassSafeHorizontalEdgeFade(
                                fadeWidth = 14.dp,
                                enabled = titleOverflows,
                            )
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                initialDelayMillis = 1200,
                                repeatDelayMillis = 1800,
                                spacing = MarqueeSpacing(36.dp),
                                velocity = 34.dp,
                            )
                            .padding(horizontal = if (titleOverflows) 12.dp else 0.dp),
                    ) {
                        Text(
                            text = displayTitle.displayAppZh(),
                            color = topOrbIconTint,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            onTextLayout = { res ->
                                val w = res.size.width
                                if (w != titleTextWidthPx) titleTextWidthPx = w
                            },
                        )
                    }
                }
            }
        }

        // Right 44.dp slot: 1:1 twin Liquid Glass multi-action `···` orb opening copy actions
        // (title / author / ID) and original webpage inside the detail page's live VitroPopoverOverlayHost.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        moreAnchorRect = coords.boundsInRoot()
                    }
                },
        ) {
            if (morePopoverItems.isNotEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .graphicsLayer {
                            alpha = if (moreMenuOrbVis < 0.5f) 0f else 1f
                        }
                        .semantics(mergeDescendants = true) {
                            contentDescription = "更多操作"
                        }
                        .vitroInteractiveCard(
                            shape = CircleShape,
                            variant = Ios27GlassVariant.Chrome,
                            palette = palette,
                            style = readingStyle,
                            backdrop = effectiveDetailBackdrop,
                            disableVitroBackdrop = effectiveDetailBackdrop == null,
                            suspendVitroBlur = suspendDetailGlass,
                            tintOverride = topOrbTint,
                            showFloatingCapsuleChrome = true,
                            verticalOnly = false,
                            maxPullDp = 16.dp,
                            pressScaleTarget = null,
                            showFingerHighlight = true,
                            onClick = {
                                if (!isClosing) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val opening = !showMoreMenu
                                    if (opening) onMoreMenuOpened?.invoke()
                                    showMoreMenu = opening
                                }
                            },
                        ),
                ) {
                    Icon(
                        imageVector = SquartorIcons.MoreHoriz,
                        contentDescription = null,
                        tint = topOrbIconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }

    VitroGlassPopoverMenu(
        visible = showMoreMenu && !isClosing && morePopoverItems.isNotEmpty(),
        anchorBoundsInRoot = moreAnchorRect,
        items = morePopoverItems,
        palette = palette,
        onDismiss = { showMoreMenu = false },
        backdrop = effectiveDetailBackdrop,
        width = 188.dp,
        anchorCornerDp = 22.dp,
        anchorIcon = SquartorIcons.MoreHoriz,
        anchorIconSize = 20.dp,
        anchorIconTint = topOrbIconTint,
        tintOverride = topOrbTint,
        onOrbVisibilityChanged = { vis -> moreMenuOrbVis = vis },
    )

    // Bottom-Left Floating Liquid Glass Back-to-Top Orb (1:1 visual parity with Top-Left Back Orb!)
    if (mountFloatingChrome) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = bottomDockPad)
                .graphicsLayer {
                    val slideT = chromeRetreatAnim.value.coerceIn(0f, 1f)
                    alpha = computeUnifiedBottomDockRetreatAlpha(slideT)
                    translationY = SquartorMotion.DockRetreatTravelDp.toPx() * slideT
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .size(44.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = "回到顶部"
                }
                .vitroInteractiveCard(
                    shape = CircleShape,
                    variant = Ios27GlassVariant.Chrome,
                    palette = palette,
                    style = readingStyle,
                    backdrop = effectiveDetailBackdrop,
                    disableVitroBackdrop = effectiveDetailBackdrop == null,
                    suspendVitroBlur = suspendDetailGlass,
                    tintOverride = topOrbTint,
                    showFloatingCapsuleChrome = true,
                    verticalOnly = false,
                    maxPullDp = 16.dp,
                    pressScaleTarget = null,
                    showFingerHighlight = true,
                    onClick = {
                        if (showFloatingScrollChrome) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBackToTopClick()
                        }
                    },
                ),
        ) {
            Icon(
                imageVector = SquartorIcons.ChevronUp,
                contentDescription = null,
                tint = topOrbIconTint,
                modifier = Modifier.size(22.dp),
            )
        }
    }

    // Bottom-Center Canonical Floating Liquid Glass Segmented Mini-Dock (`章节目录 | 吐槽`/`评论`):
    // 1:1 spec parity with Shelf / Recent Reading / Comic Updates (`LiquidGlassSegmentedDock`),
    // combining 144Hz scrub/droplet physics with live 120Hz horizontal-pager tracking.
    val showBottomTabPill = showFloatingScrollChrome &&
        (lowerTabBridge?.showCommentsTabState?.value == true)
    if (mountFloatingChrome && lowerTabBridge?.showCommentsTabState?.value == true) {
        val bridge = lowerTabBridge
        val labels = remember(isLightNovel) {
            listOf("章节目录", if (isLightNovel) "评论" else "吐槽")
        }
        val slotWidthDp = 78.dp
        val segPillWidthDp = slotWidthDp * labels.size + MINI_DOCK_PAD * 2
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomDockPad)
                .graphicsLayer {
                    val slideT = chromeRetreatAnim.value.coerceIn(0f, 1f)
                    alpha = computeUnifiedBottomDockRetreatAlpha(slideT)
                    translationY = SquartorMotion.DockRetreatTravelDp.toPx() * slideT
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .width(segPillWidthDp)
                .height(MINI_DOCK_HEIGHT)
                .drawBehind {
                    syncVitroBackdropCoordinates(from = effectiveDetailBackdrop, to = isolatedBottomBackdrop)
                },
        ) {
            LiquidGlassSegmentedDock(
                labels = labels,
                selectedIndex = bridge.activeTabState.intValue.coerceIn(0, labels.lastIndex),
                onSelectIndex = { idx ->
                    bridge.onSelectTab?.invoke(idx)
                },
                palette = palette,
                backdrop = isolatedBottomBackdrop,
                slotWidth = slotWidthDp,
                style = readingStyle,
                isHidden = !chromeRetreatMounted,
                suspendVitroBlur = suspendDetailGlass,
                touchEnabled = showBottomTabPill,
                externalProgressProvider = { bridge.progressProvider() },
                modifier = Modifier.wrapContentSize(unbounded = true),
            )
        }
    }

    // Subtle floating Liquid Glass toast pill when user long-presses a tag to copy
    // Uses ModulateAlpha (never raw AnimatedVisibility) so Light Mode drop shadow never clips to a grey box.
    var lastToastText by remember(summaryKey) { mutableStateOf("") }
    if (copiedTagToast != null) lastToastText = copiedTagToast
    val toastVis by animateFloatAsState(
        targetValue = if (copiedTagToast != null) 1f else 0f,
        animationSpec = tween(durationMillis = if (copiedTagToast != null) 180 else 160, easing = FastOutSlowInEasing),
        label = "detailCopiedTagToastVis",
    )
    if (toastVis > 0.004f && lastToastText.isNotEmpty()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomDockPad + if (showBottomTabPill) 56.dp else 8.dp)
                .graphicsLayer {
                    alpha = toastVis
                    translationY = (1f - toastVis) * 14.dp.toPx()
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .height(36.dp)
                .ios27GlassSurface(
                    shape = CircleShape,
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = effectiveDetailBackdrop,
                    isInteractive = false,
                    showContrastBorder = false,
                    suspendVitroBlur = suspendDetailGlass,
                    showFingerHighlight = false,
                )
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = lastToastText,
                color = palette.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}
