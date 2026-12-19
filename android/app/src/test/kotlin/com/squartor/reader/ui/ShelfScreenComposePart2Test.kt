package com.squartor.reader.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.darkAppPalettes
import com.squartor.reader.ui.glass.LocalReadingNowRecentCoverBoundsPxState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.screens.DynamicSeriesModalMorphCornerShape
import com.squartor.reader.ui.screens.ReadingNowScreen
import com.squartor.reader.ui.screens.SeriesModalPanelGeometry
import com.squartor.reader.ui.screens.ShelfScreen
import com.squartor.reader.ui.screens.ShelfTabSwitchKey
import com.squartor.reader.ui.screens.ShelfViewMode
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h900dp")
class ShelfScreenComposePart2Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun shelfScreen_initialBooksArrivalDoesNotLingerEmptyPlaceholder() {
        val palette = darkAppPalettes[AppThemeId.wine]!!
        var booksState by mutableStateOf<List<BookEntry>>(emptyList())
        var loadingState by mutableStateOf(true)

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalReadingStyle provides ReadingStyle()) {
                ShelfScreen(
                    books = booksState,
                    shelves = emptyList(),
                    palette = palette,
                    onOpenBook = {},
                    onImportFilesClick = {},
                    onImportFolderClick = {},
                    onDeleteBooks = {},
                    onMoveBooksToShelf = { _, _ -> },
                    onGroupSeries = { _, _ -> },
                    onRemoveFromSeries = {},
                    onUpdateBookMeta = { _, _, _, _ -> },
                    onAddShelf = {},
                    onDeleteShelf = {},
                    isBooksLoading = loadingState,
                )
            }
        }

        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("导入你的第一本书").assertCountEquals(0)

        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot {
                booksState = sampleBooks()
                loadingState = false
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("导入你的第一本书").assertCountEquals(0)
        composeRule.onNodeWithText("默认书架").assertIsDisplayed()
        composeRule.onNodeWithText("在读").assertIsDisplayed()
        composeRule.onNodeWithText("未读").assertIsDisplayed()
        composeRule.onNodeWithText("全部").assertIsDisplayed()
    }

    @Test
    fun shelfScreen_emptyToPopulatedSnapSkipsFadeOutDelay() {
        val palette = darkAppPalettes[AppThemeId.wine]!!
        var booksState by mutableStateOf<List<BookEntry>>(emptyList())

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalReadingStyle provides ReadingStyle()) {
                ShelfScreen(
                    books = booksState,
                    shelves = emptyList(),
                    palette = palette,
                    onOpenBook = {},
                    onImportFilesClick = {},
                    onImportFolderClick = {},
                    onDeleteBooks = {},
                    onMoveBooksToShelf = { _, _ -> },
                    onGroupSeries = { _, _ -> },
                    onRemoveFromSeries = {},
                    onUpdateBookMeta = { _, _, _, _ -> },
                    onAddShelf = {},
                    onDeleteShelf = {},
                    isVisible = false,
                    isBooksLoading = false,
                )
            }
        }

        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("导入你的第一本书").assertExists()

        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { booksState = sampleBooks() }
        }
        // Only 1 frame (< 17ms) — must immediately swap out empty placeholder without lingering 140ms fadeOut.
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("导入你的第一本书").assertCountEquals(0)
        composeRule.onNodeWithText("默认书架").assertExists()
        composeRule.onNodeWithText("在读").assertExists()
        composeRule.onNodeWithText("未读").assertExists()
        composeRule.onNodeWithText("全部").assertExists()
    }

    @Test
    fun shelfScreen_nineGridPagination_alignsRow3WithReadingNow_flipsAndInterruptsSmoothly() {
        val base = sampleBooks().first()
        val books = (0..11).map { idx ->
            base.copy(
                id = "grid_$idx",
                title = "九宫格测试书_${idx.toString().padStart(2, '0')}",
                coverPath = "/tmp/grid_cover_$idx.jpg",
                seriesOverride = "__ungrouped__",
                lastReadAtMillis = 500_000L - idx * 1000L,
                importedAtMillis = 400_000L - idx * 1000L,
                progress = 0.25,
            )
        }
        var showShelf by mutableStateOf(false)
        var boundsResolver: ((String) -> Rect?)? = null
        val sharedRecentBounds = mutableStateOf(Offset.Unspecified)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            Box(modifier = Modifier.size(412.dp, 900.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(
                        shelfViewMode = "ListView",
                        shelfBrowseMode = "PagedFlip",
                    ),
                    LocalVitroBackdrop provides backdrop,
                    LocalVitroPopoverHost provides popoverHost,
                    LocalReadingNowRecentCoverBoundsPxState provides sharedRecentBounds,
                ) {
                    if (!showShelf) {
                        ReadingNowScreen(
                            books = books,
                            todaySeconds = 420,
                            weekSeconds = 3000,
                            monthSeconds = 3600,
                            weekDailySeconds = listOf(0, 420, 0, 0, 0, 0, 0),
                            palette = palette,
                            onOpenBook = {},
                            onOpenShelf = {},
                            onOpenStats = {},
                            onToggleBrightness = {},
                        )
                    } else {
                        ShelfScreen(
                            books = books,
                            shelves = emptyList(),
                            palette = palette,
                            onOpenBook = {},
                            onImportFilesClick = {},
                            onImportFolderClick = {},
                            onDeleteBooks = {},
                            onMoveBooksToShelf = { _, _ -> },
                            onGroupSeries = { _, _ -> },
                            onRemoveFromSeries = {},
                            onUpdateBookMeta = { _, _, _, _ -> },
                            onAddShelf = {},
                            onDeleteShelf = {},
                            onRegisterBoundsResolver = { boundsResolver = it },
                        )
                    }
                }
                VitroPopoverOverlayHost(hostState = popoverHost, fallbackBackdrop = backdrop)
            }
        }
        composeRule.waitForIdle()
        val recentBounds = sharedRecentBounds.value
        assertTrue("Expected ReadingNow recent cover bounds to be reported, got $recentBounds", recentBounds != Offset.Unspecified)

        showShelf = true
        composeRule.waitForIdle()

        // Single-column list mode with waterfall header renders 2 Hero-sized rows on Page 0 (0..1) and 3 rows/page on Page 1+ (2..4)
        composeRule.onNodeWithText("默认书架").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_00").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_01").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("上翻查看更多书架书籍").assertDoesNotExist()
        val listCoverRect = boundsResolver?.invoke("grid_0")
        assertTrue("Expected default list card cover bounds to be registered", listCoverRect != null)
        val densityPx = composeRule.density.density
        assertTrue(
            "Expected Hero-sized list card cover height (>= 140dp), got ${listCoverRect!!.height / densityPx}dp",
            listCoverRect.height >= 140f * densityPx,
        )

        // Vertical swipe up flips single-column list pager from Page 0 (0..1) -> Page 1 (2..4) while collapsing waterfall header
        composeRule.onRoot().performTouchInput {
            swipeUp(
                startY = height * 0.72f,
                endY = height * 0.24f,
                durationMillis = 220L,
            )
        }
        composeRule.mainClock.advanceTimeBy(480L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("九宫格测试书_02").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_04").assertIsDisplayed()

        // Switch to 3-column grid mode directly via inline-grouped More -> 三列网格
        composeRule.onNodeWithContentDescription("更多操作").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("三列网格").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(480L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("九宫格测试书_00").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_01").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_02").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_03").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("上翻查看更多书架书籍").assertDoesNotExist()

        val row2CoverRect = boundsResolver.invoke("grid_2")
        assertTrue("Expected Row 1 book cover bounds to be registered", row2CoverRect != null)
        assertTrue(
            "Expected 3-column Shelf cover width (>= 90dp), got ${row2CoverRect!!.width / densityPx}dp",
            row2CoverRect.width >= 90f * densityPx,
        )

        // Paged upward swipe flips cleanly across unified 9-book big semi-glass cards (Page 0 -> Page 1)
        composeRule.onRoot().performTouchInput {
            swipeUp(
                startY = height * 0.72f,
                endY = height * 0.24f,
                durationMillis = 220L,
            )
        }
        composeRule.mainClock.advanceTimeBy(480L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("九宫格测试书_11").assertIsDisplayed()
    }

    @Test
    fun shelfScreen_topLeftShelfSwitcherDropdownAndScopedCountsWork() {
        val base = sampleBooks().first()
        val books = listOf(
            base.copy(id = "d1", title = "默认书A", seriesOverride = "__ungrouped__", progress = 0.0, lastReadAtMillis = null, shelfName = null),
            base.copy(id = "d2", title = "默认书B", seriesOverride = "__ungrouped__", progress = 0.4, shelfName = null),
            base.copy(id = "c1", title = "科幻书1", seriesOverride = "__ungrouped__", progress = 0.3, shelfName = "科幻"),
            base.copy(id = "c2", title = "科幻书2", seriesOverride = "__ungrouped__", progress = 0.0, lastReadAtMillis = null, shelfName = "科幻"),
            base.copy(id = "c3", title = "科幻书3", seriesOverride = "__ungrouped__", progress = 0.0, lastReadAtMillis = null, shelfName = "科幻"),
        )
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            Box(modifier = Modifier.size(412.dp, 900.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                    LocalVitroPopoverHost provides popoverHost,
                ) {
                    ShelfScreen(
                        books = books,
                        shelves = listOf("科幻"),
                        palette = palette,
                        onOpenBook = {},
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                    )
                }
                VitroPopoverOverlayHost(hostState = popoverHost, fallbackBackdrop = backdrop)
            }
        }
        composeRule.waitForIdle()

        // Top-left capsule displays 默认书架; straddling compact Mini-Dock displays 在读/未读/全部
        composeRule.onNodeWithText("默认书架").assertIsDisplayed()
        composeRule.onNodeWithText("在读").assertIsDisplayed()
        composeRule.onNodeWithText("未读").assertIsDisplayed()
        composeRule.onNodeWithText("全部").assertIsDisplayed()

        // Tap top-left `• 书架 | 默认书架 ⌄` capsule to open direct 1-level shelf switcher -> `科幻`
        composeRule.onNodeWithContentDescription("切换书架").performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("新建书架").assertIsDisplayed()
        composeRule.onNodeWithText("科幻").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(480L)
        composeRule.waitForIdle()

        // Top-left badge updates to "科幻" + scoped reading books render immediately
        composeRule.onNodeWithText("科幻").assertIsDisplayed()
        composeRule.onNodeWithText("科幻书1").assertIsDisplayed()
        composeRule.onAllNodesWithText("科幻书2").assertCountEquals(0)
    }

    @Test
    fun shelfTabSwitchKey_excludesSortModeForInPlaceReorder() {
        val keyA = ShelfTabSwitchKey(
            tabIndex = 0,
            selectedTab = "全部",
            viewMode = ShelfViewMode.ListView,
        )
        val keyB = ShelfTabSwitchKey(
            tabIndex = 0,
            selectedTab = "全部",
            viewMode = ShelfViewMode.ListView,
        )
        val keyDifferentView = keyA.copy(viewMode = ShelfViewMode.Grid3)
        assertEquals(keyA, keyB)
        assertTrue(keyA != keyDifferentView)
    }

    @Test
    fun dynamicSeriesModalMorphCornerShape_handlesBoundariesAndUniformCircularCorners() {
        val geom = SeriesModalPanelGeometry().apply {
            overlayW = 1080f
            overlayH = 2400f
            startW = 240f
            startH = 340f
            endW = 960f
            endH = 1440f
        }
        val rawW = mutableFloatStateOf(0f)
        val rawH = mutableFloatStateOf(0f)
        val shape = DynamicSeriesModalMorphCornerShape(
            originTopCornerPx = 18f,
            originBottomCornerPx = 18f,
            targetCornerPx = 72f,
            panelGeometry = geom,
            rawWidthTState = rawW,
            rawHeightTState = rawH,
        )
        val density = Density(3f)
        val samples = listOf(
            Triple(-0.5f, -0.5f, Size(960f, 1440f)),
            Triple(0f, 0f, Size(960f, 1440f)),
            Triple(0.5f, 0.35f, Size(960f, 1440f)),
            Triple(1f, 1f, Size(960f, 1440f)),
            Triple(1.5f, 1.4f, Size(960f, 1440f)),
            Triple(0.5f, 0.5f, Size.Zero),
            Triple(0.5f, 0.5f, Size(2f, 2f)),
        )
        for ((wT, hT, sz) in samples) {
            rawW.floatValue = wT
            rawH.floatValue = hT
            val outline = shape.createOutline(sz, LayoutDirection.Ltr, density)
            assertTrue(outline is Outline.Rounded)
            val rr = (outline as Outline.Rounded).roundRect
            val maxR = minOf(sz.width, sz.height) * 0.5f
            // Must produce uniform circular corners (rx == ry) within [0, maxR] for fast analytic Skia clip
            assertEquals(rr.topLeftCornerRadius.x, rr.topLeftCornerRadius.y, 1e-4f)
            assertEquals(rr.bottomLeftCornerRadius.x, rr.bottomLeftCornerRadius.y, 1e-4f)
            assertTrue(rr.topLeftCornerRadius.x.isFinite() && rr.topLeftCornerRadius.x in 0f..maxR + 1e-4f)
            assertTrue(rr.bottomLeftCornerRadius.x.isFinite() && rr.bottomLeftCornerRadius.x in 0f..maxR + 1e-4f)
        }
    }

    @Test
    fun shelfScreen_inPlaceSortChangePreservesUniqueItemsAndUpdatesOrder() {
        val base = sampleBooks().first()
        val books = listOf(
            base.copy(
                id = "b_beta",
                title = "Beta 书",
                seriesOverride = "__ungrouped__",
                lastReadAtMillis = 3_000L,
                importedAtMillis = 1_000L,
                progress = 0.20,
            ),
            base.copy(
                id = "b_gamma",
                title = "Gamma 书",
                seriesOverride = "__ungrouped__",
                lastReadAtMillis = 2_000L,
                importedAtMillis = 3_000L,
                progress = 0.90,
            ),
            base.copy(
                id = "b_alpha",
                title = "Alpha 书",
                seriesOverride = "__ungrouped__",
                lastReadAtMillis = 1_000L,
                importedAtMillis = 2_000L,
                progress = 0.50,
            ),
        )
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            Box(modifier = Modifier.size(412.dp, 900.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(shelfViewMode = "ListView"),
                    LocalVitroBackdrop provides backdrop,
                    LocalVitroPopoverHost provides popoverHost,
                ) {
                    ShelfScreen(
                        books = books,
                        shelves = emptyList(),
                        palette = palette,
                        onOpenBook = {},
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                    )
                }
                VitroPopoverOverlayHost(hostState = popoverHost, fallbackBackdrop = backdrop)
            }
        }
        composeRule.waitForIdle()

        // Default Recent sort: Beta (3000) -> Gamma (2000) -> Alpha (1000)
        val recentBetaTop = composeRule.onAllNodesWithText("Beta 书").onFirst().getUnclippedBoundsInRoot().top
        val recentGammaTop = composeRule.onAllNodesWithText("Gamma 书").onFirst().getUnclippedBoundsInRoot().top
        val recentAlphaTop = composeRule.onAllNodesWithText("Alpha 书").onFirst().getUnclippedBoundsInRoot().top
        assertTrue("Expected Beta above Gamma in Recent sort", recentBetaTop < recentGammaTop)
        assertTrue("Expected Gamma above Alpha in Recent sort", recentGammaTop < recentAlphaTop)

        // Switch to Title sort IN-PLACE (no AnimatedContent teardown/duplication)
        composeRule.onNodeWithContentDescription("排序方式").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("按书名排序").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()

        val titleAlphaTop = composeRule.onAllNodesWithText("Alpha 书").onFirst().getUnclippedBoundsInRoot().top
        val titleBetaTop = composeRule.onAllNodesWithText("Beta 书").onFirst().getUnclippedBoundsInRoot().top
        val titleGammaTop = composeRule.onAllNodesWithText("Gamma 书").onFirst().getUnclippedBoundsInRoot().top
        assertTrue("Expected Alpha above Beta in Title sort", titleAlphaTop < titleBetaTop)
        assertTrue("Expected Beta above Gamma in Title sort", titleBetaTop < titleGammaTop)

        // Switch to Progress sort: Gamma (90%) -> Alpha (50%) -> Beta (20%)
        composeRule.onNodeWithContentDescription("排序方式").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("按阅读进度").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()

        val progGammaTop = composeRule.onAllNodesWithText("Gamma 书").onFirst().getUnclippedBoundsInRoot().top
        val progAlphaTop = composeRule.onAllNodesWithText("Alpha 书").onFirst().getUnclippedBoundsInRoot().top
        val progBetaTop = composeRule.onAllNodesWithText("Beta 书").onFirst().getUnclippedBoundsInRoot().top
        assertTrue("Expected Gamma above Alpha in Progress sort", progGammaTop < progAlphaTop)
        assertTrue("Expected Alpha above Beta in Progress sort", progAlphaTop < progBetaTop)
    }

    @Test
    fun seriesModal_dragReorderInListModeResistsStaleExternalSnapshot() {
        val base = sampleBooks().first()
        val initialSeries = listOf(
            base.copy(id = "sv1", title = "星尘物语 01", seriesOverride = "星尘物语", seriesOrder = 1, lastReadAtMillis = 3_000L),
            base.copy(id = "sv2", title = "星尘物语 02", seriesOverride = "星尘物语", seriesOrder = 2, lastReadAtMillis = 2_000L),
            base.copy(id = "sv3", title = "星尘物语 03", seriesOverride = "星尘物语", seriesOrder = 3, lastReadAtMillis = 1_000L),
        )
        var booksState by mutableStateOf(initialSeries)
        var staleTrigger by mutableIntStateOf(0)
        var committedOrder: List<String>? = null
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            val readTrigger = staleTrigger
            Box(modifier = Modifier.size(412.dp, 900.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                    LocalVitroPopoverHost provides popoverHost,
                ) {
                    ShelfScreen(
                        books = if (readTrigger >= 0) booksState else booksState,
                        shelves = emptyList(),
                        palette = palette,
                        onOpenBook = {},
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onReorderSeriesBooks = { orderedIds ->
                            // Intentionally delay applying to booksState to simulate async DB write
                            committedOrder = orderedIds
                        },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                    )
                }
                VitroPopoverOverlayHost(hostState = popoverHost, fallbackBackdrop = backdrop)
            }
        }
        composeRule.waitForIdle()

        // Open Series modal and switch to List view + Reorder mode
        composeRule.onNodeWithText("星尘物语").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("系列更多操作").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("切换为列表视图").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("系列更多操作").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("调整分卷顺序").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()

        fun modalRowTop(title: String): androidx.compose.ui.unit.Dp {
            val nodes = composeRule.onAllNodesWithText(title).fetchSemanticsNodes()
            // Modal list row sits inside the centered series drawer (below y = 260dp), excluding background shelf & hidden hero overlay
            val modalNodes = nodes.filter { with(composeRule.density) { it.boundsInRoot.top.toDp() } > 260.dp }
            return with(composeRule.density) { modalNodes.minOf { it.boundsInRoot.top }.toDp() }
        }
        val row1BeforeTop = modalRowTop("星尘物语 01")
        val row2BeforeTop = modalRowTop("星尘物语 02")
        assertTrue("Expected vol 1 above vol 2 before drag", row1BeforeTop < row2BeforeTop)

        // Pause autoAdvance so waitForIdle() doesn't fast-forward past the 700ms stale-commit guard
        composeRule.mainClock.autoAdvance = false
        try {
            // Drag row 1's drag handle down past row 2 (using incremental moveBy steps like real touch input)
            val deltaY = with(composeRule.density) { (row2BeforeTop - row1BeforeTop + 28.dp).toPx() }
            composeRule.onAllNodesWithContentDescription("拖动调整顺序").onFirst().performTouchInput {
                down(center)
                val steps = 8
                for (s in 1..steps) {
                    moveBy(Offset(0f, deltaY / steps), delayMillis = 24L)
                }
                up()
            }
            composeRule.waitForIdle()
            repeat(12) { composeRule.mainClock.advanceTimeByFrame() }

            // Force a stale parent recomposition while booksState still holds old order [sv1, sv2, sv3]
            staleTrigger++
            composeRule.waitForIdle()
            repeat(12) { composeRule.mainClock.advanceTimeByFrame() }

            val captured = committedOrder
            assertTrue("Expected onReorderSeriesBooks callback to fire with reordered IDs", captured != null && captured.first() != "sv1")

            // UI must NOT flash back to stale [sv1, sv2, sv3] order before async commit arrives (< 700ms)
            val row1Pending = modalRowTop("星尘物语 01")
            val row2Pending = modalRowTop("星尘物语 02")
            assertTrue("Stale snapshot must not revert vol 2 below vol 1", row2Pending < row1Pending)

            // Now deliver the async committed order from ViewModel/DB and verify order stays settled
            val byId = initialSeries.associateBy { it.id }
            booksState = captured!!.mapIndexed { idx, id -> byId.getValue(id).copy(seriesOrder = idx + 1) }
            repeat(20) { composeRule.mainClock.advanceTimeByFrame() }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()

        val row1Final = modalRowTop("星尘物语 01")
        val row2Final = modalRowTop("星尘物语 02")
        assertTrue("Expected vol 2 above vol 1 after async commit settles", row2Final < row1Final)
    }

    @Test
    fun folderImportSelectionModal_preselectsNewBooksAllowsToggleAndConfirmsSelected() {
        val existingBooks = listOf(
            sampleBooks().first().copy(title = "已有轻小说 第一卷"),
        )
        val preview = com.squartor.reader.ui.state.FolderScanPreviewState(
            folderName = "下载目录",
            isScanning = false,
            candidates = listOf(
                com.squartor.reader.ui.state.FolderScanCandidate(
                    id = "c1",
                    fileName = "已有轻小说 第一卷.epub",
                    displayTitle = "已有轻小说 第一卷",
                    format = "epub",
                    sizeBytes = 204800L,
                ),
                com.squartor.reader.ui.state.FolderScanCandidate(
                    id = "c2",
                    fileName = "新发现物语.epub",
                    displayTitle = "新发现物语",
                    format = "epub",
                    sizeBytes = 512000L,
                ),
                com.squartor.reader.ui.state.FolderScanCandidate(
                    id = "c3",
                    fileName = "短篇合集.txt",
                    displayTitle = "短篇合集",
                    format = "txt",
                    sizeBytes = 32768L,
                ),
            ),
        )
        var confirmed: List<com.squartor.reader.ui.state.FolderScanCandidate>? = null
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 900.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                ) {
                    com.squartor.reader.ui.screens.FolderImportSelectionModal(
                        previewState = preview,
                        existingBooks = existingBooks,
                        anchorBoundsInRoot = androidx.compose.ui.geometry.Rect(340f, 820f, 398f, 878f),
                        palette = palette,
                        style = ReadingStyle(),
                        backdrop = backdrop,
                        onPresentingChanged = {},
                        onDismiss = {},
                        onConfirmImport = { confirmed = it },
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        // Default selection skips "已有轻小说 第一卷" (2 new books selected)
        composeRule.onNodeWithText("已在书架").assertIsDisplayed()
        composeRule.onNodeWithText("导入所选 (2)").assertIsDisplayed()

        // Toggle c3 off -> 1 selected, then confirm
        composeRule.onNodeWithText("短篇合集").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("导入所选 (1)").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("c2"), confirmed?.map { it.id })
    }

    @Test
    fun seriesManageModeSupportsMultiSelectActionsAndScrimDismissWithoutNestedPopover() {
        val books = listOf(
            BookEntry(
                id = "sv1",
                title = "星尘物语 第一卷",
                author = "作者甲",
                format = BookFormat.epub,
                bookDir = "/tmp/sv1",
                sourcePath = "/tmp/sv1.epub",
                importedAtMillis = 1_700_000_000_000L,
                progress = 0.25,
                seriesOverride = "星尘物语",
                seriesOrder = 1,
                chapters = listOf(ReaderChapter(title = "第一章", href = "c1.xhtml", filePath = "c1.xhtml")),
            ),
            BookEntry(
                id = "sv2",
                title = "星尘物语 第二卷",
                author = "作者甲",
                format = BookFormat.epub,
                bookDir = "/tmp/sv2",
                sourcePath = "/tmp/sv2.epub",
                importedAtMillis = 1_700_000_000_000L,
                progress = 0.55,
                seriesOverride = "星尘物语",
                seriesOrder = 2,
                chapters = listOf(ReaderChapter(title = "第一章", href = "c1.xhtml", filePath = "c1.xhtml")),
            ),
            BookEntry(
                id = "sv3",
                title = "星尘物语 第三卷",
                author = "作者甲",
                format = BookFormat.epub,
                bookDir = "/tmp/sv3",
                sourcePath = "/tmp/sv3.epub",
                importedAtMillis = 1_700_000_000_000L,
                progress = 0.10,
                seriesOverride = "星尘物语",
                seriesOrder = 3,
                chapters = listOf(ReaderChapter(title = "第一章", href = "c1.xhtml", filePath = "c1.xhtml")),
            ),
        )
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = false)
        val restartedIds = mutableListOf<String>()
        val removedIds = mutableListOf<String>()

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = remember { com.squartor.reader.ui.glass.VitroPopoverHostState() }
            Box(modifier = Modifier.size(412.dp, 900.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                    LocalVitroPopoverHost provides popoverHost,
                ) {
                    ShelfScreen(
                        books = books,
                        shelves = emptyList(),
                        palette = palette,
                        onOpenBook = {},
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onReorderSeriesBooks = {},
                        onRemoveFromSeries = { removedIds.add(it) },
                        onRestartReading = { restartedIds.add(it) },
                        onUpdateBookMeta = { _, _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                    )
                }
                com.squartor.reader.ui.glass.VitroPopoverOverlayHost(hostState = popoverHost, fallbackBackdrop = backdrop)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("星尘物语").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        // Per-tile `⋯` ("分卷操作") orbs stay removed; header actions live cleanly inside the `···` popover.
        composeRule.onAllNodesWithContentDescription("分卷操作").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("系列更多操作").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("批量选择分卷").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("全选").assertIsDisplayed()
        composeRule.onNodeWithText("完成").assertIsDisplayed()
        composeRule.onNodeWithText("从头阅读").assertIsDisplayed()
        composeRule.onNodeWithText("移出").assertIsDisplayed()

        // Select one volume: single-selection `编辑信息` appears; select second volume and batch-restart.
        composeRule.onAllNodesWithText("星尘物语 第一卷").onLast().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已选 1 卷").assertIsDisplayed()
        composeRule.onNodeWithText("编辑信息").assertIsDisplayed()

        composeRule.onAllNodesWithText("星尘物语 第二卷").onLast().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已选 2 卷").assertIsDisplayed()
        composeRule.onAllNodesWithText("编辑信息").assertCountEquals(0)
        composeRule.onNodeWithText("移出 (2)").assertIsDisplayed()
        composeRule.onNodeWithText("从头阅读").performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        assertEquals(listOf("sv1", "sv2"), restartedIds)

        // Clicking the borderless `···` button on the status row opens the 3-item single-volume menu (no batch-select entry).
        composeRule.onAllNodesWithContentDescription("分卷更多操作").onLast().performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("编辑信息").assertIsDisplayed()
        composeRule.onNodeWithText("从头阅读").assertIsDisplayed()
        composeRule.onAllNodesWithText("批量选择").assertCountEquals(0)
        composeRule.onNodeWithText("移出系列").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        assertEquals(listOf("sv3"), removedIds)

        // Long-pressing a volume enters batch multi-select directly (matching main Shelf grid).
        composeRule.onAllNodesWithText("星尘物语 第一卷").onLast().performTouchInput { longClick() }
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已选 1 卷").assertIsDisplayed()
        composeRule.onNodeWithText("完成").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()

        // Tapping the top dark scrim outside the centered Series card dismisses the modal cleanly.
        composeRule.onRoot().performTouchInput {
            click(Offset(x = width * 0.5f, y = 24f))
        }
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("系列更多操作").assertCountEquals(0)
    }

    @Test
    fun shelfScreen_mergeSeriesBatchButtonOpensDialogImmediatelyWithSharedChromeHost() {
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var batchActions: com.squartor.reader.ui.screens.ShelfBatchActions? = null
        val sharedHost = com.squartor.reader.SharedTopChromeHost()
        var mergedIds: Set<String> = emptySet()
        var mergedName = ""

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val rootModalHost = com.squartor.reader.ui.glass.rememberRootModalHostState()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
                com.squartor.reader.LocalSharedTopChromeHost provides sharedHost,
                com.squartor.reader.ui.glass.LocalRootModalHost provides rootModalHost,
            ) {
                Box(modifier = Modifier.size(412.dp, 880.dp)) {
                    ShelfScreen(
                        books = sampleBooks(),
                        shelves = listOf("轻小说"),
                        palette = palette,
                        onOpenBook = {},
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { ids, name ->
                            mergedIds = ids
                            mergedName = name
                        },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                        onRegisterBatchActions = { batchActions = it },
                    )
                    if (sharedHost.tab1HasActiveDialog) {
                        sharedHost.tab1DialogsContent?.invoke()
                    }
                    com.squartor.reader.ui.glass.RootModalOverlayHost(hostState = rootModalHost)
                }
            }
        }
        composeRule.waitForIdle()

        // Enter batch selection and select all books
        composeRule.runOnIdle { batchActions?.onSelectAll?.invoke() }
        composeRule.waitForIdle()
        assertFalse(sharedHost.tab1HasActiveDialog)

        // Tap Merge Series directly — MUST immediately publish tab1HasActiveDialog = true & display dialog
        // without requiring an unrelated state change (like tapping Delete) to force recomposition!
        composeRule.runOnIdle { batchActions?.onMergeSeries?.invoke() }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        assertTrue("onMergeSeries must immediately flip tab1HasActiveDialog", sharedHost.tab1HasActiveDialog)
        composeRule.onNodeWithText("合并系列").assertIsDisplayed()

        // Confirm merge dispatches onGroupSeries with both selected book IDs
        composeRule.onNodeWithText("合并").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        assertEquals(setOf("b1", "b2"), mergedIds)
        assertTrue(mergedName.isNotBlank())
        assertFalse(sharedHost.tab1HasActiveDialog)
    }

    @Test
    fun dockSlideFreezeGuard_neverFreezesSlideInOrSinglePassGlass() {
        // Waking up / sliding back in after book or series exit must NEVER freeze an off-screen snapshot
        assertFalse(
            com.squartor.reader.ui.glass.shouldFreezeDockDuringSlide(
                isRobolectric = false,
                effectiveHidden = false,
                clampedSlide = 0.92f,
                usesFastSinglePassGlass = false,
            ),
        )
        // Single-pass AGSL / native frosted Dock stays live across both slide-in and slide-out
        assertFalse(
            com.squartor.reader.ui.glass.shouldFreezeDockDuringSlide(
                isRobolectric = false,
                effectiveHidden = true,
                clampedSlide = 0.45f,
                usesFastSinglePassGlass = true,
            ),
        )
        // Legacy multi-pass Vitro slide-out still freezes mid-flight
        assertTrue(
            com.squartor.reader.ui.glass.shouldFreezeDockDuringSlide(
                isRobolectric = false,
                effectiveHidden = true,
                clampedSlide = 0.45f,
                usesFastSinglePassGlass = false,
            ),
        )
    }

    @Test
    fun dockBackdropSampleOrigin_clampsOffscreenBottomSlideInsideViewport() {
        val clamped = com.squartor.reader.ui.glass.computeClampedBackdropSampleOrigin(
            rawSampleX = 48f,
            rawSampleY = 2520f, // +120px past bottom of 2400px backdrop during slide-in
            boxW = 960,
            boxH = 190,
            backdropW = 1080f,
            backdropH = 2400f,
        )
        assertEquals(48f, clamped.x, 0.01f)
        assertEquals(2210f, clamped.y, 0.01f)

        val clampedNeg = com.squartor.reader.ui.glass.computeClampedBackdropSampleOrigin(
            rawSampleX = -24f,
            rawSampleY = -12f,
            boxW = 960,
            boxH = 190,
            backdropW = 1080f,
            backdropH = 2400f,
        )
        assertEquals(0f, clampedNeg.x, 0.01f)
        assertEquals(0f, clampedNeg.y, 0.01f)
    }

    @Test
    fun folderImportCoverVisualState_separatesLoadingSkeletonFromCoverlessFallback() {
        assertEquals(
            com.squartor.reader.ui.screens.FolderCoverVisualState.Loading,
            com.squartor.reader.ui.screens.resolveFolderCoverVisualState(
                isEpub = true,
                hasBitmap = false,
                hasAttemptedDecode = false,
            ),
        )
        assertEquals(
            com.squartor.reader.ui.screens.FolderCoverVisualState.Ready,
            com.squartor.reader.ui.screens.resolveFolderCoverVisualState(
                isEpub = true,
                hasBitmap = true,
                hasAttemptedDecode = true,
            ),
        )
        assertEquals(
            com.squartor.reader.ui.screens.FolderCoverVisualState.NoCover,
            com.squartor.reader.ui.screens.resolveFolderCoverVisualState(
                isEpub = true,
                hasBitmap = false,
                hasAttemptedDecode = true,
            ),
        )
        assertEquals(
            com.squartor.reader.ui.screens.FolderCoverVisualState.NoCover,
            com.squartor.reader.ui.screens.resolveFolderCoverVisualState(
                isEpub = false,
                hasBitmap = false,
                hasAttemptedDecode = false,
            ),
        )
    }

    @Test
    fun shelfAdaptiveHeader_resolvesAllBoundaryStatesAndStickyPillGeometry() {
        val base = sampleBooks().first()
        // 1. Empty shelf (0 books) -> Empty
        assertEquals(
            com.squartor.reader.ui.screens.ShelfHeaderVisualMode.Empty,
            com.squartor.reader.ui.screens.resolveShelfHeaderVisualMode(emptyList()),
        )
        // 2. 1–3 books -> FewBooksShowcase (never repeats single cover in tiled waterfall)
        val oneCovered = listOf(base.copy(id = "c1", coverPath = "/tmp/c1.jpg"))
        assertEquals(
            com.squartor.reader.ui.screens.ShelfHeaderVisualMode.FewBooksShowcase,
            com.squartor.reader.ui.screens.resolveShelfHeaderVisualMode(oneCovered),
        )
        val threeCovered = (1..3).map { base.copy(id = "c$it", coverPath = "/tmp/c$it.jpg") }
        assertEquals(
            com.squartor.reader.ui.screens.ShelfHeaderVisualMode.FewBooksShowcase,
            com.squartor.reader.ui.screens.resolveShelfHeaderVisualMode(threeCovered),
        )
        // 3. >= 4 local TXT / coverless books -> TypographicWaterfall
        val sixTxt = (1..6).map { base.copy(id = "t$it", format = BookFormat.txt, coverPath = null) }
        assertEquals(
            com.squartor.reader.ui.screens.ShelfHeaderVisualMode.TypographicWaterfall,
            com.squartor.reader.ui.screens.resolveShelfHeaderVisualMode(sixTxt),
        )
        // 4. >= 4 covered books -> CoverWaterfall
        val sixCovered = (1..6).map { base.copy(id = "m$it", coverPath = "/tmp/m$it.jpg") }
        assertEquals(
            com.squartor.reader.ui.screens.ShelfHeaderVisualMode.CoverWaterfall,
            com.squartor.reader.ui.screens.resolveShelfHeaderVisualMode(sixCovered),
        )

        // 4b. Plan A auto-collapse gate: show tall waterfall ONLY when usable illustrated covers >= 4
        assertFalse(com.squartor.reader.ui.screens.shouldShowShelfWaterfallHeader(emptyList()))
        assertFalse(com.squartor.reader.ui.screens.shouldShowShelfWaterfallHeader(oneCovered))
        assertFalse(com.squartor.reader.ui.screens.shouldShowShelfWaterfallHeader(threeCovered))
        assertFalse(com.squartor.reader.ui.screens.shouldShowShelfWaterfallHeader(sixTxt))
        val mixedThreeCoveredPlusTenTxt = threeCovered + sixTxt
        assertFalse(com.squartor.reader.ui.screens.shouldShowShelfWaterfallHeader(mixedThreeCoveredPlusTenTxt))
        assertTrue(com.squartor.reader.ui.screens.shouldShowShelfWaterfallHeader(sixCovered))
        val sixR18Covered = (1..6).map {
            base.copy(id = "r18_$it", title = "[R18] 禁书_$it", coverPath = "/tmp/r18_$it.jpg")
        }
        assertTrue(com.squartor.reader.ui.screens.shouldShowShelfWaterfallHeader(sixR18Covered, hideR18 = false))
        assertFalse(com.squartor.reader.ui.screens.shouldShowShelfWaterfallHeader(sixR18Covered, hideR18 = true))

        // 5. Straddling filter pill gentle in-place fade geometry on upward scroll (never slides off top bar)
        val expanded = com.squartor.reader.ui.screens.computeShelfFilterPillGeometry(
            scrollYPx = 0f,
            fullWidthPx = 1140f,
            expandedTopPx = 900f,
            stickyTopPx = 280f,
            expandedHeightPx = 138f,
            searchShiftPx = 0f,
            fadeSpanPx = 204f,
            collapsibleHeaderEnabled = true,
        )
        assertEquals(0f, expanded.leftXPx, 0.01f)
        assertEquals(900f, expanded.topYPx, 0.01f)
        assertEquals(1140f, expanded.widthPx, 0.01f)
        assertEquals(138f, expanded.heightPx, 0.01f)
        assertEquals(1f, expanded.scrollAlpha, 0.001f)
        assertTrue(expanded.isVisibleOnScreen)

        val midFade = com.squartor.reader.ui.screens.computeShelfFilterPillGeometry(
            scrollYPx = 102f,
            fullWidthPx = 1140f,
            expandedTopPx = 900f,
            stickyTopPx = 280f,
            expandedHeightPx = 138f,
            searchShiftPx = 0f,
            fadeSpanPx = 204f,
            collapsibleHeaderEnabled = true,
        )
        assertEquals(0.5f, midFade.scrollAlpha, 0.01f)
        assertTrue("Pill should gently drift in place rather than crashing into top bar", midFade.topYPx > 850f)
        assertTrue(midFade.isVisibleOnScreen)

        val fadedOut = com.squartor.reader.ui.screens.computeShelfFilterPillGeometry(
            scrollYPx = 240f,
            fullWidthPx = 1140f,
            expandedTopPx = 900f,
            stickyTopPx = 280f,
            expandedHeightPx = 138f,
            searchShiftPx = 0f,
            fadeSpanPx = 204f,
            collapsibleHeaderEnabled = true,
        )
        assertEquals(0f, fadedOut.scrollAlpha, 0.001f)
        assertTrue("Faded pill stays near straddle position instead of translating off top edge", fadedOut.topYPx > 840f)
        assertFalse(fadedOut.isVisibleOnScreen)

        // 5b. Per-shelf dynamic accent seed book prioritizes the most recently read active ("在读", !isFinished) covered book
        val shelfBooksForSeed = listOf(
            base.copy(id = "old_read", coverPath = "/tmp/old.jpg", lastReadAtMillis = 1_700_000_100_000L, progress = 0.2, finishedAtMillis = null),
            base.copy(id = "latest_read", coverPath = "/tmp/latest.jpg", lastReadAtMillis = 1_700_000_900_000L, progress = 0.5, finishedAtMillis = null),
            base.copy(id = "newer_finished", coverPath = "/tmp/finished.jpg", lastReadAtMillis = 1_850_000_000_000L, progress = 1.0, finishedAtMillis = 1_850_000_000_000L),
            base.copy(id = "newest_unread", coverPath = "/tmp/unread.jpg", lastReadAtMillis = null, progress = 0.0, importedAtMillis = 1_800_000_000_000L, finishedAtMillis = null),
            base.copy(id = "read_no_cover", coverPath = null, lastReadAtMillis = 1_900_000_000_000L, progress = 0.9, finishedAtMillis = null),
        )
        assertEquals("latest_read", com.squartor.reader.ui.screens.pickShelfHeaderAccentSeedBook(shelfBooksForSeed)?.id)
        val unreadOnlyShelf = listOf(
            base.copy(id = "u1", coverPath = "/tmp/u1.jpg", lastReadAtMillis = null, progress = 0.0, importedAtMillis = 1_700_000_100_000L),
            base.copy(id = "u2", coverPath = "/tmp/u2.jpg", lastReadAtMillis = null, progress = 0.0, importedAtMillis = 1_700_000_500_000L),
        )
        assertEquals("u2", com.squartor.reader.ui.screens.pickShelfHeaderAccentSeedBook(unreadOnlyShelf)?.id)
        assertEquals(null, com.squartor.reader.ui.screens.pickShelfHeaderAccentSeedBook(sixTxt))

        // 5c. Active shelf waterfall accent seed follows the #1 covered book in sortedBlocks (respecting sort mode)
        val sortedByProgressBlocks = listOf(
            com.squartor.reader.model.ShelfBookBlock(
                key = "blk_first",
                title = "排序第一本",
                author = "作者A",
                books = listOf(base.copy(id = "sort_first", coverPath = "/tmp/first.jpg", progress = 0.98)),
            ),
            com.squartor.reader.model.ShelfBookBlock(
                key = "blk_second",
                title = "排序第二本",
                author = "作者B",
                books = listOf(base.copy(id = "sort_second", coverPath = "/tmp/second.jpg", progress = 0.40)),
            ),
        )
        assertEquals(
            "sort_first",
            com.squartor.reader.ui.screens.pickShelfWaterfallSeedBookFromSortedBlocks(
                sortedBlocks = sortedByProgressBlocks,
                fallbackShelfBooks = shelfBooksForSeed,
            )?.id,
        )
        assertEquals(
            "latest_read",
            com.squartor.reader.ui.screens.pickShelfWaterfallSeedBookFromSortedBlocks(
                sortedBlocks = emptyList(),
                fallbackShelfBooks = shelfBooksForSeed,
            )?.id,
        )

        // 5d. Diagonal color-uncover wipe sweeps cleanly from top-left (100% old) to bottom-right (100% new) parallel to -20° covers
        val (top0, bot0) = com.squartor.reader.ui.screens.computeShelfDiagonalWipeTopAndBottomX(0f, 1080f, 900f)
        assertEquals(0f, top0, 0.01f)
        assertTrue("Bottom seam starts left of x=0 so entire header shows old color at p=0", bot0 < 0f)
        val (topMid, botMid) = com.squartor.reader.ui.screens.computeShelfDiagonalWipeTopAndBottomX(0.5f, 1080f, 900f)
        assertTrue("Diagonal seam slants parallel to -20° columns (topX > bottomX)", topMid > botMid + 200f)
        val (top1, bot1) = com.squartor.reader.ui.screens.computeShelfDiagonalWipeTopAndBottomX(1f, 1080f, 900f)
        assertTrue("Top seam finishes past right edge at p=1", top1 > 1080f)
        assertEquals(1080f, bot1, 0.5f)

        // 6. Grid3 continuous-scroll Row 3 cover optical top aligns pixel-flush (+0dp) with bottom Dock top
        val gridLayout = com.squartor.reader.ui.screens.computeShelfGridRow3DockLayout(
            containerWidthDp = 412.dp,
            dockTopDp = 824.dp,
            minFirstRowTopDp = 380.dp,
        )
        val row3OpticalTop = gridLayout.firstRowTopDp + (gridLayout.rowCellHeightDp + gridLayout.rowGapDp) * 2f + 5.dp
        assertEquals(824f, row3OpticalTop.value, 0.1f)
    }

    @Test
    fun shelfScreen_disablesLegacyBottomMiniDockAndUnifiesListMetadataAcrossAllStates() {
        val base = sampleBooks().first()
        val books = listOf(
            base.copy(
                id = "u_epub",
                title = "未读轻小说",
                author = "入间人间",
                format = BookFormat.epub,
                coverPath = null,
                progress = 0.0,
                lastReadAtMillis = null,
                seriesOverride = "__ungrouped__",
            ),
            base.copy(
                id = "r_txt",
                title = "在读本地文档",
                author = "本地 TXT",
                format = BookFormat.txt,
                coverPath = null,
                progress = 0.62,
                lastReadAtMillis = 1_700_000_500_000L,
                seriesOverride = "__ungrouped__",
            ),
            base.copy(
                id = "txt_3",
                title = "短篇文库集",
                author = "chameleon麋鹿",
                format = BookFormat.txt,
                coverPath = null,
                progress = 0.0,
                lastReadAtMillis = null,
                seriesOverride = "__ungrouped__",
            ),
            base.copy(
                id = "txt_4",
                title = "第四本无封面书",
                author = "未知作者",
                format = BookFormat.txt,
                coverPath = null,
                progress = 0.0,
                lastReadAtMillis = null,
                seriesOverride = "__ungrouped__",
            ),
        )
        val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
        val sharedHost = com.squartor.reader.SharedTopChromeHost()

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            Box(modifier = Modifier.size(412.dp, 900.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(shelfViewMode = "ListView"),
                    LocalVitroBackdrop provides backdrop,
                    LocalVitroPopoverHost provides popoverHost,
                    com.squartor.reader.LocalSharedTopChromeHost provides sharedHost,
                ) {
                    ShelfScreen(
                        books = books,
                        shelves = listOf("单书架", "空书架"),
                        palette = palette,
                        onOpenBook = {},
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                    )
                }
                VitroPopoverOverlayHost(hostState = popoverHost, fallbackBackdrop = backdrop)
            }
        }
        composeRule.waitForIdle()

        // 1. When waterfall header is collapsed (few/coverless books), the canonical root bottom Liquid Glass
        //    Mini-Dock (UnifiedFloatingBottomMiniDock) takes over above MainListBottomScrollEdgeFadeHost!
        assertTrue("Collapsed-header shelf must enable root tab1MiniDockVisible", sharedHost.tab1MiniDockVisible)
        assertFalse("Legacy tab1ShelfSecondaryBarVisible must remain false", sharedHost.tab1ShelfSecondaryBarVisible)
        assertEquals("Initial tab1MiniDockCountText must show reading count", "1 本", sharedHost.tab1MiniDockCountText)
        assertEquals("Initial tab1MiniDockSelectedIndex must be 在读 (0)", 0, sharedHost.tab1MiniDockSelectedIndex)
        assertTrue("tab1MiniDockOnSelectIndex callback must be wired", sharedHost.tab1MiniDockOnSelectIndex != null)
        // All 4 books are coverless TXT -> Plan A collapses waterfall header so tab1WaterfallTopActive is false
        assertFalse("Coverless shelf must collapse waterfall header under Plan A", sharedHost.tab1WaterfallTopActive)

        // 2. Switch to 全部 via the root bottom Mini-Dock callback and verify count updates + unified metadata
        composeRule.runOnIdle {
            sharedHost.tab1MiniDockOnSelectIndex?.invoke(2)
        }
        composeRule.mainClock.advanceTimeBy(320L)
        composeRule.waitForIdle()
        assertEquals("Switching to 全部 must update tab1MiniDockSelectedIndex to 2", 2, sharedHost.tab1MiniDockSelectedIndex)
        assertEquals("Switching to 全部 must update tab1MiniDockCountText to 4 本", "4 本", sharedHost.tab1MiniDockCountText)

        composeRule.onNodeWithText("入间人间 · EPUB").assertIsDisplayed()
        composeRule.onNodeWithText("chameleon麋鹿 · TXT").assertIsDisplayed()
        composeRule.onAllNodesWithText("未开始").onFirst().assertIsDisplayed()
        // Coverless typographic cover renders the `EPUB` format eyebrow (exactly 1 unmerged node);
        // there must be no second standalone bottom-right format pill (`EPUB` alone).
        composeRule.onAllNodesWithText("EPUB", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun livingInkPet_gazeTrackingPhysics_followScreenFingerAndWakeFromSleepy() {
        // 1. Gaze target maps screen pointer direction smoothly into the unit circle
        val (rightX, rightY) = com.squartor.reader.ui.screens.computeInkPetGazeTarget(
            touchRootX = 900f,
            touchRootY = 500f,
            eyeCenterRootX = 500f,
            eyeCenterRootY = 500f,
            softRadiusPx = 200f,
        )
        assertTrue("Touch right of pet should yield positive gazeX", rightX > 0.6f && rightX < 0.75f)
        assertTrue("Horizontal touch should keep gazeY near 0", kotlin.math.abs(rightY) < 0.01f)

        val (diagX, diagY) = com.squartor.reader.ui.screens.computeInkPetGazeTarget(
            touchRootX = 0f,
            touchRootY = 1800f,
            eyeCenterRootX = 800f,
            eyeCenterRootY = 600f,
            softRadiusPx = 200f,
        )
        val diagMag = kotlin.math.hypot(diagX, diagY)
        assertTrue("Diagonal gaze must stay bounded inside unit circle: $diagMag", diagMag <= 1.0001f)
        assertTrue("Touch bottom-left should point gaze left and down", diagX < -0.4f && diagY > 0.6f)

        // 2. Rig physics smoothly follow finger touch, wake from Sleepy, and burst ballistic ink drops on poke
        val rig = com.squartor.reader.ui.screens.InkPetRigState()
        val gaze = com.squartor.reader.ui.screens.ScreenPointerGazeState()
        rig.mood = com.squartor.reader.ui.screens.InkPetMood.Sleepy
        gaze.recordTouch(x = 120f, y = 1400f, pressed = true)

        repeat(30) {
            rig.step(
                dtSec = 1f / 60f,
                gazeState = gaze,
                eyeCenterRootX = 820f,
                eyeCenterRootY = 600f,
                softRadiusPx = 200f,
                activeTabFraction = 0f,
                scrollYPx = it * 12f,
                densityPxPerDp = 3f,
            )
        }
        assertEquals("Screen touch must immediately wake sleepy ink pet", com.squartor.reader.ui.screens.InkPetMood.Idle, rig.mood)
        assertTrue("Pupils must converge left toward finger: ${rig.gazeXSpring.value}", rig.gazeXSpring.value < -0.45f)
        assertTrue("Pupils must converge down toward finger: ${rig.gazeYSpring.value}", rig.gazeYSpring.value > 0.50f)

        // 4-tier tap progression:
        //   1st awake poke -> Curious (?), 2nd-3rd rapid -> Smug, 4th+ rapid -> Angry (💢),
        //   poking while Sleepy -> startled Splatter burst!
        rig.triggerPoke()
        assertEquals(com.squartor.reader.ui.screens.InkPetMood.Curious, rig.mood)
        rig.triggerPoke()
        assertEquals(com.squartor.reader.ui.screens.InkPetMood.Smug, rig.mood)
        rig.triggerPoke()
        assertEquals(com.squartor.reader.ui.screens.InkPetMood.Smug, rig.mood)
        rig.triggerPoke()
        assertEquals(com.squartor.reader.ui.screens.InkPetMood.Angry, rig.mood)
        repeat(85) { // ~1.42s cooldown -> back to Idle (short cute pout, not lingering!)
            rig.step(
                dtSec = 1f / 60f,
                gazeState = null,
                eyeCenterRootX = 820f,
                eyeCenterRootY = 600f,
                softRadiusPx = 200f,
                activeTabFraction = 0f,
                scrollYPx = 0f,
                densityPxPerDp = 3f,
            )
        }
        assertEquals(com.squartor.reader.ui.screens.InkPetMood.Idle, rig.mood)

        // Poking while Sleepy (even after onDirectPressDown fires slightly earlier) -> startled Splatter burst
        val sleepyRig = com.squartor.reader.ui.screens.InkPetRigState()
        sleepyRig.mood = com.squartor.reader.ui.screens.InkPetMood.Sleepy
        sleepyRig.onDirectPressDown()
        sleepyRig.triggerPoke()
        assertEquals(com.squartor.reader.ui.screens.InkPetMood.Splatter, sleepyRig.mood)
        assertTrue(
            "Startled wake poke must spawn ballistic flying ink droplets",
            sleepyRig.splatterDrops.count { it.active } >= 8,
        )

        // 3. iOS 26 thick-glass popover diffusion stays strictly 0 at resting handoff and ramps smoothly when open
        assertEquals(
            0f,
            com.squartor.reader.ui.glass.computePopoverThickGlassExtraBlurDp(blurLevel = 0.5f, expandT = 0f),
            0.0001f,
        )
        val midBlur = com.squartor.reader.ui.glass.computePopoverThickGlassExtraBlurDp(blurLevel = 0.5f, expandT = 0.5f)
        val fullBlur = com.squartor.reader.ui.glass.computePopoverThickGlassExtraBlurDp(blurLevel = 0.5f, expandT = 1.0f)
        assertTrue("Thick-glass extra blur must ramp monotonically: $midBlur -> $fullBlur", midBlur in 5f..15f && fullBlur >= 16f)

        // 4. Vertical inertial slime fling: straight down past capsule -> taut dangling strands -> snap-back splat -> smug!
        val topMetrics = com.squartor.reader.ui.screens.computeInkPetFlingMetrics(0f)
        val danglingMetrics = com.squartor.reader.ui.screens.computeInkPetFlingMetrics(66.2f)
        val flungAboveMetrics = com.squartor.reader.ui.screens.computeInkPetFlingMetrics(-22f)
        assertFalse(topMetrics.inverted)
        assertEquals(0f, topMetrics.strandLenDp, 0.01f)
        assertTrue(danglingMetrics.inverted)
        assertEquals(25.0f, danglingMetrics.danglingBelowDp, 0.05f)
        assertFalse(flungAboveMetrics.inverted)
        assertEquals(22.0f, flungAboveMetrics.flungAboveDp, 0.05f)

        val hangRig = com.squartor.reader.ui.screens.InkPetRigState()
        hangRig.setHangTarget(true, snap = false)
        var sawSmugAfterLanding = false
        var minEyePop = 1f
        var maxLiquid = 0f
        var dockY = 300f
        repeat(60) {
            dockY = (dockY - 14f).coerceAtLeast(110f)
            hangRig.step(
                dtSec = 1f / 60f,
                gazeState = null,
                eyeCenterRootX = 500f,
                eyeCenterRootY = 500f,
                softRadiusPx = 200f,
                activeTabFraction = 0f,
                scrollYPx = 0f,
                densityPxPerDp = 3f,
                dockTopDp = dockY,
            )
            minEyePop = minOf(minEyePop, hangRig.eyePopSpring.value)
            maxLiquid = maxOf(maxLiquid, hangRig.liquidBlend)
            if (!hangRig.flingLandingArmed && hangRig.mood == com.squartor.reader.ui.screens.InkPetMood.Smug) {
                sawSmugAfterLanding = true
            }
        }
        assertTrue("Flung slime must melt into faceless liquid paint (eyes gone): minEyePop=$minEyePop", minEyePop < 0.12f && maxLiquid > 0.9f)
        assertTrue("Eyes must pop back out after landing: ${hangRig.eyePopSpring.value}", hangRig.eyePopSpring.value > 0.85f)
        assertTrue("Solid dome must re-form after landing: ${hangRig.liquidBlend}", hangRig.liquidBlend < 0.05f)
        assertTrue("Vertical fling must visibly overshoot & dangle below capsule: ${hangRig.peakFlingStrandDp}", hangRig.peakFlingStrandDp >= 16f)
        assertTrue("Horizontal sway must stay local (zero wide side orbiting): ${hangRig.slimeSwayXDp}", kotlin.math.abs(hangRig.slimeSwayXDp) <= 4f)
        assertTrue("Slime must snap back onto capsule bottom rim: ${hangRig.slimeDropYSpring.value}", hangRig.slimeDropYSpring.value in 39f..44f)
        assertTrue("Slime must flip upside-down on bottom rim: ${hangRig.invertBlend}", hangRig.invertBlend > 0.9f)
        assertTrue("Slime must show cheeky 'survived!' Smug expression after snapping onto rim", sawSmugAfterLanding)

        // 5. Upright vertical relocation fling (mid straddle <-> bottom floating Mini-Dock above Main Dock)
        for (movingDown in listOf(true, false)) {
            val relocRig = com.squartor.reader.ui.screens.InkPetRigState()
            relocRig.triggerDockRelocationFling(movingDown = movingDown)
            var sawSmugLanding = false
            var relocDockY = if (movingDown) 320f else 720f
            repeat(70) {
                relocDockY = if (movingDown) {
                    (relocDockY + 18f).coerceAtMost(720f)
                } else {
                    (relocDockY - 18f).coerceAtLeast(320f)
                }
                relocRig.step(
                    dtSec = 1f / 60f,
                    gazeState = null,
                    eyeCenterRootX = 500f,
                    eyeCenterRootY = 1600f,
                    softRadiusPx = 200f,
                    activeTabFraction = 0f,
                    scrollYPx = 0f,
                    densityPxPerDp = 3f,
                    dockTopDp = relocDockY,
                )
                if (!relocRig.flingLandingArmed && relocRig.mood == com.squartor.reader.ui.screens.InkPetMood.Smug) {
                    sawSmugLanding = true
                }
            }
            assertFalse("Bottom-docked pet must never invert/hang into Main Dock", relocRig.hangTarget || relocRig.restInverted)
            assertTrue("Relocation fling (movingDown=$movingDown) must stretch upward strands: ${relocRig.peakFlingStrandDp}", relocRig.peakFlingStrandDp >= 12f)
            assertTrue("Relocation fling (movingDown=$movingDown) must settle upright on top rim: ${relocRig.slimeDropYSpring.value}", relocRig.slimeDropYSpring.value in -2f..0.1f)
            assertTrue("Relocation fling (movingDown=$movingDown) must stay upright: ${relocRig.invertBlend}", relocRig.invertBlend < 0.05f)
            if (movingDown) {
                assertTrue("Relocation fling (movingDown=true) must land with Smug expression", sawSmugLanding)
            } else {
                assertEquals(
                    "Relocation fling (movingDown=false) must settle into Idle for seamless straddle handoff",
                    com.squartor.reader.ui.screens.InkPetMood.Idle,
                    relocRig.mood,
                )
            }
        }

        // 6. Upward gaze + lowered Smug eyelids must keep >= 75% of the pupil cleanly visible
        val ry = 8.7f
        val pupilR = 4.25f
        val smugUpPy = com.squartor.reader.ui.screens.computeInkPetClampedPupilCenterY(
            cy = 50f,
            ry = ry,
            gazeY = -1f,
            pupilRadius = pupilR,
            smug = 1f,
        )
        val smugLidY = (50f - ry) + (2f * ry) * 0.45f
        val visiblePupilHeight = (smugUpPy + pupilR) - maxOf(smugLidY, smugUpPy - pupilR)
        assertTrue(
            "Upward gaze under Smug lids must keep >=75% pupil visible: ratio=${visiblePupilHeight / (2f * pupilR)}",
            visiblePupilHeight >= 2f * pupilR * 0.75f,
        )

        val idleUpPy = com.squartor.reader.ui.screens.computeInkPetClampedPupilCenterY(
            cy = 50f,
            ry = ry,
            gazeY = -1f,
            pupilRadius = pupilR,
        )
        assertTrue(
            "Idle upward gaze must keep full pupil inside sclera top rim",
            idleUpPy - pupilR > (50f - ry),
        )

        // 7. Untouched pet must organically look around in multiple directions (including straight ahead)
        val idleRig = com.squartor.reader.ui.screens.InkPetRigState()
        var sawCenter = false
        var sawNonCenter = false
        var minIdleX = 0f
        var maxIdleX = 0f
        repeat(600) { // 10 seconds of idle curiosity
            idleRig.step(
                dtSec = 1f / 60f,
                gazeState = null,
                eyeCenterRootX = 820f,
                eyeCenterRootY = 1800f,
                softRadiusPx = 200f,
                activeTabFraction = 0f,
                scrollYPx = 0f,
                densityPxPerDp = 3f,
            )
            val gx = idleRig.gazeXSpring.value
            val gy = idleRig.gazeYSpring.value
            if (kotlin.math.abs(gx) <= 0.12f && kotlin.math.abs(gy) <= 0.12f) sawCenter = true
            if (kotlin.math.hypot(gx, gy) >= 0.35f) sawNonCenter = true
            minIdleX = minOf(minIdleX, gx)
            maxIdleX = maxOf(maxIdleX, gx)
        }
        assertTrue("Untouched pet must include straight-ahead eye contact", sawCenter)
        assertTrue("Untouched pet must actively look around instead of staring straight forever", sawNonCenter)
        assertTrue("Untouched pet must explore both sides horizontally: min=$minIdleX max=$maxIdleX", maxIdleX - minIdleX >= 0.50f)

        // 8. Simple count transition parser + online/local coverless format eyebrow parity
        val parsed = com.squartor.reader.ui.glass.parseOdometerCountParts("22 本")
        assertTrue("Expected numeric count to parse", parsed != null)
        assertEquals(22, parsed!!.number)
        assertEquals("22", parsed.digits)
        assertEquals(" 本", parsed.suffix)
        assertEquals(
            "LIGHT NOVEL",
            com.squartor.reader.ui.screens.resolveOnlineTypographicFormatEyebrow(
                isLightNovel = true,
                sourceName = "linovelib",
            ),
        )
        assertEquals(
            "ONLINE · COPYMANGA",
            com.squartor.reader.ui.screens.resolveOnlineTypographicFormatEyebrow(
                isLightNovel = false,
                sourceName = "CopyManga",
            ),
        )

        // 9. Apple optical tracking ladder & CJK damping cap
        assertEquals(0f, com.squartor.reader.ui.glass.appleOpticalTracking(14.sp).value, 0.0001f)
        assertEquals(0f, com.squartor.reader.ui.glass.appleOpticalTracking(16.sp).value, 0.0001f)
        assertEquals(-0.24f, com.squartor.reader.ui.glass.appleOpticalTracking(24.sp).value, 0.01f)
        assertEquals(-1.00f, com.squartor.reader.ui.glass.appleOpticalTracking(40.sp).value, 0.01f)
        assertEquals(-2.28f, com.squartor.reader.ui.glass.appleOpticalTracking(60.sp).value, 0.01f)
        assertEquals(-2.88f, com.squartor.reader.ui.glass.appleOpticalTracking(72.sp).value, 0.01f)
        assertEquals(-3.84f, com.squartor.reader.ui.glass.appleOpticalTracking(96.sp).value, 0.01f)
        val cjk30 = com.squartor.reader.ui.glass.appleOpticalTracking(30.sp, isCjk = true).value
        val latin30 = com.squartor.reader.ui.glass.appleOpticalTracking(30.sp, isCjk = false).value
        assertTrue("CJK optical tracking must stay gentler than Latin: cjk=$cjk30 latin=$latin30", cjk30 < 0f && cjk30 > latin30)
        assertEquals(-1.584f, com.squartor.reader.ui.glass.appleOpticalTracking(72.sp, isCjk = true).value, 0.02f)

        // 10. Reader popup optics isolation (4c555d5 parity: <=2.6dp blur & <=28dp lens on Reader non-large popups)
        assertEquals(
            0f,
            com.squartor.reader.ui.glass.computePopoverThickGlassExtraBlurDp(blurLevel = 0.5f, expandT = 0.005f),
            0.0001f,
        )
        assertTrue(
            "Thick-glass extra blur must engage smoothly above 0.008f",
            com.squartor.reader.ui.glass.computePopoverThickGlassExtraBlurDp(blurLevel = 0.5f, expandT = 0.50f) > 0f,
        )
        val readerCompactDriver = com.squartor.reader.ui.glass.LiquidGlassPopupDriver(
            opening = com.squartor.reader.ui.glass.LiquidGlassPopupOpening.Grow,
            initiallyOpen = false,
            largeSheetMode = false,
            useNativeGlasmioOptics = false,
        )
        val pwAnchor = androidx.compose.ui.geometry.Rect(680f, 120f, 1020f, 252f)
        val pwTarget = androidx.compose.ui.geometry.Rect(100f, 290f, 980f, 920f)
        readerCompactDriver.requestGoal(goalOpen = true)
        var maxReaderCompactBlur = 0f
        var maxReaderCompactLensDp = 0f
        repeat(80) {
            readerCompactDriver.step(
                rawDtSec = 1f / 120f,
                goalOpen = true,
                instant = false,
                itemCount = 1,
                anchorRect = pwAnchor,
                targetRect = pwTarget,
                density = 3f,
                panelRadiusPx = 72f,
            )
            val snap = readerCompactDriver.evaluateSnapshot(
                anchorRect = pwAnchor,
                targetRect = pwTarget,
                anchorCornerPx = 66f,
                panelRadiusPx = 72f,
                density = 3f,
            )
            maxReaderCompactBlur = maxOf(maxReaderCompactBlur, snap.contentBlurDp)
            maxReaderCompactLensDp = maxOf(maxReaderCompactLensDp, snap.morphLensHeightPx / 3f)
        }
        assertTrue("Reader non-large popup blur must stay <= 2.6dp (got $maxReaderCompactBlur)", maxReaderCompactBlur <= 2.65f)
        assertTrue("Reader non-large popup lens height must stay <= 28dp (got $maxReaderCompactLensDp)", maxReaderCompactLensDp <= 28.05f)
    }
}
