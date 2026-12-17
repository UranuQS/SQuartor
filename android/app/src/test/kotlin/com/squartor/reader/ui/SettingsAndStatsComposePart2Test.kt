package com.squartor.reader.ui

import android.content.ClipboardManager
import android.content.Context
import org.robolectric.RuntimeEnvironment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.squartor.reader.data.BookMangaDetector
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
import com.squartor.reader.model.darkAppPalettes
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost
import com.squartor.reader.ui.screens.SettingsScreen
import com.squartor.reader.ui.screens.StatsAdaptiveChromeHost
import com.squartor.reader.ui.screens.StatsAnnotationFilterKind
import com.squartor.reader.ui.screens.StatsAnnotationsWallContent
import com.squartor.reader.ui.screens.StatsGranularity
import com.squartor.reader.ui.screens.StatsScreen
import com.squartor.reader.ui.screens.StatsWallFace
import com.squartor.reader.ui.screens.computeStatsMiniDockRevealAlpha
import com.squartor.reader.ui.screens.computeStatsSlabEdgeGeometry
import com.squartor.reader.ui.screens.computeStatsWallFlipTransform
import com.squartor.reader.ui.screens.isLikelyMangaBookEntry
import com.squartor.reader.ui.screens.resolveStatsAnnotationTabSlideDirection
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h900dp")
class SettingsAndStatsComposePart2Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun statsPureAllShowcaseAndMiniDockRevealAlpha_syncHostStateAndPreventMainDockGhosting() {
        // 1. Mini-Dock alpha reaches 0f BEFORE sliding behind Main Dock glass (<= 0.46f) and is 1f at rest
        assertEquals(1f, computeStatsMiniDockRevealAlpha(1.0f, isBehindMainDockSlot = true), 0.001f)
        assertEquals(0f, computeStatsMiniDockRevealAlpha(0.46f, isBehindMainDockSlot = true), 0.001f)
        assertEquals(0f, computeStatsMiniDockRevealAlpha(0.20f, isBehindMainDockSlot = true), 0.001f)
        assertEquals(0f, computeStatsMiniDockRevealAlpha(0.0f, isBehindMainDockSlot = true), 0.001f)
        val midAlpha = computeStatsMiniDockRevealAlpha(0.67f, isBehindMainDockSlot = true)
        assertTrue("Expected smooth mid-fade alpha in (0, 1), got $midAlpha", midAlpha in 0.25f..0.75f)

        // 2. StatsAdaptiveChromeHost.pureAllShowcaseModeState tracks visible + All granularity accurately
        val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val books = listOf(
            BookEntry(
                id = "all-mode-book",
                title = "银河铁道之夜",
                author = "宫泽贤治",
                format = BookFormat.epub,
                bookDir = "/tmp/all1",
                sourcePath = "/tmp/all1.epub",
                importedAtMillis = 100L,
                chapters = listOf(ReaderChapter(title = "第一章", href = "c1", filePath = "c1")),
                progress = 0.5,
                lastReadAtMillis = 500L,
            ),
        )
        val host = StatsAdaptiveChromeHost()
        val tabVisibleState = mutableStateOf(true)
        val palette = darkAppPalettes[AppThemeId.blue]!!

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                    LocalStatsAdaptiveChromeHost provides host,
                ) {
                    StatsScreen(
                        books = books,
                        dailyTotals = mapOf(todayKey to 1800),
                        bookStats = mapOf("all-mode-book" to mapOf(todayKey to 1800)),
                        palette = palette,
                        onOpenBook = {},
                        onOpenDetail = {},
                        sharedBackdrop = backdrop,
                        isVisibleState = tabVisibleState,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertFalse("Week mode must keep chrome visible", host.pureAllShowcaseModeState.value)

        // Switch to 全部 -> pure showcase activates
        composeRule.onNodeWithText("全部").performClick()
        composeRule.waitForIdle()
        assertTrue("All mode on visible Stats tab must activate pure showcase", host.pureAllShowcaseModeState.value)

        // Leave Tab 2 -> resets to false immediately
        composeRule.runOnIdle { tabVisibleState.value = false }
        composeRule.waitForIdle()
        assertFalse("Leaving Stats tab must reset pureAllShowcaseModeState", host.pureAllShowcaseModeState.value)

        // Return to Tab 2 while still on 全部 -> re-activates
        composeRule.runOnIdle { tabVisibleState.value = true }
        composeRule.waitForIdle()
        assertTrue("Returning to Stats tab in All mode must re-activate pure showcase", host.pureAllShowcaseModeState.value)

        // Switch to 月 -> exits pure showcase smoothly
        composeRule.onNodeWithText("月").performClick()
        composeRule.waitForIdle()
        assertFalse("Switching away from All must exit pure showcase", host.pureAllShowcaseModeState.value)
    }

    @Test
    fun statsScreen_emptyPeriodShowsPoeticPromptAndResumeBookAction() {
        val sampleBook = BookEntry(
            id = "empty-resume-book",
            title = "银河铁道之夜",
            author = "宫泽贤治",
            format = BookFormat.epub,
            bookDir = "/tmp/g1",
            sourcePath = "/tmp/g1.epub",
            importedAtMillis = 300L,
            chapters = listOf(ReaderChapter(title = "第一章", href = "c1", filePath = "c1")),
            progress = 0.2,
            lastReadAtMillis = 600L,
        )
        var openedBookId: String? = null
        val palette = darkAppPalettes[AppThemeId.wine]!!

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                ) {
                    StatsScreen(
                        books = listOf(sampleBook),
                        dailyTotals = emptyMap(),
                        bookStats = emptyMap(),
                        palette = palette,
                        onOpenBook = { openedBookId = it.id },
                        onOpenDetail = {},
                        sharedBackdrop = backdrop,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("这一期还没有阅读足迹").assertIsDisplayed()
        composeRule.onNodeWithText("继续阅读《银河铁道之夜》").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("empty-resume-book", openedBookId)
    }

    @Test
    fun statsDualWallFlip_transformsWithoutMirroring_andDisablesPureAllOnAnnotationsWall() {
        // 1. Pure 3D glossy card-flip math: clean swap at 90°, back face pre-rotated -180°, specular peak at midpoint
        val atFront = computeStatsWallFlipTransform(0f)
        assertFalse(atFront.showBackFace)
        assertEquals(0f, atFront.rotationYDeg, 0.001f)
        assertEquals(1f, atFront.scale, 0.001f)
        assertEquals(0f, atFront.specularAlpha, 0.001f)

        val midFront = computeStatsWallFlipTransform(0.25f)
        assertFalse(midFront.showBackFace)
        assertEquals(45f, midFront.rotationYDeg, 0.01f)
        assertTrue("Expected physical monolith lift scale in 0.87..0.96, got ${midFront.scale}", midFront.scale in 0.87f..0.96f)
        assertTrue(midFront.specularAlpha > 0.4f)

        val atEdge = computeStatsWallFlipTransform(0.5f)
        assertTrue(atEdge.showBackFace)
        assertEquals(-90f, atEdge.rotationYDeg, 0.01f)
        assertEquals(0.86f, atEdge.scale, 0.002f)
        assertEquals(1f, atEdge.specularAlpha, 0.001f)

        val atBack = computeStatsWallFlipTransform(1f)
        assertTrue(atBack.showBackFace)
        assertEquals(0f, atBack.rotationYDeg, 0.001f)
        assertEquals(1f, atBack.scale, 0.001f)
        assertEquals(0f, atBack.specularAlpha, 0.001f)

        // 2. Host toggleWallFace() + StatsScreen dual-wall wiring (Light Mode, All granularity)
        val nowMs = System.currentTimeMillis()
        val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val book = BookEntry(
            id = "dual-wall-book",
            title = "银河铁道之夜",
            author = "宫泽贤治",
            format = BookFormat.epub,
            bookDir = "/tmp/dual_wall_book",
            sourcePath = "/tmp/dual_wall_book.epub",
            importedAtMillis = nowMs - 86_400_000L,
            chapters = listOf(
                ReaderChapter(title = "第一章 午后授课", href = "c1.xhtml", filePath = "c1.xhtml"),
                ReaderChapter(title = "第二章 银河车站", href = "c2.xhtml", filePath = "c2.xhtml"),
            ),
            progress = 0.5,
            lastReadAtMillis = nowMs,
            bookmarks = listOf(
                BookBookmark(
                    id = "bm_dual_1",
                    chapterIndex = 0,
                    page = 2,
                    pageCount = 10,
                    progress = 0.25,
                    createdAtMillis = nowMs - 3_600_000L,
                    snippet = "蓝色的银河在窗外流淌",
                ),
            ),
        )
        val annotations = mapOf(
            book.id to listOf(
                ReaderAnnotation(
                    id = "ann_dual_1",
                    bookId = book.id,
                    chapterIndex = 1,
                    startCharOffset = 88,
                    endCharOffset = 120,
                    quoteText = "银河车站的清晨静谧而明亮",
                    style = AnnotationStyle.highlight,
                    colorArgb = 0xFFE8B04B.toInt(),
                    noteText = "最温柔的章节",
                    createdAtMillis = nowMs - 1_800_000L,
                ),
            ),
        )

        val host = StatsAdaptiveChromeHost()
        val tabVisibleState = mutableStateOf(true)
        val lightPalette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var jumpedTarget: Triple<String, Int, Int>? = null

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(appTheme = AppThemeId.blue),
                    LocalVitroBackdrop provides backdrop,
                    LocalStatsAdaptiveChromeHost provides host,
                ) {
                    StatsScreen(
                        books = listOf(book),
                        dailyTotals = mapOf(todayKey to 2400),
                        bookStats = mapOf(book.id to mapOf(todayKey to 2400)),
                        palette = lightPalette,
                        onOpenBook = {},
                        onOpenDetail = {},
                        sharedBackdrop = backdrop,
                        isVisibleState = tabVisibleState,
                        onOpenAnnotation = { b, ch, offset, _ ->
                            jumpedTarget = Triple(b.id, ch, offset)
                        },
                        annotationsByBook = annotations,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(StatsWallFace.PosterWall, host.wallFaceState.value)
        assertEquals(0, host.wallFlipTickState.intValue)

        // Switch to 全部 on PosterWall -> pureAllShowcaseModeState activates
        composeRule.onNodeWithText("全部").performClick()
        composeRule.waitForIdle()
        assertTrue("PosterWall + All must activate pure showcase", host.pureAllShowcaseModeState.value)

        // Flip to AnnotationsWall while STILL on 全部 -> pureAllShowcase MUST drop to false!
        composeRule.runOnIdle { host.toggleWallFace() }
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        assertEquals(StatsWallFace.AnnotationsWall, host.wallFaceState.value)
        assertEquals(1, host.wallFlipTickState.intValue)
        assertFalse(
            "AnnotationsWall + All MUST keep pureAllShowcaseModeState == false so Top Chrome & Dock Orb stay visible",
            host.pureAllShowcaseModeState.value,
        )
        assertEquals(
            "AnnotationsWall must release forced dark status bar override in Light Mode",
            null,
            host.statusBarIsLightOverrideState.value,
        )
        assertEquals(
            "AnnotationsWall must release forced dark dock override in Light Mode",
            null,
            host.dockIsLightOverrideState.value,
        )
        assertEquals("2 条 · 1 本书", host.annotationsSummaryBadgeState.value)
        assertNotNull("AnnotationsWall must publish onExportAnnotationsMarkdown", host.onExportAnnotationsMarkdown)

        // Top KPI strip removed: counts live inline on hairline tabs while summary lives in top-left capsule
        composeRule.onAllNodesWithText("跨越 1 本书").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("书签").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("划线").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("想法").assertIsDisplayed()
        // KPI strip must NOT duplicate TopRight's "导出 MD" pill
        composeRule.onAllNodesWithText("导出 MD").assertCountEquals(0)
        // Tapping a multi-annotation book card opens the App Store Today Zoom Modal; tapping the quote inside jumps straight to the reader
        composeRule.onNodeWithText("银河车站的清晨静谧而明亮").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("关闭书籍标注卡片").assertIsDisplayed()
        val modalQuoteNodes = composeRule.onAllNodesWithText("银河车站的清晨静谧而明亮")
        modalQuoteNodes[modalQuoteNodes.fetchSemanticsNodes().lastIndex].performClick()
        composeRule.waitForIdle()
        assertEquals(Triple(book.id, 1, 88), jumpedTarget)

        // Export action copies grouped Markdown cleanly to the system clipboard
        composeRule.runOnIdle { host.onExportAnnotationsMarkdown?.invoke() }
        composeRule.waitForIdle()
        val clipboard = RuntimeEnvironment.getApplication()
            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val exportedMd = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue("Expected Markdown header in clipboard, got: $exportedMd", exportedMd.contains("# Squartor 阅读标注与书签（全部）"))
        assertTrue("Expected highlight quote in exported Markdown", exportedMd.contains("银河车站的清晨静谧而明亮"))
        assertTrue("Expected note callout in exported Markdown", exportedMd.contains("最温柔的章节"))

        // Flip back to PosterWall -> pureAllShowcase restores cleanly on 全部
        composeRule.runOnIdle { host.toggleWallFace() }
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertEquals(StatsWallFace.PosterWall, host.wallFaceState.value)
        assertEquals(2, host.wallFlipTickState.intValue)
        assertTrue(
            "Returning to PosterWall while on All must restore pureAllShowcaseModeState",
            host.pureAllShowcaseModeState.value,
        )
    }

    @Test
    fun statsSlabEdgeGeometry_enforcesZeroIdleCostPeakThicknessAt90AndMonotonicLift() {
        val w = 1080f
        val h = 2400f
        val density = 3f

        // 1. At rest (0° and 180°): strictly zero flipping cost, zero thickness, zero corner clip, zero shadow
        val restFront = computeStatsSlabEdgeGeometry(w, h, density, flipProgress = 0f, isDark = true)
        assertFalse(restFront.isFlipping)
        assertFalse(restFront.showBackFace)
        assertEquals(0f, restFront.liftFraction, 0.0001f)
        assertEquals(1f, restFront.scale, 0.0001f)
        assertEquals(0f, restFront.cornerRadiusDp, 0.0001f)
        assertEquals(0f, restFront.slabThicknessDp, 0.0001f)
        assertEquals(0f, restFront.visibleEdgeWidthPx, 0.0001f)
        assertEquals(0f, restFront.shadowAlpha, 0.0001f)
        assertEquals(0f, restFront.shadowShiftXPx, 0.0001f)

        val restBack = computeStatsSlabEdgeGeometry(w, h, density, flipProgress = 1f, isDark = false)
        assertFalse(restBack.isFlipping)
        assertTrue(restBack.showBackFace)
        assertEquals(1f, restBack.scale, 0.0001f)
        assertEquals(0f, restBack.cornerRadiusDp, 0.0001f)
        assertEquals(0f, restBack.visibleEdgeWidthPx, 0.0001f)
        assertEquals(0f, restBack.shadowAlpha, 0.0001f)

        // 2. Continuous monotonic lift, thickness, corner rounding, and studio cast shadow from 0° -> 90°
        val samples = listOf(0.08f, 0.20f, 0.35f, 0.50f).map { p ->
            computeStatsSlabEdgeGeometry(w, h, density, flipProgress = p, isDark = true)
        }
        for (i in 0 until samples.lastIndex) {
            val a = samples[i]
            val b = samples[i + 1]
            assertTrue("Expected isFlipping=true for all mid-flip samples", a.isFlipping && b.isFlipping)
            assertTrue("Expected monotonic liftFraction: ${a.liftFraction} < ${b.liftFraction}", a.liftFraction < b.liftFraction)
            assertTrue("Expected monotonic scale dip: ${a.scale} > ${b.scale}", a.scale > b.scale)
            assertTrue("Expected monotonic cornerRadiusDp: ${a.cornerRadiusDp} < ${b.cornerRadiusDp}", a.cornerRadiusDp < b.cornerRadiusDp)
            assertTrue("Expected monotonic visibleEdgeWidthPx: ${a.visibleEdgeWidthPx} < ${b.visibleEdgeWidthPx}", a.visibleEdgeWidthPx < b.visibleEdgeWidthPx)
            assertTrue("Expected monotonic shadowShiftXPx: ${a.shadowShiftXPx} < ${b.shadowShiftXPx}", a.shadowShiftXPx < b.shadowShiftXPx)
            assertTrue("Expected monotonic shadowShiftYPx: ${a.shadowShiftYPx} < ${b.shadowShiftYPx}", a.shadowShiftYPx < b.shadowShiftYPx)
            assertTrue("Expected monotonic shadowAlpha: ${a.shadowAlpha} < ${b.shadowAlpha}", a.shadowAlpha < b.shadowAlpha)
        }

        // 3. Peak 90° edge-on monolith: bold >= 13.5dp physical thickness, 28dp rounded monolith corners, zero 1px collapse
        val peak = samples.last()
        assertTrue(peak.showBackFace)
        assertEquals(-90f, peak.rotationYDeg, 0.01f)
        assertEquals(0.86f, peak.scale, 0.002f)
        assertEquals(28f, peak.cornerRadiusDp, 0.01f)
        assertEquals(13.5f, peak.slabThicknessDp, 0.01f)
        assertTrue(
            "Expected peak 3D bezel width >= 13.5dp (${13.5f * density}px), got ${peak.visibleEdgeWidthPx}px",
            peak.visibleEdgeWidthPx >= 13.5f * density,
        )

        // 4. C0 continuity across the 90° swap boundary (89° vs 91°): edge stays dead-center with matching thickness
        val justBefore = computeStatsSlabEdgeGeometry(w, h, density, flipProgress = 0.495f, isDark = true)
        val justAfter = computeStatsSlabEdgeGeometry(w, h, density, flipProgress = 0.505f, isDark = true)
        assertFalse(justBefore.showBackFace)
        assertTrue(justAfter.showBackFace)
        assertEquals(justBefore.visibleEdgeWidthPx, justAfter.visibleEdgeWidthPx, 2.5f)
        val beforeMidX = (justBefore.edgeOuterX + justBefore.edgeInnerX) * 0.5f
        val afterMidX = (justAfter.edgeOuterX + justAfter.edgeInnerX) * 0.5f
        assertTrue(
            "Expected seamless edge center across 90° swap (before=$beforeMidX, after=$afterMidX)",
            kotlin.math.abs(beforeMidX - afterMidX) < 40f,
        )
    }

    @Test
    fun statsAnnotationsWall_directionalTabSwitch_noDuplicateExportButton_andMangaDetectorVetoesLightNovel() {
        // 1. Directional slide orientation matches tab ordinal progression
        assertEquals(1, resolveStatsAnnotationTabSlideDirection(StatsAnnotationFilterKind.All, StatsAnnotationFilterKind.Bookmark))
        assertEquals(1, resolveStatsAnnotationTabSlideDirection(StatsAnnotationFilterKind.Bookmark, StatsAnnotationFilterKind.Highlight))
        assertEquals(1, resolveStatsAnnotationTabSlideDirection(StatsAnnotationFilterKind.Highlight, StatsAnnotationFilterKind.Note))
        assertEquals(-1, resolveStatsAnnotationTabSlideDirection(StatsAnnotationFilterKind.Note, StatsAnnotationFilterKind.All))
        assertEquals(-1, resolveStatsAnnotationTabSlideDirection(StatsAnnotationFilterKind.Highlight, StatsAnnotationFilterKind.Bookmark))
        assertEquals(0, resolveStatsAnnotationTabSlideDirection(StatsAnnotationFilterKind.All, StatsAnnotationFilterKind.All))

        // 2. isLikelyMangaBookEntry delegates to BookMangaDetector and vetoes light novels with cover/color-illustration chapters
        val nowMs = System.currentTimeMillis()
        val lightNovelWithIllustrations = BookEntry(
            id = "ln-cover-illustrations",
            title = "魔女之旅 01",
            author = "白石定规",
            format = BookFormat.epub,
            bookDir = "/tmp/ln_illus",
            sourcePath = "/tmp/ln_illus.epub",
            importedAtMillis = nowMs - 86_400_000L,
            chapters = listOf(
                ReaderChapter(title = "001", href = "cover.xhtml", filePath = "cover.xhtml", wordCount = 0),
                ReaderChapter(title = "002", href = "color1.xhtml", filePath = "color1.xhtml", wordCount = 0),
                ReaderChapter(title = "003", href = "color2.xhtml", filePath = "color2.xhtml", wordCount = 0),
                ReaderChapter(title = "第一章 灰之魔女", href = "ch1.xhtml", filePath = "ch1.xhtml", wordCount = 4_200),
            ) + (4..19).map { idx ->
                ReaderChapter(
                    title = String.format(java.util.Locale.US, "%03d", idx),
                    href = "ch$idx.xhtml",
                    filePath = "ch$idx.xhtml",
                    wordCount = 3_100,
                )
            },
            wordCount = 54_000,
            pureTextCharCount = 56_000,
            bookmarks = listOf(
                BookBookmark(
                    id = "ln_bm_1",
                    chapterIndex = 3,
                    page = 2,
                    pageCount = 12,
                    progress = 0.25,
                    createdAtMillis = nowMs - 3_600_000L,
                    snippet = "星光书签摘录",
                ),
            ),
        )
        assertFalse(
            "Light novel with cover/illustration chapters must NEVER be classified as manga",
            isLikelyMangaBookEntry(lightNovelWithIllustrations),
        )
        assertEquals(
            BookMangaDetector.isMangaBook(lightNovelWithIllustrations),
            isLikelyMangaBookEntry(lightNovelWithIllustrations),
        )

        val legacyLightNovelNullPureChars = lightNovelWithIllustrations.copy(
            id = "ln-legacy-null-pure",
            wordCount = null,
            pureTextCharCount = null,
        )
        assertFalse(
            "Legacy-imported light novel with chapter wordCount > 500 must be vetoed as prose",
            isLikelyMangaBookEntry(legacyLightNovelNullPureChars),
        )

        val trueMangaBook = BookEntry(
            id = "true-manga-epub",
            title = "章魚嗶的原罪",
            author = "タイザン5",
            format = BookFormat.epub,
            bookDir = "/tmp/manga_true",
            sourcePath = "/tmp/manga_true.epub",
            importedAtMillis = nowMs - 86_400_000L,
            chapters = (1..24).map { idx ->
                ReaderChapter(
                    title = String.format(java.util.Locale.US, "第 %03d 頁", idx),
                    href = "p$idx.xhtml",
                    filePath = "p$idx.xhtml",
                    wordCount = 0,
                )
            },
            pureTextCharCount = 0,
        )
        assertTrue(
            "Per-page image manga EPUB must still be recognized as manga",
            isLikelyMangaBookEntry(trueMangaBook),
        )
        assertFalse(
            "TXT book must always be vetoed by BookMangaDetector",
            isLikelyMangaBookEntry(trueMangaBook.copy(format = BookFormat.txt)),
        )

        // 3. StatsAnnotationsWallContent switches 全部 -> 书签 -> 划线 -> 想法 cleanly with zero duplicate '导出 MD'
        val annotations = mapOf(
            lightNovelWithIllustrations.id to listOf(
                ReaderAnnotation(
                    id = "hl_only_1",
                    bookId = lightNovelWithIllustrations.id,
                    chapterIndex = 3,
                    startCharOffset = 20,
                    endCharOffset = 48,
                    quoteText = "纯划线句子摘录",
                    style = AnnotationStyle.highlight,
                    colorArgb = 0xFFE8B04B.toInt(),
                    createdAtMillis = nowMs - 2_400_000L,
                ),
                ReaderAnnotation(
                    id = "note_1",
                    bookId = lightNovelWithIllustrations.id,
                    chapterIndex = 3,
                    startCharOffset = 90,
                    endCharOffset = 128,
                    quoteText = "带想法划线摘录",
                    style = AnnotationStyle.underline,
                    colorArgb = 0xFF6FA8DC.toInt(),
                    noteText = "这是一条深度思考",
                    createdAtMillis = nowMs - 1_200_000L,
                ),
            ),
        )
        val lightPalette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var openedJump: Triple<String, Int, Int>? = null

        composeRule.setContent {
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(appTheme = AppThemeId.blue),
                ) {
                    StatsAnnotationsWallContent(
                        books = listOf(lightNovelWithIllustrations),
                        annotationsByBook = annotations,
                        granularity = StatsGranularity.All,
                        periodLabel = "全部",
                        palette = lightPalette,
                        onOpenAnnotation = { b, ch, off, _ -> openedJump = Triple(b.id, ch, off) },
                        nowMillis = nowMs,
                        onExportAllMarkdown = { _, _ -> },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Zero '导出 MD' pill inside wall; color filter pill row temporarily removed; UI exposes 3 tabs (`书签 / 划线 / 想法`)
        composeRule.onAllNodesWithText("导出 MD").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("全部").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("全部颜色").assertCountEquals(0)
        // Outer Apple Today Hero card shows book title + lead excerpt (`带想法划线摘录` is newest) & count
        composeRule.onNodeWithText("带想法划线摘录").assertIsDisplayed()
        composeRule.onAllNodesWithText("星光书签摘录").assertCountEquals(0)

        // Switch to '书签' -> renders bookmark card only
        composeRule.onNodeWithContentDescription("书签").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("全部颜色").assertCountEquals(0)
        composeRule.onNodeWithText("星光书签摘录").assertIsDisplayed()
        composeRule.onAllNodesWithText("纯划线句子摘录").assertCountEquals(0)
        composeRule.onAllNodesWithText("导出 MD").assertCountEquals(0)

        // Switch to '划线' -> tapping the Hero book card opens floating Today Zoom Modal listing both highlights
        composeRule.onNodeWithContentDescription("划线").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("全部颜色").assertCountEquals(0)
        composeRule.onNodeWithText("带想法划线摘录").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("纯划线句子摘录").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("关闭书籍标注卡片").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("星光书签摘录").assertCountEquals(0)

        // Switch to '想法' -> shows note card & opens floating Zoom Modal -> tap item jumps cleanly
        composeRule.onNodeWithContentDescription("想法").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("全部颜色").assertCountEquals(0)
        composeRule.onNodeWithText("这是一条深度思考").assertIsDisplayed()
        composeRule.onAllNodesWithText("纯划线句子摘录").assertCountEquals(0)
        composeRule.onNodeWithText("带想法划线摘录").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("带想法划线摘录").onLast().performClick()
        composeRule.waitForIdle()
        assertEquals(Triple(lightNovelWithIllustrations.id, 3, 90), openedJump)
    }

    @Test
    fun statsAnnotationsWall_sortOrdersSearchFilterAndSharedTopChromeContract() {
        val nowMs = System.currentTimeMillis()
        val bookA = BookEntry(
            id = "sort-book-a",
            title = "A 银河铁道之夜",
            author = "宫泽贤治",
            format = BookFormat.epub,
            bookDir = "/tmp/sort_book_a",
            sourcePath = "/tmp/sort_book_a.epub",
            importedAtMillis = nowMs - 86_400_000L,
            chapters = listOf(ReaderChapter(title = "第一章 启程", href = "c1.xhtml", filePath = "c1.xhtml")),
        )
        val bookB = BookEntry(
            id = "sort-book-b",
            title = "B 魔女之旅",
            author = "白石定规",
            format = BookFormat.epub,
            bookDir = "/tmp/sort_book_b",
            sourcePath = "/tmp/sort_book_b.epub",
            importedAtMillis = nowMs - 86_400_000L,
            chapters = listOf(ReaderChapter(title = "第二章 灰之魔女", href = "c2.xhtml", filePath = "c2.xhtml")),
        )
        val anns = mapOf(
            bookA.id to listOf(
                ReaderAnnotation(
                    id = "a_older",
                    bookId = bookA.id,
                    chapterIndex = 0,
                    startCharOffset = 10,
                    endCharOffset = 30,
                    quoteText = "铁轨延伸向蓝色银河",
                    style = AnnotationStyle.highlight,
                    colorArgb = 0xFFE8B04B.toInt(),
                    createdAtMillis = nowMs - 6_000_000L,
                ),
            ),
            bookB.id to listOf(
                ReaderAnnotation(
                    id = "b_newer",
                    bookId = bookB.id,
                    chapterIndex = 0,
                    startCharOffset = 20,
                    endCharOffset = 50,
                    quoteText = "旅途本身就是风景",
                    style = AnnotationStyle.highlight,
                    colorArgb = 0xFF6FA8DC.toInt(),
                    noteText = "旅人独白",
                    createdAtMillis = nowMs - 1_000_000L,
                ),
            ),
        )

        // 1. Sort orders & fuzzy search query verification
        val newest = com.squartor.reader.ui.screens.aggregateLibraryAnnotations(
            books = listOf(bookA, bookB),
            granularity = StatsGranularity.All,
            nowMillis = nowMs,
            filterKind = StatsAnnotationFilterKind.Highlight,
            annotationsByBook = anns,
            sortOrder = com.squartor.reader.ui.screens.StatsAnnotationSortOrder.NewestFirst,
        )
        assertEquals(listOf("b_newer", "a_older"), newest.items.map { it.id })

        val oldest = com.squartor.reader.ui.screens.aggregateLibraryAnnotations(
            books = listOf(bookA, bookB),
            granularity = StatsGranularity.All,
            nowMillis = nowMs,
            filterKind = StatsAnnotationFilterKind.Highlight,
            annotationsByBook = anns,
            sortOrder = com.squartor.reader.ui.screens.StatsAnnotationSortOrder.OldestFirst,
        )
        assertEquals(listOf("a_older", "b_newer"), oldest.items.map { it.id })

        val byBook = com.squartor.reader.ui.screens.aggregateLibraryAnnotations(
            books = listOf(bookA, bookB),
            granularity = StatsGranularity.All,
            nowMillis = nowMs,
            filterKind = StatsAnnotationFilterKind.Highlight,
            annotationsByBook = anns,
            sortOrder = com.squartor.reader.ui.screens.StatsAnnotationSortOrder.ByBook,
        )
        assertEquals(listOf("a_older", "b_newer"), byBook.items.map { it.id })

        val searchedByNote = com.squartor.reader.ui.screens.aggregateLibraryAnnotations(
            books = listOf(bookA, bookB),
            granularity = StatsGranularity.All,
            nowMillis = nowMs,
            filterKind = StatsAnnotationFilterKind.Highlight,
            annotationsByBook = anns,
            searchQuery = "旅人独白",
        )
        assertEquals(listOf("b_newer"), searchedByNote.items.map { it.id })

        // 2. SharedTopChromeHost publishes 3-icon action capsule & secondary morph capsule slot
        val sharedHost = com.squartor.reader.SharedTopChromeHost()
        val lightPalette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        composeRule.setContent {
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(appTheme = AppThemeId.blue),
                    com.squartor.reader.LocalSharedTopChromeHost provides sharedHost,
                ) {
                    StatsAnnotationsWallContent(
                        books = listOf(bookA, bookB),
                        annotationsByBook = anns,
                        granularity = StatsGranularity.All,
                        periodLabel = "全部",
                        palette = lightPalette,
                        onOpenAnnotation = { _, _, _, _ -> },
                        nowMillis = nowMs,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        assertTrue(sharedHost.tab2AnnotSecondaryBarVisible)
        assertNotNull(sharedHost.tab2AnnotSecondaryBarContent)
        assertEquals(
            listOf("annot_search", "annot_sort", "annot_books"),
            sharedHost.tab2AnnotationsActionItems.map { it.key },
        )
        composeRule.onAllNodesWithText("导出 MD").assertCountEquals(0)

        // Triggering search action expands the floating glass search bar cleanly (no duplicate '收起' label; top-right × collapses)
        composeRule.runOnIdle { sharedHost.tab2AnnotationsActionItems.first().onClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("搜索摘录、想法、书名或章节…").assertIsDisplayed()
        composeRule.onAllNodesWithText("收起").assertCountEquals(0)
        assertEquals("收起搜索", sharedHost.tab2AnnotationsActionItems.first().contentDescription)
        composeRule.runOnIdle { sharedHost.tab2AnnotationsActionItems.first().onClick() }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("搜索摘录、想法、书名或章节…").assertCountEquals(0)
    }

    @Test
    fun statsAnnotationsWall_emptyPeriodShowsSwitchToAllAndHidesBadgeWhenEmpty() {
        val nowMs = System.currentTimeMillis()
        val oldTimestampMs = nowMs - 45L * 86_400_000L
        val bookWithOldAnnotation = BookEntry(
            id = "old-ann-book",
            title = "星之声",
            author = "新海诚",
            format = BookFormat.epub,
            bookDir = "/tmp/old_ann_book",
            sourcePath = "/tmp/old_ann_book.epub",
            importedAtMillis = oldTimestampMs,
            chapters = listOf(
                ReaderChapter(title = "第一章 银河", href = "c1.xhtml", filePath = "c1.xhtml"),
            ),
            progress = 0.5,
            lastReadAtMillis = oldTimestampMs,
        )
        val oldAnnotations = mapOf(
            bookWithOldAnnotation.id to listOf(
                ReaderAnnotation(
                    id = "ann_old_1",
                    bookId = bookWithOldAnnotation.id,
                    chapterIndex = 0,
                    startCharOffset = 12,
                    endCharOffset = 36,
                    quoteText = "跨越光年的历史摘录",
                    style = AnnotationStyle.highlight,
                    colorArgb = 0xFFE8B04B.toInt(),
                    createdAtMillis = oldTimestampMs,
                ),
            ),
        )
        val host = StatsAdaptiveChromeHost().apply {
            wallFaceState.value = StatsWallFace.AnnotationsWall
            wallFlipProgressState.floatValue = 1f
        }
        val lightPalette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var currentBooks by mutableStateOf(listOf(bookWithOldAnnotation))
        var currentAnnotations by mutableStateOf(oldAnnotations)

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(appTheme = AppThemeId.blue),
                    LocalVitroBackdrop provides backdrop,
                    LocalStatsAdaptiveChromeHost provides host,
                ) {
                    StatsScreen(
                        books = currentBooks,
                        dailyTotals = emptyMap(),
                        bookStats = emptyMap(),
                        palette = lightPalette,
                        onOpenBook = {},
                        onOpenDetail = {},
                        sharedBackdrop = backdrop,
                        annotationsByBook = currentAnnotations,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Default Week is empty while All-time has data: badge must be empty and '查看全部时间 ›' must be shown
        assertEquals("", host.annotationsSummaryBadgeState.value)
        composeRule.onNodeWithText("“").assertIsDisplayed()
        composeRule.onNodeWithText("本周暂无标注").assertIsDisplayed()
        composeRule.onNodeWithText("查看全部时间 ›").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Clicking '查看全部时间 ›' switches granularity to All and reveals historical annotation + updates capsule badge
        composeRule.onNodeWithText("跨越光年的历史摘录").assertIsDisplayed()
        assertEquals("1 条 · 1 本书", host.annotationsSummaryBadgeState.value)

        // When all-time is also empty, '查看全部时间 ›' must not be shown
        composeRule.runOnIdle {
            currentBooks = emptyList()
            currentAnnotations = emptyMap()
        }
        composeRule.waitForIdle()
        assertEquals("", host.annotationsSummaryBadgeState.value)
        composeRule.onNodeWithText("还没有标注或书签").assertIsDisplayed()
        composeRule.onAllNodesWithText("查看全部时间 ›").assertCountEquals(0)
    }

    @Test
    fun settingsScreen_webDavNavigatesDirectlyToInlineSubPageAndShowsSyncScope() {
        val darkPalette = darkAppPalettes[AppThemeId.blue] ?: darkAppPalettes.values.first()
        var cloudSync by mutableStateOf(CloudSyncSettings())

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(appTheme = AppThemeId.blue),
                    LocalVitroBackdrop provides backdrop,
                ) {
                    SettingsScreen(
                        style = ReadingStyle(appTheme = AppThemeId.blue),
                        fonts = emptyList(),
                        cloudSync = cloudSync,
                        storageStats = StorageStats(booksBytes = 0L, cacheBytes = 0L),
                        palette = darkPalette,
                        onUpdateStyle = {},
                        onToggleBrightness = {},
                        onImportFontClick = {},
                        onDeleteFont = {},
                        onUpdateCloudSync = { cloudSync = it },
                        onSyncUpload = {},
                        onSyncDownload = {},
                        onClearCache = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // First tap on WebDAV 同步 navigates directly into CloudSyncSubPage (no home modal sheet)
        composeRule.onNodeWithText("WebDAV 同步").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("配置 WebDAV").assertCountEquals(0)
        composeRule.onNodeWithText("WebDAV 服务器").assertIsDisplayed()
        composeRule.onNodeWithText("保存并连接").assertIsDisplayed()
        composeRule.onNodeWithText("同步内容：阅读进度、书签、书架分类、阅读统计、应用设置、在线藏书、书源与 Cookie（不含本地书籍文件与批注）。")
            .assertIsDisplayed()
    }

    @Test
    fun appearanceSubPage_showsFourModeBrightnessCardAndScheduledHourSteppers() {
        val darkPalette = darkAppPalettes[AppThemeId.blue] ?: darkAppPalettes.values.first()
        var currentStyle by mutableStateOf(
            ReadingStyle(
                appTheme = AppThemeId.blue,
                brightnessMode = AppBrightnessMode.system,
                dayStartHour = 7,
                nightStartHour = 22,
            ),
        )

        // JSON serialize/deserialize round-trip for scheduled brightness mode + hours
        val roundTripped = ReadingStyle.fromJson(
            ReadingStyle(
                brightnessMode = AppBrightnessMode.scheduled,
                dayStartHour = 8,
                nightStartHour = 23,
            ).toJson(),
        )
        assertEquals(AppBrightnessMode.scheduled, roundTripped.brightnessMode)
        assertEquals(8, roundTripped.dayStartHour)
        assertEquals(23, roundTripped.nightStartHour)

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides currentStyle,
                    LocalVitroBackdrop provides backdrop,
                ) {
                    SettingsScreen(
                        style = currentStyle,
                        fonts = emptyList(),
                        cloudSync = CloudSyncSettings(),
                        storageStats = StorageStats(booksBytes = 0L, cacheBytes = 0L),
                        palette = darkPalette,
                        onUpdateStyle = { currentStyle = it },
                        onToggleBrightness = {},
                        onImportFontClick = {},
                        onDeleteFont = {},
                        onUpdateCloudSync = {},
                        onSyncUpload = {},
                        onSyncDownload = {},
                        onClearCache = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("外观与材质").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("深浅模式").assertIsDisplayed()
        composeRule.onNodeWithText("跟随系统").assertIsDisplayed()
        composeRule.onAllNodesWithText("白天开始").assertCountEquals(0)

        // Tap 深浅模式 -> select 定时切换 -> reveals 白天开始 & 夜间开始 hour steppers
        composeRule.onNodeWithText("深浅模式").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("定时切换").performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertEquals(AppBrightnessMode.scheduled, currentStyle.brightnessMode)
        composeRule.onNodeWithText("白天开始").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("夜间开始").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("07:00").assertIsDisplayed()
        composeRule.onNodeWithText("22:00").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("增加白天开始").performClick()
        composeRule.waitForIdle()
        assertEquals(8, currentStyle.dayStartHour)
        composeRule.onNodeWithText("08:00").assertIsDisplayed()
    }

    @Test
    fun resolveEffectiveStatusBarPolarity_switchesAtSlideMidpointAnd3DFlipCrossing() {
        // 1. Horizontal Tab 1 (Light Shelf) -> Tab 2 (Dark PosterWall): stays light at 0.47f, flips dark at 0.48f
        assertEquals(
            true to true,
            com.squartor.reader.resolveEffectiveStatusBarPolarity(
                settledTab = 1,
                selectedTab = 2,
                isTransitioning = true,
                fromTab = 1,
                toTab = 2,
                transitionProgress = 0.47f,
                isLight = true,
                wallFace = com.squartor.reader.ui.screens.StatsWallFace.PosterWall,
                wallFlipProgress = 0f,
                statsStatusBarOverride = false,
                statsDockOverride = false,
                isMainOverlayClear = true,
            ),
        )
        assertEquals(
            false to false,
            com.squartor.reader.resolveEffectiveStatusBarPolarity(
                settledTab = 1,
                selectedTab = 2,
                isTransitioning = true,
                fromTab = 1,
                toTab = 2,
                transitionProgress = 0.48f,
                isLight = true,
                wallFace = com.squartor.reader.ui.screens.StatsWallFace.PosterWall,
                wallFlipProgress = 0f,
                statsStatusBarOverride = false,
                statsDockOverride = false,
                isMainOverlayClear = true,
            ),
        )

        // 2. Horizontal Tab 0 (Light Wash white status icons) -> Tab 1 (Light Shelf dark status icons)
        assertEquals(
            false to true,
            com.squartor.reader.resolveEffectiveStatusBarPolarity(
                settledTab = 0,
                selectedTab = 1,
                isTransitioning = true,
                fromTab = 0,
                toTab = 1,
                transitionProgress = 0.47f,
                isLight = true,
                wallFace = com.squartor.reader.ui.screens.StatsWallFace.PosterWall,
                wallFlipProgress = 0f,
                statsStatusBarOverride = null,
                statsDockOverride = null,
                isMainOverlayClear = true,
            ),
        )
        assertEquals(
            true to true,
            com.squartor.reader.resolveEffectiveStatusBarPolarity(
                settledTab = 0,
                selectedTab = 1,
                isTransitioning = true,
                fromTab = 0,
                toTab = 1,
                transitionProgress = 0.48f,
                isLight = true,
                wallFace = com.squartor.reader.ui.screens.StatsWallFace.PosterWall,
                wallFlipProgress = 0f,
                statsStatusBarOverride = null,
                statsDockOverride = null,
                isMainOverlayClear = true,
            ),
        )

        // 3. Tab 2 3D wall flip (PosterWall -> AnnotationsWall): flips cleanly at exact 90° crossing (0.50f)
        assertEquals(
            false to false,
            com.squartor.reader.resolveEffectiveStatusBarPolarity(
                settledTab = 2,
                selectedTab = 2,
                isTransitioning = false,
                fromTab = -1,
                toTab = -1,
                transitionProgress = 1f,
                isLight = true,
                wallFace = com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall,
                wallFlipProgress = 0.49f,
                statsStatusBarOverride = false,
                statsDockOverride = false,
                isMainOverlayClear = true,
            ),
        )
        assertEquals(
            true to true,
            com.squartor.reader.resolveEffectiveStatusBarPolarity(
                settledTab = 2,
                selectedTab = 2,
                isTransitioning = false,
                fromTab = -1,
                toTab = -1,
                transitionProgress = 1f,
                isLight = true,
                wallFace = com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall,
                wallFlipProgress = 0.50f,
                statsStatusBarOverride = false,
                statsDockOverride = false,
                isMainOverlayClear = true,
            ),
        )
    }

    @Test
    fun settingsSubPage_standardBack_preservesSliderAndDismissesCleanly() {
        var currentStyle by mutableStateOf(
            ReadingStyle(
                glassBlurLevel = 0.50f,
            ),
        )
        val darkPalette = darkAppPalettes[AppThemeId.blue] ?: darkAppPalettes.values.first()

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides currentStyle,
                    LocalVitroBackdrop provides backdrop,
                ) {
                    SettingsScreen(
                        style = currentStyle,
                        fonts = emptyList(),
                        cloudSync = CloudSyncSettings(),
                        storageStats = StorageStats(booksBytes = 0L, cacheBytes = 0L),
                        palette = darkPalette,
                        onUpdateStyle = { currentStyle = it },
                        onToggleBrightness = {},
                        onImportFontClick = {},
                        onDeleteFont = {},
                        onUpdateCloudSync = {},
                        onSyncUpload = {},
                        onSyncDownload = {},
                        onClearCache = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Open 外观与材质 subpage
        composeRule.onNodeWithText("外观与材质").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("深浅模式").assertIsDisplayed()

        // 2. Dragging the blur slider horizontally adjusts blur cleanly
        composeRule.onNodeWithContentDescription("模糊与通透").performScrollTo().performTouchInput {
            swipeRight(startX = width * 0.25f, endX = width * 0.85f, durationMillis = 220L)
        }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        assertTrue(
            "Expected blur slider drag to increase glassBlurLevel beyond 0.50f, got ${currentStyle.glassBlurLevel}",
            currentStyle.glassBlurLevel > 0.65f,
        )
        composeRule.onNodeWithText("深浅模式").assertExists()

        // 3. Back orb dismisses cleanly back to Settings Home
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("深浅模式").assertCountEquals(0)
        composeRule.onNodeWithText("外观与材质").assertIsDisplayed()
    }

    @Test
    fun aboutSubPage_rendersRasterAppIconWithoutAdaptiveIconCrash() {
        val palette = darkAppPalettes[AppThemeId.blue] ?: darkAppPalettes.values.first()
        composeRule.setContent {
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
            ) {
                Box(modifier = Modifier.size(412.dp, 880.dp)) {
                    com.squartor.reader.ui.screens.AboutSubPage(
                        palette = palette,
                        onBack = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SQuartor").assertIsDisplayed()
        composeRule.onNodeWithText("SQuartor Reader").assertDoesNotExist()
        composeRule.onNodeWithText("检查更新").assertIsDisplayed()
        composeRule.onNodeWithText("更新日志").assertIsDisplayed()
        composeRule.onNodeWithText("项目源码").assertIsDisplayed()
        composeRule.onNodeWithText("问题反馈").assertIsDisplayed()
        composeRule.onNodeWithText("日志与配置").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("引用库与开源许可").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("SQuartor 液态流光氛围").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("SQuartor 应用图标").assertIsDisplayed()
        composeRule.onNodeWithText("至今", substring = true).assertDoesNotExist()
    }

    @Test
    fun aboutSubPage_semanticVersionComparisonWorks() {
        assertTrue(com.squartor.reader.ui.screens.compareSemanticVersion("v1.2.0", "1.1.1") > 0)
        assertEquals(0, com.squartor.reader.ui.screens.compareSemanticVersion("v1.1.1", "1.1.1"))
        assertTrue(com.squartor.reader.ui.screens.compareSemanticVersion("1.1.0", "1.1.1") < 0)

        val assets = org.json.JSONArray()
            .put(org.json.JSONObject().put("name", "checksums.txt").put("browser_download_url", "https://example.com/a.txt").put("size", 1024))
            .put(org.json.JSONObject().put("name", "SQuartor-v1.1.3.apk").put("browser_download_url", "https://example.com/SQuartor-v1.1.3.apk").put("size", 30_303_846))
        val picked = com.squartor.reader.ui.screens.selectReleaseApkAsset(assets)
        assertNotNull(picked)
        assertEquals("SQuartor-v1.1.3.apk", picked!!.name)
        assertEquals("https://example.com/SQuartor-v1.1.3.apk", picked.downloadUrl)
        assertEquals("28.9 MB", com.squartor.reader.ui.screens.formatUpdateTransferSize(picked.sizeBytes))
        assertEquals("512 KB", com.squartor.reader.ui.screens.formatUpdateTransferSize(512L * 1024L))
    }

    @Test
    fun settingsFastPropertyMorphOverlay_mountsAndAnimatesWithoutCrash() {
        var showOverlay by mutableStateOf(false)
        var hideForPrep by mutableStateOf(true)
        val anim = androidx.compose.animation.core.Animatable(0f)
        composeRule.setContent {
            val l1 = androidx.compose.ui.graphics.rememberGraphicsLayer()
            val l2 = androidx.compose.ui.graphics.rememberGraphicsLayer()
            val l3 = androidx.compose.ui.graphics.rememberGraphicsLayer()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.fillMaxSize())
                        if (showOverlay) {
                            com.squartor.reader.ui.screens.SettingsFastPropertyMorphOverlay(
                                morphOrigin = Rect(20f, 300f, 400f, 520f),
                                pushPopAnim = anim,
                                isClosingProvider = { false },
                                hideForPrep = hideForPrep,
                                forcePreRaster = false,
                                cardOriginCornerPx = 60f,
                                screenCornerRadiusPx = 110f,
                                isLightPalette = true,
                                originCardShellLayer = l1,
                                isShellRecordedProvider = { false },
                                shellRecordedSizeProvider = { androidx.compose.ui.unit.IntSize(380, 220) },
                                subPageFrozenLayer = l2,
                                isSubPageRecordedProvider = { false },
                                originCardContentLayer = l3,
                                isContentRecordedProvider = { false },
                                contentRecordedSizeProvider = { androidx.compose.ui.unit.IntSize(380, 220) },
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        showOverlay = true
        composeRule.waitForIdle()
        hideForPrep = false
        composeRule.waitForIdle()
        showOverlay = false
        composeRule.waitForIdle()
    }
}
