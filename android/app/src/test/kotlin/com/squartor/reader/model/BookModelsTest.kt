package com.squartor.reader.model

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BookModelsTest {

    @Test
    fun bookEntry_jsonRoundTripPreservesMetadataProgressAndBookmarks() {
        val rawJson = JSONObject(
            """
            {
              "id": "book-42",
              "title": "三体",
              "author": "刘慈欣",
              "format": "epub",
              "bookDir": "/data/books/book-42",
              "sourcePath": "/data/books/book-42/source.epub",
              "importedAt": "2026-10-01T10:15:30",
              "chapters": [
                {"title": "第一章 科学边界", "href": "ch1.xhtml", "filePath": "/data/books/book-42/ch1.xhtml"}
              ],
              "coverPath": "/data/books/book-42/cover.jpg",
              "currentChapterIndex": 0,
              "currentPage": 12,
              "pageCount": 48,
              "progress": 0.42,
              "lastReadAt": "2026-11-12T20:00:00",
              "shelfName": "科幻",
              "wordCount": 210000,
              "seriesOverride": "地球往事",
              "seriesOrder": 1,
              "bookmarks": [
                {"id": "bm-1", "chapterIndex": 0, "chapterTitle": "第一章", "page": 12, "excerpt": "幽灵倒计时"}
              ]
            }
            """.trimIndent(),
        )

        val entry = BookEntry.fromJson(rawJson)
        assertEquals("book-42", entry.id)
        assertEquals("三体", entry.title)
        assertEquals("EPUB", entry.formatLabel)
        assertEquals(1, entry.chapters.size)
        assertEquals(12, entry.currentPage)
        assertEquals(48, entry.pageCount)
        assertEquals(0.42, entry.progress, 0.0001)
        assertEquals("科幻", entry.shelfName)
        assertEquals(210000, entry.wordCount)
        assertEquals("地球往事", entry.seriesOverride)
        assertEquals(1, entry.seriesOrder)
        assertEquals(1, entry.bookmarks.size)

        val roundTripped = BookEntry.fromJson(entry.toJson())
        assertEquals(entry.id, roundTripped.id)
        assertEquals(entry.title, roundTripped.title)
        assertEquals(entry.progress, roundTripped.progress, 0.0001)
        assertEquals(entry.bookmarks.size, roundTripped.bookmarks.size)
        assertNotNull(roundTripped.lastReadAtMillis)
    }

    @Test
    fun bookEntry_sanitizesInvalidDefaultsAndCoercesBounds() {
        val malformed = JSONObject().apply {
            put("id", "bad-1")
            put("title", "")
            put("author", "")
            put("pageCount", -5)
            put("progress", 2.5)
            put("chapters", JSONArray())
        }

        val entry = BookEntry.fromJson(malformed)
        assertEquals("未命名书籍", entry.title)
        assertEquals("未知作者", entry.author)
        assertEquals(1, entry.pageCount)
        assertEquals(1.0, entry.progress, 0.0001)
        assertEquals("正文", entry.safeCurrentChapter.title)
        assertNull(entry.shelfName)
    }

    @Test
    fun helpers_cleanTitleAndFormatStorageBytesAndTimestampsWork() {
        assertEquals("雪中悍刀行", cleanBookTitle("【雪中悍刀行】"))
        assertEquals("剑来", cleanBookTitle("sxsy_org 剑来"))
        assertEquals("剑来", cleanBookTitle("SXSY-ORG   【剑来】"))
        assertEquals("【甲】【乙】", cleanBookTitle("【甲】【乙】"))
        assertEquals("sxsy_org   ", cleanBookTitle("sxsy_org   "))
        assertEquals("普通标题", cleanBookTitle("  普通标题  "))

        assertEquals("512 B", StorageStats.formatBytes(512L))
        assertEquals("2.0 KB", StorageStats.formatBytes(2048L))
        assertEquals("1.5 MB", StorageStats.formatBytes(1572864L))

        val compatStats = StorageStats(booksBytes = 1024L, cacheBytes = 256L)
        assertEquals(1280L, compatStats.totalBytes)
        val detailedStats = StorageStats(
            booksBytes = 1200L,
            cacheBytes = 300L,
            bookFilesBytes = 1000L,
            coversAndFontsBytes = 200L,
            tempAndRenderCacheBytes = 300L,
            metadataBytes = 50L,
        )
        assertEquals(1550L, detailedStats.totalBytes)

        val font = ImportedFont.fromJson(ImportedFont(name = "霞鹜文楷", path = "/fonts/lxgw.ttf").toJson())
        assertEquals("霞鹜文楷", font.name)
        assertEquals("/fonts/lxgw.ttf", font.path)

        val ts = parseIso8601("2026-11-12T21:30:00")
        assertNotNull(ts)
        assertEquals("2026-11-12T21:30:00", formatIso8601(ts!!))
        assertNull(parseIso8601("null"))
    }

    @Test
    fun bookEntry_storageModeDefaultsToManagedCopyForLegacyJsonAndRoundTripsNewFields() {
        val legacyEntry = BookEntry.fromJson(
            JSONObject().apply {
                put("id", "legacy-1")
                put("title", "旧书")
            },
        )
        assertEquals(BookStorageMode.MANAGED_COPY, legacyEntry.storageMode)
        assertNull(legacyEntry.sourceUri)
        assertEquals(0L, legacyEntry.fileSizeBytes)

        val linked = legacyEntry.copy(
            storageMode = BookStorageMode.LINKED_URI,
            sourceUri = "content://com.android.externalstorage.documents/document/primary%3ABooks%2Ftest.epub",
            fileSizeBytes = 123456L,
        )
        val restored = BookEntry.fromJson(linked.toJson())
        assertEquals(BookStorageMode.LINKED_URI, restored.storageMode)
        assertEquals(linked.sourceUri, restored.sourceUri)
        assertEquals(123456L, restored.fileSizeBytes)
        assertNull(legacyEntry.readingOverride)
    }

    @Test
    fun bookEntry_readingOverrideRoundTripsThroughJson() {
        val override = BookReadingOverride(
            fontSize = 23.5f,
            fontWeightValue = 500,
            lineHeight = 2.1f,
            paragraphSpacing = 18f,
            letterSpacing = 0.6f,
            pageMargin = 24f,
            verticalMargin = 40f,
            firstLineIndent = false,
            dimJapaneseText = true,
            fontName = "霞鹜文楷",
            fontPath = "/fonts/lxgw.ttf",
            readingFlow = ReadingFlowMode.curl,
            readerBackground = ReaderBackgroundId.paper,
            autoNightPaper = false,
        )
        val entry = BookEntry(
            id = "book-override-1",
            title = "Test",
            author = "Author",
            format = BookFormat.epub,
            bookDir = "/books/1",
            sourcePath = "/sdcard/1.epub",
            importedAtMillis = 1000L,
            chapters = emptyList(),
            readingOverride = override,
        )
        val restored = BookEntry.fromJson(entry.toJson())
        assertEquals(override, restored.readingOverride)
    }

    @Test
    fun bookBookmarkAndExtendedEntryFields_roundTripAndRemainBackwardCompatible() {
        val bm = BookBookmark(
            id = "bm-99",
            chapterIndex = 3,
            page = 7,
            pageCount = 20,
            progress = 0.35,
            createdAtMillis = 1_700_000_000_000L,
            snippet = "夜风吹过长街，灯火依次亮起。",
            charOffset = 1234,
            fingerprint = "夜风吹过长街灯火依次亮起",
            customTitle = "重逢时刻",
        )
        val restoredBm = BookBookmark.fromJson(bm.toJson())
        assertEquals(1234, restoredBm.charOffset)
        assertEquals("夜风吹过长街灯火依次亮起", restoredBm.fingerprint)
        assertEquals("重逢时刻", restoredBm.customTitle)

        val legacyBm = BookBookmark.fromJson(
            JSONObject("""{"id":"bm-legacy","chapterIndex":1,"page":2,"pageCount":5,"progress":0.4,"snippet":"旧书签"}"""),
        )
        assertEquals(-1, legacyBm.charOffset)
        assertEquals("", legacyBm.fingerprint)
        assertNull(legacyBm.customTitle)

        val entry = BookEntry(
            id = "book-ext-1",
            title = "Ext",
            author = "Author",
            format = BookFormat.epub,
            bookDir = "/books/ext",
            sourcePath = "/sdcard/ext.epub",
            importedAtMillis = 1000L,
            chapters = emptyList(),
            synopsis = "简介",
            publisher = "出版社",
            publishDate = "2026-01-01",
            language = "zh-CN",
            tags = listOf("科幻", "冒险"),
            pureTextCharCount = 12000,
            rating = 4.5f,
            isFavorite = true,
        )
        val restoredEntry = BookEntry.fromJson(entry.toJson())
        assertEquals("简介", restoredEntry.synopsis)
        assertEquals("出版社", restoredEntry.publisher)
        assertEquals("2026-01-01", restoredEntry.publishDate)
        assertEquals("zh-CN", restoredEntry.language)
        assertEquals(listOf("科幻", "冒险"), restoredEntry.tags)
        assertEquals(12000, restoredEntry.pureTextCharCount)
        assertEquals(4.5f, restoredEntry.rating)
        assertEquals(true, restoredEntry.isFavorite)
    }

    @Test
    fun readerAnnotationAndCharacterNote_roundTripJsonCleanly() {
        val ann = ReaderAnnotation(
            id = "a-1",
            bookId = "b-1",
            chapterIndex = 2,
            startCharOffset = 100,
            endCharOffset = 142,
            quoteText = "夜风吹过长街",
            style = AnnotationStyle.wavy,
            colorArgb = 0xFFE07A7A.toInt(),
            noteText = "伏笔回收",
            createdAtMillis = 1_700_000_000_000L,
            updatedAtMillis = 1_700_000_005_000L,
        )
        assertEquals(ann, ReaderAnnotation.fromJson(ann.toJson()))

        val ch = CharacterNote(
            id = "c-1",
            bookId = "b-1",
            name = "八奈见杏菜",
            note = "金发青梅系女主角",
            colorArgb = 0xFF6FA8DC.toInt(),
            createdAtMillis = 1_700_000_000_000L,
        )
        assertEquals(ch, CharacterNote.fromJson(ch.toJson()))
    }
}
