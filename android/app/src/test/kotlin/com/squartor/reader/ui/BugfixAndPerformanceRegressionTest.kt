package com.squartor.reader.ui

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.text.TextPaint
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.squartor.reader.data.AudiobookPlaybackState
import com.squartor.reader.data.AudiobookPlayerManager
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.data.TxtStreamEngine
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.model.darkAppPalettes
import com.squartor.reader.model.readerPalettes
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.Ios27PrecisionSlider
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.computeWaterfallColorWashPalette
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
import com.squartor.reader.ui.reader.ReaderScreen
import com.squartor.reader.ui.reader.ReaderSettingsFloatingPanel
import com.squartor.reader.ui.reader.ReaderTypographyDragDraft
import com.squartor.reader.ui.reader.SelectionPanelMode
import com.squartor.reader.ui.reader.StaticLayoutPageCanvas
import com.squartor.reader.ui.reader.VITRO_TINT_ALPHA_MULTIPLIER
import com.squartor.reader.ui.reader.computeReaderOverlayTargetOpacity
import com.squartor.reader.ui.reader.computeSelectionPopupPlaceAbove
import com.squartor.reader.ui.reader.estimateSelectionPanelMaxHeightDp
import com.squartor.reader.ui.reader.resolveReaderSheetOpacityMix
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.io.File
import kotlin.math.abs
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
            val expected = lerpColor(palette.accentText, Color.Black, 0.18f)
            val actual = ios27TopBarIndicatorDotColor(palette)
            assertEquals("Light mode indicator dot must match theme accent formula", expected, actual)
            assertTrue(actual.alpha >= 0.99f)
        }
        for (palette in darkAppPalettes.values) {
            val expected = lerpColor(palette.accentText, Color.White, 0.10f)
            val actual = ios27TopBarIndicatorDotColor(palette)
            assertEquals("Dark mode indicator dot must match theme accent formula", expected, actual)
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

        val minusBounds = composeRule.onNodeWithContentDescription("减少字号").getUnclippedBoundsInRoot()
        val plusBounds = composeRule.onNodeWithContentDescription("增加字号").getUnclippedBoundsInRoot()
        val density = composeRule.density
        val midX = with(density) { ((minusBounds.right + plusBounds.left) * 0.5f).toPx() }
        val midY = with(density) { ((minusBounds.top + minusBounds.bottom) * 0.5f).toPx() }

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
        val fsMinus = composeRule.onNodeWithContentDescription("减少字号").getUnclippedBoundsInRoot()
        val fsPlus = composeRule.onNodeWithContentDescription("增加字号").getUnclippedBoundsInRoot()
        val fsMidX = with(density) { ((fsMinus.right + fsPlus.left) * 0.5f).toPx() }
        val fsMidY = with(density) { ((fsMinus.top + fsMinus.bottom) * 0.5f).toPx() }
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
        val fwMinus = composeRule.onNodeWithContentDescription("减少字重").getUnclippedBoundsInRoot()
        val fwPlus = composeRule.onNodeWithContentDescription("增加字重").getUnclippedBoundsInRoot()
        val fwMidX = with(density) { ((fwMinus.right + fwPlus.left) * 0.5f).toPx() }
        val fwMidY = with(density) { ((fwMinus.top + fwMinus.bottom) * 0.5f).toPx() }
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
        composeRule.onNodeWithContentDescription("双语日文：仅译文").performClick()
        composeRule.waitForIdle()
        assertEquals(
            com.squartor.reader.model.JapaneseTextDisplayMode.hide,
            globalCommittedStyles.last().japaneseTextDisplayMode,
        )
    }

    @Test
    fun precisionSlider_unmountingMidDragStillFiresOnFinishedInFinally() {
        val palette = sampleLightPalettes().first()
        var dragStarted = 0
        var finishedCount = 0
        var mounted by mutableStateOf(true)

        composeRule.setContent {
            var sliderVal by remember { mutableStateOf(18f) }
            Box(modifier = Modifier.width(320.dp)) {
                if (mounted) {
                    Ios27PrecisionSlider(
                        value = sliderVal,
                        onValueChange = { sliderVal = it },
                        onValueChangeFinished = { finishedCount++ },
                        palette = palette,
                        valueRange = 14f..32f,
                        accentColor = palette.accentText,
                        step = 1f,
                        continuousWhileDragging = true,
                        onDragStart = { dragStarted++ },
                        isDarkOverride = false,
                        modifier = Modifier.testTag("cancelSlider"),
                    )
                }
            }
        }

        // Start dragging without lifting pointer, then unmount (cancels pointerInput coroutine mid-drag)
        composeRule.onNodeWithTag("cancelSlider").performTouchInput {
            down(center)
            moveBy(Offset(24f, 0f))
        }
        composeRule.waitForIdle()
        assertEquals(1, dragStarted)
        assertEquals(0, finishedCount)

        mounted = false
        composeRule.waitForIdle()
        assertEquals(
            "Cancelling/unmounting mid-drag must still invoke onValueChangeFinished so drag state never wedges",
            1,
            finishedCount,
        )
    }

    @Test
    fun audiobookPlayerManager_pausedPrepareKeepsStripInactiveHandlesPlayDuringLoadAndSkipsEmptyFrontMatter() {
        val context = RuntimeEnvironment.getApplication()
        val tempDir = File(context.cacheDir, "audiobook_deep_${System.nanoTime()}").apply { mkdirs() }
        val txtFile = File(tempDir, "multi.txt")
        val ch0 = "   \n"
        val ch1 = "\n\n"
        val ch2 = "第三章 真正正文开始。这是一段可朗读的完整句子！"
        val fullBytes = (ch0 + ch1 + ch2).toByteArray()
        txtFile.writeBytes(fullBytes)
        val b0 = ch0.toByteArray().size
        val b1 = ch1.toByteArray().size
        val b2 = ch2.toByteArray().size
        val book = BookEntry(
            id = "book_front_matter",
            title = "插画封面测试书",
            author = "测试作者",
            format = BookFormat.txt,
            bookDir = tempDir.absolutePath,
            sourcePath = txtFile.absolutePath,
            importedAtMillis = 1000L,
            chapters = listOf(
                ReaderChapter(title = "封面", href = "c0", filePath = txtFile.absolutePath, anchor = "0:$b0"),
                ReaderChapter(title = "彩插", href = "c1", filePath = txtFile.absolutePath, anchor = "$b0:${b0 + b1}"),
                ReaderChapter(title = "第三章", href = "c2", filePath = txtFile.absolutePath, anchor = "${b0 + b1}:${b0 + b1 + b2}"),
            ),
        )

        val manager = AudiobookPlayerManager(context)
        try {
            // 1. Open on empty chapter 0 with autoPlay=false: must skip BOTH empty front-matter chapters
            //    and land paused on chapter 2 while keeping bottom capsule TTS state inactive!
            manager.startBook(book = book, chapterIndex = 0, autoPlay = false)
            val deadline1 = System.currentTimeMillis() + 3000L
            while (System.currentTimeMillis() < deadline1 && (manager.state.value.isLoading || manager.state.value.sentences.isEmpty())) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(20L)
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val prepared = manager.state.value
            assertEquals("Multi-chapter empty front-matter must skip to ch2 even when autoPlay=false", 2, prepared.chapterIndex)
            assertFalse("Must stay paused when autoPlay=false", prepared.isPlaying)
            assertFalse("hasStartedPlayback must stay false", prepared.hasStartedPlayback)
            assertFalse(
                "Reader bottom capsule must NOT flip into active TTS mode before user presses Play",
                prepared.toTtsPlaybackStateFor(book.id).active,
            )

            // 2. Pressing Play marks hasStartedPlayback=true and exposes active TTS controls on bottom capsule
            manager.play()
            val playing = manager.state.value
            assertTrue(playing.isPlaying)
            assertTrue(playing.hasStartedPlayback)
            assertTrue(playing.toTtsPlaybackStateFor(book.id).active)

            // 3. Pausing AFTER playback started keeps bottom capsule active (mini controls)
            manager.pause()
            val pausedAfterPlay = manager.state.value
            assertFalse(pausedAfterPlay.isPlaying)
            assertTrue(pausedAfterPlay.hasStartedPlayback)
            assertTrue(pausedAfterPlay.toTtsPlaybackStateFor(book.id).active)

            // 4. Tapping Play while isLoading=true (immediately after startBook(autoPlay=false)) must auto-start once loaded
            manager.stop()
            manager.startBook(book = book, chapterIndex = 2, autoPlay = false)
            assertTrue(manager.state.value.isLoading)
            manager.togglePlayPause() // user tapped Play while chapter is still loading
            val deadline2 = System.currentTimeMillis() + 3000L
            while (System.currentTimeMillis() < deadline2 && manager.state.value.isLoading) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(20L)
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            assertTrue("Tapping Play during isLoading must start playback once chapter loads", manager.state.value.isPlaying)
            assertTrue(manager.state.value.hasStartedPlayback)
        } finally {
            manager.release()
            tempDir.deleteRecursively()
        }
    }

    // ==================== Item 6 (Round 2): Pre-baked Waterfall LUT, Zero-FBO Image Pages & Reader Chrome Sync ====================

    @Test
    fun waterfallGradientMapLut_matchesAgslFormulaWithinOneLsbAcrossAllLumaAndThemes() {
        val palettes = sampleLightPalettes() + darkAppPalettes.values.take(3)
        val filters = listOf(LightWaterfallFilter.duotone, LightWaterfallFilter.tritone)

        for (palette in palettes) {
            val wash = computeWaterfallColorWashPalette(palette.primary, palette.isLight)
            for (filter in filters) {
                val (cS, cM, cH, midPos) = if (filter == LightWaterfallFilter.duotone) {
                    arrayOf(wash.duotoneShadow, wash.duotoneMid, wash.duotoneHighlight, 0.54f)
                } else {
                    arrayOf(wash.tritoneShadow, wash.tritoneMid, wash.tritoneHighlight, 0.46f)
                }
                val sCol = cS as Color
                val mCol = cM as Color
                val hCol = cH as Color
                val mPos = midPos as Float
                val lut = CoverAssetCache.buildWaterfallGradientMapLut(sCol, mCol, hCol, mPos)
                assertEquals(256, lut.size)

                // Compare every 0..255 luma entry against exact WATERFALL_GRADIENT_MAP_AGSL math
                for (i in 0..255) {
                    val rawLuma = i / 255f
                    val agslLuma = ((rawLuma - 0.5f) * 1.04f + 0.5f).coerceIn(0f, 1f)
                    val t = if (agslLuma < mPos) agslLuma / mPos.coerceAtLeast(0.01f) else (agslLuma - mPos) / (1f - mPos).coerceAtLeast(0.01f)
                    val a = if (agslLuma < mPos) sCol else mCol
                    val b = if (agslLuma < mPos) mCol else hCol
                    val expR = ((a.red + (b.red - a.red) * t) * 255f + 0.5f).toInt().coerceIn(0, 255)
                    val expG = ((a.green + (b.green - a.green) * t) * 255f + 0.5f).toInt().coerceIn(0, 255)
                    val expB = ((a.blue + (b.blue - a.blue) * t) * 255f + 0.5f).toInt().coerceIn(0, 255)

                    val actual = lut[i]
                    val actR = (actual ushr 16) and 0xFF
                    val actG = (actual ushr 8) and 0xFF
                    val actB = actual and 0xFF
                    assertTrue(
                        "LUT R mismatch at luma=$i (${palette.id}, $filter): exp=$expR act=$actR",
                        abs(expR - actR) <= 1,
                    )
                    assertTrue(
                        "LUT G mismatch at luma=$i (${palette.id}, $filter): exp=$expG act=$actG",
                        abs(expG - actG) <= 1,
                    )
                    assertTrue(
                        "LUT B mismatch at luma=$i (${palette.id}, $filter): exp=$expB act=$actB",
                        abs(expB - actB) <= 1,
                    )
                }

                // Test bitmap pixel transform: transparent corner, neutral 0xFF808080, black, white, semi-transparent AA edge
                val src = Bitmap.createBitmap(5, 1, Bitmap.Config.ARGB_8888)
                src.setPixels(
                    intArrayOf(
                        0x00123456, // transparent corner
                        0xFF808080.toInt(), // neutral grey backdrop
                        0xFF000000.toInt(), // pure black
                        0xFFFFFFFF.toInt(), // pure white
                        0x80C06030.toInt(), // semi-transparent AA border
                    ),
                    0,
                    5,
                    0,
                    0,
                    5,
                    1,
                )
                val dst = CoverAssetCache.applyWaterfallGradientMapLutToBitmap(src, lut)
                try {
                    assertTrue("Baked gradient tile must enable mipmaps for tilted downscaling", dst.hasMipMap())
                    val out = IntArray(5)
                    dst.getPixels(out, 0, 5, 0, 0, 5, 1)
                    assertEquals("Transparent pixel must remain fully transparent", 0, out[0] ushr 24)
                    assertEquals(
                        "Neutral grey 0xFF808080 must match lut[128] exactly",
                        0xFF000000.toInt() or lut[128],
                        out[1],
                    )
                    assertEquals("Pure black must map to lut[0]", 0xFF000000.toInt() or lut[0], out[2])
                    assertEquals("Pure white must map to lut[255]", 0xFF000000.toInt() or lut[255], out[3])
                    val aaAlpha = (out[4] ushr 24) and 0xFF
                    assertTrue("Semi-transparent AA pixel must preserve alpha ~128, got $aaAlpha", abs(aaAlpha - 128) <= 1)
                } finally {
                    src.recycle()
                    dst.recycle()
                }
            }
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun drawDiagonalCoverWaterfallToCanvas_handlesAllFiltersEmptyBooksAndEdgeDimensionsSafely() {
        val lightPalette = sampleLightPalettes().first()
        val darkPalette = darkAppPalettes.values.first()
        val bmp = Bitmap.createBitmap(120, 200, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        try {
            // 1. Zero / tiny dimensions must never throw
            CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                canvas = canvas,
                w = 0f,
                h = 0f,
                bookIds = emptyList(),
                flowTimeSeconds = 0f,
                isLight = true,
                bgColor = lightPalette.background,
                washSeedColor = lightPalette.primary,
                filterMode = LightWaterfallFilter.duotone,
                useAgslGradientMap = true,
                skipScrimOverlay = true,
            )
            CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                canvas = canvas,
                w = 1f,
                h = 1f,
                bookIds = listOf("nonexistent_book"),
                flowTimeSeconds = 1.5f,
                isLight = false,
                bgColor = darkPalette.background,
                washSeedColor = darkPalette.primary,
                filterMode = LightWaterfallFilter.tritone,
                useAgslGradientMap = true,
                skipScrimOverlay = true,
            )

            // 2. Duotone LUT with skipFullClear=false must paint neutral LUT[128] in top 0..0.675h and bgColor below
            val wash = computeWaterfallColorWashPalette(lightPalette.primary, true)
            val expectedLut = CoverAssetCache.buildWaterfallGradientMapLut(
                wash.duotoneShadow,
                wash.duotoneMid,
                wash.duotoneHighlight,
                0.54f,
            )
            CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                canvas = canvas,
                w = 120f,
                h = 200f,
                bookIds = emptyList(),
                flowTimeSeconds = 3.2f,
                isLight = true,
                bgColor = lightPalette.background,
                skipFullClear = false,
                washSeedColor = lightPalette.primary,
                filterMode = LightWaterfallFilter.duotone,
                useAgslGradientMap = true,
                skipScrimOverlay = true,
            )
            assertEquals(
                "Top waterfall gap must equal pre-baked neutral LUT[128]",
                0xFF000000.toInt() or expectedLut[128],
                bmp.getPixel(60, 40),
            )
            assertEquals(
                "Below waterfallBottomY (0.675h) must clear to palette.background when skipFullClear=false",
                lightPalette.background.toArgb(),
                bmp.getPixel(60, 180),
            )

            // 3. Exercise every LightWaterfallFilter in both Light & Dark modes
            for (palette in listOf(lightPalette, darkPalette)) {
                for (filter in LightWaterfallFilter.entries) {
                    CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                        canvas = canvas,
                        w = 120f,
                        h = 200f,
                        bookIds = listOf("missing_1", "missing_2"),
                        flowTimeSeconds = 12.4f,
                        isLight = palette.isLight,
                        bgColor = palette.background,
                        skipFullClear = true,
                        washSeedColor = palette.primary,
                        filterMode = filter,
                        useAgslGradientMap = filter == LightWaterfallFilter.duotone || filter == LightWaterfallFilter.tritone,
                        skipScrimOverlay = true,
                    )
                }
            }
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun staticLayoutPageCanvas_rendersImageOnlyEmptyAndTextPagesWithoutCrashing() {
        val style = ReadingStyle(fontSize = 18f)
        val bodyPaint = TextPaint().apply { textSize = 54f }
        val titlePaint = TextPaint().apply { textSize = 68f }

        val imageOnlyPage = ComposedPage(
            chapterIndex = 0,
            chapterTitle = "彩插",
            pageIndex = 0,
            totalPagesInChapter = 2,
            elements = listOf(
                PageElement.ImageSlice(
                    imageSrc = "manga_page_001.jpg",
                    yOffset = 80f,
                    height = 960f,
                ),
            ),
            plainSnippet = "",
        )
        val emptyPage = ComposedPage(
            chapterIndex = 0,
            chapterTitle = "空白页",
            pageIndex = 1,
            totalPagesInChapter = 2,
            elements = emptyList(),
            plainSnippet = "",
        )
        val textPage = ComposedPage(
            chapterIndex = 1,
            chapterTitle = "第一章",
            pageIndex = 0,
            totalPagesInChapter = 1,
            elements = listOf(
                PageElement.TextSlice(
                    text = "正文第一段测试内容，用于验证从纯图页切换回文字页时文本层正常恢复。",
                    isTitle = false,
                    yOffset = 0f,
                    height = 120f,
                    startCharOffset = 0,
                    endCharOffset = 34,
                ),
            ),
            plainSnippet = "正文第一段测试内容",
            startCharOffset = 0,
            endCharOffset = 34,
        )

        var activePage by mutableStateOf(imageOnlyPage)
        composeRule.setContent {
            Box(modifier = Modifier.size(390.dp, 844.dp)) {
                StaticLayoutPageCanvas(
                    page = activePage,
                    style = style,
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                    mutedColor = Color.Gray,
                    horizontalMarginPx = 48,
                    topMarginPx = 64,
                    contentWidthPx = 900,
                    loadImageBytes = { null },
                    onImageTapRootX = {},
                    onImageLongPress = { _, _ -> },
                    cacheTextLayer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()

        // Switch image-only -> empty -> text+cached layer -> image-only
        activePage = emptyPage
        composeRule.waitForIdle()

        activePage = textPage
        composeRule.waitForIdle()

        activePage = imageOnlyPage
        composeRule.waitForIdle()
    }

    private fun verifyFullscreenChapterFlipSyncsFreshHudOnReopen(flowMode: ReadingFlowMode) {
        val sampleBook = BookEntry(
            id = "reader_chrome_sync_${flowMode.name}",
            title = "性能回归测试集",
            author = "测试作者",
            format = BookFormat.epub,
            bookDir = "",
            sourcePath = "",
            importedAtMillis = 1000L,
            chapters = listOf(
                ReaderChapter(title = "第一章 初见", href = "ch1.xhtml", filePath = ""),
                ReaderChapter(title = "第二章 重逢", href = "ch2.xhtml", filePath = ""),
            ),
        )
        val palette = darkAppPalettes[AppThemeId.blue]!!
        val style = ReadingStyle(appTheme = AppThemeId.blue, readingFlow = flowMode, fontSize = 20f)
        val reportedChapters = mutableListOf<Int>()

        composeRule.setContent {
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides style,
            ) {
                Box(modifier = Modifier.size(390.dp, 844.dp)) {
                    ReaderScreen(
                        book = sampleBook,
                        style = style,
                        palette = palette,
                        loadChapterBlocks = { _, chIdx ->
                            listOf(
                                ReaderBlockItem(kind = "h1", text = if (chIdx == 0) "第一章 初见" else "第二章 重逢"),
                                ReaderBlockItem(kind = "p", text = "第${chIdx + 1}章短正文，保证单页即可翻入下一章。"),
                            )
                        },
                        loadImageBytes = { null },
                        onProgressChanged = { ch, _, _, _ ->
                            reportedChapters += ch
                        },
                        onUpdateStyle = {},
                        onToggleBookmark = {},
                        onRemoveBookmark = {},
                        onSaveImageToGallery = { _, _ -> },
                        onBack = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.mainClock.advanceTimeBy(50L)
            reportedChapters.any { it == 0 }
        }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()

        // Cross from Chapter 0 -> Chapter 1 in fullscreen while HUD is hidden (ReaderChromeDisplaySnapshot frozen)
        composeRule.onRoot().performTouchInput {
            if (flowMode == ReadingFlowMode.curl) {
                click(Offset(width * 0.88f, height * 0.50f))
            } else {
                swipeLeft(startX = width * 0.85f, endX = width * 0.15f, durationMillis = 180L)
            }
        }
        composeRule.mainClock.advanceTimeBy(700L)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.mainClock.advanceTimeBy(50L)
            reportedChapters.any { it == 1 }
        }
        composeRule.waitForIdle()

        // Open HUD via center tap: Chrome must immediately display fresh "第二章 重逢" instead of stale "第一章 初见"
        composeRule.onRoot().performTouchInput { click(center) }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("第二章 重逢").assertIsDisplayed()
        assertTrue(
            "Deferred onProgressChanged must report chapter 1 after crossing chapters in $flowMode mode, got $reportedChapters",
            reportedChapters.any { it == 1 },
        )
    }

    @Test
    fun readerScreen_slideMode_fullscreenChapterFlipSyncsFreshHudOnReopen() {
        verifyFullscreenChapterFlipSyncsFreshHudOnReopen(ReadingFlowMode.slide)
    }

    @Test
    fun readerScreen_curlMode_fullscreenChapterFlipSyncsFreshHudOnReopen() {
        verifyFullscreenChapterFlipSyncsFreshHudOnReopen(ReadingFlowMode.curl)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun waterfallGradientTileCache_invalidatesOnCoverChangeAndRetainsLightDarkPair() {
        val context = RuntimeEnvironment.getApplication()
        val tempDir = File(context.cacheDir, "wf_grad_test_${System.nanoTime()}").apply { mkdirs() }
        val coverWhite = File(tempDir, "cover_white.png")
        val coverBlack = File(tempDir, "cover_black.png")
        val bWhite = Bitmap.createBitmap(64, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFFFFFF.toInt()) }
        val bBlack = Bitmap.createBitmap(64, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF000000.toInt()) }
        coverWhite.outputStream().use { bWhite.compress(Bitmap.CompressFormat.PNG, 100, it) }
        coverBlack.outputStream().use { bBlack.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bWhite.recycle()
        bBlack.recycle()

        val lightPalette = sampleLightPalettes().first()
        val darkPalette = darkAppPalettes.values.first()
        val canvasBmp1 = Bitmap.createBitmap(180, 320, Bitmap.Config.ARGB_8888)
        val canvasBmp2 = Bitmap.createBitmap(180, 320, Bitmap.Config.ARGB_8888)
        fun runSuspendingPumpingMainLooper(block: suspend () -> Unit) {
            val done = java.util.concurrent.CountDownLatch(1)
            val err = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
            val thread = Thread {
                try {
                    kotlinx.coroutines.runBlocking { block() }
                } catch (t: Throwable) {
                    err.set(t)
                } finally {
                    done.countDown()
                }
            }
            thread.start()
            val deadline = System.currentTimeMillis() + 8000L
            while (done.count > 0 && System.currentTimeMillis() < deadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(10L)
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            assertEquals("Async cache operation timed out", 0L, done.count)
            err.get()?.let { throw it }
        }

        try {
            val bookId = "wf_cover_swap_${System.nanoTime()}"
            val bookWhite = BookEntry(
                id = bookId,
                title = "白封测试",
                author = "测试",
                format = BookFormat.epub,
                bookDir = tempDir.absolutePath,
                sourcePath = "",
                coverPath = coverWhite.absolutePath,
                importedAtMillis = 1000L,
                chapters = emptyList(),
            )
            runSuspendingPumpingMainLooper {
                CoverAssetCache.setActiveWaterfallGradientTarget(
                    washSeedColor = lightPalette.primary,
                    filterMode = LightWaterfallFilter.duotone,
                    isLight = true,
                )
                CoverAssetCache.ensureLoaded(bookWhite)
                CoverAssetCache.prewarmWaterfallGradientTiles(
                    bookIds = listOf(bookId),
                    washSeedColor = lightPalette.primary,
                    filterMode = LightWaterfallFilter.duotone,
                    isLight = true,
                )
                CoverAssetCache.prewarmWaterfallGradientTiles(
                    bookIds = listOf(bookId),
                    washSeedColor = darkPalette.primary,
                    filterMode = LightWaterfallFilter.tritone,
                    isLight = false,
                )
            }
            CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                canvas = AndroidCanvas(canvasBmp1),
                w = 180f,
                h = 320f,
                bookIds = listOf(bookId),
                flowTimeSeconds = 0f,
                isLight = true,
                bgColor = lightPalette.background,
                skipFullClear = false,
                washSeedColor = lightPalette.primary,
                filterMode = LightWaterfallFilter.duotone,
                useAgslGradientMap = true,
                skipScrimOverlay = true,
            )

            // Replace cover with pure black image -> gradient tile cache must invalidate cleanly (no stale white tile!)
            val bookBlack = bookWhite.copy(coverPath = coverBlack.absolutePath)
            runSuspendingPumpingMainLooper {
                CoverAssetCache.ensureLoaded(bookBlack)
            }
            CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                canvas = AndroidCanvas(canvasBmp2),
                w = 180f,
                h = 320f,
                bookIds = listOf(bookId),
                flowTimeSeconds = 0f,
                isLight = true,
                bgColor = lightPalette.background,
                skipFullClear = false,
                washSeedColor = lightPalette.primary,
                filterMode = LightWaterfallFilter.duotone,
                useAgslGradientMap = true,
                skipScrimOverlay = true,
            )

            var differingPixels = 0
            for (y in 0 until 160 step 4) {
                for (x in 0 until 180 step 4) {
                    if (canvasBmp1.getPixel(x, y) != canvasBmp2.getPixel(x, y)) {
                        differingPixels++
                    }
                }
            }
            assertTrue(
                "Replacing book cover must invalidate waterfall gradient tile cache and produce visibly different pixels, got diff=$differingPixels",
                differingPixels > 20,
            )
        } finally {
            canvasBmp1.recycle()
            canvasBmp2.recycle()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun staticLayoutPageCanvas_interactionsEnabledProviderBlocksMidCurlTapConsumptionAndRestoresAfterSettle() {
        val context = RuntimeEnvironment.getApplication()
        val style = ReadingStyle(fontSize = 20f)
        val bodyPaint = NativeStaticLayoutPager.createBodyPaint(context, style, density = 1f, textColorArgb = 0xFF000000.toInt())
        val titlePaint = NativeStaticLayoutPager.createTitlePaint(context, style, density = 1f, textColorArgb = 0xFF000000.toInt())
        val sampleText = "这是一段用于验证仿真翻页期间手势门控的正文标注段落，确保翻页中途绝不误吞点击或触发震动。"
        val pages = NativeStaticLayoutPager.paginateChapter(
            context = context,
            chapterIndex = 0,
            chapterTitle = "第一章",
            blocks = listOf(ReaderBlockItem(kind = "p", text = sampleText)),
            style = style,
            contentWidthPx = 310,
            contentHeightPx = 700,
            density = 1f,
            textColorArgb = 0xFF000000.toInt(),
        )
        assertTrue("Expected at least 1 paginated page", pages.isNotEmpty())
        val page = pages.first()
        val horizontalMarginPx = 40
        val topMarginPx = 60
        val annotation = ReaderAnnotation(
            id = "ann_1",
            bookId = "book_curl_gate",
            chapterIndex = 0,
            startCharOffset = page.startCharOffset,
            endCharOffset = page.endCharOffset.coerceAtLeast(page.startCharOffset + 4),
            quoteText = sampleText,
            style = AnnotationStyle.highlight,
            colorArgb = 0xFFFFD54F.toInt(),
            createdAtMillis = 1000L,
            updatedAtMillis = 1000L,
        )
        val resolvedRects = NativeStaticLayoutPager.resolveCharRangeRects(
            page = page,
            startOffset = annotation.startCharOffset,
            endOffset = annotation.endCharOffset,
            horizontalMarginPx = horizontalMarginPx.toFloat(),
            topMarginPx = topMarginPx.toFloat(),
            bodyPaint = bodyPaint,
            titlePaint = titlePaint,
        )
        assertTrue("Expected non-empty annotation rects", resolvedRects.isNotEmpty())
        val tapTarget = resolvedRects.first().center

        var interactionsEnabled by mutableStateOf(false)
        var annotationTaps = 0
        var parentTaps = 0

        composeRule.setContent {
            Box(
                modifier = Modifier
                    .size(390.dp, 844.dp)
                    .testTag("curlGateParent")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { parentTaps++ },
            ) {
                StaticLayoutPageCanvas(
                    page = page,
                    style = style,
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                    mutedColor = Color.Gray,
                    horizontalMarginPx = horizontalMarginPx,
                    topMarginPx = topMarginPx,
                    contentWidthPx = 310,
                    loadImageBytes = { null },
                    onImageTapRootX = {},
                    onImageLongPress = { _, _ -> },
                    pageAnnotations = listOf(annotation),
                    onTapAnnotation = { _, _ -> annotationTaps++ },
                    interactionsEnabledProvider = { interactionsEnabled },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()

        // 1. While interactionsEnabled == false (mid-curl), tapping directly over the annotated text must NOT fire
        //    onTapAnnotation and must NOT consume the tap from the parent container.
        composeRule.onNodeWithTag("curlGateParent").performTouchInput {
            click(tapTarget)
        }
        composeRule.waitForIdle()
        assertEquals("Mid-curl tap must not trigger annotation tap", 0, annotationTaps)
        assertEquals("Mid-curl tap must pass through unconsumed to parent", 1, parentTaps)

        // 2. Once curl settles (interactionsEnabled == true), the exact same mounted PointerInputModifierNode
        //    must immediately handle and consume annotation taps cleanly.
        interactionsEnabled = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("curlGateParent").performTouchInput {
            click(tapTarget)
        }
        composeRule.waitForIdle()
        assertEquals("Post-settle tap must trigger annotation tap immediately", 1, annotationTaps)
        assertEquals("Post-settle annotation tap must be consumed and not leak to parent", 1, parentTaps)
    }

    @Test
    fun readerScreen_recapCard_preservesSnippetAndAnnotationsAcrossFadeOutAndSkipsStaleJumpProgress() {
        val fourDaysAgo = System.currentTimeMillis() - 4L * 24L * 60L * 60L * 1000L
        val sampleBook = BookEntry(
            id = "reader_recap_and_jump_test",
            title = "前情提要测试书",
            author = "测试作者",
            format = BookFormat.epub,
            bookDir = "",
            sourcePath = "",
            currentChapterIndex = 1,
            currentPage = 0,
            lastReadAtMillis = fourDaysAgo,
            importedAtMillis = fourDaysAgo,
            chapters = listOf(
                ReaderChapter(title = "第一章 序幕", href = "ch1.xhtml", filePath = ""),
                ReaderChapter(title = "第二章 归来", href = "ch2.xhtml", filePath = ""),
            ),
        )
        val recentAnnotation = ReaderAnnotation(
            id = "recap_ann_1",
            bookId = sampleBook.id,
            chapterIndex = 1,
            startCharOffset = 0,
            endCharOffset = 12,
            quoteText = "星光落在旧书页的边缘",
            style = AnnotationStyle.highlight,
            colorArgb = 0xFFFFD54F.toInt(),
            createdAtMillis = fourDaysAgo,
            updatedAtMillis = fourDaysAgo,
        )
        val palette = darkAppPalettes[AppThemeId.blue]!!
        val style = ReadingStyle(appTheme = AppThemeId.blue, readingFlow = ReadingFlowMode.slide, fontSize = 20f)
        val reportedChapters = mutableListOf<Int>()

        composeRule.setContent {
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides style,
            ) {
                Box(modifier = Modifier.size(390.dp, 844.dp)) {
                    ReaderScreen(
                        book = sampleBook,
                        style = style,
                        palette = palette,
                        loadChapterBlocks = { _, chIdx ->
                            listOf(
                                ReaderBlockItem(kind = "h1", text = if (chIdx == 0) "第一章 序幕" else "第二章 归来"),
                                ReaderBlockItem(kind = "p", text = "第二章正文内容，星光落在旧书页的边缘，微风轻轻吹过书桌。"),
                            )
                        },
                        loadImageBytes = { null },
                        onProgressChanged = { ch, _, _, _ -> reportedChapters += ch },
                        onUpdateStyle = {},
                        onToggleBookmark = {},
                        onRemoveBookmark = {},
                        onSaveImageToGallery = { _, _ -> },
                        onBack = {},
                        loadBookAnnotations = { listOf(recentAnnotation) },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.waitForIdle()
        composeRule.waitUntil(5000L) { reportedChapters.isNotEmpty() }

        // 1. Opening directly on chapter 1 must NEVER report a bogus stale chapter 0 progress before jump settles
        assertTrue(
            "Opening directly on chapter 1 must report chapter 1 and never bogus chapter 0, got $reportedChapters",
            reportedChapters.isNotEmpty() && reportedChapters.all { it == 1 },
        )

        // 2. Recap card displays both header and recent annotation quote
        composeRule.onNodeWithText("星光落在旧书页的边缘").assertIsDisplayed()

        // 3. Dismiss recap card and verify annotation text stays mounted mid-fade (60ms into 260ms exit animation)
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription("关闭提示").performClick()
        composeRule.mainClock.advanceTimeBy(60L)
        assertTrue(
            "Recent annotation must stay intact during the 260ms exit fade-out rather than snap-vanishing on Frame 0",
            composeRule.onAllNodesWithText("星光落在旧书页的边缘").fetchSemanticsNodes().isNotEmpty(),
        )
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue(
            "Recap card should finish exiting after fade-out completes",
            composeRule.onAllNodesWithText("星光落在旧书页的边缘").fetchSemanticsNodes().isEmpty(),
        )
    }

    // ==================== Batch 40 (P0 Round 1) Regressions ====================

    @Test
    fun readerTypographyDragDraft_quantizesLayoutAndProvidesContinuousVisualScale() {
        val base = ReadingStyle(fontSize = 18f, fontWeightValue = 400, lineHeight = 1.65f, paragraphSpacing = 12f, pageMargin = 22f)
        val draftA = ReaderTypographyDragDraft(
            fontSize = 20.49f,
            fontWeightValue = 440,
            lineHeight = 1.63f,
            paragraphSpacing = 15.3f,
            letterSpacing = 0.23f,
            pageMargin = 23.2f,
        )
        val draftB = draftA.copy(fontSize = 20.51f)

        val quantizedA = draftA.toQuantizedLayoutStyle(base)
        val quantizedB = draftB.toQuantizedLayoutStyle(base)

        assertEquals(20f, quantizedA.fontSize, 0.001f)
        assertEquals(21f, quantizedB.fontSize, 0.001f)
        assertEquals(400, quantizedA.fontWeightValue)
        assertEquals(1.65f, quantizedA.lineHeight, 0.001f)
        assertEquals(15.3f, quantizedA.paragraphSpacing, 0.001f)
        assertEquals(0.25f, quantizedA.letterSpacing, 0.001f)
        assertEquals(24f, quantizedA.pageMargin, 0.001f)

        // Rendered size = quantizedFontSize * fontSizeVisualScale() must be C0-continuous across 20.49 -> 20.51
        val renderedA = quantizedA.fontSize * draftA.fontSizeVisualScale()
        val renderedB = quantizedB.fontSize * draftB.fontSizeVisualScale()
        assertEquals(20.49f, renderedA, 0.01f)
        assertEquals(20.51f, renderedB, 0.01f)
    }

    @Test
    fun repositionFixedPageParagraphSpacing_shiftsYOffsetsWithoutRebuildingSlices() {
        val page = ComposedPage(
            chapterIndex = 0,
            chapterTitle = "第一章",
            pageIndex = 0,
            totalPagesInChapter = 1,
            elements = listOf(
                PageElement.TextSlice(
                    text = "第一章 标题",
                    isTitle = true,
                    yOffset = 0f,
                    height = 60f,
                    startCharOffset = 0,
                    endCharOffset = 6,
                ),
                PageElement.TextSlice(
                    text = "正文第一段。",
                    isTitle = false,
                    yOffset = 96f,
                    height = 120f,
                    startCharOffset = 6,
                    endCharOffset = 12,
                ),
                PageElement.TextSlice(
                    text = "正文第二段。",
                    isTitle = false,
                    yOffset = 252f,
                    height = 100f,
                    startCharOffset = 12,
                    endCharOffset = 18,
                ),
            ),
            plainSnippet = "第一章 标题",
            startCharOffset = 0,
            endCharOffset = 18,
        )

        val shifted = NativeStaticLayoutPager.repositionFixedPageParagraphSpacing(
            page = page,
            paragraphSpacingDp = 20f,
            density = 3f,
            contentHeightPx = 1800,
        )
        assertEquals(3, shifted.elements.size)
        // Title at 0f; titleBottomSpacing = max(60 * 1.45, 36) = 87f -> second element at 60 + 87 = 147f
        assertEquals(0f, shifted.elements[0].yOffset, 0.01f)
        assertEquals(147f, shifted.elements[1].yOffset, 0.01f)
        // Third element at 147 + 120 + 60 = 327f
        assertEquals(327f, shifted.elements[2].yOffset, 0.01f)
    }

    @Test
    fun readerSettingsPanel_independentLayoutLabelAndDismissibleBannerKeepOverrideActive() {
        val palette = sampleLightPalettes().first()
        val paper = readerPalettes[ReaderBackgroundId.paper]!!
        val globalStyle = ReadingStyle(fontSize = 18f)
        var resetCalls = 0
        var promoteCalls = 0

        composeRule.setContent {
            val overrideState = remember {
                BookReadingOverride.fromGlobal(globalStyle).copy(fontSize = 22f)
            }
            val effectiveStyle = globalStyle.copy(fontSize = overrideState.fontSize)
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
                        onResetBookOverride = { resetCalls++ },
                        onPromoteBookOverrideToGlobal = { promoteCalls++ },
                        onClosePanel = {},
                        onUpdateGlobalStyle = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Renamed label "独立版式" is shown instead of "本书独立"
        composeRule.onNodeWithText("独立版式").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("本书独立").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("恢复为通用版式").assertIsDisplayed()

        // Clicking banner × collapses banner without resetting or promoting override
        composeRule.onNodeWithContentDescription("收起提示").performClick()
        composeRule.waitForIdle()

        assertEquals(0, resetCalls)
        assertEquals(0, promoteCalls)
        assertTrue(
            "Grey scope banner should collapse after tapping ×",
            composeRule.onAllNodesWithText("恢复为通用版式").fetchSemanticsNodes().isEmpty(),
        )

        // Tapping "独立版式" re-expands the banner on demand
        composeRule.onNodeWithContentDescription("展开独立版式提示").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("恢复为通用版式").assertIsDisplayed()
    }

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
    fun surfaceMaterialMode_vitroBlurDisablesInCleanMinimalAndKeepsSilkyFloorInFrosted() {
        val liquidAtZero = com.squartor.reader.ui.glass.computeOptimizedVitroBlurDp(
            blurLevel = 0f,
            variant = com.squartor.reader.ui.glass.Ios27GlassVariant.Chrome,
            density = 3f,
            material = com.squartor.reader.model.SurfaceMaterialMode.liquidGlass,
        )
        val frostedAtZero = com.squartor.reader.ui.glass.computeOptimizedVitroBlurDp(
            blurLevel = 0f,
            variant = com.squartor.reader.ui.glass.Ios27GlassVariant.Chrome,
            density = 3f,
            material = com.squartor.reader.model.SurfaceMaterialMode.frostedGlass,
        )
        val cleanAtFull = com.squartor.reader.ui.glass.computeOptimizedVitroBlurDp(
            blurLevel = 1f,
            variant = com.squartor.reader.ui.glass.Ios27GlassVariant.Chrome,
            density = 3f,
            material = com.squartor.reader.model.SurfaceMaterialMode.cleanMinimal,
        )
        assertEquals(0f, liquidAtZero.value, 0.001f)
        assertTrue("Frosted tier keeps non-zero frosted blur floor even at 0% slider", frostedAtZero.value > 1f)
        assertEquals("Clean Minimal tier must produce 0dp blur even at 100% slider", 0f, cleanAtFull.value, 0.001f)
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
                        onOpenActions = {},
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
                com.squartor.reader.ui.glass.LocalPowerSaveMode provides true,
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
                        powerSave = true,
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
        host1.setFeedBrowseFlow(com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.ContinuousScroll)
        host1.setBrowseMode(com.squartor.reader.ui.screens.OnlineBrowseMode.LightNovel)
        com.squartor.reader.ui.screens.saveComicSourceKey(app, "copy_manga")
        com.squartor.reader.ui.screens.saveNovelSourceUrl(app, "https://example.invalid/source")

        // Simulate fresh cold start with a brand-new HomeSearchFlipHost instance
        val host2 = com.squartor.reader.ui.screens.HomeSearchFlipHost(app)
        assertEquals(com.squartor.reader.ui.screens.OnlineComicViewMode.List, host2.viewModeState.value)
        assertEquals(com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.ContinuousScroll, host2.feedBrowseFlowState.value)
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
}
