package com.squartor.reader.ui.screens

import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.novel.OnlineNovelSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverlessNovelTypographyAndRefineTest {

    @Test
    fun parseCoverlessNovelRowDisplay_separatesStatusOriginalTitleAndCompactsStats() {
        val parsed = parseCoverlessNovelRowDisplay(
            title = "邦☆度☆王-少女们的决斗王国-",
            tags = listOf("连载中", "BanG Dream!", "クロスオーバー", "遊戯王"),
            description = "バ☆ン☆ド☆王-少女達の決闘王国-\n总计：43 百度：0 有道：42 GPT：42 Sakura：43",
        )

        assertEquals("连载中", parsed.statusLabel)
        assertEquals(listOf("BanG Dream!", "クロスオーバー", "遊戯王"), parsed.contentTags)
        assertEquals("バ☆ン☆ド☆王-少女達の決闘王国-", parsed.subtitleOrOriginalTitle)
        assertEquals(listOf("总计 43", "有道 42", "GPT 42", "Sakura 43"), parsed.statsParts)
        assertEquals(43, parsed.totalCountHint)
        assertEquals(setOf("有道", "GPT", "Sakura"), parsed.activeEngines)
        assertFalse("Zero-count engines should be compacted out when non-zero engines exist", parsed.statsParts.any { it.startsWith("百度") })
    }

    @Test
    fun parseCoverlessNovelRowDisplay_handlesAllZeroEnginesAndWordCountMetadata() {
        val parsed = parseCoverlessNovelRowDisplay(
            title = "とある境界の万華鏡",
            tags = listOf("已完结", "恋爱", "日常"),
            description = "とある境界の万華鏡\n总计：21 百度：0 有道：0 GPT：0 Sakura：0",
            wordCount = "16.9万字",
            updateDate = "2026-12-07",
        )

        assertEquals("已完结", parsed.statusLabel)
        assertEquals("", parsed.subtitleOrOriginalTitle)
        assertEquals(21, parsed.totalCountHint)
        assertTrue(parsed.activeEngines.isEmpty())
        assertTrue(parsed.statsParts.contains("总计 21"))
        assertFalse("All-zero engine entries must not clutter stats row", parsed.statsParts.any { it.endsWith(" 0") })
        assertTrue(parsed.statsParts.contains("16.9万字"))
        assertTrue(parsed.statsParts.contains("2026-12-07"))
        assertEquals(
            listOf(SingleSearchSortMode.Default, SingleSearchSortMode.LatestUpdated, SingleSearchSortMode.MostContent),
            SingleSearchSortMode.entries.toList(),
        )
    }

    @Test
    fun extractFacetsAndApplyRefine_filtersByStatusEngineRatingAndSortsByCountAndDate() {
        val bookA = VeneraComicSummary(
            sourceKey = "src",
            sourceName = "TestSource",
            id = "a",
            title = "Alpha Tale",
            subtitle = "",
            cover = "",
            tags = listOf("连载中", "TS", "日常"),
            description = "アルファ\n总计：12 百度：0 有道：0 GPT：12 Sakura：0",
        )
        val bookB = VeneraComicSummary(
            sourceKey = "src",
            sourceName = "TestSource",
            id = "b",
            title = "Beta Chronicle",
            subtitle = "",
            cover = "",
            tags = listOf("已完结", "R18", "TS"),
            description = "ベータ\n总计：93 百度：0 有道：0 GPT：0 Sakura：91",
        )
        val bookC = VeneraComicSummary(
            sourceKey = "src",
            sourceName = "TestSource",
            id = "c",
            title = "Gamma Story",
            subtitle = "",
            cover = "",
            tags = listOf("连载中", "冒险"),
            description = "ガンマ",
        )
        val novelsByKey = mapOf(
            "src::a" to OnlineNovelSummary("src", "TestSource", "a", "Alpha Tale", "", "", "", bookA.tags, "", "5万字", "2026-12-05"),
            "src::b" to OnlineNovelSummary("src", "TestSource", "b", "Beta Chronicle", "", "", "", bookB.tags, "", "23万字", "2026-12-07"),
            "src::c" to OnlineNovelSummary("src", "TestSource", "c", "Gamma Story", "", "", "", bookC.tags, "", "12万字", "2026-12-06"),
        )
        val list = listOf(bookA, bookB, bookC)

        val facets = extractSingleSearchFilterFacets(list, novelsByKey)
        assertEquals(listOf("连载中" to 2, "已完结" to 1), facets.statuses)
        assertEquals(setOf("GPT", "Sakura"), facets.engines.map { it.first }.toSet())
        assertEquals(setOf("R18", "一般向"), facets.ratings.map { it.first }.toSet())
        assertEquals("TS", facets.topTags.first().first)

        val onlySakura = applySingleSearchRefine(
            comics = list,
            novelByKey = novelsByKey,
            sortMode = SingleSearchSortMode.Default,
            statusFilter = null,
            engineFilter = "Sakura",
            tagFilter = null,
        )
        assertEquals(listOf("b"), onlySakura.map { it.id })

        val onlyGeneral = applySingleSearchRefine(
            comics = list,
            novelByKey = novelsByKey,
            sortMode = SingleSearchSortMode.LatestUpdated,
            statusFilter = null,
            engineFilter = null,
            tagFilter = "一般向",
        )
        assertEquals(listOf("c", "a"), onlyGeneral.map { it.id })

        val byContent = applySingleSearchRefine(
            comics = list,
            novelByKey = novelsByKey,
            sortMode = SingleSearchSortMode.MostContent,
            statusFilter = null,
            engineFilter = null,
            tagFilter = null,
        )
        // c has 120,000 words, b has total=93 chapters, a has total=12 chapters
        assertEquals(listOf("c", "b", "a"), byContent.map { it.id })

        val noStatus = parseCoverlessNovelRowDisplay("Plain", listOf("魔法"), "简介文本")
        assertNull(noStatus.statusLabel)

        // Single-rating feeds (e.g. only R15 / non-R18 books) must hide the rating facet so
        // non-R18 sources never expose a bogus "R18 (0)" or "R15" filter option.
        val r15Only = listOf(
            VeneraComicSummary(
                sourceKey = "src",
                sourceName = "TestSource",
                id = "r15_1",
                title = "R15 Tale",
                subtitle = "",
                cover = "",
                tags = listOf("连载中", "R15", "TS"),
                description = "总计：50 Sakura：50",
            ),
        )
        val r15Facets = extractSingleSearchFilterFacets(r15Only, emptyMap())
        assertTrue(r15Facets.ratings.isEmpty())
        assertFalse(r15Facets.ratings.any { it.first == "R15" })
    }
}
