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

    @Test
    fun groupAnnotationItemsByBook_consolidatesPerBookAndResolvesMangaBookmarkPages() {
        val now = utcMillis(2026, 11, 25, 12, 0)
        val novel = novelBook(
            id = "n_group",
            title = "魔女之旅 第九卷",
            bookmarks = listOf(
                BookBookmark(
                    id = "bm_n1",
                    chapterIndex = 0,
                    page = 0,
                    pageCount = 1,
                    progress = 0.2,
                    createdAtMillis = utcMillis(2026, 11, 25, 9, 0),
                    snippet = "书签摘录",
                ),
            ),
        )
        val manga = mangaBook(
            id = "m_group",
            title = "总之就是非常想做",
            pageCount = 40,
            bookmarks = listOf(
                BookBookmark(
                    id = "bm_m1",
                    chapterIndex = 36,
                    page = 0,
                    pageCount = 1,
                    progress = 0.96,
                    createdAtMillis = utcMillis(2026, 11, 25, 11, 30),
                    snippet = "第 37 页",
                ),
                BookBookmark(
                    id = "bm_m2",
                    chapterIndex = 13,
                    page = 0,
                    pageCount = 1,
                    progress = 0.35,
                    createdAtMillis = utcMillis(2026, 11, 25, 10, 0),
                    snippet = "第 14 页",
                ),
            ),
        )
        val annotations = mapOf(
            "n_group" to listOf(
                ReaderAnnotation(
                    id = "ann_n1",
                    bookId = "n_group",
                    chapterIndex = 1,
                    startCharOffset = 10,
                    endCharOffset = 30,
                    quoteText = "真亏这个国家",
                    colorArgb = STATS_HIGHLIGHT_SWATCHES[0].argb,
                    createdAtMillis = utcMillis(2026, 11, 25, 11, 0),
                ),
            ),
        )

        val agg = aggregateLibraryAnnotations(
            books = listOf(novel, manga),
            granularity = StatsGranularity.All,
            nowMillis = now,
            annotationsByBook = annotations,
            zoneId = utc,
        )
        val groups = groupAnnotationItemsByBook(agg.items)
        assertEquals(listOf("m_group", "n_group"), groups.map { it.book.id })
        assertTrue(groups[0].isMangaBookmarkOnly)
        assertEquals(2, groups[0].items.size)
        assertEquals("第 37 页", formatMangaBookmarkPageLabel(groups[0].items[0]))
        assertEquals("第 14 页", formatMangaBookmarkPageLabel(groups[0].items[1]))

        assertFalse(groups[1].isMangaBookmarkOnly)
        assertEquals(2, groups[1].items.size)

        // Multi-page chapter bookmark (pageCount > 1) formats using pageIndex + 1 and picks exact image src
        val multiPageItem = groups[0].items[0].copy(chapterIndex = 2, pageIndex = 11, pageCount = 24)
        assertEquals("第 12 页", formatMangaBookmarkPageLabel(multiPageItem))
        assertEquals("img_2", pickBookmarkImageSrc(listOf("img_0", "img_1", "img_2"), pageIndex = 2))
        assertEquals("img_0", pickBookmarkImageSrc(listOf("img_0", "img_1"), pageIndex = 9))
        assertEquals(null, pickBookmarkImageSrc(emptyList(), pageIndex = 0))

        // Alternating Z-zigzag Bento rows: even rows 55:45, odd rows 45:55
        val fiveGroups = (0 until 5).map { idx ->
            groups[0].copy(
                book = novel.copy(id = "b_$idx", title = "Book $idx"),
                bookTitle = "Book $idx",
            )
        }
        val rows = buildStatsTodayBentoRows(fiveGroups)
        assertEquals(3, rows.size)
        assertEquals(STATS_TODAY_BENTO_WIDE_WEIGHT, rows[0].leftWeight, 0.0001f)
        assertEquals(STATS_TODAY_BENTO_NARROW_WEIGHT, rows[0].rightWeight, 0.0001f)
        assertEquals(STATS_TODAY_BENTO_NARROW_WEIGHT, rows[1].leftWeight, 0.0001f)
        assertEquals(STATS_TODAY_BENTO_WIDE_WEIGHT, rows[1].rightWeight, 0.0001f)
        assertEquals(STATS_TODAY_BENTO_WIDE_WEIGHT, rows[2].leftWeight, 0.0001f)
        assertEquals(null, rows[2].right)
    }

    @Test
    fun ios26ZoomEngine_physicsMatchesNativeCurvesAndFloatingGeometry() {
        // 1. Floating Today Modal geometry keeps breathing margins & compact hero height (~208..248dp)
        val phoneModal = computeFloatingTodayModalRect(
            rootWidthPx = 1080f,
            rootHeightPx = 2400f,
            statusBarPx = 108f,
            navBarPx = 66f,
            density = 3f,
        )
        assertEquals(54f, phoneModal.left, 0.5f)
        assertEquals(972f, phoneModal.width, 0.5f)
        assertTrue(phoneModal.top > 108f)
        assertTrue(phoneModal.bottom < 2400f - 66f)
        val heroH = computeFloatingModalHeroHeightDp(phoneModal.height / 3f)
        assertTrue("Compact hero height must prevent low-res cover blowup", heroH in 208f..248f)

        // 2. Push/pop aspect lead/lag (`zoomVerticalProgress`)
        assertTrue(ios26VerticalProgress(0.5f, pushing = true) < 0.5f)
        assertTrue(ios26VerticalProgress(0.5f, pushing = false) > 0.5f)
        assertEquals(0f, ios26VerticalProgress(0f, pushing = true), 0.0001f)
        assertEquals(1f, ios26VerticalProgress(1f, pushing = true), 0.0001f)

        // 3. Pan shrink curve: linear to knee (0.52 -> ~0.6516), rubber-band past knee never drops below 0.37
        assertEquals(1f, ios26PanScale(0f), 0.0001f)
        assertEquals(1f - 0.67f * 0.50f, ios26PanScale(0.50f), 0.001f)
        val deepScale = ios26PanScale(2.5f)
        assertTrue("Scale past knee must stay strictly above minimumScale=0.37", deepScale in 0.371f..0.60f)

        // 4. Cubic fall lag cushions drag behind finger (`t - 0.45*t^3`)
        assertEquals(0.5f - 0.45f * 0.125f, ios26FallFraction(0.5f), 0.001f)

        // 5. Horizontal rubber-band follows at ~0.56 gain near origin and stays under 0.90*width
        val smallCross = ios26CrossAxisOffset(50f, cardWidthPx = 400f)
        assertTrue(smallCross in 24f..28.5f)
        val hugeCross = ios26CrossAxisOffset(4000f, cardWidthPx = 400f)
        assertTrue(hugeCross < 400f * Ios26ZoomSpec.CROSS_AXIS_LIMIT)

        // 6. Pan & BackSwipe commit rules with 120ms velocity projection
        assertFalse(ios26ShouldCommitPan(travelPx = 40f, velocityYPxPerSec = 0f, cardHeightPx = 1000f))
        assertTrue(ios26ShouldCommitPan(travelPx = 180f, velocityYPxPerSec = 0f, cardHeightPx = 1000f))
        assertTrue(ios26ShouldCommitPan(travelPx = 60f, velocityYPxPerSec = 1000f, cardHeightPx = 1000f))
        assertFalse(ios26ShouldCommitBackSwipe(travelPx = 40f, velocityXPxPerSec = 0f, cardWidthPx = 400f))
        assertTrue(ios26ShouldCommitBackSwipe(travelPx = 140f, velocityXPxPerSec = 0f, cardWidthPx = 400f))

        // 7. Interactive pan pivots around grabbed point and reports zero sourceOpacity while held
        val (heldFrame, heldProgress) = ios26PanDismissedFrame(
            restingRect = phoneModal,
            restingProgress = 1f,
            travelPx = 300f,
            horizontalOffsetPx = 40f,
            anchor = androidx.compose.ui.geometry.Offset(phoneModal.center.x, phoneModal.top + 120f),
        )
        assertEquals(0f, heldFrame.sourceOpacity, 0.0001f)
        assertTrue(heldFrame.rect.width < phoneModal.width)
        assertTrue(heldProgress in 0.5f..0.95f)

        // 8. Departure landing allows natural overshoot (u > 1) and fades source in over first 0.45
        val sourceRect = androidx.compose.ui.geometry.Rect(48f, 360f, 520f, 1060f)
        val midLand = ios26DepartureFrame(
            u = 0.225f,
            from = heldFrame,
            toRect = sourceRect,
            toCornerDp = Ios26ZoomSpec.BENTO_CARD_CORNER_DP,
            toSource = true,
        )
        assertEquals(0.5f, midLand.sourceOpacity, 0.01f)
        val overshootLand = ios26DepartureFrame(
            u = 1.03f,
            from = heldFrame,
            toRect = sourceRect,
            toCornerDp = Ios26ZoomSpec.BENTO_CARD_CORNER_DP,
            toSource = true,
        )
        assertTrue(overshootLand.rect.width < sourceRect.width)
        assertEquals(1f, overshootLand.sourceOpacity, 0.0001f)

        // 9. Apple G2 continuous squircle geometry is monotonic, strictly bounded, and degrades cleanly at pill radius
        val geom = com.squartor.reader.ui.glass.computeAppleContinuousCornerGeometry(
            widthPx = 520f,
            heightPx = 700f,
            cornerRadiusPx = Ios26ZoomSpec.BENTO_CARD_CORNER_DP * 3f,
        )
        assertTrue(geom != null)
        assertEquals(0.60f, geom!!.effectiveSmoothing, 0.001f)
        assertTrue(geom.p > geom.c1 && geom.c1 > geom.c2 && geom.c2 > geom.x1 && geom.x1 > geom.y1 && geom.y1 > 0f)
        // Pill radius collapses smoothing cleanly to circular fallback (null)
        assertEquals(
            null,
            com.squartor.reader.ui.glass.computeAppleContinuousCornerGeometry(
                widthPx = 100f,
                heightPx = 100f,
                cornerRadiusPx = 50f,
            ),
        )
    }

    @Test
    fun adaptiveAnnotationItemModalRect_scalesTightlyWithInformationVolume() {
        val now = utcMillis(2026, 12, 18, 22, 30)
        val novel = novelBook("n_adapt", "安达与岛村 第一卷")
        val manga = mangaBook("m_adapt", "总之就是非常想做", pageCount = 40)

        val shortBookmark = StatsAnnotationWallItem(
            key = "bm_short",
            id = "bm_short",
            kind = StatsAnnotationItemKind.Bookmark,
            book = novel,
            bookTitle = novel.title,
            chapterIndex = 0,
            chapterTitle = "第 7 章",
            pageIndex = 0,
            pageCount = 1,
            charOffset = 0,
            progress = 0.42,
            excerptText = "",
            noteText = null,
            customTitle = null,
            highlightColorArgb = null,
            highlightColorIndex = null,
            annotationStyle = null,
            createdAtMillis = now,
            isMangaBook = false,
        )
        val noteItem = shortBookmark.copy(
            key = "note_mid",
            id = "note_mid",
            kind = StatsAnnotationItemKind.Note,
            excerptText = "适合在二楼这个小小的空间偷偷玩，入学至今彼此都不太认真却又莫名在意对方。",
            noteText = "当时有点热血，节奏非常温柔。",
            highlightColorArgb = STATS_HIGHLIGHT_SWATCHES[0].argb,
            highlightColorIndex = 0,
        )
        val hugeQuote = noteItem.copy(
            key = "hl_long",
            id = "hl_long",
            kind = StatsAnnotationItemKind.Highlight,
            excerptText = (1..26).joinToString("\n") { "第 $it 段非常长的精读摘录内容用于验证最大安全视口夹紧与内部滚动能力。" },
            noteText = null,
        )
        val mangaItem = shortBookmark.copy(
            key = "bm_manga",
            id = "bm_manga",
            book = manga,
            bookTitle = manga.title,
            isMangaBook = true,
        )

        val fullModal = computeFloatingTodayModalRect(
            rootWidthPx = 1080f,
            rootHeightPx = 2400f,
            statusBarPx = 108f,
            navBarPx = 66f,
            density = 3f,
        )
        val shortRect = computeAdaptiveAnnotationItemModalRect(
            item = shortBookmark,
            rootWidthPx = 1080f,
            rootHeightPx = 2400f,
            statusBarPx = 108f,
            navBarPx = 66f,
            density = 3f,
        )
        val midRect = computeAdaptiveAnnotationItemModalRect(
            item = noteItem,
            rootWidthPx = 1080f,
            rootHeightPx = 2400f,
            statusBarPx = 108f,
            navBarPx = 66f,
            density = 3f,
        )
        val longRect = computeAdaptiveAnnotationItemModalRect(
            item = hugeQuote,
            rootWidthPx = 1080f,
            rootHeightPx = 2400f,
            statusBarPx = 108f,
            navBarPx = 66f,
            density = 3f,
        )
        val portraitMangaRect = computeAdaptiveAnnotationItemModalRect(
            item = mangaItem,
            rootWidthPx = 1080f,
            rootHeightPx = 2400f,
            statusBarPx = 108f,
            navBarPx = 66f,
            density = 3f,
            mangaPageAspectRatio = 0.70f,
        )
        val landscapeMangaRect = computeAdaptiveAnnotationItemModalRect(
            item = mangaItem,
            rootWidthPx = 1080f,
            rootHeightPx = 2400f,
            statusBarPx = 108f,
            navBarPx = 66f,
            density = 3f,
            mangaPageAspectRatio = 1.40f,
        )

        assertTrue("Short bookmark must stay compact (< 55% of full modal)", shortRect.height < fullModal.height * 0.55f)
        assertTrue("Rich note item must grow taller than bare bookmark", midRect.height > shortRect.height + 80f)
        assertTrue("Long quote must expand taller than mid note and stay inside safe insets", longRect.height > midRect.height)
        assertTrue("Long quote must not exceed safe bounds", longRect.top >= 108f && longRect.bottom <= 2400f - 66f)
        assertTrue("Portrait manga page modal must be taller than landscape manga spread", portraitMangaRect.height > landscapeMangaRect.height + 120f)
        // Vertically centered within safe area
        val safeCenterY = (108f + 20f * 3f + (2400f - 66f - 24f * 3f)) * 0.5f
        assertEquals(safeCenterY, shortRect.center.y, 1.5f)
        assertEquals(safeCenterY, midRect.center.y, 1.5f)
    }

    @Test
    fun scrapbookZoomCrossFadeAlphas_guaranteeZeroBlankDipAndExactEndpointHandoff() {
        // Opening flight: Frame 0 is 100% source, settled is 100% detail, no blank dip anywhere
        val open0 = computeScrapbookZoomCrossFadeAlphas(progress = 0f, pushing = true)
        assertEquals(1f, open0.sourceAlpha, 0.0001f)
        assertEquals(0f, open0.detailAlpha, 0.0001f)
        val open1 = computeScrapbookZoomCrossFadeAlphas(progress = 1f, pushing = true)
        assertEquals(0f, open1.sourceAlpha, 0.0001f)
        assertEquals(1f, open1.detailAlpha, 0.0001f)

        // Closing flight: final landing approach (t <= 0.12) is 100% opaque source card (0 blank tail)
        val close0 = computeScrapbookZoomCrossFadeAlphas(progress = 0f, pushing = false)
        assertEquals(1f, close0.sourceAlpha, 0.0001f)
        assertEquals(0f, close0.detailAlpha, 0.0001f)
        val closeLanding = computeScrapbookZoomCrossFadeAlphas(progress = 0.10f, pushing = false)
        assertEquals(1f, closeLanding.sourceAlpha, 0.0001f)
        assertEquals(0f, closeLanding.detailAlpha, 0.0001f)

        for (step in 0..100) {
            val t = step / 100f
            val pushA = computeScrapbookZoomCrossFadeAlphas(progress = t, pushing = true)
            assertTrue(
                "Opening cross-fade must never dip blank at t=$t (sum=${pushA.sourceAlpha + pushA.detailAlpha})",
                pushA.sourceAlpha + pushA.detailAlpha >= 0.999f,
            )
            val popA = computeScrapbookZoomCrossFadeAlphas(progress = t, pushing = false)
            assertTrue(
                "Closing cross-fade must never dip blank at t=$t (sum=${popA.sourceAlpha + popA.detailAlpha})",
                popA.sourceAlpha + popA.detailAlpha >= 0.999f,
            )
            val landA = computeScrapbookZoomCrossFadeAlphas(
                progress = 0f,
                pushing = false,
                interactiveLandingU = t,
            )
            assertTrue(
                "Interactive landing must never dip blank at u=$t (sum=${landA.sourceAlpha + landA.detailAlpha})",
                landA.sourceAlpha + landA.detailAlpha >= 0.999f,
            )
        }
        val landDone = computeScrapbookZoomCrossFadeAlphas(progress = 0f, pushing = false, interactiveLandingU = 0.85f)
        assertEquals(1f, landDone.sourceAlpha, 0.0001f)
        assertEquals(0f, landDone.detailAlpha, 0.0001f)
    }

    @Test
    fun annotationHeroMorphAlphas_holdCardUntilReaderRevealsAndEliminateCloseWhiteGap() {
        // Opening: card stays 100% opaque while Reader is warming (revealT = 0) and cross-fades cleanly
        assertEquals(1f, com.squartor.reader.computeAnnotationHeroOpenCardAlpha(0f), 0.0001f)
        assertEquals(0f, com.squartor.reader.computeAnnotationHeroOpenCardAlpha(1f), 0.0001f)
        for (step in 0..100) {
            val r = step / 100f
            val cardA = com.squartor.reader.computeAnnotationHeroOpenCardAlpha(r)
            val readerA = r * r * (3f - 2f * r)
            assertTrue(
                "Opening Hero must never drop into blank white gap at revealT=$r (card=$cardA, reader=$readerA)",
                cardA + readerA >= 0.92f,
            )
        }

        // Closing: Reader (0.86->0.30) and Modal Card (0.66->0.22) overlap cleanly with zero dead gap at t=0.50
        val midClose = com.squartor.reader.computeAnnotationHeroCloseAlphas(
            tAvg = 0.50f,
            closeEntryReveal = 1f,
            centerContentVertically = false,
        )
        assertTrue("Reader and modal card must both be visible at tAvg=0.50 (no white flash gap)", midClose.first > 0.15f && midClose.second > 0.15f)
        val landingClose = com.squartor.reader.computeAnnotationHeroCloseAlphas(
            tAvg = 0.20f,
            closeEntryReveal = 1f,
            centerContentVertically = false,
        )
        assertEquals(0f, landingClose.first, 0.0001f)
        assertEquals(1f, landingClose.second, 0.0001f)
    }

    @Test
    fun scrapbookBentoClusters_alternateWideNarrowAndPairTallMangaWithTwoStacked() {
        val now = utcMillis(2026, 12, 18, 23, 30)
        val novel = novelBook("n_bento", "安达与岛村 第一卷")
        val manga = mangaBook("m_bento", "总之就是非常想做", pageCount = 40)
        fun textItem(id: String) = StatsAnnotationWallItem(
            key = id,
            id = id,
            kind = StatsAnnotationItemKind.Highlight,
            book = novel,
            bookTitle = novel.title,
            chapterIndex = 0,
            chapterTitle = "第一章",
            pageIndex = 0,
            pageCount = 1,
            charOffset = 10,
            progress = 0.2,
            excerptText = "摘录 $id",
            noteText = null,
            customTitle = null,
            highlightColorArgb = STATS_HIGHLIGHT_SWATCHES[0].argb,
            highlightColorIndex = 0,
            annotationStyle = AnnotationStyle.highlight,
            createdAtMillis = now,
            isMangaBook = false,
        )
        val mangaItem = textItem("m1").copy(
            kind = StatsAnnotationItemKind.Bookmark,
            book = manga,
            bookTitle = manga.title,
            isMangaBook = true,
        )

        val clusters = buildStatsScrapbookBentoClusters(
            listOf(mangaItem, textItem("t1"), textItem("t2"), textItem("t3"), textItem("t4"), textItem("t5"), textItem("t6"), textItem("t7")),
        )
        assertEquals(4, clusters.size)
        val c0 = clusters[0] as StatsScrapbookBentoCluster.TallMangaWithTwoStacked
        assertTrue(c0.mangaOnLeft)
        assertEquals("m1", c0.manga.id)
        assertEquals("t1", c0.topText.id)
        assertEquals("t2", c0.bottomText.id)

        val c1 = clusters[1] as StatsScrapbookBentoCluster.AlternatingPair
        assertEquals(SCRAPBOOK_BENTO_NARROW_WEIGHT, c1.leftWeight, 0.0001f)
        assertEquals(SCRAPBOOK_BENTO_WIDE_WEIGHT, c1.rightWeight, 0.0001f)

        val c2 = clusters[2] as StatsScrapbookBentoCluster.AlternatingPair
        assertEquals(SCRAPBOOK_BENTO_WIDE_WEIGHT, c2.leftWeight, 0.0001f)
        assertEquals(SCRAPBOOK_BENTO_NARROW_WEIGHT, c2.rightWeight, 0.0001f)

        val c3 = clusters[3] as StatsScrapbookBentoCluster.Solo
        assertEquals("t7", c3.item.id)

        // Neutral card surfaces across all kinds & colors in both Light & Dark modes
        assertEquals(androidx.compose.ui.graphics.Color.White, resolveScrapbookCardSurfaceColor(textItem("t1"), isDark = false))
        assertEquals(androidx.compose.ui.graphics.Color(0xFF17181E), resolveScrapbookCardSurfaceColor(textItem("t1"), isDark = true))
        assertEquals(4, STATS_HIGHLIGHT_SWATCHES.size)
    }
}
