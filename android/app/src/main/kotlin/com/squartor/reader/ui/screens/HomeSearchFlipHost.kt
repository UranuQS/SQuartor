package com.squartor.reader.ui.screens

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import com.squartor.reader.comic.VeneraCategoryOptionGroup
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.displayAppZh
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray

/** Online browse mode on Tab 0's flipped back face (`漫画` <-> `轻小说`). */
enum class OnlineBrowseMode {
    Comic,
    LightNovel,
}

/** Display layout mode mirrored 1:1 from Shelf (`三列网格` <-> `列表视图`). */
enum class OnlineComicViewMode {
    Grid3,
    List,
}

/** Feed browsing flow mirrored 1:1 from Shelf (`分页切换` <-> `连续滚动`). */
enum class OnlineFeedBrowseFlow(val label: String) {
    Paged("分页切换"),
    ContinuousScroll("连续滚动"),
}

/**
 * Shared 3D card-flip controller for Tab 0 (`在读` <-> `漫画 / 轻小说`), mirroring
 * [StatsAdaptiveChromeHost]'s Tab 2 dual-wall flip state & Dock orb impulse ticks.
 */
@Stable
class HomeSearchFlipHost(
    private val appContext: Context? = null,
    deferDiskPrefsLoad: Boolean = false,
) {
    val isSearchFaceState = mutableStateOf(false)
    val flipProgressState = mutableFloatStateOf(0f)
    val flipTickState = mutableIntStateOf(0)
    val pendingOpenComicSourcesTokenState = mutableIntStateOf(0)
    val onlineComicEnabledState = mutableStateOf(false)
    val onlineNovelEnabledState = mutableStateOf(false)
    val anyOnlineExtensionEnabled: Boolean
        get() = onlineComicEnabledState.value || onlineNovelEnabledState.value

    /** Active online browse category (`漫画` / `轻小说`), persisted across cold starts. */
    val browseModeState = mutableStateOf(
        if (deferDiskPrefsLoad) OnlineBrowseMode.Comic else loadSavedOnlineBrowseMode(appContext),
    )

    /** Display mode (`三列网格` / `列表视图`) toggled from top-right Slot 3 (`···`) popover, persisted across cold starts. */
    val viewModeState = mutableStateOf(
        if (deferDiskPrefsLoad) OnlineComicViewMode.Grid3 else loadSavedOnlineViewMode(appContext),
    )

    /** Feed browsing flow (`分页切换` / `连续滚动`) toggled from top-right Slot 3 (`···`) popover. */
    val feedBrowseFlowState = mutableStateOf(
        if (deferDiskPrefsLoad) OnlineFeedBrowseFlow.Paged else loadSavedOnlineFeedBrowseFlow(appContext),
    )

    @Volatile
    private var diskPrefsHydrated: Boolean = !deferDiskPrefsLoad

    /** Off-main-thread startup hydration when constructed with `deferDiskPrefsLoad = true`. */
    suspend fun hydrateSavedPrefsFromDisk() {
        val ctx = appContext ?: return
        if (diskPrefsHydrated) return
        val (mode, viewMode, flow) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            Triple(
                loadSavedOnlineBrowseMode(ctx),
                loadSavedOnlineViewMode(ctx),
                loadSavedOnlineFeedBrowseFlow(ctx),
            )
        }
        if (diskPrefsHydrated) return
        diskPrefsHydrated = true
        browseModeState.value = mode
        viewModeState.value = viewMode
        feedBrowseFlowState.value = flow
    }

    /** Hot-reloads persisted online browse preferences after a cloud sync import without restart. */
    suspend fun reloadSavedPrefsFromDisk() {
        val ctx = appContext ?: return
        val (mode, viewMode, flow) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            Triple(
                loadSavedOnlineBrowseMode(ctx),
                loadSavedOnlineViewMode(ctx),
                loadSavedOnlineFeedBrowseFlow(ctx),
            )
        }
        diskPrefsHydrated = true
        if (browseModeState.value != mode) {
            browseModeState.value = mode
        }
        if (viewModeState.value != viewMode) {
            viewModeState.value = viewMode
        }
        if (feedBrowseFlowState.value != flow) {
            feedBrowseFlowState.value = flow
        }
    }

    /** Shelf-style expandable search bar state toggled from top-right Slot 1 (`🔍` / `×`). */
    val searchExpandedState = mutableStateOf(false)
    val searchQueryState = mutableStateOf("")

    /** Selected source badge rendered inside the top-left `[ • 漫画 | 全部书源 ⌄ ]` glass capsule. */
    val selectedSourceLabelState = mutableStateOf("全部书源")

    /** Scheme 5B: Top-left drill-down back capsule (`‹ 校园 | Komiic`), matching Stats' series capsule 1:1. */
    val drillDownTitleState = mutableStateOf<String?>(null)
    val drillDownCountState = mutableIntStateOf(0)
    val drillDownSubtitleState = mutableStateOf<String?>(null)
    var onExitDrillDown: (() -> Unit)? = null

    /** True while Reader overlay is open, so Comic Detail yields underneath and resumes immediately on Reader exit. */
    val isReaderOpenState = mutableStateOf(false)

    /** Top-left `[ • 漫画 | ... ⌄ ]` Liquid Glass source dropdown menu visibility & anchor bounds. */
    val showSourceMenuState = mutableStateOf(false)
    val leftAnchorBoundsState = mutableStateOf(Rect.Zero)
    val sourceMenuPresentingState = mutableStateOf(false)
    val sourceMenuOrbVisState = mutableFloatStateOf(1f)

    /** Top-right `[ 🔍  📖  ··· ]` Liquid Glass popover menus (Mode + Display/More) & rebound tracking. */
    val showModeMenuState = mutableStateOf(false)
    val showMoreMenuState = mutableStateOf(false)
    /** Single-source search drill-down top-right Sort & Filter/Category menus (replaces Mode/More while drilled in). */
    val isSingleSearchDrillDownState = mutableStateOf(false)
    val showSearchSortMenuState = mutableStateOf(false)
    val showSearchFilterMenuState = mutableStateOf(false)
    val singleSearchSortModeState = mutableStateOf(SingleSearchSortMode.Default)
    val singleSearchServerSortActiveState = mutableStateOf(false)
    val singleSearchServerFilterActiveState = mutableStateOf(false)
    val singleSearchServerFilterLabelState = mutableStateOf<String?>(null)
    val singleSearchStatusFilterState = mutableStateOf<String?>(null)
    val singleSearchEngineFilterState = mutableStateOf<String?>(null)
    val singleSearchTagFilterState = mutableStateOf<String?>(null)
    val hasActiveSingleSearchFilter: Boolean
        get() = singleSearchServerFilterActiveState.value ||
            !singleSearchStatusFilterState.value.isNullOrBlank() ||
            !singleSearchEngineFilterState.value.isNullOrBlank() ||
            !singleSearchTagFilterState.value.isNullOrBlank()
    val modeAnchorBoundsState = mutableStateOf(Rect.Zero)
    val moreAnchorBoundsState = mutableStateOf(Rect.Zero)
    val rightActionMenuPresentingState = mutableStateOf(false)
    val rightActionMenuOrbVisState = mutableFloatStateOf(1f)

    /** User's custom bookshelf list synced from AppViewModel for Detail page's multi-shelf sheet. */
    val availableShelvesState = mutableStateOf<List<String>>(emptyList())

    /** Recently-read non-shelf online comics synced from AppViewModel for Tab 0 `最近阅读`. */
    val recentTransientBooksState = mutableStateOf<List<BookEntry>>(emptyList())
    /** Shelf book IDs hidden from「最近阅读」via deletion (Scheme A: hides from Recent & ReadingNow while preserving stats/finished/progress). */
    val recentHiddenBookIdsState = mutableStateOf<Set<String>>(emptySet())
    /** Timestamp watermark from「全部清除」for shelf books in「最近阅读」/ ReadingNow. */
    val recentHiddenBeforeMillisState = androidx.compose.runtime.mutableLongStateOf(0L)

    /** Full-screen「最近阅读」page visibility (no bottom dock, pushed from Tab 0 `[ • 最近阅读 › ]` pill). */
    val showRecentReadingPageState = mutableStateOf(false)

    /** Full-screen「追更更新」page visibility (pushed from Tab 0 `[ • N 项更新 › ]` / `[ 追更 › ]` pill). */
    val showComicUpdatesPageState = mutableStateOf(false)

    /** Ref-counted live Online Detail overlay count so status bar icons follow theme polarity over Light ivory banners. */
    val activeDetailOverlayCountState = mutableIntStateOf(0)

    /** Cached count of collected online comics that currently have new chapters available. */
    val comicUpdatesCountState = mutableIntStateOf(0)

    /** Token + query (+ optional source/namespace for native Venera onClickTag -> categoryComics) from Detail page. */
    val pendingTagSearchQueryState = mutableStateOf<String?>(null)
    val pendingTagSearchSourceKeyState = mutableStateOf<String?>(null)
    val pendingTagSearchNamespaceState = mutableStateOf<String?>(null)
    val pendingTagSearchIsNovelState = mutableStateOf(false)
    val pendingTagSearchTokenState = mutableIntStateOf(0)

    /** Summary queued from Reader/Shelf/ReadingNow to open the unified Online Detail Page. */
    val pendingOpenDetailSummaryState = mutableStateOf<VeneraComicSummary?>(null)
    /** Optional Legado online novel summary paired with [pendingOpenDetailSummaryState]. */
    val pendingOpenDetailNovelSummaryState = mutableStateOf<com.squartor.reader.novel.OnlineNovelSummary?>(null)
    /** Original cover bounds for Detail's Hero open flight when Detail is opened from a library card. */
    val pendingOpenDetailOriginRectState = mutableStateOf<Rect?>(null)
    /** Library book id whose resting cover must hide while Detail's Hero cover is airborne. */
    val pendingOpenDetailSourceBookIdState = mutableStateOf<String?>(null)
    /** Source slot kind (e.g. ReadingNowHero / ShelfGrid3 / ShelfList) for pixel-identical corner & glow handoff. */
    val pendingOpenDetailSlotKindState = mutableStateOf(com.squartor.reader.ui.glass.HeroLandingSlotKind.Other)
    /** Bitmap already displayed by the source card, reused by Detail's flight layer on Frame 0. */
    val pendingOpenDetailInitialCoverState = mutableStateOf<Bitmap?>(null)
    val pendingOpenDetailInstantState = mutableStateOf(false)
    val pendingOpenDetailLandingBottomFadeActiveState = mutableStateOf(false)
    val pendingOpenDetailLandingBottomFadeShelfSpecState = mutableStateOf(false)
    val pendingOpenDetailLandingBottomFadeMiniDockOnlyState = mutableStateOf(false)
    val pendingOpenDetailRestingSlotAlphaState = mutableFloatStateOf(1f)
    /** Optional snapshot of Stats focused card chrome for smooth border/vignette/HUD crossfade. */
    internal val pendingOpenDetailStatsChromeSnapshotState = mutableStateOf<StatsFocusedCardChromeSnapshot?>(null)
    val pendingOpenDetailTokenState = mutableIntStateOf(0)
    /** Toggles a blocked online tag in ReadingStyle and returns true if now blocked. */
    var onToggleBlockedTag: ((String) -> Boolean)? = null
    /** Live Tab-1 Shelf resting slot alpha resolver (`0.70f` for peeking Row 4, `1f` otherwise). */
    internal var shelfSlotRestingAlphaResolver: ((String) -> Float)? = null
    /** Live Tab-1 Shelf cover bounds resolver so closing Detail tracks Shelf scrolls pixel-exact. */
    internal var shelfBookBoundsResolver: ((String) -> Rect?)? = null
    /** Live-only Tab-1 Shelf / Series cover bounds resolver (no frozen/stack fallback) for on-screen visibility checks. */
    internal var liveShelfBookBoundsResolver: ((String) -> Rect?)? = null
    /** Live「最近阅读」cover bounds resolver so closing Hero/Detail tracks fast scrolls pixel-exact. */
    internal var recentReadingBookBoundsResolver: ((String) -> Rect?)? = null
    /** Live「追更更新」cover bounds resolver so closing Hero/Detail tracks fast scrolls pixel-exact. */
    internal var updatesBookBoundsResolver: ((String) -> Rect?)? = null
    /** Live Tab-1 Shelf clip viewport resolver (Series modal / scrollable list clipping). */
    internal var shelfClipBoundsResolver: ((String) -> Rect?)? = null

    internal fun isScrollableBookListActive(selectedTab: Int): Boolean =
        showRecentReadingPageState.value ||
            showComicUpdatesPageState.value ||
            selectedTab == 1

    internal fun resolveActiveBookBounds(
        bookId: String,
        selectedTab: Int,
        fallbackShelfResolver: ((String) -> Rect?)? = shelfBookBoundsResolver,
    ): Rect? {
        if (showRecentReadingPageState.value) {
            return recentReadingBookBoundsResolver?.invoke(bookId)
                ?.takeIf { it.width >= 8f && it.height >= 8f }
        }
        if (showComicUpdatesPageState.value) {
            return updatesBookBoundsResolver?.invoke(bookId)
                ?.takeIf { it.width >= 8f && it.height >= 8f }
        }
        if (selectedTab == 1) {
            return fallbackShelfResolver?.invoke(bookId)
                ?.takeIf { it.width >= 8f && it.height >= 8f }
        }
        return null
    }

    internal fun resolveLiveVisibleBookBounds(
        bookId: String,
        selectedTab: Int,
    ): Rect? {
        if (showRecentReadingPageState.value) {
            return recentReadingBookBoundsResolver?.invoke(bookId)
                ?.takeIf { it.width >= 8f && it.height >= 8f }
        }
        if (showComicUpdatesPageState.value) {
            return updatesBookBoundsResolver?.invoke(bookId)
                ?.takeIf { it.width >= 8f && it.height >= 8f }
        }
        if (selectedTab == 1) {
            return liveShelfBookBoundsResolver?.invoke(bookId)
                ?.takeIf { it.width >= 8f && it.height >= 8f }
        }
        return null
    }

    /**
     * Active Detail Hero source slot. Shared with LocalHeroBookSlotAlpha so every library card hides exactly once.
     * The source cover stays fully hidden for the whole flight (including the close landing tail); it is restored
     * only after the flying cover has reached the exact resting rect.
     */
    val detailHeroBookIdState = mutableStateOf<String?>(null)
    /**
     * Draw-phase Reader-only Hero slot alpha provider (excludes `detailHeroBookIdState`).
     * Detail's own cover uses this so it hides (`0f`) whenever Reader's cover Hero flight is airborne
     * for the same book, even if Detail itself was launched from Shelf/Recent (`detailHeroBookIdState == bookId`).
     */
    internal var readerOnlyHeroSlotAlphaProvider: ((String) -> Float)? = null
    /** Monotonic launch ID of the currently active Online Comic Detail flight (prevents cross-book freeze reuse). */
    val activeDetailLaunchIdState = androidx.compose.runtime.mutableLongStateOf(0L)
    /** Canonical `sourceKey::id` of the active Online Comic/Novel Detail book (prevents reusing Book A's hidden-slot freeze for Book B). */
    val activeDetailSummaryKeyState = mutableStateOf<String?>(null)
    /**
     * Synchronous draw-phase flag toggled ONLY while `MainHeroUnifiedBlurFreezeContainer` records
     * `heroUnifiedSharpLayer`: keeps retiring book/detail resting slots visible (`alpha = 1f`) so
     * rapid Book A -> Book B switches NEVER bake a black hole for Book A into Book B's frozen backdrop.
     */
    internal val suppressRetiringHideDuringFreezeRef = BooleanArray(1)
    /**
     * Self-contained resting cover patch for the active Online Comic/Novel Detail Hero flight:
     * repainted inside `rootPreBlur` (and 0%-blur `rootBackdrop`) over the hidden card's exact
     * resting rect + Row-4 dim alpha + bottom scroll-edge fade gradient so Bottom Dock glass
     * never develops a HWUI dirty-propagation black hole on Open Frame 0 or flashes on Close landing!
     */
    internal val activeDetailBackdropCoverPatchState =
        mutableStateOf<com.squartor.reader.ui.glass.HeroBackdropCoverPatch?>(null)
    /** Zero-recomposition live cover rect resolver for visible online comic feed cards (grid/list/search). */
    internal var liveComicCoverRectResolver: ((String) -> androidx.compose.ui.geometry.Rect?)? = null
    /** Zero-recomposition live LayoutCoordinates map for online Grid3 cards (avoids 15x/frame matrix walks during scroll). */
    internal val liveOnlineCoverCoords = java.util.HashMap<String, Pair<Any, androidx.compose.ui.layout.LayoutCoordinates>>()
    /** Zero-recomposition check for whether the underlying online comic feed is currently scrolling. */
    internal var isUnderlyingComicFeedScrolling: (() -> Boolean)? = null
    /** Zero-recomposition visual signature of the active Online Browse feed (scroll/page/list identity) for idle L2/L3 blur pyramid invalidation. */
    internal var onlineBrowseVisualSigProvider: (() -> Int)? = null
    /** Monotonic tick bumped whenever Online Browse feed content/page updates so idle Hero pyramid re-captures once loaded. */
    internal val onlineBrowseVisualSigTickState = mutableIntStateOf(0)
    internal var activeTabIndexProvider: (() -> Int)? = null
    internal var isTabPagerTransitioningProvider: (() -> Boolean)? = null

    /** Optional hook provided by MainAppShell to jump straight to Settings -> 书源与账号. */
    var onOpenComicSourcesSettings: (() -> Unit)? = null

    /** WebDAV cloud sync callbacks & busy/failure states bound from AppViewModel for Tab 0 top-right capsule. */
    var onSyncUpload: (() -> Unit)? = null
    var onSyncDownload: (() -> Unit)? = null
    val isSyncingState = mutableStateOf(false)
    val isSyncFailedState = mutableStateOf(false)
    val isSyncSuccessState = mutableStateOf(false)

    /** Optional hook provided by MainAppShell to save/open a Venera online comic in library & Reader. */
    var onUpsertAndOpenComic: (suspend (details: VeneraComicDetails, chapterIndex: Int, openReader: Boolean) -> BookEntry)? = null

    /** Optional hook provided by MainAppShell to save multi-shelf membership (or remove if none checked). */
    var onSaveComicShelves: (suspend (details: VeneraComicDetails, includeDefaultShelf: Boolean, customShelfNames: Set<String>) -> BookEntry?)? = null

    /** Optional hook provided by MainAppShell to create a new custom bookshelf inline. */
    var onCreateShelf: ((String) -> Unit)? = null

    /** Optional hook provided by MainAppShell to morph Book Info into Comic Detail OVER the live Reader. */
    var onNavigateToComicDetailFromReader: (
        (
            summary: VeneraComicSummary,
            coverRect: androidx.compose.ui.geometry.Rect,
            cardRect: androidx.compose.ui.geometry.Rect,
            fallbackCoverBitmap: android.graphics.Bitmap?,
        ) -> Unit
    )? = null

    /** Optional hook provided by MainAppShell to morph Book Info into Light Novel Detail OVER the live Reader. */
    var onNavigateToNovelDetailFromReader: (
        (
            novelSummary: com.squartor.reader.novel.OnlineNovelSummary,
            coverRect: androidx.compose.ui.geometry.Rect,
            cardRect: androidx.compose.ui.geometry.Rect,
            fallbackCoverBitmap: android.graphics.Bitmap?,
        ) -> Unit
    )? = null

    /** Live Reader chapter jump callback when user picks a chapter inside Reader-launched Comic Detail. */
    var onJumpOpenReaderToChapter: ((Int) -> Unit)? = null

    /** Dismiss live Reader cleanly when user taps a Tag inside Reader-launched Comic Detail. */
    var onDismissOpenReaderForTagSearch: (() -> Unit)? = null

    /** Full-screen Comic Detail Page mounted above MainHeroUnifiedBlurFreezeContainer and below MainReaderHeroOverlayHost! */
    val detailPageOverlayContentState = mutableStateOf<(@Composable () -> Unit)?>(null)
    /** Root-owned active online Detail launch so Home/Shelf/Recent/Stats/Updates open Detail directly at z=65f without mounting Tab 0's Explore back face. */
    internal val activeRootDetailLaunchState = mutableStateOf<ActiveOnlineComicLaunch?>(null)
    /** Draw-phase airborne cover key shared between Root Detail host and Explore grid/list cells (0 recomposition on launch/close). */
    internal val heroAirborneOnlineComicKeyState = mutableStateOf<String?>(null)
    /** Close request published by the live Detail content for the root slot's system-back guard. */
    val detailPageDismissRequestState = mutableStateOf<(() -> Unit)?>(null)
    /** True while the active Detail page is open (false during retiring close flight so edge-back isn't swallowed). */
    val detailPageBackEnabledState = mutableStateOf(true)
    /** Live 0..1 Hero backdrop depth driven by OnlineComicDetailPage so underlying screens blur & sink-scale 1:1 with local books. */
    val detailHeroBackdropDepthState = mutableFloatStateOf(0f)
    /** Monotonic tick bumped when Detail clean-fade closes after restoring the hidden origin slot so MainHeroUnifiedBlurFreezeContainer re-records a zero-white-hole Shelf backdrop before fading. */
    val detailBackdropFreezeInvalidationTickState = mutableIntStateOf(0)
    /** Synchronous draw-phase Hero progress reader (0-frame lag vs snapshotFlow) for physical Bottom Dock glide. */
    internal var activeDetailHeroProgressProvider: (() -> Float)? = null
    /** Latest full-res Back face GPU layer (`flipCache.back.layer`) so external T1 transit top bar runs live AGSL Liquid Glass with 0 cycle. */
    internal var backFaceSnapshotLayer: androidx.compose.ui.graphics.layer.GraphicsLayer? = null
    internal var backFaceSnapshotRevision: Int = 0
    /** Live aura accent color of the active Online Detail cover so Reader close flights match ComicDetailCover shadow tint 1:1. */
    val activeDetailAuraPrimaryState = mutableStateOf<androidx.compose.ui.graphics.Color?>(null)
    /** Always-live library books directly from AppViewModel (never frozen by Tab 0 snapshot when Detail launches from Tab 1/2). */
    val liveLibraryBooksState = mutableStateOf<List<com.squartor.reader.model.BookEntry>?>(null)
    /** Live staged per-book chapter index while deferred reorder keeps Shelf frozen behind Detail. */
    val pendingChapterIndexByBookIdState = mutableStateOf<Map<String, Int>>(emptyMap())

    /**
     * Parallel retiring Online Comic Detail flights (1:1 mirror of MainReaderHeroCoordinator.retiringHeroFlights).
     * When the user taps another comic while the current Detail is still closing, the old comic is handed off
     * here to continue landing smoothly into its origin slot while the newly tapped comic launches immediately.
     */
    internal val retiringDetailFlights = mutableStateListOf<RetiringOnlineComicDetailFlight>()
    internal var activeDetailFlightSnapshotProvider: (() -> LiveOnlineComicDetailFlightSnapshot?)? = null
    private var retiringDetailFlightIdSeq = 0L

    internal fun spawnRetiringDetailFlight(
        snapshot: LiveOnlineComicDetailFlightSnapshot,
        scope: kotlinx.coroutines.CoroutineScope,
    ): Boolean {
        val validRect = snapshot.originRect.takeIf { it.width >= 8f && it.height >= 8f } ?: return false
        if (snapshot.progress <= com.squartor.reader.HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD) {
            return false
        }
        // Deduplicate: cancel any pre-existing retiring flight for the same comic so a card never flies twice.
        val iter = retiringDetailFlights.iterator()
        while (iter.hasNext()) {
            val existing = iter.next()
            if (existing.summaryKey == snapshot.summaryKey) {
                existing.animJob?.cancel()
                iter.remove()
            }
        }
        val flightId = ++retiringDetailFlightIdSeq
        val flight = RetiringOnlineComicDetailFlight(
            flightId = flightId,
            summaryKey = snapshot.summaryKey,
            sourceBookId = snapshot.sourceBookId,
            sourceSlotKind = snapshot.sourceSlotKind,
            originRect = validRect,
            startCornerPx = snapshot.startCornerPx,
            coverBitmap = snapshot.coverBitmap,
            canvasBgColor = snapshot.canvasBgColor,
            auraPrimary = snapshot.auraPrimary,
            slotAmbientColor = snapshot.slotAmbientColor,
            slotGlowColor = snapshot.slotGlowColor,
            slotGlowPeakAlpha = snapshot.slotGlowPeakAlpha,
            isDark = snapshot.isDark,
            restingSlotAlpha = snapshot.restingSlotAlpha,
            progress = Animatable(snapshot.progress.coerceIn(0f, 1f)),
            coverAlpha = Animatable(maxOf(snapshot.coverAlpha, 0.85f).coerceIn(0f, 1f)),
        )
        val evicted = com.squartor.reader.HeroMotionSpec.addWithMaxCap(
            list = retiringDetailFlights,
            item = flight,
            maxCap = com.squartor.reader.HeroMotionSpec.MAX_RETIRING_HERO_FLIGHTS,
        )
        for (old in evicted) {
            old.animJob?.cancel()
        }
        flight.animJob = scope.launch {
            try {
                kotlinx.coroutines.coroutineScope {
                    launch {
                        val startVel = minOf(
                            snapshot.velocity,
                            com.squartor.reader.HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY,
                        )
                        flight.progress.animateTo(
                            targetValue = 0f,
                            initialVelocity = startVel,
                            animationSpec = spring(
                                dampingRatio = com.squartor.reader.HeroMotionSpec.DAMPING_CRITICAL,
                                stiffness = com.squartor.reader.HeroMotionSpec.CLOSE_X_STIFFNESS,
                                visibilityThreshold = com.squartor.reader.HeroMotionSpec.CLOSE_COVER_AXIS_VISIBILITY_THRESHOLD,
                            ),
                        )
                    }
                    launch {
                        if (flight.coverAlpha.value < 0.99f) {
                            flight.coverAlpha.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 80, easing = FastOutSlowInEasing),
                            )
                        }
                    }
                }
            } finally {
                retiringDetailFlights.remove(flight)
            }
        }
        return true
    }

    internal fun reclaimRetiringDetailFlight(summaryKey: String): Pair<Float, Float>? {
        val idx = retiringDetailFlights.indexOfFirst { it.summaryKey == summaryKey }
        if (idx < 0) return null
        val retiring = retiringDetailFlights.removeAt(idx)
        retiring.animJob?.cancel()
        return retiring.progress.value.coerceIn(0f, 1f) to retiring.progress.velocity
    }

    /** Standalone Detail launch mounted ABOVE MainReaderHeroOverlayHost (z=88f) when morphing from Reader Book Info! */
    internal val standaloneDetailLaunchState = mutableStateOf<ActiveOnlineComicLaunch?>(null)
    /** Hides ReaderBookInfoSheet's own cover while standalone Detail Hero cover is in flight (zero double-cover ghosting). */
    internal val standaloneDetailHideCoverState = mutableStateOf(false)
    /** Hides ReaderBookInfoSheet's top-right Detail orb while orb-to-page morph is opaque (`p > 0.06f`). */
    internal val standaloneDetailHideOrbState = mutableStateOf(false)
    /** Incremented at exact orb docking (`p <= 0.012f`) to trigger C¹ elastic arrival recoil on the real orb. */
    internal val standaloneDetailOrbRecoilTickState = mutableIntStateOf(0)
    /** Exact RGB-matched pill fill & icon ink from ReaderBookInfoSheet for 0-brightness-snap orb takeoff & landing. */
    internal var standaloneDetailOrbFillColor: Color = Color.Unspecified
    internal var standaloneDetailOrbInkColor: Color = Color.Unspecified

    /** Sharp full-resolution Tab-0 diagonal cover waterfall GraphicsLayer so 3D flip rotates the waterfall with the card. */
    var sharpWaterfallLayerProvider: (() -> androidx.compose.ui.graphics.layer.GraphicsLayer?)? = null
    var onUpsertAndOpenNovel: (suspend (com.squartor.reader.novel.OnlineNovelDetails, Int) -> BookEntry)? = null
    var onToggleNovelShelf: (suspend (com.squartor.reader.novel.OnlineNovelDetails, Boolean) -> BookEntry?)? = null
    var onSaveNovelShelves: (suspend (com.squartor.reader.novel.OnlineNovelDetails, Boolean, Set<String>) -> BookEntry?)? = null
    /** Syncs freshly fetched online chapters/metadata back to any tracked library or transient BookEntry. */
    var onSyncLoadedNovelDetails: (suspend (com.squartor.reader.novel.OnlineNovelDetails) -> Unit)? = null
    var onSyncLoadedComicDetails: (suspend (com.squartor.reader.comic.VeneraComicDetails) -> Unit)? = null
    /** Dismisses any covering subpage/modal (Recent Reading, Updates, Series, Stats, Settings) and switches to Tab 0 before Tag Search opens. */
    var onPrepareNavigateToTagSearch: (() -> Unit)? = null
    /** Live active transient online comic (even before it is promoted to recentTransientBooks). */
    val activeTransientOnlineBookState = mutableStateOf<BookEntry?>(null)
    /** Instant-snap Tab 0 to Search Back Face without running 3D flip behind an opaque Detail overlay (e.g. Tag Search). */
    val snapNextFlipToSearchFaceState = mutableStateOf(false)
    /**
     * Live close-target resolver registered by the underlying (z=65f) OnlineComicDetailPage so when
     * Reader closes after advancing to another chapter (e.g. entered ch 96, exited ch 106),
     * MainReaderHeroCoordinator retargets the chapter-tile Hero morph to the newly-active tile
     * (or returns null to fall back cleanly to centered shrink-and-fade).
     */
    var resolveLiveDetailChapterCloseTarget: (
        (bookId: String, currentChapterIndex: Int) -> Pair<androidx.compose.ui.geometry.Rect, com.squartor.reader.ui.glass.AnnotationHeroCardSpec>?
    )? = null

    private fun dismissPopovers() {
        showSourceMenuState.value = false
        showModeMenuState.value = false
        showMoreMenuState.value = false
        showSearchSortMenuState.value = false
        showSearchFilterMenuState.value = false
    }

    fun resetSingleSearchRefine() {
        showSearchSortMenuState.value = false
        showSearchFilterMenuState.value = false
        singleSearchSortModeState.value = SingleSearchSortMode.Default
        singleSearchServerSortActiveState.value = false
        singleSearchServerFilterActiveState.value = false
        singleSearchServerFilterLabelState.value = null
        singleSearchStatusFilterState.value = null
        singleSearchEngineFilterState.value = null
        singleSearchTagFilterState.value = null
    }

    fun openSearchSortMenu() {
        showSourceMenuState.value = false
        showModeMenuState.value = false
        showMoreMenuState.value = false
        showSearchFilterMenuState.value = false
        showSearchSortMenuState.value = !showSearchSortMenuState.value
    }

    fun openSearchFilterMenu() {
        showSourceMenuState.value = false
        showModeMenuState.value = false
        showMoreMenuState.value = false
        showSearchSortMenuState.value = false
        showSearchFilterMenuState.value = !showSearchFilterMenuState.value
    }

    fun syncExtensionEnabled(comicEnabled: Boolean, novelEnabled: Boolean) {
        onlineComicEnabledState.value = comicEnabled
        onlineNovelEnabledState.value = novelEnabled
        if (!comicEnabled && !novelEnabled) {
            showComicUpdatesPageState.value = false
            comicUpdatesCountState.intValue = 0
            dismissPopovers()
            searchExpandedState.value = false
            if (isSearchFaceState.value) {
                isSearchFaceState.value = false
                flipTickState.intValue += 1
            }
            return
        }
        if (browseModeState.value == OnlineBrowseMode.Comic && !comicEnabled && novelEnabled) {
            browseModeState.value = OnlineBrowseMode.LightNovel
        } else if (browseModeState.value == OnlineBrowseMode.LightNovel && !novelEnabled && comicEnabled) {
            browseModeState.value = OnlineBrowseMode.Comic
        }
    }

    fun toggleSearchFace() {
        if (!anyOnlineExtensionEnabled) return
        dismissPopovers()
        if (isSearchFaceState.value) {
            searchExpandedState.value = false
        } else {
            if (browseModeState.value == OnlineBrowseMode.Comic && !onlineComicEnabledState.value && onlineNovelEnabledState.value) {
                browseModeState.value = OnlineBrowseMode.LightNovel
            } else if (browseModeState.value == OnlineBrowseMode.LightNovel && !onlineNovelEnabledState.value && onlineComicEnabledState.value) {
                browseModeState.value = OnlineBrowseMode.Comic
            }
        }
        isSearchFaceState.value = !isSearchFaceState.value
        flipTickState.intValue += 1
    }

    fun closeSearchFace() {
        dismissPopovers()
        searchExpandedState.value = false
        if (isSearchFaceState.value) {
            isSearchFaceState.value = false
            flipTickState.intValue += 1
        }
    }

    fun toggleSearchExpanded() {
        dismissPopovers()
        val next = !searchExpandedState.value
        searchExpandedState.value = next
        // Do NOT clear searchQueryState synchronously on close: ReadingNowOnlineComicSearchFace
        // clears query & search sections after the exit fade/glide reaches 0f so the Search Bar
        // and Search Detail never flash empty/placeholder mid-transition.
    }

    fun collapseSearch() {
        searchExpandedState.value = false
        searchQueryState.value = ""
    }

    fun setBrowseMode(mode: OnlineBrowseMode) {
        dismissPopovers()
        if (mode == OnlineBrowseMode.Comic && !onlineComicEnabledState.value) return
        if (mode == OnlineBrowseMode.LightNovel && !onlineNovelEnabledState.value) return
        if (browseModeState.value != mode) {
            browseModeState.value = mode
            saveOnlineBrowseMode(appContext, mode)
        }
    }

    fun toggleBrowseMode() {
        dismissPopovers()
        val next = if (browseModeState.value == OnlineBrowseMode.Comic) {
            OnlineBrowseMode.LightNovel
        } else {
            OnlineBrowseMode.Comic
        }
        setBrowseMode(next)
    }

    fun setViewMode(mode: OnlineComicViewMode) {
        dismissPopovers()
        if (viewModeState.value != mode) {
            viewModeState.value = mode
        }
        saveOnlineViewMode(appContext, mode)
    }

    fun setFeedBrowseFlow(flow: OnlineFeedBrowseFlow) {
        dismissPopovers()
        if (feedBrowseFlowState.value != flow) {
            feedBrowseFlowState.value = flow
        }
        saveOnlineFeedBrowseFlow(appContext, flow)
    }

    fun toggleSourceMenu() {
        showModeMenuState.value = false
        showMoreMenuState.value = false
        showSearchSortMenuState.value = false
        showSearchFilterMenuState.value = false
        showSourceMenuState.value = !showSourceMenuState.value
    }

    fun openMoreMenu() {
        showSourceMenuState.value = false
        showModeMenuState.value = false
        showSearchSortMenuState.value = false
        showSearchFilterMenuState.value = false
        showMoreMenuState.value = !showMoreMenuState.value
    }

    internal fun launchRootOnlineDetail(
        rawLaunch: ActiveOnlineComicLaunch,
        scope: kotlinx.coroutines.CoroutineScope,
        density: Density,
    ): ActiveOnlineComicLaunch {
        val nextKey = "${rawLaunch.summary.sourceKey}::${rawLaunch.summary.id}"
        val prevLaunch = activeRootDetailLaunchState.value
        val prevKey = prevLaunch?.let { "${it.summary.sourceKey}::${it.summary.id}" }
        if (prevLaunch != null && prevKey != nextKey) {
            val snap = activeDetailFlightSnapshotProvider?.invoke()
            if (snap != null && snap.summaryKey == prevKey) {
                spawnRetiringDetailFlight(snap, scope)
            }
        }
        val reclaimed = reclaimRetiringDetailFlight(nextKey)
        val effectiveLaunch = if (reclaimed != null && !rawLaunch.skipOpenHeroAnimation) {
            rawLaunch.copy(
                initialProgress = reclaimed.first,
                initialVelocity = maxOf(reclaimed.second, com.squartor.reader.HeroMotionSpec.OPEN_X_INITIAL_VELOCITY),
            )
        } else {
            rawLaunch
        }
        if (reclaimed != null && !effectiveLaunch.isCoverlessRowLaunch) {
            heroAirborneOnlineComicKeyState.value = nextKey
            detailHeroBookIdState.value = effectiveLaunch.sourceBookId
        } else if (prevLaunch != null && prevKey != nextKey) {
            heroAirborneOnlineComicKeyState.value = null
            detailHeroBookIdState.value = null
        }
        if (prevLaunch != null && prevKey != nextKey) {
            activeDetailHeroProgressProvider = null
            detailHeroBackdropDepthState.floatValue =
                if (effectiveLaunch.skipOpenHeroAnimation) 1f else effectiveLaunch.initialProgress.coerceIn(0f, 1f)
        }
        activeDetailLaunchIdState.longValue = effectiveLaunch.launchId
        activeDetailSummaryKeyState.value = nextKey
        val patchBmp = effectiveLaunch.initialCoverBitmap?.takeIf { !it.isRecycled }
        val patchRect = effectiveLaunch.originRect
        activeDetailBackdropCoverPatchState.value =
            if (!effectiveLaunch.skipOpenHeroAnimation &&
                !effectiveLaunch.isCoverlessRowLaunch &&
                patchBmp != null &&
                patchRect.width >= 8f &&
                patchRect.height >= 8f
            ) {
                val cornerPx = com.squartor.reader.HeroMotionSpec.resolveHeroStartCornerPx(
                    slotKind = effectiveLaunch.sourceSlotKind,
                    srcRect = patchRect,
                    density = density,
                )
                com.squartor.reader.ui.glass.HeroBackdropCoverPatch(
                    key = nextKey,
                    launchId = effectiveLaunch.launchId,
                    rectInRoot = patchRect,
                    imageBitmap = patchBmp.asImageBitmap(),
                    cornerRadiusPx = cornerPx,
                    restingAlpha = effectiveLaunch.restingSlotAlpha.coerceIn(0.4f, 1f),
                    isOnlineCard = effectiveLaunch.sourceBookId == null,
                )
            } else {
                null
            }
        activeRootDetailLaunchState.value = effectiveLaunch
        if (detailPageOverlayContentState.value !== ROOT_DETAIL_ACTIVE_SENTINEL) {
            detailPageOverlayContentState.value = ROOT_DETAIL_ACTIVE_SENTINEL
        }
        return effectiveLaunch
    }

    internal fun dismissActiveRootDetail() {
        activeRootDetailLaunchState.value = null
        if (detailPageOverlayContentState.value === ROOT_DETAIL_ACTIVE_SENTINEL) {
            detailPageOverlayContentState.value = null
        }
        heroAirborneOnlineComicKeyState.value = null
        detailHeroBookIdState.value = null
        activeDetailSummaryKeyState.value = null
        activeDetailHeroProgressProvider = null
        detailHeroBackdropDepthState.floatValue = 0f
        activeDetailBackdropCoverPatchState.value = null
    }

    fun triggerTagSearch(
        tag: String,
        sourceKey: String? = null,
        namespace: String? = null,
        isLightNovel: Boolean = false,
    ) {
        val clean = tag.trim()
        if (clean.isEmpty()) return
        dismissPopovers()
        showRecentReadingPageState.value = false
        showComicUpdatesPageState.value = false
        onPrepareNavigateToTagSearch?.invoke()
        if (!isSearchFaceState.value) {
            snapNextFlipToSearchFaceState.value = true
        }
        isSearchFaceState.value = true
        setBrowseMode(if (isLightNovel) OnlineBrowseMode.LightNovel else OnlineBrowseMode.Comic)
        pendingTagSearchQueryState.value = clean
        pendingTagSearchSourceKeyState.value = sourceKey?.trim()?.takeIf { it.isNotEmpty() }
        pendingTagSearchNamespaceState.value = namespace?.trim()?.takeIf { it.isNotEmpty() }
        pendingTagSearchIsNovelState.value = isLightNovel
        pendingTagSearchTokenState.intValue += 1
    }
}

internal val ROOT_DETAIL_ACTIVE_SENTINEL: @Composable () -> Unit = {}

val LocalHomeSearchFlipHost = compositionLocalOf<HomeSearchFlipHost?> { null }

private const val ONLINE_SEARCH_HISTORY_PREFS = "squartor_online_search_history"
private const val ONLINE_SEARCH_HISTORY_KEY = "recent_queries"
private const val ONLINE_BROWSE_PREFS = "squartor_online_browse_prefs"
private const val ONLINE_BROWSE_MODE_KEY = "browse_mode"
private const val ONLINE_VIEW_MODE_KEY = "view_mode"
private const val ONLINE_FEED_BROWSE_FLOW_KEY = "feed_browse_flow"
private const val ONLINE_COMIC_SOURCE_KEY = "selected_comic_source_key"
private const val ONLINE_NOVEL_SOURCE_KEY = "selected_novel_source_url"

private const val ONLINE_BROWSE_MODE_TS_KEY = "ts_browse_mode"
private const val ONLINE_VIEW_MODE_TS_KEY = "ts_view_mode"
private const val ONLINE_FEED_BROWSE_FLOW_TS_KEY = "ts_feed_browse_flow"
private const val ONLINE_COMIC_SOURCE_TS_KEY = "ts_comic_source_key"
private const val ONLINE_NOVEL_SOURCE_TS_KEY = "ts_novel_source_url"
private const val ONLINE_SEARCH_HISTORY_TS_KEY = "ts_search_history"

internal object OnlineBrowsePrefsSyncBus {
    val version = kotlinx.coroutines.flow.MutableStateFlow(0L)

    @Volatile
    var onLocalPrefChanged: (() -> Unit)? = null

    fun notifySyncedFromCloud() {
        version.value = version.value + 1L
    }

    fun notifyLocalChanged() {
        onLocalPrefChanged?.invoke()
    }
}

internal fun loadOnlineBrowsePrefTimestamps(context: Context?): Map<String, Long> {
    if (context == null) return emptyMap()
    return runCatching {
        val prefs = context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
        buildMap {
            prefs.getLong(ONLINE_BROWSE_MODE_TS_KEY, 0L).takeIf { it > 0L }?.let { put("browseMode", it) }
            prefs.getLong(ONLINE_VIEW_MODE_TS_KEY, 0L).takeIf { it > 0L }?.let { put("viewMode", it) }
            prefs.getLong(ONLINE_FEED_BROWSE_FLOW_TS_KEY, 0L).takeIf { it > 0L }?.let { put("browseFlow", it) }
            prefs.getLong(ONLINE_COMIC_SOURCE_TS_KEY, 0L).takeIf { it > 0L }?.let { put("comicSourceKey", it) }
            prefs.getLong(ONLINE_NOVEL_SOURCE_TS_KEY, 0L).takeIf { it > 0L }?.let { put("novelSourceUrl", it) }
            prefs.getLong(ONLINE_SEARCH_HISTORY_TS_KEY, 0L).takeIf { it > 0L }?.let { put("searchHistory", it) }
        }
    }.getOrDefault(emptyMap())
}

internal fun loadMaxOnlineBrowsePrefTimestamp(context: Context?): Long =
    loadOnlineBrowsePrefTimestamps(context).values.maxOrNull() ?: 0L

internal fun hasSavedOnlineBrowsePrefValue(context: Context?, fieldKey: String): Boolean {
    if (context == null) return false
    val prefKey = when (fieldKey) {
        "browseMode" -> ONLINE_BROWSE_MODE_KEY
        "viewMode" -> ONLINE_VIEW_MODE_KEY
        "browseFlow" -> ONLINE_FEED_BROWSE_FLOW_KEY
        "comicSourceKey" -> ONLINE_COMIC_SOURCE_KEY
        "novelSourceUrl" -> ONLINE_NOVEL_SOURCE_KEY
        else -> return false
    }
    return runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE).contains(prefKey)
    }.getOrDefault(false)
}

internal fun loadSavedOnlineViewMode(context: Context?): OnlineComicViewMode {
    if (context == null) return OnlineComicViewMode.Grid3
    val raw = runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .getString(ONLINE_VIEW_MODE_KEY, null)
    }.getOrNull()
    return if (raw == OnlineComicViewMode.List.name) {
        OnlineComicViewMode.List
    } else {
        OnlineComicViewMode.Grid3
    }
}

internal fun saveOnlineViewMode(
    context: Context?,
    mode: OnlineComicViewMode,
    updatedAtMillis: Long = System.currentTimeMillis(),
    fromCloudSync: Boolean = false,
) {
    if (context == null) return
    runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ONLINE_VIEW_MODE_KEY, mode.name)
            .putLong(ONLINE_VIEW_MODE_TS_KEY, updatedAtMillis.coerceAtLeast(1L))
            .apply()
    }
    if (!fromCloudSync) OnlineBrowsePrefsSyncBus.notifyLocalChanged()
}

internal fun loadSavedComicSourceKey(context: Context?): String? {
    if (context == null) return null
    return runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .getString(ONLINE_COMIC_SOURCE_KEY, null)
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()
}

internal fun saveComicSourceKey(
    context: Context?,
    sourceKey: String,
    updatedAtMillis: Long = System.currentTimeMillis(),
    fromCloudSync: Boolean = false,
) {
    if (context == null || sourceKey.isBlank()) return
    runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ONLINE_COMIC_SOURCE_KEY, sourceKey)
            .putLong(ONLINE_COMIC_SOURCE_TS_KEY, updatedAtMillis.coerceAtLeast(1L))
            .apply()
    }
    if (!fromCloudSync) OnlineBrowsePrefsSyncBus.notifyLocalChanged()
}

internal fun loadSavedOnlineFeedBrowseFlow(context: Context?): OnlineFeedBrowseFlow {
    if (context == null) return OnlineFeedBrowseFlow.ContinuousScroll
    val raw = runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .getString(ONLINE_FEED_BROWSE_FLOW_KEY, null)
    }.getOrNull()
    return if (raw == OnlineFeedBrowseFlow.Paged.name) {
        OnlineFeedBrowseFlow.Paged
    } else {
        OnlineFeedBrowseFlow.ContinuousScroll
    }
}

internal fun saveOnlineFeedBrowseFlow(
    context: Context?,
    flow: OnlineFeedBrowseFlow,
    updatedAtMillis: Long = System.currentTimeMillis(),
    fromCloudSync: Boolean = false,
) {
    if (context == null) return
    runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ONLINE_FEED_BROWSE_FLOW_KEY, flow.name)
            .putLong(ONLINE_FEED_BROWSE_FLOW_TS_KEY, updatedAtMillis.coerceAtLeast(1L))
            .apply()
    }
    if (!fromCloudSync) OnlineBrowsePrefsSyncBus.notifyLocalChanged()
}

internal fun loadSavedOnlineBrowseMode(context: Context?): OnlineBrowseMode {
    if (context == null) return OnlineBrowseMode.Comic
    val raw = runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .getString(ONLINE_BROWSE_MODE_KEY, null)
    }.getOrNull()
    return if (raw == OnlineBrowseMode.LightNovel.name) OnlineBrowseMode.LightNovel else OnlineBrowseMode.Comic
}

internal fun saveOnlineBrowseMode(
    context: Context?,
    mode: OnlineBrowseMode,
    updatedAtMillis: Long = System.currentTimeMillis(),
    fromCloudSync: Boolean = false,
) {
    if (context == null) return
    runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ONLINE_BROWSE_MODE_KEY, mode.name)
            .putLong(ONLINE_BROWSE_MODE_TS_KEY, updatedAtMillis.coerceAtLeast(1L))
            .apply()
    }
    if (!fromCloudSync) OnlineBrowsePrefsSyncBus.notifyLocalChanged()
}

internal fun loadSavedNovelSourceUrl(context: Context?): String? {
    if (context == null) return null
    return runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .getString(ONLINE_NOVEL_SOURCE_KEY, null)
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()
}

internal fun saveNovelSourceUrl(
    context: Context?,
    sourceUrl: String,
    updatedAtMillis: Long = System.currentTimeMillis(),
    fromCloudSync: Boolean = false,
) {
    if (context == null || sourceUrl.isBlank()) return
    runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ONLINE_NOVEL_SOURCE_KEY, sourceUrl)
            .putLong(ONLINE_NOVEL_SOURCE_TS_KEY, updatedAtMillis.coerceAtLeast(1L))
            .apply()
    }
    if (!fromCloudSync) OnlineBrowsePrefsSyncBus.notifyLocalChanged()
}

internal fun loadOnlineSearchHistory(context: Context): List<String> = runCatching {
    val raw = context.getSharedPreferences(ONLINE_SEARCH_HISTORY_PREFS, Context.MODE_PRIVATE)
        .getString(ONLINE_SEARCH_HISTORY_KEY, null) ?: return emptyList()
    val arr = JSONArray(raw)
    buildList {
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "").trim()
            if (s.isNotEmpty()) add(s)
        }
    }
}.getOrDefault(emptyList())

internal fun saveOnlineSearchHistory(
    context: Context,
    list: List<String>,
    updatedAtMillis: Long = System.currentTimeMillis(),
    fromCloudSync: Boolean = false,
) {
    runCatching {
        context.getSharedPreferences(ONLINE_SEARCH_HISTORY_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ONLINE_SEARCH_HISTORY_KEY, JSONArray(list.take(12)).toString())
            .apply()
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(ONLINE_SEARCH_HISTORY_TS_KEY, updatedAtMillis.coerceAtLeast(1L))
            .apply()
    }
    if (!fromCloudSync) OnlineBrowsePrefsSyncBus.notifyLocalChanged()
}

internal data class OnlineSearchSourceSection(
    val sourceKey: String,
    val sourceName: String,
    val comics: List<VeneraComicSummary> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val currentPage: Int = 1,
    val nextToken: String? = null,
    val error: String? = null,
)

internal data class ActiveTagCategoryState(
    val sourceKey: String,
    val sourceName: String,
    val displayLabel: String,
    val category: String,
    val param: String? = null,
    val isDedicatedRanking: Boolean = false,
    val optionGroups: List<VeneraCategoryOptionGroup> = emptyList(),
    val selectedOptions: List<String> = emptyList(),
    val fromCategoryPanel: Boolean = false,
    val comics: List<VeneraComicSummary> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val page: Int = 1,
    val bundledEndPage: Int = page,
    val maxPage: Int? = null,
    val hasMore: Boolean = false,
    val error: String? = null,
)

internal fun isRankingLabel(raw: String): Boolean {
    val low = raw.lowercase()
    return low.contains("排行") || low.contains("榜单") || low.contains("榜單") || low.contains("ranking") || low.contains("rank")
}

internal fun shortenCompactOptionLabel(raw: String): String = when (raw.trim()) {
    "上升最快" -> "上升"
    "最近7天" -> "7天"
    "最近30天" -> "30天"
    "总榜单", "總榜單" -> "总榜"
    "总排行", "總排行" -> "总排行"
    "月排行" -> "月排行"
    "周排行" -> "周排行"
    "日排行" -> "日排行"
    else -> raw.trim()
}

internal fun buildCompactCategoryAnchorLabel(
    cat: ActiveTagCategoryState?,
    t2sEnabled: Boolean,
): String {
    if (cat == null) return "分类"
    val isRank = cat.isDedicatedRanking || isRankingLabel(cat.category) || isRankingLabel(cat.displayLabel)
    if (!isRank) {
        return cat.displayLabel.displayAppZh(t2sEnabled).ifBlank { "分类" }
    }
    val activeLabels = cat.optionGroups.mapIndexedNotNull { idx, grp ->
        val selVal = cat.selectedOptions.getOrNull(idx) ?: grp.options.firstOrNull()?.value
        val optText = grp.options.firstOrNull { it.value == selVal }?.text
            ?: grp.options.firstOrNull()?.text
        optText?.displayAppZh(t2sEnabled)?.trim()?.takeIf { it.isNotEmpty() }
    }
    return when {
        activeLabels.isEmpty() -> cat.displayLabel.displayAppZh(t2sEnabled).ifBlank { "排行" }
        activeLabels.size == 1 -> {
            val single = shortenCompactOptionLabel(activeLabels[0])
            if (single.contains("排行") || single.contains("榜")) single else "排行·$single"
        }
        else -> activeLabels.take(2).joinToString("·") { shortenCompactOptionLabel(it) }
    }
}

internal data class ComicFeedTransitionKey(
    val modeTag: String,
    val tabIndex: Int,
    val tabId: String,
    val viewMode: OnlineComicViewMode,
    val browseFlow: OnlineFeedBrowseFlow = OnlineFeedBrowseFlow.ContinuousScroll,
    val filterSignature: String = "",
)
