package com.squartor.reader.ui

import androidx.compose.ui.unit.dp
import com.squartor.reader.data.BookMangaDetector
import com.squartor.reader.data.ChineseScriptConversionMode
import com.squartor.reader.data.InlineStyleKind
import com.squartor.reader.data.InlineStyleSpan
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.resolveWeightedProgressPosition
import com.squartor.reader.ui.glass.SimpleSpring
import com.squartor.reader.ui.reader.ComposedPage
import com.squartor.reader.ui.reader.JustifiedDrawRun
import com.squartor.reader.ui.reader.JustifiedLineData
import com.squartor.reader.ui.reader.JustifiedSliceData
import com.squartor.reader.ui.reader.MangaEnhancePreset
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.reader.PageElement
import com.squartor.reader.ui.reader.ReaderBlockItem
import com.squartor.reader.ui.reader.ReaderSearchHighlightState
import com.squartor.reader.ui.reader.ReaderTapAction
import com.squartor.reader.ui.reader.ScrollStreamItem
import com.squartor.reader.ui.reader.buildMangaSpreadSlots
import com.squartor.reader.ui.reader.buildReaderScrollStreamItems
import com.squartor.reader.ui.reader.computeOverallReaderProgress
import com.squartor.reader.ui.reader.computeSearchHighlightRects
import com.squartor.reader.ui.reader.convertReaderBlocksForScript
import com.squartor.reader.ui.reader.findSpreadSlotIndexForPage
import com.squartor.reader.ui.reader.formatMangaBookmarkSubtitle
import com.squartor.reader.ui.reader.resolveReaderHorizontalMarginPx
import com.squartor.reader.ui.reader.resolveReaderImageCornerRadiusDp
import com.squartor.reader.ui.reader.resolveReaderScrollContentPadding
import com.squartor.reader.ui.reader.resolveReaderScrollFooterFadeSpec
import com.squartor.reader.ui.reader.resolveReaderTapAction
import com.squartor.reader.ui.reader.resolveTocAnnotationFilterSlideDirection
import com.squartor.reader.ui.reader.resolveInitialScrollPreloadChapters
import com.squartor.reader.ui.reader.resolveVolumeKeyAdvancesNext
import com.squartor.reader.ui.screens.buildShelfBookBlocks
import com.squartor.reader.ui.screens.cleanFolderSeriesName
import com.squartor.reader.ui.screens.normalizeSeriesBaseTitle
import com.squartor.reader.ui.screens.normalizeSeriesKey
import com.squartor.reader.ui.screens.parseChineseInt
import com.squartor.reader.ui.screens.refreshShelfBlocksIfStructureUnchanged
import com.squartor.reader.ui.screens.selectWaterfallBookIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderTypographyAndShelfTest {

    @Test
    fun applyCjkKinsokuWithSpans_insertsWordJoinersAndPreservesExactSpanSubstrings() {
        val raw = "　　“你好，世界！”——《春日》"
        // Span covering "世界"
        val worldStart = raw.indexOf("世界")
        val spans = listOf(
            InlineStyleSpan(start = worldStart, end = worldStart + 2, kind = InlineStyleKind.BOLD),
        )

        val (kinsoku, remapped) = NativeStaticLayoutPager.applyCjkKinsokuWithSpans(raw, spans)
        val wj = NativeStaticLayoutPager.WORD_JOINER

        // Opening quote “ binds to following char 你
        assertTrue(kinsoku.contains("“${wj}你"))
        // Comma ， binds to preceding char 好
        assertTrue(kinsoku.contains("好${wj}，"))
        // Double em-dash —— binds together
        assertTrue(kinsoku.contains("—${wj}—"))
        // Remapped span still points strictly to "世界"
        assertEquals(1, remapped.size)
        val cleanSpanText = kinsoku.substring(remapped[0].start, remapped[0].end).replace(wj.toString(), "")
        assertEquals("世界", cleanSpanText)
    }

    @Test
    fun computeCjkKernAdjustments_compressesConsecutiveFullwidthPunctuationAcrossWordJoiners() {
        val raw = "他说：“《海边的卡夫卡》很好看”。"
        val (kinsoku, _) = NativeStaticLayoutPager.applyCjkKinsokuWithSpans(raw)
        val adjustments = NativeStaticLayoutPager.computeCjkKernAdjustments(kinsoku)

        // Expect adjustments for ：(before “), 《(after “), and ”(before 。)
        val adjustedChars = adjustments.map { kinsoku[it.index] }.toSet()
        assertTrue(adjustedChars.contains('：'))
        assertTrue(adjustedChars.contains('《'))
        assertTrue(adjustedChars.contains('”'))
        assertTrue(adjustments.all { it.advanceEm in 0.5f..0.7f })
    }

    @Test
    fun simpleSpring_analyticalSolverConvergesStablyEvenUnderLargeFrameStalls() {
        val spring = SimpleSpring(0f)
        spring.springTo(newTarget = 100f, durationMs = 300, bounce = 0.22)
        assertTrue(spring.isActive)

        var sawOvershoot = false
        for (frame in 0 until 120) {
            // Alternate between 120Hz (8.3ms) and heavy 85ms frame stalls
            val dt = if (frame % 7 == 0) 0.085f else 0.0083f
            spring.step(dt)
            assertFalse("Spring value must never be NaN/Infinite", spring.value.isNaN() || spring.value.isInfinite())
            if (spring.value > 100.2f) {
                sawOvershoot = true
            }
            if (!spring.isActive) break
        }

        assertTrue("Underdamped spring with bounce > 0 should exhibit smooth overshoot", sawOvershoot)
        assertFalse("Spring should settle to inactive", spring.isActive)
        assertEquals(100f, spring.value, 0.01f)
    }

    @Test
    fun buildShelfBookBlocks_sortsSeriesVolumesConsistentlyWithoutComparatorAsymmetry() {
        fun book(id: String, title: String) = BookEntry(
            id = id,
            title = title,
            author = "作者甲",
            format = BookFormat.epub,
            bookDir = "/tmp/$id",
            sourcePath = "/tmp/$id/book.epub",
            importedAtMillis = 1000L,
            chapters = emptyList(),
            seriesOverride = "剑来",
        )

        val books = listOf(
            book("b3", "剑来 第三卷"),
            book("b0", "剑来 番外特典"),
            book("b10", "剑来 第10卷"),
            book("b1", "剑来 第一卷"),
            book("b2", "剑来 第2卷"),
        )

        val blocks = buildShelfBookBlocks(books)
        assertEquals(1, blocks.size)
        val orderedIds = blocks.first().books.map { it.id }
        assertEquals(listOf("b1", "b2", "b3", "b10", "b0"), orderedIds)
    }

    @Test
    fun buildShelfBookBlocks_groupsNormalizedSeriesAndPreservesUngroupedEntries() {
        fun book(
            id: String,
            title: String,
            override: String? = null,
            lastRead: Long? = null,
            progress: Double = 0.0,
        ) = BookEntry(
            id = id,
            title = title,
            author = "作者乙",
            format = BookFormat.epub,
            bookDir = "/tmp/$id",
            sourcePath = "/tmp/$id/book.epub",
            importedAtMillis = 1000L,
            lastReadAtMillis = lastRead,
            progress = progress,
            chapters = emptyList(),
            seriesOverride = override,
        )

        val blocks = buildShelfBookBlocks(
            listOf(
                book("m2", "sxsy_org 魔女之旅 第2卷", lastRead = 2000L, progress = 0.2),
                book("m1", "魔女之旅   第1卷", lastRead = 3000L, progress = 0.8),
                book("u1", "魔女之旅 第3卷", override = "__ungrouped__", lastRead = 1500L),
                book("w1", "无职转生 · 01", override = "无职转生", lastRead = 4000L),
                book("w2", "无职转生 · 02", override = "无职转生", lastRead = 1000L),
            ),
        )

        assertEquals(3, blocks.size)
        val majoBlock = blocks.first { it.title == "魔女之旅" && it.books.size == 2 }
        assertEquals(listOf("m1", "m2"), majoBlock.books.map { it.id })
        assertEquals(3000L, majoBlock.lastReadAtMillis)
        assertEquals(0.5, majoBlock.progress, 0.0001)

        val mushokuBlock = blocks.first { it.title == "无职转生" }
        assertEquals(listOf("w1", "w2"), mushokuBlock.books.map { it.id })
        assertEquals(4000L, mushokuBlock.lastReadAtMillis)

        val ungroupedBlock = blocks.first { it.key == "single::u1" }
        assertEquals(1, ungroupedBlock.books.size)
    }

    @Test
    fun findPageIndexForCharOffset_resolvesExactAndBoundaryOffsetsSafely() {
        assertEquals(0, NativeStaticLayoutPager.findPageIndexForCharOffset(emptyList(), 42))

        val pages = listOf(
            ComposedPage(0, "第一章", 0, 3, emptyList(), "p0", startCharOffset = 0, endCharOffset = 120),
            ComposedPage(0, "第一章", 1, 3, emptyList(), "p1", startCharOffset = 120, endCharOffset = 260),
            ComposedPage(0, "第一章", 2, 3, emptyList(), "p2", startCharOffset = 260, endCharOffset = 400),
        )

        assertEquals(0, NativeStaticLayoutPager.findPageIndexForCharOffset(pages, -10))
        assertEquals(0, NativeStaticLayoutPager.findPageIndexForCharOffset(pages, 0))
        assertEquals(0, NativeStaticLayoutPager.findPageIndexForCharOffset(pages, 119))
        assertEquals(1, NativeStaticLayoutPager.findPageIndexForCharOffset(pages, 120))
        assertEquals(1, NativeStaticLayoutPager.findPageIndexForCharOffset(pages, 200))
        assertEquals(2, NativeStaticLayoutPager.findPageIndexForCharOffset(pages, 260))
        assertEquals(2, NativeStaticLayoutPager.findPageIndexForCharOffset(pages, 999))
    }

    @Test
    fun parseChineseInt_handlesArabicChineseUnitsAndEmptyInputsWithoutAllocating() {
        assertEquals(null, parseChineseInt(""))
        assertEquals(null, parseChineseInt("零"))
        assertEquals(42, parseChineseInt("42"))
        assertEquals(1, parseChineseInt("一"))
        assertEquals(10, parseChineseInt("十"))
        assertEquals(14, parseChineseInt("十四"))
        assertEquals(20, parseChineseInt("二十"))
        assertEquals(25, parseChineseInt("廿五"))
        assertEquals(105, parseChineseInt("一百零五"))
        assertEquals(1234, parseChineseInt("壹仟贰佰叁拾肆"))
        assertEquals(null, parseChineseInt("外传"))
    }

    @Test
    fun refreshShelfBlocksIfStructureUnchanged_updatesMetadataInPlaceAndInvalidatesOnStructuralChange() {
        fun mkBook(
            id: String,
            title: String,
            lastRead: Long? = null,
            progress: Double = 0.0,
            override: String? = null,
        ) = BookEntry(
            id = id,
            title = title,
            author = "作者",
            format = BookFormat.epub,
            bookDir = "/tmp/$id",
            sourcePath = "/tmp/$id.epub",
            importedAtMillis = 1000L,
            lastReadAtMillis = lastRead,
            progress = progress,
            chapters = emptyList(),
            seriesOverride = override,
        )

        val initialBooks = listOf(
            mkBook("a1", "魔女之旅 第1卷", lastRead = 1000L, progress = 0.2),
            mkBook("a2", "魔女之旅 第2卷", lastRead = 1000L, progress = 0.0),
            mkBook("s1", "单本", lastRead = 500L, progress = 0.1),
        )
        val initialBlocks = buildShelfBookBlocks(initialBooks)

        // Same reference returns prevBlocks directly
        assertEquals(initialBlocks, refreshShelfBlocksIfStructureUnchanged(initialBooks, initialBooks, initialBlocks))

        // Metadata update (progress + lastReadAtMillis) refreshes block metrics without structural rebuild
        val progressUpdatedBooks = initialBooks.map {
            if (it.id == "a2") it.copy(lastReadAtMillis = 9000L, progress = 0.8) else it
        }
        val refreshed = refreshShelfBlocksIfStructureUnchanged(initialBooks, progressUpdatedBooks, initialBlocks)
        check(refreshed != null)
        assertEquals(9000L, refreshed.first { it.books.size == 2 }.lastReadAtMillis)
        assertEquals(0.5, refreshed.first { it.books.size == 2 }.progress, 0.0001)
        // Unchanged block instance is preserved directly
        assertEquals(initialBlocks.first { it.key == "single::s1" }, refreshed.first { it.key == "single::s1" })

        // Structural change (title/override/book count) returns null so caller performs full rebuild
        val overrideChanged = initialBooks.map {
            if (it.id == "a2") it.copy(seriesOverride = "__ungrouped__") else it
        }
        assertEquals(null, refreshShelfBlocksIfStructureUnchanged(initialBooks, overrideChanged, initialBlocks))
        assertEquals(null, refreshShelfBlocksIfStructureUnchanged(initialBooks, initialBooks.drop(1), initialBlocks))
    }

    @Test
    fun readerProgress_reportsExactOneHundredPercentOnLastPageAndScrollEnd() {
        // Single-chapter 1-page book -> 100%
        assertEquals(
            1.0,
            computeOverallReaderProgress(
                displayChapterIndex = 0,
                currentPageIndex = 0,
                pageCount = 1,
                chapterCount = 1,
            ),
            0.0001,
        )
        // Multi-chapter book ending with a 1-page epilogue/colophon -> 100% (was (N-1)/N before fix)
        assertEquals(
            1.0,
            computeOverallReaderProgress(
                displayChapterIndex = 13,
                currentPageIndex = 0,
                pageCount = 1,
                chapterCount = 14,
            ),
            0.0001,
        )
        // Multi-page final chapter on its final page -> 100%
        assertEquals(
            1.0,
            computeOverallReaderProgress(
                displayChapterIndex = 9,
                currentPageIndex = 7,
                pageCount = 8,
                chapterCount = 10,
            ),
            0.0001,
        )
        // Penultimate page of multi-page final chapter stays < 100%
        assertEquals(
            (9.0 + 6.0 / 7.0) / 10.0,
            computeOverallReaderProgress(
                displayChapterIndex = 9,
                currentPageIndex = 6,
                pageCount = 8,
                chapterCount = 10,
            ),
            0.0001,
        )
        // Scroll mode scrolled all the way to the bottom even when top visible item is earlier -> 100%
        assertEquals(
            1.0,
            computeOverallReaderProgress(
                displayChapterIndex = 12,
                currentPageIndex = 3,
                pageCount = 5,
                chapterCount = 14,
                isScrollAtBookEnd = true,
            ),
            0.0001,
        )
        // AppViewModel helper stays consistent with last-page 1-page chapter
        assertEquals(
            1.0,
            com.squartor.reader.ui.state.AppViewModel.computeReadingProgress(
                chapterCount = 14,
                chapterIndex = 13,
                page = 0,
                pageCount = 1,
            ),
            0.0001,
        )
    }

    @Test
    fun buildShelfBookBlocks_respectsManualSeriesOrderUpdates() {
        fun vol(id: String, title: String, seriesOrder: Int? = null) = BookEntry(
            id = id,
            title = title,
            author = "白石定規",
            format = BookFormat.epub,
            bookDir = "/tmp/$id",
            sourcePath = "/tmp/$id.epub",
            importedAtMillis = 1000L,
            chapters = emptyList(),
            seriesOrder = seriesOrder,
        )

        val defaultOrdered = listOf(
            vol("v2", "魔女之旅 第二卷"),
            vol("v3", "魔女之旅 第三卷"),
            vol("v1", "魔女之旅 第一卷"),
        )
        val initialBlocks = buildShelfBookBlocks(defaultOrdered)
        assertEquals(1, initialBlocks.size)
        assertEquals(listOf("v1", "v2", "v3"), initialBlocks.first().books.map { it.id })

        // Simulates AppViewModel.reorderSeriesBooks(listOf("v3", "v1", "v2")) setting seriesOrder = 0..2
        val reordered = defaultOrdered.map { entry ->
            val rank = when (entry.id) {
                "v3" -> 0
                "v1" -> 1
                else -> 2
            }
            entry.copy(seriesOrder = rank)
        }
        assertEquals(null, refreshShelfBlocksIfStructureUnchanged(defaultOrdered, reordered, initialBlocks))

        val reorderedBlocks = buildShelfBookBlocks(reordered)
        assertEquals(listOf("v3", "v1", "v2"), reorderedBlocks.first().books.map { it.id })
    }

    @Test
    fun buildShelfBookBlocks_groupsAndSortsLightNovelsWithDecimalsFullwidthAndIfVolumes() {
        fun novel(id: String, title: String) = BookEntry(
            id = id,
            title = title,
            author = "伏見つかさ",
            format = BookFormat.epub,
            bookDir = "/tmp/$id",
            sourcePath = "/tmp/$id.epub",
            importedAtMillis = 1000L,
            chapters = emptyList(),
        )

        val makeine = listOf(
            novel("mk85", "败北女角太多了！8.5卷（贴吧搬运版）"),
            novel("mk9", "败北女角太多了！ 9"),
            novel("mk8", "败北女角太多了！ 8"),
            novel("mk1", "败北女角太多了！ 1"),
        )
        val mkBlocks = buildShelfBookBlocks(makeine)
        assertEquals(1, mkBlocks.size)
        assertEquals(listOf("mk1", "mk8", "mk85", "mk9"), mkBlocks.first().books.map { it.id })

        val oreimo = listOf(
            novel("o17", "我的妹妹哪有这么可爱！17 加奈子if"),
            novel("o13", "我的妹妹哪有这么可爱！13 绫濑if　上"),
            novel("o02", "我的妹妹哪有这么可爱！02"),
            novel("o01", "我的妹妹哪有这么可爱！01"),
        )
        val oBlocks = buildShelfBookBlocks(oreimo)
        assertEquals(1, oBlocks.size)
        assertEquals(listOf("o01", "o02", "o13", "o17"), oBlocks.first().books.map { it.id })

        val jpFullwidth = listOf(
            novel("j7", "わたし、二番目の彼女でいいから。７"),
            novel("j8", "わたし、二番目の彼女でいいから。８"),
            novel("a1", "あそびのかんけい"),
            novel("a2", "あそびのかんけい２"),
        )
        val jpBlocks = buildShelfBookBlocks(jpFullwidth)
        assertEquals(2, jpBlocks.size)
        assertEquals(listOf("j7", "j8"), jpBlocks[0].books.map { it.id })
        assertEquals(listOf("a1", "a2"), jpBlocks[1].books.map { it.id })

        assertEquals(
            "我的妹妹哪有这么可爱！",
            cleanFolderSeriesName("我的妹妹哪有这么可爱！1-12+if13-17"),
        )
        assertEquals(
            normalizeSeriesKey("我的妹妹哪有这么可爱！"),
            normalizeSeriesKey(normalizeSeriesBaseTitle("我的妹妹哪有这么可爱！01")),
        )
    }

    @Test
    fun selectWaterfallBookIds_includesUnreadAndReadingAcrossDistinctSeries() {
        fun coveredBook(
            id: String,
            title: String,
            importedAt: Long,
            lastRead: Long? = null,
            progress: Double = 0.0,
        ) = BookEntry(
            id = id,
            title = title,
            author = "作者",
            format = BookFormat.epub,
            bookDir = "/tmp/$id",
            sourcePath = "/tmp/$id.epub",
            coverPath = "/tmp/$id/cover.jpg",
            importedAtMillis = importedAt,
            lastReadAtMillis = lastRead,
            progress = progress,
            chapters = emptyList(),
        )

        val books = buildList {
            // 10 volumes of one active series
            for (v in 1..10) {
                add(coveredBook("ore$v", "我的妹妹哪有这么可爱！$v", importedAt = 1000L + v, lastRead = 9000L - v, progress = 0.2))
            }
            // Active single book
            add(coveredBook("mk1", "败北女角太多了！ 1", importedAt = 2000L, lastRead = 9500L, progress = 0.5))
            // Unread books from distinct series
            add(coveredBook("majo1", "魔女之旅 第一卷", importedAt = 3000L))
            add(coveredBook("majo2", "魔女之旅 第二卷", importedAt = 3001L))
            add(coveredBook("kusuriya1", "药师少女的独语 第一卷", importedAt = 4000L))
            // Book without cover must be skipped
            add(
                coveredBook("nocover", "无封面样本", importedAt = 5000L, lastRead = 9999L).copy(coverPath = null),
            )
        }

        val picked = selectWaterfallBookIds(books, maxCount = 6)
        assertEquals(6, picked.size)
        assertFalse("Coverless books should not be picked", "nocover" in picked)
        assertTrue("Active book should be represented", "mk1" in picked)
        assertTrue("Active series lead should be represented", picked.any { it.startsWith("ore") })
        assertTrue("Unread series majo1 should be represented", "majo1" in picked)
        assertTrue("Unread series kusuriya1 should be represented", "kusuriya1" in picked)
    }

    @Test
    fun readerProgress_weightsByWordCountSoFrontMatterDoesNotInflateFirstChapter() {
        fun ch(title: String, words: Int?) = ReaderChapter(
            title = title,
            href = "$title.xhtml",
            filePath = "/tmp/$title",
            wordCount = words,
        )
        // Simulates 9-chapter light novel: Cover(0 words), Chapter 1(14000 words), ..., Afterword(2000 words)
        val chapters = listOf(
            ch("封面", null),
            ch("第一章 魔法师之国", 14_000),
            ch("第二章", 16_000),
            ch("第三章", 15_000),
            ch("第四章", 15_000),
            ch("第五章", 14_000),
            ch("第六章", 14_000),
            ch("第七章", 10_000),
            ch("后记", 2_000),
        ) // total = 100,000 words

        // Previously turning from Cover (ch 0) onto Chapter 1 page 0 gave 1/9 = 11%!
        // Weighted by wordCount, ch 1 page 0 is 0% (0.0), not 11%.
        val atChapter1Start = computeOverallReaderProgress(
            displayChapterIndex = 1,
            currentPageIndex = 0,
            pageCount = 40,
            chapterCount = chapters.size,
            chapters = chapters,
        )
        assertEquals(0.0, atChapter1Start, 0.0001)

        // Halfway through Chapter 1 (~7,000 / 100,000 = 7%)
        val atChapter1Mid = computeOverallReaderProgress(
            displayChapterIndex = 1,
            currentPageIndex = 20,
            pageCount = 41,
            chapterCount = chapters.size,
            chapters = chapters,
        )
        assertEquals(0.07, atChapter1Mid, 0.0001)

        // Last page of last chapter still yields exact 100%
        assertEquals(
            1.0,
            computeOverallReaderProgress(
                displayChapterIndex = 8,
                currentPageIndex = 4,
                pageCount = 5,
                chapterCount = chapters.size,
                chapters = chapters,
            ),
            0.0001,
        )

        // Scrub target resolves inversely to Chapter 1 halfway (0.07 -> ch 1, frac 0.5)
        val (scrubCh, scrubFrac) = resolveWeightedProgressPosition(
            fraction = 0.07f,
            chapters = chapters,
            chapterCountFallback = chapters.size,
        )
        assertEquals(1, scrubCh)
        assertEquals(0.5f, scrubFrac, 0.001f)
    }

    @Test
    fun autoNightPaper_mapsPureWhiteToPureBlackAndPaperToWarm() {
        val darkPalette = com.squartor.reader.model.darkAppPalettes[com.squartor.reader.model.AppThemeId.wine]!!
        val lightPalette = darkPalette.copy(background = androidx.compose.ui.graphics.Color.White)

        val pureWhiteStyle = com.squartor.reader.model.ReadingStyle(
            readerBackground = com.squartor.reader.model.ReaderBackgroundId.green,
            autoNightPaper = true,
        )
        assertEquals(
            com.squartor.reader.model.ReaderBackgroundId.black,
            com.squartor.reader.ui.reader.resolveEffectiveReaderPalette(pureWhiteStyle, darkPalette).id,
        )
        assertEquals(
            com.squartor.reader.model.ReaderBackgroundId.green,
            com.squartor.reader.ui.reader.resolveEffectiveReaderPalette(pureWhiteStyle, lightPalette).id,
        )

        val warmPaperStyle = com.squartor.reader.model.ReadingStyle(
            readerBackground = com.squartor.reader.model.ReaderBackgroundId.paper,
            autoNightPaper = true,
        )
        assertEquals(
            com.squartor.reader.model.ReaderBackgroundId.warm,
            com.squartor.reader.ui.reader.resolveEffectiveReaderPalette(warmPaperStyle, darkPalette).id,
        )
    }

    @Test
    fun readerTypographyPresets_applyAndMatchWithoutAlteringFontOrPaper() {
        val base = com.squartor.reader.model.ReadingStyle(
            fontSize = 21f,
            fontWeightValue = 500,
            readerBackground = com.squartor.reader.model.ReaderBackgroundId.warm,
            firstLineIndent = false,
            dimJapaneseText = true,
        )
        for (preset in com.squartor.reader.ui.reader.ReaderTypographyPreset.entries) {
            val applied = preset.applyTo(base)
            assertTrue("Preset ${preset.label} should match after applyTo", preset.matches(applied))
            assertEquals(21f, applied.fontSize, 0.001f)
            assertEquals(500, applied.fontWeightValue)
            assertEquals(com.squartor.reader.model.ReaderBackgroundId.warm, applied.readerBackground)
            assertFalse(applied.firstLineIndent)
            assertTrue(applied.dimJapaneseText)
            for (other in com.squartor.reader.ui.reader.ReaderTypographyPreset.entries) {
                if (other != preset) {
                    assertFalse("Preset ${other.label} must not collide with ${preset.label}", other.matches(applied))
                }
            }
        }
    }

    @Test
    fun computeSearchHighlightRects_alignsPixelAccuratelyToJustifiedCjkGlyphX() {
        val wj = NativeStaticLayoutPager.WORD_JOINER
        val logicalLine = "今天的主角正是伊蕾娜。"
        val sliceStartOffset = 10
        val indentPx = 120f
        val charAdvance = 60f
        val justifiedGap = 8f
        val runs = logicalLine.mapIndexed { idx, ch ->
            JustifiedDrawRun(
                text = ch.toString(),
                x = indentPx + idx * (charAdvance + justifiedGap),
                styleBits = 0,
                alphaFactor = 1f,
                startLogicalOffset = sliceStartOffset + idx,
                endLogicalOffset = sliceStartOffset + idx + 1,
                advanceWidth = charAdvance,
            )
        }
        val lineData = JustifiedLineData(
            lineIndex = 0,
            baselineOffsetPx = 54f,
            runs = runs,
        )
        // Expected justified X span for "伊蕾娜" (indices 7..9 -> offsets 17..20)
        val expectedLeftInSlice = indentPx + 7 * (charAdvance + justifiedGap) // 596f (unjustified would be 540f on '是')
        val expectedRightInSlice = indentPx + 9 * (charAdvance + justifiedGap) + charAdvance // 792f

        val directRange = NativeStaticLayoutPager.resolveJustifiedLineRangeX(
            lineData = lineData,
            startLogicalOffset = 17,
            endLogicalOffset = 20,
        )
        check(directRange != null)
        assertEquals(expectedLeftInSlice, directRange.first, 0.01f)
        assertEquals(expectedRightInSlice, directRange.second, 0.01f)

        val slice = PageElement.TextSlice(
            text = "\u3000\u3000今天的主角正是伊蕾娜${wj}。",
            isTitle = false,
            yOffset = 40f,
            height = 72f,
            masterLayout = null,
            startLine = 0,
            endLine = 0,
            cachedWidthPx = 948,
            startCharOffset = sliceStartOffset,
            endCharOffset = sliceStartOffset + logicalLine.length,
            justifiedData = JustifiedSliceData(lines = listOf(lineData), boldTypeface = null),
            hasLeadingIndent = true,
            paraBaseOffset = sliceStartOffset,
        )
        val page = ComposedPage(
            chapterIndex = 2,
            chapterTitle = "第二章",
            pageIndex = 0,
            totalPagesInChapter = 4,
            elements = listOf(slice),
            plainSnippet = logicalLine,
            startCharOffset = sliceStartOffset,
            endCharOffset = sliceStartOffset + logicalLine.length,
        )

        val hMargin = 66
        val topMargin = 120
        val densityPx = 3f
        val padX = 3.5f * densityPx

        // Exact charOffset match
        val rects = computeSearchHighlightRects(
            page = page,
            highlight = ReaderSearchHighlightState(
                chapterIndex = 2,
                charOffset = 17,
                matchLength = 3,
                matchText = "伊蕾娜",
                triggerSeq = 1,
            ),
            horizontalMarginPx = hMargin,
            topMarginPx = topMargin,
            contentWidthPx = 948,
            densityPx = densityPx,
        )
        assertEquals(1, rects.size)
        assertEquals(hMargin + expectedLeftInSlice - padX, rects[0].left, 0.01f)
        assertEquals(hMargin + expectedRightInSlice + padX, rects[0].right, 0.01f)
        // Must not drift left onto preceding character '是' (x = 528f)
        assertTrue(rects[0].left > hMargin + indentPx + 6 * (charAdvance + justifiedGap) + charAdvance * 0.5f)

        // Slightly drifted charOffset still re-anchors cleanly via matchText in logical plain text
        val driftedRects = computeSearchHighlightRects(
            page = page,
            highlight = ReaderSearchHighlightState(
                chapterIndex = 2,
                charOffset = 15,
                matchLength = 3,
                matchText = "伊蕾娜",
                triggerSeq = 2,
            ),
            horizontalMarginPx = hMargin,
            topMarginPx = topMargin,
            contentWidthPx = 948,
            densityPx = densityPx,
        )
        assertEquals(1, driftedRects.size)
        assertEquals(rects[0].left, driftedRects[0].left, 0.01f)
        assertEquals(rects[0].right, driftedRects[0].right, 0.01f)

        // Partial substring inside a merged multi-char justified run interpolates accurately
        val mergedLine = JustifiedLineData(
            lineIndex = 0,
            baselineOffsetPx = 54f,
            runs = listOf(
                JustifiedDrawRun(
                    text = "Elaina",
                    x = 100f,
                    styleBits = 0,
                    alphaFactor = 1f,
                    startLogicalOffset = 0,
                    endLogicalOffset = 6,
                    advanceWidth = 120f,
                ),
            ),
        )
        val subRange = NativeStaticLayoutPager.resolveJustifiedLineRangeX(
            lineData = mergedLine,
            startLogicalOffset = 1,
            endLogicalOffset = 4,
        )
        check(subRange != null)
        assertEquals(120f, subRange.first, 0.01f)
        assertEquals(180f, subRange.second, 0.01f)
    }

    @Test
    fun mangaMode_forcesZeroHorizontalMarginZeroCornersAndSeamlessScrollStitching() {
        assertEquals(0, resolveReaderHorizontalMarginPx(pageMarginDp = 22f, density = 3f, isMangaMode = true))
        assertEquals(66, resolveReaderHorizontalMarginPx(pageMarginDp = 22f, density = 3f, isMangaMode = false))
        assertEquals(0.dp, resolveReaderImageCornerRadiusDp(isMangaMode = true))
        assertEquals(10.dp, resolveReaderImageCornerRadiusDp(isMangaMode = false))

        fun mangaPage(chIdx: Int): ComposedPage = ComposedPage(
            chapterIndex = chIdx,
            chapterTitle = "第 ${chIdx + 1} 頁",
            pageIndex = 0,
            totalPagesInChapter = 1,
            elements = listOf(
                PageElement.ImageSlice(
                    imageSrc = "sq-epub://manga/page_$chIdx.jpg",
                    yOffset = 210f, // Paged-mode vertical centering offset must be stripped in scroll mode
                    height = 1500f,
                    startCharOffset = 0,
                    endCharOffset = 1,
                ),
            ),
            plainSnippet = "第 ${chIdx + 1} 頁",
            startCharOffset = 0,
            endCharOffset = 1,
        )

        val chapters = (0..50).map { idx ->
            ReaderChapter(title = "第 ${idx + 1} 頁", href = "p$idx.xhtml", filePath = "/tmp/p$idx")
        }
        val windowPages = listOf(
            48 to listOf(mangaPage(48)),
            49 to listOf(mangaPage(49)),
            50 to listOf(mangaPage(50)),
        )

        val mangaStream = buildReaderScrollStreamItems(
            chapterPagesInOrder = windowPages,
            chapters = chapters,
            contentWidthPx = 1080,
            contentHeightPx = 1980,
            paragraphSpacingPx = 36,
            density = 3f,
            isMangaMode = true,
            aspectRatioProvider = { src ->
                if (src.endsWith("49.jpg")) 0.50f else 0.72f
            },
        )

        // Zero "第 XX 章" dividers in manga scroll mode
        assertTrue(
            "Manga scroll stream must omit ChapterDivider headers",
            mangaStream.none { it is ScrollStreamItem.ChapterDivider },
        )
        assertEquals(3, mangaStream.size)

        val p48 = mangaStream[0] as ScrollStreamItem.PageBlock
        val p49 = mangaStream[1] as ScrollStreamItem.PageBlock
        val p50 = mangaStream[2] as ScrollStreamItem.PageBlock

        // Full-width aspect-fit heights with zero paragraphSpacingPx and zero top yOffset gap
        assertEquals(1500, p48.naturalHeightPx)
        assertEquals(0f, (p48.page.elements[0] as PageElement.ImageSlice).yOffset, 0.001f)
        assertEquals(1500f, (p48.page.elements[0] as PageElement.ImageSlice).height, 0.001f)

        // Tall strip page (aspect 0.50 -> 2160px > viewport 1980px) keeps exact full-width height seamlessly
        assertEquals(2160, p49.naturalHeightPx)
        assertEquals(0f, (p49.page.elements[0] as PageElement.ImageSlice).yOffset, 0.001f)
        assertEquals(2160f, (p49.page.elements[0] as PageElement.ImageSlice).height, 0.001f)

        assertEquals(1500, p50.naturalHeightPx)
        assertEquals(0f, (p50.page.elements[0] as PageElement.ImageSlice).yOffset, 0.001f)

        // Novel scroll mode still preserves ChapterDivider headers and paragraph spacing
        val novelStream = buildReaderScrollStreamItems(
            chapterPagesInOrder = windowPages,
            chapters = chapters,
            contentWidthPx = 948,
            contentHeightPx = 1980,
            paragraphSpacingPx = 36,
            density = 3f,
            isMangaMode = false,
        )
        assertEquals(3, novelStream.count { it is ScrollStreamItem.ChapterDivider })
        assertEquals(6, novelStream.size)
        val novelBlock = novelStream[1] as ScrollStreamItem.PageBlock
        assertEquals(1746, novelBlock.naturalHeightPx) // 210 + 1500 + 36
    }

    @Test
    fun formatMangaBookmarkSubtitle_avoidsDuplicatePageTitleText() {
        assertEquals(
            "第 48 / 220 页",
            formatMangaBookmarkSubtitle(chapterIndex = 47, totalChapters = 220, displayTitle = "第 048 頁"),
        )
        assertEquals(
            "",
            formatMangaBookmarkSubtitle(chapterIndex = 47, totalChapters = 220, displayTitle = "第 48 / 220 页"),
        )
        assertEquals(
            "第 48 页",
            formatMangaBookmarkSubtitle(chapterIndex = 47, totalChapters = 0, displayTitle = "名场面"),
        )
    }

    @Test
    fun mangaRtlTapAndVolumeKeyMapping_reversesDirectionCleanlyAndKeepsCenterHud() {
        // Default LTR
        assertEquals(
            ReaderTapAction.PreviousPage,
            resolveReaderTapAction(tapXRatio = 0.15f, tapPageTurnEnabled = true, reverseTapPageTurn = false, isMangaRtl = false),
        )
        assertEquals(
            ReaderTapAction.NextPage,
            resolveReaderTapAction(tapXRatio = 0.85f, tapPageTurnEnabled = true, reverseTapPageTurn = false, isMangaRtl = false),
        )
        assertEquals(
            ReaderTapAction.ToggleChrome,
            resolveReaderTapAction(tapXRatio = 0.50f, tapPageTurnEnabled = true, reverseTapPageTurn = false, isMangaRtl = false),
        )

        // Manga RTL: left edge advances to NEXT page, right edge goes to PREVIOUS page
        assertEquals(
            ReaderTapAction.NextPage,
            resolveReaderTapAction(tapXRatio = 0.15f, tapPageTurnEnabled = true, reverseTapPageTurn = false, isMangaRtl = true),
        )
        assertEquals(
            ReaderTapAction.PreviousPage,
            resolveReaderTapAction(tapXRatio = 0.85f, tapPageTurnEnabled = true, reverseTapPageTurn = false, isMangaRtl = true),
        )
        assertEquals(
            ReaderTapAction.ToggleChrome,
            resolveReaderTapAction(tapXRatio = 0.50f, tapPageTurnEnabled = false, reverseTapPageTurn = false, isMangaRtl = true),
        )
        assertEquals(
            ReaderTapAction.None,
            resolveReaderTapAction(tapXRatio = 0.15f, tapPageTurnEnabled = false, reverseTapPageTurn = false, isMangaRtl = true),
        )

        // Volume Down always advances to logical next page in both LTR and Japanese Manga RTL mode
        // unless reverseVolumeKeyPageTurn is explicitly enabled.
        assertTrue(resolveVolumeKeyAdvancesNext(isVolumeUp = false, reverseVolumeKeyPageTurn = false, isMangaRtl = false))
        assertFalse(resolveVolumeKeyAdvancesNext(isVolumeUp = true, reverseVolumeKeyPageTurn = false, isMangaRtl = false))
        assertTrue(resolveVolumeKeyAdvancesNext(isVolumeUp = false, reverseVolumeKeyPageTurn = false, isMangaRtl = true))
        assertFalse(resolveVolumeKeyAdvancesNext(isVolumeUp = true, reverseVolumeKeyPageTurn = false, isMangaRtl = true))
        assertTrue(resolveVolumeKeyAdvancesNext(isVolumeUp = true, reverseVolumeKeyPageTurn = true, isMangaRtl = true))
        assertFalse(resolveVolumeKeyAdvancesNext(isVolumeUp = false, reverseVolumeKeyPageTurn = true, isMangaRtl = true))
    }

    @Test
    fun buildMangaSpreadSlots_handlesCoverWideSpreadsAndRtlVsLtrPairing() {
        // Page 0: cover (portrait)
        // Page 1, 2: portrait pair
        // Page 3: solo portrait immediately before wide spread
        // Page 4: native wide double-page spread (aspect 1.48 > 1.15)
        // Page 5, 6: portrait pair
        // Page 7: trailing odd portrait
        val aspects = listOf(0.70f, 0.70f, 0.72f, 0.70f, 1.48f, 0.70f, 0.71f, 0.70f)

        val rtlSlots = buildMangaSpreadSlots(pageAspectRatios = aspects, rtl = true)
        assertEquals(6, rtlSlots.size)

        // Slot 0: Cover page 0 solo
        assertTrue(rtlSlots[0].isSingleCover)
        assertFalse(rtlSlots[0].isPaired)
        assertEquals(listOf(0), rtlSlots[0].pageIndices)

        // Slot 1: Portrait pair [1, 2] ordered right-to-left (right = 1, left = 2)
        assertTrue(rtlSlots[1].isPaired)
        assertEquals(listOf(1, 2), rtlSlots[1].pageIndices)
        assertEquals(2, rtlSlots[1].leftPageIndex)
        assertEquals(1, rtlSlots[1].rightPageIndex)

        // Slot 2: Page 3 stays solo because Page 4 is a wide double-page spread
        assertFalse(rtlSlots[2].isPaired)
        assertFalse(rtlSlots[2].isWideSpread)
        assertEquals(listOf(3), rtlSlots[2].pageIndices)

        // Slot 3: Page 4 wide double-page spread NEVER split or paired
        assertTrue(rtlSlots[3].isWideSpread)
        assertFalse(rtlSlots[3].isPaired)
        assertEquals(listOf(4), rtlSlots[3].pageIndices)

        // Slot 4: Portrait pair [5, 6] ordered RTL (right = 5, left = 6)
        assertTrue(rtlSlots[4].isPaired)
        assertEquals(6, rtlSlots[4].leftPageIndex)
        assertEquals(5, rtlSlots[4].rightPageIndex)

        // Slot 5: Trailing solo page [7]
        assertFalse(rtlSlots[5].isPaired)
        assertEquals(listOf(7), rtlSlots[5].pageIndices)

        // Lookup maps every logical page index (both halves of paired spreads!) cleanly
        assertEquals(0, findSpreadSlotIndexForPage(rtlSlots, 0))
        assertEquals(1, findSpreadSlotIndexForPage(rtlSlots, 1))
        assertEquals(1, findSpreadSlotIndexForPage(rtlSlots, 2))
        assertEquals(2, findSpreadSlotIndexForPage(rtlSlots, 3))
        assertEquals(3, findSpreadSlotIndexForPage(rtlSlots, 4))
        assertEquals(4, findSpreadSlotIndexForPage(rtlSlots, 5))
        assertEquals(4, findSpreadSlotIndexForPage(rtlSlots, 6))
        assertEquals(5, findSpreadSlotIndexForPage(rtlSlots, 7))

        // LTR ordering flips left/right halves cleanly
        val ltrSlots = buildMangaSpreadSlots(pageAspectRatios = aspects, rtl = false)
        assertEquals(1, ltrSlots[1].leftPageIndex)
        assertEquals(2, ltrSlots[1].rightPageIndex)
        assertEquals(5, ltrSlots[4].leftPageIndex)
        assertEquals(6, ltrSlots[4].rightPageIndex)
    }

    @Test
    fun convertReaderBlocksForScript_convertsNovelTextAndFootnotesWhileSkippingImages() {
        val originalBlocks = listOf(
            ReaderBlockItem(
                kind = "p",
                text = "銀髮魔女打開了書籤與註釋。",
                inlineSpans = listOf(
                    InlineStyleSpan(
                        start = 7,
                        end = 9,
                        kind = InlineStyleKind.FOOTNOTE_REF,
                        noteLabel = "註1",
                        noteContent = "臺灣輕小說原著註解。",
                    ),
                ),
            ),
            ReaderBlockItem(
                kind = "image",
                text = "",
                imageSrc = "sq-epub://book/images/illust_01.jpg",
            ),
        )

        // Original mode returns exact reference without allocation
        assertSame(
            originalBlocks,
            convertReaderBlocksForScript(originalBlocks, ChineseScriptConversionMode.Original),
        )

        val simplified = convertReaderBlocksForScript(originalBlocks, ChineseScriptConversionMode.ToSimplified)
        assertEquals("银发魔女打开了书签与注释。", simplified[0].text)
        assertEquals(7, simplified[0].inlineSpans[0].start)
        assertEquals(9, simplified[0].inlineSpans[0].end)
        assertEquals("注1", simplified[0].inlineSpans[0].noteLabel)
        assertEquals("台湾轻小说原著注解。", simplified[0].inlineSpans[0].noteContent)
        // Image block stays untouched
        assertSame(originalBlocks[1], simplified[1])

        // Preset storage key lookup (3 tiers: Off / Performance / Quality + legacy key migration)
        assertEquals(MangaEnhancePreset.Off, MangaEnhancePreset.fromStorageKey("off"))
        assertEquals(MangaEnhancePreset.Performance, MangaEnhancePreset.fromStorageKey("performance"))
        assertEquals(MangaEnhancePreset.Performance, MangaEnhancePreset.fromStorageKey("subtle"))
        assertEquals(MangaEnhancePreset.Performance, MangaEnhancePreset.fromStorageKey("standard"))
        assertEquals(MangaEnhancePreset.Performance, MangaEnhancePreset.fromStorageKey("unknown"))
        assertEquals(MangaEnhancePreset.Quality, MangaEnhancePreset.fromStorageKey("quality"))
        assertEquals(MangaEnhancePreset.Quality, MangaEnhancePreset.fromStorageKey("CRISP"))
    }

    @Test
    fun mangaScrollFrame0Preload_resolvesFollowUpChaptersAndRespectsBounds() {
        // Manga scroll mode with normal page (~70% viewport height): always preloads N+1 + N+2
        assertEquals(
            listOf(53, 54),
            resolveInitialScrollPreloadChapters(
                currentChapterIndex = 52,
                chapterCount = 220,
                isMangaMode = true,
                isScrollMode = true,
                firstPageHeightPx = 1520,
                screenHeightPx = 2400,
            ),
        )
        // Tall strip page (>= 72% viewport height): preloads N+1 without over-fetching N+2
        assertEquals(
            listOf(53),
            resolveInitialScrollPreloadChapters(
                currentChapterIndex = 52,
                chapterCount = 220,
                isMangaMode = true,
                isScrollMode = true,
                firstPageHeightPx = 1900,
                screenHeightPx = 2400,
            ),
        )
        // Second-to-last & last chapter clamp cleanly
        assertEquals(
            listOf(219),
            resolveInitialScrollPreloadChapters(
                currentChapterIndex = 218,
                chapterCount = 220,
                isMangaMode = true,
                isScrollMode = true,
            ),
        )
        assertTrue(
            resolveInitialScrollPreloadChapters(
                currentChapterIndex = 219,
                chapterCount = 220,
                isMangaMode = true,
                isScrollMode = true,
            ).isEmpty(),
        )
        // Novel mode & Paged mode do not trigger manga scroll follow-up preload
        assertTrue(
            resolveInitialScrollPreloadChapters(
                currentChapterIndex = 5,
                chapterCount = 50,
                isMangaMode = false,
                isScrollMode = true,
            ).isEmpty(),
        )
        assertTrue(
            resolveInitialScrollPreloadChapters(
                currentChapterIndex = 5,
                chapterCount = 50,
                isMangaMode = true,
                isScrollMode = false,
            ).isEmpty(),
        )
    }

    @Test
    fun mangaScrollFooterFadeSpec_minimizesFogOnMangaWhileLeavingNovelsUntouched() {
        // Novel scroll mode remains 100% untouched
        val novelLight = resolveReaderScrollFooterFadeSpec(isScrollMode = true, isMangaMode = false, isPaperDark = false)
        assertTrue(novelLight.hasBackdrop)
        assertEquals(12f, novelLight.topFadePaddingDp, 0.001f)
        assertEquals(0.88f, novelLight.midStopAlpha, 0.001f)
        assertEquals(1.0f, novelLight.bottomStopAlpha, 0.001f)
        assertFalse(novelLight.useLegibleTextShadow)
        assertFalse(novelLight.useCornerPills)

        // Manga scroll mode drops the full-width bottom scrim completely and uses twin compact corner micro-pills
        val mangaLight = resolveReaderScrollFooterFadeSpec(isScrollMode = true, isMangaMode = true, isPaperDark = false)
        assertFalse(mangaLight.hasBackdrop)
        assertEquals(0f, mangaLight.topFadePaddingDp, 0.001f)
        assertEquals(0f, mangaLight.bottomStopAlpha, 0.001f)
        assertFalse(mangaLight.useLegibleTextShadow)
        assertTrue(mangaLight.useCornerPills)

        val mangaDark = resolveReaderScrollFooterFadeSpec(isScrollMode = true, isMangaMode = true, isPaperDark = true)
        assertFalse(mangaDark.hasBackdrop)
        assertEquals(0f, mangaDark.topFadePaddingDp, 0.001f)
        assertEquals(0f, mangaDark.bottomStopAlpha, 0.001f)
        assertFalse(mangaDark.useLegibleTextShadow)
        assertTrue(mangaDark.useCornerPills)

        // Paged mode disables scroll footer fade and corner pills completely
        val pagedManga = resolveReaderScrollFooterFadeSpec(isScrollMode = false, isMangaMode = true, isPaperDark = true)
        assertFalse(pagedManga.hasBackdrop)
        assertFalse(pagedManga.useLegibleTextShadow)
        assertFalse(pagedManga.useCornerPills)
    }

    @Test
    fun lightNovelCoverDoesNotCollapseMarginsAndMangaPreservesFullWidthZeroCorners() {
        val lightNovel = BookEntry(
            id = "ln-cover-regression",
            title = "轻小说：从封面翻到正文",
            author = "作者",
            format = BookFormat.epub,
            bookDir = "/tmp/ln",
            sourcePath = "/tmp/ln/book.epub",
            importedAtMillis = 1000L,
            chapters = List(10) { idx ->
                ReaderChapter(
                    title = if (idx < 3) "彩插 $idx" else "第 ${idx - 2} 章",
                    href = "c$idx.xhtml",
                    filePath = "sq-epub://ln#c$idx.xhtml",
                )
            },
            wordCount = null,
            pureTextCharCount = null,
        )
        val coverSignals = mapOf(
            0 to BookMangaDetector.ChapterContentSignal.ImageOnly,
            1 to BookMangaDetector.ChapterContentSignal.ImageOnly,
            2 to BookMangaDetector.ChapterContentSignal.ImageOnly,
        )
        val novelMangaMode = BookMangaDetector.resolveRuntimeMangaMode(lightNovel, coverSignals)
        assertFalse("Light novel cover/color inserts must not enter Manga Mode", novelMangaMode)

        // Novel keeps full horizontal margins, top safe padding, bottom status-bar clearance, and rounded image corners
        assertEquals(66, resolveReaderHorizontalMarginPx(pageMarginDp = 22f, density = 3f, isMangaMode = novelMangaMode))
        assertEquals(10.dp, resolveReaderImageCornerRadiusDp(isMangaMode = novelMangaMode))
        val novelScrollPad = resolveReaderScrollContentPadding(
            isMangaMode = novelMangaMode,
            pageMarginDp = 22.dp,
            effectiveTopPadding = 64.dp,
            safeBottom = 16.dp,
        )
        assertEquals(22.dp, novelScrollPad.horizontalDp)
        assertEquals(64.dp, novelScrollPad.topDp)
        assertEquals(92.dp, novelScrollPad.bottomDp)

        // True manga keeps 0dp margins, 0dp corners, and edge-to-edge scroll padding
        val trueManga = lightNovel.copy(
            id = "true-manga",
            chapters = List(20) { idx ->
                ReaderChapter(title = "第 ${"%03d".format(idx + 1)} 頁", href = "p$idx.xhtml", filePath = "sq-epub://m#p$idx.xhtml")
            },
        )
        val mangaMode = BookMangaDetector.resolveRuntimeMangaMode(trueManga, emptyMap())
        assertTrue(mangaMode)
        assertEquals(0, resolveReaderHorizontalMarginPx(pageMarginDp = 22f, density = 3f, isMangaMode = mangaMode))
        assertEquals(0.dp, resolveReaderImageCornerRadiusDp(isMangaMode = mangaMode))
        val mangaScrollPad = resolveReaderScrollContentPadding(
            isMangaMode = mangaMode,
            pageMarginDp = 22.dp,
            effectiveTopPadding = 64.dp,
            safeBottom = 16.dp,
        )
        assertEquals(0.dp, mangaScrollPad.horizontalDp)
        assertEquals(0.dp, mangaScrollPad.topDp)
        assertEquals(56.dp, mangaScrollPad.bottomDp)
    }

    @Test
    fun tocAnnotationFilterSlideDirection_tracksTabOrdinalForwardAndBackward() {
        // Moving right: All(0) -> Bookmarks(1) -> Highlights(2) -> Notes(3) slides in from right (+1)
        assertEquals(1, resolveTocAnnotationFilterSlideDirection(initialOrdinal = 0, targetOrdinal = 1))
        assertEquals(1, resolveTocAnnotationFilterSlideDirection(initialOrdinal = 1, targetOrdinal = 2))
        assertEquals(1, resolveTocAnnotationFilterSlideDirection(initialOrdinal = 0, targetOrdinal = 3))
        // Moving left: Notes(3) -> Highlights(2) -> Bookmarks(1) -> All(0) slides in from left (-1)
        assertEquals(-1, resolveTocAnnotationFilterSlideDirection(initialOrdinal = 3, targetOrdinal = 2))
        assertEquals(-1, resolveTocAnnotationFilterSlideDirection(initialOrdinal = 2, targetOrdinal = 1))
        assertEquals(-1, resolveTocAnnotationFilterSlideDirection(initialOrdinal = 3, targetOrdinal = 0))
    }

    @Test
    fun allowsReaderViewportScroll_unlocksChromeBarButLocksModalSheets() {
        assertTrue(
            com.squartor.reader.ui.reader.allowsReaderViewportScroll(
                isClosing = false,
                overlayState = com.squartor.reader.ui.reader.ReaderOverlayState.None,
                isFootnoteOpen = false,
                selectionLocked = false,
                loupeActive = false,
            ),
        )
        assertTrue(
            com.squartor.reader.ui.reader.allowsReaderViewportScroll(
                isClosing = false,
                overlayState = com.squartor.reader.ui.reader.ReaderOverlayState.Chrome,
                isFootnoteOpen = false,
                selectionLocked = false,
                loupeActive = false,
            ),
        )
        for (sheet in listOf(
            com.squartor.reader.ui.reader.ReaderOverlayState.Toc,
            com.squartor.reader.ui.reader.ReaderOverlayState.Settings,
            com.squartor.reader.ui.reader.ReaderOverlayState.Search,
            com.squartor.reader.ui.reader.ReaderOverlayState.PageWheel,
            com.squartor.reader.ui.reader.ReaderOverlayState.ImagesGallery,
            com.squartor.reader.ui.reader.ReaderOverlayState.BookInfo,
            com.squartor.reader.ui.reader.ReaderOverlayState.TtsSettings,
        )) {
            assertFalse(
                "Overlay $sheet must keep viewport scroll locked",
                com.squartor.reader.ui.reader.allowsReaderViewportScroll(
                    isClosing = false,
                    overlayState = sheet,
                    isFootnoteOpen = false,
                    selectionLocked = false,
                    loupeActive = false,
                ),
            )
        }
    }

    @Test
    fun resolveScrollWindowChapters_mangaExpandsAheadAndSkipsEmptyPaginatedChapters() {
        fun pageFor(ch: Int) = listOf(
            ComposedPage(
                chapterIndex = ch,
                chapterTitle = "第 ${ch + 1} 頁",
                pageIndex = 0,
                totalPagesInChapter = 1,
                elements = listOf(
                    PageElement.ImageSlice(
                        imageSrc = "sq-epub://m#p$ch.jpg",
                        yOffset = 0f,
                        height = 1500f,
                        startCharOffset = 0,
                        endCharOffset = 1,
                    ),
                ),
                plainSnippet = "",
                startCharOffset = 0,
                endCharOffset = 1,
            ),
        )
        val pagesMap = HashMap<Int, List<ComposedPage>>().apply {
            for (ch in 0 until 20) {
                // Chapter 5 is a genuinely empty paginated spine wrapper
                put(ch, if (ch == 5) emptyList() else pageFor(ch))
            }
        }
        val window = com.squartor.reader.ui.reader.resolveScrollWindowChapters(
            chapterCount = 20,
            windowStartChapter = 0,
            centerChapter = 1,
            furthestVisibleChapter = 6,
            isMangaMode = true,
            chapterPagesLookup = { pagesMap[it] },
            isChapterPaginated = { pagesMap.containsKey(it) },
            mangaForwardCount = 12,
        )
        val included = window.map { it.first }
        // Must include ch0..ch18 skipping empty ch5 without deadlocking!
        assertEquals(0, included.first())
        assertEquals(18, included.last())
        assertFalse(5 in included)
        assertTrue(6 in included)
        assertTrue(12 in included)
    }

    @Test
    fun computeScrollWindowRebaseIndex_ignoresTailAppendsAndCompensatesHeadShifts() {
        fun item(ch: Int) = ScrollStreamItem.PageBlock(
            chapterIndex = ch,
            pageIndexInChapter = 0,
            pageCountInChapter = 1,
            page = ComposedPage(
                chapterIndex = ch,
                chapterTitle = "第 ${ch + 1} 頁",
                pageIndex = 0,
                totalPagesInChapter = 1,
                elements = emptyList(),
                plainSnippet = "",
                startCharOffset = 0,
                endCharOffset = 1,
            ),
            naturalHeightPx = 1500,
        )
        val before = (0..4).map(::item)
        val afterTailAppend = (0..10).map(::item)
        // Tail append must return null so active scrolling is never interrupted
        org.junit.Assert.assertNull(
            com.squartor.reader.ui.reader.computeScrollWindowRebaseIndex(
                previousStream = before,
                nextStream = afterTailAppend,
                currentFirstVisibleIndex = 3,
            ),
        )
        // Head trim (drop ch0, ch1) shifts ch3 from index 3 -> index 1
        val afterHeadTrim = (2..10).map(::item)
        assertEquals(
            1,
            com.squartor.reader.ui.reader.computeScrollWindowRebaseIndex(
                previousStream = before,
                nextStream = afterHeadTrim,
                currentFirstVisibleIndex = 3,
            ),
        )
    }

    @Test
    fun buildDirectMangaScrollStreamItems_keepsStableFullBookIndicesWithoutShifting() {
        fun pageFor(ch: Int) = listOf(
            ComposedPage(
                chapterIndex = ch,
                chapterTitle = "第 ${ch + 1} 頁",
                pageIndex = 0,
                totalPagesInChapter = 1,
                elements = listOf(
                    PageElement.ImageSlice(
                        imageSrc = "sq-epub://m#p$ch.jpg",
                        yOffset = 0f,
                        height = 1500f,
                        startCharOffset = 0,
                        endCharOffset = 1,
                    ),
                ),
                plainSnippet = "",
                startCharOffset = 0,
                endCharOffset = 1,
            ),
        )
        val loaded = mapOf(
            0 to pageFor(0),
            5 to emptyList(), // empty paginated spine wrapper
            12 to pageFor(12),
        )
        val heights = HashMap<Int, Int>()
        val items = com.squartor.reader.ui.reader.buildDirectMangaScrollStreamItems(
            chapterCount = 20,
            chapterPagesLookup = { loaded[it] },
            isChapterPaginated = { loaded.containsKey(it) },
            contentWidthPx = 1080,
            contentHeightPx = 1980,
            density = 3f,
            cachedChapterHeights = heights,
            aspectRatioProvider = { 0.72f },
        )
        assertEquals(20, items.size)
        for (ch in 0 until 20) {
            assertEquals(ch, items[ch].chapterIndex)
            assertEquals("scroll-ch-$ch-p-0", items[ch].key)
        }
        assertTrue(items[0] is ScrollStreamItem.PageBlock)
        assertEquals(1500, (items[0] as ScrollStreamItem.PageBlock).naturalHeightPx)
        assertTrue(items[5] is ScrollStreamItem.MangaPlaceholder)
        assertEquals(0, (items[5] as ScrollStreamItem.MangaPlaceholder).naturalHeightPx)
        assertTrue(items[8] is ScrollStreamItem.MangaPlaceholder)
        assertTrue((items[8] as ScrollStreamItem.MangaPlaceholder).naturalHeightPx > 0)
        assertTrue(items[12] is ScrollStreamItem.PageBlock)
        assertEquals(1500, heights[12])
    }

    @Test
    fun buildSeriesCloseFlyingEntries_alwaysKeepsLeadCoverAtFrontWithoutExitFlash() {
        fun vol(n: Int) = BookEntry(
            id = "majo-$n",
            title = "魔女之旅 第${n}卷",
            author = "白石定規",
            format = BookFormat.epub,
            bookDir = "/tmp/majo-$n",
            sourcePath = "/tmp/majo-$n.epub",
            importedAtMillis = 1000L + n,
            chapters = emptyList(),
        )
        val v1 = vol(1)
        val v2 = vol(2)
        val v3 = vol(3)
        val v4 = vol(4)
        val v5 = vol(5)
        val panelTop = 200f
        val panelH = 800f
        val fallbackLead = androidx.compose.ui.geometry.Rect(20f, 280f, 120f, 420f)

        // Case 1: Scrolled 1 row down so Vol 1..3 are still in visibleItemsInfo, peeking 25% under top edge (< 42%)
        val peekingRowRect = androidx.compose.ui.geometry.Rect(20f, 95f, 120f, 235f) // 35 / 140 = 25% visible
        val visibleRowRect = androidx.compose.ui.geometry.Rect(20f, 290f, 120f, 430f) // 100% visible
        val peekingEntries = com.squartor.reader.ui.screens.buildSeriesCloseFlyingEntries(
            leadBook = v1,
            resolvedVisible = listOf(
                Triple(0, v1, peekingRowRect),
                Triple(1, v2, peekingRowRect),
                Triple(2, v3, peekingRowRect),
                Triple(3, v4, visibleRowRect),
                Triple(4, v5, visibleRowRect),
            ),
            panelTop = panelTop,
            panelH = panelH,
            targetCornerPx = 12f,
            fallbackLeadTargetRect = fallbackLead,
        )
        assertEquals("Lead cover must be at index 0 as synthetic offscreen lead", v1.id, peekingEntries.first().book.id)
        assertTrue(peekingEntries.first().isOffscreenLead)
        assertEquals("Lead cover must never be duplicated", 1, peekingEntries.count { it.book.id == v1.id })
        assertEquals(listOf(v1.id, v4.id, v5.id), peekingEntries.map { it.book.id })

        // Case 2: Unscrolled (Vol 1 fully visible) -> real lead entry at index 0, isOffscreenLead = false
        val unscrolledEntries = com.squartor.reader.ui.screens.buildSeriesCloseFlyingEntries(
            leadBook = v1,
            resolvedVisible = listOf(
                Triple(0, v1, visibleRowRect),
                Triple(1, v2, visibleRowRect),
            ),
            panelTop = panelTop,
            panelH = panelH,
            targetCornerPx = 12f,
            fallbackLeadTargetRect = fallbackLead,
        )
        assertEquals(v1.id, unscrolledEntries.first().book.id)
        assertFalse(unscrolledEntries.first().isOffscreenLead)
        assertEquals(listOf(v1.id, v2.id), unscrolledEntries.map { it.book.id })

        // Case 3: Deeply scrolled (Vol 1 absent from visibleItemsInfo) -> synthetic lead at index 0
        val deeplyScrolledEntries = com.squartor.reader.ui.screens.buildSeriesCloseFlyingEntries(
            leadBook = v1,
            resolvedVisible = listOf(
                Triple(0, v4, visibleRowRect),
                Triple(1, v5, visibleRowRect),
            ),
            panelTop = panelTop,
            panelH = panelH,
            targetCornerPx = 12f,
            fallbackLeadTargetRect = fallbackLead,
        )
        assertEquals(v1.id, deeplyScrolledEntries.first().book.id)
        assertTrue(deeplyScrolledEntries.first().isOffscreenLead)
        assertEquals(listOf(v1.id, v4.id, v5.id), deeplyScrolledEntries.map { it.book.id })
    }

    @Test
    fun optionASeriesBento_shortTitleAndFlushHeroGeometry_arePixelExact() {
        assertEquals(
            "第一卷",
            com.squartor.reader.ui.screens.formatSeriesVolumeShortTitle("玩乐关系 第一卷", "玩乐关系"),
        )
        assertEquals(
            "第 01 卷",
            com.squartor.reader.ui.screens.formatSeriesVolumeShortTitle("魔女之旅 01", "魔女之旅"),
        )
        assertEquals(
            "第02卷",
            com.squartor.reader.ui.screens.formatSeriesVolumeShortTitle("玩乐关系 · 第02卷", "玩乐关系"),
        )
        assertEquals(
            "安达与岛村 第一卷",
            com.squartor.reader.ui.screens.formatSeriesVolumeShortTitle("安达与岛村 第一卷", "轻小说合集"),
        )

        val density = androidx.compose.ui.unit.Density(3f)
        val panelWidthPx = 379f * 3f
        val threePlus = com.squartor.reader.ui.screens.computeSeriesBentoMetrics(
            bookCount = 6,
            panelWidthPx = panelWidthPx,
            density = density,
        )
        assertFalse(threePlus.isTwoBookLayout)
        // Left Hero spans exact 2 columns + 1 gap; bottom baseline aligns 0.00px flush with Vol 2 + Vol 3 stack
        assertEquals(
            threePlus.colWidthPx * 2f + threePlus.gapPx,
            threePlus.heroWidthPx,
            0.01f,
        )
        assertEquals(
            threePlus.smallTileHeightPx * 2f + threePlus.gapPx,
            threePlus.bentoBlockHeightPx,
            0.01f,
        )
        val heroAspect = threePlus.heroWidthPx / threePlus.heroCoverHeightPx
        assertTrue("Expected hardcover portrait ratio for Hero cover, got $heroAspect", heroAspect in 0.62f..0.74f)
        assertEquals(24f * 3f, threePlus.captionTotalHeightPx, 0.01f)

        // Mixed-collection 2-line caption mode also aligns Hero flush with Vol 2 + Vol 3
        val mixedThreePlus = com.squartor.reader.ui.screens.computeSeriesBentoMetrics(
            bookCount = 6,
            panelWidthPx = panelWidthPx,
            density = density,
            isCompactCaption = false,
        )
        assertEquals(com.squartor.reader.ui.screens.SERIES_BENTO_FULL_CAPTION_HEIGHT_DP * 3f, mixedThreePlus.captionTotalHeightPx, 0.01f)
        assertEquals(
            mixedThreePlus.smallTileHeightPx * 2f + mixedThreePlus.gapPx,
            mixedThreePlus.bentoBlockHeightPx,
            0.01f,
        )

        val twoBooks = com.squartor.reader.ui.screens.computeSeriesBentoMetrics(
            bookCount = 2,
            panelWidthPx = panelWidthPx,
            density = density,
        )
        assertTrue(twoBooks.isTwoBookLayout)
        assertEquals(
            "Expected 2-book Option A symmetrical 50/50 equal cover widths",
            twoBooks.heroWidthPx,
            twoBooks.twoBookRightWidthPx,
            0.01f,
        )
        assertEquals(
            "Expected 2-book Option A symmetrical equal cover heights",
            twoBooks.heroCoverHeightPx,
            twoBooks.twoBookRightCoverHeightPx,
            0.01f,
        )
        assertEquals(
            twoBooks.innerWidthPx - twoBooks.gapPx,
            twoBooks.heroWidthPx + twoBooks.twoBookRightWidthPx,
            0.05f,
        )

        // Universal collection caption & subtitle helpers (single-author series vs mixed-author folder)
        val sameAuthorVol1 = BookEntry(
            id = "b1", title = "魔女之旅 第一卷", author = "白石定规",
            format = BookFormat.epub, bookDir = "/tmp/1", sourcePath = "/tmp/1.epub",
            importedAtMillis = 1L, progress = 1.0, lastReadAtMillis = 100L, chapters = emptyList(),
        )
        val sameAuthorVol2 = BookEntry(
            id = "b2", title = "魔女之旅 第九卷", author = "白石定规",
            format = BookFormat.epub, bookDir = "/tmp/2", sourcePath = "/tmp/2.epub",
            importedAtMillis = 2L, progress = 0.61, lastReadAtMillis = 200L, chapters = emptyList(),
        )
        val differentAuthorBook = BookEntry(
            id = "b3", title = "关于我转生变成史莱姆这档事", author = "伏瀬",
            format = BookFormat.epub, bookDir = "/tmp/3", sourcePath = "/tmp/3.epub",
            importedAtMillis = 3L, progress = 0.0, lastReadAtMillis = null, chapters = emptyList(),
        )
        assertTrue(
            com.squartor.reader.ui.screens.usesCompactSingleLineSeriesCaptions(
                listOf(sameAuthorVol1, sameAuthorVol2),
                "魔女之旅",
            ),
        )
        assertFalse(
            com.squartor.reader.ui.screens.usesCompactSingleLineSeriesCaptions(
                listOf(sameAuthorVol1, differentAuthorBook),
                "周末书单",
            ),
        )
        assertEquals(
            "白石定规 · 2 本",
            com.squartor.reader.ui.screens.formatSeriesCollectionSubtitle(listOf(sameAuthorVol1, sameAuthorVol2)),
        )
        assertEquals(
            "2 本 · 已读完 1 本",
            com.squartor.reader.ui.screens.formatSeriesCollectionSubtitle(listOf(sameAuthorVol1, differentAuthorBook)),
        )
    }
}
