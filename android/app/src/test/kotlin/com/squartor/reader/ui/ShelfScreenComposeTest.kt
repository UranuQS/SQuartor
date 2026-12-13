package com.squartor.reader.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.squartor.reader.AmbientSubpageBackground
import com.squartor.reader.TabTransitionCoordinator
import com.squartor.reader.model.AmbientGlowSource
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.StorageStats
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.model.darkAppPalettes
import com.squartor.reader.ui.glass.DockContextualAction
import com.squartor.reader.ui.glass.GeminiCornerGlowBrushCache
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalAmbientGlowColors
import com.squartor.reader.ui.glass.LocalAmbientGlowColorsState
import com.squartor.reader.ui.glass.LocalAppBrightnessMode
import com.squartor.reader.ui.glass.LocalDockCenterIconCenterXPxState
import com.squartor.reader.ui.glass.LocalPagerTransitioning
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingNowRecentCoverBoundsPxState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.ios27FilterPillTints
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIos27Glass
import com.squartor.reader.ui.glass.rememberSafeGlassEffectState
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.glass.vitroInteractiveCard
import com.squartor.reader.ui.reader.ComposedPage
import com.squartor.reader.ui.reader.ReaderBlockItem
import com.squartor.reader.ui.reader.ReaderPreloadCache
import com.squartor.reader.ui.reader.ReaderScreen
import com.squartor.reader.ui.screens.DynamicSeriesModalMorphCornerShape
import com.squartor.reader.ui.screens.ImportBooksScreen
import com.squartor.reader.ui.screens.ReadingNowScreen
import com.squartor.reader.ui.screens.SeriesModalPanelGeometry
import com.squartor.reader.ui.screens.SettingsScreen
import com.squartor.reader.ui.screens.ShelfScreen
import com.squartor.reader.ui.screens.ShelfTabSwitchKey
import com.squartor.reader.ui.screens.ShelfViewMode
import com.squartor.reader.ui.screens.StatsScreen
import com.squartor.reader.ui.screens.deriveHeroActionPalette
import com.squartor.reader.ui.state.ImportActivity
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassEffectState
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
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
        composeRule.onNodeWithText("选择多本书籍").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithText("扫描并导入文件夹").performScrollTo().assertIsDisplayed().performClick()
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
        composeRule.onNodeWithText("九宫格").assertIsDisplayed()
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
        // Switch to custom shelf "test"
        composeRule.onNodeWithContentDescription("切换书架").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("test").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        // Open Shelf switcher menu (delete option now lives directly below 修改书架名)
        composeRule.onNodeWithContentDescription("切换书架").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("修改书架名").assertIsDisplayed()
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

        composeRule.onNodeWithContentDescription("切换列表视图").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("切换网格视图").assertIsDisplayed()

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

        // Toggle drawer grid -> list mode (SeriesVolumeRow) and switch to PowerSave mode
        composeRule.onNodeWithContentDescription("切换列表视图").performClick()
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
        // Toggle animated grid/list orb button inside SeriesModal
        composeRule.onNodeWithContentDescription("切换列表视图").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("切换网格视图").performClick()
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

        composeRule.onAllNodesWithText("在读", substring = true).onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(320L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("无职转生").onFirst().assertIsDisplayed()

        composeRule.onAllNodesWithText("未读", substring = true).onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(320L)
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("全部", substring = true).onFirst().performClick()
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
        composeRule.onNodeWithText("全部 2").assertIsDisplayed()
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
        composeRule.onNodeWithText("全部 2").assertExists()
    }

    @Test
    fun shelfScreen_nineGridPagination_alignsRow3WithReadingNow_flipsAndInterruptsSmoothly() {
        val base = sampleBooks().first()
        val books = (0..11).map { idx ->
            base.copy(
                id = "grid_$idx",
                title = "九宫格测试书_${idx.toString().padStart(2, '0')}",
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
                    LocalPowerSaveMode provides true,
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

        // Default single-column list mode renders 3 generously spaced rows per page with vertical pagination
        composeRule.onNodeWithText("默认书架").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_00").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_01").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_02").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("上翻查看更多书架书籍").assertDoesNotExist()
        val listCoverRect = boundsResolver?.invoke("grid_0")
        assertTrue("Expected default list card cover bounds to be registered", listCoverRect != null)
        val densityPx = composeRule.density.density
        assertTrue(
            "Expected Hero-sized list card cover height (>= 140dp), got ${listCoverRect!!.height / densityPx}dp",
            listCoverRect.height >= 140f * densityPx,
        )

        // Vertical swipe up flips single-column list pager from Page 0 (0..2) -> Page 1 (3..5)
        composeRule.onRoot().performTouchInput {
            swipeUp(
                startY = height * 0.72f,
                endY = height * 0.24f,
                durationMillis = 220L,
            )
        }
        composeRule.mainClock.advanceTimeBy(480L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("九宫格测试书_03").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_05").assertIsDisplayed()

        // Switch to 9-grid mode via More -> 视图样式 -> 九宫格 and verify 3-column layout + paged vertical swipe
        composeRule.onNodeWithContentDescription("更多操作").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("视图样式").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("九宫格").assertIsDisplayed().performClick()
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
                    LocalPowerSaveMode provides true,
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

        // Default shelf shows all 5 books: 全部 5 / 在读 2 / 未读 3
        composeRule.onNodeWithText("默认书架").assertIsDisplayed()
        composeRule.onNodeWithText("全部 5").assertIsDisplayed()
        composeRule.onNodeWithText("在读 2").assertIsDisplayed()
        composeRule.onNodeWithText("未读 3").assertIsDisplayed()

        // Tap top-left capsule to open shelf switcher dropdown
        composeRule.onNodeWithText("默认书架").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("新建书架").assertIsDisplayed()
        composeRule.onNodeWithText("科幻").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(480L)
        composeRule.waitForIdle()

        // Filter bar counts immediately scope to "科幻" shelf: 全部 3 / 在读 1 / 未读 2
        // AND switching shelves preserves the current "在读" tab (must NOT auto-switch to "全部"!)
        composeRule.onNodeWithText("全部 3").assertIsDisplayed()
        composeRule.onNodeWithText("在读 1").assertIsDisplayed()
        composeRule.onNodeWithText("未读 2").assertIsDisplayed()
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
                    LocalPowerSaveMode provides true,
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
                    LocalPowerSaveMode provides true,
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
        composeRule.onNodeWithContentDescription("切换列表视图").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("调整分卷排序").assertIsDisplayed().performClick()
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
                    LocalPowerSaveMode provides true,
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
    fun seriesVolumeOrbPressAndClickShowsTwoItemPopoverWithoutCrash() {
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
                progress = 0.25,
                seriesOverride = "星尘物语",
                seriesOrder = 2,
                chapters = listOf(ReaderChapter(title = "第一章", href = "c1.xhtml", filePath = "c1.xhtml")),
            ),
        )
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = false)

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = remember { com.squartor.reader.ui.glass.VitroPopoverHostState() }
            Box(modifier = Modifier.size(412.dp, 900.dp)) {
                CompositionLocalProvider(
                    LocalPowerSaveMode provides true,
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
                        onRemoveFromSeries = {},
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

        // Per-cover `...` corner glass badges are removed for clean artwork & 144Hz series open;
        // long-pressing any volume tile opens the borderless cover-anchored Liquid Glass context menu.
        composeRule.onAllNodesWithContentDescription("分卷操作").assertCountEquals(0)
        // Use Volume 2 (exists exclusively inside the Series modal, never behind the scrim on the Shelf stack)
        val tileNode = composeRule.onAllNodesWithText("星尘物语 第二卷").onFirst().assertIsDisplayed()
        tileNode.performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100L)
            up()
        }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("编辑书籍信息").assertIsDisplayed()
        composeRule.onNodeWithText("移出当前系列").assertIsDisplayed()
        composeRule.onAllNodesWithText("开始阅读").assertCountEquals(0)
        composeRule.onAllNodesWithText("继续阅读").assertCountEquals(0)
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
                LocalPowerSaveMode provides true,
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
        composeRule.onNodeWithText("合并为系列").assertIsDisplayed()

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
                powerSave = false,
                effectiveHidden = false,
                clampedSlide = 0.92f,
                usesFastSinglePassGlass = false,
            ),
        )
        // Single-pass AGSL / native frosted Dock stays live across both slide-in and slide-out
        assertFalse(
            com.squartor.reader.ui.glass.shouldFreezeDockDuringSlide(
                isRobolectric = false,
                powerSave = false,
                effectiveHidden = true,
                clampedSlide = 0.45f,
                usesFastSinglePassGlass = true,
            ),
        )
        // Legacy multi-pass Vitro slide-out still freezes mid-flight
        assertTrue(
            com.squartor.reader.ui.glass.shouldFreezeDockDuringSlide(
                isRobolectric = false,
                powerSave = false,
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

}
