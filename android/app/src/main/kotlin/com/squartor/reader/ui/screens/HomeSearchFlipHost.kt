package com.squartor.reader.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as lazyItems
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
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.comic.VeneraCategoryItem
import com.squartor.reader.comic.VeneraCategoryOptionGroup
import com.squartor.reader.comic.VeneraCategorySchema
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.computeMainDockBottomDp
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.unifiedScrollEdgeBlurFade
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
    val browseModeState = mutableStateOf(loadSavedOnlineBrowseMode(appContext))

    /** Display mode (`三列网格` / `列表视图`) toggled from top-right Slot 3 (`···`) popover, persisted across cold starts. */
    val viewModeState = mutableStateOf(loadSavedOnlineViewMode(appContext))

    /** Feed browsing flow (`分页切换` / `连续滚动`) toggled from top-right Slot 3 (`···`) popover. */
    val feedBrowseFlowState = mutableStateOf(loadSavedOnlineFeedBrowseFlow(appContext))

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

    /** Full-screen「最近阅读」page visibility (no bottom dock, pushed from Tab 0 `[ • 最近阅读 › ]` pill). */
    val showRecentReadingPageState = mutableStateOf(false)

    /** Full-screen「追更更新」page visibility (pushed from Tab 0 `[ • N 项更新 › ]` / `[ 追更 › ]` pill). */
    val showComicUpdatesPageState = mutableStateOf(false)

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
    val pendingOpenDetailTokenState = mutableIntStateOf(0)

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
    /**
     * Synchronous draw-phase flag toggled ONLY while `MainHeroUnifiedBlurFreezeContainer` records
     * `heroUnifiedSharpLayer`: keeps retiring book/detail resting slots visible (`alpha = 1f`) so
     * rapid Book A -> Book B switches NEVER bake a black hole for Book A into Book B's frozen backdrop.
     */
    internal val suppressRetiringHideDuringFreezeRef = BooleanArray(1)
    /** Zero-recomposition live cover rect resolver for visible online comic feed cards (grid/list/search). */
    internal var liveComicCoverRectResolver: ((String) -> androidx.compose.ui.geometry.Rect?)? = null
    /** Zero-recomposition check for whether the underlying online comic feed is currently scrolling. */
    internal var isUnderlyingComicFeedScrolling: (() -> Boolean)? = null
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
    /** Close request published by the live Detail content for the root slot's system-back guard. */
    val detailPageDismissRequestState = mutableStateOf<(() -> Unit)?>(null)
    /** True while the active Detail page is open (false during retiring close flight so edge-back isn't swallowed). */
    val detailPageBackEnabledState = mutableStateOf(true)
    /** Live 0..1 Hero backdrop depth driven by OnlineComicDetailPage so underlying screens blur & sink-scale 1:1 with local books. */
    val detailHeroBackdropDepthState = mutableFloatStateOf(0f)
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
            isDark = snapshot.isDark,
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
                                visibilityThreshold = com.squartor.reader.HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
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
        if (!next) {
            searchQueryState.value = ""
        }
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

    fun openModeMenu() {
        toggleBrowseMode()
    }

    fun openMoreMenu() {
        showSourceMenuState.value = false
        showModeMenuState.value = false
        showSearchSortMenuState.value = false
        showSearchFilterMenuState.value = false
        showMoreMenuState.value = !showMoreMenuState.value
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

    fun requestOpenComicDetail(summary: VeneraComicSummary) {
        dismissPopovers()
        isSearchFaceState.value = true
        browseModeState.value = OnlineBrowseMode.Comic
        pendingOpenDetailInstantState.value = false
        pendingOpenDetailSummaryState.value = summary
        pendingOpenDetailTokenState.intValue += 1
    }

    /** Silently mounts Comic Detail at heroProgress=1f behind Reader (zero tab-flip or Hero chaos). */
    fun requestOpenComicDetailInstant(summary: VeneraComicSummary) {
        dismissPopovers()
        pendingOpenDetailInstantState.value = true
        pendingOpenDetailSummaryState.value = summary
        pendingOpenDetailTokenState.intValue += 1
    }
}

val LocalHomeSearchFlipHost = compositionLocalOf<HomeSearchFlipHost?> { null }

private const val ONLINE_SEARCH_HISTORY_PREFS = "squartor_online_search_history"
private const val ONLINE_SEARCH_HISTORY_KEY = "recent_queries"
private const val ONLINE_BROWSE_PREFS = "squartor_online_browse_prefs"
private const val ONLINE_BROWSE_MODE_KEY = "browse_mode"
private const val ONLINE_VIEW_MODE_KEY = "view_mode"
private const val ONLINE_FEED_BROWSE_FLOW_KEY = "feed_browse_flow"
private const val ONLINE_COMIC_SOURCE_KEY = "selected_comic_source_key"
private const val ONLINE_NOVEL_SOURCE_KEY = "selected_novel_source_url"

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

internal fun saveOnlineViewMode(context: Context?, mode: OnlineComicViewMode) {
    if (context == null) return
    runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ONLINE_VIEW_MODE_KEY, mode.name)
            .apply()
    }
}

internal fun loadSavedComicSourceKey(context: Context?): String? {
    if (context == null) return null
    return runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .getString(ONLINE_COMIC_SOURCE_KEY, null)
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()
}

internal fun saveComicSourceKey(context: Context?, sourceKey: String) {
    if (context == null || sourceKey.isBlank()) return
    runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ONLINE_COMIC_SOURCE_KEY, sourceKey)
            .apply()
    }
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

internal fun saveOnlineFeedBrowseFlow(context: Context?, flow: OnlineFeedBrowseFlow) {
    if (context == null) return
    runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ONLINE_FEED_BROWSE_FLOW_KEY, flow.name)
            .apply()
    }
}

internal fun loadSavedOnlineBrowseMode(context: Context?): OnlineBrowseMode {
    if (context == null) return OnlineBrowseMode.Comic
    val raw = runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .getString(ONLINE_BROWSE_MODE_KEY, null)
    }.getOrNull()
    return if (raw == OnlineBrowseMode.LightNovel.name) OnlineBrowseMode.LightNovel else OnlineBrowseMode.Comic
}

internal fun saveOnlineBrowseMode(context: Context?, mode: OnlineBrowseMode) {
    if (context == null) return
    runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ONLINE_BROWSE_MODE_KEY, mode.name)
            .apply()
    }
}

internal fun loadSavedNovelSourceUrl(context: Context?): String? {
    if (context == null) return null
    return runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .getString(ONLINE_NOVEL_SOURCE_KEY, null)
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()
}

internal fun saveNovelSourceUrl(context: Context?, sourceUrl: String) {
    if (context == null || sourceUrl.isBlank()) return
    runCatching {
        context.getSharedPreferences(ONLINE_BROWSE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ONLINE_NOVEL_SOURCE_KEY, sourceUrl)
            .apply()
    }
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

internal fun saveOnlineSearchHistory(context: Context, list: List<String>) {
    runCatching {
        context.getSharedPreferences(ONLINE_SEARCH_HISTORY_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ONLINE_SEARCH_HISTORY_KEY, JSONArray(list.take(12)).toString())
            .apply()
    }
}

internal data class ComicSegmentTab(
    val id: String,
    val label: String,
    val source: VeneraSourceRecord? = null,
    val explorePageIndex: Int = 0,
)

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
)

