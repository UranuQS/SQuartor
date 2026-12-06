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

/**
 * Shared 3D card-flip controller for Tab 0 (`在读` <-> `漫画 / 轻小说`), mirroring
 * [StatsAdaptiveChromeHost]'s Tab 2 dual-wall flip state & Dock orb impulse ticks.
 */
@Stable
class HomeSearchFlipHost {
    val isSearchFaceState = mutableStateOf(false)
    val flipProgressState = mutableFloatStateOf(0f)
    val flipTickState = mutableIntStateOf(0)
    val pendingOpenComicSourcesTokenState = mutableIntStateOf(0)

    /** Active online browse category (`漫画` / `轻小说`) toggled from top-right Slot 2 popover. */
    val browseModeState = mutableStateOf(OnlineBrowseMode.Comic)

    /** Display mode (`三列网格` / `列表视图`) toggled from top-right Slot 3 (`···`) popover. */
    val viewModeState = mutableStateOf(OnlineComicViewMode.Grid3)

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
    val pendingTagSearchTokenState = mutableIntStateOf(0)

    /** Summary queued from Reader's Book Info sheet (`查看漫画详情`) to reopen Detail directly. */
    val pendingOpenDetailSummaryState = mutableStateOf<VeneraComicSummary?>(null)
    /** Original cover bounds for Detail's Hero open flight when Detail is opened from a library card. */
    val pendingOpenDetailOriginRectState = mutableStateOf<Rect?>(null)
    /** Library book id whose resting cover must hide while Detail's Hero cover is airborne. */
    val pendingOpenDetailSourceBookIdState = mutableStateOf<String?>(null)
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
    /** Monotonic launch ID of the currently active Online Comic Detail flight (prevents cross-book freeze reuse). */
    val activeDetailLaunchIdState = androidx.compose.runtime.mutableLongStateOf(0L)
    /** Zero-recomposition live cover rect resolver for visible online comic feed cards (grid/list/search). */
    internal var liveComicCoverRectResolver: ((String) -> androidx.compose.ui.geometry.Rect?)? = null
    /** Zero-recomposition check for whether the underlying online comic feed is currently scrolling. */
    internal var isUnderlyingComicFeedScrolling: (() -> Boolean)? = null

    /** Optional hook provided by MainAppShell to jump straight to Settings -> 书源与账号. */
    var onOpenComicSourcesSettings: (() -> Unit)? = null

    /** Optional hook provided by MainAppShell to save/open a Venera online comic in library & Reader. */
    var onUpsertAndOpenComic: (suspend (details: VeneraComicDetails, chapterIndex: Int, openReader: Boolean) -> BookEntry)? = null

    /** Optional hook provided by MainAppShell to save multi-shelf membership (or remove if none checked). */
    var onSaveComicShelves: (suspend (details: VeneraComicDetails, includeDefaultShelf: Boolean, customShelfNames: Set<String>) -> BookEntry?)? = null

    /** Optional hook provided by MainAppShell to create a new custom bookshelf inline. */
    var onCreateShelf: ((String) -> Unit)? = null

    /** Optional hook provided by MainAppShell to morph Book Info into Comic Detail OVER the live Reader. */
    var onNavigateToComicDetailFromReader: (
        (summary: VeneraComicSummary, coverRect: androidx.compose.ui.geometry.Rect, cardRect: androidx.compose.ui.geometry.Rect) -> Unit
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
            originRect = validRect,
            startCornerPx = snapshot.startCornerPx,
            coverBitmap = snapshot.coverBitmap,
            canvasBgColor = snapshot.canvasBgColor,
            auraPrimary = snapshot.auraPrimary,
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

    /** Sharp full-resolution Tab-0 diagonal cover waterfall GraphicsLayer so 3D flip rotates the waterfall with the card. */
    var sharpWaterfallLayerProvider: (() -> androidx.compose.ui.graphics.layer.GraphicsLayer?)? = null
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
    }

    fun toggleSearchFace() {
        dismissPopovers()
        if (isSearchFaceState.value) {
            searchExpandedState.value = false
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
        if (browseModeState.value != mode) {
            browseModeState.value = mode
        }
    }

    fun setViewMode(mode: OnlineComicViewMode) {
        dismissPopovers()
        viewModeState.value = mode
    }

    fun toggleSourceMenu() {
        showModeMenuState.value = false
        showMoreMenuState.value = false
        showSourceMenuState.value = !showSourceMenuState.value
    }

    fun openModeMenu() {
        showSourceMenuState.value = false
        showMoreMenuState.value = false
        showModeMenuState.value = !showModeMenuState.value
    }

    fun openMoreMenu() {
        showSourceMenuState.value = false
        showModeMenuState.value = false
        showMoreMenuState.value = !showMoreMenuState.value
    }

    fun triggerTagSearch(
        tag: String,
        sourceKey: String? = null,
        namespace: String? = null,
    ) {
        val clean = tag.trim()
        if (clean.isEmpty()) return
        dismissPopovers()
        if (!isSearchFaceState.value) {
            snapNextFlipToSearchFaceState.value = true
        }
        isSearchFaceState.value = true
        browseModeState.value = OnlineBrowseMode.Comic
        pendingTagSearchQueryState.value = clean
        pendingTagSearchSourceKeyState.value = sourceKey?.trim()?.takeIf { it.isNotEmpty() }
        pendingTagSearchNamespaceState.value = namespace?.trim()?.takeIf { it.isNotEmpty() }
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

private fun loadOnlineSearchHistory(context: Context): List<String> = runCatching {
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

private fun saveOnlineSearchHistory(context: Context, list: List<String>) {
    runCatching {
        context.getSharedPreferences(ONLINE_SEARCH_HISTORY_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ONLINE_SEARCH_HISTORY_KEY, JSONArray(list.take(12)).toString())
            .apply()
    }
}

private data class ComicSegmentTab(
    val id: String,
    val label: String,
    val source: VeneraSourceRecord? = null,
    val explorePageIndex: Int = 0,
)

private data class OnlineSearchSourceSection(
    val sourceKey: String,
    val sourceName: String,
    val comics: List<VeneraComicSummary> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val currentPage: Int = 1,
    val error: String? = null,
)

private data class ActiveTagCategoryState(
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
    val page: Int = 1,
    val maxPage: Int? = null,
    val hasMore: Boolean = false,
    val error: String? = null,
)

private fun isRankingLabel(raw: String): Boolean {
    val low = raw.lowercase()
    return low.contains("排行") || low.contains("榜单") || low.contains("榜單") || low.contains("ranking") || low.contains("rank")
}

private fun shortenCompactOptionLabel(raw: String): String = when (raw.trim()) {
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

private fun buildCompactCategoryAnchorLabel(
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

private data class ComicFeedTransitionKey(
    val modeTag: String,
    val tabIndex: Int,
    val tabId: String,
    val viewMode: OnlineComicViewMode,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReadingNowOnlineComicSearchFace(
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    onOpenBook: (BookEntry, Rect?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val flipHost = LocalHomeSearchFlipHost.current
    val readingStyle = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val repo = remember(context) { VeneraSourceRepository.getInstance(context) }

    val useRealtimeBackdrop = surfaceMaterial.usesRealtimeBackdrop && !powerSave
    // CRITICAL: Do NOT sample `LocalVitroBackdrop.current` here — `ReadingNowScreen` overrides it with Tab 0's
    // front-face diagonal waterfall! Use the Comic face's own `popoverBackdrop` (wrapping Layer 1 + Layer 2)
    // so popovers refract ONLY the Comic face with ZERO front-waterfall bleed-through!
    val localWallBackdrop = rememberGlassBackdrop()
    val popoverBackdrop = rememberGlassBackdrop()
    // CRITICAL: Wrap in derivedStateOf so reading flipProgressState NEVER recomposes this 2500-line
    // composable at 144Hz on every frame of the 3D flip!
    val isFlippingNow by remember(flipHost) {
        derivedStateOf {
            flipHost != null && flipHost.flipProgressState.floatValue in 0.005f..0.995f
        }
    }
    val effectiveWallBackdrop = if (useRealtimeBackdrop) localWallBackdrop else null
    val effectivePopoverBackdrop = if (useRealtimeBackdrop) popoverBackdrop else null
    val suspendLocalGlass = isFlippingNow || !useRealtimeBackdrop
    val sharedTopChromeHostTop = com.squartor.reader.LocalSharedTopChromeHost.current
    var categoryPanelPresenting by remember { mutableStateOf(false) }
    var pageJumpPopoverPresenting by remember { mutableStateOf(false) }

    LaunchedEffect(repo) {
        repo.seedBuiltinSourcesIfNeeded()
    }

    val allSources by repo.sources.collectAsState()
    val enabledSources = remember(allSources) { allSources.filter { it.enabled && it.hasSearch } }
    val browseMode = flipHost?.browseModeState?.value ?: OnlineBrowseMode.Comic
    val viewMode = flipHost?.viewModeState?.value ?: OnlineComicViewMode.Grid3
    val searchExpanded = flipHost?.searchExpandedState?.value == true
    val searchQuery = flipHost?.searchQueryState?.value ?: ""
    val isReaderOpen = flipHost?.isReaderOpenState?.value == true

    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTop, cutoutTop)
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val dockBottom = computeMainDockBottomDp(navBottom)
    val dockPillTopFromBottom = dockBottom + 62.dp

    val canvasBg = palette.unifiedCanvasBackground
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val accentOnGlass = if (palette.isLight) palette.accentText else palette.primarySoft
    val ctaInk = if (palette.isLight) lerpColor(palette.primary, Color.Black, 0.24f) else palette.primarySoft
    val isDark = !palette.isLight

    var selectedSourceKey by remember { mutableStateOf<String?>(null) }
    var searchHistory by remember { mutableStateOf(loadOnlineSearchHistory(context)) }
    var activeComicLaunch by remember { mutableStateOf<ActiveOnlineComicLaunch?>(null) }
    // Draw-phase-only airborne slot state (1:1 LocalHeroBookSlotAlpha for local books):
    // NEVER read in composition so Open landing, Close Frame 0, and Close flight cause ZERO
    // ReadingNowOnlineComicSearchFace recompositions and ZERO heroUnifiedSharpLayer FBO dirtying!
    val heroAirborneKeyState = remember { mutableStateOf<String?>(null) }
    val heroSlotAlphaProvider: (String) -> Float = remember(flipHost) {
        { comicKey ->
            val airborne = heroAirborneKeyState.value == comicKey ||
                (flipHost?.retiringDetailFlights?.any { it.summaryKey == comicKey } == true)
            if (airborne) 0f else 1f
        }
    }
    // Plain non-State live cover bounds registry (ZERO recomposition on scroll) so closing Hero
    // flights track scrolled grid/list cells pixel-for-pixel at 144Hz.
    val liveComicCoverRects = remember { java.util.HashMap<String, Pair<Any, Rect>>() }
    val activeFeedScrollCheckRef = remember { arrayOf<(() -> Boolean)?>(null) }
    DisposableEffect(flipHost) {
        val rectResolver: (String) -> Rect? = { key ->
            if (flipHost?.isSearchFaceState?.value != true) {
                null
            } else {
                liveComicCoverRects[key]?.second?.takeIf {
                    it.width >= 8f && it.height >= 8f && it.right > -4f && it.left < 5000f
                }
            }
        }
        val scrollChecker: () -> Boolean = {
            flipHost?.isSearchFaceState?.value == true && activeFeedScrollCheckRef[0]?.invoke() == true
        }
        flipHost?.liveComicCoverRectResolver = rectResolver
        flipHost?.isUnderlyingComicFeedScrolling = scrollChecker
        onDispose {
            if (flipHost?.liveComicCoverRectResolver === rectResolver) {
                flipHost.liveComicCoverRectResolver = null
            }
            if (flipHost?.isUnderlyingComicFeedScrolling === scrollChecker) {
                flipHost.isUnderlyingComicFeedScrolling = null
            }
        }
    }

    fun launchOnlineComicDetail(rawLaunch: ActiveOnlineComicLaunch) {
        val nextKey = "${rawLaunch.summary.sourceKey}::${rawLaunch.summary.id}"
        val prevLaunch = activeComicLaunch
        val prevKey = prevLaunch?.let { "${it.summary.sourceKey}::${it.summary.id}" }
        // Switching to a different comic while the current Detail is open or closing:
        // hand off the old comic to the parallel retiring flight pool so it keeps landing smoothly.
        if (prevLaunch != null && prevKey != nextKey) {
            val snap = flipHost?.activeDetailFlightSnapshotProvider?.invoke()
            if (snap != null && snap.summaryKey == prevKey) {
                flipHost.spawnRetiringDetailFlight(snap, scope)
            }
        }
        // If the newly tapped comic is itself mid-flight in the retiring pool, reclaim its live
        // progress & velocity so it reverses smoothly from mid-air with zero duplicate cover.
        val reclaimed = flipHost?.reclaimRetiringDetailFlight(nextKey)
        val effectiveLaunch = if (reclaimed != null && !rawLaunch.skipOpenHeroAnimation) {
            rawLaunch.copy(
                initialProgress = reclaimed.first,
                initialVelocity = maxOf(reclaimed.second, com.squartor.reader.HeroMotionSpec.OPEN_X_INITIAL_VELOCITY),
            )
        } else {
            rawLaunch
        }
        // Pre-warm the tiny 72px header blur immediately on Default before Detail's first frame
        // composes so the blurred cover backdrop is already cached with zero mid-flight swap!
        effectiveLaunch.initialCoverBitmap?.takeIf { !it.isRecycled }?.let { prewarmBmp ->
            if (OnlineComicBlurredHeaderCache.get(nextKey) == null) {
                scope.launch(Dispatchers.Default) {
                    OnlineComicBlurredHeaderCache.getOrCreate(nextKey, prewarmBmp)
                }
            }
        }
        heroAirborneKeyState.value = nextKey
        flipHost?.activeDetailLaunchIdState?.longValue = effectiveLaunch.launchId
        activeComicLaunch = effectiveLaunch
    }

    // Search execution state (Scheme A: per-source streaming horizontal carousels + live direct-ID resolution!)
    var submittedQuery by remember { mutableStateOf("") }
    var searchSections by remember { mutableStateOf<List<OnlineSearchSourceSection>>(emptyList()) }
    var expandedSearchSourceKey by remember { mutableStateOf<String?>(null) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    var directMatches by remember { mutableStateOf<List<VeneraComicSummary>>(emptyList()) }
    var directMatchLoading by remember { mutableStateOf(false) }

    // Explore wall state (single active source switched via top-left capsule + Scheme 3A top pagination bar!)
    var exploreComics by remember { mutableStateOf<List<VeneraComicSummary>>(emptyList()) }
    var exploreLoading by remember { mutableStateOf(false) }
    var exploreError by remember { mutableStateOf<String?>(null) }
    var explorePage by remember { mutableIntStateOf(1) }
    var exploreMaxPage by remember { mutableStateOf<Int?>(null) }
    var exploreHasMore by remember { mutableStateOf(false) }
    var exploreJob by remember { mutableStateOf<Job?>(null) }
    var explorePrefetchJob by remember { mutableStateOf<Job?>(null) }
    var tagPrefetchJob by remember { mutableStateOf<Job?>(null) }
    val isFeedSlideTransitioningState = remember { mutableStateOf(false) }
    // Immutable per-page snapshots keyed by `target.tabId` so AnimatedContent's outgoing page
    // (e.g. Page 4) stays frozen while incoming Page 5 slides in — eliminating the 41.6ms Frame-0
    // double-LazyVerticalGrid rebuild caused by sharing one mutable `exploreComics` list!
    val exploreSnapshotsByTabId = remember { mutableStateMapOf<String, List<VeneraComicSummary>>() }
    val tagSnapshotsByTabId = remember { mutableStateMapOf<String, List<VeneraComicSummary>>() }
    // Native Venera Category / Ranking / Tag browse state
    var activeTagCategory by remember { mutableStateOf<ActiveTagCategoryState?>(null) }
    var tagCategoryJob by remember { mutableStateOf<Job?>(null) }
    var categorySchema by remember { mutableStateOf<VeneraCategorySchema?>(null) }
    var categorySchemaLoading by remember { mutableStateOf(false) }
    var showCategoryPanel by remember { mutableStateOf(false) }
    var categoryAnchorRect by remember { mutableStateOf<Rect?>(null) }
    var categoryAnchorVisibility by remember { mutableFloatStateOf(1f) }
    var showPageJumpMenu by remember { mutableStateOf(false) }
    var pageJumpAnchorRect by remember { mutableStateOf<Rect?>(null) }
    var pageJumpAnchorVisibility by remember { mutableFloatStateOf(1f) }

    val selectedSource = remember(selectedSourceKey, enabledSources) {
        enabledSources.firstOrNull { it.key == selectedSourceKey }
    }

    // Ensure installed sources inspect their `explorePages` once when Comic face is opened
    val isFaceVisible = flipHost?.isSearchFaceState?.value == true
    LaunchedEffect(isFaceVisible, enabledSources.map { it.key }) {
        if (!isFaceVisible || enabledSources.isEmpty()) return@LaunchedEffect
        val needsInspect = enabledSources.filter { it.explorePages.isEmpty() }
        needsInspect.forEach { src ->
            runCatching { repo.ensureSourceLoaded(src.key) }
        }
    }

    val explorableSources = remember(enabledSources) {
        val userFirst = enabledSources.filter { it.explorePages.isNotEmpty() && it.repoUrl != "builtin://squartor" }
        val builtin = enabledSources.filter { it.explorePages.isNotEmpty() && it.repoUrl == "builtin://squartor" }
        userFirst + builtin
    }

    val activeExploreSource = remember(selectedSource, explorableSources) {
        selectedSource?.takeIf { it.explorePages.isNotEmpty() } ?: explorableSources.firstOrNull()
    }

    val isShowingSearch = searchExpanded && submittedQuery.isNotBlank()

    // Smooth Shelf-parity search bar expansion Animatable
    val searchExpandAnim = remember { Animatable(if (searchExpanded) 1f else 0f) }
    LaunchedEffect(searchExpanded, powerSave) {
        val target = if (searchExpanded) 1f else 0f
        if (powerSave) {
            searchExpandAnim.snapTo(target)
        } else {
            searchExpandAnim.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
            )
        }
        if (searchExpanded) {
            activeTagCategory = null
            tagCategoryJob?.cancel()
            delay(50)
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        } else {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            searchJob?.cancel()
            submittedQuery = ""
            searchSections = emptyList()
            expandedSearchSourceKey = null
        }
    }

    BackHandler(enabled = isFaceVisible && (showCategoryPanel || searchExpanded || activeTagCategory != null) && activeComicLaunch == null) {
        when {
            showCategoryPanel -> showCategoryPanel = false
            expandedSearchSourceKey != null -> expandedSearchSourceKey = null
            searchExpanded -> flipHost?.collapseSearch()
            activeTagCategory != null -> {
                tagCategoryJob?.cancel()
                activeTagCategory = null
            }
        }
    }

    // Publish Scheme 5B Top-Left Drill-Down Pill (`‹ Komiic | 8本` / `‹ 搞笑 | 20本`, 1:1 Stats Series Capsule!)
    val t2sEnabled = readingStyle.convertAppTraditionalToSimplified
    val activeSingleSearchForPill = remember(isShowingSearch, expandedSearchSourceKey, searchSections) {
        if (isShowingSearch && expandedSearchSourceKey != null) {
            searchSections.firstOrNull { it.sourceKey == expandedSearchSourceKey }
        } else {
            null
        }
    }
    LaunchedEffect(isFaceVisible, browseMode, activeSingleSearchForPill, activeTagCategory, t2sEnabled) {
        if (flipHost == null) return@LaunchedEffect
        if (!isFaceVisible || browseMode != OnlineBrowseMode.Comic) {
            flipHost.drillDownTitleState.value = null
            flipHost.drillDownCountState.intValue = 0
            flipHost.drillDownSubtitleState.value = null
            flipHost.onExitDrillDown = null
            return@LaunchedEffect
        }
        when {
            activeSingleSearchForPill != null -> {
                flipHost.drillDownTitleState.value = activeSingleSearchForPill.sourceName.displayAppZh(t2sEnabled)
                flipHost.drillDownCountState.intValue = activeSingleSearchForPill.comics.size
                flipHost.drillDownSubtitleState.value = null
                flipHost.onExitDrillDown = { expandedSearchSourceKey = null }
            }
            activeTagCategory != null && !activeTagCategory!!.fromCategoryPanel -> {
                val cat = activeTagCategory!!
                flipHost.drillDownTitleState.value = cat.displayLabel.displayAppZh(t2sEnabled)
                flipHost.drillDownCountState.intValue = cat.comics.size
                flipHost.drillDownSubtitleState.value = cat.sourceName.displayAppZh(t2sEnabled)
                flipHost.onExitDrillDown = {
                    tagCategoryJob?.cancel()
                    activeTagCategory = null
                }
            }
            else -> {
                flipHost.drillDownTitleState.value = null
                flipHost.drillDownCountState.intValue = 0
                flipHost.drillDownSubtitleState.value = null
                flipHost.onExitDrillDown = null
            }
        }
    }

    LaunchedEffect(browseMode, enabledSources, selectedSource, activeExploreSource) {
        if (selectedSourceKey != null && selectedSource == null) {
            selectedSourceKey = null
        }
        flipHost?.selectedSourceLabelState?.value = when (browseMode) {
            OnlineBrowseMode.LightNovel -> "轻小说源"
            OnlineBrowseMode.Comic -> when {
                enabledSources.isEmpty() -> "未启用书源"
                selectedSource != null -> selectedSource.name
                else -> activeExploreSource?.name ?: enabledSources.firstOrNull()?.name ?: "书源"
            }
        }
    }

    fun recordHistory(kw: String) {
        val clean = kw.trim()
        if (clean.isEmpty()) return
        val next = (listOf(clean) + searchHistory.filterNot { it.equals(clean, ignoreCase = true) }).take(12)
        searchHistory = next
        saveOnlineSearchHistory(context, next)
    }

    fun isDirectComicCodeOrUrl(raw: String): Boolean {
        val t = raw.trim()
        if (t.length < 3) return false
        return t.startsWith("http://", ignoreCase = true) ||
            t.startsWith("https://", ignoreCase = true) ||
            Regex("^(?:jm)?\\d{3,10}$", RegexOption.IGNORE_CASE).matches(t)
    }

    fun runSearch(rawQuery: String = searchQuery, sourceKeyOverride: String? = null) {
        val kw = rawQuery.trim()
        if (kw.isEmpty()) return
        flipHost?.searchQueryState?.value = kw
        recordHistory(kw)
        focusManager.clearFocus()
        keyboardController?.hide()
        // Numeric JM/nhentai codes & direct comic URLs: resolve directly via login-free `loadInfo`
        // ("直达漫画") instead of hitting JM's login-gated `/search` endpoint ("Not logged in")!
        if (sourceKeyOverride == null && isDirectComicCodeOrUrl(kw)) {
            searchJob?.cancel()
            submittedQuery = ""
            expandedSearchSourceKey = null
            searchSections = emptyList()
            return
        }
        submittedQuery = kw
        expandedSearchSourceKey = null
        searchJob?.cancel()

        val targetSources = if (sourceKeyOverride != null) {
            enabledSources.filter { it.key == sourceKeyOverride }
        } else {
            val userFirst = enabledSources.filter { it.repoUrl != "builtin://squartor" }
            val builtin = enabledSources.filter { it.repoUrl == "builtin://squartor" }
            userFirst + builtin
        }
        searchSections = targetSources.map { src ->
            OnlineSearchSourceSection(
                sourceKey = src.key,
                sourceName = src.name,
                loading = true,
            )
        }
        if (targetSources.isEmpty()) return

        // Streaming concurrent search: fast sources render immediately as they return!
        searchJob = scope.launch {
            coroutineScope {
                targetSources.forEach { src ->
                    launch(Dispatchers.IO) {
                        val attempt = runCatching { repo.searchSource(src.key, kw, page = 1) }
                        val res = attempt.getOrNull()
                        val errMsg = attempt.exceptionOrNull()?.message ?: res?.error
                        kotlinx.coroutines.withContext(Dispatchers.Main) {
                            searchSections = searchSections.map { sec ->
                                if (sec.sourceKey == src.key) {
                                    val comics = res?.comics.orEmpty()
                                    sec.copy(
                                        comics = comics,
                                        loading = false,
                                        hasMore = (res?.maxPage ?: 1) > 1 && comics.isNotEmpty(),
                                        currentPage = 1,
                                        error = errMsg,
                                    )
                                } else {
                                    sec
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun loadMoreSourceSearch(sourceKey: String) {
        val target = searchSections.firstOrNull { it.sourceKey == sourceKey } ?: return
        if (target.loadingMore || !target.hasMore || submittedQuery.isBlank()) return
        val nextPage = target.currentPage + 1
        searchSections = searchSections.map { sec ->
            if (sec.sourceKey == sourceKey) sec.copy(loadingMore = true) else sec
        }
        scope.launch {
            val res = kotlinx.coroutines.withContext(Dispatchers.IO) {
                repo.searchSource(sourceKey, submittedQuery, page = nextPage)
            }
            searchSections = searchSections.map { sec ->
                if (sec.sourceKey == sourceKey) {
                    val existingIds = sec.comics.map { it.id }.toHashSet()
                    val merged = sec.comics + res.comics.filter { it.id !in existingIds }
                    sec.copy(
                        comics = merged,
                        loadingMore = false,
                        currentPage = if (res.comics.isNotEmpty()) nextPage else sec.currentPage,
                        hasMore = (res.maxPage ?: nextPage) > nextPage && res.comics.isNotEmpty(),
                    )
                } else {
                    sec
                }
            }
        }
    }

    fun scheduleExploreNextPagePrefetch(src: VeneraSourceRecord, currentPage: Int, hasNext: Boolean) {
        explorePrefetchJob?.cancel()
        if (!hasNext) return
        val nextPage = currentPage + 1
        explorePrefetchJob = scope.launch(Dispatchers.IO) {
            delay(120L)
            val res = repo.peekCachedExplore(src.key, 0, nextPage)
                ?: runCatching { repo.loadExplore(src.key, 0, page = nextPage, forceRefresh = false) }.getOrNull()
                ?: return@launch
            if (res.comics.isEmpty()) return@launch
            // Warm all 12 visible grid covers of `nextPage` into GPU-resident HARDWARE LruCache
            // so tapping「下一页」slides directly into fully painted covers at locked 144fps!
            val gate = kotlinx.coroutines.sync.Semaphore(3)
            kotlinx.coroutines.coroutineScope {
                res.comics.take(12).map { item ->
                    async(Dispatchers.IO) {
                        if (item.cover.isNotBlank() && repo.getCachedCoverBitmap(item.sourceKey, item.cover) == null) {
                            gate.withPermit {
                                runCatching { repo.loadCoverBitmap(item.sourceKey, item.cover) }
                            }
                        }
                    }
                }.awaitAll()
            }
            // Quietly pre-warm `page + 2` JSON metadata too so rapid double-tapping「下一页」hits cache!
            val page2 = nextPage + 1
            val maxP = res.maxPage?.takeIf { it > 0 }
            if ((maxP == null || page2 <= maxP) && repo.peekCachedExplore(src.key, 0, page2) == null) {
                delay(180L)
                runCatching { repo.loadExplore(src.key, 0, page = page2, forceRefresh = false) }
            }
        }
    }

    fun scheduleTagNextPagePrefetch(
        sourceKey: String,
        category: String,
        param: String?,
        options: List<String>,
        currentPage: Int,
        hasNext: Boolean,
        isDedicatedRanking: Boolean,
    ) {
        tagPrefetchJob?.cancel()
        if (!hasNext || isDedicatedRanking) return
        val nextPage = currentPage + 1
        tagPrefetchJob = scope.launch(Dispatchers.IO) {
            delay(140L)
            val res = repo.peekCachedCategoryComics(sourceKey, category, param, options, nextPage)
                ?: runCatching {
                    repo.loadCategoryComics(
                        sourceKey = sourceKey,
                        category = category,
                        param = param,
                        options = options,
                        page = nextPage,
                    )
                }.getOrNull()
                ?: return@launch
            if (res.comics.isEmpty()) return@launch
            val gate = kotlinx.coroutines.sync.Semaphore(3)
            kotlinx.coroutines.coroutineScope {
                res.comics.take(12).map { item ->
                    async(Dispatchers.IO) {
                        if (item.cover.isNotBlank() && repo.getCachedCoverBitmap(item.sourceKey, item.cover) == null) {
                            gate.withPermit {
                                runCatching { repo.loadCoverBitmap(item.sourceKey, item.cover) }
                            }
                        }
                    }
                }.awaitAll()
            }
        }
    }

    fun loadExplorePage(src: VeneraSourceRecord?, targetPage: Int, forceRefresh: Boolean = false) {
        if (src == null || src.explorePages.isEmpty()) {
            exploreComics = emptyList()
            exploreError = null
            exploreLoading = false
            exploreHasMore = false
            exploreMaxPage = null
            return
        }
        val safePage = targetPage.coerceAtLeast(1)
        val tabId = "${src.key}_p$safePage"
        exploreJob?.cancel()
        explorePrefetchJob?.cancel()
        val cached = if (!forceRefresh) repo.peekCachedExplore(src.key, 0, safePage) else null
        if (cached != null && cached.comics.isNotEmpty()) {
            if (exploreSnapshotsByTabId.size > 16) {
                val oldestKey = exploreSnapshotsByTabId.keys.firstOrNull { it != tabId }
                if (oldestKey != null) exploreSnapshotsByTabId.remove(oldestKey)
            }
            exploreSnapshotsByTabId[tabId] = cached.comics
            exploreComics = cached.comics
            exploreError = cached.error
            val reportedMax = cached.maxPage?.takeIf { it > 0 }
            exploreMaxPage = reportedMax
            val nextHasMore = if (reportedMax != null) {
                safePage < reportedMax && cached.comics.isNotEmpty()
            } else {
                cached.comics.isNotEmpty()
            }
            exploreHasMore = nextHasMore
            exploreLoading = false
            explorePage = safePage
            scheduleExploreNextPagePrefetch(src, safePage, nextHasMore)
            return
        }
        if (forceRefresh) {
            exploreSnapshotsByTabId.remove(tabId)
        }
        explorePage = safePage
        exploreLoading = true
        exploreError = null
        exploreJob = scope.launch {
            val res = repo.loadExplore(src.key, 0, page = safePage, forceRefresh = forceRefresh)
            if (res.comics.isNotEmpty()) {
                // Start warming top covers immediately on IO; if the 240ms horizontal page-turn
                // slide is still mid-flight, wait for it to land before swapping skeletons -> real
                // cards so the spring slide NEVER suffers a mid-air Offscreen FBO re-raster spike!
                val earlyWarm = res.comics.take(6)
                if (earlyWarm.isNotEmpty()) {
                    launch(Dispatchers.IO) {
                        val gate = kotlinx.coroutines.sync.Semaphore(3)
                        coroutineScope {
                            earlyWarm.map { item ->
                                async(Dispatchers.IO) {
                                    if (item.cover.isNotBlank() && repo.getCachedCoverBitmap(item.sourceKey, item.cover) == null) {
                                        gate.withPermit {
                                            runCatching { repo.loadCoverBitmap(item.sourceKey, item.cover) }
                                        }
                                    }
                                }
                            }.awaitAll()
                        }
                    }
                }
                if (isFeedSlideTransitioningState.value) {
                    withTimeoutOrNull(260L) {
                        snapshotFlow { !isFeedSlideTransitioningState.value }.first { it }
                    }
                }
                if (exploreSnapshotsByTabId.size > 16) {
                    val oldestKey = exploreSnapshotsByTabId.keys.firstOrNull { it != tabId }
                    if (oldestKey != null) exploreSnapshotsByTabId.remove(oldestKey)
                }
                exploreSnapshotsByTabId[tabId] = res.comics
            }
            exploreComics = res.comics
            exploreError = res.error
            val reportedMax = res.maxPage?.takeIf { it > 0 }
            exploreMaxPage = reportedMax
            val nextHasMore = if (reportedMax != null) {
                safePage < reportedMax && res.comics.isNotEmpty()
            } else {
                res.comics.isNotEmpty()
            }
            exploreHasMore = nextHasMore
            exploreLoading = false
            scheduleExploreNextPagePrefetch(src, safePage, nextHasMore)
        }
    }

    fun loadTagCategoryPage(
        sourceKey: String,
        sourceName: String,
        displayLabel: String,
        category: String,
        param: String?,
        targetPage: Int,
        isDedicatedRanking: Boolean = false,
        optionsOverride: List<String>? = null,
        fromCategoryPanel: Boolean = false,
    ) {
        val safePage = targetPage.coerceAtLeast(1)
        tagCategoryJob?.cancel()
        tagPrefetchJob?.cancel()
        val prevSame = activeTagCategory?.takeIf {
            it.sourceKey == sourceKey &&
                it.category == category &&
                it.isDedicatedRanking == isDedicatedRanking
        }
        val cachedSchema = categorySchema?.takeIf { it.sourceKey == sourceKey }
        val immediateGroups = prevSame?.optionGroups?.takeIf { it.isNotEmpty() }
            ?: cachedSchema?.let { sch ->
                if (isDedicatedRanking) {
                    if (sch.rankingOptions.isNotEmpty()) listOf(VeneraCategoryOptionGroup(options = sch.rankingOptions)) else emptyList()
                } else {
                    sch.activeOptionGroupsFor(category)
                }
            }.orEmpty()
        val immediateSelected = optionsOverride
            ?: prevSame?.selectedOptions?.takeIf { it.size == immediateGroups.size }
            ?: immediateGroups.map { it.options.firstOrNull()?.value.orEmpty() }
        val cachedTagRes = if (!isDedicatedRanking) {
            repo.peekCachedCategoryComics(sourceKey, category, param, immediateSelected, safePage)
        } else {
            null
        }
        if (cachedTagRes != null && cachedTagRes.comics.isNotEmpty()) {
            val tagTabId = "tag_${sourceKey}_${category}_p$safePage"
            if (tagSnapshotsByTabId.size > 16) {
                val oldestKey = tagSnapshotsByTabId.keys.firstOrNull { it != tagTabId }
                if (oldestKey != null) tagSnapshotsByTabId.remove(oldestKey)
            }
            tagSnapshotsByTabId[tagTabId] = cachedTagRes.comics
            val reportedMax = cachedTagRes.maxPage?.takeIf { it > 0 }
            val hasMore = if (reportedMax != null) {
                safePage < reportedMax && cachedTagRes.comics.isNotEmpty()
            } else {
                cachedTagRes.comics.isNotEmpty()
            }
            activeTagCategory = ActiveTagCategoryState(
                sourceKey = sourceKey,
                sourceName = sourceName,
                displayLabel = displayLabel,
                category = category,
                param = param,
                isDedicatedRanking = isDedicatedRanking,
                optionGroups = immediateGroups,
                selectedOptions = immediateSelected,
                fromCategoryPanel = fromCategoryPanel,
                comics = cachedTagRes.comics,
                loading = false,
                page = safePage,
                maxPage = reportedMax,
                hasMore = hasMore,
                error = cachedTagRes.error,
            )
            scheduleTagNextPagePrefetch(sourceKey, category, param, immediateSelected, safePage, hasMore, isDedicatedRanking)
            return
        }
        activeTagCategory = ActiveTagCategoryState(
            sourceKey = sourceKey,
            sourceName = sourceName,
            displayLabel = displayLabel,
            category = category,
            param = param,
            isDedicatedRanking = isDedicatedRanking,
            optionGroups = immediateGroups,
            selectedOptions = immediateSelected,
            fromCategoryPanel = fromCategoryPanel,
            comics = emptyList(),
            loading = true,
            page = safePage,
            maxPage = if (optionsOverride == null || optionsOverride == prevSame?.selectedOptions) prevSame?.maxPage else null,
            hasMore = false,
            error = null,
        )
        tagCategoryJob = scope.launch {
            val resolvedSchema = cachedSchema ?: withContext(Dispatchers.IO) {
                repo.getCategorySchema(sourceKey)
            }
            if (resolvedSchema.sourceKey == activeExploreSource?.key) {
                categorySchema = resolvedSchema
            }
            val finalGroups = if (isDedicatedRanking) {
                if (resolvedSchema.rankingOptions.isNotEmpty()) {
                    listOf(VeneraCategoryOptionGroup(options = resolvedSchema.rankingOptions))
                } else {
                    emptyList()
                }
            } else {
                resolvedSchema.activeOptionGroupsFor(category)
            }
            val finalSelected = when {
                optionsOverride != null && optionsOverride.size == finalGroups.size -> optionsOverride
                immediateSelected.size == finalGroups.size -> immediateSelected
                else -> finalGroups.map { it.options.firstOrNull()?.value.orEmpty() }
            }
            if (finalGroups != immediateGroups || finalSelected != immediateSelected) {
                activeTagCategory = activeTagCategory?.copy(
                    optionGroups = finalGroups,
                    selectedOptions = finalSelected,
                )
            }
            val res = withContext(Dispatchers.IO) {
                if (isDedicatedRanking) {
                    repo.loadRankingComics(
                        sourceKey = sourceKey,
                        optionValue = finalSelected.firstOrNull().orEmpty(),
                        page = safePage,
                    )
                } else {
                    repo.loadCategoryComics(
                        sourceKey = sourceKey,
                        category = category,
                        param = param,
                        options = finalSelected,
                        page = safePage,
                    )
                }
            }
            val reportedMax = res.maxPage?.takeIf { it > 0 }
            val hasMore = if (reportedMax != null) {
                safePage < reportedMax && res.comics.isNotEmpty()
            } else {
                res.comics.isNotEmpty()
            }
            val tagTabId = "tag_${sourceKey}_${category}_p$safePage"
            if (res.comics.isNotEmpty()) {
                val earlyWarm = res.comics.take(6)
                if (earlyWarm.isNotEmpty()) {
                    launch(Dispatchers.IO) {
                        val gate = kotlinx.coroutines.sync.Semaphore(3)
                        coroutineScope {
                            earlyWarm.map { item ->
                                async(Dispatchers.IO) {
                                    if (item.cover.isNotBlank() && repo.getCachedCoverBitmap(item.sourceKey, item.cover) == null) {
                                        gate.withPermit {
                                            runCatching { repo.loadCoverBitmap(item.sourceKey, item.cover) }
                                        }
                                    }
                                }
                            }.awaitAll()
                        }
                    }
                }
                if (isFeedSlideTransitioningState.value) {
                    withTimeoutOrNull(260L) {
                        snapshotFlow { !isFeedSlideTransitioningState.value }.first { it }
                    }
                }
                if (tagSnapshotsByTabId.size > 16) {
                    val oldestKey = tagSnapshotsByTabId.keys.firstOrNull { it != tagTabId }
                    if (oldestKey != null) tagSnapshotsByTabId.remove(oldestKey)
                }
                tagSnapshotsByTabId[tagTabId] = res.comics
            }
            activeTagCategory = ActiveTagCategoryState(
                sourceKey = sourceKey,
                sourceName = sourceName,
                displayLabel = displayLabel,
                category = category,
                param = param,
                isDedicatedRanking = isDedicatedRanking,
                optionGroups = finalGroups,
                selectedOptions = finalSelected,
                fromCategoryPanel = fromCategoryPanel,
                comics = res.comics,
                loading = false,
                page = safePage,
                maxPage = reportedMax,
                hasMore = hasMore,
                error = res.error,
            )
            scheduleTagNextPagePrefetch(sourceKey, category, param, finalSelected, safePage, hasMore, isDedicatedRanking)
        }
    }

    LaunchedEffect(isFaceVisible, browseMode, activeExploreSource?.key) {
        if (!isFaceVisible || browseMode != OnlineBrowseMode.Comic) return@LaunchedEffect
        showPageJumpMenu = false
        showCategoryPanel = false
        loadExplorePage(activeExploreSource, targetPage = 1, forceRefresh = false)
        val src = activeExploreSource
        if (src != null) {
            categorySchemaLoading = true
            val loadedSchema = withContext(Dispatchers.IO) {
                repo.getCategorySchema(src.key)
            }
            if (activeExploreSource?.key == src.key) {
                categorySchema = loadedSchema
                categorySchemaLoading = false
            }
        } else {
            categorySchema = null
            categorySchemaLoading = false
        }
    }

    // Consume Tag-Tap requests from OnlineComicDetailPage:
    // Prefer native Venera `comic.onClickTag(namespace, tag)` -> `categoryComics.load(...)` with 5B top-left pill;
    // gracefully fall back to global multi-source search if the source doesn't map this tag to a category.
    val pendingTagToken = flipHost?.pendingTagSearchTokenState?.intValue ?: 0
    LaunchedEffect(pendingTagToken) {
        val tag = flipHost?.pendingTagSearchQueryState?.value?.trim().orEmpty()
        val tagSourceKey = flipHost?.pendingTagSearchSourceKeyState?.value
        val tagNamespace = flipHost?.pendingTagSearchNamespaceState?.value.orEmpty()
        if (pendingTagToken > 0 && tag.isNotEmpty()) {
            // Dismiss any underlying Comic Detail overlay (z=65f) so Tag search results are NEVER covered!
            activeComicLaunch = null
            heroAirborneKeyState.value = null
            flipHost?.detailHeroBookIdState?.value = null
            flipHost?.detailHeroBackdropDepthState?.floatValue = 0f
            flipHost?.pendingTagSearchQueryState?.value = null
            flipHost?.pendingTagSearchSourceKeyState?.value = null
            flipHost?.pendingTagSearchNamespaceState?.value = null
            val resolvedAction = if (!tagSourceKey.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    repo.resolveTagAction(tagSourceKey, tagNamespace, tag)
                }
            } else {
                null
            }
            if (resolvedAction != null && resolvedAction.action == "category" && !tagSourceKey.isNullOrBlank()) {
                val srcName = enabledSources.firstOrNull { it.key == tagSourceKey }?.name
                    ?: allSources.firstOrNull { it.key == tagSourceKey }?.name
                    ?: tagSourceKey
                flipHost?.collapseSearch()
                showPageJumpMenu = false
                loadTagCategoryPage(
                    sourceKey = tagSourceKey,
                    sourceName = srcName,
                    displayLabel = tag,
                    category = resolvedAction.keyword,
                    param = resolvedAction.param,
                    targetPage = 1,
                )
            } else {
                activeTagCategory = null
                tagCategoryJob?.cancel()
                val kw = resolvedAction?.keyword?.takeIf { it.isNotBlank() } ?: tag
                flipHost?.searchExpandedState?.value = true
                flipHost?.searchQueryState?.value = kw
                runSearch(kw, sourceKeyOverride = null)
            }
        }
    }

    // Consume Reader Book Info -> "查看漫画详情" reopen requests
    val pendingOpenDetailToken = flipHost?.pendingOpenDetailTokenState?.intValue ?: 0
    LaunchedEffect(pendingOpenDetailToken) {
        val targetSummary = flipHost?.pendingOpenDetailSummaryState?.value
        val originRect = flipHost?.pendingOpenDetailOriginRectState?.value ?: Rect.Zero
        val sourceBookId = flipHost?.pendingOpenDetailSourceBookIdState?.value
        val sourceCover = flipHost?.pendingOpenDetailInitialCoverState?.value
        val instant = flipHost?.pendingOpenDetailInstantState?.value == true
        if (pendingOpenDetailToken > 0 && targetSummary != null) {
            flipHost?.pendingOpenDetailSummaryState?.value = null
            flipHost?.pendingOpenDetailOriginRectState?.value = null
            flipHost?.pendingOpenDetailSourceBookIdState?.value = null
            flipHost?.pendingOpenDetailInitialCoverState?.value = null
            flipHost?.pendingOpenDetailInstantState?.value = false
            // Detail arms detailHeroBookIdState via onHeroSlotStateChanged once the flight layer mounts,
            // preventing a 1-frame blank cover flash before MainOnlineComicDetailSlot composes.
            val cachedCover = sourceCover ?: repo.getCachedCoverBitmap(targetSummary.sourceKey, targetSummary.cover)
            launchOnlineComicDetail(
                ActiveOnlineComicLaunch(
                    summary = targetSummary,
                    originRect = originRect,
                    initialCoverBitmap = cachedCover,
                    skipOpenHeroAnimation = instant,
                    sourceBookId = sourceBookId,
                ),
            )
        }
    }

    // Live debounced direct-ID / comic-URL resolution across all enabled Venera sources (`idMatch` / `linkToId`)
    LaunchedEffect(searchExpanded, isShowingSearch, searchQuery, enabledSources.map { it.key }) {
        val q = searchQuery.trim()
        if (!searchExpanded || isShowingSearch || q.length < 3 || enabledSources.isEmpty()) {
            directMatches = emptyList()
            directMatchLoading = false
            return@LaunchedEffect
        }
        val looksDirectCandidate = q.startsWith("http://", ignoreCase = true) ||
            q.startsWith("https://", ignoreCase = true) ||
            Regex("^(?:jm)?\\d{3,10}$", RegexOption.IGNORE_CASE).matches(q) ||
            enabledSources.any { src ->
                val pattern = src.idMatch?.takeIf { it.isNotBlank() } ?: return@any false
                runCatching { Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(q) }.getOrDefault(false)
            }
        if (!looksDirectCandidate) {
            directMatches = emptyList()
            directMatchLoading = false
            return@LaunchedEffect
        }
        delay(340)
        directMatches = emptyList()
        directMatchLoading = true
        try {
            repo.resolveDirectComicCandidates(q) { resolved ->
                withContext(Dispatchers.Main) {
                    val exists = directMatches.any { it.sourceKey == resolved.sourceKey && it.id == resolved.id }
                    if (!exists) {
                        directMatches = directMatches + resolved
                    }
                }
            }
        } finally {
            directMatchLoading = false
        }
    }

    // Scheme 3A: Show 44dp Liquid Glass Pagination Bar in Explore OR Tag-Category browse; collapse cleanly whenever Search is open!
    val showPaginationBar = browseMode == OnlineBrowseMode.Comic &&
        !searchExpanded &&
        (activeTagCategory != null || activeExploreSource != null)
    val paginationBarExpandAnim = remember { Animatable(if (showPaginationBar) 1f else 0f) }
    LaunchedEffect(showPaginationBar, powerSave) {
        val target = if (showPaginationBar) 1f else 0f
        if (powerSave) {
            paginationBarExpandAnim.snapTo(target)
        } else {
            paginationBarExpandAnim.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
            )
        }
    }

    // Recent searches now live inside the `search_typing` FlowRow wall below the search bar (never a cramped 1-row strip!)
    val showRecentStrip = false
    val recentStripExpandAnim = remember { Animatable(0f) }

    val headerBaseTop = topInset + 10.dp + 44.dp
    // Uniform 12.dp vertical rhythm across Top Capsule -> Search Bar -> Recent Chips -> Segmented Track -> Content!
    val searchSlotFullHeightDp = 56.dp   // 12.dp top gap + 44.dp search pill
    val recentStripFullHeightDp = 42.dp  // 12.dp top gap + 30.dp chip row
    val paginationBarFullHeightDp = 56.dp // 12.dp top gap + 44.dp pagination pill (1:1 Shelf segmented bar!)
    // Baseline clearance when Pagination Bar is visible (Explore mode) — 1:1 identical to Shelf `topEdgeClearance`!
    val exploreTopEdgeClearance = headerBaseTop + 12.dp + 44.dp + 12.dp
    val dynamicChromeBottomDp = headerBaseTop +
        searchSlotFullHeightDp * searchExpandAnim.value.coerceIn(0f, 1f) +
        recentStripFullHeightDp * recentStripExpandAnim.value.coerceIn(0f, 1f) +
        paginationBarFullHeightDp * paginationBarExpandAnim.value.coerceIn(0f, 1f) +
        12.dp
    val searchShiftDp = searchSlotFullHeightDp * searchExpandAnim.value.coerceIn(0f, 1f) +
        recentStripFullHeightDp * recentStripExpandAnim.value.coerceIn(0f, 1f)

    val savedWebComics = remember(libraryBooks) {
        libraryBooks.filter { it.format == BookFormat.webComic }
            .sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }
    }
    val savedWebComicsByKey = remember(savedWebComics) {
        savedWebComics.mapNotNull { book ->
            val meta = book.remoteComicMeta ?: return@mapNotNull null
            "${meta.sourceKey}::${meta.comicId}" to book
        }.toMap()
    }

    val topSkylightBrush = remember(palette.primary, palette.isLight) {
        val peakAlpha = if (palette.isLight) 0.085f else 0.095f
        Brush.verticalGradient(
            0.00f to palette.primary.copy(alpha = peakAlpha),
            0.52f to palette.primary.copy(alpha = peakAlpha * 0.36f),
            1.00f to Color.Transparent,
        )
    }

    // Only attach full-screen Vitro offscreen FBOs when an actual consumer (popover or search bar)
    // is active: eliminates TWO redundant 1080x2400 offscreen FBO passes during Explore browsing,
    // 3D Flip (`在读 ↔ 漫画`), and Detail Hero open/close!
    val anyPopoverBackdropActive by remember(
        flipHost,
        useRealtimeBackdrop,
    ) {
        derivedStateOf {
            useRealtimeBackdrop && (
                showCategoryPanel ||
                    categoryPanelPresenting ||
                    showPageJumpMenu ||
                    pageJumpPopoverPresenting ||
                    categoryAnchorVisibility < 0.995f ||
                    pageJumpAnchorVisibility < 0.995f ||
                    flipHost?.showSourceMenuState?.value == true ||
                    flipHost?.sourceMenuPresentingState?.value == true ||
                    flipHost?.showModeMenuState?.value == true ||
                    flipHost?.showMoreMenuState?.value == true ||
                    flipHost?.rightActionMenuPresentingState?.value == true
                )
        }
    }
    val needLocalWallBackdrop by remember(
        useRealtimeBackdrop,
        sharedTopChromeHostTop,
        searchExpanded,
    ) {
        derivedStateOf {
            useRealtimeBackdrop && (
                sharedTopChromeHostTop == null ||
                    searchExpanded ||
                    searchExpandAnim.value > 0.001f ||
                    recentStripExpandAnim.value > 0.001f
                )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(if (anyPopoverBackdropActive) Modifier.glassBackdrop(popoverBackdrop) else Modifier)
            .background(canvasBg),
    ) {
        val containerWidthDp = maxWidth
        val containerHeightDp = maxHeight

        // 1:1 PIXEL-IDENTICAL copy of Shelf Paged 3-column grid (`ShelfBookGridPager.kt:252-275`) —
        // Row 1, Row 2, Row 3 Y-coordinates, cover heights & 12dp rowGap match Shelf PIXEL-FOR-PIXEL!
        val colGapDp = 13.dp
        val rowGapDp = 12.dp
        val stackHeadroomDp = 5.dp
        val captionHeightDp = 34.dp
        val topStartDp = exploreTopEdgeClearance + 4.dp
        val dockTopDp = containerHeightDp - dockPillTopFromBottom
        val availStageHeightDp = (dockTopDp - topStartDp - 8.dp).coerceAtLeast(380.dp)
        val gridWidthDp = (containerWidthDp - 40.dp).coerceAtLeast(240.dp)
        val naturalCellWDp = ((gridWidthDp - colGapDp * 2f) / 3f).coerceAtLeast(70.dp)
        val maxRowSlotHDp = ((availStageHeightDp - rowGapDp * 2f) / 3f).coerceAtLeast(120.dp)
        val coverHeightDp = minOf(
            naturalCellWDp * 1.38f,
            (maxRowSlotHDp - stackHeadroomDp - captionHeightDp).coerceAtLeast(88.dp),
        )
        val rowCellHeightDp = stackHeadroomDp + coverHeightDp + captionHeightDp
        val pageContentHeightDp = (rowCellHeightDp * 3f + rowGapDp * 2f).coerceAtMost(availStageHeightDp)
        val extraStageSlackDp = (availStageHeightDp - pageContentHeightDp).coerceAtLeast(0.dp)
        val gridBasePageTopDp = topStartDp + extraStageSlackDp * 0.28f
        val pagePitchDp = (dockTopDp - gridBasePageTopDp + 10.dp).coerceAtLeast(pageContentHeightDp + 16.dp)
        val row4DockAlignSpacerDp = (pagePitchDp - pageContentHeightDp - rowGapDp * 2f).coerceAtLeast(0.dp)
        val listTopPadding = (if (viewMode == OnlineComicViewMode.Grid3) gridBasePageTopDp else topStartDp) + searchShiftDp

        // Exact 3-row-flush Shelf List sizing (`ShelfBookGridPager.kt:536-548`)!
        val listTopDividerDp = exploreTopEdgeClearance + 2.dp
        val listAvailStageHeightDp = (dockTopDp - listTopDividerDp).coerceAtLeast(420.dp)
        val listRowSlotHeightDp = (listAvailStageHeightDp / 3f).coerceAtLeast(140.dp)
        val listRowVerticalPadDp = ((listRowSlotHeightDp - 158.dp) * 0.5f).coerceIn(14.dp, 26.dp)
        val listCoverWidthDp = ((listRowSlotHeightDp - listRowVerticalPadDp * 2).coerceAtLeast(112.dp).value * 0.67f).dp
        val listDividerStartIndentDp = listCoverWidthDp + 20.dp
        val listRowDividerColor = if (palette.isLight) {
            Color(0xFF3C3C43).copy(alpha = 0.12f)
        } else {
            Color.White.copy(alpha = 0.11f)
        }

        // ── Layer 1: Scrollable Open-Canvas Content captured by localWallBackdrop
        //    CRITICAL: glassBackdrop MUST precede background(canvasBg) so canvasBg is recorded inside the backdrop! ──
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (needLocalWallBackdrop) Modifier.glassBackdrop(localWallBackdrop) else Modifier)
                .background(canvasBg),
        ) {
            // Top ambient skylight glow is rendered in Layer 1.5 (ABOVE scroll fade mask) so scrolling never erases it!
            if (isDark) {
                DitheredDockBottomThemeGlow(
                    accentColor = palette.primary,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(dockBottom + 146.dp),
                )
            }

            if (browseMode == OnlineBrowseMode.LightNovel) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = listTopPadding + 16.dp,
                            start = 20.dp,
                            end = 20.dp,
                            bottom = dockBottom + 96.dp,
                        ),
                ) {
                    LiquidGlassEmptyStateCard(
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        iconTint = accent,
                        title = "在线轻小说书源",
                        body = "轻小说在线源正在接入中，可先切回漫画浏览或搜索。",
                        ctaLabel = "切换到漫画",
                        onCtaClick = { flipHost?.setBrowseMode(OnlineBrowseMode.Comic) },
                        palette = palette,
                        accent = accent,
                        ctaInk = ctaInk,
                        bottomClearance = 0.dp,
                    )
                }
            } else if (enabledSources.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = listTopPadding + 16.dp,
                            start = 20.dp,
                            end = 20.dp,
                            bottom = dockBottom + 96.dp,
                        ),
                ) {
                    LiquidGlassEmptyStateCard(
                        icon = Icons.Rounded.Extension,
                        iconTint = accent,
                        title = "还没有启用漫画书源",
                        body = "前往「书源管理」一键添加 Venera 漫画源即可浏览与搜索。",
                        ctaLabel = "打开书源管理",
                        onCtaClick = { flipHost?.onOpenComicSourcesSettings?.invoke() },
                        palette = palette,
                        accent = accent,
                        ctaInk = ctaInk,
                        bottomClearance = 0.dp,
                    )
                }
            } else {
                // Shelf-identical transitionSpec:
                // - Tab switch -> pure opaque horizontal slide (ZERO translucent flash!)
                // - ViewMode switch (Grid <-> List) or Explore <-> Search -> crisp pure fadeIn+scaleIn(0.98f) (ZERO sideways jump!)
                val activeSingleSearchKey = when {
                    !isShowingSearch -> null
                    expandedSearchSourceKey != null -> expandedSearchSourceKey
                    else -> null
                }
                val tagCat = if (!searchExpanded) activeTagCategory else null
                val modeTag = when {
                    searchExpanded && !isShowingSearch -> "search_typing"
                    !isShowingSearch && tagCat != null -> "tag_cat_${tagCat.sourceKey}_${tagCat.category}"
                    !isShowingSearch -> "explore"
                    activeSingleSearchKey != null -> "search_single_$activeSingleSearchKey"
                    else -> "search_grouped"
                }
                val transitionKey = remember(modeTag, activeExploreSource?.key, explorePage, tagCat?.page, viewMode) {
                    val activePageNum = when {
                        searchExpanded -> 0
                        tagCat != null -> tagCat.page
                        else -> explorePage
                    }
                    val activeTabId = when {
                        searchExpanded -> modeTag
                        tagCat != null -> "tag_${tagCat.sourceKey}_${tagCat.category}_p${tagCat.page}"
                        else -> "${activeExploreSource?.key ?: "none"}_p$explorePage"
                    }
                    ComicFeedTransitionKey(
                        modeTag = modeTag,
                        tabIndex = activePageNum,
                        tabId = activeTabId,
                        viewMode = viewMode,
                    )
                }
                val sharedShimmerClock = rememberOnlineComicShimmerClock(powerSave = powerSave)
                CompositionLocalProvider(LocalOnlineComicShimmerClock provides sharedShimmerClock) {
                AnimatedContent(
                    targetState = transitionKey,
                    transitionSpec = {
                        val isSameSourcePageTurn = (targetState.modeTag == "explore" || targetState.modeTag.startsWith("tag_cat_")) &&
                            targetState.modeTag == initialState.modeTag &&
                            targetState.viewMode == initialState.viewMode &&
                            targetState.tabId.substringBefore("_p") == initialState.tabId.substringBefore("_p") &&
                            targetState.tabIndex != initialState.tabIndex
                        if (isSameSourcePageTurn) {
                            val slideSpec = spring<IntOffset>(
                                dampingRatio = 0.82f,
                                stiffness = 460f,
                                visibilityThreshold = IntOffset(1, 1),
                            )
                            val forward = targetState.tabIndex > initialState.tabIndex
                            if (forward) {
                                slideInHorizontally(slideSpec) { w -> w } togetherWith
                                    slideOutHorizontally(slideSpec) { w -> -w }
                            } else {
                                slideInHorizontally(slideSpec) { w -> -w } togetherWith
                                    slideOutHorizontally(slideSpec) { w -> w }
                            }
                        } else {
                            (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.98f, animationSpec = tween(200, easing = FastOutSlowInEasing))) togetherWith
                                fadeOut(tween(130, easing = FastOutSlowInEasing))
                        }
                    },
                    label = "comicSegmentFeedTransition",
                    modifier = Modifier.fillMaxSize(),
                ) { target ->
                    if (target.modeTag == "search_typing") {
                        // ── Clean Search Canvas: multi-row FlowRow search history when empty; smoothly swaps to direct-ID matches (JM / nhentai / URL) right below search bar when typing! ──
                        val typingListState = rememberLazyListState()
                        SideEffect { activeFeedScrollCheckRef[0] = { typingListState.isScrollInProgress } }
                        val typingOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)
                        CompositionLocalProvider(LocalOverscrollFactory provides null) {
                            LazyColumn(
                                state = typingListState,
                                contentPadding = PaddingValues(
                                    top = dynamicChromeBottomDp + 6.dp,
                                    start = 20.dp,
                                    end = 20.dp,
                                    bottom = dockBottom + 24.dp,
                                ),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(typingOverscrollMod),
                            ) {
                                if (searchQuery.isBlank()) {
                                    if (searchHistory.isNotEmpty()) {
                                        item(key = "typing_history_header") {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(bottom = 10.dp),
                                            ) {
                                                Text(
                                                    text = "最近搜索",
                                                    color = palette.text.copy(alpha = 0.68f),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .height(26.dp)
                                                        .glassPressable(
                                                            onClick = {
                                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                searchHistory = emptyList()
                                                                saveOnlineSearchHistory(context, emptyList())
                                                            },
                                                            shape = CircleShape,
                                                            tier = GlassPressTier.CapsuleItem,
                                                            isDarkSurface = isDark,
                                                        )
                                                        .padding(horizontal = 8.dp),
                                                ) {
                                                    Text(
                                                        text = "清空",
                                                        color = palette.muted.copy(alpha = 0.78f),
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium,
                                                    )
                                                }
                                            }
                                        }
                                        item(key = "typing_history_flow") {
                                            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                                            androidx.compose.foundation.layout.FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                searchHistory.forEach { kw ->
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .height(32.dp)
                                                            .glassPressable(
                                                                onClick = {
                                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    runSearch(kw)
                                                                },
                                                                shape = CircleShape,
                                                                tier = GlassPressTier.CapsuleItem,
                                                                isDarkSurface = isDark,
                                                            )
                                                            .ios27GlassSurface(
                                                                shape = CircleShape,
                                                                palette = palette,
                                                                style = readingStyle,
                                                                variant = Ios27GlassVariant.SubtlePill,
                                                                backdrop = null,
                                                                isInteractive = false,
                                                                showContrastBorder = false,
                                                                showFingerHighlight = false,
                                                            )
                                                            .padding(horizontal = 13.dp),
                                                    ) {
                                                        Text(
                                                            text = kw.displayAppZh(),
                                                            color = palette.text,
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    item(key = "typing_direct_hint") {
                                        Text(
                                            text = "输入关键词搜索全部书源，或输入 JM / nhentai 车号与链接直达",
                                            color = palette.muted.copy(alpha = 0.56f),
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = if (searchHistory.isNotEmpty()) 18.dp else 8.dp),
                                        )
                                    }
                                } else {
                                    if (directMatchLoading && directMatches.isEmpty()) {
                                        item(key = "direct_id_loading") {
                                            OnlineComicDirectIdSkeleton(
                                                cardHeight = listRowSlotHeightDp,
                                                rowVerticalPad = listRowVerticalPadDp,
                                                palette = palette,
                                            )
                                        }
                                    }
                                    if (directMatches.isNotEmpty()) {
                                        item(key = "direct_id_header") {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(bottom = 4.dp),
                                            ) {
                                                Text(
                                                    text = "直达漫画",
                                                    color = palette.text.copy(alpha = 0.72f),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                if (directMatchLoading) {
                                                    CircularProgressIndicator(
                                                        color = accent,
                                                        strokeWidth = 1.8.dp,
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                }
                                            }
                                        }
                                        lazyItems(
                                            items = directMatches,
                                            key = { "direct_${it.sourceKey}_${it.id}" },
                                        ) { comic ->
                                            val comicKey = "${comic.sourceKey}::${comic.id}"
                                            OnlineComicListRow(
                                                comic = comic,
                                                existingBook = savedWebComicsByKey[comicKey],
                                                cardHeight = listRowSlotHeightDp,
                                                rowVerticalPad = listRowVerticalPadDp,
                                                showDivider = true,
                                                dividerStartIndentDp = listDividerStartIndentDp,
                                                dividerColor = listRowDividerColor,
                                                showSourceBadge = true,
                                                repo = repo,
                                                palette = palette,
                                                heroSlotAlphaProvider = heroSlotAlphaProvider,
                                                liveCoverRects = liveComicCoverRects,
                                                onSelect = { originRect, coverBmp ->
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    focusManager.clearFocus()
                                                    keyboardController?.hide()
                                                    launchOnlineComicDetail(
                                                        ActiveOnlineComicLaunch(
                                                            summary = comic,
                                                            originRect = originRect,
                                                            initialCoverBitmap = coverBmp,
                                                        ),
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (target.modeTag == "search_grouped") {
                        // ── Scheme A Grouped Per-Source Horizontal Carousels (Upgraded 图 3!) ──
                        val nonEmptySections = searchSections.filter { it.comics.isNotEmpty() }
                        val pendingSections = searchSections.filter { it.loading }
                        val pendingCount = pendingSections.size
                        val allFinishedEmpty = pendingCount == 0 && nonEmptySections.isEmpty()
                        val groupedListState = rememberLazyListState()
                        SideEffect { activeFeedScrollCheckRef[0] = { groupedListState.isScrollInProgress } }
                        val groupedScrolled by remember(groupedListState) {
                            derivedStateOf {
                                groupedListState.firstVisibleItemIndex > 0 || groupedListState.firstVisibleItemScrollOffset > 0
                            }
                        }
                        val groupedTopFadeHeightDp = topInset + 10.dp + 44.dp + 24.dp
                        val groupedTopFadeBrush = remember(canvasBg) {
                            Brush.verticalGradient(
                                0.00f to canvasBg,
                                0.42f to canvasBg.copy(alpha = 0.92f),
                                0.76f to canvasBg.copy(alpha = 0.48f),
                                1.00f to Color.Transparent,
                            )
                        }

                        Box(modifier = Modifier.fillMaxSize()) {
                        val groupedOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)
                        CompositionLocalProvider(LocalOverscrollFactory provides null) {
                        LazyColumn(
                            state = groupedListState,
                            contentPadding = PaddingValues(
                                top = dynamicChromeBottomDp + 4.dp,
                                bottom = (if (searchExpanded) dockBottom + 24.dp else dockPillTopFromBottom + 20.dp),
                            ),
                            verticalArrangement = Arrangement.spacedBy(22.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .then(groupedOverscrollMod),
                        ) {
                            if (allFinishedEmpty) {
                                item(key = "grouped_search_empty") {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 72.dp, horizontal = 24.dp),
                                    ) {
                                        Text(
                                            text = searchSections.firstNotNullOfOrNull { it.error } ?: "未找到相关漫画",
                                            color = palette.muted,
                                            fontSize = 13.5.sp,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            } else {
                                // Unified stable key per source (`sec_${sourceKey}`) with smooth
                                // AnimatedContent crossfade (skeleton -> results) and LazyColumn
                                // animateItem fadeOut + placement spring when empty sources dismiss!
                                val orderedVisibleSections = nonEmptySections + pendingSections
                                lazyItems(
                                    items = orderedVisibleSections,
                                    key = { "sec_${it.sourceKey}" },
                                ) { section ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem(
                                                fadeInSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                                fadeOutSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                                placementSpec = spring(dampingRatio = 0.84f, stiffness = 460f),
                                            ),
                                    ) {
                                        AnimatedContent(
                                            targetState = section.comics.isNotEmpty(),
                                            transitionSpec = {
                                                fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)) togetherWith
                                                    fadeOut(tween(durationMillis = 150, easing = FastOutSlowInEasing))
                                            },
                                            label = "searchSourceSkeletonToResult",
                                        ) { hasResults ->
                                            if (!hasResults) {
                                                OnlineComicSearchPendingSourceSkeletonSection(
                                                    sourceName = section.sourceName,
                                                    palette = palette,
                                                )
                                            } else {
                                                Column(modifier = Modifier.fillMaxWidth()) {
                                                    val canDrillDown = section.comics.size > 3 || section.hasMore
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .then(
                                                                if (canDrillDown) {
                                                                    Modifier.clickable(
                                                                        interactionSource = remember { MutableInteractionSource() },
                                                                        indication = null,
                                                                    ) {
                                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                        expandedSearchSourceKey = section.sourceKey
                                                                    }
                                                                } else {
                                                                    Modifier
                                                                },
                                                            )
                                                            .padding(horizontal = 20.dp, vertical = 2.dp),
                                                    ) {
                                                        Text(
                                                            text = section.sourceName.displayAppZh(),
                                                            color = palette.text,
                                                            fontSize = 17.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Spacer(modifier = Modifier.width(7.dp))
                                                        Text(
                                                            text = if (section.hasMore) "${section.comics.size}+" else "${section.comics.size}",
                                                            color = palette.muted,
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Medium,
                                                        )
                                                        Spacer(modifier = Modifier.weight(1f))
                                                        if (canDrillDown) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.ChevronRight,
                                                                contentDescription = "查看全部",
                                                                tint = palette.muted.copy(alpha = 0.80f),
                                                                modifier = Modifier.size(20.dp),
                                                            )
                                                        }
                                                    }

                                                    Spacer(modifier = Modifier.height(10.dp))

                                                    LazyRow(
                                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                        modifier = Modifier.fillMaxWidth(),
                                                    ) {
                                                        lazyItems(
                                                            items = section.comics.take(15),
                                                            key = { "${it.sourceKey}_${it.id}" },
                                                        ) { comic ->
                                                            OnlineComicHorizontalSearchCard(
                                                                comic = comic,
                                                                repo = repo,
                                                                palette = palette,
                                                                heroSlotAlphaProvider = heroSlotAlphaProvider,
                                                                liveCoverRects = liveComicCoverRects,
                                                                onSelect = { originRect, coverBmp ->
                                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    launchOnlineComicDetail(
                                                                        ActiveOnlineComicLaunch(
                                                                            summary = comic,
                                                                            originRect = originRect,
                                                                            initialCoverBitmap = coverBmp,
                                                                        ),
                                                                    )
                                                                },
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
                        val groupedFadeAlpha by animateFloatAsState(
                            targetValue = if (groupedScrolled) 1f else 0f,
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                            label = "groupedTopFadeAlpha",
                        )
                        if (groupedFadeAlpha > 0.004f) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(groupedTopFadeHeightDp)
                                    .graphicsLayer { alpha = groupedFadeAlpha }
                                    .background(groupedTopFadeBrush),
                            )
                        }
                        }
                    } else {
                        // ── Explore Feed, Tag-Category Feed, OR Single-Source Expanded Search Results (Grid3 / List1) ──
                        val singleSearchSec = activeSingleSearchKey?.let { key ->
                            searchSections.firstOrNull { it.sourceKey == key }
                        }
                        val isSingleSearch = target.modeTag.startsWith("search_single_")
                        val isTagCategory = target.modeTag.startsWith("tag_cat_") && tagCat != null
                        val currentExploreTabId = "${activeExploreSource?.key ?: "none"}_p$explorePage"
                        val currentTagTabId = tagCat?.let { "tag_${it.sourceKey}_${it.category}_p${it.page}" }
                        val activeComics = when {
                            isSingleSearch -> singleSearchSec?.comics.orEmpty()
                            isTagCategory -> tagSnapshotsByTabId[target.tabId]
                                ?: if (target.tabId == currentTagTabId) tagCat!!.comics else emptyList()
                            else -> exploreSnapshotsByTabId[target.tabId]
                                ?: if (target.tabId == currentExploreTabId && !exploreLoading) exploreComics else emptyList()
                        }
                        val activeLoading = when {
                            isSingleSearch -> singleSearchSec?.loading == true
                            isTagCategory -> (target.tabId == currentTagTabId && tagCat!!.loading) && activeComics.isEmpty()
                            else -> (target.tabId == currentExploreTabId && exploreLoading) && activeComics.isEmpty()
                        }
                        val activeHasMore = if (isSingleSearch) (singleSearchSec?.hasMore == true) else false
                        val activeLoadingMore = if (isSingleSearch) (singleSearchSec?.loadingMore == true) else false
                        val activePageHasNext = when {
                            isTagCategory -> tagCat!!.hasMore
                            !isSingleSearch -> exploreHasMore
                            else -> false
                        }
                        val activeNextPageNumber = if (isTagCategory) (tagCat!!.page + 1) else (explorePage + 1)
                        val columnsCount = if (target.viewMode == OnlineComicViewMode.Grid3) 3 else 1
                        val feedGridState = rememberLazyGridState()
                        SideEffect { activeFeedScrollCheckRef[0] = { feedGridState.isScrollInProgress } }

                        // Scheme 5B: Breadcrumb lives in the top-left capsule (`‹ Komiic | 8本`), so ALL 3 feeds
                        // (Explore, Tag Category, Single-Source Drill-Down) share pixel-identical Shelf alignment!
                        val effectiveTopPadding = when {
                            columnsCount == 3 && !isSingleSearch -> listTopPadding
                            columnsCount == 3 && isSingleSearch -> gridBasePageTopDp
                            else -> if (isSingleSearch) listTopDividerDp else (listTopDividerDp + searchShiftDp)
                        }
                        val horizontalFeedPadding = 20.dp
                        val topFadeHeightDp = topInset + 10.dp + 44.dp + 24.dp
                        val topFadeOverlayBrush = remember(canvasBg) {
                            Brush.verticalGradient(
                                0.00f to canvasBg,
                                0.42f to canvasBg.copy(alpha = 0.92f),
                                0.76f to canvasBg.copy(alpha = 0.48f),
                                1.00f to Color.Transparent,
                            )
                        }
                        val feedOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)
                        SideEffect {
                            val slidingNow = transition.currentState != transition.targetState
                            if (isFeedSlideTransitioningState.value != slidingNow) {
                                isFeedSlideTransitioningState.value = slidingNow
                            }
                        }
                        // Reuse the single feed-level on-demand shimmer clock for all 27 skeleton blocks
                        // and all loading covers (ZERO rememberInfiniteTransition allocations per page!).
                        val skeletonShimmerActive = activeLoading && activeComics.isEmpty() && !powerSave
                        DisposableEffect(sharedShimmerClock, skeletonShimmerActive) {
                            if (skeletonShimmerActive) {
                                sharedShimmerClock.acquire()
                                onDispose { sharedShimmerClock.release() }
                            } else {
                                onDispose { }
                            }
                        }
                        val sharedSkeletonPhaseProvider: (() -> Float)? = if (skeletonShimmerActive) {
                            remember(sharedShimmerClock) { { sharedShimmerClock.phaseState.floatValue } }
                        } else {
                            null
                        }
                        CompositionLocalProvider(LocalOverscrollFactory provides null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    // Hardware-cache outgoing/incoming page grids as single textures
                                    // during the 240ms horizontal spring slide (0 recompositions!).
                                    compositingStrategy = if (transition.currentState != transition.targetState) {
                                        CompositingStrategy.Offscreen
                                    } else {
                                        CompositingStrategy.Auto
                                    }
                                },
                        ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columnsCount),
                            state = feedGridState,
                            contentPadding = PaddingValues(
                                top = effectiveTopPadding,
                                start = horizontalFeedPadding,
                                end = horizontalFeedPadding,
                                bottom = if (searchExpanded) dockBottom + 24.dp else dockPillTopFromBottom + 16.dp,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(if (columnsCount == 3) colGapDp else 0.dp),
                            verticalArrangement = Arrangement.spacedBy(if (columnsCount == 3) rowGapDp else 0.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .then(feedOverscrollMod),
                        ) {
                            if (isSingleSearch && !activeLoading && activeComics.isEmpty()) {
                                item(key = "search_empty_msg", span = { GridItemSpan(maxLineSpan) }) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 64.dp),
                                    ) {
                                        Text(
                                            text = singleSearchSec?.error ?: "未找到相关漫画",
                                            color = palette.muted,
                                            fontSize = 13.5.sp,
                                        )
                                    }
                                }
                            }

                            if (activeLoading && activeComics.isEmpty()) {
                                val skeletonCount = if (columnsCount == 3) 9 else 3
                                items(
                                    count = skeletonCount,
                                    key = { idx -> "feed_skel_${columnsCount}_$idx" },
                                ) { idx ->
                                    if (columnsCount == 3) {
                                        OnlineComicGridCardSkeleton(
                                            palette = palette,
                                            coverHeightDp = coverHeightDp,
                                            stackHeadroomDp = stackHeadroomDp,
                                            captionHeightDp = captionHeightDp,
                                            rowCellHeightDp = rowCellHeightDp,
                                            sharedPhaseProvider = sharedSkeletonPhaseProvider,
                                        )
                                    } else {
                                        OnlineComicListRowSkeleton(
                                            cardHeight = listRowSlotHeightDp,
                                            rowVerticalPad = listRowVerticalPadDp,
                                            showDivider = idx < skeletonCount - 1,
                                            dividerStartIndentDp = listDividerStartIndentDp,
                                            dividerColor = listRowDividerColor,
                                            palette = palette,
                                            sharedPhaseProvider = sharedSkeletonPhaseProvider,
                                        )
                                    }
                                }
                            } else if (activeComics.isEmpty() && !isSingleSearch) {
                                item(key = "explore_empty_state", span = { GridItemSpan(maxLineSpan) }) {
                                    val rawErr = if (isTagCategory) tagCat?.error.orEmpty() else exploreError.orEmpty()
                                    val isLoginRequired = rawErr.contains("not logged", ignoreCase = true) ||
                                        rawErr.contains("login", ignoreCase = true) ||
                                        rawErr.contains("未登录") ||
                                        rawErr.contains("401") ||
                                        rawErr.contains("unauthorized", ignoreCase = true)
                                    val friendlyMessage = when {
                                        isLoginRequired -> "该书源需要先登录账号才能浏览"
                                        rawErr.isNotBlank() -> rawErr
                                        isTagCategory -> "该标签分类下暂无漫画"
                                        else -> "当前书源暂无发现流内容"
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 72.dp, horizontal = 24.dp),
                                    ) {
                                        Text(
                                            text = friendlyMessage,
                                            color = palette.muted,
                                            fontSize = 13.5.sp,
                                            textAlign = TextAlign.Center,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .height(36.dp)
                                                    .glassPressable(
                                                        onClick = {
                                                            if (isTagCategory && tagCat != null) {
                                                                loadTagCategoryPage(
                                                                    sourceKey = tagCat.sourceKey,
                                                                    sourceName = tagCat.sourceName,
                                                                    displayLabel = tagCat.displayLabel,
                                                                    category = tagCat.category,
                                                                    param = tagCat.param,
                                                                    targetPage = tagCat.page,
                                                                    isDedicatedRanking = tagCat.isDedicatedRanking,
                                                                    optionsOverride = tagCat.selectedOptions,
                                                                    fromCategoryPanel = tagCat.fromCategoryPanel,
                                                                )
                                                            } else {
                                                                loadExplorePage(activeExploreSource, explorePage, forceRefresh = true)
                                                            }
                                                        },
                                                        shape = CircleShape,
                                                        tier = GlassPressTier.CapsuleItem,
                                                        isDarkSurface = isDark,
                                                    )
                                                    .ios27GlassSurface(
                                                        shape = CircleShape,
                                                        palette = palette,
                                                        style = readingStyle,
                                                        variant = Ios27GlassVariant.SubtlePill,
                                                        backdrop = null,
                                                        showContrastBorder = false,
                                                    )
                                                    .padding(horizontal = 16.dp),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Refresh,
                                                        contentDescription = null,
                                                        tint = palette.text,
                                                        modifier = Modifier.size(15.dp),
                                                    )
                                                    Text(
                                                        text = "重试",
                                                        color = palette.text,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                            }
                                            if (isLoginRequired) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .height(36.dp)
                                                        .glassPressable(
                                                            onClick = { flipHost?.onOpenComicSourcesSettings?.invoke() },
                                                            shape = CircleShape,
                                                            tier = GlassPressTier.CapsuleItem,
                                                            isDarkSurface = isDark,
                                                        )
                                                        .background(accent.copy(alpha = if (isDark) 0.24f else 0.14f), CircleShape)
                                                        .padding(horizontal = 16.dp),
                                                ) {
                                                    Text(
                                                        text = "前往登录",
                                                        color = accentOnGlass,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                val insertDockAlignSpacer = target.viewMode == OnlineComicViewMode.Grid3 &&
                                    activeComics.size > 9 &&
                                    row4DockAlignSpacerDp > 0.5.dp
                                val firstBlockCount = if (insertDockAlignSpacer) 9 else activeComics.size
                                items(
                                    count = firstBlockCount,
                                    key = { idx ->
                                        val c = activeComics[idx]
                                        "${if (isSingleSearch) "s" else "e"}_${c.sourceKey}_${c.id}"
                                    },
                                ) { idx ->
                                    val comic = activeComics[idx]
                                    val comicKey = "${comic.sourceKey}::${comic.id}"
                                    if (target.viewMode == OnlineComicViewMode.Grid3) {
                                        OnlineComicGridCard(
                                            comic = comic,
                                            repo = repo,
                                            palette = palette,
                                            coverHeightDp = coverHeightDp,
                                            stackHeadroomDp = stackHeadroomDp,
                                            captionHeightDp = captionHeightDp,
                                            rowCellHeightDp = rowCellHeightDp,
                                            showSourceInSubtitle = false,
                                            heroSlotAlphaProvider = heroSlotAlphaProvider,
                                            liveCoverRects = liveComicCoverRects,
                                            onSelect = { originRect, coverBmp ->
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                launchOnlineComicDetail(
                                                    ActiveOnlineComicLaunch(
                                                        summary = comic,
                                                        originRect = originRect,
                                                        initialCoverBitmap = coverBmp,
                                                    ),
                                                )
                                            },
                                        )
                                    } else {
                                        OnlineComicListRow(
                                            comic = comic,
                                            existingBook = savedWebComicsByKey[comicKey],
                                            cardHeight = listRowSlotHeightDp,
                                            rowVerticalPad = listRowVerticalPadDp,
                                            showDivider = idx < activeComics.lastIndex,
                                            dividerStartIndentDp = listDividerStartIndentDp,
                                            dividerColor = listRowDividerColor,
                                            showSourceBadge = false,
                                            repo = repo,
                                            palette = palette,
                                            heroSlotAlphaProvider = heroSlotAlphaProvider,
                                            liveCoverRects = liveComicCoverRects,
                                            onSelect = { originRect, coverBmp ->
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                launchOnlineComicDetail(
                                                    ActiveOnlineComicLaunch(
                                                        summary = comic,
                                                        originRect = originRect,
                                                        initialCoverBitmap = coverBmp,
                                                    ),
                                                )
                                            },
                                        )
                                    }
                                }
                                if (insertDockAlignSpacer) {
                                    item(key = "row4_dock_align_spacer", span = { GridItemSpan(maxLineSpan) }) {
                                        Spacer(modifier = Modifier.height(row4DockAlignSpacerDp))
                                    }
                                    items(
                                        count = activeComics.size - 9,
                                        key = { relIdx ->
                                            val c = activeComics[relIdx + 9]
                                            "${if (isSingleSearch) "s" else "e"}_${c.sourceKey}_${c.id}"
                                        },
                                    ) { relIdx ->
                                        val comic = activeComics[relIdx + 9]
                                        OnlineComicGridCard(
                                            comic = comic,
                                            repo = repo,
                                            palette = palette,
                                            coverHeightDp = coverHeightDp,
                                            stackHeadroomDp = stackHeadroomDp,
                                            captionHeightDp = captionHeightDp,
                                            rowCellHeightDp = rowCellHeightDp,
                                            showSourceInSubtitle = false,
                                            heroSlotAlphaProvider = heroSlotAlphaProvider,
                                            liveCoverRects = liveComicCoverRects,
                                            onSelect = { originRect, coverBmp ->
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                launchOnlineComicDetail(
                                                    ActiveOnlineComicLaunch(
                                                        summary = comic,
                                                        originRect = originRect,
                                                        initialCoverBitmap = coverBmp,
                                                    ),
                                                )
                                            },
                                        )
                                    }
                                }

                                // Scheme B Borderless Translucent Stacked-Deck Cover-Shaped "下一页" Card in Explore / Tag-Category Grid
                                if (!isSingleSearch && target.viewMode == OnlineComicViewMode.Grid3 && activePageHasNext && activeComics.isNotEmpty()) {
                                    item(key = "explore_next_page_deck_card") {
                                        OnlineComicNextPageDeckCard(
                                            nextPageNumber = activeNextPageNumber,
                                            isLoading = activeLoading,
                                            palette = palette,
                                            coverHeightDp = coverHeightDp,
                                            stackHeadroomDp = stackHeadroomDp,
                                            captionHeightDp = captionHeightDp,
                                            rowCellHeightDp = rowCellHeightDp,
                                            onClick = {
                                                if (!activeLoading && activePageHasNext) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (isTagCategory && tagCat != null) {
                                                        loadTagCategoryPage(
                                                            sourceKey = tagCat.sourceKey,
                                                            sourceName = tagCat.sourceName,
                                                            displayLabel = tagCat.displayLabel,
                                                            category = tagCat.category,
                                                            param = tagCat.param,
                                                            targetPage = tagCat.page + 1,
                                                            isDedicatedRanking = tagCat.isDedicatedRanking,
                                                            optionsOverride = tagCat.selectedOptions,
                                                            fromCategoryPanel = tagCat.fromCategoryPanel,
                                                        )
                                                    } else {
                                                        loadExplorePage(activeExploreSource, explorePage + 1)
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }

                                if (activeHasMore) {
                                    item(key = "load_more_footer", span = { GridItemSpan(maxLineSpan) }) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 12.dp, bottom = 8.dp),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .height(38.dp)
                                                    .glassPressable(
                                                        onClick = {
                                                            if (isSingleSearch && singleSearchSec != null) {
                                                                loadMoreSourceSearch(singleSearchSec.sourceKey)
                                                            }
                                                        },
                                                        shape = CircleShape,
                                                        tier = GlassPressTier.CapsuleItem,
                                                        isDarkSurface = isDark,
                                                    )
                                                    .ios27GlassSurface(
                                                        shape = CircleShape,
                                                        palette = palette,
                                                        style = readingStyle,
                                                        variant = Ios27GlassVariant.SubtlePill,
                                                        backdrop = null,
                                                        showContrastBorder = false,
                                                    )
                                                    .padding(horizontal = 22.dp),
                                            ) {
                                                if (activeLoadingMore) {
                                                    CircularProgressIndicator(
                                                        color = accent,
                                                        strokeWidth = 2.dp,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                } else {
                                                    Text(
                                                        text = "加载更多",
                                                        color = palette.text,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        val feedScrolled by remember(feedGridState) {
                            derivedStateOf {
                                feedGridState.firstVisibleItemIndex > 0 || feedGridState.firstVisibleItemScrollOffset > 0
                            }
                        }
                        val feedTopFadeAlpha by animateFloatAsState(
                            targetValue = if (feedScrolled) 1f else 0f,
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                            label = "feedTopFadeAlpha",
                        )
                        if (feedTopFadeAlpha > 0.004f) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(topFadeHeightDp)
                                    .graphicsLayer { alpha = feedTopFadeAlpha }
                                    .background(topFadeOverlayBrush),
                            )
                        }
                        }
                        }
                    }
                }
                }
            }
            // Persistent Top Ambient Skylight Glow inside Layer 1 (ABOVE scroll fade mask so scrolling never erases it,
            // AND captured inside localWallBackdrop so top glass capsules smoothly refract it!)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(exploreTopEdgeClearance + 44.dp)
                    .background(topSkylightBrush),
            )
        }

        // ── Layer 1.5: StatusBarEdgeVeil (1:1 ShelfScreen.kt:1706-1717) ──
        if (!com.squartor.reader.ui.glass.LocalRootHandlesStatusBarScrim.current) {
            StatusBarEdgeVeil(
                topInset = topInset,
                palette = palette,
                extraFadeDp = 36.dp,
                surfaceColor = canvasBg,
                peakAlphaOverride = if (palette.isLight) 0.42f else 0.38f,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(1.1f),
            )
        }

        // ── Layer 2: Floating Real Vitro Liquid Glass Secondary Chrome (1:1 IDENTICAL to ShelfScreen!) ──
        if (browseMode == OnlineBrowseMode.Comic) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = headerBaseTop)
                    .zIndex(2f),
            ) {
                // 2a. Scheme 1A Clean Search Bar (1:1 ShelfSearchFilterSlot dimensions, NO duplicate inner `×`!)
                val showSearchSlot = searchExpanded || searchExpandAnim.value > 0.001f
                if (showSearchSlot) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                val frac = searchExpandAnim.value.coerceIn(0f, 1f)
                                val visibleHeight = (placeable.height * frac).roundToInt().coerceAtLeast(0)
                                layout(placeable.width, visibleHeight) {
                                    placeable.placeRelative(0, visibleHeight - placeable.height)
                                }
                            },
                    ) {
                        val searchInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 0.dp, start = 20.dp, end = 20.dp)
                                .graphicsLayer {
                                    alpha = (searchExpandAnim.value / 0.85f).coerceIn(0f, 1f)
                                },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .ios27GlassSurface(
                                        shape = CircleShape,
                                        palette = palette,
                                        style = readingStyle,
                                        variant = Ios27GlassVariant.Chrome,
                                        backdrop = effectiveWallBackdrop,
                                        isInteractive = false,
                                        showContrastBorder = false,
                                        suspendVitroBlur = suspendLocalGlass,
                                        showFingerHighlight = false,
                                    )
                                    .clickable(
                                        interactionSource = searchInteraction,
                                        indication = null,
                                        onClick = { runCatching { focusRequester.requestFocus() } },
                                    )
                                    .padding(horizontal = 15.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = palette.text.copy(alpha = if (isDark) 0.65f else 0.56f),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "搜索全部书源、车号或链接…",
                                            color = palette.text.copy(alpha = if (isDark) 0.52f else 0.45f),
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { next ->
                                            flipHost?.searchQueryState?.value = next
                                            if (next.isBlank()) {
                                                searchJob?.cancel()
                                                submittedQuery = ""
                                                searchSections = emptyList()
                                                expandedSearchSourceKey = null
                                            }
                                        },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            color = palette.text,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        cursorBrush = SolidColor(accentOnGlass),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequester),
                                    )
                                }
                            }
                        }
                    }
                }

                // 2b. Compact Single-Row Recent Searches Strip (smooth lockstep expand -> ZERO twitch!)
                val showRecentSlot = showRecentStrip || recentStripExpandAnim.value > 0.001f
                if (showRecentSlot) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                val frac = recentStripExpandAnim.value.coerceIn(0f, 1f)
                                val visibleHeight = (placeable.height * frac).roundToInt().coerceAtLeast(0)
                                layout(placeable.width, visibleHeight) {
                                    placeable.placeRelative(0, visibleHeight - placeable.height)
                                }
                            },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 0.dp)
                                .height(30.dp)
                                .graphicsLayer {
                                    alpha = (recentStripExpandAnim.value / 0.85f).coerceIn(0f, 1f)
                                }
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp),
                        ) {
                            searchHistory.forEach { kw ->
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(30.dp)
                                        .glassPressable(
                                            onClick = { runSearch(kw) },
                                            shape = CircleShape,
                                            tier = GlassPressTier.CapsuleItem,
                                            isDarkSurface = isDark,
                                        )
                                        .ios27GlassSurface(
                                            shape = CircleShape,
                                            palette = palette,
                                            style = readingStyle,
                                            variant = Ios27GlassVariant.SubtlePill,
                                            backdrop = effectiveWallBackdrop,
                                            isInteractive = false,
                                            showContrastBorder = false,
                                            suspendVitroBlur = suspendLocalGlass,
                                            showFingerHighlight = false,
                                        )
                                        .padding(horizontal = 12.dp),
                                ) {
                                    Text(
                                        text = kw.displayAppZh(),
                                        color = palette.text,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(30.dp)
                                    .glassPressable(
                                        onClick = {
                                            searchHistory = emptyList()
                                            saveOnlineSearchHistory(context, emptyList())
                                        },
                                        shape = CircleShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        isDarkSurface = isDark,
                                    )
                                    .padding(horizontal = 8.dp),
                            ) {
                                Text(
                                    text = "清空",
                                    color = palette.muted.copy(alpha = 0.75f),
                                    fontSize = 11.5.sp,
                                )
                            }
                        }
                    }
                }

                // 2c. Scheme 3A: 44dp Liquid Glass Pagination Bar (`‹ 上一页 | 第 1 页 ⌄ | 下一页 ›`),
                //     hosted in SharedTopChromeBar (OUTSIDE pageLayers!) so Tab 0 (Comic) <-> Tab 1 (Shelf)
                //     morphs in-place just like the top capsules! Falls back to inline rendering if standalone.
                val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
                val renderPaginationSlot = showPaginationBar || paginationBarExpandAnim.value > 0.001f
                val activePagedCat = if (!searchExpanded) activeTagCategory else null
                val barPage = activePagedCat?.page ?: explorePage
                val barMaxPage = activePagedCat?.maxPage ?: exploreMaxPage
                val barHasMore = activePagedCat?.hasMore ?: exploreHasMore
                val barLoading = activePagedCat?.loading ?: exploreLoading
                val barCategoryLabel = buildCompactCategoryAnchorLabel(activePagedCat, t2sEnabled)
                val barCategoryActive = activePagedCat != null
                val barCategoryIsRanking = activePagedCat != null && (
                    activePagedCat.isDedicatedRanking ||
                        isRankingLabel(activePagedCat.category) ||
                        isRankingLabel(activePagedCat.displayLabel)
                    )
                val goToBarPage: (Int) -> Unit = { targetP ->
                    val catNow = if (!searchExpanded) activeTagCategory else null
                    if (catNow != null) {
                        loadTagCategoryPage(
                            sourceKey = catNow.sourceKey,
                            sourceName = catNow.sourceName,
                            displayLabel = catNow.displayLabel,
                            category = catNow.category,
                            param = catNow.param,
                            targetPage = targetP,
                            isDedicatedRanking = catNow.isDedicatedRanking,
                            optionsOverride = catNow.selectedOptions,
                            fromCategoryPanel = catNow.fromCategoryPanel,
                        )
                    } else {
                        loadExplorePage(activeExploreSource, targetP)
                    }
                }
                if (sharedTopChromeHost != null) {
                    val latestBarPage = rememberUpdatedState(barPage)
                    val latestBarMaxPage = rememberUpdatedState(barMaxPage)
                    val latestBarHasMore = rememberUpdatedState(barHasMore)
                    val latestBarLoading = rememberUpdatedState(barLoading)
                    val latestBarCatLabel = rememberUpdatedState(barCategoryLabel)
                    val latestBarCatActive = rememberUpdatedState(barCategoryActive)
                    val latestBarCatIsRanking = rememberUpdatedState(barCategoryIsRanking)
                    val latestGoToBarPage = rememberUpdatedState(goToBarPage)
                    val stableComicSecondarySlot = remember(sharedTopChromeHost) {
                        @Composable { livePalette: AppPalette ->
                            val curPage = latestBarPage.value
                            val curMax = latestBarMaxPage.value
                            val curHasMore = latestBarHasMore.value
                            val curLoading = latestBarLoading.value
                            ComicPaginationBarInnerContent(
                                currentPage = curPage,
                                maxPage = curMax,
                                hasNextPage = curHasMore,
                                isLoading = curLoading,
                                palette = livePalette,
                                categoryLabel = latestBarCatLabel.value,
                                categoryActive = latestBarCatActive.value,
                                categoryIsRanking = latestBarCatIsRanking.value,
                                leftVisibilityProvider = { categoryAnchorVisibility },
                                centerVisibilityProvider = { pageJumpAnchorVisibility },
                                onLeftPillPlaced = { rect ->
                                    val prev = categoryAnchorRect
                                    if (prev == null || kotlin.math.abs(prev.left - rect.left) > 1f || kotlin.math.abs(prev.top - rect.top) > 1f || kotlin.math.abs(prev.width - rect.width) > 1f) {
                                        categoryAnchorRect = rect
                                    }
                                },
                                onCategoryClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showPageJumpMenu = false
                                    showCategoryPanel = !showCategoryPanel
                                },
                                onNextPage = {
                                    if (curHasMore && !curLoading) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestGoToBarPage.value(curPage + 1)
                                    }
                                },
                                onCenterPillPlaced = { rect ->
                                    val prev = pageJumpAnchorRect
                                    if (prev == null || kotlin.math.abs(prev.left - rect.left) > 1f || kotlin.math.abs(prev.top - rect.top) > 1f || kotlin.math.abs(prev.width - rect.width) > 1f) {
                                        pageJumpAnchorRect = rect
                                    }
                                },
                                onCenterClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showCategoryPanel = false
                                    showPageJumpMenu = !showPageJumpMenu
                                },
                            )
                        }
                    }
                    val stableComicOffsetProvider = remember(searchExpandAnim, recentStripExpandAnim) {
                        {
                            searchSlotFullHeightDp.value * searchExpandAnim.value.coerceIn(0f, 1f) +
                                recentStripFullHeightDp.value * recentStripExpandAnim.value.coerceIn(0f, 1f)
                        }
                    }
                    val stableComicAlphaProvider = remember(paginationBarExpandAnim) {
                        { paginationBarExpandAnim.value.coerceIn(0f, 1f) }
                    }
                    val comicSecondaryVisible = renderPaginationSlot && (activePagedCat != null || activeExploreSource != null)
                    SideEffect {
                        if (sharedTopChromeHost.tab0ComicSecondaryBarContent !== stableComicSecondarySlot) {
                            sharedTopChromeHost.tab0ComicSecondaryBarContent = stableComicSecondarySlot
                        }
                        sharedTopChromeHost.tab0ComicSecondaryBarVisible = comicSecondaryVisible
                        sharedTopChromeHost.tab0ComicSecondaryBarOffsetYDpProvider = stableComicOffsetProvider
                        sharedTopChromeHost.tab0ComicSecondaryBarAlphaProvider = stableComicAlphaProvider
                    }
                    DisposableEffect(sharedTopChromeHost) {
                        onDispose {
                            sharedTopChromeHost.tab0ComicSecondaryBarContent = null
                            sharedTopChromeHost.tab0ComicSecondaryBarVisible = false
                            sharedTopChromeHost.tab0ComicSecondaryBarOffsetYDpProvider = null
                            sharedTopChromeHost.tab0ComicSecondaryBarAlphaProvider = null
                        }
                    }
                } else if (renderPaginationSlot && (activePagedCat != null || activeExploreSource != null)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                val frac = paginationBarExpandAnim.value.coerceIn(0f, 1f)
                                val visibleHeight = (placeable.height * frac).roundToInt().coerceAtLeast(0)
                                layout(placeable.width, visibleHeight) {
                                    placeable.placeRelative(0, visibleHeight - placeable.height)
                                }
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .graphicsLayer {
                                    alpha = (paginationBarExpandAnim.value / 0.85f).coerceIn(0f, 1f)
                                },
                        ) {
                            ComicLiquidPaginationBar(
                                currentPage = barPage,
                                maxPage = barMaxPage,
                                hasNextPage = barHasMore,
                                isLoading = barLoading,
                                palette = palette,
                                backdrop = effectiveWallBackdrop,
                                suspendBlur = suspendLocalGlass,
                                categoryLabel = barCategoryLabel,
                                categoryActive = barCategoryActive,
                                categoryIsRanking = barCategoryIsRanking,
                                leftVisibilityProvider = { categoryAnchorVisibility },
                                centerVisibilityProvider = { pageJumpAnchorVisibility },
                                onLeftPillPlaced = { rect ->
                                    categoryAnchorRect = rect
                                },
                                onCategoryClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showPageJumpMenu = false
                                    showCategoryPanel = !showCategoryPanel
                                },
                                onNextPage = {
                                    if (barHasMore && !barLoading) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        goToBarPage(barPage + 1)
                                    }
                                },
                                onCenterPillPlaced = { rect ->
                                    pageJumpAnchorRect = rect
                                },
                                onCenterClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showCategoryPanel = false
                                    showPageJumpMenu = !showPageJumpMenu
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // ── Popover 0: Center Page-Jump Popover — pure neutral Liquid Glass (includes quick `‹ 上一页` when page > 1!) ──
    val activeJumpPage = activeTagCategory?.takeIf { !searchExpanded }?.page ?: explorePage
    val activeJumpMaxPage = activeTagCategory?.takeIf { !searchExpanded }?.maxPage ?: exploreMaxPage
    val pageJumpItems = remember(activeJumpPage, activeJumpMaxPage, activeExploreSource?.key, activeTagCategory?.category, activeTagCategory?.selectedOptions, accentOnGlass) {
        val knownMax = activeJumpMaxPage?.takeIf { it > 1 }
        val candidates = linkedSetOf<Int>()
        candidates.add(1)
        if (knownMax != null) {
            if (knownMax <= 10) {
                for (p in 1..knownMax) candidates.add(p)
            } else {
                for (p in 1..minOf(5, knownMax)) candidates.add(p)
                for (p in (activeJumpPage - 1)..(activeJumpPage + 2)) {
                    if (p in 1..knownMax) candidates.add(p)
                }
                listOf(10, 20, 50, knownMax).filter { it in 1..knownMax }.forEach { candidates.add(it) }
            }
        } else {
            for (p in 1..maxOf(5, activeJumpPage + 2)) candidates.add(p)
        }
        val jumpToPage: (Int) -> Unit = { targetP ->
            if (targetP != activeJumpPage) {
                val catNow = if (!searchExpanded) activeTagCategory else null
                if (catNow != null) {
                    loadTagCategoryPage(
                        sourceKey = catNow.sourceKey,
                        sourceName = catNow.sourceName,
                        displayLabel = catNow.displayLabel,
                        category = catNow.category,
                        param = catNow.param,
                        targetPage = targetP,
                        isDedicatedRanking = catNow.isDedicatedRanking,
                        optionsOverride = catNow.selectedOptions,
                        fromCategoryPanel = catNow.fromCategoryPanel,
                    )
                } else {
                    loadExplorePage(activeExploreSource, targetP)
                }
            }
        }
        buildList {
            if (activeJumpPage > 1) {
                add(
                    VitroGlassPopoverItem(
                        label = "上一页（第 ${activeJumpPage - 1} 页）",
                        icon = Icons.Rounded.ChevronLeft,
                        selected = false,
                        tint = accentOnGlass,
                        onClick = { jumpToPage(activeJumpPage - 1) },
                    ),
                )
            }
            candidates.sorted().take(10).forEach { targetP ->
                add(
                    VitroGlassPopoverItem(
                        label = if (targetP == 1 && activeJumpPage > 1) "回到第 1 页" else "第 $targetP 页",
                        selected = targetP == activeJumpPage,
                        tint = if (targetP == activeJumpPage) accentOnGlass else Color.Unspecified,
                        onClick = { jumpToPage(targetP) },
                    ),
                )
            }
        }
    }
    val pageJumpAnchorLabel = if (activeJumpMaxPage != null && activeJumpMaxPage > 1) {
        "第 $activeJumpPage / $activeJumpMaxPage 页"
    } else {
        "第 $activeJumpPage 页"
    }
    val pageJumpAnchorContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .height(36.dp)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = pageJumpAnchorLabel,
                color = accentOnGlass,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.sp, FontWeight.Bold),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = accentOnGlass.copy(alpha = 0.78f),
                modifier = Modifier.size(15.dp),
            )
        }
    }
    VitroGlassPopoverMenu(
        visible = showPageJumpMenu,
        anchorBoundsInRoot = pageJumpAnchorRect,
        items = pageJumpItems,
        palette = palette,
        onDismiss = { showPageJumpMenu = false },
        backdrop = effectivePopoverBackdrop,
        width = 176.dp,
        anchorCornerDp = 18.dp,
        anchorContent = pageJumpAnchorContent,
        tintOverride = Color.Unspecified,
        onPresentingChanged = { pageJumpPopoverPresenting = it },
        onOrbVisibilityChanged = { pageJumpAnchorVisibility = it },
    )

    // ── Popover 0B: Left Category & Ranking High-Frost Liquid Glass Morphing Panel (Scheme A: 0 extra grid rows!) ──
    val activeCategoryForAnchor = if (!searchExpanded) activeTagCategory else null
    val categoryAnchorLabel = buildCompactCategoryAnchorLabel(activeCategoryForAnchor, t2sEnabled)
    val categoryAnchorIsActive = activeCategoryForAnchor != null
    val categoryAnchorIsRanking = activeCategoryForAnchor != null && (
        activeCategoryForAnchor.isDedicatedRanking ||
            isRankingLabel(activeCategoryForAnchor.category) ||
            isRankingLabel(activeCategoryForAnchor.displayLabel)
        )
    val categoryAnchorTint = if (categoryAnchorIsActive) {
        if (palette.isLight) palette.accentText else lerpColor(palette.primarySoft, Color.White, 0.22f)
    } else {
        if (palette.isLight) Color(0xFF1F232C) else Color(0xFFF2F4FA)
    }
    val categoryAnchorContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .height(36.dp)
                .padding(horizontal = 10.dp),
        ) {
            Icon(
                imageVector = if (categoryAnchorIsRanking) Icons.Rounded.LocalFireDepartment else Icons.Rounded.GridView,
                contentDescription = null,
                tint = categoryAnchorTint,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = categoryAnchorLabel,
                color = categoryAnchorTint,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(
                    13.sp,
                    if (categoryAnchorIsActive) FontWeight.Bold else FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(1.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = categoryAnchorTint.copy(alpha = 0.72f),
                modifier = Modifier.size(15.dp),
            )
        }
    }
    val categoryTargetSource = activeExploreSource ?: selectedSource ?: enabledSources.firstOrNull()
    val categoryPanelFrostTint = if (isDark) {
        Color(0xFF171A24).copy(alpha = 0.84f)
    } else {
        Color(0xFFF6F5F9).copy(alpha = 0.86f)
    }
    VitroGlassMorphingPanel(
        visible = showCategoryPanel && !searchExpanded && categoryTargetSource != null,
        anchorBoundsInRoot = categoryAnchorRect,
        palette = palette,
        onDismiss = { showCategoryPanel = false },
        backdrop = effectivePopoverBackdrop,
        horizontalMarginDp = 20.dp,
        anchorCornerDp = 18.dp,
        panelCornerDp = 24.dp,
        anchorContent = categoryAnchorContent,
        tintOverride = categoryPanelFrostTint,
        scrimAlpha = if (isDark) 0.34f else 0.16f,
        onPresentingChanged = { categoryPanelPresenting = it },
        onOrbVisibilityChanged = { categoryAnchorVisibility = it },
    ) {
        val src = categoryTargetSource
        if (src != null) {
            val activeSchema = categorySchema?.takeIf { it.sourceKey == src.key }
            OnlineComicCategoryMorphPanelContent(
                source = src,
                schema = activeSchema,
                isLoadingSchema = categorySchemaLoading && activeSchema == null,
                activeCategory = activeCategoryForAnchor,
                palette = palette,
                accentTint = if (palette.isLight) palette.accentText else lerpColor(palette.primarySoft, Color.White, 0.22f),
                onSelectDefaultExplore = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showCategoryPanel = false
                    tagCategoryJob?.cancel()
                    activeTagCategory = null
                },
                onSelectRankingWithOptions = { rankingItem, isDedicated, selectedOpts ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showCategoryPanel = false
                    loadTagCategoryPage(
                        sourceKey = src.key,
                        sourceName = src.name,
                        displayLabel = rankingItem?.displayLabel ?: "排行",
                        category = rankingItem?.label ?: "排行",
                        param = rankingItem?.param,
                        targetPage = 1,
                        isDedicatedRanking = isDedicated,
                        optionsOverride = selectedOpts,
                        fromCategoryPanel = true,
                    )
                },
                onSelectCategoryItem = { item, selectedOpts ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showCategoryPanel = false
                    if (item.itemType == "search") {
                        activeTagCategory = null
                        tagCategoryJob?.cancel()
                        flipHost?.searchExpandedState?.value = true
                        flipHost?.searchQueryState?.value = item.label
                        runSearch(item.label, sourceKeyOverride = src.key)
                    } else {
                        loadTagCategoryPage(
                            sourceKey = src.key,
                            sourceName = src.name,
                            displayLabel = item.displayLabel,
                            category = item.label,
                            param = item.param,
                            targetPage = 1,
                            isDedicatedRanking = false,
                            optionsOverride = selectedOpts,
                            fromCategoryPanel = true,
                        )
                    }
                },
            )
        }
    }

    // ── Popover 1: Top-Left `[ • 漫画 | <当前书源> ⌄ ]` Finger-Tracking Liquid Glass Source Switcher! ──
    if (flipHost != null) {
        val activeSourceKey = selectedSourceKey ?: activeExploreSource?.key
        val orderedSources = remember(enabledSources, explorableSources) {
            explorableSources + enabledSources.filter { s ->
                explorableSources.none { it.key == s.key }
            }
        }
        val leftAnchorRect = flipHost.leftAnchorBoundsState.value.takeIf { it != Rect.Zero }
        val sourceMenuItems = remember(browseMode, orderedSources, activeSourceKey, isShowingSearch, submittedQuery) {
            if (browseMode == OnlineBrowseMode.Comic) {
                orderedSources.map { src ->
                    VitroGlassPopoverItem(
                        label = src.name,
                        icon = Icons.Rounded.Extension,
                        selected = activeSourceKey == src.key,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedSourceKey = src.key
                            expandedSearchSourceKey = null
                            activeTagCategory = null
                            tagCategoryJob?.cancel()
                            if (isShowingSearch) {
                                runSearch(submittedQuery, sourceKeyOverride = null)
                            } else {
                                searchSections = emptyList()
                            }
                        },
                    )
                }
            } else {
                listOf(
                    VitroGlassPopoverItem(
                        label = "切换到漫画书源",
                        icon = Icons.Rounded.Extension,
                        selected = false,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            flipHost.setBrowseMode(OnlineBrowseMode.Comic)
                        },
                    ),
                )
            }
        }
        VitroGlassPopoverMenu(
            visible = flipHost.showSourceMenuState.value,
            anchorBoundsInRoot = leftAnchorRect,
            items = sourceMenuItems,
            palette = palette,
            onDismiss = { flipHost.showSourceMenuState.value = false },
            backdrop = effectivePopoverBackdrop,
            width = 218.dp,
            anchorCornerDp = 22.dp,
            tintOverride = Color.Unspecified,
            onPresentingChanged = { flipHost.sourceMenuPresentingState.value = it },
            onOrbVisibilityChanged = { flipHost.sourceMenuOrbVisState.floatValue = it },
        )

        // Separate presenting/orbVis tracking for Mode & More popovers (1:1 ShelfScreen.kt:1742-1748 & 1848!)
        var modePopoverPresenting by remember { mutableStateOf(false) }
        var morePopoverPresenting by remember { mutableStateOf(false) }
        var modeOrbVisibility by remember { mutableFloatStateOf(1f) }
        var moreOrbVisibility by remember { mutableFloatStateOf(1f) }
        val showModeNow = flipHost.showModeMenuState.value
        val showMoreNow = flipHost.showMoreMenuState.value
        val combinedRightPresenting = showModeNow || modePopoverPresenting || showMoreNow || morePopoverPresenting
        val combinedRightOrbVis = minOf(
            if (showModeNow) 0f else modeOrbVisibility,
            if (showMoreNow) 0f else moreOrbVisibility,
        )
        SideEffect {
            flipHost.rightActionMenuPresentingState.value = combinedRightPresenting
            flipHost.rightActionMenuOrbVisState.floatValue = combinedRightOrbVis
        }

        // ── Popover 2: Top-Right Slot 2 Mode Switcher (`漫画` / `轻小说`) ──
        val modeMenuItems = remember(browseMode) {
            listOf(
                VitroGlassPopoverItem(
                    label = "漫画",
                    icon = Icons.Rounded.Extension,
                    selected = browseMode == OnlineBrowseMode.Comic,
                    onClick = { flipHost.setBrowseMode(OnlineBrowseMode.Comic) },
                ),
                VitroGlassPopoverItem(
                    label = "轻小说",
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    selected = browseMode == OnlineBrowseMode.LightNovel,
                    onClick = { flipHost.setBrowseMode(OnlineBrowseMode.LightNovel) },
                ),
            )
        }
        VitroGlassPopoverMenu(
            visible = showModeNow,
            anchorBoundsInRoot = flipHost.modeAnchorBoundsState.value.takeIf { it != Rect.Zero },
            items = modeMenuItems,
            palette = palette,
            onDismiss = { flipHost.showModeMenuState.value = false },
            backdrop = effectivePopoverBackdrop,
            width = 184.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = Icons.AutoMirrored.Rounded.MenuBook,
            anchorIconSize = 19.dp,
            onPresentingChanged = { modePopoverPresenting = it },
            onOrbVisibilityChanged = { modeOrbVisibility = it },
        )

        // ── Popover 3: Top-Right Slot 3 Display & More (`三列网格` / `列表视图` + `书源管理`) ──
        val moreMenuItems = remember(viewMode) {
            listOf(
                VitroGlassPopoverItem(
                    label = "三列网格",
                    icon = Icons.Rounded.GridView,
                    selected = viewMode == OnlineComicViewMode.Grid3,
                    onClick = { flipHost.setViewMode(OnlineComicViewMode.Grid3) },
                ),
                VitroGlassPopoverItem(
                    label = "列表视图",
                    icon = Icons.AutoMirrored.Rounded.ViewList,
                    selected = viewMode == OnlineComicViewMode.List,
                    onClick = { flipHost.setViewMode(OnlineComicViewMode.List) },
                ),
                VitroGlassPopoverItem(
                    label = "书源管理",
                    icon = Icons.Rounded.Tune,
                    selected = false,
                    onClick = { flipHost.onOpenComicSourcesSettings?.invoke() },
                ),
            )
        }
        VitroGlassPopoverMenu(
            visible = showMoreNow,
            anchorBoundsInRoot = flipHost.moreAnchorBoundsState.value.takeIf { it != Rect.Zero },
            items = moreMenuItems,
            palette = palette,
            onDismiss = { flipHost.showMoreMenuState.value = false },
            backdrop = effectivePopoverBackdrop,
            width = 196.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = Icons.Rounded.MoreHoriz,
            anchorIconSize = 19.dp,
            onPresentingChanged = { morePopoverPresenting = it },
            onOrbVisibilityChanged = { moreOrbVisibility = it },
        )
    }

    // ── Full-Screen Online Comic Detail Page: Mounted BELOW `MainReaderHeroOverlayHost` (`MainOnlineComicDetailSlot`, z=65f)
    //    so clicking Reading flies Hero cover straight out of Detail cover -> Reader & flies back into Detail on exit! ──
    OnlineComicDetailFullScreenHost(
        launch = activeComicLaunch,
        isReaderOpen = isReaderOpen,
        flipHost = flipHost,
        repo = repo,
        palette = palette,
        libraryBooks = libraryBooks,
        availableShelves = flipHost?.availableShelvesState?.value.orEmpty(),
        onHeroSlotStateChanged = { key, _ ->
            if (heroAirborneKeyState.value != key) {
                heroAirborneKeyState.value = key
            }
            if (key == null) {
                flipHost?.detailHeroBookIdState?.value = null
            } else {
                // Re-arm the library source-cover hide state when the close flight starts, and
                // ALWAYS overwrite (including with null when launched from Explore) so a prior
                // library/recent bookId can NEVER stay stuck hidden!
                flipHost?.detailHeroBookIdState?.value = activeComicLaunch?.sourceBookId
            }
        },
        onOpenChapterInReader = { details, chIdx, detailCoverRect ->
            val handler = flipHost?.onUpsertAndOpenComic
            if (handler != null) {
                val entry = handler(details, chIdx, true)
                heroAirborneKeyState.value = null
                flipHost?.detailHeroBookIdState?.value = null
                onOpenBook(entry, detailCoverRect)
            }
        },
        onSaveShelves = { details, includeDefaultShelf, customShelfNames ->
            flipHost?.onSaveComicShelves?.invoke(details, includeDefaultShelf, customShelfNames)
        },
        onCreateShelf = { name ->
            flipHost?.onCreateShelf?.invoke(name)
        },
        onSearchByTag = { sourceKey, namespace, tag ->
            flipHost?.triggerTagSearch(tag = tag, sourceKey = sourceKey, namespace = namespace)
        },
        onDismissFinished = {
            activeComicLaunch = null
            heroAirborneKeyState.value = null
            flipHost?.detailHeroBookIdState?.value = null
            flipHost?.detailHeroBackdropDepthState?.floatValue = 0f
        },
    )
}

/**
 * Inner 3-slot content for the 44dp Apple iOS 26 Liquid Glass Browse Capsule:
 * Clean single-layer layout (`⊞ 分类 ⌄  |  第 1 页 ⌄  |  下一页 ›`) with two hairline vertical
 * dividers, morphing shrink-back-to-text & landing rebound inertia on BOTH left (Category) and center (Page Jump)!
 */
@Composable
internal fun ComicPaginationBarInnerContent(
    currentPage: Int,
    maxPage: Int?,
    hasNextPage: Boolean,
    isLoading: Boolean,
    palette: AppPalette,
    categoryLabel: String = "分类",
    categoryActive: Boolean = false,
    categoryIsRanking: Boolean = false,
    leftVisibilityProvider: () -> Float = { 1f },
    centerVisibilityProvider: () -> Float = { 1f },
    onLeftPillPlaced: (Rect) -> Unit = {},
    onCategoryClick: () -> Unit,
    onNextPage: () -> Unit,
    onCenterPillPlaced: (Rect) -> Unit,
    onCenterClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDarkGlass = !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val accentTint = if (palette.isLight) palette.accentText else lerpColor(palette.primarySoft, Color.White, 0.22f)
    val activeText = if (palette.isLight) Color(0xFF1F232C) else Color(0xFFF2F4FA)
    val disabledText = palette.text.copy(alpha = if (palette.isLight) 0.28f else 0.30f)
    val dividerColor = palette.text.copy(alpha = if (palette.isLight) 0.13f else 0.16f)
    val canGoNext = hasNextPage && !isLoading
    val pageLabel = if (maxPage != null && maxPage > 1) "第 $currentPage / $maxPage 页" else "第 $currentPage 页"
    val leftTint = if (categoryActive) accentTint else activeText

    // C1-continuous kinetic momentum settle (zero snapTo teleport!):
    // Trigger immediately on handoff (`>= 0.15f`) and fire velocity impulse smoothly from resting
    // `(scale = 1f, offset = 0dp)` along the collapse vector (up-left into the top-left anchor).
    val leftLandScale = remember { Animatable(1f) }
    val leftLandOffsetX = remember { Animatable(0f) }
    val leftLandOffsetY = remember { Animatable(0f) }
    var leftWasHidden by remember { mutableStateOf(false) }
    val leftLanded by remember(leftVisibilityProvider) {
        derivedStateOf { leftVisibilityProvider() >= 0.15f }
    }
    LaunchedEffect(leftLanded, powerSave) {
        if (leftLanded) {
            if (leftWasHidden && !powerSave) {
                kotlinx.coroutines.coroutineScope {
                    launch {
                        leftLandScale.snapTo(1f)
                        leftLandScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.56f, stiffness = 460f),
                            initialVelocity = -1.35f,
                        )
                    }
                    launch {
                        leftLandOffsetX.snapTo(0f)
                        leftLandOffsetX.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                            initialVelocity = -84f,
                        )
                    }
                    launch {
                        leftLandOffsetY.snapTo(0f)
                        leftLandOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                            initialVelocity = -92f,
                        )
                    }
                }
            } else {
                leftLandScale.snapTo(1f)
                leftLandOffsetX.snapTo(0f)
                leftLandOffsetY.snapTo(0f)
            }
            leftWasHidden = false
        } else {
            leftWasHidden = true
        }
    }

    // C1-continuous upward momentum settle when page-jump popover collapses back into center anchor.
    val centerLandScale = remember { Animatable(1f) }
    val centerLandOffsetY = remember { Animatable(0f) }
    var centerWasHidden by remember { mutableStateOf(false) }
    val centerLanded by remember(centerVisibilityProvider) {
        derivedStateOf { centerVisibilityProvider() >= 0.15f }
    }
    LaunchedEffect(centerLanded, powerSave) {
        if (centerLanded) {
            if (centerWasHidden && !powerSave) {
                kotlinx.coroutines.coroutineScope {
                    launch {
                        centerLandScale.snapTo(1f)
                        centerLandScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.56f, stiffness = 460f),
                            initialVelocity = -1.35f,
                        )
                    }
                    launch {
                        centerLandOffsetY.snapTo(0f)
                        centerLandOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                            initialVelocity = -92f,
                        )
                    }
                }
            } else {
                centerLandScale.snapTo(1f)
                centerLandOffsetY.snapTo(0f)
            }
            centerWasHidden = false
        } else {
            centerWasHidden = true
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp),
    ) {
        // Left: `⊞ 分类 ⌄` (or active category/ranking label, morphing seamlessly with VitroGlassMorphingPanel!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 3.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) onLeftPillPlaced(coords.boundsInRoot())
                }
                .graphicsLayer {
                    alpha = leftVisibilityProvider().coerceIn(0f, 1f)
                    val s = leftLandScale.value
                    scaleX = s
                    scaleY = s
                    translationX = leftLandOffsetX.value * density
                    translationY = leftLandOffsetY.value * density
                }
                .glassPressable(
                    onClick = onCategoryClick,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = isDarkGlass,
                )
                .padding(horizontal = 6.dp),
        ) {
            Icon(
                imageVector = if (categoryIsRanking) Icons.Rounded.LocalFireDepartment else Icons.Rounded.GridView,
                contentDescription = "分类",
                tint = leftTint,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = categoryLabel,
                color = leftTint,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(
                    13.sp,
                    if (categoryActive) FontWeight.Bold else FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(1.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = leftTint.copy(alpha = 0.72f),
                modifier = Modifier.size(15.dp),
            )
        }

        Box(
            modifier = Modifier
                .width(0.8.dp)
                .height(14.dp)
                .background(dividerColor),
        )

        // Center: Clean borderless `第 X 页 ⌄` quick page-jump trigger (NO nested grey box!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1.06f)
                .fillMaxHeight()
                .padding(vertical = 3.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) onCenterPillPlaced(coords.boundsInRoot())
                }
                .graphicsLayer {
                    alpha = centerVisibilityProvider().coerceIn(0f, 1f)
                    val s = centerLandScale.value
                    scaleX = s
                    scaleY = s
                    translationY = centerLandOffsetY.value * density
                }
                .glassPressable(
                    onClick = onCenterClick,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = isDarkGlass,
                ),
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = isLoading,
                enter = androidx.compose.animation.expandHorizontally(
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                ) + fadeIn(tween(durationMillis = 140)),
                exit = androidx.compose.animation.shrinkHorizontally(
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                ) + fadeOut(tween(durationMillis = 140)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = accentTint,
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
            }
            Text(
                text = pageLabel,
                color = accentTint,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.sp, FontWeight.Bold),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "快速跳页",
                tint = accentTint.copy(alpha = 0.78f),
                modifier = Modifier.size(15.dp),
            )
        }

        Box(
            modifier = Modifier
                .width(0.8.dp)
                .height(14.dp)
                .background(dividerColor),
        )

        // Right: `下一页 ›`
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 3.dp)
                .glassPressable(
                    onClick = onNextPage,
                    enabled = canGoNext,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = isDarkGlass,
                ),
        ) {
            Text(
                text = "下一页",
                color = if (canGoNext) activeText else disabledText,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.sp, FontWeight.SemiBold),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "下一页",
                tint = if (canGoNext) activeText else disabledText,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

/**
 * Scheme 3A — 44dp Apple iOS 26 Liquid Glass Browse Capsule (`⊞ 分类 ⌄ | 第 1 页 ⌄ | 下一页 ›`),
 * matching Shelf's 44dp segmented capsule height & isolated Vitro backdrop architecture 1:1.
 */
@Composable
private fun ComicLiquidPaginationBar(
    currentPage: Int,
    maxPage: Int?,
    hasNextPage: Boolean,
    isLoading: Boolean,
    palette: AppPalette,
    backdrop: io.github.itshedimisawi.vitro.GlassBackdrop?,
    suspendBlur: Boolean,
    categoryLabel: String = "分类",
    categoryActive: Boolean = false,
    categoryIsRanking: Boolean = false,
    leftVisibilityProvider: () -> Float = { 1f },
    centerVisibilityProvider: () -> Float = { 1f },
    onLeftPillPlaced: (Rect) -> Unit = {},
    onCategoryClick: () -> Unit,
    onNextPage: () -> Unit,
    onCenterPillPlaced: (Rect) -> Unit,
    onCenterClick: () -> Unit,
) {
    val readingStyle = LocalReadingStyle.current
    val isolatedTrackBackdrop = rememberIsolatedVitroBackdrop(backdrop)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(44.dp),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    syncVitroBackdropCoordinates(from = backdrop, to = isolatedTrackBackdrop)
                }
                .ios27GlassSurface(
                    shape = CircleShape,
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = isolatedTrackBackdrop,
                    isInteractive = false,
                    showContrastBorder = false,
                    suspendVitroBlur = suspendBlur,
                    showFingerHighlight = false,
                ),
        )
        ComicPaginationBarInnerContent(
            currentPage = currentPage,
            maxPage = maxPage,
            hasNextPage = hasNextPage,
            isLoading = isLoading,
            palette = palette,
            categoryLabel = categoryLabel,
            categoryActive = categoryActive,
            categoryIsRanking = categoryIsRanking,
            leftVisibilityProvider = leftVisibilityProvider,
            centerVisibilityProvider = centerVisibilityProvider,
            onLeftPillPlaced = onLeftPillPlaced,
            onCategoryClick = onCategoryClick,
            onNextPage = onNextPage,
            onCenterPillPlaced = onCenterPillPlaced,
            onCenterClick = onCenterClick,
        )
    }
}

/**
 * Scheme A High-Frost Tabbed Category & Ranking Liquid Glass panel hosted inside [VitroGlassMorphingPanel]:
 * - Top row: Spring-gliding segmented rail (`排行` | `主题`) + right-aligned `✦ 发现` reset pill;
 * - Ranking Tab: Directly renders the source's dynamic `optionList` (Komiic `月/综合`, JM `总/月/周/日排行`,
 *   CopyManga `男频/女频 + 上升最快/最近7天/最近30天/总榜单`), zero extra 3rd row on the main grid!
 * - Theme Tab: High-contrast elevated white/frosted 4-column tag chips (+ active theme sort options if any).
 * - Tapping any item immediately applies and shrinks the panel cleanly back into the left-slot anchor text!
 */
@Composable
private fun OnlineComicCategoryMorphPanelContent(
    source: VeneraSourceRecord,
    schema: VeneraCategorySchema?,
    isLoadingSchema: Boolean,
    activeCategory: ActiveTagCategoryState?,
    palette: AppPalette,
    accentTint: Color,
    onSelectDefaultExplore: () -> Unit,
    onSelectRankingWithOptions: (rankingItem: VeneraCategoryItem?, isDedicated: Boolean, selectedOptions: List<String>) -> Unit,
    onSelectCategoryItem: (item: VeneraCategoryItem, selectedOptions: List<String>?) -> Unit,
) {
    val isDark = !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val haptics = LocalHapticFeedback.current
    val dividerColor = palette.text.copy(alpha = if (isDark) 0.10f else 0.075f)
    // Open borderless translucent pills (NO "大框套小框" solid white boxes inside glass panel!)
    val chipFillIdle = if (isDark) Color.White.copy(alpha = 0.085f) else Color.Black.copy(alpha = 0.055f)
    val chipFillActive = accentTint.copy(alpha = if (isDark) 0.24f else 0.15f)
    val chipBorderActive = accentTint.copy(alpha = if (isDark) 0.50f else 0.40f)
    val chipTextIdle = if (isDark) Color(0xFFEEF1F8) else Color(0xFF1F222A)
    val chipShape = remember { RoundedCornerShape(11.dp) }

    val promotedRankingItem = remember(schema) {
        schema?.parts?.firstNotNullOfOrNull { part ->
            part.items.firstOrNull { isRankingLabel(it.label) || isRankingLabel(it.displayLabel) }
        }
    }
    val hasRankingEntry = promotedRankingItem != null || schema?.supportsDedicatedRanking == true
    val isDedicatedRanking = promotedRankingItem == null && schema?.supportsDedicatedRanking == true
    val rankingOptionGroups = remember(schema, promotedRankingItem, isDedicatedRanking) {
        when {
            promotedRankingItem != null -> schema?.activeOptionGroupsFor(promotedRankingItem.label).orEmpty()
            isDedicatedRanking && schema != null && schema.rankingOptions.isNotEmpty() ->
                listOf(VeneraCategoryOptionGroup(options = schema.rankingOptions))
            else -> emptyList()
        }
    }
    val remainingParts = remember(schema, promotedRankingItem) {
        schema?.parts?.mapNotNull { part ->
            val filtered = if (promotedRankingItem != null) {
                part.items.filterNot { it.label == promotedRankingItem.label && it.param == promotedRankingItem.param }
            } else {
                part.items
            }
            if (filtered.isEmpty()) null else part.copy(items = filtered)
        }.orEmpty()
    }
    val hasThemeParts = remainingParts.isNotEmpty()
    val isDefaultActive = activeCategory == null
    val isRankingActive = activeCategory != null && (
        activeCategory.isDedicatedRanking ||
            (promotedRankingItem != null && activeCategory.category == promotedRankingItem.label)
        )
    val activeThemeCat = activeCategory?.takeIf { !isRankingActive && it.sourceKey == source.key }

    // Initial tab: show 主题 if currently in a Theme; otherwise 排行 (when available) or 主题
    var selectedTab by remember(source.key, hasRankingEntry, hasThemeParts) {
        mutableIntStateOf(
            when {
                activeThemeCat != null && hasThemeParts -> 1
                hasRankingEntry -> 0
                else -> 1
            },
        )
    }
    LaunchedEffect(activeCategory?.category, hasRankingEntry, hasThemeParts) {
        if (activeThemeCat != null && hasThemeParts) {
            selectedTab = 1
        } else if (isRankingActive && hasRankingEntry) {
            selectedTab = 0
        }
    }

    val currentRankingSelectedOpts = remember(activeCategory, isRankingActive, rankingOptionGroups) {
        if (isRankingActive && activeCategory != null && activeCategory.selectedOptions.size == rankingOptionGroups.size) {
            activeCategory.selectedOptions
        } else {
            rankingOptionGroups.map { it.options.firstOrNull()?.value.orEmpty() }
        }
    }

    val catTabBounds = remember(hasRankingEntry, hasThemeParts) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val catIndLeft = remember { Animatable(0f) }
    val catIndWidth = remember { Animatable(0f) }
    var catIndInit by remember { mutableStateOf(false) }
    LaunchedEffect(selectedTab, hasRankingEntry, hasThemeParts, powerSave) {
        if (!hasRankingEntry || !hasThemeParts) return@LaunchedEffect
        snapshotFlow { catTabBounds[selectedTab] }.collectLatest { bounds ->
            if (bounds == null || bounds.second <= 0f) return@collectLatest
            val (tLeft, tW) = bounds
            val barW = (tW * 0.72f).coerceIn(20f, tW)
            val barLeft = tLeft + (tW - barW) * 0.5f
            if (!catIndInit || powerSave) {
                catIndLeft.snapTo(barLeft)
                catIndWidth.snapTo(barW)
                catIndInit = true
            } else {
                kotlinx.coroutines.coroutineScope {
                    launch { catIndLeft.animateTo(barLeft, spring(dampingRatio = 0.76f, stiffness = 440f)) }
                    launch { catIndWidth.animateTo(barW, spring(dampingRatio = 0.76f, stiffness = 440f)) }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        // Scheme B2: Borderless open-canvas underline Tab bar (1:1 OnlineComicDetailPage style — ZERO box-in-box!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = dividerColor,
                        start = androidx.compose.ui.geometry.Offset(0f, size.height - 0.5.dp.toPx()),
                        end = androidx.compose.ui.geometry.Offset(size.width, size.height - 0.5.dp.toPx()),
                        strokeWidth = 0.7.dp.toPx(),
                    )
                    if (hasRankingEntry && hasThemeParts && catIndInit && catIndWidth.value > 1f) {
                        val hPx = 2.4.dp.toPx()
                        drawRoundRect(
                            color = accentTint,
                            topLeft = androidx.compose.ui.geometry.Offset(catIndLeft.value, size.height - hPx),
                            size = androidx.compose.ui.geometry.Size(catIndWidth.value, hPx),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(hPx * 0.5f, hPx * 0.5f),
                        )
                    }
                },
        ) {
            if (hasRankingEntry && hasThemeParts) {
                listOf("排行", "主题").forEachIndexed { tabIdx, tabLabel ->
                    if (tabIdx > 0) Spacer(modifier = Modifier.width(20.dp))
                    val isSel = selectedTab == tabIdx
                    val tabColor by animateColorAsState(
                        targetValue = if (isSel) palette.text else palette.muted,
                        animationSpec = tween(durationMillis = 160),
                        label = "catPanelTabText",
                    )
                    Text(
                        text = tabLabel,
                        color = tabColor,
                        fontSize = 14.5.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1,
                        modifier = Modifier
                            .onPlaced { coords ->
                                catTabBounds[tabIdx] = coords.positionInParent().x to coords.size.width.toFloat()
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (selectedTab != tabIdx) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedTab = tabIdx
                                }
                            }
                            .padding(top = 4.dp, bottom = 11.dp),
                    )
                }
            } else {
                Text(
                    text = "${source.name.displayAppZh()} · ${if (hasRankingEntry) "排行" else "分类"}",
                    color = chipTextIdle,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 4.dp, bottom = 11.dp),
                )
            }

            if (hasRankingEntry && hasThemeParts) {
                Spacer(modifier = Modifier.weight(1f))
            }

            // Borderless lightweight text reset action (ZERO nested capsule!)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onSelectDefaultExplore,
                    )
                    .padding(top = 4.dp, bottom = 11.dp, start = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = if (isDefaultActive) accentTint else accentTint.copy(alpha = 0.85f),
                    modifier = Modifier.size(13.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isDefaultActive) "发现中" else "恢复发现",
                    color = if (isDefaultActive) accentTint else accentTint.copy(alpha = 0.88f),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (isLoadingSchema) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        repeat(4) {
                            OnlineComicShimmerBlock(
                                palette = palette,
                                shape = chipShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp),
                            )
                        }
                    }
                }
            }
        } else {
            val effectiveTab = when {
                hasRankingEntry && hasThemeParts -> selectedTab
                hasRankingEntry -> 0
                else -> 1
            }
            AnimatedContent(
                targetState = effectiveTab,
                transitionSpec = {
                    val dir = if (targetState >= initialState) 1 else -1
                    (slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { (it * 0.14f * dir).roundToInt() } +
                        fadeIn(tween(170))) togetherWith
                        (slideOutHorizontally(tween(170, easing = FastOutSlowInEasing)) { (-it * 0.10f * dir).roundToInt() } +
                            fadeOut(tween(130)))
                },
                label = "catPanelTabContent",
            ) { tab ->
                val tabScrollState = rememberScrollState()
                val tabOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)
                // Unified with Shelf Series (`ScrollEdgeTokens.SheetTop`): whenever content can
                // still scroll past an edge (even by a few dp), that edge stays at full 1.0f
                // strength so the 6dp inset reaches pure alpha=0 with zero hard clip; keep the
                // AGSL effect mounted and ease 0f <-> 1f smoothly when reaching the exact ends.
                val topEdgeStrength by animateFloatAsState(
                    targetValue = if (tabScrollState.canScrollBackward) 1f else 0f,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    label = "catPanelTopEdgeStrength",
                )
                val bottomEdgeStrength by animateFloatAsState(
                    targetValue = if (tabScrollState.canScrollForward) 1f else 0f,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    label = "catPanelBottomEdgeStrength",
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                CompositionLocalProvider(LocalOverscrollFactory provides null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 264.dp)
                        .clipToBounds()
                        .unifiedScrollEdgeBlurFade(
                            enableTop = true,
                            topFadeStart = ScrollEdgeTokens.SheetTop.topFadeStart,
                            topFadeEnd = 30.dp,
                            enableBottom = true,
                            bottomFadeSpan = ScrollEdgeTokens.SheetTop.bottomFadeSpan,
                            bottomFadeInset = ScrollEdgeTokens.SheetTop.bottomFadeInset,
                            maxBlur = ScrollEdgeTokens.SheetTop.maxBlur,
                            enabled = true,
                            topStrengthProvider = { topEdgeStrength },
                            bottomStrengthProvider = { bottomEdgeStrength },
                            keepEffectMounted = true,
                        )
                        .then(tabOverscrollMod)
                        .verticalScroll(tabScrollState)
                        .padding(top = 6.dp, bottom = 12.dp),
                ) {
                    if (tab == 0 && hasRankingEntry) {
                        if (rankingOptionGroups.isNotEmpty()) {
                            Text(
                                text = "${source.name.displayAppZh()} · 选择榜单维度",
                                color = palette.muted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 10.dp),
                            )
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                rankingOptionGroups.forEachIndexed { groupIdx, group ->
                                    if (group.options.isEmpty()) return@forEachIndexed
                                    val selectedVal = currentRankingSelectedOpts.getOrNull(groupIdx)
                                    val perRow = when {
                                        group.options.size <= 2 -> group.options.size
                                        group.options.size <= 4 -> group.options.size
                                        else -> 4
                                    }.coerceAtLeast(1)
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        group.options.chunked(perRow).forEach { rowOpts ->
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                rowOpts.forEach { opt ->
                                                    val isOptActive = isRankingActive && opt.value == selectedVal
                                                    val isDraftSelected = !isRankingActive && opt.value == selectedVal
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(38.dp)
                                                            .clip(chipShape)
                                                            .background(if (isOptActive) chipFillActive else chipFillIdle)
                                                            .then(
                                                                if (isOptActive) {
                                                                    Modifier.border(0.9.dp, chipBorderActive, chipShape)
                                                                } else if (isDraftSelected) {
                                                                    Modifier.border(0.6.dp, accentTint.copy(alpha = 0.24f), chipShape)
                                                                } else {
                                                                    Modifier
                                                                },
                                                            )
                                                            .glassPressable(
                                                                onClick = {
                                                                    val nextOpts = currentRankingSelectedOpts.toMutableList()
                                                                    if (groupIdx in nextOpts.indices) {
                                                                        nextOpts[groupIdx] = opt.value
                                                                    }
                                                                    onSelectRankingWithOptions(
                                                                        promotedRankingItem,
                                                                        isDedicatedRanking,
                                                                        nextOpts,
                                                                    )
                                                                },
                                                                shape = chipShape,
                                                                tier = GlassPressTier.CapsuleItem,
                                                                isDarkSurface = isDark,
                                                            )
                                                            .padding(horizontal = 8.dp),
                                                    ) {
                                                        Text(
                                                            text = opt.text.displayAppZh(),
                                                            color = if (isOptActive) accentTint else chipTextIdle,
                                                            fontSize = 13.sp,
                                                            fontWeight = if (isOptActive) FontWeight.Bold else FontWeight.SemiBold,
                                                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                                repeat(perRow - rowOpts.size) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Source has a ranking category with no optionList: single direct launch card
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(chipShape)
                                    .background(if (isRankingActive) chipFillActive else chipFillIdle)
                                    .then(
                                        if (isRankingActive) {
                                            Modifier.border(0.9.dp, chipBorderActive, chipShape)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .glassPressable(
                                        onClick = {
                                            onSelectRankingWithOptions(
                                                promotedRankingItem,
                                                isDedicatedRanking,
                                                emptyList(),
                                            )
                                        },
                                        shape = chipShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        isDarkSurface = isDark,
                                    ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = accentTint,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "进入${promotedRankingItem?.displayLabel?.displayAppZh() ?: "排行榜"}",
                                    color = if (isRankingActive) accentTint else chipTextIdle,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    } else if (hasThemeParts) {
                        // If a theme is active and has sort/status optionGroups, show compact sort pills at top
                        if (activeThemeCat != null && activeThemeCat.optionGroups.isNotEmpty()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp),
                            ) {
                                Text(
                                    text = "当前「${activeThemeCat.displayLabel.displayAppZh()}」筛选",
                                    color = palette.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                activeThemeCat.optionGroups.forEachIndexed { gIdx, grp ->
                                    val curVal = activeThemeCat.selectedOptions.getOrNull(gIdx)
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                    ) {
                                        grp.options.forEach { opt ->
                                            val sel = opt.value == curVal
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .height(30.dp)
                                                    .clip(CircleShape)
                                                    .background(if (sel) chipFillActive else chipFillIdle)
                                                    .then(
                                                        if (sel) {
                                                            Modifier.border(0.9.dp, chipBorderActive, CircleShape)
                                                        } else {
                                                            Modifier
                                                        },
                                                    )
                                                    .glassPressable(
                                                        onClick = {
                                                            val nextOpts = activeThemeCat.selectedOptions.toMutableList()
                                                            if (gIdx in nextOpts.indices) nextOpts[gIdx] = opt.value
                                                            onSelectCategoryItem(
                                                                VeneraCategoryItem(
                                                                    label = activeThemeCat.category,
                                                                    displayLabel = activeThemeCat.displayLabel,
                                                                    param = activeThemeCat.param,
                                                                ),
                                                                nextOpts,
                                                            )
                                                        },
                                                        shape = CircleShape,
                                                        tier = GlassPressTier.CapsuleItem,
                                                        isDarkSurface = isDark,
                                                    )
                                                    .padding(horizontal = 12.dp),
                                            ) {
                                                Text(
                                                    text = opt.text.displayAppZh(),
                                                    color = if (sel) accentTint else chipTextIdle,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .height(0.6.dp)
                                    .background(dividerColor),
                            )
                        }

                        remainingParts.forEachIndexed { partIdx, part ->
                            if (partIdx > 0) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(0.6.dp)
                                        .background(dividerColor),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            if (part.name.isNotBlank() && (remainingParts.size > 1 || part.name.displayAppZh() != "主题")) {
                                Text(
                                    text = part.name.displayAppZh(),
                                    color = palette.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                            // Scheme B2: Open pure-typography grid (ZERO heavy gray capsules; only active
                            // selection wears a light accent pill!)
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                part.items.chunked(5).forEach { rowItems ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        rowItems.forEach { item ->
                                            val selected = activeThemeCat != null && activeThemeCat.category == item.label
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(34.dp)
                                                    .clip(CircleShape)
                                                    .then(
                                                        if (selected) {
                                                            Modifier
                                                                .background(chipFillActive, CircleShape)
                                                                .border(0.9.dp, chipBorderActive, CircleShape)
                                                        } else {
                                                            Modifier
                                                        },
                                                    )
                                                    .glassPressable(
                                                        onClick = { onSelectCategoryItem(item, null) },
                                                        shape = CircleShape,
                                                        tier = GlassPressTier.CapsuleItem,
                                                        isDarkSurface = isDark,
                                                    )
                                                    .padding(horizontal = 4.dp),
                                            ) {
                                                Text(
                                                    text = item.displayLabel.displayAppZh(),
                                                    color = if (selected) accentTint else chipTextIdle.copy(alpha = 0.88f),
                                                    fontSize = 13.sp,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        repeat(5 - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "当前书源未提供分类目录",
                            color = palette.muted,
                            fontSize = 12.5.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                        )
                    }
                }
                }
                }
            }
        }
    }
}

/** 1:1 clone of [ShelfSwitcherMorphRow] (`ShelfDialogs.kt:3042`) for Comic top-left `VitroGlassMorphingPanel`. */
@Composable
private fun ComicSourceMorphRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    palette: AppPalette,
    accentColor: Color,
    tintOverride: Color = Color.Unspecified,
    onClick: () -> Unit,
) {
    val isLight = palette.isLight
    val contentTint = when {
        tintOverride != Color.Unspecified -> tintOverride
        selected -> accentColor
        else -> palette.text.copy(alpha = if (isLight) 0.88f else 0.92f)
    }
    val rowBg = if (selected) {
        palette.primary.copy(alpha = if (isLight) 0.09f else 0.16f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .defaultMinSize(minHeight = 42.dp)
            .glassPressable(
                onClick = onClick,
                shape = RoundedCornerShape(14.dp),
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = !isLight,
            )
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentTint,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = contentTint,
            fontSize = 14.5.sp,
            fontWeight = if (selected || tintOverride != Color.Unspecified) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * 1:1 visual & geometric match to Shelf's 3-column book card (`ShelfBookGridPager.kt:675-690`):
 * - Exact `stackHeadroomDp + coverHeightDp + captionHeightDp` cell height so Row 4 aligns flush with Dock top!
 * - Soft Shelf-identical hardcover outer resting shadow (`drawShelfLeadCoverRestingShadow`);
 * - Single-line bold title + single-line muted author locked cleanly inside `captionHeightDp` (zero jagged baselines!).
 */
@Composable
internal fun OnlineComicGridCard(
    comic: VeneraComicSummary,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    coverHeightDp: Dp,
    stackHeadroomDp: Dp,
    captionHeightDp: Dp,
    rowCellHeightDp: Dp,
    showSourceInSubtitle: Boolean,
    heroSlotAlphaProvider: (String) -> Float = { 1f },
    liveCoverRects: MutableMap<String, Pair<Any, Rect>>? = null,
    onSelect: (Rect, Bitmap?) -> Unit,
) {
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val placeholderBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.055f)
    val rimColor = if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.17f)
    val mutedText = palette.text.copy(alpha = if (isLight) 0.44f else 0.46f)
    val coverCorner = 10.dp // 1:1 ShelfBookGridTiles.kt:151!
    val coverShape = remember { RoundedCornerShape(coverCorner) }
    val comicKey = "${comic.sourceKey}::${comic.id}"

    val initialCachedCover = remember(comic.sourceKey, comic.cover) {
        repo.getCachedCoverBitmap(comic.sourceKey, comic.cover)
    }
    // Store cover bitmap in non-delegated MutableStates read ONLY by OnlineComicCoverImage's
    // drawBehind leaf & onClick lambda: when all 12 uncached covers arrive over network, there
    // are ZERO OnlineComicGridCard recompositions (eliminating 24+ card rebuilds per page!).
    val coverBitmapState = remember(comic.sourceKey, comic.cover) { mutableStateOf(initialCachedCover) }
    val coverImageBitmapState = remember(comic.sourceKey, comic.cover) {
        mutableStateOf(initialCachedCover?.takeIf { !it.isRecycled }?.asImageBitmap())
    }
    val coverBoundsRef = remember { arrayOf(Rect.Zero) }
    val rectToken = remember { Any() }
    DisposableEffect(liveCoverRects, comicKey) {
        onDispose {
            if (liveCoverRects?.get(comicKey)?.first === rectToken) {
                liveCoverRects.remove(comicKey)
            }
        }
    }

    val initialAccentColor = remember(comicKey, initialCachedCover, palette.primary, palette.primarySoft, palette.isLight) {
        val rawSeed = OnlineComicCoverAccentCache.peekOrSeed(comicKey, null, initialCachedCover)
        resolveOnlineComicAccentTokens(rawSeed, palette).accent
    }
    val glowAccentAnim = remember(comicKey) { androidx.compose.animation.Animatable(initialAccentColor) }
    val latestPaletteState = rememberUpdatedState(palette)

    // ONE merged coroutine per card: loads cover bitmap, reads pre-seeded cover accent (0ms hit),
    // and smoothly crossfades the aura purely in drawBehind phase (was 3 separate coroutines!).
    LaunchedEffect(comic.sourceKey, comic.cover, palette.isLight, palette.primary) {
        var bmp = coverBitmapState.value?.takeIf { !it.isRecycled }
        if (bmp == null && comic.cover.isNotBlank()) {
            bmp = repo.loadCoverBitmap(comic.sourceKey, comic.cover)?.takeIf { !it.isRecycled }
            if (bmp != null) {
                coverImageBitmapState.value = bmp.asImageBitmap()
                coverBitmapState.value = bmp
            }
        }
        val rawAccent = OnlineComicCoverAccentCache.peekOrSeed(comicKey, null, bmp)
            ?: bmp?.let { OnlineComicCoverAccentCache.resolve(comicKey, it) }
        val targetAccent = resolveOnlineComicAccentTokens(rawAccent, latestPaletteState.value).accent
        if (glowAccentAnim.value != targetAccent) {
            glowAccentAnim.animateTo(
                targetValue = targetAccent,
                animationSpec = tween(240, easing = FastOutSlowInEasing),
            )
        }
    }
    val glowColorFilterCache = remember(comicKey) {
        object {
            var lastColor: Color = Color.Unspecified
            var filter: ColorFilter? = null
        }
    }
    val glowPeakAlpha = if (isLight) 0.15f else 0.21f

    val titleDisplay = comic.title.ifBlank { "未命名漫画" }.displayAppZh()
    val subtitleRaw = remember(comic.subtitle, comic.sourceName, showSourceInSubtitle) {
        val author = comic.subtitle.trim()
        when {
            showSourceInSubtitle && author.isNotEmpty() -> "$author · ${comic.sourceName}"
            showSourceInSubtitle -> comic.sourceName
            author.isNotEmpty() -> author
            else -> comic.sourceName
        }
    }
    val subtitleDisplay = subtitleRaw.displayAppZh()

    val itemInteraction = remember(comic.sourceKey, comic.id) { MutableInteractionSource() }
    val pressScaleAnim = remember(comic.sourceKey, comic.id) { Animatable(1f) }
    LaunchedEffect(itemInteraction) {
        var pressCount = 0
        itemInteraction.interactions.collect { interaction ->
            val wasPressed = pressCount > 0
            when (interaction) {
                is androidx.compose.foundation.interaction.PressInteraction.Press -> pressCount++
                is androidx.compose.foundation.interaction.PressInteraction.Release,
                is androidx.compose.foundation.interaction.PressInteraction.Cancel,
                -> pressCount = (pressCount - 1).coerceAtLeast(0)
            }
            val nowPressed = pressCount > 0
            if (nowPressed != wasPressed) {
                launch {
                    pressScaleAnim.animateTo(
                        targetValue = if (nowPressed) 0.968f else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
                    )
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowCellHeightDp)
            .clickable(
                interactionSource = itemInteraction,
                indication = null,
            ) {
                onSelect(coverBoundsRef[0], coverBitmapState.value)
            },
    ) {
        Spacer(modifier = Modifier.height(stackHeadroomDp))
        val glowBitmap = remember { ShelfBookGlowBitmapCache.get() }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(coverHeightDp)
                .graphicsLayer {
                    val s = pressScaleAnim.value
                    scaleX = s
                    scaleY = s
                }
                .drawBehind {
                    val gAlpha = heroSlotAlphaProvider(comicKey).coerceIn(0f, 1f)
                    if (!powerSave && gAlpha > 0.002f) {
                        val curGlowColor = glowAccentAnim.value
                        val cf = if (glowColorFilterCache.lastColor == curGlowColor && glowColorFilterCache.filter != null) {
                            glowColorFilterCache.filter!!
                        } else {
                            ColorFilter.tint(curGlowColor).also {
                                glowColorFilterCache.lastColor = curGlowColor
                                glowColorFilterCache.filter = it
                            }
                        }
                        // 1:1 ShelfBookGridTiles.kt:218-233 continuous slotAlpha-driven cover aura + resting shadow (ZERO pop flash on Hero land!)
                        val glowRadius = size.height * 0.64f
                        val glowCenter = Offset(size.width * 0.50f, size.height * 0.54f)
                        val diameterPx = (glowRadius * 2f).roundToInt().coerceAtLeast(1)
                        drawImage(
                            image = glowBitmap,
                            dstOffset = IntOffset(
                                (glowCenter.x - glowRadius).roundToInt(),
                                (glowCenter.y - glowRadius).roundToInt(),
                            ),
                            dstSize = IntSize(diameterPx, diameterPx),
                            alpha = (glowPeakAlpha * gAlpha).coerceIn(0f, 1f),
                            colorFilter = cf,
                        )
                        drawShelfLeadCoverRestingShadow(
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            cornerRadiusPx = coverCorner.toPx(),
                            isCompactList = false,
                            isLight = isLight,
                            alpha = gAlpha,
                        )
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            val b = coords.boundsInRoot()
                            coverBoundsRef[0] = b
                            liveCoverRects?.put(comicKey, rectToken to b)
                        }
                    }
                    .graphicsLayer {
                        alpha = heroSlotAlphaProvider(comicKey).coerceIn(0f, 1f)
                    }
                    .clip(coverShape)
                    .background(placeholderBg)
                    .border(0.7.dp, rimColor, coverShape),
            ) {
                OnlineComicCoverImage(
                    bitmapState = coverBitmapState,
                    imageBitmapState = coverImageBitmapState,
                    initiallyCached = initialCachedCover != null,
                    contentDescription = titleDisplay,
                    palette = palette,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // 1:1 ShelfBookGridTiles.kt:396-479 exact 34dp caption typography & alignment
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .height(captionHeightDp)
                .padding(top = 6.dp),
        ) {
            Text(
                text = titleDisplay,
                color = palette.text,
                fontSize = 11.8.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.15).sp,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitleDisplay,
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

/**
 * 1:1 visual & geometric match to [ShelfListRowItem] (`ShelfComponents.kt:1819-2342` & `ShelfBookGridPager.kt:536-610`):
 * - Identical dynamic `cardHeight` (`availStageHeightDp / 3f`) & `0.67` cover ratio so Row 4 aligns flush with Dock top;
 * - Identical OKLCH cover-color ambient glow (`ShelfBookGlowBitmapCache`) + prebaked resting shadow;
 * - Identical indented hairline divider (`coverWidth + 20.dp`) and crisp typography (`11.5sp / 17sp Bold / 12sp`);
 * - ZERO fake progress bars & ZERO old-style `>` chevrons: shows real Shelf progress bar if already read,
 *   or clean status + cover-tinted source pill badge (`Komiic`) when unread!
 */
@Composable
internal fun OnlineComicListRow(
    comic: VeneraComicSummary,
    existingBook: BookEntry?,
    cardHeight: Dp,
    rowVerticalPad: Dp,
    showDivider: Boolean,
    dividerStartIndentDp: Dp,
    dividerColor: Color,
    showSourceBadge: Boolean,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    heroSlotAlphaProvider: (String) -> Float = { 1f },
    liveCoverRects: MutableMap<String, Pair<Any, Rect>>? = null,
    onSelect: (Rect, Bitmap?) -> Unit,
) {
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val placeholderBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.055f)
    val rimColor = if (isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.09f)
    val secondaryText = palette.text.copy(alpha = if (isLight) 0.56f else 0.60f)
    val mutedText = palette.text.copy(alpha = if (isLight) 0.44f else 0.46f)
    val subtitleText = palette.text.copy(alpha = if (isLight) 0.64f else 0.68f)
    val coverCorner = 12.dp
    val coverShape = remember { RoundedCornerShape(coverCorner) }
    val coverHeight = (cardHeight - rowVerticalPad * 2).coerceAtLeast(112.dp)
    val coverWidth = (coverHeight.value * 0.67f).dp
    val comicKey = "${comic.sourceKey}::${comic.id}"

    val initialCachedCover = remember(comic.sourceKey, comic.cover) {
        repo.getCachedCoverBitmap(comic.sourceKey, comic.cover)
    }
    var coverBitmap by remember(comic.sourceKey, comic.cover) { mutableStateOf(initialCachedCover) }
    val coverBoundsRef = remember { arrayOf(Rect.Zero) }
    val rectToken = remember { Any() }
    DisposableEffect(liveCoverRects, comicKey) {
        onDispose {
            if (liveCoverRects?.get(comicKey)?.first === rectToken) {
                liveCoverRects.remove(comicKey)
            }
        }
    }

    LaunchedEffect(comic.sourceKey, comic.cover) {
        if (coverBitmap == null && comic.cover.isNotBlank()) {
            coverBitmap = repo.loadCoverBitmap(comic.sourceKey, comic.cover)
        }
    }

    // Keep list rows on the same per-cover extraction and cache key as Detail and grid cards.
    val coverAccentTokens = rememberOnlineComicAccentTokens(
        bitmap = coverBitmap,
        cacheKey = "${comic.sourceKey}::${comic.id}",
        palette = palette,
    )
    val chromaticCoverAccent by animateColorAsState(
        targetValue = coverAccentTokens.accent,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "onlineComicListCoverAccent",
    )
    val rowAccent = chromaticCoverAccent
    val glowCenterColor = chromaticCoverAccent
    val glowPeakAlpha = if (isLight) 0.19f else 0.27f

    val authorEyebrow = remember(comic.subtitle, comic.sourceName) {
        val author = comic.subtitle.trim()
        if (author.isNotEmpty() && author != "未知" && author != "未知作者") author else comic.sourceName
    }
    val tagsOrDesc = remember(comic.tags, comic.description) {
        when {
            comic.tags.isNotEmpty() -> comic.tags.take(4).joinToString(" · ")
            comic.description.isNotBlank() -> comic.description.trim()
            else -> ""
        }
    }

    val progressPct = if (existingBook != null) {
        com.squartor.reader.model.formatReadingProgressPercent(existingBook.progress, existingBook.isFinished)
    } else {
        0
    }
    val hasReadingProgress = existingBook != null && progressPct > 0
    val progressFraction = (existingBook?.progress ?: 0.0).toFloat().coerceIn(0f, 1f)
    val statusLabel = remember(existingBook, progressPct, comic.stars) {
        when {
            existingBook != null && (existingBook.isFinished || progressPct >= 100) -> "已读完"
            existingBook != null && progressPct > 0 -> relativeTimeAgoLabel(existingBook.lastReadAtMillis)
            existingBook != null && existingBook.lastReadAtMillis != null ->
                "${relativeTimeAgoLabel(existingBook.lastReadAtMillis)} · 未开始"
            existingBook != null -> "已加入书架"
            comic.stars != null && comic.stars > 0.0 -> String.format("%.1f ★ · 在线漫画", comic.stars)
            else -> "在线漫画"
        }
    }

    val rowInteraction = remember(comic.sourceKey, comic.id) { MutableInteractionSource() }
    val coverPressScaleAnim = remember(comic.sourceKey, comic.id) { Animatable(1f) }
    LaunchedEffect(rowInteraction) {
        var pressCount = 0
        rowInteraction.interactions.collect { interaction ->
            val wasPressed = pressCount > 0
            when (interaction) {
                is androidx.compose.foundation.interaction.PressInteraction.Press -> pressCount++
                is androidx.compose.foundation.interaction.PressInteraction.Release,
                is androidx.compose.foundation.interaction.PressInteraction.Cancel,
                -> pressCount = (pressCount - 1).coerceAtLeast(0)
            }
            val nowPressed = pressCount > 0
            if (nowPressed != wasPressed) {
                launch {
                    coverPressScaleAnim.animateTo(
                        targetValue = if (nowPressed) 0.968f else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(cardHeight),
    ) {
        // 1:1 ShelfListRowItem: ZERO grey press rectangle, ZERO long-press multi-select — pure tactile cover micro-scale!
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = rowInteraction,
                    indication = null,
                ) {
                    onSelect(coverBoundsRef[0], coverBitmap)
                }
                .padding(horizontal = 0.dp, vertical = rowVerticalPad),
        ) {
            val glowBitmap = remember { ShelfBookGlowBitmapCache.get() }
            val glowColorFilter = remember(glowCenterColor) { ColorFilter.tint(glowCenterColor) }
            Box(
                modifier = Modifier
                    .size(width = coverWidth, height = coverHeight)
                    .graphicsLayer {
                        val s = coverPressScaleAnim.value
                        scaleX = s
                        scaleY = s
                    }
                    .drawBehind {
                        val gAlpha = heroSlotAlphaProvider(comicKey).coerceIn(0f, 1f)
                        if (!powerSave && gAlpha > 0.002f) {
                            val glowRadius = size.height * 0.72f
                            val glowCenter = Offset(size.width * 0.50f, size.height * 0.52f)
                            val diameterPx = (glowRadius * 2f).roundToInt().coerceAtLeast(1)
                            drawImage(
                                image = glowBitmap,
                                dstOffset = IntOffset(
                                    (glowCenter.x - glowRadius).roundToInt(),
                                    (glowCenter.y - glowRadius).roundToInt(),
                                ),
                                dstSize = IntSize(diameterPx, diameterPx),
                                alpha = (glowPeakAlpha * gAlpha).coerceIn(0f, 1f),
                                colorFilter = glowColorFilter,
                            )
                            drawShelfLeadCoverRestingShadow(
                                left = 0f,
                                top = 0f,
                                width = size.width,
                                height = size.height,
                                cornerRadiusPx = coverCorner.toPx(),
                                isCompactList = true,
                                isLight = isLight,
                                alpha = gAlpha,
                            )
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                val b = coords.boundsInRoot()
                                coverBoundsRef[0] = b
                                liveCoverRects?.put(comicKey, rectToken to b)
                            }
                        }
                        .graphicsLayer {
                            alpha = heroSlotAlphaProvider(comicKey).coerceIn(0f, 1f)
                        }
                        .clip(coverShape)
                        .background(placeholderBg)
                        .border(0.7.dp, rimColor, coverShape),
                ) {
                    OnlineComicCoverImage(
                        bitmap = coverBitmap,
                        initiallyCached = initialCachedCover != null,
                        contentDescription = comic.title,
                        palette = palette,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Spacer(modifier = Modifier.width(20.dp))

            // Right info column strictly aligned to `coverHeight` (top eyebrow 0dp flush, bottom footer 0dp flush!)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(coverHeight),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = (if (hasReadingProgress) "$authorEyebrow · ${comic.sourceName}" else authorEyebrow).displayAppZh(),
                        color = secondaryText,
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Spacer(modifier = Modifier.height(7.dp))

                    Text(
                        text = comic.title.ifBlank { "未命名漫画" }.displayAppZh(),
                        color = palette.text,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (tagsOrDesc.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = tagsOrDesc.displayAppZh(),
                            color = subtitleText,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (hasReadingProgress) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = statusLabel,
                                color = secondaryText,
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            if (showSourceBadge) {
                                val pillTint = chromaticCoverAccent
                                val pillBg = pillTint?.copy(alpha = if (isLight) 0.10f else 0.15f)
                                    ?: palette.text.copy(alpha = if (isLight) 0.06f else 0.08f)
                                val pillFg = pillTint ?: mutedText
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(pillBg)
                                        .padding(horizontal = 7.5.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = comic.sourceName,
                                        color = pillFg,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                        maxLines = 1,
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = "$progressPct%",
                                color = rowAccent,
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Bold,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        val trackColor = palette.text.copy(alpha = if (isLight) 0.10f else 0.13f)
                        val progressStartColor = remember(rowAccent, isLight) {
                            if (isLight) lerpColor(rowAccent, Color.White, 0.14f) else lerpColor(rowAccent, Color.White, 0.22f)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.5.dp)
                                .drawBehind {
                                    val r = size.height * 0.5f
                                    val radius = CornerRadius(r, r)
                                    drawRoundRect(color = trackColor, cornerRadius = radius)
                                    val fillW = (size.width * progressFraction).coerceAtLeast(size.height)
                                    drawRoundRect(
                                        brush = Brush.horizontalGradient(
                                            0.0f to progressStartColor,
                                            1.0f to rowAccent,
                                            startX = 0f,
                                            endX = fillW,
                                        ),
                                        size = Size(fillW.coerceAtMost(size.width), size.height),
                                        cornerRadius = radius,
                                    )
                                },
                        )
                    }
                } else {
                    // Unread / Explore comic: ZERO fake progress bar & ZERO duplicate source badge in single-source Explore!
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = statusLabel,
                            color = mutedText,
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        val trailingBadgeText = when {
                            showSourceBadge -> comic.sourceName
                            existingBook != null -> "在架"
                            else -> null
                        }
                        if (trailingBadgeText != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            val pillTint = chromaticCoverAccent
                            val pillBg = pillTint?.copy(alpha = if (isLight) 0.10f else 0.14f)
                                ?: palette.text.copy(alpha = if (isLight) 0.06f else 0.08f)
                            val pillFg = pillTint ?: mutedText
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(pillBg)
                                    .padding(horizontal = 8.dp, vertical = 2.5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = trailingBadgeText,
                                    color = pillFg,
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showDivider) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = dividerStartIndentDp)
                    .height(0.65.dp)
                    .background(dividerColor),
            )
        }
    }
}

/**
 * Compact horizontal carousel cover card for Scheme A grouped per-source search results (upgraded 图 3).
 * Uses synchronous [VeneraSourceRepository.getCachedCoverBitmap] for 0-flash rendering & exact Shelf resting shadow!
 */
@Composable
private fun OnlineComicHorizontalSearchCard(
    comic: VeneraComicSummary,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    heroSlotAlphaProvider: (String) -> Float = { 1f },
    liveCoverRects: MutableMap<String, Pair<Any, Rect>>? = null,
    onSelect: (Rect, Bitmap?) -> Unit,
) {
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val placeholderBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.055f)
    val rimColor = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.085f)
    val cardWidth = 104.dp
    val coverHeight = 146.dp
    val coverCorner = 10.dp
    val coverShape = remember { RoundedCornerShape(coverCorner) }
    val comicKey = "${comic.sourceKey}::${comic.id}"

    val initialCachedCover = remember(comic.sourceKey, comic.cover) {
        repo.getCachedCoverBitmap(comic.sourceKey, comic.cover)
    }
    var coverBitmap by remember(comic.sourceKey, comic.cover) {
        mutableStateOf(initialCachedCover)
    }
    val coverBoundsRef = remember { arrayOf(Rect.Zero) }
    val rectToken = remember { Any() }
    DisposableEffect(liveCoverRects, comicKey) {
        onDispose {
            if (liveCoverRects?.get(comicKey)?.first === rectToken) {
                liveCoverRects.remove(comicKey)
            }
        }
    }

    LaunchedEffect(comic.sourceKey, comic.cover) {
        if (coverBitmap == null && comic.cover.isNotBlank()) {
            coverBitmap = repo.loadCoverBitmap(comic.sourceKey, comic.cover)
        }
    }

    val cardInteraction = remember(comic.sourceKey, comic.id) { MutableInteractionSource() }
    val isCardPressed by cardInteraction.collectIsPressedAsState()
    val cardPressScale by animateFloatAsState(
        targetValue = if (isCardPressed) 0.968f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
        label = "comicSearchCardPressScale",
    )

    Column(
        modifier = Modifier
            .width(cardWidth)
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
            ) {
                onSelect(coverBoundsRef[0], coverBitmap)
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(coverHeight)
                .graphicsLayer {
                    scaleX = cardPressScale
                    scaleY = cardPressScale
                }
                .drawBehind {
                    val gAlpha = heroSlotAlphaProvider(comicKey).coerceIn(0f, 1f)
                    if (!powerSave && gAlpha > 0.002f) {
                        drawShelfLeadCoverRestingShadow(
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            cornerRadiusPx = coverCorner.toPx(),
                            isCompactList = false,
                            isLight = isLight,
                            alpha = gAlpha,
                        )
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            val b = coords.boundsInRoot()
                            coverBoundsRef[0] = b
                            liveCoverRects?.put(comicKey, rectToken to b)
                        }
                    }
                    .graphicsLayer {
                        alpha = heroSlotAlphaProvider(comicKey).coerceIn(0f, 1f)
                    }
                    .clip(coverShape)
                    .background(placeholderBg)
                    .border(0.65.dp, rimColor, coverShape),
            ) {
                OnlineComicCoverImage(
                    bitmap = coverBitmap,
                    initiallyCached = initialCachedCover != null,
                    contentDescription = comic.title,
                    palette = palette,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = comic.title.ifBlank { "未命名漫画" }.displayAppZh(),
            color = palette.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 15.sp,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SavedWebComicMiniCard(
    book: BookEntry,
    palette: AppPalette,
    onClick: () -> Unit,
) {
    val isDark = !palette.isLight
    val placeholderBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
    val rimColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    val cachedThumb = remember(book.id, book.coverPath) {
        com.squartor.reader.ui.glass.CoverAssetCache.getThumb(book.id)
    }
    var bmp by remember(book.coverPath) { mutableStateOf<Bitmap?>(null) }
    val decodedImageBmp = remember(bmp) { bmp?.takeIf { !it.isRecycled }?.asImageBitmap() }
    LaunchedEffect(book.coverPath, cachedThumb == null) {
        val path = book.coverPath
        if (cachedThumb == null && !path.isNullOrBlank()) {
            bmp = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(path)
                    if (!f.exists()) {
                        null
                    } else {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(f.absolutePath, bounds)
                        var sample = 1
                        while (bounds.outWidth / (sample * 2) >= 240 && bounds.outHeight / (sample * 2) >= 340) {
                            sample *= 2
                        }
                        BitmapFactory.decodeFile(
                            f.absolutePath,
                            BitmapFactory.Options().apply { inSampleSize = sample },
                        )
                    }
                }.getOrNull()
            }
        }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .width(84.dp)
            .glassPressable(
                onClick = onClick,
                shape = RoundedCornerShape(11.dp),
                tier = GlassPressTier.Row,
                isDarkSurface = isDark,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.71f)
                .clip(RoundedCornerShape(10.dp))
                .background(placeholderBg)
                .border(0.6.dp, rimColor, RoundedCornerShape(10.dp)),
        ) {
            val displayImg = cachedThumb ?: decodedImageBmp
            if (displayImg != null) {
                Image(
                    bitmap = displayImg,
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = null,
                    tint = palette.muted.copy(alpha = 0.35f),
                    modifier = Modifier
                        .size(22.dp)
                        .align(Alignment.Center),
                )
            }
        }
        Text(
            text = book.title,
            color = palette.text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun LiquidGlassEmptyStateCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    body: String,
    ctaLabel: String?,
    onCtaClick: (() -> Unit)?,
    palette: AppPalette,
    accent: Color,
    ctaInk: Color,
    bottomClearance: Dp,
) {
    val isDark = !palette.isLight
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 44.dp, bottom = bottomClearance, start = 16.dp, end = 16.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(72.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                iconTint.copy(alpha = if (isDark) 0.24f else 0.16f),
                                Color.Transparent,
                            ),
                        ),
                        shape = CircleShape,
                    ),
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.84f))
                    .border(
                        width = 0.8.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.06f),
                        shape = CircleShape,
                    ),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            color = palette.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = body,
            color = palette.muted,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
        )
        if (!ctaLabel.isNullOrBlank() && onCtaClick != null) {
            Spacer(modifier = Modifier.height(18.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(42.dp)
                    .glassPressable(
                        onClick = onCtaClick,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .background(accent.copy(alpha = if (isDark) 0.24f else 0.14f), CircleShape)
                    .border(
                        width = 0.8.dp,
                        color = accent.copy(alpha = if (isDark) 0.42f else 0.28f),
                        shape = CircleShape,
                    )
                    .padding(horizontal = 22.dp),
            ) {
                Text(
                    text = ctaLabel,
                    color = ctaInk,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Shelf-unified vertical `tanh` damped rubber-band overscroll (`maxPullDp = 100.dp`, initial 0.5x
 * resistance matching Shelf's `0.18 * tanh(x / 0.36)`, smooth spring snapback) replacing Android's stretch effect.
 */
@Composable
internal fun Modifier.shelfTanhVerticalOverscroll(
    powerSave: Boolean,
    maxPullDp: Dp = 116.dp,
): Modifier {
    if (powerSave) return this
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val maxPullPx = with(density) { maxPullDp.toPx().coerceAtLeast(1f) }
    val rawOverscrollRef = remember { floatArrayOf(0f) }
    val displayPullAnim = remember { Animatable(0f) }
    val reboundJobRef = remember { arrayOfNulls<Job>(1) }

    fun launchSpringRebound(initialVelocityPx: Float = 0f, stiffness: Float = 320f, damping: Float = 0.78f) {
        rawOverscrollRef[0] = 0f
        if (abs(displayPullAnim.value) <= 0.25f && abs(initialVelocityPx) <= 10f) return
        reboundJobRef[0]?.cancel()
        reboundJobRef[0] = scope.launch {
            displayPullAnim.animateTo(
                targetValue = 0f,
                initialVelocity = initialVelocityPx,
                animationSpec = spring(dampingRatio = damping, stiffness = stiffness),
            )
        }
    }

    val connection = remember(maxPullPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val curRaw = rawOverscrollRef[0]
                if (abs(curRaw) <= 0.1f) {
                    val curDisplay = displayPullAnim.value
                    if (abs(curDisplay) > 6f && ((curDisplay > 0f && available.y < 0f) || (curDisplay < 0f && available.y > 0f))) {
                        reboundJobRef[0]?.cancel()
                        rawOverscrollRef[0] = curDisplay
                    } else if (abs(curDisplay) > 0.25f) {
                        // Tiny residual bounce when user starts scrolling normally: clear immediately without eating input
                        reboundJobRef[0]?.cancel()
                        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                            displayPullAnim.snapTo(0f)
                        }
                        return Offset.Zero
                    } else {
                        return Offset.Zero
                    }
                }
                val activeRaw = rawOverscrollRef[0]
                val dy = available.y
                if ((activeRaw > 0f && dy < 0f) || (activeRaw < 0f && dy > 0f)) {
                    reboundJobRef[0]?.cancel()
                    val nextRaw = if (activeRaw > 0f) (activeRaw + dy).coerceAtLeast(0f) else (activeRaw + dy).coerceAtMost(0f)
                    val consumedY = nextRaw - activeRaw
                    rawOverscrollRef[0] = nextRaw
                    val damped = (maxPullPx * tanh(nextRaw / (maxPullPx * 1.85f)))
                    scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                        displayPullAnim.snapTo(damped)
                    }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (abs(dy) <= 0.05f) return Offset.Zero
                reboundJobRef[0]?.cancel()
                val nextRaw = (rawOverscrollRef[0] + dy).coerceIn(-maxPullPx * 6f, maxPullPx * 6f)
                rawOverscrollRef[0] = nextRaw
                val damped = (maxPullPx * tanh(nextRaw / (maxPullPx * 1.85f)))
                scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                    displayPullAnim.snapTo(damped)
                }
                return Offset(0f, dy)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val curPull = displayPullAnim.value
                val curRaw = rawOverscrollRef[0]
                val activePull = if (abs(curPull) > abs(curRaw)) curPull else curRaw
                if (abs(activePull) > 6f) {
                    // Never kill an inward fling going AWAY from the stretched edge (fixes fast-swipe freeze!)
                    val flingingInward = (activePull > 0f && available.y < -60f) ||
                        (activePull < 0f && available.y > 60f)
                    if (flingingInward) {
                        reboundJobRef[0]?.cancel()
                        rawOverscrollRef[0] = 0f
                        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                            displayPullAnim.snapTo(0f)
                        }
                        return Velocity.Zero
                    }
                    launchSpringRebound(initialVelocityPx = 0f, stiffness = 320f, damping = 0.78f)
                    return available
                }
                if (abs(curPull) > 0.25f || abs(curRaw) > 0.25f) {
                    reboundJobRef[0]?.cancel()
                    rawOverscrollRef[0] = 0f
                    scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                        displayPullAnim.snapTo(0f)
                    }
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (abs(displayPullAnim.value) > 0.5f || abs(rawOverscrollRef[0]) > 0.5f) {
                    launchSpringRebound(initialVelocityPx = 0f, stiffness = 320f, damping = 0.78f)
                } else if (abs(available.y) > 120f) {
                    // Ballistic boundary impact: leftover fling velocity launches a smooth elastic overshoot & spring settle!
                    val launchVel = (available.y * 0.30f).coerceIn(-maxPullPx * 16f, maxPullPx * 16f)
                    launchSpringRebound(initialVelocityPx = launchVel, stiffness = 240f, damping = 0.74f)
                }
                return available
            }
        }
    }

    return this
        .nestedScroll(connection)
        .graphicsLayer {
            val pull = displayPullAnim.value.coerceIn(-maxPullPx * 1.15f, maxPullPx * 1.15f)
            translationY = pull
            val stretchFrac = (abs(pull) / maxPullPx).coerceIn(0f, 1.15f)
            if (stretchFrac > 0.002f) {
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, if (pull >= 0f) 0f else 1f)
                scaleY = 1f + 0.022f * stretchFrac
            } else {
                scaleY = 1f
            }
        }
}

/**
 * Frosted shimmer cover skeleton + smooth 260ms alpha fade-in (instant 1.0f when already cached in RAM).
 * Eliminates both ugly static book icons and jarring cover pop-in flashes.
 */
/**
 * Single on-demand VSync shimmer clock shared by ALL skeleton blocks and loading covers in the
 * comic feed. Ticks ONLY while `activeCount > 0 && !powerSave` (0 VSync wakeups when idle,
 * 0 recompositions when counts change), eliminating 12-27 per-card `rememberInfiniteTransition`
 * coroutines and their teardown recompositions!
 */
@Stable
internal class OnlineComicShimmerClock {
    val phaseState = mutableFloatStateOf(-0.6f)
    internal val activeCountState = mutableIntStateOf(0)

    fun acquire() {
        activeCountState.intValue = (activeCountState.intValue + 1).coerceAtLeast(1)
    }

    fun release() {
        activeCountState.intValue = (activeCountState.intValue - 1).coerceAtLeast(0)
    }
}

internal val LocalOnlineComicShimmerClock = compositionLocalOf<OnlineComicShimmerClock?> { null }

@Composable
internal fun rememberOnlineComicShimmerClock(powerSave: Boolean): OnlineComicShimmerClock {
    val clock = remember { OnlineComicShimmerClock() }
    LaunchedEffect(clock, powerSave) {
        if (powerSave) return@LaunchedEffect
        snapshotFlow { clock.activeCountState.intValue > 0 }
            .distinctUntilChanged()
            .collectLatest { running ->
                if (!running) return@collectLatest
                var startNanos = -1L
                val periodNanos = 1_280_000_000L
                while (true) {
                    withFrameNanos { now ->
                        if (startNanos < 0L) startNanos = now
                        val frac = ((now - startNanos) % periodNanos).toFloat() / periodNanos.toFloat()
                        clock.phaseState.floatValue = -0.6f + 2.2f * frac
                    }
                }
            }
    }
    return clock
}

@Composable
internal fun OnlineComicCoverImage(
    bitmap: Bitmap?,
    initiallyCached: Boolean,
    contentDescription: String,
    palette: AppPalette,
    modifier: Modifier = Modifier,
) {
    val bmpState = remember { mutableStateOf(bitmap) }
    if (bmpState.value !== bitmap) {
        bmpState.value = bitmap
    }
    OnlineComicCoverImage(
        bitmapState = bmpState,
        imageBitmapState = null,
        initiallyCached = initiallyCached,
        contentDescription = contentDescription,
        palette = palette,
        modifier = modifier,
    )
}

/**
 * Single-canvas zero-recomposition cover renderer: draws both the on-demand shared shimmer
 * (while `alphaAnim.value < 0.995f`) and center-cropped GPU-resident `HARDWARE` bitmap in ONE
 * `Box.drawBehind`, eliminating 12 per-card `rememberInfiniteTransition`s, `Image` LayoutNode
 * insertions, and post-fade `showShimmer` recompositions on uncached pages!
 */
@Composable
internal fun OnlineComicCoverImage(
    bitmapState: State<Bitmap?>,
    imageBitmapState: State<ImageBitmap?>? = null,
    initiallyCached: Boolean,
    contentDescription: String,
    palette: AppPalette,
    modifier: Modifier = Modifier,
) {
    val isDark = !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val sharedClock = LocalOnlineComicShimmerClock.current
    val initialLoaded = remember(initiallyCached) {
        initiallyCached && bitmapState.value?.takeIf { !it.isRecycled } != null
    }
    val alphaAnim = remember(initiallyCached) { Animatable(if (initialLoaded) 1f else 0f) }
    val localImageBitmapState = remember {
        mutableStateOf(
            imageBitmapState?.value
                ?: bitmapState.value?.takeIf { !it.isRecycled }?.asImageBitmap(),
        )
    }
    val shimmerToken = remember(sharedClock) {
        object {
            var held = false
            fun acquire() {
                if (!held && sharedClock != null) {
                    held = true
                    sharedClock.acquire()
                }
            }
            fun release() {
                if (held && sharedClock != null) {
                    held = false
                    sharedClock.release()
                }
            }
        }
    }
    DisposableEffect(shimmerToken) {
        onDispose { shimmerToken.release() }
    }

    LaunchedEffect(bitmapState, imageBitmapState, initiallyCached, powerSave, shimmerToken) {
        snapshotFlow { bitmapState.value?.takeIf { !it.isRecycled } }.collectLatest { loaded ->
            if (loaded != null) {
                val img = imageBitmapState?.value ?: loaded.asImageBitmap()
                if (localImageBitmapState.value !== img) {
                    localImageBitmapState.value = img
                }
                if (initiallyCached || powerSave) {
                    alphaAnim.snapTo(1f)
                    shimmerToken.release()
                } else if (alphaAnim.value < 0.995f) {
                    shimmerToken.acquire()
                    try {
                        alphaAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                        )
                    } finally {
                        shimmerToken.release()
                    }
                } else {
                    shimmerToken.release()
                }
            } else {
                localImageBitmapState.value = null
                alphaAnim.snapTo(0f)
                if (!powerSave) shimmerToken.acquire() else shimmerToken.release()
            }
        }
    }

    val baseColor = if (isDark) Color(0xFF1E222D) else Color(0xFFE8ECF4)
    val highlightColor = if (isDark) Color.White.copy(alpha = 0.085f) else Color.White.copy(alpha = 0.72f)
    val shimmerColors = remember(highlightColor) { listOf(Color.Transparent, highlightColor, Color.Transparent) }
    // Fallback local clock ONLY when rendered outside ReadingNowOnlineComicSearchFace (e.g. standalone Detail)
    val fallbackPhaseProvider: (() -> Float)? = if (sharedClock == null && !powerSave && !initialLoaded) {
        val infinite = rememberInfiniteTransition(label = "comicCoverFallbackShimmer")
        val phase = infinite.animateFloat(
            initialValue = -0.6f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1280, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "comicCoverFallbackShimmerPhase",
        )
        remember(phase) { { phase.value } }
    } else {
        null
    }

    Box(
        modifier = modifier
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Image
            }
            .drawBehind {
                val curAlpha = alphaAnim.value.coerceIn(0f, 1f)
                val img = imageBitmapState?.value ?: localImageBitmapState.value
                // Once curAlpha >= 0.995f and img != null, this branch is skipped so Compose
                // automatically unsubscribes this node from sharedClock.phaseState reads!
                if (img == null || curAlpha < 0.995f) {
                    drawRect(baseColor)
                    if (!powerSave) {
                        val phase = sharedClock?.phaseState?.floatValue ?: fallbackPhaseProvider?.invoke()
                        if (phase != null) {
                            val span = size.width.coerceAtLeast(1f)
                            val startX = span * phase - span * 0.45f
                            val endX = startX + span * 0.90f
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = shimmerColors,
                                    start = Offset(startX, 0f),
                                    end = Offset(endX, size.height * 0.45f),
                                ),
                            )
                        }
                    }
                }
                if (img != null && curAlpha > 0.002f) {
                    val imgW = img.width
                    val imgH = img.height
                    val dstW = size.width.roundToInt().coerceAtLeast(1)
                    val dstH = size.height.roundToInt().coerceAtLeast(1)
                    if (imgW > 0 && imgH > 0) {
                        val imgAspect = imgW.toFloat() / imgH.toFloat()
                        val dstAspect = size.width / size.height.coerceAtLeast(1f)
                        val srcX: Int
                        val srcY: Int
                        val srcW: Int
                        val srcH: Int
                        if (imgAspect > dstAspect) {
                            srcH = imgH
                            srcW = (imgH * dstAspect).roundToInt().coerceIn(1, imgW)
                            srcX = ((imgW - srcW) / 2).coerceAtLeast(0)
                            srcY = 0
                        } else {
                            srcW = imgW
                            srcH = (imgW / dstAspect).roundToInt().coerceIn(1, imgH)
                            srcX = 0
                            srcY = ((imgH - srcH) / 2).coerceAtLeast(0)
                        }
                        drawImage(
                            image = img,
                            srcOffset = IntOffset(srcX, srcY),
                            srcSize = IntSize(srcW, srcH),
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(dstW, dstH),
                            alpha = curAlpha,
                            filterQuality = FilterQuality.Low,
                        )
                    }
                }
            },
    )
}

/**
 * Unified frosted shimmer skeleton block shared across Explore, Search, Direct-ID, and Detail loading states.
 */
@Composable
private fun OnlineComicShimmerBlock(
    palette: AppPalette,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(10.dp),
    modifier: Modifier = Modifier,
    sharedPhaseProvider: (() -> Float)? = null,
) {
    val isDark = !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val localClock = LocalOnlineComicShimmerClock.current
    val baseColor = if (isDark) Color(0xFF1E222D) else Color(0xFFE8ECF4)
    val highlightColor = if (isDark) Color.White.copy(alpha = 0.085f) else Color.White.copy(alpha = 0.72f)
    val shimmerColors = remember(highlightColor) { listOf(Color.Transparent, highlightColor, Color.Transparent) }
    if (powerSave) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(baseColor),
        )
    } else {
        val useLocalClock = sharedPhaseProvider == null && localClock != null
        DisposableEffect(localClock, useLocalClock) {
            if (useLocalClock && localClock != null) {
                localClock.acquire()
                onDispose { localClock.release() }
            } else {
                onDispose { }
            }
        }
        val phaseProvider: () -> Float = sharedPhaseProvider
            ?: localClock?.let { clk -> remember(clk) { { clk.phaseState.floatValue } } }
            ?: run {
                val infinite = rememberInfiniteTransition(label = "comicShimmerBlock")
                val phaseState = infinite.animateFloat(
                    initialValue = -0.6f,
                    targetValue = 1.6f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1280, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "comicShimmerBlockPhase",
                )
                remember(phaseState) { { phaseState.value } }
            }
        Box(
            modifier = modifier
                .clip(shape)
                .drawBehind {
                    drawRect(baseColor)
                    val span = size.width.coerceAtLeast(1f)
                    val startX = span * phaseProvider() - span * 0.45f
                    val endX = startX + span * 0.90f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = shimmerColors,
                            start = Offset(startX, 0f),
                            end = Offset(endX, size.height * 0.45f),
                        ),
                    )
                },
        )
    }
}

@Composable
private fun OnlineComicGridCardSkeleton(
    palette: AppPalette,
    coverHeightDp: Dp,
    stackHeadroomDp: Dp,
    captionHeightDp: Dp,
    rowCellHeightDp: Dp,
    sharedPhaseProvider: (() -> Float)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowCellHeightDp),
    ) {
        Spacer(modifier = Modifier.height(stackHeadroomDp))
        OnlineComicShimmerBlock(
            palette = palette,
            shape = RoundedCornerShape(10.dp),
            sharedPhaseProvider = sharedPhaseProvider,
            modifier = Modifier
                .fillMaxWidth()
                .height(coverHeightDp),
        )
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .height(captionHeightDp)
                .padding(top = 6.dp),
        ) {
            OnlineComicShimmerBlock(
                palette = palette,
                shape = RoundedCornerShape(4.dp),
                sharedPhaseProvider = sharedPhaseProvider,
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .height(11.dp),
            )
            OnlineComicShimmerBlock(
                palette = palette,
                shape = RoundedCornerShape(4.dp),
                sharedPhaseProvider = sharedPhaseProvider,
                modifier = Modifier
                    .fillMaxWidth(0.48f)
                    .height(9.dp),
            )
        }
    }
}

@Composable
private fun OnlineComicListRowSkeleton(
    cardHeight: Dp,
    rowVerticalPad: Dp,
    showDivider: Boolean,
    dividerStartIndentDp: Dp,
    dividerColor: Color,
    palette: AppPalette,
    sharedPhaseProvider: (() -> Float)? = null,
) {
    val coverHeight = (cardHeight - rowVerticalPad * 2).coerceAtLeast(112.dp)
    val coverWidth = (coverHeight.value * 0.67f).dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(cardHeight),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = rowVerticalPad),
        ) {
            OnlineComicShimmerBlock(
                palette = palette,
                shape = RoundedCornerShape(12.dp),
                sharedPhaseProvider = sharedPhaseProvider,
                modifier = Modifier.size(width = coverWidth, height = coverHeight),
            )
            Spacer(modifier = Modifier.width(20.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(coverHeight),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    OnlineComicShimmerBlock(
                        palette = palette,
                        shape = RoundedCornerShape(4.dp),
                        sharedPhaseProvider = sharedPhaseProvider,
                        modifier = Modifier
                            .fillMaxWidth(0.35f)
                            .height(11.dp),
                    )
                    OnlineComicShimmerBlock(
                        palette = palette,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.82f)
                            .height(18.dp),
                    )
                    OnlineComicShimmerBlock(
                        palette = palette,
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.60f)
                            .height(11.dp),
                    )
                }
                OnlineComicShimmerBlock(
                    palette = palette,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.40f)
                        .height(10.dp),
                )
            }
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = dividerStartIndentDp)
                    .height(0.65.dp)
                    .background(dividerColor),
            )
        }
    }
}

@Composable
private fun OnlineComicDirectIdSkeleton(
    cardHeight: Dp,
    rowVerticalPad: Dp,
    palette: AppPalette,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        OnlineComicShimmerBlock(
            palette = palette,
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .padding(top = 6.dp, bottom = 4.dp)
                .width(68.dp)
                .height(12.dp),
        )
        OnlineComicListRowSkeleton(
            cardHeight = cardHeight,
            rowVerticalPad = rowVerticalPad,
            showDivider = false,
            dividerStartIndentDp = 0.dp,
            dividerColor = Color.Transparent,
            palette = palette,
        )
    }
}

@Composable
private fun OnlineComicSearchPendingSourceSkeletonSection(
    sourceName: String,
    palette: AppPalette,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 2.dp),
        ) {
            if (sourceName.isNotBlank()) {
                Text(
                    text = sourceName.displayAppZh(),
                    color = palette.text.copy(alpha = 0.72f),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                OnlineComicShimmerBlock(
                    palette = palette,
                    shape = CircleShape,
                    modifier = Modifier
                        .width(28.dp)
                        .height(13.dp),
                )
            } else {
                OnlineComicShimmerBlock(
                    palette = palette,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .width(96.dp)
                        .height(17.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            userScrollEnabled = false,
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            repeat(4) { idx ->
                item(key = "pending_skel_card_$idx") {
                    Column(modifier = Modifier.width(104.dp)) {
                        OnlineComicShimmerBlock(
                            palette = palette,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(146.dp),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OnlineComicShimmerBlock(
                            palette = palette,
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .height(12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineComicSearchGroupedSkeleton(
    palette: AppPalette,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
    ) {
        repeat(2) {
            OnlineComicSearchPendingSourceSkeletonSection(
                sourceName = "",
                palette = palette,
            )
        }
    }
}

/**
 * Scheme B Borderless Translucent Stacked-Deck last-slot cover-shaped "下一页" card:
 * - Strictly 1:1 cover geometry, `10.dp` corner radius & `34.dp` caption baseline as [OnlineComicGridCard];
 * - Two razor-clean stacked back layers strictly confined INSIDE `stackHeadroomDp` (never overlapping inside the cover!);
 * - Borderless frosted translucency + subtle radial accent halo + clean circular `›` pill (NO duplicate text inside card!).
 */
@Composable
private fun OnlineComicNextPageDeckCard(
    nextPageNumber: Int,
    isLoading: Boolean,
    palette: AppPalette,
    coverHeightDp: Dp,
    stackHeadroomDp: Dp,
    captionHeightDp: Dp,
    rowCellHeightDp: Dp,
    onClick: () -> Unit,
) {
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val iconTint = palette.text.copy(alpha = if (isLight) 0.62f else 0.72f)
    val mutedText = palette.text.copy(alpha = if (isLight) 0.44f else 0.46f)

    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 540f),
        label = "nextPageDeckPressScale",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .height(rowCellHeightDp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        // Pure borderless icon floating cleanly in the grid slot (no card frame, no background box)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(stackHeadroomDp + coverHeightDp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                },
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = iconTint,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "下一页",
                    tint = iconTint,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(captionHeightDp))
    }
}
