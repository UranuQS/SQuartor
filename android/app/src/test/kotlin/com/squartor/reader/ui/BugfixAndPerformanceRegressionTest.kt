package com.squartor.reader.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.squartor.reader.data.AudiobookPlaybackState
import com.squartor.reader.data.AudiobookPlayerManager
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.data.TxtStreamEngine
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.model.darkAppPalettes
import com.squartor.reader.model.readerPalettes
import com.squartor.reader.ui.glass.Ios27PrecisionSlider
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.ios27DockRestingPillStrokeColorFor
import com.squartor.reader.ui.glass.ios27TopBarIndicatorDotColor
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.reader.AudiobookPlayerFullScreenOverlay
import com.squartor.reader.ui.reader.ComposedPage
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.reader.PageElement
import com.squartor.reader.ui.reader.ReaderBottomDockBar
import com.squartor.reader.ui.reader.ReaderBlockItem
import com.squartor.reader.ui.reader.ReaderFixedPageTypographyPreviewCanvas
import com.squartor.reader.ui.reader.ReaderGlassColors
import com.squartor.reader.ui.reader.ReaderSettingsFloatingPanel
import com.squartor.reader.ui.reader.ReaderTypographyDragDraft
import com.squartor.reader.ui.reader.VITRO_TINT_ALPHA_MULTIPLIER
import com.squartor.reader.ui.reader.computeReaderOverlayTargetOpacity
import com.squartor.reader.ui.reader.resolveReaderSheetOpacityMix
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.io.File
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
class BugfixAndPerformanceRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleLightPalettes() = listOf(
        buildPaletteFromSeed(Color(0xFF7B61FF), isLight = true, label = "壁纸", id = AppThemeId.wallpaper),
        buildPaletteFromSeed(Color(0xFF3E7BFA), isLight = true, label = "深蓝", id = AppThemeId.blue),
        buildPaletteFromSeed(Color(0xFF9C4D63), isLight = true, label = "酒红", id = AppThemeId.wine),
    )

    // ==================== Item 1: Borderless Dock Selected Pill ====================

    @Test
    fun dockRestingPillStroke_isAlwaysTransparentAcrossAllThemesAndSurfaces() {
        val allPalettes = sampleLightPalettes() + darkAppPalettes.values
        assertTrue(allPalettes.isNotEmpty())
        for (palette in allPalettes) {
            for (isDark in listOf(false, true)) {
                for (isPhotoWall in listOf(false, true)) {
                    val stroke = ios27DockRestingPillStrokeColorFor(
                        palette = palette,
                        isDark = isDark,
                        isPhotoWall = isPhotoWall,
                    )
                    assertEquals(
                        "Dock selected pill must remain borderless (Transparent) for ${palette.id} dark=$isDark photo=$isPhotoWall",
                        Color.Transparent,
                        stroke,
                    )
                }
            }
        }
    }

    // ==================== Item 2: Unified Indicator Dot Color ====================

    @Test
    fun topBarIndicatorDotColor_isUnifiedThemeColorAcrossLightAndDarkPalettes() {
        for (palette in sampleLightPalettes()) {
            val expected = com.squartor.reader.ui.glass.resolveAppleCrispAccentInk(palette, isDark = false)
            val actual = ios27TopBarIndicatorDotColor(palette)
            assertEquals("Light mode indicator dot must match unified OKLCH crisp accent", expected, actual)
            assertTrue(actual.alpha >= 0.99f)
        }
        for (palette in darkAppPalettes.values) {
            val expected = com.squartor.reader.ui.glass.resolveAppleCrispAccentInk(palette, isDark = true)
            val actual = ios27TopBarIndicatorDotColor(palette)
            assertEquals("Dark mode indicator dot must match unified OKLCH crisp accent", expected, actual)
            assertTrue(actual.alpha >= 0.99f)
        }
    }

    // ==================== Item 4: Continuous Reader Overlay Opacity (No 95% -> 100% Cliff) ====================

    @Test
    fun readerOverlayOpacityMix_isMonotonicContinuousWithNoCliffAt95To100() {
        for (isDark in listOf(false, true)) {
            var prevTarget = -1f
            val targets = mutableListOf<Float>()
            for (pct in 0..100 step 5) {
                val op = pct / 100f
                val mix = resolveReaderSheetOpacityMix(op, isDark)
                assertTrue(
                    "Target opacity must strictly increase at $pct% (isDark=$isDark)",
                    mix.targetOpacity > prevTarget,
                )
                val vitroEffective = mix.vitroTintAlpha * VITRO_TINT_ALPHA_MULTIPLIER
                val combined = vitroEffective + (1f - vitroEffective) * mix.postVitroVeilAlpha
                assertEquals(
                    "Combined Porter-Duff SrcOver opacity must match targetOpacity at $pct% (isDark=$isDark)",
                    mix.targetOpacity,
                    combined,
                    0.002f,
                )
                prevTarget = mix.targetOpacity
                targets += mix.targetOpacity
            }
            // Verify 95% -> 100% step has NO cliff compared to 90% -> 95%
            val step90To95 = targets[19] - targets[18]
            val step95To100 = targets[20] - targets[19]
            assertTrue(
                "95% -> 100% delta ($step95To100) must be <= 0.08f (isDark=$isDark)",
                step95To100 <= 0.08f,
            )
            assertTrue(
                "95% -> 100% delta ($step95To100) must stay smooth relative to 90% -> 95% ($step90To95)",
                step95To100 <= step90To95 * 1.15f,
            )
            assertEquals(1.0f, targets.last(), 0.0001f)

            // Boundary clamping safety (out-of-range inputs)
            val lowClamp = computeReaderOverlayTargetOpacity(-0.5f, isDark)
            val highClamp = computeReaderOverlayTargetOpacity(1.5f, isDark)
            assertEquals(computeReaderOverlayTargetOpacity(0f, isDark), lowClamp, 0.0001f)
            assertEquals(1.0f, highClamp, 0.0001f)
        }
    }

    // ==================== Item 3: Reader Aa Typography Drag Draft & Zero Live Re-Pagination ====================

    @Test
    fun typographyDragDraft_quantizesWeightAndSnapsCleanlyOnCommit() {
        assertEquals(100, ReaderTypographyDragDraft.quantizeDragWeight(-50))
        assertEquals(900, ReaderTypographyDragDraft.quantizeDragWeight(1200))
        assertEquals(400, ReaderTypographyDragDraft.quantizeDragWeight(412))
        assertEquals(425, ReaderTypographyDragDraft.quantizeDragWeight(413))

        val base = ReadingStyle()
        val draft = ReaderTypographyDragDraft(
            fontSize = 21.37f,
            fontWeightValue = 514,
            lineHeight = 1.83f,
            paragraphSpacing = 11.4f,
            letterSpacing = 0.64f,
            pageMargin = 25.3f,
        )
        val preview = draft.toPreviewStyle(base)
        assertEquals(21.37f, preview.fontSize, 0.001f)
        assertEquals(525, preview.fontWeightValue)
        assertEquals(1.83f, preview.lineHeight, 0.001f)
        assertEquals(11.4f, preview.paragraphSpacing, 0.001f)
        assertEquals(0.64f, preview.letterSpacing, 0.001f)
        assertEquals(25.3f, preview.pageMargin, 0.001f)

        val committed = draft.snappedToCommittedStyle(base)
        assertEquals(21f, committed.fontSize, 0.001f)
        assertEquals(500, committed.fontWeightValue)
        assertEquals(1.85f, committed.lineHeight, 0.001f)
        assertEquals(12f, committed.paragraphSpacing, 0.001f)
        assertEquals(0.6f, committed.letterSpacing, 0.001f)
        assertEquals(26f, committed.pageMargin, 0.001f)
    }

    @Test
    fun precisionSlider_continuousWhileDraggingEmitsSmoothValuesAndCommitsOnRelease() {
        val emitted = mutableListOf<Float>()
        var dragStarted = 0
        var finishedCount = 0
        val palette = sampleLightPalettes().first()

        composeRule.setContent {
            var sliderVal by remember { mutableStateOf(18f) }
            Box(modifier = Modifier.width(320.dp)) {
                Ios27PrecisionSlider(
                    value = sliderVal,
                    onValueChange = {
                        sliderVal = it
                        emitted += it
                    },
                    onValueChangeFinished = { finishedCount++ },
                    palette = palette,
                    valueRange = 14f..32f,
                    accentColor = palette.accentText,
                    step = 1f,
                    continuousWhileDragging = true,
                    onDragStart = { dragStarted++ },
                    isDarkOverride = false,
                    modifier = Modifier.testTag("continuousSlider"),
                )
            }
        }

        composeRule.onNodeWithTag("continuousSlider").performTouchInput {
            down(center)
            moveBy(Offset(14f, 0f))
            moveBy(Offset(17f, 0f))
            up()
        }
        composeRule.waitForIdle()

        assertEquals(1, dragStarted)
        assertEquals(1, finishedCount)
        assertTrue("Continuous drag must emit non-integer intermediate values, got $emitted", emitted.any { it % 1f != 0f })
    }

    @Test
    fun fixedPageTypographyPreviewCanvas_rendersEmptyAndOverflowingPagesWithoutCrashing() {
        val base = ReadingStyle(fontSize = 30f, lineHeight = 2.4f, paragraphSpacing = 24f)
        val draft = ReaderTypographyDragDraft.fromStyle(base)
        val paper = readerPalettes[ReaderBackgroundId.paper]!!
        val emptyPage = ComposedPage(
            chapterIndex = 0,
            chapterTitle = "第一章 巨人的厨房",
            pageIndex = 0,
            totalPagesInChapter = 1,
            elements = emptyList(),
            plainSnippet = "",
            startCharOffset = 0,
            endCharOffset = 0,
        )
        val overflowPage = ComposedPage(
            chapterIndex = 0,
            chapterTitle = "第一章 巨人的厨房",
            pageIndex = 0,
            totalPagesInChapter = 1,
            elements = listOf(
                PageElement.TextSlice(
                    text = "第一章 巨人的厨房",
                    isTitle = true,
                    yOffset = 0f,
                    height = 48f,
                    startCharOffset = 0,
                    endCharOffset = 9,
                ),
                PageElement.TextSlice(
                    text = "「这是一段引用文字，用于测试超大字号在固定页面预览时是否会安全溢出屏幕下边界而不崩溃。」",
                    isTitle = false,
                    yOffset = 60f,
                    height = 96f,
                    isQuote = true,
                    quoteInsetPx = 28f,
                    startCharOffset = 9,
                    endCharOffset = 55,
                ),
                PageElement.TextSlice(
                    text = "长正文测试段落。".repeat(80),
                    isTitle = false,
                    yOffset = 170f,
                    height = 900f,
                    startCharOffset = 55,
                    endCharOffset = 695,
                ),
            ),
            plainSnippet = "第一章 巨人的厨房",
            startCharOffset = 0,
            endCharOffset = 695,
        )

        var pageToRender by mutableStateOf(emptyPage)
        composeRule.setContent {
            ReaderFixedPageTypographyPreviewCanvas(
                snapshotPage = pageToRender,
                draft = draft,
                baseStyle = base,
                readerPaper = paper,
                footnoteAccentArgb = 0xFF4C8BF5.toInt(),
                topMarginPx = 64,
                density = 3.0f,
                modifier = Modifier.fillMaxSize(),
            )
        }
        composeRule.waitForIdle()

        pageToRender = overflowPage
        composeRule.waitForIdle()
    }

    @Test
    fun readerSettingsPanel_draggingFontSizeSliderNeverUpdatesGlobalStyleUntilRelease() {
        val palette = sampleLightPalettes().first()
        val paper = readerPalettes[ReaderBackgroundId.paper]!!
        val initialStyle = ReadingStyle(fontSize = 18f)
        var globalUpdatesDuringDrag = 0
        var isDragging = false
        val draftsSeen = mutableListOf<ReaderTypographyDragDraft?>()
        val commits = mutableListOf<ReaderTypographyDragDraft>()

        composeRule.setContent {
            var styleState by remember { mutableStateOf(initialStyle) }
            val glass = ReaderGlassColors.from(
                appPalette = palette,
                readerPaper = paper,
                overlayOpacity = styleState.readerOverlayOpacity,
            )
            CompositionLocalProvider(LocalReadingStyle provides styleState) {
                Box(modifier = Modifier.width(352.dp)) {
                    ReaderSettingsFloatingPanel(
                        bookTitle = "魔女之旅 第九卷",
                        globalStyle = styleState,
                        effectiveStyle = styleState,
                        bookOverride = null,
                        palette = palette,
                        themeSwatchColor = paper.background,
                        glass = glass,
                        onSliderDraggingChanged = { isDragging = it },
                        onTypographyDragDraftChanged = { draftsSeen += it },
                        onTypographyDragCommit = {
                            commits += it
                            styleState = it.snappedToCommittedStyle(styleState)
                        },
                        onClosePanel = {},
                        onUpdateGlobalStyle = {
                            if (isDragging) globalUpdatesDuringDrag++
                            styleState = it
                        },
                    )
                }
            }
        }

        val sliderBounds = composeRule.onNodeWithContentDescription("字号滑块").getUnclippedBoundsInRoot()
        val density = composeRule.density
        val midX = with(density) { ((sliderBounds.left + sliderBounds.right) * 0.5f).toPx() }
        val midY = with(density) { ((sliderBounds.top + sliderBounds.bottom) * 0.5f).toPx() }

        composeRule.onRoot().performTouchInput {
            down(Offset(midX, midY))
            moveBy(Offset(28f, 0f))
            moveBy(Offset(28f, 0f))
            up()
        }
        composeRule.waitForIdle()

        assertEquals(
            "Dragging Aa typography slider must NOT trigger global style/re-pagination updates mid-drag",
            0,
            globalUpdatesDuringDrag,
        )
        assertTrue("Dragging must emit live typography drag drafts", draftsSeen.any { it != null })
        assertEquals("Releasing drag must commit exactly once", 1, commits.size)
        assertTrue(
            "Committed draft fontSize (${commits.first().fontSize}) must increase after rightward drag",
            commits.first().fontSize > initialStyle.fontSize,
        )
    }

    // ==================== Requirement 4A: Reader Aa Panel 本书独立 Banner Collapse ====================

    @Test
    fun readerSettingsPanel_resetBookOverrideCollapsesBannerWhileKeepingAaPanelOpen() {
        val palette = sampleLightPalettes().first()
        val paper = readerPalettes[ReaderBackgroundId.paper]!!
        val globalStyle = ReadingStyle(fontSize = 18f)
        var closePanelCalls = 0
        var resetCalls = 0

        composeRule.setContent {
            var overrideState by remember {
                mutableStateOf<BookReadingOverride?>(BookReadingOverride.fromGlobal(globalStyle).copy(fontSize = 23f))
            }
            val effectiveStyle = overrideState?.let { globalStyle.copy(fontSize = it.fontSize) } ?: globalStyle
            val glass = ReaderGlassColors.from(
                appPalette = palette,
                readerPaper = paper,
                overlayOpacity = effectiveStyle.readerOverlayOpacity,
            )
            CompositionLocalProvider(LocalReadingStyle provides effectiveStyle) {
                Box(modifier = Modifier.width(352.dp)) {
                    ReaderSettingsFloatingPanel(
                        bookTitle = "魔女之旅 第九卷",
                        globalStyle = globalStyle,
                        effectiveStyle = effectiveStyle,
                        bookOverride = overrideState,
                        palette = palette,
                        themeSwatchColor = paper.background,
                        glass = glass,
                        onResetBookOverride = {
                            resetCalls++
                            overrideState = null
                        },
                        onPromoteBookOverrideToGlobal = {
                            overrideState = null
                        },
                        onClosePanel = { closePanelCalls++ },
                        onUpdateGlobalStyle = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("阅读版式").assertIsDisplayed()
        composeRule.onNodeWithText("设为通用版式").assertIsDisplayed()
        composeRule.onNodeWithText("恢复为通用版式").assertIsDisplayed()

        composeRule.onNodeWithText("恢复为通用版式").performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()

        assertEquals(1, resetCalls)
        assertEquals("Resetting book override must NOT close the Aa panel", 0, closePanelCalls)
        composeRule.onNodeWithText("阅读版式").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("恢复为通用版式").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("设为通用版式").fetchSemanticsNodes().size)
    }

    @Test
    fun readerSettingsPanel_promoteBookOverrideToGlobalCollapsesBannerWhileKeepingAaPanelOpen() {
        val palette = sampleLightPalettes().first()
        val paper = readerPalettes[ReaderBackgroundId.paper]!!
        val globalStyle = ReadingStyle(fontSize = 18f)
        var closePanelCalls = 0
        var promoteCalls = 0

        composeRule.setContent {
            var overrideState by remember {
                mutableStateOf<BookReadingOverride?>(BookReadingOverride.fromGlobal(globalStyle).copy(fontSize = 24f))
            }
            val effectiveStyle = overrideState?.let { globalStyle.copy(fontSize = it.fontSize) } ?: globalStyle
            val glass = ReaderGlassColors.from(
                appPalette = palette,
                readerPaper = paper,
                overlayOpacity = effectiveStyle.readerOverlayOpacity,
            )
            CompositionLocalProvider(LocalReadingStyle provides effectiveStyle) {
                Box(modifier = Modifier.width(352.dp)) {
                    ReaderSettingsFloatingPanel(
                        bookTitle = "魔女之旅 第九卷",
                        globalStyle = globalStyle,
                        effectiveStyle = effectiveStyle,
                        bookOverride = overrideState,
                        palette = palette,
                        themeSwatchColor = paper.background,
                        glass = glass,
                        onPromoteBookOverrideToGlobal = {
                            promoteCalls++
                            overrideState = null
                        },
                        onClosePanel = { closePanelCalls++ },
                        onUpdateGlobalStyle = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("设为通用版式").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()

        assertEquals(1, promoteCalls)
        assertEquals("Promoting book override must NOT close the Aa panel", 0, closePanelCalls)
        composeRule.onNodeWithText("阅读版式").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("设为通用版式").fetchSemanticsNodes().size)
    }

    // ==================== Item 5: L2 Nested Popover Direct Dismiss ====================

    @Test
    fun nestedPopoverL2_directDismissBackToPageSettlesCleanlyAndReopensAtL1() {
        val palette = sampleLightPalettes().first()
        var presenting = false
        var lastOrbVis = 1f
        var menuVisible by mutableStateOf(true)

        composeRule.setContent {
            val hostState = rememberVitroPopoverHostState()
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
                LocalVitroPopoverHost provides hostState,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    VitroPopoverOverlayHost(hostState = hostState, fallbackBackdrop = backdrop)
                    VitroGlassPopoverMenu(
                        visible = menuVisible,
                        onDismiss = { menuVisible = false },
                        anchorBoundsInRoot = Rect(310f, 780f, 368f, 838f),
                        palette = palette,
                        anchorIcon = Icons.Rounded.Add,
                        anchorCornerDp = 29.dp,
                        width = 218.dp,
                        backdrop = backdrop,
                        onPresentingChanged = { presenting = it },
                        onOrbVisibilityChanged = { lastOrbVis = it },
                        items = listOf(
                            VitroGlassPopoverItem(
                                label = "选择书籍导入",
                                icon = Icons.Rounded.LibraryAdd,
                                subItems = listOf(
                                    VitroGlassPopoverItem(
                                        label = "多选电子书文件",
                                        icon = Icons.Rounded.UploadFile,
                                        closeParentOnClick = true,
                                        onClick = {},
                                    ),
                                    VitroGlassPopoverItem(
                                        label = "扫描导入文件夹",
                                        icon = Icons.Rounded.CreateNewFolder,
                                        closeParentOnClick = true,
                                        onClick = {},
                                    ),
                                ),
                            ),
                            VitroGlassPopoverItem(
                                label = "批量选择",
                                icon = Icons.Rounded.SelectAll,
                                onClick = {},
                            ),
                        ),
                    )
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        assertTrue(presenting)
        composeRule.onNodeWithText("选择书籍导入").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("多选电子书文件").assertIsDisplayed()

        // Direct dismiss from L2 straight back to page
        menuVisible = false
        composeRule.mainClock.advanceTimeBy(900L)
        composeRule.waitForIdle()

        assertFalse("Direct dismiss from L2 must settle presenting=false", presenting)
        assertEquals("Anchor orb must restore full visibility after direct dismiss", 1f, lastOrbVis, 0.02f)

        // Re-opening must cleanly start at L1 (not stuck in L2)
        menuVisible = true
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("批量选择").assertIsDisplayed()
    }

    // ==================== Requirement #7: Draggable Chapter Strip & Listen Morph Without Auto-Play ====================

    @Test
    fun audiobookPlayerManager_startBookWithAutoPlayFalsePreparesPausedSessionUntilUserPressesPlay() {
        val context = RuntimeEnvironment.getApplication()
        val tempDir = File(context.cacheDir, "audiobook_test_${System.nanoTime()}").apply { mkdirs() }
        val txtFile = File(tempDir, "sample.txt")
        val content = "第一章 巨人的厨房\n第一句测试朗读内容。第二句继续朗读，确保切句正常！"
        txtFile.writeText(content)
        val (parsedChapters, _) = TxtStreamEngine.parseChaptersWithWordCount(txtFile, "魔女之旅 第九卷")
        val chapters = parsedChapters.ifEmpty {
            listOf(
                ReaderChapter(
                    title = "第一章 巨人的厨房",
                    href = "txt_0",
                    filePath = txtFile.absolutePath,
                    anchor = "0:${content.toByteArray().size}",
                ),
            )
        }
        val book = BookEntry(
            id = "book_listen_test",
            title = "魔女之旅 第九卷",
            author = "白石定规",
            format = BookFormat.txt,
            bookDir = tempDir.absolutePath,
            sourcePath = txtFile.absolutePath,
            importedAtMillis = 1000L,
            chapters = chapters,
        )

        val manager = AudiobookPlayerManager(context)
        try {
            manager.startBook(book = book, chapterIndex = 0, autoPlay = false)
            val deadline = System.currentTimeMillis() + 2500L
            while (System.currentTimeMillis() < deadline && manager.state.value.isLoading) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(20L)
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val prepared = manager.state.value
            assertTrue("Session must be active after opening listen page", prepared.active)
            assertFalse("Clicking listen button must NOT auto-start playback", prepared.isPlaying)
            assertFalse("hasStartedPlayback must stay false until user presses Play", prepared.hasStartedPlayback)
            assertTrue("Chapter sentences must be loaded ready for immediate Play", prepared.sentences.isNotEmpty())

            manager.togglePlayPause()
            val afterPlay = manager.state.value
            assertTrue("Tapping Play must mark hasStartedPlayback=true", afterPlay.hasStartedPlayback)
            assertTrue("Tapping Play must transition to isPlaying=true", afterPlay.isPlaying)

            manager.stop()
            val stopped = manager.state.value
            assertFalse(stopped.active)
            assertFalse(stopped.isPlaying)
            assertFalse(stopped.hasStartedPlayback)
        } finally {
            manager.release()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun readerChapterTitleStrip_isDraggableAndOpensListenPageWithValidAnchorBounds() {
        val palette = sampleLightPalettes().first()
        val book = BookEntry(
            id = "b_strip",
            title = "魔女之旅 第九卷",
            author = "白石定规",
            format = BookFormat.epub,
            bookDir = "/tmp/b_strip",
            sourcePath = "/tmp/b_strip/book.epub",
            importedAtMillis = 1000L,
            chapters = listOf(
                ReaderChapter(title = "第一章 巨人的厨房", href = "ch0.xhtml", filePath = "/tmp/b_strip/ch0.xhtml"),
            ),
        )
        var capturedAnchor: Rect? = null
        var openListenCalls = 0

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val tocInt = remember { MutableInteractionSource() }
            val aaInt = remember { MutableInteractionSource() }
            val centerInt = remember { MutableInteractionSource() }
            CompositionLocalProvider(LocalReadingStyle provides ReadingStyle()) {
                Box(modifier = Modifier.width(380.dp)) {
                    ReaderBottomDockBar(
                        book = book,
                        style = ReadingStyle(),
                        isPaperDark = false,
                        backdrop = backdrop,
                        effectiveGlassPalette = palette,
                        chapterTitle = "第一章 巨人的厨房",
                        progress = 0.12f,
                        tocIconColor = palette.text,
                        aaLabelColor = palette.text,
                        tocInteraction = tocInt,
                        tocPressed = false,
                        tocDragging = false,
                        onTocDraggingChanged = {},
                        aaInteraction = aaInt,
                        aaPressed = false,
                        aaDragging = false,
                        onAaDraggingChanged = {},
                        centerInteraction = centerInt,
                        centerPressed = false,
                        centerDragging = false,
                        onCenterDraggingChanged = {},
                        onTapToc = {},
                        onTapSettings = {},
                        ttsState = TtsPlaybackState(),
                        onOpenListenFromStrip = { rect ->
                            openListenCalls++
                            capturedAnchor = rect
                        },
                        audiobookEnabled = true,
                    )
                }
            }
        }

        // Dragging on the chapter strip must NOT falsely open the listen page
        composeRule.onNodeWithText("第一章 巨人的厨房").performTouchInput {
            down(center)
            moveBy(Offset(40f, -18f))
            moveBy(Offset(-30f, 12f))
            up()
        }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        assertEquals(0, openListenCalls)

        // Clicking the listen (headphones) button opens listen page with live anchor bounds
        composeRule.onNodeWithContentDescription("打开听书页").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, openListenCalls)
        assertNotNull("Listen morph must receive live capsule anchor bounds", capturedAnchor)
        assertTrue((capturedAnchor?.width ?: 0f) > 50f)
        assertTrue((capturedAnchor?.height ?: 0f) > 20f)
    }

    @Test
    fun readerChapterTitleStrip_hidesListenButtonByDefaultWhenAudiobookArchived() {
        val palette = sampleLightPalettes().first()
        val book = BookEntry(
            id = "b_strip_archived",
            title = "魔女之旅 第九卷",
            author = "白石定规",
            format = BookFormat.epub,
            bookDir = "/tmp/b_strip_archived",
            sourcePath = "/tmp/b_strip_archived/book.epub",
            importedAtMillis = 1000L,
            chapters = listOf(
                ReaderChapter(title = "第一章 巨人的厨房", href = "ch0.xhtml", filePath = "/tmp/b_strip_archived/ch0.xhtml"),
            ),
        )

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val tocInt = remember { MutableInteractionSource() }
            val aaInt = remember { MutableInteractionSource() }
            val centerInt = remember { MutableInteractionSource() }
            CompositionLocalProvider(LocalReadingStyle provides ReadingStyle()) {
                Box(modifier = Modifier.width(380.dp)) {
                    ReaderBottomDockBar(
                        book = book,
                        style = ReadingStyle(),
                        isPaperDark = false,
                        backdrop = backdrop,
                        effectiveGlassPalette = palette,
                        chapterTitle = "第一章 巨人的厨房",
                        progress = 0.12f,
                        tocIconColor = palette.text,
                        aaLabelColor = palette.text,
                        tocInteraction = tocInt,
                        tocPressed = false,
                        tocDragging = false,
                        onTocDraggingChanged = {},
                        aaInteraction = aaInt,
                        aaPressed = false,
                        aaDragging = false,
                        onAaDraggingChanged = {},
                        centerInteraction = centerInt,
                        centerPressed = false,
                        centerDragging = false,
                        onCenterDraggingChanged = {},
                        onTapToc = {},
                        onTapSettings = {},
                        ttsState = TtsPlaybackState(),
                    )
                }
            }
        }

        composeRule.onNodeWithText("第一章 巨人的厨房").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("打开听书页").assertCountEquals(0)
    }

    @Test
    fun audiobookFullScreenOverlay_morphsFromCapsuleAnchorAndNotifiesOnCollapseFinished() {
        val palette = darkAppPalettes[AppThemeId.wine]!!
        val book = BookEntry(
            id = "b_audio",
            title = "魔女之旅 第九卷",
            author = "白石定规",
            format = BookFormat.epub,
            bookDir = "/tmp/b_audio",
            sourcePath = "/tmp/b_audio/book.epub",
            importedAtMillis = 1000L,
            chapters = listOf(
                ReaderChapter(title = "第一章 巨人的厨房", href = "ch0.xhtml", filePath = "/tmp/b_audio/ch0.xhtml"),
            ),
        )
        var expanded by mutableStateOf(true)
        var minimizeCalls = 0
        var collapseFinishedCalls = 0

        composeRule.setContent {
            AudiobookPlayerFullScreenOverlay(
                visible = expanded,
                state = AudiobookPlaybackState(
                    active = true,
                    isPlaying = false,
                    hasStartedPlayback = false,
                    book = book,
                    chapterIndex = 0,
                    chapterCount = 1,
                    chapterTitle = "第一章 巨人的厨房",
                ),
                fallbackBook = book,
                palette = palette,
                anchorBoundsInRoot = Rect(40f, 820f, 372f, 874f),
                onCollapseMorphFinished = { collapseFinishedCalls++ },
                onMinimize = {
                    minimizeCalls++
                    expanded = false
                },
                onStopAndClose = {},
                onTogglePlayPause = {},
                onSkipSentence = {},
                onSkipChapter = {},
                onSeekSentence = {},
                onSetSpeechRate = {},
                onSetSleepTimer = { _, _ -> },
                onSelectVoice = {},
                onSetFollowHighlight = {},
            )
        }

        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("继续听书").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("收起播放器").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()

        assertEquals(1, minimizeCalls)
        assertEquals(1, collapseFinishedCalls)
    }

    // ==================== Skeptical Review Deep-Fix Regression Tests ====================

    @Test
    fun composeFixedPagePreview_preservesSpansQuoteCenteredImageAndOverflowWithPaginateParity() {
        val context = RuntimeEnvironment.getApplication()
        val baseStyle = ReadingStyle(fontSize = 16f, fontWeightValue = 400, lineHeight = 1.4f, paragraphSpacing = 6f, pageMargin = 20f)
        val density = 3f
        val contentW = 900
        val contentH = 600
        val textArgb = 0xFF1D1D1F.toInt()
        val accentArgb = 0xFF4C8BF5.toInt()

        val styledPara = "这是一段包含粗体、下划线与脚注①的测试段落，用于验证固定页面预览完整保留行内样式。"
        val fnIdx = styledPara.indexOf('①')
        val blocks = listOf(
            ReaderBlockItem(kind = "title", text = "第一章 测试排版"),
            ReaderBlockItem(
                kind = "paragraph",
                text = styledPara,
                inlineSpans = listOf(
                    com.squartor.reader.data.InlineStyleSpan(0, 6, com.squartor.reader.data.InlineStyleKind.BOLD),
                    com.squartor.reader.data.InlineStyleSpan(6, 10, com.squartor.reader.data.InlineStyleKind.UNDERLINE),
                    com.squartor.reader.data.InlineStyleSpan(
                        start = fnIdx,
                        end = fnIdx + 1,
                        kind = com.squartor.reader.data.InlineStyleKind.FOOTNOTE_REF,
                        noteLabel = "①",
                        noteContent = "测试脚注内容",
                    ),
                ),
            ),
            ReaderBlockItem(kind = "quote", text = "「这是一段引用文字，验证引用缩进与竖条完整保留。」"),
            ReaderBlockItem(kind = "paragraph", text = "第四段正文，用于检验放大段距后预览允许安全溢出屏幕下边界。"),
            ReaderBlockItem(kind = "paragraph", text = "第五段正文，继续向下排列而不触发底层整章重排。"),
            ReaderBlockItem(kind = "paragraph", text = "第六段正文，验证固定页快照全部元素顺序保留。"),
        )
        val paginated = NativeStaticLayoutPager.paginateChapter(
            context = context,
            chapterIndex = 0,
            chapterTitle = "第一章 测试排版",
            blocks = blocks,
            style = baseStyle,
            contentWidthPx = contentW,
            contentHeightPx = contentH,
            density = density,
            textColorArgb = textArgb,
            footnoteAccentArgb = accentArgb,
        )
        val snapshotPage = paginated.first()
        val enlargedStyle = baseStyle.copy(fontSize = 28f, fontWeightValue = 700, lineHeight = 2.4f, paragraphSpacing = 30f, pageMargin = 12f)
        val enlargedW = 948
        val referenceEnlarged = NativeStaticLayoutPager.paginateChapter(
            context = context,
            chapterIndex = 0,
            chapterTitle = "第一章 测试排版",
            blocks = blocks,
            style = enlargedStyle,
            contentWidthPx = enlargedW,
            contentHeightPx = contentH,
            density = density,
            textColorArgb = textArgb,
            footnoteAccentArgb = accentArgb,
        )
        val bodyPaint = NativeStaticLayoutPager.createBodyPaint(context, enlargedStyle, density, textArgb)
        val titlePaint = NativeStaticLayoutPager.createTitlePaint(context, enlargedStyle, density, textArgb)

        val previewPage = NativeStaticLayoutPager.composeFixedPagePreview(
            context = context,
            snapshotPage = snapshotPage,
            previewStyle = enlargedStyle,
            density = density,
            contentWidthPx = enlargedW,
            contentHeightPx = contentH,
            textColorArgb = textArgb,
            footnoteAccentArgb = accentArgb,
            isPaperDark = false,
            bodyPaint = bodyPaint,
            titlePaint = titlePaint,
        )

        val textSlices = previewPage.elements.filterIsInstance<PageElement.TextSlice>()
        val bodySlices = textSlices.filter { !it.isTitle }
        val refBodySlices = referenceEnlarged.first().elements.filterIsInstance<PageElement.TextSlice>().filter { !it.isTitle }
        assertTrue("Fixed page preview must retain body text slices", bodySlices.isNotEmpty())
        assertTrue(
            "Enlarged body preview must keep masterLayout built & cached outside Canvas draw",
            bodySlices.all { it.masterLayout != null },
        )
        assertEquals(
            "Non-quote body slice cachedWidthPx must match updated enlarged contentWidthPx",
            enlargedW,
            bodySlices.first { !it.isQuote }.cachedWidthPx,
        )
        val quoteSlice = bodySlices.firstOrNull { it.isQuote }
        assertNotNull("Quote slice must be preserved in fixed-page preview", quoteSlice)
        assertTrue("Quote inset must remain positive", (quoteSlice?.quoteInsetPx ?: 0f) > 10f)
        assertTrue(
            "Inline underline & replacement footnote spans must survive preview composition",
            (bodySlices.first().text as? android.text.Spanned)
                ?.getSpans(0, bodySlices.first().text.length, android.text.style.UnderlineSpan::class.java)
                ?.isNotEmpty() == true,
        )
        assertEquals(
            "Fixed page preview CJK justification state must match paginateChapter",
            refBodySlices.any { it.justifiedData != null },
            bodySlices.any { it.justifiedData != null },
        )
        val enlargedLastBottom = previewPage.elements.maxOf { it.yOffset + it.height }
        val baseLastBottom = snapshotPage.elements.maxOf { it.yOffset + it.height }
        assertTrue(
            "Enlarged style must vertically expand fixed-page snapshot ($enlargedLastBottom > $baseLastBottom)",
            enlargedLastBottom > baseLastBottom,
        )

        // Single tall image page must remain vertically centered rather than slammed to top (yOffset == 0)
        val tallImagePage = ComposedPage(
            chapterIndex = 0,
            chapterTitle = "插图页",
            pageIndex = 0,
            totalPagesInChapter = 1,
            elements = listOf(
                PageElement.ImageSlice(
                    imageSrc = "cover_test_centered.jpg",
                    yOffset = 200f,
                    height = 1200f,
                ),
            ),
            plainSnippet = "",
        )
        val previewImagePage = NativeStaticLayoutPager.composeFixedPagePreview(
            context = context,
            snapshotPage = tallImagePage,
            previewStyle = enlargedStyle,
            density = density,
            contentWidthPx = contentW,
            contentHeightPx = 1600,
            textColorArgb = textArgb,
            footnoteAccentArgb = accentArgb,
            isPaperDark = false,
            bodyPaint = bodyPaint,
            titlePaint = titlePaint,
        )
        val previewImg = previewImagePage.elements.single() as PageElement.ImageSlice
        assertTrue(
            "Centered single-image page must preserve centered yOffset > 0f, got ${previewImg.yOffset}",
            previewImg.yOffset > 0f,
        )
    }

    @Test
    fun readerSettingsPanel_rapidSequentialSliderDragsPreserveFirstCommitBeforeEffectiveStyleUpdates() {
        val palette = sampleLightPalettes().first()
        val paper = readerPalettes[ReaderBackgroundId.paper]!!
        val initialStyle = ReadingStyle(fontSize = 18f, fontWeightValue = 400)
        val globalCommittedStyles = mutableListOf<ReadingStyle>()

        // Intentionally hold effectiveStyle at initialStyle between rapid sequential drags
        // to simulate the 1-2 frame async StateFlow propagation delay from AppViewModel.
        composeRule.setContent {
            val styleState = initialStyle
            val glass = ReaderGlassColors.from(
                appPalette = palette,
                readerPaper = paper,
                overlayOpacity = styleState.readerOverlayOpacity,
            )
            CompositionLocalProvider(LocalReadingStyle provides styleState) {
                Box(modifier = Modifier.width(352.dp)) {
                    ReaderSettingsFloatingPanel(
                        bookTitle = "魔女之旅 第九卷",
                        globalStyle = styleState,
                        effectiveStyle = styleState,
                        bookOverride = null,
                        palette = palette,
                        themeSwatchColor = paper.background,
                        glass = glass,
                        onClosePanel = {},
                        onUpdateGlobalStyle = { globalCommittedStyles += it },
                    )
                }
            }
        }

        val density = composeRule.density

        // Drag #1: Font Size rightward
        val fsBounds = composeRule.onNodeWithContentDescription("字号滑块").getUnclippedBoundsInRoot()
        val fsMidX = with(density) { ((fsBounds.left + fsBounds.right) * 0.5f).toPx() }
        val fsMidY = with(density) { ((fsBounds.top + fsBounds.bottom) * 0.5f).toPx() }
        composeRule.onRoot().performTouchInput {
            down(Offset(fsMidX, fsMidY))
            moveBy(Offset(32f, 0f))
            moveBy(Offset(32f, 0f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, globalCommittedStyles.size)
        val afterFontSize = globalCommittedStyles.last().fontSize
        assertTrue("First drag must increase fontSize above 18f, got $afterFontSize", afterFontSize > 18f)

        // Drill into 「版式精调」 subpage and drag #2 immediately on Font Weight BEFORE effectiveStyle reflects Drag #1
        composeRule.onNodeWithContentDescription("版式精调").performClick()
        composeRule.waitForIdle()
        val fwBounds = composeRule.onNodeWithContentDescription("字重滑块").getUnclippedBoundsInRoot()
        val fwMidX = with(density) { ((fwBounds.left + fwBounds.right) * 0.5f).toPx() }
        val fwMidY = with(density) { ((fwBounds.top + fwBounds.bottom) * 0.5f).toPx() }
        composeRule.onRoot().performTouchInput {
            down(Offset(fwMidX, fwMidY))
            moveBy(Offset(36f, 0f))
            moveBy(Offset(36f, 0f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(2, globalCommittedStyles.size)
        val secondCommit = globalCommittedStyles.last()
        assertEquals(
            "Second rapid drag must preserve first drag's committed fontSize ($afterFontSize) instead of reverting to stale 18f",
            afterFontSize,
            secondCommit.fontSize,
            0.001f,
        )
        assertTrue(
            "Second rapid drag must also apply fontWeightValue increase, got ${secondCommit.fontWeightValue}",
            secondCommit.fontWeightValue > 400,
        )

        // Return from 「版式精调」 back to Home, then open 「文本与交互」 to verify drill-down navigation
        composeRule.onNodeWithContentDescription("返回阅读版式主页").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("文本与交互").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("双语日文").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("仅译文").performClick()
        composeRule.waitForIdle()
        assertEquals(
            com.squartor.reader.model.JapaneseTextDisplayMode.hide,
            globalCommittedStyles.last().japaneseTextDisplayMode,
        )
    }
}
