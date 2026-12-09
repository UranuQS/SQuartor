package com.squartor.reader.data

import android.app.Application
import com.squartor.reader.comic.RemoteComicMeta
import com.squartor.reader.comic.VeneraCookie
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.novel.RemoteNovelMeta
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WebDavCloudSyncV2Test {

    @Test
    fun reinstallLocalBooksBeforeDownload_restoresReadingStateAndMapsStatsToNewBookIds() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)

        val oldLocalBook = BookEntry(
            id = "old-uuid-1001",
            title = "雪国物语",
            author = "川端",
            format = BookFormat.epub,
            bookDir = "/old/books/1001",
            sourcePath = "/storage/emulated/0/Books/snow_country.epub",
            importedAtMillis = 1_700_000_000_000L,
            chapters = listOf(
                ReaderChapter("序章", "c0", "c0"),
                ReaderChapter("第一章", "c1", "c1"),
                ReaderChapter("第二章", "c2", "c2"),
                ReaderChapter("第三章", "c3", "c3"),
            ),
            currentChapterIndex = 3,
            currentPage = 14,
            pageCount = 22,
            progress = 0.64,
            lastReadAtMillis = 1_750_000_123_000L,
            startedAtMillis = 1_749_000_000_000L,
            finishedAtMillis = 1_750_000_500_000L,
            shelfName = "日本文学",
            extraShelfNames = listOf("收藏佳作"),
            seriesOverride = "经典文库",
            seriesOrder = 2,
            rating = 4.5f,
            isFavorite = true,
            fileSizeBytes = 1_234_567L,
            sourceSha256 = "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789",
            bookmarks = listOf(
                BookBookmark(
                    id = "bm-1",
                    chapterIndex = 2,
                    page = 5,
                    pageCount = 10,
                    progress = 0.42,
                    createdAtMillis = 1_750_000_000_000L,
                    snippet = "穿过县界长长的隧道",
                ),
            ),
        )

        val payload = repo.buildCloudSyncPayload(
            books = listOf(oldLocalBook),
            shelves = listOf("日本文学", "收藏佳作"),
            readingStats = mapOf("old-uuid-1001" to mapOf("2026-12-08" to 1800, "2026-12-09" to 900)),
        )
        assertEquals(2, payload.optInt("schema"))
        // Must NOT include annotations or local book file binary content
        assertFalse(payload.has("annotations"))
        assertFalse(payload.has("characterNotes"))

        // Simulate fresh reinstall: brand-new random UUID, lazy empty chapters list, renamed path, unread state
        val freshlyReimportedBook = BookEntry(
            id = "new-uuid-9999",
            title = "雪国物语",
            author = "川端",
            format = BookFormat.epub,
            bookDir = "/new/books/9999",
            sourcePath = "/storage/emulated/0/Download/renamed_copy.epub",
            importedAtMillis = 1_760_000_000_000L,
            chapters = emptyList(), // lazy chapters not opened yet!
            currentChapterIndex = 0,
            currentPage = 0,
            pageCount = 1,
            progress = 0.0,
            lastReadAtMillis = null,
            fileSizeBytes = 1_234_567L,
            sourceSha256 = "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789",
        )

        val merged = repo.mergeCloudSyncPayload(
            payload = payload,
            localBooks = listOf(freshlyReimportedBook),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
        )

        assertTrue(merged.booksChanged)
        assertTrue(merged.shelvesChanged)
        assertTrue(merged.readingStatsChanged)
        assertEquals(listOf("日本文学", "收藏佳作"), merged.shelves)

        val restored = merged.books.single()
        assertEquals("new-uuid-9999", restored.id)
        // Chapter index must NOT be clamped to 0 on lazy empty chapters!
        assertEquals(3, restored.currentChapterIndex)
        assertEquals(14, restored.currentPage)
        assertEquals(22, restored.pageCount)
        assertEquals(0.64, restored.progress, 0.0001)
        assertEquals(1_750_000_123_000L, restored.lastReadAtMillis)
        assertEquals(1_749_000_000_000L, restored.startedAtMillis)
        assertEquals(1_750_000_500_000L, restored.finishedAtMillis)
        assertEquals("日本文学", restored.shelfName)
        assertEquals(listOf("收藏佳作"), restored.extraShelfNames)
        assertEquals("经典文库", restored.seriesOverride)
        assertEquals(2, restored.seriesOrder)
        assertEquals(4.5f, restored.rating)
        assertTrue(restored.isFavorite)
        assertEquals(1, restored.bookmarks.size)

        // Stats must be remapped onto NEW book ID (and dead old UUID must NOT pollute live stats!)
        assertEquals(mapOf("2026-12-08" to 1800, "2026-12-09" to 900), merged.readingStats["new-uuid-9999"])
        assertNull(merged.readingStats["old-uuid-1001"])
    }

    @Test
    fun downloadBeforeReimport_stagesPendingLocalBooksReconstructsOnlineBooksAndBackfillsOnImport() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        repo.savePendingCloudBooks(emptyList())

        val oldLocalBook = BookEntry(
            id = "old-local-77",
            title = "轻小说第一卷",
            author = "某作者",
            format = BookFormat.epub,
            bookDir = "/old/books/77",
            sourcePath = "/sdcard/Books/vol1.epub",
            importedAtMillis = 1_700_000_000_000L,
            chapters = listOf(ReaderChapter("Ch1", "1", "1"), ReaderChapter("Ch2", "2", "2")),
            currentChapterIndex = 1,
            currentPage = 9,
            pageCount = 18,
            progress = 0.55,
            lastReadAtMillis = 1_755_000_000_000L,
            shelfName = "在读轻小说",
            fileSizeBytes = 512_000L,
        )
        val onlineComic = BookEntry(
            id = "webcomic_sample_01",
            title = "测试在线漫画",
            author = "漫画家",
            format = BookFormat.webComic,
            bookDir = "/old/books/webcomic_sample_01",
            sourcePath = "webcomic://demo_src/comic_42",
            importedAtMillis = 1_740_000_000_000L,
            chapters = listOf(ReaderChapter("第1话", "ep1", ""), ReaderChapter("第2话", "ep2", "")),
            currentChapterIndex = 1,
            currentPage = 4,
            pageCount = 20,
            progress = 0.72,
            lastReadAtMillis = 1_756_000_000_000L,
            shelfName = "追更漫画",
            remoteComicMeta = RemoteComicMeta(
                sourceKey = "demo_src",
                sourceName = "DemoComic",
                comicId = "comic_42",
                coverUrl = "https://example.com/cover.jpg",
                tags = listOf("校园", "日常"),
                description = "示例简介",
            ),
        )

        val payload = repo.buildCloudSyncPayload(
            books = listOf(oldLocalBook, onlineComic),
            shelves = listOf("在读轻小说", "追更漫画"),
            readingStats = mapOf(
                "old-local-77" to mapOf("2026-12-09" to 2400),
                "webcomic_sample_01" to mapOf("2026-12-09" to 600),
            ),
        )

        // Step 1: Fresh install downloads WebDAV BEFORE importing any local books
        val merged = repo.mergeCloudSyncPayload(
            payload = payload,
            localBooks = emptyList(),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
        )

        // Online comic is immediately reconstructed with its reading stats!
        assertEquals(1, merged.books.size)
        val restoredComic = merged.books.single()
        assertEquals("webcomic_sample_01", restoredComic.id)
        assertEquals(BookFormat.webComic, restoredComic.format)
        assertEquals(0.72, restoredComic.progress, 0.0001)
        assertEquals("追更漫画", restoredComic.shelfName)
        assertEquals(mapOf("2026-12-09" to 600), merged.readingStats["webcomic_sample_01"])

        // Unmatched local book is captured for deferred backfill!
        assertEquals(1, merged.unmatchedRemoteLocalBooks.size)
        repo.mergeAndSavePendingCloudBooks(merged.unmatchedRemoteLocalBooks)
        assertEquals(1, repo.loadPendingCloudBooks().size)

        // Uploading before re-importing local books must preserve pending remote local books!
        val reUploaded = repo.buildCloudSyncPayload(
            books = merged.books,
            shelves = merged.shelves,
            readingStats = merged.readingStats,
            pendingRemoteLocalBooks = repo.loadPendingCloudBooks(),
        )
        assertEquals(2, reUploaded.getJSONArray("books").length())

        // Step 2: User re-imports the local EPUB later -> automatic backfill fires!
        val reimportedLater = BookEntry(
            id = "fresh-local-888",
            title = "轻小说第一卷",
            author = "某作者",
            format = BookFormat.epub,
            bookDir = "/new/books/888",
            sourcePath = "/sdcard/Books/vol1.epub",
            importedAtMillis = 1_760_000_000_000L,
            chapters = emptyList(),
            progress = 0.0,
            lastReadAtMillis = null,
            fileSizeBytes = 512_000L,
        )
        val backfill = repo.applyPendingCloudBackfill(
            importedBooks = listOf(reimportedLater),
            currentStats = merged.readingStats,
        )

        assertEquals(1, backfill.matchedCount)
        assertTrue(backfill.readingStatsChanged)
        assertEquals(listOf("在读轻小说"), backfill.discoveredShelves)
        val backfilledBook = backfill.books.single()
        assertEquals("fresh-local-888", backfilledBook.id)
        assertEquals(1, backfilledBook.currentChapterIndex)
        assertEquals(9, backfilledBook.currentPage)
        assertEquals(0.55, backfilledBook.progress, 0.0001)
        assertEquals(1_755_000_000_000L, backfilledBook.lastReadAtMillis)
        assertEquals("在读轻小说", backfilledBook.shelfName)
        assertEquals(mapOf("2026-12-09" to 2400), backfill.readingStats["fresh-local-888"])
        // Pending queue is now empty after consumption
        assertTrue(repo.loadPendingCloudBooks().isEmpty())
    }

    @Test
    fun fullSchemaV2RoundTrip_restoresAppSettingsTtsVeneraAndLegadoSourcesWithCookies() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val tmpRoot = Files.createTempDirectory("squartor_sync_v2_sources").toFile()
        try {
            // Prepare source device Venera comic repo with script, settings, login data, and cookie
            val srcVeneraDir = File(tmpRoot, "venera_src")
            val srcVeneraCache = File(tmpRoot, "venera_src_cache")
            val srcVenera = VeneraSourceRepository(srcVeneraDir, srcVeneraCache)
            val scriptsDir = File(srcVeneraDir, "scripts").apply { mkdirs() }
            File(scriptsDir, "demo_comic.js").writeText("class DemoComic extends ComicSource { key = 'demo_comic'; }", Charsets.UTF_8)
            val sampleRec = VeneraSourceRecord(
                key = "demo_comic",
                name = "Demo Comic",
                version = "1.2.3",
                scriptFileName = "demo_comic.js",
                repoUrl = "https://example.org/repo/index.json",
                enabled = true,
            )
            File(srcVeneraDir, "sources_manifest.json").writeText(JSONArray().put(sampleRec.toJson()).toString(), Charsets.UTF_8)
            val reloadedSrcVenera = VeneraSourceRepository(srcVeneraDir, srcVeneraCache)
            reloadedSrcVenera.addRepoUrl("https://example.org/repo/index.json")
            reloadedSrcVenera.saveSourceSetting("demo_comic", "imageQuality", "high")
            reloadedSrcVenera.storage.setLogged("demo_comic", true, "tester")
            reloadedSrcVenera.cookieStore.setCookies(
                "https://comic.example.org/",
                listOf(VeneraCookie(name = "session_id", value = "abc123", domain = "comic.example.org")),
            )

            // Prepare source device Legado novel repo with edited mirror URL, login header, redirect & cookie
            val srcLegadoDir = File(tmpRoot, "legado_src")
            val srcLegadoCache = File(tmpRoot, "legado_src_cache")
            val srcLegado = LegadoSourceRepository(srcLegadoDir, srcLegadoCache)
            val sampleNovelSourceJson = JSONObject().apply {
                put("bookSourceName", "Demo Novel")
                put("bookSourceUrl", "https://novel.example.org")
                put("searchUrl", "https://novel.example.org/search?q={{key}}")
                put("enabled", true)
            }
            kotlinx.coroutines.runBlocking {
                srcLegado.importSourcesFromJsonText(JSONArray().put(sampleNovelSourceJson).toString())
            }
            srcLegado.updateSourceUrl("https://novel.example.org", "https://novel.example.net")
            srcLegado.addRepoUrl("https://example.net/legado/sources.json")
            srcLegado.cookieStore.setCookieHeaderString("https://novel.example.net/", "auth_token=xyz789; cf_clearance=ok")

            val srcStyle = ReadingStyle(
                fontSize = 21.5f,
                lineHeight = 1.9f,
                glassBlurLevel = 0.35f,
                fontPath = "/nonexistent/device/only/font.ttf",
            )
            val srcTts = TtsSettings(
                defaultSpeechRate = 1.35f,
                selectedVoiceName = "zh-CN-female",
                followHighlight = false,
            )
            val browsePrefs = JSONObject().apply {
                put("browseMode", "LightNovel")
                put("novelSourceUrl", "https://novel.example.net")
            }

            val payload = repo.buildCloudSyncPayload(
                books = emptyList(),
                shelves = listOf("轻小说"),
                readingStats = emptyMap(),
                style = srcStyle,
                ttsSettings = srcTts,
                onlineBrowsePrefs = browsePrefs,
                veneraSourcesSnapshot = reloadedSrcVenera.exportCloudSyncSnapshot(),
                legadoSourcesSnapshot = srcLegado.exportCloudSyncSnapshot(),
            )

            // Restore onto a brand-new target device
            val merged = repo.mergeCloudSyncPayload(
                payload = payload,
                localBooks = emptyList(),
                localShelves = emptyList(),
                localReadingStats = emptyMap(),
                localStyle = ReadingStyle(),
                localTtsSettings = TtsSettings(),
            )

            assertTrue(merged.styleChanged)
            val restoredStyle = requireNotNull(merged.style)
            assertEquals(21.5f, restoredStyle.fontSize, 0.01f)
            assertEquals(0.35f, restoredStyle.glassBlurLevel, 0.01f)
            // Nonexistent device-local fontPath must be safely cleared on target device!
            assertNull(restoredStyle.fontPath)

            assertTrue(merged.ttsSettingsChanged)
            val restoredTts = requireNotNull(merged.ttsSettings)
            assertEquals(1.35f, restoredTts.defaultSpeechRate, 0.01f)
            assertEquals("zh-CN-female", restoredTts.selectedVoiceName)
            assertFalse(restoredTts.followHighlight)
            assertEquals("LightNovel", merged.onlineBrowsePrefs?.optString("browseMode"))

            val dstVenera = VeneraSourceRepository(File(tmpRoot, "venera_dst"), File(tmpRoot, "venera_dst_cache"))
            val veneraRestored = kotlinx.coroutines.runBlocking {
                dstVenera.importCloudSyncSnapshot(merged.veneraSourcesSnapshot)
            }
            assertTrue(veneraRestored > 0)
            assertEquals(listOf("https://example.org/repo/index.json"), dstVenera.repoUrls.value)
            val restoredComicSrc = dstVenera.sources.value.single()
            assertEquals("demo_comic", restoredComicSrc.key)
            assertTrue(restoredComicSrc.isLoggedIn)
            assertEquals("tester", restoredComicSrc.loggedInUsername)
            assertEquals("high", dstVenera.loadSourceSettings("demo_comic")["imageQuality"])
            assertEquals("session_id=abc123", dstVenera.cookieStore.buildCookieHeader("https://comic.example.org/"))

            val dstLegado = LegadoSourceRepository(File(tmpRoot, "legado_dst"), File(tmpRoot, "legado_dst_cache"))
            val legadoRestored = dstLegado.importCloudSyncSnapshot(merged.legadoSourcesSnapshot)
            assertTrue(legadoRestored > 0)
            assertEquals(listOf("https://example.net/legado/sources.json"), dstLegado.repoUrls.value)
            val restoredNovelSrc = dstLegado.sources.value.single()
            // Preserves user-edited mirror domain (.net)!
            assertEquals("https://novel.example.net", restoredNovelSrc.bookSourceUrl)
            assertTrue(restoredNovelSrc.searchUrl.contains("https://novel.example.net"))
            val restoredCookieHeader = dstLegado.cookieStore.buildCookieHeader("https://novel.example.net/").orEmpty()
            assertTrue(restoredCookieHeader.contains("auth_token=xyz789"))
            assertTrue(restoredCookieHeader.contains("cf_clearance=ok"))
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun legacySchemaV1Payload_matchesCaseInsensitiveWebNovelAndPreservesLiveStats() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)

        // Legacy Schema v1 payload where identity had camelCase `webNovel` while format key was lowercased
        val legacyPayload = JSONObject().apply {
            put("schema", 1)
            put("shelves", JSONArray().put("轻小说"))
            put(
                "books",
                JSONArray().put(
                    JSONObject().apply {
                        put("identity", "webNovel|测试书|作者|10|50000")
                        put("identityBase", "webNovel|测试书|作者|10")
                        put("title", "测试书")
                        put("author", "作者")
                        put("format", "webNovel")
                        put("chapterCount", 10)
                        put("wordCount", 50000)
                        put("currentChapterIndex", 4)
                        put("currentPage", 2)
                        put("pageCount", 8)
                        put("progress", 0.45)
                        put("lastReadAt", "2026-12-08T12:00:00")
                        put("shelfName", "轻小说")
                        put("readingStats", JSONObject().put("2026-12-08", 1200))
                    },
                ),
            )
        }

        val localNovel = BookEntry(
            id = "local-novel-1",
            title = "测试书",
            author = "作者",
            format = BookFormat.webNovel,
            bookDir = "/books/local-novel-1",
            sourcePath = "webnovel://https://novel.example.org/book/1",
            importedAtMillis = 1_750_000_000_000L,
            chapters = emptyList(),
            remoteNovelMeta = RemoteNovelMeta(
                sourceUrl = "https://novel.example.org",
                sourceName = "Demo",
                bookUrl = "https://novel.example.org/book/1",
            ),
        )

        val merged = repo.mergeCloudSyncPayload(
            payload = legacyPayload,
            localBooks = listOf(localNovel),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
        )
        assertTrue(merged.booksChanged)
        assertEquals(0.45, merged.books.single().progress, 0.0001)
        assertEquals(4, merged.books.single().currentChapterIndex)
        assertEquals(mapOf("2026-12-08" to 1200), merged.readingStats["local-novel-1"])
    }
}
