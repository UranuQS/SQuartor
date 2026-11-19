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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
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
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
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
import com.squartor.reader.ui.glass.FlClashNavigationDock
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
import com.squartor.reader.ui.screens.ImportBooksScreen
import com.squartor.reader.ui.screens.ReadingNowScreen
import com.squartor.reader.ui.screens.SettingsScreen
import com.squartor.reader.ui.screens.ShelfScreen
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
                    onUpdateBookMeta = { _, _, _ -> },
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
                        onUpdateBookMeta = { _, _, _ -> },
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
        composeRule.onNodeWithText("三列宫格").assertIsDisplayed()
        composeRule.onNodeWithText("列表视图").assertIsDisplayed()
    }

    @Test
    fun shelfScreen_seriesDrawerOpensHighDensityGridAndTogglesCompactList() {
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(appTheme = AppThemeId.blue),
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
                        onUpdateBookMeta = { _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                    )
                }
                VitroPopoverOverlayHost(hostState = popoverHost, fallbackBackdrop = backdrop)
            }
        }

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
                    onUpdateBookMeta = { _, _, _ -> },
                    onAddShelf = {},
                    onDeleteShelf = {},
                    onSeriesSheetOpenChanged = { drawerOpenState = it },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("2 卷").assertCountEquals(0)
        composeRule.onNodeWithText("共 2 卷 · 17%").assertIsDisplayed()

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
                        onUpdateBookMeta = { _, _, _ -> },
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
                        onUpdateBookMeta = { _, _, _ -> },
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
                        onUpdateBookMeta = { _, _, _ -> },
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
                        onUpdateBookMeta = { _, _, _ -> },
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
                        onUpdateBookMeta = { _, _, _ -> },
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
                        onUpdateBookMeta = { _, _, _ -> },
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
                    onUpdateBookMeta = { _, _, _ -> },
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
        composeRule.onNodeWithText("2 本").assertIsDisplayed()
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
                    onUpdateBookMeta = { _, _, _ -> },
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
        composeRule.onNodeWithText("2 本").assertExists()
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
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
                LocalReadingNowRecentCoverBoundsPxState provides sharedRecentBounds,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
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
                            onUpdateBookMeta = { _, _, _ -> },
                            onAddShelf = {},
                            onDeleteShelf = {},
                            onRegisterBoundsResolver = { boundsResolver = it },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val recentBounds = sharedRecentBounds.value
        assertTrue("Expected ReadingNow recent cover bounds to be reported, got $recentBounds", recentBounds != Offset.Unspecified)

        showShelf = true
        composeRule.waitForIdle()

        // Page 1 shows first 9 books cleanly; book 10 sits on Page 2
        composeRule.onNodeWithText("九宫格测试书_00").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_06").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_08").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_09").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("上翻查看更多书架书籍").assertIsDisplayed()

        // Row 3 uses generous high-density cover sizing and stays safely above the bottom chevron / Dock
        val row3CoverRect = boundsResolver?.invoke("grid_6")
        assertTrue("Expected Row 3 book cover bounds to be registered", row3CoverRect != null)
        val densityPx = composeRule.density.density
        assertTrue(
            "Expected generous Shelf cover width (>= 100dp), got ${row3CoverRect!!.width / densityPx}dp",
            row3CoverRect.width >= 100f * densityPx,
        )
        val chevronBounds = composeRule.onNodeWithContentDescription("上翻查看更多书架书籍").fetchSemanticsNode().boundsInRoot
        val row3TitleBounds = composeRule.onNodeWithText("九宫格测试书_06").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected Row 3 title bottom (${row3TitleBounds.bottom}) to stay above bottom chevron top (${chevronBounds.top})",
            row3TitleBounds.bottom <= chevronBounds.top + 2f,
        )

        // Click bottom chevron to flip to Page 2
        composeRule.onNodeWithContentDescription("上翻查看更多书架书籍").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("九宫格测试书_09").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_11").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_00").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("返回书架第一页").assertIsDisplayed()

        // Mid-flip interruption back to Page 1 -> interrupt -> resume cleanly
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription("返回书架第一页").performClick()
        composeRule.mainClock.advanceTimeBy(110L)
        composeRule.onNodeWithContentDescription("上翻查看更多书架书籍").performClick()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("九宫格测试书_09").assertIsDisplayed()

        // Vertical swipe downward inside grid flips cleanly back to Page 1
        val itemBounds = composeRule.onNodeWithText("九宫格测试书_09").getUnclippedBoundsInRoot()
        composeRule.onRoot().performTouchInput {
            val startPt = Offset(centerX, itemBounds.top.toPx())
            down(startPt)
            moveBy(Offset(0f, 180f))
            moveBy(Offset(0f, 180f))
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("九宫格测试书_00").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("上翻查看更多书架书籍").assertIsDisplayed()
    }
}
