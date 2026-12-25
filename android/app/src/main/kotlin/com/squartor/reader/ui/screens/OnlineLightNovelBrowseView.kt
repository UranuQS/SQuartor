package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.novel.LegadoExploreKind
import com.squartor.reader.novel.LegadoExploreKindsResult
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.novel.OnlineNovelSummary
import com.squartor.reader.ui.glass.displayAppZh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Shared state controller for Online Light Novel browsing.
 * All Grid3 / List1 rendering, `shelfTanhVerticalOverscroll`, `row4DockAlignSpacerDp`,
 * `OnlineComicNextPageDeckCard`, horizontal page-turn `AnimatedContent`, skeletons, and top fade
 * are directly reused from [ReadingNowOnlineComicSearchFace] (UI_DESIGN_SPEC §10).
 */
@Stable
internal class OnlineLightNovelBrowseController(
    val repo: LegadoSourceRepository,
    private val scope: CoroutineScope,
    private val appContext: android.content.Context? = null,
) {
    var selectedSourceUrl by mutableStateOf<String?>(loadSavedNovelSourceUrl(appContext))
    var activeKinds by mutableStateOf<List<LegadoExploreKind>>(emptyList())
    var kindsLoading by mutableStateOf(false)
    var kindsError by mutableStateOf<String?>(null)
    var kindsRequiresLogin by mutableStateOf(false)
    var selectedKindIdx by mutableIntStateOf(0)
    private var kindsJob: Job? = null
    internal var activeKindsTargetUrl: String? = null

    var exploreNovels by mutableStateOf<List<OnlineNovelSummary>>(emptyList())
    var explorePage by mutableIntStateOf(1)
    var exploreBundledEndPage by mutableIntStateOf(1)
    var continuousAnchorPage by mutableIntStateOf(1)
    var explorePageBoundaries by mutableStateOf<List<ContinuousPageBoundary>>(emptyList())
    var continuousVisiblePage by mutableIntStateOf(1)
    var exploreHasMore by mutableStateOf(false)
    var exploreLoading by mutableStateOf(false)
    var exploreLoadingMore by mutableStateOf(false)
    var exploreError by mutableStateOf<String?>(null)
    val exploreSnapshotsByTabId = mutableStateMapOf<String, List<OnlineNovelSummary>>()
    val novelBySummaryKey = LinkedHashMap<String, OnlineNovelSummary>()
    var isPagedBrowseFlow: Boolean = true
    var isListViewMode: Boolean = false
    var coverlessAvailStageHeightDp: Float = 590f
    private val pagedCarryoverByStreamPage = HashMap<String, List<OnlineNovelSummary>>()
    private var exploreJob: Job? = null
    private var exploreMoreJob: Job? = null

    var submittedSearch by mutableStateOf("")
    var searchSections by mutableStateOf<List<OnlineSearchSourceSection>>(emptyList())
    val searchNovelsBySource = mutableStateMapOf<String, List<OnlineNovelSummary>>()
    var searchResults by mutableStateOf<List<OnlineNovelSummary>>(emptyList())
    var searchLoading by mutableStateOf(false)
    var searchError by mutableStateOf<String?>(null)
    var searchServerPartitionIdx by mutableIntStateOf(0)
    var searchServerSortIdx by mutableIntStateOf(0)
    var searchServerOverrideSourceUrl by mutableStateOf<String?>(null)
    var searchServerUrlOverride by mutableStateOf<String?>(null)
    private var searchJob: Job? = null
    private var singleSearchReloadJob: Job? = null
    private var loadMoreSearchJob: Job? = null

    var webFilterState by mutableStateOf(NovelWebFilterState())

    val activeKind: LegadoExploreKind?
        get() {
            val raw = activeKinds.getOrNull(selectedKindIdx.coerceIn(0, (activeKinds.size - 1).coerceAtLeast(0)))
                ?: return null
            return applyNovelWebFilter(raw, webFilterState)
        }

    private fun webFilterCacheSuffix(): String =
        if (webFilterState == NovelWebFilterState()) ""
        else "_f${webFilterState.type}_${webFilterState.level}_${webFilterState.translate}_${webFilterState.sort}"

    fun exploreTabId(sourceUrl: String?, kindIdx: Int, page: Int): String =
        "novel_${sourceUrl ?: "none"}_k${kindIdx}${webFilterCacheSuffix()}_p$page"

    fun exploreContinuousTabId(sourceUrl: String?, kindIdx: Int, anchorPage: Int): String =
        "novel_${sourceUrl ?: "none"}_k${kindIdx}${webFilterCacheSuffix()}_cont_p$anchorPage"

    private fun indexNovels(list: List<OnlineNovelSummary>) {
        for (n in list) {
            novelBySummaryKey["${n.sourceUrl}::${n.bookUrl}"] = n
        }
    }

    internal fun isSourceReadyForReuse(sourceUrl: String): Boolean =
        activeKindsTargetUrl == sourceUrl &&
            activeKinds.isNotEmpty() &&
            !activeKinds.all { LegadoBookSource.isAccountExploreKind(it) } &&
            kindsError == null &&
            !kindsRequiresLogin &&
            exploreError == null &&
            exploreNovels.isNotEmpty() &&
            explorePage == 1 &&
            continuousVisiblePage == 1

    fun resetToFirstPage(src: LegadoBookSource?) {
        if (src == null) return
        val kind = activeKind
        if (kind != null && (explorePage != 1 || continuousAnchorPage != 1 || continuousVisiblePage != 1 || explorePageBoundaries.size > 1)) {
            loadExplore(src, kind, page = 1, forceRefresh = false)
        } else {
            explorePage = 1
            exploreBundledEndPage = 1
            continuousAnchorPage = 1
            continuousVisiblePage = 1
        }
    }

    fun selectSource(sourceUrl: String) {
        if (selectedSourceUrl != sourceUrl) {
            kindsJob?.cancel()
            exploreJob?.cancel()
            exploreMoreJob?.cancel()
            selectedSourceUrl = sourceUrl
            saveNovelSourceUrl(appContext, sourceUrl)
            activeKindsTargetUrl = null
            activeKinds = emptyList()
            kindsLoading = false
            kindsError = null
            kindsRequiresLogin = false
            selectedKindIdx = 0
            webFilterState = NovelWebFilterState()
            explorePage = 1
            exploreBundledEndPage = 1
            continuousAnchorPage = 1
            explorePageBoundaries = emptyList()
            continuousVisiblePage = 1
            exploreNovels = emptyList()
            exploreHasMore = false
            exploreError = null
            exploreLoading = false
            exploreLoadingMore = false
            pagedCarryoverByStreamPage.clear()
        }
    }

    fun reloadExploreAndKinds(
        src: LegadoBookSource?,
        forceRefresh: Boolean = true,
    ) {
        kindsJob?.cancel()
        exploreJob?.cancel()
        exploreMoreJob?.cancel()
        exploreLoadingMore = false
        if (src == null) {
            activeKindsTargetUrl = null
            activeKinds = emptyList()
            kindsLoading = false
            kindsError = null
            kindsRequiresLogin = false
            exploreNovels = emptyList()
            exploreHasMore = false
            exploreError = null
            exploreLoading = false
            return
        }
        val sourceUrl = src.bookSourceUrl
        activeKindsTargetUrl = sourceUrl
        kindsError = null
        kindsRequiresLogin = false
        exploreError = null
        if (forceRefresh) pagedCarryoverByStreamPage.clear()

        val cached = if (!forceRefresh) repo.peekCachedExploreKinds(sourceUrl) else null
        if (cached != null && cached.isNotEmpty() && !cached.all { LegadoBookSource.isAccountExploreKind(it) }) {
            kindsLoading = false
            activeKinds = cached
            val defaultIdx = LegadoBookSource.pickDefaultExploreKindIndex(cached)
            selectedKindIdx = defaultIdx
            val targetKind = cached.getOrNull(defaultIdx)
            if (targetKind != null) {
                loadExplore(src, targetKind, page = 1, forceRefresh = false, kindIdxOverride = defaultIdx)
            } else {
                exploreNovels = emptyList()
                exploreHasMore = false
                exploreLoading = false
            }
            return
        }

        if (!src.hasDynamicExplore) {
            val staticKinds = src.exploreKinds
            kindsLoading = false
            activeKinds = staticKinds
            val defaultIdx = LegadoBookSource.pickDefaultExploreKindIndex(staticKinds)
            selectedKindIdx = defaultIdx
            val targetKind = staticKinds.getOrNull(defaultIdx)
            if (targetKind != null) {
                loadExplore(src, targetKind, page = 1, forceRefresh = forceRefresh, kindIdxOverride = defaultIdx)
            } else {
                exploreNovels = emptyList()
                exploreHasMore = false
                exploreLoading = false
            }
            return
        }

        kindsLoading = true
        exploreLoading = false
        kindsJob = scope.launch {
            val res = runCatching {
                repo.resolveExploreKindsWithStatus(sourceUrl, forceRefresh = forceRefresh)
            }.getOrElse { err ->
                LegadoExploreKindsResult(
                    kinds = emptyList(),
                    error = err.message ?: "获取分类失败",
                    requiresLogin = false,
                )
            }
            if (activeKindsTargetUrl != sourceUrl) return@launch
            kindsLoading = false
            activeKinds = res.kinds
            kindsError = res.error
            kindsRequiresLogin = res.requiresLogin
            val defaultIdx = LegadoBookSource.pickDefaultExploreKindIndex(res.kinds)
            selectedKindIdx = defaultIdx
            val targetKind = res.kinds.getOrNull(defaultIdx)
            if (targetKind != null) {
                loadExplore(src, targetKind, page = 1, forceRefresh = forceRefresh, kindIdxOverride = defaultIdx)
            } else {
                exploreNovels = emptyList()
                exploreHasMore = false
                exploreError = res.error
                exploreLoading = false
            }
        }
    }

    fun selectKind(index: Int, source: LegadoBookSource?) {
        val safeIdx = index.coerceIn(0, (activeKinds.size - 1).coerceAtLeast(0))
        selectedKindIdx = safeIdx
        val raw = activeKinds.getOrNull(safeIdx)
        val kind = raw?.let { applyNovelWebFilter(it, webFilterState) }
        loadExplore(source, kind, page = 1, kindIdxOverride = safeIdx)
    }

    fun updateWebFilter(next: NovelWebFilterState, source: LegadoBookSource?) {
        if (webFilterState == next) return
        webFilterState = next
        val kind = activeKind ?: return
        loadExplore(source, kind, page = 1, forceRefresh = false, kindIdxOverride = selectedKindIdx)
    }

    fun loadExplore(
        src: LegadoBookSource?,
        kind: LegadoExploreKind?,
        page: Int,
        forceRefresh: Boolean = false,
        kindIdxOverride: Int? = null,
    ) {
        if (src == null || kind == null) {
            exploreNovels = emptyList()
            exploreBundledEndPage = 1
            explorePageBoundaries = emptyList()
            continuousVisiblePage = 1
            exploreHasMore = false
            exploreError = null
            exploreLoading = false
            return
        }
        val safePage = page.coerceAtLeast(1)
        val effectiveKindIdx = kindIdxOverride ?: selectedKindIdx
        val tabId = exploreTabId(src.bookSourceUrl, effectiveKindIdx, safePage)
        val streamKey = "${src.bookSourceUrl}::${kind.url}"
        if (safePage == 1 || forceRefresh) {
            pagedCarryoverByStreamPage.keys.removeIf { it.startsWith("$streamKey::") }
        }
        val carryIn = if (safePage > 1) pagedCarryoverByStreamPage["$streamKey::$safePage"].orEmpty() else emptyList()
        fun isCoverRichGrid3(rawNovels: List<OnlineNovelSummary>): Boolean =
            isPagedBrowseFlow &&
                !isListViewMode &&
                rawNovels.isNotEmpty() &&
                rawNovels.count { it.coverUrl.isNotBlank() } * 4 >= rawNovels.size
        fun applyPagedAlignment(
            rawNovels: List<OnlineNovelSummary>,
            hasMore: Boolean,
            endPage: Int = safePage,
        ): List<OnlineNovelSummary> {
            if (!isPagedBrowseFlow || rawNovels.isEmpty()) return rawNovels
            val isCoverless = rawNovels.count { it.coverUrl.isNotBlank() } * 4 < rawNovels.size
            val pageUnit = when {
                isCoverless -> computeCoverlessRowsPerPagedScreen(
                    comics = rawNovels.map { it.toUnifiedFeedSummary() },
                    availStageHeightDp = coverlessAvailStageHeightDp,
                )
                isListViewMode -> 3
                else -> 9
            }
            val aligned = alignPagedFeedSlice(
                rawItems = rawNovels,
                carryoverIn = carryIn,
                hasMore = hasMore,
                pageUnit = pageUnit,
                keyOf = { it.bookUrl },
                trimFullPagesWhenNoMore = true,
                reserveNextSlot = false,
            )
            if (aligned.carryoverOut.isNotEmpty()) {
                pagedCarryoverByStreamPage["$streamKey::${endPage + 1}"] = aligned.carryoverOut
            } else {
                pagedCarryoverByStreamPage.remove("$streamKey::${endPage + 1}")
            }
            return aligned.displayed
        }
        exploreJob?.cancel()
        exploreMoreJob?.cancel()
        exploreLoadingMore = false
        val prevPagedTabId = exploreTabId(src.bookSourceUrl, selectedKindIdx, explorePage)
        val prevContTabId = exploreContinuousTabId(src.bookSourceUrl, selectedKindIdx, continuousAnchorPage)
        val contTabId = exploreContinuousTabId(src.bookSourceUrl, effectiveKindIdx, safePage)
        if (exploreNovels.isNotEmpty() && (prevPagedTabId != tabId || prevContTabId != contTabId)) {
            if (exploreSnapshotsByTabId[prevPagedTabId].isNullOrEmpty()) {
                exploreSnapshotsByTabId[prevPagedTabId] = exploreNovels
            }
            exploreSnapshotsByTabId[prevContTabId] = exploreNovels
        }
        suspend fun extendGrid3BundleIfNeeded(
            initialRaw: List<OnlineNovelSummary>,
            initialShown: List<OnlineNovelSummary>,
            initialHasMore: Boolean,
        ) {
            if (!shouldExtendGrid3PagedBundle(
                    isPagedMode = isPagedBrowseFlow,
                    isGrid3 = isCoverRichGrid3(initialRaw),
                    currentItemCount = initialShown.size,
                    hasMore = initialHasMore,
                    extraPagesFetched = 0,
                )
            ) {
                return
            }
            val accumRaw = ArrayList<OnlineNovelSummary>(initialRaw.size + 32).apply { addAll(initialRaw) }
            val seenUrls = initialRaw.mapTo(HashSet(initialRaw.size + 32)) { it.bookUrl }
            var curShown = initialShown
            var endPage = safePage
            var hasMoreNow = initialHasMore
            var extraFetched = 0
            while (shouldExtendGrid3PagedBundle(
                    isPagedMode = isPagedBrowseFlow,
                    isGrid3 = isCoverRichGrid3(accumRaw),
                    currentItemCount = curShown.size,
                    hasMore = hasMoreNow,
                    extraPagesFetched = extraFetched,
                )
            ) {
                val nextP = endPage + 1
                val extraRes = repo.peekCachedExplore(src.bookSourceUrl, kind.url, nextP)
                    ?: repo.loadExplore(src.bookSourceUrl, kind, nextP, forceRefresh = forceRefresh)
                if ((selectedSourceUrl != null && selectedSourceUrl != src.bookSourceUrl) ||
                    activeKindsTargetUrl != src.bookSourceUrl ||
                    activeKind?.url != kind.url ||
                    explorePage != safePage
                ) {
                    return
                }
                extraFetched += 1
                val newlyAdded = extraRes.novels.filter { seenUrls.add(it.bookUrl) }
                if (newlyAdded.isEmpty()) {
                    if (extraRes.error == null) {
                        hasMoreNow = false
                        exploreHasMore = false
                    }
                    break
                }
                pagedCarryoverByStreamPage.remove("$streamKey::$nextP")
                accumRaw.addAll(newlyAdded)
                endPage = nextP
                hasMoreNow = extraRes.hasMore
                curShown = applyPagedAlignment(accumRaw, hasMoreNow, endPage)
                indexNovels(newlyAdded)
                indexNovels(curShown)
                exploreSnapshotsByTabId[tabId] = curShown
                exploreSnapshotsByTabId[contTabId] = curShown
                exploreNovels = curShown
                exploreBundledEndPage = endPage
                exploreHasMore = hasMoreNow
            }
        }
        val cached = if (!forceRefresh) repo.peekCachedExplore(src.bookSourceUrl, kind.url, safePage) else null
        if (cached != null && cached.novels.isNotEmpty()) {
            val shown = applyPagedAlignment(cached.novels, cached.hasMore, safePage)
            indexNovels(cached.novels)
            indexNovels(shown)
            exploreSnapshotsByTabId[tabId] = shown
            exploreSnapshotsByTabId[contTabId] = shown
            exploreNovels = shown
            explorePageBoundaries = listOf(ContinuousPageBoundary(page = safePage, startIndex = 0))
            continuousAnchorPage = safePage
            continuousVisiblePage = safePage
            exploreHasMore = cached.hasMore
            exploreError = cached.error
            explorePage = safePage
            exploreBundledEndPage = safePage
            exploreLoading = false
            if (shouldExtendGrid3PagedBundle(
                    isPagedMode = isPagedBrowseFlow,
                    isGrid3 = isCoverRichGrid3(cached.novels),
                    currentItemCount = shown.size,
                    hasMore = cached.hasMore,
                    extraPagesFetched = 0,
                )
            ) {
                exploreJob = scope.launch {
                    extendGrid3BundleIfNeeded(cached.novels, shown, cached.hasMore)
                }
            }
            return
        }
        explorePage = safePage
        exploreBundledEndPage = safePage
        continuousAnchorPage = safePage
        continuousVisiblePage = safePage
        exploreNovels = emptyList()
        explorePageBoundaries = listOf(ContinuousPageBoundary(page = safePage, startIndex = 0))
        exploreLoading = true
        exploreError = null
        exploreJob = scope.launch {
            val res = repo.loadExplore(src.bookSourceUrl, kind, safePage, forceRefresh = forceRefresh)
            val shown = applyPagedAlignment(res.novels, res.hasMore, safePage)
            indexNovels(res.novels)
            indexNovels(shown)
            if (shown.isNotEmpty()) {
                exploreSnapshotsByTabId[tabId] = shown
                exploreSnapshotsByTabId[contTabId] = shown
            } else {
                exploreSnapshotsByTabId.remove(tabId)
                exploreSnapshotsByTabId.remove(contTabId)
            }
            exploreNovels = shown
            explorePageBoundaries = if (shown.isNotEmpty()) {
                listOf(ContinuousPageBoundary(page = safePage, startIndex = 0))
            } else {
                emptyList()
            }
            continuousVisiblePage = safePage
            exploreBundledEndPage = safePage
            exploreHasMore = res.hasMore
            exploreError = res.error
            exploreLoading = false
            extendGrid3BundleIfNeeded(res.novels, shown, res.hasMore)
        }
    }

    fun loadMoreExplore(
        src: LegadoBookSource?,
        kind: LegadoExploreKind?,
    ) {
        if (src == null || kind == null || exploreLoading || exploreLoadingMore || !exploreHasMore) return
        val nextPage = explorePage + 1
        val expectedSourceUrl = src.bookSourceUrl
        val expectedKindUrl = kind.url
        exploreMoreJob?.cancel()
        exploreLoadingMore = true
        exploreMoreJob = scope.launch {
            val res = repo.peekCachedExplore(expectedSourceUrl, expectedKindUrl, nextPage)
                ?: repo.loadExplore(expectedSourceUrl, kind, nextPage, forceRefresh = false)
            if (selectedSourceUrl != expectedSourceUrl || activeKind?.url != expectedKindUrl) {
                exploreLoadingMore = false
                return@launch
            }
            val existingUrls = exploreNovels.mapTo(HashSet()) { it.bookUrl }
            val appended = res.novels.filter { existingUrls.add(it.bookUrl) }
            if (res.novels.isNotEmpty()) {
                exploreSnapshotsByTabId[exploreTabId(expectedSourceUrl, selectedKindIdx, nextPage)] = res.novels
            }
            if (appended.isNotEmpty()) {
                val prevSize = exploreNovels.size
                indexNovels(appended)
                exploreNovels = exploreNovels + appended
                explorePage = nextPage
                exploreBundledEndPage = nextPage
                val baseBoundaries = explorePageBoundaries.ifEmpty {
                    listOf(ContinuousPageBoundary(page = (nextPage - 1).coerceAtLeast(1), startIndex = 0))
                }
                explorePageBoundaries = if (baseBoundaries.any { it.page == nextPage }) {
                    baseBoundaries
                } else {
                    baseBoundaries + ContinuousPageBoundary(page = nextPage, startIndex = prevSize)
                }
            }
            exploreHasMore = res.hasMore && appended.isNotEmpty()
            exploreLoadingMore = false
        }
    }

    fun runSearch(rawQuery: String, searchableSources: List<LegadoBookSource>) {
        val q = rawQuery.trim()
        submittedSearch = q
        searchJob?.cancel()
        if (q.isEmpty()) {
            searchSections = emptyList()
            searchNovelsBySource.clear()
            searchResults = emptyList()
            searchError = null
            searchLoading = false
            return
        }
        val targets = searchableSources.distinctBy { it.bookSourceUrl }.take(8)
        if (targets.isEmpty()) {
            searchSections = emptyList()
            searchNovelsBySource.clear()
            searchResults = emptyList()
            searchError = "当前已启用的轻小说书源均未配置搜索规则"
            searchLoading = false
            return
        }
        singleSearchReloadJob?.cancel()
        loadMoreSearchJob?.cancel()
        searchServerPartitionIdx = 0
        searchServerSortIdx = 0
        searchServerOverrideSourceUrl = null
        searchServerUrlOverride = null
        searchLoading = true
        searchError = null
        searchNovelsBySource.clear()
        searchResults = emptyList()
        searchSections = targets.map { src ->
            OnlineSearchSourceSection(
                sourceKey = src.bookSourceUrl,
                sourceName = src.bookSourceName,
                loading = true,
            )
        }
        // Streaming per-source concurrent search mirroring Comic search 1:1
        searchJob = scope.launch {
            coroutineScope {
                targets.forEach { src ->
                    launch {
                        val res = runCatching {
                            withTimeoutOrNull(25_000L) {
                                repo.searchSource(src.bookSourceUrl, q, page = 1)
                            } ?: com.squartor.reader.novel.OnlineNovelSearchResult(
                                sourceUrl = src.bookSourceUrl,
                                sourceName = src.bookSourceName,
                                novels = emptyList(),
                                hasMore = false,
                                error = "搜索超时，站点响应较慢，可稍后重试",
                            )
                        }.getOrElse { err ->
                            com.squartor.reader.novel.OnlineNovelSearchResult(
                                sourceUrl = src.bookSourceUrl,
                                sourceName = src.bookSourceName,
                                novels = emptyList(),
                                hasMore = false,
                                error = err.message ?: "搜索失败",
                            )
                        }
                        if (res.novels.isNotEmpty()) {
                            indexNovels(res.novels)
                            searchNovelsBySource[src.bookSourceUrl] = res.novels
                        }
                        val unified = res.novels.map { it.toUnifiedFeedSummary() }
                        searchSections = searchSections.map { sec ->
                            if (sec.sourceKey == src.bookSourceUrl) {
                                sec.copy(
                                    comics = unified,
                                    loading = false,
                                    hasMore = res.hasMore && unified.isNotEmpty(),
                                    currentPage = 1,
                                    error = res.error,
                                )
                            } else {
                                sec
                            }
                        }
                        searchResults = searchNovelsBySource.values.flatten()
                    }
                }
            }
            searchLoading = false
            searchError = if (searchSections.all { it.comics.isEmpty() }) {
                searchSections.firstNotNullOfOrNull { it.error } ?: "未找到相关轻小说"
            } else {
                null
            }
        }
    }

    fun reloadSingleSourceSearch(
        sourceUrl: String,
        partitionIdx: Int,
        sortIdx: Int,
        searchUrlOverride: String?,
    ) {
        val q = submittedSearch.trim()
        if (q.isEmpty()) return
        singleSearchReloadJob?.cancel()
        loadMoreSearchJob?.cancel()
        searchServerPartitionIdx = partitionIdx
        searchServerSortIdx = sortIdx
        searchServerOverrideSourceUrl = sourceUrl
        searchServerUrlOverride = searchUrlOverride
        searchSections = searchSections.map { sec ->
            if (sec.sourceKey == sourceUrl) {
                sec.copy(
                    comics = emptyList(),
                    loading = true,
                    loadingMore = false,
                    hasMore = false,
                    error = null,
                    currentPage = 1,
                )
            } else {
                sec
            }
        }
        singleSearchReloadJob = scope.launch {
            val res = runCatching {
                withTimeoutOrNull(25_000L) {
                    repo.searchSource(sourceUrl, q, page = 1, searchUrlOverride = searchUrlOverride)
                }
            }.getOrNull()
            if (res != null) {
                if (res.novels.isNotEmpty()) {
                    indexNovels(res.novels)
                }
                searchNovelsBySource[sourceUrl] = res.novels
                val unified = res.novels.map { it.toUnifiedFeedSummary() }
                searchSections = searchSections.map { sec ->
                    if (sec.sourceKey == sourceUrl) {
                        sec.copy(
                            comics = unified,
                            loading = false,
                            loadingMore = false,
                            hasMore = res.hasMore && unified.isNotEmpty(),
                            currentPage = 1,
                            error = res.error,
                        )
                    } else {
                        sec
                    }
                }
                searchResults = searchNovelsBySource.values.flatten()
            } else {
                searchSections = searchSections.map { sec ->
                    if (sec.sourceKey == sourceUrl) {
                        sec.copy(loading = false, loadingMore = false, error = "搜索超时，请稍后重试")
                    } else {
                        sec
                    }
                }
            }
        }
    }

    fun loadMoreSearch(sourceUrl: String) {
        val q = submittedSearch.trim()
        if (q.isEmpty()) return
        val sec = searchSections.firstOrNull { it.sourceKey == sourceUrl } ?: return
        if (sec.loading || sec.loadingMore || !sec.hasMore) return
        val nextPage = sec.currentPage + 1
        searchSections = searchSections.map {
            if (it.sourceKey == sourceUrl) it.copy(loadingMore = true) else it
        }
        val activeOverride = if (searchServerOverrideSourceUrl == sourceUrl) searchServerUrlOverride else null
        loadMoreSearchJob?.cancel()
        loadMoreSearchJob = scope.launch {
            val res = runCatching {
                withTimeoutOrNull(15_000L) {
                    repo.searchSource(sourceUrl, q, page = nextPage, searchUrlOverride = activeOverride)
                }
            }.getOrNull()
            if (res != null && res.novels.isNotEmpty()) {
                indexNovels(res.novels)
                val prevNovels = searchNovelsBySource[sourceUrl].orEmpty()
                val existingUrls = prevNovels.map { it.bookUrl }.toHashSet()
                val appendedNovels = res.novels.filter { it.bookUrl !in existingUrls }
                val mergedNovels = prevNovels + appendedNovels
                searchNovelsBySource[sourceUrl] = mergedNovels
                val unifiedMerged = mergedNovels.map { it.toUnifiedFeedSummary() }
                searchSections = searchSections.map {
                    if (it.sourceKey == sourceUrl) {
                        it.copy(
                            comics = unifiedMerged,
                            loadingMore = false,
                            hasMore = res.hasMore && appendedNovels.isNotEmpty(),
                            currentPage = nextPage,
                        )
                    } else {
                        it
                    }
                }
                searchResults = searchNovelsBySource.values.flatten()
            } else {
                searchSections = searchSections.map {
                    if (it.sourceKey == sourceUrl) it.copy(loadingMore = false, hasMore = false) else it
                }
            }
        }
    }

    fun goToSingleSourceSearchPage(sourceUrl: String, targetPage: Int) {
        val q = submittedSearch.trim()
        if (q.isEmpty()) return
        val safePage = targetPage.coerceAtLeast(1)
        val activeOverride = if (searchServerOverrideSourceUrl == sourceUrl) searchServerUrlOverride else null
        singleSearchReloadJob?.cancel()
        loadMoreSearchJob?.cancel()
        searchNovelsBySource[sourceUrl] = emptyList()
        searchSections = searchSections.map { sec ->
            if (sec.sourceKey == sourceUrl) {
                sec.copy(
                    comics = emptyList(),
                    loading = true,
                    loadingMore = false,
                    currentPage = safePage,
                    error = null,
                )
            } else {
                sec
            }
        }
        singleSearchReloadJob = scope.launch {
            val res = runCatching {
                withTimeoutOrNull(20_000L) {
                    repo.searchSource(sourceUrl, q, page = safePage, searchUrlOverride = activeOverride)
                }
            }.getOrNull()
            if (res != null) {
                if (res.novels.isNotEmpty()) {
                    indexNovels(res.novels)
                }
                searchNovelsBySource[sourceUrl] = res.novels
                val unified = res.novels.map { it.toUnifiedFeedSummary() }
                searchSections = searchSections.map { sec ->
                    if (sec.sourceKey == sourceUrl) {
                        sec.copy(
                            comics = unified,
                            loading = false,
                            loadingMore = false,
                            hasMore = res.hasMore && unified.isNotEmpty(),
                            currentPage = safePage,
                            error = res.error,
                        )
                    } else {
                        sec
                    }
                }
                searchResults = searchNovelsBySource.values.flatten()
            } else {
                searchSections = searchSections.map { sec ->
                    if (sec.sourceKey == sourceUrl) {
                        sec.copy(loading = false, loadingMore = false, error = "翻页超时，请稍后重试")
                    } else {
                        sec
                    }
                }
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        singleSearchReloadJob?.cancel()
        loadMoreSearchJob?.cancel()
        submittedSearch = ""
        searchSections = emptyList()
        searchNovelsBySource.clear()
        searchResults = emptyList()
        searchLoading = false
        searchError = null
    }
}

internal fun OnlineNovelSummary.toUnifiedFeedSummary(): VeneraComicSummary {
    val cleanIntro = LegadoSourceRepository.cleanLegadoIntroText(intro)
    val fallbackDesc = when {
        lastChapter.isNotBlank() -> "最新：$lastChapter"
        else -> listOfNotNull(
            wordCount.trim().takeIf { it.isNotEmpty() },
            updateDate.trim().takeIf { it.isNotEmpty() },
        ).joinToString(" · ")
    }
    return VeneraComicSummary(
        sourceKey = sourceUrl,
        sourceName = sourceName,
        id = bookUrl,
        title = title,
        subtitle = author,
        cover = coverUrl,
        tags = tags,
        description = cleanIntro.ifBlank { fallbackDesc },
        maxPage = null,
    )
}

@Composable
internal fun rememberOnlineLightNovelBrowseController(
    isActive: Boolean,
    searchExpanded: Boolean,
    searchQuery: String,
): Pair<OnlineLightNovelBrowseController, List<LegadoBookSource>> {
    val context = LocalContext.current
    val appCtx = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val repo = remember(context) { LegadoSourceRepository.getInstance(context) }
    val controller = remember(repo, scope, appCtx) { OnlineLightNovelBrowseController(repo, scope, appCtx) }
    LaunchedEffect(controller, appCtx) {
        OnlineBrowsePrefsSyncBus.version.collect { ver ->
            if (ver > 0L) {
                val syncedUrl = loadSavedNovelSourceUrl(appCtx)
                if (!syncedUrl.isNullOrBlank() && syncedUrl != controller.selectedSourceUrl) {
                    controller.selectedSourceUrl = syncedUrl
                }
            }
        }
    }
    val allSources by repo.sources.collectAsState()
    val enabledSources = remember(allSources) { allSources.filter { it.enabled } }
    val explorableSources = remember(enabledSources) { enabledSources.filter { it.hasExplore } }
    val searchableSources = remember(enabledSources) { enabledSources.filter { it.hasSearch } }

    val activeSource = remember(controller.selectedSourceUrl, explorableSources, enabledSources) {
        enabledSources.firstOrNull { it.bookSourceUrl == controller.selectedSourceUrl }
            ?: explorableSources.firstOrNull()
            ?: enabledSources.firstOrNull()
    }

    // Resolve static or dynamic `@js:` categories when activeSource changes
    LaunchedEffect(isActive, activeSource?.bookSourceUrl) {
        if (!isActive) return@LaunchedEffect
        val src = activeSource
        if (src == null) {
            controller.reloadExploreAndKinds(null, forceRefresh = false)
            return@LaunchedEffect
        }
        if (controller.isSourceReadyForReuse(src.bookSourceUrl)) {
            return@LaunchedEffect
        }
        controller.reloadExploreAndKinds(src, forceRefresh = false)
    }

    // Clear light novel search state when TopBar search closes (submissions happen explicitly on IME Search / history chip tap, 1:1 with Comic search and safe for rate-limited sources like Wenku8).
    LaunchedEffect(isActive, searchExpanded) {
        if (!isActive) return@LaunchedEffect
        if (!searchExpanded) {
            controller.clearSearch()
        }
    }

    return controller to enabledSources
}

/**
 * Single source of truth for the Light Novel left-slot category pill label shared by BOTH
 * [OnlineBrowseSecondaryChromeOverlay] (resting bar) and [OnlineBrowsePopoversLayer] (morphing anchor),
 * preventing any width/prefix mismatch or icon teleport during popover open/close transitions.
 */
internal fun buildCompactNovelCategoryAnchorLabel(
    activeKind: LegadoExploreKind?,
    t2sEnabled: Boolean,
): String = activeKind?.title?.displayAppZh(t2sEnabled)?.trim()?.ifBlank { "分类" } ?: "分类"

/**
 * Computes an adaptive equal-width column count (2 / 3 / 4) for a category chip group so chips span
 * 100% of the panel width symmetrically with zero empty right-hand gutter.
 */
internal fun computeBalancedNovelCategoryColumns(titles: List<String>): Int {
    if (titles.isEmpty()) return 3
    if (titles.size <= 2) return titles.size
    val visualUnits = titles.map { raw ->
        var u = 0f
        for (ch in raw.trim()) {
            u += if (ch.code <= 0x7F) 0.56f else 1f
        }
        u
    }.sorted()
    val p85 = visualUnits[(visualUnits.size * 85 / 100).coerceIn(0, visualUnits.lastIndex)]
    val maxU = visualUnits.last()
    return when {
        maxU <= 3.2f -> 4
        p85 <= 5.8f && maxU <= 7.5f -> 3
        else -> 2
    }
}
