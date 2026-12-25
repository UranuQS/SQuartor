package com.squartor.reader.ui

import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.getVelocityFromNanos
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
import androidx.compose.ui.graphics.luminance
import com.squartor.reader.ui.glass.applyDualFace3DFlipTransform
import com.squartor.reader.ui.glass.performGlasmioFirstFrameFling
import com.squartor.reader.ui.screens.hasUnseenUpdate
import com.squartor.reader.ui.screens.updateWatermarkCount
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
    fun unifiedBottomDockRetreat_sharesCanonicalAnnotationsSpringCurveAcrossAllScreens() {
        assertEquals(1f, com.squartor.reader.computeUnifiedBottomDockRetreatAlpha(0f), 0.001f)
        assertEquals(1f, com.squartor.reader.computeUnifiedBottomDockRetreatAlpha(0.78f), 0.001f)
        assertTrue(com.squartor.reader.computeUnifiedBottomDockRetreatAlpha(0.88f) in 0.4f..0.6f)
        assertEquals(0f, com.squartor.reader.computeUnifiedBottomDockRetreatAlpha(0.98f), 0.001f)
        assertEquals(0f, com.squartor.reader.computeUnifiedBottomDockRetreatAlpha(1f), 0.001f)
        assertEquals(0f, com.squartor.reader.computeUnifiedBottomDockRetreatDim(0f, isLight = true), 0.001f)
        assertEquals(0f, com.squartor.reader.computeUnifiedBottomDockRetreatDim(0f, isLight = false), 0.001f)
        assertEquals(0.08f, com.squartor.reader.computeUnifiedBottomDockRetreatDim(1f, isLight = true), 0.001f)
        assertEquals(0.20f, com.squartor.reader.computeUnifiedBottomDockRetreatDim(1f, isLight = false), 0.001f)
        assertEquals(1.0f, com.squartor.reader.ui.theme.SquartorMotion.DockRetreatOpenDamping, 0.001f)
        assertEquals(420f, com.squartor.reader.ui.theme.SquartorMotion.DockRetreatOpenStiffness, 0.001f)
        assertEquals(0.92f, com.squartor.reader.ui.theme.SquartorMotion.DockRetreatCloseDamping, 0.001f)
        assertEquals(220f, com.squartor.reader.ui.theme.SquartorMotion.DockRetreatCloseStiffness, 0.001f)
        assertEquals(0.62f, com.squartor.reader.ui.theme.SquartorMotion.DockRetreatRiseDepthThreshold, 0.001f)
        assertEquals(
            com.squartor.reader.ui.theme.SquartorMotion.DockRetreatCloseStiffness,
            com.squartor.reader.ANNOT_ZOOM_DOCK_RETREAT_CLOSE_STIFFNESS,
            0.001f,
        )
        assertEquals(
            com.squartor.reader.ui.theme.SquartorMotion.DockRetreatCloseDamping,
            com.squartor.reader.ANNOT_ZOOM_DOCK_RETREAT_CLOSE_DAMPING,
            0.001f,
        )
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
        // Tab 0 Discovery (Light Mode, with Mini-Dock): Vitro Strength 0.855f across 164dp (barTop + 46dp Reach).
        val (dLightCol, dLightPeak, dLightH) = com.squartor.reader.ui.screens.resolveUnifiedBottomDockFadeSpec(
            useShelfSpec = false,
            isLight = true,
            unifiedCanvasBackground = lightCanvas,
        )
        assertEquals(androidx.compose.ui.graphics.Color.White, dLightCol)
        assertEquals(0.855f, dLightPeak, 0.001f)
        assertEquals(164f, dLightH, 0.01f)

        // Tab 1 Shelf at top (Light Mode, Main Dock only): Vitro Strength 0.855f across 116dp.
        val (sLightCol, sLightPeak, sLightH) = com.squartor.reader.ui.screens.resolveUnifiedBottomDockFadeSpec(
            useShelfSpec = true,
            isLight = true,
            unifiedCanvasBackground = lightCanvas,
        )
        assertEquals(lightCanvas, sLightCol)
        assertEquals(0.855f, sLightPeak, 0.001f)
        assertEquals(116f, sLightH, 0.01f)

        // Tab 1 Shelf scrolled down (Light Mode, Main Dock + Mini-Dock): smoothly expands to 164dp.
        val (sMiniLightCol, sMiniLightPeak, sMiniLightH) = com.squartor.reader.ui.screens.resolveUnifiedBottomDockFadeSpec(
            useShelfSpec = true,
            isLight = true,
            unifiedCanvasBackground = lightCanvas,
            hasMiniDock = true,
        )
        assertEquals(lightCanvas, sMiniLightCol)
        assertEquals(0.855f, sMiniLightPeak, 0.001f)
        assertEquals(164f, sMiniLightH, 0.01f)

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
        // Dark #0C0C11 @ 0.96f across 136dp; Light canvasBg/White @ 0.855f across 96dp.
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
        assertEquals(0.855f, miniShelfLightPeak, 0.001f)
        assertEquals(96f, miniShelfLightH, 0.01f)

        val (miniSearchLightCol, miniSearchLightPeak, miniSearchLightH) =
            com.squartor.reader.ui.screens.resolveUnifiedBottomDockFadeSpec(
                useShelfSpec = false,
                isLight = true,
                unifiedCanvasBackground = lightCanvas,
                miniDockOnly = true,
            )
        assertEquals(androidx.compose.ui.graphics.Color.White, miniSearchLightCol)
        assertEquals(0.855f, miniSearchLightPeak, 0.001f)
        assertEquals(96f, miniSearchLightH, 0.01f)

        // Vitro 0.1.0 hardware-calibrated Light Mode Glass.Regular baseline parity
        assertEquals(0.50f, com.squartor.reader.ui.glass.ios27LightGlassBrightness(0.5f), 0.0005f)
        assertEquals(1.10f, com.squartor.reader.ui.glass.IOS27_LIGHT_GLASS_SATURATION, 0.0005f)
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
        // Expected composite alpha matches Main Dock 1:1 (MINI_DOCK_CLEAN_LIGHT_VEIL_ALPHA == 0f)
        val baseA = (ease * 0.24f) * 0.85f
        val expectedA = 1f - (1f - baseA) * (1f - com.squartor.reader.ui.screens.MINI_DOCK_CLEAN_LIGHT_VEIL_ALPHA)
        assertEquals(expectedA, lightTint.alpha, 0.004f)
        assertEquals(0f, com.squartor.reader.ui.screens.MINI_DOCK_CLEAN_LIGHT_VEIL_ALPHA, 0.0001f)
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

    @Test
    fun mergeSeriesPreview_keepsAllSelectedSeriesAndStandaloneBlocksWithoutTruncatingAtThree() {
        fun sampleBook(id: String, title: String) = com.squartor.reader.model.BookEntry(
            id = id,
            title = title,
            author = "作者",
            format = com.squartor.reader.model.BookFormat.epub,
            bookDir = "/tmp",
            sourcePath = "/tmp/$id.epub",
            importedAtMillis = 1_000L,
            chapters = emptyList(),
        )
        val b1 = sampleBook("single-1", "玩乐关系 第三卷")
        val s1 = sampleBook("series-1", "安达与岛村 第一卷")
        val s2 = sampleBook("series-2", "安达与岛村 第四卷")
        val s3 = sampleBook("series-3", "安达与岛村 第五卷")
        val b2 = sampleBook("single-2", "别当欧尼酱了！")
        val b3 = sampleBook("single-3", "温水佳树和哥哥的新婚夜")
        val b4 = sampleBook("single-4", "败犬女主太多了！")
        val allBooks = listOf(b3, s1, s2, s3, b1, b2, b4)
        val blocks = listOf(
            com.squartor.reader.model.ShelfBookBlock("k1", b1.title, b1.author, listOf(b1)),
            com.squartor.reader.model.ShelfBookBlock("ks", "安达与岛村", s1.author, listOf(s1, s2, s3)),
            com.squartor.reader.model.ShelfBookBlock("k2", b2.title, b2.author, listOf(b2)),
            com.squartor.reader.model.ShelfBookBlock("k3", b3.title, b3.author, listOf(b3)),
            com.squartor.reader.model.ShelfBookBlock("k4", b4.title, b4.author, listOf(b4)),
        )
        val selectedIds = setOf(b1.id, s1.id, s2.id, s3.id, b2.id, b3.id, b4.id)
        val items = com.squartor.reader.ui.screens.resolveMergeSeriesPreviewItems(
            selectedBookIds = selectedIds,
            displayBlocks = blocks,
            allBooks = allBooks,
        )
        assertEquals(5, items.size)
        assertEquals(listOf("k1", "ks", "k2", "k3", "k4"), items.map { it.key })
        assertFalse(items[0].isSeries)
        assertTrue(items[1].isSeries)
        assertEquals(3, items[1].selectedVolumeCount)
        assertEquals(s1.id, items[1].leadBook.id)
        assertEquals("安达与岛村", com.squartor.reader.ui.screens.resolveDefaultMergeSeriesName(items))
        assertEquals(
            "已选 5 项（共 7 本）· 归入同一系列",
            com.squartor.reader.ui.screens.resolveMergeSeriesSubtitle(items.size, selectedIds.size),
        )
        assertEquals(
            "已选 3 本 · 归入同一系列",
            com.squartor.reader.ui.screens.resolveMergeSeriesSubtitle(3, 3),
        )
    }

    @Test
    fun detailFloatingChrome_staysMountedDuringPredictiveBackCancelSoCapsulesFadeBackSmoothly() {
        assertTrue(
            "Floating capsules must stay mounted at alpha=0 while predictive back is active so detailPredictiveFreezeLayer keeps their RenderNodes for cancel fade-in",
            com.squartor.reader.ui.screens.shouldMountDetailFloatingChrome(
                floatingChromeVis = 0f,
                isPredictiveBackActive = true,
                isClosing = false,
                scrollChromeWantedWithoutHero = true,
            ),
        )
        assertFalse(
            "Idle hidden capsules must unmount cleanly once predictive back ends",
            com.squartor.reader.ui.screens.shouldMountDetailFloatingChrome(
                floatingChromeVis = 0f,
                isPredictiveBackActive = false,
                isClosing = false,
                scrollChromeWantedWithoutHero = true,
            ),
        )
        assertFalse(
            "Capsules must not stay force-mounted while closing",
            com.squartor.reader.ui.screens.shouldMountDetailFloatingChrome(
                floatingChromeVis = 0f,
                isPredictiveBackActive = true,
                isClosing = true,
                scrollChromeWantedWithoutHero = true,
            ),
        )
        assertFalse(
            "At top of detail page where scroll chrome is not wanted, alpha=0 remains unmounted",
            com.squartor.reader.ui.screens.shouldMountDetailFloatingChrome(
                floatingChromeVis = 0f,
                isPredictiveBackActive = true,
                isClosing = false,
                scrollChromeWantedWithoutHero = false,
            ),
        )
    }

    @Test
    fun annotationsDeleteModal_dissolvesFullyBeforeMutatingAndWallAvoidsDuplicateClusterFadeOut() {
        val candidates = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader/ui/screens"),
            java.io.File("app/src/main/kotlin/com/squartor/reader/ui/screens"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader/ui/screens"),
        )
        val screensDir = candidates.first { it.isDirectory }
        val itemZoom = java.io.File(screensDir, "StatsAnnotationsItemZoomModal.kt").readText()
        val wall = java.io.File(screensDir, "StatsAnnotationsWall.kt").readText()
        assertFalse(
            "ItemZoomModal must NOT dispatch onDeleteItem halfway through dissolve (causes mid-flight hard cut & wall ghosting)",
            itemZoom.contains("p >= 0.45f"),
        )
        assertTrue(
            "Wall Bento rows must disable fadeOutSpec/fadeInSpec so repacked surviving cards never render twice in two columns",
            wall.contains("fadeInSpec = null,") && wall.contains("fadeOutSpec = null,"),
        )
    }

    @Test
    fun mangaEnhanceGpuCache_andLazyDirectMangaScrollItem_guardVramAndKeepIndexParity() {
        assertTrue(com.squartor.reader.ui.reader.shouldCacheEnhancedMangaLayer(1080, 1540))
        assertTrue(com.squartor.reader.ui.reader.shouldCacheEnhancedMangaLayer(1080, 2400))
        assertTrue(com.squartor.reader.ui.reader.shouldCacheEnhancedMangaLayer(1440, 2560))
        assertFalse(
            "Giant webtoon strips >3200px tall must bypass full-strip FBO caching",
            com.squartor.reader.ui.reader.shouldCacheEnhancedMangaLayer(1080, 8000),
        )
        assertFalse(com.squartor.reader.ui.reader.shouldCacheEnhancedMangaLayer(0, 1200))
        assertFalse(com.squartor.reader.ui.reader.shouldCacheEnhancedMangaLayer(1080, -1))

        val heights = HashMap<Int, Int>()
        val placeholder = com.squartor.reader.ui.reader.buildSingleDirectMangaScrollStreamItem(
            chapterIndex = 3,
            pages = null,
            isChapterPaginated = false,
            contentWidthPx = 1080,
            contentHeightPx = 2400,
            density = 3f,
            defaultAspect = 0.72f,
            cachedChapterHeights = heights,
        )
        assertEquals("scroll-ch-3-p-0", placeholder.key)
        assertTrue(placeholder is com.squartor.reader.ui.reader.ScrollStreamItem.MangaPlaceholder)
        assertEquals(1500, (placeholder as com.squartor.reader.ui.reader.ScrollStreamItem.MangaPlaceholder).naturalHeightPx)

        val imgPage = com.squartor.reader.ui.reader.ComposedPage(
            chapterIndex = 3,
            chapterTitle = "第 4 页",
            pageIndex = 0,
            totalPagesInChapter = 1,
            elements = listOf(
                com.squartor.reader.ui.reader.PageElement.ImageSlice(
                    yOffset = 0f,
                    height = 1000f,
                    imageSrc = "sq-cbz://sample/p3.jpg",
                    startCharOffset = 0,
                    endCharOffset = 1,
                ),
            ),
            plainSnippet = "",
            startCharOffset = 0,
            endCharOffset = 1,
        )
        var learned = 0f
        val block = com.squartor.reader.ui.reader.buildSingleDirectMangaScrollStreamItem(
            chapterIndex = 3,
            pages = listOf(imgPage),
            isChapterPaginated = true,
            contentWidthPx = 1080,
            contentHeightPx = 2400,
            density = 3f,
            defaultAspect = 0.72f,
            cachedChapterHeights = heights,
            aspectRatioProvider = { 0.75f },
            onLearnedAspect = { learned = it },
        )
        assertTrue(block is com.squartor.reader.ui.reader.ScrollStreamItem.PageBlock)
        assertEquals("scroll-ch-3-p-0", block.key)
        assertEquals(1440, (block as com.squartor.reader.ui.reader.ScrollStreamItem.PageBlock).naturalHeightPx)
        assertEquals(1440, heights[3])
        // When custom aspectRatioProvider is supplied, onLearnedAspect is not invoked; defaults stay clean.
        assertEquals(0f, learned, 0.001f)
    }

    @Test
    fun mangaSuperRes_usesOffThreadPreBakedBitmapWithoutLiveRenderEffectAndAnnotationsWallHasFlipReflow() {
        assertEquals(
            "sq-cbz://vol1/p1.jpg#performance#1120x1600",
            com.squartor.reader.ui.reader.buildEnhancedMangaCacheKey(
                sourceKey = "sq-cbz://vol1/p1.jpg",
                preset = com.squartor.reader.ui.reader.MangaEnhancePreset.Performance,
                widthPx = 1120,
                heightPx = 1600,
            ),
        )
        val candidates = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader/ui"),
            java.io.File("app/src/main/kotlin/com/squartor/reader/ui"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader/ui"),
        )
        val uiDir = candidates.first { it.isDirectory }
        val mangaLayers = java.io.File(uiDir, "reader/ReaderMangaAndImageLayers.kt").readText()
        val spreadLayer = java.io.File(uiDir, "reader/ReaderImageViewerLayer.kt").readText()
        val pdfViewport = java.io.File(uiDir, "reader/PdfReaderViewport.kt").readText()
        assertTrue(
            "Manga reader pages must consume off-thread pre-baked rememberEnhancedMangaBitmap",
            mangaLayers.contains("rememberEnhancedMangaBitmap(") &&
                spreadLayer.contains("rememberEnhancedMangaBitmap(") &&
                pdfViewport.contains("rememberEnhancedMangaBitmap("),
        )
        assertFalse(
            "Manga reader pages must NOT attach live RenderEffect mangaRealtimeEnhance during 144Hz swipes/scrolls",
            mangaLayers.contains(".mangaRealtimeEnhance(") ||
                spreadLayer.contains(".mangaRealtimeEnhance(") ||
                pdfViewport.contains(".mangaRealtimeEnhance("),
        )
        val annotWall = java.io.File(uiDir, "screens/StatsAnnotationsWall.kt").readText()
        val annotCards = java.io.File(uiDir, "screens/StatsAnnotationsScrapbookCards.kt").readText()
        assertTrue(
            "Annotations wall must capture pre-delete FLIP origins and smoothly glide surviving cards across Bento row repacks",
            annotWall.contains("capturePreDeleteFlipSnapshot()") &&
                annotCards.contains("consumeFlipOrigin"),
        )
    }

    @Test
    fun singleGlassWorldSpaceSampleOrigin_keepsHorizontalSlideUnclampedToAvoidEdgeCutoffAndCoverBleed() {
        // Wide search capsule sliding right during predictive back (rawSampleX = 485px > maxX = 96px):
        // must preserve exact world-space X = 485f instead of clamping back to 96f.
        val slidRight = com.squartor.reader.ui.glass.resolveSingleGlassWorldSpaceSampleOrigin(
            rawSampleX = 485f,
            rawSampleY = 260f,
            boxH = 132,
            backdropH = 2400f,
            liveSlideActive = false,
        )
        assertEquals(485f, slidRight.x, 0.001f)
        assertEquals(260f, slidRight.y, 0.001f)

        val slidLeft = com.squartor.reader.ui.glass.resolveSingleGlassWorldSpaceSampleOrigin(
            rawSampleX = -320f,
            rawSampleY = 2500f,
            boxH = 132,
            backdropH = 2400f,
            liveSlideActive = false,
        )
        assertEquals(-320f, slidLeft.x, 0.001f)
        assertEquals(2268f, slidLeft.y, 0.001f)

        val liveVertical = com.squartor.reader.ui.glass.resolveSingleGlassWorldSpaceSampleOrigin(
            rawSampleX = 485f,
            rawSampleY = 2500f,
            boxH = 132,
            backdropH = 2400f,
            liveSlideActive = true,
        )
        assertEquals(485f, liveVertical.x, 0.001f)
        assertEquals(2500f, liveVertical.y, 0.001f)
    }

    @Test
    fun onlineSearchPredictiveBack_neverReboundsAfterCommitSelfCancellation() {
        // Genuine user cancel while layer is still open -> must rebound smoothly to 1.0f.
        assertTrue(
            com.squartor.reader.ui.screens.shouldReboundPredictiveBackOnCancellation(
                committed = false,
                alreadyCommitting = false,
                layerStillActive = true,
            ),
        )
        // Commit flipped `enabled` to false and cancelled the handler coroutine -> MUST NOT rebound!
        assertFalse(
            com.squartor.reader.ui.screens.shouldReboundPredictiveBackOnCancellation(
                committed = true,
                alreadyCommitting = false,
                layerStillActive = true,
            ),
        )
        assertFalse(
            com.squartor.reader.ui.screens.shouldReboundPredictiveBackOnCancellation(
                committed = false,
                alreadyCommitting = true,
                layerStillActive = true,
            ),
        )
        // Layer already closed externally (e.g. mode switch / tap back) -> MUST NOT rebound!
        assertFalse(
            com.squartor.reader.ui.screens.shouldReboundPredictiveBackOnCancellation(
                committed = false,
                alreadyCommitting = false,
                layerStillActive = false,
            ),
        )

        val searchFaceSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/screens/ReadingNowOnlineComicSearchFace.kt",
        ).readText()
        assertTrue(
            "Both online search PredictiveBackHandlers must run commit glides on parent scope via dedicated commit jobs",
            searchFaceSrc.contains("searchBackCommitJob = scope.launch") &&
                searchFaceSrc.contains("singleSearchBackCommitJob = scope.launch") &&
                searchFaceSrc.contains("shouldReboundPredictiveBackOnCancellation("),
        )
    }

    @Test
    fun settingsSubPageScaffold_paintsOpaqueCanvasInsideRecordedBackdropAndHomeUsesMonochromeBento() {
        val scaffoldSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/screens/SettingsBentoAndScaffold.kt",
        ).readText()
        val backdropIdx = scaffoldSrc.indexOf("Modifier.subpageGlassSceneBackdrop(")
        val boxOpenIdx = if (backdropIdx >= 0) scaffoldSrc.indexOf(") {", backdropIdx) else -1
        val afterBackdropSnippet = if (backdropIdx >= 0 && boxOpenIdx > backdropIdx) {
            scaffoldSrc.substring(backdropIdx, boxOpenIdx)
        } else {
            ""
        }
        assertTrue(
            "SubPageScaffold must paint opaque canvasBg INSIDE the subpageGlassSceneBackdrop recorded Box so top-left < orb refracts #FFFFFF/#000000 instead of transparent muddy gray",
            backdropIdx >= 0 && afterBackdropSnippet.contains(".background(canvasBg)"),
        )

        val homeSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/screens/SettingsMainCatalog.kt",
        ).readText()
        assertFalse(
            "Settings home must NOT use multi-color rainbow SettingsColorSquircleBadge or flashy Bento widgets",
            homeSrc.contains("SettingsColorSquircleBadge") ||
                homeSrc.contains("SettingsPorcelainBentoCard") ||
                homeSrc.contains("SettingsMiniStorageRibbon") ||
                homeSrc.contains("SettingsNeutralIconBadge"),
        )
        assertTrue(
            "Settings home must use native iOS 26 inset grouped cards (SettingsTonalSection + SettingsRowDivider)",
            homeSrc.contains("SettingsTonalSection(") &&
                homeSrc.contains("SettingsRowDivider("),
        )
        assertTrue(
            "SettingsTonalGroupCard must use light-only PrebakedOuterShadow porcelain float via settingsPorcelainCardShadow",
            scaffoldSrc.contains("settingsPorcelainCardShadow(") &&
                scaffoldSrc.contains("PrebakedOuterShadow.draw("),
        )
        assertEquals(
            "Settings L0-Grouped Light canvas must use pure #FFFFFF unified with all main tabs",
            androidx.compose.ui.graphics.Color(0xFFFFFFFF),
            com.squartor.reader.ui.theme.SquartorSurfaces.GroupedCanvasLight,
        )
        assertEquals(
            "Settings L1 Light porcelain floating card surface must use pure #FFFFFF over pure white canvas",
            androidx.compose.ui.graphics.Color(0xFFFFFFFF),
            com.squartor.reader.ui.theme.SquartorSurfaces.TonalCardLight,
        )
        assertEquals(
            "Settings L1 Dark grouped card surface must match Annotations Wall #17181E cool-obsidian",
            androidx.compose.ui.graphics.Color(0xFF17181E),
            com.squartor.reader.ui.theme.SquartorSurfaces.TonalCardDark,
        )
        assertEquals(
            "Settings L1 Inset Grouped card radius must match native iOS 26 26.dp",
            26.dp,
            com.squartor.reader.ui.theme.SquartorRadius.SettingsGroup,
        )
        assertFalse(
            "Settings home must NOT keep duplicate 3-way brightness bar or radial gradient wash",
            homeSrc.contains("SettingsBrightnessQuickSegment") ||
                homeSrc.contains("radialGradient"),
        )

        val sliderSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/glass/LiquidGlassCards.kt",
        ).readText()
        assertTrue(
            "Ios27PrecisionSlider must disable rainbow chromaticAberration, paint opaque fallback surface when parentKyantBackdrop is null, and use PrebakedOuterShadow without rest stroke",
            sliderSrc.contains("chromaticAberration = false") &&
                (sliderSrc.contains("if (parentKyantBackdrop == null)") ||
                    sliderSrc.contains("if (latestParentKyantBackdrop == null)")) &&
                sliderSrc.contains("PrebakedOuterShadow.draw("),
        )
    }

    @Test
    fun customUiFontFamily_infersMultiWeightSlotsAndDetectsVariableWeightAxis() {
        // PingFang SC 6-weight set maps cleanly to 6 distinct FontWeight slots (100..600)
        val pfNames = listOf(
            "PingFangSC-Ultralight.ttf",
            "PingFangSC-Thin.ttf",
            "PingFangSC-Light.ttf",
            "PingFangSC-Regular.ttf",
            "PingFangSC-Medium.ttf",
            "PingFangSC-Semibold.ttf",
        )
        val hasUltra = pfNames.any { com.squartor.reader.ui.theme.fileNameHasUltralightToken(it) }
        assertTrue(hasUltra)
        assertEquals(
            androidx.compose.ui.text.font.FontWeight.Thin,
            com.squartor.reader.ui.theme.inferUiFontWeightFromName("PingFangSC-Ultralight.ttf", hasUltralightSibling = hasUltra),
        )
        assertEquals(
            androidx.compose.ui.text.font.FontWeight.ExtraLight,
            com.squartor.reader.ui.theme.inferUiFontWeightFromName("PingFangSC-Thin.ttf", hasUltralightSibling = hasUltra),
        )
        assertEquals(
            androidx.compose.ui.text.font.FontWeight.Light,
            com.squartor.reader.ui.theme.inferUiFontWeightFromName("PingFangSC-Light.ttf", hasUltralightSibling = hasUltra),
        )
        assertEquals(
            androidx.compose.ui.text.font.FontWeight.Normal,
            com.squartor.reader.ui.theme.inferUiFontWeightFromName("PingFangSC-Regular.ttf", hasUltralightSibling = hasUltra),
        )
        assertEquals(
            androidx.compose.ui.text.font.FontWeight.Medium,
            com.squartor.reader.ui.theme.inferUiFontWeightFromName("PingFangSC-Medium.ttf", hasUltralightSibling = hasUltra),
        )
        assertEquals(
            androidx.compose.ui.text.font.FontWeight.SemiBold,
            com.squartor.reader.ui.theme.inferUiFontWeightFromName("PingFangSC-Semibold.ttf", hasUltralightSibling = hasUltra),
        )
        assertEquals("PingFangSC", com.squartor.reader.ui.theme.resolveUiFontFamilyBaseName(pfNames))
        // Managed wNNN_ filename prefix round-trips directly
        assertEquals(
            androidx.compose.ui.text.font.FontWeight.SemiBold,
            com.squartor.reader.ui.theme.inferUiFontWeightFromName("w600_custom_leaf.ttf"),
        )

        // Synthetic minimal variable TTF (fvar table containing `wght` axis) must report hasVariableWeightAxis = true
        val tmpVar = java.io.File.createTempFile("variable_wght_test", ".ttf")
        try {
            java.io.DataOutputStream(tmpVar.outputStream()).use { dos ->
                // SFNT header: 0x00010000, numTables = 1
                dos.writeInt(0x00010000)
                dos.writeShort(1)
                dos.writeShort(0)
                dos.writeShort(0)
                dos.writeShort(0)
                // Table record for "fvar" at offset 28, length 36 (16B header + 20B axis record)
                dos.writeBytes("fvar")
                dos.writeInt(0)
                dos.writeInt(28)
                dos.writeInt(36)
                // fvar header: major=1, minor=0, axesArrayOffset=16, reserved=2, axisCount=1, axisSize=20, instanceCount=0, instanceSize=0
                dos.writeShort(1)
                dos.writeShort(0)
                dos.writeShort(16)
                dos.writeShort(2)
                dos.writeShort(1)
                dos.writeShort(20)
                dos.writeShort(0)
                dos.writeShort(0)
                // Axis record (20 bytes): tag="wght" + 16 zero bytes
                dos.writeBytes("wght")
                dos.write(ByteArray(16))
            }
            val varMeta = com.squartor.reader.ui.theme.readOpenTypeFontMeta(tmpVar)
            assertTrue("Variable TTF with fvar wght axis must report hasVariableWeightAxis = true", varMeta.hasVariableWeightAxis)
        } finally {
            tmpVar.delete()
        }

        // Synthetic minimal static TTF (OS/2 usWeightClass = 600, no fvar table) must report static + 600
        val tmpStatic = java.io.File.createTempFile("static_semibold_test", ".ttf")
        try {
            java.io.DataOutputStream(tmpStatic.outputStream()).use { dos ->
                // SFNT header: 0x00010000, numTables = 1, searchRange/entrySelector/rangeShift = 0
                dos.writeInt(0x00010000)
                dos.writeShort(1)
                dos.writeShort(0)
                dos.writeShort(0)
                dos.writeShort(0)
                // Table record for "OS/2" at offset 28, length 8
                dos.writeBytes("OS/2")
                dos.writeInt(0)
                dos.writeInt(28)
                dos.writeInt(8)
                // OS/2 payload: version=4, xAvgCharWidth=500, usWeightClass=600, usWidthClass=5
                dos.writeShort(4)
                dos.writeShort(500)
                dos.writeShort(600)
                dos.writeShort(5)
            }
            val staticMeta = com.squartor.reader.ui.theme.readOpenTypeFontMeta(tmpStatic)
            assertFalse("Static TTF without fvar must report hasVariableWeightAxis = false", staticMeta.hasVariableWeightAxis)
            assertEquals(600, staticMeta.os2WeightClass)
            assertEquals(
                androidx.compose.ui.text.font.FontWeight.SemiBold,
                com.squartor.reader.ui.theme.resolveFontWeightForFile(tmpStatic, fileNameOverride = "renamed_font.ttf"),
            )
        } finally {
            tmpStatic.delete()
        }

        // SettingsAppearanceSubPage must use OpenMultipleDocuments so users can pick a full weight family
        val appearanceSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/screens/SettingsAppearanceSubPage.kt",
        ).readText()
        assertTrue(
            "SettingsAppearanceSubPage must use OpenMultipleDocuments for multi-weight UI font family import",
            appearanceSrc.contains("ActivityResultContracts.OpenMultipleDocuments()") &&
                appearanceSrc.contains("importCustomUiFontsFromUris("),
        )

        // MainAppShell MUST provide LocalTextStyle(fontFamily = uiFontFamily) inside MaterialTheme
        // because Material 3 MaterialTheme only provides LocalTypography, NOT LocalTextStyle!
        val mainShellSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/MainAppShell.kt",
        ).readText()
        assertTrue(
            "MainAppShell must provide LocalTextStyle with uiFontFamily inside MaterialTheme so system & custom UI fonts apply uniformly to all Text nodes",
            mainShellSrc.contains("LocalTextStyle provides rootUiTextStyle") &&
                mainShellSrc.contains("TextStyle(fontFamily = uiFontFamily)"),
        )
    }

    @Test
    fun unifiedGlobalFontLibrary_migratesActiveFontsResolvesWeightsAndSupportsFullVariableRange() {
        val tempRoot = java.nio.file.Files.createTempDirectory("squartor_font_lib_test").toFile()
        try {
            val singleVf = java.io.File(tempRoot, "PingFangUI-SC-VF.ttf")
            val familyDir = java.io.File(tempRoot, "PingFangSC_legacy").apply { mkdirs() }
            val w200 = java.io.File(familyDir, "w200_PingFangSC-Thin.ttf")
            val w400 = java.io.File(familyDir, "w400_PingFangSC-Regular.ttf")
            val w600 = java.io.File(familyDir, "w600_PingFangSC-Semibold.ttf")
            // Write valid TTF magic header + >128 bytes padding so OpenType checks accept them
            val dummyTtf = ByteArray(256).apply {
                this[0] = 0x00
                this[1] = 0x01
                this[2] = 0x00
                this[3] = 0x00
            }
            listOf(singleVf, w200, w400, w600).forEach { it.writeBytes(dummyTtf) }

            // 1. mergeActiveFontsIntoLibrary auto-migrates existing appFontPath & fontPath without duplicates
            val style = com.squartor.reader.model.ReadingStyle(
                appFontName = "PingFangSC · 6 字重",
                appFontPath = familyDir.absolutePath,
                fontName = "PingFangUI-SC-VF",
                fontPath = singleVf.absolutePath,
            )
            val merged = com.squartor.reader.ui.state.mergeActiveFontsIntoLibrary(
                loadedFonts = listOf(com.squartor.reader.model.ImportedFont("PingFangUI-SC-VF", singleVf.absolutePath)),
                style = style,
            )
            assertEquals(2, merged.size)
            assertTrue(merged.any { it.path == familyDir.absolutePath && it.name == "PingFangSC · 6 字重" })
            assertTrue(merged.any { it.path == singleVf.absolutePath })

            // Non-existent path must NOT be migrated into library
            val missingMerged = com.squartor.reader.ui.state.mergeActiveFontsIntoLibrary(
                loadedFonts = emptyList(),
                style = com.squartor.reader.model.ReadingStyle(
                    appFontName = "DeletedFont",
                    appFontPath = java.io.File(tempRoot, "missing.ttf").absolutePath,
                ),
            )
            assertTrue(missingMerged.isEmpty())

            // 2. resolveFontFileForWeight resolves closest weight in multi-weight directory and single file directly
            assertEquals(singleVf, com.squartor.reader.ui.theme.resolveFontFileForWeight(singleVf.absolutePath, 700))
            assertEquals(w200, com.squartor.reader.ui.theme.resolveFontFileForWeight(familyDir.absolutePath, 200))
            assertEquals(w400, com.squartor.reader.ui.theme.resolveFontFileForWeight(familyDir.absolutePath, 400))
            assertEquals(w600, com.squartor.reader.ui.theme.resolveFontFileForWeight(familyDir.absolutePath, 600))
            assertEquals(w600, com.squartor.reader.ui.theme.resolveFontFileForWeight(familyDir.absolutePath, 700))

            // 3. Structural guardrails: 9-weight VF (Thin..Black via fvar calibration) + Bold(700) synthesis + unified UI/Reader wiring
            val uiFontSrc = java.io.File(
                "src/main/kotlin/com/squartor/reader/ui/theme/SquartorUiFont.kt",
            ).readText()
            assertTrue(
                "SquartorUiFont must register full 9-weight variable range via fvar calibration, SynthesizedBoldFileFont for static families, and in-memory FontFamily cache",
                uiFontSrc.contains("resolveVariableFontWeightCoords(meta)") &&
                    uiFontSrc.contains("FontWeight.Thin") &&
                    uiFontSrc.contains("FontWeight.Black") &&
                    uiFontSrc.contains("FontVariation.weight(") &&
                    uiFontSrc.contains("SynthesizedBoldFileFont(") &&
                    uiFontSrc.contains("customUiFontFamilyCache"),
            )

            val readerTabSrc = java.io.File(
                "src/main/kotlin/com/squartor/reader/ui/reader/ReaderFontAndMangaSettingsTab.kt",
            ).readText()
            assertTrue(
                "ReaderFontHorizontalStrip must preview imported fonts via buildCustomUiFontFamilyOrNull so both VF files and multi-weight directories render safely",
                readerTabSrc.contains("buildCustomUiFontFamilyOrNull(font.path)"),
            )

            val appearanceSrc = java.io.File(
                "src/main/kotlin/com/squartor/reader/ui/screens/SettingsAppearanceSubPage.kt",
            ).readText()
            assertTrue(
                "SettingsAppearanceSubPage must render shared LazyRow font selector and confirm deletion via SettingsConfirmActionSheet",
                appearanceSrc.contains("LazyRow(") &&
                    appearanceSrc.contains("SettingsConfirmActionSheet(") &&
                    appearanceSrc.contains("onRegisterImportedFont"),
            )

            val mainActivitySrc = java.io.File(
                "src/main/kotlin/com/squartor/reader/MainActivity.kt",
            ).readText()
            assertTrue(
                "MainActivity font picker must allow multi-select weight families and register into shared AppViewModel.fonts library",
                mainActivitySrc.contains("Intent.EXTRA_ALLOW_MULTIPLE") &&
                    mainActivitySrc.contains("viewModel.registerImportedFont("),
            )
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun onlineDetailSynopsis_bottomFeatherNeverTouchesCollapsedLinesAndUsesZeroDipBlend() {
        val minH = 117
        val maxH = 620
        val maxFade = 66f

        // At rest (collapsed or fully expanded), bottom feather is strictly 0 (zero Frame-1/settle pop)
        assertEquals(0f, com.squartor.reader.ui.screens.computeSynopsisBottomFeatherHeightPx(minH, minH, maxH, maxFade), 0.001f)
        assertEquals(0f, com.squartor.reader.ui.screens.computeSynopsisBottomFeatherHeightPx(maxH, minH, maxH, maxFade), 0.001f)

        // Throughout the entire expand/collapse travel, startY = targetH - fadeH >= minH ALWAYS holds
        for (h in minH..maxH step 7) {
            val fadeH = com.squartor.reader.ui.screens.computeSynopsisBottomFeatherHeightPx(h, minH, maxH, maxFade)
            assertTrue("Feather must be non-negative at h=$h", fadeH >= 0f)
            assertTrue("Feather must never exceed maxFade at h=$h", fadeH <= maxFade + 0.001f)
            assertTrue(
                "Feather startY (${h - fadeH}) must stay >= minH ($minH) so collapsed lines 1..2 are never darkened",
                h - fadeH >= minH - 0.001f,
            )
        }
        // Mid-flight hits full maxFade cleanly
        assertEquals(maxFade, com.squartor.reader.ui.screens.computeSynopsisBottomFeatherHeightPx(350, minH, maxH, maxFade), 0.001f)
        // Near settle smoothly shrinks to remainingPx
        assertEquals(20f, com.squartor.reader.ui.screens.computeSynopsisBottomFeatherHeightPx(maxH - 20, minH, maxH, maxFade), 0.001f)

        val synopsisSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/screens/OnlineDetailHeaderAndSynopsis.kt",
        ).readText()
        assertTrue(
            "OnlineDetailSynopsisSection must use Offscreen BlendMode.Plus convex cross-dissolve to eliminate the 25% SrcOver alpha dip",
            synopsisSrc.contains("BlendMode.Plus") &&
                synopsisSrc.contains("CompositingStrategy.Offscreen") &&
                synopsisSrc.contains("computeSynopsisBottomFeatherHeightPx("),
        )
        assertFalse(
            "OnlineDetailSynopsisSection layout modifiers must NEVER discard measurable (would skip downstream graphicsLayer/drawBehind)",
            synopsisSrc.contains(".layout { _,"),
        )

        val settingsComponentsSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/screens/SettingsComponents.kt",
        ).readText()
        val btnStart = settingsComponentsSrc.indexOf("internal fun Ios27GlassCapsuleButton(")
        val btnBody = if (btnStart >= 0) settingsComponentsSrc.substring(btnStart) else ""
        val pressIdx = btnBody.indexOf(".settingsSolidRowPressFeedback(")
        val clipIdx = btnBody.indexOf(".clip(CircleShape)")
        assertTrue(
            "Ios27GlassCapsuleButton must place .settingsSolidRowPressFeedback BEFORE .clip(CircleShape).background(...) with tintOnPress=true so the entire capsule scales and highlights on press",
            pressIdx > 0 && clipIdx > pressIdx && btnBody.contains("tintOnPress = true"),
        )
        val confirmStart = settingsComponentsSrc.indexOf("internal fun SettingsConfirmActionSheet(")
        val confirmEnd = settingsComponentsSrc.indexOf("internal fun <T> SettingsPickerRow(", confirmStart.coerceAtLeast(0))
        val confirmBody = if (confirmStart >= 0 && confirmEnd > confirmStart) {
            settingsComponentsSrc.substring(confirmStart, confirmEnd)
        } else {
            ""
        }
        assertFalse(
            "SettingsConfirmActionSheet must NOT render a redundant top-left close (X) bar when bottom Cancel capsule already exists",
            confirmBody.contains("SettingsSheetHeaderBar("),
        )

        val appearanceSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/screens/SettingsAppearanceSubPage.kt",
        ).readText()
        assertTrue(
            "HonestLiquidGlassLivePreview must use the same filled Dock icons as the real bottom LiquidNavigationDock",
            appearanceSrc.contains("SquartorIcons.DockReadingNow") &&
                appearanceSrc.contains("SquartorIcons.DockShelf") &&
                appearanceSrc.contains("SquartorIcons.DockStats") &&
                appearanceSrc.contains("SquartorIcons.DockSettings"),
        )
        val sliderSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/glass/LiquidGlassCards.kt",
        ).readText()
        assertTrue(
            "Ios27PrecisionSlider compactTrackPadding mode must draw full-width edge-to-edge track aligned flush with header labels",
            sliderSrc.contains("val visualTrackStart = if (compactTrackPadding) 0f else trackStart") &&
                sliderSrc.contains("val visualTrackEnd = if (compactTrackPadding) size.width else trackEnd"),
        )
        val readerPrefsSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/reader/ReaderLayoutAndFlowSettingsTab.kt",
        ).readText()
        val readerFlowSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/reader/ReaderFlowSettingsComponents.kt",
        ).readText()
        assertTrue(
            "Reader Text & Language rows must use flat ReaderInlinePickerRow with VitroGlassPopoverMenu (zero 4-layer nested segmented pill tracks)",
            readerPrefsSrc.contains("ReaderInlinePickerRow(") &&
                !readerPrefsSrc.contains("ReaderInlineSegmentedRow(") &&
                readerFlowSrc.contains("VitroGlassPopoverMenu("),
        )
        val readerScreenSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/reader/ReaderScreen.kt",
        ).readText()
        assertTrue(
            "ReaderScreen must bridge live book page GraphicsLayer via LocalReaderPageKyantBackdrop so typography slider water droplets refract real text",
            readerScreenSrc.contains("rememberGlassSceneLayerBackdropAdapter(") &&
                readerScreenSrc.contains("LocalReaderPageKyantBackdrop provides readerPageKyantBackdrop") &&
                readerFlowSrc.contains("LocalReaderPageKyantBackdrop.current") &&
                sliderSrc.contains("backdropOverride: GlassLayerBackdrop? = null"),
        )
        val readerSheetsSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/reader/ReaderSettingsSheets.kt",
        ).readText()
        assertTrue(
            "ReaderSettingsSheet must host its own local VitroPopoverOverlayHost and SubpageGlassPreBlurBundle so dropdown popovers refract the Reader Settings Sheet instead of Tab 0 Home Screen",
            readerSheetsSrc.contains("VitroPopoverOverlayHost(") &&
                readerSheetsSrc.contains("rememberSubpageGlassPreBlurBundle(") &&
                readerSheetsSrc.contains("subpageGlassSceneBackdrop("),
        )
    }

    @Test
    fun glasmioControlPhysics_sliderEndpointStretchAndToggleOpticsContracts() {
        // 1. Slider endpoint stretch: sub-pixel excess stays 0, symmetric, bounded in (-1, 1)
        assertEquals(0f, com.squartor.reader.ui.glass.glasmioSliderEndpointStretchAmount(0f, 60f), 1e-6f)
        assertEquals(0f, com.squartor.reader.ui.glass.glasmioSliderEndpointStretchAmount(0.4f, 60f), 1e-6f)
        val posStretch = com.squartor.reader.ui.glass.glasmioSliderEndpointStretchAmount(60f, 60f)
        val negStretch = com.squartor.reader.ui.glass.glasmioSliderEndpointStretchAmount(-60f, 60f)
        assertTrue("Positive excess must yield positive bounded stretch", posStretch in 0.25f..0.6f)
        assertEquals("Endpoint stretch must be odd-symmetric", -posStretch, negStretch, 1e-5f)
        val largeStretch = com.squartor.reader.ui.glass.glasmioSliderEndpointStretchAmount(6000f, 60f)
        assertTrue("Extreme pull must asymptotically stay under 1.0", largeStretch in 0.9f..0.999f)

        // 2. Track edge offsets and elastic thinning
        assertEquals(0f, com.squartor.reader.ui.glass.glasmioSliderTrackEdgeOffset(0f, true, 60f), 1e-6f)
        val rightPullTrail = com.squartor.reader.ui.glass.glasmioSliderTrackEdgeOffset(posStretch, true, 60f)
        val rightPullLead = com.squartor.reader.ui.glass.glasmioSliderTrackEdgeOffset(posStretch, false, 60f)
        assertTrue("Pulling past max must extend trailing edge further than leading edge", rightPullTrail > rightPullLead && rightPullTrail > 0f)
        val baseH = 18f
        val thinnedH = com.squartor.reader.ui.glass.glasmioSliderTrackHeight(baseH, posStretch, 3f)
        assertTrue("Stretched track must thin smoothly without collapsing", thinnedH in (baseH * 0.62f)..(baseH - 0.1f))

        // 3. Discrete release velocity projection respects threshold
        assertEquals(100f, com.squartor.reader.ui.glass.glasmioSliderReleasePosition(100f, 50f, 30f), 1e-5f)
        val projected = com.squartor.reader.ui.glass.glasmioSliderReleasePosition(100f, 500f, 30f)
        assertEquals(149.5f, projected, 1e-3f)

        // 4. Switch velocity squash-and-stretch: zero velocity is identity, ±v symmetric
        val (restSx, restSy) = com.squartor.reader.ui.glass.glasmioToggleVelocityStretch(0f)
        assertEquals(1f, restSx, 1e-6f)
        assertEquals(1f, restSy, 1e-6f)
        val (fastSxPos, fastSyPos) = com.squartor.reader.ui.glass.glasmioToggleVelocityStretch(5f)
        val (fastSxNeg, fastSyNeg) = com.squartor.reader.ui.glass.glasmioToggleVelocityStretch(-5f)
        assertTrue("Fast horizontal slide must elongate X and slightly squash Y", fastSxPos > 1.05f && fastSyPos < 0.98f)
        assertEquals(fastSxPos, fastSxNeg, 1e-6f)
        assertEquals(fastSyPos, fastSyNeg, 1e-6f)

        // 5. Source contracts for Ios27PrecisionSlider & Ios27GlassToggle
        val sliderSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/glass/LiquidGlassCards.kt",
        ).readText()
        assertTrue(
            "Ios27PrecisionSlider must default to unified OKLCH theme accent (resolveAppleSolidAccentFill) and implement Glasmio grabOffset, Initial-pass lock, EndpointStretch, and TonalCardDark fallback",
            sliderSrc.contains("resolveAppleSolidAccentFill(palette, !isLight)") &&
                sliderSrc.contains("val grabbedThumb =") &&
                sliderSrc.contains("val grabOffset =") &&
                sliderSrc.contains("PointerEventPass.Initial") &&
                sliderSrc.contains("glasmioSliderEndpointStretchAmount(") &&
                sliderSrc.contains("SquartorSurfaces.TonalCardDark"),
        )
        val toggleSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/glass/LiquidGlassButtons.kt",
        ).readText()
        assertTrue(
            "Ios27GlassToggle must use iOS 26/27 63x28dp unified theme-accent pill + 37x24dp capsule thumb without rim strokes, disable rainbow chromaticAberration, paint opaque fallback surface when parentKyantBackdrop is null, use PrebakedOuterShadow, and lerp track color continuously while dragging",
            toggleSrc.contains("val trackWidth = 63.dp") &&
                toggleSrc.contains("val trackHeight = 28.dp") &&
                toggleSrc.contains("val restThumbW = 37.dp") &&
                toggleSrc.contains("resolveAppleSolidAccentFill(palette, !isLight)") &&
                toggleSrc.contains("chromaticAberration = false") &&
                toggleSrc.contains("if (latestParentKyantBackdrop == null)") &&
                toggleSrc.contains("SquartorSurfaces.TonalCardDark") &&
                toggleSrc.contains("PrebakedOuterShadow.draw(") &&
                toggleSrc.contains("lerpColor(offTrackColor, onTrackColor") &&
                toggleSrc.contains("glasmioToggleVelocityStretch("),
        )
        val settingsComponentsSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/screens/SettingsComponents.kt",
        ).readText()
        assertTrue(
            "SettingsPillSliderRow must render valueLabel inline left-aligned beside title like iOS/Glasmio",
            settingsComponentsSrc.contains("text = \" · \$valueLabel\""),
        )
        val readerFlowSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/reader/ReaderFlowSettingsComponents.kt",
        ).readText()
        assertTrue(
            "ReaderPrecisionStepperSlider must use merged iOS LiquidGlassStepper in header and full-width compactTrackPadding slider below",
            readerFlowSrc.contains("LiquidGlassStepper(") &&
                readerFlowSrc.contains("compactTrackPadding = true") &&
                !readerFlowSrc.contains("ReaderStepperGlassBead"),
        )
        val readerFontTabSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/reader/ReaderFontAndMangaSettingsTab.kt",
        ).readText()
        val readerLayoutTabSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/reader/ReaderLayoutAndFlowSettingsTab.kt",
        ).readText()
        assertTrue(
            "Reader typography slider groups must be wrapped in ghost-aware L1 solidCard drawBehind containers without clipping droplets",
            readerFontTabSrc.contains("glass.solidCard.copy(alpha = glass.solidCard.alpha * ghostOthersAlpha)") &&
                readerLayoutTabSrc.contains("glass.solidCard.copy(alpha = glass.solidCard.alpha * ghostOthersAlpha)"),
        )
    }

    @Test
    fun glasmioRound3_iosActivityIndicatorAndFusionNeckHighlightContracts() {
        // 1. Classic smooth sweeping circular arc kinematics: starts at 15deg min cap, expands to 290deg at midpoint, contracts back smoothly
        val (start0, sweep0) = com.squartor.reader.ui.glass.computeCircularActivityIndicatorArc(0f)
        val (startMid, sweepMid) = com.squartor.reader.ui.glass.computeCircularActivityIndicatorArc(0.5f)
        val (startEnd, sweepEnd) = com.squartor.reader.ui.glass.computeCircularActivityIndicatorArc(0.999f)
        assertEquals(0f, start0, 1e-4f)
        assertEquals(15f, sweep0, 1e-4f)
        assertEquals(0f, startMid, 1e-4f)
        assertEquals(290f, sweepMid, 1e-4f)
        assertTrue("Tail must catch up toward 290deg at cycle end (got $startEnd)", startEnd > 280f)
        assertEquals(15f, sweepEnd, 1e-4f)

        // 2. Pure Canvas circular indicator (zero Offscreen / BlendMode.DstIn so Android 16 HWUI glass never punches white holes)
        val buttonsSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/glass/LiquidGlassButtons.kt",
        ).readText()
        val indicatorBody = buttonsSrc.substringAfter("fun Ios27ActivityIndicator(")
        assertTrue(
            "Ios27ActivityIndicator must render via drawBehind with drawArc, StrokeCap.Round and zero Offscreen/DstIn layers",
            indicatorBody.contains(".drawBehind {") &&
                indicatorBody.contains("drawArc(") &&
                indicatorBody.contains("StrokeCap.Round") &&
                !indicatorBody.contains("BlendMode.DstIn") &&
                !indicatorBody.contains("CompositingStrategy.Offscreen"),
        )

        // 3. Glasmio a479f40 fusion neck highlight softening in both fused dual Dock and ContactGroup AGSL
        val singleAgslSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/glass/SinglePassAgslLiquidGlass.kt",
        ).readText()
        val contactGroupSrc = java.io.File(
            "src/main/kotlin/com/squartor/reader/ui/glass/LiquidGlassContactGroup.kt",
        ).readText()
        assertTrue(
            "Fused dual Dock and ContactGroup AGSL must attenuate rim highlight across opposing-normal fusion necks",
            singleAgslSrc.contains("float neckHighlight = uHasSecond > 0.5 ? min(rawDirLen, 1.0) : 1.0;") &&
                singleAgslSrc.contains("* uHighlight * neckHighlight;") &&
                contactGroupSrc.contains("float neckHighlight = uCount >= 1.5 ? min(rawDirLen, 1.0) : 1.0;") &&
                contactGroupSrc.contains("* uHighlight * neckHighlight;"),
        )
    }

    @Test
    fun glasmioFirstFrameFling_advancesOnReleaseAndPreservesDistanceAndEdgeVelocity() = kotlinx.coroutines.runBlocking {
        val decay = androidx.compose.animation.core.exponentialDecay<Float>()
        for (hz in listOf(60, 90, 120, 144)) {
            val period = 1_000_000_000L / hz
            val clock = object : androidx.compose.runtime.MonotonicFrameClock {
                var frame = 0
                override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                    frame += if (frame == 1) 2 else 1
                    return onFrame(frame * period)
                }
            }
            val velocity = -3000f
            val animation = androidx.compose.animation.core.DecayAnimation(
                decay,
                Float.VectorConverter,
                0f,
                velocity,
            )
            val positions = mutableListOf<Float>()
            var stopAtEdge = true
            val scope = object : androidx.compose.foundation.gestures.ScrollScope {
                override fun scrollBy(pixels: Float): Float {
                    positions += (positions.lastOrNull() ?: 0f) + pixels
                    return if (stopAtEdge && positions.size == 2) pixels * 0.5f else pixels
                }
            }
            kotlinx.coroutines.withContext(clock) {
                val remaining = with(scope) {
                    performGlasmioFirstFrameFling(decay, velocity, period)
                }
                assertEquals("Edge stop must occur on frame 2 at ${hz}Hz", 2, positions.size)
                assertEquals(
                    "Frame 1 must already advance by 1 frame period along spline at ${hz}Hz",
                    animation.getValueFromNanos(period),
                    positions.first(),
                    0.05f,
                )
                assertEquals(
                    "Frame 2 with skipped refresh must sample exact elapsed time at ${hz}Hz",
                    animation.getValueFromNanos(3 * period),
                    positions.last(),
                    0.05f,
                )
                assertEquals(
                    "Remaining velocity handed to parent/overscroll must match spline velocity at ${hz}Hz",
                    animation.getVelocityFromNanos(3 * period),
                    remaining,
                    0.05f,
                )

                positions.clear()
                stopAtEdge = false
                with(scope) {
                    performGlasmioFirstFrameFling(decay, velocity, period)
                }
                assertEquals(
                    "Full unobstructed fling must preserve exact spline target distance at ${hz}Hz",
                    animation.targetValue,
                    positions.last(),
                    0.5f,
                )
            }
        }
    }

    @Test
    fun designC_appleCrispAccentAndBorderlessReaderGlassContract() {
        val roseDark = buildPaletteFromSeed(Color(0xFFC45B7A), isLight = false, label = "在读封面", id = AppThemeId.wine)
        val roseLight = buildPaletteFromSeed(Color(0xFFC45B7A), isLight = true, label = "在读封面", id = AppThemeId.wine)
        val monoDark = buildPaletteFromSeed(Color(0xFF5A5E66), isLight = false, label = "纯黑", id = AppThemeId.black)

        // 1. Solid unified theme accent fill stays opaque & legible against pure white ink
        for ((pal, dark) in listOf(roseDark to true, roseLight to false, monoDark to true)) {
            val fill = com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(pal, dark)
            assertEquals(1f, fill.alpha, 0.001f)
            assertTrue("Solid fill must remain dark enough for white ink legibility", fill.luminance() < 0.42f)
            val ink = com.squartor.reader.ui.glass.resolveAppleCrispAccentInk(pal, dark)
            assertEquals(1f, ink.alpha, 0.001f)
        }

        // 2. Resting dock pill in Dark Mode must remain pure neutral white (zero pink/accent tint)
        val darkRest = com.squartor.reader.ui.glass.ios27DockRestingPillColorFor(roseDark, blurLevel = 0.5f, isDark = true)
        assertEquals(darkRest.red, darkRest.green, 0.001f)
        assertEquals(darkRest.green, darkRest.blue, 0.001f)

        // 3. ReaderGlassColors uses Design C unified solid fill + pure white ink + crisp dark segmented thumb
        val darkPaper = com.squartor.reader.model.ReaderPalette(
            com.squartor.reader.model.ReaderBackgroundId.black, "纯黑", Color.Black, Color.White, Color.Gray,
        )
        val lightPaper = com.squartor.reader.model.ReaderPalette(
            com.squartor.reader.model.ReaderBackgroundId.green, "纯白", Color.White, Color.Black, Color.Gray,
        )
        val darkGlass = com.squartor.reader.ui.reader.ReaderGlassColors.from(roseDark, darkPaper, 0.5f)
        val lightGlass = com.squartor.reader.ui.reader.ReaderGlassColors.from(roseLight, lightPaper, 0.5f)
        assertEquals(Color.White, darkGlass.solidSelectedInk)
        assertEquals(Color.White, lightGlass.solidSelectedInk)
        assertEquals(Color(0xFF636366), darkGlass.solidActiveThumb)
        assertEquals(Color.White, lightGlass.solidActiveThumb)
        assertEquals(
            com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(roseDark, isDark = true),
            darkGlass.solidSelectedFill,
        )
    }

    @Test
    fun wave1IdleFrameLoopGuards_preventBackgroundAndOffTabVsyncWaste() {
        // 1. Ambient flow throttle sleep math eliminates redundant 120/144Hz Choreographer wakeups
        assertEquals(0L, com.squartor.reader.ui.glass.computeAmbientFlowThrottleSleepMs(0L, 6_944_444L))
        assertEquals(20L, com.squartor.reader.ui.glass.computeAmbientFlowThrottleSleepMs(27_000_000L, 6_944_444L))
        assertEquals(10L, com.squartor.reader.ui.glass.computeAmbientFlowThrottleSleepMs(27_000_000L, 16_666_666L))
        assertEquals(0L, com.squartor.reader.ui.glass.computeAmbientFlowThrottleSleepMs(16_000_000L, 16_666_666L))

        val srcRoot = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader"),
            java.io.File("app/src/main/kotlin/com/squartor/reader"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader"),
        ).first { it.isDirectory }

        // 2. ShelfMiniDockInkPet frame loop must gate on visibility + RESUMED lifecycle
        val inkPetSrc = java.io.File(srcRoot, "ui/screens/ShelfMiniDockInkPetRenderer.kt").readText()
        assertTrue(
            "ShelfMiniDockInkPet must gate withFrameNanos loop on Lifecycle.State.RESUMED and resolvedTickActiveState",
            inkPetSrc.contains("repeatOnLifecycle(Lifecycle.State.RESUMED)") &&
                inkPetSrc.contains("snapshotFlow { resolvedTickActiveState.value }"),
        )

        // 3. OnlineComicCoverImage must dispose fallback InfiniteTransition once cover fades in
        val mediaSrc = java.io.File(srcRoot, "ui/screens/OnlineBrowseMediaAndSkeletons.kt").readText()
        assertTrue(
            "OnlineComicCoverImage must guard fallback shimmer with mutable fallbackShimmerNeeded, not immutable !initialLoaded",
            mediaSrc.contains("fallbackShimmerNeeded = false") &&
                mediaSrc.contains("sharedClock == null && !isRobolectric && fallbackShimmerNeeded") &&
                mediaSrc.contains("repeatOnLifecycle(Lifecycle.State.RESUMED)"),
        )

        // 4. Ambient flow loop uses RESUMED (not STARTED) and sleeps between throttled ticks
        val ambientSrc = java.io.File(srcRoot, "ui/glass/AmbientEffects.kt").readText()
        assertTrue(
            "rememberAmbientFlowSeconds must use Lifecycle.State.RESUMED and sleep throttleSleepMs when throttled",
            ambientSrc.contains("repeatOnLifecycle(Lifecycle.State.RESUMED)") &&
                !ambientSrc.contains("repeatOnLifecycle(Lifecycle.State.STARTED)") &&
                ambientSrc.contains("delay(throttleSleepMs)"),
        )

        // 5. Tab 1 active state must NOT tear down ShelfSeriesModal when Reader launches;
        // instead, Ink-Pet tick clock pauses safely via resolvedIsReaderOverlayActiveState
        // and bottomPetTickActiveState without flipping ShelfSeriesModal or Ink-Pet visibility!
        val tabsHostSrc = java.io.File(srcRoot, "MainTabsHost.kt").readText()
        val tab1Block = tabsHostSrc.substringAfter("val tab1IsActiveState").substringBefore("val tab1RequireDockBackdropState")
        assertFalse(
            "tab1IsActiveState must not tear down ShelfSeriesModal on Reader launch",
            tab1Block.contains("retainedReaderBookIdState.value == null") ||
                tab1Block.contains("!readerFullyOpaqueState.value"),
        )
        val shelfSrc = java.io.File(srcRoot, "ui/screens/ShelfScreen.kt").readText()
        assertTrue(
            "ShelfScreen must pause Ink-Pet tick clock when Reader overlay is active without hiding SeriesModal",
            shelfSrc.contains("val straddlePetTickActiveState = remember(") &&
                shelfSrc.contains("!resolvedIsReaderOverlayActiveState.value"),
        )
        val miniDockSrc = java.io.File(srcRoot, "ui/screens/FloatingBottomMiniDock.kt").readText()
        assertTrue(
            "FloatingBottomMiniDock must gate Ink-Pet tick clock on bottomPetTickActiveState without hiding Ink-Pet on tab slide Frame 0",
            miniDockSrc.contains("val bottomPetTickActiveState = remember(") &&
                miniDockSrc.contains("isTickActiveState = bottomPetTickActiveState") &&
                miniDockSrc.contains("isVisible = isShelfPrimary && evalLiveRise() > 0.35f,"),
        )
    }

    @Test
    fun wave2GpuAndRecompositionGuards_preventRedundantPreBlurAndPerFrameChurn() {
        val srcRoot = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader"),
            java.io.File("app/src/main/kotlin/com/squartor/reader"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader"),
        ).first { it.isDirectory }

        // 1. SinglePassAgslPopoverGlass must guard uniform uploads & RenderEffect rebuilds behind uniformsChanged
        val popoverAgslSrc = java.io.File(srcRoot, "ui/glass/SinglePassAgslPopoverGlass.kt").readText()
        assertTrue(
            "SinglePassAgslPopoverGlass must cache uniforms and skip redundant JNI/RenderEffect rebuilds",
            popoverAgslSrc.contains("val uniformsChanged = drawCache.cachedEffect == null") &&
                popoverAgslSrc.contains("if (uniformsChanged)") &&
                popoverAgslSrc.contains("popoverLayer.renderEffect !== drawCache.cachedEffect"),
        )

        // 2. ShelfScreen must gate shelfTopPreBlur on standalone or active search AND use draw-phase liveTintProvider
        val shelfSrc = java.io.File(srcRoot, "ui/screens/ShelfScreen.kt").readText()
        assertTrue(
            "ShelfScreen must gate shelfTopPreBlur baking when unused under root shell and releaseOffscreen()",
            shelfSrc.contains("(sharedTopChromeHost == null || searchBackdropActive)") &&
                shelfSrc.contains("shelfTopPreBlur.releaseOffscreen()") &&
                shelfSrc.contains("liveTintProvider = restingTopIconTintProvider"),
        )

        // 3. GlassBackdropFacade must record drawContent() once via singlePassContentLayer and honor recordAndBakeEnabledProvider
        val facadeSrc = java.io.File(srcRoot, "ui/glass/GlassBackdropFacade.kt").readText()
        val readerSheetsSrc = java.io.File(srcRoot, "ui/reader/ReaderSettingsSheets.kt").readText()
        assertTrue(
            "GlassBackdropFacade must avoid double drawContent() and ReaderSettingsSheets must gate on sheetHasPopover",
            facadeSrc.contains("singlePassContentLayer.record(size = IntSize(w, h))") &&
                facadeSrc.contains("recordAndBakeEnabledProvider: (() -> Boolean)? = null") &&
                readerSheetsSrc.contains("recordAndBakeEnabledProvider = { sheetHasPopover }"),
        )

        // 4. ReaderScreen must use bakeDualBands when only top/bottom HUD chrome is active (no middle overlay)
        val readerSrc = java.io.File(srcRoot, "ui/reader/ReaderScreen.kt").readText()
        assertTrue(
            "ReaderScreen must distinguish middle overlays from HUD-only chrome and use bakeDualBands for HUD-only",
            readerSrc.contains("val hasMiddleReaderGlassOverlay =") &&
                readerSrc.contains("readerPreBlur.bakeDualBands("),
        )

        // 5. LiquidGlassContactGroup must reuse scratch slot array (zero per-frame ArrayList/ResolvedSlotGeometry allocations)
        val contactGroupSrc = java.io.File(srcRoot, "ui/glass/LiquidGlassContactGroup.kt").readText()
        assertTrue(
            "LiquidGlassContactGroup must use mutable scratch slot buffer without per-frame ArrayList allocation",
            contactGroupSrc.contains("val slotScratch = Array(3) { MutableResolvedSlotGeometry() }") &&
                !contactGroupSrc.contains("ArrayList<ResolvedSlotGeometry>"),
        )
    }

    @Test
    fun wave3ColdStartupGuards_keepMainThreadFreeOfBlockingDiskIoAndReportFullyDrawn() {
        val srcRoot = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader"),
            java.io.File("app/src/main/kotlin/com/squartor/reader"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader"),
        ).first { it.isDirectory }

        // 1. AppViewModel constructor must NOT block Main Thread with sync SharedPreferences/JSON loads
        val vmSrc = java.io.File(srcRoot, "ui/state/AppViewModel.kt").readText()
        assertFalse(
            "AppViewModel must not synchronously call loadRecentTransientBooksFromPrefs in property initializer",
            vmSrc.contains("MutableStateFlow<List<BookEntry>>(loadRecentTransientBooksFromPrefs"),
        )
        assertFalse(
            "AppViewModel must not synchronously call loadCachedStorageStats in property initializer",
            vmSrc.contains("runCatching { repository.loadCachedStorageStats() }"),
        )

        // 2. Startup pipeline pre-warms custom UI font off-thread and defers non-Frame-0 loaders off Splash gate
        val startupSrc = java.io.File(srcRoot, "ui/state/AppViewModelOnlineAndStartup.kt").readText()
        assertTrue(
            "loadInitialStateImpl must pre-warm custom UI font on IO before publishing style",
            startupSrc.contains("buildCustomUiFontFamilyOrNull(customPath)") &&
                startupSrc.contains("fontPrewarmDef.await()"),
        )

        // 3. MainActivity uses async all-files prompt evaluation and invokes reportFullyDrawn()
        val activitySrc = java.io.File(srcRoot, "MainActivity.kt").readText()
        assertTrue(
            "MainActivity must call evaluateFirstLaunchAllFilesPromptAsync and reportFullyDrawn()",
            activitySrc.contains("evaluateFirstLaunchAllFilesPromptAsync(") &&
                activitySrc.contains("reportFullyDrawn()"),
        )

        // 4. resolveAppVersionName caches PackageManager Binder IPC & RenderPerfLab hydrates off-main-thread
        val topBarSrc = java.io.File(srcRoot, "MainSharedTopBar.kt").readText()
        val mainShellSrc = java.io.File(srcRoot, "MainAppShell.kt").readText()
        assertTrue(
            "resolveAppVersionName must cache versionName and MainAppShell must call RenderPerfLabState.initOffMainThread",
            topBarSrc.contains("private var cachedAppVersionName: String? = null") &&
                mainShellSrc.contains("RenderPerfLabState.initOffMainThread(context)"),
        )

        // 5. ReadingNowScreen pre-warms Venera/Legado singletons on Dispatchers.IO before t=950ms mount
        val readingNowSrc = java.io.File(srcRoot, "ui/screens/ReadingNowScreen.kt").readText()
        assertTrue(
            "ReadingNowScreen must warm online repositories on Dispatchers.IO before flipping hasEverMountedSearchBackFace",
            readingNowSrc.contains("VeneraSourceRepository.getInstance(homeAppContext)") &&
                readingNowSrc.contains("LegadoSourceRepository.getInstance(homeAppContext)"),
        )
    }

    @Test
    fun wave4MemoryGovernance_trimsAllOrphanBitmapCachesAndPreventsDoublePinning() {
        fun fakeImageBitmap(w: Int, h: Int): androidx.compose.ui.graphics.ImageBitmap =
            object : androidx.compose.ui.graphics.ImageBitmap {
                override val width: Int = w
                override val height: Int = h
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

        try {
            // 1. Runtime verification: populate all governed caches and verify graded trimMemory(level)
            val bmp4Mb = fakeImageBitmap(1024, 1024)
            com.squartor.reader.ui.reader.ReaderImageCache.putBitmap("wave4_img", bmp4Mb)
            com.squartor.reader.ui.reader.ReaderImageCache.putBytes("wave4_img", ByteArray(2 * 1024 * 1024))
            com.squartor.reader.ui.reader.MangaHardwareEnhancer.putForCache("wave4_manga#sharp#1024x1024", bmp4Mb)
            com.squartor.reader.ui.reader.FixedLayoutPageBitmapCache.putPage("wave4_fxl", 1024, 0, bmp4Mb)
            com.squartor.reader.data.PdfPageBitmapCache.putPage("wave4_pdf", 1024, 0, bmp4Mb)
            com.squartor.reader.ui.reader.ReaderGalleryThumbCache.put("wave4_gal", bmp4Mb)
            com.squartor.reader.ui.screens.FolderScanCoverCache.put("wave4_folder", bmp4Mb)
            com.squartor.reader.ui.screens.CoverBitmapCache.put("/tmp/wave4_cover.jpg", bmp4Mb)
            for (i in 0 until 10) {
                com.squartor.reader.ui.glass.CoverAssetCache.putThumbIfAbsent(
                    bookId = "wave4_book_$i",
                    coverPath = "/tmp/wave4_book_$i.jpg",
                    imageBitmap = fakeImageBitmap(1024, 1024),
                )
            }

            assertTrue(com.squartor.reader.ui.reader.ReaderImageCache.cachedBitmapKb() >= 4096)
            assertTrue(com.squartor.reader.ui.reader.ReaderImageCache.cachedBytesKb() >= 2048)
            assertTrue(com.squartor.reader.ui.reader.MangaHardwareEnhancer.cachedKb() >= 4096)
            assertTrue(com.squartor.reader.ui.reader.FixedLayoutPageBitmapCache.cachedPageKb() >= 4096)
            assertTrue(com.squartor.reader.data.PdfPageBitmapCache.cachedKb() >= 4096)
            assertTrue(com.squartor.reader.ui.reader.ReaderGalleryThumbCache.cachedKb() >= 4096)
            assertTrue(com.squartor.reader.ui.screens.FolderScanCoverCache.cachedKb() >= 4096)
            assertTrue(com.squartor.reader.ui.screens.CoverBitmapCache.cachedKb() >= 4096)
            assertTrue(com.squartor.reader.ui.glass.CoverAssetCache.cachedThumbKb() >= 40_960)

            // Mild foreground pressure (level = 5): keep active caches intact
            com.squartor.reader.ui.reader.ReaderImageCache.trimMemory(5)
            com.squartor.reader.ui.reader.MangaHardwareEnhancer.trimMemory(5)
            com.squartor.reader.ui.reader.FixedLayoutPageBitmapCache.trimMemory(5)
            com.squartor.reader.data.PdfPageBitmapCache.trimMemory(5)
            com.squartor.reader.ui.reader.ReaderGalleryThumbCache.trimMemory(5)
            com.squartor.reader.ui.screens.FolderScanCoverCache.trimMemory(5)
            com.squartor.reader.ui.screens.CoverBitmapCache.trimMemory(5)
            com.squartor.reader.ui.glass.CoverAssetCache.trimMemory(5)
            assertTrue(com.squartor.reader.ui.reader.ReaderImageCache.cachedBitmapKb() >= 4096)
            assertTrue(com.squartor.reader.ui.glass.CoverAssetCache.cachedThumbKb() >= 40_960)

            // TRIM_MEMORY_UI_HIDDEN (20): CoverAssetCache.thumbCache stays intact for 0ms Shelf/Home return
            com.squartor.reader.ui.glass.CoverAssetCache.trimMemory(20)
            assertTrue(com.squartor.reader.ui.glass.CoverAssetCache.cachedThumbKb() >= 40_960)

            // TRIM_MEMORY_BACKGROUND (40): evict heavy reader/gallery/import/fallback caches and shrink thumbCache <= 24 MB
            com.squartor.reader.ui.reader.ReaderImageCache.trimMemory(40)
            com.squartor.reader.ui.reader.MangaHardwareEnhancer.trimMemory(40)
            com.squartor.reader.ui.reader.FixedLayoutPageBitmapCache.trimMemory(40)
            com.squartor.reader.data.PdfPageBitmapCache.trimMemory(40)
            com.squartor.reader.ui.reader.ReaderGalleryThumbCache.trimMemory(40)
            com.squartor.reader.ui.screens.FolderScanCoverCache.trimMemory(40)
            com.squartor.reader.ui.screens.CoverBitmapCache.trimMemory(40)
            com.squartor.reader.ui.glass.CoverAssetCache.trimMemory(40)
            assertEquals(0, com.squartor.reader.ui.reader.ReaderImageCache.cachedBitmapKb())
            assertEquals(0, com.squartor.reader.ui.reader.ReaderImageCache.cachedBytesKb())
            assertEquals(0, com.squartor.reader.ui.reader.MangaHardwareEnhancer.cachedKb())
            assertEquals(0, com.squartor.reader.ui.reader.FixedLayoutPageBitmapCache.cachedPageKb())
            assertEquals(0, com.squartor.reader.data.PdfPageBitmapCache.cachedKb())
            assertEquals(0, com.squartor.reader.ui.reader.ReaderGalleryThumbCache.cachedKb())
            assertEquals(0, com.squartor.reader.ui.screens.FolderScanCoverCache.cachedKb())
            assertEquals(0, com.squartor.reader.ui.screens.CoverBitmapCache.cachedKb())
            assertTrue(
                "CoverAssetCache.thumbCache must shrink to <= 24 MB at TRIM_MEMORY_BACKGROUND",
                com.squartor.reader.ui.glass.CoverAssetCache.cachedThumbKb() in 1..(24 * 1024),
            )

            // TRIM_MEMORY_MODERATE (60): fully evict CoverAssetCache.thumbCache
            com.squartor.reader.ui.glass.CoverAssetCache.trimMemory(60)
            assertEquals(0, com.squartor.reader.ui.glass.CoverAssetCache.cachedThumbKb())

            // 2. Source guards: MainActivity.onTrimMemory wires all caches & ShelfComponents avoids double-pinning
            val srcRoot = listOf(
                java.io.File("src/main/kotlin/com/squartor/reader"),
                java.io.File("app/src/main/kotlin/com/squartor/reader"),
                java.io.File("android/app/src/main/kotlin/com/squartor/reader"),
            ).first { it.isDirectory }
            val activitySrc = java.io.File(srcRoot, "MainActivity.kt").readText()
            val trimBlock = activitySrc.substringAfter("override fun onTrimMemory(level: Int)")
                .substringBefore("private fun launchBookFilePicker()")
            listOf(
                "CoverAssetCache.trimMemory(level)",
                "trimShelfCoverCache(level)",
                "ReaderPreloadCache.trimMemory(level)",
                "ReaderImageCache.trimMemory(level)",
                "MangaHardwareEnhancer.trimMemory(level)",
                "FixedLayoutPageBitmapCache.trimMemory(level)",
                "PdfPageBitmapCache.trimMemory(level)",
                "ReaderGalleryThumbCache.trimMemory(level)",
                "StatsMangaHalftoneCache.trimMemory(level)",
                "FolderScanCoverCache.trimMemory(level)",
                "OnlineComicBlurredHeaderCache.trimMemory(level)",
                "VeneraSourceRepository.trimMemoryIfInitialized(level)",
                "LegadoSourceRepository.trimMemoryIfInitialized(level)",
                "SafZipReader.evictAll()",
            ).forEach { call ->
                assertTrue("MainActivity.onTrimMemory must invoke $call", trimBlock.contains(call))
            }

            val shelfCompSrc = java.io.File(srcRoot, "ui/screens/ShelfComponents.kt").readText()
            assertFalse(
                "AsyncBookCoverContent must not double-pin local shelf covers into CoverBitmapCache",
                shelfCompSrc.contains("CoverBitmapCache.put(coverPath, it)"),
            )
        } finally {
            com.squartor.reader.ui.reader.ReaderImageCache.trimMemory(60)
            com.squartor.reader.ui.reader.MangaHardwareEnhancer.trimMemory(60)
            com.squartor.reader.ui.reader.FixedLayoutPageBitmapCache.trimMemory(60)
            com.squartor.reader.data.PdfPageBitmapCache.trimMemory(60)
            com.squartor.reader.ui.reader.ReaderGalleryThumbCache.trimMemory(60)
            com.squartor.reader.ui.screens.FolderScanCoverCache.trimMemory(60)
            com.squartor.reader.ui.screens.CoverBitmapCache.trimMemory(60)
            com.squartor.reader.ui.glass.CoverAssetCache.trimMemory(60)
            for (i in 0 until 10) {
                com.squartor.reader.ui.glass.CoverAssetCache.cachedCoverPathByBookId.remove("wave4_book_$i")
                com.squartor.reader.ui.glass.CoverAssetCache.rawCoverAspectByBookId.remove("wave4_book_$i")
            }
        }
    }

    @Test
    fun popoverClipRadiusCoercion_preventsEmptyRangeCrashWhenMorphPanelShrinksBelow2Px() {
        val srcRoot = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader"),
            java.io.File("app/src/main/kotlin/com/squartor/reader"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader"),
        ).first { it.isDirectory }
        val guardedFiles = listOf(
            "ui/glass/LiquidGlassPopoverMorphCore.kt",
            "ui/glass/LiquidGlassPopoverMenuItems.kt",
            "ui/reader/ReaderFootnotePopup.kt",
            "ui/reader/ReaderMorphingSheetHost.kt",
            "ui/reader/ReaderSelectionAndDictOverlay.kt",
        )
        guardedFiles.forEach { rel ->
            val src = java.io.File(srcRoot, rel).readText()
            assertFalse(
                "$rel must never coerce panel/anchor corner radius with min=1f against dynamic half-extent",
                src.contains(".coerceIn(1f, snap.panelRect.") ||
                    src.contains(".coerceIn(1f, snap.anchorBodyRect."),
            )
        }
        // Regression proof for real-device crash value: height = 1.999939f => half = 0.9999695f < 1f
        val halfH = (1.999939f * 0.5f).coerceAtLeast(0f)
        val clamped = 24f.coerceIn(0f, halfH)
        assertEquals(halfH, clamped, 1e-6f)
    }

    @Test
    fun postWaveVisualRegressionGuards_lockCapsuleWidthWaterfallSyncDarkSkylightAndDetailAccent() {
        val srcRoot = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader"),
            java.io.File("app/src/main/kotlin/com/squartor/reader"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader"),
        ).first { it.isDirectory }

        // 1. Top-left & top-right capsules must lock Tab 0/2 width to live flip threshold (isTab0BackVisualActive / isDualFaceBackChromeActive)
        val topLeftSrc = java.io.File(srcRoot, "MainTopLeftCapsule.kt").readText()
        assertTrue(
            "MainTopLeftCapsule must lock Tab 0 width & badge to isTab0BackVisualActive",
            topLeftSrc.contains("val isTab0BackVisualActive by remember(homeSearchFlipHost, isHomeSearchFace)") &&
                topLeftSrc.contains("val tab0W = if (isTab0BackVisualActive) tab0SearchW else tab0FrontW"),
        )
        val topRightSrc = java.io.File(srcRoot, "MainTopRightCapsule.kt").readText()
        assertTrue(
            "MainTopRightCapsule must lock Tab 0 width to isTab0BackVisualActive",
            topRightSrc.contains("val isTab0BackVisualActive by remember(homeSearchFlipHost, isHomeSearchFace)") &&
                topRightSrc.contains("val tab0RightWidthPx = if (isTab0BackVisualActive) tab0SearchRightWidthPx else tab0FrontRightWidthPx"),
        )

        // 2. Discover dark-mode back-face sheet must paint matching 0xFF0C0C11 top cool-black gradient during glide
        val overlaysSrc = java.io.File(srcRoot, "ui/screens/ReadingNowScreenOverlaysAndHelpers.kt").readText()
        assertTrue(
            "ReadingNowSearchBackFaceLayer must paint darkTopCoolBlackBrush (0xFF0C0C11) to avoid landing flash",
            overlaysSrc.contains("val darkTopCoolBlackBrush = remember(isLightTheme, darkTopCoolBlackHeightPx)") &&
                overlaysSrc.contains("val coolBlack = Color(0xFF0C0C11)"),
        )

        // 3. Waterfall slide cache must require exact slideFrameGen == sharedFrameGen lockstep (zero 1.8s jump)
        val chromeHostSrc = java.io.File(srcRoot, "MainChromeAndDockHost.kt").readText()
        val freshBlock = chromeHostSrc.substringAfter("fun isWaterfallSlideFresh(").substringBefore("fun canFastCopySharedWaterfall(")
        assertTrue(
            "isWaterfallSlideFresh must require exact slideFrameGen == sharedFrameGen without 1.8s stale tolerance",
            freshBlock.contains("waterfallSlideCache.slideFrameGen == waterfallSlideCache.sharedFrameGen") &&
                !freshBlock.contains("1.8f"),
        )
        val backdropSrc = java.io.File(srcRoot, "ui/screens/ReadingNowBackdrop.kt").readText()
        assertTrue(
            "ReadingNowBackdrop flowTracker must re-anchor on resume and cap single-frame step to <= 0.06f",
            backdropSrc.contains("if (flowTracker[2] != 0f)") &&
                backdropSrc.contains("if (rawDelta in 0f..0.06f)"),
        )

        // 4. Online comic detail chapter group chips & retry buttons must use cover-derived comicPalette.primary (never global app palette)
        val dirSrc = java.io.File(srcRoot, "ui/screens/OnlineDetailDirectorySections.kt").readText()
        val groupRowBlock = dirSrc.substringAfter("private fun OnlineDetailChapterGroupRow(")
            .substringBefore("internal fun OnlineDetailIncomingCommentsPreview(")
        assertTrue(
            "OnlineDetailChapterGroupRow must use palette.primary (comicPalette.primary == primarySolidBg)",
            groupRowBlock.contains("val solidAccentFill = palette.primary") &&
                !groupRowBlock.contains("resolveAppleSolidAccentFill"),
        )
        assertTrue(
            "onlineDetailBodyLowerItems must pass comicPalette to OnlineDetailChapterFilterControls",
            dirSrc.contains("palette = comicPalette,\n                    canvasBg = canvasBg,"),
        )
        val lowerCtrlSrc = java.io.File(srcRoot, "ui/screens/OnlineDetailLowerTabController.kt").readText()
        assertTrue(
            "OnlineDetailIncomingChaptersPreview must receive theme.comicPalette",
            lowerCtrlSrc.contains("palette = theme.comicPalette,"),
        )

        // 5. Real-time refraction redline: MainAppShell fallback bakeFrom must not throttle to 28ms,
        // and ShelfScreen tab-hide LaunchedEffect must keep waterfallTopPreBlur warm across tab switches.
        val shellSrc = java.io.File(srcRoot, "MainAppShell.kt").readText()
        val fallbackBakeBlock = shellSrc.substringAfter("rootPreBlur.bakeDualBands(")
            .substringAfter("else -> {")
            .substringBefore("ambientBackground = {")
        assertFalse(
            "MainAppShell fallback rootPreBlur.bakeFrom must not throttle refraction with minBakeIntervalMs",
            fallbackBakeBlock.contains("minBakeIntervalMs"),
        )
        val shelfSrc = java.io.File(srcRoot, "ui/screens/ShelfScreen.kt").readText()
        val shelfHideEffect = shelfSrc
            .substringAfter("LaunchedEffect(useShelfTopPreBlur, sharedTopChromeHost")
            .substringAfter("snapshotFlow {")
            .substringBefore("DisposableEffect(shelfTopPreBlur, waterfallTopPreBlur)")
        assertFalse(
            "ShelfScreen tab-hide LaunchedEffect must not release waterfallTopPreBlur on every tab hide",
            shelfHideEffect.contains("waterfallTopPreBlur.releaseOffscreen()"),
        )

        // 6. ShelfSeriesModal must only hide lead cover when leadBook itself is owned by Reader Hero
        // (never hide Vol 1 via unguarded hideForDoubleBack when a sibling volume is settling in Reader!)
        val seriesModalSrc = java.io.File(srcRoot, "ui/screens/ShelfSeriesModal.kt").readText()
        val seriesDragSrc = java.io.File(srcRoot, "ui/screens/ShelfSeriesGridAndDragCanvas.kt").readText()
        assertFalse(
            "ShelfSeriesModal & ShelfSeriesGridAndDragCanvas must not suppress lead cover via unguarded hideForDoubleBack",
            seriesModalSrc.contains("hideForDoubleBack") || seriesDragSrc.contains("hideForDoubleBack"),
        )

        // 7. Top-left & top-right capsules must hold syncedFaceBackRef to eliminate 1-frame settle width bloat
        assertTrue(
            "MainTopLeftCapsule & MainTopRightCapsule must guard dual-face settle with syncedFaceBackRef",
            topLeftSrc.contains("val syncedFaceBackRef = remember {") &&
                topLeftSrc.contains("syncedFaceBackRef[0] != backActive") &&
                topRightSrc.contains("val syncedFaceBackRef = remember {") &&
                topRightSrc.contains("syncedFaceBackRef[0] != backActive"),
        )

        // 8. Waterfall cover-to-slot mapping must index stable full bookIds (zero reshuffle on tile miss/load)
        val coverCacheSrc = java.io.File(srcRoot, "ui/glass/AmbientCoverColorCache.kt").readText()
        val waterfallRendererSrc = java.io.File(srcRoot, "ui/glass/AmbientShaderAndAuroraLayers.kt").readText()
        assertTrue(
            "waterfallSharpTileCache must hold >= 160 tiles and renderer must index stable bookIds scratch pools",
            coverCacheSrc.contains("LruCache<String, Bitmap>(160)") &&
                waterfallRendererSrc.contains("val slotBmps: Array<Bitmap?> =") &&
                waterfallRendererSrc.contains("val evenPoolCount = if (useParityPools) (bookCount + 1) / 2 else 0"),
        )
    }

    @Test
    fun realDeviceVideoRegressionGuards_seriesDoubleBack_discoverArrival_andSubpagePopoverEviction() {
        val candidates = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader"),
            java.io.File("app/src/main/kotlin/com/squartor/reader"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader"),
        )
        val srcRoot = candidates.first { it.isDirectory }

        // 1. Video 1: Series double-back must never fire retarget on already-landed Reader settle tails
        //    and must never crossfade a sibling volume into a duplicate Vol 1 while SeriesModal is still rendered.
        val heroCoordSrc = java.io.File(srcRoot, "MainReaderHeroCoordinator.kt").readText()
        assertTrue(
            "MainReaderHeroCoordinator must skip Series double-back retarget and cancel tail when Reader Hero already visually landed",
            heroCoordSrc.contains("heroExpandX.value <= 0.04f") &&
                heroCoordSrc.contains("heroExpandY.value <= 0.04f") &&
                heroCoordSrc.contains("heroBackdropDepth.value <= 0.08f") &&
                heroCoordSrc.contains("cancelledSettledSeriesTail = true") &&
                heroCoordSrc.contains("springsJob?.cancel()"),
        )
        val heroTransSrc = java.io.File(srcRoot, "MainHeroTransitions.kt").readText()
        assertTrue(
            "MainHeroTransitions must suppress doubleBackLeadBook while shelfSeriesSheetRenderedState is still true",
            heroTransSrc.contains("if (isDoubleBackSeriesClosing && !shelfSeriesSheetRenderedState.value)") &&
                heroTransSrc.contains("val siblingDoubleBackWhileSeriesRendered ="),
        )

        // 2. Video 2: Active Discover flip must never be suppressed by an incoming tab-slide's sub-pixel tail;
        //    DualFaceBackSheetTransitTopBar Frame-0 fallback must use windowHeightPx (never Row.size.height);
        //    Front-face ReadingNow preload must pause while Discover is flipping/active.
        val topBarCompSrc = java.io.File(srcRoot, "MainSharedTopBarComponents.kt").readText()
        assertTrue(
            "resolveActiveDualFaceFlipProgress must allow active flip progress through tab-slide settle tail",
            topBarCompSrc.contains("raw !in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH"),
        )
        assertTrue(
            "DualFaceBackSheetTransitTopBar must fall back to windowHeightPx (not Row size.height) on Frame 0",
            topBarCompSrc.contains("val windowHeightPx = LocalWindowInfo.current.containerSize.height.toFloat()") &&
                topBarCompSrc.contains("?: windowHeightPx"),
        )
        val miniDockSrc = java.io.File(srcRoot, "ui/screens/FloatingBottomMiniDock.kt").readText()
        assertTrue(
            "FloatingBottomMiniDock must let active target-tab dual-face flip override incoming tab-slide settle tail",
            miniDockSrc.contains("fun isTargetTabDualFaceFlippingNow(): Boolean") &&
                miniDockSrc.contains("isTabPagerTransitioningState.value && !isTargetTabDualFaceFlippingNow()"),
        )
        val readingNowSrc = java.io.File(srcRoot, "ui/screens/ReadingNowScreen.kt").readText()
        assertTrue(
            "ReadingNowScreen preload must pause while Discover flip is active",
            readingNowSrc.contains("preloadFlipHost.flipProgressState.floatValue > DUAL_FACE_FLIP_REST_LOW"),
        )

        // 3. Video 3: Root full-screen subpages (Recent Reading, etc.) must immediately dismiss & evict
        //    all z=69f popovers/closing anchor portals so Tab 0 top-right capsules never float over subpages.
        val popoverSrc = java.io.File(srcRoot, "ui/glass/LiquidGlassPopover.kt").readText()
        assertTrue(
            "VitroPopoverHostState must expose dismissAndEvictAll()",
            popoverSrc.contains("internal fun dismissAndEvictAll()"),
        )
        val modalsSrc = java.io.File(srcRoot, "MainModalsAndHelpers.kt").readText()
        assertTrue(
            "MainModalsAndHelpers must call popoverHostState.dismissAndEvictAll() when root subpage covers root",
            modalsSrc.contains("popoverHostState.dismissAndEvictAll()") &&
                modalsSrc.contains("popoverSubpageFlipHost?.showRecentReadingPageState?.value == true"),
        )
        val topRightSrc = java.io.File(srcRoot, "MainTopRightCapsule.kt").readText()
        assertTrue(
            "MainTopRightCapsule must auto-dismiss WebDAV menu when Recent Reading or Comic Updates opens",
            topRightSrc.contains("homeSearchFlipHost?.showRecentReadingPageState?.value != true"),
        )

        // 4. DualFace waterfall pause/visibility gates must align strictly on DUAL_FACE_FLIP_REST_LOW
        //    (never 0.0015f ahead of ReadingNowScreen exiting drawDualFaceFlipCachedFace).
        val appShellSrc = java.io.File(srcRoot, "MainAppShell.kt").readText()
        val chromeHostSrc = java.io.File(srcRoot, "MainChromeAndDockHost.kt").readText()
        assertFalse(
            "MainAppShell & MainChromeAndDockHost must not hardcode 0.0015f ahead of DUAL_FACE_FLIP_REST_LOW",
            appShellSrc.contains("flipProgressState.floatValue > 0.0015f") ||
                appShellSrc.contains("flipT > 0.0015f") ||
                chromeHostSrc.contains("flipProgressState.floatValue <= 0.0015f"),
        )
    }

    @Test
    fun wave5RenderThreadAndFboGuards_eliminateCascadingDirtyAndRedundantAgsl() {
        val candidates = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader"),
            java.io.File("app/src/main/kotlin/com/squartor/reader"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader"),
        )
        val srcRoot = candidates.first { it.isDirectory }

        // 1. SharedPreBlurredBackdrop must split topBakeVersion / bottomBakeVersion & expose directBottomLayer
        val preBlurSrc = java.io.File(srcRoot, "ui/glass/SharedPreBlurredBackdrop.kt").readText()
        assertTrue(
            "SharedPreBlurredBackdrop must split topBakeVersion/bottomBakeVersion and guard Tab0/Top outputLayer records",
            preBlurSrc.contains("var topBakeVersion: Long = 0L") &&
                preBlurSrc.contains("var bottomBakeVersion: Long = 0L") &&
                preBlurSrc.contains("fun canDirectSampleTab0Bottom(") &&
                preBlurSrc.contains("val tab0OutputLayoutMatches =") &&
                preBlurSrc.contains("val topOutputLayoutMatches ="),
        )
        val fusedDockSrc = java.io.File(srcRoot, "ui/glass/SinglePassAgslFusedDockGlass.kt").readText()
        val singleGlassSrc = java.io.File(srcRoot, "ui/glass/SinglePassAgslLiquidGlass.kt").readText()
        assertTrue(
            "Bottom glass consumers must directly sample directBottomLayer gated on bottomBakeVersion",
            fusedDockSrc.contains("h.canDirectSampleTab0Bottom(clampedSample.y, boxH.toFloat())") &&
                fusedDockSrc.contains("h.bottomBakeVersion") &&
                singleGlassSrc.contains("h.canDirectSampleTab0Bottom(sampledRel.y, size.height)") &&
                singleGlassSrc.contains("h.bottomBakeVersion"),
        )

        // 2. Both ReadingNow and Shelf halftone/obsidian AGSL canvases stay Auto (avoiding extra 7MB
        //    full-res Offscreen FBOs on every non-bake idle frame & dual-wipe transitions), while
        //    ReadingNow's halftone/obsidian shaders early-out gutters (`maxCVal > 0.014`) & lower band (`v < 0.47`).
        val rnBackdropSrc = java.io.File(srcRoot, "ui/screens/ReadingNowBackdrop.kt").readText()
        val shelfCanvasesSrc = java.io.File(srcRoot, "ui/screens/ShelfAdaptiveHeaderCanvases.kt").readText()
        assertTrue(
            "ReadingNow & Shelf AGSL canvases avoid redundant Offscreen FBOs and ReadingNow has exact shader early-outs",
            !rnBackdropSrc.contains("compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen") &&
                !shelfCanvasesSrc.contains("compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen") &&
                rnBackdropSrc.contains("if (maxCVal > 0.014)") &&
                rnBackdropSrc.contains("if (v < 0.47)"),
        )
        val popoverSrc = java.io.File(srcRoot, "ui/glass/SinglePassAgslPopoverGlass.kt").readText()
        val morphHostSrc = java.io.File(srcRoot, "ui/reader/ReaderMorphingSheetHost.kt").readText()
        val inkPetSrc = java.io.File(srcRoot, "ui/screens/ShelfMiniDockInkPetRenderer.kt").readText()
        assertTrue(
            "GPU guards: FusedDock avoids redundant Offscreen post-copy, Popover 0.25x thickMix + shadow early-out, Sheet close Offscreen freeze, and InkPet quiet-idle 27ms sync",
            !fusedDockSrc.contains("bakedPostLayer") &&
                popoverSrc.contains("val useLowResMix = useDownsampledThickBlur &&") &&
                popoverSrc.contains("sd < (uShadow.x * 4.5 + abs(uShadow.y) + 4.0)") &&
                morphHostSrc.contains("sheetContentFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen") &&
                inkPetSrc.contains("val curBucket = nowNanos / intervalNanos") &&
                inkPetSrc.contains("computeInkPetQuietIdleIntervalNanos("),
        )

        // 3. ShelfScreen must NOT force unthrottled 0ms pre-blur during tab transitions or hidden state
        val shelfSrc = java.io.File(srcRoot, "ui/screens/ShelfScreen.kt").readText()
        assertFalse(
            "ShelfScreen forceImmediate must not fire on shelfRootPagerTransState or hidden Shelf",
            shelfSrc.contains("val forceImmediate = shelfRootPagerTransState?.value == true"),
        )

        // 4. FloatingScrollEdgeFade must cache top/bottom band DisplayLists & early-exit < 0.25px radial blur
        val scrollFadeSrc = java.io.File(srcRoot, "ui/glass/FloatingScrollEdgeFade.kt").readText()
        assertTrue(
            "FloatingScrollEdgeFade must cache band DisplayList records and skip <0.25px 13-tap blur",
            scrollFadeSrc.contains("val bandRecordCache = remember") &&
                scrollFadeSrc.contains("(blurR < 0.25) ? uContent.eval(fragCoord)"),
        )

        // 5. TopBar capsules must decouple pure foreground layer recording from live veil/width draws
        val leftCapSrc = java.io.File(srcRoot, "MainTopLeftCapsule.kt").readText()
        val rightCapSrc = java.io.File(srcRoot, "MainTopRightCapsule.kt").readText()
        assertTrue(
            "MainTopLeftCapsule & MainTopRightCapsule must decouple Child A foreground recorder from Child B veil/blit",
            leftCapSrc.contains("// Child A: Pure foreground recorder (`leftFgLayer`)") &&
                rightCapSrc.contains("// Child A: Pure foreground recorder (`rightFgLayer`)"),
        )

        // 6. ShelfSeriesModal must gate dialog composite capture on forceFreshBake / sizeChanged
        val seriesModalSrc = java.io.File(srcRoot, "ui/screens/ShelfSeriesModal.kt").readText()
        assertTrue(
            "ShelfSeriesModal must gate capture/composite records on needsCompositeRecord",
            seriesModalSrc.contains("val needsCompositeRecord = forceFreshBake ||"),
        )

        // 7. ShelfBookGridTiles must lazily allocate cardLayer (series stacks only) and share density-cached stack draw metrics
        val gridTilesSrc = java.io.File(srcRoot, "ui/screens/ShelfBookGridTiles.kt").readText()
        assertTrue(
            "ShelfBookGridTiles must lazily create GraphicsLayer and share density-cached stackDrawMetrics",
            gridTilesSrc.contains("val lazyCardLayerRef = if (volumeCount > 1)") &&
                gridTilesSrc.contains("val stackDrawMetrics = obtainShelfGridStackDrawMetrics(tileDensity.density)") &&
                gridTilesSrc.contains("var everEnteredSelectionMode by remember"),
        )

        // 8. Micro-alloc & JNI uniform dirty guards
        val helpersSrc = java.io.File(srcRoot, "ui/glass/SharedPreBlurredBackdropHelpers.kt").readText()
        val contactSrc = java.io.File(srcRoot, "ui/glass/LiquidGlassContactGroup.kt").readText()
        val appShellSrc2 = java.io.File(srcRoot, "MainAppShell.kt").readText()
        assertTrue(
            "Wave 5 micro-allocation and JNI dirty-checks must be wired",
            helpersSrc.contains("state.lastBridgeArgb != bridgeArgb") &&
                rnBackdropSrc.contains("abs(transitionShader.lastResW - resW) > 0.25f") &&
                contactSrc.contains("if (drawCache.cachedLightAngle != g.lightAngle)") &&
                appShellSrc2.contains("val frameHeroPatchSigRef = remember"),
        )
    }

    @Test
    fun round1MainThreadStallEliminationGuards_annotationsStatsReaderAndColdLaunch() {
        val srcRoot = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader"),
            java.io.File("app/src/main/kotlin/com/squartor/reader"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader"),
        ).first { it.isDirectory }

        // 1. BookMangaDetector must cache chapter-list decisions in O(1) WeakHashMap and compute perPage once
        val detectorSrc = java.io.File(srcRoot, "data/BookMangaDetector.kt").readText()
        assertTrue(
            "BookMangaDetector must cache per-chapter-list classification and avoid duplicate regex pass",
            detectorSrc.contains("private val perPageTitleCache = WeakHashMap<List<*>, Boolean>()") &&
                detectorSrc.contains("private val mangaDecisionCache = WeakHashMap<List<*>, HashMap<Long, Boolean>>()") &&
                detectorSrc.contains("private fun computeIsDefinitelyProseBook(book: BookEntry, hasPerPageTitles: Boolean)"),
        )

        // 2. Annotations aggregation must skip empty books, deduplicate via filterPeriodAnnotationsAggregation,
        //    and read animated top/bottom padding via State<Dp> instead of recomposing full wall root
        val aggSrc = java.io.File(srcRoot, "ui/screens/StatsAnnotationsModelsAndAggregation.kt").readText()
        val annotWallSrc = java.io.File(srcRoot, "ui/screens/StatsAnnotationsWall.kt").readText()
        val statsSrc = java.io.File(srcRoot, "ui/screens/StatsScreen.kt").readText()
        assertTrue(
            "Annotations must skip 0-item books, reuse precomputedPeriodAggregation, and read padding via State<Dp>",
            aggSrc.contains("if (book.bookmarks.isEmpty() && bookAnnotations.isNullOrEmpty()) continue") &&
                aggSrc.contains("internal fun filterPeriodAnnotationsAggregation(") &&
                annotWallSrc.contains("precomputedPeriodAggregation: StatsAnnotationsAggregation? = null") &&
                annotWallSrc.contains("topBarPaddingState: State<Dp>? = null") &&
                statsSrc.contains("precomputedPeriodAggregation = sharedPeriodAgg"),
        )

        // 3. StatsScreen / PosterWall must pre-warm typographic covers off-thread, binary-search title size,
        //    and pre-index bookStats by date + cache resolveLibrarySeriesBuckets across period toggles
        val typoSrc = java.io.File(srcRoot, "ui/screens/StatsTypographicCoverCache.kt").readText()
        val posterCanvasSrc = java.io.File(srcRoot, "ui/screens/StatsPosterWallCanvas.kt").readText()
        val posterRenderSrc = java.io.File(srcRoot, "ui/screens/StatsPosterWallRenderer.kt").readText()
        val statsModelsSrc = java.io.File(srcRoot, "ui/screens/StatsModelsAndData.kt").readText()
        assertTrue(
            "Stats PosterWall must use async typographic prewarm, binary-search title sizing, and O(N) date index",
            typoSrc.contains("fun getCached(") &&
                typoSrc.contains("fun prewarmBatch(") &&
                posterCanvasSrc.contains("StatsTypographicCoverCache.getCached(") &&
                posterCanvasSrc.contains("StatsTypographicCoverCache.prewarmBatch(") &&
                posterRenderSrc.contains("val mid = (lo + hi) ushr 1") &&
                statsModelsSrc.contains("val bookEntriesByDate = HashMap<String, ArrayList<Pair<String, Int>>>") &&
                statsSrc.contains("val librarySeriesResolution = remember(books) { resolveLibrarySeriesBuckets(books) }"),
        )

        // 4. First Reader Hero open must pre-warm fixed-layout metadata on Dispatchers.IO & bypass File.exists on hit
        val readerSrc = java.io.File(srcRoot, "ui/reader/ReaderScreen.kt").readText()
        val startupSrc = java.io.File(srcRoot, "ui/state/AppViewModelOnlineAndStartup.kt").readText()
        assertTrue(
            "ReaderScreen & startup must pre-warm EPUB fixedLayoutCache off-thread and skip File.exists on warm hit",
            readerSrc.contains("val prewarmedLocalFixedLayoutMeta = remember(") &&
                startupSrc.contains("val fixedLayoutPrewarmTargets = buildList"),
        )

        // 5. Cold launch delayed tasks must be staggered clear of the 1.0s-1.6s window
        val tabsHostSrc = java.io.File(srcRoot, "MainTabsHost.kt").readText()
        val readingNowSrc = java.io.File(srcRoot, "ui/screens/ReadingNowScreen.kt").readText()
        assertTrue(
            "Cold launch prewarm and back-face mount delays must be staggered clear of the 1.0s-1.6s collision window",
            tabsHostSrc.contains("delay(if (homeCoverBurstGen <= 1) 2_400L else 360L)") &&
                readingNowSrc.contains("kotlinx.coroutines.delay(1_850L)") &&
                startupSrc.contains("delay(2_800L)"),
        )
    }

    @Test
    fun round2And3DetailTabAndReversibleThickGlassGuards() {
        val srcRoot = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader"),
            java.io.File("app/src/main/kotlin/com/squartor/reader"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader"),
        ).first { it.isDirectory }

        // 1. OnlineComicDetail AGSL pool + curtain dirty-check + zero main-thread Thread.sleep
        val detailEffectSrc = java.io.File(srcRoot, "ui/glass/WaterfallCoverBackdropEffect.kt").readText()
        val webComicSrc = java.io.File(srcRoot, "comic/WebComicStreamEngine.kt").readText()
        assertTrue(
            "Detail waterfall shaders must be pooled and WaveCurtain must cache refractLayer/RenderEffect",
            detailEffectSrc.contains("internal object WaterfallCoverAgslShaderPool") &&
                detailEffectSrc.contains("private class WaveCurtainAgslDrawCache") &&
                detailEffectSrc.contains("if (geoChanged)") &&
                !webComicSrc.contains("Thread.sleep(350L)"),
        )

        // 2. TopBar capsules must isolate Child A and Child B on separate RenderNodes
        val leftCapSrc = java.io.File(srcRoot, "MainTopLeftCapsule.kt").readText()
        val rightCapSrc = java.io.File(srcRoot, "MainTopRightCapsule.kt").readText()
        assertTrue(
            "TopBar capsules must place .graphicsLayer() on Child A to decouple foreground recording from Child B",
            leftCapSrc.contains("Child A: Pure foreground recorder (`leftFgLayer`) — isolated on its own RenderNode") &&
                rightCapSrc.contains("Child A: Pure foreground recorder (`rightFgLayer`) — isolated on its own RenderNode"),
        )

        // 3. Tab 0 Discover exit must reuse recorded Discover snapshot instead of unconditional dirtying
        val tabsContentSrc = java.io.File(srcRoot, "MainTabsContent.kt").readText()
        val chromeDockSrc = java.io.File(srcRoot, "MainChromeAndDockHost.kt").readText()
        assertTrue(
            "TabPageLayerCache must track recordedComicFace so Discover exits reuse fresh snapshots",
            tabsContentSrc.contains("var recordedComicFace: Boolean = false") &&
                chromeDockSrc.contains("val tab0FaceMismatched = tab0Cache.recordedComicFace != isSearchFaceNow || tab0MidFlip"),
        )

        // 4. Popover thick-glass downsampled pre-blur must remain cleanly toggleable for 1-line rollback,
        //    ReaderScreen must prewarm popover AGSL on idle, and Gallery must hoist one shared shimmer
        val popoverAgslSrc = java.io.File(srcRoot, "ui/glass/SinglePassAgslPopoverGlass.kt").readText()
        val readerSrc = java.io.File(srcRoot, "ui/reader/ReaderScreen.kt").readText()
        val gallerySrc = java.io.File(srcRoot, "ui/reader/ReaderImagesGalleryPanel.kt").readText()
        assertTrue(
            "Reversible downsampled thick-glass blur, idle AGSL prewarm, and single shared gallery shimmer must be wired",
            popoverAgslSrc.contains("internal const val USE_DOWNSAMPLED_POPOVER_THICK_GLASS_BLUR: Boolean =") &&
                popoverAgslSrc.contains("internal fun prewarmPopoverAgslShader()") &&
                readerSrc.contains("prewarmPopoverAgslShader()") &&
                gallerySrc.contains("val pendingThumbLoadCount = remember { mutableIntStateOf(0) }"),
        )
    }

    @Test
    fun battle2bVisualBugsAndColdBookPostIdleGuards() {
        val srcRoot = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader"),
            java.io.File("app/src/main/kotlin/com/squartor/reader"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader"),
        ).first { it.isDirectory }

        val mainShellSrc = java.io.File(srcRoot, "MainAppShell.kt").readText()
        val flipHostSrc = java.io.File(srcRoot, "ui/screens/HomeSearchFlipHost.kt").readText()
        val detailPageSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailPage.kt").readText()
        val detailBodySrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailBodyAndOverlays.kt").readText()
        val subpagesSrc = java.io.File(srcRoot, "MainSubpagesLayer.kt").readText()
        val tabsContentSrc = java.io.File(srcRoot, "MainTabsContent.kt").readText()
        val statsChromeSrc = java.io.File(srcRoot, "ui/screens/UncroppedPosterCanvasLayout.kt").readText()
        val heroTransSrc = java.io.File(srcRoot, "MainReaderHeroTransitions.kt").readText()
        val gpuBakerSrc = java.io.File(srcRoot, "ui/glass/HardwareBitmapGpuBaker.kt").readText()
        val searchFaceSrc = java.io.File(srcRoot, "ui/screens/ReadingNowOnlineComicSearchFace.kt").readText()
        val tabsHostSrc = java.io.File(srcRoot, "MainTabsHost.kt").readText()

        // Bug 1: Shelf Detail close must track live scrolled Shelf bounds, detect movement, and hand off/fade cleanly
        assertTrue(
            "Shelf Detail close & retiring flights must resolve live Shelf cover bounds",
            flipHostSrc.contains("internal var shelfBookBoundsResolver:") &&
                mainShellSrc.contains("chromeState.homeSearchFlipHost.shelfBookBoundsResolver =") &&
                detailPageSrc.contains("fun resolveHostLiveCoverRect(") &&
                detailPageSrc.contains("val movedThisFrame = liveNow != null") &&
                subpagesSrc.contains("homeSearchFlipHost.shelfBookBoundsResolver?.invoke(sourceBookId)"),
        )

        // Bug 2: showSharedTopWaterfallState must not spuriously toggle on readerFullyOpaqueState, and
        // StageWaterfallGpuBakeSession must keep a dedicated HardwareRenderer across Reader blur bakes
        val showWfStart = mainShellSrc.indexOf("val showSharedTopWaterfallState = remember")
        val showWfEnd = mainShellSrc.indexOf("val needRootBackdrop", startIndex = showWfStart.coerceAtLeast(0))
        assertTrue("showSharedTopWaterfallState block must exist", showWfStart >= 0 && showWfEnd > showWfStart)
        val showWfBlock = mainShellSrc.substring(showWfStart, showWfEnd)
        assertTrue(
            "showSharedTopWaterfallState must not drop Box(937) on readerFullyOpaqueState toggles",
            !showWfBlock.contains("!readerFullyOpaqueState.value"),
        )
        assertTrue(
            "StageWaterfallGpuBakeSession must own a dedicated HardwareRenderer",
            gpuBakerSrc.contains("private var sessionRenderer: HardwareRenderer? = null") &&
                !gpuBakerSrc.contains("HardwareBitmapGpuBaker.bindWorkerSurface(renderer, activeReader.surface)"),
        )

        // Bug 3: TabTransitionCoordinator must snap-settle lingering slide tails on immediate dual-face entry
        assertTrue(
            "TabTransitionCoordinator must snap-settle on Tab 2 AnnotationsWall / Tab 0 Discover entry",
            tabsContentSrc.contains("fun snapSettleIfLandingInto(targetTab: Int): Boolean") &&
                statsChromeSrc.contains("onBeforeToggleWallFace?.invoke()") &&
                mainShellSrc.contains("chromeState.statsAdaptiveChromeHost.onBeforeToggleWallFace =") &&
                mainShellSrc.contains("tabCoord.snapSettleIfLandingInto(snapTab)"),
        )

        // Bug 4: Rapid Detail re-tap must reuse warm backdrop freeze & never defer L1 at tAvg >= 0.02f
        assertTrue(
            "Rapid Detail re-launch must reuse warm freeze pyramid and avoid sharp Home flash",
            heroTransSrc.contains("val isDetailToDetailReuse = hasActiveDetailDepth") &&
                heroTransSrc.contains("var bakedLevelThisFrame = !canReuse && tAvg < 0.02f") &&
                !heroTransSrc.contains("var bakedLevelThisFrame = !canReuse && tAvg < 0.18f"),
        )

        // Perf 5 & 6: Cold-book Frame-0 prebake, cold header glyph Offscreen, 1/4-res L2/L3 blur, and warm Shelf bitmap
        assertTrue(
            "Cold-book Detail open and post-idle Shelf/Home transitions must preserve zero-stall caches",
            mainShellSrc.contains("com.squartor.reader.ui.glass.prewarmDetailWaterfallBackdrop(") &&
                searchFaceSrc.contains("com.squartor.reader.ui.glass.prewarmDetailWaterfallBackdrop(") &&
                detailBodySrc.contains("useHeaderOpenScaleCacheProvider:") &&
                heroTransSrc.contains("val qW = (wPx / 4).coerceAtLeast(1)") &&
                !tabsHostSrc.contains("if (settledTab == 1) {"),
        )

        // Round 2b follow-ups:
        // 1. Detail close freeze stage must NEVER mutate closeFreezeReadyState inside drawWithContent
        //    (otherwise Sibling B parks itself alpha=0f on Close Frame 0 while Sibling A is still alpha=0f).
        val detailHostSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailHost.kt").readText()
        val drawContentStart = detailHostSrc.indexOf("if (closingNow && (originContainer != null || suppressCloseHeroFlight))")
        val drawContentEnd = detailHostSrc.indexOf("warmReq != detailTransitionFreezeState.lastHandledWarmTick", startIndex = drawContentStart.coerceAtLeast(0))
        assertTrue("Detail close drawWithContent block must exist", drawContentStart >= 0 && drawContentEnd > drawContentStart)
        val closeDrawBlock = detailHostSrc.substring(drawContentStart, drawContentEnd)
            .lineSequence()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(
            "OnlineComicDetailCloseFreezeStage must not set closeFreezeReadyState.value = true inside drawWithContent",
            !closeDrawBlock.contains("closeFreezeReadyState.value = true") &&
                detailPageSrc.contains("var deferredSiblingAHandoff = false"),
        )

        // 2. Reader Hero close on Tab 1 Shelf must retain lastKnownShelfRectRef and run shelfScrollWatcher
        val heroCoordSrc = java.io.File(srcRoot, "MainReaderHeroCoordinator.kt").readText()
        val mainHeroSrc = java.io.File(srcRoot, "MainHeroTransitions.kt").readText()
        assertTrue(
            "Reader Hero close on Shelf must track lastKnownShelfRectRef and fade/hand off on fast scroll",
            mainHeroSrc.contains("val lastKnownShelfRectRef = remember(readerBook.id, startRect)") &&
                mainHeroSrc.contains("targetRect ?: lastKnownShelfRectRef[0]") &&
                heroCoordSrc.contains("val shelfScrollWatcher = if (trackShelfScrollHandoff)") &&
                heroCoordSrc.contains("heroOffscreenCloseAlpha.animateTo("),
        )

        // Round 2d (S61223-04164846):
        // 1. Cross-book Detail switch (Book A -> Book B) must NEVER reuse Book A's hidden-slot freeze,
        //    must key OnlineComicDetailFullScreenContent by canonical activeKey, must release Book A's
        //    detailHeroBookIdState on switch, and retiring Detail flights must draw down to t=0f above Home.
        val modelsCacheSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailModelsAndCache.kt").readText()
        val retiringBlockStart = modelsCacheSrc.indexOf("internal fun RetiringOnlineComicDetailOverlayLayer(")
        val retiringBlockEnd = modelsCacheSrc.indexOf("internal const val CHAPTER_RANGE_SIZE", startIndex = retiringBlockStart.coerceAtLeast(0))
        assertTrue("RetiringOnlineComicDetailOverlayLayer must exist", retiringBlockStart >= 0 && retiringBlockEnd > retiringBlockStart)
        val retiringCode = modelsCacheSrc.substring(retiringBlockStart, retiringBlockEnd)
            .lineSequence()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(
            "Cross-book Detail switch must isolate Book A vs Book B freeze, key content by activeKey, and draw retiring flights to t=0f",
            heroTransSrc.contains("heroUnifiedFreezeState.detailSourceKey == activeDetailSourceKey") &&
                detailHostSrc.contains("androidx.compose.runtime.key(activeKey)") &&
                flipHostSrc.contains("activeDetailSummaryKeyState.value = nextKey") &&
                flipHostSrc.contains("detailHeroBookIdState.value = null") &&
                searchFaceSrc.contains("flipHost.launchRootOnlineDetail(") &&
                retiringCode.contains(".zIndex(64.5f)") &&
                !retiringCode.contains("if (t <= 0.002f) return@drawBehind"),
        )

        // 2. Detail wave curtain height must be decoupled from synopsis height (zero wave bake churn),
        //    and all idle toImageBitmap() promotions must serialize via IdleGpuPromoteGate with quarter-first pyramid.
        val readingNowSrc = java.io.File(srcRoot, "ui/screens/ReadingNowScreen.kt").readText()
        assertTrue(
            "Detail wave height must be synopsis-independent and idle GPU promotions must serialize via IdleGpuPromoteGate",
            detailBodySrc.contains("val waveCurtainHeightDp = floorEndYDp + 18.dp") &&
                detailBodySrc.contains(".height(waveCurtainHeightDp)") &&
                heroCoordSrc.contains("internal object IdleGpuPromoteGate") &&
                heroTransSrc.contains("heroUnifiedSharpQuarterLayer.toImageBitmap()") &&
                heroTransSrc.contains("IdleGpuPromoteGate.withLockYieldingFrame(") &&
                detailPageSrc.contains("IdleGpuPromoteGate.withLockYieldingFrame(") &&
                mainShellSrc.contains("IdleGpuPromoteGate.withLockYieldingFrame(") &&
                tabsHostSrc.contains("IdleGpuPromoteGate.withLockYieldingFrame(") &&
                readingNowSrc.contains("IdleGpuPromoteGate.withLockYieldingFrame("),
        )
    }

    @Test
    fun renderPerfFpsHud_batteryPowerHelpersNormalizeUnitsAndFormatAccurately() {
        // Invalid / zero current -> 0 uA & null watts
        assertEquals(0L, com.squartor.reader.ui.glass.normalizeBatteryCurrentMicroAmps(Int.MIN_VALUE))
        assertEquals(0L, com.squartor.reader.ui.glass.normalizeBatteryCurrentMicroAmps(0))
        assertEquals(null, com.squartor.reader.ui.glass.computeBatteryPowerWatts(0L, 4200))

        // Qualcomm microamp negative discharge (-600,000 uA @ 4,100 mV = 2.46W)
        val uA = com.squartor.reader.ui.glass.normalizeBatteryCurrentMicroAmps(-600_000)
        assertEquals(600_000L, uA)
        val w = com.squartor.reader.ui.glass.computeBatteryPowerWatts(uA, 4_100)!!
        assertEquals(2.46, w, 0.001)
        assertEquals("2.46W", com.squartor.reader.ui.glass.formatPowerHudBadge(w, isCharging = false))
        assertEquals("⚡2.46W", com.squartor.reader.ui.glass.formatPowerHudBadge(w, isCharging = true))

        // Legacy mA kernel (-550 mA -> 550,000 uA @ 4V scale -> 2.20W)
        val mAToUa = com.squartor.reader.ui.glass.normalizeBatteryCurrentMicroAmps(-550)
        assertEquals(550_000L, mAToUa)
        val wVolt = com.squartor.reader.ui.glass.computeBatteryPowerWatts(mAToUa, 4)!!
        assertEquals(2.20, wVolt, 0.001)

        // High-watt fast charge (>= 10W formats to 1 decimal)
        assertEquals("⚡18.5W", com.squartor.reader.ui.glass.formatPowerHudBadge(18.52, isCharging = true))

        // Unrealistic spike rejected safely
        assertEquals(null, com.squartor.reader.ui.glass.computeBatteryPowerWatts(99_000_000L, 4_200))
    }

    @Test
    fun homeSearchFlipHost_resolveActiveBookBoundsPrioritizesOpenSubpagesOverShelf() {
        val app = RuntimeEnvironment.getApplication()
        val host = com.squartor.reader.ui.screens.HomeSearchFlipHost(app)
        val shelfRect = androidx.compose.ui.geometry.Rect(10f, 20f, 110f, 160f)
        val recentRect = androidx.compose.ui.geometry.Rect(30f, 40f, 130f, 180f)
        val updatesRect = androidx.compose.ui.geometry.Rect(50f, 60f, 150f, 200f)
        host.shelfBookBoundsResolver = { if (it == "b1") shelfRect else null }
        host.recentReadingBookBoundsResolver = { if (it == "b1") recentRect else null }
        host.updatesBookBoundsResolver = { if (it == "b1") updatesRect else null }

        // Tab 0 idle -> inactive
        assertFalse(host.isScrollableBookListActive(selectedTab = 0))
        assertEquals(null, host.resolveActiveBookBounds("b1", selectedTab = 0))

        // Tab 1 Shelf -> resolves Shelf rect
        assertTrue(host.isScrollableBookListActive(selectedTab = 1))
        assertEquals(shelfRect, host.resolveActiveBookBounds("b1", selectedTab = 1))

        // Recent Reading subpage active over Tab 0 -> resolves Recent Reading rect
        host.showRecentReadingPageState.value = true
        assertTrue(host.isScrollableBookListActive(selectedTab = 0))
        assertEquals(recentRect, host.resolveActiveBookBounds("b1", selectedTab = 0))
        host.showRecentReadingPageState.value = false

        // Updates subpage active over Tab 0 -> resolves Updates rect
        host.showComicUpdatesPageState.value = true
        assertTrue(host.isScrollableBookListActive(selectedTab = 0))
        assertEquals(updatesRect, host.resolveActiveBookBounds("b1", selectedTab = 0))
    }

    @Test
    fun round2e_shelfDoubleReorderStatsFocusResidueSubpageScrollGrid3AndPowerHudContractsHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val tabsContentSrc = java.io.File(srcRoot, "MainTabsContent.kt").readText()
        val shelfPagerSrc = java.io.File(srcRoot, "ui/screens/ShelfBookGridPager.kt").readText()
        val heroCoordSrc = java.io.File(srcRoot, "MainReaderHeroCoordinator.kt").readText()
        val detailPageSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailPage.kt").readText()
        val recentPageSrc = java.io.File(srcRoot, "ui/screens/RecentReadingFullScreenPage.kt").readText()
        val recentCompSrc = java.io.File(srcRoot, "ui/screens/RecentReadingComponents.kt").readText()
        val updatesCompSrc = java.io.File(srcRoot, "ui/screens/OnlineComicUpdatesComponents.kt").readText()
        val updatesExtraSrc = java.io.File(srcRoot, "ui/screens/OnlineComicUpdatesExtras.kt").readText()
        val heroTransSrc = java.io.File(srcRoot, "MainReaderHeroTransitions.kt").readText()
        val shelfCompSrc = java.io.File(srcRoot, "ui/screens/ShelfComponents.kt").readText()
        val shelfTilesSrc = java.io.File(srcRoot, "ui/screens/ShelfBookGridTiles.kt").readText()
        val shelfRowsSrc = java.io.File(srcRoot, "ui/screens/ShelfComponentsRows.kt").readText()
        val heroSpecSrc = java.io.File(srcRoot, "HeroMotionSpec.kt").readText()
        val browseCardsSrc = java.io.File(srcRoot, "ui/screens/OnlineBrowseCards.kt").readText()
        val perfLabSrc = java.io.File(srcRoot, "ui/glass/RenderPerfLab.kt").readText()

        // 1. Shelf offscreen reorder must commit synchronously without staged dissolve or placement spring
        assertTrue(
            "Shelf must pass settled tab state and suppress offscreen staged/placement reorder animations",
            tabsContentSrc.contains("tab1SettledForReorderState") &&
                shelfPagerSrc.contains("if (sortChangedNow || !allowStagedReorderAnimation)") &&
                shelfPagerSrc.contains("suppressPlacementAnim = sortChangedNow || !allowStagedReorderAnimation") &&
                shelfPagerSrc.contains("latestOnReorderVisualChanged?.invoke()"),
        )

        // 2. Stats Poster Wall exit-focus residue guard in both Reader Hero and Detail Hero close
        assertTrue(
            "Reader Hero & Detail Hero close must hand off/fade immediately when tab2CameraFocused flips false",
            heroCoordSrc.contains("if (launchSlotKindState.value == HeroLandingSlotKind.StatsPosterTile) {\n                                0.006f") &&
                heroCoordSrc.contains("val statsFocusExitWatcher =") &&
                heroCoordSrc.contains("chromeState.sharedTopChromeHost.tab2CameraFocused") &&
                detailPageSrc.contains("wasStatsFocusedOnCloseStart && !sharedTopChromeForStats.tab2CameraFocused"),
        )

        // 3 & 4. Recent Reading & Updates live bounds, derivedStateOf recomposition fix, waterfall prewarm, occlusion skip
        assertTrue(
            "Recent Reading & Updates must register live bounds, eliminate 144Hz depth recomposition, prewarm Detail waterfall, and skip occluded root draw",
            recentPageSrc.contains("recentFlipHost?.recentReadingBookBoundsResolver = resolver") &&
                updatesCompSrc.contains("flipHost.updatesBookBoundsResolver = resolver") &&
                updatesCompSrc.contains("val overlayObscuringUpdates by remember(flipHost)") &&
                updatesCompSrc.contains("com.squartor.reader.ui.glass.prewarmDetailWaterfallBackdrop(") &&
                !recentCompSrc.contains(".onGloballyPositioned") &&
                !updatesExtraSrc.contains(".onGloballyPositioned") &&
                heroTransSrc.contains("if (!isThemeRevealing && pushP >= 0.999f)"),
        )

        // 5. All 3-column Grid views: FilterQuality.Medium, skipInnerClip on opaque covers, single clip, gated color extraction, lazy onPlaced
        assertTrue(
            "Grid3 views must eliminate FilterQuality.High, opaque-cover ClipOp.Difference, double clip, and per-scroll matrix walks",
            !shelfCompSrc.contains("FilterQuality.High") &&
                shelfCompSrc.contains("clipToShape: Boolean = true") &&
                heroSpecSrc.contains("skipInnerClip: Boolean = false") &&
                shelfRowsSrc.contains("skipInnerClip = a >= 0.995f") &&
                shelfTilesSrc.contains("if (volumeCount > 1)") &&
                shelfTilesSrc.contains("clipToShape = false") &&
                recentCompSrc.contains("if (everEnteredSelectionMode)") &&
                browseCardsSrc.contains("flipHostForCoords.liveOnlineCoverCoords[comicKey] = rectToken to coords"),
        )

        // 6. FPS HUD live battery power display runs off UI thread while RESUMED
        assertTrue(
            "RenderPerfFpsHudOverlay must sample BatteryManager power off UI thread while RESUMED",
            perfLabSrc.contains("BatteryManager.BATTERY_PROPERTY_CURRENT_NOW") &&
                perfLabSrc.contains("lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED)") &&
                perfLabSrc.contains("formatPowerHudBadge("),
        )
    }

    @Test
    fun renderPerfFpsHud_rootTelemetryAndProcStatParsersHandleRealKernelOutputs() {
        // Real Meizu 20 KernelSU sysfs line (uA, uV, Discharging, kgsl gpubusy, clock_mhz)
        val parsed = com.squartor.reader.ui.glass.parseRootTelemetryLine(
            "SQ -438000|4244000|Discharging| 192200 1012728|220",
        )!!
        assertEquals(438_000L, parsed.currentMicroAmps)
        assertEquals(4_244_000, parsed.voltageRaw)
        assertFalse(parsed.isCharging)
        assertEquals(19, parsed.gpuBusyPercent)
        assertEquals(220, parsed.gpuClockMhz)
        val wattsUv = com.squartor.reader.ui.glass.computeBatteryPowerWatts(parsed.currentMicroAmps, parsed.voltageRaw)!!
        assertEquals(1.8588, wattsUv, 0.01)

        // Charging + percentage-only gpu_busy_percentage fallback
        val parsedCharging = com.squartor.reader.ui.glass.parseRootTelemetryLine(
            "SQ 1500000|4300000|Charging|42 %|525",
        )!!
        assertTrue(parsedCharging.isCharging)
        assertEquals(42, parsedCharging.gpuBusyPercent)
        assertEquals(525, parsedCharging.gpuClockMhz)

        // Malformed lines rejected cleanly
        assertEquals(null, com.squartor.reader.ui.glass.parseRootTelemetryLine("permission denied"))
        assertEquals(null, com.squartor.reader.ui.glass.parseRootTelemetryLine("SQ only|two"))

        // /proc/self/stat parser handles process names with spaces & parens
        val statLine = "12345 (com.squartor (ui)) R 100 100 0 0 -1 4194304 10 0 2 0 150 45 0 0 20 0 8 0 123456"
        assertEquals(195L, com.squartor.reader.ui.glass.parseProcSelfStatCpuTicks(statLine))
        assertEquals(
            24,
            com.squartor.reader.ui.glass.computeProcessCpuPercent(
                prevTicks = 195L,
                curTicks = 207L,
                deltaWallMs = 500L,
                ticksPerSec = 100L,
            ),
        )
        assertEquals(
            "144 FPS · max 6.9ms · 1.86W · GPU 19%@220M · CPU 24%",
            com.squartor.reader.ui.glass.formatPerfHudSummary(
                fps = 144,
                maxMs = 6.9,
                powerBadge = "1.86W",
                gpuBusyPct = 19,
                gpuClockMhz = 220,
                cpuPct = 24,
            ),
        )
        assertEquals(
            "144 FPS · max 6.9ms · 1.02W · CPU 5%",
            com.squartor.reader.ui.glass.formatPerfHudSummary(
                fps = 144,
                maxMs = 6.9,
                powerBadge = "1.02W",
                gpuBusyPct = null,
                gpuClockMhz = null,
                cpuPct = 5,
            ),
        )
    }

    @Test
    fun round2f_zeroCoroutineScrollCardsAndPersistentRootTelemetryContractsHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val perfLabSrc = java.io.File(srcRoot, "ui/glass/RenderPerfLab.kt").readText()
        val mediaSrc = java.io.File(srcRoot, "ui/screens/OnlineBrowseMediaAndSkeletons.kt").readText()
        val cardsSrc = java.io.File(srcRoot, "ui/screens/OnlineBrowseCards.kt").readText()
        val listRowsSrc = java.io.File(srcRoot, "ui/screens/OnlineBrowseListRows.kt").readText()
        val recentCompSrc = java.io.File(srcRoot, "ui/screens/RecentReadingComponents.kt").readText()
        val updatesExtraSrc = java.io.File(srcRoot, "ui/screens/OnlineComicUpdatesExtras.kt").readText()
        val shelfTilesSrc = java.io.File(srcRoot, "ui/screens/ShelfBookGridTiles.kt").readText()

        assertTrue(
            "Root HUD telemetry must use a single persistent su shell with zero-fork read/printf and clean teardown",
            perfLabSrc.contains("private class PersistentRootTelemetrySession") &&
                perfLabSrc.contains("read -r c </sys/class/power_supply/battery/current_now") &&
                perfLabSrc.contains("rootSession?.close()"),
        )
        assertTrue(
            "OnlineComicCoverImage must fast-path already-cached covers and scrollable cards must use LazyPressScaleInteractionSource with zero onGloballyPositioned",
            mediaSrc.contains("val syncCachedImg = remember(initiallyCached, imageBitmapState, liveBmp)") &&
                mediaSrc.contains("internal class LazyPressScaleInteractionSource(") &&
                cardsSrc.contains("rememberLazyPressScaleInteractionSource(") &&
                !cardsSrc.contains(".onGloballyPositioned") &&
                listRowsSrc.contains("rememberLazyPressScaleInteractionSource(") &&
                !listRowsSrc.contains(".onGloballyPositioned") &&
                recentCompSrc.contains("rememberLazyPressScaleInteractionSource(") &&
                updatesExtraSrc.contains("rememberLazyPressScaleInteractionSource(") &&
                shelfTilesSrc.contains("obtainShelfGridStackDrawMetrics(") &&
                shelfTilesSrc.contains("interactionSource = null"),
        )
    }

    @Test
    fun round2g_webComicTocDisplaysChaptersAndGalleryDisplaysCurrentChapterPages() {
        val palette = com.squartor.reader.model.darkAppPalettes[AppThemeId.blue]!!
        val readerPaper = com.squartor.reader.model.ReaderPalette(
            id = com.squartor.reader.model.ReaderBackgroundId.black,
            label = "黑色",
            background = androidx.compose.ui.graphics.Color(0xFF141519),
            text = androidx.compose.ui.graphics.Color(0xFFE6E8F0),
            muted = androidx.compose.ui.graphics.Color(0xFF969AA8),
        )
        val glass = com.squartor.reader.ui.reader.ReaderGlassColors.from(palette, readerPaper, 1f)
        val webComic = BookEntry(
            id = "webcomic_button_swap_test",
            title = "妖怪与我",
            author = "测试漫画家",
            format = BookFormat.webComic,
            bookDir = "",
            sourcePath = "sq-webcomic-book://test/yokai",
            importedAtMillis = 1000L,
            chapters = listOf(
                ReaderChapter(title = "卷01", href = "v1", filePath = ""),
                ReaderChapter(title = "卷02", href = "v2", filePath = ""),
            ),
        )
        var pickedChapter = -1
        var pickedPage = -1

        composeRule.setContent {
            CompositionLocalProvider(LocalReadingStyle provides ReadingStyle()) {
                androidx.compose.foundation.layout.Column(modifier = Modifier.size(390.dp, 844.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        com.squartor.reader.ui.reader.ReaderTocFloatingPanel(
                            book = webComic,
                            currentChapterIndex = 0,
                            showBookmarks = false,
                            isInteractive = true,
                            onToggleBookmarks = {},
                            palette = palette,
                            glass = glass,
                            onClosePanel = {},
                            onSelectChapter = { pickedChapter = it },
                            onSelectBookmark = {},
                            onRemoveBookmark = {},
                            isMangaMode = true,
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        com.squartor.reader.ui.reader.ReaderWebComicPageGridSheet(
                            bookTitle = webComic.title,
                            chapterTitle = "卷01",
                            pageImageSrcs = listOf("sq-webcomic-img://p1", "sq-webcomic-img://p2"),
                            currentPageIndex = 0,
                            isInteractive = true,
                            palette = palette,
                            readerPalette = readerPaper,
                            onSelectPage = { pickedPage = it },
                            onClose = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Bottom-left TOC sheet renders webComic chapters + sort pill (unified with Novel TOC!)
        composeRule.onNodeWithText("正序").assertIsDisplayed()
        composeRule.onNodeWithText("卷02").performClick()
        composeRule.waitForIdle()
        assertEquals("Bottom-left TOC sheet in webComic mode must select chapter", 1, pickedChapter)

        // Top-right middle gallery sheet renders current chapter page thumbnails (unified with Novel gallery!)
        composeRule.onNodeWithText("本话图览").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("第 2 页").performClick()
        composeRule.waitForIdle()
        assertEquals("Top-right gallery sheet in webComic mode must jump to page in current chapter", 1, pickedPage)
    }

    @Test
    fun round2g_detailWaveGpuBakeSyncFence_mangaIcons_edgeFadeAndRecapRemovalContractsHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val bakerSrc = java.io.File(srcRoot, "ui/glass/HardwareBitmapGpuBaker.kt").readText()
        val waveSrc = java.io.File(srcRoot, "ui/glass/WaterfallCoverBackdropEffect.kt").readText()
        val mainShellSrc = java.io.File(srcRoot, "MainAppShell.kt").readText()
        val topBarSrc = java.io.File(srcRoot, "ui/reader/ReaderChromeTopAndFooter.kt").readText()
        val morphHostSrc = java.io.File(srcRoot, "ui/reader/ReaderMorphingSheetHost.kt").readText()
        val readerScreenSrc = java.io.File(srcRoot, "ui/reader/ReaderScreen.kt").readText()
        val dictCardSrc = java.io.File(srcRoot, "ui/reader/ReaderDictionaryAndCharacterCard.kt").readText()
        val overlayLayerSrc = java.io.File(srcRoot, "ui/reader/ReaderOverlaysAndPreviewLayer.kt").readText()

        val gallerySrc = java.io.File(srcRoot, "ui/reader/ReaderImagesGalleryPanel.kt").readText()
        assertTrue(
            "Detail GPU baker must hold live Image+ImageReader until eviction, fan-out concurrent waiters, and blur gpuHit.srcBitmap at 0.5x on main RenderThread matching Home SharedPreBlurredVitroBackdrop",
            bakerSrc.contains("fence.await(Duration.ofMillis(250))") &&
                bakerSrc.contains("bakeRenderNodeHoldingReaderOnWorkerThread") &&
                bakerSrc.contains("inFlightBackdropWaiters") &&
                bakerSrc.contains("oldValue.releaseAsync()") &&
                bakerSrc.contains("val panPadPx: Int") &&
                !bakerSrc.contains("AndroidRenderEffect.createChainEffect(blurEff, styleEffect)") &&
                !bakerSrc.contains("AndroidRenderEffect.createChainEffect(eff, blurEff)") &&
                !bakerSrc.contains("canvas.drawRenderNode(styledChild)") &&
                waveSrc.contains("image = gpuHit.srcBitmap,") &&
                !waveSrc.contains("hostState.blurPassLayer.record(") &&
                waveSrc.contains("val fallbackFilter = if (useAgslGradientMap || useAgslObsidianSkylight)") &&
                waveSrc.contains("val backdropTopY = scrollOffsetPx + panDrawTopY"),
        )
        val shelfGridSrc = java.io.File(srcRoot, "ui/screens/ShelfBookGridTiles.kt").readText()
        val shelfRowSrc = java.io.File(srcRoot, "ui/screens/ShelfComponentsRows.kt").readText()
        val recentRowSrc = java.io.File(srcRoot, "ui/screens/ReadingNowRecentRow.kt").readText()
        val recentPageSrc = java.io.File(srcRoot, "ui/screens/RecentReadingComponents.kt").readText()
        val browseCardsSrc = java.io.File(srcRoot, "ui/screens/OnlineBrowseCards.kt").readText()
        val browseListSrc = java.io.File(srcRoot, "ui/screens/OnlineBrowseListRows.kt").readText()
        val updatesSrc = java.io.File(srcRoot, "ui/screens/OnlineComicUpdatesExtras.kt").readText()
        assertTrue(
            "Resting book covers must have zero perimeter hairline borders across Shelf, ReadingNow, Recent, Discover, and Updates",
            !shelfGridSrc.contains("val baseCoverRimColor") &&
                !shelfRowSrc.contains("val baseCoverRimColor") &&
                !recentRowSrc.contains("coverRimColor") &&
                !recentPageSrc.contains("val rimColor") &&
                !browseCardsSrc.contains(".border(0.7.dp, rimColor, coverShape)") &&
                !browseListSrc.contains(".border(0.65.dp, rimColor, coverShape)") &&
                !updatesSrc.contains(".border(0.6.dp, rimColor, coverShape)"),
        )
        assertTrue(
            "ReaderWebComicPageGridSheet must use full-bleed grid under floating header matching ReaderImagesGallerySheet, and TOC chapter grid must use full-bleed ScrollEdgeTokens.TocSheet",
            gallerySrc.contains("val topClearanceDp = 74.dp") &&
                gallerySrc.contains("contentPadding = PaddingValues(start = 14.dp, end = 18.dp, top = topClearanceDp, bottom = 20.dp)") &&
                gallerySrc.contains("spec = ScrollEdgeTokens.TocSheet") &&
                gallerySrc.contains("topFadeEndOverride = if (hasSubHeaders) topClearanceDp else 64.dp"),
        )
        assertTrue(
            "Top-right gallery slot icon must be unified to SquartorIcons.Collections across novel & manga",
            topBarSrc.contains("icon = SquartorIcons.Collections") &&
                topBarSrc.contains("if (isWebComic) \"本话图览\" else \"书内插图\"") &&
                !topBarSrc.contains("if (isWebComic) SquartorIcons.ViewList") &&
                !morphHostSrc.contains("if (isWebComic) SquartorIcons.ViewList"),
        )
        assertTrue(
            "MainListBottomScrollEdgeFadeHost must stay active during heroUnifiedSharpLayer re-records while Reader is opaque",
            mainShellSrc.contains("val edgeVeilNeverOpaqueState = remember { mutableStateOf(false) }") &&
                mainShellSrc.indexOf("MainListBottomScrollEdgeFadeHost(").let { idx ->
                    idx > 0 && mainShellSrc.substring(idx, (idx + 900).coerceAtMost(mainShellSrc.length))
                        .contains("readerFullyOpaqueState = edgeVeilNeverOpaqueState")
                },
        )
        assertTrue(
            "3-day Reader recap popup must be completely removed from reader sources",
            !readerScreenSrc.contains("showRecapCard") &&
                !readerScreenSrc.contains("daysSinceLastRead") &&
                !dictCardSrc.contains("ReaderRecapFloatingCard") &&
                !dictCardSrc.contains("距上次阅读已过") &&
                !overlayLayerSrc.contains("ReaderRecapFloatingCard") &&
                !overlayLayerSrc.contains("recapDismissed"),
        )
    }

    @Test
    fun phase1_readerSheetsWarmRetainOpenOffscreenAndImageViewerPreBlurContractsHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val morphHostSrc = java.io.File(srcRoot, "ui/reader/ReaderMorphingSheetHost.kt").readText()
        val chromeSrc = java.io.File(srcRoot, "ui/reader/ReaderOverlayChrome.kt").readText()
        val popoverSrc = java.io.File(srcRoot, "ui/glass/SinglePassAgslPopoverGlass.kt").readText()
        val viewerSrc = java.io.File(srcRoot, "ui/reader/ReaderImageViewerLayer.kt").readText()
        val gallerySrc = java.io.File(srcRoot, "ui/reader/ReaderImagesGalleryPanel.kt").readText()
        val searchSrc = java.io.File(srcRoot, "ui/reader/ReaderSearchPanel.kt").readText()
        val bookInfoSrc = java.io.File(srcRoot, "ui/reader/ReaderBookInfoPanel.kt").readText()

        // 1. ReaderMorphingSheetHost: zero mid-flight Frame-1 deferred mount, warm parked mode, and open-flight Offscreen promotion
        assertTrue(
            "ReaderMorphingSheetHost must eliminate Frame-1 deferred mount, support parked warm-retain, and promote open flight to single-raster Offscreen",
            !morphHostSrc.contains("var contentMounted by remember") &&
                morphHostSrc.contains("isSheetVisible: Boolean = true") &&
                morphHostSrc.contains("val shouldFreezeOpenFlight = !isPageWheel && openP in 0.01f..0.985f") &&
                morphHostSrc.contains("val desiredOpenStrategy = if (shouldFreezeOpenFlight)") &&
                morphHostSrc.contains("contentPlaceable.placeRelative(-100_000, 0)"),
        )

        // 2. SinglePassAgslPopoverGlassLayer: alpha early-out BEFORE readyTickState read so parked sheets suffer 0 invalidations
        val alphaCheckIdx = popoverSrc.indexOf("val alphaNow = latestSurfaceAlpha().coerceIn(0f, 1f)")
        val readyTickIdx = popoverSrc.indexOf("h.readyTickState.intValue")
        assertTrue(
            "SinglePassAgslPopoverGlassLayer must early-out on alphaNow <= 0.002f BEFORE reading h.readyTickState.intValue",
            alphaCheckIdx in 1 until readyTickIdx,
        )

        // 3. ReaderOverlayChrome: staggered idle warm-retain pool + parked counter freeze + BookInfo DisposableEffect gated on visibility
        assertTrue(
            "ReaderOverlayChrome must warm-retain TOC/Aa/BookInfo/Gallery/Search with parked counter freeze and gated BookInfo callbacks",
            chromeSrc.contains("var tocWarmMounted by remember(book.id)") &&
                chromeSrc.contains("var settingsWarmMounted by remember(book.id)") &&
                chromeSrc.contains("var bookInfoWarmMounted by remember(book.id)") &&
                chromeSrc.contains("var tocSyncedChapterIndex by remember(book.id)") &&
                chromeSrc.contains("DisposableEffect(bookInfoSheetVisible, homeSearchFlipHost"),
        )

        // 4. Child panels: infinite animations, focus requests, and scroll state cleanly gated for parked warm-retain
        assertTrue(
            "Gallery shimmer, Search focus/pulse, and BookInfo scroll reset must be cleanly gated for parked warm-retain",
            gallerySrc.contains("if (isInteractive && !isSheetRobolectric && pendingThumbLoadCount.intValue > 0)") &&
                searchSrc.contains("if (isInteractive && query.isEmpty())") &&
                searchSrc.contains("val pulseAlpha = if (isInteractive && isSearching)") &&
                bookInfoSrc.contains("LaunchedEffect(isSheetVisible)"),
        )

        // 5. FullscreenReaderImageViewer: dual-band pre-blur backdrop gated on controls alpha, zero mid-flight controls mount, deferred neighbor decode
        assertTrue(
            "FullscreenReaderImageViewer must use pre-blurred dual-band backdrop, mount controls from Frame 0, skip invisible badge layout, and defer neighbor decodes",
            viewerSrc.contains("rememberSubpageGlassPreBlurBundle(") &&
                viewerSrc.contains("recordAndBakeEnabledProvider = { computeControlsAlpha() > 0.01f }") &&
                !viewerSrc.contains("if (isGalleryMode && controlsVisible)") &&
                !viewerSrc.contains("if (controlsVisible && (loadedBmp != null || isGalleryMode))") &&
                viewerSrc.contains("if (clampedP >= 0.49f) {") &&
                viewerSrc.contains("snapshotFlow { expandProgress.value }.first { it >= 0.92f }"),
        )
    }

    @Test
    fun phase2_localMangaUiAndReaderSheetAndDetailOpenCloseGpuGuardsHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val topBarSrc = java.io.File(srcRoot, "ui/reader/ReaderChromeTopAndFooter.kt").readText()
        val morphHostSrc = java.io.File(srcRoot, "ui/reader/ReaderMorphingSheetHost.kt").readText()
        val chromeSrc = java.io.File(srcRoot, "ui/reader/ReaderOverlayChrome.kt").readText()
        val tocSrc = java.io.File(srcRoot, "ui/reader/ReaderTocPanel.kt").readText()
        val popoverSrc = java.io.File(srcRoot, "ui/glass/SinglePassAgslPopoverGlass.kt").readText()
        val detailBodySrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailBodyAndOverlays.kt").readText()
        val detailPageSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailPage.kt").readText()
        val heroTransSrc = java.io.File(srcRoot, "MainReaderHeroTransitions.kt").readText()

        // 1. Local manga hides redundant top-right middle gallery button (TOC is already page grid),
        //    and all image-only books (manga / webComic / PDF / fixed-layout) hide full-book Search & rename `标注` -> `书签`.
        val posterRendererSrc = java.io.File(srcRoot, "ui/screens/StatsPosterWallRenderer.kt").readText()
        assertTrue(
            "Image-only reader books must hide Search, keep morphing parity, show 书签 tab, and lock poster tile label padding across zoom",
            topBarSrc.contains("showSearchAction: Boolean = true") &&
                topBarSrc.contains("if (showSearchAction) {") &&
                topBarSrc.contains("showGalleryAction: Boolean = true") &&
                topBarSrc.contains("if (showGalleryAction) {") &&
                morphHostSrc.contains("showTopSearchAction: Boolean = true") &&
                morphHostSrc.contains("showTopGalleryAction: Boolean = true") &&
                morphHostSrc.contains("val topActionCount = (if (showTopSearchAction) 1 else 0)") &&
                chromeSrc.contains("val showTopSearchAction = !isImageOnlyBook") &&
                chromeSrc.contains("val showTopGalleryAction = !isMangaMode || isWebComicBook") &&
                tocSrc.contains("val secondaryTabLabel = if (isImageOnlyBook) \"书签\" else \"标注\"") &&
                tocSrc.contains("点右上角书签，即可添加当前页书签") &&
                posterRendererSrc.contains("val padH = if (labels.padHPx > 0f) labels.padHPx") &&
                !posterRendererSrc.contains("scale(scaleX = focusZoomScale") &&
                !posterRendererSrc.contains("val padH = if (liveTileWDp >= 110f)"),
        )

        // 2. Local manga TOC thumbnail grid runs full-bleed behind floating header (0 dark bite on cards 1 & 2)
        assertTrue(
            "Local manga TOC grid must float header over full-bleed grid with TocSheet 64.dp veil and 62.dp top clearance",
            tocSrc.contains("topFadeEndOverride = 64.dp") &&
                tocSrc.contains("contentPadding = PaddingValues(start = 14.dp, end = 18.dp, top = 62.dp, bottom = 18.dp)") &&
                tocSrc.contains(".padding(top = 62.dp, bottom = 18.dp, end = 3.dp)"),
        )

        // 3. SinglePassAgslPopoverGlass: live dirty scissor clipRect + uDark uniform branch + solid interior skip + parked VRAM release
        assertTrue(
            "SinglePassAgslPopoverGlass must apply live scissor clipRect, uniform uDark branch, solid-tint interior fast-path, and parked FBO release",
            popoverSrc.contains("clipRect(left = clipL, top = clipT, right = clipR, bottom = clipB)") &&
                popoverSrc.contains("if (activeTint.a >= 0.998 && inset > max(uBevel, uMorphLens.x))") &&
                popoverSrc.contains("if (uDark > 0.5)") &&
                popoverSrc.contains("drawCache.thickBakedValid = false"),
        )

        // 4. OnlineComicDetailPage & MainHeroUnifiedBlurFreezeContainer: hoisted Wave sibling + RenderEffect-free LazyColumn Offscreen + paused Open backdrop bake + faster idle HardwareBitmap promotion
        assertTrue(
            "Detail Page must hoist Wave curtain behind RenderEffect-free LazyColumn Offscreen, pause Open subpage backdrop re-recording after Frame-0 bake, and promote close freeze/pyramid quickly",
            detailBodySrc.contains("val useLazyOpenScaleLayer = isOpeningScaleCacheEligible &&") &&
                detailPageSrc.contains("recordBackingColor = canvasBg") &&
                detailPageSrc.contains("heroOpenSettled ||") &&
                detailPageSrc.contains("delay(32L)") &&
                heroTransSrc.contains("delay(50L)") &&
                heroTransSrc.contains("delay(if (needsSlotHiddenRebake) 40L else 110L)") &&
                heroTransSrc.contains("val idleHeroPyramid = remember {"),
        )
    }

    @Test
    fun wave20261223_readerDockRetreatPopoverGlareFolderSeriesUnifyCoverAndRecentSyncHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val chromeSrc = java.io.File(srcRoot, "ui/reader/ReaderOverlayChrome.kt").readText()
        val topBarSrc = java.io.File(srcRoot, "ui/reader/ReaderChromeTopAndFooter.kt").readText()
        val subMenuSrc = java.io.File(srcRoot, "ui/glass/LiquidGlassPopoverMenuItems.kt").readText()
        val popoverCompSrc = java.io.File(srcRoot, "ui/glass/LiquidGlassPopoverComponents.kt").readText()
        val morphCoreSrc = java.io.File(srcRoot, "ui/glass/LiquidGlassPopoverMorphCore.kt").readText()
        val footnoteSrc = java.io.File(srcRoot, "ui/reader/ReaderFootnotePopup.kt").readText()
        val selectionSrc = java.io.File(srcRoot, "ui/reader/ReaderSelectionAndDictOverlay.kt").readText()
        val tocSrc = java.io.File(srcRoot, "ui/reader/ReaderTocPanel.kt").readText()
        val settingsSheetSrc = java.io.File(srcRoot, "ui/reader/ReaderSettingsSheets.kt").readText()
        val folderSrc = java.io.File(srcRoot, "ui/screens/FolderImportSelectionModal.kt").readText()
        val modalsSrc = java.io.File(srcRoot, "MainModalsAndHelpers.kt").readText()
        val shelfCompSrc = java.io.File(srcRoot, "ui/screens/ShelfComponents.kt").readText()
        val heroFlightSrc = java.io.File(srcRoot, "MainHeroCoverFlightState.kt").readText()
        val readingNowSrc = java.io.File(srcRoot, "ui/screens/ReadingNowScreen.kt").readText()
        val shellSrc = java.io.File(srcRoot, "MainAppShell.kt").readText()
        val seriesItemsSrc = java.io.File(srcRoot, "ui/screens/ShelfSeriesItems.kt").readText()

        // 1. Reader Chrome TopBar & Bottom Dock: never snap-hide TopBar on Chrome -> None, and unify exit with DockRetreatDown/Up
        assertTrue(
            "Reader Chrome must suppress TopBar only on direct bottom-sheet -> None dismiss and unify TopBar/Bottom Dock exit with SquartorMotion.DockRetreatDown/Up",
            chromeSrc.contains("val cameDirectlyFromBottomSheet =") &&
                chromeSrc.contains("cameDirectlyFromBottomSheet && anyBottomSheetVisible") &&
                chromeSrc.contains("SquartorMotion.DockRetreatDown") &&
                chromeSrc.contains("SquartorMotion.DockRetreatUp") &&
                chromeSrc.contains("computeUnifiedBottomDockRetreatAlpha(slideT)") &&
                topBarSrc.contains("SquartorMotion.DockRetreatDown") &&
                topBarSrc.contains("SquartorMotion.DockRetreatUp") &&
                topBarSrc.contains("computeUnifiedBottomDockRetreatAlpha(slideT)"),
        )

        // 2. Zero leftover finger-spotlight glare across L1/L2 popovers, morph panels, footnote/selection popups, and reader sheet controls
        assertTrue(
            "All popover submenus, fallback panes, morphing panels, footnote/selection popups, and reader sheet buttons must disable legacy finger spotlight glare",
            !subMenuSrc.contains("showFingerHighlight = true") &&
                !popoverCompSrc.contains("showFingerHighlight = true") &&
                !morphCoreSrc.contains("showFingerHighlight = true") &&
                !morphCoreSrc.contains("pointerPressedProvider = { isTouching }") &&
                !footnoteSrc.contains("pointerPressedProvider = { isTouching }") &&
                !selectionSrc.contains("pointerPressedProvider = { isTouching }") &&
                !tocSrc.contains(".vitroFingerSpotlight(") &&
                !settingsSheetSrc.contains(".vitroFingerSpotlight("),
        )

        // 3. FolderImportSelectionModal morphs from/to Dock `+` orb via 3-spring decoupled leap + FolderModalDynamicClipShape,
        //    uses solid L1 pills, defers Dock-row LiquidGlassContactGroup (`[全选] [×]`) until after `+` leaps out, and drives Main Dock retreat
        assertTrue(
            "FolderImportSelectionModal must restore 3-spring + orb leap, use solid L1 pills, defer Dock-row LiquidGlassContactGroup, and drive Main Dock retreat",
            folderSrc.contains("zIndex(SquartorZLayer.FolderImport)") &&
                folderSrc.contains("LiquidGlassContactGroup(") &&
                folderSrc.contains("FolderImportDockRowChrome(") &&
                folderSrc.contains("SquartorSurfaces.InsetCardLight") &&
                folderSrc.contains("SquartorSurfaces.InsetOrbDark") &&
                folderSrc.contains("FolderModalDynamicClipShape") &&
                folderSrc.contains("readAnchorPlusAlpha()") &&
                !folderSrc.contains("gridContentMounted") &&
                modalsSrc.contains("latestFolderScanOpen") &&
                modalsSrc.contains("onCancelImport = { viewModel.cancelActiveImport() }"),
        )

        // 4. Generated no-cover books have zero resting perimeter border and dissolve tiny typography cleanly during Hero zoom
        assertTrue(
            "UnifiedTypographicBookCover must not draw perimeter rim border and Hero flight must fade typographic text cleanly during scale-up",
            !shelfCompSrc.contains("drawRect(\n                    color = rimColor,") &&
                shelfCompSrc.contains("contentAlphaProvider: (() -> Float)? = null") &&
                heroFlightSrc.contains("1f - heroFlightSmoothstep01((t - 0.05f) / 0.25f)") &&
                seriesItemsSrc.contains("resolveAppleSolidAccentFill(palette, !isLight)"),
        )

        // 5. Scheme A: Recent Reading deletions sync into ReadingNow & theme seed while preserving finished count / progress / stats
        assertTrue(
            "ReadingNowScreen and MainAppShell must filter recentHiddenBookIds & recentHiddenBeforeMillis via AppViewModel.filterVisibleRecentBooks",
            readingNowSrc.contains("AppViewModel.filterVisibleRecentBooks(") &&
                shellSrc.contains("AppViewModel.filterVisibleRecentBooks(") &&
                shellSrc.contains("recentHiddenBookIdsState.value"),
        )
        val b1 = BookEntry(
            id = "b1",
            title = "书一",
            author = "甲",
            format = BookFormat.epub,
            bookDir = "/tmp/b1",
            sourcePath = "/tmp/b1.epub",
            importedAtMillis = 1000L,
            lastReadAtMillis = 5000L,
            progress = 0.5,
            chapters = emptyList(),
        )
        val b2 = b1.copy(id = "b2", title = "书二", lastReadAtMillis = 4000L)
        val b3 = b1.copy(id = "b3", title = "书三", lastReadAtMillis = 2000L)
        val filteredById = com.squartor.reader.ui.state.AppViewModel.filterVisibleRecentBooks(
            books = listOf(b1, b2, b3),
            hiddenBookIds = setOf("b1"),
            hiddenBeforeMillis = 0L,
        )
        assertEquals(listOf("b2", "b3"), filteredById.map { it.id })
        val filteredByWatermark = com.squartor.reader.ui.state.AppViewModel.filterVisibleRecentBooks(
            books = listOf(b1, b2, b3),
            hiddenBookIds = setOf("b1"),
            hiddenBeforeMillis = 3000L,
        )
        assertEquals(listOf("b2"), filteredByWatermark.map { it.id })
    }

    @Test
    fun wave20261223b_readerFirstTapAnimImportCancelOrbAndContentBlockingHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val chromeSrc = java.io.File(srcRoot, "ui/reader/ReaderOverlayChrome.kt").readText()
        val topBarSrc = java.io.File(srcRoot, "ui/reader/ReaderChromeTopAndFooter.kt").readText()
        val dockOrbsSrc = java.io.File(srcRoot, "ui/glass/LiquidDockOrbs.kt").readText()
        val detailPageSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailPage.kt").readText()
        val detailHeaderSrc = java.io.File(srcRoot, "ui/screens/OnlineDetailHeaderAndSynopsis.kt").readText()
        val settingsCatSrc = java.io.File(srcRoot, "ui/screens/SettingsMainCatalog.kt").readText()

        // 1. Reader first-tap lazy mount must start offscreen (Animatable(1f)) so capsules glide in smoothly
        assertTrue(
            "Reader dock & topBar retreat anims must initialize at 1f (offscreen) to prevent first-tap pop-in",
            chromeSrc.contains("val dockRetreatAnim = remember { Animatable(1f) }") &&
                topBarSrc.contains("val topBarRetreatAnim = remember { Animatable(1f) }"),
        )

        // 2. Import orb shows X (IMPORT_CANCEL) during import with tap-to-cancel, morphing to checkmark (IMPORT_COMPLETE) on finish
        assertTrue(
            "LiquidDockActionOrb must render IMPORT_CANCEL (Close) during import, cancel on tap, and morph to IMPORT_COMPLETE (Check)",
            dockOrbsSrc.contains("DockOrbIconMode.IMPORT_CANCEL") &&
                dockOrbsSrc.contains("latestOnCancelImport.value?.invoke()") &&
                dockOrbsSrc.contains("contentDescription = \"取消导入\"") &&
                dockOrbsSrc.contains("DockOrbIconMode.IMPORT_COMPLETE"),
        )

        // 3. Detail page tag tap opens inline footnote-style Liquid Glass bubble (block/copy); long-press searches directly; Settings has 内容屏蔽
        assertTrue(
            "Detail tag tap must open LiquidGlassInlineActionBubble, long-press search, and Settings catalog expose 内容屏蔽",
            detailPageSrc.contains("LiquidGlassInlineActionBubble(") &&
                detailHeaderSrc.contains("onTagTapMenu(") &&
                settingsCatSrc.contains("title = \"内容屏蔽\""),
        )

        // 4. ContentBlockingFilter behavioral tests (case-insensitive, T2S Chinese, dedupe, toggle, title toggle, JSON roundtrip)
        val added = com.squartor.reader.model.ContentBlockingFilter.addBlockedTags(emptyList(), "NTR, 純愛，重口\nntr")
        assertEquals(listOf("NTR", "純愛", "重口"), added)
        assertTrue(com.squartor.reader.model.ContentBlockingFilter.isTagBlocked("纯爱", added))
        assertTrue(com.squartor.reader.model.ContentBlockingFilter.isTagBlocked("ntr", added))
        assertTrue(
            com.squartor.reader.model.ContentBlockingFilter.shouldBlockOnlineItem(
                title = "普通校园日常",
                tags = listOf("纯爱", "校园"),
                blockedTags = added,
                matchTitle = false,
            ),
        )
        assertTrue(
            com.squartor.reader.model.ContentBlockingFilter.shouldBlockOnlineItem(
                title = "重口冒险物语",
                tags = listOf("奇幻"),
                blockedTags = added,
                matchTitle = true,
            ),
        )
        assertFalse(
            com.squartor.reader.model.ContentBlockingFilter.shouldBlockOnlineItem(
                title = "重口冒险物语",
                tags = listOf("奇幻"),
                blockedTags = added,
                matchTitle = false,
            ),
        )
        val (afterToggleOff, blockedAfterOff) = com.squartor.reader.model.ContentBlockingFilter.toggleBlockedTag(added, "纯爱")
        assertFalse(blockedAfterOff)
        assertFalse(com.squartor.reader.model.ContentBlockingFilter.isTagBlocked("純愛", afterToggleOff))

        val styleRoundTrip = ReadingStyle.fromJson(
            ReadingStyle(blockedTags = listOf("重口", "NTR"), blockMatchTitle = false).toJson(),
        )
        assertEquals(listOf("重口", "NTR"), styleRoundTrip.blockedTags)
        assertFalse(styleRoundTrip.blockMatchTitle)
    }

    @Test
    fun wave20261223c_detailRemoveCloseGroupedSearchFadeSeriesPopoverAndShelfReorderHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val detailPageSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailPage.kt").readText()
        val detailHostSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailHost.kt").readText()
        val searchViewsSrc = java.io.File(srcRoot, "ui/screens/OnlineSearchContentViews.kt").readText()
        val mainShellSrc = java.io.File(srcRoot, "MainAppShell.kt").readText()
        val seriesModalSrc = java.io.File(srcRoot, "ui/screens/ShelfSeriesModal.kt").readText()
        val seriesSubSrc = java.io.File(srcRoot, "ui/screens/ShelfSeriesSubModals.kt").readText()
        val waterfallSrc = java.io.File(srcRoot, "ui/screens/ShelfAdaptiveHeaderCanvases.kt").readText()
        val shelfScreenSrc = java.io.File(srcRoot, "ui/screens/ShelfScreen.kt").readText()
        val shelfPagerSrc = java.io.File(srcRoot, "ui/screens/ShelfBookGridPager.kt").readText()

        // 1. Removing a shelf-launched book inside Detail must trigger smooth clean zoom-fade close
        //    (never an 80ms offscreen abort / flying cover ghost in the deleted Shelf slot).
        assertTrue(
            "OnlineComicDetailPage must detect removed origin shelf book and reuse frozen Sibling A for clean 220ms fade",
            detailPageSrc.contains("val isOriginShelfBookRemoved =") &&
                detailPageSrc.contains("isOriginShelfBookRemoved ||") &&
                detailPageSrc.contains("durationMillis = 220") &&
                detailHostSrc.contains("if (originContainer != null || suppressCloseHeroFlight)"),
        )

        // 2. Grouped online search must keep lazyItems mounted outside `if (allFinishedEmpty)` with
        //    animateItem on empty & failed items, and only scrollToItem(0) when a new non-empty source prepends.
        assertTrue(
            "OnlineGroupedSearchResultsView must keep lazyItems mounted unconditionally and avoid scrollToItem on skeleton dismiss",
            searchViewsSrc.contains("val firstNonEmptySourceKey = nonEmptySections.firstOrNull()?.sourceKey") &&
                searchViewsSrc.contains("LaunchedEffect(firstNonEmptySourceKey)") &&
                !searchViewsSrc.contains("LaunchedEffect(orderedKeysSignature)"),
        )

        // 3. Series Modal `···` popover must suppress orb synchronously on open, skip redundant rootPreBlur
        //    rebakes while curSeriesRendered is true, keep seriesModalCaptureLayer Auto, and composite at 0.5x.
        assertTrue(
            "Series popover open must eliminate triple-capture cascade and use 0.5x composite",
            seriesSubSrc.contains("headerMoreOrbVisibilityState.floatValue = 0f") &&
                seriesModalSrc.contains("copyDirectFromScaledLayer(") &&
                seriesModalSrc.contains("seriesModalCaptureLayer.compositingStrategy != LayerCompositingStrategy.Auto") &&
                mainShellSrc.contains("val popoverCountTriggersRebake = curPopoverCount != modalOverlayBakeTracker.lastPopoverCount &&\n                                                        !curSeriesRendered"),
        )

        // 4. Shelf post-reader reorder must keep both wipe waterfalls on ping-pong off-thread GPU bake sessions,
        //    skip coversRelayLayer at scrollY <= 1px, and isolate dissolve/jump effects strictly per promoted tile.
        assertTrue(
            "Shelf post-reader reorder optimizations must remain intact",
            waterfallSrc.contains("externalStageGpuSession = bakeSessions[activeBakeSlot]") &&
                waterfallSrc.contains("externalStageGpuSession = bakeSessions[1 - activeBakeSlot]") &&
                !waterfallSrc.contains("enableOffThreadGpuBake = !wipeActive") &&
                shelfScreenSrc.contains("headerScrollState.readScrollYPx(straddlePillCollapseSpanPx) > 1f") &&
                shelfPagerSrc.contains("private val SHELF_REORDER_PLACEMENT_SPEC") &&
                !shelfPagerSrc.contains("hasActiveGridReorderAnim"),
        )
    }

    @Test
    fun wave20261223d_tagPopupLiquidGlassFolderImportLeapAndDetailCloseHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val bubbleSrc = java.io.File(srcRoot, "ui/glass/LiquidGlassInlineActionBubble.kt").readText()
        val detailPageSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailPage.kt").readText()
        val detailHeaderSrc = java.io.File(srcRoot, "ui/screens/OnlineDetailHeaderAndSynopsis.kt").readText()
        val folderSrc = java.io.File(srcRoot, "ui/screens/FolderImportSelectionModal.kt").readText()

        // 1. Tag popup must bake full-frame detailPreBlurBundle, delegate to the official VitroGlassMorphingPanel
        //    (same Glasmio Grow + openGlowDriver + hasBorderlessAnchor engine as SettingsPickerRow), and hide/handoff
        //    the tapped tag chip seamlessly with title above action buttons.
        assertTrue(
            "Tag popup must use full-frame Liquid Glass refraction via official VitroGlassMorphingPanel and tag chip hide/handoff",
            detailPageSrc.contains("val detailPopoverHost = com.squartor.reader.ui.glass.rememberVitroPopoverHostState()") &&
                detailPageSrc.contains("fullFrameBakeProvider = { showShelfSheet || tagMenuBackdropActive }") &&
                detailHeaderSrc.contains("hiddenTagKey: String? = null") &&
                bubbleSrc.contains("VitroGlassMorphingPanel(") &&
                bubbleSrc.contains("opening = LiquidGlassPopupOpening.Grow") &&
                bubbleSrc.contains("thickBlurScale = 0f"),
        )

        // 2. FolderImportSelectionModal restores 3-spring decoupled `+` leap-out morph + origin `+` glyph +
        //    deferred Dock-row `[全选]`/`[×]` emergence + bottom pills gradient veil.
        assertTrue(
            "FolderImportSelectionModal must keep 3-spring leap-out, origin + glyph, deferred Dock-row chrome, and bottom gradient veil",
            folderSrc.contains("centerTState = transition.animateFloat(") &&
                folderSrc.contains("FolderModalDynamicClipShape") &&
                folderSrc.contains("readAnchorPlusAlpha()") &&
                folderSrc.contains("folderImportSmoothstep(0.46f, 0.94f, b)") &&
                folderSrc.contains("bottomPillsFadeBrush"),
        )

        // 3. OnlineComicDetailPage prioritizes Shelf bounds resolver over Tab 0 Search rect and requires
        //    consecutive live scroll motion + tight `0.025f` threshold before early scroll handoff.
        val shelfResolverIdx = detailPageSrc.indexOf("host.shelfBookBoundsResolver?.invoke(srcBookId)")
        val liveSearchResolverIdx = detailPageSrc.indexOf("host.liveComicCoverRectResolver?.invoke(summaryKey)")
        assertTrue(
            "OnlineComicDetailPage must resolve Shelf bounds before Tab 0 Search bounds and guard early scroll handoff",
            shelfResolverIdx in 1 until liveSearchResolverIdx &&
                detailPageSrc.contains("consecutiveLiveMoves >= 2 && totalMoved") &&
                detailPageSrc.contains("val earlyScrollThreshold = 0.025f"),
        )
    }

    @Test
    fun wave20261223e_tagSchemeAFolderOneTakeReturnAndDeferredShelfRemovalReorderHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val bubbleSrc = java.io.File(srcRoot, "ui/glass/LiquidGlassInlineActionBubble.kt").readText()
        val folderSrc = java.io.File(srcRoot, "ui/screens/FolderImportSelectionModal.kt").readText()
        val modalsSrc = java.io.File(srcRoot, "MainModalsAndHelpers.kt").readText()
        val shellSrc = java.io.File(srcRoot, "MainAppShell.kt").readText()
        val frozenSrc = java.io.File(srcRoot, "MainThemeAndAppearanceHost.kt").readText()
        val heroTransSrc = java.io.File(srcRoot, "MainReaderHeroTransitions.kt").readText()
        val detailPageSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailPage.kt").readText()

        // 1. Tag popup Scheme A: compact IntrinsicSize.Max adaptive width + side-by-side equal action buttons
        assertTrue(
            "LiquidGlassInlineActionBubble must use compact IntrinsicSize.Max width and equal side-by-side action buttons",
            bubbleSrc.contains(".width(IntrinsicSize.Max)") &&
                bubbleSrc.contains(".widthIn(min = 156.dp, max = 224.dp)") &&
                bubbleSrc.contains(".weight(1f)") &&
                detailPageSrc.contains("if (isBlockedNow) \"取消屏蔽\" else \"屏蔽\""),
        )

        // 2. FolderImport red-ink cleanup (no redundant Dock X orb) + resting anchor guard + one-take handoff
        assertTrue(
            "FolderImport must remove redundant Dock X orb, guard resting + anchor against retreat coords, and wait for Dock handoff",
            !folderSrc.contains("contentDescription = \"关闭\"") &&
                folderSrc.contains("latchedRestingAnchorRef") &&
                folderSrc.contains("readDockSettledForHandoff()") &&
                modalsSrc.contains("unifiedDockRetreatAnim.value <= 0.004f") &&
                modalsSrc.contains("dockRetreatSlideProvider = liveDockRetreatSlideProvider"),
        )

        // 3. Remove-from-Shelf defers displayTabBooks removal until after Detail unfreezes and refreshes clean backdrop;
        //    only Shelf/Series slots belong to `isShelfOriginSlot` (never StatsPosterTile / ReadingNowHero), so
        //    transient online books opened from Stats Poster Wall or Reading Now keep full Hero zoom-back & predictive back!
        assertTrue(
            "Shelf removal inside Detail must defer displayTabBooks removal and scope isShelfOriginSlot strictly to Shelf/Series slots",
            frozenSrc.contains("deferRemovalWhileFrozenState: State<Boolean>? = null") &&
                shellSrc.contains("deferDetailRemovalHoldState") &&
                detailPageSrc.contains("launch.sourceSlotKind == HeroLandingSlotKind.ShelfGrid3") &&
                detailPageSrc.contains("launch.sourceSlotKind == HeroLandingSlotKind.SeriesList") &&
                detailPageSrc.contains("effectiveLibraryBooks.none { it.id == launch.sourceBookId }") &&
                detailPageSrc.contains("detailBackdropFreezeInvalidationTickState.intValue += 1") &&
                heroTransSrc.contains("heroUnifiedFreezeState.detailInvalidationTick == curDetailInvalidationTick"),
        )
    }

    @Test
    fun wave20261223f_tagPopupGlasmioRecoilFolderImportElasticReboundAndWebDavTombstoneHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val bubbleSrc = java.io.File(srcRoot, "ui/glass/LiquidGlassInlineActionBubble.kt").readText()
        val folderSrc = java.io.File(srcRoot, "ui/screens/FolderImportSelectionModal.kt").readText()
        val persistSrc = java.io.File(srcRoot, "data/BookRepositoryPersistence.kt").readText()
        val vmLibSrc = java.io.File(srcRoot, "ui/state/AppViewModelLibraryAndImport.kt").readText()

        val dockOrbSrc = java.io.File(srcRoot, "ui/glass/LiquidDockOrbs.kt").readText()
        val singleGlassSrc = java.io.File(srcRoot, "ui/glass/SinglePassAgslLiquidGlass.kt").readText()
        val fusedDockSrc = java.io.File(srcRoot, "ui/glass/SinglePassAgslFusedDockGlass.kt").readText()
        val modalsSrc = java.io.File(srcRoot, "MainModalsAndHelpers.kt").readText()

        val detailPageSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailPage.kt").readText()
        val detailHeaderSrc = java.io.File(srcRoot, "ui/screens/OnlineDetailHeaderAndSynopsis.kt").readText()
        val mainActivitySrc = java.io.File(srcRoot, "MainActivity.kt").readText()
        val dockShadersSrc = java.io.File(srcRoot, "ui/glass/LiquidDockShaders.kt").readText()

        // 1. Tag popup delegates 100% to official VitroGlassMorphingPanel (SettingsPickerRow Glasmio Grow engine)
        //    with solid porcelain surface (`#FFFFFF` Light / `#23252E` Dark), local Detail VitroPopoverOverlayHost,
        //    and bit-for-bit TagStripEdgeMask DstOut fade parity on returning chips; Dock import progress renders
        //    exact iOS 26 `.glassProminent` chromatic jewel liquid optics inside TRUE_REFRACTION_FUSED_DUAL_AGSL
        //    with crisp white submerged icon and intact resting Liquid Glass upper half.
        assertTrue(
            "Tag popup must use solid surface on official VitroGlassMorphingPanel with edge fade parity, and Dock orb must render .glassProminent jewel liquid fill",
            bubbleSrc.contains("VitroGlassMorphingPanel(") &&
                bubbleSrc.contains("wrapContentWidth = true") &&
                bubbleSrc.contains("solidCardSurface") &&
                bubbleSrc.contains("Color(0xFFFFFFFF)") &&
                bubbleSrc.contains("BlendMode.DstOut") &&
                detailHeaderSrc.contains("TagStripEdgeMask(") &&
                detailPageSrc.contains("VitroPopoverOverlayHost(") &&
                singleGlassSrc.contains("uniform float4 uOrbLiquid;") &&
                singleGlassSrc.contains("float3 jewelColor = clamp(coreTint * transMod, 0.0, 1.0);") &&
                fusedDockSrc.contains("var orbLiquidProgressProvider: (() -> Float)? = null") &&
                dockOrbSrc.contains("resolveAppleSolidAccentFill(palette, !appIsLight)") &&
                dockOrbSrc.contains("lerpColor(dryImportInk, submergedImportInk, submergeT)"),
        )

        // 2. FolderImport pairs Reader largeSheetMode calm cadence with continuous non-stalling close
        //    springs (0.84/175 center, 0.88/225 width, 0.92/280 height), coupled 0.000px lockstep
        //    handoff (`DockOrbLandingMotionHost` shared live `offsetYPx`/`scale` across proxy + real
        //    Dock orb during simultaneous 38ms melt + C1 cushion — zero pause & zero ghosting!), and
        //    zero-degradation open optimizations (atomic fast-folder scan `openFolderScanPreviewReady`,
        //    Frame-0 synchronous state seeding, open-flight single-raster `Offscreen` layer, cold-cover
        //    IO decode pacing, and Dock-row blurred-shadow title `Offscreen` emergence).
        assertTrue(
            "FolderImportSelectionModal must run continuous coupled-lockstep close handoff and zero-degradation open optimizations",
            folderSrc.contains("dampingRatio = 0.84f, stiffness = 175f") &&
                folderSrc.contains("dampingRatio = 0.92f, stiffness = 280f") &&
                folderSrc.contains("handoffCoupledState.value = true") &&
                folderSrc.contains("orbLandingMotionHost?.offsetYPxProvider?.invoke()") &&
                folderSrc.contains("Color(0xFF1A1B21)") &&
                folderSrc.contains("Color(0xFFF6F7FA)") &&
                folderSrc.contains("durationMillis = 90") &&
                folderSrc.contains("shouldFreezeOpenFlight") &&
                folderSrc.contains("Snapshot.withoutReadObservation") &&
                folderSrc.contains("snapshotFlow { readBoundsT() >= 0.88f || !latestTargetOpen }.first { it }") &&
                folderSrc.contains("closingForImport = true") &&
                folderSrc.contains("handoffMeltAnim.animateTo(") &&
                folderSrc.contains("latestOnBindLiveOrbReveal") &&
                dockShadersSrc.contains("class DockOrbLandingMotionHost") &&
                modalsSrc.contains("folderImportOrbLandingMotionHost") &&
                modalsSrc.contains("folderImportLiveOrbRevealProviderState") &&
                dockOrbSrc.contains("initialVelocity = dipVelPxPerSec") &&
                !dockOrbSrc.contains("orbLandOffsetY.snapTo(dipPx)") &&
                fusedDockSrc.contains("var orbLandOffsetYPxProvider: (() -> Float)? = null") &&
                mainActivitySrc.contains("viewModel.openFolderScanPreviewReady("),
        )

        // 3. WebDAV deletion tombstones recorded in deleteBooksImpl and honored in mergeCloudSyncPayload.
        assertTrue(
            "WebDAV sync must persist and enforce deletedBooks tombstones on deleteBooksImpl and cold-start merge",
            vmLibSrc.contains("repository.recordDeletedBookTombstones(toDelete, deletedAtMillis)") &&
                vmLibSrc.contains("localDeletedBookTombstones = localTombstones") &&
                persistSrc.contains("payload.put(\"deletedBooks\", tombObj)") &&
                persistSrc.contains("remoteDeletedAt >= remoteBookActivityMillis(remote)"),
        )
    }

    @Test
    fun wave20261223g_statsTopVeilOnlineCoverSyncTagSearchRoutingAndShelfWaterfallSyncHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val topLeftSrc = java.io.File(srcRoot, "MainTopLeftCapsule.kt").readText()
        val topRightSrc = java.io.File(srcRoot, "MainTopRightCapsule.kt").readText()
        val flipHostSrc = java.io.File(srcRoot, "ui/screens/HomeSearchFlipHost.kt").readText()
        val shellSrc = java.io.File(srcRoot, "MainAppShell.kt").readText()
        val vmOnlineSrc = java.io.File(srcRoot, "ui/state/AppViewModelOnlineAndStartup.kt").readText()
        val detailPageSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailPage.kt").readText()
        val shelfHeaderSrc = java.io.File(srcRoot, "ui/screens/ShelfAdaptiveHeader.kt").readText()
        val chromeHostSrc = java.io.File(srcRoot, "MainChromeAndDockHost.kt").readText()
        val tabsHostSrc = java.io.File(srcRoot, "MainTabsHost.kt").readText()

        // 1. Stats Top Left/Right capsules share the exact dark-mode smoothBoost adaptive veil curve as Main Dock & Mini-Dock.
        assertTrue(
            "Stats top capsules must pass standaloneBoostFrac = smoothBoost matching Main Dock & Mini-Dock",
            topLeftSrc.contains("standaloneBoostFrac = smoothBoost") &&
                topRightSrc.contains("standaloneBoostFrac = smoothBoost"),
        )

        // 2. Online novel/comic cover sync hashes cover URL into filename and refreshes Shelf, Recent Reading, and Detail.
        assertTrue(
            "Online cover sync must detect URL/filename changes, refresh Shelf & transient covers, and invalidate caches",
            vmOnlineSrc.contains("fun onlineCoverFileNameForUrl(") &&
                vmOnlineSrc.contains("fun needsOnlineCoverRefresh(") &&
                vmOnlineSrc.contains("CoverAssetCache.invalidateBook(") &&
                detailPageSrc.contains("OnlineComicBlurredHeaderCache.invalidate(summaryKey)"),
        )
        assertTrue(
            "onlineCoverFileNameForUrl produces distinct deterministic hashed names for different cover URLs",
            com.squartor.reader.ui.state.onlineCoverFileNameForUrl("https://example.com/old.jpg") !=
                com.squartor.reader.ui.state.onlineCoverFileNameForUrl("https://example.com/new.jpg") &&
                com.squartor.reader.ui.state.onlineCoverFileNameForUrl("") == "cover.jpg",
        )

        // 3. Tag long-press search dismisses covering subpages (Recent Reading, Updates, Series, etc.) and switches to Tab 0.
        assertTrue(
            "triggerTagSearch must dismiss Recent Reading / Updates / subpages and switch to Tab 0 Search",
            flipHostSrc.contains("showRecentReadingPageState.value = false") &&
                flipHostSrc.contains("onPrepareNavigateToTagSearch?.invoke()") &&
                shellSrc.contains("chromeState.homeSearchFlipHost.onPrepareNavigateToTagSearch = {"),
        )

        // 4. Bookshelf tab page cache tracks ShelfAdaptiveHeader's live waterfall flowSeconds to eliminate Tab 0 -> 1 jump.
        assertTrue(
            "Bookshelf TabPageLayerCache must track tab1WaterfallFlowSecProvider and invalidate on drift",
            shelfHeaderSrc.contains("tab1WaterfallFlowSecProvider = { shelfFlowSecondsState.floatValue }") &&
                tabsHostSrc.contains("tabLayerCaches[1].recordedFlowSec = sharedTopChromeForTab1Flow") &&
                tabsHostSrc.contains("cache.bitmapFlowSec = expectedFlowSec") &&
                chromeHostSrc.contains("val tab1FlowDrifted = isDynamicShelfWf &&") &&
                chromeHostSrc.contains("tab1Cache.recordedFlowSec.isNaN()"),
        )
    }

    @Test
    fun wave20261223h_detailCoverSyncStatsDarkGlassSourceCardShadowAndLabWaterfallOffHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val mediaSrc = java.io.File(srcRoot, "ui/screens/OnlineBrowseMediaAndSkeletons.kt").readText()
        val topLeftSrc = java.io.File(srcRoot, "MainTopLeftCapsule.kt").readText()
        val topRightSrc = java.io.File(srcRoot, "MainTopRightCapsule.kt").readText()
        val statsSrc = java.io.File(srcRoot, "ui/screens/StatsScreen.kt").readText()
        val sourcesSrc = java.io.File(srcRoot, "ui/screens/SettingsComicSourcesSubPage.kt").readText()
        val shellSrc = java.io.File(srcRoot, "MainAppShell.kt").readText()
        val chromeHostSrc = java.io.File(srcRoot, "MainChromeAndDockHost.kt").readText()
        val aboutSrc = java.io.File(srcRoot, "ui/screens/SettingsAboutSubPage.kt").readText()

        // 1. OnlineComicCoverImage keys syncCachedImg on live `bitmapState.value` so Detail cover updates immediately.
        assertTrue(
            "OnlineComicCoverImage must key syncCachedImg on live bitmapState.value rather than State wrapper",
            mediaSrc.contains("val liveBmp = bitmapState.value") &&
                mediaSrc.contains("remember(initiallyCached, imageBitmapState, liveBmp)"),
        )

        // 2. Stats Top Left/Right capsules pass darkPaperOverride matching Bottom Dock/Mini-Dock dark polarity on Poster Wall.
        assertTrue(
            "Stats top capsules and export popover must use darkPaperOverride / effectiveTopIsLight polarity on Poster Wall",
            topLeftSrc.contains("darkPaperOverride = leftSpotIsDarkState.value") &&
                topRightSrc.contains("darkPaperOverride = rightSpotIsDarkState.value") &&
                topLeftSrc.contains("if (annWall || !hasPoster) !isLight else !host.tab2TopIsLightState.value") &&
                topRightSrc.contains("if (annWall || !hasPoster) !isLight else !host.tab2TopIsLightState.value") &&
                statsSrc.contains("appIsLight = effectiveTopIsLight"),
        )

        // 3. Settings Comic/LightNovel source list keeps ONE persistent SettingsTonalSection card outside AnimatedContent
        //    with SizeTransform(clip = false) and a vertical Column inside AnimatedContent so rows never stack.
        val sectionIdx = sourcesSrc.indexOf("SettingsTonalSection(\n                                        header = null,\n                                        palette = palette,")
        val animIdx = sourcesSrc.indexOf("label = \"sourcesSingleListSwitch\"")
        assertTrue(
            "SettingsComicSourcesSubPage must keep a single SettingsTonalSection outside AnimatedContent with clip = false and inner Column",
            sectionIdx > 0 && animIdx > sectionIdx &&
                sourcesSrc.contains("using SizeTransform(\n                                                    clip = false") &&
                sourcesSrc.contains("Column(modifier = Modifier.fillMaxWidth()) {\n                                            when (activeTab)"),
        )

        // 4. RenderPerfLab P2 Waterfall Off releases stale waterfallPreBlur, nulls activeWaterfallGlassBackdrop,
        //    and routes settled Tab 0 rootPreBlur through bakeDualBands instead of reusing stale waterfall FBO.
        assertTrue(
            "MainAppShell must release waterfallPreBlur and bypass tab0 waterfall reuse when LabWaterfallMode.Off",
            shellSrc.contains("val labWaterfallEnabled = com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=") &&
                shellSrc.contains("!labWaterfallEnabled -> null") &&
                shellSrc.contains("waterfallPreBlur.releaseOffscreen()\n                                rootPreBlur.requestGlassPaneRefresh()") &&
                shellSrc.contains("!useSharedPreBlur || !labWaterfallEnabled || waterfallPreBlur.hasBaked") &&
                chromeHostSrc.contains("val labWaterfallOff = com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode =="),
        )

        // 5. Shared AppUpdateReleaseSheet stays on LiquidGlassSheet conforming to DESIGN.md with scroll-gated Footnote veil.
        assertTrue(
            "AppUpdateReleaseSheet must remain extracted on LiquidGlassSheet with scroll-gated Footnote edge veil",
            aboutSrc.contains("internal fun AppUpdateReleaseSheet(") &&
                aboutSrc.contains("LiquidGlassSheet(") &&
                aboutSrc.contains("spec = ScrollEdgeTokens.Footnote") &&
                aboutSrc.contains("enableTop = notesScrollState.canScrollBackward"),
        )
    }

    @Test
    fun wave20261223i_readerScrollLiquidGlassPillsChapterBugsFlowFadeTocHeaderInAppUpdateAndZeroBorderHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val canvasHelpersSrc = java.io.File(srcRoot, "ui/reader/ReaderCanvasAndImagesHelpers.kt").readText()
        val footerSrc = java.io.File(srcRoot, "ui/reader/ReaderChromeTopAndFooter.kt").readText()
        val prefetchSrc = java.io.File(srcRoot, "ui/reader/ReaderPaginationAndPrefetchHost.kt").readText()
        val tocSrc = java.io.File(srcRoot, "ui/reader/ReaderTocPanel.kt").readText()
        val gallerySrc = java.io.File(srcRoot, "ui/reader/ReaderImagesGalleryPanel.kt").readText()
        val aboutSrc = java.io.File(srcRoot, "ui/screens/SettingsAboutSubPage.kt").readText()
        val modalsSrc = java.io.File(srcRoot, "MainModalsAndHelpers.kt").readText()
        val designMd = java.io.File("../../DESIGN.md").readText()

        // 1. Flow mode switcher crossfades cleanly instead of hard-snapping.
        assertTrue(
            "ReaderPageViewport must crossfade readingFlow transitions cleanly",
            canvasHelpersSrc.contains("label = \"readerFlowModeCrossfade\""),
        )

        // 2. Scroll chapter switching disables Android StretchOverscrollEffect, removes 150dp static bottom block,
        //    never snaps chapterTransitionAlpha to 0f, and prevents idle scroll snapshot from reverting webComic chapter.
        assertTrue(
            "Scroll chapter switch must suppress stretch overscroll, remove static footer, avoid black alpha=0 snap, and guard webComic idle revert",
            canvasHelpersSrc.contains("LocalOverscrollFactory provides overscrollOverride") &&
                !canvasHelpersSrc.contains("webcomic-next-chapter-footer-") &&
                !canvasHelpersSrc.contains("chapterTransitionAlpha.snapTo(0f)") &&
                prefetchSrc.contains("contentState.handledScrollJumpEpoch != contentState.externalJumpEpoch") &&
                prefetchSrc.contains("book.format != com.squartor.reader.model.BookFormat.webComic"),
        )

        // 3. Corner footer pills & floating pull-to-chapter capsules use borderless Liquid Glass (zero .border()),
        //    each corner pill owns an independent ios27GlassSurface instance, and top pull pre-blur band covers 196.dp.
        val readerScreenSrc = java.io.File(srcRoot, "ui/reader/ReaderScreen.kt").readText()
        assertTrue(
            "Reader footer corner pills and chapter pull capsules must use independent borderless Liquid Glass with full top pull band",
            !footerSrc.contains(".border(") &&
                !canvasHelpersSrc.contains(".border(") &&
                footerSrc.contains("private fun ReaderFooterLiquidGlassPill(") &&
                footerSrc.contains("internal fun BoxScope.ReaderChapterPullGlassOverlay(") &&
                footerSrc.contains("showContrastBorder = false,") &&
                footerSrc.contains("showRim = false,") &&
                readerScreenSrc.contains("if (pullActiveNow) 196.dp.toPx() else 8.dp.toPx()"),
        )

        // 4. Reader TOC header uses unified 36.dp L1-Inset solid track and single-group webComic grid runs full-bleed behind header.
        assertTrue(
            "ReaderTocPanel must use glass.solidCard 36.dp track and full-bleed webComic grid",
            tocSrc.contains("val trackBg = glass.solidCard") &&
                tocSrc.contains("targetIsMangaGridActive || targetIsWebComicChapters") &&
                gallerySrc.contains("val targetIdx = if (pos < 6) 0 else ((pos / 3 - 1) * 3).coerceAtLeast(0)"),
        )

        // 5. App update is 100% in-app (zero browser redirect in AppUpdateReleaseSheet) and DESIGN.md codifies Zero Borders.
        assertTrue(
            "App update must stay 100% in-app without browser fallback and DESIGN.md must codify Zero Borders",
            aboutSrc.contains("internal fun rememberAppUpdateDownloadController(") &&
                !aboutSrc.contains("onOpenExternalUrl") &&
                !aboutSrc.contains("浏览器打开") &&
                !modalsSrc.contains("FORCE_PREVIEW_APP_UPDATE_SHEET_ON_COLD_START") &&
                modalsSrc.contains("fetchLatestGithubRelease(") &&
                designMd.contains("全应用绝对零边界线红线"),
        )
        // 6. Wave 30b: Physical WebComic scroll chapter deck-swap (zero dark blank flash), non-seamless flush-fill
        //    webComic Hero open/close, smooth overlapping Detail close crossfade, and animated update download card.
        val heroFlightLayerSrc = java.io.File(srcRoot, "MainHeroCoverFlightLayer.kt").readText()
        val heroFlightStateSrc = java.io.File(srcRoot, "MainHeroCoverFlightState.kt").readText()
        val detailModelsSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailModelsAndCache.kt").readText()
        val aboutCompSrc = java.io.File(srcRoot, "ui/screens/SettingsAboutComponents.kt").readText()
        assertTrue(
            "Wave 30b physical chapter deck-swap, webComic Hero non-seamless card-fill, smooth Detail close, and animated update sheet must hold",
            canvasHelpersSrc.contains("fun triggerPhysicalChapterStep(") &&
                canvasHelpersSrc.contains("val outgoingChapterLayer = rememberGraphicsLayer()") &&
                heroFlightLayerSrc.contains("val seamlessSupported = readerBook.format != BookFormat.webComic") &&
                heroFlightLayerSrc.contains("flushCardFillCoverOnOpen: Boolean = false") &&
                heroFlightStateSrc.contains("val fillCardWidth = isAnnotationCardLaunch || (isBitmapOnlyReader && !isSeamless)") &&
                detailModelsSrc.contains("heroFlightSmoothstep01(((c - 0.34f) / 0.48f).coerceIn(0f, 1f))") &&
                aboutSrc.contains("label = \"updateDownloadProgressCard\"") &&
                aboutCompSrc.contains("label = \"aboutSheetTrailingLabel\""),
        )
    }

    @Test
    fun wave31_artCnn2xSuperResAndIndependentReadingSettingsContracts() {
        // 1. Genuine ArtCNN FP16 weight assets parse cleanly with exact trained parameter counts and finite weights.
        val assetsDir = listOf(
            java.io.File("src/main/assets/artcnn"),
            java.io.File("app/src/main/assets/artcnn"),
            java.io.File("android/app/src/main/assets/artcnn"),
        ).first { it.isDirectory }
        val perfPack = com.squartor.reader.ui.reader.ArtCnnWeightPack.parse(
            java.io.File(assetsDir, "artcnn_c4f16_ds.bin").readBytes(),
        )
        assertEquals(4, perfPack.groups)
        assertEquals(7, perfPack.layers.size)
        assertEquals(12340, perfPack.totalParamCount)
        assertTrue(perfPack.layers.all { l -> l.floats.all { it.isFinite() } })

        val qualPack = com.squartor.reader.ui.reader.ArtCnnWeightPack.parse(
            java.io.File(assetsDir, "artcnn_c4f32_ds.bin").readBytes(),
        )
        assertEquals(8, qualPack.groups)
        assertEquals(7, qualPack.layers.size)
        assertEquals(47716, qualPack.totalParamCount)
        assertTrue(qualPack.layers.all { l -> l.floats.all { it.isFinite() } })

        // 2. 3-tier MangaEnhancePreset + ArtCNN asset routing & size gating.
        assertEquals(3, com.squartor.reader.ui.reader.MangaEnhancePreset.entries.size)
        assertEquals(null, com.squartor.reader.ui.reader.resolveArtCnnAssetPath(com.squartor.reader.ui.reader.MangaEnhancePreset.Off))
        assertEquals(
            "artcnn/artcnn_c4f16_ds.bin",
            com.squartor.reader.ui.reader.resolveArtCnnAssetPath(com.squartor.reader.ui.reader.MangaEnhancePreset.Performance),
        )
        assertEquals(
            "artcnn/artcnn_c4f32_ds.bin",
            com.squartor.reader.ui.reader.resolveArtCnnAssetPath(com.squartor.reader.ui.reader.MangaEnhancePreset.Quality),
        )
        assertTrue(com.squartor.reader.ui.reader.shouldRunArtCnn2x(800, 1200))
        assertTrue(com.squartor.reader.ui.reader.shouldRunArtCnn2x(1080, 3600))
        assertFalse(com.squartor.reader.ui.reader.shouldRunArtCnn2x(64, 64))
        assertFalse(com.squartor.reader.ui.reader.shouldRunArtCnn2x(2200, 3000))

        // 3. Scheme A: Manga and Novel global readingFlow & readerBackground are genuinely independent.
        val style = ReadingStyle(
            readingFlow = com.squartor.reader.model.ReadingFlowMode.curl,
            readerBackground = com.squartor.reader.model.ReaderBackgroundId.paper,
            mangaReadingFlow = com.squartor.reader.model.ReadingFlowMode.scroll,
            mangaReaderBackground = com.squartor.reader.model.ReaderBackgroundId.black,
            mangaEnhancePreset = "quality",
        )
        val novelEffective = style.effectiveStyleForMedia(isManga = false)
        val mangaEffective = style.effectiveStyleForMedia(isManga = true)
        assertEquals(com.squartor.reader.model.ReadingFlowMode.curl, novelEffective.readingFlow)
        assertEquals(com.squartor.reader.model.ReaderBackgroundId.paper, novelEffective.readerBackground)
        assertEquals(com.squartor.reader.model.ReadingFlowMode.scroll, mangaEffective.readingFlow)
        assertEquals(com.squartor.reader.model.ReaderBackgroundId.black, mangaEffective.readerBackground)

        // Updating manga global flow/background never mutates novel defaults
        val updatedManga = style.updateGlobalForMedia(isManga = true) {
            it.copy(
                readingFlow = com.squartor.reader.model.ReadingFlowMode.slide,
                readerBackground = com.squartor.reader.model.ReaderBackgroundId.theme,
            )
        }
        assertEquals(com.squartor.reader.model.ReadingFlowMode.curl, updatedManga.readingFlow)
        assertEquals(com.squartor.reader.model.ReaderBackgroundId.paper, updatedManga.readerBackground)
        assertEquals(com.squartor.reader.model.ReadingFlowMode.slide, updatedManga.mangaReadingFlow)
        assertEquals(com.squartor.reader.model.ReaderBackgroundId.theme, updatedManga.mangaReaderBackground)

        // JSON round-trip & legacy JSON migration (missing manga keys inherit novel defaults)
        val restored = ReadingStyle.fromJson(updatedManga.toJson())
        assertEquals(com.squartor.reader.model.ReadingFlowMode.curl, restored.readingFlow)
        assertEquals(com.squartor.reader.model.ReadingFlowMode.slide, restored.mangaReadingFlow)
        assertEquals(com.squartor.reader.model.ReaderBackgroundId.theme, restored.mangaReaderBackground)
        assertEquals("quality", restored.mangaEnhancePreset)

        val legacyJson = org.json.JSONObject().apply {
            put("readingFlow", "cover")
            put("readerBackground", "warm")
            put("mangaEnhancePreset", "crisp")
        }
        val migrated = ReadingStyle.fromJson(legacyJson)
        assertEquals(com.squartor.reader.model.ReadingFlowMode.cover, migrated.mangaReadingFlow)
        assertEquals(com.squartor.reader.model.ReaderBackgroundId.warm, migrated.mangaReaderBackground)
        assertEquals("quality", migrated.mangaEnhancePreset)

        // 4. Settings -> Reading & Typography subpage obeys Zero Borders and wires all 3 scope tabs + MIT ArtCNN credit.
        val srcRoot = listOf(
            java.io.File("src/main/kotlin/com/squartor/reader"),
            java.io.File("app/src/main/kotlin/com/squartor/reader"),
            java.io.File("android/app/src/main/kotlin/com/squartor/reader"),
        ).first { it.isDirectory }
        val readingSubPageSrc = java.io.File(srcRoot, "ui/screens/SettingsReadingSubPage.kt").readText()
        val catalogSrc = java.io.File(srcRoot, "ui/screens/SettingsMainCatalog.kt").readText()
        val aboutEngineSrc = java.io.File(srcRoot, "ui/screens/SettingsAboutUpdateEngine.kt").readText()
        val artCnnSrc = java.io.File(srcRoot, "ui/reader/ArtCnnGles31Upscaler.kt").readText()
        val aboutSubSrc = java.io.File(srcRoot, "ui/screens/SettingsAboutSubPage.kt").readText()
        assertTrue(
            "SettingsReadingSubPage must have zero .border() calls, 3 scope tabs, paper color swatches, clean minimal copy, and ArtCNN MIT credit",
            !readingSubPageSrc.contains(".border(") &&
                readingSubPageSrc.contains("General(\"通用\")") &&
                readingSubPageSrc.contains("Novel(\"小说\")") &&
                readingSubPageSrc.contains("Manga(\"漫画\")") &&
                readingSubPageSrc.contains("NovelTypographyLivePreviewCard(") &&
                readingSubPageSrc.contains("MangaLayoutLivePreviewCard(") &&
                readingSubPageSrc.contains("optionSwatchProvider = { bg -> paperSwatchColor(bg, accentFill) }") &&
                !readingSubPageSrc.contains("当前默认总览") &&
                !readingSubPageSrc.contains("竖向条漫连续流") &&
                catalogSrc.contains("SettingsSubPage.Reading") &&
                aboutEngineSrc.contains("https://github.com/Artoriuz/ArtCNN"),
        )
        // 5. Wave 32: UBO constant-RAM FP16 ArtCNN (zero SSBO), low-priority EGL preemption, 192px micro-strips,
        //    reader-exit cancellation, and constant-height AppUpdateReleaseSheet (zero outer sheet height jump).
        val chunk0 = com.squartor.reader.ui.reader.ArtCnnGles31Upscaler.sliceMidLayerChunkWeights(
            layerFloats = qualPack.layers[1].floats,
            groups = 8,
            ogStart = 0,
            ogCount = 2,
        )
        val chunk3 = com.squartor.reader.ui.reader.ArtCnnGles31Upscaler.sliceMidLayerChunkWeights(
            layerFloats = qualPack.layers[1].floats,
            groups = 8,
            ogStart = 6,
            ogCount = 2,
        )
        assertEquals(2 * 4 + 2 * 8 * 36 * 4, chunk0.size)
        assertEquals(chunk0.size, chunk3.size)
        assertEquals(qualPack.layers[1].floats[6 * 4], chunk3[0], 1e-6f)
        // Verify exact bit-for-bit FP16 weight packing round-trip across ALL 47,716 C4F32_DS weights
        for (layer in qualPack.layers) {
            for (f in layer.floats) {
                val h = com.squartor.reader.ui.reader.ArtCnnWeightPack.floatToHalfBits(f)
                val back = com.squartor.reader.ui.reader.ArtCnnWeightPack.halfBitsToFloat(h)
                assertEquals(f, back, 1e-6f)
            }
        }
        assertTrue(
            "ArtCNN must use std140 UBOs (zero std430 SSBO), shared uvec2 tiles, gl_WorkGroupID.z og parallelism, L2-resident 2D micro-tiles, LOW GPU priority, and constant-height update sheet",
            artCnnSrc.contains("layout(std140, binding = 1) uniform Weights { mediump vec4") &&
                !artCnnSrc.contains("std430") &&
                artCnnSrc.contains("shared highp uvec2 tile[") &&
                artCnnSrc.contains("int localOg = int(gl_WorkGroupID.z);") &&
                artCnnSrc.contains("val tileW = if (model.groups >= 8) 288 else 384") &&
                artCnnSrc.contains("0x3100, 0x3103") &&
                artCnnSrc.contains("isPaused: () -> Boolean") &&
                aboutSubSrc.contains("val totalLowerStageDp = 268f"),
        )
        // Verify toChromeGlassStyle() preserves waterfall filter/transition + chrome fields while
        // keeping LocalReadingStyle invariant across reader-only toggles (e.g. mangaEnhancePreset).
        val baseChrome = ReadingStyle(
            darkWaterfallFilter = com.squartor.reader.model.LightWaterfallFilter.cinema,
            mangaEnhancePreset = "quality",
            fontSize = 24f,
        )
        val switchedFilter = baseChrome.withActiveWaterfallFilter(
            isLight = false,
            filter = com.squartor.reader.model.LightWaterfallFilter.split,
        )
        val switchedPreset = baseChrome.copy(mangaEnhancePreset = "off", fontSize = 18f)
        assertEquals(
            com.squartor.reader.model.LightWaterfallFilter.split,
            switchedFilter.toChromeGlassStyle().activeWaterfallFilter(isLight = false),
        )
        assertEquals(baseChrome.toChromeGlassStyle(), switchedPreset.toChromeGlassStyle())

        // Verify GlasmioLiquidMenuMorphMotion rigidly tracks scrolled anchors during collapse
        // (zero chase-lag collision onto neighboring rows) and snaps closed once folded on scroll.
        val morph = com.squartor.reader.ui.glass.GlasmioLiquidMenuMorphMotion()
        val src0 = androidx.compose.ui.geometry.Rect(700f, 1600f, 940f, 1684f)
        val dst0 = androidx.compose.ui.geometry.Rect(420f, 900f, 980f, 1684f)
        morph.initialize(source = src0, target = dst0, targetRadius = 60f, density = 3f)
        morph.snapTo(true)
        morph.retarget(false)
        // Advance 90ms mid-collapse then scroll 180px down: sourceLobe must shift rigidly by +180px.
        morph.advanceBy(0.09f)
        val beforeShiftTop = morph.frame.sourceLobe!!.top
        val srcScrolled = src0.translate(0f, 180f)
        val snappedMid = morph.updateSource(srcScrolled, through = srcScrolled, allowScrollSnap = false)
        assertFalse(snappedMid)
        assertEquals(beforeShiftTop + 180f, morph.frame.sourceLobe!!.top, 1.5f)
        // Advance until content has folded (< 0.08) then scroll again: compact menu snaps settled immediately.
        morph.advanceBy(0.30f)
        val srcScrolled2 = srcScrolled.translate(0f, -120f)
        val snappedAfterFold = morph.updateSource(srcScrolled2, through = srcScrolled2, allowScrollSnap = true)
        assertTrue(snappedAfterFold)
        assertEquals(srcScrolled2.top, morph.frame.sourceLobe!!.top, 0.5f)

        // Wave 33 regressions:
        // 1. Update sheet must retain last non-null payload across visible=false slide-out.
        // 2. Shelf list multi-select badge must overlay at TopEnd without inflating 14dp eyebrow row.
        // 3. Detail origin rect sanitizer rejects NaN / off-screen / oversized coordinates.
        // 4. Unified Hero blur pyramid guards every scratch draw by bakedL* with sharp fallback.
        val shelfRowsSrc = java.io.File(srcRoot, "ui/screens/ShelfComponentsRows.kt").readText()
        val heroFreezeSrc = java.io.File(srcRoot, "MainReaderHeroTransitions.kt").readText()
        val detailPageSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailPage.kt").readText()
        assertTrue(aboutSubSrc.contains("val displayResult = updateResult ?: retainedResult"))
        assertTrue(
            shelfRowsSrc.contains(".align(Alignment.TopEnd)") &&
                shelfRowsSrc.contains("eyebrowBadgeEndReserve") &&
                !shelfRowsSrc.contains("AnimatedVisibility("),
        )
        assertTrue(
            heroFreezeSrc.contains("} else if (heroUnifiedFreezeState.bakedL1) {") &&
                heroFreezeSrc.contains("} else if (heroUnifiedFreezeState.bakedL2) {") &&
                heroFreezeSrc.contains("} else if (heroUnifiedFreezeState.bakedL3) {"),
        )
        assertTrue(
            detailPageSrc.contains("var activeBackGestureOwner by remember(summaryKey)") &&
                detailPageSrc.contains("var committed = false"),
        )
        assertEquals(
            null,
            com.squartor.reader.ui.screens.sanitizeDetailOriginRect(
                androidx.compose.ui.geometry.Rect(-1080f, 500f, -800f, 900f),
                windowWidthPx = 1080f,
                windowHeightPx = 2400f,
            ),
        )
        assertEquals(
            null,
            com.squartor.reader.ui.screens.sanitizeDetailOriginRect(
                androidx.compose.ui.geometry.Rect(Float.NaN, 500f, 300f, 900f),
                windowWidthPx = 1080f,
                windowHeightPx = 2400f,
            ),
        )
        assertNotNull(
            com.squartor.reader.ui.screens.sanitizeDetailOriginRect(
                androidx.compose.ui.geometry.Rect(45f, 1513f, 333f, 1924f),
                windowWidthPx = 1080f,
                windowHeightPx = 2400f,
            ),
        )

        // Wave 34 regressions:
        // 1. ContentBlockingSubPage has zero nested boxes around input/chips, zero borders, zero verbose captions.
        // 2. Shelf & Stats Annotations search bars drop redundant inner Close (×) button.
        // 3. Venera engine supports generic single-flight auto re-login on 401/402/403(www-authenticate)
        //    and single-flight episode URL refresh fallback.
        // 4. Online comic comments forward replyTo end-to-end and render expandable inline nested replies (楼中楼).
        val blockingSrc = java.io.File(srcRoot, "ui/screens/SettingsContentBlockingSubPage.kt").readText()
        val shelfFilterSrc = java.io.File(srcRoot, "ui/screens/ShelfFilterBarComponents.kt").readText()
        val annotWallCompSrc = java.io.File(srcRoot, "ui/screens/StatsAnnotationsWallComponents.kt").readText()
        val veneraJsSrc = java.io.File(srcRoot, "comic/VeneraJsBootstrapRuntime.kt").readText()
        val veneraRuntimeSrc = java.io.File(srcRoot, "comic/VeneraQuickJsRuntime.kt").readText()
        val veneraRepoSrc = java.io.File(srcRoot, "comic/VeneraSourceRepository.kt").readText()
        val webComicEngineSrc = java.io.File(srcRoot, "comic/WebComicStreamEngine.kt").readText()
        val commentsItemsSrc = java.io.File(srcRoot, "ui/screens/OnlineComicCommentsItems.kt").readText()
        assertTrue(
            "ContentBlockingSubPage must use decoupled input+Add pills, fixed-height header, non-clipping empty/chip transitions, zero borders, and zero verbose captions",
            !blockingSrc.contains(".border(") &&
                !blockingSrc.contains("animateContentSize(") &&
                !blockingSrc.contains("shrinkHorizontally(") &&
                !blockingSrc.contains("在发现页、分类列表与在线搜索中自动隐藏") &&
                !blockingSrc.contains("可在上方输入添加") &&
                blockingSrc.contains("subtitle = \"\"") &&
                blockingSrc.contains(".height(24.dp)") &&
                blockingSrc.contains("animateColorAsState(") &&
                blockingSrc.contains("MutableTransitionState("),
        )
        assertTrue(
            "Shelf & Stats Annotations search bars must not render redundant inner Close button",
            !shelfFilterSrc.contains("清除搜索词") &&
                !annotWallCompSrc.contains("清空搜索"),
        )
        assertTrue(
            "Venera runtime & repo must support generic auto re-login and expired episode URL refresh",
            veneraJsSrc.contains("globalThis.__sqReLogin = async function(sourceKey)") &&
                veneraRuntimeSrc.contains("suspend fun tryAutoReLogin(sourceKey: String): Boolean") &&
                veneraRepoSrc.contains("internal suspend fun tryAutoReLoginOnce(") &&
                veneraRepoSrc.contains("private fun isAuthChallengeImageResponse(") &&
                webComicEngineSrc.contains("private suspend fun refreshEpisodeImageUrls("),
        )
        assertTrue(
            "Online comic comments must forward replyTo and render inline nested replies (楼中楼)",
            veneraJsSrc.contains("globalThis.__sqLoadComments = async function(sourceKey, comicId, subId, page, replyTo)") &&
                veneraRuntimeSrc.contains("replyTo: String? = null") &&
                veneraRepoSrc.contains("replyTo: String? = null") &&
                commentsItemsSrc.contains("internal data class CommentRepliesThreadState(") &&
                commentsItemsSrc.contains("private fun OnlineComicSubReplyItem(") &&
                detailPageSrc.contains("fun toggleCommentReplies(cm: VeneraComicComment)"),
        )

        // Wave 35 + Wave 36 regressions: Fixed-Layout EPUB & PDF must support all 4 ReadingFlowModes
        // (Cover + Slide + Curl + Scroll) via shared CustomPageFlowComponents, persist FXL rasterized pages
        // to disk cache, prioritize all visible pages in scroll mode, align 460f spring, and have zero borders.
        val fxlCtrlSrc = java.io.File(srcRoot, "ui/reader/FixedLayoutEpubControls.kt").readText()
        val fxlVpSrc = java.io.File(srcRoot, "ui/reader/FixedLayoutEpubViewport.kt").readText()
        val pdfVpSrc = java.io.File(srcRoot, "ui/reader/PdfReaderViewport.kt").readText()
        val customFlowSrc = java.io.File(srcRoot, "ui/reader/CustomPageFlowComponents.kt").readText()
        val settingsSheetsSrc = java.io.File(srcRoot, "ui/reader/ReaderSettingsSheets.kt").readText()
        val fontTabSrc = java.io.File(srcRoot, "ui/reader/ReaderFontAndMangaSettingsTab.kt").readText()
        val mangaUpscaleSrc = java.io.File(srcRoot, "ui/reader/MangaUpscaleShader.kt").readText()
        val morphSheetHostSrc = java.io.File(srcRoot, "ui/reader/ReaderMorphingSheetHost.kt").readText()
        val seriesSubModalsSrc = java.io.File(srcRoot, "ui/screens/ShelfSeriesSubModals.kt").readText()
        val bookAndSeriesSheetsSrc = java.io.File(srcRoot, "ui/screens/ShelfBookAndSeriesSheets.kt").readText()
        assertTrue(
            "FixedLayoutEpub & PDF must wire Cover/Curl/Slide/Scroll, FXL disk cache, scroll visible priority, FXL Aa filtering, zero page borders, keyed Curl slots, cacheKey-scoped ArtCNN state, BookInfo capsule accent parity, and canonical bottom sheet for Series book edit",
            customFlowSrc.contains("internal fun Modifier.customPagedCoverPageTurn(") &&
                customFlowSrc.contains("internal fun CustomBitmapCurlPageStage(") &&
                customFlowSrc.contains("key(activeFrontSlotIdx)") &&
                customFlowSrc.contains("key(activeUnderSlotIdx)") &&
                fxlCtrlSrc.contains("CustomBitmapCurlPageStage(") &&
                fxlCtrlSrc.contains("animateFadeIn = false") &&
                fxlCtrlSrc.contains("customPagedCoverPageTurn(") &&
                fxlCtrlSrc.contains("FixedLayoutPageBitmapCache.tryLoadDiskPage(") &&
                fxlCtrlSrc.contains("layoutInfo.visibleItemsInfo") &&
                fxlCtrlSrc.contains("PagerDefaults.flingBehavior(") &&
                !fxlCtrlSrc.contains(".border(") &&
                fxlVpSrc.contains("persistDiskPageAsyncAndRecycle(") &&
                fxlVpSrc.contains("stiffness = 460f") &&
                fxlVpSrc.contains("abs(pagerState.currentPageOffsetFraction) <= 0.002f") &&
                pdfVpSrc.contains("CustomBitmapCurlPageStage(") &&
                pdfVpSrc.contains("customPagedCoverPageTurn(") &&
                pdfVpSrc.contains("PagerDefaults.flingBehavior(") &&
                !pdfVpSrc.contains(".border(") &&
                settingsSheetsSrc.contains("LocalReaderFixedPageMode.current") &&
                fontTabSrc.contains("else if (isFixedPageMode)") &&
                mangaUpscaleSrc.contains("var bakedState by remember(cacheKey)") &&
                !mangaUpscaleSrc.contains("val baked by produceState") &&
                morphSheetHostSrc.contains("val previewActiveTint = resolveReaderCrispAccent(effectiveGlassPalette, isPaperDark)") &&
                morphSheetHostSrc.contains("anchorTintOverride = resolveGlassOrbAnchorTint(readerHudLightTint)") &&
                seriesSubModalsSrc.contains("BookMetaEditBottomSheet(") &&
                !seriesSubModalsSrc.contains("BookMetaEditMorphingPanel(") &&
                !bookAndSeriesSheetsSrc.contains(".border("),
        )

        // Wave 39 + Wave 40 regressions:
        // - Shelved ("搁置") 4th shelf tab + 5-slot batch dock (`阅读状态`) + selection top-right capsule hidden
        // - Unified borderless BatchReadingStatusBottomSheet (重读/已读完 + 加入搁置/移出搁置) shared by Shelf & Series
        // - Pure metadata BookMetaEditBottomSheet (no bottom status buttons), symmetric 2-pill Series manage bar,
        //   clean single-volume `···` popover (no `标记已读完`/`搁置本书`), and Series fast-scroll open cover handoff fix.
        val miniDockHelpersSrc = java.io.File(srcRoot, "ui/screens/FloatingBottomMiniDockHelpers.kt").readText()
        val miniDockSrc = java.io.File(srcRoot, "ui/screens/FloatingBottomMiniDock.kt").readText()
        val straddlePillSrc = java.io.File(srcRoot, "ui/screens/ShelfStraddlingFilterPill.kt").readText()
        val shelfScreenSrc = java.io.File(srcRoot, "ui/screens/ShelfScreen.kt").readText()
        val shelfMenusSrc = java.io.File(srcRoot, "ui/screens/ShelfHeaderMenusAndSwitcher.kt").readText()
        val shelfDialogsSrc = java.io.File(srcRoot, "ui/screens/ShelfDialogs.kt").readText()
        val liquidDockExtrasSrc = java.io.File(srcRoot, "ui/glass/LiquidDockExtras.kt").readText()
        val liquidNavDockSrc = java.io.File(srcRoot, "ui/glass/LiquidNavigationDock.kt").readText()
        val topRightCapsuleSrc = java.io.File(srcRoot, "MainTopRightCapsule.kt").readText()
        val seriesPhysicsSrc = java.io.File(srcRoot, "ui/screens/ShelfSeriesPhysicsAndHull.kt").readText()
        val seriesModalSrc = java.io.File(srcRoot, "ui/screens/ShelfSeriesModal.kt").readText()
        val readingNowSrc = java.io.File(srcRoot, "ui/screens/ReadingNowScreen.kt").readText()
        val adaptiveHeaderSrc = java.io.File(srcRoot, "ui/screens/ShelfAdaptiveHeader.kt").readText()
        val onlineUpdatesPageSrc = java.io.File(srcRoot, "ui/screens/OnlineComicUpdatesPage.kt").readText()
        val onlineUpdatesCompSrc = java.io.File(srcRoot, "ui/screens/OnlineComicUpdatesComponents.kt").readText()
        val dockOverlayLayersSrc = java.io.File(srcRoot, "ui/glass/LiquidNavigationDockOverlayLayers.kt").readText()
        val dockOrbsSrc = java.io.File(srcRoot, "ui/glass/LiquidDockOrbs.kt").readText()
        val sharedTopBarSrc = java.io.File(srcRoot, "MainSharedTopBar.kt").readText()
        val iconsSrc = java.io.File(srcRoot, "ui/icons/SquartorIcons.kt").readText()
        val shelfGridTilesSrc = java.io.File(srcRoot, "ui/screens/ShelfBookGridTiles.kt").readText()
        val shelfPagerSrc = java.io.File(srcRoot, "ui/screens/ShelfBookGridPager.kt").readText()
        assertTrue(
            "Wave 39/40/41/42 Shelved, unified BatchReadingStatus sheet, hollow Flag batch icon, unclipped 4-tab MiniDock, Series scroll-open handoff, and Shelf-scoped accent transitions must keep all invariants",
            miniDockHelpersSrc.contains("listOf(\"在读\", \"未读\", \"全部\", \"搁置\")") &&
                miniDockHelpersSrc.contains("MINI_DOCK_SHELF_MAX_WIDTH") &&
                miniDockSrc.contains("MINI_DOCK_SHELF_MAX_WIDTH") &&
                miniDockSrc.contains("maxOf(MINI_DOCK_MAX_WIDTH.value, MINI_DOCK_SHELF_MAX_WIDTH.value)") &&
                miniDockSrc.contains("shelfAccentPaletteProvider") &&
                straddlePillSrc.contains("labels.size >= 4") &&
                shelfScreenSrc.contains("selectionRightPillAlphaState") &&
                !shelfScreenSrc.contains("val selectionRightPillAlpha by animateFloatAsState") &&
                !shelfScreenSrc.contains("val shelfWaterfallSeedColor by animateColorAsState") &&
                shelfScreenSrc.contains("onOpenReadingStatus") &&
                shelfScreenSrc.contains("shelfAccentPaletteState = shelfAccentPaletteState") &&
                shelfScreenSrc.contains("internal val LocalShelfAccentPalette") &&
                shelfRowsSrc.contains("LocalShelfAccentPalette.current?.value") &&
                shelfGridTilesSrc.contains("LocalShelfAccentPalette.current?.value") &&
                shelfPagerSrc.contains("LocalShelfAccentPalette.current?.value") &&
                sharedTopBarSrc.contains("var tab1AccentPalette by mutableStateOf<AppPalette?>(null)") &&
                sharedTopBarSrc.contains("val resolvedTab1AccentPalette: AppPalette?") &&
                !shelfMenusSrc.contains("标记为已读完") &&
                !shelfMenusSrc.contains("移出搁置") &&
                topRightCapsuleSrc.contains("!host.tab1IsSelectionMode") &&
                liquidNavDockSrc.contains("5f") &&
                liquidNavDockSrc.contains("shelfAccentFracAnim") &&
                liquidNavDockSrc.contains("resolveEffectiveOrbAccentPalette") &&
                dockOverlayLayersSrc.contains("activeTintResolver().toArgb()") &&
                dockOrbsSrc.contains("accentPaletteProvider: (() -> AppPalette)? = null") &&
                iconsSrc.contains("val Flag: ImageVector") &&
                liquidDockExtrasSrc.contains("icon = SquartorIcons.Flag") &&
                liquidDockExtrasSrc.contains("label = \"阅读状态\"") &&
                seriesSubModalsSrc.contains("BatchReadingStatusBottomSheet(") &&
                seriesSubModalsSrc.contains("text = \"阅读状态\"") &&
                !seriesSubModalsSrc.contains("label = \"从头阅读\"") &&
                !seriesSubModalsSrc.contains("label = \"标记已读完\"") &&
                !seriesSubModalsSrc.contains("搁置本书") &&
                !seriesSubModalsSrc.contains(".border(") &&
                bookAndSeriesSheetsSrc.contains("internal fun BatchReadingStatusBottomSheet(") &&
                bookAndSeriesSheetsSrc.contains("internal fun SelectedBooksCoverDeck(") &&
                !bookAndSeriesSheetsSrc.contains("标注为已读完") &&
                !bookAndSeriesSheetsSrc.contains(".border(") &&
                shelfDialogsSrc.contains("BatchReadingStatusBottomSheet(") &&
                shelfDialogsSrc.contains("SelectedBooksCoverDeck(") &&
                !shelfDialogsSrc.contains(".border(") &&
                seriesPhysicsSrc.contains("scrolledWhileOpening") &&
                seriesPhysicsSrc.contains("isScrolledFromTopProvider") &&
                seriesModalSrc.contains("morphState.isScrolledFromTopProvider") &&
                readingNowSrc.contains("!it.isShelved && it.lastReadAtMillis != null") &&
                adaptiveHeaderSrc.contains("!it.isShelved && !it.isFinished") &&
                onlineUpdatesPageSrc.contains("!book.isShelved &&") &&
                onlineUpdatesCompSrc.contains("!book.isShelved &&"),
        )
    }

    @Test
    fun wave44_video1Video2AndZeroDegradationPerfGuardsHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val topLeftCapsuleSrc = java.io.File(srcRoot, "MainTopLeftCapsule.kt").readText()
        val detailPageSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailPage.kt").readText()
        val detailHeaderSrc = java.io.File(srcRoot, "ui/screens/OnlineDetailHeaderAndSynopsis.kt").readText()
        val shelfChromeHostSrc = java.io.File(srcRoot, "ui/screens/ShelfScreenChromeHost.kt").readText()
        val mainSubpagesSrc = java.io.File(srcRoot, "MainSubpagesLayer.kt").readText()
        val mainAppShellSrc = java.io.File(srcRoot, "MainAppShell.kt").readText()
        val mainTabsContentSrc = java.io.File(srcRoot, "MainTabsContent.kt").readText()
        val mainChromeDockSrc = java.io.File(srcRoot, "MainChromeAndDockHost.kt").readText()
        val mangaLayersSrc = java.io.File(srcRoot, "ui/reader/ReaderMangaAndImageLayers.kt").readText()
        val mangaUpscaleSrc = java.io.File(srcRoot, "ui/reader/MangaUpscaleShader.kt").readText()
        val readerScreenSrc = java.io.File(srcRoot, "ui/reader/ReaderScreen.kt").readText()
        val readerOverlaySrc = java.io.File(srcRoot, "ui/reader/ReaderOverlayChrome.kt").readText()
        assertTrue(
            "Wave 44 Video1/Video2 fixes and zero-degradation performance optimizations must remain intact",
            topLeftCapsuleSrc.contains("detailPageOverlayContentState?.value != null") &&
                detailPageSrc.contains("rootPopoverHost?.dismissAndEvictAll()") &&
                shelfChromeHostSrc.contains("frozenBottomClearanceDp") &&
                mainSubpagesSrc.contains("readerFullyOpaqueState?.value == true") &&
                mainAppShellSrc.contains("statsFlipActive || statsFocusAnimating -> 32L") &&
                mainTabsContentSrc.contains("val warmTab0Bmp = if (") &&
                mainChromeDockSrc.contains("Snapshot.withoutReadObservation") &&
                mangaLayersSrc.contains("label = \"mangaPageBreathAlpha\"") &&
                mangaLayersSrc.contains(".drawBehind {") &&
                mangaUpscaleSrc.contains("extendQuietWindowMs(900L)") &&
                readerScreenSrc.contains("delay(320L)") &&
                readerScreenSrc.contains("settingsEnhancePreviewArmed") &&
                readerOverlaySrc.contains("delay(450L)") &&
                !detailHeaderSrc.contains("BoxWithConstraints("),
        )
    }

    @Test
    fun wave45_sunlitYellowA1DetailScrollAndVeneraInitRefreshGuardsHold() {
        // 1. A1 Sunlit Yellow revival: bright yellow seed stays luminous honey-gold with adaptive #141416 ink
        val rawSunlit = Color(0xFFF5DF36)
        val refinedSunlit = com.squartor.reader.ui.glass.refineCoverOklchSeedColor(rawSunlit)
        val yellowDark = buildPaletteFromSeed(refinedSunlit, isLight = false, label = "在读封面", id = AppThemeId.wallpaper)
        val yellowLight = buildPaletteFromSeed(refinedSunlit, isLight = true, label = "在读封面", id = AppThemeId.wallpaper)

        val darkFill = com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(yellowDark, isDark = true)
        val lightFill = com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(yellowLight, isDark = false)
        assertTrue("Dark sunlit honey-gold CTA must stay rich gold (lum in 0.28..0.42), got ${darkFill.luminance()}", darkFill.luminance() in 0.28f..0.42f)
        assertTrue("Light sunlit honey-gold CTA must stay rich gold (lum in 0.26..0.40), got ${lightFill.luminance()}", lightFill.luminance() in 0.26f..0.40f)
        assertEquals(Color.White, com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(darkFill))
        assertEquals(Color.White, com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(lightFill))

        val darkInk = com.squartor.reader.ui.glass.resolveAppleCrispAccentInk(yellowDark, isDark = true)
        val lightInk = com.squartor.reader.ui.glass.resolveAppleCrispAccentInk(yellowLight, isDark = false)
        assertTrue("Dark sunlit accent ink must glow warm gold, got $darkInk", darkInk.luminance() >= 0.55f && darkInk.red > darkInk.blue * 2f)
        assertTrue("Light sunlit accent ink on #FFFFFF must stay WCAG-readable warm amber (lum <= 0.24f), got $lightInk", lightInk.luminance() <= 0.24f && lightInk.red > lightInk.blue * 2f)

        val darkPaper = com.squartor.reader.model.ReaderPalette(
            com.squartor.reader.model.ReaderBackgroundId.black, "纯黑", Color.Black, Color.White, Color.Gray,
        )
        val yellowReaderGlass = com.squartor.reader.ui.reader.ReaderGlassColors.from(yellowDark, darkPaper, 0.5f)
        assertEquals(Color.White, yellowReaderGlass.solidSelectedInk)

        // Murky dark brown/olive must still stay restrained to refined mocha + pure white ink
        val murkyBrown = Color(0xFF8C7228)
        val refinedBrown = com.squartor.reader.ui.glass.refineCoverOklchSeedColor(murkyBrown)
        val brownDark = buildPaletteFromSeed(refinedBrown, isLight = false, label = "在读封面", id = AppThemeId.wallpaper)
        val brownFill = com.squartor.reader.ui.glass.resolveAppleSolidAccentFill(brownDark, isDark = true)
        assertEquals(Color.White, com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(brownFill))

        // 2. Detail page scroll fix + Wave 46 Desktop Chrome UA, Detail slide chrome, and cover color prewarm guards
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val detailPageSrc = java.io.File(srcRoot, "ui/screens/OnlineComicDetailPage.kt").readText()
        val detailHeaderSrc = java.io.File(srcRoot, "ui/screens/OnlineDetailHeaderAndSynopsis.kt").readText()
        val detailChromeSrc = java.io.File(srcRoot, "ui/screens/OnlineDetailFloatingChrome.kt").readText()
        val coverHelpersSrc = java.io.File(srcRoot, "ui/glass/AmbientCoverColorCacheHelpers.kt").readText()
        val veneraHttpSrc = java.io.File(srcRoot, "comic/VeneraHttpClientBridge.kt").readText()
        val veneraBootSrc = java.io.File(srcRoot, "comic/VeneraJsBootstrap.kt").readText()
        val veneraRuntimeSrc = java.io.File(srcRoot, "comic/VeneraJsBootstrapRuntime.kt").readText()
        val veneraQuickJsSrc = java.io.File(srcRoot, "comic/VeneraQuickJsRuntime.kt").readText()
        val uaLine = veneraHttpSrc.substringAfter("DEFAULT_USER_AGENT =").substringBefore("\n\n")
        assertTrue(
            "Wave 45/46 Detail scroll, white CTA ink, Desktop Chrome UA, Dock slide motion, and cover color prewarm guards must hold",
            detailPageSrc.contains("PointerEventPass.Final") &&
                detailHeaderSrc.contains("resolveAppleSolidAccentOnInk(primarySolidBg)") &&
                detailChromeSrc.contains("SquartorMotion.DockRetreatUp") &&
                detailChromeSrc.contains("SquartorMotion.DockRetreatDown") &&
                detailChromeSrc.contains("computeUnifiedBottomDockRetreatAlpha") &&
                coverHelpersSrc.contains("val needsColorNow = !colorCache.containsKey(cKey)") &&
                !uaLine.contains("Mobile") &&
                uaLine.contains("Windows NT 10.0") &&
                veneraBootSrc.contains("globalThis.__sqRunSourceInit") &&
                veneraBootSrc.contains("_activeInitHttpBucket") &&
                veneraRuntimeSrc.contains("_runDeclaredRefreshHooks") &&
                veneraRuntimeSrc.contains("__sqInitSettledPromise") &&
                veneraQuickJsSrc.contains("__sqRunSourceInit(__inst"),
        )
    }

    @Test
    fun wave46_lightColorWashPopoverAccentTextStaysPureWhiteAndHueSafe() {
        val baseLight = buildPaletteFromSeed(
            seed = Color(0xFF14B8A6),
            isLight = true,
            label = "在读封面",
            id = AppThemeId.wallpaper,
        )
        val washPopoverPalette = baseLight.copy(
            primary = Color.White,
            primarySoft = Color.White,
            text = Color.White.copy(alpha = 0.80f),
            muted = Color.White.copy(alpha = 0.74f),
        )
        assertEquals(
            "Light-mode color-wash popover selected accent must stay pure luminous white, never brown 0xFFA76200",
            Color.White,
            washPopoverPalette.accentText,
        )

        val brightYellowOnWhiteCanvas = baseLight.copy(
            primary = Color(0xFFEAB308),
            text = Color(0xFF1C1C1E),
        )
        assertEquals(
            "Bright yellow primary on dark-ink #FFFFFF canvas should darken to WCAG warm amber",
            Color(0xFFA76200),
            brightYellowOnWhiteCanvas.accentText,
        )

        val brightCyanOnWhiteCanvas = baseLight.copy(
            primary = Color(0xFF22D3EE),
            text = Color(0xFF1C1C1E),
        )
        val cyanInk = brightCyanOnWhiteCanvas.accentText
        assertTrue(
            "Bright cyan primary on #FFFFFF canvas must preserve cyan hue instead of collapsing to amber/brown, got $cyanInk",
            cyanInk != Color(0xFFA76200) && cyanInk.blue > cyanInk.red && cyanInk.luminance() < 0.42f,
        )

        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val readingNowOverlays = java.io.File(srcRoot, "ui/screens/ReadingNowScreenOverlaysAndHelpers.kt").readText()
        val shelfMenus = java.io.File(srcRoot, "ui/screens/ShelfHeaderMenusAndSwitcher.kt").readText()
        val topRightSlots = java.io.File(srcRoot, "MainTopRightCapsuleSlots.kt").readText()
        assertTrue(
            "All three Light-mode color-wash popovers must pass white primary + primarySoft",
            readingNowOverlays.contains("primary = Color.White,\n                primarySoft = Color.White,") &&
                shelfMenus.contains("primary = Color.White,\n                        primarySoft = Color.White,") &&
                topRightSlots.contains("primary = Color.White,\n                    primarySoft = Color.White,"),
        )
    }

    @Test
    fun wave46_miniDockDarkModeAnnotationsWallPolaritySyncGuardsHold() {
        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val miniDockSrc = java.io.File(srcRoot, "ui/screens/FloatingBottomMiniDock.kt").readText()
        val fusedDockSrc = java.io.File(srcRoot, "ui/glass/SinglePassAgslFusedDockGlass.kt").readText()
        val singleAgslSrc = java.io.File(srcRoot, "ui/glass/SinglePassAgslLiquidGlass.kt").readText()
        assertTrue(
            "Mini-Dock must track appIsLight via reactive snapshot State and fused AGSL glass must invalidate + re-record on polarity flip with dedicated RuntimeShader",
            miniDockSrc.contains("val latestAppIsLightState = rememberUpdatedState(appPalette.isLight)") &&
                miniDockSrc.contains("val cleanDark = if (latestAppIsLightState.value) 0f else 1f") &&
                fusedDockSrc.contains("val latestAppIsLight by rememberUpdatedState(appIsLight)") &&
                fusedDockSrc.contains("val polarityRefreshTick = remember { mutableIntStateOf(0) }") &&
                fusedDockSrc.contains("val darkPolarityCrossed = drawCache.uDark.isNaN() ||") &&
                fusedDockSrc.contains("if (geoChanged || bakeChanged || darkPolarityCrossed)") &&
                !singleAgslSrc.contains("private var fusedDualShader: RuntimeShader?"),
        )
    }

    @Test
    fun wave46_statsPosterCoverlessTypographicPrewarmAndZeroColorSnapHold() {
        val teal = Color(0xFF14B8A6)
        val (topGrad, botGrad) = com.squartor.reader.ui.screens.StatsTypographicCoverCache
            .resolveBaseGradientColors("book-coverless-test", teal)
        assertTrue(
            "Coverless Stats fallback gradient must stay calm dark slate matching StatsTypographicCoverCache, got top=$topGrad bot=$botGrad",
            topGrad.luminance() < 0.08f && botGrad.luminance() < 0.05f && topGrad.red < 0.25f,
        )

        val palette = buildPaletteFromSeed(teal, isLight = true, label = "在读封面", id = AppThemeId.wallpaper)
        val txtBook = BookEntry(
            id = "coverless-txt-1",
            title = "测试无封面轻小说",
            author = "测试作者",
            format = BookFormat.txt,
            bookDir = "/tmp",
            sourcePath = "/tmp/test.txt",
            importedAtMillis = 1_000L,
            chapters = emptyList(),
        )
        com.squartor.reader.ui.screens.StatsTypographicCoverCache.clear()
        val beforeTick = com.squartor.reader.ui.screens.StatsTypographicCoverCache.versionTick
        val added = com.squartor.reader.ui.screens.StatsTypographicCoverCache.prewarmBatch(
            books = listOf(txtBook),
            palette = palette,
            convertToSimplified = false,
        )
        assertTrue(added)
        com.squartor.reader.ui.screens.StatsTypographicCoverCache.notifyCacheUpdated()
        assertEquals(beforeTick + 1, com.squartor.reader.ui.screens.StatsTypographicCoverCache.versionTick)
        assertNotNull(
            com.squartor.reader.ui.screens.StatsTypographicCoverCache.getCached(txtBook, palette, false),
        )

        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader")
        val tabsHostSrc = java.io.File(srcRoot, "MainTabsHost.kt").readText()
        val posterCanvasSrc = java.io.File(srcRoot, "ui/screens/StatsPosterWallCanvas.kt").readText()
        val posterRendererSrc = java.io.File(srcRoot, "ui/screens/StatsPosterWallRenderer.kt").readText()
        assertTrue(
            "Tab 2 prewarm/epoch must sync StatsTypographicCoverCache.versionTick and fallback renderer must match typographic slate gradient",
            tabsHostSrc.contains("StatsTypographicCoverCache.versionTick") &&
                tabsHostSrc.contains("prewarmStatsTypographicCoversForBooks(") &&
                posterCanvasSrc.contains("val typoCoverTick = StatsTypographicCoverCache.versionTick") &&
                posterCanvasSrc.contains("StatsTypographicCoverCache.notifyCacheUpdated()") &&
                posterRendererSrc.contains("StatsTypographicCoverCache.resolveBaseGradientColors("),
        )
    }

    @Test
    fun wave46_detailPullDownOverscrollLockstepAndZeroWaveCurtainCutoffHold() {
        for (winH in listOf(720.dp, 840.dp, 914.dp)) {
            val coverW = 142.dp
            val header = com.squartor.reader.ui.screens.computeDetailLayout1HeaderMetrics(
                windowHeightDp = winH,
                topInset = 38.dp,
                heroCoverWidthDp = coverW,
            )
            val metrics = com.squartor.reader.ui.screens.computeDetailBackdropAndWaveMetrics(
                windowHeightDp = winH,
                headerMetrics = header,
                heroCoverWidthDp = coverW,
            )
            assertTrue(
                "fixedBackdropHeightDp (${metrics.fixedBackdropHeightDp}) must strictly exceed waveCurtainHeightDp (${metrics.waveCurtainHeightDp}) on $winH",
                metrics.fixedBackdropHeightDp >= metrics.waveCurtainHeightDp + 4.dp,
            )
            assertTrue(
                "waveCurtainHeightDp must preserve 18dp aurora headroom past floorEndYDp",
                metrics.waveCurtainHeightDp >= metrics.floorEndYDp + 18.dp,
            )
        }

        // Solid canvasBg sheet must start strictly at the 100% solid floor of the curved-wave
        // curtain (never chopping synopsis-less headers whose topH < waveCurtainHeightPx) and
        // track pull-down / pull-up overscroll 1:1 with the wave curtain & LazyColumn.
        val waveH = 1480f
        val viewportH = 2400f
        val restSheetTop = com.squartor.reader.ui.screens.computeDetailCanvasSheetTopYPx(
            waveCurtainHeightPx = waveH,
            scrollOffsetPx = 0f,
            overscrollPullPx = 0f,
            viewportHeightPx = viewportH,
        )
        assertEquals(waveH - 2f, restSheetTop, 0.01f)
        val pullDownSheetTop = com.squartor.reader.ui.screens.computeDetailCanvasSheetTopYPx(
            waveCurtainHeightPx = waveH,
            scrollOffsetPx = 0f,
            overscrollPullPx = 120f,
            viewportHeightPx = viewportH,
        )
        assertEquals(restSheetTop + 120f, pullDownSheetTop, 0.01f)
        val pullUpSheetTop = com.squartor.reader.ui.screens.computeDetailCanvasSheetTopYPx(
            waveCurtainHeightPx = waveH,
            scrollOffsetPx = 0f,
            overscrollPullPx = -90f,
            viewportHeightPx = viewportH,
        )
        assertEquals(restSheetTop - 90f, pullUpSheetTop, 0.01f)

        // Stretchy top portrait stays 1.0x at rest/pull-up and tracks waveAnchorPx 1:1 on pull-down.
        assertEquals(1f, com.squartor.reader.ui.screens.computeDetailBackdropPullScale(0f, 745f), 1e-4f)
        assertEquals(1f, com.squartor.reader.ui.screens.computeDetailBackdropPullScale(-80f, 745f), 1e-4f)
        val pullScale = com.squartor.reader.ui.screens.computeDetailBackdropPullScale(120f, 745f)
        assertEquals(745f, (745f + 120f) / pullScale, 0.01f)

        // Effective scroll offset must stay C0 continuous past item 0 even when topH < waveCurtainHeightPx.
        val topH = 1400f
        val itemHeights = intArrayOf(1400, 0, 130, 130)
        assertEquals(
            1399f,
            com.squartor.reader.ui.screens.computeDetailEffectiveScrollOffsetPx(0, 1399, topH, itemHeights, waveH),
            0.01f,
        )
        assertEquals(
            1400f,
            com.squartor.reader.ui.screens.computeDetailEffectiveScrollOffsetPx(1, 0, topH, itemHeights, waveH),
            0.01f,
        )
        assertEquals(
            1460f,
            com.squartor.reader.ui.screens.computeDetailEffectiveScrollOffsetPx(2, 60, topH, itemHeights, waveH),
            0.01f,
        )
        assertTrue(
            com.squartor.reader.ui.screens.computeDetailEffectiveScrollOffsetPx(5, 0, topH, itemHeights, waveH) > waveH,
        )

        val srcRoot = java.io.File("src/main/kotlin/com/squartor/reader/ui/screens")
        val detailBodySrc = java.io.File(srcRoot, "OnlineComicDetailBodyAndOverlays.kt").readText()
        val searchFaceSrc = java.io.File(srcRoot, "ReadingNowOnlineComicSearchFace.kt").readText()
        val updatesSrc = java.io.File(srcRoot, "OnlineComicUpdatesComponents.kt").readText()
        assertTrue(
            "OnlineComicDetailMainBody must disable native StretchOverscrollEffect and lockstep all layers via rememberTanhVerticalOverscrollState",
            detailBodySrc.contains("LocalOverscrollFactory provides null") &&
                detailBodySrc.contains("rememberTanhVerticalOverscrollState(") &&
                detailBodySrc.contains("computeDetailBackdropPullScale(") &&
                detailBodySrc.contains("computeDetailCanvasSheetTopYPx(") &&
                searchFaceSrc.contains("computeDetailBackdropAndWaveMetrics(") &&
                updatesSrc.contains("computeDetailBackdropAndWaveMetrics("),
        )
    }

    @Test
    fun wave46_coldStartFirstTapQuietGateAndZeroRenderThreadHalftoneReadbackHold() {
        com.squartor.reader.AppInteractionQuietGate.resetForTest()
        assertFalse(com.squartor.reader.AppInteractionQuietGate.isInteractionBusy())

        val sampleBmp = android.graphics.Bitmap.createBitmap(64, 96, android.graphics.Bitmap.Config.ARGB_8888)
        org.junit.Assert.assertNull(
            "Off-screen coldSplashPrebake (allowStartBake=false) must NOT trigger halftone background bakes for uncached bitmaps",
            com.squartor.reader.ui.screens.StatsMangaHalftoneCache.getOrRequest(
                src = sampleBmp,
                coverPath = null,
                allowStartBake = false,
                urgent = false,
            ),
        )
        org.junit.Assert.assertNull(
            com.squartor.reader.ui.screens.StatsMangaHalftoneCache.decodeBoundedSoftwareFromPath(null),
        )
        org.junit.Assert.assertNull(
            com.squartor.reader.ui.screens.StatsMangaHalftoneCache.decodeBoundedSoftwareFromPath("/nonexistent/squartor_missing.jpg"),
        )
        sampleBmp.recycle()

        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val mainActSrc = java.io.File(root, "MainActivity.kt").readText()
        val coordSrc = java.io.File(root, "MainReaderHeroCoordinator.kt").readText()
        val tabsHostSrc = java.io.File(root, "MainTabsHost.kt").readText()
        val heroTransSrc = java.io.File(root, "MainReaderHeroTransitions.kt").readText()
        val statsRendererSrc = java.io.File(root, "ui/screens/StatsPosterWallRenderer.kt").readText()
        val statsCanvasSrc = java.io.File(root, "ui/screens/StatsPosterWallCanvas.kt").readText()
        val readingNowSrc = java.io.File(root, "ui/screens/ReadingNowScreen.kt").readText()

        assertTrue(
            "MainActivity must feed microsecond-0 touch events into AppInteractionQuietGate and IdleGpuPromoteGate must abort during touch",
            mainActSrc.contains("override fun dispatchTouchEvent(") &&
                mainActSrc.contains("AppInteractionQuietGate.notifyTouchEvent(ev)") &&
                coordSrc.contains("internal object AppInteractionQuietGate") &&
                coordSrc.contains("if (AppInteractionQuietGate.isInteractionBusy() || !stillIdle()) return null"),
        )
        assertTrue(
            "StatsMangaHalftoneCache must prefer disk software decode over HWUI copyHWBitmapInto and gate off-screen cold-start bakes",
            statsRendererSrc.contains("decodeBoundedSoftwareFromPath(coverPath)") &&
                statsRendererSrc.contains("allowStartBake: Boolean = true") &&
                statsCanvasSrc.contains("isVisibleState: androidx.compose.runtime.State<Boolean>? = null") &&
                statsCanvasSrc.contains("StatsMangaHalftoneCache.prewarmWithPaths(") &&
                statsCanvasSrc.contains("allowHalftoneBake = allowBakeNow"),
        )
        assertTrue(
            "Cold-start prebakes, idleHeroPyramid, and ReadingNow back-face mount must coordinate via coldSplashPrebakeDoneState and AppInteractionQuietGate",
            tabsHostSrc.contains("coldSplashPrebakeDoneState: MutableState<Boolean>") &&
                tabsHostSrc.contains("!AppInteractionQuietGate.isInteractionBusy()") &&
                heroTransSrc.contains("coldSplashPrebakeDoneState: State<Boolean>? = null") &&
                readingNowSrc.contains("canMountBackFaceQuietly()") &&
                readingNowSrc.contains("WaterfallCoverAgslShaderPool.prewarmForStyle("),
        )
    }

    @Test
    fun wave46_coldStartExploreFlipAndRootDetailSlotIsolationHold() {
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val flipHostSrc = java.io.File(root, "ui/screens/HomeSearchFlipHost.kt").readText()
        val subpagesSrc = java.io.File(root, "MainSubpagesLayer.kt").readText()
        val mainShellSrc = java.io.File(root, "MainAppShell.kt").readText()
        val prewarmSrc = java.io.File(root, "MainHeroBackdropAndReveal.kt").readText()
        val readingHelpersSrc = java.io.File(root, "ui/screens/ReadingNowScreenOverlaysAndHelpers.kt").readText()
        val searchFaceSrc = java.io.File(root, "ui/screens/ReadingNowOnlineComicSearchFace.kt").readText()

        assertTrue(
            "Online Detail launches from Home/Shelf/Recent/Stats/Updates must execute directly at MainOnlineComicDetailSlot without mounting Explore back face",
            flipHostSrc.contains("internal val activeRootDetailLaunchState") &&
                flipHostSrc.contains("internal fun launchRootOnlineDetail(") &&
                flipHostSrc.contains("internal fun dismissActiveRootDetail()") &&
                subpagesSrc.contains("val rootLaunch = homeSearchFlipHost.activeRootDetailLaunchState.value") &&
                subpagesSrc.contains("homeSearchFlipHost.launchRootOnlineDetail(") &&
                !readingHelpersSrc.contains("hasPendingComicDetailRequest") &&
                mainShellSrc.contains("host.launchRootOnlineDetail("),
        )
        assertTrue(
            "MainAppShell tap prewarm & Home idle prewarm must use single-source computeDetailBackdropAndWaveMetrics for 100% DetailWaterfallGpuBakeCache key parity",
            mainShellSrc.contains("computeDetailBackdropAndWaveMetrics(") &&
                prewarmSrc.contains("computeDetailBackdropAndWaveMetrics(") &&
                prewarmSrc.contains("prewarmDetailWaterfallBackdrop("),
        )
        assertTrue(
            "Explore cold first flip must yield 1 mount frame, keep isFaceVisible false until settled, show shimmer during glide, and lazy-mount closed popovers",
            readingHelpersSrc.contains("val backFaceMountedBeforeToggle = remember(isSearchFace)") &&
                searchFaceSrc.contains("flipHost.flipProgressState.floatValue >= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH") &&
                searchFaceSrc.contains("val awaitingInitialExploreLoad =") &&
                searchFaceSrc.contains("var hasEverOpenedBrowsePopover by remember"),
        )
    }

    @Test
    fun wave46_detailTopRightOriginalWebUrlOrbAndSafariViewerHold() {
        // 1. Legado light novel: strips Legado URL options and resolves relative paths against source base URL
        assertEquals(
            "https://example.org/forum/12345.html",
            com.squartor.reader.ui.screens.resolveOnlineDetailOriginalWebUrl(
                isLightNovel = true,
                sourceKey = "https://example.org",
                bookId = "/forum/12345.html",
                loadedDetailsUrl = null,
                novelBookUrl = "/forum/12345.html,{\"webView\":true}",
                resolvedNovelBaseUrl = "https://example.org",
                sourceBookWebUrl = null,
            ),
        )
        // 2. Legado mirror domain rewrite hook takes precedence when source switched domains
        assertEquals(
            "https://mirror.example.org/book/99",
            com.squartor.reader.ui.screens.resolveOnlineDetailOriginalWebUrl(
                isLightNovel = true,
                sourceKey = "https://old.example.org",
                bookId = "https://old.example.org/book/99",
                loadedDetailsUrl = null,
                novelBookUrl = "https://old.example.org/book/99",
                resolvedNovelBaseUrl = "https://mirror.example.org",
                sourceBookWebUrl = null,
                rewriteNovelUrl = { it.replace("old.example.org", "mirror.example.org") },
            ),
        )
        // 3. Online comic: prefers details.url, falls back to saved remoteComicMeta.comicUrl or full-URL id,
        //    and returns null for opaque numeric IDs (zero hardcoded third-party domains!)
        assertEquals(
            "https://comics.example.test/title/42",
            com.squartor.reader.ui.screens.resolveOnlineDetailOriginalWebUrl(
                isLightNovel = false,
                sourceKey = "demo_source",
                bookId = "42",
                loadedDetailsUrl = "https://comics.example.test/title/42",
                novelBookUrl = null,
                resolvedNovelBaseUrl = null,
                sourceBookWebUrl = null,
            ),
        )
        assertEquals(
            "https://comics.example.test/cached/42",
            com.squartor.reader.ui.screens.resolveOnlineDetailOriginalWebUrl(
                isLightNovel = false,
                sourceKey = "demo_source",
                bookId = "42",
                loadedDetailsUrl = null,
                novelBookUrl = null,
                resolvedNovelBaseUrl = null,
                sourceBookWebUrl = "https://comics.example.test/cached/42",
            ),
        )
        org.junit.Assert.assertNull(
            com.squartor.reader.ui.screens.resolveOnlineDetailOriginalWebUrl(
                isLightNovel = false,
                sourceKey = "demo_source",
                bookId = "123456",
                loadedDetailsUrl = null,
                novelBookUrl = null,
                resolvedNovelBaseUrl = null,
                sourceBookWebUrl = null,
            ),
        )
        // 4. Rejects non-HTTP(S) schemes (javascript:, data:)
        org.junit.Assert.assertNull(
            com.squartor.reader.ui.screens.resolveOnlineDetailOriginalWebUrl(
                isLightNovel = false,
                sourceKey = "demo_source",
                bookId = "javascript:alert(1)",
                loadedDetailsUrl = "javascript:alert(1)",
                novelBookUrl = null,
                resolvedNovelBaseUrl = null,
                sourceBookWebUrl = null,
            ),
        )

        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val chromeSrc = java.io.File(root, "ui/screens/OnlineDetailFloatingChrome.kt").readText()
        val detailSrc = java.io.File(root, "ui/screens/OnlineComicDetailPage.kt").readText()
        val safariSrc = java.io.File(root, "ui/screens/SafariImmersiveWebLoginOverlay.kt").readText()
        assertTrue(
            "Detail top-right orb must live inside fixed 44dp slot as multi-action MoreHoriz popover menu with copy & original webpage actions",
            chromeSrc.contains("contentDescription = \"更多操作\"") &&
                chromeSrc.contains("imageVector = SquartorIcons.MoreHoriz") &&
                chromeSrc.contains("VitroGlassPopoverMenu(") &&
                chromeSrc.contains("label = \"复制标题\"") &&
                chromeSrc.contains("label = \"复制作者\"") &&
                chromeSrc.contains("label = \"复制 ID\"") &&
                chromeSrc.contains("label = \"打开原网页\"") &&
                chromeSrc.contains("SquartorIcons.OpenInNew") &&
                detailSrc.contains("if (mountOriginalWebOverlay)") &&
                detailSrc.contains("SafariImmersiveBookWebOverlay(") &&
                detailSrc.contains("if (showOriginalWebOverlay)") &&
                safariSrc.contains("internal fun SafariImmersiveBookWebOverlay(") &&
                safariSrc.contains("LiquidGlassFullScreenOverlay(") &&
                safariSrc.contains("setLayerType(View.LAYER_TYPE_HARDWARE, null)"),
        )
    }

    @Test
    fun wave46_typographicWatermarkFlightOnlineSourceLabelAndStatsCameraSyncHold() {
        // 1. Typographic cover watermark skips leading symbols/brackets/punctuation (Image 1)
        assertEquals(
            "完",
            com.squartor.reader.ui.screens.resolveTypographicWatermarkGlyph("【完结】当选之后家人们后悔了"),
        )
        assertEquals(
            "魔",
            com.squartor.reader.ui.screens.resolveTypographicWatermarkGlyph("《魔女之旅》"),
        )
        assertEquals(
            "1",
            com.squartor.reader.ui.screens.resolveTypographicWatermarkGlyph("「...」123Test"),
        )
        assertEquals(
            "H",
            com.squartor.reader.ui.screens.resolveTypographicWatermarkGlyph("  -=(*★☆)  Hello"),
        )
        assertEquals(
            "",
            com.squartor.reader.ui.screens.resolveTypographicWatermarkGlyph("【】《》—…·  "),
        )
        assertEquals(
            "轻",
            com.squartor.reader.ui.screens.resolveTypographicWatermarkGlyph("轻浮的青梅竹马，只有我不行"),
        )

        // 2. Online book formatLabel prefers book source name and falls back when blank (Image 2)
        val onlineComic = BookEntry(
            id = "webcomic_demo_1",
            title = "测试漫画",
            author = "作者甲",
            format = BookFormat.webComic,
            bookDir = "",
            sourcePath = "sq-webcomic-book://1",
            importedAtMillis = 1L,
            chapters = listOf(ReaderChapter(title = "第1话", href = "1", filePath = "sq-webcomic://1")),
            remoteComicMeta = com.squartor.reader.comic.RemoteComicMeta(
                sourceKey = "demo_comic",
                sourceName = "DemoComicSrc",
                comicId = "1",
            ),
        )
        assertEquals("DemoComicSrc", onlineComic.formatLabel)
        assertEquals(
            "在线漫画",
            onlineComic.copy(remoteComicMeta = onlineComic.remoteComicMeta?.copy(sourceName = "  ")).formatLabel,
        )

        val onlineNovel = BookEntry(
            id = "webnovel_demo_1",
            title = "测试轻小说",
            author = "作者乙",
            format = BookFormat.webNovel,
            bookDir = "",
            sourcePath = "sq-webnovel-book://1",
            importedAtMillis = 1L,
            chapters = listOf(ReaderChapter(title = "第1章", href = "1", filePath = "sq-webnovel://1")),
            remoteNovelMeta = com.squartor.reader.novel.RemoteNovelMeta(
                sourceUrl = "https://demo.novel.test",
                sourceName = "DemoNovelSrc",
                bookUrl = "https://demo.novel.test/1",
                tocUrl = "https://demo.novel.test/1/toc",
            ),
        )
        assertEquals("DemoNovelSrc", onlineNovel.formatLabel)
        assertEquals(
            "在线轻小说",
            onlineNovel.copy(remoteNovelMeta = onlineNovel.remoteNovelMeta?.copy(sourceName = "")).formatLabel,
        )

        // 3. Typographic cover Hero flight keeps 1.0x at resting aspect & prevents horizontal crop on tall morph cards (Video 1)
        val fitW = 1080f
        val fitH = 1080f / (261f / 390f)
        assertEquals(
            1.0f,
            com.squartor.reader.ui.screens.computeTypographicFlightInnerContentScale(
                cardW = 261f,
                cardH = 390f,
                fitW = fitW,
                fitH = fitH,
            ),
            0.002f,
        )
        val midFlightScale = com.squartor.reader.ui.screens.computeTypographicFlightInnerContentScale(
            cardW = 540f,
            cardH = 1200f,
            fitW = fitW,
            fitH = fitH,
        )
        val expectedMinOverMax = (540f / fitW) / (1200f / fitH)
        assertEquals(expectedMinOverMax, midFlightScale, 0.002f)
        assertTrue("Inner scale must keep typographic text strictly inside cardW", midFlightScale < 0.8f)

        // 4. Stats Poster Wall synchronously re-latches Frame-0 camera on off-screen stats update within same view (Video 2)
        val emptyLayout = com.squartor.reader.ui.screens.UncroppedPosterCanvasLayout.layout(
            items = emptyList(),
            granularity = com.squartor.reader.ui.screens.StatsGranularity.Week,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
        )
        val physics = com.squartor.reader.ui.screens.StatsPosterWallPhysicsState(
            initialLayout = emptyLayout,
            initialUnitMap = emptyMap(),
            initialThumbs = emptyMap(),
            initialLabels = emptyMap(),
            initialContextKey = "0:0:S:T:3|a=100",
            initialStructuralViewKey = "0:0:S:T:0",
        )
        physics.syncFrame0CameraIfNeeded(
            screenW = 1080f,
            screenH = 2400f,
            layoutContextKey = "0:0:S:T:3|a=100",
            restingCamera = com.squartor.reader.ui.screens.RestingWallCamera(panX = 10f, panY = 20f, zoom = 0.85f),
            structuralViewKey = "0:0:S:T:0",
        )
        assertTrue(physics.cameraInitialized)
        assertEquals(10f, physics.panX, 0.001f)
        assertEquals(0.85f, physics.userZoom, 0.001f)

        // Returning to Tab 2 after reading a book updates layoutContextKey within same structuralViewKey -> synchronous snap!
        physics.syncFrame0CameraIfNeeded(
            screenW = 1080f,
            screenH = 2400f,
            layoutContextKey = "0:0:S:T:4|a=100|b=50",
            restingCamera = com.squartor.reader.ui.screens.RestingWallCamera(panX = -42f, panY = 55f, zoom = 0.72f),
            structuralViewKey = "0:0:S:T:0",
        )
        assertEquals(-42f, physics.panX, 0.001f)
        assertEquals(55f, physics.panY, 0.001f)
        assertEquals(0.72f, physics.userZoom, 0.001f)
        assertEquals("0:0:S:T:4|a=100|b=50", physics.lastContextKey)

        // Manual pan with unchanged context must be preserved
        physics.hasUserMovedCamera = true
        physics.panX = 123f
        physics.syncFrame0CameraIfNeeded(
            screenW = 1080f,
            screenH = 2400f,
            layoutContextKey = "0:0:S:T:4|a=100|b=50",
            restingCamera = com.squartor.reader.ui.screens.RestingWallCamera(panX = -42f, panY = 55f, zoom = 0.72f),
            structuralViewKey = "0:0:S:T:0",
        )
        assertEquals(123f, physics.panX, 0.001f)

        // Structural view switch (e.g. Week -> Month) must NOT snap synchronously (preserves smooth spring/morph)
        physics.syncFrame0CameraIfNeeded(
            screenW = 1080f,
            screenH = 2400f,
            layoutContextKey = "1:0:S:T:10|a=200",
            restingCamera = com.squartor.reader.ui.screens.RestingWallCamera(panX = 0f, panY = 0f, zoom = 0.55f),
            structuralViewKey = "1:0:S:T:0",
        )
        assertEquals(123f, physics.panX, 0.001f)

        // 5. Structural source guards across ShelfComponents, StatsTypographicCoverCache, FlightOverlays & MainTabsHost
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val shelfCompSrc = java.io.File(root, "ui/screens/ShelfComponents.kt").readText()
        val statsCacheSrc = java.io.File(root, "ui/screens/StatsTypographicCoverCache.kt").readText()
        val shelfRowsSrc = java.io.File(root, "ui/screens/ShelfComponentsRows.kt").readText()
        val flightSrc = java.io.File(root, "ui/screens/OnlineComicDetailFlightOverlays.kt").readText()
        val tabsHostSrc = java.io.File(root, "MainTabsHost.kt").readText()
        assertTrue(
            "Both ShelfComponents and StatsTypographicCoverCache must use resolveTypographicWatermarkGlyph",
            shelfCompSrc.contains("resolveTypographicWatermarkGlyph(displayTitle)") &&
                statsCacheSrc.contains("resolveTypographicWatermarkGlyph(title)"),
        )
        assertTrue(
            "ShelfComponentsRows must not prepend 本地 to online source names",
            shelfRowsSrc.contains("isOnlineLeadBook"),
        )
        assertTrue(
            "OnlineComicDetailFlightOverlays must match online resting bookId and innerContentScaleProvider",
            flightSrc.contains("val isLibraryBookCoverSlot = !isDetailCoverSlot && launch.sourceBookId != null") &&
                flightSrc.contains("val typoBookId = if (isDetailCoverSlot || isLibraryBookCoverSlot) heroBookId else \"\"") &&
                flightSrc.contains("innerContentScaleProvider = typoInnerScaleProvider"),
        )
        assertTrue(
            "MainTabsHost liveTabEpochProvider must hash live Tab 2 state inputs directly",
            tabsHostSrc.contains("latestStatsBooksVisualSig") &&
                tabsHostSrc.contains("System.identityHashCode(latestDailyTotals)") &&
                tabsHostSrc.contains("System.identityHashCode(latestStats)"),
        )
    }

    @Test
    fun wave46_emptyLibraryPureCanvasAndWaterfallWaveBottomSeamHold() {
        // 1. Empty first-launch Home library (0 waterfall covers) must use dark status icons in Light mode
        //    and light status icons in Dark mode so icons are always legible over pure #FFFFFF / #000000!
        val lightEmpty = com.squartor.reader.resolveEffectiveStatusBarPolarity(
            settledTab = 0,
            selectedTab = 0,
            isTransitioning = false,
            fromTab = -1,
            toTab = -1,
            transitionProgress = 1f,
            isLight = true,
            wallFace = com.squartor.reader.ui.screens.StatsWallFace.PosterWall,
            wallFlipProgress = 0f,
            statsStatusBarOverride = null,
            statsDockOverride = null,
            isMainOverlayClear = true,
            tab0HasWaterfallCovers = false,
            lightWaterfallUsesColorWash = true,
        )
        assertEquals(true to true, lightEmpty)

        val darkEmpty = com.squartor.reader.resolveEffectiveStatusBarPolarity(
            settledTab = 0,
            selectedTab = 0,
            isTransitioning = false,
            fromTab = -1,
            toTab = -1,
            transitionProgress = 1f,
            isLight = false,
            wallFace = com.squartor.reader.ui.screens.StatsWallFace.PosterWall,
            wallFlipProgress = 0f,
            statsStatusBarOverride = null,
            statsDockOverride = null,
            isMainOverlayClear = true,
            tab0HasWaterfallCovers = false,
            lightWaterfallUsesColorWash = true,
        )
        assertEquals(false to false, darkEmpty)

        // 2. Populated Light Color-Wash Home keeps white status icons (topLight = false)
        val lightWithCovers = com.squartor.reader.resolveEffectiveStatusBarPolarity(
            settledTab = 0,
            selectedTab = 0,
            isTransitioning = false,
            fromTab = -1,
            toTab = -1,
            transitionProgress = 1f,
            isLight = true,
            wallFace = com.squartor.reader.ui.screens.StatsWallFace.PosterWall,
            wallFlipProgress = 0f,
            statsStatusBarOverride = null,
            statsDockOverride = null,
            isMainOverlayClear = true,
            tab0HasWaterfallCovers = true,
            lightWaterfallUsesColorWash = true,
        )
        assertEquals(false to true, lightWithCovers)

        // 3. Structural guards: empty waterfall paints pure solid canvas and waveBottom overlaps 2px past yEnd <= 0.664h
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val backdropSrc = java.io.File(root, "ui/screens/ReadingNowBackdrop.kt").readText()
        val chromeSrc = java.io.File(root, "MainChromeAndDockHost.kt").readText()
        val topLeftSrc = java.io.File(root, "MainTopLeftCapsule.kt").readText()
        val topRightSrc = java.io.File(root, "MainTopRightCapsule.kt").readText()
        val heroCompSrc = java.io.File(root, "ui/screens/ReadingNowHeroCardComponents.kt").readText()
        val heroCardsSrc = java.io.File(root, "ui/screens/ReadingNowHeroCards.kt").readText()
        val overlayHelpersSrc = java.io.File(root, "ui/screens/ReadingNowScreenOverlaysAndHelpers.kt").readText()
        assertTrue(
            "ReadingNowTopWaterfallAmbient must paint pure solid canvas when bookIds is empty and overlap waveBottom by 2px",
            backdropSrc.contains("if (bookIds.isEmpty())") &&
                backdropSrc.contains("val solidFloorTop = (waveBottom - 2f)") &&
                backdropSrc.contains(".coerceAtLeast(size.height * 0.665f)"),
        )
        assertTrue(
            "Empty library must suppress light color-wash tint/ink across Home chrome and cards",
            chromeSrc.contains("sharedTopChromeHost.tab0HasWaterfallCovers = hasWaterfallCovers") &&
                topLeftSrc.contains("host.tab0HasWaterfallCovers") &&
                topRightSrc.contains("host.tab0HasWaterfallCovers") &&
                heroCompSrc.contains("tab0HasWaterfallCovers") &&
                heroCardsSrc.contains("tab0HasWaterfallCovers") &&
                overlayHelpersSrc.contains("tab0HasWaterfallCovers"),
        )
    }

    @Test
    fun wave20261225_updatesBadgeAcknowledgeOnEnterAndUnifiedShelfDragReorderHold() {
        // 1. Updates button accent state must reset once user enters Updates page even if unread
        //    pending chapters remain, and light up again only when a genuinely newer chapter lands.
        val bookA = com.squartor.reader.model.BookEntry(
            id = "comic-a",
            title = "Comic A",
            author = "Author A",
            format = com.squartor.reader.model.BookFormat.webComic,
            bookDir = "/tmp/comic-a",
            sourcePath = "webcomic://a",
            importedAtMillis = 1000L,
            chapters = List(50) { com.squartor.reader.model.ReaderChapter("Ch ${it + 1}", "ch$it", "ch$it") },
        )
        val bookB = com.squartor.reader.model.BookEntry(
            id = "novel-b",
            title = "Novel B",
            author = "Author B",
            format = com.squartor.reader.model.BookFormat.webNovel,
            bookDir = "/tmp/novel-b",
            sourcePath = "webnovel://b",
            importedAtMillis = 1000L,
            chapters = List(20) { com.squartor.reader.model.ReaderChapter("Ch ${it + 1}", "ch$it", "ch$it") },
        )
        val shelvedBook = bookA.copy(id = "comic-shelved", isShelved = true)

        val freshRecA = com.squartor.reader.ui.screens.OnlineComicUpdateRecord(
            bookId = bookA.id,
            newChapters = 2,
            remoteChapterCount = 52,
            latestChapterTitle = "Ch 52",
            checkedAtMillis = 1000L,
            syncedChapterCount = 50,
            seenRemoteChapterCount = 0,
        )
        val freshRecB = com.squartor.reader.ui.screens.OnlineComicUpdateRecord(
            bookId = bookB.id,
            newChapters = 1,
            remoteChapterCount = 21,
            latestChapterTitle = "Ch 21",
            checkedAtMillis = 1000L,
            syncedChapterCount = 20,
            seenRemoteChapterCount = 0,
        )
        val shelvedRec = freshRecA.copy(bookId = shelvedBook.id)
        assertTrue(freshRecA.hasUnseenUpdate())
        assertEquals(
            2,
            com.squartor.reader.ui.screens.OnlineComicUpdateStore.countUnseenPendingUpdates(
                records = mapOf(bookA.id to freshRecA, bookB.id to freshRecB, shelvedBook.id to shelvedRec),
                shelfBooks = listOf(bookA, bookB, shelvedBook),
            ),
        )

        // Entering Updates page records seenRemoteChapterCount = watermark while keeping newChapters intact
        val seenRecA = freshRecA.copy(seenRemoteChapterCount = freshRecA.updateWatermarkCount())
        val seenRecB = freshRecB.copy(seenRemoteChapterCount = freshRecB.updateWatermarkCount())
        assertEquals(2, seenRecA.newChapters)
        assertEquals(false, seenRecA.hasUnseenUpdate())
        assertEquals(
            0,
            com.squartor.reader.ui.screens.OnlineComicUpdateStore.countUnseenPendingUpdates(
                records = mapOf(bookA.id to seenRecA, bookB.id to seenRecB),
                shelfBooks = listOf(bookA, bookB),
            ),
        )

        // A genuinely newer chapter on Book A re-activates the unseen badge count (Book B remains seen)
        val newerRecA = seenRecA.copy(newChapters = 3, remoteChapterCount = 53)
        assertTrue(newerRecA.hasUnseenUpdate())
        assertEquals(
            1,
            com.squartor.reader.ui.screens.OnlineComicUpdateStore.countUnseenPendingUpdates(
                records = mapOf(bookA.id to newerRecA, bookB.id to seenRecB),
                shelfBooks = listOf(bookA, bookB),
            ),
        )

        // 2. Shelf manual drag-reorder hit-testing enforces 6% inset hysteresis & incomplete-row fallback
        val gridSlots = mapOf(
            "k0" to androidx.compose.ui.geometry.Rect(0f, 0f, 100f, 150f),
            "k1" to androidx.compose.ui.geometry.Rect(110f, 0f, 210f, 150f),
            "k2" to androidx.compose.ui.geometry.Rect(220f, 0f, 320f, 150f),
            "k3" to androidx.compose.ui.geometry.Rect(0f, 160f, 100f, 310f),
        )
        // Inside k1's 6% hysteresis margin (110 + 0.5 = 110.5 < 116 and closer-than-0.64x guard) must not flip prematurely
        assertEquals(
            null,
            com.squartor.reader.ui.screens.resolveShelfDragSwapTargetKey(
                activeKey = "k0",
                fromIdx = 0,
                orderedKeys = listOf("k0", "k1", "k2", "k3"),
                slotRects = gridSlots,
                cardCenterInContainer = androidx.compose.ui.geometry.Offset(110.5f, 75f),
                isGridMode = true,
            ),
        )
        // Deep inside k1 swaps cleanly
        assertEquals(
            "k1",
            com.squartor.reader.ui.screens.resolveShelfDragSwapTargetKey(
                activeKey = "k0",
                fromIdx = 0,
                orderedKeys = listOf("k0", "k1", "k2", "k3"),
                slotRects = gridSlots,
                cardCenterInContainer = androidx.compose.ui.geometry.Offset(155f, 75f),
                isGridMode = true,
            ),
        )
        // Dragging into empty bottom-right space of incomplete row falls back cleanly to tail slot k3
        assertEquals(
            "k3",
            com.squartor.reader.ui.screens.resolveShelfDragSwapTargetKey(
                activeKey = "k0",
                fromIdx = 0,
                orderedKeys = listOf("k0", "k1", "k2", "k3"),
                slotRects = gridSlots,
                cardCenterInContainer = androidx.compose.ui.geometry.Offset(140f, 305f),
                isGridMode = true,
            ),
        )

        // 3. Structural wiring contracts
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val modalsSrc = java.io.File(root, "MainModalsAndHelpers.kt").readText()
        val topRightSrc = java.io.File(root, "MainTopRightCapsule.kt").readText()
        val updatesCompSrc = java.io.File(root, "ui/screens/OnlineComicUpdatesComponents.kt").readText()
        val shelfPagerSrc = java.io.File(root, "ui/screens/ShelfBookGridPager.kt").readText()
        val shelfDragSrc = java.io.File(root, "ui/screens/ShelfManualDragReorder.kt").readText()
        val shelfScreenSrc = java.io.File(root, "ui/screens/ShelfScreen.kt").readText()
        val shelfMenusSrc = java.io.File(root, "ui/screens/ShelfHeaderMenusAndSwitcher.kt").readText()
        val topLeftSrc = java.io.File(root, "MainTopLeftCapsule.kt").readText()
        assertTrue(
            "Updates button must use unseen count and acknowledge seen updates upon opening Updates page",
            modalsSrc.contains("OnlineComicUpdateStore.markUpdatesSeen(") &&
                modalsSrc.contains("OnlineComicUpdateStore.countUnseenPendingUpdates(") &&
                topRightSrc.contains("homeSearchFlipHost?.comicUpdatesCountState?.intValue = 0") &&
                updatesCompSrc.contains("OnlineComicUpdateStore.markUpdatesSeen(") &&
                updatesCompSrc.contains("OnlineComicUpdateStore.countUnseenPendingUpdates("),
        )
        assertTrue(
            "Shelf manual reorder must use explicit Option A reorder mode + Series-grade floating overlay, drop spring settle, and active animateItem placementSpec",
            shelfPagerSrc.contains("rememberShelfManualDragReorderState(") &&
                shelfPagerSrc.contains("ShelfManualDragReorderEffects(") &&
                shelfPagerSrc.contains("ShelfFloatingDraggedGridTile(") &&
                shelfPagerSrc.contains("ShelfFloatingDraggedListRow(") &&
                shelfPagerSrc.contains("skipStagedDissolve = isManualReorderEnabled") &&
                !shelfPagerSrc.contains("allowStagedReorderAnimation && !isManualReorderEnabled") &&
                shelfDragSrc.contains("dampingRatio = 0.84f") &&
                shelfDragSrc.contains("withFrameNanos") &&
                shelfDragSrc.contains("SHELF_MANUAL_DRAG_BODY_HOLD_MS = 130L") &&
                shelfDragSrc.contains("val gridHandleZonePx = 46.dp.toPx()") &&
                shelfScreenSrc.contains("var isManualReorderMode by remember") &&
                shelfScreenSrc.contains("isManualReorderEnabled = isManualReorderMode &&") &&
                shelfMenusSrc.contains("label = \"调整顺序\"") &&
                topLeftSrc.contains("host.tab1IsReorderMode"),
        )
    }

    @Test
    fun wave20261225b_waterfallShortTabOverscrollSyncAndWebDavRecentTombstonesHold() {
        val tReadOld = 1_750_000_000_000L
        val tDeleted = tReadOld + 60_000L
        val tReRead = tDeleted + 60_000L

        val transientComic = com.squartor.reader.model.BookEntry(
            id = "webcomic_demo_108",
            title = "Demo Transient Comic",
            author = "Author A",
            format = com.squartor.reader.model.BookFormat.webComic,
            bookDir = "/tmp/webcomic_demo_108",
            sourcePath = "webcomic://demo_src/c108",
            importedAtMillis = tReadOld - 5_000L,
            lastReadAtMillis = tReadOld,
            chapters = listOf(com.squartor.reader.model.ReaderChapter(title = "Ch 1", href = "ch1", filePath = "")),
            remoteComicMeta = com.squartor.reader.comic.RemoteComicMeta(
                sourceKey = "demo_src",
                sourceName = "Demo",
                comicId = "c108",
            ),
        )
        val shelfBook = com.squartor.reader.model.BookEntry(
            id = "webcomic_shelf_201",
            title = "Demo Shelf Comic",
            author = "Author B",
            format = com.squartor.reader.model.BookFormat.webComic,
            bookDir = "/tmp/webcomic_shelf_201",
            sourcePath = "webcomic://demo_src/c201",
            importedAtMillis = tReadOld - 10_000L,
            lastReadAtMillis = tReadOld,
            chapters = listOf(com.squartor.reader.model.ReaderChapter(title = "Ch 1", href = "ch1", filePath = "")),
            remoteComicMeta = com.squartor.reader.comic.RemoteComicMeta(
                sourceKey = "demo_src",
                sourceName = "Demo",
                comicId = "c201",
            ),
        )
        val remotePayloadWithTransient = com.squartor.reader.data.BookRepositoryPersistence.buildCloudSyncPayload(
            books = listOf(shelfBook),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = tReadOld,
            recentTransientBooks = listOf(transientComic),
        )

        // Scenario A: Local recent deletion tombstone prevents old WebDAV snapshot from resurrecting transient comic
        val localRecentTombstones = mapOf(
            "comic:demo_src|c108" to tDeleted,
            "id:${transientComic.id}" to tDeleted,
        )
        val downloadAfterDelete = com.squartor.reader.data.BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = remotePayloadWithTransient,
            localBooks = listOf(shelfBook),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localRecentTransientBooks = emptyList(),
            preferRemoteSettings = true,
            localRecentRemovedTombstones = localRecentTombstones,
        )
        assertTrue(
            "Deleted transient recent comic must NOT resurrect on WebDAV download",
            downloadAfterDelete.recentTransientBooks.orEmpty().isEmpty(),
        )
        assertEquals(false, downloadAfterDelete.recentTransientBooksChanged)

        // Scenario B: Remote recentRemovedBooks propagates deletion to another device even when remote transient list is empty
        val remoteDeletePayload = com.squartor.reader.data.BookRepositoryPersistence.buildCloudSyncPayload(
            books = listOf(shelfBook),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = tDeleted,
            recentTransientBooks = emptyList(),
            recentRemovedTombstones = mapOf("comic:demo_src|c108" to tDeleted),
        )
        val secondDeviceMerge = com.squartor.reader.data.BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = remoteDeletePayload,
            localBooks = listOf(shelfBook),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localRecentTransientBooks = listOf(transientComic),
        )
        assertTrue(secondDeviceMerge.recentTransientBooksChanged)
        assertTrue(
            "Remote recent deletion tombstone must remove stale local transient item on another device",
            secondDeviceMerge.recentTransientBooks.orEmpty().isEmpty(),
        )

        // Scenario C: Re-reading after deletion wins over older tombstone and prunes the obsolete tombstone
        val reReadTransient = transientComic.copy(lastReadAtMillis = tReRead)
        val reReadMerge = com.squartor.reader.data.BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = remoteDeletePayload,
            localBooks = listOf(shelfBook),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localRecentTransientBooks = listOf(reReadTransient),
        )
        assertEquals(false, reReadMerge.recentTransientBooksChanged)
        assertEquals(null, reReadMerge.recentRemovedTombstones["comic:demo_src|c108"])

        // Scenario D: Hiding a shelf book from Recent Reading syncs to another device without removing it from Shelf,
        // and reading it later reveals it cleanly.
        val remoteHideShelfPayload = com.squartor.reader.data.BookRepositoryPersistence.buildCloudSyncPayload(
            books = listOf(shelfBook),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = tDeleted,
            recentRemovedTombstones = mapOf("comic:demo_src|c201" to tDeleted),
        )
        val hiddenOnDeviceB = com.squartor.reader.data.BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = remoteHideShelfPayload,
            localBooks = listOf(shelfBook),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
        )
        assertEquals(1, hiddenOnDeviceB.books.size)
        assertTrue(hiddenOnDeviceB.recentHiddenBookIdsChanged)
        assertTrue(shelfBook.id in hiddenOnDeviceB.recentHiddenBookIds.orEmpty())

        val reReadShelfBook = shelfBook.copy(lastReadAtMillis = tReRead)
        val revealedOnDeviceB = com.squartor.reader.data.BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = remoteHideShelfPayload,
            localBooks = listOf(reReadShelfBook),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localRecentHiddenBookIds = setOf(shelfBook.id),
            localRecentRemovedTombstones = mapOf("comic:demo_src|c201" to tDeleted),
        )
        assertTrue(revealedOnDeviceB.recentHiddenBookIdsChanged)
        assertTrue(shelfBook.id !in revealedOnDeviceB.recentHiddenBookIds.orEmpty())

        // Scenario E: "Clear All Recent" watermark syncs via max(local, remote) and suppresses older remote items
        val clearAllPayload = com.squartor.reader.data.BookRepositoryPersistence.buildCloudSyncPayload(
            books = listOf(shelfBook),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = tDeleted,
            recentHiddenBeforeMillis = tDeleted,
        )
        val clearedMerge = com.squartor.reader.data.BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = clearAllPayload,
            localBooks = listOf(shelfBook),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localRecentTransientBooks = listOf(transientComic),
        )
        assertTrue(clearedMerge.recentHiddenBeforeMillisChanged)
        assertEquals(tDeleted, clearedMerge.recentHiddenBeforeMillis)
        assertTrue(clearedMerge.recentTransientBooksChanged)
        assertTrue(clearedMerge.recentTransientBooks.orEmpty().isEmpty())

        // Structural contracts: waterfall short-tab overscroll couples into headerScrollState + scrollBakeTickPx
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val shelfPagerSrc = java.io.File(root, "ui/screens/ShelfBookGridPager.kt").readText()
        val shelfHeaderSrc = java.io.File(root, "ui/screens/ShelfAdaptiveHeader.kt").readText()
        val shelfScreenSrc = java.io.File(root, "ui/screens/ShelfScreen.kt").readText()
        val overscrollSrc = java.io.File(root, "ui/screens/OnlineBrowseMediaAndSkeletons.kt").readText()
        val appVmSrc = java.io.File(root, "ui/state/AppViewModel.kt").readText()
        assertTrue(
            "ShelfGridContinuousScroll & ShelfListContinuousScroll must couple upward tanh overscroll into headerScrollState & scrollBakeTickPx",
            overscrollSrc.contains("internal fun Modifier.applyTanhVerticalOverscroll(") &&
                shelfHeaderSrc.contains("var activeRealScrollPxProvider:") &&
                shelfScreenSrc.contains("headerScrollState.activeRealScrollPxProvider ?: headerScrollState.activeScrollPxProvider") &&
                shelfPagerSrc.contains("(-gridOverscroll.clampedPullPx()).coerceAtLeast(0f)") &&
                shelfPagerSrc.contains("(-listOverscroll.clampedPullPx()).coerceAtLeast(0f)") &&
                shelfPagerSrc.contains("Modifier.applyTanhVerticalOverscroll(gridOverscroll)") &&
                shelfPagerSrc.contains("Modifier.applyTanhVerticalOverscroll(listOverscroll)") &&
                appVmSrc.contains("recordLocalRecentRemovedTombstonesAsync(") &&
                appVmSrc.contains("snapshotLocalRecentRemovedTombstones("),
        )
    }

    @Test
    fun wave49_wideMorphPanelAvoidsOvalBloatDetailMoreMenuAndStatsCacheInvalidationHold() {
        // 1. Wide horizontal input panel (e.g. 新建书架 320dp x 144dp from 158dp x 44dp top-left pill)
        // must never bloat vertically toward destination.width (960px) during open or close!
        val density = 3f
        val sourcePill = androidx.compose.ui.geometry.Rect(48f, 120f, 522f, 252f)
        val wideCard = androidx.compose.ui.geometry.Rect(60f, 300f, 1020f, 732f)
        val morph = com.squartor.reader.ui.glass.GlasmioLiquidMenuMorphMotion()
        morph.initialize(
            source = sourcePill,
            target = wideCard,
            targetRadius = 28f * density,
            density = density,
            through = sourcePill,
            largeSheetMode = false,
        )
        assertTrue(
            "Initial wide-panel droplet height must fit anchor height instead of target.width",
            morph.frame.bounds.height <= sourcePill.height * 1.15f,
        )
        morph.retarget(true)
        var maxOpenHeight = morph.frame.bounds.height
        repeat(120) {
            morph.advanceBy(1f / 120f)
            if (morph.frame.bounds.height > maxOpenHeight) {
                maxOpenHeight = morph.frame.bounds.height
            }
        }
        assertTrue(
            "Opening wide horizontal panel must not bloat into tall oval (maxH=$maxOpenHeight, targetH=${wideCard.height})",
            maxOpenHeight <= wideCard.height * 1.18f,
        )

        morph.retarget(false)
        var maxCloseHeight = morph.frame.bounds.height
        var closeSettled = false
        repeat(180) {
            if (!closeSettled) {
                closeSettled = morph.advanceBy(1f / 120f)
                if (morph.frame.bounds.height > maxCloseHeight) {
                    maxCloseHeight = morph.frame.bounds.height
                }
            }
        }
        assertTrue(
            "Closing wide horizontal panel must not inflate into tall oval (maxH=$maxCloseHeight, targetH=${wideCard.height})",
            maxCloseHeight <= wideCard.height * 1.18f,
        )
        assertTrue("Wide horizontal panel collapse must settle cleanly", closeSettled)

        // 2. Online Detail top-right `···` menu action builder
        val fullSpecs = com.squartor.reader.ui.screens.buildOnlineDetailMoreActionSpecs(
            displayTitle = "魔女之旅",
            displayAuthor = "白石定规",
            bookId = "123456",
            hasOriginalWebUrl = true,
        )
        assertEquals(
            listOf("复制标题", "复制作者", "复制 ID", "打开原网页"),
            fullSpecs.map { it.label },
        )
        assertTrue(fullSpecs.last().sectionBreakBefore)

        val minimalSpecs = com.squartor.reader.ui.screens.buildOnlineDetailMoreActionSpecs(
            displayTitle = "  演示漫画  ",
            displayAuthor = "未知作者",
            bookId = "cid_99",
            hasOriginalWebUrl = false,
        )
        assertEquals(
            listOf("复制标题", "复制 ID"),
            minimalSpecs.map { it.label },
        )
        assertEquals("演示漫画", minimalSpecs[0].copyValue)
        assertEquals("cid_99", minimalSpecs[1].copyValue)

        // 3. StatsAdaptiveChromeHost visualRevisionState bumps on internal period/filter/annotation changes
        val statsHost = com.squartor.reader.ui.screens.StatsAdaptiveChromeHost()
        assertEquals(0, statsHost.visualRevisionState.intValue)
        statsHost.bumpVisualRevision()
        assertEquals(1, statsHost.visualRevisionState.intValue)
        statsHost.toggleWallFace()
        assertEquals(2, statsHost.visualRevisionState.intValue)

        // 4. Structural source guards: Shelf editor stable anchor, Stats visual revision wiring, WebView login seeding
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val shelfHeaderSrc = java.io.File(root, "ui/screens/ShelfHeaderMenusAndSwitcher.kt").readText()
        val statsSrc = java.io.File(root, "ui/screens/StatsScreen.kt").readText()
        val tabsHostSrc = java.io.File(root, "MainTabsHost.kt").readText()
        val webLoginSrc = java.io.File(root, "ui/screens/SafariImmersiveWebLoginOverlay.kt").readText()
        val legadoSyncSrc = java.io.File(root, "novel/LegadoSourceCloudSync.kt").readText()
        val veneraRepoSrc = java.io.File(root, "comic/VeneraSourceRepository.kt").readText()
        assertTrue(
            "Shelf Create/Rename morph panel must open from dropdown menu rect and close to shelfAnchorRect with live portal",
            shelfHeaderSrc.contains("closeAnchorBoundsInRoot = if (editorOpenFromMenu) shelfAnchorRect else null") &&
                shelfHeaderSrc.contains("anchorPortal = sharedTopChromeHost?.leftForegroundPortal") &&
                shelfHeaderSrc.contains("morphEditorFromMenu"),
        )
        assertTrue(
            "StatsScreen & MainTabsHost must invalidate tabLayerCaches[2] on visualRevisionState changes",
            statsSrc.contains("adaptiveChromeHost?.bumpVisualRevision()") &&
                tabsHostSrc.contains("statsAdaptiveChromeHost.visualRevisionState.intValue"),
        )
        assertTrue(
            "Synced cookies and localStorage must seed Android WebView login overlay",
            webLoginSrc.contains("seedCookieHeader: String = \"\"") &&
                webLoginSrc.contains("seedLocalStorage: Map<String, String> = emptyMap()") &&
                webLoginSrc.contains("buildSeedLocalStorageJs(seedLocalStorage)") &&
                legadoSyncSrc.contains("cookieStore.seedToAndroidWebViewCookieManager()") &&
                veneraRepoSrc.contains("cookieStore.seedToAndroidWebViewCookieManager()"),
        )

        // 5. Detail comments/chapters bottom pin filler must be 0 when content fills viewport
        // and only fill the exact shortfall for ultra-short lists (zero blank screen below comments).
        assertEquals(
            0f,
            com.squartor.reader.ui.screens.computeDetailLowerPinFillHeightPx(
                viewportHeightPx = 2400f,
                topVisibleThresholdPx = 280f,
                afterContentPaddingPx = 300f,
                hasRealLowerItems = true,
                allRealLowerItemsVisible = false,
                measuredRealLowerContentPx = 1800f,
            ),
            0.01f,
        )
        assertEquals(
            0f,
            com.squartor.reader.ui.screens.computeDetailLowerPinFillHeightPx(
                viewportHeightPx = 2400f,
                topVisibleThresholdPx = 280f,
                afterContentPaddingPx = 300f,
                hasRealLowerItems = true,
                allRealLowerItemsVisible = true,
                measuredRealLowerContentPx = 1900f,
            ),
            0.01f,
        )
        assertEquals(
            1224f,
            com.squartor.reader.ui.screens.computeDetailLowerPinFillHeightPx(
                viewportHeightPx = 2400f,
                topVisibleThresholdPx = 280f,
                afterContentPaddingPx = 300f,
                hasRealLowerItems = true,
                allRealLowerItemsVisible = true,
                measuredRealLowerContentPx = 600f,
            ),
            0.01f,
        )

        // 6. CloudBookCoverBadge strictly follows DESIGN.md §1.5 Zero Borders (solid L1-Inset orb + PrebakedOuterShadow, zero .border())
        val shelfCompSrc = java.io.File(root, "ui/screens/ShelfComponents.kt").readText()
        assertTrue(
            "CloudBookCoverBadge must use solid L1-Inset background + PrebakedOuterShadow with zero outer border",
            shelfCompSrc.contains("PrebakedOuterShadow.draw(") &&
                shelfCompSrc.contains("SquartorSurfaces.InsetCardLight") &&
                shelfCompSrc.contains("SquartorSurfaces.InsetOrbDark") &&
                !shelfCompSrc.contains(".border("),
        )
    }

    @Test
    fun wave50_manualSortEntryMenuToCardMorphDetailPinCommitAndCloudHeroBadgeHold() {
        val density = 3f
        // 1. Dropdown list (218dp x 300dp) -> Wide Create/Rename card (350dp x 135dp) open morph
        //    + close handoff directly into top-left Shelf pill (170dp x 44dp) without jump or oval bloat.
        val dropdownMenu = androidx.compose.ui.geometry.Rect(48f, 260f, 48f + 218f * density, 260f + 300f * density)
        val wideCard = androidx.compose.ui.geometry.Rect(60f, 340f, 60f + 350f * density, 340f + 135f * density)
        val topLeftPill = androidx.compose.ui.geometry.Rect(48f, 120f, 48f + 170f * density, 120f + 44f * density)
        val panelMorph = com.squartor.reader.ui.glass.GlasmioLiquidMenuMorphMotion()
        panelMorph.initialize(
            source = dropdownMenu,
            target = wideCard,
            targetRadius = 28f * density,
            density = density,
            through = dropdownMenu,
            largeSheetMode = false,
        )
        assertEquals(dropdownMenu.width, panelMorph.frame.bounds.width, 1f)
        assertEquals(dropdownMenu.height, panelMorph.frame.bounds.height, 1f)
        assertEquals(0f, panelMorph.frame.sourceOpacity, 0.01f)
        panelMorph.retarget(true)
        var maxOpenSourceOpacity = 0f
        repeat(120) {
            panelMorph.advanceBy(1f / 120f)
            maxOpenSourceOpacity = maxOf(maxOpenSourceOpacity, panelMorph.frame.sourceOpacity)
        }
        assertEquals("Pill portal must remain hidden while morphing from dropdown list to card", 0f, maxOpenSourceOpacity, 0.01f)
        val settledCenterBeforeClose = panelMorph.frame.bounds.center
        panelMorph.retargetCloseSource(topLeftPill)
        assertEquals(
            "retargetCloseSource must not shift open card center like a page scroll",
            settledCenterBeforeClose.x,
            panelMorph.frame.bounds.center.x,
            2f,
        )
        assertEquals(
            settledCenterBeforeClose.y,
            panelMorph.frame.bounds.center.y,
            2f,
        )
        panelMorph.retarget(false)
        var maxCloseHeight = panelMorph.frame.bounds.height
        var closeSettled = false
        repeat(180) {
            if (!closeSettled) {
                closeSettled = panelMorph.advanceBy(1f / 120f)
                maxCloseHeight = maxOf(maxCloseHeight, panelMorph.frame.bounds.height)
            }
        }
        assertTrue("Menu-opened wide card must settle cleanly back into top-left pill", closeSettled)
        assertTrue(
            "Closing card into top-left pill must not bloat into tall oval (maxH=$maxCloseHeight, cardH=${wideCard.height})",
            maxCloseHeight <= wideCard.height * 1.18f,
        )
        assertEquals(topLeftPill.center.x, panelMorph.frame.sourceLobe!!.center.x, 2f)
        assertEquals(topLeftPill.center.y, panelMorph.frame.sourceLobe!!.center.y, 2f)
        assertTrue(panelMorph.frame.sourceOpacity > 0.99f)

        // 2. Sort popover opened from 3-icon capsule (132dp) closing cleanly into 2-icon reorder capsule (90dp)
        val sortPill3 = androidx.compose.ui.geometry.Rect(636f, 120f, 1032f, 252f)
        val reorderPill2 = androidx.compose.ui.geometry.Rect(762f, 120f, 1032f, 252f)
        val sortMenuTarget = androidx.compose.ui.geometry.Rect(468f, 120f, 1032f, 920f)
        val sortMorph = com.squartor.reader.ui.glass.GlasmioLiquidMenuMorphMotion()
        sortMorph.initialize(
            source = sortPill3,
            target = sortMenuTarget,
            targetRadius = 24f * density,
            density = density,
            through = sortPill3,
            largeSheetMode = false,
        )
        sortMorph.retarget(true)
        repeat(120) { sortMorph.advanceBy(1f / 120f) }
        val openMenuRight = sortMorph.frame.bounds.right
        sortMorph.retargetCloseSource(reorderPill2)
        assertEquals(
            "Sort menu close handoff to [x v] capsule must not translate open menu horizontally",
            openMenuRight,
            sortMorph.frame.bounds.right,
            2f,
        )
        sortMorph.retarget(false)
        var sortCloseSettled = false
        repeat(180) {
            if (!sortCloseSettled) sortCloseSettled = sortMorph.advanceBy(1f / 120f)
        }
        assertTrue("Sort menu must settle cleanly into [x v] reorder capsule", sortCloseSettled)
        assertEquals(reorderPill2.width, sortMorph.frame.sourceLobe!!.width, 2f)
        assertEquals(reorderPill2.right, sortMorph.frame.sourceLobe!!.right, 2f)

        // 3. Structural guards for all 4 Wave-50 fixes
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val shelfScreenSrc = java.io.File(root, "ui/screens/ShelfScreen.kt").readText()
        val selectSortBlock = shelfScreenSrc.substringAfter("onSelectSortMode = { nextMode ->")
            .substringBefore("sortAscending = sortAscending")
        assertFalse(
            "Selecting ShelfSortMode.Manual in sort menu must never auto-enter reorder mode; only 调整顺序 enters reorder mode",
            selectSortBlock.contains("enterManualReorderMode()"),
        )
        val topRightSrc = java.io.File(root, "MainTopRightCapsule.kt").readText()
        assertTrue(
            "MainTopRightCapsule must guard Tab-1 anchor publishing while popover is hidden and animate reorder icon swap",
            topRightSrc.contains("if (curTab == 1 && !host.tab1ActionPillHidden)") &&
                topRightSrc.contains("val isTab1HiddenSwap = curTabNow == 1 && host.tab1ActionPillHidden") &&
                topRightSrc.contains("label = \"tab1RightCapsuleReorderMorph\""),
        )
        val detailCtrlSrc = java.io.File(root, "ui/screens/OnlineDetailLowerTabController.kt").readText()
        assertTrue(
            "Detail pin-fill refinement must gate on pendingPinTargetTabState so outgoing long tab never clears short incoming tab's filler",
            detailCtrlSrc.contains("pendingPinTargetTabState") &&
                detailCtrlSrc.contains("val waitingForTabCommit = pendingPinTargetTabState.intValue != -1"),
        )
        val shelfCompSrc = java.io.File(root, "ui/screens/ShelfComponents.kt").readText()
        val seriesModalSrc = java.io.File(root, "ui/screens/ShelfSeriesModal.kt").readText()
        assertTrue(
            "CloudBookCoverBadge must animate dynamic false->true appearances from 0f and Series Modal one-shot lead cover must draw the badge continuously",
            shelfCompSrc.contains("var wasComposedHidden by remember(bookId)") &&
                shelfCompSrc.contains("internal fun DrawScope.drawCloudBookCoverBadgeCanvas(") &&
                seriesModalSrc.contains("drawCloudBookCoverBadgeCanvas("),
        )
    }

    @Test
    fun wave51_verticalWritingPinnedReflowAnchorPreventsBackwardDriftAndCrossfadeWired() {
        // 1. Staggered horizontal vs vertical page spans: toggling H <-> V 20 times with a pinned
        //    anchor at charOffset 500 must NEVER ratchet backward toward page 0!
        fun makePages(ranges: List<IntRange>): List<ComposedPage> = ranges.mapIndexed { idx, r ->
            ComposedPage(
                chapterIndex = 0,
                chapterTitle = "特典 追忆",
                pageIndex = idx,
                totalPagesInChapter = ranges.size,
                elements = emptyList(),
                plainSnippet = "p$idx",
                startCharOffset = r.first,
                endCharOffset = r.last + 1,
            )
        }
        val horizontalPages = makePages(listOf(0..159, 160..319, 320..499, 500..659, 660..819))
        val verticalPages = makePages(listOf(0..119, 120..259, 260..419, 420..539, 540..679, 680..819))
        val pinnedAnchor = com.squartor.reader.ui.reader.ReaderLivePageAnchor(
            chapterIndex = 0,
            pageIndexInChapter = 3,
            startCharOffset = 500,
            leadImageSrc = null,
            isImageOnlyPage = false,
            startsWithImage = false,
        )
        repeat(20) {
            val vIdx = com.squartor.reader.ui.reader.resolveReflowTargetPageIndex(
                pages = verticalPages,
                liveAnchor = pinnedAnchor,
                chapterIndex = 0,
                fallbackAnchorOffset = pinnedAnchor.startCharOffset,
                fallbackPageIndex = pinnedAnchor.pageIndexInChapter,
            )
            assertEquals("Vertical toggle must always land on page containing char 500", 3, vIdx)
            val hIdx = com.squartor.reader.ui.reader.resolveReflowTargetPageIndex(
                pages = horizontalPages,
                liveAnchor = pinnedAnchor,
                chapterIndex = 0,
                fallbackAnchorOffset = pinnedAnchor.startCharOffset,
                fallbackPageIndex = pinnedAnchor.pageIndexInChapter,
            )
            assertEquals("Horizontal return must always restore exact original page 3 (0 drift)", 3, hIdx)
        }

        // 2. Structural guards: pinned reflow anchor + horizontal/vertical orientation crossfade + live backdrop bake
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val paginationSrc = java.io.File(root, "ui/reader/ReaderPaginationAndPrefetchHost.kt").readText()
        assertTrue(
            "ReaderPaginationAndPrefetchHost must pin reflow anchor across repeated layout switches and only clear on user navigation",
            paginationSrc.contains("val pinnedReflowAnchorRef = remember(book.id)") &&
                paginationSrc.contains("val reflowSnappingRef = remember(book.id)") &&
                paginationSrc.contains("userMoving && !reflowSnappingRef[0]"),
        )
        val viewportSrc = java.io.File(root, "ui/reader/ReaderCanvasAndImagesHelpers.kt").readText()
        assertTrue(
            "ReaderPageViewport must cross-dissolve outgoing ComposedPage across verticalWriting toggles",
            viewportSrc.contains("var orientationCrossfadeSnap by remember(bookId)") &&
                viewportSrc.contains("val orientationCrossfadeAlpha = remember(bookId)") &&
                viewportSrc.contains("LaunchedEffect(bookId, targetVerticalText)"),
        )
        val readerScreenSrc = java.io.File(root, "ui/reader/ReaderScreen.kt").readText()
        assertTrue(
            "ReaderScreen must activate flowCrossfadeActive when style.verticalWriting toggles so frosted glass refracts the dissolve",
            readerScreenSrc.contains("LaunchedEffect(style.readingFlow, style.verticalWriting)"),
        )
        val tocRowSrc = java.io.File(root, "ui/reader/ReaderTocBookmarkAndAnnotationRows.kt").readText()
        val tocPanelSrc = java.io.File(root, "ui/reader/ReaderTocPanel.kt").readText()
        assertTrue(
            "Reader TOC bookmark/annotation delete must animate foreground slide-out clipped by card bounds + height collapse before committing deletion",
            tocRowSrc.contains("fun triggerAnimatedDelete()") &&
                tocRowSrc.contains("val collapseFraction = remember(itemKey)") &&
                tocPanelSrc.contains("label = \"tocSecondaryEmptyTransition\"") &&
                tocPanelSrc.contains("Modifier.animateItem("),
        )
    }

    @Test
    fun wave52_detailOpenPerfAndCloudStorageSubtitleFormattingHold() {
        // 1. Cloud storage subtitle formatting: non-breaking spaces + omit 0-byte sub-categories so units never orphan-wrap
        val reportNoFonts = com.squartor.reader.data.CloudStorageUsageReport(
            supportsListing = true,
            totalBytes = 495_766_732L,
            booksBytes = 489_789_849L,
            booksCount = 8,
            coversBytes = 4_194_304L,
            coversCount = 4,
            fontsBytes = 0L,
            fontsCount = 0,
            orphanKeys = emptyList(),
            orphanBytes = 0L,
        )
        val formattedNoFonts = com.squartor.reader.ui.screens.formatCloudStorageReportSubtitle(reportNoFonts)
        assertTrue("Must contain non-breaking spaces before units", formattedNoFonts.contains("\u00A0MB"))
        assertTrue(
            "Must keep CJK labels and sizes atomic with word-joiner + NBSP",
            formattedNoFonts.contains("共\u00A0") &&
                formattedNoFonts.contains("书\u2060籍\u00A0") &&
                formattedNoFonts.contains("封\u2060面\u00A0"),
        )
        assertTrue("Must omit 0-byte fonts category", !formattedNoFonts.contains("字"))

        val reportWithFonts = reportNoFonts.copy(fontsBytes = 20_132_659L, fontsCount = 2)
        val formattedWithFonts = com.squartor.reader.ui.screens.formatCloudStorageReportSubtitle(reportWithFonts)
        assertTrue(
            "Must break 3-category report into clean 2-line layout with atomic CJK fonts token",
            formattedWithFonts.contains("\n") &&
                formattedWithFonts.contains("字\u2060体\u00A0") &&
                formattedWithFonts.contains("\u00A0MB"),
        )

        val reportUnsupported = reportNoFonts.copy(supportsListing = false)
        assertEquals(
            "当前服务器不支持目录统计",
            com.squartor.reader.ui.screens.formatCloudStorageReportSubtitle(reportUnsupported),
        )

        // 2. Detail open 144Hz zero-degradation perf invariants:
        // - Single-pass blurred HardwareBitmap pre-bake in HardwareBitmapGpuBaker + WaterfallFixedCoverBackdrop
        // - 1/6-res Nyquist-exact L3 background blur pyramid in MainReaderHeroTransitions
        // - Zero-recomposition heroOpenSettledState + ObserverModifierNode semantics + single-pass subpage backdrop
        // - Zero dead CPU OnlineComicBlurredHeaderCache.getOrCreate launches on tap
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val bakerSrc = java.io.File(root, "ui/glass/HardwareBitmapGpuBaker.kt").readText()
        val waterfallSrc = java.io.File(root, "ui/glass/WaterfallCoverBackdropEffect.kt").readText()
        val heroTransSrc = java.io.File(root, "MainReaderHeroTransitions.kt").readText()
        val detailPageSrc = java.io.File(root, "ui/screens/OnlineComicDetailPage.kt").readText()
        val detailBodySrc = java.io.File(root, "ui/screens/OnlineComicDetailBodyAndOverlays.kt").readText()
        val mainShellSrc = java.io.File(root, "MainAppShell.kt").readText()
        assertTrue(
            "HardwareBitmapGpuBaker must pre-bake 0.5x blurred HardwareBitmap independently from coverBitmap and release both ImageReaders",
            bakerSrc.contains("SquartorDetailBlurBake") &&
                bakerSrc.contains("AndroidRenderEffect.createChainEffect(dsBlurEff, dsStyleEffect)") &&
                bakerSrc.contains("val blurredBitmap: ImageBitmap? = null") &&
                waterfallSrc.contains("gpuHit.blurredBitmap?.takeIf { gpuHit.blurredBlurPxInt == blurPxInt }"),
        )
        assertTrue(
            "MainReaderHeroTransitions must run 22dp L3 blur at 1/6 resolution and support idle L2/L3 pre-bake adoption",
            heroTransSrc.contains("val heroUnifiedSharpL3Layer = rememberGraphicsLayer()") &&
                heroTransSrc.contains("else -> 6f") &&
                heroTransSrc.contains("val l3W = (wPx / 6).coerceAtLeast(1)") &&
                heroTransSrc.contains("adoptedIdleL23Only"),
        )
        assertTrue(
            "OnlineComicDetailPage & Body must isolate heroOpenSettledState via ObserverModifierNode and single-pass opaque backing",
            detailPageSrc.contains("val heroOpenSettledState = remember(launch.launchId, launch.skipOpenHeroAnimation)") &&
                detailPageSrc.contains("OnlineComicCoverAccentCache.peekOrSeed(summaryKey, null, coverBmp) == null") &&
                detailPageSrc.contains("contentDrawsOpaqueBacking = true") &&
                detailPageSrc.contains("canStartPredicate = { heroOpenSettledState.value }") &&
                detailBodySrc.contains("ObserverModifierNode") &&
                !mainShellSrc.contains("OnlineComicBlurredHeaderCache.getOrCreate"),
        )
    }

    @Test
    fun wave53_offFlightHardwarePromotionsAwaitQuietWindowAndOnlineBrowseUsesFullPyramid() {
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val coordSrc = java.io.File(root, "MainReaderHeroCoordinator.kt").readText()
        val heroTransSrc = java.io.File(root, "MainReaderHeroTransitions.kt").readText()
        val detailPageSrc = java.io.File(root, "ui/screens/OnlineComicDetailPage.kt").readText()
        val readingNowSrc = java.io.File(root, "ui/screens/ReadingNowScreen.kt").readText()
        val readerSrc = java.io.File(root, "ui/reader/ReaderScreen.kt").readText()
        val waterfallSrc = java.io.File(root, "ui/glass/WaterfallCoverBackdropEffect.kt").readText()
        val tabsHostSrc = java.io.File(root, "MainTabsHost.kt").readText()
        val topBarSrc = java.io.File(root, "MainSharedTopBarComponents.kt").readText()

        assertTrue(
            "AppInteractionQuietGate must provide awaitQuietWhile and all off-flight HardwareBitmap promotions must wait out the 750ms post-tap quiet window",
            coordSrc.contains("suspend fun awaitQuietWhile(") &&
                heroTransSrc.contains("AppInteractionQuietGate.awaitQuietWhile") &&
                detailPageSrc.contains("AppInteractionQuietGate.awaitQuietWhile") &&
                readingNowSrc.contains("AppInteractionQuietGate.awaitQuietWhile") &&
                readerSrc.contains("AppInteractionQuietGate.awaitQuietWhile") &&
                waterfallSrc.contains("AppInteractionQuietGate.awaitQuietWhile") &&
                tabsHostSrc.contains("AppInteractionQuietGate.awaitQuietWhile"),
        )
        assertTrue(
            "Online Browse idleHeroPyramid must bake full sharp+L1+L2+L3 (l23OnlyMode reserved for dynamic waterfall) and DualFaceBackSheetTransitTopBar must remember veilBrush",
            heroTransSrc.contains("val curL23Only = !curIsSearchFace && isDynamicWaterfall && (curTab == 0 || curTab == 1)") &&
                heroTransSrc.contains("val canAdoptIdleL1 = canAdoptIdleL23Only &&") &&
                topBarSrc.contains("val veilBrush = remember(isLight, isStatsBack, palette.background, veilTotalPx)"),
        )
    }

    @Test
    fun wave54_bookmarkTombstonesWiringAndCoverlessHeroFlushDissolve() {
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val heroTransitionsSrc = java.io.File(root, "MainHeroTransitions.kt").readText()
        val heroCoverFlightStateSrc = java.io.File(root, "MainHeroCoverFlightState.kt").readText()
        val audioHandlersSrc = java.io.File(root, "ui/state/AppViewModelAudioHandlers.kt").readText()
        val libraryHandlersSrc = java.io.File(root, "ui/state/AppViewModelLibraryAndImport.kt").readText()

        // 1. Coverless book Reader Hero open must fill the expanding card edge-to-edge, dissolve cleanly
        //    over tAvg 0.12..0.42 after paper reaches full opacity, and disable inner BookCoverFrame clip
        //    so scaled corner radii never expose corner crescents.
        assertTrue(
            "Coverless books must enable flushCardFillCoverOnOpen and smooth 0.12..0.42 paper crossfade in MainHeroTransitions",
            heroTransitionsSrc.contains("flushCardFillCoverOnOpen = readerBook.format == com.squartor.reader.model.BookFormat.webComic ||") &&
                heroTransitionsSrc.contains("(coverThumb == null && resolveLiveCoverBitmap() == null)") &&
                heroTransitionsSrc.contains("} else if (coverThumb == null && resolveLiveCoverBitmap() == null) {") &&
                heroTransitionsSrc.contains("((tAvgNow - 0.12f) / 0.30f).coerceIn(0f, 1f)"),
        )
        assertTrue(
            "HeroCoverFlightDisplayLayer coverless BookCoverFrame must pass clipToShape = false",
            heroCoverFlightStateSrc.contains("showPlaceholderBacking = true,\n                                clipToShape = false,"),
        )

        // 2. Bookmark deletion tombstones & existing.id toggle removal must be wired end-to-end
        assertTrue(
            "onToggleBookmark must delete existing.id and AppViewModel must record tombstones and pass them into cloud sync",
            heroTransitionsSrc.contains("viewModel.removeBookmark(cur.id, existing.id)") &&
                audioHandlersSrc.contains("recordLocalDeletedBookmarkTombstonesAsync") &&
                audioHandlersSrc.contains("clearLocalDeletedBookmarkTombstonesAsync") &&
                libraryHandlersSrc.contains("snapshotLocalDeletedBookmarkTombstones()"),
        )
    }

    @Test
    fun wave55_statsPosterWallLightModeUnifiedMilkyFrostedGlassPlanB() {
        // 1. Plan B milky-frosted light veil math: stays crisp porcelain white, deepens smoothly over dark covers,
        //    and guards low blur while leaving clean white canvas (`lightPhotoFrost = false`) zero-chalky.
        val overDark = com.squartor.reader.ui.screens.Ios26AdaptiveGlassPhysics.computeLightPhotoWallFrostedVeilColor(
            blurLevel = 0.5f,
            luminance = 0.10f,
        )
        val overMid = com.squartor.reader.ui.screens.Ios26AdaptiveGlassPhysics.computeLightPhotoWallFrostedVeilColor(
            blurLevel = 0.5f,
            luminance = 0.42f,
        )
        val overBright = com.squartor.reader.ui.screens.Ios26AdaptiveGlassPhysics.computeLightPhotoWallFrostedVeilColor(
            blurLevel = 0.5f,
            luminance = 0.90f,
        )
        val lowBlur = com.squartor.reader.ui.screens.Ios26AdaptiveGlassPhysics.computeLightPhotoWallFrostedVeilColor(
            blurLevel = 0.0f,
            luminance = 0.42f,
        )
        assertTrue("Milky frosted veil must stay luminous near-white", overDark.red > 0.95f && overDark.green > 0.96f && overDark.blue > 0.98f)
        assertTrue("Frost alpha must deepen over darker covers (${overDark.alpha} > ${overMid.alpha} > ${overBright.alpha})", overDark.alpha > overMid.alpha && overMid.alpha > overBright.alpha)
        assertTrue("Low blur must boost frost guard (${lowBlur.alpha} > ${overMid.alpha})", lowBlur.alpha > overMid.alpha)
        assertTrue("Frost alpha must stay within balanced translucent bounds", overBright.alpha in 0.08f..0.18f && overDark.alpha in 0.22f..0.32f)

        val viaAdaptive = com.squartor.reader.ui.screens.Ios26AdaptiveGlassPhysics.computeAdaptiveVeilColor(
            appIsLight = true,
            blurLevel = 0.5f,
            lightFrac = 1f,
            luminance = 0.25f,
            lightPhotoFrost = true,
        )
        assertTrue("Adaptive veil with lightPhotoFrost=true must emit translucent light frost in Light Mode", viaAdaptive.red > 0.95f && viaAdaptive.alpha in 0.20f..0.32f)

        // 2. Source contracts: Light Mode Stats PosterWall keeps unified Light polarity, zero edge fog,
        //    and feeds lightPhotoFrost into TopLeft, TopRight, MiniDock, and MainDock.
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val statsSrc = java.io.File(root, "ui/screens/StatsScreen.kt").readText()
        val themeHelperSrc = java.io.File(root, "MainThemeAppearanceHelpers.kt").readText()
        val topLeftSrc = java.io.File(root, "MainTopLeftCapsule.kt").readText()
        val topRightSrc = java.io.File(root, "MainTopRightCapsule.kt").readText()
        val miniDockSrc = java.io.File(root, "ui/screens/FloatingBottomMiniDock.kt").readText()
        val dockSrc = java.io.File(root, "ui/glass/LiquidNavigationDock.kt").readText()
        assertTrue(
            "StatsScreen must keep Light Mode capsules unified Light (no forced dark flip) and zero black top scrim",
            statsSrc.contains("val effectiveTopIsLight = palette.isLight") &&
                statsSrc.contains("val effectiveMiniDockIsLight = palette.isLight") &&
                statsSrc.contains("adaptiveChromeHost.dockIsLightOverrideState.value = if (palette.isLight) null else false") &&
                themeHelperSrc.contains("isLight -> 0f // Plan B: zero edge fog over full-bleed Light PosterWall covers"),
        )
        assertTrue(
            "All 4 chrome glass surfaces must pass lightPhotoFrost on Light Mode Stats PosterWall",
            topLeftSrc.contains("lightPhotoFrost = isLight") &&
                topRightSrc.contains("lightPhotoFrost = isLight") &&
                miniDockSrc.contains("lightPhotoFrost = shellIsLight") &&
                dockSrc.contains("lightPhotoFrost = appIsLight"),
        )
        val bookInfoSrc = java.io.File(root, "ui/reader/ReaderBookInfoPanel.kt").readText()
        assertFalse(
            "ReaderBookInfoSheet must NOT render the top-right edit button on local book info cards",
            bookInfoSrc.contains("SquartorIcons.Edit") || bookInfoSrc.contains("contentDescription = \"编辑书籍信息\""),
        )
    }

    @Test
    fun wave56_renderPerfLabCleanupAndFourLivePerfExperiments() {
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val perfLabSrc = java.io.File(root, "ui/glass/RenderPerfLab.kt").readText()
        val labPageSrc = java.io.File(root, "ui/screens/SettingsRenderPerfLabSubPage.kt").readText()
        val heroTransSrc = java.io.File(root, "MainReaderHeroTransitions.kt").readText()
        val shellSrc = java.io.File(root, "MainAppShell.kt").readText()
        val chromeHostSrc = java.io.File(root, "MainChromeAndDockHost.kt").readText()
        val readerSrc = java.io.File(root, "ui/reader/ReaderScreen.kt").readText()

        // 1. Obsolete lab knobs removed cleanly
        assertFalse("Obsolete LabHeroCardRenderMode must be removed", perfLabSrc.contains("LabHeroCardRenderMode"))
        assertFalse("Obsolete tapLiftsDockDroplet must be removed", perfLabSrc.contains("tapLiftsDockDroplet"))
        assertFalse("Stale 185Hz copy must be removed from RenderPerfLabSubPage", labPageSrc.contains("185Hz"))

        // 2. Remaining 3 live experimental switches wired cleanly into runtime hot paths, while
        //    the waterfall-jumping `heroFullIdlePyramidOnDynamicWaterfall` toggle is removed.
        assertFalse(
            "Dynamic-waterfall jumping idle-pyramid toggle must stay removed",
            perfLabSrc.contains("heroFullIdlePyramidOnDynamicWaterfall") ||
                labPageSrc.contains("转场复用完整闲时金字塔") ||
                heroTransSrc.contains("heroFullIdlePyramidOnDynamicWaterfall"),
        )
        assertTrue(
            "All 3 experimental switches must be present in RenderPerfLabSubPage and wired into rendering hot paths",
            labPageSrc.contains("滚动期预模糊降频") &&
                labPageSrc.contains("动态瀑布流 24fps 节流") &&
                labPageSrc.contains("阅读器 HUD 落位后初始化") &&
                shellSrc.contains("com.squartor.reader.ui.glass.RenderPerfLabState.throttlePreBlurDuringScroll") &&
                chromeHostSrc.contains("com.squartor.reader.ui.glass.RenderPerfLabState.waterfallLowFps24") &&
                readerSrc.contains("com.squartor.reader.ui.glass.RenderPerfLabState.deferReaderHudInitUntilSettled") &&
                readerSrc.contains("if (readerHudMountReady)"),
        )
    }

    @Test
    fun wave57_tab0Tab1HardwareBitmapReuseVisualSignatureAndInkPetCadence() {
        // 1. Visual-content signature ignores non-visual Detail hydration (synopsis/tags/future chapters)
        //    while detecting real visual updates (title, cover, progress, currentChapterTitle, bookmarks).
        val baseBook = com.squartor.reader.model.BookEntry(
            id = "web-novel-1",
            title = "我成为了魔教圣女",
            author = "作者A",
            format = com.squartor.reader.model.BookFormat.webNovel,
            bookDir = "/tmp/book1",
            sourcePath = "/tmp/book1/novel.json",
            importedAtMillis = 1000L,
            chapters = listOf(
                com.squartor.reader.model.ReaderChapter("1 第一章", "ch1", "/tmp/book1/ch1.txt"),
                com.squartor.reader.model.ReaderChapter("2 第二章", "ch2", "/tmp/book1/ch2.txt"),
            ),
            coverPath = "/tmp/book1/cover.jpg",
            currentChapterIndex = 0,
            progress = 0.06,
            lastReadAtMillis = 5000L,
            synopsis = "旧简介",
            tags = listOf("奇幻"),
        )
        val nonVisualHydrated = baseBook.copy(
            synopsis = "网络刷新后的完整长简介",
            tags = listOf("奇幻", "百合", "连载中"),
            chapters = baseBook.chapters + com.squartor.reader.model.ReaderChapter("3 新更新章节", "ch3", "/tmp/book1/ch3.txt"),
            metaUpdatedAtMillis = 99999L,
        )
        assertEquals(
            "Non-visual Detail hydration must keep Tab 0/1/2 visual signature unchanged",
            com.squartor.reader.computeBooksVisualSignature(listOf(baseBook)),
            com.squartor.reader.computeBooksVisualSignature(listOf(nonVisualHydrated)),
        )
        org.junit.Assert.assertNotEquals(
            "Cover path change must invalidate Tab visual signature",
            com.squartor.reader.computeBooksVisualSignature(listOf(baseBook)),
            com.squartor.reader.computeBooksVisualSignature(listOf(baseBook.copy(coverPath = "/tmp/book1/cover_v2.jpg"))),
        )
        org.junit.Assert.assertNotEquals(
            "Reading progress change must invalidate Tab visual signature",
            com.squartor.reader.computeBooksVisualSignature(listOf(baseBook)),
            com.squartor.reader.computeBooksVisualSignature(listOf(baseBook.copy(progress = 0.12))),
        )
        org.junit.Assert.assertNotEquals(
            "Current chapter title change must invalidate Tab visual signature",
            com.squartor.reader.computeBooksVisualSignature(listOf(baseBook)),
            com.squartor.reader.computeBooksVisualSignature(
                listOf(
                    baseBook.copy(
                        chapters = listOf(
                            com.squartor.reader.model.ReaderChapter("1 第一章（修订）", "ch1", "/tmp/book1/ch1.txt"),
                            com.squartor.reader.model.ReaderChapter("2 第二章", "ch2", "/tmp/book1/ch2.txt"),
                        ),
                    ),
                ),
            ),
        )

        // 2. Strict 0.00px dynamic waterfall lockstep on Tab 0 (no 4s drift reuse tolerance)
        val tabsHostSrc = java.io.File("src/main/kotlin/com/squartor/reader/MainTabsHost.kt").readText()
        val chromeHostSrc = java.io.File("src/main/kotlin/com/squartor/reader/MainChromeAndDockHost.kt").readText()
        assertFalse(
            "Tab 0 dynamic waterfall must not reuse stale drifted HardwareBitmaps",
            tabsHostSrc.contains("TAB0_DYNAMIC_BITMAP_MAX_DRIFT_SEC") ||
                chromeHostSrc.contains("shouldReuseTab0HardwareBitmapForSlide"),
        )
        assertTrue(
            "Switching waterfallMode must invalidate Tab 0/1 layer caches cleanly",
            tabsHostSrc.contains("LaunchedEffect(waterfallModeForCache)"),
        )

        // 3. InkPet quiet-idle cadence locks 1:1 to Shelf waterfall in Dynamic mode and slows in Static/Off
        assertEquals(
            42_000_000L,
            com.squartor.reader.ui.screens.computeInkPetQuietIdleIntervalNanos(
                waterfallMode = com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic,
                waterfallLowFps24 = true,
                isSleepy = false,
            ),
        )
        assertEquals(
            27_000_000L,
            com.squartor.reader.ui.screens.computeInkPetQuietIdleIntervalNanos(
                waterfallMode = com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic,
                waterfallLowFps24 = false,
                isSleepy = true,
            ),
        )
        assertEquals(
            50_000_000L,
            com.squartor.reader.ui.screens.computeInkPetQuietIdleIntervalNanos(
                waterfallMode = com.squartor.reader.ui.glass.LabWaterfallMode.Static,
                waterfallLowFps24 = false,
                isSleepy = false,
            ),
        )
        assertEquals(
            80_000_000L,
            com.squartor.reader.ui.screens.computeInkPetQuietIdleIntervalNanos(
                waterfallMode = com.squartor.reader.ui.glass.LabWaterfallMode.Off,
                waterfallLowFps24 = false,
                isSleepy = true,
            ),
        )

        // 4. Source contract: MainTabsHost keys off-screen Tab 1/0 HardwareBitmap promoter on readyForInitialPrewarm
        //    and ShelfAdaptiveHeader honors waterfallLowFps24.
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val shelfHeaderSrc = java.io.File(root, "ui/screens/ShelfAdaptiveHeader.kt").readText()
        assertTrue(
            "MainTabsHost off-screen promoter must key on readyForInitialPrewarm to avoid permanent false closure",
            tabsHostSrc.contains("LaunchedEffect(settledDisplayTabState, readyForInitialPrewarm)"),
        )
        assertTrue(
            "ShelfAdaptiveHeader must honor RenderPerfLabState.waterfallLowFps24",
            shelfHeaderSrc.contains("RenderPerfLabState.waterfallLowFps24"),
        )
    }

    @Test
    fun wave58_detailWaveGpuPrebakeScaleLayerShelfPauseAndOnlinePyramidWake() {
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val bakerSrc = java.io.File(root, "ui/glass/HardwareBitmapGpuBaker.kt").readText()
        val waveSrc = java.io.File(root, "ui/glass/WaterfallCoverBackdropEffect.kt").readText()
        val detailBodySrc = java.io.File(root, "ui/screens/OnlineComicDetailBodyAndOverlays.kt").readText()
        val shelfSrc = java.io.File(root, "ui/screens/ShelfScreen.kt").readText()
        val flipHostSrc = java.io.File(root, "ui/screens/HomeSearchFlipHost.kt").readText()
        val heroTransSrc = java.io.File(root, "MainReaderHeroTransitions.kt").readText()
        val modalsSrc = java.io.File(root, "MainModalsAndHelpers.kt").readText()

        // 1. Pre-baked resting wave curtain HardwareBitmap fast-path (bit-exact shared uniform helper)
        val lightParams = com.squartor.reader.ui.glass.computeDetailWaveCurtainShaderParams(
            w = 1080f,
            h = 1498f,
            density = 2.75f,
            anchorPxRaw = 1020f,
            meltStartYPxRaw = 1120f,
            floorEndYPxRaw = 1420f,
            seedColor = androidx.compose.ui.graphics.Color(0xFF8B5CF6),
            canvasBg = androidx.compose.ui.graphics.Color.White,
            isLight = true,
            blurLevelRaw = 0.5f,
            distortionLevelRaw = 0.5f,
            transitionStyle = com.squartor.reader.model.LightWaterfallTransitionStyle.auroraWave,
        )
        assertEquals(1080, lightParams.waveKey.width)
        assertEquals(1498, lightParams.waveKey.height)
        assertEquals(1f, lightParams.auroraF, 0.001f)
        assertTrue(
            "HardwareBitmapGpuBaker & WaterfallCoverBackdropEffect must share wave pre-bake pipeline",
            bakerSrc.contains("SquartorDetailWaveBake") &&
                bakerSrc.contains("applyDetailWaveCurtainUniforms") &&
                waveSrc.contains("val prebakedWave = if (scrollOffsetPx <= 0.25f && abs(tSec) <= 0.002f)"),
        )

        // 2. LazyColumn stays Offscreen until FULLY_EXPANDED_THRESHOLD (no premature 0.985f AtlasTextOp storm)
        val scaleBlock = detailBodySrc.substringAfter("val useLazyOpenScaleLayer =").substringBefore("compositingStrategy =")
        assertFalse(
            "useLazyOpenScaleLayer must not turn off early at heroOpenSettledState (0.985f)",
            scaleBlock.contains("!heroOpenSettledState.value"),
        )
        assertTrue(
            "Detail idle breathing must wait past post-settle HardwareBitmap promotion window",
            detailBodySrc.contains("bannerBreathingReadyState"),
        )

        // 3. Shelf waterfall pauses immediately behind Detail overlay, OnlineBrowse wakes idleHeroPyramid,
        //    and Bottom Dock skips draw as soon as retreat alpha reaches 0f
        assertTrue(
            "Shelf ambient waterfall & GPU baker must pause while Detail overlay is active",
            shelfSrc.contains("val detailOverlayActive = shelfFlipHostForAmbient != null"),
        )
        assertTrue(
            "HomeSearchFlipHost & MainReaderHeroTransitions must wake idleHeroPyramid when OnlineBrowse loads",
            flipHostSrc.contains("onlineBrowseVisualSigTickState") &&
                heroTransSrc.contains("onlineBrowseVisualSigTickState.intValue") &&
                heroTransSrc.contains("activeDetailHeroProgressProvider?.invoke()"),
        )
        assertTrue(
            "Bottom Dock must skip drawing once retreat alpha <= 0.002f",
            modalsSrc.contains("computeUnifiedBottomDockRetreatAlpha(slideT) > 0.002f"),
        )
    }

    @Test
    fun wave59_heroBackdropBlankGuardDynamicL23FreshnessAndSlotHiddenGhostFixesHold() {
        // 1. Blank-capture guard catches solid black/white/transparent FBO captures and passes real content
        val solidBlack = android.graphics.Bitmap.createBitmap(64, 96, android.graphics.Bitmap.Config.ARGB_8888)
        solidBlack.eraseColor(android.graphics.Color.BLACK)
        assertTrue(
            "Solid black bitmap must be rejected as suspiciously blank against dark backing",
            com.squartor.reader.isCapturedBackdropSuspiciouslyBlank(solidBlack, android.graphics.Color.BLACK),
        )
        val solidWhite = android.graphics.Bitmap.createBitmap(64, 96, android.graphics.Bitmap.Config.ARGB_8888)
        solidWhite.eraseColor(android.graphics.Color.WHITE)
        assertTrue(
            "Solid white bitmap must be rejected as suspiciously blank against light backing",
            com.squartor.reader.isCapturedBackdropSuspiciouslyBlank(solidWhite, android.graphics.Color.WHITE),
        )
        val realContent = android.graphics.Bitmap.createBitmap(64, 96, android.graphics.Bitmap.Config.ARGB_8888)
        realContent.eraseColor(android.graphics.Color.BLACK)
        for (y in 6..44) {
            for (x in 5..58) {
                realContent.setPixel(x, y, android.graphics.Color.rgb(210, 180, 190))
            }
        }
        assertFalse(
            "Bitmap with visible UI content must pass blank guard",
            com.squartor.reader.isCapturedBackdropSuspiciouslyBlank(realContent, android.graphics.Color.BLACK),
        )
        solidBlack.recycle()
        solidWhite.recycle()
        realContent.recycle()

        // 2. Dynamic waterfall L2/L3 adoption strictly enforces <= 0.35s drift (0.00px exit waterfall teleport),
        //    while Static/Off/OnlineBrowse/Settings always allow 100% idle pyramid reuse
        assertTrue(
            "Static waterfall may always adopt idle L2/L3",
            com.squartor.reader.canAdoptIdleL23ForWaterfall(
                isDynamicWaterfall = false,
                curTab = 0,
                isSearchFace = false,
                curFlowSec = 25f,
                capturedFlowSec = 1f,
            ),
        )
        assertTrue(
            "Online Browse may always adopt idle L2/L3",
            com.squartor.reader.canAdoptIdleL23ForWaterfall(
                isDynamicWaterfall = true,
                curTab = 0,
                isSearchFace = true,
                curFlowSec = 25f,
                capturedFlowSec = 1f,
            ),
        )
        assertTrue(
            "Fresh Dynamic waterfall (<= 0.35s drift) may adopt idle L2/L3",
            com.squartor.reader.canAdoptIdleL23ForWaterfall(
                isDynamicWaterfall = true,
                curTab = 0,
                isSearchFace = false,
                curFlowSec = 10.30f,
                capturedFlowSec = 10.00f,
            ),
        )
        assertFalse(
            "Drifted Dynamic waterfall (> 0.35s) must NOT mix stale L2/L3 with fresh L1/sharp",
            com.squartor.reader.canAdoptIdleL23ForWaterfall(
                isDynamicWaterfall = true,
                curTab = 0,
                isSearchFace = false,
                curFlowSec = 15.0f,
                capturedFlowSec = 2.0f,
            ),
        )
        assertFalse(
            "NaN flow timestamp on Dynamic waterfall must reject idle L2/L3",
            com.squartor.reader.canAdoptIdleL23ForWaterfall(
                isDynamicWaterfall = true,
                curTab = 1,
                isSearchFace = false,
                curFlowSec = Float.NaN,
                capturedFlowSec = 2.0f,
            ),
        )

        // 3. Structural contracts: RESUMED gate, quarter FBO pre-commit, stale provider cleanup, and hidden-slot Tab0 guard
        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val heroTransSrc = java.io.File(root, "MainReaderHeroTransitions.kt").readText()
        val flipHostSrc = java.io.File(root, "ui/screens/HomeSearchFlipHost.kt").readText()
        val tabsContentSrc = java.io.File(root, "MainTabsContent.kt").readText()
        assertTrue(
            "MainReaderHeroTransitions must gate idleHeroPyramid on RESUMED, pre-commit quarter FBO, and reject blank captures",
            heroTransSrc.contains("Lifecycle.State.RESUMED") &&
                heroTransSrc.contains("isCapturedBackdropSuspiciouslyBlank(") &&
                heroTransSrc.contains("drawLayer(heroUnifiedSharpQuarterLayer)") &&
                heroTransSrc.contains("canAdoptIdleL23ForWaterfall(") &&
                heroTransSrc.contains("heroUnifiedFreezeState.sharpBitmap != null &&\n                heroUnifiedFreezeState.l1Bitmap != null"),
        )
        assertTrue(
            "HomeSearchFlipHost must clear activeDetailHeroProgressProvider on book switch and dismiss",
            flipHostSrc.indexOf("activeDetailHeroProgressProvider = null") !=
                flipHostSrc.lastIndexOf("activeDetailHeroProgressProvider = null"),
        )
        assertTrue(
            "MainTabsContent must never blit idle warmTab0Bmp when a Tab 0 cover slot is hidden for an airborne Hero flight",
            tabsContentSrc.contains("val hasHiddenHeroSlotOnTab0 =") &&
                tabsContentSrc.contains("!hasHiddenHeroSlotOnTab0"),
        )
    }

    @Test
    fun wave60_statsFocusedHudMorphPlacementOrderAndCoverlessDetailCloseSingleTypoCoverHold() {
        val book = BookEntry(
            id = "stats_coverless_w60",
            title = "示例无封面轻小说标题",
            author = "示例作者",
            format = BookFormat.webNovel,
            bookDir = "/tmp",
            sourcePath = "/tmp/w60.webnovel",
            importedAtMillis = 1_000L,
            chapters = emptyList(),
            coverPath = null,
            progress = 0.41,
        )
        val unit = com.squartor.reader.ui.screens.PosterWallBookUnit(
            id = book.id,
            displayTitle = book.title,
            author = book.author,
            leadBook = book,
            memberBooks = listOf(book),
            memberBookIds = setOf(book.id),
            seconds = 2100,
            share = 0.12f,
            spineColor = androidx.compose.ui.graphics.Color(0xFF2B2D38),
        )
        val tile = com.squartor.reader.ui.screens.UncroppedPosterTile(
            id = "tile_w60",
            sourceId = book.id,
            seconds = 2100,
            aspectRatio = 0.71f,
            x = 0f,
            y = 0f,
            width = 180f,
            height = 252f,
            share = 0.12f,
            rank = 0,
            isEcho = false,
        )
        val focus = com.squartor.reader.ui.screens.CameraFocusTile(
            unit = unit,
            tile = tile,
            rankInView = 0,
            isInsideSeriesDrillDown = false,
            startPanX = 0f,
            startPanY = 0f,
            startUserZoom = 1f,
            wallTargetZoom = 1f,
            startScreenCx = 120f,
            startScreenCy = 180f,
            startScreenW = 140f,
            startScreenH = 196f,
            targetScreenCx = 230f,
            targetScreenCy = 330f,
            targetUncroppedW = 300f,
            targetUncroppedH = 420f,
        )
        val palette = sampleLightPalettes().first()
        composeRule.setContent {
            val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
            val restingTitleLayout = androidx.compose.runtime.remember {
                textMeasurer.measure(
                    text = book.title,
                    style = androidx.compose.ui.text.TextStyle(
                        fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp),
                    ),
                )
            }
            val restingGeom = androidx.compose.runtime.remember(restingTitleLayout) {
                com.squartor.reader.ui.screens.RestingPosterLabelGeometry(
                    titleLeft = 56f,
                    titleTop = 210f,
                    titleWidth = restingTitleLayout.size.width.toFloat().coerceAtLeast(24f),
                    titleHeight = restingTitleLayout.size.height.toFloat().coerceAtLeast(14f),
                    titleLayout = restingTitleLayout,
                    textScale = 1f,
                    restingAlpha = 1f,
                    hasSub = true,
                    subLeft = 56f,
                    subTop = 232f,
                    subWidth = 48f,
                    subHeight = 14f,
                )
            }
            CompositionLocalProvider(LocalReadingStyle provides ReadingStyle()) {
                Box(modifier = Modifier.size(480.dp, 800.dp)) {
                    com.squartor.reader.ui.screens.FocusedTileOnCoverHud(
                        focus = focus,
                        restingLabelGeom = restingGeom,
                        targetLeftPx = 80f,
                        targetTopPx = 120f,
                        targetWidthPx = 300f,
                        targetHeightPx = 420f,
                        focusProgressProvider = { 1f },
                        interactive = true,
                        slotAlphaProvider = { 1f },
                        palette = palette,
                        onDismiss = {},
                        onOpenBook = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val titleBounds = composeRule.onNodeWithText("示例无封面轻小说标题").fetchSemanticsNode().boundsInRoot
        val durationBounds = composeRule.onNodeWithText("35分钟").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "One-shot morph title must resolve cardRootCoordsRef regardless of child-before-parent onPlaced order and translate into focused card (actual=$titleBounds)",
            titleBounds.left > 80f && titleBounds.top > 250f,
        )
        assertTrue(
            "One-shot morph duration must resolve cardRootCoordsRef regardless of child-before-parent onPlaced order and translate into focused card (actual=$durationBounds)",
            durationBounds.left > 80f && durationBounds.top > 280f,
        )

        val root = java.io.File("src/main/kotlin/com/squartor/reader")
        val statsHudSrc = java.io.File(root, "ui/screens/StatsPosterWallHud.kt").readText()
        val flightSrc = java.io.File(root, "ui/screens/OnlineComicDetailFlightOverlays.kt").readText()

        // 1. FocusedTileOnCoverHud must synchronize title/duration local rects regardless of Compose
        //    child-before-parent onPlaced ordering and expose a snapshot revision read by graphicsLayer/Canvas.
        assertTrue(
            "StatsPosterWallHud must track child LayoutCoordinates and recompute local rects on parent onPlaced",
            statsHudSrc.contains("val titleCoordsRef =") &&
                statsHudSrc.contains("val durationCoordsRef =") &&
                statsHudSrc.contains("var layoutGeomRevision by") &&
                statsHudSrc.contains("fun syncPlacedRects()") &&
                statsHudSrc.contains("cardRootCoordsRef[0] = it\n                        syncPlacedRects()"),
        )
        assertTrue(
            "StatsPosterWallHud one-shot morph layer must align sub-pixel targetLeftPx/targetTopPx with settled HUD",
            statsHudSrc.contains("val endX = targetLeftPx + endLocal.left") &&
                statsHudSrc.contains("val endY = targetTopPx + endLocal.top"),
        )

        // 2. Coverless StatsPosterTile Online Detail flight must render ONLY the single StatsTypographicCoverCache
        //    image (no stacked scaled UnifiedTypographicBookCover causing double-text ghosting during close).
        val statsTypoBranch = flightSrc
            .substringAfter("if (statsPosterTypoBitmap != null) {")
            .substringBefore("} else {")
        assertTrue(
            "StatsPosterTile coverless flight branch must draw statsPosterTypoBitmap with upper-third alignment",
            statsTypoBranch.contains("bitmap = statsPosterTypoBitmap") &&
                statsTypoBranch.contains("BiasAlignment(0f, -0.64f)"),
        )
        assertFalse(
            "StatsPosterTile coverless flight branch must not stack a second scaled UnifiedTypographicBookCover over statsPosterTypoBitmap",
            statsTypoBranch.contains("UnifiedTypographicBookCover"),
        )
    }

    @Test
    fun wave61_cloudDownloadAutoOpen_suppressesWhenSeriesDismissedOrScrolledOffscreenAndAllowsVisible() {
        val seriesOrigin = com.squartor.reader.CloudDownloadLaunchContext(
            tab = 1,
            seriesOpen = true,
            statsDetailOpen = false,
            importOpen = false,
            recentReadingOpen = false,
            comicUpdatesOpen = false,
            searchFaceOpen = false,
            annotZoomOpen = false,
        )
        val shelfOrigin = seriesOrigin.copy(seriesOpen = false)
        val visibleRect = androidx.compose.ui.geometry.Rect(60f, 520f, 360f, 940f)
        val seriesViewport = androidx.compose.ui.geometry.Rect(36f, 240f, 1044f, 1980f)

        // 1. User tapped inside Series sheet, stayed there, and book is visible -> auto-open allowed
        assertTrue(
            com.squartor.reader.shouldAutoOpenHydratedCloudBook(
                origin = seriesOrigin,
                current = seriesOrigin,
                isAppForegroundResumed = true,
                hasActiveReaderOrRetained = false,
                hasActiveDetailOverlay = false,
                isSelectionModeActive = false,
                isSettingsSubPageOpen = false,
                liveBookRect = visibleRect,
                clipViewportRect = seriesViewport,
                screenWidthPx = 1080f,
                screenHeightPx = 2400f,
            ),
        )

        // 2. User exited Series sheet while downloading -> MUST suppress auto-open
        assertFalse(
            com.squartor.reader.shouldAutoOpenHydratedCloudBook(
                origin = seriesOrigin,
                current = shelfOrigin,
                isAppForegroundResumed = true,
                hasActiveReaderOrRetained = false,
                hasActiveDetailOverlay = false,
                isSelectionModeActive = false,
                isSettingsSubPageOpen = false,
                liveBookRect = visibleRect,
                clipViewportRect = null,
                screenWidthPx = 1080f,
                screenHeightPx = 2400f,
            ),
        )

        // 3. User stayed inside Series sheet but scrolled the book above the modal clip viewport -> suppress
        assertFalse(
            com.squartor.reader.shouldAutoOpenHydratedCloudBook(
                origin = seriesOrigin,
                current = seriesOrigin,
                isAppForegroundResumed = true,
                hasActiveReaderOrRetained = false,
                hasActiveDetailOverlay = false,
                isSelectionModeActive = false,
                isSettingsSubPageOpen = false,
                liveBookRect = androidx.compose.ui.geometry.Rect(60f, -200f, 360f, 250f),
                clipViewportRect = seriesViewport,
                screenWidthPx = 1080f,
                screenHeightPx = 2400f,
            ),
        )

        // 4. User tapped on Shelf, scrolled book off-screen (detached null or out of viewport) -> suppress
        assertFalse(
            com.squartor.reader.shouldAutoOpenHydratedCloudBook(
                origin = shelfOrigin,
                current = shelfOrigin,
                isAppForegroundResumed = true,
                hasActiveReaderOrRetained = false,
                hasActiveDetailOverlay = false,
                isSelectionModeActive = false,
                isSettingsSubPageOpen = false,
                liveBookRect = null,
                clipViewportRect = null,
                screenWidthPx = 1080f,
                screenHeightPx = 2400f,
            ),
        )
        assertFalse(
            com.squartor.reader.shouldAutoOpenHydratedCloudBook(
                origin = shelfOrigin,
                current = shelfOrigin,
                isAppForegroundResumed = true,
                hasActiveReaderOrRetained = false,
                hasActiveDetailOverlay = false,
                isSelectionModeActive = false,
                isSettingsSubPageOpen = false,
                liveBookRect = androidx.compose.ui.geometry.Rect(60f, -400f, 360f, 20f),
                clipViewportRect = null,
                screenWidthPx = 1080f,
                screenHeightPx = 2400f,
            ),
        )

        // 5. User switched tabs, opened Detail/Reader, entered selection, or backgrounded app -> suppress
        assertFalse(
            com.squartor.reader.shouldAutoOpenHydratedCloudBook(
                origin = shelfOrigin,
                current = shelfOrigin.copy(tab = 0),
                isAppForegroundResumed = true,
                hasActiveReaderOrRetained = false,
                hasActiveDetailOverlay = false,
                isSelectionModeActive = false,
                isSettingsSubPageOpen = false,
                liveBookRect = visibleRect,
                clipViewportRect = null,
                screenWidthPx = 1080f,
                screenHeightPx = 2400f,
            ),
        )
        assertFalse(
            com.squartor.reader.shouldAutoOpenHydratedCloudBook(
                origin = shelfOrigin,
                current = shelfOrigin,
                isAppForegroundResumed = false,
                hasActiveReaderOrRetained = false,
                hasActiveDetailOverlay = false,
                isSelectionModeActive = false,
                isSettingsSubPageOpen = false,
                liveBookRect = visibleRect,
                clipViewportRect = null,
                screenWidthPx = 1080f,
                screenHeightPx = 2400f,
            ),
        )
        assertFalse(
            com.squartor.reader.shouldAutoOpenHydratedCloudBook(
                origin = shelfOrigin,
                current = shelfOrigin,
                isAppForegroundResumed = true,
                hasActiveReaderOrRetained = true,
                hasActiveDetailOverlay = false,
                isSelectionModeActive = false,
                isSettingsSubPageOpen = false,
                liveBookRect = visibleRect,
                clipViewportRect = null,
                screenWidthPx = 1080f,
                screenHeightPx = 2400f,
            ),
        )

        // 6. Tapped on Shelf and still visible on screen -> auto-open allowed
        assertTrue(
            com.squartor.reader.shouldAutoOpenHydratedCloudBook(
                origin = shelfOrigin,
                current = shelfOrigin,
                isAppForegroundResumed = true,
                hasActiveReaderOrRetained = false,
                hasActiveDetailOverlay = false,
                isSelectionModeActive = false,
                isSettingsSubPageOpen = false,
                liveBookRect = visibleRect,
                clipViewportRect = null,
                screenWidthPx = 1080f,
                screenHeightPx = 2400f,
            ),
        )
    }

    @Test
    fun wave61_shelfFilteredTabManualReorder_canonicalizesSeriesKeysWithoutDroppingOrTeleportingBooks() {
        fun mkBook(
            id: String,
            title: String,
            progress: Double,
            importedAt: Long,
            finishedAt: Long? = null,
            lastReadAt: Long? = if (progress > 0.0) importedAt + 10L else null,
        ) = BookEntry(
            id = id,
            title = title,
            author = "示例作者",
            format = BookFormat.epub,
            bookDir = "/tmp/$id",
            sourcePath = "/tmp/$id.epub",
            importedAtMillis = importedAt,
            chapters = listOf(ReaderChapter(title = "第1章", href = "c1.xhtml", filePath = "/tmp/$id/c1")),
            progress = progress,
            lastReadAtMillis = lastReadAt,
            finishedAtMillis = finishedAt,
        )

        // Full shelf mixes standalone books with multi-volume series where ONLY 1 volume per series is currently in "在读"
        val b1 = mkBook("id_1", "常识示例一", progress = 0.02, importedAt = 1_000L)
        val b2 = mkBook("id_2", "雨狐示例二", progress = 0.02, importedAt = 1_100L)
        val s1v1 = mkBook("id_s1_v1", "星海物语 第一卷", progress = 0.02, importedAt = 1_200L)
        val s1v2 = mkBook("id_s1_v2", "星海物语 第二卷", progress = 0.0, importedAt = 1_201L)
        val s2v1 = mkBook("id_s2_v1", "光阴游戏 第一卷", progress = 0.0, importedAt = 1_300L)
        val s2v3 = mkBook("id_s2_v3", "光阴游戏 第三卷", progress = 0.01, importedAt = 1_301L)
        val s3v1 = mkBook("id_s3_v1", "旅者手记 第一卷", progress = 1.0, importedAt = 1_400L, finishedAt = 1_450L)
        val s3v9 = mkBook("id_s3_v9", "旅者手记 第九卷", progress = 0.63, importedAt = 1_401L)
        val b6 = mkBook("id_6", "背景角色示例六", progress = 0.15, importedAt = 1_500L)
        val b7 = mkBook("id_7", "尾书示例七", progress = 0.20, importedAt = 1_600L)
        val b8 = mkBook("id_8", "尾书示例八", progress = 0.25, importedAt = 1_700L)
        val b9 = mkBook("id_9", "尾书示例九", progress = 0.30, importedAt = 9_999L) // newest import at tail!
        val unreadExtra = mkBook("id_unread", "未读独立书籍", progress = 0.0, importedAt = 500L)

        val allBooks = listOf(b1, b2, s1v1, s1v2, s2v1, s2v3, s3v1, s3v9, b6, b7, b8, b9, unreadExtra)
        val readingBooks = allBooks.filter { !it.isShelved && (it.progress > 0.0 || it.lastReadAtMillis != null) && !it.isFinished }

        val fullBlocks = com.squartor.reader.ui.screens.buildShelfBookBlocks(allBooks)
        val readingBlocks = com.squartor.reader.ui.screens.buildShelfBookBlocks(readingBooks)
        val canonicalMap = com.squartor.reader.ui.screens.buildShelfCanonicalKeyByBookId(fullBlocks)

        // Confirm filtered-tab single-volume series blocks actually have `single::` keys while full-shelf blocks have `series::` keys
        val s1ReadingBlock = readingBlocks.first { it.books.single().id == "id_s1_v1" }
        assertTrue(s1ReadingBlock.key.startsWith("single::"))
        assertTrue(canonicalMap["id_s1_v1"]!!.startsWith("series::"))

        // Initial manual order in full-shelf canonical key space
        val initialManualOrder = listOf(
            "single::id_1",
            "single::id_2",
            canonicalMap.getValue("id_s1_v1"),
            canonicalMap.getValue("id_s2_v3"),
            canonicalMap.getValue("id_s3_v9"),
            "single::id_6",
            "single::id_unread",
            "single::id_7",
            "single::id_8",
            "single::id_9",
        )

        // 1. Sorting "在读" tab must respect canonical series positions (NOT hoist single-volume series to top)
        val sortedReadingBefore = com.squartor.reader.ui.screens.sortShelfBlocks(
            rawBlocks = readingBlocks,
            sortMode = com.squartor.reader.ui.screens.ShelfSortMode.Manual,
            sortAscending = false,
            manualOrderKeys = initialManualOrder,
            canonicalKeyByBookId = canonicalMap,
        )
        assertEquals(
            listOf("id_1", "id_2", "id_s1_v1", "id_s2_v3", "id_s3_v9", "id_6", "id_7", "id_8", "id_9"),
            sortedReadingBefore.map { it.books.first().id },
        )

        // 2. Drag #1 (`id_1`) down below #6 (`id_6`) in "在读" tab
        val draggedVisibleKeys = sortedReadingBefore.map { it.key }.toMutableList().apply {
            val moved = removeAt(0)
            add(5, moved)
        }
        val mergedFullOrder = com.squartor.reader.ui.screens.mergeShelfManualOrderKeys(
            fullShelfBlocks = fullBlocks,
            visibleBlocks = sortedReadingBefore,
            reorderedVisibleKeys = draggedVisibleKeys,
            existingManualOrderKeys = initialManualOrder,
        )

        // Must preserve every single full-shelf block key with zero drops or duplicates
        assertEquals(initialManualOrder.size, mergedFullOrder.size)
        assertEquals(initialManualOrder.toSet(), mergedFullOrder.toSet())
        assertEquals("single::id_9", mergedFullOrder.last())

        // 3. Re-sorting "在读" tab must match dragged order 1:1 (tail book `id_9` MUST NOT teleport to #1!)
        val sortedReadingAfter = com.squartor.reader.ui.screens.sortShelfBlocks(
            rawBlocks = readingBlocks,
            sortMode = com.squartor.reader.ui.screens.ShelfSortMode.Manual,
            sortAscending = false,
            manualOrderKeys = mergedFullOrder,
            canonicalKeyByBookId = canonicalMap,
        )
        assertEquals(
            listOf("id_2", "id_s1_v1", "id_s2_v3", "id_s3_v9", "id_6", "id_1", "id_7", "id_8", "id_9"),
            sortedReadingAfter.map { it.books.first().id },
        )

        // 4. Full shelf ("全部") preserves untouched hidden block (`id_unread`) in its original slot and reflects the reorder
        val sortedFullAfter = com.squartor.reader.ui.screens.sortShelfBlocks(
            rawBlocks = fullBlocks,
            sortMode = com.squartor.reader.ui.screens.ShelfSortMode.Manual,
            sortAscending = false,
            manualOrderKeys = mergedFullOrder,
            canonicalKeyByBookId = canonicalMap,
        )
        assertEquals(
            listOf(
                "single::id_2",
                canonicalMap.getValue("id_s1_v1"),
                canonicalMap.getValue("id_s2_v3"),
                canonicalMap.getValue("id_s3_v9"),
                "single::id_6",
                "single::id_1",
                "single::id_unread",
                "single::id_7",
                "single::id_8",
                "single::id_9",
            ),
            sortedFullAfter.map { it.key },
        )
    }
}
