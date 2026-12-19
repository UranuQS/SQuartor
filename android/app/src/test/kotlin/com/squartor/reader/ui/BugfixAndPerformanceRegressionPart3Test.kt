package com.squartor.reader.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import com.squartor.reader.ui.glass.applyDualFace3DFlipTransform
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.model.readerPalettes
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.reader.ComposedPage
import com.squartor.reader.ui.screens.OnlineBrowseSecondaryChromeOverlay
import com.squartor.reader.ui.reader.PageElement
import com.squartor.reader.ui.reader.ReaderGlassColors
import com.squartor.reader.ui.reader.ReaderSettingsFloatingPanel
import com.squartor.reader.ui.reader.SelectionPanelMode
import com.squartor.reader.ui.reader.computeSelectionPopupPlaceAbove
import com.squartor.reader.ui.reader.estimateSelectionPanelMaxHeightDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h900dp")
class BugfixAndPerformanceRegressionPart3Test {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleLightPalettes() = listOf(
        buildPaletteFromSeed(Color(0xFF7B61FF), isLight = true, label = "壁纸", id = AppThemeId.wallpaper),
        buildPaletteFromSeed(Color(0xFF3E7BFA), isLight = true, label = "深蓝", id = AppThemeId.blue),
        buildPaletteFromSeed(Color(0xFF9C4D63), isLight = true, label = "酒红", id = AppThemeId.wine),
    )

    // ==================== Item 1: Borderless Dock Selected Pill ====================

    @Test
    fun readerSettingsPanel_dismissedScopeBannerPersistsAcrossReopenTypographyEditAndReExpandsOnLabelTap() {
        val palette = sampleLightPalettes().first()
        val paper = readerPalettes[ReaderBackgroundId.paper]!!
        val globalStyle = ReadingStyle(fontSize = 18f)
        var panelOpen by mutableStateOf(true)
        var overrideState by mutableStateOf<BookReadingOverride?>(
            BookReadingOverride.fromGlobal(globalStyle).copy(fontSize = 22f),
        )

        composeRule.setContent {
            val activeOverride = overrideState
            val effectiveStyle = globalStyle.applyOverride(activeOverride)
            val glass = ReaderGlassColors.from(
                appPalette = palette,
                readerPaper = paper,
                overlayOpacity = effectiveStyle.readerOverlayOpacity,
            )
            CompositionLocalProvider(LocalReadingStyle provides effectiveStyle) {
                if (panelOpen) {
                    Box(modifier = Modifier.width(352.dp)) {
                        ReaderSettingsFloatingPanel(
                            bookTitle = "魔女之旅 第九卷",
                            globalStyle = globalStyle,
                            effectiveStyle = effectiveStyle,
                            bookOverride = activeOverride,
                            palette = palette,
                            themeSwatchColor = paper.background,
                            glass = glass,
                            onUpdateBookOverride = { transform ->
                                overrideState = overrideState?.let(transform)
                            },
                            onClosePanel = { panelOpen = false },
                            onUpdateGlobalStyle = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Initially visible
        composeRule.onNodeWithText("恢复为通用版式").assertIsDisplayed()
        assertFalse(overrideState!!.scopeBannerDismissed)

        // Tap × persists scopeBannerDismissed = true and collapses banner
        composeRule.onNodeWithContentDescription("收起提示").performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()

        assertTrue(
            "Tapping × must persist scopeBannerDismissed = true",
            overrideState!!.scopeBannerDismissed,
        )
        assertTrue(
            "Banner must stay collapsed after tapping ×",
            composeRule.onAllNodesWithText("恢复为通用版式").fetchSemanticsNodes().isEmpty(),
        )

        // Editing typography while dismissed must preserve scopeBannerDismissed = true
        val beforeFontSize = overrideState!!.fontSize
        composeRule.onNodeWithContentDescription("增加字号").performClick()
        composeRule.waitForIdle()
        assertTrue(
            "Font size should increase on + tap",
            overrideState!!.fontSize > beforeFontSize,
        )
        assertTrue(
            "Typography edit must preserve persisted scopeBannerDismissed = true",
            overrideState!!.scopeBannerDismissed,
        )
        assertTrue(
            "Banner must remain collapsed after typography edit",
            composeRule.onAllNodesWithText("恢复为通用版式").fetchSemanticsNodes().isEmpty(),
        )

        // Close and reopen Aa panel: banner stays collapsed from persisted flag
        panelOpen = false
        composeRule.waitForIdle()
        panelOpen = true
        composeRule.waitForIdle()
        assertTrue(
            "Reopening panel with scopeBannerDismissed = true must keep banner collapsed",
            composeRule.onAllNodesWithText("恢复为通用版式").fetchSemanticsNodes().isEmpty(),
        )

        // Tapping "独立版式" re-expands the banner and persists scopeBannerDismissed = false
        composeRule.onNodeWithContentDescription("展开独立版式提示").performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        assertFalse(
            "Tapping 独立版式 must persist scopeBannerDismissed = false",
            overrideState!!.scopeBannerDismissed,
        )
        composeRule.onNodeWithText("恢复为通用版式").assertIsDisplayed()
    }

    @Test
    fun selectionPopupPlaceAbove_usesFullEstimatedHeightOnFrame0ToPreventMidAnimationFlip() {
        val density = 3f
        val screenH = 2400f
        val safeTop = 140f
        val safeBottom = 100f
        val liftGap = 13f * density

        // Selection near top of page: spaceAbove = 360 - 39 - 140 = 181px (~60dp), plenty below (~1900px)
        val firstTopNearTop = 360f
        val lastBottomNearTop = 430f
        assertTrue(
            "CompactBar (48dp) fits cleanly above",
            computeSelectionPopupPlaceAbove(
                firstRectTopPx = firstTopNearTop,
                lastRectBottomPx = lastBottomNearTop,
                safeTopPx = safeTop,
                safeBottomPx = safeBottom,
                screenHeightPx = screenH,
                liftGapPx = liftGap,
                estimatedPanelHeightPx = estimateSelectionPanelMaxHeightDp(SelectionPanelMode.CompactBar) * density,
            ),
        )
        assertFalse(
            "MoreMenu (168dp) near top must choose BELOW on Frame 0 instead of starting above and flipping",
            computeSelectionPopupPlaceAbove(
                firstRectTopPx = firstTopNearTop,
                lastRectBottomPx = lastBottomNearTop,
                safeTopPx = safeTop,
                safeBottomPx = safeBottom,
                screenHeightPx = screenH,
                liftGapPx = liftGap,
                estimatedPanelHeightPx = estimateSelectionPanelMaxHeightDp(SelectionPanelMode.MoreMenu) * density,
            ),
        )
        assertFalse(
            "Dictionary / Character note near top must choose BELOW on Frame 0 before async results arrive",
            computeSelectionPopupPlaceAbove(
                firstRectTopPx = firstTopNearTop,
                lastRectBottomPx = lastBottomNearTop,
                safeTopPx = safeTop,
                safeBottomPx = safeBottom,
                screenHeightPx = screenH,
                liftGapPx = liftGap,
                estimatedPanelHeightPx = estimateSelectionPanelMaxHeightDp(SelectionPanelMode.Dictionary, hasExistingCharacterNote = true) * density,
            ),
        )

        // Selection in lower half: even full Dictionary fits cleanly ABOVE
        assertTrue(
            "Dictionary in lower half should anchor ABOVE",
            computeSelectionPopupPlaceAbove(
                firstRectTopPx = 1500f,
                lastRectBottomPx = 1570f,
                safeTopPx = safeTop,
                safeBottomPx = safeBottom,
                screenHeightPx = screenH,
                liftGapPx = liftGap,
                estimatedPanelHeightPx = estimateSelectionPanelMaxHeightDp(SelectionPanelMode.Dictionary) * density,
            ),
        )
    }

    @Test
    fun liquidGlass_vitroBlurIsZeroAtZeroSliderAndPositiveAtFullSlider() {
        val liquidAtZero = com.squartor.reader.ui.glass.computeOptimizedVitroBlurDp(
            blurLevel = 0f,
            variant = com.squartor.reader.ui.glass.Ios27GlassVariant.Chrome,
            density = 3f,
        )
        val liquidAtFull = com.squartor.reader.ui.glass.computeOptimizedVitroBlurDp(
            blurLevel = 1f,
            variant = com.squartor.reader.ui.glass.Ios27GlassVariant.Chrome,
            density = 3f,
        )
        assertEquals(0f, liquidAtZero.value, 0.001f)
        assertTrue("LiquidGlass at 100% slider should produce positive optical blur", liquidAtFull.value > 5f)
    }

    @Test
    fun closingSeriesVolumeGridTile_passesTouchThroughToUnderlyingSeriesWithoutLaunchingBook() {
        val palette = sampleLightPalettes().first()
        val seriesABook = BookEntry(
            id = "series_a_vol_1",
            title = "系列A 第1卷",
            author = "作者A",
            format = BookFormat.epub,
            bookDir = "/tmp",
            sourcePath = "/tmp/series_a_1.epub",
            importedAtMillis = 1_000L,
            chapters = emptyList(),
        )
        var seriesABookOpened = 0
        var seriesBClicked = 0
        var interactiveState by mutableStateOf(false)

        composeRule.setContent {
            CompositionLocalProvider(LocalReadingStyle provides ReadingStyle()) {
                Box(modifier = Modifier.size(160.dp, 220.dp)) {
                    // Underlying Series B tile on the Shelf grid directly beneath closing Series A's tile
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("underlying_series_b")
                            .clickable { seriesBClicked++ },
                    )
                    // Closing Series A volume tile (interactive = false during close morph)
                    com.squartor.reader.ui.screens.SeriesVolumeGridTile(
                        book = seriesABook,
                        palette = palette,
                        accentOnGlass = palette.primary,
                        interactive = interactiveState,
                        onOpen = { seriesABookOpened++ },
                    )
                }
            }
        }

        // While closing (interactive = false), tapping the overlapping region MUST pass through to Series B!
        composeRule.onNodeWithTag("underlying_series_b").performClick()
        composeRule.waitForIdle()
        assertEquals("Closing Series A tile must NOT launch its book", 0, seriesABookOpened)
        assertEquals("Touch must pass cleanly through closing Series A tile to Series B underneath", 1, seriesBClicked)

        // When open (interactive = true), tapping the tile MUST open Series A's volume cleanly
        composeRule.runOnIdle { interactiveState = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("系列A 第1卷").performClick()
        composeRule.waitForIdle()
        assertEquals("Open Series A tile must launch its book on tap", 1, seriesABookOpened)
    }

    @Test
    fun closingShelfSeriesModalOverlay_immediatelyOpensAdjacentSeriesBOnRapidTap() {
        val palette = sampleLightPalettes().first()
        val seriesABooks = listOf(
            BookEntry(
                id = "series_a_1",
                title = "系列A 第1卷",
                author = "作者A",
                format = BookFormat.epub,
                bookDir = "/tmp",
                sourcePath = "/tmp/a1.epub",
                importedAtMillis = 1_000L,
                chapters = emptyList(),
            ),
            BookEntry(
                id = "series_a_2",
                title = "系列A 第2卷",
                author = "作者A",
                format = BookFormat.epub,
                bookDir = "/tmp",
                sourcePath = "/tmp/a2.epub",
                importedAtMillis = 2_000L,
                chapters = emptyList(),
            ),
        )
        val seriesBBooks = listOf(
            BookEntry(
                id = "series_b_1",
                title = "系列B 第1卷",
                author = "作者B",
                format = BookFormat.epub,
                bookDir = "/tmp",
                sourcePath = "/tmp/b1.epub",
                importedAtMillis = 3_000L,
                chapters = emptyList(),
            ),
            BookEntry(
                id = "series_b_2",
                title = "系列B 第2卷",
                author = "作者B",
                format = BookFormat.epub,
                bookDir = "/tmp",
                sourcePath = "/tmp/b2.epub",
                importedAtMillis = 4_000L,
                chapters = emptyList(),
            ),
        )
        val blockA = com.squartor.reader.model.ShelfBookBlock(
            key = "series:A",
            title = "系列A",
            author = "作者A",
            books = seriesABooks,
        )
        val blockB = com.squartor.reader.model.ShelfBookBlock(
            key = "series:B",
            title = "系列B",
            author = "作者B",
            books = seriesBBooks,
        )
        val allBlocksByKey = mapOf(blockA.key to blockA, blockB.key to blockB)
        val activeSeriesBlockKeyState = mutableStateOf<String?>(blockA.key)
        val retainedSeriesBlockState = mutableStateOf<com.squartor.reader.model.ShelfBookBlock?>(blockA)
        val activeSeriesBoundsT = androidx.compose.runtime.mutableFloatStateOf(1f)
        val activeSeriesSlotAlpha = androidx.compose.runtime.mutableFloatStateOf(0f)
        val seriesLiveState = com.squartor.reader.ui.screens.SeriesModalLiveHolder().apply {
            activeOverlayKeyState.value = blockA.key
        }
        val seriesActionTargetBookState = mutableStateOf<BookEntry?>(null)
        val shelfBlockOriginCoords = mutableMapOf<String, androidx.compose.ui.layout.LayoutCoordinates>()
        val seriesTileCoverCoords = mutableMapOf<String, androidx.compose.ui.layout.LayoutCoordinates>()
        val seriesModalViewportCoords = arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1)
        val preparedThumbCache = android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(8)
        val launchedBookIds = mutableListOf<String>()
        var seriesBClicks = 0

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
            ) {
                Box(modifier = Modifier.size(360.dp, 640.dp)) {
                    // Underlying Shelf tile for Series B right beneath the centered Series A modal grid
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(160.dp, 200.dp)
                            .testTag("shelf_series_b_tile")
                            .clickable {
                                seriesBClicks++
                                activeSeriesSlotAlpha.floatValue = 0f
                                activeSeriesBoundsT.floatValue = 0f
                                seriesLiveState.activeOverlayKeyState.value = blockB.key
                                retainedSeriesBlockState.value = blockB
                                activeSeriesBlockKeyState.value = blockB.key
                            },
                    )
                    // Full ShelfSeriesModalOverlay (with real LazyVerticalGrid -> closing chrome transition)
                    val activeBlockState = remember {
                        androidx.compose.runtime.derivedStateOf {
                            activeSeriesBlockKeyState.value?.let { allBlocksByKey[it] }
                        }
                    }
                    com.squartor.reader.ui.screens.ShelfSeriesModalOverlay(
                        activeSeriesBlockState = activeBlockState,
                        retainedSeriesBlockState = retainedSeriesBlockState,
                        activeSeriesBlockKeyState = activeSeriesBlockKeyState,
                        seriesOriginRect = androidx.compose.ui.geometry.Rect(16f, 180f, 116f, 320f),
                        isFromCompactList = false,
                        onClearSeriesOriginRect = {},
                        activeSeriesBoundsT = activeSeriesBoundsT,
                        activeSeriesSlotAlpha = activeSeriesSlotAlpha,
                        seriesLiveState = seriesLiveState,
                        seriesActionTargetBookState = seriesActionTargetBookState,
                        shelfBlockOriginCoords = shelfBlockOriginCoords,
                        seriesTileCoverCoords = seriesTileCoverCoords,
                        seriesModalViewportCoords = seriesModalViewportCoords,
                        preparedThumbCache = preparedThumbCache,
                        sortedBlocks = listOf(blockA, blockB),
                        resolvedAccelerateSeriesCloseState = remember { mutableStateOf(false) },
                        resolvedIsReaderOverlayActiveState = remember { mutableStateOf(false) },
                        activeScreenBackdrop = null,
                        palette = palette,
                        accentOnGlass = palette.primary,
                        topInset = 0.dp,
                        bottomInset = 0.dp,
                        onReorderSeriesBooks = {},
                        onRemoveFromSeries = {},
                        onGroupSeries = { _, _ -> },
                        onLaunchBook = { book, _, _ -> launchedBookIds.add(book.id) },
                        onEditBook = {},
                    )
                }
            }
        }

        // Advance until Series A is settled open with its real LazyVerticalGrid mounted
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()
        assertEquals("Series A must start open", blockA.key, activeSeriesBlockKeyState.value)

        // Close Series A via the real close button (just like user dismiss) and advance 48ms mid-close
        // while Series A's shrinking modal still overlaps Series B on the Shelf!
        composeRule.onNodeWithContentDescription("关闭").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(48L)
        composeRule.waitForIdle()
        assertEquals("Series A must still be retained mid-close", blockA.key, retainedSeriesBlockState.value?.key)
        assertEquals("Series A must be logically closed", null, activeSeriesBlockKeyState.value)

        // Immediately tap at the center of the overlapping Series B tile (real screen coordinates!)
        composeRule.onNodeWithTag("shelf_series_b_tile").performTouchInput {
            click()
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(64L)
        composeRule.waitForIdle()

        assertEquals("Mid-close tap over Series B must NEVER launch a book in Series A", emptyList<String>(), launchedBookIds)
        assertEquals("Mid-close tap must pass cleanly through closing Series A (zero ScrollableNode swallow) to Series B", 1, seriesBClicks)
        assertEquals("Series B must immediately become active", blockB.key, activeSeriesBlockKeyState.value)
        assertEquals("Series B must immediately replace retained Series A", blockB.key, retainedSeriesBlockState.value?.key)
        assertEquals("Series B must own activeOverlayKeyState so Series A slot restores to alpha=1", blockB.key, seriesLiveState.activeOverlayKeyState.value)
    }

    @Test
    fun bookLayoutOverride_supportsTransientOnlineComicsAndOptionABaselineRollback() {
        val app = RuntimeEnvironment.getApplication()
        val repo = com.squartor.reader.data.BookRepository(app)
        repo.saveStyle(ReadingStyle(readingFlow = ReadingFlowMode.slide, fontSize = 18f))
        repo.saveBooksSync(emptyList())
        val vm = com.squartor.reader.ui.state.AppViewModel(app)
        try {
            val deadline = System.currentTimeMillis() + 5_000L
            while (vm.loading.value && System.currentTimeMillis() < deadline) {
                Thread.sleep(20)
            }
            val baselineGlobal = vm.style.value
            assertEquals(ReadingFlowMode.slide, baselineGlobal.readingFlow)
            assertEquals(18f, baselineGlobal.fontSize, 0.001f)

            // 1. Transient online comic NOT in Shelf `_books` (like ELDEN RING opened from Explore/Recent)
            val transientBook = BookEntry(
                id = "webcomic_komiic_elden_ring_test",
                title = "ELDEN RING 黄金树之路",
                author = "飞田ニキイチ",
                format = BookFormat.webComic,
                bookDir = "",
                sourcePath = "sq-webcomic-book://komiic/elden",
                importedAtMillis = 1000L,
                chapters = listOf(ReaderChapter(title = "第1话", href = "ep1", filePath = "")),
            )
            vm._transientOnlineBook.value = transientBook
            vm._recentTransientBooks.value = listOf(transientBook)

            // User tweaks to Scroll BEFORE turning on「独立版式」, mutating global style first
            vm.updateStyle(vm.style.value.copy(readingFlow = ReadingFlowMode.scroll, fontSize = 22f))
            assertEquals(ReadingFlowMode.scroll, vm.style.value.readingFlow)

            // User now enables「独立版式」with Option A session global baseline:
            // -> Transient comic gets Scroll+22f override, AND global default rolls back to Slide+18f!
            vm.enableBookLayoutOverride(transientBook.id, restoreGlobalBaseline = baselineGlobal)
            val enabledTransient = vm.transientOnlineBook.value
            assertNotNull("Transient online comic must support enabling 独立版式", enabledTransient?.readingOverride)
            assertEquals(ReadingFlowMode.scroll, enabledTransient?.readingOverride?.readingFlow)
            assertEquals(22f, enabledTransient?.readingOverride?.fontSize ?: 0f, 0.001f)
            assertEquals(
                "Recent transient list must also mirror updated readingOverride",
                ReadingFlowMode.scroll,
                vm.recentTransientBooks.value.firstOrNull { it.id == transientBook.id }?.readingOverride?.readingFlow,
            )
            assertEquals(
                "Option A must roll global default readingFlow back to pre-session baseline (slide) so other books stay unaffected",
                ReadingFlowMode.slide,
                vm.style.value.readingFlow,
            )
            assertEquals(18f, vm.style.value.fontSize, 0.001f)

            // Updating override on transient comic updates ONLY the comic, leaving global untouched
            vm.updateBookLayoutOverride(transientBook.id) { it.copy(fontSize = 24f) }
            assertEquals(24f, vm.transientOnlineBook.value?.readingOverride?.fontSize ?: 0f, 0.001f)
            assertEquals(18f, vm.style.value.fontSize, 0.001f)

            // Resetting override clears it cleanly on both transient flow & recent transient list
            vm.resetBookLayoutOverrideToGlobal(transientBook.id)
            assertEquals(null, vm.transientOnlineBook.value?.readingOverride)
            assertEquals(null, vm.recentTransientBooks.value.firstOrNull { it.id == transientBook.id }?.readingOverride)
        } finally {
            vm.shutdownForTest()
        }
    }

    @Test
    fun onlineExtensions_defaultDisabledAndRoundTripInReadingStyleJson() {
        val defaults = ReadingStyle()
        assertFalse("Online comic extension must default to OFF", defaults.onlineComicExtensionEnabled)
        assertFalse("Online novel extension must default to OFF", defaults.onlineNovelExtensionEnabled)
        assertFalse("anyOnlineExtensionEnabled must default to OFF", defaults.anyOnlineExtensionEnabled)

        val enabledComic = defaults.copy(onlineComicExtensionEnabled = true)
        assertTrue(enabledComic.anyOnlineExtensionEnabled)
        val roundTripped = ReadingStyle.fromJson(enabledComic.toJson())
        assertTrue(roundTripped.onlineComicExtensionEnabled)
        assertFalse(roundTripped.onlineNovelExtensionEnabled)

        val enabledBoth = defaults.copy(onlineComicExtensionEnabled = true, onlineNovelExtensionEnabled = true)
        val roundTrippedBoth = ReadingStyle.fromJson(enabledBoth.toJson())
        assertTrue(roundTrippedBoth.onlineComicExtensionEnabled)
        assertTrue(roundTrippedBoth.onlineNovelExtensionEnabled)
        assertTrue(roundTrippedBoth.anyOnlineExtensionEnabled)
    }

    @Test
    fun readerIllustrationChapterReflow_preservesCurrentImagePageWhenTitlePagePrecedesImages() {
        // Reproduces Wenku8 "插图" chapter: Page 0 carries heading text ("插图", charOffset 0..2),
        // Pages 1..17 are pure ImageSlice sharing identical startCharOffset = 2.
        val pages = buildList {
            add(
                com.squartor.reader.ui.reader.ComposedPage(
                    chapterIndex = 14,
                    chapterTitle = "插图",
                    pageIndex = 0,
                    totalPagesInChapter = 18,
                    elements = listOf(
                        com.squartor.reader.ui.reader.PageElement.TextSlice(
                            text = "插图",
                            isTitle = true,
                            yOffset = 0f,
                            height = 60f,
                            startCharOffset = 0,
                            endCharOffset = 2,
                        ),
                    ),
                    plainSnippet = "插图",
                    startCharOffset = 0,
                    endCharOffset = 2,
                ),
            )
            for (i in 1..17) {
                add(
                    com.squartor.reader.ui.reader.ComposedPage(
                        chapterIndex = 14,
                        chapterTitle = "插图",
                        pageIndex = i,
                        totalPagesInChapter = 18,
                        elements = listOf(
                            com.squartor.reader.ui.reader.PageElement.ImageSlice(
                                imageSrc = "sq-webnovel-img://src/img_$i.jpg",
                                yOffset = 0f,
                                height = 1200f,
                                startCharOffset = 2,
                                endCharOffset = 2,
                            ),
                        ),
                        plainSnippet = "",
                        startCharOffset = 2,
                        endCharOffset = 2,
                    ),
                )
            }
        }
        val anchorOnPage6Of18 = com.squartor.reader.ui.reader.ReaderLivePageAnchor(
            chapterIndex = 14,
            pageIndexInChapter = 5,
            startCharOffset = 2,
            leadImageSrc = "sq-webnovel-img://src/img_5.jpg",
            isImageOnlyPage = true,
        )
        assertEquals(
            "Background image decode reflow on an illustration page must stay on img_5 (index 5), never teleport to page 1",
            5,
            com.squartor.reader.ui.reader.resolveReflowTargetPageIndex(
                pages = pages,
                liveAnchor = anchorOnPage6Of18,
                chapterIndex = 14,
                fallbackAnchorOffset = 2,
                fallbackPageIndex = 1,
            ),
        )
        // If an earlier page shifted by +1 during reflow, leadImageSrc still locates the exact illustration!
        val shiftedPages = listOf(pages.first()) + pages
        assertEquals(
            6,
            com.squartor.reader.ui.reader.resolveReflowTargetPageIndex(
                pages = shiftedPages,
                liveAnchor = anchorOnPage6Of18,
                chapterIndex = 14,
                fallbackAnchorOffset = 2,
                fallbackPageIndex = 1,
            ),
        )
        // Mixed image-leading page (image + short caption sharing preceding page's startCharOffset):
        // startsWithImage = true still anchors strictly to the illustration page rather than jumping back!
        val mixedPages = listOf(
            com.squartor.reader.ui.reader.ComposedPage(
                chapterIndex = 0,
                chapterTitle = "序章",
                pageIndex = 0,
                totalPagesInChapter = 3,
                elements = emptyList(),
                plainSnippet = "序章",
                startCharOffset = 0,
                endCharOffset = 40,
            ),
            com.squartor.reader.ui.reader.ComposedPage(
                chapterIndex = 0,
                chapterTitle = "序章",
                pageIndex = 1,
                totalPagesInChapter = 3,
                elements = listOf(
                    com.squartor.reader.ui.reader.PageElement.ImageSlice(
                        imageSrc = "sq-webnovel-img://esj/illus_1.jpg",
                        yOffset = 0f,
                        height = 900f,
                        startCharOffset = 40,
                        endCharOffset = 40,
                    ),
                ),
                plainSnippet = "插图说明",
                startCharOffset = 40,
                endCharOffset = 48,
            ),
            com.squartor.reader.ui.reader.ComposedPage(
                chapterIndex = 0,
                chapterTitle = "序章",
                pageIndex = 2,
                totalPagesInChapter = 3,
                elements = listOf(
                    com.squartor.reader.ui.reader.PageElement.ImageSlice(
                        imageSrc = "sq-webnovel-img://esj/illus_2.jpg",
                        yOffset = 0f,
                        height = 900f,
                        startCharOffset = 40,
                        endCharOffset = 40,
                    ),
                ),
                plainSnippet = "后续段落",
                startCharOffset = 40,
                endCharOffset = 90,
            ),
        )
        val anchorOnMixedIllus2 = com.squartor.reader.ui.reader.ReaderLivePageAnchor(
            chapterIndex = 0,
            pageIndexInChapter = 2,
            startCharOffset = 40,
            leadImageSrc = "sq-webnovel-img://esj/illus_2.jpg",
            isImageOnlyPage = false,
            startsWithImage = true,
        )
        assertEquals(
            2,
            com.squartor.reader.ui.reader.resolveReflowTargetPageIndex(
                pages = mixedPages,
                liveAnchor = anchorOnMixedIllus2,
                chapterIndex = 0,
                fallbackAnchorOffset = 40,
                fallbackPageIndex = 0,
            ),
        )
    }

    @Test
    fun continuousScrollPageTracker_updatesVisiblePageOnScrollBackAndFindsLoadedPageStart() {
        val boundaries = listOf(
            com.squartor.reader.ui.screens.ContinuousPageBoundary(page = 1, startIndex = 0),
            com.squartor.reader.ui.screens.ContinuousPageBoundary(page = 2, startIndex = 20),
            com.squartor.reader.ui.screens.ContinuousPageBoundary(page = 3, startIndex = 40),
            com.squartor.reader.ui.screens.ContinuousPageBoundary(page = 4, startIndex = 60),
            com.squartor.reader.ui.screens.ContinuousPageBoundary(page = 5, startIndex = 80),
            com.squartor.reader.ui.screens.ContinuousPageBoundary(page = 6, startIndex = 100),
            com.squartor.reader.ui.screens.ContinuousPageBoundary(page = 7, startIndex = 120),
        )
        // Scrolling down to page 7 then all the way back to top updates visible page accurately
        assertEquals(7, com.squartor.reader.ui.screens.resolveVisibleContinuousPage(124, boundaries, fallbackPage = 7))
        assertEquals(4, com.squartor.reader.ui.screens.resolveVisibleContinuousPage(65, boundaries, fallbackPage = 7))
        assertEquals(2, com.squartor.reader.ui.screens.resolveVisibleContinuousPage(20, boundaries, fallbackPage = 7))
        assertEquals(1, com.squartor.reader.ui.screens.resolveVisibleContinuousPage(19, boundaries, fallbackPage = 7))
        assertEquals(1, com.squartor.reader.ui.screens.resolveVisibleContinuousPage(0, boundaries, fallbackPage = 7))

        // Jumping back to Page 1 from Page 7 locates startIndex 0 inside the loaded stream
        assertEquals(0, com.squartor.reader.ui.screens.findContinuousPageStartIndex(1, boundaries))
        assertEquals(40, com.squartor.reader.ui.screens.findContinuousPageStartIndex(3, boundaries))
        assertEquals(null, com.squartor.reader.ui.screens.findContinuousPageStartIndex(8, boundaries))

        // Grid3 dock alignment spacer at slot 9 round-trips logical <-> grid index cleanly
        assertEquals(8, com.squartor.reader.ui.screens.toContinuousGridIndex(8, hasDockAlignSpacer = true))
        assertEquals(10, com.squartor.reader.ui.screens.toContinuousGridIndex(9, hasDockAlignSpacer = true))
        assertEquals(9, com.squartor.reader.ui.screens.toLogicalFeedIndex(10, hasDockAlignSpacer = true))
        assertEquals(0, com.squartor.reader.ui.screens.toLogicalFeedIndex(0, hasDockAlignSpacer = true))
    }

    @Test
    fun bookInfoPanel_neverMisclassifiesOnlineLightNovelAsComicOrGallery() {
        assertFalse(
            "Online webNovel with 235 remote chapters and 0 local cached chars must NOT be classified as comic/gallery",
            com.squartor.reader.ui.reader.isImageDominantBookForInfoPanel(
                format = BookFormat.webNovel,
                hasRemoteNovelMeta = true,
                hasExtendedMeta = false,
                totalChars = 0,
                chapterCount = 235,
            ),
        )
        assertTrue(
            "Online webComic must be classified as image-dominant",
            com.squartor.reader.ui.reader.isImageDominantBookForInfoPanel(
                format = BookFormat.webComic,
                hasRemoteNovelMeta = false,
                hasExtendedMeta = false,
                totalChars = 0,
                chapterCount = 12,
            ),
        )
        assertTrue(
            "Local pure-image EPUB with extendedMeta and 0 chars remains image-dominant",
            com.squartor.reader.ui.reader.isImageDominantBookForInfoPanel(
                format = BookFormat.epub,
                hasRemoteNovelMeta = false,
                hasExtendedMeta = true,
                totalChars = 0,
                chapterCount = 180,
            ),
        )
    }

    @Test
    fun japaneseTextDisplayMode_roundTripsInReadingStyleAndBookOverrideJson() {
        val base = ReadingStyle()
        assertEquals(com.squartor.reader.model.JapaneseTextDisplayMode.normal, base.japaneseTextDisplayMode)
        assertFalse(base.dimJapaneseText)
        assertFalse(base.hideJapaneseText)

        val dimStyle = base.withJapaneseTextDisplayMode(com.squartor.reader.model.JapaneseTextDisplayMode.dim)
        assertEquals(com.squartor.reader.model.JapaneseTextDisplayMode.dim, dimStyle.japaneseTextDisplayMode)
        assertTrue(dimStyle.dimJapaneseText)
        assertFalse(dimStyle.hideJapaneseText)

        val hideStyle = base.withJapaneseTextDisplayMode(com.squartor.reader.model.JapaneseTextDisplayMode.hide)
        assertEquals(com.squartor.reader.model.JapaneseTextDisplayMode.hide, hideStyle.japaneseTextDisplayMode)
        assertFalse(hideStyle.dimJapaneseText)
        assertTrue(hideStyle.hideJapaneseText)

        val roundTrippedStyle = ReadingStyle.fromJson(hideStyle.toJson())
        assertEquals(com.squartor.reader.model.JapaneseTextDisplayMode.hide, roundTrippedStyle.japaneseTextDisplayMode)
        assertTrue(roundTrippedStyle.hideJapaneseText)
        assertFalse(roundTrippedStyle.dimJapaneseText)

        val override = hideStyle.toBookReadingOverride()
        assertEquals(1, override.diffCountAgainst(base))
        val roundTrippedOverride = BookReadingOverride.fromJson(override.toJson())!!
        assertTrue(roundTrippedOverride.hideJapaneseText)
        assertFalse(roundTrippedOverride.dimJapaneseText)
        val applied = base.applyOverride(roundTrippedOverride)
        assertEquals(com.squartor.reader.model.JapaneseTextDisplayMode.hide, applied.japaneseTextDisplayMode)
    }

    @Test
    fun onlineBrowseOptions_persistViewModeFlowBrowseModeAndSourcesAcrossColdStart() {
        val app = RuntimeEnvironment.getApplication()
        val host1 = com.squartor.reader.ui.screens.HomeSearchFlipHost(app)
        host1.syncExtensionEnabled(comicEnabled = true, novelEnabled = true)
        host1.setViewMode(com.squartor.reader.ui.screens.OnlineComicViewMode.List)
        host1.setFeedBrowseFlow(com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.Paged)
        host1.setBrowseMode(com.squartor.reader.ui.screens.OnlineBrowseMode.LightNovel)
        com.squartor.reader.ui.screens.saveComicSourceKey(app, "copy_manga")
        com.squartor.reader.ui.screens.saveNovelSourceUrl(app, "https://example.invalid/source")

        // Simulate fresh cold start with a brand-new HomeSearchFlipHost instance
        val host2 = com.squartor.reader.ui.screens.HomeSearchFlipHost(app)
        assertEquals(com.squartor.reader.ui.screens.OnlineComicViewMode.List, host2.viewModeState.value)
        assertEquals(com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.Paged, host2.feedBrowseFlowState.value)
        assertEquals(com.squartor.reader.ui.screens.OnlineBrowseMode.LightNovel, host2.browseModeState.value)
        assertEquals("copy_manga", com.squartor.reader.ui.screens.loadSavedComicSourceKey(app))
        assertEquals("https://example.invalid/source", com.squartor.reader.ui.screens.loadSavedNovelSourceUrl(app))
    }

    @Test
    fun resolveTopContentRowMaxLogicalIndex_reportsPage2ImmediatelyOnNonMultipleOf3PageBoundary() {
        // Simulate ESJ Zone 20 items/page with Row-4 dock align spacer at grid index 9:
        // Page 1 = logical 0..19, Page 2 = logical 20..39 (grid 21 = col 2 of Row 6).
        val boundaries = listOf(
            com.squartor.reader.ui.screens.ContinuousPageBoundary(page = 1, startIndex = 0),
            com.squartor.reader.ui.screens.ContinuousPageBoundary(page = 2, startIndex = 20),
        )
        val jumpedToPage2Visible = listOf(
            // Row 5 peeking behind top chrome (midpoint < 0)
            Triple(16, -240, 220),
            Triple(17, -240, 220),
            Triple(18, -240, 220),
            // Row 6 aligned at offset.y = 0: col 0 & 1 are Page 1 (logical 18, 19), col 2 is Page 2 (logical 20)
            Triple(19, 0, 220),
            Triple(20, 0, 220),
            Triple(21, 0, 220),
            // Row 7 below
            Triple(22, 232, 220),
        )
        val topLogicalOnJump = com.squartor.reader.ui.screens.resolveTopContentRowMaxLogicalIndex(
            visibleItems = jumpedToPage2Visible,
            hasDockAlignSpacer = true,
        )
        assertEquals(20, topLogicalOnJump)
        assertEquals(
            2,
            com.squartor.reader.ui.screens.resolveVisibleContinuousPage(topLogicalOnJump!!, boundaries, fallbackPage = 1),
        )

        // Scrolling back up to Row 5 (all Page 1 items) switches cleanly back to Page 1
        val scrolledUpToRow5 = listOf(
            Triple(16, 0, 220),
            Triple(17, 0, 220),
            Triple(18, 0, 220),
            Triple(19, 232, 220),
        )
        val topLogicalRow5 = com.squartor.reader.ui.screens.resolveTopContentRowMaxLogicalIndex(
            visibleItems = scrolledUpToRow5,
            hasDockAlignSpacer = true,
        )
        assertEquals(17, topLogicalRow5)
        assertEquals(
            1,
            com.squartor.reader.ui.screens.resolveVisibleContinuousPage(topLogicalRow5!!, boundaries, fallbackPage = 1),
        )

        // Row-4 dock align spacer at grid index 9 must be skipped when sitting at offset.y = 0
        val spacerAtTop = listOf(
            Triple(9, 0, 36),
            Triple(10, 48, 220),
            Triple(11, 48, 220),
            Triple(12, 48, 220),
        )
        assertEquals(
            11,
            com.squartor.reader.ui.screens.resolveTopContentRowMaxLogicalIndex(
                visibleItems = spacerAtTop,
                hasDockAlignSpacer = true,
            ),
        )
    }

    @Test
    fun veneraHttpClient_classifiesConnectionAbortAndTransientErrorsAsRetryable() {
        assertTrue(
            com.squartor.reader.comic.VeneraHttpClient.isRetryableTransportAbort(
                java.net.SocketException("Software caused connection abort"),
            ),
        )
        assertTrue(
            com.squartor.reader.comic.VeneraHttpClient.isRetryableTransportAbort(
                java.io.EOFException("unexpected end of stream"),
            ),
        )
        assertTrue(
            com.squartor.reader.comic.VeneraHttpClient.isRetryableTransportAbort(
                javax.net.ssl.SSLException("Connection reset by peer"),
            ),
        )
        assertFalse(
            com.squartor.reader.comic.VeneraHttpClient.isRetryableTransportAbort(
                java.net.UnknownHostException("Unable to resolve host"),
            ),
        )
    }

    @Test
    fun findQuotedParentComment_matchesAcrossStrippedSpacesAndTraditionalSimplified() {
        val comments = listOf(
            com.squartor.reader.comic.VeneraComicComment(
                id = "c1",
                userName = "伊尔森",
                content = "学院的新人警卫非同寻常 之前站里有不知道为什么译者删了，是中世纪警卫队长的同作者 写得比上一本还好，孩子很想看😭",
            ),
            com.squartor.reader.comic.VeneraComicComment(
                id = "c2",
                userName = "Raphael9022",
                content = "> 學院的新人警衛非同尋常之前站裡有不知道為什麼譯者刪了，是中世紀警衛隊長的同作者寫得比上一本還好，孩子很想看😭\n有韩文名字或者原站链接吗？",
            ),
        )
        val parsed = comments.map { com.squartor.reader.ui.screens.parseQuotedCommentBody(it.content) }
        val match = com.squartor.reader.ui.screens.findQuotedParentComment(
            comments = comments,
            parsedBodies = parsed,
            currentIdx = 1,
            quotedText = parsed[1].quotedText!!,
        )
        assertNotNull("Quote must still match parent comment when spaces differ or Trad/Simp differs", match)
        assertEquals(0, match!!.index)
        assertEquals("伊尔森", match.userName)
    }

    @Test
    fun coverlessCurtainTopPx_preservesNormalRowsAndClipsBehindTopChrome() {
        // Normal row below the search bar / top chrome (`startTop >= chromeClearance`) stays strictly linear
        assertEquals(
            600f,
            com.squartor.reader.ui.screens.computeCoverlessCurtainTopPx(
                startTop = 600f,
                startBottom = 920f,
                progress = 0f,
                topChromeClearancePx = 420f,
            ),
            0.01f,
        )
        assertEquals(
            300f,
            com.squartor.reader.ui.screens.computeCoverlessCurtainTopPx(
                startTop = 600f,
                startBottom = 920f,
                progress = 0.5f,
                topChromeClearancePx = 420f,
            ),
            0.01f,
        )
        // Row scrolled partially behind the search bar (`startTop = 260 < 420 < startBottom = 580`)
        // expands to full screen at p=1 and lands clipped right below the search bar (420px) at p=0
        assertEquals(
            0f,
            com.squartor.reader.ui.screens.computeCoverlessCurtainTopPx(
                startTop = 260f,
                startBottom = 580f,
                progress = 1f,
                topChromeClearancePx = 420f,
            ),
            0.01f,
        )
        assertEquals(
            420f,
            com.squartor.reader.ui.screens.computeCoverlessCurtainTopPx(
                startTop = 260f,
                startBottom = 580f,
                progress = 0f,
                topChromeClearancePx = 420f,
            ),
            0.01f,
        )
    }

    @Test
    fun veneraHttpClient_tracksPerHostHttp1FallbackPreferenceWithTtl() {
        val host = "stall-test.example.invalid"
        val t0 = 1_000_000L
        assertFalse(com.squartor.reader.comic.VeneraHttpClient.isHostPreferringHttp1(host, nowMs = t0))
        com.squartor.reader.comic.VeneraHttpClient.markHostPreferHttp1(host, nowMs = t0)
        assertTrue(com.squartor.reader.comic.VeneraHttpClient.isHostPreferringHttp1(host, nowMs = t0 + 12L * 60L * 60_000L))
        assertFalse(com.squartor.reader.comic.VeneraHttpClient.isHostPreferringHttp1(host, nowMs = t0 + 25L * 60L * 60_000L))
    }

    @Test
    fun dualFaceSheetDeckTransform_keepsFullHeightOpaqueVerticalGlideAndRecedeScale() {
        val base = GraphicsLayerScope()
        val scope = object : GraphicsLayerScope by base {
            override val size: androidx.compose.ui.geometry.Size = androidx.compose.ui.geometry.Size(1080f, 2400f)
        }
        val densityVal = 3f

        // Mid-flight Back sheet: 100% opaque, full-height vertical glide `(1 - t) * height`
        scope.applyDualFace3DFlipTransform(0.5f, isFrontFace = false, densityVal = densityVal)
        assertEquals(1f, scope.alpha, 0.001f)
        assertEquals(1200f, scope.translationY, 0.01f)
        assertEquals(1f, scope.scaleX, 0.001f)
        assertEquals(1f, scope.scaleY, 0.001f)
        assertEquals(0f, scope.rotationY, 0.001f)

        // Mid-flight Front card: 100% opaque, recedes `1.0 -> 0.95` and lifts `-12dp * t`
        scope.applyDualFace3DFlipTransform(0.5f, isFrontFace = true, densityVal = densityVal)
        assertEquals(1f, scope.alpha, 0.001f)
        assertEquals(0.975f, scope.scaleX, 0.001f)
        assertEquals(0.975f, scope.scaleY, 0.001f)
        assertEquals(-18f, scope.translationY, 0.01f)

        // Settled rest states: zero ghost overlap at t = 0 and t = 1
        scope.applyDualFace3DFlipTransform(0f, isFrontFace = false, densityVal = densityVal)
        assertEquals(0f, scope.alpha, 0.001f)
        assertEquals(2400f, scope.translationY, 0.01f)

        scope.applyDualFace3DFlipTransform(1f, isFrontFace = false, densityVal = densityVal)
        assertEquals(1f, scope.alpha, 0.001f)
        assertEquals(0f, scope.translationY, 0.01f)

        scope.applyDualFace3DFlipTransform(1f, isFrontFace = true, densityVal = densityVal)
        assertEquals(0f, scope.alpha, 0.001f)
    }

    @Test
    fun dualFaceBackChromeGlide_keepsFrontLiveUntilSettledAndClipsByRisingSheet() {
        assertFalse(com.squartor.reader.ui.glass.isDualFaceBackChromeActive(0f))
        assertFalse(com.squartor.reader.ui.glass.isDualFaceBackChromeActive(0.5f))
        assertFalse(com.squartor.reader.ui.glass.isDualFaceBackChromeActive(0.99f))
        assertTrue(com.squartor.reader.ui.glass.isDualFaceBackChromeActive(0.9996f))
        assertTrue(com.squartor.reader.ui.glass.isDualFaceBackChromeActive(1f))

        assertEquals(2400f, com.squartor.reader.ui.glass.computeDualFaceRisingSheetClipTopPx(0f, 2400f), 0.01f)
        assertEquals(1800f, com.squartor.reader.ui.glass.computeDualFaceRisingSheetClipTopPx(0.25f, 2400f), 0.01f)
        assertEquals(1200f, com.squartor.reader.ui.glass.computeDualFaceRisingSheetClipTopPx(0.5f, 2400f), 0.01f)
        assertEquals(0f, com.squartor.reader.ui.glass.computeDualFaceRisingSheetClipTopPx(1f, 2400f), 0.01f)

        assertEquals(0f, com.squartor.reader.ui.glass.computeDualFaceRisingSheetCornerRadiusPx(0f, 3f), 0.01f)
        assertTrue(com.squartor.reader.ui.glass.computeDualFaceRisingSheetCornerRadiusPx(0.5f, 3f) > 90f)
        assertEquals(0f, com.squartor.reader.ui.glass.computeDualFaceRisingSheetCornerRadiusPx(1f, 3f), 0.01f)
    }

    @Test
    fun heroBottomDockRetreat_glidesOffscreenPhysicallyAboveDetailCard() {
        assertEquals(0f, com.squartor.reader.computeHeroBottomDockRetreatSlide(0f), 0.001f)
        assertEquals(1f, com.squartor.reader.computeHeroBottomDockRetreatAlpha(0f), 0.001f)
        assertTrue(com.squartor.reader.computeHeroBottomDockRetreatSlide(0.08f) in 0.4f..0.6f)
        assertEquals(1f, com.squartor.reader.computeHeroBottomDockRetreatAlpha(0.14f), 0.001f)
        assertEquals(1f, com.squartor.reader.computeHeroBottomDockRetreatSlide(0.16f), 0.001f)
        assertEquals(0f, com.squartor.reader.computeHeroBottomDockRetreatAlpha(0.18f), 0.001f)
        assertEquals(0f, com.squartor.reader.computeHeroBottomDockRetreatAlpha(1f), 0.001f)
        assertEquals(0f, com.squartor.reader.computeHeroBottomDockRetreatDim(0f, isLight = false), 0.001f)
        assertEquals(0f, com.squartor.reader.computeHeroBottomDockRetreatDim(0f, isLight = true), 0.001f)
        assertTrue(com.squartor.reader.computeHeroBottomDockRetreatDim(0.08f, isLight = false) in 0.08f..0.16f)
        assertEquals(0.24f, com.squartor.reader.computeHeroBottomDockRetreatDim(0.16f, isLight = false), 0.001f)
        assertEquals(0.10f, com.squartor.reader.computeHeroBottomDockRetreatDim(0.16f, isLight = true), 0.001f)
    }

    @Test
    fun bottomBandLandingVeil_matchesRestOnFrame0AndDissolvesSmoothlyAcrossShelfAndDiscovery() {
        // Frame 0 & unmount parity = 1f; Open dissolves smoothly over ~115ms (0..0.44); Close dims smoothly over 0.52..0
        assertEquals(1f, com.squartor.reader.ui.screens.computeBottomBandLandingVeilBlend(0f, closing = false), 0.001f)
        assertEquals(1f, com.squartor.reader.ui.screens.computeBottomBandLandingVeilBlend(0f, closing = true), 0.001f)
        assertTrue(com.squartor.reader.ui.screens.computeBottomBandLandingVeilBlend(0.22f, closing = false) in 0.45f..0.55f)
        assertEquals(0f, com.squartor.reader.ui.screens.computeBottomBandLandingVeilBlend(0.45f, closing = false), 0.001f)
        assertTrue(com.squartor.reader.ui.screens.computeBottomBandLandingVeilBlend(0.26f, closing = true) in 0.45f..0.55f)
        assertEquals(0f, com.squartor.reader.ui.screens.computeBottomBandLandingVeilBlend(0.55f, closing = true), 0.001f)

        val lightCanvas = androidx.compose.ui.graphics.Color(0xFFF6F5FA)
        val darkCanvas = androidx.compose.ui.graphics.Color(0xFF121318)
        val (dLightCol, dLightPeak, dLightH) = com.squartor.reader.ui.screens.resolveUnifiedBottomDockFadeSpec(
            useShelfSpec = false,
            isLight = true,
            unifiedCanvasBackground = lightCanvas,
        )
        assertEquals(androidx.compose.ui.graphics.Color.White, dLightCol)
        assertEquals(0.44f, dLightPeak, 0.001f)
        assertEquals(84f, dLightH, 0.01f)

        val (sLightCol, sLightPeak, sLightH) = com.squartor.reader.ui.screens.resolveUnifiedBottomDockFadeSpec(
            useShelfSpec = true,
            isLight = true,
            unifiedCanvasBackground = lightCanvas,
        )
        assertEquals(lightCanvas, sLightCol)
        assertEquals(0.44f, sLightPeak, 0.001f)
        assertEquals(84f, sLightH, 0.01f)

        val expectedDarkCoolBlack = androidx.compose.ui.graphics.Color(0xFF0C0C11)
        val (dDarkCol, dDarkPeak, dDarkH) = com.squartor.reader.ui.screens.resolveUnifiedBottomDockFadeSpec(
            useShelfSpec = false,
            isLight = false,
            unifiedCanvasBackground = darkCanvas,
        )
        assertEquals(expectedDarkCoolBlack, dDarkCol)
        assertEquals(0.96f, dDarkPeak, 0.001f)
        assertEquals(188f, dDarkH, 0.01f)

        val (sDarkCol, sDarkPeak, sDarkH) = com.squartor.reader.ui.screens.resolveUnifiedBottomDockFadeSpec(
            useShelfSpec = true,
            isLight = false,
            unifiedCanvasBackground = darkCanvas,
        )
        assertEquals(expectedDarkCoolBlack, sDarkCol)
        assertEquals(0.96f, sDarkPeak, 0.001f)
        assertEquals(188f, sDarkH, 0.01f)

        // Mini-Dock-only subpages (RecentReading, Updates, Single-Source Search):
        // Dark #0C0C11 @ 0.96f across 136dp; Light canvasBg/White @ 0.44f across 72dp.
        val (miniDarkCol, miniDarkPeak, miniDarkH) = com.squartor.reader.ui.screens.resolveUnifiedBottomDockFadeSpec(
            useShelfSpec = true,
            isLight = false,
            unifiedCanvasBackground = darkCanvas,
            miniDockOnly = true,
        )
        assertEquals(expectedDarkCoolBlack, miniDarkCol)
        assertEquals(0.96f, miniDarkPeak, 0.001f)
        assertEquals(136f, miniDarkH, 0.01f)

        val (miniSearchDarkCol, miniSearchDarkPeak, miniSearchDarkH) =
            com.squartor.reader.ui.screens.resolveUnifiedBottomDockFadeSpec(
                useShelfSpec = false,
                isLight = false,
                unifiedCanvasBackground = darkCanvas,
                miniDockOnly = true,
            )
        assertEquals(expectedDarkCoolBlack, miniSearchDarkCol)
        assertEquals(0.96f, miniSearchDarkPeak, 0.001f)
        assertEquals(136f, miniSearchDarkH, 0.01f)

        val (miniShelfLightCol, miniShelfLightPeak, miniShelfLightH) =
            com.squartor.reader.ui.screens.resolveUnifiedBottomDockFadeSpec(
                useShelfSpec = true,
                isLight = true,
                unifiedCanvasBackground = lightCanvas,
                miniDockOnly = true,
            )
        assertEquals(lightCanvas, miniShelfLightCol)
        assertEquals(0.44f, miniShelfLightPeak, 0.001f)
        assertEquals(72f, miniShelfLightH, 0.01f)

        val (miniSearchLightCol, miniSearchLightPeak, miniSearchLightH) =
            com.squartor.reader.ui.screens.resolveUnifiedBottomDockFadeSpec(
                useShelfSpec = false,
                isLight = true,
                unifiedCanvasBackground = lightCanvas,
                miniDockOnly = true,
            )
        assertEquals(androidx.compose.ui.graphics.Color.White, miniSearchLightCol)
        assertEquals(0.44f, miniSearchLightPeak, 0.001f)
        assertEquals(72f, miniSearchLightH, 0.01f)
    }

    @Test
    fun heroBackdropCoverPatchSignature_tracksEmptyAndChangesDeterministically() {
        assertEquals(0L, com.squartor.reader.ui.glass.computeHeroBackdropPatchSignature(emptyList()))
        val dummyImg = object : androidx.compose.ui.graphics.ImageBitmap {
            override val width: Int = 8
            override val height: Int = 8
            override val config: androidx.compose.ui.graphics.ImageBitmapConfig =
                androidx.compose.ui.graphics.ImageBitmapConfig.Argb8888
            override val colorSpace: androidx.compose.ui.graphics.colorspace.ColorSpace =
                androidx.compose.ui.graphics.colorspace.ColorSpaces.Srgb
            override val hasAlpha: Boolean = true
            override fun readPixels(
                buffer: IntArray,
                startX: Int,
                startY: Int,
                width: Int,
                height: Int,
                bufferOffset: Int,
                stride: Int,
            ) = Unit
            override fun prepareToDraw() = Unit
        }
        val p1 = com.squartor.reader.ui.glass.HeroBackdropCoverPatch(
            key = "komiic::101",
            launchId = 1L,
            rectInRoot = androidx.compose.ui.geometry.Rect(44f, 1980f, 360f, 2400f),
            imageBitmap = dummyImg,
            cornerRadiusPx = 30f,
            restingAlpha = 0.70f,
            isOnlineCard = true,
        )
        val sig1 = com.squartor.reader.ui.glass.computeHeroBackdropPatchSignature(listOf(p1))
        assertTrue(sig1 != 0L)
        assertEquals(sig1, com.squartor.reader.ui.glass.computeHeroBackdropPatchSignature(listOf(p1)))
        val sigAlphaChanged = com.squartor.reader.ui.glass.computeHeroBackdropPatchSignature(
            listOf(p1.copy(restingAlpha = 1.0f)),
        )
        assertTrue(sigAlphaChanged != sig1)
        val sigRectChanged = com.squartor.reader.ui.glass.computeHeroBackdropPatchSignature(
            listOf(p1.copy(rectInRoot = androidx.compose.ui.geometry.Rect(380f, 1980f, 696f, 2400f))),
        )
        assertTrue(sigRectChanged != sig1)
    }

    @Test
    fun tab0MiniDockMode_staysHiddenAtFrame0BeforeFlipStarts() {
        // Video 4 regression: tapping Discover right after switching to ReadingNow leaves
        // `flipProgress == 0f` on Frame 0; mode MUST stay `None` until the rising sheet reaches 0.5f.
        assertEquals(
            com.squartor.reader.ui.screens.UnifiedMiniDockMode.None,
            com.squartor.reader.ui.screens.resolveTab0MiniDockMode(
                flipProgress = 0f,
                discoveryVisible = true,
            ),
        )
        assertEquals(
            com.squartor.reader.ui.screens.UnifiedMiniDockMode.None,
            com.squartor.reader.ui.screens.resolveTab0MiniDockMode(
                flipProgress = 0.25f,
                discoveryVisible = true,
            ),
        )
        assertEquals(
            com.squartor.reader.ui.screens.UnifiedMiniDockMode.Discovery,
            com.squartor.reader.ui.screens.resolveTab0MiniDockMode(
                flipProgress = 1f,
                discoveryVisible = true,
            ),
        )
        assertEquals(
            com.squartor.reader.ui.screens.UnifiedMiniDockMode.None,
            com.squartor.reader.ui.screens.resolveTab0MiniDockMode(
                flipProgress = 1f,
                discoveryVisible = false,
            ),
        )
    }

    @Test
    fun discoveryMiniDockAnchorTint_matchesLightPorcelainVeilAndDarkSmokedTint() {
        val ease = 0.25f * 0.5f + 0.75f * 0.25f
        val darkTint = com.squartor.reader.ui.screens.resolveDiscoveryMiniDockAnchorTint(
            isDark = true,
            blurLevel = 0.5f,
        )
        val expectedDarkA = (0.34f + ease * 0.24f).coerceIn(0.32f, 0.56f) * 0.85f
        assertEquals(0x1F / 255f, darkTint.red, 0.005f)
        assertEquals(0x1E / 255f, darkTint.green, 0.005f)
        assertEquals(0x2A / 255f, darkTint.blue, 0.005f)
        assertEquals(expectedDarkA, darkTint.alpha, 0.0005f)

        val lightTint = com.squartor.reader.ui.screens.resolveDiscoveryMiniDockAnchorTint(
            isDark = false,
            blurLevel = 0.5f,
        )
        // Expected composite alpha: 1 - (1 - ease * 0.24 * 0.85) * (1 - 0.28)
        val baseA = (ease * 0.24f) * 0.85f
        val expectedA = 1f - (1f - baseA) * (1f - com.squartor.reader.ui.screens.MINI_DOCK_CLEAN_LIGHT_VEIL_ALPHA)
        assertEquals(expectedA, lightTint.alpha, 0.0005f)
        assertTrue(lightTint.alpha > 0.30f)
    }

    @Test
    fun pagedListAlignment_fillsFull3RowPagesWithoutSentinelEmptySlot() {
        val raw = (1..20).map { "m$it" }
        val listSlice = com.squartor.reader.ui.screens.alignPagedFeedSlice(
            rawItems = raw,
            carryoverIn = emptyList(),
            hasMore = true,
            pageUnit = 3,
            keyOf = { it },
            reserveNextSlot = false,
        )
        // Exact multiple of 3 (18 displayed, 2 carried over -> 6 full 3-row pages, 0 wasted slot!)
        assertEquals(18, listSlice.displayed.size)
        assertEquals(2, listSlice.carryoverOut.size)

        val listPages = com.squartor.reader.ui.screens.buildOnlineVerticalPagedSlots(
            itemCount = listSlice.displayed.size,
            hasNextRemotePage = true,
            slotsPerPage = 3,
            appendNextSlotSentinel = false,
        )
        assertEquals(6, listPages.size)
        assertTrue(listPages.all { it.size == 3 })
        assertTrue(listPages.flatten().none { it == com.squartor.reader.ui.screens.ONLINE_PAGED_NEXT_SLOT_SENTINEL })
    }

    @Test
    fun shelfPagerHandle_resetToFirstPageIncrementsNonceAndClearsTransitState() {
        val handle = com.squartor.reader.ui.screens.ShelfBookGridPagerHandle()
        handle.settledPage = 3
        handle.transitioningFromPage = 2
        handle.isDraggingOrRebounding = true
        handle.dragOffsetState.floatValue = -42f
        val nonceBefore = handle.resetNonce

        handle.resetToFirstPage()
        assertEquals(0, handle.settledPage)
        assertEquals(null, handle.transitioningFromPage)
        assertFalse(handle.isDraggingOrRebounding)
        assertEquals(0f, handle.dragOffsetState.floatValue, 0.001f)
        assertEquals(nonceBefore + 1, handle.resetNonce)

        // Calling again from page 0 still bumps nonce so active controllers snap cleanly
        handle.resetToFirstPage()
        assertEquals(nonceBefore + 2, handle.resetNonce)
    }

    @Test
    fun miniDockNextOrbLayout_keepsPillAndOrbGroupPerfectlyCenteredAcrossFullReveal() {
        val pillW = 220f
        val orbSize = com.squartor.reader.ui.screens.MINI_DOCK_NEXT_ORB_SIZE.value
        val orbGap = com.squartor.reader.ui.screens.MINI_DOCK_NEXT_ORB_GAP.value
        for (r in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val layout = com.squartor.reader.ui.screens.computeMiniDockNextOrbLayout(
                pillWidthDp = pillW,
                orbReveal = r,
                orbSizeDp = orbSize,
                orbGapDp = orbGap,
            )
            val pillLeft = layout.pillShiftXDp - pillW * 0.5f
            val orbRight = layout.orbCenterOffsetXDp + orbSize * 0.5f
            assertEquals("Optical midpoint must stay 0 at reveal=$r", 0f, (pillLeft + orbRight) * 0.5f, 0.001f)
            if (r == 0f) {
                assertEquals("Orb must start concentric with pill right cap at r=0", pillW * 0.5f - orbSize * 0.5f, layout.orbCenterOffsetXDp, 0.001f)
            }
            if (r == 1f) {
                val pillRight = layout.pillShiftXDp + pillW * 0.5f
                val orbLeft = layout.orbCenterOffsetXDp - orbSize * 0.5f
                assertEquals(orbGap, orbLeft - pillRight, 0.001f)
            }
        }
        // Decoupled popover close re-bud: pill stays locked at -26dp while orb buds smoothly from pill's right cap
        val tucked = com.squartor.reader.ui.screens.computeMiniDockNextOrbLayout(
            pillWidthDp = pillW,
            orbReveal = 1f,
            orbSizeDp = orbSize,
            orbGapDp = orbGap,
            orbVisualReveal = 0f,
        )
        assertEquals(-(orbSize + orbGap) * 0.5f, tucked.pillShiftXDp, 0.001f)
        assertEquals(tucked.pillShiftXDp + pillW * 0.5f - orbSize * 0.5f, tucked.orbCenterOffsetXDp, 0.001f)
    }

    @Test
    fun miniDockNextOrb_remainsContinuousAcrossPopoverAndTriggersClickWhenSettled() {
        val palette = sampleLightPalettes().first()
        val style = ReadingStyle()
        val flipHost = com.squartor.reader.ui.screens.HomeSearchFlipHost().apply {
            isSearchFaceState.value = true
            flipProgressState.floatValue = 1f
        }
        val selectedTab = androidx.compose.runtime.mutableIntStateOf(0)
        val isTrans = mutableStateOf(false)
        val fromTab = androidx.compose.runtime.mutableIntStateOf(0)
        val toTab = androidx.compose.runtime.mutableIntStateOf(0)
        val transProg = androidx.compose.runtime.mutableFloatStateOf(0f)
        val hideDock = mutableStateOf(false)
        val showStatsDetail = mutableStateOf(false)
        val showImport = mutableStateOf(false)
        val centerPopoverVis = androidx.compose.runtime.mutableFloatStateOf(1f)
        var nextClicks = 0

        composeRule.setContent {
            CompositionLocalProvider(
                LocalReadingStyle provides style,
                com.squartor.reader.ui.screens.LocalHomeSearchFlipHost provides flipHost,
            ) {
                Box(modifier = Modifier.fillMaxSize().testTag("stageRoot")) {
                    com.squartor.reader.ui.screens.UnifiedFloatingBottomMiniDock(
                        selectedTabState = selectedTab,
                        isTabPagerTransitioningState = isTrans,
                        transitionFromTabState = fromTab,
                        transitionToTabState = toTab,
                        transitionProgressState = transProg,
                        isShelfBatchDockActive = false,
                        hideDockState = hideDock,
                        showStatsDetailState = showStatsDetail,
                        showImportPageState = showImport,
                        readerFullyOpaque = false,
                        appPalette = palette,
                        style = style,
                        backdrop = null,
                        dockBottom = 16.dp,
                        discoveryVisible = true,
                        discoveryPage = 1,
                        discoveryMaxPage = null,
                        discoveryHasNext = true,
                        discoveryShowNextOrb = true,
                        discoveryLoading = false,
                        discoveryCategoryLabel = "全部",
                        discoveryCategoryActive = true,
                        discoveryCategoryIsRanking = false,
                        discoveryLeftVisProvider = { 1f },
                        discoveryCenterVisProvider = { centerPopoverVis.floatValue },
                        onDiscoveryLeftPlaced = {},
                        onDiscoveryCenterPlaced = {},
                        onDiscoveryCategoryClick = {},
                        onDiscoveryPrevPage = {},
                        onDiscoveryNextPage = { nextClicks++ },
                        onDiscoveryPageJumpClick = {},
                        shelfVisible = false,
                        shelfSelectedIndex = 0,
                        onShelfSelectIndex = {},
                        posterCameraFocused = false,
                        posterGranularity = com.squartor.reader.ui.screens.StatsGranularity.Week,
                        onPosterSelectGranularity = {},
                        posterBotIsLightState = null,
                        posterBotLuminanceState = null,
                        annotVisible = false,
                        annotSelectedIndex = 0,
                        onAnnotSelectIndex = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val orbBounds = composeRule.onNodeWithContentDescription("下一页").fetchSemanticsNode().boundsInRoot
        val stageBounds = composeRule.onNodeWithTag("stageRoot").fetchSemanticsNode().boundsInRoot
        val density = composeRule.density
        val expectedOrbCenterX = stageBounds.width * 0.5f + with(density) {
            com.squartor.reader.ui.screens.computeMiniDockNextOrbLayout(
                pillWidthDp = 189f,
                orbReveal = 1f,
            ).orbCenterOffsetXDp.dp.toPx()
        }
        val expectedOrbCenterY = orbBounds.center.y

        // While a Discovery popover is open (centerVis=0f), orb stays continuously mounted in place
        // without vanishing, while clicks are cleanly disabled until the popover closes.
        composeRule.runOnIdle { centerPopoverVis.floatValue = 0f }
        composeRule.waitForIdle()
        val orbDuringPopover = composeRule.onNodeWithContentDescription("下一页").fetchSemanticsNode().boundsInRoot
        assertEquals(orbBounds.center.x, orbDuringPopover.center.x, 1.5f)
        composeRule.onNodeWithTag("stageRoot").performTouchInput {
            click(androidx.compose.ui.geometry.Offset(expectedOrbCenterX, expectedOrbCenterY))
        }
        composeRule.waitForIdle()
        assertEquals("Clicks while popover is open must be ignored", 0, nextClicks)

        // Closing the popover keeps the orb stationary and immediately re-enables next-page clicks.
        composeRule.runOnIdle { centerPopoverVis.floatValue = 1f }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stageRoot").performTouchInput {
            click(androidx.compose.ui.geometry.Offset(expectedOrbCenterX, expectedOrbCenterY))
        }
        composeRule.waitForIdle()
        assertEquals(
            "Tap at visual orb center ($expectedOrbCenterX,$expectedOrbCenterY) should fire onDiscoveryNextPage",
            1,
            nextClicks,
        )
    }

    @Test
    fun miniDockNextOrb_endToEndSwitchComicToLightNovelAndBundledPageAdvancesCleanly() {
        val app = RuntimeEnvironment.getApplication()
        val palette = sampleLightPalettes().first()
        val style = ReadingStyle()
        val sharedChrome = com.squartor.reader.SharedTopChromeHost()
        val flipHost = com.squartor.reader.ui.screens.HomeSearchFlipHost().apply {
            syncExtensionEnabled(comicEnabled = true, novelEnabled = true)
            isSearchFaceState.value = true
            flipProgressState.floatValue = 1f
            setBrowseMode(com.squartor.reader.ui.screens.OnlineBrowseMode.Comic)
            setFeedBrowseFlow(com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.Paged)
        }
        val novelRepo = com.squartor.reader.novel.LegadoSourceRepository.getInstance(app)
        val novelSource = com.squartor.reader.novel.LegadoBookSource(
            bookSourceUrl = "https://coverless.example.invalid",
            bookSourceName = "示例轻小说源",
            exploreUrl = "全部::https://coverless.example.invalid/list?page={{page-1}}",
        )
        val selectedTab = androidx.compose.runtime.mutableIntStateOf(0)
        val isTrans = mutableStateOf(false)
        val fromTab = androidx.compose.runtime.mutableIntStateOf(0)
        val toTab = androidx.compose.runtime.mutableIntStateOf(0)
        val transProg = androidx.compose.runtime.mutableFloatStateOf(0f)
        val hideDock = mutableStateOf(false)
        val showStatsDetail = mutableStateOf(false)
        val showImport = mutableStateOf(false)
        val pageJumpVis = androidx.compose.runtime.mutableFloatStateOf(1f)
        val requestedPages = mutableListOf<Int>()
        lateinit var novelCtrlRef: com.squartor.reader.ui.screens.OnlineLightNovelBrowseController

        composeRule.setContent {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val novelCtrl = androidx.compose.runtime.remember {
                com.squartor.reader.ui.screens.OnlineLightNovelBrowseController(novelRepo, scope, app).apply {
                    activeKinds = listOf(com.squartor.reader.novel.LegadoExploreKind("全部", "https://coverless.example.invalid/list?page={{page-1}}"))
                    selectedKindIdx = 0
                    explorePage = 1
                    exploreBundledEndPage = 1
                    exploreHasMore = true
                    exploreLoading = false
                }
            }
            novelCtrlRef = novelCtrl
            val searchExpandAnim = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
            val recentAnim = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
            val paginationAnim = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
            val focusReq = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
            val browseMode = flipHost.browseModeState.value

            fun goToPage(targetP: Int) {
                requestedPages.add(targetP)
            }

            CompositionLocalProvider(
                LocalReadingStyle provides style,
                com.squartor.reader.LocalSharedTopChromeHost provides sharedChrome,
                com.squartor.reader.ui.screens.LocalHomeSearchFlipHost provides flipHost,
            ) {
                Box(modifier = Modifier.fillMaxSize().testTag("e2eStage")) {
                    OnlineBrowseSecondaryChromeOverlay(
                        topInset = 0.dp,
                        headerBaseTop = 54.dp,
                        canvasBg = palette.background,
                        accentOnGlass = palette.primary,
                        palette = palette,
                        browseMode = browseMode,
                        searchExpanded = false,
                        searchQuery = "",
                        searchHistory = emptyList(),
                        showRecentStrip = false,
                        showPaginationBar = true,
                        searchExpandAnim = searchExpandAnim,
                        recentStripExpandAnim = recentAnim,
                        paginationBarExpandAnim = paginationAnim,
                        searchSlotFullHeightDp = 56.dp,
                        recentStripFullHeightDp = 42.dp,
                        focusRequester = focusReq,
                        effectiveWallBackdrop = null,
                        suspendLocalGlass = false,
                        t2sEnabled = false,
                        activeExploreSource = null,
                        activeTagCategory = null,
                        explorePage = 1,
                        exploreLoadedMaxPage = 1,
                        exploreBundledEndPage = 1,
                        exploreMaxPage = null,
                        exploreHasMore = true,
                        exploreLoading = false,
                        activeNovelSource = novelSource,
                        novelController = novelCtrl,
                        isContinuousScrollFlow = false,
                        continuousTagPage = 1,
                        categoryAnchorVisibilityProvider = { 1f },
                        pageJumpAnchorVisibilityProvider = { pageJumpVis.floatValue },
                        onCategoryAnchorRectPlaced = {},
                        onPageJumpAnchorRectPlaced = {},
                        onSearchQueryChanged = {},
                        onSubmitSearch = {},
                        onRunHistorySearch = {},
                        onClearHistory = {},
                        onCategoryClick = {},
                        onPageJumpClick = {},
                        onGoToPage = ::goToPage,
                    )
                    com.squartor.reader.ui.screens.UnifiedFloatingBottomMiniDock(
                        selectedTabState = selectedTab,
                        isTabPagerTransitioningState = isTrans,
                        transitionFromTabState = fromTab,
                        transitionToTabState = toTab,
                        transitionProgressState = transProg,
                        isShelfBatchDockActive = false,
                        hideDockState = hideDock,
                        showStatsDetailState = showStatsDetail,
                        showImportPageState = showImport,
                        readerFullyOpaque = false,
                        appPalette = palette,
                        style = style,
                        backdrop = null,
                        dockBottom = 16.dp,
                        discoveryVisible = sharedChrome.tab0MiniDockVisible,
                        discoveryPage = sharedChrome.tab0MiniDockPage,
                        discoveryMaxPage = sharedChrome.tab0MiniDockMaxPage,
                        discoveryHasNext = sharedChrome.tab0MiniDockHasNext,
                        discoveryShowNextOrb = sharedChrome.tab0MiniDockShowNextOrb,
                        discoveryLoading = sharedChrome.tab0MiniDockLoading,
                        discoveryCategoryLabel = sharedChrome.tab0MiniDockCategoryLabel,
                        discoveryCategoryActive = sharedChrome.tab0MiniDockCategoryActive,
                        discoveryCategoryIsRanking = sharedChrome.tab0MiniDockCategoryIsRanking,
                        discoveryLeftVisProvider = { sharedChrome.tab0MiniDockLeftVisProvider?.invoke() ?: 1f },
                        discoveryCenterVisProvider = { sharedChrome.tab0MiniDockCenterVisProvider?.invoke() ?: 1f },
                        onDiscoveryLeftPlaced = {},
                        onDiscoveryCenterPlaced = {},
                        onDiscoveryCategoryClick = {},
                        onDiscoveryPrevPage = { sharedChrome.tab0MiniDockOnPrevPage?.invoke() },
                        onDiscoveryNextPage = { sharedChrome.tab0MiniDockOnNextPage?.invoke() },
                        onDiscoveryPageJumpClick = {},
                        shelfVisible = false,
                        shelfSelectedIndex = 0,
                        onShelfSelectIndex = {},
                        posterCameraFocused = false,
                        posterGranularity = com.squartor.reader.ui.screens.StatsGranularity.Week,
                        onPosterSelectGranularity = {},
                        posterBotIsLightState = null,
                        posterBotLuminanceState = null,
                        annotVisible = false,
                        annotSelectedIndex = 0,
                        onAnnotSelectIndex = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Switch Comic -> LightNovel, reach last vertical screen, open/close Page Jump popover, then tap `( › )`
        composeRule.runOnIdle {
            flipHost.setBrowseMode(com.squartor.reader.ui.screens.OnlineBrowseMode.LightNovel)
            sharedChrome.tab0MiniDockShowNextOrb = true
        }
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()
        assertTrue("Mini-dock should be visible in LightNovel mode", sharedChrome.tab0MiniDockVisible)
        assertEquals("全部", sharedChrome.tab0MiniDockCategoryLabel)

        composeRule.runOnIdle { pageJumpVis.floatValue = 0f }
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.runOnIdle { pageJumpVis.floatValue = 1f }
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()

        val orbBounds = composeRule.onNodeWithContentDescription("下一页").fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithTag("e2eStage").performTouchInput {
            click(orbBounds.center)
        }
        composeRule.waitForIdle()
        assertEquals(listOf(2), requestedPages)

        // When Grid3 bundled pages 1..2 together, tapping `( › )` cleanly advances straight to remote page 3
        composeRule.runOnIdle { novelCtrlRef.exploreBundledEndPage = 2 }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("e2eStage").performTouchInput {
            click(orbBounds.center)
        }
        composeRule.waitForIdle()
        assertEquals(listOf(2, 3), requestedPages)
    }

    @Test
    fun pinnedDetailTopHeaderAlpha_hidesBehindTopBarOnTabSettleAndSmoothlyRevealsOnScrollUp() {
        val threshold = 280f
        val fadeDist = 84f
        assertEquals(
            1f,
            com.squartor.reader.ui.screens.computePinnedDetailTopHeaderAlpha(
                hideBehindTopBar = false,
                dividerBottomInRootPx = 100f,
                topVisibleThresholdPx = threshold,
                fadeDistancePx = fadeDist,
            ),
            0.0001f,
        )
        assertEquals(
            0f,
            com.squartor.reader.ui.screens.computePinnedDetailTopHeaderAlpha(
                hideBehindTopBar = true,
                dividerBottomInRootPx = threshold,
                topVisibleThresholdPx = threshold,
                fadeDistancePx = fadeDist,
            ),
            0.0001f,
        )
        assertEquals(
            0f,
            com.squartor.reader.ui.screens.computePinnedDetailTopHeaderAlpha(
                hideBehindTopBar = true,
                dividerBottomInRootPx = threshold + 2f,
                topVisibleThresholdPx = threshold,
                fadeDistancePx = fadeDist,
            ),
            0.0001f,
        )
        val midAlpha = com.squartor.reader.ui.screens.computePinnedDetailTopHeaderAlpha(
            hideBehindTopBar = true,
            dividerBottomInRootPx = threshold + 2f + fadeDist * 0.5f,
            topVisibleThresholdPx = threshold,
            fadeDistancePx = fadeDist,
        )
        assertEquals(0.5f, midAlpha, 0.001f)
        assertEquals(
            1f,
            com.squartor.reader.ui.screens.computePinnedDetailTopHeaderAlpha(
                hideBehindTopBar = true,
                dividerBottomInRootPx = threshold + 2f + fadeDist,
                topVisibleThresholdPx = threshold,
                fadeDistancePx = fadeDist,
            ),
            0.0001f,
        )
    }

    @Test
    fun grid3PagedBundle_extendsOnlySmallCoverGridSourcesAndJumpsPastBundledPages() {
        // 18-item Grid3 Paged page (2 screens) should silently bundle up to 2 extra pages until >= 36 items (4 screens)
        assertTrue(
            com.squartor.reader.ui.screens.shouldExtendGrid3PagedBundle(
                isPagedMode = true,
                isGrid3 = true,
                currentItemCount = 18,
                hasMore = true,
                extraPagesFetched = 0,
            ),
        )
        assertTrue(
            com.squartor.reader.ui.screens.shouldExtendGrid3PagedBundle(
                isPagedMode = true,
                isGrid3 = true,
                currentItemCount = 27,
                hasMore = true,
                extraPagesFetched = 1,
            ),
        )
        // Hard cap of 2 extra fetches prevents over-fetching tiny 10-item sources
        assertFalse(
            com.squartor.reader.ui.screens.shouldExtendGrid3PagedBundle(
                isPagedMode = true,
                isGrid3 = true,
                currentItemCount = 27,
                hasMore = true,
                extraPagesFetched = 2,
            ),
        )
        // Sources already returning >= 36 items incur 0 extra fetches
        assertFalse(
            com.squartor.reader.ui.screens.shouldExtendGrid3PagedBundle(
                isPagedMode = true,
                isGrid3 = true,
                currentItemCount = 36,
                hasMore = true,
                extraPagesFetched = 0,
            ),
        )
        // ListView, Continuous Scroll, and terminal pages (`hasMore = false`) stay untouched
        assertFalse(
            com.squartor.reader.ui.screens.shouldExtendGrid3PagedBundle(
                isPagedMode = true,
                isGrid3 = false,
                currentItemCount = 18,
                hasMore = true,
                extraPagesFetched = 0,
            ),
        )
        assertFalse(
            com.squartor.reader.ui.screens.shouldExtendGrid3PagedBundle(
                isPagedMode = false,
                isGrid3 = true,
                currentItemCount = 18,
                hasMore = true,
                extraPagesFetched = 0,
            ),
        )
        assertFalse(
            com.squartor.reader.ui.screens.shouldExtendGrid3PagedBundle(
                isPagedMode = true,
                isGrid3 = true,
                currentItemCount = 18,
                hasMore = false,
                extraPagesFetched = 0,
            ),
        )
        // Next remote page jumps past bundled remote pages in Paged Mode, stays +1 in Continuous Scroll
        assertEquals(3, com.squartor.reader.ui.screens.resolveNextExploreRemotePage(1, 2, isContinuousScroll = false))
        assertEquals(4, com.squartor.reader.ui.screens.resolveNextExploreRemotePage(1, 3, isContinuousScroll = false))
        assertEquals(2, com.squartor.reader.ui.screens.resolveNextExploreRemotePage(1, 1, isContinuousScroll = false))
        assertEquals(2, com.squartor.reader.ui.screens.resolveNextExploreRemotePage(1, 3, isContinuousScroll = true))
    }

    @Test
    fun formatEditorialMangaChapterLabel_normalizesPureNumericAndPreservesTitledChapters() {
        assertEquals("第 27 话", com.squartor.reader.ui.screens.formatEditorialMangaChapterLabel("27", fallbackIndex = 26))
        assertEquals("第 05 话", com.squartor.reader.ui.screens.formatEditorialMangaChapterLabel(" 05 ", fallbackIndex = 4))
        assertEquals("第1话 初遇", com.squartor.reader.ui.screens.formatEditorialMangaChapterLabel("第1话 初遇", fallbackIndex = 0))
        assertEquals("番外篇", com.squartor.reader.ui.screens.formatEditorialMangaChapterLabel("番外篇", fallbackIndex = 3))
        assertEquals("第 1 话", com.squartor.reader.ui.screens.formatEditorialMangaChapterLabel("   ", fallbackIndex = 0))
    }

    @Test
    fun comicSearchOptions_defaultsAndMultiSelectSerializationMatchVeneraProtocol() {
        val groups = listOf(
            com.squartor.reader.comic.VeneraSearchOptionGroup(
                label = "排序",
                type = "select",
                options = listOf(
                    com.squartor.reader.comic.VeneraSettingOption("dd", "新到旧"),
                    com.squartor.reader.comic.VeneraSettingOption("da", "旧到新"),
                ),
                defaultValue = "dd",
            ),
            com.squartor.reader.comic.VeneraSearchOptionGroup(
                label = "分类",
                type = "dropdown",
                options = listOf(
                    com.squartor.reader.comic.VeneraSettingOption("all", "全部"),
                    com.squartor.reader.comic.VeneraSettingOption("action", "动作"),
                ),
                defaultValue = null,
            ),
            com.squartor.reader.comic.VeneraSearchOptionGroup(
                label = "标签",
                type = "multi-select",
                options = listOf(
                    com.squartor.reader.comic.VeneraSettingOption("tagA", "标签A"),
                    com.squartor.reader.comic.VeneraSettingOption("tagB", "标签B"),
                ),
                defaultValue = "[\"tagA\"]",
            ),
        )
        val defaults = com.squartor.reader.ui.screens.resolveDefaultComicSearchOptions(groups)
        assertEquals(listOf("dd", null, "[\"tagA\"]"), defaults)

        val parsed = com.squartor.reader.ui.screens.parseComicMultiSelectValues("[\"tagA\",\"tagB\"]")
        assertEquals(setOf("tagA", "tagB"), parsed)
        assertEquals(
            "[\"tagA\",\"tagB\"]",
            com.squartor.reader.ui.screens.serializeComicMultiSelectValues(linkedSetOf("tagA", "tagB")),
        )
        assertEquals("[]", com.squartor.reader.ui.screens.serializeComicMultiSelectValues(emptySet()))
    }

    @Test
    fun computeSquarifiedTreemap_conservesTotalAreaWithoutOverlap() {
        val weights = listOf(51f, 30f, 9f, 8f, 6f, 5f, 4f, 3f, 2f, 2f)
        val containerW = 320f
        val containerH = 400f
        val rects = com.squartor.reader.ui.screens.computeSquarifiedTreemap(
            weights = weights,
            width = containerW,
            height = containerH,
        )
        assertEquals(weights.size, rects.size)
        val totalWeight = weights.sum()
        val totalArea = containerW * containerH
        var coveredArea = 0f
        rects.forEach { r ->
            assertTrue("Left bound in range", r.left >= -0.01f)
            assertTrue("Top bound in range", r.top >= -0.01f)
            assertTrue("Right bound in range", r.right <= containerW + 0.01f)
            assertTrue("Bottom bound in range", r.bottom <= containerH + 0.01f)
            assertTrue("Positive width", r.width > 0.5f)
            assertTrue("Positive height", r.height > 0.5f)
            val area = r.width * r.height
            val expectedArea = (weights[r.index] / totalWeight) * totalArea
            assertEquals("Brick ${r.index} area matches proportion", expectedArea, area, expectedArea * 0.02f + 1f)
            coveredArea += area
        }
        assertEquals("Total treemap area conserved 100%", totalArea, coveredArea, 2f)
        // Verify zero pairwise overlap
        for (i in rects.indices) {
            for (j in i + 1 until rects.size) {
                val a = rects[i]
                val b = rects[j]
                val overlapW = minOf(a.right, b.right) - maxOf(a.left, b.left)
                val overlapH = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
                assertTrue("No overlap between brick $i and $j", overlapW <= 0.05f || overlapH <= 0.05f)
            }
        }
    }

    @Test
    fun subpageBottomMiniDockHost_registerReplaceUnregisterAndPushLockstep() {
        val host = com.squartor.reader.ui.screens.SubpageBottomMiniDockHost()
        assertTrue(host.entries.isEmpty())

        val recentV1 = com.squartor.reader.ui.screens.SubpageBottomMiniDockEntry(
            key = "recent_reading",
            presenceProvider = { 1f },
            content = {},
        )
        val updatesV1 = com.squartor.reader.ui.screens.SubpageBottomMiniDockEntry(
            key = "comic_updates",
            presenceProvider = { 0.5f },
            content = {},
        )
        host.register(recentV1)
        host.register(recentV1) // idempotent same-instance register
        host.register(updatesV1)
        assertEquals(2, host.entries.size)
        assertTrue(host.entries[0] === recentV1)
        assertTrue(host.entries[1] === updatesV1)

        // Rapid re-open replaces existing slot by key in-place
        val recentV2 = com.squartor.reader.ui.screens.SubpageBottomMiniDockEntry(
            key = "recent_reading",
            presenceProvider = { 0.75f },
            content = {},
        )
        host.register(recentV2)
        assertEquals(2, host.entries.size)
        assertTrue(host.entries[0] === recentV2)

        // Identity-guarded unregister: stale recentV1 disposal MUST NOT remove recentV2
        host.unregister(recentV1)
        assertEquals(2, host.entries.size)
        assertTrue(host.entries[0] === recentV2)

        // Unregistering live instances removes cleanly
        host.unregister(recentV2)
        assertEquals(1, host.entries.size)
        assertTrue(host.entries[0] === updatesV1)
        host.unregister(updatesV1)
        assertTrue(host.entries.isEmpty())

        // Verify 0.00px horizontal push lockstep with PredictiveBackSubpageHost
        assertEquals(
            1080f,
            com.squartor.reader.ui.components.computeForegroundPushTranslationX(1080f, 0f),
            0.01f,
        )
        assertEquals(
            540f,
            com.squartor.reader.ui.components.computeForegroundPushTranslationX(1080f, 0.5f),
            0.01f,
        )
        assertEquals(
            0f,
            com.squartor.reader.ui.components.computeForegroundPushTranslationX(1080f, 1f),
            0.01f,
        )
    }

    @Test
    fun heroBackdropPatchOverlayHost_tracksFreezeSignatureAndVersionCallbacks() {
        var freezeActive = false
        var sig = 0L
        var recordedCount = 0
        val host = com.squartor.reader.ui.glass.HeroBackdropPatchOverlayHost(
            isFreezeActive = { freezeActive },
            patchSignature = { sig },
            drawPatches = {},
            onBackdropRecorded = { recordedCount++ },
        )
        assertFalse(host.isFreezeActive())
        assertEquals(0L, host.patchSignature())

        freezeActive = true
        sig = 123456789L
        assertTrue(host.isFreezeActive())
        assertEquals(123456789L, host.patchSignature())
        host.onBackdropRecorded()
        assertEquals(1, recordedCount)
    }

    @Test
    fun contactGroupTrimmedBox_preservesZeroPxBackdropAlignmentAtScreenEdges() {
        // ReaderDockBar Row 1 on 1080x2400: group sits at x=18px, width=1044px, shadow pad=44px.
        // Without viewport trimming, rawSampleX = 18 - 44 = -26px gets clamped to 0px -> +26px jump
        // whenever [≡] or [Aa] hides/unhides or hands off from SinglePassAgslPopoverGlassLayer!
        val all3 = com.squartor.reader.ui.glass.computeTrimmedContactGroupBox(
            minX = 0f,
            minY = 42f,
            maxX = 1044f,
            maxY = 204f,
            padPx = 44,
            groupRelX = 18f,
            groupRelY = 2000f,
            rawBackdropW = 1080f,
            rawBackdropH = 2400f,
        )
        val sampleAll3 = com.squartor.reader.ui.glass.computeClampedBackdropSampleOrigin(
            rawSampleX = 18f + all3.left,
            rawSampleY = 2000f + all3.top,
            boxW = all3.width,
            boxH = all3.height,
            backdropW = 1080f,
            backdropH = 2400f,
        )
        assertEquals(18f + all3.left, sampleAll3.x, 0.001f)
        assertEquals(2000f + all3.top, sampleAll3.y, 0.001f)

        // When left [≡] orb hides (minX jumps to 186px), center capsule's backdrop origin still has 0.00px drift
        val tocHidden = com.squartor.reader.ui.glass.computeTrimmedContactGroupBox(
            minX = 186f,
            minY = 42f,
            maxX = 1044f,
            maxY = 204f,
            padPx = 44,
            groupRelX = 18f,
            groupRelY = 2000f,
            rawBackdropW = 1080f,
            rawBackdropH = 2400f,
        )
        val sampleTocHidden = com.squartor.reader.ui.glass.computeClampedBackdropSampleOrigin(
            rawSampleX = 18f + tocHidden.left,
            rawSampleY = 2000f + tocHidden.top,
            boxW = tocHidden.width,
            boxH = tocHidden.height,
            backdropW = 1080f,
            backdropH = 2400f,
        )
        assertEquals(18f + tocHidden.left, sampleTocHidden.x, 0.001f)
        assertEquals(2000f + tocHidden.top, sampleTocHidden.y, 0.001f)
    }

    @Test
    fun updatesListSlot_matchesCompactListShadowAnd8dpCorner() {
        val density = androidx.compose.ui.unit.Density(3f)
        val rect = androidx.compose.ui.geometry.Rect(0f, 0f, 174f, 234f)
        assertEquals(
            with(density) { 8.dp.toPx() },
            com.squartor.reader.HeroMotionSpec.resolveHeroStartCornerPx(
                com.squartor.reader.ui.glass.HeroLandingSlotKind.UpdatesList,
                rect,
                density,
            ),
            0.01f,
        )
        val lightShadow = com.squartor.reader.resolveHeroSlotShadowConfig(
            com.squartor.reader.ui.glass.HeroLandingSlotKind.UpdatesList,
            isLight = true,
            readingNowAmbientColor = Color.Transparent,
        )
        val shelfListLightShadow = com.squartor.reader.resolveHeroSlotShadowConfig(
            com.squartor.reader.ui.glass.HeroLandingSlotKind.ShelfList,
            isLight = true,
            readingNowAmbientColor = Color.Transparent,
        )
        assertEquals(shelfListLightShadow.elevationDp, lightShadow.elevationDp, 0.01f)
        assertEquals(shelfListLightShadow.tint, lightShadow.tint)
    }

    @Test
    fun updatesBookReadSync_requiresRealReaderActivityAndIgnoresDetailOnlyPeek() {
        val baseline = com.squartor.reader.ui.screens.PendingUpdateSyncBaseline(
            bookId = "comic-1",
            baselineLastReadMillis = 10_000L,
            baselineChapterIndex = 19,
            baselinePage = 2,
            baselineProgress = 0.25,
        )
        val unchangedBook = BookEntry(
            id = "comic-1",
            title = "Test Comic",
            author = "Author",
            format = BookFormat.webComic,
            bookDir = "/tmp/comic-1",
            sourcePath = "/tmp/comic-1/source",
            importedAtMillis = 1_000L,
            chapters = emptyList(),
            currentChapterIndex = 19,
            currentPage = 2,
            progress = 0.25,
            lastReadAtMillis = 10_000L,
        )
        // 1. Detail-only peek (never opened Reader): MUST NOT mark as read/synced!
        assertFalse(
            com.squartor.reader.ui.screens.hasUpdatesBookEarnedReadActivity(
                baseline = baseline,
                sawReaderOpen = false,
                liveBook = unchangedBook,
                pendingChapterIndex = null,
                hasEarnedTimestampAdvance = false,
            ),
        )
        // 2. Accidental Reader open (<3s dwell, 0 page turns, same chapter): MUST NOT mark as read!
        assertFalse(
            com.squartor.reader.ui.screens.hasUpdatesBookEarnedReadActivity(
                baseline = baseline,
                sawReaderOpen = true,
                liveBook = unchangedBook,
                pendingChapterIndex = 19,
                hasEarnedTimestampAdvance = false,
            ),
        )
        // 3. Earned 3s+ reading dwell in Reader: MUST mark synced!
        assertTrue(
            com.squartor.reader.ui.screens.hasUpdatesBookEarnedReadActivity(
                baseline = baseline,
                sawReaderOpen = true,
                liveBook = unchangedBook,
                pendingChapterIndex = null,
                hasEarnedTimestampAdvance = true,
            ),
        )
        // 4. Switched to a new chapter from Detail / Reader: MUST mark synced!
        assertTrue(
            com.squartor.reader.ui.screens.hasUpdatesBookEarnedReadActivity(
                baseline = baseline,
                sawReaderOpen = true,
                liveBook = unchangedBook,
                pendingChapterIndex = 20,
                hasEarnedTimestampAdvance = false,
            ),
        )
        // 5. Turned page inside Reader: MUST mark synced!
        assertTrue(
            com.squartor.reader.ui.screens.hasUpdatesBookEarnedReadActivity(
                baseline = baseline,
                sawReaderOpen = true,
                liveBook = unchangedBook.copy(currentPage = 3),
                pendingChapterIndex = null,
                hasEarnedTimestampAdvance = false,
            ),
        )
    }

    @Test
    fun shouldRestoreStatusBarsAfterReader_restoresWhenReaderExitsToAnySubpage() {
        assertFalse(com.squartor.reader.shouldRestoreStatusBarsAfterReader(activeReaderBookId = "b1", retainedReaderBookId = "b1"))
        assertFalse(com.squartor.reader.shouldRestoreStatusBarsAfterReader(activeReaderBookId = null, retainedReaderBookId = "b1"))
        assertTrue(com.squartor.reader.shouldRestoreStatusBarsAfterReader(activeReaderBookId = null, retainedReaderBookId = null))
    }

    @Test
    fun heroAndZoomCloseVisibilityThresholds_areSubPixelAndUnified() {
        assertEquals(0.0005f, com.squartor.reader.HeroMotionSpec.CLOSE_COVER_AXIS_VISIBILITY_THRESHOLD, 1e-6f)
        assertEquals(
            0.0005f,
            com.squartor.reader.ui.screens.Ios26ZoomSpec.popCloseSpringSpec().visibilityThreshold ?: -1f,
            1e-6f,
        )
    }

    @Test
    fun onlineBrowseCoverCards_measureUnclippedBoundsBeforePressScaleLayer() {
        val candidates = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader/ui/screens"),
            java.io.File("app/src/main/kotlin/com/squartor/reader/ui/screens"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader/ui/screens"),
        )
        val screensDir = candidates.first { it.isDirectory }
        for ((fileName, expectedSites) in listOf("OnlineBrowseCards.kt" to 2, "OnlineBrowseListRows.kt" to 2)) {
            val content = java.io.File(screensDir, fileName).readText()
            val callSites = Regex("""coords\.unclippedVisibleBoundsInRoot\(\)""").findAll(content).toList()
            assertTrue("$fileName must have >= $expectedSites cover bounds call sites", callSites.size >= expectedSites)
            for (site in callSites) {
                val idx = site.range.first
                val windowBefore = content.substring((idx - 350).coerceAtLeast(0), idx)
                val windowAfter = content.substring(idx, (idx + 1200).coerceAtMost(content.length))
                assertFalse(
                    "$fileName@$idx must NOT measure bounds inside a press-scaled graphicsLayer",
                    windowBefore.contains("scaleX ="),
                )
                assertTrue(
                    "$fileName@$idx must apply press-scale graphicsLayer AFTER onGloballyPositioned",
                    windowAfter.contains(".graphicsLayer {"),
                )
            }
        }
    }

    @Test
    fun annotationsZoomModals_enforceSystemEdgeReserveAndInterruptibleBookZoom() {
        val candidates = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader/ui/screens"),
            java.io.File("app/src/main/kotlin/com/squartor/reader/ui/screens"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader/ui/screens"),
        )
        val screensDir = candidates.first { it.isDirectory }
        val bookZoom = java.io.File(screensDir, "StatsAnnotationsZoomModal.kt").readText()
        val itemZoom = java.io.File(screensDir, "StatsAnnotationsItemZoomModal.kt").readText()
        assertTrue(
            "BookZoomModal must key LaunchedEffect on (visible, activeGroup.book.id) and reconcile interruptedDeparture",
            bookZoom.contains("LaunchedEffect(visible, activeGroup.book.id)") &&
                bookZoom.contains("val interruptedDeparture = activeDeparture"),
        )
        assertTrue(
            "BookZoomModal must enforce SYSTEM_EDGE_RESERVE_DP before locking BackSwipe",
            bookZoom.contains("SYSTEM_EDGE_RESERVE_DP") && bookZoom.contains("!inSystemEdge"),
        )
        assertTrue(
            "ItemZoomModal must enforce SYSTEM_EDGE_RESERVE_DP before locking BackSwipe",
            itemZoom.contains("SYSTEM_EDGE_RESERVE_DP") && itemZoom.contains("!inSystemEdge"),
        )
    }
}
