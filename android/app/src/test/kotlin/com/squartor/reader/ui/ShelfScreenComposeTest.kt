package com.squartor.reader.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.down
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.darkAppPalettes
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.screens.ImportBooksScreen
import com.squartor.reader.ui.screens.ShelfScreen
import com.squartor.reader.ui.screens.ShelfTabSwitchKey
import com.squartor.reader.ui.screens.StatsScreen
import com.squartor.reader.ui.state.ImportActivity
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
class ShelfScreenComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun importBooksScreen_exposesMultiFileFolderAndShelfActions() {
        var filesClicks = 0
        var folderClicks = 0
        var goShelfClicks = 0
        var backClicks = 0
        val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)

        composeRule.setContent {
            CompositionLocalProvider(LocalReadingStyle provides ReadingStyle()) {
                Box(modifier = Modifier.size(412.dp, 880.dp)) {
                    ImportBooksScreen(
                        palette = palette,
                        totalBooks = 27,
                        shelfCount = 2,
                        importActivity = ImportActivity(title = "已完成导入", detail = "新增 3 本", active = false),
                        onPickFiles = { filesClicks++ },
                        onPickFolder = { folderClicks++ },
                        onAddShelf = {},
                        onGoToShelf = { goShelfClicks++ },
                        onBack = { backClicks++ },
                    )
                }
            }
        }

        composeRule.onNodeWithText("添加书籍").assertIsDisplayed()
        composeRule.onNodeWithText("导入文件").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithText("扫描文件夹").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithText("前往书架浏览藏书").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()

        assertEquals(1, filesClicks)
        assertEquals(1, folderClicks)
        assertEquals(1, goShelfClicks)
        assertEquals(1, backClicks)
    }

    @Test
    fun shelfScreen_resetsSearchStateWhenTabBecomesInactive() {
        var isActive by mutableStateOf(true)
        val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                ShelfScreen(
                    books = sampleBooks(),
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
                    isActive = isActive,
                )
            }
        }

        composeRule.onNodeWithContentDescription("搜索书架").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("搜索书名、作者或系列…").assertIsDisplayed()
        composeRule.onAllNodesWithText("收起").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("收起搜索").assertIsDisplayed()

        isActive = false
        composeRule.waitForIdle()
        isActive = true
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("搜索书名、作者或系列…").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("搜索书架").assertIsDisplayed()
    }

    @Test
    fun shelfTopButtons_openDismissAndStretchWithoutSticking() {
        val palette = darkAppPalettes[AppThemeId.wine]!!
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                    LocalVitroPopoverHost provides popoverHost,
                ) {
                    ShelfScreen(
                        books = sampleBooks(),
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

        // Stretching past button edge must not falsely open popover or cancel cleanly
        composeRule.onNodeWithContentDescription("排序方式").performTouchInput {
            swipeRight(startX = centerX, endX = centerX + 120f, durationMillis = 120L)
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("按书名排序").assertCountEquals(0)

        // Tap opens sort popover
        composeRule.onNodeWithContentDescription("排序方式").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("按书名排序").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // After menu dismiss settles, both action buttons return cleanly and remain clickable
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("排序方式").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("更多操作").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("批量选择").assertDoesNotExist()
        composeRule.onNodeWithText("视图样式").assertIsDisplayed()
        composeRule.onNodeWithText("浏览方式").assertIsDisplayed()
        composeRule.onNodeWithText("视图样式").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("三列网格").assertIsDisplayed()
        composeRule.onNodeWithText("列表视图").assertIsDisplayed()
    }

    @Test
    fun shelfSeriesUngroupedSentinel_detachesBookFromAutoAndSameTitleMergedSeries() {
        val template = sampleBooks().first()
        val baseBook = template.copy(
            id = "b_main",
            title = "《娛樂春秋》經典書籍",
            author = "姬叉",
            seriesOverride = com.squartor.reader.model.SERIES_OVERRIDE_UNGROUPED,
        )
        val mergedVol1 = template.copy(
            id = "b_v1",
            title = "玩乐关系 第一卷",
            author = "葵せきな",
            seriesOverride = "《娛樂春秋》經典書籍",
        )
        val mergedVol2 = template.copy(
            id = "b_v2",
            title = "玩乐关系 2",
            author = "葵せきな",
            seriesOverride = "《娛樂春秋》經典書籍",
        )
        val blocks = com.squartor.reader.ui.screens.buildShelfBookBlocks(listOf(baseBook, mergedVol1, mergedVol2))
        assertEquals(2, blocks.size)
        val singleBlock = blocks.firstOrNull { it.key == "single::b_main" }
        assertTrue(singleBlock != null && singleBlock.books.size == 1)
        val seriesBlock = blocks.firstOrNull { it.books.size == 2 }
        assertTrue(seriesBlock != null && seriesBlock.books.map { it.id }.toSet() == setOf("b_v1", "b_v2"))

        val (statsKey, statsTitle) = com.squartor.reader.ui.screens.resolveSeriesGroupKeyAndTitle(baseBook)
        assertEquals("book:b_main", statsKey)
        assertTrue(!statsTitle.contains("__ungrouped__"))
    }

    @Test
    fun shelfMoreMenu_deleteCustomShelfTransitionsInPlaceAndDeletesOnSecondTap() {
        val palette = darkAppPalettes[AppThemeId.wine]!!
        var deletedShelf: String? = null
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                    LocalVitroPopoverHost provides popoverHost,
                ) {
                    ShelfScreen(
                        books = sampleBooks(),
                        shelves = listOf("test"),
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
                        onDeleteShelf = { deletedShelf = it },
                    )
                }
                VitroPopoverOverlayHost(hostState = popoverHost, fallbackBackdrop = backdrop)
            }
        }
        composeRule.waitForIdle()
        // Switch to custom shelf "test" via direct top-left shelf switcher menu
        composeRule.onNodeWithContentDescription("切换书架").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("test").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        // Reopen shelf switcher (delete option lives directly below 重命名书架)
        composeRule.onNodeWithContentDescription("切换书架").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("重命名书架").assertIsDisplayed()
        // First tap: arms inline confirmation without closing popover or opening modal
        composeRule.onNodeWithText("删除「test」").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("删除书架分类").assertCountEquals(0)
        composeRule.onNodeWithText("确认删除「test」").assertIsDisplayed()
        assertEquals(null, deletedShelf)
        // Second tap: executes deletion and dismisses popover
        composeRule.onNodeWithText("确认删除「test」").performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        assertEquals("test", deletedShelf)
    }

    @Test
    fun shelfScreen_seriesDrawerOpensHighDensityGridAndTogglesCompactList() {
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(appTheme = AppThemeId.blue, shelfViewMode = "ListView"),
                    LocalVitroBackdrop provides backdrop,
                    LocalVitroPopoverHost provides popoverHost,
                ) {
                    ShelfScreen(
                        books = sampleBooks(),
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

        composeRule.onAllNodesWithText("共 2 卷").assertCountEquals(0)
        composeRule.onNodeWithText("已读 2/2 卷", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("魔女之旅").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("白石定规 · 2 卷 · 平均 17%").assertIsDisplayed()
        composeRule.onAllNodesWithText("第01卷").assertCountEquals(0)
        composeRule.onAllNodesWithText("第02卷").assertCountEquals(0)
        composeRule.onAllNodesWithText("魔女之旅 01").onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText("魔女之旅 02").onFirst().assertIsDisplayed()

        composeRule.onNodeWithContentDescription("系列更多操作").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("切换为列表视图").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("系列更多操作").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("切换为网格视图").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("关闭").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("白石定规 · 2 卷 · 平均 17%").assertCountEquals(0)
    }

    @Test
    fun shelfScreen_seriesDrawerAndCoverCardsRenderAcrossNormalAndPowerSave() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = style.resolvePalette(isLight = true)
        var powerSave by mutableStateOf(false)
        var drawerOpenState by mutableStateOf(false)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalReadingStyle provides style,
                LocalPowerSaveMode provides powerSave,
            ) {
                ShelfScreen(
                    books = sampleBooks(),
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
                    onSeriesSheetOpenChanged = { drawerOpenState = it },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("2 卷").assertCountEquals(0)
        composeRule.onAllNodesWithText("共 2 卷 · 17%").assertCountEquals(0)

        // Open series drawer in Normal mode -> renders SeriesVolumeGridTile without sheetBackdrop
        composeRule.onAllNodesWithText("魔女之旅").onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertTrue(drawerOpenState)

        // Toggle drawer grid -> list mode (SeriesVolumeRow) via header `···` menu and switch to PowerSave mode
        composeRule.onNodeWithContentDescription("系列更多操作").performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("切换为列表视图").performClick()
        powerSave = true
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("关闭").performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertFalse(drawerOpenState)
    }

    @Test
    fun shelfScreen_searchBarExpandAndCollapseMoveGridInLockstepWithCategoryBar() {
        val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides ReadingStyle(),
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ShelfScreen(
                        books = sampleBooks(),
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
            }
        }
        composeRule.waitForIdle()

        val initialBookTop = composeRule.onAllNodesWithText("魔女之旅").onFirst().fetchSemanticsNode().boundsInRoot.top
        val initialTabTop = composeRule.onAllNodesWithText("全部", substring = true).onFirst().fetchSemanticsNode().boundsInRoot.top

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithContentDescription("搜索书架").performClick()
            composeRule.mainClock.advanceTimeBy(96L)
            val midBookTop = composeRule.onAllNodesWithText("魔女之旅").onFirst().fetchSemanticsNode().boundsInRoot.top
            val midTabTop = composeRule.onAllNodesWithText("全部", substring = true).onFirst().fetchSemanticsNode().boundsInRoot.top

            composeRule.mainClock.advanceTimeBy(450L)
            val expandedBookTop = composeRule.onAllNodesWithText("魔女之旅").onFirst().fetchSemanticsNode().boundsInRoot.top
            val expandedTabTop = composeRule.onAllNodesWithText("全部", substring = true).onFirst().fetchSemanticsNode().boundsInRoot.top

            assertTrue("Expected grid item to move down mid-expand ($initialBookTop -> $midBookTop -> $expandedBookTop)", midBookTop > initialBookTop + 5f && expandedBookTop > midBookTop + 5f)
            val midDeltaDiff = kotlin.math.abs((midBookTop - initialBookTop) - (midTabTop - initialTabTop))
            assertTrue("Expected mid-expand grid shift to match category bar shift within 2px, diff=$midDeltaDiff", midDeltaDiff <= 2f)
            val expandTabDelta = expandedTabTop - initialTabTop
            val expandBookDelta = expandedBookTop - initialBookTop
            assertTrue(
                "Expected grid expand shift ($expandBookDelta) to match category bar shift ($expandTabDelta)",
                kotlin.math.abs(expandBookDelta - expandTabDelta) <= 2f,
            )

            // Collapse using the × orb and confirm smooth return (not instant snap in 1 frame)
            composeRule.onNodeWithContentDescription("收起搜索").performClick()
            composeRule.mainClock.advanceTimeBy(96L)
            val midCollapseBookTop = composeRule.onAllNodesWithText("魔女之旅").onFirst().fetchSemanticsNode().boundsInRoot.top
            val midCollapseTabTop = composeRule.onAllNodesWithText("全部", substring = true).onFirst().fetchSemanticsNode().boundsInRoot.top
            assertTrue(
                "Expected grid item to glide smoothly up on collapse ($expandedBookTop -> $midCollapseBookTop -> $initialBookTop)",
                midCollapseBookTop < expandedBookTop - 5f && midCollapseBookTop > initialBookTop + 5f,
            )
            val midCollapseDiff = kotlin.math.abs((midCollapseBookTop - initialBookTop) - (midCollapseTabTop - initialTabTop))
            assertTrue("Expected mid-collapse grid shift to match category bar shift within 2px, diff=$midCollapseDiff", midCollapseDiff <= 2f)

            composeRule.mainClock.advanceTimeBy(450L)
            val finalBookTop = composeRule.onAllNodesWithText("魔女之旅").onFirst().fetchSemanticsNode().boundsInRoot.top
            assertTrue(
                "Expected grid item to return to initial Y ($initialBookTop), got $finalBookTop",
                kotlin.math.abs(finalBookTop - initialBookTop) <= 2f,
            )
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun shelfScreen_seriesModalCloseUpdatesOpenImmediately_andKeepsStackBoundsZeroAlphaAfterCollapse() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = darkAppPalettes[AppThemeId.blue]!!
        val seriesBook = sampleBooks().first { it.title.contains("魔女") }
        var sheetOpen by mutableStateOf(false)
        var sheetRendered by mutableStateOf(false)
        var boundsResolver: ((String) -> Rect?)? = null
        var alphaResolver: ((String) -> Float)? = null

        composeRule.setContent {
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides style,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ShelfScreen(
                        books = sampleBooks(),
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
                        onSeriesSheetOpenChanged = { sheetOpen = it },
                        onSeriesSheetRenderedChanged = { sheetRendered = it },
                        onRegisterBoundsResolver = { boundsResolver = it },
                        onRegisterClosingAlphaResolver = { alphaResolver = it },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("魔女之旅").onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertTrue(sheetOpen)
        assertTrue(sheetRendered)

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithContentDescription("关闭").performClick()
            composeRule.mainClock.advanceTimeBy(32L)
            assertFalse("Expected sheetOpen to flip false immediately on close", sheetOpen)
            assertTrue("Expected sheetRendered to remain true while collapsing", sheetRendered)

            composeRule.mainClock.advanceTimeBy(550L)
            assertFalse("Expected sheetRendered to flip false once collapsed", sheetRendered)
            val resolvedRect = boundsResolver?.invoke(seriesBook.id)
            val resolvedAlpha = alphaResolver?.invoke(seriesBook.id) ?: -1f
            assertTrue("Expected stack bounds fallback after collapse, got $resolvedRect", resolvedRect != null && resolvedRect.width >= 8f)
            assertEquals(0f, resolvedAlpha, 0.001f)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun shelfBookBlock_cachesProgressLastReadAndImportedMetadata() {
        val books = listOf(
            sampleBooks()[0].copy(progress = 0.4, lastReadAtMillis = null, importedAtMillis = 100L),
            sampleBooks()[1].copy(progress = 0.8, lastReadAtMillis = 900L, importedAtMillis = 250L),
        )
        val block = ShelfBookBlock(
            key = "series::test",
            title = "测试系列",
            author = "作者",
            books = books,
        )
        assertEquals(0.6, block.progress, 0.0001)
        assertEquals(900L, block.lastReadAtMillis)
        assertEquals(250L, block.importedAtMillis)

        val emptyBlock = ShelfBookBlock("empty", "空", "", emptyList())
        assertEquals(0.0, emptyBlock.progress, 0.0001)
        assertEquals(null, emptyBlock.lastReadAtMillis)
        assertEquals(0L, emptyBlock.importedAtMillis)
    }

    @Test
    fun shelfScreen_acceleratedSeriesClose_collapsesQuicklyViaDismissCallback() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = darkAppPalettes[AppThemeId.blue]!!
        var sheetOpen by mutableStateOf(false)
        var sheetRendered by mutableStateOf(false)
        var accelerateClose by mutableStateOf(false)
        var dismissSeries: (() -> Unit)? = null

        composeRule.setContent {
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides style,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ShelfScreen(
                        books = sampleBooks(),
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
                        onSeriesSheetOpenChanged = { sheetOpen = it },
                        onSeriesSheetRenderedChanged = { sheetRendered = it },
                        accelerateSeriesClose = accelerateClose,
                        onRegisterSeriesDismiss = { dismissSeries = it },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("魔女之旅").onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertTrue(sheetOpen)
        assertTrue(sheetRendered)
        assertTrue(dismissSeries != null)

        composeRule.mainClock.autoAdvance = false
        try {
            accelerateClose = true
            composeRule.runOnIdle { dismissSeries?.invoke() }
            composeRule.mainClock.advanceTimeBy(32L)
            assertFalse("Expected sheetOpen to flip false immediately on double-back dismiss", sheetOpen)
            assertTrue("Expected sheetRendered to remain true mid-collapse at 32ms", sheetRendered)

            composeRule.mainClock.advanceTimeBy(100L)
            assertTrue("Expected curved double-back collapse to stay smoothly animating past 130ms", sheetRendered)

            composeRule.mainClock.advanceTimeBy(320L)
            assertFalse("Expected accelerated double-back collapse to settle cleanly within ~450ms", sheetRendered)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun shelfScreen_multiSeriesSwitchingAndRecentReordering_worksCleanlyAcrossDoubleBack() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = darkAppPalettes[AppThemeId.blue]!!
        fun mkBook(id: String, title: String, lastRead: Long) = BookEntry(
            id = id,
            title = title,
            author = "作者",
            format = BookFormat.epub,
            bookDir = "/tmp/$id",
            sourcePath = "/tmp/$id.epub",
            importedAtMillis = 1_700_000_000_000L,
            chapters = listOf(ReaderChapter(title = "第一章", href = "ch1.xhtml", filePath = "ch1.xhtml")),
            progress = 0.2,
            lastReadAtMillis = lastRead,
        )

        var booksState by mutableStateOf(
            listOf(
                mkBook("a1", "魔女之旅 第1卷", 1_700_000_300_000L),
                mkBook("a2", "魔女之旅 第2卷", 1_700_000_250_000L),
                mkBook("b1", "无职转生 第1卷", 1_700_000_100_000L),
                mkBook("b2", "无职转生 第2卷", 1_700_000_050_000L),
            ),
        )
        var openedBookIds = mutableListOf<String>()
        var sheetOpen by mutableStateOf(false)
        var sheetRendered by mutableStateOf(false)
        var readerActive by mutableStateOf(false)
        var accelerateClose by mutableStateOf(false)
        var dismissSeries: (() -> Unit)? = null

        composeRule.setContent {
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides style,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ShelfScreen(
                        books = booksState,
                        shelves = emptyList(),
                        palette = palette,
                        onOpenBook = { book ->
                            openedBookIds.add(book.id)
                            readerActive = true
                        },
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                        onSeriesSheetOpenChanged = { sheetOpen = it },
                        onSeriesSheetRenderedChanged = { sheetRendered = it },
                        accelerateSeriesClose = accelerateClose,
                        isReaderOverlayActive = readerActive,
                        onRegisterSeriesDismiss = { dismissSeries = it },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Cycle 1: open series B ("无职转生"), tap Vol 2, simulate double-back + Recent timestamp bump
        composeRule.onAllNodesWithText("无职转生").onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertTrue(sheetOpen)
        // Toggle grid/list mode via SeriesModal header `···` popover
        composeRule.onNodeWithContentDescription("系列更多操作").performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("切换为列表视图").performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("系列更多操作").performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("切换为网格视图").performClick()
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()

        val seriesBNodes = composeRule.onAllNodes(hasText("无职转生 第2卷") and hasClickAction())
        seriesBNodes[seriesBNodes.fetchSemanticsNodes().lastIndex].performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("b2"), openedBookIds)

        accelerateClose = true
        composeRule.runOnIdle { dismissSeries?.invoke() }
        composeRule.mainClock.advanceTimeBy(280L)
        composeRule.waitForIdle()
        readerActive = false
        accelerateClose = false
        booksState = booksState.map {
            if (it.id == "b2") it.copy(lastReadAtMillis = 1_700_000_900_000L, progress = 0.5) else it
        }
        composeRule.waitForIdle()
        assertFalse(sheetOpen)
        assertFalse(sheetRendered)

        // Cycle 2: immediately open series A ("魔女之旅"), tap Vol 1 inside modal, rapid double-back settle
        composeRule.onAllNodesWithText("魔女之旅").onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertTrue(sheetOpen)
        val seriesANodes = composeRule.onAllNodes(hasText("魔女之旅 第1卷") and hasClickAction())
        seriesANodes[seriesANodes.fetchSemanticsNodes().lastIndex].performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("b2", "a1"), openedBookIds)

        accelerateClose = true
        composeRule.runOnIdle { dismissSeries?.invoke() }
        composeRule.mainClock.advanceTimeBy(280L)
        composeRule.waitForIdle()
        assertFalse(sheetOpen)
        assertFalse(sheetRendered)
    }

    @Test
    fun shelfScreen_preservesGlassAndSettlesFastCloseAcrossRecentSortReorderAndTabSwitch() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = style.resolvePalette(isLight = true)
        fun mkBook(id: String, title: String, lastRead: Long, shelfName: String? = null) = BookEntry(
            id = id,
            title = title,
            author = "作者",
            format = BookFormat.epub,
            bookDir = "/tmp/$id",
            sourcePath = "/tmp/$id.epub",
            importedAtMillis = 1_700_000_000_000L,
            chapters = listOf(ReaderChapter(title = "第一章", href = "ch1.xhtml", filePath = "ch1.xhtml")),
            progress = 0.2,
            lastReadAtMillis = lastRead,
            shelfName = shelfName,
        )

        var booksState by mutableStateOf(
            listOf(
                mkBook("a1", "魔女之旅 第1卷", 1_700_000_300_000L),
                mkBook("a2", "魔女之旅 第2卷", 1_700_000_250_000L),
                mkBook("b1", "无职转生 第1卷", 1_700_000_100_000L, shelfName = "轻小说"),
                mkBook("b2", "无职转生 第2卷", 1_700_000_050_000L, shelfName = "轻小说"),
            ),
        )
        var sheetOpen by mutableStateOf(false)
        var sheetRendered by mutableStateOf(false)
        var isVisible by mutableStateOf(true)
        var readerOverlayActive by mutableStateOf(false)
        var accelerateClose by mutableStateOf(false)
        var dismissSeries: (() -> Unit)? = null

        composeRule.setContent {
            val sharedBackdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalPowerSaveMode provides false,
                LocalReadingStyle provides style,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ShelfScreen(
                        books = booksState,
                        shelves = listOf("轻小说"),
                        palette = palette,
                        onOpenBook = {
                            readerOverlayActive = true
                            isVisible = false
                        },
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                        onSeriesSheetOpenChanged = { sheetOpen = it },
                        onSeriesSheetRenderedChanged = { sheetRendered = it },
                        accelerateSeriesClose = accelerateClose,
                        isReaderOverlayActive = readerOverlayActive,
                        onRegisterSeriesDismiss = { dismissSeries = it },
                        isActive = true,
                        isVisible = isVisible,
                        sharedBackdrop = sharedBackdrop,
                        requireDockBackdrop = isVisible,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Open series under Normal Glass mode and launch Vol 2 -> overlay sets isVisible = false
        composeRule.onAllNodesWithText("无职转生").onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertTrue(sheetOpen)

        val seriesBNodes = composeRule.onAllNodes(hasText("无职转生 第2卷") and hasClickAction())
        seriesBNodes[seriesBNodes.fetchSemanticsNodes().lastIndex].performClick()
        composeRule.waitForIdle()
        assertTrue(readerOverlayActive)
        assertFalse(isVisible)

        // Rapid double-back closes Reader and SeriesModal cleanly within 220ms under Normal Glass
        accelerateClose = true
        composeRule.runOnIdle { dismissSeries?.invoke() }
        composeRule.mainClock.advanceTimeBy(220L)
        composeRule.waitForIdle()
        assertFalse(sheetOpen)
        assertFalse(sheetRendered)

        isVisible = true
        readerOverlayActive = false
        accelerateClose = false
        // Reorder via Recent timestamp bump and verify ShelfTabSwitchKey + tab switching stay accurate
        booksState = booksState.map {
            if (it.id == "b2") it.copy(lastReadAtMillis = 1_700_000_900_000L, progress = 0.65) else it
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("无职转生").onFirst().assertIsDisplayed()

        // Switch reading filter directly on the straddling filter capsule (`未读` / `全部`)
        composeRule.onNodeWithText("未读").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(320L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("全部").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(320L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("魔女之旅").onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText("无职转生").onFirst().assertIsDisplayed()
    }

    @Test
    fun shelfScreen_cachedSeriesCovers_openCloseAndStatsScreenBoxReplacementComposeCleanly() {
        val rawBmp = Bitmap.createBitmap(16, 24, Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.rgb(64, 120, 210))
        }
        val thumb = rawBmp.asImageBitmap()
        fun mkSeriesBook(id: String, title: String, series: String, lastRead: Long) = BookEntry(
            id = id,
            title = title,
            author = "作者",
            format = BookFormat.epub,
            bookDir = "/tmp/$id",
            sourcePath = "/tmp/$id.epub",
            importedAtMillis = 1_700_000_000_000L,
            chapters = listOf(ReaderChapter(title = "第一章", href = "ch1.xhtml", filePath = "ch1.xhtml")),
            coverPath = "/tmp/$id.jpg",
            progress = 0.25,
            lastReadAtMillis = lastRead,
            seriesOverride = series,
        )
        val initialBooks = listOf(
            mkSeriesBook("cached-majo-1", "魔女之旅 01", "魔女之旅", 100L),
            mkSeriesBook("cached-majo-2", "魔女之旅 02", "魔女之旅", 90L),
            mkSeriesBook("cached-mushoku-1", "无职转生 01", "无职转生", 200L),
            mkSeriesBook("cached-mushoku-2", "无职转生 02", "无职转生", 190L),
        )
        initialBooks.forEach { CoverAssetCache.putThumbIfAbsent(it.id, it.coverPath, thumb) }

        var booksState by mutableStateOf(initialBooks)
        var sheetOpen = false
        var sheetRendered = false
        var accelerateClose by mutableStateOf(false)
        var dismissSeries: (() -> Unit)? = null
        var showStats by mutableStateOf(false)
        val palette = darkAppPalettes[AppThemeId.blue]!!

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 880.dp)) {
                    ShelfScreen(
                        books = booksState,
                        shelves = listOf("轻小说"),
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
                        onSeriesSheetOpenChanged = { sheetOpen = it },
                        onSeriesSheetRenderedChanged = { sheetRendered = it },
                        accelerateSeriesClose = accelerateClose,
                        onRegisterSeriesDismiss = { dismissSeries = it },
                        isActive = !showStats,
                        isVisible = !showStats,
                    )
                    if (showStats) {
                        StatsScreen(
                            books = booksState,
                            dailyTotals = mapOf("2026-11-15" to 900),
                            bookStats = emptyMap(),
                            palette = palette,
                            onOpenBook = {},
                            onOpenDetail = {},
                            sharedBackdrop = backdrop,
                            isVisible = true,
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("魔女之旅").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(sheetOpen)
        composeRule.onNodeWithText("魔女之旅 02").assertIsDisplayed()

        accelerateClose = true
        composeRule.runOnIdle { dismissSeries?.invoke() }
        composeRule.waitForIdle()
        assertFalse(sheetOpen)
        assertFalse(sheetRendered)

        booksState = booksState.map {
            if (it.id == "cached-majo-2") it.copy(lastReadAtMillis = 999L) else it
        }
        showStats = true
        composeRule.waitForIdle()
    }
}
