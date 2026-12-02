package com.squartor.reader.ui.screens

import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderChapter
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsAnnotationsWallTest {

    private val utc = ZoneOffset.UTC

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(utc).toEpochMilli()

    private fun novelBook(
        id: String,
        title: String,
        author: String = "测试作者",
        bookmarks: List<BookBookmark> = emptyList(),
    ): BookEntry = BookEntry(
        id = id,
        title = title,
        author = author,
        format = BookFormat.epub,
        bookDir = "/tmp/$id",
        sourcePath = "/tmp/$id.epub",
        importedAtMillis = utcMillis(2025, 1, 1),
        chapters = listOf(
            ReaderChapter(title = "第一章 启程", href = "c1.xhtml", filePath = "c1.xhtml"),
            ReaderChapter(title = "第二章 灰之魔女", href = "c2.xhtml", filePath = "c2.xhtml"),
            ReaderChapter(title = "第三章 终局", href = "c3.xhtml", filePath = "c3.xhtml"),
        ),
        progress = 0.5,
        bookmarks = bookmarks,
    )

    private fun mangaBook(
        id: String,
        title: String,
        pageCount: Int = 60,
        bookmarks: List<BookBookmark> = emptyList(),
    ): BookEntry = BookEntry(
        id = id,
        title = title,
        author = "漫画作者",
        format = BookFormat.epub,
        bookDir = "/tmp/$id",
        sourcePath = "/tmp/$id.epub",
        importedAtMillis = utcMillis(2025, 2, 1),
        chapters = (1..pageCount).map { idx ->
            ReaderChapter(
                title = String.format(Locale.US, "第 %03d 頁", idx),
                href = "p$idx.xhtml",
                filePath = "p$idx.xhtml",
            )
        },
        progress = 0.8,
        bookmarks = bookmarks,
        pureTextCharCount = 0,
    )

    @Test
    fun granularityPeriodFiltering_accuratelyPartitionsWeekMonthYearAndAll() {
        // Anchor: Wednesday 2026-11-25 10:00 UTC -> ISO Week starts Monday 2026-11-23 00:00 UTC
        val now = utcMillis(2026, 11, 25, 10, 0)

        val bmThisWeek = BookBookmark(
            id = "bm_week",
            chapterIndex = 0,
            page = 2,
            pageCount = 10,
            progress = 0.2,
            createdAtMillis = utcMillis(2026, 11, 24, 18, 30),
            snippet = "本周阅读留下的书签",
        )
        val bmLastYear = BookBookmark(
            id = "bm_last_year",
            chapterIndex = 1,
            page = 4,
            pageCount = 10,
            progress = 0.4,
            createdAtMillis = utcMillis(2025, 12, 31, 23, 55),
            snippet = "去年的旧书签",
        )
        val annThisMonth = ReaderAnnotation(
            id = "ann_month",
            bookId = "b1",
            chapterIndex = 1,
            startCharOffset = 120,
            endCharOffset = 148,
            quoteText = "本月但不在本周的划线",
            colorArgb = STATS_HIGHLIGHT_SWATCHES[0].argb,
            createdAtMillis = utcMillis(2026, 11, 10, 9, 0),
        )
        val annThisYear = ReaderAnnotation(
            id = "ann_year",
            bookId = "b1",
            chapterIndex = 2,
            startCharOffset = 40,
            endCharOffset = 88,
            quoteText = "今年六月的伏笔句",
            colorArgb = STATS_HIGHLIGHT_SWATCHES[2].argb,
            noteText = "伏笔回收！",
            createdAtMillis = utcMillis(2026, 6, 15, 8, 0),
        )

        val books = listOf(novelBook("b1", "魔女之旅", bookmarks = listOf(bmThisWeek, bmLastYear)))
        val annotations = mapOf("b1" to listOf(annThisMonth, annThisYear))

        val weekRes = aggregateLibraryAnnotations(
            books = books,
            granularity = StatsGranularity.Week,
            nowMillis = now,
            annotationsByBook = annotations,
            zoneId = utc,
        )
        assertEquals(listOf("bm_week"), weekRes.items.map { it.id })
        assertEquals(1, weekRes.summary.bookmarkCount)
        assertEquals(0, weekRes.summary.highlightCount)
        assertEquals(0, weekRes.summary.noteCount)
        assertEquals(1, weekRes.summary.bookCount)

        val monthRes = aggregateLibraryAnnotations(
            books = books,
            granularity = StatsGranularity.Month,
            nowMillis = now,
            annotationsByBook = annotations,
            zoneId = utc,
        )
        assertEquals(listOf("bm_week", "ann_month"), monthRes.items.map { it.id })
        assertEquals(1, monthRes.summary.bookmarkCount)
        assertEquals(1, monthRes.summary.highlightCount)
        assertEquals(0, monthRes.summary.noteCount)

        val yearRes = aggregateLibraryAnnotations(
            books = books,
            granularity = StatsGranularity.Year,
            nowMillis = now,
            annotationsByBook = annotations,
            zoneId = utc,
        )
        assertEquals(listOf("bm_week", "ann_month", "ann_year"), yearRes.items.map { it.id })
        assertEquals(1, yearRes.summary.bookmarkCount)
        assertEquals(2, yearRes.summary.highlightCount)
        assertEquals(1, yearRes.summary.noteCount)

        val allRes = aggregateLibraryAnnotations(
            books = books,
            granularity = StatsGranularity.All,
            nowMillis = now,
            annotationsByBook = annotations,
            zoneId = utc,
        )
        assertEquals(listOf("bm_week", "ann_month", "ann_year", "bm_last_year"), allRes.items.map { it.id })
        assertEquals(2, allRes.summary.bookmarkCount)
        assertEquals(2, allRes.summary.highlightCount)
        assertEquals(1, allRes.summary.noteCount)
        assertEquals(4, allRes.summary.totalItemCount)

        // Stepping periodOffset = -1 on Year captures 2025 exclusively
        val prevYearRes = aggregateLibraryAnnotations(
            books = books,
            granularity = StatsGranularity.Year,
            nowMillis = now,
            annotationsByBook = annotations,
            periodOffset = -1,
            zoneId = utc,
        )
        assertEquals(listOf("bm_last_year"), prevYearRes.items.map { it.id })
    }

    @Test
    fun kindColorAndBookFiltering_respectsAllCombinationsAndSummaryMetrics() {
        val now = utcMillis(2026, 11, 25, 12, 0)
        val b1 = novelBook(
            id = "b1",
            title = "【测试】银河铁道之夜",
            bookmarks = listOf(
                BookBookmark(
                    id = "bm1",
                    chapterIndex = 0,
                    page = 1,
                    pageCount = 5,
                    progress = 0.25,
                    createdAtMillis = utcMillis(2026, 11, 25, 9, 0),
                    snippet = "银河车站出发",
                ),
            ),
        )
        val b2 = mangaBook(
            id = "b2",
            title = "章魚嗶的原罪",
            bookmarks = listOf(
                BookBookmark(
                    id = "bm2",
                    chapterIndex = 47,
                    page = 0,
                    pageCount = 1,
                    progress = 0.80,
                    createdAtMillis = utcMillis(2026, 11, 25, 11, 0),
                    snippet = "第 048 頁",
                ),
            ),
        )

        val annotations = mapOf(
            "b1" to listOf(
                ReaderAnnotation(
                    id = "hl_amber",
                    bookId = "b1",
                    chapterIndex = 0,
                    startCharOffset = 10,
                    endCharOffset = 30,
                    quoteText = "真正的幸福在哪里呢",
                    style = AnnotationStyle.highlight,
                    colorArgb = STATS_HIGHLIGHT_SWATCHES[0].argb, // index 0 (amber)
                    createdAtMillis = utcMillis(2026, 11, 25, 10, 0),
                ),
                ReaderAnnotation(
                    id = "hl_legacy_green",
                    bookId = "b1",
                    chapterIndex = 1,
                    startCharOffset = 50,
                    endCharOffset = 75,
                    quoteText = "星光照亮铁轨",
                    style = AnnotationStyle.underline,
                    colorArgb = 0xFF7CB88E.toInt(), // legacy green -> canonical index 1
                    createdAtMillis = utcMillis(2026, 11, 25, 10, 15),
                ),
                ReaderAnnotation(
                    id = "note_blue",
                    bookId = "b1",
                    chapterIndex = 2,
                    startCharOffset = 90,
                    endCharOffset = 120,
                    quoteText = "无论去到哪里都要同行",
                    style = AnnotationStyle.wavy,
                    colorArgb = STATS_HIGHLIGHT_SWATCHES[2].argb, // index 2 (blue)
                    noteText = "最催泪的一段对话",
                    createdAtMillis = utcMillis(2026, 11, 25, 10, 30),
                ),
            ),
        )

        // All items in Week
        val all = aggregateLibraryAnnotations(
            books = listOf(b1, b2),
            granularity = StatsGranularity.Week,
            nowMillis = now,
            annotationsByBook = annotations,
            zoneId = utc,
        )
        assertEquals(5, all.items.size)
        assertEquals(2, all.summary.bookmarkCount)
        assertEquals(3, all.summary.highlightCount)
        assertEquals(1, all.summary.noteCount)
        assertEquals(2, all.summary.bookCount)
        assertEquals(listOf("b1", "b2"), all.availableBooks.map { it.id }) // b1 has 4 items, b2 has 1 item
        assertTrue(all.items.first { it.id == "bm2" }.isMangaBook)
        assertFalse(all.items.first { it.id == "bm1" }.isMangaBook)

        // Bookmark filter
        val onlyBookmarks = aggregateLibraryAnnotations(
            books = listOf(b1, b2),
            granularity = StatsGranularity.Week,
            nowMillis = now,
            filterKind = StatsAnnotationFilterKind.Bookmark,
            annotationsByBook = annotations,
            zoneId = utc,
        )
        assertEquals(listOf("bm2", "bm1"), onlyBookmarks.items.map { it.id })
        // Period KPI summary stays complete across kind tabs
        assertEquals(3, onlyBookmarks.summary.highlightCount)

        // Highlight filter includes both pure highlights and highlights with notes
        val onlyHighlights = aggregateLibraryAnnotations(
            books = listOf(b1, b2),
            granularity = StatsGranularity.Week,
            nowMillis = now,
            filterKind = StatsAnnotationFilterKind.Highlight,
            annotationsByBook = annotations,
            zoneId = utc,
        )
        assertEquals(listOf("note_blue", "hl_legacy_green", "hl_amber"), onlyHighlights.items.map { it.id })

        // Note filter returns only items with non-blank noteText
        val onlyNotes = aggregateLibraryAnnotations(
            books = listOf(b1, b2),
            granularity = StatsGranularity.Week,
            nowMillis = now,
            filterKind = StatsAnnotationFilterKind.Note,
            annotationsByBook = annotations,
            zoneId = utc,
        )
        assertEquals(listOf("note_blue"), onlyNotes.items.map { it.id })

        // Color filter (index 1 -> matches legacy green ARGB 0xFF7CB88E and excludes bookmarks)
        val greenOnly = aggregateLibraryAnnotations(
            books = listOf(b1, b2),
            granularity = StatsGranularity.Week,
            nowMillis = now,
            filterKind = StatsAnnotationFilterKind.All,
            highlightColorIndex = 1,
            annotationsByBook = annotations,
            zoneId = utc,
        )
        assertEquals(listOf("hl_legacy_green"), greenOnly.items.map { it.id })

        // Nearest-color fallback resolves arbitrary pink-ish ARGB to index 3 without Android Color APIs
        assertEquals(3, resolveStatsHighlightColorIndex(0xFFE690A8.toInt()))

        // Book filter scopes both items and summary counts to that book
        val onlyBook2 = aggregateLibraryAnnotations(
            books = listOf(b1, b2),
            granularity = StatsGranularity.Week,
            nowMillis = now,
            bookIdFilter = "b2",
            annotationsByBook = annotations,
            zoneId = utc,
        )
        assertEquals(listOf("bm2"), onlyBook2.items.map { it.id })
        assertEquals(1, onlyBook2.summary.bookmarkCount)
        assertEquals(0, onlyBook2.summary.highlightCount)
        assertEquals(1, onlyBook2.summary.bookCount)
        assertEquals(2, onlyBook2.availableBooks.size) // Both books remain selectable in book filter strip
    }

    @Test
    fun isLikelyMangaBookEntry_detectsPerPageMangaVsNovelAndTxt() {
        assertTrue(isLikelyMangaBookEntry(mangaBook("m1", "漫画卷一", pageCount = 24)))
        assertFalse(isLikelyMangaBookEntry(novelBook("n1", "轻小说卷一")))
        val txtBook = novelBook("t1", "纯文本").copy(format = BookFormat.txt)
        assertFalse(isLikelyMangaBookEntry(txtBook))
    }

    @Test
    fun buildAnnotationsMarkdownExport_formatsGroupedMarkdownAndEmptyState() {
        val now = utcMillis(2026, 11, 25, 14, 20)
        val b1 = novelBook(
            id = "b1",
            title = "魔女之旅 01",
            author = "白石定规",
            bookmarks = listOf(
                BookBookmark(
                    id = "bm1",
                    chapterIndex = 1,
                    page = 3,
                    pageCount = 10,
                    progress = 0.42,
                    createdAtMillis = utcMillis(2026, 11, 24, 21, 15),
                    snippet = "旅途本身就是意义所在。",
                    customTitle = "经典开场",
                ),
            ),
        )
        val b2 = mangaBook(
            id = "b2",
            title = "章魚嗶的原罪",
            bookmarks = listOf(
                BookBookmark(
                    id = "bm_manga",
                    chapterIndex = 47,
                    page = 0,
                    pageCount = 1,
                    progress = 0.80,
                    createdAtMillis = utcMillis(2026, 11, 25, 8, 5),
                    snippet = "",
                ),
            ),
        )
        val annotations = mapOf(
            "b1" to listOf(
                ReaderAnnotation(
                    id = "ann1",
                    bookId = "b1",
                    chapterIndex = 1,
                    startCharOffset = 20,
                    endCharOffset = 60,
                    quoteText = "第一行摘录\n第二行摘录",
                    style = AnnotationStyle.highlight,
                    colorArgb = STATS_HIGHLIGHT_SWATCHES[0].argb,
                    noteText = "与卷末首尾呼应。",
                    createdAtMillis = utcMillis(2026, 11, 24, 21, 18),
                ),
            ),
        )

        val agg = aggregateLibraryAnnotations(
            books = listOf(b1, b2),
            granularity = StatsGranularity.All,
            nowMillis = now,
            annotationsByBook = annotations,
            zoneId = utc,
        )
        val md = buildAnnotationsMarkdownExport(
            items = agg.items,
            periodLabel = "全部",
            colorSemantics = mapOf(STATS_HIGHLIGHT_SWATCHES[0].argb to "心爱金句"),
            exportedAtMillis = now,
            zoneId = utc,
        )

        assertTrue(md.contains("# Squartor 阅读标注与书签（全部）"))
        assertTrue(md.contains("- **统计范围**：全部"))
        assertTrue(md.contains("- **导出时间**：2026-11-25 14:20"))
        assertTrue(md.contains("书签 2 · 划线 1 · 想法 1 · 涉及 2 本书"))
        assertTrue(md.contains("## 《章魚嗶的原罪》 · 漫画作者"))
        assertTrue(md.contains("`漫画书签` · 第 48 页"))
        assertTrue(md.contains("## 《魔女之旅 01》 · 白石定规"))
        assertTrue(md.contains("`心爱金句 · 荧光` · 第二章 灰之魔女"))
        assertTrue(md.contains("  > 第一行摘录\n  > 第二行摘录"))
        assertTrue(md.contains("  **想法**：与卷末首尾呼应。"))
        assertTrue(md.contains("  **经典开场**"))

        val emptyMd = buildAnnotationsMarkdownExport(
            items = emptyList(),
            periodLabel = "本周",
            exportedAtMillis = now,
            zoneId = utc,
        )
        assertTrue(emptyMd.contains("# Squartor 阅读标注与书签（本周）"))
        assertTrue(emptyMd.contains("当前筛选条件下暂无书签或标注。"))
    }

    @Test
    fun resolveLibrarySeriesBuckets_reunitesOrphanStraySeriesOverrideIntoNaturalSeries() {
        val vol1Orphan = novelBook("m1", "魔女之旅 第一卷").copy(seriesOverride = "Downloads")
        val vol2 = novelBook("m2", "魔女之旅 第二卷").copy(seriesOverride = "魔女之旅")
        val vol3 = novelBook("m3", "魔女之旅 第三卷").copy(seriesOverride = "魔女之旅")
        val vol4NormalizedOverride = novelBook("m4", "魔女之旅 第四卷").copy(seriesOverride = "魔女之旅 第一卷")
        val ungroupedVol = novelBook("m5", "魔女之旅 第五卷").copy(seriesOverride = com.squartor.reader.model.SERIES_OVERRIDE_UNGROUPED)

        val resolved = resolveLibrarySeriesBuckets(
            listOf(vol1Orphan, vol2, vol3, vol4NormalizedOverride, ungroupedVol),
        )

        val mainKey = resolved.seriesKeyByBookId["m2"]!!
        assertEquals(mainKey, resolved.seriesKeyByBookId["m1"])
        assertEquals(mainKey, resolved.seriesKeyByBookId["m3"])
        assertEquals(mainKey, resolved.seriesKeyByBookId["m4"])
        assertEquals("book:m5", resolved.seriesKeyByBookId["m5"])
        assertEquals("魔女之旅", resolved.seriesTitleByKey[mainKey])
        assertEquals(
            setOf("m1", "m2", "m3", "m4"),
            resolved.seriesBooksByKey[mainKey]?.mapTo(HashSet()) { it.id },
        )
    }

    @Test
    fun adjacentVerticalPopoverPlacement_neverCoversAnnotationCard() {
        val leftCard = androidx.compose.ui.geometry.Rect(45f, 770f, 520f, 1150f)
        val belowLayout = com.squartor.reader.ui.glass.computePopoverParentFrameLayout(
            overlayWf = 1080f,
            overlayHf = 2400f,
            marginPx = 32f,
            fallbackAnchorPx = 120f,
            effectiveWidthPx = 540,
            contentHeightPx = 420,
            directStartRect = null,
            rawAnchor = leftCard,
            overlayOriginInRoot = androidx.compose.ui.geometry.Offset.Zero,
            widthMorphT = 1f,
            heightMorphT = 1f,
            centerT = 1f,
            parentInsetPx = 0f,
            parentRisePx = 0f,
            pParentLayout = 0f,
            placement = com.squartor.reader.ui.glass.VitroPopoverPlacement.AdjacentVertical,
            anchorGapPx = 28f,
            bottomClearancePx = 400f,
        )
        assertTrue("Expected menu below card without overlap: curTop=${belowLayout.curTop}", belowLayout.curTop >= leftCard.bottom + 27f)
        assertEquals(leftCard.left, belowLayout.curLeft, 1f)

        val bottomRightCard = androidx.compose.ui.geometry.Rect(560f, 1520f, 1035f, 1900f)
        val aboveLayout = com.squartor.reader.ui.glass.computePopoverParentFrameLayout(
            overlayWf = 1080f,
            overlayHf = 2400f,
            marginPx = 32f,
            fallbackAnchorPx = 120f,
            effectiveWidthPx = 540,
            contentHeightPx = 420,
            directStartRect = null,
            rawAnchor = bottomRightCard,
            overlayOriginInRoot = androidx.compose.ui.geometry.Offset.Zero,
            widthMorphT = 1f,
            heightMorphT = 1f,
            centerT = 1f,
            parentInsetPx = 0f,
            parentRisePx = 0f,
            pParentLayout = 0f,
            placement = com.squartor.reader.ui.glass.VitroPopoverPlacement.AdjacentVertical,
            anchorGapPx = 28f,
            bottomClearancePx = 400f,
        )
        assertTrue(
            "Expected menu above bottom card without overlap: curBottom=${aboveLayout.curTop + aboveLayout.curH}",
            aboveLayout.curTop + aboveLayout.curH <= bottomRightCard.top - 27f,
        )
        assertEquals(bottomRightCard.right - 540f, aboveLayout.curLeft, 1f)
    }
}
