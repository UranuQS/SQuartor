package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.lerp
import com.squartor.reader.HeroGeo
import com.squartor.reader.HeroMotionSpec
import com.squartor.reader.comic.VeneraComicChapter
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.heroFlightSmoothstep01
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.novel.OnlineNovelDetails
import com.squartor.reader.novel.OnlineNovelSummary
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootModalHost
import kotlin.math.roundToInt

/**
 * Scheme A (v3) — Centered Editorial Apple iOS 26 Liquid Glass Online Comic Detail Page lifted into
 * [LocalRootModalHost] (`zIndex = 84f`), featuring:
 * - Full-bleed blurred actual comic cover backdrop feathering organically into open canvas;
 * - Real Vitro Liquid Glass top orbs (`[ ← ]` back & `[ 💬 ]` comments) refracting the blurred cover art;
 * - Exact [HeroMotionSpec] critical-damped spring curve (`0.96f`, `230f/280f`, `v0 = 0.6/-0.8`);
 * - Bookmark button opening an Apple iOS 26 multi-select `加入书架` bottom sheet;
 * - Open-canvas zero-box-in-box chapters wall with feathered horizontal tags & underline range selector.
 */
private class OnlineComicDetailOverlayBridge {
    val launchState = mutableStateOf<ActiveOnlineComicLaunch?>(null)
    val isReaderOpenState = mutableStateOf(false)
    val paletteState = mutableStateOf<AppPalette?>(null)
    val libraryBooksState = mutableStateOf<List<BookEntry>>(emptyList())
    val pendingChapterIndexByBookIdState = mutableStateOf<Map<String, Int>>(emptyMap())
    val availableShelvesState = mutableStateOf<List<String>>(emptyList())
    var flipHost: HomeSearchFlipHost? = null
    var repo: VeneraSourceRepository? = null
    var novelRepo: LegadoSourceRepository? = null
    var cachedLaunchKey: String? = null
    var cachedDetails: VeneraComicDetails? = null
    var cachedNovelDetails: OnlineNovelDetails? = null
    var cachedCover: Bitmap? = null
    var cachedReverseChapters: Boolean = false
    var cachedSelectedGroupIndex: Int = 0
    var cachedSelectedRangeIndex: Int = 0
    var onHeroSlotStateChanged: (String?, Float) -> Unit = { _, _ -> }
    var onOpenChapterInReader: suspend (VeneraComicDetails, Int, Rect?) -> Unit = { _, _, _ -> }
    var onOpenNovelChapterInReader: (suspend (OnlineNovelDetails, Int, Rect?) -> Unit)? = null
    var onSaveShelves: suspend (VeneraComicDetails, Boolean, Set<String>) -> BookEntry? = { _, _, _ -> null }
    var onSaveNovelShelves: (suspend (OnlineNovelDetails, Boolean, Set<String>) -> BookEntry?)? = null
    var onCreateShelf: (String) -> Unit = {}
    var onSearchByTag: ((sourceKey: String, namespace: String, tag: String) -> Unit)? = null
    var onDismissFinished: () -> Unit = {}
}

internal class OnlineComicDetailFreezeState(
    private val freezeLayer: GraphicsLayer,
    private val closeFreezeReadyState: MutableState<Boolean>,
) {
    var recorded = false
    var warmBaked = false
    var size = IntSize.Zero
    var recSize = IntSize.Zero
    var signature: Int = 0
    var lastHandledWarmTick: Int = 0
    var frozenBitmap: ImageBitmap? = null
    val bitmapBakeTick = mutableIntStateOf(0)
    var currentSignatureProvider: (() -> Int)? = null
    var hasOriginContainer: Boolean = false
    var liveFeedRectSeen: Boolean = false

    fun release() {
        if (recorded || frozenBitmap != null) {
            recorded = false
            warmBaked = false
            size = IntSize.Zero
            recSize = IntSize.Zero
            signature = 0
            frozenBitmap = null
            freezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
        }
        closeFreezeReadyState.value = false
    }
}

internal fun mapNovelDetailsToUnifiedComicDetails(
    nSum: OnlineNovelSummary,
    loaded: OnlineNovelDetails,
): VeneraComicDetails {
    val readableList = loaded.chapters.filter { !it.isVolume && it.url.isNotBlank() }
    return VeneraComicDetails(
        sourceKey = nSum.sourceUrl,
        sourceName = nSum.sourceName,
        id = nSum.bookUrl,
        title = loaded.summary.title.ifBlank { nSum.title },
        subtitle = loaded.summary.author.ifBlank { nSum.author },
        cover = loaded.coverUrl.ifBlank { nSum.coverUrl },
        description = LegadoSourceRepository.cleanLegadoIntroText(
            loaded.description.ifBlank { nSum.intro },
        ),
        tags = if (loaded.tags.isNotEmpty()) mapOf("标签" to loaded.tags) else emptyMap(),
        chapters = readableList.mapIndexed { idx, ch ->
            VeneraComicChapter(
                id = ch.url,
                title = ch.title,
                index = idx,
            )
        },
        updateTime = loaded.summary.updateDate.ifBlank { nSum.updateDate },
    )
}

@Composable
internal fun OnlineComicDetailFullScreenHost(
    launch: ActiveOnlineComicLaunch?,
    isReaderOpen: Boolean = false,
    flipHost: HomeSearchFlipHost? = null,
    repo: VeneraSourceRepository,
    novelRepo: LegadoSourceRepository? = null,
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    pendingChapterIndexByBookId: Map<String, Int> = emptyMap(),
    availableShelves: List<String>,
    onHeroSlotStateChanged: (String?, Float) -> Unit,
    onOpenChapterInReader: suspend (VeneraComicDetails, Int, Rect?) -> Unit,
    onOpenNovelChapterInReader: (suspend (OnlineNovelDetails, Int, Rect?) -> Unit)? = null,
    onSaveShelves: suspend (VeneraComicDetails, Boolean, Set<String>) -> BookEntry?,
    onSaveNovelShelves: (suspend (OnlineNovelDetails, Boolean, Set<String>) -> BookEntry?)? = null,
    onCreateShelf: (String) -> Unit,
    onSearchByTag: ((sourceKey: String, namespace: String, tag: String) -> Unit)? = null,
    renderInline: Boolean = false,
    onDismissFinished: () -> Unit,
) {
    val fallbackModalHost = LocalRootModalHost.current
    val readingStyle = LocalReadingStyle.current
    val glassDarkTheme = !palette.isLight
    val token = remember { Any() }

    val launchKey = launch?.let { "${it.summary.sourceKey}::${it.summary.id}" }
    val bridge = remember { OnlineComicDetailOverlayBridge() }
    if (bridge.cachedLaunchKey != launchKey) {
        bridge.cachedLaunchKey = launchKey
        bridge.cachedDetails = launchKey?.let { OnlineComicDetailsMemoryCache.get(it) }
        bridge.cachedNovelDetails = launch?.novelSummary?.let { ns ->
            novelRepo?.peekCachedDetails(ns.sourceUrl, ns.bookUrl)
        }
        bridge.cachedCover = launch?.initialCoverBitmap
        bridge.cachedReverseChapters = false
        bridge.cachedSelectedGroupIndex = 0
        bridge.cachedSelectedRangeIndex = 0
    } else if (launch?.initialCoverBitmap != null &&
        (bridge.cachedCover == null || launch.sourceBookId != null)
    ) {
        // Always honor the live library slot's exact cover bitmap so Detail & close-landing
        // never swap to a differently-cropped Explore network thumbnail on Shelf exit.
        bridge.cachedCover = launch.initialCoverBitmap
    }
    bridge.flipHost = flipHost
    bridge.repo = repo
    bridge.novelRepo = novelRepo
    bridge.onHeroSlotStateChanged = onHeroSlotStateChanged
    bridge.onOpenChapterInReader = onOpenChapterInReader
    bridge.onOpenNovelChapterInReader = onOpenNovelChapterInReader
    bridge.onSaveShelves = onSaveShelves
    bridge.onSaveNovelShelves = onSaveNovelShelves
    bridge.onCreateShelf = onCreateShelf
    bridge.onSearchByTag = onSearchByTag
    bridge.onDismissFinished = onDismissFinished
    if (bridge.launchState.value != launch) bridge.launchState.value = launch
    if (bridge.isReaderOpenState.value != isReaderOpen) bridge.isReaderOpenState.value = isReaderOpen
    if (bridge.paletteState.value != palette) bridge.paletteState.value = palette
    if (bridge.libraryBooksState.value !== libraryBooks) bridge.libraryBooksState.value = libraryBooks
    if (bridge.pendingChapterIndexByBookIdState.value != pendingChapterIndexByBookId) {
        bridge.pendingChapterIndexByBookIdState.value = pendingChapterIndexByBookId
    }
    if (bridge.availableShelvesState.value !== availableShelves) bridge.availableShelvesState.value = availableShelves

    // Single stable composable lambda: prevents ReadingNowOnlineComicSearchFace recompositions
    // (e.g. heroSlotGlowAlphaState / explore paging) from rewriting detailPageOverlayContentState
    // and triggering redundant full-Detail recompositions during open/close flights.
    val stableOverlayContent: @Composable () -> Unit = remember(bridge) {
        {
            val activeLaunch = bridge.launchState.value
            val activePalette = bridge.paletteState.value
            val activeRepo = bridge.repo
            if (activeLaunch != null && activePalette != null && activeRepo != null) {
                val activeKey = "${activeLaunch.summary.sourceKey}::${activeLaunch.summary.id}"
                // Key strictly by canonical `activeKey`: re-tapping the SAME book mid-close keeps
                // the live instance for C¹ mid-air spring reversal, while switching Book A -> Book B
                // mounts cleanly without cross-book `animateColorAsState` or synopsis `expandVertically` storms.
                androidx.compose.runtime.key(activeKey) {
                    OnlineComicDetailFullScreenContent(
                        launch = activeLaunch,
                        isReaderOpen = bridge.isReaderOpenState.value,
                        flipHost = bridge.flipHost,
                        initialDetails = bridge.cachedDetails,
                        initialNovelDetails = bridge.cachedNovelDetails,
                        initialCover = bridge.cachedCover,
                        initialReverseChapters = bridge.cachedReverseChapters,
                        initialSelectedGroupIndex = bridge.cachedSelectedGroupIndex,
                        initialSelectedRangeIndex = bridge.cachedSelectedRangeIndex,
                        onDetailsUpdated = {
                            bridge.cachedDetails = it
                            OnlineComicDetailsMemoryCache.put(activeKey, it)
                        },
                        onNovelDetailsUpdated = { bridge.cachedNovelDetails = it },
                        onCoverUpdated = { bridge.cachedCover = it },
                        onReverseChaptersUpdated = { bridge.cachedReverseChapters = it },
                        onSelectedGroupIndexUpdated = { bridge.cachedSelectedGroupIndex = it },
                        onSelectedRangeIndexUpdated = { bridge.cachedSelectedRangeIndex = it },
                        repo = activeRepo,
                        novelRepo = bridge.novelRepo,
                        palette = activePalette,
                        libraryBooks = bridge.libraryBooksState.value,
                        pendingChapterIndexByBookId = bridge.pendingChapterIndexByBookIdState.value,
                        availableShelves = bridge.availableShelvesState.value,
                        onHeroSlotStateChanged = { k, g -> bridge.onHeroSlotStateChanged(k, g) },
                        onOpenChapterInReader = { d, idx, rect -> bridge.onOpenChapterInReader(d, idx, rect) },
                        onOpenNovelChapterInReader = { nd, idx, rect -> bridge.onOpenNovelChapterInReader?.invoke(nd, idx, rect) },
                        onSaveShelves = { d, inc, custom -> bridge.onSaveShelves(d, inc, custom) },
                        onSaveNovelShelves = { nd, inc, custom -> bridge.onSaveNovelShelves?.invoke(nd, inc, custom) },
                        onCreateShelf = { name -> bridge.onCreateShelf(name) },
                        onSearchByTag = { src, ns, tag -> bridge.onSearchByTag?.invoke(src, ns, tag) },
                        onDismissFinished = { bridge.onDismissFinished() },
                    )
                }
            }
        }
    }

    // Inline mount (used by MainOnlineComicDetailSlot when jumping directly from Reader Book Info at z=65f)
    if (renderInline) {
        if (launch != null) {
            stableOverlayContent()
        }
        return
    }

    // Preferred mount: `flipHost.detailPageOverlayContentState` -> `MainOnlineComicDetailSlot` (z=65f, BELOW MainReaderHeroOverlayHost!)
    // so Detail Page stays LIVE underneath Reader & Hero cover flies directly out of / back into Detail's centered cover!
    if (flipHost != null) {
        SideEffect {
            if (launch != null) {
                if (flipHost.detailPageOverlayContentState.value !== stableOverlayContent) {
                    flipHost.detailPageOverlayContentState.value = stableOverlayContent
                }
            } else if (flipHost.detailPageOverlayContentState.value === stableOverlayContent) {
                flipHost.detailPageOverlayContentState.value = null
            }
        }
        DisposableEffect(flipHost) {
            onDispose {
                if (flipHost.detailPageOverlayContentState.value === stableOverlayContent) {
                    onHeroSlotStateChanged(null, 1f)
                    flipHost.detailPageOverlayContentState.value = null
                }
            }
        }
    } else if (fallbackModalHost != null) {
        SideEffect {
            if (launch != null && !isReaderOpen) {
                fallbackModalHost.upsert(
                    token = token,
                    zIndex = 84f,
                    readingStyle = readingStyle,
                    glassDarkTheme = glassDarkTheme,
                    content = stableOverlayContent,
                )
            } else {
                fallbackModalHost.remove(token)
            }
        }
        DisposableEffect(fallbackModalHost, token) {
            onDispose {
                onHeroSlotStateChanged(null, 1f)
                fallbackModalHost.remove(token)
            }
        }
    } else if (launch != null) {
        stableOverlayContent()
    }
}

@Composable
internal fun OnlineComicDetailCloseFreezeStage(
    originContainer: Rect?,
    suppressCloseHeroFlight: Boolean,
    isClosingState: State<Boolean>,
    canvasBg: androidx.compose.ui.graphics.Color,
    isPredictiveBackActive: Boolean = false,
    isOrbContainerMorph: Boolean,
    isCoverlessRowContainerMorph: Boolean,
    closeEntryReveal: Float,
    heroProgress: Animatable<Float, AnimationVector1D>,
    closeFreezeReadyState: MutableState<Boolean>,
    warmFreezeRequestTick: MutableIntState,
    latestFreezeSignature: State<Int>,
    lazyListState: LazyListState,
    detailTransitionFreezeLayer: GraphicsLayer,
    detailTransitionFreezeState: OnlineComicDetailFreezeState,
    layer1Scratch: FloatArray,
    layer2Scratch: FloatArray,
    resolveCoverBoxState: (FloatArray) -> Boolean,
    liveContent: @Composable () -> Unit,
) {
    // Native 1:1 full-resolution GPU freeze layer strictly for interactive predictive-back dragging
    // so live LazyColumn / glassSceneBackdrop never re-rasterize under fractional scaling (144fps locked!).
    val detailPredictiveFreezeLayer = rememberGraphicsLayer()
    val detailPredictiveFreezeRecorded = remember { booleanArrayOf(false) }

    // ── Sibling A: Touch-Transparent Frozen Close Display Layer (ZERO interactive children!) ──
    // Draws the pre-baked `detailTransitionFreezeLayer` during close while Sibling B (the live
    // interactive subtree) is parked offscreen via outer matrix translation — because the
    // translation lives OUTSIDE the freeze recording source, `detailTransitionFreezeLayer`'s
    // local coordinates always stay at (0, 0) and can NEVER turn black!
    if (originContainer != null || suppressCloseHeroFlight) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    val active = isClosingState.value && closeFreezeReadyState.value
                    if (!active) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val fullyExpanded = pNow >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                    alpha = 1f
                    compositingStrategy = CompositingStrategy.Auto
                    if (suppressCloseHeroFlight) {
                        val s = lerp(0.94f, 1f, pNow)
                        transformOrigin = TransformOrigin.Center
                        translationX = 0f
                        translationY = 0f
                        scaleX = s
                        scaleY = s
                    } else if (!fullyExpanded && size.width > 1f && size.height > 1f) {
                        resolveCoverBoxState(layer2Scratch)
                        transformOrigin = TransformOrigin(0f, 0f)
                        if (isOrbContainerMorph) {
                            val cardLeft = layer2Scratch[HeroGeo.CARD_LEFT]
                            val cardTop = layer2Scratch[HeroGeo.CARD_TOP]
                            val cardW = layer2Scratch[HeroGeo.CARD_W]
                            val cardH = layer2Scratch[HeroGeo.CARD_H]
                            val subScale = maxOf(cardW / size.width, cardH / size.height).coerceAtLeast(0.05f)
                            translationX = cardLeft + (cardW - size.width * subScale) * 0.5f
                            translationY = cardTop
                            scaleX = subScale
                            scaleY = subScale
                        } else if (isCoverlessRowContainerMorph) {
                            translationX = 0f
                            translationY = layer2Scratch[HeroGeo.CARD_TOP]
                            scaleX = 1f
                            scaleY = 1f
                        } else {
                            val cardLeft = layer2Scratch[HeroGeo.CARD_LEFT]
                            val cardTop = layer2Scratch[HeroGeo.CARD_TOP]
                            val cardW = layer2Scratch[HeroGeo.CARD_W]
                            val widthScale = (cardW / size.width).coerceAtLeast(0.05f)
                            translationX = cardLeft
                            translationY = cardTop
                            scaleX = widthScale
                            scaleY = widthScale
                        }
                    } else {
                        transformOrigin = TransformOrigin.Center
                        translationX = 0f
                        translationY = 0f
                        scaleX = 1f
                        scaleY = 1f
                    }
                }
                .drawBehind {
                    if (!isClosingState.value || !closeFreezeReadyState.value || !detailTransitionFreezeState.recorded) {
                        return@drawBehind
                    }
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    val closeAlpha = if (suppressCloseHeroFlight) {
                        pNow
                    } else if (isOrbContainerMorph) {
                        heroFlightSmoothstep01(((pNow - 0.48f) / 0.44f).coerceIn(0f, 1f)) * closeEntryReveal.coerceIn(0f, 1f)
                    } else if (isCoverlessRowContainerMorph) {
                        computeCoverlessDetailContentAlpha(
                            p = pNow,
                            closing = true,
                            closeEntryReveal = closeEntryReveal,
                        )
                    } else {
                        computeOnlineComicDetailAlpha(
                            p = pNow,
                            closing = true,
                            closeEntryReveal = closeEntryReveal,
                        )
                    }
                    if (closeAlpha <= 0.005f) return@drawBehind
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    val frozenBmp = detailTransitionFreezeState.frozenBitmap
                    if (frozenBmp != null && wPx > 0 && hPx > 0) {
                        drawImage(
                            image = frozenBmp,
                            dstSize = IntSize(wPx, hPx),
                            alpha = closeAlpha,
                            filterQuality = FilterQuality.Low,
                        )
                    } else {
                        val rec = detailTransitionFreezeState.recSize
                        detailTransitionFreezeLayer.alpha = closeAlpha
                        if (rec.width > 0 && rec.height > 0 && (rec.width != wPx || rec.height != hPx)) {
                            scale(
                                scaleX = wPx.toFloat() / rec.width.toFloat(),
                                scaleY = hPx.toFloat() / rec.height.toFloat(),
                                pivot = Offset.Zero,
                            ) {
                                drawLayer(detailTransitionFreezeLayer)
                            }
                        } else {
                            drawLayer(detailTransitionFreezeLayer)
                        }
                    }
                },
        )
    }

    // ── Sibling B: Outer O(1) Touch Pass-Through Parking Wrapper around Live Detail Subtree ──
    // Because `translationX = -100_000f` lives OUTSIDE the inner recording Box, parking this
    // wrapper rejects all hitTests in O(1) (0 measure/layout/unplace) while leaving the inner
    // recording source's local RenderNode coordinates untouched at (0, 0)!
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val pNow = heroProgress.value.coerceIn(0f, 1f)
                val closingNow = isClosingState.value
                if (closingNow && (originContainer != null || suppressCloseHeroFlight) && closeFreezeReadyState.value) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = -100_000f
                    translationY = 0f
                    scaleX = 1f
                    scaleY = 1f
                    alpha = 0f
                    compositingStrategy = CompositingStrategy.Auto
                    return@graphicsLayer
                }
                val fullyExpanded = pNow >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                if (originContainer != null && !suppressCloseHeroFlight && !fullyExpanded && size.width > 1f && size.height > 1f) {
                    resolveCoverBoxState(layer1Scratch)
                    transformOrigin = TransformOrigin(0f, 0f)
                    if (isOrbContainerMorph) {
                        val cardLeft = layer1Scratch[HeroGeo.CARD_LEFT]
                        val cardTop = layer1Scratch[HeroGeo.CARD_TOP]
                        val cardW = layer1Scratch[HeroGeo.CARD_W]
                        val cardH = layer1Scratch[HeroGeo.CARD_H]
                        val subScale = maxOf(cardW / size.width, cardH / size.height).coerceAtLeast(0.05f)
                        translationX = cardLeft + (cardW - size.width * subScale) * 0.5f
                        translationY = cardTop
                        scaleX = subScale
                        scaleY = subScale
                    } else if (isCoverlessRowContainerMorph) {
                        translationX = 0f
                        translationY = layer1Scratch[HeroGeo.CARD_TOP]
                        scaleX = 1f
                        scaleY = 1f
                    } else {
                        val cardLeft = layer1Scratch[HeroGeo.CARD_LEFT]
                        val cardTop = layer1Scratch[HeroGeo.CARD_TOP]
                        val cardW = layer1Scratch[HeroGeo.CARD_W]
                        val widthScale = (cardW / size.width).coerceAtLeast(0.05f)
                        translationX = cardLeft
                        translationY = cardTop
                        scaleX = widthScale
                        scaleY = widthScale
                    }
                    val resolvedAlpha = if (isOrbContainerMorph) {
                        if (!closingNow) {
                            heroFlightSmoothstep01(((pNow - 0.14f) / 0.34f).coerceIn(0f, 1f))
                        } else {
                            heroFlightSmoothstep01(((pNow - 0.48f) / 0.44f).coerceIn(0f, 1f)) * closeEntryReveal.coerceIn(0f, 1f)
                        }
                    } else if (isCoverlessRowContainerMorph) {
                        computeCoverlessDetailContentAlpha(
                            p = pNow,
                            closing = closingNow,
                            closeEntryReveal = closeEntryReveal,
                        )
                    } else {
                        computeOnlineComicDetailAlpha(
                            p = pNow,
                            closing = closingNow,
                            closeEntryReveal = closeEntryReveal,
                        )
                    }
                    alpha = resolvedAlpha
                    compositingStrategy = if (resolvedAlpha in 0.004f..0.996f) {
                        CompositingStrategy.ModulateAlpha
                    } else {
                        CompositingStrategy.Auto
                    }
                } else if (suppressCloseHeroFlight) {
                    val s = lerp(0.94f, 1f, pNow)
                    transformOrigin = TransformOrigin.Center
                    translationX = 0f
                    translationY = 0f
                    scaleX = s
                    scaleY = s
                    alpha = pNow
                    compositingStrategy = if (pNow in 0.004f..0.996f) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                } else {
                    transformOrigin = TransformOrigin.Center
                    translationX = 0f
                    translationY = 0f
                    scaleX = 1f
                    scaleY = 1f
                    alpha = if (originContainer != null) {
                        if (isCoverlessRowContainerMorph) {
                            computeCoverlessDetailContentAlpha(
                                p = pNow,
                                closing = closingNow,
                                closeEntryReveal = closeEntryReveal,
                            )
                        } else {
                            computeOnlineComicDetailAlpha(
                                p = pNow,
                                closing = closingNow,
                                closeEntryReveal = closeEntryReveal,
                            )
                        }
                    } else if (!closingNow) {
                        (pNow / 0.16f).coerceIn(0f, 1f)
                    } else {
                        computeOnlineComicDetailAlpha(
                            p = pNow,
                            closing = true,
                            closeEntryReveal = closeEntryReveal,
                        )
                    }
                }
            },
    ) {
        // Inner recording source strictly at local (0, 0) — never translated or unplaced!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    // The parent handles the motion. Observing every spring tick here would
                    // re-record the entire live page even when no freeze was requested.
                    val warmReq = warmFreezeRequestTick.intValue
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    val freezeSize = IntSize(wPx, hPx)
                    val sigNow = latestFreezeSignature.value * 31 +
                        (lazyListState.firstVisibleItemIndex * 100_000 + lazyListState.firstVisibleItemScrollOffset)

                    fun recordHalfResFreeze() {
                        // 1/3-res offscreen texture (~360x800): cuts GPU texture fetch bandwidth by
                        // 55% vs 1/2-res during the first 100ms of close while staying crisp as the
                        // card rapidly shrinks and crossfades to cover.
                        val recW = (wPx / 3).coerceAtLeast(1)
                        val recH = (hPx / 3).coerceAtLeast(1)
                        val recSize = IntSize(recW, recH)
                        val sx = recW.toFloat() / wPx.toFloat()
                        val sy = recH.toFloat() / hPx.toFloat()
                        detailTransitionFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                        detailTransitionFreezeLayer.alpha = 1f
                        detailTransitionFreezeLayer.record(size = recSize) {
                            drawRect(color = canvasBg)
                            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        detailTransitionFreezeState.recorded = true
                        detailTransitionFreezeState.size = freezeSize
                        detailTransitionFreezeState.recSize = recSize
                        detailTransitionFreezeState.signature = sigNow
                        detailTransitionFreezeState.frozenBitmap = null
                    }

                    fun drawFrozenFullSize(alphaOverride: Float = 1f) {
                        val frozenBmp = detailTransitionFreezeState.frozenBitmap
                        if (frozenBmp != null && wPx > 0 && hPx > 0) {
                            drawImage(
                                image = frozenBmp,
                                dstSize = IntSize(wPx, hPx),
                                alpha = alphaOverride,
                                filterQuality = FilterQuality.Low,
                            )
                            return
                        }
                        val rec = detailTransitionFreezeState.recSize
                        detailTransitionFreezeLayer.alpha = alphaOverride
                        if (rec.width > 0 && rec.height > 0 && (rec.width != wPx || rec.height != hPx)) {
                            scale(
                                scaleX = wPx.toFloat() / rec.width.toFloat(),
                                scaleY = hPx.toFloat() / rec.height.toFloat(),
                                pivot = Offset.Zero,
                            ) {
                                drawLayer(detailTransitionFreezeLayer)
                            }
                        } else {
                            drawLayer(detailTransitionFreezeLayer)
                        }
                    }

                    val closingNow = isClosingState.value
                    if (!isPredictiveBackActive && detailPredictiveFreezeRecorded[0]) {
                        detailPredictiveFreezeRecorded[0] = false
                        detailPredictiveFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    if (closingNow && (originContainer != null || suppressCloseHeroFlight)) {
                        if (closeFreezeReadyState.value) {
                            // Sibling A is already displaying the frozen layer; skip live draw completely.
                            return@drawWithContent
                        }
                        if (wPx > 1 && hPx > 1) {
                            val hasWarmBaked = detailTransitionFreezeState.recorded &&
                                detailTransitionFreezeState.warmBaked &&
                                detailTransitionFreezeState.size == freezeSize &&
                                detailTransitionFreezeState.signature == sigNow
                            if (!hasWarmBaked) {
                                recordHalfResFreeze()
                            }
                            val pNow = heroProgress.value.coerceIn(0f, 1f)
                            val closeAlpha = if (suppressCloseHeroFlight) {
                                pNow
                            } else if (isOrbContainerMorph) {
                                heroFlightSmoothstep01(((pNow - 0.48f) / 0.44f).coerceIn(0f, 1f)) * closeEntryReveal.coerceIn(0f, 1f)
                            } else if (isCoverlessRowContainerMorph) {
                                computeCoverlessDetailContentAlpha(
                                    p = pNow,
                                    closing = true,
                                    closeEntryReveal = closeEntryReveal,
                                )
                            } else {
                                computeOnlineComicDetailAlpha(
                                    p = pNow,
                                    closing = true,
                                    closeEntryReveal = closeEntryReveal,
                                )
                            }
                            // NEVER mutate `closeFreezeReadyState.value = true` inside drawWithContent:
                            // doing so invalidates Sibling B's outer graphicsLayer (`alpha = 0f`,
                            // `translationX = -100_000f`) on this exact same frame while Sibling A was
                            // already drawn with `alpha = 0f`, making the entire Detail page vanish for 1 frame!
                            // `triggerClose()` promotes `closeFreezeReadyState.value = true` after 1 VSync.
                            drawFrozenFullSize(alphaOverride = closeAlpha)
                            return@drawWithContent
                        }
                    } else if (
                        !closingNow &&
                        originContainer != null &&
                        !suppressCloseHeroFlight &&
                        wPx > 1 &&
                        hPx > 1 &&
                        warmReq != detailTransitionFreezeState.lastHandledWarmTick &&
                        heroProgress.value >= 0.995f
                    ) {
                        detailTransitionFreezeState.lastHandledWarmTick = warmReq
                        val alreadyBaked = detailTransitionFreezeState.recorded &&
                            detailTransitionFreezeState.warmBaked &&
                            detailTransitionFreezeState.size == freezeSize &&
                            detailTransitionFreezeState.signature == sigNow
                        if (!alreadyBaked) {
                            recordHalfResFreeze()
                            detailTransitionFreezeState.warmBaked = true
                            detailTransitionFreezeState.bitmapBakeTick.intValue++
                            drawFrozenFullSize(alphaOverride = 1f)
                            drawContent()
                            return@drawWithContent
                        }
                    } else if (!closingNow && isPredictiveBackActive && originContainer != null && !suppressCloseHeroFlight && wPx > 1 && hPx > 1) {
                        if (!detailPredictiveFreezeRecorded[0]) {
                            detailPredictiveFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            detailPredictiveFreezeLayer.alpha = 1f
                            detailPredictiveFreezeLayer.record(size = freezeSize) {
                                drawRect(color = canvasBg)
                                this@drawWithContent.drawContent()
                            }
                            detailPredictiveFreezeRecorded[0] = true
                        }
                        drawLayer(detailPredictiveFreezeLayer)
                        return@drawWithContent
                    } else if (!closingNow && closeFreezeReadyState.value) {
                        closeFreezeReadyState.value = false
                    }
                    if (!isPredictiveBackActive && detailPredictiveFreezeRecorded[0]) {
                        detailPredictiveFreezeRecorded[0] = false
                        detailPredictiveFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    drawContent()
                },
        ) {
            liveContent()
        }
    }
}
